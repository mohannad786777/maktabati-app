package com.maktabati.core;

import java.util.ArrayList;
import java.util.List;

/**
 * نصوص الجامع (ملفات TXT): الصفحات مفصولة بسطر «PAGE_SEPARATOR»،
 * وترتيب الصفحة فيها يطابق ترقيم ملف PDF المصوَّر.
 */
public final class PagedText {
    private PagedText() { }

    public static final String SEP = "PAGE_SEPARATOR";

    public static List<String> split(String txt) {
        String s = txt.replace("\r\n", "\n").replace('\r', '\n');
        if (s.startsWith("﻿")) s = s.substring(1);
        List<String> out = new ArrayList<>();
        int from = 0;
        while (true) {
            int i = s.indexOf(SEP, from);
            if (i < 0) { out.add(s.substring(from)); break; }
            out.add(s.substring(from, i));
            from = i + SEP.length();
        }
        for (int k = 0; k < out.size(); k++) out.set(k, out.get(k).trim());
        return out;
    }

    /** يضيف صفحات ملف واحد إلى الكتاب: part = رقم المجلد إن تعددت الملفات، والصفحة = ترتيبها في الملف */
    public static int addTo(Book b, String txt, String part, int firstPage) {
        List<String> pages = split(txt);
        int n = 0;
        for (int i = 0; i < pages.size(); i++) {
            b.addPage(part, String.valueOf(firstPage + i), pages.get(i), "");
            n++;
        }
        return n;
    }
}
