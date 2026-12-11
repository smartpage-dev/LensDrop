package app.lensdrop.transfer;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.bluetooth.BluetoothManager;
import android.content.pm.PackageManager;
import android.os.Build;
import org.json.JSONObject;
import java.util.UUID;
import java.util.concurrent.*;
import java.util.function.*;

/** Same manual, immutable ticket ledger and secure SPP transport as TicketActivity.
 * Printer must already be configured; no new permission UI or activity switch during capture. */
final class UsbInlineTicket {
    private final Activity host;private final String scope;private final Config config;
    private final BooleanSupplier current,safe;private final Consumer<String> status;
    private final ExecutorService io=Executors.newSingleThreadExecutor();
    private volatile TicketTransport operation;
    UsbInlineTicket(Activity host,String scope,BooleanSupplier current,BooleanSupplier safe,Consumer<String> status){this.host=host;this.scope=scope;this.current=current;this.safe=safe;this.status=status;config=new Config(host);}
    private boolean allowed(){return Build.VERSION.SDK_INT<31||(host.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT)==PackageManager.PERMISSION_GRANTED&&host.checkSelfPermission(Manifest.permission.BLUETOOTH_SCAN)==PackageManager.PERMISSION_GRANTED);}
    private boolean bound(String printer){return current.getAsBoolean()&&safe.getAsBoolean()&&allowed()&&scope.equals(config.get("scope"))&&printer.equals(config.get("ticket_printer"));}
    void confirm(JSONObject link)throws Exception {
        if(!allowed()||config.get("ticket_printer").isEmpty()){status.accept("Set up and authorize your paired QR ticket printer in Support before shooting.");return;}
        String printer=TicketProtocol.printer(config.get("ticket_printer")),label=link.getString("label"),delivery=link.getString("id"),url=TicketProtocol.guestUrl(scope.split("\\|",-1)[0],link.getString("guest_path")),id=UUID.randomUUID().toString();TicketProtocol.packet(scope,id,delivery,label,url);
        if(!bound(printer)||TicketTransport.BUSY.get()){status.accept("Ticket not ready: check printer / cooling / active operation.");return;}
        new AlertDialog.Builder(host).setTitle("Print ONE QR ticket · "+label).setMessage("Printer: "+config.get("ticket_printer_name")+"\nPrivate guest URL:\n"+url+"\nCheck paper and scan the printed link. Saved link availability may change. No automatic retry; inspect the previous paper before reprinting.").setPositiveButton("Print ONE",(d,n)->send(id,delivery,label,url,printer)).setNegativeButton("Cancel",null).show();
    }
    private void send(String id,String delivery,String label,String url,String printer){
        if(io.isShutdown()||!bound(printer)||!TicketTransport.BUSY.compareAndSet(false,true)){status.accept("Ticket not started. No automatic retry.");return;}
        TicketTransport op=new TicketTransport();operation=op;status.accept("Printing selected QR ticket…");io.execute(()->{boolean claimed=false;try(QueueDb q=new QueueDb(host)){
            TicketLedger ledger=new TicketLedger(q);ledger.recover();if(!bound(printer))throw new IllegalStateException("Ticket context changed");ledger.create(scope,id,delivery,label,url,printer,null);claimed=ledger.claim(scope,id);if(!claimed)throw new IllegalStateException("Ticket already attempted");if(!bound(printer))throw new IllegalStateException("Ticket context changed");BluetoothManager manager=host.getSystemService(BluetoothManager.class);op.connect(manager==null?null:manager.getAdapter(),printer);if(!bound(printer))throw new IllegalStateException("Ticket context changed");op.send(TicketProtocol.packet(scope,id,delivery,label,url));ledger.end(scope,id,"sent_unconfirmed",null);post("Ticket sent · physical output unconfirmed. Scan paper before handing to guest.");
        }catch(Exception e){if(claimed)try(QueueDb q=new QueueDb(host)){new TicketLedger(q).end(scope,id,op.writeAttempted()?"outcome_unknown":"failed_before_send",op.writeAttempted()?"connection_interrupted":"connect_or_permission");}catch(Exception ignored){}post(op.writeAttempted()?"Ticket outcome UNKNOWN. Check paper before any reprint.":"Ticket not sent. Check printer and history before retry.");}finally{op.close();if(operation==op)operation=null;TicketTransport.BUSY.set(false);}});
    }
    private void post(String text){host.runOnUiThread(()->{if(current.getAsBoolean())status.accept(text);});}
    void pause(){TicketTransport op=operation;if(op!=null)op.cancel();}
    void close(){pause();io.shutdown();}
}
