package app.lensdrop.transfer;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;

/** Explicit, scope/credential-bound saved-media session; no camera background capture. */
public final class UsbTransferControl {
    private UsbTransferControl(){}
    static boolean requested(Config c){return TransferState.bound(c.get("scope"),c.get("iv"),c.get("usb_background_scope"),c.get("usb_background_iv"));}
    static boolean any(Config c){return TransferState.recoveryAllowed(c.active(),requested(c));}
    static void clear(Config c){c.prefs.edit().remove("usb_background_scope").remove("usb_background_iv").commit();}
    public static boolean enabled(Context c){return requested(new Config(c));}
    public static boolean resume(Activity a){Config c=new Config(a);String scope=c.get("scope");if(scope.isEmpty()||c.get("iv").isEmpty())return false;
        if(!c.prefs.edit().putString("usb_background_scope",scope).putString("usb_background_iv",c.get("iv")).putBoolean("transfer_os_timeout",false).commit())return false;
        SavedMediaWake49.changed();try{a.startForegroundService(new Intent(a,EventService.class));return true;}catch(RuntimeException e){clear(c);c.status("Android could not start saved-photo transfer; queue retained. Resume from Upload Queue.");return false;}}
    public static void open(Activity a){if(a instanceof app.lensdrop.transfer.usb.UsbDeskActivity)TransferQueueActivity.showInline(a);else a.startActivity(new Intent(a,TransferQueueActivity.class));}
    static void pause(Context context){Config c=new Config(context);c.prefs.edit().putBoolean("active",false).remove("usb_background_scope").remove("usb_background_iv").putBoolean("transfer_os_timeout",false).commit();RecoveryJob.cancel(context);context.stopService(new Intent(context,EventService.class));}
}
