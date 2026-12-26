package com.maktabati.app;

import com.maktabati.core.Arabic;
import com.maktabati.core.Book;
import com.maktabati.core.BokWriter;
import com.maktabati.core.DocxWriter;
import com.maktabati.core.EpubWriter;
import com.maktabati.core.Importer;
import com.maktabati.core.Jet;
import com.sun.net.httpserver.HttpExchange;

import org.apache.lucene.document.Document;
import org.apache.lucene.index.DirectoryReader;
import org.apache.lucene.index.DocValuesType;
import org.apache.lucene.index.FieldInfo;
import org.apache.lucene.index.FieldInfos;
import org.apache.lucene.index.IndexReader;
import org.apache.lucene.index.IndexableField;
import org.apache.lucene.index.LeafReader;
import org.apache.lucene.index.LeafReaderContext;
import org.apache.lucene.index.NumericDocValues;
import org.apache.lucene.index.ReaderUtil;
import org.apache.lucene.index.SortedDocValues;
import org.apache.lucene.index.SortedNumericDocValues;
import org.apache.lucene.index.StoredFields;
import org.apache.lucene.index.Term;
import org.apache.lucene.search.BooleanClause;
import org.apache.lucene.search.BooleanQuery;
import org.apache.lucene.search.IndexSearcher;
import org.apache.lucene.search.PhraseQuery;
import org.apache.lucene.search.PrefixQuery;
import org.apache.lucene.search.Query;
import org.apache.lucene.search.ScoreDoc;
import org.apache.lucene.search.TermQuery;
import org.apache.lucene.search.TopDocs;
import org.apache.lucene.store.NIOFSDirectory;
import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/**
 * «الشاملة المتجددة»: المكتبات الخارجية المنصّبة على الحاسوب (قراءة فقط، لا يُكتب فيها شيء)،
 * والتصدير بالخيارات (التشكيل والحواشي والفهرس)، والحافظات.
 *
 *  s4 = الشاملة 4 الرسمية: database/master.db (الأقسام والكتب والمؤلفون)،
 *       database/book/NNN/&lt;رقم&gt;.db (ترتيب الصفحات وشجرة العناوين، NNN = آخر ثلاثة أرقام)،
 *       database/store/{page,title,…} فهارس لوسين فيها النصوص (body وfoot) ومعها رقم الكتاب والصفحة.
 *  s3 = مكتبة شاملة 3.65 أخرى: Files/main.mdb (0cat و0bok) وBooks/… (كتب مستقلة، وأرشيف Archive فيه عدة كتب).
 */
final class DeskSh {
    private DeskSh() { }

    // ------------------------------------------------------------------ التوجيه
    static boolean handle(HttpExchange ex, String p, Map<String, String> q) throws Exception {
        switch (p) {
            case "status": Desk.json(ex, status()); return true;
            case "path/pick": {
                JSONObject b = Desk.body(ex);
                List<File> f = DeskNative.pickFiles(true);
                if (!f.isEmpty()) setPath(b.getString("kind"), f.get(0).getAbsolutePath());
                Desk.json(ex, status());
                return true;
            }
            case "path/set": { JSONObject b = Desk.body(ex); setPath(b.getString("kind"), b.optString("path")); Desk.json(ex, status()); return true; }
            case "check": Desk.json(ex, check(q.getOrDefault("src", "s4"))); return true;
            case "cats": Desk.json(ex, lib(q.get("src")).cats()); return true;
            case "books": Desk.json(ex, lib(q.get("src")).books(Long.parseLong(q.getOrDefault("cat", "-1")))); return true;
            case "book": Desk.json(ex, bookJson(q.get("src"), Long.parseLong(q.get("id")))); return true;
            case "page": {
                Ext e = ext(q.get("src"), Long.parseLong(q.get("id")));
                int pno = Math.max(0, Math.min(e.book.pages.size() - 1, Integer.parseInt(q.getOrDefault("pno", "0"))));
                Book.Page pg = e.book.pages.isEmpty() ? new Book.Page("", "", "", "") : e.book.pages.get(pno);
                Desk.json(ex, new JSONObject().put("pno", pno).put("part", pg.part).put("page", pg.page).put("body", pg.body).put("foot", pg.foot).put("marked", false));
                return true;
            }
            case "search": Desk.json(ex, s4().search(q)); return true;
            case "psearch": { // بحث شاشة البحث (خانات الشاملة 3.65) بطلب POST حتى لا يطول الرابط بآلاف الكتب
                JSONObject o = Desk.body(ex);
                Map<String, String> m = new HashMap<>();
                for (String k : o.keySet()) { Object v = o.get(k); m.put(k, v instanceof JSONArray ? (k.equals("parts") ? v.toString() : joinIds((JSONArray) v)) : String.valueOf(v)); }
                if ("own".equals(o.optString("src", "own"))) Desk.json(ex, DeskApi.search(m)); else Desk.json(ex, s4().search(m));
                return true;
            }
            case "findin": { // البحث في كتاب واحد (أي مصدر) بمسح صفحاته
                String src = q.getOrDefault("src", "own");
                long id = Long.parseLong(q.get("id"));
                Book b = loadAny(src, id);
                List<String> ws = DeskApi.normWords(q.getOrDefault("q", ""));
                if (ws.isEmpty()) throw new RuntimeException("اكتب كلمة للبحث");
                boolean any = "any".equals(q.get("mode"));
                JSONArray hits = new JSONArray();
                for (int i = 0; i < b.pages.size() && hits.length() < 2000; i++) {
                    Book.Page pg = b.pages.get(i);
                    String t = " " + Arabic.indexForm(pg.body + " " + pg.foot) + " ";
                    int m = 0;
                    for (String w : ws) if (t.contains(w)) m++;
                    if (any ? m == 0 : m < ws.size()) continue;
                    String sn = DeskApi.snippet(pg.body, ws, 110);
                    if (sn == null) sn = DeskApi.snippet(pg.foot, ws, 110);
                    hits.put(new JSONObject().put("pno", i).put("part", pg.part).put("page", pg.page).put("snip", sn == null ? DeskApi.esc(DeskApi.cut(pg.body, 200)) : sn));
                }
                JSONArray gs = new JSONArray();
                if (hits.length() > 0) gs.put(new JSONObject().put("book", id).put("title", b.title).put("author", b.author == null ? "" : b.author).put("hits", hits));
                Desk.json(ex, new JSONObject().put("groups", gs).put("hits", hits.length()).put("books", gs.length()).put("terms", Desk.arr(ws)).put("src", src));
                return true;
            }
            case "import": Desk.json(ex, DeskApi.ok().put("job", importExt(Desk.body(ex)))); return true;
            case "export": { // في الخلفية مع التقدم، فلا تتوقف الواجهة مع الكتب الكبيرة؛ wait للاختبارات
                JSONObject b = Desk.body(ex);
                if (b.optBoolean("wait")) { Desk.json(ex, export(b, null)); return true; }
                JSONArray ids = b.optJSONArray("ids");
                int n = ids == null ? 1 : ids.length();
                DeskApi.Job j = new DeskApi.Job("export", "تصدير " + (n > 1 ? n + " كتب" : "كتاب") + " • " + b.optString("fmt", "bok").toUpperCase(Locale.ROOT));
                j.status = "في الانتظار…";
                POOL.submit(() -> {
                    try {
                        JSONObject r = export(b, j);
                        JSONArray fs = r.getJSONArray("files");
                        for (int i = 0; i < fs.length(); i++) j.item(fs.getJSONObject(i).put("file", fs.getJSONObject(i).getString("name")));
                        j.status = "انتهى";
                    } catch (Throwable e) {
                        j.item(new JSONObject().put("file", "التصدير").put("error", e.getMessage() == null ? e.toString() : e.getMessage()));
                        j.status = "تعذر";
                    }
                    j.done();
                });
                Desk.json(ex, DeskApi.ok().put("job", j.id));
                return true;
            }
            case "outdir/pick": {
                List<File> f = DeskNative.pickFiles(true);
                if (!f.isEmpty()) Desk.prefs.put("sh_out", f.get(0).getAbsolutePath());
                Desk.json(ex, new JSONObject().put("path", outDir().getAbsolutePath()));
                return true;
            }
            case "clip": {
                File f = new File(Desk.dataDir, "clipboards.json");
                Desk.send(ex, 200, "application/json; charset=utf-8", f.isFile() ? Files.readAllBytes(f.toPath()) : "{\"lists\":[]}".getBytes(StandardCharsets.UTF_8));
                return true;
            }
            case "clip/save": {
                JSONObject b = Desk.body(ex);
                File f = new File(Desk.dataDir, "clipboards.json");
                File t = new File(Desk.dataDir, "clipboards.json.tmp");
                Files.write(t.toPath(), b.toString().getBytes(StandardCharsets.UTF_8));
                Files.move(t.toPath(), f.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                Desk.json(ex, DeskApi.ok());
                return true;
            }
            // ---------------------------------------------------------- شاشة تحرير الكتاب (كتب مكتبة البرنامج)
            case "edit/label": { JSONObject b = Desk.body(ex); Desk.db.setLabel(b.getLong("book"), b.getInt("pno"), b.optString("part"), b.optString("page")); Desk.json(ex, DeskApi.ok()); return true; }
            case "edit/insert": {
                JSONObject b = Desk.body(ex);
                JSONArray a = b.getJSONArray("pages");
                List<Book.Page> l = new ArrayList<>();
                for (int i = 0; i < a.length(); i++) { JSONObject x = a.getJSONObject(i); l.add(new Book.Page(x.optString("part"), x.optString("page"), x.optString("body"), x.optString("foot"))); }
                Desk.db.insertPages(b.getLong("book"), b.getInt("at"), l);
                Desk.json(ex, DeskApi.ok().put("pages", Desk.db.book(b.getLong("book")).pages));
                return true;
            }
            case "edit/delete": { JSONObject b = Desk.body(ex); Desk.db.deletePage(b.getLong("book"), b.getInt("pno")); Desk.json(ex, DeskApi.ok().put("pages", Desk.db.book(b.getLong("book")).pages)); return true; }
            case "edit/renumber": {
                JSONObject b = Desk.body(ex);
                long id = b.getLong("book");
                int to = b.optInt("to", Desk.db.book(id).pages - 1);
                Desk.db.renumber(id, b.getInt("from"), to, b.getInt("start"), b.has("part") && !b.optString("part").isEmpty() ? b.optString("part") : null);
                Desk.json(ex, DeskApi.ok());
                return true;
            }
            case "edit/find": Desk.json(ex, editFind(Desk.body(ex))); return true;
            case "edit/replace": Desk.json(ex, editReplace(Desk.body(ex))); return true;
            case "sysfonts": {
                JSONArray a = new JSONArray();
                try {
                    for (String n : java.awt.GraphicsEnvironment.getLocalGraphicsEnvironment().getAvailableFontFamilyNames(new Locale("ar"))) {
                        if (new java.awt.Font(n, java.awt.Font.PLAIN, 12).canDisplayUpTo("بسم الله") == -1) a.put(n);
                    }
                } catch (Throwable ignored) { }
                Desk.json(ex, a);
                return true;
            }
            default: return false;
        }
    }

    /** نمط بحث يتجاوز التشكيل والتطويل (واختلاف الهمزات إن طُلب)، وأول السطر اختياريًّا */
    static java.util.regex.Pattern findPattern(JSONObject o) {
        String q = o.getString("q");
        boolean loose = o.optBoolean("loose", true), punct = o.optBoolean("punct", false), bol = o.optBoolean("bol", false), regex = o.optBoolean("regex", false);
        StringBuilder r = new StringBuilder(bol ? "(?m)^\\s*" : "");
        if (regex) r.append(q);
        else for (int i = 0; i < q.length(); i++) {
            char c = q.charAt(i);
            if (Character.isWhitespace(c)) { r.append(punct ? "[\\s\\p{P}]+" : "\\s+"); continue; }
            if (loose && "اأإآٱ".indexOf(c) >= 0) r.append("[اأإآٱ]");
            else if (loose && (c == 'ي' || c == 'ى')) r.append("[يى]");
            else if (loose && (c == 'ه' || c == 'ة')) r.append("[هة]");
            else r.append(java.util.regex.Pattern.quote(String.valueOf(c)));
            if (loose) r.append("[\\u064B-\\u0652\\u0670\\u0640]*");
        }
        if (o.optBoolean("nextWord")) r.append("\\s*\\S*");
        return java.util.regex.Pattern.compile(r.toString());
    }

    /** البحث عن التالي في الكتاب (F4): من الصفحة from (بعد الموضع pos فيها) */
    static JSONObject editFind(JSONObject o) {
        long id = o.getLong("book");
        int n = Desk.db.book(id).pages, from = Math.max(0, o.optInt("from", 0)), pos = o.optInt("pos", 0);
        java.util.regex.Pattern pt = findPattern(o);
        boolean foot = o.optBoolean("foot", true);
        for (int k = 0; k < n; k++) {
            int pno = (from + k) % n;
            Book.Page pg = Desk.db.page(id, pno);
            String t = pg.body + (foot && !pg.foot.isEmpty() ? "\n__________\n" + pg.foot : "");
            java.util.regex.Matcher m = pt.matcher(t);
            if (m.find(k == 0 ? Math.min(pos, t.length()) : 0)) return new JSONObject().put("found", true).put("pno", pno).put("start", m.start()).put("end", m.end()).put("wrapped", from + k >= n);
        }
        return new JSONObject().put("found", false);
    }

    /** الاستبدال في الكتاب كله (مع نسخة للتراجع لكل صفحة تتغير) */
    static JSONObject editReplace(JSONObject o) {
        long id = o.getLong("book");
        int n = Desk.db.book(id).pages, changed = 0, count = 0;
        java.util.regex.Pattern pt = findPattern(o);
        String rep = o.optString("repl", "");
        boolean foot = o.optBoolean("foot", true);
        for (int pno = 0; pno < n; pno++) {
            Book.Page pg = Desk.db.page(id, pno);
            java.util.regex.Matcher mb = pt.matcher(pg.body), mf = pt.matcher(pg.foot);
            int cb = 0, cf = 0;
            while (mb.find()) cb++;
            if (foot) while (mf.find()) cf++;
            if (cb + cf == 0) continue;
            String nb = cb > 0 ? pt.matcher(pg.body).replaceAll(java.util.regex.Matcher.quoteReplacement(rep)) : pg.body;
            String nf = cf > 0 ? pt.matcher(pg.foot).replaceAll(java.util.regex.Matcher.quoteReplacement(rep)) : pg.foot;
            Desk.db.savePage(id, pno, nb, nf);
            changed++; count += cb + cf;
        }
        return DeskApi.ok().put("pages", changed).put("count", count);
    }

    // ------------------------------------------------------------------ المسارات
    static void setPath(String kind, String path) {
        Desk.prefs.put(kind.equals("s3") ? "sh_s3" : "sh_s4", path == null ? "" : path.trim());
        synchronized (DeskSh.class) {
            if (kind.equals("s3")) { s3 = null; } else { if (s4 != null) s4.close(); s4 = null; }
            cache.clear();
        }
    }

    static String pathOf(String kind) {
        String p = Desk.prefs.getString(kind.equals("s3") ? "sh_s3" : "sh_s4", "");
        if (p.isEmpty() && kind.equals("s4")) {
            for (String c : new String[]{"D:\\shamela4", "C:\\shamela4", "C:\\Program Files\\shamela4", "C:\\Program Files (x86)\\shamela4"}) if (new File(c, "database").isDirectory()) return c;
        }
        return p;
    }

    static JSONObject status() {
        JSONObject o = new JSONObject().put("sh", Desk.SH).put("out", outDir().getAbsolutePath());
        for (String k : new String[]{"s4", "s3"}) {
            JSONObject s = new JSONObject().put("path", pathOf(k));
            try { Lib l = lib(k); s.put("ok", true).put("books", l.count()).put("root", l.root().getAbsolutePath()); }
            catch (Exception e) { s.put("ok", false).put("err", e.getMessage() == null ? e.toString() : e.getMessage()); }
            o.put(k, s);
        }
        return o;
    }

    interface Lib {
        File root();
        int count() throws Exception;
        JSONArray cats() throws Exception;
        JSONArray books(long cat) throws Exception;
        Ext load(long id) throws Exception;
    }

    static String joinIds(JSONArray a) { StringBuilder b = new StringBuilder(); for (int i = 0; i < a.length(); i++) { if (b.length() > 0) b.append(','); b.append(a.get(i)); } return b.toString(); }

    static S4 s4;
    static S3 s3;

    static synchronized S4 s4() throws Exception {
        if (s4 == null) s4 = new S4(S4.findRoot(pathOf("s4")));
        return s4;
    }

    static synchronized S3 s3() throws Exception {
        if (s3 == null) s3 = new S3(S3.findRoot(pathOf("s3")));
        return s3;
    }

    static Lib lib(String src) throws Exception {
        if ("s3".equals(src)) return s3();
        if ("s4".equals(src)) return s4();
        throw new RuntimeException("مصدر غير معروف: " + src);
    }

    // ------------------------------------------------------------------ كتاب خارجي في الذاكرة
    static final class Ext {
        Book book;
        String cat = "", death = "";
        long[] pids = new long[0]; // رقم الصفحة الأصلي (id) لكل صفحة
    }

    static final Map<String, Ext> cache = Collections.synchronizedMap(new LinkedHashMap<String, Ext>(8, .75f, true) {
        @Override protected boolean removeEldestEntry(Map.Entry<String, Ext> e) { return size() > 4; }
    });

    static Ext ext(String src, long id) throws Exception {
        String k = src + ":" + id;
        Ext e = cache.get(k);
        if (e == null) { e = lib(src).load(id); cache.put(k, e); }
        return e;
    }

    static JSONObject bookJson(String src, long id) throws Exception {
        Ext e = ext(src, id);
        Book b = e.book;
        JSONObject o = new JSONObject().put("id", id).put("src", src).put("title", b.title).put("author", b.author == null ? "" : b.author)
                .put("info", b.info == null ? "" : b.info).put("pages", b.pages.size()).put("toc", b.toc.size()).put("catName", e.cat).put("death", e.death)
                .put("fmt", src);
        JSONArray toc = new JSONArray();
        for (Book.Toc t : b.toc) toc.put(new JSONArray().put(t.page).put(t.level).put(t.title));
        o.put("tocList", toc);
        JSONArray labels = new JSONArray(), parts = new JSONArray(), pids = new JSONArray();
        String last = null;
        for (int i = 0; i < b.pages.size(); i++) {
            Book.Page pg = b.pages.get(i);
            labels.put(new JSONArray().put(pg.part).put(pg.page));
            if (!pg.part.equals(last)) { parts.put(new JSONArray().put(pg.part).put(i)); last = pg.part; }
            if (i < e.pids.length) pids.put(e.pids[i]);
        }
        return o.put("labels", labels).put("parts", parts).put("pids", pids);
    }

    // ------------------------------------------------------------------ الشاملة 4
    static final class S4 implements Lib {
        final File db;
        final Connection master;
        final Map<String, DirectoryReader> readers = new HashMap<>();
        final Map<Long, String[]> meta = new HashMap<>(); // رقم الكتاب ← {الاسم، المؤلف، الوفاة، القسم}
        final Map<Long, String> catNames = new LinkedHashMap<>();

        static File findRoot(String p) {
            if (p == null || p.trim().isEmpty()) throw new RuntimeException("لم يُحدَّد مسار الشاملة 4 بعد");
            File f = new File(p.trim());
            for (File c : new File[]{f, new File(f, "database"), f.getParentFile()}) {
                if (c != null && new File(c, "master.db").isFile() && new File(c, "book").isDirectory()) return c;
            }
            throw new RuntimeException("لم أجد master.db ومجلد book في: " + p + " — اختر مجلد الشاملة 4 أو مجلد database داخله");
        }

        S4(File db) throws Exception {
            this.db = db;
            org.sqlite.SQLiteConfig cfg = new org.sqlite.SQLiteConfig();
            cfg.setReadOnly(true);
            master = DriverManager.getConnection("jdbc:sqlite:" + new File(db, "master.db").getAbsolutePath(), cfg.toProperties());
            try (PreparedStatement ps = master.prepareStatement("SELECT category_id, category_name FROM category ORDER BY category_order, category_id"); ResultSet rs = ps.executeQuery()) {
                while (rs.next()) catNames.put(rs.getLong(1), rs.getString(2));
            }
            try (PreparedStatement ps = master.prepareStatement("SELECT b.book_id, b.book_name, a.author_name, COALESCE(a.death_text, a.death_number), b.book_category "
                    + "FROM book b LEFT JOIN author a ON a.author_id = b.main_author"); ResultSet rs = ps.executeQuery()) {
                while (rs.next()) meta.put(rs.getLong(1), new String[]{nz(rs.getString(2)), nz(rs.getString(3)), nz(rs.getString(4)), String.valueOf(rs.getLong(5))});
            }
        }

        public File root() { return db; }
        public int count() { return meta.size(); }

        synchronized void close() {
            for (DirectoryReader r : readers.values()) try { r.close(); } catch (Exception ignored) { }
            readers.clear();
            try { master.close(); } catch (Exception ignored) { }
        }

        /** قارئ فهرس لوسين (قراءة فقط؛ NIOFS حتى لا تُقفل الملفات فتبقى الشاملة 4 قادرة على تحديث فهارسها) */
        synchronized DirectoryReader reader(String name) throws Exception {
            DirectoryReader r = readers.get(name);
            if (r != null) {
                DirectoryReader nr = DirectoryReader.openIfChanged(r);
                if (nr != null) { try { r.close(); } catch (Exception ignored) { } r = nr; readers.put(name, r); }
                return r;
            }
            File d = new File(new File(db, "store"), name);
            if (!d.isDirectory()) throw new RuntimeException("لا يوجد فهرس " + name + " في " + d);
            r = DirectoryReader.open(new NIOFSDirectory(d.toPath()));
            readers.put(name, r);
            return r;
        }

        public JSONArray cats() throws Exception {
            Map<Long, Integer> n = new HashMap<>();
            for (String[] m : meta.values()) n.merge(Long.parseLong(m[3]), 1, Integer::sum);
            JSONArray a = new JSONArray();
            for (Map.Entry<Long, String> c : catNames.entrySet()) a.put(new JSONObject().put("id", c.getKey()).put("name", c.getValue()).put("count", n.getOrDefault(c.getKey(), 0)));
            return a;
        }

        public JSONArray books(long cat) throws Exception {
            JSONArray a = new JSONArray();
            try (PreparedStatement ps = master.prepareStatement("SELECT b.book_id, b.book_name, a.author_name, COALESCE(a.death_text, a.death_number), b.book_category, a.death_number "
                    + "FROM book b LEFT JOIN author a ON a.author_id = b.main_author WHERE (? < 0 OR b.book_category = ?) AND COALESCE(b.hidden, 0) = 0 ORDER BY b.book_name")) {
                ps.setLong(1, cat);
                ps.setLong(2, cat);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) a.put(new JSONObject().put("id", rs.getLong(1)).put("title", nz(rs.getString(2))).put("author", nz(rs.getString(3)))
                            .put("death", nz(rs.getString(4))).put("cat", rs.getLong(5)).put("dn", rs.getLong(6)));
                }
            }
            return a;
        }

        File bookDb(long id) { return new File(new File(new File(db, "book"), String.format(Locale.ROOT, "%03d", id % 1000)), id + ".db"); }

        /** كل وثائق كتاب واحد في فهرس: book_key أولًا (مصطلح)، وإلا قيمة book العددية */
        List<Integer> docsOf(DirectoryReader r, long id) throws Exception {
            IndexSearcher s = new IndexSearcher(r);
            List<Query> tries = new ArrayList<>();
            tries.add(new TermQuery(new Term("book_key", String.valueOf(id))));
            tries.add(new TermQuery(new Term("book", String.valueOf(id))));
            FieldInfo fi = FieldInfos.getMergedFieldInfos(r).fieldInfo("book");
            if (fi != null && fi.getDocValuesType() == DocValuesType.NUMERIC) tries.add(org.apache.lucene.document.NumericDocValuesField.newSlowExactQuery("book", id));
            if (fi != null && fi.getDocValuesType() == DocValuesType.SORTED_NUMERIC) tries.add(org.apache.lucene.document.SortedNumericDocValuesField.newSlowExactQuery("book", id));
            for (Query q : tries) {
                int n = s.count(q);
                if (n <= 0) continue;
                TopDocs td = s.search(q, n);
                List<Integer> out = new ArrayList<>();
                for (ScoreDoc sd : td.scoreDocs) out.add(sd.doc);
                Collections.sort(out);
                return out;
            }
            return new ArrayList<>();
        }

        public Ext load(long id) throws Exception {
            String[] m = meta.get(id);
            if (m == null) throw new RuntimeException("الكتاب " + id + " غير موجود في الشاملة 4");
            // ترتيب الصفحات والعناوين من ملف الكتاب
            List<long[]> pg = new ArrayList<>();   // {id}
            List<String[]> lab = new ArrayList<>(); // {part, page}
            List<long[]> tt = new ArrayList<>();   // {id, page, parent}
            File bf = bookDb(id);
            if (bf.isFile()) {
                org.sqlite.SQLiteConfig cfg = new org.sqlite.SQLiteConfig();
                cfg.setReadOnly(true);
                try (Connection c = DriverManager.getConnection("jdbc:sqlite:" + bf.getAbsolutePath(), cfg.toProperties())) {
                    try (PreparedStatement ps = c.prepareStatement("SELECT id, part, page FROM page ORDER BY id"); ResultSet rs = ps.executeQuery()) {
                        while (rs.next()) { pg.add(new long[]{rs.getLong(1)}); lab.add(new String[]{nz(rs.getString(2)), rs.getObject(3) == null ? "" : String.valueOf(rs.getLong(3))}); }
                    }
                    try (PreparedStatement ps = c.prepareStatement("SELECT id, page, parent FROM title ORDER BY id"); ResultSet rs = ps.executeQuery()) {
                        while (rs.next()) tt.add(new long[]{rs.getLong(1), rs.getLong(2), rs.getLong(3)});
                    }
                } catch (Exception ignored) { }
            }
            // النصوص من الفهرس
            Map<Long, String[]> text = new HashMap<>();
            DirectoryReader r = reader("page");
            Docs d = new Docs(r, docsOf(r, id));
            for (int i = 0; i < d.docs.size(); i++) {
                Document doc = d.doc(i);
                Long pid = d.num(i, "page");
                if (pid == null) pid = tailNum(doc.get("id"));
                if (pid == null) pid = (long) i + 1;
                text.put(pid, new String[]{nz(doc.get("body")), nz(doc.get("foot")), nz(doc.get("comment"))});
            }
            Map<Long, String> titles = new HashMap<>();
            try {
                DirectoryReader tr = reader("title");
                Docs td = new Docs(tr, docsOf(tr, id));
                for (int i = 0; i < td.docs.size(); i++) {
                    Document doc = td.doc(i);
                    Long tid = tailNum(doc.get("id"));
                    if (tid == null) tid = td.num(i, "id");
                    String body = nz(doc.get("body"));
                    if (tid != null) titles.put(tid, body);
                    if (tt.isEmpty()) { Long p = td.num(i, "page"); Long par = tailNum(doc.get("parent")); tt.add(new long[]{tid == null ? i + 1 : tid, p == null ? 0 : p, par == null ? 0 : par}); }
                }
            } catch (Exception ignored) { }
            if (pg.isEmpty()) { // لا ملف كتاب: ترتيب الفهرس نفسه
                for (Long k : new TreeMap<>(text).keySet()) { pg.add(new long[]{k}); lab.add(new String[]{"", String.valueOf(k)}); }
            }
            Ext e = new Ext();
            Book b = new Book();
            b.title = m[0]; b.author = m[1]; b.format = "s4"; b.source = "s4:" + id;
            e.death = m[2];
            e.cat = catNames.getOrDefault(Long.parseLong(m[3]), "");
            e.pids = new long[pg.size()];
            Map<Long, Integer> idx = new HashMap<>();
            for (int i = 0; i < pg.size(); i++) {
                long pid = pg.get(i)[0];
                e.pids[i] = pid;
                idx.put(pid, i);
                String[] t = text.getOrDefault(pid, new String[]{"", "", ""});
                String foot = t[1];
                if (!t[2].isEmpty()) foot = (foot.isEmpty() ? "" : foot + "\n") + "[تعليق] " + t[2];
                b.addPage(lab.get(i)[0], lab.get(i)[1], clean4(t[0]), clean4(foot));
            }
            Map<Long, Long> parent = new HashMap<>();
            for (long[] t : tt) parent.put(t[0], t[2]);
            for (long[] t : tt) {
                String tit = titles.getOrDefault(t[0], "").trim();
                if (tit.isEmpty()) continue;
                int lvl = 1;
                Long p = parent.get(t[0]);
                Set<Long> seen = new HashSet<>();
                while (p != null && p != 0 && seen.add(p) && lvl < 9) { lvl++; p = parent.get(p); }
                Integer pi = idx.get(t[1]);
                if (pi == null) { // أقرب صفحة بعدها
                    pi = 0;
                    for (int i = 0; i < e.pids.length; i++) if (e.pids[i] >= t[1]) { pi = i; break; }
                }
                b.toc.add(new Book.Toc(pi, lvl, tit));
            }
            b.info = "الكتاب: " + m[0] + (m[1].isEmpty() ? "" : "\nالمؤلف: " + m[1]) + (m[2].isEmpty() ? "" : " (ت " + m[2] + ")") + (e.cat.isEmpty() ? "" : "\nالقسم: " + e.cat);
            try { String card = bookCard(id); if (!card.isEmpty()) b.info = card; } catch (Exception ignored) { }
            // ما لا تذكره بطاقة الشاملة 4 نفسها يُكمَّل من قاعدتها: المؤلف ووفاته، والقسم، والأجزاء والصفحات، والترقيم، ورقم الكتاب
            StringBuilder extra = new StringBuilder();
            if (!m[1].isEmpty() && !b.info.contains(m[1])) extra.append("\nالمؤلف: ").append(m[1]).append(m[2].isEmpty() ? "" : " (ت " + m[2] + ")");
            if (!e.cat.isEmpty() && !b.info.contains("القسم")) extra.append("\nالقسم: ").append(e.cat);
            java.util.Set<String> partSet = new java.util.LinkedHashSet<>();
            for (Book.Page bp : b.pages) partSet.add(bp.part == null ? "" : bp.part);
            if (!b.info.contains("عدد الأجزاء") && partSet.size() > 1) extra.append("\nعدد الأجزاء: ").append(partSet.size());
            if (!b.info.contains("عدد الصفحات")) extra.append("\nعدد الصفحات: ").append(b.pages.size());
            try (PreparedStatement ps = master.prepareStatement("SELECT printed FROM book WHERE book_id = ?")) {
                ps.setLong(1, id);
                try (ResultSet rs = ps.executeQuery()) { if (rs.next() && rs.getInt(1) == 1 && !b.info.contains("موافق للمطبوع")) extra.append("\n[ترقيم الكتاب موافق للمطبوع]"); }
            } catch (Exception ignored) { }
            extra.append("\n[المصدر: المكتبة الشاملة 4، رقم الكتاب ").append(id).append("]");
            b.info = (b.info + extra).trim();
            e.book = b;
            return e;
        }

        /** بطاقة الكتاب من فهرس store/book إن وُجدت فيه */
        String bookCard(long id) throws Exception {
            DirectoryReader r = reader("book");
            IndexSearcher s = new IndexSearcher(r);
            for (String f : new String[]{"id", "book_key", "book"}) {
                TopDocs td = s.search(new TermQuery(new Term(f, String.valueOf(id))), 1);
                if (td.scoreDocs.length == 0) continue;
                Document d = s.storedFields().document(td.scoreDocs[0].doc);
                for (String k : new String[]{"betaka", "card", "info", "body", "meta"}) if (d.get(k) != null && d.get(k).length() > 10) return clean4(d.get(k));
            }
            return "";
        }

        // ---------------------------------------------------------- البحث بفهارس الشاملة 4 نفسها
        JSONObject search(Map<String, String> q) throws Exception {
            long t0 = System.currentTimeMillis();
            String raw = q.getOrDefault("q", "").trim();
            if (raw.isEmpty()) throw new RuntimeException("اكتب كلمة أو عبارة للبحث");
            String mode = q.getOrDefault("mode", "all");
            boolean titlesOnly = "titles".equals(q.get("field"));
            boolean inFoot = !"0".equals(q.get("foot"));
            int limit = Math.min(3000, Integer.parseInt(q.getOrDefault("limit", "1000")));
            List<String> words = new ArrayList<>();
            for (String w : raw.replace("\"", " ").replace("«", " ").replace("»", " ").trim().split("\\s+")) if (!w.isEmpty()) words.add(w);
            DirectoryReader r = reader(titlesOnly ? "title" : "page");
            FieldInfos fis = FieldInfos.getMergedFieldInfos(r);
            List<String> fields = new ArrayList<>();
            for (String f : titlesOnly ? new String[]{"n_body", "body"} : inFoot ? new String[]{"n_body", "body", "n_foot", "foot"} : new String[]{"n_body", "body"}) if (fis.fieldInfo(f) != null) fields.add(f);
            BooleanQuery.Builder top = new BooleanQuery.Builder();
            // خانات الشاملة 3.65 (عبارة في كل خانة، «م» للمطابقة، «و» أو «أو»، و«مرتبة»)
            List<List<String>> parts = new ArrayList<>();
            List<Boolean> exacts = new ArrayList<>();
            boolean pOr = "or".equals(q.get("join")), ordered = "1".equals(q.get("ordered"));
            if (q.containsKey("parts")) {
                JSONArray ps = new JSONArray(q.get("parts"));
                for (int i = 0; i < ps.length(); i++) {
                    List<String> ws = new ArrayList<>();
                    for (String w : ps.getJSONObject(i).optString("q").replace("\"", " ").trim().split("\\s+")) if (!w.isEmpty()) ws.add(w);
                    if (ws.isEmpty()) continue;
                    parts.add(ws); exacts.add(ps.getJSONObject(i).optBoolean("exact"));
                }
                if (parts.isEmpty()) throw new RuntimeException("اكتب كلمة أو عبارة في إحدى الخانات");
                if (pOr || parts.size() < 2) ordered = false;
            }
            for (String f : fields) {
                Query fq;
                if (!parts.isEmpty()) {
                    BooleanQuery.Builder bb = new BooleanQuery.Builder();
                    for (int k = 0; k < parts.size(); k++) {
                        List<String> ws = parts.get(k);
                        Query pq;
                        if (ws.size() > 1 && exacts.get(k)) { PhraseQuery.Builder pb = new PhraseQuery.Builder(); for (String w : ws) pb.add(new Term(f, norm4(w))); pq = pb.build(); }
                        else if (ws.size() == 1) pq = wordQuery(f, ws.get(0), !exacts.get(k));
                        else { BooleanQuery.Builder wb = new BooleanQuery.Builder(); for (String w : ws) wb.add(wordQuery(f, w, true), BooleanClause.Occur.MUST); pq = wb.build(); }
                        bb.add(pq, pOr ? BooleanClause.Occur.SHOULD : BooleanClause.Occur.MUST);
                    }
                    fq = bb.build();
                } else if (mode.equals("exact") && words.size() > 1) {
                    PhraseQuery.Builder pb = new PhraseQuery.Builder();
                    for (String w : words) pb.add(new Term(f, norm4(w)));
                    fq = pb.build();
                } else {
                    BooleanQuery.Builder bb = new BooleanQuery.Builder();
                    for (String w : words) bb.add(wordQuery(f, w, !"1".equals(q.get("whole"))), mode.equals("any") ? BooleanClause.Occur.SHOULD : BooleanClause.Occur.MUST);
                    fq = bb.build();
                }
                top.add(fq, BooleanClause.Occur.SHOULD);
            }
            Set<Long> onlyBooks = new HashSet<>();
            String bs = q.getOrDefault("books", ""), cs = q.getOrDefault("cats", "");
            if (bs.matches("[0-9,]+")) for (String x : bs.split(",")) onlyBooks.add(Long.parseLong(x));
            else if (cs.matches("[0-9,]+")) {
                Set<String> cc = new HashSet<>(java.util.Arrays.asList(cs.split(",")));
                for (Map.Entry<Long, String[]> m : meta.entrySet()) if (cc.contains(m.getValue()[3])) onlyBooks.add(m.getKey());
            }
            IndexSearcher s = new IndexSearcher(r);
            Query query = top.build();
            TopDocs td = s.search(query, onlyBooks.isEmpty() ? limit : Math.min(200000, limit * 40));
            List<Integer> hits = new ArrayList<>();
            for (ScoreDoc sd : td.scoreDocs) hits.add(sd.doc);
            Docs d = new Docs(r, hits);
            List<String> hl = DeskApi.normWords(raw);
            Map<Long, JSONObject> groups = new LinkedHashMap<>();
            int n = 0;
            for (int i = 0; i < d.docs.size() && n < limit; i++) {
                Long book = d.num(i, "book");
                Document doc = d.doc(i);
                if (book == null) book = headNum(doc.get("id"));
                if (book == null) book = parse(doc.get("book_key"));
                if (book == null || (!onlyBooks.isEmpty() && !onlyBooks.contains(book))) continue;
                Long page = d.num(i, "page");
                if (page == null && !titlesOnly) page = tailNum(doc.get("id"));
                JSONObject g = groups.get(book);
                if (g == null) {
                    String[] m = meta.getOrDefault(book, new String[]{"؟", "", "", "0"});
                    g = new JSONObject().put("book", book).put("title", m[0]).put("author", m[1]).put("cat", Long.parseLong(m[3])).put("hits", new JSONArray());
                    groups.put(book, g);
                }
                String body = clean4(nz(doc.get("body"))), foot = clean4(nz(doc.get("foot")));
                if (ordered || (!parts.isEmpty() && !pOr && hasLooseMulti(parts, exacts))) { // العبارة متصلة وبترتيب الخانات
                    String t = Arabic.indexForm(body + " " + foot);
                    if (!phrasesOk(t, parts, exacts) || (ordered && !inOrder4(t, parts))) continue;
                }
                String sn = DeskApi.snippet(body, hl, 110);
                boolean f = false;
                if (sn == null && !foot.isEmpty()) { sn = DeskApi.snippet(foot, hl, 110); f = sn != null; }
                g.getJSONArray("hits").put(new JSONObject().put("pid", page == null ? 0 : page).put("snip", sn == null ? DeskApi.esc(DeskApi.cut(body, 200)) : sn).put("foot", f));
                n++;
            }
            JSONArray gs = new JSONArray();
            for (JSONObject g : groups.values()) gs.put(g);
            return new JSONObject().put("groups", gs).put("hits", n).put("books", groups.size()).put("capped", td.totalHits.value() > n)
                    .put("ms", System.currentTimeMillis() - t0).put("terms", Desk.arr(hl)).put("src", "s4");
        }

        boolean hasLooseMulti(List<List<String>> parts, List<Boolean> ex) { for (int i = 0; i < parts.size(); i++) if (parts.get(i).size() > 1 && !ex.get(i)) return true; return false; }

        /** العبارة غير المطابقة (أجزاء كلمات) متصلة في النص */
        boolean phrasesOk(String t, List<List<String>> parts, List<Boolean> ex) {
            for (int i = 0; i < parts.size(); i++) {
                List<String> ws = parts.get(i);
                if (ws.size() < 2 || ex.get(i)) continue;
                StringBuilder re = new StringBuilder();
                for (String w : ws) { String n = Arabic.indexForm(w).trim(); if (n.isEmpty()) continue; if (re.length() > 0) re.append("\\S*\\s+\\S*"); re.append(java.util.regex.Pattern.quote(n)); }
                if (re.length() > 0 && !java.util.regex.Pattern.compile(re.toString()).matcher(t).find()) return false;
            }
            return true;
        }

        boolean inOrder4(String t, List<List<String>> parts) {
            List<List<String>> n = new ArrayList<>();
            for (List<String> ws : parts) { List<String> x = new ArrayList<>(); for (String w : ws) { String k = Arabic.indexForm(w).trim(); if (!k.isEmpty()) x.add(k); } if (!x.isEmpty()) n.add(x); }
            return DeskApi.inOrder(t, n);
        }

        Query wordQuery(String f, String w, boolean prefix) {
            BooleanQuery.Builder b = new BooleanQuery.Builder();
            Set<String> forms = new HashSet<>();
            forms.add(norm4(w));
            forms.add(Arabic.stripDiacritics(w));
            forms.add(Arabic.indexForm(w).trim());
            for (String x : forms) {
                if (x.isEmpty()) continue;
                b.add(new TermQuery(new Term(f, x)), BooleanClause.Occur.SHOULD);
                if (prefix && x.length() > 2) b.add(new PrefixQuery(new Term(f, x)), BooleanClause.Occur.SHOULD);
            }
            return b.build();
        }
    }

    /** وثائق مرتبة مع قراءة القيم العددية (DocValues) دفعة واحدة لكل جزء من الفهرس */
    static final class Docs {
        final IndexReader r;
        final List<Integer> docs;
        final StoredFields sf;
        final Map<String, Long[]> nums = new HashMap<>();

        Docs(IndexReader r, List<Integer> docs) throws Exception {
            this.r = r;
            this.docs = new ArrayList<>(docs);
            Collections.sort(this.docs);
            this.sf = r.storedFields();
        }

        Document doc(int i) throws Exception { return sf.document(docs.get(i)); }

        Long num(int i, String field) throws Exception {
            Long[] v = nums.get(field);
            if (v == null) { v = readNums(field); nums.put(field, v); }
            return v[i];
        }

        Long[] readNums(String field) throws Exception {
            Long[] out = new Long[docs.size()];
            List<LeafReaderContext> leaves = r.leaves();
            int cur = -1;
            NumericDocValues nd = null;
            SortedNumericDocValues sn = null;
            SortedDocValues so = null;
            for (int i = 0; i < docs.size(); i++) {
                int doc = docs.get(i);
                int li = ReaderUtil.subIndex(doc, leaves);
                LeafReaderContext c = leaves.get(li);
                if (li != cur) {
                    cur = li;
                    LeafReader lr = c.reader();
                    nd = null; sn = null; so = null;
                    FieldInfo fi = lr.getFieldInfos().fieldInfo(field);
                    if (fi != null) {
                        DocValuesType t = fi.getDocValuesType();
                        if (t == DocValuesType.NUMERIC) nd = lr.getNumericDocValues(field);
                        else if (t == DocValuesType.SORTED_NUMERIC) sn = lr.getSortedNumericDocValues(field);
                        else if (t == DocValuesType.SORTED) so = lr.getSortedDocValues(field);
                    }
                }
                int d = doc - c.docBase;
                if (nd != null && nd.docID() <= d && nd.advanceExact(d)) out[i] = nd.longValue();
                else if (sn != null && sn.docID() <= d && sn.advanceExact(d)) out[i] = sn.nextValue();
                else if (so != null && so.docID() <= d && so.advanceExact(d)) out[i] = parse(so.lookupOrd(so.ordValue()).utf8ToString());
            }
            return out;
        }
    }

    static Long parse(String s) {
        if (s == null) return null;
        try { return Long.parseLong(s.trim()); } catch (Exception e) { return null; }
    }

    /** «26001-15» ← 15 */
    static Long tailNum(String s) {
        if (s == null) return null;
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("(\\d+)\\s*$").matcher(s);
        return m.find() ? Long.parseLong(m.group(1)) : null;
    }

    /** «26001-15» ← 26001 */
    static Long headNum(String s) {
        if (s == null || !s.contains("-")) return null;
        return parse(s.substring(0, s.indexOf('-')));
    }

    /** تطبيع الكلمة كما يغلب على فهارس الشاملة 4: بلا تشكيل ولا تطويل، والهمزات ألفًا */
    static String norm4(String w) {
        String s = Arabic.stripDiacritics(w).replace("ـ", "");
        s = s.replace('أ', 'ا').replace('إ', 'ا').replace('آ', 'ا').replace('ٱ', 'ا');
        return s.trim();
    }

    /** نص الشاملة 4 قد يأتي بوسوم HTML بسيطة */
    static String clean4(String s) {
        if (s == null || s.isEmpty()) return "";
        if (s.indexOf('<') >= 0) {
            s = s.replaceAll("(?i)<br\\s*/?>", "\n").replaceAll("(?i)</p>", "\n").replaceAll("<[^>]+>", "");
            s = s.replace("&nbsp;", " ").replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"").replace("&amp;", "&");
        }
        return s.replace("\r\n", "\n").replace('\r', '\n').trim();
    }

    static String nz(String s) { return s == null ? "" : s; }

    // ------------------------------------------------------------------ مكتبة شاملة 3.65 أخرى
    static final class S3 implements Lib {
        final File root;
        final Map<Long, String> catNames = new LinkedHashMap<>();
        final Map<Long, Map<String, Object>> rows = new LinkedHashMap<>(); // من 0bok
        final Map<Long, File> single = new HashMap<>();
        final Map<Long, File> archive = new HashMap<>();
        final Map<Long, File> archiveOf = new HashMap<>(); // كتاب ← ملف أرشيفه

        static File findRoot(String p) {
            if (p == null || p.trim().isEmpty()) throw new RuntimeException("لم يُحدَّد مسار مكتبة الشاملة 3.65 بعد");
            File f = new File(p.trim());
            for (File c : new File[]{f, f.getParentFile()}) {
                if (c != null && (new File(c, "Books").isDirectory() || new File(new File(c, "Files"), "main.mdb").isFile())) return c;
            }
            throw new RuntimeException("لم أجد مجلد Books ولا Files\\main.mdb في: " + p + " — اختر مجلد الشاملة نفسه (الذي فيه Books وFiles)");
        }

        S3(File root) throws Exception {
            this.root = root;
            File books = new File(root, "Books");
            scan(books);
            File main = new File(new File(root, "Files"), "main.mdb");
            if (main.isFile()) {
                try (Jet j = new Jet(main)) {
                    Map<String, Integer> t = lower(j.tables());
                    if (t.containsKey("0cat")) for (Map<String, Object> r : j.rows(j.readTable(t.get("0cat"), "0cat"))) {
                        Long id = num(r.get("id"));
                        if (id != null) catNames.put(id, str(r.get("name")));
                    }
                    if (t.containsKey("0bok")) for (Map<String, Object> r : j.rows(j.readTable(t.get("0bok"), "0bok"))) {
                        Long id = num(r.get("bkid"));
                        if (id != null) rows.put(id, r);
                    }
                }
            }
            if (rows.isEmpty()) { // بلا main.mdb: أسماء الكتب من ملفاتها
                for (Map.Entry<Long, File> e : single.entrySet()) {
                    Map<String, Object> r = new HashMap<>();
                    r.put("bkid", e.getKey());
                    r.put("bk", e.getValue().getName().replaceAll("\\.[^.]+$", ""));
                    r.put("cat", 0L);
                    try (Jet j = new Jet(e.getValue())) {
                        Map<String, Integer> t = lower(j.tables());
                        if (t.containsKey("main")) {
                            List<Map<String, Object>> m = j.rows(j.readTable(t.get("main"), "Main"));
                            if (!m.isEmpty()) { r.put("bk", str(m.get(0).get("Bk"))); r.put("auth", str(m.get(0).get("Auth"))); r.put("betaka", str(m.get(0).get("Betaka"))); }
                        }
                    } catch (Exception ignored) { }
                    rows.put(e.getKey(), r);
                }
                if (!rows.isEmpty()) catNames.put(0L, "كتب المكتبة");
            }
        }

        void scan(File d) {
            File[] l = d.listFiles();
            if (l == null) return;
            for (File f : l) {
                if (f.isDirectory()) { scan(f); continue; }
                String n = f.getName().toLowerCase(Locale.ROOT);
                if (!n.endsWith(".mdb") && !n.endsWith(".bok")) continue;
                Long id = parse(n.replaceAll("\\.[^.]+$", ""));
                if (id == null) continue;
                if (f.getParentFile().getName().equalsIgnoreCase("Archive")) archive.put(id, f);
                else single.put(id, f);
            }
        }

        public File root() { return root; }
        public int count() { return rows.size(); }

        public JSONArray cats() {
            Map<Long, Integer> n = new HashMap<>();
            for (Map<String, Object> r : rows.values()) n.merge(num(r.get("cat")) == null ? 0 : num(r.get("cat")), 1, Integer::sum);
            JSONArray a = new JSONArray();
            for (Map.Entry<Long, String> c : catNames.entrySet()) a.put(new JSONObject().put("id", c.getKey()).put("name", c.getValue()).put("count", n.getOrDefault(c.getKey(), 0)));
            return a;
        }

        public JSONArray books(long cat) {
            List<JSONObject> l = new ArrayList<>();
            for (Map<String, Object> r : rows.values()) {
                long c = num(r.get("cat")) == null ? 0 : num(r.get("cat"));
                if (cat >= 0 && c != cat) continue;
                l.add(new JSONObject().put("id", num(r.get("bkid"))).put("title", str(r.get("bk"))).put("author", str(r.get("auth"))).put("death", "").put("cat", c)
                        .put("ord", num(r.get("bkord")) == null ? 0 : num(r.get("bkord"))));
            }
            l.sort((x, y) -> Long.compare(x.getLong("ord"), y.getLong("ord")));
            JSONArray a = new JSONArray();
            for (JSONObject o : l) a.put(o);
            return a;
        }

        public Ext load(long id) throws Exception {
            Map<String, Object> r = rows.get(id);
            String title = r == null ? String.valueOf(id) : str(r.get("bk"));
            File f = single.get(id);
            List<Book> got;
            if (f != null) got = Importer.fromBok(f, title, null);
            else {
                Long arch = r == null ? null : num(r.get("Archive"));
                File af = arch == null ? null : archive.get(arch);
                Map<String, Object> m = new HashMap<>();
                if (r != null) { m.put("Bk", r.get("bk")); m.put("Auth", r.get("auth")); m.put("Betaka", r.get("betaka")); m.put("AuthInf", r.get("AuthInf")); }
                got = null;
                if (af != null) got = Importer.fromBok(af, title, null, String.valueOf(id), m);
                else for (File a : archive.values()) { // رقم الأرشيف غير معروف: نبحث في الأرشيفات
                    try (Jet j = new Jet(a)) { if (!lower(j.tables()).containsKey("b" + id)) continue; }
                    got = Importer.fromBok(a, title, null, String.valueOf(id), m);
                    break;
                }
                if (got == null) throw new RuntimeException("لم أجد ملف الكتاب " + id + " في " + new File(root, "Books"));
            }
            Ext e = new Ext();
            e.book = got.get(0);
            e.book.source = "s3:" + id;
            if (r != null) e.cat = catNames.getOrDefault(num(r.get("cat")) == null ? 0 : num(r.get("cat")), "");
            return e;
        }

        static Map<String, Integer> lower(Map<String, Integer> m) {
            Map<String, Integer> o = new HashMap<>();
            for (Map.Entry<String, Integer> e : m.entrySet()) o.put(e.getKey().toLowerCase(Locale.ROOT), e.getValue());
            return o;
        }
    }

    static Long num(Object o) {
        if (o == null) return null;
        if (o instanceof Number) return ((Number) o).longValue();
        return parse(String.valueOf(o));
    }

    static String str(Object o) { return o == null ? "" : String.valueOf(o).trim(); }

    // ------------------------------------------------------------------ الفحص
    static JSONObject check(String src) {
        JSONObject o = new JSONObject().put("src", src);
        try {
            Lib l = lib(src);
            o.put("ok", true).put("root", l.root().getAbsolutePath()).put("books", l.count()).put("cats", l.cats().length());
            JSONArray bs = l.books(-1);
            if (bs.length() > 0) {
                long id = bs.getJSONObject(0).getLong("id");
                if (src.equals("s4")) { // أصغر كتاب له ملف
                    for (int i = 0; i < bs.length(); i++) if (s4().bookDb(bs.getJSONObject(i).getLong("id")).isFile()) { id = bs.getJSONObject(i).getLong("id"); break; }
                }
                long t0 = System.currentTimeMillis();
                Ext e = l.load(id);
                int withText = 0;
                for (Book.Page p : e.book.pages) if (!p.body.trim().isEmpty()) withText++;
                String first = "";
                for (Book.Page p : e.book.pages) if (!p.body.trim().isEmpty()) { first = DeskApi.cut(p.body, 400); break; }
                o.put("sample", new JSONObject().put("id", id).put("title", e.book.title).put("pages", e.book.pages.size()).put("withText", withText)
                        .put("toc", e.book.toc.size()).put("ms", System.currentTimeMillis() - t0).put("first", first));
            }
            if (src.equals("s4")) { // أسماء الحقول وأنواعها في الفهرسين، ومثال وثيقة: لإصلاح أي اختلاف
                for (String ix : new String[]{"page", "title", "book"}) {
                    try {
                        DirectoryReader r = s4().reader(ix);
                        JSONObject x = new JSONObject().put("docs", r.numDocs());
                        JSONArray fs = new JSONArray();
                        for (FieldInfo fi : FieldInfos.getMergedFieldInfos(r)) fs.put(fi.getName() + ":" + fi.getDocValuesType() + (fi.getIndexOptions() != org.apache.lucene.index.IndexOptions.NONE ? ":idx" : ""));
                        x.put("fields", fs);
                        if (r.maxDoc() > 0) {
                            Document d = r.storedFields().document(0);
                            JSONObject sd = new JSONObject();
                            for (IndexableField f : d.getFields()) { String v = f.stringValue() != null ? f.stringValue() : String.valueOf(f.numericValue()); sd.put(f.name(), DeskApi.cut(v, 80)); }
                            x.put("stored", sd);
                        }
                        o.put("ix_" + ix, x);
                    } catch (Exception ex) { o.put("ix_" + ix, "خطأ: " + ex.getMessage()); }
                }
            }
        } catch (Exception e) {
            o.put("ok", false).put("err", e.getMessage() == null ? e.toString() : e.getMessage());
        }
        return o;
    }

    // ------------------------------------------------------------------ الاستيراد من المكتبات الخارجية إلى مكتبة البرنامج
    static long importExt(JSONObject b) {
        String src = b.getString("src");
        JSONArray ids = b.getJSONArray("ids");
        long cat = b.optLong("cat", -1);
        DeskApi.Job j = new DeskApi.Job("import", (src.equals("s4") ? "من الشاملة 4" : "من الشاملة 3.65") + " • " + ids.length() + " كتاب");
        j.status = "في الانتظار…";
        DeskApi.importPool.submit(() -> {
            for (int i = 0; i < ids.length() && !j.cancel; i++) {
                long id = ids.getLong(i);
                JSONObject it = new JSONObject().put("file", src + ":" + id);
                try {
                    String head = (ids.length() > 1 ? (i + 1) + " من " + ids.length() + " • " : "");
                    j.status = head + "قراءة الكتاب…";
                    Lib l = lib(src);
                    Ext e = l.load(id);
                    long c = cat == -2 ? Desk.db.pendingCat() : cat;
                    if (c < 0) {
                        String cn = e.cat == null || e.cat.isEmpty() ? (src.equals("s4") ? "الشاملة 4" : "الشاملة 3.65") : e.cat;
                        c = Desk.db.catByName(cn);
                        if (c < 0) c = Desk.db.addCat(cn);
                    }
                    long nid = Desk.db.insertBook(e.book, c, s -> j.status = head + e.book.title + " — " + s);
                    it.put("title", e.book.title).put("books", new JSONArray().put(new JSONObject().put("id", nid).put("title", e.book.title).put("pages", e.book.pages.size()).put("toc", e.book.toc.size())));
                } catch (Exception ex) {
                    it.put("error", ex.getMessage() == null ? ex.toString() : ex.getMessage());
                }
                j.item(it);
            }
            j.status = j.cancel ? "أُوقف" : "انتهى";
            j.done();
        });
        return j.id;
    }

    // ------------------------------------------------------------------ التصدير بالخيارات
    static File outDir() {
        String p = Desk.prefs.getString("sh_out", "");
        if (!Desk.SH && p.isEmpty()) return DeskMore.outDir(null); // «مكتبتي الشاملة»: مجلد التصدير المعتاد فيها
        File d = p.isEmpty() ? new File(new File(System.getProperty("user.home"), "Documents"), "الشاملة المتجددة - الصادر") : new File(p);
        //noinspection ResultOfMethodCallIgnored
        d.mkdirs();
        return d;
    }

    static Book loadAny(String src, long id) throws Exception {
        if (src == null || src.isEmpty() || src.equals("own")) return DeskApi.loadBook(id);
        return ext(src, id).book;
    }

    static final java.util.concurrent.ExecutorService POOL = java.util.concurrent.Executors.newFixedThreadPool(2, r -> { Thread t = new Thread(r, "sh-export"); t.setDaemon(true); return t; });

    /** {src, id | ids, fmt: bok|epub|docx|doc|html|txt, tash, foot, toc} */
    static JSONObject export(JSONObject o, DeskApi.Job j) throws Exception {
        String src = o.optString("src", "own");
        String fmt = o.optString("fmt", "bok");
        boolean tash = o.optBoolean("tash", true), foot = o.optBoolean("foot", true), toc = o.optBoolean("toc", true);
        JSONArray ids = o.optJSONArray("ids");
        if (ids == null) ids = new JSONArray().put(o.getLong("id"));
        JSONArray files = new JSONArray();
        File dir = outDir();
        for (int k = 0; k < ids.length(); k++) {
            String head = ids.length() > 1 ? (k + 1) + " من " + ids.length() + " • " : "";
            if (j != null) { if (j.cancel) break; j.status = head + "قراءة الكتاب…"; }
            Book b0 = loadAny(src, ids.getLong(k));
            if (j != null) j.status = head + b0.title + " — كتابة " + b0.pages.size() + " صفحة…";
            Book b = new Book();
            b.title = b0.title; b.author = b0.author == null ? "" : b0.author; b.info = b0.info == null ? "" : b0.info;
            for (Book.Page p : b0.pages) {
                String body = tash ? p.body : Arabic.stripDiacritics(p.body);
                String ft = foot ? (tash ? p.foot : Arabic.stripDiacritics(p.foot)) : "";
                b.addPage(p.part, p.page, body, ft);
            }
            if (toc) for (Book.Toc t : b0.toc) b.toc.add(new Book.Toc(t.page, t.level, tash ? t.title : Arabic.stripDiacritics(t.title)));
            String ext = fmt.equals("doc") ? "doc" : fmt;
            File out = DeskMore.unique(new File(dir, DeskApi.safeName(b.title) + "." + ext));
            EpubWriter.PageSource ps = new EpubWriter.PageSource() {
                public int count() { return b.pages.size(); }
                public Book.Page page(int i) { return b.pages.get(i); }
            };
            try (OutputStream os = new FileOutputStream(out)) {
                switch (fmt) {
                    case "bok": {
                        BokWriter.Data d = new BokWriter.Data();
                        d.title = b.title; d.author = b.author;
                        d.betaka = cardText(b).replace("\r", "").replace("\n", "\r\n");
                        for (int i = 0; i < b.pages.size(); i++) {
                            Book.Page p = b.pages.get(i);
                            d.pages.add(new BokWriter.Page(DeskMore.nass(p, foot ? "keep" : "none"), p.part.isEmpty() ? "1" : p.part, DeskMore.pageNum(p.page, i)));
                        }
                        for (Book.Toc t : b.toc) d.toc.add(new BokWriter.Toc(t.page + 1, t.title, Math.max(1, Math.min(9, t.level))));
                        os.write(DeskMore.buildBok(d, DeskMore.nextBkId()));
                        break;
                    }
                    case "epub": {
                        EpubWriter.Options eo = new EpubWriter.Options();
                        eo.footnotes = foot; eo.pageNumbers = true; eo.card = cardText(b);
                        EpubWriter.write(b.title, b.author, b.toc, ps, eo, os);
                        break;
                    }
                    case "docx": {
                        DocxWriter.Options dox = new DocxWriter.Options();
                        dox.footnotes = foot; dox.toc = toc; dox.pageNumbers = true;
                        DocxWriter.write(b.title, b.author, b.info, b.toc, ps, dox, os);
                        break;
                    }
                    case "txt": os.write(text(b, foot).getBytes(StandardCharsets.UTF_8)); break;
                    default: os.write(html(b, foot, fmt.equals("doc")).getBytes(StandardCharsets.UTF_8));
                }
            }
            files.put(new JSONObject().put("path", out.getAbsolutePath()).put("name", out.getName()).put("pages", b.pages.size()).put("size", out.length()));
        }
        return DeskApi.ok().put("files", files).put("dir", dir.getAbsolutePath());
    }

    /** بطاقة الكتاب كاملة (لا يتكرر فيها اسم الكتاب والمؤلف إن كانت البطاقة الأصلية تذكرهما) */
    static String cardText(Book b) {
        String info = b.info == null ? "" : b.info.trim();
        StringBuilder c = new StringBuilder();
        if (!info.contains("الكتاب:") && !info.startsWith(b.title)) c.append("الكتاب: ").append(b.title).append("\n");
        if (b.author != null && !b.author.isEmpty() && !info.contains(b.author)) c.append("المؤلف: ").append(b.author).append("\n");
        c.append(info);
        return c.toString().trim();
    }

    static Map<Integer, List<Book.Toc>> tocAt(List<Book.Toc> toc) {
        Map<Integer, List<Book.Toc>> m = new HashMap<>();
        for (Book.Toc t : toc) m.computeIfAbsent(t.page, k -> new ArrayList<>()).add(t);
        return m;
    }

    static String text(Book b, boolean foot) {
        StringBuilder sb = new StringBuilder(b.title).append("\n").append(b.author).append("\n\n");
        Map<Integer, List<Book.Toc>> at = tocAt(b.toc);
        for (int i = 0; i < b.pages.size(); i++) {
            Book.Page p = b.pages.get(i);
            for (Book.Toc t : at.getOrDefault(i, Collections.emptyList())) sb.append("\n").append(t.title).append("\n");
            sb.append(p.body.trim()).append("\n");
            if (foot && !p.foot.trim().isEmpty()) sb.append("__________\n").append(p.foot.trim()).append("\n");
            sb.append("[").append(p.part.isEmpty() ? "" : "ج" + p.part + " ").append("ص").append(p.page.isEmpty() ? String.valueOf(i + 1) : p.page).append("]\n\n");
        }
        return sb.toString();
    }

    static String html(Book b, boolean foot, boolean word) {
        StringBuilder sb = new StringBuilder();
        sb.append(word ? "<html xmlns:o='urn:schemas-microsoft-com:office:office' xmlns:w='urn:schemas-microsoft-com:office:word'>" : "<!DOCTYPE html><html lang='ar' dir='rtl'>")
                .append("<head><meta charset='utf-8'><title>").append(DeskApi.esc(b.title)).append("</title><style>")
                .append("body{direction:rtl;font-family:'Traditional Arabic','Amiri';font-size:18pt;line-height:1.7;max-width:46em;margin:auto;padding:1em}")
                .append("h1{text-align:center}h2,h3,h4{color:#7a1f00}.foot{font-size:14pt;color:#333;border-top:1px solid #999;margin-top:.5em;padding-top:.3em}")
                .append(".pg{text-align:center;color:#888;font-size:12pt;margin:1em 0}p{margin:.3em 0;text-align:justify}</style></head><body dir='rtl'><h1>")
                .append(DeskApi.esc(b.title)).append("</h1><p style='text-align:center'>").append(DeskApi.esc(b.author)).append("</p>");
        Map<Integer, List<Book.Toc>> at = tocAt(b.toc);
        for (int i = 0; i < b.pages.size(); i++) {
            Book.Page p = b.pages.get(i);
            for (Book.Toc t : at.getOrDefault(i, Collections.emptyList())) { int lv = Math.min(4, Math.max(2, t.level + 1)); sb.append("<h").append(lv).append(">").append(DeskApi.esc(t.title)).append("</h").append(lv).append(">"); }
            for (String para : p.body.split("\n")) if (!para.trim().isEmpty()) sb.append("<p>").append(DeskApi.esc(para.trim())).append("</p>");
            if (foot && !p.foot.trim().isEmpty()) { sb.append("<div class='foot'>"); for (String para : p.foot.split("\n")) if (!para.trim().isEmpty()) sb.append("<p>").append(DeskApi.esc(para.trim())).append("</p>"); sb.append("</div>"); }
            sb.append("<div class='pg'>[").append(p.part.isEmpty() ? "" : "ج" + DeskApi.esc(p.part) + " ").append("ص").append(DeskApi.esc(p.page.isEmpty() ? String.valueOf(i + 1) : p.page)).append("]</div>");
        }
        return sb.append("</body></html>").toString();
    }

    @SuppressWarnings("unused")
    static byte[] bytes(ByteArrayOutputStream b) { return b.toByteArray(); }
}
