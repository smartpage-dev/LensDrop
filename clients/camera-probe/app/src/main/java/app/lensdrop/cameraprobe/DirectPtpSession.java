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
        if(d==null||d.getVendorId()!=0x04da||d.getProductId()!=0x2382)throw new IOException("Raw PTP is limited to observed Panasonic 04da:2382 in Alpha 1.4");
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
    List<ProbeEnumeration.Item> enumerate(StringBuilder log)throws IOException{readStores(log);return new ProbeEnumeration(new ProbeEnumeration.Reader(){public int[] handles(int storage,int format,int parent)throws IOException{PtpWire.Result r=q(log,0x1007,storage,format,parent);return r.ok()?PtpWire.ids(r.data):null;}public ProbeEnumeration.Item info(int h)throws IOException{return object(h,log);}public void check()throws IOException{guard.check();}},log).scan(stores);}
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
    static final class CopyResult{final File saved,diagnostic;CopyResult(File s,File d){saved=s;diagnostic=d;}}
    private void settle()throws IOException{long end=android.os.SystemClock.elapsedRealtime()+2000;while(android.os.SystemClock.elapsedRealtime()<end){guard.check();android.os.SystemClock.sleep(100);}}
    ProbeEnumeration.Item stableObject(ProbeEnumeration.Item item,StringBuilder log)throws IOException{ProbeEnumeration.Item first=object(item.handle,log);settle();ProbeEnumeration.Item second=object(item.handle,log);if(first==null||!first.same(second)||!first.jpeg()){log.append("\nObjectInfo unavailable or unstable; no download");return null;}if(!item.same(second)){log.append("\nObjectInfo changed since selection; inspect refreshed candidate before download");return second;}return second;}
    CopyResult copy(ProbeEnumeration.Item item,File dir,Quarantine quarantine,boolean retain,StringBuilder log)throws IOException{
        if(!item.jpeg()||!info.supports(0x1009))throw new IOException("Not an eligible JPEG / GetObject unavailable");ProbeEnumeration.Item before=stableObject(item,log);if(!item.same(before)){log.append("\nCopy refused: metadata changed; re-read before retry");return new CopyResult(null,null);}CopyVerifier.checkSize(item.size,dir.getUsableSpace());File part=File.createTempFile("raw-",".part",dir);long start=android.os.SystemClock.elapsedRealtime();String sha=null;File diagnostic=null;boolean transferComplete=false;
        try{
            try(FileOutputStream out=new FileOutputStream(part)){PtpWire.Result r=wire.download(tx++,item.size,out,item.handle);trace(log,0x1009,tx-1,r);r.require();out.getFD().sync();transferComplete=true;}
            sha=CopyVerifier.rawHash(part,item.size);log.append("\nRaw payload bytes=").append(part.length()).append(" SHA-256=").append(sha).append(" elapsedMs=").append(android.os.SystemClock.elapsedRealtime()-start);RepeatHashes.Result repeat=hashes.record(item.handle,sha);log.append("\nSession handle hash check: ").append(repeat);
            JpegStructure.Report structure=JpegStructure.scan(part,guard::check);log.append("\nJPEG structure: ").append(structure);log.append("\nRaw edge bytes: ").append(edges(part));if(!item.same(object(item.handle,log)))throw new IOException("Object changed during copy");ImageValidation.verifyDecode(part,structure,item.width,item.height,guard::check);if(repeat==RepeatHashes.Result.CONFLICT||repeat==RepeatHashes.Result.LIMIT)throw new IOException("Repeat download conflict or session comparison limit; not accepted");
            File saved=CopyVerifier.commitChecked(part,dir,item.size,sha);log.append("\nLocally validated candidate (all received bytes retained, no re-encode); SD original equality NOT established for this capture. SHA-256 ").append(sha);return new CopyResult(saved,null);
        }catch(IOException e){log.append("\nPayload rejected: ").append(e.getMessage());if(part.length()>0&&part.length()<=CopyVerifier.LIMIT){try{if(sha==null)sha=CopyVerifier.rawHash(part,part.length());log.append("\nRejected bytes=").append(part.length()).append(" SHA-256=").append(sha).append(" completePTP=").append(transferComplete);diagnostic=quarantine.keep(part,sha,"Alpha 1.4; "+item.evidence()+"; PTP complete="+transferComplete+"; "+log.substring(Math.max(0,log.length()-20000)),retain);if(diagnostic!=null)log.append("\nRaw diagnostic retained as .bin (NOT ORIGINAL)");else log.append("\nRetention off; rejected bytes discarded");}catch(IOException q){log.append("\nRetention failed: ").append(q.getMessage());}}
            if(wire.broken())throw e;guard.check();return new CopyResult(null,diagnostic);
        }finally{if(part.exists())part.delete();}
    }
    private static String edges(File f)throws IOException{try(RandomAccessFile r=new RandomAccessFile(f,"r")){StringBuilder b=new StringBuilder("first=");int n=(int)Math.min(16,r.length());for(int i=0;i<n;i++)b.append(String.format(Locale.ROOT,"%02x",r.readUnsignedByte()));b.append(" last=");r.seek(r.length()-n);for(int i=0;i<n;i++)b.append(String.format(Locale.ROOT,"%02x",r.readUnsignedByte()));return b.toString();}}
    boolean broken(){return wire.broken();}
    void close(StringBuilder log){if(closed)return;try{if(!wire.broken()&&standard){try{PtpWire.Result r=wire.query(0x1003,tx++);trace(log,0x1003,tx-1,r);if(!r.ok())log.append("\nCloseSession unconfirmed; reconnect physically");}catch(Exception e){log.append("\nCloseSession failed; reconnect physically");}}else if(wire.broken())log.append("\nBroken wire: no CloseSession sent; physical reconnect required");}finally{closed=true;try{connection.releaseInterface(face);}finally{connection.close();}}}
    @Override public void close(){close(new StringBuilder());}
}
