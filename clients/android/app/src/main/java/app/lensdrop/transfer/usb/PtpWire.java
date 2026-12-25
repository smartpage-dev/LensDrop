package app.lensdrop.transfer.usb;

import java.io.*;
import java.nio.*;
import java.util.*;
import java.util.concurrent.TimeUnit;

/** Independent USB PTP framing; no arbitrary-command UI, data-out, or write operations. */
final class PtpWire {
    static final int OK=0x2001, DATA=2, RESPONSE=3, EVENT=4;
    static final int MAX_META=1024*1024;
    interface Link { int send(byte[] b,int timeout)throws IOException; int receive(byte[] b,int timeout)throws IOException; void check()throws IOException; }
    final Link link; private final byte[] buffer=new byte[16384];private int pos,end;private boolean broken;
    PtpWire(Link link){this.link=link;}
    static ByteBuffer le(byte[] b){return ByteBuffer.wrap(b).order(ByteOrder.LITTLE_ENDIAN);}
    static String hex(int x){return String.format(Locale.ROOT,"0x%08x",x);}
    static boolean allowed(int op){switch(op){case 0x1001:case 0x1002:case 0x1003:case 0x1004:case 0x1005:case 0x1006:case 0x1007:case 0x1008:case 0x1009:return true;default:return false;}}
    static byte[] command(int op,int tx,int... params)throws IOException{if(!allowed(op)||params.length>5)throw new IOException("Operation not allowed");ByteBuffer b=ByteBuffer.allocate(12+params.length*4).order(ByteOrder.LITTLE_ENDIAN);b.putInt(b.capacity()).putShort((short)1).putShort((short)op).putInt(tx);for(int p:params)b.putInt(p);return b.array();}
    static final class Header{final long length;final int type,code,tx;Header(byte[] b)throws IOException{if(b.length!=12)throw new IOException("Invalid header size");ByteBuffer r=le(b);length=Integer.toUnsignedLong(r.getInt());type=Short.toUnsignedInt(r.getShort());code=Short.toUnsignedInt(r.getShort());tx=r.getInt();if(length<12)throw new IOException("Invalid PTP length");}}
    static final class Result{final int code;final byte[] data;final long size;Result(int code,byte[] data,long size){this.code=code;this.data=data;this.size=size;}boolean ok(){return code==OK;}void require()throws IOException{if(!ok())throw new IOException(String.format(Locale.ROOT,"PTP response 0x%04x",code));}}
    boolean broken(){return broken;}
    private int timeout(long deadline)throws IOException{link.check();long left=TimeUnit.NANOSECONDS.toMillis(deadline-System.nanoTime());if(left<=0)throw new IOException("PTP transaction deadline exceeded");return (int)Math.min(5000,Math.max(1,left));}
    private void fill(long deadline)throws IOException{int zeros=0;while(pos==end){int n=link.receive(buffer,timeout(deadline));if(n<0||n>buffer.length)throw new IOException("USB bulk receive failed/timed out");if(n==0){if(++zeros>2)throw new IOException("Repeated empty USB packets");continue;}pos=0;end=n;}}
    private byte[] read(int n,long deadline)throws IOException{byte[] out=new byte[n];int off=0;while(off<n){fill(deadline);int take=Math.min(end-pos,n-off);System.arraycopy(buffer,pos,out,off,take);pos+=take;off+=take;}return out;}
    private void stream(OutputStream out,long n,long deadline)throws IOException{while(n>0){fill(deadline);int take=(int)Math.min(end-pos,n);out.write(buffer,pos,take);pos+=take;n-=take;}}
    Result query(int op,int tx,int...params)throws IOException{return transact(op,tx,MAX_META,-1,null,12000,params);}
    Result download(int tx,long expected,OutputStream out,int handle)throws IOException{if(expected<4||expected>CopyVerifier.LIMIT||out==null)throw new IOException("Unsafe download limit");return transact(0x1009,tx,expected,expected,out,90000,handle);}
    private Result transact(int op,int tx,long cap,long expected,OutputStream output,long time,int...params)throws IOException{
        if(broken)throw new IOException("PTP session must be reopened");byte[] cmd=command(op,tx,params);long deadline=System.nanoTime()+TimeUnit.MILLISECONDS.toNanos(time);try{
            if(pos!=end)throw new IOException("Unexpected buffered PTP data");if(link.send(cmd,timeout(deadline))!=cmd.length)throw new IOException("USB command write incomplete");
            Header h=new Header(read(12,deadline));long size=0;byte[] data=null;
            if(h.type==DATA){if(h.tx!=tx||h.code!=op||h.length-12>cap)throw new IOException("Unexpected or oversized PTP data container");size=h.length-12;if(expected>=0&&size!=expected)throw new IOException("Object size differs from metadata");if(output!=null)stream(output,size,deadline);else data=read((int)size,deadline);h=new Header(read(12,deadline));}
            if(h.type!=RESPONSE||h.tx!=tx||h.length>32||(h.length-12)%4!=0)throw new IOException("Invalid PTP response container");read((int)h.length-12,deadline);if(pos!=end)throw new IOException("Unexpected trailing PTP data");
            if(expected>=0&&h.code==OK&&size!=expected)throw new IOException("Missing object data");return new Result(h.code,data,size);
        }catch(IOException|RuntimeException e){broken=true;throw e;}
    }
    static int[] ids(byte[] data)throws IOException{if(data==null||data.length<4)throw new IOException("Missing PTP array");ByteBuffer b=le(data);long count=Integer.toUnsignedLong(b.getInt());if(count>65536||count*4!=b.remaining())throw new IOException("Invalid PTP array size");int[] ids=new int[(int)count];for(int i=0;i<ids.length;i++)ids[i]=b.getInt();return ids;}
    static final class Cursor {final ByteBuffer b;Cursor(byte[] data)throws IOException{if(data==null)throw new IOException("Missing PTP dataset");b=le(data);}int u16(){return Short.toUnsignedInt(b.getShort());}int i32(){return b.getInt();}String str()throws IOException{int n=Byte.toUnsignedInt(b.get());if(n==0)return "";if(n*2>b.remaining())throw new IOException("Invalid PTP string length");byte[] bytes=new byte[n*2];b.get(bytes);if(bytes[bytes.length-1]!=0||bytes[bytes.length-2]!=0)throw new IOException("Invalid PTP string terminator");return new String(bytes,0,bytes.length-2,java.nio.charset.StandardCharsets.UTF_16LE);}int[] shorts()throws IOException{long n=Integer.toUnsignedLong(i32());if(n>4096||n*2>b.remaining())throw new IOException("Invalid PTP capability array");int[] result=new int[(int)n];for(int i=0;i<n;i++)result[i]=u16();return result;}}
    static final class Info {final int vendor;final int[] operations,events;final String model,version;Info(int vendor,int[] operations,int[] events,String model,String version){this.vendor=vendor;this.operations=operations;this.events=events;this.model=model;this.version=version;}boolean supports(int op){for(int n:operations)if(n==op)return true;return false;}}
    static Info deviceInfo(byte[] data)throws IOException{try{Cursor c=new Cursor(data);c.u16();int vendor=c.i32();c.u16();c.str();c.u16();int[] ops=c.shorts(),events=c.shorts();c.shorts();c.shorts();c.shorts();c.str();String model=c.str(),version=c.str();c.str();return new Info(vendor,ops,events,model,version);}catch(BufferUnderflowException e){throw new IOException("Truncated DeviceInfo",e);}}
    static ProbeEnumeration.Item objectInfo(int handle,byte[] data)throws IOException{try{Cursor c=new Cursor(data);int store=c.i32(),format=c.u16(),protection=c.u16();long size=Integer.toUnsignedLong(c.i32());int thumbFormat=c.u16();long thumbSize=Integer.toUnsignedLong(c.i32());int tw=c.i32(),th=c.i32(),w=c.i32(),h=c.i32(),depth=c.i32(),parent=c.i32(),association=c.u16(),desc=c.i32(),sequence=c.i32();String name=c.str(),created=c.str(),modified=c.str(),keywords=c.str();if(c.b.hasRemaining())throw new IOException("Unexpected ObjectInfo trailing data");return new ProbeEnumeration.Item(handle,store,format,protection,size,thumbFormat,thumbSize,tw,th,w,h,depth,parent,association,desc,sequence,name,created,modified,keywords);}catch(BufferUnderflowException|IllegalArgumentException e){throw new IOException("Truncated ObjectInfo",e);}}
    static final class Event {final int code,tx;final int[] params;Event(int code,int tx,int[] params){this.code=code;this.tx=tx;this.params=params;}boolean objectAdded(){return code==0x4002||code==0xc108||code==0xc109;}}
    static Event event(byte[] data)throws IOException{if(data.length<12||data.length>24)throw new IOException("Invalid event length");Header h=new Header(Arrays.copyOf(data,12));if(h.type!=EVENT||h.length!=data.length||(h.length-12)%4!=0)throw new IOException("Invalid PTP event");ByteBuffer b=le(data);b.position(12);int[] params=new int[b.remaining()/4];for(int i=0;i<params.length;i++)params[i]=b.getInt();return new Event(h.code,h.tx,params);}
}
