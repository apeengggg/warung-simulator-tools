package com.warunglife.helper;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.GestureDescription;
import android.content.Intent;
import android.graphics.Path;
import android.os.Handler;
import android.os.Looper;
import android.view.accessibility.AccessibilityEvent;
import android.util.Log;

public class AutoTapService extends AccessibilityService {
    private static final String TAG = "AutoTapService";
    public static AutoTapService instance;

    @Override
    protected void onServiceConnected() {
        super.onServiceConnected();
        instance = this;
        Log.i(TAG, "AccessibilityService connected");
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
    }

    @Override
    public void onInterrupt() {
    }

    @Override
    public boolean onUnbind(Intent intent) {
        instance = null;
        return super.onUnbind(intent);
    }

    /** Tap at (x,y) in screen coords. Called by OverlayService. */
    public void tapAt(float x, float y) {
        LogWriter.log("auto_tap", "x", String.valueOf((int)x), "y", String.valueOf((int)y));
        Path path = new Path();
        path.moveTo(x, y);
        GestureDescription.StrokeDescription stroke =
                new GestureDescription.StrokeDescription(path, 0, 50);
        GestureDescription gesture = new GestureDescription.Builder()
                .addStroke(stroke)
                .build();
        dispatchGesture(gesture, null, null);
    }

    /** Hold at (x,y) for durationMs then auto-release. Used for fishing aim-and-cast. */
    public void holdAt(float x, float y, long durationMs) {
        if (durationMs < 50) durationMs = 50;
        if (durationMs > 55000) durationMs = 55000;
        LogWriter.log("auto_hold", "x", String.valueOf((int)x), "y", String.valueOf((int)y), "ms", String.valueOf(durationMs));
        Path path = new Path();
        path.moveTo(x, y);
        GestureDescription.StrokeDescription stroke =
                new GestureDescription.StrokeDescription(path, 0, durationMs);
        GestureDescription gesture = new GestureDescription.Builder()
                .addStroke(stroke)
                .build();
        dispatchGesture(gesture, null, null);
    }

    /** Swipe from (x1,y1) to (x2,y2) over durationMs. */
    public void swipe(float x1, float y1, float x2, float y2, long durationMs) {
        Path path = new Path();
        path.moveTo(x1, y1);
        path.lineTo(x2, y2);
        GestureDescription.StrokeDescription stroke =
                new GestureDescription.StrokeDescription(path, 0, Math.max(50, durationMs));
        GestureDescription gesture = new GestureDescription.Builder()
                .addStroke(stroke)
                .build();
        dispatchGesture(gesture, null, null);
    }

    /** Fishing: hold aim for holdMs, release (cast), wait for bite, tap catch zone. */
    public void fishCastSequence(float aimX, float aimY, long holdMs,
                                  long waitMs, final float catchX, final float catchY) {
        holdAt(aimX, aimY, holdMs);
        new Handler(Looper.getMainLooper()).postDelayed(new Runnable() {
            @Override public void run() { tapAt(catchX, catchY); }
        }, holdMs + waitMs);
    }

    /** Repeat tap n times at (x,y) with delayMs between each. */
    public void macroTap(final float x, final float y, final int n, final long delayMs) {
        final Handler h = new Handler(Looper.getMainLooper());
        for (int i = 0; i < n; i++) {
            h.postDelayed(new Runnable() {
                @Override
                public void run() {
                    tapAt(x, y);
                }
            }, i * delayMs);
        }
    }

    /** Sequence of taps at different positions. positions = flat [x1,y1,x2,y2,...] */
    public void macroSequence(final float[] positions, final long delayMs) {
        final Handler h = new Handler(Looper.getMainLooper());
        for (int i = 0; i < positions.length / 2; i++) {
            final float x = positions[i*2];
            final float y = positions[i*2 + 1];
            h.postDelayed(new Runnable() {
                @Override
                public void run() {
                    tapAt(x, y);
                }
            }, i * delayMs);
        }
    }
}
