# اختبار «الشاملة المتجددة»: الواجهة (لقطات) والمكتبات الخارجية (الشاملة 4 المصطنعة، ومكتبة 3.65) والتصدير
import json, os, sys, time, urllib.request, urllib.parse

OUT = sys.argv[1] if len(sys.argv) > 1 else "screens/desktop"
BASE = "http://127.0.0.1:47823"
S4 = os.environ.get("S4FX", "/tmp/s4fx")
S3 = os.environ.get("S3FX", "/tmp/s3fx")
os.makedirs(OUT, exist_ok=True)
log = open(os.path.join(OUT, "sh.txt"), "w", encoding="utf-8")


def p(*a):
    s = " ".join(str(x) for x in a)
    print(s)
    log.write(s + "\n")
    log.flush()


def get(path):
    with urllib.request.urlopen(BASE + "/api/" + path, timeout=120) as r:
        return json.loads(r.read().decode("utf-8"))


def post(path, body):
    req = urllib.request.Request(BASE + "/api/" + path, data=json.dumps(body).encode("utf-8"), headers={"Content-Type": "application/json; charset=utf-8"})
    try:
        with urllib.request.urlopen(req, timeout=300) as r:
            return json.loads(r.read().decode("utf-8"))
    except urllib.error.HTTPError as e:
        return {"error": e.read().decode("utf-8", "replace")}


def q(**k):
    return urllib.parse.urlencode(k)


ok_all = True


def check(name, cond, extra=""):
    global ok_all
    ok_all = ok_all and bool(cond)
    p(("OK   " if cond else "FAIL ") + name, extra)


p("PING", get("ping"))
st = post("sh/path/set", {"kind": "s4", "path": S4})
check("s4 connected", st["s4"].get("ok"), st["s4"])
st = post("sh/path/set", {"kind": "s3", "path": S3})
check("s3 connected", st["s3"].get("ok"), st["s3"])
c4 = get("sh/check?" + q(src="s4"))
p("CHECK S4", json.dumps(c4, ensure_ascii=False)[:1500])
check("s4 sample has text", c4.get("sample", {}).get("withText", 0) >= 5)
cats = get("sh/cats?" + q(src="s4"))
check("s4 cats", len(cats) == 2, cats)
bk = get("sh/book?" + q(src="s4", id=1001))
check("s4 book pages/toc", bk["pages"] == 6 and len(bk["tocList"]) == 3, (bk["pages"], bk["tocList"], bk["labels"][:3], bk["info"][:80]))
pg = get("sh/page?" + q(src="s4", id=1001, pno=1))
check("s4 page body+foot", "طَلَبُ" in pg["body"] and "حاشية" in pg["foot"], pg)
sr = get("sh/search?" + q(src="s4", q="طلب العلم"))
check("s4 search", sr["hits"] >= 1, json.dumps(sr, ensure_ascii=False)[:400])
sr2 = get("sh/search?" + q(q="علامة الشاملة", mode="exact"))
check("s4 phrase search", sr2["hits"] >= 1, sr2["hits"])
sr3 = get("sh/search?" + q(q="فضل العلم", field="titles"))
check("s4 titles search", sr3["hits"] >= 1, sr3["hits"])
fi = get("sh/findin?" + q(src="s4", id=1001, q="الشيوخ"))
check("findin", fi["hits"] == 1, fi["hits"])
c3 = get("sh/check?" + q(src="s3"))
p("CHECK S3", json.dumps(c3, ensure_ascii=False)[:800])
check("s3 sample", c3.get("ok") and c3.get("sample", {}).get("pages", 0) > 0)
for fmt in ["bok", "epub", "docx", "txt", "html", "doc"]:
    r = post("sh/export", {"src": "s4", "id": 1001, "fmt": fmt, "tash": fmt != "txt", "foot": fmt != "html"})
    f = r.get("files", [{}])[0]
    check("export " + fmt, f.get("size", 0) > 0, (f.get("name"), f.get("size"), r.get("error", "")))
    if fmt == "txt":
        t = open(f["path"], encoding="utf-8").read()
        check("export txt without tashkeel", "طلب العلم" in t and "طَلَبُ" not in t)
    if fmt == "html":
        t = open(f["path"], encoding="utf-8").read()
        check("export html without footnotes", "حاشية الاختبار" not in t)
# الاستيراد إلى مكتبة البرنامج
imp = post("sh/import", {"src": "s4", "ids": [1001], "cat": -1})
for i in range(60):
    j = [x for x in get("jobs") if x["id"] == imp["job"]]
    if j and not j[0]["running"]:
        p("IMPORT S4", j[0]["items"])
        break
    time.sleep(1)
books = get("books?cat=-1")
check("imported into own library", any("الشاملة الرابعة" in b["title"] for b in books), [b["title"] for b in books])
imp3 = post("sh/import", {"src": "s3", "ids": [12345], "cat": -1})
time.sleep(6)
for f in ["sample.epub", "sample.docx"]:
    data = open(os.path.join("testdata", f), "rb").read()
    urllib.request.urlopen(urllib.request.Request(BASE + "/api/import/upload?" + q(name=f, cat=-1), data=data, method="POST"), timeout=120).read()
time.sleep(12)
books = get("books?cat=-1")
p("OWN BOOKS", [b["title"] for b in books])
own = [b for b in books if "الشاملة الرابعة" in b["title"]][0]
clip = post("sh/clip/save", {"lists": [{"id": 1, "name": "الحافظة العامة", "items": [{"text": "طَلَبُ العِلْمِ فريضة على كل مسلم", "ref": "[كتاب اختبار الشاملة الرابعة، ص 4]", "src": "own", "book": own["id"], "pno": 1}]}], "cur": 1})
check("clip saved", clip.get("ok"))

# ------------------------------------------------------------------ اللقطات
from playwright.sync_api import sync_playwright

with sync_playwright() as pw:
    b = pw.chromium.launch()
    pg = b.new_page(viewport={"width": 1440, "height": 900}, locale="ar")
    errs = []
    pg.on("pageerror", lambda e: errs.append(str(e)))
    pg.on("console", lambda m: m.type == "error" and errs.append(m.text))

    def shot(n, wait=1.2):
        time.sleep(wait)
        pg.screenshot(path=os.path.join(OUT, n))
        p("SHOT", n)

    pg.goto(BASE + "/")
    shot("s01-main.png", 2.5)
    pg.evaluate("openCtr('own')")
    time.sleep(2)
    pg.click(".catlist .row >> nth=0")
    time.sleep(1)
    pg.evaluate("document.querySelector('#books .row span') && document.querySelector('#books .row span').click()")
    shot("s02-ctr-own.png", 2)
    pg.evaluate("openCtr('s4')")
    time.sleep(2)
    pg.evaluate("document.querySelectorAll('.catlist .row')[1].click()")
    time.sleep(1.2)
    pg.evaluate("document.querySelector('#books .row span').click()")
    shot("s03-ctr-s4.png", 2)
    pg.evaluate("openReader('s4', 1001, 1)")
    shot("s04-reader-s4.png", 2.5)
    pg.evaluate("openReader('own', %d, 1)" % own["id"])
    shot("s05-reader-own.png", 2.5)
    pg.evaluate("openSearch({})")
    time.sleep(1.5)
    pg.fill(".sq >> nth=0", "طلب العلم")
    shot("s06-search.png", 1)
    pg.click('button[data-a="go"]')
    shot("s07-results.png", 3)
    pg.click(".rhits .hit >> nth=0")
    shot("s08-hit-open.png", 2.5)
    pg.evaluate("openSearch({}); setTimeout(()=>document.querySelector('.srcsel .s[data-s=s4]').click(), 300)")
    time.sleep(2.5)
    pg.fill(".sq >> nth=0", "الأدب")
    pg.click('button[data-a="go"]')
    shot("s09-results-s4.png", 3)
    pg.evaluate("openOptions('look')")
    shot("s10-options-look.png", 2)
    pg.evaluate("openOptions('font')")
    shot("s11-options-font.png", 2)
    pg.evaluate("openOptions('paths')")
    time.sleep(1.5)
    pg.click('button[data-check="s4"]')
    time.sleep(3)
    shot("s12-options-paths.png", 1)
    pg.evaluate("WM.close(WM.wins.get('options')); openExport({src:'s4', id:1001, title:'كتاب اختبار الشاملة الرابعة'})")
    shot("s13-export.png", 2)
    pg.evaluate("WM.close(WM.wins.get('export')); openClip()")
    shot("s14-clip.png", 2)
    pg.evaluate("WM.close(WM.wins.get('clip')); openImport()")
    shot("s15-import.png", 2)
    pg.evaluate("WM.close(WM.wins.get('import')); WM.arrange('cascade')")
    shot("s16-cascade.png", 1.5)
    pg.evaluate("document.querySelector('#menubar .mi:nth-child(3)').click()")
    shot("s17-menu-screens.png", 1)
    pg.evaluate("Menu.close(); setPref('sh_theme','night'); applyLook(); openReader('s4', 1001, 2)")
    shot("s18-night.png", 2)
    pg.evaluate("setPref('sh_theme','emerald'); applyLook(); openCtr('s4')")
    shot("s19-emerald.png", 2)
    pg.evaluate("setPref('sh_theme','orig'); applyLook(); openXImport()")
    shot("s20-ximport.png", 8)
    pg.evaluate("openXSearch()")
    shot("s21-xsearch.png", 6)
    pg.set_viewport_size({"width": 1024, "height": 700})
    pg.evaluate("openReader('s4', 1001, 1)")
    shot("s22-small-screen.png", 2)
    p("JS ERRORS", errs[:10])
    check("no js errors", not [e for e in errs if "favicon" not in e and "404" not in e], errs[:5])
    b.close()

p("ALL OK" if ok_all else "SOME FAILED")
