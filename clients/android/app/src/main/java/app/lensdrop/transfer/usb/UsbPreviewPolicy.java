package app.lensdrop.transfer.usb;

/** Lightweight, local-only display cadence. Deliberately independent of transfer ownership and camera backlog. */
final class UsbPreviewPolicy {
    static final int MAX_PENDING=3;
    static final long REFILL_MS=250, RETRY_MS=3000, COMMIT_MS=150, WARM_MS=6000;
    static long refreshDelay(long now,long last,boolean thumbnails,boolean saved){long gap=thumbnails?(saved?COMMIT_MS:2000):WARM_MS;return now<last?gap:Math.max(0,gap-(now-last));}
    static boolean refreshDue(long now,long last,boolean thumbnails,boolean saved){return now>=last&&refreshDelay(now,last,thumbnails,saved)==0;}
    static int offset(int current,int direction){return (int)Math.max(0,Math.min(Integer.MAX_VALUE,(long)current+direction));}
    static int clampChoice(int n,int count){return n>=0&&n<count?n:0;}
    static boolean decodeAllowed(boolean lowMemory,long heapHeadroom){return !lowMemory&&heapHeadroom>=32L*1024*1024;}
    private UsbPreviewPolicy(){}
}
