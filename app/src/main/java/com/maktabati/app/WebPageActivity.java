package com.maktabati.app;

import android.annotation.SuppressLint;
import android.app.Activity;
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

/** صفحة ويب داخل البرنامج (مثل الصفحة المصوّرة في الجامع) في بطاقة مستقلة */
public class WebPageActivity extends Activity {
    private WebView web;

    @SuppressLint("SetJavaScriptEnabled")
    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().getDecorView().setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        float d = getResources().getDisplayMetrics().density;
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.parseColor("#F3E9D2"));
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL); bar.setBaselineAligned(false);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        TextView t = new TextView(this);
        String title = getIntent().getStringExtra("title");
        t.setText(title == null ? "" : title);
        t.setTextColor(Color.parseColor("#4A3418"));
        t.setTextSize(14);
        t.setSingleLine(true);
        t.setPadding((int) (12 * d), 0, (int) (8 * d), 0);
        bar.addView(t, new LinearLayout.LayoutParams(0, (int) (46 * d), 1f));
        t.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
        TextView close = new TextView(this);
        close.setText("✕");
        close.setTextSize(20);
        close.setGravity(Gravity.CENTER);
        close.setTextColor(Color.parseColor("#5A3E1B"));
        close.setOnClickListener(v -> finish());
        bar.addView(close, new LinearLayout.LayoutParams((int) (52 * d), (int) (46 * d)));
        root.addView(bar);
        web = new WebView(this);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setBuiltInZoomControls(true);
        s.setDisplayZoomControls(false);
        s.setLoadWithOverviewMode(true);
        s.setUseWideViewPort(true);
        web.setWebViewClient(new WebViewClient());
        root.addView(web, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        setContentView(root);
        String url = getIntent().getStringExtra("url");
        if (url != null) web.loadUrl(url);
    }

    @Override public void onBackPressed() { if (web != null && web.canGoBack()) web.goBack(); else super.onBackPressed(); }
}
