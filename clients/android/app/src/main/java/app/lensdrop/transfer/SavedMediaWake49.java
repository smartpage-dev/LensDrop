package app.lensdrop.transfer;
import java.util.concurrent.atomic.AtomicLong;
/** Process-local hint only; durable SQLite deadlines and transfer guards remain authoritative. */
public final class SavedMediaWake49 {
    private static final AtomicLong EPOCH=new AtomicLong();
    public static void changed(){EPOCH.incrementAndGet();}
    static long epoch(){return EPOCH.get();}
    static long idleDelay(long now,long due,long cooldown){
        // Unknown manual/output work or missed signals are rechecked within five seconds.
        long eligible=due==Long.MAX_VALUE?Long.MAX_VALUE:Math.max(due,cooldown);
        if(eligible==Long.MAX_VALUE)return 5000;
        if(eligible<=now)return 1000;
        return Math.min(5000,Math.max(500,eligible-now));
    }
    private SavedMediaWake49(){}
}
