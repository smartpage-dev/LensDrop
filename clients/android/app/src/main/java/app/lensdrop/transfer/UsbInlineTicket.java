package app.lensdrop.transfer;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.bluetooth.BluetoothManager;
import android.content.pm.PackageManager;
import android.os.Build;
import app.lensdrop.transfer.usb.UsbDiagnostics;
import app.lensdrop.transfer.usb.UsbDiagnostics.Flow;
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
    private void trace(Flow stage,long detail){UsbDiagnostics.flow(host,scope,stage,0,detail);}
    private boolean allowed(){return Build.VERSION.SDK_INT<31||(host.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT)==PackageManager.PERMISSION_GRANTED&&host.checkSelfPermission(Manifest.permission.BLUETOOTH_SCAN)==PackageManager.PERMISSION_GRANTED);}
    private boolean bound(String printer){return current.getAsBoolean()&&safe.getAsBoolean()&&allowed()&&scope.equals(config.get("scope"))&&printer.equals(config.get("ticket_printer"));}
    void confirm(JSONObject link)throws Exception {
        trace(Flow.TICKET_PREVIEW,0);
        if(!allowed()||config.get("ticket_printer").isEmpty()){trace(Flow.TICKET_REJECTED,1);status.accept("Set up and authorize your paired QR ticket printer in Support before shooting.");return;}
        String printer=TicketProtocol.printer(config.get("ticket_printer")),label=link.getString("label"),delivery=link.getString("id"),url=TicketProtocol.guestUrl(scope.split("\\|",-1)[0],link.getString("guest_path")),id=UUID.randomUUID().toString();TicketProtocol.packet(scope,id,delivery,label,url);
        if(!bound(printer)||TicketTransport.BUSY.get()){trace(Flow.TICKET_REJECTED,2);status.accept("Ticket not ready: check printer / cooling / active operation.");return;}
        new AlertDialog.Builder(host).setTitle("Print ONE QR ticket · "+label).setMessage("Printer: "+config.get("ticket_printer_name")+"\nPrivate guest URL:\n"+url+"\nPhotos and QR registration may still be pending. Check paper and scan the printed link. Saved link availability may change. No automatic retry; inspect the previous paper before reprinting.").setPositiveButton("Print ONE",(d,n)->send(id,delivery,label,url,printer)).setNegativeButton("Cancel",(d,n)->trace(Flow.TICKET_CANCELLED,0)).setOnCancelListener(d->trace(Flow.TICKET_CANCELLED,0)).show();
    }
    private void send(String id,String delivery,String label,String url,String printer){
        trace(Flow.TICKET_REQUEST,0);
        if(io.isShutdown()||!bound(printer)||!TicketTransport.BUSY.compareAndSet(false,true)){trace(Flow.TICKET_REJECTED,2);status.accept("Ticket not started. No automatic retry.");return;}
        TicketTransport op=new TicketTransport();operation=op;status.accept("Printing selected QR ticket…");io.execute(()->{boolean claimed=false;int phase=1;try(QueueDb q=new QueueDb(host)){
            TicketLedger ledger=new TicketLedger(q);ledger.recover();phase=3;if(!bound(printer))throw new IllegalStateException("Ticket context changed");phase=1;ledger.create(scope,id,delivery,label,url,printer,null);trace(Flow.TICKET_LEDGER_SAVED,0);claimed=ledger.claim(scope,id);if(!claimed)throw new IllegalStateException("Ticket already attempted");phase=3;if(!bound(printer))throw new IllegalStateException("Ticket context changed");phase=2;trace(Flow.TICKET_CONNECT,0);BluetoothManager manager=host.getSystemService(BluetoothManager.class);op.connect(manager==null?null:manager.getAdapter(),printer);trace(Flow.TICKET_CONNECTED,0);phase=3;if(!bound(printer))throw new IllegalStateException("Ticket context changed");trace(Flow.TICKET_WRITE,0);op.send(TicketProtocol.packet(scope,id,delivery,label,url));ledger.end(scope,id,"sent_unconfirmed",null);trace(Flow.TICKET_SENT,0);post("Ticket sent · physical output unconfirmed. Scan paper before handing to guest.");
        }catch(Exception e){trace(op.writeAttempted()?Flow.TICKET_UNKNOWN:Flow.TICKET_FAILED_BEFORE_SEND,phase);if(claimed)try(QueueDb q=new QueueDb(host)){new TicketLedger(q).end(scope,id,op.writeAttempted()?"outcome_unknown":"failed_before_send",op.writeAttempted()?"connection_interrupted":"connect_or_permission");}catch(Exception ignored){}post(phase==1?"Ticket not sent: saved guest link or ticket ledger changed. Reopen the same photo/group and inspect status.":op.writeAttempted()?"Ticket outcome UNKNOWN. Check paper before any reprint.":"Ticket not sent. Check printer and history before retry.");}finally{op.close();if(operation==op)operation=null;TicketTransport.BUSY.set(false);}});
    }
    private void post(String text){host.runOnUiThread(()->{if(current.getAsBoolean())status.accept(text);});}
    void pause(){TicketTransport op=operation;if(op!=null)op.cancel();}
    void close(){pause();io.shutdown();}
}
