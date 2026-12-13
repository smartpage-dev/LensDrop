package app.lensdrop.transfer.usb;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.ImageDecoder;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.widget.*;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;

/** Read-only local source section within the existing Photographer gallery. No legacy photo actions are exposed. */
public final class UsbLocalGallerySection {
    private final Activity activity;private final LinearLayout panel,grid;private final TextView status;private final Button more;
    private final Handler ui=new Handler(Looper.getMainLooper());private final ExecutorService io=Executors.newSingleThreadExecutor();private final AtomicBoolean reading=new AtomicBoolean();
    private volatile boolean active,expanded,dead;private int limit=12;private String signature="";private int generation;
    private final Runnable timer=new Runnable(){public void run(){if(!active||dead)return;if(expanded)load();ui.postDelayed(this,5000);}};
    public UsbLocalGallerySection(Activity a,LinearLayout parent){activity=a;panel=column();parent.addView(panel);CheckBox toggle=new CheckBox(a);toggle.setText("Show manual USB captures / 本機 USB 相片");panel.addView(toggle);status=new TextView(a);status.setText("Manual USB captures and cloud receipt status. Open USB Direct for manual uploads, or USB Single / Group QR for automatic capture and delivery.");panel.addView(status);Button desk=new Button(a);desk.setText("Open USB Direct / USB upload queue");desk.setOnClickListener(v->a.startActivity(new android.content.Intent(a,UsbDeskActivity.class)));panel.addView(desk);Button delivery=new Button(a);delivery.setText("Group gallery / guest QR");delivery.setOnClickListener(v->a.startActivity(new android.content.Intent(a,UsbDeskActivity.class).putExtra("delivery_mode","group")));panel.addView(delivery);Button single=new Button(a);single.setText("Single Photo QR");single.setOnClickListener(v->a.startActivity(new android.content.Intent(a,UsbDeskActivity.class).putExtra("delivery_mode","single")));panel.addView(single);grid=column();grid.setVisibility(View.GONE);panel.addView(grid);more=new Button(a);more.setText("More USB captures");more.setVisibility(View.GONE);panel.addView(more);more.setOnClickListener(v->{limit=Math.min(90,limit+12);signature="";load();});toggle.setOnCheckedChangeListener((v,on)->{expanded=on;generation++;grid.removeAllViews();grid.setVisibility(on?View.VISIBLE:View.GONE);more.setVisibility(on?View.VISIBLE:View.GONE);signature="";if(on)load();});}
    private LinearLayout column(){LinearLayout l=new LinearLayout(activity);l.setOrientation(LinearLayout.VERTICAL);return l;}
    private int dp(int n){return Math.round(n*activity.getResources().getDisplayMetrics().density);}
    private String scope(){return activity.getSharedPreferences("transfer",Context.MODE_PRIVATE).getString("scope","");}
    public void showSection(boolean visible){panel.setVisibility(visible?View.VISIBLE:View.GONE);}
    public void resume(){active=true;ui.removeCallbacks(timer);ui.post(timer);}
    public void pause(){active=false;generation++;signature="";ui.removeCallbacks(timer);}
    public void close(){pause();dead=true;io.shutdownNow();}
    private boolean current(String scope,int gen){return active&&expanded&&!dead&&generation==gen&&scope.equals(scope());}
    private void load(){String scope=scope();if(scope.isEmpty()||!active||!expanded||dead||!reading.compareAndSet(false,true))return;int gen=generation,n=limit;io.execute(()->{try{File global=new File(activity.getFilesDir(),"lensdrop-usb-beta-v1");if(!new File(global,BetaCaptureStore.key(scope)).isDirectory()){ui.post(()->{if(current(scope,gen)){grid.removeAllViews();status.setText("No local USB captures in this event.");more.setEnabled(false);}});return;}
        BetaCaptureStore s=new BetaCaptureStore(global,scope,d->{},false);List<BetaCaptureStore.Capture> captures=s.list();captures.removeIf(c->!c.autoDelivery.isEmpty());Collections.reverse(captures);int total=captures.size();List<BetaCaptureStore.Capture> rows=new ArrayList<>(captures.subList(0,Math.min(n,total)));ArrayList<String> states=new ArrayList<>();StringBuilder key=new StringBuilder(scope);for(BetaCaptureStore.Capture c:rows){String state=s.state(c)+"\n"+(c.autoDelivery.isEmpty()?new BetaUploadStore(s).label(c):"Automatic QR queue");states.add(state);key.append(c.id).append(state);}String next=key.toString();ui.post(()->{if(!current(scope,gen))return;status.setText(total+" USB capture(s) · local masters retained");more.setEnabled(total>n&&n<90);if(next.equals(signature))return;signature=next;render(s,rows,states,scope,gen);});
    }catch(Exception e){ui.post(()->{if(current(scope,gen))status.setText("Local USB registry needs inspection; originals unchanged.");});}finally{reading.set(false);}});}
    private final Map<String,TextView> stableLabels481=new LinkedHashMap<>();private String stableScope481="";private int stableGeneration481=-1;
    private void render(BetaCaptureStore s,List<BetaCaptureStore.Capture> rows,List<String> states,String scope,int gen){
        List<String> keys=new ArrayList<>();for(BetaCaptureStore.Capture c:rows)keys.add(c.id+":"+c.hash);
        if(!rows.isEmpty()&&scope.equals(stableScope481)&&gen==stableGeneration481&&keys.equals(new ArrayList<>(stableLabels481.keySet()))&&grid.getChildCount()>0){for(int i=0;i<keys.size();i++)stableLabels481.get(keys.get(i)).setText(rows.get(i).name+"\n"+states.get(i));return;}
        grid.removeAllViews();stableLabels481.clear();stableScope481=scope;stableGeneration481=gen;LinearLayout row=null;for(int i=0;i<rows.size();i++){if(i%3==0){row=new LinearLayout(activity);grid.addView(row);}BetaCaptureStore.Capture c=rows.get(i);LinearLayout tile=column();row.addView(tile,new LinearLayout.LayoutParams(0,-2,1));ImageView im=new ImageView(activity);im.setScaleType(ImageView.ScaleType.CENTER_CROP);tile.addView(im,new LinearLayout.LayoutParams(-1,dp(92)));TextView label=new TextView(activity);label.setText(c.name+"\n"+states.get(i));label.setTextSize(11);label.setMaxLines(3);tile.addView(label);stableLabels481.put(c.id+":"+c.hash,label);tile.setOnClickListener(v->preview(s,c,scope,gen));im.setOnClickListener(v->preview(s,c,scope,gen));io.execute(()->{try{if(!active||dead||!expanded)return;Bitmap b=decode(s.original(c),160);ui.post(()->{if(current(scope,gen)&&im.isAttachedToWindow())im.setImageBitmap(b);else b.recycle();});}catch(Exception ignored){}});}if(row!=null)for(int i=rows.size()%3;i>0&&i<3;i++)row.addView(new View(activity),new LinearLayout.LayoutParams(0,1,1));}
    private void preview(BetaCaptureStore s,BetaCaptureStore.Capture c,String scope,int gen){ImageView im=new ImageView(activity);im.setAdjustViewBounds(true);AlertDialog d=new AlertDialog.Builder(activity).setTitle(c.name+" · local capture").setMessage("Original master · "+c.source+"\nCapture: "+c.id+"\nSHA-256: "+c.hash+"\nUse the guest delivery pages for verified cloud QR or photo print.").setView(im).setPositiveButton("Close",null).create();d.show();io.execute(()->{try{File f=s.original(c);if(!CopyVerifier.rawHash(f,c.bytes).equals(c.hash))throw new IOException("Master hash mismatch");Bitmap b=decode(f,1000);ui.post(()->{if(current(scope,gen)&&d.isShowing())im.setImageBitmap(b);else b.recycle();});}catch(Exception e){ui.post(()->{if(current(scope,gen)&&d.isShowing())d.setMessage("Master missing or failed verification. No fallback.");});}});}
    static Bitmap decode(File f,int edge)throws IOException{return ImageDecoder.decodeBitmap(ImageDecoder.createSource(f),(decoder,info,src)->{int w=info.getSize().getWidth(),h=info.getSize().getHeight();if(w<1||h<1||(long)w*h>100000000)throw new IllegalArgumentException("Image geometry outside cap");float factor=Math.min(1f,(float)edge/Math.max(w,h));decoder.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);decoder.setTargetSize(Math.max(1,Math.round(w*factor)),Math.max(1,Math.round(h*factor)));decoder.setOnPartialImageListener(e->false);});}
}
