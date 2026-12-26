package com.maktabati.app;

import org.apache.lucene.analysis.standard.StandardAnalyzer;
import org.apache.lucene.document.Document;
import org.apache.lucene.document.Field;
import org.apache.lucene.document.NumericDocValuesField;
import org.apache.lucene.document.StoredField;
import org.apache.lucene.document.StringField;
import org.apache.lucene.document.TextField;
import org.apache.lucene.index.IndexWriter;
import org.apache.lucene.index.IndexWriterConfig;
import org.apache.lucene.store.FSDirectory;

import java.io.File;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.Statement;

/**
 * للاختبار فقط: يصنع قاعدة صغيرة على هيئة الشاملة 4 (master.db، book/NNN/&lt;رقم&gt;.db، store/page وtitle وbook)
 * بنصوص مصطنعة، ليُجرَّب عليها قارئ DeskSh في التكامل المستمر.
 */
public final class DeskShFixture {
    private DeskShFixture() { }

    public static void main(String[] a) throws Exception {
        File db = new File(a[0], "database");
        //noinspection ResultOfMethodCallIgnored
        new File(db, "book/001").mkdirs();
        try (Connection c = DriverManager.getConnection("jdbc:sqlite:" + new File(db, "master.db")); Statement s = c.createStatement()) {
            s.executeUpdate("CREATE TABLE category (category_id INTEGER PRIMARY KEY, category_name TEXT, category_order INTEGER)");
            s.executeUpdate("CREATE TABLE author (author_id INTEGER PRIMARY KEY, author_name TEXT, death_number INTEGER, death_text TEXT, alpha INTEGER)");
            s.executeUpdate("CREATE TABLE book (book_id INTEGER PRIMARY KEY, book_name TEXT, book_category INTEGER, book_type INTEGER, book_date INTEGER, authors TEXT, main_author INTEGER, printed INTEGER, group_id INTEGER, hidden INTEGER, major_ondisk INTEGER)");
            s.executeUpdate("INSERT INTO category VALUES (1,'العقيدة',1),(2,'كتب الأدب',2)");
            s.executeUpdate("INSERT INTO author VALUES (7,'مؤلف الاختبار',505,'505',1)");
            s.executeUpdate("INSERT INTO book VALUES (1001,'كتاب اختبار الشاملة الرابعة',2,1,505,'7',7,1,0,0,1)");
            s.executeUpdate("INSERT INTO book VALUES (2001,'كتاب ثان بلا ملف',1,1,505,'7',7,1,0,0,1)");
        }
        try (Connection c = DriverManager.getConnection("jdbc:sqlite:" + new File(db, "book/001/1001.db")); Statement s = c.createStatement()) {
            s.executeUpdate("CREATE TABLE page (id INTEGER PRIMARY KEY, part TEXT, page INTEGER, number INTEGER, services TEXT)");
            s.executeUpdate("CREATE TABLE title (id INTEGER PRIMARY KEY, page INTEGER, parent INTEGER)");
            for (int i = 1; i <= 6; i++) s.executeUpdate("INSERT INTO page VALUES (" + i + ",'1'," + (i + 2) + ",NULL,NULL)");
            s.executeUpdate("INSERT INTO title VALUES (1,1,0),(2,3,1),(3,5,1)");
        }
        String[] bodies = {
            "بسم الله الرحمن الرحيم، مقدمة كتاب الاختبار.",
            "قال المصنف: طَلَبُ العِلْمِ فريضة على كل مسلم (1).",
            "باب فضل العلم وأهله، وفيه علامة-الشاملة-الرابعة.",
            "فصل في آداب طالب العلم.",
            "باب الأدب مع الشيوخ.",
            "خاتمة الكتاب والحمد لله رب العالمين."};
        try (IndexWriter w = new IndexWriter(FSDirectory.open(new File(db, "store/page").toPath()), new IndexWriterConfig(new StandardAnalyzer()))) {
            for (int i = 1; i <= 6; i++) {
                Document d = new Document();
                d.add(new StringField("book_key", "1001", Field.Store.NO));
                d.add(new NumericDocValuesField("book", 1001));
                d.add(new NumericDocValuesField("page", i));
                d.add(new StringField("id", "1001-" + i, Field.Store.YES));
                d.add(new TextField("body", bodies[i - 1], Field.Store.YES));
                d.add(new TextField("n_body", DeskSh.norm4(bodies[i - 1]), Field.Store.NO));
                if (i == 2) d.add(new TextField("foot", "(1) حديث مشهور، حاشية الاختبار.", Field.Store.YES));
                w.addDocument(d);
            }
        }
        String[] tits = {"المقدمة", "باب فضل العلم", "باب الأدب"};
        try (IndexWriter w = new IndexWriter(FSDirectory.open(new File(db, "store/title").toPath()), new IndexWriterConfig(new StandardAnalyzer()))) {
            for (int i = 1; i <= 3; i++) {
                Document d = new Document();
                d.add(new StringField("book_key", "1001", Field.Store.NO));
                d.add(new NumericDocValuesField("book", 1001));
                d.add(new StringField("id", "1001-" + i, Field.Store.YES));
                d.add(new TextField("body", tits[i - 1], Field.Store.YES));
                w.addDocument(d);
            }
        }
        try (IndexWriter w = new IndexWriter(FSDirectory.open(new File(db, "store/book").toPath()), new IndexWriterConfig(new StandardAnalyzer()))) {
            Document d = new Document();
            d.add(new StringField("id", "1001", Field.Store.YES));
            d.add(new StoredField("betaka", "الكتاب: كتاب اختبار الشاملة الرابعة\nالمؤلف: مؤلف الاختبار\nبطاقة من فهرس الكتب"));
            w.addDocument(d);
        }
        System.out.println("FIXTURE " + db);
    }
}
