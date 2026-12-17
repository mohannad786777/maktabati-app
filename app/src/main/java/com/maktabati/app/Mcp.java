package com.maktabati.app;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * عميل MCP صغير: يسأل خوادم MCP على الإنترنت مباشرة (JSON-RPC عبر HTTP)،
 * دون ذكاء اصطناعي في الوسط. الجواب يعود JSON كما يعطيه الخادم.
 */
final class Mcp {
    private Mcp() { }

    static final String ALJAM3 = "https://aljam3.com/mcp";
    private static final String UA = "Maktabati/1.0 (Android)";
    private static int nextId = 1;

    /** ذاكرة للنتائج: لا يتكرر الطلب نفسه فلا نصطدم بحدود الخادم */
    private static final Map<String, JSONObject> CACHE = new LinkedHashMap<String, JSONObject>(64, 0.75f, true) {
        @Override protected boolean removeEldestEntry(Map.Entry<String, JSONObject> e) { return size() > 150; }
    };

    /** الجواب كاملًا (result) كما يعطيه الخادم: content بكل عناصره و structuredContent */
    static JSONObject callRaw(String endpoint, String tool, JSONObject args, String bearer) throws Exception {
        String key = "raw|" + endpoint + "|" + tool + "|" + args;
        synchronized (CACHE) { JSONObject c = CACHE.get(key); if (c != null) return c; }
        JSONObject req = new JSONObject();
        req.put("jsonrpc", "2.0");
        synchronized (Mcp.class) { req.put("id", nextId++); }
        req.put("method", "tools/call");
        req.put("params", new JSONObject().put("name", tool).put("arguments", args));
        JSONObject res = parseRpc(post(endpoint, req.toString(), bearer));
        if (res.has("error")) throw new Exception("الخادم: " + res.getJSONObject("error").optString("message"));
        JSONObject r = res.optJSONObject("result");
        if (r == null) throw new Exception("جواب غير مفهوم من الخادم");
        if (r.optBoolean("isError")) {
            JSONArray c = r.optJSONArray("content");
            throw new Exception(c != null && c.length() > 0 ? c.getJSONObject(0).optString("text") : "خطأ من الخادم");
        }
        synchronized (CACHE) { CACHE.put(key, r); }
        return r;
    }

    static JSONObject call(String endpoint, String tool, JSONObject args) throws Exception {
        String key = endpoint + "|" + tool + "|" + args;
        synchronized (CACHE) { JSONObject c = CACHE.get(key); if (c != null) return c; }
        JSONObject req = new JSONObject();
        req.put("jsonrpc", "2.0");
        synchronized (Mcp.class) { req.put("id", nextId++); }
        req.put("method", "tools/call");
        req.put("params", new JSONObject().put("name", tool).put("arguments", args));
        String body = post(endpoint, req.toString(), null);
        JSONObject res = parseRpc(body);
        if (res.has("error")) throw new Exception("الخادم: " + res.getJSONObject("error").optString("message"));
        JSONObject r = res.optJSONObject("result");
        if (r == null) throw new Exception("جواب غير مفهوم من الخادم");
        JSONObject out = r.optJSONObject("structuredContent");
        if (out == null) {
            JSONArray content = r.optJSONArray("content");
            String text = content != null && content.length() > 0 ? content.getJSONObject(0).optString("text") : "";
            if (r.optBoolean("isError")) throw new Exception(text.isEmpty() ? "خطأ من الخادم" : text);
            try { out = new JSONObject(text); } catch (Exception e) { out = new JSONObject().put("text", text); }
        } else if (r.optBoolean("isError")) throw new Exception(out.toString());
        synchronized (CACHE) { CACHE.put(key, out); }
        return out;
    }

    /** الجواب قد يأتي JSON مباشرًا أو بصيغة SSE (أسطر data:) */
    private static JSONObject parseRpc(String body) throws Exception {
        String t = body.trim();
        if (t.startsWith("{")) return new JSONObject(t);
        JSONObject last = null;
        for (String line : t.split("\n")) {
            line = line.trim();
            if (line.startsWith("data:")) {
                String d = line.substring(5).trim();
                if (d.startsWith("{")) last = new JSONObject(d);
            }
        }
        if (last == null) throw new Exception("جواب غير مفهوم من الخادم");
        return last;
    }

    static String post(String endpoint, String json, String bearer) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(endpoint).openConnection();
        c.setConnectTimeout(15000);
        c.setReadTimeout(45000);
        c.setRequestMethod("POST");
        c.setDoOutput(true);
        c.setRequestProperty("Content-Type", "application/json");
        c.setRequestProperty("Accept", "application/json, text/event-stream");
        c.setRequestProperty("User-Agent", UA);
        if (bearer != null && !bearer.isEmpty()) c.setRequestProperty("Authorization", "Bearer " + bearer);
        try (OutputStream os = c.getOutputStream()) { os.write(json.getBytes(StandardCharsets.UTF_8)); }
        int code = c.getResponseCode();
        InputStream is = code >= 400 ? c.getErrorStream() : c.getInputStream();
        String s = is == null ? "" : new String(readAll(is), StandardCharsets.UTF_8);
        if (code == 429) throw new Exception("الخادم مشغول: طلبات كثيرة في دقيقة واحدة، أعد المحاولة بعد قليل");
        if (code == 401 || code == 403) throw new Exception("الخادم رفض الطلب (" + code + "): تحقق من المفتاح");
        if (code >= 400) throw new Exception("الخادم أجاب بالرمز " + code + (s.length() > 0 ? ": " + s.substring(0, Math.min(160, s.length())) : ""));
        return s;
    }

    /** طلب صفحة ويب (GET أو نموذج POST) وإرجاع نصها */
    static String page(String url, String form) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(20000);
        c.setReadTimeout(40000);
        c.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 10) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120 Mobile Safari/537.36");
        c.setRequestProperty("Accept-Language", "ar,en;q=0.8");
        if (url.contains("/api/") || url.contains("/ajax/")) c.setRequestProperty("Accept", url.contains("/ajax/search") ? "text/html, */*" : "application/json");
        if (url.contains("shamela.ws/ajax/")) { c.setRequestProperty("X-Requested-With", "XMLHttpRequest"); c.setRequestProperty("Referer", "https://shamela.ws/search"); }
        if (form != null) {
            c.setRequestMethod("POST");
            c.setDoOutput(true);
            c.setRequestProperty("Content-Type", "application/x-www-form-urlencoded");
            try (OutputStream os = c.getOutputStream()) { os.write(form.getBytes(StandardCharsets.UTF_8)); }
        }
        int code = c.getResponseCode();
        if (code >= 300 && code < 400 && c.getHeaderField("Location") != null)
            return page(new URL(new URL(url), c.getHeaderField("Location")).toString(), null);
        InputStream is = code >= 400 ? c.getErrorStream() : c.getInputStream();
        String s = is == null ? "" : new String(readAll(is), StandardCharsets.UTF_8);
        if (code >= 400) throw new Exception("الموقع أجاب بالرمز " + code);
        return s;
    }

    interface Prog { void bytes(long done, long total); }

    /** تنزيل ملف (يتبع التحويلات) */
    static void download(String url, File out, Prog pr) throws Exception {
        String u = url;
        for (int hop = 0; hop < 6; hop++) {
            HttpURLConnection c = (HttpURLConnection) new URL(u).openConnection();
            c.setInstanceFollowRedirects(false);
            c.setConnectTimeout(20000);
            c.setReadTimeout(60000);
            c.setRequestProperty("User-Agent", UA);
            int code = c.getResponseCode();
            if (code >= 300 && code < 400) {
                String loc = c.getHeaderField("Location");
                if (loc == null) throw new Exception("تحويل بلا عنوان");
                u = new URL(new URL(u), loc).toString();
                continue;
            }
            if (code >= 400) throw new Exception("تعذّر التنزيل (" + code + ")");
            long total = c.getContentLengthLong();
            try (InputStream is = c.getInputStream(); OutputStream os = new FileOutputStream(out)) {
                byte[] buf = new byte[65536];
                long done = 0, shown = 0;
                int n;
                while ((n = is.read(buf)) > 0) {
                    os.write(buf, 0, n);
                    done += n;
                    if (pr != null && done - shown > 262144) { shown = done; pr.bytes(done, total); }
                }
                if (pr != null) pr.bytes(done, total);
            }
            return;
        }
        throw new Exception("تحويلات كثيرة");
    }

    static byte[] readAll(InputStream is) throws Exception {
        ByteArrayOutputStream bo = new ByteArrayOutputStream();
        byte[] buf = new byte[16384];
        int n;
        while ((n = is.read(buf)) > 0) bo.write(buf, 0, n);
        return bo.toByteArray();
    }
}
