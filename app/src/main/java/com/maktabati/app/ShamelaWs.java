package com.maktabati.app;

import com.maktabati.core.Arabic;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * فهرس الكتب كما في موقع المكتبة الشاملة الرسمي (shamela.ws): صفحات الأقسام العامة تسرد كل كتاب
 * برقمه ومؤلفه. نقرؤها مرة في الأسبوع ونحفظها، لنكمل بها ما ينقص فهرس تراث (مثل «سبيل الرشاد» للهلالي 30197).
 * لا نص كتب هنا، فقط العناوين والمؤلفون والأقسام؛ والنص يُنزَّل من تراث برقم الكتاب نفسه.
 */
public final class ShamelaWs {
    private ShamelaWs() { }

    public static final class Book {
        public int id, authorId, cat;
        public String name, author, catName, key, akey;
    }

    public static volatile File dir;
    private static volatile List<Book> books;
    private static volatile boolean building;
    private static final Pattern BOOK = Pattern.compile("href=\"(?:https?://shamela\\.ws)?/book/(\\d+)/?\"[^>]*>(.*?)</a>", Pattern.DOTALL);
    private static final Pattern AUTH = Pattern.compile("href=\"(?:https?://shamela\\.ws)?/author/(\\d+)\"[^>]*>(.*?)</a>", Pattern.DOTALL);
    private static final Pattern TITLE = Pattern.compile("<title>\\s*(.*?)\\s*(?:-|–|\\|)\\s*المكتبة الشاملة", Pattern.DOTALL);

    /** الفهرس إن كان جاهزًا، وإلا يبدأ بناءه في الخلفية ويعيد null */
    public static List<Book> ready() {
        if (books != null) return books;
        File f = file();
        if (f != null && f.exists() && f.length() > 1000) {
            try (java.io.FileInputStream in = new java.io.FileInputStream(f)) { books = parse(new String(readAll(in), StandardCharsets.UTF_8)); } catch (Exception ignored) { }
            if (System.currentTimeMillis() - f.lastModified() > 7L * 86400000L) startBuild();
            if (books != null) return books;
        }
        startBuild();
        return null;
    }

    /** ينتظر الفهرس مدة محدودة (أول مرة فقط يُبنى) */
    public static List<Book> await(long ms) {
        List<Book> b = ready();
        long end = System.currentTimeMillis() + ms;
        while (b == null && System.currentTimeMillis() < end) {
            try { Thread.sleep(300); } catch (InterruptedException e) { break; }
            b = books;
        }
        return b;
    }

    public static synchronized void startBuild() {
        if (building) return;
        building = true;
        Thread t = new Thread(() -> {
            try { build(); } catch (Exception ignored) { } finally { building = false; }
        }, "shamela-ws-index");
        t.setDaemon(true);
        t.start();
    }

    private static File file() {
        File d = dir;
        if (d == null) d = new File(System.getProperty("java.io.tmpdir"));
        return new File(d, "shamela-ws-catalogue.json");
    }

    private static void build() throws Exception {
        JSONArray all = new JSONArray();
        int misses = 0, okCats = 0;
        for (int cat = 1; cat <= 60 && misses < 6; cat++) {
            String html;
            try { html = get("https://shamela.ws/category/" + cat); } catch (Exception e) { misses++; continue; }
            Matcher tm = TITLE.matcher(html);
            String cname = tm.find() ? strip(tm.group(1)) : "";
            Matcher m = BOOK.matcher(html);
            List<int[]> pos = new ArrayList<>();
            List<String[]> got = new ArrayList<>();
            while (m.find()) { pos.add(new int[]{m.start(), m.end()}); got.add(new String[]{m.group(1), m.group(2)}); }
            int n = 0;
            for (int i = 0; i < got.size(); i++) {
                JSONObject b = new JSONObject().put("id", Integer.parseInt(got.get(i)[0])).put("name", strip(got.get(i)[1])).put("cat", cat).put("catName", cname);
                int from = pos.get(i)[1], to = Math.min(i + 1 < pos.size() ? pos.get(i + 1)[0] : html.length(), from + 800);
                Matcher a = AUTH.matcher(html.substring(from, Math.max(from, to)));
                if (a.find()) b.put("authorId", Integer.parseInt(a.group(1))).put("author", strip(a.group(2)));
                if (b.getString("name").isEmpty()) continue;
                all.put(b); n++;
            }
            if (n == 0) misses++; else { misses = 0; okCats++; }
            try { Thread.sleep(250); } catch (InterruptedException ignored) { } // بلطف مع الموقع
        }
        if (okCats < 3 || all.length() < 500) { System.err.println("shamela.ws catalogue: incomplete (" + all.length() + " books, " + okCats + " categories)"); return; } // فشل جزئي: نحتفظ بالقديم
        String s = new JSONObject().put("at", System.currentTimeMillis()).put("books", all).toString();
        File f = file(), tmp = new File(f.getPath() + ".part");
        try (FileOutputStream o = new FileOutputStream(tmp)) { o.write(s.getBytes(StandardCharsets.UTF_8)); }
        f.delete();
        tmp.renameTo(f);
        books = parse(s);
        System.err.println("shamela.ws catalogue: " + books.size() + " books in " + okCats + " categories");
    }

    private static List<Book> parse(String s) throws Exception {
        JSONArray a = new JSONObject(s).getJSONArray("books");
        List<Book> out = new ArrayList<>(a.length());
        java.util.Set<Integer> seen = new java.util.HashSet<>();
        for (int i = 0; i < a.length(); i++) {
            JSONObject o = a.getJSONObject(i);
            Book b = new Book();
            b.id = o.getInt("id");
            if (!seen.add(b.id)) continue;
            b.name = o.optString("name"); b.author = o.optString("author"); b.authorId = o.optInt("authorId");
            b.cat = o.optInt("cat"); b.catName = o.optString("catName");
            b.key = Arabic.indexForm(b.name); b.akey = Arabic.indexForm(b.author);
            out.add(b);
        }
        return out;
    }

    /** بحث في الفهرس: بالعنوان، أو بالمؤلف (اسمه أو رقمه) */
    public static List<Book> find(String q, boolean byAuthor, int authorId, int limit) {
        List<Book> all = ready();
        List<Book> out = new ArrayList<>();
        if (all == null) return out;
        String k = Arabic.indexForm(q == null ? "" : q);
        for (Book b : all) {
            boolean ok;
            if (authorId > 0) ok = b.authorId == authorId || (!k.isEmpty() && allIn(b.akey, k));
            else if (k.isEmpty()) ok = false;
            else ok = allIn(byAuthor ? b.akey : b.key, k);
            if (ok) { out.add(b); if (out.size() >= limit) break; }
        }
        return out;
    }

    private static boolean allIn(String hay, String k) {
        for (String w : k.split(" ")) if (!w.isEmpty() && !hay.contains(w)) return false;
        return true;
    }

    private static String strip(String s) {
        s = s.replaceAll("<[^>]+>", " ").replace("&quot;", "\"").replace("&#039;", "'").replace("&amp;", "&").replace("&nbsp;", " ");
        return s.replaceAll("\\s+", " ").trim();
    }

    private static String get(String u) throws Exception {
        HttpURLConnection h = (HttpURLConnection) new URL(u).openConnection();
        h.setConnectTimeout(20000);
        h.setReadTimeout(60000);
        h.setRequestProperty("User-Agent", "Maktabati/" + Researcher.VERSION + " (+catalogue refresh, weekly)");
        int code = h.getResponseCode();
        if (code != 200) throw new Exception("HTTP " + code);
        try (InputStream is = h.getInputStream()) { return new String(readAll(is), StandardCharsets.UTF_8); }
    }

    private static byte[] readAll(InputStream is) throws java.io.IOException {
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        byte[] buf = new byte[16384];
        int n;
        while ((n = is.read(buf)) > 0) b.write(buf, 0, n);
        return b.toByteArray();
    }
}
