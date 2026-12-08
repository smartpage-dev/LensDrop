package app.lensdrop.transfer;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
/** Notification stop action; non-exported and immutable PendingIntent. */
public final class TransferStopReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context context,Intent intent){TransferControls.stopAll(context);}
}
