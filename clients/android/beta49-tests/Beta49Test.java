package app.lensdrop.transfer;
import java.util.*;
import java.nio.charset.StandardCharsets;
import java.io.ByteArrayOutputStream;
public final class Beta49Test {
    static int n;static void ok(boolean b,String why){if(!b)throw new AssertionError(why);n++;}
    static byte[] ascii(String s){return s.getBytes(StandardCharsets.US_ASCII);}
    static int at(byte[] p,byte[] q){outer:for(int i=0;i<=p.length-q.length;i++){for(int j=0;j<q.length;j++)if(p[i+j]!=q[j])continue outer;return i;}return -1;}
    static final String S="https://example.invalid|event|device",ID="11111111-1111-4111-8111-111111111111",D="22222222-2222-4222-8222-222222222222",URL="https://example.invalid/p/0123456789abcdef0123456789abcdef";
    public static void main(String[] args)throws Exception{
        TicketLayout48 l=new TicketLayout48();Properties old=l.serialize();for(String key:new String[]{"cinema","banner","date","tagline","caption"})old.remove(key);
        ok(!TicketLayout48.parse(old).cinema,"old layout remains classic");ok(Arrays.equals(TicketProtocol.packet(S,ID,D,"S0016",URL),TicketPacket48.prepare(S,ID,D,"S0016",URL,"EVENT",TicketLayout48.parse(old),null,false).bytes()),"legacy QR packet unchanged");
        l.cinema=true;l.photo=true;l.date="2026-12-20";l.tagline="LOVE, ON TAPE.";l.caption="A LITTLE LOVE, TO KEEP.";l.banner="ADMIT ONE LITTLE MEMORY";
        for(TicketLayout48.Field f:TicketLayout48.Field.values())l.set(f,true,TicketLayout48.Align.CENTER,f.initial);l.set(TicketLayout48.Field.REFERENCE,false,TicketLayout48.Align.LEFT,"");l.set(TicketLayout48.Field.TICKET,false,TicketLayout48.Align.LEFT,"");l.set(TicketLayout48.Field.FOOTER1,true,TicketLayout48.Align.CENTER,"THANK YOU FOR BEING HERE");
        TicketLayout48 copy=TicketLayout48.parse(l.serialize());ok(copy.cinema&&copy.date.equals(l.date)&&copy.caption.equals(l.caption)&&copy.banner.equals(l.banner)&&copy.tagline.equals(l.tagline),"cinema round trip");
        for(GameBoyPhoto48.Aspect a:GameBoyPhoto48.Aspect.values())for(GameBoyPhoto48.Size size:GameBoyPhoto48.Size.values()){
            l.aspect=a;l.size=size;GameBoyPhoto48.Raster raster=GameBoyPhoto48.diagnosticBalanced(a,size,l.gentle,l.rowBalanced);
            TicketPacket48.Snapshot snap=TicketPacket48.prepare(S,ID,D,"S0016",URL,"ALEX & SAM",l,raster,false);byte[] p=snap.bytes();int img=at(p,raster.command()),qr=at(p,TicketProtocol.nativeQr(URL));
            ok(snap.top.get(0).ink==TicketPacket48.Ink.BANNER&&snap.top.get(0).text.length()==32,"banner padded");
            ok(at(p,ascii("ALEX & SAM"))<img&&at(p,ascii(l.date))<img&&at(p,ascii(l.tagline))<img,"header before image");
            ok(img>=0&&qr>img&&at(p,ascii(l.caption))>img&&at(p,ascii(l.caption))<qr&&at(p,ascii("S0016"))>img&&at(p,ascii("S0016"))<qr,"photo caption and guest between image/QR");
            ok(at(p,ascii("THANK YOU FOR BEING HERE"))>qr,"footer after QR");ok(at(p,ascii("REF 22222222"))<0&&at(p,ascii("TICKET 11111111"))<0,"hidden fields preserved internally");
            ok(snap.delivery.equals(D)&&snap.id.equals(ID)&&snap.url.equals(URL),"immutable identity");ok(at(p,new byte[]{29,66,0,27,69,0})>0&&at(p,new byte[]{27,33,0,27,69,0})>0,"native inverse/bold/height reset");
            for(TicketWirePacing.Profile profile:TicketWirePacing.Profile.values()){
                TicketWirePacing.Plan plan=TicketWirePacing.plan(p,128,20,profile);ok(plan.photo&&plan.settleAt==img+raster.command().length,"raster framing survives styled commands");ByteArrayOutputStream o=new ByteArrayOutputStream();TicketWirePacing.write(o,p,plan,()->{},()->{},ms->{});ok(Arrays.equals(o.toByteArray(),p),"byte preservation");
            }
            TicketPacket48.Snapshot test=TicketPacket48.diagnostic(l);ok(test.diagnostic&&test.id==null&&test.delivery==null&&test.url.equals(TicketPacket48.TEST_URL)&&at(test.bytes(),TicketProtocol.nativeQr(TicketPacket48.TEST_URL))>=0,"isolated non-guest test");ok(test.top.get(0).ink==TicketPacket48.Ink.BANNER&&test.top.get(0).text.length()==32,"test exercises native banner");
            l.photo=false;TicketPacket48.Snapshot only=TicketPacket48.prepare(S,ID,D,"S0016",URL,"EVENT",l,null,false);ok(!TicketWirePacing.plan(only.bytes(),128,20).photo&&at(only.bytes(),TicketProtocol.nativeQr(URL))>=0&&at(only.bytes(),ascii(l.caption))<0,"Cinema QR-only omits image and caption");l.photo=true;
        }
        l.banner="";l.date="";l.tagline="";l.caption="";TicketPacket48.Snapshot fallback=TicketPacket48.prepare(S,ID,D,"S0016",URL,"EVENT",l,null,true);ok(at(fallback.bytes(),new byte[]{29,66,1})<0&&at(fallback.bytes(),TicketProtocol.nativeQr(URL))>=0,"blank optional lines omitted; fallback stays QR only");
        l.banner="INVALID\nTEXT";try{l.serialize();throw new AssertionError("control injection");}catch(IllegalArgumentException good){n++;}
        long start=SavedMediaWake49.epoch();SavedMediaWake49.changed();ok(SavedMediaWake49.epoch()!=start,"new work wakes scheduler");ok(SavedMediaWake49.idleDelay(1000,31000,0)==5000,"bounded retry scan");ok(SavedMediaWake49.idleDelay(1000,1200,0)==500,"near deadline");ok(SavedMediaWake49.idleDelay(1000,0,31000)==5000,"shared cooldown respected");ok(SavedMediaWake49.idleDelay(1000,Long.MAX_VALUE,0)==5000,"unknown work bounded fallback");ok(SavedMediaWake49.idleDelay(1000,0,0)==1000,"due/no progress avoids tight poll");
        System.out.println("PASS Beta49 Cinema packets, layout migration, native QR, retry wake: "+n+" assertions");
    }
}
