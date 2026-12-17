package com.maktabati.app;

import com.maktabati.core.Arabic;

import java.util.ArrayList;
import java.util.List;

/**
 * الترتيب الذكي للنتائج: العبارة المتصلة كما كُتبت أولًا، ثم الكلمات متقاربة بترتيبها، ثم متقاربة بأي ترتيب،
 * ثم الكلمات متفرقة؛ ويُفضَّل ما بدأت كلماته بالكلمة نفسها (لا جزءًا من كلمة أطول).
 */
final class DeskSmart {
    private DeskSmart() { }

    static List<String> words(String s) {
        List<String> l = new ArrayList<>();
        for (String w : Arabic.indexForm(s == null ? "" : s).split(" ")) if (!w.isEmpty() && !w.startsWith("-")) l.add(w);
        return l;
    }

    /** موضع كلمة البحث في كلمة النص: 2 مطابقة تامة، 1 بلاصقة (و، ف، ب، ل، ك، ال)، 0 لا */
    static int match(String tw, String qw) {
        if (tw.equals(qw)) return 2;
        if (tw.endsWith(qw) && tw.length() - qw.length() <= 3) { String pre = tw.substring(0, tw.length() - qw.length()); if (pre.matches("[وفبلكس]?(ال)?|[وف]?[بلك]ال|[وف]?ل")) return 1; }
        if (tw.startsWith(qw) && tw.length() - qw.length() <= 2) return 1;
        return 0;
    }

    static int score(String text, String query) {
        List<String> q = words(query);
        if (q.isEmpty()) return 0;
        String[] t = Arabic.indexForm(text == null ? "" : text).split(" ");
        int n = q.size();
        // 1) العبارة متصلة بترتيبها
        int bestSeq = 0;
        for (int i = 0; i + n <= t.length; i++) {
            int s = 0; boolean ok = true;
            for (int k = 0; k < n; k++) { int m = match(t[i + k], q.get(k)); if (m == 0) { ok = false; break; } s += m; }
            if (ok) bestSeq = Math.max(bestSeq, s);
        }
        if (bestSeq > 0) return 10000 + bestSeq * 10 + count(t, q);
        // 2) أصغر نافذة تجمع الكلمات كلها
        int[] last = new int[n];
        java.util.Arrays.fill(last, -1000000);
        int bestWin = Integer.MAX_VALUE; boolean ordered = false;
        for (int i = 0; i < t.length; i++) {
            for (int k = 0; k < n; k++) if (match(t[i], q.get(k)) > 0) last[k] = i;
            int lo = Integer.MAX_VALUE, hi = Integer.MIN_VALUE;
            for (int v : last) { lo = Math.min(lo, v); hi = Math.max(hi, v); }
            if (lo >= 0 && hi - lo < bestWin) {
                bestWin = hi - lo;
                boolean o = true; for (int k = 1; k < n; k++) if (last[k] < last[k - 1]) { o = false; break; }
                ordered = o;
            }
        }
        if (bestWin != Integer.MAX_VALUE) return Math.max(1000, 8000 - bestWin * 60) + (ordered ? 500 : 0) + count(t, q);
        // 3) بعض الكلمات
        int have = 0;
        for (String w : q) for (String x : t) if (match(x, w) > 0) { have++; break; }
        return have * 100 + count(t, q);
    }

    static int count(String[] t, List<String> q) {
        int c = 0;
        for (String x : t) for (String w : q) if (match(x, w) > 0) c++;
        return Math.min(c, 99);
    }
}
