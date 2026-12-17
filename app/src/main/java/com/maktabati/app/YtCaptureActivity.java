package com.maktabati.app;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.nio.charset.StandardCharsets;

/**
 * صفحة الفيديو في يوتيوب داخل بطاقة مستقلة: تفتح أنت «عرض النص» كما تفعل في المتصفح،
 * ثم «التقاط التفريغ» ينسخ النص الظاهر بتوقيتاته إلى نافذة اللصق في «مكتبتي».
 */
public class YtCaptureActivity extends Activity {
    private WebView web;
    private TextView hint;

    @SuppressLint("SetJavaScriptEnabled")
    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().getDecorView().setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        float d = getResources().getDisplayMetrics().density;
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.parseColor("#F3E9D2"));
        hint = new TextView(this);
        hint.setText("١) اضغط «المزيد» في وصف الفيديو  ٢) «عرض النص» (Show transcript)  ٣) ثم الزر أدناه");
        hint.setTextColor(Color.parseColor("#4A3418"));
        hint.setTextSize(14);
        hint.setPadding((int) (12 * d), (int) (8 * d), (int) (12 * d), (int) (8 * d));
        root.addView(hint);
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL); row.setBaselineAligned(false);
        row.setPadding((int) (8 * d), 0, (int) (8 * d), (int) (6 * d));
        TextView cap = new TextView(this);
        cap.setText("التقاط التفريغ إلى مكتبتي");
        cap.setTextColor(Color.parseColor("#FBF3DF"));
        cap.setBackgroundColor(Color.parseColor("#5A3E1B"));
        cap.setGravity(Gravity.CENTER);
        cap.setTextSize(15);
        cap.setOnClickListener(v -> capture());
        row.addView(cap, new LinearLayout.LayoutParams(0, (int) (44 * d), 1f));
        TextView close = new TextView(this);
        close.setText("✕");
        close.setTextSize(20);
        close.setGravity(Gravity.CENTER);
        close.setTextColor(Color.parseColor("#5A3E1B"));
        close.setOnClickListener(v -> finish());
        row.addView(close, new LinearLayout.LayoutParams((int) (48 * d), (int) (44 * d)));
        root.addView(row);
        web = new WebView(this);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setMediaPlaybackRequiresUserGesture(true);
        web.setWebViewClient(new WebViewClient());
        root.addView(web, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        setContentView(root);
        String url = getIntent().getStringExtra("url");
        web.loadUrl(url == null ? "https://m.youtube.com" : url);
    }

    @Override public void onBackPressed() { if (web.canGoBack()) web.goBack(); else super.onBackPressed(); }

    private String js;

    /** يقرأ مقاطع لوحة «عرض النص»؛ وإن لم تكن مفتوحة يفتحها هو ثم يعيد المحاولة */
    private void capture() { capture(0); }

    private void capture(int attempt) {
        if (js == null) {
            try (java.io.InputStream is = getAssets().open("yt_capture.js")) {
                java.io.ByteArrayOutputStream bo = new java.io.ByteArrayOutputStream();
                byte[] buf = new byte[8192]; int n;
                while ((n = is.read(buf)) > 0) bo.write(buf, 0, n);
                js = new String(bo.toByteArray(), StandardCharsets.UTF_8);
            } catch (Exception e) { toast("تعذّر الالتقاط: " + e.getMessage()); return; }
        }
        hint.setText(attempt == 0 ? "⏳ أبحث عن نص الفيديو…" : "⏳ أفتح «عرض النص»… (" + attempt + ")");
        web.evaluateJavascript(js, val -> {
            try {
                String raw = new org.json.JSONTokener(val).nextValue().toString();
                JSONObject o = new JSONObject(raw);
                int n = o.optInt("n");
                if (n == 0) {
                    String clicked = o.optString("clicked");
                    if (!clicked.isEmpty() && attempt < 4) { web.postDelayed(() -> capture(attempt + 1), 2500); return; }
                    hint.setText("١) اضغط «المزيد» في وصف الفيديو  ٢) «عرض النص» (Show transcript)  ٣) ثم الزر أدناه");
                    toast("لم أجد النص: افتح «عرض النص» بيدك حتى تظهر الأسطر بتوقيتاتها، ثم اضغط الزر مرة أخرى");
                    return;
                }
                File dir = new File(getExternalFilesDir(null), "tools");
                dir.mkdirs();
                File f = new File(dir, "yt_capture.txt");
                try (Writer w = new OutputStreamWriter(new FileOutputStream(f), StandardCharsets.UTF_8)) { w.write(o.optString("text")); }
                Intent i = new Intent(this, MainActivity.class);
                i.putExtra("yt_capture", f.getAbsolutePath());
                i.putExtra("yt_url", getIntent().getStringExtra("url"));
                i.putExtra("yt_title", o.optString("title").replace(" - YouTube", "").trim());
                i.putExtra("yt_cat", getIntent().getLongExtra("cat", -1));
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
                startActivity(i);
                finish();
            } catch (Exception e) { toast("تعذّر الالتقاط: " + e.getMessage()); }
        });
    }

    private void toast(String s) { Note.show(this, s); }
}
