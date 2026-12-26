package com.warunglife.helper;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.PixelFormat;
import android.hardware.display.DisplayManager;
import android.hardware.display.VirtualDisplay;
import android.media.Image;
import android.media.ImageReader;
import android.media.projection.MediaProjection;
import android.media.projection.MediaProjectionManager;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.util.DisplayMetrics;
import android.util.Log;
import android.view.WindowManager;
import android.widget.Toast;

import java.nio.ByteBuffer;
import java.util.List;

/**
 * Foreground service hosting a MediaProjection, used to grab a single screenshot
 * for OCR training/matching. Call ScreenCaptureService.capture() to get the next
 * frame as a Bitmap via callback.
 */
public class ScreenCaptureService extends Service {
    private static final String TAG = "ScreenCaptureService";
    private static final String CHANNEL_ID = "warung_capture";
    private static final int NOTIF_ID = 2;

    public static ScreenCaptureService instance;

    private MediaProjection projection;
    private VirtualDisplay virtualDisplay;
    private ImageReader imageReader;
    private int screenW, screenH, screenDpi;

    public interface CaptureCallback {
        void onCaptured(Bitmap bmp);
    }

    @Override
    public void onCreate() {
        super.onCreate();
        instance = this;
        startFg();
        DisplayMetrics dm = new DisplayMetrics();
        WindowManager wm = (WindowManager) getSystemService(WINDOW_SERVICE);
        wm.getDefaultDisplay().getRealMetrics(dm);
        screenW = dm.widthPixels;
        screenH = dm.heightPixels;
        screenDpi = dm.densityDpi;
    }

    private void startFg() {
        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel ch = new NotificationChannel(CHANNEL_ID,
                    "Warung Screen Capture", NotificationManager.IMPORTANCE_MIN);
            nm.createNotificationChannel(ch);
        }
        Notification n = new Notification.Builder(this, CHANNEL_ID)
                .setContentTitle("Capture layar aktif")
                .setContentText("Dipakai untuk OCR training")
                .setSmallIcon(android.R.drawable.ic_menu_camera)
                .setOngoing(true)
                .build();
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIF_ID, n,
                    android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION);
        } else {
            startForeground(NOTIF_ID, n);
        }
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent == null) return START_NOT_STICKY;
        int resultCode = intent.getIntExtra("resultCode", 0);
        Intent data = intent.getParcelableExtra("data");
        if (resultCode == 0 || data == null) {
            Log.e(TAG, "no projection data");
            return START_NOT_STICKY;
        }
        MediaProjectionManager mgr = (MediaProjectionManager)
                getSystemService(MEDIA_PROJECTION_SERVICE);
        projection = mgr.getMediaProjection(resultCode, data);
        if (projection == null) {
            Log.e(TAG, "projection null");
            stopSelf();
            return START_NOT_STICKY;
        }

        projection.registerCallback(new MediaProjection.Callback() {
            @Override public void onStop() {
                cleanupProjection();
            }
        }, new Handler(Looper.getMainLooper()));

        imageReader = ImageReader.newInstance(screenW, screenH,
                PixelFormat.RGBA_8888, 2);
        virtualDisplay = projection.createVirtualDisplay("WarungCapture",
                screenW, screenH, screenDpi,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                imageReader.getSurface(), null, null);
        return START_STICKY;
    }

    public void capture(final CaptureCallback cb) {
        if (imageReader == null) {
            cb.onCaptured(null);
            return;
        }
        new Handler(Looper.getMainLooper()).postDelayed(new Runnable() {
            @Override
            public void run() {
                try (Image img = imageReader.acquireLatestImage()) {
                    if (img == null) {
                        cb.onCaptured(null);
                        return;
                    }
                    Image.Plane[] planes = img.getPlanes();
                    ByteBuffer buf = planes[0].getBuffer();
                    int pixelStride = planes[0].getPixelStride();
                    int rowStride = planes[0].getRowStride();
                    int rowPadding = rowStride - pixelStride * screenW;
                    Bitmap bmp = Bitmap.createBitmap(
                            screenW + rowPadding / pixelStride, screenH,
                            Bitmap.Config.ARGB_8888);
                    bmp.copyPixelsFromBuffer(buf);
                    Bitmap out = Bitmap.createBitmap(bmp, 0, 0, screenW, screenH);
                    bmp.recycle();
                    cb.onCaptured(out);
                } catch (Exception e) {
                    Log.e(TAG, "capture fail", e);
                    cb.onCaptured(null);
                }
            }
        }, 150);
    }

    private void cleanupProjection() {
        if (virtualDisplay != null) { virtualDisplay.release(); virtualDisplay = null; }
        if (imageReader != null) { imageReader.close(); imageReader = null; }
        projection = null;
    }

    // ───────── Periodic Scanner (OCR + Template match) ─────────

    private Handler scanHandler;
    private Runnable scanTick;
    private boolean scanRunning = false;
    private long lastMatchTime = 0;
    private String lastMatchLabel = null;
    private long intervalMs = 3000;
    private long cooldownMs = 5000; // same template wont fire again within this

    public boolean isScanning() { return scanRunning; }

    public void startScanner(long intervalMs) {
        if (scanRunning) return;
        if (intervalMs > 0) this.intervalMs = intervalMs;
        scanHandler = new Handler(Looper.getMainLooper());
        scanTick = new Runnable() {
            @Override public void run() {
                scanOnce();
                if (scanRunning) scanHandler.postDelayed(this, ScreenCaptureService.this.intervalMs);
            }
        };
        scanRunning = true;
        scanHandler.post(scanTick);
        Toast.makeText(this, "Scanner aktif (" + (intervalMs/1000) + "s/scan)", Toast.LENGTH_SHORT).show();
    }

    public void stopScanner() {
        scanRunning = false;
        if (scanHandler != null && scanTick != null) scanHandler.removeCallbacks(scanTick);
        Toast.makeText(this, "Scanner berhenti", Toast.LENGTH_SHORT).show();
    }

    private void scanOnce() {
        if (!scanRunning || imageReader == null) return;
        capture(new CaptureCallback() {
            @Override
            public void onCaptured(Bitmap bmp) {
                if (bmp == null) return;
                OcrEngine.recognize(bmp, new OcrEngine.OcrCallback() {
                    @Override
                    public void onResult(String fullText, List<OcrEngine.TextBlock> blocks) {
                        if (fullText == null || fullText.isEmpty()) return;
                        TrainingStore store = new TrainingStore(ScreenCaptureService.this);
                        TrainingStore.Template t = store.findMatch(fullText);
                        if (t == null) return;
                        // cooldown: same label won't retrigger within cooldownMs
                        long now = System.currentTimeMillis();
                        if (t.label.equals(lastMatchLabel) && (now - lastMatchTime) < cooldownMs) return;
                        lastMatchLabel = t.label;
                        lastMatchTime = now;
                        executeAction(t);
                    }
                });
            }
        });
    }

    private void executeAction(TrainingStore.Template t) {
        if (t.action == null) return;
        String act = t.action;
        Log.i(TAG, "Match " + t.label + " → " + act);
        if (act.startsWith("toast:")) {
            Toast.makeText(this, "🎯 " + t.label + " — " + act.substring(6), Toast.LENGTH_SHORT).show();
        } else if (act.startsWith("macro:")) {
            String macroId = act.substring(6);
            runMacroById(macroId, t.label);
        } else if (act.startsWith("tap:")) {
            String[] xy = act.substring(4).split(",");
            try {
                float x = Float.parseFloat(xy[0].trim());
                float y = Float.parseFloat(xy[1].trim());
                if (AutoTapService.instance != null) AutoTapService.instance.tapAt(x, y);
            } catch (Exception ignored) {}
        }
    }

    private void runMacroById(String macroId, String label) {
        if (AutoTapService.instance == null) return;
        android.content.SharedPreferences prefs = getSharedPreferences("warung_helper", MODE_PRIVATE);
        if ("harvest_trees".equals(macroId)) {
            float[] seq = {
                    prefs.getFloat("tree1_x", 0), prefs.getFloat("tree1_y", 0),
                    prefs.getFloat("tree2_x", 0), prefs.getFloat("tree2_y", 0),
                    prefs.getFloat("tree3_x", 0), prefs.getFloat("tree3_y", 0),
                    prefs.getFloat("tree4_x", 0), prefs.getFloat("tree4_y", 0),
            };
            AutoTapService.instance.macroSequence(seq, 1500);
        } else {
            float x = prefs.getFloat(macroId + "_x", 0);
            float y = prefs.getFloat(macroId + "_y", 0);
            if (x > 0 || y > 0) {
                int n = "fish_cast".equals(macroId) ? 1 : 1;
                AutoTapService.instance.tapAt(x, y);
            }
        }
        Toast.makeText(this, "🤖 " + label + " → " + macroId, Toast.LENGTH_SHORT).show();
    }

    @Override
    public void onDestroy() {
        cleanupProjection();
        instance = null;
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) { return null; }
}
