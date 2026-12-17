package com.maktabati.core;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * قارئ متسامح لـ HTML وXML (لا يتوقف عند الأخطاء)، ومحوّل HTML إلى كتل نصية مرتبة:
 * فقرات، عناوين، حواشٍ، فواصل صفحات، أرقام صفحات، ومراسٍ (id).
 */
public final class Markup {
    private Markup() { }

    public static class Tag {
        public String name = "";
        public boolean close, self, prefixed; // prefixed: الاسم فيه بادئة مثل w: أو dc:
        public final Map<String, String> attrs = new HashMap<>();
        public String attr(String k) { String v = attrs.get(k); return v == null ? "" : v; }
    }

    public interface Handler {
        void text(String t);
        void tag(Tag t);
    }

    private static final Pattern ATTR = Pattern.compile("([^\\s=/>\"']+)\\s*(?:=\\s*(\"[^\"]*\"|'[^']*'|[^\\s>]+))?");

    /** يمرّ على النص: نص عادي ووسوم. يتجاوز التعليقات والتعريفات ومحتوى script وstyle. */
    public static void parse(String s, Handler h) {
        int i = 0, n = s.length();
        StringBuilder text = new StringBuilder();
        while (i < n) {
            char ch = s.charAt(i);
            if (ch != '<') { text.append(ch); i++; continue; }
            if (s.startsWith("<!--", i)) {
                int e = s.indexOf("-->", i + 4);
                i = e < 0 ? n : e + 3;
                continue;
            }
            if (s.startsWith("<![CDATA[", i)) {
                int e = s.indexOf("]]>", i + 9);
                text.append(s, i + 9, e < 0 ? n : e);
                i = e < 0 ? n : e + 3;
                continue;
            }
            if (i + 1 < n && (s.charAt(i + 1) == '!' || s.charAt(i + 1) == '?')) {
                int e = s.indexOf('>', i);
                i = e < 0 ? n : e + 1;
                continue;
            }
            int e = tagEnd(s, i + 1);
            if (e < 0 || i + 1 >= n || !(Character.isLetter(s.charAt(i + 1)) || s.charAt(i + 1) == '/')) {
                text.append(ch); i++; continue;
            }
            if (text.length() > 0) { h.text(decodeEntities(text.toString())); text.setLength(0); }
            Tag t = readTag(s.substring(i + 1, e));
            i = e + 1;
            h.tag(t);
            if (!t.close && !t.self && !t.prefixed && (t.name.equals("script") || t.name.equals("style"))) {
                int c = indexOfIgnoreCase(s, "</" + t.name, i);
                if (c < 0) { i = n; } else {
                    int ce = s.indexOf('>', c);
                    i = ce < 0 ? n : ce + 1;
                }
                Tag ct = new Tag(); ct.name = t.name; ct.close = true; h.tag(ct);
            }
        }
        if (text.length() > 0) h.text(decodeEntities(text.toString()));
    }

    private static int tagEnd(String s, int from) {
        char q = 0;
        int limit = Math.min(s.length(), from + 8000); // «<» في وسط النص لا يجعلنا نمسح الملف كله
        for (int k = from; k < limit; k++) {
            char c = s.charAt(k);
            if (q != 0) { if (c == q) q = 0; }
            else if (c == '"' || c == '\'') q = c;
            else if (c == '>') return k;
            else if (c == '<' && k > from) return -1;
        }
        return -1;
    }

    private static int indexOfIgnoreCase(String s, String what, int from) {
        int n = s.length() - what.length();
        for (int k = from; k <= n; k++) if (s.regionMatches(true, k, what, 0, what.length())) return k;
        return -1;
    }

    private static Tag readTag(String body) {
        Tag t = new Tag();
        String b = body.trim();
        if (b.startsWith("/")) { t.close = true; b = b.substring(1).trim(); }
        if (b.endsWith("/")) { t.self = true; b = b.substring(0, b.length() - 1); }
        int sp = 0;
        while (sp < b.length() && !Character.isWhitespace(b.charAt(sp))) sp++;
        String name = b.substring(0, sp).toLowerCase(Locale.ROOT);
        int colon = name.indexOf(':');
        t.name = colon >= 0 ? name.substring(colon + 1) : name; // w:p → p، epub:x → x
        t.prefixed = colon >= 0;
        if (t.name.isEmpty()) t.name = name;
        Matcher m = ATTR.matcher(b.substring(sp));
        while (m.find()) {
            String k = m.group(1).toLowerCase(Locale.ROOT), v = m.group(2);
            if (v == null) v = "";
            else if (v.length() >= 2 && (v.charAt(0) == '"' || v.charAt(0) == '\'')) v = v.substring(1, v.length() - 1);
            t.attrs.put(k, decodeEntities(v));
        }
        if (t.name.equals("br") || t.name.equals("hr") || t.name.equals("img") || t.name.equals("meta")
                || t.name.equals("link") || t.name.equals("input")) t.self = true;
        return t;
    }

    private static final Map<String, String> ENT = new HashMap<>();
    static {
        String[] e = {"amp", "&", "lt", "<", "gt", ">", "quot", "\"", "apos", "'", "nbsp", " ", "shy", "",
                "zwnj", "\u200C", "zwj", "\u200D", "lrm", "", "rlm", "", "laquo", "«", "raquo", "»", "hellip", "…",
                "mdash", "—", "ndash", "–", "copy", "©", "reg", "®", "lsquo", "‘", "rsquo", "’", "ldquo", "“", "rdquo", "”",
                "bull", "•", "middot", "·", "times", "×", "divide", "÷", "deg", "°", "ensp", " ", "emsp", " ", "thinsp", " "};
        for (int i = 0; i < e.length; i += 2) ENT.put(e[i], e[i + 1]);
    }

    public static String decodeEntities(String s) {
        if (s.indexOf('&') < 0) return s;
        StringBuilder sb = new StringBuilder(s.length());
        int i = 0, n = s.length();
        while (i < n) {
            char c = s.charAt(i);
            if (c == '&') {
                int semi = s.indexOf(';', i);
                if (semi > i && semi - i <= 10) {
                    String ent = s.substring(i + 1, semi);
                    String rep = null;
                    if (ent.startsWith("#")) {
                        try {
                            int cp = ent.length() > 1 && (ent.charAt(1) == 'x' || ent.charAt(1) == 'X')
                                    ? Integer.parseInt(ent.substring(2), 16) : Integer.parseInt(ent.substring(1));
                            rep = cp == 0x200E || cp == 0x200F ? "" : new String(Character.toChars(cp));
                        } catch (Exception ignored) { }
                    } else rep = ENT.get(ent.toLowerCase(Locale.ROOT));
                    if (rep != null) { sb.append(rep); i = semi + 1; continue; }
                }
            }
            sb.append(c);
            i++;
        }
        return sb.toString();
    }

    // ======================================================================
    // HTML ← كتل
    // ======================================================================
    public static final int PARA = 0, HEAD = 1, FOOT = 2, BREAK = 3, PAGENUM = 4;

    public static class Block {
        public int type, level;
        public String text;
        public final List<String> ids = new ArrayList<>();
        Block(int type, int level, String text) { this.type = type; this.level = level; this.text = text; }
    }

    public static class Flow {
        public final List<Block> blocks = new ArrayList<>();
        public String title = "";
        public final Map<String, Integer> anchors = new HashMap<>(); // id → رقم الكتلة
    }

    private static final Pattern FOOT_CLS = Pattern.compile("(?i)(foot|hamesh|haamesh|hamish|endnote|rearnote|footnote|حاشي|هامش)");
    private static final Pattern NOTE_TYPE = Pattern.compile("(?i)(footnote|endnote|rearnote|note)");
    private static final Pattern TITLE_CLS = Pattern.compile("(?i)(^|[\\s_-])(title|titr|onwan|heading|chapter|bab|chapter-title|head)([\\s_-]|$|\\d)");
    private static final Pattern PAGENUM_CLS = Pattern.compile("(?i)(page-?num|pagenum|page_number|pageno|page-?no|pagenumber)");
    private static final Pattern SKIP_CLS = Pattern.compile("(?i)(pagehead|page-head|page_head|partname|part-name|bookname|book-name|running-?head|pageheader)");
    private static final Pattern PAGE_CLS = Pattern.compile("(?i)(^|\\s)(pagetext|page-?text|page|pg|pagebreak)(\\s|$)");

    private static boolean isBlockTag(String n) {
        switch (n) {
            case "p": case "div": case "li": case "blockquote": case "section": case "article": case "tr": case "dd": case "dt":
            case "h1": case "h2": case "h3": case "h4": case "h5": case "h6": case "pre": case "table": case "ul": case "ol":
            case "aside": case "header": case "footer": case "nav": case "body": case "center": case "figure": case "figcaption":
                return true;
            default: return false;
        }
    }

    /** يحوّل HTML/XHTML إلى كتل. */
    public static Flow htmlToFlow(String html) {
        final Flow flow = new Flow();
        final StringBuilder cur = new StringBuilder();
        final int[] curType = {PARA}, curLevel = {0};
        final List<String> pendingIds = new ArrayList<>();
        final ArrayList<String> stack = new ArrayList<>();      // أسماء الوسوم المفتوحة
        final ArrayList<int[]> roles = new ArrayList<>();       // لكل وسم مفتوح: {نوع خاص، مستوى}
        final int[] footDepth = {0}, skipDepth = {0}, titleDepth = {0}, inTitleTag = {0}, numDepth = {0}, hideDepth = {0};
        final StringBuilder titleBuf = new StringBuilder(), numBuf = new StringBuilder();

        final Runnable flush = () -> {
            String t = cur.toString().replaceAll("[ \\t\\u00A0]+", " ").replaceAll(" *\\n *", "\n").trim();
            if (!t.isEmpty()) {
                int type = footDepth[0] > 0 ? FOOT : curType[0];
                Block b = new Block(type, curLevel[0], t);
                for (String id : pendingIds) flow.anchors.put(id, flow.blocks.size());
                b.ids.addAll(pendingIds);
                pendingIds.clear();
                flow.blocks.add(b);
            }
            cur.setLength(0);
            curType[0] = PARA; curLevel[0] = 0;
        };

        parse(html, new Handler() {
            @Override public void text(String t) {
                if (inTitleTag[0] > 0) { titleBuf.append(t); return; }
                if (skipDepth[0] > 0) return;
                if (numDepth[0] > 0) { numBuf.append(t); return; }
                if (hideDepth[0] > 0) return;
                cur.append(t.replace('\n', ' ').replace('\r', ' ').replace('\t', ' '));
            }

            @Override public void tag(Tag t) {
                String n = t.name;
                if (n.equals("title")) { inTitleTag[0] += t.close ? -1 : (t.self ? 0 : 1); if (inTitleTag[0] < 0) inTitleTag[0] = 0; return; }
                if (n.equals("head") || n.equals("script") || n.equals("style") || n.equals("svg") || n.equals("noscript")) {
                    if (!t.self) skipDepth[0] += t.close ? -1 : 1;
                    if (skipDepth[0] < 0) skipDepth[0] = 0;
                    return;
                }
                if (skipDepth[0] > 0) return;
                if (n.equals("br")) { cur.append('\n'); return; }
                if (n.equals("hr")) { flush.run(); flow.blocks.add(new Block(BREAK, 0, "")); return; }
                if (t.close) {
                    int k = stack.lastIndexOf(n);
                    if (k < 0) { if (isBlockTag(n)) flush.run(); return; }
                    while (stack.size() > k) {
                        String top = stack.remove(stack.size() - 1);
                        int[] role = roles.remove(roles.size() - 1);
                        closeRole(top, role);
                    }
                    return;
                }
                String cls = t.attr("class") + " " + t.attr("id");
                String etype = t.attr("epub:type") + " " + t.attr("type") + " " + t.attr("role");
                int[] role = {0, 0};
                int hLevel = n.length() == 2 && n.charAt(0) == 'h' && Character.isDigit(n.charAt(1)) ? n.charAt(1) - '0' : 0;
                boolean block = isBlockTag(n);
                if (PAGENUM_CLS.matcher(cls).find()) {
                    flush.run();
                    role[0] = 4; numDepth[0]++; numBuf.setLength(0);
                } else if (block && SKIP_CLS.matcher(cls).find()) {
                    flush.run();
                    role[0] = 5; hideDepth[0]++;
                } else if (n.equals("aside") || NOTE_TYPE.matcher(etype).find() && (block || n.equals("aside"))
                        || FOOT_CLS.matcher(cls).find() && block) {
                    flush.run();
                    role[0] = 1; footDepth[0]++;
                } else if (hLevel > 0) {
                    flush.run();
                    role[0] = 2; role[1] = hLevel;
                    curType[0] = HEAD; curLevel[0] = hLevel; titleDepth[0]++;
                } else if ((block || n.equals("span")) && TITLE_CLS.matcher(t.attr("class")).find() && footDepth[0] == 0) {
                    flush.run();
                    role[0] = 3; curType[0] = HEAD; curLevel[0] = 2; titleDepth[0]++;
                } else if (block && PAGE_CLS.matcher(t.attr("class")).find() && footDepth[0] == 0) {
                    flush.run();
                    flow.blocks.add(new Block(BREAK, 1, ""));
                } else if (block) {
                    flush.run();
                }
                String id = t.attr("id");
                if (id.isEmpty()) id = t.attr("name");
                if (!id.isEmpty()) pendingIds.add(id);
                if (!t.self) {
                    if (stack.size() > 400) { stack.remove(0); closeRole("", roles.remove(0)); } // وسوم لا تُغلق في HTML رديء
                    stack.add(n); roles.add(role);
                }
                else closeRole(n, role);
            }

            private void closeRole(String n, int[] role) {
                if (role[0] == 4) {
                    numDepth[0]--;
                    String num = numBuf.toString().replaceAll("[^0-9٠-٩]+", " ").trim();
                    if (!num.isEmpty()) flow.blocks.add(new Block(PAGENUM, 0, num.split(" ")[0]));
                    numBuf.setLength(0);
                    return;
                }
                if (role[0] == 2 || role[0] == 3) {
                    if (curType[0] == HEAD) flush.run(); else flush.run();
                    titleDepth[0]--;
                    return;
                }
                if (role[0] == 1) { flush.run(); footDepth[0]--; return; }
                if (role[0] == 5) { cur.setLength(0); hideDepth[0]--; return; }
                if (isBlockTag(n)) flush.run();
            }
        });
        flush.run();
        flow.title = titleBuf.toString().replaceAll("\\s+", " ").trim();
        return flow;
    }
}
