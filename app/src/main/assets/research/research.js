"use strict";
// الباحث المحقِّق: واجهة واحدة لويندوز (عبر /api/rs/) وأندرويد (عبر MKAndroid)

const $ = (s, r = document) => r.querySelector(s);
const $$ = (s, r = document) => Array.from(r.querySelectorAll(s));
const esc = s => String(s == null ? "" : s).replace(/[&<>"']/g, c => ({ "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;" }[c]));
const el = h => { const d = document.createElement("div"); d.innerHTML = h.trim(); return d.firstElementChild; };
const AND = !!window.MKAndroid;
const MOCK = /[?&]mock=1/.test(location.search);
const DESK = !AND; // نسخة ويندوز: فيها ربط «Claude للحاسوب»

// ------------------------------------------------------------------ الجسر
const CB = {}; let cbn = 0;
window.MKR_cb = (id, ok, payload) => { const c = CB[id]; if (!c) return; delete CB[id]; let v; try { v = JSON.parse(payload); } catch (e) { v = { error: String(payload) }; } ok ? c.res(v) : c.rej(new Error(v.error || "خطأ")); };
function call(m, data) {
  if (MOCK) return Mock.call(m, data || {});
  if (AND) return new Promise((res, rej) => { const id = "c" + (++cbn); CB[id] = { res, rej }; MKAndroid.call(m, JSON.stringify(data || {}), id); });
  return fetch("/api/rs/" + m, { method: "POST", body: JSON.stringify(data || {}) }).then(async r => {
    const j = await r.json().catch(() => ({ error: "جواب غير مفهوم" }));
    if (!r.ok || j.error) throw new Error(j.error || ("خطأ " + r.status));
    return j;
  });
}
function openUrl(u) {
  if (MOCK) return toast(u);
  if (AND) return MKAndroid.open(u);
  fetch("/api/open", { method: "POST", body: JSON.stringify({ url: u }) });
}
async function copyText(t) {
  if (AND) { MKAndroid.copy(t); return; }
  try { await navigator.clipboard.writeText(t); } catch (e) {
    const ta = el(`<textarea style="position:fixed;opacity:0"></textarea>`); ta.value = t; document.body.appendChild(ta); ta.select(); document.execCommand("copy"); ta.remove();
  }
}
function toast(t, ms = 2600) { const d = $("#toast"); d.textContent = t; d.classList.add("on"); clearTimeout(d._t); d._t = setTimeout(() => d.classList.remove("on"), ms); }
function dialog(html) { $("#dbox").innerHTML = html; $("#dlg").classList.remove("hidden"); return $("#dbox"); }
function closeDialog() { $("#dlg").classList.add("hidden"); }
$("#dlg").addEventListener("click", e => { if (e.target.id === "dlg") closeDialog(); });

// ------------------------------------------------------------------ الحالة
const S = { cfg: null, defaults: null, local: false, task: "general", libs: null, sid: "", turns: [], run: null, hist: [], len: 1, depth: 1 };

async function load() {
  const r = await call("cfg");
  S.cfg = r.cfg; S.defaults = r.defaults; S.local = r.local; S.qaf = r.qaf || "";
  S.len = S.cfg.opts.len; S.depth = S.cfg.opts.depth;
  if (!S.libs) S.libs = new Set(S.cfg.servers.filter(s => s.on && (s.id !== "local" || S.local)).map(s => s.id));
  applyView();
}
let saveT;
function saveCfg(now) {
  clearTimeout(saveT);
  const go = () => call("cfg/set", { cfg: S.cfg }).catch(e => toast(e.message));
  if (now) return go();
  saveT = setTimeout(go, 500);
}
function applyView() {
  const v = S.cfg.view, r = document.documentElement.style;
  r.setProperty("--read", `"${v.font}", "Amiri", "Traditional Arabic", serif`);
  r.setProperty("--fs", v.size + "px"); r.setProperty("--lh", v.lh); r.setProperty("--w", v.width + "px");
  let t = v.theme;
  if (t === "auto") {
    try { const pc = parent !== window ? parent.document.body.className : ""; t = /night|royal/.test(pc) ? "night" : /white/.test(pc) ? "white" : /andalusi/.test(pc) ? "green" : ""; } catch (e) { t = ""; }
    if (!t && matchMedia("(prefers-color-scheme: dark)").matches) t = "night";
  }
  document.body.className = document.body.className.replace(/\bt-\w+/g, "").trim() + (t && t !== "paper" ? " t-" + t : "");
  const p = provider(); $("#bModel").textContent = "🧠 " + (p.model || p.name);
}
const provider = () => S.cfg.providers[Math.min(S.cfg.provider, S.cfg.providers.length - 1)];
const taskOf = id => S.cfg.tasks.find(t => t.id === id) || S.cfg.tasks[0];

// ------------------------------------------------------------------ الكتابة
function drawComposer() {
  const ct = $("#cTasks"); ct.innerHTML = `<span class="chip lab">المهمة:</span>`;
  S.cfg.tasks.forEach(t => {
    const c = el(`<span class="chip${t.id === S.task ? " on" : ""}">${esc(t.icon || "")} ${esc(t.name)}</span>`);
    c.onclick = () => { S.task = t.id; drawComposer(); $("#q").focus(); };
    ct.appendChild(c);
  });
  const cl = $("#cLibs"); cl.innerHTML = `<span class="chip lab">المكتبات:</span>`;
  S.cfg.servers.forEach(s => {
    if (s.id === "local" && !S.local) return;
    const c = el(`<span class="chip lib${S.libs.has(s.id) ? " on" : ""}" title="${esc(s.note || s.url)}">${esc(s.name)}</span>`);
    c.onclick = () => { S.libs.has(s.id) ? S.libs.delete(s.id) : S.libs.add(s.id); c.classList.toggle("on"); };
    cl.appendChild(c);
  });
  segs();
  const t = taskOf(S.task);
  $("#q").placeholder = { general: "اكتب سؤالك…", quote: "الصق المقولة أو النقل المنسوب…", hadith: "الصق نص الحديث أو الأثر…", ayah: "الصق الآية أو النص المنسوب إلى القرآن…", refute: "الصق المقولة أو الدعوى التي تريد تفكيكها…", madhahib: "اكتب المسألة…" }[t.id] || "اكتب سؤالك أو الصق النص…";
}
function segs() {
  $$("#cLen span").forEach(s => { s.classList.toggle("on", +s.dataset.v === S.len); s.onclick = () => { S.len = +s.dataset.v; segs(); }; });
  $$("#cDepth span").forEach(s => { s.classList.toggle("on", +s.dataset.v === S.depth); s.onclick = () => { S.depth = +s.dataset.v; segs(); }; });
}
const q = $("#q");
q.addEventListener("input", () => { q.style.height = "auto"; q.style.height = Math.min(q.scrollHeight + 2, innerHeight * 0.32) + "px"; });
q.addEventListener("keydown", e => { if (e.key === "Enter" && (e.ctrlKey || e.metaKey)) { e.preventDefault(); go(); } });
$("#bGo").onclick = () => S.run ? stop() : go();
$("#bClaude").onclick = () => openClaude(q.value.trim());
if (DESK) {
  const bd = el(`<button class="btn" id="bDesk" title="أرسل النص إلى Claude للحاسوب، ثم اكتب له: حقّق — فيحفظ الجواب هنا">🖥 Claude للحاسوب</button>`);
  $("#bClaude").before(bd);
  bd.onclick = () => sendToClaude(q.value.trim(), S.task);
}

function request(question, task) {
  return { question, task: task || S.task, servers: [...S.libs], session: S.sid, opts: { len: S.len, depth: S.depth } };
}

// ------------------------------------------------------------------ البحث
async function go(text, task) {
  const question = (text != null ? text : q.value).trim();
  if (!question) { q.focus(); return toast("اكتب سؤالًا أو الصق نصًّا"); }
  if (!S.libs.size) return toast("اختر مكتبة واحدة على الأقل");
  if (task) S.task = task;
  const req = request(question, S.task);
  const t = { q: question, task: S.task, taskName: taskOf(S.task).name, trail: [], answer: "", status: "run" };
  S.turns.push(t);
  q.value = ""; q.style.height = "";
  const node = drawTurn(t, true);
  $("#feed").scrollTop = $("#feed").scrollHeight;
  let id;
  try { id = (await call("run", req)).id; }
  catch (e) { t.status = "error"; t.trail.push({ k: "err", t: e.message }); fillTurn(node, t, true); return; }
  S.run = { id, from: 0, t, node };
  $("#bGo").textContent = "إيقاف ◼"; $("#bGo").classList.add("stop");
  poll();
}
async function poll() {
  const r = S.run; if (!r) return;
  try {
    const p = await call("poll", { id: r.id, from: r.from });
    r.from = p.next;
    p.events.forEach(e => r.t.trail.push(e));
    const ans = p.events.find(e => e.k === "answer");
    if (ans) r.t.answer = ans.t;
    if (p.status !== "run") {
      r.t.status = p.status;
      if (p.answer) r.t.answer = p.answer;
      if (p.session) S.sid = p.session;
      fillTurn(r.node, r.t, true);
      endRun(); refreshHist();
      return;
    }
    fillTurn(r.node, r.t, false);
  } catch (e) { r.t.trail.push({ k: "err", t: e.message }); r.t.status = "error"; fillTurn(r.node, r.t, true); endRun(); return; }
  setTimeout(poll, 900);
}
function endRun() { S.run = null; $("#bGo").textContent = "ابحث ◂"; $("#bGo").classList.remove("stop"); }
async function stop() { if (S.run) { await call("stop", { id: S.run.id }).catch(() => { }); toast("يتوقف…"); } }

// ------------------------------------------------------------------ رسم الحوار
function drawFeed() {
  const f = $("#feed"); f.innerHTML = "";
  if (!S.turns.length) { f.appendChild(welcome()); return; }
  S.turns.forEach(t => drawTurn(t, false));
}
function welcome() {
  const d = el(`<div class="col welcome"><div class="logo" style="width:64px;height:64px;font-size:40px;margin:auto;border-radius:18px"><svg viewBox="0 0 24 24" width="62%" height="62%" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><path d="M4 19V5h6v14Z"/><path d="M6.5 8h1.5M6.5 11h1.5"/><circle cx="16" cy="11.5" r="4"/><path d="m19 14.5 2.5 2.5"/></svg></div>
    <h1>الباحث المحقِّق</h1>
    <p>اسأل أو الصق نصًّا، فيبحث الذكاء الاصطناعي في المكتبات المربوطة، ويقرأ الصفحات، ثم يجيبك من الكتب بالنصوص والروابط. اختر المهمة:</p>
    <div class="tcards"></div>
    <p class="small" style="margin-top:18px">${esc(provider().name)} — ${S.libs.size} من المكتبات مختارة. ظلّل نصًّا في أي كتاب ثم اختر «تحقيق» لتنتقل إلى هنا.</p></div>`);
  S.cfg.tasks.forEach(t => {
    const c = el(`<div class="tcard"><div class="e">${esc(t.icon || "•")}</div><b>${esc(t.name)}</b><span>${esc((t.prompt || "تكتب أنت أمرك مع السؤال").split("\n")[0])}</span></div>`);
    c.onclick = () => { S.task = t.id; drawComposer(); q.focus(); };
    $(".tcards", d).appendChild(c);
  });
  return d;
}
function drawTurn(t, live) {
  const f = $("#feed");
  if ($(".welcome", f)) f.innerHTML = "";
  const n = el(`<div class="turn"><div class="uq"><span class="tk">${esc(t.taskName || taskOf(t.task).name)}</span><br>${esc(t.q)}</div><div class="tr"></div><div class="an"></div></div>`);
  f.appendChild(n);
  fillTurn(n, t, !live);
  return n;
}
const SRV_IC = { search: "🔎", find: "🔎", read: "📖", fetch: "📖", open: "📖", page: "📖", toc: "🗂", lookup: "🏷", catalog: "🏷", book: "📚", author: "👤", verify: "✔", hadith: "📗", quran: "📖", tafsir: "📘" };
function callIcon(tool) { for (const k in SRV_IC) if (String(tool).toLowerCase().includes(k)) return SRV_IC[k]; return "🛠"; }
function argText(a) {
  if (!a) return "";
  for (const k of ["query", "q", "text", "phrase", "name", "quote", "title"]) if (a[k]) return String(a[k]);
  const s = JSON.stringify(a); return s.length > 140 ? s.slice(0, 140) + "…" : s;
}
function fillTurn(n, t, done) {
  const calls = t.trail.filter(e => e.k === "call"), res = {};
  t.trail.forEach(e => { if (e.k === "res") res[e.id] = e; });
  const tr = $(".tr", n);
  const prevD = tr.querySelector("details"), open = done ? !!(prevD && prevD.dataset.user && prevD.open) : true;
  const evs = t.trail.filter(e => e.k !== "res" && e.k !== "answer" && (e.k !== "note" || !done));
  if (evs.length) {
    const sum = calls.length ? `${calls.length} عملية بحث وقراءة في ${new Set(calls.map(c => c.srv)).size} مكتبة` : "مسار البحث";
    const d = el(`<details class="trail"${open ? " open" : ""}><summary>${done ? "🧭" : '<span class="spin"></span>'} ${esc(sum)}</summary><div class="tl"></div></details>`);
    const tl = $(".tl", d);
    $("summary", d).addEventListener("click", () => d.dataset.user = "1");
    if (prevD && prevD.dataset.user) d.dataset.user = "1";
    evs.forEach(e => {
      if (e.k === "call") {
        const r = res[e.id];
        const ev = el(`<div class="ev"><div class="d">${callIcon(e.tool)}</div><div class="b"><span class="s">${esc(e.srv)} · ${esc(e.tool)}</span><div class="q">${esc(argText(e.args))}</div>
          ${r ? `<details><summary>${r.ok ? "✓" : "✗"} ${r.ok ? "رجع " + (r.n > 1000 ? Math.round(r.n / 1000) + " ألف حرف" : r.n + " حرف") : "خطأ"} · ${(r.ms / 1000).toFixed(1)} ث — اعرض النص</summary><pre>${esc(r.t)}</pre></details>` : `<span class="s"><span class="spin" style="display:inline-block;width:11px;height:11px;vertical-align:middle"></span> يبحث…</span>`}</div></div>`);
        tl.appendChild(ev);
      } else if (e.k === "think") tl.appendChild(el(`<div class="ev think"><div class="d">💭</div><div class="b">${esc(e.t)}</div></div>`));
      else if (e.k === "warn") tl.appendChild(el(`<div class="ev warn"><div class="d">⚠</div><div class="b">${esc(e.t)}</div></div>`));
      else if (e.k === "note") tl.appendChild(el(`<div class="ev"><div class="d">·</div><div class="b s">${esc(e.t)}</div></div>`));
    });
    tr.innerHTML = ""; tr.appendChild(d);
    if (!done) tl.scrollTop = tl.scrollHeight;
  } else tr.innerHTML = "";
  const an = $(".an", n);
  const err = t.trail.filter(e => e.k === "err").map(e => e.t);
  if (!done && !t.answer) {
    const last = [...t.trail].reverse().find(e => e.k === "note");
    an.innerHTML = `<div class="live"><span class="spin"></span>${esc(last ? last.t : "يبدأ…")}</div>`;
    return;
  }
  an.innerHTML = "";
  if (t.answer || err.length) {
    const a = el(`<div class="ans">${t.answer ? md(t.answer) : ""}${err.map(x => `<p class="err">⚠ ${esc(x)}</p>`).join("")}</div>`);
    $$("a", a).forEach(x => x.onclick = ev => { ev.preventDefault(); openUrl(x.dataset.u); });
    an.appendChild(a);
    const acts = el(`<div class="acts"><button data-a="copy">نسخ الجواب</button><button data-a="claude">افتح السؤال في Claude</button><button data-a="again">أعد البحث</button><button data-a="more">ابحث أعمق</button></div>`);
    acts.onclick = e => {
      const k = e.target.dataset.a; if (!k) return;
      if (k === "copy") { copyText(t.answer); toast("نُسخ الجواب"); }
      else if (k === "claude") openClaude(t.q, t.task);
      else if (k === "again") go(t.q, t.task);
      else if (k === "more") { S.depth = 2; S.len = 2; segs(); go("ابحث أعمق في المسألة نفسها، وفي مواضع لم تبحث فيها، وأكمل الجواب السابق بما تجد.", t.task); }
    };
    an.appendChild(acts);
  }
}

// ------------------------------------------------------------------ Markdown
function inline(s) {
  s = esc(s);
  s = s.replace(/`([^`]+)`/g, "<code>$1</code>");
  s = s.replace(/\[([^\]]+)\]\((https?:\/\/[^\s)]+)\)/g, (m, t, u) => `<a data-u="${u}" href="#">${t}</a>`);
  s = s.replace(/(^|[\s(（«])(https?:\/\/[^\s<)»]+)/g, (m, p, u) => `${p}<a data-u="${u}" href="#">${u.length > 50 ? u.slice(0, 48) + "…" : u}</a>`);
  s = s.replace(/\*\*([^*]+)\*\*/g, "<b>$1</b>").replace(/__([^_]+)__/g, "<b>$1</b>");
  s = s.replace(/(^|[^*])\*([^*\n]+)\*(?!\*)/g, "$1<i>$2</i>");
  return s;
}
function md(src) {
  const L = String(src).replace(/\r/g, "").split("\n"); let h = "", i = 0;
  const isTable = (a, b) => /^\s*\|.*\|\s*$/.test(a) && /^\s*\|?\s*:?-{2,}/.test(b || "");
  while (i < L.length) {
    let l = L[i];
    if (/^```/.test(l)) { let c = []; i++; while (i < L.length && !/^```/.test(L[i])) c.push(L[i++]); i++; h += `<pre>${esc(c.join("\n"))}</pre>`; continue; }
    if (/^\s*$/.test(l)) { i++; continue; }
    let m;
    if ((m = l.match(/^(#{1,4})\s+(.*)/))) { h += `<h${m[1].length}>${inline(m[2])}</h${m[1].length}>`; i++; continue; }
    if (/^\s*(-{3,}|\*{3,}|_{3,})\s*$/.test(l)) { h += "<hr>"; i++; continue; }
    if (isTable(l, L[i + 1])) {
      const row = x => x.trim().replace(/^\||\|$/g, "").split("|").map(c => c.trim());
      const head = row(l); i += 2; let b = "";
      while (i < L.length && /^\s*\|/.test(L[i])) { b += "<tr>" + row(L[i]).map(c => `<td>${inline(c)}</td>`).join("") + "</tr>"; i++; }
      h += `<table><thead><tr>${head.map(c => `<th>${inline(c)}</th>`).join("")}</tr></thead><tbody>${b}</tbody></table>`; continue;
    }
    if (/^\s*>/.test(l)) { let c = []; while (i < L.length && /^\s*>/.test(L[i])) c.push(L[i++].replace(/^\s*>\s?/, "")); h += `<blockquote>${md(c.join("\n"))}</blockquote>`; continue; }
    if (/^\s*([-*•]|\d+[.)]|[٠-٩]+[.)])\s+/.test(l)) {
      const ordered = /^\s*(\d+|[٠-٩]+)[.)]/.test(l); let items = [];
      while (i < L.length && /^\s*([-*•]|\d+[.)]|[٠-٩]+[.)])\s+/.test(L[i])) {
        let it = L[i].replace(/^\s*([-*•]|\d+[.)]|[٠-٩]+[.)])\s+/, ""); i++;
        while (i < L.length && /^\s{2,}\S/.test(L[i]) && !/^\s*([-*•]|\d+[.)])\s+/.test(L[i])) it += " " + L[i++].trim();
        items.push(it);
      }
      h += (ordered ? "<ol>" : "<ul>") + items.map(x => `<li>${inline(x)}</li>`).join("") + (ordered ? "</ol>" : "</ul>"); continue;
    }
    let p = [l]; i++;
    while (i < L.length && !/^\s*$/.test(L[i]) && !/^(#{1,4}\s|```|\s*>|\s*([-*•]|\d+[.)])\s+)/.test(L[i]) && !isTable(L[i], L[i + 1])) p.push(L[i++]);
    h += `<p>${p.map(inline).join("<br>")}</p>`;
  }
  return h;
}

// ------------------------------------------------------------------ Claude
async function openClaude(text, task) {
  text = (text || "").trim();
  if (!text) return toast("اكتب السؤال أو الصق النص أولًا");
  let r;
  try { r = await call("prompt", request(text, task || S.task)); } catch (e) { return toast(e.message); }
  const full = r.claude;
  await copyText(full);
  if (AND) { MKAndroid.openClaude(full); return; }
  const u = "https://claude.ai/new?q=" + encodeURIComponent(full);
  openUrl(u.length < 7000 ? u : "https://claude.ai/new");
  toast(u.length < 7000 ? "فُتح Claude بالأمر كاملًا (ونُسخ أيضًا)" : "نُسخ الأمر كاملًا: الصقه في Claude", 4500);
}

// ------------------------------------------------------------------ الفهرس
async function refreshHist() {
  try { S.hist = (await call("hist")).list; } catch (e) { S.hist = []; }
  drawHist();
}
function drawHist() {
  const box = $("#hlist"), f = ($("#hq").value || "").trim();
  box.innerHTML = "";
  const list = S.hist.filter(h => !f || (h.title || "").includes(f));
  if (!list.length) { box.innerHTML = `<div class="muted small" style="padding:14px">${f ? "لا شيء بهذا" : "لا بحوث بعد. كل بحث تجريه يُحفظ هنا."}</div>`; return; }
  const now = Date.now(), day = 864e5, today = new Date().setHours(0, 0, 0, 0);
  const grp = h => h.pin ? "📌 المثبّتة" : h.folder ? "📁 " + h.folder : h.updated >= today ? "اليوم" : h.updated >= today - day ? "أمس" : h.updated >= now - 7 * day ? "هذا الأسبوع" : h.updated >= now - 30 * day ? "هذا الشهر" : "أقدم";
  const groups = {};
  list.forEach(h => (groups[grp(h)] = groups[grp(h)] || []).push(h));
  const order = Object.keys(groups).sort((a, b) => (b.startsWith("📌") - a.startsWith("📌")) || (a.startsWith("📁") - b.startsWith("📁")));
  order.forEach(g => {
    box.appendChild(el(`<div class="hg">${esc(g)}</div>`));
    groups[g].forEach(h => {
      const t = S.cfg.tasks.find(x => x.id === h.task);
      const it = el(`<div class="hi${h.id === S.sid ? " on" : ""}"><span class="ic">${esc(t ? t.icon : "🔎")}</span><span class="ti">${esc(h.title)}${h.n > 1 ? ` <span class="tag">${h.n}</span>` : ""}</span><button class="mn" title="خيارات">⋯</button></div>`);
      it.onclick = e => { if (e.target.classList.contains("mn")) return histMenu(h); openSession(h.id); };
      box.appendChild(it);
    });
  });
}
$("#hq").oninput = drawHist;
async function openSession(id) {
  try {
    const s = (await call("hist/get", { id })).s;
    S.sid = s.id; S.turns = s.turns.map(t => Object.assign({}, t, { trail: t.trail || [] }));
    if (s.turns.length) S.task = s.turns[s.turns.length - 1].task || S.task;
    drawFeed(); drawComposer(); drawHist();
    if (innerWidth <= 820) toggleHist(false);
  } catch (e) { toast(e.message); }
}
function histMenu(h) {
  const d = dialog(`<h3>${esc(h.title)}</h3>
    <label class="f">العنوان</label><input class="in" id="ht" value="${esc(h.title)}">
    <label class="f">المجلد (اختياري، لتجميع البحوث)</label><input class="in" id="hf" value="${esc(h.folder || "")}" list="folders"><datalist id="folders">${[...new Set(S.hist.map(x => x.folder).filter(Boolean))].map(f => `<option value="${esc(f)}">`).join("")}</datalist>
    <div class="row" style="margin-top:10px"><label class="ck"><input type="checkbox" id="hp" ${h.pin ? "checked" : ""}> تثبيت في الأعلى</label></div>
    <div class="acts2"><button class="btn" id="hd" style="color:var(--err)">حذف</button><div class="grow"></div><button class="btn" id="hc">إلغاء</button><button class="btn pri" id="hs">حفظ</button></div>`);
  $("#hc", d).onclick = closeDialog;
  $("#hs", d).onclick = async () => { await call("hist/update", { id: h.id, title: $("#ht", d).value.trim() || h.title, folder: $("#hf", d).value.trim(), pin: $("#hp", d).checked }); closeDialog(); refreshHist(); };
  $("#hd", d).onclick = async () => { if (!confirm("حذف هذا البحث؟")) return; await call("hist/del", { id: h.id }); closeDialog(); if (S.sid === h.id) newSession(); refreshHist(); };
}
function newSession() { S.sid = ""; S.turns = []; drawFeed(); drawHist(); q.focus(); }
$("#hNew").onclick = newSession;
function toggleHist(on) {
  const h = $("#hist"), v = on == null ? h.classList.contains("off") : on;
  h.classList.toggle("off", !v);
  if (innerWidth <= 820) {
    let s = $("#scrim");
    if (v && !s) { s = el(`<div id="scrim"></div>`); s.onclick = () => toggleHist(false); document.body.appendChild(s); }
    if (!v && s) s.remove();
  } else { S.cfg.view.hist = v; saveCfg(); }
}
$("#bHist").onclick = () => toggleHist();
$("#hClose").onclick = () => toggleHist(false);

// ------------------------------------------------------------------ الشريط
$("#bSmall").onclick = () => { S.cfg.view.size = Math.max(13, S.cfg.view.size - 1); applyView(); saveCfg(); };
$("#bBig").onclick = () => { S.cfg.view.size = Math.min(34, S.cfg.view.size + 1); applyView(); saveCfg(); };
$("#bFocus").onclick = () => {
  document.body.classList.add("focus");
  const b = el(`<button class="ib" id="focusOut" title="الخروج من وضع التركيز">⛶</button>`);
  b.onclick = () => { document.body.classList.remove("focus"); b.remove(); if (AND) MKAndroid.full(false); };
  document.body.appendChild(b);
  if (AND) MKAndroid.full(true);
};
$("#bSet").onclick = () => openSettings();
$("#bModel").onclick = () => openSettings("ai");

// ------------------------------------------------------------------ الإعدادات
const NAV = [["ai", "🧠", "الذكاء الاصطناعي"], ["libs", "📚", "المكتبات (الخوادم)"], ["base", "📝", "الأمر الأساسي"], ["tasks", "🗂", "المهام وأوامرها"],
  ["opts", "⚖️", "التقييد والطول"], ["preview", "👁", "معاينة الأمر الكامل"], ["view", "🎨", "الخط والعرض"], ["hl", "🖍", "التظليل والتحقيق"], ["help", "❔", "كيف يعمل"]];
if (DESK) NAV.splice(NAV.length - 1, 0, ["bridge", "🖥", "ربط Claude للحاسوب"]);
let SP = "ai";
function openSettings(p) {
  SP = p || SP;
  $("#set").classList.remove("hidden");
  const nav = $("#snav"); nav.innerHTML = "";
  NAV.forEach(([k, i, n]) => { const d = el(`<div class="ni${k === SP ? " on" : ""}"><span>${i}</span>${esc(n)}</div>`); d.onclick = () => openSettings(k); nav.appendChild(d); });
  const p2 = $("#spane"); p2.innerHTML = ""; p2.scrollTop = 0;
  ({ ai: setAi, libs: setLibs, base: setBase, tasks: setTasks, opts: setOpts, preview: setPreview, view: setView, hl: setHl, help: setHelp, bridge: setBridge })[SP](p2);
}
$("#sClose").onclick = () => { $("#set").classList.add("hidden"); saveCfg(true); drawComposer(); applyView(); if (!S.turns.length) drawFeed(); };

function setAi(p) {
  p.appendChild(el(`<div><h2>الذكاء الاصطناعي</h2><p class="help">هو «العقل» الذي يقرأ سؤالك ويقرر أين يبحث، ثم يكتب الجواب مما يرجع من الكتب. البرنامج هو الوسيط بينه وبين المكتبات.
    الأصل Gemini بمفتاح مجاني من حساب جوجل. اشتراك claude.ai لا يعمل داخل البرامج الأخرى، فلاستعماله اضغط «افتح في Claude».</p></div>`));
  S.cfg.providers.forEach((v, i) => {
    const on = i === S.cfg.provider;
    const c = el(`<div class="card${on ? " on" : ""}"><label class="ck"><input type="radio" name="pv" ${on ? "checked" : ""}> <b>${esc(v.name)}</b></label>
      <div class="muted small" style="margin:4px 0 0">${esc(v.note || "")}</div>
      <div class="${on ? "" : "hidden"} more"><div class="row"><div style="flex:2;min-width:200px"><label class="f">العنوان</label><input class="in" data-k="url" value="${esc(v.url)}" dir="ltr"></div>
        <div style="flex:1;min-width:160px"><label class="f">النموذج</label><input class="in" data-k="model" value="${esc(v.model)}" dir="ltr"></div></div>
        <label class="f">المفتاح</label><div class="row" style="margin:0"><input class="in" data-k="key" type="password" value="${esc(v.key)}" dir="ltr" style="flex:1" placeholder="الصق المفتاح هنا"><button class="btn sm" data-a="eye">👁</button><button class="btn sm pri" data-a="test">اختبار</button></div>
        ${v.keyUrl ? `<div class="row"><button class="btn sm" data-a="get">🔑 احصل على المفتاح</button><span class="muted small">يفتح صفحة المفتاح؛ انسخه ثم ارجع والصقه أعلاه</span></div>` : ""}
        <div class="o"></div></div></div>`);
    $("input[type=radio]", c).onchange = () => { S.cfg.provider = i; saveCfg(); applyView(); openSettings("ai"); };
    $$("input[data-k]", c).forEach(x => x.oninput = () => { v[x.dataset.k] = x.value.trim(); saveCfg(); applyView(); });
    const gk = $("[data-a=get]", c); if (gk) gk.onclick = () => openUrl(v.keyUrl);
    const eye = $("[data-a=eye]", c); if (eye) eye.onclick = () => { const k = $("input[data-k=key]", c); k.type = k.type === "password" ? "text" : "password"; };
    const tb = $("[data-a=test]", c);
    if (tb) tb.onclick = async () => {
      const o = $(".o", c); o.className = "o out"; o.textContent = "يختبر…";
      try { const r = await call("ai/test", { provider: v }); o.className = "o out ok"; o.textContent = "✓ " + r.text; }
      catch (e) { o.className = "o out bad"; o.textContent = "✗ " + e.message; }
    };
    p.appendChild(c);
  });
}

function setLibs(p) {
  p.appendChild(el(`<div><h2>المكتبات (الخوادم)</h2><p class="help">خوادم MCP التي يبحث فيها الباحث. المختار هنا يكون مختارًا في كل بحث جديد، وتستطيع تغييره لكل سؤال من شريط «المكتبات» تحت مربع الكتابة.
    أضف أي خادم MCP بعنوانه، واضغط «اختبار» لترى أدواته وتعليماته كما يرسلها.</p></div>`));
  S.cfg.servers.forEach((s, i) => {
    if (s.id === "local" && !S.local) return;
    const c = el(`<div class="card${s.on ? " on" : ""}"><div class="row" style="margin:0"><label class="ck grow"><input type="checkbox" ${s.on ? "checked" : ""}> <b>${esc(s.name)}</b></label>
        ${s.builtin ? "" : `<button class="btn sm" data-a="del" style="color:var(--err)">حذف</button>`}<button class="btn sm" data-a="test">اختبار</button></div>
      <div class="muted small" style="margin:3px 0">${esc(s.note || "")}</div>
      ${s.id === "local" ? "" : `<div class="row"><input class="in" data-k="url" value="${esc(s.url)}" dir="ltr" style="flex:2;min-width:220px" placeholder="https://…/mcp">
      <input class="in" data-k="key" type="password" value="${esc(s.key || "")}" dir="ltr" style="flex:1;min-width:140px" placeholder="${s.needKey ? "المفتاح (مطلوب)" : "مفتاح (اختياري)"}"></div>`}
      <div class="o"></div></div>`);
    $("input[type=checkbox]", c).onchange = e => { s.on = e.target.checked; c.classList.toggle("on", s.on); s.on ? S.libs.add(s.id) : S.libs.delete(s.id); saveCfg(); };
    $$("input[data-k]", c).forEach(x => x.oninput = () => { s[x.dataset.k] = x.value.trim(); saveCfg(); });
    const del = $("[data-a=del]", c); if (del) del.onclick = () => { S.cfg.servers.splice(i, 1); S.libs.delete(s.id); saveCfg(); openSettings("libs"); };
    $("[data-a=test]", c).onclick = async () => {
      const o = $(".o", c); o.className = "o out"; o.textContent = "يتصل…";
      try {
        const r = await call("server/test", { server: s });
        o.className = "o out ok";
        o.innerHTML = `<b>✓ اتصل (${(r.ms / 1000).toFixed(1)} ث) — ${r.tools.length} أداة</b>\n` + r.tools.map(t => `\n<b>${esc(t.name)}</b>\n${esc(t.description)}`).join("\n")
          + (r.instructions ? `\n\n<b>تعليمات الخادم:</b>\n${esc(r.instructions)}` : "\n\n(لا تعليمات عامة من هذا الخادم)");
      } catch (e) { o.className = "o out bad"; o.textContent = "✗ " + e.message; }
    };
    p.appendChild(c);
  });
  const add = el(`<div class="card"><b>＋ إضافة خادم</b><div class="row"><input class="in" id="nn" placeholder="الاسم" style="flex:1;min-width:120px"><input class="in" id="nu" placeholder="https://…/mcp" dir="ltr" style="flex:2;min-width:200px">
    <input class="in" id="nk" placeholder="مفتاح (اختياري)" dir="ltr" type="password" style="flex:1;min-width:120px"><button class="btn pri" id="na">إضافة</button></div></div>`);
  $("#na", add).onclick = () => {
    const name = $("#nn", add).value.trim(), url = $("#nu", add).value.trim();
    if (!name || !/^https?:\/\//.test(url)) return toast("اكتب الاسم والعنوان");
    const id = "s" + Date.now().toString(36);
    S.cfg.servers.push({ id, name, url, key: $("#nk", add).value.trim(), note: "", on: true, builtin: false });
    S.libs.add(id); saveCfg(); openSettings("libs");
  };
  p.appendChild(add);
  const rs = el(`<button class="btn sm">استرجاع قائمة المكتبات الأصلية</button>`);
  rs.onclick = async () => { if (!confirm("تُحذف الخوادم التي أضفتها وتعود القائمة الأصلية. متابعة؟")) return; S.cfg = (await call("cfg/reset", { part: "servers" })).cfg; S.libs = new Set(S.cfg.servers.filter(s => s.on).map(s => s.id)); openSettings("libs"); };
  p.appendChild(rs);
}

function setBase(p) {
  p.appendChild(el(`<div><h2>الأمر الأساسي</h2><p class="help">هذا ما يتلقاه الذكاء الاصطناعي قبل كل سؤال: كيف يبحث، وكيف ينقل، وكيف يجيب. عدّله كما تشاء، ويُحفظ تلقائيًا.
    تُضاف بعده المهمة المختارة، ثم إعدادات التقييد والطول، ثم تعليمات الخوادم نفسها.</p></div>`));
  const ta = el(`<textarea class="in prompt" rows="22"></textarea>`); ta.value = S.cfg.base;
  ta.oninput = () => { S.cfg.base = ta.value; saveCfg(); };
  p.appendChild(ta);
  const r = el(`<div class="row"><label class="ck"><input type="checkbox" ${S.cfg.serverInstr ? "checked" : ""}> أضف تعليمات كل خادم (كما يرسلها هو) إلى الأمر</label><div class="grow"></div><button class="btn sm">↶ استرجاع الأصل</button></div>`);
  $("input", r).onchange = e => { S.cfg.serverInstr = e.target.checked; saveCfg(); };
  $("button", r).onclick = () => { if (!confirm("استرجاع الأمر الأساسي الأصلي؟ يضيع تعديلك.")) return; S.cfg.base = S.defaults.base; ta.value = S.cfg.base; saveCfg(); };
  p.appendChild(r);
  if (S.qaf) {
    const q2 = el(`<details class="card"><summary style="cursor:pointer"><b>أمر قاف الأصلي كما يرسله خادمه (للاطلاع والمقارنة)</b></summary><div class="out" dir="ltr" style="text-align:left;max-height:none"></div></details>`);
    $(".out", q2).textContent = S.qaf;
    p.appendChild(q2);
  }
}

let editTask = null;
function setTasks(p) {
  p.appendChild(el(`<div><h2>المهام وأوامرها</h2><p class="help">كل مهمة أمر يُضاف إلى الأمر الأساسي حين تختارها. عدّل أوامرها، أو أضف مهامك الخاصة (مثلًا: «تحقيق نقول كتاب فلان»).</p></div>`));
  const tl = el(`<div class="tasklist"></div>`);
  if (!editTask || !S.cfg.tasks.find(t => t.id === editTask)) editTask = S.cfg.tasks[0].id;
  S.cfg.tasks.forEach(t => {
    const c = el(`<span class="chip${t.id === editTask ? " on" : ""}">${esc(t.icon || "")} ${esc(t.name)}</span>`);
    c.onclick = () => { editTask = t.id; openSettings("tasks"); };
    tl.appendChild(c);
  });
  const nb = el(`<span class="chip">＋ مهمة جديدة</span>`);
  nb.onclick = () => { const id = "t" + Date.now().toString(36); S.cfg.tasks.push({ id, name: "مهمة جديدة", icon: "⭐", prompt: "", builtin: false }); editTask = id; saveCfg(); openSettings("tasks"); };
  tl.appendChild(nb);
  p.appendChild(tl);
  const t = S.cfg.tasks.find(x => x.id === editTask), def = (S.defaults.tasks || []).find(x => x.id === t.id);
  const c = el(`<div class="card"><div class="row"><div style="width:80px"><label class="f">الرمز</label><input class="in" data-k="icon" value="${esc(t.icon || "")}"></div>
      <div style="flex:1"><label class="f">الاسم</label><input class="in" data-k="name" value="${esc(t.name)}"></div></div>
    <label class="f">أمر المهمة</label><textarea class="in prompt" data-k="prompt" rows="12" style="min-height:220px"></textarea>
    <div class="row"><button class="btn sm" data-a="up">↑ تقديم</button>${def ? `<button class="btn sm" data-a="reset">↶ أصل هذه المهمة</button>` : ""}<div class="grow"></div>${t.builtin ? "" : `<button class="btn sm" data-a="del" style="color:var(--err)">حذف المهمة</button>`}</div></div>`);
  $("textarea", c).value = t.prompt || "";
  $$("[data-k]", c).forEach(x => x.oninput = () => { t[x.dataset.k] = x.value; saveCfg(); if (x.dataset.k !== "prompt") $$(".tasklist .chip.on")[0].textContent = (t.icon || "") + " " + t.name; });
  const up = $("[data-a=up]", c); up.onclick = () => { const i = S.cfg.tasks.indexOf(t); if (i > 0) { S.cfg.tasks.splice(i, 1); S.cfg.tasks.splice(i - 1, 0, t); saveCfg(); openSettings("tasks"); } };
  const rs = $("[data-a=reset]", c); if (rs) rs.onclick = () => { Object.assign(t, { name: def.name, icon: def.icon, prompt: def.prompt }); saveCfg(); openSettings("tasks"); };
  const del = $("[data-a=del]", c); if (del) del.onclick = () => { if (!confirm("حذف المهمة؟")) return; S.cfg.tasks.splice(S.cfg.tasks.indexOf(t), 1); if (S.task === t.id) S.task = S.cfg.tasks[0].id; saveCfg(); openSettings("tasks"); };
  p.appendChild(c);
  const ra = el(`<button class="btn sm">استرجاع كل المهام الأصلية</button>`);
  ra.onclick = async () => { if (!confirm("تُحذف مهامك وتعديلاتك وتعود المهام الأصلية. متابعة؟")) return; S.cfg = (await call("cfg/reset", { part: "tasks" })).cfg; openSettings("tasks"); };
  p.appendChild(ra);
}

function setOpts(p) {
  const o = S.cfg.opts;
  p.appendChild(el(`<div><h2>التقييد والطول</h2><p class="help">الأصل: بلا تقييد؛ يبحث في كل كتب المكتبات المختارة. ما تكتبه هنا يُضاف إلى الأمر في كل بحث. اترك الخانة فارغة لتبقى مطلقة.</p></div>`));
  const f = [["school", "المنهج", "مثال: أهل السنة والجماعة، والكتب المعتمدة في المذاهب الأربعة"],
    ["prefer", "كتب ومؤلفون تقدّمهم وتثق بهم", "مثال: فتح الباري، والمغني لابن قدامة، وكتب ابن رشد"],
    ["exclude", "كتب ومؤلفون مستبعدون", "مثال: كتب المعاصرين"],
    ["era", "الحقبة", "مثال: المتقدمون حتى سنة 500 هـ"],
    ["extra", "توجيهات أخرى", "مثال: انقل النصوص بتشكيلها، واذكر الطبعة إن ظهرت"]];
  const c = el(`<div class="card"></div>`);
  f.forEach(([k, l, ph]) => {
    c.appendChild(el(`<label class="f">${esc(l)}</label>`));
    const x = el(`<textarea class="in" rows="2" placeholder="${esc(ph)}"></textarea>`); x.value = o[k] || "";
    x.oninput = () => { o[k] = x.value; saveCfg(); };
    c.appendChild(x);
  });
  p.appendChild(c);
  const d = el(`<div class="card"><b>الأصل في كل بحث جديد</b>
    <div class="row"><span style="width:90px">طول الجواب</span><div class="seg" id="oL"><span data-v="0">موجز</span><span data-v="1">متوسط</span><span data-v="2">مطوّل</span></div></div>
    <div class="row"><span style="width:90px">عمق البحث</span><div class="seg" id="oD"><span data-v="0">سريع (5)</span><span data-v="1">متوسط (12)</span><span data-v="2">عميق (25)</span></div></div>
    <div class="muted small">الرقم: أكثر عدد من عمليات البحث والقراءة في السؤال الواحد.</div></div>`);
  const draw = () => {
    $$("#oL span", d).forEach(s => { s.classList.toggle("on", +s.dataset.v === o.len); s.onclick = () => { o.len = +s.dataset.v; S.len = o.len; saveCfg(); draw(); segs(); }; });
    $$("#oD span", d).forEach(s => { s.classList.toggle("on", +s.dataset.v === o.depth); s.onclick = () => { o.depth = +s.dataset.v; S.depth = o.depth; saveCfg(); draw(); segs(); }; });
  };
  draw(); p.appendChild(d);
}

async function setPreview(p) {
  p.appendChild(el(`<div><h2>معاينة الأمر الكامل</h2><p class="help">هذا نص الأمر الخلفي كما سيصل إلى الذكاء الاصطناعي بالإعدادات الحالية والمهمة المختارة (${esc(taskOf(S.task).name)})، قبل أن تُضاف إليه تعليمات الخوادم وأدواتها.</p></div>`));
  const o = el(`<div class="out" style="max-height:none;font-family:var(--read);font-size:16px">يُجهَّز…</div>`); p.appendChild(o);
  await saveCfg(true);
  try { const r = await call("prompt", request("(سؤالك هنا)", S.task)); o.textContent = r.system; } catch (e) { o.textContent = e.message; }
  const b = el(`<div class="row"><button class="btn sm">نسخ</button></div>`); $("button", b).onclick = () => { copyText(o.textContent); toast("نُسخ"); }; p.appendChild(b);
}

function setView(p) {
  const v = S.cfg.view;
  p.appendChild(el(`<div><h2>الخط والعرض</h2></div>`));
  const c = el(`<div class="card">
    <label class="f">خط النصوص</label><select class="in" id="vf">${["Amiri", "Scheherazade", "Naskh", "Markazi", "Lateef", "Tajawal", "Cairo", "IBM Plex Arabic", "Readex", "Traditional Arabic"].map(f => `<option ${f === v.font ? "selected" : ""}>${f}</option>`).join("")}</select>
    <div class="row"><span style="width:110px">حجم الخط</span><input type="range" min="13" max="34" id="vs" value="${v.size}"><b id="vsn">${v.size}</b></div>
    <div class="row"><span style="width:110px">تباعد الأسطر</span><input type="range" min="1.4" max="2.6" step="0.05" id="vl" value="${v.lh}"><b id="vln">${v.lh}</b></div>
    <div class="row"><span style="width:110px">عرض النص</span><input type="range" min="560" max="1400" step="20" id="vw" value="${v.width}"><b id="vwn">${v.width}</b></div>
    <label class="f">الألوان</label><div class="seg" id="vt">${[["auto", "مثل البرنامج"], ["paper", "ورقي"], ["white", "أبيض"], ["green", "أخضر"], ["night", "ليلي"]].map(([k, n]) => `<span data-v="${k}">${n}</span>`).join("")}</div>
    <div class="ans" style="margin-top:14px">بسم الله الرحمن الرحيم. <b>هذا مثال للنص</b> بالخط والحجم المختار، ﴿وَقُل رَّبِّ زِدْنِي عِلْمًا﴾ [طه: 114].</div></div>`);
  $("#vf", c).onchange = e => { v.font = e.target.value; applyView(); saveCfg(); };
  [["vs", "size", "vsn"], ["vl", "lh", "vln"], ["vw", "width", "vwn"]].forEach(([i, k, n]) => $("#" + i, c).oninput = e => { v[k] = +e.target.value; $("#" + n, c).textContent = v[k]; applyView(); saveCfg(); });
  const dt = () => $$("#vt span", c).forEach(s => { s.classList.toggle("on", s.dataset.v === v.theme); s.onclick = () => { v.theme = s.dataset.v; applyView(); saveCfg(); dt(); }; });
  dt(); p.appendChild(c);
}

function setHl(p) {
  const h = S.cfg.hl;
  p.appendChild(el(`<div><h2>التظليل والتحقيق</h2><p class="help">ظلّل نصًّا في أي كتاب أو مقال في البرنامج${AND ? "، أو في أي تطبيق على الهاتف (من قائمة النص المظلَّل: «تحقيق في مكتبتي»)" : ""}، فينتقل إلى هنا. اختر ماذا يحدث بعدها:</p></div>`));
  const c = el(`<div class="card"><label class="ck"><input type="checkbox" id="ha" ${h.ask ? "checked" : ""}> اسألني كل مرة عن نوع التحقيق</label>
    <label class="f">نوع التحقيق الأصلي</label><div class="tasklist" id="ht"></div></div>`);
  $("#ha", c).onchange = e => { h.ask = e.target.checked; saveCfg(); };
  const draw = () => { const b = $("#ht", c); b.innerHTML = ""; S.cfg.tasks.forEach(t => { const x = el(`<span class="chip${t.id === h.task ? " on" : ""}">${esc(t.icon)} ${esc(t.name)}</span>`); x.onclick = () => { h.task = t.id; saveCfg(); draw(); }; b.appendChild(x); }); };
  draw(); p.appendChild(c);
}

function setHelp(p) {
  p.appendChild(el(`<div><h2>كيف يعمل الباحث</h2><div class="card" style="line-height:2">
    <b>١. البرنامج وسيط.</b> يتصل بخوادم المكتبات (MCP)، ويعرض أدواتها على الذكاء الاصطناعي الذي اخترته.<br>
    <b>٢. الذكاء الاصطناعي عقل.</b> يقرأ الأمر الأساسي والمهمة وسؤالك، فيقرر بماذا يبحث وفي أي مكتبة، ثم يطلب قراءة الصفحات.<br>
    <b>٣. البرنامج ينفّذ</b> كل بحث وقراءة على الخوادم، ويعيد النصوص إلى الذكاء الاصطناعي، ويعرض لك المسار خطوة خطوة.<br>
    <b>٤. الجواب</b> يُكتب من النصوص بروابطها، ويُحفظ في فهرس البحوث، وتستطيع متابعة السؤال فيه.<br><br>
    <b>«افتح في Claude»:</b> يجهّز الأمر الكامل نفسه ويفتح Claude باشتراكك، فيبحث بخوادمك المربوطة فيه. والجواب هناك؛ ${AND ? "وتستطيع إرجاعه إلى هنا بزر «مشاركة» في Claude ثم «حفظ في بحوث مكتبتي»." : "انسخه إن أردت حفظه."}
  </div></div>`));
  const r = el(`<button class="btn sm">استرجاع كل الإعدادات الأصلية (تبقى المفاتيح)</button>`);
  r.onclick = async () => { if (!confirm("استرجاع كل إعدادات الباحث الأصلية؟")) return; S.cfg = (await call("cfg/reset", { part: "all" })).cfg; S.libs = new Set(S.cfg.servers.filter(s => s.on).map(s => s.id)); applyView(); openSettings("help"); };
  p.appendChild(r);
}

// ------------------------------------------------------------------ النص الوارد (من التظليل)
function incoming(text, task, save, src) {
  text = String(text || "").trim(); if (!text) return;
  if (save) return saveShared(text);
  const h = S.cfg.hl;
  if (task) { S.task = task; drawComposer(); q.value = text; return go(); }
  if (!h.ask) { S.task = h.task; drawComposer(); q.value = text; return go(); }
  S.sid = ""; S.turns = []; drawFeed();
  const where = () => (DESK && h.where === "claude") ? "claude" : "here";
  const d = dialog(`<h3>تحقيق النص المظلَّل</h3><div class="qprev">${esc(text)}</div>
    ${DESK ? `<div class="row" style="margin-top:10px"><span class="muted small">أين يجري التحقيق؟</span><div class="seg" id="iw"><span data-v="here">هنا في مكتبتي</span><span data-v="claude">🖥 Claude للحاسوب (باشتراكك)</span></div></div>` : ""}
    <div class="tcards"></div>
    <div class="acts2"><button class="btn" id="ie">ضعه في مربع الكتابة فقط</button><button class="btn" id="ic">افتح في Claude</button></div>`);
  S.cfg.tasks.forEach(t => {
    const c = el(`<div class="tcard"><div class="e">${esc(t.icon)}</div><b>${esc(t.name)}</b></div>`);
    c.onclick = () => { closeDialog(); if (where() === "claude") return sendToClaude(text, t.id, src); S.task = t.id; drawComposer(); q.value = text; go(); };
    $(".tcards", d).appendChild(c);
  });
  if (DESK) { const dw = () => $$("#iw span", d).forEach(x => { x.classList.toggle("on", x.dataset.v === where()); x.onclick = () => { h.where = x.dataset.v; saveCfg(); dw(); }; }); dw(); }
  $("#ie", d).onclick = () => { closeDialog(); q.value = text; q.dispatchEvent(new Event("input")); q.focus(); };
  $("#ic", d).onclick = () => { closeDialog(); openClaude(text, h.task); };
}
// ------------------------------------------------------------------ Claude للحاسوب (ويندوز)
async function sendToClaude(text, task, src) {
  text = (text || "").trim();
  if (!text) return toast("اكتب السؤال أو الصق النص أولًا");
  try { await call("pending/set", Object.assign(request(text, task || S.task), { src: src || "" })); } catch (e) { return toast(e.message); }
  await copyText("حقّق");
  let st = null; try { st = await call("bridge/status"); } catch (e) { }
  const d = dialog(`<h3>🖥 أُرسل إلى Claude للحاسوب</h3><div class="qprev">${esc(text.slice(0, 600))}${text.length > 600 ? "…" : ""}</div>
    <p style="line-height:2">افتح <b>Claude للحاسوب</b> واكتب له: <b style="font-size:20px">حقّق</b> <span class="muted small">(منسوخة، الصقها بـ Ctrl+V)</span><br>
    فيأخذ النص والمهمة «${esc(taskOf(task || S.task).name)}» وأوامرها من هنا، ويبحث بخوادمه، ثم يحفظ الجواب هنا ويظهر لك تلقائيًا.</p>
    ${st && !st.linked ? `<p class="out bad">لم يُربط Claude للحاسوب بمكتبتي بعد: اضغط «اربط الآن» مرة واحدة، ثم أغلق Claude وافتحه.</p>` : ""}
    <div class="acts2">${st && !st.linked ? `<button class="btn pri" id="bl">اربط الآن</button>` : ""}<button class="btn" id="bo">افتح Claude</button><button class="btn" id="bx">تم</button></div>`);
  $("#bx", d).onclick = closeDialog;
  $("#bo", d).onclick = () => { openUrl("claude://"); closeDialog(); };
  const bl = $("#bl", d); if (bl) bl.onclick = () => { closeDialog(); openSettings("bridge"); };
}
let lastSaved = null;
async function pollSaved() {
  if (MOCK || AND) return;
  try {
    const r = await call("pending/state");
    if (lastSaved !== null && r.savedId && r.savedId !== lastSaved) {
      await refreshHist();
      if (!S.run) openSession(r.savedId);
      toast("✓ وصل جواب Claude وحُفظ في فهرس البحوث", 4000);
    }
    lastSaved = r.savedId || "";
  } catch (e) { }
  setTimeout(pollSaved, document.hidden ? 15000 : 5000);
}
async function setBridge(p) {
  p.appendChild(el(`<div><h2>ربط Claude للحاسوب</h2><p class="help">يجعل برنامج <b>Claude للحاسوب</b> (Claude Desktop، باشتراكك في claude.ai، بلا مفتاح) متصلًا بمكتبتي.
    بعده: تظلّل نصًّا ← «تحقيق» ← تختار «🖥 Claude للحاسوب» والمهمة ← تكتب في Claude: <b>حقّق</b> ← فيأخذ النص وأوامرك من هنا، ويبحث بخوادمه (الشاملة، قاف، تراث…)، ويحفظ الجواب هنا تلقائيًا.</p></div>`));
  const c = el(`<div class="card">يُفحص…</div>`); p.appendChild(c);
  let st;
  try { st = await call("bridge/status"); } catch (e) { c.textContent = e.message; return; }
  c.innerHTML = `<div class="row" style="margin:0"><b style="font-size:17px">${st.linked ? "✓ مربوط" : "✗ غير مربوط بعد"}</b><div class="grow"></div>
      <button class="btn pri" id="bi">${st.linked ? "أعد الربط" : "اربط الآن"}</button>${st.linked ? `<button class="btn" id="br">أزل الربط</button>` : ""}</div>
    <div class="muted small" style="margin-top:6px">${st.claude ? "وُجد Claude للحاسوب على هذا الجهاز." : "لم أجد Claude للحاسوب بعد: نزّله من claude.ai/download وسجّل بحسابك، ثم اضغط «اربط الآن»."}</div>
    <div class="o"></div>`;
  const o = $(".o", c);
  const inst = async remove => {
    try {
      const r = await call("bridge/install", { remove });
      o.className = "o out ok";
      o.textContent = (remove ? "أُزيل الربط من:\n" : "✓ رُبط في:\n") + r.written.join("\n") + "\n\nالآن أغلق Claude للحاسوب تمامًا (من أيقونته بجانب الساعة ← Quit) ثم افتحه، فتظهر أدوات «maktabati» عنده.";
      setTimeout(() => openSettings("bridge"), 6000);
    } catch (e) { o.className = "o out bad"; o.textContent = "✗ " + e.message; }
  };
  $("#bi", c).onclick = () => inst(false);
  const br = $("#br", c); if (br) br.onclick = () => inst(true);
  p.appendChild(el(`<div class="card" style="line-height:2"><b>الخطوات (مرة واحدة)</b><br>
    ١. نزّل Claude للحاسوب من claude.ai/download وسجّل بحسابك (اشتراكك نفسه).<br>
    ٢. اضغط «اربط الآن» أعلاه.<br>
    ٣. أغلق Claude تمامًا (أيقونته بجانب الساعة ← Quit) ثم افتحه.<br>
    ٤. جرّب: ظلّل نصًّا في كتاب ← «تحقيق» ← «🖥 Claude للحاسوب» ← اختر المهمة ← اكتب في Claude: <b>حقّق</b>.<br>
    <span class="muted small">مكتبتي يجب أن تكون مفتوحة؛ وإن كانت مغلقة يفتحها Claude بنفسه.</span></div>`));
  const det = el(`<details class="card"><summary style="cursor:pointer"><b>للمتقدمين: الإعداد يدويًا</b></summary><p class="help">أضف هذا إلى ملف claude_desktop_config.json داخل "mcpServers":</p><div class="out" dir="ltr" style="text-align:left"></div>
    <p class="help">ملفات الإعداد على هذا الجهاز:</p><div class="out" dir="ltr" style="text-align:left"></div></details>`);
  $$(".out", det)[0].textContent = JSON.stringify({ maktabati: st.server }, null, 2);
  $$(".out", det)[1].textContent = st.configs.map(x => (x.linked ? "✓ " : x.exists ? "• " : "○ ") + x.path).join("\n") || "—";
  p.appendChild(det);
  if (st.pending) {
    const pc = el(`<div class="card"><b>آخر نص أُرسل إلى Claude</b> <span class="tag">${st.pending.status === "done" ? "حُفظ جوابه" : "ينتظر «حقّق»"}</span><div class="qprev" style="margin-top:6px;font-family:var(--read);white-space:pre-wrap"></div></div>`);
    $(".qprev", pc).textContent = (st.pending.taskName || "") + ": " + (st.pending.text || "").slice(0, 500);
    p.appendChild(pc);
  }
}

// جواب من Claude أُرسل بالمشاركة: يُحفظ في الفهرس
function saveShared(text) {
  const d = dialog(`<h3>حفظ في بحوث مكتبتي</h3><div class="qprev">${esc(text.slice(0, 1500))}${text.length > 1500 ? "…" : ""}</div>
    <label class="f">السؤال أو العنوان</label><input class="in" id="st" placeholder="مثال: حكم كذا">
    <div class="acts2"><button class="btn" id="sc">إلغاء</button><button class="btn pri" id="ss">حفظ</button></div>`);
  $("#sc", d).onclick = closeDialog;
  $("#ss", d).onclick = async () => {
    const title = $("#st", d).value.trim() || text.split("\n")[0].slice(0, 70);
    try { const r = await call("hist/import", { title, answer: text }); closeDialog(); await refreshHist(); openSession(r.id); toast("حُفظ في فهرس البحوث"); }
    catch (e) { toast(e.message); }
  };
}
function back() {
  if (!$("#dlg").classList.contains("hidden")) { closeDialog(); return true; }
  if (!$("#set").classList.contains("hidden")) { $("#sClose").click(); return true; }
  if (document.body.classList.contains("focus")) { $("#focusOut").click(); return true; }
  if (innerWidth <= 820 && !$("#hist").classList.contains("off")) { toggleHist(false); return true; }
  if (S.turns.length) { newSession(); return true; }
  return false;
}
window.MKR = { incoming, back };

// ------------------------------------------------------------------ البدء
async function boot() {
  try { await load(); } catch (e) { document.body.innerHTML = `<div style="padding:30px;font-size:18px">تعذّر التحميل: ${esc(e.message)}</div>`; return; }
  if (S.cfg.view.hist === false || innerWidth <= 820) $("#hist").classList.add("off");
  drawComposer(); drawFeed(); refreshHist(); pollSaved();
  const h = new URLSearchParams(location.hash.slice(1));
  if (h.get("q")) incoming(h.get("q"), h.get("task") || "", h.get("save") === "1", h.get("src") || "");
  if (AND && MKAndroid.pending) { const pd = MKAndroid.pending(); if (pd) { const o = JSON.parse(pd); incoming(o.text, o.task, o.save); } }
}
addEventListener("message", e => { if (e.data && e.data.mkr) incoming(e.data.text, e.data.task, e.data.save, e.data.src); });

// ------------------------------------------------------------------ وضع التجربة (بلا خادم)
const Mock = {
  cfg: null, runs: {},
  async call(m, d) {
    await new Promise(r => setTimeout(r, 120));
    if (!this.cfg) this.cfg = JSON.parse(JSON.stringify(MOCK_CFG));
    if (m === "cfg") return { cfg: this.cfg, defaults: JSON.parse(JSON.stringify(MOCK_CFG)), local: true };
    if (m === "cfg/set") { this.cfg = d.cfg; return { ok: true }; }
    if (m === "hist") return { list: [{ id: "a1", title: "حكم الجمع بين الصلاتين في المطر", task: "madhahib", updated: Date.now() - 3e6, n: 2 }, { id: "a2", title: "«اطلبوا العلم ولو بالصين»", task: "hadith", updated: Date.now() - 9e7, n: 1, pin: true }, { id: "a3", title: "ماذا قال ابن رشد في القياس", task: "general", updated: Date.now() - 9e8, n: 1, folder: "ابن رشد" }] };
    if (m === "prompt") return { system: this.cfg.base + "\n\nالمهمة: …", claude: "…" };
    if (m === "run") { const id = Date.now(); this.runs[id] = { t0: Date.now() }; return { id }; }
    if (m === "poll") {
      const el = Date.now() - this.runs[d.id].t0, ev = [];
      ev.push({ k: "note", t: "أتصل بـ«المكتبة الشاملة»…" });
      if (el > 600) ev.push({ k: "call", id: "c1", srv: "المكتبة الشاملة", tool: "shamela_search", args: { query: "اطلبوا العلم ولو بالصين" } });
      if (el > 1200) ev.push({ k: "res", id: "c1", ok: true, n: 5400, ms: 1300, t: "1. المقاصد الحسنة للسخاوي ص 86: حديث «اطلبوا العلم ولو بالصين» …" });
      if (el > 1200) ev.push({ k: "call", id: "c2", srv: "تراث", tool: "search_turath", args: { q: "ولو بالصين" } });
      if (el > 1800) ev.push({ k: "res", id: "c2", ok: true, n: 3100, ms: 900, t: "…" });
      const done = el > 2400;
      if (done) ev.push({ k: "answer", t: MOCK_ANS });
      return { events: ev.slice(d.from), next: ev.length, status: done ? "done" : "run", answer: done ? MOCK_ANS : "", session: done ? "a2" : null };
    }
    if (m === "hist/get") return { s: { id: d.id, title: "x", turns: [{ q: "اطلبوا العلم ولو بالصين", task: "hadith", taskName: "تخريج حديث", answer: MOCK_ANS, trail: [] }] } };
    return { ok: true, text: "الاتصال يعمل", tools: [], ms: 300, instructions: "" };
  }
};
const MOCK_ANS = "## الخلاصة\nالحديث **ضعيف جدًا**، بل حكم بعض الأئمة بوضعه، كما نقل [السخاوي في المقاصد الحسنة](https://shamela.ws/book/1/86).\n\n## التخريج\n- رواه ابن عدي في الكامل، والبيهقي في شعب الإيمان.\n- قال ابن حبان: «باطل لا أصل له».\n\n> «اطلبوا العلم ولو بالصين، فإن طلب العلم فريضة على كل مسلم»\n\n| الكتاب | المؤلف | الموضع |\n|---|---|---|\n| المقاصد الحسنة | السخاوي | ص 86 |\n| الموضوعات | ابن الجوزي | 1/215 |";
const MOCK_CFG = { v: 1, provider: 0, providers: [{ name: "Google Gemini — مجاني بمفتاح", url: "https://generativelanguage.googleapis.com/v1beta/openai", model: "gemini-2.5-flash", note: "مفتاح مجاني من aistudio.google.com", key: "" }, { name: "Claude — بمفتاح API", url: "https://api.anthropic.com/v1", model: "claude-sonnet-5-5", note: "", key: "" }],
  servers: [{ id: "shamela", name: "المكتبة الشاملة", url: "https://qurangallery.com/mcp/", note: "8,500 كتاب", on: true, builtin: true }, { id: "turath", name: "تراث", url: "https://mcp.turath.io/mcp/", on: true, builtin: true }, { id: "aljam3", name: "الجامع", url: "https://aljam3.com/mcp", on: false, builtin: true }, { id: "islamic", name: "القرآن والحديث", url: "https://mcp.islamiccontent.org/mcp", on: true, builtin: true }, { id: "local", name: "كتب مكتبتي", url: "", on: true, builtin: true }],
  base: "أنت باحث في مكتبات كتب التراث الإسلامي العربية…", serverInstr: true,
  tasks: [{ id: "general", name: "بحث عام", icon: "🔎", prompt: "أجب عن سؤال المستخدم من الكتب.", builtin: true }, { id: "quote", name: "تحقيق مقولة", icon: "📜", prompt: "النص المعطى مقولة أو نقل منسوب. ابحث عنه في الكتب، ثم بيّن:", builtin: true }, { id: "hadith", name: "تخريج حديث", icon: "📗", prompt: "النص المعطى حديث أو أثر. خرّجه من الكتب:", builtin: true }, { id: "ayah", name: "تحقيق آية", icon: "📖", prompt: "النص المعطى آية أو منسوب إلى القرآن.", builtin: true }, { id: "refute", name: "تفكيك مقولة ونقدها", icon: "🧩", prompt: "النص المعطى مقولة أو دعوى. فكّكها:", builtin: true }, { id: "madhahib", name: "أقوال المذاهب", icon: "⚖️", prompt: "اجمع أقوال المذاهب في المسألة", builtin: true }, { id: "free", name: "أمر حرّ", icon: "✍️", prompt: "", builtin: true }],
  opts: { len: 1, depth: 1, school: "", prefer: "", exclude: "", era: "", extra: "" }, hl: { task: "quote", ask: true }, view: { font: "Amiri", size: 19, lh: 1.95, width: 880, theme: "auto" } };

boot();
