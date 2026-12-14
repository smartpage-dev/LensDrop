package app.lensdrop.transfer;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.Activity;
import app.lensdrop.transfer.usb.UsbDiagnostics;
import app.lensdrop.transfer.usb.UsbDiagnostics.Flow;
import android.app.AlertDialog;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothManager;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Staff-only, explicit guest-ticket printing. No print-on-arrival or Next Group hooks.
 * Photo transfer/Windows printing services are never stopped by this activity. */
public final class TicketActivity extends Activity {
    private Config config;
    private TextView status,details;
    private final ExecutorService io=Executors.newSingleThreadExecutor();
    private volatile TicketTransport operation;
    private volatile boolean foreground,confirmedSend;
    private String exportScope;
    private String pinnedDelivery,pinnedScope;
    private interface Action{void run()throws Exception;}
    @Override public void onCreate(Bundle state){super.onCreate(state);config=new Config(this);pinnedDelivery=getIntent().getStringExtra("ticket_delivery_id");pinnedScope=getIntent().getStringExtra("ticket_scope");
        LinearLayout page=LuceUi.screen(this,"QR ticket","One dedicated Bluetooth printer. Manual send; never automatic replay.",true);
        details=LuceUi.label(this,page,"Loading saved ticket settings...",16,true);status=LuceUi.notice(this,page,"A ticket opens the guest collection. It does not submit a photo-print job.");
        LinearLayout setup=LuceUi.disclosure(this,page,"1  My ticket printer");if(config.get("ticket_printer").isEmpty())setup.setVisibility(android.view.View.VISIBLE);
        button(setup,"Allow nearby-device permission",this::grant);
        button(setup,"Choose / confirm MY paired QR printer",this::choosePrinter);
        button(setup,"Test connection (NO PRINT)",this::testConnection);
        button(setup,"QR Ticket Designer / 小票設計",()->startActivity(new Intent(this,TicketDesignerActivity.class)));
        LinearLayout send=LuceUi.card(this,page,"2  Confirm the guest","Check the SHOWN guest and Receiving guest above. History may be showing a different guest.");
        LuceUi.action(this,send,pinnedDelivery==null?"Preview / print the SHOWN QR":"Preview / print selected guest QR",true,()->{try{preview(null);}catch(Exception e){say(safeMessage(e));}});
        button(send,"Ticket history / scan result / reprint",()->history(0));
        button(send,"Choose / show guest QR",()->{startActivity(new Intent(this,DeliveryActivity.class));finish();});
        button(send,"STOP ticket connection",()->{TicketTransport op=operation;if(op!=null)op.cancel();say("Stop requested. Already transmitted bytes cannot be recalled. Check paper; no automatic resend.");});
        LuceUi.label(this,send,"Keep this screen visible while sending. Scan the physical ticket and verify its full URL before handing it to a guest.",14,false);
        LinearLayout advanced=LuceUi.disclosure(this,page,"Advanced ticket tools");
        button(advanced,"Forget printer (keep ticket history)",()->{if(TicketTransport.BUSY.get())throw new IllegalStateException("Wait for the current operation");config.prefs.edit().remove("ticket_printer").remove("ticket_printer_name").commit();refresh();});
        button(advanced,"Export redacted ticket counts",this::export);
        text(advanced,"58B3 secure SPP and native QR. Editable ASCII text and optional experimental monochrome raster. No cutter, BLE or printer status query. Verify physical paper and exact QR before use.",14);
        work(()->{if(TicketTransport.BUSY.compareAndSet(false,true)){try(QueueDb q=new QueueDb(this)){new TicketLedger(q).recover();}finally{TicketTransport.BUSY.set(false);}}refreshNow();});
    }
    private TextView text(LinearLayout parent,String value,int size){return LuceUi.label(this,parent,value,size,size>=18);}
    private void button(LinearLayout parent,String value,Action action){LuceUi.action(this,parent,value,false,()->{try{action.run();}catch(Exception e){say(safeMessage(e));}});}
    private void say(String value){runOnUiThread(()->{if(!isFinishing()&&!isDestroyed())status.setText(value);});}
    private static String safeMessage(Exception e){return e instanceof IllegalStateException||e instanceof IllegalArgumentException?e.getMessage():"Ticket action not completed. Queue retained; check Bluetooth, permission and paper. No automatic retry.";}
    private void work(Action action){if(io.isShutdown())return;io.execute(()->{try{action.run();}catch(Exception e){say(safeMessage(e));}});}
    private boolean allowed(){return Build.VERSION.SDK_INT<31||(checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT)==PackageManager.PERMISSION_GRANTED&&checkSelfPermission(Manifest.permission.BLUETOOTH_SCAN)==PackageManager.PERMISSION_GRANTED);}
    private void grant(){if(Build.VERSION.SDK_INT>=31&&!allowed())requestPermissions(new String[]{Manifest.permission.BLUETOOTH_CONNECT,Manifest.permission.BLUETOOTH_SCAN},63);else say("Permission ready. Choose your system-paired printer; no discovery is started.");}
    private BluetoothAdapter adapter(){BluetoothManager m=getSystemService(BluetoothManager.class);return m==null?null:m.getAdapter();}
    private void requireReady(){if(!allowed())throw new IllegalStateException("Grant nearby-device permissions, then try again");TicketProtocol.printer(config.get("ticket_printer"));if(TicketTransport.BUSY.get())throw new IllegalStateException("One ticket operation is already active");}
    @SuppressLint("MissingPermission") private void choosePrinter(){
        if(!allowed()){grant();return;}if(TicketTransport.BUSY.get())throw new IllegalStateException("Stop and wait before changing printer");
        BluetoothAdapter a=adapter();if(a==null||!a.isEnabled())throw new IllegalStateException("Enable Bluetooth and pair the 58B3 in Android Settings first");
        List<BluetoothDevice> devices=new ArrayList<>(a.getBondedDevices());devices.sort(Comparator.comparing(BluetoothDevice::getAddress));
        if(devices.isEmpty())throw new IllegalStateException("No paired device. Pair the printer in Android Settings first.");
        String[] names=new String[devices.size()];for(int i=0;i<names.length;i++){BluetoothDevice d=devices.get(i);names[i]=(d.getName()==null?"Unnamed device":d.getName())+" / "+d.getAddress();}
        new AlertDialog.Builder(this).setTitle("Paired devices only - select YOUR printer").setItems(names,(dialog,index)->{
            BluetoothDevice d=devices.get(index);String addr=d.getAddress(),name=d.getName()==null?"QR printer":d.getName();
            new AlertDialog.Builder(this).setTitle("Confirm dedicated ticket printer").setMessage(name+"\n"+addr+"\nNo automatic switching to a similarly named device. Test paper before use.").setPositiveButton("Save this printer",(x,n)->{if(TicketTransport.BUSY.get()){say("Operation active; selection not changed.");return;}config.prefs.edit().putString("ticket_printer",addr).putString("ticket_printer_name",name).commit();refresh();}).setNegativeButton("Cancel",null).show();
        }).setNegativeButton("Cancel",null).show();
    }
    private void refresh(){work(this::refreshNow);}
    private void refreshNow()throws Exception{
        String scope=config.get("scope"),printer=config.get("ticket_printer_name");String body="Printer: "+(printer.isEmpty()?"not selected":printer)+"\nConfirmed sends may finish through a temporary pause; leaving/destroying this screen stops transmission. No automatic replay.";
        if(!scope.isEmpty())try(QueueDb q=new QueueDb(this)){WatchLedger w=new WatchLedger(q);JSONObject shown=w.group(scope,w.shown(scope)),active=w.group(scope,w.active(scope));body+="\nShowing QR: "+(shown==null?"none":shown.getString("label"))+"\nReceiving: "+(w.mode(scope).equals("single")?"single-photo candidates":active==null?"none":active.getString("label"));}
        if(pinnedDelivery!=null){JSONObject pinned=null;if(scope.equals(pinnedScope)){try(QueueDb q=new QueueDb(this)){pinned=new WatchLedger(q).group(scope,pinnedDelivery);}if(pinned==null)pinned=UsbGuestJournal.cached(this,scope,pinnedDelivery);}body+="\nPinned guest: "+(pinned==null?"unavailable":pinned.optString("label"))+" (not receiving selection)";}
        final String message=body;runOnUiThread(()->{if(!isFinishing()&&!isDestroyed())details.setText(message);});
    }
    private void testConnection(){requireReady();final String addr=config.get("ticket_printer");if(!TicketTransport.BUSY.compareAndSet(false,true))return;TicketTransport op=new TicketTransport();operation=op;say("Connecting to your selected printer; no print command will be sent.");
        final String scope=config.get("scope");op.configure(TicketWirePacing.Profile.SAFE,()->foreground&&allowed()&&addr.equals(config.get("ticket_printer"))&&scope.equals(config.get("scope")),(a,b,c)->{});
        work(()->{boolean connected=false;try{if(!foreground)op.cancel();op.connect(adapter(),addr);connected=true;say("Secure SPP connection established. No data sent; connection now closes.");}catch(Exception e){say("Connection not established: "+op.connectReason.name()+". "+TicketConnection491.guidance(op.connectReason));}finally{TicketPrintReport48.recordProbe(this,scope,op,connected);op.close();if(operation==op)operation=null;TicketTransport.BUSY.set(false);}});
    }
    private void preview(JSONObject prior){
        requireReady();final String scope=config.get("scope"),printer=config.get("ticket_printer"),printerName=config.get("ticket_printer_name");
        if(scope.isEmpty())throw new IllegalStateException("Pair the event and prepare a guest QR first");
        if(prior==null&&(pinnedDelivery!=null||pinnedScope!=null)&&!scope.equals(pinnedScope))throw new IllegalStateException("Event changed. Reopen guest preview.");
        work(()->{try(QueueDb q=new QueueDb(this)){
            WatchLedger w=new WatchLedger(q);String delivery=prior==null?(pinnedDelivery!=null?pinnedDelivery:w.shown(scope)):prior.getString("delivery_id");JSONObject group=w.group(scope,delivery);
            String singleJob=getIntent().getStringExtra("ticket_single_job");
            if(prior==null&&singleJob!=null&&pinnedDelivery==null){
                try(android.database.Cursor c=q.getReadableDatabase().rawQuery("SELECT id,single_id,single_label,COALESCE(single_path,'/p/'||early_token) FROM jobs WHERE id=? AND scope=? AND (single_id IS NOT NULL OR early_token IS NOT NULL) AND is_test=0 AND state NOT IN ('skipped','retired_local')",new String[]{singleJob,scope})){
                    if(!c.moveToFirst())throw new IllegalStateException("Selected Single QR unavailable. It must be durably prepared first");
                    delivery=c.getString(1)==null?c.getString(0):c.getString(1);group=new JSONObject().put("state","open").put("label",c.getString(2)==null?TicketProtocol.earlySingleLabel(c.getString(0)):c.getString(2)).put("guest_path",c.getString(3));
                }
            }else if(prior!=null&&group==null){
                try(android.database.Cursor c=q.getReadableDatabase().rawQuery("SELECT id,single_label,COALESCE(single_path,'/p/'||early_token) FROM jobs WHERE scope=? AND (single_id=? OR id=?) AND is_test=0 AND state NOT IN ('skipped','retired_local')",new String[]{scope,delivery,delivery})){
                    if(c.moveToFirst())group=new JSONObject().put("state","open").put("label",c.getString(1)==null?TicketProtocol.earlySingleLabel(c.getString(0)):c.getString(1)).put("guest_path",c.getString(2));
                }
            }
            if(group==null)group=UsbGuestJournal.cached(this,scope,delivery);
            if(group==null||!"open".equals(group.optString("state")))throw new IllegalStateException("Show a prepared open guest QR first; cancelled/reserved groups cannot print");
            final String url=TicketProtocol.guestUrl(scope.split("\\|",-1)[0],group.getString("guest_path"));
            if(prior!=null&&!url.equals(prior.getString("guest_url")))throw new IllegalStateException("Saved link changed. Reprint blocked.");
            final String label=prior==null?group.getString("label"):prior.getString("label"),id=UUID.randomUUID().toString(),parent=prior==null?null:prior.getString("id"),selectedDelivery=delivery;
            TicketProtocol.packet(scope,id,selectedDelivery,label,url);ticketTrace(scope,Flow.TICKET_PREVIEW,0);
            final TicketArtwork.Prepared prepared=TicketArtwork.prepare(this,q,scope,id,selectedDelivery,label,url,()->foreground&&scope.equals(config.get("scope")));
            String note=(prior==null?"PRINT SELECTED QR - NOT AUTOMATICALLY THE RECEIVING GROUP":"EXPLICIT REPRINT - SAME ORIGINAL GUEST LINK")+"\n\nPrinter: "+printerName+"\n"+label+"\nGuest URL (private):\n"+url+"\n\n1 ticket. Native Model 2 / ECC M / 4-dot modules. The shown ticket design is pinned to this confirmation. Reprints use the current layout, not a stored copy of previous artwork. Photos may still be uploading or pending approval. A saved QR can be printed offline; current server availability is not guaranteed.\n\nLong-link scannability must be checked on paper before handing it to a guest.\n\nIf a previous ticket may already have printed, inspect it before confirming. This is NOT a 4x6 photo request.";
            runOnUiThread(()->{if(!foreground||isFinishing()||isDestroyed())return;new AlertDialog.Builder(this).setTitle(parent==null?"Confirm ONE QR ticket":"Confirm intentional ticket reprint").setView(TicketArtwork.confirmView(this,prepared,note)).setPositiveButton(prepared.note.startsWith("Photo unavailable")?"Print QR ONLY":"Print ONE ticket",(d,n)->send(scope,id,selectedDelivery,label,url,printer,parent,prepared)).setNegativeButton("Cancel",(d,n)->ticketTrace(scope,Flow.TICKET_CANCELLED,0)).setOnCancelListener(d->ticketTrace(scope,Flow.TICKET_CANCELLED,0)).show();});
        }});
    }
    private void ticketTrace(String scope,Flow event,long detail){UsbDiagnostics.flow(this,scope,event,1,detail);}
    private void send(String scope,String id,String delivery,String label,String url,String printer,String parent,TicketArtwork.Prepared prepared){
        ticketTrace(scope,Flow.TICKET_REQUEST,0);
        if(!foreground||!allowed()){ticketTrace(scope,Flow.TICKET_REJECTED,1);say("Ticket not sent: foreground screen and Bluetooth permission required.");return;}
        if(!config.get("scope").equals(scope)||!config.get("ticket_printer").equals(printer)){ticketTrace(scope,Flow.TICKET_REJECTED,2);say("Event/printer changed. Reopen preview.");return;}
        if(!TicketTransport.BUSY.compareAndSet(false,true)){ticketTrace(scope,Flow.TICKET_REJECTED,2);say("Another ticket operation is active; nothing added.");return;}
        TicketTransport op=new TicketTransport();op.previewTiming=prepared.timing;operation=op;confirmedSend=true;TicketAwake481.start(this);String base=config.get("base"),secret=config.get("secret"),iv=config.get("iv");java.util.function.BooleanSupplier sendGuard=()->!isFinishing()&&!isDestroyed()&&allowed()&&scope.equals(config.get("scope"))&&printer.equals(config.get("ticket_printer"))&&base.equals(config.get("base"))&&secret.equals(config.get("secret"))&&iv.equals(config.get("iv"))&&prepared.credentials(config);op.configure(prepared.profile,sendGuard,(a,b,c)->say(TicketTransport.progressText(a,b,c)));final long started=System.currentTimeMillis();say("Saving immutable ticket, then connecting. Do not press again. Check paper after sending.");
        work(()->{
            boolean claimed=false;int phase=1;String outcome="failed_before_send";
            try(QueueDb q=new QueueDb(this)){
                TicketLedger ledger=new TicketLedger(q);
                if(!sendGuard.getAsBoolean())throw new IllegalStateException("Event, printer or foreground changed before dispatch");
                prepared.recheck(q,scope,delivery,url);ledger.create(scope,id,delivery,label,url,printer,parent,prepared.profile.name());ticketTrace(scope,Flow.TICKET_LEDGER_SAVED,0);claimed=ledger.claim(scope,id);
                if(!claimed){say("This saved ticket has already been attempted. No automatic resend.");return;}
                byte[] packet=prepared.packet();
                phase=2;ticketTrace(scope,Flow.TICKET_CONNECT,0);if(!sendGuard.getAsBoolean())op.cancel();op.connect(adapter(),printer);ticketTrace(scope,Flow.TICKET_CONNECTED,0);phase=3;prepared.recheck(q,scope,delivery,url);if(prepared.profile!=TicketWirePacing.Profile.SAFE&&TicketProfileGate481.selected(config,scope,printer,prepared.snapshot)!=prepared.profile)throw new IllegalStateException("Printer qualification changed; reopen preview");if(!sendGuard.getAsBoolean())throw new IllegalStateException("Ticket context changed");ticketTrace(scope,Flow.TICKET_WRITE,0);op.send(packet);
                ledger.end(scope,id,"sent_unconfirmed",null);outcome="sent_unconfirmed";ticketTrace(scope,Flow.TICKET_SENT,0);say("Ticket "+id.substring(0,8)+" sent. Physical outcome UNCONFIRMED. Inspect paper, scan QR with another phone and record its exact-link result in Ticket history.");
            }catch(Exception e){outcome=op.writeAttempted()?"outcome_unknown":"failed_before_send";
                ticketTrace(scope,op.writeAttempted()?Flow.TICKET_UNKNOWN:Flow.TICKET_FAILED_BEFORE_SEND,phase);
                if(claimed)try(QueueDb q=new QueueDb(this)){new TicketLedger(q).end(scope,id,op.writeAttempted()?"outcome_unknown":"failed_before_send",op.writeAttempted()?"connection_interrupted":phase==2?op.connectReason.name().toLowerCase(java.util.Locale.ROOT):"connect_or_permission");}catch(Exception ignored){}
                say(op.writeAttempted()?"Outcome UNKNOWN: some/all bytes may have reached the printer. Check paper before any explicit reprint. Nothing will retry automatically.":"Not sent to printer. "+op.connectReason.name()+". "+TicketConnection491.guidance(op.connectReason)+" Open history to explicitly retry the same guest.");
            }finally{if(!"sent_unconfirmed".equals(outcome)&&prepared.profile!=TicketWirePacing.Profile.SAFE)TicketProfileGate481.invalidate(config,scope,printer,prepared.snapshot);TicketPrintReport48.record(this,scope,prepared.snapshot,outcome,started,op);op.close();if(operation==op)operation=null;confirmedSend=false;TicketTransport.BUSY.set(false);TicketAwake481.end(this);refresh();}
        });
    }
    private void history(int offset){
        final String scope=config.get("scope");if(scope.isEmpty()){say("Pair an event first.");return;}
        work(()->{try(QueueDb q=new QueueDb(this)){
            JSONArray rows=new TicketLedger(q).history(scope,offset);String[] labels=new String[rows.length()+1];
            for(int i=0;i<rows.length();i++){JSONObject r=rows.getJSONObject(i);labels[i]=r.getString("label")+" / "+r.getString("id").substring(0,8)+"\n"+r.getString("state")+" / "+r.getString("observation")+" / "+r.optString("wire_profile","SAFE")+" / "+r.optString("error","");}labels[rows.length()]="Older tickets...";
            runOnUiThread(()->{if(!foreground||isFinishing()||isDestroyed())return;new AlertDialog.Builder(this).setTitle("Tickets: current event/device only").setItems(labels,(d,n)->{if(n==rows.length()){history(offset+50);return;}try{JSONObject r=rows.getJSONObject(n);String[] actions={"Record physical observation","Reprint SAME guest link (new explicit attempt)"};new AlertDialog.Builder(this).setTitle(r.getString("label")).setItems(actions,(x,a)->{if(!config.get("scope").equals(scope)){say("Event changed; reopen history.");return;}try{if(a==0)observe(scope,r);else {if("sending".equals(r.getString("state")))throw new IllegalStateException("Wait until sending ends");preview(r);}}catch(Exception e){say(safeMessage(e));}}).setNegativeButton("Close",null).show();}catch(Exception e){say("Ticket history unavailable; no data was deleted.");}}).setNegativeButton("Close",null).show();});
        }});
    }
    private void observe(String scope,JSONObject row)throws Exception{
        final String id=row.getString("id");String[] labels={"Not checked","Paper output seen (not scanned)","QR scanned AND complete URL matches preview","No output seen - check printer before reprint","Garbled / truncated","QR unreadable","QR scanned but WRONG content"};String[] values={"not_checked","printed_seen","qr_matches","no_output","garbled","qr_unreadable","qr_mismatch"};
        new AlertDialog.Builder(this).setTitle("Observation for "+id.substring(0,8)).setItems(labels,(d,n)->work(()->{if(TicketTransport.BUSY.get())throw new IllegalStateException("Wait for sending to finish");try(QueueDb q=new QueueDb(this)){new TicketLedger(q).observe(scope,id,values[n]);}say("Operator observation saved. It is not printer telemetry and does not authorize photo printing.");})).setNegativeButton("Cancel",null).show();
    }
    private void export(){if(TicketTransport.BUSY.get())throw new IllegalStateException("Finish the ticket operation before exporting");exportScope=config.get("scope");if(exportScope.isEmpty())throw new IllegalStateException("Pair an event first");Intent i=new Intent(Intent.ACTION_CREATE_DOCUMENT);i.addCategory(Intent.CATEGORY_OPENABLE);i.setType("application/json");i.putExtra(Intent.EXTRA_TITLE,"LensDrop-ticket-counts.json");startActivityForResult(i,64);}
    @Override protected void onActivityResult(int request,int result,Intent data){super.onActivityResult(request,result,data);if(request!=64||result!=RESULT_OK||data==null||data.getData()==null||exportScope==null)return;final String scope=exportScope;final android.net.Uri dest=data.getData();work(()->{try(QueueDb q=new QueueDb(this);OutputStream out=getContentResolver().openOutputStream(dest)){if(out==null)throw new IllegalStateException("Export destination unavailable");out.write(new TicketLedger(q).diagnostics(scope).toString(2).getBytes(StandardCharsets.UTF_8));say("Redacted count snapshot exported. No guest URL, token, address or photograph included.");}});}
    @Override protected void onStart(){super.onStart();foreground=true;}
    @Override protected void onResume(){super.onResume();foreground=true;}
    @Override protected void onPause(){foreground=false;TicketTransport op=operation;if(op!=null&&!confirmedSend)op.cancel();super.onPause();}
    @Override protected void onStop(){foreground=false;TicketTransport op=operation;if(op!=null&&!confirmedSend)op.cancel();super.onStop();}
    @Override public void onBackPressed(){if(confirmedSend&&operation!=null){new AlertDialog.Builder(this).setTitle("Ticket still sending").setMessage("Leaving stops this send. Inspect paper before any reprint.").setNegativeButton("Stay",null).setPositiveButton("Stop and leave",(d,n)->{operationCancel();finish();}).show();}else super.onBackPressed();}
    private void operationCancel(){TicketTransport op=operation;if(op!=null)op.cancel();}
    @Override public void onTrimMemory(int level){super.onTrimMemory(level);TicketArtwork.trimCache();}
    @Override protected void onDestroy(){TicketArtwork.trimCache();TicketTransport op=operation;if(op!=null)op.cancel();io.shutdown();super.onDestroy();}
}
