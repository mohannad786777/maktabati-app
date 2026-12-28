package com.maktabati.core;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * الفهرسة الذكية: يقترح عدة فهارس للكتاب يختار المستخدم منها ويعدّلها قبل اعتمادها.
 * يعتمد على هيئة السطر (قصير، منفرد، بلا علامة وقف في آخره) وكلمات العناوين والترقيم.
 */
public final class TocDetector {
    private TocDetector() { }

    public interface PageSource {
        int count();
        String body(int i);
        String label(int i);   // رقم الصفحة المطبوع
    }

    public static final class Candidate {
        public final String key, name, note;
        public final List<Book.Toc> toc = new ArrayList<>();
        /** عناوين استبعدتها الفهرسة الذكية (صفحات القوائم والرؤوس المكررة) لعرضها وإرجاع ما يشاء المستخدم */
        public final List<Book.Toc> excluded = new ArrayList<>();
        Candidate(String key, String name, String note) { this.key = key; this.name = name; this.note = note; }
    }

    private static final Pattern KW = Pattern.compile("^(?:[\\(\\[«]\\s*)?(كتاب|الكتاب|باب|الباب|فصل|الفصل|المبحث|مبحث|المطلب|مطلب|المسألة|مسألة|فرع|الفرع|تمهيد|التمهيد|مقدمة|المقدمة|خاتمة|الخاتمة|تنبيه|فائدة|القسم|قسم|الجزء|الموضوع|الدرس|المحاضرة|الحلقة)(?=[\\s:،.\\-–]|$)");
    private static final Pattern ORD = Pattern.compile("^(أولا|أولًا|ثانيا|ثانيًا|ثالثا|ثالثًا|رابعا|رابعًا|خامسا|خامسًا|سادسا|سادسًا|سابعا|سابعًا|ثامنا|ثامنًا|تاسعا|تاسعًا|عاشرا|عاشرًا)\\s*[:\\-–.]?");
    private static final Pattern NUM = Pattern.compile("^[\\(\\[]?[0-9٠-٩]{1,3}\\s*[\\)\\]\\-–.:/]\\s*\\S");
    private static final Pattern NTH = Pattern.compile("^(المبحث|المطلب|الفصل|الباب|القسم|الكتاب|الفرع|المسألة|الدرس)\\s+(الأول|الثاني|الثالث|الرابع|الخامس|السادس|السابع|الثامن|التاسع|العاشر|الحادي|[0-9٠-٩]+)");
    private static final String END = ".،,؛;!؟?»﴾)";

    public static int keywordLevel(String plain) {
        java.util.regex.Matcher m = KW.matcher(plain);
        if (!m.find()) return 0;
        String k = m.group(1).replace("ال", "");
        switch (k) {
            case "كتاب": case "جزء": case "قسم": case "مقدمة": case "خاتمة": case "تمهيد": return 1;
            case "باب": case "موضوع": case "درس": case "محاضرة": case "حلقة": return 2;
            case "فصل": case "مبحث": return 3;
            default: return 4;
        }
    }

    /** يعيد الاقتراحات مرتبة: الأصلي، الهيئة، الكلمات، الترقيم، كل عدد من الصفحات */
    public static List<Candidate> detect(PageSource src, List<Book.Toc> original, int everyN) {
        List<Candidate> out = new ArrayList<>();
        if (original != null && !original.isEmpty()) {
            Candidate c = new Candidate("original", "فهرس الكتاب الحالي", "كما هو محفوظ الآن");
            c.toc.addAll(original);
            out.add(c);
        }
        List<String> bodies0 = new ArrayList<>();
        for (int i = 0; i < src.count(); i++) bodies0.add(src.body(i));
        final SmartToc.Result sr = SmartToc.build(bodies0);
        {
            if (!sr.toc.isEmpty()) {
                Candidate sm = new Candidate("smart", "الفهرسة الذكية", "الجزء ثم الباب ثم الفصل ثم المبحث بمستوياتها، بلا صفحات إعلان الفصول ولا فهرس الكتاب ولا رؤوس الصفحات المكررة"
                        + (sr.excluded.isEmpty() ? "" : " — استُبعد " + sr.excluded.size() + " عنوانًا يمكنك إرجاعها"));
                sm.toc.addAll(sr.toc);
                sm.excluded.addAll(sr.excluded);
                out.add(sm);
            }
        }
        Candidate lay = new Candidate("layout", "العناوين البارزة في النص", "أسطر قصيرة منفردة بلا علامة وقف (هيئة العنوان)");
        Candidate kw = new Candidate("keywords", "كلمات العناوين", "باب، فصل، كتاب، المبحث، المطلب، مسألة…");
        Candidate num = new Candidate("numbering", "الترقيم", "أولًا وثانيًا، ١- ٢- ، المبحث الأول…");
        Set<String> seenL = new HashSet<>(), seenK = new HashSet<>(), seenN = new HashSet<>();
        int n = src.count();
        for (int i = 0; i < n; i++) {
            String body = src.body(i);
            if (body == null || body.isEmpty() || sr.listPages.contains(i)) continue; // صفحات القوائم ليست عناوين
            String[] lines = body.split("\n");
            // متوسط طول الأسطر في الصفحة
            int cnt = 0; long sum = 0;
            for (String l : lines) { int k = l.trim().length(); if (k > 0) { cnt++; sum += k; } }
            int avg = cnt == 0 ? 0 : (int) (sum / cnt);
            int firstIdx = -1;
            for (int li = 0; li < lines.length; li++) {
                String t = lines[li].trim();
                if (t.isEmpty()) continue;
                if (firstIdx < 0) firstIdx = li;
                if (t.length() > 90) continue;
                String plain = Arabic.stripDiacritics(t).replace("ـ", "").trim();
                if (plain.isEmpty()) continue;
                String key = i + "|" + plain;
                int words = plain.split("\\s+").length;
                char last = plain.charAt(plain.length() - 1);
                boolean ends = END.indexOf(last) >= 0;
                // الكلمات
                int kl = keywordLevel(plain);
                if (kl > 0 && words <= 14 && !plain.endsWith("،") && seenK.add(key)) kw.toc.add(new Book.Toc(i, kl, t));
                // الترقيم
                if ((ORD.matcher(plain).find() || NTH.matcher(plain).find() || NUM.matcher(plain).find() && plain.length() < 70) && words <= 14 && seenN.add(key)) {
                    int lv = NTH.matcher(plain).find() ? Math.max(1, kl) : 2;
                    num.toc.add(new Book.Toc(i, lv, t));
                }
                // الهيئة: سطر قصير منفرد في أول الصفحة أو بين سطرين فارغين
                boolean blankBefore = li == 0 || lines[li - 1].trim().isEmpty() || li == firstIdx;
                boolean blankAfter = li == lines.length - 1 || lines[li + 1].trim().isEmpty();
                boolean shortLine = plain.length() <= 60 && words <= 9 && (avg == 0 || plain.length() < Math.max(25, avg * 0.6));
                boolean standalone = li == firstIdx || blankBefore && blankAfter;
                if (shortLine && standalone && !ends && !plain.matches("^[0-9٠-٩\\s\\-–.]+$") && plain.charAt(0) != '﴿' && plain.charAt(0) != '«'
                        && seenL.add(key)) {
                    lay.toc.add(new Book.Toc(i, kl > 0 ? kl : 2, t));
                }
            }
        }
        normalize(lay.toc); normalize(kw.toc); normalize(num.toc);
        // عناوين الكتب الحديثة والمحوَّلة: الجزء، المحور، الصفة، القاعدة… والعنوان الذي تحت «المحور الأول»
        List<String> bodies = new ArrayList<>();
        for (int i = 0; i < n; i++) bodies.add(src.body(i));
        List<Book.Toc> ot = OcrFix.autoToc(bodies);
        if (!ot.isEmpty()) { Candidate oc = new Candidate("headings", "عناوين الأجزاء والمحاور", "الجزء، المحور، الباب، الفصل، القاعدة، الصفة… مع العنوان الذي تحتها"); oc.toc.addAll(ot); out.add(oc); }
        // الهيئة وحدها تكثر من الاقتراحات إذا لم يكن في الكتاب عناوين حقيقية: نُبقيها إن كانت معقولة
        if (!lay.toc.isEmpty() && lay.toc.size() <= Math.max(8, n * 2)) out.add(lay);
        if (!kw.toc.isEmpty()) out.add(kw);
        if (!num.toc.isEmpty()) out.add(num);
        // كل عدد من الصفحات
        int step = everyN > 0 ? everyN : n <= 30 ? 1 : n <= 300 ? 10 : n <= 3000 ? 50 : 100;
        Candidate ev = new Candidate("every", "كل " + step + " صفحات", "مدخل لكل " + step + " صفحات بأول كلماتها");
        for (int i = 0; i < n; i += step) {
            String first = src.body(i) == null ? "" : src.body(i).trim();
            int nl = first.indexOf('\n');
            if (nl > 0) first = first.substring(0, nl);
            String[] w = first.split("\\s+");
            StringBuilder sb = new StringBuilder();
            for (int k = 0; k < Math.min(7, w.length); k++) sb.append(k > 0 ? " " : "").append(w[k]);
            String lbl = src.label(i);
            ev.toc.add(new Book.Toc(i, 1, "صفحة " + (lbl == null || lbl.isEmpty() ? String.valueOf(i + 1) : lbl)
                    + (sb.length() > 0 ? " — " + sb + (w.length > 7 ? "…" : "") : "")));
        }
        out.add(ev);
        return out;
    }

    /** أقل مستوى يصبح 1 دون فجوات كبيرة */
    static void normalize(List<Book.Toc> toc) {
        if (toc.isEmpty()) return;
        int min = 99;
        for (Book.Toc t : toc) min = Math.min(min, t.level);
        for (Book.Toc t : toc) t.level = Math.max(1, Math.min(5, t.level - min + 1));
    }
}
