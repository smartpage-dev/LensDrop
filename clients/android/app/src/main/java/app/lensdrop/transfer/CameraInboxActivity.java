package app.lensdrop.transfer;

import android.app.Activity;
import android.app.AlertDialog;
import android.os.Bundle;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.view.View;
import android.widget.*;
import org.json.JSONObject;
import org.json.JSONArray;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Read-only review list plus explicit QR/group binding. Does not change the receiving group. */
public final class CameraInboxActivity extends Activity {
    private Config config;private LinearLayout list;private TextView notice;
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    @Override public void onCreate(Bundle b){super.onCreate(b);config=new Config(this);
        LinearLayout page=LuceUi.screen(this,"Camera FTPS Inbox","Your linked camera uploads arrive privately. Assign each shot intentionally; no auto guest release.",false);
        LinearLayout panel=LuceUi.card(this,page,"Photographer event inbox","FTPS gateway uses an upload-only token linked to this phone identity; camera login never uses your Android credential.");
        notice=LuceUi.notice(this,panel,"Cloud connection required.");
        LuceUi.action(this,panel,"Refresh camera uploads",true,this::load);
        list=LuceUi.column(this);panel.addView(list);
        load();
    }
    private void load(){if(config.get("scope").isEmpty()){notice.setText("Pair Android with the photographer event first.");return;}
        worker.execute(()->{try(CloudApi api=new CloudApi(this,config.get("base"),config.token(),config.cellular())){
            JSONObject data=api.call("/v1/device/camera-inbox",null);JSONArray rows=data.getJSONArray("photos");
            runOnUiThread(()->{if(isFinishing()||isDestroyed())return;list.removeAllViews();notice.setText(data.optInt("count")+" camera photo(s) received. Private unless explicitly assigned and released.");
                for(int n=0;n<rows.length();n++){JSONObject entry=rows.optJSONObject(n);if(entry!=null)card(entry);}
            });
        }catch(Exception e){runOnUiThread(()->{if(!isFinishing()&&!isDestroyed())notice.setText("Could not fetch camera inbox. Check Cloud and staff pairing; no queue was changed.");});}});
    }
    private void card(JSONObject entry){String id=entry.optString("photo_id"),name=entry.optString("filename"),state=entry.optString("status");
        LinearLayout c=LuceUi.card(this,list,name,state+" · "+(entry.optBoolean("acknowledged")?"Reviewed":"New camera upload"));
        ImageView img=new ImageView(this);img.setScaleType(ImageView.ScaleType.FIT_CENTER);img.setAdjustViewBounds(true);c.addView(img,new LinearLayout.LayoutParams(-1,LuceUi.dp(this,145)));
        worker.execute(()->{try(CloudApi api=new CloudApi(this,config.get("base"),config.token(),config.cellular())){
            byte[] bytes=api.thumbnail(id);BitmapFactory.Options opts=new BitmapFactory.Options();opts.inSampleSize=2;
            Bitmap bitmap=BitmapFactory.decodeByteArray(bytes,0,bytes.length,opts);
            runOnUiThread(()->{if(!isFinishing()&&!isDestroyed())img.setImageBitmap(bitmap);else if(bitmap!=null)bitmap.recycle();});
        }catch(Exception ignored){}});
        LuceUi.action(this,c,"Create private Single Photo QR",true,()->act(id,"single",null));
        LuceUi.action(this,c,"Assign to an existing Group QR",false,()->groups(id));
        LuceUi.action(this,c,"Mark inbox item reviewed (no publish)",false,()->act(id,"ack",null));
    }
    private void groups(String photo){worker.execute(()->{try(CloudApi api=new CloudApi(this,config.get("base"),config.token(),config.cellular())){
        JSONObject data=api.call("/v1/device/collections?kind=group",null);JSONArray rows=data.getJSONArray("collections");
        String[] labels=new String[rows.length()],ids=new String[rows.length()];
        for(int n=0;n<rows.length();n++){JSONObject row=rows.getJSONObject(n);labels[n]=row.optString("label")+" · "+row.optInt("photos")+" photo(s)";ids[n]=row.getString("id");}
        runOnUiThread(()->{if(isFinishing()||isDestroyed())return;if(labels.length==0){notice.setText("Create the intended Group QR in Group Photo QR first, then return.");return;}
            new AlertDialog.Builder(this).setTitle("Select the intended group (explicit assignment)").setItems(labels,(d,n)->
                new AlertDialog.Builder(this).setTitle("Confirm private photo assignment")
                    .setMessage("Add this camera photo to "+labels[n]+"? Guest publication remains controlled separately.")
                    .setPositiveButton("Assign",(confirm,k)->act(photo,"group",ids[n])).setNegativeButton("Cancel",null).show()).show();
        });
    }catch(Exception e){runOnUiThread(()->notice.setText("Could not load groups. Identity and photo queue unchanged."));}});}
    private void act(String photo,String action,String group){worker.execute(()->{try(CloudApi api=new CloudApi(this,config.get("base"),config.token(),config.cellular())){
        JSONObject result;
        if("single".equals(action))result=api.call("/v1/device/photos/"+photo+"/single",new JSONObject());
        else if("group".equals(action))result=api.call("/v1/device/photos/"+photo+"/delivery",new JSONObject().put("delivery_id",group));
        else result=api.call("/v1/device/camera-inbox/"+photo+"/ack",new JSONObject());
        String status="single".equals(action)?"Single Photo QR prepared: "+config.get("base")+result.optString("guest_path"):
                "group".equals(action)?"Photo explicitly assigned to selected group; QR identity unchanged.":"Marked reviewed. No guest visibility changed.";
        runOnUiThread(()->{notice.setText(status);if("single".equals(action))new AlertDialog.Builder(this).setTitle("Private Single QR Link")
            .setMessage(status+"\n\nQR remains private until content is released by the existing delivery policy.").setPositiveButton("Close",null).show();});
    }catch(Exception e){runOnUiThread(()->notice.setText("Action was not verified. Refresh before retry; no new QR should be assumed."));}});}
    @Override protected void onDestroy(){worker.shutdown();super.onDestroy();}
}
