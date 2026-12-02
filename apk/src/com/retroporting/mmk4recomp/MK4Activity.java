package com.retroporting.mmk4recomp;

import android.annotation.SuppressLint;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.graphics.Color;
import android.net.wifi.WifiManager;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.webkit.JavascriptInterface;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import org.libsdl.app.SDLActivity;

public class MK4Activity extends SDLActivity {
    public static final String EXTRA_DISC_PATH = "disc_path";
    public static final String EXTRA_NETPLAY = "netplay";
    public static final String EXTRA_NET_SLOT = "net_slot";
    public static final String EXTRA_NET_BIND = "net_bind";
    public static final String EXTRA_NET_PEER = "net_peer";
    public static final String EXTRA_NET_DELAY = "net_delay";
    public static final String EXTRA_NET_SESSION_ID = "net_session_id";
    private String discPath = "";
    private boolean netplayEnabled = false;
    private int netSlot = 0;
    private String netBind = "0.0.0.0:7777";
    private String netPeer = "";
    private int netDelay = 2;
    private long netSessionId = 1;
    private WebView overlayWebView;
    private WifiManager.WifiLock wifiLock;

    public static native void nativeSetTouchButton(String code, boolean pressed);

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        Intent intent = getIntent();
        if (intent != null) {
            if (intent.hasExtra(EXTRA_DISC_PATH)) {
                discPath = intent.getStringExtra(EXTRA_DISC_PATH);
            }
            netplayEnabled = intent.getBooleanExtra(EXTRA_NETPLAY, false);
            netSlot = intent.getIntExtra(EXTRA_NET_SLOT, 0);
            String b = intent.getStringExtra(EXTRA_NET_BIND);
            if (b != null && !b.isEmpty()) netBind = b;
            String p = intent.getStringExtra(EXTRA_NET_PEER);
            if (p != null) netPeer = p;
            netDelay = intent.getIntExtra(EXTRA_NET_DELAY, 4);
            netSessionId = intent.getLongExtra(EXTRA_NET_SESSION_ID, 1L);
        }
        if (netplayEnabled) {
            acquireLowLatencyWifiLock();
        }
        setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE);
        super.onCreate(savedInstanceState);
        attachVirtualPadOverlay();
        enableImmersiveFullscreen();
    }

    @SuppressLint("SetJavaScriptEnabled")
    private void attachVirtualPadOverlay() {
        if (mLayout == null) return;
        overlayWebView = new WebView(this);
        overlayWebView.setBackgroundColor(Color.TRANSPARENT);
        overlayWebView.setLayerType(View.LAYER_TYPE_HARDWARE, null);
        WebSettings ws = overlayWebView.getSettings();
        ws.setJavaScriptEnabled(true);
        ws.setDomStorageEnabled(true);
        ws.setAllowFileAccess(true);
        overlayWebView.setWebViewClient(new WebViewClient());
        overlayWebView.addJavascriptInterface(new TouchBridge(), "PSXRecompBridge");
        overlayWebView.loadUrl("file:///android_asset/title/mk4_psxrecomp_title.html?gameplay=1");
        mLayout.addView(overlayWebView, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));
    }

    public class TouchBridge {
        @JavascriptInterface
        public void onTouchButton(String buttonCode, boolean isPressed) {
            nativeSetTouchButton(buttonCode, isPressed);
        }

        @JavascriptInterface
        public boolean getShowFps() {
            return getSharedPreferences("mmk4recomp_prefs", MODE_PRIVATE)
                    .getBoolean("show_fps", false);
        }
    }

    @SuppressWarnings("deprecation")
    private void acquireLowLatencyWifiLock() {
        try {
            WifiManager wm = (WifiManager) getApplicationContext().getSystemService(Context.WIFI_SERVICE);
            if (wm == null) return;
            int mode = (Build.VERSION.SDK_INT >= 29)
                    ? WifiManager.WIFI_MODE_FULL_LOW_LATENCY
                    : WifiManager.WIFI_MODE_FULL_HIGH_PERF;
            wifiLock = wm.createWifiLock(mode, "mk4_netplay_low_latency");
            wifiLock.setReferenceCounted(false);
            wifiLock.acquire();
        } catch (Exception ignored) {}
    }

    @Override
    protected void onDestroy() {
        if (wifiLock != null) {
            try {
                if (wifiLock.isHeld()) wifiLock.release();
            } catch (Exception ignored) {}
            wifiLock = null;
        }
        super.onDestroy();
    }

    @Override
    protected void onResume() {
        super.onResume();
        enableImmersiveFullscreen();
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) {
            enableImmersiveFullscreen();
        }
    }

    @Override
    public void setOrientationBis(int w, int h, boolean resizable, String hint) {
        setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE);
    }

    @SuppressWarnings("deprecation")
    private void enableImmersiveFullscreen() {
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN
                | WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        if (Build.VERSION.SDK_INT >= 28) {
            WindowManager.LayoutParams lp = getWindow().getAttributes();
            lp.layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
            getWindow().setAttributes(lp);
        }
        if (Build.VERSION.SDK_INT >= 30) {
            getWindow().setDecorFitsSystemWindows(false);
            WindowInsetsController controller = getWindow().getInsetsController();
            if (controller != null) {
                controller.hide(WindowInsets.Type.statusBars() | WindowInsets.Type.navigationBars());
                controller.setSystemBarsBehavior(
                        WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
            }
        } else {
            getWindow().getDecorView().setSystemUiVisibility(
                    View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                    | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                    | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                    | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                    | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                    | View.SYSTEM_UI_FLAG_FULLSCREEN);
        }
    }

    @Override
    protected String[] getLibraries() {
        return new String[] { "MMK4RECOMP" };
    }

    @Override
    protected String[] getArguments() {
        java.util.ArrayList<String> args = new java.util.ArrayList<String>();
        if (discPath != null && !discPath.isEmpty()) {
            args.add("--disc");
            args.add(discPath);
        }
        if (netplayEnabled && netPeer != null && !netPeer.isEmpty()) {
            args.add("--netplay");
            args.add("--net-slot");
            args.add(String.valueOf(netSlot));
            args.add("--net-bind");
            args.add(netBind);
            args.add("--net-peer");
            args.add(netPeer);
            args.add("--net-delay");
            args.add(String.valueOf(netDelay));
            args.add("--net-session-id");
            args.add(String.valueOf(netSessionId));
        }
        return args.toArray(new String[0]);
    }
}
