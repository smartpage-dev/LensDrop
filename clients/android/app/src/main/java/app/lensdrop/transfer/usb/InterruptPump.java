package app.lensdrop.transfer.usb;

import java.io.IOException;
import java.util.concurrent.TimeoutException;

/** Single outstanding interrupt request. Link.await returns bytes only after the exact
 * request has been returned by the platform. Timeouts are NOT completions. */
final class InterruptPump implements AutoCloseable {
    interface Link {
        boolean queue()throws IOException;
        byte[] await(int timeoutMs)throws IOException,TimeoutException;
        void cancel()throws IOException;
        void close();
    }
    private final Link link;
    private boolean pending,uncertain,closed;
    InterruptPump(Link link){this.link=link;}
    boolean uncertain(){return uncertain;}
    boolean quiescent(){return !pending&&!uncertain&&!closed;}
    private void usable()throws IOException{if(closed||uncertain)throw new IOException("Interrupt ownership uncertain or closed; reconnect physically");}
    private PtpWire.Event completed(byte[] bytes,boolean cancelling)throws IOException{
        // Link guarantees exact request completion (even if the event data is invalid).
        pending=false;
        if(bytes==null){uncertain=true;throw new IOException("Missing interrupt completion data");}
        if(cancelling&&bytes.length==0)return null;
        return PtpWire.event(bytes);
    }
    PtpWire.Event poll(int timeout)throws IOException{
        usable();
        if(!pending){
            uncertain=true;boolean queued=link.queue();uncertain=false;
            if(!queued)throw new IOException("Interrupt request queue failed");pending=true;
        }
        byte[] bytes;
        try{bytes=link.await(timeout);}catch(TimeoutException e){return null;}catch(IOException|RuntimeException e){uncertain=true;throw e;}
        return completed(bytes,false);
    }
    PtpWire.Event quiesce()throws IOException{
        usable();if(!pending)return null;
        // Even a failed cancellation may mean the completion already won the race.
        uncertain=true;link.cancel();
        byte[] bytes;try{bytes=link.await(1000);}catch(TimeoutException e){throw new IOException("Interrupt cancellation timeout; reconnect and reconcile SD",e);}
        uncertain=false;return completed(bytes,true);
    }
    @Override public void close()throws IOException{
        if(closed)return;
        try{if(uncertain)throw new IOException("Interrupt ownership uncertain; reconnect physically");if(quiesce()!=null)throw new IOException("Event arrived while aborting; reconcile SD");}
        finally{closed=true;try{link.close();}catch(RuntimeException e){uncertain=true;throw e;}}
    }
}
