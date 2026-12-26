package com.warunglife.helper;

import android.util.Log;

import org.json.JSONObject;

import java.io.BufferedWriter;
import java.io.File;
import java.io.FileWriter;
import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * Append-only JSONL log writer. Each event becomes one line:
 *   {"t": ms_since_start, "ts": "2026-12-27T14:30:52.123", "event": "...", "data": {...}}
 *
 * Used by RecorderService (lifecycle events) and automation (AutoFishLoop state transitions).
 */
public class LogWriter {
    private static final String TAG = "LogWriter";
    private static LogWriter current;

    private final File file;
    private final long startMs;
    private BufferedWriter bw;

    public LogWriter(File f) {
        this.file = f;
        this.startMs = System.currentTimeMillis();
        try {
            bw = new BufferedWriter(new FileWriter(f, true));
            JSONObject o = new JSONObject();
            try {
                o.put("file", f.getName());
                o.put("startTs", isoNow());
            } catch (Exception ignored) {}
            write("session_start", o);
        } catch (Exception e) {
            Log.e(TAG, "init fail", e);
        }
    }

    public synchronized void write(String event, JSONObject data) {
        if (bw == null) return;
        try {
            JSONObject o = new JSONObject();
            o.put("t", System.currentTimeMillis() - startMs);
            o.put("ts", isoNow());
            o.put("event", event);
            if (data != null) o.put("data", data);
            bw.write(o.toString());
            bw.newLine();
            bw.flush();
        } catch (Exception e) {
            Log.e(TAG, "write fail", e);
        }
    }

    public synchronized void close() {
        try {
            if (bw != null) {
                write("session_end", null);
                bw.close();
                bw = null;
            }
        } catch (IOException ignored) {}
    }

    public File getFile() { return file; }

    private static String isoNow() {
        return new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS", Locale.US).format(new Date());
    }

    // ───────── Static helpers for easy access from anywhere ─────────
    public static synchronized void setCurrent(LogWriter lw) { current = lw; }
    public static synchronized LogWriter getCurrent() { return current; }

    public static synchronized void log(String event, JSONObject data) {
        if (current != null) current.write(event, data);
    }

    public static synchronized void log(String event, String... kv) {
        if (current == null) return;
        try {
            JSONObject d = new JSONObject();
            for (int i = 0; i + 1 < kv.length; i += 2) d.put(kv[i], kv[i+1]);
            current.write(event, d);
        } catch (Exception ignored) {}
    }
}
