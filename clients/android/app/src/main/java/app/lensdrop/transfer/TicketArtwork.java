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
    private static String key(String scope,String version)throws Exception{if(scope==null||scope.isEmpty())throw new IllegalStateException("Pair an event first.");return "ticket-layout-"+version+"-"+CloudApi.sha(scope.getBytes(StandardCharsets.UTF_8));}
    static TicketLayout48 load(Config c,String scope)throws Exception{
        String value=c.get(key(scope,"v2"));
        if(!value.isEmpty()) {java.util.Properties p=new java.util.Properties();p.load(new StringReader(value));return TicketLayout48.parse(p);}
        value=c.get(key(scope,"v1"));if(value.isEmpty())return new TicketLayout48();JSONObject j=new JSONObject(value);
        return TicketLayoutMigration48.from(new TicketLayout(j.getString("h1"),j.getString("h2"),j.getString("f1"),j.getString("f2"),j.getString("f3"),j.getBoolean("photo")));
    }
    static void save(Config c,String scope,TicketLayout48 l)throws Exception{
        if(!scope.equals(c.get("scope")))throw new IllegalStateException("Event changed. Reopen designer.");
        StringWriter out=new StringWriter();l.serialize().store(out,null);
        if(!c.prefs.edit().putString(key(scope,"v2"),out.toString()).commit())throw new IOException("Could not save layout");
    }
    static final class Prepared {
        final TicketPacket48.Snapshot snapshot;final Selection selection;final String note; final TicketWirePacing.Profile profile;private final String base,secret,iv;
        Prepared(TicketPacket48.Snapshot snapshot,Selection s,String n,TicketWirePacing.Profile profile,Config c){base=c.get("base");secret=c.get("secret");iv=c.get("iv");this.snapshot=snapshot;selection=s;this.profile=profile;note=n+"\nPhoto send profile: "+profile+(profile!=snapshot.layout.profile?" (requested profile not qualified for this raster; Safe fallback)":"")+". Confirm this one send.";}
        boolean credentials(Config c){return base.equals(c.get("base"))&&secret.equals(c.get("secret"))&&iv.equals(c.get("iv"));}
        byte[] packet(){return snapshot.bytes();}
        void recheck(QueueDb q,String scope,String delivery,String url)throws Exception{if(selection!=null&&!selection.same(TicketPhotoSelection.find(q,scope,delivery,url,selection.job)))throw new IllegalStateException("Ticket photo assignment changed. Reopen preview.");}
    }
    static Prepared prepare(Context c,QueueDb q,String scope,String id,String delivery,String label,String url,BooleanSupplier safe)throws Exception{
        TicketProtocol.packet(scope,id,delivery,label,url);Config config=new Config(c);TicketLayout48 l=load(config,scope);GameBoyPhoto48.Raster r=null;Selection s=null;String note="Photo off (QR-only).";
        if(l.photo){note="Photo unavailable or not yet verified. Confirm QR-only, or cancel and try later.";
            if(safe.getAsBoolean())try{Selection candidate=TicketPhotoSelection.find(q,scope,delivery,url,null);if(candidate!=null){Bitmap b=localPhoto(c,scope,candidate,safe);if(b!=null)try{if(safe.getAsBoolean()){r=TicketBitmap48.render(b,l);s=candidate;note=candidate.group?"Latest locally assigned photo in this group; inspect before printing.":"Selected Single photo; inspect before printing.";}}finally{b.recycle();}}}catch(Exception e){/* Explicit QR-only fallback, no guessed image. */}
        }
        if(!safe.getAsBoolean()||!scope.equals(config.get("scope")))throw new IllegalStateException("Event or screen changed. Reopen preview.");
        TicketPacket48.Snapshot snap=TicketPacket48.prepare(scope,id,delivery,label,url,config.get("event"),l,r,l.photo&&r==null);
        return new Prepared(snap,s,note,TicketProfileGate481.selected(config,scope,config.get("ticket_printer"),snap),config);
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
    static ScrollView confirmView(Activity a,Prepared p,String note){ScrollView s=new ScrollView(a);LinearLayout body=LuceUi.column(a);int pad=LuceUi.dp(a,16);body.setPadding(pad,pad,pad,pad);s.addView(body);body.addView(TicketPreview48.view(a,p.snapshot));LuceUi.label(a,body,p.note+"\n"+TicketRasterReport48.summary(p.snapshot.raster)+"\n\n"+note+"\n\nNot a photo-print entitlement.",14,false);return s;}
    private TicketArtwork(){}
}
