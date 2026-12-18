package com.maktabati.core;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * يكتب كتابًا ملف Word حقيقيًا (docx): العناوين بأنماط «عنوان 1-3» فيبني منها Word فهرسه وجزء التنقل،
 * والمتن من اليمين بخط Traditional Arabic، والحواشي بعد فاصل بخط أصغر، وأرقام صفحات المطبوع اختيارية.
 * بلا مكتبات خارجية: ZIP وXML فقط، فيعمل في الأندرويد والويندوز.
 */
public final class DocxWriter {
    public static class Options {
        public int from = 0, to = -1;
        public boolean footnotes = true, toc = true, pageNumbers = true, pageBreaks = false;
        public String font = "Traditional Arabic";
        public int size = 16; // بالنقطة
        public String title;
    }

    private DocxWriter() { }

    public static void write(String title, String author, String info, List<Book.Toc> toc, EpubWriter.PageSource src, Options o, OutputStream os) throws IOException {
        int n = src.count();
        int to = o.to < 0 || o.to >= n ? n - 1 : o.to;
        int from = Math.max(0, Math.min(o.from, to));
        Map<Integer, List<Book.Toc>> heads = new HashMap<>();
        if (o.toc && toc != null) for (Book.Toc t : toc) {
            if (t.page < from || t.page > to || t.title == null || t.title.trim().isEmpty()) continue;
            heads.computeIfAbsent(t.page, k -> new ArrayList<>()).add(t);
        }
        StringBuilder x = new StringBuilder(1 << 16);
        x.append("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>\n<w:document xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\"><w:body>");
        String t0 = o.title == null || o.title.isEmpty() ? title : o.title;
        para(x, "Title", t0);
        if (author != null && !author.trim().isEmpty()) para(x, "Subtitle", author.trim());
        if (info != null && !info.trim().isEmpty()) for (String l : info.split("\n")) if (!l.trim().isEmpty() && !l.startsWith("http")) para(x, "Info", l.trim());
        if (o.toc && !heads.isEmpty()) {
            // حقل فهرس يحدّثه Word عند الفتح (يسأل المستخدم مرة)
            x.append("<w:p><w:pPr><w:pStyle w:val=\"TOCHeading\"/></w:pPr>").append(run("فهرس الموضوعات")).append("</w:p>");
            x.append("<w:p><w:r><w:fldChar w:fldCharType=\"begin\" w:dirty=\"true\"/></w:r><w:r><w:instrText xml:space=\"preserve\"> TOC \\o \"1-3\" \\h \\z \\u </w:instrText></w:r><w:r><w:fldChar w:fldCharType=\"separate\"/></w:r>")
                    .append(run("(افتح الملف في Word ووافق على تحديث الحقول ليظهر الفهرس بأرقام صفحاته)"))
                    .append("<w:r><w:fldChar w:fldCharType=\"end\"/></w:r></w:p>");
        }
        x.append("<w:p><w:r><w:br w:type=\"page\"/></w:r></w:p>");
        for (int i = from; i <= to; i++) {
            Book.Page p = src.page(i);
            if (p == null) continue;
            if (o.pageBreaks && i > from) x.append("<w:p><w:r><w:br w:type=\"page\"/></w:r></w:p>");
            List<Book.Toc> hs = heads.get(i);
            if (hs != null) for (Book.Toc h : hs) para(x, "Heading" + Math.max(1, Math.min(3, h.level)), h.title.trim());
            String body = p.body == null ? "" : p.body;
            java.util.Set<String> hn = new java.util.HashSet<>();
            if (hs != null) for (Book.Toc h : hs) hn.add(Arabic.indexForm(h.title));
            boolean lead = true;
            for (String l : body.split("\n")) {
                String s = l.trim();
                if (s.isEmpty()) continue;
                if (lead && !hn.isEmpty() && hn.contains(Arabic.indexForm(s))) continue; // العنوان مكتوب فوقه بنمطه
                lead = false;
                para(x, null, s);
            }
            String foot = p.foot == null ? "" : p.foot.trim();
            if (o.footnotes && !foot.isEmpty()) {
                para(x, "FootSep", "ـــــــــــــــ");
                for (String l : foot.split("\n")) { String s = l.trim(); if (!s.isEmpty()) para(x, "FootText", s); }
            }
            if (o.pageNumbers && p.page != null && !p.page.isEmpty()) {
                String part = p.part == null ? "" : p.part.trim();
                para(x, "PageNum", "[" + (part.isEmpty() ? "" : "ج " + part + " / ") + "ص " + p.page + "]");
            }
        }
        x.append("<w:sectPr><w:pgSz w:w=\"11906\" w:h=\"16838\"/><w:pgMar w:top=\"1134\" w:right=\"1134\" w:bottom=\"1134\" w:left=\"1134\" w:header=\"708\" w:footer=\"708\" w:gutter=\"0\"/><w:bidi/></w:sectPr></w:body></w:document>");

        ZipOutputStream z = new ZipOutputStream(os);
        put(z, "[Content_Types].xml", "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>\n<Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\">"
                + "<Default Extension=\"rels\" ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/><Default Extension=\"xml\" ContentType=\"application/xml\"/>"
                + "<Override PartName=\"/word/document.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml\"/>"
                + "<Override PartName=\"/word/styles.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.wordprocessingml.styles+xml\"/>"
                + "<Override PartName=\"/word/settings.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.wordprocessingml.settings+xml\"/>"
                + "<Override PartName=\"/docProps/core.xml\" ContentType=\"application/vnd.openxmlformats-package.core-properties+xml\"/></Types>");
        put(z, "_rels/.rels", "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>\n<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">"
                + "<Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument\" Target=\"word/document.xml\"/>"
                + "<Relationship Id=\"rId2\" Type=\"http://schemas.openxmlformats.org/package/2006/relationships/metadata/core-properties\" Target=\"docProps/core.xml\"/></Relationships>");
        put(z, "word/_rels/document.xml.rels", "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>\n<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">"
                + "<Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles\" Target=\"styles.xml\"/>"
                + "<Relationship Id=\"rId2\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/settings\" Target=\"settings.xml\"/></Relationships>");
        put(z, "docProps/core.xml", "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>\n<cp:coreProperties xmlns:cp=\"http://schemas.openxmlformats.org/package/2006/metadata/core-properties\" xmlns:dc=\"http://purl.org/dc/elements/1.1/\">"
                + "<dc:title>" + esc(t0) + "</dc:title><dc:creator>" + esc(author == null ? "" : author) + "</dc:creator><dc:language>ar</dc:language></cp:coreProperties>");
        put(z, "word/settings.xml", "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>\n<w:settings xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\">"
                + (o.toc && !heads.isEmpty() ? "<w:updateFields w:val=\"true\"/>" : "") + "<w:defaultTabStop w:val=\"720\"/><w:themeFontLang w:val=\"en-US\" w:bidi=\"ar-SA\"/></w:settings>");
        put(z, "word/styles.xml", styles(o));
        put(z, "word/document.xml", x.toString());
        z.finish();
    }

    private static String styles(Options o) {
        int sz = Math.max(8, Math.min(40, o.size)) * 2;
        String f = esc(o.font);
        StringBuilder s = new StringBuilder("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>\n<w:styles xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\">");
        s.append("<w:docDefaults><w:rPrDefault><w:rPr><w:rFonts w:ascii=\"").append(f).append("\" w:hAnsi=\"").append(f).append("\" w:cs=\"").append(f).append("\"/>")
                .append("<w:sz w:val=\"").append(sz).append("\"/><w:szCs w:val=\"").append(sz).append("\"/><w:rtl/><w:lang w:val=\"ar-SA\" w:bidi=\"ar-SA\"/></w:rPr></w:rPrDefault>")
                .append("<w:pPrDefault><w:pPr><w:bidi/><w:jc w:val=\"both\"/><w:spacing w:after=\"60\" w:line=\"276\" w:lineRule=\"auto\"/></w:pPr></w:pPrDefault></w:docDefaults>");
        s.append("<w:style w:type=\"paragraph\" w:default=\"1\" w:styleId=\"Normal\"><w:name w:val=\"Normal\"/><w:qFormat/></w:style>");
        style(s, "Title", "Title", sz + 20, true, "center", 0, null, 240);
        style(s, "Subtitle", "Subtitle", sz + 4, false, "center", 0, "555555", 120);
        style(s, "Info", "Info", sz - 6, false, "center", 0, "555555", 0);
        style(s, "TOCHeading", "TOC Heading", sz + 6, true, "center", 0, null, 240);
        style(s, "Heading1", "heading 1", sz + 10, true, "right", 1, "7A5A1E", 240);
        style(s, "Heading2", "heading 2", sz + 6, true, "right", 2, "7A5A1E", 160);
        style(s, "Heading3", "heading 3", sz + 4, true, "right", 3, "7A5A1E", 120);
        style(s, "FootSep", "Footnote Separator", sz - 8, false, "right", 0, "888888", 60);
        style(s, "FootText", "Footnote Text", sz - 6, false, "both", 0, "333333", 0);
        style(s, "PageNum", "Page Number Mark", sz - 8, false, "left", 0, "999999", 0);
        return s.append("</w:styles>").toString();
    }

    private static void style(StringBuilder s, String id, String name, int sz, boolean bold, String jc, int outline, String color, int before) {
        s.append("<w:style w:type=\"paragraph\" w:styleId=\"").append(id).append("\"><w:name w:val=\"").append(name).append("\"/><w:basedOn w:val=\"Normal\"/><w:next w:val=\"Normal\"/><w:qFormat/>")
                .append("<w:pPr>").append(outline > 0 ? "<w:keepNext/>" : "").append("<w:spacing w:before=\"").append(before).append("\" w:after=\"60\"/><w:bidi/><w:jc w:val=\"").append(jc).append("\"/>")
                .append(outline > 0 ? "<w:outlineLvl w:val=\"" + (outline - 1) + "\"/>" : "").append("</w:pPr><w:rPr>")
                .append(bold ? "<w:b/><w:bCs/>" : "").append(color == null ? "" : "<w:color w:val=\"" + color + "\"/>")
                .append("<w:sz w:val=\"").append(sz).append("\"/><w:szCs w:val=\"").append(sz).append("\"/></w:rPr></w:style>");
    }

    private static void para(StringBuilder x, String style, String text) {
        x.append("<w:p><w:pPr>");
        if (style != null) x.append("<w:pStyle w:val=\"").append(style).append("\"/>");
        x.append("<w:bidi/></w:pPr>").append(run(text)).append("</w:p>");
    }

    private static String run(String text) {
        return "<w:r><w:rPr><w:rtl/></w:rPr><w:t xml:space=\"preserve\">" + esc(text) + "</w:t></w:r>";
    }

    private static void put(ZipOutputStream z, String name, String content) throws IOException {
        z.putNextEntry(new ZipEntry(name));
        z.write(content.getBytes(StandardCharsets.UTF_8));
        z.closeEntry();
    }

    /** XML آمن: يحذف المحارف التي لا يقبلها XML ويُهرّب الباقي */
    static String esc(String s) {
        if (s == null) return "";
        StringBuilder b = new StringBuilder(s.length() + 16);
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '&') b.append("&amp;");
            else if (c == '<') b.append("&lt;");
            else if (c == '>') b.append("&gt;");
            else if (c == '"') b.append("&quot;");
            else if (c < 0x20 && c != '\t') continue;
            else if (c == 0xFFFE || c == 0xFFFF) continue;
            else if (Character.isSurrogate(c)) { if (Character.isHighSurrogate(c) && i + 1 < s.length() && Character.isLowSurrogate(s.charAt(i + 1))) { b.append(c).append(s.charAt(++i)); } }
            else b.append(c);
        }
        return b.toString();
    }
}
