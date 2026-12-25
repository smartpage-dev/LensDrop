package app.lensdrop.transfer;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.*;
import android.database.Cursor;
import android.view.View;
import org.json.JSONObject;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
/** Independent Single QR display. Uploaded receipts are reconciled by UploadEngine.
 * Viewing history never changes a group receiver. */
public final class SingleDeliveryActivity extends Activity {
 private Config config;private TextView summary,notice;private WebView qr;private ImageView preview;
 private LinearLayout qrPanel,page;private Button qrToggle;private boolean qrVisible=false;private int qrSize;private String renderedQr="";
 private final Handler handler=new Handler(Looper.getMainLooper());
 private final ExecutorService worker=Executors.newSingleThreadExecutor();
 private final ArrayList<Entry> items=new ArrayList<>();private int selected=0;private boolean hold=false;private String shown="";
 private final Runnable refresh=new Runnable(){public void run(){load();handler.postDelayed(this,5000);}};
 private static final class Entry {String id,photo,label,path,name,uri;boolean registered,needsAction;Entry(String id,String photo,String label,String path,String name,String uri,boolean registered,boolean needsAction){this.id=id;this.photo=photo;this.label=label;this.path=path;this.name=name;this.uri=uri;this.registered=registered;this.needsAction=needsAction;}}
 @Override public void onCreate(Bundle b){super.onCreate(b);config=new Config(this);LinearLayout[] dock=new LinearLayout[1];page=LuceUi.dockedScreen(this,"Single Photo QR","Stable private QR on arrival; photo becomes visible after Cloud upload and release.",dock);
  if(b!=null)qrVisible=b.getBoolean("single_qr_visible",false);
  // Collapse the entire card, including its margins. Photo is the first content when hidden.
  qrPanel=LuceUi.card(this,page,"Single Photo QR", "Guest photo becomes available after upload and release.");
  qrPanel.setVisibility(View.GONE);
  int w=getResources().getDisplayMetrics().widthPixels;int dp=(int)(w/getResources().getDisplayMetrics().density);int heightDp=Math.round(getResources().getDisplayMetrics().heightPixels/getResources().getDisplayMetrics().density);qrSize=Math.min(Math.max(160,heightDp-315),Math.min(350,Math.max(160,dp-64)));
  LinearLayout thumb=LuceUi.card(this,page,"Photo preview",null);preview=new ImageView(this);preview.setAdjustViewBounds(true);preview.setScaleType(ImageView.ScaleType.FIT_CENTER);thumb.addView(preview,new LinearLayout.LayoutParams(-1,-2));preview.setOnClickListener(v->largePhoto());
  summary=LuceUi.label(this,thumb,"Waiting for verified photos",17,true);
  notice=LuceUi.notice(this,page,"Auto latest is on. Hold current photo while a guest scans.");
  LuceUi.action(this,page,"Upload Queue",false,()->UsbTransferControl.open(this));
  LinearLayout r1=LuceUi.column(this);r1.setOrientation(LinearLayout.HORIZONTAL);dock[0].addView(r1);button(r1,"Previous",()->{hold=true;selected=Math.min(selected+1,Math.max(0,items.size()-1));show();});button(r1,"Latest",()->{hold=false;selected=0;show();});button(r1,"Hold / Resume",()->{hold=!hold;if(!hold)selected=0;show();});
  LinearLayout r2=LuceUi.column(this);r2.setOrientation(LinearLayout.HORIZONTAL);dock[0].addView(r2);qrToggle=button(r2,"Show QR",this::toggleQr);qrToggle.setEnabled(false);button(r2,"Print QR",()->{if(items.isEmpty())return;Intent i=new Intent(this,TicketActivity.class);i.putExtra("ticket_single_job",items.get(Math.min(selected,items.size()-1)).id);startActivity(i);});button(r2,"Print Photo",()->{if(!items.isEmpty())startActivity(new Intent(this,PrintActivity.class).putExtra("gallery_job_id",items.get(Math.min(selected,items.size()-1)).id));});
 }
 private Button button(LinearLayout row,String title,Runnable task){LinearLayout slot=LuceUi.column(this);row.addView(slot,new LinearLayout.LayoutParams(0,-2,1));Button b=LuceUi.action(this,slot,title,false,task);b.setTextSize(12);b.setMinHeight(LuceUi.dp(this,46));return b;}
 private void load(){if(worker.isShutdown()||config.get("scope").isEmpty())return;worker.execute(()->{
  ArrayList<Entry> rows=new ArrayList<>();long pending=0;
  try(QueueDb q=new QueueDb(this);Cursor c=q.getReadableDatabase().rawQuery("SELECT id,photo_id,COALESCE(single_label,'Preparing QR'),COALESCE(single_path,'/p/'||early_token),name,uri,early_registered,early_next FROM jobs WHERE scope=? AND is_test=0 AND uri NOT LIKE 'lensdrop-usb://capture/%' AND (single_id IS NOT NULL OR early_token IS NOT NULL) AND state NOT IN ('skipped','retired_local') ORDER BY created DESC,id DESC LIMIT 100",new String[]{config.get("scope")})){
   while(c.moveToNext())rows.add(new Entry(c.getString(0),c.getString(1),"Preparing QR".equals(c.getString(2))?TicketProtocol.earlySingleLabel(c.getString(0)):c.getString(2),c.getString(3),c.getString(4),c.getString(5),c.getInt(6)>=1,c.getInt(6)==0&&c.getLong(7)==Long.MAX_VALUE));
   try(Cursor p=q.getReadableDatabase().rawQuery("SELECT count(*) FROM jobs WHERE scope=? AND is_test=0 AND uri NOT LIKE 'lensdrop-usb://capture/%' AND early_token IS NOT NULL AND early_registered=0",new String[]{config.get("scope")})){if(p.moveToFirst())pending=p.getLong(0);}
  }catch(Exception e){return;}
  long wait=pending;runOnUiThread(()->{if(isFinishing()||isDestroyed())return;String previous=selected<items.size()?items.get(selected).id:null;items.clear();items.addAll(rows);if(hold&&previous!=null){for(int i=0;i<items.size();i++)if(items.get(i).id.equals(previous)){selected=i;break;}}else selected=0;notice.setText((hold?"HOLD current QR":"Auto latest ON")+" · "+wait+" pending Cloud registration(s)");show();});
 });}
 private String url(){return items.isEmpty()?"":config.get("base")+items.get(Math.min(selected,items.size()-1)).path;}
 private String html(String link){try(java.io.InputStream in=getAssets().open("qr.js")){java.io.ByteArrayOutputStream out=new java.io.ByteArrayOutputStream();byte[] block=new byte[8192];int n;while((n=in.read(block))!=-1)out.write(block,0,n);byte[] js=out.toByteArray();return "<!doctype html><meta name='viewport' content='width=device-width,initial-scale=1'><style>body{margin:0;display:grid;place-items:center;min-height:100vh;background:white}svg{width:min(90vw,90vh);height:auto}</style><div id='q'></div><script>"+new String(js,StandardCharsets.UTF_8)+"</script><script>document.getElementById('q').innerHTML=LensDropQR.toSvg("+JSONObject.quote(link)+");</script>";}catch(Exception e){return "<p>QR unavailable. Check installation.</p>";}}
 private void show(){
  if(items.isEmpty()){shown="";preview.setImageDrawable(null);summary.setText("No Single QR yet. New eligible photos will generate a local QR without waiting for upload.");updateQrVisibility();return;}
  selected=Math.min(selected,items.size()-1);Entry e=items.get(selected);summary.setText(e.label+" · "+e.name+" · "+(e.registered?"Cloud registered":e.needsAction?"QR registration blocked - use Retry blocked uploads / links":"Local QR / Preparing")+" · "+(selected+1)+" / "+items.size());String link=url();
  if(!link.equals(shown)){shown=link;preview.setImageDrawable(null);loadPhoto(e);}updateQrVisibility();
 }
 private void toggleQr(){if(items.isEmpty()&&!qrVisible)return;qrVisible=!qrVisible;updateQrVisibility();if(page.getParent() instanceof ScrollView){ScrollView sc=(ScrollView)page.getParent();sc.post(()->sc.scrollTo(0,0));}}
 private void updateQrVisibility(){
  qrToggle.setText(qrVisible?"Hide QR":"Show QR");qrToggle.setEnabled(qrVisible||!items.isEmpty());
  if(!qrVisible||items.isEmpty()){qrPanel.setVisibility(View.GONE);destroyQr();return;}
  qrPanel.setVisibility(View.VISIBLE);
  if(qr==null){qr=new WebView(this);qr.getSettings().setJavaScriptEnabled(true);qr.getSettings().setBlockNetworkLoads(true);qr.getSettings().setAllowFileAccess(false);qr.getSettings().setAllowContentAccess(false);qr.setWebViewClient(new WebViewClient(){@Override public boolean shouldOverrideUrlLoading(WebView w,String url){return true;}});qrPanel.addView(qr,new LinearLayout.LayoutParams(-1,LuceUi.dp(this,qrSize)));}
  String link=url();if(!link.equals(renderedQr)){renderedQr=link;qr.loadDataWithBaseURL("https://lensdrop.invalid/",html(link),"text/html","UTF-8",null);}
 }
 private void destroyQr(){if(qr!=null){qrPanel.removeView(qr);qr.stopLoading();qr.destroy();qr=null;}renderedQr="";}
 private void loadPhoto(Entry e){worker.execute(()->{
  try{
   Bitmap b=null;
   try{if(app.lensdrop.transfer.usb.UsbDeliverySource.isUsb(e.uri))b=app.lensdrop.transfer.usb.UsbDeliverySource.thumbnail(this,config.get("scope"),e.uri,480);else if(e.uri!=null&&e.uri.startsWith("content://"))b=DirectFolder.thumbnail(this,android.net.Uri.parse(e.uri),480);}catch(Exception ignored){}
   if(b==null&&e.photo!=null&&!e.photo.isEmpty()){
    try(CloudApi api=new CloudApi(this,config.get("base"),config.token(),config.cellular())){byte[] bytes=api.thumbnail(e.photo);BitmapFactory.Options o=new BitmapFactory.Options();o.inSampleSize=2;b=BitmapFactory.decodeByteArray(bytes,0,bytes.length,o);}
   }
   final Bitmap result=b;runOnUiThread(()->{if(!isFinishing()&&!isDestroyed()&&shown.equals(config.get("base")+e.path))preview.setImageBitmap(result);else if(result!=null)result.recycle();});
  }catch(Exception ignored){}
 });}
 private void largePhoto(){if(preview.getDrawable()==null)return;ImageView i=new ImageView(this);i.setImageDrawable(preview.getDrawable());i.setAdjustViewBounds(true);new AlertDialog.Builder(this).setView(i).setPositiveButton("Close",null).show();}
 @Override protected void onSaveInstanceState(Bundle b){b.putBoolean("single_qr_visible",qrVisible);super.onSaveInstanceState(b);}
 @Override protected void onResume(){super.onResume();handler.post(refresh);}
 @Override protected void onPause(){handler.removeCallbacks(refresh);super.onPause();}
 @Override protected void onDestroy(){handler.removeCallbacks(refresh);worker.shutdown();destroyQr();super.onDestroy();}
}
