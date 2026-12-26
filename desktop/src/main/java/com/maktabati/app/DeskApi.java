package com.maktabati.app;

import com.maktabati.core.Arabic;
import com.maktabati.core.Book;
import com.maktabati.core.EpubWriter;
import com.maktabati.core.Importer;
import com.maktabati.core.PagedText;
import com.maktabati.core.QuranCheck;
import com.sun.net.httpserver.HttpExchange;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicLong;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** واجهة البرمجة التي تكلّمها صفحة البرنامج: المكتبة والقراءة والبحث والاستيراد والمصادر والتحقيق والذكاء الاصطناعي. */
final class DeskApi {
    private DeskApi() { }

    static final int MAX_HITS = 5000;
    static final ExecutorService importPool = Executors.newSingleThreadExecutor();
    static final ExecutorService tqPool = Executors.newFixedThreadPool(6);
    static final ExecutorService aiPool = Executors.newFixedThreadPool(2);
    static final Map<Long, Job> jobs = new ConcurrentHashMap<>();
    static final AtomicLong nextJob = new AtomicLong(1);
    private static QuranCheck quran;

    static void init() {
        Ai.ensureDefault(Desk.prefs);
        new Thread(DeskApi::quran).start();
        try { DeskMore.arabiWatcher(); } catch (Throwable ignored) { }
    }

    static boolean busy() { for (Job j : jobs.values()) if (j.running) return true; return false; }

    static synchronized QuranCheck quran() {
        if (quran == null) {
            try (InputStream in = DeskApi.class.getResourceAsStream("/quran-simple.txt")) { if (in != null) quran = QuranCheck.load(in); }
            catch (Exception ignored) { }
        }
        return quran;
    }

    // ------------------------------------------------------------------ المهام في الخلفية
    static final class Job {
        final long id = nextJob.getAndIncrement();
        final String kind, title;
        volatile boolean running = true, cancel;
        volatile String status = "";
        final List<String> log = Collections.synchronizedList(new ArrayList<>());
        final JSONArray items = new JSONArray(); // نتيجة كل ملف
        final long started = System.currentTimeMillis();
        volatile long ended;
        Job(String kind, String title) { this.kind = kind; this.title = title; jobs.put(id, this); }

        JSONObject json() {
            JSONObject o = new JSONObject().put("id", id).put("kind", kind).put("title", title).put("running", running)
                    .put("status", status).put("started", started).put("ended", ended);
            synchronized (items) { o.put("items", new JSONArray(items.toString())); }
            return o;
        }

        void item(JSONObject it) { synchronized (items) { items.put(it); } }
        void done() { running = false; ended = System.currentTimeMillis(); }
    }

    // ------------------------------------------------------------------ التوجيه
    static void handle(HttpExchange ex, String p) throws Exception {
        Map<String, String> q = Desk.query(ex);
        try {
            switch (p) {
                case "ping": Desk.lastPing = System.currentTimeMillis(); Desk.json(ex, new JSONObject().put("app", "maktabati").put("v", Desk.VERSION).put("sh", Desk.SH)); return;
                case "state": Desk.json(ex, state()); return;
                case "prefs": Desk.json(ex, Desk.prefs.all()); return;
                case "prefs/set": { JSONObject b = Desk.body(ex); for (String k : b.keySet()) Desk.prefs.put(k, b.get(k)); Desk.json(ex, ok()); return; }
                // الأقسام
                case "cats": Desk.json(ex, cats()); return;
                case "cat/add": Desk.json(ex, ok().put("id", Desk.db.addCat(Desk.body(ex).getString("name").trim()))); return;
                case "cat/rename": { JSONObject b = Desk.body(ex); Desk.db.renameCat(b.getLong("id"), b.getString("name").trim()); Desk.json(ex, ok()); return; }
                case "cat/delete": Desk.db.deleteCat(Desk.body(ex).getLong("id")); Desk.json(ex, ok()); return;
                case "cat/order": {
                    JSONArray a = Desk.body(ex).getJSONArray("ids");
                    List<Long> ids = new ArrayList<>();
                    for (int i = 0; i < a.length(); i++) ids.add(a.getLong(i));
                    Desk.db.reorderCats(ids);
                    Desk.json(ex, ok());
                    return;
                }
                // الكتب
                case "books": Desk.json(ex, books(q.containsKey("cat") ? Long.parseLong(q.get("cat")) : -1)); return;
                case "book": Desk.json(ex, book(Long.parseLong(q.get("id")))); return;
                case "page": Desk.json(ex, page(Long.parseLong(q.get("book")), Integer.parseInt(q.get("pno")))); return;
                case "last": { JSONObject b = Desk.body(ex); Desk.db.setLast(b.getLong("book"), b.getInt("pno")); Desk.json(ex, ok()); return; }
                case "book/update": {
                    JSONObject b = Desk.body(ex);
                    long id = b.getLong("id");
                    DeskDb.BookRow r = Desk.db.book(id);
                    Desk.db.updateBookInfo(id, b.optString("title", r.title), b.optString("author", r.author), b.optString("info", r.info));
                    if (b.has("cat")) Desk.db.moveBook(id, b.getLong("cat"));
                    Desk.json(ex, ok());
                    return;
                }
                case "book/delete": {
                    JSONObject b = Desk.body(ex);
                    JSONArray ids = b.optJSONArray("ids");
                    if (ids == null) ids = new JSONArray().put(b.getLong("id"));
                    for (int i = 0; i < ids.length(); i++) { Desk.db.deleteBook(ids.getLong(i)); new File(new File(Desk.dataDir, "covers"), ids.getLong(i) + ".jpg").delete(); }
                    Desk.json(ex, ok());
                    return;
                }
                case "book/move": {
                    JSONObject b = Desk.body(ex);
                    JSONArray ids = b.getJSONArray("ids");
                    for (int i = 0; i < ids.length(); i++) Desk.db.moveBook(ids.getLong(i), b.getLong("cat"));
                    Desk.json(ex, ok());
                    return;
                }
                case "page/save": { JSONObject b = Desk.body(ex); Desk.db.savePage(b.getLong("book"), b.getInt("pno"), b.optString("body"), b.optString("foot")); Desk.json(ex, ok()); return; }
                case "toc/save": {
                    JSONObject b = Desk.body(ex);
                    JSONArray a = b.getJSONArray("toc");
                    List<Book.Toc> t = new ArrayList<>();
                    for (int i = 0; i < a.length(); i++) { JSONObject x = a.getJSONObject(i); t.add(new Book.Toc(x.getInt("pno"), Math.max(1, x.optInt("lvl", 1)), x.getString("title"))); }
                    t.sort((x, y) -> Integer.compare(x.page, y.page));
                    Desk.db.replaceToc(b.getLong("book"), t, "edited");
                    Desk.json(ex, ok());
                    return;
                }
                case "toc/auto": {
                    long id = Long.parseLong(q.get("book"));
                    Book bk = loadBook(id);
                    bk.toc.clear();
                    Importer.autoToc(bk);
                    Desk.db.replaceToc(id, bk.toc, "auto");
                    Desk.json(ex, ok().put("count", bk.toc.size()));
                    return;
                }
                // البحث
                case "search": Desk.json(ex, search(q)); return;
                case "titles": Desk.json(ex, titles(q.getOrDefault("q", ""), q.getOrDefault("cats", ""))); return;
                case "findbooks": Desk.json(ex, findBooks(q.getOrDefault("q", ""))); return;
                case "history": Desk.json(ex, Desk.arr(Desk.db.history())); return;
                case "history/clear": Desk.db.clearHistory(); Desk.json(ex, ok()); return;
                case "terms": Desk.json(ex, terms(q.getOrDefault("q", ""))); return;
                // العلامات والتعليقات
                case "marks": {
                    JSONArray a = new JSONArray();
                    for (Object[] m : Desk.db.marks()) a.put(new JSONObject().put("id", m[0]).put("book", m[1]).put("pno", m[2]).put("note", m[3]).put("title", m[4]).put("created", m[5]));
                    Desk.json(ex, a);
                    return;
                }
                case "mark/add": { JSONObject b = Desk.body(ex); Desk.json(ex, ok().put("id", Desk.db.addMark(b.getLong("book"), b.getInt("pno"), b.optString("note")))); return; }
                case "mark/delete": Desk.db.deleteMark(Desk.body(ex).getLong("id")); Desk.json(ex, ok()); return;
                case "notes": {
                    JSONArray a = new JSONArray();
                    for (Object[] m : Desk.db.notes(q.containsKey("book") ? Long.parseLong(q.get("book")) : -1))
                        a.put(new JSONObject().put("id", m[0]).put("book", m[1]).put("pno", m[2]).put("quote", m[3]).put("note", m[4]).put("color", m[5]).put("title", m[6]).put("created", m[7]));
                    Desk.json(ex, a);
                    return;
                }
                case "note/add": { JSONObject b = Desk.body(ex); Desk.json(ex, ok().put("id", Desk.db.addNote(b.getLong("book"), b.getInt("pno"), b.optString("quote"), b.optString("note"), b.optString("color", "#F5D76E")))); return; }
                case "note/delete": Desk.db.deleteNote(Desk.body(ex).getLong("id")); Desk.json(ex, ok()); return;
                // الاستيراد
                case "import/upload": Desk.json(ex, importUpload(ex, q)); return;
                case "import/pick": Desk.json(ex, importPick(Desk.body(ex))); return;
                case "import/paths": {
                    JSONObject b = Desk.body(ex);
                    List<File> fs = new ArrayList<>();
                    JSONArray a = b.getJSONArray("paths");
                    for (int i = 0; i < a.length(); i++) collect(new File(a.getString(i)), fs);
                    Desk.json(ex, ok().put("job", startImport(fs, b.optLong("cat", -1), false, "استيراد ملفات")));
                    return;
                }
                case "downloads": Desk.json(ex, downloads()); return;
                case "import/url": Desk.json(ex, ok().put("job", importUrl(Desk.body(ex)))); return;
                case "import/aljam3": Desk.json(ex, ok().put("job", importAljam3(Desk.body(ex)))); return;
                case "jobs": {
                    JSONArray a = new JSONArray();
                    List<Job> l = new ArrayList<>(jobs.values());
                    l.sort((x, y) -> Long.compare(y.id, x.id));
                    for (Job j : l) if (!j.kind.equals("tq")) a.put(j.json());
                    Desk.json(ex, a);
                    return;
                }
                case "job/cancel": { Job j = jobs.get(Desk.body(ex).getLong("id")); if (j != null) j.cancel = true; Desk.json(ex, ok()); return; }
                case "pdfs": Desk.json(ex, pdfs()); return;
                case "pdf/delete": { new File(new File(Desk.dataDir, "pdf"), new File(Desk.body(ex).getString("name")).getName()).delete(); Desk.json(ex, ok()); return; }
                // التصدير والنسخ الاحتياطي
                case "export": export(ex, q); return;
                case "backup": Desk.json(ex, backup()); return;
                case "merge": Desk.json(ex, merge()); return;
                case "reveal": reveal(Desk.body(ex).optString("path")); Desk.json(ex, ok()); return;
                case "open": open(Desk.body(ex).getString("url")); Desk.json(ex, ok()); return;
                case "window": Desk.openWindow("http://127.0.0.1:" + Desk.port + "/" + Desk.body(ex).optString("hash")); Desk.json(ex, ok()); return;
                case "fonts": Desk.json(ex, fonts()); return;
                case "font/add": Desk.json(ex, fontAdd()); return;
                // المصادر
                case "proxy": proxy(ex, q); return;
                case "mcp": {
                    JSONObject b = Desk.body(ex);
                    JSONObject r = b.optBoolean("raw") ? Mcp.callRaw(b.getString("url"), b.getString("tool"), b.optJSONObject("args") == null ? new JSONObject() : b.getJSONObject("args"), b.optString("bearer", null))
                            : Mcp.call(b.getString("url"), b.getString("tool"), b.optJSONObject("args") == null ? new JSONObject() : b.getJSONObject("args"));
                    Desk.json(ex, r);
                    return;
                }
                // التحقيق والذكاء الاصطناعي
                case "tq/servers": Desk.json(ex, tqServers()); return;
                case "tq/extract": Desk.json(ex, tqExtract(Desk.body(ex))); return;
                case "tq/start": Desk.json(ex, ok().put("id", tqStart(Desk.body(ex)))); return;
                case "tq/status": Desk.json(ex, tqStatus(Long.parseLong(q.get("id")))); return;
                case "tq/stop": { Tq t = tqs.get(Desk.body(ex).getLong("id")); if (t != null) t.stop = true; Desk.json(ex, ok()); return; }
                case "tq/save": Desk.json(ex, tqSave(Desk.body(ex))); return;
                case "ai/providers": {
                    JSONArray a = new JSONArray();
                    for (String[] pr : Ai.PROVIDERS) a.put(new JSONObject().put("name", pr[0]).put("url", pr[1].replace("192.168.1.10", "127.0.0.1")).put("model", pr[2]).put("key", pr[3]).put("note", pr[4]));
                    Desk.json(ex, a);
                    return;
                }
                case "ai/test": Desk.json(ex, ok().put("text", Ai.chat(Desk.prefs, "أجب بالعربية باختصار.", "قل: الاتصال يعمل، واذكر اسم النموذج.", 60))); return;
                case "ai/ask": Desk.json(ex, aiAsk(Desk.body(ex))); return;
                case "ai/ollama": Desk.json(ex, ollama()); return;
                case "quran/check": Desk.json(ex, quranCheck(Desk.body(ex).optString("text"))); return;
                default:
                    if (p.startsWith("sh/") && DeskSh.handle(ex, p.substring(3), q)) return;
                    if (DeskMcp.handle(ex, p)) return;
                    if (p.startsWith("rs/")) { Desk.json(ex, Researcher.handle(p.substring(3), Desk.body(ex))); return; }
                    if (DeskMore.handle(ex, p, q)) return;
                    Desk.send(ex, 404, "text/plain", ("no api " + p).getBytes());
            }
        } catch (Exception e) {
            String m = e.getMessage() == null ? e.toString() : e.getMessage();
            Desk.send(ex, 500, "application/json; charset=utf-8", new JSONObject().put("error", m).toString().getBytes(StandardCharsets.UTF_8));
        }
    }

    static JSONObject ok() { return new JSONObject().put("ok", true); }

    // ------------------------------------------------------------------ المكتبة
    static JSONObject state() {
        JSONObject o = new JSONObject();
        o.put("version", Desk.VERSION).put("books", Desk.db.bookCount()).put("data", Desk.dataDir.getAbsolutePath());
        o.put("cats", cats());
        JSONArray rec = new JSONArray();
        for (DeskDb.BookRow b : Desk.db.recent(16)) rec.put(bookJson(b));
        o.put("recent", rec);
        o.put("ai", new JSONObject().put("on", Ai.enabled(Desk.prefs)).put("label", Ai.label(Desk.prefs))
                .put("url", Desk.prefs.getString("ai_url", "")).put("model", Desk.prefs.getString("ai_model", ""))
                .put("prov", Desk.prefs.getInt("ai_prov", 0)).put("hasKey", !Desk.prefs.getString("ai_key", "").isEmpty()));
        o.put("quran", quran != null);
        o.put("pdfs", pdfs().length());
        return o;
    }

    static JSONArray cats() {
        JSONArray a = new JSONArray();
        for (DeskDb.Cat c : Desk.db.cats()) a.put(new JSONObject().put("id", c.id).put("name", c.name).put("count", c.count).put("pending", c.name.equals(DeskDb.PENDING)));
        return a;
    }

    static JSONObject bookJson(DeskDb.BookRow b) {
        return new JSONObject().put("id", b.id).put("title", b.title).put("author", b.author).put("cat", b.cat).put("pages", b.pages)
                .put("toc", b.tocCount).put("fmt", b.fmt).put("added", b.added).put("lastPg", b.lastPg).put("lastOpen", b.lastOpen)
                .put("cover", new File(new File(Desk.dataDir, "covers"), b.id + ".jpg").exists()).put("coverV", new File(new File(Desk.dataDir, "covers"), b.id + ".jpg").lastModified() % 100000);
    }

    static JSONArray books(long cat) {
        JSONArray a = new JSONArray();
        for (DeskDb.BookRow b : Desk.db.books(cat)) a.put(bookJson(b));
        return a;
    }

    static JSONObject book(long id) {
        DeskDb.BookRow b = Desk.db.book(id);
        if (b == null) throw new RuntimeException("الكتاب غير موجود");
        JSONObject o = bookJson(b).put("info", b.info).put("src", b.src).put("tocKind", b.tocKind).put("catName", Desk.db.catName(b.cat));
        JSONArray toc = new JSONArray();
        for (Book.Toc t : Desk.db.toc(id)) toc.put(new JSONArray().put(t.page).put(t.level).put(t.title));
        o.put("tocList", toc);
        JSONArray parts = new JSONArray();
        JSONArray labels = new JSONArray();
        String lastPart = null;
        for (Object[] l : Desk.db.pageLabels(id)) {
            labels.put(new JSONArray().put(l[1]).put(l[2]));
            if (!l[1].equals(lastPart)) { parts.put(new JSONArray().put(l[1]).put(l[0])); lastPart = (String) l[1]; }
        }
        o.put("labels", labels).put("parts", parts);
        return o;
    }

    static JSONObject page(long book, int pno) {
        Book.Page p = Desk.db.page(book, pno);
        return new JSONObject().put("pno", pno).put("part", p.part).put("page", p.page).put("body", p.body).put("foot", p.foot)
                .put("marked", Desk.db.isMarked(book, pno));
    }

    static Book loadBook(long id) {
        DeskDb.BookRow r = Desk.db.book(id);
        Book b = new Book();
        b.title = r.title; b.author = r.author; b.info = r.info; b.format = r.fmt; b.source = r.src;
        for (int i = 0; i < r.pages; i++) { Book.Page p = Desk.db.page(id, i); b.pages.add(p); }
        b.toc.addAll(Desk.db.toc(id));
        return b;
    }

    // ------------------------------------------------------------------ البحث
    static List<String> normWords(String raw) {
        List<String> out = new ArrayList<>();
        for (String w : raw.replace("\"", " ").replace("«", " ").replace("»", " ").replace("|", " ").trim().split("\\s+")) {
            if (w.isEmpty() || w.equals("أو") || w.startsWith("-") || w.startsWith("−")) continue;
            if (w.startsWith("+")) w = w.substring(1);
            for (String x : Arabic.indexForm(w).split(" ")) if (!x.isEmpty()) out.add(x);
        }
        return out;
    }

    static JSONArray terms(String raw) { return Desk.arr(normWords(raw)); }

    static JSONObject search(Map<String, String> q) {
        long t0 = System.currentTimeMillis();
        String raw = q.getOrDefault("q", "").trim();
        String mode = q.getOrDefault("mode", "all");
        boolean whole = "1".equals(q.get("whole")), bodyOnly = "1".equals(q.get("body"));
        if (raw.isEmpty()) throw new RuntimeException("اكتب كلمة أو عبارة للبحث");
        if (!"1".equals(q.get("nohist"))) Desk.db.addHistory(raw);
        List<String> negs = new ArrayList<>();
        for (String w : raw.split("\\s+")) if ((w.startsWith("-") || w.startsWith("−")) && w.length() > 1) { String n = Arabic.indexForm(w.substring(1)); if (!n.isEmpty()) negs.add(n); }
        List<String> norm = normWords(raw);
        if (norm.isEmpty()) throw new RuntimeException("اكتب كلمة واحدة على الأقل دون علامة ناقص");
        String col = bodyOnly ? "b:" : "";
        String fts;
        boolean smart = mode.equals("smart");
        // خانات الشاملة 3.65: كل خانة عبارة متصلة، و«م» عند الخانة = مطابقة الكلمة كاملة، وتُجمع الخانات بـ«و» أو «أو»
        List<List<String>> partWords = new ArrayList<>();
        boolean ordered = "1".equals(q.get("ordered"));
        if (q.containsKey("parts")) {
            JSONArray ps = new JSONArray(q.get("parts"));
            boolean or = "or".equals(q.get("join"));
            StringBuilder b = new StringBuilder();
            for (int i = 0; i < ps.length(); i++) {
                JSONObject pt = ps.getJSONObject(i);
                List<String> ws = normWords(pt.optString("q"));
                if (ws.isEmpty()) continue;
                partWords.add(ws);
                boolean ex = pt.optBoolean("exact");
                // FTS4: العبارة بين علامتي تنصيص، وجزء الكلمة بنجمة داخلها
                StringBuilder ph = new StringBuilder();
                for (String w : ws) { if (ph.length() > 0) ph.append(' '); ph.append(w).append(ex ? "" : "*"); }
                if (b.length() > 0) b.append(or ? " OR " : " ");
                b.append(col).append(ws.size() > 1 || ex ? "\"" + ph + "\"" : ph.toString());
            }
            if (b.length() == 0) throw new RuntimeException("اكتب كلمة أو عبارة في إحدى الخانات");
            fts = b.toString();
            if (!or && partWords.size() < 2) ordered = false;
            if (or) ordered = false;
        } else if (mode.equals("adv")) fts = advancedFts(raw, whole, bodyOnly);
        else if (mode.equals("exact")) fts = col + "\"" + String.join(" ", norm) + "\"";
        else {
            StringBuilder b = new StringBuilder();
            for (String w : norm) { if (b.length() > 0) b.append(mode.equals("any") ? " OR " : " "); b.append(col).append(w).append(whole ? "" : "*"); }
            fts = b.toString();
        }
        if (fts == null) throw new RuntimeException("اكتب كلمة واحدة على الأقل");
        String filter = null;
        String books = q.getOrDefault("books", ""), cats = q.getOrDefault("cats", "");
        if (!books.isEmpty() && books.matches("[0-9,]+")) filter = "(" + books + ")";
        else if (!cats.isEmpty() && cats.matches("[0-9,]+")) filter = "(SELECT id FROM books WHERE cat IN (" + cats + "))";
        int limit = Math.min(MAX_HITS, Integer.parseInt(q.getOrDefault("limit", String.valueOf(MAX_HITS))));
        List<long[]> rows = Desk.db.search(fts, filter, limit + 1);
        boolean capped = rows.size() > limit;
        if (capped) rows = rows.subList(0, limit);
        Map<Long, Integer> scoreOf = new HashMap<>();
        if (smart) { // الترتيب الذكي: العبارة المتصلة أولًا ثم الأقرب فالأقرب
            Map<Long, Integer> sc = new HashMap<>();
            for (long[] r : rows) { Object[] pg = Desk.db.pageById(r[0]); int v = pg == null ? 0 : DeskSmart.score(pg[2] + " " + pg[3], raw); sc.put(r[0], v); scoreOf.merge(r[1], v, Math::max); }
            rows = new ArrayList<>(rows);
            rows.sort((a, b) -> { int c = Integer.compare(scoreOf.get(b[1]), scoreOf.get(a[1])); if (c != 0) return c; c = Long.compare(a[1], b[1]); if (c != 0) return c; return Integer.compare(sc.get(b[0]), sc.get(a[0])); });
        }
        Map<Long, JSONObject> groups = new LinkedHashMap<>();
        int hits = 0, snip = 0;
        List<String> hl = new ArrayList<>(norm);
        for (long[] r : rows) {
            Object[] pg = null;
            if (!negs.isEmpty() || snip < 1500) pg = Desk.db.pageById(r[0]);
            if (ordered) { // «مرتبة»: العبارات بترتيب الخانات في الصفحة
                if (pg == null) pg = Desk.db.pageById(r[0]);
                if (pg == null || !inOrder(Arabic.indexForm(pg[2] + " " + pg[3]), partWords)) continue;
            }
            if (!negs.isEmpty()) {
                if (pg == null) continue;
                String t = " " + Arabic.indexForm(pg[2] + " " + pg[3]) + " ";
                boolean bad = false;
                for (String n : negs) if (t.contains(" " + n)) { bad = true; break; }
                if (bad) continue;
            }
            JSONObject g = groups.get(r[1]);
            if (g == null) {
                DeskDb.BookRow b = Desk.db.book(r[1]);
                g = new JSONObject().put("book", r[1]).put("title", b == null ? "؟" : b.title).put("author", b == null ? "" : b.author)
                        .put("cat", b == null ? -1 : b.cat).put("hits", new JSONArray());
                groups.put(r[1], g);
            }
            JSONObject h = new JSONObject().put("pno", r[2]);
            if (smart && scoreOf.containsKey(r[1])) g.put("best", scoreOf.get(r[1]));
            if (pg != null) {
                h.put("part", pg[4]).put("page", pg[5]);
                String body = (String) pg[2], foot = (String) pg[3];
                String s = snippet(body, hl, 110);
                boolean inFoot = false;
                if (s == null && !foot.isEmpty()) { s = snippet(foot, hl, 110); inFoot = s != null; }
                h.put("snip", s == null ? esc(cut(body, 200)) : s).put("foot", inFoot);
                snip++;
            }
            g.getJSONArray("hits").put(h);
            hits++;
        }
        JSONArray gs = new JSONArray();
        for (JSONObject g : groups.values()) gs.put(g);
        return new JSONObject().put("groups", gs).put("hits", hits).put("books", groups.size()).put("capped", capped)
                .put("ms", System.currentTimeMillis() - t0).put("terms", Desk.arr(hl)).put("fts", fts);
    }

    /** هل تقع العبارات في النص بهذا الترتيب (بأول كلمة من كل عبارة) */
    static boolean inOrder(String text, List<List<String>> parts) {
        int at = 0;
        for (List<String> ws : parts) {
            int i = text.indexOf(ws.get(0), at);
            if (i < 0) return false;
            at = i + ws.get(0).length();
        }
        return true;
    }

    /** البحث في عناوين الفهارس في كل الكتب (كما في الشاملة: «البحث في العناوين») */
    static JSONObject titles(String raw, String cats) {
        List<String> ws = normWords(raw);
        if (ws.isEmpty()) throw new RuntimeException("اكتب كلمة للبحث في العناوين");
        java.util.Set<Long> cs = new java.util.HashSet<>();
        if (cats.matches("[0-9,]+")) for (String c : cats.split(",")) cs.add(Long.parseLong(c));
        Map<Long, JSONObject> groups = new LinkedHashMap<>();
        int n = 0;
        for (Object[] t : Desk.db.allTitles()) {
            if (!cs.isEmpty() && !cs.contains((Long) t[5])) continue;
            String nt = " " + Arabic.indexForm((String) t[3]) + " ";
            boolean all = true;
            for (String w : ws) if (!nt.contains(" " + w) && !nt.contains(" ال" + w) && !nt.contains(w)) { all = false; break; }
            if (!all) continue;
            JSONObject g = groups.computeIfAbsent((Long) t[0], k -> new JSONObject().put("book", t[0]).put("title", t[4]).put("hits", new JSONArray()));
            g.getJSONArray("hits").put(new JSONObject().put("pno", t[1]).put("lvl", t[2]).put("t", t[3]));
            if (++n >= 3000) break;
        }
        JSONArray a = new JSONArray();
        for (JSONObject g : groups.values()) a.put(g);
        return new JSONObject().put("groups", a).put("hits", n).put("terms", Desk.arr(ws));
    }

    /** البحث في أسماء الكتب والمؤلفين */
    static JSONArray findBooks(String raw) {
        List<String> ws = normWords(raw);
        JSONArray a = new JSONArray();
        for (DeskDb.BookRow b : Desk.db.books(-1)) {
            String t = Arabic.indexForm(b.title + " " + b.author + " " + b.info);
            boolean all = true;
            for (String w : ws) if (!t.contains(w)) { all = false; break; }
            if (all) a.put(bookJson(b).put("catName", Desk.db.catName(b.cat)));
        }
        return a;
    }

    static String advancedFts(String raw, boolean whole, boolean bodyOnly) {
        String col = bodyOnly ? "b:" : "";
        Matcher m = Pattern.compile("\"([^\"]+)\"|\\||\\S+").matcher(raw.replace('«', '"').replace('»', '"').replace('“', '"').replace('”', '"'));
        StringBuilder q = new StringBuilder();
        boolean or = false;
        while (m.find()) {
            String tok = m.group();
            if (tok.equals("|") || tok.equals("أو")) { or = q.length() > 0; continue; }
            String part;
            if (m.group(1) != null) {
                String n = Arabic.indexForm(m.group(1)).trim();
                if (n.isEmpty()) continue;
                part = col + "\"" + n + "\"";
            } else {
                if (tok.startsWith("-") || tok.startsWith("−")) continue;
                if (tok.startsWith("+")) tok = tok.substring(1);
                StringBuilder w = new StringBuilder();
                for (String x : Arabic.indexForm(tok).split(" ")) if (!x.isEmpty()) w.append(w.length() > 0 ? " " : "").append(col).append(x).append(whole ? "" : "*");
                if (w.length() == 0) continue;
                part = w.toString();
            }
            if (q.length() > 0) q.append(or ? " OR " : " ");
            q.append(part);
            or = false;
        }
        return q.length() == 0 ? null : q.toString();
    }

    static String esc(String s) { return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;"); }

    static String cut(String s, int n) { s = s.replaceAll("\\s+", " ").trim(); return s.length() > n ? s.substring(0, n) + "…" : s; }

    /** مقتطف حول أول كلمة مطابقة، والكلمات المطابقة ملوّنة بـ <mark>، مهما اختلف التشكيل والهمزات */
    static String snippet(String text, List<String> words, int radius) {
        if (text == null || text.isEmpty()) return null;
        StringBuilder n = new StringBuilder(text.length());
        int[] map = new int[text.length() + 1];
        int k = 0;
        for (int i = 0; i < text.length(); i++) {
            char ch = text.charAt(i);
            if (Arabic.isDiacritic(ch)) continue;
            ch = Arabic.fold(ch);
            n.append(Character.isLetterOrDigit(ch) ? Character.toLowerCase(ch) : ' ');
            map[k++] = i;
        }
        map[k] = text.length();
        String ns = n.toString();
        List<int[]> spans = new ArrayList<>();
        for (String w : words) {
            if (w.isEmpty()) continue;
            int from = 0;
            while (true) {
                int i = ns.indexOf(w, from);
                if (i < 0) break;
                // بداية كلمة أو بعد حرف ملتصق (و، ف، ب، ل، ك، ال)
                boolean start = i == 0 || ns.charAt(i - 1) == ' ' || (i >= 1 && "وفبلك".indexOf(ns.charAt(i - 1)) >= 0 && (i == 1 || ns.charAt(i - 2) == ' '))
                        || (i >= 2 && ns.startsWith("ال", i - 2) && (i == 2 || ns.charAt(i - 3) == ' ' || "وفبلك".indexOf(ns.charAt(i - 3)) >= 0));
                if (start) {
                    int e = i + w.length();
                    while (e < ns.length() && ns.charAt(e) != ' ') e++; // الكلمة إلى آخرها
                    spans.add(new int[]{map[i], map[Math.min(e, k)] });
                }
                from = i + w.length();
                if (spans.size() > 40) break;
            }
        }
        if (spans.isEmpty()) return null;
        spans.sort((a, b) -> Integer.compare(a[0], b[0]));
        int c = spans.get(0)[0];
        int a = Math.max(0, c - radius), b = Math.min(text.length(), c + radius * 2);
        while (a > 0 && !Character.isWhitespace(text.charAt(a))) a--;
        while (b < text.length() && !Character.isWhitespace(text.charAt(b))) b++;
        StringBuilder out = new StringBuilder(a > 0 ? "… " : "");
        int pos = a;
        for (int[] s : spans) {
            if (s[1] <= pos || s[0] >= b) continue;
            int st = Math.max(s[0], pos);
            out.append(esc(text.substring(pos, st))).append("<mark>").append(esc(text.substring(st, Math.min(s[1], b)))).append("</mark>");
            pos = Math.min(s[1], b);
        }
        out.append(esc(text.substring(pos, b)));
        if (b < text.length()) out.append(" …");
        return out.toString().replace("\n", " ");
    }

    // ------------------------------------------------------------------ الاستيراد
    static final String[] IMPORTABLE = {"bok", "mdb", "epub", "docx", "html", "htm", "xhtml", "txt", "md", "zip", "rar", "pdf", "json"};

    static boolean importable(String name) {
        String l = name.toLowerCase(Locale.ROOT);
        for (String e : IMPORTABLE) if (l.endsWith("." + e)) return true;
        return false;
    }

    static void collect(File f, List<File> out) {
        if (f.isDirectory()) {
            File[] l = f.listFiles();
            if (l == null) return;
            java.util.Arrays.sort(l);
            for (File x : l) collect(x, out);
        } else if (f.isFile() && importable(f.getName())) out.add(f);
    }

    static JSONObject importUpload(HttpExchange ex, Map<String, String> q) throws Exception {
        String name = q.getOrDefault("name", "book");
        File dir = new File(Desk.dataDir, "incoming");
        //noinspection ResultOfMethodCallIgnored
        dir.mkdirs();
        File f = new File(dir, System.nanoTime() + "_" + new File(name).getName());
        try (InputStream in = ex.getRequestBody(); OutputStream os = new FileOutputStream(f)) { in.transferTo(os); }
        List<File> l = new ArrayList<>();
        l.add(f);
        return ok().put("job", startImport(l, Long.parseLong(q.getOrDefault("cat", "-1")), true, "استيراد " + name));
    }

    static JSONObject importPick(JSONObject b) throws Exception {
        boolean folder = b.optBoolean("folder");
        List<File> picked = DeskNative.pickFiles(folder);
        if (picked.isEmpty()) return ok().put("job", -1);
        List<File> fs = new ArrayList<>();
        for (File f : picked) collect(f, fs);
        if (fs.isEmpty()) throw new RuntimeException("لا ملفات كتب في ما اخترت");
        return ok().put("job", startImport(fs, b.optLong("cat", -1), false, folder ? "استيراد مجلد: " + picked.get(0).getName() : "استيراد " + fs.size() + " ملف"));
    }

    static JSONArray downloads() {
        JSONArray a = new JSONArray();
        File d = new File(System.getProperty("user.home"), "Downloads");
        File[] l = d.listFiles();
        if (l == null) return a;
        java.util.Arrays.sort(l, (x, y) -> Long.compare(y.lastModified(), x.lastModified()));
        int n = 0;
        for (File f : l) {
            if (!f.isFile() || !importable(f.getName())) continue;
            a.put(new JSONObject().put("path", f.getAbsolutePath()).put("name", f.getName()).put("size", f.length()).put("time", f.lastModified()));
            if (++n >= 40) break;
        }
        return a;
    }

    static long startImport(List<File> files, long cat, boolean deleteAfter, String title) {
        Job j = new Job("import", title);
        j.status = "في الانتظار…";
        importPool.submit(() -> {
            int i = 0;
            for (File f : files) {
                i++;
                if (j.cancel) break;
                String head = (files.size() > 1 ? i + " من " + files.size() + " • " : "") + displayName(f.getName()) + " — ";
                importOne(j, f, displayName(f.getName()), cat, head, null);
                if (deleteAfter) f.delete();
            }
            j.status = j.cancel ? "أُوقف" : "انتهى";
            j.done();
        });
        return j.id;
    }

    static String displayName(String n) { return n.replaceFirst("^\\d{6,}_", ""); }

    interface BookFix { void fix(Book b); }

    /** يستورد ملفًا واحدًا (قد يحوي عدة كتب) ويسجّل النتيجة في المهمة */
    static void importOne(Job j, File f, String name, long cat, String head, BookFix fix) {
        JSONObject it = new JSONObject().put("file", name);
        long t0 = System.currentTimeMillis();
        try {
            if (name.toLowerCase(Locale.ROOT).endsWith(".pdf")) {
                File dir = new File(Desk.dataDir, "pdf");
                //noinspection ResultOfMethodCallIgnored
                dir.mkdirs();
                File out = new File(dir, safeName(name.replaceAll("(?i)\\.pdf$", "")) + ".pdf");
                if (!out.equals(f)) Files.copy(f.toPath(), out.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                it.put("pdf", out.getName()).put("title", out.getName());
                j.item(it);
                return;
            }
            j.status = head + "قراءة الملف…";
            Importer.autoTocMode = Desk.prefs.getInt("index_mode", 0);
            List<Book> got = Importer.importFile(f, name, s -> j.status = head + s);
            JSONArray bs = new JSONArray();
            for (Book b : got) {
                if (j.cancel) break;
                b.title = niceTitle(b.title, name);
                if (fix != null) fix.fix(b);
                long c = cat >= 0 ? cat : Desk.db.pendingCat();
                long id = Desk.db.insertBook(b, c, s -> j.status = head + s);
                if (b.cover != null) {
                    File cd = new File(Desk.dataDir, "covers");
                    //noinspection ResultOfMethodCallIgnored
                    cd.mkdirs();
                    try (FileOutputStream fo = new FileOutputStream(new File(cd, id + ".jpg"))) { fo.write(b.cover); } catch (Exception ignored) { }
                }
                bs.put(new JSONObject().put("id", id).put("title", b.title).put("author", b.author).put("pages", b.pages.size())
                        .put("toc", b.toc.size()).put("tocKind", b.tocKind).put("fmt", b.format).put("notes", Desk.arr(b.notes)));
            }
            it.put("books", bs);
            if (got.isEmpty()) it.put("error", "لم يُعثر في الملف على كتاب");
        } catch (Throwable e) {
            it.put("error", e.getMessage() == null ? e.toString() : e.getMessage());
        }
        it.put("ms", System.currentTimeMillis() - t0);
        j.item(it);
    }

    static String niceTitle(String title, String file) {
        String t = title == null ? "" : title.trim();
        String base = Importer.baseName(file);
        if (t.isEmpty() || t.equalsIgnoreCase("untitled") || t.equals("كتاب") || t.matches("(?i)(book|document|doc|الكتاب|بدون عنوان|[0-9_ -]+)")) return base;
        return t;
    }

    static String safeName(String s) {
        String x = s.replaceAll("[\\\\/:*?\"<>|]", " ").replaceAll("\\s+", " ").trim();
        return x.length() > 90 ? x.substring(0, 90) : x;
    }

    /** تنزيل ملف من مصدر (الشاملة الذهبية، صفحات، أرشيف الإنترنت…) ثم استيراده */
    static long importUrl(JSONObject b) {
        String url = b.getString("url");
        String title = b.optString("title");
        String ext = b.optString("ext", "epub");
        long cat = resolveCat(b);
        Job j = new Job("import", "تنزيل: " + title);
        importPool.submit(() -> {
            File dir = new File(Desk.dataDir, "incoming");
            //noinspection ResultOfMethodCallIgnored
            dir.mkdirs();
            File out = new File(dir, System.nanoTime() + "." + ext);
            try {
                Mcp.download(url, out, (d, t) -> j.status = "تنزيل " + title + " — " + (d >> 10) + " ك.ب" + (t > 0 ? " من " + (t >> 10) : ""));
                if (b.optString("kind").equals("archive")) { // نص OCR من أرشيف الإنترنت: الصفحات مفصولة بفاصل الصفحة
                    String all = new String(Files.readAllBytes(out.toPath()), StandardCharsets.UTF_8);
                    Book bk = new Book();
                    bk.title = title; bk.author = b.optString("author"); bk.format = "txt";
                    List<String> pages = new ArrayList<>();
                    if (all.indexOf('\f') >= 0) Collections.addAll(pages, all.split("\f"));
                    else for (int i = 0; i < all.length(); i += 2500) pages.add(all.substring(i, Math.min(all.length(), i + 2500)));
                    for (int i = 0; i < pages.size(); i++) bk.addPage("", String.valueOf(i + 1), pages.get(i).trim(), "");
                    bk.info = b.optString("info");
                    bk.source = b.optString("src");
                    Importer.finish(bk);
                    long id = Desk.db.insertBook(bk, cat >= 0 ? cat : Desk.db.pendingCat(), s -> j.status = title + " — " + s);
                    j.item(new JSONObject().put("file", title).put("books", new JSONArray().put(new JSONObject().put("id", id).put("title", bk.title).put("author", bk.author)
                            .put("pages", bk.pages.size()).put("toc", bk.toc.size()).put("tocKind", bk.tocKind).put("fmt", "archive"))));
                } else importOne(j, out, safeName(title) + "." + ext, cat, title + " — ", bk -> {
                    if (!title.isEmpty()) bk.title = title;
                    String au = bk.author == null ? "" : bk.author.trim();
                    if (!b.optString("author").isEmpty() && (au.isEmpty() || au.equals("مجهول") || au.equalsIgnoreCase("unknown") || au.equals("غير معروف"))) bk.author = b.optString("author");
                    if (!b.optString("info").isEmpty()) bk.info = (bk.info == null || bk.info.isEmpty() ? "" : bk.info + "\n") + b.optString("info");
                    if (!b.optString("src").isEmpty()) bk.source = b.optString("src");
                });
            } catch (Throwable e) {
                j.item(new JSONObject().put("file", title).put("error", e.getMessage() == null ? e.toString() : e.getMessage()));
            }
            out.delete();
            j.status = "انتهى";
            j.done();
        });
        return j.id;
    }

    static long resolveCat(JSONObject b) {
        long cat = b.optLong("cat", -1);
        if (cat >= 0) return cat;
        String cn = b.optString("catName").trim();
        if (cn.isEmpty()) return -1;
        long c = Desk.db.catByName(cn);
        return c >= 0 ? c : Desk.db.addCat(cn);
    }

    /** كتاب من الجامع: ملفات TXT لكل مجلد، صفحاتها مفصولة بـ PAGE_SEPARATOR ومربوطة بالمصوّر */
    static long importAljam3(JSONObject req) {
        JSONObject book = req.getJSONObject("book");
        JSONArray files = req.getJSONArray("files");
        String title = book.optString("title");
        long cat = resolveCat(req);
        Job j = new Job("import", "الجامع: " + title);
        importPool.submit(() -> {
            JSONObject it = new JSONObject().put("file", "الجامع: " + title);
            try {
                Book b = new Book();
                b.title = title;
                JSONObject au = book.optJSONObject("author"), lbj = book.optJSONObject("library"), ct = book.optJSONObject("category");
                b.author = au == null ? "" : au.optString("name");
                b.format = "txt";
                StringBuilder ids = new StringBuilder();
                int nf = files.length();
                for (int i = 0; i < nf && !j.cancel; i++) {
                    JSONObject f = files.getJSONObject(i);
                    if (ids.length() > 0) ids.append(',');
                    ids.append(f.optLong("id"));
                    String part = nf > 1 ? String.valueOf(i + 1) : "";
                    File out = new File(Desk.dataDir, "aj" + System.nanoTime() + ".txt");
                    final int fi = i;
                    Mcp.download(f.getJSONObject("download_urls").optString("txt"), out, (d, t) -> j.status = "الجامع • " + title + " — تنزيل المجلد " + (fi + 1) + " من " + nf + " • " + (d >> 10) + " ك.ب");
                    PagedText.addTo(b, new String(Files.readAllBytes(out.toPath()), StandardCharsets.UTF_8), part, f.optInt("first_page_number", 1));
                    out.delete();
                }
                b.info = "المصدر: الجامع" + (lbj == null ? "" : " — " + lbj.optString("name")) + (ct == null ? "" : "\nالقسم: " + ct.optString("name"))
                        + "\n" + book.optString("url") + "\nتنبيه من الجامع: النص مستخرج آليًا من المصوّر وقد يحمل أخطاء.";
                b.source = "aljam3:" + book.optLong("id") + ":" + ids + ":scan";
                Importer.autoTocMode = Desk.prefs.getInt("index_mode", 0);
                Importer.finish(b);
                long id = Desk.db.insertBook(b, cat >= 0 ? cat : Desk.db.pendingCat(), s -> j.status = "الجامع • " + title + " — " + s);
                it.put("books", new JSONArray().put(new JSONObject().put("id", id).put("title", b.title).put("author", b.author).put("pages", b.pages.size()).put("toc", b.toc.size()).put("tocKind", b.tocKind).put("fmt", "aljam3")));
            } catch (Throwable e) { it.put("error", e.getMessage() == null ? e.toString() : e.getMessage()); }
            j.item(it);
            j.status = "انتهى";
            j.done();
        });
        return j.id;
    }

    static JSONArray pdfs() {
        JSONArray a = new JSONArray();
        File[] l = new File(Desk.dataDir, "pdf").listFiles();
        if (l == null) return a;
        java.util.Arrays.sort(l, (x, y) -> Long.compare(y.lastModified(), x.lastModified()));
        for (File f : l) if (f.getName().toLowerCase(Locale.ROOT).endsWith(".pdf")) a.put(new JSONObject().put("name", f.getName()).put("size", f.length()).put("time", f.lastModified()));
        return a;
    }

    // ------------------------------------------------------------------ التصدير
    static void export(HttpExchange ex, Map<String, String> q) throws Exception {
        long id = Long.parseLong(q.get("book"));
        String fmt = q.getOrDefault("fmt", "epub");
        boolean foot = !"0".equals(q.get("foot"));
        DeskDb.BookRow r = Desk.db.book(id);
        List<Book.Toc> toc = "0".equals(q.get("toc")) ? new ArrayList<>() : Desk.db.toc(id);
        if (fmt.equals("bok")) { // الشاملة القديمة: يُكتب الملف ويُرسل
            JSONObject o = DeskMore.bok(new JSONObject().put("books", new JSONArray().put(id)).put("combine", false).put("foot", foot ? "keep" : "none").put("toc", !"0".equals(q.get("toc"))));
            File f = new File(o.getJSONArray("files").getJSONObject(0).getString("path"));
            ex.getResponseHeaders().add("Content-Disposition", "attachment; filename=\"book.bok\"; filename*=UTF-8''" + URLEncoder.encode(f.getName(), "UTF-8").replace("+", "%20"));
            Desk.send(ex, 200, "application/octet-stream", Files.readAllBytes(f.toPath()));
            return;
        }
        ByteArrayOutputStream bo = new ByteArrayOutputStream();
        String ext, type;
        EpubWriter.PageSource src = new EpubWriter.PageSource() {
            public int count() { return r.pages; }
            public Book.Page page(int i) { return Desk.db.page(id, i); }
        };
        if (fmt.equals("epub")) {
            EpubWriter.Options o = new EpubWriter.Options();
            o.footnotes = foot;
            o.pageNumbers = true;
            EpubWriter.write(r.title, r.author, toc, src, o, bo);
            ext = "epub"; type = "application/epub+zip";
        } else if (fmt.equals("txt")) {
            StringBuilder sb = new StringBuilder(r.title).append("\n").append(r.author).append("\n\n");
            Map<Integer, List<Book.Toc>> at = tocAt(toc);
            for (int i = 0; i < r.pages; i++) {
                Book.Page p = Desk.db.page(id, i);
                for (Book.Toc t : at.getOrDefault(i, Collections.emptyList())) sb.append("\n").append("#".repeat(Math.max(1, t.level))).append(" ").append(t.title).append("\n");
                sb.append(p.body.trim()).append("\n");
                if (foot && !p.foot.trim().isEmpty()) sb.append("__________\n").append(p.foot.trim()).append("\n");
                sb.append("[").append(p.part.isEmpty() ? "" : "ج" + p.part + " ").append("ص").append(p.page.isEmpty() ? String.valueOf(i + 1) : p.page).append("]\n\n");
            }
            bo.write(sb.toString().getBytes(StandardCharsets.UTF_8));
            ext = "txt"; type = "text/plain; charset=utf-8";
        } else {
            boolean word = fmt.equals("doc");
            StringBuilder sb = new StringBuilder();
            sb.append(word ? "<html xmlns:o='urn:schemas-microsoft-com:office:office' xmlns:w='urn:schemas-microsoft-com:office:word'>" : "<!DOCTYPE html><html lang='ar' dir='rtl'>")
                    .append("<head><meta charset='utf-8'><title>").append(esc(r.title)).append("</title><style>")
                    .append("body{direction:rtl;font-family:'Traditional Arabic','Amiri','Times New Roman';font-size:18pt;line-height:1.7;max-width:46em;margin:auto;padding:1em}")
                    .append("h1{text-align:center}h2,h3,h4{color:#6b3a0a}.foot{font-size:14pt;color:#444;border-top:1px solid #999;margin-top:.5em;padding-top:.3em}")
                    .append(".pg{text-align:center;color:#888;font-size:12pt;margin:1em 0}p{margin:.3em 0;text-align:justify}")
                    .append("</style></head><body dir='rtl'><h1>").append(esc(r.title)).append("</h1><p style='text-align:center'>").append(esc(r.author)).append("</p>");
            if (!word && !toc.isEmpty()) {
                sb.append("<nav><h2>الفهرس</h2><ul>");
                for (int i = 0; i < toc.size(); i++) sb.append("<li style='margin-right:").append((toc.get(i).level - 1) * 1.5).append("em'><a href='#t").append(i).append("'>").append(esc(toc.get(i).title)).append("</a></li>");
                sb.append("</ul></nav>");
            }
            Map<Integer, List<Book.Toc>> at = tocAt(toc);
            int ti = 0;
            for (int i = 0; i < r.pages; i++) {
                Book.Page p = Desk.db.page(id, i);
                for (Book.Toc t : at.getOrDefault(i, Collections.emptyList())) { int lv = Math.min(4, Math.max(2, t.level + 1)); sb.append("<h").append(lv).append(" id='t").append(ti++).append("'>").append(esc(t.title)).append("</h").append(lv).append(">"); }
                for (String para : p.body.split("\n")) if (!para.trim().isEmpty()) sb.append("<p>").append(esc(para.trim())).append("</p>");
                if (foot && !p.foot.trim().isEmpty()) { sb.append("<div class='foot'>"); for (String para : p.foot.split("\n")) if (!para.trim().isEmpty()) sb.append("<p>").append(esc(para.trim())).append("</p>"); sb.append("</div>"); }
                sb.append("<div class='pg'>[").append(p.part.isEmpty() ? "" : "ج" + esc(p.part) + " ").append("ص").append(esc(p.page.isEmpty() ? String.valueOf(i + 1) : p.page)).append("]</div>");
            }
            sb.append("</body></html>");
            bo.write(sb.toString().getBytes(StandardCharsets.UTF_8));
            ext = word ? "doc" : "html"; type = word ? "application/msword" : "text/html; charset=utf-8";
        }
        String fn = safeName(r.title) + "." + ext;
        ex.getResponseHeaders().add("Content-Disposition", "attachment; filename=\"book." + ext + "\"; filename*=UTF-8''" + URLEncoder.encode(fn, "UTF-8").replace("+", "%20"));
        Desk.send(ex, 200, type, bo.toByteArray());
    }

    static Map<Integer, List<Book.Toc>> tocAt(List<Book.Toc> toc) {
        Map<Integer, List<Book.Toc>> m = new HashMap<>();
        for (Book.Toc t : toc) m.computeIfAbsent(t.page, k -> new ArrayList<>()).add(t);
        return m;
    }

    static JSONObject backup() {
        File dir = new File(System.getProperty("user.home"), "Documents");
        if (!dir.isDirectory()) dir = new File(System.getProperty("user.home"));
        File out = new File(dir, "مكتبتي الشاملة - نسخة " + new java.text.SimpleDateFormat("yyyy-MM-dd HH-mm", Locale.ROOT).format(new java.util.Date()) + ".db");
        Desk.db.backup(out);
        return ok().put("path", out.getAbsolutePath()).put("size", out.length());
    }

    static JSONObject merge() throws Exception {
        List<File> f = DeskNative.pickDb();
        if (f.isEmpty()) return ok().put("job", -1);
        Job j = new Job("import", "ضم مكتبة: " + f.get(0).getName());
        importPool.submit(() -> {
            try {
                int n = Desk.db.mergeFrom(f.get(0), s -> j.status = s);
                j.item(new JSONObject().put("file", f.get(0).getName()).put("merged", n));
            } catch (Throwable e) { j.item(new JSONObject().put("file", f.get(0).getName()).put("error", String.valueOf(e.getMessage()))); }
            j.status = "انتهى";
            j.done();
        });
        return ok().put("job", j.id);
    }

    static void reveal(String path) {
        try {
            File f = new File(path.isEmpty() ? Desk.dataDir.getAbsolutePath() : path);
            if (System.getProperty("os.name").toLowerCase(Locale.ROOT).contains("win"))
                new ProcessBuilder("explorer.exe", f.isFile() ? "/select," + f.getAbsolutePath() : f.getAbsolutePath()).start();
            else java.awt.Desktop.getDesktop().open(f.isFile() ? f.getParentFile() : f);
        } catch (Exception ignored) { }
    }

    /** رابط خارجي في المتصفح العادي (المواقع المحمية مثل الشاملة القديمة) */
    static void open(String url) {
        if (!url.startsWith("http://") && !url.startsWith("https://") && !url.equals("claude://")) return; // claude:// يفتح Claude للحاسوب
        try {
            if (System.getProperty("os.name").toLowerCase(Locale.ROOT).contains("win")) new ProcessBuilder("rundll32", "url.dll,FileProtocolHandler", url).start();
            else java.awt.Desktop.getDesktop().browse(new java.net.URI(url));
        } catch (Exception ignored) { }
    }

    static JSONArray fonts() {
        JSONArray a = new JSONArray();
        File[] l = new File(Desk.dataDir, "fonts").listFiles();
        if (l != null) for (File f : l) { String n = f.getName().toLowerCase(Locale.ROOT); if (n.endsWith(".ttf") || n.endsWith(".otf")) a.put(f.getName()); }
        return a;
    }

    static JSONObject fontAdd() throws Exception {
        List<File> fs = DeskNative.pickFonts();
        File dir = new File(Desk.dataDir, "fonts");
        //noinspection ResultOfMethodCallIgnored
        dir.mkdirs();
        JSONArray added = new JSONArray();
        for (File f : fs) { Files.copy(f.toPath(), new File(dir, f.getName()).toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING); added.put(f.getName()); }
        return ok().put("added", added);
    }

    // ------------------------------------------------------------------ وسيط المصادر
    static final String[] PROXY_HOSTS = {"api.goldenshamela.com", "goldenshamela.com", "www.safahat.org", "safahat.org", "aljam3.com", "archive.org",
            "ar.lib.eshia.ir", "lib.eshia.ir", "downloads.hindawi.org", "www.hindawi.org", "huggingface.co",
            "shamela.ws", "api.turath.io", "files.turath.io", "backend.ketabonline.com", "ketabonline.com", "ablibrary.net", "www.rafed.net", "rafed.net", "alkafeel.net", "www.alkafeel.net",
            "gutenberg.org", "www.gutenberg.org", "openlibrary.org", "www.googleapis.com", "www.shiaonlinelibrary.com", "shiaonlinelibrary.com", "lib.eshia.ir"};

    static void proxy(HttpExchange ex, Map<String, String> q) throws Exception {
        String url = q.get("url");
        String host = new URL(url).getHost();
        boolean okHost = false;
        for (String h : PROXY_HOSTS) if (host.equals(h) || host.endsWith("." + h)) okHost = true;
        if (!okHost) { Desk.send(ex, 403, "text/plain", "host".getBytes()); return; }
        String form = q.get("form");
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(20000);
        c.setReadTimeout(45000);
        c.setRequestProperty("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124 Safari/537.36");
        c.setRequestProperty("Accept-Language", "ar,en;q=0.8");
        if (url.contains("/api/")) c.setRequestProperty("Accept", "application/json");
        if (form != null) {
            c.setRequestMethod("POST");
            c.setDoOutput(true);
            c.setRequestProperty("Content-Type", "application/x-www-form-urlencoded");
            try (OutputStream os = c.getOutputStream()) { os.write(form.getBytes(StandardCharsets.UTF_8)); }
        }
        int code = c.getResponseCode();
        InputStream is = code >= 400 ? c.getErrorStream() : c.getInputStream();
        byte[] b = is == null ? new byte[0] : Mcp.readAll(is);
        String ct = c.getContentType();
        Desk.send(ex, code, ct == null ? "text/plain; charset=utf-8" : ct, b);
    }

    // ------------------------------------------------------------------ التحقيق
    static final class Tq {
        final long id = nextJob.getAndIncrement();
        final List<Tahqiq.Result> results = new ArrayList<>();
        volatile boolean stop, running = true;
        volatile int done;
        boolean ai;
        int len;
        String instr = "";
    }

    static final Map<Long, Tq> tqs = new ConcurrentHashMap<>();

    static JSONArray tqServers() {
        JSONArray a = new JSONArray();
        for (Tahqiq.Server s : Tahqiq.SERVERS) a.put(new JSONObject().put("id", s.id).put("name", s.name).put("note", s.note).put("online", s.url != null));
        return a;
    }

    static JSONObject tqExtract(JSONObject b) throws Exception {
        String text = b.optString("text");
        List<Tahqiq.Claim> cl = new ArrayList<>();
        if (b.optBoolean("ai")) {
            String o = Ai.chat(Desk.prefs, Ai.SYSTEM, "استخرج من النص التالي كل دعوى قابلة للتحقق: الآيات، والأحاديث، والأقوال المنسوبة إلى العلماء والكتب، والوقائع التاريخية، والأرقام. "
                    + "اكتب كل دعوى في سطر مستقل يبدأ بنوعها بين قوسين ثم نصها كما ورد، مثل: (حديث) إنما الأعمال بالنيات. لا تكتب شيئًا غير القائمة.\n\n" + text, 2500);
            for (String line : o.split("\n")) {
                String l = line.replaceAll("^[\\s\\-•*\\d.]+", "").trim();
                if (l.length() < 6) continue;
                String kind = "دعوى";
                Matcher m = Pattern.compile("^[(\\[]([^)\\]]{2,20})[)\\]]\\s*").matcher(l);
                if (m.find()) { kind = m.group(1); l = l.substring(m.end()); }
                cl.add(new Tahqiq.Claim(l, kind));
            }
        }
        if (cl.isEmpty()) cl.addAll(Tahqiq.extract(text));
        JSONArray a = new JSONArray();
        for (Tahqiq.Claim c : cl) a.put(new JSONObject().put("text", c.text).put("kind", c.kind));
        return new JSONObject().put("claims", a);
    }

    static long tqStart(JSONObject b) {
        Tq t = new Tq();
        t.ai = b.optBoolean("ai") && !Desk.prefs.getString("ai_url", "").isEmpty();
        t.len = b.optInt("len", 1);
        t.instr = b.optString("instr");
        JSONArray cl = b.getJSONArray("claims");
        for (int i = 0; i < cl.length(); i++) { JSONObject c = cl.getJSONObject(i); t.results.add(new Tahqiq.Result(new Tahqiq.Claim(c.getString("text"), c.optString("kind", "نقل")))); }
        List<Tahqiq.Server> list = new ArrayList<>();
        JSONArray sv = b.getJSONArray("servers");
        for (int i = 0; i < sv.length(); i++) { Tahqiq.Server s = Tahqiq.server(sv.getString(i)); if (s != null) list.add(s); }
        if (list.isEmpty()) throw new RuntimeException("اختر خادمًا واحدًا على الأقل");
        if (t.results.isEmpty()) throw new RuntimeException("لا نقول للتحقيق");
        tqs.put(t.id, t);
        for (Tahqiq.Result r : t.results) {
            r.pending = list.size();
            for (Tahqiq.Server s : list) tqPool.submit(() -> {
                if (!t.stop) {
                    try { tqQuery(r, s); } catch (Exception e) { r.errors.add(s.name + ": " + e.getMessage()); }
                }
                tqServerDone(t, r);
            });
        }
        return t.id;
    }

    static void tqServerDone(Tq t, Tahqiq.Result r) {
        synchronized (r) { r.pending--; if (r.pending > 0) return; }
        if (t.ai && !t.stop) aiPool.submit(() -> {
            try { r.ai = tqAiJudge(t, r); } catch (Exception e) { r.ai = "تعذّر: " + e.getMessage(); }
            tqClaimDone(t);
        });
        else tqClaimDone(t);
    }

    static synchronized void tqClaimDone(Tq t) { t.done++; if (t.done >= t.results.size()) t.running = false; }

    static void tqQuery(Tahqiq.Result r, Tahqiq.Server s) throws Exception {
        String quote = r.claim.quote();
        String key = Tahqiq.key(r.claim);
        if (s.id.equals("local")) {
            List<long[]> rows = Desk.db.search("\"" + Arabic.indexForm(key) + "\"", null, 6);
            if (rows.isEmpty()) {
                String[] w = Arabic.indexForm(key).split(" ");
                StringBuilder b = new StringBuilder();
                for (int i = 0; i < Math.min(6, w.length); i++) b.append(i > 0 ? " " : "").append(w[i]);
                rows = Desk.db.search(b.toString(), null, 6);
            }
            for (long[] row : rows) {
                Object[] pg = Desk.db.pageById(row[0]);
                if (pg == null) continue;
                DeskDb.BookRow br = Desk.db.book(row[1]);
                Tahqiq.Hit h = new Tahqiq.Hit();
                h.server = "local";
                h.book = br == null ? "" : br.title + (br.author.isEmpty() ? "" : " — " + br.author);
                h.ref = "ص" + (String.valueOf(pg[5]).isEmpty() ? String.valueOf(row[2] + 1) : String.valueOf(pg[5]));
                h.snippet = pg[2] + " " + pg[3];
                h.url = "maktabati:" + row[1] + ":" + row[2];
                h.score = Tahqiq.similarity(quote, h.snippet);
                r.hits.add(h);
            }
            return;
        }
        if (s.id.equals("quran")) {
            QuranCheck qc = quran();
            if (qc == null) return;
            for (QuranCheck.Finding f : qc.check(quote, 0, false)) {
                Tahqiq.Hit h = new Tahqiq.Hit();
                h.server = "quran"; h.book = "المصحف"; h.ref = f.ref; h.snippet = f.suggestion;
                h.score = f.exact ? 1 : Math.max(0.62, Tahqiq.similarity(quote, f.suggestion));
                r.hits.add(h);
            }
            return;
        }
        synchronized (s) {
            long gap = s.id.equals("shamela") && !Desk.prefs.getString("shamela_key", "").isEmpty() ? 1100 : s.minGapMs;
            long wait = s.last + gap - System.currentTimeMillis();
            if (wait > 0) Thread.sleep(wait);
            s.last = System.currentTimeMillis();
        }
        JSONObject args = new JSONObject().put(s.arg, s.id.equals("aljam3") ? "\"" + key + "\"" : key);
        if (s.id.equals("aljam3")) args.put("per_page", 6);
        if (s.id.equals("islamic")) args.put("language", "ar").put("limit", 6);
        JSONObject res = Mcp.callRaw(s.url, s.tool, args, s.id.equals("shamela") ? Desk.prefs.getString("shamela_key", "") : null);
        List<Tahqiq.Hit> hs = Tahqiq.hits(s.id, res);
        if (hs.isEmpty() && s.id.equals("aljam3")) hs = Tahqiq.hits(s.id, Mcp.callRaw(s.url, s.tool, new JSONObject().put("q", key).put("per_page", 6), null));
        for (Tahqiq.Hit h : hs) { h.score = Tahqiq.similarity(quote, h.snippet); r.hits.add(h); }
    }

    static String tqAiJudge(Tq t, Tahqiq.Result r) throws Exception {
        StringBuilder u = new StringBuilder();
        if (!t.instr.trim().isEmpty()) u.append("توجيهات المستخدم (التزم بها):\n").append(t.instr.trim()).append("\n\n");
        u.append(Ai.lengthRule(t.len)).append("\n\n");
        u.append("النقل المراد تحقيقه (").append(r.claim.kind).append("):\n").append(r.claim.text).append("\n\n");
        List<Tahqiq.Hit> hs = new ArrayList<>(r.hits);
        hs.sort((a, b) -> Double.compare(b.score, a.score));
        if (hs.isEmpty()) u.append("لم ترجع الخوادم أي نص لهذا النقل.\n");
        int k = 0;
        for (Tahqiq.Hit h : hs) {
            if (k++ >= 5) break;
            Tahqiq.Server sv = Tahqiq.server(h.server);
            u.append("المصدر ").append(k).append(": ").append(sv == null ? h.server : sv.name).append(" — ").append(h.book).append(h.ref.isEmpty() ? "" : " (" + h.ref + ")")
                    .append(String.format(Locale.US, " [تطابق الألفاظ %d%%]", (int) (h.score * 100))).append("\n").append(Tahqiq.window(h.snippet, r.claim.quote(), 900)).append("\n\n");
        }
        u.append("احكم: هل النقل موجود بلفظه، أو محرّف، أو منسوب خطأً، أو لا تكفي المصادر؟");
        return Ai.chat(Desk.prefs, Ai.SYSTEM, u.toString(), t.len == 2 ? 1400 : t.len == 1 ? 500 : 160);
    }

    static JSONObject tqStatus(long id) {
        Tq t = tqs.get(id);
        if (t == null) throw new RuntimeException("لا تحقيق بهذا الرقم");
        JSONArray a = new JSONArray();
        for (Tahqiq.Result r : t.results) {
            JSONArray hs = new JSONArray();
            List<Tahqiq.Hit> l = new ArrayList<>(r.hits);
            l.sort((x, y) -> Double.compare(y.score, x.score));
            for (Tahqiq.Hit h : l) {
                Tahqiq.Server sv = Tahqiq.server(h.server);
                hs.put(new JSONObject().put("server", sv == null ? h.server : sv.name).put("book", h.book).put("ref", h.ref).put("url", h.url)
                        .put("snippet", Tahqiq.window(h.snippet, r.claim.quote(), 700)).put("score", Math.round(h.score * 100)));
                if (hs.length() >= 8) break;
            }
            a.put(new JSONObject().put("text", r.claim.text).put("kind", r.claim.kind).put("pending", r.pending)
                    .put("verdict", r.pending > 0 ? -1 : r.verdict()).put("hits", hs).put("errors", Desk.arr(new ArrayList<>(r.errors)))
                    .put("ai", r.ai == null ? JSONObject.NULL : r.ai)
                    .put("missing", r.best() == null ? new JSONArray() : Desk.arr(Tahqiq.missing(r.claim.quote(), r.best().snippet))));
        }
        return new JSONObject().put("id", id).put("running", t.running).put("done", t.done).put("total", t.results.size()).put("results", a)
                .put("report", Tahqiq.report(t.results, t.len, "تقرير التحقيق"));
    }

    static JSONObject tqSave(JSONObject b) {
        Tq t = tqs.get(b.getLong("id"));
        if (t == null) throw new RuntimeException("لا تحقيق");
        String title = b.optString("title", "تحقيق").trim();
        String rep = Tahqiq.report(t.results, t.len, title);
        Book bk = new Book();
        bk.title = title;
        bk.author = "مكتبتي الشاملة — التحقيق";
        bk.format = "txt";
        bk.source = "tahqiq:" + System.currentTimeMillis();
        bk.info = "تقرير تحقيق النقول";
        for (String part : rep.split("\n(?=\\d+\\. )")) bk.addPage("", String.valueOf(bk.pages.size() + 1), part.trim(), "");
        long cat = Desk.db.catByName("التحقيقات");
        if (cat < 0) cat = Desk.db.addCat("التحقيقات");
        long id = Desk.db.insertBook(bk, cat, null);
        return ok().put("book", id);
    }

    // ------------------------------------------------------------------ الذكاء الاصطناعي
    /** «اسأل مكتبتك»: يبحث في كتبك أولًا ثم يجيب النموذج من النصوص التي وجدها فقط، مع ذكر الكتاب والصفحة */
    static JSONObject aiAsk(JSONObject b) throws Exception {
        String question = b.getString("q").trim();
        String scope = b.optString("cats");
        List<String> words = new ArrayList<>();
        for (String w : normWords(question)) if (w.length() > 2 && !STOP.contains(w)) words.add(w);
        if (words.isEmpty()) words = normWords(question);
        String filter = scope.matches("[0-9,]+") ? "(SELECT id FROM books WHERE cat IN (" + scope + "))" : null;
        List<long[]> rows = new ArrayList<>();
        // أولًا: كل الكلمات، ثم أي كلمة إن قلّت النتائج
        StringBuilder all = new StringBuilder(), any = new StringBuilder();
        for (String w : words) { all.append(all.length() > 0 ? " " : "").append(w).append('*'); any.append(any.length() > 0 ? " OR " : "").append(w).append('*'); }
        rows.addAll(Desk.db.search(all.toString(), filter, 8));
        if (rows.size() < 4) for (long[] r : Desk.db.search(any.toString(), filter, 12)) { boolean dup = false; for (long[] x : rows) if (x[0] == r[0]) dup = true; if (!dup && rows.size() < 8) rows.add(r); }
        StringBuilder ctx = new StringBuilder();
        JSONArray src = new JSONArray();
        int k = 0;
        for (long[] r : rows) {
            Object[] pg = Desk.db.pageById(r[0]);
            if (pg == null) continue;
            DeskDb.BookRow br = Desk.db.book(r[1]);
            String ref = (br == null ? "" : br.title) + " — " + (String.valueOf(pg[4]).isEmpty() ? "" : "ج" + pg[4] + " ") + "ص" + (String.valueOf(pg[5]).isEmpty() ? r[2] + 1 : pg[5]);
            k++;
            ctx.append("[").append(k).append("] ").append(ref).append("\n").append(cut(pg[2] + "\n" + pg[3], 1600)).append("\n\n");
            src.put(new JSONObject().put("n", k).put("book", r[1]).put("pno", r[2]).put("ref", ref));
        }
        if (k == 0) return new JSONObject().put("answer", "لم أجد في كتبك نصوصًا تتعلق بالسؤال. جرّب كلمات أخرى أو وسّع النطاق.").put("sources", src);
        String sys = "أنت باحث في الكتب العربية والإسلامية. أجب عن السؤال من النصوص المعطاة فقط، واذكر رقم المصدر بين معقوفين بعد كل معلومة مثل [2]. "
                + "إن لم تكفِ النصوص فقل ذلك صراحة، ولا تضف من ذاكرتك نصوصًا أو أحكامًا أو أرقام صفحات. اكتب بالعربية.";
        String ans = Ai.chat(Desk.prefs, sys, "السؤال: " + question + "\n\nالنصوص من مكتبة المستخدم:\n\n" + ctx, 1200);
        return new JSONObject().put("answer", ans).put("sources", src);
    }

    static final java.util.Set<String> STOP = new java.util.HashSet<>(java.util.Arrays.asList(
            "ما", "ماذا", "من", "في", "على", "عن", "الى", "الي", "هل", "كيف", "لماذا", "متي", "اين", "هو", "هي", "التي", "الذي", "قال", "عند", "مع", "او", "ثم", "كان", "هذا", "هذه", "ذلك"));

    /** هل Ollama يعمل على هذا الحاسوب؟ وما النماذج المثبتة؟ */
    static JSONObject ollama() {
        JSONObject o = new JSONObject();
        try {
            HttpURLConnection c = (HttpURLConnection) new URL("http://127.0.0.1:11434/api/tags").openConnection();
            c.setConnectTimeout(1200);
            c.setReadTimeout(3000);
            JSONObject r = new JSONObject(new String(Mcp.readAll(c.getInputStream()), StandardCharsets.UTF_8));
            JSONArray ms = new JSONArray();
            JSONArray m = r.optJSONArray("models");
            if (m != null) for (int i = 0; i < m.length(); i++) ms.put(m.getJSONObject(i).optString("name"));
            o.put("running", true).put("models", ms);
        } catch (Exception e) { o.put("running", false); }
        return o;
    }

    static JSONObject quranCheck(String text) {
        QuranCheck qc = quran();
        if (qc == null) throw new RuntimeException("نص المصحف غير موجود في هذه النسخة");
        JSONArray a = new JSONArray();
        for (QuranCheck.Finding f : qc.check(text, 0, false))
            a.put(new JSONObject().put("found", f.found).put("suggestion", f.suggestion).put("ref", f.ref).put("exact", f.exact).put("start", f.start).put("end", f.end));
        return new JSONObject().put("findings", a);
    }
}
