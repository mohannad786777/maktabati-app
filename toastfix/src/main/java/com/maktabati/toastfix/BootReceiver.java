package com.maktabati.toastfix;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;

/** بعد تشغيل الهاتف: إن اختير «نهائيًّا» نعيد المدة الطبيعية لو غيّرها شيء */
public class BootReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context c, Intent i) {
        SharedPreferences p = c.getSharedPreferences(MainActivity.PREFS, Context.MODE_PRIVATE);
        if (p.getBoolean("keep", false)) MainActivity.write(c, p.getInt("ms", 0));
    }
}
