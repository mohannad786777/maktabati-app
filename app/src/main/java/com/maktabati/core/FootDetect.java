package com.maktabati.core;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * التعرّف الآلي على الحواشي المختلطة بالمتن (كما يحدث بعد تحويل Word أو PDF إلى نص):
 * يبحث في آخر الصفحة عن كتلة أسطر تبدأ بأرقام متتالية (1، 2، 3… أو (١) أو 1- أو [1] أو ¹)
 * لها إحالات في المتن فوقها، أو يفصلها خط (____ أو ***)، فيعزلها في خانة الحاشية.
 * ويعرف كذلك الحواشي الملتصقة بآخر فقرة على سطر واحد: «… آخر المتن. (1) حاشية (2) حاشية».
 */
public final class FootDetect {
    private FootDetect() { }

    /** نتيجة الفصل */
    public static final class Split {
        public final String body, foot;
        public final boolean found;
        Split(String b, String f, boolean found) { this.body = b; this.foot = f; this.found = found; }
    }

    private static final String D = "0-9٠-٩۰-۹";
    // رقم في أول السطر: (1) [1] 1- 1. 1) 1: ¹
    private static final Pattern LEAD = Pattern.compile("^\\s*(?:[(\\[{﴿]\\s*([" + D + "]{1,3})\\s*[)\\]}﴾]|([" + D + "]{1,3})\\s*[-–—.)):]|([¹²³⁴⁵⁶⁷⁸⁹⁰]{1,3}))\\s*(.*)$");
    // إحالة داخل النص: (1) [1] ¹
    private static final Pattern REF = Pattern.compile("[(\\[]\\s*([" + D + "]{1,3})\\s*[)\\]]|([¹²³⁴⁵⁶⁷⁸⁹⁰]{1,3})");
    private static final Pattern SEP = Pattern.compile("^\\s*[_\\-–—*ـ=·•.~]{3,}\\s*$");

    public static int num(String s) {
        if (s == null || s.isEmpty()) return -1;
        StringBuilder b = new StringBuilder();
        for (char c : s.toCharArray()) {
            if (c >= '0' && c <= '9') b.append(c);
            else if (c >= '٠' && c <= '٩') b.append((char) ('0' + c - '٠'));
            else if (c >= '۰' && c <= '۹') b.append((char) ('0' + c - '۰'));
            else {
                int i = "⁰¹²³⁴⁵⁶⁷⁸⁹".indexOf(c);
                if (i >= 0) b.append((char) ('0' + i));
            }
        }
        if (b.length() == 0) return -1;
        try { return Integer.parseInt(b.toString()); } catch (NumberFormatException e) { return -1; }
    }

    /** رقم الحاشية في أول السطر، أو -1 */
    public static int leadNum(String line) {
        Matcher m = LEAD.matcher(line);
        if (!m.matches()) return -1;
        String g = m.group(1) != null ? m.group(1) : m.group(2) != null ? m.group(2) : m.group(3);
        if (m.group(4) == null || m.group(4).trim().isEmpty()) return -1; // رقم وحده ليس حاشية
        return num(g);
    }

    static Set<Integer> refs(List<String> lines, int from, int to) {
        Set<Integer> s = new HashSet<>();
        for (int i = from; i < to; i++) {
            Matcher m = REF.matcher(lines.get(i));
            while (m.find()) { int n = num(m.group(1) != null ? m.group(1) : m.group(2)); if (n >= 0) s.add(n); }
        }
        return s;
    }

    /** يفصل الحواشي المختلطة بالمتن. foot الموجود يُضم إليه ما وُجد. */
    public static Split split(String body, String foot) {
        if (body == null) body = "";
        List<String> lines = new ArrayList<>(java.util.Arrays.asList(body.split("\n", -1)));
        while (!lines.isEmpty() && lines.get(lines.size() - 1).trim().isEmpty()) lines.remove(lines.size() - 1);
        int n = lines.size();
        int start = -1;
        // 1) خط فاصل في النصف الأخير وبعده سطر مرقّم
        for (int i = n - 2; i >= Math.max(1, n / 3); i--) {
            if (SEP.matcher(lines.get(i)).matches()) {
                int j = i + 1;
                while (j < n && lines.get(j).trim().isEmpty()) j++;
                if (j < n && leadNum(lines.get(j)) >= 0) { start = i; break; }
            }
        }
        // 2) أطول كتلة في آخر الصفحة أرقامها متتالية ولها إحالات فوقها
        if (start < 0) {
            for (int s = 1; s < n; s++) {
                int k = leadNum(lines.get(s));
                if (k < 0) continue;
                if (lines.subList(0, s).stream().allMatch(x -> x.trim().isEmpty())) continue;
                int expect = k, marks = 0;
                boolean ok = true;
                List<Integer> nums = new ArrayList<>();
                for (int i = s; i < n; i++) {
                    int x = leadNum(lines.get(i));
                    if (x < 0) continue; // سطر متصل بالحاشية السابقة
                    if (x != expect) { ok = false; break; }
                    nums.add(x); expect++; marks++;
                }
                if (!ok || marks == 0) continue;
                Set<Integer> above = refs(lines, 0, s);
                int hit = 0;
                for (int x : nums) if (above.contains(x)) hit++;
                if (hit >= Math.max(1, (marks + 1) / 2)) { start = s; break; }
            }
        }
        if (start >= 0) {
            StringBuilder b = new StringBuilder(), f = new StringBuilder();
            for (int i = 0; i < start; i++) b.append(i > 0 ? "\n" : "").append(lines.get(i));
            for (int i = start; i < n; i++) {
                if (SEP.matcher(lines.get(i)).matches() || lines.get(i).trim().isEmpty()) continue;
                f.append(f.length() > 0 ? "\n" : "").append(lines.get(i).trim());
            }
            return new Split(b.toString().replaceAll("\\s+$", ""), join(foot, format(f.toString())), true);
        }
        // 3) حواشٍ ملتصقة بآخر السطر الأخير
        if (n > 0) {
            String last = lines.get(n - 1);
            List<int[]> toks = new ArrayList<>(); // {موضع، رقم، نهاية}
            Matcher m = REF.matcher(last);
            while (m.find()) toks.add(new int[]{m.start(), num(m.group(1) != null ? m.group(1) : m.group(2)), m.end()});
            Set<Integer> before = refs(lines, 0, n - 1);
            for (int t = 0; t < toks.size(); t++) {
                int k = toks.get(t)[1];
                int p = toks.get(t)[0];
                Set<Integer> pre = new HashSet<>(before);
                for (int u = 0; u < t; u++) pre.add(toks.get(u)[1]);
                if (!pre.contains(k)) continue;
                // ما بعده: k+1، k+2… بالترتيب، ولكل منها إحالة قبل p
                int expect = k + 1, okc = 0;
                boolean ok = true;
                for (int u = t + 1; u < toks.size(); u++) {
                    if (toks.get(u)[1] != expect) { ok = false; break; }
                    if (!pre.contains(expect)) { ok = false; break; }
                    expect++; okc++;
                }
                if (!ok) continue;
                int tail = last.length() - p;
                if (okc == 0 && (tail > 400 || p < last.length() * 0.45)) continue;
                if (p < 15) continue;
                String rest = last.substring(p);
                StringBuilder b = new StringBuilder();
                for (int i = 0; i < n - 1; i++) b.append(lines.get(i)).append("\n");
                b.append(last.substring(0, p).replaceAll("\\s+$", ""));
                return new Split(b.toString(), join(foot, format(rest)), true);
            }
        }
        return new Split(body, foot == null ? "" : foot, false);
    }

    // ------------------------------------------------------------------ الحواشي المختلطة في أي موضع من الصفحة
    /**
     * يجد كتل الحواشي حيث كانت في النص (لا في آخره وحده)، كما يحدث في كتاب حوّلته «الأدوات العربية» إلى Word:
     * تنتهي صفحة الأصل بحواشيها ثم يكمل المتن. الدليل: سطر يبدأ برقم (n) سبقت إحالته في المتن منذ آخر كتلة،
     * وبعده الأرقام المتتالية n+1، n+2… والأسطر المتصلة بها. ويجد كذلك الحواشي الملتصقة بآخر سطر من المتن.
     * يعيد مواضعها في النص {بداية، نهاية}.
     */
    public static List<int[]> noteSpans(String body) {
        List<int[]> out = new ArrayList<>();
        if (body == null || body.isEmpty()) return out;
        String[] ls = body.split("\n", -1);
        int[] off = new int[ls.length + 1];
        for (int i = 0; i < ls.length; i++) off[i + 1] = off[i] + ls[i].length() + 1;
        Set<Integer> pending = new HashSet<>(); // إحالات في المتن لم تأتِ حواشيها بعد
        int i = 0;
        while (i < ls.length) {
            String line = ls[i];
            int k = leadNum(line);
            if (k >= 0 && pending.contains(k) && k <= minOf(pending) + 1) {
                // كتلة حواشٍ تبدأ هنا
                int start = i, expect = k, j = i, notes = 0, hits = 0;
                // خط فاصل قبلها مباشرة؟
                int sepAt = start - 1;
                while (sepAt >= 0 && ls[sepAt].trim().isEmpty()) sepAt--;
                if (sepAt >= 0 && SEP.matcher(ls[sepAt]).matches()) start = sepAt;
                while (j < ls.length) {
                    int x = leadNum(ls[j]);
                    if (x == expect) { notes++; if (pending.contains(x)) hits++; expect++; j++; continue; }
                    if (x >= 0) break;
                    if (ls[j].trim().isEmpty()) { // سطر فارغ: تستمر الكتلة إن جاء بعده الرقم التالي
                        int nx = j + 1; while (nx < ls.length && ls[nx].trim().isEmpty()) nx++;
                        if (nx < ls.length && leadNum(ls[nx]) == expect && pending.contains(expect)) { j = nx; continue; }
                        break;
                    }
                    // سطر متصل بالحاشية السابقة إن جاء الرقم التالي بعده بقليل
                    boolean cont = false;
                    for (int la = j + 1; la <= Math.min(ls.length - 1, j + 2); la++) if (leadNum(ls[la]) == expect && pending.contains(expect)) { cont = true; break; }
                    if (cont) { j++; continue; }
                    // آخر حاشية في الكتلة: سطرها لم ينتهِ بعلامة وقف، والسطر بعده قصير ⇐ تكملة لها
                    String prevL = ls[j - 1].trim();
                    char lc = prevL.isEmpty() ? '.' : prevL.charAt(prevL.length() - 1);
                    if (".!؟?»\")]:".indexOf(lc) < 0 && ls[j].trim().length() < 120) { j++; continue; }
                    break;
                }
                boolean ok = notes >= 2 ? hits * 2 >= notes : notes == 1 && ls[i].length() < 500;
                if (ok) {
                    out.add(new int[]{off[start], Math.min(body.length(), off[j] - (j < ls.length ? 1 : 0))});
                    pending.clear();
                    i = j;
                    continue;
                }
            }
            // إحالات هذا السطر (دون رقمه في أوله)
            Matcher lm = LEAD.matcher(line);
            int from = 0;
            if (lm.matches() && k >= 0) from = lm.start(4);
            Matcher m = REF.matcher(line);
            List<int[]> toks = new ArrayList<>();
            while (m.find()) if (m.start() >= from) { int n = num(m.group(1) != null ? m.group(1) : m.group(2)); if (n >= 0) toks.add(new int[]{m.start(), n}); }
            // حواشٍ ملتصقة بآخر السطر: «… آخر المتن. (1) حاشية (2) حاشية» وأرقامها سبقت في المتن
            boolean glued = false;
            for (int t = 0; t < toks.size() && !glued; t++) {
                int n0 = toks.get(t)[1], p = toks.get(t)[0];
                Set<Integer> pre = new HashSet<>(pending);
                for (int u = 0; u < t; u++) pre.add(toks.get(u)[1]);
                if (!pre.contains(n0) || p < 15) continue;
                int expect = n0 + 1, okc = 0; boolean ok = true;
                for (int u = t + 1; u < toks.size(); u++) { if (toks.get(u)[1] != expect || !pre.contains(expect)) { ok = false; break; } expect++; okc++; }
                if (!ok) continue;
                // ما قبل الرقم ينتهي بعلامة وقف: أي أن الرقم بداية حاشية لا إحالة
                String before = line.substring(0, p).trim();
                if (before.isEmpty() || ".:؛!؟?»\")".indexOf(before.charAt(before.length() - 1)) < 0) continue;
                if (okc == 0 && line.length() - p > 400) continue;
                out.add(new int[]{off[i] + p, off[i] + line.length()});
                glued = true;
                pending.clear();
            }
            if (!glued) for (int[] t : toks) pending.add(t[1]);
            i++;
        }
        return out;
    }

    private static int minOf(Set<Integer> s) { int m = Integer.MAX_VALUE; for (int x : s) m = Math.min(m, x); return m; }

    /** نتيجة الفصل في أي موضع: المتن بلا حواشٍ، والحواشي مرتبة، والمتن نفسه مع عزل كل كتلة بخط في مكانها */
    public static final class SplitAll {
        public final String body, foot, inPlace;
        public final int blocks;
        SplitAll(String b, String f, String p, int n) { body = b; foot = f; inPlace = p; blocks = n; }
    }

    public static SplitAll splitAll(String body, String foot) {
        List<int[]> sp = noteSpans(body);
        if (sp.isEmpty()) {
            Split s = split(body, foot);
            if (!s.found) return new SplitAll(body, foot == null ? "" : foot, body, 0);
            return new SplitAll(s.body, s.foot, s.body + "\n__________\n" + s.foot, 1);
        }
        StringBuilder b = new StringBuilder(), f = new StringBuilder(), p = new StringBuilder();
        int last = 0;
        for (int[] r : sp) {
            String seg = body.substring(last, r[0]);
            b.append(seg); p.append(seg);
            String note = body.substring(r[0], r[1]);
            String fm = format(note);
            f.append(f.length() > 0 ? "\n" : "").append(fm);
            String pb = p.toString();
            if (!pb.isEmpty() && !pb.endsWith("\n")) p.append("\n");
            p.append("__________\n").append(fm).append("\n__________");
            last = r[1];
        }
        String tail = body.substring(last);
        b.append(tail); p.append(tail.startsWith("\n") || tail.isEmpty() ? tail : "\n" + tail);
        String bb = b.toString().replaceAll("[ \\t]+\n", "\n").replaceAll("\n{3,}", "\n\n").trim();
        return new SplitAll(bb, join(foot, f.toString()), p.toString().trim(), sp.size());
    }

    private static String join(String a, String b) {
        if (a == null || a.trim().isEmpty()) return b;
        if (b == null || b.trim().isEmpty()) return a;
        return a.replaceAll("\\s+$", "") + "\n" + b;
    }

    /** ترتيب الحواشي: كل حاشية في سطر يبدأ بـ (n)، والأسطر المتصلة تُضم إلى حاشيتها، والملتصقة تُفصل */
    public static String format(String foot) {
        if (foot == null || foot.trim().isEmpty()) return "";
        // افصل «(2) …» الملتصقة في سطر واحد إن كانت أرقامها متتالية
        String s = foot.replace("\r", "");
        Matcher m = REF.matcher(s);
        List<int[]> toks = new ArrayList<>();
        while (m.find()) toks.add(new int[]{m.start(), num(m.group(1) != null ? m.group(1) : m.group(2))});
        StringBuilder sb = new StringBuilder(s);
        int expectNext = -1;
        for (int i = toks.size() - 1; i >= 0; i--) {
            int[] t = toks.get(i);
            boolean prevSeq = i > 0 && toks.get(i - 1)[1] == t[1] - 1;
            if (prevSeq && t[0] > 0 && sb.charAt(t[0] - 1) != '\n') sb.insert(t[0], "\n");
            expectNext = t[1];
        }
        String[] ls = sb.toString().split("\n");
        List<String> out = new ArrayList<>();
        for (String l : ls) {
            String t = l.trim();
            if (t.isEmpty() || SEP.matcher(t).matches()) continue;
            Matcher lm = LEAD.matcher(t);
            if (lm.matches() && leadNum(t) >= 0) {
                String g = lm.group(1) != null ? lm.group(1) : lm.group(2) != null ? lm.group(2) : String.valueOf(num(lm.group(3)));
                out.add("(" + g + ") " + lm.group(4).trim());
            } else if (!out.isEmpty()) out.set(out.size() - 1, out.get(out.size() - 1) + " " + t);
            else out.add(t);
        }
        return String.join("\n", out);
    }

    /** توحيد الإحالات في المتن: [1] و¹ و( 1 ) ← (1) */
    public static String normalizeRefs(String body) {
        if (body == null) return "";
        Matcher m = REF.matcher(body);
        StringBuffer sb = new StringBuffer();
        while (m.find()) {
            String g = m.group(1) != null ? m.group(1) : String.valueOf(num(m.group(2)));
            m.appendReplacement(sb, Matcher.quoteReplacement("(" + g + ")"));
        }
        m.appendTail(sb);
        return sb.toString();
    }

    /** حذف أرقام الإحالات من المتن (عند حذف الحواشي) */
    public static String removeRefs(String body) {
        if (body == null) return "";
        return body.replaceAll("\\s?[(\\[]\\s*[" + D + "]{1,3}\\s*[)\\]]", "").replaceAll("[¹²³⁴⁵⁶⁷⁸⁹⁰]{1,3}", "");
    }
}
