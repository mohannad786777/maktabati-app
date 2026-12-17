package com.maktabati.core;

import java.io.Closeable;
import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.charset.Charset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * قارئ لقواعد Microsoft Access القديمة (Jet3 = Access 97، وJet4 = Access 2000/2003)،
 * وهي صيغة ملفات .bok في المكتبة الشاملة 3. يقرأ فقط ولا يكتب، ولا يحتاج إلى أي مكتبة خارجية.
 * يقرأ الصفحات من الملف عند الحاجة، فلا يحمّل الملف كله في الذاكرة.
 */
public class Jet implements Closeable {
    public static class Column {
        public int type, num, varOff, fixOff, len, flags;
        public String name;
        public boolean fixed() { return (flags & 0x01) != 0; }
    }

    public static class Table {
        public String name;
        public int tdefPage, rowCount;
        public final List<Column> cols = new ArrayList<>();
    }

    private final RandomAccessFile raf;
    public final boolean jet4;
    public final int pgSize;
    private final int pageCount;
    private final Charset cs;
    private final Map<Integer, byte[]> cache = new LinkedHashMap<Integer, byte[]>(64, 0.75f, true) {
        @Override protected boolean removeEldestEntry(Map.Entry<Integer, byte[]> e) { return size() > 256; }
    };
    private int[] ownerOfPage; // لكل صفحة بيانات: صفحة تعريف جدولها (أو -1)

    public Jet(File f) throws IOException {
        raf = new RandomAccessFile(f, "r");
        byte[] h = new byte[0x20];
        raf.readFully(h);
        if (h[0] != 0 || h[1] != 1 || h[2] != 0 || h[3] != 0) throw new IOException("ليس ملف قاعدة Access (bok)");
        int ver = h[0x14] & 0xFF;
        jet4 = ver >= 1;
        if (ver > 2) throw new IOException("صيغة Access 2007 وما بعدها غير مدعومة");
        pgSize = jet4 ? 4096 : 2048;
        pageCount = (int) (raf.length() / pgSize);
        cs = Charset.forName(Charset.isSupported("windows-1256") ? "windows-1256" : "ISO-8859-1");
    }

    @Override public void close() throws IOException { raf.close(); }

    public synchronized byte[] page(int n) throws IOException {
        byte[] p = cache.get(n);
        if (p != null) return p;
        if (n < 0 || n >= pageCount) throw new IOException("صفحة خارج الملف: " + n);
        p = new byte[pgSize];
        raf.seek((long) n * pgSize);
        raf.readFully(p);
        cache.put(n, p);
        return p;
    }

    static int u8(byte[] b, int o) { return b[o] & 0xFF; }
    static int u16(byte[] b, int o) { return (b[o] & 0xFF) | (b[o + 1] & 0xFF) << 8; }
    static int u24(byte[] b, int o) { return u16(b, o) | (b[o + 2] & 0xFF) << 16; }
    static int i32(byte[] b, int o) { return u16(b, o) | u16(b, o + 2) << 16; }

    // ------------------------------------------------------------------
    // تعريف الجدول
    // ------------------------------------------------------------------
    public Table readTable(int tdefPage, String name) throws IOException {
        byte[] first = page(tdefPage);
        if (first[0] != 2) throw new IOException("صفحة تعريف غير صحيحة للجدول " + name);
        // نجمع صفحات التعريف المتتابعة (الصفحات التالية بلا رأسها ذي 8 بايتات)
        java.io.ByteArrayOutputStream bo = new java.io.ByteArrayOutputStream();
        bo.write(first, 0, first.length);
        int next = i32(first, 4), guard = 0;
        while (next != 0 && guard++ < 64) {
            byte[] p = page(next);
            bo.write(p, 8, p.length - 8);
            next = i32(p, 4);
        }
        byte[] b = bo.toByteArray();
        Table t = new Table();
        t.name = name;
        t.tdefPage = tdefPage;
        int numColsOff = jet4 ? 45 : 25, numRidxOff = jet4 ? 51 : 31, colsStart = jet4 ? 63 : 43;
        int ridxSize = jet4 ? 12 : 8, colSize = jet4 ? 25 : 18;
        t.rowCount = i32(b, jet4 ? 16 : 12);
        int ncols = u16(b, numColsOff), nridx = i32(b, numRidxOff);
        int off = colsStart + ridxSize * nridx;
        for (int i = 0; i < ncols; i++) {
            Column c = new Column();
            c.type = u8(b, off);
            if (jet4) {
                c.num = u16(b, off + 5); c.varOff = u16(b, off + 7); c.flags = u8(b, off + 15);
                c.fixOff = u16(b, off + 21); c.len = u16(b, off + 23);
            } else {
                c.num = u16(b, off + 1); c.varOff = u16(b, off + 3); c.flags = u8(b, off + 13);
                c.fixOff = u16(b, off + 14); c.len = u16(b, off + 16);
            }
            t.cols.add(c);
            off += colSize;
        }
        for (Column c : t.cols) {
            if (jet4) {
                int l = u16(b, off);
                c.name = new String(b, off + 2, l, "UTF-16LE");
                off += 2 + l;
            } else {
                int l = u8(b, off);
                c.name = new String(b, off + 1, l, cs);
                off += 1 + l;
            }
        }
        return t;
    }

    /** أسماء الجداول وصفحات تعريفها، من جدول النظام MSysObjects (صفحته 2 دائمًا). */
    public Map<String, Integer> tables() throws IOException {
        Table sys = readTable(2, "MSysObjects");
        Map<String, Integer> out = new LinkedHashMap<>();
        for (Map<String, Object> r : rows(sys)) {
            Object type = r.get("Type"), id = r.get("Id"), name = r.get("Name");
            if (!(name instanceof String) || !(id instanceof Number) || !(type instanceof Number)) continue;
            int ty = ((Number) type).intValue() & 0x7FFF;
            if (ty != 1) continue;
            String nm = (String) name;
            if (nm.startsWith("MSys")) continue;
            out.put(nm, ((Number) id).intValue() & 0x00FFFFFF);
        }
        return out;
    }

    // ------------------------------------------------------------------
    // الصفوف
    // ------------------------------------------------------------------
    private void indexPages() throws IOException {
        if (ownerOfPage != null) return;
        ownerOfPage = new int[pageCount];
        byte[] h = new byte[8];
        for (int n = 0; n < pageCount; n++) {
            raf.seek((long) n * pgSize);
            raf.readFully(h);
            ownerOfPage[n] = h[0] == 1 && h[4] != 'L' ? i32(h, 4) : -1;
        }
    }

    public interface RowSink { boolean row(Map<String, Object> r) throws IOException; }

    public List<Map<String, Object>> rows(Table t) throws IOException {
        final List<Map<String, Object>> out = new ArrayList<>();
        forEachRow(t, r -> { out.add(r); return true; });
        return out;
    }

    /** يمرّ على صفوف الجدول بترتيب الصفحات. الصفوف المحذوفة تُتجاوز. */
    public void forEachRow(Table t, RowSink sink) throws IOException {
        indexPages();
        int rcOff = jet4 ? 0x0c : 0x08, offs = jet4 ? 0x0e : 0x0a;
        for (int n = 0; n < pageCount; n++) {
            if (ownerOfPage[n] != t.tdefPage) continue;
            byte[] p = page(n);
            int nr = u16(p, rcOff);
            int prevStart = pgSize;
            for (int i = 0; i < nr; i++) {
                int o = u16(p, offs + 2 * i);
                int start = o & 0x1FFF;
                int end = prevStart;
                prevStart = start;
                boolean del = (o & 0x4000) != 0, lookup = (o & 0x8000) != 0;
                if (start >= end || end > pgSize) continue;
                if (del && !lookup) continue;
                byte[] data;
                int s = start, e = end;
                byte[] src = p;
                if (lookup && e - s == 4) { // الصف نُقل: هنا مؤشر إلى مكانه الجديد
                    int rn = u8(p, s), pg = u24(p, s + 1);
                    byte[] p2 = page(pg);
                    int[] se = rowSpan(p2, rn);
                    if (se == null) continue;
                    src = p2; s = se[0]; e = se[1];
                } else if (del) continue;
                Map<String, Object> r;
                try { r = decodeRow(t, src, s, e); } catch (RuntimeException ex) { continue; }
                if (r != null && !sink.row(r)) return;
            }
        }
    }

    private int[] rowSpan(byte[] p, int rn) {
        int rcOff = jet4 ? 0x0c : 0x08, offs = jet4 ? 0x0e : 0x0a;
        int nr = u16(p, rcOff);
        if (rn >= nr) return null;
        int start = u16(p, offs + 2 * rn) & 0x1FFF;
        int end = rn == 0 ? pgSize : u16(p, offs + 2 * (rn - 1)) & 0x1FFF;
        return start < end ? new int[]{start, end} : null;
    }

    private Map<String, Object> decodeRow(Table t, byte[] p, int start, int end) throws IOException {
        int len = end - start;
        int ncols = jet4 ? u16(p, start) : u8(p, start);
        int bm = (ncols + 7) / 8;
        int rowEnd = end - 1;
        int nullMask = end - bm;
        int[] varOff;
        int nvar;
        if (jet4) {
            nvar = u16(p, rowEnd - bm - 1);
            varOff = new int[nvar + 1];
            for (int i = 0; i <= nvar; i++) varOff[i] = u16(p, rowEnd - bm - 3 - i * 2);
        } else {
            nvar = u8(p, rowEnd - bm);
            int numJumps = (rowEnd - start) / 256;
            int colPtr = rowEnd - bm - numJumps - 1;
            if ((colPtr - start - nvar) / 256 < numJumps) numJumps--;
            varOff = new int[nvar + 1];
            int jumpsUsed = 0;
            for (int i = 0; i <= nvar; i++) {
                while (jumpsUsed < numJumps && i == u8(p, rowEnd - bm - jumpsUsed - 1)) jumpsUsed++;
                varOff[i] = u8(p, colPtr - i) + jumpsUsed * 256;
            }
        }
        int fixedBase = start + (jet4 ? 2 : 1);
        Map<String, Object> out = new HashMap<>();
        for (Column c : t.cols) {
            boolean present = c.num / 8 < bm && ((p[nullMask + c.num / 8] >> (c.num % 8)) & 1) != 0;
            if (c.type == 0x01) { out.put(c.name, present); continue; }
            if (!present) { out.put(c.name, null); continue; }
            if (c.fixed()) {
                int o = fixedBase + c.fixOff;
                if (o + c.len > end) { out.put(c.name, null); continue; }
                out.put(c.name, fixedValue(c, p, o));
            } else {
                if (c.varOff >= nvar) { out.put(c.name, null); continue; }
                int vs = start + varOff[c.varOff], ve = start + varOff[c.varOff + 1];
                if (vs > ve || ve > end) { out.put(c.name, null); continue; }
                out.put(c.name, varValue(c, p, vs, ve));
            }
        }
        if (len <= 0) return null;
        return out;
    }

    private Object fixedValue(Column c, byte[] p, int o) {
        switch (c.type) {
            case 0x02: return u8(p, o);
            case 0x03: return (int) (short) u16(p, o);
            case 0x04: return i32(p, o);
            case 0x07: return Double.longBitsToDouble((i32(p, o) & 0xFFFFFFFFL) | ((long) i32(p, o + 4) << 32));
            case 0x06: return Float.intBitsToFloat(i32(p, o));
            default: return null;
        }
    }

    private Object varValue(Column c, byte[] p, int s, int e) throws IOException {
        switch (c.type) {
            case 0x0A: return text(p, s, e - s);
            case 0x0C: return memo(p, s, e - s);
            case 0x0B: return null; // OLE: لا نحتاجه
            default: return null;
        }
    }

    private String text(byte[] b, int off, int len) {
        if (len <= 0) return "";
        if (!jet4) return new String(b, off, len, cs);
        // Jet4: UTF-16LE، وقد يكون مضغوطًا (يبدأ بـ FF FE ثم حروف بايت واحد، و00 يبدّل الوضع)
        if (len >= 2 && (b[off] & 0xFF) == 0xFF && (b[off + 1] & 0xFF) == 0xFE) {
            StringBuilder sb = new StringBuilder();
            boolean compressed = true;
            int i = off + 2, end = off + len;
            while (i < end) {
                if (b[i] == 0) { compressed = !compressed; i++; continue; }
                if (compressed) { sb.append((char) (b[i] & 0xFF)); i++; }
                else { if (i + 1 >= end) break; sb.append((char) u16(b, i)); i += 2; }
            }
            return sb.toString();
        }
        try { return new String(b, off, len & ~1, "UTF-16LE"); } catch (Exception ex) { return ""; }
    }

    private String memo(byte[] p, int off, int len) throws IOException {
        if (len < 12) return "";
        int mlen = u24(p, off);
        int flag = u8(p, off + 3);
        if ((flag & 0x80) != 0) return text(p, off + 12, Math.min(mlen, len - 12));
        int ptr = i32(p, off + 4);
        if ((flag & 0x40) != 0) {
            byte[] lp = page(ptr >>> 8);
            int[] se = rowSpan(lp, ptr & 0xFF);
            if (se == null) return "";
            return text(lp, se[0], Math.min(mlen, se[1] - se[0]));
        }
        // سلسلة صفحات: كل جزء يبدأ بمؤشر الجزء التالي (4 بايتات)
        java.io.ByteArrayOutputStream bo = new java.io.ByteArrayOutputStream(mlen);
        int guard = 0;
        while (ptr != 0 && bo.size() < mlen && guard++ < 100000) {
            byte[] lp = page(ptr >>> 8);
            int[] se = rowSpan(lp, ptr & 0xFF);
            if (se == null) break;
            int next = i32(lp, se[0]);
            bo.write(lp, se[0] + 4, se[1] - se[0] - 4);
            ptr = next;
        }
        byte[] all = bo.toByteArray();
        return text(all, 0, Math.min(mlen, all.length));
    }
}
