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
        LinearLayout page=LuceUi.screen(this,"QR Ticket Designer","Edit paper only. Guest QR, reference identity and ticket history remain unchanged.",true);status=LuceUi.notice(this,page,"Sample QR is not scannable. Pair your printer in QR ticket settings before a physical diagnostic.");
        if(scope.isEmpty()){status.setText("Pair an event first.");return;}
        LuceUi.action(this,page,"Edit / preview / test ticket layout",true,this::edit);
        LuceUi.action(this,page,"STOP test transmission",false,()->{TicketTransport op=operation;if(op!=null)op.cancel();say("Stop requested. Inspect paper before another test.");});
        LuceUi.label(this,page,"Diagnostics print a synthetic pattern and non-guest test QR. The actual photo ticket always uses the pinned guest link. Keep this page visible while sending; no automatic retry.",14,false);
        page.post(this::edit);
    }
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
        TicketTransport op=new TicketTransport();operation=op;long started=System.currentTimeMillis();say("Sending one diagnostic pattern. Inspect paper after completion.");
        io.execute(()->{String outcome="failed_before_send";try{if(!bound(printer))throw new IllegalStateException("Context changed");BluetoothManager m=getSystemService(BluetoothManager.class);op.connect(m==null?null:m.getAdapter(),printer);if(!bound(printer))throw new IllegalStateException("Context changed");op.send(s.bytes());outcome="sent_unconfirmed";say("Test sent, physical output UNCONFIRMED. Compare paper with preview; do not hand out test QR.");}catch(Exception e){outcome=op.writeAttempted()?"outcome_unknown":"failed_before_send";say(op.writeAttempted()?"Test outcome UNKNOWN. Inspect paper before repeating.":"Test not sent. Check printer and permissions.");}finally{TicketPrintReport48.record(this,scope,s,outcome,started);op.close();if(operation==op)operation=null;TicketTransport.BUSY.set(false);}});
    }
    @Override protected void onResume(){super.onResume();foreground=true;}
    @Override protected void onPause(){foreground=false;TicketTransport op=operation;if(op!=null)op.cancel();super.onPause();}
    @Override protected void onDestroy(){TicketTransport op=operation;if(op!=null)op.cancel();io.shutdown();super.onDestroy();}
}
