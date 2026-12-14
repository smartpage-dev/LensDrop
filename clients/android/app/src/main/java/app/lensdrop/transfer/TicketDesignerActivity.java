package app.lensdrop.transfer;
import android.Manifest;
import android.app.Activity;
import android.bluetooth.BluetoothManager;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Scoped designer and explicit synthetic test. Does not allocate guest identities or tickets. */
public final class TicketDesignerActivity extends Activity {
    private Config config;private String scope;private TextView status;private volatile boolean foreground;
    private final ExecutorService io=Executors.newSingleThreadExecutor();private volatile TicketTransport operation;
    @Override public void onCreate(Bundle state){super.onCreate(state);config=new Config(this);scope=config.get("scope");
        LinearLayout page=LuceUi.screen(this,"QR Ticket Designer","Edit paper only. Guest QR, reference identity and ticket history remain unchanged.",true);status=LuceUi.notice(this,page,"Sample QR is a non-live demo link. Pair your printer in QR ticket settings before a physical diagnostic.");
        if(scope.isEmpty()){status.setText("Pair an event first.");return;}
        LuceUi.action(this,page,"Edit / preview / test ticket layout",true,this::edit);
        LuceUi.action(this,page,"Reset saved faster-profile qualification",false,()->{try{if(TicketTransport.BUSY.get())throw new IllegalStateException();TicketLayout48 l=TicketArtwork.load(config,scope);TicketProfileGate481.invalidate(config,scope,config.get("ticket_printer"),TicketPacket48.diagnostic(l));say("Saved profile qualification reset. Safe guest printing until retested.");}catch(Exception e){say("Finish any active print and select printer first.");}});
        LuceUi.action(this,page,"Recent print attempts / 最近打印 (20)",false,this::history);
        LuceUi.action(this,page,"STOP test transmission",false,()->{TicketTransport op=operation;if(op!=null)op.cancel();say("Stop requested. Inspect paper before another test.");});
        LuceUi.label(this,page,"Diagnostics print a synthetic pattern and non-guest test QR. The actual photo ticket always uses the pinned guest link. Keep this page visible while sending; no automatic retry.",14,false);
        page.post(this::edit);
    }
    private void history(){try{if(!scope.equals(config.get("scope")))throw new IllegalStateException("Event changed");org.json.JSONArray items=TicketPrintReport48.history(this,scope);StringBuilder text=new StringBuilder();java.text.SimpleDateFormat time=new java.text.SimpleDateFormat("MM-dd HH:mm:ss",java.util.Locale.ROOT);for(int i=0;i<items.length();i++){org.json.JSONObject j=items.getJSONObject(i);if(i>0)text.append("\n\n");text.append(time.format(new java.util.Date(j.optLong("at_ms")))).append(" · ").append(j.optBoolean("diagnostic")?"Diagnostic":"Guest ticket").append("\n").append(j.optString("profile")).append(" · ").append(j.optString("outcome")).append(" · ").append(j.optString("connect_reason","not recorded")).append("\n").append(j.optString("raster")).append("\n").append(j.optLong("elapsed_ms")).append(" ms · ").append(j.optLong("bytes_handed_to_link")).append(" / ").append(j.optLong("packet_bytes")).append(" bytes sent");org.json.JSONObject render=j.optJSONObject("render");if(render!=null)text.append("\n").append(render.optString("size")).append(" · ").append(render.optString("aspect")).append(render.optBoolean("cinema")?" · Cinema":" · Classic");}new android.app.AlertDialog.Builder(this).setTitle("Recent local print attempts").setMessage(items.length()==0?"No recorded attempts yet.":text.toString()+"\n\nPaper completion is not inferred.").setPositiveButton("Close",null).show();}catch(Exception e){say("Print history unavailable; existing records retained.");}}
    private void say(String message){runOnUiThread(()->{if(!isFinishing()&&!isDestroyed()){status.setText(message);android.widget.Toast.makeText(this,message,android.widget.Toast.LENGTH_LONG).show();}});}
    private void edit(){if(isFinishing()||isDestroyed()||scope.isEmpty())return;try{
        if(!scope.equals(config.get("scope")))throw new IllegalStateException("Event changed. Reopen designer.");
        TicketLayout48 current=TicketArtwork.load(config,scope);final String printer=config.get("ticket_printer");
        TicketDesigner48.open(this,current,l->{try{TicketArtwork.save(config,scope,l);say("Saved for this event on this phone.");}catch(Exception e){throw new IllegalStateException("Could not save: check event and printable ASCII.");}},s->printTest(printer,s));
    }catch(Exception e){say("Layout unavailable. Existing settings retained. Reopen event setup if needed.");}}
    private boolean allowed(){return Build.VERSION.SDK_INT<31||(checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT)==PackageManager.PERMISSION_GRANTED&&checkSelfPermission(Manifest.permission.BLUETOOTH_SCAN)==PackageManager.PERMISSION_GRANTED);}
    private boolean bound(String printer){return foreground&&!isFinishing()&&!isDestroyed()&&scope.equals(config.get("scope"))&&printer.equals(config.get("ticket_printer"))&&allowed();}
    private void printTest(String printer,TicketPacket48.Snapshot s){
        if(!s.diagnostic||s.id!=null||s.delivery!=null||!TicketPacket48.TEST_URL.equals(s.url))return;
        try{TicketProtocol.printer(printer);if(!bound(printer))throw new IllegalStateException("Printer, event or permissions changed");}catch(Exception e){say("Test not sent. Pair/select printer, grant permission and reopen designer.");return;}
        if(!TicketTransport.BUSY.compareAndSet(false,true)){say("Another ticket operation is active.");return;}
        final TicketProfileGate481.Attempt testAttempt;try{testAttempt=TicketProfileGate481.begin(config,scope,printer,s);}catch(Exception e){TicketTransport.BUSY.set(false);say("Could not record diagnostic attempt. Nothing sent.");return;}
        TicketTransport op=new TicketTransport();operation=op;TicketAwake481.start(this);op.configure(s.layout.profile,()->bound(printer),(a,b,c)->runOnUiThread(()->{if(!isFinishing()&&!isDestroyed())status.setText(TicketTransport.progressText(a,b,c));}));long started=System.currentTimeMillis();say("Sending one diagnostic pattern. Inspect paper after completion.");
        io.execute(()->{String outcome="failed_before_send";try{if(!bound(printer))throw new IllegalStateException("Context changed");BluetoothManager m=getSystemService(BluetoothManager.class);op.connect(m==null?null:m.getAdapter(),printer);if(!bound(printer))throw new IllegalStateException("Context changed");op.send(s.bytes());outcome="sent_unconfirmed";say("Test sent, physical output UNCONFIRMED. Compare paper with preview; do not hand out test QR.");}catch(Exception e){outcome=op.writeAttempted()?"outcome_unknown":"failed_before_send";say(op.writeAttempted()?"Test outcome UNKNOWN. Inspect paper before repeating.":"Test not sent. Check printer and permissions.");}finally{TicketPrintReport48.record(this,scope,s,outcome,started,op);final boolean sent="sent_unconfirmed".equals(outcome);op.close();if(operation==op)operation=null;TicketTransport.BUSY.set(false);TicketAwake481.end(this);if(testAttempt!=null)runOnUiThread(()->{if(!sent||!bound(printer)){TicketProfileGate481.observe(config,testAttempt,false);return;}new android.app.AlertDialog.Builder(this).setTitle("Inspect diagnostic paper").setMessage("Confirm ONLY if header, entire raster, QR and footer are complete AND scanned QR content is exactly https://example.invalid/lensdrop-printer-test (do not visit). No guest entitlement. Failed or unobserved attempts reset this profile streak.").setNegativeButton("Failed / not checked",(x,n)->say("Qualification reset: "+TicketProfileGate481.observe(config,testAttempt,false)+" / 20")).setPositiveButton("Complete + QR matches",(x,n)->{int count=TicketProfileGate481.observe(config,testAttempt,bound(printer));say("Operator-confirmed tests: "+count+" / 20 for this printer, size and renderer. Save the desired layout to request the profile on future previews.");}).setOnCancelListener(x->TicketProfileGate481.observe(config,testAttempt,false)).show();});}});
    }
    @Override protected void onResume(){super.onResume();foreground=true;}
    @Override protected void onPause(){foreground=false;TicketTransport op=operation;if(op!=null)op.cancel();super.onPause();}
    @Override public void onTrimMemory(int level){super.onTrimMemory(level);TicketArtwork.trimCache();}
    @Override protected void onDestroy(){TicketArtwork.trimCache();TicketTransport op=operation;if(op!=null)op.cancel();io.shutdown();super.onDestroy();}
}
