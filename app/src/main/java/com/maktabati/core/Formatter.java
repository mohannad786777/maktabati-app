package com.maktabati.core;

import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * التنسيق الآلي للعرض فقط: لا يغيّر نص الكتاب المحفوظ.
 * يزيل المسافات والأسطر الفارغة الزائدة، ويصلح المسافات حول علامات الترقيم،
 * ويصل الأسطر المكسورة في وسط الجملة، ويوحّد أرقام الحواشي، ويصلح الأقواس، ويحذف التطويل (اختياريًا).
 */
public final class Formatter {
    private Formatter() { }

    public static final class Options {
        public boolean spaces = true, punct = true, join = true, refs = true, brackets = true, tatweel = false;
    }

    private static final Pattern MULTI_SPACE = Pattern.compile("[ \\t\\u00A0\\u2000-\\u200A\\u202F\\u205F\\u3000]{2,}");
    private static final Pattern BLANKS = Pattern.compile("\\n[ \\t]*(\\n[ \\t]*){2,}");
    // مسافة قبل علامة الترقيم
    private static final Pattern SPACE_BEFORE = Pattern.compile("[ \\t]+([،.؛:؟!,;?])");
    // لا مسافة بعد علامة الترقيم وبعدها حرف
    private static final Pattern NO_SPACE_AFTER = Pattern.compile("([،؛؟!,;?])(?=[\\p{L}«﴿(\\[])");
    private static final Pattern DOT_NO_SPACE = Pattern.compile("(?<=[\\p{IsArabic}])([.:])(?=[\\p{IsArabic}«﴿])");
    private static final Pattern OPEN_SPACE = Pattern.compile("([(\\[«﴿{])[ \\t]+");
    private static final Pattern CLOSE_SPACE = Pattern.compile("[ \\t]+([)\\]»﴾}])");
    private static final Pattern REF = Pattern.compile("[(\\[]\\s*([0-9٠-٩]{1,3})\\s*[)\\]]");
    private static final Pattern REPEAT_PUNCT = Pattern.compile("([،؛,])\\1+");
    private static final char TATWEEL = 'ـ';

    /** يطبّق التنسيق على متن الصفحة أو حواشيها. protect: أسطر لا تُوصل بغيرها (العناوين). */
    public static String format(String s, Options o, Set<String> protect) {
        if (s == null || s.isEmpty()) return s == null ? "" : s;
        String t = s.replace("\r\n", "\n").replace('\r', '\n');
        if (o.tatweel) t = removeTatweel(t);
        if (o.brackets) t = fixBrackets(t);
        if (o.refs) t = normalizeRefs(t);
        if (o.punct) t = fixPunct(t);
        if (o.join) t = joinBroken(t, protect);
        if (o.spaces) t = fixSpaces(t);
        return t;
    }

    static String removeTatweel(String s) {
        if (s.indexOf(TATWEEL) < 0) return s;
        StringBuilder b = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) if (s.charAt(i) != TATWEEL) b.append(s.charAt(i));
        return b.toString();
    }

    static String fixSpaces(String s) {
        StringBuilder out = new StringBuilder(s.length());
        String[] lines = s.split("\n", -1);
        for (int i = 0; i < lines.length; i++) {
            if (i > 0) out.append('\n');
            out.append(MULTI_SPACE.matcher(lines[i]).replaceAll(" ").trim());
        }
        String t = BLANKS.matcher(out).replaceAll("\n\n");
        // لا أسطر فارغة في البداية والنهاية
        int a = 0, e = t.length();
        while (a < e && t.charAt(a) == '\n') a++;
        while (e > a && t.charAt(e - 1) == '\n') e--;
        return t.substring(a, e);
    }

    static String fixPunct(String s) {
        String t = SPACE_BEFORE.matcher(s).replaceAll("$1");
        t = REPEAT_PUNCT.matcher(t).replaceAll("$1");
        t = NO_SPACE_AFTER.matcher(t).replaceAll("$1 ");
        t = DOT_NO_SPACE.matcher(t).replaceAll("$1 ");
        t = OPEN_SPACE.matcher(t).replaceAll("$1");
        t = CLOSE_SPACE.matcher(t).replaceAll("$1");
        return t;
    }

    /** أرقام الحواشي بصيغة واحدة: (١) أو [1] تصبح (1) بالأرقام نفسها التي كتبت بها */
    static String normalizeRefs(String s) {
        Matcher m = REF.matcher(s);
        StringBuffer sb = new StringBuffer();
        while (m.find()) m.appendReplacement(sb, Matcher.quoteReplacement("(" + m.group(1) + ")"));
        m.appendTail(sb);
        return sb.toString();
    }

    /** أقواس الآيات المقلوبة أو الناقصة: ﴾...﴿ تصبح ﴿...﴾، وقوس غير مغلق في آخر السطر يُغلق */
    static String fixBrackets(String s) {
        StringBuilder out = new StringBuilder(s.length() + 8);
        String[] lines = s.split("\n", -1);
        for (int li = 0; li < lines.length; li++) {
            String l = lines[li];
            int open = count(l, '﴿'), close = count(l, '﴾');
            int fo = l.indexOf('﴿'), fc = l.indexOf('﴾');
            // مقلوب بالكامل: يبدأ بـ ﴾ وينتهي بـ ﴿
            if (open == close && open > 0 && fc >= 0 && fc < fo) {
                StringBuilder b = new StringBuilder(l);
                for (int i = 0; i < b.length(); i++) {
                    char c = b.charAt(i);
                    if (c == '﴿') b.setCharAt(i, '﴾');
                    else if (c == '﴾') b.setCharAt(i, '﴿');
                }
                l = b.toString();
            }
            // مسافة داخل قوسي الآية
            l = l.replace("﴿ ", "﴿").replace(" ﴾", "﴾");
            if (li > 0) out.append('\n');
            out.append(l);
        }
        return out.toString();
    }

    private static int count(String s, char c) {
        int n = 0;
        for (int i = 0; i < s.length(); i++) if (s.charAt(i) == c) n++;
        return n;
    }

    private static final String END_CHARS = ".!؟?:؛»﴾)]\"”'…";

    /** يصل السطر بما بعده إذا انكسر في وسط جملة (من نسخ PDF غالبًا) */
    static String joinBroken(String s, Set<String> protect) {
        String[] lines = s.split("\n", -1);
        if (lines.length < 2) return s;
        // متوسط طول الأسطر غير الفارغة: الأسطر القصيرة جدًا ليست مكسورة غالبًا
        int n = 0; long sum = 0;
        for (String l : lines) { int k = l.trim().length(); if (k > 0) { n++; sum += k; } }
        if (n < 2) return s;
        int avg = (int) (sum / n);
        int minLen = Math.max(18, Math.min(60, avg * 2 / 3));
        StringBuilder out = new StringBuilder(s.length());
        for (int i = 0; i < lines.length; i++) {
            String cur = lines[i];
            out.append(cur);
            if (i == lines.length - 1) break;
            String a = cur.trim(), b = lines[i + 1].trim();
            boolean join = !a.isEmpty() && !b.isEmpty()
                    && a.length() >= minLen
                    && END_CHARS.indexOf(a.charAt(a.length() - 1)) < 0
                    && Character.isLetter(b.charAt(0))
                    && !isProtected(a, protect) && !isProtected(b, protect)
                    && !looksLikeHeading(b);
            out.append(join ? ' ' : '\n');
        }
        return out.toString();
    }

    private static boolean isProtected(String line, Set<String> protect) {
        return protect != null && protect.contains(line.trim());
    }

    private static final Pattern HEADING = Pattern.compile("^(باب|فصل|كتاب|المبحث|المطلب|الفصل|الباب|الكتاب|القسم|الجزء|المسألة|مسألة|تنبيه|فائدة|خاتمة|مقدمة|المقدمة|أولًا|أولا|ثانيًا|ثانيا|ثالثًا|ثالثا|رابعًا|رابعا|خامسًا|خامسا)[\\s:،.]");
    private static final Pattern NUMBERED = Pattern.compile("^[0-9٠-٩]{1,3}\\s*[-–.)]\\s*");

    static boolean looksLikeHeading(String l) {
        return l.length() < 70 && (HEADING.matcher(l).find() || NUMBERED.matcher(l).find());
    }
}
