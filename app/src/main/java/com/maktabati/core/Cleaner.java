package com.maktabati.core;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** تنظيف نص الكتاب بخيارات يختارها المستخدم (يغيّر النص المحفوظ بعد المعاينة، مع إمكان التراجع). */
public final class Cleaner {
    private Cleaner() { }

    public static final class Options {
        public boolean symbols = true, replacement = true, spaces = true, html = true, headers = false, links = false, keepYoutube = true,
                tatweel = false, emoji = false;
    }

    private static final Pattern HTML_TAG = Pattern.compile("</?[a-zA-Z][a-zA-Z0-9]*(\\s[^<>]{0,300})?/?>");
    private static final Pattern ENTITY = Pattern.compile("&(nbsp|amp|quot|lt|gt|#\\d{2,5}|#x[0-9a-fA-F]{2,4});");
    private static final Pattern URL = Pattern.compile("(?:https?://|www\\.)[^\\s<>«»\"']+");
    private static final Pattern YT = Pattern.compile("(?i)(youtube\\.com|youtu\\.be)");
    private static final Pattern MULTI = Pattern.compile("[ \\t\\u00A0]{2,}");
    private static final Pattern BLANKS = Pattern.compile("\\n[ \\t]*(\\n[ \\t]*){2,}");
    private static final Pattern EMOJI = Pattern.compile("[\\x{1F000}-\\x{1FAFF}\\x{2600}-\\x{27BF}\\x{FE0F}\\x{200D}]");
    /** رموز غريبة: محارف تحكم، ورموز رسم الصناديق، ومحارف خاصة، تظهر من التحويل */
    private static final Pattern ODD = Pattern.compile("[\\x{0000}-\\x{0008}\\x{000B}\\x{000C}\\x{000E}-\\x{001F}\\x{007F}-\\x{009F}\\x{2500}-\\x{259F}\\x{E000}-\\x{F8FF}\\x{25A0}-\\x{25FF}¬¦§¤]");

    /** ينظف نصًّا واحدًا؛ repeated: أسطر تكررت في رؤوس الصفحات أو ذيولها تُحذف */
    public static String clean(String s, Options o, java.util.Set<String> repeated) {
        if (s == null || s.isEmpty()) return s == null ? "" : s;
        String t = s;
        if (o.replacement) t = t.replace("�", "");
        if (o.symbols) t = ODD.matcher(t).replaceAll("");
        if (o.html) {
            t = HTML_TAG.matcher(t).replaceAll("");
            Matcher m = ENTITY.matcher(t);
            StringBuffer sb = new StringBuffer();
            while (m.find()) {
                String e = m.group(1), r;
                if (e.equals("nbsp")) r = " ";
                else if (e.equals("amp")) r = "&";
                else if (e.equals("quot")) r = "\"";
                else if (e.equals("lt")) r = "<";
                else if (e.equals("gt")) r = ">";
                else {
                    try { r = String.valueOf((char) (e.startsWith("#x") ? Integer.parseInt(e.substring(2), 16) : Integer.parseInt(e.substring(1)))); }
                    catch (Exception ex) { r = ""; }
                }
                m.appendReplacement(sb, Matcher.quoteReplacement(r));
            }
            m.appendTail(sb);
            t = sb.toString();
        }
        if (o.links) {
            Matcher m = URL.matcher(t);
            StringBuffer sb = new StringBuffer();
            while (m.find()) m.appendReplacement(sb, o.keepYoutube && YT.matcher(m.group()).find() ? Matcher.quoteReplacement(m.group()) : "");
            m.appendTail(sb);
            t = sb.toString();
        }
        if (o.tatweel) t = t.replace("ـ", "");
        if (o.emoji) t = EMOJI.matcher(t).replaceAll("");
        if (o.headers && repeated != null && !repeated.isEmpty()) {
            StringBuilder b = new StringBuilder();
            String[] lines = t.split("\n", -1);
            for (int i = 0; i < lines.length; i++) {
                String k = key(lines[i]);
                boolean edge = i < 2 || i >= lines.length - 2;
                if (edge && (repeated.contains(k) || isPageNumber(lines[i]))) continue;
                if (b.length() > 0) b.append('\n');
                b.append(lines[i]);
            }
            t = b.toString();
        }
        if (o.spaces) {
            StringBuilder b = new StringBuilder();
            for (String l : t.split("\n", -1)) { if (b.length() > 0) b.append('\n'); b.append(MULTI.matcher(l).replaceAll(" ").trim()); }
            t = BLANKS.matcher(b).replaceAll("\n\n").trim();
        }
        return t;
    }

    static boolean isPageNumber(String l) {
        String s = l.trim();
        return s.matches("^[\\-–—\\[(]?\\s*(ص|صفحة)?\\s*[0-9٠-٩]{1,4}\\s*[\\-–—\\])]?$");
    }

    static String key(String l) { return Arabic.stripDiacritics(l).replaceAll("[0-9٠-٩]+", "#").replaceAll("\\s+", " ").trim(); }

    /** الأسطر التي تتكرر في أول الصفحات أو آخرها (رؤوس وذيول من PDF) */
    public static java.util.Set<String> repeatedEdges(List<String> pages) {
        Map<String, Integer> cnt = new HashMap<>();
        for (String p : pages) {
            if (p == null) continue;
            String[] lines = p.trim().split("\n");
            java.util.Set<String> once = new java.util.HashSet<>();
            for (int i = 0; i < lines.length; i++) {
                if (i >= 2 && i < lines.length - 2) continue;
                String k = key(lines[i]);
                if (k.length() < 3 || k.length() > 80) continue;
                if (once.add(k)) cnt.merge(k, 1, Integer::sum);
            }
        }
        java.util.Set<String> rep = new java.util.HashSet<>();
        int min = Math.max(3, pages.size() / 4);
        for (Map.Entry<String, Integer> e : cnt.entrySet()) if (e.getValue() >= min) rep.add(e.getKey());
        return rep;
    }
}
