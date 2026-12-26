package com.warunglife.helper;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.util.Log;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

public class OverlayService extends Service {
    private static final String TAG = "OverlayService";
    private static final String CHANNEL_ID = "warung_overlay";
    private static final int NOTIF_ID = 1;

    private WindowManager wm;
    private View fab;
    private LinearLayout panel;
    private boolean panelOpen = false;

    private SharedPreferences prefs;

    @Override
    public void onCreate() {
        super.onCreate();
        prefs = getSharedPreferences("warung_helper", MODE_PRIVATE);
        startFg();
        showFab();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && "STOP".equals(intent.getAction())) {
            stopSelf();
        }
        return START_STICKY;
    }

    private void startFg() {
        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel ch = new NotificationChannel(CHANNEL_ID,
                    "Warung Helper", NotificationManager.IMPORTANCE_MIN);
            nm.createNotificationChannel(ch);
        }
        Notification n = new Notification.Builder(this, CHANNEL_ID)
                .setContentTitle("Warung Helper aktif")
                .setContentText("Tap tombol floating untuk macro auto-tap")
                .setSmallIcon(android.R.drawable.ic_menu_compass)
                .setOngoing(true)
                .build();
        startForeground(NOTIF_ID, n);
    }

    @Override
    public IBinder onBind(Intent intent) { return null; }

    private int overlayType() {
        return Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                : WindowManager.LayoutParams.TYPE_PHONE;
    }

    private void showFab() {
        wm = (WindowManager) getSystemService(WINDOW_SERVICE);

        TextView btn = new TextView(this);
        btn.setText("WH");
        btn.setTextColor(Color.WHITE);
        btn.setTextSize(14);
        btn.setGravity(Gravity.CENTER);
        btn.setPadding(0, 0, 0, 0);
        GradientDrawable bg = new GradientDrawable();
        bg.setShape(GradientDrawable.OVAL);
        bg.setColor(Color.parseColor("#1d4ed8"));
        bg.setStroke(3, Color.WHITE);
        btn.setBackground(bg);

        final WindowManager.LayoutParams lp = new WindowManager.LayoutParams(
                dp(56), dp(56),
                overlayType(),
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
                PixelFormat.TRANSLUCENT);
        lp.gravity = Gravity.TOP | Gravity.START;
        lp.x = prefs.getInt("fab_x", 20);
        lp.y = prefs.getInt("fab_y", 200);

        btn.setOnTouchListener(new View.OnTouchListener() {
            float dx, dy;
            int startX, startY;
            long downTime;
            @Override
            public boolean onTouch(View v, MotionEvent e) {
                switch (e.getAction()) {
                    case MotionEvent.ACTION_DOWN:
                        dx = e.getRawX(); dy = e.getRawY();
                        startX = lp.x; startY = lp.y;
                        downTime = System.currentTimeMillis();
                        return true;
                    case MotionEvent.ACTION_MOVE:
                        lp.x = startX + (int)(e.getRawX() - dx);
                        lp.y = startY + (int)(e.getRawY() - dy);
                        wm.updateViewLayout(v, lp);
                        return true;
                    case MotionEvent.ACTION_UP:
                        prefs.edit().putInt("fab_x", lp.x).putInt("fab_y", lp.y).apply();
                        if (System.currentTimeMillis() - downTime < 250
                                && Math.abs(e.getRawX() - dx) < 10
                                && Math.abs(e.getRawY() - dy) < 10) {
                            togglePanel();
                        }
                        return true;
                }
                return false;
            }
        });

        fab = btn;
        wm.addView(btn, lp);
    }

    private int dp(int v) {
        return (int)(v * getResources().getDisplayMetrics().density);
    }

    private void togglePanel() {
        if (panelOpen) { hidePanel(); return; }
        panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable pbg = new GradientDrawable();
        pbg.setColor(Color.parseColor("#ee1a1d27"));
        pbg.setCornerRadius(dp(12));
        pbg.setStroke(2, Color.parseColor("#2a2d3a"));
        panel.setBackground(pbg);
        panel.setPadding(dp(10), dp(10), dp(10), dp(10));

        addLabel("🎯 Macro Auto-Tap");
        addMacroBtn("🎣 Lempar Pancing 20x", "fish_cast");
        addMacroBtn("🌳 Panen 4 Pohon", "harvest_trees");
        addMacroBtn("🏪 Layani Pelanggan", "serve");
        addLabel("⚙️ Konfigurasi");
        addActionBtn("📍 Set Posisi Tap (long-press di layar game)", new Runnable(){
            @Override public void run(){ startCoordinateCapture(); }
        });
        addActionBtn("❌ Tutup Panel", new Runnable(){
            @Override public void run(){ hidePanel(); }
        });
        addActionBtn("⏹️ Stop Service", new Runnable(){
            @Override public void run(){ stopSelf(); }
        });

        WindowManager.LayoutParams lp = new WindowManager.LayoutParams(
                dp(240), WindowManager.LayoutParams.WRAP_CONTENT,
                overlayType(),
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
                PixelFormat.TRANSLUCENT);
        lp.gravity = Gravity.TOP | Gravity.START;
        lp.x = 20;
        lp.y = 280;
        wm.addView(panel, lp);
        panelOpen = true;
    }

    private void addLabel(String text) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextColor(Color.parseColor("#6b7280"));
        tv.setTextSize(11);
        tv.setPadding(dp(4), dp(8), dp(4), dp(4));
        panel.addView(tv);
    }

    private void addMacroBtn(String label, final String macroId) {
        Button b = makeBtn(label, "#252835");
        b.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                runMacro(macroId);
            }
        });
        panel.addView(b);
    }

    private void addActionBtn(String label, final Runnable action) {
        Button b = makeBtn(label, "#1d4ed8");
        b.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                action.run();
            }
        });
        panel.addView(b);
    }

    private Button makeBtn(String label, String colorHex) {
        Button b = new Button(this);
        b.setText(label);
        b.setTextColor(Color.WHITE);
        b.setTextSize(12);
        b.setAllCaps(false);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Color.parseColor(colorHex));
        bg.setCornerRadius(dp(8));
        b.setBackground(bg);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(44));
        lp.setMargins(0, dp(4), 0, 0);
        b.setLayoutParams(lp);
        return b;
    }

    private void hidePanel() {
        if (panel != null && wm != null) {
            wm.removeView(panel);
            panel = null;
            panelOpen = false;
        }
    }

    private void runMacro(String id) {
        if (AutoTapService.instance == null) {
            toast("AccessibilityService belum aktif! Aktifkan dulu di Settings.");
            return;
        }
        float x = prefs.getFloat(id + "_x", 0);
        float y = prefs.getFloat(id + "_y", 0);
        if (x == 0 && y == 0) {
            toast("Posisi tap untuk macro ini belum diset. Buka app → Set Posisi.");
            return;
        }
        if ("fish_cast".equals(id)) {
            AutoTapService.instance.macroTap(x, y, 20, 4000);
            toast("Lempar pancing 20x dimulai (1 lempar / 4 detik)");
        } else if ("harvest_trees".equals(id)) {
            float[] seq = {
                    prefs.getFloat("tree1_x", x), prefs.getFloat("tree1_y", y),
                    prefs.getFloat("tree2_x", x), prefs.getFloat("tree2_y", y),
                    prefs.getFloat("tree3_x", x), prefs.getFloat("tree3_y", y),
                    prefs.getFloat("tree4_x", x), prefs.getFloat("tree4_y", y),
            };
            AutoTapService.instance.macroSequence(seq, 1500);
            toast("Panen 4 pohon dimulai");
        } else if ("serve".equals(id)) {
            AutoTapService.instance.macroTap(x, y, 10, 1500);
            toast("Auto-serve 10x dimulai");
        }
    }

    private void startCoordinateCapture() {
        toast("Fitur set posisi: buka aplikasi utama → Pengaturan Macro.");
    }

    private void toast(String msg) {
        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show();
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        hidePanel();
        if (fab != null && wm != null) {
            try { wm.removeView(fab); } catch (Exception e) {}
        }
    }
}
