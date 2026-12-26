package com.warunglife.helper;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.widget.Toast;

/**
 * Auto-fishing state machine:
 *
 *   AIMING  → find black dot (fish) on water → cast dynamically to its X,
 *             map dot Y to hold duration (deeper = longer hold = further cast).
 *   WAITING → poll for yellow "!" bite indicator anywhere on screen.
 *             On detect → tap yellow spot + tap fish_cast center → FIGHTING.
 *   FIGHTING → scan tension bar area for red/yellow/green dominant color.
 *             GREEN/YELLOW: burst tap (pull / tarik).
 *             RED: pause (ulur, give slack).
 *             No bar visible for N consecutive polls → fish caught → AIMING.
 *
 *   Loops until maxCasts or stop().
 */
public class AutoFishLoop {
    private static final String TAG = "AutoFishLoop";

    // Timing
    private static final long POLL_AIM_MS = 50;
    private static final long POLL_BITE_MS = 40;
    private static final long POLL_FIGHT_MS = 60;
    private static final long BITE_TIMEOUT_MS = 15000;
    private static final long FIGHT_TIMEOUT_MS = 45000;
    private static final long HOOK_TO_FIGHT_DELAY_MS = 300;

    // Yellow "!" detection
    private static final int Y_MIN_R = 200, Y_MIN_G = 170, Y_MAX_B = 130;
    private static final int YELLOW_MIN_CLUSTER = 3;
    private static final int YELLOW_STEP = 6;

    // Fish dot detection — black (regular) OR gold (ikan dewa, legendary)
    private static final int BLACK_MAX_R = 75, BLACK_MAX_G = 75, BLACK_MAX_B = 95;
    private static final int GOLD_MIN_R = 190, GOLD_MIN_G = 140, GOLD_MAX_B = 95;
    private static final int FISH_MIN_CLUSTER = 5;
    private static final int FISH_STEP = 10;

    // Tension bar color detection
    private static final int T_RED_MIN_R = 190, T_RED_MAX_G = 100, T_RED_MAX_B = 100;
    private static final int T_GREEN_MAX_R = 140, T_GREEN_MIN_G = 170, T_GREEN_MAX_B = 140;
    private static final int T_YELLOW_MIN_R = 200, T_YELLOW_MIN_G = 170, T_YELLOW_MAX_B = 100;
    private static final int TENSION_STEP = 6;
    private static final int NO_BAR_CONFIRM_POLLS = 10; // ~600ms no color = caught

    enum State { AIMING, WAITING_BITE, FIGHTING }
    private static volatile State state = State.AIMING;

    private static volatile boolean running = false;
    private static final Handler handler = new Handler(Looper.getMainLooper());
    private static long stateStartTime;
    private static int castsDone;
    private static int maxCasts;
    private static long fallbackHoldMs;
    private static String zoneLabel;
    private static Context ctx;
    private static int noBarCount;

    public static boolean isRunning() { return running; }
    public static int getCastsDone() { return castsDone; }
    public static String getState() { return state.name(); }

    public static void start(long holdMsArg, int maxCastsArg, String zoneLabelArg) {
        if (running) return;
        if (AutoTapService.instance == null) { toastOnce("❌ Accessibility belum aktif"); return; }
        if (ScreenCaptureService.instance == null) { toastOnce("❌ Screen capture belum aktif. Tap Tangkap OCR dulu."); return; }
        running = true;
        castsDone = 0;
        maxCasts = maxCastsArg;
        fallbackHoldMs = holdMsArg;
        zoneLabel = zoneLabelArg;
        ctx = ScreenCaptureService.instance;
        state = State.AIMING;
        toast("🎣 Auto-mancing START (" + zoneLabel + ", max " + maxCasts + ")");
        enterAiming();
    }

    public static void stop() {
        if (!running) return;
        running = false;
        handler.removeCallbacksAndMessages(null);
        toast("🛑 Auto-mancing stop (" + castsDone + " lempar)");
    }

    // ─────────────────── AIMING ───────────────────
    private static void enterAiming() {
        if (!running) return;
        if (castsDone >= maxCasts) { stop(); return; }
        state = State.AIMING;
        stateStartTime = System.currentTimeMillis();
        aimTick();
    }

    private static void aimTick() {
        if (!running || state != State.AIMING) return;
        ScreenCaptureService.instance.capture(new ScreenCaptureService.CaptureCallback() {
            @Override
            public void onCaptured(Bitmap bmp) {
                if (!running) return;
                int[] dot = null;
                int w = 0, h = 0;
                if (bmp != null) {
                    w = bmp.getWidth(); h = bmp.getHeight();
                    dot = findBlackDotCluster(bmp);
                    bmp.recycle();
                }
                SharedPreferences prefs = ctx.getSharedPreferences("warung_helper", Context.MODE_PRIVATE);
                float holdY = prefs.getFloat("fish_cast_y", 850f);
                float holdX;
                long holdMs;
                if (dot != null) {
                    holdX = dot[0];
                    holdMs = mapYtoHoldMs(dot[1], h);
                    Log.i(TAG, "Dot at (" + dot[0] + "," + dot[1] + ") → holdMs=" + holdMs);
                    LogWriter.log("fish_dot_found", "x", String.valueOf(dot[0]), "y", String.valueOf(dot[1]), "holdMs", String.valueOf(holdMs));
                } else {
                    holdX = prefs.getFloat("fish_cast_x", 1400f);
                    holdMs = fallbackHoldMs;
                    Log.i(TAG, "No dot → fallback holdMs=" + holdMs);
                    LogWriter.log("fish_no_dot", "fallbackHoldMs", String.valueOf(holdMs));
                }
                AutoTapService.instance.holdAt(holdX, holdY, holdMs);
                castsDone++;
                handler.postDelayed(new Runnable() {
                    @Override public void run() { enterWaitingBite(); }
                }, holdMs + 400);
            }
        });
    }

    private static long mapYtoHoldMs(int y, int h) {
        float r = (float) y / h;
        if (r < 0.42f) return 4500;
        if (r < 0.52f) return 3200;
        if (r < 0.62f) return 2000;
        if (r < 0.72f) return 1000;
        return 500;
    }

    // ─────────────────── WAITING_BITE ───────────────────
    private static void enterWaitingBite() {
        if (!running) return;
        state = State.WAITING_BITE;
        stateStartTime = System.currentTimeMillis();
        biteTick();
    }

    private static void biteTick() {
        if (!running || state != State.WAITING_BITE) return;
        if (System.currentTimeMillis() - stateStartTime > BITE_TIMEOUT_MS) {
            Log.i(TAG, "Bite timeout → recast");
            enterAiming();
            return;
        }
        ScreenCaptureService.instance.capture(new ScreenCaptureService.CaptureCallback() {
            @Override
            public void onCaptured(Bitmap bmp) {
                if (!running) return;
                if (bmp == null) { handler.postDelayed(new Runnable(){@Override public void run(){biteTick();}}, POLL_BITE_MS); return; }
                int[] yellow = findYellowCluster(bmp);
                int w = bmp.getWidth(), h = bmp.getHeight();
                bmp.recycle();
                if (yellow != null) {
                    Log.i(TAG, "BITE ! at (" + yellow[0] + "," + yellow[1] + ")");
                    LogWriter.log("fish_bite_detected", "x", String.valueOf(yellow[0]), "y", String.valueOf(yellow[1]));
                    // Hook: tap yellow location + center as fallback
                    AutoTapService.instance.tapAt(yellow[0], yellow[1]);
                    final float cx = ctx.getSharedPreferences("warung_helper", Context.MODE_PRIVATE)
                            .getFloat("fish_cast_x", w/2f);
                    final float cy = ctx.getSharedPreferences("warung_helper", Context.MODE_PRIVATE)
                            .getFloat("fish_cast_y", h/2f);
                    handler.postDelayed(new Runnable(){@Override public void run(){
                        if (!running) return;
                        AutoTapService.instance.tapAt(cx, cy);
                    }}, 50);
                    toast("🎯 Nyambar!");
                    handler.postDelayed(new Runnable(){@Override public void run(){ enterFighting(); }}, HOOK_TO_FIGHT_DELAY_MS);
                    return;
                }
                handler.postDelayed(new Runnable(){@Override public void run(){biteTick();}}, POLL_BITE_MS);
            }
        });
    }

    // ─────────────────── FIGHTING ───────────────────
    private static void enterFighting() {
        if (!running) return;
        state = State.FIGHTING;
        stateStartTime = System.currentTimeMillis();
        noBarCount = 0;
        fightTick();
    }

    private static void fightTick() {
        if (!running || state != State.FIGHTING) return;
        if (System.currentTimeMillis() - stateStartTime > FIGHT_TIMEOUT_MS) {
            Log.i(TAG, "Fight timeout → back to aim");
            enterAiming();
            return;
        }
        ScreenCaptureService.instance.capture(new ScreenCaptureService.CaptureCallback() {
            @Override
            public void onCaptured(Bitmap bmp) {
                if (!running) return;
                if (bmp == null) { handler.postDelayed(new Runnable(){@Override public void run(){fightTick();}}, POLL_FIGHT_MS); return; }
                int tension = readTension(bmp);
                int w = bmp.getWidth(), h = bmp.getHeight();
                bmp.recycle();
                if (tension == 3) { // no bar = probably caught
                    noBarCount++;
                    if (noBarCount >= NO_BAR_CONFIRM_POLLS) {
                        Log.i(TAG, "Fish caught (no tension bar)");
                        LogWriter.log("fish_caught", "castsSoFar", String.valueOf(castsDone));
                        toast("🐟 Caught!");
                        enterAiming();
                        return;
                    }
                } else {
                    noBarCount = 0;
                    LogWriter.log("fish_tension", "state", tension == 0 ? "GREEN" : tension == 1 ? "YELLOW" : "RED");
                }
                SharedPreferences prefs = ctx.getSharedPreferences("warung_helper", Context.MODE_PRIVATE);
                float pullX = prefs.getFloat("fish_cast_x", w/2f);
                float pullY = prefs.getFloat("fish_cast_y", h/2f);
                long nextDelay = POLL_FIGHT_MS;
                switch (tension) {
                    case 0: // GREEN — safe, pull aggressively
                        AutoTapService.instance.holdAt(pullX, pullY, 100);
                        nextDelay = 60;
                        break;
                    case 1: // YELLOW — moderate, pull less
                        AutoTapService.instance.holdAt(pullX, pullY, 60);
                        nextDelay = 100;
                        break;
                    case 2: // RED — danger, ulur (don't tap)
                        nextDelay = 120;
                        break;
                    case 3: // No bar — wait for confirm
                        nextDelay = 60;
                        break;
                }
                handler.postDelayed(new Runnable(){@Override public void run(){fightTick();}}, nextDelay);
            }
        });
    }

    // ─────────────────── Detectors ───────────────────

    /** Find fish dot cluster — scan for BLACK or GOLD dots on water. Prefers whichever cluster is larger. */
    private static int[] findBlackDotCluster(Bitmap bmp) {
        int w = bmp.getWidth(), h = bmp.getHeight();
        int yStart = (int)(h * 0.30);
        int yEnd = (int)(h * 0.75);
        int xStart = (int)(w * 0.15);
        int xEnd = (int)(w * 0.85);
        int blackCount = 0, goldCount = 0;
        long bSumX = 0, bSumY = 0, gSumX = 0, gSumY = 0;
        for (int y = yStart; y < yEnd; y += FISH_STEP) {
            for (int x = xStart; x < xEnd; x += FISH_STEP) {
                int p = bmp.getPixel(x, y);
                int r = (p >> 16) & 0xff, g = (p >> 8) & 0xff, b = p & 0xff;
                if (r <= BLACK_MAX_R && g <= BLACK_MAX_G && b <= BLACK_MAX_B) {
                    blackCount++; bSumX += x; bSumY += y;
                } else if (r >= GOLD_MIN_R && g >= GOLD_MIN_G && b <= GOLD_MAX_B && r >= g) {
                    goldCount++; gSumX += x; gSumY += y;
                }
            }
        }
        // Prefer gold (rare/legendary) if detected
        if (goldCount >= FISH_MIN_CLUSTER) {
            Log.i(TAG, "GOLD fish cluster found (count=" + goldCount + ")");
            return new int[]{ (int)(gSumX / goldCount), (int)(gSumY / goldCount) };
        }
        if (blackCount >= FISH_MIN_CLUSTER) {
            return new int[]{ (int)(bSumX / blackCount), (int)(bSumY / blackCount) };
        }
        return null;
    }

    /** Scan screen for yellow "!" cluster. Returns center coord or null. */
    private static int[] findYellowCluster(Bitmap bmp) {
        int w = bmp.getWidth(), h = bmp.getHeight();
        int yStart = (int)(h * 0.10);
        int yEnd = (int)(h * 0.75);
        int xStart = (int)(w * 0.15);
        int xEnd = (int)(w * 0.85);
        int count = 0;
        long sumX = 0, sumY = 0;
        for (int y = yStart; y < yEnd; y += YELLOW_STEP) {
            for (int x = xStart; x < xEnd; x += YELLOW_STEP) {
                int p = bmp.getPixel(x, y);
                int r = (p >> 16) & 0xff, g = (p >> 8) & 0xff, b = p & 0xff;
                if (r >= Y_MIN_R && g >= Y_MIN_G && b <= Y_MAX_B) {
                    count++;
                    sumX += x;
                    sumY += y;
                }
            }
        }
        if (count < YELLOW_MIN_CLUSTER) return null;
        return new int[]{ (int)(sumX / count), (int)(sumY / count) };
    }

    /** Read tension bar. Returns: 0=GREEN, 1=YELLOW, 2=RED, 3=NO BAR. */
    private static int readTension(Bitmap bmp) {
        int w = bmp.getWidth(), h = bmp.getHeight();
        // Scan top-center area (tension bar usually at top during fight)
        int yStart = (int)(h * 0.03);
        int yEnd = (int)(h * 0.25);
        int xStart = (int)(w * 0.20);
        int xEnd = (int)(w * 0.80);
        int redC = 0, greenC = 0, yellowC = 0;
        for (int y = yStart; y < yEnd; y += TENSION_STEP) {
            for (int x = xStart; x < xEnd; x += TENSION_STEP) {
                int p = bmp.getPixel(x, y);
                int r = (p >> 16) & 0xff, g = (p >> 8) & 0xff, b = p & 0xff;
                if (r >= T_RED_MIN_R && g <= T_RED_MAX_G && b <= T_RED_MAX_B) redC++;
                else if (r <= T_GREEN_MAX_R && g >= T_GREEN_MIN_G && b <= T_GREEN_MAX_B) greenC++;
                else if (r >= T_YELLOW_MIN_R && g >= T_YELLOW_MIN_G && b <= T_YELLOW_MAX_B) yellowC++;
            }
        }
        int total = redC + greenC + yellowC;
        if (total < 8) return 3; // No tension bar visible
        if (redC > greenC && redC > yellowC) return 2;
        if (yellowC > greenC) return 1;
        return 0;
    }

    private static void toast(final String msg) {
        handler.post(new Runnable() {
            @Override public void run() {
                if (ctx != null) Toast.makeText(ctx, msg, Toast.LENGTH_SHORT).show();
            }
        });
    }
    private static void toastOnce(String msg) {
        if (ScreenCaptureService.instance != null) {
            Toast.makeText(ScreenCaptureService.instance, msg, Toast.LENGTH_SHORT).show();
        }
    }
}
