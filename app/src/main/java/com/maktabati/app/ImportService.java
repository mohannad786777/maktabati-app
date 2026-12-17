package com.maktabati.app;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.IBinder;
import android.os.PowerManager;

/**
 * خدمة في المقدمة تعمل ما دام الاستيراد جاريًا: تُظهر إشعارًا بالتقدّم، وتمنع الهاتف من إيقاف التطبيق أو إبطائه
 * حين تنتقل إلى تطبيق آخر (مثل ElevenReader) أو تُطفأ الشاشة. لا تستورد شيئًا بنفسها.
 */
public class ImportService extends Service {
    private static final String CHANNEL = "import";
    private static final int ID = 41;
    private static volatile ImportService instance;
    private static volatile String lastText = "جارٍ الاستيراد…";
    private PowerManager.WakeLock wake;
    private long lastUpdate;

    public static void start(Context c) {
        Intent i = new Intent(c, ImportService.class);
        try {
            if (Build.VERSION.SDK_INT >= 26) c.startForegroundService(i); else c.startService(i);
        } catch (Exception ignored) { }
    }

    public static void stop(Context c) {
        try { c.stopService(new Intent(c, ImportService.class)); } catch (Exception ignored) { }
    }

    public static void update(String text) {
        lastText = text;
        ImportService s = instance;
        if (s != null) s.post(text, false);
    }

    @Override public void onCreate() {
        super.onCreate();
        instance = this;
        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (Build.VERSION.SDK_INT >= 26 && nm != null) {
            NotificationChannel ch = new NotificationChannel(CHANNEL, "استيراد الكتب", NotificationManager.IMPORTANCE_LOW);
            ch.setShowBadge(false);
            nm.createNotificationChannel(ch);
        }
        Notification n = build(lastText);
        try {
            if (Build.VERSION.SDK_INT >= 29) startForeground(ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC);
            else startForeground(ID, n);
        } catch (Exception ignored) { }
        try {
            PowerManager pm = (PowerManager) getSystemService(POWER_SERVICE);
            if (pm != null) {
                wake = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "maktabati:import");
                wake.acquire(3 * 60 * 60 * 1000L);
            }
        } catch (Exception ignored) { }
    }

    @Override public int onStartCommand(Intent intent, int flags, int startId) { return START_NOT_STICKY; }

    @Override public void onDestroy() {
        instance = null;
        try { if (wake != null && wake.isHeld()) wake.release(); } catch (Exception ignored) { }
        if (Build.VERSION.SDK_INT >= 24) stopForeground(STOP_FOREGROUND_REMOVE); else stopForeground(true);
        super.onDestroy();
    }

    @Override public IBinder onBind(Intent intent) { return null; }

    private void post(String text, boolean force) {
        long now = System.currentTimeMillis();
        if (!force && now - lastUpdate < 1000) return;
        lastUpdate = now;
        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (nm != null) try { nm.notify(ID, build(text)); } catch (Exception ignored) { }
    }

    private Notification build(String text) {
        Notification.Builder b = Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(this, CHANNEL) : new Notification.Builder(this);
        Intent open = new Intent(this, MainActivity.class);
        open.setFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP);
        PendingIntent pi = PendingIntent.getActivity(this, 0, open, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        String one = text.replace('\n', ' ');
        b.setSmallIcon(android.R.drawable.stat_sys_download)
                .setContentTitle("مكتبتي — استيراد الكتب")
                .setContentText(one)
                .setStyle(new Notification.BigTextStyle().bigText(text))
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setContentIntent(pi);
        return b.build();
    }
}
