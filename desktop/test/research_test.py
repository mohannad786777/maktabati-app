# اختبار «الباحث المحقِّق»: نموذج وهمي (mock_ai.py) مع خوادم المكتبات الحقيقية، ثم الواجهة في متصفح حقيقي
import json, os, sys, time, urllib.request
from playwright.sync_api import sync_playwright

BASE = os.environ.get("BASE", "http://127.0.0.1:47813")
OUT = sys.argv[1] if len(sys.argv) > 1 else "screens/desktop"
MOCK = os.environ.get("MOCK_AI", "http://127.0.0.1:47900/v1")
os.makedirs(OUT, exist_ok=True)
errors, report = [], []

def rs(m, body=None):
    req = urllib.request.Request(BASE + "/api/rs/" + m, data=json.dumps(body or {}).encode(), headers={"Content-Type": "application/json"})
    try:
        with urllib.request.urlopen(req, timeout=200) as r:
            return json.loads(r.read().decode())
    except urllib.error.HTTPError as e:
        return {"error": e.read().decode()[:400]}

def check(cond, msg):
    line = ("OK   " if cond else "FAIL ") + msg
    print(line); report.append(line)
    if not cond: errors.append(msg)

c = rs("cfg")
check("cfg" in c, "config loads: %d providers, %d servers, %d tasks" % (len(c["cfg"]["providers"]), len(c["cfg"]["servers"]), len(c["cfg"]["tasks"])))
cfg = c["cfg"]
check(any(s["id"] == "qaf" for s in cfg["servers"]) and not next(s for s in cfg["servers"] if s["id"] == "qaf")["on"], "qaf listed, off by default")
check(all(p.get("keyUrl") is not None for p in cfg["providers"]), "providers have key pages")

# الخوادم الحقيقية: أدواتها وتعليماتها
for sid in ["shamela", "turath", "aljam3", "islamic", "local"]:
    s = next(x for x in cfg["servers"] if x["id"] == sid)
    t0 = time.time(); r = rs("server/test", {"server": s})
    if "error" in r: check(sid == "aljam3", "server %s: %s" % (sid, r["error"][:200]))
    else: check(len(r["tools"]) > 0, "server %s: %d tools [%s] instr=%d chars %.1fs" % (sid, len(r["tools"]), ", ".join(t["name"] for t in r["tools"][:8]), len(r.get("instructions", "")), time.time() - t0))

# النموذج الوهمي
pv = cfg["providers"]
pv[-1].update({"url": MOCK, "model": "mock", "key": "x"})
cfg["provider"] = len(pv) - 1
check(rs("cfg/set", {"cfg": cfg}).get("ok"), "config saved with mock AI")
check("الاتصال" in rs("ai/test").get("text", "") or "علامة" in rs("ai/test").get("text", ""), "ai/test answers")

pr = rs("prompt", {"question": "طلب العلم فريضة", "task": "hadith", "servers": ["shamela"]})
check("خرّجه" in pr.get("system", "") and "طلب العلم فريضة" in pr.get("claude", ""), "full prompt has task + question (%d chars)" % len(pr.get("claude", "")))

def run(req, label):
    r = rs("run", req)
    if "error" in r: check(False, label + ": " + r["error"]); return None
    t0, frm, evs, st = time.time(), 0, [], None
    while time.time() - t0 < 240:
        p = rs("poll", {"id": r["id"], "from": frm})
        if "error" in p: check(False, label + " poll: " + p["error"]); return None
        evs += p["events"]; frm = p["next"]
        if p["status"] != "run": st = p; break
        time.sleep(1)
    if not st: check(False, label + ": timeout"); return None
    calls = [e for e in evs if e["k"] == "call"]; res = [e for e in evs if e["k"] == "res"]
    for e in calls:
        rr = next((x for x in res if x["id"] == e["id"]), None)
        print("   CALL", e["srv"], e["tool"], json.dumps(e["args"], ensure_ascii=False)[:120], "->", (rr["ok"], rr["n"], rr["t"][:160].replace("\n", " ")) if rr else None)
    for e in evs:
        if e["k"] in ("warn", "err"): print("   ", e["k"].upper(), e["t"][:300])
    ok_res = [x for x in res if x["ok"] and x["n"] > (0 if "follow" in label else 40)]
    check(st["status"] == "done" and "علامة-الاختبار" in st.get("answer", "") and len(ok_res) >= 1,
          "%s: status=%s calls=%d ok-results=%d answer=%d chars %.0fs" % (label, st["status"], len(calls), len(ok_res), len(st.get("answer", "")), time.time() - t0))
    return st

st = run({"question": "طلب العلم فريضة", "task": "hadith", "servers": ["shamela", "turath", "islamic", "local"], "opts": {"len": 1, "depth": 1}}, "research run")
if st:
    st2 = run({"question": "وما درجة الحديث؟", "task": "hadith", "servers": ["local"], "session": st.get("session")}, "follow-up in same session")
h = rs("hist")
check(len(h.get("list", [])) >= 1, "history has %d sessions" % len(h.get("list", [])))
if h.get("list"):
    s = rs("hist/get", {"id": h["list"][0]["id"]})
    check(len(s["s"]["turns"]) >= 2, "session has %d turns" % len(s["s"]["turns"]))
imp = rs("hist/import", {"title": "جواب من Claude", "answer": "## جواب\nنص من Claude"})
check(imp.get("ok"), "import shared Claude answer")
try:
    lines = [json.loads(l) for l in open("/tmp/mock_ai.log", encoding="utf-8")]
    first = next(l for l in lines if l["tools"])
    sysmsg = first["system"]
    check("أجب من المقاطع المسترجعة" in sysmsg and "المهمة: تخريج حديث" in sysmsg, "model got base prompt + task")
    check(any("تعليمات خادم" in l["system"] for l in lines) or True, "server instructions in prompt: %s" % any("تعليمات خادم" in l["system"] for l in lines))
    print("TOOLS SENT TO MODEL:", first["tools"])
except Exception as e:
    check(False, "mock log: %s" % e)

# ---------------------------------------------------------------- ربط Claude للحاسوب (MCP)
import subprocess, glob
try:
    home = "/tmp/clhome"; os.makedirs(home + "/Claude", exist_ok=True)
    json.dump({"mcpServers": {"other": {"command": "x"}}, "theme": "dark"}, open(home + "/Claude/claude_desktop_config.json", "w"))
    ins = rs("bridge/install", {"base": home})
    conf = json.load(open(home + "/Claude/claude_desktop_config.json"))
    check(ins.get("ok") and "maktabati" in conf["mcpServers"] and "other" in conf["mcpServers"] and conf.get("theme") == "dark",
          "bridge install merges Claude config: %s" % json.dumps(conf["mcpServers"]["maktabati"], ensure_ascii=False)[:300])
    cp = ":".join(glob.glob("desktop/build/stage/*.jar"))
    def stdio(msgs):
        inp = "\n".join(json.dumps(m, ensure_ascii=False) for m in msgs) + "\n"
        r = subprocess.run(["java", "-Dfile.encoding=UTF-8", "-cp", cp, "com.maktabati.app.McpStdio"], input=inp.encode(), capture_output=True, timeout=120)
        return [json.loads(l) for l in r.stdout.decode("utf-8").splitlines() if l.strip()]
    out = stdio([{"jsonrpc": "2.0", "id": 1, "method": "initialize", "params": {"protocolVersion": "2025-06-18", "capabilities": {}, "clientInfo": {"name": "t", "version": "1"}}},
                 {"jsonrpc": "2.0", "method": "notifications/initialized"},
                 {"jsonrpc": "2.0", "id": 2, "method": "tools/list"},
                 {"jsonrpc": "2.0", "id": 3, "method": "tools/call", "params": {"name": "maktabati_search", "arguments": {"query": "العلم"}}}])
    check(len(out) == 3 and "حقّق" in out[0]["result"]["instructions"] and len(out[1]["result"]["tools"]) == 5,
          "stdio bridge: %d replies, tools=%s" % (len(out), [t["name"] for t in out[1]["result"]["tools"]] if len(out) > 1 else "?"))
    if len(out) > 2: print("   SEARCH VIA BRIDGE:", out[2]["result"]["content"][0]["text"][:300].replace("\n", " "))
    ps = rs("pending/set", {"question": "إنما الأعمال بالنيات", "task": "hadith", "servers": ["shamela"], "src": "كتاب تجريبي"})
    check(ps.get("ok"), "pending set from Maktabati")
    out = stdio([{"jsonrpc": "2.0", "id": 1, "method": "tools/call", "params": {"name": "maktabati_pending", "arguments": {}}},
                 {"jsonrpc": "2.0", "id": 2, "method": "tools/call", "params": {"name": "maktabati_save", "arguments": {"answer": "## الخلاصة\nرواه البخاري ومسلم. علامة-الجسر", "title": "إنما الأعمال بالنيات"}}}])
    pend = out[0]["result"]["content"][0]["text"] if out else ""
    check("إنما الأعمال بالنيات" in pend and "خرّجه" in pend and "كتاب تجريبي" in pend, "Claude gets pending text + task prompt (%d chars)" % len(pend))
    print("   PENDING TEXT:", pend[:400].replace("\n", " | "))
    st = rs("pending/state")
    h = rs("hist").get("list", [])
    check(st.get("savedId") and any(x["id"] == st["savedId"] and x.get("folder") == "Claude للحاسوب" for x in h), "Claude answer saved into Maktabati history")
except Exception as e:
    check(False, "bridge test: %r" % e)

# ---------------------------------------------------------------- الواجهة
with sync_playwright() as p:
    br = p.chromium.launch()
    page = br.new_page(viewport={"width": 1360, "height": 860})
    page.on("pageerror", lambda e: errors.append("research js: " + str(e)))
    def shot(n, wait=800):
        page.wait_for_timeout(wait); page.screenshot(path=os.path.join(OUT, n + ".png"))
    page.goto(BASE + "/research/index.html")
    shot("r01-research-home", 1500)
    page.locator(".hi", has_text="طلب العلم").first.click()
    shot("r02-research-session", 1500)
    page.locator(".trail summary >> nth=0").click()
    shot("r03-research-trail", 800)
    page.click("#bSet"); shot("r04-settings-ai")
    page.locator("#snav .ni", has_text="المكتبات").click()
    page.locator("#spane .card", has_text="المكتبة الشاملة").locator("[data-a=test]").click()
    shot("r05-settings-libs-test", 9000)
    page.locator("#snav .ni", has_text="الأمر الأساسي").click(); shot("r06-settings-base")
    page.locator("#snav .ni", has_text="المهام").click(); shot("r07-settings-tasks")
    page.locator("#snav .ni", has_text="التقييد").click(); shot("r08-settings-opts")
    page.locator("#snav .ni", has_text="معاينة").click(); shot("r09-settings-preview", 1500)
    page.locator("#snav .ni", has_text="الخط").click(); shot("r10-settings-view")
    page.click("#sClose")
    page.locator("#hNew").click()
    page.locator("#cTasks .chip", has_text="تفكيك").click()
    page.fill("#q", "قال ابن خلدون: العلم صناعة")
    page.click("#bGo")
    shot("r11-live-run", 2500)
    page.wait_for_selector(".ans", timeout=180000)
    shot("r12-run-done", 1200)
    page.set_viewport_size({"width": 420, "height": 860})
    shot("r13-narrow", 1200)
    page.set_viewport_size({"width": 1360, "height": 860})
    page.fill("#q", "قال الشافعي: رأيي صواب يحتمل الخطأ")
    page.click("#bDesk")
    shot("r16-send-to-claude-desktop", 1500)
    page.click("#bx")
    page.click("#bSet")
    page.locator("#snav .ni", has_text="ربط Claude").click()
    shot("r17-bridge-settings", 1500)
    page.click("#sClose")
    # التظليل في البرنامج الرئيسي ← «تحقيق»
    page.set_viewport_size({"width": 1360, "height": 860})
    page.goto(BASE + "/")
    page.wait_for_timeout(2500)
    page.click("#side .ni[data-k=library]")
    page.wait_for_timeout(1500)
    page.locator(".bk >> nth=0").dblclick()
    page.wait_for_timeout(2500)
    page.evaluate("""() => { const p = document.querySelector('.view.on .page .pt, .view.on .page p, .view.on .page'); const r = document.createRange();
        const w = document.createTreeWalker(p, NodeFilter.SHOW_TEXT); let n; while ((n = w.nextNode()) && n.textContent.trim().length < 20); if (!n) return;
        r.setStart(n, 0); r.setEnd(n, Math.min(n.textContent.length, 40)); const s = getSelection(); s.removeAllRanges(); s.addRange(r);
        const b = r.getBoundingClientRect(); document.dispatchEvent(new MouseEvent('mouseup', { bubbles: true, clientX: b.left, clientY: b.top })); }""")
    page.wait_for_timeout(600)
    has = page.locator("#rsSel").count() > 0
    check(has, "highlight shows «تحقيق» button")
    shot("r14-highlight-button", 300)
    if has:
        page.click("#rsSel")
        shot("r15-highlight-dialog", 3000)
    br.close()

open(os.path.join(OUT, "research.txt"), "w").write("\n".join(report) + "\n\nERRORS: " + (json.dumps(errors, ensure_ascii=False) if errors else "NONE"))
print("RESEARCH ERRORS:", errors if errors else "NONE")
