package app.remoterestarter;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Runs from the alarm: if no paired remote is connected and the cooldown has passed, restart Bluetooth. */
public class CheckReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context c, Intent i) {
        boolean connected = Restarter.remoteConnected(c);
        if ("verify".equals(i.getAction())) {
            Restarter.log(c, "after restart: remote connected = " + connected);
            return;
        }
        if (connected) {
            Restarter.log(c, "check: remote connected, nothing to do");
            return;
        }
        long since = System.currentTimeMillis() - Restarter.prefs(c).getLong("last", 0);
        if (since < Restarter.COOLDOWN_MS) {
            Restarter.log(c, "check: no remote, but restarted " + (since / 60000) + " min ago, waiting");
            return;
        }
        Restarter.log(c, "check: no remote connected, restarting Bluetooth");
        Restarter.restart(c, goAsync());
    }
}
