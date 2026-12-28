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
 * الفهرسة الذكية: عناوين الكتاب من متنه بمستوياتها (جزء ← باب ← فصل ← مبحث ← مطلب ← مسألة)،
 * مع استبعاد «صفحات القوائم»: الصفحة التي تعلن الأبواب والفصول في المقدمة أو فهرس الكتاب نفسه،
 * ولو اختلطت أنواعها (جزء، باب، فصل…) أو كانت بلا أرقام صفحات. عناوينها تُستعمل دليلًا يُبحث به عن مواضعها في المتن.
 * والعنوان الذي يتكرر في رؤوس الصفحات يؤخذ أول موضع له فقط. والنتيجة تُعرض للمراجعة قبل اعتمادها.
 */
public final class SmartToc {
    private SmartToc() { }

    public static final class Result {
        public final List<Book.Toc> toc = new ArrayList<>();
        /** عناوين استُبعدت (من صفحات القوائم أو المكررة)، يمكن إرجاعها */
        public final List<Book.Toc> excluded = new ArrayList<>();
        public final Set<Integer> listPages = new HashSet<>();
    }

    // نوع العنوان ورتبته الأصلية: الأصغر أعلى
    private static final String[][] KINDS = {
            {"الجزء|جزء|الكتاب|كتاب|المجلد|السفر", "0"},
            {"القسم|قسم|المحور|محور", "1"},
            {"الباب|باب", "2"},
            {"الفصل|فصل", "3"},
            {"المبحث|مبحث", "4"},
            {"المطلب|مطلب", "5"},
            {"المسألة|مسألة|الفرع|فرع|المقصد|مقصد", "6"},
    };
    private static final Pattern FRONT = Pattern.compile("^(مقدمة|المقدمة|تقديم|التقديم|تمهيد|التمهيد|خاتمة|الخاتمة|الإهداء|إهداء|اهداء|المدخل|مدخل|الملاحق|ملحق|الفهرس|فهرس الموضوعات|المراجع|المصادر والمراجع|قائمة المصادر)(?=[\\s:،.\\-–]|$)");
    private static final String ORD = "الأول|الأولى|الثاني|الثانية|الثالث|الثالثة|الرابع|الرابعة|الخامس|الخامسة|السادس|السادسة|السابع|السابعة|الثامن|الثامنة|التاسع|التاسعة|العاشر|العاشرة|الحادي عشر|الحادية عشرة|الثاني عشر|الثانية عشرة|الثالث عشر|الرابع عشر|الخامس عشر|الأخير|الأخيرة|[0-9٠-٩]{1,3}|[(\\[]?[0-9٠-٩]{1,3}[)\\]]";
    private static final Pattern HEAD;
    static {
        StringBuilder k = new StringBuilder();
        for (String[] x : KINDS) { if (k.length() > 0) k.append('|'); k.append(x[0]); }
        HEAD = Pattern.compile("^(?:[•▪\\-–*]\\s*)?(?:[(\\[]?[0-9٠-٩]{1,3}[)\\].\\-–/]?\\s*)?(" + k + ")(?=[\\s:،.\\-–]|$)\\s*(" + ORD + ")?");
    }
    private static final Pattern PAGE_REF = Pattern.compile("(\\.{3,}|…{2,}|_{4,}|\\s(ص|صفحة|ص\\.)\\s*[:.]?\\s*[0-9٠-٩]{1,4}\\s*$|\\s[0-9٠-٩]{1,4}\\s*$)");

    static String plain(String x) { return Arabic.stripDiacritics(x).replace("ـ", "").replaceAll("\\s+", " ").trim(); }
    static int words(String x) { String t = x.trim(); return t.isEmpty() ? 0 : t.split("\\s+").length; }

    /** رتبة العنوان: 0..6 للأنواع، 9 للمقدمة والخاتمة ونحوهما، -1 ليس عنوانًا */
    static int rank(String line) {
        String p = plain(line);
        if (p.isEmpty() || p.length() > 110 || words(p) > 14) return -1;
        char last = p.charAt(p.length() - 1);
        Matcher m = HEAD.matcher(p);
        if (m.find()) {
            String kw = m.group(1);
            // «باب» في وسط جملة عادية لا عنوان: يُشترط ترتيب أو نقطتان أو سطر قصير
            boolean ordered = m.group(2) != null;
            if (!ordered && words(p) > 6 && ".،,؛".indexOf(last) >= 0) return -1;
            if (!ordered && words(p) > 9) return -1;
            for (String[] k : KINDS) if (kw.matches(k[0])) return Integer.parseInt(k[1]);
        }
        if (FRONT.matcher(p).find() && words(p) <= 6) return 9;
        return -1;
    }

    /** «الفصل الأول» وحده (العنوان في السطر التالي) */
    static boolean bare(String line) {
        String p = plain(line).replaceAll("[:：.\\-–]+\\s*$", "").trim();
        Matcher m = HEAD.matcher(p);
        return m.find() && m.end() >= p.length() - 1;
    }

    /** سطر على هيئة عنوان: قصير وليس في آخره علامة وقف جملة */
    static boolean titleShape(String line) {
        String p = plain(line);
        if (p.isEmpty() || words(p) > 12 || p.length() > 90) return false;
        char last = p.charAt(p.length() - 1);
        return "،,؛".indexOf(last) < 0 && !(last == '.' && words(p) > 8);
    }

    static String key(String title) {
        String p = Arabic.indexForm(plain(title)).replaceAll("[\\p{P}]", " ").replaceAll("\\s+", " ").trim();
        return p;
    }

    public static Result build(List<String> bodies) {
        Result r = new Result();
        int n = bodies.size();
        // 1) صفحات القوائم: عناوين كثيرة متقاربة بلا متن بينها، أو أسطر بأرقام صفحات/نقاط
        boolean[] list = new boolean[n];
        for (int i = 0; i < n; i++) {
            String b = bodies.get(i);
            if (b == null) continue;
            int heads = 0, lines = 0, refs = 0, bodyWords = 0;
            for (String l : b.split("\n")) {
                String t = l.trim();
                if (t.isEmpty()) continue;
                lines++;
                if (PAGE_REF.matcher(plain(t)).find() && words(t) <= 16) refs++;
                if (rank(t.replaceAll("[\\s.…_]*[0-9٠-٩]{1,4}\\s*$", "")) >= 0) heads++;
                else bodyWords += words(t);
            }
            if (lines == 0) continue;
            // فهرس الكتاب نفسه (أرقام صفحات أو نقاط متتابعة)، أو إعلان الأبواب والفصول: عناوين كثيرة ومتن قليل بينها
            if (refs >= 4 && refs * 2 >= lines) list[i] = true;
            else if (heads >= 5 && bodyWords < heads * 8) list[i] = true;
        }
        // القائمة الممتدة: صفحة تالية لقائمة فيها ثلاثة عناوين فأكثر وأكثرها عناوين
        for (int i = 1; i < n; i++) if (!list[i] && list[i - 1] && bodies.get(i) != null) {
            int heads = 0, bodyWords = 0;
            for (String l : bodies.get(i).split("\n")) { String t = l.trim(); if (t.isEmpty()) continue; if (rank(t.replaceAll("[\\s.…_]*[0-9٠-٩]{1,4}\\s*$", "")) >= 0) heads++; else bodyWords += words(t); }
            if (heads >= 3 && bodyWords < heads * 4) list[i] = true;
        }
        for (int i = 0; i < n; i++) if (list[i]) r.listPages.add(i);
        // رؤوس الصفحات المتكررة: عنوان في أول الصفحة أو آخرها في ثلاث صفحات فأكثر
        Map<String, Integer> edge = new HashMap<>();
        for (int i = 0; i < n; i++) {
            if (list[i] || bodies.get(i) == null) continue;
            List<String> ne = new ArrayList<>();
            for (String l : bodies.get(i).split("\n")) if (!l.trim().isEmpty()) ne.add(l.trim());
            if (ne.isEmpty()) continue;
            Set<String> ks = new HashSet<>();
            ks.add(key(ne.get(0))); ks.add(key(ne.get(ne.size() - 1)));
            for (String k : ks) if (!k.isEmpty()) edge.merge(k, 1, Integer::sum);
        }
        // 2) العناوين من المتن
        List<Object[]> found = new ArrayList<>(); // {صفحة، رتبة، عنوان}
        Map<String, Integer> firstAt = new HashMap<>();
        List<String> guide = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            String b = bodies.get(i);
            if (b == null) continue;
            String[] ls = b.split("\n");
            for (int k = 0; k < ls.length; k++) {
                String t = ls[k].trim();
                if (t.isEmpty()) continue;
                String tt = list[i] ? t.replaceAll("[\\s.…_]*[0-9٠-٩]{1,4}\\s*$", "") : t;
                int rk = rank(tt);
                if (rk < 0) continue;
                String title = plain(tt).replaceAll("[:：]\\s*$", "").trim();
                // «الفصل الأول» وحده: يُضم إليه السطر التالي إن كان قصيرًا على هيئة عنوان
                if (bare(tt) && k + 1 < ls.length) {
                    String nx = ls[k + 1].trim();
                    if (!nx.isEmpty() && titleShape(nx) && rank(nx) < 0 && words(nx) <= 10) title = title + ": " + plain(nx).replaceAll("[:.]\\s*$", "");
                }
                if (title.length() > 120) title = title.substring(0, 117) + "…";
                if (list[i]) { guide.add(title); r.excluded.add(new Book.Toc(i, rk, title)); continue; }
                String kk = key(title);
                boolean running = edge.getOrDefault(key(t), 0) >= 3;
                if (running && firstAt.containsKey(kk)) { r.excluded.add(new Book.Toc(i, rk, title)); continue; } // رأس صفحة متكرر
                if (!firstAt.containsKey(kk)) firstAt.put(kk, i);
                found.add(new Object[]{i, rk, title});
            }
        }
        // 3) دليل صفحات القوائم: عنوان أُعلن في القائمة ولم يوجد سطرًا مستقلًا في المتن يُبحث عنه في أول أسطر الصفحات
        Set<String> have = new HashSet<>(firstAt.keySet());
        for (String g : guide) {
            String kg = key(g);
            if (kg.length() < 4 || have.contains(kg)) continue;
            String[] gw = kg.split(" ");
            if (gw.length < 2) continue;
            outer:
            for (int i = 0; i < n; i++) {
                if (list[i] || bodies.get(i) == null) continue;
                String[] ls = bodies.get(i).split("\n");
                for (int k = 0; k < Math.min(6, ls.length); k++) {
                    String lk = key(ls[k]);
                    if (lk.length() >= 4 && (lk.equals(kg) || (lk.startsWith(kg) && words(ls[k]) <= words(g) + 3))) {
                        found.add(new Object[]{i, rank(g) >= 0 ? rank(g) : 9, g});
                        have.add(kg);
                        break outer;
                    }
                }
            }
        }
        java.util.Collections.sort(found, (x, y) -> Integer.compare((Integer) x[0], (Integer) y[0]));
        // 4) المستويات من ترتيب الكتاب: الرتب الموجودة تُضغط إلى 1، 2، 3…؛ والمقدمة والخاتمة في أعلى مستوى
        java.util.TreeSet<Integer> ranks = new java.util.TreeSet<>();
        for (Object[] f : found) if ((Integer) f[1] != 9) ranks.add((Integer) f[1]);
        Map<Integer, Integer> lvl = new LinkedHashMap<>();
        int L = 1;
        for (int rk : ranks) lvl.put(rk, Math.min(L++, 6));
        for (Object[] f : found) {
            int rk = (Integer) f[1];
            int level = rk == 9 ? 1 : lvl.get(rk);
            r.toc.add(new Book.Toc((Integer) f[0], level, (String) f[2]));
        }
        // المستبعدة: رتبتها تُحوَّل إلى مستوى بالطريقة نفسها
        for (int i = 0; i < r.excluded.size(); i++) {
            Book.Toc t = r.excluded.get(i);
            int level = t.level == 9 ? 1 : lvl.containsKey(t.level) ? lvl.get(t.level) : Math.min(6, t.level + 1);
            r.excluded.set(i, new Book.Toc(t.page, level, t.title));
        }
        return r;
    }
}
