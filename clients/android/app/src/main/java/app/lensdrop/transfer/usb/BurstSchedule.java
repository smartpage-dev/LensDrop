package app.lensdrop.transfer.usb;

/** Timing policy only: never owns a USB request. All operations remain on one worker. */
final class BurstSchedule {
    static final int COLLECT_MS=180, COLLECT_LIMIT=16, POLL_MS=80, IDLE_POLL_MS=250, PREFLIGHT=4;
    static final long STOP_QUIET_MS=2000, STOP_CAP_MS=300000;
    private final long stopQuietMs;
    BurstSchedule(){this(STOP_QUIET_MS);}
    BurstSchedule(long stopQuietMs){if(stopQuietMs!=2000&&stopQuietMs!=5000&&stopQuietMs!=10000)throw new IllegalArgumentException("Drain quiet interval");this.stopQuietMs=stopQuietMs;}
    long quietMs(){return stopQuietMs;}
    private long collectAt=-1,stopAt=-1,quietAt=-1;private int collected;private boolean quietPoll;
    void startCollect(long now){if(collectAt<0){collectAt=now;collected=0;quietPoll=false;}}
    void observed(long now,boolean object){if(collectAt>=0)collected++;if(object&&stopAt>=0)quietAt=-1;}
    boolean service(long now,boolean pending){return pending&&collectAt>=0&&(quietPoll||collected>=COLLECT_LIMIT||now-collectAt>=COLLECT_MS);}
    int pollMs(boolean pending){return pending?POLL_MS:IDLE_POLL_MS;}
    void pollTimeout(){if(collectAt>=0)quietPoll=true;}
    void afterService(){collectAt=-1;collected=0;quietPoll=false;quietAt=-1;}
    boolean stopping(){return stopAt>=0;}
    boolean beginStop(long now){if(stopping())return false;stopAt=now;quietAt=-1;return true;}
    boolean capReached(long now){return stopping()&&now-stopAt>=STOP_CAP_MS;}
    // Only time spent with no known pending handles counts as quiet. The caller
    // must still inspect a raced interrupt completion before declaring END.
    boolean quiet(long now,boolean pending){if(!stopping()||pending){quietAt=-1;return false;}if(quietAt<0)quietAt=now;return now-quietAt>=stopQuietMs;}
    static int remainingDelay(int delay,long firstReadAt,long now){if(firstReadAt<0||now<firstReadAt)return delay;return (int)Math.max(0,delay-Math.min(delay,now-firstReadAt));}
}
