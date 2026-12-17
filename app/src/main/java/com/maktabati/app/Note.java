package com.maktabati.app;

import android.app.Activity;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.TextView;

/**
 * رسالة قصيرة داخل البرنامج بدل «Toast» النظام: تختفي وحدها بعد ثوانٍ قليلة
 * مهما كان خيار «وقت اتخاذ الإجراء» في إمكانية الوصول، وتُغلق بلمسة.
 */
final class Note {
    private Note() { }

    static void show(Activity a, String msg) { show(a, null, msg); }

    /** win: نافذة حوار مفتوحة لتظهر الرسالة فوقه لا خلفه */
    static void show(Activity a, android.view.Window win, String msg) {
        if (a == null || msg == null || a.isFinishing()) return;
        a.runOnUiThread(() -> {
            View root = win != null ? win.findViewById(android.R.id.content) : a.findViewById(android.R.id.content);
            if (!(root instanceof FrameLayout)) root = a.findViewById(android.R.id.content);
            if (!(root instanceof FrameLayout)) return;
            FrameLayout fl = (FrameLayout) root;
            View old = fl.findViewWithTag("maktabati_note");
            if (old != null) fl.removeView(old);
            float d = a.getResources().getDisplayMetrics().density;
            TextView t = new TextView(a);
            t.setTag("maktabati_note");
            t.setText(msg);
            t.setTextSize(14.5f);
            t.setTextColor(Color.parseColor("#FBF3DF"));
            t.setGravity(Gravity.CENTER);
            t.setTextDirection(View.TEXT_DIRECTION_ANY_RTL);
            t.setPadding((int) (16 * d), (int) (11 * d), (int) (16 * d), (int) (11 * d));
            GradientDrawable bg = new GradientDrawable();
            bg.setColor(Color.parseColor("#E6402A12"));
            bg.setCornerRadius(14 * d);
            t.setBackground(bg);
            t.setElevation(8 * d);
            FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
            int side = (int) (24 * d);
            lp.setMargins(side, 0, side, (int) ((win != null ? 12 : 96) * d));
            t.setAlpha(0f);
            fl.addView(t, lp);
            t.animate().alpha(1f).setDuration(150).start();
            Runnable hide = () -> t.animate().alpha(0f).setDuration(250).withEndAction(() -> fl.removeView(t)).start();
            t.setOnClickListener(v -> hide.run());
            long ms = Math.min(6000, 2200 + 45L * msg.length());
            t.postDelayed(hide, ms);
        });
    }
}
