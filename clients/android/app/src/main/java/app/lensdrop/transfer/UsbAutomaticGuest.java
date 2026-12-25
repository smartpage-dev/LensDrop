package app.lensdrop.transfer;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ContentValues;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.webkit.WebView;
import app.lensdrop.transfer.usb.UsbDeliverySource;
import app.lensdrop.transfer.usb.UsbDiagnostics;
import app.lensdrop.transfer.usb.UsbDiagnostics.Flow;
import android.os.SystemClock;
import java.io.IOException;
import java.util.*;
import java.util.function.*;
import org.json.*;

/** USB is an alternative verified source for the existing jobs, early Single QR,
 * guest_groups, registration, assignment, upload and ticket ledgers. The receiver
 * pointer is USB-specific, so switching sources cannot redirect a Watch Folder group. */
public final class UsbAutomaticGuest {
    private final Activity host; private final Config config; private final String scope,base,secret,iv;
    private final BooleanSupplier foreground; private final Consumer<String> status; private final UsbInlineTicket tickets;
    public UsbAutomaticGuest(Activity a,String scope,BooleanSupplier fg,BooleanSupplier safe,Consumer<String> status){host=a;config=new Config(a);this.scope=scope;foreground=fg;this.status=status;base=config.get("base");secret=config.get("secret");iv=config.get("iv");tickets=new UsbInlineTicket(a,scope,this::current,safe,status);}
    public boolean current(){return foreground.getAsBoolean()&&scope.equals(config.get("scope"))&&base.equals(config.get("base"))&&secret.equals(config.get("secret"))&&iv.equals(config.get("iv"));}
    private void check()throws IOException{if(!current())throw new MediaWorkGuard.Deferred();}
    public String group(){try(QueueDb q=new QueueDb(host)){return new WatchLedger(q).usbActive(scope);}}
    public String newGroup()throws IOException{check();try(QueueDb q=new QueueDb(host)){return new WatchLedger(q).usbNext(scope);}}
    public String resumeGroup(String id)throws IOException{check();TicketProtocol.uuid(id);try(QueueDb q=new QueueDb(host)){return new WatchLedger(q).usbResume(scope,id);}}
    public String draft(){return null;}
    public void admitCapture(String id,String target,String name,long bytes,long time,boolean prepare,String hash)throws IOException{check();try(QueueDb q=new QueueDb(host)){UsbAutoLedger.admit(q,scope,id,target,bytes,time,prepare,hash);}}
    public void ready(String id,long bytes,String hash)throws IOException{check();try(QueueDb q=new QueueDb(host)){UsbAutoLedger.ready(q,scope,id,bytes,hash);}}
    public static final class Row {public final String id,target,state,path,label;public final boolean registered,verified,linked,qrAttention;Row(Cursor c){id=c.getString(0);target=c.getString(1);state=c.getString(2);path=c.getString(3);label=c.getString(4);registered=c.getInt(5)>=1;verified=c.getInt(5)==2;linked=c.getInt(6)==1;qrAttention=!verified&&c.getLong(7)==Long.MAX_VALUE;}}
    public Map<String,Row> rows(){Map<String,Row> rows=new HashMap<>();try(QueueDb q=new QueueDb(host);Cursor c=q.getReadableDatabase().rawQuery("SELECT id,delivery_id,state,COALESCE(single_path,'/p/'||early_token),COALESCE(single_label,''),early_registered,delivery_synced,early_next FROM jobs WHERE scope=? AND uri LIKE 'lensdrop-usb://capture/%'",new String[]{scope})){while(c.moveToNext()){Row row=new Row(c);rows.put(row.id,row);}}return rows;}
    public String groupFor(String capture){Row r=rows().get(capture);return r==null?null:r.target;}
    public boolean groupDone(String capture){Row r=rows().get(capture);return r!=null&&r.linked;}
    public String singleFor(String capture){Row r=rows().get(capture);return r!=null&&r.path!=null?capture:null;}
    public boolean singlePending(String capture){Row r=rows().get(capture);return r!=null&&!r.registered;}
    public String groupLabel()throws Exception{String id=group();return id==null?"New guest group":linkLabel(id);}
    private JSONObject link(String id)throws Exception{
        if(id==null)return null;TicketProtocol.uuid(id);try(QueueDb q=new QueueDb(host)){
            try(Cursor c=q.getReadableDatabase().rawQuery("SELECT id,single_id,single_label,COALESCE(single_path,'/p/'||early_token),early_registered,state,early_next FROM jobs WHERE scope=? AND id=? AND uri=? AND early_token IS NOT NULL AND state NOT IN ('retired_local','skipped')",new String[]{scope,id,UsbDeliverySource.PREFIX+id})){
                if(c.moveToFirst())return new JSONObject().put("id",c.isNull(1)?c.getString(0):c.getString(1)).put("label",c.isNull(2)?TicketProtocol.earlySingleLabel(c.getString(0)):c.getString(2)).put("guest_path",c.getString(3)).put("registered",c.getInt(4)>=1).put("attention",c.getInt(4)!=2&&c.getLong(6)==Long.MAX_VALUE).put("state",c.getString(5));
            }
            JSONObject g=new WatchLedger(q).group(scope,id);if(g==null||!"open".equals(g.optString("state")))return null;return g;
        }
    }
    public String linkLabel(String id)throws Exception{JSONObject g=link(id);return g==null?"QR preparing":g.getString("label");}
    public WebView qrView(String id)throws Exception{JSONObject g=link(id);if(g==null)return null;return GuestQrDialog.view(host,scope,g.getString("guest_path"));}
    public void show(String id,boolean print){try{check();JSONObject g=link(id);if(g==null){if(print)UsbDiagnostics.flow(host,scope,Flow.TICKET_REJECTED,0,3);status.accept("QR preparing automatically; no manual upload required.");return;}if(print&&g.optBoolean("attention")){UsbDiagnostics.flow(host,scope,Flow.TICKET_REJECTED,0,3);status.accept("This QR needs cloud reconciliation. Retry guest link before printing another ticket.");return;}if(print)tickets.confirm(g);else GuestQrDialog.show(host,scope,g.getString("label"),g.getString("guest_path"),true);}catch(Exception e){status.accept("QR unavailable; check event and retained job.");}}
    public void history(Consumer<String> viewGroup){try(QueueDb q=new QueueDb(host)){JSONArray a=new WatchLedger(q).usbHistory(scope);if(a.length()==0){status.accept("No USB groups yet.");return;}String[] labels=new String[a.length()];for(int i=0;i<a.length();i++)labels[i]=a.getJSONObject(i).getString("label");new AlertDialog.Builder(host).setTitle("Previous group QR · display only").setItems(labels,(d,n)->{try{JSONObject g=a.getJSONObject(n);String id=g.getString("id");new AlertDialog.Builder(host).setTitle(g.getString("label")).setMessage("The receiving group remains unchanged.").setPositiveButton("View photos",(x,y)->viewGroup.accept(id)).setNeutralButton("Show QR",(x,y)->show(id,false)).setNegativeButton("Close",null).show();}catch(Exception e){status.accept("Group unavailable.");}}).setNegativeButton("Close",null).show();}catch(Exception e){status.accept("Group history unavailable.");}}
    public boolean processOne(MediaWorkGuard guard)throws Exception{
        long start=SystemClock.elapsedRealtime();UsbDiagnostics.flow(host,scope,Flow.AUTO_MEDIA_START,0,0);
        try{check();guard.check();try(UploadEngine engine=new UploadEngine(host,true)){boolean work=engine.tickUsb(()->{check();guard.check();});UsbDiagnostics.flow(host,scope,Flow.AUTO_MEDIA_END,SystemClock.elapsedRealtime()-start,work?1:0);return work;}}
        catch(MediaWorkGuard.Deferred e){UsbDiagnostics.flow(host,scope,Flow.AUTO_MEDIA_DEFERRED,SystemClock.elapsedRealtime()-start,0);throw e;}
        catch(Exception e){UsbDiagnostics.flow(host,scope,Flow.AUTO_MEDIA_ERROR,SystemClock.elapsedRealtime()-start,0);throw e;}
    }
    public boolean hasPending(){try(QueueDb q=new QueueDb(host);Cursor c=q.getReadableDatabase().rawQuery("SELECT 1 FROM jobs WHERE scope=? AND uri LIKE 'lensdrop-usb://capture/%' AND ((state IN ('queued','retry','uploading') AND early_registered=1 AND next_try<=?) OR ((early_registered=0 AND state NOT IN ('usb_preparing','retired_local','skipped') OR early_registered=1 AND state='uploaded') AND early_next<=?) OR (state='uploaded' AND early_registered=2 AND delivery_id IS NOT NULL AND delivery_synced=0 AND delivery_next<=?)) LIMIT 1",new String[]{scope,Long.toString(System.currentTimeMillis()),Long.toString(System.currentTimeMillis()),Long.toString(System.currentTimeMillis())})){if(c.moveToFirst())return true;return new WatchLedger(q).usbToSync(scope).length()>0;}catch(Exception e){return false;}}
    public void retry(){SavedMediaWake49.changed();try(QueueDb q=new QueueDb(host)){q.getWritableDatabase().execSQL("UPDATE jobs SET state=CASE WHEN state='blocked' THEN 'retry' ELSE state END,next_try=0,early_next=0,delivery_next=0,file_failures=0 WHERE scope=? AND uri LIKE 'lensdrop-usb://capture/%' AND state NOT IN ('retired_local','skipped')",new Object[]{scope});}}
    public void trimTicketCache(){TicketArtwork.trimCache();} public void prepareTicketPrinter(){tickets.preparePrinter();} public void retryUnsentTicket(){tickets.retryFailed();} public boolean ticketSending(){return tickets.sending();}public void pause(){tickets.pause();}public void close(){tickets.close();}
    public static JSONObject diagnostics(QueueDb q,String scope)throws Exception{JSONObject out=new JSONObject(),states=new JSONObject();try(Cursor c=q.getReadableDatabase().rawQuery("SELECT state,count(*) FROM jobs WHERE scope=? AND uri LIKE 'lensdrop-usb://capture/%' GROUP BY state",new String[]{scope})){while(c.moveToNext())states.put(c.getString(0),c.getLong(1));}out.put("states",states);try(Cursor c=q.getReadableDatabase().rawQuery("SELECT count(*),COALESCE(sum(CASE WHEN early_registered>=1 THEN 1 ELSE 0 END),0),COALESCE(sum(CASE WHEN delivery_id IS NOT NULL AND delivery_synced=0 THEN 1 ELSE 0 END),0),COALESCE(sum(CASE WHEN early_registered=2 THEN 1 ELSE 0 END),0),COALESCE(sum(CASE WHEN early_registered<>2 AND early_next=9223372036854775807 THEN 1 ELSE 0 END),0) FROM jobs WHERE scope=? AND uri LIKE 'lensdrop-usb://capture/%'",new String[]{scope})){if(c.moveToFirst())out.put("local_qr_count",c.getLong(0)).put("registered_qr_count",c.getLong(1)).put("group_membership_pending",c.getLong(2)).put("verified_single_receipts",c.getLong(3)).put("qr_attention",c.getLong(4));}return out;}
}
