package app.remoterestarter;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.hardware.input.InputManager;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;
import android.view.InputDevice;

import java.io.File;
import java.io.FileWriter;
import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** Shared logic: decide whether a remote is connected, restart Bluetooth, keep a small log. */
final class Restarter {
    static final String TAG = "RemoteRestarter";
    /** Wait this long after a link drop before looking, so a remote that reconnects by itself is left alone. */
    static final long CHECK_DELAY_MS = 3 * 60 * 1000L;
    /** Never restart Bluetooth more than once in this time. A sleeping remote also looks disconnected. */
    static final long COOLDOWN_MS = 30 * 60 * 1000L;
    private static final long MAX_LOG_BYTES = 64 * 1024;
    private static final int KEEP_LINES = 300;

    private Restarter() {}

    static BluetoothAdapter adapter(Context c) {
        BluetoothManager m = (BluetoothManager) c.getSystemService(Context.BLUETOOTH_SERVICE);
        return m == null ? null : m.getAdapter();
    }

    static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("state", Context.MODE_PRIVATE);
    }

    /** Names of the paired devices, e.g. "Onn-Remote". Empty if the permission is missing. */
    static List<String> bondedNames(Context c) {
        List<String> out = new ArrayList<>();
        BluetoothAdapter a = adapter(c);
        if (a == null) return out;
        try {
            Set<BluetoothDevice> set = a.getBondedDevices();
            if (set != null) for (BluetoothDevice d : set) if (d.getName() != null) out.add(d.getName());
        } catch (SecurityException e) {
            log(c, "no BLUETOOTH_CONNECT permission: " + e.getMessage());
        }
        return out;
    }

    /**
     * A paired remote counts as connected when Android has an input device whose name contains the paired
     * name ("Onn-Remote" paired, "Onn-Remote Keyboard" as input device). Uses public APIs only.
     * Returns true when there is nothing to judge (Bluetooth off by the user, nothing paired, no permission),
     * so the app never restarts Bluetooth on a guess.
     */
    static boolean remoteConnected(Context c) {
        BluetoothAdapter a = adapter(c);
        if (a == null || !a.isEnabled()) return true;
        List<String> names = bondedNames(c);
        if (names.isEmpty()) return true;
        for (int id : InputDevice.getDeviceIds()) {
            InputDevice d = InputDevice.getDevice(id);
            if (d == null || d.isVirtual() || d.getName() == null) continue;
            for (String n : names) if (d.getName().contains(n)) return true;
        }
        return false;
    }

    static void scheduleCheck(Context c) { schedule(c, "check", CHECK_DELAY_MS, 1); }

    static void scheduleVerify(Context c) { schedule(c, "verify", 60 * 1000L, 2); }

    /** Re-scheduling replaces the earlier alarm, so a burst of drops produces one check. */
    private static void schedule(Context c, String action, long delayMs, int code) {
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        Intent i = new Intent(c, CheckReceiver.class).setAction(action);
        PendingIntent pi = PendingIntent.getBroadcast(c, code, i,
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        am.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, SystemClock.elapsedRealtime() + delayMs, pi);
    }

    /** Turn Bluetooth off, wait until it is off, turn it on again. Finishes the pending broadcast when done. */
    static void restart(final Context c, final BroadcastReceiver.PendingResult pr) {
        final BluetoothAdapter a = adapter(c);
        prefs(c).edit().putLong("last", System.currentTimeMillis()).apply();
        boolean ok;
        try {
            ok = a != null && a.disable();
        } catch (SecurityException e) {
            log(c, "disable() refused: " + e.getMessage());
            ok = false;
        }
        log(c, "disable() returned " + ok);
        if (!ok) { if (pr != null) pr.finish(); return; }

        final Handler h = new Handler(Looper.getMainLooper());
        final long t0 = SystemClock.elapsedRealtime();
        h.post(new Runnable() {
            boolean enabled = false;
            @Override public void run() {
                long dt = SystemClock.elapsedRealtime() - t0;
                int s = a.getState();
                if (!enabled && s == BluetoothAdapter.STATE_OFF) {
                    boolean e = a.enable();
                    enabled = true;
                    log(c, "off after " + dt + " ms, enable() returned " + e);
                } else if (enabled && s == BluetoothAdapter.STATE_ON) {
                    log(c, "on again after " + dt + " ms");
                    scheduleVerify(c);
                    if (pr != null) pr.finish();
                    return;
                }
                if (dt > 20000) {
                    log(c, "gave up waiting, state=" + s);
                    if (pr != null) pr.finish();
                    return;
                }
                h.postDelayed(this, 500);
            }
        });
    }

    static File logFile(Context c) {
        File dir = c.getExternalFilesDir(null);
        if (dir == null) dir = c.getFilesDir();
        return new File(dir, "restarter.log");
    }

    static synchronized void log(Context c, String msg) {
        Log.i(TAG, msg);
        try {
            File f = logFile(c);
            if (f.length() > MAX_LOG_BYTES) trim(f);
            FileWriter w = new FileWriter(f, true);
            w.write(new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(new Date()) + " " + msg + "\n");
            w.close();
        } catch (IOException ignored) { }
    }

    /** Keep the newest KEEP_LINES lines. */
    private static void trim(File f) throws IOException {
        java.util.ArrayDeque<String> q = new java.util.ArrayDeque<>();
        java.io.BufferedReader r = new java.io.BufferedReader(new java.io.FileReader(f));
        String s;
        while ((s = r.readLine()) != null) { q.add(s); if (q.size() > KEEP_LINES) q.poll(); }
        r.close();
        FileWriter w = new FileWriter(f, false);
        for (String x : q) w.write(x + "\n");
        w.close();
    }

    /** The newest `lines` lines, newest first. */
    static String tail(Context c, int lines) {
        try {
            java.io.BufferedReader r = new java.io.BufferedReader(new java.io.FileReader(logFile(c)));
            java.util.ArrayDeque<String> q = new java.util.ArrayDeque<>();
            String s;
            while ((s = r.readLine()) != null) { q.add(s); if (q.size() > lines) q.poll(); }
            r.close();
            StringBuilder b = new StringBuilder();
            java.util.Iterator<String> it = q.descendingIterator();
            while (it.hasNext()) b.append(it.next()).append('\n');
            return b.toString();
        } catch (IOException e) {
            return "(no log yet)\n";
        }
    }
}
