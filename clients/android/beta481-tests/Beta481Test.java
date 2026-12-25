package app.lensdrop.transfer;
import java.util.*;import java.io.*;
public final class Beta481Test {
 static int n; static void ck(boolean a,String s){if(!a)throw new AssertionError(s);n++;}
 static final String S="https://example.org|event-a|device-a",ID="11111111-1111-4111-8111-111111111111",D="22222222-2222-4222-8222-222222222222",URL="https://example.org/p/"+"a".repeat(32);
 static double swing(GameBoyPhoto48.Raster r){double lo=1,hi=0;for(int y=0;y<r.height;y++){int k=0;for(int x=0;x<r.width;x++)if(r.black(x,y))k++;double v=k/(double)r.width;lo=Math.min(lo,v);hi=Math.max(hi,v);}return hi-lo;}
 static int locate(byte[] a,byte[] b){outer:for(int i=0;i<=a.length-b.length;i++){for(int j=0;j<b.length;j++)if(a[i+j]!=b[j])continue outer;return i;}return -1;}
 public static void main(String[] args)throws Exception{
  double worst=0;for(boolean gentle:new boolean[]{false,true})for(GameBoyPhoto48.Aspect a:GameBoyPhoto48.Aspect.values())for(int v=0;v<256;v++){
   byte[] gray=new byte[128*a.height];Arrays.fill(gray,(byte)v);GameBoyPhoto48.Raster r=GameBoyPhoto48.render(gray,a,GameBoyPhoto48.Size.COMPACT,false,0,100,gentle,true);double s=swing(r);worst=Math.max(worst,s);ck(s<=.10,"compact balanced uniform row swing "+v+" "+s);
  }System.out.println("Worst actual compact per-row uniform-gray swing: "+worst);
  TicketLayout48 l=new TicketLayout48();java.util.Properties old=l.serialize();old.remove("balanced");old.remove("photoGap");old.remove("footerGap");old.remove("profile");TicketLayout48 migrated=TicketLayout48.parse(old);ck(!migrated.rowBalanced&&migrated.profile==TicketWirePacing.Profile.SAFE&&migrated.footerGap==0,"old default");
  l.photo=true;l.rowBalanced=true;l.profile=TicketWirePacing.Profile.FAST;l.photoGap=16;l.footerGap=24;TicketLayout48 saved=TicketLayout48.parse(l.serialize());ck(saved.rowBalanced&&saved.profile==l.profile&&saved.photoGap==16&&saved.footerGap==24,"new roundtrip");
  byte[] packet=TicketPacket48.diagnostic(l).bytes();byte[] nativeQr=TicketProtocol.nativeQr(TicketPacket48.TEST_URL);int qr=locate(packet,nativeQr);ck(qr>3&&packet[qr-3]==27&&packet[qr-2]==74&&packet[qr-1]==16,"photo gap before QR");ck(packet[qr+nativeQr.length]==27&&packet[qr+nativeQr.length+1]==74&&packet[qr+nativeQr.length+2]==24,"footer gap after QR");
  long[] delays={60,30,20};int[] chunks={64,128,128};for(TicketWirePacing.Profile p:TicketWirePacing.Profile.values()){
   TicketWirePacing.Plan plan=TicketWirePacing.plan(packet,128,20,p);ck(plan.chunk==chunks[p.ordinal()]&&plan.delay==delays[p.ordinal()]&&plan.drain==2200&&plan.timeoutSeconds==90,"profile plan");
   ByteArrayOutputStream out=new ByteArrayOutputStream();TicketWirePacing.Stats st=new TicketWirePacing.Stats();List<Long> sleeps=new ArrayList<>();List<Integer> progress=new ArrayList<>();TicketWirePacing.write(out,packet,plan,()->{},()->{},sleeps::add,st,(a,b,c)->{ck(a<=b&&b==packet.length,"progress range");progress.add(a);});ck(Arrays.equals(out.toByteArray(),packet),"exact bytes");ck(st.bytes==packet.length&&st.calls>0&&st.drainMs==2200&&st.settleMs==1200,"stats");ck(st.sleepMs+st.drainMs+st.settleMs==sleeps.stream().mapToLong(x->x).sum(),"sleep stats");ck(progress.get(progress.size()-1)==packet.length,"final progress");
   byte[] qrOnly=TicketProtocol.packet(S,ID,D,"S0001",URL);TicketWirePacing.Plan qp=TicketWirePacing.plan(qrOnly,128,20,p);ck(!qp.photo&&qp.chunk==128&&qp.delay==20&&qp.drain==400&&qp.timeoutSeconds==30,"QR-only unchanged");
  }
  System.out.println("PASS Beta481 renderer/profile/spacing/telemetry: "+n+" assertions");
 }
}
