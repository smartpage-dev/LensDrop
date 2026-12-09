package app.lensdrop.cameraprobe;
import java.io.*;import java.nio.*;import java.nio.file.*;import java.security.*;import java.util.*;
/** Drives the CURRENT PtpWire through a fake that models USB bulk-IN transfer semantics:
 *  device emits packets <= wMaxPacketSize; a host transfer completes on a short packet/ZLP or when the
 *  request buffer is full; if the device has nothing more, the host transfer fails (timeout, -1). */
public final class PtpWireUsbSemanticsTest {
  static final int MPS=512;
  static final class UsbFake implements PtpWire.Link { final ArrayDeque<byte[]> packets=new ArrayDeque<>();int checks,receives,maxReturned;
    public int send(byte[] b,int t){return b.length;}
    public int receive(byte[] b,int t){receives++;int n=0;while(true){byte[] p=packets.peekFirst();if(p==null)return n==0?-1:-1;if(n+p.length>b.length){if(n==b.length)return n;return -1;}packets.removeFirst();System.arraycopy(p,0,b,n,p.length);n+=p.length;if(p.length<MPS||n==b.length){maxReturned=Math.max(maxReturned,n);return n;}}}
    public void check(){checks++;} }
  static byte[] hdr(long len,int type,int code,int tx){return ByteBuffer.allocate(12).order(ByteOrder.LITTLE_ENDIAN).putInt((int)len).putShort((short)type).putShort((short)code).putInt(tx).array();}
  static void packetize(UsbFake f,byte[] data,boolean zlp){for(int o=0;o<data.length;o+=MPS)f.packets.add(Arrays.copyOfRange(data,o,Math.min(data.length,o+MPS)));if(zlp&&data.length%MPS==0)f.packets.add(new byte[0]);}
  static String sha(byte[] b)throws Exception{return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(b)).substring(0,16);}
  static String run(String name,byte[] payload,boolean splitHeader,boolean zlp,byte[] extra)throws Exception{
    UsbFake f=new UsbFake();byte[] h=hdr(12+payload.length,2,0x1009,5);
    if(splitHeader){f.packets.add(h);packetize(f,payload,zlp);}else{ByteArrayOutputStream c=new ByteArrayOutputStream();c.write(h);c.write(payload);if(extra!=null)c.write(extra);packetize(f,c.toByteArray(),zlp);}
    f.packets.add(hdr(12,3,0x2001,5));ByteArrayOutputStream out=new ByteArrayOutputStream();String r;
    try{PtpWire.Result res=new PtpWire(f).download(5,payload.length,out,0x12198cf8);r=String.format(Locale.ROOT,"OK code=%04x bytes=%d exact=%b sha=%s",res.code,out.size(),Arrays.equals(out.toByteArray(),payload),sha(out.toByteArray()));}
    catch(IOException e){r="REJECTED: "+e.getMessage();}
    return String.format(Locale.ROOT,"%-48s %-70s receives=%d checks=%d maxTransfer=%d",name,r,f.receives,f.checks,f.maxReturned);}
  static void require(String s,boolean ok){if(ok?!s.contains("OK code=2001")||!s.contains("exact=true"):!s.contains("REJECTED:"))throw new AssertionError(s);System.out.println(s);}
  public static void main(String[] a)throws Exception{
    byte[] p=Files.readAllBytes(Paths.get(a[0]));if(p.length!=557568)throw new AssertionError("fixture size");
    require(run("S1 contiguous header+payload (total=557580)",p,false,true,null),true);
    require(run("S2 split 12-byte header, payload%512==0, ZLP",p,true,true,null),true);
    require(run("S3 split header, payload%512==0, NO ZLP",p,true,false,null),true);
    byte[] q=Arrays.copyOf(p,16384*34-12);
    require(run("S4 contiguous, total%16384==0, ZLP",q,false,true,null),true);
    byte[] r=Arrays.copyOf(p,16384*34);
    require(run("S5 split header, payload%16384==0, ZLP",r,true,true,null),true);
    require(run("S6 device sends 4 bytes beyond container length",p,false,true,new byte[]{0,0,0,0}),false);
    UsbFake stall=new UsbFake();stall.packets.add(hdr(12+p.length,2,0x1009,5));packetize(stall,Arrays.copyOf(p,300000),false);String s;
    try{new PtpWire(stall).download(5,p.length,new ByteArrayOutputStream(),1);s="unexpected OK";}catch(IOException e){s="REJECTED: "+e.getMessage();}
    require(String.format("%-48s %s","S7 device stalls mid data phase",s),false);
    UsbFake split=new UsbFake();byte[] h=hdr(12+p.length,2,0x1009,5);split.packets.add(Arrays.copyOfRange(h,0,8));split.packets.add(Arrays.copyOfRange(h,8,12));packetize(split,p,true);split.packets.add(hdr(12,3,0x2001,5));ByteArrayOutputStream data=new ByteArrayOutputStream();if(!new PtpWire(split).download(5,p.length,data,1).ok()||!Arrays.equals(p,data.toByteArray()))throw new AssertionError("split header failed");System.out.println("S8 split 8+4 header: byte-exact");
    final long cap=CopyVerifier.LIMIT; final byte[] hh=hdr(12+cap,2,0x1009,6),rr=hdr(12,3,0x2001,6);final long[] left={cap},written={0};PtpWire.Link large=new PtpWire.Link(){int step;public int send(byte[] v,int t){return v.length;}public int receive(byte[] v,int t){if(step++==0){System.arraycopy(hh,0,v,0,12);return 12;}if(left[0]>0){int n=(int)Math.min(left[0],v.length);Arrays.fill(v,0,n,(byte)17);left[0]-=n;return n;}if(step==2+cap/16384)return 0;System.arraycopy(rr,0,v,0,12);return 12;}public void check(){}};OutputStream sink=new OutputStream(){public void write(int v){if(v!=17)throw new AssertionError();written[0]++;}public void write(byte[] v,int o,int n){for(int i=o;i<o+n;i++)if(v[i]!=17)throw new AssertionError();written[0]+=n;}};if(!new PtpWire(large).download(6,cap,sink,1).ok()||written[0]!=cap)throw new AssertionError("64MiB boundary failed");System.out.println("S9 64 MiB streamed object: byte-exact");
    UsbFake fail=new UsbFake();fail.packets.add(hdr(12+p.length,2,0x1009,5));packetize(fail,Arrays.copyOf(p,300000),false);PtpWire wire=new PtpWire(fail);try{wire.download(5,p.length,new ByteArrayOutputStream(),1);throw new AssertionError();}catch(IOException expected){}if(!wire.broken())throw new AssertionError();try{wire.query(0x1003,6);throw new AssertionError();}catch(IOException expected){}System.out.println("S10 broken wire refuses further commands");
  }
}
