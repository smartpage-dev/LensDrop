package app.lensdrop.transfer.usb;

import java.io.IOException;
import java.util.Locale;

/** Immutable, versioned phone-side output policy. Never controls camera recording. */
final class OutputProfile {
    static final int VERSION=1, MAX_EDGE=6000, MAX_PIXELS=24_000_000;
    static final String[] LABELS={"Original (unchanged)","Web Small · 1600 / Q78","4R · 1800 / Q90","Event Balanced · 2400 / Q85","High Quality · 3000 / Q90","Custom"};
    static final int[] EDGES={0,1600,1800,2400,3000,2400}, QUALITIES={100,78,90,85,90,85};
    final String purpose; final int edge,quality,targetKiB;
    OutputProfile(String purpose,int edge,int quality,int targetKiB){
        if(!("delivery".equals(purpose)||"print".equals(purpose))||(edge!=0&&(edge<800||edge>MAX_EDGE))||quality<60||quality>100||targetKiB<0||targetKiB>32768||(edge==0&&(quality!=100||targetKiB!=0)))throw new IllegalArgumentException("Invalid output profile");
        this.purpose=purpose;this.edge=edge;this.quality=quality;this.targetKiB=targetKiB;
    }
    boolean original(){return edge==0;}
    String key(){return String.format(Locale.ROOT,"v%d-%s-e%d-q%d-k%d",VERSION,purpose,edge,quality,targetKiB);}
    int[] dimensions(int w,int h,int orientation)throws IOException{
        if(w<1||h<1||(long)w*h>100_000_000L||orientation<0||orientation>8)throw new IOException("Source geometry outside policy");
        if(ExifOrientation.swapsAxes(orientation)){int t=w;w=h;h=t;}
        if(original())return new int[]{w,h};
        double factor=Math.min(1d,(double)edge/Math.max(w,h));int ow=Math.max(1,(int)Math.round(w*factor)),oh=Math.max(1,(int)Math.round(h*factor));
        if((long)ow*oh>MAX_PIXELS)throw new IOException("Output exceeds 24 MP safety cap; choose a smaller edge");return new int[]{ow,oh};
    }
    int[] attempts(){if(original()||targetKiB==0)return new int[]{quality};return java.util.stream.IntStream.of(quality,Math.max(60,quality-10),Math.max(60,quality-20),60).distinct().toArray();}
    boolean meets(long bytes){return targetKiB==0||bytes<=targetKiB*1024L;}
}
