package com.maktabati.app;

import com.sun.net.httpserver.HttpExchange;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;

/**
 * ربط «Claude للحاسوب» (Claude Desktop) بمكتبتي عبر MCP:
 * يظلّل المستخدم نصًّا في مكتبتي ويضغط «أرسل إلى Claude»، ثم يكتب في Claude «حقّق»،
 * فيأخذ Claude النص والمهمة وأوامرها من هنا، ويبحث بخوادمه المربوطة به، ثم يحفظ الجواب هنا في فهرس البحوث.
 * الخادم نفسه على /api/mcp-server، وClaude يصل إليه عبر MaktabatiMcp.exe (McpStdio).
 */
final class DeskMcp {
    private DeskMcp() { }

    static final String NAME = "maktabati";
    static volatile long lastSaved;
    static volatile String lastSavedId = "";

    static final String INSTRUCTIONS = "«مكتبتي» مكتبة المستخدم الخاصة على حاسوبه، وفيها قسم «الباحث المحقِّق».\n"
            + "إذا قال المستخدم «حقّق» أو «حقق» أو «تحقيق» أو «نفّذ» بلا نص:\n"
            + "١. استدعِ maktabati_pending لتأخذ النص الذي ظلّله وأرسله من مكتبتي، والمهمة التي اختارها، وأوامره الخاصة بها.\n"
            + "٢. نفّذ المهمة متبعًا أوامره، بأدوات المكتبات المربوطة بك (الشاملة، تراث، قاف، الجامع، وغيرها)، وبكتبه هو (maktabati_search ثم maktabati_read).\n"
            + "٣. احفظ الجواب كاملًا كما ستعرضه بأداة maktabati_save، فيظهر عنده في مكتبتي.\n"
            + "٤. ثم اعرض الجواب عليه هنا.\n"
            + "وإن أعطاك نصًّا مع «حقّق» أو سمّى مهمة، فاستدعِ maktabati_instructions بالمهمة المناسبة لتأخذ أوامرها، ثم افعل مثل ذلك واحفظ الجواب.\n"
            + "اكتب بالعربية دائمًا.";

    // ------------------------------------------------------------------ النص المرسل
    private static File pendingFile() { return new File(Researcher.dir, "pending.json"); }

    static synchronized JSONObject pending() {
        try {
            File f = pendingFile();
            if (!f.exists()) return null;
            return new JSONObject(new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8));
        } catch (Exception e) { return null; }
    }

    static synchronized void setPending(JSONObject p) throws Exception {
        try (FileOutputStream o = new FileOutputStream(pendingFile())) { o.write(p.toString().getBytes(StandardCharsets.UTF_8)); }
    }

    // ------------------------------------------------------------------ الطلبات من الواجهة
    static boolean handle(HttpExchange ex, String p) throws Exception {
        switch (p) {
            case "mcp-server": rpc(ex); return true;
            case "rs/pending/set": {
                JSONObject b = Desk.body(ex);
                JSONObject cfg = Researcher.config();
                JSONObject t = Researcher.task(cfg, b.optString("task", "general"));
                JSONObject pd = new JSONObject().put("id", Long.toString(System.currentTimeMillis(), 36)).put("at", System.currentTimeMillis())
                        .put("text", b.optString("question")).put("task", t.optString("id")).put("taskName", t.optString("name"))
                        .put("src", b.optString("src")).put("req", b).put("status", "pending");
                setPending(pd);
                Desk.json(ex, Researcher.ok().put("id", pd.getString("id")));
                return true;
            }
            case "rs/pending/state": {
                JSONObject pd = pending();
                Desk.json(ex, Researcher.ok().put("pending", pd == null ? JSONObject.NULL : pd.optString("status"))
                        .put("savedId", lastSavedId).put("savedAt", lastSaved));
                return true;
            }
            case "rs/bridge/status": Desk.json(ex, status()); return true;
            case "rs/bridge/install": Desk.json(ex, install(Desk.body(ex))); return true;
            default: return false;
        }
    }

    // ------------------------------------------------------------------ خادم MCP
    private static void rpc(HttpExchange ex) throws Exception {
        JSONObject req = Desk.body(ex);
        if (!req.has("id") || req.isNull("id")) { Desk.send(ex, 202, "application/json", new byte[0]); return; } // إشعار
        Object id = req.get("id");
        JSONObject res = new JSONObject().put("jsonrpc", "2.0").put("id", id);
        try {
            res.put("result", call(req.optString("method"), req.optJSONObject("params") == null ? new JSONObject() : req.getJSONObject("params")));
        } catch (Exception e) {
            res.put("error", new JSONObject().put("code", -32603).put("message", String.valueOf(e.getMessage())));
        }
        Desk.json(ex, res);
    }

    static JSONObject call(String m, JSONObject p) throws Exception {
        switch (m) {
            case "initialize":
                return new JSONObject().put("protocolVersion", p.optString("protocolVersion", "2025-03-26"))
                        .put("capabilities", new JSONObject().put("tools", new JSONObject()))
                        .put("serverInfo", new JSONObject().put("name", NAME).put("version", Desk.VERSION))
                        .put("instructions", INSTRUCTIONS);
            case "ping": return new JSONObject();
            case "tools/list": return new JSONObject().put("tools", tools());
            case "tools/call": {
                String text;
                boolean err = false;
                try { text = tool(p.optString("name"), p.optJSONObject("arguments") == null ? new JSONObject() : p.getJSONObject("arguments")); }
                catch (Exception e) { text = "خطأ: " + e.getMessage(); err = true; }
                return new JSONObject().put("content", new JSONArray().put(new JSONObject().put("type", "text").put("text", text))).put("isError", err);
            }
            case "resources/list": return new JSONObject().put("resources", new JSONArray());
            case "prompts/list": return new JSONObject().put("prompts", new JSONArray());
            default: throw new Exception("طلب غير معروف: " + m);
        }
    }

    private static JSONObject schema(String[][] props, String... required) throws Exception {
        JSONObject pr = new JSONObject();
        for (String[] x : props) pr.put(x[0], new JSONObject().put("type", x[1]).put("description", x[2]));
        JSONObject s = new JSONObject().put("type", "object").put("properties", pr);
        if (required.length > 0) { JSONArray r = new JSONArray(); for (String q : required) r.put(q); s.put("required", r); }
        return s;
    }

    static JSONArray tools() throws Exception {
        JSONArray a = new JSONArray();
        JSONArray ts = Researcher.config().getJSONArray("tasks");
        StringBuilder names = new StringBuilder();
        for (int i = 0; i < ts.length(); i++) names.append(i > 0 ? "، " : "").append(ts.getJSONObject(i).optString("id")).append(" (").append(ts.getJSONObject(i).optString("name")).append(")");
        a.put(new JSONObject().put("name", "maktabati_pending")
                .put("description", "النص الذي ظلّله المستخدم في «مكتبتي» وأرسله للتحقيق، مع المهمة التي اختارها وأوامره الكاملة لها (المنهج، والتقييد، والطول، وطريقة النقل). استدعِها أولًا حين يقول «حقّق» بلا نص، ثم اتبع الأوامر، ثم احفظ الجواب بـ maktabati_save.")
                .put("inputSchema", schema(new String[0][])));
        a.put(new JSONObject().put("name", "maktabati_instructions")
                .put("description", "أوامر المستخدم الخاصة بمهمة تحقيق (كما أعدّها في «مكتبتي»)، حين يعطيك النص بنفسه. المهام: " + names + ".")
                .put("inputSchema", schema(new String[][]{{"task", "string", "معرّف المهمة، مثل general أو quote أو hadith"}})));
        a.put(new JSONObject().put("name", "maktabati_save")
                .put("description", "احفظ جوابك الكامل (Markdown مع الروابط) في فهرس بحوث المستخدم في «مكتبتي»، فيظهر عنده في قسم الباحث المحقِّق. استدعِها بعد كل تحقيق.")
                .put("inputSchema", schema(new String[][]{{"answer", "string", "الجواب كاملًا كما تعرضه على المستخدم"},
                        {"title", "string", "عنوان قصير للبحث"}, {"question", "string", "السؤال أو النص المحقَّق (اتركه فارغًا إن جاء من maktabati_pending)"}}, "answer")));
        a.put(new JSONObject().put("name", "maktabati_search")
                .put("description", "ابحث في كتب المستخدم المستوردة في «مكتبتي» على حاسوبه (بحث بالألفاظ العربية). يرجع مقاطع مع الكتاب والصفحة ورقمي book و pno للقراءة.")
                .put("inputSchema", schema(new String[][]{{"query", "string", "كلمات عربية"}}, "query")));
        a.put(new JSONObject().put("name", "maktabati_read")
                .put("description", "اقرأ صفحة كاملة مع حاشيتها من كتب المستخدم بالرقمين book و pno اللذين أرجعهما البحث، ومع radius صفحات قبلها وبعدها (0 إلى 2).")
                .put("inputSchema", schema(new String[][]{{"book", "integer", "رقم الكتاب"}, {"pno", "integer", "ترتيب الصفحة"}, {"radius", "integer", "0 إلى 2"}}, "book", "pno")));
        return a;
    }

    static String tool(String name, JSONObject a) throws Exception {
        JSONObject cfg = Researcher.config();
        switch (name) {
            case "maktabati_pending": {
                JSONObject pd = pending();
                if (pd == null || pd.optString("text").trim().isEmpty())
                    return "لا يوجد نص مُرسل من مكتبتي الآن. اطلب من المستخدم أن يظلّل نصًّا في مكتبتي، ثم يختار «أرسل إلى Claude للحاسوب»، ثم يقول لك «حقّق». أو أن يكتب لك النص هنا مباشرة.";
                JSONObject req = pd.optJSONObject("req") == null ? new JSONObject() : pd.getJSONObject("req");
                req.put("task", pd.optString("task"));
                StringBuilder b = new StringBuilder();
                b.append("المهمة: ").append(pd.optString("taskName")).append("\n");
                if (!pd.optString("src").isEmpty()) b.append("المصدر الذي ظُلِّل منه: ").append(pd.optString("src")).append("\n");
                if ("done".equals(pd.optString("status"))) b.append("(تنبيه: حُفظ لهذا النص جواب من قبل؛ إن طلب المستخدم إعادته فأعده.)\n");
                b.append("\n— النص —\n").append(pd.optString("text").trim()).append("\n\n— أوامر المستخدم لهذه المهمة (اتبعها) —\n")
                        .append(Researcher.system(cfg, req, null))
                        .append("\n\n— بعد الانتهاء —\nاحفظ الجواب كاملًا بأداة maktabati_save، ثم اعرضه على المستخدم.");
                return b.toString();
            }
            case "maktabati_instructions": {
                JSONObject req = new JSONObject().put("task", a.optString("task", "general"));
                return Researcher.system(cfg, req, null) + "\n\nبعد الانتهاء: احفظ الجواب كاملًا بأداة maktabati_save.";
            }
            case "maktabati_save": {
                String ans = a.optString("answer").trim();
                if (ans.isEmpty()) throw new Exception("الجواب فارغ");
                JSONObject pd = pending();
                boolean fromPending = pd != null && "pending".equals(pd.optString("status")) && a.optString("question").trim().isEmpty();
                String q = fromPending ? pd.optString("text") : a.optString("question");
                String task = fromPending ? pd.optString("task") : "general";
                String taskName = (fromPending ? pd.optString("taskName") : "بحث") + " — Claude";
                String title = a.optString("title").trim();
                if (title.isEmpty()) title = q;
                String id = Researcher.importAnswer(title, q, task, taskName, ans, "Claude للحاسوب");
                if (fromPending) setPending(pd.put("status", "done").put("savedId", id));
                lastSavedId = id;
                lastSaved = System.currentTimeMillis();
                return "حُفظ الجواب في «مكتبتي» (فهرس البحوث ← مجلد «Claude للحاسوب»).";
            }
            case "maktabati_search": return Researcher.localCall("search_my_books", a);
            case "maktabati_read": return Researcher.localCall("read_my_book_page", a);
            default: throw new Exception("أداة غير معروفة: " + name);
        }
    }

    // ------------------------------------------------------------------ تثبيت الربط في Claude للحاسوب
    /** أمر تشغيل الجسر: MaktabatiMcp.exe بجانب البرنامج، أو java الحالي مع مكتبات البرنامج */
    static JSONObject server() throws Exception {
        String app = System.getProperty("jpackage.app-path", "");
        if (!app.isEmpty()) {
            File mcp = new File(new File(app).getParentFile(), "MaktabatiMcp.exe");
            if (mcp.exists()) return new JSONObject().put("command", mcp.getAbsolutePath()).put("args", new JSONArray());
        }
        String java = new File(System.getProperty("java.home"), "bin" + File.separator + (File.separatorChar == '\\' ? "java.exe" : "java")).getAbsolutePath();
        return new JSONObject().put("command", java).put("args", new JSONArray().put("-Dfile.encoding=UTF-8").put("-cp").put(System.getProperty("java.class.path")).put("com.maktabati.app.McpStdio"));
    }

    /** ملفات إعداد Claude للحاسوب الموجودة (العادي، ونسخة متجر مايكروسوفت) */
    static List<File> configs(String base) {
        List<File> l = new ArrayList<>();
        String appdata = base != null ? base : System.getenv("APPDATA");
        String local = base != null ? base : System.getenv("LOCALAPPDATA");
        if (appdata != null) l.add(new File(appdata, "Claude" + File.separator + "claude_desktop_config.json"));
        if (local != null) {
            File[] pk = new File(local, "Packages").listFiles((d, n) -> n.startsWith("Claude_") || n.startsWith("AnthropicPBC"));
            if (pk != null) for (File f : pk) l.add(new File(f, "LocalCache" + File.separator + "Roaming" + File.separator + "Claude" + File.separator + "claude_desktop_config.json"));
        }
        return l;
    }

    static JSONObject status() throws Exception {
        JSONArray a = new JSONArray();
        boolean linked = false, claude = false;
        for (File f : configs(null)) {
            boolean dir = f.getParentFile().exists();
            claude |= dir;
            boolean has = false;
            if (f.exists()) {
                try {
                    JSONObject c = new JSONObject(new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8));
                    has = c.optJSONObject("mcpServers") != null && c.getJSONObject("mcpServers").has(NAME);
                } catch (Exception ignored) { }
            }
            linked |= has;
            a.put(new JSONObject().put("path", f.getAbsolutePath()).put("exists", f.exists()).put("dir", dir).put("linked", has));
        }
        JSONObject pd = pending();
        return Researcher.ok().put("configs", a).put("linked", linked).put("claude", claude).put("server", server())
                .put("windows", File.separatorChar == '\\').put("pending", pd == null ? JSONObject.NULL : pd);
    }

    static JSONObject install(JSONObject b) throws Exception {
        List<File> fs = configs(b.has("base") ? b.getString("base") : null);
        List<File> targets = new ArrayList<>();
        for (File f : fs) if (f.getParentFile().exists()) targets.add(f);
        if (targets.isEmpty() && !fs.isEmpty()) targets.add(fs.get(0)); // Claude لم يُشغَّل بعد: نُنشئ الملف في مكانه العادي
        JSONArray done = new JSONArray();
        for (File f : targets) {
            JSONObject c = new JSONObject();
            if (f.exists()) {
                String s = new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8).trim();
                if (!s.isEmpty()) c = new JSONObject(s);
                Files.copy(f.toPath(), new File(f.getPath() + ".before-maktabati").toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            } else f.getParentFile().mkdirs();
            JSONObject ms = c.optJSONObject("mcpServers");
            if (ms == null) { ms = new JSONObject(); c.put("mcpServers", ms); }
            if (b.optBoolean("remove")) ms.remove(NAME); else ms.put(NAME, server());
            try (FileOutputStream o = new FileOutputStream(f)) { o.write(c.toString(2).getBytes(StandardCharsets.UTF_8)); }
            done.put(f.getAbsolutePath());
        }
        return Researcher.ok().put("written", done).put("server", server());
    }

    static String read(InputStream in) throws Exception { return new String(Mcp.readAll(in), StandardCharsets.UTF_8); }
}
