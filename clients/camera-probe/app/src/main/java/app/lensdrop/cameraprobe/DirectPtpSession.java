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
    private final Guard guard;private final PtpWire wire;private int tx=1;private boolean standard,extended,closed;
    private PtpWire.Info info;private int[] stores;
    private DirectPtpSession(UsbDeviceConnection connection,UsbInterface face,UsbEndpoint in,UsbEndpoint out,UsbEndpoint event,Guard guard){
        this.connection=connection;this.face=face;this.in=in;this.out=out;this.event=event;this.guard=guard;
        wire=new PtpWire(new PtpWire.Link(){public int send(byte[] b,int timeout){return connection.bulkTransfer(out,b,b.length,timeout);}public int receive(byte[] b,int timeout){return connection.bulkTransfer(in,b,b.length,timeout);}public void check()throws IOException{guard.check();}});
    }
    static DirectPtpSession connect(UsbManager manager,UsbDevice d,Guard guard)throws IOException{
        if(d==null||d.getVendorId()!=0x04da||d.getProductId()!=0x2382)throw new IOException("Raw PTP is limited to observed Panasonic 04da:2382 in Alpha 1.2");
        guard.check();UsbInterface face=null;UsbEndpoint in=null,out=null,event=null;
        for(int i=0;i<d.getInterfaceCount();i++){UsbInterface candidate=d.getInterface(i);if(candidate.getInterfaceClass()!=6)continue;UsbEndpoint a=null,b=null,c=null;
            for(int j=0;j<candidate.getEndpointCount();j++){UsbEndpoint e=candidate.getEndpoint(j);if(e.getType()==UsbConstants.USB_ENDPOINT_XFER_BULK){if(e.getDirection()==UsbConstants.USB_DIR_IN)a=e;else b=e;}else if(e.getType()==UsbConstants.USB_ENDPOINT_XFER_INT&&e.getDirection()==UsbConstants.USB_DIR_IN)c=e;}
            if(a!=null&&b!=null){face=candidate;in=a;out=b;event=c;break;}}
        if(face==null)throw new IOException("No PTP bulk endpoint pair");UsbDeviceConnection connection=manager.openDevice(d);if(connection==null)throw new IOException("USB open failed");
        try{if(!connection.claimInterface(face,false))throw new IOException("PTP interface in use; close Android Files and camera apps; reconnect");}catch(IOException|RuntimeException e){connection.close();throw e;}
        return new DirectPtpSession(connection,face,in,out,event,guard);
    }
    void open(StringBuilder log)throws IOException{
        PtpWire.Result dev=wire.query(0x1001,0);trace(log,0x1001,dev);dev.require();info=PtpWire.deviceInfo(dev.data);
        log.append("\nModel: ").append(redact(info.model)).append("; firmware: ").append(redact(info.version)).append("; vendor extension: ").append(PtpWire.hex(info.vendor));
        log.append("\nOperations:");for(int n:info.operations)log.append(String.format(Locale.ROOT," %04x",n));log.append("\nEvents:");for(int n:info.events)log.append(String.format(Locale.ROOT," %04x",n));
        PtpWire.Result opened=wire.query(0x1002,0,1);trace(log,0x1002,opened);opened.require();standard=true;
        log.append("\nStandard session open. Interrupt IN: ").append(event!=null);readStores(log);
    }
    private static String redact(String s){return s==null?"unknown":s.replaceAll("[\\p{Cntrl}]","?").substring(0,Math.min(s.length(),80));}
    private static void trace(StringBuilder log,int op,PtpWire.Result r){log.append(String.format(Locale.ROOT,"\nPTP %04x -> %04x (%d data bytes)",op,r.code,r.size));}
    private PtpWire.Result q(StringBuilder log,int op,int...params)throws IOException{if(!standard||closed)throw new IOException("Session not open");if(info==null||!info.supports(op))throw new IOException("Operation not advertised: "+PtpWire.hex(op));PtpWire.Result r=wire.query(op,tx++,params);trace(log,op,r);return r;}
    private void readStores(StringBuilder log)throws IOException{
        PtpWire.Result r=q(log,0x1004);stores=r.ok()?PtpWire.ids(r.data):null;
        if(stores==null){log.append("\nStorage IDs FAILED (not empty)");return;}
        log.append("\nStorage count: ").append(stores.length);for(int i=0;i<Math.min(4,stores.length);i++){int id=stores[i];log.append("\nStorage ").append(PtpWire.hex(id));if(info.supports(0x1005)){PtpWire.Result sr=q(log,0x1005,id);if(sr.ok()&&sr.data!=null&&sr.data.length>=26){ByteBuffer b=PtpWire.le(sr.data);log.append(String.format(Locale.ROOT," type=%04x filesystem=%04x access=%04x capacity=%s free=%s",Short.toUnsignedInt(b.getShort()),Short.toUnsignedInt(b.getShort()),Short.toUnsignedInt(b.getShort()),Long.toUnsignedString(b.getLong()),Long.toUnsignedString(b.getLong())));}}}
    }
    boolean canExtend(){if(!standard||extended||closed||info==null||!"DC-S9".equalsIgnoreCase(info.model)||!info.supports(0x9102)||!info.supports(0x9103)||stores==null)return false;for(int s:stores)if(s==0x00010001)return true;return false;}
    void extend(StringBuilder log)throws IOException{if(!canExtend())throw new IOException("Extended session is not eligible: requires DC-S9, advertised 9102/9103 and storage 00010001");PtpWire.Result r=q(log,0x9102,0x00010001);r.require();extended=true;log.append("\nExperimental Panasonic session opened; behavior not hardware validated");readStores(log);}
    ProbeEnumeration.Item object(int handle,StringBuilder log)throws IOException{PtpWire.Result r=q(log,0x1008,handle);if(!r.ok())return null;return PtpWire.objectInfo(handle,r.data);}
    List<ProbeEnumeration.Item> enumerate(StringBuilder log)throws IOException{readStores(log);return new ProbeEnumeration(new ProbeEnumeration.Reader(){public int[] handles(int storage,int format,int parent)throws IOException{PtpWire.Result r=q(log,0x1007,storage,format,parent);return r.ok()?PtpWire.ids(r.data):null;}public ProbeEnumeration.Item info(int h)throws IOException{return object(h,log);}public void check()throws IOException{guard.check();}},log).scan(stores);}
    boolean hasEvents(){return event!=null&&!closed;}
    /** Interrupt-only observation. No automatic event ACK, capture, property writes or transfers. */
    List<PtpWire.Event> watch(StringBuilder log,long millis)throws IOException{
        if(event==null)throw new IOException("No interrupt IN endpoint");long end=android.os.SystemClock.elapsedRealtime()+millis;ArrayList<PtpWire.Event> result=new ArrayList<>();UsbRequest request=new UsbRequest();boolean pending=false;
        try{if(!request.initialize(connection,event))throw new IOException("Interrupt request initialize failed");ByteBuffer b=ByteBuffer.allocateDirect(Math.max(24,event.getMaxPacketSize()));
            while(android.os.SystemClock.elapsedRealtime()<end&&result.size()<40){guard.check();if(!pending){b.clear();if(!request.queue(b))throw new IOException("Interrupt request queue failed");pending=true;}UsbRequest done;try{done=connection.requestWait(500);}catch(TimeoutException timeout){continue;}if(done!=request)throw new IOException("Unexpected USB request completion");pending=false;b.flip();byte[] packet=new byte[b.remaining()];b.get(packet);PtpWire.Event e=PtpWire.event(packet);result.add(e);log.append(String.format(Locale.ROOT,"\nEvent %04x tx=%08x params=",e.code,e.tx));for(int p:e.params)log.append(PtpWire.hex(p)).append(' ');if(e.objectAdded())log.append(" [object candidate; not proof of SD save]");}
        }finally{try{if(pending){request.cancel();try{if(connection.requestWait(1000)!=request)throw new IOException("Interrupt cancel could not be confirmed");}catch(TimeoutException e){throw new IOException("Interrupt cancel timeout; reconnect",e);}}}finally{request.close();}}
        log.append("\nEvents observed: ").append(result.size()).append(" (may include pre-existing queued events)");return result;
    }
    File copy(ProbeEnumeration.Item item,File dir,StringBuilder log)throws IOException{if(!item.jpeg()||!info.supports(0x1009))throw new IOException("Not an eligible JPEG / GetObject unavailable");ProbeEnumeration.Item before=object(item.handle,log);if(!item.same(before))throw new IOException("Object changed; enumerate or observe again");CopyVerifier.checkSize(item.size,dir.getUsableSpace());File part=File.createTempFile("raw-",".part",dir);long start=android.os.SystemClock.elapsedRealtime();try{try(FileOutputStream out=new FileOutputStream(part)){PtpWire.Result r=wire.download(tx++,item.size,out,item.handle);trace(log,0x1009,r);r.require();out.getFD().sync();}guard.check();if(!item.same(object(item.handle,log)))throw new IOException("Object changed during copy");File saved=CopyVerifier.commit(part,dir,item.size);log.append("\nLocal verified copy: ").append(item.size).append(" bytes in ").append(android.os.SystemClock.elapsedRealtime()-start).append(" ms; SHA-256 ").append(saved.getName().replace(".jpg",""));return saved;}finally{if(part.exists())part.delete();}}
    boolean broken(){return wire.broken();}
    @Override public void close(){if(closed)return;try{if(!wire.broken()&&standard){if(extended)try{wire.query(0x9103,tx++);}catch(Exception ignored){}if(!wire.broken())try{wire.query(0x1003,tx++);}catch(Exception ignored){}}}finally{closed=true;try{connection.releaseInterface(face);}finally{connection.close();}}}
}
