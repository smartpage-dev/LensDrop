package app.lensdrop.transfer;
import android.content.ContentValues;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import java.io.IOException;
import java.util.Objects;
import org.json.JSONObject;
/** The automatic source adapter uses the common queue. Local QR token, capture identity,
 * event and guest target are written together; retries never replace these fields. */
final class UsbAutoLedger {
    static final String PREFIX="lensdrop-usb://capture/";
    static void admit(QueueDb q,String scope,String id,String target,long bytes,long time,boolean prepare,String hash)throws IOException{
        TicketProtocol.uuid(id);String delivery="single".equals(target)?null:TicketProtocol.uuid(target);String uri=PREFIX+id;
        if(bytes<=0||bytes>64L*1024*1024||time<0||!hash.matches("[a-f0-9]{64}"))throw new IOException("Invalid capture identity");
        SQLiteDatabase db=q.getWritableDatabase();db.beginTransaction();try{
            try(Cursor c=db.rawQuery("SELECT scope,uri,delivery_id,modified,archive_private,early_token FROM jobs WHERE id=?",new String[]{id})){
                if(c.moveToFirst()){
                    if(!scope.equals(c.getString(0))||!uri.equals(c.getString(1))||!Objects.equals(delivery,c.getString(2))||time!=c.getLong(3)||c.getInt(4)!=1||c.getString(5)==null)throw new IOException("USB job identity changed");
                    db.setTransactionSuccessful();return;
                }
            }
            if(delivery!=null){WatchLedger w=new WatchLedger(q);JSONObject group=w.group(scope,delivery);if(!w.isUsbGroup(scope,delivery)||group==null||!"open".equals(group.optString("state"))||!"group".equals(group.optString("kind")))throw new IOException("Pinned group unavailable");}
            ContentValues v=new ContentValues();v.put("id",id);v.put("scope",scope);v.put("uri",uri);v.put("name","USB-"+id+".jpg");v.put("size",bytes);v.put("modified",time);v.put("created",time);v.put("delivery_id",delivery);v.put("archive_private",1);v.put("selection_hidden",1);v.put("early_token",InstantQr.token());v.put("state",prepare?"usb_preparing":"queued");if(!prepare)v.put("sha",hash);
            if(db.insertOrThrow("jobs",null,v)<0)throw new IOException("USB admission failed");db.setTransactionSuccessful();
        }catch(IOException e){throw e;}catch(Exception e){throw new IOException("Shared QR admission failed; capture retained",e);}finally{db.endTransaction();}
    }
    static void ready(QueueDb q,String scope,String id,long bytes,String hash)throws IOException{
        TicketProtocol.uuid(id);if(bytes<=0||bytes>64L*1024*1024||!hash.matches("[a-f0-9]{64}"))throw new IOException("Invalid delivery asset");
        SQLiteDatabase db=q.getWritableDatabase();db.beginTransaction();try{
            db.execSQL("UPDATE jobs SET size=?,sha=?,state='queued',next_try=0,error=NULL WHERE scope=? AND id=? AND uri=? AND state='usb_preparing' AND early_registered=0 AND upload IS NULL",new Object[]{bytes,hash,scope,id,PREFIX+id});
            try(Cursor c=db.rawQuery("SELECT size,sha FROM jobs WHERE scope=? AND id=? AND uri=?",new String[]{scope,id,PREFIX+id})){if(!c.moveToFirst()||bytes!=c.getLong(0)||!hash.equals(c.getString(1)))throw new IOException("Delivery asset identity mismatch");}
            db.setTransactionSuccessful();
        }finally{db.endTransaction();}
    }
    private UsbAutoLedger(){}
}
