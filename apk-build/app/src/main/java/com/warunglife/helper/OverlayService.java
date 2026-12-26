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
import android.widget.ScrollView;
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

    // Activity list for in-overlay switcher (matches helper.html Rekam tab)
    private static final String[][] ACTIVITIES = new String[][]{
        // group name, then {label, id} pairs
        {"🏪 Warung",
            "🧑‍🍳 Jaga Warung","jaga_warung",
            "📒 Hutang","hutang_decision",
            "😤 Palak Preman","palak_preman",
            "📦 Borongan","borongan",
            "🫙 Arisan","arisan",
            "💴 Uang Palsu","uang_palsu",
            "🔒 Tutup Warung","tutup_warung"},
        {"🎣 Side",
            "🎣 Mancing","mancing",
            "🍈 Petik Jambu","petik_jambu",
            "🥭 Petik Mangga","petik_mangga",
            "🥥 Petik Kelapa","petik_kelapa",
            "🥑 Petik Alpukat","petik_alpukat"},
        {"💼 Kerja",
            "🌾 Panen Abah","kerja_abah",
            "🧱 Angkut Material","kerja_ujang",
            "🍽️ Cuci Piring","kerja_sunlight",
            "👕 Kucek Baju","kerja_rinso",
            "🧺 Laundry","kerja_molto",
            "🧹 Pel Masjid","kerja_wipol",
            "📦 Antar Asep","kerja_asep",
            "🕌 Bersih Masjid","kerja_fadil",
            "📫 Packing Giska","kerja_giska",
            "🍘 Goreng Rengginang","kerja_rengginang",
            "🍱 Nasi Kotak","kerja_naskotak",
            "🛒 Bagi Sembako","kerja_sembako"},
        {"🛵 Ojol",
            "🛵 Normal","ojol_normal",
            "🌧️ Hujan","ojol_hujan"},
        {"🛒 Belanja",
            "🏪 Toserba","belanja_toserba",
            "🥬 Pasar","belanja_pasar",
            "📱 Online","belanja_online",
            "💰 Jual Bu Ida","jual_hasil_alam"},
        {"💰 Keuangan",
            "🏦 NeoBank","neobank",
            "💳 Dana","dana",
            "⏰ Dana Paylater","dana_paylater"},
        {"📱 HP Apps",
            "💬 Wasap","app_wasap",
            "📋 Misi","app_misi",
            "🎒 Tas","app_tas",
            "💲 Harga","app_harga",
            "🗺️ Peta","app_peta",
            "📒 Buku Hutang","app_buku_hutang"},
        {"🎮 Lain",
            "⬆️ Upgrade Warung","upgrade_warung",
            "💬 Event Cerita","event_cerita",
            "🎮 Mini-game Lain","minigame_lain",
            "❓ Other","other"},
    };

    private void togglePanel() {
        if (panelOpen) { hidePanel(); return; }

        // Outer scrollable container
        ScrollView scroll = new ScrollView(this);
        GradientDrawable pbg = new GradientDrawable();
        pbg.setColor(Color.parseColor("#ee1a1d27"));
        pbg.setCornerRadius(dp(12));
        pbg.setStroke(2, Color.parseColor("#2a2d3a"));
        scroll.setBackground(pbg);
        scroll.setPadding(dp(10), dp(10), dp(10), dp(10));

        panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(panel);

        // Recording status at top
        addRecStatusRow();

        // Activity switcher
        addLabel("📼 Rekam Aktivitas (tap = switch)");
        for (String[] group : ACTIVITIES) {
            addSmallLabel(group[0]);
            for (int i = 1; i < group.length; i += 2) {
                addActivityBtn(group[i], group[i+1]);
            }
        }

        addLabel("🎣 Mancing Macro");
        addMacroBtn("🎣 Lempar Dekat (0.5s)", "fish_dekat");
        addMacroBtn("🎣 Lempar Tengah (2s)", "fish_tengah");
        addMacroBtn("🎣 Lempar Jauh (4s) — Mustika", "fish_jauh");
        addLabel("🎯 Macro Lain");
        addMacroBtn("🌳 Panen 4 Pohon", "harvest_trees");
        addMacroBtn("🏪 Layani Pelanggan", "serve");

        addLabel("⚙️ Kontrol");
        addActionBtn("⏹ Stop Rekam", new Runnable(){
            @Override public void run(){ stopRecorder(); }
        });
        addActionBtn("❌ Tutup Panel", new Runnable(){
            @Override public void run(){ hidePanel(); }
        });
        addActionBtn("⏹️ Stop Overlay Service", new Runnable(){
            @Override public void run(){ stopSelf(); }
        });

        WindowManager.LayoutParams lp = new WindowManager.LayoutParams(
                dp(260), dp(450),
                overlayType(),
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
                PixelFormat.TRANSLUCENT);
        lp.gravity = Gravity.TOP | Gravity.START;
        lp.x = 20;
        lp.y = 280;
        wm.addView(scroll, lp);
        panelRoot = scroll;
        panelOpen = true;
    }

    private View panelRoot;
    private TextView recStatusView;

    private void addRecStatusRow() {
        recStatusView = new TextView(this);
        recStatusView.setTextColor(Color.parseColor("#e8eaf0"));
        recStatusView.setTextSize(12);
        recStatusView.setPadding(dp(6), dp(6), dp(6), dp(6));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Color.parseColor("#252835"));
        bg.setCornerRadius(dp(6));
        recStatusView.setBackground(bg);
        updateRecStatusView();
        panel.addView(recStatusView, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
    }

    private void updateRecStatusView() {
        if (recStatusView == null) return;
        if (RecorderService.instance != null) {
            recStatusView.setText("🔴 Merekam: " + RecorderService.currentActivity);
            recStatusView.setTextColor(Color.parseColor("#ef4444"));
        } else {
            recStatusView.setText("⚪ Belum rekam. Buka app untuk mulai (butuh izin).");
            recStatusView.setTextColor(Color.parseColor("#9ca3af"));
        }
    }

    private void addSmallLabel(String text) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextColor(Color.parseColor("#9ca3af"));
        tv.setTextSize(10);
        tv.setPadding(dp(4), dp(6), dp(4), dp(2));
        panel.addView(tv);
    }

    private void addActivityBtn(String label, final String activityId) {
        final Button b = new Button(this);
        b.setText(label);
        b.setTextColor(Color.WHITE);
        b.setTextSize(11);
        b.setAllCaps(false);
        b.setPadding(dp(8), 0, dp(8), 0);
        boolean current = RecorderService.instance != null
                && activityId.equals(RecorderService.currentActivity);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Color.parseColor(current ? "#7f1d1d" : "#252835"));
        bg.setCornerRadius(dp(6));
        if (current) bg.setStroke(2, Color.parseColor("#ef4444"));
        b.setBackground(bg);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(34));
        lp.setMargins(0, dp(2), 0, 0);
        b.setLayoutParams(lp);
        b.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { switchOrStartRec(activityId); }
        });
        panel.addView(b);
    }

    private void switchOrStartRec(String activityId) {
        if (RecorderService.instance != null) {
            Intent i = new Intent(this, RecorderService.class);
            i.setAction("SWITCH");
            i.putExtra("activity", activityId);
            startService(i);
            // Refresh panel after switch
            new Handler(Looper.getMainLooper()).postDelayed(new Runnable(){
                @Override public void run(){
                    updateRecStatusView();
                    refreshActivityButtons();
                }
            }, 500);
        } else {
            Toast.makeText(this, "Rekam belum mulai. Buka Warung Helper → Rekam → tap aktivitas (butuh izin).",
                    Toast.LENGTH_LONG).show();
        }
    }

    private void refreshActivityButtons() {
        // Easiest: rebuild panel
        hidePanel();
        togglePanel();
    }

    private void stopRecorder() {
        Intent i = new Intent(this, RecorderService.class);
        i.setAction("STOP");
        startService(i);
        new Handler(Looper.getMainLooper()).postDelayed(new Runnable(){
            @Override public void run(){ updateRecStatusView(); }
        }, 500);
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
        if (panelRoot != null && wm != null) {
            try { wm.removeView(panelRoot); } catch (Exception ignored) {}
            panelRoot = null;
            panel = null;
            panelOpen = false;
        } else if (panel != null && wm != null) {
            try { wm.removeView(panel); } catch (Exception ignored) {}
            panel = null;
            panelOpen = false;
        }
    }

    private void runMacro(String id) {
        if (AutoTapService.instance == null) {
            toast("AccessibilityService belum aktif! Aktifkan dulu di Settings.");
            return;
        }
        // Fishing hold-cast uses fish_cast position with different hold durations
        if ("fish_dekat".equals(id) || "fish_tengah".equals(id) || "fish_jauh".equals(id)) {
            float fx = prefs.getFloat("fish_cast_x", 1400);
            float fy = prefs.getFloat("fish_cast_y", 850);
            long hold = "fish_jauh".equals(id) ? 4000 : "fish_tengah".equals(id) ? 2000 : 500;
            String zone = "fish_jauh".equals(id) ? "Jauh (Mustika)" : "fish_tengah".equals(id) ? "Tengah" : "Dekat";
            AutoTapService.instance.holdAt(fx, fy, hold);
            toast("🎣 Lempar " + zone + " (" + (hold/1000.0) + "s hold)");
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
