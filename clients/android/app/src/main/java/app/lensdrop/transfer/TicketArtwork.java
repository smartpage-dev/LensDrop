package app.lensdrop.transfer;

import android.app.Activity;
import android.content.Context;
import android.graphics.*;
import android.net.Uri;
import android.widget.*;
import app.lensdrop.transfer.usb.UsbDeliverySource;
import app.lensdrop.transfer.usb.CopyVerifier;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.function.BooleanSupplier;
import org.json.JSONObject;
import app.lensdrop.transfer.TicketPhotoSelection.Selection;

/** Scope-bound layout preferences and immutable in-memory preview/packet. Never fetches an unrelated or cloud photo. */
final class TicketArtwork {
    private static final long WATCH_LIMIT=32L*1024*1024;
    private static String key(String scope)throws Exception{if(scope==null||scope.isEmpty())throw new IllegalStateException("Pair an event first.");return "ticket-layout-v1-"+CloudApi.sha(scope.getBytes(StandardCharsets.UTF_8));}
    static TicketLayout load(Config c,String scope)throws Exception{
        String value=c.get(key(scope));if(value.isEmpty())return TicketLayout.defaults();JSONObject j=new JSONObject(value);
        return new TicketLayout(j.getString("h1"),j.getString("h2"),j.getString("f1"),j.getString("f2"),j.getString("f3"),j.getBoolean("photo"));
    }
    static void save(Config c,String scope,TicketLayout l)throws Exception{
        if(!scope.equals(c.get("scope")))throw new IllegalStateException("Event changed. Reopen designer.");
        JSONObject j=new JSONObject().put("h1",l.header1).put("h2",l.header2).put("f1",l.footer1).put("f2",l.footer2).put("f3",l.footer3).put("photo",l.photo);
        if(!c.prefs.edit().putString(key(scope),j.toString()).commit())throw new IOException("Could not save layout");
    }
    static final class Prepared {
        final TicketLayout layout;final TicketLayout.Raster raster;final Selection selection;final String note,identity;
        private final byte[] bytes;
        Prepared(TicketLayout l,TicketLayout.Raster r,Selection s,String n,String identity,byte[] bytes){layout=l;raster=r;selection=s;note=n;this.identity=identity;this.bytes=bytes.clone();}
        byte[] packet(){return bytes.clone();}
        void recheck(QueueDb q,String scope,String delivery,String url)throws Exception{if(selection!=null&&!selection.same(TicketPhotoSelection.find(q,scope,delivery,url,selection.job)))throw new IllegalStateException("Ticket photo assignment changed. Reopen preview.");}
    }
    static Prepared prepare(Context c,QueueDb q,String scope,String id,String delivery,String label,String url,BooleanSupplier safe)throws Exception{
        TicketProtocol.packet(scope,id,delivery,label,url);TicketLayout l=load(new Config(c),scope);TicketLayout.Raster r=null;Selection s=null;String note="Photo off (QR-only).";
        if(l.photo){note="Photo unavailable or not yet verified. Confirm QR-only, or cancel and try later.";
            if(safe.getAsBoolean())try{Selection candidate=TicketPhotoSelection.find(q,scope,delivery,url,null);if(candidate!=null){Bitmap b=localPhoto(c,scope,candidate,safe);if(b!=null)try{if(safe.getAsBoolean()){r=raster(b);s=candidate;note=candidate.group?"Latest locally assigned photo in this group; inspect before printing.":"Selected Single photo; inspect before printing.";}}finally{b.recycle();}}}catch(Exception e){/* Explicit QR-only fallback, no guessed image. */}
        }
        return new Prepared(l,r,s,note,TicketLayout.identity(id,delivery,label),l.packet(scope,id,delivery,label,url,r));
    }
    private static Bitmap localPhoto(Context c,String scope,Selection s,BooleanSupplier safe)throws Exception{
        if(!scope.equals(new Config(c).get("scope"))||!safe.getAsBoolean())return null;
        if(UsbDeliverySource.isUsb(s.uri)){
            if(!s.job.equals(UsbDeliverySource.id(s.uri)))return null;
            return UsbDeliverySource.ticketThumbnail(c,scope,s.uri,256);
        }
        // Mutable SAF/MediaStore source: use only bytes matching this job's verified SHA.
        if(s.sha==null||!s.sha.matches("[a-f0-9]{64}")||s.size<4||s.size>WATCH_LIMIT)return null;
        Uri uri=Uri.parse(s.uri);if(!"content".equals(uri.getScheme()))return null;
        if(c.getCacheDir().getUsableSpace()<s.size+128L*1024*1024)return null;
        File f=File.createTempFile("ticket-photo-",".jpg",c.getCacheDir());
        try{
            try(InputStream in=c.getContentResolver().openInputStream(uri);OutputStream out=new FileOutputStream(f)){
                if(in==null)return null;byte[] b=new byte[65536];long n=0;int k;while((k=in.read(b))!=-1){if(!safe.getAsBoolean()||(n+=k)>s.size)return null;out.write(b,0,k);}if(n!=s.size)return null;
            }
            if(!s.sha.equals(CopyVerifier.rawHash(f,s.size))||!safe.getAsBoolean())return null;
            return ImageDecoder.decodeBitmap(ImageDecoder.createSource(f),(d,info,src)->{int w=info.getSize().getWidth(),h=info.getSize().getHeight();if(w<1||h<1||(long)w*h>100_000_000L)throw new IllegalArgumentException("Photo geometry");float scale=Math.min(1f,256f/Math.max(w,h));d.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);d.setTargetSize(Math.max(1,Math.round(w*scale)),Math.max(1,Math.round(h*scale)));d.setOnPartialImageListener(e->false);});
        }finally{f.delete();}
    }
    static TicketLayout.Raster raster(Bitmap source){
        Bitmap b=Bitmap.createBitmap(TicketLayout.PIXEL_W,TicketLayout.PIXEL_H,Bitmap.Config.ARGB_8888);
        try{Canvas canvas=new Canvas(b);canvas.drawColor(Color.WHITE);float scale=Math.min((float)b.getWidth()/source.getWidth(),(float)b.getHeight()/source.getHeight());float w=source.getWidth()*scale,h=source.getHeight()*scale;float x=(b.getWidth()-w)/2,y=(b.getHeight()-h)/2;canvas.drawBitmap(source,null,new RectF(x,y,x+w,y+h),new Paint(Paint.FILTER_BITMAP_FLAG));int[] pixels=new int[b.getWidth()*b.getHeight()];b.getPixels(pixels,0,b.getWidth(),0,0,b.getWidth(),b.getHeight());return TicketLayout.pixelArt(pixels);}finally{b.recycle();}
    }
    static TicketLayout.Raster sample(){int[] pixels=new int[TicketLayout.PIXEL_W*TicketLayout.PIXEL_H];for(int y=0;y<TicketLayout.PIXEL_H;y++)for(int x=0;x<TicketLayout.PIXEL_W;x++){int l=y<40?210:y<65?145:75;if((x-64)*(x-64)+(y-28)*(y-28)<180)l=245;if(y>38+Math.abs(x-42)/2&&y<75)l=100;if(y>54+Math.abs(x-95)/3)l=45;pixels[y*TicketLayout.PIXEL_W+x]=Color.rgb(l,l,l);}return TicketLayout.pixelArt(pixels);}
    static void draw(Activity a,LinearLayout panel,TicketLayout l,TicketLayout.Raster r,String identity,String qrCaption){
        panel.removeAllViews();panel.setBackgroundColor(Color.WHITE);int p=LuceUi.dp(a,10);panel.setPadding(p,p,p,p);
        paperText(a,panel,l.header()+identity);if(r!=null){Bitmap b=Bitmap.createBitmap(TicketLayout.WIDTH,TicketLayout.HEIGHT,Bitmap.Config.ARGB_8888);int[] pixels=new int[TicketLayout.WIDTH*TicketLayout.HEIGHT];for(int y=0;y<TicketLayout.HEIGHT;y++)for(int x=0;x<TicketLayout.WIDTH;x++)pixels[y*TicketLayout.WIDTH+x]=r.black(x,y)?Color.BLACK:Color.WHITE;b.setPixels(pixels,0,TicketLayout.WIDTH,0,0,TicketLayout.WIDTH,TicketLayout.HEIGHT);ImageView image=new ImageView(a);image.setImageBitmap(b);image.setScaleType(ImageView.ScaleType.FIT_CENTER);panel.addView(image,new LinearLayout.LayoutParams(-1,LuceUi.dp(a,150)));}
        TextView qr=paperText(a,panel,qrCaption);qr.setGravity(android.view.Gravity.CENTER);qr.setBackgroundColor(0xffeeeeee);qr.setMinHeight(LuceUi.dp(a,95));paperText(a,panel,l.footer());
    }
    private static TextView paperText(Activity a,LinearLayout panel,String s){TextView t=new TextView(a);t.setText(s);t.setTextColor(Color.BLACK);t.setTextSize(13);t.setTypeface(Typeface.MONOSPACE);panel.addView(t,new LinearLayout.LayoutParams(-1,-2));return t;}
    static ScrollView confirmView(Activity a,Prepared p,String note){ScrollView s=new ScrollView(a);LinearLayout body=LuceUi.column(a);int pad=LuceUi.dp(a,16);body.setPadding(pad,pad,pad,pad);s.addView(body);LinearLayout paper=LuceUi.column(a);body.addView(paper);draw(a,paper,p.layout,p.raster,p.identity,"NATIVE QR\n(actual code on paper)");LuceUi.label(a,body,p.note+"\n\n"+note,14,false);return s;}
    private TicketArtwork(){}
}
