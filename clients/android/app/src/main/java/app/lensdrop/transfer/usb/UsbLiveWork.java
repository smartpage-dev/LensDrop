package app.lensdrop.transfer.usb;

/** Local media policy only. The PTP session and its exclusive USB worker are unchanged. */
final class UsbLiveWork {
    static final long QUIET_MS=1000;
    // One other writer may have started just before our check. Reserve a full bounded JPEG and metadata.
    static final long WRITE_RESERVE=CopyVerifier.LIMIT+8192L;
    private UsbLiveWork(){}
    static boolean allowed(boolean foreground,boolean dead,boolean sameScope,boolean busy,boolean acquiring,
                           boolean armed,boolean drain,boolean abort,boolean closing,int pending,
                           boolean permissionOrReconnect,boolean otherOwner,long cameraChanged,long now){
        if(!foreground||dead||!sameScope||permissionOrReconnect||otherOwner||closing)return false;
        if(!acquiring)return !busy;
        return armed&&!drain&&!abort&&pending==0&&now>=cameraChanged&&now-cameraChanged>=QUIET_MS;
    }
    static boolean fits(long used,long budget,long free,long incoming,long concurrentReserve){
        return used>=0&&incoming>=0&&concurrentReserve>=0&&incoming<=budget&&concurrentReserve<=budget-incoming
            &&used<=budget-incoming-concurrentReserve&&free>=incoming+concurrentReserve+CopyVerifier.RESERVE;
    }
}
