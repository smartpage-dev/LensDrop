package app.lensdrop.transfer;

import java.io.ByteArrayOutputStream;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.Random;

/** Actual renderer, layout, composer and pacing; host-only, no hardware. */
public final class Beta482Test {
    static int n;
    static void ck(boolean b,String why){if(!b)throw new AssertionError(why);n++;}
    static final String S="https://example.org|event-a|device-a",ID="11111111-1111-4111-8111-111111111111",D="22222222-2222-4222-8222-222222222222",URL="https://example.org/p/"+"a".repeat(32);
    static final int[] B={0,8,2,10,12,4,14,6,3,11,1,9,15,7,13,5};
    static final int[] O={0,7,3,6,4,1,2,5,8};
    static byte[] gray(GameBoyPhoto48.Aspect a,int value){byte[] g=new byte[128*a.height];Arrays.fill(g,(byte)value);return g;}
    static int find(byte[] a,byte[] b){outer:for(int i=0;i<=a.length-b.length;i++){for(int j=0;j<b.length;j++)if(a[i+j]!=b[j])continue outer;return i;}return -1;}
    static byte[] withoutRaster(TicketPacket48.Snapshot s)throws Exception{byte[] p=s.bytes(),r=s.raster.command();int start=find(p,r);ck(start>=0,"raster present");ByteArrayOutputStream o=new ByteArrayOutputStream();o.write(p,0,start);o.write(p,start+r.length,p.length-start-r.length);return o.toByteArray();}
    static String legacyDigest()throws Exception{
        Random random=new Random(4820101);MessageDigest digest=MessageDigest.getInstance("SHA-256");
        for(GameBoyPhoto48.Aspect a:GameBoyPhoto48.Aspect.values())for(GameBoyPhoto48.Size size:new GameBoyPhoto48.Size[]{GameBoyPhoto48.Size.COMPACT,GameBoyPhoto48.Size.FULL_WIDTH})for(int sample=0;sample<6;sample++){
            byte[] input=gray(a,0);random.nextBytes(input);
            for(boolean levels:new boolean[]{false,true})for(boolean gentle:new boolean[]{false,true})for(boolean balanced:new boolean[]{false,true})digest.update(GameBoyPhoto48.render(input,a,size,levels,(sample-3)*10,75+sample*10,gentle,balanced).bytes());
        }
        return HexFormat.of().formatHex(digest.digest());
    }
    static void miniReference(GameBoyPhoto48.Aspect a,Random random){
        for(int sample=0;sample<8;sample++){
            byte[] g=gray(a,0);random.nextBytes(g);byte[] tiled=new byte[g.length];int w=64,h=a.height/2;byte[] mini=new byte[w*h];
            for(int y=0;y<h;y++)for(int x=0;x<w;x++){int i=2*y*128+2*x;mini[y*w+x]=(byte)(((g[i]&255)+(g[i+1]&255)+(g[i+128]&255)+(g[i+129]&255)+2)/4);}
            for(int y=0;y<a.height;y++)for(int x=0;x<128;x++)tiled[y*128+x]=mini[(y%h)*w+x%w];
            for(boolean levels:new boolean[]{false,true})for(boolean gentle:new boolean[]{false,true})for(boolean balanced:new boolean[]{false,true}){
                int brightness=(sample-4)*10,contrast=65+sample*10;
                byte[] full=GameBoyPhoto48.render(tiled,a,GameBoyPhoto48.Size.FULL_WIDTH,levels,brightness,contrast,gentle,balanced).bytes();
                byte[] expected=new byte[24*h*3];for(int y=0;y<h*3;y++)System.arraycopy(full,y*48,expected,y*24,24);
                ck(Arrays.equals(expected,GameBoyPhoto48.render(g,a,GameBoyPhoto48.Size.RETRO_MINI,levels,brightness,contrast,gentle,balanced).bytes()),"Mini area-average + reference 3x3 kernel");
            }
        }
    }
    public static void main(String[] args)throws Exception{
        if(args.length>0){System.out.println(legacyDigest());return;}
        ck(legacyDigest().equals("a729721f9758b299afbc80e750b8077437ba6f1eee73795f955ce5dc50e70d85"),"legacy raster bytes exactly match verified Beta481 across 288 render cases");
        Random random=new Random(482);
        for(GameBoyPhoto48.Aspect a:GameBoyPhoto48.Aspect.values()){
            miniReference(a,random);
            byte[] g=gray(a,0);random.nextBytes(g);GameBoyPhoto48.Raster dot=GameBoyPhoto48.render(g,a,GameBoyPhoto48.Size.DIRECT_DOT,false,0,100,false,false);
            byte[] expected=new byte[16*a.height];for(int y=0;y<a.height;y++)for(int x=0;x<128;x++)if((g[y*128+x]&255)/255.0<(B[(y%4)*4+x%4]+.5)/16.0)expected[y*16+(x>>3)]|=(byte)(128>>(x&7));
            ck(Arrays.equals(dot.bytes(),expected),"Direct Dot independent Bayer parity");
            TicketLayout48 l=new TicketLayout48();l.photo=true;l.aspect=a;l.rowBalanced=true;l.photoGap=16;l.footerGap=8;
            byte[] reference=null;
            for(GameBoyPhoto48.Size size:GameBoyPhoto48.Size.values()){
                l.size=size;int width=new int[]{256,384,192,128}[size.ordinal()],height=a.height*width/128;
                GameBoyPhoto48.Raster r=GameBoyPhoto48.render(g,a,size,true,0,100,true,true);
                ck(r.width==width&&r.height==height&&r.bytes().length==width*height/8,"independent geometry");
                ck(GameBoyPhoto48.render(gray(a,255),a,size,true,0,100,true,true).blackDots==0,"white tone");
                GameBoyPhoto48.Raster dark=GameBoyPhoto48.render(gray(a,0),a,size,false,0,100,true,true);
                ck(dark.coverage()<1&&dark.coverage()>0,"gentle reduces dark density");
                ck(GameBoyPhoto48.render(gray(a,0),a,size,false,0,100,false,false).coverage()==1,"classic solid black");
                ck(GameBoyPhoto48.render(gray(a,130),a,size,false,-40,100,true,true).blackDots>GameBoyPhoto48.render(gray(a,130),a,size,false,40,100,true,true).blackDots,"brightness response");
                ck(TicketLayout48.parse(l.serialize()).size==size,"saved preset round-trip");
                TicketPacket48.Snapshot guest=TicketPacket48.prepare(S,ID,D,"S0001",URL,"EVENT",l,r,false);
                byte[] outside=withoutRaster(guest);if(reference==null)reference=outside;else ck(Arrays.equals(reference,outside),"identical header QR footer outside raster");
                ck(find(guest.bytes(),TicketProtocol.nativeQr(URL))>=0,"exact native guest QR");
                TicketPacket48.Snapshot diag=TicketPacket48.diagnostic(l);
                ck(diag.id==null&&diag.delivery==null&&diag.diagnostic&&diag.url.equals(TicketPacket48.TEST_URL),"diagnostic isolated");
                ck(diag.raster.width==width&&diag.raster.height==height,"same diagnostic geometry");
                ck(find(diag.bytes(),TicketProtocol.nativeQr(TicketPacket48.TEST_URL))>=0,"native diagnostic QR");
                for(TicketWirePacing.Profile profile:TicketWirePacing.Profile.values()){
                    byte[] packet=guest.bytes();TicketWirePacing.Plan plan=TicketWirePacing.plan(packet,128,20,profile);
                    ck(plan.photo&&plan.chunk==profile.chunk&&plan.delay==profile.delay&&plan.settleAt==find(packet,r.command())+r.command().length,"photo pacing even below 2048 B");
                    ByteArrayOutputStream out=new ByteArrayOutputStream();TicketWirePacing.Stats stats=new TicketWirePacing.Stats();
                    TicketWirePacing.write(out,packet,plan,()->{},()->{},ms->{},stats,(written,total,phase)->{});
                    ck(Arrays.equals(packet,out.toByteArray())&&stats.bytes==packet.length,"exact transmitted bytes");
                    ck(stats.settleMs==1200&&stats.drainMs==2200,"existing settle/drain preserved");
                }
                l.photo=false;byte[] qr=TicketPacket48.prepare(S,ID,D,"S0001",URL,"EVENT",l,null,false).bytes();TicketWirePacing.Plan qp=TicketWirePacing.plan(qr,128,20,TicketWirePacing.Profile.FAST);ck(!qp.photo&&qp.chunk==128&&qp.delay==20&&qp.drain==400,"QR only retained");l.photo=true;
                try{TicketPacket48.prepare(S,ID,D,"S0001",URL,"EVENT",l,new GameBoyPhoto48.Raster(8,1,new byte[1]),false);throw new AssertionError("bad geometry accepted");}catch(IllegalArgumentException ok){n++;}
            }
        }
        // Reference four-tone counts remain in Mini at representative uniform tones.
        for(int g:new int[]{0,80,160,255}){GameBoyPhoto48.Raster r=GameBoyPhoto48.render(gray(GameBoyPhoto48.Aspect.GAME_BOY,g),GameBoyPhoto48.Aspect.GAME_BOY,GameBoyPhoto48.Size.RETRO_MINI,false,0,100,false,false);for(int y=0;y<r.height;y+=3)for(int x=0;x<r.width;x+=3){int count=0;for(int dy=0;dy<3;dy++)for(int dx=0;dx<3;dx++)if(r.black(x+dx,y+dy))count++;ck(count==0||count==3||count==6||count==9,"four-tone Mini cell");}}
        System.out.println("PASS Beta482 low-resolution renderer/packet: "+n+" assertions; legacy digest "+legacyDigest());
    }
}
