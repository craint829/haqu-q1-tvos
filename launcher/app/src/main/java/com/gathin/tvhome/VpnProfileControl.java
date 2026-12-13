package com.gathin.tvhome;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

/**
 * Brings the VPN app's tunnel up and down from Home, for the network panel's VPN switch.
 *
 * <p>Clash for Android runs its tunnel in {@code com.github.kr328.clash.service.TunService}. Starting that
 * service brings the tunnel up, and its own {@code CLASH_REQUEST_STOP} broadcast takes it down — exactly
 * what its quick settings tile does, with no page of the app ever shown. Both calls come from the VPN
 * bridge app, which shares Clash's UID and signing key (see docs/VPN-BACKGROUND.md), because the service
 * keeps the signature permission {@code BIND_VPN_SERVICE} that no other app can hold. This class only
 * asks the bridge for the change and then reads the result from the network.
 *
 * <p>Whether the tunnel really came up or went down is read from {@link ConnectivityManager}, never from
 * the app's wording, so the control is independent of the app's language.
 */
final class VpnProfileControl {

    /** Called on the main thread once the switch has been tried. */
    interface Callback {
        void finished(boolean ok);
    }

    /** The app that shares the VPN app's UID and switches its tunnel. */
    static final String BRIDGE_PACKAGE = "com.gathin.tvhome.vpnbridge";
    private static final String BRIDGE_RECEIVER = "com.gathin.tvhome.vpnbridge.ToggleReceiver";
    private static final String ACTION_TOGGLE = "com.gathin.tvhome.vpnbridge.action.TOGGLE";
    private static final String EXTRA_WANT = "want";

    private static final long POLL_MS = 300L;
    /** Tries for the tunnel to reach the wanted state: about 12 s. */
    private static final int SETTLE_TRIES = 40;

    private final Context context;
    private final boolean want;
    private final Callback callback;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private int tries;
    private boolean done;

    private VpnProfileControl(Context context, boolean want, Callback callback) {
        this.context = context.getApplicationContext();
        this.want = want;
        this.callback = callback;
    }

    /** True while both the VPN app and the bridge that switches it are installed. */
    static boolean available(Context context, String pkg) {
        return installed(context, pkg) && installed(context, BRIDGE_PACKAGE);
    }

    private static boolean installed(Context context, String pkg) {
        if (pkg == null || pkg.isEmpty()) return false;
        try {
            context.getPackageManager().getPackageInfo(pkg, 0);
            return true;
        } catch (PackageManager.NameNotFoundException e) {
            return false;
        }
    }

    /** True while any VPN transport is up, whatever brought it up. */
    static boolean vpnUp(Context context) {
        ConnectivityManager cm = context.getSystemService(ConnectivityManager.class);
        if (cm == null) return false;
        try {
            for (Network net : cm.getAllNetworks()) {
                NetworkCapabilities caps = cm.getNetworkCapabilities(net);
                if (caps != null && caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) return true;
            }
        } catch (RuntimeException ignored) {
            // a restricted profile can refuse getAllNetworks
        }
        return false;
    }

    /** Brings the tunnel up ({@code want} true) or down (false), without ever showing the VPN app. */
    static void toggle(Context context, String pkg, boolean want, Callback callback) {
        if (!available(context, pkg)) {
            callback.finished(false);
            return;
        }
        new VpnProfileControl(context, want, callback).start();
    }

    private void start() {
        if (vpnUp(context) == want) {
            finish(true);
            return;
        }
        Intent ask = new Intent(ACTION_TOGGLE)
                .setComponent(new ComponentName(BRIDGE_PACKAGE, BRIDGE_RECEIVER))
                .putExtra(EXTRA_WANT, want)
                // The bridge has never been opened by hand, so it is still in the stopped state.
                .addFlags(Intent.FLAG_INCLUDE_STOPPED_PACKAGES);
        try {
            context.sendBroadcast(ask);
        } catch (RuntimeException e) {
            Log.w("TvHome.Vpn", "cannot reach the VPN bridge: " + e);
            finish(false);
            return;
        }
        tries = 0;
        handler.postDelayed(this::settle, POLL_MS);
    }

    private void settle() {
        if (done) return;
        if (vpnUp(context) == want) {
            finish(true);
            return;
        }
        if (++tries < SETTLE_TRIES) {
            handler.postDelayed(this::settle, POLL_MS);
            return;
        }
        finish(false);
    }

    private void finish(boolean ok) {
        if (done) return;
        done = true;
        Log.i("TvHome.Vpn", "finished ok=" + ok + " up=" + vpnUp(context));
        handler.removeCallbacksAndMessages(null);
        callback.finished(ok);
    }
}
