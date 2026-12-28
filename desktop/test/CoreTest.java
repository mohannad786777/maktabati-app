import com.maktabati.core.*;

import java.io.*;
import java.util.*;
import java.util.zip.GZIPInputStream;

/**
 * اختبار آلي للمصحح والمراجعة والفهرسة الذكية وحجم ملف الشاملة 3.65؛ يفشل البناء عند أي تراجع.
 * التشغيل: java -cp "desktop/build/stage/*:desktop/test" CoreTest app/src/main/assets
 */
public class CoreTest {
    static int fails = 0;
    static void check(String name, boolean ok, Object info) { System.out.println((ok ? "OK   " : "FAIL ") + name + (info == null ? "" : " " + info)); if (!ok) fails++; }

    public static void main(String[] a) throws Exception {
        String assets = a[0];
        long t0 = System.currentTimeMillis();
        Speller.dict = HunspellLite.load(new GZIPInputStream(new FileInputStream(assets + "/dict/ar.aff.gz")), new GZIPInputStream(new FileInputStream(assets + "/dict/ar.dic.gz")));
        check("dictionary loads", Speller.dict.size() > 400000, Speller.dict.size() + " words, " + (System.currentTimeMillis() - t0) + " ms");
        // 1) المصحح: لا يغيّر الصحيح، ويكشف الخطأ
        String book = "قالت ديبي إن الحب لغة. وكانت ديبي تقرأ الكتاب. وقرأت ديبي الكتاب مرة أخرى. الكتاب جميل والكتاب مفيد.\n"
                + "أعطيت شيئًا لصديقي، واشتريت شيئين. افعل ما تحب. ممن تعلمت؟ حبهما واضح. أمامنا طريق طويل. ووضعت الكتاب. ككل مرة. صوره جميلة في الألبوم. لأنهي العمل. قلت لديبي ذلك.\n"
                + "اذهب واجلس. إني آلي. طريقه وحجره والكره. حدد سلوكك. تتفهم بينكما يا حبيبي.\n"
                + "الاسلام دين عظيم. هاذا كتاب. ذالك الرجل. هذه مسئلة مهمة. قرأت الكتاا أمس.";
        Speller sp = new Speller();
        sp.learn(book);
        String r = sp.correct(book);
        for (String w : new String[]{"شيئًا", "شيئين", "افعل", "ممن", "حبهما", "أمامنا", "ووضعت", "ككل", "صوره", "لأنهي", "لديبي", "اذهب", "اجلس", "إني", "آلي", "طريقه", "حجره", "الكره", "حدد", "سلوكك", "تتفهم", "بينكما", "حبيبي"})
            check("speller keeps «" + w + "»", r.contains(w) && !sp.changes.keySet().toString().contains(w + " ←"), null);
        for (String[] w : new String[][]{{"الاسلام", "الإسلام"}, {"هاذا", "هذا"}, {"ذالك", "ذلك"}, {"مسئلة", "مسألة"}, {"الكتاا", "الكتاب"}})
            check("speller fixes «" + w[0] + "» → «" + w[1] + "»", sp.changes.containsKey(w[0] + " ← " + w[1]), sp.changes);
        // 2) المراجعة: المرفوض لا يُطبَّق، والمقبول كله يعيد الناتج نفسه
        List<Review.Change> ch = Review.changes(0, false, book, r, sp.pairs, false, null);
        check("review lists every change", ch.size() >= 5, ch.size());
        check("review: accepting all = corrected text", Review.apply(book, ch).equals(r), null);
        List<Review.Change> some = new ArrayList<>();
        for (Review.Change c : ch) if (!c.oldText.trim().equals("الاسلام")) some.add(c);
        String part = Review.apply(book, some);
        check("review: rejected change not applied", part.contains("الاسلام") && part.contains("هذا كتاب"), null);
        boolean typed = false;
        for (Review.Change c : ch) if (Review.SPELL.equals(c.type)) typed = true;
        check("review: spelling changes typed", typed, null);
        Random rnd = new Random(7); String al = "اب تث\nجح. خد";
        boolean fz = true;
        for (int t = 0; t < 2000 && fz; t++) {
            StringBuilder x = new StringBuilder(), y = new StringBuilder();
            for (int i = 0; i < rnd.nextInt(80); i++) x.append(al.charAt(rnd.nextInt(al.length())));
            for (int i = 0; i < rnd.nextInt(80); i++) y.append(al.charAt(rnd.nextInt(al.length())));
            fz = Review.apply(x.toString(), Review.changes(0, false, x.toString(), y.toString(), null, false, null)).equals(y.toString());
        }
        check("review: diff rebuilds text (fuzz)", fz, null);
        // 3) الفهرسة الذكية: صفحة إعلان الفصول المختلطة لا تضيف مدخلًا، والعناوين الحقيقية مرة واحدة بمستوياتها
        List<String> p = new ArrayList<>();
        p.add("مقدمة المؤلف\nالحمد لله رب العالمين، وبعد فهذا كتاب في الأدب وقد جعلته على أجزاء وأبواب وفصول كما يلي.");
        StringBuilder lst = new StringBuilder("وقد قسمت الكتاب هكذا:\n");
        String[] ks = {"الجزء الأول: في العلم", "الباب الأول: فضل العلم", "الفصل الأول: طلب العلم", "الفصل الثاني: آداب الطالب", "الباب الثاني: العمل", "الفصل الأول: العمل بالعلم", "الجزء الثاني: في الأدب", "الباب الثالث: الأخلاق", "الفصل الأول: الصدق", "الفصل الثاني: الأمانة", "الباب الرابع: المعاملات", "الفصل الأول: البيع", "الفصل الثاني: الإجارة", "الباب الخامس: النكاح", "الفصل الأول: الخطبة", "الفصل الثاني: العقد", "الجزء الثالث: في الرقائق", "الباب السادس: الزهد", "الفصل الأول: ذم الدنيا", "الفصل الثاني: ذكر الموت", "الباب السابع: التوبة", "الفصل الأول: شروطها", "الخاتمة"};
        for (String k : ks) lst.append(k).append("\n");
        p.add(lst.toString());
        p.add("الجزء الأول: في العلم\nالباب الأول: فضل العلم\nالفصل الأول\nطلب العلم\nقال العلماء إن طلب العلم فريضة على كل مسلم وهذا كلام طويل في المتن يشرح ذلك ويفصله تفصيلا كثيرا.");
        p.add("فضل العلم\nكلام في المتن طويل جدا عن آداب العلم والعلماء وما ينبغي لطالب العلم أن يتحلى به من الصبر والجلد.\nالفصل الثاني: آداب الطالب\nكلام آخر في المتن.");
        p.add("فضل العلم\nالباب الثاني: العمل\nالفصل الأول: العمل بالعلم\nالكلام هنا في المتن طويل جدا عن العمل وأهميته وثمرته في الدنيا والآخرة عند العلماء.");
        p.add("فضل العلم\nالجزء الثاني: في الأدب\nالباب الثالث: الأخلاق\nالفصل الأول: الصدق\nالمتن هنا طويل عن الصدق وأهله ومنزلته في الشريعة وأقوال السلف فيه كثيرة جدا.");
        SmartToc.Result st = SmartToc.build(p);
        boolean noList = true;
        for (Book.Toc t : st.toc) if (t.page == 1) noList = false;
        check("smart toc ignores the mixed list page", noList && st.listPages.contains(1), st.listPages);
        Set<String> once = new HashSet<>(); boolean dup = false;
        for (Book.Toc t : st.toc) if (!once.add(t.title)) dup = true;
        check("smart toc: each real heading once", !dup && st.toc.size() == 10, st.toc.size());
        int lj = -1, lb = -1, lf = -1;
        for (Book.Toc t : st.toc) { if (t.title.startsWith("الجزء الأول")) lj = t.level; if (t.title.startsWith("الباب الأول")) lb = t.level; if (t.title.startsWith("الفصل الأول: طلب")) lf = t.level; }
        check("smart toc levels part > chapter > section", lj == 1 && lb == 2 && lf == 3, lj + "," + lb + "," + lf);
        // 4) الشاملة 3.65: لا تضخيم
        byte[] small = gunzip(new FileInputStream(a.length > 1 ? a[1] : "desktop/src/main/resources/bok/template_small.bok.gz"));
        BokWriter.Data d = new BokWriter.Data();
        d.title = "كتاب اختبار"; d.author = "مؤلف"; d.betaka = "الكتاب: كتاب اختبار\r\nالمؤلف: مؤلف";
        long textBytes = 0;
        for (int i = 1; i <= 400; i++) { String t = "صفحة " + i + " " + "نص عربي للاختبار ".repeat(40); textBytes += t.length() * 2L; d.pages.add(new BokWriter.Page(t, "1", i)); }
        d.toc.add(new BokWriter.Toc(1, "المقدمة", 1));
        byte[] bok = BokWriter.build(small, (java.util.concurrent.Callable<byte[]>) () -> { throw new IllegalStateException("big template not needed"); }, d, 10001);
        long cp = textBytes / 2; // النص في الشاملة بترميز 1256: حرف = بايت
        check("bok not bloated (400 pages)", bok.length < cp * 3 / 2 + 250_000, bok.length + " bytes for ~" + cp + " bytes of text (template 221184)");
        Book back = Importer.fromBok(writeTmp(bok), "x", null).get(0);
        check("bok reads back", back.pages.size() == 400 && back.pages.get(9).body.contains("صفحة 10"), back.pages.size());
        System.out.println(fails == 0 ? "CORE ALL OK" : "CORE FAILED: " + fails);
        System.exit(fails == 0 ? 0 : 1);
    }

    static byte[] gunzip(InputStream in) throws IOException {
        try (GZIPInputStream g = new GZIPInputStream(in)) { ByteArrayOutputStream b = new ByteArrayOutputStream(); byte[] buf = new byte[65536]; int n; while ((n = g.read(buf)) > 0) b.write(buf, 0, n); return b.toByteArray(); }
    }

    static File writeTmp(byte[] b) throws IOException { File f = File.createTempFile("coretest", ".bok"); try (FileOutputStream o = new FileOutputStream(f)) { o.write(b); } f.deleteOnExit(); return f; }
}
