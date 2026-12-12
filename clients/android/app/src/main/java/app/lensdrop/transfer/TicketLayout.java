package app.lensdrop.transfer;

import java.io.ByteArrayOutputStream;
import java.util.Locale;

/** Bounded printable text and a fixed-size 1-bit GS v 0 raster; never accepts raw printer commands. */
final class TicketLayout {
    static final int WIDTH=256,HEIGHT=192,PIXEL_W=128,PIXEL_H=96,MAX_PACKET=8192;
    final String header1,header2,footer1,footer2,footer3;
    final boolean photo;
    TicketLayout(String h1,String h2,String f1,String f2,String f3,boolean photo){
        header1=line(h1);header2=line(h2);footer1=line(f1);footer2=line(f2);footer3=line(f3);this.photo=photo;
    }
    static TicketLayout defaults(){return new TicketLayout("LUCE PHOTO COLLECTION","","Photos may still be uploading.","","",false);}
    static String line(String s){if(s==null||s.length()>32)throw new IllegalArgumentException("Each ticket line must be 32 ASCII characters or fewer.");TicketProtocol.ascii(s,false);return s;}
    private static String lines(String... a){StringBuilder b=new StringBuilder();for(String s:a)if(!s.isEmpty())b.append(s).append('\n');return b.toString();}
    String header(){return lines(header1,header2);}
    String footer(){return lines("SCAN TO VIEW YOUR PHOTOS",footer1,footer2,footer3,"Not a photo-print entitlement.");}
    static String identity(String id,String delivery,String label){return label+"\nREF "+delivery.substring(0,8).toUpperCase(Locale.ROOT)+"\nTICKET "+id.substring(0,8).toUpperCase(Locale.ROOT)+"\n";}
    static final class Raster {
        private final byte[] bits;
        private Raster(byte[] bits){this.bits=bits.clone();}
        boolean black(int x,int y){return (bits[y*(WIDTH/8)+x/8]&(0x80>>(x%8)))!=0;}
        byte[] command(){ByteArrayOutputStream b=new ByteArrayOutputStream();byte[] h=TicketProtocol.b(29,118,48,0,WIDTH/8,0,HEIGHT&255,HEIGHT>>8);b.write(h,0,h.length);b.write(bits,0,bits.length);return b.toByteArray();}
    }
    /** Four luminance levels represented by repeatable black-dot patterns in 2x2 blocks. */
    static Raster pixelArt(int[] argb){
        if(argb==null||argb.length!=PIXEL_W*PIXEL_H)throw new IllegalArgumentException("Ticket photo dimensions");
        byte[] b=new byte[WIDTH/8*HEIGHT];int[] order={0,2,3,1};int[] dots={4,3,1,0};
        for(int y=0;y<PIXEL_H;y++)for(int x=0;x<PIXEL_W;x++){
            int p=argb[y*PIXEL_W+x],a=p>>>24,r=(p>>>16)&255,g=(p>>>8)&255,bl=p&255;
            int lum=(77*r+150*g+29*bl)>>8;lum=(lum*a+255*(255-a))/255;
            int n=dots[Math.min(3,(lum*4)/256)];for(int k=0;k<n;k++){int dx=x*2+(order[k]&1),dy=y*2+(order[k]>>1);b[dy*(WIDTH/8)+dx/8]|=(byte)(0x80>>(dx%8));}
        }return new Raster(b);
    }
    byte[] packet(String scope,String id,String delivery,String label,String url,Raster raster){
        byte[] legacy=TicketProtocol.packet(scope,id,delivery,label,url); // strict URL, identity, label validation
        if(raster!=null&&!photo)throw new IllegalArgumentException("Photo not enabled");
        TicketLayout d=defaults();if(raster==null&&header().equals(d.header())&&footer().equals(d.footer()))return legacy;
        ByteArrayOutputStream out=new ByteArrayOutputStream();
        put(out,TicketProtocol.b(27,64));put(out,TicketProtocol.ascii(header()+identity(id,delivery,label),true));
        if(raster!=null){put(out,TicketProtocol.b(27,97,1,10));put(out,raster.command());put(out,TicketProtocol.b(10,27,97,0));}
        put(out,TicketProtocol.nativeQr(url));put(out,TicketProtocol.ascii(footer()+"\n\n",true));
        return out.toByteArray();
    }
    private static void put(ByteArrayOutputStream out,byte[] b){if(out.size()+b.length>MAX_PACKET)throw new IllegalArgumentException("Ticket too large");out.write(b,0,b.length);}
}
