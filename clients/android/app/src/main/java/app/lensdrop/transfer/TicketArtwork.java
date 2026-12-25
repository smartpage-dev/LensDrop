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
    private static final TicketRasterCache491 CACHE=new TicketRasterCache491();
    static void trimCache(){CACHE.clear();}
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
        final TicketPacket48.Snapshot snapshot;final Selection selection;final String note; final TicketWirePacing.Profile profile;private final String base,secret,iv,eventName,noteBase;final TicketRasterCache491.Timing timing;
        Prepared(TicketPacket48.Snapshot snapshot,Selection s,String n,TicketWirePacing.Profile profile,Config c,String eventName,TicketRasterCache491.Timing timing){base=c.get("base");secret=c.get("secret");iv=c.get("iv");this.snapshot=snapshot;selection=s;this.profile=profile;this.eventName=eventName;this.noteBase=n;this.timing=timing;note=n+"\nPhoto send profile: "+profile+(profile!=snapshot.layout.profile?" (requested profile not qualified for this raster; Safe fallback)":"")+". Confirm this one send.";}
        boolean credentials(Config c){return base.equals(c.get("base"))&&secret.equals(c.get("secret"))&&iv.equals(c.get("iv"));}
        byte[] packet(){return snapshot.bytes();}
        Prepared reissue(String scope,String id,Config c){
            if(!credentials(c)||!scope.equals(c.get("scope")))throw new IllegalStateException("Ticket context changed");
            TicketPacket48.Snapshot next=TicketPacket48.prepare(scope,id,snapshot.delivery,snapshot.label,snapshot.url,eventName,snapshot.layout,snapshot.raster,snapshot.layout.photo&&snapshot.raster==null);
            TicketRasterCache491.Timing reused=new TicketRasterCache491.Timing();reused.reusedPinned=snapshot.raster!=null;
            return new Prepared(next,selection,noteBase,TicketProfileGate481.selected(c,scope,c.get("ticket_printer"),next),c,eventName,reused);
        }
        void recheck(QueueDb q,String scope,String delivery,String url)throws Exception{if(selection!=null&&!selection.same(TicketPhotoSelection.find(q,scope,delivery,url,selection.job)))throw new IllegalStateException("Ticket photo assignment changed. Reopen preview.");}
    }
    static Prepared prepare(Context c,QueueDb q,String scope,String id,String delivery,String label,String url,BooleanSupplier safe)throws Exception{
        long began=android.os.SystemClock.elapsedRealtime();TicketRasterCache491.Timing timing=new TicketRasterCache491.Timing();TicketProtocol.packet(scope,id,delivery,label,url);Config config=new Config(c);TicketLayout48 l=load(config,scope);GameBoyPhoto48.Raster r=null;Selection s=null;String note="Photo off (QR-only).";
        if(l.photo){note="Photo unavailable or not yet verified. Confirm QR-only, or cancel and try later.";
            if(safe.getAsBoolean())try{Selection candidate=TicketPhotoSelection.find(q,scope,delivery,url,null);if(candidate!=null){r=renderPhoto(c,scope,candidate,l,safe,timing);if(r!=null&&safe.getAsBoolean()){s=candidate;note=candidate.group?"Latest locally assigned photo in this group; inspect before printing.":"Selected Single photo; inspect before printing.";}else r=null;}}catch(Exception e){r=null;s=null;/* Explicit QR-only fallback, no guessed image. */}
        }
        if(!safe.getAsBoolean()||!scope.equals(config.get("scope")))throw new IllegalStateException("Event or screen changed. Reopen preview.");
        String eventName=config.get("event");TicketPacket48.Snapshot snap=TicketPacket48.prepare(scope,id,delivery,label,url,eventName,l,r,l.photo&&r==null);
        timing.totalMs=android.os.SystemClock.elapsedRealtime()-began;
        return new Prepared(snap,s,note,TicketProfileGate481.selected(config,scope,config.get("ticket_printer"),snap),config,eventName,timing);
    }
    private static long now(){return android.os.SystemClock.elapsedRealtime();}
    private static GameBoyPhoto48.Raster renderPhoto(Context c,String scope,Selection s,TicketLayout48 l,BooleanSupplier safe,TicketRasterCache491.Timing timing)throws Exception{
        Bitmap b=null;String key=null;long t=now();
        if(UsbDeliverySource.isUsb(s.uri)){
            if(!s.job.equals(UsbDeliverySource.id(s.uri))||!safe.getAsBoolean())return null;
            UsbDeliverySource.TicketAsset asset=UsbDeliverySource.verifiedTicketAsset(c,scope,s.uri);timing.verifyMs=now()-t;
            if(!safe.getAsBoolean()||!scope.equals(new Config(c).get("scope")))return null;
            key=TicketRasterCache491.key(scope,s.job,asset.hash,l);GameBoyPhoto48.Raster cached=CACHE.get(key);
            if(cached!=null){timing.cacheHit=true;return cached;}
            t=now();b=asset.decode(256);timing.decodeMs=now()-t;
        }else{b=localPhoto(c,scope,s,safe);timing.decodeMs=now()-t;} // SAF copy, hash and decode combined
        if(b==null)return null;try{if(!safe.getAsBoolean())return null;t=now();GameBoyPhoto48.Raster r=TicketBitmap48.render(b,l);timing.renderMs=now()-t;if(key!=null&&safe.getAsBoolean())CACHE.put(key,r);return r;}finally{b.recycle();}
    }
    private static Bitmap localPhoto(Context c,String scope,Selection s,BooleanSupplier safe)throws Exception{
        if(!scope.equals(new Config(c).get("scope"))||!safe.getAsBoolean())return null;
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
