package com.maktabati.core;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** بناء كتاب من نص ملصوق (مقال) أو من تفريغ يوتيوب، مع صفحات وفهرس. */
public final class TextBook {
    private TextBook() { }

    private static final int TARGET = 2200;

    /** مقال: الفقرات تُحفظ كما هي، والأسطر القصيرة المنفردة تصير عناوين في الفهرس */
    public static Book article(String title, String text, String source) {
        Book b = new Book();
        b.title = title == null || title.trim().isEmpty() ? "مقال بلا عنوان" : title.trim();
        b.format = "article";
        b.source = source == null ? "" : source;
        b.info = source == null || source.isEmpty() ? "مقال محفوظ في «مقالاتي»" : "المصدر: " + source;
        String t = text == null ? "" : text.replace("\r\n", "\n").replace('\r', '\n');
        StringBuilder page = new StringBuilder();
        b.toc.add(new Book.Toc(0, 1, b.title));
        String[] lines = t.split("\n");
        for (int i = 0; i < lines.length; i++) {
            String l = lines[i].trim();
            if (l.isEmpty()) { if (page.length() > 0 && page.charAt(page.length() - 1) != '\n') page.append('\n'); continue; }
            boolean prevBlank = i == 0 || lines[i - 1].trim().isEmpty();
            boolean nextBlank = i == lines.length - 1 || lines[i + 1].trim().isEmpty();
            String plain = Arabic.stripDiacritics(l);
            boolean heading = l.length() < 70 && plain.split("\\s+").length <= 10 && prevBlank && nextBlank
                    && ".،,؛!؟?:»)".indexOf(plain.charAt(plain.length() - 1)) < 0 && i > 0;
            if (page.length() > 0 && page.length() + l.length() > TARGET) { flush(b, page); }
            if (heading) b.toc.add(new Book.Toc(b.pages.size(), 2, l));
            if (page.length() > 0 && page.charAt(page.length() - 1) != '\n') page.append('\n');
            page.append(l).append('\n');
        }
        flush(b, page);
        if (b.pages.isEmpty()) b.addPage("", "1", "", "");
        b.tocKind = b.toc.size() > 1 ? "headings" : "auto";
        return b;
    }

    private static void flush(Book b, StringBuilder page) {
        String s = page.toString().trim();
        page.setLength(0);
        if (s.isEmpty()) return;
        b.addPage("", String.valueOf(b.pages.size() + 1), s, "");
    }

    // ------------------------------------------------------------------ تفريغات يوتيوب
    public static final class Seg {
        public final long ms; public final String text; public final boolean word;
        public Seg(long ms, String text, boolean word) { this.ms = ms; this.text = text; this.word = word; }
    }

    public static final class Chapter {
        public final long ms; public final String title;
        public Chapter(long ms, String title) { this.ms = ms; this.title = title; }
    }

    public static String stamp(long ms) {
        long s = ms / 1000, h = s / 3600, m = (s % 3600) / 60, sec = s % 60;
        return h > 0 ? String.format(Locale.ROOT, "%d:%02d:%02d", h, m, sec) : String.format(Locale.ROOT, "%02d:%02d", m, sec);
    }

    /** يستخرج الفصول من وصف الفيديو: أسطر تبدأ بتوقيت مثل 00:00 أو 1:02:03 */
    public static List<Chapter> chapters(String description) {
        List<Chapter> out = new ArrayList<>();
        if (description == null) return out;
        java.util.regex.Pattern p = java.util.regex.Pattern.compile("^\\s*[\\-–•▶]*\\s*(?:(\\d{1,2}):)?(\\d{1,2}):(\\d{2})\\s*[\\-–:|)]*\\s*(.{2,90})$");
        for (String l : description.split("\n")) {
            java.util.regex.Matcher m = p.matcher(l.trim());
            if (!m.find()) continue;
            long h = m.group(1) == null ? 0 : Long.parseLong(m.group(1));
            long ms = (h * 3600 + Long.parseLong(m.group(2)) * 60 + Long.parseLong(m.group(3))) * 1000;
            out.add(new Chapter(ms, m.group(4).trim()));
        }
        // فصول يوتيوب تبدأ من الصفر وعددها اثنان فأكثر
        if (out.size() < 2 || out.get(0).ms != 0) out.clear();
        return out;
    }

    /**
     * withTiming: كل فقرة تبدأ بتوقيتها [mm:ss]، وطولها words كلمة: بالضبط في التفريغ الآلي (توقيت لكل كلمة)،
     * وعند أقرب نهاية سطر حقيقية في التفريغ المكتوب.
     */
    public static Book youtube(String title, String channel, String url, List<Seg> segs, List<Chapter> chapters,
                               boolean withTiming, int words, boolean auto) {
        Book b = new Book();
        b.title = title == null || title.isEmpty() ? "تفريغ يوتيوب" : title;
        b.author = channel == null ? "" : channel;
        b.format = "youtube";
        b.source = url;
        b.info = "تفريغ من يوتيوب: " + url + "\nنوع التفريغ: " + (auto ? "آلي من يوتيوب" : "كتبه صاحب القناة") + (withTiming ? "\nبالتوقيت: كل فقرة " + words + " كلمة تقريبًا" : "");
        List<long[]> starts = new ArrayList<>();     // بداية كل فقرة
        List<String> paras = new ArrayList<>();
        StringBuilder cur = new StringBuilder();
        long curStart = -1;
        int count = 0;
        int limit = withTiming ? Math.max(5, words) : 70;
        for (Seg s : segs) {
            String t = s.text.replace('\n', ' ').trim();
            if (t.isEmpty()) continue;
            if (curStart < 0) curStart = s.ms;
            String[] ws = t.split("\\s+");
            if (s.word || !withTiming && auto) {
                // كلمة بكلمة: القطع بالضبط عند العدد
                for (String w : ws) {
                    if (curStart < 0) curStart = s.ms;
                    cur.append(cur.length() > 0 ? " " : "").append(w);
                    count++;
                    if (count >= limit) { paras.add(cur.toString()); starts.add(new long[]{curStart}); cur.setLength(0); count = 0; curStart = -1; }
                }
            } else {
                cur.append(cur.length() > 0 ? " " : "").append(t);
                count += ws.length;
                boolean sentenceEnd = t.endsWith(".") || t.endsWith("؟") || t.endsWith("?") || t.endsWith("!");
                if (count >= limit && (withTiming || sentenceEnd || count >= limit * 2)) {
                    paras.add(cur.toString()); starts.add(new long[]{curStart}); cur.setLength(0); count = 0; curStart = -1;
                }
            }
        }
        if (cur.length() > 0) { paras.add(cur.toString()); starts.add(new long[]{Math.max(0, curStart)}); }
        // الصفحات والفهرس (الفصول)
        StringBuilder page = new StringBuilder();
        int ch = 0;
        for (int i = 0; i < paras.size(); i++) {
            long ms = starts.get(i)[0];
            String head = null;
            while (chapters != null && ch < chapters.size() && chapters.get(ch).ms <= ms + 1500) {
                head = chapters.get(ch).title;
                ch++;
            }
            String para = (withTiming ? "[" + stamp(ms) + "] " : "") + paras.get(i);
            if (page.length() > 0 && (page.length() + para.length() > TARGET || head != null && page.length() > TARGET / 3)) flush(b, page);
            if (head != null) {
                b.toc.add(new Book.Toc(b.pages.size(), 1, head));
                page.append(head).append("\n");
            }
            page.append(para).append("\n\n");
        }
        flush(b, page);
        if (b.pages.isEmpty()) b.addPage("", "1", "", "");
        if (b.toc.isEmpty()) {
            // بلا فصول: مدخل لكل خمس دقائق تقريبًا
            long next = 0;
            for (int p = 0; p < b.pages.size(); p++) {
                String body = b.pages.get(p).body;
                java.util.regex.Matcher m = java.util.regex.Pattern.compile("^\\[([0-9:]+)\\]").matcher(body);
                if (withTiming && m.find()) {
                    String ts = m.group(1);
                    long ms = parseStamp(ts);
                    if (ms >= next) { b.toc.add(new Book.Toc(p, 1, "الدقيقة " + ts)); next = ms + 5 * 60_000; }
                } else if (!withTiming && p % 5 == 0) b.toc.add(new Book.Toc(p, 1, "صفحة " + (p + 1)));
            }
            b.tocKind = "auto";
        } else b.tocKind = "original";
        return b;
    }

    private static final java.util.regex.Pattern STAMP_ALONE = java.util.regex.Pattern.compile("^\\[?(\\d{1,2}(?::\\d{2}){1,2})\\]?$");
    private static final java.util.regex.Pattern STAMP_LEAD = java.util.regex.Pattern.compile("^\\[?(\\d{1,2}(?::\\d{2}){1,2})\\]?\\s*[-–]?\\s+(.+)$");

    /**
     * تفريغ ملصوق باليد (كما يُنسخ من «عرض النص» في يوتيوب): سطر توقيت ثم سطر نص، أو توقيت في أول السطر، أو نص بلا توقيت.
     * hasTimes[0] يصبح true إن وُجدت توقيتات.
     */
    public static List<Seg> pasted(String raw, boolean[] hasTimes) {
        List<Seg> out = new ArrayList<>();
        long cur = -1;
        boolean times = false;
        if (raw == null) return out;
        for (String line : raw.replace("\r", "").split("\n")) {
            String t = line.trim();
            if (t.isEmpty()) continue;
            java.util.regex.Matcher a = STAMP_ALONE.matcher(t);
            if (a.find()) { cur = parseStamp(a.group(1)); times = true; continue; }
            java.util.regex.Matcher b = STAMP_LEAD.matcher(t);
            if (b.find()) { cur = parseStamp(b.group(1)); times = true; out.add(new Seg(cur, b.group(2).trim(), false)); continue; }
            out.add(new Seg(Math.max(0, cur), t, false));
        }
        if (hasTimes != null && hasTimes.length > 0) hasTimes[0] = times;
        return out;
    }

    public static long parseStamp(String ts) {
        String[] p = ts.split(":");
        long s = 0;
        for (String x : p) { try { s = s * 60 + Long.parseLong(x); } catch (Exception e) { return 0; } }
        return s * 1000;
    }
}
