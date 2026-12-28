package com.maktabati.app;

import android.app.Application;
import android.content.Intent;

import java.io.File;
import java.io.FileOutputStream;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;

// يلتقط أي توقف مفاجئ: يحفظ سببه ويعرضه فورًا في شاشة مستقلة
public class CrashApp extends Application {
    static final String CRASH_FILE = "last_crash.txt";
    /** رقم الإصدار يُقرأ من التطبيق المثبت نفسه (versionName)، فلا يبقى رقم قديم مكتوبًا باليد */
    static String APP_VERSION = "2026.12.28.3";

    @Override
    public void onCreate() {
        super.onCreate();
        try { APP_VERSION = getPackageManager().getPackageInfo(getPackageName(), 0).versionName; } catch (Throwable ignored) { }
        // صفحات الويب تعمل في عمليتين (الرئيسية و:tools)، ولا يجوز أن تتشاركا مجلد بيانات واحدًا وإلا توقف التطبيق
        // (أندرويد 9 فما فوق). تبقى :tools على المجلد الأصلي لتبقى تسجيلات الدخول فيها، وتأخذ الرئيسية مجلدًا خاصًا بها.
        if (android.os.Build.VERSION.SDK_INT >= 28) {
            try {
                if (getPackageName().equals(Application.getProcessName()))
                    android.webkit.WebView.setDataDirectorySuffix("main");
            } catch (Throwable ignored) { }
        }
        final Thread.UncaughtExceptionHandler previous = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler((thread, error) -> {
            String report = "";
            try {
                StringWriter sw = new StringWriter();
                error.printStackTrace(new PrintWriter(sw));
                report = "v" + APP_VERSION + " | Android " + android.os.Build.VERSION.RELEASE + " | "
                        + android.os.Build.MANUFACTURER + " " + android.os.Build.MODEL + "\n" + sw;
                try (FileOutputStream fo = new FileOutputStream(new File(getFilesDir(), CRASH_FILE))) {
                    fo.write(report.getBytes(StandardCharsets.UTF_8));
                }
            } catch (Throwable ignored) { }
            try {
                Intent i = new Intent(this, CrashActivity.class);
                i.putExtra("trace", report);
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
                startActivity(i);
                android.os.Process.killProcess(android.os.Process.myPid());
                System.exit(10);
            } catch (Throwable t) {
                if (previous != null) previous.uncaughtException(thread, error);
            }
        });
    }
}
