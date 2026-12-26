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
        Path path = new Path();
        path.moveTo(x, y);
        GestureDescription.StrokeDescription stroke =
                new GestureDescription.StrokeDescription(path, 0, 50);
        GestureDescription gesture = new GestureDescription.Builder()
                .addStroke(stroke)
                .build();
        dispatchGesture(gesture, null, null);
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
