package com.maktabati.core;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * إصلاح الكتب المحوَّلة من صور (أدوات العربية، Google، التعرف الضوئي) — صفحةً صفحة:
 * <ol>
 * <li>أرقام الصفحات المنفردة في أول الصفحة أو آخرها تُحذف، ويُحفظ رقم المطبوع.</li>
 * <li>الأسطر التي لا حرف فيها (رموز، أرقام تائهة مثل 6 و127) تُحذف.</li>
 * <li>الكلمات «القافزة»: كلمة أو كلمتان انفصلتا عن سطرهما (يحدث في الأسطر المضبوطة بالتمطيط فيقرؤها المحوِّل كتلتين)
 * فوُضعت في سطر وحدها فوق مكانها أو تحته. تُرد إلى أنسب موضع في الأسطر المجاورة بحسب ما يتكرر في الكتاب نفسه
 * من اقتران الكلمات (مثل «عن الله عز وجل»)؛ وما لم يُعرف مكانه يبقى حيث هو (أو يُحذف إن طُلب).</li>
 * <li>الأسطر المكسورة تُجمع فقرات: تنتهي الفقرة بنهاية جملة أو بعنوان أو بنقطة قائمة.</li>
 * </ol>
 * كل عملية تُحصى ليُعرض العدد قبل التطبيق.
 */
public final class OcrFix {
    private OcrFix() { }

    public static final class Options {
        public boolean pageNums = true, noise = true, strays = true, dropUnplaced = false, reflow = true;
    }

    public static final class Stats {
        public int pageNums, noise, strays, placed, dropped, kept, joined, pages;
        public void add(Stats o) { pageNums += o.pageNums; noise += o.noise; strays += o.strays; placed += o.placed; dropped += o.dropped; kept += o.kept; joined += o.joined; pages += o.pages; }
        public int total() { return pageNums + noise + placed + dropped + joined; }
    }

    /** نموذج اقتران الكلمات من نص الكتاب كله (كلمتان متتاليتان، بعد التسوية) */
    public static final class Model {
        final Map<String, Integer> bi = new HashMap<>();
        final Map<String, Integer> uni = new HashMap<>();

        public void add(String text) {
            if (text == null) return;
            for (String line : text.split("\n")) {
                String prev = null;
                for (String w : line.trim().split("\\s+")) {
                    String k = key(w);
                    if (k.isEmpty()) { prev = null; continue; }
                    uni.merge(k, 1, Integer::sum);
                    if (prev != null) bi.merge(prev + " " + k, 1, Integer::sum);
                    prev = k;
                }
            }
        }

        int bi(String a, String b) { if (a == null || b == null) return 0; Integer v = bi.get(a + " " + b); return v == null ? 0 : v; }
        int uni(String a) { Integer v = uni.get(a); return v == null ? 0 : v; }
        long total() { if (n == 0) for (int v : uni.values()) n += v; return Math.max(1, n); }
        long n;
        /** log P(b|a) مُلطَّفًا بتكرار b في الكتاب */
        double lp(String a, String b) {
            double pb = (uni(b) + 0.5) / (total() + 1.0);
            if (a == null) return Math.log(pb);
            return Math.log((bi(a, b) + 2.0 * pb) / (uni(a) + 2.0));
        }
    }

    public static Model model(List<String> pages) {
        Model m = new Model();
        for (String p : pages) m.add(p);
        return m;
    }

    static String key(String w) {
        String k = Arabic.indexForm(w == null ? "" : w).replaceAll("[^\\p{L}\\p{N}]", "");
        return k;
    }

    static final Pattern DIGITS = Pattern.compile("^[\\s0-9٠-٩]{1,9}$");
    static final Pattern HAS_LETTER = Pattern.compile("\\p{L}");
    static final Pattern LIST = Pattern.compile("^\\s*([•▪◦●■\\-–—*]|[(\\[]?[0-9٠-٩]{1,3}\\s*[)\\]/.\\-–]|[(\\[]\\s*[0-9٠-٩]{1,3}\\s|[0-9٠-٩]{1,3}\\s|[أبجده][)\\-–/]\\s)");
    static final Pattern ENDS = Pattern.compile("[.!؟?…»\"”)\\]﴾]\\s*$");
    static final Pattern HEAD = Pattern.compile("^(?:[•▪\\-–]\\s*)?/?(?:[0-9٠-٩]{1,2}\\s*[/)]?\\s*)?(?:[(\\[]?[0-9٠-٩]{1,2}[)\\]]\\s*)?"
            + "(الجزء|الباب|باب|الفصل|فصل|المحور|محور|المبحث|مبحث|المطلب|مطلب|المسألة|مسألة|القاعدة|الصفة|المستوى|المقصد|المقام|الحالة|الصنف|الفرع|تمهيد|مقدمة|المقدمة|تقديم|خاتمة|الخاتمة|إهداء|اهداء|تنبيه|فائدة|"
            + "أولا|أولًا|ثانيا|ثانيًا|ثالثا|ثالثًا|رابعا|رابعًا|خامسا|خامسًا|سادسا|سابعا|ثامنا|تاسعا|عاشرا)(?=[\\s:،.\\-–]|$)");

    /** إصلاح صفحة: يُرجع {المتن، رقم المطبوع أو ""} */
    public static String[] fixPage(String body, int index, Model m, Options o, Stats st) {
        if (st != null) st.pages++;
        List<String> lines = new ArrayList<>();
        for (String l : (body == null ? "" : body).replace("\r", "").split("\n")) { String x = l.replaceAll("[ \\t\\u00A0]+", " ").trim(); if (!x.isEmpty()) lines.add(x); }
        String printed = "";
        // ١) أرقام الصفحات في الطرفين (قد تتكرر: «22» «22»، أو تلتصق: «2277»)
        if (o.pageNums) {
            for (int pass = 0; pass < 3 && !lines.isEmpty(); pass++) {
                String a = lines.get(0);
                if (DIGITS.matcher(a).matches()) { if (printed.isEmpty()) printed = digits(a); lines.remove(0); if (st != null) st.pageNums++; } else break;
            }
            for (int pass = 0; pass < 3 && !lines.isEmpty(); pass++) {
                String a = lines.get(lines.size() - 1);
                if (DIGITS.matcher(a).matches()) { String d = digits(a); if (printed.isEmpty() || d.length() <= printed.length()) printed = d; lines.remove(lines.size() - 1); if (st != null) st.pageNums++; } else break;
            }
            if (printed.length() > 3) printed = printed.substring(0, printed.length() / 2); // «2277» = 27 مكرر الأرقام
        }
        // ٢) أسطر بلا حروف (رموز، أرقام تائهة، علامات ✓)
        if (o.noise) for (int i = lines.size() - 1; i >= 0; i--) {
            String x = lines.get(i);
            if (!HAS_LETTER.matcher(x).find() && !x.matches("^_{5,}$") && !x.matches("^\\*{3}$") && !x.matches("^[.…]+$")) { lines.remove(i); if (st != null) st.noise++; }
        }
        // ٣) الكلمات القافزة
        if (o.strays && m != null && lines.size() > 1) relocate(lines, m, o, st);
        // ٤) الفقرات
        String out = o.reflow ? paragraphs(lines, st) : String.join("\n", lines);
        return new String[]{out, printed};
    }

    static String digits(String s) {
        StringBuilder b = new StringBuilder();
        for (char c : s.toCharArray()) if (c >= '0' && c <= '9') b.append(c); else if (c >= '٠' && c <= '٩') b.append((char) ('0' + c - '٠'));
        String t = b.toString().replaceFirst("^0+(?=\\d)", "");
        return t;
    }

    static int words(String s) { String t = s.trim(); return t.isEmpty() ? 0 : t.split("\\s+").length; }

    static final Pattern NUM_PREFIX = Pattern.compile("^[\\s•▪◦\\-–/]*(?:[(\\[]?[0-9٠-٩]{1,2}\\s*[)\\]/.\\-–]?\\s+|[(\\[]?[0-9٠-٩]{1,2}\\s*[)\\]/.\\-–]\\s*)*");

    static String bare(String x) { return NUM_PREFIX.matcher(Arabic.stripDiacritics(x).trim()).replaceFirst("").trim(); }

    static boolean isHeading(String x) {
        String p = Arabic.stripDiacritics(x).trim();
        return words(p) <= 12 && HEAD.matcher(p).find();
    }

    /** «المحور الخامس» وحده بلا عنوان */
    static boolean bareHeading(String x) { String b = bare(x); return isHeading(x) && words(b.replaceAll("[:：]", " ")) <= 3; }

    /** «المحور الخامس» / «الباب الثاني» وحده: العنوان في السطر التالي */
    static final Pattern TITLED = Pattern.compile("^(الجزء|الباب|الفصل|المحور|المبحث|المطلب|القسم)\\s+\\S+\\s*[:：]?$");
    static boolean needsTitle(String x) { return TITLED.matcher(bare(x)).matches(); }

    static final Pattern CONT_END = Pattern.compile("(^|\\s)(أو|و|في|من|عن|إلى|على|بين|مع|ثم|بل|لا|أن|التي|الذي)$");

    /** سطر يُشتبه أنه كلمة قافزة: كلمة أو كلمتان، ليس عنوانًا ولا بداية قائمة ولا ينتهي بنقطتين */
    static boolean strayCandidate(String x) {
        if (words(x) > 2 || x.length() > 22) return false;
        if (x.endsWith(":") || isHeading(x) || LIST.matcher(x).find() || ENDS.matcher(x).find()) return false;
        return HAS_LETTER.matcher(x).find();
    }

    private static final class Slot { int line, word; double gain; boolean reversed; }

    static void relocate(List<String> lines, Model m, Options o, Stats st) {
        // جمع الكتل: أسطر قافزة متتالية (حتى ٣ كلمات)
        for (int guard = 0; guard < 40; guard++) {
            int bestI = -1, bestLen = 0;
            Slot best = null;
            double bestNat = 0;
            for (int i = 0; i < lines.size(); i++) {
                if (!strayCandidate(lines.get(i))) continue;
                // كتلة من سطر واحد، أو سطرين متتاليين من كلمة كلمة (مثل «الكشف» «مع» = «مع الكشف»)
                boolean pairOk = i + 1 < lines.size() && words(lines.get(i)) == 1 && words(lines.get(i + 1)) == 1 && strayCandidate(lines.get(i + 1));
                for (int j = i + 1; j <= (pairOk ? i + 2 : i + 1); j++) {
                    int len = j - i;
                    List<String> chunk = new ArrayList<>();
                    for (int k = i; k < j; k++) for (String w : lines.get(k).split("\\s+")) chunk.add(w);
                    double nat = natural(lines, i, j, chunk, m);
                    Slot s = bestSlot(lines, i, j, chunk, m);
                    double bonus = len == 2 ? -0.5 : 0; // السطران معًا يحتاجان دليلًا أقوى قليلًا
                    if (s != null && s.gain > 0.5 && s.gain >= nat + 2.0 && (best == null || s.gain - nat + bonus > best.gain - bestNat)) { best = s; bestI = i; bestLen = len; bestNat = nat - bonus; }
                }
            }
            if (best == null) break;
            // نقل الكتلة
            List<String> chunk = new ArrayList<>();
            for (int k = bestI; k < bestI + bestLen; k++) for (String w : lines.get(k).split("\\s+")) chunk.add(w);
            if (best.reversed) java.util.Collections.reverse(chunk);
            String target = lines.get(best.line);
            String[] tw = target.split("\\s+");
            StringBuilder nb = new StringBuilder();
            for (int k = 0; k <= tw.length; k++) {
                if (k == best.word) { for (String w : chunk) nb.append(nb.length() > 0 ? " " : "").append(w); }
                if (k < tw.length) nb.append(nb.length() > 0 ? " " : "").append(tw[k]);
            }
            lines.set(best.line, nb.toString());
            for (int k = 0; k < bestLen; k++) lines.remove(bestI);
            if (st != null) { st.strays++; st.placed++; }
        }
        if (o.dropUnplaced) for (int i = lines.size() - 1; i >= 0; i--) {
            String x = lines.get(i);
            if (words(x) == 1 && strayCandidate(x) && i > 0 && i < lines.size() - 1) {
                // يُحذف إن لم يجئ في الكتاب إلا نادرًا بجوار جيرانه
                if (natural(lines, i, i + 1, java.util.Collections.singletonList(x), m) < -1.0) { lines.remove(i); if (st != null) { st.strays++; st.dropped++; } }
            }
        }
    }

    /** مكسب بقاء الكتلة حيث هي (موصولة بآخر السطر السابق وأول اللاحق) */
    static double natural(List<String> lines, int i, int j, List<String> chunk, Model m) {
        String prev = i > 0 ? lastWord(lines.get(i - 1)) : null, next = j < lines.size() ? firstWord(lines.get(j)) : null;
        return gain(prev, chunk, next, m, false);
    }

    /** كم يزيد احتمال النص إذا وُضعت الكتلة بين prev وnext بدل أن يتصلا مباشرة (لوغاريتم نسبة الاحتمالين) */
    static double gain(String prev, List<String> chunk, String next, Model m, boolean rev) {
        List<String> c = new ArrayList<>();
        for (String w : chunk) c.add(key(w));
        if (rev) java.util.Collections.reverse(c);
        String p = prev == null ? null : key(prev), n = next == null ? null : key(next);
        double with = m.lp(p, c.get(0));
        for (int k = 0; k + 1 < c.size(); k++) with += m.lp(c.get(k), c.get(k + 1));
        if (n != null) with += m.lp(c.get(c.size() - 1), n);
        double without = n != null ? m.lp(p, n) : 0;
        // الكتلة يجب أن توضع في مكان ما: نطرح احتمالها المجرد ليصير المقياس «كم أفضل من وضعها اعتباطًا»
        double base = 0;
        for (String w : c) base += m.lp(null, w);
        return with - without - base;
    }

    static Slot bestSlot(List<String> lines, int i, int j, List<String> chunk, Model m) {
        Slot best = null;
        int from = Math.max(0, i - 3), to = Math.min(lines.size() - 1, j + 2);
        for (int li = from; li <= to; li++) {
            if (li >= i && li < j) continue;
            String l = lines.get(li);
            if (strayCandidate(l) || isHeading(l) && words(l) <= 8 || li > 0 && needsTitle(lines.get(li - 1))) continue;
            String[] w = l.split("\\s+");
            for (int k = 0; k <= w.length; k++) {
                String prev = k > 0 ? w[k - 1] : (li > 0 && !(li - 1 >= i && li - 1 < j) ? lastWord(lines.get(li - 1)) : null);
                String next = k < w.length ? w[k] : (li + 1 < lines.size() && !(li + 1 >= i && li + 1 < j) ? firstWord(lines.get(li + 1)) : null);
                for (int r = 0; r < (chunk.size() > 1 ? 2 : 1); r++) {
                    int dist = li < i ? i - li : li - j + 1;
                    double g = gain(prev, chunk, next, m, r == 1) - 0.3 * Math.max(0, dist - 1);
                    if (best == null || g > best.gain) { best = new Slot(); best.line = li; best.word = k; best.gain = g; best.reversed = r == 1; }
                }
            }
        }
        return best;
    }

    static String lastWord(String l) { String[] w = l.trim().split("\\s+"); return w[w.length - 1]; }
    static String firstWord(String l) { return l.trim().split("\\s+")[0]; }

    /** يجمع الأسطر فقرات */
    static String paragraphs(List<String> lines, Stats st) {
        List<String> out = new ArrayList<>();
        StringBuilder cur = null;
        String last = "";
        boolean lastHead = false, inTitle = false, afterBare = false;
        for (String x : lines) {
            boolean head = isHeading(x) && (x.endsWith(":") || words(x) <= 8);
            boolean list = LIST.matcher(x).find() && !head;
            boolean lastEnds = ENDS.matcher(last).find() || last.endsWith(":") || last.endsWith("؛") && words(last) < 6;
            boolean newPara = cur == null || head || list || lastHead || lastEnds || x.startsWith("_____");
            // عنوان المحور تحت «المحور الخامس»: يمتد ما دام ينتهي بحرف عطف أو جر، أو كان التالي كلمة أو كلمتين
            if (inTitle && !head) newPara = !(CONT_END.matcher(cur.toString()).find() || words(x) <= 2 && !ENDS.matcher(cur.toString()).find());
            if (newPara) {
                if (cur != null) out.add(cur.toString());
                cur = new StringBuilder(x);
                inTitle = afterBare && !head && words(x) <= 14 && !ENDS.matcher(x).find();
                afterBare = head && needsTitle(x);
            } else {
                cur.append(' ').append(x);
                if (st != null) st.joined++;
            }
            last = cur.toString();
            boolean longOpen = !x.endsWith(":") && !ENDS.matcher(x).find() && words(x) >= 8;
            lastHead = head && !longOpen || newPara && list && words(x) <= 6 && !ENDS.matcher(x).find() && !x.endsWith("،");
            if (inTitle && !newPara && !CONT_END.matcher(last).find()) { inTitle = false; lastHead = true; }
            else if (inTitle && newPara && !CONT_END.matcher(x).find()) { inTitle = false; lastHead = true; }
        }
        if (cur != null) out.add(cur.toString());
        return String.join("\n", out).replaceAll(" +([،.:؛؟!])", "$1");
    }

    /** فهرس آلي من العناوين: «الجزء» مستوى ١، «المحور/الباب/الفصل» ٢، وما دونها ٣؛ والعنوان القصير يُضم إليه السطر الذي يليه */
    public static List<Book.Toc> autoToc(List<String> bodies) {
        // الفهرسة الذكية: تستبعد صفحات القوائم وتميّز الجزء والباب والفصل (والطريقة القديمة احتياطًا)
        List<Book.Toc> smart = SmartToc.build(bodies).toc;
        if (smart.size() >= 2) return smart;
        return autoTocOld(bodies);
    }

    static List<Book.Toc> autoTocOld(List<String> bodies) {
        List<Book.Toc> toc = new ArrayList<>();
        for (int i = 0; i < bodies.size(); i++) {
            String b = bodies.get(i);
            if (b == null) continue;
            String[] ls = b.split("\n");
            // صفحة فهرس الكتاب نفسه (ص: 12 …) لا تؤخذ منها العناوين
            int refs = 0;
            for (String l : ls) if (l.matches(".*(ص|س)\\s*[:.]\\s*[0-9٠-٩]{1,4}.*") || l.matches(".*\\.{4,}.*")) refs++;
            if (refs >= 3) continue;
            for (int k = 0; k < ls.length; k++) {
                String x = ls[k].trim();
                if (x.isEmpty() || !isHeading(x)) continue;
                // أسطر عناوين متتالية من النوع نفسه وسط الكلام = قائمة («الجزء الأول… الجزء الثاني…» في المقدمة)
                if (k > 0 && k + 1 < ls.length && isHeading(ls[k + 1].trim()) && sameKind(x, ls[k + 1]) && !bareHeading(x)) { k++; while (k + 1 < ls.length && isHeading(ls[k + 1].trim()) && sameKind(x, ls[k + 1])) k++; continue; }
                String p = bare(x);
                java.util.regex.Matcher mm = HEAD.matcher(p);
                if (!mm.find()) continue;
                String kw = mm.group(1);
                int level = kw.matches("الجزء|مقدمة|المقدمة|تقديم|خاتمة|الخاتمة|إهداء|اهداء|تمهيد") ? 1 : kw.matches("الباب|باب|المحور|محور|الفصل|فصل|المبحث|مبحث") ? 2 : 3;
                String title = p.replaceAll("[:：]\\s*$", "").trim();
                // «المحور الأول:» وحده ← يُضم إليه العنوان الذي تحته
                if (words(p) <= 3 && k + 1 < ls.length) {
                    String nx = ls[k + 1].trim();
                    if (!nx.isEmpty() && words(nx) <= 16 && !isHeading(nx)) title = title + ": " + nx.replaceAll("[:.]\\s*$", "");
                }
                if (title.length() > 120) title = title.substring(0, 117) + "…";
                toc.add(new Book.Toc(i, level, title));
            }
        }
        return toc;
    }

    static boolean sameKind(String a, String b) {
        java.util.regex.Matcher x = HEAD.matcher(bare(a)), y = HEAD.matcher(bare(b));
        return x.find() && y.find() && x.group(1).equals(y.group(1));
    }

    /** يطبَّق على كتاب: المتن مُصلحًا، ورقم المطبوع إن وُجد */
    public static Stats applyToBook(Book b, Options o, Stats st) {
        if (st == null) st = new Stats();
        List<String> bodies = new ArrayList<>();
        for (Book.Page p : b.pages) bodies.add(p.body);
        List<String> fixed = new ArrayList<>();
        String[] pr = fixAll(bodies, o, st, fixed);
        for (int i = 0; i < b.pages.size(); i++) {
            Book.Page p = b.pages.get(i);
            p.body = fixed.get(i);
            if (pr[i] != null && !pr[i].isEmpty()) p.page = pr[i];
        }
        return st;
    }

    public static List<Book.Toc> autoTocBook(Book b) {
        List<String> bodies = new ArrayList<>();
        for (Book.Page p : b.pages) bodies.add(p.body);
        return autoToc(bodies);
    }

    /** هل الكتاب محوَّل من صور؟ (رقم صفحة منفرد في أول الصفحة أو آخرها في كثير من الصفحات) */
    public static boolean looksOcr(Book b) {
        int n = b.pages.size(), hits = 0;
        if (n < 5) return false;
        for (Book.Page p : b.pages) {
            String[] ls = (p.body == null ? "" : p.body).trim().split("\n");
            if (ls.length < 2) continue;
            if (DIGITS.matcher(ls[0].trim()).matches() || DIGITS.matcher(ls[ls.length - 1].trim()).matches()) hits++;
        }
        return hits * 10 >= n * 4;
    }

    /** الكتاب كله: يبني النموذج من نصه ثم يصلح كل صفحة؛ يُرجع رقم المطبوع لكل صفحة */
    public static String[] fixAll(List<String> bodies, Options o, Stats st, List<String> fixed) {
        Model m = model(bodies);
        String[] printed = new String[bodies.size()];
        for (int i = 0; i < bodies.size(); i++) {
            String[] r = fixPage(bodies.get(i), i, m, o, st);
            fixed.add(r[0]);
            printed[i] = r[1];
        }
        return printed;
    }
}
