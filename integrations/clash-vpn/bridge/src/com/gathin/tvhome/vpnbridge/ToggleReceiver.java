package com.gathin.tvhome.vpnbridge;

import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.util.Log;

/**
 * Switches Clash for Android's tunnel from another app's process.
 *
 * <p>Clash runs its tunnel in {@code com.github.kr328.clash.service.TunService}, which keeps
 * {@code android:permission="android.permission.BIND_VPN_SERVICE"} — a signature permission no ordinary
 * app can hold. This app is installed with the same {@code android:sharedUserId} and signing key as the
 * patched Clash build, so it runs under Clash's UID and may start and stop that service, which is exactly
 * what Clash's own quick settings tile does.
 *
 * <p>The launcher only has to send {@link #ACTION_TOGGLE} with {@link #EXTRA_WANT}; whether the tunnel
 * really came up is left to the caller, which reads the network state.
 */
public final class ToggleReceiver extends BroadcastReceiver {

    public static final String ACTION_TOGGLE = "com.gathin.tvhome.vpnbridge.action.TOGGLE";
    public static final String EXTRA_WANT = "want";

    private static final String CLASH_PACKAGE = "com.github.kr328.clash";
    private static final String TUN_SERVICE = "com.github.kr328.clash.service.TunService";
    /** Clash's own "please stop" broadcast, the one its quick settings tile sends. */
    private static final String ACTION_REQUEST_STOP =
            "com.github.kr328.clash.intent.action.CLASH_REQUEST_STOP";

    @Override
    public void onReceive(Context context, Intent intent) {
        boolean want = intent.getBooleanExtra(EXTRA_WANT, false);
        try {
            if (want) {
                context.startForegroundService(
                        new Intent().setComponent(new ComponentName(CLASH_PACKAGE, TUN_SERVICE)));
            } else {
                // Stopping the service outright leaves the runtime running; the tunnel only goes down
                // when the runtime is asked to close, which is what this broadcast does.
                context.sendBroadcast(
                        new Intent(ACTION_REQUEST_STOP).setPackage(CLASH_PACKAGE));
            }
            Log.i("TvHome.Vpn", "bridge switched the tunnel service, want=" + want);
        } catch (RuntimeException e) {
            Log.w("TvHome.Vpn", "bridge could not switch the tunnel service: " + e);
        }
    }
}
