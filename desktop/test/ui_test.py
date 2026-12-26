# اختبار نسخة ويندوز: يستورد كتبًا تجريبية عبر الواجهة البرمجية، ثم يجرب الواجهة في متصفح حقيقي ويلتقط الصور
import json, os, sys, time, urllib.request, urllib.parse
from playwright.sync_api import sync_playwright

BASE = os.environ.get("BASE", "http://127.0.0.1:47813")
OUT = sys.argv[1] if len(sys.argv) > 1 else "screens/desktop"
os.makedirs(OUT, exist_ok=True)
errors = []

def api(p, body=None, raw=False):
    data = None if body is None else json.dumps(body).encode()
    req = urllib.request.Request(BASE + "/api/" + p, data=data, headers={"Content-Type": "application/json"} if data else {})
    with urllib.request.urlopen(req, timeout=180) as r:
        b = r.read()
        return b if raw else json.loads(b.decode())

def upload(path):
    name = os.path.basename(path)
    req = urllib.request.Request(BASE + "/api/import/upload?name=" + urllib.parse.quote(name) + "&cat=-1", data=open(path, "rb").read(), method="POST")
    with urllib.request.urlopen(req, timeout=60) as r:
        return json.loads(r.read().decode())

def wait_jobs(limit=240):
    t0 = time.time()
    while time.time() - t0 < limit:
        js = api("jobs")
        if not any(j["running"] for j in js):
            return js
        time.sleep(1.5)
    return api("jobs")

def check(cond, msg):
    print(("OK   " if cond else "FAIL ") + msg)
    if not cond:
        errors.append(msg)

# ---------------------------------------------------------------- الاستيراد
td = os.environ.get("TESTDATA", "testdata")
for f in ["sample.bok", "sample.epub", "sample.docx", "sample_shamela4.html", "sample.txt", "mixed.zip", "stress_1500ch.epub"]:
    p = os.path.join(td, f)
    if os.path.exists(p):
        print("upload", f, upload(p))
jobs = wait_jobs()
for j in jobs:
    for it in j["items"]:
        print("IMPORT", it.get("file"), "->", [(b["title"], b["pages"], b["toc"], b["tocKind"]) for b in it.get("books", [])], it.get("error", ""))
st = api("state")
check(st["books"] >= 5, "imported books: %d" % st["books"])
books = api("books")
bok = next((b for b in books if b["fmt"] == "bok"), books[0])

# ---------------------------------------------------------------- البحث والقراءة والتصدير
r = api("search?q=" + urllib.parse.quote("العلم"))
check(r["hits"] > 0, "search hits for العلم: %d in %d books" % (r["hits"], r["books"]))
r2 = api("search?q=" + urllib.parse.quote("قال") + "&mode=exact")
print("exact قال:", r2["hits"])
bk = api("book?id=%d" % bok["id"])
check(bk["pages"] > 0 and len(bk["tocList"]) > 0, "book %s pages=%d toc=%d parts=%d" % (bk["title"], bk["pages"], len(bk["tocList"]), len(bk["parts"])))
pg = api("page?book=%d&pno=1" % bok["id"])
check(len(pg["body"]) > 10, "page body length %d foot %d" % (len(pg["body"]), len(pg["foot"])))
for fmt in ["epub", "doc", "html", "txt"]:
    b = api("export?book=%d&fmt=%s" % (bok["id"], fmt), raw=True)
    check(len(b) > 500, "export %s: %d bytes" % (fmt, len(b)))
api("mark/add", {"book": bok["id"], "pno": 1, "note": "علامة تجريبية"})
api("note/add", {"book": bok["id"], "pno": 1, "quote": "نص مظلل", "note": "تعليق تجريبي", "color": "#F5D76E"})
check(len(api("marks")) == 1 and len(api("notes")) == 1, "marks and notes")
bk2 = api("backup", {})
check(bk2.get("size", 0) > 1000, "backup " + bk2.get("path", ""))

# ---------------------------------------------------------------- المصادر عبر الوسيط
try:
    g = json.loads(api("proxy?url=" + urllib.parse.quote("https://api.goldenshamela.com/api/guest/book?filter%5Bbookname%5D=" + urllib.parse.quote("رياض الصالحين")), raw=True).decode())
    data = g["data"] if isinstance(g["data"], list) else g["data"]["data"]
    check(len(data) > 0, "golden shamela search: %d" % len(data))
    one = json.loads(api("proxy?url=" + urllib.parse.quote("https://api.goldenshamela.com/api/guest/book/%d" % data[0]["bookid"]), raw=True).decode())["data"]
    j = api("import/url", {"url": one["fileurl"].replace("com//storage", "com/storage"), "ext": "epub", "title": one["bookname"], "src": "goldenshamela:%d" % one["bookid"], "catName": "كتب السنة وشروحها"})
    wj = wait_jobs(180)
    gj = next(x for x in wj if x["id"] == j["job"])
    print("GOLDEN IMPORT", gj["items"])
    check(any(it.get("books") for it in gj["items"]), "golden shamela EPUB imported")
except Exception as e:
    check(False, "golden shamela: %s" % e)
try:
    h = api("proxy?url=" + urllib.parse.quote("https://www.safahat.org/contributors/%D8%B9/"), raw=True).decode()
    check("/contributors/" in h, "safahat authors letter page")
except Exception as e:
    check(False, "safahat: %s" % e)
try:
    r = api("mcp", {"url": "https://aljam3.com/mcp", "tool": "list_books", "args": {"q": "الأم", "per_page": 5}})
    check(len(r.get("books", [])) > 0, "aljam3 list_books")
except Exception as e:
    check(False, "aljam3: %s" % e)

# ---------------------------------------------------------------- 2026.12.17: الشاملة القديمة، الإصلاح، تراث، البحث الذكي
try:
    two = [b["id"] for b in books[:2]]
    r = api("x/bok", {"books": [bok["id"]], "combine": False, "foot": "keep", "toc": True})
    f = r["files"][0]
    check(10000 < os.path.getsize(f["path"]) < 1500000 and f["pages"] > 0, "bok export single (compact, %d bytes):" % os.path.getsize(f["path"]) + " %s pages=%d toc=%d id=%d" % (os.path.basename(f["path"]), f["pages"], f["toc"], f["bkid"]))
    r = api("x/bok", {"books": two, "combine": True, "title": "مجموعة اختبار", "foot": "none", "toc": True})
    f2 = r["files"][0]
    check(f2["toc"] >= 2, "bok combined: pages=%d toc=%d" % (f2["pages"], f2["toc"]))
    # إعادة استيراده: يثبت أن الملف يُقرأ كما تقرؤه الشاملة
    import shutil
    shutil.copy(f2["path"], "/tmp/combined_test.bok")
    print("reimport", upload("/tmp/combined_test.bok"))
    wj = wait_jobs(120)
    re_ = [b for j in wj for it in j["items"] for b in it.get("books", []) if "مجموعة اختبار" in b["title"]]
    check(bool(re_) and re_[0]["pages"] == f2["pages"], "bok combined re-imported: %s" % (re_[:1],))
except Exception as e:
    check(False, "bok export: %s" % e)
try:
    r = api("x/fix/preview", {"book": bok["id"], "ops": {"foot": "move", "clean": True, "refs": False, "spell": True, "headers": False}})
    check(r["pages"] > 0, "fix preview: changed=%d notes=%d spell=%d" % (r["changed"], r["notes"], r.get("spellCount", 0)))
    r = api("x/fix/page", {"op": "move", "body": "نص المتن (1) هنا\n(1) هذه حاشية.\nتتمة المتن", "foot": ""})
    print("fix page move:", r)
except Exception as e:
    check(False, "fix: %s" % e)
try:
    a = api("x/turath/authors?q=" + urllib.parse.quote("ابن رشد"))
    check(len(a) >= 2, "turath authors ابن رشد: %s" % [x["line"] for x in a[:4]])
    bs = api("x/turath/books?author=%d" % a[0]["id"])
    check(len(bs) > 0, "turath books of author: %d" % len(bs))
except Exception as e:
    check(False, "turath meta: %s" % e)
r = api("search?q=" + urllib.parse.quote("طلب العلم") + "&mode=smart")
check(r["hits"] > 0, "smart search: %d hits, first book best=%s" % (r["hits"], r["groups"][0].get("best") if r["groups"] else None))
try:
    x = api("x/xpage?src=tr&book=1681&page=1")
    check(len(x["body"]) > 20, "turath page read: %s" % x["loc"])
except Exception as e:
    check(False, "xpage: %s" % e)

# ---------------------------------------------------------------- 2026.12.18: الفقرات، الآيات، القراءة الصوتية، أدوات العربية، الذهبية وصفحات
try:
    broken = "قال الشيخ رحمه الله في هذا\nالباب كلامًا\nحسنًا\nو\nالمسألة الأولى في الصلاة وهي أن العبد\nيستحضر\n.\nثم قال (1) إن الواجب على المسلم أن يتعلم.\n(1) هذه حاشية متداخلة.\nوأما النية فمحلها القلب ■ ولا يشرع التلفظ بها   عند المحققين ."
    r = api("x/fix/page", {"op": "all", "body": broken, "foot": ""})
    print("fix all:", r["body"], "| foot:", r["foot"], "| stats:", r["stats"])
    check(r["stats"]["joined"] >= 3 and r["stats"]["stray"] >= 1 and r["stats"]["notes"] >= 1 and "(1) هذه حاشية" in r["foot"], "fix page all: joined/stray/notes")
    q = api("x/quran/scan", {"text": "قال تعالى: ﴿إنا أعطيناك الكوثر﴾ وقوله لا إله إلا هو الحي القيوم لا تأخذه سنة ولا نوم", "opts": {"unmarked": True}})
    check(len(q["items"]) == 2 and q["unmarked"] == 1, "quran scan: %d items" % len(q["items"]))
    qa = api("x/quran/apply", {"text": "قال تعالى: ﴿إنا أعطيناك الكوثر﴾ وقوله لا إله إلا هو الحي القيوم لا تأخذه سنة ولا نوم", "opts": {"tashkeel": True, "brackets": True, "ref": True, "unmarked": True}})
    print("quran apply:", qa["text"])
    check("أَعْطَيْنَاكَ" in qa["text"] and "[البقرة: 255]" in qa["text"], "quran apply with tashkeel and refs")
    tt = api("x/tts", {"text": "قال عند [00:03:24] كذا والرابط https://x.com/a?b=1 والكود R13 15 14 XML 13."})
    print("tts:", tt["text"])
    check("الدقيقة الثالثة" in tt["text"] and "http" not in tt["text"] and "XML" not in tt["text"], "tts normalization")
    fp = api("x/fix/preview", {"book": bok["id"], "ops": {"reflow": True, "stray": True, "punct": True, "clean": True, "foot": "move", "quran": {"on": True}}})
    print("fix preview stats:", fp["stats"])
    check("joined" in fp["stats"], "fix preview returns stats")
    os.makedirs("/tmp/arabi", exist_ok=True)
    open("/tmp/arabi/كتاب من أدوات العربية.txt", "w").write("مقدمة الكتاب\n\nقال المؤلف رحمه الله في هذا\nالباب كلامًا\nحسنًا (1).\n(1) حاشية.\n")
    os.utime("/tmp/arabi/كتاب من أدوات العربية.txt", (time.time() - 60, time.time() - 60))
    st = api("x/arabi/set", {"dir": "/tmp/arabi", "watch": False})
    check(len(st["new"]) == 1, "arabi tools sees new file: %s" % [f["name"] for f in st["new"]])
    js = api("x/arabi/scan", {})
    wj = wait_jobs(60)
    ab = [b for j in wj for it in j["items"] for b in it.get("books", []) if "أدوات العربية" in b["title"]]
    check(bool(ab), "arabi tools imported: %s" % ab[:1])
    cats = api("cats")
    check(any("أدوات العربية" in c["name"] for c in cats), "arabi tools category created")
    # كتاب محوَّل من صور بصيغة JSON (بيانات الصفحات): كلمات قافزة وأرقام صفحات وأسطر مكسورة
    import json as _json
    para = "والعلم نور يهدي به الله عز وجل من يشاء من عباده، ومن طلبه لوجه الله عز وجل بلغ مراده بإذن الله عز وجل. "
    pages = [{"page": 1, "content": "1\nالجزء الأول:\nمقدمات في العلم\n" + para * 3 + "\n1"}]
    pages.append({"page": 2, "content": "2\nالمحور الأول:\nفضل العلم\n" + para * 2 + "\nومن ترك العلم انقطع عن\nعز وجل، وخسر خسرانا مبينا.\nالله\n2"})
    pages.append({"page": 3, "content": "3\nالمحور الثاني\nآداب طالب العلم وأخلاقه\nينبغي لطالب العلم أن يكون صادقا في طلبه، مخلصا\nفي نيته، متواضعا لمعلمه، حريصا على وقته،\nلا يضيعه في ما لا ينفعه.\n6\n" + para * 2 + "\n3"})
    for i in range(4, 9):
        pages.append({"page": i, "content": "%d\n" % i + para * 3 + "\n%d" % i})
    open("/tmp/arabi/كتاب محول من صور.json", "w").write(_json.dumps(pages, ensure_ascii=False))
    os.utime("/tmp/arabi/كتاب محول من صور.json", (time.time() - 60, time.time() - 60))
    api("x/arabi/set", {"dir": "/tmp/arabi", "watch": False})
    api("x/arabi/scan", {})
    wj = wait_jobs(60)
    ob = [b for j in wj for it in j["items"] for b in it.get("books", []) if "محول من صور" in b["title"]]
    check(bool(ob), "ocr json imported: %s" % ob[:1])
    if ob:
        obk = api("book?id=%d" % ob[0]["id"])
        tt = [t[2] for t in obk["tocList"]]
        print("ocr json toc:", tt)
        check(any("المحور الأول: فضل العلم" in t for t in tt) and any("المحور الثاني: آداب طالب العلم" in t for t in tt), "ocr json toc built from headings")
        p2 = api("page?book=%d&pno=1" % ob[0]["id"])["body"]
        print("ocr json page 2:", p2[-160:])
        check("انقطع عن الله عز وجل" in p2 and not p2.strip().endswith("2"), "ocr json: jumping word returned to its place, page numbers removed")
        p3 = api("page?book=%d&pno=2" % ob[0]["id"])["body"]
        check("صادقا في طلبه، مخلصا في نيته، متواضعا لمعلمه" in p3 and "\n6\n" not in p3, "ocr json: broken lines joined into a paragraph, stray digits removed")
except Exception as e:
    import traceback; traceback.print_exc()
    check(False, "2026.12.18 features: %s" % e)
try:
    ha = api("x/hw/authors?q=" + urllib.parse.quote("توفيق الحكيم"))
    check(any("توفيق الحكيم" in a["name"] for a in ha), "safahat authors: %s" % [a["name"] for a in ha[:3]])
    aid = [a for a in ha if "توفيق الحكيم" in a["name"]][0]["id"]
    hi = api("x/hw/inauthor?id=%s&q=%s" % (aid, urllib.parse.quote("الحرية")))
    check(len(hi["hits"]) > 0, "safahat content inside author's books: %d hits in %d books" % (len(hi["hits"]), hi["books"]))
except Exception as e:
    check(False, "safahat: %s" % e)
for gu in ["https://api.goldenshamela.com/api/guest/book?page=1&filter%5Bauthor.authorname%5D=" + urllib.parse.quote("سيد قطب"), "https://api.goldenshamela.com/api/guest/book?page=2&filter%5Bauthor.authorname%5D=" + urllib.parse.quote("سيد قطب")]:
    try:
        raw = urllib.request.urlopen(BASE + "/api/proxy?url=" + urllib.parse.quote(gu, safe=""), timeout=60).read()
        print("GS PROXY OK", gu[-40:], len(raw), raw[:120])
    except Exception as e:
        print("GS PROXY FAIL", gu[-40:], e, getattr(e, "read", lambda: b"")()[:300])
try:
    gs = api("x/gs/search", {"books": [{"id": "2504", "title": "التصوير الفني في القرآن"}], "q": "القصة في القرآن"})
    check(len(gs["hits"]) > 0, "golden real content search: %d hits, errors=%s" % (len(gs["hits"]), gs["errors"]))
    xp = api("x/xpage?src=gsx&book=2504&page=%d" % gs["hits"][0]["pno"])
    check(len(xp["body"]) > 50, "golden page read: %s" % xp["loc"])
except Exception as e:
    check(False, "golden content: %s" % e)

# ---------------------------------------------------------------- التحقيق
cl = api("tq/extract", {"text": "قال الله تعالى: ﴿إِنَّا أَعْطَيْنَاكَ الْكَوْثَرَ﴾ وقال النبي صلى الله عليه وسلم: «إنما الأعمال بالنيات»."})
print("claims", cl)
check(len(cl["claims"]) >= 2, "tahqiq extract")
tq = api("tq/start", {"claims": cl["claims"], "servers": ["quran", "local", "aljam3", "islamic"], "ai": False, "len": 1})
for _ in range(60):
    s = api("tq/status?id=%d" % tq["id"])
    if not s["running"]:
        break
    time.sleep(2)
print("TQ verdicts", [(x["text"][:30], x["verdict"], len(x["hits"])) for x in s["results"]])
check(any(x["verdict"] == 2 for x in s["results"]), "tahqiq found a verbatim match")

# ---------------------------------------------------------------- الواجهة في متصفح حقيقي
with sync_playwright() as p:
    br = p.chromium.launch()
    page = br.new_page(viewport={"width": 1440, "height": 900}, locale="ar")
    page.on("pageerror", lambda e: errors.append("JS: " + str(e)))
    page.on("console", lambda m: print("console:", m.type, m.text) if m.type in ("error", "warning") else None)
    def shot(n, wait=900):
        page.wait_for_timeout(wait)
        page.screenshot(path=os.path.join(OUT, n + ".png"))
    page.goto(BASE + "/")
    shot("d01-home", 2500)
    page.click("#side .ni[data-k=library]")
    shot("d02-library", 1500)
    page.click(".seg#lv > div[data-v=table]")
    shot("d03-library-table", 1000)
    page.click(".seg#lv > div[data-v=grid]")
    page.fill("#gq", "العلم")
    page.press("#gq", "Enter")
    shot("d04-search", 2500)
    page.locator(".view.on #skind > div[data-k=titles]").click()
    shot("d04b-search-titles", 2000)
    page.locator(".view.on #skind > div[data-k=text]").click()
    page.wait_for_timeout(2000)
    page.click(".res >> nth=0")
    shot("d05-reader-hit", 2000)
    page.keyboard.press("ArrowLeft")
    shot("d06-reader-next", 1200)
    page.click(".rtabs > div[data-s=find]")
    page.fill("#bf", "الله")
    page.press("#bf", "Enter")
    shot("d07-reader-find", 2000)
    page.click(".rtabs > div[data-s=toc]")
    page.click(".rbar [data-a=split]")
    page.wait_for_timeout(800)
    page.click("#pl .cat >> nth=1")
    shot("d08-split", 2500)
    page.click("#side .ni[data-k=settings]")
    shot("d09-settings", 1500)
    page.click("#sth .tile >> nth=2")
    page.click("#side .ni[data-k=home]")
    shot("d10-home-andalusi", 1500)
    page.click("#side .ni[data-k=settings]")
    page.click("#sth .tile >> nth=5")
    page.click("#tabs .tab >> nth=1")
    shot("d11-night-reader", 1500)
    page.click("#side .ni[data-k=settings]")
    page.click("#sth .tile >> nth=0")
    page.click("#side .ni[data-k=sources]")
    shot("d12-sources", 1200)
    try:
        page.click(".src .card >> nth=1")
        page.locator(".view.on #gsm > div[data-m='1']").click()
        page.locator(".view.on #gsq").fill("النووي")
        page.locator(".view.on #gsg").click()
        shot("d13-golden-author", 6000)
        page.locator(".view.on .list .li >> nth=0").click(timeout=15000)
        shot("d14-golden-book", 4000)
        page.keyboard.press("Escape")
    except Exception as e:
        print("FAIL golden UI (site down?):", e)
    page.click("#side .ni[data-k=sources]")
    page.locator(".src .card", has_text="صفحات (مؤسسة هنداوي)").click()
    page.locator(".view.on #ft > div[data-t=authors]").click()
    shot("d15-safahat-authors", 6000)
    page.click("#side .ni[data-k=sources]")
    page.locator(".src .card", has_text="الجامع").first.click()
    shot("d16-aljam3", 6000)
    page.click("#side .ni[data-k=sources]")
    page.locator(".src .card", has_text="أرشيف الإنترنت").click()
    page.locator(".view.on #iq").fill("صحيح البخاري")
    page.locator(".view.on #ig").click()
    shot("d17-archive", 7000)
    page.click("#side .ni[data-k=tahqiq]")
    page.fill("#tt", "قال الله تعالى: ﴿إِنَّا أَعْطَيْنَاكَ الْكَوْثَرَ﴾ وقال النبي صلى الله عليه وسلم: «إنما الأعمال بالنيات» وقال ابن تيمية: «العلم ما قام عليه الدليل».")
    shot("d18-tahqiq", 800)
    page.click("#tx")
    shot("d19-tahqiq-claims", 2500)
    page.click("#tgo")
    shot("d20-tahqiq-results", 30000)
    page.click("#side .ni[data-k=mark]")
    shot("d21-marks", 1500)
    page.click("#side .ni[data-k=ai]")
    shot("d22-ask", 1200)
    page.click("#side .ni[data-k=jobs]")
    shot("d23-jobs", 1200)
    page.click("#tImport")
    shot("d24-import-dialog", 800)
    page.keyboard.press("Escape")
    page.goto(BASE + "/#book:%d:2" % bok["id"])
    shot("d26-hash-open-book", 2500)
    # البطاقات: الأقسام لا تتراكم
    for k in ["home", "library", "search", "sources", "tahqiq", "settings", "xsearch"]:
        page.click("#side .ni[data-k=%s]" % k); page.wait_for_timeout(300)
    secs = page.locator("#tabs .tab.sec").count()
    check(secs == 1, "sections share one tab: %d section tabs" % secs)
    shot("d27-tabs", 600)
    page.locator("#tabs .tab:not(.sec)").first.click(button="right")
    shot("d28-tab-menu", 600)
    page.keyboard.press("Escape")
    # البحث الخارجي
    page.click("#side .ni[data-k=xsearch]")
    page.locator(".view.on #xq").fill("إنما الأعمال بالنيات")
    page.locator(".view.on #xgo").click()
    shot("d29-xs-shamela", 9000)
    page.locator(".view.on .chip", has_text="الشاملة الذهبية").click()
    page.locator(".view.on #xmode > div[data-m=authors]").click()
    page.locator(".view.on #xq").fill("ابن رشد")
    page.locator(".view.on #xgo").click()
    shot("d30-xs-golden-authors", 8000)
    page.locator(".view.on .chip", has_text="تراث").click()
    page.locator(".view.on #xmode > div[data-m=content]").click()
    page.locator(".view.on #xq").fill("طلب العلم فريضة")
    page.locator(".view.on #xgo").click()
    shot("d31-xs-turath", 9000)
    page.locator(".view.on #xl .li >> nth=0").click()
    shot("d32-xpage", 5000)
    page.click("#side .ni[data-k=xsearch]")
    page.locator(".view.on .chip", has_text="صفحات").click()
    page.locator(".view.on #xq").fill("الحرية")
    page.locator(".view.on #xgo").click()
    shot("d33-xs-safahat", 9000)
    page.locator(".view.on .chip", has_text="أرشيف الإنترنت").click()
    page.locator(".view.on #xq").fill("طلب العلم")
    page.locator(".view.on #xgo").click()
    shot("d34-xs-archive", 10000)
    # الذهبية: بحث حقيقي في المضمون بعد اختيار المؤلف، وصفحات بالمؤلف
    page.click("#side .ni[data-k=xsearch]")
    page.locator(".view.on .chip", has_text="الشاملة الذهبية").click()
    page.locator(".view.on #xmode > div[data-m=content]").click()
    page.locator(".view.on #xq").fill("القصة")
    page.locator(".view.on #xgo").click()
    shot("d40-gs-content-noscope", 3000)
    page.evaluate("""() => { const t = xTab(); t.data.f = { author: { name: 'سيد قطب', gs: 'سيد قطب' } }; t.data.q = 'القصة في القرآن'; renderXSearch(t); }""")
    shot("d41-gs-content-author", 40000)
    page.locator(".view.on .chip", has_text="صفحات").click()
    page.locator(".view.on #xmode > div[data-m=authors]").click()
    page.locator(".view.on #xq").fill("توفيق الحكيم")
    page.locator(".view.on #xgo").click()
    shot("d42-safahat-authors", 8000)
    page.locator(".view.on .chip", has_text="تراث").click()
    page.locator(".view.on #xmode > div[data-m=authors]").click()
    shot("d43-turath-authors-modern", 6000)
    # التصدير والإصلاح والإعدادات
    page.click("#side .ni[data-k=library]")
    page.wait_for_timeout(1200)
    page.locator(".bk >> nth=0").click(button="right")
    page.locator(".menu >> text=تصدير…").click()
    shot("d35-export", 900)
    page.keyboard.press("Escape")
    page.locator(".bk >> nth=0").click(button="right")
    page.locator(".menu >> text=إصلاح الكتاب").click()
    page.locator("#fxp").click()
    shot("d36-fix-preview", 4000)
    page.locator("#fxo").scroll_into_view_if_needed(timeout=5000)
    shot("d36b-fix-stats", 500)
    page.keyboard.press("Escape")
    page.click("#side .ni[data-k=settings]")
    page.locator(".view.on #lcs > div[data-v=classic]").click()
    page.locator(".view.on #lsh > div[data-v=shelf]").click()
    page.locator(".view.on #slook").scroll_into_view_if_needed()
    shot("d37-look-settings", 900)
    page.click("#side .ni[data-k=library]")
    shot("d38-shelf-classic", 1500)
    page.click("#side .ni[data-k=sources]")
    page.locator(".src .card", has_text="التعرف الضوئي").click()
    shot("d39-ocr", 1200)
    page.keyboard.press("Escape")
    page.locator(".src .card", has_text="أدوات العربية").click()
    shot("d44-arabi", 1500)
    page.keyboard.press("Escape")
    page.set_viewport_size({"width": 1100, "height": 760})
    page.click("#side .ni[data-k=library]")
    shot("d25-small-window", 1500)
    br.close()

print("ERRORS:", errors if errors else "NONE")
open(os.path.join(OUT, "result.txt"), "w").write("\n".join(errors) if errors else "ALL OK")
