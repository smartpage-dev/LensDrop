package app.lensdrop.transfer;
import android.content.Context;
import android.content.Intent;

/** Explicit operator stop: prevents future photo/print ticks; leaves every persisted job intact. */
final class TransferControls {
    private TransferControls(){}
    static boolean stopAll(Context context){
        Config config=new Config(context);
        boolean saved=config.prefs.edit().putBoolean("active",false).putBoolean("print_active",false)
            .putString("status","Stopped by operator. Photo/print queues and originals retained.")
            .putString("print_status","Phone print transfer stopped. Station-accepted jobs may still execute.").commit();
        RecoveryJob.cancel(context);
        context.stopService(new Intent(context,EventService.class));
        context.stopService(new Intent(context,PrintService.class));
        return saved;
    }
}
