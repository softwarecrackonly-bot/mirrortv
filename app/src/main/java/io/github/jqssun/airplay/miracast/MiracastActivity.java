/*
 * Activity adapted from p3perLTU/wireless-display-receiver (MIT License),
 * src/lt/tvcast/displayreceiver/MainActivity.java.
 * Copyright (c) p3perLTU contributors. Modified for MirrorTV: no ADB/country-code/5 GHz hacks,
 * explicit capability checks, permission handling, and clean session teardown.
 */
package io.github.jqssun.airplay.miracast;

import android.Manifest;
import android.app.Activity;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.graphics.SurfaceTexture;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.net.wifi.WifiManager;
import android.net.wifi.p2p.WifiP2pDevice;
import android.net.wifi.p2p.WifiP2pGroup;
import android.net.wifi.p2p.WifiP2pInfo;
import android.net.wifi.p2p.WifiP2pManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.util.Log;
import android.view.Gravity;
import android.view.Surface;
import android.view.TextureView;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Miracast / Wi-Fi Display sink screen for MirrorTV.
 *
 * Android TV does not expose a system Miracast sink to ordinary apps. This screen works when the TV
 * already advertises Wi-Fi Display (the system setting {@code wifi_display_on} is 1) and exposes a
 * Wi-Fi Direct interface. It does not toggle system settings, does not use root, and does not use
 * ADB. On TVs without those capabilities (for example Google TV Streamer) it shows why the feature
 * is unavailable.
 */
public class MiracastActivity extends Activity {
    private static final String TAG = "MirrorTV-Miracast";
    private static final int REQ_PERMISSION = 1;
    private static final int RTSP_PORT = 7236;

    private static final int INK = 0xFFFFFFFF;
    private static final int INK_SOFT = 0xB3FFFFFF;
    private static final int INK_FAINT = 0x66FFFFFF;
    private static final int OK_GREEN = 0xFF6BDB8B;
    private static final int BUSY_AMBER = 0xFFFFC069;

    private WifiP2pManager p2p;
    private WifiP2pManager.Channel channel;
    private boolean supported;
    private String unsupportedReason = "";
    private boolean wanted;                   // searching: off until the user presses Start
    private volatile boolean sinkBusy;        // a group exists and we are waiting for / serving a phone
    private volatile boolean connecting;      // a phone has joined and the session is being set up or runs
    private String deviceName = "";

    private TextView statusText, nameText, stepsText, detailText;
    private View statusDot;
    private Button button;
    private TextureView surfaceView;
    private volatile Surface surface;
    private View ui;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private WifiManager.WifiLock wifiLock;
    private boolean resumed;
    private boolean receiverRegistered;

    // Active session state, shared between the worker thread and lifecycle teardown.
    private final Object sessionLock = new Object();
    private volatile Socket activeSocket;
    private volatile TsPlayer activePlayer;

    private final Runnable rediscover = new Runnable() {
        @Override public void run() { if (wanted && !sinkBusy && supported) startDiscovery(); }
    };

    private final BroadcastReceiver receiver = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) {
            String a = i.getAction();
            if (WifiP2pManager.WIFI_P2P_CONNECTION_CHANGED_ACTION.equals(a)) {
                onGroup();
            } else if (WifiP2pManager.WIFI_P2P_THIS_DEVICE_CHANGED_ACTION.equals(a)) {
                WifiP2pDevice d = p2pDeviceExtra(i);
                if (d != null && d.deviceName != null) deviceName = d.deviceName;
            } else if (WifiP2pManager.WIFI_P2P_STATE_CHANGED_ACTION.equals(a)) {
                int state = i.getIntExtra(WifiP2pManager.EXTRA_WIFI_STATE, -1);
                if (state != WifiP2pManager.WIFI_P2P_STATE_ENABLED && wanted) {
                    note("Wi-Fi Direct was turned off");
                }
            }
            refresh();
        }
    };

    @SuppressWarnings("deprecation")
    private static WifiP2pDevice p2pDeviceExtra(Intent intent) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            return intent.getParcelableExtra(WifiP2pManager.EXTRA_WIFI_P2P_DEVICE, WifiP2pDevice.class);
        }
        return intent.getParcelableExtra(WifiP2pManager.EXTRA_WIFI_P2P_DEVICE);
    }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        p2p = (WifiP2pManager) getSystemService(Context.WIFI_P2P_SERVICE);
        checkSupport();

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.CENTER);
        root.setPadding(dp(64), dp(28), dp(64), dp(28));
        root.setBackground(new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[] { 0xFF0B0D1A, 0xFF1B1840 }));

        TextView title = text(34, INK, "sans-serif-light");
        title.setText("Miracast Receiver");
        root.addView(title, margin(0));

        TextView subtitle = text(16, INK_SOFT, "sans-serif");
        subtitle.setText("Show an Android or Windows screen on this TV");
        root.addView(subtitle, margin(4));

        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setGravity(Gravity.CENTER_HORIZONTAL);
        card.setPadding(dp(32), dp(18), dp(32), dp(18));
        card.setBackground(rounded(0x1AFFFFFF, dp(24)));

        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        statusDot = new View(this);
        row.addView(statusDot, new LinearLayout.LayoutParams(dp(12), dp(12)));
        statusText = text(22, INK, "sans-serif-medium");
        statusText.setMaxWidth(dp(760));
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        sp.leftMargin = dp(14);
        row.addView(statusText, sp);
        card.addView(row);

        nameText = text(15, INK_SOFT, "sans-serif");
        nameText.setMaxWidth(dp(760));
        card.addView(nameText, margin(6));

        stepsText = text(14, INK_FAINT, "sans-serif");
        stepsText.setMaxWidth(dp(680));
        card.addView(stepsText, margin(10));

        detailText = text(12, INK_FAINT, "sans-serif");
        detailText.setMaxWidth(dp(680));
        card.addView(detailText, margin(8));

        root.addView(card, margin(18));

        button = pill();
        button.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (!supported) { finish(); return; }
                toggle();
            }
        });
        LinearLayout buttons = new LinearLayout(this);
        buttons.setGravity(Gravity.CENTER);
        buttons.addView(button);
        root.addView(buttons, margin(16));

        TextView back = text(12, INK_FAINT, "sans-serif");
        back.setText("Press Back to exit");
        root.addView(back, margin(10));

        // A TextureView avoids the hardware video plane pitch corruption seen with SurfaceView on
        // some TVs. The UI is hidden while a cast is on screen.
        surfaceView = new TextureView(this);
        surfaceView.setSurfaceTextureListener(new TextureView.SurfaceTextureListener() {
            @Override public void onSurfaceTextureAvailable(SurfaceTexture st, int w, int h) {
                Surface old;
                synchronized (sessionLock) {
                    old = surface;
                    surface = new Surface(st);
                }
                if (old != null) old.release();
            }
            @Override public void onSurfaceTextureSizeChanged(SurfaceTexture st, int w, int h) { }
            @Override public boolean onSurfaceTextureDestroyed(SurfaceTexture st) {
                stopActiveSession();
                Surface old;
                synchronized (sessionLock) {
                    old = surface;
                    surface = null;
                }
                if (old != null) old.release();
                return true;
            }
            @Override public void onSurfaceTextureUpdated(SurfaceTexture st) { }
        });
        ui = root;
        FrameLayout frame = new FrameLayout(this);
        frame.addView(surfaceView, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        frame.addView(root, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        setContentView(frame);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        button.requestFocus();
        refresh();
    }

    private void checkSupport() {
        boolean hasFeature = getPackageManager().hasSystemFeature(PackageManager.FEATURE_WIFI_DIRECT);
        int wfdOn = 0;
        try {
            wfdOn = Settings.Global.getInt(getContentResolver(), "wifi_display_on", 0);
        } catch (Exception ignored) { }
        if (p2p == null || !hasFeature) {
            supported = false;
            unsupportedReason = "Miracast is not available on this TV because Wi-Fi Direct is not supported. Use AirPlay or Chromecast instead.";
        } else if (wfdOn != 1) {
            supported = false;
            unsupportedReason = "Wi-Fi Display (Miracast) is off on this TV. Turn on Screen Mirroring / Wi-Fi Display in the TV settings, then open this screen again.";
        } else {
            supported = true;
        }
    }

    @Override protected void onResume() {
        super.onResume();
        resumed = true;
        IntentFilter f = new IntentFilter();
        f.addAction(WifiP2pManager.WIFI_P2P_STATE_CHANGED_ACTION);
        f.addAction(WifiP2pManager.WIFI_P2P_THIS_DEVICE_CHANGED_ACTION);
        f.addAction(WifiP2pManager.WIFI_P2P_CONNECTION_CHANGED_ACTION);
        if (!receiverRegistered) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                registerReceiver(receiver, f, Context.RECEIVER_NOT_EXPORTED);
            } else {
                registerReceiver(receiver, f);
            }
            receiverRegistered = true;
        }
        if (supported) {
            WifiManager wm = (WifiManager) getApplicationContext().getSystemService(Context.WIFI_SERVICE);
            if (wm != null) {
                if (wifiLock == null) {
                    try {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                            wifiLock = wm.createWifiLock(WifiManager.WIFI_MODE_FULL_LOW_LATENCY, TAG);
                        } else {
                            wifiLock = createHighPerfWifiLock(wm);
                        }
                        wifiLock.setReferenceCounted(false);
                    } catch (Exception ignored) { wifiLock = null; }
                }
                if (wifiLock != null) wifiLock.acquire();
            }
        }
        refresh();
    }

    @SuppressWarnings("deprecation")
    private static WifiManager.WifiLock createHighPerfWifiLock(WifiManager wm) {
        return wm.createWifiLock(WifiManager.WIFI_MODE_FULL_HIGH_PERF, TAG);
    }

    @Override protected void onPause() {
        resumed = false;
        wanted = false;
        connecting = false;
        sinkBusy = false;
        handler.removeCallbacks(rediscover);
        if (receiverRegistered) {
            try { unregisterReceiver(receiver); } catch (Exception ignored) { }
            receiverRegistered = false;
        }
        releaseDiscovery();
        stopActiveSession();
        if (wifiLock != null && wifiLock.isHeld()) {
            try { wifiLock.release(); } catch (Exception ignored) { }
        }
        surfaceView.post(new Runnable() {
            @Override public void run() { if (ui != null) ui.setVisibility(View.VISIBLE); }
        });
        super.onPause();
    }

    @Override protected void onDestroy() {
        stopActiveSession();
        releaseDiscovery();
        super.onDestroy();
    }

    @SuppressWarnings("deprecation")
    @Override public void onBackPressed() {
        if (wanted) {
            wanted = false;
            handler.removeCallbacks(rediscover);
            releaseDiscovery();
            stopActiveSession();
            refresh();
            return;
        }
        super.onBackPressed();
    }

    // ---- permissions ----

    private boolean hasP2pPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                && checkSelfPermission("android.permission.NEARBY_WIFI_DEVICES") == PackageManager.PERMISSION_GRANTED) {
            return true;
        }
        return checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED;
    }

    private String[] neededPermissions() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            return new String[] { "android.permission.NEARBY_WIFI_DEVICES",
                    Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION };
        }
        return new String[] { Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION };
    }

    @Override public void onRequestPermissionsResult(int code, String[] p, int[] r) {
        if (code != REQ_PERMISSION) return;
        if (hasP2pPermission()) {
            wanted = true;
            startDiscovery();
            refresh();
        } else {
            wanted = false;
            Toast.makeText(this, "Nearby devices / location permission is needed to find your phone", Toast.LENGTH_LONG).show();
            noteUi("Permission denied: nearby devices / location access is needed for Wi-Fi Direct.");
            refresh();
        }
    }

    // ---- user action ----

    private void toggle() {
        if (wanted) {
            wanted = false;
            connecting = false;
            handler.removeCallbacks(rediscover);
            releaseDiscovery();
            stopActiveSession();
        } else {
            if (!supported) return;
            wanted = true;
            startDiscovery();
        }
        refresh();
    }

    private void startDiscovery() {
        if (!supported || p2p == null) return;
        if (!hasP2pPermission()) {
            requestPermissions(neededPermissions(), REQ_PERMISSION);
            return;
        }
        try {
            if (channel == null) channel = p2p.initialize(this, Looper.getMainLooper(), null);
            if (channel == null) {
                noteUi("Wi-Fi Direct could not start on this TV.");
                wanted = false;
                refresh();
                return;
            }
            // A group left over from an earlier run would keep its old channel: start clean.
            try { p2p.removeGroup(channel, null); } catch (Exception ignored) { }
            p2p.discoverPeers(channel, new WifiP2pManager.ActionListener() {
                @Override public void onSuccess() {
                    refresh();
                    // Android ends a search after about two minutes: start it again while we wait.
                    handler.removeCallbacks(rediscover);
                    handler.postDelayed(rediscover, 60000);
                }
                @Override public void onFailure(int reason) {
                    noteUi("Wi-Fi Direct discovery failed (code " + reason + ").");
                }
            });
        } catch (SecurityException e) {
            noteUi("Nearby devices / location permission is needed to find your phone.");
            wanted = false;
            refresh();
        } catch (Exception e) {
            noteUi("Wi-Fi Direct could not start: " + e.getMessage());
            wanted = false;
            refresh();
        }
    }

    private void releaseDiscovery() {
        if (channel == null || p2p == null) {
            channel = null;
            return;
        }
        try {
            p2p.stopPeerDiscovery(channel, null);
            p2p.removeGroup(channel, null);
        } catch (Exception ignored) { }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            try { channel.close(); } catch (Exception ignored) { }
        }
        channel = null;
    }

    private void stopActiveSession() {
        Socket s = activeSocket;
        activeSocket = null;
        if (s != null) try { s.close(); } catch (IOException ignored) { }
        TsPlayer p = activePlayer;
        activePlayer = null;
        if (p != null) try { p.release(); } catch (Exception ignored) { }
    }

    // ---- connecting ----

    /** A Wi-Fi Direct group exists: find the phone's address and connect to its RTSP port. */
    private void onGroup() {
        if (p2p == null || channel == null || sinkBusy || !wanted || !supported) return;
        try {
            p2p.requestConnectionInfo(channel, new WifiP2pManager.ConnectionInfoListener() {
                @Override public void onConnectionInfoAvailable(final WifiP2pInfo info) {
                    if (info == null || !info.groupFormed || sinkBusy || !wanted) return;
                    sinkBusy = true;
                    refresh();
                    final String go = info.groupOwnerAddress == null ? null : info.groupOwnerAddress.getHostAddress();
                    note("group formed, we are " + (info.isGroupOwner ? "owner" : "client"));
                    new Thread(new Runnable() {
                        @Override public void run() {
                            try { connectToSource(info.isGroupOwner, go); }
                            finally {
                                sinkBusy = false;
                                connecting = false;
                                if (wanted && resumed) handler.postDelayed(rediscover, 2000);
                                refresh();
                            }
                        }
                    }, "miracast-session").start();
                }
            });
        } catch (SecurityException e) {
            noteUi("Nearby devices / location permission is needed to find your phone.");
        } catch (Exception ignored) { }
    }

    /** Tries the host with a short timeout; null when nothing listens on the RTSP port. */
    private Socket tryConnect(String host, int timeoutMs) {
        Socket s = null;
        try {
            s = new Socket();
            s.connect(new InetSocketAddress(host, RTSP_PORT), timeoutMs);
            return s;
        } catch (IOException e) {
            if (s != null) try { s.close(); } catch (IOException ignored) { }
            return null;
        }
    }

    /** Asks every address of the group's subnet at once (an absent host needs a second for ARP to give up). */
    private Socket findSource(boolean weAreOwner, String go) {
        if (!weAreOwner && go != null) return tryConnect(go, 1500);
        if (go == null || go.lastIndexOf('.') < 0) return null;
        final String prefix = go.substring(0, go.lastIndexOf('.') + 1);
        final AtomicReference<Socket> found = new AtomicReference<Socket>();
        ExecutorService pool = Executors.newFixedThreadPool(64);
        for (int i = 2; i < 255; i++) {
            if (!wanted) break;
            final String host = prefix + i;
            pool.execute(new Runnable() {
                @Override public void run() {
                    if (found.get() != null || !wanted) return;
                    Socket s = tryConnect(host, 1500);
                    if (s == null) return;
                    if (!found.compareAndSet(null, s)) try { s.close(); } catch (IOException ignored) { }
                }
            });
        }
        pool.shutdown();
        try { pool.awaitTermination(8, TimeUnit.SECONDS); } catch (InterruptedException ignored) { }
        return found.get();
    }

    /** True once somebody has joined the group this TV owns (waits up to the given time). */
    private boolean waitForClient(long ms) {
        long end = System.currentTimeMillis() + ms;
        while (System.currentTimeMillis() < end && wanted && resumed) {
            final CountDownLatch done = new CountDownLatch(1);
            final boolean[] has = new boolean[1];
            try {
                if (channel == null || !hasP2pPermission()) return false;
                p2p.requestGroupInfo(channel, new WifiP2pManager.GroupInfoListener() {
                    @Override public void onGroupInfoAvailable(WifiP2pGroup g) {
                        has[0] = g != null && g.getClientList() != null && !g.getClientList().isEmpty();
                        done.countDown();
                    }
                });
                done.await(2, TimeUnit.SECONDS);
            } catch (SecurityException e) { return false; } catch (Exception e) { return false; }
            if (has[0]) return true;
            try { Thread.sleep(700); } catch (InterruptedException e) { return false; }
        }
        return false;
    }

    private void connectToSource(boolean weAreOwner, String go) {
        // our own group can exist long before a phone joins it: wait for a client, then look for it
        if (weAreOwner && !waitForClient(600000)) {
            note("no phone joined the group");
            return;
        }
        connecting = true;
        refresh();
        long end = System.currentTimeMillis() + 28000;
        while (System.currentTimeMillis() < end && wanted && resumed) {
            Socket s = findSource(weAreOwner, go);
            if (s != null) {
                if (!wanted || !resumed) {
                    try { s.close(); } catch (IOException ignored) { }
                    return;
                }
                note("connected to the source");
                RtspSink.Log logger = new RtspSink.Log() {
                    @Override public void note(String m) { MiracastActivity.this.note(m); }
                };
                Surface surfaceSnapshot = null;
                for (int w = 0; w < 30 && wanted; w++) {
                    synchronized (sessionLock) { surfaceSnapshot = surface; }
                    if (surfaceSnapshot != null && surfaceSnapshot.isValid()) break;
                    try { Thread.sleep(100); } catch (InterruptedException e) { return; }
                }
                if (surfaceSnapshot == null || !surfaceSnapshot.isValid()) {
                    try { s.close(); } catch (IOException ignored) { }
                    noteUi("No video surface is ready. Close Miracast and try again.");
                    return;
                }
                TsPlayer player = new TsPlayer(surfaceSnapshot, logger, new Runnable() {
                    @Override public void run() { setUiVisible(false); }
                });
                activeSocket = s;
                activePlayer = player;
                try { new RtspSink(s, logger, player).run(); }
                finally {
                    activeSocket = null;
                    activePlayer = null;
                    player.release();
                    setUiVisible(true);
                    refresh();
                }
                return;
            }
            note("no RTSP listener yet");
            try { Thread.sleep(500); } catch (InterruptedException e) { return; }
        }
        note("gave up: the phone never started listening");
    }

    // ---- screen ----

    private void refresh() {
        runOnUiThread(new Runnable() {
            @Override public void run() {
                if (statusText == null) return;
                int textColor;
                if (!supported) {
                    statusText.setText(unsupportedReason);
                    textColor = INK_SOFT;
                    nameText.setText("Miracast works on TVs that support Wi-Fi Direct and Wi-Fi Display.");
                    stepsText.setText("");
                } else {
                    if (!wanted) {
                        statusText.setText("Press Start to wait for your phone");
                        textColor = INK_FAINT;
                    } else if (connecting) {
                        statusText.setText("Connecting to your phone...");
                        textColor = BUSY_AMBER;
                    } else {
                        statusText.setText("Ready, waiting for your phone");
                        textColor = OK_GREEN;
                    }
                    nameText.setText(deviceName.isEmpty()
                            ? "This TV"
                            : "This TV shows up as \"" + deviceName + "\"");
                    stepsText.setText("On Android: open Cast / Smart View / Screen Mirroring and pick this TV. On Windows: press Win+K and pick this TV. Miracast needs a TV with Wi-Fi Display enabled.");
                }
                statusDot.setBackground(rounded(textColor, dp(6)));
                button.setText(!supported ? "Close" : wanted ? "Stop" : "Start");
                button.setEnabled(true);
            }
        });
    }

    private void setUiVisible(final boolean visible) {
        runOnUiThread(new Runnable() {
            @Override public void run() {
                if (ui != null) ui.setVisibility(visible ? View.VISIBLE : View.GONE);
            }
        });
    }

    private void note(String s) {
        Log.i(TAG, s);
    }

    /** Shows a short user-facing message without spamming the UI with per-packet logs. */
    private void noteUi(final String s) {
        Log.i(TAG, s);
        handler.post(new Runnable() {
            @Override public void run() {
                if (detailText != null) detailText.setText(s);
            }
        });
    }

    private static GradientDrawable rounded(int color, int radius) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(radius);
        return g;
    }

    private Button pill() {
        final Button b = new Button(this);
        b.setTextSize(18);
        b.setAllCaps(false);
        b.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        b.setPadding(dp(36), dp(4), dp(36), dp(4));
        b.setStateListAnimator(null);
        StateListDrawable bg = new StateListDrawable();
        bg.addState(new int[] { android.R.attr.state_focused }, rounded(0xFFFFFFFF, dp(40)));
        bg.addState(new int[0], rounded(0x33FFFFFF, dp(40)));
        b.setBackground(bg);
        b.setTextColor(INK);
        b.setOnFocusChangeListener(new View.OnFocusChangeListener() {
            @Override public void onFocusChange(View v, boolean focused) {
                b.setTextColor(focused ? 0xFF14142B : INK);
            }
        });
        return b;
    }

    private TextView text(int sp, int color, String family) {
        TextView t = new TextView(this);
        t.setTextSize(sp);
        t.setTextColor(color);
        t.setGravity(Gravity.CENTER);
        t.setTypeface(Typeface.create(family, Typeface.NORMAL));
        return t;
    }

    private LinearLayout.LayoutParams margin(int topDp) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        p.topMargin = dp(topDp);
        p.gravity = Gravity.CENTER_HORIZONTAL;
        return p;
    }

    private int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }
}
