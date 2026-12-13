package app.lensdrop.transfer;

import android.app.Activity;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Exact monochrome photo pixels from confirmed packet, paper text and native-QR placeholder.
 * Native QR still uses the existing firmware command, not this drawing. */
final class TicketPreview48 {
    private TicketPreview48(){}
    static int dp(Activity a,int n){return Math.round(n*a.getResources().getDisplayMetrics().density);}
    private static int gravity(TicketLayout48.Align align){return align==TicketLayout48.Align.CENTER?Gravity.CENTER_HORIZONTAL:align==TicketLayout48.Align.RIGHT?Gravity.RIGHT:Gravity.LEFT;}
    private static void row(Activity a,LinearLayout l,String s,TicketLayout48.Align align){TextView t=new TextView(a);t.setText(s);t.setTextColor(Color.BLACK);t.setTextSize(12);t.setTypeface(Typeface.MONOSPACE);t.setGravity(gravity(align));t.setPadding(0,dp(a,1),0,dp(a,1));l.addView(t,new LinearLayout.LayoutParams(-1,-2));}
    static LinearLayout view(Activity a,TicketPacket48.Snapshot snapshot){
        LinearLayout body=new LinearLayout(a);body.setOrientation(LinearLayout.VERTICAL);body.setBackgroundColor(Color.WHITE);int padding=dp(a,12);body.setPadding(padding,padding,padding,padding);
        for(TicketPacket48.Row r:snapshot.top)row(a,body,r.text,r.align);
        if(snapshot.raster!=null){View image=new RasterView(a,snapshot.raster,snapshot.photoAlign);body.addView(image,new LinearLayout.LayoutParams(-1,-2));}
        if(snapshot.raster!=null)gap(a,body,snapshot.layout.photoGap);
        TextView qr=new TextView(a);qr.setText("NATIVE QR\n(actual code on paper)");qr.setGravity(Gravity.CENTER);qr.setTypeface(Typeface.MONOSPACE);qr.setTextColor(Color.BLACK);qr.setBackgroundColor(0xffeeeeee);body.addView(qr,new LinearLayout.LayoutParams(-1,dp(a,100)));
        gap(a,body,snapshot.layout.footerGap);
        for(TicketPacket48.Row r:snapshot.bottom)row(a,body,r.text,r.align);
        return body;
    }
    private static void gap(Activity a,LinearLayout b,int dots){if(dots>0){View v=new View(a);b.addView(v,new LinearLayout.LayoutParams(-1,dp(a,Math.max(1,dots/2))));}}
    private static final class RasterView extends View {
        final GameBoyPhoto48.Raster raster;final TicketLayout48.Align align;final Bitmap bitmap;final Paint paint=new Paint();
        RasterView(Activity a,GameBoyPhoto48.Raster r,TicketLayout48.Align alignment){super(a);raster=r;align=alignment;bitmap=TicketBitmap48.bitmap(r);paint.setFilterBitmap(false);paint.setAntiAlias(false);setContentDescription("Exact "+r.width+" by "+r.height+" monochrome ticket bitmap");}
        @Override protected void onMeasure(int widthSpec,int heightSpec){int w=MeasureSpec.getSize(widthSpec);if(w<=0)w=384;setMeasuredDimension(w,Math.max(1,Math.round(w*raster.height/384f)));}
        @Override protected void onDraw(Canvas c){super.onDraw(c);c.drawColor(Color.WHITE);float width=getWidth()*raster.width/384f,x=align==TicketLayout48.Align.CENTER?(getWidth()-width)/2:align==TicketLayout48.Align.RIGHT?getWidth()-width:0;c.drawBitmap(bitmap,null,new RectF(x,0,x+width,getHeight()),paint);}
    }
}
