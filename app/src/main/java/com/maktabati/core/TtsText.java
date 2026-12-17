package com.maktabati.core;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * تهيئة النص للقراءة الصوتية: الأوقات (00:03:24) تُقرأ «عند الدقيقة الثالثة والثانية الرابعة والعشرين» لا «صفر صفر ثلاثة»،
 * والروابط والرموز والأرقام الطويلة (R13 15 14 XML 13) لا تُقرأ.
 */
public final class TtsText {
    private TtsText() { }

    static final String[] ORD_F = {"", "الأولى", "الثانية", "الثالثة", "الرابعة", "الخامسة", "السادسة", "السابعة", "الثامنة", "التاسعة", "العاشرة",
            "الحادية عشرة", "الثانية عشرة", "الثالثة عشرة", "الرابعة عشرة", "الخامسة عشرة", "السادسة عشرة", "السابعة عشرة", "الثامنة عشرة", "التاسعة عشرة", "العشرين"};

    static String ord(int n) { return n >= 1 && n < ORD_F.length ? ORD_F[n] : String.valueOf(n); }

    /** وقت بصيغة س:د:ث أو د:ث → كلام */
    public static boolean seconds = true;

    public static String time(int h, int m, int s) {
        StringBuilder b = new StringBuilder();
        if (!seconds && (h > 0 || m > 0)) s = 0;
        if (h > 0) {
            b.append("الساعة ").append(ord(h));
            if (m > 0) b.append(m <= 20 ? " والدقيقة " + ord(m) : " و" + m + " دقيقة");
            if (s > 0) b.append(s <= 20 ? " والثانية " + ord(s) : " و" + s + " ثانية");
        } else if (m > 0) {
            b.append("الدقيقة ").append(ord(m));
            if (s > 0) b.append(s <= 20 ? " والثانية " + ord(s) : " و" + s + " ثانية");
        } else b.append("الثانية ").append(ord(Math.max(s, 0)));
        return b.toString();
    }

    static final Pattern URL = Pattern.compile("(?i)\\b(?:https?://|www\\.)\\S+|\\b[\\w.-]+@[\\w-]+\\.[\\w.]+\\b|\\b[\\w-]+\\.(?:com|org|net|io|me|tv|ly|be|sa|ma|eg|ir|ws|html?|php|xml|json|pdf|docx?|epub)\\b\\S*");
    static final Pattern TIME = Pattern.compile("(?<![\\d:٠-٩])(\\d{1,2}|[٠-٩]{1,2}):([0-5]?\\d|[٠-٥]?[٠-٩])(?::([0-5]?\\d|[٠-٥]?[٠-٩]))?(?![\\d:٠-٩])");
    /** رموز مختلطة الحروف اللاتينية والأرقام، وسلاسل الأرقام الطويلة، والمعرفات */
    static final Pattern CODE = Pattern.compile("(?i)\\b(?=[a-z0-9_\\-]*\\d)(?=[a-z0-9_\\-]*[a-z])[a-z0-9_\\-]{2,}\\b|\\b[A-Z]{2,}\\b(?:\\s+\\d+)+|[#@][\\w\\-]+");
    /** سلسلة رموز لاتينية وأرقام متجاورة (R13 15 14 XML 13) فيها حرف لاتيني ورقم */
    static final Pattern CODE_RUN = Pattern.compile("(?<![\\p{L}\\d])(?=[A-Za-z0-9 ._\\-/]*[A-Za-z])(?=[A-Za-z0-9 ._\\-/]*\\d)[A-Za-z0-9][A-Za-z0-9._\\-/]*(?:\\s+[A-Za-z0-9][A-Za-z0-9._\\-/]*)+");
    static final Pattern LONG_NUM = Pattern.compile("(?<![\\d٠-٩])[\\d٠-٩][\\d٠-٩ ,.\\-/]{7,}[\\d٠-٩](?![\\d٠-٩])");
    static final Pattern NUM_RUN = Pattern.compile("(?<![\\p{L}\\d])(?:\\d{1,4}\\s+){3,}\\d{1,4}(?![\\p{L}\\d])");
    static final String PREP = "(?:عند|في|من|إلى|الى|حتى|بعد|قبل|منذ)\\s*$";

    static int num(String s) {
        if (s == null) return -1;
        StringBuilder b = new StringBuilder();
        for (char c : s.toCharArray()) b.append(c >= '٠' && c <= '٩' ? (char) ('0' + c - '٠') : c);
        try { return Integer.parseInt(b.toString()); } catch (Exception e) { return -1; }
    }

    static String spoken(String tm) {
        Matcher m = TIME.matcher(tm);
        if (!m.find()) return tm;
        int a = num(m.group(1)), b = num(m.group(2)), c = m.group(3) == null ? -1 : num(m.group(3));
        return c >= 0 ? time(a, b, c) : time(0, a, b);
    }

    public static String forSpeech(String text) {
        if (text == null || text.isEmpty()) return "";
        String t = URL.matcher(text).replaceAll(" ");
        String T = TIME.pattern();
        // [00:03:24] و(00:03:24) بلا أقواس، و«الدقيقة 12:30» بلا تكرار الكلمة
        t = t.replaceAll("[\\[(]\\s*(" + T + ")\\s*[\\])]", "$1");
        t = t.replaceAll("(?:الدقيقة|الساعة|الثانية|التوقيت|الوقت|توقيت|دقيقة|ساعة)\\s+(?=" + T + ")", "");
        // المدى: 05:10 - 07:45 ← من … إلى …
        Matcher rg = Pattern.compile("(" + T + ")\\s*[-–—]\\s*(" + T + ")").matcher(t);
        StringBuffer rb = new StringBuffer();
        while (rg.find()) rg.appendReplacement(rb, Matcher.quoteReplacement("من " + spoken(rg.group(1)) + " إلى " + spoken(rg.group(5))));
        rg.appendTail(rb);
        t = rb.toString().replaceAll("(?:في|عند)\\s+من ", "من ");
        // الأوقات
        Matcher m = TIME.matcher(t);
        StringBuffer sb = new StringBuffer();
        while (m.find()) {
            int a = num(m.group(1)), b = num(m.group(2)), c = m.group(3) == null ? -1 : num(m.group(3));
            String spoken;
            if (c >= 0) spoken = time(a, b, c);
            else spoken = time(0, a, b);
            // «عند» إن لم يسبقها حرف جر
            String before = t.substring(Math.max(0, m.start() - 12), m.start());
            if (!before.matches("(?s).*" + PREP) && !before.matches("(?s).*[\\[(]\\s*$")) spoken = "عند " + spoken;
            m.appendReplacement(sb, Matcher.quoteReplacement(spoken));
        }
        m.appendTail(sb);
        t = sb.toString();
        t = t.replaceAll("(عند [^\\n\\-–—]{3,70}?)\\s*[-–—]\\s*عند ", "من $1 إلى ").replaceAll("من عند ", "من ");
        t = t.replaceAll("\\[\\s*(عند [^\\]]+)\\]", "$1").replaceAll("\\(\\s*(عند [^)]+)\\)", "$1");
        t = CODE_RUN.matcher(t).replaceAll(" ");
        t = CODE.matcher(t).replaceAll(" ");
        t = LONG_NUM.matcher(t).replaceAll(" ");
        t = NUM_RUN.matcher(t).replaceAll(" ");
        t = t.replaceAll("[_*#~|<>{}\\\\^`=]+", " ");
        t = t.replaceAll("[ \\t]{2,}", " ").replaceAll(" +([،.؛:!؟])", "$1").replaceAll("(?m)^[ ،.؛:]+$", "");
        return t.trim();
    }
}
