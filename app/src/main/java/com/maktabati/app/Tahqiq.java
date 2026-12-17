package com.maktabati.app;

import com.maktabati.core.Arabic;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * محرك «التحقيق»: يستخرج النقول من النص، ويسأل الخوادم عنها معًا، ويقارن الألفاظ.
 * لا ذكاء اصطناعي هنا: كل حكم مبني على نص رجع من مصدره.
 */
final class Tahqiq {
    private Tahqiq() { }

    // ------------------------------------------------------------------ الخوادم
    static final class Server {
        final String id, name, url, tool, arg, note;
        final long minGapMs; // أقل مدة بين طلبين (حدود الخادم)
        long last;
        Server(String id, String name, String url, String tool, String arg, long gap, String note) {
            this.id = id; this.name = name; this.url = url; this.tool = tool; this.arg = arg; this.minGapMs = gap; this.note = note;
        }
    }

    /** بالترتيب المطلوب: الشاملة، ثم تراث، ثم الجامع، ثم غيرها */
    static final Server[] SERVERS = {
            new Server("shamela", "المكتبة الشاملة", "https://qurangallery.com/mcp/", "shamela_search", "query", 6200,
                    "8,594 كتابًا من الشاملة بطبعاتها وأجزائها وصفحاتها (معرض القرآن). بلا مفتاح: 10 طلبات في الدقيقة"),
            new Server("turath", "تراث", "https://mcp.turath.io/mcp/", "search_turath", "q", 0, "مكتبة تراث: بحث في نصوص الكتب"),
            new Server("aljam3", "الجامع", "https://aljam3.com/mcp", "search", "q", 250, "كتب الشاملة الوقفية والمكتبة الوقفية والمسجد النبوي، مع المصوّر"),
            new Server("islamic", "القرآن والحديث (موسوعات)", "https://mcp.islamiccontent.org/mcp", "search", "query", 0,
                    "موسوعة القرآن الكريم وموسوعة الأحاديث النبوية مع درجة الحديث"),
            new Server("quran", "المصحف (داخل التطبيق)", null, null, null, 0, "نص المصحف من مشروع تنزيل، بلا إنترنت"),
            new Server("local", "مكتبتي (كتبك)", null, null, null, 0, "كتبك المستوردة، بلا إنترنت"),
    };

    static Server server(String id) { for (Server s : SERVERS) if (s.id.equals(id)) return s; return null; }

    // ------------------------------------------------------------------ النقول
    static final class Claim {
        String text, kind;
        boolean on = true;
        Claim(String text, String kind) { this.text = text; this.kind = kind; }

        /** المنقول نفسه دون عبارة النسبة («قال فلان:»، «ذكر فلان أن…») */
        String quote() {
            String b = text;
            int colon = b.indexOf(':');
            if (colon > 0 && colon < 70 && colon < b.length() - 12) return b.substring(colon + 1).trim();
            Matcher m = LEAD.matcher(b);
            if (m.find() && m.start() < 50 && b.length() - m.end() > 15) return b.substring(m.end()).trim();
            return b;
        }
    }

    private static final Pattern LEAD = Pattern.compile("(قال|ذكر|يقول|روى|نقل|حكى|زعم|يرى|رأى)[^،.:]{0,70}?\\s(أن|إن|أنه|إنه)\\s");

    static final class Hit {
        String server, book = "", ref = "", url = "", snippet = "";
        double score;
    }

    static final class Result {
        final Claim claim;
        final List<Hit> hits = Collections.synchronizedList(new ArrayList<>());
        final List<String> errors = Collections.synchronizedList(new ArrayList<>());
        volatile int pending;
        volatile String ai;
        Result(Claim c) { claim = c; }

        Hit best() {
            Hit b = null;
            synchronized (hits) { for (Hit h : hits) if (b == null || h.score > b.score) b = h; }
            return b;
        }

        /** 2 بلفظه، 1 بلفظ قريب، 0 لم يوجد، -1 لم ينته */
        int verdict() {
            if (pending > 0 && best() == null) return -1;
            Hit b = best();
            if (b == null) return 0;
            return b.score >= 0.97 ? 2 : b.score >= 0.62 ? 1 : 0;
        }
    }

    private static final Pattern QUOTED = Pattern.compile("[«\"“](.{8,600}?)[»\"”]|﴿(.{2,600}?)﴾|\\{(.{4,600}?)\\}|\\((.{25,400}?)\\)");
    private static final Pattern ATTR = Pattern.compile("(قال|يقول|ذكر|روى|رواه|أخرج|أخرجه|نقل|حكى|في كتابه|في صحيح|في مسند|في سنن|عن النبي|رسول الله|صلى الله عليه وسلم|ﷺ|رضي الله عنه|رحمه الله|تعالى)");

    /** النقول: ما بين علامات التنصيص والأقواس القرآنية، والجمل المنسوبة إلى قائل أو كتاب */
    static List<Claim> extract(String text) {
        LinkedHashSet<String> seen = new LinkedHashSet<>();
        List<Claim> out = new ArrayList<>();
        String t = text.replace('\r', '\n');
        Matcher m = QUOTED.matcher(t);
        while (m.find()) {
            String q = m.group(1) != null ? m.group(1) : m.group(2) != null ? m.group(2) : m.group(3) != null ? m.group(3) : m.group(4);
            q = q.replaceAll("\\s+", " ").trim();
            if (words(q) < 3) continue;
            String kind = m.group(2) != null || m.group(3) != null ? "آية" : looksHadith(t, m.start()) ? "حديث" : "نقل";
            if (seen.add(Arabic.indexForm(q))) out.add(new Claim(q, kind));
        }
        for (String s : t.split("(?<=[.!؟?])\\s+|\\n+")) {
            String x = s.replaceAll("\\s+", " ").trim();
            if (words(x) < 5 || words(x) > 90) continue;
            if (!ATTR.matcher(x).find()) continue;
            boolean inside = false;
            String nx = Arabic.indexForm(x);
            for (String k : seen) if (nx.contains(k) || k.contains(nx)) { inside = true; break; }
            if (inside) continue;
            if (seen.add(nx)) out.add(new Claim(x, x.contains("رسول الله") || x.contains("ﷺ") || x.contains("النبي") ? "حديث" : "قول منسوب"));
        }
        if (out.isEmpty()) {
            for (String s : t.split("(?<=[.!؟?])\\s+|\\n+")) {
                String x = s.replaceAll("\\s+", " ").trim();
                if (words(x) >= 5 && seen.add(Arabic.indexForm(x))) out.add(new Claim(x, "عبارة"));
            }
        }
        return out;
    }

    private static boolean looksHadith(String t, int at) {
        String before = t.substring(Math.max(0, at - 60), at);
        return before.contains("رسول الله") || before.contains("ﷺ") || before.contains("النبي") || before.contains("صلى الله عليه");
    }

    static int words(String s) { String x = s.trim(); return x.isEmpty() ? 0 : x.split("\\s+").length; }

    /** عبارة البحث: أطول مقطع من النقل (12 كلمة على الأكثر) بلا تشكيل ولا علامات */
    static String key(Claim c) {
        String plain = Arabic.stripDiacritics(c.quote()).replace("ـ", "").replaceAll("[^\\p{L}\\p{N}\\s]", " ").replaceAll("\\s+", " ").trim();
        String[] w = plain.split(" ");
        if (w.length <= 12) return plain;
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < 12; i++) b.append(i > 0 ? " " : "").append(w[i]);
        return b.toString();
    }

    // ------------------------------------------------------------------ المقارنة
    /** نسبة كلمات النقل الموجودة في المصدر بترتيبها (1 = بلفظه) */
    static double similarity(String claim, String source) {
        String a = Arabic.indexForm(claim), b = Arabic.indexForm(source);
        if (a.isEmpty() || b.isEmpty()) return 0;
        if ((" " + b + " ").contains(" " + a + " ")) return 1;
        String[] cw = a.split(" ");
        String[] sw = b.split(" ");
        // أطول تتابع مشترك (LCS) بين كلمات النقل وكلمات المصدر
        int n = cw.length, mm = Math.min(sw.length, 4000);
        int[] prev = new int[mm + 1], cur = new int[mm + 1];
        for (int i = 1; i <= n; i++) {
            for (int j = 1; j <= mm; j++)
                cur[j] = cw[i - 1].equals(sw[j - 1]) ? prev[j - 1] + 1 : Math.max(prev[j], cur[j - 1]);
            int[] tmp = prev; prev = cur; cur = tmp;
        }
        return prev[mm] / (double) n;
    }

    /** كلمات النقل الغائبة عن المصدر (لبيان الفرق) */
    static List<String> missing(String claim, String source) {
        Set<String> s = new HashSet<>();
        Collections.addAll(s, Arabic.indexForm(source).split(" "));
        List<String> out = new ArrayList<>();
        String[] raw = Arabic.stripDiacritics(claim).replaceAll("[^\\p{L}\\p{N}\\s]", " ").trim().split("\\s+");
        for (String w : raw) { String n = Arabic.indexForm(w); if (!n.isEmpty() && !s.contains(n)) out.add(w); }
        return out;
    }

    /** مقتطف من المصدر حول موضع النقل */
    static String window(String source, String claim, int max) {
        String s = source.replaceAll("\\s+", " ").trim();
        if (s.length() <= max) return s;
        String first = Arabic.stripDiacritics(claim).trim().split("\\s+")[0];
        int i = Arabic.stripDiacritics(s).indexOf(first);
        if (i < 0) i = 0;
        int from = Math.max(0, i - max / 4), to = Math.min(s.length(), from + max);
        return (from > 0 ? "…" : "") + s.substring(from, to) + (to < s.length() ? "…" : "");
    }

    // ------------------------------------------------------------------ قراءة أجوبة الخوادم
    /** يحوّل جواب أي خادم إلى إصابات: JSON يُقرأ حقوله، والنص يُقسم مقاطع */
    static List<Hit> hits(String serverId, JSONObject result) {
        List<Hit> out = new ArrayList<>();
        JSONObject sc = result.optJSONObject("structuredContent");
        if (sc != null) fromJson(serverId, sc, out, null);
        JSONArray content = result.optJSONArray("content");
        if (content != null) {
            for (int i = 0; i < content.length(); i++) {
                String txt = content.optJSONObject(i) == null ? "" : content.optJSONObject(i).optString("text");
                if (txt.isEmpty()) continue;
                String tt = txt.trim();
                if (sc == null && (tt.startsWith("{") || tt.startsWith("["))) {
                    try { fromJson(serverId, tt.startsWith("{") ? new JSONObject(tt) : new JSONObject().put("items", new JSONArray(tt)), out, null); continue; }
                    catch (Exception ignored) { }
                }
                if (!tt.startsWith("{")) fromText(serverId, txt, out);
            }
        }
        return out;
    }

    private static final String[] TEXT_KEYS = {"excerpt", "text", "snippet", "preview", "content", "body", "matn", "highlight", "passage"};
    private static final String[] BOOK_KEYS = {"book_name", "book_title", "bookTitle", "title", "book", "name"};

    private static void fromJson(String sid, Object o, List<Hit> out, JSONObject parent) {
        if (o instanceof JSONArray) {
            JSONArray a = (JSONArray) o;
            for (int i = 0; i < a.length(); i++) fromJson(sid, a.opt(i), out, parent);
            return;
        }
        if (!(o instanceof JSONObject)) return;
        JSONObject j = (JSONObject) o;
        String snip = null;
        for (String k : TEXT_KEYS) { String v = j.optString(k, ""); if (v.length() >= 20 && hasArabic(v)) { snip = v; break; } }
        if (snip != null) {
            Hit h = new Hit();
            h.server = sid;
            h.snippet = snip;
            h.book = bookOf(j);
            if (h.book.isEmpty() && parent != null) h.book = bookOf(parent);
            JSONObject meta = j.optJSONObject("meta");
            if (h.book.isEmpty() && meta != null) h.book = bookOf(meta);
            String vol = firstStr(j, meta, "vol", "part", "volume");
            String page = firstStr(j, meta, "page", "page_number", "page_num", "pg");
            h.ref = (vol.isEmpty() || vol.equals("null") ? "" : "ج" + vol + " ") + (page.isEmpty() ? "" : "ص" + page);
            String au = "";
            Object a = j.opt("author");
            if (a instanceof JSONObject) au = ((JSONObject) a).optString("name");
            else if (j.has("author_name")) au = j.optString("author_name");
            if (!au.isEmpty() && !au.equals("-") && !h.book.contains(au)) h.book = h.book + (h.book.isEmpty() ? "" : " — ") + au;
            h.url = firstStr(j, meta, "url", "link", "page_url", "citation_url");
            out.add(h);
        }
        for (java.util.Iterator<String> it = j.keys(); it.hasNext(); ) {
            String k = it.next();
            Object v = j.opt(k);
            if (v instanceof JSONArray || (v instanceof JSONObject && !k.equals("book") && !k.equals("author") && !k.equals("meta")))
                fromJson(sid, v, out, j);
        }
    }

    private static String bookOf(JSONObject j) {
        for (String k : BOOK_KEYS) {
            Object v = j.opt(k);
            if (v instanceof JSONObject) { String t = ((JSONObject) v).optString("title", ((JSONObject) v).optString("name")); if (!t.isEmpty()) return t; }
            else if (v instanceof String && !((String) v).isEmpty() && ((String) v).length() < 200) return (String) v;
        }
        return "";
    }

    private static String firstStr(JSONObject j, JSONObject meta, String... keys) {
        for (String k : keys) {
            if (j.has(k) && !j.isNull(k)) return j.optString(k);
            if (meta != null && meta.has(k) && !meta.isNull(k)) return meta.optString(k);
        }
        return "";
    }

    private static final Pattern URL = Pattern.compile("https?://[^\\s)\\]>\"]+");

    /** جواب نصي (Markdown): كل مقطع إصابة، وأول سطر فيه عنوانه */
    private static void fromText(String sid, String txt, List<Hit> out) {
        String[] blocks = txt.split("\\n\\s*\\n|\\n(?=#{1,4} )|\\n(?=\\d{1,3}\\. )");
        for (String b : blocks) {
            String bb = b.trim();
            if (bb.length() < 25 || !hasArabic(bb)) continue;
            Hit h = new Hit();
            h.server = sid;
            String[] lines = bb.split("\\n");
            String head = lines[0].replaceAll("[#*_>`]", "").replaceAll("^\\d{1,3}\\.\\s*", "").replaceAll("\\[(quran|hadith)\\]", "").trim();
            Matcher u = URL.matcher(bb);
            if (u.find()) h.url = u.group();
            h.book = head.length() > 140 ? head.substring(0, 140) + "…" : head;
            StringBuilder body = new StringBuilder();
            for (int i = lines.length > 1 ? 1 : 0; i < lines.length; i++) {
                String l = lines[i].replaceAll("[*_`>]", "").trim();
                if (l.isEmpty() || l.startsWith("http")) continue;
                body.append(body.length() > 0 ? " " : "").append(l);
            }
            h.snippet = body.length() == 0 ? head : body.toString();
            out.add(h);
        }
    }

    static boolean hasArabic(String s) {
        for (int i = 0; i < s.length(); i++) { char c = s.charAt(i); if (c >= 0x0621 && c <= 0x064A) return true; }
        return false;
    }

    // ------------------------------------------------------------------ التقرير
    static String verdictLabel(int v) {
        switch (v) {
            case 2: return "موجود بلفظه";
            case 1: return "بلفظ قريب";
            case 0: return "لم يوجد";
            default: return "جارٍ البحث";
        }
    }

    static String report(List<Result> rs, int len, String title) {
        StringBuilder b = new StringBuilder();
        b.append(title).append("\n\n");
        int[] cnt = new int[3];
        for (Result r : rs) { int v = r.verdict(); if (v >= 0) cnt[v]++; }
        b.append("النقول: ").append(rs.size()).append(" — بلفظه: ").append(cnt[2]).append("، بلفظ قريب: ").append(cnt[1]).append("، لم يوجد: ").append(cnt[0]).append("\n\n");
        int i = 0;
        for (Result r : rs) {
            i++;
            Hit h = r.best();
            int v = r.verdict();
            b.append(i).append(". [").append(verdictLabel(v)).append("] ").append(r.claim.kind).append(": ").append(r.claim.text).append("\n");
            if (len >= 1 && h != null && v > 0) {
                b.append("   المصدر: ").append(server(h.server) == null ? h.server : server(h.server).name)
                        .append(h.book.isEmpty() ? "" : " — " + h.book).append(h.ref.isEmpty() ? "" : " (" + h.ref + ")").append("\n");
                if (!h.url.isEmpty()) b.append("   ").append(h.url).append("\n");
                if (v == 1) { List<String> mi = missing(r.claim.quote(), h.snippet); if (!mi.isEmpty()) b.append("   كلمات لم ترد في المصدر: ").append(String.join("، ", mi)).append("\n"); }
            }
            if (len >= 2 && h != null) {
                b.append("   نص المصدر: ").append(window(h.snippet, r.claim.quote(), 700)).append("\n");
                List<Hit> others = new ArrayList<>(r.hits);
                Collections.sort(others, (x, y) -> Double.compare(y.score, x.score));
                int k = 0;
                for (Hit o : others) {
                    if (o == h || o.score < 0.62) continue;
                    if (k++ >= 5) break;
                    b.append("   وورد أيضًا في: ").append(server(o.server) == null ? o.server : server(o.server).name).append(" — ").append(o.book)
                            .append(o.ref.isEmpty() ? "" : " (" + o.ref + ")").append(String.format(Locale.US, " [%d%%]", (int) (o.score * 100))).append("\n");
                }
            }
            if (r.ai != null && !r.ai.isEmpty()) b.append("   رأي الذكاء الاصطناعي: ").append(r.ai.trim()).append("\n");
            b.append("\n");
        }
        return b.toString();
    }
}
