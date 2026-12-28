package com.maktabati.core;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * المصحح الإملائي للكتب المحوّلة بالمسح الآلي (OCR) وملفات Word:
 * القاموس أولًا (Ayaspell بمدقق HunspellLite): الكلمة التي يعرفها القاموس لا تُمس أبدًا.
 * والكلمة التي لا يعرفها يُبحث لها عن بديل يعرفه القاموس، مرتبًا بقرب الحروف في المسح الآلي
 * (الهمزات، التاء والهاء، الياء والألف المقصورة، النقاط، الحرف المكرر، الكلمتان الملتصقتان أو المقطوعتان)،
 * ثم بتكرار البديل في الكتاب. أسماء الأعلام (كلمة مجهولة تتكرر في الكتاب، أو حرف جر + كلمة من الكتاب) لا تُمس.
 * وقائمة الأخطاء الشائعة تُطابق الكلمة كاملة لا جزءًا منها. ولا يمس الآيات ولا ما فيه تشكيل.
 * كل ما يقترحه يُعرض للمراجعة (قبول أو رفض) قبل التطبيق.
 */
public final class Speller {
    /** القاموس (يحمّله التطبيق مرة واحدة)؛ إن لم يوجد لا يقترح إلا من قائمة الأخطاء الشائعة */
    public static volatile HunspellLite dict;
    /** «كلمات أعرفها» يضيفها المستخدم: لا تُقترح لها تصحيحات */
    public static final Set<String> known = java.util.Collections.newSetFromMap(new java.util.concurrent.ConcurrentHashMap<>());
    /** تصحيحات رفضها المستخدم «قبل\u0001بعد»: لا تُقترح ثانية */
    public static final Set<String> rejected = java.util.Collections.newSetFromMap(new java.util.concurrent.ConcurrentHashMap<>());

    private final Map<String, Integer> freq = new HashMap<>();
    /** التصحيحات المقترحة: «قبل ← بعد» ← عدد المرات */
    public final Map<String, Integer> changes = new LinkedHashMap<>();
    /** أزواج «قبل\u0001بعد» لتمييز تغييرات الإملاء في المراجعة */
    public final Set<String> pairs = new HashSet<>();
    private final Map<String, String> memo = new HashMap<>();

    private static final Pattern WORD = Pattern.compile("[\\u0621-\\u064A\\u0671\\u06CC]+");
    private static final Pattern TOKEN = Pattern.compile("﴿[^﴾]*﴾|\\{[^}]*\\}|[\\u0621-\\u064A\\u0671\\u06CC\\u064B-\\u0652\\u0670]+");
    /** أخطاء شائعة: تُطابق الكلمة أو العبارة كاملة (لا داخل كلمة أطول)، ويقبل القاموس بعضها كـ«ذالك» */
    private static final String[][] KNOWN = {
            {"انشاء الله", "إن شاء الله"}, {"إنشاء الله", "إن شاء الله"}, {"ان شاء الله", "إن شاء الله"},
            {"عليه و سلم", "عليه وسلم"}, {"رضي الله عنة", "رضي الله عنه"},
            {"لاكن", "لكن"}, {"هاذا", "هذا"}, {"هاذه", "هذه"}, {"ذالك", "ذلك"}, {"هاؤلاء", "هؤلاء"}, {"هائولاء", "هؤلاء"},
            {"إلاه", "إله"}, {"شيئ", "شيء"}, {"مسئلة", "مسألة"}, {"مسائلة", "مسألة"}, {"لايزال", "لا يزال"}, {"لازال", "لا يزال"},
            {"يابني", "يا بني"}, {"ياعزيزي", "يا عزيزي"}, {"ياأيها", "يا أيها"}, {"ياأيتها", "يا أيتها"}, {"يارب", "يا رب"}, {"ياقوم", "يا قوم"},
    };
    private static final Pattern[] KNOWN_P = new Pattern[KNOWN.length];
    static {
        for (int i = 0; i < KNOWN.length; i++)
            KNOWN_P[i] = Pattern.compile("(?<![\\u0621-\\u064A\\u064B-\\u0652])" + Pattern.quote(KNOWN[i][0]) + "(?![\\u0621-\\u064A\\u064B-\\u0652])");
    }

    // حروف يخلط بينها المسح الآلي (بالنقاط أو الشكل)
    private static final String[] SIMILAR = {"بتثنيى", "جحخ", "دذ", "رز", "سش", "صض", "طظ", "عغ", "فق", "هة", "اأإآ", "وؤ", "يىئ", "كل", "ءأ"};
    private static final String LETTERS = "ابتثجحخدذرزسشصضطظعغفقكلمنهويءآأإؤئىة";
    private static final String[] CLITICS = {"وال", "فال", "بال", "كال", "لل", "ال", "و", "ف", "ب", "ل", "ك"};

    public void learn(String text) {
        if (text == null) return;
        Matcher m = WORD.matcher(Arabic.stripDiacritics(text));
        while (m.find()) freq.merge(m.group(), 1, Integer::sum);
    }

    private int f(String w) { Integer x = freq.get(w); return x == null ? 0 : x; }

    private static boolean similar(char a, char b) {
        for (String g : SIMILAR) if (g.indexOf(a) >= 0 && g.indexOf(b) >= 0) return true;
        return false;
    }

    /** الكلمة صحيحة؟ القاموس، و«أ» الاستفهام قبل كلمة صحيحة، وكلمات المستخدم */
    public static boolean ok(String w) {
        if (known.contains(w)) return true;
        HunspellLite d = dict;
        if (d == null) return true;
        if (d.spell(w)) return true;
        if (w.length() > 3 && w.charAt(0) == 'أ') { String r = w.substring(1); if (d.spell(r) || (r.length() > 3 && (r.charAt(0) == 'ف' || r.charAt(0) == 'و') && d.spell(r.substring(1)))) return true; }
        return false;
    }

    /** اسم علم أو لفظ خاص بالكتاب: يتكرر فيه، أو هو حرف جر/عطف + لفظ يتكرر فيه («لديبي» = لـ + ديبي) */
    private boolean bookWord(String w) {
        if (f(w) >= 3) return true;
        for (String c : CLITICS) if (w.length() > c.length() + 2 && w.startsWith(c)) { String r = w.substring(c.length()); if (f(r) >= 2 && !ok(r) || f(r) >= 3) return true; }
        return false;
    }

    private static final class Cand { String w; double cost; Cand(String w, double c) { this.w = w; this.cost = c; } }

    /** أفضل بديل يعرفه القاموس للكلمة المجهولة، أو null */
    String best(String w) {
        if (memo.containsKey(w)) return memo.get(w);
        String r = best0(w);
        memo.put(w, r);
        return r;
    }

    private String best0(String w) {
        if (w.length() < 2 || dict == null || ok(w)) return null;
        boolean name = bookWord(w);
        List<Cand> cs = new ArrayList<>();
        int L = w.length();
        // استبدال حرف (القريب في الشكل أرخص)
        for (int i = 0; i < L; i++) {
            char c = w.charAt(i);
            for (int k = 0; k < LETTERS.length(); k++) {
                char d = LETTERS.charAt(k);
                if (d == c) continue;
                boolean sim = similar(c, d);
                if (name && !sim) continue;
                String x = w.substring(0, i) + d + w.substring(i + 1);
                if (ok(x)) cs.add(new Cand(x, sim ? ("اأإآ".indexOf(c) >= 0 || "هة".indexOf(c) >= 0 && i == L - 1 || "يى".indexOf(c) >= 0 && i == L - 1 ? 1.0 : 1.6) : 3.0));
            }
        }
        if (!name) {
            // حرف زائد (المكرر أرخص)
            for (int i = 0; i < L; i++) {
                String x = w.substring(0, i) + w.substring(i + 1);
                if (x.length() >= 2 && ok(x)) cs.add(new Cand(x, i > 0 && w.charAt(i) == w.charAt(i - 1) ? 1.5 : 2.6));
            }
            // حرف ساقط
            if (L >= 3) for (int i = 0; i <= L; i++) for (int k = 0; k < LETTERS.length(); k++) {
                String x = w.substring(0, i) + LETTERS.charAt(k) + w.substring(i);
                if (ok(x)) cs.add(new Cand(x, 2.8));
            }
            // كلمتان ملتصقتان: «الأولماذا» ← «الأول ماذا»
            if (L >= 5) for (int i = 2; i <= L - 2; i++) {
                String a = w.substring(0, i), z = w.substring(i);
                if (z.length() >= 2 && a.length() >= 2 && ok(a) && ok(z) && dict.spell(a) && dict.spell(z)) cs.add(new Cand(a + " " + z, a.equals("يا") || a.equals("لا") ? 1.0 : 2.2));
            }
        }
        if (cs.isEmpty()) return null;
        Cand best = null; double bs = 1e9;
        for (Cand c : cs) {
            double s = c.cost - Math.log(1 + f(c.w)) * 0.45;
            if (rejected.contains(w + "\u0001" + c.w)) continue;
            if (s < bs) { bs = s; best = c; }
        }
        if (best == null) return null;
        // اسم علم أو لفظ يتكرر في الكتاب: لا يُقترح له إلا بديل قريب جدًا يتكرر في الكتاب أكثر منه بكثير
        if (name && !(best.cost <= 1.6 && f(best.w) >= Math.max(3, f(w) * 4))) return null;
        return best.w;
    }

    /** يصحح نصًّا (يقترح)؛ يُستدعى بعد learn على الكتاب كله */
    public String correct(String text) {
        if (text == null || text.isEmpty()) return text == null ? "" : text;
        String s = text;
        for (int i = 0; i < KNOWN.length; i++) {
            if (!s.contains(KNOWN[i][0]) || rejected.contains(KNOWN[i][0] + "\u0001" + KNOWN[i][1])) continue;
            Matcher m = KNOWN_P[i].matcher(s);
            int n = 0; StringBuffer sb = new StringBuffer();
            while (m.find()) { n++; m.appendReplacement(sb, Matcher.quoteReplacement(KNOWN[i][1])); }
            m.appendTail(sb);
            if (n > 0) { s = sb.toString(); changes.merge(KNOWN[i][0] + " ← " + KNOWN[i][1], n, Integer::sum); pairs.add(KNOWN[i][0] + "\u0001" + KNOWN[i][1]); }
        }
        if (dict == null) return s;
        StringBuilder out = new StringBuilder(s.length());
        Matcher m = TOKEN.matcher(s);
        int last = 0;
        List<int[]> toks = new ArrayList<>();
        while (m.find()) toks.add(new int[]{m.start(), m.end()});
        for (int t = 0; t < toks.size(); t++) {
            int st = toks.get(t)[0], en = toks.get(t)[1];
            String w = s.substring(st, en);
            out.append(s, last, st);
            last = en;
            if (w.startsWith("﴿") || w.startsWith("{") || !Arabic.stripDiacritics(w).equals(w) || ok(w)) { out.append(w); continue; }
            // كلمة مقطوعة: «الكت اب» ← «الكتاب» إذا كان الموصول معروفًا وأحد الجزأين مجهولًا
            if (t + 1 < toks.size() && toks.get(t + 1)[0] == en + 1 && s.charAt(en) == ' ') {
                String nx = s.substring(toks.get(t + 1)[0], toks.get(t + 1)[1]);
                String j = w + nx;
                if (Arabic.stripDiacritics(nx).equals(nx) && dict.spell(j) && !rejected.contains(w + " " + nx + "\u0001" + j)) {
                    out.append(j);
                    changes.merge(w + " " + nx + " ← " + j, 1, Integer::sum);
                    pairs.add(w + " " + nx + "\u0001" + j);
                    last = toks.get(t + 1)[1];
                    t++;
                    continue;
                }
            }
            String b = best(w);
            if (b == null) out.append(w);
            else { out.append(b); changes.merge(w + " ← " + b, 1, Integer::sum); pairs.add(w + "\u0001" + b); }
        }
        out.append(s.substring(last));
        return out.toString();
    }

    /** الترقيم: لا مسافة قبل العلامة، ومسافة بعدها (خيار مستقل يظهر في المراجعة باسم «الترقيم») */
    public static String punct(String s) {
        if (s == null) return "";
        return s.replaceAll("[ \\t]+([،؛:.!؟?])", "$1").replaceAll("([،؛؟!])(?=[\\u0621-\\u064A])", "$1 ");
    }
}
