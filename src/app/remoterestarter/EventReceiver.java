package app.remoterestarter;

import android.bluetooth.BluetoothDevice;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Starts a delayed check after boot and after any Bluetooth link drops. */
public class EventReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context c, Intent i) {
        String a = i.getAction();
        if (a == null) return;
        if (Intent.ACTION_BOOT_COMPLETED.equals(a)) {
            Restarter.log(c, "boot completed, first check in 3 min");
            Restarter.scheduleCheck(c);
        } else if (BluetoothDevice.ACTION_ACL_DISCONNECTED.equals(a)) {
            Restarter.log(c, "a Bluetooth link dropped, check in 3 min");
            Restarter.scheduleCheck(c);
        }
    }
}
