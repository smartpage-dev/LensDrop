package app.lensdrop.transfer;

import java.io.OutputStream;

/** Sends the already-confirmed packet unchanged. No replay or printer success inference. */
final class TicketWirePacing {
    static final int MAX_PACKET = 65536;
    static final int PHOTO_CHUNK = 64, PHOTO_DELAY_MS = 60;
    static final int PHOTO_SETTLE_MS = 1200, PHOTO_DRAIN_MS = 2200;
    static final int QR_DRAIN_MS = 400;
    enum Profile { SAFE(64,60), BALANCED(128,30), FAST(128,20);
        final int chunk,delay;Profile(int chunk,int delay){this.chunk=chunk;this.delay=delay;}
    }
    static final class Stats {
        long writeMs,sleepMs,settleMs,drainMs;int calls,bytes;
    }
    interface Progress { void update(int bytes,int total,String phase); }
    interface Guard { void check() throws Exception; }
    interface Mark { void attempted(); }
    interface Sleeper { void sleep(long ms) throws Exception; }
    static final class Plan {
        final boolean photo;
        final int chunk, delay, settleAt, drain, timeoutSeconds;
        Plan(boolean photo,int chunk,int delay,int settleAt,int drain,int timeoutSeconds){
            this.photo=photo;this.chunk=chunk;this.delay=delay;this.settleAt=settleAt;this.drain=drain;this.timeoutSeconds=timeoutSeconds;
        }
    }
    private TicketWirePacing(){}
    private static int u(byte[] p,int i){return p[i]&255;}
    private static int le(byte[] p,int i){return u(p,i)|(u(p,i+1)<<8);}
    /** Recognize generated raster commands, skipping length-framed QR and image data.
     * This is a pacing classifier, not authorization to send arbitrary ESC/POS bytes. */
    static Plan plan(byte[] packet,int normalChunk,int normalDelay){
        return plan(packet,normalChunk,normalDelay,Profile.SAFE);
    }
    static Plan plan(byte[] packet,int normalChunk,int normalDelay,Profile requested){
        if(requested==null)throw new IllegalArgumentException("profile");
        if(packet==null||packet.length==0||packet.length>MAX_PACKET||normalChunk<1||normalChunk>4096||normalDelay<0||normalDelay>1000)
            throw new IllegalArgumentException("ticket_pacing_bounds");
        int imageEnd=-1;
        for(int i=0;i<packet.length;){
            int n=packet.length-i,a=u(packet,i);
            if(n>=3&&a==29&&u(packet,i+1)==40&&u(packet,i+2)==107){ // GS ( k
                if(n<5)throw new IllegalArgumentException("ticket_qr_header");
                int len=le(packet,i+3);
                if(len<3||len>n-5)throw new IllegalArgumentException("ticket_qr_length");
                i+=5+len;continue;
            }
            if(n>=3&&a==29&&u(packet,i+1)==118&&u(packet,i+2)==48){ // GS v 0
                if(n<8)throw new IllegalArgumentException("ticket_raster_header");
                int mode=u(packet,i+3),width=le(packet,i+4),height=le(packet,i+6);
                long len=(long)width*height;
                if(!((mode>=0&&mode<=3)||(mode>=48&&mode<=51))||width<1||width>48||height<1||height>640||len>n-8)
                    throw new IllegalArgumentException("ticket_raster_bounds");
                i+=8+(int)len;imageEnd=i;continue;
            }
            if(n>=2&&a==27&&u(packet,i+1)==42){ // ESC * bit image
                if(n<5)throw new IllegalArgumentException("ticket_bitimage_header");
                int mode=u(packet,i+2),width=le(packet,i+3),perColumn=(mode==32||mode==33)?3:1;
                if(!(mode==0||mode==1||mode==32||mode==33)||width<1||width>384||width*perColumn>n-5)
                    throw new IllegalArgumentException("ticket_bitimage_bounds");
                i+=5+width*perColumn;
                if(i<packet.length&&u(packet,i)==10)i++; // include the band's line feed
                imageEnd=i;continue;
            }
            // Known short alignment/spacing commands: do not mistake their arguments for a header.
            if(n>=3&&a==27&&(u(packet,i+1)==97||u(packet,i+1)==51||u(packet,i+1)==33||u(packet,i+1)==69||u(packet,i+1)==74)) {i+=3;continue;}
            if(n>=3&&a==29&&u(packet,i+1)==66){i+=3;continue;}
            if(n>=2&&a==27&&(u(packet,i+1)==64||u(packet,i+1)==50)){i+=2;continue;}
            i++;
        }
        boolean photo=imageEnd>=0||packet.length>2048;
        Profile profile=imageEnd>=0?requested:Profile.SAFE;
        return new Plan(photo,photo?profile.chunk:normalChunk,photo?profile.delay:normalDelay,
                imageEnd>0&&imageEnd<packet.length?imageEnd:-1,photo?PHOTO_DRAIN_MS:QR_DRAIN_MS,photo?90:30);
    }
    static void write(OutputStream out,byte[] packet,Plan p,Guard guard,Mark mark,Sleeper sleeper)throws Exception{
        write(out,packet,p,guard,mark,sleeper,new Stats(),(a,b,c)->{});
    }
    static void write(OutputStream out,byte[] packet,Plan p,Guard guard,Mark mark,Sleeper sleeper,Stats stats,Progress progress)throws Exception{
        guard.check();
        for(int at=0;at<packet.length;){
            guard.check();int n=Math.min(p.chunk,packet.length-at);
            if(p.settleAt>at&&p.settleAt<at+n)n=p.settleAt-at;
            mark.attempted(); // BEFORE write; exception can mean partial delivery
            long start=System.nanoTime();stats.calls++;try{out.write(packet,at,n);}finally{stats.writeMs+=Math.max(0,(System.nanoTime()-start)/1000000);}
            at+=n;stats.bytes=at;progress.update(at,packet.length,p.settleAt>0&&at<=p.settleAt?"raster":"tail");
            if(at==p.settleAt){out.flush();guard.check();progress.update(at,packet.length,"settle");stats.settleMs+=PHOTO_SETTLE_MS;sleeper.sleep(PHOTO_SETTLE_MS);guard.check();}
            else if(at<packet.length){stats.sleepMs+=p.delay;sleeper.sleep(p.delay);guard.check();}
        }
        out.flush();guard.check();progress.update(packet.length,packet.length,"drain");stats.drainMs+=p.drain;sleeper.sleep(p.drain);guard.check();
    }
}
