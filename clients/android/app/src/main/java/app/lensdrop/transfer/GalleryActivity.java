package app.lensdrop.transfer;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.LruCache;
import android.util.Size;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.File;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

/** 3-column gallery of this phone's event photos. No auto-delete or remote publishing. */
public final class GalleryActivity extends Activity {
    private Config config;
    private app.lensdrop.transfer.usb.UsbLocalGallerySection usbGallery;
    private TextView status;
    private LinearLayout grid;
    private Button more;
    private android.widget.CheckBox showHidden;
    private int visibleCount=30;
    private String lastSignature="";
    private long cloudRefreshAt=0,cloudCheckedAt=0;private String cloudScope="";private volatile String sourceFilter="All";private final java.util.Map<ImageView,JSONObject> tiles=new java.util.LinkedHashMap<>();private final java.util.Map<ImageView,Long> retryAt=new java.util.HashMap<>();private final java.util.Map<ImageView,Integer> retries=new java.util.HashMap<>();private final java.util.Set<ImageView> loading=new java.util.HashSet<>();
    private final java.util.concurrent.ConcurrentHashMap<String,JSONObject> cloudFlags=new java.util.concurrent.ConcurrentHashMap<>();
    private final Handler ui=new Handler(Looper.getMainLooper());
    private final ExecutorService db=Executors.newSingleThreadExecutor();
    private final ExecutorService thumbs=Executors.newFixedThreadPool(2);
    private final AtomicBoolean reading=new AtomicBoolean(false);
    private volatile boolean active;
    private volatile int generation;
    private final LruCache<String,Bitmap> cache=new LruCache<String,Bitmap>(12*1024*1024){
        @Override protected int sizeOf(String key,Bitmap b){return b.getByteCount();}
    };
    private final Runnable timer=new Runnable(){public void run(){if(!active)return;reload(false);ui.postDelayed(this,5000);}};

    @Override public void onCreate(Bundle saved){super.onCreate(saved);config=new Config(this);
        LinearLayout body=LuceUi.screen(this,"Event photo gallery","Three columns · new photos appear automatically · local gallery view",true);
        status=LuceUi.notice(this,body,"Loading photos from this phone's event queue...");
        LinearLayout actions=new LinearLayout(this);actions.setOrientation(LinearLayout.HORIZONTAL);body.addView(actions);
        Button refresh=compact(actions,"Refresh",()->reload(true));refresh.setContentDescription("Refresh the photo gallery now");
        more=compact(actions,"More photos",()->{visibleCount=Math.min(90,visibleCount+30);reload(true);});
        LuceUi.action(this,body,"USB Direct · local-only gallery",false,()->startActivity(new Intent(this,app.lensdrop.transfer.usb.UsbDeskActivity.class)));
        showHidden=LuceUi.check(this,body,"Show hidden tiles (local only)",false);
        showHidden.setOnCheckedChangeListener((b,checked)->reload(true));
        usbGallery=new app.lensdrop.transfer.usb.UsbLocalGallerySection(this,body);
        LuceUi.action(this,body,"Upload Queue",false,()->UsbTransferControl.open(this));
        android.widget.Spinner sources=new android.widget.Spinner(this);sources.setAdapter(new android.widget.ArrayAdapter<String>(this,android.R.layout.simple_spinner_dropdown_item,new String[]{"All","USB","Watch Folder","Other"}));body.addView(sources);sources.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener(){public void onItemSelected(android.widget.AdapterView<?> a,View v,int at,long id){sourceFilter=String.valueOf(sources.getSelectedItem());usbGallery.showSection("All".equals(sourceFilter)||"USB".equals(sourceFilter));lastSignature="";reload(true);}public void onNothingSelected(android.widget.AdapterView<?> a){}});
        LuceUi.label(this,body,"Automatic delivery / shared photo gallery",16,true);
        grid=LuceUi.column(this);body.addView(grid);
        LuceUi.label(this,body,"Star and Hide are local gallery controls. Hiding does not delete the database record, cloud photo, guest link or original file. Use Support / Recovery for audited queue retirement.",13,false);
        if(config.get("scope").isEmpty())status.setText("Join an event first. Your existing files are not changed.");
    }
    private Button compact(LinearLayout parent,String title,Runnable run){
        LinearLayout slot=LuceUi.column(this);LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-2,1);parent.addView(slot,lp);
        return LuceUi.action(this,slot,title,false,run);
    }
    private String signature(JSONArray a){StringBuilder b=new StringBuilder();for(int i=0;i<a.length();i++){JSONObject x=a.optJSONObject(i);if(x!=null)b.append(x.optString("id")).append(':').append(x.optString("state")).append(':').append(x.optString("photo_id")).append(':').append(x.optString("delivery_id")).append(':').append(x.optBoolean("starred")).append(':').append(x.optBoolean("gallery_visible")).append(':').append(x.optBoolean("projector_visible")).append(x.optBoolean("visibility_known")).append(x.optString("single_path")).append(x.optString("guest_label")).append(x.optString("group_state")).append(';');}return b.toString();}
    private void reload(boolean force){
        final String scope=config.get("scope"),filter=sourceFilter;final boolean hidden=showHidden.isChecked();final int limit=visibleCount;if(scope.isEmpty()||db.isShutdown()||!reading.compareAndSet(false,true))return;
        db.execute(()->{
            try(QueueDb q=new QueueDb(this)){
                JSONArray rows=new GalleryLedger(q).page(scope,limit,hidden,filter);
                if(!scope.equals(cloudScope)){cloudFlags.clear();cloudRefreshAt=0;cloudCheckedAt=0;cloudScope=scope;}
                if(cloudRefreshAt==0||android.os.SystemClock.elapsedRealtime()-cloudRefreshAt>15000){
                    cloudRefreshAt=android.os.SystemClock.elapsedRealtime();
                    try(CloudApi api=new CloudApi(this,config.get("base"),config.token(),config.cellular())){
                        JSONObject flags=api.call("/v1/device/photo-controls",null);
                        JSONArray remote=flags.optJSONArray("photos");if(remote!=null){cloudCheckedAt=System.currentTimeMillis();cloudFlags.clear();for(int j=0;j<remote.length();j++){JSONObject x=remote.optJSONObject(j);if(x!=null)cloudFlags.put(x.optString("photo_id"),x);}}
                    }catch(Exception ignored){cloudFlags.clear();cloudCheckedAt=0; /* Unknown is not private. */ }
                }
                for(int j=0;j<rows.length();j++){JSONObject x=rows.optJSONObject(j);if(x==null)continue;JSONObject remote=cloudFlags.get(x.optString("photo_id"));if(remote!=null&&cloudCheckedAt>0&&remote.has("gallery_visible")&&remote.has("projector_visible")&&!remote.isNull("gallery_visible")&&!remote.isNull("projector_visible")){x.put("starred",remote.optBoolean("starred"));x.put("gallery_visible",remote.optBoolean("gallery_visible"));x.put("projector_visible",remote.optBoolean("projector_visible"));x.put("visibility_known",true);x.put("visibility_checked",cloudCheckedAt);}}
                String next=signature(rows);
                runOnUiThread(()->{
                    if(!active||isFinishing()||isDestroyed()||!scope.equals(config.get("scope"))||!filter.equals(sourceFilter))return;
                    status.setText(rows.length()+" photos shown · updates every 5s · " + new java.text.SimpleDateFormat("HH:mm:ss",java.util.Locale.ROOT).format(new java.util.Date()) +
                        "\nOnly photos observed by this phone. Cloud archive/guest release are separate.");
                    more.setEnabled(rows.length()>=visibleCount&&visibleCount<90);
                    if(force||!next.equals(lastSignature)){lastSignature=next;render(rows,scope);}else retryBlanks(scope);
                });
            }catch(Exception e){runOnUiThread(()->{if(active)status.setText("Gallery unavailable. Saved queue and original photos are unchanged.");});}
            finally{reading.set(false);}
        });
    }
    private void render(JSONArray rows,String scope){
        generation++;final int gen=generation;tiles.clear();loading.clear();retries.clear();retryAt.clear();grid.removeAllViews();LinearLayout row=null;
        for(int i=0;i<rows.length();i++){
            if(i%3==0){row=new LinearLayout(this);row.setOrientation(LinearLayout.HORIZONTAL);grid.addView(row);}
            JSONObject p=rows.optJSONObject(i);if(p==null)continue;
            LinearLayout tile=LuceUi.column(this);LinearLayout.LayoutParams cell=new LinearLayout.LayoutParams(0,-2,1);cell.setMargins(LuceUi.dp(this,2),LuceUi.dp(this,3),LuceUi.dp(this,2),LuceUi.dp(this,3));row.addView(tile,cell);
            ImageView image=new ImageView(this);image.setScaleType(ImageView.ScaleType.CENTER_CROP);image.setBackground(LuceUi.shape(this,LuceUi.SOFT,LuceUi.LINE));
            tile.addView(image,new LinearLayout.LayoutParams(-1,LuceUi.dp(this,114)));
            String name=p.optString("name");TextView label=LuceUi.label(this,tile,(p.optBoolean("hidden")?"[hidden] ":"")+(p.optBoolean("starred")?"★ ":"")+name,11,false);label.setMaxLines(1);label.setEllipsize(android.text.TextUtils.TruncateAt.END);
            TextView state=LuceUi.label(this,tile,p.optString("source")+" · "+p.optString("state"),11,false);state.setMaxLines(1);
            View.OnClickListener click=v->showPhoto(p,scope);image.setOnClickListener(click);tile.setOnClickListener(click);
            image.setContentDescription("Open photo "+name);tiles.put(image,p);loadThumb(p,image,scope,gen,192);
        }
        if(rows.length()>0&&rows.length()%3!=0){int remaining=3-rows.length()%3;for(int j=0;j<remaining;j++){View blank=new View(this);row.addView(blank,new LinearLayout.LayoutParams(0,LuceUi.dp(this,1),1));}}
        if(rows.length()==0)LuceUi.notice(this,grid,"No photos in this event yet. Start watching the selected folder; existing baseline files stay excluded.");
    }
    private void retryBlanks(String scope){for(java.util.Map.Entry<ImageView,JSONObject> tile:tiles.entrySet())if(tile.getKey().getDrawable()==null&&!loading.contains(tile.getKey())&&retries.getOrDefault(tile.getKey(),0)<3&&System.currentTimeMillis()>=retryAt.getOrDefault(tile.getKey(),0L))loadThumb(tile.getValue(),tile.getKey(),scope,generation,192);}
    private void loadThumb(JSONObject p,ImageView target,String scope,int gen,int px){
        final String id=p.optString("id"),key=scope+"/"+id+"/"+p.optString("photo_id")+"/"+px;
        Bitmap cached=cache.get(key);if(cached!=null){target.setImageBitmap(cached);return;}
        target.setTag(key);if(!loading.add(target)||thumbs.isShutdown())return;
        thumbs.execute(()->{
            Bitmap bitmap=null;
            if(!active||gen!=generation||!scope.equals(config.get("scope"))){ui.post(()->loading.remove(target));return;}
            Bitmap hit=cache.get(key);if(hit!=null){ui.post(()->{loading.remove(target);if(active&&gen==generation&&key.equals(target.getTag()))target.setImageBitmap(hit);});return;}
            try{
                String uri=p.optString("uri");
                if(app.lensdrop.transfer.usb.UsbDeliverySource.isUsb(uri))bitmap=app.lensdrop.transfer.usb.UsbDeliverySource.thumbnail(this,scope,uri,px);
                else if(uri.startsWith("content://"))bitmap=DirectFolder.thumbnail(this,Uri.parse(uri),px);
            }catch(Exception ignored){}
            if(bitmap==null){try{
                String path=p.optString("spool");if(!path.isEmpty()){
                    File f=new File(path),parent=new File(getFilesDir(),"spool").getCanonicalFile();
                    if(f.isFile()&&f.getCanonicalFile().getParentFile().equals(parent)){
                        BitmapFactory.Options opts=new BitmapFactory.Options();opts.inJustDecodeBounds=true;BitmapFactory.decodeFile(path,opts);
                        opts.inJustDecodeBounds=false;opts.inSampleSize=1;while(Math.max(opts.outWidth,opts.outHeight)/opts.inSampleSize>px)opts.inSampleSize*=2;
                        bitmap=BitmapFactory.decodeFile(path,opts);
                    }
                }
            }catch(Exception ignored){}}
            if(bitmap==null&&!p.optString("photo_id").isEmpty())try(CloudApi api=new CloudApi(this,config.get("base"),config.token(),config.cellular())){
                byte[] bytes=api.thumbnail(p.optString("photo_id"));BitmapFactory.Options opts=new BitmapFactory.Options();opts.inSampleSize=px<=200?2:1;bitmap=BitmapFactory.decodeByteArray(bytes,0,bytes.length,opts);
            }catch(Exception ignored){}
            final Bitmap done=bitmap;
            if(done!=null)cache.put(key,done);ui.post(()->{loading.remove(target);if(active&&gen==generation&&scope.equals(config.get("scope"))&&key.equals(target.getTag())){if(done!=null)target.setImageBitmap(done);else{int count=retries.getOrDefault(target,0)+1;retries.put(target,count);retryAt.put(target,System.currentTimeMillis()+count*3000L);}}});
        });
    }
    private void showPhoto(JSONObject item,String scope){
        if(!scope.equals(config.get("scope")))return;
        String id=item.optString("id");
        LinearLayout box=LuceUi.column(this);box.setPadding(LuceUi.dp(this,12),LuceUi.dp(this,6),LuceUi.dp(this,12),LuceUi.dp(this,6));
        ImageView image=new ImageView(this);image.setAdjustViewBounds(true);image.setScaleType(ImageView.ScaleType.FIT_CENTER);
        box.addView(image,new LinearLayout.LayoutParams(-1,LuceUi.dp(this,270)));
        String key=scope+"/"+id+"/"+item.optString("photo_id")+"/192";Bitmap bitmap=cache.get(key);if(bitmap!=null)image.setImageBitmap(bitmap);loadThumb(item,image,scope,generation,900);
        TextView detail=LuceUi.label(this,box,item.optString("name")+"\n"+item.optString("source")+" · "+item.optString("state")+" · "+(item.optString("guest_label").isEmpty()?"Not assigned to a guest":item.optString("guest_label"))+"\nCloud Gallery: "+(item.optBoolean("visibility_known")?(item.optBoolean("gallery_visible")?"Public":"Not public / review"):"Unknown")+" · Slideshow: "+(item.optBoolean("visibility_known")?(item.optBoolean("projector_visible")?"Visible":"Hidden"):"Unknown")+(item.optBoolean("visibility_known")?"\nChecked "+new java.text.SimpleDateFormat("HH:mm:ss",java.util.Locale.ROOT).format(new java.util.Date(item.optLong("visibility_checked"))):"\nCheck Cloud Admin for current policy."),14,true);
        ScrollView dialogScroll=new ScrollView(this);dialogScroll.addView(box);
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle("Photo actions").setView(dialogScroll).setNegativeButton("Close",null).create();
        LuceUi.action(this,box,item.optBoolean("starred")?"Remove cloud star":"Star photo in cloud",false,()->{
            String photo=item.optString("photo_id");if(photo.isEmpty()){new AlertDialog.Builder(this).setMessage("Wait until cloud verification completes before syncing a star.").setPositiveButton("OK",null).show();return;}
            dialog.dismiss();cloudControl(scope,id,photo,"starred",!item.optBoolean("starred"));
        });
        if(!item.optString("photo_id").isEmpty()){
            LuceUi.action(this,box,"Hide from PUBLIC event gallery",false,()->new AlertDialog.Builder(this).setMessage("Keep this photo in the private cloud archive and guest QR, but remove it from the public event gallery?").setPositiveButton("Hide",(d,n)->{dialog.dismiss();cloudControl(scope,id,item.optString("photo_id"),"gallery_visible",false);}).setNegativeButton("Cancel",null).show());
            LuceUi.action(this,box,"Hide from public slideshow",false,()->new AlertDialog.Builder(this).setMessage("Keep this photo in the private archive and guest QR, but remove it from the public projector?").setPositiveButton("Hide",(d,n)->{dialog.dismiss();cloudControl(scope,id,item.optString("photo_id"),"projector_visible",false);}).setNegativeButton("Cancel",null).show());
        }
        boolean group=!item.optString("delivery_id").isEmpty(),single=item.optBoolean("has_single");
        if(group){LuceUi.action(this,box,"Show Group QR",true,()->{dialog.dismiss();showGuest(scope,id,false,false);});LuceUi.action(this,box,"Print Group QR ticket",false,()->{dialog.dismiss();showGuest(scope,id,false,true);});}
        if(single){LuceUi.action(this,box,"Show Single Photo QR",!group,()->{dialog.dismiss();showGuest(scope,id,true,false);});LuceUi.action(this,box,"Print Single QR ticket",false,()->{dialog.dismiss();showGuest(scope,id,true,true);});}
        if(!group&&!single)LuceUi.action(this,box,"Assign photo to guest",true,()->{dialog.dismiss();startActivity(new Intent(this,DeliveryActivity.class).putExtra("gallery_job_id",id));});
        LuceUi.action(this,box,"Print photo (staff confirmation)",false,()->{dialog.dismiss();startActivity(new Intent(this,PrintActivity.class).putExtra("gallery_job_id",id));});
        LuceUi.action(this,box,"File info",false,()->new AlertDialog.Builder(this).setTitle("Photo information").setMessage(
            "Name: "+item.optString("name")+"\nBytes: "+item.optLong("size")+"\nLocal state: "+item.optString("state")+
            "\nCloud ID: "+(item.optString("photo_id").isEmpty()?"Not yet verified":item.optString("photo_id"))+
            "\nGuest: "+(item.optString("guest_label").isEmpty()?"Unassigned":item.optString("guest_label"))+
            "\nGuest link sync: "+item.optBoolean("delivery_synced")+
            "\nPhoto job: "+id+"\nCreated: "+new java.util.Date(item.optLong("created"))+
            "\nNo source paths, credentials or guest bearer URLs are displayed.").setPositiveButton("Close",null).show());
        LuceUi.action(this,box,item.optBoolean("hidden")?"Restore hidden tile":"Hide from this gallery (NO DELETE)",false,()->new AlertDialog.Builder(this)
            .setTitle(item.optBoolean("hidden")?"Restore this tile?":"Hide locally, not delete")
            .setMessage("This changes only visibility on this phone. It does NOT remove the database record, cloud photo, guest link, original file, or any queued print. Use Support / Recovery for audited retirement.")
            .setPositiveButton(item.optBoolean("hidden")?"Restore tile":"Hide tile",(d,n)->{dialog.dismiss();db.execute(()->{try(QueueDb q=new QueueDb(this)){new GalleryLedger(q).mark(scope,id,"hidden",!item.optBoolean("hidden"));}catch(Exception ignored){}runOnUiThread(()->reload(true));});})
            .setNegativeButton("Cancel",null).show());
        dialog.show();
    }
    private void showGuest(String scope,String job,boolean single,boolean print){if(!scope.equals(config.get("scope"))||db.isShutdown())return;db.execute(()->{try(QueueDb q=new QueueDb(this);android.database.Cursor c=q.getReadableDatabase().rawQuery("SELECT j.delivery_id,g.label,g.guest_path,g.state,COALESCE(j.single_path,'/p/'||j.early_token),j.single_label,j.early_next,j.early_registered FROM jobs j LEFT JOIN guest_groups g ON g.id=j.delivery_id AND g.scope=j.scope WHERE j.scope=? AND j.id=? AND j.is_test=0 AND j.state NOT IN ('skipped','retired_local')",new String[]{scope,job})){
            if(!c.moveToFirst())throw new IllegalStateException();String group=c.getString(0),path=single?c.getString(4):c.getString(2),label=single?c.getString(5):c.getString(1);if(path==null||!single&&!"open".equals(c.getString(3))||single&&c.getLong(6)==Long.MAX_VALUE&&c.getInt(7)!=2)throw new IllegalStateException();final String title=label==null&&single?TicketProtocol.earlySingleLabel(job):label;
            runOnUiThread(()->{if(!active||!scope.equals(config.get("scope")))return;try{if(print){Intent i=new Intent(this,TicketActivity.class).putExtra("ticket_scope",scope);if(single)i.putExtra("ticket_single_job",job);else i.putExtra("ticket_delivery_id",group);startActivity(i);}else GuestQrDialog.show(this,scope,title,path,true);}catch(Exception e){status.setText("Guest QR unavailable; no assignment changed.");}});
        }catch(Exception e){runOnUiThread(()->{if(active)status.setText("Guest link needs attention. Use Retry links; no new assignment created.");});}});}
    private void cloudControl(String scope,String localId,String photo,String field,boolean value){
        db.execute(()->{
            if(!scope.equals(config.get("scope")))return;try(CloudApi api=new CloudApi(this,config.get("base"),config.token(),config.cellular())){
                JSONObject b=new JSONObject();b.put(field,value);
                JSONObject result=api.call("/v1/device/photos/"+photo+"/controls",b);
                if(!photo.equals(result.optString("photo_id")))throw new IllegalStateException("Cloud photo identity mismatch");
                if(field.equals("starred"))try(QueueDb q=new QueueDb(this)){new GalleryLedger(q).mark(scope,localId,"starred",value);}
                runOnUiThread(()->{if(!scope.equals(config.get("scope")))return;cloudRefreshAt=0;status.setText("Cloud photo control saved: "+field+" = "+value);reload(true);});
            }catch(Exception e){runOnUiThread(()->new AlertDialog.Builder(this).setTitle("Cloud update not saved").setMessage("The local photo and original are unchanged. Check internet, permission and event pairing, then retry. Code: "+(e instanceof CloudApi.Failure?((CloudApi.Failure)e).code:"request_failed")).setPositiveButton("OK",null).show());}
        });
    }
    @Override protected void onResume(){super.onResume();active=true;usbGallery.resume();ui.removeCallbacks(timer);ui.post(timer);}
    @Override protected void onPause(){active=false;usbGallery.pause();ui.removeCallbacks(timer);generation++;super.onPause();}
    @Override protected void onDestroy(){active=false;usbGallery.close();ui.removeCallbacks(timer);db.shutdown();thumbs.shutdownNow();cache.evictAll();super.onDestroy();}
}
