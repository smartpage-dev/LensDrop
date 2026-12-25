package app.lensdrop.transfer;

import android.content.ContentValues;
import android.database.Cursor;
import org.json.JSONObject;
/** Reconciles immutable verified cloud receipts to single QR identities, one job per tick.
 * Network failures never alter upload state or source/group assignments. */
final class SingleSync {
    static void one(QueueDb q,String scope,CloudApi api)throws Exception {one(q,scope,api,false,()->{});}
    static void one(QueueDb q,String scope,CloudApi api,boolean usb,MediaWorkGuard guard)throws Exception {
        String source=usb?" AND uri LIKE 'lensdrop-usb://capture/%'":" AND uri NOT LIKE 'lensdrop-usb://capture/%'";
        // Register the immutable local token before uploading any JPEG bytes. A rejected
        // registration is retried independently and never changes the token or queue state.
        try(Cursor pre=q.getReadableDatabase().rawQuery("SELECT id,name,size,early_token,early_attempts FROM jobs WHERE scope=? AND early_token IS NOT NULL AND early_registered=0 AND is_test=0 AND early_next<=? AND state NOT IN ('skipped','retired_local','usb_preparing')"+source+" ORDER BY created,id LIMIT 1",new String[]{scope,Long.toString(System.currentTimeMillis())})){
            if(pre.moveToFirst()){
                String id=pre.getString(0),name=pre.getString(1),token=pre.getString(3);int attempts=pre.getInt(4);
                try{
                    JSONObject b=new JSONObject().put("client_id",id).put("filename",name).put("size",pre.getLong(2)).put("token",token);
                    guard.check();JSONObject r=api.call("/v1/device/single-preissue",b);
                    if(!"single".equals(r.getString("kind"))||!InstantQr.path(token).equals(r.getString("guest_path")))throw new IllegalStateException("Early QR cloud identity mismatch");
                    ContentValues values=new ContentValues();values.put("single_id",r.getString("id"));values.put("single_label",r.getString("label"));values.put("single_path",r.getString("guest_path"));values.put("early_registered",1);values.put("early_next",0);q.update(id,values);
                }catch(MediaWorkGuard.Deferred e){throw e;}catch(Exception e){
                    String code=e instanceof CloudApi.Failure?((CloudApi.Failure)e).code:"registration_network_error";
                    boolean pausedAuth="device_token_invalid_or_revoked".equals(code)||"device_revoked".equals(code)||code.startsWith("http_401")||code.startsWith("http_403");
                    boolean retry=!(e instanceof CloudApi.Failure)||((CloudApi.Failure)e).retry||pausedAuth;
                    ContentValues values=new ContentValues();values.put("early_attempts",attempts+1);
                    long wait=pausedAuth?300000L:Math.min(60000L,2000L*(1L<<Math.min(5,attempts)));
                    values.put("early_next",retry?System.currentTimeMillis()+wait:Long.MAX_VALUE);q.update(id,values);
                }
                return;
            }
        }
        try(Cursor c=q.getReadableDatabase().rawQuery("SELECT id,photo_id,single_attempts FROM jobs WHERE scope=? AND state='uploaded' AND is_test=0 AND photo_id IS NOT NULL AND single_id IS NULL AND early_token IS NULL AND single_next<=?"+source+" ORDER BY created,id LIMIT 1",new String[]{scope,Long.toString(System.currentTimeMillis())})){
            if(!c.moveToFirst())return;
            String job=c.getString(0),photo=c.getString(1);int attempts=c.getInt(2);
            try{
                guard.check();JSONObject result=api.call("/v1/device/photos/"+photo+"/single",new JSONObject());
                if(!result.getString("photo_id").equals(photo)||!result.getString("guest_path").matches("/p/[a-f0-9]{32}")||!result.getString("kind").equals("single"))throw new IllegalStateException("Invalid single QR response");
                ContentValues update=new ContentValues();update.put("single_id",result.getString("id"));update.put("single_label",result.getString("label"));update.put("single_path",result.getString("guest_path"));update.put("single_next",0);q.update(job,update);
            }catch(MediaWorkGuard.Deferred e){throw e;}catch(Exception e){
                ContentValues update=new ContentValues();update.put("single_attempts",attempts+1);
                update.put("single_next",System.currentTimeMillis()+Math.min(60000L,2000L*(1L<<Math.min(5,attempts))));q.update(job,update);
            }
        }
    }
    // Existing preissue endpoint also reconciles the completed receipt. USB requires exact
    // photo identity before confirming guest membership, especially for deduplicated bytes.
    static void verifyUsb(QueueDb q,String scope,CloudApi api,MediaWorkGuard guard)throws Exception{verifyUsb(q,scope,api,guard,null);}
    static void verifyUsb(QueueDb q,String scope,CloudApi api,MediaWorkGuard guard,java.util.function.BiConsumer<String,Long> onVerified)throws Exception{
        try(Cursor c=q.getReadableDatabase().rawQuery("SELECT id,name,size,early_token,single_id,photo_id,early_attempts,modified FROM jobs WHERE scope=? AND uri LIKE 'lensdrop-usb://capture/%' AND state='uploaded' AND early_registered=1 AND early_next<=? ORDER BY created,id LIMIT 1",new String[]{scope,Long.toString(System.currentTimeMillis())})){
            if(!c.moveToFirst())return;String id=c.getString(0),token=c.getString(3);ContentValues v=new ContentValues();boolean verified=false;long created=c.getLong(7);
            try{guard.check();JSONObject r=api.call("/v1/device/single-preissue",new JSONObject().put("client_id",id).put("filename",c.getString(1)).put("size",c.getLong(2)).put("token",token));
                if(!"single".equals(r.optString("kind"))||!c.getString(4).equals(r.optString("id"))||!InstantQr.path(token).equals(r.optString("guest_path"))||!c.getString(5).equals(r.optString("photo_id"))){v.put("early_next",Long.MAX_VALUE);v.put("early_attempts",c.getInt(6)+1);}else{v.put("early_registered",2);v.put("early_next",0);verified=true;}
            }catch(MediaWorkGuard.Deferred e){throw e;}catch(Exception e){v.put("early_attempts",c.getInt(6)+1);v.put("early_next",System.currentTimeMillis()+Math.min(60000L,2000L*(1L<<Math.min(5,c.getInt(6)))));}
            q.update(id,v);
            if(verified&&onVerified!=null)try{onVerified.accept(id,created);}catch(RuntimeException ignored){}
        }
    }
    private SingleSync(){}
}
