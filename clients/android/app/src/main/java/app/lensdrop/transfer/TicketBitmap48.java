package app.lensdrop.transfer;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;

/** Android edge of the renderer. Supply an already-oriented, scope-verified local photo.
 * The original is never altered, persisted or recycled by this adapter. */
final class TicketBitmap48 {
    private TicketBitmap48(){}
    static GameBoyPhoto48.Raster render(Bitmap original,TicketLayout48 layout){
        layout.validate();if(original==null||original.isRecycled()||original.getWidth()<1||original.getHeight()<1)throw new IllegalArgumentException("No verified image");
        int w=128,h=layout.aspect.height;
        Bitmap low=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);
        try {
            Canvas canvas=new Canvas(low);canvas.drawColor(Color.WHITE);
            float scale=Math.max(w/(float)original.getWidth(),h/(float)original.getHeight());
            float tw=original.getWidth()*scale,th=original.getHeight()*scale;
            canvas.drawBitmap(original,null,new RectF((w-tw)/2,(h-th)/2,(w+tw)/2,(h+th)/2),new Paint(Paint.FILTER_BITMAP_FLAG));
            int[] rgba=new int[w*h];low.getPixels(rgba,0,w,0,0,w,h);byte[] gray=new byte[w*h];
            for(int i=0;i<gray.length;i++){int c=rgba[i];gray[i]=(byte)Math.round(.299*((c>>16)&255)+.587*((c>>8)&255)+.114*(c&255));}
            return GameBoyPhoto48.render(gray,layout.aspect,layout.size,layout.autoLevels,layout.brightness,layout.contrast,layout.gentle,layout.rowBalanced);
        }finally{low.recycle();}
    }
    static Bitmap bitmap(GameBoyPhoto48.Raster raster){
        Bitmap b=Bitmap.createBitmap(raster.width,raster.height,Bitmap.Config.ARGB_8888);
        int[] row=new int[raster.width];for(int y=0;y<raster.height;y++){for(int x=0;x<raster.width;x++)row[x]=raster.black(x,y)?Color.BLACK:Color.WHITE;b.setPixels(row,0,raster.width,0,y,raster.width,1);}return b;
    }
}
