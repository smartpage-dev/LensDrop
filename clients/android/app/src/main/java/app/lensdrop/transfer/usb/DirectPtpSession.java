package app.lensdrop.transfer.usb;

import android.hardware.usb.*;
import java.io.*;
import java.nio.*;
import java.util.*;
import java.util.concurrent.TimeoutException;

/** Exclusive USB interface ownership. All calls are serialized on the probe worker. */
final class DirectPtpSession implements AutoCloseable {
    interface Guard{void check()throws IOException;}
    private final UsbDeviceConnection connection; private final UsbInterface face; private final UsbEndpoint in,out,event;
    private final Guard guard;private final java.util.function.BooleanSupplier physicallyAttached;private final PtpWire wire;private int tx=1;private boolean standard,closed,interruptUncertain,closeConfirmed;
    private PtpWire.Info info;private int[] stores;private int vendorId,productId;private UsbCameraCompatibility.Profile profile=UsbCameraCompatibility.Profile.UNRECOGNIZED;private final EventGate seen=new EventGate();private final RepeatHashes hashes=new RepeatHashes();
    private DirectPtpSession(UsbDeviceConnection connection,UsbInterface face,UsbEndpoint in,UsbEndpoint out,UsbEndpoint event,Guard guard,java.util.function.BooleanSupplier physicallyAttached){
        this.connection=connection;this.face=face;this.in=in;this.out=out;this.event=event;this.guard=guard;this.physicallyAttached=physicallyAttached;
        wire=new PtpWire(new PtpWire.Link(){public int send(byte[] b,int timeout){return connection.bulkTransfer(out,b,b.length,timeout);}public int receive(byte[] b,int timeout){return connection.bulkTransfer(in,b,b.length,timeout);}public void check()throws IOException{guard.check();}});
    }
    static boolean isCandidate(UsbDevice d){if(d==null)return false;for(int i=0;i<d.getInterfaceCount();i++)if(UsbCameraCompatibility.discover(d.getVendorId(),d.getInterface(i).getInterfaceClass()))return true;return false;}
    static String discoveryReport(UsbManager manager){StringBuilder b=new StringBuilder("USB camera compatibility / 1\nAndroid API: ").append(android.os.Build.VERSION.SDK_INT);if(manager==null)return b.append("\nUSB host service unavailable").toString();int count=0,eligible=0;
        try{for(UsbDevice d:manager.getDeviceList().values()){if(d.getVendorId()!=UsbCameraCompatibility.PANASONIC)continue;if(isCandidate(d))eligible++;if(++count>8)continue;b.append(String.format(Locale.ROOT,"\nVID/PID %04x:%04x, configurations=%d, permission=%s",d.getVendorId(),d.getProductId(),d.getConfigurationCount(),manager.hasPermission(d)));
            for(int c=0;c<Math.min(d.getConfigurationCount(),4);c++){UsbConfiguration cfg=d.getConfiguration(c);for(int i=0;i<Math.min(cfg.getInterfaceCount(),8);i++){UsbInterface f=cfg.getInterface(i);b.append(String.format(Locale.ROOT,"\n config=%d if=%d alt=%d class/sub/proto=%02x/%02x/%02x",cfg.getId(),f.getId(),f.getAlternateSetting(),f.getInterfaceClass(),f.getInterfaceSubclass(),f.getInterfaceProtocol()));for(int j=0;j<Math.min(f.getEndpointCount(),8);j++){UsbEndpoint e=f.getEndpoint(j);b.append(String.format(Locale.ROOT," ep=%02x(type=%d,max=%d)",e.getAddress(),e.getType(),e.getMaxPacketSize()));}}}}
        return b.append("\nPanasonic devices: ").append(count).append("; PTP candidates: ").append(eligible).toString();}catch(RuntimeException e){return b.append("\nUSB enumeration changed or failed; reconnect and retry").toString();}}
    boolean verifiedS9(){return profile==UsbCameraCompatibility.Profile.S9;}
    boolean verifiedPanasonicOverlap411(){return profile==UsbCameraCompatibility.Profile.S5IIX||profile==UsbCameraCompatibility.Profile.S1IIE;}
    static DirectPtpSession connect(UsbManager manager,UsbDevice d,Guard guard,java.util.function.BooleanSupplier physicallyAttached)throws IOException{
        if(!isCandidate(d))throw new IOException("No Panasonic still-image USB interface; use PC(Tether)");
        guard.check();UsbInterface face=null;UsbEndpoint in=null,out=null,event=null;
        for(int i=0;i<d.getInterfaceCount();i++){UsbInterface candidate=d.getInterface(i);if(candidate.getInterfaceClass()!=6)continue;UsbEndpoint a=null,b=null,c=null;
            for(int j=0;j<candidate.getEndpointCount();j++){UsbEndpoint e=candidate.getEndpoint(j);if(e.getType()==UsbConstants.USB_ENDPOINT_XFER_BULK){if(e.getDirection()==UsbConstants.USB_DIR_IN)a=e;else b=e;}else if(e.getType()==UsbConstants.USB_ENDPOINT_XFER_INT&&e.getDirection()==UsbConstants.USB_DIR_IN)c=e;}
            if(a!=null&&b!=null){face=candidate;in=a;out=b;event=c;break;}}
        if(face==null)throw new IOException("No PTP bulk endpoint pair");UsbDeviceConnection connection=manager.openDevice(d);if(connection==null)throw new IOException("USB open failed");
        try{if(!connection.claimInterface(face,false))throw new IOException("PTP interface in use; close Android Files and camera apps; reconnect");}catch(IOException|RuntimeException e){connection.close();throw e;}
        DirectPtpSession session=new DirectPtpSession(connection,face,in,out,event,guard,physicallyAttached);session.vendorId=d.getVendorId();session.productId=d.getProductId();return session;
    }
    void open(StringBuilder log,boolean probeOnly)throws IOException{
        log.append(String.format(Locale.ROOT,"\nSelected interface=%d alt=%d bulk IN=%02x OUT=%02x interrupt=%s",face.getId(),face.getAlternateSetting(),in.getAddress(),out.getAddress(),event==null?"none":String.format(Locale.ROOT,"%02x",event.getAddress())));log.append("\nStage: GetDeviceInfo");PtpWire.Result dev=wire.query(0x1001,0);trace(log,0x1001,0,dev);dev.require();info=PtpWire.deviceInfo(dev.data);
        log.append("\nModel: ").append(UsbCameraCompatibility.descriptorText(info.model)).append("; firmware: ").append(UsbCameraCompatibility.descriptorText(info.version)).append("; vendor extension: ").append(PtpWire.hex(info.vendor));
        profile=UsbCameraCompatibility.profile(vendorId,productId,info.vendor,info.model);log.append("\nProfile: ").append(profile);
        if(profile==UsbCameraCompatibility.Profile.S1II)log.append("\nExperimental S1II: conservative readiness only; physical JPEG acceptance pending.");
        log.append("\nOperations:");for(int n:info.operations)log.append(String.format(Locale.ROOT," %04x",n));log.append("\nEvents:");for(int n:info.events)log.append(String.format(Locale.ROOT," %04x",n));
        if(profile==UsbCameraCompatibility.Profile.UNRECOGNIZED){log.append("\nUnrecognized camera profile; identification only");throw new UsbCameraCompatibility.CapabilityRejection("Unrecognized camera profile; identification only");}
        if(!verifiedS9()&&(!info.supports(0x1002)||!info.supports(0x1003)||!info.supports(0x1004))){log.append("\nRequired standard session/storage operations not advertised");throw new UsbCameraCompatibility.CapabilityRejection("Required standard session/storage operations not advertised");}
        log.append("\nStage: OpenSession");PtpWire.Result opened=wire.query(0x1002,0,1);trace(log,0x1002,0,opened);if(opened.code==0x201e)throw new IOException("Session already open (201E): close Files/other apps, unplug and power-cycle camera; no foreign session closed");opened.require();standard=true;
        log.append("\nStandard session open. Interrupt IN: ").append(event!=null);log.append("\nStage: GetStorageIDs");readStores(log);
        String issue=UsbCameraCompatibility.acquisitionIssue(profile,event!=null,info.operations,info.events,stores);
        if(probeOnly&&(stores==null||stores.length==0))issue="No readable storage IDs";
        if(verifiedS9()&&(event==null||!info.supports(0x1008)||!info.supports(0x1009)))issue="Existing runtime event/object-read requirements not met";
        log.append("\nAutomatic acquisition prerequisite: ").append(issue.isEmpty()?"PASS (physical shutter / JPEG not tested)":issue);
        if(!probeOnly&&!issue.isEmpty())throw new UsbCameraCompatibility.CapabilityRejection(issue);
    }
    private static String redact(String s){return s==null?"unknown":s.replaceAll("[\\p{Cntrl}]","?").substring(0,Math.min(s.length(),80));}
    private static void trace(StringBuilder log,int op,int transaction,PtpWire.Result r){log.append(String.format(Locale.ROOT,"\nPTP %04x tx=%08x -> %04x (%d data bytes)",op,transaction,r.code,r.size));}
    private PtpWire.Result q(StringBuilder log,int op,int...params)throws IOException{if(!standard||closed)throw new IOException("Session not open");if(info==null||!info.supports(op))throw new IOException("Operation not advertised: "+PtpWire.hex(op));PtpWire.Result r=wire.query(op,tx++,params);trace(log,op,tx-1,r);return r;}
    private void readStores(StringBuilder log)throws IOException{
        PtpWire.Result r=q(log,0x1004);stores=r.ok()?PtpWire.ids(r.data):null;
        if(stores==null){log.append("\nStorage IDs FAILED (not empty)");return;}
        log.append("\nStorage count: ").append(stores.length);for(int i=0;i<Math.min(4,stores.length);i++){int id=stores[i];log.append("\nStorage ").append(PtpWire.hex(id));if(info.supports(0x1005)){PtpWire.Result sr=q(log,0x1005,id);String storageIssue=UsbCameraCompatibility.storageInfoIssue(sr.code,sr.data==null?0:sr.data.length);if(!storageIssue.isEmpty())log.append("\n ").append(storageIssue);else{ByteBuffer b=PtpWire.le(sr.data);log.append(String.format(Locale.ROOT," type=%04x filesystem=%04x access=%04x capacity=%s free=%s",Short.toUnsignedInt(b.getShort()),Short.toUnsignedInt(b.getShort()),Short.toUnsignedInt(b.getShort()),Long.toUnsignedString(b.getLong()),Long.toUnsignedString(b.getLong())));}}else log.append("\n GetStorageInfo not advertised; capacity/inventory unverified");}
    }
    ProbeEnumeration.Item object(int handle,StringBuilder log)throws IOException{PtpWire.Result r=q(log,0x1008,handle);if(!r.ok())return null;ProbeEnumeration.Item item=PtpWire.objectInfo(handle,r.data);log.append("\nObjectInfo ").append(item.evidence());return item;}
    List<ProbeEnumeration.Item> enumerate(StringBuilder log)throws IOException{return enumerate(log,false);}
    List<ProbeEnumeration.Item> enumerate(StringBuilder log,boolean logicalProbe)throws IOException{readStores(log);int[] scan=logicalProbe?AcquisitionOptions.storageCandidates(info.model,info.version,stores):stores;if(logicalProbe)log.append("\nExplicit read-only S9 logical storage probe; bounded result, not a complete inventory. Select missing captures manually; never replay a prior session handle.");return new ProbeEnumeration(new ProbeEnumeration.Reader(){public int[] handles(int storage,int format,int parent)throws IOException{PtpWire.Result r=q(log,0x1007,storage,format,parent);return r.ok()?PtpWire.ids(r.data):null;}public ProbeEnumeration.Item info(int h)throws IOException{return object(h,log);}public void check()throws IOException{guard.check();}},log).scan(scan);}
    boolean hasEvents(){return event!=null&&!closed;}
    /** Drain before arming; use a quiet interval and a bounded observation window. */
    List<PtpWire.Event> watch(StringBuilder log,long millis,java.util.function.BooleanSupplier stopListening,Runnable armed)throws IOException{
        if(event==null)throw new IOException("No interrupt IN endpoint");ArrayList<PtpWire.Event> result=new ArrayList<>();UsbRequest request=new UsbRequest();boolean pending=false;
        long start=android.os.SystemClock.elapsedRealtime(),last=start,deadline=start+10000;boolean ready=false;int count=0;seen.drain();
        try{if(!request.initialize(connection,event))throw new IOException("Interrupt request initialize failed");ByteBuffer b=ByteBuffer.allocateDirect(Math.max(24,event.getMaxPacketSize()));
            while(android.os.SystemClock.elapsedRealtime()<deadline&&!stopListening.getAsBoolean()){
                guard.check();long now=android.os.SystemClock.elapsedRealtime();if(!ready&&now-last>=2000){ready=true;seen.arm();deadline=now+millis;log.append("\nARMED at +").append(now-start).append("ms; press physical shutter once");armed.run();}
                if(count>=512||seen.full()){log.append("\nEvent safety cap reached; window incomplete");result.clear();break;}
                if(!pending){b.clear();if(!request.queue(b))throw new IOException("Interrupt request queue failed");pending=true;}UsbRequest done;try{done=connection.requestWait(250);}catch(TimeoutException timeout){continue;}if(done!=request){interruptUncertain=true;throw completionError(done);}pending=false;b.flip();byte[] packet=new byte[b.remaining()];b.get(packet);PtpWire.Event e=PtpWire.event(packet);count++;last=android.os.SystemClock.elapsedRealtime();boolean fresh=seen.record(e);log.append(String.format(Locale.ROOT,"\n%s +%dms event %04x tx=%08x params=",ready?"ARMED":"DRAIN",last-start,e.code,e.tx));for(int p:e.params)log.append(PtpWire.hex(p)).append(' ');if(fresh)result.add(e);
            }
        }finally{try{if(pending){request.cancel();try{if(connection.requestWait(1000)!=request){interruptUncertain=true;throw new IOException("Interrupt cancel could not be confirmed");}}catch(TimeoutException e){interruptUncertain=true;throw new IOException("Interrupt cancel timeout; reconnect",e);}}}finally{request.close();}}
        if(!ready){result.clear();log.append("\nDrain did not reach quiet interval; no armed candidates; try again");}
        log.append("\nEvents observed: ").append(count).append("; fresh armed object candidates: ").append(result.size());return result;
    }
    /** Interrupt and bulk ownership are strictly serialized. Batch collection records
     * PENDING before any image reads. No claim that the camera buffer is lossless. */
    interface Tick{void sample()throws IOException;}
    private InterruptPump interruptReader()throws IOException{
        final UsbRequest request=new UsbRequest();final ByteBuffer buffer=ByteBuffer.allocateDirect(Math.max(24,event.getMaxPacketSize()));
        if(!request.initialize(connection,event)){request.close();throw new IOException("Interrupt request initialize failed");}
        return new InterruptPump(new InterruptPump.Link(){
            public boolean queue(){buffer.clear();return request.queue(buffer);}
            public byte[] await(int timeout)throws IOException,TimeoutException{
                if(!physicallyAttached.getAsBoolean())throw new IOException("USB detached before interrupt completion");
                UsbRequest completed=connection.requestWait(timeout);if(completed!=request)throw completionError(completed);
                if(!physicallyAttached.getAsBoolean())throw new IOException("USB detached during interrupt completion");
                buffer.flip();byte[] packet=new byte[buffer.remaining()];buffer.get(packet);return packet;
            }
            public void cancel(){request.cancel();}
            public void close(){request.close();}
        });
    }
    private long lastEventMs;
    static final class NullCompletion extends IOException {final long idleMs;NullCompletion(long idle){super("USB request returned no completion while attached; reconnect and reconcile");idleMs=idle;}}
    private IOException completionError(UsbRequest returned){if(returned==null&&physicallyAttached.getAsBoolean())return new NullCompletion(lastEventMs==0?-1:Math.max(0,android.os.SystemClock.elapsedRealtime()-lastEventMs));return new IOException(!physicallyAttached.getAsBoolean()?"USB detached during request completion":returned==null?"USB request returned no completion while attached; reconnect and reconcile":"Unexpected foreign USB request completion while attached; reconnect and reconcile");}
    private void observeAutomatic(PtpWire.Event e,boolean ready,AutoIntake intake,StringBuilder log,long start)throws IOException{
        lastEventMs=android.os.SystemClock.elapsedRealtime();boolean fresh=e.code==0xc108&&seen.record(e);
        if(e.objectAdded()){
            log.append(String.format(Locale.ROOT,"\nAUTO %s +%dms event %04x tx=%08x handle=%s",ready?"ARMED":"DRAIN",android.os.SystemClock.elapsedRealtime()-start,e.code,e.tx,e.params.length>0?PtpWire.hex(e.params[0]):"none"));
            intake.observe(e,fresh);
        }
        if(log.length()>60000)log.delete(0,log.length()-59000);
    }
    void watchAutomatic(StringBuilder log,java.util.function.BooleanSupplier stop,AutoIntake intake,Tick tick,long quietMs,java.util.function.BooleanSupplier switchDue,Tick switchGroup)throws IOException{
        if(!hasEvents()||!standard)throw new IOException("Open PTP with interrupt endpoint first");
        if(info==null||!info.supports(0x1008)||!info.supports(0x1009))throw new IOException("Object read operations unavailable");
        long start=android.os.SystemClock.elapsedRealtime(),last=start;int count=0;boolean ready=false;seen.drain();BurstSchedule schedule=new BurstSchedule(quietMs);
        lastEventMs=android.os.SystemClock.elapsedRealtime();InterruptPump reader=interruptReader();
        try(InterruptPump owned=reader){
            while(true){
                guard.check();tick.sample();long now=android.os.SystemClock.elapsedRealtime();
                if(stop.getAsBoolean()){
                    if(!ready){PtpWire.Event raced=reader.quiesce();if(raced!=null){count++;observeAutomatic(raced,false,intake,log,start);}intake.journal.record("CONFIG","-","stopBeforeArm=true; no capture window established");break;}
                    if(schedule.beginStop(now)){intake.journal.record("CONFIG","-","stopDrain=started maxMs="+BurstSchedule.STOP_CAP_MS+" quietMs="+schedule.quietMs()+" pendingAtStop="+intake.pending);log.append("\nStop & Drain: stop shooting; completing recorded and buffered notifications");}
                }
                if(schedule.capReached(now))throw new IOException("Stop & Drain time cap; pending or unseen captures require SD reconciliation");
                if(now-start>=2L*60*60*1000||count>=100000||seen.full())throw new IOException("Automatic run safety cap; reconcile SD originals");
                if(!ready&&now-start>=10000)throw new IOException("Drain did not reach quiet interval; not armed");
                if(!ready&&now-last>=2000){
                    PtpWire.Event raced=reader.quiesce();if(raced!=null){count++;last=android.os.SystemClock.elapsedRealtime();observeAutomatic(raced,false,intake,log,start);continue;}
                    ready=true;seen.arm();intake.arm();log.append("\nAUTO ARMED; physical shutter JPEG test");
                }
                if(intake.hasPending())schedule.startCollect(now);
                if(schedule.quiet(now,intake.hasPending())){
                    PtpWire.Event raced=reader.quiesce();if(raced!=null){count++;schedule.observed(now,raced.objectAdded());observeAutomatic(raced,ready,intake,log,start);continue;}
                    intake.journal.record("CONFIG","-","stopDrain=quiet pending=0 quietMs="+schedule.quietMs()+" peakPending="+intake.maxPending);break;
                }
                if(schedule.service(now,intake.hasPending())){
                    PtpWire.Event raced=reader.quiesce();if(raced!=null){count++;last=android.os.SystemClock.elapsedRealtime();observeAutomatic(raced,ready,intake,log,start);}
                    // Never issue bulk commands with an outstanding interrupt request.
                    if(!reader.quiescent())throw new IOException("Interrupt not quiescent; no bulk commands allowed");
                    if(intake.pending>1)intake.prepareWindow(BurstSchedule.PREFLIGHT);intake.processNext();schedule.afterService();continue;
                }
                PtpWire.Event e=reader.poll(schedule.pollMs(intake.hasPending()));
                if(e!=null){count++;last=android.os.SystemClock.elapsedRealtime();schedule.observed(last,e.objectAdded());observeAutomatic(e,ready,intake,log,start);}else {schedule.pollTimeout();
                    long boundaryNow=android.os.SystemClock.elapsedRealtime();
                    if(ready&&!schedule.stopping()&&!stop.getAsBoolean()&&!intake.hasPending()&&GroupSwitch411.quiet(last,boundaryNow)&&switchDue.getAsBoolean()){
                        PtpWire.Event raced=reader.quiesce();
                        if(raced!=null){count++;last=android.os.SystemClock.elapsedRealtime();schedule.observed(last,raced.objectAdded());observeAutomatic(raced,ready,intake,log,start);continue;}
                        if(!reader.quiescent())throw new IOException("Group boundary interrupt not quiescent; reconcile SD");
                        guard.check();if(!stop.getAsBoolean()&&!intake.hasPending()&&switchDue.getAsBoolean())switchGroup.sample();
                    }
                }
            }
        }finally{if(reader.uncertain())interruptUncertain=true;}
        if(intake.hasPending())throw new IOException("Run ended with unresolved queued handles; reconcile SD");
        log.append("\nAutomatic listener stopped after ").append(count).append(" events; peak observed pending ").append(intake.maxPending).append("; camera inventory not proven. Compare SD originals.");
    }
    static final class CopyResult{final File saved,diagnostic;final boolean duplicate,retryable;final JpegStructure.Report structure;final String timing;long transferMs=-1,validationMs=-1,metadataMs=-1;UsbDiagnosticTrace.CopyStage failure=UsbDiagnosticTrace.CopyStage.UNKNOWN;CopyResult(File s,File d){this(s,d,false,false,null,"");}CopyResult(File s,File d,boolean dup,boolean retry){this(s,d,dup,retry,null,"");}CopyResult(File s,File d,boolean dup,boolean retry,JpegStructure.Report structure,String timing){saved=s;diagnostic=d;duplicate=dup;retryable=retry;this.structure=structure;this.timing=timing;}}
    private void settle(int delayMs)throws IOException{long end=android.os.SystemClock.elapsedRealtime()+delayMs;while(android.os.SystemClock.elapsedRealtime()<end){guard.check();android.os.SystemClock.sleep(Math.min(100,Math.max(1,end-android.os.SystemClock.elapsedRealtime())));}}
    ProbeEnumeration.Item stableObject(ProbeEnumeration.Item item,StringBuilder log)throws IOException{ProbeEnumeration.Item first=object(item.handle,log);settle(AcquisitionOptions.CONSERVATIVE_MS);ProbeEnumeration.Item second=object(item.handle,log);if(first==null||!first.same(second)||!first.jpeg()){log.append("\nObjectInfo unavailable or unstable; no download");return null;}if(!item.same(second)){log.append("\nObjectInfo changed since selection; inspect refreshed candidate before download");return second;}return second;}
    CopyResult copy(ProbeEnumeration.Item item,File dir,Quarantine quarantine,boolean retain,StringBuilder log)throws IOException{
        return copy(item,dir,quarantine,retain,log,AcquisitionOptions.CONSERVATIVE_MS);
    }
    CopyResult copy(ProbeEnumeration.Item item,File dir,Quarantine quarantine,boolean retain,StringBuilder log,int delayMs)throws IOException{
        return copy(item,dir,quarantine,retain,log,delayMs,-1);
    }
    CopyResult copy(ProbeEnumeration.Item item,File dir,Quarantine quarantine,boolean retain,StringBuilder log,int delayMs,long firstReadAt)throws IOException{
        return copy(item,dir,quarantine,retain,log,delayMs,firstReadAt,false);
    }
    CopyResult copy(ProbeEnumeration.Item item,File dir,Quarantine quarantine,boolean retain,StringBuilder log,int delayMs,long firstReadAt,boolean overlapConservative)throws IOException{
        if(!item.jpeg()||!info.supports(0x1009))throw new IOException("Not an eligible JPEG / GetObject unavailable");long checkStart=android.os.SystemClock.elapsedRealtime();
        if(overlapConservative&&(!(verifiedS9()||verifiedPanasonicOverlap411())||delayMs!=AcquisitionOptions.CONSERVATIVE_MS||firstReadAt<0||checkStart<firstReadAt||checkStart-firstReadAt>30000))overlapConservative=false;
        int waitedMs=delayMs;ProbeEnumeration.Item before;if(delayMs==AcquisitionOptions.FAST_MS||overlapConservative){waitedMs=BurstSchedule.remainingDelay(delayMs,firstReadAt,android.os.SystemClock.elapsedRealtime());settle(waitedMs);before=object(item.handle,log);}else{before=stableObject(item,log);}if(!item.same(before)){log.append("\nCopy refused: metadata changed; re-read before retry");return new CopyResult(null,null,false,true);}CopyVerifier.checkSize(item.size,dir.getUsableSpace());File part=File.createTempFile("raw-",".part",dir);long start=android.os.SystemClock.elapsedRealtime();long metadataMs=start-checkStart;String sha=null;File diagnostic=null;boolean transferComplete=false;UsbDiagnosticTrace.CopyStage stage=UsbDiagnosticTrace.CopyStage.TRANSFER_OR_SYNC;
        try{
            try(FileOutputStream out=new FileOutputStream(part)){PtpWire.Result r=wire.download(tx++,item.size,out,item.handle);trace(log,0x1009,tx-1,r);r.require();out.getFD().sync();transferComplete=true;}
            long transferMs=android.os.SystemClock.elapsedRealtime()-start;stage=UsbDiagnosticTrace.CopyStage.HASH;sha=CopyVerifier.rawHash(part,item.size);log.append("\nRaw payload bytes=").append(part.length()).append(" SHA-256=").append(sha).append(" elapsedMs=").append(android.os.SystemClock.elapsedRealtime()-start);RepeatHashes.Result repeat=hashes.record(item.handle,sha);log.append("\nSession handle hash check: ").append(repeat);
            stage=UsbDiagnosticTrace.CopyStage.STRUCTURE;JpegStructure.Report structure=JpegStructure.scan(part,guard::check);log.append("\nJPEG structure: ").append(structure);log.append("\nRaw edge bytes: ").append(edges(part));stage=UsbDiagnosticTrace.CopyStage.METADATA_RECHECK;if(!item.same(object(item.handle,log)))throw new IOException("Object changed during copy");stage=UsbDiagnosticTrace.CopyStage.DECODE;ImageValidation.verifyDecode(part,structure,item.width,item.height,guard::check);stage=UsbDiagnosticTrace.CopyStage.REPEAT_CONFLICT;if(repeat==RepeatHashes.Result.CONFLICT||repeat==RepeatHashes.Result.LIMIT)throw new IOException("Repeat download conflict or session comparison limit; not accepted");
            stage=UsbDiagnosticTrace.CopyStage.LOCAL_COMMIT;boolean duplicate=new File(dir,sha+".jpg").isFile();File saved=CopyVerifier.commitChecked(part,dir,item.size,sha);log.append("\nLocally validated candidate (all received bytes retained, no re-encode); SD original equality NOT established for this capture. SHA-256 ").append(sha);String timing="metadataMs="+metadataMs+" transferAndSyncMs="+transferMs+" validationCommitMs="+(android.os.SystemClock.elapsedRealtime()-start-transferMs)+" stabilityDelayMs="+delayMs+" readinessWaitMs="+waitedMs;log.append("\nPERF ").append(timing);CopyResult result=new CopyResult(saved,null,duplicate,false,structure,timing);result.transferMs=transferMs;result.metadataMs=metadataMs;result.validationMs=android.os.SystemClock.elapsedRealtime()-start-transferMs;return result;
        }catch(IOException e){log.append("\nPayload rejected: ").append(e.getMessage());if(part.length()>0&&part.length()<=CopyVerifier.LIMIT){try{if(sha==null)sha=CopyVerifier.rawHash(part,part.length());log.append("\nRejected bytes=").append(part.length()).append(" SHA-256=").append(sha).append(" completePTP=").append(transferComplete);diagnostic=quarantine.keep(part,sha,"Alpha 2.4; "+item.evidence()+"; PTP complete="+transferComplete+"; "+log.substring(Math.max(0,log.length()-20000)),retain);if(diagnostic!=null)log.append("\nRaw diagnostic retained as .bin (NOT ORIGINAL)");else log.append("\nRetention off; rejected bytes discarded");}catch(IOException q){log.append("\nRetention failed: ").append(q.getMessage());}}
            if(wire.broken())throw e;guard.check();CopyResult result=new CopyResult(null,diagnostic);result.failure=stage;return result;
        }finally{if(part.exists())part.delete();}
    }
    private static String edges(File f)throws IOException{try(RandomAccessFile r=new RandomAccessFile(f,"r")){StringBuilder b=new StringBuilder("first=");int n=(int)Math.min(16,r.length());for(int i=0;i<n;i++)b.append(String.format(Locale.ROOT,"%02x",r.readUnsignedByte()));b.append(" last=");r.seek(r.length()-n);for(int i=0;i<n;i++)b.append(String.format(Locale.ROOT,"%02x",r.readUnsignedByte()));return b.toString();}}
    boolean broken(){return wire.broken();}
    void close(StringBuilder log){if(closed)return;try{if(physicallyAttached.getAsBoolean()&&!wire.broken()&&!interruptUncertain&&standard){try{PtpWire.Result r=wire.query(0x1003,tx++);trace(log,0x1003,tx-1,r);closeConfirmed=r.ok();if(!r.ok())log.append("\nCloseSession unconfirmed; reconnect physically");}catch(Exception e){log.append("\nCloseSession failed; reconnect physically");}}else if(!physicallyAttached.getAsBoolean())log.append("\nUSB detached: no CloseSession sent; old connection released");else if(wire.broken()||interruptUncertain)log.append("\nBroken wire or uncertain interrupt ownership: no CloseSession sent; physical reconnect required");}finally{closed=true;try{if(!connection.releaseInterface(face))closeConfirmed=false;}finally{connection.close();}}}
    boolean closeConfirmed(){return closed&&closeConfirmed;}
    @Override public void close(){close(new StringBuilder());}
}
