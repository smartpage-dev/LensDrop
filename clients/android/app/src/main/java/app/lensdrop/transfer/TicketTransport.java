package app.lensdrop.transfer;

import android.annotation.SuppressLint;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothSocket;
import java.io.IOException;
import java.io.InterruptedIOException;
import java.io.OutputStream;
import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.BooleanSupplier;
import android.os.SystemClock;

/** One foreground, manually initiated operation; secure SPP only. No BLE, discovery,
 * automatic reconnect, retry, raw settings or print-completion inference. Permissions checked by UI. */
@SuppressLint("MissingPermission")
final class TicketTransport implements AutoCloseable {
    static final AtomicBoolean BUSY=new AtomicBoolean(false);
    static final UUID SPP=UUID.fromString("00001101-0000-1000-8000-00805f9b34fb");
    private final AtomicBoolean cancelled=new AtomicBoolean(false);
    private final ScheduledExecutorService timer=Executors.newSingleThreadScheduledExecutor();
    private BluetoothSocket socket;
    private volatile boolean writeAttempted;
    final TicketWirePacing.Stats stats=new TicketWirePacing.Stats();
    TicketRasterCache491.Timing previewTiming=new TicketRasterCache491.Timing();
    long connectMs; TicketConnection491.Stage connectStage=TicketConnection491.Stage.NOT_STARTED; TicketConnection491.Reason connectReason=TicketConnection491.Reason.NONE;
    private final AtomicBoolean connectTimedOut=new AtomicBoolean(false);
    private TicketWirePacing.Profile profile=TicketWirePacing.Profile.SAFE;
    private BooleanSupplier authorized=()->true;
    private TicketWirePacing.Progress progress=(a,b,c)->{};
    private long lastProgress;private String lastPhase="";
    void configure(TicketWirePacing.Profile p,BooleanSupplier guard,TicketWirePacing.Progress listener){profile=p;authorized=guard;progress=listener;}
    String profile(){return profile.name();}
    private void notifyProgress(int bytes,int total,String phase){long now=SystemClock.elapsedRealtime();if(!phase.equals(lastPhase)||now-lastProgress>=250||bytes==total){lastProgress=now;lastPhase=phase;progress.update(bytes,total,phase);}}
    static String progressText(int bytes,int total,String phase){return "Printer: "+phase+" · "+bytes+" / "+total+" bytes handed to Bluetooth. Paper unconfirmed.";}

    boolean writeAttempted(){return writeAttempted;}
    private void check()throws InterruptedIOException{if(cancelled.get()||Thread.currentThread().isInterrupted()||!authorized.getAsBoolean())throw new InterruptedIOException("ticket_cancelled");}
    private synchronized void attach(BluetoothSocket next)throws IOException{
        if(cancelled.get()){next.close();throw new InterruptedIOException("ticket_cancelled");}socket=next;
    }
    void connect(BluetoothAdapter adapter,String address)throws Exception{
        long began=SystemClock.elapsedRealtime();ScheduledFuture<?> deadline=null;
        try{
            connectStage=TicketConnection491.Stage.VALIDATE;TicketProtocol.printer(address);check();
            connectStage=TicketConnection491.Stage.ADAPTER;
            if(adapter==null||!adapter.isEnabled()){connectReason=TicketConnection491.Reason.BLUETOOTH_UNAVAILABLE;throw new IOException("bluetooth_unavailable");}
            adapter.cancelDiscovery();connectStage=TicketConnection491.Stage.BOND;
            BluetoothDevice device=adapter.getRemoteDevice(address);
            if(device.getBondState()!=BluetoothDevice.BOND_BONDED){connectReason=TicketConnection491.Reason.NOT_PAIRED;throw new IOException("printer_not_paired");}
            connectStage=TicketConnection491.Stage.SOCKET;
            BluetoothSocket s=device.createRfcommSocketToServiceRecord(SPP);attach(s);
            connectStage=TicketConnection491.Stage.CONNECT;notifyProgress(0,0,"connecting (no bytes sent)");
            deadline=timer.schedule(()->{connectTimedOut.set(true);cancel();},12,TimeUnit.SECONDS);
            check();s.connect();check();connectStage=TicketConnection491.Stage.CONNECTED;
        }catch(Exception e){
            if(connectTimedOut.get())connectReason=TicketConnection491.Reason.CONNECT_TIMEOUT;
            else if(cancelled.get()||e instanceof InterruptedIOException)connectReason=TicketConnection491.Reason.CANCELLED;
            else if(e instanceof SecurityException)connectReason=TicketConnection491.Reason.PERMISSION;
            else if(e instanceof IllegalArgumentException)connectReason=TicketConnection491.Reason.BAD_ADDRESS;
            else if(connectReason==TicketConnection491.Reason.NONE)connectReason=e instanceof IOException?(connectStage==TicketConnection491.Stage.SOCKET?TicketConnection491.Reason.SOCKET_IO:connectStage==TicketConnection491.Stage.CONNECT?TicketConnection491.Reason.CONNECT_IO:TicketConnection491.Reason.OTHER):TicketConnection491.Reason.OTHER;
            throw e;
        }finally{connectMs=SystemClock.elapsedRealtime()-began;if(deadline!=null)deadline.cancel(false);}
    }
    void send(byte[] packet)throws Exception{
        if(packet==null||packet.length==0||packet.length>TicketPacket48.MAX_PACKET)throw new IllegalArgumentException("ticket_size");
        BluetoothSocket s;synchronized(this){s=socket;}
        if(s==null||!s.isConnected())throw new IOException("printer_not_connected");
        TicketWirePacing.Plan pacing=TicketWirePacing.plan(packet,TicketProtocol.CHUNK_BYTES,TicketProtocol.CHUNK_DELAY_MS,profile);
        ScheduledFuture<?> deadline=timer.schedule(this::cancel,pacing.timeoutSeconds,TimeUnit.SECONDS);
        try{
            check();OutputStream out=s.getOutputStream();
            TicketOverlap481.GENERATION.incrementAndGet();TicketOverlap481.WRITING.set(true);
            TicketWirePacing.write(out,packet,pacing,this::check,()->writeAttempted=true,Thread::sleep,stats,this::notifyProgress);
        }finally{TicketOverlap481.WRITING.set(false);deadline.cancel(false);}
    }
    void cancel(){cancelled.set(true);BluetoothSocket s;synchronized(this){s=socket;socket=null;}if(s!=null)try{s.close();}catch(IOException ignored){}}
    @Override public void close(){cancel();timer.shutdownNow();}
}
