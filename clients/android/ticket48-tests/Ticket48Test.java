package app.lensdrop.transfer;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Properties;
import java.util.Random;
import java.util.concurrent.atomic.AtomicInteger;

public final class Ticket48Test {
    private static int count;
    private static final String SCOPE="https://example.invalid|event|device";
    private static final String ID="11111111-1111-4111-8111-111111111111",DELIVERY="22222222-2222-4222-8222-222222222222";
    private static final String URL="https://example.invalid/p/0123456789abcdef0123456789abcdef",LABEL="S0116";
    private static void ok(boolean b,String why){if(!b)throw new AssertionError(why);count++;}
    private static void rejected(Runnable r,String why){try{r.run();throw new AssertionError("accepted "+why);}catch(IllegalArgumentException|IllegalStateException e){count++;}}
    private static byte[] constant(int value,GameBoyPhoto48.Aspect a){byte[] b=new byte[128*a.height];Arrays.fill(b,(byte)value);return b;}
    private static int at(byte[] hay,byte[] needle){outer:for(int i=0;i+needle.length<=hay.length;i++){for(int j=0;j<needle.length;j++)if(hay[i+j]!=needle[j])continue outer;return i;}return -1;}
    private static byte[] ascii(String s){return s.getBytes(StandardCharsets.US_ASCII);}
    private static byte[] join(byte[]... a){ByteArrayOutputStream o=new ByteArrayOutputStream();for(byte[] b:a)o.write(b,0,b.length);return o.toByteArray();}
    /** Independent reference port from inspected RetroBooth pixelPhoto()/raster(). */
    private static byte[] retroReference(byte[] gray,int h){
        int[] hist=new int[256];for(byte v:gray)hist[v&255]++;
        int lo=0,hi=255,acc=0;for(int i=0;i<256;i++){acc+=hist[i];if(acc>=gray.length*.02){lo=i;break;}}acc=0;for(int i=255;i>=0;i--){acc+=hist[i];if(acc>=gray.length*.02){hi=i;break;}}
        int[] bayer={0,8,2,10,12,4,14,6,3,11,1,9,15,7,13,5},order={0,7,3,6,4,1,2,5,8},counts={9,6,3,0};
        byte[] out=new byte[48*h*3];for(int y=0;y<h;y++)for(int x=0;x<128;x++){
            double n=hi-lo>10?Math.max(0,Math.min(1,((gray[y*128+x]&255)-lo)/(double)(hi-lo))):(gray[y*128+x]&255)/255.0;
            int level=Math.max(0,Math.min(3,(int)Math.round(n*3+(bayer[(y%4)*4+x%4]/16.0-.5)*.65)));
            for(int yy=0;yy<3;yy++)for(int xx=0;xx<3;xx++)if(order[yy*3+xx]<counts[level]){int px=x*3+xx;out[(y*3+yy)*48+(px>>3)]|=(byte)(0x80>>(px&7));}
        }return out;
    }
    private static void saveSample(Path dir,String name,GameBoyPhoto48.Raster raster)throws Exception{
        Files.write(dir.resolve(name+".pbm"),join(ascii("P4\n"+raster.width+" "+raster.height+"\n"),raster.bytes()));
        Files.writeString(dir.resolve(name+".txt"),TicketRasterReport48.summary(raster)+"\n");
    }
    public static void main(String[] args)throws Exception{
        GameBoyPhoto48.Aspect a=GameBoyPhoto48.Aspect.GAME_BOY;
        GameBoyPhoto48.Size compact=GameBoyPhoto48.Size.COMPACT,full=GameBoyPhoto48.Size.FULL_WIDTH;
        Random rng=new Random(4812);
        for(GameBoyPhoto48.Aspect ratio:GameBoyPhoto48.Aspect.values()){
            for(int i=0;i<12;i++){byte[] gray=new byte[128*ratio.height];rng.nextBytes(gray);ok(Arrays.equals(retroReference(gray,ratio.height),GameBoyPhoto48.render(gray,ratio,full,true,0,100,false).bytes()),"RetroBooth reference parity "+ratio+" "+i);}
            ok(Arrays.equals(retroReference(constant(120,ratio),ratio.height),GameBoyPhoto48.render(constant(120,ratio),ratio,full,true,0,100,false).bytes()),"flat-level fallback parity");
            for(GameBoyPhoto48.Size size:GameBoyPhoto48.Size.values()){
                GameBoyPhoto48.Raster r=GameBoyPhoto48.diagnostic(ratio,size,true);byte[] c=r.command();
                ok(r.width==128*size.scale&&r.height==ratio.height*size.scale,"dimensions");
                ok(r.bytes().length==r.width*r.height/8,"raw packed bytes");
                ok(c.length==8+r.bytes().length,"one continuous command length");
                ok((c[0]&255)==29&&(c[1]&255)==118&&(c[2]&255)==48&&(c[3]&255)==0,"GS v 0 header");
                ok(((c[4]&255)|((c[5]&255)<<8))==r.rowBytes&&((c[6]&255)|((c[7]&255)<<8))==r.height,"little endian shape");
                ok(Arrays.equals(r.bytes(),Arrays.copyOfRange(c,8,c.length)),"no extra bytes or band line feeds");
                int reconstructed=0;for(int y=0;y<r.height;y++)for(int x=0;x<r.width;x++)if(r.black(x,y))reconstructed++;
                ok(reconstructed==r.blackDots,"preview from same pixels");
                byte[] copy=r.bytes();copy[0]^=1;ok(copy[0]!=r.bytes()[0],"raster immutable");
            }
        }
        GameBoyPhoto48.Raster black=GameBoyPhoto48.render(constant(0,a),a,full,true,0,100,false),gentle=GameBoyPhoto48.render(constant(0,a),a,full,true,0,100,true),white=GameBoyPhoto48.render(constant(255,a),a,full,true,0,100,true);
        ok(black.coverage()==1,"reference black");ok(white.coverage()==0,"white");ok(gentle.coverage()>0&&gentle.coverage()<black.coverage(),"gentle density");
        ok(gentle.bytes().length==black.bytes().length,"dither does not compress");
        ok(gentle.maxBlackRow<=300,"staggered gentle dots limit uniform black full-width row load");
        ok(GameBoyPhoto48.render(constant(0,a),a,compact,true,0,100,true).maxBlackRow==192,"staggered compact black row load");
        GameBoyPhoto48.Raster dark=GameBoyPhoto48.render(constant(130,a),a,compact,false,-40,100,true),light=GameBoyPhoto48.render(constant(130,a),a,compact,false,40,100,true);
        ok(dark.blackDots>light.blackDots,"brightness monotonic");
        rejected(()->GameBoyPhoto48.render(new byte[1],a,compact,true,0,100,true),"invalid input length");
        rejected(()->GameBoyPhoto48.render(constant(0,a),a,compact,true,41,100,true),"brightness range");
        rejected(()->GameBoyPhoto48.render(constant(0,a),a,compact,true,0,0,true),"contrast range");
        TicketLayout48 cfg=new TicketLayout48();
        TicketPacket48.Snapshot legacy=TicketPacket48.prepare(SCOPE,ID,DELIVERY,LABEL,URL,"EVENT",cfg,null,false);
        ok(Arrays.equals(TicketProtocol.packet(SCOPE,ID,DELIVERY,LABEL,URL),legacy.bytes()),"default QR-only exact legacy");
        ok(!TicketWirePacing.plan(legacy.bytes(),128,20).photo,"QR-only pacing");
        cfg.photo=true;
        rejected(()->TicketPacket48.prepare(SCOPE,ID,DELIVERY,LABEL,URL,"EVENT",cfg,null,false),"silent QR-only fallback");
        ok(Arrays.equals(legacy.bytes(),TicketPacket48.prepare(SCOPE,ID,DELIVERY,LABEL,URL,"EVENT",cfg,null,true).bytes()),"explicit fallback");
        for(TicketLayout48.Field f:TicketLayout48.Field.values())cfg.set(f,false,TicketLayout48.Align.RIGHT,f.initial);
        cfg.set(TicketLayout48.Field.HEADER1,true,TicketLayout48.Align.CENTER,"LUCE STUDIO");
        cfg.set(TicketLayout48.Field.EVENT,true,TicketLayout48.Align.RIGHT,"");
        cfg.set(TicketLayout48.Field.FOOTER1,true,TicketLayout48.Align.LEFT,"THANK YOU");
        cfg.photoAlign=TicketLayout48.Align.RIGHT;
        GameBoyPhoto48.Raster r=GameBoyPhoto48.diagnostic(a,compact,true);
        TicketPacket48.Snapshot s=TicketPacket48.prepare(SCOPE,ID,DELIVERY,LABEL,URL,"TEST EVENT",cfg,r,false);byte[] packet=s.bytes();
        ok(at(packet,join(new byte[]{27,97,1},ascii("LUCE STUDIO\n")))>=0,"center text");
        ok(at(packet,join(new byte[]{27,97,2},ascii("TEST EVENT\n")))>=0,"right text");
        ok(at(packet,join(new byte[]{27,97,2},r.command()))>=0,"right photo");
        ok(at(packet,join(new byte[]{27,97,0},ascii("THANK YOU\n")))>=0,"left footer");
        ok(at(packet,ascii("REF 22222222"))<0&&at(packet,ascii("TICKET 11111111"))<0&&at(packet,ascii(LABEL))<0,"hide originals");
        ok(at(packet,TicketProtocol.nativeQr(URL))>=0,"mandatory exact native QR");
        ok(s.id.equals(ID)&&s.delivery.equals(DELIVERY)&&s.label.equals(LABEL)&&s.url.equals(URL),"identity retained");
        ok(s.top.size()==2&&s.bottom.size()==1,"preview field matches");
        ok(at(packet,r.command())<at(packet,TicketProtocol.nativeQr(URL)),"photo then QR");
        cfg.set(TicketLayout48.Field.HEADER1,true,TicketLayout48.Align.LEFT,"AFTER CONFIRMATION");
        ok(Arrays.equals(packet,s.bytes())&&s.top.get(0).text.equals("LUCE STUDIO"),"snapshot pinned");
        byte[] modified=s.bytes();modified[0]=0;ok(s.bytes()[0]!=0,"packet immutable");
        rejected(()->TicketPacket48.prepare(SCOPE,ID,DELIVERY,LABEL,"https://evil.invalid/p/0123456789abcdef0123456789abcdef","EVENT",cfg,r,false),"wrong guest origin");
        rejected(()->TicketPacket48.prepare(SCOPE,ID,"bad",LABEL,URL,"EVENT",cfg,r,false),"bad delivery identity");
        rejected(()->TicketPacket48.prepare(SCOPE,ID,DELIVERY,LABEL,URL,"EVENT",cfg,black,false),"wrong image dimensions");
        rejected(()->cfg.set(TicketLayout48.Field.HEADER1,true,TicketLayout48.Align.LEFT,"bad\u001b@"),"ESC injection");
        rejected(()->cfg.set(TicketLayout48.Field.HEADER1,true,TicketLayout48.Align.LEFT,"bad\nline"),"line injection");
        rejected(()->cfg.set(TicketLayout48.Field.HEADER1,true,TicketLayout48.Align.LEFT,"x".repeat(33)),"text length");
        ok(TicketLayout48.parse(cfg.serialize()).serialize().equals(cfg.serialize()),"settings round trip");
        Properties broken=cfg.serialize();broken.setProperty("photo","bad");rejected(()->TicketLayout48.parse(broken),"invalid flag");
        TicketPacket48.Snapshot diagnostic=TicketPacket48.diagnostic(cfg);
        ok(diagnostic.diagnostic&&diagnostic.id==null&&diagnostic.delivery==null&&diagnostic.url.equals(TicketPacket48.TEST_URL),"test not guest identity");
        ok(at(diagnostic.bytes(),ascii("TEST - NO GUEST LINK"))>=0&&at(diagnostic.bytes(),TicketProtocol.nativeQr(TicketPacket48.TEST_URL))>=0,"marked diagnostic");
        ok(at(diagnostic.bytes(),ascii(URL))<0,"no guest URL in diagnostic");
        String redacted=TicketRasterReport48.summary(r);ok(redacted.contains("photo=256x224")&&redacted.contains("raster_bytes=7168")&&!redacted.contains(URL)&&!redacted.contains("sha256"),"safe raster metadata");
        ok(TicketRasterReport48.diagnosticSummary(diagnostic).contains("sha256="),"synthetic pattern digest");
        rejected(()->TicketRasterReport48.diagnosticSummary(s),"no guest photo hash");
        TicketWirePacing.Plan p=TicketWirePacing.plan(packet,128,20);ok(p.photo&&p.chunk==64&&p.delay==60&&p.settleAt==at(packet,r.command())+r.command().length,"raster end pause");
        ByteArrayOutputStream output=new ByteArrayOutputStream();AtomicInteger marked=new AtomicInteger();AtomicInteger slept=new AtomicInteger();
        TicketWirePacing.write(output,packet,p,()->{},marked::incrementAndGet,ms->slept.addAndGet((int)ms));
        ok(Arrays.equals(packet,output.toByteArray()),"exact wire bytes");ok(marked.get()>1&&slept.get()>=TicketWirePacing.PHOTO_DRAIN_MS+TicketWirePacing.PHOTO_SETTLE_MS,"bounded pacing");
        ByteArrayOutputStream cancelled=new ByteArrayOutputStream();AtomicInteger calls=new AtomicInteger();try{TicketWirePacing.write(cancelled,packet,p,()->{if(calls.incrementAndGet()>4)throw new IOException("stop");},()->{},ms->{});throw new AssertionError("cancel ignored");}catch(IOException expected){count++;}
        ok(cancelled.size()<packet.length&&Arrays.equals(cancelled.toByteArray(),Arrays.copyOf(packet,cancelled.size())),"cancel no replay");
        TicketLayout48 migrated=TicketLayoutMigration48.from(TicketLayout.defaults());
        ok(migrated.legacyText()&&!migrated.photo,"old defaults retained");
        ok(Arrays.equals(TicketProtocol.packet(SCOPE,ID,DELIVERY,LABEL,URL),TicketPacket48.prepare(SCOPE,ID,DELIVERY,LABEL,URL,"EVENT",migrated,null,false).bytes()),"migrated default exact bytes");
        for(String f1:new String[]{"THANK YOU","","Photos may still be uploading."}){
            TicketLayout old=new TicketLayout("CUSTOM","SECOND",f1,"@LUCE","END",true);
            TicketLayout48 m=TicketLayoutMigration48.from(old);
            ok(m.photo&&m.aspect==GameBoyPhoto48.Aspect.GAME_BOY&&m.size==GameBoyPhoto48.Size.COMPACT,"photo setting retained and new defaults");
            TicketPacket48.Snapshot t=TicketPacket48.prepare(SCOPE,ID,DELIVERY,LABEL,URL,"EVENT",m,null,true);
            StringBuilder top=new StringBuilder(),bottom=new StringBuilder();for(TicketPacket48.Row row:t.top)top.append(row.text).append('\n');for(TicketPacket48.Row row:t.bottom)bottom.append(row.text).append('\n');
            ok(top.toString().equals(old.header()+TicketLayout.identity(ID,DELIVERY,LABEL)),"custom header and identity migrated");
            ok(bottom.toString().equals(old.footer()),"custom footer order migrated");
            ok(m.serialize().equals(TicketLayout48.parse(m.serialize()).serialize()),"migration round trip");
        }
        TicketLayout48 max=new TicketLayout48();max.photo=true;max.size=GameBoyPhoto48.Size.FULL_WIDTH;for(TicketLayout48.Field f:TicketLayout48.Field.values())max.set(f,true,TicketLayout48.Align.RIGHT,f.editable?"x".repeat(32):f.initial);
        GameBoyPhoto48.Raster big=GameBoyPhoto48.diagnostic(max.aspect,max.size,true);TicketPacket48.Snapshot largest=TicketPacket48.prepare(SCOPE,ID,DELIVERY,LABEL,URL,"EVENT",max,big,false);TicketWirePacing.Plan largePlan=TicketWirePacing.plan(largest.bytes(),128,20);
        ok(largest.bytes().length>8192&&largest.bytes().length<TicketPacket48.MAX_PACKET&&largePlan.photo,"full raster accepted under actual transport cap");
        ok(largePlan.settleAt==at(largest.bytes(),big.command())+big.command().length,"largest exact raster boundary");
        AtomicInteger duration=new AtomicInteger();ByteArrayOutputStream bigWire=new ByteArrayOutputStream();TicketWirePacing.write(bigWire,largest.bytes(),largePlan,()->{},()->{},ms->duration.addAndGet((int)ms));
        ok(Arrays.equals(largest.bytes(),bigWire.toByteArray())&&duration.get()<largePlan.timeoutSeconds*1000,"full packet within pacing time budget");
        if(args.length>0){Path dir=Path.of(args[0]);Files.createDirectories(dir);for(GameBoyPhoto48.Size size:GameBoyPhoto48.Size.values()){TicketLayout48 layout=new TicketLayout48();layout.size=size;layout.photo=true;saveSample(dir,"pattern_"+size.name().toLowerCase()+"_gentle",GameBoyPhoto48.diagnostic(a,size,true));saveSample(dir,"pattern_"+size.name().toLowerCase()+"_reference",GameBoyPhoto48.diagnostic(a,size,false));Files.write(dir.resolve("test_only_"+size.name().toLowerCase()+".bin"),TicketPacket48.diagnostic(layout).bytes());}}
        System.out.println("PASS Ticket48Test: "+count+" assertions");
    }
}
