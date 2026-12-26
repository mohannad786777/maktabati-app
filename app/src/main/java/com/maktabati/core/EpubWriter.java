package com.maktabati.core;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.zip.CRC32;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * يكتب كتابًا (أو جزءًا منه) بصيغة EPUB 3 عربية من اليمين إلى اليسار، مع فهرس nav وncx،
 * لإرساله إلى ElevenReader أو أي قارئ آخر. الحواشي اختيارية.
 */
public final class EpubWriter {
    private EpubWriter() { }

    public static class Options {
        public int from = 0, to = -1;        // نطاق الصفحات (to شامل؛ -1 = حتى النهاية)
        public boolean footnotes = false;    // إدراج الحواشي
        public boolean pageNumbers = false;  // إظهار أرقام الصفحات
        public String title;                 // عنوان مختلف للجزء المرسل
        public String card;                  // بطاقة الكتاب: صفحة أولى «بطاقة الكتاب»، وتُحفظ في الوصف (dc:description) فتعود عند الاستيراد
    }

    public interface PageSource {
        int count();
        Book.Page page(int i) throws IOException;
    }

    /** كل مدخل فهرس داخل النطاق يبدأ ملفًا جديدًا؛ وإن لم يوجد فهرس يُقسم الكتاب كل 40 صفحة. */
    public static void write(String title, String author, List<Book.Toc> toc, PageSource src, Options o, OutputStream os)
            throws IOException {
        int last = o.to < 0 ? src.count() - 1 : Math.min(o.to, src.count() - 1);
        int first = Math.max(0, Math.min(o.from, last));
        List<Book.Toc> inRange = new ArrayList<>();
        for (Book.Toc t : toc) if (t.page >= first && t.page <= last) inRange.add(t);
        // بداية كل ملف: الصفحة الأولى، ثم صفحة كل عنوان (دون تكرار)
        List<Integer> starts = new ArrayList<>();
        starts.add(first);
        if (!inRange.isEmpty()) {
            for (Book.Toc t : inRange) if (!starts.contains(t.page)) starts.add(t.page);
        } else {
            for (int p = first + 40; p <= last; p += 40) starts.add(p);
        }
        java.util.Collections.sort(starts);
        String bookTitle = o.title != null && !o.title.isEmpty() ? o.title : title;
        String uid = "urn:uuid:" + UUID.nameUUIDFromBytes((bookTitle + first + last).getBytes(StandardCharsets.UTF_8));

        ZipOutputStream z = new ZipOutputStream(os);
        // mimetype أولًا ودون ضغط (شرط في صيغة EPUB)
        byte[] mt = "application/epub+zip".getBytes(StandardCharsets.US_ASCII);
        ZipEntry me = new ZipEntry("mimetype");
        me.setMethod(ZipEntry.STORED);
        me.setSize(mt.length);
        me.setCompressedSize(mt.length);
        CRC32 crc = new CRC32();
        crc.update(mt);
        me.setCrc(crc.getValue());
        z.putNextEntry(me);
        z.write(mt);
        z.closeEntry();
        put(z, "META-INF/container.xml", "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n"
                + "<container version=\"1.0\" xmlns=\"urn:oasis:names:tc:opendocument:xmlns:container\">"
                + "<rootfiles><rootfile full-path=\"OEBPS/content.opf\" media-type=\"application/oebps-package+xml\"/></rootfiles></container>");
        put(z, "OEBPS/style.css", "body{direction:rtl;text-align:justify;line-height:1.9;font-family:serif;margin:0 4%;}"
                + "h1,h2,h3{text-align:center;line-height:1.5;}p{margin:0 0 .6em 0;text-indent:0;}"
                + ".pn{text-align:center;color:#888;font-size:.8em;margin:1em 0;}"
                + ".fn{font-size:.85em;color:#555;border-top:1px solid #bbb;padding-top:.3em;margin-top:.8em;}");

        StringBuilder manifest = new StringBuilder(), spine = new StringBuilder();
        List<String> files = new ArrayList<>();
        boolean hasCard = o.card != null && !o.card.trim().isEmpty();
        if (hasCard) {
            StringBuilder x = new StringBuilder(head(bookTitle)).append("<h1 id=\"card\">بطاقة الكتاب</h1>\n");
            for (String line : o.card.replace("\r", "").split("\n")) if (!line.trim().isEmpty()) x.append("<p>").append(esc(line.trim())).append("</p>\n");
            x.append("</body></html>");
            put(z, "OEBPS/card.xhtml", x.toString());
            manifest.append("<item id=\"card\" href=\"card.xhtml\" media-type=\"application/xhtml+xml\"/>\n");
            spine.append("<itemref idref=\"card\"/>\n");
        }
        for (int f = 0; f < starts.size(); f++) {
            int s = starts.get(f), e = f + 1 < starts.size() ? starts.get(f + 1) - 1 : last;
            String name = String.format(java.util.Locale.ROOT, "c%04d.xhtml", f + 1);
            files.add(name);
            StringBuilder x = new StringBuilder();
            x.append(head(bookTitle));
            for (int p = s; p <= e; p++) {
                Book.Page pg = src.page(p);
                // عناوين هذه الصفحة
                List<String> titles = new ArrayList<>();
                int lvl = 2;
                for (Book.Toc t : inRange) if (t.page == p) { titles.add(t.title); lvl = Math.min(3, Math.max(1, t.level)); }
                boolean titleDone = false;
                for (String line : pg.body.split("\n")) {
                    String l = line.trim();
                    if (l.isEmpty()) continue;
                    if (!titleDone && titles.contains(l)) {
                        x.append("<h").append(lvl).append(" id=\"p").append(p).append("\">").append(esc(l)).append("</h").append(lvl).append(">\n");
                        titleDone = true;
                    } else {
                        x.append("<p").append(titleDone || p != s ? "" : " id=\"p" + p + "\"").append(">").append(esc(l)).append("</p>\n");
                        titleDone = true;
                    }
                }
                if (o.footnotes && !pg.foot.trim().isEmpty()) {
                    x.append("<div class=\"fn\">");
                    for (String line : pg.foot.split("\n")) if (!line.trim().isEmpty()) x.append("<p>").append(esc(line.trim())).append("</p>");
                    x.append("</div>\n");
                }
                if (o.pageNumbers) x.append("<p class=\"pn\">[").append(esc(pg.part.isEmpty() ? "" : "ج" + pg.part + " ")).append("ص ").append(esc(pg.page)).append("]</p>\n");
            }
            x.append("</body></html>");
            put(z, "OEBPS/" + name, x.toString());
            manifest.append("<item id=\"c").append(f + 1).append("\" href=\"").append(name).append("\" media-type=\"application/xhtml+xml\"/>\n");
            spine.append("<itemref idref=\"c").append(f + 1).append("\"/>\n");
        }

        // الفهرس
        StringBuilder nav = new StringBuilder(), ncx = new StringBuilder();
        nav.append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n<!DOCTYPE html>\n<html xmlns=\"http://www.w3.org/1999/xhtml\" "
                + "xmlns:epub=\"http://www.idpf.org/2007/ops\" xml:lang=\"ar\" lang=\"ar\" dir=\"rtl\"><head><meta charset=\"UTF-8\"/><title>")
                .append(esc(bookTitle)).append("</title></head><body><nav epub:type=\"toc\" id=\"toc\"><h1>الفهرس</h1>\n");
        List<Book.Toc> entries = new ArrayList<>(inRange);
        if (entries.isEmpty()) {
            for (int f = 0; f < starts.size(); f++) entries.add(new Book.Toc(starts.get(f), 1, "صفحة " + src.page(starts.get(f)).page));
        }
        int depth = 0, play = hasCard ? 1 : 0;
        StringBuilder ncxNav = new StringBuilder();
        if (hasCard) ncxNav.append("<navPoint id=\"n0\" playOrder=\"1\"><navLabel><text>بطاقة الكتاب</text></navLabel><content src=\"card.xhtml\"/></navPoint>");
        int ncxOpen = 0;
        for (Book.Toc t : entries) {
            int file = 0;
            for (int f = 0; f < starts.size(); f++) if (starts.get(f) <= t.page) file = f;
            String href = files.get(file) + "#p" + t.page;
            if (starts.get(file) == t.page) href = files.get(file);
            int lv = Math.max(1, Math.min(depth + 1, t.level));
            if (lv > depth) { while (depth < lv) { nav.append("<ol>"); depth++; } }
            else { nav.append("</li>"); while (depth > lv) { nav.append("</ol></li>"); depth--; } }
            nav.append("<li><a href=\"").append(href).append("\">").append(esc(t.title)).append("</a>");
            while (ncxOpen >= lv) { ncxNav.append("</navPoint>"); ncxOpen--; }
            play++;
            ncxNav.append("<navPoint id=\"n").append(play).append("\" playOrder=\"").append(play).append("\"><navLabel><text>")
                    .append(esc(t.title)).append("</text></navLabel><content src=\"").append(href).append("\"/>");
            ncxOpen++;
            while (ncxOpen < lv) ncxOpen++;
        }
        if (depth > 0) { nav.append("</li>"); while (depth > 1) { nav.append("</ol></li>"); depth--; } nav.append("</ol>"); }
        while (ncxOpen > 0) { ncxNav.append("</navPoint>"); ncxOpen--; }
        nav.append("</nav></body></html>");
        if (hasCard) { // «بطاقة الكتاب» أول مدخل في الفهرس
            int k = nav.indexOf("<h1>الفهرس</h1>\n<ol>");
            if (k >= 0) nav.insert(k + "<h1>الفهرس</h1>\n<ol>".length(), "<li><a href=\"card.xhtml\">بطاقة الكتاب</a></li>");
        }
        put(z, "OEBPS/nav.xhtml", nav.toString());
        ncx.append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n<ncx xmlns=\"http://www.daisy.org/z3986/2005/ncx/\" version=\"2005-1\" xml:lang=\"ar\">"
                + "<head><meta name=\"dtb:uid\" content=\"").append(uid).append("\"/></head><docTitle><text>").append(esc(bookTitle))
                .append("</text></docTitle><navMap>").append(ncxNav).append("</navMap></ncx>");
        put(z, "OEBPS/toc.ncx", ncx.toString());

        String opf = "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n"
                + "<package xmlns=\"http://www.idpf.org/2007/opf\" version=\"3.0\" unique-identifier=\"uid\" xml:lang=\"ar\" dir=\"rtl\">"
                + "<metadata xmlns:dc=\"http://purl.org/dc/elements/1.1/\"><dc:identifier id=\"uid\">" + uid + "</dc:identifier>"
                + "<dc:title>" + esc(bookTitle) + "</dc:title>"
                + (author == null || author.isEmpty() ? "" : "<dc:creator>" + esc(author) + "</dc:creator>")
                + (hasCard ? "<dc:description>" + esc(o.card.trim()) + "</dc:description>" : "")
                + "<dc:language>ar</dc:language><meta property=\"dcterms:modified\">2026-01-01T00:00:00Z</meta></metadata>"
                + "<manifest><item id=\"nav\" href=\"nav.xhtml\" media-type=\"application/xhtml+xml\" properties=\"nav\"/>"
                + "<item id=\"ncx\" href=\"toc.ncx\" media-type=\"application/x-dtbncx+xml\"/>"
                + "<item id=\"css\" href=\"style.css\" media-type=\"text/css\"/>\n" + manifest + "</manifest>"
                + "<spine toc=\"ncx\" page-progression-direction=\"rtl\">\n" + spine + "</spine></package>";
        put(z, "OEBPS/content.opf", opf);
        z.finish();
    }

    /** نص عادي للمشاركة (TXT) بالترتيب نفسه. */
    public static void writeText(String title, List<Book.Toc> toc, PageSource src, Options o, OutputStream os) throws IOException {
        int last = o.to < 0 ? src.count() - 1 : Math.min(o.to, src.count() - 1);
        int first = Math.max(0, Math.min(o.from, last));
        StringBuilder sb = new StringBuilder();
        sb.append(o.title != null && !o.title.isEmpty() ? o.title : title).append("\n\n");
        for (int p = first; p <= last; p++) {
            Book.Page pg = src.page(p);
            sb.append(pg.body.trim()).append("\n\n");
            if (o.footnotes && !pg.foot.trim().isEmpty()) sb.append("__________\n").append(pg.foot.trim()).append("\n\n");
            if (o.pageNumbers) sb.append("[ص ").append(pg.page).append("]\n\n");
            if (sb.length() > 1 << 20) { os.write(sb.toString().getBytes(StandardCharsets.UTF_8)); sb.setLength(0); }
        }
        os.write(sb.toString().getBytes(StandardCharsets.UTF_8));
        os.flush();
    }

    private static String head(String title) {
        return "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n<!DOCTYPE html>\n<html xmlns=\"http://www.w3.org/1999/xhtml\" xml:lang=\"ar\" lang=\"ar\" dir=\"rtl\">"
                + "<head><meta charset=\"UTF-8\"/><title>" + esc(title) + "</title><link rel=\"stylesheet\" href=\"style.css\" type=\"text/css\"/></head><body dir=\"rtl\">\n";
    }

    private static void put(ZipOutputStream z, String name, String content) throws IOException {
        z.putNextEntry(new ZipEntry(name));
        z.write(content.getBytes(StandardCharsets.UTF_8));
        z.closeEntry();
    }

    static String esc(String s) {
        StringBuilder sb = new StringBuilder(s.length() + 16);
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            switch (c) {
                case '&': sb.append("&amp;"); break;
                case '<': sb.append("&lt;"); break;
                case '>': sb.append("&gt;"); break;
                case '"': sb.append("&quot;"); break;
                default:
                    if (c < 0x20 && c != '\n' && c != '\t') continue;
                    sb.append(c);
            }
        }
        return sb.toString();
    }
}
