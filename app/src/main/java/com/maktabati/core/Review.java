package com.maktabati.core;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * مراجعة التغييرات قبل تطبيقها: يقارن نص كل صفحة قبل التنظيف والتصحيح وبعدهما،
 * فيقسم الفرق إلى تغييرات صغيرة (كلمة، سطر، رمز…) لكل منها نوعه وسياقه،
 * ويقبل المستخدم ما يشاء ويرفض ما يشاء، ثم يُبنى النص من الأصل بالمقبول وحده.
 */
public final class Review {
    private Review() { }

    public static final String SPELL = "إملاء", LINES = "الأسطر والفراغات", PUNCT = "الترقيم", DEL = "حذف",
            ADD = "إضافة", QURAN = "الآيات والتشكيل", FOOT = "الحواشي", CLEAN = "تنظيف", CONTEXT = "السياق والنحو", TOC = "الفهرس";

    public static final class Change {
        public int page;            // رقم الصفحة في الكتاب (من صفر)
        public boolean foot;        // في الحاشية
        public int start, end;      // موضع النص القديم في الأصل
        public String oldText, newText, type, ctxBefore = "", ctxAfter = "", reason = "";
        public String edited;       // نص عدّله المستخدم بدل المقترح
        public int link = -1;       // تغييرات مرتبطة تُقبل وتُرفض معًا (نقل كلمة أو حاشية)
        public int state;           // 0 لم يُقرر، 1 مقبول، 2 مرفوض
        public String replacement() { return edited != null ? edited : newText; }
        public String key() { return type + "|" + oldText.trim() + "→" + newText.trim(); }
    }

    private static final Pattern TOK = Pattern.compile("[\\p{L}\\p{M}\\p{N}_]+|\\s+|.", Pattern.DOTALL);

    static List<String> tokens(String s) {
        List<String> l = new ArrayList<>();
        Matcher m = TOK.matcher(s);
        while (m.find()) l.add(m.group());
        return l;
    }

    /** فرق مايرز على مستوى الكلمات؛ يُرجع لكل عملية: 0 مساوٍ، 1 حذف من القديم، 2 إضافة من الجديد */
    static int[][] diff(List<String> a, List<String> b) {
        int n = a.size(), m = b.size(), max = n + m;
        if (max == 0) return new int[0][];
        int off = max + 1;
        int[] v = new int[2 * max + 3];
        List<int[]> trace = new ArrayList<>(); // لكل d: قيم k من -d إلى d فقط (ذاكرة قليلة)
        int D = -1;
        outer:
        for (int d = 0; d <= max; d++) {
            int[] snap = new int[2 * d + 3];
            for (int k = -d - 1; k <= d + 1; k++) snap[k + d + 1] = (off + k >= 0 && off + k < v.length) ? v[off + k] : 0;
            trace.add(snap);
            for (int k = -d; k <= d; k += 2) {
                int x = (k == -d || (k != d && v[off + k - 1] < v[off + k + 1])) ? v[off + k + 1] : v[off + k - 1] + 1;
                int y = x - k;
                while (x < n && y < m && a.get(x).equals(b.get(y))) { x++; y++; }
                v[off + k] = x;
                if (x >= n && y >= m) { D = d; break outer; }
            }
            if (d > 900) return null; // صفحة تغيرت كلها تقريبًا: تُعرض تغييرًا واحدًا
        }
        List<int[]> ops = new ArrayList<>();
        int x = n, y = m;
        for (int d = D; d > 0; d--) {
            int[] pv = trace.get(d);
            int k = x - y;
            int h = pv.length / 2;
            int pk = (k == -d || (k != d && pv[k - 1 + h] < pv[k + 1 + h])) ? k + 1 : k - 1;
            int px = pv[pk + h], py = px - pk;
            while (x > px && y > py) { ops.add(new int[]{0, x - 1, y - 1}); x--; y--; }
            if (x == px) ops.add(new int[]{2, x, y - 1}); else ops.add(new int[]{1, x - 1, y});
            x = px; y = py;
        }
        while (x > 0 && y > 0) { ops.add(new int[]{0, x - 1, y - 1}); x--; y--; }
        java.util.Collections.reverse(ops);
        return ops.toArray(new int[0][]);
    }

    /** تغييرات صفحة: before → after. pairs أزواج الإملاء «قبل\u0001بعد» من Speller */
    public static List<Change> changes(int page, boolean foot, String before, String after, java.util.Set<String> pairs, boolean atomicType, String atomicLabel) {
        List<Change> out = new ArrayList<>();
        if (before == null) before = "";
        if (after == null) after = "";
        if (before.equals(after)) return out;
        if (atomicType) { Change c = whole(page, foot, before, after, atomicLabel); out.add(c); return out; }
        List<String> a = tokens(before), b = tokens(after);
        int[][] ops = diff(a, b);
        if (ops == null) { out.add(whole(page, foot, before, after, CLEAN)); return out; }
        int[] posA = new int[a.size() + 1];
        for (int i = 0; i < a.size(); i++) posA[i + 1] = posA[i] + a.get(i).length();
        int i = 0;
        while (i < ops.length) {
            if (ops[i][0] == 0) { i++; continue; }
            int j = i;
            StringBuilder del = new StringBuilder(), ins = new StringBuilder();
            int aStart = -1, aEnd = -1, insAt = -1;
            while (j < ops.length) {
                if (ops[j][0] == 0) {
                    // تغييران بينهما مسافة واحدة فقط («انشاء الله» ← «إن شاء الله»): تغيير واحد
                    String tk = a.get(ops[j][1]);
                    if (tk.trim().isEmpty() && j + 1 < ops.length && ops[j + 1][0] != 0 && (aStart >= 0 || insAt >= 0)) {
                        if (aStart < 0) aStart = insAt;
                        aEnd = ops[j][1] + 1; del.append(tk); ins.append(tk); j++; continue;
                    }
                    break;
                }
                if (ops[j][0] == 1) { if (aStart < 0) aStart = ops[j][1]; aEnd = ops[j][1] + 1; del.append(a.get(ops[j][1])); }
                else { ins.append(b.get(ops[j][2])); if (insAt < 0) insAt = ops[j][1]; }
                j++;
            }
            Change c = new Change();
            c.page = page; c.foot = foot;
            if (aStart < 0) { aStart = insAt; aEnd = insAt; }
            c.start = posA[Math.min(aStart, a.size())]; c.end = posA[Math.min(aEnd, a.size())];
            c.oldText = del.toString(); c.newText = ins.toString();
            c.type = classify(c.oldText, c.newText, before, c.start, pairs);
            c.ctxBefore = ctx(before.substring(Math.max(0, c.start - 50), c.start), true);
            c.ctxAfter = ctx(before.substring(c.end, Math.min(before.length(), c.end + 50)), false);
            out.add(c);
            i = j;
        }
        // كلمة نُقلت من موضع إلى آخر في الصفحة (المسح الآلي): الحذف والإضافة يُقبلان معًا
        Map<String, Change> dels = new HashMap<>();
        for (Change c : out) if (c.newText.trim().isEmpty() && !c.oldText.trim().isEmpty()) dels.put(c.oldText.trim(), c);
        int link = page * 1000 + (foot ? 500 : 0);
        for (Change c : out) if (c.oldText.trim().isEmpty() && !c.newText.trim().isEmpty()) {
            Change d = dels.get(c.newText.trim());
            if (d != null && d.link < 0) { d.link = c.link = link++; d.type = c.type = "نقل كلمة"; }
        }
        return out;
    }

    private static Change whole(int page, boolean foot, String before, String after, String type) {
        Change c = new Change();
        c.page = page; c.foot = foot; c.start = 0; c.end = before.length();
        c.oldText = before; c.newText = after; c.type = type;
        return c;
    }

    private static String ctx(String s, boolean tail) {
        s = s.replace('\n', ' ');
        if (tail) { int k = s.indexOf(' '); return k >= 0 && s.length() > 30 ? s.substring(k + 1) : s; }
        int k = s.lastIndexOf(' '); return k > 0 && s.length() > 30 ? s.substring(0, k) : s;
    }

    static String classify(String o, String n, String before, int at, java.util.Set<String> pairs) {
        String ot = o.trim(), nt = n.trim();
        if (o.replaceAll("\\s+", "").equals(n.replaceAll("\\s+", ""))) return LINES;
        if (pairs != null && pairs.contains(ot + "\u0001" + nt)) return SPELL;
        if (pairs != null && !ot.isEmpty()) for (String pr : pairs) { int k = pr.indexOf('\u0001'); if (k > 0 && pr.substring(0, k).contains(ot) && pr.substring(k + 1).contains(nt)) return SPELL; }
        if (Arabic.stripDiacritics(o).replaceAll("[\\s﴿﴾]", "").equals(Arabic.stripDiacritics(n).replaceAll("[\\s﴿﴾]", ""))) return QURAN;
        String po = o.replaceAll("[\\s\\p{P}]", ""), pn = n.replaceAll("[\\s\\p{P}]", "");
        if (po.equals(pn)) return PUNCT;
        if (nt.isEmpty()) return DEL;
        if (ot.isEmpty()) return ADD;
        int q = before.lastIndexOf('﴿', at), qe = before.lastIndexOf('﴾', at);
        if (q >= 0 && q > qe) return QURAN;
        return CLEAN;
    }

    /** يبني النص من الأصل بالتغييرات المقبولة فقط */
    public static String apply(String before, List<Change> accepted) {
        if (accepted.isEmpty()) return before;
        List<Change> l = new ArrayList<>(accepted);
        java.util.Collections.sort(l, (x, y) -> x.start != y.start ? Integer.compare(x.start, y.start) : Integer.compare(x.end, y.end));
        StringBuilder sb = new StringBuilder(before.length());
        int pos = 0;
        for (Change c : l) {
            if (c.start < pos) continue; // متداخل (لا يقع عادة)
            sb.append(before, pos, c.start).append(c.replacement());
            pos = c.end;
        }
        sb.append(before.substring(pos));
        return sb.toString();
    }
}
