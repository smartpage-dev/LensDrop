package app.lensdrop.transfer.usb;

/** Lightweight, local-only display cadence. Deliberately independent of transfer ownership and camera backlog. */
final class UsbPreviewPolicy {
    static final int MAX_PENDING=3;
    static final long REFILL_MS=250, RETRY_MS=3000;
    static boolean refreshDue(long now,long last,boolean thumbnails,boolean saved){long gap=thumbnails?(saved?1000:2000):6000;return now>=last&&now-last>=gap;}
    static boolean decodeAllowed(boolean lowMemory,long heapHeadroom){return !lowMemory&&heapHeadroom>=32L*1024*1024;}
    private UsbPreviewPolicy(){}
}
