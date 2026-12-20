package app.remoterestarter;

import android.Manifest;
import android.app.Activity;
import android.bluetooth.BluetoothAdapter;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.List;

/** Status screen: what the app sees, the last log lines, and a manual restart button. */
public class MainActivity extends Activity {
    private TextView status;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        if (checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[] { Manifest.permission.BLUETOOTH_CONNECT }, 1);
        }
        int pad = (int) (48 * getResources().getDisplayMetrics().density);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.BLACK);
        root.setPadding(pad, pad, pad, pad);

        Button restart = new Button(this);
        restart.setText("Restart Bluetooth now");
        restart.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                Restarter.log(MainActivity.this, "manual restart");
                Restarter.restart(getApplicationContext(), null);
            }
        });
        root.addView(restart);

        status = new TextView(this);
        status.setTextColor(Color.WHITE);
        status.setTextSize(18);
        status.setPadding(0, pad / 2, 0, 0);
        ScrollView sv = new ScrollView(this);
        sv.setFocusable(true);               // lets Down on the remote move here, then scroll the log
        sv.setFocusableInTouchMode(true);
        sv.addView(status);
        root.addView(sv);
        setContentView(root);
    }

    @Override protected void onResume() {
        super.onResume();
        Restarter.scheduleCheck(this);          // arms the app for this boot
        BluetoothAdapter a = Restarter.adapter(this);
        List<String> names = Restarter.bondedNames(this);
        long last = Restarter.prefs(this).getLong("last", 0);
        StringBuilder s = new StringBuilder();
        s.append("Bluetooth: ").append(a == null ? "none" : (a.isEnabled() ? "on" : "off")).append('\n');
        s.append("Permission: ").append(checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT)
                == PackageManager.PERMISSION_GRANTED ? "granted" : "MISSING").append('\n');
        s.append("Paired: ").append(names).append('\n');
        s.append("Remote connected: ").append(Restarter.remoteConnected(this)).append('\n');
        s.append("Last restart: ").append(last == 0 ? "never" : new java.util.Date(last)).append('\n');
        s.append("\nLog (newest first):\n").append(Restarter.tail(this, 200));
        status.setText(s);
    }
}
