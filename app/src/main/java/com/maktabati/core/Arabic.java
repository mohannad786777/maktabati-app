package com.maktabati.core;

import java.util.regex.Pattern;

/** أدوات العربية: تطبيع النص للفهرسة والبحث، وتعبير مرن للتلوين. */
public final class Arabic {
    private Arabic() { }

    public static boolean isDiacritic(char ch) {
        return (ch >= 0x064B && ch <= 0x065F) || ch == 0x0670 || ch == 0x0640
                || (ch >= 0x06D6 && ch <= 0x06ED && ch != 0x06E5 && ch != 0x06E6);
    }

    /**
     * نص الفهرس: بلا تشكيل ولا تطويل، الهمزات والألفات موحّدة، والتاء المربوطة هاءً، وما سوى الحروف والأرقام مسافة.
     * يُستعمل للنص المخزّن في فهرس البحث ولكلمات البحث معًا.
     */
    public static String indexForm(String s) {
        if (s == null) return "";
        StringBuilder sb = new StringBuilder(s.length());
        boolean space = true;
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            if (isDiacritic(ch)) continue;
            ch = fold(ch);
            if (Character.isLetterOrDigit(ch)) {
                sb.append(Character.toLowerCase(ch));
                space = false;
            } else if (!space) {
                sb.append(' ');
                space = true;
            }
        }
        int n = sb.length();
        if (n > 0 && sb.charAt(n - 1) == ' ') sb.setLength(n - 1);
        return sb.toString();
    }

    /**
     * نص فهرس البحث: مثل indexForm، ويضاف بعد كل كلمة ملتصقة بحرف (و، ف، ب، ك، ل) صورتُها دون الحرف،
     * فيجد البحث عن «العلم» كلمات مثل «والعلم» و«بالعلم» و«للعلم».
     */
    public static String ftsForm(String s) {
        String base = indexForm(s);
        if (base.isEmpty()) return base;
        StringBuilder sb = new StringBuilder(base.length() + base.length() / 3);
        for (String w : base.split(" ")) {
            if (sb.length() > 0) sb.append(' ');
            sb.append(w);
            String v = stripProclitic(w);
            if (v != null) {
                sb.append(' ').append(v);
                String v2 = stripProclitic(v); // وبالعلم ← بالعلم ← العلم
                if (v2 != null && (v.startsWith("بال") || v.startsWith("كال") || v.startsWith("فال") || v.startsWith("لل"))) sb.append(' ').append(v2);
            }
        }
        return sb.toString();
    }

    static String stripProclitic(String w) {
        int n = w.length();
        if (n >= 5 && (w.startsWith("وال") || w.startsWith("فال") || w.startsWith("بال") || w.startsWith("كال"))) return w.substring(1);
        if (n >= 4 && w.startsWith("لل")) return "ال" + w.substring(2);
        if (n >= 4 && (w.charAt(0) == 'و' || w.charAt(0) == 'ف' || w.charAt(0) == 'ب' || w.charAt(0) == 'ل' || w.charAt(0) == 'ك')
                && !w.startsWith("ال")) return w.substring(1);
        return null;
    }

    public static char fold(char ch) {
        switch (ch) {
            case 'أ': case 'إ': case 'آ': case 'ٱ': case 'ٲ': case 'ٳ': return 'ا';
            case 'ى': case 'ئ': case 'ی': return 'ي';
            case 'ؤ': return 'و';
            case 'ة': return 'ه';
            case 'ک': return 'ك';
            case '٠': return '0'; case '١': return '1'; case '٢': return '2'; case '٣': return '3'; case '٤': return '4';
            case '٥': return '5'; case '٦': return '6'; case '٧': return '7'; case '٨': return '8'; case '٩': return '9';
            default: return ch;
        }
    }

    /** إزالة التشكيل للعرض (اختياري في الإعدادات). */
    public static String stripDiacritics(String s) {
        StringBuilder sb = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            if ((ch >= 0x064B && ch <= 0x065F) || ch == 0x0670) continue;
            sb.append(ch);
        }
        return sb.toString();
    }

    /** تعبير يطابق الكلمة في النص الأصلي مهما كان تشكيلها وهمزاتها. */
    public static String flexibleRegex(String word) {
        StringBuilder sb = new StringBuilder();
        String diac = "[\\u064B-\\u065F\\u0670\\u0640\\u06D6-\\u06ED]*";
        for (char ch : word.toCharArray()) {
            if (isDiacritic(ch)) continue;
            if (ch == '*') { sb.append("[^\\s]*"); continue; }
            char f = fold(ch);
            if (f == 'ا') sb.append("[اأإآٱٲٳ]");
            else if (f == 'ه') sb.append("[ةه]");
            else if (f == 'ي') sb.append("[يىئی]");
            else if (f == 'و') sb.append("[وؤ]");
            else if (f == 'ك') sb.append("[كک]");
            else if (f >= '0' && f <= '9') sb.append("[").append(f).append((char) ('٠' + (f - '0'))).append("]");
            else sb.append(Pattern.quote(String.valueOf(ch)));
            sb.append(diac);
        }
        return sb.length() == 0 ? "(?!)" : sb.toString();
    }

    /** يحذف المسافات الزائدة ويوحّد نهايات الأسطر. */
    public static String tidy(String s) {
        if (s == null) return "";
        s = s.replace("\r\n", "\n").replace('\r', '\n').replace(' ', ' ').replace("​", "");
        StringBuilder out = new StringBuilder(s.length());
        int blank = 0;
        for (String line : s.split("\n", -1)) {
            String t = line.replaceAll("[ \\t\\u3000]+", " ").trim();
            if (t.isEmpty()) {
                if (out.length() > 0) blank++;
                continue;
            }
            if (out.length() > 0) out.append(blank > 0 ? "\n\n" : "\n");
            blank = 0;
            out.append(t);
        }
        return out.toString();
    }
}
