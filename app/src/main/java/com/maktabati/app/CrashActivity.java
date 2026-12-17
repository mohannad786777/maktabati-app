package com.maktabati.app;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.graphics.Color;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

// شاشة بسيطة جدًا (في عملية مستقلة) تعرض سبب توقف التطبيق فورًا مع زر نسخ
public class CrashActivity extends Activity {
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        final String trace = getIntent().getStringExtra("trace") == null ? "" : getIntent().getStringExtra("trace");
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(32, 48, 32, 32);
        root.setBackgroundColor(Color.WHITE);
        TextView title = new TextView(this);
        title.setText("توقف التطبيق بسبب خطأ.\nاضغط «نسخ» وأرسل النص للإصلاح.\n(الإصدار " + CrashApp.APP_VERSION + ")");
        title.setTextColor(Color.BLACK);
        title.setTextSize(17);
        title.setGravity(Gravity.CENTER);
        root.addView(title);
        Button copy = new Button(this);
        copy.setText("نسخ سبب الخطأ");
        copy.setOnClickListener(v -> {
            ClipboardManager cm = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
            cm.setPrimaryClip(ClipData.newPlainText("error", trace));
            Toast.makeText(this, "تم النسخ", Toast.LENGTH_SHORT).show();
        });
        root.addView(copy);
        TextView body = new TextView(this);
        body.setText(trace);
        body.setTextColor(Color.DKGRAY);
        body.setTextSize(11);
        body.setTextIsSelectable(true);
        ScrollView sv = new ScrollView(this);
        sv.addView(body);
        root.addView(sv, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));
        setContentView(root);
    }
}
