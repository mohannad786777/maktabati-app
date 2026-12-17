package com.maktabati.core;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * مطابقة الآيات المكتوبة بين ﴿ ﴾ أو { } مع نص المصحف من مشروع تنزيل (tanzil.net).
 * يقترح النص الصحيح ورقم السورة والآية، والمستخدم يعتمد أو يتجاهل.
 */
public final class QuranCheck {
    public static final String[] SURAS = {"الفاتحة", "البقرة", "آل عمران", "النساء", "المائدة", "الأنعام", "الأعراف", "الأنفال", "التوبة", "يونس",
            "هود", "يوسف", "الرعد", "إبراهيم", "الحجر", "النحل", "الإسراء", "الكهف", "مريم", "طه", "الأنبياء", "الحج", "المؤمنون", "النور", "الفرقان",
            "الشعراء", "النمل", "القصص", "العنكبوت", "الروم", "لقمان", "السجدة", "الأحزاب", "سبأ", "فاطر", "يس", "الصافات", "ص", "الزمر", "غافر",
            "فصلت", "الشورى", "الزخرف", "الدخان", "الجاثية", "الأحقاف", "محمد", "الفتح", "الحجرات", "ق", "الذاريات", "الطور", "النجم", "القمر",
            "الرحمن", "الواقعة", "الحديد", "المجادلة", "الحشر", "الممتحنة", "الصف", "الجمعة", "المنافقون", "التغابن", "الطلاق", "التحريم", "الملك",
            "القلم", "الحاقة", "المعارج", "نوح", "الجن", "المزمل", "المدثر", "القيامة", "الإنسان", "المرسلات", "النبأ", "النازعات", "عبس", "التكوير",
            "الانفطار", "المطففين", "الانشقاق", "البروج", "الطارق", "الأعلى", "الغاشية", "الفجر", "البلد", "الشمس", "الليل", "الضحى", "الشرح", "التين",
            "العلق", "القدر", "البينة", "الزلزلة", "العاديات", "القارعة", "التكاثر", "العصر", "الهمزة", "الفيل", "قريش", "الماعون", "الكوثر",
            "الكافرون", "النصر", "المسد", "الإخلاص", "الفلق", "الناس"};

    public static final class Verse { public int sura, aya; public String text; public String[] words; }

    public static final class Finding {
        public int page; public boolean foot; public int start, end;   // موضع ما بين القوسين في النص
        public String found, suggestion, ref;
        public boolean exact;
    }

    final List<Verse> verses = new ArrayList<>();
    /** كلمة مطبَّعة ← أرقام الآيات */
    final Map<String, List<Integer>> index = new HashMap<>();

    public static QuranCheck load(InputStream in) throws IOException {
        QuranCheck q = new QuranCheck();
        BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
        String line;
        while ((line = r.readLine()) != null) {
            if (line.isEmpty() || line.startsWith("#")) continue;
            String[] p = line.split("\\|", 3);
            if (p.length < 3) continue;
            Verse v = new Verse();
            try { v.sura = Integer.parseInt(p[0].trim()); v.aya = Integer.parseInt(p[1].trim()); } catch (Exception e) { continue; }
            v.text = p[2].trim();
            v.words = norm(v.text).split(" ");
            int id = q.verses.size();
            q.verses.add(v);
            for (String w : v.words) if (w.length() > 1) q.index.computeIfAbsent(w, k -> new ArrayList<>()).add(id);
        }
        return q;
    }

    public int size() { return verses.size(); }

    /** تطبيع للمقارنة: بلا تشكيل ولا علامات وقف، والهمزات والألفات واحدة */
    public static String norm(String s) {
        StringBuilder b = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (Arabic.isDiacritic(c) || c == 'ـ' || c >= 'ۖ' && c <= 'ۭ' || c == 'ٰ') {
                continue;
            }
            switch (c) {
                case 'أ': case 'إ': case 'آ': case 'ٱ': c = 'ا'; break;
                case 'ى': c = 'ي'; break;
                case 'ؤ': c = 'و'; break;
                case 'ئ': c = 'ي'; break;
                case 'ة': c = 'ه'; break;
                default: break;
            }
            if (Character.isLetter(c)) b.append(c);
            else if (b.length() > 0 && b.charAt(b.length() - 1) != ' ') b.append(' ');
        }
        return b.toString().trim().replace("ء", "");
    }

    private static final Pattern SPAN = Pattern.compile("﴿([^﴾]{3,3000})﴾|\\{([^{}]{3,3000})\\}");

    /** يفحص نصًّا ويعيد ما وجده من آيات: المطابقة تمامًا تُعلَّم exact، وغيرها مع اقتراح */
    public List<Finding> check(String text, int page, boolean foot) {
        List<Finding> out = new ArrayList<>();
        if (text == null) return out;
        Matcher m = SPAN.matcher(text);
        while (m.find()) {
            int g = m.group(1) != null ? 1 : 2;
            String inner = m.group(g);
            String n = norm(inner);
            if (n.split(" ").length < 2) continue;
            Finding f = match(n);
            if (f == null) continue;
            f.page = page; f.foot = foot; f.start = m.start(g); f.end = m.end(g); f.found = inner;
            out.add(f);
        }
        return out;
    }

    /** أفضل مقطع من المصحف يطابق النص (قد يمتد على آيتين متتاليتين) */
    Finding match(String n) {
        String[] w = n.split(" ");
        // مرشحون: الآيات التي فيها أندر الكلمات
        Map<Integer, Integer> votes = new HashMap<>();
        for (String x : w) {
            List<Integer> ids = index.get(x);
            if (ids == null || ids.size() > 400) continue;
            for (int id : ids) votes.merge(id, 1, Integer::sum);
        }
        if (votes.isEmpty()) return null;
        // أقوى المرشحين أصواتًا (لا الأول وحده): يُحاذى النص على كل منهم ويُختار الأفضل
        List<Map.Entry<Integer, Integer>> ranked = new ArrayList<>(votes.entrySet());
        ranked.sort((x, y) -> y.getValue() - x.getValue());
        int top = ranked.get(0).getValue();
        if (top < Math.max(2, Math.min(4, w.length / 2))) return null;
        int bestStart = 0, bestEnd = 0; double bestSim = -1, bestSc = -9;
        List<int[]> pos = null;
        for (int c = 0; c < Math.min(15, ranked.size()); c++) {
            if (ranked.get(c).getValue() < top - 2) break;
            int cid = ranked.get(c).getKey();
            List<String> words = new ArrayList<>();
            List<int[]> ps = new ArrayList<>(); // {رقم الآية، ترتيب الكلمة}
            for (int id = Math.max(0, cid - 1); id <= Math.min(verses.size() - 1, cid + 1); id++) {
                String[] vw = verses.get(id).words;
                for (int k = 0; k < vw.length; k++) { words.add(vw[k]); ps.add(new int[]{id, k}); }
            }
            // يُفضَّل المقطع الذي بعدد كلمات الاستشهاد نفسه: نصف آية يبقى نصف آية، لا يُزاد ولا يُنقص
            for (int st = 0; st < words.size(); st++) {
                if (!similar(words.get(st), w[0]) && !similar(words.get(st), w.length > 1 ? w[1] : w[0])) continue;
                for (int len = Math.max(1, w.length - 2); len <= w.length + 2 && st + len <= words.size(); len++) {
                    double sim = sim(w, words.subList(st, st + len));
                    double score = sim - 0.06 * Math.abs(len - w.length);
                    if (score > bestSc) { bestSc = score; bestSim = sim; bestStart = st; bestEnd = st + len; pos = ps; }
                }
            }
        }
        if (pos == null) return null;
        if (bestSim < 0.55) return null;
        Finding f = new Finding();
        f.exact = bestSim >= 0.999;
        // النص المقترح بتشكيل المصحف
        int firstId = pos.get(bestStart)[0], lastId = pos.get(bestEnd - 1)[0];
        f.suggestion = slice(firstId, pos.get(bestStart)[1], lastId, pos.get(bestEnd - 1)[1]);
        Verse v1 = verses.get(firstId), v2 = verses.get(lastId);
        f.ref = "[" + SURAS[Math.max(0, Math.min(113, v1.sura - 1))] + ": " + v1.aya + (lastId != firstId ? "–" + v2.aya : "") + "]";
        return f;
    }

    /** نص المصحف بتشكيله من الكلمة a في الآية first إلى الكلمة z في الآية last — بالضبط، بلا أخذ الآية كاملة */
    String slice(int first, int a, int last, int z) {
        StringBuilder sb = new StringBuilder();
        for (int id = first; id <= last; id++) {
            String[] orig = tokens(verses.get(id).text);
            // كل كلمة مطبَّعة ← رقم كلمتها الأصلية (قد تنتج الكلمة الأصلية كلمتين مطبَّعتين)
            List<Integer> map = new ArrayList<>();
            for (int t = 0; t < orig.length; t++) { String n = norm(orig[t]); if (n.isEmpty()) continue; for (String ignored : n.split(" ")) map.add(t); }
            int na = id == first ? a : 0, nz = id == last ? z : map.size() - 1;
            if (map.isEmpty()) continue;
            na = Math.max(0, Math.min(map.size() - 1, na)); nz = Math.max(na, Math.min(map.size() - 1, nz));
            int ta = map.get(na), tz = map.get(nz);
            for (int k = ta; k <= tz; k++) sb.append(sb.length() > 0 ? " " : "").append(orig[k]);
        }
        return sb.toString().trim();
    }

    /** آية أو جزء آية ورد في النص بلا قوسين: {بداية، نهاية، نص المصحف، المرجع} */
    public static final class Unmarked { public int start, end; public String found, suggestion, ref; }

    /** يكتشف الاستشهادات القرآنية غير المعلَّمة (minWords كلمات متتالية فأكثر تطابق المصحف) */
    public List<Unmarked> findUnmarked(String text, int minWords) {
        List<Unmarked> out = new ArrayList<>();
        if (text == null || text.isEmpty()) return out;
        // كلمات النص بمواضعها
        List<int[]> spans = new ArrayList<>();
        List<String> nw = new ArrayList<>();
        Matcher m = Pattern.compile("[\\p{L}\\p{M}ـ]+").matcher(text);
        while (m.find()) {
            String n = norm(m.group());
            if (n.isEmpty()) continue;
            for (String x : n.split(" ")) { nw.add(x); spans.add(new int[]{m.start(), m.end()}); }
        }
        int i = 0;
        while (i < nw.size()) {
            List<Integer> cand = index.get(nw.get(i));
            int bestLen = 0, bestId = -1, bestK = -1;
            if (cand != null && cand.size() <= 1500 && nw.get(i).length() > 1) {
                for (int id : cand) {
                    String[] vw = verses.get(id).words;
                    for (int k = 0; k < vw.length; k++) {
                        if (!vw[k].equals(nw.get(i))) continue;
                        // تمديد ما دامت الكلمات متتالية في المصحف (وقد تعبر إلى الآية التالية)
                        int len = 0, vid = id, vk = k;
                        while (i + len < nw.size() && vid < verses.size()) {
                            String[] cw = verses.get(vid).words;
                            if (vk >= cw.length) { vid++; vk = 0; continue; }
                            if (!cw[vk].equals(nw.get(i + len))) break;
                            len++; vk++;
                        }
                        if (len > bestLen) { bestLen = len; bestId = id; bestK = k; }
                    }
                }
            }
            if (bestLen >= minWords) {
                int s0 = spans.get(i)[0], e0 = spans.get(i + bestLen - 1)[1];
                // ليس داخل قوسي آية من قبل
                int lastOpen = Math.max(text.lastIndexOf('﴿', s0), text.lastIndexOf('{', s0));
                int lastClose = Math.max(text.lastIndexOf('﴾', s0), text.lastIndexOf('}', s0));
                if (lastOpen <= lastClose) {
                    // آخر كلمة: موضعها في المصحف
                    int vid = bestId, vk = bestK;
                    for (int t = 1; t < bestLen; t++) { vk++; while (vk >= verses.get(vid).words.length) { vid++; vk = 0; } }
                    Unmarked u = new Unmarked();
                    u.start = s0; u.end = e0; u.found = text.substring(s0, e0);
                    u.suggestion = slice(bestId, bestK, vid, vk);
                    Verse v1 = verses.get(bestId), v2 = verses.get(vid);
                    u.ref = "[" + SURAS[Math.max(0, Math.min(113, v1.sura - 1))] + ": " + v1.aya + (vid != bestId ? "–" + v2.aya : "") + "]";
                    out.add(u);
                }
                i += bestLen;
            } else i++;
        }
        return out;
    }

    /** كلمات الآية بتشكيلها، دون علامات الوقف المنفردة (حتى تساوي الكلمات المطبَّعة عددًا) */
    static String[] tokens(String text) {
        List<String> t = new ArrayList<>();
        for (String x : text.split("\\s+")) if (!norm(x).isEmpty()) t.add(x);
        return t.toArray(new String[0]);
    }

    static boolean similar(String a, String b) { return a.equals(b) || a.length() > 3 && b.length() > 3 && lev(a, b) <= 1; }

    /** تشابه كلمات بين قائمتين (مسافة تحرير على مستوى الكلمة) */
    static double sim(String[] a, List<String> b) {
        int n = a.length, m = b.size();
        int[][] d = new int[n + 1][m + 1];
        for (int i = 0; i <= n; i++) d[i][0] = i;
        for (int j = 0; j <= m; j++) d[0][j] = j;
        for (int i = 1; i <= n; i++)
            for (int j = 1; j <= m; j++) {
                int cost = a[i - 1].equals(b.get(j - 1)) ? 0 : similar(a[i - 1], b.get(j - 1)) ? 0 : 1;
                if (cost == 0 && !a[i - 1].equals(b.get(j - 1))) cost = 0; // فرق حرف واحد يعدّ قريبًا
                d[i][j] = Math.min(Math.min(d[i - 1][j] + 1, d[i][j - 1] + 1), d[i - 1][j - 1] + cost);
            }
        int exactPenalty = 0;
        for (int i = 0; i < Math.min(n, m); i++) if (!a[i].equals(b.get(i))) exactPenalty++;
        double s = 1.0 - (double) d[n][m] / Math.max(n, m);
        if (s >= 0.999 && exactPenalty > 0) s = 0.98; // متشابه لكن ليس مطابقًا حرفيًا
        return s;
    }

    static int lev(String a, String b) {
        int[] prev = new int[b.length() + 1], cur = new int[b.length() + 1];
        for (int j = 0; j <= b.length(); j++) prev[j] = j;
        for (int i = 1; i <= a.length(); i++) {
            cur[0] = i;
            for (int j = 1; j <= b.length(); j++)
                cur[j] = Math.min(Math.min(cur[j - 1] + 1, prev[j] + 1), prev[j - 1] + (a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1));
            int[] t = prev; prev = cur; cur = t;
        }
        return prev[b.length()];
    }
}
