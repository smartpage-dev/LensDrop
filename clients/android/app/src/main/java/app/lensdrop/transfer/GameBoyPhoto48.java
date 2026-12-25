package app.lensdrop.transfer;

/** Pure Java renderer, based on RetroBooth v0.9.10 pixelPhoto. No JPEG processing,
 * printer I/O, identity selection or cloud calls. Input is a cropped, 128-wide gray image. */
final class GameBoyPhoto48 {
    enum Aspect {
        GAME_BOY(112), CLASSIC_4_3(96), WIDE_16_9(72);
        final int height; Aspect(int height){this.height=height;}
    }
    enum Size {
        COMPACT(128,2), FULL_WIDTH(128,3), RETRO_MINI(64,3), DIRECT_DOT(128,1);
        final int logicalWidth,scale;
        Size(int logicalWidth,int scale){this.logicalWidth=logicalWidth;this.scale=scale;}
        int logicalHeight(Aspect a){return a.height*logicalWidth/LOW_WIDTH;}
        int width(){return logicalWidth*scale;}
        int height(Aspect a){return logicalHeight(a)*scale;}
    }
    static final int LOW_WIDTH=128;
    private static final int[] BAYER={0,8,2,10,12,4,14,6,3,11,1,9,15,7,13,5};
    private static final int[] ORDER3={0,7,3,6,4,1,2,5,8};
    private static final int[] ORDER2={0,2,3,1};
    static final class Raster {
        final int width,height,rowBytes,blackDots,maxBlackRow;
        private final byte[] bits;
        Raster(int width,int height,byte[] bits){
            if(width<8||width>384||width%8!=0||height<1||height>336||bits==null||bits.length!=width/8*height)throw new IllegalArgumentException("raster bounds");
            this.width=width;this.height=height;this.rowBytes=width/8;this.bits=bits.clone();
            int n=0,m=0;for(int y=0;y<height;y++){int r=0;for(int x=0;x<rowBytes;x++)r+=Integer.bitCount(this.bits[y*rowBytes+x]&255);n+=r;m=Math.max(m,r);}blackDots=n;maxBlackRow=m;
        }
        byte[] bytes(){return bits.clone();}
        boolean black(int x,int y){if(x<0||x>=width||y<0||y>=height)throw new IllegalArgumentException("coordinate");return (bits[y*rowBytes+(x>>3)]&(128>>(x&7)))!=0;}
        double coverage(){return blackDots/(double)(width*height);}
        /** Single contiguous GS v 0 command, never inserts feed between raster rows. */
        byte[] command(){byte[] out=new byte[8+bits.length];out[0]=29;out[1]=118;out[2]=48;out[3]=0;out[4]=(byte)rowBytes;out[5]=(byte)(rowBytes>>8);out[6]=(byte)height;out[7]=(byte)(height>>8);System.arraycopy(bits,0,out,8,bits.length);return out;}
    }
    private GameBoyPhoto48(){}
    static Raster render(byte[] gray,Aspect aspect,Size size,boolean autoLevels,int brightness,int contrastPercent,boolean gentle){
        return render(gray,aspect,size,autoLevels,brightness,contrastPercent,gentle,false);
    }
    static Raster render(byte[] gray,Aspect aspect,Size size,boolean autoLevels,int brightness,int contrastPercent,boolean gentle,boolean balanced){
        if(aspect==null||size==null||gray==null||gray.length!=LOW_WIDTH*aspect.height||brightness< -40||brightness>40||contrastPercent<50||contrastPercent>150)throw new IllegalArgumentException("photo settings bounds");
        // Preserve the original 128-wide Android crop for existing layouts. Mini uses
        // a 2x2 area average BEFORE auto-levels and four-tone quantization.
        final int lowWidth=size.logicalWidth,lowHeight=size.logicalHeight(aspect);
        if(size==Size.RETRO_MINI){
            byte[] mini=new byte[lowWidth*lowHeight];
            for(int y=0;y<lowHeight;y++)for(int x=0;x<lowWidth;x++){
                int i=2*y*LOW_WIDTH+2*x;
                mini[y*lowWidth+x]=(byte)(((gray[i]&255)+(gray[i+1]&255)+(gray[i+LOW_WIDTH]&255)+(gray[i+LOW_WIDTH+1]&255)+2)/4);
            }
            gray=mini;
        }
        int[] hist=new int[256];for(byte v:gray)hist[v&255]++;
        int lo=0,hi=255;
        if(autoLevels){int acc=0;for(int i=0;i<256;i++){acc+=hist[i];if(acc>=gray.length*.02){lo=i;break;}}acc=0;for(int i=255;i>=0;i--){acc+=hist[i];if(acc>=gray.length*.02){hi=i;break;}}}
        int scale=size.scale,width=size.width(),height=size.height(aspect),stride=width/8;
        byte[] out=new byte[stride*height];
        int[] order=scale==3?ORDER3:ORDER2;
        int[] counts=scale==3?(gentle?new int[]{7,5,2,0}:new int[]{9,6,3,0}):(gentle?new int[]{3,2,1,0}:new int[]{4,3,1,0});
        for(int y=0;y<lowHeight;y++)for(int x=0;x<lowWidth;x++){
            int v=gray[y*lowWidth+x]&255;
            double n=autoLevels&&hi-lo>10?clamp((v-lo)/(double)(hi-lo)):v/255.0;
            if(contrastPercent!=100||brightness!=0)n=clamp((n-.5)*contrastPercent/100.0+.5+brightness/100.0);
            int threshold=BAYER[balanced?((x*5+y*7)&15):(y%4)*4+x%4];
            if(size==Size.DIRECT_DOT){
                // One physical printer dot per logical pixel. Gentle limits the
                // darkest uniform tone to 75% coverage; no scaling or raster feeds.
                if(gentle)n=Math.max(.25,n);
                if(n<(threshold+.5)/16.0)out[y*stride+(x>>3)]|=(byte)(128>>(x&7));
                continue;
            }
            int level=Math.max(0,Math.min(3,(int)Math.round(n*3+(threshold/16.0-.5)*.65)));
            // Gentle mode alternates dot rows across cells, rather than aligning all
            // dark dots on the same thermal head row. Reference mode is unchanged.
            int phase=balanced?((x+x/16+y)%scale):gentle?(x+y)%scale:0;
            for(int dy=0;dy<scale;dy++)for(int dx=0;dx<scale;dx++)if(order[((dy+phase)%scale)*scale+dx]<counts[level]){
                int px=x*scale+dx,py=y*scale+dy;out[py*stride+(px>>3)]|=(byte)(128>>(px&7));
            }
        }
        return new Raster(width,height,out);
    }
    private static double clamp(double n){return Math.max(0,Math.min(1,n));}
    /** Synthetic diagnostic. Vertical rails should remain uninterrupted; no horizontal seam is intentional.
     * Four tone bars at top, gradient below. Gentle mode avoids a full-solid-black slab. */
    static Raster diagnostic(Aspect aspect,Size size,boolean gentle){return render(diagnosticGray(aspect),aspect,size,false,0,100,gentle);}
    static Raster diagnosticBalanced(Aspect aspect,Size size,boolean gentle,boolean balanced){
        byte[] gray=new byte[LOW_WIDTH*aspect.height];int[] tones={40,80,120,160,200,230};
        for(int y=0;y<aspect.height;y++)for(int x=0;x<LOW_WIDTH;x++){
            int v=y<aspect.height*3/4?tones[Math.min(5,y*8/aspect.height)]:x<64?0:128;
            if(x<2||x>=126)v=0;gray[y*LOW_WIDTH+x]=(byte)v;
        }
        return render(gray,aspect,size,false,0,100,gentle,balanced);
    }
    static byte[] diagnosticGray(Aspect aspect){
        byte[] gray=new byte[LOW_WIDTH*aspect.height];int[] levels={16,88,168,248};
        for(int y=0;y<aspect.height;y++)for(int x=0;x<LOW_WIDTH;x++){
            int value=y<aspect.height/2?levels[Math.min(3,x/32)]:(int)(255*x/127.0);
            if(x<2||x>=126)value=0;
            gray[y*LOW_WIDTH+x]=(byte)value;
        }
        return gray;
    }
}
