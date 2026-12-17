package com.maktabati.app;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.Matrix;
import android.graphics.RectF;
import android.graphics.drawable.GradientDrawable;
import android.graphics.pdf.PdfRenderer;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.ParcelFileDescriptor;
import android.text.InputType;
import android.util.LruCache;
import android.view.GestureDetector;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

import java.io.File;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * عارض خفيف للكتب المصوّرة داخل التطبيق: صفحات أرشيف الإنترنت (صورة لكل صفحة تُجلب عند الحاجة)
 * أو ملف PDF محفوظ في الهاتف (يُرسم صفحةً صفحة). تكبير بإصبعين أو بنقرتين، وسحب، وتقليب.
 */
public class ScanActivity extends Activity {
    public static final String EXTRA_IA = "ia_id", EXTRA_PDF = "pdf_path", EXTRA_PAGE = "page", EXTRA_TITLE = "title", EXTRA_PAGES = "pages";

    private ImageView img;
    private TextView pageLabel, titleView;
    private ProgressBar spin;
    private String iaId;
    private PdfRenderer pdf;
    private ParcelFileDescriptor pfd;
    private int page, count;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private final ExecutorService pool = Executors.newFixedThreadPool(2);
    private final LruCache<Integer, Bitmap> cache = new LruCache<Integer, Bitmap>(48 * 1024 * 1024) {
        @Override protected int sizeOf(Integer k, Bitmap b) { return b.getByteCount(); }
    };
    private final Matrix matrix = new Matrix();
    private float scale = 1f, minScale = 1f;
    private int seq;

    private int dp(float v) { return Math.round(v * getResources().getDisplayMetrics().density); }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        Intent in = getIntent();
        iaId = in.getStringExtra(EXTRA_IA);
        String pdfPath = in.getStringExtra(EXTRA_PDF);
        page = Math.max(0, in.getIntExtra(EXTRA_PAGE, 0));
        count = in.getIntExtra(EXTRA_PAGES, 0);
        int bg = Color.parseColor("#1B1A18"), bar = Color.parseColor("#2A2723"), ink = Color.parseColor("#EFE6D2"), gold = Color.parseColor("#D4AF5A");
        getWindow().setStatusBarColor(bar);
        getWindow().setNavigationBarColor(bar);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(bg);
        root.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);

        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL); top.setBaselineAligned(false);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.setBackgroundColor(bar);
        top.setPadding(dp(8), dp(6), dp(8), dp(6));
        TextView back = btn("→", ink);
        back.setOnClickListener(v -> finish());
        top.addView(back, new LinearLayout.LayoutParams(dp(44), dp(40)));
        titleView = new TextView(this);
        titleView.setText(in.getStringExtra(EXTRA_TITLE) == null ? "" : in.getStringExtra(EXTRA_TITLE));
        titleView.setTextColor(ink);
        titleView.setTextSize(15);
        titleView.setSingleLine(true);
        titleView.setEllipsize(android.text.TextUtils.TruncateAt.END);
        top.addView(titleView, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView web = btn("🌐", ink);
        web.setOnClickListener(v -> {
            if (iaId == null) return;
            Intent i = new Intent(this, WebPageActivity.class);
            i.putExtra("url", "https://archive.org/details/" + iaId + "/page/n" + page + "/mode/1up");
            i.putExtra("title", titleView.getText().toString());
            startActivity(i);
        });
        if (iaId != null) top.addView(web, new LinearLayout.LayoutParams(dp(44), dp(40)));
        root.addView(top);

        FrameLayout stage = new FrameLayout(this);
        img = new ImageView(this);
        img.setScaleType(ImageView.ScaleType.MATRIX);
        stage.addView(img, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        spin = new ProgressBar(this);
        FrameLayout.LayoutParams sp = new FrameLayout.LayoutParams(dp(42), dp(42), Gravity.CENTER);
        stage.addView(spin, sp);
        root.addView(stage, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        LinearLayout bot = new LinearLayout(this);
        bot.setOrientation(LinearLayout.HORIZONTAL); bot.setBaselineAligned(false);
        bot.setGravity(Gravity.CENTER_VERTICAL);
        bot.setBackgroundColor(bar);
        bot.setPadding(dp(8), dp(6), dp(8), dp(6));
        TextView prev = btn("السابقة ‹", ink);
        TextView next = btn("› التالية", ink);
        pageLabel = new TextView(this);
        pageLabel.setTextColor(gold);
        pageLabel.setTextSize(14);
        pageLabel.setGravity(Gravity.CENTER);
        pageLabel.setOnClickListener(v -> askPage());
        prev.setOnClickListener(v -> go(page - 1));
        next.setOnClickListener(v -> go(page + 1));
        // «التالية» على اليمين كما في القارئ
        bot.addView(next, new LinearLayout.LayoutParams(0, dp(42), 1f));
        bot.addView(pageLabel, new LinearLayout.LayoutParams(0, dp(42), 1f));
        bot.addView(prev, new LinearLayout.LayoutParams(0, dp(42), 1f));
        root.addView(bot);
        setContentView(root);

        if (pdfPath != null) {
            try {
                pfd = ParcelFileDescriptor.open(new File(pdfPath), ParcelFileDescriptor.MODE_READ_ONLY);
                pdf = new PdfRenderer(pfd);
                count = pdf.getPageCount();
                if (titleView.getText().length() == 0) titleView.setText(new File(pdfPath).getName());
            } catch (Exception e) {
                Note.show(this, "تعذّر فتح الملف: " + e.getMessage());
                finish();
                return;
            }
        }
        setupGestures(stage);
        show();
    }

    private TextView btn(String s, int color) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextColor(color);
        t.setTextSize(15);
        t.setGravity(Gravity.CENTER);
        GradientDrawable g = new GradientDrawable();
        g.setColor(Color.TRANSPARENT);
        g.setCornerRadius(dp(10));
        t.setBackground(g);
        return t;
    }

    private void askPage() {
        EditText e = new EditText(this);
        e.setInputType(InputType.TYPE_CLASS_NUMBER);
        e.setImeOptions(EditorInfo.IME_ACTION_GO);
        e.setHint("رقم الصفحة");
        android.app.AlertDialog d = new android.app.AlertDialog.Builder(this).setTitle("الذهاب إلى صفحة").setView(e)
                .setPositiveButton("اذهب", (x, y) -> { try { go(Integer.parseInt(e.getText().toString().trim()) - 1); } catch (Exception ignored) { } })
                .setNegativeButton("إلغاء", null).create();
        d.show();
    }

    private void go(int p) {
        if (p < 0) return;
        if (count > 0 && p >= count) return;
        page = p;
        show();
    }

    private void show() {
        pageLabel.setText("صفحة " + (page + 1) + (count > 0 ? " من " + count : ""));
        Bitmap bm = cache.get(page);
        final int my = ++seq;
        if (bm != null) { setBitmap(bm); prefetch(); return; }
        spin.setVisibility(View.VISIBLE);
        final int p = page;
        pool.submit(() -> {
            Bitmap r = load(p);
            ui.post(() -> {
                if (r != null) cache.put(p, r);
                if (my != seq) return;
                spin.setVisibility(View.GONE);
                if (r == null) { Note.show(this, "تعذّر تحميل الصفحة " + (p + 1)); return; }
                setBitmap(r);
                prefetch();
            });
        });
    }

    private void prefetch() {
        for (int q : new int[]{page + 1, page + 2, page - 1}) {
            if (q < 0 || (count > 0 && q >= count) || cache.get(q) != null) continue;
            final int qq = q;
            pool.submit(() -> { Bitmap r = load(qq); if (r != null) ui.post(() -> cache.put(qq, r)); });
        }
    }

    private synchronized Bitmap renderPdf(int p) {
        PdfRenderer.Page pg = pdf.openPage(p);
        int w = Math.min(1800, getResources().getDisplayMetrics().widthPixels * 2);
        int h = Math.round(w * (float) pg.getHeight() / pg.getWidth());
        Bitmap bm = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        bm.eraseColor(Color.WHITE);
        pg.render(bm, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);
        pg.close();
        return bm;
    }

    private Bitmap load(int p) {
        try {
            if (pdf != null) return renderPdf(p);
            int w = getResources().getDisplayMetrics().widthPixels > 1100 ? 1600 : 1100;
            HttpURLConnection c = (HttpURLConnection) new URL("https://archive.org/download/" + iaId + "/page/n" + p + "_w" + w + ".jpg").openConnection();
            c.setInstanceFollowRedirects(true);
            c.setConnectTimeout(20000);
            c.setReadTimeout(45000);
            c.setRequestProperty("User-Agent", "Maktabati/1.0 (Android)");
            if (c.getResponseCode() >= 400) { if (c.getResponseCode() == 404 && count == 0) count = p; return null; }
            try (InputStream in = c.getInputStream()) { return BitmapFactory.decodeStream(in); }
        } catch (Throwable e) { return null; }
    }

    // ------------------------------------------------------------------ التكبير والسحب
    private void setBitmap(Bitmap bm) {
        img.setImageBitmap(bm);
        img.post(() -> fit(bm));
    }

    private void fit(Bitmap bm) {
        float vw = img.getWidth(), vh = img.getHeight();
        if (vw == 0 || bm == null) return;
        minScale = Math.min(vw / bm.getWidth(), vh / bm.getHeight());
        // عرض الصفحة كاملًا، فإن كانت طويلة فبعرض الشاشة من أعلاها
        float s = vw / bm.getWidth();
        if (bm.getHeight() * s <= vh) s = minScale;
        scale = s;
        matrix.reset();
        matrix.postScale(s, s);
        float dx = (vw - bm.getWidth() * s) / 2f, dy = Math.max(0, (vh - bm.getHeight() * s) / 2f);
        matrix.postTranslate(dx, dy);
        img.setImageMatrix(matrix);
    }

    private void clamp() {
        if (img.getDrawable() == null) return;
        RectF r = new RectF(0, 0, img.getDrawable().getIntrinsicWidth(), img.getDrawable().getIntrinsicHeight());
        matrix.mapRect(r);
        float vw = img.getWidth(), vh = img.getHeight(), dx = 0, dy = 0;
        if (r.width() <= vw) dx = (vw - r.width()) / 2f - r.left; else if (r.left > 0) dx = -r.left; else if (r.right < vw) dx = vw - r.right;
        if (r.height() <= vh) dy = (vh - r.height()) / 2f - r.top; else if (r.top > 0) dy = -r.top; else if (r.bottom < vh) dy = vh - r.bottom;
        matrix.postTranslate(dx, dy);
        img.setImageMatrix(matrix);
    }

    private void setupGestures(View stage) {
        ScaleGestureDetector sg = new ScaleGestureDetector(this, new ScaleGestureDetector.SimpleOnScaleGestureListener() {
            @Override public boolean onScale(ScaleGestureDetector d) {
                float f = d.getScaleFactor();
                float ns = Math.max(minScale * 0.9f, Math.min(minScale * 6f, scale * f));
                f = ns / scale;
                scale = ns;
                matrix.postScale(f, f, d.getFocusX(), d.getFocusY());
                clamp();
                return true;
            }
        });
        GestureDetector gd = new GestureDetector(this, new GestureDetector.SimpleOnGestureListener() {
            @Override public boolean onScroll(MotionEvent e1, MotionEvent e2, float dx, float dy) {
                matrix.postTranslate(-dx, -dy);
                clamp();
                return true;
            }
            @Override public boolean onDoubleTap(MotionEvent e) {
                float target = scale > minScale * 1.6f ? minScale : minScale * 2.5f;
                float f = target / scale;
                scale = target;
                matrix.postScale(f, f, e.getX(), e.getY());
                clamp();
                return true;
            }
            @Override public boolean onFling(MotionEvent e1, MotionEvent e2, float vx, float vy) {
                if (scale > minScale * 1.15f || e1 == null) return false;
                if (Math.abs(vx) > Math.abs(vy) * 1.5f && Math.abs(vx) > 900) { go(vx > 0 ? page + 1 : page - 1); return true; } // في العربية: السحب يمينًا للتالية
                return false;
            }
        });
        stage.setOnTouchListener((v, e) -> { sg.onTouchEvent(e); if (!sg.isInProgress()) gd.onTouchEvent(e); return true; });
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        pool.shutdownNow();
        try { if (pdf != null) pdf.close(); } catch (Exception ignored) { }
        try { if (pfd != null) pfd.close(); } catch (Exception ignored) { }
    }
}
