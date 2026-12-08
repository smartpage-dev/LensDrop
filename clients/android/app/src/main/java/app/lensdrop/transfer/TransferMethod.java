package app.lensdrop.transfer;
/** Selector is UI/source policy only: never resets any photo, QR or print ledger. */
final class TransferMethod {
    static final String WATCH="watch_folder",CAMERA="camera_ftps",BOTH="both";
    static String normalized(String mode){return CAMERA.equals(mode)||BOTH.equals(mode)?mode:WATCH;}
    static boolean watch(String mode){return !CAMERA.equals(normalized(mode));}
    static boolean inbox(String mode){return !WATCH.equals(normalized(mode));}
    static int index(String mode){return CAMERA.equals(mode)?1:BOTH.equals(mode)?2:0;}
    static String fromIndex(int i){return i==1?CAMERA:i==2?BOTH:WATCH;}
    private TransferMethod(){}
}
