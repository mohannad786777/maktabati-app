package com.maktabati.app;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.Base64;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.CookieManager;
import android.webkit.JavascriptInterface;
import android.webkit.URLUtil;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.core.content.FileProvider;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;

/**
 * أدوات arabi.tools (تحويل PDF والصور إلى نص، وتفريغ الصوت، والتشكيل) في بطاقة مستقلة
 * تعمل في عملية منفصلة، فلا يتعلق البرنامج مهما ثقلت الصفحة. النتائج تُستورد إلى المكتبة أو تُحفظ.
 */
public class ToolsActivity extends Activity {
    private static final String[] AD_HOSTS = {"googlesyndication.com", "doubleclick.net", "googleadservices.com", "adservice.google.com",
            "pagead2.googlesyndication.com", "fundingchoicesmessages.google.com", "adnxs.com", "taboola.com", "outbrain.com", "criteo.com",
            "amazon-adsystem.com", "googletagservices.com", "adsystem.com", "popads.net", "propellerads.com", "mgid.com", "ezoic.net",
            "adsterra.com", "a-ads.com", "monetag.com", "onclickads.net", "popcash.net", "hilltopads.net", "exoclick.com", "juicyads.com",
            "media.net", "pubmatic.com", "rubiconproject.com", "openx.net", "teads.tv", "sharethrough.com", "33across.com", "adform.net",
            "smartadserver.com", "revcontent.com", "zergnet.com", "yandex.ru", "an.yandex.ru", "adskeeper.com", "highperformanceformat.com",
            "effectivecpmgate.com", "profitablecpmgate.com", "googletagmanager.com", "pushnami.com", "onesignal.com"};
    private WebView web;
    private ValueCallback<Uri[]> fileCallback;
    private TextView status;
    private ProgressBar bar;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private static final int PICK = 41;

    @SuppressLint({"SetJavaScriptEnabled", "AddJavascriptInterface"})
    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().getDecorView().setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        float d = getResources().getDisplayMetrics().density;
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.parseColor("#F3E9D2"));
        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL); top.setBaselineAligned(false);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.setPadding((int) (8 * d), (int) (6 * d), (int) (8 * d), (int) (6 * d));
        TextView title = new TextView(this);
        String tt = getIntent().getStringExtra("title");
        title.setText(tt != null ? tt : "الأدوات العربية (arabi.tools) — في بطاقة مستقلة");
        title.setTextColor(Color.parseColor("#4A3418"));
        title.setTextSize(15);
        top.addView(title, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        top.addView(btn("↻", v -> web.reload()));
        top.addView(btn("✕", v -> finish()));
        root.addView(top);
        bar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        bar.setMax(100);
        root.addView(bar, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, (int) (3 * d)));
        status = new TextView(this);
        status.setTextColor(Color.parseColor("#4A3418"));
        status.setBackgroundColor(Color.parseColor("#EADBBE"));
        status.setPadding((int) (12 * d), (int) (6 * d), (int) (12 * d), (int) (6 * d));
        status.setVisibility(View.GONE);
        root.addView(status);
        web = new WebView(this);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setDatabaseEnabled(true);
        s.setLoadWithOverviewMode(true);
        s.setUseWideViewPort(true);
        s.setBuiltInZoomControls(true);
        s.setDisplayZoomControls(false);
        s.setAllowFileAccess(false);
        CookieManager.getInstance().setAcceptCookie(true);
        CookieManager.getInstance().setAcceptThirdPartyCookies(web, true);
        web.addJavascriptInterface(new Bridge(), "MaktabatiBridge");
        web.setWebViewClient(new WebViewClient() {
            /** حجب الإعلانات ونوافذ الموافقة الإعلانية حتى يظهر محتوى المكتبات */
            @Override
            public android.webkit.WebResourceResponse shouldInterceptRequest(WebView v, android.webkit.WebResourceRequest r) {
                String h = r.getUrl() == null || r.getUrl().getHost() == null ? "" : r.getUrl().getHost().toLowerCase(java.util.Locale.ROOT);
                for (String ad : AD_HOSTS) if (h.equals(ad) || h.endsWith("." + ad))
                    return new android.webkit.WebResourceResponse("text/plain", "utf-8", new java.io.ByteArrayInputStream(new byte[0]));
                return super.shouldInterceptRequest(v, r);
            }

            @Override
            public void onPageFinished(WebView v, String url) {
                super.onPageFinished(v, url);
                v.evaluateJavascript("(function(){var css='ins.adsbygoogle,iframe[id^=google_ads],div[id^=div-gpt-ad],div[id^=google_ads],.adsbygoogle,[id*=ad-slot],[class*=ad-slot],[class*=ad-banner],[id*=ad-banner],[class*=advert],[id*=advert],.fc-consent-root,.fc-dialog-overlay,#google_vignette,iframe[src*=ads],iframe[src*=doubleclick]{display:none!important;height:0!important}';window.open=function(){return null;};"
                        + "var st=document.createElement('style');st.textContent=css;document.head&&document.head.appendChild(st);"
                        + "document.body&&(document.body.style.overflow='auto');})()", null);
            }
        });
        web.setWebChromeClient(new WebChromeClient() {
            @Override public void onProgressChanged(WebView v, int p) { bar.setProgress(p); bar.setVisibility(p >= 100 ? View.GONE : View.VISIBLE); }
            @Override public boolean onShowFileChooser(WebView v, ValueCallback<Uri[]> cb, FileChooserParams params) {
                if (fileCallback != null) fileCallback.onReceiveValue(null);
                fileCallback = cb;
                try {
                    Intent i = params.createIntent();
                    i.addCategory(Intent.CATEGORY_OPENABLE);
                    if (params.getMode() == FileChooserParams.MODE_OPEN_MULTIPLE) i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
                    startActivityForResult(i, PICK);
                } catch (Exception e) { fileCallback = null; toast("لا يوجد مدير ملفات"); return false; }
                return true;
            }
        });
        web.setDownloadListener((url, ua, disposition, mime, length) -> download(url, ua, disposition, mime));
        root.addView(web, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        setContentView(root);
        String start = getIntent().getStringExtra("url");
        if (b != null) web.restoreState(b);
        else web.loadUrl(start == null ? "https://arabi.tools/" : start);
        String hint = getIntent().getStringExtra("hint");
        if (hint != null) showStatus(hint);
    }

    private TextView btn(String s, View.OnClickListener l) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(20);
        t.setTextColor(Color.parseColor("#5A3E1B"));
        t.setGravity(Gravity.CENTER);
        float d = getResources().getDisplayMetrics().density;
        t.setLayoutParams(new LinearLayout.LayoutParams((int) (44 * d), (int) (40 * d)));
        t.setOnClickListener(l);
        return t;
    }

    @Override protected void onSaveInstanceState(Bundle o) { super.onSaveInstanceState(o); web.saveState(o); }

    @Override public void onBackPressed() { if (web.canGoBack()) web.goBack(); else super.onBackPressed(); }

    @Override protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req != PICK || fileCallback == null) return;
        Uri[] r = null;
        if (res == RESULT_OK && data != null) {
            if (data.getClipData() != null) {
                r = new Uri[data.getClipData().getItemCount()];
                for (int i = 0; i < r.length; i++) r[i] = data.getClipData().getItemAt(i).getUri();
            } else if (data.getData() != null) r = new Uri[]{data.getData()};
        }
        fileCallback.onReceiveValue(r);
        fileCallback = null;
    }

    private void showStatus(String s) { status.setText(s); status.setVisibility(View.VISIBLE); }
    private void toast(String s) { Note.show(this, s); }

    /** تنزيل نتيجة الأداة إلى مجلد البرنامج */
    private void download(String url, String ua, String disposition, String mime) {
        String name = URLUtil.guessFileName(url, disposition, mime);
        if (url.startsWith("blob:")) {
            String js = "(function(){var x=new XMLHttpRequest();x.open('GET','" + url + "',true);x.responseType='blob';"
                    + "x.onload=function(){var r=new FileReader();r.onloadend=function(){MaktabatiBridge.save(r.result,'" + name.replace("'", "") + "','" + (mime == null ? "" : mime) + "');};r.readAsDataURL(x.response);};x.send();})();";
            web.evaluateJavascript(js, null);
            showStatus("⏳ حفظ النتيجة…");
            return;
        }
        if (url.startsWith("data:")) { saveData(url, name); return; }
        showStatus("⏳ تنزيل " + name + "…");
        String cookies = CookieManager.getInstance().getCookie(url);
        new Thread(() -> {
            try {
                HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
                if (ua != null) c.setRequestProperty("User-Agent", ua);
                if (cookies != null) c.setRequestProperty("Cookie", cookies);
                File f = target(name);
                try (InputStream in = c.getInputStream(); OutputStream out = new FileOutputStream(f)) {
                    byte[] buf = new byte[16384];
                    int n;
                    while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
                }
                handler.post(() -> done(f));
            } catch (Exception e) { handler.post(() -> showStatus("تعذّر التنزيل: " + e.getMessage())); }
        }).start();
    }

    private File target(String name) {
        File dir = new File(getExternalFilesDir(null), "tools");
        dir.mkdirs();
        String safe = name.replaceAll("[\\\\/:*?\"<>|]", "_");
        return new File(dir, safe);
    }

    private void saveData(String dataUrl, String name) {
        try {
            int comma = dataUrl.indexOf(',');
            byte[] bytes = Base64.decode(dataUrl.substring(comma + 1), Base64.DEFAULT);
            File f = target(name);
            try (OutputStream out = new FileOutputStream(f)) { out.write(bytes); }
            done(f);
        } catch (Exception e) { showStatus("تعذّر الحفظ: " + e.getMessage()); }
    }

    private class Bridge {
        @JavascriptInterface public void save(String dataUrl, String name, String mime) { handler.post(() -> saveData(dataUrl, name)); }
    }

    /** بعد التنزيل: استيراد آلي، أو يختار المستخدم */
    private void done(File f) {
        showStatus("✅ حُفظت النتيجة: " + f.getName());
        SharedPreferences p = getSharedPreferences("settings", MODE_PRIVATE);
        if (p.getBoolean("tools_auto", true)) { importFile(f); return; }
        new AlertDialog.Builder(this)
                .setTitle(f.getName())
                .setItems(new String[]{"📥 استيراد إلى مكتبتي", "↗ مشاركة أو حفظ في مكان آخر", "إغلاق"}, (dlg, w) -> {
                    if (w == 0) importFile(f);
                    else if (w == 1) shareFile(f);
                }).show();
    }

    private void importFile(File f) {
        Intent i = new Intent(this, MainActivity.class);
        i.putExtra("import_path", f.getAbsolutePath());
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        startActivity(i);
        toast("أُرسلت النتيجة إلى «مكتبتي» للاستيراد");
    }

    private void shareFile(File f) {
        try {
            Uri u = FileProvider.getUriForFile(this, getPackageName() + ".files", f);
            Intent s = new Intent(Intent.ACTION_SEND);
            s.setType("*/*");
            s.putExtra(Intent.EXTRA_STREAM, u);
            s.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(Intent.createChooser(s, "مشاركة النتيجة"));
        } catch (Exception e) { toast("تعذّرت المشاركة: " + e.getMessage()); }
    }
}
