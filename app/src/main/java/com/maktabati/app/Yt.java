package com.maktabati.app;

import com.maktabati.core.TextBook;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** جلب تفريغات يوتيوب الأصلية (المكتوبة من صاحب القناة أولًا، ثم الآلية) دون أي تقدير أو توليد. */
final class Yt {
    private Yt() { }

    static final String UA = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0 Safari/537.36";

    static final class Result {
        String id, title = "", channel = "", desc = "", lang = "", error;
        boolean auto;
        final List<TextBook.Seg> segs = new ArrayList<>();
    }

    static String get(String url, String post, String ua, String clientName) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(20000);
        c.setReadTimeout(30000);
        c.setRequestProperty("User-Agent", ua);
        c.setRequestProperty("Accept-Language", "ar,en;q=0.8");
        c.setRequestProperty("Cookie", "CONSENT=YES+cb.20240101-00-p0.ar+FX+000; SOCS=CAI");
        if (post != null) {
            c.setRequestMethod("POST");
            c.setDoOutput(true);
            c.setRequestProperty("Content-Type", "application/json");
            if (clientName != null) { c.setRequestProperty("X-Youtube-Client-Name", clientName); c.setRequestProperty("X-Youtube-Client-Version", "19.09.37"); }
            try (OutputStream o = c.getOutputStream()) { o.write(post.getBytes(StandardCharsets.UTF_8)); }
        }
        try (InputStream in = c.getInputStream()) {
            ByteArrayOutputStream b = new ByteArrayOutputStream();
            byte[] buf = new byte[16384];
            int n;
            while ((n = in.read(buf)) > 0) b.write(buf, 0, n);
            return b.toString("UTF-8");
        }
    }

    private static final Pattern VID = Pattern.compile("(?:v=|youtu\\.be/|shorts/|embed/|live/|/v/)([A-Za-z0-9_-]{11})");
    private static final Pattern LIST = Pattern.compile("[?&]list=([A-Za-z0-9_-]{10,})");

    static String videoId(String s) {
        Matcher m = VID.matcher(s);
        if (m.find()) return m.group(1);
        String t = s.trim();
        return t.matches("[A-Za-z0-9_-]{11}") ? t : null;
    }

    static String listId(String s) { Matcher m = LIST.matcher(s); return m.find() ? m.group(1) : null; }

    /** معرّفات فيديوهات قائمة التشغيل بترتيبها */
    static List<String> playlist(String listId) throws Exception {
        String html = get("https://www.youtube.com/playlist?list=" + listId + "&hl=ar", null, UA, null);
        Set<String> ids = new LinkedHashSet<>();
        Matcher m = Pattern.compile("\"videoId\":\"([A-Za-z0-9_-]{11})\"").matcher(html);
        while (m.find() && ids.size() < 300) ids.add(m.group(1));
        return new ArrayList<>(ids);
    }

    /** يقتطع كائن JSON يبدأ بعد اسم متغير في الصفحة */
    static JSONObject jsonAfter(String html, String marker) {
        int i = html.indexOf(marker);
        if (i < 0) return null;
        int st = html.indexOf('{', i);
        if (st < 0) return null;
        int depth = 0;
        boolean str = false, esc = false;
        for (int k = st; k < html.length(); k++) {
            char ch = html.charAt(k);
            if (str) {
                if (esc) esc = false;
                else if (ch == '\\') esc = true;
                else if (ch == '"') str = false;
                continue;
            }
            if (ch == '"') str = true;
            else if (ch == '{') depth++;
            else if (ch == '}') { depth--; if (depth == 0) { try { return new JSONObject(html.substring(st, k + 1)); } catch (Exception e) { return null; } } }
        }
        return null;
    }

    static Result fetch(String id) {
        Result r = new Result();
        r.id = id;
        JSONObject pr = null;
        try { pr = jsonAfter(get("https://www.youtube.com/watch?v=" + id + "&hl=ar", null, UA, null), "ytInitialPlayerResponse"); }
        catch (Exception e) { r.error = "تعذّر الاتصال بيوتيوب: " + e; android.util.Log.w("Maktabati", "yt watch " + id, e); }
        if (pr != null) { details(r, pr); status(r, pr); }
        if (tryTracks(r, pr)) return r;
        if (r.error == null) r.error = pr == null ? "لم تصل بيانات الفيديو من صفحة يوتيوب" : "لا تفريغ له";
        return r;
    }

    /** سبب رفض يوتيوب للفيديو (خاص، محذوف، يطلب تسجيل الدخول…) */
    private static void status(Result r, JSONObject pr) {
        JSONObject ps = pr.optJSONObject("playabilityStatus");
        if (ps == null) return;
        String st = ps.optString("status");
        if (!"OK".equals(st)) {
            r.error = "يوتيوب رفض: " + st + " " + ps.optString("reason");
            android.util.Log.w("Maktabati", "yt status " + r.id + " " + st + " " + ps.optString("reason"));
        }
    }

    private static void details(Result r, JSONObject pr) {
        JSONObject vd = pr.optJSONObject("videoDetails");
        if (vd != null) {
            r.title = vd.optString("title", r.title);
            r.channel = vd.optString("author", r.channel);
            r.desc = vd.optString("shortDescription", r.desc);
        }
    }

    /** يختار المسار: المكتوب بالعربية، ثم الآلي بالعربية، ثم المكتوب بأي لغة، ثم الآلي */
    private static boolean tryTracks(Result r, JSONObject pr) {
        if (pr == null) return false;
        JSONObject cap = pr.optJSONObject("captions");
        JSONObject tl = cap == null ? null : cap.optJSONObject("playerCaptionsTracklistRenderer");
        JSONArray tracks = tl == null ? null : tl.optJSONArray("captionTracks");
        if (tracks == null || tracks.length() == 0) { if (r.error == null) r.error = "لا يوجد تفريغ (ترجمة) لهذا الفيديو في يوتيوب"; return false; }
        List<JSONObject> order = new ArrayList<>();
        for (int pass = 0; pass < 4; pass++) {
            for (int i = 0; i < tracks.length(); i++) {
                JSONObject t = tracks.optJSONObject(i);
                if (t == null) continue;
                boolean asr = "asr".equals(t.optString("kind"));
                boolean ar = t.optString("languageCode").startsWith("ar");
                if (pass == 0 && !asr && ar || pass == 1 && asr && ar || pass == 2 && !asr && !ar || pass == 3 && asr && !ar) order.add(t);
            }
        }
        for (JSONObject t : order) {
            String base = t.optString("baseUrl");
            if (base.isEmpty()) continue;
            try {
                String clean = base.replaceAll("&fmt=[^&]*", "");
                String data = get(clean + "&fmt=json3", null, UA, null);
                if (!parse(r, data)) data = get(clean, null, UA, null); // صيغة XML القديمة
                if (parse(r, data) || parseXml(r, data)) {
                    r.auto = "asr".equals(t.optString("kind"));
                    r.lang = t.optString("languageCode");
                    return true;
                }
            } catch (Exception e) { android.util.Log.w("Maktabati", "yt track " + r.id, e); }
        }
        android.util.Log.w("Maktabati", "yt tracks failed " + r.id + " n=" + order.size());
        if (r.error == null) r.error = "للفيديو تفريغ، لكن يوتيوب لم يسمح بتنزيله من خارج صفحته — استعمل «افتح الفيديو والتقط النص»";
        return false;
    }

    private static boolean parse(Result r, String data) {
        if (data == null || data.trim().isEmpty()) return false;
        try {
            JSONObject j = new JSONObject(data);
            JSONArray ev = j.optJSONArray("events");
            if (ev == null) return false;
            r.segs.clear();
            for (int i = 0; i < ev.length(); i++) {
                JSONObject e = ev.optJSONObject(i);
                if (e == null) continue;
                JSONArray segs = e.optJSONArray("segs");
                if (segs == null) continue;
                long t0 = e.optLong("tStartMs", 0);
                boolean word = segs.length() > 1 || segs.length() == 1 && segs.optJSONObject(0) != null && segs.optJSONObject(0).has("tOffsetMs");
                if (word) {
                    for (int k = 0; k < segs.length(); k++) {
                        JSONObject s = segs.optJSONObject(k);
                        String u = s == null ? "" : s.optString("utf8").trim();
                        if (u.isEmpty()) continue;
                        r.segs.add(new TextBook.Seg(t0 + s.optLong("tOffsetMs", 0), u, true));
                    }
                } else {
                    StringBuilder sb = new StringBuilder();
                    for (int k = 0; k < segs.length(); k++) { JSONObject s = segs.optJSONObject(k); if (s != null) sb.append(s.optString("utf8")); }
                    String u = sb.toString().replace('\n', ' ').trim();
                    if (!u.isEmpty()) r.segs.add(new TextBook.Seg(t0, u, false));
                }
            }
            return !r.segs.isEmpty();
        } catch (Exception e) { return false; }
    }

    /** صيغة XML: <text start="1.2">…</text> أو srv3: <p t="1200">…</p> */
    private static boolean parseXml(Result r, String data) {
        if (data == null || !data.contains("<")) return false;
        r.segs.clear();
        Matcher m = Pattern.compile("(?s)<text[^>]*\\bstart=\"([0-9.]+)\"[^>]*>(.*?)</text>").matcher(data);
        while (m.find()) {
            String t = decode(m.group(2).replaceAll("<[^>]+>", "")).replace("&#39;", "'").trim();
            if (!t.isEmpty()) r.segs.add(new TextBook.Seg(Math.round(Double.parseDouble(m.group(1)) * 1000), t, false));
        }
        if (r.segs.isEmpty()) {
            Matcher p = Pattern.compile("(?s)<p[^>]*\\bt=\"(\\d+)\"[^>]*>(.*?)</p>").matcher(data);
            while (p.find()) {
                String t = decode(p.group(2).replaceAll("<[^>]+>", " ")).replaceAll("\\s+", " ").trim();
                if (!t.isEmpty()) r.segs.add(new TextBook.Seg(Long.parseLong(p.group(1)), t, false));
            }
        }
        return !r.segs.isEmpty();
    }

    // ------------------------------------------------------------------ المقالات من الروابط
    static final class Page { String title = "", text = "", url; }

    /** يجلب صفحة ويستخرج نصها الرئيسي (المقالة) وعنوانها */
    static Page article(String url) throws Exception {
        Page p = new Page();
        p.url = url;
        String html = get(url, null, UA, null);
        Matcher og = Pattern.compile("<meta[^>]+property=[\"']og:title[\"'][^>]+content=[\"']([^\"']+)", Pattern.CASE_INSENSITIVE).matcher(html);
        if (og.find()) p.title = decode(og.group(1));
        else {
            Matcher t = Pattern.compile("<title[^>]*>(.*?)</title>", Pattern.CASE_INSENSITIVE | Pattern.DOTALL).matcher(html);
            if (t.find()) p.title = decode(t.group(1).trim());
        }
        String h = html.replaceAll("(?is)<(script|style|noscript|svg|nav|header|footer|aside|form|iframe)[^>]*>.*?</\\1>", " ");
        String body = h;
        Matcher art = Pattern.compile("(?is)<article[^>]*>(.*?)</article>").matcher(h);
        int best = 0;
        while (art.find()) if (art.group(1).length() > best) { best = art.group(1).length(); body = art.group(1); }
        if (best == 0) {
            Matcher mn = Pattern.compile("(?is)<main[^>]*>(.*?)</main>").matcher(h);
            if (mn.find()) body = mn.group(1);
        }
        // فقرات وعناوين
        StringBuilder out = new StringBuilder();
        Matcher m = Pattern.compile("(?is)<(p|h[1-6]|li|blockquote)[^>]*>(.*?)</\\1>").matcher(body);
        while (m.find()) {
            String t = decode(m.group(2).replaceAll("(?is)<br\\s*/?>", "\n").replaceAll("<[^>]+>", " ")).replaceAll("[ \\t\\u00A0]+", " ").trim();
            if (t.length() < 2) continue;
            boolean head = m.group(1).toLowerCase().startsWith("h");
            out.append(head ? "\n" + t + "\n\n" : t + "\n\n");
        }
        p.text = out.toString().trim();
        if (p.text.length() < 200) p.text = decode(body.replaceAll("(?is)<br\\s*/?>|</p>|</div>", "\n").replaceAll("<[^>]+>", " ")).replaceAll("[ \\t\\u00A0]+", " ").replaceAll("\\n\\s*\\n\\s*\\n+", "\n\n").trim();
        return p;
    }

    static String decode(String s) {
        return s.replace("&nbsp;", " ").replace("&amp;", "&").replace("&quot;", "\"").replace("&#39;", "'").replace("&lt;", "<").replace("&gt;", ">");
    }
}
