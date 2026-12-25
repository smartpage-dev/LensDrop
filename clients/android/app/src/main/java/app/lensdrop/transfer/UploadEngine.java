package app.lensdrop.transfer;

import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.net.Uri;
import android.os.BatteryManager;
import android.os.PowerManager;
import android.os.StatFs;
import android.os.SystemClock;
import app.lensdrop.transfer.usb.UsbDiagnostics;
import app.lensdrop.transfer.usb.UsbDiagnostics.Flow;
import org.json.JSONObject;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.atomic.AtomicBoolean;

final class UploadEngine implements AutoCloseable {
    static final AtomicBoolean IN_FLIGHT=new AtomicBoolean(false);
    private final ThermalControl thermalControl=new ThermalControl();
    static final int CHUNK=1024*1024;
    final Config config;final QueueDb queue;
    private final String boundScope;private final Context context;private final MediaScanner scanner;private final CloudApi api;
    private long lastScan,lastHeartbeat,lastDeliverySync;volatile boolean stopped,dirty=true;
    private MediaWorkGuard usbGuard;private JSONObject usbIdentity;private long usbIdentityAt;
    private String boundBase,boundSecret,boundIv;
    UploadEngine(Context context)throws Exception{this(context,false);}
    UploadEngine(Context context,boolean usb)throws Exception{
        this.context=context.getApplicationContext();config=new Config(context);queue=new QueueDb(context);scanner=new MediaScanner(context);
        boundScope=config.get("scope");
        // H5.12.1 had terminally parked cloud links. Perform this additive recovery
        // exactly ONCE per paired scope; do not resurrect persistent invalid 400s
        // after every app/process restart. The operator can explicitly Retry.
        String recoveryKey="h5122-parked-"+java.util.UUID.nameUUIDFromBytes(boundScope.getBytes(java.nio.charset.StandardCharsets.UTF_8));
        if(!usb&&!config.prefs.getBoolean(recoveryKey,false)){
            queue.recoverParkedLinks(boundScope);
            if(!config.prefs.edit().putBoolean(recoveryKey,true).commit())throw new IllegalStateException("Could not persist one-time QR recovery marker");
        }
        boundBase=config.get("base");boundSecret=config.get("secret");boundIv=config.get("iv");api=new CloudApi(context,boundBase,config.token(),config.cellular());if(usb)api.timing((kind,total,headers,body,overlap)->{UsbDiagnostics.flow(this.context,boundScope,Flow.AUTO_HTTP_REQUEST,kind,total);UsbDiagnostics.flow(this.context,boundScope,Flow.AUTO_HTTP_HEADERS,headers,body);});
    }
    void tick(){
        if(stopped||!config.active()||!boundScope.equals(config.get("scope"))||!TransferLane.enter())return;
        if(!IN_FLIGHT.compareAndSet(false,true)){TransferLane.leave();return;}
        try{
            queue.recover();
            try(android.database.Cursor old=queue.getReadableDatabase().rawQuery("SELECT id,spool FROM jobs WHERE state='uploaded' AND spool IS NOT NULL",null)){
                while(old.moveToNext()){
                    File f=new File(old.getString(1));File owner=new File(context.getFilesDir(),"spool");
                    if(f.getCanonicalFile().getParentFile().equals(owner.getCanonicalFile())&&(!f.exists()||f.delete())){
                        ContentValues cleared=new ContentValues();cleared.putNull("spool");queue.update(old.getString(0),cleared);
                    }
                }
            }
            ThermalPolicy.Decision heat=thermalControl.decision(context,config.prefs);
            if(heat.hard){config.status(heat.pause);return;}
            if(TransferMethod.watch(config.get("transfer_method"))&&!config.get("folder").isEmpty()&&!config.prefs.getBoolean("drain",false)&&config.get("test_only").isEmpty()&&(((dirty||scanner.direct(config,queue))&&System.currentTimeMillis()-lastScan>=heat.dirtyScanMs)||System.currentTimeMillis()-lastScan>heat.idleScanMs)){scanner.scan(config,queue);lastScan=System.currentTimeMillis();dirty=false;}
            if(TransferMethod.watch(config.get("transfer_method"))&&!config.get("folder").isEmpty()&&config.get("test_only").isEmpty())scanner.settle(config,queue);
            if(config.get("test_only").isEmpty())queue.primeInstant(boundScope);
            if(System.currentTimeMillis()<config.prefs.getLong("cooldown",0)){config.status("Waiting before a shared network/server retry; queue retained.");return;}
            String gate=gate();if(gate!=null){config.status(gate);return;}
            if(queue.needsGroupRegistration(boundScope)||System.currentTimeMillis()-lastDeliverySync>30000){
                lastDeliverySync=System.currentTimeMillis();try{DeliveryCoordinator.sync(queue,boundScope,api);}catch(Exception ignored){}
            }
            if(config.get("test_only").isEmpty()){DeliveryCoordinator.syncAssignments(queue,boundScope,api);SingleSync.one(queue,boundScope,api);}
            String testId=config.get("test_only");
            QueueDb.Job job=testId.isEmpty()?queue.due(boundScope):queue.testDue(boundScope,testId);
            if(!testId.isEmpty()&&queue.jobState(boundScope,testId).equals("uploaded")){
                JSONObject check=api.call("/v1/device/preflight?client_id="+testId,null);
                config.prefs.edit().putString("preflight_report",check.toString()).commit();reportHeartbeat(true);config.active(false);config.status("Preflight cloud receipt verified. Test stays private. Camera-card completeness is not tested.");return;
            }
            if(!testId.isEmpty()&&queue.jobState(boundScope,testId).equals("blocked")){reportHeartbeat(true);config.active(false);config.status("Preflight needs attention. Export diagnostics; the test and queue are retained.");return;}
            if(config.prefs.getBoolean("drain",false)&&job==null){
                JSONObject totals=queue.snapshot(boundScope,false).getJSONObject("production"),tests=queue.snapshot(boundScope,false).getJSONObject("preflight");
                if(totals.optLong("queued")+tests.optLong("queued")==0&&!queue.assignmentRetryPending(boundScope)){reportHeartbeat(true);config.active(false);config.status("Archive queue drained or blocked. Review guest-link status, unassigned selections and failures separately; keep originals.");return;}
            }
            if(job==null)config.status("Watching selected folder ("+(scanner.direct(config,queue)?"direct access":"MediaStore")+"). "+scanner.stats()+". No upload due; review candidates if not archiving.");else transfer(job);
            reportHeartbeat(!config.active());
        }catch(IllegalStateException e){config.active(false);config.status(e.getMessage()+" Queue retained.");}
        catch(SecurityException e){config.status("Photo permission required. Open LensDrop and grant access.");}
        catch(Exception e){config.status("Queue retained. Reopen app to inspect permissions or storage.");}
        finally{IN_FLIGHT.set(false);TransferLane.leave();}
    }
    private void reportHeartbeat(boolean force)throws Exception{
        if(!force&&System.currentTimeMillis()-lastHeartbeat<=30000)return;
        JSONObject snapshot=queue.snapshot(boundScope),h=snapshot.getJSONObject("production"),tests=snapshot.getJSONObject("preflight");
        h.put("last_scan",lastScan);h.put("scan_paused",config.prefs.getBoolean("drain",false)||!config.get("test_only").isEmpty()?1:0);
        h.put("test_received",tests.optLong("received"));h.put("test_uploaded",tests.optLong("uploaded"));h.put("test_pending",tests.optLong("queued")+tests.optLong("blocked"));
        try{api.call("/v1/device/heartbeat",h);JSONObject remote=api.call("/v1/device/summary",null);JSONObject safe=new JSONObject();for(String k:new String[]{"verified_photos","verified_uploads","live","review","hidden","personal_available","incomplete","reconciled","selection_accounted_for","heartbeat_fresh"})safe.put(k,remote.opt(k));safe.put("fetched_at",System.currentTimeMillis());config.prefs.edit().putString("cloud_snapshot",safe.toString()).apply();}catch(Exception ignored){}
        lastHeartbeat=System.currentTimeMillis();
    }
    boolean tickUsb(MediaWorkGuard guard)throws Exception {
        if(!TransferLane.enter())return false;
        if(!IN_FLIGHT.compareAndSet(false,true)){TransferLane.leave();return false;}
        usbGuard=guard;try{
            checkUsb();if(System.currentTimeMillis()<config.prefs.getLong("cooldown",0))return false;
            queue.recoverUsb(boundScope);JSONObject identity=usbIdentity;long now=SystemClock.elapsedRealtime();if(identity==null||now-usbIdentityAt>=30000){identity=api.call("/v1/device",null);checkUsb();}checkUsb();
            if(!boundScope.equals(api.origin()+"|"+identity.getJSONObject("event").getString("id")+"|"+identity.getString("device_id")))throw new IOException("USB pairing changed");
            JSONObject caps=identity.getJSONObject("capabilities");if(!caps.optBoolean("personal_delivery_v1")||!caps.optBoolean("archive_delivery_v1")||!caps.optBoolean("early_guest_qr_v1")||!caps.optBoolean("dual_collections_v1"))throw new IOException("Cloud QR contract unavailable");
            if(identity!=usbIdentity){usbIdentity=identity;usbIdentityAt=now;}
            long registerStarted=SystemClock.elapsedRealtime();try{DeliveryCoordinator.sync(queue,boundScope,api,true,this::checkUsb);}catch(MediaWorkGuard.Deferred e){throw e;}catch(Exception ignored){}
            SingleSync.verifyUsb(queue,boundScope,api,this::checkUsb,(id,created)->UsbDiagnostics.captureFlow(context,boundScope,Flow.AUTO_CAPTURE_QR_VERIFIED,id,captureAge(created)));DeliveryCoordinator.syncAssignments(queue,boundScope,api,true,this::checkUsb);SingleSync.one(queue,boundScope,api,true,this::checkUsb);autoTrace(Flow.AUTO_REGISTER,SystemClock.elapsedRealtime()-registerStarted,0);
            checkUsb();QueueDb.Job job=queue.dueUsb(boundScope);if(job==null)return false;transfer(job);return true;
        }catch(MediaWorkGuard.Deferred e){throw e;}catch(CloudApi.Failure e){usbIdentity=null;if(boundIv.equals(config.get("iv"))&&(e.code.equals("device_token_invalid_or_revoked")||e.code.equals("device_revoked")))UsbTransferControl.clear(config);throw e;}catch(Exception e){usbIdentity=null;throw e;}finally{usbGuard=null;IN_FLIGHT.set(false);TransferLane.leave();}
    }
    private void checkUsb()throws IOException{if(usbGuard==null)return;usbGuard.check();if(TransferLane.registrationWaiting())throw new MediaWorkGuard.Deferred();if(stopped||!boundScope.equals(config.get("scope"))||!boundBase.equals(config.get("base"))||!boundSecret.equals(config.get("secret"))||!boundIv.equals(config.get("iv")))throw new MediaWorkGuard.Deferred();}
    // USB local scheduling yields must not become counted upload failures.
    private void checkTransferGate()throws IOException,CloudApi.Failure{
        if(usbGuard!=null){checkUsb();return;}
        if(TransferLane.registrationWaiting()||app.lensdrop.transfer.usb.UsbDeskActivity.cameraHasPriority())throw new MediaWorkGuard.Deferred();
        if(gate()!=null)throw new CloudApi.Failure("resource_or_user_pause",true,15000);
    }
    private String gate(){
        if(stopped||!config.active()||!boundScope.equals(config.get("scope"))||!boundBase.equals(config.get("base"))||!boundIv.equals(config.get("iv"))||!boundSecret.equals(config.get("secret"))||Thread.currentThread().isInterrupted())return "Paused by user or pairing changed";
        return thermalControl.decision(context,config.prefs).pause;
    }
    private static final class Staged {
        final File file; final String sha;
        Staged(File file,String sha){this.file=file;this.sha=sha;}
    }
    private Staged stage(QueueDb.Job j)throws Exception{
        if(app.lensdrop.transfer.usb.UsbDeliverySource.isUsb(j.uri)){
            if(usbGuard==null)throw new CloudApi.Failure("usb_workspace_required",true,5000);
            if(!app.lensdrop.transfer.usb.UsbDeliverySource.id(j.uri).equals(j.id))throw new CloudApi.Failure("source_changed",false,0);
            app.lensdrop.transfer.usb.UsbDeliverySource.Asset asset;
            try{asset=app.lensdrop.transfer.usb.UsbDeliverySource.resolve(context,boundScope,j.uri,this::checkUsb);}catch(MediaWorkGuard.Deferred e){throw e;}catch(IOException e){throw new CloudApi.Failure("source_missing_or_changed",false,0);}
            if(j.sha==null||!j.sha.equals(asset.hash)||j.size!=asset.bytes)throw new CloudApi.Failure("source_changed",false,0);
            return new Staged(asset.file,asset.hash);
        }
        if(j.spool!=null&&j.sha!=null){File f=new File(j.spool);if(f.isFile()&&f.length()==j.size)return new Staged(f,j.sha);}
        if(!scanner.unchanged(j))throw new CloudApi.Failure("source_missing_or_changed",false,0);
        File dir=new File(context.getFilesDir(),"spool");if(!dir.exists()&&!dir.mkdirs())throw new CloudApi.Failure("spool_unavailable",true,60000);
        File target=new File(dir,j.id+".jpg"),temp=new File(dir,j.id+".part");
        if(temp.exists()&&!temp.delete())throw new CloudApi.Failure("staging_cleanup_failed",true,60000);
        if(target.exists()&&!target.delete())throw new CloudApi.Failure("staging_cleanup_failed",true,60000);
        long used=0;File[] stagedFiles=dir.listFiles();if(stagedFiles!=null)for(File f:stagedFiles)if(f.isFile()&&!f.equals(target))used+=f.length();
        if(used+j.size>256L*1024*1024)throw new CloudApi.Failure("staging_limit_reached",true,60000);
        if(new StatFs(dir.getAbsolutePath()).getAvailableBytes()<1024L*1024*1024+j.size)throw new CloudApi.Failure("phone_storage_low",true,60000);
        MessageDigest digest=MessageDigest.getInstance("SHA-256");long size=0;
        try{
            try(InputStream in=context.getContentResolver().openInputStream(Uri.parse(j.uri));FileOutputStream out=new FileOutputStream(temp)){
                if(in==null)throw new CloudApi.Failure("source_missing",false,0);
                byte[] block=new byte[64*1024];int n;
                while((n=in.read(block))!=-1){if(stopped||!config.active())throw new CloudApi.Failure("paused",true,1000);size+=n;if(size>j.size)throw new CloudApi.Failure("source_changed",false,0);digest.update(block,0,n);out.write(block,0,n);}
                out.flush();out.getFD().sync();
            }
            if(size!=j.size||!scanner.unchanged(j))throw new CloudApi.Failure("source_changed",false,0);
            try{JpegStructure.validate(temp);}catch(JpegStructure.Invalid e){throw new CloudApi.Failure(e.code,e.incomplete,5000);}
            Files.move(temp.toPath(),target.toPath(),StandardCopyOption.REPLACE_EXISTING,StandardCopyOption.ATOMIC_MOVE);
            DirectorySync.sync(dir);
            String sha=CloudApi.hex(digest.digest());ContentValues v=new ContentValues();v.put("spool",target.getAbsolutePath());v.put("sha",sha);queue.update(j.id,v);return new Staged(target,sha);
        }catch(java.io.IOException e){throw new CloudApi.Failure("source_read_retry",true,5000);}finally{if(temp.exists())temp.delete();}
    }
    private static String networkReason(Throwable failure){for(int i=0;failure!=null&&i<6;i++,failure=failure.getCause()){if(failure instanceof java.net.SocketTimeoutException)return "timeout";if(failure instanceof java.net.UnknownHostException)return "dns";if(failure instanceof javax.net.ssl.SSLException)return "tls";if(failure instanceof java.net.ConnectException)return "connect";}return "network_or_io_error";}
    private static long captureAge(long created){long now=System.currentTimeMillis();return created>0&&now>=created?now-created:-1;}
    private void autoTrace(Flow event,long a,long b){if(usbGuard!=null)UsbDiagnostics.flow(context,boundScope,event,a,b);}
    private void transfer(QueueDb.Job j){
        long began=SystemClock.elapsedRealtime();autoTrace(Flow.AUTO_UPLOAD_START,j.size,0);if(usbGuard!=null)UsbDiagnostics.captureFlow(context,boundScope,Flow.AUTO_CAPTURE_UPLOAD_START,j.id,captureAge(j.modified));
        try{
            checkUsb();if(!j.scope.equals(boundScope))throw new CloudApi.Failure("queue_scope_mismatch",false,0);if(usbGuard!=null)autoTrace(Flow.AUTO_NETWORK_START,api.networkCode(),api.networkValidated());
            if(j.delivery!=null&&!j.archivePrivate&&j.upload==null){
                if(queue.waitingGroupRegistration(boundScope,j.delivery))throw new CloudApi.Failure("group_registration_pending",true,5000);
                JSONObject ident=api.call("/v1/device",null);if(ident.optJSONObject("capabilities")==null||!ident.getJSONObject("capabilities").optBoolean("personal_delivery_v1"))throw new CloudApi.Failure("personal_delivery_requires_h4",false,0);}
            if(j.isTest&&j.upload==null){JSONObject identity=api.call("/v1/device",null);if(identity.optJSONObject("capabilities")==null||!identity.getJSONObject("capabilities").optBoolean("isolated_preflight"))throw new CloudApi.Failure("preflight_requires_h2_server",false,0);}
            if(j.archivePrivate&&j.upload==null){JSONObject identity=usbGuard!=null&&usbIdentity!=null?usbIdentity:api.call("/v1/device",null);if(identity.optJSONObject("capabilities")==null||!identity.getJSONObject("capabilities").optBoolean("archive_delivery_v1"))throw new CloudApi.Failure("private_archive_requires_h55",false,0);}
            checkUsb();if(usbGuard==null)config.status("Transferring one photograph; other files remain queued.");
            long stageStarted=SystemClock.elapsedRealtime();Staged staged=stage(j);autoTrace(Flow.AUTO_STAGE,SystemClock.elapsedRealtime()-stageStarted,j.size);File file=staged.file;String sha=staged.sha;
            queue.state(j.id,"uploading",null,j.attempts,0);
            JSONObject r;
            checkUsb();if(j.upload==null){JSONObject body=new JSONObject();body.put("client_id",j.id);body.put("filename",j.name);body.put("size",j.size);body.put("sha256",sha);body.put("is_test",j.isTest);if(j.archivePrivate)body.put("archive_private",true);else if(j.delivery!=null)body.put("delivery_id",j.delivery);r=api.call("/v1/uploads",body);}
            else r=api.call("/v1/uploads/"+j.upload,null);
            if(usbGuard!=null&&(r.getInt("chunk_size")!=CHUNK||r.optBoolean("is_test")||!r.isNull("delivery_id")||r.getLong("offset")<0||r.getLong("offset")>j.size))throw new CloudApi.Failure("server_identity_mismatch",false,0);
            if(j.archivePrivate&&!r.optBoolean("archive_private"))throw new CloudApi.Failure("private_archive_not_acknowledged",false,0);
            if(!j.archivePrivate&&j.delivery!=null&&!j.delivery.equals(r.optString("delivery_id")))throw new CloudApi.Failure("delivery_identity_mismatch",false,0);
            if(j.isTest&&!r.optBoolean("is_test"))throw new CloudApi.Failure("preflight_requires_h2_server",false,0);
            if(r.getLong("size")!=j.size||!r.getString("sha256").equals(sha))throw new CloudApi.Failure("server_identity_mismatch",false,0);
            String uid=r.getString("upload_id");ContentValues update=new ContentValues();update.put("upload",uid);update.put("offset",r.getLong("offset"));update.put("last_progress",System.currentTimeMillis());queue.update(j.id,update);
            try(RandomAccessFile in=new RandomAccessFile(file,"r")){
                while(!r.getString("state").equals("complete")&&r.getLong("offset")<j.size){
                    checkTransferGate();
                    if(usbGuard==null)ThermalControl.pace(thermalControl.decision(context,config.prefs).chunkDelayMs);else ThermalControl.pace((int)app.lensdrop.transfer.usb.UsbSavedWork.chunkDelay(context));
                    checkTransferGate();
                    long offset=r.getLong("offset");if(offset<0||offset%CHUNK!=0)throw new CloudApi.Failure("invalid_server_offset",false,0);
                    byte[] bytes=new byte[(int)Math.min(CHUNK,j.size-offset)];in.seek(offset);in.readFully(bytes);
                    long chunkStarted=SystemClock.elapsedRealtime();checkUsb();r=api.chunk("/v1/uploads/"+uid+"/chunks?offset="+offset,bytes);long chunkMs=SystemClock.elapsedRealtime()-chunkStarted;autoTrace(Flow.AUTO_CHUNK,bytes.length,chunkMs);autoTrace(Flow.AUTO_CHUNK_HTTP,api.lastHeaderWaitMs,api.lastTicketOverlap?1:0);if(usbGuard!=null)TransferSpeed481.sample(boundScope,bytes.length,chunkMs);
                    if(r.getLong("offset")<=offset)throw new CloudApi.Failure("server_no_progress",true,5000);
                    update.clear();update.put("offset",r.getLong("offset"));update.put("last_progress",System.currentTimeMillis());queue.update(j.id,update);
                }
            }
            checkUsb();if(!r.getString("state").equals("complete"))r=api.call("/v1/uploads/"+uid+"/complete",new JSONObject());
            JSONObject receipt=r.getJSONObject("receipt");
            if(!receipt.getString("sha256").equals(sha)||receipt.getLong("bytes")!=j.size||receipt.optString("photo_id").isEmpty())throw new CloudApi.Failure("receipt_mismatch",false,0);
            update.clear();update.put("state","uploaded");update.put("offset",j.size);update.putNull("error");update.put("receipt",receipt.toString());update.put("photo_id",receipt.getString("photo_id"));update.put("last_progress",System.currentTimeMillis());queue.update(j.id,update);autoTrace(Flow.AUTO_UPLOAD_RECEIPT,j.size,SystemClock.elapsedRealtime()-began);if(usbGuard!=null)UsbDiagnostics.captureFlow(context,boundScope,Flow.AUTO_CAPTURE_RECEIPT,j.id,captureAge(j.modified));
            // Remove only this app's duplicate spool after the durable cloud receipt.
            // The vendor-app/MediaStore original is NEVER deleted.
            if(!app.lensdrop.transfer.usb.UsbDeliverySource.isUsb(j.uri)&&file.delete()){ContentValues cleared=new ContentValues();cleared.putNull("spool");queue.update(j.id,cleared);}if(usbGuard==null)config.status("Cloud receipt verified. Original retained on phone.");
        }catch(MediaWorkGuard.Deferred e){queue.state(j.id,"retry",null,j.attempts,0);autoTrace(Flow.AUTO_UPLOAD_DEFERRED,j.size,SystemClock.elapsedRealtime()-began);}
        catch(CloudApi.Failure e){
            if(usbGuard!=null){usbIdentity=null;if(boundIv.equals(config.get("iv"))&&(e.code.equals("device_token_invalid_or_revoked")||e.code.equals("device_revoked")))UsbTransferControl.clear(config);}
            int attempts=j.attempts+1;long cap=Math.min(60000,1000L*(1L<<Math.min(attempts,6)));
            long delay=Math.max(e.retryAfter,ThreadLocalRandom.current().nextLong(1000,Math.max(1001,cap+1)));
            boolean retry=UploadRetryPolicy.retry(e.code,e.retry,j.fileFailures);
            if(UploadRetryPolicy.fileLocal(e.code)){ContentValues local=new ContentValues();local.put("file_failures",j.fileFailures+1);queue.update(j.id,local);}
            if(UploadRetryPolicy.sharedCooldown(e.code,retry))config.prefs.edit().putLong("cooldown",System.currentTimeMillis()+Math.min(60000,Math.max(2000,delay))).commit();
            if(usbGuard==null&&(e.code.equals("device_token_invalid_or_revoked")||e.code.equals("device_revoked")))config.active(false);
            queue.state(j.id,retry?"retry":"blocked",e.code,attempts,System.currentTimeMillis()+delay);autoTrace(retry?Flow.AUTO_UPLOAD_RETRY:Flow.AUTO_UPLOAD_BLOCKED,attempts,delay);if(usbGuard!=null)UsbDiagnostics.retryReason(context,boundScope,e.code,retry?delay:0);if(usbGuard==null)config.status(retry?"Retry queued: "+e.code:"Action needed: "+e.code);
        }catch(SecurityException e){queue.state(j.id,"blocked","photo_permission_required",j.attempts,System.currentTimeMillis());autoTrace(Flow.AUTO_UPLOAD_BLOCKED,j.attempts,0);if(usbGuard!=null)UsbDiagnostics.retryReason(context,boundScope,"photo_permission_required",0);}
        catch(Exception e){config.prefs.edit().putLong("cooldown",System.currentTimeMillis()+30000).commit();queue.state(j.id,"retry","network_or_io_error",j.attempts+1,System.currentTimeMillis()+30000);autoTrace(Flow.AUTO_UPLOAD_RETRY,j.attempts+1,30000);if(usbGuard!=null)UsbDiagnostics.retryReason(context,boundScope,networkReason(e),30000);if(usbGuard==null)config.status("Connection or storage interrupted; queue retained.");}
    }
    @Override public void close(){stopped=true;api.close();queue.close();}
}
