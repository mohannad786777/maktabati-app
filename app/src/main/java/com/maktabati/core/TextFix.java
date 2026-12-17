package com.maktabati.core;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * تنظيف نصوص الكتب المحوّلة (أدوات العربية، الوورد، التعرف الضوئي) وإعادة بناء الفقرات:
 * المحارف الخفية والرموز الغريبة والفراغات، والأسطر المكسورة (كلمة أو كلمتان في سطر)، والحروف المبعثرة،
 * وعلامات الترقيم المنفصلة في سطر وحدها. كل عملية تُحصى ليُعرض العدد قبل التطبيق.
 */
public final class TextFix {
    private TextFix() { }

    public static final class Stats {
        public int invisible, symbols, spaces, emptyLines, joined, fragments, stray, punct, pages;
        public void add(Stats o) { invisible += o.invisible; symbols += o.symbols; spaces += o.spaces; emptyLines += o.emptyLines; joined += o.joined; fragments += o.fragments; stray += o.stray; punct += o.punct; pages += o.pages; }
        public int total() { return invisible + symbols + spaces + emptyLines + joined + fragments + stray + punct; }
    }

    public static final class Options {
        public boolean clean = true;      // المحارف الخفية والرموز الغريبة والفراغات
        public boolean reflow = true;     // ربط الأسطر المكسورة في فقرات
        public boolean stray = true;      // الحروف المبعثرة: تُرد إلى مكانها أو تُحذف
        public boolean punct = true;      // علامات الترقيم المنفصلة تُلحق بما قبلها
    }

    static final Pattern INVIS = Pattern.compile("[\\u200B-\\u200F\\u202A-\\u202E\\u2060-\\u2064\\uFEFF\\u00AD\\u061C]");
    static final Pattern WORD_JUNK = Pattern.compile("(?i)(PAGE\\s*\\\\\\*\\s*MERGEFORMAT|HYPERLINK\\s+\"[^\"]*\"|\\bTOC\\s+\\\\o\\s+\"[^\"]*\"[^\\n]*|_Toc\\d+|PAGEREF\\s+_\\w+\\s*\\\\h|\\bMERGEFORMAT\\b)");
    static final Pattern ODD = Pattern.compile("[\\uF000-\\uF8FF\\u25A0-\\u25FF\\u2580-\\u259F\\uFFFD\\u0001-\\u0008\\u000B\\u000C\\u000E-\\u001F\\u2022\\u25CF\\u00B7\\u2219\\u2023\\u2043\\u204C\\u204D]");
    /** سطر كله رموز لا معنى لها */
    static final Pattern SYMBOL_LINE = Pattern.compile("^[\\s\\*\\-–—_~=+#•·○●◦■□▪▫◆◇♦✦✧★☆|/\\\\<>^`'\"]+$");
    static final Pattern PUNCT_LINE = Pattern.compile("^[\\s.،,؛;:!؟?…»)\\]﴾}]+$");
    static final Pattern ENDS_SENT = Pattern.compile("[.!؟?:…»\"”)\\]﴾}]\\s*$|[.!؟?]\\s*[»\"”)\\]]\\s*$");
    static final Pattern HEAD_WORD = Pattern.compile("^(باب|فصل|الفصل|الباب|كتاب|مبحث|المبحث|مطلب|المطلب|مسألة|المسألة|فرع|تمهيد|مقدمة|المقدمة|خاتمة|الخاتمة|تنبيه|فائدة|القسم|الجزء|المقالة|الدرس|المحاضرة|الحلقة|أولا|أولًا|ثانيا|ثانيًا|ثالثا|ثالثًا|رابعا|رابعًا|خامسا|خامسًا|سادسا|سابعا|ثامنا|تاسعا|عاشرا)([\\s:،.\\-–]|$)");
    static final Pattern LIST_START = Pattern.compile("^\\s*([(\\[]?[0-9٠-٩]{1,3}[)\\].\\-–:]|[-–—•*]\\s|[أبجده][)\\-–]\\s)");
    static final Pattern NOTE_START = Pattern.compile("^\\s*[(\\[]\\s*[0-9٠-٩]{1,3}\\s*[)\\]]");
    /** كلمات من حرف واحد صحيحة إذا وُصلت بما بعدها */
    static final String JOIN_NEXT = "وفبلك";

    /** تنظيف بلا تغيير في الأسطر */
    public static String clean(String s, Stats st) {
        if (s == null || s.isEmpty()) return s == null ? "" : s;
        String t = s;
        int n0 = t.length();
        t = INVIS.matcher(t).replaceAll("");
        if (st != null) st.invisible += n0 - t.length();
        n0 = t.length();
        t = WORD_JUNK.matcher(t).replaceAll("");
        t = ODD.matcher(t).replaceAll("");
        if (st != null) st.symbols += Math.max(0, n0 - t.length());
        t = t.replace('\u00A0', ' ').replace('\u2007', ' ').replace('\u202F', ' ').replace('\t', ' ').replace("\r", "");
        String before = t;
        t = t.replaceAll("ـ{2,}", "ـ");
        t = t.replaceAll(" +([،؛:.!؟,;)\\]»﴾])", "$1").replaceAll("([(«\\[﴿]) +", "$1");
        t = t.replaceAll("([،؛؟!])(?=[\\p{IsArabic}])", "$1 ");
        t = t.replaceAll("(?<=[\\p{IsArabic}])\\.(?=[\\p{IsArabic}]{2})", ". ");
        t = t.replaceAll("[ ]{2,}", " ").replaceAll("(?m)[ ]+$", "").replaceAll("(?m)^[ ]+", "");
        if (st != null && !before.equals(t)) st.spaces += Math.max(1, Math.abs(before.length() - t.length()));
        return t;
    }

    /** يعيد بناء الفقرات: يصل الأسطر المكسورة، ويرد الكلمات والحروف المنفردة إلى مكانها، ويلحق علامات الترقيم المنفصلة */
    public static String reflow(String s, Options o, Stats st) {
        if (s == null || s.trim().isEmpty()) return s == null ? "" : s.trim();
        String[] raw = s.replace("\r", "").split("\n", -1);
        List<String> lines = new ArrayList<>();
        int empties = 0;
        for (String l : raw) {
            String x = l.trim();
            if (x.isEmpty()) { empties++; lines.add(""); continue; }
            if (SYMBOL_LINE.matcher(x).matches() && !x.matches("^_{5,}$") && !x.matches("^[*]{3}$")) { if (st != null) st.symbols++; continue; }
            lines.add(x);
        }
        // علامات الترقيم في سطر وحدها تُلحق بالسطر الذي قبلها
        if (o.punct) for (int i = 0; i < lines.size(); i++) {
            String x = lines.get(i);
            if (!x.isEmpty() && PUNCT_LINE.matcher(x).matches()) {
                int p = prevNonEmpty(lines, i);
                if (p >= 0) { lines.set(p, lines.get(p) + x.replace(" ", "")); lines.set(i, null); if (st != null) st.punct++; }
            }
        }
        lines.removeIf(x -> x == null);
        // الحروف المبعثرة: حرف واحد في سطر وحده
        if (o.stray) for (int i = 0; i < lines.size(); i++) {
            String x = lines.get(i);
            if (x.isEmpty()) continue;
            String core = x.replaceAll("[\\p{M}ـ]", "");
            if (core.length() == 1 && Character.isLetter(core.charAt(0))) {
                int nx = nextNonEmpty(lines, i);
                if (JOIN_NEXT.indexOf(core.charAt(0)) >= 0 && nx >= 0) { lines.set(nx, x + lines.get(nx)); lines.set(i, null); }
                else lines.set(i, null);
                if (st != null) st.stray++;
            }
        }
        lines.removeIf(x -> x == null);
        if (!o.reflow) return String.join("\n", lines).replaceAll("\n{3,}", "\n\n").trim();
        // بناء الفقرات: السطر الذي ينتهي بجملة تامة وهو أقصر من أسطر الصفحة نهاية فقرة؛ وغيره يوصل بما بعده
        int sum = 0, cnt = 0;
        for (String x : lines) if (!x.isEmpty()) { sum += x.length(); cnt++; }
        double avg = cnt == 0 ? 0 : (double) sum / cnt;
        List<String> out = new ArrayList<>();
        StringBuilder cur = null;
        String last = "";
        boolean sep = false, curHeading = false;
        for (int i = 0; i < lines.size(); i++) {
            String x = lines.get(i);
            if (x.isEmpty()) {
                if (cur != null && (curHeading || ENDS_SENT.matcher(last).find())) sep = true;
                else if (st != null && cur != null) st.emptyLines++;
                continue;
            }
            boolean heading = isHeading(x, lines, i) && (cur == null || sep || curHeading || ENDS_SENT.matcher(last).find() || i > 0 && lines.get(i - 1).isEmpty());
            boolean lastEnds = cur != null && ENDS_SENT.matcher(last).find();
            boolean lastShort = last.length() < avg * 0.72;
            boolean startsNew = cur == null || sep || heading || curHeading || NOTE_START.matcher(x).find() || LIST_START.matcher(x).find()
                    || x.startsWith("_____") || lastEnds && lastShort && words(last) > 2;
            if (startsNew) {
                if (cur != null) out.add(cur.toString());
                cur = new StringBuilder(x);
                curHeading = heading;
            } else {
                if (st != null) { st.joined++; if (words(x) <= 2 || words(last) <= 2) st.fragments++; }
                cur.append(' ').append(x);
            }
            last = x; sep = false;
        }
        if (cur != null) out.add(cur.toString());
        return String.join("\n", out).trim();
    }

    static boolean isHeading(String x, List<String> lines, int i) {
        int w = words(x);
        if (w > 9 || ENDS_SENT.matcher(x).find() && !x.endsWith(":")) return false;
        if (HEAD_WORD.matcher(x).find()) return true;
        // سطر قصير بين سطرين فارغين (عنوان مستقل)
        boolean emptyBefore = i == 0 || lines.get(i - 1).isEmpty(), emptyAfter = i + 1 >= lines.size() || lines.get(i + 1).isEmpty();
        return w >= 2 && w <= 7 && emptyBefore && emptyAfter && i + 1 < lines.size();
    }

    static int words(CharSequence s) { String t = s.toString().trim(); return t.isEmpty() ? 0 : t.split("\\s+").length; }
    static int prevNonEmpty(List<String> l, int i) { for (int k = i - 1; k >= 0; k--) if (l.get(k) != null && !l.get(k).isEmpty()) return k; return -1; }
    static int nextNonEmpty(List<String> l, int i) { for (int k = i + 1; k < l.size(); k++) if (l.get(k) != null && !l.get(k).isEmpty()) return k; return -1; }

    /** الحاشية: كل حاشية تبدأ برقمها؛ ما بينها من أسطر مكسورة يوصل */
    public static String reflowFoot(String foot, Stats st) {
        if (foot == null || foot.trim().isEmpty()) return foot == null ? "" : foot.trim();
        List<String> out = new ArrayList<>();
        StringBuilder cur = null;
        for (String l : foot.replace("\r", "").split("\n")) {
            String x = l.trim();
            if (x.isEmpty()) continue;
            if (cur == null || NOTE_START.matcher(x).find() || x.matches("^[0-9٠-٩]{1,3}\\s*[-–.]\\s.*")) { if (cur != null) out.add(cur.toString()); cur = new StringBuilder(x); }
            else { cur.append(' ').append(x); if (st != null) st.joined++; }
        }
        if (cur != null) out.add(cur.toString());
        return String.join("\n", out);
    }

    /** العملية الكاملة لصفحة */
    public static String[] page(String body, String foot, Options o, Stats st) {
        String b = body == null ? "" : body, f = foot == null ? "" : foot;
        if (o.clean) { b = clean(b, st); f = clean(f, st); }
        if (o.reflow || o.stray || o.punct) { b = reflow(b, o, st); if (o.reflow) f = reflowFoot(f, st); }
        if (st != null) st.pages++;
        return new String[]{b, f};
    }

    /** هل في الصفحة أسطر مكسورة كثيرة (لمساعدة الذكاء الاصطناعي)؟ */
    public static boolean broken(String body) {
        if (body == null) return false;
        int shortLines = 0, total = 0;
        for (String l : body.split("\n")) { String x = l.trim(); if (x.isEmpty()) continue; total++; if (words(x) <= 2) shortLines++; }
        return total > 3 && shortLines * 4 >= total;
    }

    static final Pattern MULTI = Pattern.compile("\n{3,}");
    public static String squeeze(String s) { Matcher m = MULTI.matcher(s); return m.replaceAll("\n\n"); }
}
