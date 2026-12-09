package app.lensdrop.cameraprobe;

import android.hardware.usb.*;
import java.io.*;
import java.nio.*;
import java.util.*;
import java.util.concurrent.TimeoutException;

/** Exclusive USB interface ownership. All calls are serialized on the probe worker. */
final class DirectPtpSession implements AutoCloseable {
    interface Guard{void check()throws IOException;}
    private final UsbDeviceConnection connection; private final UsbInterface face; private final UsbEndpoint in,out,event;
    private final Guard guard;private final PtpWire wire;private int tx=1;private boolean standard,closed;
    private PtpWire.Info info;private int[] stores;private final EventGate seen=new EventGate();private final RepeatHashes hashes=new RepeatHashes();
    private DirectPtpSession(UsbDeviceConnection connection,UsbInterface face,UsbEndpoint in,UsbEndpoint out,UsbEndpoint event,Guard guard){
        this.connection=connection;this.face=face;this.in=in;this.out=out;this.event=event;this.guard=guard;
        wire=new PtpWire(new PtpWire.Link(){public int send(byte[] b,int timeout){return connection.bulkTransfer(out,b,b.length,timeout);}public int receive(byte[] b,int timeout){return connection.bulkTransfer(in,b,b.length,timeout);}public void check()throws IOException{guard.check();}});
    }
    static DirectPtpSession connect(UsbManager manager,UsbDevice d,Guard guard)throws IOException{
        if(d==null||d.getVendorId()!=0x04da||d.getProductId()!=0x2382)throw new IOException("Raw PTP is limited to observed Panasonic 04da:2382 in Alpha 2.1");
        guard.check();UsbInterface face=null;UsbEndpoint in=null,out=null,event=null;
        for(int i=0;i<d.getInterfaceCount();i++){UsbInterface candidate=d.getInterface(i);if(candidate.getInterfaceClass()!=6)continue;UsbEndpoint a=null,b=null,c=null;
            for(int j=0;j<candidate.getEndpointCount();j++){UsbEndpoint e=candidate.getEndpoint(j);if(e.getType()==UsbConstants.USB_ENDPOINT_XFER_BULK){if(e.getDirection()==UsbConstants.USB_DIR_IN)a=e;else b=e;}else if(e.getType()==UsbConstants.USB_ENDPOINT_XFER_INT&&e.getDirection()==UsbConstants.USB_DIR_IN)c=e;}
            if(a!=null&&b!=null){face=candidate;in=a;out=b;event=c;break;}}
        if(face==null)throw new IOException("No PTP bulk endpoint pair");UsbDeviceConnection connection=manager.openDevice(d);if(connection==null)throw new IOException("USB open failed");
        try{if(!connection.claimInterface(face,false))throw new IOException("PTP interface in use; close Android Files and camera apps; reconnect");}catch(IOException|RuntimeException e){connection.close();throw e;}
        return new DirectPtpSession(connection,face,in,out,event,guard);
    }
    void open(StringBuilder log)throws IOException{
        PtpWire.Result dev=wire.query(0x1001,0);trace(log,0x1001,0,dev);dev.require();info=PtpWire.deviceInfo(dev.data);
        log.append("\nModel: ").append(redact(info.model)).append("; firmware: ").append(redact(info.version)).append("; vendor extension: ").append(PtpWire.hex(info.vendor));
        if(!"DC-S9".equalsIgnoreCase(info.model)||info.vendor!=0x1c)throw new IOException("Only observed DC-S9 Panasonic vendor profile allowed");
        log.append("\nOperations:");for(int n:info.operations)log.append(String.format(Locale.ROOT," %04x",n));log.append("\nEvents:");for(int n:info.events)log.append(String.format(Locale.ROOT," %04x",n));
        PtpWire.Result opened=wire.query(0x1002,0,1);trace(log,0x1002,0,opened);if(opened.code==0x201e)throw new IOException("Session already open (201E): close Files/other apps, unplug and power-cycle camera; no foreign session closed");opened.require();standard=true;
        log.append("\nStandard session open. Interrupt IN: ").append(event!=null);readStores(log);
    }
    private static String redact(String s){return s==null?"unknown":s.replaceAll("[\\p{Cntrl}]","?").substring(0,Math.min(s.length(),80));}
    private static void trace(StringBuilder log,int op,int transaction,PtpWire.Result r){log.append(String.format(Locale.ROOT,"\nPTP %04x tx=%08x -> %04x (%d data bytes)",op,transaction,r.code,r.size));}
    private PtpWire.Result q(StringBuilder log,int op,int...params)throws IOException{if(!standard||closed)throw new IOException("Session not open");if(info==null||!info.supports(op))throw new IOException("Operation not advertised: "+PtpWire.hex(op));PtpWire.Result r=wire.query(op,tx++,params);trace(log,op,tx-1,r);return r;}
    private void readStores(StringBuilder log)throws IOException{
        PtpWire.Result r=q(log,0x1004);stores=r.ok()?PtpWire.ids(r.data):null;
        if(stores==null){log.append("\nStorage IDs FAILED (not empty)");return;}
        log.append("\nStorage count: ").append(stores.length);for(int i=0;i<Math.min(4,stores.length);i++){int id=stores[i];log.append("\nStorage ").append(PtpWire.hex(id));if(info.supports(0x1005)){PtpWire.Result sr=q(log,0x1005,id);if(sr.ok()&&sr.data!=null&&sr.data.length>=26){ByteBuffer b=PtpWire.le(sr.data);log.append(String.format(Locale.ROOT," type=%04x filesystem=%04x access=%04x capacity=%s free=%s",Short.toUnsignedInt(b.getShort()),Short.toUnsignedInt(b.getShort()),Short.toUnsignedInt(b.getShort()),Long.toUnsignedString(b.getLong()),Long.toUnsignedString(b.getLong())));}}}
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
                if(!pending){b.clear();if(!request.queue(b))throw new IOException("Interrupt request queue failed");pending=true;}UsbRequest done;try{done=connection.requestWait(250);}catch(TimeoutException timeout){continue;}if(done!=request)throw new IOException("Unexpected USB request completion");pending=false;b.flip();byte[] packet=new byte[b.remaining()];b.get(packet);PtpWire.Event e=PtpWire.event(packet);count++;last=android.os.SystemClock.elapsedRealtime();boolean fresh=seen.record(e);log.append(String.format(Locale.ROOT,"\n%s +%dms event %04x tx=%08x params=",ready?"ARMED":"DRAIN",last-start,e.code,e.tx));for(int p:e.params)log.append(PtpWire.hex(p)).append(' ');if(fresh)result.add(e);
            }
        }finally{try{if(pending){request.cancel();try{if(connection.requestWait(1000)!=request)throw new IOException("Interrupt cancel could not be confirmed");}catch(TimeoutException e){throw new IOException("Interrupt cancel timeout; reconnect",e);}}}finally{request.close();}}
        if(!ready){result.clear();log.append("\nDrain did not reach quiet interval; no armed candidates; try again");}
        log.append("\nEvents observed: ").append(count).append("; fresh armed object candidates: ").append(result.size());return result;
    }
    /** Arm once, then continuously process C108 notifications. One USB worker, no overlapping
     * bulk and pending interrupt requests. The camera may buffer events while an object is read;
     * this is an experimental assumption, not a guarantee of lossless burst capture. */
    interface Tick{void sample()throws IOException;}
    void watchAutomatic(StringBuilder log,java.util.function.BooleanSupplier stop,AutoIntake intake,Tick tick)throws IOException{
        if(!hasEvents()||!standard)throw new IOException("Open PTP with interrupt endpoint first");
        if(info==null||!info.supports(0x1008)||!info.supports(0x1009))throw new IOException("Object read operations unavailable");
        UsbRequest request=new UsbRequest();boolean pending=false,ready=false;long start=android.os.SystemClock.elapsedRealtime(),last=start,lastObject=start,stopAt=-1;int count=0;seen.drain();
        ByteBuffer b=ByteBuffer.allocateDirect(Math.max(24,event.getMaxPacketSize()));
        try{
            if(!request.initialize(connection,event))throw new IOException("Interrupt request initialize failed");
            while(true){
                guard.check();tick.sample();long now=android.os.SystemClock.elapsedRealtime();
                if(stop.getAsBoolean()){if(!ready)break;if(stopAt<0){stopAt=now;log.append("\nStop requested; finish buffered notifications; do not shoot");}if(now-Math.max(stopAt,lastObject)>=2000)break;if(now-stopAt>=60000)throw new IOException("Stop grace cap; reconcile possible missing events");}
                if(!ready&&now-last>=2000){ready=true;seen.arm();intake.arm();log.append("\nAUTO ARMED; physical shutter JPEG test");}
                if(!ready&&now-start>=10000)throw new IOException("Drain did not reach quiet interval; not armed");
                if(now-start>=2L*60*60*1000||count>=100000||seen.full())throw new IOException("Automatic run safety cap; reconcile SD originals");
                if(!pending){b.clear();if(!request.queue(b))throw new IOException("Interrupt queue failed");pending=true;}
                UsbRequest done;try{done=connection.requestWait(250);}catch(TimeoutException timeout){continue;}
                if(done!=request)throw new IOException("Unexpected USB request completion");pending=false;b.flip();byte[] packet=new byte[b.remaining()];b.get(packet);
                PtpWire.Event e=PtpWire.event(packet);count++;last=android.os.SystemClock.elapsedRealtime();
                boolean fresh=e.code==0xc108&&seen.record(e);
                if(e.objectAdded()){
                    lastObject=last;
                    log.append(String.format(Locale.ROOT,"\nAUTO %s +%dms event %04x tx=%08x handle=%s",ready?"ARMED":"DRAIN",last-start,e.code,e.tx,e.params.length>0?PtpWire.hex(e.params[0]):"none"));
                    intake.event(e,fresh);
                    lastObject=android.os.SystemClock.elapsedRealtime();
                }
                if(log.length()>60000)log.delete(0,log.length()-59000);
            }
        }finally{
            try{if(pending){request.cancel();try{if(connection.requestWait(1000)!=request)throw new IOException("Interrupt cancellation not confirmed");if(b.position()>0)throw new IOException("Event completed at listener stop; possible unprocessed notification; reconcile SD");}catch(TimeoutException e){throw new IOException("Interrupt cancellation timeout; reconnect",e);}}}finally{request.close();}
        }
        log.append("\nAutomatic listener stopped after ").append(count).append(" events; no assertion of full camera event inventory. Compare SD originals.");
    }
    static final class CopyResult{final File saved,diagnostic;final boolean duplicate,retryable;final JpegStructure.Report structure;final String timing;CopyResult(File s,File d){this(s,d,false,false,null,"");}CopyResult(File s,File d,boolean dup,boolean retry){this(s,d,dup,retry,null,"");}CopyResult(File s,File d,boolean dup,boolean retry,JpegStructure.Report structure,String timing){saved=s;diagnostic=d;duplicate=dup;retryable=retry;this.structure=structure;this.timing=timing;}}
    private void settle(int delayMs)throws IOException{long end=android.os.SystemClock.elapsedRealtime()+delayMs;while(android.os.SystemClock.elapsedRealtime()<end){guard.check();android.os.SystemClock.sleep(Math.min(100,Math.max(1,end-android.os.SystemClock.elapsedRealtime())));}}
    ProbeEnumeration.Item stableObject(ProbeEnumeration.Item item,StringBuilder log)throws IOException{ProbeEnumeration.Item first=object(item.handle,log);settle(AcquisitionOptions.CONSERVATIVE_MS);ProbeEnumeration.Item second=object(item.handle,log);if(first==null||!first.same(second)||!first.jpeg()){log.append("\nObjectInfo unavailable or unstable; no download");return null;}if(!item.same(second)){log.append("\nObjectInfo changed since selection; inspect refreshed candidate before download");return second;}return second;}
    CopyResult copy(ProbeEnumeration.Item item,File dir,Quarantine quarantine,boolean retain,StringBuilder log)throws IOException{
        return copy(item,dir,quarantine,retain,log,AcquisitionOptions.CONSERVATIVE_MS);
    }
    CopyResult copy(ProbeEnumeration.Item item,File dir,Quarantine quarantine,boolean retain,StringBuilder log,int delayMs)throws IOException{
        if(!item.jpeg()||!info.supports(0x1009))throw new IOException("Not an eligible JPEG / GetObject unavailable");long checkStart=android.os.SystemClock.elapsedRealtime();
        ProbeEnumeration.Item before;if(delayMs==AcquisitionOptions.FAST_MS){settle(delayMs);before=object(item.handle,log);}else{before=stableObject(item,log);}if(!item.same(before)){log.append("\nCopy refused: metadata changed; re-read before retry");return new CopyResult(null,null,false,true);}CopyVerifier.checkSize(item.size,dir.getUsableSpace());File part=File.createTempFile("raw-",".part",dir);long start=android.os.SystemClock.elapsedRealtime();long metadataMs=start-checkStart;String sha=null;File diagnostic=null;boolean transferComplete=false;
        try{
            try(FileOutputStream out=new FileOutputStream(part)){PtpWire.Result r=wire.download(tx++,item.size,out,item.handle);trace(log,0x1009,tx-1,r);r.require();out.getFD().sync();transferComplete=true;}
            long transferMs=android.os.SystemClock.elapsedRealtime()-start;sha=CopyVerifier.rawHash(part,item.size);log.append("\nRaw payload bytes=").append(part.length()).append(" SHA-256=").append(sha).append(" elapsedMs=").append(android.os.SystemClock.elapsedRealtime()-start);RepeatHashes.Result repeat=hashes.record(item.handle,sha);log.append("\nSession handle hash check: ").append(repeat);
            JpegStructure.Report structure=JpegStructure.scan(part,guard::check);log.append("\nJPEG structure: ").append(structure);log.append("\nRaw edge bytes: ").append(edges(part));if(!item.same(object(item.handle,log)))throw new IOException("Object changed during copy");ImageValidation.verifyDecode(part,structure,item.width,item.height,guard::check);if(repeat==RepeatHashes.Result.CONFLICT||repeat==RepeatHashes.Result.LIMIT)throw new IOException("Repeat download conflict or session comparison limit; not accepted");
            boolean duplicate=new File(dir,sha+".jpg").isFile();File saved=CopyVerifier.commitChecked(part,dir,item.size,sha);log.append("\nLocally validated candidate (all received bytes retained, no re-encode); SD original equality NOT established for this capture. SHA-256 ").append(sha);String timing="metadataMs="+metadataMs+" transferAndSyncMs="+transferMs+" validationCommitMs="+(android.os.SystemClock.elapsedRealtime()-start-transferMs)+" stabilityDelayMs="+delayMs;log.append("\nPERF ").append(timing);return new CopyResult(saved,null,duplicate,false,structure,timing);
        }catch(IOException e){log.append("\nPayload rejected: ").append(e.getMessage());if(part.length()>0&&part.length()<=CopyVerifier.LIMIT){try{if(sha==null)sha=CopyVerifier.rawHash(part,part.length());log.append("\nRejected bytes=").append(part.length()).append(" SHA-256=").append(sha).append(" completePTP=").append(transferComplete);diagnostic=quarantine.keep(part,sha,"Alpha 2.1; "+item.evidence()+"; PTP complete="+transferComplete+"; "+log.substring(Math.max(0,log.length()-20000)),retain);if(diagnostic!=null)log.append("\nRaw diagnostic retained as .bin (NOT ORIGINAL)");else log.append("\nRetention off; rejected bytes discarded");}catch(IOException q){log.append("\nRetention failed: ").append(q.getMessage());}}
            if(wire.broken())throw e;guard.check();return new CopyResult(null,diagnostic);
        }finally{if(part.exists())part.delete();}
    }
    private static String edges(File f)throws IOException{try(RandomAccessFile r=new RandomAccessFile(f,"r")){StringBuilder b=new StringBuilder("first=");int n=(int)Math.min(16,r.length());for(int i=0;i<n;i++)b.append(String.format(Locale.ROOT,"%02x",r.readUnsignedByte()));b.append(" last=");r.seek(r.length()-n);for(int i=0;i<n;i++)b.append(String.format(Locale.ROOT,"%02x",r.readUnsignedByte()));return b.toString();}}
    boolean broken(){return wire.broken();}
    void close(StringBuilder log){if(closed)return;try{if(!wire.broken()&&standard){try{PtpWire.Result r=wire.query(0x1003,tx++);trace(log,0x1003,tx-1,r);if(!r.ok())log.append("\nCloseSession unconfirmed; reconnect physically");}catch(Exception e){log.append("\nCloseSession failed; reconnect physically");}}else if(wire.broken())log.append("\nBroken wire: no CloseSession sent; physical reconnect required");}finally{closed=true;try{connection.releaseInterface(face);}finally{connection.close();}}}
    @Override public void close(){close(new StringBuilder());}
}
