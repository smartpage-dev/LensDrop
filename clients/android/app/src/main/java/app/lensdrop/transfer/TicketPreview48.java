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
import android.widget.ImageView;
import com.google.zxing.BarcodeFormat;
import com.google.zxing.EncodeHintType;
import com.google.zxing.MultiFormatWriter;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel;
import java.util.EnumMap;

/** Exact monochrome photo pixels from confirmed packet, paper text and native-QR placeholder.
 * Native QR still uses the existing firmware command; preview encodes the same content, not necessarily the same mask or exact modules. */
final class TicketPreview48 {
    private TicketPreview48(){}
    static int dp(Activity a,int n){return Math.round(n*a.getResources().getDisplayMetrics().density);}
    private static int gravity(TicketLayout48.Align align){return align==TicketLayout48.Align.CENTER?Gravity.CENTER_HORIZONTAL:align==TicketLayout48.Align.RIGHT?Gravity.RIGHT:Gravity.LEFT;}
    private static void row(Activity a,LinearLayout l,TicketPacket48.Row r){TextView t=new TextView(a);t.setText(r.text);t.setTextColor(r.ink==TicketPacket48.Ink.BANNER?Color.WHITE:Color.BLACK);t.setTextSize(r.ink==TicketPacket48.Ink.TITLE?18:12);t.setTypeface(Typeface.MONOSPACE,r.ink==TicketPacket48.Ink.NORMAL?Typeface.NORMAL:Typeface.BOLD);if(r.ink==TicketPacket48.Ink.BANNER)t.setBackgroundColor(Color.BLACK);t.setGravity(gravity(r.align));t.setPadding(0,dp(a,2),0,dp(a,2));l.addView(t,new LinearLayout.LayoutParams(-1,-2));}
    static LinearLayout view(Activity a,TicketPacket48.Snapshot snapshot){return view(a,snapshot,false);}
    static LinearLayout view(Activity a,TicketPacket48.Snapshot snapshot,boolean demo){
        LinearLayout body=new LinearLayout(a);body.setOrientation(LinearLayout.VERTICAL);body.setBackgroundColor(Color.WHITE);int padding=dp(a,12);body.setPadding(padding,padding,padding,padding);
        for(TicketPacket48.Row r:snapshot.top)row(a,body,r);
        if(demo)row(a,body,new TicketPacket48.Row("DEMO / NOT A LIVE TICKET",TicketLayout48.Align.CENTER));
        if(snapshot.raster!=null){View image=new RasterView(a,snapshot.raster,snapshot.photoAlign);body.addView(image,new LinearLayout.LayoutParams(-1,-2));}
        if(snapshot.raster!=null)gap(a,body,snapshot.layout.photoGap);
        for(TicketPacket48.Row r:snapshot.middle)row(a,body,r);
        try{EnumMap<EncodeHintType,Object> hints=new EnumMap<>(EncodeHintType.class);hints.put(EncodeHintType.MARGIN,4);hints.put(EncodeHintType.ERROR_CORRECTION,ErrorCorrectionLevel.M);int pixels=240;BitMatrix bits=new MultiFormatWriter().encode(snapshot.url,BarcodeFormat.QR_CODE,pixels,pixels,hints);Bitmap code=Bitmap.createBitmap(pixels,pixels,Bitmap.Config.RGB_565);int[] colors=new int[pixels*pixels];for(int y=0;y<pixels;y++)for(int x=0;x<pixels;x++)colors[y*pixels+x]=bits.get(x,y)?Color.BLACK:Color.WHITE;code.setPixels(colors,0,pixels,0,0,pixels,pixels);ImageView qr=new ImageView(a);qr.setImageBitmap(code);qr.setScaleType(ImageView.ScaleType.FIT_CENTER);qr.setContentDescription("QR preview; native printer encodes the same link");LinearLayout.LayoutParams qp=new LinearLayout.LayoutParams(dp(a,152),dp(a,152));qp.gravity=Gravity.CENTER_HORIZONTAL;body.addView(qr,qp);}catch(Exception e){TextView qr=new TextView(a);qr.setText("NATIVE QR (actual code on paper)");qr.setGravity(Gravity.CENTER);body.addView(qr,new LinearLayout.LayoutParams(-1,dp(a,100)));}
        gap(a,body,snapshot.layout.footerGap);
        for(TicketPacket48.Row r:snapshot.bottom)row(a,body,r);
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
