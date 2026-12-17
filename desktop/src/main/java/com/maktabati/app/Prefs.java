package com.maktabati.app;

import android.content.SharedPreferences;

import org.json.JSONObject;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

/** الإعدادات في ملف JSON داخل مجلد البيانات. */
final class Prefs implements SharedPreferences {
    private final File file;
    private JSONObject data;

    Prefs(File file) {
        this.file = file;
        try { data = file.exists() ? new JSONObject(new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8)) : new JSONObject(); }
        catch (Exception e) { data = new JSONObject(); }
    }

    synchronized JSONObject all() { return new JSONObject(data.toString()); }

    @Override public synchronized String getString(String k, String d) { return data.has(k) ? data.optString(k, d) : d; }
    @Override public synchronized int getInt(String k, int d) { return data.optInt(k, d); }
    @Override public synchronized boolean getBoolean(String k, boolean d) { return data.optBoolean(k, d); }
    @Override public synchronized long getLong(String k, long d) { return data.optLong(k, d); }

    synchronized void put(String k, Object v) { data.put(k, v); save(); }

    private void save() {
        try {
            File tmp = new File(file.getPath() + ".tmp");
            Files.write(tmp.toPath(), data.toString(2).getBytes(StandardCharsets.UTF_8));
            if (!tmp.renameTo(file)) { Files.copy(tmp.toPath(), file.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING); tmp.delete(); }
        } catch (Exception ignored) { }
    }

    @Override public Editor edit() {
        return new Editor() {
            final JSONObject ch = new JSONObject();
            final java.util.List<String> rm = new java.util.ArrayList<>();
            public Editor putString(String k, String v) { ch.put(k, v); return this; }
            public Editor putInt(String k, int v) { ch.put(k, v); return this; }
            public Editor putBoolean(String k, boolean v) { ch.put(k, v); return this; }
            public Editor putLong(String k, long v) { ch.put(k, v); return this; }
            public Editor remove(String k) { rm.add(k); return this; }
            public void apply() { commit(); }
            public boolean commit() {
                synchronized (Prefs.this) {
                    for (String k : ch.keySet()) data.put(k, ch.get(k));
                    for (String k : rm) data.remove(k);
                    save();
                }
                return true;
            }
        };
    }
}
