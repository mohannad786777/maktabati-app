package com.maktabati.core;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.nio.CharBuffer;
import java.nio.charset.Charset;
import java.nio.charset.CharsetEncoder;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.GZIPInputStream;

/**
 * يكتب كتابًا بصيغة المكتبة الشاملة 3.65 (.bok = Access 97/Jet3، ترميز Windows-1256)
 * انطلاقًا من قالب فارغ أصلي من الشاملة نفسها: تُملأ جداول b&lt;رقم&gt; (النص) وt&lt;رقم&gt; (الفهرس) وMain (البطاقة)،
 * ويُعاد تسمية الجداول برقم الكتاب الجديد. منقول عن كاتب بايثون جُرّب على كتب بآلاف الصفحات.
 */
public final class BokWriter {
    public static final class Page {
        public String nass, part; public int page;
        public Page(String nass, String part, int page) { this.nass = nass; this.part = part; this.page = page; }
    }
    public static final class Toc {
        public int id, level; public String title;
        public Toc(int id, String title, int level) { this.id = id; this.title = title; this.level = level; }
    }
    public static final class Data {
        public final List<Page> pages = new ArrayList<>();
        public final List<Toc> toc = new ArrayList<>();
        public String title = "", betaka = "", author = "", authorInfo = "";
    }

    static final int P = 2048;
    /** أرقام صفحات تعريف الجداول تُقرأ من القالب نفسه (القالب الصغير والكبير يختلفان) */
    private int TB = 68, TT = 12308, TM = 27;

    /** بصمة الشاملة 3.65: أسطر النص (nass) تُفصل بـ CR وحده، لا بـ CRLF (البطاقة Betaka وحدها بـ CRLF) */
    public static String shamelaLines(String s) {
        if (s == null) return " ";
        s = s.replace("\r\n", "\r").replace('\n', '\r');
        return s.isEmpty() ? " " : s;
    }
    private byte[] d; private int len;

    private BokWriter(byte[] tpl) { d = tpl; len = tpl.length; }

    // ------------------------------------------------------------------ أدوات القراءة
    private int u8(int o) { return d[o] & 0xff; }
    private int u16(int o) { return (d[o] & 0xff) | (d[o + 1] & 0xff) << 8; }
    private int u32(int o) { return u16(o) | u16(o + 2) << 16; }
    private void w16(int o, int v) { d[o] = (byte) v; d[o + 1] = (byte) (v >> 8); }
    private void w32(int o, int v) { w16(o, v); w16(o + 2, v >>> 16); }
    private int pages() { return len / P; }

    static final class Col { int type, num, varoff, flags, fixoff, clen; String name; boolean fixed() { return (flags & 1) != 0; } }
    static final class Tdef { int rows, ncols, nidx, nridx, umap, fmap; List<Col> cols = new ArrayList<>(); }

    private Tdef tdef(int n) {
        ByteArrayOutputStream buf = new ByteArrayOutputStream();
        int pg = n; boolean first = true;
        while (pg != 0) { buf.write(d, pg * P + (first ? 0 : 8), first ? P : P - 8); first = false; pg = u32(pg * P + 4); }
        byte[] b = buf.toByteArray();
        ByteBuffer bb = ByteBuffer.wrap(b).order(java.nio.ByteOrder.LITTLE_ENDIAN);
        Tdef t = new Tdef();
        t.rows = bb.getInt(0x0c); t.ncols = bb.getShort(0x19) & 0xffff;
        t.nidx = bb.getInt(0x1b); t.nridx = bb.getInt(0x1f); t.umap = bb.getInt(0x23); t.fmap = bb.getInt(0x27);
        int off = 0x2b + 8 * t.nridx;
        for (int i = 0; i < t.ncols; i++) {
            Col c = new Col();
            c.type = b[off] & 0xff; c.num = bb.getShort(off + 1) & 0xffff; c.varoff = bb.getShort(off + 3) & 0xffff;
            c.flags = b[off + 13] & 0xff; c.fixoff = bb.getShort(off + 14) & 0xffff; c.clen = bb.getShort(off + 16) & 0xffff;
            t.cols.add(c); off += 18;
        }
        Charset cs = Charset.forName("windows-1256");
        for (Col c : t.cols) { int l = b[off] & 0xff; c.name = new String(b, off + 1, l, cs); off += 1 + l; }
        return t;
    }

    private List<Integer> pagesOf(int tdefpg) {
        List<Integer> r = new ArrayList<>();
        for (int n = 0; n < pages(); n++) if (u8(n * P) == 1 && u32(n * P + 4) == tdefpg) r.add(n);
        return r;
    }
    private List<Integer> lvalPages() {
        java.util.Set<Integer> keep = systemLvalPages();
        List<Integer> r = new ArrayList<>();
        for (int n = 0; n < pages(); n++) if (u8(n * P) == 1 && d[n * P + 4] == 'L' && d[n * P + 5] == 'V' && d[n * P + 6] == 'A' && d[n * P + 7] == 'L' && !keep.contains(n)) r.add(n);
        return r;
    }

    /** بصمة الشاملة: صفحات LVAL التي فيها خصائص قاعدة البيانات (MSysDb: AccessVersion وDbBiDi، وSummaryInfo، وUserDefined)
     *  يشير إليها جدول النظام MSysObjects، فلا تُمسح ولا يُكتب فيها نص الكتاب */
    private java.util.Set<Integer> systemLvalPages() {
        java.util.Set<Integer> keep = new java.util.HashSet<>();
        try {
            Tdef t = tdef(2);
            for (int n : pagesOf(2))
                for (int[] row : rows(n)) {
                    if ((u16(n * P + 10 + 2 * row[0]) & 0xC000) != 0) continue;
                    Map<String, byte[]> r = decodeRow(rowBytes(n, row), t);
                    for (Col c : t.cols) {
                        if (c.type != 11 && c.type != 12) continue;
                        byte[] v = r.get(c.name);
                        if (v == null || v.length < 12 || (v[3] & 0x80) != 0) continue;
                        int dp = (v[4] & 0xff) | (v[5] & 0xff) << 8 | (v[6] & 0xff) << 16 | (v[7] & 0xff) << 24;
                        keep.add(dp >>> 8);
                    }
                }
        } catch (Exception ignored) { }
        return keep;
    }
    /** صفوف صفحة: {رقم، بداية، نهاية} */
    private List<int[]> rows(int n) {
        int nr = u16(n * P + 8), prev = P;
        List<int[]> r = new ArrayList<>();
        for (int i = 0; i < nr; i++) { int o = u16(n * P + 10 + 2 * i), start = o & 0x0fff; r.add(new int[]{i, start, prev}); prev = start; }
        return r;
    }
    private byte[] rowBytes(int n, int[] row) { return Arrays.copyOfRange(d, n * P + row[1], n * P + row[2]); }

    static Map<String, byte[]> decodeRow(byte[] r, Tdef t) {
        int nc = t.cols.size(), bm = (nc + 7) / 8, L = r.length;
        int nvar = r[L - bm - 1] & 0xff, cp = L - bm - 2;
        int[] offs = new int[nvar + 1];
        for (int i = 0; i <= nvar; i++) offs[i] = r[cp - i] & 0xff;
        Map<String, byte[]> out = new HashMap<>();
        for (Col c : t.cols) {
            boolean isnull = ((r[L - bm + c.num / 8] >> (c.num % 8)) & 1) == 0;
            byte[] v;
            if (c.fixed()) v = Arrays.copyOfRange(r, 1 + c.fixoff, 1 + c.fixoff + c.clen);
            else { int i = c.varoff; v = i < nvar ? Arrays.copyOfRange(r, offs[i], offs[i + 1]) : new byte[0]; }
            out.put(c.name, isnull ? null : v);
        }
        return out;
    }

    static byte[] encodeRow(Map<String, byte[]> vals, Tdef t) {
        int nc = t.cols.size(), bm = (nc + 7) / 8;
        List<Col> fixed = new ArrayList<>(), vcols = new ArrayList<>();
        for (Col c : t.cols) (c.fixed() ? fixed : vcols).add(c);
        vcols.sort(Comparator.comparingInt(c -> c.varoff));
        int fsz = 0; for (Col c : fixed) fsz = Math.max(fsz, c.fixoff + c.clen);
        ByteArrayOutputStream row = new ByteArrayOutputStream();
        byte[] head = new byte[1 + fsz]; head[0] = (byte) nc;
        byte[] mask = new byte[bm];
        for (Col c : fixed) {
            byte[] v = vals.get(c.name);
            if (v != null) { if (v.length != c.clen) throw new IllegalStateException("طول العمود " + c.name); System.arraycopy(v, 0, head, 1 + c.fixoff, c.clen); mask[c.num / 8] |= 1 << (c.num % 8); }
        }
        row.write(head, 0, head.length);
        int[] offs = new int[vcols.size() + 1];
        for (int i = 0; i < vcols.size(); i++) {
            Col c = vcols.get(i); offs[i] = row.size(); byte[] v = vals.get(c.name);
            if (v != null) { row.write(v, 0, v.length); mask[c.num / 8] |= 1 << (c.num % 8); }
        }
        offs[vcols.size()] = row.size();
        for (int i = offs.length - 1; i >= 0; i--) row.write(offs[i]);
        row.write(vcols.size());
        row.write(mask, 0, mask.length);
        byte[] out = row.toByteArray();
        if (out.length >= 256) throw new IllegalStateException("صف طويل: " + out.length);
        return out;
    }

    static byte[] memoHdr(int length, int flag, int dp) {
        byte[] h = new byte[12];
        h[0] = (byte) length; h[1] = (byte) (length >> 8); h[2] = (byte) (length >> 16); h[3] = (byte) flag;
        h[4] = (byte) dp; h[5] = (byte) (dp >> 8); h[6] = (byte) (dp >> 16); h[7] = (byte) (dp >>> 24);
        return h;
    }
    static byte[] cat(byte[] a, byte[] b) { byte[] r = Arrays.copyOf(a, a.length + b.length); System.arraycopy(b, 0, r, a.length, b.length); return r; }
    static byte[] L1(int v) { return new byte[]{(byte) v, (byte) (v >> 8), (byte) (v >> 16), (byte) (v >>> 24)}; }

    private byte[] emptyPage(byte[] tag) {
        byte[] b = new byte[P]; b[0] = 1; b[1] = 1; w16b(b, 2, P - 10); System.arraycopy(tag, 0, b, 4, 4); return b;
    }
    static void w16b(byte[] b, int o, int v) { b[o] = (byte) v; b[o + 1] = (byte) (v >> 8); }
    private void setPage(int n, byte[] b) { System.arraycopy(b, 0, d, n * P, P); }
    private int appendPage(byte[] b) {
        if (len + P > d.length) d = Arrays.copyOf(d, Math.max(d.length * 3 / 2, len + P * 64));
        System.arraycopy(b, 0, d, len, P); len += P; return len / P - 1;
    }

    /** كاتب صفحات بيانات */
    private final class PW {
        final List<Integer> pages; final byte[] tag; final boolean grow;
        int i = 0, cur = -1, used = 0; final List<byte[]> rows = new ArrayList<>();
        PW(List<Integer> pages, byte[] tag, boolean grow) { this.pages = new ArrayList<>(pages); this.tag = tag; this.grow = grow; }
        void flush() {
            if (cur < 0) return;
            byte[] b = new byte[P]; b[0] = 1; b[1] = 1; System.arraycopy(tag, 0, b, 4, 4);
            int pos = P; int[] offs = new int[rows.size()];
            for (int k = 0; k < rows.size(); k++) { byte[] r = rows.get(k); pos -= r.length; System.arraycopy(r, 0, b, pos, r.length); offs[k] = pos; }
            w16b(b, 8, rows.size());
            for (int k = 0; k < offs.length; k++) w16b(b, 10 + 2 * k, offs[k]);
            w16b(b, 2, pos - (10 + 2 * offs.length));
            setPage(cur, b);
        }
        int add(byte[] r) {
            if (cur < 0 || (P - used) < r.length + 2 || rows.size() >= 255) {
                flush();
                if (i >= pages.size()) { if (!grow) throw new IllegalStateException("امتلأت الصفحات"); pages.add(appendPage(emptyPage(tag))); }
                cur = pages.get(i++); rows.clear(); used = 10;
            }
            rows.add(r); used += r.length + 2;
            return (cur << 8) | (rows.size() - 1);
        }
    }

    // ------------------------------------------------------------------ الترميز
    private static final Charset CP = Charset.forName("windows-1256");
    private static final String[][] REPL = {{"ﷺ", "صلى الله عليه وسلم"}, {"ﷻ", "جل جلاله"}, {"﷽", "بسم الله الرحمن الرحيم"}, {"ٱ", "ا"}, {"ٰ", ""}, {"۟", ""},
            {"ۖ", ""}, {"ۗ", ""}, {"ۚ", ""}, {"ۛ", ""}, {"ۜ", ""}, {"ۘ", ""}, {"ۙ", ""}, {"ڤ", "ف"}, {"ڨ", "ق"}, {"گ", "ك"}, {"ی", "ي"}, {"ک", "ك"}, {"ہ", "ه"},
            {"\u200c", ""}, {"\u200d", ""}, {"\u200e", ""}, {"\u200f", ""}, {"\u00a0", " "}, {"\ufeff", ""}, {"ـ", "ـ"}};

    /** نص يقبله ترميز Windows-1256 (ما لا يُرمَّز يُبدَّل أو يُحذف) */
    public static String cp1256(String s) {
        if (s == null) return "";
        for (String[] r : REPL) if (s.contains(r[0])) s = s.replace(r[0], r[1]);
        CharsetEncoder enc = CP.newEncoder();
        StringBuilder b = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c >= '\u0660' && c <= '\u0669') c = (char) ('0' + (c - '\u0660'));
            else if (c >= '\u06F0' && c <= '\u06F9') c = (char) ('0' + (c - '\u06F0'));
            if (c < 128 || enc.canEncode(c)) b.append(c);
            else if (Character.isWhitespace(c)) b.append(' ');
        }
        return b.toString();
    }
    private static byte[] enc(String s) {
        try { ByteBuffer bb = CP.newEncoder().encode(CharBuffer.wrap(cp1256(s))); byte[] r = new byte[bb.remaining()]; bb.get(r); return r; }
        catch (Exception e) { return cp1256(s).getBytes(CP); }
    }

    // ------------------------------------------------------------------ البناء
    private final List<int[]> pending = new ArrayList<>();
    private PW LV;
    private byte[] memo(String text, boolean inline) {
        if (text == null) return null;
        byte[] b = enc(text);
        if (inline && b.length <= 60) return cat(memoHdr(b.length, 0x80, 0), b);
        if (b.length + 2 <= P - 12) return memoHdr(b.length, 0x40, LV.add(b));
        int n = (b.length + 1899) / 1900; int[] dps = new int[n];
        for (int k = 0; k < n; k++) dps[k] = LV.add(cat(new byte[4], Arrays.copyOfRange(b, k * 1900, Math.min(b.length, (k + 1) * 1900))));
        pending.add(dps);
        return memoHdr(b.length, 0x00, dps[0]);
    }

    public static byte[] template(InputStream gz) throws Exception {
        try (InputStream in = new GZIPInputStream(gz)) {
            ByteArrayOutputStream bo = new ByteArrayOutputStream(26 << 20); byte[] buf = new byte[1 << 16]; int n;
            while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
            return bo.toByteArray();
        }
    }

    /**
     * القالب الصغير أولًا (من كتاب صدّرته الشاملة 3.65 نفسها، 108 صفحات): يخرج الكتاب بحجم نصه كما تصدّر الشاملة.
     * فإن لم يتسع لكتاب ضخم جدًّا رجعنا إلى القالب الكبير.
     */
    public static byte[] build(byte[] small, byte[] big, Data data, int newId) {
        return build(small, () -> big, data, newId);
    }

    /** القالب الكبير لا يُحمَّل (نحو 25 ميغا في الذاكرة) إلا إن لم يتسع الصغير */
    public static byte[] build(byte[] small, java.util.concurrent.Callable<byte[]> big, Data data, int newId) {
        if (small != null) {
            try { return build(small, data, newId); }
            catch (IllegalStateException full) { if (big == null) throw full; }
        }
        try { return build(big.call(), data, newId); }
        catch (RuntimeException e) { throw e; }
        catch (Exception e) { throw new IllegalStateException(e); }
    }

    /** أرقام صفحات تعريف الجداول من MSysObjects: الاسم ← الرقم */
    private Map<String, Integer> catalog() {
        Map<String, Integer> m = new HashMap<>();
        Tdef t = tdef(2);
        for (int n : pagesOf(2))
            for (int[] row : rows(n)) {
                if ((u16(n * P + 10 + 2 * row[0]) & 0xC000) != 0) continue;
                Map<String, byte[]> r = decodeRow(rowBytes(n, row), t);
                byte[] id = r.get("Id"), name = r.get("Name"), type = r.get("Type");
                if (id == null || name == null || type == null || (type[0] & 0xff) != 1) continue;
                m.put(new String(name, CP), (id[0] & 0xff) | (id[1] & 0xff) << 8 | (id[2] & 0xff) << 16);
            }
        return m;
    }

    /** يعلّم صفحة أنها من صفحات الجدول في خريطة استعماله (مضمّنة أو بصفحات خرائط) */
    private void markUsed(int um, int page) {
        int pg = um >>> 8, o = mapRow(um);
        int[] row = rows(pg).get(um & 255);
        int rl = row[2] - row[1];
        if (u8(o) == 0) {
            int start = u32(o + 1), k = page - start;
            if (k < 0 || k >= (rl - 5) * 8) throw new IllegalStateException("خريطة الصفحات المضمّنة لا تتسع");
            d[o + 5 + k / 8] |= 1 << (k % 8);
        } else {
            int per = (P - 4) * 8, idx = page / per, ref = 1 + idx * 4 + 4 <= rl ? u32(o + 1 + idx * 4) : 0;
            if (ref == 0) throw new IllegalStateException("خريطة الصفحات لا تتسع");
            int k = page % per;
            d[ref * P + 4 + k / 8] |= 1 << (k % 8);
        }
    }

    /** يبني الكتاب ويعيد بايتات ملف .bok */
    public static byte[] build(byte[] template, Data data, int newId) {
        BokWriter w = new BokWriter(Arrays.copyOf(template, template.length + P * 256));
        w.len = template.length;
        return w.run(data, newId);
    }

    private byte[] run(Data data, int newId) {
        for (Map.Entry<String, Integer> e : catalog().entrySet()) {
            String n = e.getKey();
            if (n.equals("Main")) TM = e.getValue();
            else if (n.matches("b\\d{5}")) TB = e.getValue();
            else if (n.matches("t\\d{5}")) TT = e.getValue();
        }
        Tdef tb = tdef(TB), tt = tdef(TT), tm = tdef(TM);
        int mainPage = pagesOf(TM).get(0);
        int[] r0 = rows(mainPage).get(0);
        byte[] mrow0 = Arrays.copyOfRange(d, mainPage * P + r0[1], mainPage * P + r0[2]);
        String OLD = String.valueOf(ByteBuffer.wrap(decodeRow(mrow0, tm).get("BkId")).order(java.nio.ByteOrder.LITTLE_ENDIAN).getInt());
        String NEW = String.valueOf(newId);
        if (NEW.length() != 5 || OLD.length() != 5) throw new IllegalArgumentException("رقم الكتاب يجب أن يكون من خمسة أرقام");
        int E = pages();
        byte[] tagB = L1(TB), tagT = L1(TT), tagL = {'L', 'V', 'A', 'L'};
        List<Integer> bpages = pagesOf(TB), tpages = pagesOf(TT), lpages = lvalPages();
        for (int n : bpages) setPage(n, emptyPage(tagB));
        for (int n : tpages) setPage(n, emptyPage(tagT));
        for (int n : lpages) setPage(n, emptyPage(tagL));
        Map<String, byte[]> v = new HashMap<>();
        int maxPart = 1; // طول أطول جزء يحدد طول الصف، فيُحسب عدد الصفوف في الصفحة بدقة
        for (Page pg : data.pages) if (pg.part != null) maxPart = Math.max(maxPart, Math.min(60, enc(pg.part).length));
        v.put("id", L1(1)); v.put("nass", memoHdr(5, 0x40, 0)); v.put("part", cat(memoHdr(maxPart, 0x80, 0), new byte[maxPart])); v.put("page", L1(1)); v.put("hno", null);
        int bsz = encodeRow(v, tb).length;
        v.clear(); v.put("id", L1(1)); v.put("tit", memoHdr(5, 0x40, 0)); v.put("lvl", new byte[]{1}); v.put("sub", new byte[]{0});
        int tsz = encodeRow(v, tt).length;
        int perB = Math.min((P - 10) / (bsz + 2), 255), perT = Math.min((P - 10) / (tsz + 2), 255);
        int nb = data.pages.size(), nt = data.toc.size();
        int needB = Math.max(0, (nb + perB - 1) / perB - bpages.size()), needT = Math.max(0, (nt + perT - 1) / perT - tpages.size());
        List<Integer> newt = new ArrayList<>(), newb = new ArrayList<>();
        for (int k = 0; k < needT; k++) newt.add(E + k);
        for (int k = 0; k < needB; k++) newb.add(E + needT + k);
        for (int k = 0; k < needT; k++) appendPage(emptyPage(tagT));
        for (int k = 0; k < needB; k++) appendPage(emptyPage(tagB));
        for (int p : newb) markUsed(tb.umap, p);
        for (int p : newt) markUsed(tt.umap, p);
        LV = new PW(lpages, tagL, true);
        List<Integer> bp = new ArrayList<>(bpages); bp.addAll(newb);
        PW BW = new PW(bp, tagB, false);
        for (int i = 0; i < nb; i++) {
            Page pg = data.pages.get(i);
            v.clear(); v.put("id", L1(i + 1)); v.put("nass", memo(shamelaLines(pg.nass), false));
            v.put("part", memo(pg.part == null || pg.part.isEmpty() ? "1" : pg.part, true)); v.put("page", L1(pg.page)); v.put("hno", null);
            BW.add(encodeRow(v, tb));
        }
        BW.flush();
        List<Integer> tp = new ArrayList<>(tpages); tp.addAll(newt);
        PW TW = new PW(tp, tagT, false);
        // بصمة الشاملة: العناوين التي تقع في الصفحة نفسها تُرتَّب بالحقل sub (0، 1، 2…)، وتقرؤها الشاملة بـ ORDER BY id, sub
        List<Toc> toc = new ArrayList<>(data.toc);
        java.util.Collections.sort(toc, (x, y) -> Integer.compare(x.id, y.id)); // ترتيب ثابت يحفظ ترتيب العناوين داخل الصفحة
        int lastId = Integer.MIN_VALUE, sub = 0;
        for (Toc t : toc) {
            sub = t.id == lastId ? sub + 1 : 0; lastId = t.id;
            v.clear(); v.put("id", L1(t.id)); v.put("tit", memo(t.title, false)); v.put("lvl", new byte[]{(byte) Math.max(1, Math.min(9, t.level))}); v.put("sub", new byte[]{(byte) Math.min(255, sub)}); TW.add(encodeRow(v, tt));
        }
        TW.flush();
        v.clear();
        for (Col c : tm.cols) v.put(c.name, null);
        v.put("BkId", L1(newId)); v.put("Bk", memo(data.title, false)); v.put("Betaka", memo(data.betaka, false));
        v.put("Auth", data.author == null || data.author.isEmpty() ? null : memo(data.author, false));
        v.put("AuthInf", data.authorInfo == null || data.authorInfo.isEmpty() ? null : memo(data.authorInfo, false));
        v.put("IslamShort", new byte[]{0}); v.put("ShrtCs", new byte[]{0});
        byte[] mrow = encodeRow(v, tm);
        LV.flush();
        for (int[] dps : pending) for (int k = 0; k < dps.length; k++) {
            int a = dps[k], next = k + 1 < dps.length ? dps[k + 1] : 0, pg = a >>> 8, rn = a & 255;
            int off = u16(pg * P + 10 + 2 * rn) & 0x0fff;
            w32(pg * P + off, next);
        }
        // خريطة الصفحات الحرة العامة (الصفحة 1): ما أضفناه من صفحات لم يعد حرًّا
        int[] g = rows(1).get(0);
        int go = P + g[1], gl = g[2] - g[1];
        if (u8(go) == 0) {
            int gstart = u32(go + 1);
            for (int p = E; p < pages(); p++) { int k = p - gstart; if (k >= 0 && k < (gl - 5) * 8) d[go + 5 + k / 8] &= ~(1 << (k % 8)); }
        }
        List<Integer> mp = new ArrayList<>(); mp.add(mainPage);
        PW MP = new PW(mp, L1(TM), false); MP.add(mrow); MP.flush();
        w32(TB * P + 0x0c, nb); w32(TT * P + 0x0c, nt); w32(TM * P + 0x0c, 1);
        // أسماء الجداول في MSysObjects
        for (int pg : pagesOf(2)) for (int[] r : rows(pg)) {
            for (char pre : new char[]{'b', 't'}) {
                int k = find(pg * P + r[1], pg * P + r[2], new byte[]{(byte) pre, (byte) OLD.charAt(0), (byte) OLD.charAt(1), (byte) OLD.charAt(2), (byte) OLD.charAt(3), (byte) OLD.charAt(4)});
                if (k >= 0) for (int j = 0; j < 5; j++) d[k + 1 + j] = (byte) NEW.charAt(j);
            }
        }
        // وفي صفحات الفهارس (مرمّزة)
        for (int n = 0; n < E; n++) if (u8(n * P) == 4) for (int pre : new int[]{0x61, 0x77}) {
            byte[] pat = new byte[8]; pat[0] = 0x7f; pat[1] = (byte) pre;
            for (int j = 0; j < 5; j++) pat[2 + j] = (byte) (0x56 + (OLD.charAt(j) - '0'));
            int k = find(n * P, (n + 1) * P, pat);
            if (k >= 0) for (int j = 0; j < 5; j++) d[k + 2 + j] = (byte) (0x56 + (NEW.charAt(j) - '0'));
        }
        return Arrays.copyOf(d, len);
    }

    private int mapRow(int um) { int pg = um >>> 8, rn = um & 255; return pg * P + rows(pg).get(rn)[1]; }
    private int find(int from, int to, byte[] pat) {
        outer:
        for (int i = from; i + pat.length <= to; i++) { for (int j = 0; j < pat.length; j++) if (d[i + j] != pat[j]) continue outer; return i; }
        return -1;
    }

    public static void write(byte[] template, Data data, int newId, OutputStream out) throws Exception { out.write(build(template, data, newId)); }
}
