package app.lensdrop.transfer;
/** Pure queue projection: receipt is not guest membership or publication. */
final class TransferState {
    static boolean bound(String scope,String iv,String savedScope,String savedIv){return scope!=null&&!scope.isEmpty()&&iv!=null&&!iv.isEmpty()&&scope.equals(savedScope)&&iv.equals(savedIv);}
    static boolean recoveryAllowed(boolean legacyActive,boolean usbRequested){return legacyActive||usbRequested;}
    static String classify(String state,boolean early,boolean verified,boolean groupPending,boolean parked){
        if("retired_local".equals(state)||"skipped".equals(state)||"CANCELLED".equals(state))return "Excluded";
        if(parked||"blocked".equals(state)||"BLOCKED".equals(state))return "Attention";
        if("uploaded".equals(state)||"UPLOADED".equals(state)){if(early&&!verified)return "QR verification";if(groupPending)return "Guest membership";return "Uploaded";}
        if("usb_preparing".equals(state)||"Preparing".equals(state))return "Preparing";
        if("LOCAL_ONLY".equals(state)||"candidate".equals(state))return "Local only";
        if("retry".equals(state)||"RETRY".equals(state))return "Retry waiting";
        if("uploading".equals(state))return "Uploading";
        if("DISPATCHED".equals(state))return "Dispatch retained";
        if("queued".equals(state)||"QUEUED".equals(state))return "Queued";
        return "Attention";
    }
    static boolean pending(String s){return !"Uploaded".equals(s)&&!"Excluded".equals(s)&&!"Local only".equals(s);}
    private TransferState(){}
}
