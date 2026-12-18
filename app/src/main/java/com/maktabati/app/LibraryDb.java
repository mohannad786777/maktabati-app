package com.maktabati.app;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;
import android.database.sqlite.SQLiteStatement;

import com.maktabati.core.Arabic;
import com.maktabati.core.Book;

import java.util.ArrayList;
import java.util.List;

/**
 * قاعدة المكتبة: الأقسام، الكتب، الصفحات (متن وحواشٍ)، الفهرس، العلامات، وفهرس البحث FTS4.
 * فهرس البحث يخزّن النص «مطبّعًا» (بلا تشكيل، والهمزات موحّدة) فيكون البحث سريعًا ومتسامحًا.
 */
public class LibraryDb extends SQLiteOpenHelper {
    static final String[] DEFAULT_CATS = {"العقيدة", "التفسير وعلوم القرآن", "كتب السنة وشروحها", "الفقه وأصوله",
            "اللغة والأدب", "التاريخ والتراجم", "الفكر والثقافة", "كتب عامة"};
    static final String PENDING = "بانتظار التصنيف";

    public static class Cat {
        public long id; public String name; public int count;
    }

    public static class BookRow {
        public long id, cat, added, lastOpen;
        public int pages, tocCount, lastPg;
        public String title, author, info, fmt, src, tocKind;
    }

    public interface Progress { void step(String s); }

    public LibraryDb(Context c) {
        super(c, "library.db", null, 2);
        setWriteAheadLoggingEnabled(true); // القراءة لا تتوقف أثناء الاستيراد
    }

    @Override public void onCreate(SQLiteDatabase d) {
        d.execSQL("CREATE TABLE cats(id INTEGER PRIMARY KEY, name TEXT NOT NULL, ord INTEGER DEFAULT 0)");
        d.execSQL("CREATE TABLE books(id INTEGER PRIMARY KEY, title TEXT, author TEXT, info TEXT, fmt TEXT, src TEXT, cat INTEGER, "
                + "pages INTEGER DEFAULT 0, toc_count INTEGER DEFAULT 0, toc_kind TEXT, added INTEGER, last_pg INTEGER DEFAULT 0, last_open INTEGER DEFAULT 0)");
        d.execSQL("CREATE TABLE pages(id INTEGER PRIMARY KEY, book INTEGER NOT NULL, pno INTEGER NOT NULL, part TEXT, page TEXT, body TEXT, foot TEXT)");
        d.execSQL("CREATE INDEX pages_book ON pages(book, pno)");
        d.execSQL("CREATE TABLE toc(book INTEGER NOT NULL, ord INTEGER, pno INTEGER, lvl INTEGER, title TEXT)");
        d.execSQL("CREATE INDEX toc_book ON toc(book, ord)");
        d.execSQL("CREATE TABLE marks(id INTEGER PRIMARY KEY, book INTEGER, pno INTEGER, note TEXT, created INTEGER)");
        // b = المتن، f = الحواشي (مطبّعة). المحلل البسيط يكفي لأن النص مطبّع مسبقًا إلى حروف وأرقام ومسافات
        d.execSQL("CREATE VIRTUAL TABLE fts USING fts4(b, f)");
        createV2(d);
        int o = 0;
        for (String n : DEFAULT_CATS) {
            ContentValues v = new ContentValues();
            v.put("name", n); v.put("ord", o++);
            d.insert("cats", null, v);
        }
        ContentValues v = new ContentValues();
        v.put("name", PENDING); v.put("ord", 1000);
        d.insert("cats", null, v);
    }

    @Override public void onUpgrade(SQLiteDatabase d, int oldV, int newV) {
        if (oldV < 2) createV2(d);
    }

    /** الإصدار 2: نسخ احتياطية للتراجع عن التعديل والتنظيف */
    private static void createV2(SQLiteDatabase d) {
        d.execSQL("CREATE TABLE IF NOT EXISTS undo(id INTEGER PRIMARY KEY, book INTEGER, batch INTEGER, kind TEXT, pno INTEGER, body TEXT, foot TEXT, label TEXT, created INTEGER)");
        d.execSQL("CREATE INDEX IF NOT EXISTS undo_book ON undo(book, batch)");
    }

    // ------------------------------------------------------------------ التحرير والتنظيف والفهرسة (الإصدار الثاني)
    public interface PageVisitor { void page(int pno, String part, String label, String body, String foot); }

    public void forEachPage(long book, PageVisitor v) {
        try (Cursor c = getReadableDatabase().rawQuery("SELECT pno, part, page, body, foot FROM pages WHERE book = ? ORDER BY pno", new String[]{String.valueOf(book)})) {
            while (c.moveToNext()) v.page(c.getInt(0), c.getString(1), c.getString(2), nz(c.getString(3)), nz(c.getString(4)));
        }
    }

    private static String nz(String s) { return s == null ? "" : s; }

    /** يستبدل فهرس الكتاب كله */
    public void replaceToc(long book, List<Book.Toc> toc, String kind) {
        SQLiteDatabase d = getWritableDatabase();
        d.beginTransaction();
        try {
            d.delete("toc", "book = ?", new String[]{String.valueOf(book)});
            SQLiteStatement st = d.compileStatement("INSERT INTO toc(book, ord, pno, lvl, title) VALUES(?,?,?,?,?)");
            int ord = 0;
            for (Book.Toc t : toc) {
                st.bindLong(1, book); st.bindLong(2, ord++); st.bindLong(3, t.page); st.bindLong(4, t.level); st.bindString(5, t.title);
                st.executeInsert();
            }
            ContentValues v = new ContentValues();
            v.put("toc_count", toc.size()); v.put("toc_kind", kind);
            d.update("books", v, "id = ?", new String[]{String.valueOf(book)});
            d.setTransactionSuccessful();
        } finally { d.endTransaction(); }
    }

    /** يحفظ نص صفحة ويحدّث فهرس البحث لها */
    public void updatePage(SQLiteDatabase d, long book, int pno, String body, String foot) {
        long rid = -1;
        try (Cursor c = d.rawQuery("SELECT id FROM pages WHERE book = ? AND pno = ?", new String[]{String.valueOf(book), String.valueOf(pno)})) {
            if (c.moveToFirst()) rid = c.getLong(0);
        }
        if (rid < 0) return;
        ContentValues v = new ContentValues();
        v.put("body", body); v.put("foot", foot);
        d.update("pages", v, "id = ?", new String[]{String.valueOf(rid)});
        d.execSQL("DELETE FROM fts WHERE docid = ?", new Object[]{rid});
        d.execSQL("INSERT INTO fts(docid, b, f) VALUES(?,?,?)", new Object[]{rid, Arabic.ftsForm(body), Arabic.ftsForm(foot)});
    }

    /** تغييرات على عدة صفحات دفعة واحدة، مع حفظ الأصل للتراجع. changes: {رقم الصفحة، المتن، الحاشية} */
    public long applyChanges(long book, String kind, String label, List<Object[]> changes) {
        SQLiteDatabase d = getWritableDatabase();
        long batch = System.currentTimeMillis();
        d.beginTransaction();
        try {
            SQLiteStatement u = d.compileStatement("INSERT INTO undo(book, batch, kind, pno, body, foot, label, created) VALUES(?,?,?,?,?,?,?,?)");
            int k = 0;
            for (Object[] ch : changes) {
                int pno = (Integer) ch[0];
                Book.Page old = pageIn(d, book, pno);
                u.bindLong(1, book); u.bindLong(2, batch); u.bindString(3, kind); u.bindLong(4, pno);
                u.bindString(5, old.body); u.bindString(6, old.foot); u.bindString(7, label); u.bindLong(8, batch);
                u.executeInsert();
                updatePage(d, book, pno, (String) ch[1], (String) ch[2]);
                if (++k % 200 == 0) { d.setTransactionSuccessful(); d.endTransaction(); d.beginTransaction(); }
            }
            d.setTransactionSuccessful();
        } finally { d.endTransaction(); }
        // لا نحتفظ إلا بآخر عشر دفعات لكل كتاب
        d.execSQL("DELETE FROM undo WHERE book = ? AND batch NOT IN (SELECT DISTINCT batch FROM undo WHERE book = ? ORDER BY batch DESC LIMIT 10)", new Object[]{book, book});
        return batch;
    }

    private Book.Page pageIn(SQLiteDatabase d, long book, int pno) {
        try (Cursor c = d.rawQuery("SELECT part, page, body, foot FROM pages WHERE book = ? AND pno = ?", new String[]{String.valueOf(book), String.valueOf(pno)})) {
            if (c.moveToFirst()) return new Book.Page(c.getString(0), c.getString(1), c.getString(2), c.getString(3));
        }
        return new Book.Page();
    }

    /** {الدفعة، الوصف، عدد الصفحات} لآخر تعديل يمكن التراجع عنه */
    public Object[] lastUndo(long book) {
        try (Cursor c = getReadableDatabase().rawQuery("SELECT batch, label, COUNT(*) FROM undo WHERE book = ? GROUP BY batch ORDER BY batch DESC LIMIT 1", new String[]{String.valueOf(book)})) {
            if (c.moveToFirst()) return new Object[]{c.getLong(0), c.getString(1), c.getInt(2)};
        }
        return null;
    }

    public int undo(long book, long batch) {
        SQLiteDatabase d = getWritableDatabase();
        int n = 0;
        d.beginTransaction();
        try {
            try (Cursor c = d.rawQuery("SELECT pno, body, foot FROM undo WHERE book = ? AND batch = ? AND kind != 'struct' ORDER BY id DESC", new String[]{String.valueOf(book), String.valueOf(batch)})) {
                while (c.moveToNext()) { updatePage(d, book, c.getInt(0), nz(c.getString(1)), nz(c.getString(2))); n++; }
            }
            d.delete("undo", "book = ? AND batch = ?", new String[]{String.valueOf(book), String.valueOf(batch)});
            d.setTransactionSuccessful();
        } finally { d.endTransaction(); }
        return n;
    }

    /** يدمج الصفحة بالتي بعدها */
    public boolean mergeWithNext(long book, int pno) {
        SQLiteDatabase d = getWritableDatabase();
        Book.Page a = pageIn(d, book, pno), b = pageIn(d, book, pno + 1);
        if (b.body.isEmpty() && b.foot.isEmpty() && b.page.isEmpty()) return false;
        d.beginTransaction();
        try {
            String body = (a.body.trim() + "\n" + b.body.trim()).trim();
            String foot = (a.foot.trim() + "\n" + b.foot.trim()).trim();
            updatePage(d, book, pno, body, foot);
            long rid = -1;
            try (Cursor c = d.rawQuery("SELECT id FROM pages WHERE book = ? AND pno = ?", new String[]{String.valueOf(book), String.valueOf(pno + 1)})) {
                if (c.moveToFirst()) rid = c.getLong(0);
            }
            if (rid >= 0) { d.delete("pages", "id = ?", new String[]{String.valueOf(rid)}); d.execSQL("DELETE FROM fts WHERE docid = ?", new Object[]{rid}); }
            shift(d, book, pno + 1, -1);
            d.setTransactionSuccessful();
        } finally { d.endTransaction(); }
        return true;
    }

    /** يقسم الصفحة عند موضع في متنها: ما بعده يصبح صفحة جديدة بعدها */
    public void split(long book, int pno, int at) {
        SQLiteDatabase d = getWritableDatabase();
        Book.Page a = pageIn(d, book, pno);
        if (at <= 0 || at >= a.body.length()) return;
        d.beginTransaction();
        try {
            shift(d, book, pno + 1, 1);
            updatePage(d, book, pno, a.body.substring(0, at).trim(), "");
            ContentValues v = new ContentValues();
            v.put("book", book); v.put("pno", pno + 1); v.put("part", a.part); v.put("page", a.page);
            v.put("body", a.body.substring(at).trim()); v.put("foot", a.foot);
            long rid = d.insert("pages", null, v);
            d.execSQL("INSERT INTO fts(docid, b, f) VALUES(?,?,?)", new Object[]{rid, Arabic.ftsForm(a.body.substring(at)), Arabic.ftsForm(a.foot)});
            d.setTransactionSuccessful();
        } finally { d.endTransaction(); }
    }

    /** تحريك ترتيب الصفحات من from فما بعد (والفهرس والعلامات معها) */
    private void shift(SQLiteDatabase d, long book, int from, int delta) {
        String b = String.valueOf(book);
        if (delta > 0) { // من الآخر إلى الأول حتى لا يتكرر الترتيب
            d.execSQL("UPDATE pages SET pno = -(pno + ?) WHERE book = ? AND pno >= ?", new Object[]{delta, b, from});
            d.execSQL("UPDATE pages SET pno = -pno WHERE book = ? AND pno < 0", new Object[]{b});
        } else d.execSQL("UPDATE pages SET pno = pno + ? WHERE book = ? AND pno >= ?", new Object[]{delta, b, from});
        d.execSQL("UPDATE toc SET pno = MAX(0, pno + ?) WHERE book = ? AND pno >= ?", new Object[]{delta, b, from});
        d.execSQL("UPDATE marks SET pno = MAX(0, pno + ?) WHERE book = ? AND pno >= ?", new Object[]{delta, b, from});
        d.execSQL("UPDATE books SET pages = (SELECT COUNT(*) FROM pages WHERE book = ?) WHERE id = ?", new Object[]{b, b});
        d.delete("undo", "book = ?", new String[]{b}); // ترتيب الصفحات تغيّر: لا يصح التراجع القديم
    }

    // ------------------------------------------------------------------ الأقسام
    public List<Cat> cats() {
        List<Cat> out = new ArrayList<>();
        try (Cursor c = getReadableDatabase().rawQuery("SELECT c.id, c.name, (SELECT COUNT(*) FROM books b WHERE b.cat = c.id) "
                + "FROM cats c ORDER BY c.ord, c.id", null)) {
            while (c.moveToNext()) {
                Cat k = new Cat();
                k.id = c.getLong(0); k.name = c.getString(1); k.count = c.getInt(2);
                out.add(k);
            }
        }
        return out;
    }

    public long pendingCat() {
        try (Cursor c = getReadableDatabase().rawQuery("SELECT id FROM cats WHERE name = ? LIMIT 1", new String[]{PENDING})) {
            if (c.moveToFirst()) return c.getLong(0);
        }
        return addCat(PENDING);
    }

    public long addCat(String name) {
        ContentValues v = new ContentValues();
        v.put("name", name);
        v.put("ord", (int) count("SELECT COALESCE(MAX(ord),0) FROM cats WHERE ord < 1000") + 1);
        return getWritableDatabase().insert("cats", null, v);
    }

    /** ترتيب الأقسام كما يريده المستخدم: يُعاد ترقيمها بحسب القائمة المعطاة */
    public void reorderCats(List<Long> ids) {
        SQLiteDatabase d = getWritableDatabase();
        d.beginTransaction();
        try {
            int o = 1;
            for (long id : ids) {
                ContentValues v = new ContentValues();
                v.put("ord", o++);
                d.update("cats", v, "id = ?", new String[]{String.valueOf(id)});
            }
            d.setTransactionSuccessful();
        } finally { d.endTransaction(); }
    }

    public void renameCat(long id, String name) {
        ContentValues v = new ContentValues();
        v.put("name", name);
        getWritableDatabase().update("cats", v, "id = ?", new String[]{String.valueOf(id)});
    }

    /** حذف قسم: كتبه تنتقل إلى «بانتظار التصنيف» ولا تُحذف. */
    public void deleteCat(long id) {
        long p = pendingCat();
        if (id == p) return;
        SQLiteDatabase d = getWritableDatabase();
        d.execSQL("UPDATE books SET cat = ? WHERE cat = ?", new Object[]{p, id});
        d.delete("cats", "id = ?", new String[]{String.valueOf(id)});
    }

    public String catName(long id) {
        try (Cursor c = getReadableDatabase().rawQuery("SELECT name FROM cats WHERE id = ?", new String[]{String.valueOf(id)})) {
            if (c.moveToFirst()) return c.getString(0);
        }
        return "";
    }

    // ------------------------------------------------------------------ الكتب
    private static final String BOOK_COLS = "id, title, author, info, fmt, src, cat, pages, toc_count, toc_kind, added, last_pg, last_open";

    private static BookRow bookRow(Cursor c) {
        BookRow b = new BookRow();
        b.id = c.getLong(0); b.title = c.getString(1); b.author = c.getString(2); b.info = c.getString(3);
        b.fmt = c.getString(4); b.src = c.getString(5); b.cat = c.getLong(6); b.pages = c.getInt(7); b.tocCount = c.getInt(8);
        b.tocKind = c.getString(9); b.added = c.getLong(10); b.lastPg = c.getInt(11); b.lastOpen = c.getLong(12);
        if (b.author == null) b.author = "";
        if (b.info == null) b.info = "";
        return b;
    }

    /** cat = -1 لكل الكتب. sort: 0 العنوان، 1 الأحدث إضافة، 2 آخر ما قُرئ */
    public List<BookRow> books(long cat, int sort) {
        String order = sort == 1 ? "added DESC, id DESC" : sort == 2 ? "last_open DESC, id DESC" : "title COLLATE NOCASE, id";
        List<BookRow> out = new ArrayList<>();
        try (Cursor c = getReadableDatabase().rawQuery("SELECT " + BOOK_COLS + " FROM books"
                + (cat >= 0 ? " WHERE cat = " + cat : "") + " ORDER BY " + order, null)) {
            while (c.moveToNext()) out.add(bookRow(c));
        }
        return out;
    }

    public List<BookRow> recent(int n) {
        List<BookRow> out = new ArrayList<>();
        try (Cursor c = getReadableDatabase().rawQuery("SELECT " + BOOK_COLS + " FROM books WHERE last_open > 0 ORDER BY last_open DESC LIMIT " + n, null)) {
            while (c.moveToNext()) out.add(bookRow(c));
        }
        return out;
    }

    public BookRow book(long id) {
        try (Cursor c = getReadableDatabase().rawQuery("SELECT " + BOOK_COLS + " FROM books WHERE id = ?", new String[]{String.valueOf(id)})) {
            if (c.moveToFirst()) return bookRow(c);
        }
        return null;
    }

    public long bookCount() { return count("SELECT COUNT(*) FROM books"); }

    /** هل في المكتبة كتاب مصدره يبدأ بهذا (مثل كتاب من الجامع) */
    public boolean hasSource(String prefix) { return bookBySource(prefix) > 0; }

    /** هل في المكتبة كتاب مصدره هذا بعينه (لا ما يبدأ به): لتخطّي المكرر في الاستيراد الجماعي */
    public long bookBySourceExact(String src) {
        try (Cursor c = getReadableDatabase().rawQuery("SELECT id FROM books WHERE src = ? OR substr(src, 1, ?) = ? ORDER BY id DESC LIMIT 1", new String[]{src, String.valueOf(src.length() + 1), src + ":"})) {
            return c.moveToFirst() ? c.getLong(0) : -1;
        }
    }

    public long bookBySource(String prefix) {
        try (Cursor c = getReadableDatabase().rawQuery("SELECT id FROM books WHERE substr(src, 1, ?) = ? ORDER BY id DESC LIMIT 1", new String[]{String.valueOf(prefix.length()), prefix})) {
            return c.moveToFirst() ? c.getLong(0) : -1;
        }
    }

    public long count(String sql) {
        try (Cursor c = getReadableDatabase().rawQuery(sql, null)) { return c.moveToFirst() ? c.getLong(0) : 0; }
    }

    /** يحفظ الكتاب كله مع فهرس البحث، على دفعات حتى لا تتوقف القراءة. */
    public long insertBook(Book b, long cat, Progress pr) {
        SQLiteDatabase d = getWritableDatabase();
        long id;
        d.beginTransaction();
        try {
            ContentValues v = new ContentValues();
            v.put("title", b.title); v.put("author", b.author); v.put("info", b.info); v.put("fmt", b.format);
            v.put("src", b.source); v.put("cat", cat); v.put("pages", b.pages.size()); v.put("toc_count", b.toc.size());
            v.put("toc_kind", b.tocKind); v.put("added", System.currentTimeMillis());
            id = d.insert("books", null, v);
            SQLiteStatement st = d.compileStatement("INSERT INTO toc(book, ord, pno, lvl, title) VALUES(?,?,?,?,?)");
            int ord = 0;
            for (Book.Toc t : b.toc) {
                st.bindLong(1, id); st.bindLong(2, ord++); st.bindLong(3, t.page); st.bindLong(4, t.level); st.bindString(5, t.title);
                st.executeInsert();
            }
            d.setTransactionSuccessful();
        } finally {
            d.endTransaction();
        }
        int n = b.pages.size();
        int i = 0;
        while (i < n) {
            d.beginTransaction();
            try {
                SQLiteStatement sp = d.compileStatement("INSERT INTO pages(book, pno, part, page, body, foot) VALUES(?,?,?,?,?,?)");
                SQLiteStatement sf = d.compileStatement("INSERT INTO fts(docid, b, f) VALUES(?,?,?)");
                int end = Math.min(n, i + 120); // دفعات صغيرة: لا تُحبس القاعدة طويلًا
                for (; i < end; i++) {
                    Book.Page p = b.pages.get(i);
                    sp.bindLong(1, id); sp.bindLong(2, i); sp.bindString(3, p.part); sp.bindString(4, p.page);
                    sp.bindString(5, p.body); sp.bindString(6, p.foot);
                    long rid = sp.executeInsert();
                    sf.bindLong(1, rid); sf.bindString(2, Arabic.ftsForm(p.body)); sf.bindString(3, Arabic.ftsForm(p.foot));
                    sf.executeInsert();
                }
                d.setTransactionSuccessful();
            } finally {
                d.endTransaction();
            }
            if (pr != null) pr.step("حفظ الصفحات وفهرسة البحث: " + i + " من " + n);
            try { Thread.sleep(5); } catch (InterruptedException ignored) { } // فرصة لكتابات الواجهة القصيرة
        }
        return id;
    }

    public void deleteBook(long id) {
        SQLiteDatabase d = getWritableDatabase();
        String[] a = {String.valueOf(id)};
        d.beginTransaction();
        try {
            d.execSQL("DELETE FROM fts WHERE docid IN (SELECT id FROM pages WHERE book = ?)", a);
            d.delete("pages", "book = ?", a);
            d.delete("toc", "book = ?", a);
            d.delete("marks", "book = ?", a);
            d.delete("books", "id = ?", a);
            d.setTransactionSuccessful();
        } finally {
            d.endTransaction();
        }
    }

    public void moveBook(long id, long cat) {
        getWritableDatabase().execSQL("UPDATE books SET cat = ? WHERE id = ?", new Object[]{cat, id});
    }

    public void renameBook(long id, String title, String author) {
        ContentValues v = new ContentValues();
        v.put("title", title); v.put("author", author);
        getWritableDatabase().update("books", v, "id = ?", new String[]{String.valueOf(id)});
    }

    public void setLast(long id, int pno) {
        getWritableDatabase().execSQL("UPDATE books SET last_pg = ?, last_open = ? WHERE id = ?",
                new Object[]{pno, System.currentTimeMillis(), id});
    }

    // ------------------------------------------------------------------ الصفحات والفهرس
    public Book.Page page(long book, int pno) {
        try (Cursor c = getReadableDatabase().rawQuery("SELECT part, page, body, foot FROM pages WHERE book = ? AND pno = ?",
                new String[]{String.valueOf(book), String.valueOf(pno)})) {
            if (c.moveToFirst()) return new Book.Page(c.getString(0), c.getString(1), c.getString(2), c.getString(3));
        }
        return new Book.Page("", "", "", "");
    }

    /** {book, pno, body, foot, part, page} لصف بحث */
    public Object[] pageById(long rowId) {
        try (Cursor c = getReadableDatabase().rawQuery("SELECT book, pno, body, foot, part, page FROM pages WHERE id = ?",
                new String[]{String.valueOf(rowId)})) {
            if (c.moveToFirst()) return new Object[]{c.getLong(0), c.getInt(1), c.getString(2), c.getString(3), c.getString(4), c.getString(5)};
        }
        return null;
    }

    /** أول صفحة يطابق رقمها المطبوع (وجزؤها إن أُعطي) */
    public int findPrinted(long book, String part, String page) {
        String sql = "SELECT pno FROM pages WHERE book = ? AND page = ?" + (part == null || part.isEmpty() ? "" : " AND part = ?") + " ORDER BY pno LIMIT 1";
        String[] args = part == null || part.isEmpty() ? new String[]{String.valueOf(book), page} : new String[]{String.valueOf(book), page, part};
        try (Cursor c = getReadableDatabase().rawQuery(sql, args)) {
            if (c.moveToFirst()) return c.getInt(0);
        }
        return -1;
    }

    public List<Book.Toc> toc(long book) {
        List<Book.Toc> out = new ArrayList<>();
        try (Cursor c = getReadableDatabase().rawQuery("SELECT pno, lvl, title FROM toc WHERE book = ? ORDER BY ord",
                new String[]{String.valueOf(book)})) {
            while (c.moveToNext()) out.add(new Book.Toc(c.getInt(0), c.getInt(1), c.getString(2)));
        }
        return out;
    }

    // ------------------------------------------------------------------ البحث
    /** يعيد معرّفات صفوف الصفحات المطابقة (بترتيب الإدخال: كتابًا كتابًا وصفحة صفحة). */
    public List<long[]> search(String ftsQuery, String bookFilter, int limit) {
        List<long[]> out = new ArrayList<>();
        // CROSS JOIN وعلامة + يُلزمان SQLite بالبدء من فهرس الكلمات (درس من تطبيق الأرشيف: كان هذا سبب تعليق البحث)
        String sql = "SELECT p.id, p.book, p.pno FROM fts f CROSS JOIN pages p ON p.id = f.docid WHERE fts MATCH ?"
                + (bookFilter == null ? "" : " AND +p.book IN " + bookFilter) + " LIMIT " + limit;
        try (Cursor c = getReadableDatabase().rawQuery(sql, new String[]{ftsQuery})) {
            while (c.moveToNext()) out.add(new long[]{c.getLong(0), c.getLong(1), c.getInt(2)});
        }
        return out;
    }

    // ------------------------------------------------------------------ العلامات
    public long addMark(long book, int pno, String note) {
        ContentValues v = new ContentValues();
        v.put("book", book); v.put("pno", pno); v.put("note", note); v.put("created", System.currentTimeMillis());
        return getWritableDatabase().insert("marks", null, v);
    }

    public void deleteMark(long id) { getWritableDatabase().delete("marks", "id = ?", new String[]{String.valueOf(id)}); }

    /** {id, book, pno, note, عنوان الكتاب} */
    public List<Object[]> marks() {
        List<Object[]> out = new ArrayList<>();
        try (Cursor c = getReadableDatabase().rawQuery("SELECT m.id, m.book, m.pno, m.note, b.title FROM marks m JOIN books b ON b.id = m.book "
                + "ORDER BY m.created DESC", null)) {
            while (c.moveToNext()) out.add(new Object[]{c.getLong(0), c.getLong(1), c.getInt(2), c.getString(3), c.getString(4)});
        }
        return out;
    }

    public boolean isMarked(long book, int pno) {
        return count("SELECT COUNT(*) FROM marks WHERE book = " + book + " AND pno = " + pno) > 0;
    }
}
