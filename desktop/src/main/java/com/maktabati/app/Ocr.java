package com.maktabati.app;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.rendering.ImageType;
import org.apache.pdfbox.rendering.PDFRenderer;
import org.apache.pdfbox.text.PDFTextStripper;

import java.awt.image.BufferedImage;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

/** التعرف الضوئي على الكتب المصوّرة: صفحات PDF تُرسم بـ PDFBox، وتُحوَّل إلى أبيض وأسود (أوتسو)، ثم Tesseract بالعربية */
final class Ocr {
    private Ocr() { }

    static List<String> pages(File f, File tess, File tessdata, int dpi, boolean textLayer, DeskApi.Job j, String head) throws Exception {
        List<String> out = new ArrayList<>();
        String n = f.getName().toLowerCase();
        File tmpDir = new File(Desk.dataDir, "ocr-tmp");
        //noinspection ResultOfMethodCallIgnored
        tmpDir.mkdirs();
        if (!n.endsWith(".pdf")) { out.add(run(tess, tessdata, binarize(javax.imageio.ImageIO.read(f)), tmpDir, 0)); return out; }
        try (PDDocument doc = Loader.loadPDF(f)) {
            int total = doc.getNumberOfPages();
            String[] res = new String[total];
            if (textLayer) {
                PDFTextStripper st = new PDFTextStripper();
                for (int i = 0; i < total; i++) {
                    st.setStartPage(i + 1); st.setEndPage(i + 1);
                    String t = st.getText(doc);
                    if (goodText(t)) res[i] = t.replace("\r", "").trim();
                }
            }
            PDFRenderer r = new PDFRenderer(doc);
            ExecutorService pool = Executors.newFixedThreadPool(Math.max(1, Math.min(3, Runtime.getRuntime().availableProcessors() - 1)));
            List<Future<?>> fs = new ArrayList<>();
            final int[] done = {0};
            for (int i = 0; i < total; i++) {
                if (res[i] != null) { done[0]++; continue; }
                if (j.cancel) break;
                BufferedImage img;
                synchronized (r) { img = r.renderImageWithDPI(i, dpi, ImageType.GRAY); }
                BufferedImage bw = binarize(img);
                final int k = i;
                fs.add(pool.submit(() -> {
                    try { res[k] = run(tess, tessdata, bw, tmpDir, k); } catch (Exception e) { res[k] = ""; }
                    synchronized (done) { done[0]++; j.status = head + "التعرف على الصفحات " + done[0] + " من " + total; }
                    return null;
                }));
                // لا نرسم صفحات كثيرة قبل التعرف عليها (الذاكرة)
                while (fs.stream().filter(x -> !x.isDone()).count() > 6) Thread.sleep(50);
            }
            for (Future<?> x : fs) x.get();
            pool.shutdown();
            for (String s : res) out.add(s == null ? "" : s);
        }
        return out;
    }

    /** نص طبقة PDF صالح؟ (كثير من ملفات العربية طبقتها مقلوبة أو مشوهة) */
    static boolean goodText(String t) {
        if (t == null) return false;
        int ar = 0;
        for (char c : t.toCharArray()) if (c >= '\u0621' && c <= '\u064A') ar++;
        if (ar < 120) return false;
        String s = " " + t.replaceAll("\\s+", " ") + " ";
        int common = 0;
        for (String w : new String[]{" في ", " من ", " على ", " إلى ", " الله ", " عن ", " أن ", " التي ", " الذي "}) { int i = 0; while ((i = s.indexOf(w, i)) >= 0) { common++; i++; } }
        return common * 60 >= ar / 10;
    }

    static BufferedImage binarize(BufferedImage src) {
        int w = src.getWidth(), h = src.getHeight();
        double s = w > 2600 ? 2400.0 / w : 1.0;
        int W = (int) (w * s), H = (int) (h * s);
        BufferedImage g = new BufferedImage(W, H, BufferedImage.TYPE_BYTE_GRAY);
        java.awt.Graphics2D gr = g.createGraphics();
        gr.setRenderingHint(java.awt.RenderingHints.KEY_INTERPOLATION, java.awt.RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        gr.drawImage(src, 0, 0, W, H, null); gr.dispose();
        byte[] px = ((java.awt.image.DataBufferByte) g.getRaster().getDataBuffer()).getData();
        int[] hist = new int[256];
        for (byte b : px) hist[b & 0xff]++;
        long sum = 0; for (int i = 0; i < 256; i++) sum += (long) i * hist[i];
        long sumB = 0; int wB = 0, total = px.length, th = 128; double best = -1;
        for (int t = 0; t < 256; t++) {
            wB += hist[t]; if (wB == 0) continue;
            int wF = total - wB; if (wF == 0) break;
            sumB += (long) t * hist[t];
            double mB = (double) sumB / wB, mF = (double) (sum - sumB) / wF, v = (double) wB * wF * (mB - mF) * (mB - mF);
            if (v > best) { best = v; th = t; }
        }
        for (int i = 0; i < px.length; i++) px[i] = (byte) ((px[i] & 0xff) > th ? 255 : 0);
        return g;
    }

    static String run(File tess, File tessdata, BufferedImage img, File tmpDir, int k) throws Exception {
        File png = new File(tmpDir, "p" + System.nanoTime() + "_" + k + ".png");
        javax.imageio.ImageIO.write(img, "png", png);
        try {
            List<String> cmd = new ArrayList<>();
            cmd.add(tess.getAbsolutePath()); cmd.add(png.getAbsolutePath()); cmd.add("stdout"); cmd.add("-l"); cmd.add("ara"); cmd.add("--psm"); cmd.add("4");
            if (tessdata != null) { cmd.add("--tessdata-dir"); cmd.add(tessdata.getAbsolutePath()); }
            ProcessBuilder pb = new ProcessBuilder(cmd);
            pb.environment().put("OMP_THREAD_LIMIT", "1");
            pb.redirectError(ProcessBuilder.Redirect.DISCARD);
            Process p = pb.start();
            byte[] b = Mcp.readAll(p.getInputStream());
            p.waitFor();
            return new String(b, StandardCharsets.UTF_8).replace("\r", "").replace("\f", "").trim();
        } finally { //noinspection ResultOfMethodCallIgnored
            png.delete(); }
    }
}
