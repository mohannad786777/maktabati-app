"use strict";
// مكتبتي الشاملة — ويندوز: النواة (التبويبات، الرئيسية، المكتبة، المهام، الإعدادات)

const $ = (s, r = document) => r.querySelector(s);
const $$ = (s, r = document) => Array.from(r.querySelectorAll(s));
const esc = s => String(s ?? "").replace(/[&<>"']/g, c => ({ "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;" }[c]));
const el = html => { const t = document.createElement("template"); t.innerHTML = html.trim(); return t.content.firstElementChild; };
const arNum = n => Number(n || 0).toLocaleString("ar-EG");
const sleep = ms => new Promise(r => setTimeout(r, ms));
const S = { state: null, cats: [], prefs: {}, books: new Map() };

async function api(path, body, raw) {
  const opt = body === undefined ? {} : { method: "POST", headers: { "Content-Type": "application/json" }, body: JSON.stringify(body) };
  const r = await fetch("/api/" + path, opt);
  if (raw) return r;
  const t = await r.text();
  let j; try { j = JSON.parse(t); } catch (e) { j = { error: t }; }
  if (!r.ok || (j && j.error && !Array.isArray(j))) throw new Error(j.error || ("خطأ " + r.status));
  return j;
}

function toast(msg, ms = 2600) {
  const t = $("#toast"); t.textContent = msg; t.style.display = "block";
  clearTimeout(toast._t); toast._t = setTimeout(() => t.style.display = "none", ms);
}
function fail(e) { console.error(e); toast("⚠ " + (e && e.message ? e.message : e), 4500); }

// ------------------------------------------------------------------ الأيقونات
const IC = {
  home: '<path d="M3 11.5 12 4l9 7.5"/><path d="M5 10v10h5v-6h4v6h5V10"/>',
  books: '<path d="M4 19V5a2 2 0 0 1 2-2h3v18H6a2 2 0 0 1-2-2Z"/><path d="M9 3h3v18H9"/><path d="m14 4 3-1 4 17-3 1Z"/>',
  search: '<circle cx="11" cy="11" r="7"/><path d="m20 20-4-4"/>',
  sources: '<path d="M12 3a9 9 0 1 0 0 18 9 9 0 0 0 0-18Z"/><path d="M3 12h18M12 3c3 3.5 3 14.5 0 18M12 3c-3 3.5-3 14.5 0 18"/>',
  research: '<path d="M4 19V5h6v14Z"/><path d="M6.5 8h1.5M6.5 11h1.5"/><circle cx="16" cy="12" r="4"/><path d="m19 15 2.5 2.5"/>',
  verify: '<path d="M9 12l2 2 4-4"/><path d="M12 3l7 3v6c0 4.5-3 7.5-7 9-4-1.5-7-4.5-7-9V6Z"/>',
  ai: '<path d="M12 3v3M12 18v3M3 12h3M18 12h3M5.6 5.6l2.1 2.1M16.3 16.3l2.1 2.1M5.6 18.4l2.1-2.1M16.3 7.7l2.1-2.1"/><circle cx="12" cy="12" r="3.5"/>',
  mark: '<path d="M6 3h12v18l-6-4-6 4Z"/>',
  pdf: '<path d="M6 3h8l5 5v13H6Z"/><path d="M14 3v5h5"/><path d="M9 14h6M9 17h4"/>',
  local: '<ellipse cx="12" cy="5.5" rx="7" ry="2.5"/><path d="M5 5.5v13c0 1.4 3.1 2.5 7 2.5s7-1.1 7-2.5v-13"/><path d="M5 12c0 1.4 3.1 2.5 7 2.5s7-1.1 7-2.5"/>',
  jobs: '<path d="M12 3v12"/><path d="m7 10 5 5 5-5"/><path d="M4 19h16"/>',
  settings: '<circle cx="12" cy="12" r="3"/><path d="M19.4 15a1.7 1.7 0 0 0 .3 1.8l.1.1a2 2 0 1 1-2.8 2.8l-.1-.1a1.7 1.7 0 0 0-1.8-.3 1.7 1.7 0 0 0-1 1.5V21a2 2 0 1 1-4 0v-.1a1.7 1.7 0 0 0-1.1-1.5 1.7 1.7 0 0 0-1.8.3l-.1.1a2 2 0 1 1-2.8-2.8l.1-.1a1.7 1.7 0 0 0 .3-1.8 1.7 1.7 0 0 0-1.5-1H3a2 2 0 1 1 0-4h.1a1.7 1.7 0 0 0 1.5-1.1 1.7 1.7 0 0 0-.3-1.8l-.1-.1a2 2 0 1 1 2.8-2.8l.1.1a1.7 1.7 0 0 0 1.8.3H9a1.7 1.7 0 0 0 1-1.5V3a2 2 0 1 1 4 0v.1a1.7 1.7 0 0 0 1 1.5 1.7 1.7 0 0 0 1.8-.3l.1-.1a2 2 0 1 1 2.8 2.8l-.1.1a1.7 1.7 0 0 0-.3 1.8V9a1.7 1.7 0 0 0 1.5 1H21a2 2 0 1 1 0 4h-.1a1.7 1.7 0 0 0-1.5 1Z"/>',
  import: '<path d="M12 15V3"/><path d="m7 8 5-5 5 5"/><path d="M4 15v4a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2v-4"/>',
  theme: '<path d="M21 12.8A9 9 0 1 1 11.2 3a7 7 0 0 0 9.8 9.8Z"/>',
  win: '<rect x="3" y="4" width="18" height="16" rx="2"/><path d="M3 9h18"/>',
  toc: '<path d="M8 6h13M8 12h13M8 18h13M3 6h.01M3 12h.01M3 18h.01"/>',
  prev: '<path d="m9 18 6-6-6-6"/>', next: '<path d="m15 18-6-6 6-6"/>',
  first: '<path d="m6 18 6-6-6-6M13 18l6-6-6-6"/>', last: '<path d="m18 18-6-6 6-6M11 18l-6-6 6-6"/>',
  plus: '<path d="M12 5v14M5 12h14"/>', minus: '<path d="M5 12h14"/>',
  copy: '<rect x="9" y="9" width="12" height="12" rx="2"/><path d="M5 15H4a1 1 0 0 1-1-1V4a1 1 0 0 1 1-1h10a1 1 0 0 1 1 1v1"/>',
  edit: '<path d="M12 20h9"/><path d="M16.5 3.5a2.1 2.1 0 0 1 3 3L7 19l-4 1 1-4Z"/>',
  split: '<rect x="3" y="4" width="18" height="16" rx="2"/><path d="M12 4v16"/>',
  info: '<circle cx="12" cy="12" r="9"/><path d="M12 11v6M12 7.5v.5"/>',
  print: '<path d="M6 9V3h12v6"/><rect x="3" y="9" width="18" height="8" rx="2"/><path d="M6 14h12v7H6Z"/>',
  note: '<path d="M4 4h16v12l-4 4H4Z"/><path d="M16 20v-4h4"/>',
  font: '<path d="M4 20 10 4h1l6 16M6.5 14h8"/><path d="M17 20h4"/>',
  side: '<rect x="3" y="4" width="18" height="16" rx="2"/><path d="M15 4v16"/>',
  folder: '<path d="M3 6a2 2 0 0 1 2-2h4l2 2h8a2 2 0 0 1 2 2v10a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2Z"/>',
  clock: '<circle cx="12" cy="12" r="9"/><path d="M12 7v5l3 3"/>',
  export: '<path d="M12 3v12"/><path d="m7 10 5 5 5-5"/><path d="M5 21h14"/>',
  trash: '<path d="M3 6h18M8 6V4h8v2M6 6l1 14h10l1-14"/>',
  backup: '<path d="M4 7c0-2 3.6-3 8-3s8 1 8 3-3.6 3-8 3-8-1-8-3Z"/><path d="M4 7v10c0 2 3.6 3 8 3s8-1 8-3V7"/><path d="M4 12c0 2 3.6 3 8 3s8-1 8-3"/>',
  quran: '<path d="M12 6c-2-1.5-5-2-8-1.5v13c3-.5 6 0 8 1.5 2-1.5 5-2 8-1.5v-13c-3-.5-6 0-8 1.5Z"/><path d="M12 6v13"/>',
  cont: '<path d="M7 3h10v7H7zM7 14h10v7H7z"/>', web: '<path d="M14 3h7v7"/><path d="M10 14 21 3"/><path d="M19 14v5a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2V7a2 2 0 0 1 2-2h5"/>',
};
const ic = (n, s = 20) => `<svg viewBox="0 0 24 24" width="${s}" height="${s}" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round">${IC[n] || ""}</svg>`;

// ------------------------------------------------------------------ النوافذ المنبثقة
function modal(html, wide) {
  const d = $("#dlg"); d.className = "dlg" + (wide ? " wide" : ""); d.innerHTML = html; $("#modal").classList.add("on");
  const f = d.querySelector("input:not([type=checkbox]),textarea,select"); if (f) setTimeout(() => f.focus(), 30);
  return d;
}
function closeModal() { $("#modal").classList.remove("on"); $("#dlg").innerHTML = ""; }
$("#modal").addEventListener("mousedown", e => { if (e.target.id === "modal") closeModal(); });
function ask(title, label, val = "", multi = false) {
  return new Promise(res => {
    const d = modal(`<h3>${esc(title)}</h3><div class="muted small" style="margin-bottom:6px">${esc(label)}</div>
      ${multi ? `<textarea class="in" rows="6" id="askv">${esc(val)}</textarea>` : `<input class="in" style="width:100%" id="askv" value="${esc(val)}">`}
      <div class="acts"><button class="btn pri" id="askok">موافق</button><button class="btn" id="askno">إلغاء</button></div>`);
    const done = v => { closeModal(); res(v); };
    $("#askok", d).onclick = () => done($("#askv", d).value);
    $("#askno", d).onclick = () => done(null);
    $("#askv", d).addEventListener("keydown", e => { if (e.key === "Enter" && !multi) done($("#askv", d).value); });
  });
}
function confirmDlg(msg, okLabel = "نعم") {
  return new Promise(res => {
    const d = modal(`<h3>تأكيد</h3><div style="line-height:1.9">${msg}</div><div class="acts"><button class="btn pri" id="cok">${esc(okLabel)}</button><button class="btn" id="cno">إلغاء</button></div>`);
    $("#cok", d).onclick = () => { closeModal(); res(true); };
    $("#cno", d).onclick = () => { closeModal(); res(false); };
  });
}
function pick(title, items) { // items: [{label, value}]
  return new Promise(res => {
    const d = modal(`<h3>${esc(title)}</h3><input class="in" style="width:100%;margin-bottom:8px" placeholder="تصفية…" id="pf"><div id="pl" style="max-height:55vh;overflow:auto"></div>`);
    const fill = () => {
      const k = norm($("#pf", d).value);
      $("#pl", d).innerHTML = "";
      items.filter(i => !k || norm(i.label).includes(k)).forEach(i => {
        const r = el(`<div class="cat">${esc(i.label)}</div>`);
        r.onclick = () => { closeModal(); res(i.value); };
        $("#pl", d).appendChild(r);
      });
    };
    $("#pf", d).oninput = fill; fill();
  });
}
let menuEl = null;
function menu(x, y, items) {
  if (menuEl) menuEl.remove();
  menuEl = el(`<div class="menu"></div>`);
  items.forEach(it => {
    if (it === "-") { menuEl.appendChild(el("<hr>")); return; }
    const d = el(`<div>${esc(it[0])}</div>`); d.onclick = () => { menuEl.remove(); menuEl = null; it[1](); }; menuEl.appendChild(d);
  });
  document.body.appendChild(menuEl);
  const r = menuEl.getBoundingClientRect();
  menuEl.style.left = Math.max(6, Math.min(x - r.width, innerWidth - r.width - 6)) + "px";
  menuEl.style.top = Math.min(y, innerHeight - r.height - 6) + "px";
}
document.addEventListener("mousedown", e => { if (menuEl && !menuEl.contains(e.target)) { menuEl.remove(); menuEl = null; } });

// ------------------------------------------------------------------ تطبيع العربية (كما في النواة)
function fold(ch) {
  switch (ch) {
    case "أ": case "إ": case "آ": case "ٱ": return "ا";
    case "ى": case "ئ": case "ی": return "ي";
    case "ؤ": return "و"; case "ة": return "ه"; case "ک": return "ك";
  }
  const c = ch.charCodeAt(0); if (c >= 0x660 && c <= 0x669) return String(c - 0x660);
  return ch;
}
const DIAC = /[ً-ٰٟـۖ-ۭ]/g;
function norm(s) { return String(s || "").replace(DIAC, "").split("").map(fold).join("").toLowerCase().replace(/[^\p{L}\p{N}]+/gu, " ").trim(); }
const CLS = { "ا": "[اأإآٱ]", "ي": "[يىئی]", "ه": "[هة]", "و": "[وؤ]", "ك": "[كک]" };
function flexRe(word) {
  return word.split("").map(c => (CLS[c] || c.replace(/[.*+?^${}()|[\]\\]/g, "\\$&")) + "[\\u064B-\\u065F\\u0670\\u0640]*").join("");
}
function highlight(root, terms) {
  terms = (terms || []).filter(t => t && t.length > 0);
  if (!terms.length) return 0;
  const re = new RegExp("(" + terms.sort((a, b) => b.length - a.length).map(flexRe).join("|") + ")", "g");
  const w = document.createTreeWalker(root, NodeFilter.SHOW_TEXT);
  const nodes = []; while (w.nextNode()) nodes.push(w.currentNode);
  let n = 0;
  for (const t of nodes) {
    if (t.parentNode.closest && t.parentNode.closest("mark,textarea")) continue;
    const s = t.nodeValue; re.lastIndex = 0;
    if (!re.test(s)) continue;
    re.lastIndex = 0;
    const f = document.createDocumentFragment(); let last = 0, m;
    while ((m = re.exec(s))) {
      if (m.index > last) f.appendChild(document.createTextNode(s.slice(last, m.index)));
      const mk = document.createElement("mark"); mk.textContent = m[0]; f.appendChild(mk); n++;
      last = m.index + m[0].length; if (!m[0].length) re.lastIndex++;
    }
    if (last < s.length) f.appendChild(document.createTextNode(s.slice(last)));
    t.parentNode.replaceChild(f, t);
  }
  return n;
}

// ------------------------------------------------------------------ الإعدادات المحفوظة
function pref(k, d) { return S.prefs[k] === undefined ? d : S.prefs[k]; }
async function setPref(k, v) { S.prefs[k] = v; try { await api("prefs/set", { [k]: v }); } catch (e) { } }
const THEMES = [["", "الورق الدافئ", "#f4ecdc", "#3d2a14"], ["th-sepia", "العتيق", "#e8dcc2", "#5a3e1b"], ["th-andalusi", "الأندلسي", "#e9efe6", "#1f5c3f"],
  ["th-navy", "الكحلي", "#e8edf4", "#16243f"], ["th-white", "الأبيض العصري", "#f3f4f6", "#0f766e"], ["th-night", "الليلي", "#15130f", "#d4a24e"], ["th-royal", "الليلي الملكي", "#141210", "#d4af37"], ...MORE_THEMES];
const FONTS = [["Amiri", "أميري"], ["Scheherazade", "شهرزاد"], ["Naskh", "النسخ"], ["Markazi", "مركزي"], ["Lateef", "لطيف"], ["Traditional Arabic", "Traditional Arabic (ويندوز)"],
  ["Simplified Arabic", "Simplified Arabic (ويندوز)"], ["Sakkal Majalla", "Sakkal Majalla (ويندوز)"], ["Arabic Typesetting", "Arabic Typesetting (ويندوز)"],
  ["Cairo", "القاهرة"], ["Tajawal", "تجوال"], ["Almarai", "المراعي"], ["IBM Plex Arabic", "بلكس"], ["Noto Kufi", "الكوفي"], ["Readex", "ريدكس"], ["Vazirmatn", "وزير"], ["Alexandria", "الإسكندرية"]];
function applyLook() {
  document.body.className = pref("theme", "");
  const r = document.documentElement.style;
  r.setProperty("--read", `"${pref("font", "Amiri")}", "Amiri", "Traditional Arabic", serif`);
  r.setProperty("--rs", pref("size", 22) + "px");
  r.setProperty("--lh", pref("lh", 2));
  r.setProperty("--pw", pref("pw", 860) + "px");
  r.setProperty("--ui", `"${pref("uifont", "Tajawal")}", "Segoe UI", Tahoma, sans-serif`);
  applyShelf();
}
async function loadUserFonts() {
  try {
    const l = await api("fonts");
    let css = "";
    l.forEach(f => { const n = f.replace(/\.(ttf|otf)$/i, ""); css += `@font-face{font-family:"${n}";src:url("/userfonts/${encodeURIComponent(f)}")}`; if (!FONTS.find(x => x[0] === n)) FONTS.push([n, n + " (خطك)"]); });
    let st = $("#ufonts"); if (!st) { st = document.createElement("style"); st.id = "ufonts"; document.head.appendChild(st); }
    st.textContent = css;
  } catch (e) { }
}

// ------------------------------------------------------------------ التبويبات
// الأقسام (الرئيسية، المكتبة، البحث، المصادر، التحقيق…) تشترك في بطاقة واحدة يحلّ كل قسم فيها محل الذي قبله؛
// والبطاقات للكتب (وما يُفتح منها) فقط، مع التثبيت وسقف يغلق الأقدم غير المثبت
const DOC_KINDS = new Set(["book", "pdfview", "xpage", "research"]);
const Tabs = {
  list: [], cur: null, seq: 1, clock: 1,
  isDoc(t) { return DOC_KINDS.has(t.kind) || (t.kind === "search" && pref("keepResults", false) && t.key !== "search"); },
  open(kind, key, title, render, data) {
    const ex = this.list.find(t => t.key === key);
    if (ex) { this.select(ex); if (data && ex.onData) ex.onData(data); return ex; }
    const t = { id: this.seq++, kind, key, title, data: data || {}, render };
    t.view = el(`<div class="view"></div>`);
    $("#views").appendChild(t.view);
    if (!this.isDoc(t)) {
      // قسم: يحلّ محل القسم المفتوح غير المثبت، ويأخذ مكانه في الشريط
      const old = this.list.find(x => !this.isDoc(x) && !x.pinned);
      if (old) { const i = this.list.indexOf(old); this.list.splice(i, 0, t); this.drop(old); }
      else this.list.splice(this.list.filter(x => x.pinned).length, 0, t);
    } else this.list.push(t);
    this.select(t);
    try { render(t); } catch (e) { fail(e); }
    this.trim();
    this.save();
    return t;
  },
  drop(t) { const i = this.list.indexOf(t); if (i < 0) return; if (t.onClose) t.onClose(); t.view.remove(); this.list.splice(i, 1); },
  trim() {
    const max = +pref("tabMax", 8); if (!max) return;
    let docs = this.list.filter(x => this.isDoc(x) && !x.pinned);
    while (docs.length > max) {
      const old = docs.filter(x => x !== this.cur).sort((a, b) => (a.used || 0) - (b.used || 0))[0];
      if (!old) break; this.drop(old); docs = docs.filter(x => x !== old);
    }
    this.draw();
  },
  pin(t) {
    t.pinned = !t.pinned;
    this.list.splice(this.list.indexOf(t), 1);
    const n = this.list.filter(x => x.pinned).length;
    this.list.splice(t.pinned ? n : n, 0, t);
    this.draw(); this.save();
  },
  closeMany(f) { this.list.filter(f).forEach(x => this.drop(x)); if (!this.list.length) return openHome(); if (!this.list.includes(this.cur)) this.select(this.list[this.list.length - 1]); this.draw(); this.save(); },
  tabMenu(e, t) {
    e.preventDefault();
    const items = [[t.pinned ? "إلغاء التثبيت" : "📌 تثبيت البطاقة", () => this.pin(t)], ["إغلاق", () => this.close(t)],
      ["إغلاق البطاقات الأخرى (إلا المثبتة)", () => this.closeMany(x => x !== t && !x.pinned)],
      ["إغلاق الكل إلا المثبتة", () => this.closeMany(x => !x.pinned)],
      ["إغلاق ما قبلها (يمينها)", () => { const i = this.list.indexOf(t); this.closeMany(x => this.list.indexOf(x) < i && !x.pinned); }],
      ["إغلاق ما بعدها (يسارها)", () => { const i = this.list.indexOf(t); this.closeMany(x => this.list.indexOf(x) > i && !x.pinned); }]];
    if (t.kind === "book" && this.cur && this.cur.kind === "book" && this.cur !== t && this.cur.reader)
      items.unshift(["⇆ اعرضه بجانب الكتاب الحالي", () => this.cur.reader.splitWith(t.data.book, t.data.pno)]);
    menu(e.clientX, e.clientY, items);
  },
  select(t) {
    this.cur = t; t.used = this.clock++;
    this.list.forEach(x => x.view.classList.toggle("on", x === t));
    this.draw();
    document.title = t.title + " — مكتبتي الشاملة";
    $$("#side .ni").forEach(n => n.classList.toggle("on", n.dataset.k === t.kind));
    if (t.onShow) t.onShow();
  },
  close(t) {
    const i = this.list.indexOf(t); if (i < 0) return;
    if (t.onClose) t.onClose();
    t.view.remove(); this.list.splice(i, 1);
    if (!this.list.length) { openHome(); return; }
    if (this.cur === t) this.select(this.list[Math.max(0, i - 1)]);
    this.draw(); this.save();
  },
  title(t, s) { t.title = s; this.draw(); if (t === this.cur) document.title = s + " — مكتبتي الشاملة"; },
  draw() {
    const bar = $("#tabs"); bar.innerHTML = "";
    this.list.forEach(t => {
      const d = el(`<div class="tab${t === this.cur ? " on" : ""}${t.pinned ? " pin" : ""}${this.isDoc(t) ? "" : " sec"}" title="${esc(t.title)}${t.pinned ? " (مثبتة)" : ""}">${t.pinned ? `<span class="pn">📌</span>` : ""}<span class="tt">${esc(t.title)}</span><span class="x">✕</span></div>`);
      d.onclick = e => { if (e.target.classList.contains("x")) this.close(t); else this.select(t); };
      d.onauxclick = e => { if (e.button === 1) this.close(t); };
      d.oncontextmenu = e => this.tabMenu(e, t);
      d.ondblclick = () => this.pin(t);
      bar.appendChild(d);
      if (t === this.cur) setTimeout(() => d.scrollIntoView({ block: "nearest", inline: "nearest" }), 0);
    });
  },
  save() {
    clearTimeout(this._s);
    this._s = setTimeout(() => setPref("session", this.list.filter(t => t.kind === "book").map(t => ({ book: t.data.book, pno: t.data.pno, pin: !!t.pinned }))), 800);
  },
  refresh(kind) { this.list.filter(t => !kind || t.kind === kind).forEach(t => { if (t.reload) t.reload(); }); },
};

// ------------------------------------------------------------------ الشريط الجانبي
const NAV = [["home", "الرئيسية", openHome], ["library", "المكتبة", () => openLibrary()], ["search", "البحث المفصّل", () => openSearch()], ["xsearch", "البحث الخارجي", () => openXSearch()],
  ["sources", "مصادر الكتب", () => openSources()], ["local", "مكتبات الحاسوب", () => openLocalLibs()], ["research", "الباحث المحقِّق", () => openResearch()], ["tahqiq", "التحقيق", () => openTahqiq()], ["ai", "اسأل مكتبتك", () => openAsk()],
  ["mark", "العلامات والتعليقات", () => openMarks()], ["pdf", "ملفات PDF", () => openPdfs()], ["jobs", "سجل الاستيراد", () => openJobs()],
  ["settings", "الإعدادات", () => openSettings()]];
function drawSide() {
  const s = $("#side"); s.innerHTML = "";
  NAV.forEach(([k, label, fn], i) => {
    if (i === 4) s.appendChild(el(`<div class="nh">الأدوات</div>`));
    if (k === "settings") s.appendChild(el(`<div class="sp"></div>`));
    const icon = { library: "books", tahqiq: "verify", sources: "sources", xsearch: "search" }[k] || k;
    const d = el(`<div class="ni" data-k="${k}" title="${esc(label)}">${ic(icon)}<span class="nl">${esc(label)}</span></div>`);
    d.onclick = fn; s.appendChild(d);
  });
  const t = el(`<div class="ni" title="تصغير الشريط">${ic("side")}<span class="nl">تصغير الشريط</span></div>`);
  t.onclick = () => { s.classList.toggle("mini"); setPref("mini", s.classList.contains("mini")); };
  s.appendChild(t);
  if (pref("mini", false)) s.classList.add("mini");
}

// ------------------------------------------------------------------ الأغلفة
const COVER = [["#7b2d26", "#a0522d"], ["#1f5c3f", "#2e7d57"], ["#16243f", "#2c4a7a"], ["#5a3e1b", "#8a6232"], ["#4a235a", "#7d3c98"], ["#0e5a5a", "#178a8a"],
  ["#6b1f3a", "#9c2f55"], ["#2d3a1a", "#566b2f"], ["#3a2a1a", "#6b4a2a"], ["#1a3a4a", "#2f6680"]];
function coverHtml(b) {
  if (b.cover) return `<div class="cv img" style="background-image:url('/covers/${b.id}.jpg?v=${b.coverV || 0}')"></div>`;
  let h = 0; for (const c of b.title || "") h = (h * 31 + c.charCodeAt(0)) >>> 0;
  const [a, z] = COVER[h % COVER.length];
  return `<div class="cv ${coverStyleClass()}" style="--c1:${a};--c2:${z};background:linear-gradient(160deg,${a},${z})"><div class="fr"></div><div class="tt">${coverTitleHtml(b.title)}</div></div>`;
}

// ------------------------------------------------------------------ الحالة العامة
async function loadState() {
  S.state = await api("state");
  S.cats = S.state.cats;
  return S.state;
}
function catName(id) { const c = S.cats.find(c => c.id === id); return c ? c.name : ""; }

// ------------------------------------------------------------------ الرئيسية
function openHome() { Tabs.open("home", "home", "الرئيسية", renderHome); }
async function renderHome(t) {
  t.reload = () => renderHome(t);
  const st = await loadState();
  const v = t.view;
  v.innerHTML = `<div class="pad">
    <div class="hero"><h1>مكتبتي الشاملة</h1>
      <div style="opacity:.85">${arNum(st.books)} كتابًا في ${arNum(st.cats.filter(c => c.count > 0).length)} قسمًا — البحث يتجاهل التشكيل والهمزات والتاء المربوطة، ويجد «والعلم» و«بالعلم» حين تبحث عن «العلم».</div>
      <div class="hs"><input id="hq" placeholder="ابحث في نصوص كل كتبك…"><button class="btn" id="hgo">${ic("search")} بحث</button></div>
    </div>
    <h2>${ic("clock", 18)} متابعة القراءة</h2><div class="tiles" id="hrec"></div>
    <h2>الأدوات</h2><div class="tiles" id="htools"></div>
    <h2>الأقسام</h2><div class="tiles" id="hcats"></div></div>`;
  $("#hq", v).addEventListener("keydown", e => { if (e.key === "Enter") quickSearch($("#hq", v).value); });
  $("#hgo", v).onclick = () => quickSearch($("#hq", v).value);
  const rec = $("#hrec", v);
  if (!st.recent.length) rec.appendChild(el(`<div class="muted">لم تقرأ كتابًا بعد. افتح كتابًا من المكتبة أو استورد كتبك.</div>`));
  st.recent.slice(0, 8).forEach(b => {
    const d = el(`<div class="tile"><div class="ti">${ic("books")}</div><b>${esc(b.title)}</b><span>${esc(b.author || "")}${b.pages ? " • ص " + arNum(b.lastPg + 1) + " من " + arNum(b.pages) : ""}</span></div>`);
    d.onclick = () => openBook(b.id, b.lastPg, null, b.title);
    rec.appendChild(d);
  });
  const tools = [["import", "استيراد كتب", "bok، EPUB، Word، HTML، TXT، zip، rar، PDF", () => importDialog()],
    ["sources", "مصادر الكتب", "الشاملة الذهبية، الجامع، صفحات، الأرشيف…", () => openSources()],
    ["verify", "التحقيق", "تحقيق النقول عبر الشاملة وتراث والجامع", () => openTahqiq()],
    ["ai", "اسأل مكتبتك", st.ai.on ? "الذكاء الاصطناعي يجيب من كتبك" : "يحتاج تفعيل الذكاء الاصطناعي", () => openAsk()],
    ["search", "البحث المفصّل", "في أقسام أو كتب تختارها", () => openSearch()],
    ["mark", "العلامات والتعليقات", "كل ما علّمته وعلّقت عليه", () => openMarks()],
    ["pdf", "ملفات PDF", arNum(st.pdfs) + " ملفًا", () => openPdfs()],
    ["backup", "نسخة احتياطية", "حفظ المكتبة كلها في ملف واحد", () => doBackup()]];
  tools.forEach(([i, n, s, fn]) => { const d = el(`<div class="tile"><div class="ti">${ic(i)}</div><b>${n}</b><span>${esc(s)}</span></div>`); d.onclick = fn; $("#htools", v).appendChild(d); });
  const all = el(`<div class="tile"><div class="ti">${ic("books")}</div><b>كل الكتب</b><span>${arNum(st.books)} كتابًا</span></div>`);
  all.onclick = () => openLibrary(-1); $("#hcats", v).appendChild(all);
  st.cats.filter(c => c.count > 0 || !c.pending).forEach(c => {
    const d = el(`<div class="tile"><div class="ti">${ic("folder")}</div><b>${esc(c.name)}</b><span>${arNum(c.count)} كتابًا</span></div>`);
    d.onclick = () => openLibrary(c.id); $("#hcats", v).appendChild(d);
  });
  if (!st.books) {
    v.querySelector(".pad").insertBefore(el(`<div class="card" style="margin-top:16px"><h2 style="margin-top:0">أهلًا بك</h2>
      <div style="line-height:2">ابدأ باستيراد كتبك: اسحب الملفات وأفلتها في أي مكان من النافذة، أو اضغط «استيراد كتب». يُستورد كل كتاب بفهرسه وأجزائه وصفحاته وحواشيه، ويُفهرس للبحث.
      <br>وإن كانت مكتبتك في تطبيق الهاتف فانقل ملف library.db إلى الحاسوب واختر من الإعدادات «ضم مكتبة الهاتف».</div>
      <div class="row" style="margin-top:12px"><button class="btn pri" id="wimp">${ic("import")} استيراد كتب</button><button class="btn" id="wsrc">${ic("sources")} مصادر الكتب</button></div></div>`), $("h2", v));
    $("#wimp", v).onclick = () => importDialog(); $("#wsrc", v).onclick = () => openSources();
  }
}

// ------------------------------------------------------------------ المكتبة
function openLibrary(cat) {
  const t = Tabs.open("library", "library", "المكتبة", renderLibrary, { cat: cat === undefined ? -1 : cat });
  if (cat !== undefined && t.data.cat !== cat) { t.data.cat = cat; t.reload(); }
}
async function renderLibrary(t) {
  t.onData = d => { t.data.cat = d.cat; t.reload(); };
  t.data.sel = t.data.sel || new Set();
  t.data.view = t.data.view || pref("libview", "grid");
  t.data.sort = t.data.sort || "title";
  t.reload = async () => {
    await loadState();
    const books = await api("books" + (t.data.cat >= 0 ? "?cat=" + t.data.cat : ""));
    t.data.books = books; books.forEach(b => S.books.set(b.id, b));
    draw();
  };
  t.view.className = "view" + (t === Tabs.cur ? " on" : "");
  const draw = () => {
    const v = t.view;
    v.innerHTML = `<div class="lib"><div class="cats" id="lc"></div><div class="libmain">
      <div class="row" style="margin-bottom:14px"><h1 style="margin:0" class="grow">${t.data.cat >= 0 ? esc(catName(t.data.cat)) : "كل الكتب"} <span class="badge">${arNum(t.data.books.length)}</span></h1>
        <input class="in" id="lf" placeholder="تصفية بالعنوان أو المؤلف…" style="width:260px" value="${esc(t.data.filter || "")}">
        <select class="in" id="ls"><option value="title">بالعنوان</option><option value="author">بالمؤلف</option><option value="added">الأحدث إضافة</option><option value="last">آخر ما قُرئ</option><option value="pages">الأكبر حجمًا</option></select>
        <div class="seg" id="lv"><div data-v="grid">أغلفة</div><div data-v="table">جدول</div></div>
        <button class="btn pri" id="limp">${ic("import")} استيراد</button></div>
      <div class="row" id="lsel" style="display:none;margin-bottom:12px" class="card"></div>
      <div id="lb"></div></div></div>`;
    const lc = $("#lc", v);
    const addCat = (id, name, count, pending) => {
      const d = el(`<div class="cat${t.data.cat === id ? " on" : ""}">${ic(id < 0 ? "books" : "folder", 18)}<span>${esc(name)}</span><span class="n">${arNum(count)}</span>
        ${id >= 0 ? `<span class="ops"><span data-o="up" title="أعلى">▲</span><span data-o="dn" title="أسفل">▼</span><span data-o="ren" title="تسمية">✎</span>${pending ? "" : '<span data-o="del" title="حذف">✕</span>'}</span>` : ""}</div>`);
      d.onclick = async e => {
        const o = e.target.dataset.o;
        if (!o) { t.data.cat = id; t.data.sel.clear(); t.reload(); return; }
        e.stopPropagation();
        const ids = S.cats.map(c => c.id), i = ids.indexOf(id);
        if (o === "up" && i > 0) { [ids[i - 1], ids[i]] = [ids[i], ids[i - 1]]; await api("cat/order", { ids }); }
        if (o === "dn" && i < ids.length - 1) { [ids[i + 1], ids[i]] = [ids[i], ids[i + 1]]; await api("cat/order", { ids }); }
        if (o === "ren") { const n = await ask("تسمية القسم", "الاسم الجديد", name); if (n && n.trim()) await api("cat/rename", { id, name: n.trim() }); }
        if (o === "del" && await confirmDlg(`حذف قسم «${esc(name)}»؟ كتبه لا تُحذف بل تنتقل إلى «بانتظار التصنيف».`, "احذف القسم")) await api("cat/delete", { id });
        t.reload();
      };
      d.addEventListener("dragover", e => { if (id >= 0) { e.preventDefault(); d.style.outline = "2px dashed var(--accent)"; } });
      d.addEventListener("dragleave", () => d.style.outline = "");
      d.addEventListener("drop", async e => {
        d.style.outline = ""; const bid = e.dataTransfer.getData("text/book"); if (!bid || id < 0) return;
        e.preventDefault(); e.stopPropagation();
        const ids = t.data.sel.size && t.data.sel.has(+bid) ? [...t.data.sel] : [+bid];
        await api("book/move", { ids, cat: id }); toast("نُقل إلى «" + name + "»"); t.data.sel.clear(); t.reload();
      });
      lc.appendChild(d);
    };
    addCat(-1, "كل الكتب", S.state.books);
    S.cats.forEach(c => addCat(c.id, c.name, c.count, c.pending));
    const nb = el(`<button class="btn sm ghost" style="margin-top:8px;width:100%">${ic("plus", 16)} قسم جديد</button>`);
    nb.onclick = async () => { const n = await ask("قسم جديد", "اسم القسم"); if (n && n.trim()) { await api("cat/add", { name: n.trim() }); t.reload(); } };
    lc.appendChild(nb);
    lc.appendChild(el(`<div class="muted small" style="padding:10px 6px;line-height:1.8">اسحب كتابًا (أو عدة كتب محددة) وأفلته على قسم لنقله.</div>`));
    $("#ls", v).value = t.data.sort;
    $("#ls", v).onchange = e => { t.data.sort = e.target.value; drawBooks(); };
    $$("#lv > div", v).forEach(x => { x.classList.toggle("on", x.dataset.v === t.data.view); x.onclick = () => { t.data.view = x.dataset.v; setPref("libview", t.data.view); draw(); }; });
    $("#lf", v).oninput = e => { t.data.filter = e.target.value; drawBooks(); };
    $("#limp", v).onclick = () => importDialog(t.data.cat);
    drawBooks();
  };
  const sorted = () => {
    const k = norm(t.data.filter || "");
    let l = t.data.books.filter(b => !k || norm(b.title + " " + b.author).includes(k));
    const s = t.data.sort;
    l.sort((a, b) => s === "author" ? (a.author || "").localeCompare(b.author || "", "ar") : s === "added" ? b.added - a.added : s === "last" ? b.lastOpen - a.lastOpen
      : s === "pages" ? b.pages - a.pages : (a.title || "").localeCompare(b.title || "", "ar"));
    return l;
  };
  const selBar = () => {
    const sb = $("#lsel", t.view); if (!sb) return;
    const n = t.data.sel.size;
    sb.style.display = n ? "flex" : "none";
    sb.innerHTML = `<b>${arNum(n)} محدد</b><button class="btn sm" data-a="move">نقل إلى قسم</button><button class="btn sm" data-a="search">البحث فيها</button><button class="btn sm" data-a="export">تصدير / جمعها في ملف</button><button class="btn sm" data-a="covers">أغلفة من الإنترنت</button>
      <button class="btn sm" data-a="del">${ic("trash", 16)} حذف</button><button class="btn sm ghost" data-a="none">إلغاء التحديد</button><button class="btn sm ghost" data-a="all">تحديد الكل</button>`;
    sb.onclick = async e => {
      const a = e.target.closest("[data-a]")?.dataset.a; if (!a) return;
      const ids = [...t.data.sel];
      if (a === "none") { t.data.sel.clear(); drawBooks(); }
      if (a === "all") { sorted().forEach(b => t.data.sel.add(b.id)); drawBooks(); }
      if (a === "move") { const c = await pick("نقل إلى قسم", S.cats.map(c => ({ label: c.name, value: c.id }))); if (c != null) { await api("book/move", { ids, cat: c }); t.data.sel.clear(); t.reload(); } }
      if (a === "search") openSearch({ books: ids });
      if (a === "export") exportDialog(ids);
      if (a === "covers") coversDialog(ids, () => t.reload());
      if (a === "del" && await confirmDlg(`حذف ${arNum(ids.length)} كتابًا من المكتبة نهائيًا؟`, "احذف")) { await api("book/delete", { ids }); t.data.sel.clear(); t.reload(); }
    };
  };
  const drawBooks = () => {
    const box = $("#lb", t.view); if (!box) return;
    const l = sorted();
    box.innerHTML = "";
    if (!l.length) { box.innerHTML = `<div class="empty">لا كتب هنا.</div>`; selBar(); return; }
    if (t.data.view === "table") {
      const tb = el(`<table class="tbl"><thead><tr><th style="width:34px"></th><th>العنوان</th><th>المؤلف</th><th>القسم</th><th>الصفحات</th><th>الفهرس</th><th>آخر قراءة</th></tr></thead><tbody></tbody></table>`);
      l.forEach(b => {
        const tr = el(`<tr draggable="true"><td><input type="checkbox" ${t.data.sel.has(b.id) ? "checked" : ""}></td><td><b>${esc(b.title)}</b></td><td>${esc(b.author)}</td><td>${esc(catName(b.cat))}</td><td>${arNum(b.pages)}</td><td>${arNum(b.toc)}</td><td>${b.lastOpen ? new Date(b.lastOpen).toLocaleDateString("ar-EG") : ""}</td></tr>`);
        wireBook(tr, b);
        $("tbody", tb).appendChild(tr);
      });
      box.appendChild(tb);
    } else {
      const g = el(`<div class="bgrid"></div>`);
      const chunk = (from) => {
        l.slice(from, from + 120).forEach(b => {
          const d = el(`<div class="bk" draggable="true" title="${esc(b.title)}\n${esc(b.author)}"><input type="checkbox" class="sel" style="${t.data.sel.size ? "" : "opacity:0"}" ${t.data.sel.has(b.id) ? "checked" : ""}>${coverHtml(b)}
            ${b.lastOpen && b.pages ? `<div class="prog" style="width:${Math.round(100 * (b.lastPg + 1) / b.pages)}%"></div>` : ""}<div class="t">${esc(b.title)}</div><div class="a">${esc(b.author || " ")}</div></div>`);
          d.addEventListener("mouseenter", () => $(".sel", d).style.opacity = 1);
          d.addEventListener("mouseleave", () => { if (!t.data.sel.size) $(".sel", d).style.opacity = 0; });
          wireBook(d, b);
          g.appendChild(d);
        });
        if (from + 120 < l.length) {
          const more = el(`<div class="empty"><button class="btn">عرض المزيد (${arNum(l.length - from - 120)})</button></div>`);
          $("button", more).onclick = () => { more.remove(); chunk(from + 120); };
          box.appendChild(more);
        }
      };
      box.appendChild(g); chunk(0);
    }
    selBar();
  };
  const wireBook = (d, b) => {
    const cb = $("input[type=checkbox]", d);
    cb.onclick = e => { e.stopPropagation(); if (cb.checked) t.data.sel.add(b.id); else t.data.sel.delete(b.id); selBar(); if (t.data.view === "grid") $$(".bk .sel", t.view).forEach(x => x.style.opacity = t.data.sel.size ? 1 : ""); };
    d.onclick = e => { if (e.ctrlKey) { cb.checked = !cb.checked; cb.onclick(e); return; } openBook(b.id, b.lastPg, null, b.title); };
    d.oncontextmenu = e => { e.preventDefault(); bookMenu(e.clientX, e.clientY, b, () => t.reload()); };
    d.addEventListener("dragstart", e => e.dataTransfer.setData("text/book", b.id));
  };
  t.data.books = [];
  t.view.innerHTML = `<div class="empty"><span class="spin"></span></div>`;
  await t.reload();
}

function bookMenu(x, y, b, after) {
  menu(x, y, [["فتح", () => openBook(b.id, b.lastPg, null, b.title)], ["فتح من أوله", () => openBook(b.id, 0, null, b.title)],
    ["البحث في هذا الكتاب", () => openSearch({ books: [b.id] })], "-",
    ["معلومات الكتاب وتعديلها", () => bookInfo(b.id, after)], ["نقل إلى قسم", async () => { const c = await pick("نقل إلى قسم", S.cats.map(c => ({ label: c.name, value: c.id }))); if (c != null) { await api("book/move", { ids: [b.id], cat: c }); after && after(); } }],
    ["تصدير… (الشاملة القديمة bok، EPUB، Word، PDF، HTML، TXT)", () => exportDialog([b.id])], ["إصلاح الكتاب (الحواشي، التنظيف، الإملاء)…", () => fixBookDialog(b.id, after)], "-",
    ["الغلاف: صورة من حاسوبك", async () => { const r = await api("x/cover/pick", { book: b.id }); if (r.set) { toast("وُضع الغلاف"); after && after(); } }], ["الغلاف: ابحث عنه في الإنترنت", () => coversDialog([b.id], after)], ["الغلاف: المولَّد (إزالة الصورة)", async () => { await api("x/cover/remove", { book: b.id }); after && after(); }], "-",
    ["حذف من المكتبة", async () => { if (await confirmDlg(`حذف «${esc(b.title)}» نهائيًا؟`, "احذف")) { await api("book/delete", { id: b.id }); Tabs.list.filter(t => t.kind === "book" && t.data.book === b.id).forEach(t => Tabs.close(t)); after && after(); } }]]);
}
function exportBook(id, fmt, foot = true, toc = true) { const a = document.createElement("a"); a.href = "/api/export?book=" + id + "&fmt=" + fmt + "&foot=" + (foot ? 1 : 0) + "&toc=" + (toc ? 1 : 0); a.click(); }

async function bookInfo(id, after) {
  const b = await api("book?id=" + id);
  const d = modal(`<h3>معلومات الكتاب</h3>
    <div class="muted small">العنوان</div><input class="in" style="width:100%" id="bt" value="${esc(b.title)}">
    <div class="muted small" style="margin-top:8px">المؤلف</div><input class="in" style="width:100%" id="ba" value="${esc(b.author)}">
    <div class="muted small" style="margin-top:8px">القسم</div><select class="in" style="width:100%" id="bc">${S.cats.map(c => `<option value="${c.id}" ${c.id === b.cat ? "selected" : ""}>${esc(c.name)}</option>`).join("")}</select>
    <div class="muted small" style="margin-top:8px">بطاقة الكتاب</div><textarea class="in" rows="6" id="bi">${esc(b.info)}</textarea>
    <div class="muted small" style="margin-top:8px">${arNum(b.pages)} صفحة • ${arNum(b.parts.length)} ${b.parts.length > 1 ? "أجزاء" : "جزء"} • الفهرس ${arNum(b.tocList.length)} عنوانًا (${b.tocKind === "auto" ? "مولّد آليًا" : b.tocKind === "edited" ? "معدّل" : "أصلي"}) • الصيغة ${esc(b.fmt)}</div>
    <div class="acts"><button class="btn pri" id="bok">حفظ</button><button class="btn" id="bex">تصدير…</button><button class="btn" id="bno">إغلاق</button></div>`);
  $("#bok", d).onclick = async () => {
    await api("book/update", { id, title: $("#bt", d).value.trim(), author: $("#ba", d).value.trim(), info: $("#bi", d).value, cat: +$("#bc", d).value });
    closeModal(); toast("حُفظ"); Tabs.list.filter(t => t.kind === "book" && t.data.book === id).forEach(t => Tabs.title(t, $("#bt", d)?.value || t.title)); after && after(); Tabs.refresh("library");
  };
  $("#bex", d).onclick = e => menu(e.clientX, e.clientY, [["EPUB", () => exportBook(id, "epub")], ["Word", () => exportBook(id, "doc")], ["HTML", () => exportBook(id, "html")], ["نص TXT", () => exportBook(id, "txt")]]);
  $("#bno", d).onclick = closeModal;
}

// ------------------------------------------------------------------ الاستيراد والمهام
function importDialog(cat) {
  const d = modal(`<h3>استيراد كتب</h3>
    <div style="line-height:1.9" class="muted">يقرأ البرنامج: كتب الشاملة القديمة 3.65 (bok) بفهرسها وأجزائها وحواشيها، وEPUB، وWord (docx)، وHTML (ومنها المصدَّر من الشاملة 4)، والنصوص، وملفات zip وrar التي تجمع كتبًا. وملفات PDF تُحفظ في «ملفات PDF».<br>
    ويمكنك أيضًا سحب الملفات وإفلاتها في أي مكان من النافذة.</div>
    <div class="muted small" style="margin-top:10px">إلى قسم</div>
    <select class="in" style="width:100%" id="ic"><option value="-1">بانتظار التصنيف (أو قسم الكتاب الأصلي)</option>${S.cats.map(c => `<option value="${c.id}" ${c.id === cat ? "selected" : ""}>${esc(c.name)}</option>`).join("")}</select>
    <div class="acts"><button class="btn pri" id="if">${ic("import")} اختيار ملفات</button><button class="btn" id="id">${ic("folder")} مجلد كامل</button><button class="btn" id="idl">من مجلد التنزيلات</button><button class="btn" id="ino">إلغاء</button></div>`);
  const go = async folder => {
    try { const r = await api("import/pick", { folder, cat: +$("#ic", d).value }); closeModal(); if (r.job > 0) watchJobs(); } catch (e) { fail(e); }
  };
  $("#if", d).onclick = () => go(false);
  $("#id", d).onclick = () => go(true);
  $("#idl", d).onclick = () => { closeModal(); downloadsDialog(); };
  $("#ino", d).onclick = closeModal;
}
async function downloadsDialog() {
  const l = await api("downloads");
  const d = modal(`<h3>من مجلد التنزيلات</h3><div class="muted small" style="margin-bottom:8px">ما نزّلته من المستودعات (مثل الشاملة القديمة) يظهر هنا؛ حدّد ما تريد استيراده.</div>
    <div id="dl" style="max-height:50vh;overflow:auto"></div>
    <div class="muted small" style="margin-top:8px">إلى قسم</div><select class="in" style="width:100%" id="dc"><option value="-1">بانتظار التصنيف</option>${S.cats.map(c => `<option value="${c.id}">${esc(c.name)}</option>`).join("")}</select>
    <div class="acts"><button class="btn pri" id="dgo">استيراد المحدد</button><button class="btn" id="dno">إغلاق</button></div>`, true);
  if (!l.length) $("#dl", d).innerHTML = `<div class="empty">لا ملفات كتب في مجلد التنزيلات.</div>`;
  l.forEach((f, i) => $("#dl", d).appendChild(el(`<label class="ck cat"><input type="checkbox" value="${i}" ${i < 1 ? "checked" : ""}><span>${esc(f.name)}</span><span class="n">${(f.size / 1048576).toFixed(1)} م.ب • ${new Date(f.time).toLocaleString("ar-EG")}</span></label>`)));
  $("#dgo", d).onclick = async () => {
    const paths = $$("#dl input:checked", d).map(x => l[+x.value].path);
    if (!paths.length) return toast("حدّد ملفًا");
    await api("import/paths", { paths, cat: +$("#dc", d).value }); closeModal(); watchJobs();
  };
  $("#dno", d).onclick = closeModal;
}
async function uploadFile(f, cat = -1) {
  const r = await fetch("/api/import/upload?name=" + encodeURIComponent(f.name) + "&cat=" + cat, { method: "POST", body: f });
  if (!r.ok) throw new Error(await r.text());
}
let jobTimer = null, seenJobs = new Set();
function watchJobs() {
  if (jobTimer) return;
  const tick = async () => {
    let l = [];
    try { l = await api("jobs"); } catch (e) { }
    const run = l.filter(j => j.running);
    const bar = $("#jobbar");
    if (run.length) {
      bar.style.display = "block";
      $("#jobt").textContent = run[0].title + (run.length > 1 ? `  (+${arNum(run.length - 1)})` : "");
      $("#jobs").textContent = run[0].status || "…";
    } else bar.style.display = "none";
    l.filter(j => !j.running && !seenJobs.has(j.id) && j.ended > startedAt).forEach(j => {
      seenJobs.add(j.id);
      const books = j.items.flatMap(i => i.books || []), errs = j.items.filter(i => i.error), pdfs = j.items.filter(i => i.pdf);
      toast(`✓ ${j.title}: ${arNum(books.length)} كتابًا${pdfs.length ? " و" + arNum(pdfs.length) + " PDF" : ""}${errs.length ? " • تعذّر " + arNum(errs.length) : ""}`, 5000);
      Tabs.refresh("library"); Tabs.refresh("home"); Tabs.refresh("jobs"); Tabs.refresh("pdf");
      if (books.length === 1 && !errs.length && j.items.length === 1) openBook(books[0].id, 0, null, books[0].title);
    });
    if (!run.length) { clearInterval(jobTimer); jobTimer = null; }
  };
  jobTimer = setInterval(tick, 1000); tick();
}
const startedAt = Date.now();
$("#jobbar").onclick = () => openJobs();

function openJobs() { Tabs.open("jobs", "jobs", "سجل الاستيراد", renderJobs); }
async function renderJobs(t) {
  t.reload = () => renderJobs(t);
  const l = await api("jobs");
  t.view.innerHTML = `<div class="pad"><h1>سجل الاستيراد</h1><div id="jl"></div></div>`;
  if (!l.length) $("#jl", t.view).innerHTML = `<div class="empty">لم تستورد شيئًا في هذه الجلسة.</div>`;
  l.forEach(j => {
    const c = el(`<div class="card" style="margin-bottom:10px"><div class="row"><b class="grow">${esc(j.title)}</b>${j.running ? `<span class="spin"></span><button class="btn sm" data-c>إيقاف</button>` : `<span class="muted small">${new Date(j.ended).toLocaleTimeString("ar-EG")}</span>`}</div>
      ${j.running ? `<div class="muted small" style="margin-top:4px">${esc(j.status)}</div>` : ""}<div class="ji"></div></div>`);
    j.items.forEach(it => {
      const r = el(`<div style="padding:6px 0;border-top:1px solid var(--line);margin-top:6px"></div>`);
      if (it.error) r.innerHTML = `<span class="err">✕ ${esc(it.file)}: ${esc(it.error)}</span>`;
      else if (it.pdf) r.innerHTML = `📄 ${esc(it.file)} — حُفظ في ملفات PDF`;
      else if (it.merged !== undefined) r.innerHTML = `✓ ضُم ${arNum(it.merged)} كتابًا`;
      else (it.books || []).forEach(b => {
        const x = el(`<div class="row" style="cursor:pointer">✓ <b>${esc(b.title)}</b><span class="muted small">${esc(b.author || "")} • ${arNum(b.pages)} صفحة • فهرس ${arNum(b.toc)} ${b.tocKind === "auto" ? "(مولّد)" : ""} • ${esc(b.fmt)}</span></div>`);
        x.onclick = () => openBook(b.id, 0, null, b.title); r.appendChild(x);
        (b.notes || []).forEach(n => r.appendChild(el(`<div class="muted small">⚠ ${esc(n)}</div>`)));
      });
      $(".ji", c).appendChild(r);
    });
    const cb = $("[data-c]", c); if (cb) cb.onclick = () => api("job/cancel", { id: j.id });
    $("#jl", t.view).appendChild(c);
  });
  if (l.some(j => j.running)) setTimeout(() => { if (Tabs.list.includes(t)) renderJobs(t); }, 1500);
}

// السحب والإفلات من مستكشف ويندوز
let dragN = 0;
window.addEventListener("dragenter", e => { if (e.dataTransfer.types.includes("Files")) { dragN++; $("#drop").classList.add("on"); } });
window.addEventListener("dragleave", e => { if (e.dataTransfer.types.includes("Files") && --dragN <= 0) { dragN = 0; $("#drop").classList.remove("on"); } });
window.addEventListener("dragover", e => { if (e.dataTransfer.types.includes("Files")) e.preventDefault(); });
window.addEventListener("drop", async e => {
  if (!e.dataTransfer.files.length) return;
  e.preventDefault(); dragN = 0; $("#drop").classList.remove("on");
  const cat = Tabs.cur && Tabs.cur.kind === "library" && Tabs.cur.data.cat >= 0 ? Tabs.cur.data.cat : -1;
  const fs = Array.from(e.dataTransfer.files);
  toast("يُرفع " + arNum(fs.length) + " ملفًا للاستيراد…");
  for (const f of fs) { try { await uploadFile(f, cat); watchJobs(); } catch (er) { fail(er); } }
});

// ------------------------------------------------------------------ ملفات PDF
function openPdfs() { Tabs.open("pdf", "pdfs", "ملفات PDF", renderPdfs); }
async function renderPdfs(t) {
  t.reload = () => renderPdfs(t);
  const l = await api("pdfs");
  t.view.innerHTML = `<div class="pad"><div class="row"><h1 class="grow">ملفات PDF</h1><button class="btn" id="pimp">${ic("import")} إضافة PDF</button><button class="btn" id="pdir">${ic("folder")} فتح المجلد</button></div>
    <div class="muted" style="margin-bottom:12px">الكتب المصوّرة التي نزّلتها من المصادر أو استوردتها. تُفتح هنا في تبويب بقارئ Edge (بحث، وتكبير، وطباعة).</div><div class="list" id="pl"></div></div>`;
  $("#pimp", t.view).onclick = () => importDialog();
  $("#pdir", t.view).onclick = () => api("reveal", { path: S.state.data + "\\pdf" });
  if (!l.length) $("#pl", t.view).innerHTML = `<div class="empty">لا ملفات PDF بعد.</div>`;
  l.forEach(f => {
    const d = el(`<div class="li"><div class="row"><div class="grow"><b>📄 ${esc(f.name.replace(/\.pdf$/i, ""))}</b><span>${(f.size / 1048576).toFixed(1)} م.ب • ${new Date(f.time).toLocaleDateString("ar-EG")}</span></div><button class="btn sm" data-ocr title="تحويله إلى كتاب نصي بالتعرف الضوئي">تعرف ضوئي ← كتاب</button><button class="btn sm ghost" data-del>${ic("trash", 16)}</button></div></div>`);
    d.onclick = async e => {
      if (e.target.closest("[data-del]")) { if (await confirmDlg("حذف الملف؟", "احذف")) { await api("pdf/delete", { name: f.name }); t.reload(); } return; }
      if (e.target.closest("[data-ocr]")) return ocrDialog(f.name);
      openPdf(f.name);
    };
    $("#pl", t.view).appendChild(d);
  });
}
function openPdf(name) {
  Tabs.open("pdfview", "pdf:" + name, "📄 " + name.replace(/\.pdf$/i, ""), t => {
    t.view.innerHTML = `<iframe src="/pdf/${encodeURIComponent(name)}" style="border:0;width:100%;height:100%;display:block"></iframe>`;
  });
}

// ------------------------------------------------------------------ العلامات والتعليقات
function openMarks() { Tabs.open("mark", "marks", "العلامات والتعليقات", renderMarks); }
async function renderMarks(t) {
  t.reload = () => renderMarks(t);
  const [marks, notes] = await Promise.all([api("marks"), api("notes")]);
  t.view.innerHTML = `<div class="pad"><h1>العلامات والتعليقات</h1>
    <div class="row" style="margin-bottom:10px"><input class="in grow" id="mf" placeholder="تصفية…"><button class="btn" id="mex">${ic("export")} تصدير كل التعليقات</button></div>
    <h2>العلامات (${arNum(marks.length)})</h2><div class="list" id="ml"></div><h2>التعليقات والتظليل (${arNum(notes.length)})</h2><div class="list" id="nl"></div></div>`;
  const fill = () => {
    const k = norm($("#mf", t.view).value);
    $("#ml", t.view).innerHTML = ""; $("#nl", t.view).innerHTML = "";
    marks.filter(m => !k || norm(m.title + " " + m.note).includes(k)).forEach(m => {
      const d = el(`<div class="li"><div class="row"><div class="grow"><b>🔖 ${esc(m.title)}</b><span>الصفحة ${arNum(m.pno + 1)}${m.note ? " — " + esc(m.note) : ""}</span></div><button class="btn sm ghost" data-del>${ic("trash", 16)}</button></div></div>`);
      d.onclick = async e => { if (e.target.closest("[data-del]")) { await api("mark/delete", { id: m.id }); t.reload(); return; } openBook(m.book, m.pno, null, m.title); };
      $("#ml", t.view).appendChild(d);
    });
    notes.filter(m => !k || norm(m.title + " " + m.note + " " + m.quote).includes(k)).forEach(m => {
      const d = el(`<div class="li" style="border-inline-start:5px solid ${esc(m.color)}"><div class="row"><div class="grow"><b>${esc(m.title)} — ص ${arNum(m.pno + 1)}</b>
        ${m.quote ? `<div style="font-family:var(--read);font-size:17px;line-height:1.9;margin:4px 0">«${esc(m.quote)}»</div>` : ""}<span>${esc(m.note)}</span></div><button class="btn sm ghost" data-del>${ic("trash", 16)}</button></div></div>`);
      d.onclick = async e => { if (e.target.closest("[data-del]")) { await api("note/delete", { id: m.id }); t.reload(); return; } openBook(m.book, m.pno, m.quote ? norm(m.quote).split(" ").slice(0, 4) : null, m.title); };
      $("#nl", t.view).appendChild(d);
    });
  };
  $("#mf", t.view).oninput = fill; fill();
  $("#mex", t.view).onclick = () => {
    let h = `<html dir="rtl"><meta charset="utf-8"><body style="font-family:'Traditional Arabic';font-size:18pt"><h1>التعليقات</h1>`;
    notes.forEach(n => h += `<h3>${esc(n.title)} — ص ${n.pno + 1}</h3>${n.quote ? `<blockquote>«${esc(n.quote)}»</blockquote>` : ""}<p>${esc(n.note)}</p>`);
    download("التعليقات.doc", h + "</body></html>", "application/msword");
  };
}
function download(name, text, type) {
  const a = document.createElement("a"); a.href = URL.createObjectURL(new Blob(["﻿" + text], { type: type || "text/plain;charset=utf-8" })); a.download = name; a.click();
  setTimeout(() => URL.revokeObjectURL(a.href), 5000);
}

// ------------------------------------------------------------------ النسخ الاحتياطي
async function doBackup() {
  try { toast("جارٍ حفظ النسخة…"); const r = await api("backup"); const d = modal(`<h3>✓ حُفظت النسخة الاحتياطية</h3><div style="line-height:2">${esc(r.path)}<br>${(r.size / 1048576).toFixed(1)} م.ب</div><div class="acts"><button class="btn pri" id="bo">إظهار في المجلد</button><button class="btn" id="bc">إغلاق</button></div>`); $("#bo", d).onclick = () => api("reveal", { path: r.path }); $("#bc", d).onclick = closeModal; }
  catch (e) { fail(e); }
}

// ------------------------------------------------------------------ الإعدادات
function openSettings() { Tabs.open("settings", "settings", "الإعدادات", renderSettings); }
async function renderSettings(t) {
  t.reload = () => renderSettings(t);
  await loadState(); await loadUserFonts();
  const ai = S.state.ai;
  const v = t.view;
  v.innerHTML = `<div class="pad">
    <h1>الإعدادات</h1>
    <h2>المظهر</h2><div class="tiles" id="sth"></div>
    <h2>الأغلفة والرفوف وخلفية القراءة</h2><div class="card" id="slook"></div>
    <h2>خط القراءة</h2>
    <div class="card"><div class="row"><select class="in" id="sf">${FONTS.map(f => `<option value="${esc(f[0])}">${esc(f[1])}</option>`).join("")}</select>
      <span class="muted">الحجم</span><input type="range" id="ss" min="14" max="44" value="${pref("size", 22)}"><b id="ssv">${pref("size", 22)}</b>
      <span class="muted">تباعد الأسطر</span><input type="range" id="sl" min="1.4" max="2.8" step="0.1" value="${pref("lh", 2)}">
      <span class="muted">عرض الصفحة</span><input type="range" id="sw" min="560" max="1400" step="20" value="${pref("pw", 860)}">
      <button class="btn sm" id="sfa">${ic("plus", 16)} إضافة خط من حاسوبك</button></div>
      <div class="page" id="sprev" style="margin-top:14px;padding:22px 30px"><p class="hd">بابُ فضلِ العلمِ</p><p>قال الله تعالى: <span class="q">﴿وَقُلْ رَبِّ زِدْنِي عِلْمًا﴾</span>، وقال النبي ﷺ: <span class="hdth">«مَنْ سَلَكَ طَرِيقًا يَلْتَمِسُ فِيهِ عِلْمًا، سَهَّلَ اللَّهُ لَهُ بِهِ طَرِيقًا إِلَى الْجَنَّةِ»</span><span class="fn">(١)</span>.</p><div class="foot">(١) رواه مسلم.</div></div>
      <div class="row" style="margin-top:10px"><span class="muted">خط الواجهة</span><select class="in" id="suf">${FONTS.filter(f => !/Amiri|Scheherazade|Naskh|Lateef|Markazi|Traditional|Typesetting/.test(f[0])).map(f => `<option value="${esc(f[0])}">${esc(f[1])}</option>`).join("")}</select></div></div>
    <h2>القراءة</h2>
    <div class="card" style="display:flex;flex-direction:column;gap:10px">
      <label class="ck"><input type="checkbox" id="sdiac" ${pref("nodiac", false) ? "checked" : ""}> إخفاء التشكيل عند القراءة</label>
      <label class="ck"><input type="checkbox" id="scite" ${pref("cite", true) ? "checked" : ""}> عند النسخ من الكتاب: أضف التوثيق (الكتاب، المؤلف، الجزء والصفحة) كما في الشاملة</label>
      <label class="ck"><input type="checkbox" id="sframe" ${pref("frame", false) ? "checked" : ""}> إطار حول الصفحة</label>
      <label class="ck"><input type="checkbox" id="scolor" ${pref("colorize", true) ? "checked" : ""}> تلوين الآيات ﴿…﴾ والأحاديث «…» وأرقام الحواشي</label>
      <label class="ck"><input type="checkbox" id="srestore" ${pref("restore", true) ? "checked" : ""}> افتح الكتب التي كانت مفتوحة عند آخر إغلاق</label>
      <label class="ck"><input type="checkbox" id="skeep" ${pref("keepResults", false) ? "checked" : ""}> اجعل كل نتيجة بحث في بطاقة مستقلة (وإلا حلّت محل القسم)</label>
      <div class="row"><span>أقصى عدد للبطاقات غير المثبتة (يُغلق الأقدم آليًا):</span><select class="in" id="stmax">${[4, 6, 8, 10, 15, 20, 0].map(n => `<option value="${n}">${n ? arNum(n) : "بلا حد"}</option>`).join("")}</select></div>
      <div class="muted small">الأقسام (الرئيسية، المكتبة، البحث، المصادر، التحقيق…) لا تفتح بطاقات: كل قسم يحلّ محل الذي قبله. والبطاقات للكتب. انقر بطاقة مرتين أو بالزر الأيمن لتثبيتها، وبالزر الأيمن: إغلاق الأخرى، إغلاق الكل إلا المثبت، عرض الكتاب بجانب الحالي.</div>
      <div class="row"><span>الفهرسة الآلية للكتب التي بلا فهرس:</span><select class="in" id="sidx"><option value="0">من العناوين («باب»، «فصل»…)</option><option value="2">أدق (عناوين أكثر)</option></select></div></div>
    <h2>الذكاء الاصطناعي</h2>
    <div class="card" id="sai"></div><div class="card" id="sacc" style="margin-top:10px"></div>
    <h2>القراءة الصوتية</h2><div class="card" id="stts"></div>
    <h2>الكتب المصوّرة</h2><div class="card row"><button class="btn" id="sarabi">أدوات العربية: المجلد والقسم وخيارات الإصلاح…</button><button class="btn" id="socr">التعرف الضوئي (Tesseract)…</button></div>
    <h2>خادم الشاملة</h2>
    <div class="card"><div class="muted" style="line-height:1.9">خادم المكتبة الشاملة يقبل 10 طلبات في الدقيقة بلا مفتاح؛ وبالمفتاح أسرع.</div>
      <div class="row" style="margin-top:8px"><input class="in grow" id="skey" placeholder="مفتاح خادم الشاملة (اختياري)" value="${esc(pref("shamela_key", ""))}"><button class="btn" id="skeys">حفظ</button></div></div>
    <h2>البيانات</h2>
    <div class="card" style="line-height:2">مجلد المكتبة: <code>${esc(S.state.data)}</code>
      <div class="row" style="margin-top:8px"><button class="btn" id="sdir">${ic("folder")} فتح المجلد</button><button class="btn" id="sbk">${ic("backup")} نسخة احتياطية</button><button class="btn" id="smg">ضم مكتبة الهاتف (library.db) أو نسخة احتياطية</button></div>
      <div class="muted small">قاعدة الحاسوب بالبنية نفسها التي في تطبيق «مكتبتي الشاملة» على الأندرويد. للنسخة المحمولة: ضع ملفًا اسمه portable.txt بجانب البرنامج فتُحفظ المكتبة في مجلد data بجانبه.</div></div>
    <h2>اختصارات لوحة المفاتيح</h2>
    <div class="card" style="line-height:2.2"><span class="kbd">Ctrl+K</span> البحث في المكتبة • <span class="kbd">Ctrl+O</span> استيراد • <span class="kbd">Ctrl+W</span> إغلاق التبويب • <span class="kbd">Ctrl+Tab</span> التبويب التالي • <span class="kbd">F11</span> ملء الشاشة<br>
      في القارئ: <span class="kbd">←</span> الصفحة التالية • <span class="kbd">→</span> السابقة • <span class="kbd">Home</span>/<span class="kbd">End</span> أول الكتاب وآخره • <span class="kbd">Ctrl+F</span> البحث في الكتاب • <span class="kbd">Ctrl+G</span> الذهاب إلى صفحة • <span class="kbd">Ctrl+B</span> علامة • <span class="kbd">Ctrl+E</span> تحرير الصفحة • <span class="kbd">Ctrl+=</span>/<span class="kbd">Ctrl+-</span> حجم الخط • <span class="kbd">Ctrl+P</span> طباعة</div>
    <h2>حول</h2><div class="card">مكتبتي الشاملة لويندوز — الإصدار ${esc(S.state.version)}</div></div>`;
  THEMES.forEach(([cls, name, bg, top]) => {
    const d = el(`<div class="tile" style="min-height:86px;${pref("theme", "") === cls ? "outline:3px solid var(--accent)" : ""}"><div style="height:34px;border-radius:9px;background:linear-gradient(90deg,${top} 0 35%,${bg} 35%)"></div><b>${esc(name)}</b></div>`);
    d.onclick = async () => { await setPref("theme", cls); applyLook(); renderSettings(t); };
    $("#sth", v).appendChild(d);
  });
  $("#sf", v).value = pref("font", "Amiri"); $("#suf", v).value = pref("uifont", "Tajawal"); $("#sidx", v).value = String(pref("index_mode", 0));
  $("#sf", v).onchange = e => { setPref("font", e.target.value); applyLook(); };
  $("#suf", v).onchange = e => { setPref("uifont", e.target.value); applyLook(); };
  $("#ss", v).oninput = e => { $("#ssv", v).textContent = e.target.value; setPref("size", +e.target.value); applyLook(); };
  $("#sl", v).oninput = e => { setPref("lh", +e.target.value); applyLook(); };
  $("#sw", v).oninput = e => { setPref("pw", +e.target.value); applyLook(); };
  $("#sfa", v).onclick = async () => { const r = await api("font/add", {}); if (r.added.length) { await loadUserFonts(); toast("أُضيف: " + r.added.join("، ")); renderSettings(t); } };
  const chk = (id, k) => $("#" + id, v).onchange = e => { setPref(k, e.target.checked); Tabs.refresh("book"); };
  chk("sdiac", "nodiac"); chk("scite", "cite"); chk("sframe", "frame"); chk("scolor", "colorize"); chk("srestore", "restore");
  $("#sidx", v).onchange = e => setPref("index_mode", +e.target.value);
  $("#stmax", v).value = String(pref("tabMax", 8)); $("#stmax", v).onchange = e => { setPref("tabMax", +e.target.value); Tabs.trim(); };
  $("#skeep", v).onchange = e => setPref("keepResults", e.target.checked);
  $("#skeys", v).onclick = () => { setPref("shamela_key", $("#skey", v).value.trim()); toast("حُفظ"); };
  $("#sdir", v).onclick = () => api("reveal", { path: S.state.data });
  $("#sbk", v).onclick = doBackup;
  $("#smg", v).onclick = async () => { const r = await api("merge", {}); if (r.job > 0) watchJobs(); };
  aiSettings($("#sai", v));
  aiAccounts($("#sacc", v)); lookSettings($("#slook", v));
  $("#socr", v).onclick = () => ocrDialog();
  $("#sarabi", v).onclick = () => arabiDialog();
  ttsSettings($("#stts", v));
}

async function aiSettings(box) {
  const provs = await api("ai/providers");
  const ol = await api("ai/ollama").catch(() => ({ running: false }));
  const p = S.state.ai;
  box.innerHTML = `<label class="ck"><input type="checkbox" id="aon" ${pref("ai_on", false) ? "checked" : ""}> تفعيل الذكاء الاصطناعي (في التحقيق، و«اسأل مكتبتك»)</label>
    <div class="muted small" style="margin:8px 0;line-height:1.9">النموذج لا يجيب من ذاكرته: يعطى النصوص التي وجدها البرنامج في كتبك أو في الخوادم، فيحكم بناءً عليها ويذكر المصدر.</div>
    <div class="row"><span>المزوّد</span><select class="in grow" id="ap">${provs.map((x, i) => `<option value="${i}">${esc(x.name)}</option>`).join("")}</select></div>
    <div class="muted small" id="an" style="margin:6px 0;line-height:1.8"></div>
    <div class="row"><input class="in grow" id="au" placeholder="العنوان"><input class="in" id="am" placeholder="النموذج" style="width:280px"></div>
    <div class="row" style="margin-top:8px"><input class="in grow" id="ak" type="password" placeholder="${p.hasKey ? "المفتاح محفوظ — اكتب مفتاحًا جديدًا لتغييره" : "المفتاح (إن احتاجه المزوّد)"}"><button class="btn pri" id="as">حفظ</button><button class="btn" id="at">اختبار الاتصال</button></div>
    <div id="ar" style="margin-top:8px"></div>
    <div class="card" style="margin-top:12px;background:var(--bg2)"><b>Ollama على هذا الحاسوب:</b> ${ol.running ? `يعمل ✓ — النماذج: ${ol.models.length ? ol.models.map(m => `<a href="#" data-m="${esc(m)}">${esc(m)}</a>`).join("، ") : "لا نماذج بعد"}` : "غير مثبّت أو متوقف."}
      <div class="muted small" style="line-height:1.9;margin-top:4px">للعمل بلا إنترنت ومجانًا: ثبّت Ollama من ollama.com ثم في موجّه الأوامر: <code>ollama pull qwen2.5:7b</code> أو النموذج العربي الإماراتي Jais 2: <code>ollama pull hf.co/inception42/Jais-2-8B-Chat-GGUF:Q4_K_M</code> ثم اختر «Ollama» أعلاه.</div></div>`;
  const ap = $("#ap", box);
  ap.value = String(p.prov || 0);
  $("#au", box).value = p.url || provs[ap.value].url; $("#am", box).value = p.model || provs[ap.value].model;
  const note = () => $("#an", box).textContent = provs[ap.value].note;
  note();
  ap.onchange = () => { $("#au", box).value = provs[ap.value].url; $("#am", box).value = provs[ap.value].model; note(); };
  $$("[data-m]", box).forEach(a => a.onclick = e => { e.preventDefault(); ap.value = "5"; $("#au", box).value = "http://127.0.0.1:11434/v1"; $("#am", box).value = a.dataset.m; note(); });
  const save = async () => {
    const o = { ai_on: $("#aon", box).checked, ai_prov: +ap.value, ai_url: $("#au", box).value.trim(), ai_model: $("#am", box).value.trim() };
    if ($("#ak", box).value.trim()) o.ai_key = $("#ak", box).value.trim();
    Object.assign(S.prefs, o); await api("prefs/set", o); await loadState();
  };
  $("#aon", box).onchange = save;
  $("#as", box).onclick = async () => { await save(); toast("حُفظ"); };
  $("#at", box).onclick = async () => {
    await save(); $("#ar", box).innerHTML = `<span class="spin"></span> جارٍ الاختبار…`;
    try { const r = await api("ai/test", {}); $("#ar", box).innerHTML = `<span style="color:#15803d">✓ ${esc(r.text)}</span>`; } catch (e) { $("#ar", box).innerHTML = `<span class="err">${esc(e.message)}</span>`; }
  };
}

// ------------------------------------------------------------------ البدء
$("#tImport").innerHTML = ic("import") + "<span>استيراد</span>";
$("#tTheme").innerHTML = ic("theme");
$("#tWin").innerHTML = ic("win");
$("#tImport").onclick = () => importDialog();
$("#tWin").onclick = () => api("window", { hash: "" });
$("#tTheme").onclick = e => menu(e.clientX, e.clientY + 20, THEMES.map(([c, n]) => [n, async () => { await setPref("theme", c); applyLook(); }]));
$("#logo").onclick = openHome;
$("#gq").addEventListener("keydown", e => { if (e.key === "Enter") quickSearch($("#gq").value); });
$("#gqo").onclick = () => openSearch({ q: $("#gq").value });
document.addEventListener("keydown", e => {
  if (e.ctrlKey && e.key.toLowerCase() === "k") { e.preventDefault(); $("#gq").focus(); $("#gq").select(); }
  else if (e.ctrlKey && e.key.toLowerCase() === "o") { e.preventDefault(); importDialog(); }
  else if (e.ctrlKey && e.key.toLowerCase() === "w") { e.preventDefault(); if (Tabs.cur) Tabs.close(Tabs.cur); }
  else if (e.ctrlKey && e.key === "Tab") { e.preventDefault(); const i = Tabs.list.indexOf(Tabs.cur); Tabs.select(Tabs.list[(i + (e.shiftKey ? -1 : 1) + Tabs.list.length) % Tabs.list.length]); }
  else if (e.key === "Escape" && $("#modal").classList.contains("on")) closeModal();
  else if (Tabs.cur && Tabs.cur.onKey) Tabs.cur.onKey(e);
});
setInterval(() => fetch("/api/ping").catch(() => { }), 10000);
window.addEventListener("hashchange", () => {
  const h = decodeURIComponent(location.hash.slice(1));
  if (h.startsWith("book:")) { const [, b, p] = h.split(":"); openBook(+b, +p || 0); }
  else if (h === "search") openSearch();
  else if (h === "xsearch") openXSearch();
});

(async function start() {
  try { S.prefs = await api("prefs"); } catch (e) { }
  applyLook(); drawSide(); loadUserFonts();
  await loadState().catch(fail);
  const hash = decodeURIComponent(location.hash.slice(1));
  // مضمَّنة داخل «الشاملة المتجددة»: صفحة واحدة بلا شريط جانبي ولا بطاقات
  if (new URLSearchParams(location.search).get("embed")) {
    document.body.classList.add("embed");
    if (hash === "xsearch") openXSearch();
    else if (hash.startsWith("fix:")) { $("#main").innerHTML = `<div class="empty">أدوات التنظيف والإصلاح — أغلق هذه الشاشة بعد الانتهاء.</div>`; fixBookDialog(+hash.slice(4), () => { }); }
    else openSources();
    watchJobs();
    return;
  }
  openHome();
  if (hash.startsWith("book:")) { const [, b, p] = hash.split(":"); openBook(+b, +p || 0); }
  else if (hash === "search") openSearch();
  else if (hash === "xsearch") openXSearch();
  else if (pref("restore", true)) (pref("session", []) || []).slice(0, 12).forEach(s => { if (s && s.book) { const t = openBook(s.book, s.pno, null, null, true); if (s.pin && t && !t.pinned) Tabs.pin(t); } });
  watchJobs();
})();


// ------------------------------------------------------------------ الباحث المحقِّق (الواجهة نفسها التي في أندرويد)
function openResearch(text, task, src) {
  let fresh = false;
  const t = Tabs.open("research", "research", "الباحث المحقِّق", t => {
    fresh = true;
    t.view.style.overflow = "hidden";
    const h = text ? "#q=" + encodeURIComponent(text) + (task ? "&task=" + encodeURIComponent(task) : "") + (src ? "&src=" + encodeURIComponent(src) : "") : "";
    t.frame = el(`<iframe class="rsframe" src="/research/index.html${h}" title="الباحث المحقِّق"></iframe>`);
    t.view.appendChild(t.frame);
  }, {});
  if (!fresh && text && t.frame) t.frame.contentWindow.postMessage({ mkr: 1, text, task: task || "", src: src || "" }, "*");
  return t;
}
// التظليل في أي مكان ← زر «تحقيق»
document.addEventListener("mouseup", e => {
  if (e.target.closest && e.target.closest("#rsSel")) return;
  setTimeout(() => {
    const old = $("#rsSel"); if (old) old.remove();
    if (e.target.closest && e.target.closest("input,textarea,[contenteditable],#modal")) return;
    const sel = getSelection(), txt = String(sel).trim();
    if (txt.length < 3 || !sel.rangeCount) return;
    const r = sel.getRangeAt(0).getBoundingClientRect();
    if (!r.width && !r.height) return;
    const b = el(`<button id="rsSel" title="تحقيق النص المظلَّل في «الباحث المحقِّق»">${ic("research", 16)} تحقيق</button>`);
    b.style.top = Math.max(6, r.top - 42) + "px";
    b.style.left = Math.max(6, Math.min(innerWidth - 110, r.left + r.width / 2 - 45)) + "px";
    b.onmousedown = ev => ev.preventDefault();
    const src = Tabs.cur && Tabs.cur.kind !== "research" ? (Tabs.cur.title || "") : "";
    b.onclick = () => { b.remove(); openResearch(txt, "", src); };
    document.body.appendChild(b);
  }, 10);
});
document.addEventListener("keydown", () => { const b = $("#rsSel"); if (b) b.remove(); });
