package com.maktabati.app;

import com.maktabati.core.Arabic;
import com.maktabati.core.Book;

import java.io.File;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

/**
 * قاعدة المكتبة على ويندوز: الجداول نفسها التي في تطبيق أندرويد (library.db)،
 * فيمكن نقل مكتبة الهاتف إلى الحاسوب والعكس. فهرس البحث FTS4 بنص مطبّع.
 * اتصالان: واحد للكتابة وآخر للقراءة، فلا تتوقف القراءة والبحث أثناء الاستيراد (WAL).
 */
final class DeskDb {
    static final String[] DEFAULT_CATS = {"العقيدة", "التفسير وعلوم القرآن", "كتب السنة وشروحها", "الفقه وأصوله",
            "اللغة والأدب", "التاريخ والتراجم", "الفكر والثقافة", "كتب عامة"};
    static final String PENDING = "بانتظار التصنيف";

    static final class Cat { long id; String name; int count; }

    static final class BookRow {
        long id, cat, added, lastOpen;
        int pages, tocCount, lastPg;
        String title, author, info, fmt, src, tocKind;
    }

    interface Progress { void step(String s); }

    final File file;
    private final Connection w, r;

    DeskDb(File file) throws SQLException {
        this.file = file;
        try { Class.forName("org.sqlite.JDBC"); } catch (ClassNotFoundException ignored) { }
        String url = "jdbc:sqlite:" + file.getAbsolutePath();
        w = DriverManager.getConnection(url);
        try (Statement s = w.createStatement()) {
            s.execute("PRAGMA journal_mode=WAL");
            s.execute("PRAGMA synchronous=NORMAL");
            s.execute("PRAGMA busy_timeout=8000");
        }
        boolean fresh;
        try (Statement s = w.createStatement(); ResultSet rs = s.executeQuery("SELECT COUNT(*) FROM sqlite_master WHERE name='books'")) { fresh = rs.getInt(1) == 0; }
        if (fresh) create();
        upgrade();
        r = DriverManager.getConnection(url);
        try (Statement s = r.createStatement()) { s.execute("PRAGMA busy_timeout=8000"); }
    }

    private void create() throws SQLException {
        try (Statement d = w.createStatement()) {
            d.execute("CREATE TABLE cats(id INTEGER PRIMARY KEY, name TEXT NOT NULL, ord INTEGER DEFAULT 0)");
            d.execute("CREATE TABLE books(id INTEGER PRIMARY KEY, title TEXT, author TEXT, info TEXT, fmt TEXT, src TEXT, cat INTEGER, "
                    + "pages INTEGER DEFAULT 0, toc_count INTEGER DEFAULT 0, toc_kind TEXT, added INTEGER, last_pg INTEGER DEFAULT 0, last_open INTEGER DEFAULT 0)");
            d.execute("CREATE TABLE pages(id INTEGER PRIMARY KEY, book INTEGER NOT NULL, pno INTEGER NOT NULL, part TEXT, page TEXT, body TEXT, foot TEXT)");
            d.execute("CREATE INDEX pages_book ON pages(book, pno)");
            d.execute("CREATE TABLE toc(book INTEGER NOT NULL, ord INTEGER, pno INTEGER, lvl INTEGER, title TEXT)");
            d.execute("CREATE INDEX toc_book ON toc(book, ord)");
            d.execute("CREATE TABLE marks(id INTEGER PRIMARY KEY, book INTEGER, pno INTEGER, note TEXT, created INTEGER)");
            d.execute("CREATE VIRTUAL TABLE fts USING fts4(b, f)");
            d.execute("PRAGMA user_version=2");
        }
        int o = 0;
        try (PreparedStatement p = w.prepareStatement("INSERT INTO cats(name, ord) VALUES(?,?)")) {
            for (String n : DEFAULT_CATS) { p.setString(1, n); p.setInt(2, o++); p.executeUpdate(); }
            p.setString(1, PENDING); p.setInt(2, 1000); p.executeUpdate();
        }
    }

    private void upgrade() throws SQLException {
        try (Statement d = w.createStatement()) {
            d.execute("CREATE TABLE IF NOT EXISTS undo(id INTEGER PRIMARY KEY, book INTEGER, batch INTEGER, kind TEXT, pno INTEGER, body TEXT, foot TEXT, label TEXT, created INTEGER)");
            d.execute("CREATE INDEX IF NOT EXISTS undo_book ON undo(book, batch)");
            // ميزات ويندوز: سجل البحث والتعليقات على الصفحات
            d.execute("CREATE TABLE IF NOT EXISTS history(q TEXT PRIMARY KEY, at INTEGER)");
            d.execute("CREATE TABLE IF NOT EXISTS notes(id INTEGER PRIMARY KEY, book INTEGER, pno INTEGER, quote TEXT, note TEXT, color TEXT, created INTEGER)");
        }
    }

    private static String nz(String s) { return s == null ? "" : s; }

    // ------------------------------------------------------------------ أدوات
    long count(String sql, Object... a) {
        synchronized (r) {
            try (PreparedStatement p = prep(r, sql, a); ResultSet rs = p.executeQuery()) { return rs.next() ? rs.getLong(1) : 0; }
            catch (SQLException e) { throw new RuntimeException(e); }
        }
    }

    private static PreparedStatement prep(Connection c, String sql, Object... a) throws SQLException {
        PreparedStatement p = c.prepareStatement(sql);
        for (int i = 0; i < a.length; i++) p.setObject(i + 1, a[i]);
        return p;
    }

    private void exec(String sql, Object... a) {
        synchronized (w) {
            try (PreparedStatement p = prep(w, sql, a)) { p.executeUpdate(); }
            catch (SQLException e) { throw new RuntimeException(e); }
        }
    }

    private long insert(String sql, Object... a) throws SQLException {
        try (PreparedStatement p = w.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            for (int i = 0; i < a.length; i++) p.setObject(i + 1, a[i]);
            p.executeUpdate();
            try (ResultSet k = p.getGeneratedKeys()) { return k.next() ? k.getLong(1) : -1; }
        }
    }

    interface Tx { void run() throws Exception; }

    private void tx(Tx t) {
        synchronized (w) {
            try {
                w.setAutoCommit(false);
                t.run();
                w.commit();
            } catch (Exception e) {
                try { w.rollback(); } catch (SQLException ignored) { }
                throw e instanceof RuntimeException ? (RuntimeException) e : new RuntimeException(e);
            } finally {
                try { w.setAutoCommit(true); } catch (SQLException ignored) { }
            }
        }
    }

    interface RowFn<T> { T row(ResultSet rs) throws SQLException; }

    <T> List<T> list(String sql, RowFn<T> fn, Object... a) {
        List<T> out = new ArrayList<>();
        synchronized (r) {
            try (PreparedStatement p = prep(r, sql, a); ResultSet rs = p.executeQuery()) { while (rs.next()) out.add(fn.row(rs)); }
            catch (SQLException e) { throw new RuntimeException(e); }
        }
        return out;
    }

    // ------------------------------------------------------------------ الأقسام
    List<Cat> cats() {
        return list("SELECT c.id, c.name, (SELECT COUNT(*) FROM books b WHERE b.cat = c.id) FROM cats c ORDER BY c.ord, c.id", rs -> {
            Cat k = new Cat(); k.id = rs.getLong(1); k.name = rs.getString(2); k.count = rs.getInt(3); return k;
        });
    }

    long pendingCat() {
        List<Long> l = list("SELECT id FROM cats WHERE name = ? LIMIT 1", rs -> rs.getLong(1), PENDING);
        return l.isEmpty() ? addCat(PENDING) : l.get(0);
    }

    long catByName(String name) {
        List<Long> l = list("SELECT id FROM cats WHERE name = ? LIMIT 1", rs -> rs.getLong(1), name);
        return l.isEmpty() ? -1 : l.get(0);
    }

    long addCat(String name) {
        synchronized (w) {
            try { return insert("INSERT INTO cats(name, ord) VALUES(?, ?)", name, count("SELECT COALESCE(MAX(ord),0) FROM cats WHERE ord < 1000") + 1); }
            catch (SQLException e) { throw new RuntimeException(e); }
        }
    }

    void reorderCats(List<Long> ids) {
        tx(() -> { int o = 1; for (long id : ids) try (PreparedStatement p = prep(w, "UPDATE cats SET ord = ? WHERE id = ?", o++, id)) { p.executeUpdate(); } });
    }

    void renameCat(long id, String name) { exec("UPDATE cats SET name = ? WHERE id = ?", name, id); }

    void deleteCat(long id) {
        long p = pendingCat();
        if (id == p) return;
        exec("UPDATE books SET cat = ? WHERE cat = ?", p, id);
        exec("DELETE FROM cats WHERE id = ?", id);
    }

    String catName(long id) {
        List<String> l = list("SELECT name FROM cats WHERE id = ?", rs -> rs.getString(1), id);
        return l.isEmpty() ? "" : l.get(0);
    }

    // ------------------------------------------------------------------ الكتب
    private static final String BOOK_COLS = "id, title, author, info, fmt, src, cat, pages, toc_count, toc_kind, added, last_pg, last_open";

    private static BookRow bookRow(ResultSet c) throws SQLException {
        BookRow b = new BookRow();
        b.id = c.getLong(1); b.title = nz(c.getString(2)); b.author = nz(c.getString(3)); b.info = nz(c.getString(4));
        b.fmt = nz(c.getString(5)); b.src = nz(c.getString(6)); b.cat = c.getLong(7); b.pages = c.getInt(8); b.tocCount = c.getInt(9);
        b.tocKind = nz(c.getString(10)); b.added = c.getLong(11); b.lastPg = c.getInt(12); b.lastOpen = c.getLong(13);
        return b;
    }

    List<BookRow> books(long cat) {
        return list("SELECT " + BOOK_COLS + " FROM books" + (cat >= 0 ? " WHERE cat = " + cat : "") + " ORDER BY title COLLATE NOCASE, id", DeskDb::bookRow);
    }

    List<BookRow> recent(int n) {
        return list("SELECT " + BOOK_COLS + " FROM books WHERE last_open > 0 ORDER BY last_open DESC LIMIT " + n, DeskDb::bookRow);
    }

    BookRow book(long id) {
        List<BookRow> l = list("SELECT " + BOOK_COLS + " FROM books WHERE id = ?", DeskDb::bookRow, id);
        return l.isEmpty() ? null : l.get(0);
    }

    long bookCount() { return count("SELECT COUNT(*) FROM books"); }

    long bookBySource(String src) {
        List<Long> l = list("SELECT id FROM books WHERE src = ? ORDER BY id DESC LIMIT 1", rs -> rs.getLong(1), src);
        return l.isEmpty() ? -1 : l.get(0);
    }

    long insertBook(Book b, long cat, Progress pr) {
        final long[] id = new long[1];
        tx(() -> {
            id[0] = insert("INSERT INTO books(title, author, info, fmt, src, cat, pages, toc_count, toc_kind, added) VALUES(?,?,?,?,?,?,?,?,?,?)",
                    b.title, b.author, b.info, b.format, b.source, cat, b.pages.size(), b.toc.size(), b.tocKind, System.currentTimeMillis());
            try (PreparedStatement st = w.prepareStatement("INSERT INTO toc(book, ord, pno, lvl, title) VALUES(?,?,?,?,?)")) {
                int ord = 0;
                for (Book.Toc t : b.toc) {
                    st.setLong(1, id[0]); st.setInt(2, ord++); st.setInt(3, t.page); st.setInt(4, t.level); st.setString(5, t.title);
                    st.addBatch();
                }
                st.executeBatch();
            }
        });
        int n = b.pages.size();
        int[] i = {0};
        while (i[0] < n) {
            tx(() -> {
                try (PreparedStatement sp = w.prepareStatement("INSERT INTO pages(book, pno, part, page, body, foot) VALUES(?,?,?,?,?,?)", Statement.RETURN_GENERATED_KEYS);
                     PreparedStatement sf = w.prepareStatement("INSERT INTO fts(docid, b, f) VALUES(?,?,?)")) {
                    int end = Math.min(n, i[0] + 400);
                    for (; i[0] < end; i[0]++) {
                        Book.Page p = b.pages.get(i[0]);
                        sp.setLong(1, id[0]); sp.setInt(2, i[0]); sp.setString(3, p.part); sp.setString(4, p.page);
                        sp.setString(5, p.body); sp.setString(6, p.foot);
                        sp.executeUpdate();
                        long rid;
                        try (ResultSet k = sp.getGeneratedKeys()) { k.next(); rid = k.getLong(1); }
                        sf.setLong(1, rid); sf.setString(2, Arabic.ftsForm(p.body)); sf.setString(3, Arabic.ftsForm(p.foot));
                        sf.executeUpdate();
                    }
                }
            });
            if (pr != null) pr.step("حفظ الصفحات وفهرسة البحث: " + i[0] + " من " + n);
        }
        return id[0];
    }

    void deleteBook(long id) {
        tx(() -> {
            for (String s : new String[]{"DELETE FROM fts WHERE docid IN (SELECT id FROM pages WHERE book = ?)", "DELETE FROM pages WHERE book = ?",
                    "DELETE FROM toc WHERE book = ?", "DELETE FROM marks WHERE book = ?", "DELETE FROM notes WHERE book = ?", "DELETE FROM undo WHERE book = ?", "DELETE FROM books WHERE id = ?"})
                try (PreparedStatement p = prep(w, s, id)) { p.executeUpdate(); }
        });
    }

    void moveBook(long id, long cat) { exec("UPDATE books SET cat = ? WHERE id = ?", cat, id); }

    void updateBookInfo(long id, String title, String author, String info) {
        exec("UPDATE books SET title = ?, author = ?, info = ? WHERE id = ?", title, author, info, id);
    }

    void setLast(long id, int pno) { exec("UPDATE books SET last_pg = ?, last_open = ? WHERE id = ?", pno, System.currentTimeMillis(), id); }

    // ------------------------------------------------------------------ الصفحات والفهرس
    Book.Page page(long book, int pno) {
        List<Book.Page> l = list("SELECT part, page, body, foot FROM pages WHERE book = ? AND pno = ?",
                rs -> new Book.Page(rs.getString(1), rs.getString(2), rs.getString(3), rs.getString(4)), book, pno);
        return l.isEmpty() ? new Book.Page("", "", "", "") : l.get(0);
    }

    /** {book, pno, body, foot, part, page} */
    Object[] pageById(long rowId) {
        List<Object[]> l = list("SELECT book, pno, body, foot, part, page FROM pages WHERE id = ?",
                rs -> new Object[]{rs.getLong(1), rs.getInt(2), nz(rs.getString(3)), nz(rs.getString(4)), nz(rs.getString(5)), nz(rs.getString(6))}, rowId);
        return l.isEmpty() ? null : l.get(0);
    }

    /** {pno, part, page} لكل صفحات الكتاب: للانتقال بالجزء والصفحة */
    List<Object[]> pageLabels(long book) {
        return list("SELECT pno, part, page FROM pages WHERE book = ? ORDER BY pno", rs -> new Object[]{rs.getInt(1), nz(rs.getString(2)), nz(rs.getString(3))}, book);
    }

    int findPrinted(long book, String part, String page) {
        List<Integer> l = part == null || part.isEmpty()
                ? list("SELECT pno FROM pages WHERE book = ? AND page = ? ORDER BY pno LIMIT 1", rs -> rs.getInt(1), book, page)
                : list("SELECT pno FROM pages WHERE book = ? AND page = ? AND part = ? ORDER BY pno LIMIT 1", rs -> rs.getInt(1), book, page, part);
        return l.isEmpty() ? -1 : l.get(0);
    }

    List<Book.Toc> toc(long book) {
        return list("SELECT pno, lvl, title FROM toc WHERE book = ? ORDER BY ord", rs -> new Book.Toc(rs.getInt(1), rs.getInt(2), rs.getString(3)), book);
    }

    void replaceToc(long book, List<Book.Toc> toc, String kind) {
        tx(() -> {
            try (PreparedStatement p = prep(w, "DELETE FROM toc WHERE book = ?", book)) { p.executeUpdate(); }
            try (PreparedStatement st = w.prepareStatement("INSERT INTO toc(book, ord, pno, lvl, title) VALUES(?,?,?,?,?)")) {
                int ord = 0;
                for (Book.Toc t : toc) { st.setLong(1, book); st.setInt(2, ord++); st.setInt(3, t.page); st.setInt(4, t.level); st.setString(5, t.title); st.addBatch(); }
                st.executeBatch();
            }
            try (PreparedStatement p = prep(w, "UPDATE books SET toc_count = ?, toc_kind = ? WHERE id = ?", toc.size(), kind, book)) { p.executeUpdate(); }
        });
    }

    /** يحفظ نص صفحة (مع نسخة للتراجع) ويحدّث فهرس البحث */
    void savePage(long book, int pno, String body, String foot) {
        tx(() -> {
            Book.Page old = page(book, pno);
            long batch = System.currentTimeMillis();
            try (PreparedStatement u = prep(w, "INSERT INTO undo(book, batch, kind, pno, body, foot, label, created) VALUES(?,?,?,?,?,?,?,?)",
                    book, batch, "edit", pno, old.body, old.foot, "تعديل صفحة", batch)) { u.executeUpdate(); }
            long rid;
            try (PreparedStatement p = prep(w, "SELECT id FROM pages WHERE book = ? AND pno = ?", book, pno); ResultSet rs = p.executeQuery()) {
                if (!rs.next()) return;
                rid = rs.getLong(1);
            }
            try (PreparedStatement p = prep(w, "UPDATE pages SET body = ?, foot = ? WHERE id = ?", body, foot, rid)) { p.executeUpdate(); }
            try (PreparedStatement p = prep(w, "DELETE FROM fts WHERE docid = ?", rid)) { p.executeUpdate(); }
            try (PreparedStatement p = prep(w, "INSERT INTO fts(docid, b, f) VALUES(?,?,?)", rid, Arabic.ftsForm(body), Arabic.ftsForm(foot))) { p.executeUpdate(); }
        });
    }

    // ------------------------------------------------------------------ تحرير بنية الكتاب («الشاملة المتجددة»: شاشة تحرير الكتاب)
    void setLabel(long book, int pno, String part, String page) {
        exec("UPDATE pages SET part = ?, page = ? WHERE book = ? AND pno = ?", part, page, book, pno);
    }

    /** يدرج صفحات عند الموضع at فتتأخر ما بعدها (ومعها العناوين والعلامات والتعليقات) */
    void insertPages(long book, int at, List<Book.Page> pages) {
        if (pages.isEmpty()) return;
        int n = pages.size();
        tx(() -> {
            for (String s : new String[]{"UPDATE pages SET pno = pno + ? WHERE book = ? AND pno >= ?", "UPDATE toc SET pno = pno + ? WHERE book = ? AND pno >= ?",
                    "UPDATE marks SET pno = pno + ? WHERE book = ? AND pno >= ?", "UPDATE notes SET pno = pno + ? WHERE book = ? AND pno >= ?"})
                try (PreparedStatement p = prep(w, s, n, book, at)) { p.executeUpdate(); } catch (SQLException e) { if (!s.contains("notes")) throw e; }
            try (PreparedStatement sp = w.prepareStatement("INSERT INTO pages(book, pno, part, page, body, foot) VALUES(?,?,?,?,?,?)", Statement.RETURN_GENERATED_KEYS);
                 PreparedStatement sf = w.prepareStatement("INSERT INTO fts(docid, b, f) VALUES(?,?,?)")) {
                for (int i = 0; i < n; i++) {
                    Book.Page pg = pages.get(i);
                    sp.setLong(1, book); sp.setInt(2, at + i); sp.setString(3, pg.part); sp.setString(4, pg.page); sp.setString(5, pg.body); sp.setString(6, pg.foot);
                    sp.executeUpdate();
                    long rid;
                    try (ResultSet k = sp.getGeneratedKeys()) { k.next(); rid = k.getLong(1); }
                    sf.setLong(1, rid); sf.setString(2, Arabic.ftsForm(pg.body)); sf.setString(3, Arabic.ftsForm(pg.foot)); sf.executeUpdate();
                }
            }
            try (PreparedStatement p = prep(w, "UPDATE books SET pages = (SELECT COUNT(*) FROM pages WHERE book = ?) WHERE id = ?", book, book)) { p.executeUpdate(); }
        });
    }

    /** يحذف صفحة فتتقدم ما بعدها؛ عناوينها تنتقل إلى الصفحة التي تليها (أو التي قبلها إن كانت الأخيرة) */
    void deletePage(long book, int pno) {
        tx(() -> {
            long rid = -1;
            try (PreparedStatement p = prep(w, "SELECT id FROM pages WHERE book = ? AND pno = ?", book, pno); ResultSet rs = p.executeQuery()) { if (rs.next()) rid = rs.getLong(1); }
            if (rid < 0) return;
            int total = (int) count("SELECT COUNT(*) FROM pages WHERE book = ?", book);
            try (PreparedStatement p = prep(w, "DELETE FROM fts WHERE docid = ?", rid)) { p.executeUpdate(); }
            try (PreparedStatement p = prep(w, "DELETE FROM pages WHERE id = ?", rid)) { p.executeUpdate(); }
            boolean last = pno >= total - 1;
            for (String s : new String[]{"UPDATE pages SET pno = pno - 1 WHERE book = ? AND pno > ?", "UPDATE toc SET pno = pno - 1 WHERE book = ? AND pno > ?",
                    "UPDATE marks SET pno = pno - 1 WHERE book = ? AND pno > ?", "UPDATE notes SET pno = pno - 1 WHERE book = ? AND pno > ?"})
                try (PreparedStatement p = prep(w, s, book, pno)) { p.executeUpdate(); } catch (SQLException e) { if (!s.contains("notes")) throw e; }
            if (last && pno > 0) try (PreparedStatement p = prep(w, "UPDATE toc SET pno = ? WHERE book = ? AND pno = ?", pno - 1, book, pno)) { p.executeUpdate(); }
            try (PreparedStatement p = prep(w, "UPDATE books SET pages = (SELECT COUNT(*) FROM pages WHERE book = ?) WHERE id = ?", book, book)) { p.executeUpdate(); }
        });
    }

    /** الترقيم الآلي: أرقام الصفحات من الموضع from تصاعديًّا بدءًا من start (اختياريًّا الجزء) */
    void renumber(long book, int from, int to, int start, String part) {
        if (part == null) exec("UPDATE pages SET page = CAST(pno - ? + ? AS TEXT) WHERE book = ? AND pno >= ? AND pno <= ?", from, start, book, from, to);
        else exec("UPDATE pages SET page = CAST(pno - ? + ? AS TEXT), part = ? WHERE book = ? AND pno >= ? AND pno <= ?", from, start, part, book, from, to);
    }

    // ------------------------------------------------------------------ البحث
    /** {معرّف الصف، الكتاب، ترتيب الصفحة} */
    List<long[]> search(String ftsQuery, String bookFilter, int limit) {
        String sql = "SELECT p.id, p.book, p.pno FROM fts f CROSS JOIN pages p ON p.id = f.docid WHERE fts MATCH ?"
                + (bookFilter == null ? "" : " AND +p.book IN " + bookFilter) + " LIMIT " + limit;
        return list(sql, rs -> new long[]{rs.getLong(1), rs.getLong(2), rs.getInt(3)}, ftsQuery);
    }

    /** {الكتاب، ترتيب الصفحة، المستوى، العنوان، عنوان الكتاب} لكل عناوين الفهارس */
    List<Object[]> allTitles() {
        return list("SELECT t.book, t.pno, t.lvl, t.title, b.title, b.cat FROM toc t JOIN books b ON b.id = t.book ORDER BY t.book, t.ord",
                rs -> new Object[]{rs.getLong(1), rs.getInt(2), rs.getInt(3), nz(rs.getString(4)), nz(rs.getString(5)), rs.getLong(6)});
    }

    void addHistory(String q) { exec("INSERT OR REPLACE INTO history(q, at) VALUES(?, ?)", q, System.currentTimeMillis()); }

    List<String> history() { return list("SELECT q FROM history ORDER BY at DESC LIMIT 40", rs -> rs.getString(1)); }

    void clearHistory() { exec("DELETE FROM history"); }

    // ------------------------------------------------------------------ العلامات والتعليقات
    long addMark(long book, int pno, String note) {
        synchronized (w) {
            try { return insert("INSERT INTO marks(book, pno, note, created) VALUES(?,?,?,?)", book, pno, note, System.currentTimeMillis()); }
            catch (SQLException e) { throw new RuntimeException(e); }
        }
    }

    void deleteMark(long id) { exec("DELETE FROM marks WHERE id = ?", id); }

    /** {id, book, pno, note, عنوان الكتاب، created} */
    List<Object[]> marks() {
        return list("SELECT m.id, m.book, m.pno, m.note, b.title, m.created FROM marks m JOIN books b ON b.id = m.book ORDER BY m.created DESC",
                rs -> new Object[]{rs.getLong(1), rs.getLong(2), rs.getInt(3), nz(rs.getString(4)), nz(rs.getString(5)), rs.getLong(6)});
    }

    boolean isMarked(long book, int pno) { return count("SELECT COUNT(*) FROM marks WHERE book = ? AND pno = ?", book, pno) > 0; }

    long addNote(long book, int pno, String quote, String note, String color) {
        synchronized (w) {
            try { return insert("INSERT INTO notes(book, pno, quote, note, color, created) VALUES(?,?,?,?,?,?)", book, pno, quote, note, color, System.currentTimeMillis()); }
            catch (SQLException e) { throw new RuntimeException(e); }
        }
    }

    void deleteNote(long id) { exec("DELETE FROM notes WHERE id = ?", id); }

    /** {id, book, pno, quote, note, color, title, created} */
    List<Object[]> notes(long book) {
        return list("SELECT n.id, n.book, n.pno, n.quote, n.note, n.color, b.title, n.created FROM notes n JOIN books b ON b.id = n.book"
                        + (book >= 0 ? " WHERE n.book = " + book : "") + " ORDER BY n.created DESC",
                rs -> new Object[]{rs.getLong(1), rs.getLong(2), rs.getInt(3), nz(rs.getString(4)), nz(rs.getString(5)), nz(rs.getString(6)), nz(rs.getString(7)), rs.getLong(8)});
    }

    /** نسخة احتياطية متسقة من القاعدة كلها */
    void backup(File out) {
        synchronized (w) {
            try (Statement s = w.createStatement()) { s.execute("VACUUM INTO '" + out.getAbsolutePath().replace("'", "''") + "'"); }
            catch (SQLException e) { throw new RuntimeException(e); }
        }
    }

    /** يضم كتب مكتبة أخرى (من الهاتف أو نسخة احتياطية) إلى هذه المكتبة */
    int mergeFrom(File other, Progress pr) {
        int n = 0;
        try (Connection o = DriverManager.getConnection("jdbc:sqlite:" + other.getAbsolutePath())) {
            List<Object[]> bs = new ArrayList<>();
            try (Statement s = o.createStatement(); ResultSet rs = s.executeQuery("SELECT b.id, b.title, b.author, b.info, b.fmt, b.src, b.toc_kind, c.name FROM books b LEFT JOIN cats c ON c.id = b.cat")) {
                while (rs.next()) bs.add(new Object[]{rs.getLong(1), nz(rs.getString(2)), nz(rs.getString(3)), nz(rs.getString(4)), nz(rs.getString(5)), nz(rs.getString(6)), nz(rs.getString(7)), nz(rs.getString(8))});
            }
            for (Object[] x : bs) {
                Book b = new Book();
                b.title = (String) x[1]; b.author = (String) x[2]; b.info = (String) x[3]; b.format = (String) x[4]; b.source = (String) x[5];
                b.tocKind = ((String) x[6]).isEmpty() ? "original" : (String) x[6];
                if (count("SELECT COUNT(*) FROM books WHERE title = ? AND author = ? AND pages > 0", b.title, b.author) > 0) continue;
                try (PreparedStatement p = o.prepareStatement("SELECT part, page, body, foot FROM pages WHERE book = ? ORDER BY pno")) {
                    p.setLong(1, (Long) x[0]);
                    try (ResultSet rs = p.executeQuery()) { while (rs.next()) b.addPage(rs.getString(1), rs.getString(2), nz(rs.getString(3)), nz(rs.getString(4))); }
                }
                try (PreparedStatement p = o.prepareStatement("SELECT pno, lvl, title FROM toc WHERE book = ? ORDER BY ord")) {
                    p.setLong(1, (Long) x[0]);
                    try (ResultSet rs = p.executeQuery()) { while (rs.next()) b.toc.add(new Book.Toc(rs.getInt(1), rs.getInt(2), rs.getString(3))); }
                }
                String cn = (String) x[7];
                long cat = cn.isEmpty() ? pendingCat() : catByName(cn);
                if (cat < 0) cat = addCat(cn);
                insertBook(b, cat, null);
                n++;
                if (pr != null) pr.step("ضم الكتب: " + n + " من " + bs.size() + " — " + b.title);
            }
        } catch (SQLException e) { throw new RuntimeException(e); }
        return n;
    }
}
