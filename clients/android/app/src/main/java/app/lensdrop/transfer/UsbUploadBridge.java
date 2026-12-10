package app.lensdrop.transfer;

import android.content.Context;
import org.json.JSONObject;
import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;

/** Reuse the authenticated chunk contract and shared network lane, but never admit USB into the
 * legacy photo/QR/print queue. Camera ingress forces review/no slideshow on new server photos. */
public final class UsbUploadBridge {
    private UsbUploadBridge(){}
    public interface Guard {void check()throws IOException;}
    /** Local scheduling yield, not a network failure. Resume the immutable dispatch on the next quiet window. */
    public static final class Deferred extends IOException {public Deferred(){super("Local media work deferred");}}
    public static final class Result {
        public final String photo,error;public final boolean retry,deferred;public final long delay;
        Result(String photo,String error,boolean retry,long delay){this.photo=photo;this.error=error;this.retry=retry;this.delay=delay;this.deferred="local_work_deferred".equals(error);}
    }
    private static void require(boolean ok,String error)throws CloudApi.Failure{if(!ok)throw new CloudApi.Failure(error,false,0);}
    private static void response(JSONObject r,long size,String sha)throws Exception{
        require(r.optBoolean("archive_private")&&!r.optBoolean("is_test")&&r.isNull("delivery_id")&&r.getLong("size")==size&&sha.equals(r.getString("sha256"))&&r.getInt("chunk_size")==UploadEngine.CHUNK,"usb_upload_identity_mismatch");
        require(r.getString("upload_id").matches("[0-9a-f-]{36}"),"usb_invalid_upload_id");
        long offset=r.getLong("offset");require(offset>=0&&offset<=size&&(offset==size||offset%UploadEngine.CHUNK==0),"usb_invalid_offset");
        require(r.getString("state").equals("receiving")||r.getString("state").equals("complete"),"usb_invalid_state");
    }
    public static Result send(Context context,String scope,String id,File file,String sha,long size,Guard guard){
        if(!TransferLane.enter())return new Result(null,"network_lane_busy",true,2000);
        try{
            Config c=new Config(context);String base=c.get("base"),secret=c.get("secret"),iv=c.get("iv");
            Guard bound=()->{guard.check();if(!scope.equals(c.get("scope"))||!base.equals(c.get("base"))||!secret.equals(c.get("secret"))||!iv.equals(c.get("iv")))throw new IOException("Scope or credentials changed");};
            bound.check();try(CloudApi api=new CloudApi(context,base,c.token(),c.cellular())){
                JSONObject identity=api.call("/v1/device",null);bound.check();
                require(scope.equals(base+"|"+identity.getJSONObject("event").getString("id")+"|"+identity.getString("device_id")),"usb_event_identity_mismatch");
                JSONObject caps=identity.getJSONObject("capabilities");require(caps.optBoolean("camera_inbox_v1")&&caps.optBoolean("archive_delivery_v1"),"usb_camera_ingress_required");
                require(size<=identity.getLong("max_file_size")&&identity.getInt("chunk_size")==UploadEngine.CHUNK,"usb_server_limits");
                JSONObject body=new JSONObject().put("client_id",id).put("filename","USB-"+id+".jpg").put("size",size).put("sha256",sha).put("archive_private",true).put("ingest_source","camera_gateway");
                bound.check();JSONObject r=api.call("/v1/uploads",body);response(r,size,sha);String uid=r.getString("upload_id");
                try(RandomAccessFile in=new RandomAccessFile(file,"r")){
                    while(!r.getString("state").equals("complete")&&r.getLong("offset")<size){
                        bound.check();ThermalControl.pace(300);bound.check();long offset=r.getLong("offset");require(in.length()==size,"usb_source_size_changed");byte[] bytes=new byte[(int)Math.min(UploadEngine.CHUNK,size-offset)];in.seek(offset);in.readFully(bytes);bound.check();r=api.chunk("/v1/uploads/"+uid+"/chunks?offset="+offset,bytes);response(r,size,sha);require(uid.equals(r.getString("upload_id"))&&r.getLong("offset")>=offset+bytes.length,"usb_no_progress");
                    }
                }
                bound.check();if(!r.getString("state").equals("complete"))r=api.call("/v1/uploads/"+uid+"/complete",new JSONObject());response(r,size,sha);
                JSONObject receipt=r.getJSONObject("receipt");String photo=receipt.getString("photo_id");require(uid.equals(r.getString("upload_id"))&&r.getString("state").equals("complete")&&r.getLong("offset")==size&&sha.equals(receipt.getString("sha256"))&&receipt.getLong("bytes")==size&&!receipt.optBoolean("is_test")&&photo.matches("[0-9a-f-]{36}"),"usb_receipt_mismatch");
                return new Result(photo,null,false,0);
            }
        }catch(Deferred e){return new Result(null,"local_work_deferred",true,0);}
        catch(CloudApi.Failure e){return new Result(null,e.code,e.retry,Math.max(5000,Math.min(600000,e.retryAfter)));}
        catch(IOException e){return new Result(null,"paused_or_network_io",true,10000);}
        catch(Exception e){return new Result(null,"network_or_protocol_error",true,30000);}
        finally{TransferLane.leave();}
    }
}
