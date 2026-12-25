package app.lensdrop.transfer;
import android.app.Activity;
import android.view.WindowManager;
/** Window flag only, no wake lock or background service. Must be invoked on UI thread. */
final class TicketAwake481 {
    static void start(Activity a){a.getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);}
    static void end(Activity a){a.runOnUiThread(()->{if(!a.isDestroyed()&&!TicketTransport.BUSY.get()&&(!(a instanceof app.lensdrop.transfer.usb.UsbDeskActivity)||!((app.lensdrop.transfer.usb.UsbDeskActivity)a).keepAwakeForCamera()))a.getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);});}
    private TicketAwake481(){}
}
