package com.maktabati.app;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.view.WindowManager;
import android.webkit.JavascriptInterface;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Toast;

import com.maktabati.core.Book;

import org.json.JSONObject;

import java.io.InputStream;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * «الباحث المحقِّق» على أندرويد: الواجهة نفسها التي في ويندوز (assets/research) في WebView،
 * والمحرك المشترك Researcher. يستقبل النص المظلَّل من أي تطبيق («تحقيق في مكتبتي»)،
 * والجواب المشارَك من Claude («حفظ في بحوث مكتبتي»).
 */
public class ResearchActivity extends Activity {
    private WebView web;
    private String pending;
    private final ExecutorService pool = Executors.newFixedThreadPool(3);
    private static LibraryDb lib;

    @SuppressLint({"SetJavaScriptEnabled", "AddJavascriptInterface"})
    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        SharedPreferences prefs = getSharedPreferences("settings", MODE_PRIVATE);
        if (lib == null) lib = new LibraryDb(getApplicationContext());
        Researcher.init(prefs, getFilesDir(), new Researcher.Lib() {
            public List<long[]> search(String fts, int limit) { return lib.search(fts, null, limit); }
            public String[] pageById(long id) { Object[] p = lib.pageById(id); return p == null ? null : new String[]{s(p[2]), s(p[3]), s(p[4]), s(p[5])}; }
            public String[] book(long id) { LibraryDb.BookRow r = lib.book(id); return r == null ? null : new String[]{s(r.title), s(r.author)}; }
            public String[] page(long book, int pno) { Book.Page p = lib.page(book, pno); return p == null ? null : new String[]{p.body, p.foot, p.part, p.page}; }
        });
        if (Build.VERSION.SDK_INT >= 21) getWindow().setStatusBarColor(Color.parseColor("#3D2A14"));
        web = new WebView(this);
        web.setBackgroundColor(Color.parseColor("#F4ECDC"));
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setAllowFileAccess(true);
        s.setTextZoom(100);
        web.addJavascriptInterface(new Bridge(), "MKAndroid");
        web.setWebChromeClient(new WebChromeClient());
        web.setWebViewClient(new WebViewClient() {
            // خطوط البرنامج (res/font) لصفحة الويب
            @Override public WebResourceResponse shouldInterceptRequest(WebView v, WebResourceRequest r) {
                String u = r.getUrl().toString();
                int i = u.indexOf("/fonts/");
                if (i > 0 && u.endsWith(".ttf")) {
                    String name = u.substring(i + 7, u.length() - 4);
                    int id = getResources().getIdentifier(name, "font", getPackageName());
                    if (id != 0) {
                        try { InputStream in = getResources().openRawResource(id); return new WebResourceResponse("font/ttf", null, in); }
                        catch (Exception ignored) { }
                    }
                }
                return null;
            }
            @Override public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
                String u = r.getUrl().toString();
                if (u.startsWith("file:")) return false;
                openUrl(u);
                return true;
            }
        });
        setContentView(web);
        take(getIntent());
        web.loadUrl("file:///android_asset/research/index.html");
    }

    private static String s(Object o) { return o == null ? "" : String.valueOf(o); }

    @Override protected void onNewIntent(Intent i) {
        super.onNewIntent(i);
        take(i);
        if (pending != null) {
            String p = pending; pending = null;
            web.evaluateJavascript("(function(){var o=" + p + ";window.MKR&&MKR.incoming(o.text,o.task,o.save);})()", null);
        }
    }

    /** النص الوارد: من قائمة التظليل في أي تطبيق، أو من المشاركة، أو من شاشات البرنامج */
    private void take(Intent i) {
        if (i == null) return;
        try {
            String text = null, task = i.getStringExtra("task");
            boolean save = false;
            if (Intent.ACTION_PROCESS_TEXT.equals(i.getAction())) {
                CharSequence c = i.getCharSequenceExtra(Intent.EXTRA_PROCESS_TEXT);
                if (c != null) text = c.toString();
            } else if (Intent.ACTION_SEND.equals(i.getAction())) {
                CharSequence c = i.getCharSequenceExtra(Intent.EXTRA_TEXT);
                if (c != null) text = c.toString();
                save = true;
            } else text = i.getStringExtra("text");
            if (i.getStringExtra("demo_ai") != null) { // للاختبار الآلي: نموذج تجريبي محلي
                JSONObject c = Researcher.config();
                org.json.JSONArray pv = c.getJSONArray("providers");
                JSONObject last = pv.getJSONObject(pv.length() - 1);
                last.put("url", i.getStringExtra("demo_ai")).put("model", "mock").put("key", "x");
                c.put("provider", pv.length() - 1);
                Researcher.save(c);
            }
            if (i.getStringExtra("demo_q") != null) { text = i.getStringExtra("demo_q"); task = i.getStringExtra("task"); }
            if (text != null && !text.trim().isEmpty())
                pending = new JSONObject().put("text", text).put("task", task == null ? "" : task).put("save", save).toString();
        } catch (Exception ignored) { }
    }

    private void openUrl(String u) {
        try { startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(u))); }
        catch (Exception e) { Toast.makeText(this, "لا يوجد تطبيق يفتح الرابط", Toast.LENGTH_SHORT).show(); }
    }

    private void copy(String t) {
        ClipboardManager cm = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
        if (cm != null) cm.setPrimaryClip(ClipData.newPlainText("مكتبتي", t));
    }

    final class Bridge {
        @JavascriptInterface public void call(String m, String json, String cb) {
            pool.execute(() -> {
                String res;
                boolean ok;
                try { res = Researcher.handle(m, new JSONObject(json)).toString(); ok = true; }
                catch (Throwable e) {
                    ok = false;
                    String msg = e.getMessage() == null ? String.valueOf(e) : e.getMessage();
                    try { res = new JSONObject().put("error", msg).toString(); } catch (Exception x) { res = "{\"error\":\"خطأ\"}"; }
                }
                String js = "MKR_cb(" + JSONObject.quote(cb) + "," + ok + "," + JSONObject.quote(res) + ")";
                runOnUiThread(() -> { if (web != null) web.evaluateJavascript(js, null); });
            });
        }
        @JavascriptInterface public void open(String u) { runOnUiThread(() -> openUrl(u)); }
        @JavascriptInterface public void copy(String t) { runOnUiThread(() -> ResearchActivity.this.copy(t)); }
        @JavascriptInterface public String pending() { String p = pending; pending = null; return p == null ? "" : p; }
        /** الأمر كاملًا إلى تطبيق Claude باشتراك المستخدم (منسوخ أيضًا) */
        @JavascriptInterface public void openClaude(String text) {
            runOnUiThread(() -> {
                ResearchActivity.this.copy(text);
                Intent i = new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text).setPackage("com.anthropic.claude");
                try { startActivity(i); Toast.makeText(ResearchActivity.this, "فُتح Claude بالأمر (ونُسخ أيضًا). وبعد الجواب: «مشاركة» ← «حفظ في بحوث مكتبتي»", Toast.LENGTH_LONG).show(); }
                catch (Exception e) {
                    openUrl("https://claude.ai/new");
                    Toast.makeText(ResearchActivity.this, "نُسخ الأمر كاملًا: الصقه في Claude", Toast.LENGTH_LONG).show();
                }
            });
        }
        @JavascriptInterface public void full(boolean on) {
            runOnUiThread(() -> {
                View d = getWindow().getDecorView();
                if (on) {
                    getWindow().addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN);
                    d.setSystemUiVisibility(View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
                } else {
                    getWindow().clearFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN);
                    d.setSystemUiVisibility(0);
                }
            });
        }
    }

    @Override public void onBackPressed() {
        if (web == null) { super.onBackPressed(); return; }
        web.evaluateJavascript("window.MKR&&MKR.back?MKR.back():false", v -> { if (!"true".equals(v)) finish(); });
    }

    @Override protected void onDestroy() {
        pool.shutdown();
        if (web != null) { web.destroy(); web = null; }
        super.onDestroy();
    }
}
