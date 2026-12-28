package com.maktabati.app;

import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ResolveInfo;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Shader;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.graphics.drawable.RippleDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.OpenableColumns;
import android.speech.RecognizerIntent;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import android.speech.tts.Voice;
import android.text.Editable;
import android.text.InputType;
import android.text.Layout;
import android.text.Spannable;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.text.style.AlignmentSpan;
import android.text.style.BackgroundColorSpan;
import android.text.style.ForegroundColorSpan;
import android.text.style.RelativeSizeSpan;
import android.text.style.StyleSpan;
import android.util.TypedValue;
import android.view.GestureDetector;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.OnBackPressedCallback;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.FileProvider;
import androidx.core.content.res.ResourcesCompat;

import com.maktabati.core.Arabic;
import com.maktabati.core.Book;
import com.maktabati.core.EpubWriter;
import com.maktabati.core.Importer;
import com.maktabati.core.PagedText;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class MainActivity extends AppCompatActivity {

    // ======================================================================
    // ثوابت
    // ======================================================================
    private static final float FONT_MIN = 14f, FONT_MAX = 40f, FONT_DEFAULT = 21f;
    private static final int[] LINE_EXTRA = {5, 9, 14};     // عادي / مريح / واسع
    private static final int MAX_HITS = 3000;               // أقصى عدد للصفحات المطابقة في البحث
    private static final int GROUPS_PAGE = 20, HITS_SHOWN = 3, HISTORY_MAX = 15, BOOKS_PAGE = 60, TOC_WINDOW = 300;
    private static final String FONT_SAMPLE = "قال تعالى: ﴿وَقُلْ رَبِّ زِدْنِي عِلْمًا﴾، والعلمُ نورٌ يُهتدى به في الظلمات.";
    private static final String ELEVEN_PKG = "io.elevenlabs.readerapp";
    private String AUTHORITY;
    /** النسخة المصغرة الخاصة بمجموعة كتب (تُبنى بـ -PliteApp ومعها assets/lite) */
    static boolean LITE;
    private String liteTitle = "كتب الدجال الكبيطي";

    // المظاهر: {الاسم، اللون الأساسي، اللون الثاني، لون الصفحة}. الأول إلى العاشر هي المظاهر الأصلية،
    // والباقي في صفحة «المزيد». المظهر «العكسي» لونه الأساسي فاتح: الخلفية بلون الأزرار والأزرار بلون الخلفية.
    private static final String[][] THEMES = {
            {"أخضر داكن وذهبي", "#182B26", "#C5A35C", "#F6F4EE"},
            {"أسود وذهبي", "#141414", "#D4AF37", "#F5F3EE"},
            {"كحلي ليلي وذهبي", "#14213D", "#D9B25F", "#F4F3EF"},
            {"عنّابي ملكي وذهبي", "#4A1C26", "#D8B26E", "#F7F2EE"},
            {"بترولي ورملي", "#0F3D3E", "#E2C391", "#F5F3EE"},
            {"زيتوني ونحاسي", "#2F3A2B", "#C08552", "#F6F3EE"},
            {"فحمي وفضي", "#25282D", "#C9CED6", "#F3F4F6"},
            {"بنفسجي ملكي وذهبي", "#2E1A47", "#CDA349", "#F5F3F7"},
            {"قهوة وكريمي", "#3B2A20", "#E6CBA8", "#F7F3EE"},
            {"زمردي فاتح (الكلاسيكي)", "#0F766E", "#0F766E", "#F8FAFC"},
            // ---- المزيد ----
            {"فيروزي عميق وكريمي", "#0E4A4F", "#F0D9A7", "#F4F4EF"},
            {"كحلي ملكي وذهبي فاتح", "#0B1F3A", "#E8C77E", "#F3F4F7"},
            {"رمادي حجري ونحاسي", "#3A3F44", "#D08C5B", "#F4F3F1"},
            {"كرزي ووردي ذهبي", "#5A1A2B", "#E6B89C", "#F8F2F0"},
            {"زمردي ملكي وفضي", "#0B3D2E", "#CFD8DC", "#F2F5F4"},
            {"جوزي وعسلي", "#4B2E1E", "#E1B866", "#F7F2EA"},
            {"أزرق رمادي ونعناعي", "#263A4A", "#9AD1C0", "#F1F5F6"},
            {"ليلي وكهرماني", "#111827", "#F59E0B", "#F5F5F4"},
            {"ذهبي وأخضر — عكسي", "#C5A35C", "#182B26", "#FBF7EE"},
            {"رملي وكحلي — عكسي", "#E2C391", "#14213D", "#FBF8F1"},
            {"فضي وفحمي — عكسي", "#C9CED6", "#25282D", "#F7F8FA"},
            {"كريمي وعنابي — عكسي", "#E6CBA8", "#4A1C26", "#FBF7F1"},
    };
    private static final int CLASSIC = 9, BASE_THEMES = 10;

    // أشكال الأزرار (صفحة «المزيد»)
    private static final String[] BTN_STYLES = {"ممتلئ مستدير (الأصلي)", "حبة (دائري الطرفين)", "زوايا خفيفة", "إطار فقط",
            "ظل ناعم", "متدرّج", "ذهبي ممتلئ", "إطار مزدوج", "خط سفلي", "ناعم شفاف"};
    // أنماط العرض (صفحة «المزيد»)
    private static final String[] DESIGNS = {"بطاقات منفصلة (الأصلي)", "قائمة مسطحة بفواصل", "بطاقات مضغوطة", "شريط جانبي ملوّن",
            "عناوين بخلفية", "إطار رفيع داكن", "نقش «+» خفيف", "نقش هندسي", "خلفية سادة", "شبكة مربعات"};

    // خطوط القراءة: 0 خط الهاتف، 1 النسخ، والباقي في صفحة «المزيد» (الافتراضي: أميري)
    private static String[] FONT_NAMES = {"خط الهاتف", "نسخ (Noto Naskh)",
            "أميري — نسخ كلاسيكي", "شهرزاد — نسخ واضح", "مركزي — للقراءة الطويلة", "لطيف — نسخ خفيف",
            "القاهرة — حديث", "تجوال — حديث نظيف", "المراعي — بسيط", "آي بي إم بلكس — للواجهات",
            "نوتو كوفي", "ريدكس — عريض واضح", "وزير متن — عملي", "الإسكندرية — حديث هادئ"};
    private static final int[] FONT_RES = {0, R.font.naskh_regular,
            R.font.f_amiri, R.font.f_scheherazade, R.font.f_markazi, R.font.f_lateef,
            R.font.f_cairo, R.font.f_tajawal, R.font.f_almarai, R.font.f_plex_arabic,
            R.font.f_kufi, R.font.f_readex, R.font.f_vazirmatn, R.font.f_alexandria};
    private static final int BASE_FONTS = 2;
    private static final String[] BASE_FONT_NAMES = FONT_NAMES.clone();
    /** خطوط إضافية: «asset:fonts/x.ttf» من داخل التطبيق، أو مسار ملف أضافه المستخدم */
    private final List<String> extraFonts = new ArrayList<>();
    private final Map<String, Typeface> faceCache = new HashMap<>();
    /** أسماء الخطوط المفتوحة المرفقة (OFL) */
    private static final String[][] ASSET_FONT_NAMES = {
            {"reemkufi", "ريم كوفي — كوفي أنيق"}, {"arefruqaa", "عارف رقعة — رقعة"}, {"elmessiri", "المسيري — عناوين"},
            {"harmattan", "هرمتان — نسخ مفتوح"}, {"notonaskhbold", "نوتو نسخ عريض"}, {"mada", "مدى — حديث خفيف"},
            {"changa", "شانغا — حديث"}, {"lalezar", "لاله زار — عريض للعناوين"}, {"rakkas", "رقّاص — زخرفي"},
            {"katibeh", "كاتبة — زخرفي"}, {"mirza", "ميرزا — نسخ للعناوين"}, {"jomhuria", "جمهورية — عريض جدًا"},
            {"amiriquran", "أميري قرآن — للآيات"}, {"gulzar", "گلزار — نستعليق"}, {"notokufibold", "نوتو كوفي عريض"},
            {"ibmplexsansarabicbold", "آي بي إم بلكس عريض"}, {"baloobhaijaan", "بالو بهيجان — مستدير"}, {"kufam", "كوفام — كوفي حديث"},
            {"blakaHollow", "بلاكا — زخرفي"}, {"marhey", "مرحي — يدوي"},
            {"kfgqpchafs", "خط المصحف العثماني (حفص) — مجمع الملك فهد"}, {"uthmantn", "عثمان طه نسخ — مجمع الملك فهد"},
            {"alkalami", "القلمي — مغربي"}};

    private void loadExtraFonts() {
        extraFonts.clear();
        List<String> names = new ArrayList<>(java.util.Arrays.asList(BASE_FONT_NAMES));
        try {
            String[] list = getAssets().list("fonts");
            if (list != null) {
                java.util.Arrays.sort(list);
                for (String f : list) {
                    if (!f.matches("(?i).+\\.(ttf|otf)")) continue;
                    String key = f.replaceAll("(?i)\\.(ttf|otf)$", "").toLowerCase(Locale.ROOT);
                    String nm = key;
                    for (String[] a : ASSET_FONT_NAMES) if (a[0].equalsIgnoreCase(key)) nm = a[1];
                    extraFonts.add("asset:fonts/" + f);
                    names.add(nm);
                }
            }
        } catch (Exception ignored) { }
        File[] mine = new File(getFilesDir(), "fonts").listFiles();
        if (mine != null) {
            java.util.Arrays.sort(mine);
            for (File f : mine) {
                if (!f.getName().matches("(?i).+\\.(ttf|otf)")) continue;
                extraFonts.add(f.getAbsolutePath());
                names.add(f.getName().replaceAll("(?i)\\.(ttf|otf)$", "").replace('_', ' ') + " — من هاتفك");
            }
        }
        FONT_NAMES = names.toArray(new String[0]);
    }

    private Typeface extraFace(int f) {
        int k = f - FONT_RES.length;
        if (k < 0 || k >= extraFonts.size()) return null;
        String p = extraFonts.get(k);
        Typeface t = faceCache.get(p);
        if (t != null) return t;
        try { t = p.startsWith("asset:") ? Typeface.createFromAsset(getAssets(), p.substring(6)) : Typeface.createFromFile(p); }
        catch (Exception e) { t = null; }
        if (t != null) faceCache.put(p, t);
        return t;
    }

    private final ActivityResultLauncher<String[]> fontLauncher = registerForActivityResult(
            new ActivityResultContracts.OpenDocument(), uri -> {
                if (uri == null) return;
                String nm = displayName(uri);
                if (!nm.matches("(?i).+\\.(ttf|otf)")) { toast("اختر ملف خط بصيغة ttf أو otf"); return; }
                File dir = new File(getFilesDir(), "fonts");
                //noinspection ResultOfMethodCallIgnored
                dir.mkdirs();
                File out = new File(dir, nm.replaceAll("[\\\\/:*?\"<>|]", "_"));
                try (InputStream is = getContentResolver().openInputStream(uri); OutputStream os = new FileOutputStream(out)) {
                    if (is == null) throw new IOException();
                    byte[] buf = new byte[65536]; int n;
                    while ((n = is.read(buf)) > 0) os.write(buf, 0, n);
                    Typeface.createFromFile(out); // تأكد أنه خط صالح
                    loadExtraFonts();
                    toast("أُضيف الخط ✓");
                    refreshKeepingScroll();
                } catch (Exception e) { //noinspection ResultOfMethodCallIgnored
                    out.delete(); toast("تعذّر قراءة الخط"); }
            });

    // ======================================================================
    // الألوان الحالية (تُحسب من المظهر والوضع الليلي)
    // ======================================================================
    private int heroBg, page, card, border, text, muted, inputBg, inputBorder, neutral, neutralBorder;
    private int ink, solid, onSolid, accent, onAccent, soft, onSoft, mark, onMark;
    private int introTitle, introBody, footBg, footTxt, topBg, topText, timeBg, timeTxt;
    private int badgeBg, badgeTxt, midBg, midTxt, noteBg, noteTxt;
    private boolean darkHero, night, lightHero;
    private int btnStyle, design;

    // ======================================================================
    // الحالة العامة
    // ======================================================================
    private LibraryDb lib;
    private SharedPreferences prefs;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private float ui = 1f, sysScale = 1f, fontSp;
    private Typeface readingFace;
    private int fontScope;
    private boolean busyWork;

    // الشاشات
    private static final int HOME = 0, BOOKS = 1, READ = 2, TOC = 3, RESULTS = 4, SETTINGS = 5, MORE_LOOK = 6, MORE_FONTS = 7,
            MARKS = 8, INFO = 9, REPORT = 10, CATS = 11, IMPORT = 12;

    private static class Screen {
        final int type;
        int page, scrollY, tab, sort, pno, tocStart = -1;
        long book, cat = -1;
        boolean focusDone;
        String filter = "", highlight = "";
        Search search;
        List<ImportItem> report;
        final Set<Long> expanded = new HashSet<>();
        Screen(int type) { this.type = type; }
    }

    private static class Search {
        String query = "", error;
        boolean exact, any, whole, bodyOnly, capped;
        long scopeBook = -1, scopeCat = -1;
        String scopeLabel = "كل المكتبة";
        String fts; // البحث المتقدم: استعلام جاهز
        boolean smart;            // ذكي: تُقدَّم الصفحات التي جاءت فيها الكلمات متتالية
        List<Long> scopeIds;      // نطاق كتب بعينها (مؤلف داخل قسم)
        int hits;
        long ms;
        final List<String> words = new ArrayList<>(), negatives = new ArrayList<>();
        final List<Group> groups = new ArrayList<>();
    }

    private static class Group {
        final long book; final String title;
        final List<long[]> hits = new ArrayList<>(); // {معرّف الصف، ترتيب الصفحة}
        Group(long book, String title) { this.book = book; this.title = title; }
    }

    private static class ImportItem {
        String file, title = "", fmt = "", tocKind = "", error;
        int pages, toc;
        long bookId = -1;
    }

    private final ArrayDeque<Screen> backStack = new ArrayDeque<>();
    // كتابات صغيرة في القاعدة (آخر صفحة، العلامات) تجري في خيط منفصل حتى لا تنتظر الواجهة الاستيراد
    private final java.util.concurrent.ExecutorService dbWriter = java.util.concurrent.Executors.newSingleThreadExecutor();
    private Screen current = new Screen(HOME);
    private long lastBackPress;

    // خيارات البحث في الرئيسية
    private String homeQuery = "";
    private boolean optExact, optAny, optWhole, optBodyOnly, optOpen, optAdv;
    private long optCat = -1;

    // عناصر الواجهة
    private TextView headerTitle, backButton, fab, busy, importBar;
    private LinearLayout sidePanel;
    private ScrollView sideScroll;
    private ScrollView scrollView;
    private LinearLayout contentContainer, stickyBar, actionBar;
    private EditText searchInput;
    private TextView[] navItems;
    private TextView pageBody;            // نص الصفحة المعروضة (للقراءة الصوتية والتلوين)
    private GestureDetector swipe;

    // الاستيراد والتصدير
    private long pendingCat = -1;
    private File pendingExport;
    private final ActivityResultLauncher<String[]> importLauncher = registerForActivityResult(
            new ActivityResultContracts.OpenMultipleDocuments(), uris -> {
                if (uris != null && !uris.isEmpty()) startImport(new ArrayList<>(uris), pendingCat);
            });
    private final ActivityResultLauncher<String> saveEpubLauncher = registerForActivityResult(
            new ActivityResultContracts.CreateDocument("application/epub+zip"), uri -> saveExportTo(uri));
    private final ActivityResultLauncher<String> saveTxtLauncher = registerForActivityResult(
            new ActivityResultContracts.CreateDocument("text/plain"), uri -> saveExportTo(uri));
    private final ActivityResultLauncher<Intent> voiceLauncher = registerForActivityResult(
            new ActivityResultContracts.StartActivityForResult(), r -> {
                if (r.getData() == null) return;
                ArrayList<String> res = r.getData().getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS);
                if (res != null && !res.isEmpty() && searchInput != null) {
                    searchInput.setText(res.get(0));
                    doSearch();
                }
            });

    // ======================================================================
    // بدء التطبيق
    // ======================================================================
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().getDecorView().setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        prefs = getSharedPreferences("settings", MODE_PRIVATE);
        AUTHORITY = getPackageName() + ".files";
        try { String[] la = getAssets().list("lite"); LITE = la != null && java.util.Arrays.asList(la).contains("lite.json"); } catch (Exception ignored) { }
        optAdv = prefs.getBoolean("s_adv", false);
        loadExtraFonts();
        initGolden();
        fontSp = prefs.getFloat("font", FONT_DEFAULT);
        computeScale();
        applyPalette();
        loadReadingFace();
        swipe = new GestureDetector(this, new GestureDetector.SimpleOnGestureListener() {
            @Override public boolean onFling(MotionEvent e1, MotionEvent e2, float vx, float vy) {
                if (current.type != READ || !prefs.getBoolean("swipe", true) || e1 == null) return false;
                float dx = e2.getX() - e1.getX(), dy = e2.getY() - e1.getY();
                if (Math.abs(dx) < dp(90) || Math.abs(dx) < Math.abs(dy) * 1.8f || Math.abs(vx) < 700) return false;
                // كتاب عربي: السحب نحو اليمين يقلب إلى الصفحة التالية
                if (pinching || pageBody != null && pageBody.hasSelection()) return false;
                if (turnMode() != 0) return false; // في التمرير المتصل لا تقليب بالسحب
                boolean fwd = prefs.getInt("swipe_dir", 0) == 0 ? dx > 0 : dx < 0;
                turn(current, fwd ? 1 : -1);
                return true;
            }
            @Override public boolean onSingleTapConfirmed(MotionEvent e) { return pageTap(e); }
        });

        setupPinch();
        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override public void handleOnBackPressed() { goBack(); }
        });

        buildMainLayout();
        showMessage("جارٍ فتح المكتبة…\n\nالإصدار " + CrashApp.APP_VERSION);
        showPreviousCrash();
        new Thread(() -> {
            String err = null;
            try {
                LibraryDb l = new LibraryDb(this);
                l.getWritableDatabase();
                lib = l;
            } catch (Exception e) { err = String.valueOf(e.getMessage()); }
            final String error = err;
            runOnUiThread(() -> {
                if (error != null) { showMessage("تعذّر فتح المكتبة:\n" + error); return; }
                render(current);
                if (LITE) liteFirstRun();
                if (!handleIncoming(getIntent())) runDemo(getIntent());
            });
        }).start();
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        if (lib != null) handleIncoming(intent);
    }

    @Override
    public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        saveScreenState();
        computeScale();
        applyPalette();
        buildMainLayout();
        if (lib != null) render(current);
    }

    @Override
    protected void onPause() {
        super.onPause();
        saveScreenState();
    }

    @Override
    protected void onDestroy() {
        if (tts != null) { try { tts.stop(); tts.shutdown(); } catch (Exception ignored) { } tts = null; }
        super.onDestroy();
    }

    // أزرار الصوت تقلب الصفحات (اختياري)
    @Override
    public boolean dispatchKeyEvent(KeyEvent e) {
        int k = e.getKeyCode();
        if (current.type == READ && prefs.getBoolean("volkeys", false) && !ttsOn
                && (k == KeyEvent.KEYCODE_VOLUME_DOWN || k == KeyEvent.KEYCODE_VOLUME_UP)) {
            if (e.getAction() == KeyEvent.ACTION_DOWN) turn(current, k == KeyEvent.KEYCODE_VOLUME_DOWN ? 1 : -1);
            return true;
        }
        return super.dispatchKeyEvent(e);
    }

    // ======================================================================
    // وضع الاختبار الآلي (adb … --es demo "…") لالتقاط صور الشاشات على الهاتف الافتراضي
    // ======================================================================
    private void runDemo(Intent in) {
        String demo = in == null ? null : in.getStringExtra("demo");
        if (demo == null) return;
        String[] p = demo.split(",");
        try {
            switch (p[0]) {
                case "import": {
                    File dir = getExternalFilesDir("demo");
                    List<Uri> uris = new ArrayList<>();
                    File[] fs = dir == null ? null : dir.listFiles();
                    if (fs != null) {
                        java.util.Arrays.sort(fs);
                        for (File f : fs) if (f.isFile()) uris.add(Uri.fromFile(f));
                    }
                    startImport(uris, lib.pendingCat());
                    break;
                }
                case "home": render(current); break;
                case "exportdlg": exportBooks(demoBook(p[1]), -1); break;
                case "exportall": exportBooks(-1, -1); break;
                case "exporttest": new Thread(this::demoExportTest).start(); break;
                case "catsearch": { Screen s = new Screen(BOOKS); s.cat = lib.pendingCat(); navigate(s); handler.postDelayed(() -> catSearchDialog(lib.pendingCat()), 800); break; }
                case "catsearchrun": { Search s = newSearch(p[1]); s.smart = true; s.scopeCat = lib.pendingCat(); s.scopeLabel = "قسم: " + lib.catName(lib.pendingCat()); runSearchAsync(s); break; }
                case "ocrmenu": ocrMenu(); break;
                case "gsx": { prefs.edit().putBoolean("gs_own", true).apply(); gsxAuthor = p[1]; gsxCat = -1; gsxBook = ""; openXs(XS_GOLDEN, p[2], 0, null); xsMode = 0; xsLoad(true); break; }
                case "gspick": { gsMode = 1; gsQ = p[1]; gsCat = -1; pickMode = true; picked.clear(); navigate(new Screen(GS)); gsLoad(true); break; }
                case "gsbatch": {
                    final String q = p[1]; final int n = Integer.parseInt(p[2]);
                    new Thread(() -> {
                        try {
                            JSONArray a = gsData(new JSONObject(Mcp.page(GS_API + "/guest/book?page=1&filter%5Bauthor.authorname%5D=" + java.net.URLEncoder.encode(q, "UTF-8").replace("+", "%20"), null)));
                            List<BatchJob> jobs = new ArrayList<>();
                            for (int i = 0; i < a.length() && jobs.size() < n; i++) { JSONObject b = a.getJSONObject(i); jobs.add(gsJob(b.optLong("bookid"), b.optString("bookname"), "")); }
                            runOnUiThread(() -> { long c = -1; for (LibraryDb.Cat x : lib.cats()) if (x.name.equals(q)) c = x.id; if (c < 0) c = lib.addCat(q); runBatch("الشاملة الذهبية", jobs, c); });
                        } catch (Exception e) { android.util.Log.w("Maktabati", "demo: gsbatch " + e); }
                    }).start();
                    break;
                }
                case "trbatch": {
                    final int n = Integer.parseInt(p[2]);
                    new Thread(() -> {
                        try {
                            turathMeta();
                            List<BatchJob> jobs = new ArrayList<>();
                            for (TBook b : trdFilter(p[1], 1, -1, -1)) { if (b.pages < 400) jobs.add(trJob(b)); if (jobs.size() >= n) break; }
                            runOnUiThread(() -> runBatch("المكتبة الشاملة", jobs, lib.addCat("دفعة الشاملة")));
                        } catch (Exception e) { android.util.Log.w("Maktabati", "demo: trbatch " + e); }
                    }).start();
                    break;
                }
                case "books": { Screen s = new Screen(BOOKS); s.cat = Long.parseLong(p[1]); navigate(s); break; }
                case "read": { long b = demoBook(p[1]); openBook(b, p.length > 2 ? Integer.parseInt(p[2]) : -1, ""); break; }
                case "toc": { Screen s = new Screen(TOC); s.book = demoBook(p[1]); s.pno = 0; navigate(s); break; }
                case "info": { Screen s = new Screen(INFO); s.book = demoBook(p[1]); navigate(s); break; }
                case "search":
                    render(current);
                    if (searchInput != null) { searchInput.setText(p[1]); doSearch(); }
                    break;
                case "settings": navigate(new Screen(SETTINGS)); if (p.length > 1) scrollView.postDelayed(() -> scrollView.scrollTo(0, Integer.parseInt(p[1])), 500); break;
                case "cats": navigate(new Screen(CATS)); break;
                case "marks": { long b = demoBook(p[1]); lib.addMark(b, 1, "علامة تجريبية"); navigate(new Screen(MARKS)); break; }
                case "export": {
                    long b = demoBook(p[1]);
                    openBook(b, 0, "");
                    exportDialog(b, 0);
                    break;
                }
                case "exportfile": { // يكتب الملف دون مشاركة، للتحقق من الحجم
                    long b = demoBook(p[1]);
                    File f = buildExport(b, 0, -1, false, false, true, null);
                    toast("EPUB: " + f.length() + " bytes");
                    break;
                }
                case "tts": { long b = demoBook(p[1]); openBook(b, 0, ""); handler.postDelayed(() -> ttsStart(current), 800); break; }
                case "importsheet": askImport(); break;
                case "pref": prefs.edit().putInt(p[1], Integer.parseInt(p[2])).apply(); loadReadingFace(); rebuildAll(); break;
                case "prefb": prefs.edit().putBoolean(p[1], p[2].equals("1")).apply(); rebuildAll(); break;
                case "morelook": { Screen m = new Screen(MORE_LOOK); m.tab = Integer.parseInt(p[1]); navigate(m); break; }
                case "morefonts": navigate(new Screen(MORE_FONTS)); break;
                case "morepaper": navigate(new Screen(MORE_PAPER)); if (p.length > 1) scrollView.postDelayed(() -> scrollView.scrollTo(0, Integer.parseInt(p[1])), 500); break;
                case "look": { long b = demoBook(p[1]); openBook(b, Integer.parseInt(p[2]), ""); lookSheet(); break; }
                case "panel": { long b = demoBook(p[1]); openBook(b, Integer.parseInt(p[2]), ""); final int tb = Integer.parseInt(p[3]); handler.postDelayed(() -> textPanel(tb), 700); break; }
                case "style": applyGoldenStyle(Integer.parseInt(p[1])); break;
                case "oldstyle": switchToOldStyle(); rebuildAll(); break;
                case "advanced": navigate(new Screen(ADVANCED)); if (p.length > 1) scrollView.postDelayed(() -> scrollView.scrollTo(0, Integer.parseInt(p[1])), 500); break;
                case "libtab": { Screen s = new Screen(BOOKS); s.cat = -1; s.tab = Integer.parseInt(p[1]); navigate(s); break; }
                case "chrome": toggleChrome(); break;
                case "reindex": startReindex(demoBook(p[1])); break;
                case "ytjob": { long cf = ytNewFolder("تفريغات تجريبية"); ytJob(cf, p[1], p.length > 2 && p[2].equals("1"), 30); break; }
                case "ytscreen": navigate(new Screen(YT)); break;
                case "ytpaste": {
                    long cf = ytNewFolder("تفريغات ملصوقة");
                    StringBuilder raw = new StringBuilder();
                    for (int k = 0; k < 120; k++) raw.append(k / 60).append(":").append(String.format(Locale.ROOT, "%02d", k % 60)).append("\n").append("هذا سطر من التفريغ رقم ").append(k + 1).append(" فيه كلام المحاضر\n");
                    boolean[] has = {false};
                    List<com.maktabati.core.TextBook.Seg> segs = com.maktabati.core.TextBook.pasted(raw.toString(), has);
                    Book bk = com.maktabati.core.TextBook.youtube("تفريغ ملصوق للتجربة", "", "https://www.youtube.com/watch?v=ePN_n5BkXnQ", segs, new ArrayList<>(), has[0], 30, false);
                    long id = lib.insertBook(bk, cf, z -> { });
                    openBook(id, 0, "");
                    break;
                }
                case "note": { toast("لم أجد النص بعد: افتح «عرض النص» أولًا حتى تظهر الأسطر بتوقيتاتها"); break; }
                case "sources": navigate(new Screen(SOURCES)); break;
                case "esh": { eshQ = "ابن رشد"; navigate(new Screen(ESH)); eshLoad(true); break; }
                case "tahqiqai": { prefs.edit().putBoolean("ai_on", true).apply(); Ai.ensureDefault(prefs); tqText = "قال رسول الله ﷺ: «إنما الأعمال بالنيات وإنما لكل امرئ ما نوى»."; tqClaims.clear(); tqClaims.addAll(Tahqiq.extract(tqText)); navigate(new Screen(TAHQIQ)); tqStart(); break; }
                case "safq": { safQ = "فجر الإسلام"; navigate(new Screen(SAF)); safLoad(true); break; }
                case "settings2": { Screen s2 = new Screen(SETSUB); s2.cat = 0; navigate(s2); break; }
                case "modern": { applyGoldenStyle(26); long b = demoBook(p[1]); handler.postDelayed(() -> openBook(b, 2, ""), 800); break; }
                case "saf": { safCat = 1; navigate(new Screen(SAF)); safLoad(true); break; }
                case "ext": navigate(new Screen(EXT)); break;
                case "listen": openListen("[calm, warm storytelling] الحمد لله رب العالمين، والصلاة والسلام على نبينا محمد.\n[powerful orator, emphatic] أيها الناس: إن العلم حياة القلوب، ونور البصائر!\n[pause]\n[sad, sorrowful] وكم من عالم مات وبقي علمه."); break;
                case "listenhide": { prefs.edit().putBoolean("listen_hide", true).apply(); openListen(null); break; }
                case "display": { Screen m = new Screen(MORE_LOOK); m.tab = 3; navigate(m); break; }
                case "spell": { prefs.edit().putBoolean("cl_spell", true).apply(); openClean(demoSpellBook()); previewClean(current); break; }
                case "foot2": { prefs.edit().putInt("ft_mode", 0).putInt("ft_place", 1).apply(); openFoot(demoFootBook()); previewFoot(current); break; }
                case "quran": { openCheck(demoQuranBook()); break; }
                case "voice": { long b = demoBook(p[1]); openBook(b, 1, ""); handler.postDelayed(this::voiceDialog, 900); break; }
                case "pickcat": { pickCategory("إلى أي قسم؟", -1, true, cc -> { }); break; }
                case "xs": { xsSrc = XS_SHAMELA; xsQ = "إنما الأعمال بالنيات"; xsMode = 0; navigate(new Screen(XS)); xsLoad(true); break; }
                case "xsg": { openXs(XS_GOLDEN, "إنما الأعمال بالنيات", 0, null); xsLoad(true); break; }
                case "xst": { openXs(XS_TURATH, "إنما الأعمال بالنيات", 0, null); xsLoad(true); break; }
                case "xsa": { openXs(XS_ALJAM3, "إنما الأعمال بالنيات", 0, null); xsLoad(true); break; }
                case "xsk": { openXs(XS_KETAB, "رياض الصالحين", 0, null); xsMode = 0; xsLoad(true); break; }
                case "ktbook": { navigate(new Screen(EXT)); ketabBookDialog(58107, "", ""); break; }
                case "ktread": { openXp(XS_KETAB, "58107", "200", "الرياض النضرة", ""); break; }
                case "ktimp": { navigate(new Screen(SOURCES)); ketabImport(1, "الطريق المستقيم في نظم علامات الترقيم", "محمود أبو سريع", "", lib.pendingCat()); break; }
                case "xp": { openXp(XS_SHAMELA, "1681", "3", "صحيح البخاري", ""); break; }
                case "xpt": { openXp(XS_TURATH, "1681", "3", "صحيح البخاري", ""); break; }
                case "trd": { trdQ = "الأربعين النووية"; trdMode = 0; navigate(new Screen(TRD)); trdLoadMeta(); break; }
                case "trdimp": {
                    navigate(new Screen(TRD));
                    turathImport(11329, "الأربعون النووية", "النووي", "", lib.pendingCat(), "المكتبة الشاملة");
                    break;
                }
                case "iaf": { iaQ = "الحمد لله رب العالمين"; iaField = 4; iaLang = 0; navigate(new Screen(IA)); iaLoad(true); break; }
                case "iade": { iaQ = "Koran"; iaField = 1; iaLang = 1; navigate(new Screen(IA)); iaLoad(true); break; }
                case "scan": { openScan("RiyadSalihinMaher", 6, "رياض الصالحين"); break; }
                case "iabook": { navigate(new Screen(IA)); iaBook("RiyadSalihinMaher"); break; }
                case "foot": { openFoot(demoFootBook()); break; }
                case "gs": { gsQ = "رياض الصالحين"; gsMode = 0; navigate(new Screen(GS)); gsLoad(true); break; }
                case "gsa": { gsQ = "النووي"; gsMode = 1; navigate(new Screen(GS)); gsLoad(true); break; }
                case "gscat": { navigate(new Screen(GS)); gsPickCategory(); break; }
                case "gsbook": { navigate(new Screen(GS)); gsBook(1364); break; }
                case "gsimp": {
                    navigate(new Screen(GS));
                    new Thread(() -> { try { JSONObject b = new JSONObject(Mcp.page(GS_API + "/guest/book/1364", null)).getJSONObject("data");
                        runOnUiThread(() -> gsImport(b, b.optString("bookname"), "", lib.pendingCat())); } catch (Exception e) { android.util.Log.w("Maktabati", "demo gsimp " + e); } }).start();
                    break; }
                case "safauth": { navigate(new Screen(SAF)); safAuthMode = true; safLoadLetter("ع"); break; }
                case "themes": { thOpenInit = true; thOpen.clear(); thOpen.add(p.length > 1 ? p[1] : "modern"); Screen s2 = new Screen(SETSUB); s2.cat = 0; navigate(s2); break; }
                case "ia": { iaQ = "رياض الصالحين"; navigate(new Screen(IA)); iaLoad(true); break; }
                case "tahqiq": { tqStage = 0; tqText = "قال رسول الله ﷺ: «إنما الأعمال بالنيات وإنما لكل امرئ ما نوى». وقال تعالى: ﴿إن الله مع الصابرين﴾. وفي الحديث: «اطلبوا العلم ولو في الصين». وذكر ابن تيمية أن العلم نور يقذفه الله في قلب من يشاء."; navigate(new Screen(TAHQIQ)); break; }
                case "tahqiqrun": { tqText = "قال رسول الله ﷺ: «إنما الأعمال بالنيات وإنما لكل امرئ ما نوى». وقال تعالى: ﴿إن الله مع الصابرين﴾. وفي الحديث: «اطلبوا العلم ولو في الصين»."; tqClaims.clear(); tqClaims.addAll(Tahqiq.extract(tqText)); navigate(new Screen(TAHQIQ)); tqStart(); break; }
                case "aj3": { aj3Q = "رياض الصالحين"; navigate(new Screen(AJ3)); aj3Load(true); break; }
                case "aj3imp": {
                    new Thread(() -> {
                        try {
                            JSONObject r = Mcp.call(Mcp.ALJAM3, "get_book", new JSONObject().put("id", 1889));
                            runOnUiThread(() -> aj3Import(r.optJSONObject("book"), r.optJSONArray("files"), 0, lib.pendingCat()));
                        } catch (Exception e) { android.util.Log.w("Maktabati", "aj3 demo " + e); }
                    }).start();
                    break;
                }
                case "aj3read": {
                    long bid = lib.bookBySource("aljam3:1889:");
                    if (bid > 0) { openBook(bid, 19, ""); handler.postDelayed(() -> { LibraryDb.BookRow br = lib.book(bid); readerMenu(current, br); }, 1500); }
                    else android.util.Log.w("Maktabati", "aj3 demo: book not imported");
                    break;
                }
                case "ytcap": { long cf = ytNewFolder("تفريغات"); captureYt(cf, "https://www.youtube.com/watch?v=ePN_n5BkXnQ"); break; }
                case "ytcapdone": { long cf = ytNewFolder("تفريغات"); manualTranscript(cf, "https://www.youtube.com/watch?v=ePN_n5BkXnQ", "عنوان ملتقط", "0:00\nبسم الله الرحمن الرحيم\n0:05\nالحمد لله رب العالمين\n1:02:10\nوصلى الله على نبينا محمد"); break; }
                case "manualyt": { long cf = ytNewFolder("تفريغات"); manualTranscript(cf, "https://www.youtube.com/watch?v=ePN_n5BkXnQ", "عنوان الفيديو"); break; }
                case "article": {
                    final String u = p[1];
                    new Thread(() -> { try { Yt.Page pg = Yt.article(u); runOnUiThread(() -> saveArticle(pg.title, pg.text, u)); } catch (Exception e) { android.util.Log.w("Maktabati", "article", e); runOnUiThread(() -> toast("demo article: " + e)); } }).start();
                    break;
                }
                case "articles": openArticles(); break;
                case "readlast": { List<LibraryDb.BookRow> all = lib.books(-1, 1); if (!all.isEmpty()) openBook(all.get(0).id, 0, ""); break; }
                case "tocedit": editToc(demoBook(p[1])); break;
                case "editpage": editPage(demoBook(p[1]), Integer.parseInt(p[2])); break;
                case "clean": { long b = demoBook(p[1]); openClean(b); handler.postDelayed(() -> previewClean(current), 600); break; }
                case "check": openCheck(demoBook(p[1])); break;
                case "tools": { long b = demoBook(p[1]); openBook(b, 0, ""); handler.postDelayed(() -> bookTools(b, 0), 600); break; }
                case "importpage": {
                    File dir = getExternalFilesDir("demo");
                    File[] fs = dir == null ? null : dir.listFiles();
                    if (fs != null) { java.util.Arrays.sort(fs); for (File f : fs) if (f.isFile()) addPick(Uri.fromFile(f), f.getName(), f.length()); }
                    if (!picks.isEmpty()) picks.get(picks.size() - 1).on = false;
                    navigate(new Screen(IMPORT));
                    break;
                }
            }
        } catch (Exception e) {
            toast("demo: " + e);
        }
    }

    private long demoQuranBook() {
        Book bk = new Book();
        bk.title = "كتاب فيه استشهادات قرآنية (تجربة)";
        bk.author = "تجربة";
        bk.format = "txt";
        bk.addPage("", "1", "وقد قال تعالى: يا أيها الذين آمنوا اتقوا الله وكونوا مع الصادقين، وهذا أمر بالصدق.\nوقال سبحانه ﴿وقل رب زدني علما﴾ وقال: ﴿الله لا اله الا هو الحي﴾ ومنه إنما يخشى الله من عباده العلماء فاعلم.", "");
        Importer.finish(bk);
        return lib.insertBook(bk, lib.pendingCat(), z -> { });
    }

    private long demoSpellBook() {
        Book bk = new Book();
        bk.title = "كتاب محوَّل فيه أخطاء إملائية (تجربة)";
        bk.author = "تجربة";
        bk.format = "txt";
        for (int i = 1; i <= 8; i++) {
            String body = "قال الإمام في هذه المسألة إن الصلاة واجبة على كل مسلم، وهي في الكتاب والسنة، وعلى هذا اتفق العلماء. وقد ذكر الإمام أن المسألة مشهورة.\n"
                    + (i % 2 == 0 ? "قال الامام في هذة المسالة انشاء الله ان الصلاة واجبه على كل مسلم وهي فيالكتاب والسنة ، وعلي هذا اتفق العل ماء." : "والعلماء في هذه المسألة على قولين، والكتاب والسنة دليلان.");
            bk.addPage("", String.valueOf(i), body, "");
        }
        Importer.finish(bk);
        return lib.insertBook(bk, lib.pendingCat(), z -> { });
    }

    private long demoFootBook() {
        Book bk = new Book();
        bk.title = "كتاب محوَّل من وورد (تجربة الحواشي)";
        bk.author = "تجربة";
        bk.format = "txt";
        for (int i = 1; i <= 6; i++) {
            String body = i % 2 == 0
                    ? "قال رسول الله ﷺ: إنما الأعمال بالنيات (1)، وهذا أصل عظيم (2).\nوقد اتفق العلماء على ذلك.\n(1) رواه البخاري (1) ومسلم (1907).\n(2) انظر: جامع العلوم والحكم\nلابن رجب ص 10.\nثم قال المصنف رحمه الله: والنية محلها القلب (1).\nوهو قول الجمهور.\n(1) انظر: المغني لابن قدامة.\nوبعد ذلك فصل في الطهارة، الصفحة " + i + "."
                    : "الحمد لله رب العالمين، والصلاة والسلام على رسوله الأمين (1). أما بعد فهذه رسالة في آداب طالب العلم (2) جمعتها من كلام أهل العلم، وهي الصفحة " + i + ".\n"
                    + "وقد قال بعضهم: العلم صيد والكتابة قيده (3).\n"
                    + "__________\n(1) رواه مسلم في صحيحه.\n(2) انظر: جامع بيان العلم وفضله لابن عبد البر.\n(3) ينسب إلى الشافعي، ولا يصح عنه.";
            bk.addPage("", String.valueOf(i), body, "");
        }
        Importer.finish(bk);
        return lib.insertBook(bk, lib.pendingCat(), z -> { });
    }

    private long demoBook(String idx) {
        List<LibraryDb.BookRow> all = lib.books(-1, 1);
        int i = Integer.parseInt(idx);
        java.util.Collections.reverse(all); // الأقدم أولًا
        return all.isEmpty() ? -1 : all.get(Math.max(0, Math.min(all.size() - 1, i))).id;
    }

    // ======================================================================
    // التنقل
    // ======================================================================
    private void navigate(Screen next) {
        saveScreenState();
        if (ttsOn && next.type != READ) ttsStop();
        backStack.push(current);
        current = next;
        render(current);
    }

    private void goBack() {
        hideKeyboard();
        if (focusMode) { setFocusMode(false); return; }
        if (busyWork) { toast("انتظر حتى ينتهي العمل الجاري…"); return; }
        if (ttsOn) ttsStop();
        saveScreenState();
        if (!backStack.isEmpty()) {
            current = backStack.pop();
            render(current);
        } else if (current.type != HOME) {
            current = new Screen(HOME);
            render(current);
        } else {
            long now = System.currentTimeMillis();
            if (now - lastBackPress < 2000) finish();
            else { lastBackPress = now; toast("اضغط «رجوع» مرة أخرى للخروج"); }
        }
    }

    private void goHome() {
        hideKeyboard();
        if (ttsOn) ttsStop();
        saveScreenState();
        backStack.clear();
        current = new Screen(HOME);
        render(current);
    }

    private void openTab(int type) {
        if (current.type == type) return;
        navigate(new Screen(type));
    }

    private void saveScreenState() {
        if (scrollView != null) current.scrollY = scrollView.getScrollY();
        if (current.type == HOME && searchInput != null) homeQuery = searchInput.getText().toString();
    }

    private void refreshKeepingScroll() {
        saveScreenState();
        render(current);
    }

    private void rebuildAll() {
        saveScreenState();
        applyPalette();
        buildMainLayout();
        render(current);
    }

    private void render(Screen s) {
        if (lib == null) return;
        contentContainer.removeAllViews();
        stickyBar.removeAllViews();
        stickyBar.setVisibility(View.GONE);
        actionBar.removeAllViews();
        actionBar.setVisibility(View.GONE);
        actionBar.setOrientation(LinearLayout.HORIZONTAL); actionBar.setBaselineAligned(false);
        actionBar.setBackgroundColor(card);
        actionBar.setPadding(dp(8), dp(5), dp(8), dp(5));
        stickyBar.setBackgroundColor(card);
        stickyBar.setPadding(dp(8), dp(5), dp(8), dp(5));
        stickyBar.setElevation(dp(2));
        actionBar.setElevation(dp(4));
        noTapViews.clear();
        contBox = null;
        pageLabel = null;
        pageSeek = null;
        contentContainer.animate().cancel();
        contentContainer.setTranslationX(0);
        contentContainer.setAlpha(1f);
        if (s.type != READ) { chromeHidden = false; autoOn = false; handler.removeCallbacks(autoTick); }
        if (sideScroll != null) sideScroll.setVisibility(View.GONE);
        pageBody = null;
        backButton.setVisibility(s.type == HOME ? View.INVISIBLE : View.VISIBLE);
        applyContentWidth();
        scrollView.setBackground(s.type == READ ? new ColorDrawable(readBg()) : pageBackground());
        boolean keepOn = (s.type == READ && prefs.getBoolean("keep_on", true)) || ttsOn;
        if (keepOn) getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        else getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);

        View focus = null;
        switch (s.type) {
            case HOME: renderHome(); break;
            case BOOKS: renderBooks(s); break;
            case READ: focus = renderRead(s); break;
            case TOC: focus = renderToc(s); break;
            case RESULTS: renderResults(s); break;
            case SETTINGS: case ADVANCED: renderSettings(); break;
            case MORE_LOOK: renderMoreLook(s); break;
            case MORE_FONTS: renderMoreFonts(); break;
            case MORE_PAPER: renderMorePaper(s); break;
            case MARKS: renderMarks(); break;
            case INFO: renderInfo(s); break;
            case REPORT: renderReport(s); break;
            case CATS: renderCats(); break;
            case IMPORT: renderImport(); break;
            case TOCPICK: renderTocPick(s); break;
            case TOCEDIT: renderTocEdit(s); break;
            case EDITPAGE: renderEditPage(s); break;
            case CHECK: renderCheck(s); break;
            case CLEAN: renderClean(s); break;
            case REVIEW: renderReview(s); break;
            case YT: renderYt(); break;
            case SOURCES: renderSources(); break;
            case AJ3: renderAj3(); break;
            case TAHQIQ: renderTahqiq(); break;
            case RECENT: renderRecent(); break;
            case SETSUB: renderSetSub((int) current.cat); break;
            case ESH: renderEsh(); break;
            case GS: renderGs(); break;
            case IA: renderIa(); break;
            case SAF: renderSaf(); break;
            case FOOT: renderFoot(s); break;
            case LISTEN: renderListen(); break;
            case EXT: renderExt(); break;
            case XS: renderXs(); break;
            case XP: renderXp(); break;
            case TRD: renderTrd(); break;
        }
        updateNav();
        if (golden() && s.type != READ) { vectorize(contentContainer); vectorize(actionBar); }
        applyFocusChrome();
        if (s.type != READ) applyBrightness(false);
        if (importing) showImportStatus(progressMsg.isEmpty() ? "📥  جارٍ الاستيراد…" : progressMsg);
        else if (!reportUnseen) hideImportBar();
        final View focusView = focus;
        final int y = s.scrollY;
        final boolean toFocus = focusView != null && !s.focusDone;
        if (toFocus) s.focusDone = true;
        scrollView.post(() -> {
            if (toFocus) scrollView.scrollTo(0, Math.max(0, focusView.getTop() - dp(60)));
            else scrollView.scrollTo(0, y);
            updateFab();
        });
        if (s.type == READ) slideIn(); else turnDir = 0;
    }

    // عرض مريح في الشاشات العريضة: المحتوى يتوسط
    private void applyContentWidth() {
        float density = getResources().getDisplayMetrics().density;
        int widthPx = Math.round(getResources().getConfiguration().screenWidthDp * density);
        boolean wide = current.type == READ && twoUp() || current.type == BOOKS && libTwoPane();
        int maxPx = Math.round((wide ? 1500 : 820) * ui * density);
        int side = Math.max(dp(current.type == READ ? (themeDecor() ? 0 : readFrame() == 0 ? 10 : 12) : 12), (widthPx - maxPx) / 2);
        boolean flat = current.type == READ && themeDecor();
        contentContainer.setPadding(side, flat ? 0 : dp(10), side, flat ? 0 : dp(28));
    }

    // ======================================================================
    // الهيكل العام
    // ======================================================================
    private void buildMainLayout() {
        LinearLayout root = newLin();
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(page);

        LinearLayout topBar = newLin();
        topBar.setOrientation(LinearLayout.HORIZONTAL); topBar.setBaselineAligned(false);
        topBar.setBackgroundColor(topBg);
        topBar.setPadding(dp(6), dp(6), dp(6), dp(6));
        topBar.setGravity(Gravity.CENTER_VERTICAL);
        topBar.setElevation(dp(2));
        backButton = iconButton("→", topText);
        backButton.setOnClickListener(v -> goBack());
        backButton.setContentDescription("رجوع");
        topBar.addView(backButton);
        headerTitle = new TextView(this);
        size(headerTitle, 18);
        headerTitle.setTypeface(uiFace(), Typeface.BOLD);
        headerTitle.setTextColor(topText);
        headerTitle.setSingleLine(true);
        headerTitle.setEllipsize(TextUtils.TruncateAt.END);
        headerTitle.setPadding(dp(8), 0, dp(8), 0);
        headerTitle.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        topBar.addView(headerTitle);
        TextView homeIcon = iconButton("⌂", topText);
        homeIcon.setOnClickListener(v -> goHome());
        homeIcon.setContentDescription("الرئيسية");
        topBar.addView(homeIcon);
        root.addView(topBar);
        topBarView = topBar;

        importBar = new TextView(this);
        size(importBar, 13);
        importBar.setTypeface(uiFace(), Typeface.BOLD);
        importBar.setTextColor(onSoft);
        importBar.setBackgroundColor(soft);
        importBar.setPadding(dp(12), dp(7), dp(12), dp(7));
        importBar.setMaxLines(3);
        importBar.setLineSpacing(dp(2), 1f);
        importBar.setOnClickListener(v -> importBarClicked());
        importBar.setVisibility(View.GONE);
        root.addView(importBar);

        stickyBar = newLin();
        stickyBar.setOrientation(LinearLayout.HORIZONTAL); stickyBar.setBaselineAligned(false);
        stickyBar.setGravity(Gravity.CENTER_VERTICAL);
        stickyBar.setBackgroundColor(card);
        stickyBar.setPadding(dp(8), dp(5), dp(8), dp(5));
        stickyBar.setElevation(dp(2));
        stickyBar.setVisibility(View.GONE);
        root.addView(stickyBar);

        FrameLayout frame = new FrameLayout(this);
        frame.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        scrollView = new ScrollView(this);
        scrollView.setFillViewport(true);
        contentContainer = newLin();
        contentContainer.setOrientation(LinearLayout.VERTICAL);
        scrollView.addView(contentContainer, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        scrollView.setOnScrollChangeListener((v, x, y, ox, oy) -> { updateFab(); contScrolled(); });
        // الفهرس الجانبي (للتابلت) يجاور الصفحة، ولكلٍّ منهما تمريره
        LinearLayout body = newLin();
        body.setOrientation(LinearLayout.HORIZONTAL); body.setBaselineAligned(false);
        sideScroll = new ScrollView(this);
        sidePanel = newLin();
        sidePanel.setOrientation(LinearLayout.VERTICAL);
        sidePanel.setPadding(dp(6), dp(4), dp(6), dp(20));
        sideScroll.addView(sidePanel);
        sideScroll.setVisibility(View.GONE);
        sideScroll.setElevation(dp(2));
        body.addView(sideScroll, new LinearLayout.LayoutParams(dp(300 * Math.min(ui, 1.1f)), ViewGroup.LayoutParams.MATCH_PARENT));
        body.addView(scrollView, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));
        frame.addView(body, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        fab = new TextView(this);
        fab.setText("↑");
        size(fab, 20);
        fab.setTypeface(uiFace(), Typeface.BOLD);
        fab.setGravity(Gravity.CENTER);
        fab.setTextColor(onSolid);
        fab.setBackground(rippleBox(solid, solid, 26, onSolid));
        fab.setElevation(dp(6));
        fab.setVisibility(View.GONE);
        fab.setContentDescription("إلى الأعلى");
        fab.setOnClickListener(v -> scrollView.smoothScrollTo(0, 0));
        FrameLayout.LayoutParams fl = new FrameLayout.LayoutParams(dp(50), dp(50), Gravity.BOTTOM | Gravity.LEFT);
        fl.setMargins(dp(16), 0, 0, dp(16));
        frame.addView(fab, fl);

        focusExit = new TextView(this);
        focusExit.setText("⤡");
        size(focusExit, 18);
        focusExit.setGravity(Gravity.CENTER);
        focusExit.setTextColor(Color.WHITE);
        focusExit.setBackground(roundBox(Color.argb(110, 0, 0, 0), Color.TRANSPARENT, 22));
        focusExit.setContentDescription("الخروج من وضع التركيز");
        focusExit.setOnClickListener(v -> setFocusMode(false));
        focusExit.setVisibility(View.GONE);
        FrameLayout.LayoutParams fx = new FrameLayout.LayoutParams(dp(44), dp(44), Gravity.TOP | Gravity.LEFT);
        fx.setMargins(dp(10), dp(10), 0, 0);
        frame.addView(focusExit, fx);

        busy = new TextView(this);
        busy.setText("⏳  جارٍ العمل…");
        size(busy, 15);
        busy.setTypeface(uiFace(), Typeface.BOLD);
        busy.setTextColor(onSolid);
        busy.setGravity(Gravity.CENTER);
        busy.setPadding(dp(22), dp(14), dp(22), dp(14));
        busy.setBackground(roundBox(solid, solid, 24));
        busy.setElevation(dp(8));
        busy.setVisibility(View.GONE);
        busy.setLineSpacing(dp(4), 1f);
        FrameLayout.LayoutParams bl = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER);
        bl.setMargins(dp(24), 0, dp(24), 0);
        frame.addView(busy, bl);
        root.addView(frame);

        actionBar = newLin();
        actionBar.setOrientation(LinearLayout.HORIZONTAL); actionBar.setBaselineAligned(false);
        actionBar.setGravity(Gravity.CENTER_VERTICAL);
        actionBar.setBackgroundColor(card);
        actionBar.setPadding(dp(8), dp(5), dp(8), dp(5));
        actionBar.setElevation(dp(4));
        actionBar.setVisibility(View.GONE);
        root.addView(actionBar);

        LinearLayout bottomNav = newLin();
        bottomNav.setOrientation(LinearLayout.HORIZONTAL); bottomNav.setBaselineAligned(false);
        bottomNav.setBackgroundColor(golden() ? card : night ? topBg : Color.WHITE);
        bottomNav.setPadding(dp(4), dp(3), dp(4), dp(3));
        bottomNav.setElevation(dp(6));
        navItems = new TextView[]{
                navButton("⌂\nالرئيسية", v -> goHome()),
                navButton("📚\nالمكتبة", v -> { if (current.type != BOOKS) { Screen s = new Screen(BOOKS); s.cat = -1; navigate(s); } }),
                navButton("📥\nاستيراد", v -> openImportPage()),
                navButton("⭐\nالعلامات", v -> openTab(MARKS)),
                navButton("⚙\nالإعدادات", v -> openTab(SETTINGS))};
        for (TextView t : navItems) bottomNav.addView(t);
        if (LITE) navItems[2].setVisibility(View.GONE);
        if (golden()) { // أيقونات خطية مرسومة بدل الرموز
            String[] lb = {"الرئيسية", "المكتبة", "استيراد", "العلامات", "الإعدادات"};
            for (int i = 0; i < navItems.length; i++) { navItems[i].setText(lb[i]); navItems[i].setTypeface(uiFace(), Typeface.NORMAL); }
            boolean lightNav = luminance(card) > 0.5;
            bottomNav.setBackground(barBg(card, lightNav ? blend(goldColor(), card, 0.6f) : card, false));
            bottomNav.setElevation(lightNav ? 0 : dp(6));
            topBar.setBackground(barBg(topBg, luminance(topBg) > 0.5 ? blend(goldColor(), topBg, 0.55f) : topBg, true));
            topBar.setElevation(luminance(topBg) > 0.5 ? 0 : dp(2));
            backButton.setText("");
            backButton.setForeground(new android.graphics.drawable.InsetDrawable(new Vec.Icon("fwd", topText, 1.7f), dp(11)));
            homeIcon.setText("");
            homeIcon.setForeground(new android.graphics.drawable.InsetDrawable(new Vec.Icon("home", topText, 1.7f), dp(11)));
            if (readingFace != null) headerTitle.setTypeface(readingFace, Typeface.BOLD);
        }
        root.addView(bottomNav);
        bottomNavView = bottomNav;
        setContentView(root);
        systemBars(topBg, golden() ? card : night ? topBg : Color.WHITE);
    }

    /** لون شريط الحالة وشريط التنقل من ألوان السمة (لا البنفسجي الافتراضي)، وأيقوناتهما فاتحة أو داكنة بحسب الخلفية */
    private void systemBars(int top, int bottom) {
        try {
            android.view.Window w = getWindow();
            w.addFlags(android.view.WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS);
            w.clearFlags(android.view.WindowManager.LayoutParams.FLAG_TRANSLUCENT_STATUS | android.view.WindowManager.LayoutParams.FLAG_TRANSLUCENT_NAVIGATION);
            w.setStatusBarColor(top);
            w.setNavigationBarColor(bottom);
            View d = w.getDecorView();
            int f = d.getSystemUiVisibility();
            if (Build.VERSION.SDK_INT >= 23) f = luminance(top) > 0.5 ? f | View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR : f & ~View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
            if (Build.VERSION.SDK_INT >= 26) f = luminance(bottom) > 0.5 ? f | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR : f & ~View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
            d.setSystemUiVisibility(f);
        } catch (Throwable ignored) { }
    }

    private void updateNav() {
        if (navItems == null) return;
        int t = current.type;
        int tab = t == HOME ? 0 : t == BOOKS || t == INFO || t == CATS ? 1 : t == REPORT || t == IMPORT ? 2 : t == MARKS ? 3
                : t == SETTINGS || t == MORE_LOOK || t == MORE_FONTS || t == MORE_PAPER || t == ADVANCED ? 4 : -1;
        for (int i = 0; i < navItems.length; i++) navItems[i].setTextColor(i == tab ? ink : muted);
        if (golden()) {
            String[] ic = {"home", "books", "import", "bookmark", "gear"};
            int on = thDark() ? goldColor() : thAccent();
            for (int i = 0; i < navItems.length; i++) {
                Vec.Icon d = new Vec.Icon(ic[i], i == tab ? on : muted, i == tab ? 1.9f : 1.6f);
                d.setBounds(0, 0, dp(24), dp(24));
                navItems[i].setCompoundDrawables(null, d, null, null);
                navItems[i].setCompoundDrawablePadding(dp(2));
                navItems[i].setTextColor(i == tab ? on : muted);
            }
        }
    }

    private void showMessage(String msg) {
        contentContainer.removeAllViews();
        headerTitle.setText(LITE ? liteTitle : "مكتبتي الشاملة");
        backButton.setVisibility(View.INVISIBLE);
        TextView tv = text(msg, 15, muted, false);
        tv.setGravity(Gravity.CENTER);
        tv.setPadding(dp(16), dp(60), dp(16), dp(16));
        contentContainer.addView(tv);
    }

    private void setBusy(String msg) {
        busyWork = msg != null;
        if (busy == null) return;
        if (msg == null) busy.setVisibility(View.GONE);
        else { busy.setText(msg); busy.setVisibility(View.VISIBLE); }
    }

    // ======================================================================
    // الرئيسية
    // ======================================================================
    private void renderHome() {
        headerTitle.setText(LITE ? liteTitle : "مكتبتي الشاملة");
        long total = lib.bookCount();

        // البحث
        LinearLayout row = newLin();
        row.setOrientation(LinearLayout.HORIZONTAL); row.setBaselineAligned(false);
        row.setGravity(Gravity.CENTER_VERTICAL);
        searchInput = new EditText(this);
        searchInput.setHint(total == 0 ? "🔍 ابحث في كتبك بعد استيرادها…" : "🔍 ابحث في " + total + " كتابًا…");
        searchInput.setText(homeQuery);
        searchInput.setSingleLine(true);
        searchInput.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        searchInput.setOnEditorActionListener((v, a, e) -> { doSearch(); return true; });
        size(searchInput, 16);
        searchInput.setTextColor(text);
        searchInput.setHintTextColor(muted);
        searchInput.setPadding(dp(14), dp(10), dp(14), dp(10));
        searchInput.setBackground(roundBox(card, inputBorder, 14));
        row.addView(searchInput, new LinearLayout.LayoutParams(0, dp(52), 1f));
        TextView mic = button("🎤", card, inputBorder, ink, 14, 18);
        mic.setContentDescription("البحث بالصوت");
        mic.setOnClickListener(v -> startVoice());
        LinearLayout.LayoutParams ml = new LinearLayout.LayoutParams(dp(52), dp(52));
        ml.setMarginStart(dp(8));
        row.addView(mic, ml);
        contentContainer.addView(row, withBottom(matchWrap(), 8));

        LinearLayout r2 = newLin();
        r2.setOrientation(LinearLayout.HORIZONTAL); r2.setBaselineAligned(false);
        TextView go = button("🔍 بحث", solid, solid, onSolid, 14, 16);
        go.setOnClickListener(v -> doSearch());
        r2.addView(go, weighted(48, 0, 4));
        TextView scope = button(optCat < 0 ? "في: كل المكتبة ▾" : "في: " + lib.catName(optCat) + " ▾", soft, accentStroke(), onSoft, 14, 14);
        scope.setOnClickListener(v -> {
            List<String> labels = new ArrayList<>();
            List<Runnable> acts = new ArrayList<>();
            labels.add("📚 كل المكتبة");
            acts.add(() -> { optCat = -1; refreshKeepingScroll(); });
            for (LibraryDb.Cat c : lib.cats()) {
                labels.add("🗂 " + c.name + "  (" + c.count + ")");
                acts.add(() -> { optCat = c.id; refreshKeepingScroll(); });
            }
            showSheet("نطاق البحث", labels, acts);
        });
        r2.addView(scope, weighted(48, 4, 0));
        contentContainer.addView(r2, withBottom(matchWrap(), 6));

        TextView adv = text((optOpen ? "▾ " : "◂ ") + "خيارات البحث", 14, text, true);
        adv.setPadding(dp(4), dp(8), dp(4), dp(6));
        adv.setOnClickListener(v -> { optOpen = !optOpen; refreshKeepingScroll(); });
        contentContainer.addView(adv);
        if (optOpen) {
            addSwitchRow(contentContainer, "عبارة متصلة (الكلمات متتالية)", optExact, b -> optExact = b);
            addSwitchRow(contentContainer, "أي كلمة من الكلمات (لا كلها)", optAny, b -> optAny = b);
            addSwitchRow(contentContainer, "الكلمة كاملة (لا ما يبدأ بها)", optWhole, b -> optWhole = b);
            addSwitchRow(contentContainer, "في المتن فقط (دون الحواشي)", optBodyOnly, b -> optBodyOnly = b);
            addSwitchRow(contentContainer, "البحث المتقدم (عبارات وبدائل وإلزام واستبعاد)", optAdv, b -> { optAdv = b; prefs.edit().putBoolean("s_adv", b).apply(); refreshKeepingScroll(); });
            addSwitchRow(contentContainer, "إظهار سجل البحث السابق تحت مربع البحث", prefs.getBoolean("show_hist", false), b -> { prefs.edit().putBoolean("show_hist", b).apply(); refreshKeepingScroll(); });
            TextView hint = text(optAdv
                    ? "البحث المتقدم:\n• \"عبارة متصلة\" بين علامتي تنصيص\n• | أو كلمة «أو» بين بديلين: الصلاة | الزكاة\n• + قبل كلمة لإلزامها، و− قبل كلمة لاستبعادها\nمثال: \"إنما الأعمال\" +النية −الجمعة\nويتجاهل التشكيل والهمزات والتاء المربوطة."
                    : "البحث يتجاهل التشكيل والهمزات والتاء المربوطة دائمًا. ضع − قبل كلمة لاستبعادها، مثل: الصلاة −الجمعة",
                    12, muted, false);
            hint.setPadding(dp(4), dp(2), dp(4), dp(6));
            contentContainer.addView(hint);
        }
        List<String> hist = prefs.getBoolean("show_hist", false) ? history() : new ArrayList<>();
        if (!hist.isEmpty() && homeQuery.isEmpty()) {
            HorizontalScrollView hs = new HorizontalScrollView(this);
            hs.setPadding(0, dp(2), 0, dp(4));
            hs.setClipToPadding(false);
            hs.setHorizontalScrollBarEnabled(false);
            LinearLayout hl = newLin();
            hl.setOrientation(LinearLayout.HORIZONTAL); hl.setBaselineAligned(false);
            for (int i = 0; i < Math.min(8, hist.size()); i++) {
                final String q = hist.get(i);
                TextView chip = button("🕘 " + q, card, border, text, 16, 13);
                chip.setPadding(dp(12), 0, dp(12), 0);
                chip.setOnClickListener(v -> { searchInput.setText(q); doSearch(); });
                LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(36));
                cl.setMarginEnd(dp(6));
                hl.addView(chip, cl);
            }
            hs.addView(hl);
            contentContainer.addView(hs, withBottom(matchWrap(), 8));
        }

        if (total == 0) {
            LinearLayout w = cardBox();
            w.addView(titleText("أهلًا بك في مكتبتك الخاصة", 18));
            TextView t = text("استورد كتبك وستُفهرس وتُدخل في قاعدة البيانات، ثم تقرأها وتبحث فيها بسرعة:\n"
                    + "• كتب الشاملة القديمة 3.65 (bok) بفهرسها وأجزائها وصفحاتها وحواشيها\n"
                    + "• كتب EPUB بفهرسها\n• ملفات Word (docx): العناوين تصير فهرسًا والحواشي حواشي\n"
                    + "• صفحات HTML ومنها المصدَّرة من الشاملة 4\n• الملفات النصية (txt)\n• ملف zip يجمع عدة كتب\n\n"
                    + "الكتاب الذي لا فهرس له يُولَّد له فهرس من عناوينه («باب»، «فصل»، «مسألة»…).", 14, text, false);
            t.setLineSpacing(dp(4), 1f);
            t.setPadding(0, dp(6), 0, dp(10));
            w.addView(t);
            TextView imp = button("📥 استيراد كتب الآن", accent, accent, onAccent, 12, 16);
            imp.setOnClickListener(v -> askImport());
            w.addView(imp, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(50)));
            contentContainer.addView(w);
            return;
        }

        // مربعات مكتبتي: بالشكل نفسه لمربعات الأقسام
        contentContainer.addView(sectionLabel("مكتبتي"));
        int myBooks = 0, arts = 0, yts = 0;
        long artCat = -1;
        for (LibraryDb.Cat c : lib.cats()) {
            if (c.name.equals("كتبي")) myBooks = c.count;
            if (isYtFolder(c.id)) yts += c.count;
            if (c.name.equals(ARTICLES)) { arts = c.count; artCat = c.id; }
        }
        List<LibraryDb.BookRow> recentOne = lib.recent(1);
        Object[][] mt = {
                {"clock", "متابعة القراءة", recentOne.isEmpty() ? "لا قراءة بعد" : recentOne.get(0).title},
                {"books", "كتبي", (LITE ? total : myBooks) + " كتاب"},
                {"file", "مقالاتي", arts + " مقال"},
                {"play", "التفريغات", yts + " تفريغ"},
                {"sources", "مصادر الكتب", "الشاملة الرسمية وتراث والذهبية…"},
                {"search", "البحث الخارجي", "الشاملة، تراث، الجامع، الأرشيف"},
                {"speaker", "الاستماع", "مقالات ونقول بأساليب الإلقاء"},
                {"verify", "التحقيق", "تحقيق النقول عبر الخوادم"},
                {"research", "الباحث المحقِّق", "بحث وتحقيق بالذكاء الاصطناعي في المكتبات"},
                {"grid", "الأدوات", "الأدوات العربية والروابط والاستيراد"},
                {"folder", "ترتيب الأقسام", lib.cats().size() + " قسمًا"}};
        // ترتيب المربعات وإخفاؤها وأعمدتها وشكلها من «العرض والمقاسات»
        Map<String, Object[]> byKey = new HashMap<>();
        for (Object[] x : mt) byKey.put((String) x[0], x);
        List<Object[]> shown = new ArrayList<>();
        for (String k0 : homeOrder()) if (byKey.containsKey(k0) && !homeHidden().contains(k0) && (!LITE || k0.equals("clock") || k0.equals("books") || k0.equals("speaker"))) shown.add(byKey.get(k0));
        addTiles(shown, true);
        if (LITE) { renderLiteBooks(); return; }
        if (!prefs.getBoolean("hide_cat_tiles", false)) contentContainer.addView(sectionLabel("الأقسام"));
        List<LibraryDb.Cat> cats = lib.cats();
        List<Object[]> tiles = new ArrayList<>();
        tiles.add(new Object[]{"cat:-1", "📚 كل الكتب", total + " كتاب"});
        for (LibraryDb.Cat c : cats) if (c.count > 0 || !c.name.equals(LibraryDb.PENDING)) tiles.add(new Object[]{"cat:" + c.id, c.name, c.count + " كتاب"});
        if (!prefs.getBoolean("hide_cat_tiles", false)) addTiles(tiles, false);

        LinearLayout r3 = newLin();
        r3.setOrientation(LinearLayout.HORIZONTAL); r3.setBaselineAligned(false);
        TextView imp = button("📥 استيراد كتب", accent, accent, onAccent, 12, 15);
        imp.setOnClickListener(v -> askImport());
        r3.addView(imp, weighted(48, 0, 4));
        TextView mc = button("🗂 إدارة الأقسام", card, neutralBorder, text, 12, 15);
        mc.setOnClickListener(v -> navigate(new Screen(CATS)));
        r3.addView(mc, weighted(48, 4, 0));
        contentContainer.addView(r3, withTop(matchWrap(), 8));
    }

    private void homeTile(String key) {
        switch (key) {
            case "clock": navigate(new Screen(RECENT)); break;
            case "folder": navigate(new Screen(CATS)); break;
            case "books": {
                long id = -1;
                for (LibraryDb.Cat c : lib.cats()) if (c.name.equals("كتبي")) id = c.id;
                if (id < 0) id = lib.addCat("كتبي");
                Screen s = new Screen(BOOKS); s.cat = id; navigate(s);
                break;
            }
            case "file": openArticles(); break;
            case "play": navigate(new Screen(YT)); break;
            case "sources": navigate(new Screen(SOURCES)); break;
            case "search": navigate(new Screen(EXT)); break;
            case "speaker": openListen(null); break;
            case "verify": navigate(new Screen(TAHQIQ)); break;
            case "research": openResearch(null, null); break;
            default: {
                List<String> l = new ArrayList<>();
                List<Runnable> a = new ArrayList<>();
                l.add("✒ الأدوات العربية: PDF وصور إلى نص، تفريغ الصوت، التشكيل"); a.add(() -> openTools(null));
                l.add("🔗 رابط ← مقال"); a.add(this::linkDialog);
                l.add("📥 استيراد كتب"); a.add(this::openImportPage);
                l.add("🗂 إدارة الأقسام"); a.add(() -> navigate(new Screen(CATS)));
                showSheet("الأدوات", l, a);
            }
        }
    }

    private void startVoice() {
        Intent i = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ar");
        i.putExtra(RecognizerIntent.EXTRA_PROMPT, "تكلّم بكلمة البحث");
        try { voiceLauncher.launch(i); } catch (ActivityNotFoundException e) { toast("البحث بالصوت غير متوفر في هذا الهاتف"); }
    }

    private interface BoolSetter { void set(boolean b); }

    private List<String> history() {
        List<String> out = new ArrayList<>();
        for (String s : prefs.getString("history", "").split("\n")) if (!s.trim().isEmpty()) out.add(s);
        return out;
    }

    private void addHistory(String q) {
        List<String> h = history();
        h.remove(q);
        h.add(0, q);
        while (h.size() > HISTORY_MAX) h.remove(h.size() - 1);
        prefs.edit().putString("history", TextUtils.join("\n", h)).apply();
    }

    // ======================================================================
    // قائمة الكتب
    // ======================================================================
    private static final String[] SORTS = {"العنوان", "الأحدث إضافة", "آخر ما قُرئ"};

    private void renderBooks(Screen sc) {
        String title = sc.cat < 0 ? "كل الكتب" : lib.catName(sc.cat);
        headerTitle.setText(title);
        if (libTwoPane()) booksTwoPane(sc); else renderBooksBody(sc);
    }

    private void renderBooksBody(Screen sc) {
        if (sc.cat >= 0 && lib.catName(sc.cat).equals(ARTICLES)) {
            LinearLayout r = newLin();
            r.setOrientation(LinearLayout.HORIZONTAL); r.setBaselineAligned(false);
            TextView a = button("＋ لصق مقال", solid, solid, onSolid, 12, 14);
            a.setOnClickListener(v -> addArticleDialog("", "", null));
            TextView l = button("＋ من رابط", card, neutralBorder, text, 12, 14);
            l.setOnClickListener(v -> linkDialog());
            r.addView(a, weighted(44, 0, 4));
            r.addView(l, weighted(44, 4, 0));
            contentContainer.addView(r, withBottom(matchWrap(), 10));
        } else if (sc.cat >= 0 && isYtFolder(sc.cat)) {
            LinearLayout r = newLin();
            r.setOrientation(LinearLayout.HORIZONTAL); r.setBaselineAligned(false);
            TextView a = button("＋ روابط يوتيوب", solid, solid, onSolid, 12, 14);
            a.setOnClickListener(v -> addLinksDialog(sc.cat));
            TextView m = button("✍ لصق تفريغ بنفسي", card, neutralBorder, text, 12, 14);
            m.setOnClickListener(v -> manualTranscript(sc.cat, "", ""));
            r.addView(a, weighted(44, 0, 4));
            r.addView(m, weighted(44, 4, 0));
            contentContainer.addView(r, withBottom(matchWrap(), 10));
        }
        if (sc.cat >= 0 || lib.bookCount() > 0) {
            LinearLayout tr = newLin();
            tr.setOrientation(LinearLayout.HORIZONTAL); tr.setBaselineAligned(false);
            if (sc.cat >= 0) {
                TextView cs = button("🔍 بحث متقدم في كتبه", card, neutralBorder, ink, 12, 13.5f);
                cs.setOnClickListener(v -> catSearchDialog(sc.cat));
                tr.addView(cs, weighted(42, 0, 3));
            }
            TextView ex = button(sc.cat >= 0 ? "⬆ تصدير كتبه" : "⬆ تصدير كتب…", card, neutralBorder, ink, 12, 13.5f);
            ex.setOnClickListener(v -> exportBooks(-1, sc.cat));
            tr.addView(ex, weighted(42, sc.cat >= 0 ? 3 : 0, 0));
            contentContainer.addView(tr, withBottom(matchWrap(), 10));
        }
        final LinearLayout listBox = newLin();
        listBox.setOrientation(LinearLayout.VERTICAL);
        EditText filter = new EditText(this);
        filter.setHint("تصفية بالعنوان أو المؤلف…");
        filter.setText(sc.filter);
        filter.setSingleLine(true);
        size(filter, 15);
        filter.setTextColor(text);
        filter.setHintTextColor(muted);
        filter.setPadding(dp(12), dp(8), dp(12), dp(8));
        filter.setBackground(roundBox(card, inputBorder, 12));
        filter.addTextChangedListener(watcher(s -> {
            sc.filter = s;
            sc.page = 0;
            handler.removeCallbacksAndMessages("filter");
            handler.postAtTime(() -> fillBooks(listBox, sc), "filter", android.os.SystemClock.uptimeMillis() + 250);
        }));
        if (golden()) {
            filter.setHint("ابحث في الكتب بالعنوان أو المؤلف…");
            filter.setBackground(roundBox(inputBg, inputBorder, 22));
            filter.setPadding(dp(14), dp(8), dp(14), dp(8));
            Vec.Icon si = new Vec.Icon("search", muted, 1.7f);
            si.setBounds(0, 0, dp(20), dp(20));
            filter.setCompoundDrawablesRelative(si, null, null, null);
            filter.setCompoundDrawablePadding(dp(8));
            contentContainer.addView(filter, withBottom(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(46)), 10));
            contentContainer.addView(libraryChips(sc), withBottom(matchWrap(), 12));
        } else {
            contentContainer.addView(filter, withBottom(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(46)), 8));
            contentContainer.addView(segmented(SORTS, sc.sort, i -> { sc.sort = i; sc.page = 0; refreshKeepingScroll(); }), withBottom(matchWrap(), 8));
            contentContainer.addView(segmented(new String[]{"▦ أغلفة", "📚 رفوف", "☰ قائمة"}, libView(),
                    i -> { prefs.edit().putInt("lib_view", i).apply(); refreshKeepingScroll(); }), withBottom(matchWrap(), 10));
        }
        contentContainer.addView(listBox);
        fillBooks(listBox, sc);
    }

    /** أزرار المكتبة: الكل، آخر ما قُرئ، الأحدث، المفضلة — وزر العرض والترتيب */
    private View libraryChips(Screen sc) {
        LinearLayout row = newLin();
        row.setOrientation(LinearLayout.HORIZONTAL); row.setBaselineAligned(false);
        row.setGravity(Gravity.CENTER_VERTICAL);
        String[] l = {"الكل", "آخر ما قُرئ", "الأحدث", "المفضلة"};
        int acc = thAccent();
        for (int i = 0; i < l.length; i++) {
            final int k = i;
            boolean on = sc.tab == i;
            TextView t = text(l[i], 13.5f, on ? onAccent : text, on);
            t.setGravity(Gravity.CENTER);
            t.setPadding(dp(12), 0, dp(12), 0);
            t.setBackground(rippleBox(on ? acc : card, on ? acc : neutralBorder, 18, ink));
            t.setOnClickListener(v -> { sc.tab = k; sc.page = 0; refreshKeepingScroll(); });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(36));
            lp.setMarginEnd(dp(6));
            row.addView(t, lp);
        }
        View sp = new View(this);
        row.addView(sp, new LinearLayout.LayoutParams(0, 1, 1f));
        row.addView(iconView("filter", ink, 40, 9, "طريقة العرض والترتيب", v -> {
            List<String> ls = new ArrayList<>();
            List<Runnable> a = new ArrayList<>();
            String[] views = {"أغلفة", "رفوف", "قائمة"};
            for (int i = 0; i < views.length; i++) {
                final int k = i;
                ls.add((libView() == i ? "✓ " : "   ") + "العرض: " + views[i]);
                a.add(() -> { prefs.edit().putInt("lib_view", k).apply(); refreshKeepingScroll(); });
            }
            for (int i = 0; i < SORTS.length; i++) {
                final int k = i;
                ls.add((sc.sort == i && sc.tab == 0 ? "✓ " : "   ") + "الترتيب: " + SORTS[i]);
                a.add(() -> { sc.sort = k; sc.tab = 0; sc.page = 0; refreshKeepingScroll(); });
            }
            ls.add("🗂 الأقسام");
            a.add(() -> navigate(new Screen(CATS)));
            showSheet("العرض والترتيب", ls, a);
        }));
        return row;
    }

    /** شريط الفهرس السفلي في السمات: الوضع الليلي، الإعدادات، العلامات، الفهرس */
    private void tocChipsBar(Screen sc, LibraryDb.BookRow b) {
        String[] t = T();
        int bar = c(t[6]), ic = c(t[7]), chipBg = c(t[8]);
        boolean lightBar = luminance(bar) > 0.5;
        actionBar.setVisibility(View.VISIBLE);
        actionBar.setBackground(barBg(bar, lightBar ? blend(goldColor(), bar, 0.55f) : bar, false));
        actionBar.setElevation(lightBar ? 0 : dp(3));
        actionBar.setPadding(dp(10), dp(8), dp(10), dp(8));
        String[][] items = {{night ? "sun" : "moon", night ? "الوضع النهاري" : "الوضع الليلي"}, {"gear", "الإعدادات"}, {"bookmark", "العلامات"}, {"list", "الفهرس"}};
        for (int i = 0; i < items.length; i++) {
            final String key = items[i][0];
            boolean on = key.equals("list");
            TextView ch = chip(items[i][1], key, on ? (lightBar ? thAccent() : goldColor()) : ic, chipBg, on ? (lightBar ? thAccent() : goldColor()) : Color.TRANSPARENT, items.length);
            ch.setOnClickListener(v -> {
                switch (key) {
                    case "gear": navigate(new Screen(SETTINGS)); break;
                    case "bookmark": navigate(new Screen(MARKS)); break;
                    case "moon": case "sun": prefs.edit().putInt("night", night ? 2 : 1).apply(); rebuildAll(); break;
                    default: break;
                }
            });
            actionBar.addView(ch, weighted(narrowBar() ? 54 : 40, i == 0 ? 0 : 3, i == items.length - 1 ? 0 : 3));
        }
    }

    private boolean narrowBar() { return getResources().getConfiguration().screenWidthDp < 440; }

    /** زر سفلي: في الهاتف الأيقونة فوق الاسم، وفي الشاشات العريضة بجانبه */
    private TextView chip(String label, String icon, int color, int bg, int stroke, int count) {
        TextView ch = text(label, narrowBar() ? 11.5f : 13, color, false);
        ch.setSingleLine(true);
        ch.setEllipsize(TextUtils.TruncateAt.END);
        ch.setGravity(Gravity.CENTER);
        if (narrowBar()) {
            Vec.Icon d = new Vec.Icon(icon, color, 1.7f);
            d.setBounds(0, 0, dp(21), dp(21));
            ch.setCompoundDrawables(null, d, null, null);
            ch.setCompoundDrawablePadding(dp(1));
            ch.setPadding(dp(2), dp(5), dp(2), dp(3));
        } else {
            ch.setText(withIcon(icon, label));
            ch.setPadding(dp(6), 0, dp(6), 0);
        }
        ch.setBackground(rippleBox(bg, stroke == Color.TRANSPARENT ? bg : stroke, golden() ? thRadius() : 12, color));
        return ch;
    }

    private boolean isFav(long id) { return prefs.getStringSet("favs", new HashSet<>()).contains(String.valueOf(id)); }

    private void toggleFav(long id) {
        Set<String> f = new HashSet<>(prefs.getStringSet("favs", new HashSet<>()));
        String k = String.valueOf(id);
        if (!f.remove(k)) f.add(k);
        prefs.edit().putStringSet("favs", f).apply();
    }

    private interface StrSetter { void set(String s); }

    private TextWatcher watcher(StrSetter setter) {
        return new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            public void onTextChanged(CharSequence s, int a, int b, int c) { }
            public void afterTextChanged(Editable e) { setter.set(e.toString()); }
        };
    }

    private void fillBooks(LinearLayout box, Screen sc) {
        box.removeAllViews();
        int chip = golden() ? sc.tab : 0; // 0 الكل، 1 آخر ما قُرئ، 2 الأحدث، 3 المفضلة
        int sort = golden() ? (chip == 1 ? 2 : chip == 2 ? 1 : sc.sort) : sc.sort;
        List<LibraryDb.BookRow> all = lib.books(sc.cat, sort);
        List<LibraryDb.BookRow> shown = new ArrayList<>();
        String f = Arabic.indexForm(sc.filter);
        Set<String> favs = prefs.getStringSet("favs", new HashSet<>());
        for (LibraryDb.BookRow b : all) {
            if (chip == 1 && b.lastOpen <= 0) continue;
            if (chip == 3 && !favs.contains(String.valueOf(b.id))) continue;
            if (f.isEmpty() || Arabic.indexForm(b.title + " " + b.author).contains(f)) shown.add(b);
        }
        TextView cnt = text(shown.size() + " كتاب" + (f.isEmpty() ? "" : " (من " + all.size() + ")"), 13, muted, false);
        cnt.setPadding(dp(4), 0, dp(4), dp(6));
        box.addView(cnt);
        if (chip == 3 && shown.isEmpty() && f.isEmpty()) {
            TextView e = text("لا كتب في المفضلة بعد. اضغط مطوّلًا على كتاب ثم «إضافة إلى المفضلة».", 14, muted, false);
            e.setGravity(Gravity.CENTER);
            e.setPadding(dp(10), dp(30), dp(10), dp(14));
            box.addView(e);
            return;
        }
        if (all.isEmpty()) {
            TextView e = text("لا توجد كتب في هذا القسم بعد.", 15, muted, false);
            e.setGravity(Gravity.CENTER);
            e.setPadding(0, dp(30), 0, dp(14));
            box.addView(e);
            TextView imp = button("📥 استيراد كتب إلى هذا القسم", accent, accent, onAccent, 12, 15);
            imp.setOnClickListener(v -> { pendingCat = sc.cat < 0 ? lib.pendingCat() : sc.cat; pickFiles(); });
            box.addView(imp, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(48)));
            return;
        }
        int pages = Math.max(1, (shown.size() + BOOKS_PAGE - 1) / BOOKS_PAGE);
        int pg = Math.min(sc.page, pages - 1);
        List<LibraryDb.BookRow> part = shown.subList(pg * BOOKS_PAGE, Math.min(shown.size(), (pg + 1) * BOOKS_PAGE));
        int lv = libView();
        if (lv == 2) for (LibraryDb.BookRow r : part) box.addView(bookRowView(r));
        else booksGrid(box, part, lv == 1);
        if (pages > 1) box.addView(pager(pages, pg, p -> { sc.page = p; sc.scrollY = 0; refreshKeepingScroll(); }));
    }

    private View pager(int pages, int pg, IntPick onPick) {
        LinearLayout row = newLin();
        row.setOrientation(LinearLayout.HORIZONTAL); row.setBaselineAligned(false);
        row.setGravity(Gravity.CENTER_VERTICAL);
        TextView prev = button("→ السابق", card, neutralBorder, pg > 0 ? text : muted, 10, 14);
        prev.setOnClickListener(v -> { if (pg > 0) onPick.pick(pg - 1); });
        TextView mid = text((pg + 1) + " من " + pages, 14, muted, true);
        mid.setGravity(Gravity.CENTER);
        TextView next = button("التالي ←", card, neutralBorder, pg < pages - 1 ? text : muted, 10, 14);
        next.setOnClickListener(v -> { if (pg < pages - 1) onPick.pick(pg + 1); });
        row.addView(prev, weighted(42, 0, 4));
        row.addView(mid, weighted(42, 4, 4));
        row.addView(next, weighted(42, 4, 0));
        LinearLayout.LayoutParams lp = withTop(matchWrap(), 10);
        row.setLayoutParams(lp);
        return row;
    }

    private static String fmtLabel(String f) {
        if (f == null) return "";
        switch (f) {
            case "bok": return "الشاملة 3";
            case "epub": return "EPUB";
            case "docx": return "Word";
            case "html": return "HTML";
            case "txt": return "نص";
            default: return f;
        }
    }

    private static String tocLabel(String k) {
        if ("original".equals(k)) return "فهرس الكتاب الأصلي";
        if ("headings".equals(k)) return "فهرس من عناوين الكتاب";
        if ("edited".equals(k)) return "فهرس عدّلتَه بيدك";
        if ("none".equals(k)) return "بلا فهرس";
        return "فهرس ولّده البرنامج";
    }

    private View bookRowView(LibraryDb.BookRow b) {
        LinearLayout row = newLin();
        row.setOrientation(LinearLayout.HORIZONTAL); row.setBaselineAligned(false);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setBackground(surface(12, true));
        row.setPadding(dp(12), dp(10), dp(6), dp(10));
        if (golden()) {
            CoverView cv = new CoverView(b);
            LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(dp(44), ViewGroup.LayoutParams.WRAP_CONTENT);
            cl.setMarginEnd(dp(12));
            row.addView(cv, cl);
        }
        LinearLayout txt = newLin();
        txt.setOrientation(LinearLayout.VERTICAL);
        TextView t = titleText(b.title, 16);
        t.setMaxLines(2);
        t.setEllipsize(TextUtils.TruncateAt.END);
        txt.addView(t);
        String sub = (b.author.isEmpty() ? "" : b.author + "  •  ") + b.pages + " صفحة  •  " + fmtLabel(b.fmt)
                + (b.lastOpen > 0 ? "  •  وصلتَ إلى ص " + (b.lastPg + 1) : "");
        TextView s = text(sub, 12.5f, muted, false);
        s.setMaxLines(2);
        txt.addView(s);
        row.addView(txt, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView more = iconButton("⋮", muted);
        more.setContentDescription("خيارات الكتاب");
        more.setOnClickListener(v -> bookMenu(b.id));
        row.addView(more);
        row.setOnClickListener(v -> openBook(b.id, -1, ""));
        row.setOnLongClickListener(v -> { bookMenu(b.id); return true; });
        LinearLayout.LayoutParams lp = matchWrap();
        lp.bottomMargin = dp(design == 1 ? 0 : 7);
        row.setLayoutParams(lp);
        return row;
    }

    private void bookMenu(long id) {
        LibraryDb.BookRow b = lib.book(id);
        if (b == null) return;
        List<String> labels = new ArrayList<>();
        List<Runnable> acts = new ArrayList<>();
        labels.add("📖 فتح الكتاب"); acts.add(() -> openBook(id, -1, ""));
        labels.add("☰ الفهرس"); acts.add(() -> { Screen s = new Screen(TOC); s.book = id; s.pno = b.lastPg; navigate(s); });
        labels.add("ℹ️ بطاقة الكتاب"); acts.add(() -> { Screen s = new Screen(INFO); s.book = id; navigate(s); });
        labels.add(isFav(id) ? "💔 إزالة من المفضلة" : "❤ إضافة إلى المفضلة"); acts.add(() -> { toggleFav(id); refreshKeepingScroll(); });
        labels.add("🔍 بحث في هذا الكتاب"); acts.add(() -> searchInBook(id));
        labels.add("🎧 إرسال إلى ElevenReader"); acts.add(() -> exportDialog(id, b.lastPg));
        labels.add("⬆ تصدير: الشاملة 3.65، Word، EPUB، نص"); acts.add(() -> exportBooks(id, -1));
        labels.add("🗂 نقل إلى قسم آخر"); acts.add(() -> moveDialog(id));
        labels.add("✎ تعديل العنوان والمؤلف"); acts.add(() -> renameDialog(id));
        labels.add("🛠 أدوات الكتاب: تحرير، فهرسة، تنظيف، فرز…"); acts.add(() -> bookTools(id, b.lastPg));
        labels.add("🗑 حذف الكتاب"); acts.add(() -> confirmDelete("حذف الكتاب", "سيُحذف «" + b.title + "» وفهرسه وعلاماته من المكتبة. الملف الأصلي في هاتفك لا يُمس.",
                "حذف", () -> { lib.deleteBook(id); coverFile(id).delete(); coverCache.remove(id); toast("حُذف الكتاب"); refreshKeepingScroll(); }));
        showSheet(b.title, labels, acts);
    }

    private void moveDialog(long id) {
        List<String> labels = new ArrayList<>();
        List<Runnable> acts = new ArrayList<>();
        for (LibraryDb.Cat c : lib.cats()) {
            labels.add("🗂 " + c.name);
            acts.add(() -> { lib.moveBook(id, c.id); toast("نُقل إلى «" + c.name + "»"); refreshKeepingScroll(); });
        }
        labels.add("➕ قسم جديد…");
        acts.add(() -> inputDialog("قسم جديد", "اسم القسم", "", name -> {
            long c = lib.addCat(name);
            lib.moveBook(id, c);
            toast("نُقل إلى «" + name + "»");
            refreshKeepingScroll();
        }));
        showSheet("نقل إلى قسم", labels, acts);
    }

    private void renameDialog(long id) {
        LibraryDb.BookRow b = lib.book(id);
        if (b == null) return;
        LinearLayout v = dialogBox("تعديل بيانات الكتاب");
        EditText t = dialogInput("العنوان", b.title);
        EditText a = dialogInput("المؤلف", b.author);
        v.addView(t, withBottom(matchWrap(), 8));
        v.addView(a, withBottom(matchWrap(), 12));
        AlertDialog dlg = new AlertDialog.Builder(this).setView(v).create();
        TextView ok = button("حفظ", solid, solid, onSolid, 10, 15);
        ok.setOnClickListener(x -> {
            String nt = t.getText().toString().trim();
            if (nt.isEmpty()) { toast("العنوان لا يكون فارغًا"); return; }
            lib.renameBook(id, nt, a.getText().toString().trim());
            dlg.dismiss();
            refreshKeepingScroll();
        });
        v.addView(ok, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(46)));
        showDialog(dlg);
    }

    private EditText dialogInput(String hint, String val) {
        EditText e = new EditText(this);
        e.setHint(hint);
        e.setText(val);
        size(e, 15);
        e.setTextColor(text);
        e.setHintTextColor(muted);
        e.setPadding(dp(12), dp(8), dp(12), dp(8));
        e.setBackground(roundBox(inputBg, inputBorder, 10));
        return e;
    }

    private void inputDialog(String title, String hint, String val, StrSetter onOk) {
        LinearLayout v = dialogBox(title);
        EditText e = dialogInput(hint, val);
        v.addView(e, withBottom(matchWrap(), 12));
        AlertDialog dlg = new AlertDialog.Builder(this).setView(v).create();
        TextView ok = button("حفظ", solid, solid, onSolid, 10, 15);
        ok.setOnClickListener(x -> {
            String s = e.getText().toString().trim();
            if (s.isEmpty()) return;
            dlg.dismiss();
            onOk.set(s);
        });
        v.addView(ok, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(46)));
        showDialog(dlg);
    }

    // ======================================================================
    // بطاقة الكتاب
    // ======================================================================
    private void renderInfo(Screen sc) {
        LibraryDb.BookRow b = lib.book(sc.book);
        if (b == null) { goBack(); return; }
        headerTitle.setText("بطاقة الكتاب");
        LinearLayout c = cardBox();
        TextView t = titleText(b.title, 20);
        t.setTextIsSelectable(true);
        c.addView(t);
        if (!b.author.isEmpty()) c.addView(text(b.author, 15, muted, false));
        String stats = "القسم: " + lib.catName(b.cat) + "\nعدد الصفحات: " + b.pages + "\nالفهرس: " + b.tocCount + " عنوانًا — " + tocLabel(b.tocKind)
                + "\nالصيغة: " + fmtLabel(b.fmt) + (b.src == null || b.src.isEmpty() ? "" : "\nالملف: " + b.src)
                + (b.lastOpen > 0 ? "\nآخر قراءة: الصفحة " + (b.lastPg + 1) : "");
        TextView st = text(stats, 14, text, false);
        st.setLineSpacing(dp(4), 1f);
        st.setPadding(0, dp(10), 0, dp(10));
        c.addView(st);
        if (!b.info.isEmpty()) {
            c.addView(divider(), dividerLp());
            TextView inf = readingText(b.info, Math.min(fontSp, 19));
            inf.setTextIsSelectable(true);
            c.addView(inf);
        }
        contentContainer.addView(c);
        String[][] acts = {{"📖 فتح الكتاب", "0"}, {"☰ الفهرس", "1"}, {"🔍 بحث في الكتاب", "2"}, {"🎧 إرسال إلى ElevenReader", "3"},
                {"🗂 نقل إلى قسم", "4"}, {"✎ تعديل العنوان", "5"}, {"🗑 حذف الكتاب", "6"}};
        for (String[] a : acts) {
            boolean main = a[1].equals("0");
            TextView btn = button(a[0], main ? solid : card, main ? solid : neutralBorder, main ? onSolid : text, 12, 15);
            btn.setOnClickListener(v -> {
                switch (a[1]) {
                    case "0": openBook(b.id, -1, ""); break;
                    case "1": { Screen s = new Screen(TOC); s.book = b.id; s.pno = b.lastPg; navigate(s); break; }
                    case "2": searchInBook(b.id); break;
                    case "3": exportDialog(b.id, b.lastPg); break;
                    case "4": moveDialog(b.id); break;
                    case "5": renameDialog(b.id); break;
                    case "6": confirmDelete("حذف الكتاب", "سيُحذف «" + b.title + "» من المكتبة.", "حذف",
                            () -> { lib.deleteBook(b.id); toast("حُذف الكتاب"); goBack(); }); break;
                }
            });
            contentContainer.addView(btn, withBottom(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(46)), 7));
        }
    }

    // ======================================================================
    // القارئ
    // ======================================================================
    private long tocBook = -1;
    private List<Book.Toc> tocCache = new ArrayList<>();

    private List<Book.Toc> tocOf(long book) {
        if (book != tocBook) { tocCache = lib.toc(book); tocBook = book; }
        return tocCache;
    }

    /** آخر عنوان في الفهرس يبدأ قبل هذه الصفحة أو فيها */
    private int tocIndexAt(List<Book.Toc> toc, int pno) {
        int lo = 0, hi = toc.size() - 1, ans = -1;
        while (lo <= hi) {
            int mid = (lo + hi) >>> 1;
            if (toc.get(mid).page <= pno) { ans = mid; lo = mid + 1; } else hi = mid - 1;
        }
        return ans;
    }

    private void openBook(long id, int pno, String highlight) {
        LibraryDb.BookRow b = lib.book(id);
        if (b == null) { toast("الكتاب غير موجود"); return; }
        Screen s = new Screen(READ);
        s.book = id;
        s.pno = pno < 0 ? b.lastPg : pno;
        s.highlight = highlight == null ? "" : highlight;
        navigate(s);
    }

    // ======================================================================
    // مظهر صفحة القراءة: أوراق مريحة للعين، ملمس الورق، الإطار، الألوان الخاصة
    // ======================================================================
    // {الاسم، الخلفية، الخط، العناوين، الملمس، ليلي؟}  الملمس: 0 بلا، 1 حبيبات، 2 ألياف، 3 ورق قديم، 4 مسطَّر، 5 كتّان
    private static final String[][] RTHEMES = {
            {"أبيض ناصع", "#FFFFFF", "#1C1B19", "#7A5A1E", "0", "0"},
            {"ورق أبيض طبيعي", "#FBFAF6", "#22201C", "#7A5A1E", "1", "0"},
            {"عاجي", "#FBF6E9", "#2A2620", "#7A5A1E", "1", "0"},
            {"كريمي", "#F8F0DC", "#2B261D", "#8A5A12", "1", "0"},
            {"ورق الكتب الصفراء", "#F3E6C3", "#2B2416", "#6B3F0E", "2", "0"},
            {"ورق قديم", "#F1E2C2", "#3A2C17", "#7A3E12", "3", "0"},
            {"سيبيا", "#EEDDBB", "#3B2F1E", "#6E3A10", "3", "0"},
            {"رَقّ المخطوطات", "#E8D3A8", "#33240F", "#7A2E0E", "3", "0"},
            {"قمحي", "#F2E3C4", "#2E2617", "#7A4A12", "2", "0"},
            {"رملي", "#EEE5D1", "#2C2A24", "#6A4A1A", "1", "0"},
            {"ورق معاد تدويره", "#E8E3D6", "#26251F", "#5C4A2A", "2", "0"},
            {"كتّان", "#F2EDE2", "#24221E", "#6B4E22", "5", "0"},
            {"ورق مسطَّر", "#FAF7EE", "#22201C", "#7A5A1E", "4", "0"},
            {"رمادي هادئ", "#ECEEF0", "#1F2326", "#3D4F5C", "1", "0"},
            {"أخضر النعناع", "#E6F2E8", "#1D2A21", "#1E6B45", "1", "0"},
            {"أخضر الزيتون الفاتح", "#E7EBD8", "#24291C", "#4A5A1E", "1", "0"},
            {"أخضر مريح للعين", "#CCE8CF", "#1A2A1C", "#1E5A35", "0", "0"},
            {"أزرق سماوي هادئ", "#E6EEF6", "#1C2430", "#24507A", "1", "0"},
            {"لافندر", "#ECE8F4", "#25212F", "#5A3E8A", "1", "0"},
            {"وردي باهت", "#F6EAEA", "#2E2222", "#8A3A3A", "1", "0"},
            {"خوخي", "#FAEBDD", "#2E241B", "#8A4A1E", "1", "0"},
            {"ليلي رمادي", "#1E1F22", "#D8D4CC", "#D9B66A", "1", "1"},
            {"ليلي دافئ", "#211B14", "#E3D3B2", "#E0A955", "1", "1"},
            {"ليلي سيبيا", "#2A2118", "#E2D1AE", "#E0A955", "3", "1"},
            {"حبر أسود (للشاشات الداكنة)", "#000000", "#C9C5BC", "#C9A052", "0", "1"},
            {"كحلي ليلي", "#13202E", "#D2DAE3", "#8FB8E0", "1", "1"},
            {"أخضر ليلي", "#13201A", "#CFE0D4", "#7FD1A4", "1", "1"},
            {"بني القهوة", "#2B211C", "#E6D8C6", "#D9A066", "2", "1"},
            {"أرجواني ليلي", "#1F1A2B", "#DCD5EA", "#B89BE6", "1", "1"},
            // أوراق الأنماط المذهّبة
            {"ورق كلاسيكي دافئ", "#F5ECD7", "#2B2416", "#7A4E12", "1", "0"},
            {"عاجي أندلسي", "#F6EFDF", "#1F2A24", "#0F5C4A", "1", "0"},
            {"زعفراني", "#F7E6C4", "#3A2610", "#9A4E0E", "2", "0"},
            {"ملكي داكن", "#1A1712", "#E8DCC0", "#D9B25F", "1", "1"},
            {"رَقّ عتيق", "#EAD6AA", "#33240F", "#7A2E0E", "3", "0"},
            // أوراق السمات الجاهزة (34–38)
            {"الورق الدافئ", "#F6EEDC", "#2B2117", "#4A3418", "1", "0"},
            {"عاجي أندلسي", "#F8F2E3", "#1F2A24", "#1E6B45", "1", "0"},
            {"ورق زعفراني", "#FCF2DE", "#2B1E10", "#B5600E", "1", "0"},
            {"أسود ملكي", "#141312", "#D8C391", "#E0B865", "0", "1"},
            {"رَقّ عتيق مزخرف", "#EBD7AB", "#33240F", "#6B3A12", "3", "0"},
            {"عاجي زمردي", "#F4EEDC", "#1F2A24", "#0E5C46", "1", "0"},
            {"ورق عنّابي", "#FAF1E4", "#2E1E1A", "#7A2235", "1", "0"},
            {"ورق كحلي", "#F5F2EA", "#1C2430", "#1F3A6B", "1", "0"},
            {"ورق فيروزي", "#F2F4EE", "#1D2A2A", "#0E5A60", "1", "0"},
            {"ورق القهوة", "#F3E7D3", "#2E2117", "#6B4226", "2", "0"},
            // أوراق السمات العصرية على طراز تطبيقات القراءة العالمية (44–53)
            {"أبيض أصلي", "#FFFFFF", "#121212", "#1A1A1A", "0", "0"},
            {"رمادي هادئ للقراءة", "#4A4A4C", "#E4E4E4", "#F2F2F2", "0", "1"},
            {"ورقي ناعم", "#F4F1EA", "#26231E", "#3C352B", "1", "0"},
            {"عريض واضح", "#FFFFFF", "#000000", "#000000", "0", "0"},
            {"دافئ مريح", "#F8EED9", "#3E3226", "#5E4630", "0", "0"},
            {"تركيز دافئ", "#FFF8EC", "#262019", "#8A5A12", "0", "0"},
            {"سيبيا القارئ", "#F4ECD8", "#5B4636", "#5B4636", "0", "0"},
            {"أخضر القارئ", "#CDE6C9", "#1E2A1E", "#2E5A2E", "0", "0"},
            {"أسود كامل (OLED)", "#000000", "#BDBDBD", "#E0E0E0", "0", "1"},
            {"حبر إلكتروني", "#F0F0EC", "#1A1A1A", "#1A1A1A", "4", "0"},
    };
    private static final String[] TEXTURES = {"بلا ملمس", "حبيبات ناعمة", "ألياف الورق", "ورق قديم", "مسطَّر", "كتّان"};
    private static final String[] FRAMES = {"بلا إطار", "ورقة على مكتب", "خط رفيع", "خط مزدوج", "إطار المخطوطات", "إطار ذهبي", "زخرفة مذهّبة"};
    private static final String[] MARGINS = {"ضيقة", "متوسطة", "واسعة"};
    private static final int MORE_PAPER = 13, ADVANCED = 14;

    private String modeKey(String k) { return k + (night ? "_n" : "_d"); }

    private String[] rtheme() {
        int def = night ? 21 : 2;
        int i = prefs.getInt(night ? "rtheme_n" : "rtheme_d", def);
        if (i < 0 || i >= RTHEMES.length) i = def;
        return RTHEMES[i];
    }

    private int custom(String k, int def) { int v = prefs.getInt(modeKey(k), 0); return v != 0 ? v : def; }
    private int readBg() { return custom("c_bg", c(rtheme()[1])); }
    private int readInk() { return custom("c_ink", c(rtheme()[2])); }
    private int readTitle() { return custom("c_title", c(rtheme()[3])); }
    private boolean readDark() { return luminance(readBg()) < 0.4; }
    private int quranColor() { return custom("c_quran", readDark() ? c("#7FD1A4") : c("#1E6B45")); }
    private int hadithColor() { return custom("c_hadith", readDark() ? c("#E2B77A") : c("#7A4310")); }
    private int footColor() { return blend(readInk(), readBg(), 0.22f); }
    private int readTexture() { int t = prefs.getInt(modeKey("texture"), -1); return t >= 0 ? t : Integer.parseInt(rtheme()[4]); }
    private int readFrame() {
        int f = golden() ? prefs.getInt("gframe", -1) : prefs.getInt("frame", 0);
        return Math.max(0, Math.min(FRAMES.length - 1, f));
    }
    private int frameLine() { return readFrame() == GOLD_FRAME ? (golden() ? goldColor() : c("#B8913E")) : blend(readTitle(), readBg(), 0.35f); }

    // ------------------------------------------------------------------ ملمس الورق (بلاط يتكرر دون حواف ظاهرة)
    private final Map<String, Bitmap> tiles = new HashMap<>();

    private Bitmap paperTile(int bg, int type) {
        String key = bg + ":" + type;
        Bitmap bm = tiles.get(key);
        if (bm != null) return bm;
        final int S = 160;
        bm = Bitmap.createBitmap(S, S, Bitmap.Config.ARGB_8888);
        java.util.Random r = new java.util.Random(7919L * (type + 1));
        boolean dark = luminance(bg) < 0.35;
        float amp = type == 3 ? 13 : type == 1 ? 9 : 7;
        if (dark) amp *= 0.6f;
        // ضجيج منخفض التردد يلتف على نفسه (بقع الورق القديم)
        int G = 5;
        float[][] grid = new float[G][G];
        for (int a = 0; a < G; a++) for (int b2 = 0; b2 < G; b2++) grid[a][b2] = r.nextFloat() - 0.5f;
        int[] px = new int[S * S];
        int br = Color.red(bg), bgG = Color.green(bg), bb = Color.blue(bg);
        for (int y = 0; y < S; y++) {
            for (int x = 0; x < S; x++) {
                float n = (r.nextFloat() - 0.5f) * amp;
                if (type == 3) {
                    float gx = x * G / (float) S, gy = y * G / (float) S;
                    int x0 = (int) gx, y0 = (int) gy;
                    float fx = gx - x0, fy = gy - y0;
                    float v00 = grid[y0 % G][x0 % G], v10 = grid[y0 % G][(x0 + 1) % G];
                    float v01 = grid[(y0 + 1) % G][x0 % G], v11 = grid[(y0 + 1) % G][(x0 + 1) % G];
                    float v = (v00 * (1 - fx) + v10 * fx) * (1 - fy) + (v01 * (1 - fx) + v11 * fx) * fy;
                    n += v * 22;
                } else if (type == 4) {
                    if (y % 8 == 0) n -= 9;
                    if (x % 80 == 0) n -= 5;
                } else if (type == 5) {
                    n += (float) (Math.sin(x * Math.PI / 2) + Math.sin(y * Math.PI / 2)) * 3.2f;
                }
                if (dark) n = -n * 0.8f;
                px[y * S + x] = Color.rgb(clampC(br + n), clampC(bgG + n), clampC(bb + n * 1.08f));
            }
        }
        bm.setPixels(px, 0, S, 0, 0, S, S);
        if (type == 2 || type == 3) { // ألياف قصيرة تلتف عند الحواف
            Canvas cv = new Canvas(bm);
            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(0.9f);
            int fiber = dark ? Color.WHITE : Color.rgb(90, 70, 40);
            for (int i = 0; i < (type == 2 ? 42 : 18); i++) {
                p.setColor(fiber);
                p.setAlpha(dark ? 10 : 18 + r.nextInt(14));
                float x = r.nextFloat() * S, y = r.nextFloat() * S;
                float len = 6 + r.nextFloat() * 16, ang = (float) (r.nextFloat() * Math.PI);
                float dx = (float) Math.cos(ang) * len, dy = (float) Math.sin(ang) * len;
                for (int ox = -1; ox <= 1; ox++) for (int oy = -1; oy <= 1; oy++)
                    cv.drawLine(x + ox * S, y + oy * S, x + dx + ox * S, y + dy + oy * S, p);
            }
        }
        tiles.put(key, bm);
        return bm;
    }

    private static int clampC(float v) { return Math.max(0, Math.min(255, Math.round(v))); }

    /** الورقة مع ملمسها وإطارها، ترسم نفسها بحجم الصفحة */
    private class PaperDrawable extends Drawable {
        final int bg, line, frame;
        final Bitmap tile;
        final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG), stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
        final float radius;

        PaperDrawable(int bg, int texture, int frame, int line, float radius) {
            this.bg = bg; this.frame = frame; this.line = line; this.radius = radius;
            tile = texture > 0 ? paperTile(bg, texture) : null;
            if (tile != null) fill.setShader(new android.graphics.BitmapShader(tile, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT));
            else fill.setColor(bg);
            stroke.setStyle(Paint.Style.STROKE);
            stroke.setColor(line);
        }

        @Override public void draw(Canvas c) {
            android.graphics.RectF r = new android.graphics.RectF(getBounds());
            c.drawRoundRect(r, radius, radius, fill);
            float d = getBounds().width() > 0 ? dp(1) : 1;
            switch (frame) {
                case 2: frameRect(c, r, 9 * d, 1.1f * d, 0); break;
                case 3: frameRect(c, r, 8 * d, 2.2f * d, 0); frameRect(c, r, 13 * d, 0.9f * d, 0); break;
                case 4: {
                    frameRect(c, r, 8 * d, 1.8f * d, 0);
                    frameRect(c, r, 13 * d, 0.8f * d, 0);
                    Paint dia = new Paint(Paint.ANTI_ALIAS_FLAG);
                    dia.setColor(line);
                    float in = 10.5f * d, s = 6 * d;
                    float[][] pts = {{r.left + in, r.top + in}, {r.right - in, r.top + in}, {r.left + in, r.bottom - in}, {r.right - in, r.bottom - in},
                            {r.centerX(), r.top + in}, {r.centerX(), r.bottom - in}};
                    for (float[] p : pts) {
                        android.graphics.Path path = new android.graphics.Path();
                        path.moveTo(p[0], p[1] - s); path.lineTo(p[0] + s, p[1]); path.lineTo(p[0], p[1] + s); path.lineTo(p[0] - s, p[1]); path.close();
                        c.drawPath(path, dia);
                    }
                    break;
                }
                case 5: {
                    int gold = c("#B8913E");
                    Paint g = new Paint(Paint.ANTI_ALIAS_FLAG);
                    g.setStyle(Paint.Style.STROKE);
                    g.setColor(gold);
                    g.setStrokeWidth(5 * d);
                    c.drawRoundRect(inset(r, 9 * d), 4 * d, 4 * d, g);
                    g.setStrokeWidth(1 * d);
                    c.drawRoundRect(inset(r, 15 * d), 2 * d, 2 * d, g);
                    break;
                }
                case 6: drawGoldFrame(c, r, d, line); break;
                default: break;
            }
        }

        private void frameRect(Canvas c, android.graphics.RectF r, float in, float w, float rad) {
            stroke.setStrokeWidth(w);
            c.drawRoundRect(inset(r, in), rad, rad, stroke);
        }

        private android.graphics.RectF inset(android.graphics.RectF r, float in) {
            return new android.graphics.RectF(r.left + in, r.top + in, r.right - in, r.bottom - in);
        }

        @Override public void setAlpha(int a) { }
        @Override public void setColorFilter(android.graphics.ColorFilter cf) { }
        @Override public int getOpacity() { return android.graphics.PixelFormat.OPAQUE; }
    }

    /** لون «المكتب» حول الورقة عند اختيار إطار */
    private int deskColor() {
        int bg = readBg();
        return readDark() ? blend(bg, Color.BLACK, 0.45f) : blend(bg, c("#5A4A30"), 0.22f);
    }

    // ------------------------------------------------------------------ الصفحة
    private final List<Object[]> liveTexts = new ArrayList<>(); // {TextView، نسبة الحجم} للتكبير بالأصابع

    private boolean twoUp() {
        return prefs.getBoolean("two_up", true) && getResources().getConfiguration().screenWidthDp >= 840;
    }

    private View renderRead(Screen sc) {
        LibraryDb.BookRow b = lib.book(sc.book);
        if (b == null) { showMessage("الكتاب غير موجود"); return null; }
        int n = Math.max(1, b.pages);
        sc.pno = Math.max(0, Math.min(n - 1, sc.pno));
        final long sb = b.id; final int sp = sc.pno;
        dbWriter.execute(() -> lib.setLast(sb, sp)); // لا ينتظر تقليب الصفحة (ولا القراءة الصوتية) انتهاء الاستيراد
        List<Book.Toc> toc = tocOf(b.id);
        headerTitle.setText(b.title);
        readFmt = b.fmt == null ? "" : b.fmt;
        liveTexts.clear();

        // شريط الأدوات
        stickyBar.setVisibility(focusMode || chromeHidden ? View.GONE : View.VISIBLE);
        if (ttsOn) buildTtsBar(sc);
        else if (golden()) goldenTopBar(sc, b);
        else {
            TextView tocB = smallTool("☰");
            tocB.setContentDescription("الفهرس");
            tocB.setOnClickListener(v -> { Screen s = new Screen(TOC); s.book = b.id; s.pno = sc.pno; navigate(s); });
            stickyBar.addView(tocB, toolLp(1f));
            TextView minus = smallTool("A−");
            minus.setContentDescription("تصغير الخط");
            minus.setOnClickListener(v -> changeFont(-1));
            stickyBar.addView(minus, toolLp(1f));
            TextView plus = smallTool("A+");
            plus.setContentDescription("تكبير الخط");
            plus.setOnClickListener(v -> changeFont(1));
            stickyBar.addView(plus, toolLp(1f));
            TextView aa = smallTool("Aa");
            aa.setContentDescription("الخط والتنسيق والمحاذاة");
            aa.setOnClickListener(v -> textPanel(0));
            stickyBar.addView(aa, toolLp(1f));
            TextView look = smallTool("🎨");
            look.setContentDescription("مظهر الصفحة");
            look.setOnClickListener(v -> lookSheet());
            stickyBar.addView(look, toolLp(1f));
            TextView listen = smallTool("🔊");
            listen.setContentDescription("الاستماع (قراءة صوتية)");
            listen.setOnClickListener(v -> ttsStart(sc));
            stickyBar.addView(listen, toolLp(1f));
            boolean marked = lib.isMarked(b.id, sc.pno);
            TextView star = smallTool(marked ? "★" : "☆");
            star.setContentDescription("علامة (اضغط مطوّلًا لإضافة ملاحظة)");
            star.setOnClickListener(v -> toggleMark(sc, b));
            star.setOnLongClickListener(v -> { markWithNote(sc, b); return true; });
            stickyBar.addView(star, toolLp(1f));
            TextView more = smallTool("⋯");
            more.setContentDescription("المزيد");
            more.setOnClickListener(v -> readerMenu(sc, b));
            stickyBar.addView(more, toolLp(1f));
        }

        int frame = readFrame();
        boolean desk = frame > 0 && frame != GOLD_FRAME;
        if (themeDecor()) desk = false;
        scrollView.setBackground(desk ? new ColorDrawable(deskColor()) : new PaperDrawable(readBg(), readTexture(), 0, 0, 0));
        if (sideTocOn()) { sideScroll.setVisibility(View.VISIBLE); fillSideToc(sc, b, toc); }
        int step = twoUp() ? 2 : 1;
        if (turnMode() != 0) {
            step = 1;
            contPages(b, sc, toc, n);
        } else if (twoUp() && sc.pno + 1 < n) {
            LinearLayout pair = newLin();
            pair.setOrientation(LinearLayout.HORIZONTAL); pair.setBaselineAligned(false);
            pair.setBaselineAligned(false);
            View right = buildPage(b, sc, sc.pno, toc, true);
            View left = buildPage(b, sc, sc.pno + 1, toc, false);
            pair.addView(right, weightedTop(0, 8));
            pair.addView(left, weightedTop(8, 0));
            contentContainer.addView(pair);
        } else contentContainer.addView(buildPage(b, sc, sc.pno, toc, true));
        View spacer = new View(this);
        contentContainer.addView(spacer, new LinearLayout.LayoutParams(1, dp(focusMode ? 70 : turnMode() != 0 ? 200 : 30)));

        // التنقل بين الصفحات
        actionBar.setVisibility(focusMode || chromeHidden ? View.GONE : View.VISIBLE);
        readerBottomBar(sc, b, n, step);
        applyBrightness(true);
        if (ttsOn && ttsBook == sc.book && ttsPno != sc.pno) { ttsPno = sc.pno; handler.post(() -> ttsSpeakPage(0)); }
        return null;
    }

    private LinearLayout.LayoutParams weightedTop(int startDp, int endDp) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        lp.setMarginStart(dp(startDp));
        lp.setMarginEnd(dp(endDp));
        return lp;
    }

    /** صفحة واحدة: سطر الموضع، المتن، الحواشي — داخل ورقة بإطارها */
    private View buildPage(LibraryDb.BookRow b, Screen sc, int pno, List<Book.Toc> toc, boolean primary) {
        Book.Page p = lib.page(b.id, pno);
        int frame = readFrame();
        LinearLayout pageBox = newLin();
        pageBox.setOrientation(LinearLayout.VERTICAL);
        int mr = marginR(), ml = marginL();
        boolean decor = themeDecor();
        if (decor) {
            String[] t = T();
            boolean corners = !t[9].equals("0"), dbl = thFrame() > 0;
            int side = (corners ? 12 : 0) + (dbl ? 12 : 0);
            pageBox.setBackground(new ThemePage());
            pageBox.setPadding(dp(ml + side), dp(corners || dbl ? 30 : 14), dp(mr + side), dp(corners || dbl ? 34 : 18));
        } else if (frame == GOLD_FRAME) {
            pageBox.setBackground(new PaperDrawable(readBg(), readTexture(), frame, frameLine(), 0));
            pageBox.setPadding(dp(ml + 14), dp(30), dp(mr + 14), dp(30));
        } else if (frame > 0) {
            int frameIn = frame >= 2 ? 20 : 0;
            pageBox.setBackground(new PaperDrawable(readBg(), readTexture(), frame, frameLine(), dp(frame == 1 ? 6 : 3)));
            pageBox.setElevation(dp(frame == 1 ? 4 : 2));
            pageBox.setPadding(dp(ml + frameIn), dp(14 + frameIn), dp(mr + frameIn), dp(18 + frameIn));
        } else {
            pageBox.setPadding(dp(Math.max(0, ml - 10)), dp(2), dp(Math.max(0, mr - 10)), dp(8));
        }
        // في وضع الصفحات: الورقة تملأ الشاشة ولو كان نصها قصيرًا
        if ((frame > 0 || decor) && turnMode() == 0) {
            final int cut = dp(frame == GOLD_FRAME || decor ? 0 : 40);
            if (scrollView.getHeight() > 0) pageBox.setMinimumHeight(scrollView.getHeight() - cut);
            // بعد أول رسم (عند فتح التطبيق) يُعرف ارتفاع الشاشة فتمتد الورقة إليه
            final LinearLayout pbF = pageBox;
            scrollView.post(() -> { int h = scrollView.getHeight() - cut; if (h > 0 && pbF.getMinimumHeight() != h) { pbF.setMinimumHeight(h); pbF.requestLayout(); } });
        }

        int ti = tocIndexAt(toc, pno);
        String where = (p.part.isEmpty() ? "" : "الجزء " + p.part + "  •  ") + "الصفحة " + p.page
                + (ti >= 0 ? "  •  " + toc.get(ti).title : "");
        TextView loc = text(where, 12.5f, blend(readInk(), readBg(), 0.45f), false);
        loc.setSingleLine(true);
        loc.setEllipsize(TextUtils.TruncateAt.END);
        loc.setPadding(dp(2), dp(2), dp(2), dp(10));
        if (frame == GOLD_FRAME || decor) loc.setGravity(Gravity.CENTER);
        // في السمات يُخفى سطر الموضع (رقم الصفحة في الشريط السفلي)، ويظهر بخيار متقدم
        if (!golden() || prefs.getBoolean("show_loc", false)) pageBox.addView(loc);

        Set<String> titles = new HashSet<>();
        for (int i = Math.max(0, ti - 3); i < toc.size() && i >= 0; i++) {
            Book.Toc t = toc.get(i);
            if (t.page > pno) break;
            if (t.page == pno) titles.add(t.title.trim());
        }
        boolean af = autoFmt(b.id);
        com.maktabati.core.Formatter.Options fo = af ? fmtOptions() : null;
        String body = prefs.getBoolean("diac", true) ? p.body : Arabic.stripDiacritics(p.body);
        if (af) body = com.maktabati.core.Formatter.format(body, fo, titles);
        List<String> words = primary ? splitWords(sc.highlight) : new ArrayList<>();
        SpannableStringBuilder ssb = styledText(body, titles, words, false);
        boolean yt = "youtube".equals(b.fmt);
        if (yt) linkStamps(ssb, b.src);
        TextView bodyView = pageText(ssb, fontSp, 1f);
        if (yt) bodyView.setMovementMethod(android.text.method.LinkMovementMethod.getInstance());
        applyAlign(bodyView, alignBody());
        pageBox.addView(bodyView);
        if (primary) {
            pageBody = bodyView;
            if (!words.isEmpty() && matchAnchor(bodyView, ssb) != null) sc.focusDone = true;
        }
        if (prefs.getBoolean("show_foot", true) && !p.foot.trim().isEmpty()) {
            View sep = new View(this);
            sep.setBackgroundColor(frame == GOLD_FRAME ? blend(frameLine(), readBg(), 0.3f) : blend(readInk(), readBg(), 0.7f));
            LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(dp(120), Math.max(1, dp(1)));
            sl.setMargins(0, dp(16), 0, dp(10));
            sl.gravity = Gravity.START;
            String foot = prefs.getBoolean("diac", true) ? p.foot : Arabic.stripDiacritics(p.foot);
            if (af) foot = com.maktabati.core.Formatter.format(foot, fo, null);
            SpannableStringBuilder fs = styledText(foot, new HashSet<>(), words, true);
            float ratio = new float[]{0.7f, 0.8f, 0.9f}[Math.max(0, Math.min(2, prefs.getInt("foot_size", 1)))];
            TextView ft = pageText(fs, fontSp, ratio);
            ft.setTextColor(footColor());
            applyAlign(ft, alignFoot());
            if (prefs.getBoolean("foot_collapsed", false)) {
                int cnt = 0;
                Matcher fm = FOOTREF.matcher(foot);
                while (fm.find()) cnt++;
                final String cntS = cnt > 0 ? " (" + cnt + ")" : "";
                TextView tog = text("▾ الحواشي" + cntS, 13.5f, readTitle(), true);
                tog.setPadding(dp(10), dp(6), dp(10), dp(6));
                tog.setBackground(rippleBox(Color.TRANSPARENT, blend(readTitle(), readBg(), 0.6f), 14, readTitle()));
                LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                tl.setMargins(0, dp(14), 0, dp(6));
                tl.gravity = Gravity.START;
                pageBox.addView(tog, tl);
                ft.setVisibility(View.GONE);
                tog.setOnClickListener(v -> {
                    boolean open = ft.getVisibility() != View.VISIBLE;
                    ft.setVisibility(open ? View.VISIBLE : View.GONE);
                    tog.setText((open ? "▴ الحواشي" : "▾ الحواشي") + cntS);
                });
                noTapViews.add(tog);
            } else pageBox.addView(sep, sl);
            pageBox.addView(ft);
            if (primary && !words.isEmpty() && !sc.focusDone && matchAnchor(ft, fs) != null) {
                sc.focusDone = true;
                ft.setVisibility(View.VISIBLE);
            }
        }
        return pageBox;
    }

    private TextView pageText(CharSequence s, float sp, float ratio) {
        TextView tv = new TextView(this);
        tv.setText(s, TextView.BufferType.SPANNABLE);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, Math.max(FONT_MIN - 3, sp * ratio) * ui * Math.min(sysScale, 1.5f));
        tv.setTextColor(readInk());
        if (readingFace != null) tv.setTypeface(readingFace);
        tv.setLineSpacing(dp(lineExtra()), 1f);
        tv.setTextDirection(View.TEXT_DIRECTION_RTL);
        tv.setTextIsSelectable(true);
        if (Build.VERSION.SDK_INT >= 26 && alignBody() == 1) tv.setJustificationMode(Layout.JUSTIFICATION_MODE_INTER_WORD);
        tv.setBreakStrategy(Layout.BREAK_STRATEGY_HIGH_QUALITY);
        liveTexts.add(new Object[]{tv, ratio});
        return tv;
    }

    /** موضع العنصر من أعلى محتوى الصفحة المتمرِّرة */
    private int topIn(View v) {
        int y = 0;
        View cur = v;
        while (cur != null && cur != scrollView) {
            y += cur.getTop();
            if (!(cur.getParent() instanceof View)) break;
            cur = (View) cur.getParent();
        }
        return y;
    }

    // ------------------------------------------------------------------ التكبير والتصغير بالأصابع
    private android.view.ScaleGestureDetector pinch;
    private boolean pinching;
    private float pinchStart, pinchScale, pinchSp;

    private void setupPinch() {
        pinch = new android.view.ScaleGestureDetector(this, new android.view.ScaleGestureDetector.SimpleOnScaleGestureListener() {
            @Override public boolean onScaleBegin(android.view.ScaleGestureDetector d) {
                if (current.type != READ) return false;
                pinching = true;
                pinchStart = fontSp;
                pinchScale = 1f;
                return true;
            }
            @Override public boolean onScale(android.view.ScaleGestureDetector d) {
                pinchScale *= d.getScaleFactor();
                pinchSp = clamp(pinchStart * pinchScale, FONT_MIN, FONT_MAX);
                for (Object[] o : liveTexts) {
                    TextView tv = (TextView) o[0];
                    tv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, Math.max(FONT_MIN - 3, pinchSp * (Float) o[1]) * ui * Math.min(sysScale, 1.5f));
                }
                return true;
            }
            @Override public void onScaleEnd(android.view.ScaleGestureDetector d) {
                fontSp = Math.round(clamp(pinchStart * pinchScale, FONT_MIN, FONT_MAX));
                prefs.edit().putFloat("font", fontSp).apply();
                handler.postDelayed(() -> { pinching = false; refreshKeepingScroll(); }, 60);
                toast("حجم الخط: " + Math.round(fontSp));
            }
        });
    }

    @Override
    public boolean dispatchTouchEvent(MotionEvent ev) {
        if (current != null && current.type == READ && lib != null && pinch != null) {
            if (autoOn && ev.getActionMasked() == MotionEvent.ACTION_DOWN) autoPauseUntil = System.currentTimeMillis() + 2500;
            pinch.onTouchEvent(ev);
            if (pinching || ev.getPointerCount() > 1) {
                if (ev.getActionMasked() == MotionEvent.ACTION_POINTER_DOWN) {
                    MotionEvent cancel = MotionEvent.obtain(ev);
                    cancel.setAction(MotionEvent.ACTION_CANCEL);
                    super.dispatchTouchEvent(cancel);
                    cancel.recycle();
                }
                return true;
            }
            swipe.onTouchEvent(ev);
        }
        return super.dispatchTouchEvent(ev);
    }

    // ------------------------------------------------------------------ وضع التركيز والسطوع
    private boolean focusMode;
    private View topBarView, bottomNavView;
    private TextView focusExit;

    private void setFocusMode(boolean on) {
        focusMode = on;
        View decor = getWindow().getDecorView();
        if (on) decor.setSystemUiVisibility(View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY | View.SYSTEM_UI_FLAG_FULLSCREEN
                | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_LAYOUT_STABLE);
        else decor.setSystemUiVisibility(View.SYSTEM_UI_FLAG_VISIBLE);
        if (on) toast("وضع التركيز: قلّب الصفحات بالسحب، واضغط ⤡ أو «رجوع» للخروج");
        refreshKeepingScroll();
    }

    private void applyFocusChrome() {
        boolean reading = current.type == READ;
        boolean f = focusMode && reading;
        boolean hideApp = f || reading && (golden() || chromeHidden);
        if (topBarView != null) topBarView.setVisibility(hideApp ? View.GONE : View.VISIBLE);
        if (bottomNavView != null) bottomNavView.setVisibility(hideApp || golden() && current.type == TOC ? View.GONE : View.VISIBLE);
        if (reading) applyReaderChrome();
        if (focusExit != null) focusExit.setVisibility(f ? View.VISIBLE : View.GONE);
        if (!f && focusMode && current.type != READ) {
            focusMode = false;
            getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_VISIBLE);
        }
    }

    private void applyBrightness(boolean reading) {
        WindowManager.LayoutParams lp = getWindow().getAttributes();
        int b = prefs.getInt("bright", -1);
        float want = reading && b >= 0 ? Math.max(0.02f, b / 100f) : WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE;
        if (lp.screenBrightness != want) { lp.screenBrightness = want; getWindow().setAttributes(lp); }
    }

    private void brightnessDialog() {
        LinearLayout v = dialogBox("☀ سطوع الشاشة أثناء القراءة");
        TextView val = text("", 14, text, true);
        android.widget.SeekBar sb = new android.widget.SeekBar(this);
        sb.setMax(100);
        int cur = prefs.getInt("bright", -1);
        sb.setProgress(cur < 0 ? 60 : cur);
        val.setText(cur < 0 ? "تلقائي (حسب الهاتف)" : cur + "٪");
        sb.setOnSeekBarChangeListener(new android.widget.SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(android.widget.SeekBar s, int p, boolean user) {
                if (!user) return;
                prefs.edit().putInt("bright", p).apply();
                val.setText(p + "٪");
                applyBrightness(true);
            }
            public void onStartTrackingTouch(android.widget.SeekBar s) { }
            public void onStopTrackingTouch(android.widget.SeekBar s) { }
        });
        v.addView(val, withBottom(matchWrap(), 6));
        v.addView(sb, withBottom(matchWrap(), 12));
        AlertDialog dlg = new AlertDialog.Builder(this).setView(v).create();
        TextView auto = button("تلقائي (حسب الهاتف)", card, neutralBorder, text, 10, 14);
        auto.setOnClickListener(x -> { prefs.edit().putInt("bright", -1).apply(); applyBrightness(true); dlg.dismiss(); });
        TextView ok = button("تم", solid, solid, onSolid, 10, 15);
        ok.setOnClickListener(x -> dlg.dismiss());
        v.addView(ok, withBottom(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(46)), 6));
        v.addView(auto, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(44)));
        showDialog(dlg);
    }

    // ------------------------------------------------------------------ لوحة المظهر السريعة من القارئ
    private void lookSheet() {
        List<String> labels = new ArrayList<>();
        List<Runnable> acts = new ArrayList<>();
        labels.add("Aa الخط والتنسيق الآلي والمحاذاة"); acts.add(() -> textPanel(0));
        if (golden()) {
            labels.add("✦ السمة: " + TH[gstyle()][0]);
            acts.add(() -> {
                List<String> l = new ArrayList<>();
                List<Runnable> a = new ArrayList<>();
                for (int i = 0; i < TH.length; i++) {
                    final int k = i;
                    l.add((gstyle() == i ? "✓ " : "   ") + TH[i][0]);
                    a.add(() -> applyGoldenStyle(k));
                }
                l.add("   النمط القديم");
                a.add(() -> { switchToOldStyle(); rebuildAll(); });
                showSheet("السمة", l, a);
            });
        }
        labels.add("📄 الورق والخلفية (" + RTHEMES.length + " مظهرًا)"); acts.add(() -> navigate(new Screen(MORE_PAPER)));
        labels.add("🖍 لون الخط"); acts.add(() -> pickColor("لون خط الكتاب", readInk(), col -> setCustom("c_ink", col)));
        labels.add("🎨 لون الخلفية (اختيار حر)"); acts.add(() -> pickColor("لون خلفية الصفحة", readBg(), col -> setCustom("c_bg", col)));
        labels.add("🖼 إطار الصفحة: " + (themeDecor() ? "كما في السمة" : FRAMES[readFrame()]));
        acts.add(() -> {
            List<String> l = new ArrayList<>();
            List<Runnable> a = new ArrayList<>();
            if (golden()) {
                l.add((themeDecor() ? "✓ " : "   ") + "كما في السمة");
                a.add(() -> { prefs.edit().remove("gframe").apply(); refreshKeepingScroll(); });
            }
            for (int i = 0; i < FRAMES.length; i++) {
                final int k = i;
                l.add((!themeDecor() && readFrame() == i ? "✓ " : "   ") + FRAMES[i]);
                a.add(() -> { prefs.edit().putInt(golden() ? "gframe" : "frame", k).apply(); refreshKeepingScroll(); });
            }
            showSheet("إطار الصفحة", l, a);
        });
        labels.add("↔ الهوامش: " + MARGINS[Math.max(0, Math.min(2, prefs.getInt("margins", 1)))]);
        acts.add(() -> { prefs.edit().putInt("margins", (prefs.getInt("margins", 1) + 1) % 3).remove("margin_dp").remove("margin_r").remove("margin_l").apply(); refreshKeepingScroll(); });
        labels.add("☀ السطوع"); acts.add(this::brightnessDialog);
        labels.add(night ? "🌞 الوضع النهاري" : "🌙 الوضع الليلي");
        acts.add(() -> { prefs.edit().putInt("night", night ? 2 : 1).apply(); rebuildAll(); });
        labels.add("⤢ وضع التركيز (ملء الشاشة)"); acts.add(() -> setFocusMode(true));
        labels.add("⚙ كل إعدادات القراءة"); acts.add(() -> { Screen s = new Screen(SETTINGS); navigate(s); });
        showSheet("مظهر صفحة القراءة", labels, acts);
    }

    private void setCustom(String k, int color) {
        prefs.edit().putInt(modeKey(k), color).apply();
        refreshKeepingScroll();
    }

    // ------------------------------------------------------------------ صفحة «المزيد» للأوراق
    private void renderMorePaper(Screen sc) {
        headerTitle.setText("الورق والخلفيات");
        TextView hint = text("اختر ورقًا للنهار وآخر للّيل؛ يتبدّل وحده مع الوضع الليلي. الألوان الخاصة تُضبط لكل وضع على حدة.", 13, muted, false);
        hint.setLineSpacing(dp(3), 1f);
        hint.setPadding(dp(4), 0, dp(4), dp(8));
        contentContainer.addView(hint);
        contentContainer.addView(readingPreview(), withBottom(matchWrap(), 10));
        for (int dark = 0; dark <= 1; dark++) {
            contentContainer.addView(sectionLabel(dark == 0 ? "أوراق النهار" : "أوراق الليل"));
            int sel = prefs.getInt(dark == 0 ? "rtheme_d" : "rtheme_n", dark == 0 ? 2 : 21);
            LinearLayout row = null;
            int k = 0;
            for (int i = 0; i < RTHEMES.length; i++) {
                if (Integer.parseInt(RTHEMES[i][5]) != dark) continue;
                if (k % 3 == 0) {
                    row = newLin();
                    row.setOrientation(LinearLayout.HORIZONTAL); row.setBaselineAligned(false);
                    contentContainer.addView(row, withBottom(matchWrap(), 8));
                }
                row.addView(paperTileView(i, i == sel), weighted(-1, k % 3 == 0 ? 0 : 4, k % 3 == 2 ? 0 : 4));
                k++;
            }
            while (k % 3 != 0) { row.addView(new View(this), weighted(-1, 4, 0)); k++; }
        }
        lookControls();
    }

    private View paperTileView(int i, boolean selected) {
        String[] t = RTHEMES[i];
        int bg = c(t[1]), ink = c(t[2]);
        LinearLayout box = newLin();
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER);
        box.setPadding(dp(6), dp(10), dp(6), dp(8));
        PaperDrawable pd = new PaperDrawable(bg, Integer.parseInt(t[4]), 0, 0, dp(10));
        if (selected) {
            GradientDrawable ring = new GradientDrawable();
            ring.setCornerRadius(dp(10));
            ring.setStroke(dp(3), accentStroke());
            box.setBackground(new LayerDrawable(new Drawable[]{pd, ring}));
        } else {
            GradientDrawable ring = new GradientDrawable();
            ring.setCornerRadius(dp(10));
            ring.setStroke(Math.max(1, dp(1)), blend(bg, Color.BLACK, 0.18f));
            box.setBackground(new LayerDrawable(new Drawable[]{pd, ring}));
        }
        TextView sample = new TextView(this);
        sample.setText("بسم الله");
        sample.setTextColor(ink);
        sample.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 17 * ui);
        if (readingFace != null) sample.setTypeface(readingFace);
        sample.setGravity(Gravity.CENTER);
        box.addView(sample);
        TextView name = new TextView(this);
        name.setText((selected ? "✓ " : "") + t[0]);
        name.setTextColor(blend(ink, bg, 0.25f));
        name.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 11.5f * ui);
        name.setGravity(Gravity.CENTER);
        name.setMaxLines(2);
        box.addView(name);
        box.setMinimumHeight(dp(78));
        final boolean dark = t[5].equals("1");
        box.setOnClickListener(v -> {
            prefs.edit().putInt(dark ? "rtheme_n" : "rtheme_d", i).apply();
            if (dark != night) toast(dark ? "سيُستعمل هذا الورق في الوضع الليلي" : "سيُستعمل هذا الورق في الوضع النهاري");
            refreshKeepingScroll();
        });
        return box;
    }

    /** معاينة صغيرة بالإعدادات الحالية */
    private View readingPreview() {
        LinearLayout outer = newLin();
        outer.setOrientation(LinearLayout.VERTICAL);
        int frame = readFrame();
        outer.setPadding(dp(10), dp(10), dp(10), dp(10));
        outer.setBackground(roundBox(frame == 0 ? readBg() : deskColor(), border, 12));
        LinearLayout pg = newLin();
        pg.setOrientation(LinearLayout.VERTICAL);
        int in = frame >= 2 ? 22 : 12;
        pg.setPadding(dp(in), dp(in), dp(in), dp(in));
        pg.setBackground(new PaperDrawable(readBg(), readTexture(), frame, blend(readTitle(), readBg(), 0.35f), dp(6)));
        if (frame > 0) pg.setElevation(dp(2));
        SpannableStringBuilder s = new SpannableStringBuilder("باب فضل العلم\nقال تعالى: ﴿وَقُلْ رَبِّ زِدْنِي عِلْمًا﴾، وفي الحديث: «طلب العلم فريضة» (1).");
        Set<String> t = new HashSet<>();
        t.add("باب فضل العلم");
        TextView tv = new TextView(this);
        tv.setText(styledText(s.toString(), t, null, false));
        tv.setTextColor(readInk());
        tv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, Math.min(fontSp, 22) * ui);
        if (readingFace != null) tv.setTypeface(readingFace);
        tv.setLineSpacing(dp(lineExtra()), 1f);
        pg.addView(tv);
        outer.addView(pg);
        return outer;
    }

    /** أزرار الملمس والإطار والهوامش والألوان الخاصة (في صفحة الأوراق والإعدادات) */
    private void lookControls() {
        contentContainer.addView(sectionLabel("ملمس الورق"));
        int tx = prefs.getInt(modeKey("texture"), -1);
        String[] tl = new String[TEXTURES.length + 1];
        tl[0] = "كما في الورق";
        System.arraycopy(TEXTURES, 0, tl, 1, TEXTURES.length);
        contentContainer.addView(chipsGrid(tl, tx + 1, i -> { prefs.edit().putInt(modeKey("texture"), i - 1).apply(); refreshKeepingScroll(); }));
        contentContainer.addView(sectionLabel("إطار الصفحة"));
        if (golden()) {
            String[] fl = new String[FRAMES.length + 1];
            fl[0] = "كما في السمة";
            System.arraycopy(FRAMES, 0, fl, 1, FRAMES.length);
            contentContainer.addView(chipsGrid(fl, prefs.getInt("gframe", -1) + 1, i -> { prefs.edit().putInt("gframe", i - 1).apply(); refreshKeepingScroll(); }));
        } else
            contentContainer.addView(chipsGrid(FRAMES, readFrame(), i -> { prefs.edit().putInt("frame", i).apply(); refreshKeepingScroll(); }));
        contentContainer.addView(sectionLabel("الهوامش"));
        contentContainer.addView(segmented(MARGINS, Math.max(0, Math.min(2, prefs.getInt("margins", 1))),
                i -> { prefs.edit().putInt("margins", i).remove("margin_dp").remove("margin_r").remove("margin_l").apply(); refreshKeepingScroll(); }), withBottom(matchWrap(), 6));
        contentContainer.addView(sectionLabel("ألوان خاصة (" + (night ? "للوضع الليلي" : "للوضع النهاري") + ")"));
        colorRow("لون الخلفية", "c_bg", readBg());
        colorRow("لون الخط", "c_ink", readInk());
        colorRow("لون العناوين", "c_title", readTitle());
        colorRow("لون الآيات", "c_quran", quranColor());
        colorRow("لون الأحاديث", "c_hadith", hadithColor());
        TextView reset = button("↺ إلغاء الألوان الخاصة", card, neutralBorder, text, 12, 14);
        reset.setOnClickListener(v -> {
            SharedPreferences.Editor ed = prefs.edit();
            for (String k : new String[]{"c_bg", "c_ink", "c_title", "c_quran", "c_hadith", "texture"}) ed.remove(modeKey(k));
            ed.apply();
            refreshKeepingScroll();
        });
        contentContainer.addView(reset, withTop(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(44)), 6));
    }

    private View chipsGrid(String[] labels, int sel, IntPick pick) {
        LinearLayout box = newLin();
        box.setOrientation(LinearLayout.VERTICAL);
        LinearLayout row = null;
        for (int i = 0; i < labels.length; i++) {
            if (i % 3 == 0) {
                row = newLin();
                row.setOrientation(LinearLayout.HORIZONTAL); row.setBaselineAligned(false);
                box.addView(row, withBottom(matchWrap(), 6));
            }
            final int k = i;
            boolean on = i == sel;
            TextView t = button(labels[i], on ? solid : card, on ? solid : neutralBorder, on ? onSolid : text, 10, 13.5f);
            t.setOnClickListener(v -> pick.pick(k));
            row.addView(t, weighted(42, i % 3 == 0 ? 0 : 3, i % 3 == 2 ? 0 : 3));
        }
        int rest = labels.length % 3;
        if (rest != 0) for (int i = rest; i < 3; i++) row.addView(new View(this), weighted(42, 3, 0));
        return box;
    }

    private void colorRow(String label, String key, int current) {
        LinearLayout row = newLin();
        row.setOrientation(LinearLayout.HORIZONTAL); row.setBaselineAligned(false);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(4), dp(4), dp(4), dp(4));
        boolean isCustom = prefs.getInt(modeKey(key), 0) != 0;
        row.addView(text(label + (isCustom ? "  (خاص)" : ""), 15, text, false), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        View sw = new View(this);
        sw.setBackground(roundBox(current, blend(current, Color.BLACK, 0.3f), 8));
        row.addView(sw, new LinearLayout.LayoutParams(dp(40), dp(32)));
        TextView ch = button("تغيير", card, neutralBorder, text, 10, 13.5f);
        ch.setOnClickListener(v -> pickColor(label, current, col -> setCustom(key, col)));
        LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(dp(74), dp(38));
        cl.setMarginStart(dp(8));
        row.addView(ch, cl);
        if (isCustom) {
            TextView rs = iconButton("↺", muted);
            rs.setContentDescription("الرجوع إلى لون الورق");
            rs.setOnClickListener(v -> { prefs.edit().remove(modeKey(key)).apply(); refreshKeepingScroll(); });
            row.addView(rs);
        }
        contentContainer.addView(row, withBottom(matchWrap(), 2));
    }

    // ------------------------------------------------------------------ منتقي الألوان
    private static final String[] SWATCHES = {
            "#FFFFFF", "#FBFAF6", "#FBF6E9", "#F8F0DC", "#F3E6C3", "#EEDDBB", "#E8D3A8", "#F2EDE2",
            "#ECEEF0", "#E6F2E8", "#CCE8CF", "#E6EEF6", "#ECE8F4", "#F6EAEA", "#FAEBDD", "#E7EBD8",
            "#000000", "#1E1F22", "#211B14", "#2A2118", "#13202E", "#13201A", "#2B211C", "#1F1A2B",
            "#1C1B19", "#2B2416", "#3B2F1E", "#33240F", "#1F2326", "#1D2A21", "#1C2430", "#25212F",
            "#D8D4CC", "#E3D3B2", "#C9C5BC", "#D2DAE3", "#CFE0D4", "#E6D8C6", "#7A5A1E", "#6B3F0E",
            "#1E6B45", "#24507A", "#5A3E8A", "#8A3A3A", "#B8913E", "#E0A955", "#7FD1A4", "#8FB8E0"};

    private interface ColorPick { void pick(int color); }

    private void pickColor(String title, int initial, ColorPick onPick) {
        LinearLayout v = dialogBox(title);
        final int[] col = {initial | 0xFF000000};
        float[] hsv = new float[3];
        Color.colorToHSV(col[0], hsv);
        TextView preview = new TextView(this);
        preview.setText("نصٌّ تجريبيٌّ للمعاينة");
        preview.setGravity(Gravity.CENTER);
        preview.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 17 * ui);
        if (readingFace != null) preview.setTypeface(readingFace);
        preview.setPadding(dp(8), dp(14), dp(8), dp(14));
        EditText hex = dialogInput("#RRGGBB", "");
        android.widget.SeekBar[] bars = new android.widget.SeekBar[3];
        Runnable[] refresh = new Runnable[1];
        refresh[0] = () -> {
            boolean bgKey = title.contains("خلفية");
            int bg = bgKey ? col[0] : readBg(), fg = bgKey ? readInk() : col[0];
            preview.setBackground(roundBox(bg, blend(bg, Color.BLACK, 0.2f), 10));
            preview.setTextColor(fg);
        };
        LinearLayout grid = newLin();
        grid.setOrientation(LinearLayout.VERTICAL);
        LinearLayout row = null;
        for (int i = 0; i < SWATCHES.length; i++) {
            if (i % 8 == 0) {
                row = newLin();
                row.setOrientation(LinearLayout.HORIZONTAL); row.setBaselineAligned(false);
                grid.addView(row, withBottom(matchWrap(), 4));
            }
            final int sc = c(SWATCHES[i]);
            View s = new View(this);
            s.setBackground(roundBox(sc, blend(sc, Color.BLACK, 0.25f), 6));
            s.setOnClickListener(x -> {
                col[0] = sc;
                float[] h = new float[3];
                Color.colorToHSV(sc, h);
                bars[0].setProgress(Math.round(h[0]));
                bars[1].setProgress(Math.round(h[1] * 100));
                bars[2].setProgress(Math.round(h[2] * 100));
                col[0] = sc;
                hex.setText(String.format(Locale.ROOT, "#%06X", sc & 0xFFFFFF));
                refresh[0].run();
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(30), 1f);
            lp.setMargins(dp(2), 0, dp(2), 0);
            row.addView(s, lp);
        }
        v.addView(preview, withBottom(matchWrap(), 8));
        v.addView(grid, withBottom(matchWrap(), 8));
        String[] names = {"درجة اللون", "التشبّع", "الإضاءة"};
        int[] max = {360, 100, 100};
        int[] vals = {Math.round(hsv[0]), Math.round(hsv[1] * 100), Math.round(hsv[2] * 100)};
        for (int i = 0; i < 3; i++) {
            v.addView(labelSmall(names[i]));
            android.widget.SeekBar sb = new android.widget.SeekBar(this);
            sb.setMax(max[i]);
            sb.setProgress(vals[i]);
            bars[i] = sb;
            sb.setOnSeekBarChangeListener(new android.widget.SeekBar.OnSeekBarChangeListener() {
                public void onProgressChanged(android.widget.SeekBar s, int p, boolean user) {
                    if (!user) return;
                    col[0] = Color.HSVToColor(new float[]{bars[0].getProgress(), bars[1].getProgress() / 100f, bars[2].getProgress() / 100f});
                    hex.setText(String.format(Locale.ROOT, "#%06X", col[0] & 0xFFFFFF));
                    refresh[0].run();
                }
                public void onStartTrackingTouch(android.widget.SeekBar s) { }
                public void onStopTrackingTouch(android.widget.SeekBar s) { }
            });
            v.addView(sb, withBottom(matchWrap(), 4));
        }
        hex.setText(String.format(Locale.ROOT, "#%06X", col[0] & 0xFFFFFF));
        v.addView(hex, withBottom(withTop(matchWrap(), 6), 10));
        refresh[0].run();
        ScrollView sv = new ScrollView(this);
        sv.addView(v);
        AlertDialog dlg = new AlertDialog.Builder(this).setView(sv).create();
        TextView ok = button("اختيار هذا اللون", solid, solid, onSolid, 10, 15);
        ok.setOnClickListener(x -> {
            String h = hex.getText().toString().trim();
            try { if (h.matches("#?[0-9a-fA-F]{6}")) col[0] = Color.parseColor(h.startsWith("#") ? h : "#" + h); } catch (Exception ignored) { }
            dlg.dismiss();
            onPick.pick(col[0] | 0xFF000000);
        });
        v.addView(ok, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(46)));
        showDialog(dlg);
    }

    private static final Pattern QURAN = Pattern.compile("﴿[^﴾]{1,3000}﴾|\\{[^{}]{1,3000}\\}");
    private static final Pattern HADITH = Pattern.compile("«[^«»]{1,3000}»");
    private static final Pattern FOOTREF = Pattern.compile("\\(\\s*[0-9٠-٩]{1,3}\\s*\\)|\\[\\s*[0-9٠-٩]{1,3}\\s*\\]");

    /** تلوين الآيات والأحاديث وأرقام الحواشي، وإبراز العناوين، وتظليل كلمات البحث */
    private SpannableStringBuilder styledText(String s, Set<String> titles, List<String> words, boolean foot) {
        SpannableStringBuilder ssb = new SpannableStringBuilder(s);
        boolean plain = ignoreStyle();
        if (plain) { highlight(ssb, s, words); return ssb; }
        if (prefs.getBoolean("colorize", true)) {
            int q = quranColor(), h = hadithColor();
            Matcher m = QURAN.matcher(s);
            while (m.find()) ssb.setSpan(new ForegroundColorSpan(q), m.start(), m.end(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            m = HADITH.matcher(s);
            while (m.find()) ssb.setSpan(new ForegroundColorSpan(h), m.start(), m.end(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        int refc = readTitle();
        Matcher m = FOOTREF.matcher(s);
        while (m.find()) {
            ssb.setSpan(new ForegroundColorSpan(refc), m.start(), m.end(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            if (!foot) ssb.setSpan(new RelativeSizeSpan(0.8f), m.start(), m.end(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        if (!titles.isEmpty()) {
            int pos = 0;
            boolean decorated = false;
            int deco = titleDecor();
            for (String line : s.split("\n", -1)) {
                String t = line.trim();
                if (!t.isEmpty() && titles.contains(t)) {
                    int st = pos, en = pos + line.length();
                    boolean big = golden() && !decorated && !foot;
                    float scale = big ? 1.32f : golden() ? 1.18f : 1.12f;
                    ssb.setSpan(new StyleSpan(Typeface.BOLD), st, en, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    ssb.setSpan(new RelativeSizeSpan(scale), st, en, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    ssb.setSpan(new ForegroundColorSpan(readTitle()), st, en, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    int pe = Math.min(s.length(), en + 1);
                    ssb.setSpan(new AlignmentSpan.Standard(titleAlignment()), st, pe, Spanned.SPAN_PARAGRAPH);
                    // زخرفة العنوان الأول في الصفحة (حسب السمة، أو مع الإطار المزخرف في النمط القديم)
                    if (!decorated && !foot && deco < 2 && alignTitle() == 0) {
                        ssb.setSpan(new TitleDecorSpan(st, pe, golden() ? goldColor() : frameLine(), deco, scale, dp(lineExtra())), st, pe, Spanned.SPAN_PARAGRAPH);
                        decorated = true;
                    }
                }
                pos += line.length() + 1;
            }
        }
        highlight(ssb, s, words);
        return ssb;
    }

    private void highlight(SpannableStringBuilder ssb, String s, List<String> words) {
        if (words == null) return;
        for (String w : words) {
            if (w == null || w.trim().isEmpty()) continue;
            StringBuilder re = new StringBuilder();
            for (String part : w.trim().split("\\s+")) {
                if (re.length() > 0) re.append("[\\s\\p{Punct}،؛]+");
                re.append(Arabic.flexibleRegex(part));
            }
            Matcher m;
            try { m = Pattern.compile(re.toString()).matcher(s); } catch (Exception e) { continue; }
            while (m.find()) {
                if (m.end() <= m.start()) continue;
                ssb.setSpan(new BackgroundColorSpan(mark), m.start(), m.end(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                ssb.setSpan(new ForegroundColorSpan(onMark), m.start(), m.end(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            }
        }
    }

    /** يمرّر الصفحة إلى أول كلمة مظللة بعد أن يُرسم النص */
    private View matchAnchor(TextView tv, SpannableStringBuilder ssb) {
        BackgroundColorSpan[] spans = ssb.getSpans(0, ssb.length(), BackgroundColorSpan.class);
        if (spans.length == 0) return null;
        int first = ssb.length();
        for (BackgroundColorSpan sp : spans) first = Math.min(first, ssb.getSpanStart(sp));
        final int idx = first;
        scrollView.postDelayed(() -> {
            Layout l = tv.getLayout();
            if (l == null) return;
            int y = topIn(tv) + l.getLineTop(l.getLineForOffset(idx)) - dp(80);
            scrollView.scrollTo(0, Math.max(0, y));
        }, 120);
        return tv;
    }

    private TextView smallTool(String s) {
        TextView b = button(s, card, neutralBorder, ink, 10, 15);
        b.setPadding(dp(4), 0, dp(4), 0);
        return b;
    }

    private LinearLayout.LayoutParams toolLp(float w) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(40), w);
        lp.setMarginStart(dp(3));
        lp.setMarginEnd(dp(3));
        return lp;
    }

    private void changeFont(int delta) {
        fontSp = clamp(fontSp + delta, FONT_MIN, FONT_MAX);
        prefs.edit().putFloat("font", fontSp).apply();
        toast("حجم الخط: " + Math.round(fontSp));
        refreshKeepingScroll();
    }

    private void goPage(Screen sc, int pno) {
        LibraryDb.BookRow b = lib.book(sc.book);
        if (b == null) return;
        if (pno < 0) { toast("هذه أول صفحة"); return; }
        if (pno >= b.pages) { toast("هذه آخر صفحة"); return; }
        if (ttsOn) { try { tts.stop(); } catch (Exception ignored) { } }
        sc.pno = pno;
        sc.scrollY = 0;
        sc.highlight = "";
        sc.focusDone = false;
        render(sc);
    }

    private void gotoDialog(Screen sc, LibraryDb.BookRow b) {
        LinearLayout v = dialogBox("الانتقال إلى صفحة");
        final int[] mode = {0};
        TextView info = text("ترتيب الصفحة في الكتاب: من 1 إلى " + b.pages, 13, muted, false);
        EditText part = dialogInput("الجزء (اختياري)", "");
        part.setInputType(InputType.TYPE_CLASS_NUMBER);
        part.setVisibility(View.GONE);
        EditText num = dialogInput("رقم الصفحة", "");
        num.setInputType(InputType.TYPE_CLASS_NUMBER);
        v.addView(segmented(new String[]{"ترتيب الصفحة", "رقم المطبوع"}, 0, null), withBottom(matchWrap(), 8));
        LinearLayout seg = (LinearLayout) v.getChildAt(v.getChildCount() - 1);
        for (int i = 0; i < seg.getChildCount(); i++) {
            final int idx = i;
            seg.getChildAt(i).setOnClickListener(x -> {
                mode[0] = idx;
                for (int k = 0; k < seg.getChildCount(); k++) {
                    TextView t = (TextView) seg.getChildAt(k);
                    boolean on = k == idx;
                    t.setBackground(roundBox(on ? solid : card, on ? solid : neutralBorder, 10));
                    t.setTextColor(on ? onSolid : text);
                }
                part.setVisibility(idx == 1 ? View.VISIBLE : View.GONE);
                info.setText(idx == 1 ? "رقم الصفحة كما في الكتاب المطبوع (والجزء إن كان متعدد الأجزاء)" : "ترتيب الصفحة في الكتاب: من 1 إلى " + b.pages);
            });
        }
        v.addView(info, withBottom(matchWrap(), 6));
        v.addView(part, withBottom(matchWrap(), 6));
        v.addView(num, withBottom(matchWrap(), 12));
        AlertDialog dlg = new AlertDialog.Builder(this).setView(v).create();
        TextView ok = button("انتقال", solid, solid, onSolid, 10, 15);
        ok.setOnClickListener(x -> {
            String s = num.getText().toString().trim();
            if (s.isEmpty()) return;
            int target;
            if (mode[0] == 0) {
                try { target = Integer.parseInt(s) - 1; } catch (Exception e) { return; }
            } else {
                target = lib.findPrinted(b.id, part.getText().toString().trim(), s);
                if (target < 0) { toast("لم أجد هذه الصفحة في الكتاب"); return; }
            }
            dlg.dismiss();
            goPage(sc, Math.max(0, Math.min(b.pages - 1, target)));
        });
        v.addView(ok, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(46)));
        showDialog(dlg);
    }

    private void readerMenu(Screen sc, LibraryDb.BookRow b) {
        List<String> labels = new ArrayList<>();
        List<Runnable> acts = new ArrayList<>();
        labels.add("📋 نسخ الصفحة مع التوثيق"); acts.add(() -> { copyText(citation(b, sc.pno, true)); toast("نُسخت الصفحة ✓"); });
        labels.add("↗ مشاركة الصفحة"); acts.add(() -> share(citation(b, sc.pno, false)));
        labels.add("🔍 بحث في هذا الكتاب"); acts.add(() -> searchInBook(b.id));
        labels.add("🔢 الانتقال إلى صفحة"); acts.add(() -> gotoDialog(sc, b));
        labels.add("🎧 إرسال إلى ElevenReader"); acts.add(() -> exportDialog(b.id, sc.pno));
        if (aj3ScanUrl(b, sc.pno) != null) { labels.add(0, "📄 الصفحة المصوّرة (الأصل)"); acts.add(0, () -> openScan(b, sc.pno)); }
        boolean sf = prefs.getBoolean("show_foot", true);
        labels.add(sf ? "🙈 إخفاء الحواشي" : "👁 إظهار الحواشي");
        acts.add(() -> { prefs.edit().putBoolean("show_foot", !sf).apply(); refreshKeepingScroll(); });
        boolean dc = prefs.getBoolean("diac", true);
        labels.add(dc ? "إخفاء التشكيل" : "إظهار التشكيل");
        acts.add(() -> { prefs.edit().putBoolean("diac", !dc).apply(); refreshKeepingScroll(); });
        labels.add("🎨 مظهر الصفحة: الورق والألوان والإطار"); acts.add(this::lookSheet);
        labels.add("Aa الخط والتنسيق الآلي والمحاذاة"); acts.add(() -> textPanel(0));
        int tm = prefs.getInt("turn_mode", 0);
        labels.add("📜 طريقة القراءة: " + new String[]{"صفحات", "تمرير متصل", "تمرير آلي"}[Math.max(0, Math.min(2, tm))]);
        acts.add(() -> {
            List<String> l = new ArrayList<>();
            List<Runnable> a = new ArrayList<>();
            String[] modes = {"صفحات (تقليب)", "تمرير متصل", "تمرير آلي بطيء"};
            for (int i = 0; i < modes.length; i++) {
                final int k = i;
                l.add((tm == i ? "✓ " : "   ") + modes[i]);
                a.add(() -> { prefs.edit().putInt("turn_mode", k).apply(); autoOn = k == 2; refreshKeepingScroll(); });
            }
            showSheet("طريقة القراءة", l, a);
        });
        labels.add("☀ السطوع"); acts.add(this::brightnessDialog);
        labels.add("⤢ وضع التركيز (ملء الشاشة)"); acts.add(() -> setFocusMode(true));
        labels.add("ℹ️ بطاقة الكتاب"); acts.add(() -> { Screen s = new Screen(INFO); s.book = b.id; navigate(s); });
        labels.add("🛠 أدوات الكتاب: تحرير، فهرسة، تنظيف، فرز…"); acts.add(() -> bookTools(b.id, sc.pno));
        showSheet(b.title, labels, acts);
    }

    private String citation(LibraryDb.BookRow b, int pno, boolean withFoot) {
        Book.Page p = lib.page(b.id, pno);
        StringBuilder sb = new StringBuilder(p.body.trim());
        if (withFoot && !p.foot.trim().isEmpty()) sb.append("\n__________\n").append(p.foot.trim());
        sb.append("\n\n[").append(b.title);
        if (!b.author.isEmpty()) sb.append(" — ").append(b.author);
        sb.append("، ").append(p.part.isEmpty() ? "" : "ج" + p.part + " ").append("ص").append(p.page).append("]");
        return sb.toString();
    }

    // ======================================================================
    // الفهرس
    // ======================================================================
    private View renderToc(Screen sc) {
        LibraryDb.BookRow b = lib.book(sc.book);
        if (b == null) { goBack(); return null; }
        headerTitle.setText("الفهرس: " + b.title);
        List<Book.Toc> toc = tocOf(b.id);
        TextView kind = text(toc.size() + " عنوانًا — " + tocLabel(b.tocKind), 12.5f, muted, false);
        kind.setPadding(dp(4), 0, dp(4), dp(6));
        if (golden()) {
            LinearLayout hr = newLin();
            hr.setOrientation(LinearLayout.HORIZONTAL); hr.setBaselineAligned(false);
            hr.setGravity(Gravity.CENTER_VERTICAL);
            hr.addView(kind, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            hr.addView(iconView("filter", ink, 40, 9, "طريقة عرض الفهرس", v -> {
                List<String> l = new ArrayList<>();
                List<Runnable> a = new ArrayList<>();
                String[] vs = {"كلاسيكي", "بطاقات", "قائمة"};
                for (int i = 0; i < vs.length; i++) {
                    final int k = i;
                    l.add((tocView() == i ? "✓ " : "   ") + vs[i]);
                    a.add(() -> { prefs.edit().putInt("toc_view", k).apply(); sc.focusDone = false; refreshKeepingScroll(); });
                }
                l.add("☰ إعادة الفهرسة (اقتراح فهارس)"); a.add(() -> startReindex(b.id));
                l.add("✎ تحرير الفهرس"); a.add(() -> editToc(b.id));
                showSheet("عرض الفهرس", l, a);
            }));
            contentContainer.addView(hr);
            tocChipsBar(sc, b);
        } else {
            contentContainer.addView(kind);
            contentContainer.addView(segmented(new String[]{"كلاسيكي", "بطاقات", "قائمة"}, tocView(),
                    i -> { prefs.edit().putInt("toc_view", i).apply(); sc.focusDone = false; refreshKeepingScroll(); }), withBottom(matchWrap(), 8));
            contentContainer.addView(segmented(new String[]{"إعادة الفهرسة", "تحرير الفهرس"}, -1,
                    i -> { if (i == 0) startReindex(b.id); else editToc(b.id); }), withBottom(matchWrap(), 8));
        }
        final LinearLayout box = newLin();
        box.setOrientation(LinearLayout.VERTICAL);
        if (toc.size() > 12 || golden() && toc.size() > 0) {
            EditText filter = new EditText(this);
            filter.setHint("ابحث في العناوين…");
            filter.setText(sc.filter);
            filter.setSingleLine(true);
            size(filter, 15);
            filter.setTextColor(text);
            filter.setHintTextColor(muted);
            filter.setPadding(dp(12), dp(8), dp(12), dp(8));
            filter.setBackground(roundBox(card, inputBorder, 12));
            if (golden()) {
                filter.setBackground(roundBox(inputBg, inputBorder, 22));
                filter.setPadding(dp(14), dp(8), dp(14), dp(8));
                Vec.Icon si = new Vec.Icon("search", muted, 1.7f);
                si.setBounds(0, 0, dp(20), dp(20));
                filter.setCompoundDrawablesRelative(si, null, null, null);
                filter.setCompoundDrawablePadding(dp(8));
            }
            filter.addTextChangedListener(watcher(s -> {
                sc.filter = s;
                handler.removeCallbacksAndMessages("toc");
                handler.postAtTime(() -> fillToc(box, sc, b, toc), "toc", android.os.SystemClock.uptimeMillis() + 250);
            }));
            contentContainer.addView(filter, withBottom(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(46)), 8));
        }
        contentContainer.addView(box);
        return fillToc(box, sc, b, toc);
    }

    private View fillToc(LinearLayout box, Screen sc, LibraryDb.BookRow b, List<Book.Toc> toc) {
        box.removeAllViews();
        int cur = tocIndexAt(toc, sc.pno);
        String f = Arabic.indexForm(sc.filter);
        List<Integer> idx = new ArrayList<>();
        int start = 0, end = toc.size();
        if (f.isEmpty()) {
            if (sc.tocStart < 0) sc.tocStart = Math.max(0, cur - 20);
            start = Math.max(0, Math.min(sc.tocStart, toc.size() - 1));
            end = Math.min(toc.size(), start + TOC_WINDOW);
            for (int i = start; i < end; i++) idx.add(i);
        } else {
            for (int i = 0; i < toc.size() && idx.size() < TOC_WINDOW; i++)
                if (Arabic.indexForm(toc.get(i).title).contains(f)) idx.add(i);
        }
        if (f.isEmpty() && start > 0) {
            TextView up = button("↑ العناوين السابقة", card, neutralBorder, text, 10, 14);
            up.setOnClickListener(v -> { sc.tocStart = Math.max(0, sc.tocStart - TOC_WINDOW); fillToc(box, sc, b, toc); scrollView.scrollTo(0, 0); });
            box.addView(up, withBottom(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(42)), 6));
        }
        View focus = null;
        if (toc.isEmpty()) box.addView(text("لا فهرس لهذا الكتاب.", 15, muted, false));
        int tv0 = tocView();
        if (tv0 == 1) { focus = tocCards(box, sc, toc, idx, cur, b.id); idx = new ArrayList<>(); }
        int num = 0;
        if (tv0 == 0 && !idx.isEmpty()) for (int i = 0; i < idx.get(0); i++) if (toc.get(i).level == 1) num++;
        for (int i : idx) {
            if (tv0 == 0) {
                Book.Toc t0 = toc.get(i);
                if (t0.level == 1) num++;
                if (golden() && t0.level == 1 && box.getChildCount() > 0)
                    box.addView(divider(), new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, dp(1))));
                View r = tocRowClassic(t0, num, i == cur, b.id);
                box.addView(r, matchWrap());
                if (i == cur) focus = r;
                continue;
            }
            Book.Toc t = toc.get(i);
            boolean here = i == cur;
            TextView tv = new TextView(this);
            tv.setText((t.level == 1 ? "◆ " : t.level == 2 ? "• " : "◦ ") + t.title);
            size(tv, t.level == 1 ? 16 : 15);
            if (fontScope >= 1 && readingFace != null) tv.setTypeface(readingFace, t.level == 1 ? Typeface.BOLD : Typeface.NORMAL);
            else tv.setTypeface(uiFace(), t.level == 1 ? Typeface.BOLD : Typeface.NORMAL);
            tv.setTextColor(here ? onSoft : t.level == 1 ? ink : text);
            int indent = Math.min(5, t.level - 1) * 16;
            tv.setPadding(dp(10 + indent), dp(9), dp(10), dp(9));
            tv.setBackground(rippleBox(here ? soft : Color.TRANSPARENT, here ? accentStroke() : Color.TRANSPARENT, 8, ink));
            final int pno = t.page;
            tv.setOnClickListener(v -> openFromToc(b.id, pno));
            box.addView(tv, matchWrap());
            if (here) focus = tv;
        }
        final int endF = end;
        if (f.isEmpty() && end < toc.size()) {
            TextView down = button("↓ العناوين التالية", card, neutralBorder, text, 10, 14);
            down.setOnClickListener(v -> { sc.tocStart = endF; fillToc(box, sc, b, toc); scrollView.scrollTo(0, 0); });
            box.addView(down, withTop(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(42)), 6));
        }
        return focus;
    }

    private void openFromToc(long book, int pno) {
        Screen prev = backStack.peek();
        if (prev != null && prev.type == READ && prev.book == book) {
            backStack.pop();
            current = prev;
            prev.pno = pno;
            prev.scrollY = 0;
            prev.highlight = "";
            render(prev);
        } else openBook(book, pno, "");
    }

    // ======================================================================
    // البحث
    // ======================================================================
    private static List<String> splitWords(String q) {
        List<String> out = new ArrayList<>();
        if (q == null) return out;
        for (String w : q.trim().split("\\s+")) if (!w.isEmpty() && !w.startsWith("-") && !w.startsWith("−")) out.add(w.replace("\"", ""));
        return out;
    }

    private void searchInBook(long id) {
        LibraryDb.BookRow b = lib.book(id);
        if (b == null) return;
        inputDialog("بحث في: " + b.title, "كلمة أو عبارة", "", q -> {
            Search s = newSearch(q);
            s.scopeBook = id;
            s.scopeLabel = "كتاب: " + b.title;
            runSearchAsync(s);
        });
    }

    /** «عبارة» متصلة، و| أو «أو» للبدائل، و+ للإلزام، و− للاستبعاد (يُستبعد بعد البحث) */
    static String advancedFts(String raw, boolean whole, boolean bodyOnly) {
        String col = bodyOnly ? "b:" : "";
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("\"([^\"]+)\"|\\||\\S+").matcher(raw.replace('«', '"').replace('»', '"').replace('“', '"').replace('”', '"'));
        StringBuilder q = new StringBuilder();
        boolean or = false;
        while (m.find()) {
            String tok = m.group();
            if (tok.equals("|") || tok.equals("أو")) { or = q.length() > 0; continue; }
            String part;
            if (m.group(1) != null) {
                String n = Arabic.indexForm(m.group(1)).trim();
                if (n.isEmpty()) continue;
                part = col + "\"" + n + "\"";
            } else {
                if (tok.startsWith("-") || tok.startsWith("−")) continue;
                if (tok.startsWith("+")) tok = tok.substring(1);
                StringBuilder w = new StringBuilder();
                for (String x : Arabic.indexForm(tok).split(" ")) if (!x.isEmpty()) w.append(w.length() > 0 ? " " : "").append(col).append(x).append(whole ? "" : "*");
                if (w.length() == 0) continue;
                part = w.toString();
            }
            if (q.length() > 0) q.append(or ? " OR " : " ");
            q.append(part);
            or = false;
        }
        return q.length() == 0 ? null : q.toString();
    }

    private Search newSearch(String raw) {
        Search s = new Search();
        s.query = raw;
        s.exact = optExact; s.any = optAny && !optExact; s.whole = optWhole; s.bodyOnly = optBodyOnly;
        s.smart = !s.exact && !s.any;
        for (String w : raw.trim().split("\\s+")) {
            if ((w.startsWith("-") || w.startsWith("−")) && w.length() > 1) s.negatives.add(w.substring(1));
            else if (!w.isEmpty()) s.words.add(w);
        }
        return s;
    }

    private void doSearch() {
        if (busyWork || searchInput == null) return;
        String raw = searchInput.getText().toString().trim();
        homeQuery = raw;
        if (raw.isEmpty()) { toast("اكتب كلمة أو عبارة للبحث"); return; }
        hideKeyboard();
        addHistory(raw);
        Search s = newSearch(raw);
        if (optAdv) {
            s.fts = advancedFts(raw, optWhole, optBodyOnly);
            s.words.clear();
            for (String w : raw.replace("\"", " ").replace("|", " ").split("\\s+"))
                if (!w.isEmpty() && !w.equals("أو") && !w.startsWith("-") && !w.startsWith("−")) s.words.add(w.startsWith("+") ? w.substring(1) : w);
            if (s.fts == null) { toast("اكتب كلمة واحدة على الأقل دون علامة ناقص"); return; }
        }
        if (optCat >= 0) { s.scopeCat = optCat; s.scopeLabel = "قسم: " + lib.catName(optCat); }
        runSearchAsync(s);
    }

    private void runSearchAsync(Search s) {
        if (s.words.isEmpty()) { toast("اكتب كلمة واحدة على الأقل دون علامة ناقص"); return; }
        setBusy("⏳  جارٍ البحث…");
        new Thread(() -> {
            runSearch(s);
            runOnUiThread(() -> {
                setBusy(null);
                if (s.error != null) { toast(s.error); return; }
                Screen sc = new Screen(RESULTS);
                sc.search = s;
                navigate(sc);
            });
        }).start();
    }

    private void runSearch(Search s) {
        long t0 = System.currentTimeMillis();
        StringBuilder q = new StringBuilder();
        List<String> norm = new ArrayList<>();
        for (String w : s.words) for (String part : Arabic.indexForm(w).split(" ")) if (!part.isEmpty()) norm.add(part);
        if (norm.isEmpty()) { s.error = "اكتب حروفًا أو أرقامًا للبحث"; return; }
        String col = s.bodyOnly ? "b:" : "";
        if (s.fts != null) q.append(s.fts);
        else if (s.exact) q.append(col).append('"').append(TextUtils.join(" ", norm)).append('"');
        else {
            for (String w : norm) {
                if (q.length() > 0) q.append(s.any ? " OR " : " ");
                q.append(col).append(w).append(s.whole ? "" : "*");
            }
        }
        String filter = null;
        if (s.scopeBook >= 0) filter = "(" + s.scopeBook + ")";
        else if (s.scopeIds != null && !s.scopeIds.isEmpty()) filter = "(" + TextUtils.join(",", s.scopeIds) + ")";
        else if (s.scopeCat >= 0) filter = "(SELECT id FROM books WHERE cat = " + s.scopeCat + ")";
        List<long[]> rows;
        try {
            rows = lib.search(q.toString(), filter, MAX_HITS + 1);
        } catch (Exception e) {
            s.error = "تنبيه في البحث: " + e.getMessage();
            return;
        }
        if (rows.size() > MAX_HITS) { s.capped = true; rows = rows.subList(0, MAX_HITS); }
        List<String> negs = new ArrayList<>();
        for (String n : s.negatives) { String nn = Arabic.indexForm(n); if (!nn.isEmpty()) negs.add(nn); }
        Map<Long, Group> groups = new LinkedHashMap<>();
        Map<Long, String> titles = new HashMap<>();
        for (long[] r : rows) {
            if (!negs.isEmpty()) {
                Object[] pg = lib.pageById(r[0]);
                if (pg == null) continue;
                String t = Arabic.indexForm(pg[2] + " " + pg[3]);
                boolean bad = false;
                for (String n : negs) if ((" " + t + " ").contains(" " + n)) { bad = true; break; }
                if (bad) continue;
            }
            Group g = groups.get(r[1]);
            if (g == null) {
                String title = titles.get(r[1]);
                if (title == null) { LibraryDb.BookRow b = lib.book(r[1]); title = b == null ? "؟" : b.title; titles.put(r[1], title); }
                g = new Group(r[1], title);
                groups.put(r[1], g);
            }
            g.hits.add(new long[]{r[0], r[2]});
            s.hits++;
        }
        s.groups.addAll(groups.values());
        if (s.smart && !s.exact && !s.any && s.fts == null && s.words.size() > 1 && !s.groups.isEmpty()) smartRank(s, s.scopeCat >= 0 || s.scopeIds != null ? 1500 : 600);
        s.ms = System.currentTimeMillis() - t0;
    }

    /** الترتيب الذكي: الصفحات التي جاءت فيها الكلمات متتالية أولًا، ثم الأقرب، والكتب بحسب أفضل صفحاتها */
    private void smartRank(Search s, int budget) {
        final Map<Long, Integer> best = new HashMap<>();
        int left = budget;
        for (Group g : s.groups) {
            final Map<long[], Integer> sc = new HashMap<>();
            int b = 0;
            for (long[] h : g.hits) {
                int v = 0;
                if (left-- > 0) { Object[] pg = lib.pageById(h[0]); if (pg != null) v = phraseScore(pg[2] + " " + pg[3], s.query); }
                sc.put(h, v);
                b = Math.max(b, v);
            }
            java.util.Collections.sort(g.hits, (x, y) -> sc.get(y) - sc.get(x));
            best.put(g.book, b);
        }
        java.util.Collections.sort(s.groups, (x, y) -> best.get(y.book) - best.get(x.book));
    }

    private void renderResults(Screen sc) {
        Search s = sc.search;
        headerTitle.setText("نتائج: " + s.query);
        String opts = (s.exact ? "عبارة متصلة" : s.any ? "أي كلمة" : "كل الكلمات") + (s.whole ? " • الكلمة كاملة" : "")
                + (s.bodyOnly ? " • المتن فقط" : "");
        TextView sum = text(s.hits + " صفحة مطابقة في " + s.groups.size() + " كتابًا" + (s.capped ? " (أول " + MAX_HITS + " فقط — ضيّق البحث)" : "")
                + "\n" + s.scopeLabel + " • " + opts + " • " + s.ms + " ملّي ثانية", 13, muted, false);
        sum.setLineSpacing(dp(3), 1f);
        sum.setPadding(dp(4), 0, dp(4), dp(10));
        contentContainer.addView(sum);
        if (s.groups.isEmpty()) {
            TextView e = text("لا نتائج. جرّب كلمة أقل، أو ألغِ «الكلمة كاملة» أو «عبارة متصلة».", 15, muted, false);
            e.setGravity(Gravity.CENTER);
            e.setPadding(0, dp(30), 0, 0);
            contentContainer.addView(e);
            return;
        }
        int pages = Math.max(1, (s.groups.size() + GROUPS_PAGE - 1) / GROUPS_PAGE);
        int pg = Math.min(sc.page, pages - 1);
        for (int i = pg * GROUPS_PAGE; i < Math.min(s.groups.size(), (pg + 1) * GROUPS_PAGE); i++) {
            Group g = s.groups.get(i);
            LinearLayout c = cardBox();
            LinearLayout head = newLin();
            head.setOrientation(LinearLayout.HORIZONTAL); head.setBaselineAligned(false);
            head.setGravity(Gravity.CENTER_VERTICAL);
            TextView t = titleText(g.title, 16);
            t.setMaxLines(2);
            head.addView(t, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            head.addView(badge(String.valueOf(g.hits.size())));
            c.addView(head, withBottom(matchWrap(), 4));
            boolean open = sc.expanded.contains(g.book);
            int shown = open ? Math.min(g.hits.size(), 60) : Math.min(HITS_SHOWN, g.hits.size());
            for (int k = 0; k < shown; k++) c.addView(hitView(g, g.hits.get(k), s));
            if (g.hits.size() > HITS_SHOWN) {
                TextView more = button(open ? "▲ إخفاء" : "▼ المزيد (" + (g.hits.size() - HITS_SHOWN) + ")", soft, soft, onSoft, 10, 13.5f);
                more.setOnClickListener(v -> { if (open) sc.expanded.remove(g.book); else sc.expanded.add(g.book); refreshKeepingScroll(); });
                c.addView(more, withTop(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(38)), 6));
                if (open && g.hits.size() > 60) {
                    TextView hint = text("يظهر أول 60 موضعًا. لبقية المواضع ابحث داخل الكتاب نفسه.", 12, muted, false);
                    c.addView(hint);
                }
            }
            contentContainer.addView(c);
        }
        if (pages > 1) contentContainer.addView(pager(pages, pg, p -> { sc.page = p; sc.scrollY = 0; refreshKeepingScroll(); }));
    }

    private View hitView(Group g, long[] hit, Search s) {
        LinearLayout box = newLin();
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(8), dp(8), dp(8), dp(8));
        box.setBackground(rippleBox(Color.TRANSPARENT, Color.TRANSPARENT, 8, ink));
        Object[] pg = lib.pageById(hit[0]);
        if (pg == null) return box;
        String body = (String) pg[2], foot = (String) pg[3];
        String[] sn = snippet(body, s.words);
        boolean inFoot = false;
        if (sn == null) { sn = snippet(foot, s.words); inFoot = sn != null; }
        if (sn == null) sn = new String[]{shorten(body.replace('\n', ' '), 160)};
        String where = (((String) pg[4]).isEmpty() ? "" : "ج" + pg[4] + " ") + "ص " + pg[5] + (inFoot ? "  •  في الحاشية" : "");
        TextView w = text(where, 12, accentStroke(), true);
        box.addView(w);
        SpannableStringBuilder ssb = new SpannableStringBuilder(sn[0]);
        highlight(ssb, sn[0], s.words);
        TextView tv = new TextView(this);
        tv.setText(ssb);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, Math.min(fontSp, 19) * ui * Math.min(sysScale, 1.3f));
        tv.setTextColor(text);
        if (readingFace != null) tv.setTypeface(readingFace);
        tv.setLineSpacing(dp(4), 1f);
        box.addView(tv);
        String hl = s.exact ? s.query.replaceAll("[\\-−]\\S+", "").trim() : TextUtils.join(" ", s.words);
        final String hq = s.exact ? hl : hl;
        box.setOnClickListener(v -> openBook(g.book, (int) hit[1], s.exact ? "\"" + hq + "\"" : hq));
        LinearLayout.LayoutParams lp = matchWrap();
        lp.topMargin = dp(2);
        box.setLayoutParams(lp);
        return box;
    }

    /** مقطع حول أول تطابق: {النص} أو null */
    private String[] snippet(String txt, List<String> words) {
        if (txt == null || txt.isEmpty()) return null;
        int best = -1, bestEnd = -1;
        for (String w : words) {
            try {
                Matcher m = Pattern.compile(Arabic.flexibleRegex(w)).matcher(txt);
                if (m.find() && (best < 0 || m.start() < best)) { best = m.start(); bestEnd = m.end(); }
            } catch (Exception ignored) { }
        }
        if (best < 0) return null;
        int a = Math.max(0, best - 90), b = Math.min(txt.length(), bestEnd + 140);
        while (a > 0 && a > best - 120 && !Character.isWhitespace(txt.charAt(a))) a--;
        while (b < txt.length() && b < bestEnd + 170 && !Character.isWhitespace(txt.charAt(b))) b++;
        String s = (a > 0 ? "… " : "") + txt.substring(a, b).replace('\n', ' ').trim() + (b < txt.length() ? " …" : "");
        return new String[]{s};
    }

    // ======================================================================
    // العلامات
    // ======================================================================
    private void renderMarks() {
        headerTitle.setText("العلامات");
        List<Object[]> ms = lib.marks();
        if (ms.isEmpty()) {
            TextView e = text("لا علامات بعد.\nفي أثناء القراءة اضغط ☆ لتعليم الصفحة، وتجدها هنا.", 15, muted, false);
            e.setGravity(Gravity.CENTER);
            e.setPadding(0, dp(40), 0, 0);
            e.setLineSpacing(dp(4), 1f);
            contentContainer.addView(e);
            return;
        }
        for (Object[] m : ms) {
            final long id = (Long) m[0], book = (Long) m[1];
            final int pno = (Integer) m[2];
            Book.Page p = lib.page(book, pno);
            LinearLayout row = newLin();
            row.setOrientation(LinearLayout.HORIZONTAL); row.setBaselineAligned(false);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setBackground(surface(12, true));
            row.setPadding(dp(12), dp(10), dp(6), dp(10));
            LinearLayout txt = newLin();
            txt.setOrientation(LinearLayout.VERTICAL);
            txt.addView(titleText("⭐ " + m[4], 15));
            txt.addView(text((p.part.isEmpty() ? "" : "ج" + p.part + " ") + "ص " + p.page + "  •  " + shorten(p.body.replace('\n', ' '), 90), 12.5f, muted, false));
            String note = (String) m[3];
            if (note != null && !note.isEmpty()) txt.addView(text("📝 " + note, 13, text, false));
            row.addView(txt, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            TextView del = iconButton("🗑", muted);
            del.setContentDescription("حذف العلامة");
            del.setOnClickListener(v -> { lib.deleteMark(id); refreshKeepingScroll(); });
            row.addView(del);
            row.setOnClickListener(v -> openBook(book, pno, ""));
            contentContainer.addView(row, withBottom(matchWrap(), 7));
        }
    }

    // ======================================================================
    // الأقسام
    // ======================================================================
    private void moveCat(List<LibraryDb.Cat> list, int pos, int dir) {
        int to = pos + dir;
        if (pos < 0 || to < 0 || to >= list.size()) return;
        List<Long> ids = new ArrayList<>();
        for (LibraryDb.Cat c : list) ids.add(c.id);
        java.util.Collections.swap(ids, pos, to);
        lib.reorderCats(ids);
        refreshKeepingScroll();
    }

    private void renderCats() {
        headerTitle.setText("الأقسام");
        TextView add = button("➕ قسم جديد", accent, accent, onAccent, 12, 15);
        add.setOnClickListener(v -> inputDialog("قسم جديد", "اسم القسم", "", n -> { lib.addCat(n); refreshKeepingScroll(); }));
        contentContainer.addView(add, withBottom(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(48)), 10));
        contentContainer.addView(labelSmall("رتّب الأقسام بالسهمين ▲ ▼؛ بهذا الترتيب تظهر في الرئيسية والمكتبة وقوائم الاختيار."));
        final List<LibraryDb.Cat> allCats = lib.cats();
        for (LibraryDb.Cat c : allCats) {
            LinearLayout row = newLin();
            row.setOrientation(LinearLayout.HORIZONTAL); row.setBaselineAligned(false);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setBackground(surface(12, true));
            row.setPadding(dp(12), dp(4), dp(4), dp(4));
            TextView n = text("🗂 " + c.name + "   (" + c.count + ")", 15, text, true);
            row.addView(n, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            final int pos = allCats.indexOf(c);
            TextView up = iconButton("▲", ink);
            up.setContentDescription("رفع");
            up.setAlpha(pos > 0 ? 1f : 0.25f);
            up.setOnClickListener(v -> moveCat(allCats, pos, -1));
            TextView dn = iconButton("▼", ink);
            dn.setContentDescription("إنزال");
            dn.setAlpha(pos < allCats.size() - 1 ? 1f : 0.25f);
            dn.setOnClickListener(v -> moveCat(allCats, pos, 1));
            row.addView(up);
            row.addView(dn);
            TextView ren = iconButton("✎", ink);
            ren.setContentDescription("إعادة التسمية");
            ren.setOnClickListener(v -> inputDialog("إعادة تسمية القسم", "اسم القسم", c.name, nn -> { lib.renameCat(c.id, nn); refreshKeepingScroll(); }));
            row.addView(ren);
            if (!c.name.equals(LibraryDb.PENDING)) {
                TextView del = iconButton("🗑", muted);
                del.setContentDescription("حذف القسم");
                del.setOnClickListener(v -> confirmDelete("حذف القسم", "يُحذف القسم «" + c.name + "»، وتنتقل كتبه (" + c.count
                        + ") إلى «" + LibraryDb.PENDING + "» ولا تُحذف.", "حذف القسم", () -> { lib.deleteCat(c.id); refreshKeepingScroll(); }));
                row.addView(del);
            }
            row.setOnClickListener(v -> { Screen s = new Screen(BOOKS); s.cat = c.id; navigate(s); });
            contentContainer.addView(row, withBottom(matchWrap(), 7));
        }
    }

    // ======================================================================
    // الاستيراد
    // ======================================================================
    // ======================================================================
    // اختيار القسم بعجلة مختصرة: تصعد وتنزل، ثم «موافق» (بدل القائمة الطويلة)
    // ======================================================================
    interface CatDone { void done(long cat); }

    private void pickCategory(String title, long preselect, boolean laterOption, CatDone done) {
        List<LibraryDb.Cat> cats = new ArrayList<>();
        for (LibraryDb.Cat c : lib.cats()) if (!c.name.equals(LibraryDb.PENDING)) cats.add(c);
        List<String> names = new ArrayList<>();
        List<Long> ids = new ArrayList<>();
        if (laterOption) { names.add("⏳ أختار القسم لاحقًا"); ids.add(lib.pendingCat()); }
        for (LibraryDb.Cat c : cats) { names.add(c.name); ids.add(c.id); }
        LinearLayout v = dialogBox(title);
        android.widget.NumberPicker np = new android.widget.NumberPicker(this);
        np.setMinValue(0);
        np.setMaxValue(Math.max(0, names.size() - 1));
        np.setDisplayedValues(names.toArray(new String[0]));
        np.setWrapSelectorWheel(false);
        np.setDescendantFocusability(android.widget.NumberPicker.FOCUS_BLOCK_DESCENDANTS);
        int sel = Math.max(0, ids.indexOf(preselect));
        np.setValue(sel);
        if (Build.VERSION.SDK_INT >= 29) {
            np.setTextColor(text);
            np.setTextSize(dp(17));
            np.setSelectionDividerHeight(Math.max(1, dp(1.5f)));
        } else {
            try {
                java.lang.reflect.Field f = android.widget.NumberPicker.class.getDeclaredField("mSelectorWheelPaint");
                f.setAccessible(true);
                ((android.graphics.Paint) f.get(np)).setColor(text);
                for (int i = 0; i < np.getChildCount(); i++) if (np.getChildAt(i) instanceof EditText) ((EditText) np.getChildAt(i)).setTextColor(text);
            } catch (Exception ignored) { }
        }
        LinearLayout.LayoutParams nl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(200));
        nl.bottomMargin = dp(12);
        v.addView(np, nl);
        AlertDialog dlg = new AlertDialog.Builder(this).setView(v).create();
        LinearLayout row = newLin();
        row.setOrientation(LinearLayout.HORIZONTAL); row.setBaselineAligned(false);
        TextView ok = button("موافق", solid, solid, onSolid, 12, 15);
        TextView add = button("➕ جديد", card, neutralBorder, text, 12, 14);
        TextView cancel = button("إلغاء", card, neutralBorder, muted, 12, 14);
        row.addView(ok, weighted(46, 0, 4));
        row.addView(add, weighted(46, 4, 4));
        row.addView(cancel, weighted(46, 4, 0));
        v.addView(row);
        ok.setOnClickListener(x -> { dlg.dismiss(); if (!ids.isEmpty()) done.done(ids.get(np.getValue())); });
        add.setOnClickListener(x -> { dlg.dismiss(); inputDialog("قسم جديد", "اسم القسم", "", n -> done.done(lib.addCat(n))); });
        cancel.setOnClickListener(x -> dlg.dismiss());
        showDialog(dlg);
    }

    private void askImport() {
        pickCategory("إلى أي قسم تُضاف الكتب؟", -1, true, c -> { pendingCat = c; pickFiles(); });
    }

    private void pickFiles() {
        try { importLauncher.launch(new String[]{"*/*"}); }
        catch (ActivityNotFoundException e) { toast("لا يوجد مدير ملفات في الهاتف"); }
    }

    /** كتب وصلت من تطبيق آخر (فتح بـ… أو مشاركة) */
    private boolean handleIncoming(Intent in) {
        if (in == null) return false;
        List<Uri> uris = new ArrayList<>();
        String cp = in.getStringExtra("yt_capture"); // نص التقط من صفحة الفيديو
        if (cp != null) {
            in.removeExtra("yt_capture");
            String body = "";
            try (InputStream is = new java.io.FileInputStream(cp)) { body = new String(readAll(is), StandardCharsets.UTF_8); } catch (Exception ignored) { }
            long cat = in.getLongExtra("yt_cat", -1);
            if (cat < 0) {
                cat = lib.pendingCat();
                for (String f : ytFolders()) { try { cat = Long.parseLong(f); break; } catch (Exception ignored) { } }
            }
            manualTranscript(cat, in.getStringExtra("yt_url"), in.getStringExtra("yt_title"), body);
            return true;
        }
        String ip = in.getStringExtra("import_path"); // نتيجة من أدوات arabi.tools
        if (ip != null) {
            in.removeExtra("import_path");
            File f = new File(ip);
            if (f.exists() && f.getName().toLowerCase(Locale.ROOT).endsWith(".pdf")) {
                File pdir = new File(getExternalFilesDir(null), "pdf");
                //noinspection ResultOfMethodCallIgnored
                pdir.mkdirs();
                File dst = new File(pdir, f.getName());
                if (!f.renameTo(dst)) dst = f;
                toast("حُفظ PDF في هاتفك");
                openPdf(dst);
                return true;
            }
            if (f.exists()) {
                List<Uri> one = new ArrayList<>();
                one.add(Uri.fromFile(f));
                long ac = arabiCat();
                toast("يُستورد «" + f.getName() + "» إلى قسم «" + lib.catName(ac) + "»");
                startImport(one, ac);
                return true;
            }
        }
        String a = in.getAction();
        if (Intent.ACTION_VIEW.equals(a) && in.getData() != null) uris.add(in.getData());
        else if (Intent.ACTION_SEND.equals(a)) {
            Uri u = in.getParcelableExtra(Intent.EXTRA_STREAM);
            if (u != null) uris.add(u);
        } else if (Intent.ACTION_SEND_MULTIPLE.equals(a)) {
            ArrayList<Uri> list = in.getParcelableArrayListExtra(Intent.EXTRA_STREAM);
            if (list != null) uris.addAll(list);
        }
        if (uris.isEmpty()) return false;
        in.setAction(null);
        pickCategory("استيراد " + uris.size() + " ملف — إلى أي قسم؟", -1, true, c -> startImport(uris, c));
        return true;
    }

    private String displayName(Uri u) {
        if ("file".equals(u.getScheme())) return new File(u.getPath()).getName();
        try (android.database.Cursor c = getContentResolver().query(u, new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null)) {
            if (c != null && c.moveToFirst() && c.getString(0) != null) return c.getString(0);
        } catch (Exception ignored) { }
        String p = u.getLastPathSegment();
        return p == null ? "كتاب" : p.contains("/") ? p.substring(p.lastIndexOf('/') + 1) : p;
    }

    // الاستيراد يعمل في الخلفية: تتصفح وتقرأ أثناءه، وخدمة في المقدمة تمنع الهاتف من إيقافه
    private volatile boolean importing, importCancel;
    private final List<Object[]> importQueue = new ArrayList<>();   // {قائمة الملفات، القسم}
    private final List<ImportItem> importReport = new ArrayList<>();
    private long importCat = -1, importStart, importSecs;
    private boolean reportUnseen, askedNotify;

    private void startImport(List<Uri> uris, long cat) {
        final long target = cat < 0 ? lib.pendingCat() : cat;
        if (importing) {
            synchronized (importQueue) { importQueue.add(new Object[]{uris, target}); }
            toast("أُضيفت " + uris.size() + " ملفات إلى قائمة الاستيراد ✓");
            return;
        }
        if (Build.VERSION.SDK_INT >= 33 && !askedNotify && checkSelfPermission("android.permission.POST_NOTIFICATIONS") != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            askedNotify = true;
            requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 7);
        }
        importing = true;
        importCancel = false;
        reportUnseen = false;
        importReport.clear();
        importCat = target;
        importStart = System.currentTimeMillis();
        ImportService.start(this);
        showImportStatus("📥  بدء الاستيراد…");
        runImport(uris, target);
    }

    private void runImport(List<Uri> uris, long target) {
        com.maktabati.core.Importer.autoTocMode = prefs.getInt("index_mode", 0) == 2 ? 2 : 0;
        new Thread(() -> {
            // أولوية منخفضة: القراءة والصوت والتصفح تبقى سلسة أثناء الاستيراد
            android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND);
            File dir = new File(getCacheDir(), "import");
            //noinspection ResultOfMethodCallIgnored
            dir.mkdirs();
            int k = 0;
            for (Uri u : uris) {
                if (importCancel) break;
                k++;
                final String name = displayName(u);
                int waiting;
                synchronized (importQueue) { waiting = 0; for (Object[] q : importQueue) waiting += ((List<?>) q[0]).size(); }
                final String head = "📥  " + k + " من " + uris.size() + (waiting > 0 ? " (و" + waiting + " في الانتظار)" : "") + "  •  " + shorten(name, 34) + "\n";
                progress(head + "نسخ الملف…");
                String ext = name.contains(".") ? name.substring(name.lastIndexOf('.')).toLowerCase(Locale.ROOT) : "";
                if (ext.length() > 6) ext = "";
                File tmp = new File(dir, "in" + System.nanoTime() + ext);
                try {
                    try (InputStream is = getContentResolver().openInputStream(u); OutputStream os = new FileOutputStream(tmp)) {
                        if (is == null) throw new IOException("تعذّر فتح الملف");
                        byte[] buf = new byte[65536];
                        int n;
                        long total = 0, shown = 0;
                        while ((n = is.read(buf)) > 0) {
                            os.write(buf, 0, n);
                            total += n;
                            if (total - shown >= (1 << 20)) { shown = total; progress(head + "نسخ الملف… " + (total >> 20) + " م.ب"); }
                        }
                    }
                    progress(head + "التعرف على الصيغة وقراءة الكتاب…");
                    List<Book> books = Importer.importFile(tmp, name, x -> progress(head + x));
                    for (Book b : books) {
                        ImportItem it = new ImportItem();
                        it.file = b.source == null || b.source.isEmpty() ? name : b.source;
                        b.title = niceTitle(b.title, it.file);
                        it.title = b.title;
                        it.fmt = b.format;
                        if ("error".equals(b.format)) { it.error = b.notes.isEmpty() ? "خطأ" : b.notes.get(0); addReport(it); continue; }
                        it.pages = b.pages.size();
                        it.toc = b.toc.size();
                        it.tocKind = b.tocKind;
                        it.bookId = lib.insertBook(b, target, x -> progress(head + x));
                        if (b.cover != null && it.bookId > 0) {
                            try {
                                File cf = coverFile(it.bookId);
                                cf.getParentFile().mkdirs();
                                try (FileOutputStream fo = new FileOutputStream(cf)) { fo.write(b.cover); }
                                noCover.remove(it.bookId);
                            } catch (Exception ignored) { }
                        }
                        addReport(it);
                    }
                } catch (Throwable e) {
                    ImportItem it = new ImportItem();
                    it.file = name;
                    it.error = e instanceof OutOfMemoryError ? "الملف أكبر من ذاكرة الهاتف" : String.valueOf(e.getMessage());
                    addReport(it);
                } finally {
                    //noinspection ResultOfMethodCallIgnored
                    tmp.delete();
                }
            }
            Object[] next = null;
            synchronized (importQueue) { if (!importCancel && !importQueue.isEmpty()) next = importQueue.remove(0); else importQueue.clear(); }
            if (next != null) {
                @SuppressWarnings("unchecked") List<Uri> nu = (List<Uri>) next[0];
                runImport(nu, (Long) next[1]);
                return;
            }
            runOnUiThread(this::importFinished);
        }).start();
    }

    /** عنوان عام مثل Document أو «بدون عنوان» يُستبدل باسم الملف */
    static String niceTitle(String t, String file) {
        String x = t == null ? "" : t.trim();
        String low = x.toLowerCase(Locale.ROOT);
        boolean generic = x.isEmpty() || x.matches("[\\d\\s._-]+")
                || low.matches("^(microsoft word\\s*-\\s*)?(document|doc|untitled|new document|unknown|book|ebook|epub|title|no title|sans titre|dokument|unbenannt|word)\\s*\\d*(\\.\\w+)?$")
                || x.matches("^(مستند|بدون عنوان|كتاب|غير معنون|عنوان)\\s*\\d*$");
        if (low.startsWith("microsoft word - ")) x = x.substring(17).trim();
        if (!generic) return x.replaceAll("\\.(docx?|epub|pdf|txt|html?)$", "");
        String f = file == null ? "" : file;
        int sl = Math.max(f.lastIndexOf('/'), f.lastIndexOf('\\'));
        if (sl >= 0) f = f.substring(sl + 1);
        int dot = f.lastIndexOf('.');
        if (dot > 0) f = f.substring(0, dot);
        f = f.replace('_', ' ').replaceAll("\\s+", " ").trim();
        return f.isEmpty() ? (x.isEmpty() ? "كتاب بلا عنوان" : x) : f;
    }

    private void addReport(ImportItem it) { synchronized (importReport) { importReport.add(it); } }

    private void importFinished() {
        importing = false;
        ImportService.stop(this);
        int ok = 0, all;
        synchronized (importReport) { all = importReport.size(); for (ImportItem it : importReport) if (it.error == null) ok++; }
        reportUnseen = true;
        long secs = (System.currentTimeMillis() - importStart) / 1000;
        importSecs = secs;
        String msg = (importCancel ? "⏹ أُوقف الاستيراد: " : "✅ تم استيراد ") + ok + (all != ok ? " من " + all : "") + " كتاب (" + elapsed(secs) + ") — اضغط هنا للتفاصيل";
        showImportStatus(msg);
        toast(msg.replace(" — اضغط هنا للتفاصيل", ""));
        if (prefs.getInt("index_mode", 0) == 1) { // «اسألني»: يقترح الفهارس لأول كتاب بلا فهرس أصلي
            ImportItem first = null;
            synchronized (importReport) { for (ImportItem it : importReport) if (it.error == null && it.bookId > 0 && !"original".equals(it.tocKind)) { first = it; break; } }
            if (first != null) { final long bid = first.bookId; toast("اختر فهرس «" + first.title + "»"); handler.postDelayed(() -> startReindex(bid), 600); return; }
        }
        if (current.type == HOME || current.type == BOOKS || current.type == REPORT || current.type == CATS) openImportReport();
    }

    private void openImportReport() {
        reportUnseen = false;
        hideImportBar();
        Screen sc = new Screen(REPORT);
        synchronized (importReport) { sc.report = new ArrayList<>(importReport); }
        sc.cat = importCat;
        if (current.type == REPORT) { current = sc; render(sc); } else navigate(sc);
    }

    private static String elapsed(long secs) {
        return secs < 60 ? secs + " ث" : (secs / 60) + " د " + (secs % 60) + " ث";
    }

    private final java.util.concurrent.atomic.AtomicBoolean progressPosted = new java.util.concurrent.atomic.AtomicBoolean();
    private volatile String progressMsg = "";

    /** يعرض آخر رسالة دائمًا (لا تضيع رسالة المرحلة الأخيرة)، ويحدّث إشعار الاستيراد */
    private void progress(String s) {
        progressMsg = s;
        ImportService.update(s);
        if (progressPosted.compareAndSet(false, true)) {
            handler.postDelayed(() -> { progressPosted.set(false); if (importing) showImportStatus(progressMsg); }, 250);
        }
    }

    private void busyText(String s) {
        runOnUiThread(() -> { if (busyWork && busy != null) busy.setText(s); });
    }

    private void showImportStatus(String s) {
        if (importBar == null) return;
        String t = s;
        if (importing) t = s + "   ⏱ " + elapsed((System.currentTimeMillis() - importStart) / 1000);
        importBar.setText(t);
        importBar.setVisibility(View.VISIBLE);
    }

    private void hideImportBar() {
        if (importBar != null) importBar.setVisibility(View.GONE);
    }

    private void importBarClicked() {
        if (!importing) { openImportReport(); return; }
        LinearLayout v = dialogBox("الاستيراد جارٍ في الخلفية");
        TextView t = text(progressMsg + "\n\nيمكنك أن تتصفح وتقرأ وتستعمل تطبيقات أخرى؛ الاستيراد مستمر، وتراه في الإشعارات أيضًا.", 14, text, false);
        t.setLineSpacing(dp(4), 1f);
        v.addView(t, withBottom(matchWrap(), 12));
        AlertDialog dlg = new AlertDialog.Builder(this).setView(v).create();
        TextView stop = button("⏹ إيقاف بعد الملف الحالي", card, neutralBorder, text, 10, 14);
        stop.setOnClickListener(x -> { importCancel = true; dlg.dismiss(); toast("سيتوقف الاستيراد بعد الملف الحالي"); });
        TextView ok = button("حسنًا", solid, solid, onSolid, 10, 15);
        ok.setOnClickListener(x -> dlg.dismiss());
        v.addView(ok, withBottom(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(46)), 6));
        v.addView(stop, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(44)));
        showDialog(dlg);
    }

    private void renderReport(Screen sc) {
        headerTitle.setText("نتيجة الاستيراد");
        reportUnseen = false;
        hideImportBar();
        int ok = 0;
        for (ImportItem it : sc.report) if (it.error == null) ok++;
        TextView sum = titleText(ok == sc.report.size() ? "✅ تم استيراد " + ok + " كتاب" : "تم استيراد " + ok + " من " + sc.report.size(), 18);
        contentContainer.addView(sum, withBottom(matchWrap(), 4));
        contentContainer.addView(text("القسم: " + lib.catName(sc.cat) + (importSecs > 0 ? "  •  المدة: " + elapsed(importSecs) : "")
                + "\nيمكنك نقل أي كتاب لاحقًا من قائمة ⋮", 13, muted, false), withBottom(matchWrap(), 10));
        for (ImportItem it : sc.report) {
            LinearLayout c = cardBox();
            boolean bad = it.error != null;
            c.addView(titleText((bad ? "⚠ " : "✓ ") + (it.title.isEmpty() ? it.file : it.title), 15.5f));
            String d = bad ? "الملف: " + it.file + "\nالسبب: " + it.error
                    : "الصيغة: " + fmtLabel(it.fmt) + "  •  الصفحات: " + it.pages + "\nالفهرس: " + it.toc + " عنوانًا — " + tocLabel(it.tocKind)
                    + (it.file.equals(it.title) ? "" : "\nالملف: " + it.file);
            TextView dt = text(d, 13, bad ? c("#B91C1C") : muted, false);
            dt.setLineSpacing(dp(3), 1f);
            c.addView(dt);
            if (!bad && it.bookId > 0) {
                final long id = it.bookId;
                // تسمية الكتاب مباشرة بعد الاستيراد
                LinearLayout nr = newLin();
                nr.setOrientation(LinearLayout.HORIZONTAL); nr.setBaselineAligned(false);
                nr.setGravity(Gravity.CENTER_VERTICAL);
                EditText nm = dialogInput("اسم الكتاب", it.title);
                nm.setSingleLine(true);
                TextView sv = button("✓ احفظ الاسم", card, neutralBorder, text, 8, 13.5f);
                sv.setOnClickListener(v -> {
                    String nt = nm.getText().toString().trim();
                    if (nt.isEmpty()) { toast("الاسم لا يكون فارغًا"); return; }
                    LibraryDb.BookRow br = lib.book(id);
                    lib.renameBook(id, nt, br == null ? "" : br.author);
                    it.title = nt;
                    ((TextView) c.getChildAt(0)).setText("✓ " + nt);
                    hideKeyboard();
                    sv.setText("✓ حُفظ");
                });
                nr.addView(nm, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(44));
                sp.setMarginStart(dp(6));
                nr.addView(sv, sp);
                c.addView(nr, withTop(matchWrap(), 8));
                LinearLayout r = newLin();
                r.setOrientation(LinearLayout.HORIZONTAL); r.setBaselineAligned(false);
                TextView open = button("📖 فتح", solid, solid, onSolid, 10, 14);
                open.setOnClickListener(v -> openBook(id, 0, ""));
                TextView toc = button("☰ الفهرس", card, neutralBorder, text, 10, 14);
                toc.setOnClickListener(v -> { Screen s = new Screen(TOC); s.book = id; navigate(s); });
                TextView mv = button("🗂 نقل", card, neutralBorder, text, 10, 14);
                mv.setOnClickListener(v -> moveDialog(id));
                r.addView(open, weighted(40, 0, 3));
                r.addView(toc, weighted(40, 3, 3));
                r.addView(mv, weighted(40, 3, 0));
                c.addView(r, withTop(matchWrap(), 8));
            }
            contentContainer.addView(c);
        }
        TextView more = button("📥 استيراد كتب أخرى", accent, accent, onAccent, 12, 15);
        more.setOnClickListener(v -> askImport());
        contentContainer.addView(more, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(46)));
    }

    // ======================================================================
    // الإرسال إلى ElevenReader (EPUB بفهرسه، والحواشي اختيارية)
    // ======================================================================
    private void exportDialog(long id, int pno) {
        LibraryDb.BookRow b = lib.book(id);
        if (b == null) return;
        List<Book.Toc> toc = tocOf(id);
        LinearLayout v = dialogBox("🎧 إرسال إلى ElevenReader");
        TextView t = text(b.title, 14, text, true);
        v.addView(t, withBottom(matchWrap(), 8));
        final int[] range = {0}, fmt = {0};
        final boolean[] foot = {prefs.getBoolean("x_foot", false)}, nums = {prefs.getBoolean("x_nums", false)};
        v.addView(labelSmall("ما الذي يُرسل؟"));
        LinearLayout rangeRow = (LinearLayout) segmented(new String[]{"الكتاب كاملًا", "الباب الحالي", "صفحات محددة"}, 0, null);
        v.addView(rangeRow, withBottom(matchWrap(), 6));
        LinearLayout fromTo = newLin();
        fromTo.setOrientation(LinearLayout.HORIZONTAL); fromTo.setBaselineAligned(false);
        EditText from = dialogInput("من", String.valueOf(pno + 1));
        from.setInputType(InputType.TYPE_CLASS_NUMBER);
        EditText to = dialogInput("إلى", String.valueOf(Math.min(b.pages, pno + 50)));
        to.setInputType(InputType.TYPE_CLASS_NUMBER);
        fromTo.addView(from, weighted(46, 0, 4));
        fromTo.addView(to, weighted(46, 4, 0));
        fromTo.setVisibility(View.GONE);
        v.addView(fromTo, withBottom(matchWrap(), 6));
        int ti = tocIndexAt(toc, pno);
        final int[] chap = chapterRange(toc, ti, b.pages);
        TextView chapInfo = text(ti >= 0 ? "الباب: " + toc.get(ti).title + "  (ص " + (chap[0] + 1) + "–" + (chap[1] + 1) + ")" : "لا يوجد باب حالي", 12, muted, false);
        chapInfo.setVisibility(View.GONE);
        v.addView(chapInfo, withBottom(matchWrap(), 6));
        for (int i = 0; i < rangeRow.getChildCount(); i++) {
            final int idx = i;
            rangeRow.getChildAt(i).setOnClickListener(x -> {
                range[0] = idx;
                styleSeg(rangeRow, idx);
                fromTo.setVisibility(idx == 2 ? View.VISIBLE : View.GONE);
                chapInfo.setVisibility(idx == 1 ? View.VISIBLE : View.GONE);
            });
        }
        addSwitchRow(v, "مع الحواشي (الأفضل للاستماع: بدونها)", foot[0], x -> foot[0] = x);
        addSwitchRow(v, "إظهار أرقام الصفحات", nums[0], x -> nums[0] = x);
        addSwitchRow(v, "تهيئة للاستماع: الأوقات دقائق وثوانٍ، وبلا روابط ولا رموز ولا أرقام طويلة", prefs.getBoolean("eleven_clean", true), x -> prefs.edit().putBoolean("eleven_clean", x).apply());
        v.addView(labelSmall("الصيغة"));
        LinearLayout fmtRow = (LinearLayout) segmented(new String[]{"EPUB بالفهرس", "نص TXT"}, 0, null);
        for (int i = 0; i < fmtRow.getChildCount(); i++) {
            final int idx = i;
            fmtRow.getChildAt(i).setOnClickListener(x -> { fmt[0] = idx; styleSeg(fmtRow, idx); });
        }
        v.addView(fmtRow, withBottom(matchWrap(), 12));
        ScrollView sv = new ScrollView(this);
        sv.addView(v);
        AlertDialog dlg = new AlertDialog.Builder(this).setView(sv).create();
        Runnable[] go = new Runnable[1];
        TextView send = button("🎧 إرسال إلى ElevenReader", solid, solid, onSolid, 10, 15);
        TextView other = button("↗ مشاركة إلى تطبيق آخر", card, neutralBorder, text, 10, 14);
        TextView save = button("💾 حفظ الملف في الهاتف", card, neutralBorder, text, 10, 14);
        View.OnClickListener l = x -> {
            int a, z;
            if (range[0] == 0) { a = 0; z = b.pages - 1; }
            else if (range[0] == 1) { a = chap[0]; z = chap[1]; }
            else {
                try { a = Integer.parseInt(from.getText().toString().trim()) - 1; z = Integer.parseInt(to.getText().toString().trim()) - 1; }
                catch (Exception e) { toast("اكتب رقمي الصفحتين"); return; }
            }
            a = Math.max(0, Math.min(b.pages - 1, a));
            z = Math.max(a, Math.min(b.pages - 1, z));
            prefs.edit().putBoolean("x_foot", foot[0]).putBoolean("x_nums", nums[0]).apply();
            String sub = range[0] == 1 && ti >= 0 ? toc.get(ti).title : range[0] == 2 ? "ص " + (a + 1) + "–" + (z + 1) : null;
            final int fa = a, fz = z;
            final int mode = x == send ? 0 : x == other ? 1 : 2;
            dlg.dismiss();
            setBusy("⏳  تجهيز الملف…");
            new Thread(() -> {
                File f0;
                try { f0 = buildExport(id, fa, fz, foot[0], nums[0], fmt[0] == 0, sub); }
                catch (Exception e) { runOnUiThread(() -> { setBusy(null); toast("تعذّر تجهيز الملف: " + e.getMessage()); }); return; }
                final File f = f0;
                runOnUiThread(() -> {
                    setBusy(null);
                    if (mode == 2) {
                        pendingExport = f;
                        if (f.getName().endsWith(".epub")) saveEpubLauncher.launch(f.getName()); else saveTxtLauncher.launch(f.getName());
                    } else shareFile(f, mode == 0);
                });
            }).start();
        };
        send.setOnClickListener(l);
        other.setOnClickListener(l);
        save.setOnClickListener(l);
        v.addView(send, withBottom(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(48)), 6));
        v.addView(other, withBottom(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(44)), 6));
        v.addView(save, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(44)));
        showDialog(dlg);
    }

    private void styleSeg(LinearLayout seg, int sel) {
        for (int k = 0; k < seg.getChildCount(); k++) {
            TextView t = (TextView) seg.getChildAt(k);
            boolean on = k == sel;
            t.setBackground(roundBox(on ? solid : card, on ? solid : neutralBorder, 10));
            t.setTextColor(on ? onSolid : text);
        }
    }

    /** نطاق الباب: من عنوانه إلى ما قبل العنوان التالي من مستواه أو أعلى */
    private static int[] chapterRange(List<Book.Toc> toc, int ti, int pages) {
        if (ti < 0) return new int[]{0, pages - 1};
        Book.Toc t = toc.get(ti);
        int end = pages - 1;
        for (int i = ti + 1; i < toc.size(); i++) {
            if (toc.get(i).level <= t.level && toc.get(i).page > t.page) { end = toc.get(i).page - 1; break; }
        }
        return new int[]{t.page, Math.max(t.page, end)};
    }

    private File buildExport(long id, int from, int to, boolean foot, boolean nums, boolean epub, String sub) throws IOException {
        LibraryDb.BookRow b = lib.book(id);
        File dir = new File(getCacheDir(), "exports");
        //noinspection ResultOfMethodCallIgnored
        dir.mkdirs();
        File[] old = dir.listFiles();
        if (old != null) for (File o : old) //noinspection ResultOfMethodCallIgnored
            o.delete();
        String title = sub == null ? b.title : b.title + " — " + sub;
        String safe = title.replaceAll("[^\\p{L}\\p{N} ._-]+", " ").replaceAll("\\s+", " ").trim();
        if (safe.length() > 80) safe = safe.substring(0, 80).trim();
        if (safe.isEmpty()) safe = "book";
        File f = new File(dir, safe + (epub ? ".epub" : ".txt"));
        EpubWriter.Options o = new EpubWriter.Options();
        o.from = from;
        o.to = to < 0 ? b.pages - 1 : to;
        o.footnotes = foot;
        o.pageNumbers = nums;
        o.title = title;
        EpubWriter.PageSource src = new EpubWriter.PageSource() {
            @Override public int count() { return b.pages; }
            @Override public Book.Page page(int i) {
                if (i % 200 == 0) busyText("⏳  تجهيز الملف…\nالصفحة " + i + " من " + b.pages);
                Book.Page p = lib.page(id, i);
                if (!prefs.getBoolean("eleven_clean", true)) return p;
                // للاستماع: الأوقات دقائق وثوانٍ، ولا روابط ولا رموز ولا أرقام طويلة
                com.maktabati.core.TtsText.seconds = prefs.getBoolean("tts_secs", true);
                Book.Page q = new Book.Page(); q.part = p.part; q.page = p.page;
                q.body = com.maktabati.core.TtsText.forSpeech(p.body); q.foot = com.maktabati.core.TtsText.forSpeech(p.foot);
                return q;
            }
        };
        try (OutputStream os = new java.io.BufferedOutputStream(new FileOutputStream(f))) {
            if (epub) EpubWriter.write(b.title, b.author, tocOf(id), src, o, os);
            else EpubWriter.writeText(b.title, tocOf(id), src, o, os);
        }
        return f;
    }

    private void shareFile(File f, boolean eleven) {
        Uri uri = FileProvider.getUriForFile(this, AUTHORITY, f);
        String type = f.getName().endsWith(".epub") ? "application/epub+zip" : "text/plain";
        Intent send = new Intent(Intent.ACTION_SEND);
        send.setType(type);
        send.putExtra(Intent.EXTRA_STREAM, uri);
        send.putExtra(Intent.EXTRA_TITLE, f.getName());
        send.setClipData(ClipData.newRawUri(f.getName(), uri));
        send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        if (eleven) {
            ResolveInfo target = null;
            for (String t : new String[]{type, "application/octet-stream", "*/*"}) {
                Intent probe = new Intent(Intent.ACTION_SEND);
                probe.setType(t);
                for (ResolveInfo ri : getPackageManager().queryIntentActivities(probe, 0)) {
                    String pk = ri.activityInfo.packageName.toLowerCase(Locale.ROOT);
                    if (pk.equals(ELEVEN_PKG) || pk.contains("elevenlabs") || pk.contains("elevenreader")) { target = ri; break; }
                }
                if (target != null) break;
            }
            if (target != null) {
                send.setClassName(target.activityInfo.packageName, target.activityInfo.name);
                try { startActivity(send); return; } catch (Exception ignored) { }
            }
            boolean installed = getPackageManager().getLaunchIntentForPackage(ELEVEN_PKG) != null;
            toast(installed ? "اختر ElevenReader من القائمة" : "لم أجد ElevenReader في الهاتف — اختر التطبيق من القائمة");
        }
        try { startActivity(Intent.createChooser(send, "إرسال «" + f.getName() + "»")); }
        catch (ActivityNotFoundException e) { toast("لا يوجد تطبيق يستقبل الملف"); }
    }

    private void saveExportTo(Uri uri) {
        if (uri == null || pendingExport == null) return;
        try (InputStream is = new FileInputStream(pendingExport); OutputStream os = getContentResolver().openOutputStream(uri)) {
            if (os == null) throw new IOException("تعذّر الحفظ");
            byte[] buf = new byte[65536];
            int n;
            while ((n = is.read(buf)) > 0) os.write(buf, 0, n);
            toast("حُفظ الملف ✓");
        } catch (Exception e) {
            toast("تعذّر الحفظ: " + e.getMessage());
        }
    }

    // ======================================================================
    // القراءة الصوتية (العربية)
    // ======================================================================
    private TextToSpeech tts;
    private boolean ttsReady, ttsOn, ttsPaused, voicesAfterInit;
    private long ttsBook = -1;
    private int ttsPno = -1, ttsChunk;
    private final List<int[]> ttsRanges = new ArrayList<>();
    private BackgroundColorSpan ttsSpan;
    private static final float[] RATES = {0.7f, 0.85f, 1f, 1.2f, 1.45f, 1.75f};

    private void ttsStart(Screen sc) {
        if (tts == null || !ttsReady) {
            String engine = prefs.getString("tts_engine", null);
            if (engine == null) engine = elevenEngine();
            ttsReady = false;
            toast("⏳ تجهيز القراءة الصوتية…");
            tts = new TextToSpeech(getApplicationContext(), status -> runOnUiThread(() -> {
                if (status != TextToSpeech.SUCCESS || tts == null) { toast("محرك تحويل النص إلى كلام غير متاح في الهاتف"); ttsMissingDialog(); return; }
                // الصوت المختار يُضبط بعينه؛ و«صوت المحرك الافتراضي» (مثل اختيارك في ElevenReader) لا تُغيّره لغةٌ نفرضها
                String vn = prefs.getString("tts_voice", null);
                boolean set = false;
                if (vn != null && vn.equals("@default")) {
                    try { Voice dv = tts.getDefaultVoice(); if (dv != null) { tts.setVoice(dv); set = true; } } catch (Exception ignored) { }
                } else if (vn != null) {
                    try { for (Voice v : tts.getVoices()) if (v.getName().equals(vn)) { tts.setVoice(v); set = true; break; } } catch (Exception ignored) { }
                }
                if (!set) {
                    int r = tts.setLanguage(new Locale("ar"));
                    if (r == TextToSpeech.LANG_MISSING_DATA || r == TextToSpeech.LANG_NOT_SUPPORTED) {
                        boolean any = false;
                        try { any = tts.getVoices() != null && !tts.getVoices().isEmpty(); } catch (Exception ignored) { }
                        if (!any) { ttsMissingDialog(); return; }
                    }
                }
                tts.setOnUtteranceProgressListener(new UtteranceProgressListener() {
                    @Override public void onStart(String id) { runOnUiThread(() -> ttsMark(id)); }
                    @Override public void onDone(String id) { runOnUiThread(() -> ttsDone(id)); }
                    @Override public void onError(String id) { runOnUiThread(() -> { toast("تعذّرت قراءة جزء من النص"); ttsDone(id); }); }
                });
                ttsReady = true;
                if (voicesAfterInit) { voicesAfterInit = false; voiceDialog(); return; }
                if (current.type == LISTEN) { listenPlay(); return; }
                ttsStart(current);
            }), engine);
            return;
        }
        if (current.type != READ) return;
        ttsOn = true;
        ttsPaused = false;
        ttsBook = current.book;
        ttsPno = current.pno;
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        refreshKeepingScroll();
        handler.post(() -> ttsSpeakPage(0));
    }

    /** يقسم نص الصفحة المعروضة إلى جمل ويقرؤها بالترتيب مع تظليل الجملة الجارية */
    private void ttsSpeakPage(int from) {
        if (!ttsOn || tts == null || pageBody == null) return;
        String s = pageBody.getText().toString();
        ttsRanges.clear();
        // الأوقات (00:03:24) والروابط والأرقام العشرية لا تُقسم عند «:» و«.»
        Matcher m = Pattern.compile("(?:[^.!؟?\\n:؛]|(?<=\\d):(?=\\d)|(?<=\\S)\\.(?=[\\w/]))+[.!؟?\\n:؛]*").matcher(s);
        int start = -1, end = -1;
        while (m.find()) {
            if (start < 0) start = m.start();
            end = m.end();
            if (end - start > 160 || m.group().contains("\n")) { ttsRanges.add(new int[]{start, end}); start = -1; }
        }
        if (start >= 0) ttsRanges.add(new int[]{start, end});
        if (prefs.getBoolean("tts_skip_mixed", true)) { // تخطّي الحواشي المختلطة بالمتن (المعزولة بخط أو غير المعزولة)
            List<int[]> notes = com.maktabati.core.FootDetect.noteSpans(s);
            java.util.regex.Matcher sm = Pattern.compile("(?m)^_{5,}\\s*\n([\\s\\S]*?)\n_{5,}\\s*$").matcher(s);
            while (sm.find()) notes.add(new int[]{sm.start(), sm.end()});
            if (!notes.isEmpty()) {
                List<int[]> keep = new ArrayList<>();
                for (int[] r : ttsRanges) {
                    boolean in = false;
                    for (int[] n : notes) if (r[0] >= n[0] && r[1] <= n[1] + 1) { in = true; break; }
                    if (!in) keep.add(r);
                }
                ttsRanges.clear(); ttsRanges.addAll(keep);
            }
        }
        if (prefs.getBoolean("tts_foot", false)) {
            Book.Page p = lib.page(current.book, current.pno);
            if (!p.foot.trim().isEmpty()) ttsRanges.add(new int[]{-1, -1});
        }
        tts.setSpeechRate(RATES[Math.max(0, Math.min(RATES.length - 1, prefs.getInt("tts_rate", 2)))]);
        tts.setPitch(new float[]{0.85f, 1f, 1.15f}[Math.max(0, Math.min(2, prefs.getInt("tts_pitch", 1)))]);
        if (ttsRanges.isEmpty()) { ttsDone("c0"); return; }
        for (int i = from; i < ttsRanges.size(); i++) {
            int[] r = ttsRanges.get(i);
            String part = r[0] < 0 ? "الحاشية: " + lib.page(current.book, current.pno).foot : s.substring(r[0], r[1]);
            part = FOOTREF.matcher(part).replaceAll(" ").replace("﴿", "").replace("﴾", "").replace("{", "").replace("}", "");
            com.maktabati.core.TtsText.seconds = prefs.getBoolean("tts_secs", true);
            part = com.maktabati.core.TtsText.forSpeech(part);
            if (part.trim().isEmpty()) part = " ";
            Bundle params = new Bundle();
            tts.speak(part, i == from ? TextToSpeech.QUEUE_FLUSH : TextToSpeech.QUEUE_ADD, params, "c" + i);
        }
    }

    private void ttsMark(String id) {
        if (id.startsWith("L")) { listenMark(id); return; }
        if (pageBody == null || !id.startsWith("c")) return;
        int i;
        try { i = Integer.parseInt(id.substring(1)); } catch (Exception e) { return; }
        ttsChunk = i;
        if (i >= ttsRanges.size()) return;
        int[] r = ttsRanges.get(i);
        CharSequence cs = pageBody.getText();
        if (!(cs instanceof Spannable)) return;
        Spannable sp = (Spannable) cs;
        if (ttsSpan != null) sp.removeSpan(ttsSpan);
        if (r[0] < 0 || r[1] > sp.length()) return;
        ttsSpan = new BackgroundColorSpan(night ? Color.argb(90, 255, 214, 102) : Color.argb(110, 255, 214, 102));
        sp.setSpan(ttsSpan, r[0], r[1], Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        Layout l = pageBody.getLayout();
        if (l != null) {
            int y = topIn(pageBody) + l.getLineTop(l.getLineForOffset(r[0])) - dp(90);
            if (y > scrollView.getScrollY() + scrollView.getHeight() * 0.6f || y < scrollView.getScrollY()) scrollView.smoothScrollTo(0, Math.max(0, y));
        }
    }

    private void ttsDone(String id) {
        if (id != null && id.startsWith("L")) { if (id.equals("L" + (listenParts.size() - 1))) { listenOn = false; if (current.type == LISTEN) refreshKeepingScroll(); } return; }
        if (!ttsOn || ttsPaused) return;
        int i;
        try { i = Integer.parseInt(id.substring(1)); } catch (Exception e) { return; }
        if (i < ttsRanges.size() - 1) return;
        LibraryDb.BookRow b = lib.book(ttsBook);
        if (prefs.getBoolean("tts_next", true) && b != null && current.type == READ && current.book == ttsBook && current.pno < b.pages - 1) {
            current.pno++;
            current.scrollY = 0;
            ttsPno = current.pno;
            render(current);
            handler.post(() -> ttsSpeakPage(0));
        } else ttsStop();
    }

    private void ttsStop() {
        ttsOn = false;
        ttsPaused = false;
        if (tts != null) { try { tts.stop(); } catch (Exception ignored) { } }
        if (ttsSpan != null && pageBody != null && pageBody.getText() instanceof Spannable) ((Spannable) pageBody.getText()).removeSpan(ttsSpan);
        ttsSpan = null;
        if (current.type == READ) refreshKeepingScroll();
    }

    private void buildTtsBar(Screen sc) {
        TextView pause = smallTool(ttsPaused ? "▶ متابعة" : "⏸ إيقاف مؤقت");
        pause.setOnClickListener(v -> {
            if (ttsPaused) { ttsPaused = false; ttsSpeakPage(Math.max(0, ttsChunk)); }
            else { ttsPaused = true; try { tts.stop(); } catch (Exception ignored) { } }
            stickyBar.removeAllViews();
            buildTtsBar(sc);
        });
        stickyBar.addView(pause, toolLp(2f));
        TextView stop = smallTool("⏹");
        stop.setContentDescription("إيقاف القراءة الصوتية");
        stop.setOnClickListener(v -> ttsStop());
        stickyBar.addView(stop, toolLp(1f));
        int ri = prefs.getInt("tts_rate", 2);
        TextView rate = smallTool("السرعة " + RATES[ri] + "×");
        rate.setOnClickListener(v -> {
            prefs.edit().putInt("tts_rate", (ri + 1) % RATES.length).apply();
            stickyBar.removeAllViews();
            buildTtsBar(sc);
            if (!ttsPaused) ttsSpeakPage(Math.max(0, ttsChunk));
        });
        stickyBar.addView(rate, toolLp(1.8f));
        TextView voice = smallTool("🗣 الصوت");
        voice.setOnClickListener(v -> voiceDialog());
        stickyBar.addView(voice, toolLp(1.6f));
    }

    private void voiceDialog() {
        if (tts == null || !ttsReady) { voicesAfterInit = true; ttsStart(current); return; }
        LinearLayout v = dialogBox("الصوت والمحرك");
        String curEngine = prefs.getString("tts_engine", tts.getDefaultEngine());
        String curVoice = prefs.getString("tts_voice", "");
        String engLabel = curEngine;
        try { for (TextToSpeech.EngineInfo e : tts.getEngines()) if (e.name.equals(curEngine)) engLabel = e.label; } catch (Exception ignored) { }
        TextView eng = button("⚙ المحرك: " + engLabel + "  ▾", card, neutralBorder, text, 10, 14);
        v.addView(eng, withBottom(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(44)), 8));
        EditText f = dialogInput("ابحث في أسماء الأصوات (مثل عبد الله أو Abdullah)", "");
        f.setSingleLine(true);
        v.addView(f, withBottom(matchWrap(), 6));
        LinearLayout row = newLin();
        row.setOrientation(LinearLayout.HORIZONTAL); row.setBaselineAligned(false);
        TextView arOnly = button("العربية أولًا", solid, solid, onSolid, 16, 12.5f);
        TextView all = button("كل الأصوات", card, neutralBorder, text, 16, 12.5f);
        row.addView(arOnly, weighted(36, 0, 3));
        row.addView(all, weighted(36, 3, 0));
        v.addView(row, withBottom(matchWrap(), 8));
        LinearLayout list = newLin();
        list.setOrientation(LinearLayout.VERTICAL);
        ScrollView sc = new ScrollView(this);
        sc.addView(list);
        v.addView(sc, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(330)));
        TextView rep = button("📋 نسخ تقرير المحركات والأصوات (لترسله إليّ)", card, neutralBorder, text, 10, 12.5f);
        rep.setOnClickListener(x -> { copyText(voiceReport()); toast("نُسخ التقرير — الصقه في المحادثة"); });
        v.addView(rep, withTop(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(40)), 8));
        AlertDialog dlg = new AlertDialog.Builder(this).setView(v).create();
        final boolean[] showAll = {false};
        List<Voice> voices = new ArrayList<>();
        try { voices.addAll(tts.getVoices()); } catch (Exception ignored) { }
        Voice def = null;
        try { def = tts.getDefaultVoice(); } catch (Exception ignored) { }
        final Voice defV = def;
        java.util.Collections.sort(voices, (x, y) -> {
            int ax = isArabicVoice(x) ? 0 : 1, ay = isArabicVoice(y) ? 0 : 1;
            return ax != ay ? ax - ay : x.getName().compareToIgnoreCase(y.getName());
        });
        Runnable fill = new Runnable() { public void run() {
            list.removeAllViews();
            arOnly.setBackground(roundBox(showAll[0] ? card : solid, showAll[0] ? neutralBorder : solid, 16));
            arOnly.setTextColor(showAll[0] ? text : onSolid);
            all.setBackground(roundBox(showAll[0] ? solid : card, showAll[0] ? solid : neutralBorder, 16));
            all.setTextColor(showAll[0] ? onSolid : text);
            String k = f.getText().toString().trim().toLowerCase(Locale.ROOT);
            // صوت المحرك الافتراضي: هو الذي تختاره في تطبيق المحرك نفسه (مثل «عبد الله» في ElevenReader)
            if (k.isEmpty()) list.addView(voiceRow(dlg, "@default", "⭐ صوت المحرك الافتراضي", (defV == null ? "" : prettyVoice(defV.getName()) + " — ") + "ما اخترته في تطبيق المحرك نفسه", "@default".equals(curVoice), defV));
            int n = 0;
            for (Voice vo : voices) {
                if (!showAll[0] && !isArabicVoice(vo) && k.isEmpty()) continue;
                String nm = prettyVoice(vo.getName());
                if (!k.isEmpty() && !(vo.getName().toLowerCase(Locale.ROOT).contains(k) || nm.toLowerCase(Locale.ROOT).contains(k) || nm.contains(k)
                        || (k.contains("عبد") && vo.getName().toLowerCase(Locale.ROOT).contains("abd")))) continue;
                String info = (vo.getLocale() == null ? "" : vo.getLocale().getDisplayName(new Locale("ar")))
                        + (vo.isNetworkConnectionRequired() ? " • يحتاج إنترنت" : " • بلا إنترنت")
                        + (vo.getQuality() >= Voice.QUALITY_VERY_HIGH ? " • جودة عالية جدًّا" : vo.getQuality() >= Voice.QUALITY_HIGH ? " • جودة عالية" : "")
                        + (defV != null && defV.getName().equals(vo.getName()) ? " • الافتراضي" : "")
                        + (nm.equals(vo.getName()) ? "" : "\n" + vo.getName());
                list.addView(voiceRow(dlg, vo.getName(), "🗣 " + nm, info, vo.getName().equals(curVoice), vo));
                if (++n > 300) break;
            }
            if (n == 0 && !k.isEmpty()) list.addView(text("لا صوت بهذا الاسم. جرّب «كل الأصوات» أو محركًا آخر.", 13, muted, false));
        }};
        arOnly.setOnClickListener(x -> { showAll[0] = false; fill.run(); });
        all.setOnClickListener(x -> { showAll[0] = true; fill.run(); });
        f.addTextChangedListener(new android.text.TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            public void onTextChanged(CharSequence s, int a, int b, int c) { }
            public void afterTextChanged(android.text.Editable s) { fill.run(); }
        });
        eng.setOnClickListener(x -> {
            List<String> labels = new ArrayList<>();
            List<Runnable> acts = new ArrayList<>();
            try {
                for (TextToSpeech.EngineInfo e : tts.getEngines()) {
                    labels.add(e.label + (e.name.equals(curEngine) ? "  ✓" : ""));
                    acts.add(() -> {
                        dlg.dismiss();
                        prefs.edit().putString("tts_engine", e.name).putString("tts_voice", "@default").apply();
                        boolean was = ttsOn;
                        ttsStop();
                        try { tts.shutdown(); } catch (Exception ignored) { }
                        tts = null; ttsReady = false;
                        toast("المحرك: " + e.label + " — اختر الصوت الآن");
                        voicesAfterInit = true;
                        ttsStart(current);
                    });
                }
            } catch (Exception ignored) { }
            labels.add("🔧 إعدادات تحويل النص إلى كلام في الهاتف");
            acts.add(this::openTtsSettings);
            showSheet("محرك الكلام", labels, acts);
        });
        fill.run();
        showDialog(dlg);
    }

    /** محرك ElevenReader إن كان مثبتًا ومسجّلًا محركَ كلام في النظام */
    private String elevenEngine() {
        try {
            Intent i = new Intent("android.intent.action.TTS_SERVICE");
            for (android.content.pm.ResolveInfo ri : getPackageManager().queryIntentServices(i, 0)) {
                String pk = ri.serviceInfo == null ? "" : ri.serviceInfo.packageName;
                if (pk.toLowerCase(Locale.ROOT).contains("elevenlabs") || pk.toLowerCase(Locale.ROOT).contains("elevenreader")) return pk;
            }
        } catch (Exception ignored) { }
        return null;
    }

    /** تقرير يُنسخ: المحركات المثبتة، والمحرك الافتراضي، وأصوات المحرك الحالي — لمعرفة سبب اختلاف الصوت بين الجهازين */
    private String voiceReport() {
        StringBuilder b = new StringBuilder("تقرير أصوات مكتبتي " + CrashApp.APP_VERSION + "\n");
        b.append("الجهاز: ").append(android.os.Build.MANUFACTURER).append(" ").append(android.os.Build.MODEL).append(" • أندرويد ").append(android.os.Build.VERSION.RELEASE).append("\n");
        try {
            b.append("المحرك الافتراضي في النظام: ").append(tts.getDefaultEngine()).append("\n");
            b.append("المحرك المحفوظ في مكتبتي: ").append(prefs.getString("tts_engine", "(لم يُختر)")).append(" • الصوت المحفوظ: ").append(prefs.getString("tts_voice", "(لم يُختر)")).append("\n");
            b.append("المحركات المثبتة:\n");
            for (TextToSpeech.EngineInfo e : tts.getEngines()) b.append("  - ").append(e.label).append(" (").append(e.name).append(")\n");
            Voice d = tts.getDefaultVoice();
            b.append("صوت المحرك الافتراضي الآن: ").append(d == null ? "-" : d.getName() + " / " + d.getLocale()).append("\n");
            Voice c = tts.getVoice();
            b.append("الصوت المستعمل الآن: ").append(c == null ? "-" : c.getName() + " / " + c.getLocale()).append("\n");
            List<Voice> vs = new ArrayList<>(tts.getVoices());
            b.append("عدد الأصوات: ").append(vs.size()).append("\n");
            int n = 0;
            for (Voice v : vs) {
                if (!isArabicVoice(v) && !v.getName().toLowerCase(Locale.ROOT).contains("abd") && vs.size() > 60) continue;
                b.append("  • ").append(v.getName()).append(" | ").append(v.getLocale()).append(v.isNetworkConnectionRequired() ? " | إنترنت" : "").append(" | ").append(v.getFeatures()).append("\n");
                if (++n > 120) break;
            }
        } catch (Exception e) { b.append("خطأ: ").append(e).append("\n"); }
        return b.toString();
    }

    private static boolean isArabicVoice(Voice v) {
        if (v.getLocale() != null && "ar".equals(v.getLocale().getLanguage())) return true;
        String n = v.getName().toLowerCase(Locale.ROOT);
        return n.startsWith("ar") || n.contains("-ar") || n.contains("_ar") || n.contains("arab") || n.contains("abd") || n.matches(".*[\\u0600-\\u06FF].*");
    }

    /** اسم مقروء للصوت: «ar-xa-x-ard-local» أو «abdullah_v2» … */
    private static String prettyVoice(String n) {
        String s = n.replace('_', ' ').replace('-', ' ').replaceAll("\\s+", " ").trim();
        if (s.toLowerCase(Locale.ROOT).contains("abdul") || s.toLowerCase(Locale.ROOT).contains("abdallah")) s = "عبد الله — " + s;
        return s;
    }

    private View voiceRow(AlertDialog dlg, String id, String title, String info, boolean selected, Voice vo) {
        LinearLayout r = newLin();
        r.setOrientation(LinearLayout.HORIZONTAL); r.setBaselineAligned(false);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(dp(10), dp(8), dp(10), dp(8));
        r.setBackground(roundBoxW(selected ? soft : card, selected ? accent : neutralBorder, 12, selected ? 2 : 1));
        LinearLayout tx = newLin();
        tx.setOrientation(LinearLayout.VERTICAL);
        tx.addView(text(title + (selected ? "  ✓" : ""), 14.5f, text, true));
        TextView in = text(info, 12, muted, false);
        tx.addView(in);
        r.addView(tx, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView play = button("▶ تجربة", card, neutralBorder, accent, 14, 12.5f);
        play.setOnClickListener(x -> {
            try {
                if (vo != null) tts.setVoice(vo);
                tts.speak("بسم الله الرحمن الرحيم، هذا صوت للتجربة في مكتبتي.", TextToSpeech.QUEUE_FLUSH, null, "voice-test");
            } catch (Exception e) { toast("تعذّرت التجربة"); }
        });
        LinearLayout.LayoutParams pl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(36));
        pl.setMarginStart(dp(6));
        r.addView(play, pl);
        r.setOnClickListener(x -> {
            prefs.edit().putString("tts_voice", id).apply();
            try { if (vo != null) tts.setVoice(vo); } catch (Exception ignored) { }
            toast("تم اختيار الصوت: " + title.replace("🗣 ", "").replace("⭐ ", ""));
            dlg.dismiss();
            if (ttsOn && !ttsPaused) ttsSpeakPage(Math.max(0, ttsChunk));
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(6);
        r.setLayoutParams(lp);
        return r;
    }

    private void ttsMissingDialog() {
        ttsOn = false;
        LinearLayout v = dialogBox("لا يوجد صوت عربي في الهاتف");
        TextView t = text("لتعمل القراءة الصوتية بالعربية ثبّت صوتًا عربيًا في محرك الكلام (مثل «خدمات الكلام من Google»)، "
                + "ثم ارجع واضغط 🔊 مرة أخرى.", 14, text, false);
        t.setLineSpacing(dp(4), 1f);
        v.addView(t, withBottom(matchWrap(), 12));
        AlertDialog dlg = new AlertDialog.Builder(this).setView(v).create();
        TextView inst = button("⬇ تثبيت صوت عربي", solid, solid, onSolid, 10, 15);
        inst.setOnClickListener(x -> {
            dlg.dismiss();
            try { startActivity(new Intent(TextToSpeech.Engine.ACTION_INSTALL_TTS_DATA)); } catch (Exception e) { openTtsSettings(); }
        });
        TextView set = button("🔧 إعدادات الكلام في الهاتف", card, neutralBorder, text, 10, 14);
        set.setOnClickListener(x -> { dlg.dismiss(); openTtsSettings(); });
        v.addView(inst, withBottom(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(46)), 6));
        v.addView(set, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(44)));
        showDialog(dlg);
    }

    private void openTtsSettings() {
        try { startActivity(new Intent("com.android.settings.TTS_SETTINGS")); }
        catch (Exception e) { try { startActivity(new Intent(android.provider.Settings.ACTION_SETTINGS)); } catch (Exception ignored) { } }
    }

    // ======================================================================
    // الإعدادات
    // ======================================================================
    private interface IntPick { void pick(int i); }

    private void renderSettings() {
        if (golden() && current.type == SETTINGS) { renderGoldenSettings(); return; }
        headerTitle.setText(golden() ? "خيارات متقدمة" : "الإعدادات والمظهر");
        int sel = prefs.getInt("theme2", 0);
        if (golden()) advancedThemeOverrides();
        TextView gs = moreButton(golden() ? "✦ السمات الجاهزة (" + TH.length + ") — في صفحة الإعدادات" : "✦ السمات الجديدة (" + TH.length + " سمات بزخارفها) — اضغط للتجربة");
        gs.setOnClickListener(v -> { if (golden()) navigate(new Screen(SETTINGS)); else applyGoldenStyle(0); });
        contentContainer.addView(gs, withTop(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(50)), 6));
        contentContainer.addView(sectionLabel(golden() ? "ألوان النمط القديم — اختيار لون منها يعيد النمط القديم" : "لون الواجهة"));
        themeGrid(0, BASE_THEMES, sel);
        TextView more = moreButton("✦ المزيد: " + (THEMES.length - BASE_THEMES) + " مظهرًا • " + BTN_STYLES.length + " أزرار • " + DESIGNS.length + " أنماط");
        more.setOnClickListener(v -> navigate(new Screen(MORE_LOOK)));
        contentContainer.addView(more, withTop(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(48)), 4));

        contentContainer.addView(sectionLabel("الوضع الليلي"));
        contentContainer.addView(segmented(new String[]{"تلقائي حسب الهاتف", "تشغيل", "إيقاف"},
                prefs.getInt("night", 0), i -> { prefs.edit().putInt("night", i).apply(); rebuildAll(); }));

        contentContainer.addView(sectionLabel("الخطوط"));
        LinearLayout fr = newLin();
        fr.setOrientation(LinearLayout.HORIZONTAL); fr.setBaselineAligned(false);
        fr.setGravity(Gravity.CENTER_VERTICAL);
        fr.addView(text("حجم خط الكتب: " + Math.round(fontSp), 15, text, false), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView minus = smallTool("A−");
        minus.setOnClickListener(v -> changeFont(-1));
        TextView plus = smallTool("A+");
        plus.setOnClickListener(v -> changeFont(1));
        fr.addView(minus, new LinearLayout.LayoutParams(dp(56), dp(40)));
        LinearLayout.LayoutParams pl = new LinearLayout.LayoutParams(dp(56), dp(40));
        pl.setMarginStart(dp(6));
        fr.addView(plus, pl);
        contentContainer.addView(fr, withBottom(matchWrap(), 10));
        contentContainer.addView(labelSmall("تباعد الأسطر"));
        contentContainer.addView(segmented(new String[]{"عادي", "مريح", "واسع"}, prefs.getInt("spacing", 1),
                i -> { prefs.edit().putInt("spacing", i).remove("line_dp").apply(); refreshKeepingScroll(); }), withBottom(matchWrap(), 10));
        contentContainer.addView(labelSmall("خط الكتب"));
        int rf = prefs.getInt("readfont", 2);
        for (int f = 0; f < BASE_FONTS; f++) contentContainer.addView(fontOption(f, rf == f), withBottom(matchWrap(), 6));
        TextView moreF = moreButton("✦ المزيد: " + (FONT_NAMES.length - BASE_FONTS) + " خطًا عربيًا"
                + (rf >= BASE_FONTS ? "  (المختار: " + FONT_NAMES[rf].split(" — ")[0] + ")" : ""));
        moreF.setOnClickListener(v -> navigate(new Screen(MORE_FONTS)));
        contentContainer.addView(moreF, withBottom(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(48)), 10));
        contentContainer.addView(labelSmall("يُطبَّق الخط على"));
        contentContainer.addView(segmented(new String[]{"الكتب فقط", "الكتب والعناوين", "كل التطبيق"}, fontScope,
                i -> { prefs.edit().putInt("fontscope", i).apply(); loadReadingFace(); rebuildAll(); }), withBottom(matchWrap(), 6));

        contentContainer.addView(sectionLabel("عرض الكتب"));
        contentContainer.addView(readingPreview(), withBottom(matchWrap(), 8));
        TextView papers = moreButton("📄 الورق والخلفيات (" + RTHEMES.length + ") • الملمس • الإطار • ألوان الخط والخلفية");
        papers.setOnClickListener(v -> navigate(new Screen(MORE_PAPER)));
        contentContainer.addView(papers, withBottom(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(52)), 8));
        contentContainer.addView(labelSmall("حجم خط الحواشي"));
        contentContainer.addView(segmented(new String[]{"صغير", "متوسط", "كبير"}, prefs.getInt("foot_size", 1),
                i -> { prefs.edit().putInt("foot_size", i).apply(); refreshKeepingScroll(); }), withBottom(matchWrap(), 8));
        TextView bright = button("☀ سطوع الشاشة أثناء القراءة", card, neutralBorder, text, 12, 14);
        bright.setOnClickListener(v -> brightnessDialog());
        contentContainer.addView(bright, withBottom(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(44)), 6));
        addSwitchRow(contentContainer, "صفحتان متجاورتان في الشاشات العريضة (التابلت أفقيًا)", prefs.getBoolean("two_up", true), b -> prefs.edit().putBoolean("two_up", b).apply());
        addSwitchRow(contentContainer, "ضبط النص من الجهتين", prefs.getBoolean("justify", true), b -> prefs.edit().putBoolean("justify", b).apply());
        addSwitchRow(contentContainer, "إظهار الحواشي أسفل الصفحة", prefs.getBoolean("show_foot", true), b -> prefs.edit().putBoolean("show_foot", b).apply());
        addSwitchRow(contentContainer, "إظهار التشكيل", prefs.getBoolean("diac", true), b -> prefs.edit().putBoolean("diac", b).apply());
        addSwitchRow(contentContainer, "تلوين الآيات ﴿ ﴾ والأحاديث « »", prefs.getBoolean("colorize", true), b -> prefs.edit().putBoolean("colorize", b).apply());
        addSwitchRow(contentContainer, "العناوين في وسط السطر", prefs.getBoolean("center_titles", true), b -> prefs.edit().putBoolean("center_titles", b).apply());
        addSwitchRow(contentContainer, "تقليب الصفحات بالسحب يمينًا ويسارًا (والتكبير بإصبعين)", prefs.getBoolean("swipe", true), b -> prefs.edit().putBoolean("swipe", b).apply());
        addSwitchRow(contentContainer, "تقليب الصفحات بزرّي الصوت", prefs.getBoolean("volkeys", false), b -> prefs.edit().putBoolean("volkeys", b).apply());
        addSwitchRow(contentContainer, "إبقاء الشاشة مضاءة أثناء القراءة", prefs.getBoolean("keep_on", true), b -> prefs.edit().putBoolean("keep_on", b).apply());
        if (!golden()) {
            turnSettings();
            contentContainer.addView(sectionLabel("المكتبة والفهرس"));
            contentContainer.addView(labelSmall("عرض المكتبة"));
            contentContainer.addView(segmented(new String[]{"▦ أغلفة", "📚 رفوف", "☰ قائمة"}, libView(),
                    i -> { prefs.edit().putInt("lib_view", i).apply(); refreshKeepingScroll(); }), withBottom(matchWrap(), 8));
            contentContainer.addView(labelSmall("عرض الفهرس"));
            contentContainer.addView(segmented(new String[]{"كلاسيكي", "بطاقات", "قائمة"}, tocView(),
                    i -> { prefs.edit().putInt("toc_view", i).apply(); refreshKeepingScroll(); }), withBottom(matchWrap(), 8));
            addSwitchRow(contentContainer, "فهرس جانبي بجوار الصفحة في التابلت", prefs.getBoolean("toc_side", true), b -> prefs.edit().putBoolean("toc_side", b).apply());
            addSwitchRow(contentContainer, "التنسيق الآلي لكل الكتب (للعرض فقط)", prefs.getBoolean("af_all", false),
                    b -> prefs.edit().putBoolean("af_all", b).putStringSet("af_off", new HashSet<>()).apply());
            addSwitchRow(contentContainer, "تجاهل تنسيق الكتاب الأصلي", ignoreStyle(), b -> prefs.edit().putBoolean("ignore_style", b).apply());
        }
        contentContainer.addView(sectionLabel("الفهرسة والتحرير"));
        contentContainer.addView(labelSmall("فهرسة الكتب التي بلا فهرس عند الاستيراد"));
        contentContainer.addView(segmented(new String[]{"آلي بالكامل", "اسألني", "بلا فهرسة آلية"}, prefs.getInt("index_mode", 0),
                i -> { prefs.edit().putInt("index_mode", i).apply(); refreshKeepingScroll(); }), withBottom(matchWrap(), 8));
        addSwitchRow(contentContainer, "التدقيق الإملائي في محرر الكتب", prefs.getBoolean("spell", true), b -> prefs.edit().putBoolean("spell", b).apply());

        contentContainer.addView(sectionLabel("القراءة الصوتية 🔊"));
        contentContainer.addView(labelSmall("السرعة"));
        String[] rl = new String[RATES.length];
        for (int i = 0; i < RATES.length; i++) rl[i] = RATES[i] + "×";
        contentContainer.addView(segmented(rl, prefs.getInt("tts_rate", 2), i -> { prefs.edit().putInt("tts_rate", i).apply(); refreshKeepingScroll(); }),
                withBottom(matchWrap(), 8));
        contentContainer.addView(labelSmall("طبقة الصوت"));
        contentContainer.addView(segmented(new String[]{"منخفضة", "عادية", "مرتفعة"}, prefs.getInt("tts_pitch", 1),
                i -> { prefs.edit().putInt("tts_pitch", i).apply(); refreshKeepingScroll(); }), withBottom(matchWrap(), 8));
        addSwitchRow(contentContainer, "الانتقال إلى الصفحة التالية تلقائيًا", prefs.getBoolean("tts_next", true), b -> prefs.edit().putBoolean("tts_next", b).apply());
        addSwitchRow(contentContainer, "قراءة الحواشي أيضًا", prefs.getBoolean("tts_foot", false), b -> prefs.edit().putBoolean("tts_foot", b).apply());
        addSwitchRow(contentContainer, "الأوقات (00:03:24) تُقرأ «عند الدقيقة الثالثة و٢٤ ثانية» — اقرأ الثواني أيضًا", prefs.getBoolean("tts_secs", true), b -> prefs.edit().putBoolean("tts_secs", b).apply());
        TextView ttsNote = text("لا تُقرأ الروابط ولا الرموز (مثل R13 XML) ولا الأرقام الطويلة، هنا وفي ما يُرسل إلى ElevenReader.", 12, muted, false);
        ttsNote.setPadding(dp(6), 0, dp(6), dp(8));
        contentContainer.addView(ttsNote);
        addSwitchRow(contentContainer, "تخطّي الحواشي المختلطة بالمتن (يتعرّف عليها آليًّا)", prefs.getBoolean("tts_skip_mixed", true), b -> prefs.edit().putBoolean("tts_skip_mixed", b).apply());
        TextView ttsSet = button("🔧 الأصوات العربية في الهاتف", card, neutralBorder, text, 12, 14);
        ttsSet.setOnClickListener(v -> openTtsSettings());
        contentContainer.addView(ttsSet, withTop(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(44)), 6));
        TextView freeV = button("🎙 أصوات عربية مجانية إضافية", card, neutralBorder, text, 12, 14);
        freeV.setOnClickListener(v -> freeVoicesDialog());
        contentContainer.addView(freeV, withTop(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(44)), 6));
        TextView ttsHint = text("الصوت يأتي من محرك الكلام في هاتفك. لأفضل نطق عربي ثبّت صوت «العربية» من خدمات الكلام من Google، "
                + "ويمكنك اختيار الصوت والمحرك من زر «🗣 الصوت» أثناء الاستماع. وللأصوات الطبيعية جدًا أرسل الكتاب إلى ElevenReader.", 12, muted, false);
        ttsHint.setLineSpacing(dp(3), 1f);
        ttsHint.setPadding(dp(2), dp(6), dp(2), 0);
        contentContainer.addView(ttsHint);

        contentContainer.addView(sectionLabel("المكتبة"));
        TextView cats = button("🗂 إدارة الأقسام", card, neutralBorder, text, 12, 14);
        cats.setOnClickListener(v -> navigate(new Screen(CATS)));
        contentContainer.addView(cats, withBottom(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(44)), 8));
        TextView imp = button("📥 استيراد كتب", accent, accent, onAccent, 12, 14);
        imp.setOnClickListener(v -> openImportPage());
        contentContainer.addView(imp, withBottom(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(44)), 8));
        TextView clr = button("🕘 مسح سجل البحث", card, neutralBorder, text, 12, 14);
        clr.setOnClickListener(v -> { prefs.edit().remove("history").apply(); toast("تم مسح سجل البحث"); });
        contentContainer.addView(clr, withBottom(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(44)), 8));
        TextView reset = button("↺ استعادة إعدادات المظهر الأصلية", card, neutralBorder, text, 12, 14);
        reset.setOnClickListener(v -> {
            SharedPreferences.Editor ed = prefs.edit();
            for (String k : new String[]{"theme2", "night", "btnstyle", "design", "readfont", "fontscope", "font", "spacing", "rtheme_d", "rtheme_n", "frame", "margins", "foot_size", "two_up", "bright",
                    "justify", "show_foot", "diac", "colorize", "center_titles", "swipe", "volkeys", "keep_on",
                    "ui_style", "gstyle", "align", "align_f", "align_t", "tdir", "line_dp", "margin_dp", "margin_r", "margin_l", "foot_collapsed",
                    "ignore_style", "next_right", "turn_mode", "turn_anim", "swipe_dir", "tap_zones", "auto_speed", "lib_view", "toc_view", "toc_side",
                    "texture_d", "texture_n", "c_bg_d", "c_bg_n", "c_ink_d", "c_ink_n", "c_title_d", "c_title_n"}) ed.remove(k);
            ed.apply();
            initGolden();
            fontSp = FONT_DEFAULT;
            loadReadingFace();
            rebuildAll();
            toast("أُعيدت الإعدادات الأصلية");
        });
        contentContainer.addView(reset, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(44)));
        File dbf = getDatabasePath("library.db");
        TextView about = text("مكتبتي الشاملة — مكتبة خاصة للقراءة والبحث\n" + lib.bookCount() + " كتاب • " + lib.count("SELECT COUNT(*) FROM pages")
                + " صفحة • حجم القاعدة " + (dbf.length() / (1024 * 1024)) + " م.ب\nكل الكتب تبقى في هذا الهاتف فقط.\nالإصدار " + CrashApp.APP_VERSION,
                12, muted, false);
        about.setGravity(Gravity.CENTER);
        about.setLineSpacing(dp(3), 1f);
        about.setPadding(0, dp(18), 0, 0);
        contentContainer.addView(about);
    }

    private static byte[] readAll(InputStream is) throws IOException { return Importer.readAll(is); }

    private TextView readingText(CharSequence s, float sp) {
        TextView tv = new TextView(this);
        tv.setText(s);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, Math.max(FONT_MIN - 3, sp) * ui * Math.min(sysScale, 1.5f));
        tv.setTextColor(text);
        if (readingFace != null) tv.setTypeface(readingFace);
        tv.setLineSpacing(dp(lineExtra()), 1f);
        return tv;
    }

    // ======================================================================
    // السمات الجاهزة (الواجهة الأصلية الجديدة) — والنمط القديم يبقى سمة كاملة بين الخيارات
    // ======================================================================
    // كل سمة تحمل معها: الشريطين، الورق، الزخارف، الإطار، شكل العناوين، ألوان الأزرار
    // {0 الاسم، 1 الشريط العلوي، 2 أيقوناته، 3 الورق (رقمه في RTHEMES)، 4 الزخرفة، 5 لون التمييز (المنزلق والأزرار)،
    //  6 الشريط السفلي، 7 أيقوناته، 8 خلفية الأزرار السفلية، 9 الأركان (0 بلا، 1 خفيفة، 2 ثقيلة)، 10 العنوان (0 زخرفة، 1 خرطوشة)،
    //  11 إطار مزدوج، 12 داكنة، 13 لون العيّنة، 14 لون الأركان}
    // 15 شكل الأركان (0 أرابيسك، 1 هندسي بنجمة)، 16 شكل الإطار (0 بلا، 1 مزدوج، 2 عريض ورفيع، 3 مستدير)، 17 استدارة الأزرار
    private static final String[][] TH = {
            {"الورق الدافئ", "#F3E9D2", "#5A3E1B", "34", "#A8823A", "#B08A44", "#F3E9D2", "#4A3418", "#EADBBE", "0", "0", "0", "0", "#EFE2C4", "#A8823A", "0", "0", "12"},
            {"الكلاسيكي المزخرف", "#F3E9D2", "#5A3E1B", "34", "#A8823A", "#B08A44", "#F3E9D2", "#4A3418", "#EADBBE", "1", "1", "1", "0", "#E6D3A6", "#A8823A", "0", "1", "12"},
            {"الأندلسي", "#1F5C3F", "#F3E6C4", "35", "#B8913E", "#1F6B45", "#1F5C3F", "#F3E6C4", "#2B6B4C", "1", "0", "0", "0", "#1F5C3F", "#1F6B45", "0", "0", "12"},
            {"الزعفراني الزاهي", "#E07B10", "#FFF6E6", "36", "#C98A2A", "#D9731A", "#FBE9C8", "#6B3A0A", "#F6D9A8", "1", "0", "0", "0", "#E8A040", "#C98A2A", "0", "0", "12"},
            {"الليلي الملكي", "#121110", "#D4AF5A", "37", "#C9A24E", "#D4AF37", "#121110", "#D4AF5A", "#24201A", "1", "0", "0", "1", "#151412", "#C9A24E", "0", "0", "12"},
            {"الرَّقّ العتيق", "#E5D0A3", "#4A3418", "38", "#8C6A2E", "#8C6A2E", "#E5D0A3", "#4A3418", "#D9BF8A", "2", "0", "1", "0", "#E3C995", "#8C6A2E", "0", "1", "12"},
            // ---- سمات جديدة بلا إطار ----
            {"العاجي الملكي", "#FBF6EA", "#6B4A1E", "2", "#B8913E", "#9C7A3C", "#FBF6EA", "#6B4A1E", "#F0E4C8", "0", "0", "0", "0", "#F7EEDB", "#B8913E", "0", "0", "20"},
            {"الزمردي الداكن", "#0E3B2E", "#E9CF94", "39", "#C9A65A", "#1E6B45", "#0E3B2E", "#E9CF94", "#1B4D3D", "1", "0", "0", "0", "#0E3B2E", "#C9A65A", "0", "0", "14"},
            {"العنّابي الذهبي", "#5A1A2B", "#F0D9A7", "40", "#C59A5A", "#7A2235", "#5A1A2B", "#F0D9A7", "#6E2738", "1", "1", "0", "0", "#5A1A2B", "#C59A5A", "1", "0", "10"},
            {"الكحلي الذهبي", "#14213D", "#E8C77E", "41", "#C9A24E", "#1F3A6B", "#14213D", "#E8C77E", "#22325A", "0", "0", "0", "0", "#14213D", "#C9A24E", "0", "0", "20"},
            {"الفيروزي", "#0E4A4F", "#F0D9A7", "42", "#B8913E", "#0E6A70", "#0E4A4F", "#F0D9A7", "#1B5C62", "1", "0", "0", "0", "#0E4A4F", "#B8913E", "1", "0", "12"},
            {"القهوة بالحليب", "#4B2E1E", "#E9CFA0", "43", "#B07D4A", "#6B4226", "#4B2E1E", "#E9CFA0", "#5C3A27", "0", "1", "0", "0", "#4B2E1E", "#B07D4A", "0", "0", "8"},
            {"الرملي الهادئ", "#EFE5D1", "#5C4A2A", "9", "#A68A55", "#8C6E3C", "#EFE5D1", "#5C4A2A", "#E3D5B8", "1", "0", "0", "0", "#EEE5D1", "#A68A55", "0", "0", "20"},
            {"الأخضر المريح", "#DCEBDD", "#1E5A35", "14", "#A8823A", "#2E7D4F", "#DCEBDD", "#1E5A35", "#CFE3D1", "0", "0", "0", "0", "#CCE8CF", "#A8823A", "0", "0", "14"},
            {"الليل الأزرق", "#0F1A2A", "#C9A86A", "25", "#C9A86A", "#C9A86A", "#0F1A2A", "#C9A86A", "#1C2B40", "1", "0", "0", "1", "#13202E", "#C9A86A", "1", "0", "12"},
            {"الفحمي الذهبي", "#1A1A1A", "#D4AF37", "21", "#D4AF37", "#D4AF37", "#1A1A1A", "#D4AF37", "#2A2A2A", "0", "1", "0", "1", "#1E1F22", "#D4AF37", "0", "0", "8"},
            // ---- سمات جديدة بإطار حول النص ----
            {"المخطوطة الذهبية", "#F3E6C8", "#5A3E1B", "7", "#9C7A3C", "#8C6A2E", "#F3E6C8", "#5A3E1B", "#E2CC9C", "2", "1", "1", "0", "#E8D3A8", "#9C7A3C", "0", "1", "10"},
            {"الأندلسي المؤطَّر", "#1F5C3F", "#F3E6C4", "35", "#B8913E", "#1F6B45", "#1F5C3F", "#F3E6C4", "#2B6B4C", "1", "0", "1", "0", "#2A6E4C", "#1F6B45", "1", "2", "12"},
            {"الملكي المؤطَّر", "#121110", "#D4AF5A", "37", "#C9A24E", "#D4AF37", "#121110", "#D4AF5A", "#24201A", "2", "1", "1", "1", "#26221B", "#C9A24E", "0", "1", "12"},
            {"العاج المؤطَّر", "#FBF6EA", "#6B4A1E", "2", "#B8913E", "#9C7A3C", "#FBF6EA", "#6B4A1E", "#F0E4C8", "0", "0", "1", "0", "#F3E8CF", "#B8913E", "0", "3", "20"},
            {"الزعفران المؤطَّر", "#C8641A", "#FFF3E0", "36", "#C98A2A", "#D9731A", "#FBE9C8", "#6B3A0A", "#F6D9A8", "1", "1", "1", "0", "#D7853A", "#C98A2A", "0", "2", "14"},
            {"العنّابي المؤطَّر", "#5A1A2B", "#F0D9A7", "40", "#B8864A", "#7A2235", "#5A1A2B", "#F0D9A7", "#6E2738", "2", "0", "1", "0", "#6B2436", "#B8864A", "0", "1", "10"},
            {"الكحلي المؤطَّر", "#14213D", "#E8C77E", "41", "#B8913E", "#1F3A6B", "#14213D", "#E8C77E", "#22325A", "1", "1", "1", "0", "#22325A", "#B8913E", "1", "2", "12"},
            {"الفيروزي المؤطَّر", "#0E4A4F", "#F0D9A7", "42", "#B8913E", "#0E6A70", "#0E4A4F", "#F0D9A7", "#1B5C62", "2", "0", "1", "0", "#1B5C62", "#B8913E", "0", "1", "12"},
            {"السيبيا المؤطَّر", "#E9D9B8", "#4A3418", "6", "#8C6A2E", "#7A5A2A", "#E9D9B8", "#4A3418", "#DCC79F", "1", "1", "1", "0", "#EEDDBB", "#8C6A2E", "0", "3", "16"},
            {"الليل الأزرق المؤطَّر", "#0F1A2A", "#C9A86A", "25", "#C9A86A", "#C9A86A", "#0F1A2A", "#C9A86A", "#1C2B40", "2", "0", "1", "1", "#1C2B40", "#C9A86A", "1", "2", "12"},
            // ---- سمات عصرية على طراز أشهر تطبيقات القراءة في العالم: بسيطة، بلا زخرفة، أزرار مسطحة ----
            {"الأصلي الأبيض", "#FFFFFF", "#1A1A1A", "44", "#9A9A9A", "#2F6FEB", "#FFFFFF", "#1A1A1A", "#F1F1F3", "0", "2", "0", "0", "#FFFFFF", "#9A9A9A", "0", "0", "22"},
            {"الهادئ الرمادي", "#3A3A3C", "#EDEDED", "45", "#8E8E93", "#9FB6FF", "#3A3A3C", "#EDEDED", "#48484A", "0", "2", "0", "1", "#4A4A4C", "#8E8E93", "0", "0", "22"},
            {"الورقي", "#F4F1EA", "#3C352B", "46", "#B5A891", "#8C6A3C", "#F4F1EA", "#3C352B", "#E9E4D8", "0", "2", "0", "0", "#F4F1EA", "#B5A891", "0", "0", "22"},
            {"العريض الواضح", "#FFFFFF", "#000000", "47", "#000000", "#000000", "#FFFFFF", "#000000", "#EDEDED", "0", "2", "0", "0", "#FFFFFF", "#000000", "0", "0", "8"},
            {"الدافئ المريح", "#F8EED9", "#5E4630", "48", "#C7AE88", "#B9783A", "#F8EED9", "#5E4630", "#EFE1C5", "0", "2", "0", "0", "#F8EED9", "#C7AE88", "0", "0", "22"},
            {"التركيز", "#FFF8EC", "#3A2E20", "49", "#D9B77A", "#C27C1A", "#FFF8EC", "#3A2E20", "#F5EBD8", "0", "2", "0", "0", "#FFF8EC", "#D9B77A", "0", "0", "22"},
            {"سيبيا القارئ الإلكتروني", "#F4ECD8", "#5B4636", "50", "#B8A285", "#8B5E3C", "#F4ECD8", "#5B4636", "#EADFC6", "0", "2", "0", "0", "#F4ECD8", "#B8A285", "0", "0", "14"},
            {"الأخضر المريح للعين", "#CDE6C9", "#1E3A1E", "51", "#7FA57A", "#2E7D32", "#CDE6C9", "#1E3A1E", "#BFDCBA", "0", "2", "0", "0", "#CDE6C9", "#7FA57A", "0", "0", "14"},
            {"الأسود الكامل (OLED)", "#000000", "#D0D0D0", "52", "#555555", "#8AB4F8", "#000000", "#D0D0D0", "#1A1A1A", "0", "2", "0", "1", "#000000", "#555555", "0", "0", "22"},
            {"الحبر الإلكتروني", "#F0F0EC", "#1A1A1A", "53", "#1A1A1A", "#1A1A1A", "#F0F0EC", "#1A1A1A", "#E2E2DE", "0", "2", "0", "0", "#F0F0EC", "#1A1A1A", "0", "3", "6"},
    };
    private static final int MODERN_START = 26;
    private static final int ROYAL = 4;
    private static final int GOLD_FRAME = 6;

    private boolean golden() { return prefs.getInt("ui_style", 0) == 0; }
    /** شكل العنوان: 0 زخرفة فوقه وتحته، 1 خرطوشة، 2 بلا زخرفة */
    private int titleDecor() {
        int v = prefs.getInt("title_decor", -1);
        if (v >= 0) return Math.min(2, v);
        if (golden()) return Integer.parseInt(T()[10]);
        return readFrame() == GOLD_FRAME ? 0 : 2;
    }
    private int gstyle() { return Math.max(0, Math.min(TH.length - 1, prefs.getInt("gstyle", 0))); }
    /** السمة الفعلية: في الوضع الليلي تُستعمل ألوان «الليلي الملكي» */
    private String[] T() { return TH[night && !TH[gstyle()][12].equals("1") ? ROYAL : gstyle()]; }
    /** الإطار حول النص: اختيار المستخدم يغلب على السمة (-1 كما في السمة، 0 بلا، 1 بإطار) */
    private int thFrame() {
        int f = Integer.parseInt(T()[16]);
        int ov = prefs.getInt("th_frame", -1);
        if (ov == 0) return 0;
        if (ov == 1 && f == 0) return 1;
        return f;
    }
    private int thRadius() { return Integer.parseInt(T()[17]); }
    private int goldColor() { return c(T()[4]); }
    private int thAccent() { return c(T()[5]); }
    private boolean thDark() { return T()[12].equals("1"); }
    /** زخارف السمة تُرسم ما لم يختر المستخدم إطارًا من «الخيارات المتقدمة» */
    private boolean themeDecor() { return golden() && prefs.getInt("gframe", -1) < 0; }

    /** أول تشغيل: السمة «الورق الدافئ» هي الأصل، وتُحفظ إعدادات النمط القديم لتعود كما كانت عند اختياره */
    private void initGolden() {
        if (!prefs.contains("ui_style")) {
            SharedPreferences.Editor ed = prefs.edit();
            for (String k : new String[]{"rtheme_d", "rtheme_n", "frame"})
                if (prefs.contains(k)) ed.putInt("old_" + k, prefs.getInt(k, 0));
            ed.putInt("ui_style", 0).putInt("frame", 0).apply();
        }
        if (!prefs.contains("themes_v2")) { // الانتقال إلى السمات الجديدة
            SharedPreferences.Editor ed = prefs.edit().putBoolean("themes_v2", true);
            if (golden()) {
                if (prefs.getInt("frame", 0) == GOLD_FRAME) ed.putInt("frame", prefs.getInt("old_frame", 0));
                ed.putInt("gstyle", 0).putInt("rtheme_d", 34).putInt("rtheme_n", 37).remove("gframe");
                for (String k : new String[]{"c_bg", "c_ink", "c_title", "texture"}) { ed.remove(k + "_d"); ed.remove(k + "_n"); }
            }
            ed.apply();
        }
        if (!prefs.contains("themes_v3")) { // هذا الإصدار: السمة «الورق الدافئ» تظهر فورًا ولو كان النمط القديم مختارًا
            SharedPreferences.Editor ed = prefs.edit().putBoolean("themes_v3", true);
            if (!golden()) for (String k : new String[]{"rtheme_d", "rtheme_n"})
                if (prefs.contains(k)) ed.putInt("old_" + k, prefs.getInt(k, 0));
            ed.putInt("ui_style", 0).putInt("gstyle", 0).putInt("rtheme_d", 34).putInt("rtheme_n", 37).remove("gframe");
            for (String k : new String[]{"c_bg", "c_ink", "c_title", "texture"}) { ed.remove(k + "_d"); ed.remove(k + "_n"); }
            ed.apply();
        }
    }

    private void applyGoldenStyle(int i) {
        SharedPreferences.Editor ed = prefs.edit();
        if (!golden()) for (String k : new String[]{"rtheme_d", "rtheme_n"})
            if (prefs.contains(k)) ed.putInt("old_" + k, prefs.getInt(k, 0));
        String[] g = TH[i];
        ed.putInt("ui_style", 0).putInt("gstyle", i).putInt("rtheme_d", Integer.parseInt(g[3])).putInt("rtheme_n", 37).remove("gframe");
        for (String k : new String[]{"c_bg", "c_ink", "c_title", "texture"}) { ed.remove(k + "_d"); ed.remove(k + "_n"); }
        // اختيار سمة داكنة بلا وضع ليلي
        boolean dk = g[12].equals("1");
        if (dk && !night) ed.putInt("night", 1);
        if (!dk && prefs.getInt("night", 0) == 1) ed.putInt("night", 0);
        ed.apply();
        rebuildAll();
    }

    private void switchToOldStyle() {
        if (!golden()) return;
        SharedPreferences.Editor ed = prefs.edit();
        ed.putInt("ui_style", 1);
        for (String k : new String[]{"rtheme_d", "rtheme_n"}) {
            if (prefs.contains("old_" + k)) ed.putInt(k, prefs.getInt("old_" + k, 0));
            else ed.remove(k);
        }
        ed.apply();
        toast("النمط القديم — بكل أزراره وخياراته");
    }

    /** ألوان الواجهة في السمات (تُستدعى في آخر applyPalette) */
    private void goldenPalette() {
        String[] g = T();
        boolean dk = thDark();
        int bar = c(g[1]), barInk = c(g[2]), gold = c(g[4]), acc = c(g[5]);
        String[] paper = RTHEMES[Integer.parseInt(g[3])];
        int pp = c(paper[1]);
        topBg = bar; topText = barInk;
        int deep = c(paper[3]);
        if (!dk) {
            page = pp; card = blend(pp, Color.WHITE, 0.55f);
            border = blend(gold, pp, 0.7f); text = c(paper[2]); muted = blend(text, pp, 0.45f);
            inputBg = luminance(c(g[8])) < 0.5 ? blend(acc, pp, 0.9f) : blend(c(g[8]), pp, 0.35f); inputBorder = blend(gold, pp, 0.55f); neutral = card; neutralBorder = blend(gold, pp, 0.55f);
            ink = deep; solid = gstyle() == 2 ? acc : deep; onSolid = c("#FBF3DF");
            soft = luminance(c(g[8])) < 0.5 ? blend(acc, pp, 0.82f) : c(g[8]); onSoft = deep; mark = blend(gold, Color.WHITE, 0.55f); onMark = Color.BLACK;
            noteBg = blend(gold, Color.WHITE, 0.8f); noteTxt = deep;
        } else {
            page = c("#141312"); card = c("#1E1C19"); border = c("#3A3326"); text = c("#E6D8B6"); muted = c("#A89E88");
            inputBg = c("#24201A"); inputBorder = c("#4A4130"); neutral = c("#24201A"); neutralBorder = c("#4A4130");
            ink = gold; solid = gold; onSolid = c("#15130F");
            soft = c(g[8]); onSoft = gold; mark = blend(gold, c("#141312"), 0.35f); onMark = c("#111111");
            noteBg = c("#2B2718"); noteTxt = c("#E8D9A8");
        }
        accent = acc; onAccent = luminance(acc) > 0.55 ? c("#2B1E0A") : c("#FFF8EA");
        lightHero = luminance(bar) > 0.45; darkHero = !lightHero;
        heroBg = lightHero ? deep : bar; introTitle = lightHero ? c("#F3E6C4") : barInk; introBody = blend(introTitle, heroBg, 0.3f);
        if (lightHero) darkHero = true;
        footBg = gold; footTxt = c("#2B1E0A"); timeBg = soft; timeTxt = ink;
        badgeBg = gold; badgeTxt = c("#2B1E0A"); midBg = solid; midTxt = onSolid;
    }

    private static String arNum(int n) {
        String s = String.valueOf(n);
        StringBuilder b = new StringBuilder();
        for (char ch : s.toCharArray()) b.append(ch >= '0' && ch <= '9' ? (char) ('٠' + (ch - '0')) : ch);
        return b.toString();
    }

    /** زر بأيقونة خطية مرسومة */
    private android.widget.ImageView iconView(String name, int color, int sizeDp, int padDp, String desc, View.OnClickListener l) {
        android.widget.ImageView iv = new android.widget.ImageView(this);
        iv.setImageDrawable(new Vec.Icon(name, color, 1.6f));
        iv.setPadding(dp(padDp), dp(padDp), dp(padDp), dp(padDp));
        iv.setBackground(rippleBox(Color.TRANSPARENT, Color.TRANSPARENT, sizeDp / 2, color));
        iv.setContentDescription(desc);
        if (l != null) iv.setOnClickListener(l);
        iv.setLayoutParams(new LinearLayout.LayoutParams(dp(sizeDp), dp(sizeDp)));
        return iv;
    }

    /** أيقونة داخل السطر نفسه بجانب الكلمة، بلون النص */
    private class IconSpan extends android.text.style.ReplacementSpan {
        final String name;
        IconSpan(String name) { this.name = name; }
        @Override public int getSize(Paint p, CharSequence t, int s, int e, Paint.FontMetricsInt fm) { return Math.round(p.getTextSize() * 1.2f); }
        @Override public void draw(Canvas c, CharSequence t, int s, int e, float x, int top, int y, int bottom, Paint p) {
            float sz = p.getTextSize() * 1.1f;
            float cy = y - p.getTextSize() * 0.34f;
            Vec.Icon ic = new Vec.Icon(name, p.getColor(), 1.8f);
            ic.setBounds(Math.round(x), Math.round(cy - sz / 2), Math.round(x + sz), Math.round(cy + sz / 2));
            ic.draw(c);
        }
    }

    private CharSequence withIcon(String icon, CharSequence label) {
        SpannableStringBuilder b = new SpannableStringBuilder("\uFFFC");
        if (label != null && label.length() > 0) b.append("  ").append(label);
        b.setSpan(new IconSpan(icon), 0, 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        return b;
    }

    private void iconInline(TextView tv, String icon) { tv.setText(withIcon(icon, tv.getText())); }

    // الرموز التعبيرية القديمة تُستبدل في السمات بأيقونات خطية مرسومة
    private static final String[][] EMO = {{"🔍", "search"}, {"🎤", "mic"}, {"📚", "books"}, {"🗂", "folder"}, {"🕘", "clock"},
            {"📥", "import"}, {"📖", "books"}, {"⭐", "star"}, {"⚙", "gear"}, {"📄", "file"}, {"📁", "folder"}, {"📋", "file"},
            {"🔧", "gear"}, {"🎧", "speaker"}, {"🔊", "speaker"}, {"🗣", "speaker"}, {"↗", "share"}, {"ℹ️", "info"}, {"🗑", "close"},
            {"➕", "plus"}, {"🔢", "list"}, {"☰", "list"}, {"↺", "back"}, {"✦", "star"}};

    private CharSequence vecText(CharSequence cs) {
        if (cs == null || cs.length() == 0 || cs instanceof Spanned && ((Spanned) cs).getSpans(0, cs.length(), IconSpan.class).length > 0) return null;
        String s = cs.toString();
        for (String[] e : EMO) {
            if (s.startsWith(e[0])) {
                String rest = s.substring(e[0].length()).replaceFirst("^[\\uFE0F\\s]+", "");
                return withIcon(e[1], rest);
            }
        }
        return null;
    }

    private void vectorize(View v) {
        if (v instanceof EditText) {
            CharSequence h = vecText(((EditText) v).getHint());
            if (h != null) ((EditText) v).setHint(h);
        } else if (v instanceof TextView) {
            CharSequence t = vecText(((TextView) v).getText());
            if (t != null) ((TextView) v).setText(t);
        } else if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) vectorize(g.getChildAt(i));
        }
    }

    /** أيقونة صغيرة بجانب نص (يمين النص في واجهة من اليمين) */
    private void iconStart(TextView tv, String name, int color, int sizeDp) {
        Vec.Icon ic = new Vec.Icon(name, color, 1.7f);
        ic.setBounds(0, 0, dp(sizeDp), dp(sizeDp));
        tv.setCompoundDrawablesRelative(ic, null, null, null);
        tv.setCompoundDrawablePadding(dp(6));
    }

    // ------------------------------------------------------------------ إعدادات النص الجديدة
    private int alignBody() { return Math.max(0, Math.min(3, prefs.getInt("align", prefs.getBoolean("justify", true) ? 1 : 0))); }
    private int alignFoot() { int a = prefs.getInt("align_f", -1); return a < 0 ? alignBody() : Math.min(3, a); }
    private int alignTitle() { return Math.max(0, Math.min(2, prefs.getInt("align_t", prefs.getBoolean("center_titles", true) ? 0 : 1))); }
    private float lineExtra() {
        float l = prefs.getFloat("line_dp", -1f);
        return l >= 0 ? l : LINE_EXTRA[Math.max(0, Math.min(2, prefs.getInt("spacing", 1)))];
    }
    private int baseMargin() {
        int m = prefs.getInt("margin_dp", -1);
        return m >= 0 ? m : new int[]{10, 20, 34}[Math.max(0, Math.min(2, prefs.getInt("margins", 1)))];
    }
    private int marginR() { int m = prefs.getInt("margin_r", -1); return m >= 0 ? m : baseMargin(); }
    private int marginL() { int m = prefs.getInt("margin_l", -1); return m >= 0 ? m : baseMargin(); }
    private boolean ignoreStyle() { return prefs.getBoolean("ignore_style", false); }

    private boolean autoFmt(long book) {
        String id = String.valueOf(book);
        if (prefs.getStringSet("af_off", new HashSet<>()).contains(id)) return false;
        return prefs.getBoolean("af_all", false) || prefs.getStringSet("af_books", new HashSet<>()).contains(id);
    }

    private void setAutoFmt(long book, boolean on) {
        String id = String.valueOf(book);
        Set<String> off = new HashSet<>(prefs.getStringSet("af_off", new HashSet<>()));
        Set<String> books = new HashSet<>(prefs.getStringSet("af_books", new HashSet<>()));
        if (on) { off.remove(id); books.add(id); } else { books.remove(id); if (prefs.getBoolean("af_all", false)) off.add(id); }
        prefs.edit().putStringSet("af_off", off).putStringSet("af_books", books).apply();
    }

    private com.maktabati.core.Formatter.Options fmtOptions() {
        com.maktabati.core.Formatter.Options o = new com.maktabati.core.Formatter.Options();
        o.spaces = prefs.getBoolean("af_spaces", true);
        o.punct = prefs.getBoolean("af_punct", true);
        o.join = prefs.getBoolean("af_join", true);
        o.refs = prefs.getBoolean("af_refs", true);
        o.brackets = prefs.getBoolean("af_brackets", true);
        o.tatweel = prefs.getBoolean("af_tatweel", false);
        return o;
    }

    /** اتجاه النص ومحاذاته في صفحة القراءة */
    private void applyAlign(TextView tv, int align) {
        int dir = prefs.getInt("tdir", 0);
        tv.setTextDirection(dir == 1 ? View.TEXT_DIRECTION_LTR : dir == 2 ? View.TEXT_DIRECTION_FIRST_STRONG : View.TEXT_DIRECTION_RTL);
        tv.setTextAlignment(View.TEXT_ALIGNMENT_GRAVITY);
        int grav = align == 2 ? Gravity.CENTER_HORIZONTAL : align == 3 ? Gravity.LEFT : align == 0 ? Gravity.RIGHT : (dir == 1 ? Gravity.LEFT : Gravity.RIGHT);
        tv.setGravity(grav | Gravity.TOP);
        if (Build.VERSION.SDK_INT >= 26)
            tv.setJustificationMode(align == 1 ? Layout.JUSTIFICATION_MODE_INTER_WORD : Layout.JUSTIFICATION_MODE_NONE);
    }

    private Layout.Alignment titleAlignment() {
        int a = alignTitle();
        boolean ltr = prefs.getInt("tdir", 0) == 1;
        if (a == 0) return Layout.Alignment.ALIGN_CENTER;
        boolean right = a == 1;
        return right != ltr ? Layout.Alignment.ALIGN_NORMAL : Layout.Alignment.ALIGN_OPPOSITE;
    }

    // ------------------------------------------------------------------ زخرفة العناوين في السمات: زخرفة فوق العنوان وتحته، أو خرطوشة
    /** يفسح مكانًا فوق العنوان وتحته ويرسم فيه الزخرفة. يعمل مع العناوين ذات السطر الواحد وذات الأسطر */
    private class TitleDecorSpan implements android.text.style.LineHeightSpan, android.text.style.LineBackgroundSpan {
        final int st, en, color, style; final float scale, lineAdd;
        final int padTop, padBottom;
        TitleDecorSpan(int st, int en, int color, int style, float scale, float lineAdd) {
            this.st = st; this.en = en; this.color = color; this.style = style; this.scale = scale; this.lineAdd = lineAdd;
            padTop = dp(style == 1 ? 34 : 42);
            padBottom = dp(style == 1 ? 30 : 38);
        }
        private boolean first(int start) { return start <= st; }
        private boolean last(int end, CharSequence t) { return end >= Math.min(en, t.length()) - 1; }

        @Override public void chooseHeight(CharSequence text, int start, int end, int spanstartv, int lineHeight, Paint.FontMetricsInt fm) {
            if (first(start)) { fm.ascent -= padTop; fm.top -= padTop; }
            if (last(end, text)) { fm.descent += padBottom; fm.bottom += padBottom; }
        }

        @Override public void drawBackground(Canvas c, Paint p, int left, int right, int top, int baseline, int bottom,
                                             CharSequence text, int start, int end, int lnum) {
            boolean f = first(start), l = last(end, text);
            if (!f && !l) return;
            int s = start, e = end;
            while (s < e && Character.isWhitespace(text.charAt(s))) s++;
            while (e > s && Character.isWhitespace(text.charAt(e - 1))) e--;
            float tw = e > s ? p.measureText(text, s, e) * scale * 1.06f : 0;
            float width = right - left, cx = (left + right) / 2f;
            boolean single = f && l;
            if (!single) tw = width * 0.7f;
            float textSize = p.getTextSize() * scale;
            if (style == 1) {
                // الخرطوشة تحيط بالسطر كله (عنوان بسطر واحد)، وإلا تُرسم زخرفتا الأعلى والأسفل فقط
                if (single) {
                    float bw = Math.min(width - dp(36), tw + dp(44));
                    float yTop = baseline - textSize * 1.05f, yBot = baseline + textSize * 0.42f;
                    RectF r = new RectF(cx - bw / 2, yTop, cx + bw / 2, yBot);
                    Vec.cartouche(c, r, color, getResources().getDisplayMetrics().density, Color.argb(40, Color.red(color), Color.green(color), Color.blue(color)));
                }
                return;
            }
            float lineW = Math.max(dp(150), Math.min(width * 0.72f, tw + dp(70)));
            float h = dp(34);
            if (f) Vec.flourish(c, cx, top + padTop - dp(6), lineW, h, color, false, dp(1.3f));
            if (l) Vec.flourish(c, cx, bottom - lineAdd - padBottom + dp(8), lineW, h, color, true, dp(1.3f));
        }
    }

    private static void drawCorner(Canvas c, float x, float y, int sx, int sy, float size, int color, float sw, int style) {
        if (style == 1) Vec.cornerStar(c, x, y, sx, sy, size, color, sw);
        else Vec.corner(c, x, y, sx, sy, size, color, sw);
    }

    /** إطار السمة حول النص: 1 مزدوج، 2 عريض ورفيع، 3 مستدير */
    private static void drawThemeFrame(Canvas c, RectF r, float d, int style, int gold) {
        Paint g = new Paint(Paint.ANTI_ALIAS_FLAG);
        g.setStyle(Paint.Style.STROKE);
        g.setColor(gold);
        float in = 8 * d;
        if (style == 2) {
            g.setStrokeWidth(2.6f * d);
            c.drawRect(r.left + in, r.top + in, r.right - in, r.bottom - in, g);
            g.setStrokeWidth(0.7f * d);
            c.drawRect(r.left + in + 5 * d, r.top + in + 5 * d, r.right - in - 5 * d, r.bottom - in - 5 * d, g);
        } else if (style == 3) {
            g.setStrokeWidth(1.3f * d);
            c.drawRoundRect(new RectF(r.left + in, r.top + in, r.right - in, r.bottom - in), 16 * d, 16 * d, g);
            g.setStrokeWidth(0.6f * d);
            c.drawRoundRect(new RectF(r.left + in + 4 * d, r.top + in + 4 * d, r.right - in - 4 * d, r.bottom - in - 4 * d), 12 * d, 12 * d, g);
        } else {
            g.setStrokeWidth(1.4f * d);
            c.drawRect(r.left + in, r.top + in, r.right - in, r.bottom - in, g);
            g.setStrokeWidth(0.6f * d);
            c.drawRect(r.left + in + 4 * d, r.top + in + 4 * d, r.right - in - 4 * d, r.bottom - in - 4 * d, g);
        }
    }

    /** ورقة السمة: الورق وملمسه، وأركان مزخرفة، وإطار مزدوج إن كان في السمة */
    private class ThemePage extends Drawable {
        final PaperDrawable paper;
        final int corners, frame, cornerColor, gold, cstyle;
        ThemePage() {
            String[] t = T();
            paper = new PaperDrawable(readBg(), readTexture(), 0, 0, 0);
            corners = Integer.parseInt(t[9]); frame = thFrame(); cstyle = Integer.parseInt(t[15]);
            cornerColor = c(t[14]); gold = c(t[4]);
        }
        @Override protected void onBoundsChange(android.graphics.Rect b) { paper.setBounds(b); }
        @Override public void draw(Canvas c) {
            paper.draw(c);
            RectF r = new RectF(getBounds());
            float d = getResources().getDisplayMetrics().density;
            float in = 8 * d;
            if (frame > 0) drawThemeFrame(c, r, d, frame, gold);
            if (corners > 0) {
                float size = (corners == 2 ? 104 : 74) * d * Math.min(1.25f, ui);
                float sw = (corners == 2 ? 1.6f : 1.35f) * d;
                float ci = frame > 0 ? in + 4 * d : 5 * d;
                if (cstyle == 1) size *= 0.8f;
                drawCorner(c, r.left + ci, r.top + ci, 1, 1, size, cornerColor, sw, cstyle);
                drawCorner(c, r.right - ci, r.top + ci, -1, 1, size, cornerColor, sw, cstyle);
                if (r.height() > size * 3) {
                    drawCorner(c, r.left + ci, r.bottom - ci, 1, -1, size, cornerColor, sw, cstyle);
                    drawCorner(c, r.right - ci, r.bottom - ci, -1, -1, size, cornerColor, sw, cstyle);
                }
            }
        }
        @Override public void setAlpha(int a) { }
        @Override public void setColorFilter(android.graphics.ColorFilter cf) { }
        @Override public int getOpacity() { return android.graphics.PixelFormat.OPAQUE; }
    }

    private static void diamond(Canvas c, Paint p, float x, float y, float s) {
        android.graphics.Path path = new android.graphics.Path();
        path.moveTo(x, y - s); path.lineTo(x + s, y); path.lineTo(x, y + s); path.lineTo(x - s, y); path.close();
        c.drawPath(path, p);
    }

    /** إطار مذهّب بزخارف في الأركان ووسط الحافتين (الإطار رقم 6) */
    private void drawGoldFrame(Canvas c, android.graphics.RectF r, float d, int gold) {
        Paint g = new Paint(Paint.ANTI_ALIAS_FLAG);
        g.setStyle(Paint.Style.STROKE);
        g.setColor(gold);
        float in = 8 * d, s = 26 * d;
        // الخطان المزدوجان بين الزخارف
        g.setStrokeWidth(1.6f * d);
        c.drawLine(r.left + in + s, r.top + in, r.right - in - s, r.top + in, g);
        c.drawLine(r.left + in + s, r.bottom - in, r.right - in - s, r.bottom - in, g);
        c.drawLine(r.left + in, r.top + in + s, r.left + in, r.bottom - in - s, g);
        c.drawLine(r.right - in, r.top + in + s, r.right - in, r.bottom - in - s, g);
        g.setStrokeWidth(0.7f * d);
        float in2 = in + 4 * d;
        c.drawLine(r.left + in2 + s * 0.8f, r.top + in2, r.right - in2 - s * 0.8f, r.top + in2, g);
        c.drawLine(r.left + in2 + s * 0.8f, r.bottom - in2, r.right - in2 - s * 0.8f, r.bottom - in2, g);
        c.drawLine(r.left + in2, r.top + in2 + s * 0.8f, r.left + in2, r.bottom - in2 - s * 0.8f, g);
        c.drawLine(r.right - in2, r.top + in2 + s * 0.8f, r.right - in2, r.bottom - in2 - s * 0.8f, g);
        corner(c, g, r.left + in, r.top + in, 1, 1, s, d);
        corner(c, g, r.right - in, r.top + in, -1, 1, s, d);
        corner(c, g, r.left + in, r.bottom - in, 1, -1, s, d);
        corner(c, g, r.right - in, r.bottom - in, -1, -1, s, d);
        // زخرفة وسط الحافتين العليا والسفلى
        Paint f = new Paint(Paint.ANTI_ALIAS_FLAG);
        f.setColor(gold);
        float cx = r.centerX();
        for (float y : new float[]{r.top + in, r.bottom - in}) {
            diamond(c, f, cx, y, 4.5f * d);
            c.drawCircle(cx - 10 * d, y, 1.8f * d, f);
            c.drawCircle(cx + 10 * d, y, 1.8f * d, f);
        }
    }

    private void corner(Canvas c, Paint g, float x, float y, int sx, int sy, float s, float d) {
        g.setStrokeWidth(1.4f * d);
        android.graphics.Path p = new android.graphics.Path();
        // قوسان متعاكسان يشكّلان ركنًا مزخرفًا
        p.moveTo(x + sx * s, y);
        p.quadTo(x + sx * s * 0.25f, y + sy * s * 0.25f, x, y + sy * s);
        c.drawPath(p, g);
        android.graphics.Path q = new android.graphics.Path();
        q.moveTo(x + sx * s * 0.62f, y);
        q.quadTo(x, y, x, y + sy * s * 0.62f);
        c.drawPath(q, g);
        Paint f = new Paint(Paint.ANTI_ALIAS_FLAG);
        f.setColor(g.getColor());
        diamond(c, f, x + sx * s * 0.3f, y + sy * s * 0.3f, 3.2f * d);
        c.drawCircle(x + sx * s, y, 1.8f * d, f);
        c.drawCircle(x, y + sy * s, 1.8f * d, f);
    }

    // ------------------------------------------------------------------ أشرطة القارئ في النمط المذهّب
    private boolean chromeHidden;
    private TextView pageLabel;
    private android.widget.SeekBar pageSeek;

    /** خلفية شريط بخط رفيع في أسفله أو أعلاه */
    private Drawable barBg(int color, int line, boolean bottomLine) {
        GradientDrawable l = new GradientDrawable();
        l.setColor(line);
        LayerDrawable ld = new LayerDrawable(new Drawable[]{new ColorDrawable(color), l});
        ld.setLayerGravity(1, bottomLine ? Gravity.BOTTOM : Gravity.TOP);
        ld.setLayerHeight(1, Math.max(1, dp(1)));
        return ld;
    }

    /** الشريط العلوي للقارئ كما في السمة: الأيقونات يمينًا، ثم العنوان والمؤلف، والرجوع يسارًا */
    private void goldenTopBar(Screen sc, LibraryDb.BookRow b) {
        String[] t = T();
        int bar = c(t[1]), ic = c(t[2]);
        boolean lightBar = luminance(bar) > 0.5;
        stickyBar.setBackground(barBg(bar, lightBar ? blend(goldColor(), bar, 0.55f) : bar, true));
        stickyBar.setPadding(dp(4), dp(6), dp(4), dp(6));
        stickyBar.setElevation(lightBar ? 0 : dp(2));
        stickyBar.addView(iconView("search", ic, 42, 10, "بحث في الكتاب", v -> searchInBook(b.id)));
        stickyBar.addView(iconView("palette", ic, 42, 10, "مظهر الصفحة", v -> lookSheet()));
        stickyBar.addView(iconView("speaker", ic, 42, 10, "الاستماع", v -> ttsStart(sc)));
        stickyBar.addView(iconView("Aa", ic, 42, 8, "الخط والتنسيق والمحاذاة", v -> textPanel(0)));
        boolean marked = lib.isMarked(b.id, sc.pno);
        android.widget.ImageView mk = iconView(marked ? "bookmarkF" : "bookmark", marked ? goldColor() : ic, 42, 10, "علامة (اضغط مطوّلًا لعلامة بملاحظة)", v -> toggleMark(sc, b));
        mk.setOnLongClickListener(v -> { markWithNote(sc, b); return true; });
        stickyBar.addView(mk);
        LinearLayout tt = newLin();
        tt.setOrientation(LinearLayout.VERTICAL);
        tt.setPadding(dp(8), 0, dp(4), 0);
        TextView ti = text(b.title, 16, ic, true);
        if (readingFace != null) ti.setTypeface(readingFace, Typeface.BOLD);
        ti.setSingleLine(true);
        ti.setEllipsize(TextUtils.TruncateAt.END);
        tt.addView(ti);
        TextView au = text(b.author.isEmpty() ? "المزيد ⌄" : b.author, 12, blend(ic, bar, 0.28f), false);
        au.setSingleLine(true);
        au.setEllipsize(TextUtils.TruncateAt.END);
        tt.addView(au);
        tt.setBackground(rippleBox(Color.TRANSPARENT, Color.TRANSPARENT, 10, ic));
        tt.setOnClickListener(v -> readerMenu(sc, b));
        tt.setOnLongClickListener(v -> { Screen s = new Screen(INFO); s.book = b.id; navigate(s); return true; });
        tt.setContentDescription("خيارات الكتاب");
        stickyBar.addView(tt, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        stickyBar.addView(iconView("back", ic, 44, 10, "رجوع", v -> goBack()));
    }

    private void toggleMark(Screen sc, LibraryDb.BookRow b) {
        final int mp = sc.pno;
        if (lib.isMarked(b.id, mp)) { toast("الصفحة معلَّمة من قبل — تجدها في «العلامات»"); return; }
        dbWriter.execute(() -> { lib.addMark(b.id, mp, ""); runOnUiThread(this::refreshKeepingScroll); });
        toast("أُضيفت علامة ⭐ — اضغط مطوّلًا لعلامة بملاحظة");
    }

    private void markWithNote(Screen sc, LibraryDb.BookRow b) {
        final int mp = sc.pno;
        inputDialog("علامة بملاحظة", "ملاحظتك على هذه الصفحة", "", note ->
                dbWriter.execute(() -> { lib.addMark(b.id, mp, note); runOnUiThread(() -> { toast("حُفظت العلامة ⭐"); refreshKeepingScroll(); }); }));
    }

    private String pageLabelText(int pno, int n, int step) {
        int pct = Math.round(100f * (pno + 1) / n);
        if (golden()) return "ص " + arNum(pno + 1) + (step == 2 && pno + 1 < n ? "–" + arNum(pno + 2) : "") + " من " + arNum(n) + "  •  " + arNum(pct) + "٪";
        return "ص " + (pno + 1) + (step == 2 && pno + 1 < n ? "–" + (pno + 2) : "") + " من " + n + "  •  " + pct + "٪";
    }

    /** الشريط السفلي: «التالية» على اليمين (أو اليسار حسب الاختيار) والمنزلق ورقم الصفحة والأزرار السريعة */
    private void readerBottomBar(Screen sc, LibraryDb.BookRow b, int n, int step) {
        boolean g = golden();
        boolean nextRight = prefs.getBoolean("next_right", true);
        TextView prev, next;
        if (g) {
            String[] t = T();
            int bar = c(t[6]), ic = c(t[7]), chipBg = c(t[8]);
            boolean lightBar = luminance(bar) > 0.5;
            int acc = lightBar ? thAccent() : goldColor();
            actionBar.setOrientation(LinearLayout.VERTICAL);
            actionBar.setBackground(barBg(bar, lightBar ? blend(goldColor(), bar, 0.55f) : bar, false));
            actionBar.setElevation(lightBar ? 0 : dp(3));
            actionBar.setPadding(dp(10), dp(4), dp(10), dp(8));
            // صف المنزلق: «التالية» في جهة الإبهام المختارة
            LinearLayout row = newLin();
            row.setOrientation(LinearLayout.HORIZONTAL); row.setBaselineAligned(false);
            row.setGravity(Gravity.CENTER_VERTICAL);
            android.widget.ImageView right = iconView("chevR", ic, 44, 11, nextRight ? "الصفحة التالية" : "الصفحة السابقة", null);
            android.widget.ImageView left = iconView("chevL", ic, 44, 11, nextRight ? "الصفحة السابقة" : "الصفحة التالية", null);
            pageSeek = new android.widget.SeekBar(this);
            pageSeek.setMax(Math.max(1, n - 1));
            pageSeek.setProgress(sc.pno);
            pageSeek.setProgressTintList(ColorStateList.valueOf(acc));
            pageSeek.setThumbTintList(ColorStateList.valueOf(acc));
            pageSeek.setProgressBackgroundTintList(ColorStateList.valueOf(blend(ic, bar, 0.7f)));
            pageSeek.setOnSeekBarChangeListener(new android.widget.SeekBar.OnSeekBarChangeListener() {
                public void onProgressChanged(android.widget.SeekBar s, int p, boolean user) {
                    if (user && pageLabel != null) pageLabel.setText(pageLabelText(p, n, 1));
                }
                public void onStartTrackingTouch(android.widget.SeekBar s) { }
                public void onStopTrackingTouch(android.widget.SeekBar s) { goPage(sc, s.getProgress()); }
            });
            row.addView(right);
            row.addView(pageSeek, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            row.addView(left);
            actionBar.addView(row, matchWrap());
            pageLabel = text(pageLabelText(sc.pno, n, step), 13, blend(ic, bar, 0.2f), false);
            pageLabel.setGravity(Gravity.CENTER);
            pageLabel.setPadding(0, 0, 0, dp(6));
            pageLabel.setOnClickListener(v -> gotoDialog(sc, b));
            actionBar.addView(pageLabel, matchWrap());
            // الأزرار السريعة (من اليمين): الوضع الليلي، الإعدادات، علامة مرجعية، الفهرس
            LinearLayout chips = newLin();
            chips.setOrientation(LinearLayout.HORIZONTAL); chips.setBaselineAligned(false);
            List<String[]> items = new ArrayList<>();
            items.add(new String[]{night ? "sun" : "moon", night ? "الوضع النهاري" : "الوضع الليلي"});
            items.add(new String[]{"gear", "الإعدادات"});
            items.add(new String[]{lib.isMarked(b.id, sc.pno) ? "bookmarkF" : "bookmark", "علامة مرجعية"});
            items.add(new String[]{"list", "الفهرس"});
            if (turnMode() == 2) items.add(0, new String[]{autoOn ? "pause" : "play", autoOn ? "إيقاف" : "تمرير"});
            for (int i = 0; i < items.size(); i++) {
                final String key = items.get(i)[0];
                TextView ch = chip(items.get(i)[1], key, ic, chipBg, Color.TRANSPARENT, items.size());
                ch.setOnClickListener(v -> {
                    switch (key) {
                        case "list": { Screen s = new Screen(TOC); s.book = b.id; s.pno = sc.pno; navigate(s); break; }
                        case "bookmark": case "bookmarkF": toggleMark(sc, b); break;
                        case "gear": navigate(new Screen(SETTINGS)); break;
                        case "moon": case "sun": prefs.edit().putInt("night", night ? 2 : 1).apply(); rebuildAll(); break;
                        default: autoOn = !autoOn; if (autoOn) startAutoScroll(); refreshKeepingScroll(); break;
                    }
                });
                chips.addView(ch, weighted(narrowBar() ? 54 : 40, i == 0 ? 0 : 3, i == items.size() - 1 ? 0 : 3));
            }
            actionBar.addView(chips, matchWrap());
            right.setOnClickListener(v -> turn(sc, nextRight ? 1 : -1));
            left.setOnClickListener(v -> turn(sc, nextRight ? -1 : 1));
            return;
        } else {
            prev = button("→ السابقة", card, neutralBorder, sc.pno > 0 ? text : muted, 10, 14);
            pageLabel = button(pageLabelText(sc.pno, n, step), soft, soft, onSoft, 10, 13.5f);
            pageLabel.setContentDescription("الانتقال إلى صفحة");
            pageLabel.setOnClickListener(v -> gotoDialog(sc, b));
            next = button("التالية ←", solid, solid, onSolid, 10, 14);
            pageSeek = null;
            actionBar.addView(nextRight ? next : prev, weighted(42, 0, 3));
            actionBar.addView(pageLabel, weighted(42, 3, 3));
            actionBar.addView(nextRight ? prev : next, weighted(42, 3, 0));
        }
        prev.setOnClickListener(v -> turn(sc, -1));
        next.setOnClickListener(v -> turn(sc, 1));
    }

    // ------------------------------------------------------------------ تقليب الصفحات
    private int turnMode() { return ttsOn ? 0 : Math.max(0, Math.min(2, prefs.getInt("turn_mode", 0))); }
    private int turnDir; // 1 التالية، -1 السابقة (لحركة الانزلاق)

    private void turn(Screen sc, int dir) {
        if (turnMode() != 0) { // في التمرير المتصل: الزر ينزل شاشة أو يصعد شاشة
            scrollView.smoothScrollBy(0, (int) (dir * scrollView.getHeight() * 0.85f));
            return;
        }
        int step = twoUp() ? 2 : 1;
        turnDir = dir;
        goPage(sc, dir > 0 ? sc.pno + step : Math.max(0, sc.pno - step));
    }

    private void slideIn() {
        int dir = turnDir;
        turnDir = 0;
        if (dir == 0 || prefs.getInt("turn_anim", 0) != 0 || contentContainer == null) return;
        float w = contentContainer.getWidth() > 0 ? contentContainer.getWidth() : getResources().getDisplayMetrics().widthPixels;
        // الكتاب العربي: الصفحة التالية تأتي من جهة اليسار
        contentContainer.setTranslationX(dir > 0 ? -w * 0.3f : w * 0.3f);
        contentContainer.setAlpha(0.35f);
        contentContainer.animate().translationX(0).alpha(1f).setDuration(190).start();
    }

    /** لمسة واحدة على الصفحة: الثلث الذي فيه زر «التالية» يقلب للأمام، والثلث المقابل للخلف، والوسط يُظهر الأشرطة ويخفيها */
    private boolean pageTap(MotionEvent e) {
        if (current.type != READ || lib == null) return false;
        if (pageBody != null && pageBody.hasSelection()) return false;
        if ("youtube".equals(readFmt)) return false; // في التفريغات: اللمس للتوقيتات
        int[] loc = new int[2];
        scrollView.getLocationOnScreen(loc);
        float x = e.getRawX(), y = e.getRawY();
        if (y < loc[1] || y > loc[1] + scrollView.getHeight()) return false;
        for (View v : noTapViews) {
            android.graphics.Rect r = new android.graphics.Rect();
            if (v.isShown() && v.getGlobalVisibleRect(r) && r.contains((int) x, (int) y)) return false;
        }
        float w = scrollView.getWidth();
        float rel = (x - loc[0]) / Math.max(1f, w);
        boolean zones = prefs.getBoolean("tap_zones", true);
        if (!zones || (rel > 0.3f && rel < 0.7f)) { toggleChrome(); return true; }
        boolean rightSide = rel >= 0.7f;
        boolean nextRight = prefs.getBoolean("next_right", true);
        turn(current, rightSide == nextRight ? 1 : -1);
        return true;
    }

    private final List<View> noTapViews = new ArrayList<>();

    private void toggleChrome() {
        chromeHidden = !chromeHidden;
        applyReaderChrome();
    }

    private void applyReaderChrome() {
        boolean hide = (chromeHidden || focusMode) && current.type == READ;
        safeVis(stickyBar, hide ? View.GONE : View.VISIBLE);
        safeVis(actionBar, hide ? View.GONE : View.VISIBLE);
        if (!golden() && current.type == READ) {
            boolean f = focusMode || chromeHidden;
            safeVis(topBarView, f ? View.GONE : View.VISIBLE);
            safeVis(bottomNavView, f ? View.GONE : View.VISIBLE);
        }
    }

    /**
     * إظهار/إخفاء بلا انهيار: على بعض أجهزة هواوي (أندرويد 10) قد يبقى في الشريط عنصر فارغ بعد إعادة بنائه،
     * فينهار setVisibility (NullPointerException في dispatchVisibilityChanged). عندها يُعاد بناء الشاشة بدل الانهيار.
     */
    private void safeVis(View v, int vis) {
        if (v == null || v.getVisibility() == vis) return;
        try { v.setVisibility(vis); }
        catch (RuntimeException e) {
            android.util.Log.w("Maktabati", "setVisibility " + e);
            if (v instanceof ViewGroup) { try { ((ViewGroup) v).removeAllViews(); v.setVisibility(vis); } catch (RuntimeException ignored) { } }
            handler.post(() -> { try { refreshKeepingScroll(); } catch (RuntimeException ignored) { } });
        }
    }

    // ------------------------------------------------------------------ التمرير المتصل والتمرير الآلي
    private LinearLayout contBox;
    private int contLast = -1;
    private boolean autoOn;
    private float autoAcc;
    private long autoPauseUntil;

    private void contPages(LibraryDb.BookRow b, Screen sc, List<Book.Toc> toc, int n) {
        contBox = newLin();
        contBox.setOrientation(LinearLayout.VERTICAL);
        contLast = sc.pno - 1;
        contentContainer.addView(contBox);
        for (int i = 0; i < 2 && contLast + 1 < n; i++) contAppend(b, sc, toc);
        if (turnMode() == 2 && autoOn) startAutoScroll();
    }

    private void contAppend(LibraryDb.BookRow b, Screen sc, List<Book.Toc> toc) {
        int p = contLast + 1;
        if (p >= b.pages) return;
        if (contBox.getChildCount() > 0) {
            TextView sep = text("— " + (golden() ? arNum(p + 1) : String.valueOf(p + 1)) + " —", 12, blend(readInk(), readBg(), 0.5f), false);
            sep.setGravity(Gravity.CENTER);
            sep.setPadding(0, dp(10), 0, dp(10));
            contBox.addView(sep, matchWrap());
        }
        View pv = buildPage(b, sc, p, toc, p == sc.pno && contBox.getChildCount() == 0);
        pv.setTag(p);
        contBox.addView(pv, matchWrap());
        contLast = p;
    }

    /** يُستدعى عند كل تمرير: يحدّث رقم الصفحة الظاهرة ويضيف الصفحة التالية قبل الوصول إلى النهاية */
    private void contScrolled() {
        if (contBox == null || current.type != READ || turnMode() == 0) return;
        Screen sc = current;
        int y = scrollView.getScrollY() + dp(60);
        int top = topIn(contBox);
        int shown = sc.pno;
        for (int i = 0; i < contBox.getChildCount(); i++) {
            View v = contBox.getChildAt(i);
            if (!(v.getTag() instanceof Integer)) continue;
            if (top + v.getTop() <= y) shown = (Integer) v.getTag();
        }
        LibraryDb.BookRow b = lib.book(sc.book);
        if (b == null) return;
        if (shown != sc.pno) {
            sc.pno = shown;
            final long bid = b.id; final int pp = shown;
            dbWriter.execute(() -> lib.setLast(bid, pp));
            if (pageLabel != null) pageLabel.setText(pageLabelText(shown, b.pages, 1));
            if (pageSeek != null) pageSeek.setProgress(shown);
        }
        if (scrollView.getScrollY() + scrollView.getHeight() * 2 > top + contBox.getHeight() && contLast + 1 < b.pages) {
            if (contBox.getChildCount() > 90) return; // حدّ للذاكرة: «رجوع» ثم الفتح يكمل من هنا
            contAppend(b, sc, tocOf(b.id));
        }
    }

    private final Runnable autoTick = new Runnable() {
        @Override public void run() {
            if (!autoOn || current.type != READ || turnMode() != 2) return;
            if (System.currentTimeMillis() >= autoPauseUntil) {
                int sp = Math.max(1, Math.min(10, prefs.getInt("auto_speed", 3)));
                autoAcc += sp * 0.22f * getResources().getDisplayMetrics().density;
                int px = (int) autoAcc;
                if (px > 0) { autoAcc -= px; scrollView.scrollBy(0, px); }
            }
            handler.postDelayed(this, 33);
        }
    };

    private void startAutoScroll() {
        handler.removeCallbacks(autoTick);
        handler.postDelayed(autoTick, 900);
    }

    // ------------------------------------------------------------------ لوحة النص: الخط ✦ التنسيق الآلي ✦ الاتجاه والمحاذاة
    private android.app.Dialog panelDlg;

    // ------------------------------------------------------------------ خلفيات القراءة وألوان الكتابة (فوق أي سمة)
    /** الاسم، الخلفية، لون الكتابة، الملمس */
    private static final String[][] PAPERS = {
            {"الأبيض الناصع", "#FFFFFF", "#111111", "0"}, {"ورقي فاتح", "#FBF7EE", "#222222", "1"}, {"الورق الدافئ", "#F6EDD9", "#2B2118", "2"},
            {"ورق قديم", "#EFE2C4", "#3A2A17", "3"}, {"عاجي", "#FFFFF0", "#222222", "0"}, {"كريمي", "#FDF6E3", "#3B3B3B", "0"},
            {"سيبيا", "#F4ECD8", "#5B4636", "1"}, {"رملي", "#E9DCC1", "#3A2E1F", "2"}, {"أخضر مريح", "#E8F3E8", "#1E2B1E", "0"},
            {"نعناعي", "#DFF2E9", "#173226", "0"}, {"سماوي فاتح", "#E8F1FA", "#14213D", "0"}, {"رمادي فاتح", "#EDEDED", "#1C1C1C", "0"},
            {"لافندر", "#F1ECF7", "#2A2140", "0"}, {"وردي هادئ", "#FBEFEF", "#3A1F1F", "0"}, {"خوخي", "#FCEBDD", "#3B2414", "1"},
            {"ورق مسطّر", "#FFFDF5", "#222222", "4"}, {"كتّان", "#F3EEE2", "#2E2A22", "5"}, {"مخطوط", "#E8D5A9", "#3B2412", "3"},
            {"رمادي داكن", "#2B2B2B", "#E6E6E6", "0"}, {"فحمي", "#1E1E1E", "#D9D9D9", "0"}, {"ليلي أزرق", "#14213D", "#E5ECF5", "0"},
            {"أسود تام", "#000000", "#CFCFCF", "0"}, {"بني داكن", "#2A2118", "#EADFCB", "1"}, {"أخضر ليلي", "#10241C", "#D7EBDD", "0"},
            {"ورق ليلي دافئ", "#1F1A14", "#E9DCC3", "2"}};
    private static final String[][] INKS = {{"أسود", "#000000"}, {"أسود ناعم", "#1F1F1F"}, {"بني داكن", "#3B2A17"}, {"سيبيا", "#5B4636"},
            {"كحلي", "#14213D"}, {"أخضر داكن", "#1E3D2B"}, {"عنابي", "#5A1E1E"}, {"رمادي", "#4A4A4A"}, {"أبيض", "#F2F2F2"},
            {"كريمي", "#EADFCB"}, {"ذهبي فاتح", "#E8D29A"}, {"رمادي فاتح", "#C8C8C8"}};

    private void fillBackgrounds(LinearLayout box) {
        int curBg = prefs.getInt(modeKey("c_bg"), 0), curInk = prefs.getInt(modeKey("c_ink"), 0);
        TextView note = text("تُختار فوق أي سمة، وتبقى ما لم ترجع إلى «كما في السمة»." + (night ? " (للوضع الليلي)" : ""), 12.5f, muted, false);
        note.setPadding(dp(4), 0, dp(4), dp(6));
        box.addView(note);
        TextView reset = button("↺ كما في السمة", curBg == 0 && curInk == 0 ? soft : card, neutralBorder, text, 12, 13.5f);
        reset.setOnClickListener(v -> {
            prefs.edit().remove(modeKey("c_bg")).remove(modeKey("c_ink")).remove(modeKey("texture")).apply();
            refreshKeepingScroll(); refillPanel(box, 3);
        });
        box.addView(reset, withBottom(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(40)), 8));
        box.addView(labelSmall("الورق والخلفية"));
        LinearLayout grid = null;
        for (int i = 0; i < PAPERS.length; i++) {
            if (i % 5 == 0) { grid = newLin(); grid.setOrientation(LinearLayout.HORIZONTAL); grid.setBaselineAligned(false); box.addView(grid, withBottom(matchWrap(), 6)); }
            String[] pp = PAPERS[i];
            int bg = c(pp[1]), ink = c(pp[2]);
            boolean sel = curBg == bg;
            LinearLayout cell = newLin();
            cell.setOrientation(LinearLayout.VERTICAL);
            cell.setGravity(Gravity.CENTER_HORIZONTAL);
            TextView sw = text("أ ب", 15, ink, true);
            sw.setGravity(Gravity.CENTER);
            sw.setBackground(new PaperDrawable(bg, Integer.parseInt(pp[3]), 0, 0, 0));
            GradientDrawable fr = roundBoxW(Color.TRANSPARENT, sel ? accent : blend(text, card, 0.6f), 10, sel ? 3 : 1);
            sw.setForeground(fr);
            cell.addView(sw, new LinearLayout.LayoutParams(dp(54), dp(44)));
            TextView nm = text(pp[0], 10.5f, sel ? text : muted, sel);
            nm.setGravity(Gravity.CENTER);
            nm.setSingleLine(true);
            nm.setEllipsize(TextUtils.TruncateAt.END);
            cell.addView(nm, new LinearLayout.LayoutParams(dp(62), ViewGroup.LayoutParams.WRAP_CONTENT));
            cell.setOnClickListener(v -> {
                prefs.edit().putInt(modeKey("c_bg"), bg).putInt(modeKey("c_ink"), ink).putInt(modeKey("texture"), Integer.parseInt(pp[3])).apply();
                refreshKeepingScroll(); refillPanel(box, 3);
            });
            grid.addView(cell, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        }
        box.addView(labelSmall("لون الكتابة"));
        LinearLayout ir = null;
        for (int i = 0; i < INKS.length; i++) {
            if (i % 6 == 0) { ir = newLin(); ir.setOrientation(LinearLayout.HORIZONTAL); ir.setBaselineAligned(false); box.addView(ir, withBottom(matchWrap(), 6)); }
            int col = c(INKS[i][1]);
            boolean sel = curInk == col;
            View dot = new View(this);
            GradientDrawable g = new GradientDrawable();
            g.setShape(GradientDrawable.OVAL);
            g.setColor(col);
            g.setStroke(dp(sel ? 3 : 1), sel ? accent : blend(col, Color.GRAY, 0.5f));
            dot.setBackground(g);
            dot.setContentDescription(INKS[i][0]);
            dot.setOnClickListener(v -> { prefs.edit().putInt(modeKey("c_ink"), col).apply(); refreshKeepingScroll(); refillPanel(box, 3); });
            LinearLayout.LayoutParams dl = new LinearLayout.LayoutParams(0, dp(36), 1f);
            dl.setMargins(dp(8), dp(2), dp(8), dp(2));
            ir.addView(dot, dl);
        }
        box.addView(labelSmall("ملمس الورق"));
        HorizontalScrollView hs = new HorizontalScrollView(this);
        hs.setPadding(0, dp(2), 0, dp(4));
        hs.setClipToPadding(false);
        hs.setHorizontalScrollBarEnabled(false);
        LinearLayout tr = newLin();
        tr.setOrientation(LinearLayout.HORIZONTAL); tr.setBaselineAligned(false);
        for (int t = 0; t < TEXTURES.length; t++) {
            final int tt = t;
            boolean sel = readTexture() == t;
            TextView chip = button(TEXTURES[t], sel ? solid : card, sel ? solid : neutralBorder, sel ? onSolid : text, 16, 13);
            chip.setOnClickListener(v -> { prefs.edit().putInt(modeKey("texture"), tt).apply(); refreshKeepingScroll(); refillPanel(box, 3); });
            LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(36));
            cl.setMarginEnd(dp(6));
            chip.setPadding(dp(14), 0, dp(14), 0);
            tr.addView(chip, cl);
        }
        hs.addView(tr);
        box.addView(hs, withBottom(matchWrap(), 6));
    }

    private void textPanel(int tab) {
        if (current.type != READ) return;
        if (panelDlg != null && panelDlg.isShowing()) panelDlg.dismiss();
        android.app.Dialog d = new android.app.Dialog(this);
        d.requestWindowFeature(android.view.Window.FEATURE_NO_TITLE);
        LinearLayout box = newLin();
        box.setOrientation(LinearLayout.VERTICAL);
        box.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        box.setPadding(dp(14), dp(10), dp(14), dp(12));
        ScrollView sv = new ScrollView(this);
        sv.addView(box);
        d.setContentView(sv);
        panelDlg = d;
        fillPanel(box, tab);
        if (d.getWindow() != null) {
            android.view.Window w = d.getWindow();
            w.setGravity(Gravity.BOTTOM);
            GradientDrawable bg = new GradientDrawable();
            bg.setColor(card);
            float r = dp(18);
            bg.setCornerRadii(new float[]{r, r, r, r, 0, 0, 0, 0});
            w.setBackgroundDrawable(bg);
            w.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, Math.round(getResources().getDisplayMetrics().heightPixels * 0.52f));
            w.setDimAmount(0.12f);
            w.getDecorView().setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        }
        d.show();
    }

    private void refillPanel(LinearLayout box, int tab) { box.removeAllViews(); fillPanel(box, tab); }

    private void fillPanel(LinearLayout box, int tab) {
        // مقبض اللوحة
        View grab = new View(this);
        grab.setBackground(roundBox(blend(text, card, 0.7f), blend(text, card, 0.7f), 3));
        LinearLayout.LayoutParams gl = new LinearLayout.LayoutParams(dp(38), dp(4));
        gl.gravity = Gravity.CENTER_HORIZONTAL;
        gl.bottomMargin = dp(8);
        box.addView(grab, gl);
        // التبويبات بخط سفلي للمختار
        String[] tabs = {"الخط", "التنسيق", "المحاذاة", "الخلفية"};
        String[] tabIcons = {"Aa", "check", "lines", "palette"};
        LinearLayout tr = newLin();
        tr.setOrientation(LinearLayout.HORIZONTAL); tr.setBaselineAligned(false);
        int acc = golden() ? thAccent() : accentStroke();
        for (int i = 0; i < tabs.length; i++) {
            final int k = i;
            boolean on = i == tab;
            TextView t = text(tabs[i], 14, on ? (golden() && thDark() ? goldColor() : ink) : muted, on);
            t.setGravity(Gravity.CENTER);
            t.setPadding(dp(4), dp(8), dp(4), dp(8));
            if (on) t.setBackground(barBg(Color.TRANSPARENT, acc, true));
            t.setText(withIcon(tabIcons[i], tabs[i]));
            t.setOnClickListener(v -> refillPanel(box, k));
            tr.addView(t, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        }
        box.addView(tr, withBottom(matchWrap(), 12));
        final long book = current.book;
        if (tab == 0) {
            // الخطوط: كل خط يُكتب اسمه به
            HorizontalScrollView hs = new HorizontalScrollView(this);
            hs.setPadding(0, dp(2), 0, dp(4));
            hs.setClipToPadding(false);
            hs.setHorizontalScrollBarEnabled(false);
            LinearLayout fr = newLin();
            fr.setOrientation(LinearLayout.HORIZONTAL); fr.setBaselineAligned(false);
            int rf = prefs.getInt("readfont", 2);
            for (int f = 0; f < FONT_NAMES.length; f++) {
                final int ff = f;
                String nm = FONT_NAMES[f].split(" — ")[0].replace(" (Noto Naskh)", "");
                TextView chip = text(f == 0 ? nm : "خط " + nm, 14.5f, f == rf ? ink : text, f == rf);
                Typeface tf = fontAt(f);
                if (tf != null) chip.setTypeface(tf, f == rf ? Typeface.BOLD : Typeface.NORMAL);
                chip.setGravity(Gravity.CENTER);
                chip.setPadding(dp(16), dp(2), dp(16), dp(2));
                chip.setBackground(rippleBox(f == rf ? soft : card, f == rf ? acc : neutralBorder, 20, ink));
                chip.setOnClickListener(v -> {
                    prefs.edit().putInt("readfont", ff).apply();
                    loadReadingFace();
                    refreshKeepingScroll();
                    refillPanel(box, 0);
                });
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(40));
                lp.setMarginEnd(dp(6));
                fr.addView(chip, lp);
            }
            hs.addView(fr);
            box.addView(hs, withBottom(matchWrap(), 10));
            sliderIcons(box, "Aa", "حجم الخط", Math.round(fontSp), (int) FONT_MIN, (int) FONT_MAX,
                    v -> { for (Object[] o : liveTexts) ((TextView) o[0]).setTextSize(TypedValue.COMPLEX_UNIT_DIP, Math.max(FONT_MIN - 3, v * (Float) o[1]) * ui * Math.min(sysScale, 1.5f)); },
                    v -> { fontSp = v; prefs.edit().putFloat("font", fontSp).apply(); refreshKeepingScroll(); });
            sliderIcons(box, "lines", "تباعد الأسطر", Math.round(lineExtra()), 0, 28,
                    v -> { for (Object[] o : liveTexts) ((TextView) o[0]).setLineSpacing(dp(v), 1f); },
                    v -> { prefs.edit().putFloat("line_dp", v).apply(); refreshKeepingScroll(); });
            sliderIcons(box, "margins", "الهوامش", baseMargin(), 0, 60, null,
                    v -> { prefs.edit().putInt("margin_dp", v).remove("margin_r").remove("margin_l").apply(); refreshKeepingScroll(); });
            box.addView(labelSmall("المحاذاة"));
            box.addView(alignRow(alignBody(), i -> {
                prefs.edit().putInt("align", i).putBoolean("justify", i == 1).apply();
                refreshKeepingScroll(); refillPanel(box, 0);
            }, false), withBottom(matchWrap(), 8));
            addSwitchRow(box, "التنسيق الآلي (لهذا الكتاب)", autoFmt(book), on -> { setAutoFmt(book, on); refreshKeepingScroll(); });
            addSwitchRow(box, "تجاهل تنسيق الكتاب الأصلي", ignoreStyle(), on -> { prefs.edit().putBoolean("ignore_style", on).apply(); refreshKeepingScroll(); });
            // دوائر السمات للتبديل السريع
            box.addView(labelSmall("السمة"));
            HorizontalScrollView chs = new HorizontalScrollView(this);
            chs.setPadding(0, dp(2), 0, dp(4));
            chs.setClipToPadding(false);
            chs.setHorizontalScrollBarEnabled(false);
            LinearLayout circles = newLin();
            circles.setOrientation(LinearLayout.HORIZONTAL); circles.setBaselineAligned(false);
            circles.setGravity(Gravity.CENTER);
            chs.addView(circles);
            for (int i = 0; i < TH.length; i++) {
                final int k = i;
                int col = c(TH[i][13]);
                boolean sel = golden() && gstyle() == i;
                View dot = new View(this);
                GradientDrawable g = new GradientDrawable();
                g.setShape(GradientDrawable.OVAL);
                g.setColor(col);
                g.setStroke(dp(sel ? 3 : 1), sel ? acc : blend(col, Color.BLACK, 0.25f));
                dot.setBackground(g);
                dot.setContentDescription(TH[i][0]);
                dot.setOnClickListener(v -> { if (panelDlg != null) panelDlg.dismiss(); applyGoldenStyle(k); handler.postDelayed(() -> textPanel(0), 250); });
                LinearLayout.LayoutParams dl = new LinearLayout.LayoutParams(dp(34), dp(34));
                dl.setMargins(dp(7), dp(2), dp(7), dp(4));
                circles.addView(dot, dl);
            }
            box.addView(chs, withBottom(matchWrap(), 4));
            box.addView(labelSmall("الإطار حول النص"));
            box.addView(segmented(new String[]{"كما في السمة", "بإطار", "بلا إطار"}, prefs.getInt("th_frame", -1) == 1 ? 1 : prefs.getInt("th_frame", -1) == 0 ? 2 : 0,
                    i -> { prefs.edit().putInt("th_frame", i == 0 ? -1 : i == 1 ? 1 : 0).apply(); refreshKeepingScroll(); refillPanel(box, 0); }), withBottom(matchWrap(), 4));
        } else if (tab == 1) {
            TextView note = text("التنسيق الآلي للعرض فقط: نص الكتاب الأصلي محفوظ كما هو، وتستطيع إطفاءه في أي وقت.", 12.5f, muted, false);
            note.setPadding(dp(4), 0, dp(4), dp(6));
            box.addView(note);
            addSwitchRow(box, "تفعيله لهذا الكتاب", autoFmt(book), on -> { setAutoFmt(book, on); refreshKeepingScroll(); });
            addSwitchRow(box, "تفعيله لكل الكتب", prefs.getBoolean("af_all", false), on -> {
                prefs.edit().putBoolean("af_all", on).putStringSet("af_off", new HashSet<>()).apply();
                refreshKeepingScroll(); refillPanel(box, 1);
            });
            box.addView(sectionLabel("ماذا يُصلح؟"));
            String[][] opts = {{"af_spaces", "إزالة المسافات والأسطر الفارغة الزائدة", "1"},
                    {"af_punct", "إصلاح المسافات حول ، . ؛ : ؟", "1"},
                    {"af_join", "وصل الأسطر المكسورة في وسط الجملة", "1"},
                    {"af_refs", "توحيد أرقام الحواشي: [1] و( 1 ) ← (1)", "1"},
                    {"af_brackets", "إصلاح أقواس الآيات ﴿ ﴾ المقلوبة", "1"},
                    {"af_tatweel", "حذف التطويل (ـــ)", "0"}};
            for (String[] o : opts)
                addSwitchRow(box, o[1], prefs.getBoolean(o[0], o[2].equals("1")), on -> { prefs.edit().putBoolean(o[0], on).apply(); refreshKeepingScroll(); });
        } else if (tab == 3) {
            fillBackgrounds(box);
        } else {
            box.addView(labelSmall("اتجاه النص"));
            box.addView(segmented(new String[]{"من اليمين", "من اليسار", "تلقائي"}, prefs.getInt("tdir", 0),
                    i -> { prefs.edit().putInt("tdir", i).apply(); refreshKeepingScroll(); refillPanel(box, 2); }), withBottom(matchWrap(), 8));
            box.addView(labelSmall("محاذاة المتن"));
            box.addView(alignRow(alignBody(), i -> {
                prefs.edit().putInt("align", i).putBoolean("justify", i == 1).apply();
                refreshKeepingScroll(); refillPanel(box, 2);
            }, false), withBottom(matchWrap(), 8));
            box.addView(labelSmall("محاذاة الحواشي"));
            box.addView(alignRow(prefs.getInt("align_f", -1), i -> {
                prefs.edit().putInt("align_f", i).apply(); refreshKeepingScroll(); refillPanel(box, 2);
            }, true), withBottom(matchWrap(), 8));
            box.addView(labelSmall("محاذاة العناوين"));
            box.addView(segmented(new String[]{"وسط", "يمين", "يسار"}, alignTitle(),
                    i -> { prefs.edit().putInt("align_t", i).putBoolean("center_titles", i == 0).apply(); refreshKeepingScroll(); refillPanel(box, 2); }), withBottom(matchWrap(), 8));
            sliderRow(box, "الهامش الأيمن", marginR(), 0, 70, v -> v + "", null,
                    v -> { prefs.edit().putInt("margin_r", v).apply(); refreshKeepingScroll(); });
            sliderRow(box, "الهامش الأيسر", marginL(), 0, 70, v -> v + "", null,
                    v -> { prefs.edit().putInt("margin_l", v).apply(); refreshKeepingScroll(); });
            box.addView(labelSmall("موضع الحواشي"));
            box.addView(segmented(new String[]{"أسفل الصفحة", "مطوية", "مخفية"}, footPos(),
                    i -> { setFootPos(i); refreshKeepingScroll(); refillPanel(box, 2); }), withBottom(matchWrap(), 4));
        }
    }

    private int footPos() { return !prefs.getBoolean("show_foot", true) ? 2 : prefs.getBoolean("foot_collapsed", false) ? 1 : 0; }
    private void setFootPos(int i) { prefs.edit().putBoolean("show_foot", i != 2).putBoolean("foot_collapsed", i == 1).apply(); }

    private View alignRow(int sel, IntPick pick, boolean withSame) {
        String[] l = withSame ? new String[]{"كالمتن", "يمين", "ضبط", "وسط", "يسار"} : new String[]{"يمين", "ضبط", "وسط", "يسار"};
        LinearLayout row = newLin();
        row.setOrientation(LinearLayout.HORIZONTAL); row.setBaselineAligned(false);
        for (int i = 0; i < l.length; i++) {
            final int val = withSame ? i - 1 : i;
            boolean on = val == sel;
            TextView b = button(l[i], on ? solid : card, on ? solid : neutralBorder, on ? onSolid : text, 10, 13);
            b.setOnClickListener(v -> pick.pick(val));
            row.addView(b, weighted(38, i == 0 ? 0 : 3, i == l.length - 1 ? 0 : 3));
        }
        return row;
    }

    /** منزلق بأيقونة في أوله والرقم في آخره (لوحة Aa) */
    private void sliderIcons(LinearLayout box, String icon, String desc, int val, int min, int max, IntPick live, IntPick done) {
        LinearLayout row = newLin();
        row.setOrientation(LinearLayout.HORIZONTAL); row.setBaselineAligned(false);
        row.setGravity(Gravity.CENTER_VERTICAL);
        int acc = golden() ? thAccent() : accentStroke();
        android.widget.ImageView ic = iconView(icon, muted, 34, 7, desc, null);
        row.addView(ic);
        android.widget.SeekBar sb = new android.widget.SeekBar(this);
        sb.setMax(max - min);
        sb.setProgress(Math.max(0, Math.min(max - min, val - min)));
        sb.setProgressTintList(ColorStateList.valueOf(acc));
        sb.setThumbTintList(ColorStateList.valueOf(acc));
        sb.setContentDescription(desc);
        TextView v = text(golden() ? arNum(val) : String.valueOf(val), 14, ink, true);
        v.setGravity(Gravity.CENTER);
        sb.setOnSeekBarChangeListener(new android.widget.SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(android.widget.SeekBar s, int p, boolean user) {
                v.setText(golden() ? arNum(p + min) : String.valueOf(p + min));
                if (user && live != null) live.pick(p + min);
            }
            public void onStartTrackingTouch(android.widget.SeekBar s) { }
            public void onStopTrackingTouch(android.widget.SeekBar s) { done.pick(s.getProgress() + min); }
        });
        row.addView(sb, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        row.addView(v, new LinearLayout.LayoutParams(dp(36), ViewGroup.LayoutParams.WRAP_CONTENT));
        box.addView(row, withBottom(matchWrap(), 4));
    }

    private interface IntFmt { String f(int v); }

    private void sliderRow(LinearLayout box, String label, int val, int min, int max, IntFmt fmt, IntPick live, IntPick done) {
        LinearLayout row = newLin();
        row.setOrientation(LinearLayout.HORIZONTAL); row.setBaselineAligned(false);
        row.setGravity(Gravity.CENTER_VERTICAL);
        TextView l = text(label, 14, text, false);
        row.addView(l, new LinearLayout.LayoutParams(dp(96), ViewGroup.LayoutParams.WRAP_CONTENT));
        android.widget.SeekBar sb = new android.widget.SeekBar(this);
        sb.setMax(max - min);
        sb.setProgress(Math.max(0, Math.min(max - min, val - min)));
        sb.setProgressTintList(ColorStateList.valueOf(accentStroke()));
        sb.setThumbTintList(ColorStateList.valueOf(accentStroke()));
        TextView v = text(fmt.f(val), 14, ink, true);
        v.setGravity(Gravity.CENTER);
        sb.setOnSeekBarChangeListener(new android.widget.SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(android.widget.SeekBar s, int p, boolean user) {
                v.setText(fmt.f(p + min));
                if (user && live != null) live.pick(p + min);
            }
            public void onStartTrackingTouch(android.widget.SeekBar s) { }
            public void onStopTrackingTouch(android.widget.SeekBar s) { done.pick(s.getProgress() + min); }
        });
        row.addView(sb, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        row.addView(v, new LinearLayout.LayoutParams(dp(40), ViewGroup.LayoutParams.WRAP_CONTENT));
        box.addView(row, withBottom(matchWrap(), 6));
    }

    // ------------------------------------------------------------------ الأغلفة: غلاف الكتاب الأصلي أو غلاف مولَّد بالعنوان
    private static final String[][] COVER_COLORS = {
            {"#0F3B33", "#C9A65A"}, {"#4A1C26", "#D8B26E"}, {"#14213D", "#D9B25F"}, {"#3B2A20", "#E1B866"},
            {"#141414", "#D4AF37"}, {"#2F3A2B", "#C08552"}, {"#0E4A4F", "#F0D9A7"}, {"#2E1A47", "#CDA349"},
            {"#5A1A2B", "#E6B89C"}, {"#7A3E0C", "#F4D9A0"}, {"#1F5C3F", "#E6C77E"}, {"#6B4A26", "#F0D9A7"}};
    private final android.util.LruCache<Long, Bitmap> coverCache = new android.util.LruCache<Long, Bitmap>(24 * 1024 * 1024) {
        @Override protected int sizeOf(Long k, Bitmap b) { return b.getByteCount(); }
    };
    private final Set<Long> noCover = java.util.Collections.synchronizedSet(new HashSet<>());

    private File coverFile(long id) { return new File(new File(getFilesDir(), "covers"), id + ".img"); }

    private Bitmap coverBitmap(long id) {
        if (noCover.contains(id)) return null;
        Bitmap b = coverCache.get(id);
        if (b != null) return b;
        File f = coverFile(id);
        if (!f.exists()) { noCover.add(id); return null; }
        try {
            android.graphics.BitmapFactory.Options o = new android.graphics.BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            android.graphics.BitmapFactory.decodeFile(f.getPath(), o);
            int s = 1;
            while (o.outWidth / (s * 2) >= 260) s *= 2;
            o = new android.graphics.BitmapFactory.Options();
            o.inSampleSize = s;
            b = android.graphics.BitmapFactory.decodeFile(f.getPath(), o);
        } catch (Throwable t) { b = null; }
        if (b == null) noCover.add(id); else coverCache.put(id, b);
        return b;
    }

    /** غلاف بنسبة 2:3 يُرسم بأي حجم */
    private class CoverView extends View {
        final LibraryDb.BookRow b;
        final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        final android.text.TextPaint tp = new android.text.TextPaint(Paint.ANTI_ALIAS_FLAG);
        CoverView(LibraryDb.BookRow b) { super(MainActivity.this); this.b = b; }

        @Override protected void onMeasure(int w, int h) {
            int width = MeasureSpec.getSize(w);
            setMeasuredDimension(width, Math.round(width * 1.48f));
        }

        @Override protected void onDraw(Canvas c) {
            float w = getWidth(), h = getHeight(), d = getResources().getDisplayMetrics().density;
            android.graphics.RectF r = new android.graphics.RectF(0, 0, w, h);
            Bitmap bm = coverBitmap(b.id);
            float rad = 4 * d;
            if (bm != null) {
                android.graphics.Path clip = new android.graphics.Path();
                clip.addRoundRect(r, rad, rad, android.graphics.Path.Direction.CW);
                c.save();
                c.clipPath(clip);
                // يملأ الغلاف مع قصّ الزائد
                float sc = Math.max(w / bm.getWidth(), h / bm.getHeight());
                float bw = bm.getWidth() * sc, bh = bm.getHeight() * sc;
                c.drawBitmap(bm, null, new android.graphics.RectF((w - bw) / 2, (h - bh) / 2, (w + bw) / 2, (h + bh) / 2), p);
                c.restore();
            } else {
                String[] col = COVER_COLORS[(int) (Math.abs((long) b.title.hashCode()) % COVER_COLORS.length)];
                int bg = c(col[0]), gold = c(col[1]);
                p.setShader(new android.graphics.LinearGradient(0, 0, w, h, blend(bg, Color.WHITE, 0.08f), blend(bg, Color.BLACK, 0.25f), Shader.TileMode.CLAMP));
                c.drawRoundRect(r, rad, rad, p);
                p.setShader(null);
                // ظهر الكتاب
                p.setColor(Color.argb(60, 0, 0, 0));
                c.drawRect(w - 6 * d, 0, w - 3 * d, h, p);
                p.setStyle(Paint.Style.STROKE);
                p.setColor(gold);
                float m1 = Math.max(4 * d, w * 0.05f);
                p.setStrokeWidth(Math.max(1f, w * 0.012f));
                c.drawRect(m1, m1, w - m1 - 3 * d, h - m1, p);
                p.setStrokeWidth(Math.max(0.6f, w * 0.005f));
                c.drawRect(m1 * 1.6f, m1 * 1.6f, w - m1 * 1.6f - 3 * d, h - m1 * 1.6f, p);
                p.setStyle(Paint.Style.FILL);
                if (w >= 64 * d) {
                    // أركان مزخرفة صغيرة وتاج فوق العنوان وتحته
                    float cs = w * 0.26f, ci = m1 * 1.6f, sw = Math.max(0.8f, w * 0.008f);
                    float rx = w - 3 * d - ci;
                    Vec.corner(c, ci, ci, 1, 1, cs, gold, sw);
                    Vec.corner(c, rx, ci, -1, 1, cs, gold, sw);
                    Vec.corner(c, ci, h - ci, 1, -1, cs, gold, sw);
                    Vec.corner(c, rx, h - ci, -1, -1, cs, gold, sw);
                    Vec.flourishCrest(c, (w - 3 * d) / 2, h * 0.3f, w * 0.2f, gold, false, sw);
                    Vec.flourishCrest(c, (w - 3 * d) / 2, h * 0.66f, w * 0.2f, gold, true, sw);
                } else {
                    diamond(c, p, (w - 4 * d) / 2, h * 0.2f, 4 * d);
                    diamond(c, p, (w - 4 * d) / 2, h * 0.8f, 4 * d);
                }
                if (w < 64 * d) { drawProgress(c, w, h, d); return; } // غلاف صغير في القائمة: بلا كتابة
                tp.setColor(gold);
                tp.setTextSize(Math.max(9 * d, w * 0.105f));
                if (readingFace != null) tp.setTypeface(Typeface.create(readingFace, Typeface.BOLD));
                else tp.setFakeBoldText(true);
                int tw = Math.max(10, Math.round(w - 28 * d));
                android.text.StaticLayout sl = new android.text.StaticLayout(shorten(b.title, 70), tp, tw,
                        Layout.Alignment.ALIGN_CENTER, 1f, 0f, false);
                int lines = Math.min(sl.getLineCount(), 4);
                float th = sl.getLineBottom(lines - 1);
                c.save();
                c.translate(12 * d, h * 0.47f - th / 2);
                c.clipRect(0, 0, tw, th);
                sl.draw(c);
                c.restore();
                if (!b.author.isEmpty() && w > 70 * d) {
                    tp.setTextSize(Math.max(8 * d, w * 0.07f));
                    tp.setTypeface(Typeface.DEFAULT);
                    tp.setFakeBoldText(false);
                    tp.setColor(blend(gold, bg, 0.2f));
                    android.text.StaticLayout al = new android.text.StaticLayout(shorten(b.author, 40), tp, tw, Layout.Alignment.ALIGN_CENTER, 1f, 0f, false);
                    c.save();
                    c.translate(12 * d, h * 0.86f - al.getLineBottom(0));
                    c.clipRect(0, 0, tw, al.getLineBottom(0));
                    al.draw(c);
                    c.restore();
                }
            }
            drawProgress(c, w, h, d);
        }

        private void drawProgress(Canvas c, float w, float h, float d) {
            // شريط التقدم في القراءة
            if (b.lastOpen > 0 && b.pages > 0) {
                float f = Math.min(1f, (b.lastPg + 1f) / b.pages);
                p.setColor(Color.argb(120, 0, 0, 0));
                c.drawRect(0, h - 4 * d, w, h, p);
                p.setColor(c("#E0B04A"));
                c.drawRect(w - w * f, h - 4 * d, w, h, p);
            }
        }
    }

    private int libView() { return Math.max(0, Math.min(2, prefs.getInt("lib_view", golden() ? 0 : 2))); }

    private int gridCols(float cellDp) {
        int wdp = getResources().getConfiguration().screenWidthDp;
        if (libTwoPane()) wdp = Math.round(wdp * 0.72f);
        return Math.max(golden() ? 2 : 3, Math.min(9, Math.round(Math.min(wdp, 1500) / (cellDp * ui))));
    }

    private boolean libTwoPane() { return getResources().getConfiguration().screenWidthDp >= 840; }

    private View bookCell(LibraryDb.BookRow b, boolean withTitle) {
        LinearLayout cell = newLin();
        cell.setOrientation(LinearLayout.VERTICAL);
        CoverView cv = new CoverView(b);
        cv.setElevation(dp(3));
        cell.addView(cv, matchWrap());
        if (withTitle) {
            TextView t = text(b.title, golden() ? 14 : 12.5f, text, true);
            if (golden() && readingFace != null) t.setTypeface(readingFace, Typeface.BOLD);
            t.setMaxLines(2);
            t.setEllipsize(TextUtils.TruncateAt.END);
            t.setPadding(dp(1), dp(6), dp(1), 0);
            cell.addView(t);
            if (!b.author.isEmpty()) {
                TextView a = text(b.author, 11.5f, muted, false);
                a.setSingleLine(true);
                a.setEllipsize(TextUtils.TruncateAt.END);
                cell.addView(a);
            }
            if (golden()) {
                // شريط التقدم والنسبة
                LinearLayout pr = newLin();
                pr.setOrientation(LinearLayout.HORIZONTAL); pr.setBaselineAligned(false);
                pr.setGravity(Gravity.CENTER_VERTICAL);
                int pct = b.lastOpen > 0 && b.pages > 0 ? Math.round(100f * (b.lastPg + 1) / b.pages) : 0;
                android.widget.ProgressBar pb = new android.widget.ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
                pb.setMax(100);
                pb.setProgress(pct);
                pb.setProgressTintList(ColorStateList.valueOf(thAccent()));
                pb.setProgressBackgroundTintList(ColorStateList.valueOf(blend(thAccent(), page, 0.75f)));
                pr.addView(pb, new LinearLayout.LayoutParams(0, dp(4), 1f));
                TextView pc = text(pct >= 100 ? "مكتمل" : b.lastOpen > 0 ? arNum(pct) + "٪" : "جديد", 11, muted, false);
                pc.setPadding(dp(6), 0, 0, 0);
                pr.addView(pc);
                cell.addView(pr, withTop(matchWrap(), 4));
            }
        }
        cell.setOnClickListener(v -> openBook(b.id, -1, ""));
        cell.setOnLongClickListener(v -> { bookMenu(b.id); return true; });
        return cell;
    }

    /** شبكة الأغلفة أو الرفوف الخشبية */
    private void booksGrid(LinearLayout box, List<LibraryDb.BookRow> list, boolean shelves) {
        int cols = gridCols(shelves ? 104 : golden() ? 165 : 116);
        LinearLayout area = box;
        if (shelves) {
            area = newLin();
            area.setOrientation(LinearLayout.VERTICAL);
            area.setPadding(dp(10), dp(12), dp(10), dp(4));
            area.setBackground(woodBack());
            box.addView(area, matchWrap());
        }
        for (int i = 0; i < list.size(); i += cols) {
            LinearLayout row = newLin();
            row.setOrientation(LinearLayout.HORIZONTAL); row.setBaselineAligned(false);
            row.setGravity(shelves ? Gravity.BOTTOM : Gravity.TOP);
            row.setBaselineAligned(false);
            for (int k = 0; k < cols; k++) {
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                lp.setMargins(dp(shelves ? 5 : 6), 0, dp(shelves ? 5 : 6), 0);
                if (i + k < list.size()) row.addView(bookCell(list.get(i + k), !shelves), lp);
                else row.addView(new View(this), new LinearLayout.LayoutParams(0, 0, 1f)); // خانة فارغة بلا ارتفاع
            }
            area.addView(row, withBottom(matchWrap(), shelves ? 0 : 14));
            if (shelves) {
                View plank = new View(this);
                plank.setBackground(plank());
                plank.setElevation(dp(2));
                LinearLayout.LayoutParams pl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(14));
                pl.setMargins(-dp(6), 0, -dp(6), dp(16));
                area.addView(plank, pl);
            }
        }
    }

    private Drawable woodBack() {
        if (golden() && !thDark()) {
            GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[]{c("#F1E4C8"), c("#E6D3AC"), c("#EFE0C0")});
            g.setCornerRadius(dp(10));
            g.setStroke(Math.max(1, dp(1)), c("#D2B88A"));
            return g;
        }
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[]{c("#4A3320"), c("#3A2716"), c("#4A3320")});
        g.setCornerRadius(dp(10));
        return g;
    }

    private Drawable plank() {
        if (golden() && !thDark()) {
            GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[]{c("#E2C99A"), c("#C9A56E"), c("#9C7A48")});
            g.setCornerRadius(dp(2));
            return g;
        }
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[]{c("#B07A45"), c("#8A5A2E"), c("#5E3B1C")});
        g.setCornerRadius(dp(2));
        return g;
    }

    /** في التابلت: الأقسام في عمود والكتب بجانبها */
    private void booksTwoPane(Screen sc) {
        LinearLayout two = newLin();
        two.setOrientation(LinearLayout.HORIZONTAL); two.setBaselineAligned(false);
        two.setBaselineAligned(false);
        LinearLayout cats = newLin();
        cats.setOrientation(LinearLayout.VERTICAL);
        cats.setBackground(surface(14, false));
        cats.setPadding(dp(8), dp(8), dp(8), dp(8));
        cats.addView(sectionLabel("الأقسام"));
        List<Object[]> items = new ArrayList<>();
        items.add(new Object[]{-1L, "كل الكتب", (int) lib.bookCount()});
        for (LibraryDb.Cat c : lib.cats()) items.add(new Object[]{c.id, c.name, c.count});
        for (Object[] it : items) {
            long id = (Long) it[0];
            boolean on = id == sc.cat;
            TextView t = text("🗂 " + it[1] + "  (" + it[2] + ")", 14.5f, on ? onSoft : text, on);
            t.setPadding(dp(10), dp(10), dp(10), dp(10));
            t.setBackground(rippleBox(on ? soft : Color.TRANSPARENT, on ? accentStroke() : Color.TRANSPARENT, 10, ink));
            t.setOnClickListener(v -> { sc.cat = id; sc.page = 0; sc.filter = ""; refreshKeepingScroll(); });
            cats.addView(t, withBottom(matchWrap(), 2));
        }
        LinearLayout right = newLin();
        right.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 0.28f);
        cl.setMarginEnd(dp(14));
        two.addView(cats, cl);
        two.addView(right, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 0.72f));
        contentContainer.addView(two);
        LinearLayout saved = contentContainer;
        contentContainer = right;
        try { renderBooksBody(sc); } finally { contentContainer = saved; }
    }

    // ------------------------------------------------------------------ الفهرس: كلاسيكي بأرقام ذهبية، أو بطاقات، أو قائمة
    private int tocView() { return Math.max(0, Math.min(2, prefs.getInt("toc_view", golden() ? 0 : 2))); }

    private TextView goldBadge(String s) {
        TextView b = new TextView(this);
        b.setText(s);
        size(b, s.length() > 3 ? 10.5f : 12.5f);
        b.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        b.setGravity(Gravity.CENTER);
        int gold = golden() ? goldColor() : accentStroke();
        b.setTextColor(luminance(gold) > 0.5 ? c("#2B1E0A") : Color.WHITE);
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.OVAL);
        g.setColor(gold);
        g.setStroke(Math.max(1, dp(1.5f)), blend(gold, Color.WHITE, 0.45f));
        b.setBackground(g);
        return b;
    }

    private View tocRowClassic(Book.Toc t, int num, boolean here, long book) {
        LinearLayout row = newLin();
        row.setOrientation(LinearLayout.HORIZONTAL); row.setBaselineAligned(false);
        row.setGravity(Gravity.CENTER_VERTICAL);
        int indent = Math.min(4, t.level - 1) * 18;
        row.setPaddingRelative(dp(8 + indent), dp(7), dp(8), dp(7));
        row.setBackground(rippleBox(here ? soft : Color.TRANSPARENT, here ? accentStroke() : Color.TRANSPARENT, 10, ink));
        if (t.level == 1 && golden()) {
            View bd = new View(this);
            bd.setBackground(new Vec.DiamondBadge(arNum(num), goldColor(), luminance(goldColor()) > 0.55 ? c("#2B1E0A") : Color.WHITE));
            LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(dp(30), dp(30));
            bl.setMarginEnd(dp(10));
            row.addView(bd, bl);
            row.setPaddingRelative(dp(6), dp(10), dp(8), dp(10));
        } else if (t.level == 1) {
            TextView bd = goldBadge(String.valueOf(num));
            LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(dp(30), dp(30));
            bl.setMarginEnd(dp(10));
            row.addView(bd, bl);
        } else if (golden()) {
            View sp = new View(this);
            row.addView(sp, new LinearLayout.LayoutParams(dp(12), 1));
        } else {
            TextView dot = text("◆", 9, golden() ? goldColor() : accentStroke(), false);
            dot.setPadding(dp(4), 0, dp(10), 0);
            row.addView(dot);
        }
        TextView tv = new TextView(this);
        tv.setText(t.title);
        size(tv, t.level == 1 ? 16 : 14.5f);
        if (readingFace != null && (fontScope >= 1 || golden())) tv.setTypeface(readingFace, t.level == 1 ? Typeface.BOLD : Typeface.NORMAL);
        else tv.setTypeface(uiFace(), t.level == 1 ? Typeface.BOLD : Typeface.NORMAL);
        tv.setTextColor(here ? onSoft : t.level == 1 ? ink : text);
        row.addView(tv, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        if (golden() && t.level > 1) {
            tv.setTextColor(here ? onSoft : muted);
            row.addView(iconView("chevL", blend(muted, page, 0.2f), 26, 6, null, null));
        } else {
            TextView pg = text(golden() ? "ص " + arNum(t.page + 1) : String.valueOf(t.page + 1), 13, golden() ? ink : muted, golden());
            pg.setPadding(dp(8), 0, 0, 0);
            row.addView(pg);
        }
        final int pno = t.page;
        row.setOnClickListener(v -> openFromToc(book, pno));
        return row;
    }

    /** بطاقات: كل عنوان رئيسي في بطاقة مع عناوينه الفرعية */
    private View tocCards(LinearLayout box, Screen sc, List<Book.Toc> toc, List<Integer> idx, int cur, long book) {
        View focus = null;
        int top = 99;
        for (int i : idx) top = Math.min(top, toc.get(i).level);
        LinearLayout cb = null;
        int subs = 0, num = 0;
        for (int i : idx) {
            Book.Toc t = toc.get(i);
            boolean here = i == cur;
            if (t.level <= top || cb == null) {
                num++;
                cb = newLin();
                cb.setOrientation(LinearLayout.VERTICAL);
                cb.setBackground(surface(14, false));
                cb.setPadding(dp(12), dp(10), dp(12), dp(10));
                LinearLayout head = newLin();
                head.setOrientation(LinearLayout.HORIZONTAL); head.setBaselineAligned(false);
                head.setGravity(Gravity.CENTER_VERTICAL);
                LinearLayout tt = newLin();
                tt.setOrientation(LinearLayout.VERTICAL);
                if (golden()) {
                    // بطاقة: غلاف صغير، العنوان مرقَّمًا، حال القراءة والمدة التقريبية، وعلامة
                    LibraryDb.BookRow bk = lib.book(book);
                    int end = bk == null ? t.page + 1 : bk.pages;
                    for (int j = i + 1; j < toc.size(); j++) if (toc.get(j).level <= top) { end = toc.get(j).page; break; }
                    int mins = Math.max(1, Math.round((end - t.page) * 1.6f));
                    if (bk != null) {
                        CoverView cv = new CoverView(bk);
                        LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(dp(46), ViewGroup.LayoutParams.WRAP_CONTENT);
                        cl.setMarginEnd(dp(12));
                        head.addView(cv, cl);
                    }
                    TextView title = titleText(arNum(num) + " - " + t.title, 16);
                    if (readingFace != null) title.setTypeface(readingFace, Typeface.BOLD);
                    if (here) title.setTextColor(accentStroke());
                    title.setMaxLines(2);
                    tt.addView(title);
                    String status = sc.pno >= end ? "مقروء" : sc.pno >= t.page ? "جاري القراءة" : "الصفحة " + arNum(t.page + 1);
                    TextView st2 = text(status, 12.5f, sc.pno >= t.page && sc.pno < end ? thAccent() : muted, false);
                    tt.addView(st2);
                    TextView tm = text(arNum(mins) + " دقيقة تقريبًا", 12, muted, false);
                    iconStart(tm, "clock", muted, 14);
                    tt.addView(tm);
                    head.addView(tt, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                    head.addView(iconView(here ? "bookmarkF" : "bookmark", goldColor(), 34, 7, null, null));
                } else {
                    TextView bd = goldBadge(String.valueOf(num));
                    LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(dp(34), dp(34));
                    bl.setMarginEnd(dp(10));
                    head.addView(bd, bl);
                    TextView title = titleText(t.title, 16);
                    if (here) title.setTextColor(accentStroke());
                    tt.addView(title);
                    tt.addView(text("الصفحة " + (t.page + 1), 12, muted, false));
                    head.addView(tt, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                }
                final int pno = t.page;
                head.setOnClickListener(v -> openFromToc(book, pno));
                head.setBackground(rippleBox(Color.TRANSPARENT, Color.TRANSPARENT, 10, ink));
                cb.addView(head);
                box.addView(cb, withBottom(matchWrap(), 8));
                subs = 0;
                if (here) focus = cb;
                continue;
            }
            subs++;
            TextView s = text("◆  " + t.title, 14, here ? accentStroke() : text, here);
            s.setPaddingRelative(dp(10 + Math.min(3, t.level - top - 1) * 14), dp(7), dp(6), dp(7));
            final int pno = t.page;
            s.setOnClickListener(v -> openFromToc(book, pno));
            s.setBackground(rippleBox(here ? soft : Color.TRANSPARENT, Color.TRANSPARENT, 8, ink));
            if (subs == 1) {
                View dv = divider();
                cb.addView(dv, withTop(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, dp(1))), 8));
            }
            cb.addView(s, matchWrap());
            if (here) focus = s;
        }
        return focus;
    }

    /** في التابلت: فهرس جانبي بجوار الصفحة */
    private void fillSideToc(Screen sc, LibraryDb.BookRow b, List<Book.Toc> toc) {
        if (sidePanel == null) return;
        sidePanel.removeAllViews();
        sidePanel.setBackgroundColor(card);
        TextView h = text("☰ الفهرس", 15, ink, true);
        h.setPadding(dp(12), dp(10), dp(12), dp(8));
        sidePanel.addView(h);
        if (toc.isEmpty()) { sidePanel.addView(text("لا فهرس لهذا الكتاب.", 14, muted, false)); return; }
        int cur = tocIndexAt(toc, sc.pno);
        int start = Math.max(0, cur - 60), end = Math.min(toc.size(), start + TOC_WINDOW);
        int num = 0;
        for (int i = 0; i < start; i++) if (toc.get(i).level == 1) num++;
        View focus = null;
        for (int i = start; i < end; i++) {
            Book.Toc t = toc.get(i);
            if (t.level == 1) num++;
            View r = tocRowClassic(t, num, i == cur, b.id);
            r.setOnClickListener(v -> goPage(sc, t.page));
            sidePanel.addView(r, matchWrap());
            if (i == cur) focus = r;
        }
        final View fv = focus;
        if (fv != null) sideScroll.post(() -> sideScroll.scrollTo(0, Math.max(0, fv.getTop() - dp(120))));
    }

    private boolean sideTocOn() {
        return current.type == READ && !focusMode && prefs.getBoolean("toc_side", true)
                && getResources().getConfiguration().screenWidthDp >= 900;
    }

    // ------------------------------------------------------------------ صفحة الاستيراد: بطاقات الملفات ثم «استيراد المحدد»
    private static class Pick { Uri uri; String name; long size; boolean on = true, done; String fmt = ""; }
    private final List<Pick> picks = new ArrayList<>();
    private int pickTab;
    private long pickCat = -1;
    private final ActivityResultLauncher<String[]> pickLauncher = registerForActivityResult(
            new ActivityResultContracts.OpenMultipleDocuments(), uris -> {
                if (uris == null || uris.isEmpty()) return;
                for (Uri u : uris) addPick(u, null, -1);
                if (current.type == IMPORT) refreshKeepingScroll();
            });
    private final ActivityResultLauncher<Uri> folderLauncher = registerForActivityResult(
            new ActivityResultContracts.OpenDocumentTree(), tree -> { if (tree != null) scanFolder(tree); });

    private static String fmtOfName(String n) {
        String l = n.toLowerCase(Locale.ROOT);
        if (l.endsWith(".bok")) return "bok";
        if (l.endsWith(".epub")) return "epub";
        if (l.endsWith(".docx")) return "docx";
        if (l.endsWith(".html") || l.endsWith(".htm") || l.endsWith(".xhtml")) return "html";
        if (l.endsWith(".txt") || l.endsWith(".md")) return "txt";
        if (l.endsWith(".zip")) return "zip";
        return "";
    }

    private void addPick(Uri u, String name, long size) {
        for (Pick p : picks) if (p.uri.equals(u)) return;
        Pick p = new Pick();
        p.uri = u;
        p.name = name != null ? name : displayName(u);
        p.size = size;
        if (size < 0) {
            if ("file".equals(u.getScheme())) p.size = new File(u.getPath()).length();
            else try (android.database.Cursor c = getContentResolver().query(u, new String[]{OpenableColumns.SIZE}, null, null, null)) {
                if (c != null && c.moveToFirst() && !c.isNull(0)) p.size = c.getLong(0);
            } catch (Exception ignored) { }
        }
        p.fmt = fmtOfName(p.name);
        picks.add(p);
    }

    private void scanFolder(Uri tree) {
        setBusy("⏳ قراءة المجلد…");
        new Thread(() -> {
            List<Object[]> found = new ArrayList<>();
            try {
                String root = android.provider.DocumentsContract.getTreeDocumentId(tree);
                scanDir(tree, root, 0, found);
            } catch (Exception e) { runOnUiThread(() -> toast("تعذّرت قراءة المجلد")); }
            runOnUiThread(() -> {
                setBusy(null);
                for (Object[] f : found) addPick((Uri) f[0], (String) f[1], (Long) f[2]);
                toast("وُجد " + found.size() + " ملفًا صالحًا للاستيراد");
                if (current.type == IMPORT) refreshKeepingScroll();
            });
        }).start();
    }

    private void scanDir(Uri tree, String docId, int depth, List<Object[]> out) {
        if (depth > 3 || out.size() > 600) return;
        Uri children = android.provider.DocumentsContract.buildChildDocumentsUriUsingTree(tree, docId);
        String[] cols = {android.provider.DocumentsContract.Document.COLUMN_DOCUMENT_ID, android.provider.DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                android.provider.DocumentsContract.Document.COLUMN_MIME_TYPE, android.provider.DocumentsContract.Document.COLUMN_SIZE};
        List<String> dirs = new ArrayList<>();
        try (android.database.Cursor c = getContentResolver().query(children, cols, null, null, null)) {
            while (c != null && c.moveToNext()) {
                String id = c.getString(0), name = c.getString(1), mime = c.getString(2);
                if (android.provider.DocumentsContract.Document.MIME_TYPE_DIR.equals(mime)) { dirs.add(id); continue; }
                if (name == null || fmtOfName(name).isEmpty()) continue;
                out.add(new Object[]{android.provider.DocumentsContract.buildDocumentUriUsingTree(tree, id), name, c.isNull(3) ? -1L : c.getLong(3)});
            }
        } catch (Exception ignored) { }
        for (String d : dirs) scanDir(tree, d, depth + 1, out);
    }

    private void openImportPage() {
        if (golden()) { if (current.type != IMPORT) navigate(new Screen(IMPORT)); }
        else askImport();
    }

    private int importTab;                        // 0 الذاكرة الداخلية، 1 حسب النوع، 2 بحث تلقائي
    private final List<Pick> autoFound = new ArrayList<>();
    private boolean autoScanning, autoScanned;
    private final ActivityResultLauncher<Uri> autoFolderLauncher = registerForActivityResult(
            new ActivityResultContracts.OpenDocumentTree(), tree -> {
                if (tree == null) return;
                try { getContentResolver().takePersistableUriPermission(tree, Intent.FLAG_GRANT_READ_URI_PERMISSION); } catch (Exception ignored) { }
                prefs.edit().putString("auto_tree", tree.toString()).apply();
                autoScanned = false;
                refreshKeepingScroll();
            });

    private void scanAuto() {
        String t = prefs.getString("auto_tree", null);
        if (t == null || autoScanning) return;
        autoScanning = true;
        Uri tree = Uri.parse(t);
        new Thread(() -> {
            List<Object[]> found = new ArrayList<>();
            try { scanDir(tree, android.provider.DocumentsContract.getTreeDocumentId(tree), 0, found); } catch (Exception ignored) { }
            Set<String> have = new HashSet<>();
            try { for (LibraryDb.BookRow b : lib.books(-1, 0)) if (b.src != null) have.add(b.src.toLowerCase(Locale.ROOT)); } catch (Exception ignored) { }
            runOnUiThread(() -> {
                autoFound.clear();
                for (Object[] f : found) {
                    Pick p = new Pick();
                    p.uri = (Uri) f[0]; p.name = (String) f[1]; p.size = (Long) f[2]; p.fmt = fmtOfName(p.name);
                    p.done = have.contains(p.name.toLowerCase(Locale.ROOT));
                    p.on = !p.done;
                    autoFound.add(p);
                }
                autoScanning = false;
                autoScanned = true;
                if (current.type == IMPORT && importTab == 2) refreshKeepingScroll();
            });
        }).start();
    }

    private static final String[][] PICK_TABS = {{"", "الكل"}, {"bok", "الشاملة"}, {"epub", "EPUB"}, {"docx", "Word"}, {"html|txt", "HTML ونص"}, {"zip", "ZIP"}};

    private void renderImport() {
        headerTitle.setText("استيراد الكتب");
        int acc = thAccent();
        // التبويبات بخط سفلي
        String[] tabs = {"الذاكرة الداخلية", "حسب النوع", "بحث تلقائي"};
        LinearLayout tr = newLin();
        tr.setOrientation(LinearLayout.HORIZONTAL); tr.setBaselineAligned(false);
        for (int i = 0; i < tabs.length; i++) {
            final int k = i;
            boolean on = i == importTab;
            TextView t = text(tabs[i], 14, on ? acc : muted, on);
            t.setGravity(Gravity.CENTER);
            t.setPadding(dp(4), dp(10), dp(4), dp(10));
            t.setBackground(barBg(Color.TRANSPARENT, on ? acc : blend(muted, page, 0.7f), true));
            t.setOnClickListener(v -> { importTab = k; if (k == 2 && !autoScanned) scanAuto(); refreshKeepingScroll(); });
            tr.addView(t, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        }
        contentContainer.addView(tr, withBottom(matchWrap(), 12));
        LinearLayout srcRow = newLin();
        srcRow.setOrientation(LinearLayout.HORIZONTAL); srcRow.setBaselineAligned(false);
        TextView srcB = text("مصادر الكتب", 14, ink, true);
        iconInline(srcB, "sources");
        srcB.setGravity(Gravity.CENTER);
        srcB.setBackground(rippleBox(card, neutralBorder, 12, ink));
        srcB.setOnClickListener(v -> navigate(new Screen(SOURCES)));
        TextView toolB = text("الأدوات العربية", 14, ink, true);
        iconInline(toolB, "quill");
        toolB.setGravity(Gravity.CENTER);
        toolB.setBackground(rippleBox(card, neutralBorder, 12, ink));
        toolB.setOnClickListener(v -> openTools(null));
        srcRow.addView(srcB, weighted(46, 0, 4));
        srcRow.addView(toolB, weighted(46, 4, 0));
        contentContainer.addView(srcRow, withBottom(matchWrap(), 10));
        LinearLayout extRow = newLin();
        extRow.setOrientation(LinearLayout.HORIZONTAL); extRow.setBaselineAligned(false);
        TextView shB = button("📚 الشاملة الرسمية وتراث", card, neutralBorder, text, 12, 13.5f);
        shB.setOnClickListener(v -> openTrd("", -1));
        TextView exB = button("🔎 البحث الخارجي", card, neutralBorder, text, 12, 13.5f);
        exB.setOnClickListener(v -> navigate(new Screen(EXT)));
        extRow.addView(shB, weighted(46, 0, 4));
        extRow.addView(exB, weighted(46, 4, 0));
        contentContainer.addView(extRow, withBottom(matchWrap(), 10));
        LinearLayout ocrRow = newLin();
        ocrRow.setOrientation(LinearLayout.HORIZONTAL); ocrRow.setBaselineAligned(false);
        TextView gsB = button("📗 الشاملة الذهبية", card, neutralBorder, text, 12, 13.5f);
        gsB.setOnClickListener(v -> { navigate(new Screen(GS)); if (gsItems.isEmpty() && gsCat < 0 && gsQ.isEmpty()) gsPickCategory(); });
        TextView ocB = button("📷 من صورة إلى نص", card, neutralBorder, text, 12, 13.5f);
        ocB.setOnClickListener(v -> ocrMenu());
        ocrRow.addView(gsB, weighted(46, 0, 4));
        ocrRow.addView(ocB, weighted(46, 4, 0));
        contentContainer.addView(ocrRow, withBottom(matchWrap(), 10));
        if (importing || !importReport.isEmpty()) {
            TextView st = text(importing ? (progressMsg.isEmpty() ? "جارٍ الاستيراد…" : progressMsg) : "تقرير آخر استيراد (" + importReport.size() + ")", 13, onSoft, true);
            iconStart(st, importing ? "import" : "file", onSoft, 18);
            st.setMaxLines(3);
            st.setPadding(dp(12), dp(9), dp(12), dp(9));
            st.setBackground(rippleBox(soft, soft, 12, ink));
            st.setOnClickListener(v -> importBarClicked());
            contentContainer.addView(st, withBottom(matchWrap(), 10));
        }
        List<Pick> list = importTab == 2 ? autoFound : picks;
        if (importTab == 0 || importTab == 1) {
            LinearLayout row = newLin();
            row.setOrientation(LinearLayout.HORIZONTAL); row.setBaselineAligned(false);
            TextView files = text("اختيار ملفات", 14, ink, true);
            iconInline(files, "file");
            files.setGravity(Gravity.CENTER);
            files.setBackground(rippleBox(card, neutralBorder, 12, ink));
            files.setOnClickListener(v -> { try { pickLauncher.launch(new String[]{"*/*"}); } catch (ActivityNotFoundException e) { toast("لا يوجد مدير ملفات في الهاتف"); } });
            TextView folder = text("اختيار مجلد", 14, ink, true);
            iconInline(folder, "folder");
            folder.setGravity(Gravity.CENTER);
            folder.setBackground(rippleBox(card, neutralBorder, 12, ink));
            folder.setOnClickListener(v -> { try { folderLauncher.launch(null); } catch (ActivityNotFoundException e) { toast("لا يوجد مدير ملفات في الهاتف"); } });
            row.addView(files, weighted(46, 0, 4));
            row.addView(folder, weighted(46, 4, 0));
            contentContainer.addView(row, withBottom(matchWrap(), 10));
        }
        if (importTab == 1) {
            HorizontalScrollView hs = new HorizontalScrollView(this);
            hs.setPadding(0, dp(2), 0, dp(4));
            hs.setClipToPadding(false);
            hs.setHorizontalScrollBarEnabled(false);
            LinearLayout chips = newLin();
            chips.setOrientation(LinearLayout.HORIZONTAL); chips.setBaselineAligned(false);
            for (int i = 0; i < PICK_TABS.length; i++) {
                final int k = i;
                int n = 0;
                for (Pick p : picks) if (k == 0 || !p.fmt.isEmpty() && PICK_TABS[k][0].contains(p.fmt)) n++;
                boolean on = i == pickTab;
                TextView t = text(PICK_TABS[i][1] + " (" + arNum(n) + ")", 13, on ? onAccent : text, on);
                t.setGravity(Gravity.CENTER);
                t.setPadding(dp(14), 0, dp(14), 0);
                t.setBackground(rippleBox(on ? acc : card, on ? acc : neutralBorder, 18, ink));
                t.setOnClickListener(v -> { pickTab = k; refreshKeepingScroll(); });
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(36));
                lp.setMarginEnd(dp(6));
                chips.addView(t, lp);
            }
            hs.addView(chips);
            contentContainer.addView(hs, withBottom(matchWrap(), 10));
        }
        if (importTab == 2) {
            String t = prefs.getString("auto_tree", null);
            if (t == null) {
                TextView e = text("اختر مجلدًا تحفظ فيه كتبك (مثل «التنزيلات» أو مجلد الكتب)، فيبحث فيه البرنامج كلما فتحت هذه الصفحة، ويعرض لك الكتب الجديدة التي لم تُستورد بعد.", 14, muted, false);
                e.setLineSpacing(dp(4), 1f);
                e.setPadding(dp(6), dp(10), dp(6), dp(14));
                contentContainer.addView(e);
            } else {
                Uri tu = Uri.parse(t);
                String nm = tu.getLastPathSegment() == null ? "" : tu.getLastPathSegment();
                if (nm.contains(":")) nm = nm.substring(nm.lastIndexOf(':') + 1);
                TextView fl = text("المجلد: " + (nm.isEmpty() ? "الذاكرة الداخلية" : nm) + (autoScanning ? "  —  جارٍ البحث…" : "  —  " + arNum(autoFound.size()) + " ملفًا"), 13.5f, text, true);
                iconStart(fl, "folder", goldColor(), 18);
                fl.setPadding(dp(4), dp(2), dp(4), dp(8));
                contentContainer.addView(fl);
            }
            LinearLayout row = newLin();
            row.setOrientation(LinearLayout.HORIZONTAL); row.setBaselineAligned(false);
            TextView pick = text(t == null ? "اختيار مجلد البحث" : "تغيير المجلد", 14, ink, true);
            iconInline(pick, "folder");
            pick.setGravity(Gravity.CENTER);
            pick.setBackground(rippleBox(card, neutralBorder, 12, ink));
            pick.setOnClickListener(v -> { try { autoFolderLauncher.launch(null); } catch (ActivityNotFoundException e) { toast("لا يوجد مدير ملفات في الهاتف"); } });
            row.addView(pick, weighted(46, 0, t == null ? 0 : 4));
            if (t != null) {
                TextView again = text("بحث من جديد", 14, ink, true);
                iconInline(again, "scan");
                again.setGravity(Gravity.CENTER);
                again.setBackground(rippleBox(card, neutralBorder, 12, ink));
                again.setOnClickListener(v -> { autoScanned = false; scanAuto(); refreshKeepingScroll(); });
                row.addView(again, weighted(46, 4, 0));
                if (!autoScanned && !autoScanning) scanAuto();
            }
            contentContainer.addView(row, withBottom(matchWrap(), 10));
        }
        // القسم
        if (pickCat < 0 || lib.catName(pickCat).isEmpty()) pickCat = lib.pendingCat();
        TextView cat = text("القسم: " + lib.catName(pickCat) + "  ⌄", 14, text, false);
        iconStart(cat, "books", muted, 18);
        cat.setGravity(Gravity.CENTER_VERTICAL);
        cat.setPadding(dp(12), 0, dp(12), 0);
        cat.setBackground(rippleBox(card, neutralBorder, 12, ink));
        cat.setOnClickListener(v -> pickCategory("إلى أي قسم تُضاف الكتب؟", pickCat, true, c -> { pickCat = c; refreshKeepingScroll(); }));
        contentContainer.addView(cat, withBottom(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(44)), 10));
        // الملفات
        int shown = 0;
        for (Pick p : list) {
            if (importTab == 1 && pickTab != 0 && (p.fmt.isEmpty() || !PICK_TABS[pickTab][0].contains(p.fmt))) continue;
            shown++;
            contentContainer.addView(pickCard(p), withBottom(matchWrap(), 8));
        }
        if (list.isEmpty() && importTab != 2) {
            TextView e = text("اختر ملفات أو مجلدًا، فتظهر هنا لتحدد منها ما تريد ثم تضغط «استيراد الكتب المحددة».\n\n"
                    + "الصيغ: الشاملة ‎.bok • EPUB • Word ‎.docx • HTML • نص ‎.txt • ZIP يضمّها.\nويمكنك أيضًا مشاركة الكتب إلى «مكتبتي» من أي تطبيق.", 14, muted, false);
            e.setGravity(Gravity.CENTER);
            e.setLineSpacing(dp(4), 1f);
            e.setPadding(dp(10), dp(24), dp(10), dp(10));
            contentContainer.addView(e);
        } else if (shown == 0 && !list.isEmpty()) contentContainer.addView(text("لا ملفات من هذا النوع.", 14, muted, false));
        // زر الاستيراد السفلي
        int sel = 0;
        for (Pick p : list) if (p.on && !p.fmt.isEmpty()) sel++;
        if (!list.isEmpty()) {
            actionBar.setVisibility(View.VISIBLE);
            actionBar.setPadding(dp(12), dp(8), dp(12), dp(10));
            boolean all = sel == list.size();
            android.widget.ImageView tog = iconView(all ? "close" : "check", ink, 46, 11, all ? "إلغاء التحديد" : "تحديد الكل",
                    v -> { for (Pick p : list) p.on = !all && !p.fmt.isEmpty(); refreshKeepingScroll(); });
            TextView go = text("استيراد الكتب المحددة (" + arNum(sel) + ")", 15, sel > 0 ? onAccent : muted, true);
            go.setGravity(Gravity.CENTER);
            go.setBackground(rippleBox(sel > 0 ? acc : card, sel > 0 ? blend(acc, Color.BLACK, 0.15f) : neutralBorder, 14, onAccent));
            final int selF = sel;
            go.setOnClickListener(v -> {
                if (selF == 0) { toast("حدّد ملفًا واحدًا على الأقل"); return; }
                List<Uri> uris = new ArrayList<>();
                List<Pick> rest = new ArrayList<>();
                for (Pick p : list) { if (p.on && !p.fmt.isEmpty()) { uris.add(p.uri); p.done = true; p.on = false; } else rest.add(p); }
                if (list == picks) { picks.clear(); picks.addAll(rest); }
                startImport(uris, pickCat);
                refreshKeepingScroll();
            });
            actionBar.addView(go, weighted(48, 0, 6));
            actionBar.addView(tog);
        }
    }

    /** بطاقة ملف: أيقونة الصيغة، الاسم والحجم، ومربع التحديد */
    private View pickCard(Pick p) {
        LinearLayout row = newLin();
        row.setOrientation(LinearLayout.HORIZONTAL); row.setBaselineAligned(false);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setBackground(rippleBox(card, border, 12, ink));
        row.setPadding(dp(12), dp(10), dp(12), dp(10));
        boolean ok = !p.fmt.isEmpty();
        String lbl = "bok".equals(p.fmt) ? "BOK" : "epub".equals(p.fmt) ? "EPUB" : "docx".equals(p.fmt) ? "DOCX" : "html".equals(p.fmt) ? "HTML"
                : "txt".equals(p.fmt) ? "TXT" : "zip".equals(p.fmt) ? "ZIP" : p.name.toLowerCase(Locale.ROOT).endsWith(".pdf") ? "PDF" : "؟";
        int col = "bok".equals(p.fmt) ? c("#8C6A2E") : "epub".equals(p.fmt) ? c("#3D9A4A") : "docx".equals(p.fmt) ? c("#2B5FB8") : "html".equals(p.fmt) ? c("#D2691E")
                : "txt".equals(p.fmt) ? c("#6B7280") : "zip".equals(p.fmt) ? c("#7C4DBA") : c("#C0392B");
        View badge = new View(this);
        badge.setBackground(new Vec.FileBadge(lbl, col));
        LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(dp(34), dp(42));
        bl.setMarginEnd(dp(12));
        row.addView(badge, bl);
        LinearLayout tx = newLin();
        tx.setOrientation(LinearLayout.VERTICAL);
        String nm = p.name.replaceAll("\\.[A-Za-z0-9]{2,5}$", "");
        TextView n = text(nm, 15, text, true);
        n.setMaxLines(2);
        n.setEllipsize(TextUtils.TruncateAt.MIDDLE);
        tx.addView(n);
        String sz = p.size < 0 ? "" : "\u2066" + (p.size >= 1024 * 1024 ? String.format(Locale.ROOT, "%.1f MB", p.size / 1048576f) : Math.max(1, p.size / 1024) + " KB") + "\u2069";
        tx.addView(text((ok ? fmtLabel(p.fmt) : "صيغة غير مدعومة الآن") + (sz.isEmpty() ? "" : "  •  " + sz) + (p.done ? "  •  مستورد" : ""), 12.5f, muted, false));
        row.addView(tx, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        // مربع التحديد
        View box = new View(this);
        int acc = thAccent();
        GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(dp(5));
        g.setColor(p.on && ok ? acc : Color.TRANSPARENT);
        g.setStroke(dp(1.6f), p.on && ok ? acc : blend(muted, card, 0.3f));
        if (p.on && ok) {
            Vec.Icon ck = new Vec.Icon("check", onAccent, 2.4f);
            LayerDrawable ld = new LayerDrawable(new Drawable[]{g, ck});
            ld.setLayerInset(1, dp(2), dp(2), dp(2), dp(2));
            box.setBackground(ld);
        } else box.setBackground(g);
        LinearLayout.LayoutParams xl = new LinearLayout.LayoutParams(dp(24), dp(24));
        xl.setMarginStart(dp(10));
        row.addView(box, xl);
        if (ok) row.setOnClickListener(v -> { p.on = !p.on; refreshKeepingScroll(); });
        else row.setAlpha(0.6f);
        return row;
    }

    // ------------------------------------------------------------------ صفحة الإعدادات في السمات
    /** صورة مصغّرة للسمة: شريط علوي، ورق، أسطر، زخرفة العنوان والأركان */
    private class ThemeThumb extends View {
        final int idx;
        ThemeThumb(int idx) { super(MainActivity.this); this.idx = idx; }
        @Override protected void onMeasure(int w, int h) {
            int width = MeasureSpec.getSize(w);
            setMeasuredDimension(width, Math.round(width * 1.25f));
        }
        @Override protected void onDraw(Canvas c) {
            float w = getWidth(), h = getHeight(), d = getResources().getDisplayMetrics().density;
            boolean old = idx >= TH.length;
            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            RectF r = new RectF(0, 0, w, h);
            android.graphics.Path clip = new android.graphics.Path();
            clip.addRoundRect(r, 10 * d, 10 * d, android.graphics.Path.Direction.CW);
            c.save();
            c.clipPath(clip);
            int bar, paper, ink2, gold, bottom, corner;
            int corners = 0, frame = 0, cst = 0;
            if (old) {
                int t = Math.max(0, Math.min(THEMES.length - 1, prefs.getInt("theme2", 0)));
                bar = c(THEMES[t][1]); gold = c(THEMES[t][2]); paper = c(THEMES[t][3]); ink2 = c("#1B2A26"); bottom = Color.WHITE; corner = gold;
            } else {
                String[] t = TH[idx];
                bar = c(t[1]); gold = c(t[4]); bottom = c(t[6]); corner = c(t[14]);
                String[] pp = RTHEMES[Integer.parseInt(t[3])];
                paper = c(pp[1]); ink2 = c(pp[2]);
                corners = Integer.parseInt(t[9]); frame = Integer.parseInt(t[16]);
                cst = Integer.parseInt(t[15]);
            }
            p.setColor(paper);
            c.drawRect(r, p);
            float bh = h * 0.12f;
            p.setColor(bar);
            c.drawRect(0, 0, w, bh, p);
            p.setColor(bottom);
            c.drawRect(0, h - bh, w, h, p);
            if (frame > 0) {
                RectF fr = new RectF(-3 * d, bh - 3 * d, w + 3 * d, h - bh + 3 * d);
                drawThemeFrame(c, fr, d * 0.55f, frame, gold);
            }
            if (corners > 0) {
                float cs = w * (corners == 2 ? 0.36f : 0.28f) * (cst == 1 ? 0.8f : 1f);
                drawCorner(c, 6 * d, bh + 6 * d, 1, 1, cs, corner, 0.9f * d, cst);
                drawCorner(c, w - 6 * d, bh + 6 * d, -1, 1, cs, corner, 0.9f * d, cst);
            }
            // العنوان وزخرفته
            float ty = bh + h * 0.2f;
            if (!old) {
                if (TH[idx][10].equals("1")) {
                    RectF cr = new RectF(w * 0.27f, ty - h * 0.045f, w * 0.73f, ty + h * 0.045f);
                    Vec.cartouche(c, cr, gold, d * 0.45f, Color.argb(30, Color.red(gold), Color.green(gold), Color.blue(gold)));
                } else {
                    Vec.flourish(c, w / 2, ty - h * 0.05f, w * 0.5f, h * 0.07f, gold, false, 0.8f * d);
                    Vec.flourish(c, w / 2, ty + h * 0.05f, w * 0.5f, h * 0.07f, gold, true, 0.8f * d);
                }
            }
            p.setColor(old ? bar : c(RTHEMES[Integer.parseInt(TH[idx][3])][3]));
            c.drawRoundRect(new RectF(w * 0.36f, ty - 1.6f * d, w * 0.64f, ty + 1.6f * d), 2 * d, 2 * d, p);
            // أسطر النص
            p.setColor(blend(ink2, paper, 0.45f));
            float y = ty + h * 0.12f;
            for (int i = 0; i < 6 && y < h - bh - 8 * d; i++) {
                float l = i == 5 ? w * 0.45f : w * 0.16f;
                c.drawRoundRect(new RectF(l, y, w * 0.84f, y + 2.2f * d), 1.1f * d, 1.1f * d, p);
                y += h * 0.075f;
            }
            c.restore();
        }
    }

    private final Set<String> thOpen = new HashSet<>();
    private boolean thOpenInit;

    /** فرع قابل للطيّ: عنوانه يفتحه ويغلقه، وتظهر السمات تحته عند فتحه. */
    private void themeBranch(String key, String title, String sub, List<Integer> idx) {
        if (!thOpenInit) {
            thOpenInit = true;
            int cur = golden() ? gstyle() : TH.length;
            if (idx.contains(cur)) thOpen.add(key);
        }
        boolean open = thOpen.contains(key);
        LinearLayout h = cardBox();
        LinearLayout hr = newLin();
        hr.setOrientation(LinearLayout.HORIZONTAL); hr.setBaselineAligned(false);
        hr.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout tx = newLin();
        tx.setOrientation(LinearLayout.VERTICAL);
        TextView t = titleText(title + "  (" + arNum(idx.size()) + ")", 16);
        t.setText(withIcon("palette", t.getText().toString()));
        tx.addView(t);
        tx.addView(text(sub, 12.5f, muted, false), withTop(matchWrap(), 2));
        hr.addView(tx, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        // معاينة صغيرة لألوان أول السمات
        LinearLayout dots = newLin();
        dots.setOrientation(LinearLayout.HORIZONTAL); dots.setBaselineAligned(false);
        for (int n = 0; n < Math.min(4, idx.size()); n++) {
            int i = idx.get(n);
            View d = new View(this);
            int col;
            try { col = i < TH.length ? Color.parseColor(TH[i][13]) : card; } catch (Exception e) { col = card; }
            d.setBackground(roundBoxW(col, neutralBorder, 10, 1));
            LinearLayout.LayoutParams dl = new LinearLayout.LayoutParams(dp(16), dp(16));
            dl.setMarginStart(dp(3));
            dots.addView(d, dl);
        }
        hr.addView(dots);
        TextView arr = text(open ? "▾" : "◂", 20, accent, true);
        arr.setPadding(dp(10), 0, dp(2), 0);
        hr.addView(arr);
        h.addView(hr);
        h.setOnClickListener(v -> { if (!thOpen.remove(key)) thOpen.add(key); refreshKeepingScroll(); });
        contentContainer.addView(h, withBottom(matchWrap(), 8));
        if (open) themeTiles(null, idx);
    }

    private void themeTiles(String title, List<Integer> idx) {
        if (title != null) contentContainer.addView(sectionLabel(title));
        int cols = getResources().getConfiguration().screenWidthDp >= 600 ? 6 : 3;
        LinearLayout row = null;
        for (int n = 0; n < idx.size(); n++) {
            int i = idx.get(n);
            if (n % cols == 0) {
                row = newLin();
                row.setOrientation(LinearLayout.HORIZONTAL); row.setBaselineAligned(false);
                contentContainer.addView(row, withBottom(matchWrap(), 10));
            }
            final int k = i;
            boolean old = i == TH.length;
            boolean sel = old ? !golden() : golden() && gstyle() == i;
            LinearLayout cell = newLin();
            cell.setOrientation(LinearLayout.VERTICAL);
            ThemeThumb th = new ThemeThumb(i);
            th.setElevation(dp(2));
            FrameLayout fr = new FrameLayout(this);
            fr.setPadding(dp(3), dp(3), dp(3), dp(3));
            fr.setBackground(roundBoxW(Color.TRANSPARENT, sel ? thAccent() : Color.TRANSPARENT, 13, 2.5f));
            fr.addView(th, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            cell.addView(fr, matchWrap());
            TextView nm = text((sel ? "✓ " : "") + (old ? "النمط القديم" : TH[i][0]), 12, sel ? ink : muted, sel);
            nm.setGravity(Gravity.CENTER);
            nm.setMaxLines(2);
            nm.setPadding(0, dp(4), 0, 0);
            cell.addView(nm);
            cell.setOnClickListener(v -> { if (old) { switchToOldStyle(); rebuildAll(); } else applyGoldenStyle(k); });
            row.addView(cell, weighted(-1, n % cols == 0 ? 0 : 5, n % cols == cols - 1 ? 0 : 5));
        }
        int rest = idx.size() % cols;
        if (rest != 0) for (int i = rest; i < cols; i++) row.addView(new View(this), new LinearLayout.LayoutParams(0, 0, 1f));
    }

    private static final int SETSUB = 28;
    private static final String[][] SET_FOLDERS = {
            {"palette", "المظاهر الجاهزة", "سمات كاملة بخلفياتها وأزرارها: بلا إطار، وبإطار، وعصرية"},
            {"margins", "المظهر والإعدادات الأخرى", "الإطار، والورق، والألوان، والزخرفة، والنمط القديم"},
            {"Aa", "الخطوط والكتابة", "نوع الخط، وحجمه، وتباعد الأسطر، والهوامش، وإضافة خطوطك"},
            {"lines", "النص والتنسيق", "المحاذاة، والاتجاه، والحواشي، والتنسيق الآلي، والتشكيل"},
            {"bookmark", "القراءة والتقليب", "طريقة التقليب، والأزرار، والرسائل، وإبقاء الشاشة مضاءة"},
            {"list", "المكتبة والفهرس", "عرض المكتبة، وعرض الفهرس"},
            {"gear", "الفهرسة والتحرير", "الفهرسة الآلية عند الاستيراد، والتدقيق الإملائي"}};

    private void renderGoldenSettings() {
        headerTitle.setText("الإعدادات");
        TextView cur = text("السمة الحالية: " + (golden() ? TH[gstyle()][0] : "النمط القديم"), 13, muted, false);
        cur.setPadding(dp(4), 0, dp(4), dp(8));
        contentContainer.addView(cur);
        for (int k = 0; k < SET_FOLDERS.length; k++) {
            final int fk = k;
            LinearLayout c = newLin();
            c.setOrientation(LinearLayout.VERTICAL);
            c.setPadding(dp(14), dp(12), dp(14), dp(12));
            c.setBackground(rippleBox(card, border, 14, ink));
            TextView t = titleText(SET_FOLDERS[k][1], 16);
            t.setText(withIcon(SET_FOLDERS[k][0], SET_FOLDERS[k][1]));
            c.addView(t);
            TextView d = text(SET_FOLDERS[k][2], 12.5f, muted, false);
            c.addView(d, withTop(matchWrap(), 2));
            c.setOnClickListener(v -> { Screen s = new Screen(SETSUB); s.cat = fk; navigate(s); });
            contentContainer.addView(c, withBottom(matchWrap(), 7));
        }
        renderSettingsMore();
    }

    private void renderSetSub(int k) {
        headerTitle.setText(SET_FOLDERS[Math.max(0, Math.min(SET_FOLDERS.length - 1, k))][1]);
        switch (k) {
            case 0: {
        List<Integer> plain = new ArrayList<>(), framed = new ArrayList<>(), modern = new ArrayList<>();
            for (int i = 0; i < TH.length; i++) (i >= MODERN_START ? modern : TH[i][16].equals("0") ? plain : framed).add(i);
            plain.add(TH.length); // النمط القديم
            contentContainer.addView(text("اضغط على أي فرع ليتفتّح وتظهر سماته.", 13, muted, false), withBottom(matchWrap(), 8));
            themeBranch("modern", "السمات العصرية", "على طراز أشهر تطبيقات القراءة الحديثة", modern);
            themeBranch("plain", "سمات بلا إطار", "الصفحة كاملة بلا إطار حول النص، ومعها النمط القديم", plain);
            themeBranch("framed", "سمات بإطار حول النص", "إطار مزخرف أو بسيط يحيط بالنص", framed);
                    break;
            }
            case 1: {
        contentContainer.addView(labelSmall("الإطار حول النص (يطبَّق على أي سمة)"));
            contentContainer.addView(segmented(new String[]{"كما في السمة", "بإطار", "بلا إطار"}, prefs.getInt("th_frame", -1) == 1 ? 1 : prefs.getInt("th_frame", -1) == 0 ? 2 : 0,
                    i -> { prefs.edit().putInt("th_frame", i == 0 ? -1 : i == 1 ? 1 : 0).apply(); refreshKeepingScroll(); }), withBottom(matchWrap(), 8));
    
                    TextView adv = button("الورق والإطار والألوان والزخرفة والنمط القديم ←", card, neutralBorder, text, 12, 14);
                adv.setOnClickListener(v -> navigate(new Screen(ADVANCED)));
                contentContainer.addView(adv, withBottom(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(48)), 8));
                break;
            }
            case 2: {
        contentContainer.addView(sectionLabel("نوع الخط"));
            int fcols = getResources().getConfiguration().screenWidthDp >= 600 ? 7 : 4;
            int rf = prefs.getInt("readfont", 2);
            LinearLayout fr2 = null;
            for (int f = 0; f < FONT_NAMES.length; f++) {
                if (f % fcols == 0) {
                    fr2 = newLin();
                    fr2.setOrientation(LinearLayout.HORIZONTAL); fr2.setBaselineAligned(false);
                    contentContainer.addView(fr2, withBottom(matchWrap(), 6));
                }
                final int ff = f;
                boolean on = f == rf;
                LinearLayout cardF = newLin();
                cardF.setOrientation(LinearLayout.VERTICAL);
                cardF.setGravity(Gravity.CENTER);
                cardF.setPadding(dp(2), dp(6), dp(2), dp(6));
                cardF.setBackground(rippleBox(on ? soft : card, on ? thAccent() : neutralBorder, 12, ink));
                TextView sample = new TextView(this);
                sample.setText("أبجد");
                sample.setTextColor(text);
                sample.setGravity(Gravity.CENTER);
                sample.setIncludeFontPadding(false);
                sample.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 19 * ui);
                Typeface tf = fontAt(f);
                if (tf != null) sample.setTypeface(tf);
                cardF.addView(sample);
                TextView nm = text(FONT_NAMES[f].split(" — ")[0].replace(" (Noto Naskh)", ""), 11, on ? ink : muted, on);
                nm.setGravity(Gravity.CENTER);
                nm.setSingleLine(true);
                nm.setEllipsize(TextUtils.TruncateAt.END);
                cardF.addView(nm);
                cardF.setOnClickListener(v -> { prefs.edit().putInt("readfont", ff).apply(); loadReadingFace(); rebuildAll(); });
                fr2.addView(cardF, weighted(66, f % fcols == 0 ? 0 : 3, f % fcols == fcols - 1 ? 0 : 3));
            }
            int frest = FONT_NAMES.length % fcols;
            if (frest != 0) for (int i = frest; i < fcols; i++) fr2.addView(new View(this), new LinearLayout.LayoutParams(0, 0, 1f));
    
            contentContainer.addView(labelSmall("حجم الكتابة"));
            sliderIcons(contentContainer, "Aa", "حجم الكتابة", Math.round(fontSp), (int) FONT_MIN, (int) FONT_MAX, null,
                    v -> { fontSp = v; prefs.edit().putFloat("font", fontSp).apply(); });
            contentContainer.addView(labelSmall("تباعد الأسطر"));
            sliderIcons(contentContainer, "lines", "تباعد الأسطر", Math.round(lineExtra()), 0, 28, null,
                    v -> prefs.edit().putFloat("line_dp", v).apply());
            contentContainer.addView(labelSmall("الهوامش"));
            sliderIcons(contentContainer, "margins", "الهوامش", baseMargin(), 0, 60, null,
                    v -> prefs.edit().putInt("margin_dp", v).remove("margin_r").remove("margin_l").apply());
    
                    TextView more = button("المزيد من الخطوط، وإضافة خط من هاتفك ←", card, neutralBorder, text, 12, 14);
                more.setOnClickListener(v -> navigate(new Screen(MORE_FONTS)));
                contentContainer.addView(more, withTop(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(48)), 8));
                break;
            }
            case 3: {
        contentContainer.addView(sectionLabel("النص والتنسيق"));
            contentContainer.addView(labelSmall("محاذاة المتن"));
            contentContainer.addView(alignRow(alignBody(), i -> { prefs.edit().putInt("align", i).putBoolean("justify", i == 1).apply(); refreshKeepingScroll(); }, false), withBottom(matchWrap(), 8));
            contentContainer.addView(labelSmall("اتجاه النص"));
            contentContainer.addView(segmented(new String[]{"من اليمين", "من اليسار", "تلقائي"}, prefs.getInt("tdir", 0),
                    i -> { prefs.edit().putInt("tdir", i).apply(); refreshKeepingScroll(); }), withBottom(matchWrap(), 8));
            contentContainer.addView(labelSmall("موضع الحواشي"));
            contentContainer.addView(segmented(new String[]{"أسفل الصفحة", "مطوية", "مخفية"}, footPos(),
                    i -> { setFootPos(i); refreshKeepingScroll(); }), withBottom(matchWrap(), 8));
            addSwitchRow(contentContainer, "التنسيق الآلي لكل الكتب (للعرض فقط)", prefs.getBoolean("af_all", false),
                    b -> prefs.edit().putBoolean("af_all", b).putStringSet("af_off", new HashSet<>()).apply());
            addSwitchRow(contentContainer, "تجاهل تنسيق الكتاب الأصلي", ignoreStyle(), b -> prefs.edit().putBoolean("ignore_style", b).apply());
            addSwitchRow(contentContainer, "إظهار التشكيل", prefs.getBoolean("diac", true), b -> prefs.edit().putBoolean("diac", b).apply());
            addSwitchRow(contentContainer, "تلوين الآيات ﴿ ﴾ والأحاديث « »", prefs.getBoolean("colorize", true), b -> prefs.edit().putBoolean("colorize", b).apply());
    
                    break;
            }
            case 4: {
        turnSettings();
            addSwitchRow(contentContainer, "تقليب الصفحات بزرّي الصوت", prefs.getBoolean("volkeys", false), b -> prefs.edit().putBoolean("volkeys", b).apply());
            addSwitchRow(contentContainer, "إبقاء الشاشة مضاءة أثناء القراءة", prefs.getBoolean("keep_on", true), b -> prefs.edit().putBoolean("keep_on", b).apply());
    
                    break;
            }
            case 5: {
        contentContainer.addView(sectionLabel("المكتبة والفهرس"));
            contentContainer.addView(labelSmall("عرض المكتبة"));
            contentContainer.addView(segmented(new String[]{"أغلفة", "رفوف", "قائمة"}, libView(),
                    i -> { prefs.edit().putInt("lib_view", i).apply(); refreshKeepingScroll(); }), withBottom(matchWrap(), 8));
            contentContainer.addView(labelSmall("عرض الفهرس"));
            contentContainer.addView(segmented(new String[]{"كلاسيكي", "بطاقات", "قائمة"}, tocView(),
                    i -> { prefs.edit().putInt("toc_view", i).apply(); refreshKeepingScroll(); }), withBottom(matchWrap(), 8));
            addSwitchRow(contentContainer, "فهرس جانبي بجوار الصفحة في التابلت", prefs.getBoolean("toc_side", true), b -> prefs.edit().putBoolean("toc_side", b).apply());
    
                    break;
            }
            default: {
        contentContainer.addView(sectionLabel("الفهرسة والتحرير"));
            contentContainer.addView(labelSmall("فهرسة الكتب التي بلا فهرس عند الاستيراد"));
            contentContainer.addView(segmented(new String[]{"آلي بالكامل", "اسألني", "بلا فهرسة آلية"}, prefs.getInt("index_mode", 0),
                    i -> { prefs.edit().putInt("index_mode", i).apply(); refreshKeepingScroll(); }), withBottom(matchWrap(), 8));
            addSwitchRow(contentContainer, "التدقيق الإملائي في محرر الكتب", prefs.getBoolean("spell", true), b -> prefs.edit().putBoolean("spell", b).apply());
            TextView tl = text("أدوات كل كتاب (التحرير، إعادة الفهرسة، التنظيف، فرز الآيات والاقتباسات، التراجع): من قائمة الكتاب ⋮ أو بالضغط على عنوانه في صفحة القراءة ثم «أدوات الكتاب».", 12, muted, false);
            tl.setLineSpacing(dp(3), 1f);
            tl.setPadding(dp(4), dp(2), dp(4), dp(6));
            contentContainer.addView(tl);
    
                    break;
            }
        }
    }

    private void renderSettingsMore() {
        contentContainer.addView(sectionLabel("المزيد"));
        addSwitchRow(contentContainer, "نتائج «الأدوات العربية» تُستورد إلى المكتبة تلقائيًا", prefs.getBoolean("tools_auto", true), b -> prefs.edit().putBoolean("tools_auto", b).apply());
        String[][] rows = {{"file", "مقالاتي (لصق مقال أو رابط)"}, {"play", "تفريغات يوتيوب"}, {"sources", "مصادر الكتب: الشاملة الذهبية، والشاملة، وتراث، والجامع…"}, {"quill", "الأدوات العربية: PDF وصور إلى نص، تفريغ الصوت، التشكيل"},
                {"speaker", "القراءة الصوتية والأصوات"}, {"books", "إدارة الأقسام"}, {"import", "استيراد كتب"},
                {"palette", "خيارات متقدمة: الورق والإطار والألوان والنمط القديم وكل الخيارات"}};
        for (String[] r : rows) {
            TextView t = text(r[1], 15, text, false);
            iconStart(t, r[0], ink, 22);
            t.setPadding(dp(12), dp(13), dp(12), dp(13));
            t.setBackground(rippleBox(card, border, 12, ink));
            t.setOnClickListener(v -> {
                switch (r[0]) {
                    case "books": navigate(new Screen(CATS)); break;
                    case "import": openImportPage(); break;
                    case "file": openArticles(); break;
                    case "play": navigate(new Screen(YT)); break;
                    case "quill": openTools(null); break;
                    case "sources": navigate(new Screen(SOURCES)); break;
                    default: navigate(new Screen(ADVANCED)); break;
                }
            });
            contentContainer.addView(t, withBottom(matchWrap(), 6));
        }
        File dbf = getDatabasePath("library.db");
        TextView about = text("مكتبتي الشاملة — مكتبة خاصة للقراءة والبحث\n" + lib.bookCount() + " كتاب • " + lib.count("SELECT COUNT(*) FROM pages")
                + " صفحة • حجم القاعدة " + (dbf.length() / (1024 * 1024)) + " م.ب\nكل الكتب تبقى في هذا الهاتف فقط.\nالإصدار " + CrashApp.APP_VERSION,
                12, muted, false);
        about.setGravity(Gravity.CENTER);
        about.setLineSpacing(dp(3), 1f);
        about.setPadding(0, dp(18), 0, 0);
        contentContainer.addView(about);
    }

    /** أعلى «الخيارات المتقدمة» في السمات: ما يغلب على السمة */
    private void advancedThemeOverrides() {
        contentContainer.addView(sectionLabel("تخصيص السمة الحالية: " + TH[gstyle()][0]));
        TextView note = text("هذه الخيارات تغلب على ما في السمة. اختيار سمة من جديد يعيدها كما صُمِّمت.", 12.5f, muted, false);
        note.setPadding(dp(4), 0, dp(4), dp(8));
        contentContainer.addView(note);
        contentContainer.addView(labelSmall("زخرفة العناوين"));
        contentContainer.addView(segmented(new String[]{"كما في السمة", "زخرفة", "خرطوشة", "بلا"}, prefs.getInt("title_decor", -1) + 1,
                i -> { prefs.edit().putInt("title_decor", i - 1).apply(); refreshKeepingScroll(); }), withBottom(matchWrap(), 8));
        contentContainer.addView(labelSmall("إطار الصفحة"));
        String[] fl = new String[FRAMES.length + 1];
        fl[0] = "كما في السمة";
        System.arraycopy(FRAMES, 0, fl, 1, FRAMES.length);
        contentContainer.addView(chipsGrid(fl, prefs.getInt("gframe", -1) + 1, i -> { prefs.edit().putInt("gframe", i - 1).apply(); refreshKeepingScroll(); }));
        addSwitchRow(contentContainer, "إظهار سطر «الجزء • الصفحة» أعلى الصفحة", prefs.getBoolean("show_loc", false), b -> prefs.edit().putBoolean("show_loc", b).apply());
    }

    private void turnSettings() {
        contentContainer.addView(sectionLabel("الرسائل القصيرة أسفل الشاشة"));
        contentContainer.addView(segmented(new String[]{"معطّلة", "التنبيهات فقط", "كلها"}, prefs.getInt("notes", 1),
                i -> prefs.edit().putInt("notes", i).apply()), withBottom(matchWrap(), 4));
        contentContainer.addView(labelSmall("«التنبيهات فقط»: لا يخبرك بما تم بنجاح، ويظهر ثوانيَ قليلة حين يلزمك فعل شيء."));
        contentContainer.addView(sectionLabel("تقليب الصفحات"));
        contentContainer.addView(labelSmall("زر «التالية»"));
        contentContainer.addView(segmented(new String[]{"على اليمين (الإبهام الأيمن)", "على اليسار"}, prefs.getBoolean("next_right", true) ? 0 : 1,
                i -> { prefs.edit().putBoolean("next_right", i == 0).apply(); refreshKeepingScroll(); }), withBottom(matchWrap(), 8));
        contentContainer.addView(labelSmall("طريقة القراءة"));
        contentContainer.addView(segmented(new String[]{"صفحات", "تمرير متصل", "تمرير آلي"}, prefs.getInt("turn_mode", 0),
                i -> { prefs.edit().putInt("turn_mode", i).apply(); refreshKeepingScroll(); }), withBottom(matchWrap(), 8));
        sliderRow(contentContainer, "سرعة التمرير الآلي", prefs.getInt("auto_speed", 3), 1, 10, v -> String.valueOf(v), null,
                v -> prefs.edit().putInt("auto_speed", v).apply());
        contentContainer.addView(labelSmall("السحب بالإصبع (يمينًا كالكتاب العربي)"));
        contentContainer.addView(segmented(new String[]{"يمينًا = التالية", "يسارًا = التالية"}, prefs.getInt("swipe_dir", 0),
                i -> { prefs.edit().putInt("swipe_dir", i).apply(); refreshKeepingScroll(); }), withBottom(matchWrap(), 8));
        contentContainer.addView(labelSmall("حركة التقليب"));
        contentContainer.addView(segmented(new String[]{"انزلاق", "بلا حركة"}, prefs.getInt("turn_anim", 0),
                i -> { prefs.edit().putInt("turn_anim", i).apply(); refreshKeepingScroll(); }), withBottom(matchWrap(), 8));
        addSwitchRow(contentContainer, "اللمس على طرفي الصفحة يقلبها (والوسط يُظهر الأشرطة ويخفيها)", prefs.getBoolean("tap_zones", true), b -> prefs.edit().putBoolean("tap_zones", b).apply());
    }


    // ======================================================================
    // الإصدار الثاني: الفهرسة الذكية، محرر الكتب، التنظيف، فرز الكتاب (الآيات والاقتباسات)
    // ======================================================================
    private static final int TOCPICK = 15, TOCEDIT = 16, EDITPAGE = 17, CHECK = 18, CLEAN = 19;
    private List<com.maktabati.core.TocDetector.Candidate> tocCands = new ArrayList<>();
    private List<Book.Toc> tocDraft = new ArrayList<>();
    private String tocDraftKind = "edited";

    private static String tocKindLabel(String key) {
        switch (key) {
            case "original": return "original";
            case "every": return "auto";
            default: return "headings";
        }
    }

    /** يحلل الكتاب في الخلفية ويعرض الفهارس المقترحة */
    private void startReindex(long book) {
        LibraryDb.BookRow b = lib.book(book);
        if (b == null) return;
        setBusy("⏳ تحليل الكتاب لاقتراح الفهارس…");
        new Thread(() -> {
            List<String> bodies = new ArrayList<>(), labels = new ArrayList<>();
            List<com.maktabati.core.TocDetector.Candidate> cs;
            try {
                lib.forEachPage(book, (pno, part, label, body, foot) -> { bodies.add(body); labels.add(label == null ? "" : label); });
                List<Book.Toc> orig = tocOf(book);
                cs = com.maktabati.core.TocDetector.detect(new com.maktabati.core.TocDetector.PageSource() {
                    public int count() { return bodies.size(); }
                    public String body(int i) { return bodies.get(i); }
                    public String label(int i) { return labels.get(i); }
                }, orig, 0);
            } catch (Throwable t) { cs = new ArrayList<>(); }
            final List<com.maktabati.core.TocDetector.Candidate> res = cs;
            runOnUiThread(() -> {
                setBusy(null);
                tocCands = res;
                Screen s = new Screen(TOCPICK);
                s.book = book;
                navigate(s);
            });
        }).start();
    }

    private void renderTocPick(Screen sc) {
        LibraryDb.BookRow b = lib.book(sc.book);
        if (b == null) { goBack(); return; }
        headerTitle.setText("اختيار الفهرس");
        TextView hint = text("«" + b.title + "»: هذه فهارس مقترحة. اعتمد أنسبها، أو حرّره قبل اعتماده. لا يتغير نص الكتاب.", 13.5f, muted, false);
        hint.setLineSpacing(dp(3), 1f);
        hint.setPadding(dp(4), 0, dp(4), dp(10));
        contentContainer.addView(hint);
        if (tocCands.isEmpty()) contentContainer.addView(text("لم أجد عناوين في هذا الكتاب.", 15, muted, false));
        for (com.maktabati.core.TocDetector.Candidate c : tocCands) {
            LinearLayout cardV = newLin();
            cardV.setOrientation(LinearLayout.VERTICAL);
            cardV.setBackground(surface(14, false));
            cardV.setPadding(dp(14), dp(12), dp(14), dp(12));
            cardV.addView(titleText(c.name + "  (" + c.toc.size() + " عنوانًا)", 16));
            TextView note = text(c.note, 12.5f, muted, false);
            note.setPadding(0, dp(2), 0, dp(6));
            cardV.addView(note);
            for (int i = 0; i < Math.min(6, c.toc.size()); i++) {
                Book.Toc t = c.toc.get(i);
                TextView r = text("◆ " + t.title + "   ص " + (t.page + 1), 13.5f, text, t.level == 1);
                r.setSingleLine(true);
                r.setEllipsize(TextUtils.TruncateAt.END);
                r.setPaddingRelative(dp(4 + Math.min(3, t.level - 1) * 14), dp(2), 0, dp(2));
                cardV.addView(r);
            }
            if (c.toc.size() > 6) cardV.addView(text("…", 13, muted, false));
            if (!c.excluded.isEmpty()) {
                TextView ex = text("المستبعدة (" + arNum(c.excluded.size()) + "): من صفحات إعلان الفصول وفهرس الكتاب والرؤوس المكررة — اعرضها وأرجع ما تشاء", 13, accent, true);
                ex.setPadding(0, dp(6), 0, dp(2));
                ex.setOnClickListener(v -> {
                    String[] items = new String[c.excluded.size()];
                    boolean[] chk = new boolean[items.length];
                    for (int i = 0; i < items.length; i++) { Book.Toc t = c.excluded.get(i); items[i] = t.title + "   (ص " + (t.page + 1) + ")"; }
                    new AlertDialog.Builder(this).setTitle("أرجع ما تريد إلى الفهرس")
                            .setMultiChoiceItems(items, chk, (d, w, on) -> chk[w] = on)
                            .setPositiveButton("إرجاع المحدد وتحرير الفهرس", (d, w) -> {
                                tocDraft = new ArrayList<>();
                                for (Book.Toc t : c.toc) tocDraft.add(new Book.Toc(t.page, t.level, t.title));
                                for (int i = 0; i < chk.length; i++) if (chk[i]) { Book.Toc t = c.excluded.get(i); tocDraft.add(new Book.Toc(t.page, Math.max(1, Math.min(6, t.level)), t.title)); }
                                java.util.Collections.sort(tocDraft, (x, y) -> Integer.compare(x.page, y.page));
                                tocDraftKind = "edited";
                                Screen s2 = new Screen(TOCEDIT);
                                s2.book = sc.book;
                                navigate(s2);
                            })
                            .setNegativeButton("إلغاء", null).show();
                });
                cardV.addView(ex);
            }
            LinearLayout row = newLin();
            row.setOrientation(LinearLayout.HORIZONTAL); row.setBaselineAligned(false);
            TextView ok = button("اعتماد", solid, solid, onSolid, 12, 14);
            ok.setOnClickListener(v -> {
                lib.replaceToc(sc.book, c.toc, tocKindLabel(c.key));
                toast("اعتُمد الفهرس: " + c.toc.size() + " عنوانًا ✓");
                goBack();
            });
            TextView ed = button("تحرير قبل الاعتماد", card, neutralBorder, text, 12, 14);
            ed.setOnClickListener(v -> {
                tocDraft = new ArrayList<>();
                for (Book.Toc t : c.toc) tocDraft.add(new Book.Toc(t.page, t.level, t.title));
                tocDraftKind = c.key.equals("original") ? "original" : "edited";
                Screen s = new Screen(TOCEDIT);
                s.book = sc.book;
                navigate(s);
            });
            row.addView(ok, weighted(42, 0, 4));
            row.addView(ed, weighted(42, 4, 0));
            cardV.addView(row, withTop(matchWrap(), 8));
            contentContainer.addView(cardV, withBottom(matchWrap(), 10));
        }
        TextView none = button("إزالة الفهرس (بلا فهرس)", card, neutralBorder, text, 12, 14);
        none.setOnClickListener(v -> confirmDelete("بلا فهرس", "يُحذف فهرس هذا الكتاب، ويمكنك إعادة الفهرسة لاحقًا.", "حذف الفهرس",
                () -> { lib.replaceToc(sc.book, new ArrayList<>(), "none"); toast("حُذف الفهرس"); goBack(); }));
        contentContainer.addView(none, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(44)));
    }

    /** فتح محرر الفهرس على الفهرس الحالي */
    private void editToc(long book) {
        tocDraft = new ArrayList<>();
        for (Book.Toc t : tocOf(book)) tocDraft.add(new Book.Toc(t.page, t.level, t.title));
        tocDraftKind = "edited";
        Screen s = new Screen(TOCEDIT);
        s.book = book;
        navigate(s);
    }

    private void renderTocEdit(Screen sc) {
        LibraryDb.BookRow b = lib.book(sc.book);
        if (b == null) { goBack(); return; }
        headerTitle.setText("تحرير الفهرس");
        TextView hint = text(tocDraft.size() + " عنوانًا. اضغط على عنوان لتعديل نصه أو مستواه أو صفحته، أو لحذفه، أو لإضافة عنوان بعده.", 13, muted, false);
        hint.setLineSpacing(dp(3), 1f);
        hint.setPadding(dp(4), 0, dp(4), dp(8));
        contentContainer.addView(hint);
        int max = Math.min(tocDraft.size(), 600);
        for (int i = 0; i < max; i++) {
            final int k = i;
            Book.Toc t = tocDraft.get(i);
            LinearLayout row = newLin();
            row.setOrientation(LinearLayout.HORIZONTAL); row.setBaselineAligned(false);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPaddingRelative(dp(8 + Math.min(4, t.level - 1) * 18), dp(9), dp(8), dp(9));
            row.setBackground(rippleBox(Color.TRANSPARENT, Color.TRANSPARENT, 8, ink));
            TextView lv = text(String.valueOf(t.level), 11, onSoft, true);
            lv.setGravity(Gravity.CENTER);
            lv.setBackground(roundBox(soft, soft, 10));
            row.addView(lv, new LinearLayout.LayoutParams(dp(22), dp(22)));
            TextView tv = text("  " + t.title, t.level == 1 ? 15.5f : 14.5f, text, t.level == 1);
            tv.setMaxLines(2);
            row.addView(tv, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            row.addView(text("ص " + (t.page + 1), 12.5f, muted, false));
            row.setOnClickListener(v -> tocEntryDialog(sc, k));
            contentContainer.addView(row, matchWrap());
            contentContainer.addView(divider(), new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, dp(1))));
        }
        if (tocDraft.size() > max) contentContainer.addView(text("يُعرض أول " + max + " عنوانًا.", 13, muted, false));
        actionBar.setVisibility(View.VISIBLE);
        TextView save = button("حفظ الفهرس", solid, solid, onSolid, 12, 15);
        save.setOnClickListener(v -> {
            java.util.Collections.sort(tocDraft, (x, y) -> Integer.compare(x.page, y.page));
            lib.replaceToc(sc.book, tocDraft, tocDraftKind);
            toast("حُفظ الفهرس ✓");
            goBack();
        });
        TextView add = button("＋ عنوان", card, neutralBorder, text, 12, 14);
        add.setOnClickListener(v -> { tocDraft.add(new Book.Toc(Math.max(0, b.lastPg), 1, "عنوان جديد")); tocEntryDialog(sc, tocDraft.size() - 1); });
        actionBar.addView(save, weighted(46, 0, 4));
        actionBar.addView(add, weighted(46, 4, 0));
    }

    private void tocEntryDialog(Screen sc, int k) {
        if (k < 0 || k >= tocDraft.size()) return;
        Book.Toc t = tocDraft.get(k);
        LinearLayout v = dialogBox("تعديل العنوان");
        EditText title = dialogInput("العنوان", t.title);
        EditText page = dialogInput("رقم الصفحة (الترتيب في الكتاب)", String.valueOf(t.page + 1));
        page.setInputType(InputType.TYPE_CLASS_NUMBER);
        final int[] lvl = {t.level};
        v.addView(title, withBottom(matchWrap(), 8));
        v.addView(labelSmall("المستوى"));
        LinearLayout seg = newLin();
        seg.setOrientation(LinearLayout.HORIZONTAL); seg.setBaselineAligned(false);
        TextView[] bs = new TextView[5];
        for (int i = 0; i < 5; i++) {
            final int L = i + 1;
            bs[i] = button(String.valueOf(L), L == lvl[0] ? solid : card, L == lvl[0] ? solid : neutralBorder, L == lvl[0] ? onSolid : text, 10, 14);
            bs[i].setOnClickListener(x -> {
                lvl[0] = L;
                for (int j = 0; j < 5; j++) {
                    boolean on = j + 1 == L;
                    bs[j].setBackground(roundBox(on ? solid : card, on ? solid : neutralBorder, 10));
                    bs[j].setTextColor(on ? onSolid : text);
                }
            });
            seg.addView(bs[i], weighted(38, i == 0 ? 0 : 3, i == 4 ? 0 : 3));
        }
        v.addView(seg, withBottom(matchWrap(), 8));
        v.addView(page, withBottom(matchWrap(), 12));
        AlertDialog dlg = new AlertDialog.Builder(this).setView(v).create();
        LinearLayout row = newLin();
        row.setOrientation(LinearLayout.HORIZONTAL); row.setBaselineAligned(false);
        TextView ok = button("حفظ", solid, solid, onSolid, 10, 14);
        ok.setOnClickListener(x -> {
            t.title = title.getText().toString().trim().isEmpty() ? t.title : title.getText().toString().trim();
            t.level = lvl[0];
            try { t.page = Math.max(0, Integer.parseInt(page.getText().toString().trim()) - 1); } catch (Exception ignored) { }
            dlg.dismiss();
            refreshKeepingScroll();
        });
        TextView after = button("＋ بعده", card, neutralBorder, text, 10, 14);
        after.setOnClickListener(x -> { dlg.dismiss(); tocDraft.add(k + 1, new Book.Toc(t.page, t.level, "عنوان جديد")); refreshKeepingScroll(); tocEntryDialog(sc, k + 1); });
        TextView del = button("حذف", card, c("#C0392B"), c("#C0392B"), 10, 14);
        del.setOnClickListener(x -> { dlg.dismiss(); tocDraft.remove(k); refreshKeepingScroll(); });
        row.addView(ok, weighted(44, 0, 3));
        row.addView(after, weighted(44, 3, 3));
        row.addView(del, weighted(44, 3, 0));
        v.addView(row, matchWrap());
        showDialog(dlg);
    }

    // ------------------------------------------------------------------ محرر الصفحة
    private void editPage(long book, int pno) {
        Screen s = new Screen(EDITPAGE);
        s.book = book;
        s.pno = pno;
        navigate(s);
    }

    private EditText editorField(String hint, String val, boolean big) {
        EditText e = new EditText(this);
        e.setHint(hint);
        e.setText(val);
        e.setTextColor(text);
        e.setHintTextColor(muted);
        e.setTextSize(TypedValue.COMPLEX_UNIT_DIP, Math.min(fontSp, 22) * ui);
        if (readingFace != null) e.setTypeface(readingFace);
        e.setGravity(Gravity.TOP | Gravity.START);
        e.setTextDirection(View.TEXT_DIRECTION_RTL);
        boolean spell = prefs.getBoolean("spell", true);
        e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE
                | (spell ? InputType.TYPE_TEXT_FLAG_AUTO_CORRECT : InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS));
        e.setSingleLine(false);
        e.setMinLines(big ? 12 : 4);
        e.setLineSpacing(dp(6), 1f);
        e.setPadding(dp(12), dp(10), dp(12), dp(10));
        e.setBackground(roundBox(card, inputBorder, 12));
        return e;
    }

    private void renderEditPage(Screen sc) {
        LibraryDb.BookRow b = lib.book(sc.book);
        if (b == null) { goBack(); return; }
        sc.pno = Math.max(0, Math.min(b.pages - 1, sc.pno));
        Book.Page p = lib.page(b.id, sc.pno);
        headerTitle.setText("تحرير ص " + (sc.pno + 1) + " من " + b.pages);
        TextView info = text(b.title + (p.page.isEmpty() ? "" : "  •  الصفحة المطبوعة " + p.page), 12.5f, muted, false);
        info.setPadding(dp(4), 0, dp(4), dp(6));
        contentContainer.addView(info);
        EditText body = editorField("متن الصفحة", p.body, true);
        contentContainer.addView(labelSmall("المتن"));
        contentContainer.addView(body, withBottom(matchWrap(), 10));
        EditText foot = editorField("الحواشي", p.foot, false);
        contentContainer.addView(labelSmall("الحواشي"));
        contentContainer.addView(foot, withBottom(matchWrap(), 10));
        addSwitchRow(contentContainer, "التدقيق الإملائي (خط تحت الكلمة واقتراحات من لوحة المفاتيح، ولا يُصحَّح شيء وحده)", prefs.getBoolean("spell", true),
                on -> { prefs.edit().putBoolean("spell", on).apply(); refreshKeepingScroll(); });
        TextView tip = text("لتقسيم الصفحة: ضع المؤشر حيث تريد بداية الصفحة الجديدة ثم اضغط «تقسيم هنا».", 12, muted, false);
        tip.setPadding(dp(4), dp(4), dp(4), 0);
        contentContainer.addView(tip);
        Runnable save = () -> {
            String nb = body.getText().toString(), nf = foot.getText().toString();
            if (!nb.equals(p.body) || !nf.equals(p.foot)) {
                List<Object[]> ch = new ArrayList<>();
                ch.add(new Object[]{sc.pno, nb, nf});
                lib.applyChanges(b.id, "edit", "تحرير الصفحة " + (sc.pno + 1), ch);
            }
        };
        actionBar.setVisibility(View.VISIBLE);
        TextView sv = button("حفظ", solid, solid, onSolid, 10, 14);
        sv.setOnClickListener(v -> { save.run(); toast("حُفظت الصفحة ✓"); hideKeyboard(); goBack(); });
        TextView prev = button("‹ السابقة", card, neutralBorder, text, 10, 13);
        prev.setOnClickListener(v -> { save.run(); if (sc.pno > 0) { sc.pno--; sc.scrollY = 0; render(sc); } });
        TextView next = button("التالية ›", card, neutralBorder, text, 10, 13);
        next.setOnClickListener(v -> { save.run(); if (sc.pno < b.pages - 1) { sc.pno++; sc.scrollY = 0; render(sc); } });
        TextView more = button("⋯", card, neutralBorder, text, 10, 16);
        more.setOnClickListener(v -> {
            List<String> l = new ArrayList<>();
            List<Runnable> a = new ArrayList<>();
            l.add("✂ تقسيم الصفحة عند المؤشر");
            a.add(() -> {
                int at = body.getSelectionStart();
                save.run();
                if (at <= 0 || at >= body.getText().length()) { toast("ضع المؤشر داخل المتن أولًا"); return; }
                lib.split(b.id, sc.pno, at);
                toast("قُسمت الصفحة إلى صفحتين ✓");
                refreshKeepingScroll();
            });
            l.add("⇣ دمج هذه الصفحة بالتي بعدها");
            a.add(() -> { save.run(); if (lib.mergeWithNext(b.id, sc.pno)) { toast("دُمجت الصفحتان ✓"); refreshKeepingScroll(); } else toast("هذه آخر صفحة"); });
            l.add("🤖 تصحيح هذه الصفحة بالذكاء الاصطناعي (أخطاء الإملاء والتحويل فقط)");
            a.add(() -> aiFixPage(body));
            l.add("﴿﴾ تعليم النص المحدَّد آيةً (بكلماته فقط)");
            a.add(() -> markAyaSelection(foot.hasFocus() ? foot : body));
            l.add("¶ إصلاح شامل للصفحة: ربط الأسطر المكسورة، المبعثر، الترقيم المنفصل، فصل الحواشي");
            a.add(() -> {
                com.maktabati.core.TextFix.Stats st = new com.maktabati.core.TextFix.Stats();
                String b0 = body.getText().toString(), f0 = foot.getText().toString();
                com.maktabati.core.FootDetect.SplitAll sa = com.maktabati.core.FootDetect.splitAll(b0, f0);
                String b1 = sa.blocks > 0 ? sa.body : b0, f1 = sa.blocks > 0 ? com.maktabati.core.FootDetect.format(sa.foot) : f0;
                String[] r = com.maktabati.core.TextFix.page(b1, f1, new com.maktabati.core.TextFix.Options(), st);
                body.setText(r[0]); foot.setText(r[1]);
                toast(arNum(st.joined) + " سطرًا وُصل، " + arNum(st.stray) + " مبعثرًا، " + arNum(st.punct) + " علامة، " + arNum(sa.blocks) + " حاشية — راجع ثم احفظ");
            });
            l.add("﴿﴾ الآيات في هذه الصفحة: تشكيل المصحف والقوسان (بإحصاء)");
            a.add(() -> {
                com.maktabati.core.QuranCheck qc = quran();
                if (qc == null) { toast("نص المصحف غير موجود في هذه النسخة"); return; }
                com.maktabati.core.QuranFix.Options qo = new com.maktabati.core.QuranFix.Options();
                List<com.maktabati.core.QuranFix.Item> its = com.maktabati.core.QuranFix.scan(qc, body.getText().toString(), qo);
                int ex = 0, un = 0; for (com.maktabati.core.QuranFix.Item it : its) { if (!it.marked) un++; else if (it.exact) ex++; }
                final int fEx = ex, fUn = un;
                List<String> ql = new ArrayList<>(); List<Runnable> qa = new ArrayList<>();
                String head = "وُجدت " + arNum(its.size()) + " آية: " + arNum(fEx) + " مطابقة، " + arNum(its.size() - fEx - fUn) + " تختلف، " + arNum(fUn) + " بلا قوسين.";
                ql.add("✓ بالتشكيل والقوسين"); qa.add(() -> { qo.tashkeel = true; qo.brackets = true; qo.ref = false; com.maktabati.core.QuranFix.Result r = com.maktabati.core.QuranFix.apply(qc, body.getText().toString(), qo); body.setText(r.text); toast("تغيّرت " + arNum(r.changed) + " — راجع ثم احفظ"); });
                ql.add("✓ بالتشكيل والقوسين ورقم الآية"); qa.add(() -> { qo.tashkeel = true; qo.brackets = true; qo.ref = true; com.maktabati.core.QuranFix.Result r = com.maktabati.core.QuranFix.apply(qc, body.getText().toString(), qo); body.setText(r.text); toast("تغيّرت " + arNum(r.changed) + " — راجع ثم احفظ"); });
                ql.add("القوسان فقط (بلا تشكيل)"); qa.add(() -> { qo.tashkeel = false; qo.brackets = true; qo.ref = false; com.maktabati.core.QuranFix.Result r = com.maktabati.core.QuranFix.apply(qc, body.getText().toString(), qo); body.setText(r.text); toast("تغيّرت " + arNum(r.changed) + " — راجع ثم احفظ"); });
                showSheet(head, ql, qa);
            });
            l.add("✎ تعديل العنوان والمؤلف");
            a.add(() -> renameDialog(b.id));
            l.add("🔁 بحث واستبدال في الكتاب كله");
            a.add(() -> { save.run(); replaceDialog(b.id); });
            showSheet("أدوات التحرير", l, a);
        });
        actionBar.addView(next, weighted(46, 0, 3));
        actionBar.addView(sv, weighted(46, 3, 3));
        actionBar.addView(prev, weighted(46, 3, 3));
        actionBar.addView(more, new LinearLayout.LayoutParams(dp(50), dp(46)));
    }

    /** تصحيح نص الصفحة بالذكاء الاصطناعي: أخطاء الإملاء والتحويل وحدها، ثم معاينة قبل الاعتماد */
    private void aiFixPage(EditText ed) {
        String src = ed.getText().toString();
        if (src.trim().isEmpty()) { toast("الصفحة فارغة"); return; }
        Ai.ensureDefault(prefs);
        busyDialog("⏳ يصحح الذكاء الاصطناعي الصفحة…", () -> Ai.chat(prefs,
                "أنت مدقق لغوي عربي لكتب تراثية محوّلة من PDF أو Word. صحّح الأخطاء الإملائية وأخطاء التحويل فقط (الحروف المتشابهة، الهمزات، التاء المربوطة، الكلمات الملتصقة أو المقطوعة، الترقيم المكسور). لا تغيّر الأسلوب ولا الكلمات الصحيحة ولا الآيات بين ﴿﴾ ولا أرقام الحواشي، ولا تضف شيئًا. أعد النص المصحح وحده كاملًا بأسطره.",
                src, 4000), o -> {
            String fixed = String.valueOf(o).trim().replaceAll("^```[a-z]*\\n?|```$", "").trim();
            if (fixed.isEmpty()) { toast("لم يرجع نص"); return; }
            LinearLayout v = dialogBox("معاينة التصحيح");
            TextView t = text(fixed, 14.5f, text, false);
            t.setLineSpacing(dp(3), 1f);
            t.setTextIsSelectable(true);
            ScrollView sv = new ScrollView(this);
            sv.addView(t);
            v.addView(sv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(320)));
            AlertDialog dlg = new AlertDialog.Builder(this).setView(v).create();
            TextView ok = button("اعتماد التصحيح (ثم «حفظ»)", solid, solid, onSolid, 10, 14);
            ok.setOnClickListener(x -> { ed.setText(fixed); dlg.dismiss(); });
            v.addView(ok, withTop(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(44)), 8));
            showDialog(dlg);
        });
    }

    /** يطابق النص المحدَّد بالمصحف ويضعه بين قوسين بكلماته نفسها، مع خيار ذكر السورة ورقم الآية */
    private void markAyaSelection(EditText ed) {
        int a = Math.min(ed.getSelectionStart(), ed.getSelectionEnd()), z = Math.max(ed.getSelectionStart(), ed.getSelectionEnd());
        if (a < 0 || z - a < 3) { toast("حدّد نص الآية أولًا (اضغط مطوّلًا على الكلمة ثم مدّ التحديد)"); return; }
        String sel = ed.getText().toString().substring(a, z).replace("﴿", "").replace("﴾", "").trim();
        com.maktabati.core.QuranCheck q = quran();
        if (q == null) { toast("نص المصحف غير موجود في هذه النسخة"); return; }
        List<com.maktabati.core.QuranCheck.Finding> fs = q.check("﴿" + sel + "﴾", 0, false);
        if (fs.isEmpty()) { toast("لم أجد هذا النص في المصحف"); return; }
        com.maktabati.core.QuranCheck.Finding f = fs.get(0);
        String sug = Arabic.stripDiacritics(sel).equals(sel) && !prefs.getBoolean("quran_tashkil", true) ? plainQuran(f.suggestion) : f.suggestion;
        LinearLayout v = dialogBox("تعليم آية");
        TextView t = text("﴿" + sug + "﴾ " + f.ref, 16, quranColor(), false);
        if (readingFace != null) t.setTypeface(readingFace);
        t.setLineSpacing(dp(4), 1f);
        v.addView(t, withBottom(matchWrap(), 8));
        v.addView(text(f.exact ? "مطابق للمصحف بكلماته." : "صُحّح بما في المصحف، بعدد الكلمات المحدَّدة نفسه.", 12.5f, muted, false), withBottom(matchWrap(), 10));
        AlertDialog dlg = new AlertDialog.Builder(this).setView(v).create();
        String[][] opts = {{"بنص المصحف، بلا رقم", "0"}, {"بنص المصحف، مع السورة ورقم الآية", "1"}, {"قوسان فقط، والنص كما في الكتاب", "2"}};
        for (String[] o : opts) {
            TextView btn = button(o[0], o[1].equals("0") ? solid : card, o[1].equals("0") ? solid : neutralBorder, o[1].equals("0") ? onSolid : text, 10, 13.5f);
            btn.setOnClickListener(x -> {
                String rep = o[1].equals("2") ? "﴿" + sel + "﴾" : "﴿" + sug + "﴾" + (o[1].equals("1") ? " " + f.ref : "");
                ed.getText().replace(a, z, rep);
                dlg.dismiss();
                toast("عُلّمت الآية — اضغط «حفظ» لاعتمادها");
            });
            v.addView(btn, withBottom(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(44)), 6));
        }
        showDialog(dlg);
    }

    // ------------------------------------------------------------------ بحث واستبدال في الكتاب
    private void replaceDialog(long book) {
        LibraryDb.BookRow b = lib.book(book);
        if (b == null) return;
        LinearLayout v = dialogBox("بحث واستبدال في: " + b.title);
        EditText find = dialogInput("ابحث عن (نص كما هو)", "");
        EditText repl = dialogInput("استبدله بـ (اتركه فارغًا للحذف)", "");
        final boolean[] foot = {true};
        v.addView(find, withBottom(matchWrap(), 8));
        v.addView(repl, withBottom(matchWrap(), 8));
        addSwitchRow(v, "في الحواشي أيضًا", true, on -> foot[0] = on);
        TextView status = text("", 13, muted, false);
        v.addView(status, withBottom(matchWrap(), 8));
        AlertDialog dlg = new AlertDialog.Builder(this).setView(v).create();
        TextView go = button("معاينة ثم استبدال", solid, solid, onSolid, 10, 14);
        go.setOnClickListener(x -> {
            String f = find.getText().toString(), r = repl.getText().toString();
            if (f.isEmpty()) { toast("اكتب ما تبحث عنه"); return; }
            status.setText("⏳ جارٍ العد…");
            new Thread(() -> {
                List<Object[]> ch = new ArrayList<>();
                int[] occ = {0};
                lib.forEachPage(book, (pno, part, label, body, ft) -> {
                    int a = count(body, f), c2 = foot[0] ? count(ft, f) : 0;
                    if (a + c2 > 0) { occ[0] += a + c2; ch.add(new Object[]{pno, body.replace(f, r), foot[0] ? ft.replace(f, r) : ft}); }
                });
                runOnUiThread(() -> {
                    if (ch.isEmpty()) { status.setText("لم يُوجد في الكتاب."); return; }
                    dlg.dismiss();
                    confirmDelete("تأكيد الاستبدال", "وُجد " + occ[0] + " موضعًا في " + ch.size() + " صفحة.\nسيُستبدل «" + f + "» بـ«" + r + "».\nيمكنك التراجع بعدها من «↶ تراجع».",
                            "استبدال", () -> runChanges(book, "replace", "استبدال «" + f + "»", ch));
                });
            }).start();
        });
        v.addView(go, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(46)));
        showDialog(dlg);
    }

    private static int count(String s, String f) {
        if (s == null || f.isEmpty()) return 0;
        int n = 0, i = 0;
        while ((i = s.indexOf(f, i)) >= 0) { n++; i += f.length(); }
        return n;
    }

    private void runChanges(long book, String kind, String label, List<Object[]> ch) {
        setBusy("⏳ حفظ التعديلات (" + ch.size() + " صفحة)…");
        new Thread(() -> {
            String err = null;
            try { lib.applyChanges(book, kind, label, ch); } catch (Exception e) { err = String.valueOf(e.getMessage()); }
            final String er = err;
            runOnUiThread(() -> {
                setBusy(null);
                toast(er == null ? "تم: " + ch.size() + " صفحة ✓ (يمكن التراجع)" : "تعذّر الحفظ: " + er);
                refreshKeepingScroll();
            });
        }).start();
    }

    private void undoDialog(long book) {
        Object[] u = lib.lastUndo(book);
        if (u == null) { toast("لا يوجد تعديل يمكن التراجع عنه في هذا الكتاب"); return; }
        confirmDelete("تراجع", "التراجع عن: " + u[1] + " (" + u[2] + " صفحة)؟", "تراجع", () -> {
            int n = lib.undo(book, (Long) u[0]);
            toast("أُعيدت " + n + " صفحة كما كانت ✓");
            refreshKeepingScroll();
        });
    }

    // ------------------------------------------------------------------ التنظيف بخيارات ومعاينة
    private final List<Object[]> cleanPreview = new ArrayList<>();   // {صفحة، متن جديد، حاشية جديدة}
    private String cleanSummary = "";
    private final List<String[]> cleanSamples = new ArrayList<>();

    private void openClean(long book) {
        cleanPreview.clear(); cleanSamples.clear(); cleanSummary = "";
        Screen s = new Screen(CLEAN);
        s.book = book;
        navigate(s);
    }

    private com.maktabati.core.Cleaner.Options cleanOptions() {
        com.maktabati.core.Cleaner.Options o = new com.maktabati.core.Cleaner.Options();
        o.symbols = prefs.getBoolean("cl_symbols", true);
        o.replacement = prefs.getBoolean("cl_repl", true);
        o.spaces = prefs.getBoolean("cl_spaces", true);
        o.html = prefs.getBoolean("cl_html", true);
        o.headers = prefs.getBoolean("cl_headers", false);
        o.links = prefs.getBoolean("cl_links", false);
        o.keepYoutube = prefs.getBoolean("cl_yt", true);
        o.tatweel = prefs.getBoolean("cl_tatweel", false);
        o.emoji = prefs.getBoolean("cl_emoji", false);
        return o;
    }

    // ------------------------------------------------------------------ الحواشي: التعرّف الآلي والعزل والترتيب والحذف
    // ======================================================================
    // الاستماع والتوليد الصوتي: نص ملصق أو من رابط، وأساليب إلقاء بأكواد تُخفى عند القراءة
    // ======================================================================
    private static final int LISTEN = 36;
    /** {الاسم، وصف النبرة بالعربية، الكود الذي تفهمه أصوات ElevenLabs، السرعة، الطبقة، وقفة بعد الجملة (ms)} */
    static final String[][] STYLES = {
            {"الراوي الهادئ", "سرد متمهل دافئ، كمن يحكي في مجلس هادئ", "[calm, warm storytelling]", "0.9", "1.0", "350"},
            {"القصصي المشوّق", "حكاية بتشويق: يبطئ عند المفاجآت ويخفض صوته قبل الحدث", "[suspenseful storytelling]", "0.93", "0.98", "450"},
            {"الخطابي", "إلقاء خطيب على منبر: قوي واضح، يشدد على الكلمات المهمة", "[powerful orator, emphatic]", "1.0", "0.94", "400"},
            {"الوعظي المؤثر", "موعظة من القلب: رقيق مؤثر، فيه خشوع", "[heartfelt, moving sermon]", "0.88", "0.95", "500"},
            {"العتاب", "عتاب محب: لوم رقيق فيه حزن خفيف", "[gently reproachful]", "0.94", "0.98", "400"},
            {"الحاد الحازم", "نبرة حادة صارمة لا تقبل التهاون", "[stern, firm, sharp]", "1.05", "0.9", "250"},
            {"الغاضب", "إنكار شديد وغضب ظاهر", "[angry, indignant]", "1.1", "0.95", "200"},
            {"الحزين", "حزن وأسى، صوت منخفض بطيء", "[sad, sorrowful]", "0.85", "0.9", "550"},
            {"البهيج المتفائل", "فرح وتفاؤل وبشرى", "[cheerful, hopeful]", "1.05", "1.08", "250"},
            {"الهمس", "صوت خافت كالهمس", "[whispers]", "0.9", "1.0", "400"},
            {"التعليمي الواضح", "شرح معلّم: واضح متأنٍّ يفصّل الكلام", "[clear, patient teacher]", "0.92", "1.0", "450"},
            {"الإخباري", "قراءة مذيع أخبار: محايد سريع منضبط", "[news anchor, neutral]", "1.05", "1.0", "200"},
            {"التأملي", "تأمل وتفكر، يتوقف بين الأفكار", "[thoughtful, reflective]", "0.86", "0.97", "650"},
            {"المتعجب", "تعجب ودهشة", "[surprised, amazed]", "1.0", "1.1", "300"},
            {"الساخر", "تهكم وسخرية خفيفة", "[sarcastic]", "1.0", "1.05", "300"},
            {"الحماسي", "حماس واندفاع، يرفع الهمة", "[excited, energetic]", "1.12", "1.06", "150"},
            {"الرسمي الوقور", "رسمي رزين وقور", "[formal, solemn]", "0.93", "0.93", "400"},
            {"الدعاء والابتهال", "تضرع وخشوع في الدعاء", "[reverent, prayerful]", "0.85", "0.95", "600"},
            {"الحوار", "حوار بين متحدثين بنبرة طبيعية", "[conversational, natural]", "1.0", "1.0", "250"},
            {"الشعر والإنشاد", "إلقاء الشعر بإيقاع ووقفات عند القوافي", "[poetic recitation, rhythmic]", "0.88", "1.0", "600"}};
    private static final Pattern STYLE_TAG = Pattern.compile("\\[(?:[a-zA-Z][a-zA-Z ,\\-]{1,48}|pause|وقفة)\\]");
    private boolean listenOn, listenOpenStyles = false;
    private final List<String> listenParts = new ArrayList<>();
    private EditText listenEdit;
    private TextView listenView;

    private File listenFile() { return new File(getFilesDir(), "listen.txt"); }
    private String listenText() { try (InputStream in = new FileInputStream(listenFile())) { return new String(readAll(in), StandardCharsets.UTF_8); } catch (Exception e) { return ""; } }
    private void listenSave(String t) { try (OutputStream o = new FileOutputStream(listenFile())) { o.write(t.getBytes(StandardCharsets.UTF_8)); } catch (Exception ignored) { } }
    private static String stripTags(String t) { return STYLE_TAG.matcher(t).replaceAll("").replaceAll("[ \\t]{2,}", " ").replaceAll("(?m)^ +", ""); }

    private void openListen(String text) {
        if (text != null && !text.trim().isEmpty()) listenSave(text);
        navigate(new Screen(LISTEN));
    }

    private void renderListen() {
        headerTitle.setText("الاستماع وأساليب الإلقاء");
        boolean hide = prefs.getBoolean("listen_hide", false);
        String txt = listenText();
        TextView hint = text("الصق مقالًا أو نقلًا من كتاب، أو اجلبه من رابط، ثم اختر أسلوب الإلقاء: يُدرج له كود في النص (تفهمه أصوات ElevenLabs/ElevenReader)، ويُخفى عند القراءة. والقراءة هنا تطبّق الأسلوب بالسرعة والطبقة والوقفات.", 12.5f, muted, false);
        hint.setLineSpacing(dp(2), 1f);
        hint.setPadding(dp(4), 0, dp(4), dp(8));
        contentContainer.addView(hint);
        LinearLayout r = newLin(); r.setOrientation(LinearLayout.HORIZONTAL);
        TextView paste = button("📋 لصق", card, neutralBorder, text, 10, 13.5f);
        paste.setOnClickListener(v -> {
            try {
                ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
                CharSequence cs = cm.hasPrimaryClip() ? cm.getPrimaryClip().getItemAt(0).coerceToText(this) : null;
                if (cs == null || cs.toString().trim().isEmpty()) { toast("الحافظة فارغة"); return; }
                String cur = listenEdit != null ? listenEdit.getText().toString() : listenText();
                listenSave(cur.isEmpty() ? cs.toString() : cur + "\n\n" + cs);
                refreshKeepingScroll();
            } catch (Exception e) { toast("تعذّر اللصق"); }
        });
        TextView link = button("🔗 من رابط", card, neutralBorder, text, 10, 13.5f);
        link.setOnClickListener(v -> inputDialog("جلب نص من رابط", "https://…", "", u0 -> {
            String u = u0.trim().startsWith("http") ? u0.trim() : "https://" + u0.trim();
            busyDialog("⏳ جلب الصفحة…", () -> Yt.article(u), o -> {
                Yt.Page pg = (Yt.Page) o;
                if (pg == null || pg.text.length() < 40) { toast("لم يُستخرج نص كافٍ — الصق النص بيدك"); return; }
                listenSave((pg.title == null || pg.title.isEmpty() ? "" : pg.title + "\n\n") + pg.text);
                refreshKeepingScroll();
            });
        }));
        TextView clear = button("🗑 مسح", card, neutralBorder, text, 10, 13.5f);
        clear.setOnClickListener(v -> confirmDelete("مسح النص", "يُمسح النص كله من صفحة الاستماع.", "مسح", () -> { listenSave(""); refreshKeepingScroll(); }));
        r.addView(paste, weighted(42, 0, 3)); r.addView(link, weighted(42, 3, 3)); r.addView(clear, weighted(42, 3, 0));
        contentContainer.addView(r, withBottom(matchWrap(), 8));
        // شريط الأساليب: يظهر ويختفي
        TextView st = text((listenOpenStyles ? "▾ " : "◂ ") + "🎭 أساليب الإلقاء (" + arNum(STYLES.length) + ")", 14.5f, text, true);
        st.setPadding(dp(4), dp(6), dp(4), dp(6));
        st.setOnClickListener(v -> { listenOpenStyles = !listenOpenStyles; listenKeep(); refreshKeepingScroll(); });
        contentContainer.addView(st);
        if (listenOpenStyles) {
            TextView how = text("اضغط أسلوبًا فيُدرج كوده عند المؤشر (أول الفقرة التي فيها المؤشر)، أو في أول النص إن لم يكن مؤشر. واضغط مطوّلًا لترى وصف النبرة.", 11.5f, muted, false);
            how.setPadding(dp(4), 0, dp(4), dp(6));
            contentContainer.addView(how);
            LinearLayout row = null;
            for (int i = 0; i < STYLES.length; i++) {
                if (i % 3 == 0) { row = newLin(); row.setOrientation(LinearLayout.HORIZONTAL); contentContainer.addView(row, withBottom(matchWrap(), 5)); }
                final String[] sty = STYLES[i];
                TextView b = button(sty[0], card, neutralBorder, text, 10, 12.5f);
                b.setOnClickListener(v -> listenInsert(sty[2]));
                b.setOnLongClickListener(v -> { Note.show(this, sty[0] + ": " + sty[1] + "\nالكود: " + sty[2]); return true; });
                row.addView(b, weighted(40, i % 3 == 0 ? 0 : 3, i % 3 == 2 ? 0 : 3));
            }
            if (STYLES.length % 3 != 0) for (int j = STYLES.length % 3; j < 3; j++) row.addView(new View(this), weighted(40, 3, j == 2 ? 0 : 3));
            LinearLayout r2 = newLin(); r2.setOrientation(LinearLayout.HORIZONTAL);
            TextView pause = button("⏸ وقفة", card, neutralBorder, text, 10, 13);
            pause.setOnClickListener(v -> listenInsert("[pause]"));
            TextView rm = button("✖ إزالة كل الأكواد", card, neutralBorder, text, 10, 13);
            rm.setOnClickListener(v -> { String t = listenEdit != null ? listenEdit.getText().toString() : listenText(); listenSave(stripTags(t)); refreshKeepingScroll(); });
            r2.addView(pause, weighted(40, 0, 3)); r2.addView(rm, weighted(40, 3, 0));
            contentContainer.addView(r2, withBottom(matchWrap(), 8));
        }
        addSwitchRow(contentContainer, "إخفاء الأكواد (تعمل في الخلفية ولا تظهر)", hide, on -> { listenKeep(); prefs.edit().putBoolean("listen_hide", on).apply(); refreshKeepingScroll(); });
        addSwitchRow(contentContainer, "إخفاؤها آليًّا عند بدء القراءة", prefs.getBoolean("listen_autohide", true), on -> prefs.edit().putBoolean("listen_autohide", on).apply());
        if (hide) {
            listenEdit = null;
            listenView = text(txt.isEmpty() ? "(لا نص بعد)" : stripTags(txt), fontSp, readInk(), false);
            listenView.setLineSpacing(dp(5), 1f);
            if (readingFace != null) listenView.setTypeface(readingFace);
            listenView.setTextIsSelectable(true);
            listenView.setPadding(dp(16), dp(14), dp(16), dp(14));
            listenView.setBackground(new PaperDrawable(readBg(), readTexture(), 0, 0, dp(12)));
            contentContainer.addView(listenView, withBottom(matchWrap(), 10));
        } else {
            listenView = null;
            listenEdit = bigInput("الصق النص هنا…", txt, 10);
            listenEdit.setTextSize(TypedValue.COMPLEX_UNIT_SP, Math.max(15, fontSp * 0.85f));
            if (readingFace != null) listenEdit.setTypeface(readingFace);
            listenEdit.addTextChangedListener(new android.text.TextWatcher() {
                public void beforeTextChanged(CharSequence a, int b, int c, int d) { }
                public void onTextChanged(CharSequence a, int b, int c, int d) { }
                public void afterTextChanged(android.text.Editable e) { listenSave(e.toString()); }
            });
            contentContainer.addView(listenEdit, withBottom(matchWrap(), 10));
        }
        actionBar.setVisibility(View.VISIBLE);
        TextView play = button(listenOn ? "⏹ إيقاف" : "▶ استمع", solid, solid, onSolid, 12, 15);
        play.setOnClickListener(v -> { if (listenOn) { listenOn = false; try { tts.stop(); } catch (Exception ignored) { } refreshKeepingScroll(); } else { listenKeep(); listenPlay(); } });
        TextView voice = button("الصوت", card, neutralBorder, text, 12, 14);
        voice.setOnClickListener(v -> voiceDialog());
        TextView send = button("إرسال", card, neutralBorder, text, 12, 14);
        send.setOnLongClickListener(v -> { Note.show(this, "يرسل النص بأكواده إلى ElevenReader (أو تطبيق تختاره) ليقرأه بأسلوبك."); return true; });
        send.setOnClickListener(v -> {
            listenKeep();
            String t = listenText();
            if (t.trim().isEmpty()) { toast("لا نص"); return; }
            com.maktabati.core.TtsText.seconds = prefs.getBoolean("tts_secs", true);
            t = com.maktabati.core.TtsText.forSpeech(t);
            try {
                File f = new File(getCacheDir(), "استماع.txt");
                try (OutputStream o = new FileOutputStream(f)) { o.write(t.getBytes(StandardCharsets.UTF_8)); }
                shareFile(f, true);
            } catch (Exception e) { toast("تعذّر الإرسال"); }
        });
        TextView keep = button("💾", card, neutralBorder, text, 12, 15);
        keep.setOnClickListener(v -> { listenKeep(); String t = stripTags(listenText()).trim(); if (t.isEmpty()) { toast("لا نص"); return; } addArticleDialog(shorten(t.split("\n")[0], 60), t, null); });
        actionBar.addView(play, weighted(46, 0, 3));
        actionBar.addView(voice, weighted(46, 3, 3));
        actionBar.addView(send, weighted(46, 3, 3));
        actionBar.addView(keep, new LinearLayout.LayoutParams(dp(50), dp(46)));
    }

    private void listenKeep() { if (listenEdit != null) listenSave(listenEdit.getText().toString()); }

    private void listenInsert(String tag) {
        if (listenEdit == null) { // مخفية: يُدرج في أول النص
            String t = listenText();
            listenSave(tag + " " + t.replaceFirst("^\\s*" + Pattern.quote(tag) + "\\s*", ""));
            toast("أُدرج الأسلوب في أول النص");
            return;
        }
        android.text.Editable e = listenEdit.getText();
        int at = Math.max(0, listenEdit.getSelectionStart());
        if (!listenEdit.hasFocus()) at = 0;
        int ps = e.toString().lastIndexOf('\n', Math.max(0, at - 1)) + 1;
        if (at == 0) ps = 0;
        e.insert(ps, tag + " ");
        listenSave(e.toString());
    }

    /** يقرأ النص هنا: كل جزء بأسلوب آخر كود قبله (سرعة وطبقة ووقفة)، والأكواد لا تُنطق */
    private void listenPlay() {
        String t = listenText();
        if (t.trim().isEmpty()) { toast("الصق نصًّا أولًا"); return; }
        if (tts == null || !ttsReady) { ttsStart(current); return; }
        if (prefs.getBoolean("listen_autohide", true) && !prefs.getBoolean("listen_hide", false)) { prefs.edit().putBoolean("listen_hide", true).apply(); }
        listenParts.clear();
        float baseRate = RATES[Math.max(0, Math.min(RATES.length - 1, prefs.getInt("tts_rate", 2)))];
        float rate = baseRate, pitch = 1f; int pause = 300;
        try { tts.stop(); } catch (Exception ignored) { }
        Matcher m = Pattern.compile("\\[[^\\]\n]{2,50}\\]|(?:[^.!؟?\\n:؛\\[]|(?<=\\d):(?=\\d)|(?<=\\S)\\.(?=[\\w/]))+[.!؟?\\n:؛]*").matcher(t);
        com.maktabati.core.TtsText.seconds = prefs.getBoolean("tts_secs", true);
        int n = 0;
        listenOn = true;
        while (m.find()) {
            String g = m.group();
            if (g.startsWith("[")) {
                if (STYLE_TAG.matcher(g).matches()) {
                    if (g.equals("[pause]") || g.equals("[وقفة]")) { tts.playSilentUtterance(900, TextToSpeech.QUEUE_ADD, "S" + n); continue; }
                    for (String[] sty : STYLES) if (sty[2].equals(g)) { rate = baseRate * Float.parseFloat(sty[3]); pitch = Float.parseFloat(sty[4]); pause = Integer.parseInt(sty[5]); }
                    continue;
                }
            }
            String part = com.maktabati.core.TtsText.forSpeech(g.replace("﴿", "").replace("﴾", "")).trim();
            if (part.isEmpty()) continue;
            listenParts.add(part);
            tts.setSpeechRate(rate);
            tts.setPitch(pitch);
            tts.speak(part, n == 0 ? TextToSpeech.QUEUE_FLUSH : TextToSpeech.QUEUE_ADD, new Bundle(), "L" + listenParts.size());
            if (pause > 0) tts.playSilentUtterance(pause, TextToSpeech.QUEUE_ADD, "S" + n);
            n++;
        }
        // آخر معرّف يُنهي القراءة
        listenParts.add("");
        tts.playSilentUtterance(10, TextToSpeech.QUEUE_ADD, "L" + (listenParts.size() - 1));
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        refreshKeepingScroll();
    }

    private void listenMark(String id) { }

    private static final int FOOT = 31;
    private final List<Object[]> footPreview = new ArrayList<>();
    private final List<String[]> footSamples = new ArrayList<>();
    private String footSummary = "";

    private void openFoot(long book) {
        footPreview.clear(); footSamples.clear(); footSummary = "";
        Screen s = new Screen(FOOT);
        s.book = book;
        navigate(s);
    }

    private void renderFoot(Screen sc) {
        LibraryDb.BookRow b = lib.book(sc.book);
        if (b == null) { goBack(); return; }
        headerTitle.setText("الحواشي");
        TextView hint = text("«" + b.title + "»: اختر العمل، ثم «معاينة» لترى ما سيتغير صفحةً صفحة، ثم «تطبيق». كل ذلك يمكن التراجع عنه من «أدوات الكتاب».", 13.5f, muted, false);
        hint.setLineSpacing(dp(3), 1f);
        hint.setPadding(dp(4), 0, dp(4), dp(8));
        contentContainer.addView(hint);
        int mode = prefs.getInt("ft_mode", 0);
        String[][] modes = {{"🔎 تعرّف آلي وعزل", "يتتبع أرقام الإحالات في المتن (1) (2)… ثم الأسطر التي تبدأ بالأرقام نفسها متتالية، في أي موضع من الصفحة ولو بلا خط فاصل (كما في الكتب المحوّلة بالأدوات العربية إلى Word)، ومعها الأسطر المكسورة والحواشي الملتصقة بآخر الفقرة؛ فيعزلها بخط في مكانها أو ينقلها إلى خانة الحاشية."},
                {"🧾 ترتيب وتنسيق", "كل حاشية في سطر يبدأ بـ (1)، وتُضم الأسطر المكسورة إلى حاشيتها، وتُوحَّد الإحالات في المتن: [1] و¹ ← (1)."},
                {"🗑 حذف الحواشي", "يحذف خانة الحاشية، ومعها (إن اخترت) ما يُتعرَّف عليه من حواشٍ داخل المتن، وأرقام الإحالات."}};
        for (int i = 0; i < modes.length; i++) {
            final int k = i;
            boolean on = i == mode;
            LinearLayout c = newLin();
            c.setOrientation(LinearLayout.VERTICAL);
            c.setPadding(dp(14), dp(10), dp(14), dp(10));
            c.setBackground(roundBoxW(on ? soft : card, on ? accent : neutralBorder, 14, on ? 2 : 1));
            c.addView(text(modes[i][0] + (on ? "  ✓" : ""), 15, on ? onSoft : text, true));
            TextView d = text(modes[i][1], 12.5f, muted, false);
            d.setLineSpacing(dp(2), 1f);
            c.addView(d, withTop(matchWrap(), 3));
            c.setOnClickListener(v -> { prefs.edit().putInt("ft_mode", k).apply(); footPreview.clear(); footSummary = ""; footSamples.clear(); refreshKeepingScroll(); });
            contentContainer.addView(c, withBottom(matchWrap(), 8));
        }
        if (mode == 2) {
            addSwitchRow(contentContainer, "احذف كذلك الحواشي المختلطة بالمتن (بالتعرّف الآلي)", prefs.getBoolean("ft_del_body", true), on -> { prefs.edit().putBoolean("ft_del_body", on).apply(); footPreview.clear(); footSummary = ""; });
            addSwitchRow(contentContainer, "احذف أرقام الإحالات من المتن: (1) [1] ¹", prefs.getBoolean("ft_del_refs", false), on -> { prefs.edit().putBoolean("ft_del_refs", on).apply(); footPreview.clear(); footSummary = ""; });
        }
        if (mode == 0) {
            contentContainer.addView(labelSmall("أين تذهب الحواشي المكتشفة؟"));
            contentContainer.addView(segmented(new String[]{"إلى خانة الحاشية", "تُعزل بخط في مكانها"}, prefs.getInt("ft_place", 0), i -> { prefs.edit().putInt("ft_place", i).apply(); footPreview.clear(); footSummary = ""; }), withBottom(matchWrap(), 6));
            addSwitchRow(contentContainer, "رتّب الحواشي المعزولة ونسّقها كذلك", prefs.getBoolean("ft_fmt", true), on -> { prefs.edit().putBoolean("ft_fmt", on).apply(); footPreview.clear(); footSummary = ""; });
            TextView tn = text("وعند الاستماع: الحواشي المختلطة تُتخطّى آليًّا إن فعّلت «تخطّي الحواشي المختلطة» في إعدادات القراءة الصوتية، ولو لم تعزلها.", 12, muted, false);
            tn.setPadding(dp(4), dp(2), dp(4), dp(6));
            contentContainer.addView(tn);
        }
        if (!footSummary.isEmpty()) {
            TextView sum = text(footSummary, 14, onSoft, true);
            sum.setPadding(dp(12), dp(10), dp(12), dp(10));
            sum.setBackground(roundBox(soft, soft, 12));
            contentContainer.addView(sum, withTop(withBottom(matchWrap(), 8), 10));
            for (String[] smp : footSamples) {
                LinearLayout box = newLin();
                box.setOrientation(LinearLayout.VERTICAL);
                box.setBackground(surface(12, false));
                box.setPadding(dp(12), dp(8), dp(12), dp(8));
                box.addView(text("الصفحة " + smp[0], 12, muted, true));
                box.addView(text("آخر المتن: " + smp[1], 13, text, false));
                TextView ft = text("الحاشية: " + smp[2], 13, c("#1E7B45"), false);
                box.addView(ft);
                contentContainer.addView(box, withBottom(matchWrap(), 6));
            }
        }
        actionBar.setVisibility(View.VISIBLE);
        TextView prev = button("معاينة", card, neutralBorder, text, 12, 15);
        prev.setOnClickListener(v -> previewFoot(sc));
        TextView apply = button("تطبيق" + (footPreview.isEmpty() ? "" : " (" + footPreview.size() + " صفحة)"),
                footPreview.isEmpty() ? card : solid, footPreview.isEmpty() ? neutralBorder : solid, footPreview.isEmpty() ? muted : onSolid, 12, 15);
        apply.setOnClickListener(v -> {
            if (footPreview.isEmpty()) { toast("اضغط «معاينة» أولًا"); return; }
            List<Object[]> ch = new ArrayList<>(footPreview);
            footPreview.clear(); footSummary = ""; footSamples.clear();
            runChanges(sc.book, "foot", "الحواشي", ch);
        });
        actionBar.addView(prev, weighted(46, 0, 4));
        actionBar.addView(apply, weighted(46, 4, 0));
    }

    private void previewFoot(Screen sc) {
        setBusy("⏳ معاينة الحواشي…");
        int mode = prefs.getInt("ft_mode", 0);
        boolean fmt = prefs.getBoolean("ft_fmt", true), delBody = prefs.getBoolean("ft_del_body", true), delRefs = prefs.getBoolean("ft_del_refs", false);
        int place = prefs.getInt("ft_place", 0);
        new Thread(() -> {
            List<Object[]> pages = new ArrayList<>();
            lib.forEachPage(sc.book, (pno, part, label, body, foot) -> pages.add(new Object[]{pno, body, foot, label}));
            List<Object[]> ch = new ArrayList<>();
            List<String[]> samples = new ArrayList<>();
            int found = 0;
            for (Object[] p : pages) {
                String b0 = (String) p[1], f0 = (String) p[2], b1 = b0, f1 = f0;
                if (mode == 0) {
                    com.maktabati.core.FootDetect.SplitAll s = com.maktabati.core.FootDetect.splitAll(b0, f0);
                    if (s.blocks > 0) {
                        found++;
                        if (place == 1) b1 = s.inPlace;
                        else { b1 = s.body; f1 = fmt ? com.maktabati.core.FootDetect.format(s.foot) : s.foot; }
                    }
                } else if (mode == 1) {
                    f1 = com.maktabati.core.FootDetect.format(f0);
                    b1 = com.maktabati.core.FootDetect.normalizeRefs(b0);
                } else {
                    f1 = "";
                    if (delBody) { com.maktabati.core.FootDetect.SplitAll s = com.maktabati.core.FootDetect.splitAll(b0, ""); if (s.blocks > 0) { found++; b1 = s.body; } }
                    if (delRefs) b1 = com.maktabati.core.FootDetect.removeRefs(b1);
                }
                if (!b1.equals(b0) || !f1.equals(f0)) {
                    ch.add(new Object[]{p[0], b1, f1});
                    if (samples.size() < 5) {
                        String tail = b1.length() > 90 ? "…" + b1.substring(b1.length() - 90) : b1;
                        samples.add(new String[]{String.valueOf(p[3] == null || String.valueOf(p[3]).isEmpty() ? (Integer) p[0] + 1 : p[3]), tail.replace("\n", " "), f1.isEmpty() ? "(حُذفت)" : shorten(f1.replace("\n", " ⏎ "), 160)});
                    }
                }
            }
            final int fd = found;
            runOnUiThread(() -> {
                setBusy(null);
                footPreview.clear(); footPreview.addAll(ch);
                footSamples.clear(); footSamples.addAll(samples);
                footSummary = ch.isEmpty() ? (mode == 0 ? "لم أجد حواشي مختلطة بالمتن في هذا الكتاب." : "لا شيء يتغير.")
                        : "سيتغير " + ch.size() + " صفحة" + (fd > 0 ? "، ووُجدت حواشٍ مختلطة بالمتن في " + fd + " صفحة" : "") + ". راجع الأمثلة ثم اضغط «تطبيق».";
                refreshKeepingScroll();
            });
        }).start();
    }

    private void renderClean(Screen sc) {
        LibraryDb.BookRow b = lib.book(sc.book);
        if (b == null) { goBack(); return; }
        headerTitle.setText("تنظيف الكتاب");
        TextView hint = text("«" + b.title + "»: اختر ما يُنظَّف، ثم «معاينة» لترى ما سيتغير قبل التطبيق. ويمكن التراجع بعدها.", 13.5f, muted, false);
        hint.setLineSpacing(dp(3), 1f);
        hint.setPadding(dp(4), 0, dp(4), dp(8));
        contentContainer.addView(hint);
        String[][] opts = {{"cl_ocr", "📷 كتاب محوَّل من صور (الأدوات العربية، Word أو PDF مصوَّر): تُحذف أرقام الصفحات المنفردة والأسطر التائهة (6، 127)، وتُرد الكلمة التي قفزت من سطرها إلى مكانها، وتُجمع الأسطر فقرات، ويُبنى فهرس من عناوينه (الجزء، المحور، الباب…)", "0"},
                {"cl_symbols", "الرموز الغريبة الخارجة عن السياق (□ ¬ محارف التحكم)", "1"},
                {"cl_repl", "محارف الاستبدال المكسورة (�)", "1"},
                {"cl_spaces", "المسافات والأسطر الفارغة الزائدة", "1"},
                {"cl_html", "بقايا HTML (وسوم و&nbsp;)", "1"},
                {"cl_headers", "رؤوس الصفحات المكررة وأرقام الصفحات (من PDF)", "0"},
                {"cl_links", "الروابط", "0"},
                {"cl_yt", "  ↳ مع إبقاء روابط يوتيوب", "1"},
                {"cl_tatweel", "التطويل (ـــ)", "0"},
                {"cl_emoji", "الوجوه التعبيرية (الإيموجي)", "0"},
                {"cl_spell", "✍ التصحيح الإملائي بقاموس Ayaspell: لا يمس كلمة يعرفها القاموس، ويقترح للمجهولة (أخطاء المسح، الهمزات، التاء والهاء، الملتصقة والمقطوعة)، ولا يمس الأسماء والآيات — وكل اقتراح تراجعه قبل التطبيق", "0"},
                {"cl_ai", "🧠 تدقيق السياق والنحو بالذكاء الاصطناعي (اختياري): الكلمة الساقطة، والحرف المبدل والكلمة صحيحة، والنحو — يُرسل نص الجمل إلى مزوّد الذكاء الاصطناعي الذي اخترته (مثل Google Gemini)", "0"},
                {"cl_ai_all", "  ↳ دقّق الكتاب كله (أبطأ وأكثر استهلاكًا)، وإلا فالجمل المشكوك فيها فقط", "0"},
                {"cl_reflow", "¶ ربط الأسطر المكسورة في فقرات (كلمة أو كلمتان في سطر، وسطر فارغ وسط الجملة)", "0"},
                {"cl_stray", "  ↳ الحروف والكلمات المبعثرة تُرد إلى مكانها أو تُحذف، وعلامات الترقيم المنفصلة تُلحق بما قبلها", "1"},
                {"cl_foot", "⎯ فصل الحواشي المتداخلة مع المتن (بأرقامها) إلى أسفل الصفحة", "0"},
                {"cl_quran", "﴿﴾ تدقيق الآيات بتشكيل المصحف وبين القوسين (المعلَّمة وغير المعلَّمة)، ولا يزيد على ما استشهد به", "0"},
                {"cl_quran_ref", "  ↳ مع رقم الآية [السورة: الآية]", "0"}};
        for (String[] o : opts)
            addSwitchRow(contentContainer, o[1], prefs.getBoolean(o[0], o[2].equals("1")), on -> { prefs.edit().putBoolean(o[0], on).apply(); cleanPreview.clear(); cleanSummary = ""; review.clear(); reviewBook = -1; if (on && o[0].equals("cl_ai")) { Ai.ensureDefault(prefs); toast("المزوّد الآن: " + Ai.label(prefs) + " — وتغيّره (مثل Google Gemini بمفتاحه) من إعدادات الذكاء الاصطناعي"); } });
        if (!cleanSummary.isEmpty()) {
            TextView sum = text(cleanSummary, 14, onSoft, true);
            sum.setPadding(dp(12), dp(10), dp(12), dp(10));
            sum.setBackground(roundBox(soft, soft, 12));
            contentContainer.addView(sum, withTop(withBottom(matchWrap(), 8), 10));
            if (reviewBook == sc.book && !review.isEmpty()) {
                TextView rb = button("مراجعة التغييرات: " + arNum(review.size()) + " (مقبول " + arNum(reviewCount(1)) + ")", accent, accent, onAccent, 12, 15);
                rb.setOnClickListener(v -> openReview(sc.book));
                contentContainer.addView(rb, withBottom(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(48)), 8));
            }
            if (!spellSample.isEmpty()) {
                contentContainer.addView(labelSmall("عينة التصحيحات الإملائية (الأكثر تكرارًا)"));
                LinearLayout box = newLin();
                box.setOrientation(LinearLayout.VERTICAL);
                box.setBackground(surface(12, false));
                box.setPadding(dp(12), dp(8), dp(12), dp(8));
                for (String x : spellSample) box.addView(text(x, 13.5f, text, false));
                contentContainer.addView(box, withBottom(matchWrap(), 8));
            }
            for (String[] smp : cleanSamples) {
                LinearLayout box = newLin();
                box.setOrientation(LinearLayout.VERTICAL);
                box.setBackground(surface(12, false));
                box.setPadding(dp(12), dp(8), dp(12), dp(8));
                box.addView(text("ص " + smp[0], 12, muted, true));
                TextView before = text("قبل: " + smp[1], 13, c("#B03A2E"), false);
                TextView after = text("بعد: " + smp[2], 13, c("#1E7B45"), false);
                box.addView(before);
                box.addView(after);
                contentContainer.addView(box, withBottom(matchWrap(), 6));
            }
        }
        actionBar.setVisibility(View.VISIBLE);
        TextView prev = button("معاينة", card, neutralBorder, text, 12, 15);
        prev.setOnClickListener(v -> previewClean(sc));
        int accN = reviewBook == sc.book ? reviewCount(1) : 0;
        TextView apply = button(cleanPreview.isEmpty() ? "تطبيق المقبول" : "تطبيق المقبول (" + arNum(accN) + ")",
                accN == 0 ? card : solid, accN == 0 ? neutralBorder : solid, accN == 0 ? muted : onSolid, 12, 15);
        apply.setOnClickListener(v -> {
            if (cleanPreview.isEmpty()) { toast("اضغط «معاينة» أولًا"); return; }
            if (accN == 0) { openReview(sc.book); toast("اقبل ما تريده من التغييرات أولًا"); return; }
            applyReview(sc.book);
        });
        actionBar.addView(prev, weighted(46, 0, 4));
        actionBar.addView(apply, weighted(46, 4, 0));
    }

    private final List<String> spellSample = new ArrayList<>();
    private List<Book.Toc> cleanOcrToc;

    private void previewClean(Screen sc) {
        setBusy("⏳ معاينة التنظيف…");
        com.maktabati.core.Cleaner.Options o = cleanOptions();
        final boolean aiOn = prefs.getBoolean("cl_ai", false) && !prefs.getString("ai_url", "").isEmpty(), aiAll = prefs.getBoolean("cl_ai_all", false);
        new Thread(() -> {
            List<String> bodies = new ArrayList<>();
            List<Object[]> pages = new ArrayList<>();
            lib.forEachPage(sc.book, (pno, part, label, body, foot) -> { bodies.add(body); pages.add(new Object[]{pno, body == null ? "" : body, foot == null ? "" : foot, label}); });
            java.util.Set<String> rep = o.headers ? com.maktabati.core.Cleaner.repeatedEdges(bodies) : null;
            com.maktabati.core.Speller sp = null;
            boolean spellOn = prefs.getBoolean("cl_spell", false);
            if (spellOn || aiOn) { runOnUiThread(() -> setBusy("⏳ تحميل القاموس…")); ensureDict(); }
            if (spellOn) { sp = new com.maktabati.core.Speller(); for (Object[] p : pages) { sp.learn((String) p[1]); sp.learn((String) p[2]); } }
            List<Object[]> ch = new ArrayList<>();
            long removed = 0;
            boolean ocrOn = prefs.getBoolean("cl_ocr", false);
            boolean reflow = !ocrOn && prefs.getBoolean("cl_reflow", false), footSplit = prefs.getBoolean("cl_foot", false), qOn = prefs.getBoolean("cl_quran", false);
            com.maktabati.core.OcrFix.Stats ost = new com.maktabati.core.OcrFix.Stats();
            List<String> ocrBodies = null;
            List<Book.Toc> ocrToc = null;
            runOnUiThread(() -> setBusy("⏳ معاينة التنظيف…"));
            if (ocrOn) {
                ocrBodies = new ArrayList<>();
                com.maktabati.core.OcrFix.fixAll(bodies, new com.maktabati.core.OcrFix.Options(), ost, ocrBodies);
                ocrToc = com.maktabati.core.OcrFix.autoToc(ocrBodies);
            }
            com.maktabati.core.TextFix.Options to = new com.maktabati.core.TextFix.Options();
            to.clean = false; to.reflow = reflow; to.stray = reflow && prefs.getBoolean("cl_stray", true); to.punct = to.stray;
            com.maktabati.core.TextFix.Stats tst = new com.maktabati.core.TextFix.Stats();
            com.maktabati.core.QuranFix.Options qo = new com.maktabati.core.QuranFix.Options();
            qo.ref = prefs.getBoolean("cl_quran_ref", false);
            com.maktabati.core.QuranCheck qc = qOn ? quran() : null;
            int[] qs = new int[3]; int notes = 0;
            List<String> b1s = new ArrayList<>(), f1s = new ArrayList<>();
            boolean[] moved = new boolean[pages.size()];
            for (int pi = 0; pi < pages.size(); pi++) {
                Object[] p = pages.get(pi);
                String b0 = (String) p[1], f0 = (String) p[2];
                String b1 = com.maktabati.core.Cleaner.clean(ocrBodies != null ? ocrBodies.get(pi) : b0, o, rep), f1 = com.maktabati.core.Cleaner.clean(f0, o, null);
                if (footSplit) { com.maktabati.core.FootDetect.SplitAll sa = com.maktabati.core.FootDetect.splitAll(b1, f1); if (sa.blocks > 0) { notes += sa.blocks; b1 = sa.body; f1 = com.maktabati.core.FootDetect.format(sa.foot); moved[pi] = true; } }
                if (reflow) { b1 = com.maktabati.core.TextFix.reflow(b1, to, tst); f1 = com.maktabati.core.TextFix.reflowFoot(f1, tst); }
                if (qc != null) { com.maktabati.core.QuranFix.Result qr = com.maktabati.core.QuranFix.apply(qc, b1, qo); b1 = qr.text; qs[0] += qr.found; qs[1] += qr.changed; qs[2] += qr.unmarked; }
                if (sp != null) { b1 = com.maktabati.core.Speller.punct(sp.correct(b1)); f1 = com.maktabati.core.Speller.punct(sp.correct(f1)); }
                b1s.add(b1); f1s.add(f1);
            }
            // السياق والنحو بالذكاء الاصطناعي: اقتراحات تُطبَّق على النص بعد التنظيف ثم تظهر في المراجعة
            Map<Integer, List<String[]>> ai = new HashMap<>();
            String[] aiMsg = {"", null};
            if (aiOn) ai = aiProof(b1s, aiAll, aiMsg);
            List<com.maktabati.core.Review.Change> rv = new ArrayList<>();
            Map<Integer, String[]> orig = new HashMap<>();
            int aiCount = 0;
            for (int pi = 0; pi < pages.size(); pi++) {
                Object[] p = pages.get(pi);
                int pno = (Integer) p[0];
                String b0 = (String) p[1], f0 = (String) p[2], b1 = b1s.get(pi), f1 = f1s.get(pi);
                List<String[]> sug = ai.get(pi);
                if (sug != null) for (String[] x : sug) if (b1.contains(x[0])) { b1 = b1.replace(x[0], x[1]); aiCount++; }
                if (b1.equals(b0) && f1.equals(f0)) continue;
                orig.put(pno, new String[]{b0, f0});
                ch.add(new Object[]{pno, b1, f1});
                removed += b0.length() + f0.length() - b1.length() - f1.length();
                java.util.Set<String> pairs = sp != null ? sp.pairs : null;
                List<com.maktabati.core.Review.Change> cb = com.maktabati.core.Review.changes(pno, false, b0, b1, pairs, moved[pi], com.maktabati.core.Review.FOOT);
                List<com.maktabati.core.Review.Change> cf = com.maktabati.core.Review.changes(pno, true, f0, f1, pairs, moved[pi], com.maktabati.core.Review.FOOT);
                if (moved[pi]) { for (com.maktabati.core.Review.Change c : cb) c.link = pno * 10 + 7; for (com.maktabati.core.Review.Change c : cf) c.link = pno * 10 + 7; }
                if (sug != null) for (com.maktabati.core.Review.Change c : cb) for (String[] x : sug)
                    if (x[0].contains(c.oldText.trim()) && x[1].contains(c.replacement().trim()) && !com.maktabati.core.Review.SPELL.equals(c.type)) { c.type = com.maktabati.core.Review.CONTEXT; c.reason = "الذكاء الاصطناعي: " + x[2]; break; }
                rv.addAll(cb); rv.addAll(cf);
            }
            final List<Book.Toc> fToc = ocrToc;
            if (fToc != null && !fToc.isEmpty()) {
                com.maktabati.core.Review.Change t = new com.maktabati.core.Review.Change();
                t.page = -1; t.type = com.maktabati.core.Review.TOC; t.oldText = "الفهرس الحالي"; t.newText = "فهرس جديد من " + arNum(fToc.size()) + " عنوانًا";
                rv.add(t);
            }
            final long rm = removed;
            final int aiN = aiCount;
            final String extra = (ocrOn ? "\nالمحوَّل من صور: " + arNum(ost.pageNums) + " رقم صفحة منفردًا، " + arNum(ost.noise) + " سطرًا تائهًا، " + arNum(ost.placed) + " كلمة قافزة، " + arNum(ost.joined) + " سطرًا في فقرته"
                    + (fToc != null && !fToc.isEmpty() ? "، وفهرس جديد من " + arNum(fToc.size()) + " عنوانًا." : ".") : "") + (reflow ? "\nالفقرات: " + arNum(tst.joined) + " سطرًا وُصل، " + arNum(tst.stray) + " مبعثرًا، " + arNum(tst.punct) + " علامة ترقيم منفصلة، " + arNum(tst.symbols) + " رمزًا." : "")
                    + (footSplit ? "\nالحواشي المتداخلة: " + arNum(notes) + " كتلة." : "") + (qc != null ? "\nالآيات: " + arNum(qs[0]) + " وُجدت، " + arNum(qs[2]) + " بلا قوسين، وستتغير " + arNum(qs[1]) + "." : qOn ? "\nنص المصحف غير موجود في هذه النسخة." : "")
                    + (spellOn ? (com.maktabati.core.Speller.dict == null ? "\nتعذّر تحميل القاموس، فاقتُصر على الأخطاء الشائعة." : "\nالإملاء بقاموس Ayaspell: " + arNum(sp.changes.size()) + " نوعًا من التصحيح.") : "")
                    + (aiOn ? "\nالسياق والنحو (" + Ai.label(prefs) + "): " + arNum(aiN) + " اقتراحًا." + (aiMsg[1] != null ? " " + aiMsg[1] : "") : "");
            runOnUiThread(() -> {
                setBusy(null);
                spellSample.clear();
                cleanPreview.clear(); cleanPreview.addAll(ch);
                cleanOcrToc = fToc;
                cleanSamples.clear();
                review.clear(); review.addAll(rv);
                reviewOrig.clear(); reviewOrig.putAll(orig);
                reviewBook = sc.book; reviewFilter = ""; reviewState = ""; reviewShown = 60; reviewOpen.clear();
                restoreReview(sc.book);
                cleanSummary = ch.isEmpty() ? "الكتاب نظيف بهذه الخيارات: لا شيء يتغير." : "التغييرات المقترحة: " + arNum(rv.size()) + " في " + arNum(ch.size()) + " صفحة (ويُحذف نحو " + arNum((int) Math.max(0, rm)) + " حرفًا)."
                        + (rep != null && !rep.isEmpty() ? "\nرؤوس مكررة وُجدت: " + rep.size() : "") + extra + "\n\nلا يُطبَّق شيء حتى تراجعه: اضغط «مراجعة التغييرات».";
                refreshKeepingScroll();
                if (!rv.isEmpty()) openReview(sc.book);
            });
        }).start();
    }

    // ------------------------------------------------------------------ مراجعة التغييرات: قبول أو رفض كل تغيير قبل التطبيق
    private static final int REVIEW = 37;
    private final List<com.maktabati.core.Review.Change> review = new ArrayList<>();
    private final Map<Integer, String[]> reviewOrig = new HashMap<>();   // صفحة ← {المتن، الحاشية} كما هما الآن
    private long reviewBook = -1;
    private String reviewFilter = "", reviewState = "";
    private int reviewShown = 60;
    private final Set<String> reviewOpen = new HashSet<>();
    private static volatile boolean dictLoading;

    /** قاموس Ayaspell للمصحح، وكلمات المستخدم والتصحيحات التي رفضها */
    private void ensureDict() {
        com.maktabati.core.Speller.known.clear();
        com.maktabati.core.Speller.known.addAll(prefs.getStringSet("spell_known", new HashSet<>()));
        com.maktabati.core.Speller.rejected.clear();
        com.maktabati.core.Speller.rejected.addAll(prefs.getStringSet("spell_rejected", new HashSet<>()));
        if (com.maktabati.core.Speller.dict != null || dictLoading) return;
        dictLoading = true;
        try (InputStream a = getAssets().open("dict/ar.aff.gz"); InputStream d = getAssets().open("dict/ar.dic.gz")) {
            com.maktabati.core.Speller.dict = com.maktabati.core.HunspellLite.load(new java.util.zip.GZIPInputStream(a), new java.util.zip.GZIPInputStream(d));
        } catch (Throwable e) { com.maktabati.core.Speller.dict = null; }
        finally { dictLoading = false; }
    }

    private static String rvKey(com.maktabati.core.Review.Change c) { return c.page + "|" + (c.foot ? 1 : 0) + "|" + c.start + "|" + c.oldText + "→" + c.newText; }

    private java.io.File reviewFile(long book) { return new java.io.File(getFilesDir(), "review_" + book + ".json"); }

    /** تُحفظ القرارات للعودة إليها */
    private void saveReview() {
        if (reviewBook < 0) return;
        try {
            org.json.JSONObject o = new org.json.JSONObject();
            for (com.maktabati.core.Review.Change c : review)
                if (c.state != 0 || c.edited != null) o.put(rvKey(c), new org.json.JSONArray().put(c.state).put(c.edited == null ? "" : c.edited));
            try (java.io.FileOutputStream f = new java.io.FileOutputStream(reviewFile(reviewBook))) { f.write(o.toString().getBytes(StandardCharsets.UTF_8)); }
        } catch (Exception ignored) { }
    }

    private void restoreReview(long book) {
        java.io.File f = reviewFile(book);
        if (!f.exists()) return;
        try {
            org.json.JSONObject o;
            try (java.io.FileInputStream in = new java.io.FileInputStream(f)) { o = new org.json.JSONObject(new String(Mcp.readAll(in), StandardCharsets.UTF_8)); }
            for (com.maktabati.core.Review.Change c : review) {
                org.json.JSONArray a = o.optJSONArray(rvKey(c));
                if (a == null) continue;
                c.state = a.optInt(0);
                String e = a.optString(1, "");
                if (!e.isEmpty()) c.edited = e;
            }
        } catch (Throwable ignored) { }
    }

    private int reviewCount(int state) { int n = 0; for (com.maktabati.core.Review.Change c : review) if (c.state == state) n++; return n; }

    private void setState(com.maktabati.core.Review.Change c, int st) {
        c.state = st;
        if (c.link >= 0) for (com.maktabati.core.Review.Change x : review) if (x.link == c.link && x.page == c.page) x.state = st;
    }

    private void openReview(long book) {
        Screen s = new Screen(REVIEW);
        s.book = book;
        navigate(s);
    }

    private CharSequence diffLine(com.maktabati.core.Review.Change c) {
        SpannableStringBuilder sb = new SpannableStringBuilder();
        sb.append(c.ctxBefore.isEmpty() ? "" : "…" + c.ctxBefore);
        String o = c.oldText.replace("\n", " ↵ ");
        String n = c.replacement().replace("\n", " ↵ ");
        if (com.maktabati.core.Review.LINES.equals(c.type) || com.maktabati.core.Review.PUNCT.equals(c.type)) {
            if (o.trim().isEmpty()) o = o.replace(" ", "·");
            if (n.trim().isEmpty()) n = n.isEmpty() ? "∅" : n.replace(" ", "·");
        }
        if (!o.isEmpty()) {
            int s = sb.length(); sb.append(o);
            sb.setSpan(new android.text.style.StrikethroughSpan(), s, sb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            sb.setSpan(new ForegroundColorSpan(c("#B03A2E")), s, sb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            sb.setSpan(new BackgroundColorSpan(c("#33B03A2E")), s, sb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        if (!n.isEmpty()) {
            int s = sb.length(); sb.append(n);
            sb.setSpan(new ForegroundColorSpan(c("#1E7B45")), s, sb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            sb.setSpan(new StyleSpan(android.graphics.Typeface.BOLD), s, sb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            sb.setSpan(new BackgroundColorSpan(c("#331E7B45")), s, sb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        sb.append(c.ctxAfter.isEmpty() ? "" : c.ctxAfter + "…");
        return sb;
    }

    private static String rvShort(String s, int n) { s = s.replace("\n", " ↵ ").trim(); return s.length() > n ? s.substring(0, n) + "…" : s; }

    private void renderReview(Screen sc) {
        LibraryDb.BookRow b = lib.book(sc.book);
        if (b == null || reviewBook != sc.book) { goBack(); return; }
        headerTitle.setText("مراجعة التغييرات");
        TextView hint = text("كل تغيير اقترحه التنظيف والتصحيح ظاهر هنا. لا يُطبَّق إلا ما تقبله، ويمكن التراجع بعد التطبيق. "
                + "التغييرات المتماثلة مجموعة معًا: اقبلها أو ارفضها كلها، أو افتح «المواضع» لتقرر في كل موضع.", 13, muted, false);
        hint.setLineSpacing(dp(3), 1f);
        hint.setPadding(dp(4), 0, dp(4), dp(8));
        contentContainer.addView(hint);
        int acc = reviewCount(1), rej = reviewCount(2), und = reviewCount(0);
        TextView st = text("المجموع " + arNum(review.size()) + " — مقبول " + arNum(acc) + " • مرفوض " + arNum(rej) + " • لم يُقرَّر " + arNum(und), 14, onSoft, true);
        st.setPadding(dp(12), dp(8), dp(12), dp(8));
        st.setBackground(roundBox(soft, soft, 12));
        contentContainer.addView(st, withBottom(matchWrap(), 8));
        // تصفية بالنوع
        Map<String, Integer> types = new LinkedHashMap<>();
        for (com.maktabati.core.Review.Change c : review) types.merge(c.type, 1, Integer::sum);
        HorizontalScrollView hs = new HorizontalScrollView(this);
        hs.setHorizontalScrollBarEnabled(false);
        LinearLayout chips = newLin();
        chips.setOrientation(LinearLayout.HORIZONTAL); chips.setBaselineAligned(false);
        List<String[]> opts = new ArrayList<>();
        opts.add(new String[]{"", "الكل " + arNum(review.size())});
        for (Map.Entry<String, Integer> e : types.entrySet()) opts.add(new String[]{e.getKey(), e.getKey() + " " + arNum(e.getValue())});
        for (String[] o : opts) {
            boolean on = reviewFilter.equals(o[0]);
            TextView t = button(o[1], on ? accent : card, on ? accent : neutralBorder, on ? onAccent : text, 16, 13);
            t.setPadding(dp(12), 0, dp(12), 0);
            t.setOnClickListener(v -> { reviewFilter = o[0]; reviewShown = 60; refreshKeepingScroll(); });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(36));
            lp.setMarginEnd(dp(6));
            chips.addView(t, lp);
        }
        hs.addView(chips);
        contentContainer.addView(hs, withBottom(matchWrap(), 6));
        // تصفية بالقرار
        LinearLayout sr = newLin();
        sr.setOrientation(LinearLayout.HORIZONTAL); sr.setBaselineAligned(false);
        String[][] sts = {{"", "كل القرارات"}, {"0", "لم يُقرَّر"}, {"1", "المقبول"}, {"2", "المرفوض"}};
        for (String[] o : sts) {
            boolean on = reviewState.equals(o[0]);
            TextView t = button(o[1], on ? soft : card, on ? accent : neutralBorder, on ? onSoft : text, 14, 12.5f);
            t.setOnClickListener(v -> { reviewState = o[0]; reviewShown = 60; refreshKeepingScroll(); });
            sr.addView(t, weighted(34, 2, 2));
        }
        contentContainer.addView(sr, withBottom(matchWrap(), 6));
        // المعروض بعد التصفية، مجموعًا بالتغيير نفسه
        LinkedHashMap<String, List<com.maktabati.core.Review.Change>> groups = new LinkedHashMap<>();
        for (com.maktabati.core.Review.Change c : review) {
            if (!reviewFilter.isEmpty() && !reviewFilter.equals(c.type)) continue;
            if (!reviewState.isEmpty() && c.state != Integer.parseInt(reviewState)) continue;
            String k = com.maktabati.core.Review.LINES.equals(c.type) ? c.type : c.key();
            groups.computeIfAbsent(k, x -> new ArrayList<>()).add(c);
        }
        List<com.maktabati.core.Review.Change> shownAll = new ArrayList<>();
        for (List<com.maktabati.core.Review.Change> g : groups.values()) shownAll.addAll(g);
        LinearLayout bulk = newLin();
        bulk.setOrientation(LinearLayout.HORIZONTAL); bulk.setBaselineAligned(false);
        TextView ba = button("✓ قبول كل المعروض (" + arNum(shownAll.size()) + ")", card, c("#1E7B45"), c("#1E7B45"), 12, 13);
        ba.setOnClickListener(v -> { for (com.maktabati.core.Review.Change c : shownAll) setState(c, 1); saveReview(); refreshKeepingScroll(); });
        TextView br = button("✗ رفض كل المعروض", card, c("#B03A2E"), c("#B03A2E"), 12, 13);
        br.setOnClickListener(v -> { for (com.maktabati.core.Review.Change c : shownAll) setState(c, 2); saveReview(); refreshKeepingScroll(); });
        bulk.addView(ba, weighted(40, 0, 3));
        bulk.addView(br, weighted(40, 3, 0));
        contentContainer.addView(bulk, withBottom(matchWrap(), 10));
        if (groups.isEmpty()) contentContainer.addView(text("لا تغييرات بهذه التصفية.", 14, muted, false));
        int shown = 0;
        for (Map.Entry<String, List<com.maktabati.core.Review.Change>> e : groups.entrySet()) {
            if (shown++ >= reviewShown) break;
            List<com.maktabati.core.Review.Change> g = e.getValue();
            com.maktabati.core.Review.Change f = g.get(0);
            LinearLayout box = newLin();
            box.setOrientation(LinearLayout.VERTICAL);
            box.setBackground(surface(12, false));
            box.setPadding(dp(12), dp(8), dp(12), dp(8));
            int a1 = 0, r1 = 0;
            for (com.maktabati.core.Review.Change c : g) { if (c.state == 1) a1++; else if (c.state == 2) r1++; }
            String head = com.maktabati.core.Review.LINES.equals(f.type) ? "دمج الأسطر وتسوية الفراغات" : "«" + rvShort(f.oldText, 40) + "» ← «" + rvShort(f.replacement(), 40) + "»";
            if (f.oldText.trim().isEmpty() && !com.maktabati.core.Review.LINES.equals(f.type)) head = "إضافة «" + rvShort(f.replacement(), 60) + "»";
            if (f.replacement().trim().isEmpty() && !com.maktabati.core.Review.LINES.equals(f.type)) head = "حذف «" + rvShort(f.oldText, 60) + "»";
            if (f.page < 0) head = f.oldText + " ← " + f.newText;
            TextView ht = text(f.type + " • " + head, 14, text, true);
            box.addView(ht);
            TextView sub = text(arNum(g.size()) + (g.size() == 1 ? " موضع" : " مواضع") + (f.page >= 0 && g.size() == 1 ? " — ص " + arNum(f.page + 1) : "") + "   ✓ " + arNum(a1) + "   ✗ " + arNum(r1) + (f.reason.isEmpty() ? "" : "\n" + f.reason), 12.5f, muted, false);
            box.addView(sub);
            if (g.size() == 1 && f.page >= 0) { TextView dl = text("", 15, text, false); dl.setText(diffLine(f)); dl.setPadding(0, dp(4), 0, dp(2)); dl.setLineSpacing(dp(3), 1f); box.addView(dl); }
            LinearLayout row = newLin();
            row.setOrientation(LinearLayout.HORIZONTAL); row.setBaselineAligned(false);
            TextView ok = button(g.size() > 1 ? "✓ قبول الكل" : "✓ قبول", a1 == g.size() ? c("#1E7B45") : card, c("#1E7B45"), a1 == g.size() ? Color.WHITE : c("#1E7B45"), 10, 13);
            ok.setOnClickListener(v -> { for (com.maktabati.core.Review.Change c : g) setState(c, 1); saveReview(); refreshKeepingScroll(); });
            TextView no = button(g.size() > 1 ? "✗ رفض الكل" : "✗ رفض", r1 == g.size() ? c("#B03A2E") : card, c("#B03A2E"), r1 == g.size() ? Color.WHITE : c("#B03A2E"), 10, 13);
            no.setOnClickListener(v -> { for (com.maktabati.core.Review.Change c : g) setState(c, 2); saveReview(); refreshKeepingScroll(); });
            row.addView(ok, weighted(38, 0, 3));
            row.addView(no, weighted(38, 3, 3));
            if (f.page >= 0 && !com.maktabati.core.Review.LINES.equals(f.type) && f.link < 0) {
                TextView ed = button("✎", card, neutralBorder, text, 10, 14);
                ed.setOnClickListener(v -> inputDialog("تعديل الاقتراح", "النص الصحيح", f.replacement(), s -> { for (com.maktabati.core.Review.Change c : g) { c.edited = s; c.state = 1; } saveReview(); refreshKeepingScroll(); }));
                row.addView(ed, new LinearLayout.LayoutParams(dp(44), dp(38)));
            }
            if (g.size() == 1 && f.page >= 0) {
                TextView op = button("📄", card, neutralBorder, text, 10, 14);
                op.setOnClickListener(v -> { saveReview(); openBook(sc.book, f.page, f.oldText.trim().isEmpty() ? null : f.oldText.trim()); });
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(44), dp(38)); lp.setMarginStart(dp(3));
                row.addView(op, lp);
            }
            box.addView(row, withTop(matchWrap(), 6));
            if (com.maktabati.core.Review.SPELL.equals(f.type) && !f.oldText.trim().contains(" ")) {
                TextView kw = button("الكلمة صحيحة: أضفها إلى «كلمات أعرفها»", card, neutralBorder, text, 10, 12.5f);
                kw.setOnClickListener(v -> {
                    Set<String> s = new HashSet<>(prefs.getStringSet("spell_known", new HashSet<>()));
                    s.add(f.oldText.trim());
                    prefs.edit().putStringSet("spell_known", s).apply();
                    com.maktabati.core.Speller.known.add(f.oldText.trim());
                    for (com.maktabati.core.Review.Change c : g) c.state = 2;
                    saveReview(); toast("أُضيفت «" + f.oldText.trim() + "» إلى كلماتك، فلن يُقترح لها تصحيح");
                    refreshKeepingScroll();
                });
                box.addView(kw, withTop(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(36)), 4));
            }
            if (g.size() > 1) {
                boolean open = reviewOpen.contains(e.getKey());
                TextView more = text(open ? "▲ إخفاء المواضع" : "▼ المواضع (" + arNum(g.size()) + ")", 13.5f, accent, true);
                more.setPadding(0, dp(8), 0, dp(2));
                more.setOnClickListener(v -> { if (open) reviewOpen.remove(e.getKey()); else reviewOpen.add(e.getKey()); refreshKeepingScroll(); });
                box.addView(more);
                if (open) {
                    int k = 0;
                    for (com.maktabati.core.Review.Change c : g) {
                        if (k++ >= 150) { box.addView(text("… يظهر أول ١٥٠ موضعًا", 12.5f, muted, false)); break; }
                        LinearLayout r = newLin();
                        r.setOrientation(LinearLayout.VERTICAL);
                        r.setPadding(0, dp(6), 0, dp(6));
                        TextView pl = text("ص " + arNum(c.page + 1) + (c.foot ? " (الحاشية)" : "") + (c.state == 1 ? "   ✓ مقبول" : c.state == 2 ? "   ✗ مرفوض" : ""), 12, c.state == 1 ? c("#1E7B45") : c.state == 2 ? c("#B03A2E") : muted, true);
                        r.addView(pl);
                        TextView dl = text("", 14.5f, text, false); dl.setText(diffLine(c));
                        dl.setLineSpacing(dp(3), 1f);
                        r.addView(dl);
                        LinearLayout rr = newLin();
                        rr.setOrientation(LinearLayout.HORIZONTAL); rr.setBaselineAligned(false);
                        TextView o1 = button("✓", c.state == 1 ? c("#1E7B45") : card, c("#1E7B45"), c.state == 1 ? Color.WHITE : c("#1E7B45"), 10, 14);
                        o1.setOnClickListener(v -> { setState(c, 1); saveReview(); refreshKeepingScroll(); });
                        TextView x1 = button("✗", c.state == 2 ? c("#B03A2E") : card, c("#B03A2E"), c.state == 2 ? Color.WHITE : c("#B03A2E"), 10, 14);
                        x1.setOnClickListener(v -> { setState(c, 2); saveReview(); refreshKeepingScroll(); });
                        TextView p1 = button("📄", card, neutralBorder, text, 10, 14);
                        p1.setOnClickListener(v -> { saveReview(); openBook(sc.book, c.page, c.oldText.trim().isEmpty() ? null : c.oldText.trim()); });
                        rr.addView(o1, weighted(34, 0, 3)); rr.addView(x1, weighted(34, 3, 3)); rr.addView(p1, weighted(34, 3, 0));
                        r.addView(rr, withTop(matchWrap(), 4));
                        box.addView(r, matchWrap());
                        box.addView(divider(), new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, dp(1))));
                    }
                }
            }
            contentContainer.addView(box, withBottom(matchWrap(), 8));
        }
        if (groups.size() > reviewShown) {
            TextView m = button("المزيد (" + arNum(groups.size() - reviewShown) + " مجموعة)", card, neutralBorder, text, 12, 14);
            m.setOnClickListener(v -> { reviewShown += 60; refreshKeepingScroll(); });
            contentContainer.addView(m, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(44)));
        }
        actionBar.setVisibility(View.VISIBLE);
        TextView back = button("حفظ المراجعة", card, neutralBorder, text, 12, 15);
        back.setOnClickListener(v -> { saveReview(); toast("حُفظت المراجعة؛ تعود إليها من «تنظيف الكتاب»"); goBack(); });
        TextView apply = button("تطبيق المقبول (" + arNum(acc) + ")", acc > 0 ? solid : card, acc > 0 ? solid : neutralBorder, acc > 0 ? onSolid : muted, 12, 15);
        apply.setOnClickListener(v -> applyReview(sc.book));
        actionBar.addView(back, weighted(46, 0, 4));
        actionBar.addView(apply, weighted(46, 4, 0));
    }

    /** يُبنى نص كل صفحة من أصلها بالتغييرات المقبولة وحدها، ثم يُحفظ مع إمكان التراجع */
    private void applyReview(long book) {
        int acc = reviewCount(1);
        if (acc == 0) { toast("لم تقبل شيئًا بعد: اقبل التغييرات التي تريدها أولًا"); return; }
        Map<Integer, List<com.maktabati.core.Review.Change>> byPage = new java.util.TreeMap<>();
        boolean tocOk = false;
        Set<String> rej = new HashSet<>(prefs.getStringSet("spell_rejected", new HashSet<>()));
        for (com.maktabati.core.Review.Change c : review) {
            if (c.state == 2 && com.maktabati.core.Review.SPELL.equals(c.type)) rej.add(c.oldText.trim() + "\u0001" + c.newText.trim());
            if (c.state != 1) continue;
            if (c.page < 0) { tocOk = true; continue; }
            byPage.computeIfAbsent(c.page, k -> new ArrayList<>()).add(c);
        }
        prefs.edit().putStringSet("spell_rejected", rej).apply();
        List<Object[]> ch = new ArrayList<>();
        for (Map.Entry<Integer, List<com.maktabati.core.Review.Change>> e : byPage.entrySet()) {
            String[] o = reviewOrig.get(e.getKey());
            if (o == null) continue;
            List<com.maktabati.core.Review.Change> bb = new ArrayList<>(), ff = new ArrayList<>();
            for (com.maktabati.core.Review.Change c : e.getValue()) (c.foot ? ff : bb).add(c);
            String nb = com.maktabati.core.Review.apply(o[0], bb), nf = com.maktabati.core.Review.apply(o[1], ff);
            if (!nb.equals(o[0]) || !nf.equals(o[1])) ch.add(new Object[]{e.getKey(), nb, nf});
        }
        if (tocOk && cleanOcrToc != null && !cleanOcrToc.isEmpty()) { lib.replaceToc(book, cleanOcrToc, "auto"); cleanOcrToc = null; }
        reviewFile(book).delete();
        review.clear(); reviewOrig.clear(); cleanPreview.clear(); cleanSummary = ""; cleanSamples.clear();
        reviewBook = -1;
        if (ch.isEmpty()) { toast(tocOk ? "اعتُمد الفهرس الجديد ✓" : "لا تغيير في النص"); goBack(); return; }
        goBack();
        runChanges(book, "clean", "تنظيف الكتاب ومراجعته", ch);
    }

    // ------------------------------------------------------------------ تدقيق السياق والنحو بالذكاء الاصطناعي (اختياري)
    private static final String AI_PROOF = "أنت مدقق لغوي عربي لنص كتاب استُخرج بالتعرف الآلي على الصور. "
            + "صحّح فقط الأخطاء الواضحة: الإملاء، والنحو، والكلمة الساقطة التي يقتضيها السياق، والكلمتين الملتصقتين، والحرف الذي أبدله المسح. "
            + "لا تُعِد صياغة شيء، ولا تغيّر الصحيح، ولا الأسماء، ولا الآيات والأحاديث، ولا الأسلوب. "
            + "أعد JSON فقط بلا أي كلام آخر: مصفوفة [{\"before\":\"...\",\"after\":\"...\",\"reason\":\"...\"}] "
            + "حيث before مقطع حرفي من النص كما ورد تمامًا (من ثلاث إلى ثماني كلمات حول الخطأ)، وafter المقطع نفسه بعد التصحيح، وreason سبب قصير. "
            + "إن لم تجد خطأ فأعد [].";

    /** يرسل الجمل المشكوك فيها (أو الكتاب كله) ويُرجع اقتراحات لكل صفحة: {قبل، بعد، السبب} */
    private Map<Integer, List<String[]>> aiProof(List<String> bodies, boolean all, String[] progress) {
        Map<Integer, List<String[]>> out = new HashMap<>();
        List<int[]> refs = new ArrayList<>();
        List<String> sents = new ArrayList<>();
        Pattern sp = Pattern.compile("[^.!؟?\\n]+[.!؟?]?");
        Pattern w = Pattern.compile("[\\u0621-\\u064A]+");
        for (int i = 0; i < bodies.size(); i++) {
            Matcher m = sp.matcher(bodies.get(i));
            while (m.find()) {
                String s = m.group().trim();
                if (s.split("\\s+").length < 4) continue;
                boolean sus = all;
                if (!sus) {
                    Matcher mw = w.matcher(Arabic.stripDiacritics(s));
                    while (mw.find()) if (!com.maktabati.core.Speller.ok(mw.group())) { sus = true; break; }
                }
                if (sus) { sents.add(s.length() > 400 ? s.substring(0, 400) : s); refs.add(new int[]{i}); }
            }
        }
        int per = 18, reqs = 0, maxReq = all ? 120 : 60;
        for (int k = 0; k < sents.size() && reqs < maxReq; k += per, reqs++) {
            StringBuilder u = new StringBuilder("النص:\n");
            for (int j = k; j < Math.min(sents.size(), k + per); j++) u.append(sents.get(j)).append("\n");
            progress[0] = "⏳ تدقيق السياق والنحو: " + arNum(Math.min(sents.size(), k + per)) + " من " + arNum(sents.size()) + " جملة";
            runOnUiThread(() -> setBusy(progress[0]));
            try {
                String r = Ai.chat(prefs, AI_PROOF, u.toString(), 1500);
                int a = r.indexOf('['), z = r.lastIndexOf(']');
                if (a < 0 || z <= a) continue;
                org.json.JSONArray arr = new org.json.JSONArray(r.substring(a, z + 1));
                for (int q = 0; q < arr.length(); q++) {
                    org.json.JSONObject o = arr.optJSONObject(q);
                    if (o == null) continue;
                    String bf = o.optString("before").trim(), af = o.optString("after").trim();
                    if (bf.isEmpty() || af.isEmpty() || bf.equals(af) || bf.length() > 200) continue;
                    // يُقبل الاقتراح فقط إن طابق «قبل» نص الصفحة حرفيًا
                    for (int j = k; j < Math.min(sents.size(), k + per); j++) {
                        if (!sents.get(j).contains(bf)) continue;
                        int pg = refs.get(j)[0];
                        if (bodies.get(pg).contains(bf)) { out.computeIfAbsent(pg, x -> new ArrayList<>()).add(new String[]{bf, af, o.optString("reason")}); break; }
                    }
                }
            } catch (Exception e) { progress[1] = e.getMessage(); if (String.valueOf(e.getMessage()).contains("المفتاح")) break; }
        }
        if (sents.size() > per * maxReq) progress[1] = "دُقق أول " + arNum(per * maxReq) + " جملة من " + arNum(sents.size()) + "؛ أعد المعاينة بعد التطبيق لتكمل";
        return out;
    }

    // ------------------------------------------------------------------ فرز الكتاب: الآيات مع مصحف تنزيل، والاقتباسات مع كتب المكتبة
    private com.maktabati.core.QuranCheck quran;
    private final List<Object[]> checkItems = new ArrayList<>(); // {نوع، Finding أو null، صفحة، النص، الاقتراح، المرجع، تفصيل}
    private final Set<String> checkIgnored = new HashSet<>();
    private String checkSummary = "";
    private long checkBook = -1;

    private com.maktabati.core.QuranCheck quran() {
        if (quran != null) return quran;
        try (InputStream in = getAssets().open("quran-simple.txt")) { quran = com.maktabati.core.QuranCheck.load(in); }
        catch (Exception e) { quran = null; }
        return quran;
    }

    private void openCheck(long book) {
        Screen s = new Screen(CHECK);
        s.book = book;
        if (checkBook != book) { checkItems.clear(); checkSummary = ""; checkIgnored.clear(); }
        navigate(s);
        if (checkItems.isEmpty() && checkSummary.isEmpty()) runCheck(s);
    }

    private static String plainQuran(String s) {
        StringBuilder b = new StringBuilder();
        String t = Arabic.stripDiacritics(s);
        for (int i = 0; i < t.length(); i++) { char c = t.charAt(i); if (c < 'ۖ' || c > 'ۭ') b.append(c); }
        return b.toString().replaceAll("\\s{2,}", " ").trim();
    }

    private void runCheck(Screen sc) {
        setBusy("⏳ فرز الكتاب: مطابقة الآيات والاقتباسات…");
        checkBook = sc.book;
        new Thread(() -> {
            com.maktabati.core.QuranCheck q = quran();
            List<Object[]> items = new ArrayList<>();
            int[] stats = {0, 0, 0}; // آيات مطابقة، آيات مقترح تصحيحها، اقتباسات وُجدت في كتب أخرى
            List<Object[]> quotes = new ArrayList<>();
            lib.forEachPage(sc.book, (pno, part, label, body, foot) -> {
                if (q != null) {
                    for (int f = 0; f < 2; f++) {
                        for (com.maktabati.core.QuranCheck.Finding fd : q.check(f == 0 ? body : foot, pno, f == 1)) {
                            if (fd.exact) { stats[0]++; continue; }
                            stats[1]++;
                            String sug = Arabic.stripDiacritics(fd.found).equals(fd.found) ? plainQuran(fd.suggestion) : fd.suggestion;
                            items.add(new Object[]{"آية", fd, pno, fd.found, sug, fd.ref, f == 1 ? "حاشية" : "متن"});
                        }
                        // آيات أو أجزاء آيات وردت بلا قوسين: تُقترح كما وردت بعدد كلماتها نفسه
                        if (prefs.getBoolean("quran_unmarked", true))
                            for (com.maktabati.core.QuranCheck.Unmarked u : q.findUnmarked(f == 0 ? body : foot, prefs.getInt("quran_min", 4))) {
                                stats[1]++;
                                String sug = Arabic.stripDiacritics(u.found).equals(u.found) && !prefs.getBoolean("quran_tashkil", true) ? plainQuran(u.suggestion) : u.suggestion;
                                items.add(new Object[]{"آية+", null, pno, u.found, sug, u.ref, f == 1 ? "حاشية" : "متن"});
                            }
                    }
                }
                if (quotes.size() < 150) {
                    Matcher m = HADITH.matcher(body);
                    while (m.find() && quotes.size() < 150) {
                        String in = m.group().substring(1, m.group().length() - 1).trim();
                        if (in.split("\\s+").length >= 5) quotes.add(new Object[]{pno, in});
                    }
                }
            });
            // الاقتباسات: هل وردت في كتب أخرى من مكتبتك؟
            for (Object[] qt : quotes) {
                String in = (String) qt[1];
                String[] w = Arabic.ftsForm(in).trim().split("\\s+");
                if (w.length < 5) continue;
                StringBuilder ph = new StringBuilder("\"");
                for (int i = 0; i < Math.min(8, w.length); i++) ph.append(i > 0 ? " " : "").append(w[i]);
                ph.append("\"");
                try {
                    List<long[]> hits = lib.search(ph.toString(), null, 20);
                    String where = null;
                    for (long[] h : hits) {
                        LibraryDb.BookRow hb = lib.book(h[1]);
                        if (hb == null || hb.id == sc.book) continue;
                        where = "ورد في «" + hb.title + "» ص " + (h[2] + 1);
                        items.add(new Object[]{"اقتباس", null, qt[0], in, where, "", h[1] + ":" + h[2]});
                        stats[2]++;
                        break;
                    }
                } catch (Exception ignored) { }
            }
            runOnUiThread(() -> {
                setBusy(null);
                checkItems.clear();
                checkItems.addAll(items);
                checkSummary = (q == null ? "نص المصحف غير موجود في هذه النسخة، ففُحصت الاقتباسات وحدها.\n"
                        : "الآيات: " + stats[0] + " مطابقة لمصحف تنزيل، و" + stats[1] + " مقترح تصحيحها.\n")
                        + "الاقتباسات «…» التي وُجدت في كتب أخرى من مكتبتك: " + stats[2] + ".";
                if (current.type == CHECK) refreshKeepingScroll();
            });
        }).start();
    }

    private void renderCheck(Screen sc) {
        LibraryDb.BookRow b = lib.book(sc.book);
        if (b == null) { goBack(); return; }
        headerTitle.setText("فرز الكتاب");
        TextView sum = text(checkSummary.isEmpty() ? "⏳ جارٍ الفرز…" : checkSummary, 13.5f, onSoft, true);
        sum.setLineSpacing(dp(3), 1f);
        sum.setPadding(dp(12), dp(10), dp(12), dp(10));
        sum.setBackground(roundBox(soft, soft, 12));
        contentContainer.addView(sum, withBottom(matchWrap(), 8));
        TextView attr = text("نص القرآن الكريم من مشروع تنزيل tanzil.net (منقول كما هو دون تغيير).", 11.5f, muted, false);
        attr.setPadding(dp(4), 0, dp(4), dp(8));
        attr.setOnClickListener(v -> { try { startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("https://tanzil.net"))); } catch (Exception ignored) { } });
        contentContainer.addView(attr);
        addSwitchRow(contentContainer, "إضافة اسم السورة ورقم الآية بعد الآية عند الاعتماد", prefs.getBoolean("add_ref", false), on -> prefs.edit().putBoolean("add_ref", on).apply());
        addSwitchRow(contentContainer, "التعرّف على الآيات وأجزائها الواردة بلا قوسين ﴿﴾", prefs.getBoolean("quran_unmarked", true), on -> { prefs.edit().putBoolean("quran_unmarked", on).apply(); runCheck(sc); });
        addSwitchRow(contentContainer, "نص المصحف بتشكيله (وإلا بلا تشكيل كما في الكتاب)", prefs.getBoolean("quran_tashkil", true), on -> { prefs.edit().putBoolean("quran_tashkil", on).apply(); runCheck(sc); });
        TextView qn = text("الآية تُعتمد بكلماتها التي استشهد بها المؤلف فقط: نصف الآية يبقى نصف آية، بلا زيادة ولا نقص. وأقل عدد كلمات تُعدّ استشهادًا بلا قوسين: " + prefs.getInt("quran_min", 4) + " (اضغط للتغيير).", 12, muted, false);
        qn.setLineSpacing(dp(2), 1f);
        qn.setPadding(dp(4), dp(2), dp(4), dp(8));
        qn.setOnClickListener(v -> { int n = prefs.getInt("quran_min", 4); n = n >= 7 ? 3 : n + 1; prefs.edit().putInt("quran_min", n).apply(); runCheck(sc); refreshKeepingScroll(); });
        contentContainer.addView(qn);
        int shown = 0;
        for (int i = 0; i < checkItems.size(); i++) {
            Object[] it = checkItems.get(i);
            String key = it[0] + "|" + it[2] + "|" + it[3];
            if (checkIgnored.contains(key)) continue;
            shown++;
            if (shown > 200) break;
            final int idx = i;
            boolean aya = "آية".equals(it[0]) || "آية+".equals(it[0]);
            boolean plus = "آية+".equals(it[0]);
            LinearLayout box = newLin();
            box.setOrientation(LinearLayout.VERTICAL);
            box.setBackground(surface(12, false));
            box.setPadding(dp(12), dp(10), dp(12), dp(10));
            TextView head = text((plus ? "آية بلا قوسين" : aya ? "آية" : "اقتباس") + "  •  ص " + ((Integer) it[2] + 1) + (aya ? "  •  " + it[6] : ""), 12, aya ? thAccentSafe() : muted, true);
            box.addView(head);
            TextView found = text((aya ? "في الكتاب: ﴿" : "«") + it[3] + (aya ? "﴾" : "»"), 14.5f, aya ? c("#B03A2E") : text, false);
            if (readingFace != null) found.setTypeface(readingFace);
            box.addView(found);
            TextView sug = text(aya ? "المصحف: ﴿" + it[4] + "﴾ " + it[5] : String.valueOf(it[4]), 14.5f, c("#1E7B45"), aya);
            if (readingFace != null && aya) sug.setTypeface(readingFace, Typeface.BOLD);
            box.addView(sug);
            LinearLayout row = newLin();
            row.setOrientation(LinearLayout.HORIZONTAL); row.setBaselineAligned(false);
            if (aya) {
                TextView ok = button("اعتماد", solid, solid, onSolid, 10, 13.5f);
                ok.setOnClickListener(v -> acceptAyat(sc.book, java.util.Collections.singletonList(idx)));
                row.addView(ok, weighted(38, 0, 3));
            }
            TextView ign = button("تجاهل", card, neutralBorder, text, 10, 13.5f);
            ign.setOnClickListener(v -> { checkIgnored.add(key); refreshKeepingScroll(); });
            TextView open = button("فتح الصفحة", card, neutralBorder, text, 10, 13.5f);
            open.setOnClickListener(v -> {
                if (aya) openBook(sc.book, (Integer) it[2], "");
                else { String[] p = ((String) it[6]).split(":"); openBook(Long.parseLong(p[0]), Integer.parseInt(p[1]), ""); }
            });
            row.addView(ign, weighted(38, aya ? 3 : 0, 3));
            row.addView(open, weighted(38, 3, 0));
            box.addView(row, withTop(matchWrap(), 6));
            contentContainer.addView(box, withBottom(matchWrap(), 8));
        }
        if (shown == 0 && !checkSummary.isEmpty()) contentContainer.addView(text("لا شيء يحتاج إلى مراجعة ✓", 15, muted, false));
        actionBar.setVisibility(View.VISIBLE);
        TextView all = button("اعتماد كل الآيات", solid, solid, onSolid, 12, 14);
        all.setOnClickListener(v -> {
            List<Integer> idx = new ArrayList<>();
            for (int i = 0; i < checkItems.size(); i++) {
                Object[] it = checkItems.get(i);
                if (("آية".equals(it[0]) || "آية+".equals(it[0])) && !checkIgnored.contains(it[0] + "|" + it[2] + "|" + it[3])) idx.add(i);
            }
            if (idx.isEmpty()) { toast("لا آيات للاعتماد"); return; }
            confirmDelete("اعتماد كل الآيات", "سيُستبدل نص " + idx.size() + " آية بنص المصحف. يمكن التراجع بعدها.", "اعتماد", () -> acceptAyat(sc.book, idx));
        });
        TextView again = button("إعادة الفرز", card, neutralBorder, text, 12, 14);
        again.setOnClickListener(v -> { checkItems.clear(); checkSummary = ""; refreshKeepingScroll(); runCheck(sc); });
        actionBar.addView(all, weighted(46, 0, 4));
        actionBar.addView(again, weighted(46, 4, 0));
    }

    /** أدوات الكتاب (الإصدار الثاني) في قائمة واحدة */
    private void bookTools(long id, int pno) {
        List<String> l = new ArrayList<>();
        List<Runnable> a = new ArrayList<>();
        l.add("✎ تحرير الصفحة " + (pno + 1)); a.add(() -> editPage(id, pno));
        l.add("🔁 بحث واستبدال في الكتاب"); a.add(() -> replaceDialog(id));
        l.add("☰ إعادة الفهرسة (اقتراح فهارس)"); a.add(() -> startReindex(id));
        l.add("✎ تحرير الفهرس"); a.add(() -> editToc(id));
        l.add("🧹 تنظيف الكتاب بخيارات ومعاينة"); a.add(() -> openClean(id));
        l.add("📝 الحواشي: تعرّف آلي وعزل وترتيب وحذف"); a.add(() -> openFoot(id));
        l.add("📖 فرز الكتاب: الآيات والاقتباسات"); a.add(() -> openCheck(id));
        l.add("✍ التشكيل عبر «الأدوات العربية» (يبقى الأصل)"); a.add(() -> tashkeel(id));
        l.add("↶ تراجع عن آخر تعديل"); a.add(() -> undoDialog(id));
        showSheet("أدوات الكتاب", l, a);
    }

    private int thAccentSafe() { return golden() ? thAccent() : accentStroke(); }

    /** يستبدل الآيات المختارة في نص الصفحات ويحفظ دفعة واحدة قابلة للتراجع */
    private void acceptAyat(long book, List<Integer> idx) {
        Map<Integer, String[]> pages = new HashMap<>(); // صفحة → {متن، حاشية}
        boolean addRef = prefs.getBoolean("add_ref", false);
        List<Object[]> done = new ArrayList<>();
        for (int i : idx) {
            Object[] it = checkItems.get(i);
            int pno = (Integer) it[2];
            String[] pg = pages.get(pno);
            if (pg == null) { Book.Page p = lib.page(book, pno); pg = new String[]{p.body, p.foot}; pages.put(pno, pg); }
            boolean foot = "حاشية".equals(it[6]);
            String src = foot ? pg[1] : pg[0];
            String found = (String) it[3], sug = (String) it[4];
            int at = src.indexOf(found);
            if (at < 0) continue;
            boolean unmarked = "آية+".equals(it[0]);
            String rep = unmarked ? "﴿" + sug + "﴾" : sug;
            int close = at + found.length();
            String after = src.substring(close);
            String closing = !unmarked && (after.startsWith("﴾") || after.startsWith("}")) ? after.substring(0, 1) : "";
            String tail = closing.isEmpty() ? after : after.substring(1);
            String ref = addRef && !tail.trim().startsWith("[") ? " " + it[5] : "";
            String out = src.substring(0, at) + rep + closing + ref + tail;
            if (foot) pg[1] = out; else pg[0] = out;
            done.add(it);
        }
        List<Object[]> ch = new ArrayList<>();
        for (Map.Entry<Integer, String[]> e : pages.entrySet()) ch.add(new Object[]{e.getKey(), e.getValue()[0], e.getValue()[1]});
        checkItems.removeAll(done);
        if (ch.isEmpty()) { toast("لم أجد النص في الصفحة (ربما تغيّر)"); return; }
        runChanges(book, "quran", "اعتماد " + done.size() + " آية", ch);
    }

    // ======================================================================
    // الإصدار الثالث: مقالاتي، الروابط، أدوات arabi.tools، تفريغات يوتيوب
    // ======================================================================
    // ======================================================================
    // مصادر الكتب: الجامع (عبر خادمه المفتوح)، ثم مستودع الشاملة القديمة وصفحات هنداوي
    // ======================================================================
    private static final int SOURCES = 22, AJ3 = 23, TAHQIQ = 24, RECENT = 27;

    /** «متابعة القراءة»: آخر الكتب المقروءة، كل واحد يُفتح على آخر صفحة قُرئت */
    private void renderRecent() {
        headerTitle.setText("متابعة القراءة");
        List<LibraryDb.BookRow> rs = lib.recent(40);
        if (rs.isEmpty()) { contentContainer.addView(text("لم تقرأ كتابًا بعد.", 14, muted, false)); return; }
        for (LibraryDb.BookRow r : rs) {
            LinearLayout cd = cardBox();
            TextView t = titleText(r.title, 15.5f);
            t.setMaxLines(2);
            t.setEllipsize(TextUtils.TruncateAt.END);
            cd.addView(t);
            int pct = r.pages > 0 ? (int) Math.round(100.0 * (r.lastPg + 1) / r.pages) : 0;
            cd.addView(text((r.author == null || r.author.isEmpty() ? "" : r.author + "  •  ") + "الصفحة " + (r.lastPg + 1) + " من " + r.pages + "  •  " + pct + "%", 13, muted, false), withTop(matchWrap(), 3));
            android.widget.ProgressBar pb = new android.widget.ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
            pb.setMax(100);
            pb.setProgress(pct);
            cd.addView(pb, withTop(matchWrap(), 4));
            cd.setOnClickListener(v -> openBook(r.id, -1, ""));
            contentContainer.addView(cd);
        }
    }
    private String aj3Q = "";
    private final List<JSONObject> aj3Items = new ArrayList<>();
    private int aj3Next = 1;
    private boolean aj3Loading;
    private String aj3Err;
    private long aj3Cat = -1, aj3Lib = -1;
    private String aj3CatName = "", aj3LibName = "";

    private void renderSources() {
        headerTitle.setText("مصادر الكتب");
        TextView hint = text("كتب مجانية تبحث فيها وتستوردها من داخل التطبيق إلى القسم الذي تختاره، دون أن تخرج إلى المتصفح.", 13.5f, muted, false);
        hint.setLineSpacing(dp(3), 1f);
        hint.setPadding(dp(4), 0, dp(4), dp(12));
        contentContainer.addView(hint);
        contentContainer.addView(sectionLabel("كتب نصية"));
        sourceCard("المكتبة الشاملة (الرسمية) وتراث", "أكثر من ٨٥٠٠ كتاب من shamela.ws، وهي نفسها في تراث بأرقامها: بحث باسم الكتاب أو المؤلف، وتصفية بالأقسام، ويُستورد الكتاب كاملًا بأجزائه وصفحاته المطابقة للمطبوع وفهرسه.", "books", true,
                () -> openTrd("", -1));
        sourceCard("الشاملة الذهبية", "نحو ٣٥ ألف كتاب بصيغة EPUB: بحث باسم الكتاب أو باسم المؤلف، وتصفية بالأقسام، واستيراد مباشر بفهرسه إلى القسم الذي تختاره.", "books", true,
                () -> { navigate(new Screen(GS)); if (gsItems.isEmpty() && gsCat < 0 && gsQ.isEmpty()) gsPickCategory(); });
        sourceCard("الجامع", "كتب المكتبة الشاملة الوقفية والمكتبة الوقفية ومكتبة المسجد النبوي. نص الكتاب مربوط بنسخته المصوّرة صفحة بصفحة. بلا حساب.",
                "books", true, () -> { Screen s = new Screen(AJ3); navigate(s); if (aj3Items.isEmpty()) aj3Load(true); });
        sourceCard("صفحات (هنداوي)", "كتب مؤسسة هنداوي المجانية المصرّح بتحميلها: تصفح بالأقسام وبحث، وتُستورد EPUB بفهرسها.", "file", true, () -> { navigate(new Screen(SAF)); if (safItems.isEmpty()) safLoad(true); });
        webSearchCard("البحث في نصوص كتب هنداوي", "اكتب أي جملة فتظهر صفحات كتب هنداوي التي وردت فيها (بحث Google محصور في موقع هنداوي، يُفتح داخل التطبيق). افتح الكتاب ثم نزّله EPUB فيُعرض عليك استيراده.",
                "https://www.hindawi.org/books/", "https://www.google.com/search?q=site%3Ahindawi.org%2Fbooks+%22{q}%22", "جملة من نص الكتاب");
        sourceCard("جامع الكتب الإسلامية", "نحو ٢٩ ألف كتاب (ketabonline): بحث باسم الكتاب أو المؤلف وتصفية بالأقسام، وقراءة الكتاب هنا، واستيراده كاملًا بأجزائه وصفحاته وفهرسه.", "books", true,
                () -> openXs(XS_KETAB, null, 0, null));
        sourceCard("البحث الخارجي", "البحث في نصوص الشاملة وتراث والجامع وأرشيف الإنترنت من واجهة التطبيق، والنتائج تظهر هنا.", "search", true, () -> navigate(new Screen(EXT)));
        contentContainer.addView(sectionLabel("مكتبات شيعية"));
        sourceCard("مكتبة مدرسة الفقاهة", "آلاف الكتب نصًّا: بحث داخل التطبيق في نصوص كل الكتب، وكل نتيجة تفتح صفحتها، مع فهرس المؤلفين.", "books", true,
                () -> navigate(new Screen(ESH)));
        sourceCard("مكتبة أهل البيت (الإصدار الرابع)", "مكتبة ضخمة من كل المذاهب: مطالعة وبحث في النصوص (من المتصفح الداخلي). تُفتح داخل التطبيق بلا إعلانات، وما تنزّله يُعرض عليك استيراده.", "books", true,
                () -> openWebSource("https://ablibrary.net/", "مكتبة أهل البيت — ما تنزّله يُستورد إلى مكتبتي"));
        webSearchCard("البحث في نصوص مكتبة أهل البيت", "اكتب جملة فتظهر صفحات الكتب التي وردت فيها (بحث Google محصور في موقع المكتبة، يُفتح داخل التطبيق)، وما تنزّله يُعرض عليك استيراده.",
                "https://ablibrary.net/", "https://www.google.com/search?q=site%3Aablibrary.net+%22{q}%22", "جملة من نص الكتاب");
        sourceCard("مكنز محيط", "مكتبة لتراث أهل البيت. تُفتح داخل التطبيق.", "books", true,
                () -> openWebSource("https://moheet-ablibrary.net/books/", "مكنز محيط — ما تنزّله يُستورد إلى مكتبتي"));
        contentContainer.addView(sectionLabel("الكتب المصوّرة (PDF)"));
        sourceCard("أرشيف الإنترنت", "ملايين الكتب المصوّرة: بحث بالعنوان والمؤلف والموضوع أو داخل النصوص، بالعربية أو الألمانية، والمصوّر يُعرض هنا، والنص المستخرج يُستورد مربوطًا بالمصوّر، أو PDF.",
                "cloud", true, () -> navigate(new Screen(IA)));
    }

    /** بطاقة موقع فيها خانة بحث من واجهة التطبيق: النتائج تُفتح في المتصفح الداخلي، وما يُنزَّل يُستورد */
    private void webSearchCard(String name, String desc, String home, String searchPrefix, String hint) {
        LinearLayout c = cardBox();
        TextView t = titleText(name, 17);
        t.setText(withIcon("books", name));
        c.addView(t);
        TextView d = text(desc, 13, muted, false);
        d.setLineSpacing(dp(3), 1f);
        c.addView(d, withTop(matchWrap(), 4));
        LinearLayout sr = newLin();
        sr.setOrientation(LinearLayout.HORIZONTAL); sr.setBaselineAligned(false);
        EditText q = dialogInput(hint, "");
        q.setSingleLine(true);
        q.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH);
        TextView go = button("بحث", solid, solid, onSolid, 12, 14.5f);
        Runnable doSearch = () -> {
            String s = q.getText().toString().trim();
            hideKeyboard();
            String u = home;
            if (!s.isEmpty()) {
                try { String e = java.net.URLEncoder.encode(s, "UTF-8").replace("+", "%20"); u = searchPrefix.contains("{q}") ? searchPrefix.replace("{q}", e) : searchPrefix + e; } catch (Exception ignored) { }
            }
            openWebSource(u, name + " — ما تنزّله يُستورد إلى مكتبتي");
        };
        go.setOnClickListener(v -> doSearch.run());
        q.setOnEditorActionListener((v, a, e) -> { doSearch.run(); return true; });
        sr.addView(q, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        LinearLayout.LayoutParams gl = new LinearLayout.LayoutParams(dp(84), dp(46));
        gl.setMarginStart(dp(6));
        sr.addView(go, gl);
        c.addView(sr, withTop(matchWrap(), 8));
        TextView open = text("فتح الموقع ←", 13.5f, ink, true);
        open.setPadding(dp(4), dp(8), dp(4), 0);
        open.setOnClickListener(v -> openWebSource(home, name + " — ما تنزّله يُستورد إلى مكتبتي"));
        c.addView(open);
        contentContainer.addView(c);
    }

    private void openWebSource(String url, String title) {
        Intent i = new Intent(this, ToolsActivity.class);
        i.putExtra("url", url);
        i.putExtra("title", title);
        try { startActivity(i); } catch (Exception e) { toast("تعذّر الفتح: " + e.getMessage()); }
    }

    private void sourceCard(String name, String desc, String icon, boolean on, Runnable act) {
        LinearLayout c = cardBox();
        TextView t = titleText(name, 17);
        t.setText(withIcon(icon, name));
        c.addView(t);
        TextView d = text(desc, 13, muted, false);
        d.setLineSpacing(dp(3), 1f);
        c.addView(d, withTop(matchWrap(), 4));
        if (on) c.setOnClickListener(v -> act.run()); else c.setAlpha(0.55f);
        contentContainer.addView(c);
    }

    private void renderAj3() {
        headerTitle.setText("الجامع");
        LinearLayout sr = newLin();
        sr.setOrientation(LinearLayout.HORIZONTAL); sr.setBaselineAligned(false);
        EditText q = dialogInput("اسم الكتاب أو المؤلف", aj3Q);
        q.setSingleLine(true);
        q.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH);
        TextView go = button("بحث", solid, solid, onSolid, 12, 14.5f);
        Runnable doSearch = () -> { aj3Q = q.getText().toString().trim(); hideKeyboard(); aj3Load(true); };
        go.setOnClickListener(v -> doSearch.run());
        q.setOnEditorActionListener((v, a, e) -> { doSearch.run(); return true; });
        sr.addView(q, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        LinearLayout.LayoutParams gl = new LinearLayout.LayoutParams(dp(84), dp(46));
        gl.setMarginStart(dp(6));
        sr.addView(go, gl);
        contentContainer.addView(sr, withBottom(matchWrap(), 8));
        LinearLayout fr = newLin();
        fr.setOrientation(LinearLayout.HORIZONTAL); fr.setBaselineAligned(false);
        TextView cat = button("القسم: " + (aj3Cat < 0 ? "الكل" : shorten(aj3CatName, 16)) + " ▾", card, neutralBorder, text, 10, 13);
        cat.setOnClickListener(v -> aj3PickCategory(""));
        TextView lb = button("المكتبة: " + (aj3Lib < 0 ? "الكل" : shorten(aj3LibName, 14)) + " ▾", card, neutralBorder, text, 10, 13);
        lb.setOnClickListener(v -> aj3PickLibrary());
        fr.addView(cat, weighted(40, 0, 3));
        fr.addView(lb, weighted(40, 3, 0));
        contentContainer.addView(fr, withBottom(matchWrap(), 10));
        if (aj3Err != null) {
            TextView e = text("⚠ " + aj3Err, 13.5f, c("#B91C1C"), false);
            e.setPadding(dp(6), dp(4), dp(6), dp(8));
            contentContainer.addView(e);
        }
        for (JSONObject b : aj3Items) {
            LinearLayout c = cardBox();
            c.addView(titleText(b.optString("title"), 15.5f));
            JSONObject au = b.optJSONObject("author"), lbj = b.optJSONObject("library"), ct = b.optJSONObject("category");
            String d = (au == null ? "" : au.optString("name")) + "\n"
                    + (ct == null ? "" : ct.optString("name")) + (lbj == null ? "" : "  •  " + lbj.optString("name"))
                    + "\n" + arNum(b.optInt("pages_count")) + " صفحة" + (b.optInt("volumes") > 1 ? "  •  " + arNum(b.optInt("volumes")) + " مجلدات" : "")
                    + (aj3Have(b.optLong("id")) ? "  •  ✓ عندك" : "");
            TextView dt = text(d.trim(), 13, muted, false);
            dt.setLineSpacing(dp(3), 1f);
            c.addView(dt, withTop(matchWrap(), 3));
            final long id = b.optLong("id");
            c.setOnClickListener(v -> aj3Book(id));
            contentContainer.addView(c);
        }
        if (aj3Loading) {
            TextView l = text("⏳ جارٍ التحميل من الجامع…", 14, muted, false);
            l.setGravity(Gravity.CENTER);
            l.setPadding(0, dp(16), 0, dp(16));
            contentContainer.addView(l);
        } else if (aj3Next > 1) {
            TextView more = button("المزيد", card, neutralBorder, text, 12, 14.5f);
            more.setOnClickListener(v -> aj3Load(false));
            contentContainer.addView(more, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(46)));
        } else if (aj3Items.isEmpty() && aj3Err == null) {
            TextView e = text("لا نتائج. جرّب كلمة أقصر من العنوان.", 14, muted, false);
            e.setGravity(Gravity.CENTER);
            e.setPadding(0, dp(20), 0, 0);
            contentContainer.addView(e);
        }
    }

    private boolean aj3Have(long id) {
        return lib.hasSource("aljam3:" + id + ":");
    }

    private void aj3Load(boolean reset) {
        if (aj3Loading) return;
        if (reset) { aj3Items.clear(); aj3Next = 1; }
        if (aj3Next < 1) return;
        aj3Loading = true;
        aj3Err = null;
        if (current.type == AJ3) refreshKeepingScroll();
        final int pg = aj3Next;
        new Thread(() -> {
            String err = null;
            List<JSONObject> got = new ArrayList<>();
            int next = 0;
            try {
                JSONObject a = new JSONObject().put("page", pg).put("per_page", 20);
                if (!aj3Q.isEmpty()) a.put("q", aj3Q);
                if (aj3Cat > 0) a.put("category_id", aj3Cat);
                if (aj3Lib > 0) a.put("library_id", aj3Lib);
                JSONObject r = Mcp.call(Mcp.ALJAM3, "list_books", a);
                JSONArray arr = r.optJSONArray("books");
                if (arr != null) for (int i = 0; i < arr.length(); i++) got.add(arr.getJSONObject(i));
                JSONObject p = r.optJSONObject("pagination");
                next = p == null || p.isNull("next_page") ? 0 : p.optInt("next_page");
            } catch (Exception e) { err = netError(e); }
            final String fe = err; final int fn = next;
            runOnUiThread(() -> {
                aj3Loading = false;
                aj3Err = fe;
                aj3Items.addAll(got);
                aj3Next = fe == null ? fn : aj3Next;
                if (current.type == AJ3) refreshKeepingScroll();
            });
        }).start();
    }

    private String netError(Exception e) {
        String m = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
        if (e instanceof java.net.UnknownHostException || e instanceof java.net.ConnectException) return "لا اتصال بالإنترنت";
        if (e instanceof java.net.SocketTimeoutException) return "تأخر الخادم في الجواب، أعد المحاولة";
        return m;
    }

    private void aj3PickCategory(String q) {
        busyDialog("جارٍ جلب الأقسام…", () -> {
            List<JSONObject> cats = new ArrayList<>();
            for (int p = 1; p <= 8; p++) {
                JSONObject a = new JSONObject().put("page", p).put("per_page", 20);
                if (!q.isEmpty()) a.put("q", q);
                JSONObject r = Mcp.call(Mcp.ALJAM3, "list_categories", a);
                JSONArray arr = r.optJSONArray("categories");
                if (arr == null) break;
                for (int i = 0; i < arr.length(); i++) cats.add(arr.getJSONObject(i));
                JSONObject pg = r.optJSONObject("pagination");
                if (pg == null || pg.isNull("next_page")) break;
            }
            return cats;
        }, cats -> {
            List<String> l = new ArrayList<>();
            List<Runnable> a = new ArrayList<>();
            l.add("🔎 بحث عن قسم…");
            a.add(() -> inputDialog("بحث عن قسم", "مثل: الفقه، التفسير، العقيدة", "", this::aj3PickCategory));
            l.add("كل الأقسام");
            a.add(() -> { aj3Cat = -1; aj3CatName = ""; aj3Load(true); });
            for (Object o : (List<?>) cats) {
                JSONObject c = (JSONObject) o;
                l.add(c.optString("name"));
                a.add(() -> { aj3Cat = c.optLong("id"); aj3CatName = c.optString("name"); aj3Load(true); });
            }
            showSheet("أقسام الجامع", l, a);
        });
    }

    private void aj3PickLibrary() {
        busyDialog("جارٍ جلب المكتبات…", () -> {
            JSONObject r = Mcp.call(Mcp.ALJAM3, "list_libraries", new JSONObject().put("per_page", 20));
            List<JSONObject> out = new ArrayList<>();
            JSONArray arr = r.optJSONArray("libraries");
            if (arr != null) for (int i = 0; i < arr.length(); i++) out.add(arr.getJSONObject(i));
            return out;
        }, libs -> {
            List<String> l = new ArrayList<>();
            List<Runnable> a = new ArrayList<>();
            l.add("كل المكتبات");
            a.add(() -> { aj3Lib = -1; aj3LibName = ""; aj3Load(true); });
            for (Object o : (List<?>) libs) {
                JSONObject c = (JSONObject) o;
                l.add(c.optString("name"));
                a.add(() -> { aj3Lib = c.optLong("id"); aj3LibName = c.optString("name"); aj3Load(true); });
            }
            showSheet("مكتبات الجامع", l, a);
        });
    }

    private interface Work { Object run() throws Exception; }
    private interface Done { void done(Object o); }

    /** نافذة «انتظر» صغيرة لعمل قصير على الشبكة */
    private void busyDialog(String msg, Work w, Done d) {
        LinearLayout v = dialogBox(msg);
        AlertDialog dlg = new AlertDialog.Builder(this).setView(v).setCancelable(true).create();
        showDialog(dlg);
        new Thread(() -> {
            Object r = null; String err = null;
            try { r = w.run(); } catch (Exception e) { err = netError(e); }
            final Object fr = r; final String fe = err;
            runOnUiThread(() -> {
                if (!dlg.isShowing()) return;
                dlg.dismiss();
                if (fe != null) toast("تعذّر: " + fe); else d.done(fr);
            });
        }).start();
    }

    private void aj3Book(long id) {
        busyDialog("جارٍ جلب بيانات الكتاب…", () -> {
            JSONObject book = null;
            JSONArray files = new JSONArray();
            for (int p = 1; p <= 30; p++) {
                JSONObject r = Mcp.call(Mcp.ALJAM3, "get_book", new JSONObject().put("id", id).put("page", p).put("per_page", 20));
                if (book == null) book = r.optJSONObject("book");
                JSONArray f = r.optJSONArray("files");
                if (f != null) for (int i = 0; i < f.length(); i++) files.put(f.get(i));
                JSONObject pg = r.optJSONObject("pagination");
                if (pg == null || pg.isNull("next_page")) break;
            }
            if (book == null) throw new Exception("لم يرجع الخادم بيانات الكتاب");
            return new Object[]{book, files};
        }, o -> aj3BookDialog((JSONObject) ((Object[]) o)[0], (JSONArray) ((Object[]) o)[1]));
    }

    private void aj3BookDialog(JSONObject book, JSONArray files) {
        LinearLayout v = dialogBox(book.optString("title"));
        JSONObject au = book.optJSONObject("author"), lbj = book.optJSONObject("library"), ct = book.optJSONObject("category");
        TextView info = text((au == null ? "" : "المؤلف: " + au.optString("name") + "\n")
                + (ct == null ? "" : "القسم في الجامع: " + ct.optString("name") + "\n")
                + (lbj == null ? "" : "المكتبة: " + lbj.optString("name") + "\n")
                + "الصفحات: " + arNum(book.optInt("pages_count")) + "  •  الملفات: " + arNum(files.length()), 13.5f, text, false);
        info.setLineSpacing(dp(3), 1f);
        v.addView(info, withBottom(matchWrap(), 10));
        v.addView(labelSmall("الصيغة"));
        final int[] fmt = {prefs.getInt("aj3_fmt", 0)};
        String[] fl = {"نص + المصوّر", "نص فقط", "Word", "PDF"};
        TextView fhint = text("", 12.5f, muted, false);
        fhint.setLineSpacing(dp(2), 1f);
        Runnable upd = () -> fhint.setText(new String[]{
                "النص يدخل مكتبتك بترقيم صفحات المصوّر، ومن كل صفحة تفتح صورتها الأصلية لتتحقق من كلمة.",
                "النص وحده، بترقيم صفحات المصوّر.",
                "ملف Word يُستورد بتنسيقه.",
                "ملف PDF يُحفظ في هاتفك ويُفتح بقارئ PDF (لا يدخل البحث)."}[fmt[0]]);
        upd.run();
        v.addView(segmented(fl, fmt[0], i -> { fmt[0] = i; upd.run(); }), withBottom(matchWrap(), 4));
        v.addView(fhint, withBottom(matchWrap(), 10));
        String jcat = ct == null ? "" : ct.optString("name");
        final long[] target = {-2}; // -2 = حسب قسم الجامع
        TextView tc = button("القسم في مكتبتك: حسب قسم الجامع (" + shorten(jcat, 18) + ")", card, neutralBorder, text, 10, 13.5f);
        tc.setOnClickListener(x -> {
            List<String> l = new ArrayList<>();
            List<Runnable> a = new ArrayList<>();
            l.add("حسب قسم الجامع (" + jcat + ")");
            a.add(() -> { target[0] = -2; tc.setText("القسم في مكتبتك: حسب قسم الجامع (" + shorten(jcat, 18) + ")"); });
            for (LibraryDb.Cat c : lib.cats()) {
                l.add(c.name);
                a.add(() -> { target[0] = c.id; tc.setText("القسم في مكتبتك: " + c.name); });
            }
            showSheet("إلى أي قسم؟", l, a);
        });
        v.addView(tc, withBottom(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(46)), 10));
        AlertDialog dlg = new AlertDialog.Builder(this).setView(wrapScroll(v)).create();
        TextView go = button("⬇ استيراد", solid, solid, onSolid, 10, 15);
        go.setOnClickListener(x -> {
            prefs.edit().putInt("aj3_fmt", fmt[0]).apply();
            long cat = target[0];
            if (cat == -2) {
                cat = -1;
                for (LibraryDb.Cat c : lib.cats()) if (c.name.equals(jcat)) cat = c.id;
                if (cat < 0) cat = jcat.isEmpty() ? lib.pendingCat() : lib.addCat(jcat);
            }
            dlg.dismiss();
            aj3Import(book, files, fmt[0], cat);
        });
        v.addView(go, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(46)));
        showDialog(dlg);
    }

    /** التنزيل والاستيراد في الخلفية مع شريط التقدم نفسه */
    private void aj3Import(JSONObject book, JSONArray files, int fmt, long cat) {
        if (importing) { toast("انتظر حتى ينتهي الاستيراد الجاري"); return; }
        importing = true;
        importCancel = false;
        reportUnseen = false;
        importReport.clear();
        importCat = cat;
        importStart = System.currentTimeMillis();
        ImportService.start(this);
        String title = book.optString("title");
        showImportStatus("📥  الجامع: " + shorten(title, 34));
        com.maktabati.core.Importer.autoTocMode = prefs.getInt("index_mode", 0) == 2 ? 2 : 0;
        new Thread(() -> {
            android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND);
            ImportItem it = new ImportItem();
            it.file = "الجامع: " + title;
            it.title = title;
            File dir = new File(getCacheDir(), "aljam3");
            //noinspection ResultOfMethodCallIgnored
            dir.mkdirs();
            try {
                int nf = files.length();
                String head = "📥  الجامع  •  " + shorten(title, 30) + "\n";
                if (fmt == 3) { // PDF: يُحفظ في الهاتف
                    File pdir = new File(getExternalFilesDir(null), "pdf");
                    //noinspection ResultOfMethodCallIgnored
                    pdir.mkdirs();
                    File last = null;
                    for (int i = 0; i < nf && !importCancel; i++) {
                        JSONObject f = files.getJSONObject(i);
                        String u = f.getJSONObject("download_urls").optString("pdf");
                        String fname = safeName(title) + (nf > 1 ? " - " + (i + 1) : "") + ".pdf";
                        File out = new File(pdir, fname);
                        final int fi = i;
                        Mcp.download(u, out, (d, t) -> progress(head + "تنزيل PDF " + (fi + 1) + " من " + nf + "  •  " + (d >> 20) + (t > 0 ? " من " + (t >> 20) : "") + " م.ب"));
                        last = out;
                    }
                    it.fmt = "pdf";
                    it.error = null;
                    it.pages = book.optInt("pages_count");
                    final File lf = last;
                    runOnUiThread(() -> { if (lf != null) openPdf(lf); });
                    it.title = title + " (PDF محفوظ في الهاتف)";
                    it.bookId = -1;
                    addReport(it);
                } else {
                    Book b = new Book();
                    b.title = title;
                    JSONObject au = book.optJSONObject("author"), lbj = book.optJSONObject("library"), ct = book.optJSONObject("category");
                    b.author = au == null ? "" : au.optString("name");
                    b.format = fmt == 2 ? "docx" : "txt";
                    StringBuilder ids = new StringBuilder();
                    for (int i = 0; i < nf && !importCancel; i++) {
                        JSONObject f = files.getJSONObject(i);
                        if (ids.length() > 0) ids.append(',');
                        ids.append(f.optLong("id"));
                        String part = nf > 1 ? String.valueOf(i + 1) : "";
                        String u = f.getJSONObject("download_urls").optString(fmt == 2 ? "docx" : "txt");
                        File out = new File(dir, "f" + System.nanoTime() + (fmt == 2 ? ".docx" : ".txt"));
                        final int fi = i;
                        Mcp.download(u, out, (d, t) -> progress(head + "تنزيل الملف " + (fi + 1) + " من " + nf + "  •  " + (d >> 10) + " ك.ب"));
                        progress(head + "قراءة الملف " + (i + 1) + " من " + nf + "…");
                        if (fmt == 2) {
                            List<Book> got = Importer.importFile(out, out.getName(), x -> { });
                            for (Book g : got) {
                                int base = b.pages.size();
                                for (Book.Page p : g.pages) b.addPage(part, p.page, p.body, p.foot);
                                if (!"auto".equals(g.tocKind)) for (Book.Toc t : g.toc) b.toc.add(new Book.Toc(base + t.page, t.level, t.title));
                            }
                        } else {
                            String txt = new String(Mcp.readAll(new java.io.FileInputStream(out)), StandardCharsets.UTF_8);
                            PagedText.addTo(b, txt, part, f.optInt("first_page_number", 1));
                        }
                        //noinspection ResultOfMethodCallIgnored
                        out.delete();
                    }
                    if (importCancel) throw new Exception("أُوقف");
                    b.info = "المصدر: الجامع" + (lbj == null ? "" : " — " + lbj.optString("name")) + (ct == null ? "" : "\nالقسم: " + ct.optString("name"))
                            + "\n" + book.optString("url") + "\nتنبيه من الجامع: النص مستخرج آليًا من المصوّر وقد يحمل أخطاء.";
                    // aljam3:رقم_الكتاب:ملفات_المجلدات:هل_يُربط_بالمصوّر
                    b.source = "aljam3:" + book.optLong("id") + ":" + ids + ":" + (fmt == 0 ? "scan" : "");
                    Importer.finish(b);
                    it.fmt = "aljam3";
                    it.pages = b.pages.size();
                    it.toc = b.toc.size();
                    it.tocKind = b.tocKind;
                    progress(head + "الفهرسة للبحث…");
                    it.bookId = lib.insertBook(b, cat, x -> progress(head + x));
                    addReport(it);
                }
            } catch (Throwable e) {
                it.error = e instanceof Exception ? netError((Exception) e) : String.valueOf(e.getMessage());
                addReport(it);
            }
            runOnUiThread(this::importFinished);
        }).start();
    }

    private static String safeName(String s) {
        String x = s.replaceAll("[\\\\/:*?\"<>|]", " ").replaceAll("\\s+", " ").trim();
        return x.length() > 80 ? x.substring(0, 80) : x;
    }

    /** PDF يُعرض داخل التطبيق بعارض خفيف (تكبير وتقليب)، ومن قائمته يُفتح ببرنامج آخر إن شئت */
    private void openPdf(File f) {
        try {
            Intent i = new Intent(this, ScanActivity.class);
            i.putExtra(ScanActivity.EXTRA_PDF, f.getAbsolutePath());
            i.putExtra(ScanActivity.EXTRA_TITLE, f.getName().replaceAll("(?i)\\.pdf$", ""));
            startActivity(i);
        } catch (Exception e) { openPdfExternal(f); }
    }

    private void openScan(String iaId, int page, String title) {
        Intent i = new Intent(this, ScanActivity.class);
        i.putExtra(ScanActivity.EXTRA_IA, iaId);
        i.putExtra(ScanActivity.EXTRA_PAGE, page);
        i.putExtra(ScanActivity.EXTRA_TITLE, title);
        startActivity(i);
    }

    private void openPdfExternal(File f) {
        try {
            Uri u = FileProvider.getUriForFile(this, AUTHORITY, f);
            Intent i = new Intent(Intent.ACTION_VIEW).setDataAndType(u, "application/pdf").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(Intent.createChooser(i, "فتح PDF"));
        } catch (Exception e) { toast("حُفظ الملف في: " + f.getAbsolutePath()); }
    }

    /** رابط الصفحة المصوّرة في الجامع لصفحة من كتاب مستورد منه، أو null */
    private String aj3ScanUrl(LibraryDb.BookRow b, int pno) {
        if (b != null && b.src != null && b.src.startsWith("archive:") && b.src.endsWith(":scan")) {
            String id = b.src.split(":")[1];
            return "https://archive.org/details/" + id + "/page/n" + pno + "/mode/1up";
        }
        if (b == null || b.src == null || !b.src.startsWith("aljam3:")) return null;
        String[] p = b.src.split(":", -1);
        if (p.length < 3) return null;
        Book.Page pg = lib.page(b.id, pno);
        if (pg == null) return null;
        String[] ids = p[2].split(",");
        int vol = 1;
        try { if (!pg.part.isEmpty()) vol = Integer.parseInt(pg.part.trim()); } catch (Exception ignored) { }
        if (vol < 1 || vol > ids.length) vol = 1;
        String page = pg.page.replaceAll("[^0-9]", "");
        if (page.isEmpty()) page = String.valueOf(pno + 1);
        return "https://aljam3.com/ar/" + p[1] + "/" + ids[vol - 1] + "/" + page;
    }

    private void openScan(LibraryDb.BookRow b, int pno) {
        String u = aj3ScanUrl(b, pno);
        if (u == null) { toast("هذا الكتاب غير مربوط بمصوّر"); return; }
        if (b.src != null && b.src.startsWith("archive:")) { openScan(b.src.split(":")[1], pno, b.title); return; }
        Intent i = new Intent(this, WebPageActivity.class);
        i.putExtra("url", u);
        i.putExtra("title", b.title + " — ص " + lib.page(b.id, pno).page);
        startActivity(i);
    }

    // ======================================================================
    /** «الباحث المحقِّق»: واجهة الويب نفسها التي في ويندوز */
    private void openResearch(String text, String task) {
        Intent i = new Intent(this, ResearchActivity.class);
        if (text != null) i.putExtra("text", text);
        if (task != null) i.putExtra("task", task);
        startActivity(i);
    }

    // التحقيق في النقول: الشاملة ثم تراث ثم الجامع ثم غيرها، والذكاء الاصطناعي اختياري
    // ======================================================================
    private String tqText = "";
    private final List<Tahqiq.Claim> tqClaims = new ArrayList<>();
    private final List<Tahqiq.Result> tqResults = new ArrayList<>();
    private int tqStage = 0, tqFilter = -2;
    private volatile int tqDone;
    private volatile boolean tqRunning, tqStop, tqRefreshPosted;
    private java.util.concurrent.ExecutorService tqPool, tqAiPool;

    private Set<String> tqServers() {
        Set<String> d = new HashSet<>(java.util.Arrays.asList("shamela", "turath", "aljam3", "islamic", "quran", "local"));
        return new HashSet<>(prefs.getStringSet("tq_servers", d));
    }

    private void renderTahqiq() {
        headerTitle.setText("التحقيق");
        if (tqStage == 1) { renderTqClaims(); return; }
        if (tqStage == 2) { renderTqResults(); return; }
        LinearLayout hero = newLin();
        hero.setOrientation(LinearLayout.VERTICAL);
        hero.setPadding(dp(16), dp(14), dp(16), dp(14));
        hero.setBackground(rippleBox(solid, solid, 16, onSolid));
        TextView ht = titleText("التحقيق في النقول", 19);
        ht.setText(withIcon("verify", "التحقيق في النقول"));
        ht.setTextColor(onSolid);
        hero.addView(ht);
        TextView hd = text("الصق مقالًا أو كلامًا منقولًا، فتُستخرج منه الآيات والأحاديث والأقوال المنسوبة، ويُبحث عن كل واحد منها في الخوادم معًا، ويُكتب لك تقرير لكل نقل بمصدره.", 13, onSolid, false);
        hd.setAlpha(0.9f);
        hd.setLineSpacing(dp(3), 1f);
        hero.addView(hd, withTop(matchWrap(), 4));
        contentContainer.addView(hero, withBottom(matchWrap(), 12));
        TextView rsb = button("🧠 الباحث المحقِّق: بحث وتحقيق بالذكاء الاصطناعي في المكتبات", accent, accent, onAccent, 12, 14.5f);
        rsb.setOnClickListener(v -> openResearch(tqText.trim().isEmpty() ? null : tqText, null));
        contentContainer.addView(rsb, withBottom(matchWrap(), 12));

        EditText in = bigInput("الصق النص هنا…", tqText, 8);
        in.addTextChangedListener(new android.text.TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            public void onTextChanged(CharSequence s, int a, int b, int c) { }
            public void afterTextChanged(android.text.Editable e) { tqText = e.toString(); }
        });
        contentContainer.addView(in, withBottom(matchWrap(), 6));
        LinearLayout tr = newLin();
        tr.setOrientation(LinearLayout.HORIZONTAL); tr.setBaselineAligned(false);
        TextView paste = button("📋 لصق", card, neutralBorder, text, 10, 13.5f);
        paste.setOnClickListener(v -> {
            android.content.ClipboardManager cm = (android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
            CharSequence c = cm != null && cm.getPrimaryClip() != null && cm.getPrimaryClip().getItemCount() > 0 ? cm.getPrimaryClip().getItemAt(0).coerceToText(this) : null;
            if (c == null || c.length() == 0) { toast("الحافظة فارغة"); return; }
            tqText = c.toString();
            refreshKeepingScroll();
        });
        TextView clear = button("مسح", card, neutralBorder, text, 10, 13.5f);
        clear.setOnClickListener(v -> { tqText = ""; refreshKeepingScroll(); });
        tr.addView(paste, weighted(40, 0, 3));
        tr.addView(clear, weighted(40, 3, 0));
        contentContainer.addView(tr, withBottom(matchWrap(), 8));

        contentContainer.addView(sectionLabel("الخوادم"));
        Set<String> on = tqServers();
        for (Tahqiq.Server sv : Tahqiq.SERVERS) {
            LinearLayout row = newLin();
            row.setOrientation(LinearLayout.HORIZONTAL); row.setBaselineAligned(false);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(10), dp(6), dp(10), dp(6));
            row.setBackground(rippleBox(card, border, 12, ink));
            android.widget.CheckBox cb = new android.widget.CheckBox(this);
            cb.setChecked(on.contains(sv.id));
            row.addView(cb);
            LinearLayout tx = newLin();
            tx.setOrientation(LinearLayout.VERTICAL);
            tx.addView(text(sv.name, 15, text, true));
            TextView nt = text(sv.note, 12, muted, false);
            tx.addView(nt);
            row.addView(tx, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            cb.setOnCheckedChangeListener((b, c) -> {
                Set<String> s = tqServers();
                if (c) s.add(sv.id); else s.remove(sv.id);
                prefs.edit().putStringSet("tq_servers", s).apply();
            });
            row.setOnClickListener(v -> cb.toggle());
            contentContainer.addView(row, withBottom(matchWrap(), 6));
        }
        TextView key = text("مفتاح خادم الشاملة (اختياري، يرفع الحد): " + (prefs.getString("shamela_key", "").isEmpty() ? "غير موضوع" : "موضوع ✓"), 12.5f, muted, false);
        key.setPadding(dp(6), dp(2), dp(6), dp(8));
        key.setOnClickListener(v -> inputDialog("مفتاح خادم الشاملة", "المفتاح المجاني من qurangallery.com", prefs.getString("shamela_key", ""), k -> { prefs.edit().putString("shamela_key", k.trim()).apply(); refreshKeepingScroll(); }));
        contentContainer.addView(key);

        contentContainer.addView(sectionLabel("التقرير"));
        contentContainer.addView(segmented(new String[]{"مقتضب", "متوسط", "موسّع"}, prefs.getInt("tq_len", 1), i -> prefs.edit().putInt("tq_len", i).apply()), withBottom(matchWrap(), 10));

        contentContainer.addView(sectionLabel("توجيهاتي"));
        EditText ins = bigInput("أوامرك للتحقيق، مثل: اعتمد المصادر المسندة، واذكر الجزء والصفحة، وفرّق بين المكذوب والضعيف والمحرّف", prefs.getString("tq_instr", ""), 3);
        ins.addTextChangedListener(new android.text.TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            public void onTextChanged(CharSequence s, int a, int b, int c) { }
            public void afterTextChanged(android.text.Editable e) { prefs.edit().putString("tq_instr", e.toString()).apply(); }
        });
        contentContainer.addView(ins, withBottom(matchWrap(), 6));
        LinearLayout ir = newLin();
        ir.setOrientation(LinearLayout.HORIZONTAL); ir.setBaselineAligned(false);
        TextView tpl = button("📁 قوالبي", card, neutralBorder, text, 10, 13.5f);
        tpl.setOnClickListener(v -> tqTemplates());
        TextView sv = button("💾 حفظ كقالب", card, neutralBorder, text, 10, 13.5f);
        sv.setOnClickListener(v -> {
            String cur = prefs.getString("tq_instr", "").trim();
            if (cur.isEmpty()) { toast("اكتب التوجيهات أولًا"); return; }
            inputDialog("اسم القالب", "مثل: تحقيق حديثي صارم", "", n -> {
                try {
                    JSONArray a = new JSONArray(prefs.getString("tq_tpl", "[]"));
                    a.put(new JSONObject().put("name", n).put("text", cur));
                    prefs.edit().putString("tq_tpl", a.toString()).apply();
                    toast("حُفظ القالب ✓");
                } catch (Exception ignored) { }
            });
        });
        ir.addView(tpl, weighted(40, 0, 3));
        ir.addView(sv, weighted(40, 3, 0));
        contentContainer.addView(ir, withBottom(matchWrap(), 6));
        TextView insHint = text("بلا ذكاء اصطناعي يُنفَّذ من التوجيهات ما يخص البحث (الخوادم وطول التقرير). وتُقرأ التوجيهات المكتوبة بكلامك قبل كل فحص حين تشغّل الذكاء الاصطناعي.", 12, muted, false);
        insHint.setLineSpacing(dp(2), 1f);
        contentContainer.addView(insHint, withBottom(matchWrap(), 8));

        contentContainer.addView(sectionLabel("الذكاء الاصطناعي (اختياري)"));
        LinearLayout ai = cardBox();
        addSwitchRow(ai, "تشغيل الذكاء الاصطناعي في التحقيق", prefs.getBoolean("ai_on", false), b -> { prefs.edit().putBoolean("ai_on", b).apply(); if (b) Ai.ensureDefault(prefs); refreshKeepingScroll(); });
        TextView al = text(prefs.getString("ai_url", "").isEmpty() ? "شغّله فيعمل فورًا بالمزوّد المجاني بلا مفتاح، أو اختر غيره من الإعدادات" : Ai.label(prefs), 13, muted, false);
        ai.addView(al, withBottom(matchWrap(), 6));
        TextView set = button("⚙ إعدادات الذكاء الاصطناعي", card, neutralBorder, text, 10, 14);
        set.setOnClickListener(v -> aiSettings());
        ai.addView(set, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(44)));
        contentContainer.addView(ai);

        TextView go = button("استخراج النقول ←", solid, solid, onSolid, 12, 16);
        go.setOnClickListener(v -> {
            if (tqText.trim().isEmpty()) { toast("الصق النص أولًا"); return; }
            tqClaims.clear();
            tqClaims.addAll(Tahqiq.extract(tqText));
            if (tqClaims.isEmpty()) { toast("لم أجد نقولًا في النص"); return; }
            tqStage = 1;
            refresh();
        });
        contentContainer.addView(go, withTop(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(52)), 6));
        if (Ai.enabled(prefs)) {
            TextView goAi = button("استخراج الدعاوى بالذكاء الاصطناعي", card, neutralBorder, text, 12, 14.5f);
            goAi.setOnClickListener(v -> tqAiExtract());
            contentContainer.addView(goAi, withTop(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(48)), 6));
        }
    }

    private void tqTemplates() {
        try {
            JSONArray a = new JSONArray(prefs.getString("tq_tpl", "[]"));
            List<String> l = new ArrayList<>();
            List<Runnable> r = new ArrayList<>();
            String[][] builtIn = {
                    {"تحقيق حديثي", "اعتمد كتب الحديث المسندة وكتب التخريج. اذكر من أخرج الحديث ودرجته كما نقلها المصدر. فرّق بين الحديث المكذوب والضعيف والمحرّف لفظه."},
                    {"تحقيق الأقوال المنسوبة", "تحقق من نسبة كل قول إلى قائله: هل ورد في كتبه أو في كتاب نقله عنه؟ اذكر الكتاب والجزء والصفحة، وإن لم يوجد فقل: لم أجده في المصادر المتاحة."},
                    {"ردّ على مقال فيه أكاذيب", "رتّب الدعاوى من الأخطر إلى الأخف. لكل دعوى: نصها كما في المقال، ثم ما في المصادر، ثم الحكم: مكذوبة أو محرّفة أو صحيحة، مع الإحالات."}};
            for (String[] b : builtIn) { l.add("⭐ " + b[0]); r.add(() -> { prefs.edit().putString("tq_instr", b[1]).apply(); refreshKeepingScroll(); }); }
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                final int k = i;
                l.add("📄 " + o.optString("name"));
                r.add(() -> { prefs.edit().putString("tq_instr", o.optString("text")).apply(); refreshKeepingScroll(); });
            }
            if (a.length() > 0) {
                l.add("🗑 حذف قالب من قوالبي…");
                r.add(() -> {
                    List<String> dl = new ArrayList<>();
                    List<Runnable> dr = new ArrayList<>();
                    for (int i = 0; i < a.length(); i++) {
                        final int k = i;
                        dl.add(a.optJSONObject(i).optString("name"));
                        dr.add(() -> { a.remove(k); prefs.edit().putString("tq_tpl", a.toString()).apply(); toast("حُذف"); });
                    }
                    showSheet("حذف قالب", dl, dr);
                });
            }
            showSheet("قوالب التوجيهات", l, r);
        } catch (Exception ignored) { }
    }

    private void aiSettings() {
        LinearLayout v = dialogBox("الذكاء الاصطناعي");
        final int[] prov = {Math.max(0, Math.min(Ai.PROVIDERS.length - 1, prefs.getInt("ai_prov", 0)))};
        TextView pick = button("المزوّد: " + Ai.PROVIDERS[prov[0]][0] + " ▾", card, neutralBorder, text, 10, 14);
        TextView about = text(Ai.PROVIDERS[prov[0]][4], 12.5f, muted, false);
        about.setLineSpacing(dp(2), 1f);
        EditText url = dialogInput("عنوان الخادم", prefs.getString("ai_url", Ai.PROVIDERS[prov[0]][1]));
        EditText model = dialogInput("اسم النموذج", prefs.getString("ai_model", Ai.PROVIDERS[prov[0]][2]));
        EditText key = dialogInput("المفتاح (إن لزم)", prefs.getString("ai_key", ""));
        pick.setOnClickListener(x -> {
            List<String> l = new ArrayList<>();
            List<Runnable> r = new ArrayList<>();
            for (int i = 0; i < Ai.PROVIDERS.length; i++) {
                final int k = i;
                l.add(Ai.PROVIDERS[i][0]);
                r.add(() -> {
                    prov[0] = k;
                    pick.setText("المزوّد: " + Ai.PROVIDERS[k][0] + " ▾");
                    about.setText(Ai.PROVIDERS[k][4]);
                    url.setText(Ai.PROVIDERS[k][1]);
                    model.setText(Ai.PROVIDERS[k][2]);
                });
            }
            showSheet("المزوّد", l, r);
        });
        v.addView(pick, withBottom(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(44)), 4));
        v.addView(about, withBottom(matchWrap(), 8));
        v.addView(url, withBottom(matchWrap(), 6));
        v.addView(model, withBottom(matchWrap(), 6));
        v.addView(key, withBottom(matchWrap(), 10));
        AlertDialog dlg = new AlertDialog.Builder(this).setView(wrapScroll(v)).create();
        Runnable save = () -> prefs.edit().putInt("ai_prov", prov[0]).putString("ai_url", url.getText().toString().trim())
                .putString("ai_model", model.getText().toString().trim()).putString("ai_key", key.getText().toString().trim()).apply();
        TextView test = button("تجربة الاتصال", card, neutralBorder, text, 10, 14);
        test.setOnClickListener(x -> {
            save.run();
            busyDialog("أجرّب الاتصال بالنموذج…", () -> Ai.chat(prefs, "أجب بكلمة واحدة.", "قل: نعم", 10), o -> toast("✓ النموذج أجاب: " + o));
        });
        TextView ok = button("حفظ", solid, solid, onSolid, 10, 15);
        ok.setOnClickListener(x -> { save.run(); prefs.edit().putBoolean("ai_on", true).apply(); dlg.dismiss(); refreshKeepingScroll(); });
        v.addView(test, withBottom(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(44)), 6));
        v.addView(ok, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(46)));
        showDialog(dlg);
    }

    private void tqAiExtract() {
        if (tqText.trim().isEmpty()) { toast("الصق النص أولًا"); return; }
        busyDialog("الذكاء الاصطناعي يستخرج الدعاوى…", () -> Ai.chat(prefs, Ai.SYSTEM,
                "استخرج من النص التالي كل دعوى قابلة للتحقق: الآيات، والأحاديث، والأقوال المنسوبة إلى العلماء والكتب، والوقائع التاريخية، والأرقام. "
                        + "اكتب كل دعوى في سطر مستقل يبدأ بنوعها بين قوسين ثم نصها كما ورد، مثل: (حديث) إنما الأعمال بالنيات. لا تكتب شيئًا غير القائمة.\n\n" + tqText, 2500),
                o -> {
                    tqClaims.clear();
                    for (String line : String.valueOf(o).split("\n")) {
                        String l = line.replaceAll("^[\\s\\-•*\\d.]+", "").trim();
                        if (l.length() < 6) continue;
                        String kind = "دعوى";
                        java.util.regex.Matcher m = java.util.regex.Pattern.compile("^[(\\[]([^)\\]]{2,20})[)\\]]\\s*").matcher(l);
                        if (m.find()) { kind = m.group(1); l = l.substring(m.end()); }
                        tqClaims.add(new Tahqiq.Claim(l, kind));
                    }
                    if (tqClaims.isEmpty()) tqClaims.addAll(Tahqiq.extract(tqText));
                    tqStage = 1;
                    refresh();
                });
    }

    private void renderTqClaims() {
        int n = 0;
        for (Tahqiq.Claim c : tqClaims) if (c.on) n++;
        contentContainer.addView(titleText("النقول المستخرجة (" + tqClaims.size() + ")", 18), withBottom(matchWrap(), 2));
        contentContainer.addView(text("راجعها قبل البدء: أزل ما لا تريده، وعدّل النص، وأضف ما فات.", 13, muted, false), withBottom(matchWrap(), 10));
        for (int i = 0; i < tqClaims.size(); i++) {
            Tahqiq.Claim c = tqClaims.get(i);
            final int k = i;
            LinearLayout cd = cardBox();
            LinearLayout top = newLin();
            top.setOrientation(LinearLayout.HORIZONTAL); top.setBaselineAligned(false);
            top.setGravity(Gravity.CENTER_VERTICAL);
            android.widget.CheckBox cb = new android.widget.CheckBox(this);
            cb.setChecked(c.on);
            cb.setOnCheckedChangeListener((b, ch) -> c.on = ch);
            top.addView(cb);
            TextView kind = text((i + 1) + ". " + c.kind, 13, accent, true);
            top.addView(kind, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            TextView ed = text("✎", 18, ink, false);
            ed.setPadding(dp(10), dp(4), dp(10), dp(4));
            ed.setOnClickListener(v -> inputDialog("تعديل النقل", "النص", c.text, t -> { c.text = t.trim(); refreshKeepingScroll(); }));
            TextView del = text("✕", 18, ink, false);
            del.setPadding(dp(10), dp(4), dp(10), dp(4));
            del.setOnClickListener(v -> { tqClaims.remove(k); refreshKeepingScroll(); });
            top.addView(ed);
            top.addView(del);
            cd.addView(top);
            TextView t = text(c.text, 14.5f, text, false);
            t.setLineSpacing(dp(3), 1f);
            cd.addView(t);
            contentContainer.addView(cd);
        }
        LinearLayout r = newLin();
        r.setOrientation(LinearLayout.HORIZONTAL); r.setBaselineAligned(false);
        TextView add = button("＋ نقل", card, neutralBorder, text, 10, 14);
        add.setOnClickListener(v -> inputDialog("إضافة نقل", "نص الآية أو الحديث أو القول", "", t -> { if (!t.trim().isEmpty()) tqClaims.add(new Tahqiq.Claim(t.trim(), "نقل")); refreshKeepingScroll(); }));
        TextView back = button("→ النص", card, neutralBorder, text, 10, 14);
        back.setOnClickListener(v -> { tqStage = 0; refresh(); });
        r.addView(add, weighted(44, 0, 3));
        r.addView(back, weighted(44, 3, 0));
        contentContainer.addView(r, withBottom(withTop(matchWrap(), 6), 8));
        TextView go = button("ابدأ التحقيق (" + n + ")", solid, solid, onSolid, 12, 16);
        go.setOnClickListener(v -> tqStart());
        contentContainer.addView(go, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(52)));
    }

    private void tqStart() {
        Set<String> sv = tqServers();
        if (sv.isEmpty()) { toast("اختر خادمًا واحدًا على الأقل"); return; }
        tqResults.clear();
        for (Tahqiq.Claim c : tqClaims) if (c.on) tqResults.add(new Tahqiq.Result(c));
        if (tqResults.isEmpty()) { toast("اختر نقلًا واحدًا على الأقل"); return; }
        tqStage = 2;
        tqDone = 0;
        tqStop = false;
        tqRunning = true;
        tqFilter = -2;
        if (tqPool != null) tqPool.shutdownNow();
        if (tqAiPool != null) tqAiPool.shutdownNow();
        tqPool = java.util.concurrent.Executors.newFixedThreadPool(6);
        tqAiPool = java.util.concurrent.Executors.newFixedThreadPool(2);
        final boolean ai = Ai.enabled(prefs);
        List<Tahqiq.Server> list = new ArrayList<>();
        for (Tahqiq.Server s : Tahqiq.SERVERS) if (sv.contains(s.id)) list.add(s);
        for (Tahqiq.Result r : tqResults) {
            r.pending = list.size();
            for (Tahqiq.Server s : list) tqPool.submit(() -> {
                if (tqStop) { tqServerDone(r, ai); return; }
                try { tqQuery(r, s); }
                catch (Exception e) { r.errors.add(s.name + ": " + netError(e)); }
                tqServerDone(r, ai);
            });
        }
        refresh();
    }

    private void tqServerDone(Tahqiq.Result r, boolean ai) {
        synchronized (r) { r.pending--; if (r.pending > 0) return; }
        if (ai && !tqStop) {
            tqAiPool.submit(() -> {
                try { r.ai = tqAiJudge(r); } catch (Exception e) { r.ai = "تعذّر: " + netError(e); }
                tqClaimDone();
            });
        } else tqClaimDone();
    }

    private void tqClaimDone() {
        synchronized (this) { tqDone++; if (tqDone >= tqResults.size()) tqRunning = false; }
        tqRefreshSoon();
    }

    private void tqRefreshSoon() {
        if (tqRefreshPosted) return;
        tqRefreshPosted = true;
        handler.postDelayed(() -> { tqRefreshPosted = false; if (current.type == TAHQIQ && tqStage == 2) refreshKeepingScroll(); }, 700);
    }

    /** سؤال خادم واحد عن نقل واحد */
    private void tqQuery(Tahqiq.Result r, Tahqiq.Server s) throws Exception {
        String quote = r.claim.quote();
        String key = Tahqiq.key(r.claim);
        if (s.id.equals("local")) {
            String q = "\"" + Arabic.indexForm(key) + "\"";
            List<long[]> rows = lib.search(q, null, 6);
            if (rows.isEmpty()) {
                String[] w = Arabic.indexForm(key).split(" ");
                StringBuilder b = new StringBuilder();
                for (int i = 0; i < Math.min(6, w.length); i++) b.append(i > 0 ? " " : "").append(w[i]);
                rows = lib.search(b.toString(), null, 6);
            }
            for (long[] row : rows) {
                Object[] pg = lib.pageById(row[0]);
                if (pg == null) continue;
                LibraryDb.BookRow br = lib.book(row[1]);
                Tahqiq.Hit h = new Tahqiq.Hit();
                h.server = "local";
                h.book = br == null ? "" : br.title + (br.author == null || br.author.isEmpty() ? "" : " — " + br.author);
                h.ref = "ص" + (pg[5] == null || String.valueOf(pg[5]).isEmpty() ? String.valueOf(row[2] + 1) : String.valueOf(pg[5]));
                h.snippet = pg[2] + " " + pg[3];
                h.url = "maktabati:" + row[1] + ":" + row[2];
                h.score = Tahqiq.similarity(quote, h.snippet);
                r.hits.add(h);
            }
            return;
        }
        if (s.id.equals("quran")) {
            com.maktabati.core.QuranCheck qc = quran();
            if (qc == null) return;
            for (com.maktabati.core.QuranCheck.Finding f : qc.check(quote, 0, false)) {
                Tahqiq.Hit h = new Tahqiq.Hit();
                h.server = "quran";
                h.book = "المصحف";
                h.ref = f.ref;
                h.snippet = f.suggestion;
                h.score = f.exact ? 1 : Math.max(0.62, Tahqiq.similarity(quote, f.suggestion));
                r.hits.add(h);
            }
            return;
        }
        synchronized (s) { // حدود الخادم: مدة بين طلبين
            long gap = s.id.equals("shamela") && !prefs.getString("shamela_key", "").isEmpty() ? 1100 : s.minGapMs;
            long wait = s.last + gap - System.currentTimeMillis();
            if (wait > 0) Thread.sleep(wait);
            s.last = System.currentTimeMillis();
        }
        JSONObject args = new JSONObject().put(s.arg, s.id.equals("aljam3") ? "\"" + key + "\"" : key);
        if (s.id.equals("aljam3")) args.put("per_page", 6);
        if (s.id.equals("islamic")) args.put("language", "ar").put("limit", 6);
        JSONObject res = Mcp.callRaw(s.url, s.tool, args, s.id.equals("shamela") ? prefs.getString("shamela_key", "") : null);
        List<Tahqiq.Hit> hs = Tahqiq.hits(s.id, res);
        if (hs.isEmpty() && s.id.equals("aljam3")) { // بلا علامات تنصيص
            res = Mcp.callRaw(s.url, s.tool, new JSONObject().put("q", key).put("per_page", 6), null);
            hs = Tahqiq.hits(s.id, res);
        }
        for (Tahqiq.Hit h : hs) { h.score = Tahqiq.similarity(quote, h.snippet); r.hits.add(h); }
    }

    private String tqAiJudge(Tahqiq.Result r) throws Exception {
        int len = prefs.getInt("tq_len", 1);
        StringBuilder u = new StringBuilder();
        String ins = prefs.getString("tq_instr", "").trim();
        if (!ins.isEmpty()) u.append("توجيهات المستخدم (التزم بها):\n").append(ins).append("\n\n");
        u.append(Ai.lengthRule(len)).append("\n\n");
        u.append("النقل المراد تحقيقه (").append(r.claim.kind).append("):\n").append(r.claim.text).append("\n\n");
        List<Tahqiq.Hit> hs = new ArrayList<>(r.hits);
        java.util.Collections.sort(hs, (a, b) -> Double.compare(b.score, a.score));
        if (hs.isEmpty()) u.append("لم ترجع الخوادم أي نص لهذا النقل.\n");
        int k = 0;
        for (Tahqiq.Hit h : hs) {
            if (k++ >= 5) break;
            Tahqiq.Server sv = Tahqiq.server(h.server);
            u.append("المصدر ").append(k).append(": ").append(sv == null ? h.server : sv.name).append(" — ").append(h.book).append(h.ref.isEmpty() ? "" : " (" + h.ref + ")")
                    .append(String.format(Locale.US, " [تطابق الألفاظ %d%%]", (int) (h.score * 100))).append("\n").append(Tahqiq.window(h.snippet, r.claim.quote(), 900)).append("\n\n");
        }
        u.append("احكم: هل النقل موجود بلفظه، أو محرّف، أو منسوب خطأً، أو لا تكفي المصادر؟");
        return Ai.chat(prefs, Ai.SYSTEM, u.toString(), len == 2 ? 1400 : len == 1 ? 500 : 160);
    }

    private void renderTqResults() {
        int[] cnt = new int[3];
        for (Tahqiq.Result r : tqResults) { int v = r.verdict(); if (v >= 0 && r.pending == 0) cnt[v]++; }
        LinearLayout pc = cardBox();
        pc.addView(titleText(tqRunning ? "⏳ جارٍ التحقيق: " + tqDone + " من " + tqResults.size() : "✅ انتهى التحقيق: " + tqResults.size() + " نقلًا", 17));
        TextView sum = text("بلفظه: " + cnt[2] + "   •   بلفظ قريب: " + cnt[1] + "   •   لم يوجد: " + cnt[0], 13.5f, muted, false);
        pc.addView(sum, withTop(matchWrap(), 4));
        if (tqRunning) {
            android.widget.ProgressBar pb = new android.widget.ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
            pb.setMax(Math.max(1, tqResults.size()));
            pb.setProgress(tqDone);
            pc.addView(pb, withTop(matchWrap(), 6));
            TextView stop = button("⏹ إيقاف", card, neutralBorder, text, 10, 13.5f);
            stop.setOnClickListener(v -> { tqStop = true; if (tqPool != null) tqPool.shutdownNow(); if (tqAiPool != null) tqAiPool.shutdownNow(); tqRunning = false; refreshKeepingScroll(); });
            pc.addView(stop, withTop(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(40)), 6));
        }
        contentContainer.addView(pc);
        HorizontalScrollView hs = new HorizontalScrollView(this);
        hs.setPadding(0, dp(2), 0, dp(4));
        hs.setClipToPadding(false);
        hs.setHorizontalScrollBarEnabled(false);
        LinearLayout chips = newLin();
        chips.setOrientation(LinearLayout.HORIZONTAL); chips.setBaselineAligned(false);
        String[] fl = {"الكل", "بلفظه", "بلفظ قريب", "لم يوجد"};
        int[] fv = {-2, 2, 1, 0};
        for (int i = 0; i < fl.length; i++) {
            final int f = fv[i];
            boolean on = tqFilter == f;
            TextView t = button(fl[i], on ? accent : card, on ? accent : neutralBorder, on ? onAccent : text, 16, 13);
            t.setPadding(dp(14), 0, dp(14), 0);
            t.setOnClickListener(v -> { tqFilter = f; refreshKeepingScroll(); });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(36));
            lp.setMarginEnd(dp(6));
            chips.addView(t, lp);
        }
        hs.addView(chips);
        contentContainer.addView(hs, withBottom(withTop(matchWrap(), 8), 8));
        int len = prefs.getInt("tq_len", 1);
        int idx = 0;
        for (Tahqiq.Result r : tqResults) {
            idx++;
            int v = r.pending > 0 ? -1 : r.verdict();
            if (tqFilter != -2 && v != tqFilter) continue;
            LinearLayout cd = cardBox();
            int col = v == 2 ? c("#2E7D32") : v == 1 ? c("#B7791F") : v == 0 ? c("#B91C1C") : muted;
            TextView badge = text((v == 2 ? "✓ " : v == 1 ? "≈ " : v == 0 ? "✕ " : "⏳ ") + Tahqiq.verdictLabel(v) + "  •  " + idx + ". " + r.claim.kind, 13, col, true);
            cd.addView(badge);
            TextView ct = text(r.claim.text, 14.5f, text, false);
            ct.setLineSpacing(dp(3), 1f);
            cd.addView(ct, withTop(matchWrap(), 3));
            Tahqiq.Hit h = r.best();
            if (h != null && v > 0) {
                Tahqiq.Server sv = Tahqiq.server(h.server);
                TextView src = text("المصدر: " + (sv == null ? h.server : sv.name) + (h.book.isEmpty() ? "" : " — " + h.book) + (h.ref.isEmpty() ? "" : " (" + h.ref + ")")
                        + String.format(Locale.US, "  [%d%%]", (int) (h.score * 100)), 13, accent, true);
                cd.addView(src, withTop(matchWrap(), 6));
                if (len >= 1) {
                    TextView sn = text(Tahqiq.window(h.snippet, r.claim.quote(), len == 2 ? 900 : 300), 13.5f, muted, false);
                    sn.setLineSpacing(dp(3), 1f);
                    cd.addView(sn, withTop(matchWrap(), 3));
                }
                if (v == 1) {
                    List<String> mi = Tahqiq.missing(r.claim.quote(), h.snippet);
                    if (!mi.isEmpty()) cd.addView(text("كلمات لم ترد في المصدر: " + TextUtils.join("، ", mi), 13, c("#B7791F"), false), withTop(matchWrap(), 3));
                }
                if (!h.url.isEmpty()) {
                    TextView open = button("فتح المصدر", card, neutralBorder, text, 10, 13);
                    final Tahqiq.Hit fh = h;
                    open.setOnClickListener(x -> tqOpenHit(fh));
                    cd.addView(open, withTop(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(38)), 6));
                }
                if (len == 2) {
                    List<Tahqiq.Hit> others = new ArrayList<>(r.hits);
                    java.util.Collections.sort(others, (a, b) -> Double.compare(b.score, a.score));
                    int k = 0;
                    for (Tahqiq.Hit o : others) {
                        if (o == h || o.score < 0.62 || k++ >= 6) continue;
                        Tahqiq.Server os = Tahqiq.server(o.server);
                        TextView ot = text("وورد في: " + (os == null ? o.server : os.name) + " — " + o.book + (o.ref.isEmpty() ? "" : " (" + o.ref + ")") + String.format(Locale.US, "  [%d%%]", (int) (o.score * 100)), 12.5f, muted, false);
                        if (!o.url.isEmpty()) ot.setOnClickListener(x -> tqOpenHit(o));
                        cd.addView(ot, withTop(matchWrap(), 3));
                    }
                }
            } else if (v == 0) {
                cd.addView(text("لم يوجد في الخوادم المختارة" + (r.hits.isEmpty() ? "." : "؛ أقرب ما وُجد تطابقه " + (int) (h.score * 100) + "%."), 13, muted, false), withTop(matchWrap(), 4));
            }
            if (r.ai != null) {
                TextView ait = text("🤖 " + r.ai.trim(), 13.5f, text, false);
                ait.setLineSpacing(dp(3), 1f);
                ait.setPadding(dp(10), dp(8), dp(10), dp(8));
                ait.setBackground(roundBox(soft, soft, 10));
                cd.addView(ait, withTop(matchWrap(), 6));
            }
            if (!r.errors.isEmpty() && len >= 1) cd.addView(text("تنبيه: " + TextUtils.join(" • ", r.errors), 12, c("#B91C1C"), false), withTop(matchWrap(), 4));
            contentContainer.addView(cd);
        }
        if (!tqRunning) {
            LinearLayout r = newLin();
            r.setOrientation(LinearLayout.HORIZONTAL); r.setBaselineAligned(false);
            TextView save = button("💾 حفظ التقرير", solid, solid, onSolid, 10, 14);
            save.setOnClickListener(v -> tqSave());
            TextView sh = button("↗ مشاركة", card, neutralBorder, text, 10, 14);
            sh.setOnClickListener(v -> share(Tahqiq.report(tqResults, prefs.getInt("tq_len", 1), "تقرير التحقيق")));
            r.addView(save, weighted(46, 0, 3));
            r.addView(sh, weighted(46, 3, 0));
            contentContainer.addView(r, withTop(matchWrap(), 8));
        }
        LinearLayout r2 = newLin();
        r2.setOrientation(LinearLayout.HORIZONTAL); r2.setBaselineAligned(false);
        TextView back = button("→ النقول", card, neutralBorder, text, 10, 14);
        back.setOnClickListener(v -> { tqStage = 1; refresh(); });
        TextView nw = button("تحقيق جديد", card, neutralBorder, text, 10, 14);
        nw.setOnClickListener(v -> { tqStop = true; tqStage = 0; tqText = ""; tqClaims.clear(); tqResults.clear(); refresh(); });
        r2.addView(back, weighted(44, 0, 3));
        r2.addView(nw, weighted(44, 3, 0));
        contentContainer.addView(r2, withTop(matchWrap(), 8));
    }

    private void tqOpenHit(Tahqiq.Hit h) {
        if (h.url.startsWith("maktabati:")) {
            String[] p = h.url.split(":");
            try { openBook(Long.parseLong(p[1]), Integer.parseInt(p[2]), ""); } catch (Exception ignored) { }
            return;
        }
        Intent i = new Intent(this, WebPageActivity.class);
        i.putExtra("url", h.url);
        i.putExtra("title", h.book);
        startActivity(i);
    }

    private void tqSave() {
        String title = "تحقيق: " + shorten(tqResults.isEmpty() ? "" : tqResults.get(0).claim.text, 40);
        String txt = Tahqiq.report(tqResults, prefs.getInt("tq_len", 1), title);
        long cat = -1;
        for (LibraryDb.Cat c : lib.cats()) if (c.name.equals("التحقيقات")) cat = c.id;
        if (cat < 0) cat = lib.addCat("التحقيقات");
        final long fc = cat;
        new Thread(() -> {
            long id = lib.insertBook(com.maktabati.core.TextBook.article(title, txt, "تقرير التحقيق"), fc, x -> { });
            runOnUiThread(() -> { toast("حُفظ التقرير في قسم «التحقيقات» ✓"); if (id > 0) openBook(id, 0, ""); });
        }).start();
    }

    private void refresh() { current.scrollY = 0; render(current); }

    // ======================================================================
    // أرشيف الإنترنت (archive.org): بحث متقدم في البيانات، والنص المستخرج مربوط بالمصوّر
    // ======================================================================
    private static final int IA = 25;
    private String iaQ = "";
    private int iaField = 0, iaSort = 0, iaNext = 1, iaLang = 0;
    private boolean iaArabic = true, iaLoading;
    private String iaErr;
    private final List<JSONObject> iaItems = new ArrayList<>();

    private void renderIa() {
        headerTitle.setText("أرشيف الإنترنت");
        LinearLayout sr = newLin();
        sr.setOrientation(LinearLayout.HORIZONTAL); sr.setBaselineAligned(false);
        EditText q = dialogInput("عنوان أو مؤلف أو موضوع", iaQ);
        q.setSingleLine(true);
        q.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH);
        TextView go = button("بحث", solid, solid, onSolid, 12, 14.5f);
        Runnable doSearch = () -> { iaQ = q.getText().toString().trim(); hideKeyboard(); iaLoad(true); };
        go.setOnClickListener(v -> doSearch.run());
        q.setOnEditorActionListener((v, a, e) -> { doSearch.run(); return true; });
        sr.addView(q, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        LinearLayout.LayoutParams gl = new LinearLayout.LayoutParams(dp(84), dp(46));
        gl.setMarginStart(dp(6));
        sr.addView(go, gl);
        contentContainer.addView(sr, withBottom(matchWrap(), 8));
        contentContainer.addView(labelSmall("البحث في"));
        contentContainer.addView(segmented(new String[]{"البيانات", "العنوان", "المؤلف", "الموضوع"}, iaField == 4 ? -1 : iaField, i -> { iaField = i; refreshKeepingScroll(); }), withBottom(matchWrap(), 4));
        TextView fts = button(iaField == 4 ? "✓ داخل نصوص الكتب المصوّرة (البحث في المضمون)" : "🔎 داخل نصوص الكتب المصوّرة (البحث في المضمون)", iaField == 4 ? solid : card, iaField == 4 ? solid : neutralBorder, iaField == 4 ? onSolid : text, 10, 13);
        fts.setOnClickListener(v -> { iaField = iaField == 4 ? 0 : 4; refreshKeepingScroll(); });
        contentContainer.addView(fts, withBottom(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(40)), 6));
        contentContainer.addView(labelSmall("طريقة المطابقة"));
        contentContainer.addView(segmented(new String[]{"ذكي", "مطابق", "كل الكلمات", "ترتيب الموقع"}, prefs.getInt("xs_match", 0), i -> prefs.edit().putInt("xs_match", i).apply()), withBottom(matchWrap(), 4));
        contentContainer.addView(text("ذكي: يقدّم ما جاءت فيه كلماتك متتالية. مطابق: العبارة متصلة فقط. ضع العبارة بين علامتي تنصيص \"…\" ليبحث الأرشيف عنها متصلة.", 11.5f, muted, false), withBottom(matchWrap(), 6));
        contentContainer.addView(labelSmall("اللغة"));
        contentContainer.addView(segmented(new String[]{"العربية", "الألمانية", "العربية والألمانية", "كل اللغات"}, iaLang, i -> iaLang = i), withBottom(matchWrap(), 6));
        if (iaField != 4) {
            contentContainer.addView(labelSmall("الترتيب"));
            contentContainer.addView(segmented(new String[]{"الأنسب", "الأكثر تنزيلًا", "الأحدث رفعًا"}, iaSort, i -> iaSort = i), withBottom(matchWrap(), 4));
        }
        if (iaErr != null) contentContainer.addView(text("⚠ " + iaErr, 13.5f, c("#B91C1C"), false), withBottom(matchWrap(), 8));
        for (JSONObject d : iaItems) {
            LinearLayout cd = cardBox();
            cd.addView(titleText(iaStr(d, "title"), 15.5f));
            String meta = iaStr(d, "creator") + (d.has("date") ? "  •  " + iaStr(d, "date").replaceAll("T.*", "") : "")
                    + "\n" + arNum(d.optInt("downloads")) + " تنزيل" + (d.has("language") ? "  •  " + iaStr(d, "language") : "");
            TextView mt = text(meta.trim(), 13, muted, false);
            mt.setLineSpacing(dp(3), 1f);
            cd.addView(mt, withTop(matchWrap(), 3));
            if (d.has("hl")) {
                TextView sn = text("", 14, text, false);
                sn.setText(markSnippet(d.optString("hl")));
                sn.setLineSpacing(dp(3), 1f);
                cd.addView(sn, withTop(matchWrap(), 5));
            }
            final String id = d.optString("identifier");
            cd.setOnClickListener(v -> iaBook(id));
            contentContainer.addView(cd);
        }
        if (iaLoading) {
            TextView l = text("⏳ جارٍ البحث في الأرشيف…", 14, muted, false);
            l.setGravity(Gravity.CENTER);
            l.setPadding(0, dp(16), 0, dp(16));
            contentContainer.addView(l);
        } else if (iaNext > 1) {
            TextView more = button("المزيد", card, neutralBorder, text, 12, 14.5f);
            more.setOnClickListener(v -> iaLoad(false));
            contentContainer.addView(more, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(46)));
        }
    }

    private static String iaStr(JSONObject d, String k) {
        Object o = d.opt(k);
        if (o instanceof JSONArray) { JSONArray a = (JSONArray) o; StringBuilder b = new StringBuilder(); for (int i = 0; i < a.length() && i < 3; i++) b.append(i > 0 ? "، " : "").append(a.optString(i)); return b.toString(); }
        return o == null ? "" : String.valueOf(o);
    }

    private void iaLoad(boolean reset) {
        if (iaLoading) return;
        if (iaQ.isEmpty()) { toast("اكتب كلمة للبحث"); return; }
        if (reset) { iaItems.clear(); iaNext = 1; }
        iaLoading = true;
        iaErr = null;
        if (current.type == IA) refreshKeepingScroll();
        final int pg = iaNext;
        new Thread(() -> {
            String err = null; int next = 0;
            List<JSONObject> got = new ArrayList<>();
            try {
                int match = prefs.getInt("xs_match", 0);
                String raw = iaQ.trim();
                boolean phrase = raw.startsWith("\"") || match == 1;
                String bare = raw.replace("\"", " ").trim().replaceAll("\\s+", " ");
                // العبارة بين علامتي تنصيص تبقى عبارة متصلة (كانت العلامات تُحذف فتتفرق النتائج)
                String term = phrase && bare.contains(" ") ? "\"" + bare + "\"" : bare;
                if (iaField == 4) { // البحث في نصوص الكتب (OCR) عبر محرك الأرشيف
                  int pages = match == 3 ? 1 : 2, cur = pg;
                  for (int round = 0; round < pages; round++) {
                    final int pgx = cur;
                    JSONObject fm = new JSONObject().put("mediatype", new JSONObject().put("texts", "inc"));
                    if (iaLang == 0) fm.put("language", new JSONObject().put("Arabic", "inc"));
                    else if (iaLang == 1) fm.put("language", new JSONObject().put("German", "inc"));
                    else if (iaLang == 2) fm.put("language", new JSONObject().put("Arabic", "inc").put("German", "inc"));
                    String u = "https://archive.org/services/search/beta/page_production/?service_backend=fts&user_query=" + java.net.URLEncoder.encode(term, "UTF-8")
                            + "&hits_per_page=20&page=" + pgx + "&filter_map=" + java.net.URLEncoder.encode(fm.toString(), "UTF-8");
                    File tmp = new File(getCacheDir(), "iaf.json");
                    Mcp.download(u, tmp, null);
                    JSONObject hits = new JSONObject(new String(Mcp.readAll(new java.io.FileInputStream(tmp)), StandardCharsets.UTF_8)).getJSONObject("response").getJSONObject("body").getJSONObject("hits");
                    JSONArray hs = hits.optJSONArray("hits");
                    if (hs != null) for (int i = 0; i < hs.length(); i++) {
                        JSONObject h = hs.getJSONObject(i), f = h.optJSONObject("fields");
                        if (f == null) continue;
                        JSONObject d = new JSONObject();
                        d.put("identifier", f.optString("identifier"));
                        String fb = f.optString("file_basename");
                        d.put("title", iaStr(f, "title") + (fb.isEmpty() || fb.equals(iaStr(f, "title")) ? "" : " — " + fb));
                        if (f.has("creator")) d.put("creator", f.opt("creator"));
                        d.put("downloads", f.optInt("downloads"));
                        JSONObject hl = h.optJSONObject("highlight");
                        JSONArray ht = hl == null ? null : hl.optJSONArray("text");
                        if (ht != null && ht.length() > 0) { StringBuilder sb = new StringBuilder(); for (int k = 0; k < Math.min(2, ht.length()); k++) sb.append(k > 0 ? " … " : "").append(android.text.TextUtils.htmlEncode(ht.optString(k)).replace("{{{", "<em>").replace("}}}", "</em>")); d.put("hl", sb.toString()); }
                        got.add(d);
                    }
                    int found = hits.optInt("total");
                    next = pgx * 20 < found ? pgx + 1 : 0;
                    if (next == 0) break;
                    cur = next;
                  }
                  if (match == 1) { List<JSONObject> keep = new ArrayList<>(); for (JSONObject d : got) if (phraseScore(d.optString("hl") + " " + d.optString("title"), bare) >= 1000) keep.add(d); got.clear(); got.addAll(keep); }
                  throw new StopIteration();
                }
                String fq = iaField == 1 ? "title:(" + term + ")" : iaField == 2 ? "creator:(" + term + ")" : iaField == 3 ? "subject:(" + term + ")" : "(" + term + ")";
                String lang = iaLang == 0 ? " AND language:(ara OR arabic OR Arabic OR العربية)" : iaLang == 1 ? " AND language:(ger OR german OR German OR deu OR Deutsch)"
                        : iaLang == 2 ? " AND language:(ara OR arabic OR Arabic OR ger OR german OR German OR deu)" : "";
                String q = fq + " AND mediatype:texts" + lang;
                StringBuilder u = new StringBuilder("https://archive.org/advancedsearch.php?q=").append(java.net.URLEncoder.encode(q, "UTF-8"));
                for (String f : new String[]{"identifier", "title", "creator", "date", "downloads", "language"}) u.append("&fl%5B%5D=").append(f);
                if (iaSort == 1) u.append("&sort%5B%5D=downloads+desc");
                if (iaSort == 2) u.append("&sort%5B%5D=addeddate+desc");
                u.append("&rows=25&page=").append(pg).append("&output=json");
                File tmp = new File(getCacheDir(), "ia.json");
                Mcp.download(u.toString(), tmp, null);
                JSONObject r = new JSONObject(new String(Mcp.readAll(new java.io.FileInputStream(tmp)), StandardCharsets.UTF_8)).getJSONObject("response");
                JSONArray docs = r.optJSONArray("docs");
                if (docs != null) for (int i = 0; i < docs.length(); i++) got.add(docs.getJSONObject(i));
                int found = r.optInt("numFound");
                next = pg * 25 < found ? pg + 1 : 0;
            } catch (StopIteration ignored) {
            } catch (Exception e) { err = netError(e); }
            final String fe = err; final int fn = next;
            runOnUiThread(() -> {
                iaLoading = false; iaErr = fe; iaItems.addAll(got); if (fe == null) iaNext = fn;
                if (prefs.getInt("xs_match", 0) != 3) { // الأقرب مطابقة أولًا
                    final String qq = iaQ;
                    final Map<JSONObject, Integer> sc = new HashMap<>();
                    for (JSONObject d : iaItems) sc.put(d, phraseScore(d.optString("hl") + " " + d.optString("title"), qq));
                    java.util.Collections.sort(iaItems, (x, y) -> sc.get(y) - sc.get(x));
                }
                if (current.type == IA) refreshKeepingScroll();
            });
        }).start();
    }

    private void iaBook(String id) {
        busyDialog("جارٍ جلب بيانات الكتاب…", () -> {
            File tmp = new File(getCacheDir(), "iam.json");
            Mcp.download("https://archive.org/metadata/" + java.net.URLEncoder.encode(id, "UTF-8"), tmp, null);
            return new JSONObject(new String(Mcp.readAll(new java.io.FileInputStream(tmp)), StandardCharsets.UTF_8));
        }, o -> iaBookDialog(id, (JSONObject) o));
    }

    private void iaBookDialog(String id, JSONObject m) {
        JSONObject md = m.optJSONObject("metadata");
        if (md == null) { toast("لا بيانات لهذا العنصر"); return; }
        JSONArray files = m.optJSONArray("files");
        List<String> pdfs = new ArrayList<>(), txts = new ArrayList<>();
        if (files != null) for (int i = 0; i < files.length(); i++) {
            JSONObject f = files.optJSONObject(i);
            String n = f.optString("name"), fmt = f.optString("format");
            if (n.toLowerCase(Locale.ROOT).endsWith(".pdf") && !n.endsWith("_text.pdf")) pdfs.add(n);
            if (n.endsWith("_djvu.txt")) txts.add(n);
        }
        String title = iaStr(md, "title");
        LinearLayout v = dialogBox(title);
        TextView info = text((md.has("creator") ? "المؤلف: " + iaStr(md, "creator") + "\n" : "") + (md.has("date") ? "التاريخ: " + iaStr(md, "date") + "\n" : "")
                + (md.has("subject") ? "الموضوع: " + iaStr(md, "subject") + "\n" : "") + "ملفات PDF: " + pdfs.size() + "  •  نص مستخرج: " + (txts.isEmpty() ? "لا" : "نعم"), 13.5f, text, false);
        info.setLineSpacing(dp(3), 1f);
        v.addView(info, withBottom(matchWrap(), 10));
        final int[] fmt = {txts.isEmpty() ? 2 : 0};
        String[] fl = {"النص + المصوّر", "النص فقط", "PDF"};
        TextView hint = text("النص مستخرج آليًا (OCR) من المصوّر، وقد يحمل أخطاء. ومن كل صفحة تفتح صورتها الأصلية في الأرشيف.", 12.5f, muted, false);
        v.addView(segmented(fl, fmt[0], i -> fmt[0] = i), withBottom(matchWrap(), 4));
        v.addView(hint, withBottom(matchWrap(), 10));
        final long[] target = {-1};
        TextView tc = button("القسم: بانتظار التصنيف", card, neutralBorder, text, 10, 13.5f);
        tc.setOnClickListener(x -> {
            pickCategory("إلى أي قسم؟", target[0], false, cc -> { target[0] = cc; tc.setText("القسم: " + lib.catName(cc)); });
        });
        v.addView(tc, withBottom(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(46)), 10));
        AlertDialog dlg = new AlertDialog.Builder(this).setView(wrapScroll(v)).create();
        TextView go = button("⬇ استيراد", solid, solid, onSolid, 10, 15);
        go.setOnClickListener(x -> {
            if (fmt[0] < 2 && txts.isEmpty()) { toast("لا نص مستخرج لهذا الكتاب: اختر PDF"); return; }
            if (fmt[0] == 2 && pdfs.isEmpty()) { toast("لا ملف PDF في هذا العنصر"); return; }
            dlg.dismiss();
            iaImport(id, title, iaStr(md, "creator"), txts.isEmpty() ? null : txts.get(0), pdfs.isEmpty() ? null : pdfs.get(0), fmt[0], target[0] < 0 ? lib.pendingCat() : target[0]);
        });
        v.addView(go, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(46)));
        LinearLayout vr = newLin();
        vr.setOrientation(LinearLayout.HORIZONTAL); vr.setBaselineAligned(false);
        TextView view = button("📖 عرض المصوّر هنا", card, neutralBorder, text, 10, 13.5f);
        view.setOnClickListener(x -> openScan(id, 0, title));
        TextView inside = button("🔎 البحث داخله", card, neutralBorder, text, 10, 13.5f);
        String doc = !txts.isEmpty() ? txts.get(0).replaceAll("_djvu\\.txt$", "") : !pdfs.isEmpty() ? pdfs.get(0).replaceAll("(?i)\\.pdf$", "") : "";
        inside.setOnClickListener(x -> iaInsideSearch(id, title, m.optString("server"), m.optString("dir"), doc));
        vr.addView(view, weighted(42, 0, 3));
        vr.addView(inside, weighted(42, 3, 0));
        v.addView(vr, withTop(matchWrap(), 6));
        TextView web = button("فتح صفحة الكتاب في الأرشيف", card, neutralBorder, text, 10, 13.5f);
        web.setOnClickListener(x -> { Intent i = new Intent(this, WebPageActivity.class); i.putExtra("url", "https://archive.org/details/" + id); i.putExtra("title", title); startActivity(i); });
        v.addView(web, withTop(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(42)), 6));
        showDialog(dlg);
    }

    private static final class StopIteration extends RuntimeException { }

    /** البحث داخل كتاب مصوّر في الأرشيف: كل نتيجة تفتح صفحتها المصوّرة هنا */
    private void iaInsideSearch(String id, String title, String server, String dir, String doc) {
        if (server.isEmpty() || doc.isEmpty()) { toast("هذا الكتاب لا يتيح البحث داخله"); return; }
        inputDialog("البحث داخل الكتاب", "كلمة أو عبارة", iaQ, q -> busyDialog("جارٍ البحث داخل الكتاب…", () -> {
            String u = "https://" + server + "/fulltext/inside.php?item_id=" + enc(id) + "&doc=" + enc(doc) + "&path=" + enc(dir) + "&q=" + enc(q);
            return new JSONObject(Mcp.page(u, null));
        }, o -> {
            JSONArray ms = ((JSONObject) o).optJSONArray("matches");
            if (ms == null || ms.length() == 0) { toast("لا نتائج داخل هذا الكتاب"); return; }
            List<String> l = new ArrayList<>();
            List<Runnable> a = new ArrayList<>();
            for (int i = 0; i < Math.min(ms.length(), 200); i++) {
                JSONObject mt = ms.optJSONObject(i);
                JSONArray par = mt.optJSONArray("par");
                int page = par != null && par.length() > 0 ? par.optJSONObject(0).optInt("page", 1) : 1;
                String t = mt.optString("text").replace("{{{", "«").replace("}}}", "»").replaceAll("\\s+", " ");
                l.add("ص " + page + " — " + shorten(t, 110));
                final int pg = Math.max(0, page - 1);
                a.add(() -> openScan(id, pg, title));
            }
            showSheet(ms.length() + " موضعًا في «" + shorten(title, 30) + "»", l, a);
        }));
    }

    private static String iaFileUrl(String id, String name) {
        try { return "https://archive.org/download/" + id + "/" + java.net.URLEncoder.encode(name, "UTF-8").replace("+", "%20"); }
        catch (Exception e) { return "https://archive.org/download/" + id + "/" + name; }
    }

    private void iaImport(String id, String title, String author, String txt, String pdf, int fmt, long cat) {
        if (importing) { toast("انتظر حتى ينتهي الاستيراد الجاري"); return; }
        importing = true; importCancel = false; reportUnseen = false; importReport.clear(); importCat = cat; importStart = System.currentTimeMillis();
        ImportService.start(this);
        showImportStatus("📥  الأرشيف: " + shorten(title, 34));
        com.maktabati.core.Importer.autoTocMode = prefs.getInt("index_mode", 0) == 2 ? 2 : 0;
        new Thread(() -> {
            android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND);
            ImportItem it = new ImportItem();
            it.file = "أرشيف الإنترنت: " + title;
            it.title = title;
            String head = "📥  الأرشيف  •  " + shorten(title, 30) + "\n";
            try {
                if (fmt == 2) {
                    File pdir = new File(getExternalFilesDir(null), "pdf");
                    //noinspection ResultOfMethodCallIgnored
                    pdir.mkdirs();
                    File out = new File(pdir, safeName(title) + ".pdf");
                    Mcp.download(iaFileUrl(id, pdf), out, (d, t) -> progress(head + "تنزيل PDF  •  " + (d >> 20) + (t > 0 ? " من " + (t >> 20) : "") + " م.ب"));
                    it.fmt = "pdf"; it.bookId = -1; it.title = title + " (PDF محفوظ في الهاتف)";
                    runOnUiThread(() -> openPdf(out));
                } else {
                    File out = new File(getCacheDir(), "ia" + System.nanoTime() + ".txt");
                    Mcp.download(iaFileUrl(id, txt), out, (d, t) -> progress(head + "تنزيل النص  •  " + (d >> 10) + " ك.ب"));
                    String all = new String(Mcp.readAll(new java.io.FileInputStream(out)), StandardCharsets.UTF_8);
                    //noinspection ResultOfMethodCallIgnored
                    out.delete();
                    Book b = new Book();
                    b.title = title; b.author = author; b.format = "txt";
                    List<String> pages = new ArrayList<>();
                    if (all.indexOf('\f') >= 0) java.util.Collections.addAll(pages, all.split("\f"));
                    else for (int i = 0; i < all.length(); i += 2500) pages.add(all.substring(i, Math.min(all.length(), i + 2500)));
                    for (int i = 0; i < pages.size(); i++) b.addPage("", String.valueOf(i + 1), pages.get(i).trim(), "");
                    b.info = "المصدر: أرشيف الإنترنت\nhttps://archive.org/details/" + id + "\nالنص مستخرج آليًا (OCR) وقد يحمل أخطاء.";
                    b.source = "archive:" + id + "::" + (fmt == 0 ? "scan" : "");
                    Importer.finish(b);
                    it.fmt = "archive"; it.pages = b.pages.size(); it.toc = b.toc.size(); it.tocKind = b.tocKind;
                    progress(head + "الفهرسة للبحث…");
                    it.bookId = lib.insertBook(b, cat, x -> progress(head + x));
                }
            } catch (Throwable e) { it.error = e instanceof Exception ? netError((Exception) e) : String.valueOf(e.getMessage()); }
            addReport(it);
            runOnUiThread(this::importFinished);
        }).start();
    }

    // ======================================================================
    // صفحات (هنداوي): تصفح بالأقسام وبحث، وتنزيل EPUB المصرّح به
    // ======================================================================
    private static final int SAF = 26;
    private static final String[][] SAF_CATS = {{"", "كل الكتب"}, {"religions", "الأديان"}, {"philosophy", "الفلسفة"}, {"history", "التاريخ"},
            {"literature", "الأدب"}, {"poetry", "الشعر"}, {"linguistics", "اللغة"}, {"biographies", "السير"}, {"novels", "الروايات"},
            {"literary.criticism", "النقد الأدبي"}, {"social.sciences", "العلوم الاجتماعية"}, {"psychology", "علم النفس"}, {"politics", "السياسة"},
            {"economics", "الاقتصاد"}, {"science", "العلوم"}, {"geography", "الجغرافيا"}, {"travel.literature", "أدب الرحلات"}, {"arts", "الفنون"},
            {"plays", "المسرح"}, {"health", "الصحة"}, {"technology", "التقنية"}, {"business", "الأعمال"}, {"environmental.sciences", "البيئة"},
            {"children.stories", "قصص الأطفال"}, {"detective.fiction", "القصص البوليسية"}, {"science.fiction", "الخيال العلمي"}};
    private int safCat = 0, safPage = 1;
    private String safQ = "", safErr;
    private boolean safLoading, safMore;
    private final List<String[]> safItems = new ArrayList<>(); // {id, title}
    private final List<String[]> safAuthors = new ArrayList<>(); // {id, name}
    private String safAuthorId = null, safAuthorName = "";
    private boolean safAuthMode, safAuthLoading;
    private String safLetter = "أ", safAuthFilter = "", safAuthErr;
    private final List<String[]> safLetterAuthors = new ArrayList<>();
    private static final String SAF_LETTERS = "أ ب ت ث ج ح خ د ذ ر ز س ش ص ض ط ظ ع غ ف ق ك ل م ن ه و ي";

    private void renderSaf() {
        headerTitle.setText("صفحات (هنداوي)");
        contentContainer.addView(segmented(new String[]{"الكتب", "المؤلفون"}, safAuthMode ? 1 : 0, i -> {
            safAuthMode = i == 1;
            if (safAuthMode && safLetterAuthors.isEmpty()) safLoadLetter(safLetter); else refreshKeepingScroll();
        }), withBottom(matchWrap(), 8));
        if (safAuthMode) { renderSafAuthors(); return; }
        LinearLayout sr = newLin();
        sr.setOrientation(LinearLayout.HORIZONTAL); sr.setBaselineAligned(false);
        EditText q = dialogInput("بحث في كتب صفحات", safQ);
        q.setSingleLine(true);
        TextView go = button("بحث", solid, solid, onSolid, 12, 14.5f);
        go.setOnClickListener(v -> { safQ = q.getText().toString().trim(); hideKeyboard(); safLoad(true); });
        sr.addView(q, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        LinearLayout.LayoutParams gl = new LinearLayout.LayoutParams(dp(84), dp(46));
        gl.setMarginStart(dp(6));
        sr.addView(go, gl);
        contentContainer.addView(sr, withBottom(matchWrap(), 8));
        HorizontalScrollView hs = new HorizontalScrollView(this);
        hs.setPadding(0, dp(2), 0, dp(4));
        hs.setClipToPadding(false);
        hs.setHorizontalScrollBarEnabled(false);
        LinearLayout chips = newLin();
        chips.setOrientation(LinearLayout.HORIZONTAL); chips.setBaselineAligned(false);
        for (int i = 0; i < SAF_CATS.length; i++) {
            final int k = i;
            boolean on = safQ.isEmpty() && safCat == i;
            TextView t = button(SAF_CATS[i][1], on ? accent : card, on ? accent : neutralBorder, on ? onAccent : text, 16, 13);
            t.setPadding(dp(14), 0, dp(14), 0);
            t.setOnClickListener(v -> { safCat = k; safQ = ""; safAuthorId = null; safLoad(true); });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(36));
            lp.setMarginEnd(dp(6));
            chips.addView(t, lp);
        }
        hs.addView(chips);
        contentContainer.addView(hs, withBottom(matchWrap(), 10));
        if (safErr != null) contentContainer.addView(text("⚠ " + safErr, 13.5f, c("#B91C1C"), false), withBottom(matchWrap(), 8));
        if (safAuthorId != null) {
            TextView ah = titleText("✍ كتب " + safAuthorName, 16);
            ah.setPadding(dp(4), 0, dp(4), dp(8));
            contentContainer.addView(ah);
        }
        if (!safAuthors.isEmpty()) {
            contentContainer.addView(labelSmall("المؤلفون"));
            for (String[] a : safAuthors) {
                TextView t = text("✍ " + a[1] + " — كل كتبه", 14.5f, accent, true);
                t.setPadding(dp(14), dp(11), dp(14), dp(11));
                t.setBackground(rippleBox(card, border, 12, ink));
                t.setOnClickListener(v -> safOpenAuthor(a[0], a[1]));
                contentContainer.addView(t, withBottom(matchWrap(), 6));
            }
            if (!safItems.isEmpty()) contentContainer.addView(labelSmall("الكتب"));
        }
        List<BatchJob> safVis = new ArrayList<>();
        for (String[] it : safItems) safVis.add(safJob(it[0], it[1]));
        pickBar("صفحات (هنداوي)", safAuthorId != null ? safAuthorName : !safQ.isEmpty() ? safQ : safCat > 0 ? SAF_CATS[safCat][1] : "صفحات", safVis, null);
        for (int si = 0; si < safItems.size(); si++) {
            String[] it = safItems.get(si);
            BatchJob job = safVis.get(si);
            boolean have = lib.bookBySourceExact(job.src) > 0;
            TextView t = text(it[1], 15, text, true);
            t.setText(withIcon("file", pickMark(job.key) + it[1] + (have ? "  ✓" : "")));
            t.setPadding(dp(14), dp(13), dp(14), dp(13));
            t.setBackground(rippleBox(card, border, 12, ink));
            t.setOnClickListener(v -> { if (pickMode) pickToggle(job); else safBook(it[0], it[1]); });
            contentContainer.addView(t, withBottom(matchWrap(), 6));
        }
        if (safLoading) {
            TextView l = text("⏳ جارٍ التحميل من صفحات…", 14, muted, false);
            l.setGravity(Gravity.CENTER);
            l.setPadding(0, dp(16), 0, dp(16));
            contentContainer.addView(l);
        } else if (safMore) {
            TextView more = button("المزيد", card, neutralBorder, text, 12, 14.5f);
            more.setOnClickListener(v -> safLoad(false));
            contentContainer.addView(more, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(46)));
        }
    }

    private void safLoad(boolean reset) {
        if (safLoading) return;
        if (reset) { safItems.clear(); safAuthors.clear(); safPage = 1; if (!safQ.isEmpty()) safAuthorId = null; }
        safLoading = true; safErr = null;
        if (current.type == SAF) refreshKeepingScroll();
        final int pg = safPage;
        new Thread(() -> {
            String err = null; boolean more = false;
            List<String[]> got = new ArrayList<>();
            try {
                String h;
                if (safAuthorId != null) h = Mcp.page("https://www.safahat.org/contributors/" + safAuthorId + "/" + (pg > 1 ? pg + "/" : ""), null);
                else if (!safQ.isEmpty()) h = Mcp.page("https://www.safahat.org/layout/search/", "keyword=" + java.net.URLEncoder.encode(safQ, "UTF-8"));
                else if (safCat == 0) h = Mcp.page("https://www.safahat.org/books/" + (pg > 1 ? pg + "/" : ""), null);
                else h = Mcp.page("https://www.safahat.org/books/categories/" + SAF_CATS[safCat][0] + "/" + (pg > 1 ? pg + "/" : ""), null);
                if (pg == 1 && safAuthorId == null) {
                    java.util.regex.Matcher am = java.util.regex.Pattern.compile("href=['\"]/contributors/(\\d+)/['\"][^>]*>\\s*([^<]{2,80}?)\\s*<").matcher(h);
                    Set<String> sa = new HashSet<>();
                    List<String[]> aut = new ArrayList<>();
                    while (am.find()) if (sa.add(am.group(1))) aut.add(new String[]{am.group(1), android.text.Html.fromHtml(am.group(2)).toString().trim()});
                    if (!safQ.isEmpty()) runOnUiThread(() -> { safAuthors.clear(); safAuthors.addAll(aut); });
                }
                java.util.regex.Matcher m = java.util.regex.Pattern.compile("href=['\"]/books/(\\d{5,})/['\"][^>]*>[\\s\\S]{0,600}?alt=\"(?:كتاب بعنوان )?([^\"]+)\"").matcher(h);
                Set<String> seen = new HashSet<>();
                while (m.find()) if (seen.add(m.group(1))) got.add(new String[]{m.group(1), android.text.Html.fromHtml(m.group(2)).toString()});
                if (got.isEmpty()) { // صفحات لا صور فيها: نص الرابط نفسه
                    java.util.regex.Matcher m2 = java.util.regex.Pattern.compile("href=['\"]/books/(\\d{5,})/['\"][^>]*>\\s*([^<]{3,200}?)\\s*<").matcher(h);
                    while (m2.find()) if (seen.add(m2.group(1))) got.add(new String[]{m2.group(1), android.text.Html.fromHtml(m2.group(2)).toString().trim()});
                }
                more = h.contains("aria-label=\"صفحة رقم " + (pg + 1) + "\"") || h.contains("/" + (pg + 1) + "/\"");
                if (got.isEmpty() && !safQ.isEmpty()) err = "لم أجد كتبًا بهذا العنوان؛ جرّب كلمة أقصر أو اسم المؤلف";
            } catch (Exception e) { err = netError(e); }
            final String fe = err; final boolean fm = more;
            runOnUiThread(() -> {
                safLoading = false; safErr = fe; safItems.addAll(got); safMore = fm && !got.isEmpty(); if (!got.isEmpty()) safPage = pg + 1;
                if (current.type == SAF) refreshKeepingScroll();
            });
        }).start();
    }

    private void renderSafAuthors() {
        HorizontalScrollView hs = new HorizontalScrollView(this);
        hs.setPadding(0, dp(2), 0, dp(4));
        hs.setClipToPadding(false);
        hs.setHorizontalScrollBarEnabled(false);
        LinearLayout chips = newLin();
        chips.setOrientation(LinearLayout.HORIZONTAL); chips.setBaselineAligned(false);
        for (String L : SAF_LETTERS.split(" ")) {
            boolean on = L.equals(safLetter);
            TextView t = button(L, on ? accent : card, on ? accent : neutralBorder, on ? onAccent : text, 16, 15);
            t.setOnClickListener(v -> safLoadLetter(L));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(42), dp(40));
            lp.setMarginEnd(dp(5));
            chips.addView(t, lp);
        }
        hs.addView(chips);
        contentContainer.addView(hs, withBottom(matchWrap(), 8));
        EditText f = dialogInput("تصفية الأسماء في هذا الحرف", safAuthFilter);
        f.setSingleLine(true);
        contentContainer.addView(f, withBottom(matchWrap(), 8));
        LinearLayout list = newLin();
        list.setOrientation(LinearLayout.VERTICAL);
        contentContainer.addView(list);
        Runnable fill = () -> {
            list.removeAllViews();
            String k = Arabic.indexForm(safAuthFilter);
            int n = 0;
            for (String[] a : safLetterAuthors) {
                if (!k.isEmpty() && !Arabic.indexForm(a[1]).contains(k)) continue;
                TextView t = text("✍ " + a[1], 15, text, true);
                t.setPadding(dp(14), dp(12), dp(14), dp(12));
                t.setBackground(rippleBox(card, border, 12, ink));
                t.setOnClickListener(v -> { safAuthMode = false; safOpenAuthor(a[0], a[1]); });
                list.addView(t, withBottom(matchWrap(), 6));
                n++;
            }
            if (n == 0 && !safAuthLoading) {
                TextView e = text(safAuthErr != null ? "⚠ " + safAuthErr : "لا أسماء", 14, muted, false);
                e.setGravity(Gravity.CENTER);
                e.setPadding(0, dp(16), 0, 0);
                list.addView(e);
            }
        };
        f.addTextChangedListener(new android.text.TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            public void onTextChanged(CharSequence s, int a, int b, int c) { }
            public void afterTextChanged(android.text.Editable s) { safAuthFilter = s.toString().trim(); fill.run(); }
        });
        if (safAuthLoading) {
            TextView l = text("⏳ جارٍ جلب المؤلفين…", 14, muted, false);
            l.setGravity(Gravity.CENTER);
            l.setPadding(0, dp(16), 0, dp(16));
            contentContainer.addView(l);
        }
        fill.run();
    }

    private void safLoadLetter(String L) {
        if (safAuthLoading) return;
        safLetter = L; safAuthFilter = ""; safAuthErr = null; safLetterAuthors.clear(); safAuthLoading = true;
        if (current.type == SAF) refreshKeepingScroll();
        new Thread(() -> {
            List<String[]> got = new ArrayList<>();
            String err = null;
            try {
                Set<String> seen = new HashSet<>();
                String enc = java.net.URLEncoder.encode(L, "UTF-8");
                for (int pg = 1; pg <= 12; pg++) {
                    String h = Mcp.page("https://www.safahat.org/contributors/" + enc + "/" + (pg > 1 ? pg + "/" : ""), null);
                    java.util.regex.Matcher am = java.util.regex.Pattern.compile("href=['\"]/contributors/(\\d+)/['\"][^>]*>\\s*([^<]{2,80}?)\\s*<").matcher(h);
                    int before = got.size();
                    while (am.find()) if (seen.add(am.group(1))) got.add(new String[]{am.group(1), android.text.Html.fromHtml(am.group(2)).toString().trim()});
                    if (got.size() == before || !(h.contains("/" + (pg + 1) + "/\"") || h.contains("/" + (pg + 1) + "/'"))) break;
                }
                if (got.isEmpty()) err = "لم أجد أسماء في هذا الحرف";
            } catch (Exception e) { err = netError(e); }
            final String fe = err;
            runOnUiThread(() -> { safAuthLoading = false; safAuthErr = fe; safLetterAuthors.addAll(got); if (current.type == SAF) refreshKeepingScroll(); });
        }).start();
    }

    private void safOpenAuthor(String id, String name) {
        safAuthorId = id;
        safAuthorName = name;
        safQ = "";
        safAuthors.clear();
        safLoad(true);
    }

    private void safBook(String id, String title) {
        LinearLayout v = dialogBox(title);
        v.addView(text("من مؤسسة هنداوي، وتحميله مصرّح به قانونيًا. يُستورد بصيغة EPUB بفهرسه.", 13, muted, false), withBottom(matchWrap(), 6));
        final AlertDialog[] dh = new AlertDialog[1];
        TextView au = button("✍ المؤلف…", card, neutralBorder, accent, 10, 13.5f);
        au.setEnabled(false);
        v.addView(au, withBottom(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(42)), 10));
        new Thread(() -> {
            try {
                String h = Mcp.page("https://www.safahat.org/books/" + id + "/", null);
                java.util.regex.Matcher m = java.util.regex.Pattern.compile("href=['\"]/contributors/(\\d+)/['\"][^>]*>\\s*([^<]{2,80}?)\\s*<").matcher(h);
                if (m.find()) {
                    String aid = m.group(1), an = android.text.Html.fromHtml(m.group(2)).toString().trim();
                    runOnUiThread(() -> { au.setText("✍ كل كتب " + an); au.setEnabled(true); au.setOnClickListener(x -> { if (dh[0] != null) dh[0].dismiss(); safOpenAuthor(aid, an); }); });
                } else runOnUiThread(() -> au.setVisibility(View.GONE));
            } catch (Exception e) { runOnUiThread(() -> au.setVisibility(View.GONE)); }
        }).start();
        final long[] target = {-1};
        TextView tc = button("القسم: بانتظار التصنيف", card, neutralBorder, text, 10, 13.5f);
        tc.setOnClickListener(x -> {
            pickCategory("إلى أي قسم؟", target[0], false, cc -> { target[0] = cc; tc.setText("القسم: " + lib.catName(cc)); });
        });
        v.addView(tc, withBottom(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(46)), 10));
        AlertDialog dlg = new AlertDialog.Builder(this).setView(wrapScroll(v)).create();
        dh[0] = dlg;
        TextView go = button("⬇ استيراد EPUB", solid, solid, onSolid, 10, 15);
        go.setOnClickListener(x -> { dlg.dismiss(); safImport(id, title, target[0] < 0 ? lib.pendingCat() : target[0], false); });
        TextView pdf = button("PDF (يُحفظ في الهاتف)", card, neutralBorder, text, 10, 14);
        pdf.setOnClickListener(x -> { dlg.dismiss(); safImport(id, title, -1, true); });
        TextView page = button("صفحة الكتاب", card, neutralBorder, text, 10, 13.5f);
        page.setOnClickListener(x -> { Intent i = new Intent(this, WebPageActivity.class); i.putExtra("url", "https://www.safahat.org/books/" + id + "/"); i.putExtra("title", title); startActivity(i); });
        v.addView(go, withBottom(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(46)), 6));
        v.addView(pdf, withBottom(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(44)), 6));
        v.addView(page, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(42)));
        showDialog(dlg);
    }

    private void safImport(String id, String title, long cat, boolean pdf) {
        if (importing) { toast("انتظر حتى ينتهي الاستيراد الجاري"); return; }
        importing = true; importCancel = false; reportUnseen = false; importReport.clear(); importCat = cat < 0 ? lib.pendingCat() : cat; importStart = System.currentTimeMillis();
        ImportService.start(this);
        showImportStatus("📥  صفحات: " + shorten(title, 34));
        new Thread(() -> {
            ImportItem it = new ImportItem();
            it.file = "صفحات: " + title;
            it.title = title;
            String head = "📥  صفحات  •  " + shorten(title, 30) + "\n";
            try {
                safWork(id, title, pdf, it, head);
            } catch (Throwable e) { it.error = e instanceof Exception ? netError((Exception) e) : String.valueOf(e.getMessage()); }
            addReport(it);
            runOnUiThread(this::importFinished);
        }).start();
    }

    private void safWork(String id, String title, boolean pdf, ImportItem it, String head) throws Exception {
            if (pdf) {
                File pdir = new File(getExternalFilesDir(null), "pdf");
                //noinspection ResultOfMethodCallIgnored
                pdir.mkdirs();
                File out = new File(pdir, safeName(title) + ".pdf");
                Mcp.download("https://downloads.hindawi.org/books/" + id + ".pdf", out, (d, t) -> progress(head + "تنزيل PDF  •  " + (d >> 20) + " م.ب"));
                it.fmt = "pdf"; it.bookId = -1; it.title = title + " (PDF محفوظ في الهاتف)";
                runOnUiThread(() -> openPdf(out));
            } else {
                File out = new File(getCacheDir(), "saf" + System.nanoTime() + ".epub");
                Mcp.download("https://downloads.hindawi.org/books/" + id + ".epub", out, (d, t) -> progress(head + "تنزيل EPUB  •  " + (d >> 10) + " ك.ب"));
                List<Book> got = Importer.importFile(out, safeName(title) + ".epub", x -> progress(head + x));
                //noinspection ResultOfMethodCallIgnored
                out.delete();
                for (Book b : got) {
                    b.title = niceTitle(b.title, title);
                    b.info = (b.info == null || b.info.isEmpty() ? "" : b.info + "\n") + "المصدر: صفحات (مؤسسة هنداوي)\nhttps://www.safahat.org/books/" + id + "/";
                    b.source = "safahat:" + id;
                    it.fmt = "epub"; it.pages = b.pages.size(); it.toc = b.toc.size(); it.tocKind = b.tocKind;
                    it.bookId = lib.insertBook(b, importCat, x -> progress(head + x));
                    if (b.cover != null && it.bookId > 0) {
                        try { File cf = coverFile(it.bookId); cf.getParentFile().mkdirs(); try (FileOutputStream fo = new FileOutputStream(cf)) { fo.write(b.cover); } noCover.remove(it.bookId); } catch (Exception ignored) { }
                    }
                }
            }
    }

    // ======================================================================
    // المكتبة الشاملة الذهبية (goldenshamela.com): بحث بالكتاب أو بالمؤلف وبالأقسام، وتنزيل EPUB
    // ======================================================================
    private static final int GS = 30;
    private static final String GS_API = "https://api.goldenshamela.com/api";
    private String gsQ = "", gsErr, gsCatName = "";
    private int gsMode = 0, gsPage = 1; // 0 بالكتاب، 1 بالمؤلف
    private long gsCat = -1;
    private boolean gsLoading, gsMore;
    private final List<JSONObject> gsItems = new ArrayList<>();
    private String gsTotal = "";

    private void renderGs() {
        headerTitle.setText("الشاملة الذهبية");
        if (!gsTotal.isEmpty()) contentContainer.addView(text(gsTotal, 12.5f, muted, false), withBottom(matchWrap(), 6));
        LinearLayout sr = newLin();
        sr.setOrientation(LinearLayout.HORIZONTAL); sr.setBaselineAligned(false);
        EditText q = dialogInput(gsMode == 0 ? "اسم الكتاب" : "اسم المؤلف", gsQ);
        q.setSingleLine(true);
        q.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH);
        TextView go = button("بحث", solid, solid, onSolid, 12, 14.5f);
        Runnable doSearch = () -> { gsQ = q.getText().toString().trim(); hideKeyboard(); gsLoad(true); };
        go.setOnClickListener(v -> doSearch.run());
        q.setOnEditorActionListener((v, a, e) -> { doSearch.run(); return true; });
        sr.addView(q, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        LinearLayout.LayoutParams gl = new LinearLayout.LayoutParams(dp(84), dp(46));
        gl.setMarginStart(dp(6));
        sr.addView(go, gl);
        contentContainer.addView(sr, withBottom(matchWrap(), 8));
        contentContainer.addView(segmented(new String[]{"البحث باسم الكتاب", "البحث باسم المؤلف"}, gsMode, i -> { gsMode = i; refreshKeepingScroll(); }), withBottom(matchWrap(), 6));
        TextView cat = button("القسم: " + (gsCat < 0 ? "كل الأقسام" : shorten(gsCatName, 26)) + " ▾", card, neutralBorder, text, 10, 13.5f);
        cat.setOnClickListener(v -> gsPickCategory());
        contentContainer.addView(cat, withBottom(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(42)), 10));
        if (gsErr != null) contentContainer.addView(text("⚠ " + gsErr, 13.5f, c("#B91C1C"), false), withBottom(matchWrap(), 8));
        List<BatchJob> gsVisible = new ArrayList<>();
        for (JSONObject b : gsItems) { long id = b.optLong("bookid"); gsVisible.add(gsJob(id, b.optString("bookname"), gsAuthors.getOrDefault(id, gsMode == 1 ? gsQ : ""))); }
        pickBar("الشاملة الذهبية", gsMode == 1 ? gsQ : gsCat > 0 ? gsCatName : gsQ, gsVisible, (!gsQ.isEmpty() || gsCat > 0) ? this::gsLoadAll : null);
        for (int gi = 0; gi < gsItems.size(); gi++) {
            JSONObject b = gsItems.get(gi);
            BatchJob job = gsVisible.get(gi);
            final long id = b.optLong("bookid");
            boolean have = lib.bookBySourceExact("goldenshamela:" + id) > 0;
            LinearLayout cd = cardBox();
            cd.addView(titleText(pickMark(job.key) + b.optString("bookname"), 15));
            String au = gsAuthors.get(id);
            cd.addView(text((au == null ? "✍ …" : au.isEmpty() ? "" : "✍ " + au + "  •  ") + arNum(b.optInt("counterview")) + " مشاهدة  •  " + arNum(b.optInt("counterdownload")) + " تنزيل" + (have ? "  •  ✓ في مكتبتك" : ""), 12.5f, muted, false), withTop(matchWrap(), 3));
            cd.setOnClickListener(v -> { if (pickMode) pickToggle(job); else gsBook(id); });
            contentContainer.addView(cd);
        }
        if (gsLoading) {
            TextView l = text("⏳ جارٍ التحميل من الشاملة الذهبية…", 14, muted, false);
            l.setGravity(Gravity.CENTER);
            l.setPadding(0, dp(16), 0, dp(16));
            contentContainer.addView(l);
        } else if (gsMore) {
            TextView more = button("المزيد", card, neutralBorder, text, 12, 14.5f);
            more.setOnClickListener(v -> gsLoad(false));
            contentContainer.addView(more, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(46)));
        } else if (gsItems.isEmpty() && gsErr == null) {
            TextView e = text("ابحث باسم كتاب أو مؤلف، أو اختر قسمًا.", 14, muted, false);
            e.setGravity(Gravity.CENTER);
            e.setPadding(0, dp(20), 0, 0);
            contentContainer.addView(e);
        }
    }

    private static JSONArray gsData(JSONObject r) {
        Object d = r.opt("data");
        if (d instanceof JSONArray) return (JSONArray) d;
        if (d instanceof JSONObject) { JSONArray a = ((JSONObject) d).optJSONArray("data"); if (a != null) return a; }
        return new JSONArray();
    }

    private void gsLoad(boolean reset) {
        if (gsLoading) return;
        if (gsQ.isEmpty() && gsCat < 0) { toast("اكتب اسم كتاب أو مؤلف، أو اختر قسمًا"); return; }
        if (reset) { gsItems.clear(); gsPage = 1; }
        gsLoading = true; gsErr = null;
        if (current.type == GS) refreshKeepingScroll();
        final int pg = gsPage;
        new Thread(() -> {
            String err = null; boolean more = false;
            List<JSONObject> got = new ArrayList<>();
            try {
                if (gsTotal.isEmpty()) {
                    try { gsTotal = "في المكتبة " + arNum(new JSONObject(Mcp.page(GS_API + "/guest/statistic/book", null)).getJSONObject("data").optInt("total_books_count")) + " كتابًا، كلها تُنزَّل EPUB"; } catch (Exception ignored) { }
                }
                StringBuilder u = new StringBuilder(GS_API + "/guest/book?page=" + pg);
                if (!gsQ.isEmpty()) u.append(gsMode == 0 ? "&filter%5Bbookname%5D=" : "&filter%5Bauthor.authorname%5D=").append(java.net.URLEncoder.encode(gsQ, "UTF-8").replace("+", "%20"));
                if (gsCat > 0) u.append("&filter%5Bcategories.categoryid%5D=").append(gsCat);
                JSONArray a = gsData(new JSONObject(Mcp.page(u.toString(), null)));
                for (int i = 0; i < a.length(); i++) got.add(a.getJSONObject(i));
                more = a.length() >= 10;
                if (got.isEmpty() && pg == 1) err = "لا نتائج";
            } catch (Exception e) { err = netError(e); }
            final String fe = err; final boolean fm = more;
            runOnUiThread(() -> {
                gsLoading = false; gsErr = fe; gsItems.addAll(got); gsMore = fm; if (!got.isEmpty()) gsPage = pg + 1;
                if (current.type == GS) refreshKeepingScroll();
                gsFillAuthors(got);
            });
        }).start();
    }

    private void gsPickCategory() {
        busyDialog("جارٍ جلب الأقسام…", () -> gsData(new JSONObject(Mcp.page(GS_API + "/guest/category", null))), o -> {
            JSONArray a = (JSONArray) o;
            List<JSONObject> cats = new ArrayList<>();
            for (int i = 0; i < a.length(); i++) cats.add(a.optJSONObject(i));
            java.util.Collections.sort(cats, (x, y) -> Integer.compare(y.optInt("books_count"), x.optInt("books_count")));
            List<String> l = new ArrayList<>();
            List<Runnable> r = new ArrayList<>();
            l.add("كل الأقسام");
            r.add(() -> { gsCat = -1; gsCatName = ""; if (!gsQ.isEmpty()) gsLoad(true); else refreshKeepingScroll(); });
            for (JSONObject c : cats) {
                if (c == null || !c.optBoolean("status", true)) continue;
                JSONObject tr = c.optJSONObject("translate");
                String nm = tr != null && tr.optJSONObject("categorynametrans") != null ? tr.optJSONObject("categorynametrans").optString("ar", c.optString("categoryname")) : c.optString("categoryname");
                l.add(nm + "  (" + arNum(c.optInt("books_count")) + ")");
                r.add(() -> { gsCat = c.optLong("categoryid"); gsCatName = nm; gsLoad(true); });
            }
            showSheet("أقسام الشاملة الذهبية", l, r);
        });
    }

    private void gsBook(long id) {
        busyDialog("جارٍ جلب بيانات الكتاب…", () -> new JSONObject(Mcp.page(GS_API + "/guest/book/" + id, null)).getJSONObject("data"), o -> gsBookDialog((JSONObject) o));
    }

    private void gsBookDialog(JSONObject b) {
        String title = b.optString("bookname");
        JSONArray au = b.optJSONArray("author"), ca = b.optJSONArray("categories");
        String author = au != null && au.length() > 0 ? au.optJSONObject(0).optString("authorname") : "";
        String catn = ca != null && ca.length() > 0 ? ca.optJSONObject(0).optString("categoryname").replace(" عربي", "").replace("عربي", "").trim() : "";
        LinearLayout v = dialogBox(title);
        TextView info = text((author.isEmpty() ? "" : "المؤلف: " + author + "\n") + (catn.isEmpty() ? "" : "القسم: " + catn + "\n")
                + arNum(b.optInt("counterview")) + " مشاهدة  •  " + arNum(b.optInt("counterdownload")) + " تنزيل"
                + (b.optBoolean("isdownloadable", true) ? "" : "\nهذا الكتاب غير متاح للتنزيل"), 13.5f, text, false);
        info.setLineSpacing(dp(3), 1f);
        v.addView(info, withBottom(matchWrap(), 10));
        final AlertDialog[] dh = new AlertDialog[1];
        if (!author.isEmpty()) {
            TextView ab = button("✍ كل كتب " + author, card, neutralBorder, accent, 10, 13.5f);
            ab.setOnClickListener(x -> { if (dh[0] != null) dh[0].dismiss(); gsMode = 1; gsQ = author; gsCat = -1; gsLoad(true); });
            v.addView(ab, withBottom(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(42)), 8));
        }
        final long[] target = {-2};
        TextView tc = button("القسم في مكتبتك: " + (catn.isEmpty() ? "بانتظار التصنيف" : "حسب قسمه (" + catn + ")"), card, neutralBorder, text, 10, 13.5f);
        tc.setOnClickListener(x -> {
            pickCategory("إلى أي قسم؟", target[0], false, cc -> { target[0] = cc; tc.setText("القسم في مكتبتك: " + lib.catName(cc)); });
        });
        v.addView(tc, withBottom(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(46)), 10));
        AlertDialog dlg = new AlertDialog.Builder(this).setView(wrapScroll(v)).create();
        dh[0] = dlg;
        TextView go = button("⬇ استيراد EPUB", solid, solid, onSolid, 10, 15);
        go.setEnabled(b.optBoolean("isdownloadable", true) && !b.optString("fileurl").isEmpty());
        go.setOnClickListener(x -> {
            long cat = target[0];
            if (cat == -2) {
                cat = -1;
                for (LibraryDb.Cat c : lib.cats()) if (c.name.equals(catn)) cat = c.id;
                if (cat < 0) cat = catn.isEmpty() ? lib.pendingCat() : lib.addCat(catn);
            }
            dlg.dismiss();
            gsImport(b, title, author, cat);
        });
        v.addView(go, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(46)));
        showDialog(dlg);
    }

    private void gsImport(JSONObject b, String title, String author, long cat) {
        if (importing) { toast("انتظر حتى ينتهي الاستيراد الجاري"); return; }
        importing = true; importCancel = false; reportUnseen = false; importReport.clear(); importCat = cat < 0 ? lib.pendingCat() : cat; importStart = System.currentTimeMillis();
        ImportService.start(this);
        showImportStatus("📥  الشاملة الذهبية: " + shorten(title, 30));
        new Thread(() -> {
            ImportItem it = new ImportItem();
            it.file = "الشاملة الذهبية: " + title;
            it.title = title;
            String head = "📥  الشاملة الذهبية  •  " + shorten(title, 28) + "\n";
            try {
                gsWork(b, title, author, it, head);
            } catch (Throwable e) { it.error = e instanceof Exception ? netError((Exception) e) : String.valueOf(e.getMessage()); }
            addReport(it);
            runOnUiThread(this::importFinished);
        }).start();
    }

    /** عمل استيراد كتاب من الذهبية (يعمل في خيط الاستيراد، ويُستعمل للكتاب الواحد وللدفعات) */
    private void gsWork(JSONObject b, String title, String author, ImportItem it, String head) throws Exception {
            File out = new File(getCacheDir(), "gs" + System.nanoTime() + ".epub");
            Mcp.download(b.optString("fileurl").replace("com//storage", "com/storage"), out, (d, t) -> progress(head + "تنزيل EPUB  •  " + (d >> 10) + " ك.ب"));
            List<Book> got = Importer.importFile(out, safeName(title) + ".epub", x -> progress(head + x));
            //noinspection ResultOfMethodCallIgnored
            out.delete();
            for (Book bk : got) {
                bk.title = title;
                if (!author.isEmpty() && (bk.author == null || bk.author.trim().isEmpty() || bk.author.trim().equals("مجهول") || bk.author.trim().equalsIgnoreCase("unknown"))) bk.author = author;
                bk.info = (bk.info == null || bk.info.isEmpty() ? "" : bk.info + "\n") + "المصدر: المكتبة الشاملة الذهبية\nhttps://goldenshamela.com/";
                bk.source = "goldenshamela:" + b.optLong("bookid");
                it.fmt = "epub"; it.pages = bk.pages.size(); it.toc = bk.toc.size(); it.tocKind = bk.tocKind;
                it.bookId = lib.insertBook(bk, importCat, x -> progress(head + x));
                if (bk.cover != null && it.bookId > 0) {
                    try { File cf = coverFile(it.bookId); cf.getParentFile().mkdirs(); try (FileOutputStream fo = new FileOutputStream(cf)) { fo.write(bk.cover); } noCover.remove(it.bookId); } catch (Exception ignored) { }
                }
            }
    }

    // ======================================================================
    // فهرس تراث والشاملة (أرقام الكتب واحدة في الموقعين): كتب، مؤلفون، أقسام — يُنزَّل مرة ويُحدَّث كل أسبوع
    // ======================================================================
    static final class TBook { int id, author, cat, pages; String name; boolean pdf; }
    static final class TAuthor { int id; String name; int death; }
    private final Map<Integer, TBook> tBooks = new HashMap<>();
    private final Map<Integer, TAuthor> tAuthors = new HashMap<>();
    private final Map<Integer, String> tCats = new java.util.TreeMap<>();
    private final List<Integer> tCatOrder = new ArrayList<>();

    private synchronized void turathMeta() throws Exception {
        if (!tBooks.isEmpty()) return;
        File f = new File(getFilesDir(), "turath-data-v3.json");
        if (!f.exists() || System.currentTimeMillis() - f.lastModified() > 7L * 86400000L || f.length() < 100000) {
            File tmp = new File(getCacheDir(), "td.json");
            try { Mcp.download("https://files.turath.io/data-v3.json", tmp, null); if (tmp.length() > 100000) { if (f.exists()) f.delete(); tmp.renameTo(f); } }
            catch (Exception e) { if (!f.exists()) throw e; }
        }
        JSONObject d;
        try (InputStream in = new FileInputStream(f)) { d = new JSONObject(new String(readAll(in), StandardCharsets.UTF_8)); }
        JSONObject cats = d.getJSONObject("cats"), aus = d.getJSONObject("authors"), bks = d.getJSONObject("books");
        java.util.Iterator<String> it = cats.keys();
        while (it.hasNext()) { JSONObject c = cats.getJSONObject(it.next()); tCats.put(c.getInt("id"), c.optString("name")); }
        tCatOrder.clear(); tCatOrder.addAll(tCats.keySet());
        it = aus.keys();
        while (it.hasNext()) { JSONObject a = aus.getJSONObject(it.next()); TAuthor t = new TAuthor(); t.id = a.getInt("id"); t.name = a.optString("name"); t.death = a.optInt("death", 0); tAuthors.put(t.id, t); }
        it = bks.keys();
        while (it.hasNext()) {
            JSONObject b = bks.getJSONObject(it.next());
            TBook t = new TBook(); t.id = b.getInt("id"); t.name = b.optString("name"); t.author = b.optInt("author_id"); t.cat = b.optInt("cat_id"); t.pages = b.optInt("page_count"); t.pdf = b.optBoolean("has_pdf");
            tBooks.put(t.id, t);
        }
    }

    private String tAuthorName(int id) { TAuthor a = tAuthors.get(id); return a == null ? "" : a.name; }
    private String tAuthorLine(int id) { TAuthor a = tAuthors.get(id); return a == null ? "" : a.name + (a.death > 0 && a.death < 2000 ? " (ت " + arNum(a.death) + " هـ)" : ""); }

    /** يحوّل نص صفحة تراث/الشاملة (HTML خفيف) إلى متن وحاشية */
    private static String[] turathText(String html) {
        String s = html.replace("\r", "");
        s = s.replaceAll("(?is)<span[^>]*data-type=[\"']title[\"'][^>]*>(.*?)</span>", "\n$1\n");
        s = s.replaceAll("(?i)<br\\s*/?>", "\n").replaceAll("(?i)</p>", "\n");
        s = s.replaceAll("(?s)<[^>]+>", "");
        s = android.text.Html.fromHtml(s.replace("\n", "<br>")).toString();
        s = s.replaceAll("[ \\t]+\n", "\n").replaceAll("\n{3,}", "\n\n").trim();
        String body = s, foot = "";
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("\n\\s*_{5,}\\s*\n").matcher(s);
        if (m.find()) { body = s.substring(0, m.start()).trim(); foot = s.substring(m.end()).trim(); }
        return new String[]{body, foot};
    }

    private static String jsonStr(android.util.JsonReader r) throws IOException {
        android.util.JsonToken t = r.peek();
        if (t == android.util.JsonToken.NULL) { r.nextNull(); return ""; }
        if (t == android.util.JsonToken.STRING || t == android.util.JsonToken.NUMBER) return r.nextString();
        if (t == android.util.JsonToken.BOOLEAN) return String.valueOf(r.nextBoolean());
        r.skipValue();
        return "";
    }

    /** كتاب كامل من ملف تراث (نصه وصفحاته وأجزاؤه وفهرسه) — قراءة متدفقة لا تثقل الذاكرة */
    private Book turathBook(File f, int id) throws Exception {
        Book b = new Book();
        b.format = "turath";
        List<Object[]> heads = new ArrayList<>();
        try (android.util.JsonReader r = new android.util.JsonReader(new java.io.InputStreamReader(new FileInputStream(f), StandardCharsets.UTF_8))) {
            r.beginObject();
            while (r.hasNext()) {
                String k = r.nextName();
                if (k.equals("pages")) {
                    r.beginArray();
                    while (r.hasNext()) {
                        String text = "", vol = "", page = "";
                        r.beginObject();
                        while (r.hasNext()) {
                            String kk = r.nextName();
                            if (kk.equals("text")) text = jsonStr(r);
                            else if (kk.equals("vol")) vol = jsonStr(r);
                            else if (kk.equals("page")) page = jsonStr(r);
                            else r.skipValue();
                        }
                        r.endObject();
                        String[] bf = turathText(text);
                        b.addPage(vol.equals("0") ? "" : vol, page, bf[0], bf[1]);
                    }
                    r.endArray();
                } else if (k.equals("\u064B")) {
                    r.beginObject();
                    while (r.hasNext()) {
                        String kk = r.nextName();
                        if (kk.equals("\u064D")) b.title = jsonStr(r);
                        else if (kk.equals("\u0651")) b.info = jsonStr(r);
                        else r.skipValue();
                    }
                    r.endObject();
                } else if (k.equals("\u0659")) {
                    r.beginObject();
                    while (r.hasNext()) {
                        String kk = r.nextName();
                        if (kk.equals("\u065B")) {
                            r.beginArray();
                            while (r.hasNext()) {
                                String t = ""; int lv = 1, pg = 1;
                                r.beginObject();
                                while (r.hasNext()) {
                                    String x = r.nextName();
                                    if (x.equals("title")) t = jsonStr(r);
                                    else if (x.equals("level")) { try { lv = Integer.parseInt(jsonStr(r)); } catch (Exception ignored) { } }
                                    else if (x.equals("page")) { try { pg = Integer.parseInt(jsonStr(r)); } catch (Exception ignored) { } }
                                    else r.skipValue();
                                }
                                r.endObject();
                                heads.add(new Object[]{t, lv, pg});
                            }
                            r.endArray();
                        } else r.skipValue();
                    }
                    r.endObject();
                } else r.skipValue();
            }
            r.endObject();
        }
        // جزء واحد بلا ترقيم أجزاء
        boolean oneVol = true;
        String v0 = null;
        for (Book.Page p : b.pages) { if (v0 == null) v0 = p.part; else if (!v0.equals(p.part)) { oneVol = false; break; } }
        if (oneVol) for (int i = 0; i < b.pages.size(); i++) { Book.Page p = b.pages.get(i); b.pages.set(i, new Book.Page("", p.page, p.body, p.foot)); }
        for (Object[] h : heads) {
            int pg = Math.max(0, Math.min(b.pages.size() - 1, (Integer) h[2] - 1));
            String t = ((String) h[0]).trim();
            if (!t.isEmpty()) b.toc.add(new Book.Toc(pg, Math.max(1, (Integer) h[1]), t));
        }
        b.tocKind = b.toc.isEmpty() ? "auto" : "original";
        if (b.toc.isEmpty()) Importer.finish(b);
        return b;
    }

    /** تنزيل كتاب من فهرس الشاملة/تراث إلى مكتبتي */
    private void turathImport(int id, String title, String author, String catName, long cat, String via) {
        if (importing) { toast("انتظر حتى ينتهي الاستيراد الجاري"); return; }
        importing = true; importCancel = false; reportUnseen = false; importReport.clear(); importStart = System.currentTimeMillis();
        importCat = cat >= 0 ? cat : -2;
        ImportService.start(this);
        showImportStatus("📥  " + via + ": " + shorten(title, 30));
        new Thread(() -> {
            android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND);
            ImportItem it = new ImportItem();
            it.file = via + ": " + title;
            it.title = title;
            String head = "📥  " + via + "  •  " + shorten(title, 28) + "\n";
            try {
                turathWork(id, title, author, catName, cat, via, it, head);
            } catch (Throwable e) { it.error = e instanceof Exception ? netError((Exception) e) : String.valueOf(e.getMessage()); }
            addReport(it);
            runOnUiThread(this::importFinished);
        }).start();
    }

    private void turathWork(int id, String title, String author, String catName, long cat, String via, ImportItem it, String head) throws Exception {
            File out = new File(getCacheDir(), "tb" + System.nanoTime() + ".json");
            Mcp.download("https://files.turath.io/books-v3/" + id + ".json", out, (d, t) -> progress(head + "تنزيل الكتاب  •  " + (d >> 10) + " ك.ب"));
            progress(head + "قراءة الصفحات والفهرس…");
            Book bk = turathBook(out, id);
            //noinspection ResultOfMethodCallIgnored
            out.delete();
            if (bk.title == null || bk.title.isEmpty()) bk.title = title;
            bk.author = author;
            bk.info = (bk.info == null ? "" : bk.info + "\n") + "المصدر: " + via + "\nhttps://shamela.ws/book/" + id + "\nhttps://app.turath.io/book/" + id;
            bk.source = "shamela:" + id + ":";
            long c = cat;
            if (c < 0) {
                c = -1;
                if (catName != null && !catName.isEmpty()) { for (LibraryDb.Cat x : lib.cats()) if (x.name.equals(catName)) c = x.id; if (c < 0) c = lib.addCat(catName); }
                else c = lib.pendingCat();
            }
            importCat = c;
            it.fmt = "shamela"; it.pages = bk.pages.size(); it.toc = bk.toc.size(); it.tocKind = bk.tocKind;
            it.bookId = lib.insertBook(bk, c, x -> progress(head + x));
    }

    // ======================================================================
    // تنزيل كتب الشاملة الرسمية وتراث: بحث بالكتاب أو بالمؤلف، وتصفية بالأقسام
    // ======================================================================
    private static final int TRD = 32;
    private String trdQ = "";
    private int trdMode = 0, trdCat = -1, trdShown = 60, trdAuthor = -1;
    private boolean trdLoading;
    private String trdErr;

    private void openTrd(String q, int author) {
        trdQ = q == null ? "" : q; trdAuthor = author; trdShown = 60;
        navigate(new Screen(TRD));
        if (tBooks.isEmpty()) trdLoadMeta();
    }

    private void trdLoadMeta() {
        if (trdLoading) return;
        trdLoading = true; trdErr = null;
        new Thread(() -> {
            String err = null;
            try { turathMeta(); } catch (Exception e) { err = netError(e); }
            final String fe = err;
            runOnUiThread(() -> { trdLoading = false; trdErr = fe; if (current.type == TRD || current.type == XS) refreshKeepingScroll(); });
        }).start();
    }

    // فهرس تراث المحلي ينقصه بعض كتب الشاملة (مثل «سبيل الرشاد» للهلالي): نكمل من فهرس الشاملة الكامل عبر خادمها، والكتاب يُنزَّل من تراث برقمه
    private final Map<String, List<TBook>> trdExtra = new HashMap<>();
    private final Set<String> trdExtraBusy = new HashSet<>();

    private void trdFetchExtra(String q, int mode, int author) {
        final String key = mode + "|" + author + "|" + Arabic.indexForm(q);
        if (trdExtra.containsKey(key) || trdExtraBusy.contains(key) || (q.trim().isEmpty() && author <= 0)) return;
        trdExtraBusy.add(key);
        new Thread(() -> {
            List<TBook> got = trdExtraCompute(q, mode, author);
            runOnUiThread(() -> { trdExtra.put(key, got); trdExtraBusy.remove(key); if (!got.isEmpty() && (current.type == TRD || current.type == XS)) refreshKeepingScroll(); });
        }).start();
    }

    /** يحسب الكتب الناقصة (في خيط خلفي) */
    private List<TBook> trdExtraCompute(String q, int mode, int author) {
            List<TBook> got = new ArrayList<>();
            if (ShamelaWs.dir == null) ShamelaWs.dir = getFilesDir();
            try {
                TAuthor ta = author > 0 ? tAuthors.get(author) : null;
                String query = ta != null ? ta.name : q;
                JSONArray r = Researcher.shamelaFind(query, ta != null || mode == 1);
                String akey = ta != null ? Arabic.indexForm(ta.name) : "";
                for (int i = 0; i < r.length(); i++) {
                    JSONObject x = r.getJSONObject(i);
                    int id = x.optInt("book_id", x.optInt("id"));
                    if (id <= 0) continue;
                    String an = x.optString("author_name");
                    if (ta != null) { boolean all = true; for (String w : akey.split(" ")) if (!w.isEmpty() && !Arabic.indexForm(an).contains(w)) { all = false; break; } if (!all) continue; }
                    TBook t = new TBook(); t.id = id; t.name = x.optString("book_name"); t.pages = 0;
                    t.author = author > 0 ? author : extraAuthor(an);
                    if (x.optInt("cat_id") > 0 && tCats.containsKey(x.optInt("cat_id"))) t.cat = x.optInt("cat_id");
                    else for (Map.Entry<Integer, String> c : tCats.entrySet()) if (c.getValue().equals(x.optString("category"))) t.cat = c.getKey();
                    got.add(t);
                }
            } catch (Exception ignored) { }
            return got;
    }

    private synchronized int extraAuthor(String name) {
        String k = Arabic.indexForm(name);
        for (TAuthor a : tAuthors.values()) if (Arabic.indexForm(a.name).equals(k)) return a.id;
        TAuthor a = new TAuthor(); a.id = -1 - tAuthors.size(); a.name = name; tAuthors.put(a.id, a);
        return a.id;
    }

    private List<TBook> trdFilter(String q, int mode, int cat, int author) {
        String k = Arabic.indexForm(q);
        List<TBook> out = new ArrayList<>();
        List<TBook> extra = trdExtra.get(mode + "|" + author + "|" + k);
        if (extra != null) {
            Set<Integer> seen = new HashSet<>();
            for (TBook b : extra) if (!tBooks.containsKey(b.id) && seen.add(b.id) && (cat <= 0 || b.cat == cat)) out.add(b);
        }
        for (TBook b : tBooks.values()) {
            if (cat > 0 && b.cat != cat) continue;
            if (author > 0 && b.author != author) continue;
            if (!k.isEmpty()) {
                String hay = mode == 1 ? Arabic.indexForm(tAuthorName(b.author)) : Arabic.indexForm(b.name);
                boolean all = true;
                for (String w : k.split(" ")) if (!w.isEmpty() && !hay.contains(w)) { all = false; break; }
                if (!all) continue;
            }
            out.add(b);
        }
        java.util.Collections.sort(out, (x, y) -> {
            if (!k.isEmpty()) {
                boolean xs = Arabic.indexForm(mode == 1 ? tAuthorName(x.author) : x.name).startsWith(k), ys = Arabic.indexForm(mode == 1 ? tAuthorName(y.author) : y.name).startsWith(k);
                if (xs != ys) return xs ? -1 : 1;
            }
            return x.name.compareTo(y.name);
        });
        return out;
    }

    private void renderTrd() {
        headerTitle.setText("الشاملة الرسمية وتراث — تنزيل");
        TextView hint = text("كتب المكتبة الشاملة (shamela.ws) بنصوصها وأجزائها وفهارسها، وهي نفسها في تراث بأرقامها نفسها: ابحث باسم الكتاب أو المؤلف، أو صفِّ بالقسم، ثم «استيراد» فيصل الكتاب كاملًا إلى مكتبتي.", 13, muted, false);
        hint.setLineSpacing(dp(3), 1f);
        hint.setPadding(dp(4), 0, dp(4), dp(8));
        contentContainer.addView(hint);
        LinearLayout sr = newLin();
        sr.setOrientation(LinearLayout.HORIZONTAL); sr.setBaselineAligned(false);
        EditText q = dialogInput(trdMode == 0 ? "اسم الكتاب" : "اسم المؤلف", trdQ);
        q.setSingleLine(true);
        q.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH);
        TextView go = button("بحث", solid, solid, onSolid, 12, 14.5f);
        Runnable doSearch = () -> { trdQ = q.getText().toString().trim(); trdAuthor = -1; trdShown = 60; hideKeyboard(); refreshKeepingScroll(); };
        go.setOnClickListener(v -> doSearch.run());
        q.setOnEditorActionListener((v, a, e) -> { doSearch.run(); return true; });
        sr.addView(q, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        LinearLayout.LayoutParams gl = new LinearLayout.LayoutParams(dp(84), dp(46));
        gl.setMarginStart(dp(6));
        sr.addView(go, gl);
        contentContainer.addView(sr, withBottom(matchWrap(), 8));
        contentContainer.addView(segmented(new String[]{"باسم الكتاب", "باسم المؤلف"}, trdMode, i -> { trdMode = i; trdAuthor = -1; refreshKeepingScroll(); }), withBottom(matchWrap(), 6));
        TextView cat = button("القسم: " + (trdCat > 0 ? tCats.getOrDefault(trdCat, "") : "كل الأقسام") + "  ▾", card, neutralBorder, text, 10, 13.5f);
        cat.setOnClickListener(v -> {
            List<String> l = new ArrayList<>();
            List<Runnable> a = new ArrayList<>();
            l.add("كل الأقسام"); a.add(() -> { trdCat = -1; trdShown = 60; refreshKeepingScroll(); });
            for (int id : tCatOrder) { final int cid = id; l.add(tCats.get(id)); a.add(() -> { trdCat = cid; trdShown = 60; refreshKeepingScroll(); }); }
            showSheet("أقسام الشاملة", l, a);
        });
        contentContainer.addView(cat, withBottom(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(42)), 10));
        if (trdErr != null) contentContainer.addView(text("⚠ " + trdErr, 13.5f, c("#B91C1C"), false), withBottom(matchWrap(), 8));
        if (tBooks.isEmpty()) {
            TextView l = text(trdLoading ? "⏳ جارٍ تنزيل فهرس الكتب (مرة واحدة، نحو ٢ م.ب)…" : "اضغط «بحث» لتحميل فهرس الكتب", 14, muted, false);
            l.setGravity(Gravity.CENTER);
            l.setPadding(0, dp(18), 0, dp(18));
            contentContainer.addView(l);
            if (!trdLoading && trdErr == null) trdLoadMeta();
            return;
        }
        if (trdAuthor > 0) {
            TextView an = text("✍ كتب " + tAuthorLine(trdAuthor) + "   ✕", 14, ink, true);
            an.setPadding(dp(12), dp(8), dp(12), dp(8));
            an.setBackground(roundBox(soft, soft, 12));
            an.setOnClickListener(v -> { trdAuthor = -1; refreshKeepingScroll(); });
            contentContainer.addView(an, withBottom(matchWrap(), 8));
        }
        if (trdQ.isEmpty() && trdCat < 0 && trdAuthor < 0) {
            contentContainer.addView(text(arNum(tBooks.size()) + " كتابًا لـ " + arNum(tAuthors.size()) + " مؤلفًا في " + arNum(tCats.size()) + " قسمًا. ابحث أو اختر قسمًا.", 13.5f, muted, false), withBottom(matchWrap(), 8));
            return;
        }
        trdFetchExtra(trdQ, trdMode, trdAuthor);
        List<TBook> l = trdFilter(trdQ, trdMode, trdCat, trdAuthor);
        // في البحث بالمؤلف: المؤلفون أولًا
        if (trdMode == 1 && !trdQ.isEmpty() && trdAuthor < 0) {
            Set<Integer> shownA = new HashSet<>();
            int n = 0;
            for (TBook b : l) {
                if (!shownA.add(b.author) || n >= 12) continue;
                n++;
                final int aid = b.author;
                int cnt = 0; for (TBook x : tBooks.values()) if (x.author == aid) cnt++;
                TextView ar = text("✍ " + tAuthorLine(aid) + "  •  " + arNum(cnt) + " كتابًا", 14.5f, text, true);
                ar.setPadding(dp(14), dp(10), dp(14), dp(10));
                ar.setBackground(rippleBox(card, neutralBorder, 12, ink));
                ar.setOnClickListener(v -> { trdAuthor = aid; refreshKeepingScroll(); });
                contentContainer.addView(ar, withBottom(matchWrap(), 6));
            }
        }
        contentContainer.addView(text(arNum(l.size()) + " كتابًا", 12.5f, muted, false), withBottom(matchWrap(), 6));
        {
            List<BatchJob> vis = new ArrayList<>();
            for (int i = 0; i < Math.min(trdShown, l.size()); i++) vis.add(trJob(l.get(i)));
            final List<TBook> fl = l;
            String sug = trdAuthor > 0 ? tAuthorName(trdAuthor) : trdCat > 0 ? tCats.getOrDefault(trdCat, "") : trdQ;
            pickBar("المكتبة الشاملة", sug, vis, () -> { List<BatchJob> all = new ArrayList<>(); for (TBook x : fl) all.add(trJob(x)); batchDialog("المكتبة الشاملة", sug, all); });
        }
        for (int i = 0; i < Math.min(trdShown, l.size()); i++) {
            TBook b = l.get(i);
            BatchJob job = trJob(b);
            LinearLayout cd = cardBox();
            cd.addView(titleText(pickMark(job.key) + b.name, 15));
            cd.addView(text(tAuthorLine(b.author) + "  •  " + tCats.getOrDefault(b.cat, "") + "  •  " + arNum(b.pages) + " صفحة" + (b.pdf ? "  •  له مصوّر" : "") + (lib.bookBySourceExact(job.src) > 0 ? "  •  ✓ في مكتبتك" : ""), 12.5f, muted, false), withTop(matchWrap(), 3));
            cd.setOnClickListener(v -> { if (pickMode) pickToggle(job); else trdBookDialog(b); });
            contentContainer.addView(cd);
        }
        if (l.size() > trdShown) {
            TextView more = button("المزيد (" + arNum(l.size() - trdShown) + ")", card, neutralBorder, text, 12, 14.5f);
            more.setOnClickListener(v -> { trdShown += 60; refreshKeepingScroll(); });
            contentContainer.addView(more, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(46)));
        }
    }

    private void trdBookDialog(TBook b) {
        LinearLayout v = dialogBox(b.name);
        String catn = tCats.getOrDefault(b.cat, "");
        TextView info = text("المؤلف: " + tAuthorLine(b.author) + "\nالقسم: " + catn + "\n" + arNum(b.pages) + " صفحة" + (b.pdf ? "  •  له نسخة مصوّرة" : ""), 13.5f, text, false);
        info.setLineSpacing(dp(3), 1f);
        v.addView(info, withBottom(matchWrap(), 10));
        AlertDialog dlg = new AlertDialog.Builder(this).setView(wrapScroll(v)).create();
        final long[] target = {-2};
        TextView tc = button("القسم في مكتبتك: حسب قسمه (" + catn + ")", card, neutralBorder, text, 10, 13.5f);
        tc.setOnClickListener(x -> pickCategory("إلى أي قسم؟", target[0], true, cc -> { target[0] = cc; tc.setText("القسم في مكتبتك: " + lib.catName(cc)); }));
        v.addView(tc, withBottom(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(44)), 8));
        long have = lib.bookBySource("shamela:" + b.id + ":");
        TextView go = button(have > 0 ? "✓ في مكتبتك — افتحه" : "⬇ استيراد الكتاب كاملًا", solid, solid, onSolid, 10, 15);
        go.setOnClickListener(x -> {
            dlg.dismiss();
            if (have > 0) { openBook(have); return; }
            turathImport(b.id, b.name, tAuthorName(b.author), catn, target[0] == -2 ? -1 : target[0], "المكتبة الشاملة");
        });
        v.addView(go, withBottom(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(46)), 8));
        LinearLayout row = newLin();
        row.setOrientation(LinearLayout.HORIZONTAL); row.setBaselineAligned(false);
        TextView srch = button("🔎 البحث فيه", card, neutralBorder, text, 10, 13);
        srch.setOnClickListener(x -> { dlg.dismiss(); openXs(XS_SHAMELA, "", b.id, b.name); });
        TextView au = button("✍ كتب المؤلف", card, neutralBorder, text, 10, 13);
        au.setOnClickListener(x -> { dlg.dismiss(); trdAuthor = b.author; if (current.type != TRD) navigate(new Screen(TRD)); else refreshKeepingScroll(); });
        row.addView(srch, weighted(42, 0, 3));
        row.addView(au, weighted(42, 3, 0));
        v.addView(row, withBottom(matchWrap(), 6));
        LinearLayout row2 = newLin();
        row2.setOrientation(LinearLayout.HORIZONTAL); row2.setBaselineAligned(false);
        TextView sh = button("الشاملة (الموقع)", card, neutralBorder, text, 10, 13);
        sh.setOnClickListener(x -> openWebSource("https://shamela.ws/book/" + b.id, b.name));
        TextView tr = button("تراث (الموقع)", card, neutralBorder, text, 10, 13);
        tr.setOnClickListener(x -> openWebSource("https://app.turath.io/book/" + b.id, b.name));
        row2.addView(sh, weighted(42, 0, 3));
        row2.addView(tr, weighted(42, 3, 0));
        v.addView(row2);
        showDialog(dlg);
    }

    private void openBook(long id) {
        LibraryDb.BookRow br = lib.book(id);
        if (br != null) openBook(id, br.lastPg, null);
    }

    // ======================================================================
    // البحث الخارجي: واجهات بحث من التطبيق في المكتبات الكبرى، والنتائج تظهر هنا
    // ======================================================================
    private static final int EXT = 33, XS = 34, XP = 35;
    private static final int XS_SHAMELA = 0, XS_TURATH = 1, XS_ALJAM3 = 2, XS_KETAB = 3, XS_GOLDEN = 4;

    private void renderExt() {
        headerTitle.setText("البحث الخارجي");
        TextView hint = text("ابحث في المكتبات من واجهة التطبيق: في المضمون وبتحديد الكتاب والمؤلف والقسم. البحث الذكي يقدّم ما جاءت فيه كلماتك متتالية، والنتائج والصفحات تُقرأ هنا (ومعها القراءة الآلية)، ولا تخرج إلى الموقع إلا إن شئت.", 13, muted, false);
        hint.setLineSpacing(dp(3), 1f);
        hint.setPadding(dp(4), 0, dp(4), dp(10));
        contentContainer.addView(hint);
        extCard("المكتبة الشاملة (الرسمية)", "البحث في مضمون أكثر من ٨٥٠٠ كتاب، وبأسماء الكتب والمؤلفين، مع تحديد القسم والمؤلف والكتاب. الصفحة تُقرأ هنا، والكتاب يُستورد كاملًا.", "books",
                () -> openXs(XS_SHAMELA, null, 0, null));
        extCard("الشاملة الذهبية", "البحث بأسماء كتبها ومؤلفيها وتنزيلها، والبحث في المضمون عبر نصوص الشاملة (أغلب كتبها منها) بالتحديد نفسه.", "books",
                () -> openXs(XS_GOLDEN, null, 0, null));
        extCard("تراث", "البحث في المضمون بتحديد القسم والمؤلف والكتاب، وقراءة الصفحة هنا والتنقل بين صفحاتها، واستيراد الكتاب كاملًا.", "books",
                () -> openXs(XS_TURATH, null, 0, null));
        extCard("الجامع (أكثر من ٦٣ ألف كتاب)", "البحث في مضمون كتب الشاملة الوقفية والمكتبة الوقفية ومكتبة المسجد النبوي، بتحديد القسم والمؤلف والكتاب والمكتبة.", "books",
                () -> openXs(XS_ALJAM3, null, 0, null));
        extCard("جامع الكتب الإسلامية (نحو ٢٩ ألف كتاب)", "البحث بأسماء الكتب والمؤلفين وبالأقسام، وقراءة الكتاب هنا صفحة صفحة، واستيراده كاملًا.", "books",
                () -> openXs(XS_KETAB, null, 0, null));
        extCard("صفحات (هنداوي)", "البحث في كتب هنداوي المجانية بالاسم والقسم، وتُستورد EPUB بفهرسها.", "file",
                () -> { navigate(new Screen(SAF)); if (safItems.isEmpty()) safLoad(true); });
        extCard("أرشيف الإنترنت", "بحث متقدم في العنوان والمؤلف والموضوع أو داخل نصوص الكتب المصوّرة، بالعربية أو الألمانية، والمصوّر يُعرض هنا مع البحث داخله.", "cloud",
                () -> navigate(new Screen(IA)));
        contentContainer.addView(sectionLabel("المكتبات الشيعية"));
        extCard("مكتبة مدرسة الفقاهة", "البحث في مضمون كل الكتب من داخل التطبيق، وكل نتيجة تفتح صفحتها، مع فهرس المؤلفين.", "books",
                () -> navigate(new Screen(ESH)));
        extCard("مكتبة أهل البيت", "البحث في نصوصها من صفحة البحث في الموقع، داخل التطبيق بلا إعلانات.", "books",
                () -> openWebSource("https://ablibrary.net/", "مكتبة أهل البيت"));
        extCard("مكنز محيط", "مكتبة تراث أهل البيت، تُفتح داخل التطبيق.", "books",
                () -> openWebSource("https://moheet-ablibrary.net/books/", "مكنز محيط"));
    }

    private void extCard(String name, String desc, String icon, Runnable go) {
        LinearLayout c = cardBox();
        TextView t = titleText(name, 16.5f);
        t.setText(withIcon(icon, name));
        c.addView(t);
        TextView d = text(desc, 12.5f, muted, false);
        d.setLineSpacing(dp(2.5f), 1f);
        c.addView(d, withTop(matchWrap(), 4));
        c.setOnClickListener(v -> go.run());
        contentContainer.addView(c);
    }

    // حالة شاشة البحث الخارجي
    private int xsSrc = XS_SHAMELA, xsMode = 0, xsPage = 1, xsMatch = 0; // 0 ذكي، 1 مطابق، 2 كل الكلمات، 3 كما يرتّبه الموقع
    private boolean xsOpt;
    private String xsQ = "", xsErr, xsTotal = "";
    private boolean xsLoading, xsMore;
    private final List<String[]> xsItems = new ArrayList<>(); // {نوع، عنوان، سطر ثانٍ، مقتطف HTML، معرّف الكتاب، معرّف الصفحة، رابط}
    private int xsCatId = -1, xsAuthorId = -1, xsBookId = -1, xsLibId = -1;
    private String xsCatName = "", xsAuthorName = "", xsBookName = "", xsLibName = "";

    private void openXs(int src, String q, int bookId, String bookName) {
        if (xsSrc != src) { xsItems.clear(); xsCatId = xsAuthorId = xsBookId = xsLibId = -1; xsCatName = xsAuthorName = xsBookName = xsLibName = ""; xsTotal = ""; xsErr = null; xsMode = 0; }
        xsSrc = src;
        xsMatch = prefs.getInt("xs_match", 0);
        if (q != null) xsQ = q;
        if (bookId > 0) { xsBookId = bookId; xsBookName = bookName == null ? "" : bookName; xsMode = 0; }
        navigate(new Screen(XS));
        if (bookId > 0 && !xsQ.isEmpty()) xsLoad(true);
    }

    private String xsName() { return new String[]{"المكتبة الشاملة", "تراث", "الجامع", "جامع الكتب الإسلامية", "الشاملة الذهبية"}[xsSrc]; }

    private String[] xsModes() {
        switch (xsSrc) {
            case XS_KETAB: return new String[]{"أسماء الكتب", "المؤلفون"};
            default: return new String[]{"في النصوص", "أسماء الكتب", "المؤلفون"};
        }
    }

    private void renderXs() {
        headerTitle.setText("البحث في " + xsName());
        if (xsSrc == XS_GOLDEN && xsMode == 0) {
            boolean own = prefs.getBoolean("gs_own", true);
            contentContainer.addView(segmented(new String[]{"في نصوص كتب الذهبية نفسها", "عبر نصوص تراث"}, own ? 0 : 1, i -> { prefs.edit().putBoolean("gs_own", i == 0).apply(); xsItems.clear(); xsTotal = ""; xsErr = null; refreshKeepingScroll(); }), withBottom(matchWrap(), 6));
            TextView gh = text(own
                    ? "موقع الذهبية لا يتيح البحث في المضمون، فالتطبيق ينزّل كتب المؤلف أو القسم الذي تحدّده (أول ١٠ كتب، وتُحفظ مؤقتًا) ويبحث في نصوصها هنا. حدّد مؤلفًا أو قسمًا أو كتابًا من الذهبية أولًا."
                    : "النتائج هنا من نصوص «تراث» (نحو ١٠ آلاف كتاب من كتب الشاملة)، لا من بقية كتب الذهبية. للبحث في كتب الذهبية نفسها اختر «في نصوص كتب الذهبية نفسها».", 12, muted, false);
            gh.setLineSpacing(dp(2), 1f);
            gh.setPadding(dp(4), 0, dp(4), dp(8));
            contentContainer.addView(gh);
            if (own) {
                HorizontalScrollView hs = new HorizontalScrollView(this);
                hs.setHorizontalScrollBarEnabled(false);
                LinearLayout fr = newLin();
                fr.setOrientation(LinearLayout.HORIZONTAL); fr.setBaselineAligned(false);
                fr.addView(xsChip("مؤلف الذهبية", gsxAuthor, () -> inputDialog("مؤلف في الذهبية", "اسم المؤلف أو جزء منه", gsxAuthor, n -> { gsxAuthor = n.trim(); refreshKeepingScroll(); if (!xsQ.isEmpty()) xsLoad(true); }), () -> gsxAuthor = ""));
                fr.addView(xsChip("قسم الذهبية", gsxCatName, this::gsxPickCat, () -> { gsxCat = -1; gsxCatName = ""; }));
                fr.addView(xsChip("كتاب الذهبية", gsxBook, () -> inputDialog("كتاب في الذهبية", "اسم الكتاب أو جزء منه", gsxBook, n -> { gsxBook = n.trim(); refreshKeepingScroll(); if (!xsQ.isEmpty()) xsLoad(true); }), () -> gsxBook = ""));
                hs.addView(fr);
                contentContainer.addView(hs, withBottom(matchWrap(), 8));
            }
        }
        String[] modes = xsModes();
        if (xsMode >= modes.length) xsMode = 0;
        boolean content = xsSrc != XS_KETAB && xsMode == 0;
        LinearLayout sr = newLin();
        sr.setOrientation(LinearLayout.HORIZONTAL); sr.setBaselineAligned(false);
        EditText q = dialogInput(content ? "كلمة أو عبارة في نصوص الكتب" : xsMode == modes.length - 1 ? "اسم المؤلف" : "اسم الكتاب", xsQ);
        q.setSingleLine(true);
        q.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH);
        TextView go = button("بحث", solid, solid, onSolid, 12, 14.5f);
        Runnable doSearch = () -> { xsQ = q.getText().toString().trim(); hideKeyboard(); xsLoad(true); };
        go.setOnClickListener(v -> doSearch.run());
        q.setOnEditorActionListener((v, a, e) -> { doSearch.run(); return true; });
        sr.addView(q, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        LinearLayout.LayoutParams gl = new LinearLayout.LayoutParams(dp(84), dp(46));
        gl.setMarginStart(dp(6));
        sr.addView(go, gl);
        contentContainer.addView(sr, withBottom(matchWrap(), 8));
        contentContainer.addView(segmented(modes, xsMode, i -> { xsMode = i; xsItems.clear(); xsTotal = ""; xsMore = false; refreshKeepingScroll(); if (!xsQ.isEmpty()) xsLoad(true); }), withBottom(matchWrap(), 6));
        if (content) {
            TextView ot = text((xsOpt ? "▾ " : "◂ ") + "خيارات البحث: " + new String[]{"ذكي (المتتالية أولًا)", "مطابق", "كل الكلمات", "ترتيب الموقع"}[xsMatch], 13.5f, text, true);
            ot.setPadding(dp(4), dp(4), dp(4), dp(6));
            ot.setOnClickListener(v -> { xsOpt = !xsOpt; refreshKeepingScroll(); });
            contentContainer.addView(ot);
            if (xsOpt) {
                contentContainer.addView(segmented(new String[]{"ذكي", "مطابق", "كل الكلمات", "ترتيب الموقع"}, xsMatch, i -> { xsMatch = i; prefs.edit().putInt("xs_match", i).apply(); refreshKeepingScroll(); if (!xsQ.isEmpty()) xsLoad(true); }), withBottom(matchWrap(), 4));
                TextView h = text(new String[]{
                        "ذكي (الافتراضي): يجلب عدة دفعات ويقدّم النتائج التي جاءت فيها كلماتك متتالية كما كتبتها، ثم الأقرب فالأقرب.",
                        "مطابق: لا يعرض إلا ما جاءت فيه كلماتك متصلة متتالية بترتيبها (يتجاهل التشكيل والهمزات).",
                        "كل الكلمات: كل كلماتك موجودة ولو متفرقة، مع تقديم المتتالية.",
                        "ترتيب الموقع: النتائج كما يرتّبها الموقع نفسه بلا إعادة ترتيب."}[xsMatch], 12, muted, false);
                h.setLineSpacing(dp(2), 1f);
                h.setPadding(dp(4), 0, dp(4), dp(8));
                contentContainer.addView(h);
            }
            // التصفية: القسم، والمؤلف، والكتاب (والمكتبة في الجامع)
            if (!(xsSrc == XS_GOLDEN && prefs.getBoolean("gs_own", true))) {
            HorizontalScrollView hs = new HorizontalScrollView(this);
            hs.setPadding(0, dp(2), 0, dp(4));
            hs.setClipToPadding(false);
            hs.setHorizontalScrollBarEnabled(false);
            LinearLayout fr = newLin();
            fr.setOrientation(LinearLayout.HORIZONTAL); fr.setBaselineAligned(false);
            fr.addView(xsChip("القسم", xsCatName, () -> xsPickCat(), () -> { xsCatId = -1; xsCatName = ""; }));
            fr.addView(xsChip("المؤلف", xsAuthorName, () -> xsPickNamed(true), () -> { xsAuthorId = -1; xsAuthorName = ""; }));
            fr.addView(xsChip("الكتاب", xsBookName, () -> xsPickNamed(false), () -> { xsBookId = -1; xsBookName = ""; }));
            if (xsSrc == XS_ALJAM3) fr.addView(xsChip("المكتبة", xsLibName, this::xsPickLib, () -> { xsLibId = -1; xsLibName = ""; }));
            hs.addView(fr);
            contentContainer.addView(hs, withBottom(matchWrap(), 8));
            }
        } else if (xsSrc == XS_KETAB) {
            LinearLayout kr = newLin();
            kr.setOrientation(LinearLayout.HORIZONTAL); kr.setBaselineAligned(false);
            kr.addView(xsChip("القسم", xsCatName, () -> xsPickCat(), () -> { xsCatId = -1; xsCatName = ""; }));
            contentContainer.addView(kr, withBottom(matchWrap(), 8));
        }
        if (!xsTotal.isEmpty()) contentContainer.addView(text(xsTotal, 12.5f, muted, false), withBottom(matchWrap(), 6));
        if (xsErr != null) contentContainer.addView(text("⚠ " + xsErr, 13.5f, c("#B91C1C"), false), withBottom(matchWrap(), 8));
        List<BatchJob> xsVisible = new ArrayList<>();
        Map<String[], BatchJob> xsJobs = new HashMap<>();
        if (!content) for (String[] it : xsItems) { BatchJob j = xsJob(it); if (j != null) { xsVisible.add(j); xsJobs.put(it, j); } }
        if (!xsVisible.isEmpty() || pickMode) pickBar(xsName(), !xsAuthorName.isEmpty() ? xsAuthorName : !xsCatName.isEmpty() ? xsCatName : xsQ, xsVisible, xsVisible.isEmpty() ? null : this::xsLoadAll);
        boolean gsAuth = false;
        for (String[] it : xsItems) {
            BatchJob job = xsJobs.get(it);
            LinearLayout cd = cardBox();
            cd.addView(titleText((job != null ? pickMark(job.key) : "") + it[1], 15));
            String sub = it[2];
            if ("gsbook".equals(it[0])) {
                try { long gid = Long.parseLong(it[4]); String au = gsAuthors.get(gid); if (au == null) gsAuth = true; else if (!au.isEmpty() && !sub.contains(au)) sub = "✍ " + au + sub; } catch (Exception ignored) { }
            }
            if (job != null && job.src != null && lib.bookBySourceExact(job.src) > 0) sub = sub + "  •  ✓ في مكتبتك";
            if (!sub.isEmpty()) cd.addView(text(sub, 12.5f, muted, false), withTop(matchWrap(), 2));
            if (!it[3].isEmpty()) {
                TextView sn = text("", 14.5f, text, false);
                sn.setText(markSnippet(it[3]));
                sn.setLineSpacing(dp(4), 1f);
                if (readingFace != null) sn.setTypeface(readingFace);
                cd.addView(sn, withTop(matchWrap(), 6));
            }
            cd.setOnClickListener(v -> { if (pickMode && job != null) pickToggle(job); else xsOpen(it); });
            contentContainer.addView(cd);
        }
        if (gsAuth) {
            List<JSONObject> need = new ArrayList<>();
            for (String[] it : xsItems) if ("gsbook".equals(it[0])) try { need.add(new JSONObject().put("bookid", Long.parseLong(it[4]))); } catch (Exception ignored) { }
            gsFillAuthors(need);
        }
        if (xsLoading) {
            TextView l = text("⏳ جارٍ البحث في " + xsName() + "…", 14, muted, false);
            l.setGravity(Gravity.CENTER);
            l.setPadding(0, dp(16), 0, dp(16));
            contentContainer.addView(l);
        } else if (xsMore) {
            TextView more = button("المزيد", card, neutralBorder, text, 12, 14.5f);
            more.setOnClickListener(v -> xsLoad(false));
            contentContainer.addView(more, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(46)));
        } else if (xsItems.isEmpty() && xsErr == null) {
            TextView e = text(content ? "اكتب كلمة أو عبارة، وحدّد إن شئت القسم أو المؤلف أو الكتاب." : "اكتب الاسم ثم «بحث».", 14, muted, false);
            e.setGravity(Gravity.CENTER);
            e.setPadding(0, dp(20), 0, 0);
            contentContainer.addView(e);
        }
    }

    private View xsChip(String label, String val, Runnable pick, Runnable clear) {
        boolean on = val != null && !val.isEmpty();
        TextView t = button(on ? label + ": " + shorten(val, 22) + "  ✕" : label + " ▾", on ? soft : card, on ? accent : neutralBorder, on ? onSoft : text, 16, 13);
        t.setPadding(dp(14), 0, dp(14), 0);
        t.setOnClickListener(v -> { if (on) { clear.run(); refreshKeepingScroll(); if (!xsQ.isEmpty()) xsLoad(true); } else pick.run(); });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(38));
        lp.setMarginEnd(dp(6));
        t.setLayoutParams(lp);
        return t;
    }

    /** مقتطف فيه <em> أو {{{ }}} أو <mark> ← نص بتلوين الكلمات المطابقة */
    private CharSequence markSnippet(String html) {
        String s = html.replace("{{{", "<em>").replace("}}}", "</em>").replace("<mark>", "<em>").replace("</mark>", "</em>");
        s = s.replaceAll("(?i)<(?!/?em\\b)[^>]*>", " ");
        SpannableStringBuilder b = new SpannableStringBuilder();
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("(?is)<em>(.*?)</em>").matcher(s);
        int last = 0;
        while (m.find()) {
            b.append(ent(s.substring(last, m.start())));
            int st = b.length();
            b.append(ent(m.group(1)));
            b.setSpan(new BackgroundColorSpan(mark), st, b.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            b.setSpan(new ForegroundColorSpan(onMark), st, b.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            last = m.end();
        }
        b.append(ent(s.substring(last)));
        return b;
    }

    /** فك رموز HTML مع حفظ المسافات في الطرفين (fromHtml يحذفها فتلتصق الكلمات المظللة) */
    private static String ent(String s) {
        s = s.replace("\n", " ").replace("\r", " ");
        if (s.trim().isEmpty()) return s.isEmpty() ? "" : " ";
        String lead = Character.isWhitespace(s.charAt(0)) ? " " : "", tail = Character.isWhitespace(s.charAt(s.length() - 1)) ? " " : "";
        return lead + android.text.Html.fromHtml(s).toString().trim() + tail;
    }

    private static String enc(String s) { try { return java.net.URLEncoder.encode(s, "UTF-8"); } catch (Exception e) { return s; } }

    private void xsLoad(boolean reset) {
        if (xsLoading) return;
        if (xsQ.isEmpty() && !(xsSrc == XS_KETAB && xsCatId > 0)) { toast("اكتب كلمة للبحث"); return; }
        if (reset) { xsItems.clear(); xsPage = 1; xsTotal = ""; }
        xsLoading = true; xsErr = null;
        if (current.type == XS) refreshKeepingScroll();
        final int pg0 = xsPage, src = xsSrc, mode = xsMode, match = xsMatch;
        final String q0 = xsQ;
        final boolean content = src != XS_KETAB && mode == 0;
        // «مطابق»: العبارة تُرسل بين علامتي تنصيص إلى المحركات التي تفهمها
        final String q = content && match == 1 && !q0.startsWith("\"") && q0.contains(" ") && src != XS_SHAMELA ? "\"" + q0 + "\"" : q0;
        new Thread(() -> {
            List<String[]> got = new ArrayList<>();
            String err = null, total = null;
            boolean more = false;
            int pg = pg0;
            try {
                // البحث الذكي يجلب عدة صفحات ثم يقدّم ما فيه الكلمات متتالية
                int pages = content && match != 3 ? 3 : 1;
                for (int i = 0; i < pages; i++) {
                    Object[] r = xsFetch(src, mode, q, pg);
                    @SuppressWarnings("unchecked") List<String[]> g = (List<String[]>) r[0];
                    got.addAll(g);
                    if (r[1] != null) total = (String) r[1];
                    more = (Boolean) r[2];
                    pg++;
                    if (!more || g.isEmpty()) break;
                }
                if (content && match == 1) { // مطابق: لا يبقى إلا ما فيه العبارة متصلة
                    List<String[]> keep = new ArrayList<>();
                    for (String[] it : got) if (phraseScore(it[3] + " " + it[1], q0) >= 1000) keep.add(it);
                    got.clear(); got.addAll(keep);
                }
                if (got.isEmpty() && pg0 == 1) err = content && match == 1 ? "لا نتائج مطابقة متصلة في هذه الدفعة — جرّب «ذكي» أو «المزيد»" : "لا نتائج";
            } catch (Exception e) { err = netError(e); }
            final String fe = err, ft = total;
            final boolean fm = more;
            final int npg = pg;
            runOnUiThread(() -> {
                xsLoading = false; xsErr = fe; xsItems.addAll(got); xsMore = fm; if (ft != null) xsTotal = ft; xsPage = npg;
                if (content && match != 3) rankByPhrase(xsItems, q0);
                if (current.type == XS) refreshKeepingScroll();
            });
        }).start();
    }

    /** درجة المطابقة: العبارة كاملة متصلة أولًا، ثم أطول سلسلة من الكلمات المتتالية، ثم عدد الكلمات الموجودة */
    static int phraseScore(String hay, String q) {
        String h = " " + Arabic.indexForm(hay.replaceAll("<[^>]+>", " ").replace("{{{", " ").replace("}}}", " ")).replaceAll("\\s+", " ") + " ";
        String[] w = Arabic.indexForm(q.replace("\"", " ")).trim().split("\\s+");
        if (w.length == 0 || w[0].isEmpty()) return 0;
        String full = " " + android.text.TextUtils.join(" ", w) + " ";
        if (h.contains(full)) return 1000 + w.length;
        int best = 0, present = 0;
        for (String x : w) if (h.contains(" " + x + " ") || h.contains(x)) present++;
        for (int i = 0; i < w.length; i++)
            for (int j = w.length; j > i + best; j--) {
                StringBuilder sb = new StringBuilder(" ");
                for (int k = i; k < j; k++) sb.append(w[k]).append(' ');
                if (h.contains(sb.toString())) { best = j - i; break; }
            }
        return best * 50 + present;
    }

    private static void rankByPhrase(List<String[]> items, String q) {
        final Map<String[], Integer> sc = new HashMap<>();
        for (String[] it : items) sc.put(it, phraseScore(it[3] + " " + it[1], q));
        java.util.Collections.sort(items, (x, y) -> sc.get(y) - sc.get(x)); // ترتيب ثابت: يحفظ ترتيب الموقع عند التساوي
    }

    /** دفعة واحدة من نتائج مصدر: {نتائج، العدد، هل بعدها المزيد} */
    private Object[] xsFetch(int src, int mode, String q, int pg) throws Exception {
        List<String[]> got = new ArrayList<>();
        String total = null;
        boolean more = false;
            if (src == XS_GOLDEN && mode == 0 && prefs.getBoolean("gs_own", true)) {
                if (pg > 1) return new Object[]{got, null, false};
                return gsxSearch(q);
            }
            if (src == XS_SHAMELA && mode == 0) {
                StringBuilder f = new StringBuilder("term=").append(enc(q)).append("&page=").append(pg);
                if (xsCatId > 0) f.append("&aqsam%5B%5D=").append(xsCatId);
                if (xsAuthorId > 0) f.append("&authors%5B%5D=").append(xsAuthorId);
                if (xsBookId > 0) f.append("&books%5B%5D=").append(xsBookId);
                String h = Mcp.page("https://shamela.ws/ajax/search", f.toString());
                java.util.regex.Matcher m = java.util.regex.Pattern.compile("(?s)<article class=\"srch-result\">(.*?)</article>").matcher(h);
                while (m.find()) {
                    String a = m.group(1);
                    String href = xre(a, "href=\"(https://shamela.ws/book/[0-9]+/[0-9]+)\"");
                    String title = strip(xre(a, "(?s)<span class=\"text-primaryy\">(.*?)</span>"));
                    String author = strip(xre(a, "(?s)<span class=\"text-gray\">\\[(.*?)\\]</span>"));
                    String ref = strip(xre(a, "(?s)srch-page-ref\">(.*?)</span>"));
                    String snip = xre(a, "(?s)<span class=\"srch-snippet-text\">(.*?)</span>\\s*<button");
                    String[] ids = href.replace("https://shamela.ws/book/", "").split("/");
                    got.add(new String[]{"sh", title, author + "  " + ref, snip, ids.length > 0 ? ids[0] : "", ids.length > 1 ? ids[1] : "", href});
                }
                String c = xre(h, "النتائج ([0-9]+) إلى ([0-9]+)");
                total = c.isEmpty() ? null : "النتائج حتى " + arNum(pg * 10);
                more = got.size() >= 10;
                } else if (src == XS_GOLDEN && mode > 0) {
                    StringBuilder u = new StringBuilder(GS_API + "/guest/book?page=" + pg);
                    u.append(mode == 1 ? "&filter%5Bbookname%5D=" : "&filter%5Bauthor.authorname%5D=").append(java.net.URLEncoder.encode(q.replace("\"", ""), "UTF-8").replace("+", "%20"));
                    JSONArray a = gsData(new JSONObject(Mcp.page(u.toString(), null)));
                    for (int i = 0; i < a.length(); i++) {
                        JSONObject b = a.getJSONObject(i);
                        JSONArray au = b.optJSONArray("author");
                        String an = au != null && au.length() > 0 && au.optJSONObject(0) != null ? au.optJSONObject(0).optString("authorname") : "";
                        got.add(new String[]{"gsbook", b.optString("bookname"), an + "  •  EPUB", "", String.valueOf(b.optLong("bookid")), "", b.toString()});
                    }
                    more = a.length() >= 10;
                } else if (src == XS_SHAMELA || src == XS_TURATH) {
                turathMeta();
                if (mode == 2) {
                    String k = Arabic.indexForm(q);
                    for (TAuthor a : tAuthors.values()) {
                        String n = Arabic.indexForm(a.name);
                        boolean all = true;
                        for (String w : k.split(" ")) if (!w.isEmpty() && !n.contains(w)) { all = false; break; }
                        if (!all) continue;
                        int cnt = 0; for (TBook x : tBooks.values()) if (x.author == a.id) cnt++;
                        got.add(new String[]{"author", "✍ " + tAuthorLine(a.id), arNum(cnt) + " كتابًا — اضغط لتحديده في البحث أو لعرض كتبه", "", "", String.valueOf(a.id), ""});
                        if (got.size() >= 80) break;
                    }
                } else {
                    String xk = "0|" + xsAuthorId + "|" + Arabic.indexForm(q);
                    if (!trdExtra.containsKey(xk)) { List<TBook> ex = trdExtraCompute(q, 0, xsAuthorId); synchronized (trdExtra) { trdExtra.put(xk, ex); } }
                    for (TBook b : trdFilter(q, 0, xsCatId, xsAuthorId)) {
                        got.add(new String[]{"book", b.name, tAuthorLine(b.author) + "  •  " + tCats.getOrDefault(b.cat, "") + "  •  " + arNum(b.pages) + " صفحة", "", String.valueOf(b.id), "", ""});
                        if (got.size() >= 120) break;
                    }
                }
                total = arNum(got.size()) + (got.size() >= 80 ? "+" : "") + " نتيجة";
            } else if (src == XS_TURATH) {
                // (لا يصل إلى هنا: البحث في النصوص في الفرع التالي)
            } else if (src == XS_ALJAM3) {
                if (mode == 0) {
                    JSONObject a = new JSONObject().put("q", q).put("page", pg).put("per_page", 20);
                    if (xsCatId > 0) a.put("category_id", xsCatId);
                    if (xsAuthorId > 0) a.put("author_id", xsAuthorId);
                    if (xsBookId > 0) a.put("book_id", xsBookId);
                    if (xsLibId > 0) a.put("library_id", xsLibId);
                    JSONObject r = Mcp.call(Mcp.ALJAM3, "search", a);
                    JSONArray rs = r.optJSONArray("results");
                    if (rs != null) for (int i = 0; i < rs.length(); i++) {
                        JSONObject x = rs.getJSONObject(i), bk = x.optJSONObject("book");
                        if (bk == null) continue;
                        JSONObject au = bk.optJSONObject("author"), lb = bk.optJSONObject("library");
                        got.add(new String[]{"aj", bk.optString("title"), (au == null ? "" : au.optString("name")) + (lb == null ? "" : "  •  " + lb.optString("name")) + "  •  صفحة " + x.optInt("page_number"),
                                android.text.TextUtils.htmlEncode(x.optString("excerpt")).replace("\r\n", " "), String.valueOf(bk.optLong("id")), x.optLong("file_id") + ":" + x.optInt("page_number"), x.optString("url")});
                    }
                    JSONObject pgn = r.optJSONObject("pagination");
                    more = pgn != null && pgn.optInt("next_page", 0) > 0;
                    if (pgn != null && pgn.has("total")) total = arNum(pgn.optInt("total")) + " نتيجة";
                } else if (mode == 1) {
                    JSONObject a = new JSONObject().put("q", q).put("page", pg).put("per_page", 20);
                    if (xsCatId > 0) a.put("category_id", xsCatId);
                    JSONObject r = Mcp.call(Mcp.ALJAM3, "list_books", a);
                    JSONArray rs = r.optJSONArray("books");
                    if (rs != null) for (int i = 0; i < rs.length(); i++) {
                        JSONObject bk = rs.getJSONObject(i), au = bk.optJSONObject("author"), ct = bk.optJSONObject("category");
                        got.add(new String[]{"ajbook", bk.optString("title"), (au == null ? "" : au.optString("name")) + (ct == null ? "" : "  •  " + ct.optString("name")) + "  •  " + arNum(bk.optInt("pages_count")) + " صفحة", "", String.valueOf(bk.optLong("id")), "", bk.optString("url")});
                    }
                    JSONObject pgn = r.optJSONObject("pagination");
                    more = pgn != null && pgn.optInt("next_page", 0) > 0;
                } else {
                    JSONObject r = Mcp.call(Mcp.ALJAM3, "list_authors", new JSONObject().put("q", q).put("page", pg).put("per_page", 20));
                    JSONArray rs = r.optJSONArray("authors");
                    if (rs != null) for (int i = 0; i < rs.length(); i++) {
                        JSONObject au = rs.getJSONObject(i);
                        got.add(new String[]{"ajauthor", "✍ " + au.optString("name"), au.has("books_count") ? arNum(au.optInt("books_count")) + " كتابًا" : "اضغط لتحديده في البحث", "", "", String.valueOf(au.optLong("id")), ""});
                    }
                    JSONObject pgn = r.optJSONObject("pagination");
                    more = pgn != null && pgn.optInt("next_page", 0) > 0;
                }
            } else if (src == XS_KETAB) {
                String u = mode == 1 ? KT + "/authors?q=" + enc(q) + "&page=" + pg
                        : KT + "/books?" + (q.isEmpty() ? "" : "q=" + enc(q) + "&") + (xsCatId > 0 ? "categories%5B%5D=" + xsCatId + "&" : "") + "page=" + pg;
                JSONObject r = new JSONObject(Mcp.page(u, null));
                JSONArray rs = r.optJSONArray("data");
                if (rs != null) for (int i = 0; i < rs.length(); i++) {
                    JSONObject x = rs.getJSONObject(i);
                    if (mode == 1) got.add(new String[]{"ktauthor", "✍ " + strip(x.optString("name")), shorten(x.optString("long_name"), 120), "", "", String.valueOf(x.optLong("id")), "https://ketabonline.com/ar/authors/" + x.optLong("id")});
                    else {
                        JSONArray sv = x.optJSONArray("services");
                        if (sv != null && sv.toString().contains("translation")) continue;
                        JSONArray aus = x.optJSONArray("authors");
                        String an = aus != null && aus.length() > 0 && aus.optJSONObject(0) != null ? aus.optJSONObject(0).optString("name") : "";
                        got.add(new String[]{"ktbook", strip(x.optString("title")), (an.isEmpty() ? "جامع الكتب الإسلامية" : an) + (x.optInt("pages_count") > 0 ? "  •  " + arNum(x.optInt("pages_count")) + " صفحة" : ""), "", String.valueOf(x.optLong("id")), "", "https://ketabonline.com/ar/books/" + x.optLong("id")});
                    }
                }
                JSONObject meta = r.optJSONObject("meta");
                more = meta != null ? meta.optInt("current_page") < meta.optInt("last_page") : rs != null && rs.length() >= 10;
                if (meta != null && meta.has("total")) total = arNum(meta.optInt("total")) + " نتيجة";
            }
                if ((src == XS_TURATH || src == XS_GOLDEN) && mode == 0) {
                StringBuilder u = new StringBuilder("https://api.turath.io/search?q=").append(enc(q)).append("&ver=3&page=").append(pg);
                if (xsCatId > 0) u.append("&cat_id=").append(xsCatId);
                if (xsAuthorId > 0) u.append("&author_id=").append(xsAuthorId);
                if (xsBookId > 0) u.append("&book_id=").append(xsBookId);
                JSONObject r = new JSONObject(Mcp.page(u.toString(), null));
                JSONArray rs = r.optJSONArray("data");
                if (rs != null) for (int i = 0; i < rs.length(); i++) {
                    JSONObject x = rs.getJSONObject(i);
                    JSONObject meta = new JSONObject(x.optString("meta", "{}"));
                    String loc = (meta.optString("vol").isEmpty() || meta.optString("vol").equals("0") ? "" : "ج " + meta.optString("vol") + "، ") + "ص " + meta.optString("page");
                    JSONArray hd = meta.optJSONArray("headings");
                    String chap = hd != null && hd.length() > 0 ? "  •  " + hd.optString(hd.length() - 1) : "";
                    got.add(new String[]{"tr", meta.optString("book_name"), meta.optString("author_name") + "  •  " + loc + chap, x.optString("snip", x.optString("text")), String.valueOf(x.optInt("book_id")), String.valueOf(meta.optInt("page_id")), ""});
                }
                total = arNum(r.optInt("count")) + " صفحة مطابقة";
                more = pg * 10 < r.optInt("count") && rs != null && rs.length() > 0;
            }
        return new Object[]{got, total, more};
    }

    private static String xre(String s, String re) {
        java.util.regex.Matcher m = java.util.regex.Pattern.compile(re).matcher(s);
        return m.find() ? (m.groupCount() > 0 ? m.group(1) : m.group()) : "";
    }

    private static String strip(String h) { return android.text.Html.fromHtml(h.replaceAll("<[^>]+>", "")).toString().replaceAll("\\s+", " ").trim(); }

    /** فتح نتيجة: نص الصفحة يُقرأ داخل التطبيق، والمؤلف أو الكتاب يصير تصفية */
    private void xsOpen(String[] it) {
        switch (it[0]) {
            case "sh": openXp(XS_SHAMELA, it[4], it[5], it[1], it[2]); break;
            case "tr": openXp(XS_TURATH, it[4], it[5], it[1], it[2]); break;
            case "aj": openXp(XS_ALJAM3, it[4], it[5], it[1], it[2]); break;
            case "book": {
                TBook b = tBooks.get(Integer.parseInt(it[4]));
                if (b != null) trdBookDialog(b);
                break;
            }
            case "author": {
                int aid = Integer.parseInt(it[5]);
                List<String> l = new ArrayList<>();
                List<Runnable> a = new ArrayList<>();
                l.add("🔎 البحث في كتبه (حدّده في البحث في النصوص)");
                a.add(() -> { xsAuthorId = aid; xsAuthorName = tAuthorName(aid); xsMode = 0; xsItems.clear(); refreshKeepingScroll(); if (!xsQ.isEmpty()) xsLoad(true); });
                l.add("📚 كتبه (للقراءة أو التنزيل)");
                a.add(() -> { trdAuthor = aid; trdQ = ""; trdCat = -1; navigate(new Screen(TRD)); });
                showSheet(tAuthorName(aid), l, a);
                break;
            }
            case "ajauthor": xsAuthorId = Integer.parseInt(it[5]); xsAuthorName = it[1].replace("✍ ", ""); xsMode = 0; xsItems.clear(); refreshKeepingScroll(); if (!xsQ.isEmpty()) xsLoad(true); break;
            case "ajbook": {
                List<String> l = new ArrayList<>();
                List<Runnable> a = new ArrayList<>();
                l.add("🔎 البحث في هذا الكتاب");
                a.add(() -> { xsBookId = Integer.parseInt(it[4]); xsBookName = it[1]; xsMode = 0; xsItems.clear(); refreshKeepingScroll(); });
                l.add("⬇ استيراده إلى مكتبتي");
                a.add(() -> aj3Book(Long.parseLong(it[4])));
                l.add("صفحة الكتاب في الجامع");
                a.add(() -> openWebSource(it[6], it[1]));
                showSheet(it[1], l, a);
                break;
            }
            case "gsbook": try { gsBookDialog(new JSONObject(it[6])); } catch (Exception ignored) { } break;
            case "gsx": gsxPage(it); break;
            case "ktbook": ketabBookDialog(Long.parseLong(it[4]), it[1], it[2]); break;
            case "ktauthor": { xsMode = 0; xsQ = it[1].replace("✍ ", ""); xsItems.clear(); refreshKeepingScroll(); xsLoad(true); break; }
            case "kt": openXp(XS_KETAB, it[4], it[5], it[1], it[2]); break;
        }
    }

    private void xsPickCat() {
        if (xsSrc == XS_SHAMELA || xsSrc == XS_TURATH || xsSrc == XS_GOLDEN) {
            busyDialog("جارٍ جلب الأقسام…", () -> { turathMeta(); return null; }, o -> {
                List<String> l = new ArrayList<>();
                List<Runnable> a = new ArrayList<>();
                for (int id : tCatOrder) { final int cid = id; l.add(tCats.get(id)); a.add(() -> { xsCatId = cid; xsCatName = tCats.get(cid); refreshKeepingScroll(); if (!xsQ.isEmpty()) xsLoad(true); }); }
                showSheet("الأقسام", l, a);
            });
        } else if (xsSrc == XS_ALJAM3) {
            busyDialog("جارٍ جلب الأقسام…", () -> {
                JSONArray all = new JSONArray();
                for (int p = 1; p <= 8; p++) {
                    JSONObject r = Mcp.call(Mcp.ALJAM3, "list_categories", new JSONObject().put("page", p).put("per_page", 100));
                    JSONArray cs = r.optJSONArray("categories");
                    if (cs != null) for (int i = 0; i < cs.length(); i++) all.put(cs.get(i));
                    JSONObject pg = r.optJSONObject("pagination");
                    if (pg == null || pg.optInt("next_page", 0) == 0) break;
                }
                return all;
            }, o -> {
                JSONArray cs = (JSONArray) o;
                List<String> l = new ArrayList<>();
                List<Runnable> a = new ArrayList<>();
                for (int i = 0; i < cs.length(); i++) {
                    JSONObject c = cs.optJSONObject(i);
                    if (c == null) continue;
                    l.add(c.optString("name") + (c.has("books_count") ? "  (" + arNum(c.optInt("books_count")) + ")" : ""));
                    a.add(() -> { xsCatId = (int) c.optLong("id"); xsCatName = c.optString("name"); refreshKeepingScroll(); if (!xsQ.isEmpty()) xsLoad(true); });
                }
                showSheet("أقسام الجامع", l, a);
            });
        } else {
            busyDialog("جارٍ جلب الأقسام…", () -> new JSONObject(Mcp.page("https://backend.ketabonline.com/api/v2/categories", null)).optJSONArray("data"), o -> {
                JSONArray cs = (JSONArray) o;
                List<String> l = new ArrayList<>();
                List<Runnable> a = new ArrayList<>();
                if (cs != null) for (int i = 0; i < cs.length(); i++) {
                    JSONObject c = cs.optJSONObject(i);
                    if (c == null) continue;
                    l.add(c.optString("name") + "  (" + arNum(c.optInt("books_count")) + ")");
                    a.add(() -> { xsCatId = (int) c.optLong("id"); xsCatName = c.optString("name"); xsMode = 0; xsLoad(true); });
                }
                showSheet("أقسام جامع الكتب", l, a);
            });
        }
    }

    /** تحديد مؤلف أو كتاب للتصفية: يُكتب جزء من الاسم فتظهر المطابقات */
    private void xsPickNamed(boolean author) {
        inputDialog(author ? "تحديد المؤلف" : "تحديد الكتاب", author ? "جزء من اسم المؤلف" : "جزء من اسم الكتاب", "", nm -> busyDialog("جارٍ البحث…", () -> {
            List<String[]> out = new ArrayList<>();
            if (xsSrc == XS_SHAMELA || xsSrc == XS_TURATH || xsSrc == XS_GOLDEN) {
                turathMeta();
                String k = Arabic.indexForm(nm);
                if (author) { for (TAuthor a : tAuthors.values()) if (Arabic.indexForm(a.name).contains(k)) { out.add(new String[]{String.valueOf(a.id), tAuthorLine(a.id)}); if (out.size() > 60) break; } }
                else for (TBook b : trdFilter(nm, 0, xsCatId, xsAuthorId)) { out.add(new String[]{String.valueOf(b.id), b.name + " — " + tAuthorName(b.author)}); if (out.size() > 60) break; }
            } else if (xsSrc == XS_ALJAM3) {
                JSONObject r = Mcp.call(Mcp.ALJAM3, author ? "list_authors" : "list_books", new JSONObject().put("q", nm).put("per_page", 20));
                JSONArray rs = r.optJSONArray(author ? "authors" : "books");
                if (rs != null) for (int i = 0; i < rs.length(); i++) {
                    JSONObject x = rs.getJSONObject(i);
                    JSONObject au = x.optJSONObject("author");
                    out.add(new String[]{String.valueOf(x.optLong("id")), author ? x.optString("name") : x.optString("title") + (au == null ? "" : " — " + au.optString("name"))});
                }
            }
            return out;
        }, o -> {
            @SuppressWarnings("unchecked") List<String[]> l0 = (List<String[]>) o;
            if (l0.isEmpty()) { toast("لا مطابقات"); return; }
            List<String> l = new ArrayList<>();
            List<Runnable> a = new ArrayList<>();
            for (String[] x : l0) {
                l.add(x[1]);
                a.add(() -> {
                    if (author) { xsAuthorId = Integer.parseInt(x[0]); xsAuthorName = x[1].replaceAll(" \\(ت .*", ""); }
                    else { xsBookId = Integer.parseInt(x[0]); xsBookName = x[1].replaceAll(" — .*", ""); }
                    refreshKeepingScroll();
                    if (!xsQ.isEmpty()) xsLoad(true);
                });
            }
            showSheet(author ? "اختر المؤلف" : "اختر الكتاب", l, a);
        }));
    }

    private void xsPickLib() {
        busyDialog("جارٍ جلب المكتبات…", () -> Mcp.call(Mcp.ALJAM3, "list_libraries", new JSONObject()).optJSONArray("libraries"), o -> {
            JSONArray ls = (JSONArray) o;
            List<String> l = new ArrayList<>();
            List<Runnable> a = new ArrayList<>();
            if (ls != null) for (int i = 0; i < ls.length(); i++) {
                JSONObject x = ls.optJSONObject(i);
                if (x == null) continue;
                l.add(x.optString("name"));
                a.add(() -> { xsLibId = (int) x.optLong("id"); xsLibName = x.optString("name"); refreshKeepingScroll(); if (!xsQ.isEmpty()) xsLoad(true); });
            }
            showSheet("المكتبات", l, a);
        });
    }

    // ------------------------------------------------------------------ صفحة من مكتبة خارجية تُقرأ هنا
    private int xpSrc;
    private String xpBook = "", xpPage = "", xpTitle = "", xpSub = "", xpBody = "", xpFoot = "", xpLoc = "", xpErr, xpNext = "", xpPrev = "", xpUrl = "";
    private boolean xpLoading;

    private void openXp(int src, String book, String page, String title, String sub) {
        xpSrc = src; xpBook = book; xpPage = page; xpTitle = title; xpSub = sub;
        xpBody = ""; xpFoot = ""; xpErr = null; xpNext = ""; xpPrev = ""; xpLoc = "";
        navigate(new Screen(XP));
        xpLoad();
    }

    private void xpLoad() {
        xpLoading = true; xpErr = null;
        if (current.type == XP) refreshKeepingScroll();
        final int src = xpSrc;
        final String book = xpBook, page = xpPage;
        new Thread(() -> {
            String[] r = new String[7]; // متن، حاشية، موضع، التالية، السابقة، رابط، عنوان
            String err = null;
            try {
                if (src == XS_SHAMELA || src == XS_TURATH) {
                    JSONObject j = new JSONObject(Mcp.page("https://api.turath.io/page?book_id=" + book + "&pg=" + page, null));
                    JSONObject meta = new JSONObject(j.optString("meta", "{}"));
                    String[] bf = turathText(j.optString("text"));
                    r[0] = bf[0]; r[1] = bf[1];
                    r[2] = (meta.optString("vol").isEmpty() || meta.optString("vol").equals("0") ? "" : "ج " + meta.optString("vol") + "، ") + "ص " + meta.optString("page");
                    int p = Integer.parseInt(page);
                    r[3] = String.valueOf(p + 1);
                    r[4] = p > 1 ? String.valueOf(p - 1) : "";
                    r[5] = src == XS_SHAMELA ? "https://shamela.ws/book/" + book + "/" + page : "https://app.turath.io/book/" + book + "?page=" + page;
                    r[6] = meta.optString("book_name");
                } else if (src == XS_KETAB) {
                    List<Integer> ids = ketabIds(book);
                    JSONObject j = new JSONObject(Mcp.page(KT + "/books/" + book + "/pages/" + page, null));
                    String[] bf = ketabText(j.optString("content"));
                    r[0] = bf[0]; r[1] = bf[1];
                    JSONObject pt = j.optJSONObject("part");
                    String pn = pt == null ? "" : pt.optString("name");
                    r[2] = (ids.size() > 0 && !pn.isEmpty() && !pn.equals("1") ? "ج " + pn + "، " : "") + "ص " + j.optInt("page");
                    int at = ids.indexOf(Integer.parseInt(page));
                    r[3] = at >= 0 && at + 1 < ids.size() ? String.valueOf(ids.get(at + 1)) : "";
                    r[4] = at > 0 ? String.valueOf(ids.get(at - 1)) : "";
                    r[5] = "https://ketabonline.com/ar/books/" + book + "/read?page=" + page;
                    JSONObject bk = j.optJSONObject("book");
                    r[6] = bk == null ? "" : bk.optString("title");
                } else {
                    String[] fp = page.split(":");
                    JSONObject j = Mcp.call(Mcp.ALJAM3, "get_page", new JSONObject().put("file_id", Long.parseLong(fp[0])).put("page_number", Integer.parseInt(fp[1])).put("max_chars", 12000));
                    JSONObject pg = j.optJSONObject("page") != null ? j.optJSONObject("page") : new JSONObject();
                    JSONObject tx = j.optJSONObject("text");
                    r[0] = tx != null ? tx.optString("content").replace("\r\n", "\n") : "";
                    if (r[0].trim().isEmpty()) r[0] = "(لا نص مستخرج لهذه الصفحة — افتحها في الموقع لترى صورتها)";
                    r[1] = "";
                    r[2] = "صفحة " + fp[1];
                    JSONObject nav = j.optJSONObject("navigation");
                    int nx = nav == null ? 0 : nav.optInt("next_page_number", 0), pv = nav == null ? 0 : nav.optInt("previous_page_number", 0);
                    r[3] = nx > 0 ? fp[0] + ":" + nx : "";
                    r[4] = pv > 0 ? fp[0] + ":" + pv : "";
                    r[5] = pg.optString("url");
                    JSONObject bk = pg.optJSONObject("book");
                    r[6] = bk == null ? "" : bk.optString("title");
                }
            } catch (Exception e) { err = netError(e); }
            final String fe = err;
            runOnUiThread(() -> {
                xpLoading = false; xpErr = fe;
                if (fe == null) {
                    xpBody = r[0] == null ? "" : r[0]; xpFoot = r[1] == null ? "" : r[1]; xpLoc = r[2] == null ? "" : r[2];
                    xpNext = r[3] == null ? "" : r[3]; xpPrev = r[4] == null ? "" : r[4]; xpUrl = r[5] == null ? "" : r[5];
                    if (r[6] != null && !r[6].isEmpty() && xpTitle.isEmpty()) xpTitle = r[6];
                }
                if (current.type == XP) refreshKeepingScroll();
            });
        }).start();
    }

    // ------------------------------------------------------------------ جامع الكتب الإسلامية (ketabonline)
    private static final String KT = "https://backend.ketabonline.com/api/v2";
    private final Map<String, List<Integer>> ktIds = new HashMap<>();

    private List<Integer> ketabIds(String book) throws Exception {
        List<Integer> l = ktIds.get(book);
        if (l != null) return l;
        l = new ArrayList<>();
        JSONArray a = new JSONObject(Mcp.page(KT + "/books/" + book + "/pages", null)).optJSONArray("data");
        if (a != null) for (int i = 0; i < a.length(); i++) l.add(a.optInt(i));
        ktIds.put(book, l);
        return l;
    }

    /** صفحة جامع الكتب (فقرات HTML) ← متن وحاشية */
    private static String[] ketabText(String html) {
        String s = html == null ? "" : html;
        s = s.replaceAll("(?s)<a [^>]*class=\"g-copy\"[^>]*>.*?</a>", "");
        String foot = "";
        java.util.regex.Matcher fm = java.util.regex.Pattern.compile("(?is)<(div|p|span)[^>]*class=\"[^\"]*(footnote|hamesh|g-note|notes)[^\"]*\"[^>]*>(.*?)</\\1>").matcher(s);
        StringBuilder fb = new StringBuilder();
        while (fm.find()) fb.append(fm.group(3)).append("<br>");
        if (fb.length() > 0) { foot = htmlToText(fb.toString()); s = fm.replaceAll(""); }
        String body = htmlToText(s.replaceAll("(?i)</p>\\s*<p", "</p>\n<p"));
        if (foot.isEmpty()) {
            java.util.regex.Matcher m = java.util.regex.Pattern.compile("\n\\s*_{5,}\\s*\n").matcher(body);
            if (m.find()) { foot = body.substring(m.end()).trim(); body = body.substring(0, m.start()).trim(); }
        }
        return new String[]{body, foot};
    }

    private void ketabBookDialog(long id, String title0, String sub) {
        busyDialog("جارٍ جلب بيانات الكتاب…", () -> new JSONObject(Mcp.page(KT + "/books/" + id, null)).getJSONObject("data"), o -> {
            JSONObject d = (JSONObject) o;
            String title = strip(d.optString("title", title0));
            JSONArray aus = d.optJSONArray("authors");
            String author = aus != null && aus.length() > 0 && aus.optJSONObject(0) != null ? aus.optJSONObject(0).optString("name") : "";
            int pages = d.optInt("pages_count");
            LinearLayout v = dialogBox(title);
            String desc = d.optString("description").replace("\r", "").trim();
            TextView info = text((author.isEmpty() ? "" : "المؤلف: " + author + "\n") + (pages > 0 ? arNum(pages) + " صفحة  •  " + arNum(d.optInt("parts_count", 1)) + " جزء\n" : "") + shorten(desc, 400), 13.5f, text, false);
            info.setLineSpacing(dp(3), 1f);
            v.addView(info, withBottom(matchWrap(), 10));
            AlertDialog dlg = new AlertDialog.Builder(this).setView(wrapScroll(v)).create();
            final long[] target = {-1};
            TextView tc = button("القسم: بانتظار التصنيف", card, neutralBorder, text, 10, 13.5f);
            tc.setOnClickListener(x -> pickCategory("إلى أي قسم؟", target[0], false, cc -> { target[0] = cc; tc.setText("القسم: " + lib.catName(cc)); }));
            v.addView(tc, withBottom(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(44)), 8));
            long have = lib.bookBySource("ketab:" + id + ":");
            if (pages > 0 || have > 0) {
                TextView go = button(have > 0 ? "✓ في مكتبتك — افتحه" : "⬇ استيراد الكتاب كاملًا", solid, solid, onSolid, 10, 15);
                go.setOnClickListener(x -> { dlg.dismiss(); if (have > 0) openBook(have); else ketabImport(id, title, author, desc, target[0] < 0 ? lib.pendingCat() : target[0]); });
                v.addView(go, withBottom(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(46)), 8));
            } else v.addView(text("هذا العنوان بلا صفحات نصية في الموقع (قد يكون ترجمة أو ملفًا).", 13, muted, false), withBottom(matchWrap(), 8));
            LinearLayout row = newLin();
            row.setOrientation(LinearLayout.HORIZONTAL); row.setBaselineAligned(false);
            TextView rd = button("📖 قراءته هنا", card, neutralBorder, text, 10, 13);
            rd.setOnClickListener(x -> { dlg.dismiss(); busyDialog("جارٍ فتح الكتاب…", () -> ketabIds(String.valueOf(id)), ids -> {
                @SuppressWarnings("unchecked") List<Integer> l = (List<Integer>) ids;
                if (l.isEmpty()) { toast("لا صفحات نصية لهذا الكتاب"); return; }
                openXp(XS_KETAB, String.valueOf(id), String.valueOf(l.get(0)), title, author);
            }); });
            TextView web = button("صفحته في الموقع", card, neutralBorder, text, 10, 13);
            web.setOnClickListener(x -> openWebSource("https://ketabonline.com/ar/books/" + id, title));
            row.addView(rd, weighted(42, 0, 3));
            row.addView(web, weighted(42, 3, 0));
            v.addView(row);
            showDialog(dlg);
        });
    }

    private static void flatIndex(JSONArray a, List<Object[]> out) {
        if (a == null) return;
        for (int i = 0; i < a.length(); i++) {
            JSONObject x = a.optJSONObject(i);
            if (x == null) continue;
            out.add(new Object[]{x.optString("title"), Math.max(1, x.optInt("title_level", 1)), x.optInt("page_id")});
            flatIndex(x.optJSONArray("children"), out);
        }
    }

    /** استيراد كتاب من جامع الكتب الإسلامية: الصفحات تُجلب على دفعات متوازية مع الأجزاء والفهرس */
    private void ketabImport(long id, String title, String author, String desc, long cat) {
        if (importing) { toast("انتظر حتى ينتهي الاستيراد الجاري"); return; }
        importing = true; importCancel = false; reportUnseen = false; importReport.clear(); importStart = System.currentTimeMillis();
        importCat = cat;
        ImportService.start(this);
        showImportStatus("📥  جامع الكتب: " + shorten(title, 30));
        new Thread(() -> {
            android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND);
            ImportItem it = new ImportItem();
            it.file = "جامع الكتب الإسلامية: " + title;
            it.title = title;
            String head = "📥  جامع الكتب  •  " + shorten(title, 28) + "\n";
            try {
                ketabWork(id, title, author, desc, cat, it, head);
            } catch (Throwable e) {
                Throwable c = e instanceof java.util.concurrent.ExecutionException && e.getCause() != null ? e.getCause() : e;
                it.error = c instanceof Exception ? netError((Exception) c) : String.valueOf(c.getMessage());
            }
            addReport(it);
            runOnUiThread(this::importFinished);
        }).start();
    }

    private void ketabWork(long id, String title, String author, String desc, long cat, ImportItem it, String head) throws Exception {
        java.util.concurrent.ExecutorService ex = java.util.concurrent.Executors.newFixedThreadPool(6);
        try {
            List<Integer> ids = ketabIds(String.valueOf(id));
            if (ids.isEmpty()) throw new Exception("لا صفحات نصية لهذا الكتاب");
            final String[][] pg = new String[ids.size()][];
            final java.util.concurrent.atomic.AtomicInteger done = new java.util.concurrent.atomic.AtomicInteger();
            List<java.util.concurrent.Future<?>> fs = new ArrayList<>();
            for (int i = 0; i < ids.size(); i++) {
                final int k = i;
                fs.add(ex.submit(() -> {
                    Exception last = null;
                    for (int t = 0; t < 3 && !importCancel; t++) {
                        try {
                            JSONObject j = new JSONObject(Mcp.page(KT + "/books/" + id + "/pages/" + ids.get(k), null));
                            String[] bf = ketabText(j.optString("content"));
                            JSONObject pt = j.optJSONObject("part");
                            pg[k] = new String[]{pt == null ? "" : pt.optString("name"), String.valueOf(j.optInt("page")), bf[0], bf[1]};
                            int n = done.incrementAndGet();
                            if (n % 10 == 0) progress(head + "الصفحات  •  " + arNum(n) + " من " + arNum(ids.size()));
                            return null;
                        } catch (Exception e) { last = e; try { Thread.sleep(800); } catch (InterruptedException ignored) { } }
                    }
                    if (last != null) throw last;
                    return null;
                }));
            }
            for (java.util.concurrent.Future<?> f : fs) f.get();
            if (importCancel) throw new Exception("أُلغي الاستيراد");
            Book bk = new Book();
            bk.format = "ketab";
            bk.title = title; bk.author = author;
            bk.info = (desc == null ? "" : desc + "\n") + "المصدر: جامع الكتب الإسلامية\nhttps://ketabonline.com/ar/books/" + id;
            bk.source = "ketab:" + id + ":";
            Set<String> parts = new HashSet<>();
            for (String[] p : pg) parts.add(p[0]);
            boolean one = parts.size() <= 1;
            Map<Integer, Integer> order = new HashMap<>();
            for (int i = 0; i < pg.length; i++) { bk.addPage(one ? "" : pg[i][0], pg[i][1], pg[i][2], pg[i][3]); order.put(ids.get(i), i); }
            progress(head + "الفهرس…");
            try {
                List<Object[]> heads = new ArrayList<>();
                flatIndex(new JSONObject(Mcp.page(KT + "/books/" + id + "/index", null)).optJSONArray("data"), heads);
                for (Object[] h : heads) {
                    Integer o = order.get((Integer) h[2]);
                    String t = strip((String) h[0]);
                    if (o != null && !t.isEmpty()) bk.toc.add(new Book.Toc(o, (Integer) h[1], t));
                }
            } catch (Exception e) { android.util.Log.w("Maktabati", "ketab index " + e); }
            bk.tocKind = bk.toc.isEmpty() ? "auto" : "original";
            if (bk.toc.isEmpty()) Importer.finish(bk);
            it.fmt = "ketab"; it.pages = bk.pages.size(); it.toc = bk.toc.size(); it.tocKind = bk.tocKind;
            it.bookId = lib.insertBook(bk, cat, x -> progress(head + x));
        } finally { ex.shutdownNow(); }
    }

    private static String htmlToText(String h) {
        if (h == null || h.isEmpty()) return "";
        String s = h.replaceAll("(?i)<br\\s*/?>", "\n").replaceAll("(?i)</p>", "\n").replaceAll("(?s)<[^>]+>", "");
        s = android.text.Html.fromHtml(s.replace("\n", "<br>")).toString();
        return s.replaceAll("[ \\t]+\n", "\n").replaceAll("\n{3,}", "\n\n").trim();
    }

    private void renderXp() {
        headerTitle.setText(xpTitle.isEmpty() ? "الصفحة" : shorten(xpTitle, 30));
        TextView sub = text(xpSub + (xpLoc.isEmpty() ? "" : "\n" + xpLoc), 12.5f, muted, false);
        sub.setPadding(dp(4), 0, dp(4), dp(6));
        contentContainer.addView(sub);
        if (xpErr != null) contentContainer.addView(text("⚠ " + xpErr, 13.5f, c("#B91C1C"), false), withBottom(matchWrap(), 8));
        LinearLayout page = newLin();
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(dp(16), dp(14), dp(16), dp(14));
        page.setBackground(new PaperDrawable(readBg(), readTexture(), 0, 0, dp(12)));
        if (xpLoading) {
            TextView l = text("⏳ جارٍ جلب الصفحة…", 14, blend(readInk(), readBg(), 0.4f), false);
            l.setGravity(Gravity.CENTER);
            l.setPadding(0, dp(30), 0, dp(30));
            page.addView(l);
        } else {
            List<String> words = splitWords(xsQ);
            SpannableStringBuilder ssb = styledText(xpBody, new HashSet<>(), words, false);
            TextView body = pageText(ssb, fontSp, 1f);
            body.setTextIsSelectable(true);
            page.addView(body);
            if (!xpFoot.isEmpty()) {
                View sep = new View(this);
                sep.setBackgroundColor(blend(readInk(), readBg(), 0.7f));
                LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(dp(120), Math.max(1, dp(1)));
                sl.setMargins(0, dp(14), 0, dp(8));
                page.addView(sep, sl);
                page.addView(pageText(styledText(xpFoot, new HashSet<>(), words, true), fontSp * 0.8f, 1f));
            }
        }
        contentContainer.addView(page, withBottom(matchWrap(), 10));
        LinearLayout nav = newLin();
        nav.setOrientation(LinearLayout.HORIZONTAL); nav.setBaselineAligned(false);
        TextView prev = button("السابقة ‹", card, neutralBorder, xpPrev.isEmpty() ? muted : text, 12, 14);
        prev.setOnClickListener(v -> { if (!xpPrev.isEmpty()) { xpPage = xpPrev; xpLoad(); } });
        TextView next = button("› التالية", card, neutralBorder, xpNext.isEmpty() ? muted : text, 12, 14);
        next.setOnClickListener(v -> { if (!xpNext.isEmpty()) { xpPage = xpNext; xpLoad(); } });
        nav.addView(next, weighted(44, 0, 4)); // «التالية» على اليمين
        nav.addView(prev, weighted(44, 4, 0));
        contentContainer.addView(nav, withBottom(matchWrap(), 8));
        LinearLayout row = newLin();
        row.setOrientation(LinearLayout.HORIZONTAL); row.setBaselineAligned(false);
        TextView copy = button("نسخ مع التوثيق", card, neutralBorder, text, 12, 13.5f);
        copy.setOnClickListener(v -> { copyText(xpBody.trim() + "\n[" + xpTitle + (xpLoc.isEmpty() ? "" : "، " + xpLoc) + "]" + (xpUrl.isEmpty() ? "" : "\n" + xpUrl)); toast("نُسخ مع التوثيق"); });
        TextView web = button("فتح في الموقع", card, neutralBorder, text, 12, 13.5f);
        web.setOnClickListener(v -> { if (!xpUrl.isEmpty()) openWebSource(xpUrl, xpTitle); });
        row.addView(copy, weighted(42, 0, 4));
        row.addView(web, weighted(42, 4, 0));
        contentContainer.addView(row, withBottom(matchWrap(), 8));
        if (xpSrc == XS_SHAMELA || xpSrc == XS_TURATH) {
            TextView imp = button("⬇ استيراد الكتاب كله إلى مكتبتي", solid, solid, onSolid, 12, 14.5f);
            imp.setOnClickListener(v -> busyDialog("جارٍ جلب بيانات الكتاب…", () -> { turathMeta(); return null; }, o -> {
                TBook b = null;
                try { b = tBooks.get(Integer.parseInt(xpBook)); } catch (Exception ignored) { }
                if (b == null) { toast("الكتاب غير موجود في فهرس التنزيل"); return; }
                trdBookDialog(b);
            }));
            contentContainer.addView(imp, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(46)));
        } else if (xpSrc == XS_KETAB) {
            TextView imp = button("⬇ استيراد الكتاب كله إلى مكتبتي", solid, solid, onSolid, 12, 14.5f);
            imp.setOnClickListener(v -> ketabBookDialog(Long.parseLong(xpBook), xpTitle, ""));
            contentContainer.addView(imp, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(46)));
        } else if (xpSrc == XS_ALJAM3) {
            TextView imp = button("⬇ استيراد الكتاب إلى مكتبتي", solid, solid, onSolid, 12, 14.5f);
            imp.setOnClickListener(v -> { try { aj3Book(Long.parseLong(xpBook)); } catch (Exception ignored) { } });
            contentContainer.addView(imp, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(46)));
        }
    }

    private void openOldShamela() {
        Intent i = new Intent(this, ToolsActivity.class);
        i.putExtra("url", "https://old.shamela.ws/");
        i.putExtra("title", "مستودع الشاملة القديمة — ما تنزّله يُستورد إلى مكتبتي");
        i.putExtra("hint", "ابحث عن الكتاب، ثم اضغط تنزيل (bok مضغوط rar أو EPUB)، فيُعرض عليك استيراده");
        try { startActivity(i); } catch (Exception e) { toast("تعذّر الفتح: " + e.getMessage()); }
    }

    // ======================================================================
    // مكتبة مدرسة الفقاهة: بحث في نصوص كل الكتب
    // ======================================================================
    private static final int ESH = 29;
    private String eshQ = "", eshErr;
    private int eshPage = 1;
    private boolean eshLoading, eshMore;
    private final List<String[]> eshItems = new ArrayList<>(); // {path, title, vol, page, preview}

    private void renderEsh() {
        headerTitle.setText("مكتبة مدرسة الفقاهة");
        LinearLayout sr = newLin();
        sr.setOrientation(LinearLayout.HORIZONTAL); sr.setBaselineAligned(false);
        EditText q = dialogInput("ابحث في نصوص كل الكتب، أو اسم مؤلف", eshQ);
        q.setSingleLine(true);
        TextView go = button("بحث", solid, solid, onSolid, 12, 14.5f);
        go.setOnClickListener(v -> { eshQ = q.getText().toString().trim(); hideKeyboard(); eshLoad(true); });
        sr.addView(q, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        LinearLayout.LayoutParams gl = new LinearLayout.LayoutParams(dp(84), dp(46));
        gl.setMarginStart(dp(6));
        sr.addView(go, gl);
        contentContainer.addView(sr, withBottom(matchWrap(), 6));
        LinearLayout r = newLin();
        r.setOrientation(LinearLayout.HORIZONTAL); r.setBaselineAligned(false);
        TextView site = button("الموقع كاملًا (الأقسام والمؤلفون)", card, neutralBorder, text, 10, 13);
        site.setOnClickListener(v -> openWebSource("https://ar.lib.eshia.ir/", "مكتبة مدرسة الفقاهة"));
        TextView au = button("فهرس المؤلفين", card, neutralBorder, text, 10, 13);
        au.setOnClickListener(v -> openWebSource("https://ar.lib.eshia.ir/authors", "مؤلفو مكتبة مدرسة الفقاهة"));
        r.addView(site, weighted(40, 0, 3));
        r.addView(au, weighted(40, 3, 0));
        contentContainer.addView(r, withBottom(matchWrap(), 10));
        if (eshErr != null) contentContainer.addView(text("⚠ " + eshErr, 13.5f, c("#B91C1C"), false), withBottom(matchWrap(), 8));
        for (String[] it : eshItems) {
            LinearLayout cd = cardBox();
            cd.addView(titleText(it[1], 15));
            cd.addView(text("المجلد " + it[2] + "  •  الصفحة " + it[3], 12.5f, accent, true), withTop(matchWrap(), 2));
            TextView pv = text(it[4], 13.5f, muted, false);
            pv.setLineSpacing(dp(3), 1f);
            cd.addView(pv, withTop(matchWrap(), 4));
            cd.setOnClickListener(v -> { Intent i = new Intent(this, WebPageActivity.class); i.putExtra("url", "https://ar.lib.eshia.ir" + it[0]); i.putExtra("title", it[1] + " — ج" + it[2] + " ص" + it[3]); startActivity(i); });
            contentContainer.addView(cd);
        }
        if (eshLoading) {
            TextView l = text("⏳ جارٍ البحث…", 14, muted, false);
            l.setGravity(Gravity.CENTER);
            l.setPadding(0, dp(16), 0, dp(16));
            contentContainer.addView(l);
        } else if (eshMore) {
            TextView more = button("المزيد", card, neutralBorder, text, 12, 14.5f);
            more.setOnClickListener(v -> eshLoad(false));
            contentContainer.addView(more, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(46)));
        }
    }

    private void eshLoad(boolean reset) {
        if (eshLoading || eshQ.isEmpty()) return;
        if (reset) { eshItems.clear(); eshPage = 1; }
        eshLoading = true; eshErr = null;
        if (current.type == ESH) refreshKeepingScroll();
        final int pg = eshPage;
        new Thread(() -> {
            String err = null; boolean more = false;
            List<String[]> got = new ArrayList<>();
            try {
                String h = Mcp.page("https://ar.lib.eshia.ir/search?query=" + java.net.URLEncoder.encode(eshQ, "UTF-8").replace("+", "%20") + (pg > 1 ? "&page=" + pg : ""), null);
                java.util.regex.Matcher m = java.util.regex.Pattern.compile("<a href=\"(/\\d+/\\d+/\\d+)\\?highlight=[^\"]*\"[^>]*>([\\s\\S]*?)</a>\\s*</div>\\s*<div class=\"preview\">([\\s\\S]*?)</div>").matcher(h);
                while (m.find()) {
                    String a = android.text.Html.fromHtml(m.group(2)).toString().replaceAll("\\s+", " ").trim();
                    String title = a, vol = "", page = "";
                    java.util.regex.Matcher t = java.util.regex.Pattern.compile("اسم الكتاب\\s*:\\s*(.*?)\\s*،\\s*المجلد\\s*:\\s*(\\S+)\\s*،\\s*الصفحة\\s*:\\s*(\\S+)").matcher(a);
                    if (t.find()) { title = t.group(1); vol = t.group(2); page = t.group(3); }
                    got.add(new String[]{m.group(1), title, vol, page, android.text.Html.fromHtml(m.group(3)).toString().replaceAll("\\s+", " ").trim()});
                }
                more = h.contains("page=" + (pg + 1));
                if (got.isEmpty()) err = "لا نتائج";
            } catch (Exception e) { err = netError(e); }
            final String fe = err; final boolean fm = more;
            runOnUiThread(() -> {
                eshLoading = false; eshErr = fe; eshItems.addAll(got); eshMore = fm; if (!got.isEmpty()) eshPage = pg + 1;
                if (current.type == ESH) refreshKeepingScroll();
            });
        }).start();
    }

    private static final int YT = 21;
    private static final String ARTICLES = "مقالاتي";
    private String readFmt = "";

    private long articlesCat() {
        for (LibraryDb.Cat c : lib.cats()) if (c.name.equals(ARTICLES)) return c.id;
        return lib.addCat(ARTICLES);
    }

    private void openArticles() { Screen s = new Screen(BOOKS); s.cat = articlesCat(); navigate(s); }

    private EditText bigInput(String hint, String val, int lines) {
        EditText e = dialogInput(hint, val);
        e.setSingleLine(false);
        e.setMinLines(lines);
        e.setMaxLines(lines + 4);
        e.setGravity(Gravity.TOP | Gravity.START);
        e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        return e;
    }

    /** لصق مقال طويل بعنوانه: يُفهرس ويدخل البحث مثل أي كتاب */
    private void addArticleDialog(String title0, String text0, String source) {
        LinearLayout v = dialogBox("مقال جديد في «مقالاتي»");
        EditText title = dialogInput("عنوان المقال", title0 == null ? "" : title0);
        EditText body = bigInput("الصق نص المقال هنا…", text0 == null ? "" : text0, 8);
        v.addView(title, withBottom(matchWrap(), 8));
        v.addView(body, withBottom(matchWrap(), 10));
        ScrollView sv = new ScrollView(this);
        sv.addView(v);
        AlertDialog dlg = new AlertDialog.Builder(this).setView(sv).create();
        TextView ok = button("حفظ المقال", solid, solid, onSolid, 10, 15);
        ok.setOnClickListener(x -> {
            String t = body.getText().toString().trim();
            if (t.isEmpty()) { toast("الصق نص المقال أولًا"); return; }
            dlg.dismiss();
            saveArticle(title.getText().toString(), t, source);
        });
        v.addView(ok, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(46)));
        showDialog(dlg);
    }

    private void saveArticle(String title, String text, String source) {
        setBusy("⏳ حفظ المقال وفهرسته…");
        new Thread(() -> {
            long id = -1;
            String err = null;
            try {
                Book b = com.maktabati.core.TextBook.article(title, text, source);
                id = lib.insertBook(b, articlesCat(), x -> { });
            } catch (Exception e) { err = String.valueOf(e.getMessage()); }
            final long bid = id; final String er = err;
            runOnUiThread(() -> {
                setBusy(null);
                if (er != null) { toast("تعذّر الحفظ: " + er); return; }
                toast("حُفظ المقال في «مقالاتي» ✓");
                openBook(bid, 0, "");
            });
        }).start();
    }

    /** رابط ← مقال: يجلب الصفحة ويستخرج نصها الرئيسي، وإن تعذّر يُلصق يدويًّا */
    private void linkDialog() {
        LinearLayout v = dialogBox("رابط ← مقال");
        String clip = "";
        try {
            ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm.hasPrimaryClip() && cm.getPrimaryClip().getItemCount() > 0) {
                CharSequence cs = cm.getPrimaryClip().getItemAt(0).getText();
                if (cs != null && cs.toString().trim().startsWith("http")) clip = cs.toString().trim();
            }
        } catch (Exception ignored) { }
        EditText url = dialogInput("الصق الرابط (https://…)", clip);
        url.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        url.setTextDirection(View.TEXT_DIRECTION_LTR);
        v.addView(url, withBottom(matchWrap(), 10));
        TextView note = text("يُحفظ نص الصفحة وعنوانها ورابطها في «مقالاتي». وإن لم يُستخرج النص جيدًا تلصقه بيدك.", 12.5f, muted, false);
        v.addView(note, withBottom(matchWrap(), 10));
        AlertDialog dlg = new AlertDialog.Builder(this).setView(v).create();
        TextView ok = button("جلب المقال", solid, solid, onSolid, 10, 15);
        ok.setOnClickListener(x -> {
            String u = url.getText().toString().trim();
            if (!u.startsWith("http")) u = "https://" + u;
            final String link = u;
            dlg.dismiss();
            if (Yt.videoId(link) != null || Yt.listId(link) != null) { // رابط يوتيوب: تفريغ لا مقال
                toast("رابط يوتيوب: اختر مجلد التفريغات");
                pickYtFolder(link);
                return;
            }
            setBusy("⏳ جلب الصفحة…");
            new Thread(() -> {
                Yt.Page p = null;
                String err = null;
                try { p = Yt.article(link); } catch (Exception e) { err = String.valueOf(e.getMessage()); android.util.Log.w("Maktabati", "article", e); }
                final Yt.Page pg = p; final String er = err;
                runOnUiThread(() -> {
                    setBusy(null);
                    if (pg == null || pg.text.length() < 80) {
                        toast(er != null ? "تعذّر جلب الصفحة — الصق النص بيدك" : "لم يُستخرج نص كافٍ — الصق النص بيدك");
                        addArticleDialog(pg == null ? "" : pg.title, "", link);
                    } else addArticleDialog(pg.title, pg.text, link);
                });
            }).start();
        });
        v.addView(ok, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(46)));
        TextView manual = button("لصق النص يدويًّا", card, neutralBorder, text, 10, 14);
        manual.setOnClickListener(x -> { dlg.dismiss(); addArticleDialog("", "", url.getText().toString().trim()); });
        v.addView(manual, withTop(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(44)), 6));
        showDialog(dlg);
    }

    // ------------------------------------------------------------------ أدوات arabi.tools
    private void openTools(String hint) {
        Intent i = new Intent(this, ToolsActivity.class);
        i.putExtra("url", "https://arabi.tools/");
        if (hint != null) i.putExtra("hint", hint);
        try { startActivity(i); } catch (Exception e) { toast("تعذّر فتح الأدوات: " + e.getMessage()); }
    }

    /** التشكيل: يُصدَّر نص الكتاب ملفًّا، ويُرفع إلى أداة التشكيل، والنتيجة تُستورد كتابًا جديدًا ويبقى الأصل */
    private void tashkeel(long book) {
        LibraryDb.BookRow b = lib.book(book);
        if (b == null) return;
        setBusy("⏳ تجهيز نص الكتاب للتشكيل…");
        new Thread(() -> {
            File f = null;
            try {
                File dir = new File(getExternalFilesDir(null), "tools");
                dir.mkdirs();
                f = new File(dir, b.title.replaceAll("[\\\\/:*?\"<>|]", "_") + " - للتشكيل.txt");
                try (java.io.Writer w = new java.io.OutputStreamWriter(new FileOutputStream(f), StandardCharsets.UTF_8)) {
                    lib.forEachPage(book, (pno, part, label, body, foot) -> {
                        try { w.write(body); w.write("\n\n"); } catch (IOException ignored) { }
                    });
                }
            } catch (Exception e) { f = null; }
            final File ff = f;
            runOnUiThread(() -> {
                setBusy(null);
                if (ff == null) { toast("تعذّر تجهيز الملف"); return; }
                openTools("ارفع الملف «" + ff.getName() + "» (في مجلد البرنامج: Android/data/com.maktabati.app/files/tools) إلى أداة التشكيل، ثم نزّل النتيجة فتُستورد كتابًا جديدًا ويبقى الأصل كما هو.");
            });
        }).start();
    }

    // ------------------------------------------------------------------ تفريغات يوتيوب
    private Set<String> ytFolders() { return new HashSet<>(prefs.getStringSet("yt_folders", new HashSet<>())); }

    private long ytNewFolder(String name) {
        long id = lib.addCat(name);
        Set<String> s = ytFolders();
        s.add(String.valueOf(id));
        prefs.edit().putStringSet("yt_folders", s).apply();
        return id;
    }

    private boolean isYtFolder(long cat) { return ytFolders().contains(String.valueOf(cat)); }

    private void renderYt() {
        headerTitle.setText("تفريغات يوتيوب");
        TextView hint = text("مجلد لكل موضوع، وفيه تفريغات الفيديوهات من نص يوتيوب نفسه (المكتوب من صاحب القناة أولًا، وإلا الآلي، مع بيان نوعه). "
                + "الفيديو الذي لا تفريغ له يُذكر في التقرير ولا يُخمَّن له نص.", 13, muted, false);
        hint.setLineSpacing(dp(3), 1f);
        hint.setPadding(dp(4), 0, dp(4), dp(10));
        contentContainer.addView(hint);
        LinearLayout row = newLin();
        row.setOrientation(LinearLayout.HORIZONTAL); row.setBaselineAligned(false);
        TextView nf = button("＋ مجلد جديد", card, neutralBorder, text, 12, 14);
        nf.setOnClickListener(v -> inputDialog("مجلد تفريغات جديد", "مثل: تفريغات الدكتور مصطفى بن حمزة", "", n -> { ytNewFolder(n); refreshKeepingScroll(); }));
        TextView add = button("＋ روابط أو قائمة تشغيل", solid, solid, onSolid, 12, 14);
        add.setOnClickListener(v -> pickYtFolder());
        row.addView(add, weighted(46, 0, 4));
        row.addView(nf, weighted(46, 4, 0));
        contentContainer.addView(row, withBottom(matchWrap(), 8));
        TextView paste = button("✍ لصق تفريغ بنفسي (من «عرض النص» في يوتيوب)", card, neutralBorder, text, 12, 14);
        paste.setOnClickListener(v -> {
            List<String> l = new ArrayList<>();
            List<Runnable> a = new ArrayList<>();
            for (LibraryDb.Cat c : lib.cats()) if (isYtFolder(c.id)) { l.add("📁 " + c.name); a.add(() -> manualTranscript(c.id, "", "")); }
            l.add("➕ مجلد جديد…");
            a.add(() -> inputDialog("مجلد تفريغات جديد", "اسم الموضوع", "", n -> manualTranscript(ytNewFolder(n), "", "")));
            showSheet("إلى أي مجلد؟", l, a);
        });
        contentContainer.addView(paste, withBottom(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(46)), 12));
        boolean any = false;
        for (LibraryDb.Cat c : lib.cats()) {
            if (!isYtFolder(c.id)) continue;
            any = true;
            TextView t = text(c.name + "  (" + c.count + " تفريغ)", 15.5f, text, true);
            t.setText(withIcon("folder", t.getText()));
            t.setPadding(dp(14), dp(14), dp(14), dp(14));
            t.setBackground(rippleBox(card, border, 12, ink));
            t.setOnClickListener(v -> { Screen s = new Screen(BOOKS); s.cat = c.id; navigate(s); });
            t.setOnLongClickListener(v -> { addLinksDialog(c.id); return true; });
            contentContainer.addView(t, withBottom(matchWrap(), 8));
        }
        if (!any) {
            TextView e = text("لا مجلدات بعد. أنشئ مجلدًا لموضوع، ثم أضف إليه 10 أو 20 رابطًا أو قائمة تشغيل كاملة.", 14, muted, false);
            e.setGravity(Gravity.CENTER);
            e.setPadding(dp(10), dp(24), dp(10), dp(10));
            contentContainer.addView(e);
        }
    }

    private void pickYtFolder() { pickYtFolder(""); }

    private void pickYtFolder(String prefill) {
        List<String> l = new ArrayList<>();
        List<Runnable> a = new ArrayList<>();
        for (LibraryDb.Cat c : lib.cats()) if (isYtFolder(c.id)) { l.add("📁 " + c.name); a.add(() -> addLinksDialog(c.id, prefill)); }
        l.add("➕ مجلد جديد…");
        a.add(() -> inputDialog("مجلد تفريغات جديد", "اسم الموضوع", "", n -> addLinksDialog(ytNewFolder(n), prefill)));
        showSheet("إلى أي مجلد؟", l, a);
    }

    /** روابط (كل رابط في سطر) أو قائمة تشغيل، ثم: بالتوقيت أم بدونه؟ وكم كلمة في الفقرة؟ */
    private void addLinksDialog(long cat) { addLinksDialog(cat, ""); }

    private void addLinksDialog(long cat, String prefill) {
        LinearLayout v = dialogBox("إضافة تفريغات إلى «" + lib.catName(cat) + "»");
        EditText links = bigInput("الصق الروابط هنا، كل رابط في سطر (أو رابط قائمة تشغيل)", prefill == null ? "" : prefill, 5);
        links.setTextDirection(View.TEXT_DIRECTION_LTR);
        v.addView(links, withBottom(matchWrap(), 10));
        final int[] timing = {prefs.getInt("yt_timing", 1)}, words = {prefs.getInt("yt_words", 30)};
        v.addView(labelSmall("بالتوقيت أم بدون توقيت؟"));
        LinearLayout wordsBox = newLin();
        wordsBox.setOrientation(LinearLayout.VERTICAL);
        LinearLayout seg = newLin();
        seg.setOrientation(LinearLayout.HORIZONTAL); seg.setBaselineAligned(false);
        String[] tl = {"بدون توقيت", "بالتوقيت"};
        TextView[] tb = new TextView[2];
        for (int i = 0; i < 2; i++) {
            final int k = i;
            tb[i] = button(tl[i], k == timing[0] ? solid : card, k == timing[0] ? solid : neutralBorder, k == timing[0] ? onSolid : text, 10, 14);
            tb[i].setOnClickListener(x -> {
                timing[0] = k;
                for (int j = 0; j < 2; j++) { boolean on = j == k; tb[j].setBackground(roundBox(on ? solid : card, on ? solid : neutralBorder, 10)); tb[j].setTextColor(on ? onSolid : text); }
                wordsBox.setVisibility(k == 1 ? View.VISIBLE : View.GONE);
            });
            seg.addView(tb[i], weighted(42, i == 0 ? 0 : 3, i == 1 ? 0 : 3));
        }
        v.addView(seg, withBottom(matchWrap(), 10));
        wordsBox.addView(labelSmall("كم كلمة في كل فقرة؟ (في التفريغ الآلي يُقطع عند الكلمة بالضبط، وفي المكتوب عند أقرب نهاية سطر)"));
        LinearLayout wr = newLin();
        wr.setOrientation(LinearLayout.HORIZONTAL); wr.setBaselineAligned(false);
        int[] opts = {20, 30, 40, 50};
        TextView[] wb = new TextView[opts.length];
        EditText custom = dialogInput("عدد آخر", "");
        custom.setInputType(InputType.TYPE_CLASS_NUMBER);
        for (int i = 0; i < opts.length; i++) {
            final int val = opts[i];
            wb[i] = button(String.valueOf(val), val == words[0] ? solid : card, val == words[0] ? solid : neutralBorder, val == words[0] ? onSolid : text, 10, 14);
            wb[i].setOnClickListener(x -> {
                words[0] = val;
                custom.setText("");
                for (int j = 0; j < opts.length; j++) { boolean on = opts[j] == val; wb[j].setBackground(roundBox(on ? solid : card, on ? solid : neutralBorder, 10)); wb[j].setTextColor(on ? onSolid : text); }
            });
            wr.addView(wb[i], weighted(40, i == 0 ? 0 : 3, 3));
        }
        wr.addView(custom, new LinearLayout.LayoutParams(0, dp(44), 1.3f));
        wordsBox.addView(wr, withBottom(matchWrap(), 10));
        wordsBox.setVisibility(timing[0] == 1 ? View.VISIBLE : View.GONE);
        v.addView(wordsBox);
        ScrollView sv = new ScrollView(this);
        sv.addView(v);
        AlertDialog dlg = new AlertDialog.Builder(this).setView(sv).create();
        TextView go = button("ابدأ التفريغ", solid, solid, onSolid, 10, 15);
        go.setOnClickListener(x -> {
            String all = links.getText().toString().trim();
            if (all.isEmpty()) { toast("الصق رابطًا واحدًا على الأقل"); return; }
            try { int cw = Integer.parseInt(custom.getText().toString().trim()); if (cw >= 5 && cw <= 500) words[0] = cw; } catch (Exception ignored) { }
            prefs.edit().putInt("yt_timing", timing[0]).putInt("yt_words", words[0]).apply();
            dlg.dismiss();
            ytJob(cat, all, timing[0] == 1, words[0]);
        });
        v.addView(go, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(46)));
        showDialog(dlg);
    }

    private volatile boolean ytRunning;

    private void ytJob(long cat, String input, boolean timing, int words) {
        if (ytRunning) { toast("هناك تفريغ يعمل الآن، انتظر حتى ينتهي"); return; }
        ytRunning = true;
        showImportStatus("📺 تجهيز الروابط…");
        new Thread(() -> {
            android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND);
            List<String> ids = new ArrayList<>();
            List<String> report = new ArrayList<>();
            for (String line : input.split("[\\s,]+")) {
                if (line.trim().isEmpty()) continue;
                String list = Yt.listId(line), id = Yt.videoId(line);
                if (list != null && (id == null || line.contains("playlist"))) {
                    try { for (String x : Yt.playlist(list)) if (!ids.contains(x)) ids.add(x); }
                    catch (Exception e) { report.add("❌ قائمة التشغيل: تعذّر جلبها"); }
                } else if (id != null && !ids.contains(id)) ids.add(id);
            }
            int ok = 0;
            List<String[]> failed = new ArrayList<>();
            for (int i = 0; i < ids.size(); i++) {
                String id = ids.get(i);
                final String st = "📺 تفريغ " + (i + 1) + " من " + ids.size() + "…";
                runOnUiThread(() -> showImportStatus(st));
                Yt.Result r = Yt.fetch(id);
                String name = r.title.isEmpty() ? id : r.title;
                if (r.segs.isEmpty()) {
                    report.add("⛔ " + name + " — " + (r.error == null || r.error.equals("لا تفريغ له") ? "لم يُجلب تفريغه آليًّا" : r.error));
                    failed.add(new String[]{"https://www.youtube.com/watch?v=" + id, r.title});
                    continue;
                }
                try {
                    String url = "https://www.youtube.com/watch?v=" + id;
                    Book b = com.maktabati.core.TextBook.youtube(r.title, r.channel, url, r.segs, com.maktabati.core.TextBook.chapters(r.desc), timing, words, r.auto);
                    lib.insertBook(b, cat, x -> { });
                    ok++;
                    report.add("✅ " + name + " — " + (r.auto ? "تفريغ آلي" : "تفريغ كتبه صاحب القناة") + (r.lang.isEmpty() ? "" : " (" + r.lang + ")"));
                } catch (Exception e) { report.add("❌ " + name + " — " + e.getMessage()); }
            }
            final int okF = ok, total = ids.size();
            runOnUiThread(() -> {
                ytRunning = false;
                hideImportBar();
                StringBuilder sb = new StringBuilder();
                for (String s : report) sb.append(s).append("\n");
                if (failed.isEmpty()) showInfo("انتهى التفريغ: " + okF + " من " + total, sb.length() == 0 ? "لم أجد روابط صالحة." : sb.toString());
                else ytFailedDialog(cat, "انتهى التفريغ: " + okF + " من " + total, sb.toString(), failed);
                if (current.type == BOOKS || current.type == YT) refreshKeepingScroll();
            });
        }).start();
    }

    /** تقرير التفريغ، ولكل فيديو لم يُجلب تفريغه زرّ للصق تفريغه باليد */
    private void ytFailedDialog(long cat, String title, String report, List<String[]> failed) {
        LinearLayout v = dialogBox(title);
        TextView t = text(report, 13.5f, text, false);
        t.setLineSpacing(dp(4), 1f);
        v.addView(t, withBottom(matchWrap(), 10));
        TextView how = text("لهذه الفيديوهات: «📺 افتح والتقط» يفتح الفيديو داخل البرنامج؛ اضغط «المزيد» في الوصف ← «عرض النص»، ثم «التقاط التفريغ» فيُنقل النص كله بتوقيتاته. أو انسخه بنفسك و«✍ الصق».", 12.5f, muted, false);
        how.setLineSpacing(dp(3), 1f);
        v.addView(how, withBottom(matchWrap(), 10));
        AlertDialog dlg = new AlertDialog.Builder(this).setView(wrapScroll(v)).create();
        for (String[] f : failed) {
            v.addView(text(shorten(f[1].isEmpty() ? f[0] : f[1], 60), 13, text, true), withBottom(matchWrap(), 4));
            LinearLayout row = newLin();
            row.setOrientation(LinearLayout.HORIZONTAL); row.setBaselineAligned(false);
            TextView cap = button("📺 افتح والتقط", solid, solid, onSolid, 10, 13.5f);
            cap.setOnClickListener(x -> { dlg.dismiss(); captureYt(cat, f[0]); });
            TextView b = button("✍ الصق", card, neutralBorder, text, 10, 13.5f);
            b.setOnClickListener(x -> { dlg.dismiss(); manualTranscript(cat, f[0], f[1]); });
            LinearLayout.LayoutParams lp1 = new LinearLayout.LayoutParams(0, dp(44), 1.4f);
            lp1.setMarginEnd(dp(6));
            row.addView(cap, lp1);
            row.addView(b, new LinearLayout.LayoutParams(0, dp(44), 1f));
            v.addView(row, withBottom(matchWrap(), 10));
        }
        TextView ok = button("إغلاق", solid, solid, onSolid, 10, 15);
        ok.setOnClickListener(x -> dlg.dismiss());
        v.addView(ok, withTop(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(44)), 6));
        showDialog(dlg);
    }

    private View wrapScroll(View v) { ScrollView sv = new ScrollView(this); sv.setClipToPadding(false); sv.addView(v); return sv; }

    /** لصق تفريغ كامل باليد (ساعة أو أكثر): بالتوقيت أو بدونه، وبعدد كلمات الفقرة المختار */
    private void manualTranscript(long cat, String url0, String title0) { manualTranscript(cat, url0, title0, ""); }

    /** يفتح صفحة الفيديو داخل البرنامج ليُلتقط نص «عرض النص» كما يظهر لك */
    private void captureYt(long cat, String url) {
        Intent i = new Intent(this, YtCaptureActivity.class);
        String id = url == null ? null : Yt.videoId(url);
        i.putExtra("url", id == null ? (url == null ? "https://m.youtube.com" : url) : "https://m.youtube.com/watch?v=" + id);
        i.putExtra("cat", cat);
        try { startActivity(i); } catch (Exception e) { toast("تعذّر فتح الصفحة: " + e.getMessage()); }
    }

    private void manualTranscript(long cat, String url0, String title0, String body0) {
        LinearLayout v = dialogBox("لصق تفريغ إلى «" + lib.catName(cat) + "»");
        EditText title = dialogInput("عنوان الفيديو", title0 == null ? "" : title0);
        EditText url = dialogInput("رابط الفيديو (لتعمل التوقيتات)", url0 == null ? "" : url0);
        url.setTextDirection(View.TEXT_DIRECTION_LTR);
        EditText body = bigInput("الصق التفريغ كله هنا: من «عرض النص» في يوتيوب (توقيت ثم نص)، أو نصًّا بلا توقيت", body0 == null ? "" : body0, 8);
        v.addView(title, withBottom(matchWrap(), 8));
        v.addView(url, withBottom(matchWrap(), 8));
        if (body0 != null && !body0.isEmpty()) {
            int n = body0.split("\n").length;
            v.addView(text("✓ التُقط النص من صفحة الفيديو (" + n + " سطرًا). راجعه ثم احفظ.", 12.5f, solid, true), withBottom(matchWrap(), 6));
        } else {
            TextView cap = button("📺 افتح الفيديو والتقط النص تلقائيًّا", card, neutralBorder, text, 10, 13.5f);
            v.addView(cap, withBottom(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(42)), 8));
            cap.setTag("cap");
        }
        v.addView(body, withBottom(matchWrap(), 10));
        final int[] timing = {prefs.getInt("yt_timing", 1)}, words = {prefs.getInt("yt_words", 30)};
        v.addView(labelSmall("بالتوقيت أم بدون توقيت؟"));
        v.addView(segmented(new String[]{"بدون توقيت", "بالتوقيت"}, timing[0], i -> timing[0] = i), withBottom(matchWrap(), 8));
        v.addView(labelSmall("كم كلمة في كل فقرة؟ (يُقطع عند أقرب نهاية سطر)"));
        EditText wn = dialogInput("عدد الكلمات", String.valueOf(words[0]));
        wn.setInputType(InputType.TYPE_CLASS_NUMBER);
        v.addView(wn, withBottom(matchWrap(), 10));
        AlertDialog dlg = new AlertDialog.Builder(this).setView(wrapScroll(v)).create();
        View capBtn = v.findViewWithTag("cap");
        if (capBtn != null) capBtn.setOnClickListener(x -> {
            String u = url.getText().toString().trim();
            if (Yt.videoId(u) == null) { toast("ضع رابط الفيديو أولًا"); return; }
            dlg.dismiss(); captureYt(cat, u);
        });
        TextView go = button("حفظ التفريغ", solid, solid, onSolid, 10, 15);
        go.setOnClickListener(x -> {
            String raw = body.getText().toString();
            boolean[] has = {false};
            List<com.maktabati.core.TextBook.Seg> segs = com.maktabati.core.TextBook.pasted(raw, has);
            if (segs.isEmpty()) { toast("الصق التفريغ أولًا"); return; }
            try { int w = Integer.parseInt(wn.getText().toString().trim()); if (w >= 5 && w <= 500) words[0] = w; } catch (Exception ignored) { }
            prefs.edit().putInt("yt_timing", timing[0]).putInt("yt_words", words[0]).apply();
            boolean withT = timing[0] == 1 && has[0];
            if (timing[0] == 1 && !has[0]) toast("لا توقيتات في النص الملصوق: حُفظ بدون توقيت");
            String u = url.getText().toString().trim();
            String ttl = title.getText().toString().trim();
            dlg.dismiss();
            setBusy("⏳ حفظ التفريغ وفهرسته…");
            new Thread(() -> {
                String err = null;
                long id = -1;
                try {
                    Book b = com.maktabati.core.TextBook.youtube(ttl.isEmpty() ? "تفريغ ملصوق" : ttl, "", u, segs, new ArrayList<>(), withT, words[0], false);
                    b.info = (u.isEmpty() ? "" : "تفريغ من يوتيوب: " + u + "\n") + "نوع التفريغ: ملصوق باليد" + (withT ? "\nبالتوقيت: كل فقرة " + words[0] + " كلمة تقريبًا" : "");
                    id = lib.insertBook(b, cat, z -> { });
                } catch (Exception e) { err = String.valueOf(e.getMessage()); }
                final String er = err; final long bid = id;
                runOnUiThread(() -> {
                    setBusy(null);
                    if (er != null) { toast("تعذّر الحفظ: " + er); return; }
                    toast("حُفظ التفريغ ✓");
                    openBook(bid, 0, "");
                });
            }).start();
        });
        v.addView(go, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(46)));
        showDialog(dlg);
    }

    /** التوقيتات في التفريغ تفتح يوتيوب عند تلك اللحظة */
    private void linkStamps(SpannableStringBuilder ssb, String src) {
        String id = src == null ? null : Yt.videoId(src);
        if (id == null) return;
        Matcher m = Pattern.compile("\\[((?:\\d{1,2}:)?\\d{1,2}:\\d{2})\\]").matcher(ssb.toString());
        while (m.find()) {
            final long secs = com.maktabati.core.TextBook.parseStamp(m.group(1)) / 1000;
            ssb.setSpan(new android.text.style.ClickableSpan() {
                @Override public void onClick(View w) {
                    try { startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com/watch?v=" + id + "&t=" + secs + "s"))); }
                    catch (Exception e) { toast("لا يوجد تطبيق لفتح يوتيوب"); }
                }
                @Override public void updateDrawState(android.text.TextPaint ds) { ds.setColor(readTitle()); ds.setUnderlineText(false); ds.setFakeBoldText(true); }
            }, m.start(), m.end(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
    }

    // ======================================================================
    // أدوات مشتركة (من تطبيق الأرشيف)
    // ======================================================================
    // إذا توقف التطبيق في المرة السابقة نعرض سبب الخطأ ليُرسل إلى المطوّر
    private void showPreviousCrash() {
        File f = new File(getFilesDir(), CrashApp.CRASH_FILE);
        if (!f.exists()) return;
        String trace;
        try (InputStream is = new java.io.FileInputStream(f)) {
            trace = new String(readAll(is), StandardCharsets.UTF_8);
        } catch (Exception e) {
            trace = String.valueOf(e);
        }
        f.delete();
        final String t = trace.length() > 6000 ? trace.substring(0, 6000) : trace;
        handler.post(() -> {
            LinearLayout v = dialogBox("توقف التطبيق في المرة السابقة");
            TextView info = text("انسخ هذا النص وأرسله لإصلاح الخطأ:", 13, muted, false);
            v.addView(info);
            TextView tv = text(t, 11, text, false);
            tv.setTextDirection(View.TEXT_DIRECTION_LTR);
            tv.setTextIsSelectable(true);
            ScrollView sv = new ScrollView(this);
            sv.addView(tv);
            v.addView(sv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(260)));
            AlertDialog dlg = new AlertDialog.Builder(this).setView(v).create();
            TextView copy = button("📋 نسخ سبب الخطأ", solid, solid, onSolid, 10, 14);
            copy.setOnClickListener(x -> { copyText(t); toast("تم النسخ ✓"); dlg.dismiss(); });
            v.addView(copy, withTop(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(44)), 10));
            showDialog(dlg);
        });
    }

    private void computeScale() {
        Configuration c = getResources().getConfiguration();
        int sw = c.smallestScreenWidthDp;
        ui = sw >= 720 ? 1.25f : sw >= 600 ? 1.15f : sw < 340 ? 0.92f : 1f;
        int us = prefs == null ? 0 : prefs.getInt("ui_scale", 0); // 0 = تلقائي حسب الجهاز
        if (us > 0) ui = ui * us / 100f;
        sysScale = c.fontScale > 0 ? c.fontScale : 1f;
    }

    // ======================================================================
    // الألوان
    // ======================================================================
    private void applyPalette() {
        int t = prefs.getInt("theme2", 0);
        if (t < 0 || t >= THEMES.length) t = 0;
        int mode = prefs.getInt("night", 0); // 0 تلقائي، 1 تشغيل، 2 إيقاف
        boolean sysNight = (getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
                == Configuration.UI_MODE_NIGHT_YES;
        night = mode == 1 || (mode == 0 && sysNight);
        boolean classic = t == CLASSIC;
        int hero = Color.parseColor(THEMES[t][1]);
        int acc = Color.parseColor(THEMES[t][2]);
        int pg = Color.parseColor(THEMES[t][3]);
        btnStyle = Math.max(0, Math.min(BTN_STYLES.length - 1, prefs.getInt("btnstyle", 0)));
        design = Math.max(0, Math.min(DESIGNS.length - 1, prefs.getInt("design", 0)));
        lightHero = luminance(hero) > 0.45;

        // النهار
        page = pg;
        card = Color.WHITE;
        border = c(classic ? "#E2E8F0" : "#E7E2D6");
        text = c(classic ? "#0F172A" : "#1B2A26");
        muted = c("#64748B");
        inputBg = c("#F1F5F9");
        inputBorder = c("#CBD5E1");
        neutral = c("#F8FAFC");
        neutralBorder = c("#CBD5E1");
        ink = hero;
        solid = hero; onSolid = Color.WHITE;
        accent = acc; onAccent = classic ? Color.WHITE : hero;
        soft = classic ? c("#CCFBF1") : tint(acc, 0.78f); onSoft = hero;
        mark = classic ? c("#FEF08A") : tint(acc, 0.45f); onMark = Color.BLACK;
        darkHero = !classic;
        heroBg = classic ? pg : hero;
        introTitle = classic ? hero : tint(acc, 0.15f);
        introBody = classic ? muted : c("#CBD2D6");
        footBg = classic ? soft : acc; footTxt = hero;
        topBg = Color.WHITE; topText = classic ? c("#0F172A") : hero;
        timeBg = classic ? c("#FEE2E2") : soft; timeTxt = classic ? c("#B91C1C") : hero;
        badgeBg = hero; badgeTxt = classic ? Color.WHITE : tint(acc, 0.15f);
        midBg = classic ? soft : hero; midTxt = classic ? hero : Color.WHITE;
        noteBg = c("#FFF8E1"); noteTxt = c("#5B4A1F");

        if (lightHero) { // المظهر العكسي: الخلفيات بلون فاتح، والأزرار باللون الداكن
            int dk = acc, lt = hero;
            ink = dk; solid = dk; onSolid = lt; accent = dk; onAccent = lt;
            soft = tint(lt, 0.55f); onSoft = dk;
            mark = tint(lt, 0.2f); onMark = Color.BLACK;
            darkHero = false; heroBg = lt;
            introTitle = dk; introBody = blend(dk, lt, 0.35f);
            footBg = dk; footTxt = lt;
            topBg = lt; topText = dk;
            timeBg = soft; timeTxt = dk;
            badgeBg = dk; badgeTxt = lt;
            midBg = dk; midTxt = lt;
            text = blend(dk, Color.BLACK, 0.3f);
        }
        if (design == 8) { page = Color.WHITE; border = blend(border, Color.WHITE, 0.3f); }

        if (night) {
            int la = classic ? c("#2DD4BF") : acc;
            int onLa = classic ? c("#04201C") : hero;
            page = c("#121417"); card = c("#1B1E23"); border = c("#2C3037");
            text = c("#E7E5E0"); muted = c("#9AA3AD");
            inputBg = c("#23272E"); inputBorder = c("#3A3F47");
            neutral = c("#23272E"); neutralBorder = c("#3A3F47");
            ink = la; solid = la; onSolid = onLa; accent = la; onAccent = onLa;
            soft = blend(la, card, 0.80f); onSoft = la;
            mark = la; onMark = c("#111111");
            heroBg = classic || lightHero ? page : hero; darkHero = true;
            introTitle = classic ? la : tint(acc, 0.15f); introBody = c("#9AA3AD");
            footBg = la; footTxt = onLa;
            topBg = c("#1B1E23"); topText = c("#F1F1EF");
            timeBg = soft; timeTxt = la;
            badgeBg = la; badgeTxt = onLa;
            midBg = la; midTxt = onLa;
            noteBg = c("#2B2718"); noteTxt = c("#E8D9A8");
        }
        if (golden()) goldenPalette();
    }

    private static int c(String hex) { return Color.parseColor(hex); }

    private static double luminance(int col) {
        return (0.299 * Color.red(col) + 0.587 * Color.green(col) + 0.114 * Color.blue(col)) / 255.0;
    }

    private static int tint(int color, float f) { return blend(color, Color.WHITE, f); }

    private static int blend(int a, int b, float f) { // f = نسبة اللون الثاني
        return Color.rgb(Math.round(Color.red(a) + (Color.red(b) - Color.red(a)) * f),
                Math.round(Color.green(a) + (Color.green(b) - Color.green(a)) * f),
                Math.round(Color.blue(a) + (Color.blue(b) - Color.blue(a)) * f));
    }

    private void loadReadingFace() {
        readingFace = null;
        int f = prefs.getInt("readfont", 2);
        fontScope = Math.max(0, Math.min(2, prefs.getInt("fontscope", 0)));
        if (f > 0 && f < FONT_RES.length) {
            try { readingFace = ResourcesCompat.getFont(this, FONT_RES[f]); } catch (Exception ignored) { }
        } else if (f >= FONT_RES.length) readingFace = extraFace(f);
    }

    private Typeface fontAt(int f) {
        if (f >= FONT_RES.length) return extraFace(f);
        if (f <= 0) return null;
        try { return ResourcesCompat.getFont(this, FONT_RES[f]); } catch (Exception e) { return null; }
    }

    private Drawable heroBackground() {
        if (!darkHero || !prefs.getBoolean("pattern", true)) return new ColorDrawable(heroBg);
        int size = dp(44);
        Bitmap bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas cv = new Canvas(bmp);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(Color.argb(20, 255, 255, 255));
        p.setStrokeWidth(dp(2));
        p.setStrokeCap(Paint.Cap.ROUND);
        float m = size / 2f, h = size * 0.16f;
        cv.drawLine(m - h, m, m + h, m, p);
        cv.drawLine(m, m - h, m, m + h, p);
        BitmapDrawable tile = new BitmapDrawable(getResources(), bmp);
        tile.setTileModeXY(Shader.TileMode.REPEAT, Shader.TileMode.REPEAT);
        return new LayerDrawable(new Drawable[]{new ColorDrawable(heroBg), tile});
    }

    // خلفية الصفحات حسب «النمط» المختار: سادة، أو نقش «+»، أو نقش هندسي، أو شبكة مربعات
    private Drawable pageBackground() {
        if (design != 6 && design != 7 && design != 9) return new ColorDrawable(page);
        int size = dp(design == 9 ? 18 : 40);
        Bitmap bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas cv = new Canvas(bmp);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        int line = night ? Color.WHITE : ink;
        p.setColor(Color.argb(design == 9 ? 26 : 22, Color.red(line), Color.green(line), Color.blue(line)));
        p.setStrokeWidth(dp(design == 9 ? 1 : 2));
        p.setStrokeCap(Paint.Cap.ROUND);
        if (design == 6) {
            float m = size / 2f, h = size * 0.16f;
            cv.drawLine(m - h, m, m + h, m, p);
            cv.drawLine(m, m - h, m, m + h, p);
        } else if (design == 7) {
            cv.drawLine(0, size, size, 0, p);
            cv.drawLine(-size / 2f, size / 2f, size / 2f, -size / 2f, p);
            cv.drawLine(size / 2f, size * 1.5f, size * 1.5f, size / 2f, p);
        } else {
            cv.drawLine(0, 0, size, 0, p);
            cv.drawLine(0, 0, 0, size, p);
        }
        BitmapDrawable tile = new BitmapDrawable(getResources(), bmp);
        tile.setTileModeXY(Shader.TileMode.REPEAT, Shader.TileMode.REPEAT);
        return new LayerDrawable(new Drawable[]{new ColorDrawable(page), tile});
    }

    private void updateFab() {
        if (fab == null || scrollView == null) return;
        boolean show = current.type != HOME && scrollView.getScrollY() > scrollView.getHeight() * 1.5f;
        fab.setVisibility(show ? View.VISIBLE : View.GONE);
    }

    private void addSwitchRow(LinearLayout parent, String label, boolean checked, BoolSetter setter) {
        LinearLayout row = newLin();
        row.setOrientation(LinearLayout.HORIZONTAL); row.setBaselineAligned(false);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(4), dp(5), dp(4), dp(5));
        TextView tv = text(label, 15, text, false);
        tv.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        Switch sw = new Switch(this);
        sw.setChecked(checked);
        int[][] states = {{android.R.attr.state_checked}, {}};
        sw.setThumbTintList(new ColorStateList(states, new int[]{accentStroke(), c("#F1F5F9")}));
        sw.setTrackTintList(new ColorStateList(states, new int[]{soft, night ? c("#4B5563") : c("#CBD5E1")}));
        sw.setOnCheckedChangeListener((b, isChecked) -> setter.set(isChecked));
        row.setOnClickListener(v -> sw.toggle());
        row.addView(tv);
        row.addView(sw);
        parent.addView(row);
    }

    private int accentStroke() { return darkHero && !night ? accent : ink; }

    private TextView moreButton(String label) {
        TextView b = button(label, solid, solid, onSolid, 12, 14);
        b.setSingleLine(false);
        b.setMaxLines(2);
        return b;
    }

    private void themeGrid(int from, int to, int sel) {
        LinearLayout rowL = null;
        for (int i = from; i < to; i++) {
            if ((i - from) % 2 == 0) {
                rowL = newLin();
                rowL.setOrientation(LinearLayout.HORIZONTAL); rowL.setBaselineAligned(false);
                contentContainer.addView(rowL, withBottom(matchWrap(), 8));
            }
            final int idx = i;
            boolean left = (i - from) % 2 == 0;
            rowL.addView(themeTile(i, i == sel && !golden(), v -> {
                prefs.edit().putInt("theme2", idx).apply();
                switchToOldStyle();
                rebuildAll();
            }), weighted(-1, left ? 0 : 5, left ? 5 : 0));
        }
    }

    // خيار خط: اسمه ونموذج مكتوب به
    private View fontOption(int f, boolean selected) {
        LinearLayout box = newLin();
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackground(rippleBox(selected ? soft : card, selected ? accentStroke() : border, 11, ink));
        box.setPadding(dp(12), dp(7), dp(12), dp(8));
        TextView n = text((selected ? "✓ " : "") + FONT_NAMES[f], 12.5f, selected ? onSoft : muted, true);
        box.addView(n);
        TextView sample = new TextView(this);
        sample.setText(FONT_SAMPLE);
        sample.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 17 * ui * Math.min(sysScale, 1.3f));
        sample.setTextColor(text);
        Typeface tf = fontAt(f);
        if (tf != null) sample.setTypeface(tf);
        sample.setLineSpacing(dp(3), 1f);
        box.addView(sample);
        box.setOnClickListener(v -> {
            prefs.edit().putInt("readfont", f).apply();
            loadReadingFace();
            if (fontScope > 0) rebuildAll(); else refreshKeepingScroll();
            toast("الخط المختار: " + FONT_NAMES[f].split(" — ")[0]);
        });
        return box;
    }

    // صفحة «المزيد» للمظهر: 12 مظهرًا، 10 أزرار، 10 أنماط
    /** النسخة المصغرة: الكتب المرفقة تُستورد مرة عند أول تشغيل إلى قسم واحد */
    private void liteFirstRun() {
        try {
            JSONObject cfg = new JSONObject(new String(readAll(getAssets().open("lite/lite.json")), StandardCharsets.UTF_8));
            liteTitle = cfg.optString("title", liteTitle);
            headerTitle.setText(liteTitle);
            int ver = cfg.optInt("version", 1);
            if (prefs.getInt("lite_ver", 0) >= ver) return;
            JSONArray files = cfg.getJSONArray("books");
            List<Uri> uris = new ArrayList<>();
            File dir = new File(getCacheDir(), "lite");
            //noinspection ResultOfMethodCallIgnored
            dir.mkdirs();
            for (int i = 0; i < files.length(); i++) {
                String fn = files.getString(i);
                File f = new File(dir, fn);
                try (InputStream in = getAssets().open("lite/" + fn); OutputStream o = new FileOutputStream(f)) { byte[] buf = new byte[65536]; int n; while ((n = in.read(buf)) > 0) o.write(buf, 0, n); }
                // ما استُورد من قبل لا يتكرر
                boolean have = false;
                for (LibraryDb.BookRow br : lib.books(-1, 0)) if (br.title.equals(fn.replaceAll("\\.epub$", ""))) { have = true; break; }
                if (!have) uris.add(Uri.fromFile(f));
            }
            prefs.edit().putInt("lite_ver", ver).putInt("index_mode", 0).apply();
            if (uris.isEmpty()) return;
            long cat = -1;
            for (LibraryDb.Cat c : lib.cats()) if (c.name.equals(liteTitle)) cat = c.id;
            if (cat < 0) cat = lib.addCat(liteTitle);
            toast("تُجهَّز الكتب (" + uris.size() + ") لأول مرة…");
            startImport(uris, cat);
        } catch (Exception e) { android.util.Log.w("Maktabati", "lite " + e); }
    }

    private void renderLiteBooks() {
        contentContainer.addView(sectionLabel("الكتب"));
        List<LibraryDb.BookRow> bs = lib.books(-1, 0);
        if (bs.isEmpty()) { contentContainer.addView(text(importing ? "⏳ تُجهَّز الكتب لأول مرة… انتظر قليلًا" : "لا كتب بعد", 14, muted, false)); return; }
        for (LibraryDb.BookRow b : bs) {
            LinearLayout cd = cardBox();
            cd.addView(titleText(b.title, 15.5f));
            cd.addView(text(arNum(b.pages) + " صفحة" + (b.lastPg > 1 ? "  •  وقفتَ عند ص " + arNum(b.lastPg) : ""), 12.5f, muted, false), withTop(matchWrap(), 3));
            cd.setOnClickListener(v -> openBook(b.id));
            contentContainer.addView(cd);
        }
    }

    static final String[] HOME_KEYS = {"clock", "research", "books", "file", "play", "sources", "search", "speaker", "verify", "grid", "folder"};
    static final String[] HOME_NAMES = {"متابعة القراءة", "الباحث المحقِّق", "كتبي", "مقالاتي", "التفريغات", "مصادر الكتب", "البحث الخارجي", "الاستماع", "التحقيق", "الأدوات", "ترتيب الأقسام"};

    private List<String> homeOrder() {
        List<String> l = new ArrayList<>();
        for (String k : prefs.getString("home_order", "").split(",")) if (!k.isEmpty() && java.util.Arrays.asList(HOME_KEYS).contains(k) && !l.contains(k)) l.add(k);
        for (int i = 0; i < HOME_KEYS.length; i++) if (!l.contains(HOME_KEYS[i])) l.add(Math.min(i, l.size()), HOME_KEYS[i]);
        return l;
    }

    private Set<String> homeHidden() { return new HashSet<>(java.util.Arrays.asList(prefs.getString("home_hidden", "").split(","))); }

    /** مربعات الرئيسية أو الأقسام: عدد الأعمدة وشكلها كما اختار في «العرض والمقاسات» */
    private void addTiles(List<Object[]> items, boolean main) {
        int cols = Math.max(1, Math.min(4, prefs.getInt(main ? "home_cols" : "cat_cols", 2)));
        int style = prefs.getInt("tile_style", 0); // 0 بطاقة، 1 مدمج، 2 سطر
        LinearLayout row = null;
        for (int i = 0; i < items.size(); i++) {
            Object[] it = items.get(i);
            if (i % cols == 0) { row = newLin(); row.setOrientation(LinearLayout.HORIZONTAL); contentContainer.addView(row, withBottom(matchWrap(), style == 2 ? 6 : 8)); }
            final String key = (String) it[0];
            LinearLayout t = newLin();
            t.setOrientation(style == 2 ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);
            t.setGravity(style == 2 ? Gravity.CENTER_VERTICAL | Gravity.START : Gravity.CENTER);
            int pv = style == 1 ? 7 : style == 2 ? 10 : 12;
            t.setPadding(dp(style == 2 ? 14 : 8), dp(pv), dp(style == 2 ? 14 : 8), dp(pv));
            t.setBackground(surface(14, true));
            TextView n = titleText((String) it[1], style == 1 ? 13.5f : 15);
            if (main) n.setText(withIcon(key, (String) it[1]));
            n.setGravity(style == 2 ? Gravity.START : Gravity.CENTER);
            n.setMaxLines(2);
            TextView sub = text((String) it[2], style == 1 ? 11.5f : 12.5f, muted, false);
            sub.setGravity(style == 2 ? Gravity.END : Gravity.CENTER);
            sub.setSingleLine(true);
            sub.setEllipsize(TextUtils.TruncateAt.END);
            if (style == 2) { t.addView(n, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)); t.addView(sub, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)); }
            else { t.addView(n); if (!(style == 1 && cols >= 3)) t.addView(sub); }
            t.setOnClickListener(v -> {
                if (key.startsWith("cat:")) { Screen s2 = new Screen(BOOKS); s2.cat = Long.parseLong(key.substring(4)); navigate(s2); }
                else homeTile(key);
            });
            int col = i % cols;
            row.addView(t, weighted(-1, col == 0 ? 0 : 4, col == cols - 1 ? 0 : 4));
        }
        if (row != null && items.size() % cols != 0) for (int j = items.size() % cols; j < cols; j++) row.addView(new View(this), weighted(-1, 4, j == cols - 1 ? 0 : 4));
    }

    /** نماذج جاهزة وضبط يدوي للعرض: حجم الواجهة، والإطارات، والمربعات وترتيبها */
    private void renderDisplay() {
        TextView intro = text("يُضبط التطبيق آليًّا حسب شاشة الجهاز. وإن رأيت شيئًا لا يناسب هاتفك فاختر نموذجًا جاهزًا أو اضبطه بنفسك هنا، ويبقى اختيارك هو المعتمد كلما فتحت التطبيق.", 13, muted, false);
        intro.setLineSpacing(dp(3), 1f);
        contentContainer.addView(intro, withBottom(matchWrap(), 10));
        contentContainer.addView(sectionLabel("نماذج جاهزة"));
        String[][] presets = {{"الأصلي (تلقائي)", "0", "1", "2", "2", "0"}, {"مدمج: ٣ أعمدة", "0", "1", "3", "3", "1"}, {"قائمة: سطر لكل مربع", "0", "1", "1", "2", "2"},
                {"كبير وواضح", "115", "2", "2", "2", "0"}, {"صغير لشاشة ضيقة", "90", "1", "2", "3", "1"}, {"لوحي: ٤ أعمدة", "0", "1", "4", "4", "0"}};
        LinearLayout pr = null;
        for (int i = 0; i < presets.length; i++) {
            if (i % 2 == 0) { pr = newLin(); pr.setOrientation(LinearLayout.HORIZONTAL); contentContainer.addView(pr, withBottom(matchWrap(), 6)); }
            String[] p = presets[i];
            TextView b = button(p[0], card, neutralBorder, text, 12, 13.5f);
            b.setOnClickListener(v -> {
                prefs.edit().putInt("ui_scale", Integer.parseInt(p[1])).putInt("stroke", Integer.parseInt(p[2])).putInt("home_cols", Integer.parseInt(p[3]))
                        .putInt("cat_cols", Integer.parseInt(p[4])).putInt("tile_style", Integer.parseInt(p[5])).apply();
                toast("طُبّق: " + p[0]);
                computeScale(); rebuildAll();
            });
            pr.addView(b, weighted(44, i % 2 == 0 ? 0 : 3, i % 2 == 0 ? 3 : 0));
        }
        contentContainer.addView(sectionLabel("حجم الواجهة"));
        int[] scales = {0, 85, 92, 100, 108, 115, 125};
        String[] sl = {"تلقائي", "٨٥٪", "٩٢٪", "١٠٠٪", "١٠٨٪", "١١٥٪", "١٢٥٪"};
        int cur = 0; for (int i = 0; i < scales.length; i++) if (scales[i] == prefs.getInt("ui_scale", 0)) cur = i;
        HorizontalScrollView hs = new HorizontalScrollView(this);
        hs.setPadding(0, dp(2), 0, dp(4)); hs.setClipToPadding(false); hs.setHorizontalScrollBarEnabled(false);
        LinearLayout sr = newLin(); sr.setOrientation(LinearLayout.HORIZONTAL);
        for (int i = 0; i < scales.length; i++) {
            final int v0 = scales[i];
            boolean on = i == cur;
            TextView b = button(sl[i], on ? solid : card, on ? solid : neutralBorder, on ? onSolid : text, 10, 13);
            b.setOnClickListener(v -> { prefs.edit().putInt("ui_scale", v0).apply(); computeScale(); rebuildAll(); });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(66), dp(38)); lp.setMarginEnd(dp(5));
            sr.addView(b, lp);
        }
        hs.addView(sr);
        contentContainer.addView(hs, withBottom(matchWrap(), 8));
        contentContainer.addView(labelSmall("سُمك الإطارات"));
        contentContainer.addView(segmented(new String[]{"رفيع", "عادي", "سميك"}, prefs.getInt("stroke", 1), i -> { prefs.edit().putInt("stroke", i).apply(); rebuildAll(); }), withBottom(matchWrap(), 8));
        contentContainer.addView(labelSmall("مربعات الرئيسية: عدد الأعمدة"));
        contentContainer.addView(segmented(new String[]{"١", "٢", "٣", "٤"}, prefs.getInt("home_cols", 2) - 1, i -> { prefs.edit().putInt("home_cols", i + 1).apply(); }), withBottom(matchWrap(), 8));
        contentContainer.addView(labelSmall("مربعات الأقسام: عدد الأعمدة"));
        contentContainer.addView(segmented(new String[]{"١", "٢", "٣", "٤"}, prefs.getInt("cat_cols", 2) - 1, i -> { prefs.edit().putInt("cat_cols", i + 1).apply(); }), withBottom(matchWrap(), 8));
        contentContainer.addView(labelSmall("شكل المربعات"));
        contentContainer.addView(segmented(new String[]{"بطاقة", "مدمج", "سطر"}, prefs.getInt("tile_style", 0), i -> { prefs.edit().putInt("tile_style", i).apply(); }), withBottom(matchWrap(), 8));
        addSwitchRow(contentContainer, "إخفاء مربعات الأقسام في الرئيسية", prefs.getBoolean("hide_cat_tiles", false), b -> prefs.edit().putBoolean("hide_cat_tiles", b).apply());
        contentContainer.addView(sectionLabel("ترتيب مربعات الرئيسية وإظهارها"));
        List<String> order = homeOrder();
        Set<String> hidden = homeHidden();
        for (int i = 0; i < order.size(); i++) {
            final int idx = i;
            String k = order.get(i);
            int ni = java.util.Arrays.asList(HOME_KEYS).indexOf(k);
            LinearLayout r = newLin(); r.setOrientation(LinearLayout.HORIZONTAL); r.setGravity(Gravity.CENTER_VERTICAL);
            r.setPadding(dp(12), dp(4), dp(8), dp(4));
            r.setBackground(surface(12, false));
            boolean hid = hidden.contains(k);
            TextView n = text("", 14.5f, hid ? muted : text, true);
            n.setText(withIcon(k, HOME_NAMES[ni]));
            r.addView(n, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            TextView up = button("▲", card, neutralBorder, text, 8, 13), dn = button("▼", card, neutralBorder, text, 8, 13), eye = button(hid ? "إظهار" : "إخفاء", card, neutralBorder, hid ? accent : muted, 8, 12.5f);
            up.setOnClickListener(v -> { if (idx > 0) { List<String> o = homeOrder(); java.util.Collections.swap(o, idx, idx - 1); prefs.edit().putString("home_order", android.text.TextUtils.join(",", o)).apply(); refreshKeepingScroll(); } });
            dn.setOnClickListener(v -> { List<String> o = homeOrder(); if (idx < o.size() - 1) { java.util.Collections.swap(o, idx, idx + 1); prefs.edit().putString("home_order", android.text.TextUtils.join(",", o)).apply(); refreshKeepingScroll(); } });
            eye.setOnClickListener(v -> { Set<String> h = homeHidden(); if (h.contains(k)) h.remove(k); else h.add(k); h.remove(""); prefs.edit().putString("home_hidden", android.text.TextUtils.join(",", h)).apply(); refreshKeepingScroll(); });
            r.addView(up, new LinearLayout.LayoutParams(dp(38), dp(34)));
            LinearLayout.LayoutParams dl = new LinearLayout.LayoutParams(dp(38), dp(34)); dl.setMarginStart(dp(4)); r.addView(dn, dl);
            LinearLayout.LayoutParams el = new LinearLayout.LayoutParams(dp(62), dp(34)); el.setMarginStart(dp(4)); r.addView(eye, el);
            contentContainer.addView(r, withBottom(matchWrap(), 5));
        }
        TextView reset = button("↺ ضبط آلي حسب الجهاز (إرجاع كل ما سبق)", card, neutralBorder, text, 12, 14);
        reset.setOnClickListener(v -> {
            prefs.edit().remove("ui_scale").remove("stroke").remove("home_cols").remove("cat_cols").remove("tile_style").remove("home_order").remove("home_hidden").remove("hide_cat_tiles").apply();
            computeScale(); rebuildAll(); toast("رجع العرض إلى الضبط الآلي");
        });
        contentContainer.addView(reset, withTop(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(46)), 10));
    }

    private void renderMoreLook(Screen sc) {
        headerTitle.setText("المزيد من المظاهر");
        contentContainer.addView(segmented(new String[]{"المظاهر (" + (THEMES.length - BASE_THEMES) + ")",
                "الأزرار (" + BTN_STYLES.length + ")", "الأنماط (" + DESIGNS.length + ")", "العرض"}, sc.tab, i -> {
            sc.tab = i; sc.scrollY = 0; render(sc);
        }), withBottom(matchWrap(), 12));
        if (sc.tab == 3) { renderDisplay(); return; }
        if (sc.tab == 0) {
            themeGrid(BASE_THEMES, THEMES.length, prefs.getInt("theme2", 0));
            TextView note = text("«عكسي»: نفس الألوان، لكن الخلفية بلون الأزرار والأزرار بلون الخلفية.\n"
                    + "للرجوع إلى ألوانك الأصلية اختر أحدها من صفحة الإعدادات.", 12, muted, false);
            note.setLineSpacing(dp(3), 1f);
            note.setPadding(dp(2), dp(6), dp(2), 0);
            contentContainer.addView(note);
        } else if (sc.tab == 1) {
            LinearLayout rowL = null;
            for (int i = 0; i < BTN_STYLES.length; i++) {
                if (i % 2 == 0) {
                    rowL = newLin();
                    rowL.setOrientation(LinearLayout.HORIZONTAL); rowL.setBaselineAligned(false);
                    contentContainer.addView(rowL, withBottom(matchWrap(), 8));
                }
                final int idx = i;
                LinearLayout t = newLin();
                t.setOrientation(LinearLayout.VERTICAL);
                t.setGravity(Gravity.CENTER);
                t.setPadding(dp(10), dp(10), dp(10), dp(8));
                t.setBackground(rippleBox(card, i == btnStyle ? c("#C5A35C") : border, 12, ink));
                TextView demo = styledButton("بحث", solid, solid, onSolid, 12, 14, i);
                t.addView(demo, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(38)));
                TextView n = text((i == btnStyle ? "✓ " : "") + BTN_STYLES[i], 11.5f, text, i == btnStyle);
                n.setGravity(Gravity.CENTER);
                n.setPadding(0, dp(6), 0, 0);
                t.addView(n);
                t.setOnClickListener(v -> { prefs.edit().putInt("btnstyle", idx).apply(); rebuildAll(); });
                demo.setOnClickListener(v -> { prefs.edit().putInt("btnstyle", idx).apply(); rebuildAll(); });
                rowL.addView(t, weighted(-1, i % 2 == 0 ? 0 : 5, i % 2 == 0 ? 5 : 0));
            }
        } else {
            LinearLayout rowL = null;
            for (int i = 0; i < DESIGNS.length; i++) {
                if (i % 2 == 0) {
                    rowL = newLin();
                    rowL.setOrientation(LinearLayout.HORIZONTAL); rowL.setBaselineAligned(false);
                    contentContainer.addView(rowL, withBottom(matchWrap(), 8));
                }
                final int idx = i;
                rowL.addView(designTile(i, i == design, v -> { prefs.edit().putInt("design", idx).apply(); rebuildAll(); }),
                        weighted(-1, i % 2 == 0 ? 0 : 5, i % 2 == 0 ? 5 : 0));
            }
        }
    }

    // معاينة مصغّرة للنمط: ثلاثة أسطر كما ستظهر القوائم
    private View designTile(int d, boolean selected, View.OnClickListener l) {
        LinearLayout tile = newLin();
        tile.setOrientation(LinearLayout.VERTICAL);
        tile.setPadding(dp(6), dp(6), dp(6), dp(6));
        tile.setBackground(rippleBox(card, selected ? c("#C5A35C") : border, 12, ink));
        int saved = design, savedPage = page, savedBorder = border;
        design = d;
        if (d == 8) { page = Color.WHITE; }
        LinearLayout prev = newLin();
        prev.setOrientation(LinearLayout.VERTICAL);
        prev.setPadding(dp(6), dp(6), dp(6), dp(6));
        prev.setBackground(pageBackground());
        for (int r = 0; r < 3; r++) {
            TextView row = text(r == 0 && d == 4 ? "عنوان" : "", 9, onSolid, true);
            row.setGravity(Gravity.CENTER);
            row.setBackground(r == 0 && d == 4 ? roundBox(solid, solid, 4) : surface(6, false));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(d == 2 ? 11 : 16));
            lp.bottomMargin = dp(d == 1 ? 0 : d == 2 ? 3 : 4);
            prev.addView(row, lp);
        }
        design = saved; page = savedPage; border = savedBorder;
        tile.addView(prev, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(76)));
        TextView n = text((selected ? "✓ " : "") + DESIGNS[d], 11.5f, text, selected);
        n.setGravity(Gravity.CENTER);
        n.setPadding(0, dp(5), 0, 0);
        tile.addView(n);
        tile.setOnClickListener(l);
        return tile;
    }

    // صفحة «المزيد» للخطوط: 12 خطًا عربيًا مع نموذج لكل خط
    private void renderMoreFonts() {
        headerTitle.setText("المزيد من الخطوط");
        TextView note = text("اضغط على الخط لتجربته فورًا. يمكنك الرجوع إلى خط الهاتف أو النسخ من صفحة الإعدادات. أميري هو خط الكتب الافتراضي.", 12.5f, muted, false);
        note.setPadding(dp(2), 0, dp(2), dp(8));
        contentContainer.addView(note);
        int rf = prefs.getInt("readfont", 2);
        TextView add = button("＋ إضافة خط من هاتفك (ttf أو otf) — مثل خط «المهند»", card, neutralBorder, text, 12, 14);
        add.setOnClickListener(v -> { try { fontLauncher.launch(new String[]{"*/*"}); } catch (ActivityNotFoundException e) { toast("لا يوجد مدير ملفات في الهاتف"); } });
        contentContainer.addView(add, withBottom(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(48)), 10));
        for (int f = BASE_FONTS; f < FONT_NAMES.length; f++) contentContainer.addView(fontOption(f, rf == f), withBottom(matchWrap(), 6));
    }

    private View themeTile(int i, boolean selected, View.OnClickListener l) {
        boolean classic = i == CLASSIC;
        int hero = c(THEMES[i][1]), acc = c(THEMES[i][2]);
        LinearLayout tile = newLin();
        tile.setOrientation(LinearLayout.VERTICAL);
        tile.setPadding(dp(4), dp(4), dp(4), dp(4));
        tile.setBackground(rippleBox(selected ? card : Color.TRANSPARENT,
                selected ? c("#C5A35C") : Color.TRANSPARENT, 12, ink));
        FrameLayout prev = new FrameLayout(this);
        int bg = classic ? c("#F8FAFC") : hero;
        prev.setBackground(roundBox(bg, classic ? c("#E2E8F0") : bg, 10));
        TextView pill = text("بحث", 12, classic ? Color.WHITE : hero, true);
        pill.setBackground(roundBox(acc, acc, 12));
        pill.setPadding(dp(14), dp(3), dp(14), dp(3));
        prev.addView(pill, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER));
        if (selected) {
            TextView chk = text("✓", 11, c("#182B26"), true);
            chk.setGravity(Gravity.CENTER);
            chk.setBackground(roundBox(c("#C5A35C"), c("#C5A35C"), 10));
            FrameLayout.LayoutParams cl = new FrameLayout.LayoutParams(dp(20), dp(20), Gravity.TOP | Gravity.RIGHT);
            cl.setMargins(0, dp(4), dp(6), 0);
            prev.addView(chk, cl);
        }
        tile.addView(prev, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(54)));
        TextView name = text(THEMES[i][0], 12, text, true);
        name.setGravity(Gravity.CENTER);
        name.setPadding(0, dp(4), 0, 0);
        tile.addView(name);
        tile.setOnClickListener(l);
        return tile;
    }

    private TextView sectionLabel(String s) {
        if (design == 4) { // نمط «عناوين بخلفية»
            TextView tv = text(s, 15, onSolid, true);
            tv.setBackground(roundBox(solid, solid, 8));
            tv.setPadding(dp(10), dp(5), dp(10), dp(5));
            LinearLayout.LayoutParams lp = matchWrap();
            lp.setMargins(0, dp(12), 0, dp(10));
            tv.setLayoutParams(lp);
            return tv;
        }
        TextView tv = text(s, 16, text, true);
        tv.setPadding(0, dp(12), 0, dp(10));
        return tv;
    }

    private TextView labelSmall(String s) {
        TextView tv = text(s, 14, muted, false);
        tv.setPadding(dp(2), 0, dp(2), dp(6));
        return tv;
    }

    private View segmented(String[] labels, int selected, IntPick onPick) {
        LinearLayout row = newLin();
        row.setOrientation(LinearLayout.HORIZONTAL); row.setBaselineAligned(false);
        fillSegmented(row, labels, selected, onPick);
        return row;
    }

    /** الزر المختار يُظلَّل فورًا، ولو كان داخل نافذة لا تُعاد رسمها */
    private void fillSegmented(LinearLayout row, String[] labels, int selected, IntPick onPick) {
        row.removeAllViews();
        for (int i = 0; i < labels.length; i++) {
            final int idx = i;
            boolean on = i == selected;
            TextView b = button(labels[i], on ? solid : card, on ? solid : neutralBorder, on ? onSolid : text, 10, 13);
            b.setOnClickListener(v -> { fillSegmented(row, labels, idx, onPick); onPick.pick(idx); });
            row.addView(b, weighted(38, i == 0 ? 0 : 3, i == labels.length - 1 ? 0 : 3));
        }
    }

    private void share(String s) {
        Intent i = new Intent(Intent.ACTION_SEND);
        i.setType("text/plain");
        i.putExtra(Intent.EXTRA_TEXT, s);
        try { startActivity(Intent.createChooser(i, "مشاركة")); }
        catch (ActivityNotFoundException e) { toast("لا يوجد برنامج للمشاركة"); }
    }

    private void copyText(String s) {
        ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        cm.setPrimaryClip(ClipData.newPlainText("نص", s));
    }

    // ======================================================================
    // النوافذ المنبثقة
    // ======================================================================
    private LinearLayout dialogBox(String title) {
        LinearLayout v = newLin();
        v.setOrientation(LinearLayout.VERTICAL);
        v.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        v.setPadding(dp(18), dp(14), dp(18), dp(20));
        TextView t = text(title, 15, ink, true);
        t.setPadding(0, 0, 0, dp(8));
        v.addView(t);
        return v;
    }

    private AlertDialog topDlg;

    private void showDialog(AlertDialog dlg) {
        topDlg = dlg;
        dlg.show();
        if (dlg.getWindow() != null) {
            dlg.getWindow().setBackgroundDrawable(roundBox(card, card, 16));
            dlg.getWindow().getDecorView().setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        }
    }

    private void showSheet(String title, List<String> labels, List<Runnable> actions) {
        LinearLayout v = dialogBox(title);
        v.setPadding(0, dp(14), 0, dp(8));
        v.getChildAt(0).setPadding(dp(18), 0, dp(18), dp(10));
        v.addView(divider(), new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, dp(1))));
        ScrollView sv = new ScrollView(this);
        LinearLayout list = newLin();
        list.setOrientation(LinearLayout.VERTICAL);
        list.setPadding(0, 0, 0, dp(6));
        sv.addView(list);
        AlertDialog dlg = new AlertDialog.Builder(this).setView(v).create();
        for (int i = 0; i < labels.size(); i++) {
            final Runnable r = actions.get(i);
            TextView item = text(labels.get(i), 15, text, false);
            item.setPadding(dp(18), dp(13), dp(18), dp(13));
            item.setBackground(rippleBox(Color.TRANSPARENT, Color.TRANSPARENT, 0, ink));
            item.setOnClickListener(x -> { dlg.dismiss(); r.run(); });
            list.addView(item, matchWrap());
        }
        v.addView(sv, matchWrap());
        showDialog(dlg);
    }

    private void confirmDelete(String title, String msg, String yes, Runnable action) {
        LinearLayout v = dialogBox(title);
        TextView t = text(msg, 14, text, false);
        t.setLineSpacing(dp(5), 1f);
        v.addView(t);
        AlertDialog dlg = new AlertDialog.Builder(this).setView(v).create();
        LinearLayout btns = newLin();
        btns.setOrientation(LinearLayout.HORIZONTAL); btns.setBaselineAligned(false);
        TextView no = button("إلغاء", card, neutralBorder, text, 10, 15);
        TextView ok = button(yes, c("#B91C1C"), c("#B91C1C"), Color.WHITE, 10, 15);
        no.setOnClickListener(x -> dlg.dismiss());
        ok.setOnClickListener(x -> { dlg.dismiss(); action.run(); });
        btns.addView(no, weighted(44, 0, 4));
        btns.addView(ok, weighted(44, 4, 0));
        v.addView(btns, withTop(matchWrap(), 14));
        showDialog(dlg);
    }

    private void showInfo(String title, String msg) {
        LinearLayout v = dialogBox(title);
        TextView t = text(msg, 14, text, false);
        t.setLineSpacing(dp(4), 1f);
        ScrollView sv = new ScrollView(this);
        sv.addView(t);
        v.addView(sv, matchWrap());
        AlertDialog dlg = new AlertDialog.Builder(this).setView(v).create();
        TextView ok = button("حسنًا", solid, solid, onSolid, 10, 15);
        ok.setOnClickListener(x -> dlg.dismiss());
        v.addView(ok, withTop(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(44)), 12));
        showDialog(dlg);
    }

    private static String shorten(String s, int n) {
        if (s.length() <= n) return s;
        int cut = s.lastIndexOf(' ', n);
        return s.substring(0, cut > 0 ? cut : n) + " …";
    }

    private TextView badge(String num) {
        TextView b = text(num, 13, badgeTxt, true);
        b.setBackground(roundBox(badgeBg, badgeBg, 8));
        b.setPadding(dp(8), dp(2), dp(8), dp(2));
        b.setTextDirection(View.TEXT_DIRECTION_LTR);
        return b;
    }

    private View divider() {
        View d = new View(this);
        d.setBackgroundColor(border);
        return d;
    }

    private LinearLayout.LayoutParams dividerLp() {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, dp(1)));
        lp.setMargins(0, dp(10), 0, dp(10));
        return lp;
    }

    // نص الواجهة: يكبر مع الشاشة، ويتبع خط الهاتف بحدّ أقصى حتى لا تخرج الأزرار عن أماكنها
    private void size(TextView tv, float sp) {
        tv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, sp * ui * Math.min(sysScale, 1.3f));
    }

    private TextView text(String s, float sp, int color, boolean bold) {
        TextView tv = new TextView(this);
        tv.setText(s);
        size(tv, sp);
        tv.setTextColor(color);
        Typeface f = uiFace();
        if (bold || f != null) tv.setTypeface(f, bold ? Typeface.BOLD : Typeface.NORMAL);
        return tv;
    }

    // خط الواجهة: يتبع خط القراءة إذا اخترت «كل التطبيق»
    private Typeface uiFace() { return fontScope == 2 ? readingFace : null; }

    // عناوين الحلقات والتحقيقات: تتبع خط القراءة إذا اخترت «النصوص والعناوين» أو «كل التطبيق»
    private TextView titleText(String s, float sp) {
        TextView tv = text(s, sp, text, true);
        if (fontScope >= 1 && readingFace != null) tv.setTypeface(readingFace, Typeface.BOLD);
        return tv;
    }

    private TextView button(String label, int fill, int stroke, int textColor, int radiusDp, float sp) {
        return styledButton(label, fill, stroke, textColor, radiusDp, sp, btnStyle);
    }

    // الزر حسب «شكل الأزرار» المختار في صفحة «المزيد»
    private TextView styledButton(String label, int fill, int stroke, int textColor, int radiusDp, float sp, int style) {
        TextView b = new TextView(this);
        b.setText(label);
        size(b, sp);
        b.setTypeface(uiFace(), Typeface.BOLD);
        b.setGravity(Gravity.CENTER);
        b.setSingleLine(true);
        b.setEllipsize(TextUtils.TruncateAt.END);
        b.setPadding(dp(8), 0, dp(8), 0);
        b.setClickable(true);
        b.setFocusable(true);
        if (fill == 0 && stroke == 0) { b.setTextColor(textColor); return b; }
        boolean strong = fill == solid || fill == accent || fill == midBg;
        int sw = 1;
        Drawable custom = null;
        switch (style) {
            case 1: radiusDp = 24; break;
            case 2: radiusDp = 4; break;
            case 3:
                if (strong) {
                    textColor = luminance(fill) > 0.55 && !night ? ink : fill;
                    stroke = fill; fill = card; sw = 2;
                }
                break;
            case 4:
                b.setElevation(dp(3));
                if (!strong) stroke = Color.TRANSPARENT;
                break;
            case 5:
                if (strong) {
                    GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.RIGHT_LEFT,
                            new int[]{fill, blend(fill, Color.WHITE, 0.32f)});
                    g.setCornerRadius(dp(radiusDp));
                    custom = g;
                }
                break;
            case 6:
                if (fill == solid && accent != solid) { fill = accent; stroke = accent; textColor = onAccent; }
                break;
            case 7: sw = 3; if (stroke != Color.TRANSPARENT || strong) stroke = accentStroke() == fill ? blend(fill, Color.WHITE, 0.5f) : accentStroke(); break;
            case 8: {
                radiusDp = 0;
                LayerDrawable ld = new LayerDrawable(new Drawable[]{roundBoxW(fill, Color.TRANSPARENT, 0, 1),
                        roundBoxW(strong ? accentStroke() == fill ? onSolid : accentStroke() : ink, Color.TRANSPARENT, 0, 1)});
                ld.setLayerGravity(1, Gravity.BOTTOM | Gravity.FILL_HORIZONTAL);
                ld.setLayerHeight(1, dp(3));
                custom = ld;
                break;
            }
            case 9:
                if (strong) {
                    textColor = luminance(fill) > 0.55 && !night ? ink : fill;
                    fill = Color.argb(night ? 60 : 38, Color.red(fill), Color.green(fill), Color.blue(fill));
                    stroke = Color.TRANSPARENT;
                }
                radiusDp = Math.max(radiusDp, 14);
                break;
        }
        b.setTextColor(textColor);
        int rc = Color.argb(48, Color.red(textColor), Color.green(textColor), Color.blue(textColor));
        GradientDrawable mask = new GradientDrawable();
        mask.setColor(Color.WHITE);
        mask.setCornerRadius(dp(radiusDp));
        b.setBackground(new RippleDrawable(ColorStateList.valueOf(rc),
                custom != null ? custom : roundBoxW(fill, stroke, radiusDp, sw), mask));
        return b;
    }

    private TextView iconButton(String symbol, int color) {
        TextView b = new TextView(this);
        b.setText(symbol);
        size(b, 24);
        b.setTextColor(color);
        b.setGravity(Gravity.CENTER);
        b.setBackground(rippleBox(Color.TRANSPARENT, Color.TRANSPARENT, 22, color));
        b.setLayoutParams(new LinearLayout.LayoutParams(dp(44), dp(44)));
        b.setClickable(true);
        return b;
    }

    private TextView navButton(String label, View.OnClickListener l) {
        TextView b = new TextView(this);
        b.setText(label);
        b.setGravity(Gravity.CENTER);
        size(b, 12.5f);
        b.setTextColor(muted);
        b.setTypeface(uiFace(), Typeface.BOLD);
        b.setPadding(dp(2), dp(5), dp(2), dp(5));
        b.setBackground(rippleBox(Color.TRANSPARENT, Color.TRANSPARENT, 12, ink));
        b.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        b.setOnClickListener(l);
        // كل اسم في سطر واحد تحت أيقونته: إن ضاق المكان يصغر الخط قليلًا بدل أن ينكسر الاسم
        b.setMaxLines(2);
        b.setHorizontallyScrolling(false);
        final float base = b.getTextSize();
        b.addOnLayoutChangeListener((v, l2, t, r, bt, ol, ot, or, ob) -> {
            if (r - l2 != or - ol) v.post(() -> fitLines((TextView) v, base));
        });
        return b;
    }

    // يصغّر الخط حتى يتسع أطول سطر لعرض الزر (بحد أدنى 70% من الحجم الأصلي)
    private void fitLines(TextView b, float base) {
        int avail = b.getWidth() - b.getPaddingLeft() - b.getPaddingRight();
        if (avail <= 0) return;
        android.text.TextPaint p = new android.text.TextPaint(b.getPaint());
        p.setTextSize(base);
        float widest = 0;
        for (String line : b.getText().toString().split("\n")) widest = Math.max(widest, p.measureText(line));
        float want = widest <= avail ? base : Math.max(base * 0.7f, base * avail / widest);
        if (Math.abs(want - b.getTextSize()) > 0.5f) {
            b.setTextSize(TypedValue.COMPLEX_UNIT_PX, want);
        }
    }

    private LinearLayout cardBox() {
        LinearLayout cardV = newLin();
        cardV.setOrientation(LinearLayout.VERTICAL);
        cardV.setBackground(surface(14, false));
        int pd = design == 2 ? 10 : 14;
        cardV.setPadding(dp(pd), dp(pd), dp(pd), dp(pd));
        LinearLayout.LayoutParams lp = matchWrap();
        lp.setMargins(0, 0, 0, dp(design == 1 ? 0 : design == 2 ? 8 : 12));
        cardV.setLayoutParams(lp);
        return cardV;
    }

    // خلفية مستديرة مع تأثير لمس خفيف داخل الشكل (بلا ظل النظام الذي يقطع الإطار)
    private Drawable rippleBox(int fill, int stroke, int radiusDp, int color) {
        int rc = Color.argb(48, Color.red(color), Color.green(color), Color.blue(color));
        GradientDrawable mask = new GradientDrawable();
        mask.setColor(Color.WHITE);
        mask.setCornerRadius(dp(radiusDp));
        return new RippleDrawable(ColorStateList.valueOf(rc), roundBox(fill, stroke, radiusDp), mask);
    }

    private GradientDrawable roundBoxW(int fillColor, int strokeColor, int radiusDp, float strokeDp) {
        GradientDrawable gd = new GradientDrawable();
        gd.setColor(fillColor);
        if (strokeColor != Color.TRANSPARENT) gd.setStroke(Math.max(1, dp(strokeDp * strokeK())), strokeColor);
        gd.setCornerRadius(dp(radiusDp));
        return gd;
    }

    // خلفية البطاقات والأسطر حسب «النمط» المختار
    private Drawable surface(int radiusDp, boolean ripple) {
        Drawable d;
        switch (design) {
            case 1: {
                LayerDrawable ld = new LayerDrawable(new Drawable[]{new ColorDrawable(Color.TRANSPARENT), new ColorDrawable(border)});
                ld.setLayerGravity(1, Gravity.BOTTOM | Gravity.FILL_HORIZONTAL);
                ld.setLayerHeight(1, Math.max(1, dp(1)));
                d = ld;
                radiusDp = 0;
                break;
            }
            case 2: d = roundBox(card, border, Math.min(radiusDp, 8)); radiusDp = Math.min(radiusDp, 8); break;
            case 3: {
                GradientDrawable stripe = new GradientDrawable();
                stripe.setColor(accentStroke());
                float r = dp(radiusDp);
                stripe.setCornerRadii(new float[]{0, 0, r, r, r, r, 0, 0});
                LayerDrawable ld = new LayerDrawable(new Drawable[]{roundBox(card, border, radiusDp), stripe});
                ld.setLayerGravity(1, Gravity.RIGHT | Gravity.FILL_VERTICAL);
                ld.setLayerWidth(1, dp(5));
                d = ld;
                break;
            }
            case 5: d = roundBoxW(card, night ? accent : ink, radiusDp, 1.5f); break;
            default: d = roundBox(card, border, radiusDp);
        }
        if (!ripple) return d;
        int rc = Color.argb(48, Color.red(ink), Color.green(ink), Color.blue(ink));
        GradientDrawable mask = new GradientDrawable();
        mask.setColor(Color.WHITE);
        mask.setCornerRadius(dp(radiusDp));
        return new RippleDrawable(ColorStateList.valueOf(rc), d, mask);
    }

    private GradientDrawable roundBox(int fillColor, int strokeColor, int radiusDp) {
        GradientDrawable gd = new GradientDrawable();
        gd.setColor(fillColor);
        if (strokeColor != Color.TRANSPARENT) gd.setStroke(Math.max(1, dp(strokeK())), strokeColor);
        gd.setCornerRadius(dp(radiusDp));
        return gd;
    }

    private float strokeK() { int k = prefs == null ? 1 : prefs.getInt("stroke", 1); return k == 0 ? 0.6f : k == 2 ? 1.8f : 1f; }

    // heightDp = -1 يعني ارتفاعًا حسب المحتوى
    private LinearLayout.LayoutParams weighted(int heightDp, int startDp, int endDp) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0,
                heightDp < 0 ? ViewGroup.LayoutParams.WRAP_CONTENT : dp(heightDp), 1f);
        lp.setMarginStart(dp(startDp));
        lp.setMarginEnd(dp(endDp));
        return lp;
    }

    // عرض حسب النص ثم توزيع الفراغ الباقي، فلا يُقص التوقيت
    private LinearLayout.LayoutParams fitted(int startDp, int endDp) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(36), 1f);
        lp.setMarginStart(dp(startDp));
        lp.setMarginEnd(dp(endDp));
        return lp;
    }

    private LinearLayout.LayoutParams matchWrap() {
        return new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    private LinearLayout.LayoutParams withBottom(LinearLayout.LayoutParams lp, int dpv) {
        lp.bottomMargin = dp(dpv);
        return lp;
    }

    private LinearLayout.LayoutParams withTop(LinearLayout.LayoutParams lp, int dpv) {
        lp.topMargin = dp(dpv);
        return lp;
    }

    private void hideKeyboard() {
        View v = getCurrentFocus();
        if (v != null) {
            InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
            imm.hideSoftInputFromWindow(v.getWindowToken(), 0);
        }
    }

    private void toast(String s) {
        int mode = prefs == null ? 1 : prefs.getInt("notes", 1); // 0 معطلة، 1 التنبيهات فقط، 2 كلها
        if (s == null || mode == 0) return;
        String t = s.trim();
        boolean success = t.contains("✓") || t.startsWith("⏳") || t.startsWith("حُفظ") || t.startsWith("تم ") || t.startsWith("نُسخ") || t.startsWith("أُضيف");
        if (mode == 1 && success) return;
        handler.post(() -> { // بعد إغلاق أي حوار في الخطوة نفسها
            AlertDialog d = topDlg;
            Note.show(this, d != null && d.isShowing() ? d.getWindow() : null, s);
        }); // رسالة داخل البرنامج تختفي بعد ثوانٍ، لا رسالة النظام الطويلة
    }

    private static float clamp(float v, float lo, float hi) {
        return Math.max(lo, Math.min(hi, v));
    }

    /** كل صف أفقي بلا محاذاة على خط النص: محاذاة الخط تُنزل الزر ذا الخط الأصغر فيُقص إطاره السفلي (يختلف بين الهواتف حسب خطوطها) */
    private LinearLayout newLin() {
        LinearLayout l = new LinearLayout(this);
        l.setBaselineAligned(false);
        return l;
    }

    private int dp(float val) {
        return Math.round(val * getResources().getDisplayMetrics().density * ui);
    }


    // ======================================================================
    // الإصدار 2026.12.18: التصدير (الشاملة 3.65 وWord وEPUB ونص) كتابًا كتابًا أو مدموجة،
    // والاستيراد الجماعي إلى قسم بنقرة، والبحث المتقدم داخل القسم، والتعرّف الضوئي على الصور
    // ======================================================================

    // ---------------------------------------------------------------- مجلد الحفظ (يُختار مرة ويُتذكَّر)
    private Runnable pendingTreeAction;
    private final ActivityResultLauncher<Uri> treeLauncher = registerForActivityResult(
            new ActivityResultContracts.OpenDocumentTree(), uri -> {
                Runnable r = pendingTreeAction;
                pendingTreeAction = null;
                if (uri == null) return;
                try { getContentResolver().takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION); } catch (Exception ignored) { }
                prefs.edit().putString("export_tree", uri.toString()).apply();
                if (r != null) r.run();
            });

    private Uri exportTree() { String s = prefs.getString("export_tree", ""); return s.isEmpty() ? null : Uri.parse(s); }

    private static String treeLabel(Uri t) {
        if (t == null) return "لم يُختر بعد";
        try {
            String id = android.provider.DocumentsContract.getTreeDocumentId(t);
            int k = id.indexOf(':');
            String path = k >= 0 ? id.substring(k + 1) : id;
            return path.isEmpty() ? "الذاكرة الرئيسية" : path;
        } catch (Exception e) { return String.valueOf(t.getLastPathSegment()); }
    }

    private void chooseTree(Runnable then) {
        pendingTreeAction = then;
        try { treeLauncher.launch(null); } catch (Exception e) { pendingTreeAction = null; toast("تعذّر فتح اختيار المجلد: " + e.getMessage()); }
    }

    private static String mimeOf(String name) {
        String l = name.toLowerCase(Locale.ROOT);
        if (l.endsWith(".epub")) return "application/epub+zip";
        if (l.endsWith(".docx")) return "application/vnd.openxmlformats-officedocument.wordprocessingml.document";
        if (l.endsWith(".txt")) return "text/plain";
        return "application/octet-stream";
    }

    private void copyToTree(Uri tree, File f) throws Exception {
        Uri parent = android.provider.DocumentsContract.buildDocumentUriUsingTree(tree, android.provider.DocumentsContract.getTreeDocumentId(tree));
        Uri doc = android.provider.DocumentsContract.createDocument(getContentResolver(), parent, mimeOf(f.getName()), f.getName());
        if (doc == null) throw new IOException("تعذّر إنشاء الملف في المجلد");
        try (OutputStream os = getContentResolver().openOutputStream(doc); InputStream in = new FileInputStream(f)) {
            if (os == null) throw new IOException("تعذّر الكتابة في المجلد");
            byte[] buf = new byte[1 << 16];
            int n;
            while ((n = in.read(buf)) > 0) os.write(buf, 0, n);
        }
    }

    // ---------------------------------------------------------------- نافذة التصدير
    /** single > 0: كتاب واحد (ومعه النطاق)؛ وإلا فكتب القسم cat (أو كل الكتب إن كان سالبًا) تُحدَّد منها */
    private void exportBooks(long single, long cat) {
        final List<LibraryDb.BookRow> pool = new ArrayList<>();
        if (single > 0) { LibraryDb.BookRow b = lib.book(single); if (b == null) return; pool.add(b); }
        else pool.addAll(lib.books(cat, 0));
        if (pool.isEmpty()) { toast("لا كتب هنا للتصدير"); return; }
        final Set<Long> chosen = new java.util.LinkedHashSet<>();
        if (single > 0 || cat >= 0) for (LibraryDb.BookRow b : pool) chosen.add(b.id);
        LinearLayout v = dialogBox(single > 0 ? "تصدير «" + shorten(pool.get(0).title, 40) + "»" : "تصدير الكتب" + (cat >= 0 ? " — " + lib.catName(cat) : ""));
        final int[] fmt = {Math.max(0, Math.min(3, prefs.getInt("xp_fmt", 0)))};
        final boolean[] foot = {prefs.getBoolean("xp_foot", true)}, toc = {prefs.getBoolean("xp_toc", true)}, combine = {prefs.getBoolean("xp_combine", false)},
                nums = {prefs.getBoolean("xp_nums", true)}, breaks = {prefs.getBoolean("xp_breaks", false)};
        v.addView(labelSmall("الصيغة"));
        LinearLayout optBox = newLin();
        optBox.setOrientation(LinearLayout.VERTICAL);
        final Runnable[] fillOpts = new Runnable[1];
        v.addView(segmented(new String[]{"الشاملة", "Word", "EPUB", "نص"}, fmt[0], i -> { fmt[0] = i; fillOpts[0].run(); }), withBottom(matchWrap(), 8));

        // النطاق للكتاب الواحد
        final int[] range = {0};
        final EditText[] fromTo = new EditText[2];
        final int[] chap = {0, 0};
        final String[] chapName = {null};
        if (single > 0) {
            LibraryDb.BookRow b = pool.get(0);
            List<Book.Toc> tl = tocOf(b.id);
            int ti = tocIndexAt(tl, Math.max(0, b.lastPg));
            int[] cr = chapterRange(tl, ti, b.pages);
            chap[0] = cr[0]; chap[1] = cr[1];
            chapName[0] = ti >= 0 ? tl.get(ti).title : null;
            v.addView(labelSmall("ما الذي يُصدَّر؟"));
            LinearLayout ft = newLin();
            ft.setOrientation(LinearLayout.HORIZONTAL); ft.setBaselineAligned(false);
            fromTo[0] = dialogInput("من صفحة", String.valueOf(Math.max(1, b.lastPg + 1)));
            fromTo[1] = dialogInput("إلى صفحة", String.valueOf(Math.min(b.pages, Math.max(1, b.lastPg + 1) + 49)));
            fromTo[0].setInputType(InputType.TYPE_CLASS_NUMBER);
            fromTo[1].setInputType(InputType.TYPE_CLASS_NUMBER);
            ft.addView(fromTo[0], weighted(46, 0, 4));
            ft.addView(fromTo[1], weighted(46, 4, 0));
            ft.setVisibility(View.GONE);
            TextView ci = text(chapName[0] != null ? "الباب: " + chapName[0] + "  (ص " + (chap[0] + 1) + "–" + (chap[1] + 1) + ")" : "لا باب حالي", 12, muted, false);
            ci.setVisibility(View.GONE);
            v.addView(segmented(new String[]{"الكتاب كله", "الباب الحالي", "صفحات"}, 0, i -> { range[0] = i; ft.setVisibility(i == 2 ? View.VISIBLE : View.GONE); ci.setVisibility(i == 1 ? View.VISIBLE : View.GONE); }), withBottom(matchWrap(), 6));
            v.addView(ci, withBottom(matchWrap(), 4));
            v.addView(ft, withBottom(matchWrap(), 6));
        }

        // قائمة الكتب للتحديد
        TextView countTv = text("", 13, ink, true);
        Runnable updCount = () -> countTv.setText("المحدد: " + arNum(chosen.size()) + " من " + arNum(pool.size()) + " كتابًا");
        if (single <= 0) {
            v.addView(countTv, withBottom(matchWrap(), 4));
            EditText flt = dialogInput("تصفية بالعنوان أو المؤلف", "");
            flt.setSingleLine(true);
            v.addView(flt, withBottom(matchWrap(), 4));
            LinearLayout list = newLin();
            list.setOrientation(LinearLayout.VERTICAL);
            final Runnable[] fill = new Runnable[1];
            fill[0] = () -> {
                list.removeAllViews();
                String q = Arabic.indexForm(flt.getText().toString());
                int shown = 0;
                for (LibraryDb.BookRow b : pool) {
                    if (!q.isEmpty() && !Arabic.indexForm(b.title + " " + (b.author == null ? "" : b.author)).contains(q)) continue;
                    if (++shown > 500) break;
                    final String label = b.title + (b.author == null || b.author.isEmpty() ? "" : "  — " + b.author);
                    TextView r = text((chosen.contains(b.id) ? "☑  " : "☐  ") + label, 14, text, false);
                    r.setPadding(dp(6), dp(9), dp(6), dp(9));
                    r.setOnClickListener(x -> { if (!chosen.remove(b.id)) chosen.add(b.id); r.setText((chosen.contains(b.id) ? "☑  " : "☐  ") + label); updCount.run(); });
                    list.addView(r, matchWrap());
                }
            };
            flt.addTextChangedListener(watcher(s -> fill[0].run()));
            LinearLayout tools = newLin();
            tools.setOrientation(LinearLayout.HORIZONTAL); tools.setBaselineAligned(false);
            TextView all = button("تحديد الكل", card, neutralBorder, text, 10, 13);
            all.setOnClickListener(x -> { for (LibraryDb.BookRow b : pool) chosen.add(b.id); fill[0].run(); updCount.run(); });
            TextView none = button("إلغاء الكل", card, neutralBorder, text, 10, 13);
            none.setOnClickListener(x -> { chosen.clear(); fill[0].run(); updCount.run(); });
            tools.addView(all, weighted(38, 0, 3));
            tools.addView(none, weighted(38, 3, 0));
            v.addView(tools, withBottom(matchWrap(), 4));
            androidx.core.widget.NestedScrollView ls = new androidx.core.widget.NestedScrollView(this);
            ls.addView(list);
            ls.setBackground(roundBox(card, neutralBorder, 10));
            v.addView(ls, withBottom(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(Math.min(260, 46 * pool.size() + 10))), 8));
            fill[0].run();
            updCount.run();
        }

        // خيارات الصيغة
        String sameAuthor = null;
        for (LibraryDb.BookRow b : pool) { String a = b.author == null ? "" : b.author.trim(); if (sameAuthor == null) sameAuthor = a; else if (!sameAuthor.equals(a)) { sameAuthor = ""; break; } }
        final EditText cTitle = dialogInput("عنوان الملف المدموج", cat >= 0 ? lib.catName(cat) : "مجموعة كتب");
        final EditText cAuthor = dialogInput("المؤلف (اختياري)", sameAuthor == null ? "" : sameAuthor);
        fillOpts[0] = () -> {
            optBox.removeAllViews();
            int f = fmt[0];
            if (f == 0) {
                TextView h = text("ملف ‎.bok‎ يُضاف إلى الشاملة 3.65 بفهرسه وأجزائه وأرقام صفحات المطبوع. يُبنى على قالب الشاملة الأصلي ويُتحقق منه بعد الكتابة.", 12, muted, false);
                h.setLineSpacing(dp(2), 1f);
                optBox.addView(h, withBottom(matchWrap(), 6));
                if (single <= 0) {
                    LinearLayout cb = newLin();
                    cb.setOrientation(LinearLayout.VERTICAL);
                    cb.addView(cTitle, withBottom(matchWrap(), 6));
                    cb.addView(cAuthor, withBottom(matchWrap(), 6));
                    cb.setVisibility(combine[0] ? View.VISIBLE : View.GONE);
                    addSwitchRow(optBox, "دمج الكتب المحددة في ملف واحد (كل كتاب جزء، وعنوانه في الفهرس)", combine[0], x -> { combine[0] = x; cb.setVisibility(x ? View.VISIBLE : View.GONE); });
                    optBox.addView(cb);
                }
                addSwitchRow(optBox, "مع الحواشي (بعد خط الفصل كما في الشاملة)", foot[0], x -> foot[0] = x);
                addSwitchRow(optBox, "مع الفهرس", toc[0], x -> toc[0] = x);
            } else if (f == 1) {
                addSwitchRow(optBox, "مع الحواشي (بخط أصغر بعد فاصل)", foot[0], x -> foot[0] = x);
                addSwitchRow(optBox, "العناوين بأنماط Word وفهرس تلقائي", toc[0], x -> toc[0] = x);
                addSwitchRow(optBox, "أرقام صفحات المطبوع وأجزائه", nums[0], x -> nums[0] = x);
                addSwitchRow(optBox, "كل صفحة من المطبوع في صفحة مستقلة", breaks[0], x -> breaks[0] = x);
            } else if (f == 2) {
                addSwitchRow(optBox, "مع الحواشي", foot[0], x -> foot[0] = x);
                addSwitchRow(optBox, "مع الفهرس", toc[0], x -> toc[0] = x);
                addSwitchRow(optBox, "أرقام صفحات المطبوع", nums[0], x -> nums[0] = x);
            } else {
                addSwitchRow(optBox, "مع الحواشي", foot[0], x -> foot[0] = x);
                addSwitchRow(optBox, "أرقام صفحات المطبوع", nums[0], x -> nums[0] = x);
            }
        };
        fillOpts[0].run();
        v.addView(optBox, withBottom(matchWrap(), 8));
        TextView dest = text("يُحفظ في: " + treeLabel(exportTree()) + "   (تغيير)", 13, accent, true);
        dest.setPadding(dp(4), dp(6), dp(4), dp(10));
        dest.setOnClickListener(x -> chooseTree(() -> dest.setText("يُحفظ في: " + treeLabel(exportTree()) + "   (تغيير)")));
        v.addView(dest);
        androidx.core.widget.NestedScrollView sv = new androidx.core.widget.NestedScrollView(this);
        sv.addView(v);
        AlertDialog dlg = new AlertDialog.Builder(this).setView(sv).create();
        TextView save = button("💾 تصدير وحفظ في المجلد", solid, solid, onSolid, 10, 15);
        TextView shr = button("↗ تصدير ومشاركة", card, neutralBorder, text, 10, 14);
        View.OnClickListener go = x -> {
            if (chosen.isEmpty()) { toast("حدّد كتابًا واحدًا على الأقل"); return; }
            int a = 0, z = -1;
            String sub = null;
            if (single > 0) {
                LibraryDb.BookRow b = pool.get(0);
                if (range[0] == 1) { a = chap[0]; z = chap[1]; sub = chapName[0]; }
                else if (range[0] == 2) {
                    try { a = Integer.parseInt(fromTo[0].getText().toString().trim()) - 1; z = Integer.parseInt(fromTo[1].getText().toString().trim()) - 1; }
                    catch (Exception e) { toast("اكتب رقمي الصفحتين"); return; }
                    a = Math.max(0, Math.min(b.pages - 1, a));
                    z = Math.max(a, Math.min(b.pages - 1, z));
                    sub = "ص " + (a + 1) + "–" + (z + 1);
                }
            }
            prefs.edit().putInt("xp_fmt", fmt[0]).putBoolean("xp_foot", foot[0]).putBoolean("xp_toc", toc[0]).putBoolean("xp_combine", combine[0])
                    .putBoolean("xp_nums", nums[0]).putBoolean("xp_breaks", breaks[0]).apply();
            dlg.dismiss();
            List<Long> ids = new ArrayList<>();
            for (LibraryDb.BookRow b : pool) if (chosen.contains(b.id)) ids.add(b.id);
            exportRun(ids, fmt[0], foot[0], toc[0], fmt[0] == 0 && combine[0] && ids.size() > 1, nums[0], breaks[0],
                    cTitle.getText().toString().trim(), cAuthor.getText().toString().trim(), a, z, sub, x == shr);
        };
        save.setOnClickListener(go);
        shr.setOnClickListener(go);
        v.addView(save, withBottom(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(48)), 6));
        v.addView(shr, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(44)));
        showDialog(dlg);
    }

    private static void deleteTree(File f) {
        File[] k = f.listFiles();
        if (k != null) for (File x : k) deleteTree(x);
        //noinspection ResultOfMethodCallIgnored
        f.delete();
    }

    private void exportRun(List<Long> ids, int fmt, boolean foot, boolean toc, boolean combine, boolean nums, boolean breaks,
                           String cTitle, String cAuthor, int a, int z, String sub, boolean share) {
        setBusy("⏳  التصدير…");
        new Thread(() -> {
            android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND);
            File root = new File(getCacheDir(), "exports");
            File[] old = root.listFiles();
            if (old != null) for (File o : old) if (o.isDirectory() && o.getName().startsWith("x")) deleteTree(o);
            File dir = new File(root, "x" + System.currentTimeMillis());
            //noinspection ResultOfMethodCallIgnored
            dir.mkdirs();
            List<File> out = new ArrayList<>();
            String err = null;
            try {
                if (fmt == 0) out.addAll(exportBok(dir, ids, foot, toc, combine, cTitle, cAuthor, a, z));
                else for (int k = 0; k < ids.size(); k++) out.add(exportOne(dir, ids.get(k), fmt, foot, toc, nums, breaks, ids.size() == 1 ? a : 0, ids.size() == 1 ? z : -1, ids.size() == 1 ? sub : null, k + 1, ids.size()));
            } catch (Throwable e) { err = e.getMessage() == null ? e.toString() : e.getMessage(); android.util.Log.w("Maktabati", "export", e); }
            final String fe = err;
            runOnUiThread(() -> {
                setBusy(null);
                if (fe != null) { toast("تعذّر التصدير: " + fe); return; }
                if (out.isEmpty()) { toast("لم يُصدَّر شيء"); return; }
                if (share) shareFiles(out); else saveFilesToTree(out, fmt);
            });
        }).start();
    }

    private static String bokNass(Book.Page p, boolean foot) {
        String body = p.body == null ? "" : p.body.trim(), f = p.foot == null ? "" : p.foot.trim();
        String s = !foot ? com.maktabati.core.FootDetect.removeRefs(body) : f.isEmpty() ? body : body + "\n__________\n" + f;
        s = s.replace("\r", "").replace("\n", "\r"); // بصمة الشاملة: الأسطر بـ CR وحده
        return s.isEmpty() ? " " : s;
    }

    private static int bokPageNum(String printed, int i) {
        if (printed != null) {
            String s = printed.replaceAll("[^0-9٠-٩]", "");
            if (!s.isEmpty() && s.length() < 7) {
                StringBuilder b = new StringBuilder();
                for (char c : s.toCharArray()) b.append(c >= '٠' && c <= '٩' ? (char) ('0' + c - '٠') : c);
                return Integer.parseInt(b.toString());
            }
        }
        return i + 1;
    }

    private synchronized int nextBkId() {
        int n = prefs.getInt("bok_next", 0);
        if (n < 90000 || n > 99990) n = 90001 + (int) (Math.random() * 5000);
        prefs.edit().putInt("bok_next", n + 1).apply();
        return n;
    }

    private static byte[] bokTpl, bokSmall;

    /** القالب الصغير (من كتاب صدّرته الشاملة 3.65 نفسها): يخرج الكتاب بحجم نصه؛ والكبير للكتب الضخمة جدًّا فقط */
    private byte[] bokSmall() throws Exception {
        synchronized (MainActivity.class) {
            if (bokSmall == null) try (InputStream in = getAssets().open("bok/template_small.gzbin")) { bokSmall = com.maktabati.core.BokWriter.template(in); }
            return bokSmall;
        }
    }

    private byte[] bokTemplate() throws Exception {
        synchronized (MainActivity.class) {
            if (bokTpl == null) try (InputStream in = getAssets().open("bok/template.gzbin")) { bokTpl = com.maktabati.core.BokWriter.template(in); }
            return bokTpl;
        }
    }

    private static String fileName(String title, String ext) {
        String s = safeName(title == null ? "" : title).replaceAll("[^\\p{L}\\p{N} ._-]+", " ").replaceAll("\\s+", " ").trim();
        if (s.isEmpty()) s = "كتاب";
        return s + ext;
    }

    private static File uniqueIn(File dir, String name) {
        File f = new File(dir, name);
        if (!f.exists()) return f;
        int dot = name.lastIndexOf('.');
        String base = dot > 0 ? name.substring(0, dot) : name, ext = dot > 0 ? name.substring(dot) : "";
        for (int i = 2; ; i++) { File g = new File(dir, base + " " + i + ext); if (!g.exists()) return g; }
    }

    /** الشاملة 3.65: كل كتاب ملف، أو كلها ملف واحد (كل كتاب جزء ومدخل في الفهرس) */
    private List<File> exportBok(File dir, List<Long> ids, boolean foot, boolean withToc, boolean combine, String cTitle, String cAuthor, int a0, int z0) throws Exception {
        List<File> files = new ArrayList<>();
        // القالب يُختار عند البناء: الصغير أولًا ثم الكبير إن لم يتسع
        if (combine) {
            com.maktabati.core.BokWriter.Data d = new com.maktabati.core.BokWriter.Data();
            d.title = cTitle.isEmpty() ? "مجموعة كتب" : cTitle;
            d.author = cAuthor;
            StringBuilder bet = new StringBuilder("الكتاب: ").append(d.title).append("\r\n");
            if (!d.author.isEmpty()) bet.append("المؤلف: ").append(d.author).append("\r\n");
            bet.append("يضم ").append(ids.size()).append(" كتابًا، كل كتاب في جزء:\r\n");
            for (int k = 0; k < ids.size(); k++) {
                LibraryDb.BookRow r = lib.book(ids.get(k));
                if (r == null) continue;
                bet.append(k + 1).append(" - ").append(r.title).append(r.author == null || r.author.isEmpty() ? "" : " (" + r.author + ")").append("\r\n");
                int start = d.pages.size();
                d.toc.add(new com.maktabati.core.BokWriter.Toc(start + 1, r.title, 1));
                for (int i = 0; i < r.pages; i++) {
                    if (i % 100 == 0) busyText("⏳  الشاملة 3.65: الكتاب " + arNum(k + 1) + " من " + arNum(ids.size()) + "\n" + shorten(r.title, 40) + "\nالصفحة " + arNum(i + 1) + " من " + arNum(r.pages));
                    Book.Page p = lib.page(r.id, i);
                    if (p == null) continue;
                    d.pages.add(new com.maktabati.core.BokWriter.Page(bokNass(p, foot), String.valueOf(k + 1), bokPageNum(p.page, i)));
                }
                if (withToc) for (Book.Toc t : tocOf(r.id)) {
                    if (t.level <= 1 && t.page == 0 && Arabic.indexForm(t.title).equals(Arabic.indexForm(r.title))) continue;
                    d.toc.add(new com.maktabati.core.BokWriter.Toc(start + 1 + Math.max(0, Math.min(t.page, r.pages - 1)), t.title, Math.min(9, Math.max(1, t.level) + 1)));
                }
            }
            bet.append("صُدّر من «مكتبتي الشاملة».");
            d.betaka = bet.toString();
            busyText("⏳  كتابة ملف الشاملة…");
            File f = uniqueIn(dir, fileName(d.title, ".bok"));
            try (OutputStream os = new java.io.BufferedOutputStream(new FileOutputStream(f))) { os.write(com.maktabati.core.BokWriter.build(bokSmall(), this::bokTemplate, d, nextBkId())); }
            files.add(f);
            return files;
        }
        for (int k = 0; k < ids.size(); k++) {
            LibraryDb.BookRow r = lib.book(ids.get(k));
            if (r == null) continue;
            int a = ids.size() == 1 ? Math.max(0, a0) : 0, z = ids.size() == 1 && z0 >= 0 ? Math.min(z0, r.pages - 1) : r.pages - 1;
            com.maktabati.core.BokWriter.Data d = new com.maktabati.core.BokWriter.Data();
            d.title = r.title;
            d.author = r.author == null ? "" : r.author;
            d.betaka = ("الكتاب: " + r.title + "\nالمؤلف: " + d.author + (r.info == null || r.info.isEmpty() ? "" : "\n" + r.info)).replace("\r", "").replace("\n", "\r\n");
            for (int i = a; i <= z; i++) {
                if (i % 100 == 0) busyText("⏳  الشاملة 3.65" + (ids.size() > 1 ? ": الكتاب " + arNum(k + 1) + " من " + arNum(ids.size()) : "") + "\n" + shorten(r.title, 40) + "\nالصفحة " + arNum(i + 1) + " من " + arNum(z + 1));
                Book.Page p = lib.page(r.id, i);
                if (p == null) continue;
                d.pages.add(new com.maktabati.core.BokWriter.Page(bokNass(p, foot), p.part == null || p.part.isEmpty() ? "1" : p.part, bokPageNum(p.page, i)));
            }
            if (withToc) for (Book.Toc t : tocOf(r.id)) if (t.page >= a && t.page <= z) d.toc.add(new com.maktabati.core.BokWriter.Toc(t.page - a + 1, t.title, Math.max(1, t.level)));
            if (d.pages.isEmpty()) continue;
            File f = uniqueIn(dir, fileName(r.title, ".bok"));
            try (OutputStream os = new java.io.BufferedOutputStream(new FileOutputStream(f))) { os.write(com.maktabati.core.BokWriter.build(bokSmall(), this::bokTemplate, d, nextBkId())); }
            files.add(f);
        }
        return files;
    }

    /** Word أو EPUB أو نص لكتاب واحد (كما هو في المكتبة، بلا تهيئة الاستماع) */
    private File exportOne(File dir, long id, int fmt, boolean foot, boolean toc, boolean nums, boolean breaks, int a, int z, String sub, int k, int n) throws Exception {
        LibraryDb.BookRow b = lib.book(id);
        if (b == null) throw new IOException("الكتاب غير موجود");
        String title = sub == null ? b.title : b.title + " — " + sub;
        String ext = fmt == 1 ? ".docx" : fmt == 2 ? ".epub" : ".txt";
        File f = uniqueIn(dir, fileName(title, ext));
        final int total = b.pages;
        EpubWriter.PageSource src = new EpubWriter.PageSource() {
            @Override public int count() { return total; }
            @Override public Book.Page page(int i) {
                if (i % 100 == 0) busyText("⏳  التصدير" + (n > 1 ? ": الكتاب " + arNum(k) + " من " + arNum(n) : "") + "\n" + shorten(b.title, 40) + "\nالصفحة " + arNum(i + 1) + " من " + arNum(total));
                Book.Page p = lib.page(id, i);
                return p == null ? new Book.Page() : p;
            }
        };
        List<Book.Toc> tl = toc ? tocOf(id) : new ArrayList<>();
        try (OutputStream os = new java.io.BufferedOutputStream(new FileOutputStream(f))) {
            if (fmt == 1) {
                com.maktabati.core.DocxWriter.Options o = new com.maktabati.core.DocxWriter.Options();
                o.from = a; o.to = z; o.footnotes = foot; o.toc = toc; o.pageNumbers = nums; o.pageBreaks = breaks; o.title = title;
                com.maktabati.core.DocxWriter.write(b.title, b.author, b.info, tl, src, o, os);
            } else {
                EpubWriter.Options o = new EpubWriter.Options();
                o.from = a; o.to = z; o.footnotes = foot; o.pageNumbers = nums; o.title = title;
                if (fmt == 2) EpubWriter.write(b.title, b.author, tl, src, o, os);
                else EpubWriter.writeText(b.title, tl, src, o, os);
            }
        }
        return f;
    }

    private void shareFiles(List<File> files) {
        try {
            ArrayList<Uri> uris = new ArrayList<>();
            for (File f : files) uris.add(FileProvider.getUriForFile(this, AUTHORITY, f));
            Intent i;
            if (uris.size() == 1) {
                i = new Intent(Intent.ACTION_SEND);
                i.setType(mimeOf(files.get(0).getName()));
                i.putExtra(Intent.EXTRA_STREAM, uris.get(0));
            } else {
                i = new Intent(Intent.ACTION_SEND_MULTIPLE);
                i.setType("*/*");
                i.putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris);
            }
            ClipData cd = ClipData.newRawUri(files.get(0).getName(), uris.get(0));
            for (int k = 1; k < uris.size(); k++) cd.addItem(new ClipData.Item(uris.get(k)));
            i.setClipData(cd);
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(Intent.createChooser(i, "مشاركة " + (files.size() == 1 ? files.get(0).getName() : arNum(files.size()) + " ملفات")));
        } catch (Exception e) { toast("تعذّرت المشاركة: " + e.getMessage()); }
    }

    private void saveFilesToTree(List<File> files, int fmt) {
        Uri tree = exportTree();
        if (tree == null) { toast("اختر المجلد الذي تُحفظ فيه الملفات"); chooseTree(() -> saveFilesToTree(files, fmt)); return; }
        setBusy("⏳  الحفظ في المجلد…");
        new Thread(() -> {
            String err = null;
            boolean perm = false;
            List<String> names = new ArrayList<>();
            long bytes = 0;
            for (File f : files) {
                try { copyToTree(tree, f); names.add(f.getName()); bytes += f.length(); }
                catch (SecurityException e) { perm = true; break; }
                catch (Exception e) { err = e.getMessage(); break; }
            }
            final String fe = err;
            final boolean fp = perm;
            final long fb = bytes;
            runOnUiThread(() -> {
                setBusy(null);
                if (fp) { prefs.edit().remove("export_tree").apply(); toast("أُلغي إذن المجلد — اختره من جديد"); chooseTree(() -> saveFilesToTree(files, fmt)); return; }
                if (fe != null && names.isEmpty()) { toast("تعذّر الحفظ: " + fe); return; }
                LinearLayout v = dialogBox("✅ تم التصدير");
                StringBuilder sb = new StringBuilder("حُفظ " + arNum(names.size()) + (names.size() == 1 ? " ملف" : " ملفات") + " (" + (fb >> 10) + " ك.ب) في:\n" + treeLabel(tree) + "\n");
                for (int i = 0; i < Math.min(12, names.size()); i++) sb.append("\n• ").append(names.get(i));
                if (names.size() > 12) sb.append("\n…");
                if (fe != null) sb.append("\n\n⚠ توقف عند ملف: ").append(fe);
                if (fmt == 0) sb.append("\n\nفي الشاملة 3.65 أضف الملف من أداة إضافة الكتب فيها. إن كان فيها كتاب قديم بالرقم نفسه فاحذفه أولًا.");
                if (fmt == 1) sb.append("\n\nعند فتح ملف Word يسأل عن تحديث الحقول: وافق ليظهر الفهرس بأرقام صفحاته.");
                TextView t = text(sb.toString(), 14, text, false);
                t.setLineSpacing(dp(3), 1f);
                v.addView(t, withBottom(matchWrap(), 12));
                AlertDialog dlg = new AlertDialog.Builder(this).setView(wrapScroll(v)).create();
                TextView ok = button("حسنًا", solid, solid, onSolid, 10, 15);
                ok.setOnClickListener(x -> dlg.dismiss());
                TextView sh = button("↗ مشاركتها أيضًا", card, neutralBorder, text, 10, 14);
                sh.setOnClickListener(x -> { dlg.dismiss(); shareFiles(files); });
                v.addView(ok, withBottom(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(46)), 6));
                v.addView(sh, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(44)));
                showDialog(dlg);
            });
        }).start();
    }

    // ---------------------------------------------------------------- الاستيراد الجماعي
    private interface ImportWork { void run(ImportItem it, String head) throws Exception; }

    private static final class BatchJob {
        final String key, title, sub, src;
        final ImportWork work;
        BatchJob(String key, String title, String sub, String src, ImportWork work) { this.key = key; this.title = title; this.sub = sub == null ? "" : sub; this.src = src; this.work = work; }
    }

    private boolean pickMode;
    private final LinkedHashMap<String, BatchJob> picked = new LinkedHashMap<>();

    /** يستورد الكتب واحدًا بعد واحد في خيط الاستيراد، وتقرير واحد في آخرها */
    private void runBatch(String via, List<BatchJob> jobs, long cat) {
        if (importing) { toast("انتظر حتى ينتهي الاستيراد الجاري"); return; }
        if (jobs.isEmpty()) { toast("لا كتب جديدة للاستيراد"); return; }
        importing = true; importCancel = false; reportUnseen = false; importReport.clear(); importStart = System.currentTimeMillis();
        importCat = cat;
        ImportService.start(this);
        showImportStatus("📥  " + via + ": " + arNum(jobs.size()) + " كتابًا");
        new Thread(() -> {
            android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND);
            int n = jobs.size();
            for (int i = 0; i < n && !importCancel; i++) {
                BatchJob j = jobs.get(i);
                ImportItem it = new ImportItem();
                it.file = via + ": " + j.title;
                it.title = j.title;
                String head = "📥  " + via + (n > 1 ? "  •  " + arNum(i + 1) + " من " + arNum(n) : "") + "  •  " + shorten(j.title, 26) + "\n";
                importCat = cat;
                try {
                    if (j.src != null && lib.bookBySourceExact(j.src) > 0) { it.error = "موجود في مكتبتك من قبل"; }
                    else j.work.run(it, head);
                } catch (Throwable e) {
                    Throwable c = e instanceof java.util.concurrent.ExecutionException && e.getCause() != null ? e.getCause() : e;
                    it.error = c instanceof Exception ? netError((Exception) c) : String.valueOf(c.getMessage());
                }
                addReport(it);
            }
            importCat = cat;
            runOnUiThread(this::importFinished);
        }).start();
    }

    private BatchJob gsJob(long id, String title, String author) {
        return new BatchJob("gs:" + id, title, author, "goldenshamela:" + id, (it, head) -> {
            progress(head + "بيانات الكتاب…");
            JSONObject b = new JSONObject(Mcp.page(GS_API + "/guest/book/" + id, null)).getJSONObject("data");
            if (!b.optBoolean("isdownloadable", true) || b.optString("fileurl").isEmpty()) throw new Exception("غير متاح للتنزيل في الذهبية");
            String au = author == null ? "" : author;
            if (au.isEmpty()) { JSONArray x = b.optJSONArray("author"); if (x != null && x.length() > 0 && x.optJSONObject(0) != null) au = x.optJSONObject(0).optString("authorname"); }
            gsWork(b, title, au, it, head);
        });
    }

    private BatchJob trJob(TBook b) {
        String au = tAuthorName(b.author);
        return new BatchJob("tr:" + b.id, b.name, au, "shamela:" + b.id, (it, head) -> turathWork(b.id, b.name, au, "", importCat, "المكتبة الشاملة", it, head));
    }

    private BatchJob ktJob(long id, String title, String author) {
        return new BatchJob("kt:" + id, title, author, "ketab:" + id, (it, head) -> ketabWork(id, title, author, "", importCat, it, head));
    }

    private BatchJob safJob(String id, String title) {
        return new BatchJob("saf:" + id, title, "", "safahat:" + id, (it, head) -> safWork(id, title, false, it, head));
    }

    private String pickMark(String key) { return pickMode ? (picked.containsKey(key) ? "☑  " : "☐  ") : ""; }

    private void pickToggle(BatchJob j) {
        if (picked.remove(j.key) == null) picked.put(j.key, j);
        refreshKeepingScroll();
    }

    /** شريط التحديد فوق نتائج مصدر: «تحديد عدة كتب» ثم «استيراد المحدد إلى قسم»، و«كل النتائج إلى قسم» */
    private void pickBar(String via, String suggest, List<BatchJob> visible, Runnable loadAll) {
        if (visible.isEmpty() && !pickMode) return;
        if (!pickMode) {
            LinearLayout r = newLin();
            r.setOrientation(LinearLayout.HORIZONTAL); r.setBaselineAligned(false);
            TextView t = button("☑ تحديد كتب لاستيرادها معًا", card, neutralBorder, ink, 10, 13);
            t.setOnClickListener(v -> { pickMode = true; picked.clear(); refreshKeepingScroll(); });
            r.addView(t, weighted(42, 0, loadAll != null ? 3 : 0));
            if (loadAll != null) {
                TextView all = button("⬇ كل النتائج إلى قسم", solid, solid, onSolid, 10, 13);
                all.setOnClickListener(v -> loadAll.run());
                r.addView(all, weighted(42, 3, 0));
            }
            contentContainer.addView(r, withBottom(matchWrap(), 8));
            return;
        }
        LinearLayout box = cardBox();
        box.addView(text("المحدد: " + arNum(picked.size()) + " كتابًا — اضغط الكتاب لتحديده أو إلغائه", 13.5f, text, true));
        LinearLayout r = newLin();
        r.setOrientation(LinearLayout.HORIZONTAL); r.setBaselineAligned(false);
        TextView all = button("تحديد الظاهر", card, neutralBorder, text, 10, 12.5f);
        all.setOnClickListener(v -> { for (BatchJob j : visible) if (lib.bookBySourceExact(j.src) <= 0) picked.put(j.key, j); refreshKeepingScroll(); });
        TextView none = button("إلغاء التحديد", card, neutralBorder, text, 10, 12.5f);
        none.setOnClickListener(v -> { picked.clear(); refreshKeepingScroll(); });
        TextView end = button("إنهاء", card, neutralBorder, muted, 10, 12.5f);
        end.setOnClickListener(v -> { pickMode = false; picked.clear(); refreshKeepingScroll(); });
        r.addView(all, weighted(38, 0, 3));
        r.addView(none, weighted(38, 3, 3));
        r.addView(end, weighted(38, 3, 0));
        box.addView(r, withTop(matchWrap(), 8));
        TextView go = button("⬇ استيراد المحدد (" + arNum(picked.size()) + ") إلى قسم…", solid, solid, onSolid, 10, 14.5f);
        go.setEnabled(!picked.isEmpty());
        go.setAlpha(picked.isEmpty() ? 0.5f : 1f);
        go.setOnClickListener(v -> batchDialog(via, suggest, new ArrayList<>(picked.values())));
        box.addView(go, withTop(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(46)), 8));
        contentContainer.addView(box);
    }

    /** نافذة الدفعة: قسم جديد باسم مقترح (مثل اسم المؤلف) أو قسم موجود، ثم الاستيراد في الخلفية */
    private void batchDialog(String via, String suggest, List<BatchJob> jobs0) {
        List<BatchJob> jobs = new ArrayList<>();
        int have = 0;
        for (BatchJob j : jobs0) { if (j.src != null && lib.bookBySourceExact(j.src) > 0) have++; else jobs.add(j); }
        LinearLayout v = dialogBox("استيراد " + arNum(jobs0.size()) + " كتابًا من " + via);
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < Math.min(8, jobs.size()); i++) sb.append(i == 0 ? "" : "\n").append("• ").append(shorten(jobs.get(i).title, 46));
        if (jobs.size() > 8) sb.append("\n… و").append(arNum(jobs.size() - 8)).append(" غيرها");
        if (have > 0) sb.append(sb.length() > 0 ? "\n\n" : "").append("منها ").append(arNum(have)).append(" في مكتبتك من قبل، فلن تُستورد مرة أخرى.");
        TextView list = text(sb.toString(), 13.5f, text, false);
        list.setLineSpacing(dp(3), 1f);
        v.addView(list, withBottom(matchWrap(), 10));
        v.addView(labelSmall("إلى أي قسم؟"));
        final int[] mode = {0};
        final long[] exist = {-1};
        EditText name = dialogInput("اسم القسم الجديد", suggest == null ? "" : suggest.trim());
        name.setSingleLine(true);
        TextView ex = button("اختر القسم ▾", card, neutralBorder, text, 10, 13.5f);
        ex.setVisibility(View.GONE);
        ex.setOnClickListener(x -> pickCategory("إلى أي قسم؟", exist[0], false, cc -> { exist[0] = cc; ex.setText("القسم: " + lib.catName(cc)); }));
        v.addView(segmented(new String[]{"قسم جديد", "قسم موجود"}, 0, i -> { mode[0] = i; name.setVisibility(i == 0 ? View.VISIBLE : View.GONE); ex.setVisibility(i == 1 ? View.VISIBLE : View.GONE); }), withBottom(matchWrap(), 8));
        v.addView(name, withBottom(matchWrap(), 6));
        v.addView(ex, withBottom(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(44)), 6));
        TextView note = text("تُستورد الكتب واحدًا بعد واحد في الخلفية، وتقرأ أثناءها ما شئت، ويمكنك إيقافها من شريط الاستيراد.", 12, muted, false);
        note.setLineSpacing(dp(2), 1f);
        v.addView(note, withBottom(matchWrap(), 10));
        AlertDialog dlg = new AlertDialog.Builder(this).setView(wrapScroll(v)).create();
        TextView go = button("⬇ استيراد " + arNum(jobs.size()) + " كتابًا", solid, solid, onSolid, 10, 15);
        go.setEnabled(!jobs.isEmpty());
        go.setOnClickListener(x -> {
            long cat;
            if (mode[0] == 0) {
                String n = name.getText().toString().trim();
                if (n.isEmpty()) { toast("اكتب اسم القسم"); return; }
                cat = -1;
                for (LibraryDb.Cat c : lib.cats()) if (c.name.equals(n)) cat = c.id;
                if (cat < 0) cat = lib.addCat(n);
            } else {
                if (exist[0] < 0) { toast("اختر القسم"); return; }
                cat = exist[0];
            }
            dlg.dismiss();
            pickMode = false;
            picked.clear();
            refreshKeepingScroll();
            runBatch(via, jobs, cat);
        });
        v.addView(go, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(48)));
        showDialog(dlg);
    }

    /** كل كتب البحث الحالي في الذهبية (كل الصفحات) ← نافذة الدفعة */
    private void gsLoadAll() {
        final String q = gsQ;
        final int mode = gsMode;
        final long catId = gsCat;
        if (q.isEmpty() && catId < 0) { toast("ابحث أولًا أو اختر قسمًا"); return; }
        busyDialog("جارٍ جمع كل النتائج من الذهبية…", () -> {
            List<BatchJob> jobs = new ArrayList<>();
            for (int pg = 1; pg <= 60; pg++) {
                StringBuilder u = new StringBuilder(GS_API + "/guest/book?page=" + pg);
                if (!q.isEmpty()) u.append(mode == 0 ? "&filter%5Bbookname%5D=" : "&filter%5Bauthor.authorname%5D=").append(java.net.URLEncoder.encode(q, "UTF-8").replace("+", "%20"));
                if (catId > 0) u.append("&filter%5Bcategories.categoryid%5D=").append(catId);
                JSONArray a = gsData(new JSONObject(Mcp.page(u.toString(), null)));
                for (int i = 0; i < a.length(); i++) {
                    JSONObject b = a.getJSONObject(i);
                    long id = b.optLong("bookid");
                    jobs.add(gsJob(id, b.optString("bookname"), gsAuthors.getOrDefault(id, mode == 1 ? q : "")));
                }
                if (a.length() < 10) break;
            }
            return jobs;
        }, o -> {
            @SuppressWarnings("unchecked") List<BatchJob> jobs = (List<BatchJob>) o;
            if (jobs.isEmpty()) { toast("لا نتائج"); return; }
            batchDialog("الشاملة الذهبية", mode == 1 ? q : catId > 0 ? gsCatName : q, jobs);
        });
    }

    /** أسماء المؤلفين في قائمة الذهبية (القائمة لا تحملها): تُجلب من بطاقة كل كتاب في الخلفية */
    private final Map<Long, String> gsAuthors = new java.util.concurrent.ConcurrentHashMap<>();

    private void gsFillAuthors(List<JSONObject> items) {
        List<Long> need = new ArrayList<>();
        for (JSONObject b : items) { long id = b.optLong("bookid"); if (id > 0 && !gsAuthors.containsKey(id)) need.add(id); }
        if (need.isEmpty()) return;
        new Thread(() -> {
            java.util.concurrent.ExecutorService ex = java.util.concurrent.Executors.newFixedThreadPool(4);
            List<java.util.concurrent.Future<?>> fs = new ArrayList<>();
            for (long id : need) fs.add(ex.submit(() -> {
                try {
                    JSONObject b = new JSONObject(Mcp.page(GS_API + "/guest/book/" + id, null)).getJSONObject("data");
                    JSONArray a = b.optJSONArray("author");
                    gsAuthors.put(id, a != null && a.length() > 0 && a.optJSONObject(0) != null ? a.optJSONObject(0).optString("authorname") : "");
                } catch (Exception e) { gsAuthors.put(id, ""); }
            }));
            for (java.util.concurrent.Future<?> f : fs) try { f.get(); } catch (Exception ignored) { }
            ex.shutdown();
            runOnUiThread(() -> { if (current.type == GS || current.type == XS) refreshKeepingScroll(); });
        }).start();
    }

    /** يحوّل نتيجة من البحث الخارجي (كتاب) إلى عمل استيراد، أو null إن لم يكن كتابًا يُستورد دفعة */
    private BatchJob xsJob(String[] it) {
        try {
            switch (it[0]) {
                case "gsbook": { long id = Long.parseLong(it[4]); String au = gsAuthors.getOrDefault(id, ""); return gsJob(id, it[1], au); }
                case "book": { TBook b = tBooks.get(Integer.parseInt(it[4])); return b == null ? null : trJob(b); }
                case "ktbook": { String au = it[2].contains("  •  ") ? it[2].substring(0, it[2].indexOf("  •  ")) : it[2]; if (au.equals("جامع الكتب الإسلامية")) au = ""; return ktJob(Long.parseLong(it[4]), it[1], au); }
                default: return null;
            }
        } catch (Exception e) { return null; }
    }

    /** كل نتائج البحث الحالي في المصدر الخارجي (حتى ٣٠ دفعة) ← نافذة الدفعة */
    private void xsLoadAll() {
        final int src = xsSrc, mode = xsMode;
        final String q = xsQ;
        busyDialog("جارٍ جمع كل النتائج…", () -> {
            List<BatchJob> jobs = new ArrayList<>();
            Set<String> seen = new HashSet<>();
            for (int pg = 1; pg <= 30; pg++) {
                Object[] r = xsFetch(src, mode, q, pg);
                @SuppressWarnings("unchecked") List<String[]> g = (List<String[]>) r[0];
                for (String[] it : g) { BatchJob j = xsJob(it); if (j != null && seen.add(j.key)) jobs.add(j); }
                if (!(Boolean) r[2] || g.isEmpty() || src == XS_SHAMELA || src == XS_TURATH) break;
            }
            return jobs;
        }, o -> {
            @SuppressWarnings("unchecked") List<BatchJob> jobs = (List<BatchJob>) o;
            if (jobs.isEmpty()) { toast("لا كتب تُستورد في هذه النتائج"); return; }
            String sug = !xsAuthorName.isEmpty() ? xsAuthorName : !xsCatName.isEmpty() ? xsCatName : q;
            batchDialog(xsName(), sug, jobs);
        });
    }

    // ---------------------------------------------------------------- البحث المتقدم داخل القسم
    private void catSearchDialog(long cat) {
        LinearLayout v = dialogBox("🔍 البحث في كتب «" + shorten(lib.catName(cat), 30) + "»");
        List<LibraryDb.BookRow> books = lib.books(cat, 0);
        EditText q = dialogInput("كلمة أو عبارة", homeQuery == null ? "" : homeQuery);
        q.setSingleLine(true);
        v.addView(q, withBottom(matchWrap(), 8));
        final int[] match = {prefs.getInt("cs_match", 0)};
        v.addView(labelSmall("طريقة المطابقة"));
        v.addView(segmented(new String[]{"ذكي", "عبارة متصلة", "كل الكلمات", "أي كلمة"}, match[0], i -> match[0] = i), withBottom(matchWrap(), 6));
        TextView mh = text("«ذكي»: كل الكلمات، وتُقدَّم الصفحات التي جاءت فيها متتالية كما كتبتها ثم الأقرب فالأقرب.", 12, muted, false);
        mh.setLineSpacing(dp(2), 1f);
        v.addView(mh, withBottom(matchWrap(), 6));
        final int[] where = {prefs.getInt("cs_where", 0)};
        v.addView(labelSmall("أين يُبحث؟"));
        v.addView(segmented(new String[]{"المتن والحواشي", "المتن فقط", "العناوين (الفهارس)"}, where[0], i -> where[0] = i), withBottom(matchWrap(), 6));
        final boolean[] whole = {prefs.getBoolean("cs_whole", false)};
        addSwitchRow(v, "الكلمة كاملة (لا ما يبدأ بها)", whole[0], x -> whole[0] = x);
        // تحديد المؤلف أو الكتاب داخل القسم
        Map<String, List<Long>> byAuthor = new java.util.TreeMap<>();
        for (LibraryDb.BookRow b : books) byAuthor.computeIfAbsent(b.author == null || b.author.trim().isEmpty() ? "(بلا مؤلف)" : b.author.trim(), k -> new ArrayList<>()).add(b.id);
        final List<Long> scope = new ArrayList<>();
        final String[] scopeName = {""};
        TextView sc = button("كل كتب القسم (" + arNum(books.size()) + ") ▾", card, neutralBorder, text, 10, 13.5f);
        sc.setOnClickListener(x -> {
            List<String> l = new ArrayList<>();
            List<Runnable> a = new ArrayList<>();
            l.add("📚 كل كتب القسم");
            a.add(() -> { scope.clear(); scopeName[0] = ""; sc.setText("كل كتب القسم (" + arNum(books.size()) + ") ▾"); });
            if (byAuthor.size() > 1) for (Map.Entry<String, List<Long>> e : byAuthor.entrySet()) {
                l.add("✍ " + e.getKey() + "  (" + arNum(e.getValue().size()) + ")");
                a.add(() -> { scope.clear(); scope.addAll(e.getValue()); scopeName[0] = "كتب " + e.getKey(); sc.setText(scopeName[0] + " ▾"); });
            }
            for (LibraryDb.BookRow b : books) {
                l.add("📖 " + b.title);
                a.add(() -> { scope.clear(); scope.add(b.id); scopeName[0] = "كتاب: " + b.title; sc.setText(shorten(scopeName[0], 40) + " ▾"); });
            }
            showSheet("حدّد المؤلف أو الكتاب", l, a);
        });
        v.addView(labelSmall("النطاق"));
        v.addView(sc, withBottom(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(44)), 10));
        AlertDialog dlg = new AlertDialog.Builder(this).setView(wrapScroll(v)).create();
        TextView go = button("🔍 بحث", solid, solid, onSolid, 10, 15);
        go.setOnClickListener(x -> {
            String raw = q.getText().toString().trim();
            if (raw.isEmpty()) { toast("اكتب كلمة أو عبارة"); return; }
            prefs.edit().putInt("cs_match", match[0]).putInt("cs_where", where[0]).putBoolean("cs_whole", whole[0]).apply();
            dlg.dismiss();
            hideKeyboard();
            homeQuery = raw;
            addHistory(raw);
            List<Long> ids = new ArrayList<>();
            if (scope.isEmpty()) for (LibraryDb.BookRow b : books) ids.add(b.id); else ids.addAll(scope);
            if (where[0] == 2) { tocSearch(raw, ids, scopeName[0].isEmpty() ? "قسم: " + lib.catName(cat) : scopeName[0]); return; }
            Search s = newSearch(raw);
            s.exact = match[0] == 1; s.any = match[0] == 3; s.smart = match[0] == 0; s.whole = whole[0]; s.bodyOnly = where[0] == 1;
            if (scope.isEmpty()) { s.scopeCat = cat; s.scopeLabel = "قسم: " + lib.catName(cat); }
            else { s.scopeIds = ids; s.scopeLabel = scopeName[0]; }
            runSearchAsync(s);
        });
        v.addView(go, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(48)));
        showDialog(dlg);
    }

    /** البحث في عناوين الفهارس: سريع، والنتيجة تفتح الكتاب على صفحة العنوان */
    private void tocSearch(String raw, List<Long> ids, String label) {
        setBusy("⏳  البحث في العناوين…");
        new Thread(() -> {
            List<String> w = new ArrayList<>();
            for (String x : Arabic.indexForm(raw).split(" ")) if (!x.isEmpty()) w.add(x);
            List<String> labels = new ArrayList<>();
            List<Runnable> acts = new ArrayList<>();
            for (long id : ids) {
                LibraryDb.BookRow b = lib.book(id);
                if (b == null) continue;
                for (Book.Toc t : tocOf(id)) {
                    String n = Arabic.indexForm(t.title);
                    boolean all = true;
                    for (String x : w) if (!n.contains(x)) { all = false; break; }
                    if (!all) continue;
                    labels.add(t.title + "\n     ← " + shorten(b.title, 40) + "  •  ص " + arNum(t.page + 1));
                    final int pg = t.page;
                    acts.add(() -> openBook(id, pg, raw));
                    if (labels.size() >= 400) break;
                }
                if (labels.size() >= 400) break;
            }
            runOnUiThread(() -> {
                setBusy(null);
                if (labels.isEmpty()) { toast("لا عنوان فيه «" + raw + "» في " + label); return; }
                showSheet(arNum(labels.size()) + " عنوانًا في " + label, labels, acts);
            });
        }).start();
    }

    // ---------------------------------------------------------------- التعرّف الضوئي (من صورة إلى نص)
    private final ActivityResultLauncher<String[]> ocrPickLauncher = registerForActivityResult(
            new ActivityResultContracts.OpenMultipleDocuments(), uris -> {
                if (uris != null && !uris.isEmpty()) ocrRun(new ArrayList<>(uris));
            });

    private String ocrKey() {
        String k = prefs.getString("ocr_key", "").trim();
        if (k.isEmpty() && prefs.getString("ai_url", "").contains("generativelanguage")) k = prefs.getString("ai_key", "").trim();
        return k;
    }

    private long ocrCat() {
        String n = "محوّل بالتعرّف الضوئي — للمراجعة";
        for (LibraryDb.Cat c : lib.cats()) if (c.name.equals(n)) return c.id;
        return lib.addCat(n);
    }

    private long arabiCat() {
        String n = "محوّل بأدوات العربية — للمراجعة";
        for (LibraryDb.Cat c : lib.cats()) if (c.name.equals(n)) return c.id;
        return lib.addCat(n);
    }

    private void ocrMenu() {
        List<String> l = new ArrayList<>();
        List<Runnable> a = new ArrayList<>();
        l.add("🖼 صور من الهاتف (كل صورة صفحة)");
        a.add(() -> ocrPick(new String[]{"image/*"}));
        l.add("📄 كتاب PDF مصوَّر (بلا نص)");
        a.add(() -> ocrPick(new String[]{"application/pdf"}));
        l.add("🛠 الأدوات العربية (داخل التطبيق، وما تنزّله يُستورد وحده)");
        a.add(() -> { Intent i = new Intent(this, ToolsActivity.class); i.putExtra("url", "https://arabi.tools/"); i.putExtra("title", "الأدوات العربية — ما تنزّله يُستورد إلى «محوّل بأدوات العربية»"); try { startActivity(i); } catch (Exception e) { toast(e.getMessage()); } });
        l.add("🔑 مفتاح Gemini المجاني للتعرّف" + (ocrKey().isEmpty() ? " (لم يُضف بعد)" : " ✓"));
        a.add(this::ocrKeyDialog);
        showSheet("من صورة إلى نص (تعرّف ضوئي)", l, a);
    }

    private void ocrPick(String[] types) {
        if (ocrKey().isEmpty()) { ocrKeyDialog(); return; }
        try { ocrPickLauncher.launch(types); } catch (Exception e) { toast("تعذّر فتح الملفات: " + e.getMessage()); }
    }

    private void ocrKeyDialog() {
        LinearLayout v = dialogBox("🔑 مفتاح Gemini للتعرّف الضوئي");
        TextView t = text("التعرّف على النص العربي في الصور يجري بنموذج Gemini من Google، وهو أدق ما يتاح مجانًا للخط العربي والحواشي. المفتاح مجاني: ادخل aistudio.google.com بحساب Google، ثم «Get API key»، وانسخه والصقه هنا.\n\nالحد المجاني محدود في اليوم والدقيقة؛ فالكتاب الطويل يُقسَّم على أيام، أو استعمل برنامج الويندوز (يتعرّف بلا إنترنت عبر Tesseract).", 13.5f, text, false);
        t.setLineSpacing(dp(3), 1f);
        v.addView(t, withBottom(matchWrap(), 10));
        EditText k = dialogInput("المفتاح", prefs.getString("ocr_key", ""));
        k.setSingleLine(true);
        v.addView(k, withBottom(matchWrap(), 10));
        AlertDialog dlg = new AlertDialog.Builder(this).setView(wrapScroll(v)).create();
        TextView open = button("فتح aistudio.google.com", card, neutralBorder, text, 10, 13.5f);
        open.setOnClickListener(x -> { try { startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("https://aistudio.google.com/apikey"))); } catch (Exception ignored) { } });
        TextView ok = button("حفظ", solid, solid, onSolid, 10, 15);
        ok.setOnClickListener(x -> { prefs.edit().putString("ocr_key", k.getText().toString().trim()).apply(); dlg.dismiss(); toast(ocrKey().isEmpty() ? "لا مفتاح" : "حُفظ المفتاح ✓"); });
        v.addView(ok, withBottom(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(46)), 6));
        v.addView(open, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(42)));
        showDialog(dlg);
    }

    /** الصور كتاب واحد (كل صورة صفحة)، وكل PDF كتاب؛ تُوضع في قسم «محوّل بالتعرّف الضوئي — للمراجعة» */
    private void ocrRun(List<Uri> uris) {
        final String key = ocrKey();
        List<Uri> images = new ArrayList<>(), pdfs = new ArrayList<>();
        for (Uri u : uris) { String n = displayName(u).toLowerCase(Locale.ROOT); String t = getContentResolver().getType(u); if (n.endsWith(".pdf") || "application/pdf".equals(t)) pdfs.add(u); else images.add(u); }
        List<BatchJob> jobs = new ArrayList<>();
        if (!images.isEmpty()) {
            String title = niceTitle("", displayName(images.get(0)));
            jobs.add(new BatchJob("ocrimg", title + (images.size() > 1 ? " (" + arNum(images.size()) + " صورة)" : ""), "", null, (it, head) -> {
                Book bk = new Book();
                bk.format = "ocr"; bk.title = title; bk.author = "";
                bk.info = "حُوّل بالتعرّف الضوئي (Gemini) من " + images.size() + " صورة — راجِعه.";
                bk.source = "ocr:" + System.currentTimeMillis();
                for (int i = 0; i < images.size() && !importCancel; i++) {
                    progress(head + "التعرّف على الصورة " + arNum(i + 1) + " من " + arNum(images.size()) + "…");
                    android.graphics.Bitmap bm = ocrDecode(images.get(i));
                    String[] bf = GeminiOcr.page(key, bm);
                    bm.recycle();
                    bk.addPage("", String.valueOf(i + 1), bf[0], bf[1]);
                }
                ocrSave(bk, it, head);
            }));
        }
        for (Uri u : pdfs) {
            String title = niceTitle("", displayName(u));
            jobs.add(new BatchJob("ocrpdf:" + u, title, "", null, (it, head) -> {
                File tmp = new File(getCacheDir(), "ocr" + System.nanoTime() + ".pdf");
                try (InputStream in = getContentResolver().openInputStream(u); OutputStream os = new FileOutputStream(tmp)) {
                    if (in == null) throw new IOException("تعذّر فتح الملف");
                    byte[] buf = new byte[1 << 16]; int n;
                    while ((n = in.read(buf)) > 0) os.write(buf, 0, n);
                }
                Book bk = new Book();
                bk.format = "ocr"; bk.title = title; bk.author = "";
                bk.source = "ocr:" + System.currentTimeMillis();
                try (android.os.ParcelFileDescriptor fd = android.os.ParcelFileDescriptor.open(tmp, android.os.ParcelFileDescriptor.MODE_READ_ONLY);
                     android.graphics.pdf.PdfRenderer pr = new android.graphics.pdf.PdfRenderer(fd)) {
                    int n = pr.getPageCount();
                    bk.info = "حُوّل بالتعرّف الضوئي (Gemini) من PDF مصوَّر في " + n + " صفحة — راجِعه.";
                    for (int i = 0; i < n && !importCancel; i++) {
                        progress(head + "التعرّف على الصفحة " + arNum(i + 1) + " من " + arNum(n) + "…");
                        android.graphics.Bitmap bm;
                        try (android.graphics.pdf.PdfRenderer.Page pg = pr.openPage(i)) {
                            float sc = Math.min(3f, 1700f / Math.max(1, pg.getWidth()));
                            bm = android.graphics.Bitmap.createBitmap(Math.max(1, (int) (pg.getWidth() * sc)), Math.max(1, (int) (pg.getHeight() * sc)), android.graphics.Bitmap.Config.ARGB_8888);
                            bm.eraseColor(Color.WHITE);
                            pg.render(bm, null, null, android.graphics.pdf.PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);
                        }
                        String[] bf = GeminiOcr.page(key, bm);
                        bm.recycle();
                        bk.addPage("", String.valueOf(i + 1), bf[0], bf[1]);
                    }
                } finally {
                    //noinspection ResultOfMethodCallIgnored
                    tmp.delete();
                }
                ocrSave(bk, it, head);
            }));
        }
        runBatch("التعرّف الضوئي", jobs, ocrCat());
    }

    private android.graphics.Bitmap ocrDecode(Uri u) throws IOException {
        android.graphics.BitmapFactory.Options o = new android.graphics.BitmapFactory.Options();
        o.inJustDecodeBounds = true;
        try (InputStream in = getContentResolver().openInputStream(u)) { android.graphics.BitmapFactory.decodeStream(in, null, o); }
        int s = 1;
        while (Math.max(o.outWidth, o.outHeight) / s > 2400) s *= 2;
        android.graphics.BitmapFactory.Options o2 = new android.graphics.BitmapFactory.Options();
        o2.inSampleSize = s;
        android.graphics.Bitmap bm;
        try (InputStream in = getContentResolver().openInputStream(u)) { bm = android.graphics.BitmapFactory.decodeStream(in, null, o2); }
        if (bm == null) throw new IOException("ليست صورة يمكن قراءتها");
        return bm;
    }

    private void ocrSave(Book bk, ImportItem it, String head) throws Exception {
        if (bk.pages.isEmpty()) throw new Exception("لم يُستخرج نص");
        for (Book.Page p : bk.pages) { p.body = com.maktabati.core.TextFix.clean(p.body, null).trim(); p.foot = com.maktabati.core.TextFix.clean(p.foot, null).trim(); }
        Importer.finish(bk);
        it.fmt = "ocr"; it.pages = bk.pages.size(); it.toc = bk.toc.size(); it.tocKind = bk.tocKind;
        it.bookId = lib.insertBook(bk, importCat, x -> progress(head + x));
    }

    /** اختبار آلي: يصدّر كتب المكتبة إلى الشاملة 3.65 (فرادى ومدموجة) وWord وEPUB ثم يقرؤها ثانية ويكتب تقريرًا */
    private void demoExportTest() {
        StringBuilder r = new StringBuilder();
        File dir = new File(getExternalFilesDir(null), "demo-out");
        deleteTree(dir);
        //noinspection ResultOfMethodCallIgnored
        dir.mkdirs();
        try {
            List<Long> ids = new ArrayList<>();
            Map<Long, LibraryDb.BookRow> rows = new HashMap<>();
            for (LibraryDb.BookRow b : lib.books(-1, 0)) if (b.pages > 0 && b.pages < 2500 && ids.size() < 4) { ids.add(b.id); rows.put(b.id, b); }
            for (long id : ids) {
                LibraryDb.BookRow b = rows.get(id);
                List<File> fs = exportBok(dir, java.util.Collections.singletonList(id), true, true, false, "", "", 0, -1);
                for (File f : fs) {
                    List<Book> back = Importer.importFile(f, f.getName(), x -> { });
                    Book k = back.get(0);
                    r.append("BOK ").append(b.pages == k.pages.size() ? "OK" : "MISMATCH").append(" «").append(b.title).append("» pages ").append(b.pages).append("->").append(k.pages.size())
                            .append(" toc ").append(b.tocCount).append("->").append(k.toc.size()).append(" size ").append(f.length() >> 10).append("KB title=«").append(k.title).append("»\n");
                    Book.Page p0 = lib.page(id, Math.min(1, b.pages - 1)), q0 = k.pages.get(Math.min(1, k.pages.size() - 1));
                    r.append("    text ").append(Arabic.indexForm(p0.body).equals(Arabic.indexForm(q0.body)) ? "SAME" : "DIFF").append(" foot ").append(Arabic.indexForm(p0.foot).equals(Arabic.indexForm(q0.foot)) ? "SAME" : "DIFF").append("\n");
                }
            }
            int total = 0;
            for (long id : ids) total += rows.get(id).pages;
            List<File> comb = exportBok(dir, ids, true, true, true, "مجموعة تجريبية", "", 0, -1);
            Book k = Importer.importFile(comb.get(0), comb.get(0).getName(), x -> { }).get(0);
            Set<String> parts = new HashSet<>();
            for (Book.Page p : k.pages) parts.add(p.part);
            r.append("COMBINED ").append(total == k.pages.size() ? "OK" : "MISMATCH").append(" books=").append(ids.size()).append(" pages ").append(total).append("->").append(k.pages.size())
                    .append(" parts=").append(parts.size()).append(" toc=").append(k.toc.size()).append(" title=«").append(k.title).append("»\n");
            File dx = exportOne(dir, ids.get(0), 1, true, true, true, false, 0, -1, null, 1, 1);
            Book kd = Importer.importFile(dx, dx.getName(), x -> { }).get(0);
            r.append("DOCX size ").append(dx.length() >> 10).append("KB reimport pages=").append(kd.pages.size()).append(" toc=").append(kd.toc.size()).append("\n");
            File ep = exportOne(dir, ids.get(0), 2, true, true, true, false, 0, -1, null, 1, 1);
            Book ke = Importer.importFile(ep, ep.getName(), x -> { }).get(0);
            r.append("EPUB size ").append(ep.length() >> 10).append("KB reimport pages=").append(ke.pages.size()).append(" toc=").append(ke.toc.size()).append("\n");
        } catch (Throwable e) { r.append("ERROR ").append(e).append("\n"); android.util.Log.w("Maktabati", "demo: exporttest", e); }
        try (OutputStream o = new FileOutputStream(new File(dir, "export-report.txt"))) { o.write(r.toString().getBytes(StandardCharsets.UTF_8)); } catch (Exception ignored) { }
        android.util.Log.w("Maktabati", "EXPORT REPORT\n" + r);
    }

    // ---------------------------------------------------------------- البحث في نصوص كتب الذهبية نفسها (لا عبر تراث)
    private String gsxAuthor = "", gsxBook = "", gsxCatName = "";
    private long gsxCat = -1;

    private void gsxPickCat() {
        busyDialog("جارٍ جلب أقسام الذهبية…", () -> gsData(new JSONObject(Mcp.page(GS_API + "/guest/category", null))), o -> {
            JSONArray a = (JSONArray) o;
            List<String> l = new ArrayList<>();
            List<Runnable> r = new ArrayList<>();
            for (int i = 0; i < a.length(); i++) {
                JSONObject c = a.optJSONObject(i);
                if (c == null || !c.optBoolean("status", true)) continue;
                JSONObject tr = c.optJSONObject("translate");
                String nm = tr != null && tr.optJSONObject("categorynametrans") != null ? tr.optJSONObject("categorynametrans").optString("ar", c.optString("categoryname")) : c.optString("categoryname");
                l.add(nm + "  (" + arNum(c.optInt("books_count")) + ")");
                r.add(() -> { gsxCat = c.optLong("categoryid"); gsxCatName = nm; refreshKeepingScroll(); if (!xsQ.isEmpty()) xsLoad(true); });
            }
            showSheet("أقسام الشاملة الذهبية", l, r);
        });
    }

    /** يُنزَّل كتاب الذهبية EPUB مرة ويُحفظ مؤقتًا (آخر ٣٠ كتابًا)، ثم يُقرأ لكل بحث */
    private Book gsxBookText(long id) throws Exception {
        File dir = new File(getCacheDir(), "gs-cache");
        //noinspection ResultOfMethodCallIgnored
        dir.mkdirs();
        File f = new File(dir, id + ".epub");
        if (!f.isFile() || f.length() < 100) {
            JSONObject b = new JSONObject(Mcp.page(GS_API + "/guest/book/" + id, null)).getJSONObject("data");
            String url = b.optString("fileurl").replace("com//storage", "com/storage");
            if (url.isEmpty()) throw new Exception("غير متاح للتنزيل");
            File tmp = new File(dir, id + ".part");
            Mcp.download(url, tmp, null);
            if (!tmp.renameTo(f)) throw new IOException("تعذّر الحفظ المؤقت");
            File[] all = dir.listFiles((d, n) -> n.endsWith(".epub"));
            if (all != null && all.length > 30) {
                java.util.Arrays.sort(all, (x, y) -> Long.compare(x.lastModified(), y.lastModified()));
                for (int i = 0; i < all.length - 30; i++) //noinspection ResultOfMethodCallIgnored
                    all[i].delete();
            }
        } else //noinspection ResultOfMethodCallIgnored
            f.setLastModified(System.currentTimeMillis());
        List<Book> got = Importer.importFile(f, id + ".epub", x -> { });
        if (got.isEmpty()) throw new Exception("كتاب فارغ");
        return got.get(0);
    }

    private Object[] gsxSearch(String q0) throws Exception {
        List<String[]> got = new ArrayList<>();
        if (gsxAuthor.isEmpty() && gsxCat < 0 && gsxBook.isEmpty()) throw new Exception("حدّد مؤلفًا أو قسمًا أو كتابًا من الذهبية، ثم ابحث");
        StringBuilder u = new StringBuilder(GS_API + "/guest/book?page=1");
        if (!gsxAuthor.isEmpty()) u.append("&filter%5Bauthor.authorname%5D=").append(java.net.URLEncoder.encode(gsxAuthor, "UTF-8").replace("+", "%20"));
        if (!gsxBook.isEmpty()) u.append("&filter%5Bbookname%5D=").append(java.net.URLEncoder.encode(gsxBook, "UTF-8").replace("+", "%20"));
        if (gsxCat > 0) u.append("&filter%5Bcategories.categoryid%5D=").append(gsxCat);
        JSONArray a = gsData(new JSONObject(Mcp.page(u.toString(), null)));
        if (a.length() == 0) throw new Exception("لا كتب في الذهبية بهذا التحديد");
        final String q = q0.replace("\"", " ").trim();
        List<String> words = new ArrayList<>();
        for (String w : Arabic.indexForm(q).split(" ")) if (!w.isEmpty()) words.add(w);
        if (words.isEmpty()) throw new Exception("اكتب كلمة للبحث");
        int n = Math.min(10, a.length());
        java.util.concurrent.ExecutorService ex = java.util.concurrent.Executors.newFixedThreadPool(3);
        List<java.util.concurrent.Future<List<String[]>>> fs = new ArrayList<>();
        final List<String> errs = java.util.Collections.synchronizedList(new ArrayList<>());
        for (int i = 0; i < n; i++) {
            JSONObject b = a.getJSONObject(i);
            final long id = b.optLong("bookid");
            final String title = b.optString("bookname");
            fs.add(ex.submit(() -> {
                List<String[]> hits = new ArrayList<>();
                try {
                    Book bk = gsxBookText(id);
                    String au = gsAuthors.getOrDefault(id, bk.author == null ? "" : bk.author);
                    for (int p = 0; p < bk.pages.size() && hits.size() < 40; p++) {
                        Book.Page pg = bk.pages.get(p);
                        String t = (pg.body == null ? "" : pg.body) + "\n" + (pg.foot == null ? "" : pg.foot);
                        String norm = Arabic.indexForm(t);
                        boolean all = true;
                        for (String w : words) if (!norm.contains(w)) { all = false; break; }
                        if (!all) continue;
                        String flat = t.replace("\n", " ");
                        int at = Arabic.indexForm(flat).indexOf(words.get(0));
                        String snip = flat.length() <= 420 ? flat : flat.substring(Math.max(0, Math.min(flat.length() - 1, at - 140)), Math.min(flat.length(), Math.max(0, at - 140) + 420));
                        String label = pg.page == null || pg.page.isEmpty() ? String.valueOf(p + 1) : pg.page;
                        hits.add(new String[]{"gsx", title, (au.isEmpty() ? "" : "✍ " + au + "  •  ") + "ص " + label + "  •  الذهبية", android.text.TextUtils.htmlEncode(snip), String.valueOf(id), String.valueOf(p), t});
                    }
                } catch (Exception e) { errs.add(shorten(title, 30) + ": " + e.getMessage()); }
                return hits;
            }));
        }
        for (java.util.concurrent.Future<List<String[]>> f : fs) try { got.addAll(f.get()); } catch (Exception ignored) { }
        ex.shutdown();
        String total = arNum(got.size()) + " موضعًا في أول " + arNum(n) + " كتب من الذهبية" + (a.length() > n ? " (ضيّق التحديد للبحث في غيرها)" : "") + (errs.isEmpty() ? "" : "  •  تعذّر " + arNum(errs.size()));
        return new Object[]{got, total, false};
    }

    /** صفحة من نتيجة الذهبية: النص كاملًا هنا، ومعه استيراد الكتاب */
    private void gsxPage(String[] it) {
        LinearLayout v = dialogBox(it[1]);
        v.addView(text(it[2], 12.5f, muted, false), withBottom(matchWrap(), 8));
        TextView t = text(it[6], 16, text, false);
        t.setLineSpacing(dp(5), 1f);
        t.setTextIsSelectable(true);
        if (readingFace != null) t.setTypeface(readingFace);
        v.addView(t, withBottom(matchWrap(), 12));
        AlertDialog dlg = new AlertDialog.Builder(this).setView(wrapScroll(v)).create();
        TextView imp = button("⬇ استيراد الكتاب إلى مكتبتي", solid, solid, onSolid, 10, 14.5f);
        imp.setOnClickListener(x -> { dlg.dismiss(); try { gsBook(Long.parseLong(it[4])); } catch (Exception ignored) { } });
        TextView cp = button("📋 نسخ النص مع المرجع", card, neutralBorder, text, 10, 13.5f);
        cp.setOnClickListener(x -> { copyText(it[6].trim() + "\n\n[" + it[1] + "، " + it[2].replace("  •  ", "، ") + "]"); toast("نُسخ ✓"); });
        v.addView(imp, withBottom(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(46)), 6));
        v.addView(cp, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(42)));
        showDialog(dlg);
    }

    /** أصوات مجانية تُضاف إلى الهاتف فتظهر في قائمة الأصوات؛ لا تغيّر إعداد ElevenReader ولا الصوت المختار */
    private void freeVoicesDialog() {
        LinearLayout v = dialogBox("🎙 أصوات عربية مجانية إضافية");
        TextView t = text("إعدادك الحالي (ElevenReader والصوت الذي اخترته) يبقى كما هو. هذه أصوات مجانية تُثبَّت في الهاتف محركًا للكلام، فتظهر في زر «🗣 الصوت» أثناء الاستماع، وتختارها متى شئت:\n\n"
                + "• صوت «كريم» العربي بلا إنترنت (Piper عبر sherpa-onnx): مجاني مفتوح المصدر، يعمل دون اتصال. ثبّت تطبيق المحرك (نسخة arm64 لهاتفك) ثم اختره من إعدادات «تحويل النص إلى كلام» أو من زر الصوت.\n\n"
                + "• أصوات Google العربية (خدمات الكلام من Google): مجانية، ثبّت بيانات «العربية» من إعدادات الكلام.\n\n"
                + "• Samsung TTS في S24: فيه صوت عربي مجاني، فعّله من إعدادات الكلام في الهاتف.\n\n"
                + "وفي برنامج الويندوز تعمل أصوات Microsoft الطبيعية (حامد وشاكر وغيرهما) مجانًا من داخل البرنامج.", 13.5f, text, false);
        t.setLineSpacing(dp(4), 1f);
        v.addView(t, withBottom(matchWrap(), 12));
        AlertDialog dlg = new AlertDialog.Builder(this).setView(wrapScroll(v)).create();
        TextView k = button("صفحة محرك «كريم» (sherpa-onnx)", solid, solid, onSolid, 10, 14);
        k.setOnClickListener(x -> { try { startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("https://k2-fsa.github.io/sherpa/onnx/tts/apk-engine.html"))); } catch (Exception ignored) { } });
        TextView st = button("🔧 إعدادات الكلام في الهاتف", card, neutralBorder, text, 10, 14);
        st.setOnClickListener(x -> { dlg.dismiss(); openTtsSettings(); });
        v.addView(k, withBottom(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(46)), 6));
        v.addView(st, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(44)));
        showDialog(dlg);
    }
}
