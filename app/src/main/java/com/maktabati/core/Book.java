package com.maktabati.core;

import java.util.ArrayList;
import java.util.List;

/** كتاب بعد الاستيراد: صفحات (متن + حواشٍ) وفهرس. لا يعتمد على أندرويد. */
public class Book {
    public String title = "", author = "", info = "", format = "", source = "";
    /** original = فهرس الكتاب نفسه، auto = فهرس ولّده البرنامج */
    public String tocKind = "original";
    /** أُصلح آليًا على أنه محوَّل من صور (OcrFix) عند الاستيراد */
    public boolean ocrFixed;
    public final List<Page> pages = new ArrayList<>();
    public final List<Toc> toc = new ArrayList<>();
    public final List<String> notes = new ArrayList<>(); // ملاحظات الاستيراد (تحذيرات)
    /** صورة الغلاف الأصلية (EPUB) إن وُجدت */
    public byte[] cover;

    public static class Page {
        public String part = "", page = "", body = "", foot = "";
        public Page() { }
        public Page(String part, String page, String body, String foot) {
            this.part = part == null ? "" : part;
            this.page = page == null ? "" : page;
            this.body = body == null ? "" : body;
            this.foot = foot == null ? "" : foot;
        }
    }

    public static class Toc {
        public int page;   // ترتيب الصفحة (يبدأ من 0)
        public int level;  // 1، 2، 3…
        public String title;
        public Toc(int page, int level, String title) { this.page = page; this.level = level; this.title = title; }
    }

    public Page addPage(String part, String page, String body, String foot) {
        Page p = new Page(part, page, body, foot);
        pages.add(p);
        return p;
    }

    public long textLength() {
        long n = 0;
        for (Page p : pages) n += p.body.length() + p.foot.length();
        return n;
    }
}
