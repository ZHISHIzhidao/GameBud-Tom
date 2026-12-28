package com.gamebud.talkingtom;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.Manifest;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.webkit.JavascriptInterface;
import android.webkit.PermissionRequest;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Toast;

/**
 * GameBud 汤姆猫 · 单 Activity 容器
 * 原生层负责：系统版本检测 → 机型液态玻璃适配、系统 TTS 语音、摄像头权限与授权、全屏沉浸。
 */
public class MainActivity extends Activity {

    private static final int REQ_CAMERA = 1001;

    private WebView web;
    private VoiceBridge voice;
    private String envJson = "{}";

    @SuppressLint({"SetJavaScriptEnabled", "AddJavascriptInterface"})
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);

        try { envJson = DeviceEnv.detect(this); } catch (Throwable t) { envJson = "{}"; }

        try {
            web = new WebView(this);
        } catch (Throwable t) {
            Toast.makeText(this, "系统 WebView 组件不可用，无法启动界面", Toast.LENGTH_LONG).show();
            finish();
            return;
        }

        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setAllowFileAccess(true);
        s.setAllowContentAccess(true);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setTextZoom(100);
        s.setSupportZoom(false);
        s.setBuiltInZoomControls(false);
        s.setDisplayZoomControls(false);
        s.setJavaScriptCanOpenWindowsAutomatically(false);
        s.setLoadWithOverviewMode(false);
        s.setUseWideViewPort(false);
        if (Build.VERSION.SDK_INT >= 26) {
            try { s.setSafeBrowsingEnabled(false); } catch (Throwable ignored) {}
        }

        web.setBackgroundColor(Color.parseColor("#06101F"));
        web.setOverScrollMode(View.OVER_SCROLL_NEVER);
        web.setVerticalScrollBarEnabled(false);
        web.setHorizontalScrollBarEnabled(false);
        web.setLongClickable(false);
        web.setOnLongClickListener(new View.OnLongClickListener() {
            @Override public boolean onLongClick(View v) { return true; }
        });

        web.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, String url) {
                return true; /* 仅加载本地资源，禁止跳转外部网页 */
            }
        });

        web.setWebChromeClient(new WebChromeClient() {
            @Override
            public void onPermissionRequest(final PermissionRequest request) {
                runOnUiThread(new Runnable() {
                    @Override public void run() {
                        try {
                            String[] res = request.getResources();
                            for (String r : res) {
                                if (PermissionRequest.RESOURCE_VIDEO_CAPTURE.equals(r)
                                        && checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
                                    request.grant(new String[]{PermissionRequest.RESOURCE_VIDEO_CAPTURE});
                                    return;
                                }
                            }
                        } catch (Throwable ignored) {}
                        try { request.deny(); } catch (Throwable ignored) {}
                    }
                });
            }
        });

        voice = new VoiceBridge(this, new VoiceBridge.Callback() {
            @Override public void onJs(final String script) {
                runOnUiThread(new Runnable() {
                    @Override public void run() { runJs(script); }
                });
            }
        });

        web.addJavascriptInterface(new EnvBridge(), "AndroidEnv");
        web.addJavascriptInterface(voice, "AndroidVoice");
        web.addJavascriptInterface(new CamBridge(), "AndroidCam");

        setContentView(web);

        Window w = getWindow();
        w.addFlags(WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS);
        w.setStatusBarColor(Color.TRANSPARENT);
        w.setNavigationBarColor(Color.TRANSPARENT);
        hideSystemBars();

        web.loadUrl("file:///android_asset/index.html");
    }

    /** 原生环境信息桥：window.AndroidEnv.getEnv() */
    public class EnvBridge {
        @JavascriptInterface
        public String getEnv() { return envJson; }
    }

    /** 摄像头授权桥：window.AndroidCam.request() */
    public class CamBridge {
        @JavascriptInterface
        public void request() {
            runOnUiThread(new Runnable() {
                @Override public void run() { requestCamera(); }
            });
        }
    }

    private void requestCamera() {
        if (checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
            runJs("window.__camPermission && window.__camPermission(true)");
        } else {
            try {
                requestPermissions(new String[]{Manifest.permission.CAMERA}, REQ_CAMERA);
            } catch (Throwable t) {
                runJs("window.__camPermission && window.__camPermission(false)");
            }
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQ_CAMERA) {
            boolean ok = grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED;
            runJs("window.__camPermission && window.__camPermission(" + (ok ? "true" : "false") + ")");
        }
    }

    private void runJs(String script) {
        if (web == null || script == null) return;
        try {
            if (Build.VERSION.SDK_INT >= 19) web.evaluateJavascript(script, null);
        } catch (Throwable ignored) {}
    }

    private void hideSystemBars() {
        try {
            View decor = getWindow().getDecorView();
            decor.setSystemUiVisibility(
                    View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                            | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                            | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                            | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                            | View.SYSTEM_UI_FLAG_FULLSCREEN
                            | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
        } catch (Throwable ignored) {}
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) hideSystemBars();
    }

    @Override
    public void onBackPressed() {
        if (web == null) { super.onBackPressed(); return; }
        try {
            web.evaluateJavascript("(window.__onBack && window.__onBack()) ? 'true' : 'false'",
                    new android.webkit.ValueCallback<String>() {
                        @Override public void onReceiveValue(String value) {
                            if (!"true".equals(value)) finish();
                        }
                    });
        } catch (Throwable t) {
            super.onBackPressed();
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        try { if (web != null) web.onPause(); } catch (Throwable ignored) {}
    }

    @Override
    protected void onResume() {
        super.onResume();
        try { if (web != null) web.onResume(); } catch (Throwable ignored) {}
        hideSystemBars();
    }

    @Override
    protected void onDestroy() {
        try { if (voice != null) voice.shutdown(); } catch (Throwable ignored) {}
        try {
            if (web != null) {
                web.removeJavascriptInterface("AndroidEnv");
                web.removeJavascriptInterface("AndroidVoice");
                web.removeJavascriptInterface("AndroidCam");
                web.loadUrl("about:blank");
                web.destroy();
            }
        } catch (Throwable ignored) {}
        super.onDestroy();
    }
}
