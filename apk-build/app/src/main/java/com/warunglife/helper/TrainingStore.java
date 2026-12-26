package com.warunglife.helper;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/**
 * Stores OCR training templates. Each template has:
 * - label: name for the pattern (e.g. "pelanggan_pesan_kopi")
 * - keywords: comma-separated phrases that must appear in OCR text for this to match
 * - action: macro/tap action to run when matched (e.g. "tap:540,1800" or "macro:fish_cast")
 * - note: user-friendly description shown in UI
 */
public class TrainingStore {
    private static final String KEY = "ocr_templates_v1";
    private final SharedPreferences prefs;

    public static class Template {
        public String label;
        public String keywords;
        public String action;
        public String note;

        public Template() {}
        public Template(String l, String k, String a, String n) {
            label = l; keywords = k; action = a; note = n;
        }

        public JSONObject toJson() throws JSONException {
            JSONObject o = new JSONObject();
            o.put("label", label);
            o.put("keywords", keywords);
            o.put("action", action);
            o.put("note", note == null ? "" : note);
            return o;
        }

        public static Template fromJson(JSONObject o) throws JSONException {
            return new Template(
                    o.getString("label"),
                    o.getString("keywords"),
                    o.getString("action"),
                    o.optString("note", ""));
        }

        /** Returns true if any keyword appears (case-insensitive) in ocrText. */
        public boolean matches(String ocrText) {
            if (keywords == null || keywords.isEmpty()) return false;
            String hay = ocrText.toLowerCase();
            for (String k : keywords.split(",")) {
                String kk = k.trim().toLowerCase();
                if (!kk.isEmpty() && hay.contains(kk)) return true;
            }
            return false;
        }
    }

    public TrainingStore(Context ctx) {
        prefs = ctx.getSharedPreferences("warung_helper", Context.MODE_PRIVATE);
    }

    public List<Template> load() {
        List<Template> out = new ArrayList<>();
        String json = prefs.getString(KEY, "[]");
        try {
            JSONArray a = new JSONArray(json);
            for (int i = 0; i < a.length(); i++) {
                out.add(Template.fromJson(a.getJSONObject(i)));
            }
        } catch (JSONException ignored) {}
        return out;
    }

    public void save(List<Template> list) {
        JSONArray a = new JSONArray();
        try {
            for (Template t : list) a.put(t.toJson());
        } catch (JSONException ignored) {}
        prefs.edit().putString(KEY, a.toString()).apply();
    }

    public void add(Template t) {
        List<Template> list = load();
        list.add(t);
        save(list);
    }

    public void removeAt(int idx) {
        List<Template> list = load();
        if (idx >= 0 && idx < list.size()) {
            list.remove(idx);
            save(list);
        }
    }

    /** Find the first template that matches the OCR text. */
    public Template findMatch(String ocrText) {
        for (Template t : load()) {
            if (t.matches(ocrText)) return t;
        }
        return null;
    }
}
