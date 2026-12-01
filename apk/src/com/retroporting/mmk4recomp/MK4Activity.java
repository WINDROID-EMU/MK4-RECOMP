package com.retroporting.mmk4recomp;

import android.annotation.SuppressLint;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.graphics.Color;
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
    private String discPath = "";
    private WebView overlayWebView;

    public static native void nativeSetTouchButton(String code, boolean pressed);

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        Intent intent = getIntent();
        if (intent != null && intent.hasExtra(EXTRA_DISC_PATH)) {
            discPath = intent.getStringExtra(EXTRA_DISC_PATH);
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
        if (discPath != null && !discPath.isEmpty()) {
            return new String[] { "--disc", discPath };
        }
        return new String[0];
    }
}
