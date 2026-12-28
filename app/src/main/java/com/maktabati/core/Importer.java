package com.maktabati.core;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.Charset;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * يتعرف على صيغة الملف ويحوّله إلى كتاب (صفحات + حواشٍ + فهرس):
 * bok/mdb (الشاملة 3)، EPUB، Word (docx)، HTML/XHTML (ومنها المصدَّر من الشاملة 4)، TXT/MD، وZIP يجمع بعضها.
 */
public final class Importer {
    private Importer() { }

    public interface Progress { void step(String what); }

    public static final String[] EXTENSIONS = {"bok", "mdb", "epub", "docx", "html", "htm", "xhtml", "txt", "md", "zip", "json"};

    /** يتعرف على الصيغة من الاسم ثم من أول بايتات الملف. */
    public static String detect(String name, File f) throws IOException {
        String ext = name.contains(".") ? name.substring(name.lastIndexOf('.') + 1).toLowerCase(Locale.ROOT) : "";
        byte[] h = new byte[64];
        int n;
        try (InputStream in = new FileInputStream(f)) { n = in.read(h); }
        if (n >= 4 && h[0] == 0 && h[1] == 1 && h[2] == 0 && h[3] == 0) return "bok";
        if (n >= 4 && h[0] == 'R' && h[1] == 'a' && h[2] == 'r' && h[3] == '!') return "rar";
        if (n >= 4 && h[0] == 'P' && h[1] == 'K') {
            try (ZipFile z = new ZipFile(f)) {
                if (z.getEntry("META-INF/container.xml") != null || z.getEntry("mimetype") != null && ext.equals("epub")) return "epub";
                if (z.getEntry("word/document.xml") != null) return "docx";
            }
            return "zip";
        }
        if (ext.equals("bok") || ext.equals("mdb")) return "bok";
        if (ext.equals("html") || ext.equals("htm") || ext.equals("xhtml")) return "html";
        if (ext.equals("txt") || ext.equals("md") || ext.equals("text")) return "txt";
        if (ext.equals("json") || n > 0 && (h[0] == '[' || h[0] == '{' || n > 3 && (h[0] & 0xFF) == 0xEF && h[3] == '[')) return "ocrjson";
        String head = new String(h, 0, Math.max(0, n), StandardCharsets.ISO_8859_1).toLowerCase(Locale.ROOT);
        if (head.contains("<html") || head.contains("<!doctype") || head.contains("<?xml") || head.contains("<body")) return "html";
        if (ext.equals("pdf") || head.startsWith("%pdf")) return "pdf";
        return "txt";
    }

    /** يستورد ملفًا واحدًا (وقد يعطي أكثر من كتاب إن كان zip). */
    public static List<Book> importFile(File f, String name, Progress pr) throws IOException {
        String fmt = detect(name, f);
        List<Book> out = new ArrayList<>();
        String base = baseName(name);
        switch (fmt) {
            case "bok": out.addAll(fromBok(f, base, pr)); break;
            case "epub": try (ZipFile z = new ZipFile(f)) { out.add(fromEpub(z, base, pr)); } break;
            case "docx": try (ZipFile z = new ZipFile(f)) { out.add(fromDocx(z, base)); } break;
            case "html": out.add(fromHtml(decode(readAll(f)), base)); break;
            case "txt": out.add(fromTxt(decode(readAll(f)), base, name.toLowerCase(Locale.ROOT).endsWith(".md"))); break;
            case "ocrjson": out.add(fromOcrJson(decode(readAll(f)), base, pr)); break;
            case "zip": out.addAll(fromZip(f, pr)); break;
            case "rar": out.addAll(fromRar(f, pr)); break;
            case "pdf": throw new IOException("ملفات PDF غير مدعومة في هذا الإصدار");
            default: throw new IOException("صيغة غير معروفة");
        }
        for (Book b : out) {
            if (b.source.isEmpty()) b.source = name;
            // كتاب محوَّل من صور (أرقام صفحات منفردة في أطراف الصفحات): يُصلح آليًا
            if (ocrAuto && !"ocrjson".equals(fmt) && b.toc.isEmpty() && OcrFix.looksOcr(b)) {
                if (pr != null) pr.step("إصلاح نص محوَّل من صور (" + b.pages.size() + " صفحة)…");
                OcrFix.applyToBook(b, new OcrFix.Options(), null);
                b.ocrFixed = true;
                b.toc.addAll(OcrFix.autoTocBook(b));
                if (!b.toc.isEmpty()) b.tocKind = "auto";
            }
            if (pr != null) pr.step("تنظيم الصفحات والفهرس (" + b.pages.size() + " صفحة)…");
            finish(b);
        }
        return out;
    }

    /** يُصلح الكتب المحوّلة من صور آليًا عند الاستيراد (يُضبط من الإعدادات) */
    public static volatile boolean ocrAuto = true;

    /** ملف JSON من «الأدوات العربية» (بيانات الصفحات): [{"page":1,"content":"…"}, …] — كل عنصر صفحة */
    public static Book fromOcrJson(String text, String base, Progress pr) throws IOException {
        Book b = new Book();
        b.format = "json";
        b.title = base;
        List<String[]> pages = new ArrayList<>();
        int i = 0, n = text.length();
        String curPage = null, curContent = null;
        while (i < n) {
            char c = text.charAt(i);
            if (c == '"') {
                int[] end = new int[1];
                String key = jsonString(text, i, end);
                i = end[0];
                while (i < n && Character.isWhitespace(text.charAt(i))) i++;
                if (i < n && text.charAt(i) == ':') {
                    i++;
                    while (i < n && Character.isWhitespace(text.charAt(i))) i++;
                    if (i < n && text.charAt(i) == '"') {
                        String val = jsonString(text, i, end);
                        i = end[0];
                        if (key.equals("content") || key.equals("text")) curContent = val;
                        else if (key.equals("page")) curPage = val;
                    } else {
                        int st = i;
                        while (i < n && ",}] \n\r\t".indexOf(text.charAt(i)) < 0) i++;
                        if (key.equals("page")) curPage = text.substring(st, i);
                    }
                }
                continue;
            }
            if (c == '}') {
                if (curContent != null) pages.add(new String[]{curPage == null ? "" : curPage, curContent});
                curPage = null; curContent = null;
            }
            i++;
        }
        if (pages.isEmpty()) throw new IOException("ملف JSON بلا صفحات (المتوقع ملف «بيانات الصفحات» من الأدوات العربية)");
        for (String[] p : pages) b.addPage("", "", p[1], "");
        if (pr != null) pr.step("إصلاح نص محوَّل من صور (" + b.pages.size() + " صفحة)…");
        OcrFix.applyToBook(b, new OcrFix.Options(), null);
        b.ocrFixed = true;
        b.toc.addAll(OcrFix.autoTocBook(b));
        b.tocKind = "auto";
        b.info = "حُوّل من صور (الأدوات العربية) وأُصلح آليًا: أرقام الصفحات، والكلمات القافزة، والفقرات، والفهرس.";
        return b;
    }

    private static String jsonString(String t, int start, int[] end) {
        StringBuilder sb = new StringBuilder();
        int i = start + 1, n = t.length();
        while (i < n) {
            char c = t.charAt(i);
            if (c == '"') { i++; break; }
            if (c == '\\' && i + 1 < n) {
                char e = t.charAt(i + 1);
                switch (e) {
                    case 'n': sb.append('\n'); i += 2; continue;
                    case 't': sb.append('\t'); i += 2; continue;
                    case 'r': i += 2; continue;
                    case 'b': case 'f': i += 2; continue;
                    case 'u':
                        if (i + 5 < n) { try { sb.append((char) Integer.parseInt(t.substring(i + 2, i + 6), 16)); } catch (NumberFormatException ignored) { } i += 6; continue; }
                        i += 2; continue;
                    default: sb.append(e); i += 2; continue;
                }
            }
            sb.append(c);
            i++;
        }
        end[0] = i;
        return sb.toString();
    }

    /** ملف rar (كتب مستودع الشاملة القديمة): يُفك ثم يُستورد ما فيه */
    public static List<Book> fromRar(File f, Progress pr) throws IOException {
        List<Book> out = new ArrayList<>();
        File dir = new File(f.getParentFile(), "rar" + System.nanoTime());
        //noinspection ResultOfMethodCallIgnored
        dir.mkdirs();
        try (com.github.junrar.Archive a = new com.github.junrar.Archive(f)) {
            if (pr != null) pr.step("فك ضغط ملف rar…");
            for (com.github.junrar.rarfile.FileHeader fh : a) {
                if (fh.isDirectory()) continue;
                String n = fh.getFileName().replace('\\', '/');
                n = n.substring(n.lastIndexOf('/') + 1);
                if (n.isEmpty()) continue;
                File o = new File(dir, n.replaceAll("[:*?\"<>|]", "_"));
                try (java.io.OutputStream os = new java.io.FileOutputStream(o)) { a.extractFile(fh, os); }
                String low = n.toLowerCase(Locale.ROOT);
                if (low.endsWith(".bok") || low.endsWith(".epub") || low.endsWith(".docx") || low.endsWith(".htm") || low.endsWith(".html") || low.endsWith(".txt"))
                    out.addAll(importFile(o, n, pr));
            }
        } catch (com.github.junrar.exception.RarException e) {
            throw new IOException("تعذّر فك ملف rar: " + e.getMessage());
        } finally {
            File[] l = dir.listFiles();
            if (l != null) for (File x : l) //noinspection ResultOfMethodCallIgnored
                x.delete();
            //noinspection ResultOfMethodCallIgnored
            dir.delete();
        }
        if (out.isEmpty()) throw new IOException("لم أجد كتابًا داخل ملف rar");
        return out;
    }

    // ======================================================================
    // الشاملة 3 (bok)
    // ======================================================================
    private static final Pattern DIGITS = Pattern.compile("\\d+");

    public static List<Book> fromBok(File f, String base, Progress pr) throws IOException { return fromBok(f, base, pr, null, null); }

    /**
     * onlyId: كتاب واحد من ملف أرشيف الشاملة 3 (Books/Archive/*.mdb فيه جداول b&lt;رقم&gt; وt&lt;رقم&gt; لعدة كتب)،
     * وmeta: بطاقته من main.mdb (0bok) لأن الأرشيف لا جدول Main فيه.
     */
    public static List<Book> fromBok(File f, String base, Progress pr, String onlyId, Map<String, Object> meta) throws IOException {
        List<Book> books = new ArrayList<>();
        try (Jet db = new Jet(f)) {
            Map<String, Integer> tables = db.tables();
            Map<String, Integer> lower = new HashMap<>();
            for (Map.Entry<String, Integer> e : tables.entrySet()) lower.put(e.getKey().toLowerCase(Locale.ROOT), e.getValue());
            List<Map<String, Object>> mains = new ArrayList<>();
            if (lower.containsKey("main")) mains = db.rows(db.readTable(lower.get("main"), "Main"));
            List<String[]> pairs = new ArrayList<>(); // {اسم جدول النص، اسم جدول الفهرس}
            List<Map<String, Object>> mainFor = new ArrayList<>();
            for (Map<String, Object> m : mains) {
                Object id = m.get("BkId");
                if (id == null) continue;
                String sid = String.valueOf(id);
                if (lower.containsKey("b" + sid)) { pairs.add(new String[]{"b" + sid, "t" + sid}); mainFor.add(m); }
            }
            if (onlyId != null) {
                pairs.clear(); mainFor.clear();
                Map<String, Object> m = meta;
                for (Map<String, Object> x : mains) if (onlyId.equals(String.valueOf(x.get("BkId")))) m = meta == null ? x : m;
                if (lower.containsKey("b" + onlyId)) { pairs.add(new String[]{"b" + onlyId, "t" + onlyId}); mainFor.add(m); }
            }
            if (pairs.isEmpty() && onlyId == null) {
                for (String n : lower.keySet()) {
                    if (n.matches("b\\d+")) { pairs.add(new String[]{n, "t" + n.substring(1)}); mainFor.add(mains.isEmpty() ? null : mains.get(0)); }
                }
                if (pairs.isEmpty() && lower.containsKey("book")) { pairs.add(new String[]{"book", "title"}); mainFor.add(mains.isEmpty() ? null : mains.get(0)); }
            }
            if (pairs.isEmpty()) throw new IOException("لم أجد جداول الكتاب داخل الملف (b… وt…)");
            for (int k = 0; k < pairs.size(); k++) {
                String[] pair = pairs.get(k);
                Map<String, Object> m = mainFor.get(k);
                Book b = new Book();
                b.format = "bok";
                b.title = str(m, "Bk");
                if (b.title.isEmpty()) b.title = base;
                b.author = str(m, "Auth");
                b.info = Arabic.tidy(str(m, "Betaka"));
                String ainf = str(m, "AuthInf");
                if (!ainf.isEmpty() && !b.info.contains(ainf)) b.info = (b.info + "\n\n" + Arabic.tidy(ainf)).trim();
                if (pr != null) pr.step("قراءة نص الكتاب…");
                Jet.Table tb = db.readTable(lower.get(pair[0]), pair[0]);
                final TreeMap<Long, String[]> rows = new TreeMap<>();
                final long[] seq = {0};
                db.forEachRow(tb, r -> {
                    String nass = firstStr(r, "nass", "Nass", "text");
                    long id = num(r.get("id"), num(r.get("Id"), seq[0] + 1));
                    seq[0]++;
                    rows.put(id * 1000L + (rows.containsKey(id * 1000L) ? seq[0] % 1000 : 0),
                            new String[]{nass, valStr(r.get("part")), valStr(r.get("page")), String.valueOf(id)});
                    return true;
                });
                List<Long> ids = new ArrayList<>();
                for (String[] v : rows.values()) {
                    String[] bf = splitFoot(v[0].replace("¬", ""));
                    b.addPage(v[1], v[2], bf[0], bf[1]);
                    ids.add(Long.parseLong(v[3]));
                }
                if (lower.containsKey(pair[1])) {
                    Jet.Table tt = db.readTable(lower.get(pair[1]), pair[1]);
                    List<Object[]> toc = new ArrayList<>();
                    int ord = 0;
                    for (Map<String, Object> r : db.rows(tt)) {
                        String tit = firstStr(r, "tit", "Tit", "title");
                        if (tit.trim().isEmpty()) continue;
                        long id = num(r.get("id"), num(r.get("Id"), 0));
                        int lvl = (int) num(r.get("lvl"), num(r.get("Lvl"), 1));
                        long sub = num(r.get("sub"), num(r.get("Sub"), 0)); // بصمة الشاملة: ORDER BY id, sub
                        toc.add(new Object[]{id, ord++, Math.max(1, lvl), tit.trim(), sub});
                    }
                    Collections.sort(toc, (a, c) -> {
                        int x = Long.compare((Long) a[0], (Long) c[0]);
                        if (x != 0) return x;
                        x = Long.compare((Long) a[4], (Long) c[4]);
                        return x != 0 ? x : Integer.compare((Integer) a[1], (Integer) c[1]);
                    });
                    for (Object[] t : toc) {
                        int pi = Collections.binarySearch(ids, (Long) t[0]);
                        if (pi < 0) pi = Math.min(ids.size() - 1, -pi - 1);
                        if (pi < 0) continue;
                        b.toc.add(new Book.Toc(pi, (Integer) t[2], (String) t[3]));
                    }
                }
                books.add(b);
            }
        }
        return books;
    }

    private static String str(Map<String, Object> m, String k) {
        if (m == null) return "";
        Object v = m.get(k);
        return v == null ? "" : String.valueOf(v).trim();
    }

    private static String firstStr(Map<String, Object> r, String... keys) {
        for (String k : keys) { Object v = r.get(k); if (v instanceof String) return (String) v; }
        return "";
    }

    private static String valStr(Object v) {
        if (v == null) return "";
        if (v instanceof Double || v instanceof Float) {
            double d = ((Number) v).doubleValue();
            if (d == Math.rint(d)) return String.valueOf((long) d);
        }
        return String.valueOf(v).trim();
    }

    private static long num(Object v, long def) {
        if (v instanceof Number) return ((Number) v).longValue();
        if (v instanceof String) { Matcher m = DIGITS.matcher((String) v); if (m.find()) try { return Long.parseLong(m.group()); } catch (Exception ignored) { } }
        return def;
    }

    // ======================================================================
    // EPUB
    // ======================================================================
    public static Book fromEpub(ZipFile z, String base) throws IOException { return fromEpub(z, base, null); }

    public static Book fromEpub(ZipFile z, String base, Progress pr) throws IOException {
        Book b = new Book();
        b.format = "epub";
        String container = zipText(z, "META-INF/container.xml");
        String opfPath = null;
        if (container != null) {
            Matcher m = Pattern.compile("full-path\\s*=\\s*\"([^\"]+)\"").matcher(container);
            if (m.find()) opfPath = m.group(1);
        }
        if (opfPath == null) {
            for (Enumeration<? extends ZipEntry> en = z.entries(); en.hasMoreElements(); ) {
                String n = en.nextElement().getName();
                if (n.toLowerCase(Locale.ROOT).endsWith(".opf")) { opfPath = n; break; }
            }
        }
        if (opfPath == null) throw new IOException("ملف EPUB بلا ملف تعريف (opf)");
        String opf = zipText(z, opfPath);
        if (opf == null) throw new IOException("تعذرت قراءة " + opfPath);
        final String opfDir = dirOf(opfPath);
        final Map<String, String[]> items = new LinkedHashMap<>(); // id → {href كامل، النوع، الخصائص}
        final List<String> spine = new ArrayList<>();
        final String[] meta = {"", "", "", "", ""}; // العنوان، المؤلف، الوصف، معرف ncx، معرف الغلاف
        final String[] curTag = {""};
        Markup.parse(opf, new Markup.Handler() {
            @Override public void text(String t) {
                if (curTag[0].equals("title") && meta[0].isEmpty()) meta[0] = t.trim();
                else if (curTag[0].equals("creator") && meta[1].isEmpty()) meta[1] = t.trim();
                else if (curTag[0].equals("description") && meta[2].isEmpty()) meta[2] = t.trim();
            }
            @Override public void tag(Markup.Tag t) {
                if (t.close) { curTag[0] = ""; return; }
                curTag[0] = t.name;
                if (t.name.equals("item")) items.put(t.attr("id"), new String[]{resolve(opfDir, t.attr("href")), t.attr("media-type"), t.attr("properties")});
                else if (t.name.equals("itemref") && !t.attr("linear").equals("no")) spine.add(t.attr("idref"));
                else if (t.name.equals("spine")) meta[3] = t.attr("toc");
                else if (t.name.equals("meta") && t.attr("name").equals("cover")) meta[4] = t.attr("content");
            }
        });
        b.cover = epubCover(z, items, meta[4]);
        b.title = meta[0].isEmpty() ? base : meta[0];
        b.author = meta[1];
        b.info = Arabic.tidy(meta[2].replaceAll("<[^>]+>", " "));

        // كتاب بأرقام صفحات المطبوع (pagebreak / pagenum): تُقسم الصفحات عندها لا بالحجم
        List<Object[]> flows = new ArrayList<>();
        int pageMarks = 0, ch = 0;
        for (String idref : spine) {
            ch++;
            if (pr != null && (ch % 10 == 1 || ch == spine.size())) pr.step("قراءة الفصل " + ch + " من " + spine.size());
            String[] it = items.get(idref);
            if (it == null) continue;
            String html = zipText(z, it[0]);
            if (html == null) continue;
            // صفحة «بطاقة الكتاب» التي يكتبها برنامجنا: البطاقة محفوظة في الوصف، فلا تصير صفحة من الكتاب
            if (it[0].endsWith("card.xhtml") && html.contains(">بطاقة الكتاب</h1>") && !meta[2].isEmpty()) continue;
            Markup.Flow flow = Markup.htmlToFlow(html);
            for (Markup.Block bl : flow.blocks) if (bl.type == Markup.PAGENUM) pageMarks++;
            flows.add(new Object[]{it[0], flow});
        }
        boolean paged = pageMarks >= 2;
        Pager pg = new Pager(b, paged ? 30000 : 2200);
        pg.collectHeadings = true;
        Map<String, Integer> anchorPage = new HashMap<>(); // "مسار#id" → صفحة
        for (Object[] fo : flows) {
            String path = (String) fo[0];
            Markup.Flow flow = (Markup.Flow) fo[1];
            if (!paged) pg.breakPage();
            anchorPage.put(path, pg.index());
            for (Markup.Block bl : flow.blocks) {
                if (paged && bl.type == Markup.PAGENUM) {
                    if (pg.hasContent()) pg.breakPage();
                    pg.label = digits(bl.text);
                    for (String id : bl.ids) anchorPage.put(path + "#" + id, pg.index());
                    continue;
                }
                emit(pg, bl, false);
                for (String id : bl.ids) anchorPage.put(path + "#" + id, pg.index());
            }
        }
        pg.breakPage();
        List<Book.Toc> heads = new ArrayList<>(b.toc);
        b.toc.clear();

        // الفهرس الأصلي: nav (EPUB3) أو ncx (EPUB2)
        List<Object[]> entries = new ArrayList<>(); // {مستوى، عنوان، مسار كامل}
        for (String[] it : items.values()) {
            if (it[2].contains("nav")) { String nav = zipText(z, it[0]); if (nav != null) readNav(nav, dirOf(it[0]), entries); }
        }
        if (entries.isEmpty()) {
            String[] ncx = items.get(meta[3]);
            if (ncx == null) for (String[] it : items.values()) if (it[1].contains("ncx")) ncx = it;
            if (ncx != null) { String x = zipText(z, ncx[0]); if (x != null) readNcx(x, dirOf(ncx[0]), entries); }
        }
        for (Object[] e : entries) {
            String href = (String) e[2];
            Integer p = anchorPage.get(href);
            if (p == null) { int h = href.indexOf('#'); p = anchorPage.get(h >= 0 ? href.substring(0, h) : href); }
            if (p == null) continue;
            b.toc.add(new Book.Toc(Math.min(p, Math.max(0, b.pages.size() - 1)), (Integer) e[0], (String) e[1]));
        }
        if (b.toc.isEmpty()) { b.toc.addAll(heads); b.tocKind = heads.isEmpty() ? "auto" : "headings"; }
        return b;
    }

    private static void readNav(String nav, final String dir, final List<Object[]> out) {
        final int[] inToc = {0}, depth = {0}, navDepth = {0};
        final String[] href = {null};
        final StringBuilder label = new StringBuilder();
        Markup.parse(nav, new Markup.Handler() {
            @Override public void text(String t) { if (href[0] != null) label.append(t); }
            @Override public void tag(Markup.Tag t) {
                if (t.name.equals("nav")) {
                    if (t.close) { if (navDepth[0] > 0 && --navDepth[0] == 0) inToc[0] = 0; }
                    else { navDepth[0]++; if (t.attr("epub:type").contains("toc") || t.attr("role").contains("toc")) inToc[0] = 1; }
                    return;
                }
                if (inToc[0] == 0) return;
                if (t.name.equals("ol") || t.name.equals("ul")) depth[0] += t.close ? -1 : 1;
                else if (t.name.equals("a")) {
                    if (!t.close) { href[0] = t.attr("href"); label.setLength(0); }
                    else if (href[0] != null) {
                        String l = label.toString().replaceAll("\\s+", " ").trim();
                        if (!l.isEmpty() && !href[0].isEmpty()) out.add(new Object[]{Math.max(1, depth[0]), l, resolve(dir, href[0])});
                        href[0] = null;
                    }
                }
            }
        });
    }

    private static void readNcx(String ncx, final String dir, final List<Object[]> out) {
        final int[] depth = {0};
        final boolean[] inText = {false};
        final StringBuilder label = new StringBuilder();
        final List<Object[]> open = new ArrayList<>();
        Markup.parse(ncx, new Markup.Handler() {
            @Override public void text(String t) { if (inText[0]) label.append(t); }
            @Override public void tag(Markup.Tag t) {
                switch (t.name) {
                    case "navpoint":
                        if (t.close) depth[0]--; else { depth[0]++; label.setLength(0); }
                        break;
                    case "text": inText[0] = !t.close; break;
                    case "content":
                        String l = label.toString().replaceAll("\\s+", " ").trim();
                        if (!l.isEmpty()) out.add(new Object[]{Math.max(1, depth[0]), l, resolve(dir, t.attr("src"))});
                        label.setLength(0);
                        break;
                    default: break;
                }
            }
        });
    }

    // ======================================================================
    // Word (docx)
    // ======================================================================
    public static Book fromDocx(ZipFile z, String base) throws IOException {
        final Book b = new Book();
        b.format = "docx";
        String core = zipText(z, "docProps/core.xml");
        if (core != null) {
            b.title = tagText(core, "title");
            b.author = tagText(core, "creator");
        }
        if (b.title.isEmpty()) b.title = base;
        // الأنماط: معرّف النمط ← مستوى العنوان
        final Map<String, Integer> styleLevel = new HashMap<>();
        String styles = zipText(z, "word/styles.xml");
        if (styles != null) {
            final String[] cur = {null};
            Markup.parse(styles, new Markup.Handler() {
                @Override public void text(String t) { }
                @Override public void tag(Markup.Tag t) {
                    if (t.close) { if (t.name.equals("style")) cur[0] = null; return; }
                    if (t.name.equals("style")) cur[0] = t.attr("w:styleid");
                    else if (cur[0] != null && t.name.equals("name")) {
                        String n = t.attr("w:val").toLowerCase(Locale.ROOT);
                        Matcher m = Pattern.compile("^heading\\s*(\\d)").matcher(n);
                        if (m.find()) styleLevel.put(cur[0], Integer.parseInt(m.group(1)));
                        else if (n.equals("title")) styleLevel.put(cur[0], 1);
                    } else if (cur[0] != null && t.name.equals("outlinelvl")) {
                        try { int l = Integer.parseInt(t.attr("w:val")) + 1; if (l <= 6 && !styleLevel.containsKey(cur[0])) styleLevel.put(cur[0], l); }
                        catch (Exception ignored) { }
                    }
                }
            });
        }
        final Map<String, String> notes = new HashMap<>();
        readDocxNotes(zipText(z, "word/footnotes.xml"), "footnote", notes, "f");
        readDocxNotes(zipText(z, "word/endnotes.xml"), "endnote", notes, "e");

        String doc = zipText(z, "word/document.xml");
        if (doc == null) throw new IOException("ملف Word بلا محتوى");
        int rendered = count(doc, "lastRenderedPageBreak"), hard = count(doc, "w:type=\"page\"");
        final boolean usePages = rendered + hard >= 2;
        final Pager pg = new Pager(b, usePages ? 12000 : 2200);
        pg.collectHeadings = true;
        final StringBuilder para = new StringBuilder();
        final int[] level = {0}, inText = {0}, footNo = {0};
        final boolean[] inPPr = {false}, breakAfter = {false};
        Markup.parse(doc, new Markup.Handler() {
            @Override public void text(String t) { if (inText[0] > 0) para.append(t); }
            @Override public void tag(Markup.Tag t) {
                String n = t.name;
                switch (n) {
                    case "p":
                        if (!t.close) { para.setLength(0); level[0] = 0; breakAfter[0] = false; }
                        else {
                            endPara();
                            if (breakAfter[0]) { pg.breakPage(); footNo[0] = 0; }
                        }
                        break;
                    case "ppr": inPPr[0] = !t.close && !t.self; break;
                    case "pstyle": { Integer l = styleLevel.get(t.attr("w:val")); if (l != null) level[0] = l; break; }
                    case "outlinelvl":
                        if (inPPr[0]) try { int l = Integer.parseInt(t.attr("w:val")) + 1; if (l <= 6) level[0] = l; } catch (Exception ignored) { }
                        break;
                    case "t": if (!t.self) inText[0] += t.close ? -1 : 1; if (inText[0] < 0) inText[0] = 0; break;
                    case "tab": if (!inPPr[0]) para.append(' '); break;
                    case "br":
                        if (t.attr("w:type").equals("page")) { if (usePages) { endPara(); pg.breakPage(); footNo[0] = 0; } }
                        else para.append('\n');
                        break;
                    case "lastrenderedpagebreak":
                        if (usePages) {
                            if (para.toString().trim().isEmpty()) { if (pg.hasContent()) { pg.breakPage(); footNo[0] = 0; } }
                            else breakAfter[0] = true;
                        }
                        break;
                    case "footnotereference": case "endnotereference": {
                        String key = (n.startsWith("foot") ? "f" : "e") + t.attr("w:id");
                        String note = notes.get(key);
                        if (note != null) {
                            footNo[0]++;
                            para.append("(").append(footNo[0]).append(")");
                            pg.footnote("(" + footNo[0] + ") " + note);
                        }
                        break;
                    }
                    default: break;
                }
            }
            private void endPara() {
                String s = para.toString().replaceAll("[ \\t]+", " ").trim();
                para.setLength(0);
                if (s.isEmpty()) return;
                if (level[0] > 0 && s.length() <= 200) pg.heading(level[0], s); else pg.para(s);
                level[0] = 0;
            }
        });
        pg.breakPage();
        b.tocKind = b.toc.isEmpty() ? "auto" : "headings";
        return b;
    }

    private static void readDocxNotes(String xml, final String tag, final Map<String, String> out, final String prefix) {
        if (xml == null) return;
        final String[] id = {null};
        final StringBuilder sb = new StringBuilder();
        final int[] inText = {0};
        Markup.parse(xml, new Markup.Handler() {
            @Override public void text(String t) { if (id[0] != null && inText[0] > 0) sb.append(t); }
            @Override public void tag(Markup.Tag t) {
                if (t.name.equals(tag)) {
                    if (!t.close) {
                        String ty = t.attr("w:type");
                        id[0] = ty.isEmpty() || ty.equals("normal") ? t.attr("w:id") : null;
                        sb.setLength(0);
                    } else {
                        if (id[0] != null) out.put(prefix + id[0], sb.toString().replaceAll("\\s+", " ").trim());
                        id[0] = null;
                    }
                } else if (t.name.equals("t") && !t.self) inText[0] += t.close ? -1 : 1;
                else if (t.name.equals("p") && t.close && id[0] != null) sb.append(' ');
            }
        });
    }

    // ======================================================================
    // HTML (ومنه المصدَّر من الشاملة 4)
    // ======================================================================
    private static final Pattern PAGE_MARK = Pattern.compile("^[\\[\\(]?\\s*(?:ص|صفحة|الصفحة)\\s*[:：.]?\\s*([0-9٠-٩]+)\\s*[\\]\\)]?$");
    private static final Pattern PART_PAGE_MARK = Pattern.compile("^[\\[\\(]?\\s*(?:ج|الجزء)\\s*[:：]?\\s*([0-9٠-٩]+)\\s*[،,/\\-–]?\\s*(?:ص|الصفحة)\\s*[:：]?\\s*([0-9٠-٩]+)\\s*[\\]\\)]?$");

    public static Book fromHtml(String html, String base) {
        Book b = new Book();
        b.format = "html";
        Markup.Flow flow = Markup.htmlToFlow(html);
        b.title = flow.title.isEmpty() ? base : flow.title;
        int marks = 0, hrs = 0, containers = 0;
        for (Markup.Block bl : flow.blocks) {
            if (bl.type == Markup.BREAK && bl.level == 1) containers++;
            if (bl.type == Markup.PAGENUM || bl.type == Markup.BREAK && bl.level == 1) marks++;
            else if (bl.type == Markup.BREAK) hrs++;
            else if (bl.type == Markup.PARA && bl.text.length() < 30 && (PAGE_MARK.matcher(bl.text).matches() || PART_PAGE_MARK.matcher(bl.text).matches())) marks++;
        }
        boolean paged = marks >= 2;
        boolean hrPages = !paged && hrs >= 3;
        Pager pg = new Pager(b, paged || hrPages ? 15000 : 2200);
        pg.collectHeadings = true;
        boolean topStyle = true, seenText = false, decided = false;
        if (paged) {
            for (Markup.Block bl : flow.blocks) {
                boolean isMark = bl.type == Markup.PAGENUM || bl.type == Markup.PARA && bl.text.length() < 30
                        && (PAGE_MARK.matcher(bl.text).matches() || PART_PAGE_MARK.matcher(bl.text).matches());
                if (isMark) { topStyle = !seenText; break; }
                if (bl.type == Markup.PARA || bl.type == Markup.HEAD) seenText = true;
            }
        }
        boolean afterHr = false;
        for (Markup.Block bl : flow.blocks) {
            if (bl.type == Markup.BREAK) {
                if (bl.level == 1 && paged) { if (pg.hasContent()) pg.breakPage(); afterHr = false; }
                else if (hrPages) pg.breakPage();
                else if (paged) afterHr = true; // خط فاصل داخل الصفحة: ما بعده حواشٍ
                continue;
            }
            String label = null, part = null;
            if (bl.type == Markup.PAGENUM) label = bl.text;
            else if (bl.type == Markup.PARA && bl.text.length() < 30) {
                Matcher m = PART_PAGE_MARK.matcher(bl.text);
                if (m.matches()) { part = digits(m.group(1)); label = m.group(2); }
                else { m = PAGE_MARK.matcher(bl.text); if (m.matches()) label = m.group(1); }
            }
            if (label != null) {
                label = digits(label);
                if (containers >= 2) { pg.label = label; if (part != null) pg.part = part; continue; }
                if (paged) {
                    if (topStyle) { if (pg.hasContent()) pg.breakPage(); pg.label = label; if (part != null) pg.part = part; }
                    else { pg.label = label; if (part != null) pg.part = part; pg.breakPage(); }
                    afterHr = false;
                }
                continue;
            }
            emit(pg, bl, afterHr);
        }
        pg.breakPage();
        b.tocKind = b.toc.isEmpty() ? "auto" : "headings";
        return b;
    }

    private static void emit(Pager pg, Markup.Block bl, boolean asFoot) {
        if (bl.type == Markup.FOOT || asFoot) pg.footnote(bl.text);
        else if (bl.type == Markup.HEAD) pg.heading(Math.max(1, bl.level), bl.text);
        else if (bl.type == Markup.PARA) pg.para(bl.text);
    }

    // ======================================================================
    // نص عادي (txt / md)
    // ======================================================================
    public static Book fromTxt(String txt, String base, boolean markdown) {
        Book b = new Book();
        b.format = "txt";
        b.title = base;
        txt = txt.replace("\r\n", "\n").replace('\r', '\n');
        boolean ff = txt.indexOf('\f') >= 0;
        int marks = 0;
        for (String line : txt.split("\n")) {
            String t = line.trim();
            if (t.length() < 30 && (PAGE_MARK.matcher(t).matches() || PART_PAGE_MARK.matcher(t).matches())) marks++;
        }
        boolean paged = ff || marks >= 2;
        Pager pg = new Pager(b, paged ? 15000 : 2200);
        pg.collectHeadings = true;
        StringBuilder para = new StringBuilder();
        boolean foot = false;
        String[] chunks = ff ? txt.split("\f") : new String[]{txt};
        for (String chunk : chunks) {
            for (String line : chunk.split("\n")) {
                String t = line.trim();
                if (t.isEmpty()) { flushPara(pg, para, foot); continue; }
                if (t.matches("^[_ـ\\-]{5,}$")) { flushPara(pg, para, foot); foot = true; continue; }
                if (t.length() < 30) {
                    Matcher m = PART_PAGE_MARK.matcher(t);
                    String label = null, part = null;
                    if (m.matches()) { part = digits(m.group(1)); label = digits(m.group(2)); }
                    else { m = PAGE_MARK.matcher(t); if (m.matches()) label = digits(m.group(1)); }
                    if (label != null && marks >= 2) {
                        flushPara(pg, para, foot);
                        pg.label = label;
                        if (part != null) pg.part = part;
                        pg.breakPage();
                        foot = false;
                        continue;
                    }
                }
                if (markdown || t.startsWith("#")) {
                    Matcher h = Pattern.compile("^(#{1,6})\\s+(.+)$").matcher(t);
                    if (h.matches()) { flushPara(pg, para, foot); pg.heading(h.group(1).length(), h.group(2).trim()); continue; }
                }
                // كل سطر فقرة مستقلة (هكذا تأتي أغلب الكتب العربية النصية)
                flushPara(pg, para, foot);
                para.append(t);
            }
            flushPara(pg, para, foot);
            if (ff) { pg.breakPage(); foot = false; }
        }
        flushPara(pg, para, foot);
        pg.breakPage();
        b.tocKind = b.toc.isEmpty() ? "auto" : "headings";
        return b;
    }

    private static void flushPara(Pager pg, StringBuilder para, boolean foot) {
        if (para.length() == 0) return;
        if (foot) pg.footnote(para.toString()); else pg.para(para.toString());
        para.setLength(0);
    }

    // ======================================================================
    // ZIP: يستورد كل ملف مدعوم بداخله
    // ======================================================================
    public static List<Book> fromZip(File f, Progress pr) throws IOException {
        List<Book> out = new ArrayList<>();
        try (ZipFile z = new ZipFile(f)) {
            for (Enumeration<? extends ZipEntry> en = z.entries(); en.hasMoreElements(); ) {
                ZipEntry e = en.nextElement();
                if (e.isDirectory()) continue;
                String name = e.getName();
                String low = name.toLowerCase(Locale.ROOT);
                String ext = low.contains(".") ? low.substring(low.lastIndexOf('.') + 1) : "";
                if (ext.equals("zip") || ext.isEmpty() || !java.util.Arrays.asList(EXTENSIONS).contains(ext)) continue;
                if (pr != null) pr.step("فتح " + baseName(name) + "…");
                File tmp = File.createTempFile("imp", "." + ext, f.getParentFile());
                try {
                    try (InputStream in = z.getInputStream(e); java.io.FileOutputStream fo = new java.io.FileOutputStream(tmp)) {
                        byte[] buf = new byte[65536];
                        int n;
                        while ((n = in.read(buf)) > 0) fo.write(buf, 0, n);
                    }
                    String shortName = name.contains("/") ? name.substring(name.lastIndexOf('/') + 1) : name;
                    try {
                        for (Book b : importFile(tmp, shortName, pr)) { b.source = shortName; out.add(b); }
                    } catch (IOException ex) {
                        Book bad = new Book();
                        bad.title = baseName(shortName);
                        bad.format = "error";
                        bad.notes.add(ex.getMessage());
                        out.add(bad);
                    }
                } finally {
                    //noinspection ResultOfMethodCallIgnored
                    tmp.delete();
                }
            }
        }
        if (out.isEmpty()) throw new IOException("لا يوجد داخل الملف المضغوط كتاب بصيغة مدعومة");
        return out;
    }

    // ======================================================================
    // التشطيب: الحواشي، التنظيف، الفهرس التلقائي
    // ======================================================================
    private static final Pattern FOOT_SEP = Pattern.compile("(?m)^[ \\t]*[_ـ]{5,}[ \\t]*$");

    /** يفصل الحواشي عن المتن عند سطر من الشرطات السفلية (طريقة الشاملة). */
    public static String[] splitFoot(String s) {
        if (s == null) return new String[]{"", ""};
        s = s.replace("\r\n", "\n").replace('\r', '\n');
        Matcher m = FOOT_SEP.matcher(s);
        if (m.find()) return new String[]{s.substring(0, m.start()), s.substring(m.end())};
        return new String[]{s, ""};
    }

    public static void finish(Book b) {
        if ("error".equals(b.format)) return;
        for (Book.Page p : b.pages) {
            if (p.foot.isEmpty()) {
                String[] bf = splitFoot(p.body);
                if (!bf[1].trim().isEmpty()) { p.body = bf[0]; p.foot = bf[1]; }
            }
            p.body = Arabic.tidy(p.body);
            p.foot = Arabic.tidy(p.foot);
        }
        // صفحات فارغة تمامًا في آخر الكتاب
        while (b.pages.size() > 1) {
            Book.Page last = b.pages.get(b.pages.size() - 1);
            if (!last.body.isEmpty() || !last.foot.isEmpty()) break;
            b.pages.remove(b.pages.size() - 1);
        }
        if (b.pages.isEmpty()) b.addPage("", "1", "", "");
        int n = b.pages.size();
        for (int i = 0; i < n; i++) if (b.pages.get(i).page.isEmpty()) b.pages.get(i).page = String.valueOf(i + 1);
        List<Book.Toc> clean = new ArrayList<>();
        for (Book.Toc t : b.toc) {
            String title = t.title.replaceAll("\\s+", " ").trim();
            if (title.isEmpty()) continue;
            if (title.length() > 160) title = title.substring(0, 160) + "…";
            clean.add(new Book.Toc(Math.max(0, Math.min(n - 1, t.page)), Math.max(1, t.level), title));
        }
        b.toc.clear();
        b.toc.addAll(clean);
        if (b.toc.isEmpty()) { if (autoTocMode == 2) b.tocKind = "none"; else { autoToc(b); b.tocKind = "auto"; } }
        int min = 9;
        for (Book.Toc t : b.toc) min = Math.min(min, t.level);
        for (Book.Toc t : b.toc) t.level = Math.min(6, t.level - min + 1);
        if (b.title == null || b.title.trim().isEmpty()) b.title = "كتاب بلا عنوان";
        b.title = b.title.replaceAll("\\s+", " ").trim();
        b.author = b.author == null ? "" : b.author.replaceAll("\\s+", " ").trim();
    }

    private static final Pattern H1 = Pattern.compile("^(كتاب|الكتاب|الجزء|القسم|المقدمة|مقدمة|المقدّمة|مقدّمة|خاتمة|الخاتمة|تمهيد|التمهيد|الفهرس)(\\s|:|$)");
    private static final Pattern H2 = Pattern.compile("^(باب|الباب|فصل|الفصل|فصلٌ|المبحث|مبحث|سورة|الموضوع|المحاضرة|الدرس|الحلقة)(\\s|:|$)");
    private static final Pattern H3 = Pattern.compile("^(مسألة|المسألة|المطلب|مطلب|فرع|الفرع|تنبيه|فائدة|القول في تأويل|ذكر)(\\s|:|$)");

    /** فهرس للكتاب الذي لا فهرس له: من الأسطر التي تبدأ بكلمات مثل «باب» و«فصل» و«مسألة». */
    /** 0 فهرسة آلية للكتب التي بلا فهرس، 2 بلا فهرسة آلية (يُضبط من الإعدادات) */
    public static volatile int autoTocMode = 0;

    public static void autoToc(Book b) {
        List<Book.Toc> found = new ArrayList<>();
        List<String> bodies = new ArrayList<>();
        for (Book.Page p : b.pages) bodies.add(p.body);
        SmartToc.Result smart = SmartToc.build(bodies);
        for (int i = 0; i < b.pages.size(); i++) {
            if (smart.listPages.contains(i)) continue; // صفحة إعلان الأبواب والفصول أو فهرس الكتاب: ليست عناوين
            for (String line : b.pages.get(i).body.split("\n")) {
                String t = line.trim();
                if (t.isEmpty() || t.length() > 90) continue;
                String plain = Arabic.stripDiacritics(t).replace("ـ", "");
                if (plain.split("\\s+").length > 14) continue;
                if (plain.endsWith(".") || plain.endsWith("،") || plain.endsWith(",")) continue;
                int lvl = H1.matcher(plain).find() ? 1 : H2.matcher(plain).find() ? 2 : H3.matcher(plain).find() ? 3 : 0;
                if (lvl > 0) found.add(new Book.Toc(i, lvl, t));
            }
        }
        if (smart.toc.size() >= 2 && smart.toc.size() * 2 >= found.size()) { b.toc.addAll(smart.toc); return; }
        if (found.size() >= 2) { b.toc.addAll(found); return; }
        // لا عناوين ظاهرة: مدخل كل عدد من الصفحات بأول كلمات الصفحة
        int n = b.pages.size();
        int step = n <= 30 ? 1 : n <= 300 ? 10 : n <= 3000 ? 50 : 100;
        b.toc.addAll(found);
        for (int i = 0; i < n; i += step) {
            String first = b.pages.get(i).body.trim();
            int nl = first.indexOf('\n');
            if (nl > 0) first = first.substring(0, nl);
            String[] w = first.split("\\s+");
            StringBuilder sb = new StringBuilder();
            for (int k = 0; k < Math.min(7, w.length); k++) sb.append(k > 0 ? " " : "").append(w[k]);
            String lbl = "صفحة " + b.pages.get(i).page + (sb.length() > 0 ? " — " + sb + (w.length > 7 ? "…" : "") : "");
            b.toc.add(new Book.Toc(i, 1, lbl));
        }
    }

    // ======================================================================
    // أدوات
    // ======================================================================
    /** يجمع الفقرات في صفحات بحجم مناسب للشاشة، ويسجّل العناوين والحواشي. */
    static class Pager {
        final Book book;
        final int target;
        boolean collectHeadings;
        final StringBuilder body = new StringBuilder(), foot = new StringBuilder();
        String label = "", part = "";

        Pager(Book b, int target) { this.book = b; this.target = target; }

        int index() { return book.pages.size(); }
        boolean hasContent() { return body.length() > 0 || foot.length() > 0; }

        void para(String s) {
            s = s.trim();
            if (s.isEmpty()) return;
            if (body.length() > 0 && body.length() + s.length() > target) breakPage();
            int pos = 0, n = s.length();
            while (n - pos > target * 3 / 2) { // فقرة طويلة جدًا: تُقسم عند مسافة (دون نسخ بقية النص كل مرة)
                int cut = s.lastIndexOf(' ', pos + target);
                if (cut < pos + target / 2) cut = pos + target;
                appendBody(s.substring(pos, cut).trim());
                breakPage();
                pos = cut;
            }
            appendBody(s.substring(pos).trim());
        }

        private void appendBody(String s) {
            if (body.length() > 0) body.append('\n');
            body.append(s);
        }

        void heading(int level, String s) {
            s = s.replaceAll("\\s+", " ").trim();
            if (s.isEmpty()) return;
            if (level <= 2 && body.length() > target / 3) breakPage();
            if (collectHeadings) book.toc.add(new Book.Toc(index(), level, s));
            appendBody(s);
        }

        void footnote(String s) {
            s = s.trim();
            if (s.isEmpty()) return;
            if (foot.length() > 0) foot.append('\n');
            foot.append(s);
        }

        void breakPage() {
            if (body.length() == 0 && foot.length() == 0) return;
            book.addPage(part, label, body.toString(), foot.toString());
            body.setLength(0);
            foot.setLength(0);
            label = "";
        }
    }

    private static String digits(String s) {
        StringBuilder sb = new StringBuilder();
        for (char c : s.toCharArray()) sb.append(c >= '٠' && c <= '٩' ? (char) ('0' + (c - '٠')) : c);
        return sb.toString();
    }

    private static int count(String s, String what) {
        int n = 0, i = 0;
        while ((i = s.indexOf(what, i)) >= 0) { n++; i += what.length(); }
        return n;
    }

    private static String tagText(String xml, String tag) {
        Matcher m = Pattern.compile("<(?:[a-zA-Z]+:)?" + tag + "[^>]*>([^<]*)</").matcher(xml);
        return m.find() ? Markup.decodeEntities(m.group(1)).trim() : "";
    }

    public static String baseName(String name) {
        String n = name.contains("/") ? name.substring(name.lastIndexOf('/') + 1) : name;
        int dot = n.lastIndexOf('.');
        return (dot > 0 ? n.substring(0, dot) : n).replace('_', ' ').trim();
    }

    static String dirOf(String path) {
        int s = path.lastIndexOf('/');
        return s < 0 ? "" : path.substring(0, s + 1);
    }

    static String resolve(String dir, String href) {
        if (href == null) return "";
        try { href = java.net.URLDecoder.decode(href.replace("+", "%2B"), "UTF-8"); } catch (Exception ignored) { }
        String frag = "";
        int h = href.indexOf('#');
        if (h >= 0) { frag = href.substring(h); href = href.substring(0, h); }
        if (href.isEmpty()) return frag;
        String full = href.startsWith("/") ? href.substring(1) : dir + href;
        List<String> parts = new ArrayList<>();
        for (String p : full.split("/")) {
            if (p.isEmpty() || p.equals(".")) continue;
            if (p.equals("..")) { if (!parts.isEmpty()) parts.remove(parts.size() - 1); }
            else parts.add(p);
        }
        StringBuilder sb = new StringBuilder();
        for (String p : parts) sb.append(sb.length() > 0 ? "/" : "").append(p);
        return sb + frag;
    }

    /** صورة الغلاف: عنصر خصائصه cover-image، أو المذكور في meta name="cover"، أو صورة اسمها cover */
    static byte[] epubCover(ZipFile z, Map<String, String[]> items, String metaId) {
        String path = null;
        for (String[] it : items.values()) if (it[2] != null && it[2].contains("cover-image")) { path = it[0]; break; }
        if (path == null && metaId != null && !metaId.isEmpty() && items.containsKey(metaId)) path = items.get(metaId)[0];
        if (path == null) for (String[] it : items.values())
            if (it[1] != null && it[1].startsWith("image/") && it[0].toLowerCase(Locale.ROOT).contains("cover")) { path = it[0]; break; }
        if (path == null) return null;
        try {
            java.util.zip.ZipEntry e = z.getEntry(path);
            if (e == null || e.getSize() > 4_000_000) return null;
            try (InputStream is = z.getInputStream(e)) { return readAll(is); }
        } catch (Exception ex) { return null; }
    }

    static String zipText(ZipFile z, String path) throws IOException {
        ZipEntry e = z.getEntry(path);
        if (e == null) {
            // أسماء بترميز مختلف أو حالة أحرف مختلفة
            for (Enumeration<? extends ZipEntry> en = z.entries(); en.hasMoreElements(); ) {
                ZipEntry c = en.nextElement();
                if (c.getName().equalsIgnoreCase(path)) { e = c; break; }
            }
        }
        if (e == null) return null;
        try (InputStream in = z.getInputStream(e)) { return decode(readAll(in)); }
    }

    public static byte[] readAll(File f) throws IOException {
        try (InputStream in = new FileInputStream(f)) { return readAll(in); }
    }

    public static byte[] readAll(InputStream in) throws IOException {
        ByteArrayOutputStream bo = new ByteArrayOutputStream();
        byte[] buf = new byte[65536];
        int n;
        while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
        return bo.toByteArray();
    }

    /** يفك ترميز النص: UTF-8 أو UTF-16 أو (للملفات العربية القديمة) Windows-1256. */
    public static String decode(byte[] b) {
        if (b.length >= 3 && (b[0] & 0xFF) == 0xEF && (b[1] & 0xFF) == 0xBB && (b[2] & 0xFF) == 0xBF)
            return new String(b, 3, b.length - 3, StandardCharsets.UTF_8);
        if (b.length >= 2 && (b[0] & 0xFF) == 0xFF && (b[1] & 0xFF) == 0xFE) return new String(b, 2, b.length - 2, StandardCharsets.UTF_16LE);
        if (b.length >= 2 && (b[0] & 0xFF) == 0xFE && (b[1] & 0xFF) == 0xFF) return new String(b, 2, b.length - 2, StandardCharsets.UTF_16BE);
        try {
            return StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(b)).toString();
        } catch (CharacterCodingException e) {
            String head = new String(b, 0, Math.min(b.length, 2048), StandardCharsets.ISO_8859_1).toLowerCase(Locale.ROOT);
            Matcher m = Pattern.compile("charset\\s*=\\s*[\"']?([a-z0-9_\\-]+)").matcher(head);
            if (m.find()) {
                try { return new String(b, Charset.forName(m.group(1))); } catch (Exception ignored) { }
            }
            try { return new String(b, Charset.forName("windows-1256")); }
            catch (Exception ex) { return new String(b, StandardCharsets.ISO_8859_1); }
        }
    }
}
