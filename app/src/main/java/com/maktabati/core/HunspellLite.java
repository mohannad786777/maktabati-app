package com.maktabati.core;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * مدقق Hunspell مصغّر بلغة Java خالصة (يعمل على أندرويد والحاسوب) لقاموس Ayaspell العربي:
 * يقرأ ملف القواعد (aff) وقائمة الكلمات (dic، مرتبة مسبقًا) ويعرف هل الكلمة صحيحة:
 * الكلمة كما هي، أو بسابقة واحدة ولاحقة أو لاحقتين، بشروط القواعد وأصناف الاستمرار (AF).
 * لا يقترح وحده؛ الاقتراح في Speller بحسب أخطاء المسح الآلي وتكرار الكلمة في الكتاب.
 * الذاكرة: الكلمات في مصفوفة حروف واحدة مع فهارس (نحو 10 م.ب لـ 466 ألف كلمة).
 */
public final class HunspellLite {
    private static final class Affix {
        int flag; boolean cross; String strip, add; int cont; Pattern cond; int condLen; boolean any;
        boolean condOk(String root, boolean suffix) {
            if (any) return true;
            if (root.length() < condLen) return false;
            return cond.matcher(suffix ? root.substring(root.length() - condLen) : root.substring(0, condLen)).matches();
        }
    }

    private final Map<String, Integer> flagIds = new HashMap<>();
    private final List<BitSet> aliases = new ArrayList<>(); // 0 = بلا أصناف
    private final Map<String, List<Affix>> sfx = new HashMap<>(), pfx = new HashMap<>();
    private int maxSfx, maxPfx;
    private char[] blob;
    private int[] off;     // بداية كل كلمة؛ off[n] = نهاية الأخيرة
    private short[] alias;
    private int n;

    private int fid(String f) { Integer i = flagIds.get(f); if (i == null) { i = flagIds.size(); flagIds.put(f, i); } return i; }

    private BitSet flags(String s, boolean useAlias) {
        if (s == null || s.isEmpty()) return aliases.get(0);
        if (useAlias && s.matches("\\d+")) { int a = Integer.parseInt(s); return a < aliases.size() ? aliases.get(a) : aliases.get(0); }
        BitSet b = new BitSet();
        for (int i = 0; i + 1 < s.length(); i += 2) b.set(fid(s.substring(i, i + 2)));
        return b;
    }

    private int aliasOf(String s, boolean useAlias) {
        if (s == null || s.isEmpty()) return 0;
        if (useAlias && s.matches("\\d+")) { int a = Integer.parseInt(s); return a < aliases.size() ? a : 0; }
        aliases.add(flags(s, false));
        return aliases.size() - 1;
    }

    public static HunspellLite load(InputStream aff, InputStream dic) throws IOException {
        HunspellLite h = new HunspellLite();
        h.aliases.add(new BitSet());
        h.readAff(aff);
        h.readDic(dic);
        return h;
    }

    private void readAff(InputStream in) throws IOException {
        BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
        String line;
        boolean useAlias = false;
        Map<String, Boolean> cross = new HashMap<>();
        while ((line = r.readLine()) != null) {
            line = line.trim();
            if (line.isEmpty() || line.startsWith("#")) continue;
            String[] p = line.split("[ \\t]+");
            if (p[0].equals("AF") && p.length >= 2 && !p[1].matches("\\d+")) { aliases.add(flags(p[1], false)); useAlias = true; continue; }
            if (!(p[0].equals("SFX") || p[0].equals("PFX")) || p.length < 4) continue;
            boolean isS = p[0].equals("SFX");
            if (p.length == 4 && (p[2].equals("Y") || p[2].equals("N"))) { cross.put(p[0] + p[1], p[2].equals("Y")); continue; }
            if (p.length == 4) p = new String[]{p[0], p[1], p[2], p[3], "."}; // بلا شرط = أي حرف
            Affix a = new Affix();
            a.flag = fid(p[1]);
            a.cross = Boolean.TRUE.equals(cross.get(p[0] + p[1]));
            a.strip = p[2].equals("0") ? "" : p[2];
            String add = p[3]; int sl = add.indexOf('/');
            a.cont = sl >= 0 ? aliasOf(add.substring(sl + 1), useAlias) : 0;
            add = sl >= 0 ? add.substring(0, sl) : add;
            a.add = add.equals("0") ? "" : add;
            String c = p[4];
            a.any = c.equals(".");
            if (!a.any) {
                a.cond = Pattern.compile(c.replace(".", "[\\s\\S]"));
                int len = 0;
                for (int i = 0; i < c.length(); i++) { if (c.charAt(i) == '[') { i = c.indexOf(']', i); if (i < 0) break; } len++; }
                a.condLen = len;
            }
            Map<String, List<Affix>> m = isS ? sfx : pfx;
            m.computeIfAbsent(a.add, k -> new ArrayList<>()).add(a);
            if (isS) maxSfx = Math.max(maxSfx, a.add.length()); else maxPfx = Math.max(maxPfx, a.add.length());
        }
        aliasMode = useAlias;
    }
    private boolean aliasMode;

    /** dic: سطر لكل كلمة «الكلمة/الأصناف»، مرتبة بترتيب String.compareTo (يرتبها البناء مسبقًا) */
    private void readDic(InputStream in) throws IOException {
        BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8), 1 << 16);
        StringBuilder chars = new StringBuilder(4_000_000);
        int cap = 500_000;
        int[] o = new int[cap + 1];
        short[] al = new short[cap];
        String line, prev = null;
        boolean sorted = true;
        List<String[]> unsorted = null;
        while ((line = r.readLine()) != null) {
            if (line.isEmpty() || line.charAt(0) == ':' || line.charAt(0) == '#' || Character.isDigit(line.charAt(0))) continue;
            int t = line.indexOf('\t'); if (t >= 0) line = line.substring(0, t);
            int sl = line.indexOf('/');
            String w = sl >= 0 ? line.substring(0, sl) : line, f = sl >= 0 ? line.substring(sl + 1) : "";
            w = w.trim();
            if (w.isEmpty()) continue;
            if (prev != null && w.compareTo(prev) < 0) sorted = false;
            prev = w;
            if (unsorted == null) unsorted = new ArrayList<>();
            unsorted.add(new String[]{w, f});
        }
        if (unsorted == null) unsorted = new ArrayList<>();
        if (!sorted) java.util.Collections.sort(unsorted, (x, y) -> x[0].compareTo(y[0]));
        n = unsorted.size();
        if (n > cap) { o = new int[n + 1]; al = new short[n]; }
        for (int i = 0; i < n; i++) {
            o[i] = chars.length();
            chars.append(unsorted.get(i)[0]);
            al[i] = (short) aliasOf(unsorted.get(i)[1], aliasMode);
        }
        o[n] = chars.length();
        blob = new char[chars.length()];
        chars.getChars(0, chars.length(), blob, 0);
        off = o; alias = al;
    }

    public int size() { return n; }

    private int cmp(int i, String w) {
        int a = off[i], e = off[i + 1], la = e - a, lb = w.length(), m = Math.min(la, lb);
        for (int k = 0; k < m; k++) { int d = blob[a + k] - w.charAt(k); if (d != 0) return d; }
        return la - lb;
    }

    /** أول موضع للكلمة أو -1 */
    private int find(String w) {
        int lo = 0, hi = n - 1;
        while (lo <= hi) {
            int mid = (lo + hi) >>> 1, c = cmp(mid, w);
            if (c < 0) lo = mid + 1; else if (c > 0) hi = mid - 1;
            else { while (mid > 0 && cmp(mid - 1, w) == 0) mid--; return mid; }
        }
        return -1;
    }

    /** أصناف كل مدخل بهذا اللفظ */
    private List<BitSet> entries(String w) {
        int i = find(w);
        if (i < 0) return null;
        List<BitSet> l = new ArrayList<>(2);
        for (; i < n && cmp(i, w) == 0; i++) l.add(aliases.get(alias[i]));
        return l;
    }

    private final Map<String, Boolean> cache = new java.util.concurrent.ConcurrentHashMap<>();

    /** هل الكلمة صحيحة في القاموس (بلا تشكيل) */
    public boolean spell(String w) {
        if (w == null || w.isEmpty()) return false;
        Boolean c = cache.get(w);
        if (c != null) return c;
        boolean ok = check(w);
        if (cache.size() < 400_000) cache.put(w, ok);
        return ok;
    }

    private boolean check(String w) {
        if (find(w) >= 0) return true;
        if (sfxCheck(w, null)) return true;
        for (int k = Math.min(maxPfx, w.length() - 1); k >= 0; k--) {
            List<Affix> l = pfx.get(w.substring(0, k));
            if (l == null) continue;
            for (Affix p : l) {
                String root = p.strip + w.substring(k);
                if (root.isEmpty() || !p.condOk(root, false)) continue;
                List<BitSet> es = entries(root);
                if (es != null) for (BitSet e : es) if (e.get(p.flag)) return true;
                if (p.cross && sfxCheck(root, p)) return true;
            }
        }
        return false;
    }

    private boolean sfxCheck(String w, Affix p) {
        for (int k = Math.min(maxSfx, w.length() - 1); k >= 0; k--) {
            List<Affix> l = sfx.get(w.substring(w.length() - k));
            if (l == null) continue;
            for (Affix s1 : l) {
                if (k == 0 && s1.strip.isEmpty() && p == null) continue; // لا شيء يُنزع: سبق البحث عن الكلمة كما هي
                if (p != null && !s1.cross) continue;
                String r1 = w.substring(0, w.length() - k) + s1.strip;
                if (r1.isEmpty() || !s1.condOk(r1, true)) continue;
                BitSet c1 = aliases.get(s1.cont);
                List<BitSet> es = entries(r1);
                if (es != null) for (BitSet e : es) {
                    boolean sOk = e.get(s1.flag) || (p != null && aliases.get(p.cont).get(s1.flag) && e.get(p.flag));
                    if (sOk && (p == null || e.get(p.flag) || c1.get(p.flag))) return true;
                }
                // لاحقتان: الداخلية في أصناف الكلمة، والخارجية في أصناف استمرار الداخلية
                for (int k2 = Math.min(maxSfx, r1.length() - 1); k2 >= 0; k2--) {
                    List<Affix> l2 = sfx.get(r1.substring(r1.length() - k2));
                    if (l2 == null) continue;
                    for (Affix s2 : l2) {
                        BitSet c2 = aliases.get(s2.cont);
                        if (!c2.get(s1.flag)) continue;
                        if (k2 == 0 && s2.strip.isEmpty() && s2 == s1) continue;
                        String r2 = r1.substring(0, r1.length() - k2) + s2.strip;
                        if (r2.isEmpty() || !s2.condOk(r2, true)) continue;
                        List<BitSet> e2 = entries(r2);
                        if (e2 != null) for (BitSet e : e2)
                            if (e.get(s2.flag) && (p == null || e.get(p.flag) || c2.get(p.flag) || c1.get(p.flag))) return true;
                    }
                }
            }
        }
        return false;
    }
}
