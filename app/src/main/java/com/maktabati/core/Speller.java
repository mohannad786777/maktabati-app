package com.maktabati.core;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * تصحيح إملائي آلي للكتب المحوّلة (OCR / Word): يتعلم صواب الكلمات من الكتاب نفسه (تكرارها فيه)،
 * فيصحح الكلمة النادرة إلى صورتها الشائعة: التاء المربوطة والهاء، الياء والألف المقصورة، همزات الألف،
 * الكلمتين الملتصقتين، والكلمة المقطوعة نصفين؛ مع قائمة أخطاء شائعة معروفة وعلامات الترقيم.
 * لا يمس الآيات بين ﴿﴾ ولا ما فيه تشكيل.
 */
public final class Speller {
    private final Map<String, Integer> freq = new HashMap<>();
    /** التصحيحات التي وقعت: «قبل → بعد» ← عدد المرات (لعرض العينة) */
    public final Map<String, Integer> changes = new LinkedHashMap<>();

    private static final Pattern WORD = Pattern.compile("[\\u0621-\\u064A\\u0671\\u06CC]+");
    private static final String[][] KNOWN = {
            {"انشاء الله", "إن شاء الله"}, {"إنشاء الله", "إن شاء الله"}, {"ان شاء الله", "إن شاء الله"},
            {"عليه و سلم", "عليه وسلم"}, {"رضي الله عنة", "رضي الله عنه"}, {"رحمة الله تعالى", "رحمه الله تعالى"},
            {"لاكن", "لكن"}, {"هاذا", "هذا"}, {"هاذه", "هذه"}, {"ذالك", "ذلك"}, {"هاؤلاء", "هؤلاء"}, {"هائولاء", "هؤلاء"},
            {"إلاه", "إله"}, {"شيئ", "شيء"}, {"مسئلة", "مسألة"}, {"مسائلة", "مسألة"}, {"إذاً", "إذًا"},
    };

    public void learn(String text) {
        if (text == null) return;
        Matcher m = WORD.matcher(Arabic.stripDiacritics(text));
        while (m.find()) freq.merge(m.group(), 1, Integer::sum);
    }

    private int f(String w) { Integer x = freq.get(w); return x == null ? 0 : x; }

    private String best(String w) {
        int fw = f(w);
        if (fw > 2 || w.length() < 3) return null;
        List<String> cand = new ArrayList<>();
        char last = w.charAt(w.length() - 1), first = w.charAt(0);
        String head = w.substring(0, w.length() - 1);
        if (last == 'ه') cand.add(head + 'ة');
        if (last == 'ة') cand.add(head + 'ه');
        if (last == 'ى') cand.add(head + 'ي');
        if (last == 'ي') cand.add(head + 'ى');
        String rest = w.substring(1);
        if ("اأإآ".indexOf(first) >= 0) for (char c : "اأإآ".toCharArray()) if (c != first) cand.add(c + rest);
        // ال + همزة: الاسلام ← الإسلام
        if (w.startsWith("الا") || w.startsWith("الأ") || w.startsWith("الإ")) for (char c : "اأإ".toCharArray()) cand.add("ال" + c + w.substring(3));
        // همزة وسط الكلمة سقطت: المسالة ← المسألة، مسوول ← مسؤول، رييس ← رئيس
        for (int i = 1; i < w.length() - 1; i++) {
            char c = w.charAt(i);
            if (c == 'ا') cand.add(w.substring(0, i) + 'أ' + w.substring(i + 1));
            else if (c == 'و') cand.add(w.substring(0, i) + 'ؤ' + w.substring(i + 1));
            else if (c == 'ي' || c == 'ى') cand.add(w.substring(0, i) + 'ئ' + w.substring(i + 1));
        }
        // حرف مكرر خطأً
        for (int i = 1; i < w.length(); i++) if (w.charAt(i) == w.charAt(i - 1)) cand.add(w.substring(0, i) + w.substring(i + 1));
        String b = null; int bf = Math.max(3, fw * 6);
        for (String c : cand) { int fc = f(c); if (fc >= bf) { bf = fc; b = c; } }
        if (b != null) return b;
        // كلمتان ملتصقتان: فيالكتاب ← في الكتاب
        if (w.length() >= 5) {
            for (int i = 2; i <= w.length() - 2; i++) {
                String a = w.substring(0, i), z = w.substring(i);
                int fa = f(a), fz = f(z);
                if (fa >= 8 && fz >= 3 && Math.min(fa, fz) > fw * 6) {
                    int sc = Math.min(fa, fz);
                    if (sc > bf) { bf = sc; b = a + " " + z; }
                }
            }
        }
        return b;
    }

    /** يصحح نصًّا؛ يُستدعى بعد learn على الكتاب كله */
    public String correct(String text) {
        if (text == null || text.isEmpty()) return text == null ? "" : text;
        String s = text;
        for (String[] k : KNOWN) if (s.contains(k[0])) { int n = count(s, k[0]); s = s.replace(k[0], k[1]); changes.merge(k[0] + " ← " + k[1], n, Integer::sum); }
        StringBuilder out = new StringBuilder(s.length());
        Matcher m = Pattern.compile("﴿[^﴾]*﴾|\\{[^}]*\\}|[\\u0621-\\u064A\\u0671\\u06CC\\u064B-\\u0652\\u0670]+").matcher(s);
        int last = 0;
        List<int[]> toks = new ArrayList<>();
        while (m.find()) toks.add(new int[]{m.start(), m.end()});
        for (int t = 0; t < toks.size(); t++) {
            int st = toks.get(t)[0], en = toks.get(t)[1];
            String w = s.substring(st, en);
            out.append(s, last, st);
            last = en;
            if (w.startsWith("﴿") || w.startsWith("{") || !Arabic.stripDiacritics(w).equals(w)) { out.append(w); continue; }
            // كلمة مقطوعة: «الكت اب» ← «الكتاب» إن كانت الكلمتان نادرتين وموصولُهما شائعًا
            if (t + 1 < toks.size() && toks.get(t + 1)[0] == en + 1 && s.charAt(en) == ' ') {
                String nx = s.substring(toks.get(t + 1)[0], toks.get(t + 1)[1]);
                if (Arabic.stripDiacritics(nx).equals(nx) && f(w) <= 1 && f(nx) <= 2 && f(w + nx) >= 4) {
                    out.append(w).append(nx);
                    changes.merge(w + " " + nx + " ← " + w + nx, 1, Integer::sum);
                    last = toks.get(t + 1)[1];
                    t++;
                    continue;
                }
            }
            String b = best(w);
            if (b == null) out.append(w);
            else { out.append(b); changes.merge(w + " ← " + b, 1, Integer::sum); }
        }
        out.append(s.substring(last));
        // الترقيم: لا مسافة قبل العلامة، ومسافة بعدها
        String r = out.toString().replaceAll("[ \\t]+([،؛:.!؟?])", "$1").replaceAll("([،؛؟!])(?=[\\u0621-\\u064A])", "$1 ");
        return r;
    }

    private static int count(String s, String k) { int n = 0, i = 0; while ((i = s.indexOf(k, i)) >= 0) { n++; i += k.length(); } return n; }
}
