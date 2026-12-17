package com.maktabati.toastfix;

import android.Manifest;
import android.accessibilityservice.AccessibilityServiceInfo;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.ContentResolver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.accessibility.AccessibilityManager;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.List;

/**
 * «مدة الرسائل»: يعيد الرسائل السفلية (Toast) إلى مدتها الطبيعية.
 * أندرويد 10 يطيلها لكل التطبيقات حين يُضبط «وقت اتخاذ الإجراء» في إمكانية الوصول
 * (المفتاحان accessibility_interactive_ui_timeout_ms و accessibility_non_interactive_ui_timeout_ms)،
 * أو حين تطلب ذلك خدمة إمكانية وصول مفعّلة.
 */
public class MainActivity extends Activity {
    static final String K_ACTION = "accessibility_interactive_ui_timeout_ms";
    static final String K_READ = "accessibility_non_interactive_ui_timeout_ms";
    static final String PREFS = "fix";
    static final String CMD = "adb shell pm grant com.maktabati.toastfix android.permission.WRITE_SECURE_SETTINGS";

    private static final int BROWN = Color.parseColor("#5A3E1B"), CREAM = Color.parseColor("#F3E9D2"),
            PAPER = Color.parseColor("#FBF6EA"), INK = Color.parseColor("#3B2A14"), MUTED = Color.parseColor("#7A6448"),
            RED = Color.parseColor("#9B2C1F"), GREEN = Color.parseColor("#2E6B34"), GOLD = Color.parseColor("#B8862B");

    private LinearLayout box;
    private float d;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        d = getResources().getDisplayMetrics().density;
        getWindow().getDecorView().setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        getWindow().setStatusBarColor(BROWN);
        ScrollView sv = new ScrollView(this);
        sv.setBackgroundColor(CREAM);
        box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(16), dp(14), dp(16), dp(24));
        sv.addView(box);
        setContentView(sv);
    }

    @Override protected void onResume() {
        super.onResume();
        render();
        Intent i = getIntent();
        if (i != null && i.hasExtra("apply")) { int ms = i.getIntExtra("apply", 0); i.removeExtra("apply"); apply(ms, ms == 0); }
    }

    private void render() {
        box.removeAllViews();
        TextView h = text("مدة الرسائل", 24, BROWN, true);
        box.addView(h);
        box.addView(text("يعيد الرسائل السفلية (مثل «تم النسخ») إلى مدتها الطبيعية في كل التطبيقات.", 14, MUTED, false), lp(0, 12));

        ContentResolver cr = getContentResolver();
        long act = readMs(cr, K_ACTION), rd = readMs(cr, K_READ);
        long effective = effectiveMs();
        boolean bad = effective > 4000;

        LinearLayout st = card(bad ? Color.parseColor("#F6DDD6") : Color.parseColor("#DCEBD8"));
        st.addView(text(bad ? "⚠ الرسائل عندك مُطالة" : "✓ الرسائل بمدتها الطبيعية", 18, bad ? RED : GREEN, true));
        st.addView(text("رسالة قصيرة تبقى الآن: " + secs(effective) + (bad ? "  (الطبيعي: ثانيتان)" : ""), 15, INK, false), lp(6, 0));
        st.addView(text("ضبط «وقت اتخاذ الإجراء»: " + label(act) + "\nضبط «وقت القراءة»: " + label(rd), 13.5f, MUTED, false), lp(6, 0));
        box.addView(st, lp(0, 12));

        // خدمات إمكانية الوصول التي تطلب إطالة الرسائل بنفسها
        StringBuilder svc = new StringBuilder();
        try {
            AccessibilityManager am = (AccessibilityManager) getSystemService(Context.ACCESSIBILITY_SERVICE);
            List<AccessibilityServiceInfo> l = am.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK);
            PackageManager pm = getPackageManager();
            for (AccessibilityServiceInfo i : l) {
                int a = Build.VERSION.SDK_INT >= 29 ? i.getInteractiveUiTimeoutMillis() : 0;
                int r = Build.VERSION.SDK_INT >= 29 ? i.getNonInteractiveUiTimeoutMillis() : 0;
                String name = i.getResolveInfo() == null ? i.getId() : String.valueOf(i.getResolveInfo().loadLabel(pm));
                svc.append("• ").append(name);
                if (Math.max(a, r) > 0) svc.append("  ← يطيل الرسائل إلى ").append(secs(Math.max(a, r)));
                svc.append('\n');
            }
        } catch (Exception ignored) { }
        boolean grant = granted();

        box.addView(section("اختر"));
        box.addView(option("إيقاف الإطالة نهائيًّا", "الرسائل بمدتها الأصلية (ثانيتان تقريبًا) ويُعاد الضبط بعد كل تشغيل للهاتف", 0, true), lp(0, 8));
        box.addView(option("إيقاف الإطالة الآن فقط", "مثل السابق دون مراقبة بعد إعادة التشغيل", 0, false), lp(0, 8));
        box.addView(option("تقليل: 10 ثوانٍ", "أقصر مدة يقدمها النظام غير الافتراضي", 10000, false), lp(0, 8));
        box.addView(option("30 ثانية", "لمن يريد الرسائل طويلة", 30000, false), lp(0, 14));

        TextView test = button("تجربة رسالة الآن", PAPER, BROWN);
        test.setOnClickListener(v -> Toast.makeText(this, "رسالة تجربة: انظر كم تبقى", Toast.LENGTH_SHORT).show());
        box.addView(test, lp(0, 8));
        TextView open = button("فتح إعدادات إمكانية الوصول (Bedienungshilfen)", PAPER, BROWN);
        open.setOnClickListener(v -> openA11y());
        box.addView(open, lp(0, 16));

        box.addView(section(grant ? "الإذن: ممنوح ✓" : "الإذن: غير ممنوح بعد"));
        box.addView(text(grant
                ? "يستطيع التطبيق تغيير المدة بلمسة واحدة."
                : "أندرويد لا يسمح لأي تطبيق بتغيير هذا الضبط إلا بإذن يُعطى مرة واحدة من الحاسوب. "
                + "شغّل على الحاسوب ملف «Rasail-Fix.bat» (يفعل كل شيء بنفسه)، أو غيّر الضبط بيدك من «فتح إعدادات إمكانية الوصول».", 13.5f, INK, false), lp(0, 8));
        if (!grant) {
            TextView cp = button("نسخ أمر الإذن (لمن يستعمل adb بنفسه)", PAPER, MUTED);
            cp.setOnClickListener(v -> {
                ((ClipboardManager) getSystemService(CLIPBOARD_SERVICE)).setPrimaryClip(ClipData.newPlainText("adb", CMD));
                Toast.makeText(this, "نُسخ الأمر", Toast.LENGTH_SHORT).show();
            });
            box.addView(cp, lp(0, 16));
        }
        if (svc.length() > 0) {
            box.addView(section("خدمات إمكانية الوصول المفعّلة"));
            box.addView(text(svc.toString().trim() + "\n\nإن كان أحدها «يطيل الرسائل» فأوقفه من إعدادات إمكانية الوصول إن لم تكن تحتاجه.", 13.5f, INK, false), lp(0, 12));
        }
    }

    private View option(String title, String sub, int ms, boolean keep) {
        LinearLayout c = card(PAPER);
        c.addView(text(title, 16.5f, BROWN, true));
        c.addView(text(sub, 13, MUTED, false), lp(3, 0));
        c.setOnClickListener(v -> apply(ms, keep));
        return c;
    }

    private void apply(int ms, boolean keep) {
        if (!granted()) { needPermission(); return; }
        if (write(this, ms)) {
            getSharedPreferences(PREFS, MODE_PRIVATE).edit().putBoolean("keep", keep).putInt("ms", ms).apply();
            Toast.makeText(this, ms == 0 ? "✓ عادت الرسائل إلى مدتها الطبيعية" : "✓ ضُبطت المدة: " + secs(ms), Toast.LENGTH_SHORT).show();
        } else Toast.makeText(this, "تعذّر التغيير", Toast.LENGTH_SHORT).show();
        render();
    }

    static boolean write(Context c, int ms) {
        try {
            ContentResolver cr = c.getContentResolver();
            String v = String.valueOf(ms);
            Settings.Secure.putString(cr, K_ACTION, v);
            Settings.Secure.putString(cr, K_READ, v);
            return true;
        } catch (Exception e) { return false; }
    }

    private void needPermission() {
        new AlertDialog.Builder(this)
                .setTitle("يلزم إذن واحد من الحاسوب")
                .setMessage("لتغيّرها بلمسة من هنا: شغّل «Rasail-Fix.bat» على الحاسوب مرة واحدة واختر «منح الإذن لتطبيق مدة الرسائل».\n\n"
                        + "أو بيدك الآن دون حاسوب: Einstellungen ← Bedienungshilfen ← Bedienungshilfen ← البند الذي فيه «Zeit» (مثل «Zeit zum Reagieren» / «Zeitlimit für Bedienungshilfen») ← Standard.\n"
                        + "إن لم تجده اكتب «Zeit» أو «Zeitlimit» في بحث الإعدادات.")
                .setPositiveButton("افتح الإعدادات", (x, y) -> openA11y())
                .setNegativeButton("إغلاق", null)
                .show();
    }

    private void openA11y() {
        try { startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)); }
        catch (Exception e) { startActivity(new Intent(Settings.ACTION_SETTINGS)); }
    }

    private boolean granted() { return checkSelfPermission(Manifest.permission.WRITE_SECURE_SETTINGS) == PackageManager.PERMISSION_GRANTED; }

    private long effectiveMs() {
        try {
            AccessibilityManager am = (AccessibilityManager) getSystemService(Context.ACCESSIBILITY_SERVICE);
            if (Build.VERSION.SDK_INT >= 29) return am.getRecommendedTimeoutMillis(2000, AccessibilityManager.FLAG_CONTENT_TEXT);
        } catch (Exception ignored) { }
        return 2000;
    }

    private static long readMs(ContentResolver cr, String k) {
        try { String s = Settings.Secure.getString(cr, k); return s == null || s.isEmpty() ? 0 : Long.parseLong(s.trim()); }
        catch (Exception e) { return 0; }
    }

    private static String label(long ms) { return ms <= 0 ? "افتراضي ✓" : secs(ms); }

    private static String secs(long ms) {
        if (ms >= 60000 && ms % 60000 == 0) return (ms / 60000) + (ms == 60000 ? " دقيقة" : " دقائق");
        double s = ms / 1000.0;
        return (s == Math.floor(s) ? String.valueOf((long) s) : String.format(java.util.Locale.US, "%.1f", s)) + " ث";
    }

    // ---------------------------------------------------------------- واجهة
    private int dp(float v) { return (int) (v * d); }

    private TextView text(String s, float sp, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        t.setLineSpacing(dp(3), 1f);
        t.setTextDirection(View.TEXT_DIRECTION_ANY_RTL);
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        return t;
    }

    private TextView section(String s) {
        TextView t = text(s, 15, GOLD, true);
        t.setPadding(0, dp(6), 0, dp(6));
        return t;
    }

    private LinearLayout card(int bg) {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setPadding(dp(14), dp(12), dp(14), dp(12));
        GradientDrawable g = new GradientDrawable();
        g.setColor(bg);
        g.setCornerRadius(dp(14));
        g.setStroke(Math.max(1, dp(1)), Color.parseColor("#D8C39A"));
        c.setBackground(g);
        return c;
    }

    private TextView button(String s, int bg, int fg) {
        TextView t = text(s, 15, fg, true);
        t.setGravity(Gravity.CENTER);
        t.setPadding(dp(12), dp(12), dp(12), dp(12));
        GradientDrawable g = new GradientDrawable();
        g.setColor(bg);
        g.setCornerRadius(dp(12));
        g.setStroke(Math.max(1, dp(1)), fg);
        t.setBackground(g);
        return t;
    }

    private LinearLayout.LayoutParams lp(int top, int bottom) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        p.topMargin = dp(top);
        p.bottomMargin = dp(bottom);
        return p;
    }
}
