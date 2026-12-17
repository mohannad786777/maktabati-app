package com.maktabati.core;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/**
 * تصحيح الآيات في النص: يجد الآيات المعلَّمة (﴿ ﴾ أو { }) وغير المعلَّمة، ويلتزم بما استشهد به الكاتب فقط
 * (نصف آية يبقى نصف آية)، ثم — حسب اختيارك — يضع نص المصحف بتشكيله، ويضع القوسين، ويضيف [السورة: الآية].
 */
public final class QuranFix {
    private QuranFix() { }

    public static final class Item {
        public int start, end;          // مدى نص الآية في النص (داخل القوسين إن كانت معلَّمة)
        public boolean marked, exact;
        public String found, mushaf, ref;
    }

    public static final class Options {
        public boolean tashkeel = true;   // نص المصحف بتشكيله مكان المكتوب
        public boolean brackets = true;   // القوسان ﴿ ﴾ (ويُوحَّد { } إليهما)
        public boolean ref = false;       // [السورة: الآية] بعد الآية
        public boolean onlyWrong = false; // لا تلمس المطابقة
        public int minWords = 4;          // أقل عدد كلمات لاكتشاف آية غير معلَّمة
        public boolean unmarked = true;
    }

    public static final class Result { public String text; public int found, exact, wrong, unmarked, changed; }

    public static List<Item> scan(QuranCheck q, String text, Options o) {
        List<Item> out = new ArrayList<>();
        if (q == null || text == null || text.isEmpty()) return out;
        for (QuranCheck.Finding f : q.check(text, 0, false)) {
            Item it = new Item(); it.start = f.start; it.end = f.end; it.marked = true; it.exact = f.exact; it.found = f.found; it.mushaf = f.suggestion; it.ref = f.ref;
            out.add(it);
        }
        if (o.unmarked) for (QuranCheck.Unmarked u : q.findUnmarked(text, Math.max(3, o.minWords))) {
            boolean inside = false;
            for (Item it : out) if (u.start < it.end + 1 && u.end > it.start - 1) { inside = true; break; }
            if (inside) continue;
            Item it = new Item(); it.start = u.start; it.end = u.end; it.marked = false; it.exact = true; it.found = u.found; it.mushaf = u.suggestion; it.ref = u.ref;
            out.add(it);
        }
        out.sort((a, b) -> Integer.compare(a.start, b.start));
        return out;
    }

    static final Pattern REF_AFTER = Pattern.compile("^\\s*[\\[(]\\s*(سورة\\s+)?[\\p{IsArabic} ]{2,20}\\s*[:،-]\\s*[0-9٠-٩]");

    public static Result apply(QuranCheck q, String text, Options o) {
        Result r = new Result();
        List<Item> items = scan(q, text, o);
        StringBuilder sb = new StringBuilder(text);
        for (int k = items.size() - 1; k >= 0; k--) {
            Item it = items.get(k);
            r.found++;
            if (it.marked) { if (it.exact) r.exact++; else r.wrong++; } else r.unmarked++;
            if (o.onlyWrong && it.marked && it.exact && !o.ref) continue;
            String inner = o.tashkeel && it.mushaf != null && !it.mushaf.isEmpty() ? it.mushaf : it.found;
            int s = it.start, e = it.end;
            boolean changed = false;
            if (it.marked) {
                // القوسان المحيطان
                int os = s - 1, oe = e;
                char open = os >= 0 ? sb.charAt(os) : 0, close = oe < sb.length() ? sb.charAt(oe) : 0;
                String after = sb.substring(Math.min(sb.length(), oe + 1), Math.min(sb.length(), oe + 40));
                String refAdd = o.ref && !REF_AFTER.matcher(after).find() ? " " + it.ref : "";
                String repl = (o.brackets ? "﴿" : String.valueOf(open)) + inner + (o.brackets ? "﴾" : String.valueOf(close)) + refAdd;
                if (os >= 0 && oe < sb.length() && (open == '﴿' || open == '{') && (close == '﴾' || close == '}')) {
                    String old = sb.substring(os, oe + 1);
                    if (!old.equals(repl)) { sb.replace(os, oe + 1, repl); changed = true; }
                } else if (!sb.substring(s, e).equals(inner)) { sb.replace(s, e, inner); changed = true; }
            } else {
                String after = sb.substring(Math.min(sb.length(), e), Math.min(sb.length(), e + 40));
                String refAdd = o.ref && !REF_AFTER.matcher(after).find() ? " " + it.ref : "";
                String repl = (o.brackets ? "﴿" + inner + "﴾" : inner) + refAdd;
                if (!sb.substring(s, e).equals(repl)) { sb.replace(s, e, repl); changed = true; }
            }
            if (changed) r.changed++;
        }
        r.text = sb.toString();
        return r;
    }

    /** هل في النص تشكيل؟ */
    public static boolean hasDiacritics(String s) { for (int i = 0; i < s.length(); i++) if (Arabic.isDiacritic(s.charAt(i))) return true; return false; }
}
