package com.gathin.tvhome;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.net.wifi.WifiInfo;
import android.net.wifi.WifiManager;
import android.os.Bundle;
import android.os.SystemClock;
import android.util.Log;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

/**
 * The glass panel the network pill opens when {@code network_panel} is on: a Wi-Fi row that goes to the TV's
 * Wi-Fi settings, and a VPN switch that brings the configured VPN app's tunnel up and down.
 *
 * <p>The switch drives the VPN app's tunnel service in the background (see {@link VpnProfileControl}), so the
 * app itself never comes to the front and nothing covers this panel. The panel closes on pause, like the
 * Settings panel.
 */
public final class NetworkPanelActivity extends Activity {

    /** The network pill's centre on screen, so the panel can sit under it. */
    static final String EXTRA_ANCHOR_X = "anchor_x";

    private Config config;
    private TextView wifiStatus;
    private SwitchView vpnSwitch;
    private TextView vpnStatus;
    private LinearLayout vpnRow;
    private String vpnApp = "";
    private boolean busy;
    private long busyAt;
    /** The pill's centre, so a panel reopened from Home sits where it was. */
    private int anchorX = -1;

    @Override
    protected void attachBaseContext(Context base) {
        super.attachBaseContext(LauncherLocale.wrap(base));
    }

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        setContentView(R.layout.activity_network_panel);
        config = Config.load(this);
        vpnApp = config.vpnApp;
        anchorX = getIntent().getIntExtra(EXTRA_ANCHOR_X, -1);
        // The video wallpaper's frame arrives after the panel is already up: the glass takes it when it lands.
        Backdrop.listen(this::onBackdrop);
        placePanel();
        findViewById(R.id.scrim).setOnClickListener(v -> {
            if (!busy) finish();
        });

        LinearLayout rows = findViewById(R.id.rows);
        View wifi = addRow(rows, R.drawable.ic_wifi, R.string.wifi);
        wifiStatus = wifi.findViewById(R.id.status);
        wifi.setOnClickListener(v -> {
            Intent target = config.wifiSettingsUri.isEmpty()
                    ? SystemSettings.intent(this, Settings.ACTION_WIFI_SETTINGS)
                    : new Intent(Intent.ACTION_VIEW, Uri.parse(config.wifiSettingsUri));
            try {
                startActivity(target.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            } catch (ActivityNotFoundException | SecurityException e) {
                Toast.makeText(this, R.string.not_available, Toast.LENGTH_SHORT).show();
            }
            finish();
        });

        vpnRow = (LinearLayout) addRow(rows, R.drawable.ic_lock, R.string.vpn);
        vpnStatus = vpnRow.findViewById(R.id.status);
        vpnSwitch = new SwitchView(this);
        vpnRow.addView(vpnSwitch);
        vpnRow.setOnClickListener(v -> toggleVpn());

        rows.getChildAt(0).requestFocus();
        refresh();
    }

    /** Puts the panel under the network pill, kept inside the screen. */
    private void placePanel() {
        View panel = findViewById(R.id.panel);
        panel.post(() -> {
            int width = panel.getWidth();
            if (width <= 0) return;
            int screen = getResources().getDisplayMetrics().widthPixels;
            int inset = Math.round(24 * getResources().getDisplayMetrics().density);
            int left = anchorX > 0
                    ? anchorX - width / 2
                    : screen - width - Math.round(56 * getResources().getDisplayMetrics().density);
            left = Math.max(inset, Math.min(left, Math.max(inset, screen - width - inset)));
            FrameLayout.LayoutParams params = (FrameLayout.LayoutParams) panel.getLayoutParams();
            params.gravity = Gravity.TOP | Gravity.START;
            params.leftMargin = left;
            params.rightMargin = 0;
            panel.setLayoutParams(params);
        });
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        int anchor = intent.getIntExtra(EXTRA_ANCHOR_X, -1);
        if (anchor > 0) {
            anchorX = anchor;
            placePanel();
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        Log.i("TvHome.Vpn", "panel resumed busy=" + busy);
        // A switch that never reported back must not keep the panel alive for ever.
        if (busy && SystemClock.elapsedRealtime() - busyAt > 25_000L) busy = false;
        refresh();
    }

    @Override
    protected void onPause() {
        super.onPause();
        Log.i("TvHome.Vpn", "panel paused busy=" + busy);
        // A switch in flight keeps the panel up, so it can report the result.
        if (busy) return;
        finish();
        overridePendingTransition(0, 0);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        Backdrop.listen(null);
    }

    /** The picture behind the glass changed: the video wallpaper's frame replaced the plain one. */
    private void onBackdrop() {
        View panel = findViewById(R.id.panel);
        if (panel != null) panel.invalidate();
    }

    private void toggleVpn() {
        if (busy) return;
        if (vpnApp.isEmpty() || !installed(vpnApp)) {
            Toast.makeText(this, R.string.vpn_panel_missing, Toast.LENGTH_SHORT).show();
            return;
        }
        if (!VpnProfileControl.available(this, vpnApp)) {
            Toast.makeText(this, R.string.vpn_panel_no_service, Toast.LENGTH_SHORT).show();
            return;
        }
        boolean want = !VpnProfileControl.vpnUp(this);
        busy = true;
        busyAt = SystemClock.elapsedRealtime();
        vpnStatus.setText(R.string.vpn_panel_working);
        VpnProfileControl.toggle(this, vpnApp, want, ok -> {
            busy = false;
            refresh();
            if (!ok) Toast.makeText(this, R.string.vpn_panel_failed, Toast.LENGTH_LONG).show();
        });
    }

    private void refresh() {
        if (wifiStatus == null) return;
        String name = networkName();
        wifiStatus.setVisibility(name.isEmpty() ? View.GONE : View.VISIBLE);
        wifiStatus.setText(name);

        boolean up = VpnProfileControl.vpnUp(this);
        vpnSwitch.setOn(up);
        if (busy) vpnStatus.setText(R.string.vpn_panel_working);
        else vpnStatus.setText(up ? R.string.vpn_panel_on : R.string.vpn_panel_off);
    }

    /** The Wi-Fi network's name when it can be read, otherwise the connection type. */
    private String networkName() {
        try {
            WifiManager wm = (WifiManager) getApplicationContext().getSystemService(Context.WIFI_SERVICE);
            WifiInfo info = wm != null ? wm.getConnectionInfo() : null;
            String ssid = info != null ? info.getSSID() : null;
            if (ssid != null) {
                ssid = ssid.replace("\"", "").trim();
                if (!ssid.isEmpty() && !ssid.contains("unknown") && !ssid.equals("0x")) return ssid;
            }
        } catch (RuntimeException ignored) {
            // no Wi-Fi hardware, or the name is not readable without location
        }
        return "";
    }

    private boolean installed(String pkg) {
        try {
            getPackageManager().getPackageInfo(pkg, 0);
            return true;
        } catch (PackageManager.NameNotFoundException e) {
            return false;
        }
    }

    private View addRow(LinearLayout rows, int icon, int title) {
        View row = getLayoutInflater().inflate(R.layout.item_input, rows, false);
        ((ImageView) row.findViewById(R.id.icon)).setImageResource(icon);
        ((TextView) row.findViewById(R.id.title)).setText(title);
        row.findViewById(R.id.dot).setVisibility(View.GONE);
        rows.addView(row);
        return row;
    }
}
