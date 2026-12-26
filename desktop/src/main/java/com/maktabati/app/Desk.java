package com.maktabati.app;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.InetSocketAddress;
import java.net.URL;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executors;

/**
 * «مكتبتي الشاملة» لويندوز.
 * البرنامج خادم صغير على الحاسوب نفسه (127.0.0.1) يحمل المكتبة والبحث والاستيراد والتحقيق،
 * وواجهته صفحة HTML تُفتح في نافذة تطبيق مستقلة من Edge (بلا شريط عنوان)، فتُعرض العربية بأحسن محرك.
 */
public final class Desk {
    private Desk() { }

    static final String VERSION = "2026.12.26.1";
    static int PORT = 47813;
    /** «الشاملة المتجددة»: برنامج ثانٍ مستقل (منفذ ومجلد بيانات ونافذة خاصة به) بواجهة الشاملة 3.65 على النواة نفسها */
    static boolean SH;

    static File dataDir;
    static DeskDb db;
    static Prefs prefs;
    static int port;
    static volatile long lastPing = System.currentTimeMillis();
    static boolean serverOnly;
    static Process window;

    public static void main(String[] args) throws Exception {
        System.setProperty("file.encoding", "UTF-8");
        for (String a : args) { if (a.equals("--server")) serverOnly = true; if (a.equals("--sh")) SH = true; }
        if (SH) PORT = 47823;
        for (int i = 0; i < args.length - 1; i++) if (args[i].equals("--port")) PORT = Integer.parseInt(args[i + 1]);
        String dd = null;
        for (int i = 0; i < args.length - 1; i++) if (args[i].equals("--data")) dd = args[i + 1];
        dataDir = dd != null ? new File(dd) : defaultDataDir();
        //noinspection ResultOfMethodCallIgnored
        dataDir.mkdirs();
        // نسخة تعمل من قبل؟ نفتح لها نافذة جديدة فقط
        if (!serverOnly && ping(PORT)) { openWindow("http://127.0.0.1:" + PORT + "/"); return; }
        prefs = new Prefs(new File(dataDir, "settings.json"));
        db = new DeskDb(new File(dataDir, "library.db"));
        Researcher.init(prefs, dataDir, new Researcher.Lib() {
            public java.util.List<long[]> search(String fts, int limit) { return db.search(fts, null, limit); }
            public String[] pageById(long id) { Object[] p = db.pageById(id); return p == null ? null : new String[]{(String) p[2], (String) p[3], (String) p[4], (String) p[5]}; }
            public String[] book(long id) { DeskDb.BookRow b = db.book(id); return b == null ? null : new String[]{b.title == null ? "" : b.title, b.author == null ? "" : b.author}; }
            public String[] page(long book, int pno) { com.maktabati.core.Book.Page p = db.page(book, pno); return p == null ? null : new String[]{p.body, p.foot, p.part, p.page}; }
        });
        HttpServer srv;
        try { srv = HttpServer.create(new InetSocketAddress("127.0.0.1", PORT), 64); } // منفذ خاص بكل برنامج
        catch (Exception e) { srv = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 64); }
        port = srv.getAddress().getPort();
        srv.setExecutor(Executors.newFixedThreadPool(24));
        srv.createContext("/", Desk::handle);
        srv.start();
        System.out.println((SH ? "SHAMELA " : "") + "MAKTABATI READY http://127.0.0.1:" + port + "/  data=" + dataDir);
        DeskApi.init();
        if (!serverOnly) {
            openWindow("http://127.0.0.1:" + port + "/");
            Thread wd = new Thread(() -> { // يغلق البرنامج حين تُغلق نوافذه كلها
                while (true) {
                    try { Thread.sleep(5000); } catch (InterruptedException e) { return; }
                    boolean alive = window != null && window.isAlive();
                    if (!alive && System.currentTimeMillis() - lastPing > 45000 && !DeskApi.busy()) System.exit(0);
                }
            });
            wd.setDaemon(true);
            wd.start();
        }
    }

    static File defaultDataDir() {
        try { // نسخة محمولة: مجلد data بجانب البرنامج
            File jar = new File(Desk.class.getProtectionDomain().getCodeSource().getLocation().toURI());
            File app = jar.getParentFile();
            for (int i = 0; i < 3 && app != null; i++, app = app.getParentFile()) {
                File p = new File(app, "data");
                if (new File(app, "portable.txt").exists()) return p;
            }
        } catch (Exception ignored) { }
        String ad = System.getenv("APPDATA");
        return new File(ad != null ? ad : System.getProperty("user.home"), SH ? "ShamelaMutajaddida" : "MaktabatiShamela");
    }

    static boolean ping(int p) {
        try {
            HttpURLConnection c = (HttpURLConnection) new URL("http://127.0.0.1:" + p + "/api/ping").openConnection();
            c.setConnectTimeout(700);
            c.setReadTimeout(1500);
            return c.getResponseCode() == 200 && new String(Mcp.readAll(c.getInputStream()), StandardCharsets.UTF_8).contains("maktabati");
        } catch (Exception e) { return false; }
    }

    /** نافذة تطبيق مستقلة من Edge (أو Chrome)، وإلا المتصفح الافتراضي */
    static void openWindow(String url) {
        List<String> cands = new ArrayList<>();
        for (String env : new String[]{"ProgramFiles(x86)", "ProgramFiles", "LOCALAPPDATA"}) {
            String b = System.getenv(env);
            if (b == null) continue;
            cands.add(b + "\\Microsoft\\Edge\\Application\\msedge.exe");
            cands.add(b + "\\Google\\Chrome\\Application\\chrome.exe");
        }
        for (String c : cands) {
            if (!new File(c).exists()) continue;
            try {
                File prof = new File(dataDir == null ? new File(System.getProperty("java.io.tmpdir")) : dataDir, "window");
                ProcessBuilder pb = new ProcessBuilder(c, "--app=" + url, "--user-data-dir=" + prof.getAbsolutePath(),
                        "--no-first-run", "--no-default-browser-check", "--disable-features=Translate,msEdgeSidebarV2,msHubApps",
                        "--window-size=1440,920", "--lang=ar", "--disable-sync");
                pb.redirectErrorStream(true);
                pb.redirectOutput(ProcessBuilder.Redirect.DISCARD);
                window = pb.start();
                return;
            } catch (Exception ignored) { }
        }
        try { java.awt.Desktop.getDesktop().browse(new java.net.URI(url)); } catch (Exception ignored) { }
    }

    // ------------------------------------------------------------------ HTTP
    static void handle(HttpExchange ex) {
        try {
            String path = ex.getRequestURI().getRawPath();
            if (path.startsWith("/api/")) { DeskApi.handle(ex, path.substring(5)); return; }
            if (path.equals("/")) path = SH ? "/shamela.html" : "/index.html";
            path = URLDecoder.decode(path, "UTF-8");
            if (path.contains("..")) { send(ex, 403, "text/plain", "no".getBytes()); return; }
            if (path.startsWith("/userfonts/")) { sendFile(ex, new File(new File(dataDir, "fonts"), path.substring(11))); return; }
            if (path.startsWith("/pdf/")) { sendFile(ex, new File(new File(dataDir, "pdf"), path.substring(5))); return; }
            if (path.startsWith("/covers/")) { sendFile(ex, new File(new File(dataDir, "covers"), path.substring(8))); return; }
            InputStream in = SH ? Desk.class.getResourceAsStream("/sh" + path) : null;
            if (in == null) in = Desk.class.getResourceAsStream("/web" + path);
            if (in == null) { send(ex, 404, "text/plain", "not found".getBytes()); return; }
            byte[] b = Mcp.readAll(in);
            ex.getResponseHeaders().add("Cache-Control", path.startsWith("/fonts/") ? "max-age=604800" : "no-cache");
            send(ex, 200, mime(path), b);
        } catch (Exception e) {
            try { send(ex, 500, "text/plain; charset=utf-8", String.valueOf(e).getBytes(StandardCharsets.UTF_8)); } catch (Exception ignored) { }
        }
    }

    static String mime(String p) {
        String l = p.toLowerCase();
        if (l.endsWith(".html")) return "text/html; charset=utf-8";
        if (l.endsWith(".js")) return "application/javascript; charset=utf-8";
        if (l.endsWith(".css")) return "text/css; charset=utf-8";
        if (l.endsWith(".png")) return "image/png";
        if (l.endsWith(".jpg") || l.endsWith(".jpeg")) return "image/jpeg";
        if (l.endsWith(".svg")) return "image/svg+xml";
        if (l.endsWith(".ttf")) return "font/ttf";
        if (l.endsWith(".otf")) return "font/otf";
        if (l.endsWith(".pdf")) return "application/pdf";
        if (l.endsWith(".ico")) return "image/x-icon";
        if (l.endsWith(".json")) return "application/json; charset=utf-8";
        return "application/octet-stream";
    }

    static void sendFile(HttpExchange ex, File f) throws Exception {
        if (!f.isFile()) { send(ex, 404, "text/plain", "not found".getBytes()); return; }
        ex.getResponseHeaders().add("Content-Type", mime(f.getName()));
        ex.sendResponseHeaders(200, f.length());
        try (OutputStream os = ex.getResponseBody()) { Files.copy(f.toPath(), os); }
    }

    static void send(HttpExchange ex, int code, String type, byte[] body) throws Exception {
        ex.getResponseHeaders().add("Content-Type", type);
        ex.sendResponseHeaders(code, body.length == 0 ? -1 : body.length);
        try (OutputStream os = ex.getResponseBody()) { if (body.length > 0) os.write(body); }
    }

    static void json(HttpExchange ex, Object o) throws Exception {
        send(ex, 200, "application/json; charset=utf-8", String.valueOf(o).getBytes(StandardCharsets.UTF_8));
    }

    static Map<String, String> query(HttpExchange ex) {
        Map<String, String> m = new HashMap<>();
        String q = ex.getRequestURI().getRawQuery();
        if (q == null) return m;
        for (String kv : q.split("&")) {
            int i = kv.indexOf('=');
            try {
                if (i < 0) m.put(URLDecoder.decode(kv, "UTF-8"), "");
                else m.put(URLDecoder.decode(kv.substring(0, i), "UTF-8"), URLDecoder.decode(kv.substring(i + 1), "UTF-8"));
            } catch (Exception ignored) { }
        }
        return m;
    }

    static JSONObject body(HttpExchange ex) throws Exception {
        String s = new String(Mcp.readAll(ex.getRequestBody()), StandardCharsets.UTF_8).trim();
        return s.isEmpty() ? new JSONObject() : new JSONObject(s);
    }

    static JSONArray arr(List<?> l) { JSONArray a = new JSONArray(); for (Object o : l) a.put(o); return a; }
}
