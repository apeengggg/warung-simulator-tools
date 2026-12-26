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
import android.media.MediaRecorder;
import android.media.projection.MediaProjection;
import android.media.projection.MediaProjectionManager;
import android.os.Build;
import android.os.Environment;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.util.DisplayMetrics;
import android.util.Log;
import android.view.WindowManager;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.nio.ByteBuffer;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * In-app screen recorder (no 180s limit like adb screenrecord).
 * - MediaProjection + MediaRecorder → MP4 chunks per activity, per day.
 * - Chunks rotate every CHUNK_MINUTES to keep file sizes manageable.
 * - Output: /sdcard/warung-rec/{YYYY-MM-DD}/{activity}/{HHmmss}_N.mp4
 *
 * Start via Intent with extras:
 *   resultCode, data (MediaProjection permission result)
 *   activity (string, e.g., "mancing", "petik", "ojol", "warung", "kerja")
 */
public class RecorderService extends Service {
    private static final String TAG = "RecorderService";
    private static final String CHANNEL_ID = "warung_rec";
    private static final int NOTIF_ID = 3;
    private static final long CHUNK_MS = 10 * 60 * 1000; // rotate every 10 min

    public static RecorderService instance;
    public static String currentActivity;

    private MediaProjection projection;
    private MediaRecorder recorder;
    private VirtualDisplay virtualDisplay;
    private int screenW, screenH, screenDpi;
    private File outDir;
    private int chunkIdx;
    private Handler rotator;
    private String sessionStamp;

    // Periodic sampler (secondary virtual display → ImageReader)
    private VirtualDisplay sampleDisplay;
    private ImageReader sampleReader;
    private Handler samplerHandler;
    private Runnable samplerTick;
    private static final long SAMPLE_INTERVAL_MS = 3000;
    private int sampleW, sampleH;

    @Override
    public void onCreate() {
        super.onCreate();
        instance = this;
        DisplayMetrics dm = new DisplayMetrics();
        WindowManager wm = (WindowManager) getSystemService(WINDOW_SERVICE);
        wm.getDefaultDisplay().getRealMetrics(dm);
        screenW = dm.widthPixels;
        screenH = dm.heightPixels;
        screenDpi = dm.densityDpi;
        startFg();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent == null) return START_NOT_STICKY;
        String action = intent.getAction();
        if ("STOP".equals(action)) {
            stopRecording();
            stopSelf();
            return START_NOT_STICKY;
        }
        if ("SWITCH".equals(action)) {
            String newAct = intent.getStringExtra("activity");
            if (newAct != null) switchActivity(newAct);
            return START_STICKY;
        }
        int resultCode = intent.getIntExtra("resultCode", 0);
        Intent data = intent.getParcelableExtra("data");
        String activity = intent.getStringExtra("activity");
        if (resultCode == 0 || data == null || activity == null) {
            Log.e(TAG, "missing args");
            stopSelf();
            return START_NOT_STICKY;
        }
        MediaProjectionManager mgr = (MediaProjectionManager)
                getSystemService(MEDIA_PROJECTION_SERVICE);
        projection = mgr.getMediaProjection(resultCode, data);
        if (projection == null) { stopSelf(); return START_NOT_STICKY; }
        projection.registerCallback(new MediaProjection.Callback() {
            @Override public void onStop() { stopRecording(); }
        }, new Handler(Looper.getMainLooper()));
        setupActivity(activity);
        startChunk();
        startSampler();
        return START_STICKY;
    }

    /** Start periodic screen sampler that logs OCR text + color samples to JSONL. */
    private void startSampler() {
        if (projection == null) return;
        sampleW = screenW / 4; // very downscaled (640x300ish) for speed
        sampleH = screenH / 4;
        sampleW -= sampleW % 2;
        sampleH -= sampleH % 2;
        sampleReader = ImageReader.newInstance(sampleW, sampleH, PixelFormat.RGBA_8888, 2);
        sampleDisplay = projection.createVirtualDisplay("WarungSample",
                sampleW, sampleH, screenDpi,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                sampleReader.getSurface(), null, null);
        samplerHandler = new Handler(Looper.getMainLooper());
        samplerTick = new Runnable() {
            @Override public void run() {
                sampleOnce();
                if (sampleReader != null) samplerHandler.postDelayed(this, SAMPLE_INTERVAL_MS);
            }
        };
        samplerHandler.postDelayed(samplerTick, 1500);
    }

    private void sampleOnce() {
        if (sampleReader == null) return;
        Bitmap bmp = null;
        try (Image img = sampleReader.acquireLatestImage()) {
            if (img == null) return;
            Image.Plane[] planes = img.getPlanes();
            ByteBuffer buf = planes[0].getBuffer();
            int pixelStride = planes[0].getPixelStride();
            int rowStride = planes[0].getRowStride();
            int rowPadding = rowStride - pixelStride * sampleW;
            Bitmap tmp = Bitmap.createBitmap(
                    sampleW + rowPadding / pixelStride, sampleH,
                    Bitmap.Config.ARGB_8888);
            tmp.copyPixelsFromBuffer(buf);
            bmp = Bitmap.createBitmap(tmp, 0, 0, sampleW, sampleH);
            tmp.recycle();
        } catch (Exception e) {
            Log.e(TAG, "sample fail", e);
            return;
        }
        if (bmp == null) return;
        // Color sample at 9 grid points
        try {
            JSONArray colors = new JSONArray();
            int[] xs = {sampleW/6, sampleW/2, sampleW*5/6};
            int[] ys = {sampleH/6, sampleH/2, sampleH*5/6};
            for (int y : ys) for (int x : xs) {
                int p = bmp.getPixel(x, y);
                colors.put(String.format(Locale.US, "#%06X", (p & 0xFFFFFF)));
            }
            LogWriter.log("sample_colors", new JSONObject()
                    .put("grid", colors)
                    .put("w", sampleW)
                    .put("h", sampleH));
        } catch (Exception ignored) {}
        // Run OCR on the sample
        final Bitmap bmpFinal = bmp;
        OcrEngine.recognize(bmp, new OcrEngine.OcrCallback() {
            @Override
            public void onResult(String fullText, List<OcrEngine.TextBlock> blocks) {
                try {
                    LogWriter.log("sample_ocr", new JSONObject()
                            .put("text", fullText == null ? "" : fullText)
                            .put("blocks", blocks.size()));
                } catch (Exception ignored) {}
                bmpFinal.recycle();
            }
        });
    }

    private void stopSampler() {
        if (samplerHandler != null) samplerHandler.removeCallbacksAndMessages(null);
        if (sampleDisplay != null) { sampleDisplay.release(); sampleDisplay = null; }
        if (sampleReader != null) { sampleReader.close(); sampleReader = null; }
    }

    /** Set folder + stamp for given activity. Doesn't touch MediaProjection. */
    private void setupActivity(String activity) {
        // Close previous log if any
        LogWriter prev = LogWriter.getCurrent();
        if (prev != null) {
            try {
                prev.write("activity_switch_out", new JSONObject().put("from", currentActivity).put("to", activity));
            } catch (Exception ignored) {}
            prev.close();
        }
        currentActivity = activity;
        String day = new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date());
        File base = new File(Environment.getExternalStorageDirectory(), "warung-rec/" + day + "/" + activity);
        if (!base.exists()) base.mkdirs();
        outDir = base;
        sessionStamp = new SimpleDateFormat("HHmmss", Locale.US).format(new Date());
        chunkIdx = 0;
        // Start new log file
        File logFile = new File(outDir, sessionStamp + ".log.jsonl");
        LogWriter lw = new LogWriter(logFile);
        LogWriter.setCurrent(lw);
        try {
            lw.write("activity_start", new JSONObject()
                    .put("activity", activity)
                    .put("day", day)
                    .put("sessionStamp", sessionStamp));
        } catch (Exception ignored) {}
    }

    /** Switch logging to a new activity without losing MediaProjection permission.
     *  Called by overlay or JS when user picks a different activity. */
    public void switchActivity(String newActivity) {
        if (projection == null) {
            Log.w(TAG, "switchActivity but projection is null");
            return;
        }
        if (newActivity.equals(currentActivity)) return;
        // Stop current chunk cleanly
        if (rotator != null) rotator.removeCallbacksAndMessages(null);
        try {
            if (recorder != null) {
                recorder.stop();
                recorder.release();
                recorder = null;
            }
        } catch (Exception e) { Log.e(TAG, "stop fail during switch", e); }
        if (virtualDisplay != null) { virtualDisplay.release(); virtualDisplay = null; }
        // Start new chunk in new activity folder
        setupActivity(newActivity);
        startChunk();
        Toast.makeText(this, "📼 Switch → " + newActivity, Toast.LENGTH_SHORT).show();
    }

    private void startChunk() {
        try {
            LogWriter.log("chunk_start", "idx", String.valueOf(chunkIdx), "activity", currentActivity);
            recorder = new MediaRecorder();
            recorder.setVideoSource(MediaRecorder.VideoSource.SURFACE);
            recorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4);
            File out = new File(outDir, sessionStamp + "_" + chunkIdx + ".mp4");
            recorder.setOutputFile(out.getAbsolutePath());
            // Downscale to half for faster encoding + smaller file
            int rw = screenW / 2, rh = screenH / 2;
            // Enforce even dims
            rw -= rw % 2; rh -= rh % 2;
            recorder.setVideoSize(rw, rh);
            recorder.setVideoEncoder(MediaRecorder.VideoEncoder.H264);
            recorder.setVideoEncodingBitRate(4 * 1024 * 1024);
            recorder.setVideoFrameRate(24);
            recorder.prepare();

            virtualDisplay = projection.createVirtualDisplay(
                    "WarungRec_" + chunkIdx,
                    rw, rh, screenDpi,
                    DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                    recorder.getSurface(), null, null);
            recorder.start();
            Log.i(TAG, "Chunk " + chunkIdx + " recording to " + out.getName());
            rotator = new Handler(Looper.getMainLooper());
            rotator.postDelayed(new Runnable() {
                @Override public void run() { rotateChunk(); }
            }, CHUNK_MS);
        } catch (Exception e) {
            Log.e(TAG, "startChunk fail", e);
            stopRecording();
            stopSelf();
        }
    }

    private void rotateChunk() {
        if (recorder == null) return;
        try {
            recorder.stop();
            recorder.release();
            recorder = null;
            if (virtualDisplay != null) { virtualDisplay.release(); virtualDisplay = null; }
            chunkIdx++;
            startChunk();
        } catch (Exception e) {
            Log.e(TAG, "rotate fail", e);
        }
    }

    private void stopRecording() {
        stopSampler();
        if (rotator != null) rotator.removeCallbacksAndMessages(null);
        try {
            if (recorder != null) {
                recorder.stop();
                recorder.release();
                recorder = null;
            }
        } catch (Exception ignored) {}
        if (virtualDisplay != null) { virtualDisplay.release(); virtualDisplay = null; }
        if (projection != null) { projection.stop(); projection = null; }
        LogWriter lw = LogWriter.getCurrent();
        if (lw != null) {
            try {
                lw.write("activity_stop", new JSONObject().put("totalChunks", chunkIdx + 1));
            } catch (Exception ignored) {}
            lw.close();
            LogWriter.setCurrent(null);
        }
        Toast.makeText(this, "📼 Rekaman " + currentActivity + " selesai (" + (chunkIdx+1) + " chunk)", Toast.LENGTH_LONG).show();
    }

    private void startFg() {
        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel ch = new NotificationChannel(CHANNEL_ID, "Warung Recorder",
                    NotificationManager.IMPORTANCE_LOW);
            nm.createNotificationChannel(ch);
        }
        Notification n = new Notification.Builder(this, CHANNEL_ID)
                .setContentTitle("Rekaman warung aktif")
                .setContentText("Merekam layar untuk analisa")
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

    @Override public IBinder onBind(Intent intent) { return null; }

    @Override public void onDestroy() {
        instance = null;
        super.onDestroy();
    }
}
