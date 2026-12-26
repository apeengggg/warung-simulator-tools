package com.warunglife.helper;

import android.app.Activity;
import android.app.ActivityManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.media.projection.MediaProjectionManager;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.webkit.JavascriptInterface;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.view.Window;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.List;

public class MainActivity extends Activity {
    private static final int REQ_PROJECTION = 1001;
    private static final int REQ_RECORDER = 1002;
    private WebView webView;
    private TrainingStore store;
    private String pendingCaptureCallback;
    private String pendingRecorderActivity;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        store = new TrainingStore(this);

        webView = new WebView(this);
        setContentView(webView);

        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setAllowFileAccess(true);
        settings.setBuiltInZoomControls(false);
        settings.setDisplayZoomControls(false);
        settings.setLoadWithOverviewMode(true);
        settings.setUseWideViewPort(true);

        webView.setWebViewClient(new WebViewClient());
        webView.addJavascriptInterface(new JsBridge(), "Android");
        webView.loadUrl("file:///android_asset/index.html");
    }

    @Override
    public void onBackPressed() {
        if (webView.canGoBack()) webView.goBack();
        else super.onBackPressed();
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_PROJECTION && resultCode == Activity.RESULT_OK && data != null) {
            Intent svc = new Intent(this, ScreenCaptureService.class);
            svc.putExtra("resultCode", resultCode);
            svc.putExtra("data", data);
            startForegroundService(svc);
            Toast.makeText(this, "Screen capture siap", Toast.LENGTH_SHORT).show();
            if (pendingCaptureCallback != null) {
                final String cb = pendingCaptureCallback;
                pendingCaptureCallback = null;
                new Handler(Looper.getMainLooper()).postDelayed(new Runnable() {
                    @Override public void run() { doCaptureAndOcr(cb); }
                }, 800);
            }
        } else if (requestCode == REQ_RECORDER && resultCode == Activity.RESULT_OK && data != null
                   && pendingRecorderActivity != null) {
            Intent svc = new Intent(this, RecorderService.class);
            svc.putExtra("resultCode", resultCode);
            svc.putExtra("data", data);
            svc.putExtra("activity", pendingRecorderActivity);
            startForegroundService(svc);
            Toast.makeText(this, "📼 Rekam " + pendingRecorderActivity + " mulai", Toast.LENGTH_SHORT).show();
            pendingRecorderActivity = null;
        }
    }

    private void doCaptureAndOcr(final String jsCallback) {
        if (ScreenCaptureService.instance == null) {
            runJs(jsCallback + "({error:'capture service belum siap'})");
            return;
        }
        ScreenCaptureService.instance.capture(new ScreenCaptureService.CaptureCallback() {
            @Override
            public void onCaptured(Bitmap bmp) {
                if (bmp == null) {
                    runJs(jsCallback + "({error:'gagal tangkap layar'})");
                    return;
                }
                OcrEngine.recognize(bmp, new OcrEngine.OcrCallback() {
                    @Override
                    public void onResult(String fullText, List<OcrEngine.TextBlock> blocks) {
                        try {
                            JSONArray arr = new JSONArray();
                            for (OcrEngine.TextBlock b : blocks) {
                                JSONObject o = new JSONObject();
                                o.put("text", b.text);
                                if (b.rect != null) {
                                    o.put("l", b.rect.left);
                                    o.put("t", b.rect.top);
                                    o.put("r", b.rect.right);
                                    o.put("b", b.rect.bottom);
                                }
                                arr.put(o);
                            }
                            JSONObject out = new JSONObject();
                            out.put("fullText", fullText);
                            out.put("blocks", arr);
                            runJs(jsCallback + "(" + out.toString() + ")");
                        } catch (JSONException e) {
                            runJs(jsCallback + "({error:'json fail'})");
                        }
                    }
                });
            }
        });
    }

    private void runJs(final String code) {
        runOnUiThread(new Runnable() {
            @Override public void run() { webView.evaluateJavascript(code, null); }
        });
    }

    public class JsBridge {
        @JavascriptInterface
        public boolean canDrawOverlay() { return Settings.canDrawOverlays(MainActivity.this); }

        @JavascriptInterface
        public void requestOverlayPermission() {
            Intent i = new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:" + getPackageName()));
            startActivity(i);
        }

        @JavascriptInterface
        public void startOverlay() {
            if (!Settings.canDrawOverlays(MainActivity.this)) {
                requestOverlayPermission();
                return;
            }
            startForegroundService(new Intent(MainActivity.this, OverlayService.class));
            Toast.makeText(MainActivity.this, "Floating button aktif", Toast.LENGTH_SHORT).show();
        }

        @JavascriptInterface
        public void stopOverlay() {
            Intent svc = new Intent(MainActivity.this, OverlayService.class);
            svc.setAction("STOP");
            startService(svc);
        }

        @JavascriptInterface
        public boolean isAccessibilityConnected() { return AutoTapService.instance != null; }

        @JavascriptInterface
        public void openAccessibility() {
            startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
        }

        @JavascriptInterface
        public boolean isCaptureReady() { return ScreenCaptureService.instance != null; }

        @JavascriptInterface
        public void captureAndOcr(String jsCallback) {
            if (ScreenCaptureService.instance != null) {
                doCaptureAndOcr(jsCallback);
                return;
            }
            pendingCaptureCallback = jsCallback;
            MediaProjectionManager mgr = (MediaProjectionManager)
                    getSystemService(Context.MEDIA_PROJECTION_SERVICE);
            startActivityForResult(mgr.createScreenCaptureIntent(), REQ_PROJECTION);
        }

        @JavascriptInterface
        public String listTemplates() {
            List<TrainingStore.Template> list = store.load();
            JSONArray a = new JSONArray();
            try {
                for (TrainingStore.Template t : list) a.put(t.toJson());
            } catch (JSONException ignored) {}
            return a.toString();
        }

        @JavascriptInterface
        public void addTemplate(String label, String keywords, String action, String note) {
            store.add(new TrainingStore.Template(label, keywords, action, note));
            Toast.makeText(MainActivity.this, "Template '" + label + "' disimpan", Toast.LENGTH_SHORT).show();
        }

        @JavascriptInterface
        public void removeTemplate(int idx) { store.removeAt(idx); }

        @JavascriptInterface
        public void setMacroPosition(String macroId, float x, float y) {
            getSharedPreferences("warung_helper", MODE_PRIVATE).edit()
                    .putFloat(macroId + "_x", x)
                    .putFloat(macroId + "_y", y)
                    .apply();
            Toast.makeText(MainActivity.this, macroId + " → " + (int)x + "," + (int)y,
                    Toast.LENGTH_SHORT).show();
        }

        @JavascriptInterface
        public String getMacroPosition(String macroId) {
            float x = getSharedPreferences("warung_helper", MODE_PRIVATE).getFloat(macroId + "_x", 0);
            float y = getSharedPreferences("warung_helper", MODE_PRIVATE).getFloat(macroId + "_y", 0);
            return x + "," + y;
        }

        @JavascriptInterface
        public void runMacroAt(float x, float y, int count, long delayMs) {
            if (AutoTapService.instance == null) {
                Toast.makeText(MainActivity.this, "Accessibility belum aktif", Toast.LENGTH_SHORT).show();
                return;
            }
            AutoTapService.instance.macroTap(x, y, count, delayMs);
        }

        @JavascriptInterface
        public void startScanner(long intervalMs) {
            if (ScreenCaptureService.instance == null) {
                captureAndOcr("window._scannerBootstrap");
                return;
            }
            ScreenCaptureService.instance.startScanner(intervalMs);
        }

        @JavascriptInterface
        public void stopScanner() {
            if (ScreenCaptureService.instance != null) {
                ScreenCaptureService.instance.stopScanner();
            }
        }

        @JavascriptInterface
        public boolean isScannerRunning() {
            return ScreenCaptureService.instance != null
                    && ScreenCaptureService.instance.isScanning();
        }

        @JavascriptInterface
        public void holdAt(float x, float y, long durationMs) {
            if (AutoTapService.instance == null) return;
            AutoTapService.instance.holdAt(x, y, durationMs);
        }

        @JavascriptInterface
        public void fishCast(float aimX, float aimY, long holdMs,
                             long waitMs, float catchX, float catchY) {
            if (AutoTapService.instance == null) return;
            AutoTapService.instance.fishCastSequence(aimX, aimY, holdMs, waitMs, catchX, catchY);
        }

        @JavascriptInterface
        public void swipe(float x1, float y1, float x2, float y2, long durationMs) {
            if (AutoTapService.instance == null) return;
            AutoTapService.instance.swipe(x1, y1, x2, y2, durationMs);
        }

        @JavascriptInterface
        public void startAutoFish(long holdMs, int maxCasts, String zoneLabel) {
            AutoFishLoop.start(holdMs, maxCasts, zoneLabel);
        }

        @JavascriptInterface
        public void stopAutoFish() {
            AutoFishLoop.stop();
        }

        @JavascriptInterface
        public boolean isAutoFishRunning() {
            return AutoFishLoop.isRunning();
        }

        @JavascriptInterface
        public int autoFishCasts() {
            return AutoFishLoop.getCastsDone();
        }

        @JavascriptInterface
        public void startRecording(String activity) {
            if (RecorderService.instance != null) {
                Toast.makeText(MainActivity.this, "Rekaman masih jalan — stop dulu", Toast.LENGTH_SHORT).show();
                return;
            }
            pendingRecorderActivity = activity;
            MediaProjectionManager mgr = (MediaProjectionManager)
                    getSystemService(Context.MEDIA_PROJECTION_SERVICE);
            startActivityForResult(mgr.createScreenCaptureIntent(), REQ_RECORDER);
        }

        @JavascriptInterface
        public void stopRecording() {
            Intent svc = new Intent(MainActivity.this, RecorderService.class);
            svc.setAction("STOP");
            startService(svc);
        }

        @JavascriptInterface
        public boolean isRecording() {
            return RecorderService.instance != null;
        }

        @JavascriptInterface
        public String recordingActivity() {
            return RecorderService.currentActivity == null ? "" : RecorderService.currentActivity;
        }
    }
}
