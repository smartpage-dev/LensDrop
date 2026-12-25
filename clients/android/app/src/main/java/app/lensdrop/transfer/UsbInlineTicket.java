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
    private final Activity host;private final String scope,base,secret,iv;private final Config config;
    private final BooleanSupplier current,safe;private final Consumer<String> status;
    private final ExecutorService io=Executors.newSingleThreadExecutor();
    private volatile TicketTransport operation;
    private static final class FailedConnection {
        final String id,delivery,label,url,printer; final TicketArtwork.Prepared prepared;
        FailedConnection(String id,String delivery,String label,String url,String printer,TicketArtwork.Prepared prepared){this.id=id;this.delivery=delivery;this.label=label;this.url=url;this.printer=printer;this.prepared=prepared;}
    }
    private volatile FailedConnection failedConnection;
    private final java.util.concurrent.atomic.AtomicBoolean previewing=new java.util.concurrent.atomic.AtomicBoolean();
    UsbInlineTicket(Activity host,String scope,BooleanSupplier current,BooleanSupplier safe,Consumer<String> status){this.host=host;this.scope=scope;this.current=current;this.safe=safe;this.status=status;config=new Config(host);base=config.get("base");secret=config.get("secret");iv=config.get("iv");}
    private void trace(Flow stage,long detail){UsbDiagnostics.flow(host,scope,stage,0,detail);}
    private boolean allowed(){return Build.VERSION.SDK_INT<31||(host.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT)==PackageManager.PERMISSION_GRANTED&&host.checkSelfPermission(Manifest.permission.BLUETOOTH_SCAN)==PackageManager.PERMISSION_GRANTED);}
    private boolean bound(String printer){return current.getAsBoolean()&&safe.getAsBoolean()&&allowed()&&scope.equals(config.get("scope"))&&printer.equals(config.get("ticket_printer"));}
    private boolean sendBound(String printer){return !host.isFinishing()&&!host.isDestroyed()&&safe.getAsBoolean()&&allowed()&&scope.equals(config.get("scope"))&&printer.equals(config.get("ticket_printer"))&&base.equals(config.get("base"))&&secret.equals(config.get("secret"))&&iv.equals(config.get("iv"));}
    boolean sending(){return operation!=null;}
    void confirm(JSONObject link)throws Exception {
        trace(Flow.TICKET_PREVIEW,0);
        if(!allowed()||config.get("ticket_printer").isEmpty()){trace(Flow.TICKET_REJECTED,1);status.accept("Set up and authorize your paired QR ticket printer in Support before shooting.");return;}
        String printer=TicketProtocol.printer(config.get("ticket_printer")),label=link.getString("label"),delivery=link.getString("id"),url=TicketProtocol.guestUrl(scope.split("\\|",-1)[0],link.getString("guest_path")),id=UUID.randomUUID().toString();TicketProtocol.packet(scope,id,delivery,label,url);
        if(!bound(printer)||TicketTransport.BUSY.get()){trace(Flow.TICKET_REJECTED,2);status.accept("Ticket not ready: check printer / cooling / active operation.");return;}
        if(io.isShutdown()||!previewing.compareAndSet(false,true)){status.accept("Ticket preview already preparing.");return;}
        final String note="Printer: "+config.get("ticket_printer_name")+"\nPrivate guest URL:\n"+url+"\nPhotos and QR registration may still be pending. Check paper and scan the printed link. Saved link availability may change. No automatic retry; inspect the previous paper before reprinting.";
        status.accept("Preparing pinned ticket preview…");
        try{io.execute(()->{try(QueueDb q=new QueueDb(host)){
            TicketArtwork.Prepared prepared=TicketArtwork.prepare(host,q,scope,id,delivery,label,url,()->bound(printer));
            host.runOnUiThread(()->{if(!bound(printer)||host.isFinishing()||host.isDestroyed()){previewing.set(false);return;}
                AlertDialog d=new AlertDialog.Builder(host).setTitle("Print ONE QR ticket · "+label).setView(TicketArtwork.confirmView(host,prepared,note)).setPositiveButton(prepared.note.startsWith("Photo unavailable")?"Print QR ONLY":"Print ONE",(x,n)->send(id,delivery,label,url,printer,prepared)).setNegativeButton("Cancel",(x,n)->trace(Flow.TICKET_CANCELLED,0)).setOnCancelListener(x->trace(Flow.TICKET_CANCELLED,0)).create();d.setOnDismissListener(x->previewing.set(false));d.show();});
        }catch(Exception e){previewing.set(false);post("Ticket layout unavailable. Check saved layout / event in QR Ticket Designer.");}});}catch(RejectedExecutionException e){previewing.set(false);throw e;}
    }
    void preparePrinter(){
        String printer=config.get("ticket_printer");
        if(printer.isEmpty()||!bound(printer)||io.isShutdown()||!TicketTransport.BUSY.compareAndSet(false,true)){status.accept("Printer: select paired printer, grant permission and wait for any active print.");return;}
        TicketTransport op=new TicketTransport();operation=op;op.configure(TicketWirePacing.Profile.SAFE,()->bound(printer),(a,b,c)->{});
        status.accept("Printer: checking selected Bluetooth connection (NO PRINT)…");
        try{io.execute(()->{boolean connected=false;try{BluetoothManager manager=host.getSystemService(BluetoothManager.class);op.connect(manager==null?null:manager.getAdapter(),printer);connected=true;post("Printer: ready at connection check. No bytes sent; connection closed. Confirm a ticket to print.");}catch(Exception e){post("Printer: "+op.connectReason.name()+". "+TicketConnection491.guidance(op.connectReason)+" No bytes sent.");}finally{TicketPrintReport48.recordProbe(host,scope,op,connected);op.close();if(operation==op)operation=null;TicketTransport.BUSY.set(false);}});}catch(RejectedExecutionException e){op.close();operation=null;TicketTransport.BUSY.set(false);}
    }
    private boolean retryRow(QueueDb q,FailedConnection f)throws Exception{
        JSONObject prior=new TicketLedger(q).get(scope,f.id);
        return prior!=null&&"failed_before_send".equals(prior.optString("state"))&&f.delivery.equals(prior.optString("delivery_id"))&&f.url.equals(prior.optString("guest_url"))&&f.printer.equals(prior.optString("printer"))&&f.label.equals(prior.optString("label"));
    }
    void retryFailed(){
        final FailedConnection f=failedConnection;
        if(f==null){status.accept("Printer: no retryable connection failure in this workspace. Use Ticket history for an explicit reprint.");return;}
        if(!bound(f.printer)||!f.prepared.credentials(config)||TicketTransport.BUSY.get()||io.isShutdown()||!previewing.compareAndSet(false,true)){status.accept("Printer: retry not ready; check selected printer, permissions and event.");return;}
        try{io.execute(()->{try(QueueDb q=new QueueDb(host)){
            if(!retryRow(q,f))throw new IllegalStateException("Retry source changed");f.prepared.recheck(q,scope,f.delivery,f.url);
            String next=UUID.randomUUID().toString();TicketArtwork.Prepared prepared=f.prepared.reissue(scope,next,config);
            host.runOnUiThread(()->{if(failedConnection!=f||!bound(f.printer)||host.isFinishing()||host.isDestroyed()){previewing.set(false);return;}
                trace(Flow.TICKET_PREVIEW,0);AlertDialog dialog=new AlertDialog.Builder(host).setTitle("Retry ONE unsent ticket · "+f.label).setView(TicketArtwork.confirmView(host,prepared,"Previous connection failed before any write. Same pinned guest and artwork; new ticket attempt. Inspect paper first. No automatic retry.")).setPositiveButton("Confirm ONE retry",(d,n)->send(next,f.delivery,f.label,f.url,f.printer,prepared,f)).setNegativeButton("Cancel",(d,n)->trace(Flow.TICKET_CANCELLED,0)).create();dialog.setOnDismissListener(d->previewing.set(false));dialog.show();});
        }catch(Exception e){previewing.set(false);post("Printer: retry blocked. Saved guest/photo changed; reopen its ticket history.");}});}catch(RejectedExecutionException e){previewing.set(false);}
    }
    private void send(String id,String delivery,String label,String url,String printer,TicketArtwork.Prepared prepared){send(id,delivery,label,url,printer,prepared,null);}
    private void send(String id,String delivery,String label,String url,String printer,TicketArtwork.Prepared prepared,FailedConnection retry){
        trace(Flow.TICKET_REQUEST,0);
        if(io.isShutdown()||!bound(printer)||!TicketTransport.BUSY.compareAndSet(false,true)){trace(Flow.TICKET_REJECTED,2);status.accept("Ticket not started. No automatic retry.");return;}
        if(retry!=null&&failedConnection!=retry){TicketTransport.BUSY.set(false);status.accept("Printer: retry no longer current.");return;}
        failedConnection=null;TicketTransport op=new TicketTransport();op.previewTiming=prepared.timing;operation=op;TicketAwake481.start(host);op.configure(prepared.profile,()->sendBound(printer)&&prepared.credentials(config),(a,b,c)->post(TicketTransport.progressText(a,b,c)));final long started=System.currentTimeMillis();status.accept("Printing selected QR ticket…");io.execute(()->{boolean claimed=false;int phase=1;String outcome="failed_before_send";try(QueueDb q=new QueueDb(host)){
            TicketLedger ledger=new TicketLedger(q);ledger.recover();phase=3;if(!sendBound(printer))throw new IllegalStateException("Ticket context changed");phase=1;prepared.recheck(q,scope,delivery,url);if(retry==null)ledger.create(scope,id,delivery,label,url,printer,null,prepared.profile.name());else{if(!retryRow(q,retry))throw new IllegalStateException("Retry source changed");ledger.create(scope,id,delivery,label,url,printer,retry.id,prepared.profile.name());}trace(Flow.TICKET_LEDGER_SAVED,0);claimed=ledger.claim(scope,id);if(!claimed)throw new IllegalStateException("Ticket already attempted");phase=3;if(!sendBound(printer))throw new IllegalStateException("Ticket context changed");phase=2;trace(Flow.TICKET_CONNECT,0);BluetoothManager manager=host.getSystemService(BluetoothManager.class);op.connect(manager==null?null:manager.getAdapter(),printer);trace(Flow.TICKET_CONNECTED,0);phase=3;if(!sendBound(printer))throw new IllegalStateException("Ticket context changed");prepared.recheck(q,scope,delivery,url);if(prepared.profile!=TicketWirePacing.Profile.SAFE&&TicketProfileGate481.selected(config,scope,printer,prepared.snapshot)!=prepared.profile)throw new IllegalStateException("Printer qualification changed; reopen preview");if(!sendBound(printer))throw new IllegalStateException("Ticket context changed");trace(Flow.TICKET_WRITE,0);op.send(prepared.packet());ledger.end(scope,id,"sent_unconfirmed",null);outcome="sent_unconfirmed";trace(Flow.TICKET_SENT,0);post("Ticket sent · physical output unconfirmed. Scan paper before handing to guest.");
        }catch(Exception e){outcome=op.writeAttempted()?"outcome_unknown":"failed_before_send";trace(op.writeAttempted()?Flow.TICKET_UNKNOWN:Flow.TICKET_FAILED_BEFORE_SEND,phase);boolean recorded=false;if(claimed)try(QueueDb q=new QueueDb(host)){TicketLedger ledger=new TicketLedger(q);ledger.end(scope,id,op.writeAttempted()?"outcome_unknown":"failed_before_send",op.writeAttempted()?"connection_interrupted":phase==2?op.connectReason.name().toLowerCase(java.util.Locale.ROOT):"connect_or_permission");JSONObject row=ledger.get(scope,id);recorded=row!=null&&"failed_before_send".equals(row.optString("state"));}catch(Exception ignored){}
            if(phase==2&&!host.isDestroyed()&&!host.isFinishing()&&TicketConnection491.retryAllowed(claimed,recorded,op.writeAttempted(),op.stats.bytes,op.connectReason))failedConnection=new FailedConnection(id,delivery,label,url,printer,prepared);
            post(phase==1?"Ticket not sent: saved guest link or ticket ledger changed. Reopen the same photo/group and inspect status.":op.writeAttempted()?"Ticket outcome UNKNOWN. Check paper before any reprint.":"Printer: not sent · "+op.connectReason.name()+". "+TicketConnection491.guidance(op.connectReason)+(failedConnection!=null?" Use Settings > Retry last unsent ticket (same guest).":" Check history before retry."));}finally{if(!"sent_unconfirmed".equals(outcome)&&prepared.profile!=TicketWirePacing.Profile.SAFE)TicketProfileGate481.invalidate(config,scope,printer,prepared.snapshot);TicketPrintReport48.record(host,scope,prepared.snapshot,outcome,started,op);op.close();if(operation==op)operation=null;TicketTransport.BUSY.set(false);TicketAwake481.end(host);}});
    }
    private void post(String text){host.runOnUiThread(()->{if(!host.isDestroyed()&&!host.isFinishing()&&scope.equals(config.get("scope")))status.accept(text);});}
    void pause(){TicketTransport op=operation;if(op!=null)op.cancel();}
    void close(){pause();failedConnection=null;TicketArtwork.trimCache();io.shutdown();}
}
