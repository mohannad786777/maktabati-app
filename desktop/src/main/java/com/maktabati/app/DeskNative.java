package com.maktabati.app;

import java.awt.FileDialog;
import java.awt.Frame;
import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import javax.swing.JFileChooser;
import javax.swing.JFrame;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;

/** نوافذ ويندوز الأصلية لاختيار الملفات والمجلدات (فوق نافذة البرنامج) */
final class DeskNative {
    private DeskNative() { }

    private static boolean lafSet;

    private static void laf() {
        if (lafSet) return;
        lafSet = true;
        try { UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName()); } catch (Exception ignored) { }
    }

    private static Frame owner() {
        JFrame f = new JFrame("مكتبتي الشاملة");
        f.setUndecorated(true);
        f.setAlwaysOnTop(true);
        f.setLocationRelativeTo(null);
        f.setSize(1, 1);
        f.setVisible(true);
        f.toFront();
        return f;
    }

    interface Pick { List<File> run(Frame owner); }

    static synchronized List<File> onEdt(Pick p) throws Exception {
        final List<File> out = new ArrayList<>();
        SwingUtilities.invokeAndWait(() -> {
            laf();
            Frame o = owner();
            try { out.addAll(p.run(o)); } finally { o.dispose(); }
        });
        return out;
    }

    static List<File> pickFiles(boolean folder) throws Exception {
        if (folder) return onEdt(o -> {
            JFileChooser ch = new JFileChooser();
            ch.setDialogTitle("اختر مجلدًا فيه كتب (يُستورد كل ما فيه وما في مجلداته الفرعية)");
            ch.setFileSelectionMode(JFileChooser.DIRECTORIES_ONLY);
            ch.setComponentOrientation(java.awt.ComponentOrientation.RIGHT_TO_LEFT);
            return ch.showOpenDialog(o) == JFileChooser.APPROVE_OPTION ? Arrays.asList(ch.getSelectedFile()) : new ArrayList<>();
        });
        return onEdt(o -> {
            FileDialog d = new FileDialog(o, "اختر كتبًا: bok، EPUB، Word، HTML، TXT، zip، rar، PDF", FileDialog.LOAD);
            d.setMultipleMode(true);
            d.setFile("*.bok;*.epub;*.docx;*.json;*.html;*.htm;*.txt;*.md;*.zip;*.rar;*.pdf;*.mdb");
            d.setVisible(true);
            return Arrays.asList(d.getFiles());
        });
    }

    static List<File> pickDb() throws Exception {
        return onEdt(o -> {
            FileDialog d = new FileDialog(o, "اختر مكتبة أخرى (library.db من الهاتف أو نسخة احتياطية .db)", FileDialog.LOAD);
            d.setFile("*.db");
            d.setVisible(true);
            return Arrays.asList(d.getFiles());
        });
    }

    static List<File> pickFonts() throws Exception {
        return onEdt(o -> {
            FileDialog d = new FileDialog(o, "اختر خطوطًا (TTF أو OTF)", FileDialog.LOAD);
            d.setMultipleMode(true);
            d.setFile("*.ttf;*.otf");
            d.setVisible(true);
            return Arrays.asList(d.getFiles());
        });
    }
}
