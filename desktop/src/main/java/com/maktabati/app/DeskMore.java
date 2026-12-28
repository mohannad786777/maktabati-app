package com.maktabati.app;

import com.maktabati.core.Arabic;
import com.maktabati.core.Book;
import com.maktabati.core.BokWriter;
import com.maktabati.core.Cleaner;
import com.maktabati.core.FootDetect;
import com.maktabati.core.Importer;
import com.maktabati.core.Speller;
import com.maktabati.core.QuranCheck;
import com.maktabati.core.QuranFix;
import com.maktabati.core.OcrFix;
import com.maktabati.core.TextFix;
import com.maktabati.core.TtsText;
import com.sun.net.httpserver.HttpExchange;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

/**
 * إضافات نسخة ويندوز 2026.12.17: التصدير إلى الشاملة القديمة (.bok، وجمع كتب في ملف)، وإصلاح الكتب
 * (الحواشي، التنظيف، الإملاء) مع التراجع، والتعرف الضوئي على الكتب المصوّرة (Tesseract)، والأغلفة من الإنترنت،
 * والبحث الدلالي بالذكاء الاصطناعي، وفهارس تراث (المؤلفون والأقسام)، واستيراد كتب تراث وجامع الكتب، وصفحات المصادر.
 */
final class DeskMore {
    private DeskMore() { }

    static boolean handle(HttpExchange ex, String p, Map<String, String> q) throws Exception {
        switch (p) {
            case "x/bok": Desk.json(ex, bok(Desk.body(ex))); return true;
            case "x/pdf": Desk.json(ex, pdf(Desk.body(ex))); return true;
            case "x/files": Desk.json(ex, files(Desk.body(ex))); return true;
            case "x/fix/preview": Desk.json(ex, fix(Desk.body(ex), false)); return true;
            case "x/fix/apply": Desk.json(ex, fix(Desk.body(ex), true)); return true;
            case "x/fix/undo": Desk.json(ex, undo(Desk.body(ex).getLong("book"))); return true;
            case "x/fix/page": Desk.json(ex, fixPage(Desk.body(ex))); return true;
            case "x/ocr/status": Desk.json(ex, ocrStatus()); return true;
            case "x/ocr/setpath": { Desk.prefs.put("tesseract", Desk.body(ex).optString("path")); Desk.json(ex, ocrStatus()); return true; }
            case "x/ocr/pick": Desk.json(ex, ocrPick()); return true;
            case "x/ocr/lang": Desk.json(ex, DeskApi.ok().put("job", ocrLang())); return true;
            case "x/ocr/import": Desk.json(ex, DeskApi.ok().put("job", ocrImport(Desk.body(ex)))); return true;
            case "x/covers/find": Desk.json(ex, coversFind(Desk.body(ex))); return true;
            case "x/covers/apply": Desk.json(ex, coversApply(Desk.body(ex))); return true;
            case "x/cover/pick": Desk.json(ex, coverPick(Desk.body(ex).getLong("book"))); return true;
            case "x/cover/remove": { new File(new File(Desk.dataDir, "covers"), Desk.body(ex).getLong("book") + ".jpg").delete(); Desk.json(ex, DeskApi.ok()); return true; }
            case "x/ai/expand": Desk.json(ex, aiExpand(Desk.body(ex).optString("q"))); return true;
            case "x/ai/fix": {
                String t = Desk.body(ex).optString("text");
                String r = Ai.chat(Desk.prefs, "أنت مدقق للنصوص العربية المحوّلة آليًا من الصور (OCR). صحّح الحروف المتشابهة والكلمات الملتصقة أو المفصولة والهمزات وعلامات الترقيم الخاطئة فقط، "
                        + "ولا تغيّر كلام المؤلف ولا ترتيبه ولا تحذف شيئًا ولا تضف. حافظ على الأسطر وأرقام الحواشي. أعد النص المصحح وحده بلا أي شرح.", t, Math.min(4000, t.length() * 2 + 200));
                Desk.json(ex, DeskApi.ok().put("text", r.trim()));
                return true;
            }
            case "x/turath/authors": Desk.json(ex, tAuthors(q.getOrDefault("q", ""))); return true;
            case "x/turath/cats": Desk.json(ex, tCats()); return true;
            case "x/turath/books": Desk.json(ex, tBooks(q)); return true;
            case "x/import/turath": Desk.json(ex, DeskApi.ok().put("job", importTurath(Desk.body(ex)))); return true;
            case "x/import/ketab": Desk.json(ex, DeskApi.ok().put("job", importKetab(Desk.body(ex)))); return true;
            case "x/xpage": Desk.json(ex, xpage(q)); return true;
            case "x/hw/inbook": Desk.json(ex, hwInBook(q.get("id"), q.getOrDefault("q", ""))); return true;
            case "x/authors": Desk.json(ex, localAuthors()); return true;
            case "x/quran/scan": Desk.json(ex, quranScan(Desk.body(ex))); return true;
            case "x/quran/apply": Desk.json(ex, quranApply(Desk.body(ex))); return true;
            case "x/tts": { JSONObject b = Desk.body(ex); TtsText.seconds = b.optBoolean("secs", true); Desk.json(ex, DeskApi.ok().put("text", TtsText.forSpeech(b.optString("text")))); return true; }
            case "x/arabi/status": Desk.json(ex, arabiStatus()); return true;
            case "x/arabi/set": Desk.json(ex, arabiSet(Desk.body(ex))); return true;
            case "x/arabi/pickdir": Desk.json(ex, arabiPickDir()); return true;
            case "x/arabi/scan": Desk.json(ex, DeskApi.ok().put("job", arabiScan(true))); return true;
            case "x/hw/inauthor": Desk.json(ex, hwInAuthor(q.get("id"), q.getOrDefault("q", ""))); return true;
            case "x/hw/authors": Desk.json(ex, hwAuthors(q.getOrDefault("q", ""))); return true;
            case "x/hw/authorbooks": { JSONArray a = new JSONArray(); for (String[] x : hwAuthorBooks(q.get("id"))) a.put(new JSONObject().put("id", x[0]).put("title", x[1])); Desk.json(ex, a); return true; }
            case "x/gs/search": Desk.json(ex, gsSearch(Desk.body(ex))); return true;
            default: return false;
        }
    }

    // ================================================================== التصدير إلى الشاملة القديمة
    private static byte[] template;
    private static byte[] small;
    /** القالب الصغير: من كتاب صدّرته الشاملة 3.65 نفسها (يخرج الكتاب بحجم نصه)، وجداول النص والفهرس بأنواع أعمدة القالب الكبير */
    static synchronized byte[] small() throws Exception {
        if (small == null) try (InputStream in = DeskMore.class.getResourceAsStream("/bok/template_small.bok.gz")) { small = BokWriter.template(in); }
        return small;
    }

    /** بناء البوك: القالب الصغير أولًا، والكبير للكتب الضخمة جدًّا */
    static byte[] buildBok(BokWriter.Data d, int id) throws Exception {
        return BokWriter.build(small(), DeskMore::template, d, id);
    }

    static synchronized byte[] template() throws Exception {
        if (template == null) try (InputStream in = DeskMore.class.getResourceAsStream("/bok/template.bok.gz")) { template = BokWriter.template(in); }
        return template;
    }

    /** نص صفحة كما تكتبه الشاملة 3.65: الأسطر بـ CR وحده، والحاشية بعد سطر «__________» (عشر شرطات) */
    static String nass(Book.Page p, String footMode) {
        String body = p.body == null ? "" : p.body.trim(), foot = p.foot == null ? "" : p.foot.trim();
        String s = body;
        if (!foot.isEmpty() && !"none".equals(footMode)) s = body + "\n__________\n" + foot;
        if ("none".equals(footMode)) s = FootDetect.removeRefs(body);
        s = s.replace("\r", "").replace("\n", "\r"); // بصمة الشاملة: الأسطر بـ CR وحده
        return s.isEmpty() ? " " : s;
    }

    static JSONObject bok(JSONObject b) throws Exception {
        JSONArray ids = b.getJSONArray("books");
        boolean combine = b.optBoolean("combine", ids.length() > 1);
        String footMode = b.optString("foot", "keep"); // keep | none
        boolean withToc = b.optBoolean("toc", true);
        int bkid = b.optInt("bkid", 0);
        if (bkid < 10000 || bkid > 99999) bkid = nextBkId();
        File dir = outDir(b.optString("dir"));
        JSONArray files = new JSONArray();
        if (combine) {
            BokWriter.Data d = new BokWriter.Data();
            d.title = b.optString("title", "مجموعة كتب").trim();
            d.author = b.optString("author", "").trim();
            StringBuilder bet = new StringBuilder("الكتاب: ").append(d.title).append("\r\n");
            if (!d.author.isEmpty()) bet.append("المؤلف: ").append(d.author).append("\r\n");
            bet.append("يضم ").append(ids.length()).append(" كتابًا، كل كتاب في جزء:\r\n");
            for (int k = 0; k < ids.length(); k++) {
                long id = ids.getLong(k);
                DeskDb.BookRow r = Desk.db.book(id);
                if (r == null) continue;
                bet.append(k + 1).append(" - ").append(r.title).append(r.author == null || r.author.isEmpty() ? "" : " (" + r.author + ")").append("\r\n");
                int start = d.pages.size();
                d.toc.add(new BokWriter.Toc(start + 1, r.title, 1));
                for (int i = 0; i < r.pages; i++) {
                    Book.Page p = Desk.db.page(id, i);
                    d.pages.add(new BokWriter.Page(nass(p, footMode), String.valueOf(k + 1), pageNum(p.page, i)));
                }
                if (withToc) for (Book.Toc t : Desk.db.toc(id)) {
                    int pid = start + 1 + Math.max(0, t.page);
                    if (t.level <= 1 && t.page == 0 && Arabic.indexForm(t.title).equals(Arabic.indexForm(r.title))) continue;
                    d.toc.add(new BokWriter.Toc(pid, t.title, Math.min(9, t.level + 1)));
                }
            }
            bet.append("صُدّر من «مكتبتي الشاملة».");
            d.betaka = bet.toString();
            File out = unique(new File(dir, DeskApi.safeName(d.title) + ".bok"));
            Files.write(out.toPath(), buildBok(d, bkid));
            files.put(new JSONObject().put("path", out.getAbsolutePath()).put("bkid", bkid).put("pages", d.pages.size()).put("toc", d.toc.size()));
        } else {
            for (int k = 0; k < ids.length(); k++) {
                long id = ids.getLong(k);
                DeskDb.BookRow r = Desk.db.book(id);
                if (r == null) continue;
                BokWriter.Data d = new BokWriter.Data();
                d.title = r.title; d.author = r.author == null ? "" : r.author;
                d.betaka = ("الكتاب: " + r.title + "\nالمؤلف: " + d.author + (r.info == null || r.info.isEmpty() ? "" : "\n" + r.info)).replace("\r", "").replace("\n", "\r\n");
                for (int i = 0; i < r.pages; i++) {
                    Book.Page p = Desk.db.page(id, i);
                    d.pages.add(new BokWriter.Page(nass(p, footMode), p.part == null || p.part.isEmpty() ? "1" : p.part, pageNum(p.page, i)));
                }
                if (withToc) for (Book.Toc t : Desk.db.toc(id)) d.toc.add(new BokWriter.Toc(Math.max(0, t.page) + 1, t.title, Math.max(1, t.level)));
                int this_id = k == 0 ? bkid : nextBkId();
                File out = unique(new File(dir, DeskApi.safeName(r.title) + ".bok"));
                Files.write(out.toPath(), buildBok(d, this_id));
                files.put(new JSONObject().put("path", out.getAbsolutePath()).put("bkid", this_id).put("pages", d.pages.size()).put("toc", d.toc.size()));
            }
        }
        return DeskApi.ok().put("files", files).put("dir", dir.getAbsolutePath());
    }

    /** PDF عبر محرك Edge نفسه (طباعة صامتة): كل كتاب ملف، بحاشيته أو بدونها */
    static JSONObject pdf(JSONObject b) throws Exception {
        JSONArray ids = b.getJSONArray("books");
        String edge = null;
        for (String env : new String[]{"ProgramFiles(x86)", "ProgramFiles", "LOCALAPPDATA"}) {
            String base = System.getenv(env); if (base == null) continue;
            for (String c : new String[]{base + "\\Microsoft\\Edge\\Application\\msedge.exe", base + "\\Google\\Chrome\\Application\\chrome.exe"}) if (edge == null && new File(c).exists()) edge = c;
        }
        if (edge == null) for (String c : new String[]{"/usr/bin/chromium", "/usr/bin/chromium-browser", "/usr/bin/google-chrome"}) if (edge == null && new File(c).exists()) edge = c;
        if (edge == null) throw new Exception("لم أجد Edge أو Chrome لإنشاء PDF");
        File dir = outDir(b.optString("dir"));
        JSONArray files = new JSONArray();
        for (int i = 0; i < ids.length(); i++) {
            DeskDb.BookRow r = Desk.db.book(ids.getLong(i));
            if (r == null) continue;
            File out = unique(new File(dir, DeskApi.safeName(r.title) + ".pdf"));
            String url = "http://127.0.0.1:" + Desk.port + "/api/export?book=" + r.id + "&fmt=html&foot=" + (b.optBoolean("foot", true) ? 1 : 0) + "&toc=" + (b.optBoolean("toc", true) ? 1 : 0);
            File prof = new File(Desk.dataDir, "pdfprof");
            Process p = new ProcessBuilder(edge, "--headless=new", "--disable-gpu", "--no-pdf-header-footer", "--user-data-dir=" + prof.getAbsolutePath(), "--print-to-pdf=" + out.getAbsolutePath(), url)
                    .redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD).start();
            if (!p.waitFor(10, java.util.concurrent.TimeUnit.MINUTES)) p.destroyForcibly();
            if (out.isFile()) files.put(new JSONObject().put("path", out.getAbsolutePath()));
        }
        return DeskApi.ok().put("files", files).put("dir", dir.getAbsolutePath());
    }

    /** تصدير عدة كتب دفعة واحدة بصيغة EPUB أو Word أو HTML أو TXT إلى مجلد التصدير */
    static JSONObject files(JSONObject b) throws Exception {
        JSONArray ids = b.getJSONArray("books");
        String fmt = b.optString("fmt", "epub");
        File dir = outDir(b.optString("dir"));
        JSONArray files = new JSONArray();
        for (int i = 0; i < ids.length(); i++) {
            DeskDb.BookRow r = Desk.db.book(ids.getLong(i));
            if (r == null) continue;
            String url = "http://127.0.0.1:" + Desk.port + "/api/export?book=" + r.id + "&fmt=" + fmt + "&foot=" + (b.optBoolean("foot", true) ? 1 : 0) + "&toc=" + (b.optBoolean("toc", true) ? 1 : 0);
            java.net.HttpURLConnection c = (java.net.HttpURLConnection) new java.net.URL(url).openConnection(java.net.Proxy.NO_PROXY);
            byte[] data;
            try (InputStream in = c.getInputStream()) { data = readAll(in); }
            File out = unique(new File(dir, DeskApi.safeName(r.title) + "." + fmt));
            Files.write(out.toPath(), data);
            files.put(new JSONObject().put("path", out.getAbsolutePath()));
        }
        return DeskApi.ok().put("files", files).put("dir", dir.getAbsolutePath());
    }

    static int pageNum(String printed, int i) {
        if (printed != null) { String s = printed.replaceAll("[^0-9٠-٩]", ""); if (!s.isEmpty() && s.length() < 7) { StringBuilder b = new StringBuilder(); for (char c : s.toCharArray()) b.append(c >= '٠' && c <= '٩' ? (char) ('0' + c - '٠') : c); return Integer.parseInt(b.toString()); } }
        return i + 1;
    }

    static synchronized int nextBkId() {
        int n = Desk.prefs.getInt("bok_next", 0);
        if (n < 90000 || n > 99990) n = 90001 + (int) (Math.random() * 5000);
        Desk.prefs.put("bok_next", n + 1);
        return n;
    }

    static File outDir(String want) {
        File d = want == null || want.isEmpty() ? new File(new File(System.getProperty("user.home"), "Downloads"), "مكتبتي - تصدير") : new File(want);
        //noinspection ResultOfMethodCallIgnored
        d.mkdirs();
        return d;
    }

    static File unique(File f) {
        if (!f.exists()) return f;
        String n = f.getName(), base = n.replaceFirst("\\.[^.]+$", ""), ext = n.substring(base.length());
        for (int i = 2; ; i++) { File g = new File(f.getParentFile(), base + " (" + i + ")" + ext); if (!g.exists()) return g; }
    }

    // ================================================================== إصلاح الكتاب كله (معاينة ثم تطبيق، مع التراجع)
    static final Pattern INVIS = Pattern.compile("[\\u200B-\\u200F\\u202A-\\u202E\\u2060-\\u2064\\uFEFF\\u00AD]");
    static final Pattern WORD_JUNK = Pattern.compile("(?i)(PAGE\\s*\\\\\\*\\s*MERGEFORMAT|HYPERLINK\\s+\"[^\"]*\"|\\bTOC\\s+\\\\o\\s+\"[^\"]*\"[^\\n]*|_Toc\\d+|PAGEREF\\s+_\\w+\\s*\\\\h)");
    static final Pattern ODD2 = Pattern.compile("[\\uF000-\\uF8FF\\u25A1\\u25A0\\uFFFD\\u0001-\\u0008\\u000B\\u000C\\u000E-\\u001F]");

    /** تنظيف ما يخرج من الوورد وأدوات التحويل: المحارف الخفية والرموز الغريبة والفراغات */
    static String cleanText(String s) {
        if (s == null || s.isEmpty()) return s == null ? "" : s;
        if (s != null) return TextFix.clean(WORD_JUNK.matcher(s).replaceAll(""), null).trim();
        String t = INVIS.matcher(s).replaceAll("");
        t = WORD_JUNK.matcher(t).replaceAll("");
        t = ODD2.matcher(t).replaceAll("");
        t = t.replace('\u00A0', ' ').replace('\u2007', ' ').replace('\u202F', ' ').replace('\t', ' ');
        Cleaner.Options o = new Cleaner.Options();
        o.tatweel = true;
        t = Cleaner.clean(t, o, null);
        t = t.replaceAll(" +([،؛:.!؟)\\]»])", "$1").replaceAll("([(«\\[]) +", "$1");
        t = t.replaceAll("([،؛])(?=[\\p{IsArabic}])", "$1 ");
        t = t.replaceAll("[ ]{2,}", " ").replaceAll("[ ]+\n", "\n").replaceAll("\n[ ]+", "\n").replaceAll("\n{3,}", "\n\n");
        return t.trim();
    }

    static TextFix.Options tfOpts(JSONObject ops) {
        TextFix.Options o = new TextFix.Options();
        o.clean = ops.optBoolean("clean"); o.reflow = ops.optBoolean("reflow"); o.stray = ops.optBoolean("stray", o.reflow); o.punct = ops.optBoolean("punct", o.reflow);
        return o;
    }
    static QuranFix.Options qfOpts(JSONObject q) {
        QuranFix.Options o = new QuranFix.Options();
        if (q == null) return o;
        o.tashkeel = q.optBoolean("tashkeel", true); o.brackets = q.optBoolean("brackets", true); o.ref = q.optBoolean("ref", false);
        o.unmarked = q.optBoolean("unmarked", true); o.minWords = q.optInt("minWords", 4); o.onlyWrong = q.optBoolean("onlyWrong", false);
        return o;
    }

    /** إصلاح صفحة واحدة بكل العمليات المختارة؛ الإحصاءات تتراكم في st وqs */
    /** قاموس Ayaspell للمصحح (مرة واحدة) */
    static synchronized void ensureDict() {
        if (Speller.dict != null) return;
        try (java.io.InputStream a = DeskMore.class.getResourceAsStream("/dict/ar.aff.gz"); java.io.InputStream d = DeskMore.class.getResourceAsStream("/dict/ar.dic.gz")) {
            if (a != null && d != null) Speller.dict = com.maktabati.core.HunspellLite.load(new java.util.zip.GZIPInputStream(a), new java.util.zip.GZIPInputStream(d));
        } catch (Exception e) { System.err.println("dict: " + e); }
    }

    static String[] fixOne(String body0, String foot0, JSONObject ops, java.util.Set<String> rep, Speller sp, TextFix.Stats st, int[] qs, int[] notes) {
        String body = body0 == null ? "" : body0, ft = foot0 == null ? "" : foot0;
        String foot = ops.optString("foot", "off");
        TextFix.Options to = tfOpts(ops);
        if (to.clean) { body = TextFix.clean(WORD_JUNK.matcher(body).replaceAll(""), st); ft = TextFix.clean(ft, st); }
        if (rep != null && !rep.isEmpty()) { Cleaner.Options o = new Cleaner.Options(); o.headers = true; body = Cleaner.clean(body, o, rep); }
        if (ops.optBoolean("refs")) body = FootDetect.normalizeRefs(body);
        if (!foot.equals("off")) {
            FootDetect.SplitAll s = FootDetect.splitAll(body, ft);
            if (s.blocks > 0) {
                notes[0] += s.blocks;
                if (foot.equals("move")) { body = s.body; ft = FootDetect.format(s.foot); }
                else if (foot.equals("inplace")) { body = s.inPlace; }
                else if (foot.equals("remove")) { body = FootDetect.removeRefs(s.body); ft = ""; }
            } else if (foot.equals("remove") && !ft.isEmpty()) { body = FootDetect.removeRefs(body); ft = ""; }
        }
        if (to.reflow || to.stray || to.punct) {
            // الحاشية المعزولة في مكانها تبقى بين خطيها: يُعاد بناء ما بينها فقط
            if (foot.equals("inplace") && body.contains("__________")) {
                String[] parts = body.split("\n?__________\n?", -1);
                StringBuilder nb = new StringBuilder();
                for (int k = 0; k < parts.length; k++) { if (k > 0) nb.append("\n__________\n"); nb.append(k % 2 == 1 ? TextFix.reflowFoot(parts[k], st) : TextFix.reflow(parts[k], to, st)); }
                body = nb.toString();
            } else body = TextFix.reflow(body, to, st);
            if (to.reflow) ft = TextFix.reflowFoot(ft, st);
        }
        if (sp != null) body = Speller.punct(sp.correct(body));
        JSONObject q = ops.optJSONObject("quran");
        if (q != null && q.optBoolean("on")) {
            QuranCheck qc = DeskApi.quran();
            if (qc != null) {
                QuranFix.Result r = QuranFix.apply(qc, body, qfOpts(q));
                body = r.text; qs[0] += r.found; qs[1] += r.exact; qs[2] += r.wrong; qs[3] += r.unmarked; qs[4] += r.changed;
            }
        }
        return new String[]{body, ft};
    }

    static JSONObject statsJson(TextFix.Stats st, int[] qs, int notes) {
        return new JSONObject().put("invisible", st.invisible).put("symbols", st.symbols).put("spaces", st.spaces).put("emptyLines", st.emptyLines)
                .put("joined", st.joined).put("fragments", st.fragments).put("stray", st.stray).put("punct", st.punct).put("notes", notes)
                .put("quranFound", qs[0]).put("quranExact", qs[1]).put("quranWrong", qs[2]).put("quranUnmarked", qs[3]).put("quranChanged", qs[4]);
    }

    static JSONObject fix(JSONObject b, boolean apply) throws Exception {
        long id = b.getLong("book");
        JSONObject ops = b.getJSONObject("ops");
        DeskDb.BookRow r = Desk.db.book(id);
        if (r == null) throw new Exception("الكتاب غير موجود");
        List<Book.Page> pages = new ArrayList<>();
        for (int i = 0; i < r.pages; i++) pages.add(Desk.db.page(id, i));
        java.util.Set<String> rep = null;
        if (ops.optBoolean("headers")) { List<String> bodies = new ArrayList<>(); for (Book.Page p : pages) bodies.add(p.body); rep = Cleaner.repeatedEdges(bodies); }
        Speller sp = null;
        if (ops.optBoolean("spell")) { ensureDict(); sp = new Speller(); for (Book.Page p : pages) sp.learn(p.body); }
        TextFix.Stats st = new TextFix.Stats();
        int[] qs = new int[5], notes = new int[1];
        int changed = 0, broken = 0;
        JSONArray sample = new JSONArray();
        List<Object[]> todo = new ArrayList<>();
        // كتاب محوَّل من صور: أرقام الصفحات، والأسطر التائهة، والكلمات القافزة، والفقرات — على الكتاب كله لأن النموذج يتعلم من نصه
        OcrFix.Stats os = null;
        List<String> ocrBodies = null;
        List<Book.Toc> ocrToc = null;
        JSONObject ops1 = ops;
        if (ops.optBoolean("ocr")) {
            os = new OcrFix.Stats();
            OcrFix.Options oo = new OcrFix.Options();
            oo.dropUnplaced = ops.optBoolean("ocrDrop");
            List<String> bodies = new ArrayList<>();
            for (Book.Page p : pages) bodies.add(p.body == null ? "" : p.body);
            ocrBodies = new ArrayList<>();
            OcrFix.fixAll(bodies, oo, os, ocrBodies);
            if (ops.optBoolean("ocrToc", true)) ocrToc = OcrFix.autoToc(ocrBodies);
            ops1 = new JSONObject(ops.toString()).put("reflow", false).put("stray", false).put("punct", false);
        }
        for (int i = 0; i < pages.size(); i++) {
            Book.Page p = pages.get(i);
            if (TextFix.broken(p.body)) broken++;
            String[] bf = fixOne(ocrBodies != null ? ocrBodies.get(i) : p.body, p.foot, ops1, rep, sp, st, qs, notes);
            if (!bf[0].equals(p.body == null ? "" : p.body) || !bf[1].equals(p.foot == null ? "" : p.foot)) {
                changed++;
                todo.add(new Object[]{i, bf[0], bf[1]});
                if (sample.length() < 6) sample.put(new JSONObject().put("pno", i).put("label", (p.page == null || p.page.isEmpty() ? String.valueOf(i + 1) : p.page))
                        .put("before", cut(p.body + (p.foot == null || p.foot.isEmpty() ? "" : "\n__________\n" + p.foot), 1400))
                        .put("after", cut(bf[0] + (bf[1].isEmpty() ? "" : "\n__________\n" + bf[1]), 1400)));
            }
        }
        JSONObject o = DeskApi.ok().put("pages", pages.size()).put("changed", changed).put("notes", notes[0]).put("broken", broken).put("sample", sample).put("stats", statsJson(st, qs, notes[0]));
        if (os != null) o.getJSONObject("stats").put("ocrPageNums", os.pageNums).put("ocrNoise", os.noise).put("ocrPlaced", os.placed).put("ocrDropped", os.dropped).put("ocrJoined", os.joined).put("ocrToc", ocrToc == null ? 0 : ocrToc.size());
        if (ocrToc != null && !ocrToc.isEmpty()) { JSONArray tt = new JSONArray(); for (int k = 0; k < Math.min(60, ocrToc.size()); k++) { Book.Toc t = ocrToc.get(k); tt.put(new JSONObject().put("t", t.title).put("l", t.level).put("p", t.page + 1)); } o.put("toc", tt); }
        if (sp != null) { JSONArray sc = new JSONArray(); int n = 0; for (Map.Entry<String, Integer> e : sp.changes.entrySet()) { if (n++ >= 40) break; sc.put(e.getKey() + " (" + e.getValue() + ")"); } o.put("spell", sc).put("spellCount", sp.changes.size()); }
        if (apply && (changed > 0 || ops.optBoolean("ai") || ocrToc != null && !ocrToc.isEmpty())) {
            saveUndo(id, pages);
            for (Object[] t : todo) Desk.db.savePage(id, (Integer) t[0], (String) t[1], (String) t[2]);
            if (ocrToc != null && !ocrToc.isEmpty()) Desk.db.replaceToc(id, ocrToc, "auto");
            o.put("applied", true);
            if (ops.optBoolean("ai")) o.put("job", aiReflowJob(id, r.title, ops.optInt("aiMax", 300)));
        }
        return o;
    }

    /** الذكاء الاصطناعي للصفحات التي بقيت فيها أسطر مكسورة أو كلمات مبعثرة: يرد الكلمة إلى مكانها، فإن عجز حذفها، ولا يغيّر الكلام */
    static long aiReflowJob(long id, String title, int max) {
        DeskApi.Job j = new DeskApi.Job("fix", "إصلاح ذكي للفقرات: " + title);
        DeskApi.importPool.submit(() -> {
            int done = 0, fixed = 0;
            DeskDb.BookRow r = Desk.db.book(id);
            try {
                for (int i = 0; i < r.pages && fixed < max && !j.cancel; i++) {
                    Book.Page p = Desk.db.page(id, i);
                    if (!TextFix.broken(p.body) && !p.body.matches("(?s).*\\n\\S{1,3}\\n.*")) continue;
                    done++;
                    j.status = "الصفحة " + (i + 1) + " من " + r.pages + " — أُصلحت " + fixed;
                    try {
                        String out = Ai.chat(Desk.prefs, "أنت مصحح لنصوص الكتب العربية المحوّلة آليًا. أعد بناء الفقرات: صِل الأسطر المكسورة، وأعد كل كلمة أو حرف شارد إلى موضعه الصحيح في الجملة، "
                                + "فإن لم يُعرف موضعه فاحذفه. لا تغيّر أي كلمة من كلام المؤلف ولا ترتيبه، ولا تضف شيئًا، ولا تحذف إلا الشوارد. اجعل كل فقرة في سطر واحد. أعد النص وحده بلا شرح.", p.body, Math.min(4000, p.body.length() * 2 + 200));
                        out = out.trim();
                        // أمان: لا نقبل نصًا تغيّرت كلماته كثيرًا
                        if (out.length() > p.body.length() * 0.8 && out.length() < p.body.length() * 1.15) { Desk.db.savePage(id, i, out, p.foot); fixed++; }
                    } catch (Exception e) { j.status = "خطأ في الذكاء الاصطناعي: " + e.getMessage(); if (done < 2) throw e; }
                }
                j.item(new JSONObject().put("file", title).put("note", "أُصلحت " + fixed + " صفحة بالذكاء الاصطناعي من " + done + " صفحة فيها أسطر مكسورة"));
            } catch (Throwable e) { j.item(new JSONObject().put("file", title).put("error", String.valueOf(e.getMessage()))); }
            j.status = "انتهى"; j.done();
        });
        return j.id;
    }

    static String cut(String s, int n) { return s == null ? "" : s.length() <= n ? s : s.substring(0, n) + "…"; }

    static File undoFile(long id) { File d = new File(Desk.dataDir, "undo"); d.mkdirs(); return new File(d, id + ".json.gz"); }
    static void saveUndo(long id, List<Book.Page> pages) throws Exception {
        JSONArray a = new JSONArray();
        for (Book.Page p : pages) a.put(new JSONArray().put(p.body).put(p.foot));
        try (OutputStream os = new GZIPOutputStream(new FileOutputStream(undoFile(id)))) { os.write(a.toString().getBytes(StandardCharsets.UTF_8)); }
    }
    static JSONObject undo(long id) throws Exception {
        File f = undoFile(id);
        if (!f.exists()) throw new Exception("لا تعديل محفوظ للتراجع عنه في هذا الكتاب");
        JSONArray a;
        try (InputStream in = new GZIPInputStream(new FileInputStream(f))) { a = new JSONArray(new String(Mcp.readAll(in), StandardCharsets.UTF_8)); }
        for (int i = 0; i < a.length(); i++) { JSONArray x = a.getJSONArray(i); Desk.db.savePage(id, i, x.optString(0), x.optString(1)); }
        f.delete();
        return DeskApi.ok().put("pages", a.length());
    }

    /** إصلاح صفحة واحدة في المحرر (بلا حفظ): يعيد المتن والحاشية بعد العملية */
    static JSONObject fixPage(JSONObject b) {
        String body = b.optString("body"), ft = b.optString("foot"), op = b.optString("op");
        TextFix.Stats st = new TextFix.Stats();
        int[] qs = new int[5], notes = new int[1];
        JSONObject ops = new JSONObject();
        switch (op) {
            case "clean": ops.put("clean", true); break;
            case "move": ops.put("foot", "move"); break;
            case "inplace": ops.put("foot", "inplace"); break;
            case "refs": ops.put("refs", true); break;
            case "reflow": ops.put("reflow", true).put("stray", true).put("punct", true); break;
            case "all": ops.put("clean", true).put("foot", "move").put("reflow", true).put("stray", true).put("punct", true); break;
            case "quran": ops.put("quran", b.optJSONObject("quran") == null ? new JSONObject().put("on", true) : b.getJSONObject("quran").put("on", true)); break;
            default: break;
        }
        Speller sp = null;
        if (op.equals("spell")) { ensureDict(); sp = new Speller(); sp.learn(body); }
        String[] r = fixOne(body, ft, ops, null, sp, st, qs, notes);
        return DeskApi.ok().put("body", r[0]).put("foot", r[1]).put("stats", statsJson(st, qs, notes[0]));
    }

    // ================================================================== الآيات
    static JSONObject quranScan(JSONObject b) {
        QuranCheck qc = DeskApi.quran();
        if (qc == null) throw new RuntimeException("نص المصحف غير موجود في هذه النسخة");
        QuranFix.Options o = qfOpts(b.optJSONObject("opts"));
        JSONArray a = new JSONArray();
        int exact = 0, wrong = 0, unmarked = 0;
        for (QuranFix.Item it : QuranFix.scan(qc, b.optString("text"), o)) {
            a.put(new JSONObject().put("found", it.found).put("mushaf", it.mushaf).put("ref", it.ref).put("marked", it.marked).put("exact", it.exact).put("start", it.start).put("end", it.end));
            if (!it.marked) unmarked++; else if (it.exact) exact++; else wrong++;
        }
        return DeskApi.ok().put("items", a).put("exact", exact).put("wrong", wrong).put("unmarked", unmarked);
    }
    static JSONObject quranApply(JSONObject b) {
        QuranCheck qc = DeskApi.quran();
        if (qc == null) throw new RuntimeException("نص المصحف غير موجود في هذه النسخة");
        QuranFix.Result r = QuranFix.apply(qc, b.optString("text"), qfOpts(b.optJSONObject("opts")));
        return DeskApi.ok().put("text", r.text).put("found", r.found).put("exact", r.exact).put("wrong", r.wrong).put("unmarked", r.unmarked).put("changed", r.changed);
    }

    // ================================================================== أدوات العربية: مجلد مراقب يُستورد منه إلى قسم خاص بالإصلاحات المختارة
    static final String ARABI_CAT = "محوّل بأدوات العربية — للمراجعة";
    static File arabiDir() { String d = Desk.prefs.getString("arabi_dir", ""); return d.isEmpty() ? new File(System.getProperty("user.home"), "Downloads") : new File(d); }
    static JSONObject arabiOps() { try { return new JSONObject(Desk.prefs.getString("arabi_ops", "")); } catch (Exception e) { return new JSONObject().put("clean", true).put("reflow", true).put("stray", true).put("punct", true).put("ocr", true).put("foot", "move").put("toc", true).put("quran", new JSONObject().put("on", false)); } }
    static JSONObject arabiStatus() {
        File d = arabiDir();
        JSONArray news = new JSONArray();
        for (File f : arabiNew()) news.put(new JSONObject().put("name", f.getName()).put("size", f.length()).put("time", f.lastModified()));
        return DeskApi.ok().put("dir", d.getAbsolutePath()).put("exists", d.isDirectory()).put("watch", Desk.prefs.getBoolean("arabi_watch", false)).put("ops", arabiOps())
                .put("cat", Desk.prefs.getLong("arabi_cat", -1)).put("pattern", Desk.prefs.getString("arabi_pat", "")).put("new", news);
    }
    static JSONObject arabiSet(JSONObject b) {
        if (b.has("dir")) Desk.prefs.put("arabi_dir", b.getString("dir"));
        if (b.has("watch")) { Desk.prefs.put("arabi_watch", b.getBoolean("watch")); arabiWatcher(); }
        if (b.has("ops")) Desk.prefs.put("arabi_ops", b.getJSONObject("ops").toString());
        if (b.has("cat")) Desk.prefs.put("arabi_cat", b.getLong("cat"));
        if (b.has("pattern")) Desk.prefs.put("arabi_pat", b.getString("pattern"));
        if (b.optBoolean("markAllSeen")) { for (File f : arabiNew()) arabiSeen(f); }
        return arabiStatus();
    }
    static JSONObject arabiPickDir() throws Exception {
        List<File> f = DeskNative.onEdt(o -> {
            javax.swing.JFileChooser c = new javax.swing.JFileChooser(arabiDir());
            c.setFileSelectionMode(javax.swing.JFileChooser.DIRECTORIES_ONLY); c.setDialogTitle("مجلد ملفات أدوات العربية");
            return c.showOpenDialog(o) == javax.swing.JFileChooser.APPROVE_OPTION ? Arrays.asList(c.getSelectedFile()) : new ArrayList<File>();
        });
        if (!f.isEmpty()) Desk.prefs.put("arabi_dir", f.get(0).getAbsolutePath());
        return arabiStatus();
    }
    static String seenKey(File f) { return f.getName() + "|" + f.length(); }
    static void arabiSeen(File f) {
        JSONArray a; try { a = new JSONArray(Desk.prefs.getString("arabi_seen", "[]")); } catch (Exception e) { a = new JSONArray(); }
        a.put(seenKey(f));
        while (a.length() > 3000) a.remove(0);
        Desk.prefs.put("arabi_seen", a.toString());
    }
    static List<File> arabiNew() {
        List<File> out = new ArrayList<>();
        File[] fs = arabiDir().listFiles();
        if (fs == null) return out;
        java.util.Set<String> seen = new java.util.HashSet<>();
        try { JSONArray a = new JSONArray(Desk.prefs.getString("arabi_seen", "[]")); for (int i = 0; i < a.length(); i++) seen.add(a.getString(i)); } catch (Exception ignored) { }
        String pat = Desk.prefs.getString("arabi_pat", "").trim();
        long since = Desk.prefs.getLong("arabi_since", 0);
        for (File f : fs) {
            String n = f.getName().toLowerCase(Locale.ROOT);
            if (!f.isFile() || !(n.endsWith(".docx") || n.endsWith(".json") || n.endsWith(".txt") || n.endsWith(".epub") || n.endsWith(".html"))) continue;
            if (!pat.isEmpty() && !f.getName().contains(pat)) continue;
            if (f.lastModified() < since || seen.contains(seenKey(f))) continue;
            if (System.currentTimeMillis() - f.lastModified() < 4000) continue; // ما زال يُكتب
            out.add(f);
        }
        out.sort((x, y) -> Long.compare(x.lastModified(), y.lastModified()));
        return out;
    }
    static long arabiCat() {
        long c = Desk.prefs.getLong("arabi_cat", -1);
        if (c > 0) return c;
        try { return DeskApi.resolveCat(new JSONObject().put("catName", ARABI_CAT)); } catch (Exception e) { return -1; }
    }
    static synchronized long arabiScan(boolean manual) {
        List<File> fs = arabiNew();
        if (fs.isEmpty()) return -1;
        JSONObject ops = arabiOps();
        long cat = arabiCat();
        DeskApi.Job j = new DeskApi.Job("import", "أدوات العربية: " + fs.size() + " ملف");
        for (File f : fs) arabiSeen(f);
        DeskApi.importPool.submit(() -> {
            int i = 0;
            for (File f : fs) {
                i++;
                String head = (fs.size() > 1 ? i + " من " + fs.size() + " • " : "") + f.getName() + " — ";
                DeskApi.importOne(j, f, f.getName(), cat, head, bk -> fixBook(bk, ops));
            }
            j.status = "انتهى"; j.done();
        });
        return j.id;
    }
    /** الإصلاحات المختارة على كتاب قبل حفظه (عند الاستيراد) */
    static void fixBook(Book bk, JSONObject ops) {
        List<String> bodies = new ArrayList<>();
        for (Book.Page p : bk.pages) bodies.add(p.body);
        java.util.Set<String> rep = ops.optBoolean("headers") ? Cleaner.repeatedEdges(bodies) : null;
        TextFix.Stats st = new TextFix.Stats(); int[] qs = new int[5], notes = new int[1];
        JSONObject ops1 = ops;
        boolean ocr = bk.ocrFixed || ops.optBoolean("ocr", true) && OcrFix.looksOcr(bk);
        if (ocr && !bk.ocrFixed) {
            OcrFix.Options oo = new OcrFix.Options(); oo.dropUnplaced = ops.optBoolean("ocrDrop");
            OcrFix.applyToBook(bk, oo, null);
            if (bk.toc.isEmpty() || "auto".equals(bk.tocKind)) { List<Book.Toc> t = OcrFix.autoTocBook(bk); if (!t.isEmpty()) { bk.toc.clear(); bk.toc.addAll(t); } }
        }
        if (ocr) ops1 = new JSONObject(ops.toString()).put("reflow", false).put("stray", false).put("punct", false);
        for (Book.Page p : bk.pages) { String[] r = fixOne(p.body, p.foot, ops1, rep, null, st, qs, notes); p.body = r[0]; p.foot = r[1]; }
        if (ops.optBoolean("toc") && (bk.toc.isEmpty() || ops.optBoolean("tocForce"))) { bk.toc.clear(); Importer.autoToc(bk); }
        bk.info = (bk.info == null || bk.info.isEmpty() ? "" : bk.info + "\n") + "أُصلح عند الاستيراد: " + st.joined + " سطرًا وُصل، " + st.stray + " حرفًا مبعثرًا، " + notes[0] + " كتلة حاشية، " + qs[0] + " آية.";
    }
    private static volatile Thread watcher;
    static synchronized void arabiWatcher() {
        if (!Desk.prefs.getBoolean("arabi_watch", false) || watcher != null) return;
        if (Desk.prefs.getLong("arabi_since", 0) == 0) Desk.prefs.put("arabi_since", System.currentTimeMillis() - 3600_000L);
        watcher = new Thread(() -> {
            while (Desk.prefs.getBoolean("arabi_watch", false)) {
                try { Thread.sleep(20000); if (!arabiNew().isEmpty()) arabiScan(false); } catch (Throwable ignored) { }
            }
            watcher = null;
        }, "arabi-watch");
        watcher.setDaemon(true); watcher.start();
    }

    // ================================================================== صفحات (هنداوي): المؤلفون والبحث داخل كتب مؤلف
    static JSONArray hwAuthors(String q) throws Exception {
        String h = Mcp.page("https://www.safahat.org/search/keyword/" + URLEncoder.encode(q, "UTF-8").replace("+", "%20") + "/", null);
        Matcher m = Pattern.compile("(?s)href=['\"](?:https://www\\.safahat\\.org)?/contributors/(\\d+)/['\"][^>]*>(.*?)</a>").matcher(h);
        LinkedHashMap<String, String[]> map = new LinkedHashMap<>();
        Map<String, Integer> cnt = new HashMap<>();
        String k = Arabic.indexForm(q);
        while (m.find()) { String id = m.group(1), name = htmlToText(m.group(2)).trim(); if (name.isEmpty() || name.length() > 80) continue; cnt.merge(id, 1, Integer::sum); map.putIfAbsent(id, new String[]{id, name}); }
        JSONArray out = new JSONArray();
        List<String[]> l = new ArrayList<>(map.values());
        l.sort((x, y) -> { int ax = allIn(Arabic.indexForm(x[1]), k) ? 0 : 1, ay = allIn(Arabic.indexForm(y[1]), k) ? 0 : 1; return ax != ay ? ax - ay : cnt.get(y[0]) - cnt.get(x[0]); });
        for (String[] a : l) out.put(new JSONObject().put("id", a[0]).put("name", a[1]).put("match", allIn(Arabic.indexForm(a[1]), k)));
        return out;
    }
    static List<String[]> hwAuthorBooks(String id) throws Exception {
        String h = hwGet("https://www.safahat.org/contributors/" + id + "/");
        Matcher m = Pattern.compile("(?s)href=['\"](?:https://www\\.safahat\\.org)?/books/(\\d+)/['\"][^>]*>(.*?)</a>").matcher(h);
        LinkedHashMap<String, String[]> map = new LinkedHashMap<>();
        while (m.find()) { String t = htmlToText(m.group(2)).trim(); if (t.isEmpty() || t.length() > 150) continue; map.putIfAbsent(m.group(1), new String[]{m.group(1), t}); }
        return new ArrayList<>(map.values());
    }
    static JSONObject hwInAuthor(String id, String q) throws Exception {
        List<String[]> books = hwAuthorBooks(id);
        JSONArray all = new JSONArray();
        int n = 0;
        java.util.concurrent.ExecutorService pool = java.util.concurrent.Executors.newFixedThreadPool(3);
        List<java.util.concurrent.Future<JSONObject>> fs = new ArrayList<>();
        for (String[] b : books) { if (n++ >= 25) break; fs.add(pool.submit(() -> hwInBook(b[0], q).put("book", b[0]).put("btitle", b[1]))); }
        List<JSONObject> l = new ArrayList<>();
        for (java.util.concurrent.Future<JSONObject> f : fs) {
            try { JSONObject r = f.get(); JSONArray h = r.getJSONArray("hits"); for (int i = 0; i < h.length(); i++) l.add(h.getJSONObject(i).put("book", r.getString("book")).put("btitle", r.getString("btitle"))); } catch (Exception ignored) { }
        }
        pool.shutdownNow();
        l.sort((a, b2) -> Integer.compare(b2.getInt("score"), a.getInt("score")));
        for (JSONObject o : l) all.put(o);
        return DeskApi.ok().put("books", Math.min(25, books.size())).put("total", books.size()).put("hits", all);
    }

    // ================================================================== الشاملة الذهبية: بحث حقيقي في نصوص كتبها (تُنزَّل EPUB وتُفتَّش)
    static final Map<String, Book> gsBooks = Collections.synchronizedMap(new LinkedHashMap<String, Book>(16, .75f, true) { protected boolean removeEldestEntry(Map.Entry<String, Book> e) { return size() > 30; } });
    static Book gsBook(String id) throws Exception {
        Book b = gsBooks.get(id);
        if (b != null) return b;
        File dir = new File(Desk.dataDir, "gs-cache"); dir.mkdirs();
        File f = new File(dir, id + ".epub");
        if (!f.isFile() || f.length() < 1000) {
            JSONObject d = new JSONObject(Mcp.page("https://api.goldenshamela.com/api/guest/book/" + id, null)).getJSONObject("data");
            String url = d.optString("fileurl", "");
            if (url.isEmpty() || "null".equals(url)) throw new Exception("لا ملف لهذا الكتاب على الذهبية" + (d.optString("booklink").isEmpty() ? "" : " (رابطه خارجي)"));
            File tmp = new File(dir, id + ".part");
            Mcp.download(url, tmp, null);
            f.delete(); tmp.renameTo(f);
        }
        List<Book> got = Importer.importFile(f, f.getName(), s -> { });
        if (got.isEmpty()) throw new Exception("تعذرت قراءة الكتاب");
        b = got.get(0);
        gsBooks.put(id, b);
        return b;
    }
    static JSONObject gsSearch(JSONObject b) throws Exception {
        JSONArray ids = b.getJSONArray("books");
        String q = b.optString("q");
        List<String> words = new ArrayList<>();
        for (String w : Arabic.indexForm(q).split(" ")) if (!w.isEmpty()) words.add(w);
        java.util.concurrent.ExecutorService pool = java.util.concurrent.Executors.newFixedThreadPool(3);
        List<java.util.concurrent.Future<List<JSONObject>>> fs = new ArrayList<>();
        JSONArray errors = new JSONArray();
        for (int i = 0; i < Math.min(15, ids.length()); i++) {
            JSONObject x = ids.getJSONObject(i);
            fs.add(pool.submit(() -> {
                List<JSONObject> hits = new ArrayList<>();
                try {
                    Book bk = gsBook(x.getString("id"));
                    for (int p = 0; p < bk.pages.size(); p++) {
                        Book.Page pg = bk.pages.get(p);
                        String t = pg.body + "\n" + pg.foot;
                        if (!allIn(Arabic.indexForm(t), String.join(" ", words))) continue;
                        String snip = t;
                        int at = Arabic.indexForm(t).indexOf(words.get(0));
                        if (at > 150) snip = "…" + t.substring(Math.max(0, Math.min(t.length() - 1, at - 120)));
                        hits.add(new JSONObject().put("book", x.getString("id")).put("title", x.optString("title", bk.title)).put("pno", p).put("label", pg.page == null || pg.page.isEmpty() ? String.valueOf(p + 1) : pg.page)
                                .put("snip", cut(snip.replace("\n", " "), 420)).put("score", DeskSmart.score(t, q)));
                        if (hits.size() >= 40) break;
                    }
                } catch (Exception e) { synchronized (errors) { errors.put(x.optString("title") + ": " + e.getMessage()); } }
                return hits;
            }));
        }
        List<JSONObject> l = new ArrayList<>();
        for (java.util.concurrent.Future<List<JSONObject>> f : fs) { try { l.addAll(f.get()); } catch (Exception ignored) { } }
        pool.shutdown();
        l.sort((a, c) -> Integer.compare(c.getInt("score"), a.getInt("score")));
        return DeskApi.ok().put("hits", new JSONArray(l)).put("searched", Math.min(15, ids.length())).put("errors", errors);
    }

    // ================================================================== التعرف الضوئي (Tesseract)
    static File tesseract() {
        String p = Desk.prefs.getString("tesseract", "");
        List<String> c = new ArrayList<>();
        if (!p.isEmpty()) c.add(p);
        String pf = System.getenv("ProgramFiles"), pf86 = System.getenv("ProgramFiles(x86)"), la = System.getenv("LOCALAPPDATA");
        if (pf != null) c.add(pf + "\\Tesseract-OCR\\tesseract.exe");
        if (pf86 != null) c.add(pf86 + "\\Tesseract-OCR\\tesseract.exe");
        if (la != null) { c.add(la + "\\Programs\\Tesseract-OCR\\tesseract.exe"); c.add(la + "\\Tesseract-OCR\\tesseract.exe"); }
        c.add("/usr/bin/tesseract"); c.add("/usr/local/bin/tesseract"); c.add("/opt/homebrew/bin/tesseract");
        String path = System.getenv("PATH");
        if (path != null) for (String d : path.split(File.pathSeparator)) { c.add(d + File.separator + "tesseract.exe"); c.add(d + File.separator + "tesseract"); }
        for (String s : c) { File f = new File(s); if (f.isFile()) return f; }
        return null;
    }
    static File tessdata() { return new File(Desk.dataDir, "tessdata"); }
    static boolean hasArabic(File tess) {
        if (new File(tessdata(), "ara.traineddata").isFile()) return true;
        if (tess == null) return false;
        File td = new File(tess.getParentFile(), "tessdata");
        return new File(td, "ara.traineddata").isFile() || new File("/usr/share/tesseract-ocr/5/tessdata/ara.traineddata").isFile() || new File("/usr/share/tesseract-ocr/4.00/tessdata/ara.traineddata").isFile();
    }
    static JSONObject ocrStatus() {
        File t = tesseract();
        return DeskApi.ok().put("tesseract", t == null ? "" : t.getAbsolutePath()).put("arabic", hasArabic(t)).put("own", new File(tessdata(), "ara.traineddata").isFile());
    }
    static JSONObject ocrPick() throws Exception {
        List<File> f = DeskNative.onEdt(o -> {
            java.awt.FileDialog d = new java.awt.FileDialog(o, "اختر tesseract.exe", java.awt.FileDialog.LOAD);
            d.setFile("tesseract.exe"); d.setVisible(true);
            return Arrays.asList(d.getFiles());
        });
        if (!f.isEmpty()) Desk.prefs.put("tesseract", f.get(0).getAbsolutePath());
        return ocrStatus();
    }
    /** ينزّل نموذج العربية الأدق (tessdata_best) إلى مجلد المكتبة */
    static long ocrLang() {
        DeskApi.Job j = new DeskApi.Job("ocr", "تنزيل نموذج العربية للتعرف الضوئي");
        DeskApi.importPool.submit(() -> {
            try {
                File d = tessdata(); d.mkdirs();
                File tmp = new File(d, "ara.part");
                Mcp.download("https://github.com/tesseract-ocr/tessdata_best/raw/main/ara.traineddata", tmp, (x, t) -> j.status = "تنزيل نموذج العربية — " + (x >> 20) + " م.ب");
                File out = new File(d, "ara.traineddata"); out.delete();
                if (!tmp.renameTo(out)) throw new Exception("تعذر حفظ النموذج");
                j.item(new JSONObject().put("file", "ara.traineddata").put("note", "حُفظ نموذج العربية"));
            } catch (Throwable e) { j.item(new JSONObject().put("file", "ara.traineddata").put("error", String.valueOf(e.getMessage()))); }
            j.status = "انتهى"; j.done();
        });
        return j.id;
    }

    static final Pattern PNUM = Pattern.compile("^[\\s\\-–—(\\[]*[0-9٠-٩]{1,4}[\\s\\-–—)\\]]*$");

    /**
     * يستورد كتابًا مصوّرًا (PDF) بالتعرف الضوئي: صفحة بصفحة، ثم حذف الرؤوس المتكررة وأرقام الصفحات،
     * والحواشي حسب اختيارك (فصلها، أو تركها، أو حذفها)، والفهرس (آلي أو بلا فهرس)، إلى القسم الذي تختاره.
     */
    static long ocrImport(JSONObject b) throws Exception {
        List<File> files = new ArrayList<>();
        JSONArray paths = b.optJSONArray("paths");
        if (paths != null) for (int i = 0; i < paths.length(); i++) files.add(new File(paths.getString(i)));
        if (b.has("pdf")) files.add(new File(new File(Desk.dataDir, "pdf"), new File(b.getString("pdf")).getName()));
        if (files.isEmpty()) files.addAll(DeskNative.onEdt(o -> {
            java.awt.FileDialog d = new java.awt.FileDialog(o, "اختر كتبًا مصوّرة (PDF أو صور)", java.awt.FileDialog.LOAD);
            d.setMultipleMode(true); d.setFile("*.pdf;*.png;*.jpg;*.jpeg;*.tif;*.tiff"); d.setVisible(true);
            return Arrays.asList(d.getFiles());
        }));
        if (files.isEmpty()) return -1;
        File tess = tesseract();
        if (tess == null) throw new Exception("لم أجد برنامج Tesseract على حاسوبك: ثبّته أولًا (الزر في نافذة التعرف الضوئي)، أو حدد مكان tesseract.exe");
        long cat = DeskApi.resolveCat(b);
        String footMode = b.optString("foot", "move"); // move | keep | remove
        boolean autoToc = b.optBoolean("toc", true), text = b.optBoolean("textLayer", true), clean = b.optBoolean("clean", true);
        int dpi = Math.max(150, Math.min(400, b.optInt("dpi", 300)));
        DeskApi.Job j = new DeskApi.Job("import", "تعرف ضوئي: " + files.size() + " ملف");
        DeskApi.importPool.submit(() -> {
            int n = 0;
            for (File f : files) {
                if (j.cancel) break;
                n++;
                String name = f.getName().replaceFirst("\\.[^.]+$", "");
                String head = (files.size() > 1 ? n + " من " + files.size() + " • " : "") + name + " — ";
                JSONObject it = new JSONObject().put("file", f.getName());
                try {
                    List<String> pages = Ocr.pages(f, tess, hasArabic(tess) && new File(tessdata(), "ara.traineddata").isFile() ? tessdata() : null, dpi, text, j, head);
                    Book bk = new Book();
                    bk.title = b.optString("title").isEmpty() || files.size() > 1 ? name : b.optString("title");
                    bk.author = b.optString("author"); bk.format = "ocr";
                    bk.info = "استُورد بالتعرف الضوئي من: " + f.getName();
                    List<String> tops = new ArrayList<>();
                    for (String s : pages) tops.add(s);
                    java.util.Set<String> rep = Cleaner.repeatedEdges(tops);
                    for (int i = 0; i < pages.size(); i++) {
                        String s = pages.get(i);
                        // رقم الصفحة في أول السطر أو آخره
                        List<String> ls = new ArrayList<>(Arrays.asList(s.split("\n")));
                        String printed = String.valueOf(i + 1);
                        for (int k : new int[]{0, ls.size() - 1}) if (k >= 0 && k < ls.size() && PNUM.matcher(ls.get(k)).matches()) { printed = String.valueOf(pageNum(ls.get(k), i)); ls.set(k, ""); }
                        s = String.join("\n", ls);
                        if (!rep.isEmpty()) { Cleaner.Options o = new Cleaner.Options(); o.headers = true; s = Cleaner.clean(s, o, rep); }
                        if (clean) s = cleanText(s);
                        String body = s, ft = "";
                        if (!footMode.equals("keep")) {
                            FootDetect.SplitAll sa = FootDetect.splitAll(s, "");
                            if (sa.blocks > 0) { body = footMode.equals("remove") ? FootDetect.removeRefs(sa.body) : sa.body; ft = footMode.equals("remove") ? "" : FootDetect.format(sa.foot); }
                        }
                        bk.addPage("", printed, body, ft);
                    }
                    if (autoToc) { bk.toc.clear(); Importer.autoToc(bk); }
                    Importer.finish(bk);
                    long c = cat >= 0 ? cat : Desk.db.pendingCat();
                    long id = Desk.db.insertBook(bk, c, s -> j.status = head + s);
                    it.put("books", new JSONArray().put(new JSONObject().put("id", id).put("title", bk.title).put("author", bk.author).put("pages", bk.pages.size()).put("toc", bk.toc.size()).put("tocKind", bk.tocKind).put("fmt", "ocr")));
                } catch (Throwable e) { it.put("error", e.getMessage() == null ? e.toString() : e.getMessage()); }
                j.item(it);
            }
            j.status = j.cancel ? "أُوقف" : "انتهى"; j.done();
        });
        return j.id;
    }

    // ================================================================== الأغلفة
    static File coverFile(long id) { File d = new File(Desk.dataDir, "covers"); d.mkdirs(); return new File(d, id + ".jpg"); }

    /** يبحث عن غلاف لكل كتاب في أرشيف الإنترنت وGoogle Books، ويعيد المرشحين للموافقة قبل الإلصاق */
    static JSONObject coversFind(JSONObject b) throws Exception {
        JSONArray ids = b.getJSONArray("books");
        JSONArray out = new JSONArray();
        java.util.concurrent.ExecutorService pool = java.util.concurrent.Executors.newFixedThreadPool(4);
        List<java.util.concurrent.Future<JSONObject>> fs = new ArrayList<>();
        for (int i = 0; i < Math.min(ids.length(), 60); i++) {
            long id = ids.getLong(i);
            fs.add(pool.submit(() -> {
                DeskDb.BookRow r = Desk.db.book(id);
                JSONObject o = new JSONObject().put("book", id).put("title", r == null ? "" : r.title).put("author", r == null ? "" : r.author);
                JSONArray cands = new JSONArray();
                if (r != null) {
                    String t = r.title.replaceAll("[\\(\\)\\[\\]«»\"']", " ").replaceAll("\\s+", " ").trim();
                    if (t.length() > 60) t = t.substring(0, 60);
                    try {
                        String qq = "title:(" + t + ")" + (r.author == null || r.author.isEmpty() ? "" : " AND creator:(" + r.author.split("[\\s(]")[0] + ")") + " AND mediatype:texts";
                        String u = "https://archive.org/advancedsearch.php?q=" + URLEncoder.encode(qq, "UTF-8") + "&fl%5B%5D=identifier&fl%5B%5D=title&rows=4&output=json";
                        JSONArray docs = new JSONObject(Mcp.page(u, null)).getJSONObject("response").optJSONArray("docs");
                        if ((docs == null || docs.length() == 0) && r.author != null && !r.author.isEmpty()) {
                            u = "https://archive.org/advancedsearch.php?q=" + URLEncoder.encode("title:(" + t + ") AND mediatype:texts", "UTF-8") + "&fl%5B%5D=identifier&fl%5B%5D=title&rows=4&output=json";
                            docs = new JSONObject(Mcp.page(u, null)).getJSONObject("response").optJSONArray("docs");
                        }
                        if (docs != null) for (int k = 0; k < docs.length(); k++) { JSONObject d = docs.getJSONObject(k); cands.put(new JSONObject().put("src", "أرشيف الإنترنت").put("label", d.optString("title")).put("img", "https://archive.org/services/img/" + d.optString("identifier"))); }
                    } catch (Exception ignored) { }
                    try {
                        String u = "https://www.googleapis.com/books/v1/volumes?maxResults=4&q=" + URLEncoder.encode("intitle:" + t + (r.author == null || r.author.isEmpty() ? "" : " inauthor:" + r.author.split("[\\s(]")[0]), "UTF-8");
                        JSONArray items = new JSONObject(Mcp.page(u, null)).optJSONArray("items");
                        if (items != null) for (int k = 0; k < items.length(); k++) {
                            JSONObject vi = items.getJSONObject(k).optJSONObject("volumeInfo");
                            JSONObject im = vi == null ? null : vi.optJSONObject("imageLinks");
                            if (im != null) cands.put(new JSONObject().put("src", "Google Books").put("label", vi.optString("title")).put("img", im.optString("thumbnail", im.optString("smallThumbnail")).replace("http://", "https://").replace("&edge=curl", "")));
                        }
                    } catch (Exception ignored) { }
                }
                return o.put("cands", cands);
            }));
        }
        for (java.util.concurrent.Future<JSONObject> f : fs) { try { out.put(f.get()); } catch (Exception ignored) { } }
        pool.shutdown();
        return DeskApi.ok().put("items", out);
    }

    static JSONObject coversApply(JSONObject b) {
        JSONArray a = b.getJSONArray("items");
        int ok = 0; JSONArray errs = new JSONArray();
        for (int i = 0; i < a.length(); i++) {
            JSONObject x = a.getJSONObject(i);
            try {
                File tmp = new File(Desk.dataDir, "cover.tmp");
                Mcp.download(x.getString("img"), tmp, null);
                if (tmp.length() < 1500) throw new Exception("صورة فارغة");
                toJpg(tmp, coverFile(x.getLong("book")));
                tmp.delete(); ok++;
            } catch (Exception e) { errs.put(x.optLong("book") + ": " + e.getMessage()); }
        }
        return DeskApi.ok().put("done", ok).put("errors", errs);
    }

    static void toJpg(File in, File out) throws Exception {
        java.awt.image.BufferedImage img = javax.imageio.ImageIO.read(in);
        if (img == null) throw new Exception("ليست صورة");
        int w = img.getWidth(), h = img.getHeight();
        double s = Math.min(1.0, 600.0 / Math.max(w, h));
        java.awt.image.BufferedImage o = new java.awt.image.BufferedImage(Math.max(1, (int) (w * s)), Math.max(1, (int) (h * s)), java.awt.image.BufferedImage.TYPE_INT_RGB);
        java.awt.Graphics2D g = o.createGraphics();
        g.setRenderingHint(java.awt.RenderingHints.KEY_INTERPOLATION, java.awt.RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        g.drawImage(img, 0, 0, o.getWidth(), o.getHeight(), null); g.dispose();
        javax.imageio.ImageIO.write(o, "jpg", out);
    }

    static JSONObject coverPick(long id) throws Exception {
        List<File> f = DeskNative.onEdt(o -> {
            java.awt.FileDialog d = new java.awt.FileDialog(o, "اختر صورة الغلاف", java.awt.FileDialog.LOAD);
            d.setFile("*.jpg;*.jpeg;*.png;*.webp;*.bmp;*.gif"); d.setVisible(true);
            return Arrays.asList(d.getFiles());
        });
        if (f.isEmpty()) return DeskApi.ok().put("set", false);
        toJpg(f.get(0), coverFile(id));
        return DeskApi.ok().put("set", true);
    }

    // ================================================================== البحث الدلالي بالذكاء الاصطناعي
    static JSONObject aiExpand(String q) throws Exception {
        if (q.trim().isEmpty()) throw new Exception("اكتب ما تبحث عنه");
        String sys = "أنت خبير في التراث العربي والإسلامي وفي البحث في الكتب. يعطيك المستخدم وصفًا أو سؤالًا عمّا يبحث عنه. "
                + "اقترح الكلمات والعبارات العربية التي يُرجَّح أن ترد بها هذه المسألة في نصوص الكتب نفسها (مرادفات، ومصطلحات العلماء، وصيغ قديمة، وأسماء الأعلام والكتب المتصلة). "
                + "أجب بـ JSON فقط بهذا الشكل: {\"terms\":[\"…\"],\"phrases\":[\"…\"],\"note\":\"سطر يشرح ما فهمته\"}. حتى 12 كلمة و6 عبارات قصيرة (2–4 كلمات)، بلا تشكيل.";
        String r = Ai.chat(Desk.prefs, sys, q, 500);
        Matcher m = Pattern.compile("(?s)\\{.*\\}").matcher(r);
        if (!m.find()) throw new Exception("لم يفهم النموذج الطلب؛ أعد الصياغة");
        JSONObject o = new JSONObject(m.group());
        return DeskApi.ok().put("terms", o.optJSONArray("terms") == null ? new JSONArray() : o.optJSONArray("terms"))
                .put("phrases", o.optJSONArray("phrases") == null ? new JSONArray() : o.optJSONArray("phrases")).put("note", o.optString("note"));
    }

    // ================================================================== فهارس تراث (كل كتب الشاملة: المؤلفون بوفياتهم والأقسام)
    static final class TB { int id, author, cat, pages; String name; boolean pdf; }
    static final class TA { int id, death; String name, key; }
    static final Map<Integer, TB> tBooks = new LinkedHashMap<>();
    static final Map<Integer, TA> tAuthors = new LinkedHashMap<>();
    static final Map<Integer, String> tCatsM = new LinkedHashMap<>();

    static synchronized void turathMeta() throws Exception {
        if (!tBooks.isEmpty()) return;
        if (ShamelaWs.dir == null) { ShamelaWs.dir = Desk.dataDir; ShamelaWs.ready(); } // فهرس الموقع الرسمي يُجهَّز في الخلفية
        File f = new File(Desk.dataDir, "turath-data-v3.json");
        if (!f.exists() || System.currentTimeMillis() - f.lastModified() > 7L * 86400000L || f.length() < 100000) {
            File tmp = new File(Desk.dataDir, "td.part");
            try { Mcp.download("https://files.turath.io/data-v3.json", tmp, null); if (tmp.length() > 100000) { f.delete(); tmp.renameTo(f); } }
            catch (Exception e) { if (!f.exists()) throw e; }
        }
        JSONObject d = new JSONObject(new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8));
        JSONObject cats = d.getJSONObject("cats"), aus = d.getJSONObject("authors"), bks = d.getJSONObject("books");
        for (String k : cats.keySet()) { JSONObject c = cats.getJSONObject(k); tCatsM.put(c.getInt("id"), c.optString("name")); }
        for (String k : aus.keySet()) { JSONObject a = aus.getJSONObject(k); TA t = new TA(); t.id = a.getInt("id"); t.name = a.optString("name"); t.death = a.optInt("death", 0); t.key = Arabic.indexForm(t.name); tAuthors.put(t.id, t); }
        for (String k : bks.keySet()) { JSONObject b = bks.getJSONObject(k); TB t = new TB(); t.id = b.getInt("id"); t.name = b.optString("name"); t.author = b.optInt("author_id"); t.cat = b.optInt("cat_id"); t.pages = b.optInt("page_count"); t.pdf = b.optBoolean("has_pdf"); tBooks.put(t.id, t); }
    }
    static String aLine(int id) { TA a = tAuthors.get(id); return a == null ? "" : a.name + (a.death > 0 && a.death < 2000 ? " (ت " + a.death + " هـ)" : ""); }
    static boolean allIn(String hay, String k) { for (String w : k.split(" ")) if (!w.isEmpty() && !hay.contains(w)) return false; return true; }

    static JSONArray tAuthors(String q) throws Exception {
        turathMeta();
        String k = Arabic.indexForm(q);
        Map<Integer, Integer> cnt = new HashMap<>();
        for (TB b : tBooks.values()) cnt.merge(b.author, 1, Integer::sum);
        List<TA> l = new ArrayList<>();
        for (TA a : tAuthors.values()) if (allIn(a.key, k)) l.add(a);
        l.sort((x, y) -> Integer.compare(cnt.getOrDefault(y.id, 0), cnt.getOrDefault(x.id, 0)));
        JSONArray out = new JSONArray();
        for (TA a : l.subList(0, Math.min(120, l.size()))) out.put(new JSONObject().put("id", a.id).put("name", a.name).put("death", a.death).put("line", aLine(a.id)).put("books", cnt.getOrDefault(a.id, 0)));
        return out;
    }
    static JSONArray tCats() throws Exception {
        turathMeta();
        Map<Integer, Integer> cnt = new HashMap<>();
        for (TB b : tBooks.values()) cnt.merge(b.cat, 1, Integer::sum);
        JSONArray out = new JSONArray();
        for (Map.Entry<Integer, String> e : tCatsM.entrySet()) out.put(new JSONObject().put("id", e.getKey()).put("name", e.getValue()).put("books", cnt.getOrDefault(e.getKey(), 0)));
        return out;
    }
    static JSONArray tBooks(Map<String, String> q) throws Exception {
        turathMeta();
        String k = Arabic.indexForm(q.getOrDefault("q", ""));
        int cat = Integer.parseInt(q.getOrDefault("cat", "0")), au = Integer.parseInt(q.getOrDefault("author", "0"));
        boolean byAuthor = "1".equals(q.get("byAuthor"));
        JSONArray out = new JSONArray();
        for (TB b : tBooks.values()) {
            if (cat > 0 && b.cat != cat) continue;
            if (au > 0 && b.author != au) continue;
            if (!k.isEmpty()) { TA a = tAuthors.get(b.author); String hay = byAuthor ? (a == null ? "" : a.key) : Arabic.indexForm(b.name); if (!allIn(hay, k)) continue; }
            out.put(new JSONObject().put("id", b.id).put("name", b.name).put("author", aLine(b.author)).put("authorId", b.author).put("cat", tCatsM.getOrDefault(b.cat, "")).put("pages", b.pages).put("pdf", b.pdf));
            if (out.length() >= 300) break;
        }
        // فهرس تراث المحلي ينقصه بعض كتب الشاملة: نكمل من فهرس الشاملة الكامل، والكتاب يُنزَّل من تراث برقمه نفسه
        if ((!k.isEmpty() || au > 0) && out.length() < 300) {
            try {
                java.util.Set<Integer> have = new java.util.HashSet<>();
                for (int i = 0; i < out.length(); i++) have.add(out.getJSONObject(i).getInt("id"));
                TA a = au > 0 ? tAuthors.get(au) : null;
                String query = a != null ? a.name : q.getOrDefault("q", "");
                JSONArray r = Researcher.shamelaFind(query, a != null || byAuthor);
                System.err.println("shamela catalogue fallback for «" + query + "»: " + r.length() + " results; raw: " + Researcher.lastShamela.replace('\n', ' '));
                for (int i = 0; i < r.length(); i++) {
                    JSONObject x = r.getJSONObject(i);
                    int id = x.optInt("book_id", x.optInt("id"));
                    if (id <= 0 || !have.add(id)) continue;
                    String an = x.optString("author_name", x.optString("author"));
                    if (a != null && !allIn(Arabic.indexForm(an), a.key)) continue; // كتب هذا المؤلف وحده
                    if (cat > 0 && x.optInt("cat_id") != cat && !x.optString("category").equals(tCatsM.getOrDefault(cat, ""))) continue;
                    out.put(new JSONObject().put("id", id).put("name", x.optString("book_name", x.optString("name"))).put("author", an).put("authorId", au)
                            .put("cat", x.optString("category")).put("pages", 0).put("pdf", false).put("via", "shamela"));
                }
            } catch (Exception e) { System.err.println("shamela catalogue fallback: " + e); }
        }
        return out;
    }

    // ================================================================== استيراد كتاب من تراث (= كتب الشاملة كاملة بفهرسها)
    static long importTurath(JSONObject b) {
        int id = b.getInt("id");
        String title = b.optString("title"), author = b.optString("author"), via = b.optString("via", "تراث");
        long cat = DeskApi.resolveCat(b);
        DeskApi.Job j = new DeskApi.Job("import", via + ": " + title);
        DeskApi.importPool.submit(() -> {
            JSONObject it = new JSONObject().put("file", via + ": " + title);
            try {
                j.status = "تنزيل " + title + "…";
                String js = Mcp.page("https://files.turath.io/books-v3/" + id + ".json", null);
                JSONObject d = new JSONObject(js);
                Book bk = new Book(); bk.format = "turath";
                JSONArray pg = d.optJSONArray("pages");
                java.util.Set<String> vols = new java.util.HashSet<>();
                if (pg != null) for (int i = 0; i < pg.length(); i++) vols.add(pg.getJSONObject(i).optString("vol"));
                boolean one = vols.size() <= 1;
                if (pg != null) for (int i = 0; i < pg.length(); i++) {
                    JSONObject p = pg.getJSONObject(i);
                    String[] bf = turathText(p.optString("text"));
                    String vol = p.optString("vol");
                    bk.addPage(one || vol.equals("0") ? "" : vol, p.optString("page"), bf[0], bf[1]);
                }
                JSONObject meta = d.optJSONObject("\u064B");
                if (meta != null) { bk.title = meta.optString("\u064D", title); bk.info = meta.optString("\u0651"); }
                if (bk.title == null || bk.title.isEmpty()) bk.title = title;
                JSONObject idx = d.optJSONObject("\u0659");
                JSONArray hs = idx == null ? null : idx.optJSONArray("\u065B");
                if (hs != null) for (int i = 0; i < hs.length(); i++) {
                    JSONObject h = hs.getJSONObject(i);
                    int p = Math.max(1, h.optInt("page", 1)) - 1;
                    if (p < bk.pages.size()) bk.toc.add(new Book.Toc(p, Math.max(1, h.optInt("level", 1)), h.optString("title")));
                }
                bk.author = author;
                bk.info = (bk.info == null ? "" : bk.info + "\n") + "المصدر: " + via + "\nhttps://app.turath.io/book/" + id;
                bk.source = "shamela:" + id + ":";
                Importer.finish(bk);
                long c = cat >= 0 ? cat : Desk.db.pendingCat();
                long nid = Desk.db.insertBook(bk, c, s -> j.status = title + " — " + s);
                it.put("books", new JSONArray().put(new JSONObject().put("id", nid).put("title", bk.title).put("author", bk.author).put("pages", bk.pages.size()).put("toc", bk.toc.size()).put("tocKind", bk.tocKind).put("fmt", "turath")));
            } catch (Throwable e) { it.put("error", e.getMessage() == null ? e.toString() : e.getMessage()); }
            j.item(it); j.status = "انتهى"; j.done();
        });
        return j.id;
    }

    static String[] turathText(String html) {
        String s = (html == null ? "" : html).replace("\r", "");
        s = s.replaceAll("(?is)<span[^>]*data-type=[\"']title[\"'][^>]*>(.*?)</span>", "\n$1\n");
        String t = htmlToText(s);
        String body = t, foot = "";
        Matcher m = Pattern.compile("\n\\s*_{5,}\\s*\n").matcher(t);
        if (m.find()) { body = t.substring(0, m.start()).trim(); foot = t.substring(m.end()).trim(); }
        return new String[]{body, foot};
    }
    static String htmlToText(String h) {
        if (h == null || h.isEmpty()) return "";
        String s = h.replaceAll("(?i)<br\\s*/?>", "\n").replaceAll("(?i)</p>", "\n").replaceAll("(?i)</(div|h[1-6]|li)>", "\n").replaceAll("(?s)<[^>]+>", "");
        s = s.replace("&nbsp;", " ").replace("&quot;", "\"").replace("&#39;", "'").replace("&lt;", "<").replace("&gt;", ">").replace("&amp;", "&");
        Matcher m = Pattern.compile("&#(\\d+);").matcher(s);
        StringBuffer sb = new StringBuffer();
        while (m.find()) m.appendReplacement(sb, Matcher.quoteReplacement(new String(Character.toChars(Integer.parseInt(m.group(1))))));
        m.appendTail(sb);
        return sb.toString().replaceAll("[ \\t]+\n", "\n").replaceAll("\n{3,}", "\n\n").trim();
    }

    // ================================================================== جامع الكتب الإسلامية (ketabonline)
    static final String KT = "https://backend.ketabonline.com/api/v2";
    static final Map<String, List<Integer>> ktIds = new ConcurrentHashMap<>();
    static List<Integer> ketabIds(String book) throws Exception {
        List<Integer> l = ktIds.get(book);
        if (l != null) return l;
        l = new ArrayList<>();
        JSONArray a = new JSONObject(Mcp.page(KT + "/books/" + book + "/pages", null)).optJSONArray("data");
        if (a != null) for (int i = 0; i < a.length(); i++) l.add(a.optInt(i));
        ktIds.put(book, l);
        return l;
    }
    static String[] ketabText(String html) {
        String s = html == null ? "" : html;
        s = s.replaceAll("(?s)<a [^>]*class=\"g-copy\"[^>]*>.*?</a>", "");
        String foot = "";
        Matcher fm = Pattern.compile("(?is)<(div|p|span)[^>]*class=\"[^\"]*(footnote|hamesh|g-note|notes)[^\"]*\"[^>]*>(.*?)</\\1>").matcher(s);
        StringBuilder fb = new StringBuilder();
        while (fm.find()) fb.append(fm.group(3)).append("<br>");
        if (fb.length() > 0) { foot = htmlToText(fb.toString()); s = fm.replaceAll(""); }
        String body = htmlToText(s.replaceAll("(?i)</p>\\s*<p", "</p>\n<p"));
        if (foot.isEmpty()) { Matcher m = Pattern.compile("\n\\s*_{5,}\\s*\n").matcher(body); if (m.find()) { foot = body.substring(m.end()).trim(); body = body.substring(0, m.start()).trim(); } }
        return new String[]{body, foot};
    }
    static void flatIndex(JSONArray a, List<Object[]> out) {
        if (a == null) return;
        for (int i = 0; i < a.length(); i++) {
            JSONObject x = a.optJSONObject(i);
            if (x == null) continue;
            out.add(new Object[]{x.optString("title"), Math.max(1, x.optInt("title_level", 1)), x.optInt("page_id")});
            flatIndex(x.optJSONArray("children"), out);
        }
    }
    static long importKetab(JSONObject b) {
        long id = b.getLong("id");
        String title0 = b.optString("title");
        long cat = DeskApi.resolveCat(b);
        DeskApi.Job j = new DeskApi.Job("import", "جامع الكتب: " + title0);
        DeskApi.importPool.submit(() -> {
            JSONObject it = new JSONObject().put("file", "جامع الكتب الإسلامية: " + title0);
            java.util.concurrent.ExecutorService pool = java.util.concurrent.Executors.newFixedThreadPool(6);
            try {
                JSONObject info = new JSONObject(Mcp.page(KT + "/books/" + id, null)).getJSONObject("data");
                String title = info.optString("title", title0).replaceAll("<[^>]+>", "").trim();
                JSONArray aus = info.optJSONArray("authors");
                String author = aus != null && aus.length() > 0 && aus.optJSONObject(0) != null ? aus.optJSONObject(0).optString("name") : b.optString("author");
                List<Integer> ids = ketabIds(String.valueOf(id));
                if (ids.isEmpty()) throw new Exception("لا صفحات نصية لهذا الكتاب");
                String[][] pg = new String[ids.size()][];
                java.util.concurrent.atomic.AtomicInteger done = new java.util.concurrent.atomic.AtomicInteger();
                List<java.util.concurrent.Future<?>> fs = new ArrayList<>();
                for (int i = 0; i < ids.size(); i++) {
                    final int k = i;
                    fs.add(pool.submit(() -> {
                        Exception last = null;
                        for (int t = 0; t < 3 && !j.cancel; t++) {
                            try {
                                JSONObject x = new JSONObject(Mcp.page(KT + "/books/" + id + "/pages/" + ids.get(k), null));
                                String[] bf = ketabText(x.optString("content"));
                                JSONObject pt = x.optJSONObject("part");
                                pg[k] = new String[]{pt == null ? "" : pt.optString("name"), String.valueOf(x.optInt("page")), bf[0], bf[1]};
                                int n = done.incrementAndGet();
                                if (n % 10 == 0) j.status = title + " — الصفحات " + n + " من " + ids.size();
                                return null;
                            } catch (Exception e) { last = e; Thread.sleep(800); }
                        }
                        if (last != null) throw last;
                        return null;
                    }));
                }
                for (java.util.concurrent.Future<?> f : fs) f.get();
                if (j.cancel) throw new Exception("أُلغي الاستيراد");
                Book bk = new Book(); bk.format = "ketab"; bk.title = title; bk.author = author;
                bk.info = info.optString("description").replace("\r", "").trim() + "\nالمصدر: جامع الكتب الإسلامية\nhttps://ketabonline.com/ar/books/" + id;
                bk.source = "ketab:" + id + ":";
                java.util.Set<String> parts = new java.util.HashSet<>();
                for (String[] p : pg) parts.add(p[0]);
                boolean one = parts.size() <= 1;
                Map<Integer, Integer> order = new HashMap<>();
                for (int i = 0; i < pg.length; i++) { bk.addPage(one ? "" : pg[i][0], pg[i][1], pg[i][2], pg[i][3]); order.put(ids.get(i), i); }
                try {
                    List<Object[]> heads = new ArrayList<>();
                    flatIndex(new JSONObject(Mcp.page(KT + "/books/" + id + "/index", null)).optJSONArray("data"), heads);
                    for (Object[] h : heads) { Integer o = order.get((Integer) h[2]); String t = ((String) h[0]).replaceAll("<[^>]+>", "").trim(); if (o != null && !t.isEmpty()) bk.toc.add(new Book.Toc(o, (Integer) h[1], t)); }
                } catch (Exception ignored) { }
                Importer.finish(bk);
                long c = cat >= 0 ? cat : Desk.db.pendingCat();
                long nid = Desk.db.insertBook(bk, c, s -> j.status = title + " — " + s);
                it.put("books", new JSONArray().put(new JSONObject().put("id", nid).put("title", bk.title).put("author", bk.author).put("pages", bk.pages.size()).put("toc", bk.toc.size()).put("tocKind", bk.tocKind).put("fmt", "ketab")));
            } catch (Throwable e) { it.put("error", e.getMessage() == null ? e.toString() : e.getMessage()); }
            pool.shutdownNow();
            j.item(it); j.status = "انتهى"; j.done();
        });
        return j.id;
    }

    // ================================================================== صفحة من مصدر خارجي (للقراءة داخل البرنامج)
    static JSONObject xpage(Map<String, String> q) throws Exception {
        String src = q.getOrDefault("src", "tr"), book = q.get("book"), page = q.get("page");
        JSONObject o = DeskApi.ok();
        if (src.equals("tr") || src.equals("sh") || src.equals("gs")) {
            JSONObject j = new JSONObject(Mcp.page("https://api.turath.io/page?book_id=" + book + "&pg=" + page, null));
            JSONObject meta = new JSONObject(j.optString("meta", "{}"));
            String[] bf = turathText(j.optString("text"));
            int p = Integer.parseInt(page);
            o.put("body", bf[0]).put("foot", bf[1]).put("loc", (meta.optString("vol").isEmpty() || meta.optString("vol").equals("0") ? "" : "ج " + meta.optString("vol") + "، ") + "ص " + meta.optString("page"))
                    .put("next", String.valueOf(p + 1)).put("prev", p > 1 ? String.valueOf(p - 1) : "").put("title", meta.optString("book_name"))
                    .put("url", src.equals("sh") ? "https://shamela.ws/book/" + book + "/" + page : "https://app.turath.io/book/" + book + "?page=" + page);
        } else if (src.equals("kt")) {
            List<Integer> ids = ketabIds(book);
            JSONObject j = new JSONObject(Mcp.page(KT + "/books/" + book + "/pages/" + page, null));
            String[] bf = ketabText(j.optString("content"));
            JSONObject pt = j.optJSONObject("part");
            String pn = pt == null ? "" : pt.optString("name");
            int at = ids.indexOf(Integer.parseInt(page));
            JSONObject bk = j.optJSONObject("book");
            o.put("body", bf[0]).put("foot", bf[1]).put("loc", (!pn.isEmpty() && !pn.equals("1") ? "ج " + pn + "، " : "") + "ص " + j.optInt("page"))
                    .put("next", at >= 0 && at + 1 < ids.size() ? String.valueOf(ids.get(at + 1)) : "").put("prev", at > 0 ? String.valueOf(ids.get(at - 1)) : "")
                    .put("url", "https://ketabonline.com/ar/books/" + book + "/read?page=" + page).put("title", bk == null ? "" : bk.optString("title"));
        } else if (src.equals("aj")) {
            String[] fp = page.split(":");
            JSONObject j = Mcp.call(Mcp.ALJAM3, "get_page", new JSONObject().put("file_id", Long.parseLong(fp[0])).put("page_number", Integer.parseInt(fp[1])).put("max_chars", 12000));
            JSONObject pg = j.optJSONObject("page") != null ? j.optJSONObject("page") : new JSONObject();
            JSONObject tx = j.optJSONObject("text");
            JSONObject nav = j.optJSONObject("navigation");
            int nx = nav == null ? 0 : nav.optInt("next_page_number", 0), pv = nav == null ? 0 : nav.optInt("previous_page_number", 0);
            JSONObject bk = pg.optJSONObject("book");
            o.put("body", tx != null ? tx.optString("content").replace("\r\n", "\n") : "").put("foot", "").put("loc", "صفحة " + fp[1])
                    .put("next", nx > 0 ? fp[0] + ":" + nx : "").put("prev", pv > 0 ? fp[0] + ":" + pv : "").put("url", pg.optString("url")).put("title", bk == null ? "" : bk.optString("title"));
        } else if (src.equals("gsx")) { // الذهبية: صفحة من EPUB المنزَّل
            Book bk = gsBook(book);
            int p = Math.max(0, Math.min(bk.pages.size() - 1, Integer.parseInt(page)));
            Book.Page pg = bk.pages.get(p);
            o.put("body", pg.body).put("foot", pg.foot).put("loc", "ص " + (pg.page == null || pg.page.isEmpty() ? String.valueOf(p + 1) : pg.page)).put("title", bk.title)
                    .put("next", p + 1 < bk.pages.size() ? String.valueOf(p + 1) : "").put("prev", p > 0 ? String.valueOf(p - 1) : "").put("url", "https://goldenshamela.com/book/" + book);
        } else if (src.equals("hw")) { // صفحات (هنداوي): فصل من كتاب
            String u = "https://www.safahat.org/books/" + book + "/" + page + "/";
            String h = Mcp.page(u, null);
            String title = re(h, "(?s)<title>(.*?)</title>").replaceAll("\\s*[|–-].*$", "").trim();
            String main = re(h, "(?is)<(?:article|main)[^>]*>(.*?)</(?:article|main)>");
            if (main.isEmpty()) main = h;
            main = main.replaceAll("(?is)<(script|style|nav|header|footer)[^>]*>.*?</\\1>", "");
            int p = Integer.parseInt(page);
            o.put("body", htmlToText(main)).put("foot", "").put("loc", "الفصل " + p).put("next", String.valueOf(p + 1)).put("prev", p > 1 ? String.valueOf(p - 1) : "").put("url", u).put("title", title);
        }
        return o;
    }
    static String re(String s, String r) { Matcher m = Pattern.compile(r).matcher(s); return m.find() ? (m.groupCount() > 0 ? m.group(1) : m.group()) : ""; }

    /** البحث في مضمون كتاب من «صفحات» (هنداوي): يُجلب فهرس الكتاب وفصوله، وتُعاد المواضع بسياقها ورابط فصلها */
    static final Map<String, String> hwCache = Collections.synchronizedMap(new LinkedHashMap<String, String>(64, .75f, true) { protected boolean removeEldestEntry(Map.Entry<String, String> e) { return size() > 400; } });
    static String hwGet(String u) throws Exception { String h = hwCache.get(u); if (h == null) { h = Mcp.page(u, null); hwCache.put(u, h); } return h; }
    static JSONObject hwInBook(String id, String q) throws Exception {
        String h = hwGet("https://www.safahat.org/books/" + id + "/");
        Matcher m = Pattern.compile("href=['\"](?:https://www\\.safahat\\.org)?/books/" + id + "/(\\d+)/['\"][^>]*>(.*?)</a>").matcher(h);
        LinkedHashMap<Integer, String> ch = new LinkedHashMap<>();
        while (m.find()) ch.putIfAbsent(Integer.parseInt(m.group(1)), htmlToText(m.group(2)));
        if (ch.isEmpty()) for (int i = 1; i <= 40; i++) ch.put(i, "الفصل " + i);
        List<String> words = new ArrayList<>();
        for (String w : Arabic.indexForm(q).split(" ")) if (!w.isEmpty()) words.add(w);
        JSONArray hits = new JSONArray();
        java.util.concurrent.ExecutorService pool = java.util.concurrent.Executors.newFixedThreadPool(4);
        Map<Integer, java.util.concurrent.Future<String>> fs = new LinkedHashMap<>();
        for (int c : ch.keySet()) fs.put(c, pool.submit(() -> {
            try {
                String h2 = hwGet("https://www.safahat.org/books/" + id + "/" + c + "/");
                String main = re(h2, "(?is)<(?:article|main)[^>]*>(.*?)</(?:article|main)>");
                if (main.isEmpty()) main = re(h2, "(?is)<body[^>]*>(.*)</body>").replaceAll("(?is)<(script|style|nav|header|footer)[^>]*>.*?</\\1>", "");
                return htmlToText(main);
            } catch (Exception e) { return ""; }
        }));
        for (Map.Entry<Integer, java.util.concurrent.Future<String>> e : fs.entrySet()) {
            String t;
            try { t = e.getValue().get(); } catch (Exception x) { continue; }
            if (t.isEmpty()) continue;
            for (String para : t.split("\n")) {
                String n = Arabic.indexForm(para);
                if (!words.isEmpty() && allIn(n, String.join(" ", words))) {
                    hits.put(new JSONObject().put("chapter", e.getKey()).put("title", ch.get(e.getKey())).put("snip", cut(para.trim(), 420)).put("score", DeskSmart.score(para, q)));
                    if (hits.length() >= 200) break;
                }
            }
        }
        pool.shutdownNow();
        List<JSONObject> l = new ArrayList<>();
        for (int i = 0; i < hits.length(); i++) l.add(hits.getJSONObject(i));
        l.sort((a, b2) -> Integer.compare(b2.getInt("score"), a.getInt("score")));
        return DeskApi.ok().put("chapters", ch.size()).put("hits", new JSONArray(l));
    }

    // ================================================================== المؤلفون في مكتبتي (للتصفية)
    static JSONArray localAuthors() {
        Map<String, List<Long>> m = new java.util.TreeMap<>();
        for (DeskDb.BookRow b : Desk.db.books(-1)) { String a = b.author == null ? "" : b.author.trim(); if (a.isEmpty()) a = "(بلا مؤلف)"; m.computeIfAbsent(a, k -> new ArrayList<>()).add(b.id); }
        JSONArray out = new JSONArray();
        for (Map.Entry<String, List<Long>> e : m.entrySet()) out.put(new JSONObject().put("name", e.getKey()).put("books", new JSONArray(e.getValue())));
        return out;
    }

    static byte[] readAll(InputStream in) throws Exception { ByteArrayOutputStream bo = new ByteArrayOutputStream(); byte[] b = new byte[65536]; int n; while ((n = in.read(b)) > 0) bo.write(b, 0, n); return bo.toByteArray(); }
}
