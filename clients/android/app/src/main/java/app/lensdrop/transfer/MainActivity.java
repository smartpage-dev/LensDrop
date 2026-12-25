package app.lensdrop.transfer;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.widget.*;
import org.json.JSONObject;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.TreeSet;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

/** Three lightweight native workspaces around the existing H5.5 queues and source logic. */
public final class MainActivity extends Activity {
    private Config config;private EditText base,token,folder;private CheckBox mobile,archive;private Spinner transferMethod;
    private String exportMode="diagnostics",loadedScope="";private int selectedPane;
    private TextView status,headline,counts,nextHint,joinSummary,currentFolderStatus,thermalSummary,sourceHealth;private Button primary;
    private LinearLayout[] panes;private Button[] tabs;private volatile boolean visible;private long startGeneration;private String directPickScope="",directPickFolder="";
    private final AtomicBoolean refreshBusy=new AtomicBoolean(false),baselineBusy=new AtomicBoolean(false),saveBusy=new AtomicBoolean(false);
    private final Handler handler=new Handler(Looper.getMainLooper());
    private final ExecutorService io=Executors.newSingleThreadExecutor();
    private final Runnable refresh=new Runnable(){public void run(){
        if(!visible||io.isShutdown())return;
        if(refreshBusy.compareAndSet(false,true))io.execute(()->{
            String scope=config.get("scope");
            try(QueueDb q=new QueueDb(MainActivity.this)){
                JSONObject snapshot=q.snapshot(scope),p=snapshot.getJSONObject("production"),tests=snapshot.getJSONObject("preflight");
                String brief="Received  "+p.optLong("received")+"     Verified  "+p.optLong("uploaded")+"\nWaiting  "+p.optLong("queued")+"     Need attention  "+p.optLong("blocked");
                StringBuilder detail=new StringBuilder("Event: "+config.get("event")+"\n"+config.get("status"));
                detail.append("\nUnassigned selections: ").append(p.optLong("candidates")+p.optLong("unassigned_archives"));
                detail.append("\nGuest links waiting: ").append(p.optLong("pending_assignments"));
                detail.append("\nExplicit skips: ").append(p.optLong("skipped")).append(" / Retired locally: ").append(p.optLong("retired"));
                String cached=config.get("cloud_snapshot");
                if(!cached.isEmpty()){JSONObject c=new JSONObject(cached);long age=Math.max(0,(System.currentTimeMillis()-c.optLong("fetched_at"))/1000);detail.append("\nPublic gallery: ").append(c.optLong("live")).append(" / Personal QR available: ").append(c.optLong("personal_available")).append("\nCloud snapshot: ").append(age).append("s old").append(age>90?" (STALE)":"");}
                else detail.append("\nGuest visibility: not checked with cloud yet");
                detail.append("\nIsolated test receipts: ").append(tests.optLong("uploaded")).append("\nThese are accessible received-file counts, not a camera-card audit.");
                final String full=detail.toString();
                final String thermalDetail=ThermalControl.describe(MainActivity.this,config.prefs);
                WatchLedger watch=new WatchLedger(q);long last=watch.lastScan(scope);final String access="Watch access: "+(DirectFolder.direct(watch.version(scope))?"Direct folder (SAF)":"Android MediaStore")+" · "+(watch.ready(scope)?"baseline ready":"baseline not ready")+" · last scan "+(last>0?Math.max(0,(System.currentTimeMillis()-last)/1000)+"s ago":"not yet");
                runOnUiThread(()->{if(!visible||isDestroyed()||!scope.equals(config.get("scope")))return;counts.setText(brief);status.setText(full);if(thermalSummary!=null)thermalSummary.setText(thermalDetail);if(sourceHealth!=null)sourceHealth.setText(access);updateReadiness();});
            }catch(Exception e){runOnUiThread(()->{if(visible&&!isDestroyed())nextHint.setText("Status unavailable. Saved work is retained; check Support.");});}
            finally{refreshBusy.set(false);}
        });
        handler.postDelayed(this,5000);
    }};
    @Override public void onCreate(Bundle saved){super.onCreate(saved);config=new Config(this);loadedScope=config.get("scope");if(saved!=null){directPickScope=saved.getString("direct_scope","");directPickFolder=saved.getString("direct_folder","");}
        LinearLayout body=LuceUi.screen(this,"LensDrop","Photographer workspace  |  "+LuceUi.version(this)+"\nEngineering pilot - keep original photos",false);
        LinearLayout bar=new LinearLayout(this);body.addView(bar);tabs=new Button[3];panes=new LinearLayout[3];
        String[] names={"Event","Setup","Support"};
        for(int n=0;n<3;n++){final int at=n;LinearLayout slot=LuceUi.column(this);LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-2,1);if(n>0)lp.leftMargin=LuceUi.dp(this,7);bar.addView(slot,lp);tabs[n]=LuceUi.action(this,slot,names[n],false,()->showPane(at));}
        for(int n=0;n<3;n++){panes[n]=LuceUi.column(this);body.addView(panes[n]);}
        LinearLayout event=LuceUi.card(this,panes[0],"Your event",null);
        headline=LuceUi.label(this,event,"Not connected yet",22,true);nextHint=LuceUi.notice(this,event,"Join an event, then choose a photo folder.");
        primary=LuceUi.action(this,event,"Join your event",true,this::primaryAction);
        LuceUi.action(this,event,"Stop ALL background transfers",false,this::confirmStopAll);
        LuceUi.action(this,event,"Stop transfers and close LensDrop",false,()->confirmStopAll(true));
        LinearLayout usbDesk=LuceUi.card(this,panes[0],"USB Direct / USB 直連","LUMIX S9 / S5IIX / S1IIE / S1II (experimental) · choose Single or Group to shoot and deliver on one screen. No Watch Folder required.");
        LuceUi.action(this,usbDesk,"USB Direct · Photos & uploads (advanced)",false,()->open(app.lensdrop.transfer.usb.UsbDeskActivity.class));
        LuceUi.action(this,usbDesk,"USB Group QR · 3-column gallery",false,()->startActivity(new Intent(this,app.lensdrop.transfer.usb.UsbDeskActivity.class).putExtra("delivery_mode","group")));
        LuceUi.action(this,usbDesk,"USB Single Photo QR",false,()->startActivity(new Intent(this,app.lensdrop.transfer.usb.UsbDeskActivity.class).putExtra("delivery_mode","single")));
        LuceUi.label(this,usbDesk,"Start USB Direct on the selected QR page. Photos upload and receive QR links automatically. Camera stays connected for QR tickets. Settings includes USB thermal.",13,false);
        LinearLayout progress=LuceUi.card(this,panes[0],"Photo transfer", "Cloud storage, guest delivery and printing have separate statuses.");
        LuceUi.action(this,progress,"Open Upload Queue / 上載佇列",true,()->UsbTransferControl.open(this));
        counts=LuceUi.label(this,progress,"Received  0     Verified  0\nWaiting  0     Need attention  0",19,true);
        LinearLayout gallery=LuceUi.card(this,panes[0],"Photo gallery","Three-column, live local gallery. Tap a photo for details, star, guest QR and staff print actions.");
        LuceUi.action(this,gallery,"Open photo gallery",true,()->open(GalleryActivity.class));
        LuceUi.action(this,gallery,"Camera FTPS photographer inbox",false,()->open(CameraInboxActivity.class));
        LinearLayout guest=LuceUi.card(this,panes[0],"Watch Folder / existing guest delivery","Choose the intended guest before confirming a photo. A displayed history QR does not change the receiver. For USB use the USB Direct card above.");
        LuceUi.action(this,guest,"Single Photo QR",true,()->open(SingleDeliveryActivity.class));
        LuceUi.action(this,guest,"Group Photo QR",true,()->{Intent i=new Intent(this,DeliveryActivity.class);i.putExtra("group_only",true);startActivity(i);});
        LuceUi.action(this,guest,"Print a photo",false,()->open(PrintActivity.class));
        LuceUi.action(this,guest,"Print a QR ticket",false,()->open(TicketActivity.class));
        LinearLayout join=LuceUi.card(this,panes[1],"1  Join event","Use a fresh staff QR. Manual credentials are under Advanced, not required after QR pairing.");
        joinSummary=LuceUi.label(this,join,"",15,true);LuceUi.action(this,join,"Join / manage staff pairing",true,()->open(StaffSetupActivity.class));
        LinearLayout source=LuceUi.card(this,panes[1],"2  Photo source","Save one camera test JPEG into shared phone storage before choosing its folder.");
        LuceUi.label(this,source,"Transfer method (saved on Save photo source)",15,true);
        transferMethod=new Spinner(this);transferMethod.setAdapter(new ArrayAdapter<String>(this,android.R.layout.simple_spinner_dropdown_item,
            new String[]{"Phone watch folder (default)","Camera FTPS gateway only","Both phone folder + Camera FTPS"}));
        transferMethod.setSelection(TransferMethod.index(config.get("transfer_method")));source.addView(transferMethod);
        LuceUi.label(this,source,"Camera FTPS runs on the separate Windows gateway, not the Android phone. Camera photos appear in your Event Inbox. Changing methods preserves saved queues, QR and printer settings.",14,false);

        currentFolderStatus=LuceUi.label(this,source,"Current watch: "+(config.get("folder").isEmpty()?"Not selected":config.get("folder")),14,true);
        folder=LuceUi.field(this,source,"Choose a shared photo folder",config.get("folder"),false);folder.setFocusable(false);folder.setOnClickListener(v->findFolders());
        LuceUi.action(this,source,"Choose photo folder",true,this::findFolders);
        LuceUi.action(this,source,"Grant direct folder access (LUMIX Lab / Pixelcake)",false,this::chooseDirectFolder);
        sourceHealth=LuceUi.label(this,source,"Watch access: not checked",14,true);
        LuceUi.label(this,source,"If the normal watcher misses vendor-app JPEGs, save the exact shared folder first, stop ALL transfers, then grant direct read access to that same folder. Existing files are excluded from a fresh baseline. No recursive scanning or app-private access.",13,false);
        mobile=LuceUi.check(this,source,"Use cellular fallback if Wi-Fi has no internet (optional)",config.cellular());
        LuceUi.label(this,source,"4G/5G and metered Wi-Fi work by default for pairing, photo uploads and cloud printing. This option only requests an alternative cellular network if the active connection is unusable. Data charges may apply.",14,false);
        archive=LuceUi.check(this,source,"Archive all new photos privately",archiveEnabled());
        LuceUi.label(this,source,"Archive first; assign/release to guests separately. Existing excluded, skipped and retired files stay untouched. Pause transfers before changing these settings.",14,false);
        LuceUi.action(this,source,"Save photo source",true,this::start);
        LuceUi.action(this,source,"Switch to selected folder (preserve old queue)",false,this::confirmSourceSwitch);
        LuceUi.label(this,source,"First Stop ALL transfers. Existing files in the new folder are excluded during baseline; start camera export only after Watching is ready. Existing queued jobs, group QR and history are preserved.",14,false);
        CheckBox instantQr=LuceUi.check(this,source,"Instant local QR before photo upload",config.instantQr());
        instantQr.setOnCheckedChangeListener((view,enabled)->{config.prefs.edit().putBoolean("instant_qr_enabled",enabled).apply();say(enabled?"New eligible photos get local QR immediately. Cloud sync continues in background.":"New photos use the previous Cloud verified QR workflow. Existing tokens are preserved.");});
        LuceUi.action(this,source,"Photo / notification permissions",false,this::permissions);
        LuceUi.notice(this,source,"First start: pause capture/export while existing files are excluded. Begin shooting only after Watching is ready.");
        LinearLayout thermal=LuceUi.card(this,panes[1],"Photo transfer - thermal protection", "Watch Folder thermal setting. USB Direct has its own profile under USB Settings. No Android system or print protection is changed.");
        thermalSummary=LuceUi.label(this,thermal,ThermalControl.describe(this,config.prefs),14,false);
        LuceUi.action(this,thermal,"Change thermal protection mode",false,this::showThermalModes);
        LuceUi.label(this,thermal,"Adaptive is the default. Keep the phone cool. Critical status, 43 C battery limit and low-battery guard cannot be disabled. A thermal pause retains the queue; an enabled transfer can resume at a safe checkpoint.",14,false);
        LinearLayout printing=LuceUi.card(this,panes[1],"3  Printing (optional)","Photo printing needs Admin permission and a prepared Windows station. QR tickets use your own Bluetooth printer.");
        LuceUi.action(this,printing,"Prepare photo Print Station",false,()->open(PrintActivity.class));
        LuceUi.action(this,printing,"Set up my QR-ticket printer",false,()->open(TicketActivity.class));
        LuceUi.action(this,printing,"QR Ticket Designer / 小票設計",false,()->open(TicketDesignerActivity.class));
        LinearLayout advanced=LuceUi.disclosure(this,panes[1],"Advanced manual setup");
        LuceUi.label(this,advanced,"Do not change these to repair an active queue. A device token is NOT the master Admin Key.",14,false);
        base=LuceUi.field(this,advanced,"HTTPS server origin",config.get("base"),false);
        token=LuceUi.field(this,advanced,"Device token (leave blank after QR pairing)","",true);
        LuceUi.action(this,advanced,"Edit folder path manually",false,this::editFolder);
        LinearLayout diagnostics=LuceUi.card(this,panes[2],"Status & recovery","Recovery never clears your originals or silently reprints uncertain work.");
        status=LuceUi.label(this,diagnostics,"Waiting for status...",14,false);
        LuceUi.action(this,diagnostics,"Recovery / previous events",true,()->open(RecoveryActivity.class));
        LuceUi.action(this,diagnostics,"Pause photo uploads",false,this::pauseUploads);
        LuceUi.action(this,diagnostics,"Stop ALL transfers & print polling",false,this::confirmStopAll);
        LuceUi.action(this,diagnostics,"Stop transfers and close app",false,()->confirmStopAll(true));
        LuceUi.action(this,diagnostics,"Retry blocked uploads / links",false,()->{if(config.active()||UploadEngine.IN_FLIGHT.get()){say("Pause and wait for the current checkpoint first.");return;}try(QueueDb q=new QueueDb(this)){q.retryBlocked(config.get("scope"));q.retryAssignments(config.get("scope"));}say("Marked for retry. Fix the cause, then resume.");});
        LuceUi.action(this,diagnostics,"Export diagnostics (USB + transfer)",false,()->export("diagnostics"));
        LinearLayout slideshow=LuceUi.card(this,panes[2],"Event slideshow QR","Share the public projector link with clients. Different from a private guest photo ticket.");
        LuceUi.action(this,slideshow,"Show / open / print event slideshow QR",true,()->open(SlideshowActivity.class));
        LuceUi.action(this,slideshow,"Show Event Gallery QR",true,()->open(EventGalleryActivity.class));
        LinearLayout rehearsal=LuceUi.disclosure(this,panes[2],"Rehearsal & end of event");
        LuceUi.action(this,rehearsal,"Isolated pre-shoot test JPEG",false,this::chooseTest);
        LuceUi.action(this,rehearsal,"Finish received queue (stop discovering)",false,()->{config.prefs.edit().putBoolean("drain",true).putString("test_only","").commit();resume();});
        LuceUi.action(this,rehearsal,"Export wrap-up counts",false,()->export("wrapup"));
        LuceUi.label(this,rehearsal,"Keep originals. An isolated test is never a guest photo. Android background work, camera export and real printers still require field testing.",14,false);
        if(saved!=null&&!saved.getString("draft_scope","").isEmpty()&&saved.getString("draft_scope","").equals(loadedScope)){
            folder.setText(saved.getString("draft_folder",config.get("folder")));archive.setChecked(saved.getBoolean("draft_archive",archive.isChecked()));mobile.setChecked(saved.getBoolean("draft_mobile",mobile.isChecked()));
        }
        showPane(saved!=null?saved.getInt("pane",config.get("scope").isEmpty()?1:0):config.get("scope").isEmpty()?1:0);updateReadiness();
        try(QueueDb q=new QueueDb(this)){
            String scope=config.get("scope");if(!scope.isEmpty()){
                String[] pending=q.pendingSourceSwitch(scope);
                if(pending!=null){
                    if(!config.get("folder").equals(pending[1])){
                        if(!config.get("folder").equals(pending[0])||!config.prefs.edit().putString("folder",pending[1]).commit())throw new IllegalStateException("Cannot reconcile saved folder");
                    }
                    q.finishSourceSwitch(scope,pending[1]);folder.setText(pending[1]);
                }
                if(!config.get("folder").isEmpty())q.claimSource(scope,config.get("folder"));
            }
        }catch(Exception e){say("Source transition needs recovery. Do not clear the queue; check Support.");}
    }
    private void showThermalModes(){
        final ThermalPolicy.Mode[] modes=ThermalPolicy.Mode.values();
        String[] labels={"Standard - original thermal pause","Adaptive - slower while warm (recommended)","Performance - limited severe-status override"};
        new AlertDialog.Builder(this).setTitle("Photo-transfer thermal protection")
            .setSingleChoiceItems(labels,ThermalControl.mode(config.prefs).ordinal(),(dialog,index)->{
                dialog.dismiss();
                if(modes[index]==ThermalPolicy.Mode.PERFORMANCE){
                    new AlertDialog.Builder(this).setTitle("Enable limited Performance mode?")
                        .setMessage("A severe Android thermal reading may allow slower photo uploads only with a valid battery reading below 41 C. Critical status and the 43 C battery limit always pause uploads. Heat can reduce battery life. Keep the phone ventilated; return to Adaptive if it feels hot. Android system protections stay enabled.")
                        .setPositiveButton("Enable Performance",(d,n)->saveThermalMode(modes[index]))
                        .setNegativeButton("Cancel",null).show();
                }else saveThermalMode(modes[index]);
            }).setNegativeButton("Cancel",null).show();
    }
    private void saveThermalMode(ThermalPolicy.Mode mode){
        if(!config.prefs.edit().putString(ThermalPolicy.KEY,mode.name()).commit()){say("Could not save thermal mode. Previous settings retained.");return;}
        thermalSummary.setText(ThermalControl.describe(this,config.prefs));
        say("Photo-transfer thermal mode: "+mode.label+". Pairing and queue retained. Start/resume remains under your control.");
    }
    private void open(Class<?> screen){startActivity(new Intent(this,screen));}
    private boolean archiveEnabled(){try(QueueDb q=new QueueDb(this);Cursor c=q.getReadableDatabase().rawQuery("SELECT archive_all FROM watch_sessions WHERE scope=?",new String[]{config.get("scope")})){return !c.moveToFirst()||c.getInt(0)==1;}catch(Exception e){return false;}}
    private void showPane(int n){selectedPane=Math.max(0,Math.min(2,n));for(int i=0;i<3;i++){panes[i].setVisibility(i==selectedPane?View.VISIBLE:View.GONE);tabs[i].setTextColor(i==selectedPane?android.graphics.Color.WHITE:LuceUi.ACCENT);tabs[i].setBackground(LuceUi.shape(this,i==selectedPane?LuceUi.ACCENT:LuceUi.SOFT,0));} }
    private void updateReadiness(){if(config==null)return;boolean paired=!config.get("scope").isEmpty();SetupFlow.Step next=SetupFlow.next(paired,!TransferMethod.watch(config.get("transfer_method"))||!config.get("folder").isEmpty(),!TransferMethod.watch(config.get("transfer_method"))||permission());
        headline.setText(paired?config.get("event"):"Join your event");joinSummary.setText(paired?config.get("event")+"\n"+config.get("base"):"No event paired yet");
        if(currentFolderStatus!=null)currentFolderStatus.setText("Current watch: "+(config.get("folder").isEmpty()?"Not selected":config.get("folder")));
        primary.setText(SetupFlow.action(next,config.active()));
        nextHint.setText(config.active()?"Transfer requested. "+config.get("status"):next==SetupFlow.Step.READY?"Source saved. Start/resume is explicit; no queued work was deleted.":SetupFlow.title(next)+" in Setup before starting. Printing is optional.");
    }
    private void primaryAction(){SetupFlow.Step next=SetupFlow.next(!config.get("scope").isEmpty(),!TransferMethod.watch(config.get("transfer_method"))||!config.get("folder").isEmpty(),!TransferMethod.watch(config.get("transfer_method"))||permission());if(next==SetupFlow.Step.JOIN){showPane(1);open(StaffSetupActivity.class);return;}if(next!=SetupFlow.Step.READY){showPane(1);if(next==SetupFlow.Step.PERMISSION)permissions();return;}if(config.active()){pauseUploads();return;}
        if(!folder.getText().toString().trim().equals(config.get("folder"))||archive.isChecked()!=archiveEnabled()||mobile.isChecked()!=config.cellular()||!TransferMethod.fromIndex(transferMethod.getSelectedItemPosition()).equals(config.get("transfer_method").isEmpty()?TransferMethod.WATCH:config.get("transfer_method"))){showPane(1);say("Save your changed photo-source settings first, or restore the saved values.");return;}
        config.prefs.edit().putBoolean("drain",false).putString("test_only","").commit();resume();updateReadiness();
    }
    private void confirmStopAll(){confirmStopAll(false);}
    private void confirmStopAll(boolean close){
        new AlertDialog.Builder(this).setTitle(close?"Stop transfers and close LensDrop?":"Stop all background transfer?")
            .setMessage("Stop photo watching/upload and phone print transfer, cancel periodic recovery and dismiss service notifications. Persisted jobs, original photos, QR identities and groups stay intact. Jobs already accepted by the Windows Print Station are NOT cancelled.")
            .setPositiveButton(close?"Stop & close":"Stop all",(d,n)->{
                startGeneration++;
                boolean saved=TransferControls.stopAll(this);
                say(saved?"Background transfer stopped. Queues retained; wait for an active checkpoint to finish.":"Stop requested, but saving stop state failed. Review Support.");
                updateReadiness();if(close&&saved)finishAndRemoveTask();
            }).setNegativeButton("Keep running",null).show();
    }
    private void confirmSourceSwitch(){
        String old=config.get("folder"),next=folder.getText().toString().trim();
        String safety=SessionRules.rotationError(config.get("scope"),old,next,config.active(),UploadEngine.IN_FLIGHT.get()||PrintEngine.IN_FLIGHT.get(),config.prefs.getBoolean("print_active",false));
        if(safety!=null){say(safety);return;}
        if(!base.getText().toString().trim().replaceAll("/+$","").equals(config.get("base"))||!token.getText().toString().trim().isEmpty()){
            say("Keep the existing event and pairing for a folder-only switch. Do not enter a new token.");return;
        }
        new AlertDialog.Builder(this).setTitle("Switch watch folder without losing queue?")
            .setMessage("Old: "+old+"\nNew: "+next+"\n\nOld queued uploads and guest/QR history stay attached to the original photo IDs. New-folder EXISTING photos will be excluded by a fresh baseline. Capture/export should be paused until Watching is ready. Trusted automatic group assignment will turn OFF.")
            .setPositiveButton("Switch source",(d,n)->switchSource(old,next)).setNegativeButton("Cancel",null).show();
    }
    private void switchSource(String old,String next){
        if(!saveBusy.compareAndSet(false,true)){say("Already saving source settings");return;}
        final boolean archiveAll=archive.isChecked(),allow=mobile.isChecked();
        io.execute(()->{
            try(QueueDb q=new QueueDb(this)){
                String scope=config.get("scope");
                String safety=SessionRules.rotationError(scope,config.get("folder"),next,config.active(),UploadEngine.IN_FLIGHT.get()||PrintEngine.IN_FLIGHT.get(),config.prefs.getBoolean("print_active",false));
                if(safety!=null||!old.equals(config.get("folder")))throw new IllegalStateException(safety!=null?safety:"Source changed; reopen Setup");
                if(!TransferLane.enter())throw new IllegalStateException("A transfer checkpoint is still finishing. Stop, then retry.");
                try{
                    if(config.active()||config.prefs.getBoolean("print_active",false)||!old.equals(config.get("folder")))throw new IllegalStateException("Transfer or source changed; retry after stopping");
                    q.rotateSource(scope,old,next,archiveAll);
                    if(!config.prefs.edit().putString("folder",next).putBoolean("cellular",allow).putBoolean("drain",false).putString("test_only","").remove("cooldown").commit())throw new IllegalStateException("Source was recorded, but settings could not be saved. Reopen LensDrop to reconcile; queue retained.");
                    q.finishSourceSwitch(scope,next);
                }finally{TransferLane.leave();}
                runOnUiThread(()->{if(isFinishing()||isDestroyed())return;folder.setText(next);say("Source switched. Start/resume creates a fresh exclusion baseline. Old queue and QR kept.");updateReadiness();});
            }catch(Exception e){say(e instanceof IllegalStateException?e.getMessage():"Source switch not completed. Reopen and check preserved queue; no originals deleted.");}
            finally{saveBusy.set(false);}
        });
    }
    private void pauseUploads(){startGeneration++;UsbTransferControl.pause(this);say("Uploads paused. Saved queue retained. Accepted station jobs are NOT cancelled.");updateReadiness();}
    private void editFolder(){EditText e=new EditText(this);e.setSingleLine(true);e.setText(folder.getText());new AlertDialog.Builder(this).setTitle("Advanced: exact shared relative folder").setMessage("Ends in /. This only changes the draft; save it while paused. Existing bindings and queues are retained.").setView(e).setPositiveButton("Use draft",(d,n)->folder.setText(e.getText())).setNegativeButton("Cancel",null).show();}
    private void say(String value){config.status(value);runOnUiThread(()->{if(!isFinishing()&&!isDestroyed()){nextHint.setText(value);Toast.makeText(this,value,Toast.LENGTH_LONG).show();}});}
    private boolean permission(){String p=Build.VERSION.SDK_INT>=33?Manifest.permission.READ_MEDIA_IMAGES:Manifest.permission.READ_EXTERNAL_STORAGE;return checkSelfPermission(p)==PackageManager.PERMISSION_GRANTED;}
    private void permissions(){
        ArrayList<String> list=new ArrayList<>();String p=Build.VERSION.SDK_INT>=33?Manifest.permission.READ_MEDIA_IMAGES:Manifest.permission.READ_EXTERNAL_STORAGE;
        if(checkSelfPermission(p)!=PackageManager.PERMISSION_GRANTED)list.add(p);
        if(Build.VERSION.SDK_INT>=33&&checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED)list.add(Manifest.permission.POST_NOTIFICATIONS);
        if(!list.isEmpty())requestPermissions(list.toArray(new String[0]),1);
    }
    private void findFolders(){
        if(!permission()){permissions();say("Full shared-image access is needed for automatic new-photo discovery; selected photos alone are insufficient.");return;}
        io.execute(()->{
            TreeSet<String> paths=new TreeSet<>();
            try(Cursor c=getContentResolver().query(MediaScanner.COLLECTION,new String[]{"relative_path"},"mime_type='image/jpeg'",null,null)){
                if(c!=null)while(c.moveToNext()){String path=c.getString(0);if(path!=null&&!path.isEmpty())paths.add(path);}
                if(paths.isEmpty()){say("No shared JPEG folders found. Save a camera test photo to the phone library first.");return;}
                String[] choices=paths.toArray(new String[0]);runOnUiThread(()->{if(!visible||isFinishing()||isDestroyed())return;new android.app.AlertDialog.Builder(this).setTitle("Choose the camera app's shared folder").setItems(choices,(d,n)->folder.setText(choices[n])).show();});
            }catch(Exception e){say("Photo access is unavailable. Check permissions and the official app's save destination.");}
        });
    }
    private void start(){
        if(config.active()||UploadEngine.IN_FLIGHT.get()){say("Pause the existing session before changing pairing or folder.");return;}
        String selected=TransferMethod.fromIndex(transferMethod.getSelectedItemPosition());
        if(TransferMethod.watch(selected)&&!permission()){permissions();return;}
        String b=base.getText().toString().trim().replaceAll("/+$",""),t=token.getText().toString().trim(),f=folder.getText().toString().trim();boolean allow=mobile.isChecked(),archiveAll=archive.isChecked();
        if(TransferMethod.watch(selected)&&(f.isEmpty()||!f.endsWith("/")||f.startsWith("/")||f.contains(".."))){say("Select an exact shared relative folder, ending in /.");return;}
        if(SessionRules.shouldConfirmFolderSwitch(config.get("scope"),config.get("folder"),f,config.get("base"),b,t)){
            confirmSourceSwitch();return;
        }
        if(!saveBusy.compareAndSet(false,true)){say("Saving source settings. Please finish this request first.");return;}
        io.execute(()->{
            try(CloudApi api=new CloudApi(this,b,t.isEmpty()?config.token():t,allow);QueueDb q=new QueueDb(this);PrintQueue prints=new PrintQueue(this)){
                JSONObject identity=api.call("/v1/device",null);String scope=b+"|"+identity.getJSONObject("event").getString("id")+"|"+identity.getString("device_id");
                if(!scope.equals(config.get("scope"))&&prints.hasPending()){say("Finish or resolve print jobs before changing event pairing.");return;}
                String safety=SessionRules.switchError(config.get("scope"),scope,config.get("folder"),f,q.hasOtherPending(scope));
                if(safety!=null){say(safety);return;}
                if(archiveAll&&(identity.optJSONObject("capabilities")==null||!identity.getJSONObject("capabilities").optBoolean("archive_delivery_v1")))throw new IllegalStateException("Upgrade cloud to H5.5 before private archiving");
                if(!f.isEmpty()){q.claimSource(scope,f);new WatchLedger(q).ensure(scope,f);q.archivePolicy(scope,archiveAll);}
                boolean changed=!scope.equals(config.get("scope"));
                config.save(b,t.isEmpty()?config.token():t,scope,identity.getJSONObject("event").getString("name"),f,allow);
                if(!config.prefs.edit().putString("transfer_method",selected).commit())throw new IllegalStateException("Could not save transfer method. Keep the previous session paused.");
                if(changed)config.prefs.edit().remove("cloud_snapshot").remove("preflight_report").putString("test_only","").putBoolean("drain",false).remove("cooldown").commit();
                runOnUiThread(()->{if(isFinishing()||isDestroyed())return;token.setText("");loadedScope=config.get("scope");showPane(0);say("Photo source saved. Start uploads when capture/export is paused for the first baseline.");});
            }catch(Exception e){say("Source settings were not saved. Check event connection and internet; retained queues were not cleared.");}finally{saveBusy.set(false);}
        });
    }
    private void resume(){
        boolean local=TransferMethod.watch(config.get("transfer_method"));
        if(local&&!permission()){permissions();return;}
        if(config.get("scope").isEmpty()||(local&&config.get("folder").isEmpty())){say("Pair this phone and configure the chosen transfer method first.");return;}
        if(local&&config.get("test_only").isEmpty()&&!config.prefs.getBoolean("drain",false)){
            try(QueueDb check=new QueueDb(this)){
                if(!new WatchLedger(check).ready(config.get("scope"))){
                    if(!baselineBusy.compareAndSet(false,true)){say("Recording the existing-file baseline. Keep capture paused.");return;}
                    final long generation=startGeneration;final String baselineScope=config.get("scope");
                    io.execute(()->{try(QueueDb q=new QueueDb(this)){new MediaScanner(this).baseline(config,q);say("Existing accessible files excluded. Watching is ready. Archive policy controls uploads; guest assignment stays separate.");runOnUiThread(()->{if(visible&&!isFinishing()&&!isDestroyed()&&generation==startGeneration&&baselineScope.equals(config.get("scope")))resume();});}catch(Exception e){say("Watch baseline not created. Check full photo permission, folder and storage.");}finally{baselineBusy.set(false);}});return;
                }
            }
        }
        config.active(true);config.status("Starting event session; saved watch baseline retained.");
        try{startForegroundService(new Intent(this,EventService.class));}catch(RuntimeException e){config.active(false);say("Android could not start foreground transfer. Queue retained; reopen and retry.");}
    }
    private void export(String kind){
        exportMode=kind;Intent i=new Intent(Intent.ACTION_CREATE_DOCUMENT);i.setType("application/json");i.putExtra(Intent.EXTRA_TITLE,kind.equals("diagnostics")?"LensDrop-diagnostics-Beta410.json":"LensDrop-"+kind+"-H5.json");startActivityForResult(i,9);
    }
    private void chooseDirectFolder(){
        if(config.get("scope").isEmpty()||config.get("folder").isEmpty()){say("Save the exact shared photo folder first (Advanced > Edit folder path manually if not listed).");return;}
        if(config.active()||config.prefs.getBoolean("print_active",false)||EventService.RUNNING.get()||UploadEngine.IN_FLIGHT.get()||PrintEngine.IN_FLIGHT.get()){say("Stop ALL transfers and wait for checkpoints before granting direct access.");return;}
        if(!permission()){permissions();return;}
        directPickScope=config.get("scope");directPickFolder=config.get("folder");
        new AlertDialog.Builder(this).setTitle("Direct folder access").setMessage("Choose EXACTLY "+directPickFolder+". Pause shooting/export until baseline is ready. Existing JPEGs will not be uploaded as new photos. Saved jobs and QR history stay unchanged; automatic group assignment turns OFF. If this grant already exists, the baseline is preserved.").setPositiveButton("Choose folder",(d,n)->{Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);startActivityForResult(i,12);}).setNegativeButton("Cancel",null).show();
    }
    private void acceptDirect(Intent data){
        final android.net.Uri tree=data.getData();final String scope=directPickScope,expected=directPickFolder;
        if(scope.isEmpty()||!scope.equals(config.get("scope"))||!expected.equals(config.get("folder"))){say("Source changed while picker was open. Reopen direct access setup.");return;}
        try{if(!expected.equals(DirectFolder.folder(tree)))throw new IllegalArgumentException("Select the exact saved folder: "+expected);if((data.getFlags()&Intent.FLAG_GRANT_READ_URI_PERMISSION)==0)throw new SecurityException("Folder provider did not grant read permission");getContentResolver().takePersistableUriPermission(tree,Intent.FLAG_GRANT_READ_URI_PERMISSION);}catch(Exception e){say("Folder access not saved: "+e.getMessage());return;}
        if(!saveBusy.compareAndSet(false,true)){say("Another source operation is running; retry after it finishes.");return;}
        io.execute(()->{boolean lane=false;try(QueueDb q=new QueueDb(this)){
            if(!TransferLane.enter())throw new IllegalStateException("Transfer checkpoint busy. Stop and retry.");lane=true;
            if(config.active()||config.prefs.getBoolean("print_active",false)||EventService.RUNNING.get()||!scope.equals(config.get("scope"))||!expected.equals(config.get("folder")))throw new IllegalStateException("Stop all transfers and keep the same event and folder.");
            q.claimSource(scope,expected);new MediaScanner(this).enableDirect(config,q,tree);say("Direct access ready. Existing photos excluded; queue and QR identities retained. Resume before shooting new JPEGs.");
        }catch(Exception e){say("Direct access not activated: "+e.getMessage());}finally{if(lane)TransferLane.leave();saveBusy.set(false);}});
    }
    private void chooseTest(){
        if(config.get("scope").isEmpty()){say("Pair an event first.");return;}
        if(config.active()||UploadEngine.IN_FLIGHT.get()){say("Pause and wait for the transfer checkpoint before selecting a test.");return;}
        if(!permission()){permissions();return;}
        Intent i=new Intent(Intent.ACTION_PICK);i.setDataAndType(MediaScanner.COLLECTION,"image/jpeg");startActivityForResult(i,10);
    }
    @Override protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);if(result!=RESULT_OK||data==null||data.getData()==null)return;
        if(request==12){acceptDirect(data);return;}
        if(request==10){
            io.execute(()->{
                if(config.active()||UploadEngine.IN_FLIGHT.get()){say("Pause first. No test was added.");return;}
                try(QueueDb q=new QueueDb(this);Cursor c=getContentResolver().query(data.getData(),new String[]{"_display_name","_size","date_modified","is_pending"},null,null,null)){
                    if(c==null||!c.moveToFirst()||c.getInt(3)!=0||c.getLong(1)<=0||c.getLong(1)>64L*1024*1024)throw new IllegalStateException("Choose a fully saved shared JPEG up to 64 MiB.");
                    String name=c.getString(0);if(name==null||!name.toLowerCase(java.util.Locale.ROOT).matches(".*\\.jpe?g$"))throw new IllegalStateException("JPEG required.");
                    String id=q.addTest(config.get("scope"),data.getData().toString(),name,c.getLong(1),c.getLong(2));
                    config.prefs.edit().putString("test_only",id).putBoolean("drain",true).remove("preflight_report").commit();
                    runOnUiThread(this::resume);
                }catch(IllegalStateException e){say(e.getMessage());}catch(Exception e){say("Could not read that shared JPEG. Keep the original and check full photo permission.");}
            });return;
        }
        if(request!=9)return;final String mode=exportMode;
        io.execute(()->{
            try(QueueDb q=new QueueDb(this);OutputStream out=getContentResolver().openOutputStream(data.getData())){
                String reportScope=config.get("scope");JSONObject report=mode.equals("diagnostics")?q.diagnostics(reportScope):q.snapshot(reportScope);
                if(mode.equals("diagnostics")){report.put("usb_background_requested",UsbTransferControl.requested(config));report.put("transfer_service_running",EventService.RUNNING.get());report.put("transfer_os_timeout",config.prefs.getBoolean("transfer_os_timeout",false));report.put("network_status",TransferQueueActivity.network(this));report.put("legacy_queue_version",report.optString("version"));report.put("version",LuceUi.version(this));report.put("schema","lensdrop.diagnostics/2");report.put("legacy_counts_scope","Shared delivery queue: Watch Folder / SAF and automatic USB QR; excludes standalone USB manual outbox");try{report.put("usb",app.lensdrop.transfer.usb.UsbDiagnostics.snapshot(this,reportScope));}catch(Exception e){report.put("usb",new JSONObject().put("registry_status","diagnostic_unavailable"));}try{report.put("usb_auto_delivery",UsbAutomaticGuest.diagnostics(q,reportScope));}catch(Exception e){report.put("usb_auto_delivery",new JSONObject().put("status","unavailable"));}try{report.put("usb_guest",new UsbGuestJournal(this,reportScope).diagnostics());}catch(Exception e){report.put("usb_guest",new JSONObject().put("status","unavailable"));}try{report.put("all_source_qr_ticket_counts",new TicketLedger(q).diagnostics(reportScope));}catch(Exception e){report.put("all_source_qr_ticket_counts",new JSONObject().put("status","unavailable"));}}
                if(mode.equals("diagnostics"))try{report.put("ticket_raster_last",TicketPrintReport48.read(this,reportScope));report.put("ticket_raster_history",TicketPrintReport48.history(this,reportScope));report.put("ticket_connection_probe_last",TicketPrintReport48.probe(this,reportScope));}catch(Exception e){report.put("ticket_raster_last",new JSONObject().put("status","unavailable"));}
                report.put("android_api",Build.VERSION.SDK_INT);
                report.put("photo_thermal_mode",ThermalControl.mode(config.prefs).name());
                report.put("photo_thermal_reading",ThermalControl.describe(this,config.prefs));
                report.put("installed_build",LuceUi.version(this));report.put("staff_scan_result",config.get("staff_scan_result"));report.put("staff_scan_at",config.prefs.getLong("staff_scan_at",0));report.put("staff_scan_failure",config.get("staff_scan_failure"));report.put("staff_scan_failure_type",config.get("staff_scan_failure_type"));report.put("staff_scan_failure_at",config.prefs.getLong("staff_scan_failure_at",0));
                String cached=config.get("cloud_snapshot");
                if(!cached.isEmpty()){JSONObject cloud=new JSONObject(cached);report.put("cloud_cached_snapshot",cloud);report.put("cloud_snapshot_stale",System.currentTimeMillis()-cloud.optLong("fetched_at")>90000);}
                else report.put("cloud_snapshot_unavailable",true);
                report.put("limits","Best-effort snapshot and bounded USB activity history (diagnostics only). Not a camera-card audit, historical crash log, or permission to delete originals.");
                if(!reportScope.equals(config.get("scope")))throw new java.io.IOException("Event changed during report");if(out==null)throw new java.io.IOException("Destination unavailable");out.write(report.toString(2).getBytes(StandardCharsets.UTF_8));say("Report exported without tokens, filenames, source paths or photographs.");
            }catch(Exception e){say("Could not export report. Queue and originals were not changed.");}
        });
    }
    @Override protected void onResume(){super.onResume();visible=true;transferMethod.setSelection(TransferMethod.index(config.get("transfer_method")));boolean changed=!loadedScope.equals(config.get("scope"));if(changed){loadedScope=config.get("scope");base.setText(config.get("base"));folder.setText(config.get("folder"));token.setText("");archive.setChecked(archiveEnabled());showPane(1);}else if(base.getText().toString().trim().isEmpty())base.setText(config.get("base"));updateReadiness();handler.removeCallbacks(refresh);handler.post(refresh);}
    @Override protected void onPause(){visible=false;handler.removeCallbacks(refresh);super.onPause();}
    @Override protected void onSaveInstanceState(Bundle state){state.putString("direct_scope",directPickScope);state.putString("direct_folder",directPickFolder);state.putInt("pane",selectedPane);state.putString("draft_scope",config.get("scope"));state.putString("draft_folder",folder.getText().toString());state.putBoolean("draft_archive",archive.isChecked());state.putBoolean("draft_mobile",mobile.isChecked());super.onSaveInstanceState(state);}
    @Override protected void onDestroy(){visible=false;handler.removeCallbacks(refresh);io.shutdown();super.onDestroy();}
}
