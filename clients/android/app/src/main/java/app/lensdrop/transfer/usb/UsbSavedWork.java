package app.lensdrop.transfer.usb;

import android.app.ActivityManager;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.os.BatteryManager;
import android.os.PowerManager;
import android.os.SystemClock;
import app.lensdrop.transfer.MediaWorkGuard;
import app.lensdrop.transfer.UsbUploadBridge;
import java.io.*;
import java.util.*;

/** One saved-media step at a time. Scope and immutable identities come from durable records.
 * The service and recovery job share the existing media/transfer gates. No PTP operation here. */
public final class UsbSavedWork {
    public interface Ledger {
        Map<String,String> states() throws Exception;
        void admit(String id,String target,long bytes,long time,boolean prepare,String hash) throws Exception;
        void ready(String id,long bytes,String hash) throws Exception;
        boolean transfer(MediaWorkGuard guard) throws Exception;
    }
    private final Context context;private final String scope,pref;private final SharedPreferences prefs;
    private final Map<String,Long> admissionRetry=new HashMap<>();
    private long nextAt,manualRetryAt,autoRetryAt;private boolean preferAuto=true;
    private static long heatAt=-1;private static UsbThermalPolicy.Decision heat;
    public UsbSavedWork(Context c,String scope){context=c.getApplicationContext();this.scope=scope;pref="usb-beta2-"+BetaCaptureStore.key(scope);prefs=context.getSharedPreferences("transfer",Context.MODE_PRIVATE);}
    static synchronized UsbThermalPolicy.Decision resource(Context c){long now=SystemClock.elapsedRealtime();if(heat!=null&&now>=heatAt&&now-heatAt<1000)return heat;
        int status=-1,temp=Integer.MIN_VALUE,percent=-1;boolean charging=false;
        try{PowerManager p=c.getSystemService(PowerManager.class);if(p!=null)status=p.getCurrentThermalStatus();}catch(RuntimeException ignored){}
        try{Intent b=c.registerReceiver(null,new IntentFilter(Intent.ACTION_BATTERY_CHANGED));if(b!=null){temp=b.getIntExtra(BatteryManager.EXTRA_TEMPERATURE,Integer.MIN_VALUE);int level=b.getIntExtra(BatteryManager.EXTRA_LEVEL,-1),scale=b.getIntExtra(BatteryManager.EXTRA_SCALE,-1);if(level>=0&&scale>0&&level<=scale)percent=(int)(100L*level/scale);charging=b.getIntExtra(BatteryManager.EXTRA_PLUGGED,0)!=0;}}catch(RuntimeException ignored){}
        UsbThermalPolicy.Mode mode;try{mode=UsbThermalPolicy.Mode.parse(c.getSharedPreferences("transfer",Context.MODE_PRIVATE).getString(UsbThermalPolicy.KEY,null));}catch(RuntimeException e){mode=UsbThermalPolicy.Mode.CONSERVATIVE;}
        heat=UsbThermalPolicy.evaluate(mode,status,temp,percent,charging);heatAt=now;return heat;
    }
    public static long chunkDelay(Context c){return resource(c).gapMs;}
    public static String pauseReason(Context c){UsbThermalPolicy.Decision d=resource(c);return d.media==UsbThermalPolicy.Reason.NONE?"":d.media.label;}
    public static String preferenceKey(String scope){return "usb-beta2-"+BetaCaptureStore.key(scope);}
    private void check(MediaWorkGuard session)throws IOException{session.check();if(!UsbDeskActivity.savedMediaWindow(scope)||resource(context).media!=UsbThermalPolicy.Reason.NONE||Thread.currentThread().isInterrupted())throw new MediaWorkGuard.Deferred();}
    private void uploadCheck(MediaWorkGuard session,boolean automatic)throws IOException{check(session);if(!prefs.getBoolean(pref+(automatic?"-qr-upload":"-upload"),automatic))throw new MediaWorkGuard.Deferred();}
    private void outputCheck(MediaWorkGuard session)throws IOException{check(session);if(prefs.getBoolean(pref+"-output-paused",false))throw new MediaWorkGuard.Deferred();}
    private void trace(UsbDiagnosticTrace.Kind k,long a,long b){try{UsbDiagnostics.background(context,scope,k,a,b);}catch(RuntimeException ignored){}}
    private boolean memory(BetaCaptureStore.Capture c){ActivityManager am=context.getSystemService(ActivityManager.class);if(am==null)return false;ActivityManager.MemoryInfo m=new ActivityManager.MemoryInfo();am.getMemoryInfo(m);Runtime r=Runtime.getRuntime();long heap=r.maxMemory()-r.totalMemory()+r.freeMemory();int edge=Math.max(c.policy.delivery.edge,c.policy.print==null?0:c.policy.print.edge);return !m.lowMemory&&heap>=4L*edge*edge+32L*1024*1024;}
    public boolean step(MediaWorkGuard session,Ledger ledger)throws Exception{
        if(SystemClock.elapsedRealtime()<nextAt||!UsbDeskActivity.claimSavedMedia())return false;
        try{check(session);File global=new File(context.getFilesDir(),"lensdrop-usb-beta-v1");if(!new File(global,BetaCaptureStore.key(scope)).isDirectory())return false;
            BetaCaptureStore st=new BetaCaptureStore(global,scope,AndroidOutputDurability::syncDirectory,false);long budget=prefs.getLong(pref+"-budget",4L*1024*1024*1024);st.budget(budget);BetaUploadStore out=new BetaUploadStore(st);List<BetaCaptureStore.Capture> rows=st.list();Map<String,String> jobs=ledger.states();long now=System.currentTimeMillis();
            // Repair admission per capture. A bad target cannot starve unrelated captures.
            int repaired=0;for(BetaCaptureStore.Capture c:rows){check(session);if(c.autoDelivery.isEmpty()||jobs.containsKey(c.id)||admissionRetry.getOrDefault(c.id,0L)>now)continue;
                try{ledger.admit(c.id,c.autoDelivery,c.bytes,c.time,c.policy.mode!=BetaOutputPolicy.Mode.ORIGINAL,c.hash);repaired++;admissionRetry.remove(c.id);}catch(MediaWorkGuard.Deferred e){throw e;}catch(Exception e){admissionRetry.put(c.id,now+30000);trace(UsbDiagnosticTrace.Kind.MEDIA_ERROR,0,0);}if(repaired>=4)break;}
            if(repaired>0)return true;
            boolean manual=prefs.getBoolean(pref+"-upload",false)&&SystemClock.elapsedRealtime()>=manualRetryAt,automatic=prefs.getBoolean(pref+"-qr-upload",true)&&SystemClock.elapsedRealtime()>=autoRetryAt;
            boolean prep=!prefs.getBoolean(pref+"-output-paused",false);
            // Alternate ready work from both ledgers. Preserve one bounded dispatch lane.
            List<BetaCaptureStore.Capture> manualRows=new ArrayList<>();for(BetaCaptureStore.Capture c:rows)if(c.autoDelivery.isEmpty())manualRows.add(c);
            UsbMediaSchedule.Work work=UsbMediaSchedule.next(st,out,manualRows,manual,prep,now,()->check(session));
            boolean did=false;
            if(automatic&&preferAuto){did=autoTransfer(ledger,session);if(did){preferAuto=false;return true;}}
            if(work!=null&&work.action==UsbMediaSchedule.Action.UPLOAD){preferAuto=true;return upload(out,work.capture,session);}
            if(!preferAuto&&work!=null&&work.action==UsbMediaSchedule.Action.PREPARE&&work.priority<4&&memory(work.capture)){preferAuto=true;prepare(st,work.capture,session);return true;}
            
            if(prep){for(BetaCaptureStore.Capture c:rows){outputCheck(session);if(c.autoDelivery.isEmpty()||!"usb_preparing".equals(jobs.get(c.id))||admissionRetry.getOrDefault(c.id,0L)>now)continue;String state=st.state(c);
                if(out.outputReady(c)){try{BetaUploadStore.Asset a=out.asset(c,()->outputCheck(session));ledger.ready(c.id,a.bytes,a.hash);preferAuto=true;return true;}catch(MediaWorkGuard.Deferred e){throw e;}catch(Exception e){admissionRetry.put(c.id,now+30000);trace(UsbDiagnosticTrace.Kind.MEDIA_ERROR,0,0);}}
                if("OUTPUT_PENDING".equals(state)&&memory(c)){preferAuto=true;prepare(st,c,session);outputCheck(session);if(out.outputReady(c)){try{BetaUploadStore.Asset a=out.asset(c,()->outputCheck(session));ledger.ready(c.id,a.bytes,a.hash);trace(UsbDiagnosticTrace.Kind.OUTPUT_READY_ADMITTED,a.bytes,0);}catch(MediaWorkGuard.Deferred e){throw e;}catch(Exception e){admissionRetry.put(c.id,now+30000);trace(UsbDiagnosticTrace.Kind.MEDIA_ERROR,0,0);}}return true;}}
                if(work!=null&&work.action==UsbMediaSchedule.Action.PREPARE&&memory(work.capture)){preferAuto=true;prepare(st,work.capture,session);return true;}}
            if(automatic&&!preferAuto){did=autoTransfer(ledger,session);if(did)return true;}
            return false;
        }finally{nextAt=SystemClock.elapsedRealtime()+Math.max(120,resource(context).gapMs);UsbDeskActivity.releaseSavedMedia();}
    }
    public static final class LocalRow {
        public final String id,name,mode,state,error,photo;public final long size,time,next;public final boolean hasPrint;
        LocalRow(BetaCaptureStore.Capture c,String state,String error,String photo,long next){id=c.id;name=c.name;mode=c.autoDelivery.isEmpty()?"USB manual":"single".equals(c.autoDelivery)?"USB Single":"USB Group";this.state=state;this.error=error;this.photo=photo;size=c.bytes;time=c.time;this.next=next;hasPrint=c.policy.print!=null;}
    }
    public static List<LocalRow> localRows(Context context,String scope,Set<String> admitted)throws IOException{
        List<LocalRow> result=new ArrayList<>();File global=new File(context.getFilesDir(),"lensdrop-usb-beta-v1");if(scope.isEmpty()||!new File(global,BetaCaptureStore.key(scope)).isDirectory())return result;
        BetaCaptureStore st=new BetaCaptureStore(global,scope,AndroidOutputDurability::syncDirectory,false);BetaUploadStore out=new BetaUploadStore(st);
        for(BetaCaptureStore.Capture c:st.list()){if(admitted.contains(c.id))continue;
            if(!c.autoDelivery.isEmpty()){result.add(new LocalRow(c,"blocked","QR admission pending / needs reconciliation","",0));continue;}
            try{BetaUploadStore.Job j=out.read(c);String state=j.state.name();if(out.due(j,System.currentTimeMillis())&&!out.outputReady(c)){String prep=st.state(c);state=prep.startsWith("OUTPUT_FAILED")||prep.equals("SOURCE_MISSING")||prep.equals("OUTPUT_MISSING")?"blocked":"Preparing";}result.add(new LocalRow(c,state,j.error,j.photo.equals("-")?"":j.photo,j.next));}catch(Exception e){result.add(new LocalRow(c,"blocked","registry record needs attention","",0));}}
        return result;
    }
    public static int retryManual(Context context,String scope)throws IOException{File global=new File(context.getFilesDir(),"lensdrop-usb-beta-v1");if(!new File(global,BetaCaptureStore.key(scope)).isDirectory())return 0;BetaCaptureStore st=new BetaCaptureStore(global,scope,AndroidOutputDurability::syncDirectory,false);BetaUploadStore out=new BetaUploadStore(st);int n=0;for(BetaCaptureStore.Capture c:st.list()){if(!scope.equals(context.getSharedPreferences("transfer",Context.MODE_PRIVATE).getString("scope","")))throw new IOException("Event changed");if(c.autoDelivery.isEmpty()&&out.retry(c))n++;}return n;}
    private boolean autoTransfer(Ledger ledger,MediaWorkGuard session)throws Exception{try{return ledger.transfer(()->uploadCheck(session,true));}catch(MediaWorkGuard.Deferred e){throw e;}catch(Exception e){autoRetryAt=SystemClock.elapsedRealtime()+3000;trace(UsbDiagnosticTrace.Kind.MEDIA_ERROR,0,0);return false;}}
    private void prepare(BetaCaptureStore st,BetaCaptureStore.Capture c,MediaWorkGuard session)throws IOException{long started=SystemClock.elapsedRealtime();trace(UsbDiagnosticTrace.Kind.OUTPUT_START,c.bytes,c.policy.delivery.edge);
        try{outputCheck(session);st.process(c,AndroidOutputEncoder::new,()->outputCheck(session),UsbLiveWork.WRITE_RESERVE);trace(UsbDiagnosticTrace.Kind.OUTPUT_READY,SystemClock.elapsedRealtime()-started,0);}
        catch(MediaWorkGuard.Deferred e){trace(UsbDiagnosticTrace.Kind.OUTPUT_DEFERRED,SystemClock.elapsedRealtime()-started,0);throw e;}
        catch(IOException|RuntimeException e){outputCheck(session);st.failure(c,e.getMessage()==null?"Encoder failure":e.getMessage());trace(UsbDiagnosticTrace.Kind.OUTPUT_FAILED,SystemClock.elapsedRealtime()-started,0);}}
    private boolean upload(BetaUploadStore out,BetaCaptureStore.Capture c,MediaWorkGuard session)throws IOException{MediaWorkGuard guard=()->uploadCheck(session,false);guard.check();BetaUploadStore.Asset a;
        try{a=out.asset(c,guard::check);}catch(MediaWorkGuard.Deferred e){throw e;}catch(IOException e){guard.check();out.fail(c,false,0,"source_or_delivery_verification_failed");return true;}guard.check();if(!out.begin(c,a))return false;
        long start=SystemClock.elapsedRealtime();trace(UsbDiagnosticTrace.Kind.UPLOAD_START,a.bytes,0);UsbUploadBridge.Result r=UsbUploadBridge.send(context,scope,c.id,a.file,a.hash,a.bytes,guard);
        if(r.photo!=null){out.receipt(c,a,r.photo);trace(UsbDiagnosticTrace.Kind.UPLOAD_RECEIPT,SystemClock.elapsedRealtime()-start,a.bytes);return true;}
        if(r.deferred||"network_lane_busy".equals(r.error)){trace(UsbDiagnosticTrace.Kind.UPLOAD_DEFERRED,SystemClock.elapsedRealtime()-start,0);return false;}
        out.fail(c,r.retry,System.currentTimeMillis()+r.delay,r.error);trace(r.retry?UsbDiagnosticTrace.Kind.UPLOAD_RETRY:UsbDiagnosticTrace.Kind.UPLOAD_BLOCKED,UsbDiagnosticTrace.error(r.error).ordinal(),r.delay);if(r.retry)manualRetryAt=SystemClock.elapsedRealtime()+Math.max(3000,r.delay);return true;}
}
