"use strict";
// «المكتبة الشاملة المتجددة»: واجهة الشاملة 3.65 بعينها — نافذة رئيسة واحدة فيها القوائم وشريط الأزرار،
// والشاشات تُفتح داخلها (لا بطاقات تتكاثر): الشاشة الواحدة تُفتح مرة واحدة وتُستعاد إن طُلبت ثانية،
// وشاشة العرض الرئيسة واحدة يتبدل فيها الكتاب، و«عرض كامل» يفتح نافذة مستقلة.

const $ = (s, r = document) => r.querySelector(s);
const $$ = (s, r = document) => Array.from(r.querySelectorAll(s));
const esc = s => String(s == null ? "" : s).replace(/&/g, "&amp;").replace(/</g, "&lt;").replace(/>/g, "&gt;").replace(/"/g, "&quot;");
function el(html) { const t = document.createElement("template"); t.innerHTML = html.trim(); return t.content.firstElementChild; }
async function api(path, body) {
  const o = body === undefined ? {} : { method: "POST", headers: { "Content-Type": "application/json; charset=utf-8" }, body: JSON.stringify(body) };
  const r = await fetch("/api/" + path, o);
  const t = await r.text();
  let j; try { j = JSON.parse(t); } catch (e) { j = t; }
  if (!r.ok) throw new Error((j && j.error) || t || r.statusText);
  return j;
}
const qs = o => Object.entries(o).filter(([, v]) => v !== undefined && v !== null && v !== "").map(([k, v]) => k + "=" + encodeURIComponent(v)).join("&");
function toast(m, ms = 2600) { const t = $("#toast"); t.textContent = m; t.classList.add("on"); clearTimeout(t._h); t._h = setTimeout(() => t.classList.remove("on"), ms); }
function status(m) { $("#stmsg").textContent = m; }
function fail(e) { console.error(e); toast("خطأ: " + (e && e.message || e), 5000); }
const AR_DIAC = /[\u064B-\u0652\u0670\u06D6-\u06ED]/g;
const noTash = s => String(s || "").replace(AR_DIAC, "");
function normAr(s) { return noTash(s).replace(/[أإآٱ]/g, "ا").replace(/ى/g, "ي").replace(/ة/g, "ه").replace(/ـ/g, "").trim(); }

// ------------------------------------------------------------------ الإعدادات
const S = { prefs: {}, status: {}, cats: [], active: null, lastRes: null, clip: { lists: [] }, jobs: new Set() };
const pref = (k, d) => (S.prefs[k] === undefined ? d : S.prefs[k]);
function setPref(k, v) { S.prefs[k] = v; api("prefs/set", { [k]: v }).catch(() => { }); }

// ------------------------------------------------------------------ الرموز (مرسومة لهذا البرنامج)
const B = "#6B4A12", G = "#E9C46A", L = "#F7E9C4", BL = "#2F5FA8", GR = "#2E7D32", RD = "#B23A2A";
const P = {
  selbk: `<path d="M2 5.5c3.3-1.2 6.6-1 10 1v13c-3.4-2-6.7-2.2-10-1z" fill="${L}" stroke="${B}" stroke-width="1.3"/><path d="M22 5.5c-3.3-1.2-6.6-1-10 1v13c3.4-2 6.7-2.2 10-1z" fill="${G}" stroke="${B}" stroke-width="1.3"/>`,
  display: `<rect x="3.5" y="2.5" width="13" height="18" rx="1.5" fill="#fff" stroke="${B}" stroke-width="1.3"/><path d="M6 7h8M6 10h8M6 13h5" stroke="${B}"/><circle cx="16" cy="16" r="3.6" fill="#DCEBFF" stroke="${BL}" stroke-width="1.6"/><path d="M18.6 18.6l3 3" stroke="${BL}" stroke-width="2"/>`,
  tree: `<path d="M5 4v15M5 8h5M5 13h5M5 18h5" stroke="${B}" stroke-width="1.4" fill="none"/><rect x="2.5" y="2" width="5" height="4" fill="${G}" stroke="${B}"/><rect x="11" y="6" width="10" height="4" fill="${L}" stroke="${B}"/><rect x="11" y="11" width="10" height="4" fill="${L}" stroke="${B}"/><rect x="11" y="16" width="10" height="4" fill="${L}" stroke="${B}"/>`,
  search: `<circle cx="7" cy="14.5" r="4.3" fill="#DCEBFF" stroke="${B}" stroke-width="1.5"/><circle cx="17" cy="14.5" r="4.3" fill="#DCEBFF" stroke="${B}" stroke-width="1.5"/><path d="M5 10l2-6h3l1 4h2l1-4h3l2 6" fill="${G}" stroke="${B}" stroke-width="1.2"/>`,
  searchbook: `<path d="M2 6c2.6-1 5.3-.9 8 .7v11c-2.7-1.6-5.4-1.8-8-.8z" fill="${L}" stroke="${B}"/><path d="M18 6c-2.6-1-5.3-.9-8 .7v11c2.7-1.6 5.4-1.8 8-.8z" fill="${G}" stroke="${B}"/><circle cx="17" cy="15.5" r="3.4" fill="#DCEBFF" stroke="${BL}" stroke-width="1.6"/><path d="M19.5 18l2.5 2.5" stroke="${BL}" stroke-width="2"/>`,
  last: `<circle cx="10" cy="10" r="6" fill="#DCEBFF" stroke="${B}" stroke-width="1.6"/><path d="M14.5 14.5l6 6" stroke="${B}" stroke-width="2.4"/><path d="M10 6.5V10l2.5 1.5" stroke="${RD}" stroke-width="1.5" fill="none"/>`,
  saved: `<circle cx="10" cy="10" r="6" fill="#DCEBFF" stroke="${B}" stroke-width="1.6"/><path d="M14.5 14.5l6 6" stroke="${B}" stroke-width="2.4"/><path d="M10 6.3l1.1 2.3 2.5.3-1.8 1.7.5 2.5-2.3-1.2-2.3 1.2.5-2.5-1.8-1.7 2.5-.3z" fill="${G}" stroke="${B}" stroke-width=".7"/>`,
  next: `<path d="M17 5v14L6 12z" fill="${GR}" stroke="#1B5E20"/>`,
  prev: `<path d="M7 5v14l11-7z" fill="${GR}" stroke="#1B5E20"/>`,
  first: `<path d="M5 5v14l9-7z" fill="${GR}" stroke="#1B5E20"/><path d="M16 5h3v14h-3z" fill="${GR}" stroke="#1B5E20"/>`,
  lastp: `<path d="M19 5v14l-9-7z" fill="${GR}" stroke="#1B5E20"/><path d="M5 5h3v14H5z" fill="${GR}" stroke="#1B5E20"/>`,
  card: `<rect x="2.5" y="4.5" width="19" height="15" rx="2" fill="${L}" stroke="${B}" stroke-width="1.3"/><circle cx="8" cy="10.5" r="2.5" fill="${G}" stroke="${B}"/><path d="M4.8 16.5c.6-2.2 5.8-2.2 6.4 0M13.5 9h5.5M13.5 12h5.5M13.5 15h4" stroke="${B}" fill="none"/>`,
  ctr: `<rect x="2.5" y="3.5" width="19" height="17" rx="1.5" fill="#fff" stroke="${B}" stroke-width="1.3"/><path d="M2.5 7.5h19" stroke="${B}"/><rect x="3.5" y="8.5" width="5" height="11" fill="${G}"/><rect x="9.5" y="8.5" width="5" height="11" fill="${L}"/><path d="M15.5 10.5h5M15.5 13h5M15.5 15.5h3.5" stroke="${B}"/>`,
  edit: `<path d="M4 20l1.2-4.6L16 4.6a2 2 0 0 1 2.8 0l.6.6a2 2 0 0 1 0 2.8L8.6 18.8z" fill="${G}" stroke="${B}" stroke-width="1.3"/><path d="M14.5 6l3.5 3.5" stroke="${B}"/><path d="M4 20l1.2-4.6 3.4 3.4z" fill="#555"/>`,
  export: `<path d="M4 10v10h16V10" fill="${L}" stroke="${B}" stroke-width="1.4"/><path d="M12 15V3M7.5 7.5L12 3l4.5 4.5" stroke="${BL}" stroke-width="2" fill="none"/>`,
  import: `<path d="M4 10v10h16V10" fill="${L}" stroke="${B}" stroke-width="1.4"/><path d="M12 3v12M7.5 10.5L12 15l4.5-4.5" stroke="${GR}" stroke-width="2" fill="none"/>`,
  quran: `<rect x="4" y="2.5" width="16" height="19" rx="1.5" fill="#2E6B3A" stroke="#173D20" stroke-width="1.2"/><rect x="6.5" y="5" width="11" height="14" rx="1" fill="none" stroke="${G}" stroke-width="1.1"/><path d="M12 8.2l1 2 2.2.3-1.6 1.5.4 2.2-2-1-2 1 .4-2.2-1.6-1.5 2.2-.3z" fill="${G}"/>`,
  clip: `<rect x="4.5" y="4" width="15" height="17.5" rx="1.5" fill="${L}" stroke="${B}" stroke-width="1.3"/><rect x="8.5" y="2.3" width="7" height="4" rx="1" fill="${G}" stroke="${B}"/><path d="M7.5 10h9M7.5 13h9M7.5 16h6" stroke="${B}"/>`,
  options: `<circle cx="12" cy="12" r="3.3" fill="${G}" stroke="${B}" stroke-width="1.3"/><path d="M12 2.5v3M12 18.5v3M2.5 12h3M18.5 12h3M5.3 5.3l2.1 2.1M16.6 16.6l2.1 2.1M5.3 18.7l2.1-2.1M16.6 7.4l2.1-2.1" stroke="${B}" stroke-width="2.2"/>`,
  globe: `<circle cx="12" cy="12" r="9" fill="#DCEBFF" stroke="${BL}" stroke-width="1.4"/><path d="M3 12h18M12 3c3 3.5 3 14.5 0 18M12 3c-3 3.5-3 14.5 0 18" stroke="${BL}" fill="none"/><path d="M15 15l5 5" stroke="${GR}" stroke-width="2.4"/>`,
  xsearch: `<circle cx="10" cy="10" r="7" fill="#DCEBFF" stroke="${BL}" stroke-width="1.4"/><path d="M3 10h14M10 3c2.3 2.6 2.3 11.4 0 14M10 3c-2.3 2.6-2.3 11.4 0 14" stroke="${BL}" fill="none"/><path d="M15 15l6 6" stroke="${B}" stroke-width="2.6"/>`,
  own: `<path d="M3 21V9l9-6 9 6v12z" fill="${L}" stroke="${B}" stroke-width="1.3"/><path d="M7 21v-7h3v7M11 21v-9h3v9M15 21v-6h3v6" fill="${G}" stroke="${B}"/>`,
  s4: `<ellipse cx="12" cy="5.5" rx="8" ry="3" fill="${G}" stroke="${B}" stroke-width="1.2"/><path d="M4 5.5v13c0 1.7 3.6 3 8 3s8-1.3 8-3v-13" fill="${L}" stroke="${B}" stroke-width="1.2"/><text x="12" y="17.5" font-size="9" text-anchor="middle" fill="${BL}" font-weight="bold" font-family="Tahoma">4</text>`,
  s3: `<ellipse cx="12" cy="5.5" rx="8" ry="3" fill="${G}" stroke="${B}" stroke-width="1.2"/><path d="M4 5.5v13c0 1.7 3.6 3 8 3s8-1.3 8-3v-13" fill="${L}" stroke="${B}" stroke-width="1.2"/><text x="12" y="17.5" font-size="9" text-anchor="middle" fill="${RD}" font-weight="bold" font-family="Tahoma">3</text>`,
  copy: `<rect x="8" y="7" width="12" height="14" rx="1.3" fill="#fff" stroke="${B}" stroke-width="1.3"/><rect x="4" y="3" width="12" height="14" rx="1.3" fill="${L}" stroke="${B}" stroke-width="1.3"/>`,
  trash: `<path d="M5 7h14l-1.3 14H6.3z" fill="${L}" stroke="${B}" stroke-width="1.3"/><path d="M3.5 7h17M9 7V4h6v3M10 11v6M14 11v6" stroke="${B}" stroke-width="1.3" fill="none"/>`,
  up: `<path d="M12 5l7 8h-4.5v6h-5v-6H5z" fill="${G}" stroke="${B}"/>`,
  down: `<path d="M12 19l7-8h-4.5V5h-5v6H5z" fill="${G}" stroke="${B}"/>`,
  plus: `<circle cx="12" cy="12" r="9" fill="${GR}"/><path d="M12 7v10M7 12h10" stroke="#fff" stroke-width="2.2"/>`,
  folder: `<path d="M2.5 6.5h7l2 2h10v11h-19z" fill="${G}" stroke="${B}" stroke-width="1.3"/>`,
  font: `<path d="M4 20L10.5 4h3L20 20M7 14h10" stroke="${B}" stroke-width="2" fill="none"/>`,
  palette: `<path d="M12 3a9 9 0 1 0 0 18c1.5 0 2-1 1.5-2-.6-1.2.2-2.5 1.6-2.5H17a4 4 0 0 0 4-4C21 7 17 3 12 3z" fill="${L}" stroke="${B}" stroke-width="1.3"/><circle cx="7.5" cy="11" r="1.6" fill="${RD}"/><circle cx="10" cy="7" r="1.6" fill="${BL}"/><circle cx="15" cy="7.5" r="1.6" fill="${GR}"/>`,
  win: `<rect x="2.5" y="4" width="13" height="10" fill="#fff" stroke="${B}"/><rect x="8.5" y="10" width="13" height="10" fill="${L}" stroke="${B}"/><path d="M2.5 6.5h13M8.5 12.5h13" stroke="${BL}" stroke-width="2"/>`,
  check: `<path d="M4 12.5l5 5L20 6.5" stroke="${GR}" stroke-width="2.6" fill="none"/>`,
  x: `<path d="M6 6l12 12M18 6L6 18" stroke="${RD}" stroke-width="2.4"/>`,
  info: `<circle cx="12" cy="12" r="9" fill="#DCEBFF" stroke="${BL}" stroke-width="1.4"/><path d="M12 10.5v6.5" stroke="${BL}" stroke-width="2.2"/><circle cx="12" cy="7.3" r="1.3" fill="${BL}"/>`,
  author: `<circle cx="12" cy="8" r="4" fill="${G}" stroke="${B}" stroke-width="1.3"/><path d="M4 21c0-4.4 3.6-7 8-7s8 2.6 8 7" fill="${L}" stroke="${B}" stroke-width="1.3"/>`,
  tash: `<text x="12" y="19" font-size="16" text-anchor="middle" fill="${B}" font-family="Amiri,serif">بَ</text>`,
  bar2: `<rect x="2.5" y="4" width="19" height="5" fill="${G}" stroke="${B}"/><rect x="2.5" y="11" width="19" height="5" fill="${L}" stroke="${B}"/><path d="M5 19.5h14" stroke="${B}" stroke-width="1.5"/>`,
};
const ic = (n, s) => `<svg viewBox="0 0 24 24" ${s ? `width="${s}" height="${s}"` : ""} aria-hidden="true">${P[n] || ""}</svg>`;

// ------------------------------------------------------------------ الألوان: الأصلي وعشر هيئات
const THEMES = [
  { id: "orig", name: "الأصلي (3.65)", v: {} },
  { id: "ivory", name: "عاجي كلاسيكي", v: { "--bar": "#F3EEDF", "--bar2": "#FBF8EF", "--frame": "#EFE7D2", "--title1": "#6E5320", "--title2": "#9C7A34", "--paper": "#FFFEF8", "--desk": "#E6DCC3", "--btnh": "#FFF5D6" } },
  { id: "winxp", name: "رمادي ويندوز", v: { "--bar": "#E4E4E4", "--bar2": "#F7F7F7", "--barline": "#A9A9A9", "--frame": "#DADADA", "--title1": "#2A5698", "--title2": "#4C7BC4", "--paper": "#FFFFFF", "--desk": "#B9C3CF", "--btnh": "#DCE8FA", "--btnb": "#7DA2DB", "--head": "#8B0000" } },
  { id: "emerald", name: "زمردي أندلسي", v: { "--bar": "#E4EFE7", "--bar2": "#F3F8F4", "--barline": "#97B4A0", "--frame": "#D6E6DA", "--title1": "#1F5C3A", "--title2": "#2F7E52", "--paper": "#FBFDF8", "--desk": "#B9D1C0", "--head": "#7A4B00", "--btnh": "#FFF3C8", "--accent": "#1F5C3A" } },
  { id: "navy", name: "كحلي ذهبي", v: { "--bar": "#E7E9F0", "--bar2": "#F5F6FA", "--barline": "#99A0B6", "--frame": "#D9DDE8", "--title1": "#182A4E", "--title2": "#2C4677", "--paper": "#FFFDF6", "--desk": "#2C3A58", "--head": "#8B5A00", "--btnh": "#FFF0C2" } },
  { id: "wood", name: "خشبي دافئ", v: { "--bar": "#E9DCC6", "--bar2": "#F4EBDB", "--barline": "#A68C66", "--frame": "#DCC9A9", "--title1": "#5A3A1A", "--title2": "#80562B", "--paper": "#FFF9EE", "--desk": "#A5825A", "--head": "#7A1F00" } },
  { id: "parch", name: "ورق عتيق", v: { "--bar": "#EADFC2", "--bar2": "#F5EDD6", "--barline": "#B2A07A", "--frame": "#E2D3AE", "--title1": "#6B4E1E", "--title2": "#93733A", "--paper": "#F8EFD8", "--ink": "#2B2116", "--desk": "#CDBA8E", "--head": "#7B1E10" } },
  { id: "night", name: "ليلي هادئ", v: { "--bar": "#2E3138", "--bar2": "#383C44", "--barline": "#55595F", "--frame": "#3A3E46", "--title1": "#1C1F24", "--title2": "#2C3038", "--paper": "#23262B", "--ink": "#E8E2D2", "--head": "#E2B25C", "--foot": "#C9C2B0", "--aya": "#8FD19E", "--hadith": "#9EC1FF", "--num": "#E2B25C", "--desk": "#1D1F23", "--btn": "#D8D2C2", "--btnh": "#5A6170", "--btnb": "#8A7A50", "--soft": "#A49E90", "--hl": "#7A6418", "--uiink": "#E8E2D2", "--uiink2": "#E2B25C" } },
  { id: "sky", name: "سماوي صافٍ", v: { "--bar": "#E6F0F8", "--bar2": "#F5FAFD", "--barline": "#98B3C9", "--frame": "#D8E7F2", "--title1": "#245D8F", "--title2": "#3E82BE", "--paper": "#FFFFFF", "--desk": "#BFD6E8", "--btnh": "#FFF5D1" } },
  { id: "maroon", name: "عنابي وقور", v: { "--bar": "#F1E6E4", "--bar2": "#FAF4F3", "--barline": "#B79A95", "--frame": "#E8D7D3", "--title1": "#5E1A1A", "--title2": "#8A2C2C", "--paper": "#FFFCF7", "--desk": "#C9AAA4", "--head": "#7A1010" } },
  { id: "olive", name: "زيتوني", v: { "--bar": "#ECEDDD", "--bar2": "#F7F7EE", "--barline": "#A6A784", "--frame": "#E0E2C8", "--title1": "#4F5A1E", "--title2": "#6F7D2D", "--paper": "#FEFDF6", "--desk": "#C3C69E", "--head": "#6B3A00" } },
];
const CUSTOM_VARS = [["--btn", "خلفية الأزرار"], ["--bar", "خلفية الأشرطة والقوائم"], ["--frame", "خلفية الإطار"], ["--title1", "شريط عنوان الشاشات"], ["--paper", "خلفية النص"], ["--ink", "لون النص"], ["--head", "لون العناوين"], ["--foot", "لون الحواشي"], ["--aya", "لون الآيات"], ["--desk", "خلفية سطح البرنامج"]];
const DEFAULT_FONT = { tfont: "Traditional Arabic", tsize: 22, tline: 1.85, fsize: 18 };
// زخرفة سطح البرنامج (نجمة ثمانية مرسومة)
const STAR = "data:image/svg+xml," + encodeURIComponent(`<svg xmlns="http://www.w3.org/2000/svg" width="120" height="120" viewBox="0 0 120 120"><g fill="none" stroke="#7a5a26" stroke-opacity=".16" stroke-width="1.2"><path d="M60 14l13 33 33 13-33 13-13 33-13-33-33-13 33-13z"/><path d="M27.5 27.5l32.5 14 32.5-14-14 32.5 14 32.5-32.5-14-32.5 14 14-32.5z"/><circle cx="60" cy="60" r="12"/><path d="M0 0l14 14M120 0l-14 14M0 120l14-14M120 120l-14-14"/></g></svg>`);

function applyLook() {
  const root = document.documentElement.style;
  const all = new Set(); THEMES.forEach(t => Object.keys(t.v).forEach(k => all.add(k))); CUSTOM_VARS.forEach(([k]) => all.add(k));
  all.forEach(k => root.removeProperty(k));
  const th = THEMES.find(t => t.id === pref("sh_theme", "orig")) || THEMES[0];
  Object.entries(th.v).forEach(([k, v]) => root.setProperty(k, v));
  Object.entries(pref("sh_custom", {}) || {}).forEach(([k, v]) => v && root.setProperty(k, v));
  const f = Object.assign({}, DEFAULT_FONT, pref("sh_font", {}));
  root.setProperty("--tfont", `"${f.tfont}", "Traditional Arabic", "Amiri", serif`);
  root.setProperty("--tsize", f.tsize + "px");
  root.setProperty("--tline", f.tline);
  root.setProperty("--fsize", f.fsize + "px");
  root.setProperty("--ico", pref("sh_ico", 26) + "px");
  const desk = $("#desk"), img = pref("sh_bgimg", "");
  desk.classList.toggle("photo", !!img);
  desk.classList.toggle("pattern", !img);
  root.setProperty("--deskimg", `url("${img || STAR}")`);
  $("#toolbar2").classList.toggle("hide", !pref("sh_bar2", true));
}

// ------------------------------------------------------------------ مدير الشاشات (داخل النافذة الرئيسة)
const WM = {
  wins: new Map(), z: 10, n: 0,
  open(key, o) {
    const ex = this.wins.get(key);
    if (ex) { if (ex.el.classList.contains("min")) ex.el.classList.remove("min"); this.focus(ex); ex.reused = true; return ex; }
    const d = $("#desk"), W = d.clientWidth, H = d.clientHeight;
    const w = { key, kind: o.kind || key, reused: false };
    w.el = el(`<div class="win"><div class="wtitle"><span class="wi">${ic(o.icon || "selbk", 18)}</span><span class="wt"></span>
      <button class="wbtn" data-a="min" title="تصغير">–</button><button class="wbtn" data-a="max" title="تكبير/استعادة">▢</button><button class="wbtn x" data-a="close" title="إغلاق">✕</button></div>
      <div class="wbody"></div><div class="wresize"></div></div>`);
    w.body = $(".wbody", w.el);
    w.setTitle = t => { w.title = t; $(".wt", w.el).textContent = t; WM.menuWins(); };
    w.setTitle(o.title);
    const ww = Math.min(W - 20, o.w || 760), hh = Math.min(H - 20, o.h || 520);
    const k = this.n++ % 8;
    Object.assign(w.el.style, { width: ww + "px", height: hh + "px", top: Math.max(4, (o.center ? (H - hh) / 2 : 12 + k * 26)) + "px", left: Math.max(4, (o.center ? (W - ww) / 2 : W - ww - 12 - k * 26)) + "px" });
    if (o.max && !o.center) w.el.classList.add("max");
    d.appendChild(w.el);
    w.onClose = o.onClose; w.onFocus = o.onFocus; w.onKey = o.onKey;
    $(".wtitle", w.el).addEventListener("mousedown", e => { if (!e.target.closest(".wbtn")) this.drag(w, e); });
    $(".wtitle", w.el).addEventListener("dblclick", e => { if (!e.target.closest(".wbtn")) this.toggleMax(w); });
    $(".wresize", w.el).addEventListener("mousedown", e => this.resize(w, e));
    w.el.addEventListener("mousedown", () => this.focus(w), true);
    $$(".wbtn", w.el).forEach(b => b.onclick = () => { const a = b.dataset.a; if (a === "close") this.close(w); else if (a === "max") this.toggleMax(w); else this.minimize(w); });
    this.wins.set(key, w);
    this.focus(w);
    try { o.build && o.build(w); } catch (e) { fail(e); }
    this.menuWins();
    return w;
  },
  focus(w) {
    if (this.front === w) return;
    this.front = w;
    w.el.style.zIndex = ++this.z;
    this.wins.forEach(x => x.el.classList.toggle("front", x === w));
    if (w.onFocus) w.onFocus();
    setActive(w.book ? w : (S.active && WM.wins.get(S.active.key) ? S.active : null));
  },
  close(w) {
    if (w.onClose) try { w.onClose(); } catch (e) { }
    w.el.remove();
    this.wins.delete(w.key);
    if (this.front === w) this.front = null;
    if (S.active === w) setActive(null);
    let top = null;
    this.wins.forEach(x => { if (!top || +x.el.style.zIndex > +top.el.style.zIndex) top = x; });
    if (top) this.focus(top);
    this.menuWins();
  },
  closeAll() { Array.from(this.wins.values()).forEach(w => this.close(w)); },
  toggleMax(w) { w.el.classList.remove("min"); w.el.classList.toggle("max"); },
  minimize(w) { w.el.classList.remove("max"); w.el.classList.add("min"); const i = Array.from(this.wins.values()).filter(x => x.el.classList.contains("min")).indexOf(w); w.el.style.left = (8 + i * 236) + "px"; },
  drag(w, e) {
    if (w.el.classList.contains("max")) return;
    e.preventDefault();
    const sx = e.clientX, sy = e.clientY, ox = w.el.offsetLeft, oy = w.el.offsetTop;
    const mv = ev => { w.el.style.left = (ox + ev.clientX - sx) + "px"; w.el.style.top = Math.max(0, oy + ev.clientY - sy) + "px"; };
    const up = () => { removeEventListener("mousemove", mv); removeEventListener("mouseup", up); };
    addEventListener("mousemove", mv); addEventListener("mouseup", up);
  },
  resize(w, e) {
    e.preventDefault();
    const sx = e.clientX, sy = e.clientY, ow = w.el.offsetWidth, oh = w.el.offsetHeight, ol = w.el.offsetLeft;
    const mv = ev => { const dx = sx - ev.clientX; w.el.style.width = Math.max(300, ow + dx) + "px"; w.el.style.left = (ol - Math.max(300 - ow, dx)) + "px"; w.el.style.height = Math.max(160, oh + ev.clientY - sy) + "px"; };
    const up = () => { removeEventListener("mousemove", mv); removeEventListener("mouseup", up); };
    addEventListener("mousemove", mv); addEventListener("mouseup", up);
  },
  arrange(mode) {
    const l = Array.from(this.wins.values()).filter(w => !w.el.classList.contains("min"));
    const d = $("#desk"), W = d.clientWidth, H = d.clientHeight;
    l.forEach((w, i) => {
      w.el.classList.remove("max");
      let s;
      if (mode === "cascade") s = { top: 8 + i * 28, left: Math.max(4, W - Math.round(W * .72) - 8 - i * 28), width: Math.round(W * .72), height: Math.round(H * .72) };
      else if (mode === "h") { const h = Math.floor(H / l.length); s = { top: i * h, left: 0, width: W, height: h }; }
      else { const ww = Math.floor(W / l.length); s = { top: 0, left: W - (i + 1) * ww, width: ww, height: H }; }
      Object.assign(w.el.style, { top: s.top + "px", left: s.left + "px", width: s.width + "px", height: s.height + "px" });
    });
  },
  menuWins() { if (Menu.built) Menu.refreshWins(); },
};

// الكتاب النشط: تعمل عليه أزرار الشريط العلوي (بطاقة، تصدير، بحث في الكتاب، عرض كامل…)
function setActive(w) {
  S.active = w;
  const b = w && w.book;
  $("#activebar").textContent = b ? `${b.title}${b.author ? " — " + b.author : ""}${b.srcName ? "   [" + b.srcName + "]" : ""}` : "";
  $$(".tb[data-need]").forEach(x => x.classList.toggle("dis", !b));
}
const SRC_NAME = { own: "مكتبتي", s4: "الشاملة 4", s3: "الشاملة 3.65" };

// ------------------------------------------------------------------ القوائم والأشرطة
const SOON = "في الإصدار القادم";
const Menu = {
  built: false,
  defs: () => [
    ["ملف", [
      ["selbk", "اختيار كتاب (غرفة التحكم)", openCtr, "Ctrl+O"],
      ["display", "عرض كامل للكتاب الحالي", () => needBook(b => openReader(b.src, b.id, b.pno, { full: true }))],
      ["card", "بطاقة الكتاب الحالي", () => needBook(showCard)],
      "-",
      ["import", "استيراد ملفات…", openImport],
      ["export", "تصدير كتب…", () => openExport()],
      "-",
      ["x", "خروج", () => window.close()],
    ]],
    ["بحث", [
      ["searchbook", "في الكتاب الحالي", () => needBook(b => openSearch({ book: b })), "Ctrl+F"],
      ["search", "في النصوص", () => openSearch({ field: "text" }), "F3"],
      ["tree", "في العناوين", () => openSearch({ field: "titles" })],
      "-",
      ["last", "عرض نتائج آخر بحث", openLastResults],
      ["xsearch", "البحث الخارجي (المواقع والمكتبات)", openXSearch],
    ]],
    ["شاشات", [
      ["ctr", "غرفة التحكم", openCtr],
      ["clip", "الحافظات", openClip],
      ["options", "خيارات البرنامج", () => openOptions()],
      "-",
      ["quran", "القرآن الكريم وتفسيره", null],
      ["author", "شاشة المؤلفين", null],
      ["edit", "تحرير الكتاب والفهرسة", null],
    ]],
    ["خدمات", [
      ["bar2", "الشريط الإضافي", () => { setPref("sh_bar2", !pref("sh_bar2", true)); applyLook(); Menu.build(); }, null, () => pref("sh_bar2", true)],
      ["palette", "الألوان والخلفيات", () => openOptions("look")],
      ["font", "لوحة الخطوط", () => openOptions("font")],
      ["folder", "تغيير خلفية البرنامج…", pickBackground],
      ["win", "إرجاع الخلفية الافتراضية", () => { setPref("sh_bgimg", ""); applyLook(); }],
      "-",
      ["s4", "مسار الشاملة 4 وفحصه", () => openOptions("paths")],
      ["s3", "مسار مكتبة الشاملة 3.65 وفحصه", () => openOptions("paths")],
      ["folder", "فتح مجلد الكتب المصدَّرة", () => api("reveal", { path: S.status.out }).catch(fail)],
    ]],
    ["المكتبات الخارجية", [
      ["globe", "الاستيراد الخارجي (مصادر الكتب)", openXImport],
      ["xsearch", "البحث الخارجي", openXSearch],
      "-",
      ["s4", "كتب الشاملة 4 (في غرفة التحكم)", () => openCtr("s4")],
      ["s3", "كتب الشاملة 3.65 (في غرفة التحكم)", () => openCtr("s3")],
    ]],
    ["نوافذ", [
      ["win", "تتالٍ", () => WM.arrange("cascade")],
      ["win", "ترتيب أفقي", () => WM.arrange("h")],
      ["win", "ترتيب رأسي", () => WM.arrange("v")],
      ["x", "إغلاق الكل", () => WM.closeAll()],
      "wins",
    ]],
    ["مساعدة", [
      ["info", "عن البرنامج", about],
      ["info", "اختصارات لوحة المفاتيح", keysHelp],
    ]],
  ],
  build() {
    const bar = $("#menubar"); bar.innerHTML = "";
    this.defs().forEach(([name, items]) => {
      const mi = el(`<div class="mi">${name}<div class="menu"></div></div>`);
      const m = $(".menu", mi);
      items.forEach(it => {
        if (it === "-") m.appendChild(el(`<div class="sep"></div>`));
        else if (it === "wins") { m.appendChild(el(`<div class="sep"></div>`)); m.appendChild(el(`<div class="winlist"></div>`)); }
        else {
          const [icon, label, fn, key, checked] = it;
          const x = el(`<div class="it${fn ? "" : " dis"}${checked && checked() ? " chk" : ""}" ${fn ? "" : `title="${SOON}"`}>${ic(icon)}<span>${label}${fn ? "" : ` <span class="muted">(${SOON})</span>`}</span>${key ? `<span class="k">${key}</span>` : ""}</div>`);
          if (fn) x.onclick = e => { e.stopPropagation(); this.close(); fn(); };
          m.appendChild(x);
        }
      });
      mi.onclick = e => { e.stopPropagation(); const o = mi.classList.contains("open"); this.close(); if (!o) { mi.classList.add("open"); this.refreshWins(); } };
      mi.onmouseenter = () => { if ($(".mi.open")) { this.close(); mi.classList.add("open"); this.refreshWins(); } };
      bar.appendChild(mi);
    });
    this.built = true;
  },
  close() { $$(".mi.open").forEach(x => x.classList.remove("open")); },
  refreshWins() {
    const l = $(".winlist"); if (!l) return; l.innerHTML = "";
    WM.wins.forEach(w => { const x = el(`<div class="it${WM.front === w ? " chk" : ""}">${ic("win")}<span>${esc(w.title)}</span></div>`); x.onclick = e => { e.stopPropagation(); Menu.close(); w.el.classList.remove("min"); WM.focus(w); }; l.appendChild(x); });
  },
};
document.addEventListener("click", () => { Menu.close(); $("#ctx").style.display = "none"; });

function buildToolbar() {
  const T = [
    ["selbk", "يفتح شاشة اختيار كتاب (غرفة التحكم)", openCtr],
    ["display", "عرض كامل للكتاب الحالي في شاشة مستقلة", () => needBook(b => openReader(b.src, b.id, b.pno, { full: true })), 1],
    ["tree", "عرض / إخفاء شجرة العناوين", toggleTree, 1],
    "|",
    "pagebox",
    "|",
    ["searchbook", "بحث في الكتاب الحالي", () => needBook(b => openSearch({ book: b })), 1],
    ["search", "شاشة البحث العامة", () => openSearch({})],
    ["last", "عرض نتائج آخر بحث", openLastResults],
    "|",
    ["next", "الصفحة التالية", () => readerCmd("next"), 1],
    ["prev", "الصفحة السابقة", () => readerCmd("prev"), 1],
    ["first", "أول الكتاب", () => readerCmd("first"), 1],
    ["lastp", "آخر الكتاب", () => readerCmd("last"), 1],
    "|",
    ["card", "بطاقة الكتاب", () => needBook(showCard), 1],
    ["ctr", "غرفة التحكم", openCtr],
    ["edit", "تحرير الكتاب (" + SOON + ")", null],
    ["export", "تصدير الكتاب الحالي", () => needBook(b => openExport(b)), 1],
    ["import", "استيراد ملفات", openImport],
    "|",
    ["quran", "القرآن الكريم وتفسيره (" + SOON + ")", null],
    ["clip", "الحافظات", openClip],
    ["options", "خيارات البرنامج", () => openOptions()],
  ];
  const tb = $("#toolbar"); tb.innerHTML = "";
  T.forEach(t => {
    if (t === "|") return tb.appendChild(el(`<span class="tsep"></span>`));
    if (t === "pagebox") {
      const b = el(`<span class="tbox"><input type="search" id="pgq" placeholder="بحث في الصفحة الحالية"><button class="tb" title="بحث في الصفحة الحالية وتلوين النتائج">${ic("searchbook")}</button></span>`);
      const go = () => { const r = activeReader(); if (r) r.mark($("#pgq").value); };
      $("button", b).onclick = go; $("input", b).onkeydown = e => { if (e.key === "Enter") go(); };
      return tb.appendChild(b);
    }
    const [icon, tip, fn, need] = t;
    const b = el(`<button class="tb${fn ? "" : " dis"}" title="${esc(tip)}" ${need ? "data-need=1" : ""}>${ic(icon)}</button>`);
    if (fn) b.onclick = fn;
    tb.appendChild(b);
  });
  // الشريط الإضافي: المكتبات والاستيراد والبحث الخارجي
  const t2 = $("#toolbar2"); t2.innerHTML = "";
  [["own", "مكتبتي", () => openCtr("own")], ["s4", "الشاملة 4", () => openCtr("s4")], ["s3", "الشاملة 3.65", () => openCtr("s3")], "|",
    ["globe", "الاستيراد الخارجي", openXImport], ["xsearch", "البحث الخارجي", openXSearch], "|",
    ["clip", "النسخ التراكمي", toggleCum, "cum"], ["tash", "إخفاء التشكيل", toggleTash, "tash"]].forEach(t => {
    if (t === "|") return t2.appendChild(el(`<span class="tsep"></span>`));
    const [icon, label, fn, id] = t;
    const b = el(`<button class="tl" ${id ? `id="t2${id}"` : ""}>${ic(icon)}<span>${label}</span></button>`);
    b.onclick = fn; t2.appendChild(b);
  });
  syncToggles();
}
function syncToggles() {
  const c = $("#t2cum"), t = $("#t2tash");
  if (c) c.classList.toggle("on", !!pref("sh_cum", false));
  if (t) t.classList.toggle("on", !!pref("sh_notash", false));
}
function toggleCum() { setPref("sh_cum", !pref("sh_cum", false)); syncToggles(); toast(pref("sh_cum") ? "النسخ التراكمي: كل ما تنسخه من الكتب يُضاف إلى الحافظة الحالية" : "أُوقف النسخ التراكمي"); }
function toggleTash() { setPref("sh_notash", !pref("sh_notash", false)); syncToggles(); WM.wins.forEach(w => w.reader && w.reader.render()); }
function toggleTree() { setPref("sh_tree", !pref("sh_tree", true)); WM.wins.forEach(w => w.reader && w.reader.root.classList.toggle("notree", !pref("sh_tree", true))); }
function needBook(fn) { const w = S.active; if (!w || !w.book) return toast("لا يوجد كتاب نشط: افتح كتابًا أولًا"); fn(Object.assign({}, w.book, { pno: w.reader ? w.reader.pno : 0 })); }
function activeReader() { const w = S.active; return w && w.reader; }
function readerCmd(c) { const r = activeReader(); if (r) r.cmd(c); }

// ------------------------------------------------------------------ نافذة حوار
function modal(title, html, buttons = [["إغلاق", null]], w) {
  return new Promise(res => {
    const d = $("#dlg");
    d.innerHTML = `<div class="wtitle"><span class="wt">${esc(title)}</span><button class="wbtn x">✕</button></div><div class="dbody">${html}</div><div class="btnrow"></div>`;
    if (w) d.style.width = w + "px"; else d.style.width = "";
    const close = v => { $("#modal").classList.remove("on"); res(v); };
    $(".wbtn", d).onclick = () => close(null);
    buttons.forEach(([label, val, pri]) => { const b = el(`<button class="b${pri ? " pri" : ""}">${label}</button>`); b.onclick = () => close(typeof val === "function" ? val(d) : val); $(".btnrow", d).appendChild(b); });
    $("#modal").classList.add("on");
    const f = $("input,select", d); if (f) setTimeout(() => f.focus(), 30);
  });
}
async function ask(title, label, val = "") {
  return modal(title, `<div class="field"><label>${label}</label><input type="text" id="askv" style="width:320px" value="${esc(val)}"></div>`,
    [["موافق", d => $("#askv", d).value.trim(), 1], ["إلغاء", null]]);
}
async function chooseCat(msg) {
  const cats = await api("cats");
  const opts = `<option value="-1">قسمه في المكتبة التي جاء منها (يُنشأ إن لم يوجد)</option>` + cats.filter(c => !c.pending).map(c => `<option value="${c.id}">${esc(c.name)}</option>`).join("");
  return modal("القسم في مكتبتي", `<p>${msg || "في أي قسم توضع الكتب؟"}</p><select id="cc" style="width:100%">${opts}</select>`, [["موافق", d => +$("#cc", d).value, 1], ["إلغاء", null]]);
}

// ------------------------------------------------------------------ مصادر الكتب (مكتبتي / الشاملة 4 / الشاملة 3.65)
const Src = {
  async cats(src) { return src === "own" ? (await api("cats")).filter(c => c.count > 0 || !c.pending) : api("sh/cats?" + qs({ src })); },
  async books(src, cat) { return src === "own" ? api("books?" + qs({ cat })) : api("sh/books?" + qs({ src, cat })); },
  async book(src, id) { return src === "own" ? api("book?" + qs({ id })) : api("sh/book?" + qs({ src, id })); },
  async page(src, id, pno) { return src === "own" ? api("page?" + qs({ book: id, pno })) : api("sh/page?" + qs({ src, id, pno })); },
  ready(src) { return src === "own" || (S.status[src] && S.status[src].ok); },
};
async function loadStatus() { try { S.status = await api("sh/status"); } catch (e) { S.status = {}; } }

// ------------------------------------------------------------------ غرفة التحكم
function openCtr(src) {
  S.ctrWant = typeof src === "string" ? src : null;
  const w = WM.open("ctr", { title: "غرفة التحكم", icon: "ctr", max: true, build: buildCtr });
  if (w.reused && S.ctrWant && w.ctr && w.ctr.src !== S.ctrWant) w.ctr.setSrc(S.ctrWant);
  return w;
}
function buildCtr(w) {
  const st = { src: S.ctrWant || "own", cat: null, books: [], cur: null, sel: new Set(), sort: pref("sh_sort", "alpha"), tab: "card" };
  w.ctr = st;
  w.body.innerHTML = `<div class="srcsel"><b>المكتبة:</b><span class="s" data-s="own">${ic("own", 16)} مكتبتي</span><span class="s" data-s="s4">${ic("s4", 16)} الشاملة 4</span><span class="s" data-s="s3">${ic("s3", 16)} الشاملة 3.65</span><span class="grow"></span><span class="muted mini" id="srcinfo"></span></div>
  <div class="ctr">
    <div class="pane"><div class="ph">أقسام الكتب<span class="sp"></span><span class="n muted mini" id="ccount"></span></div><div class="list catlist" id="cats"></div>
      <div class="btnrow" id="catbtns"><input type="search" id="cq" placeholder="تصفية الأقسام" style="flex:1;min-width:80px"><button class="b ic" data-a="add" title="قسم جديد">${ic("plus")}</button><button class="b ic" data-a="ren" title="إعادة تسمية القسم">${ic("edit")}</button><button class="b ic" data-a="up" title="أعلى">${ic("up")}</button><button class="b ic" data-a="down" title="أسفل">${ic("down")}</button><button class="b ic" data-a="del" title="حذف القسم">${ic("trash")}</button></div></div>
    <div class="pane"><div class="ph">أسماء الكتب<span class="sp"></span><label class="mini"><input type="radio" name="srt" value="alpha"> أبجديًّا</label><label class="mini"><input type="radio" name="srt" value="death"> بالوفيات</label><label class="mini"><input type="radio" name="srt" value="src"> ترتيب المصدر</label></div>
      <div class="list" id="books"></div>
      <div class="btnrow"><input type="search" id="bq" placeholder="تصفية: اسم كتاب أو مؤلف" style="flex:1;min-width:90px"><label class="mini"><input type="checkbox" id="ball"> الكل</label><span class="muted mini" id="bcount"></span></div>
      <div class="btnrow"><button class="b pri" data-a="open">${ic("display")} عرض</button><button class="b" data-a="full" title="عرض كامل في شاشة مستقلة">${ic("display")} عرض كامل</button><button class="b" data-a="exp">${ic("export")} تصدير</button><button class="b" data-a="imp">${ic("import")} استيراد إلى مكتبتي</button><button class="b" data-a="move">${ic("folder")} نقل</button><button class="b" data-a="del">${ic("trash")} حذف</button></div></div>
    <div class="pane"><div class="ph" id="ctitle">—</div><div class="tabs"><span class="tab on" data-t="card">بطاقة الكتاب</span><span class="tab" data-t="toc">الفهرس</span><span class="tab" data-t="browse">تصفح</span></div><div class="tabbody card" id="cardb"></div>
      <div class="btnrow" id="browsebar" style="display:none"><button class="b ic" data-a="bn">${ic("next")}</button><button class="b ic" data-a="bp">${ic("prev")}</button><span class="muted mini" id="bpl"></span></div></div>
  </div>`;
  const B = w.body;
  st.setSrc = async src => {
    st.src = src; st.cat = null; st.cur = null; st.sel.clear();
    $$(".srcsel .s", B).forEach(x => x.classList.toggle("on", x.dataset.s === src));
    $("#catbtns", B).querySelectorAll("button").forEach(b => b.style.display = src === "own" ? "" : "none");
    $$('[data-a="imp"]', B).forEach(b => b.style.display = src === "own" ? "none" : "");
    $$('[data-a="move"],[data-a="del"]', B).forEach(b => { if (b.closest("#catbtns")) return; b.style.display = src === "own" ? "" : "none"; });
    await loadStatus();
    $$(".srcsel .s", B).forEach(x => x.classList.toggle("off", !Src.ready(x.dataset.s)));
    const info = $("#srcinfo", B);
    if (!Src.ready(src)) {
      const s = S.status[src] || {};
      $("#cats", B).innerHTML = ""; $("#books", B).innerHTML = "";
      $("#cardb", B).innerHTML = `<div class="note">${esc(s.err || "لم يُحدَّد المسار")}<br><br><button class="b pri" id="gopath">${ic("folder")} تحديد المسار في الخيارات</button></div>`;
      $("#gopath", B).onclick = () => openOptions("paths");
      info.textContent = "";
      return;
    }
    info.textContent = src === "own" ? "" : `${S.status[src].books} كتابًا — ${S.status[src].root}`;
    await st.loadCats();
  };
  st.loadCats = async () => {
    try { S.cats = await Src.cats(st.src); } catch (e) { return fail(e); }
    st.allCats = S.cats;
    drawCats();
    const first = st.allCats[0];
    if (first) selectCat(first.id);
  };
  const drawCats = () => {
    const f = normAr($("#cq", B).value);
    const l = $("#cats", B); l.innerHTML = "";
    st.allCats.filter(c => !f || normAr(c.name).includes(f)).forEach(c => {
      const r = el(`<div class="row${c.id === st.cat ? " sel" : ""}" data-id="${c.id}"><span>${esc(c.name)}</span><span class="n">${c.count != null ? c.count : ""}</span></div>`);
      r.onclick = () => selectCat(c.id);
      l.appendChild(r);
    });
    $("#ccount", B).textContent = st.allCats.length + " قسمًا";
  };
  const selectCat = async id => {
    st.cat = id; drawCats();
    try { st.books = await Src.books(st.src, id); } catch (e) { return fail(e); }
    st.sel.clear(); $("#ball", B).checked = false;
    drawBooks();
  };
  const sorted = () => {
    const f = normAr($("#bq", B).value);
    let l = st.books.filter(b => !f || normAr(b.title + " " + (b.author || "")).includes(f));
    if (st.sort === "alpha") l = l.slice().sort((a, b) => normAr(a.title).localeCompare(normAr(b.title), "ar"));
    else if (st.sort === "death") l = l.slice().sort((a, b) => (+(a.dn || a.death) || 99999) - (+(b.dn || b.death) || 99999));
    return l;
  };
  const drawBooks = () => {
    const l = $("#books", B); l.innerHTML = "";
    const list = sorted();
    const frag = document.createDocumentFragment();
    list.slice(0, 4000).forEach(b => {
      const r = el(`<div class="row${st.cur === b.id ? " sel" : ""}" data-id="${b.id}"><input type="checkbox" ${st.sel.has(b.id) ? "checked" : ""}><span>${esc(b.title)}${b.death ? ` (${esc(b.death)})` : ""}</span></div>`);
      r.onclick = e => { if (e.target.type === "checkbox") { e.target.checked ? st.sel.add(b.id) : st.sel.delete(b.id); return; } st.cur = b.id; $$(".row.sel", l).forEach(x => x.classList.remove("sel")); r.classList.add("sel"); showBookCard(b); };
      r.ondblclick = () => openReader(st.src, b.id, 0);
      frag.appendChild(r);
    });
    l.appendChild(frag);
    $("#bcount", B).textContent = list.length + " كتابًا";
  };
  const showBookCard = async b => {
    $("#ctitle", B).textContent = b.title;
    $("#cardb", B).innerHTML = `<span class="muted">… تحميل</span>`;
    try {
      const bk = await Src.book(st.src, b.id);
      st.curBook = bk; st.bp = 0;
      w.book = { src: st.src, id: b.id, title: bk.title, author: bk.author, srcName: SRC_NAME[st.src] };
      setActive(w);
      drawTab();
    } catch (e) { $("#cardb", B).innerHTML = `<div class="err">${esc(e.message)}</div>`; }
  };
  const drawTab = async () => {
    const bk = st.curBook, c = $("#cardb", B);
    $$(".tabs .tab", B).forEach(t => t.classList.toggle("on", t.dataset.t === st.tab));
    $("#browsebar", B).style.display = st.tab === "browse" ? "" : "none";
    if (!bk) return;
    if (st.tab === "card") {
      c.innerHTML = `<b>الكتاب:</b> ${esc(bk.title)}\n<b>المؤلف:</b> ${esc(bk.author || "—")}${bk.death ? " (ت " + esc(bk.death) + ")" : ""}\n<b>القسم:</b> ${esc(bk.catName || "")}\n<b>عدد الصفحات:</b> ${bk.pages}   <b>العناوين:</b> ${(bk.tocList || []).length}\n<b>المكتبة:</b> ${SRC_NAME[st.src]}\n\n${esc(bk.info || "")}`;
    } else if (st.tab === "toc") {
      c.innerHTML = (bk.tocList || []).map(t => `<div class="tnode l${t[1]}" data-p="${t[0]}" style="padding-right:${(t[1] - 1) * 16 + 4}px">${esc(t[2])}</div>`).join("") || `<span class="muted">لا فهرس لهذا الكتاب</span>`;
      $$(".tnode", c).forEach(n => n.ondblclick = n.onclick = () => openReader(st.src, bk.id, +n.dataset.p));
    } else {
      try {
        const p = await Src.page(st.src, bk.id, st.bp);
        c.innerHTML = `<div>${esc(p.body).replace(/\n/g, "<br>")}</div>${p.foot ? `<hr><div style="font-size:.85em">${esc(p.foot).replace(/\n/g, "<br>")}</div>` : ""}`;
        $("#bpl", B).textContent = `ص ${st.bp + 1} من ${bk.pages}`;
      } catch (e) { c.textContent = e.message; }
    }
  };
  $$(".srcsel .s", B).forEach(x => x.onclick = () => st.setSrc(x.dataset.s));
  $("#cq", B).oninput = drawCats;
  $("#bq", B).oninput = drawBooks;
  $$('input[name=srt]', B).forEach(r => { r.checked = r.value === st.sort; r.onchange = () => { st.sort = r.value; setPref("sh_sort", r.value); drawBooks(); }; });
  $("#ball", B).onchange = e => { st.sel.clear(); if (e.target.checked) sorted().forEach(b => st.sel.add(b.id)); drawBooks(); };
  $$(".tabs .tab", B).forEach(t => t.onclick = () => { st.tab = t.dataset.t; drawTab(); });
  $('[data-a="bn"]', B).onclick = () => { if (st.curBook && st.bp < st.curBook.pages - 1) { st.bp++; drawTab(); } };
  $('[data-a="bp"]', B).onclick = () => { if (st.bp > 0) { st.bp--; drawTab(); } };
  const ids = () => st.sel.size ? Array.from(st.sel) : st.cur != null ? [st.cur] : [];
  B.addEventListener("click", async e => {
    const btn = e.target.closest("button[data-a]"); if (!btn) return;
    const a = btn.dataset.a, inCat = !!btn.closest("#catbtns");
    try {
      if (inCat) {
        if (a === "add") { const n = await ask("قسم جديد", "اسم القسم"); if (n) { await api("cat/add", { name: n }); st.loadCats(); } }
        else if (a === "ren" && st.cat != null) { const c = st.allCats.find(x => x.id === st.cat); const n = await ask("إعادة تسمية القسم", "الاسم الجديد", c && c.name); if (n) { await api("cat/rename", { id: st.cat, name: n }); st.loadCats(); } }
        else if (a === "del" && st.cat != null) { if (await modal("حذف القسم", "يُحذف القسم وتُنقل كتبه إلى «بانتظار التصنيف». أتتابع؟", [["حذف", true, 1], ["إلغاء", null]])) { await api("cat/delete", { id: st.cat }); st.loadCats(); } }
        else if ((a === "up" || a === "down") && st.cat != null) {
          const l = st.allCats.map(c => c.id), i = l.indexOf(st.cat), j = a === "up" ? i - 1 : i + 1;
          if (j >= 0 && j < l.length) { [l[i], l[j]] = [l[j], l[i]]; await api("cat/order", { ids: l }); const keep = st.cat; await st.loadCats(); selectCat(keep); }
        }
        return;
      }
      const sel = ids();
      if (a === "open" && sel.length) openReader(st.src, sel[0], 0);
      else if (a === "full" && sel.length) openReader(st.src, sel[0], 0, { full: true });
      else if (a === "exp" && sel.length) openExport({ src: st.src, ids: sel, title: sel.length > 1 ? sel.length + " كتب" : (st.curBook && st.curBook.title) });
      else if (a === "imp" && sel.length) {
        const cat = await chooseCat(`استيراد ${sel.length} كتاب من ${SRC_NAME[st.src]} إلى مكتبتي (تبقى الأصول كما هي).`);
        if (cat === null) return;
        const r = await api("sh/import", { src: st.src, ids: sel, cat });
        watchJob(r.job, "استيراد إلى مكتبتي");
      } else if (a === "move" && sel.length) {
        const cats = await api("cats");
        const c = await modal("نقل إلى قسم", `<select id="mc" style="width:100%">${cats.map(x => `<option value="${x.id}">${esc(x.name)}</option>`).join("")}</select>`, [["نقل", d => +$("#mc", d).value, 1], ["إلغاء", null]]);
        if (c != null) { await api("book/move", { ids: sel, cat: c }); selectCat(st.cat); }
      } else if (a === "del" && sel.length) {
        if (await modal("حذف من مكتبتي", `يُحذف ${sel.length} كتاب من مكتبة البرنامج نهائيًّا. أتتابع؟`, [["حذف", true, 1], ["إلغاء", null]])) { await api("book/delete", { ids: sel }); selectCat(st.cat); toast("حُذف"); }
      }
    } catch (er) { fail(er); }
  });
  w.onFocus = () => { if (w.book) setActive(w); };
  st.setSrc(st.src);
}

// ------------------------------------------------------------------ شاشة العرض
function openReader(src, id, pno = 0, o = {}) {
  let key = "display";
  if (o.full) { // «عرض كامل»: شاشة مستقلة لكل كتاب، وأقدمها يُعاد استعماله إن زادت على ثلاث
    key = "full:" + src + ":" + id;
    const fulls = Array.from(WM.wins.values()).filter(x => x.key.startsWith("full:"));
    if (!WM.wins.has(key) && fulls.length >= 3) WM.close(fulls[0]);
  }
  const w = WM.open(key, { title: "شاشة العرض", icon: "display", max: true, kind: "reader", build: w => { w.reader = new Reader(w); } });
  w.reader.open(src, id, pno, o.hl || [], o.pid);
  return w;
}
class Reader {
  constructor(w) {
    this.w = w; this.pno = 0; this.hl = []; this.find = "";
    w.body.innerHTML = `<div class="reader${pref("sh_tree", true) ? "" : " notree"}">
      <div class="tree"><div class="ph">العناوين<span class="sp"></span><span class="muted mini tcount"></span></div><div class="list tlist"></div>
        <div class="btnrow"><input type="search" class="tq" placeholder="بحث في العناوين" style="flex:1"></div></div>
      <div class="text"><div class="bhead"></div><div class="pagetext empty">…</div>
        <div class="navbar">
          <button class="tb" data-c="next" title="التالية (←)">${ic("next")}</button><button class="tb" data-c="prev" title="السابقة (→)">${ic("prev")}</button>
          <button class="tb" data-c="first" title="الأولى">${ic("first")}</button><button class="tb" data-c="last" title="الأخيرة">${ic("lastp")}</button>
          <span class="tsep"></span><span class="lbl plbl">ج</span><select class="part"></select><span class="lbl">ص</span><input type="number" class="pg" min="1"><button class="b" data-c="go">اذهب</button>
          <span class="lbl pinfo"></span><span class="grow"></span>
          <label><input type="checkbox" class="nt"> إخفاء التشكيل</label>
          <button class="tb" data-c="zin" title="تكبير الخط">${ic("font", 18)}<b style="font-size:11px">+</b></button><button class="tb" data-c="zout" title="تصغير الخط">${ic("font", 14)}<b style="font-size:11px">−</b></button>
          <button class="tb" data-c="clip" title="نسخ المظلَّل إلى الحافظة مع المصدر">${ic("clip")}</button>
          <button class="tb" data-c="card" title="بطاقة الكتاب">${ic("card")}</button>
          <button class="tb" data-c="find" title="بحث في هذا الكتاب">${ic("searchbook")}</button>
        </div></div></div>`;
    this.root = $(".reader", w.body);
    this.text = $(".pagetext", w.body);
    $$(".navbar [data-c]", w.body).forEach(b => b.onclick = () => this.cmd(b.dataset.c));
    $(".pg", w.body).onkeydown = e => { if (e.key === "Enter") this.cmd("go"); };
    $(".part", w.body).onchange = e => this.go(+e.target.value);
    $(".nt", w.body).onchange = e => { setPref("sh_notash", e.target.checked); syncToggles(); WM.wins.forEach(x => x.reader && x.reader.render()); };
    $(".tq", w.body).oninput = () => this.drawTree();
    w.onKey = e => {
      if (e.target.closest("input,select,textarea")) return;
      if (e.key === "ArrowLeft" || e.key === "PageDown") { e.preventDefault(); this.cmd("next"); }
      else if (e.key === "ArrowRight" || e.key === "PageUp") { e.preventDefault(); this.cmd("prev"); }
      else if (e.key === "Home" && e.ctrlKey) this.cmd("first");
      else if (e.key === "End" && e.ctrlKey) this.cmd("last");
    };
    this.text.addEventListener("copy", () => { if (pref("sh_cum", false)) setTimeout(() => this.toClip(true), 0); });
    this.text.addEventListener("contextmenu", e => {
      e.preventDefault();
      ctxMenu(e, [["نسخ", () => document.execCommand("copy")], ["نسخ مع المصدر", () => this.copyRef()], ["إضافة إلى الحافظة الحالية", () => this.toClip()], ["بحث عن المظلَّل في المكتبة", () => openSearch({ q: String(getSelection()).trim() })]]);
    });
  }
  async open(src, id, pno, hl, pid) {
    this.src = src; this.id = id; this.hl = hl || [];
    this.text.className = "pagetext empty"; this.text.textContent = "… تحميل الكتاب";
    try { this.book = await Src.book(src, id); } catch (e) { this.text.textContent = e.message; return; }
    const b = this.book;
    this.w.book = { src, id, title: b.title, author: b.author, srcName: SRC_NAME[src] };
    this.w.setTitle(b.title + (src === "own" ? "" : " — " + SRC_NAME[src]));
    $(".bhead", this.w.body).textContent = b.title + (b.author ? " — " + b.author : "");
    $(".part", this.w.body).innerHTML = (b.parts || []).map(p => `<option value="${p[1]}">${esc(p[0] || "1")}</option>`).join("");
    $(".part", this.w.body).style.display = $(".plbl", this.w.body).style.display = (b.parts || []).length > 1 ? "" : "none";
    this.drawTree();
    setActive(this.w);
    if (pid != null && b.pids) { const i = b.pids.indexOf(pid); if (i >= 0) pno = i; }
    if (pno == null && b.lastPg) pno = b.lastPg;
    this.go(pno || 0);
  }
  drawTree() {
    const l = $(".tlist", this.w.body), toc = (this.book && this.book.tocList) || [];
    $(".tcount", this.w.body).textContent = toc.length ? toc.length + " عنوانًا" : "";
    const f = normAr($(".tq", this.w.body).value);
    l.innerHTML = "";
    if (f) { // تصفية: قائمة مسطحة
      toc.forEach((t, i) => { if (normAr(t[2]).includes(f)) l.appendChild(this.tnode(t, i, false)); });
      return;
    }
    const stack = [{ lvl: 0, box: l }];
    toc.forEach((t, i) => {
      while (stack.length > 1 && stack[stack.length - 1].lvl >= t[1]) stack.pop();
      const hasKids = i + 1 < toc.length && toc[i + 1][1] > t[1];
      const n = this.tnode(t, i, hasKids);
      stack[stack.length - 1].box.appendChild(n);
      if (hasKids) {
        const kids = el(`<div class="tkids${t[1] >= 2 ? " shut" : ""}"></div>`);
        stack[stack.length - 1].box.appendChild(kids);
        $(".tg", n).textContent = t[1] >= 2 ? "◂" : "▾";
        $(".tg", n).onclick = e => { e.stopPropagation(); kids.classList.toggle("shut"); $(".tg", n).textContent = kids.classList.contains("shut") ? "◂" : "▾"; };
        stack.push({ lvl: t[1], box: kids });
      }
    });
  }
  tnode(t, i, kids) {
    const n = el(`<div class="tnode l${t[1]}" data-i="${i}" style="padding-right:${(t[1] - 1) * 14 + 4}px" title="${esc(t[2])}"><span class="tg">${kids ? "▾" : ""}</span><span>${esc(t[2])}</span></div>`);
    n.onclick = () => this.go(t[0]);
    return n;
  }
  async go(n) {
    const b = this.book; if (!b) return;
    n = Math.max(0, Math.min(b.pages - 1, n | 0));
    this.pno = n;
    try { this.page = await Src.page(this.src, this.id, n); } catch (e) { this.text.textContent = e.message; return; }
    this.render();
    const lab = (b.labels || [])[n] || ["", ""];
    $(".pg", this.w.body).value = lab[1] || n + 1;
    $(".pinfo", this.w.body).textContent = `${lab[0] ? "ج " + lab[0] + " / " : ""}ص ${lab[1] || n + 1}   (${n + 1} من ${b.pages})`;
    const parts = b.parts || [];
    let pv = null; parts.forEach(p => { if (p[1] <= n) pv = p[1]; });
    if (pv != null) $(".part", this.w.body).value = pv;
    // العنوان الحالي في الشجرة
    const toc = b.tocList || [];
    let cur = -1; toc.forEach((t, i) => { if (t[0] <= n) cur = i; });
    $$(".tnode.cur", this.w.body).forEach(x => x.classList.remove("cur"));
    const node = $(`.tnode[data-i="${cur}"]`, this.w.body);
    if (node) { let p = node.parentElement; while (p && p.classList.contains("tkids")) { p.classList.remove("shut"); p = p.parentElement; } node.classList.add("cur"); node.scrollIntoView({ block: "nearest" }); }
    if (this.src === "own") api("last", { book: this.id, pno: n }).catch(() => { });
  }
  render() {
    const p = this.page; if (!p) return;
    const nt = pref("sh_notash", false);
    $(".nt", this.w.body).checked = nt;
    const titles = new Set(((this.book.tocList || []).filter(t => t[0] === this.pno)).map(t => normAr(t[2])));
    const fmt = s => {
      let h = esc(nt ? noTash(s) : s);
      h = h.replace(/﴿[^﴾]*﴾/g, m => `<span class="aya">${m}</span>`).replace(/\{[^}\n]{2,300}\}/g, m => `<span class="aya">${m}</span>`);
      h = h.replace(/\((\d{1,3})\)/g, `<span class="fn">($1)</span>`);
      return h;
    };
    const paras = String(p.body || "").split(/\n+/).filter(x => x.trim());
    let html = paras.map(x => `<p class="${titles.has(normAr(x)) ? "ttl" : ""}">${fmt(x)}</p>`).join("");
    if (String(p.foot || "").trim()) html += `<div class="footsep"></div><div class="foot">${String(p.foot).split(/\n+/).filter(x => x.trim()).map(x => `<p>${fmt(x)}</p>`).join("")}</div>`;
    html += `<div class="pgno">[${p.part ? "ج " + esc(p.part) + " - " : ""}ص ${esc(p.page || this.pno + 1)}]</div>`;
    this.text.className = "pagetext";
    this.text.innerHTML = html || `<span class="muted">صفحة فارغة</span>`;
    this.text.scrollTop = 0;
    const words = this.hl.concat(this.find ? this.find.split(/\s+/) : []).filter(Boolean);
    if (words.length) highlight(this.text, words);
  }
  mark(q) { this.find = String(q || "").trim(); this.render(); const m = $("mark", this.text); if (m) m.scrollIntoView({ block: "center" }); else if (this.find) toast("لم يوجد في هذه الصفحة"); }
  cmd(c) {
    const b = this.book; if (!b) return;
    if (c === "next") this.go(this.pno + 1);
    else if (c === "prev") this.go(this.pno - 1);
    else if (c === "first") this.go(0);
    else if (c === "last") this.go(b.pages - 1);
    else if (c === "go") {
      const v = $(".pg", this.w.body).value.trim(), part = $(".part", this.w.body).selectedOptions[0];
      const pr = part ? part.textContent : "";
      let idx = (b.labels || []).findIndex(l => String(l[1]) === v && (!pr || (b.parts || []).length < 2 || String(l[0] || "1") === pr));
      if (idx < 0) idx = (+v || 1) - 1;
      this.go(idx);
    } else if (c === "zin" || c === "zout") {
      const f = Object.assign({}, DEFAULT_FONT, pref("sh_font", {}));
      f.tsize = Math.max(12, Math.min(48, f.tsize + (c === "zin" ? 2 : -2))); f.fsize = Math.max(11, Math.round(f.tsize * .8));
      setPref("sh_font", f); applyLook();
    } else if (c === "clip") this.toClip();
    else if (c === "card") showCard(this.w.book);
    else if (c === "find") openSearch({ book: this.w.book });
  }
  ref() { const l = (this.book.labels || [])[this.pno] || ["", ""]; return `[${this.book.title}${this.book.author ? "، " + this.book.author : ""}${l[0] ? "، ج " + l[0] : ""}، ص ${l[1] || this.pno + 1}]`; }
  copyRef() { const t = String(getSelection()).trim(); if (!t) return toast("ظلّل نصًّا أولًا"); navigator.clipboard.writeText(t + "\n" + this.ref()).then(() => toast("نُسخ مع المصدر")); }
  toClip(silent) {
    const t = String(getSelection()).trim();
    if (!t) return silent || toast("ظلّل نصًّا أولًا ثم اضغط زر الحافظة");
    Clip.add({ text: t, ref: this.ref(), src: this.src, book: this.id, pno: this.pno, title: this.book.title });
    toast("أُضيف إلى الحافظة «" + Clip.cur().name + "»");
  }
}
// تلوين كلمات البحث مع تجاوز التشكيل واختلاف الهمزات
function highlight(root, words) {
  const pats = words.map(w => normAr(w)).filter(w => w.length > 1).map(w => w.split("").map(ch => {
    const c = ch === "ا" ? "[اأإآٱ]" : ch === "ي" ? "[يى]" : ch === "ه" ? "[هة]" : ch.replace(/[.*+?^${}()|[\]\\]/g, "\\$&");
    return c + "[\\u064B-\\u0652\\u0670\\u0640]*";
  }).join(""));
  if (!pats.length) return;
  const re = new RegExp("(" + pats.join("|") + ")", "g");
  const tw = document.createTreeWalker(root, NodeFilter.SHOW_TEXT), nodes = [];
  while (tw.nextNode()) nodes.push(tw.currentNode);
  nodes.forEach(n => {
    if (!re.test(n.nodeValue)) return; re.lastIndex = 0;
    const span = document.createElement("span");
    span.innerHTML = esc(n.nodeValue).replace(re, "<mark>$1</mark>");
    n.parentNode.replaceChild(span, n);
  });
}
function ctxMenu(e, items) {
  const m = $("#ctx"); m.innerHTML = "";
  items.forEach(([l, f]) => { const x = el(`<div class="it">${l}</div>`); x.onclick = () => { m.style.display = "none"; f(); }; m.appendChild(x); });
  m.style.display = "block";
  m.style.left = Math.min(innerWidth - 220, e.clientX - 200) + "px"; m.style.top = Math.min(innerHeight - m.offsetHeight - 4, e.clientY) + "px";
}
async function showCard(b) {
  try {
    const bk = await Src.book(b.src, b.id);
    modal("بطاقة الكتاب", `<div class="card" style="max-height:60vh">${esc(`الكتاب: ${bk.title}\nالمؤلف: ${bk.author || "—"}${bk.death ? " (ت " + bk.death + ")" : ""}\nالقسم: ${bk.catName || ""}\nعدد الصفحات: ${bk.pages}\nالمكتبة: ${SRC_NAME[b.src]}\n\n${bk.info || ""}`)}</div>`, [["إغلاق", null]], 620);
  } catch (e) { fail(e); }
}

// ------------------------------------------------------------------ شاشة البحث
function openSearch(o = {}) {
  const w = WM.open("search", { title: "شاشة البحث", icon: "search", max: true, build: buildSearch });
  if (w.search) w.search.prefill(o);
  return w;
}
function buildSearch(w) {
  const st = { src: "own", tab: "and", field: "text", cats: new Set(), books: new Set(), all: [], catList: [], focusCat: null, oneBook: null };
  w.search = st;
  const rows = [1, 2, 3, 4, 5].map(i => `<div class="srow"><input type="text" class="sq" data-i="${i}" placeholder="${i === 1 ? "اكتب كلمة أو عبارة" : ""}"><select class="sm"><option value="part">جزء من كلمة</option><option value="whole">كلمة كاملة</option></select></div>`).join("");
  w.body.innerHTML = `<div class="srcsel"><b>البحث في:</b><span class="s" data-s="own">${ic("own", 16)} مكتبتي</span><span class="s" data-s="s4">${ic("s4", 16)} الشاملة 4</span><span class="grow"></span><span class="muted mini" id="onebook"></span></div>
  <div class="sgrid">
    <div class="pane"><div class="ph">الكتب<span class="sp"></span><span class="muted mini" id="bsel"></span></div><div class="btnrow"><input type="search" id="sbq" placeholder="تصفية الكتب" style="flex:1"></div><div class="list" id="sbooks"></div>
      <div class="btnrow"><button class="b" data-a="allbooks">جميع كتب البرنامج</button><button class="b" data-a="nobooks">إلغاء جميع الكتب</button></div></div>
    <div class="pane"><div class="ph">الأقسام<span class="sp"></span><span class="muted mini" id="csel"></span></div><div class="list catlist" id="scats"></div>
      <div class="btnrow"><button class="b" data-a="grp">المجموعة كلها</button><button class="b" data-a="nogrp">إلغاء المجموعة</button></div></div>
    <div class="pane sform"><div class="ph">بحث في /<label><input type="radio" name="fld" value="text" checked> النصوص</label><label><input type="radio" name="fld" value="titles"> العناوين</label></div>
      <div class="tabs"><span class="tab on" data-t="and">و</span><span class="tab" data-t="or">أو</span></div>
      <div class="pad" style="padding:6px 8px;border:1px solid #A49C84;background:#fff">
        <div class="field" style="margin:0 0 4px"><b>ابحث عن ${"<span id=tabw>جميع</span>"} هذه العبارات</b><span class="grow"></span><label><input type="checkbox" id="ord"> مرتبة (العبارة متصلة)</label></div>
        ${rows}
        <div class="field"><label style="min-width:0"><input type="checkbox" id="ham" checked disabled> تجاهل الفروق بين الهمزات ونحوها والتشكيل</label></div>
        <div class="field"><label style="min-width:0"><input type="checkbox" id="infoot" checked> البحث في الحواشي أيضًا</label></div>
        <div class="btnrow" style="padding:4px 0"><button class="b pri" data-a="go">${ic("search")} بحث</button><button class="b" data-a="clear">${ic("x")} مسح</button><span class="grow"></span><button class="b" data-a="last">${ic("last")} نتائج آخر بحث</button></div>
      </div>
      <div class="ph" style="margin-top:4px">مجالات البحث المحفوظة<span class="sp"></span><button class="b ic" data-a="saveset" title="حفظ الاختيار الحالي">${ic("plus")}</button><button class="b ic" data-a="delset" title="حذف المجال المحدد">${ic("trash")}</button></div>
      <div class="list" id="sets" style="background:#fff;border:1px solid #A49C84;max-height:150px"></div>
    </div>
  </div>`;
  const B = w.body;
  st.setSrc = async src => {
    if (src !== "own" && !Src.ready(src)) { await loadStatus(); if (!Src.ready(src)) { toast((S.status[src] && S.status[src].err) || "حدّد مسار الشاملة 4 من الخيارات"); return; } }
    st.src = src; st.cats.clear(); st.books.clear();
    $$(".srcsel .s", B).forEach(x => x.classList.toggle("on", x.dataset.s === src));
    try { st.catList = await Src.cats(src); st.all = await Src.books(src, -1); } catch (e) { return fail(e); }
    st.focusCat = null; drawCats(); drawBooks(); drawSets();
  };
  const count = () => { $("#csel", B).textContent = st.cats.size ? st.cats.size + " محدد" : ""; $("#bsel", B).textContent = st.books.size ? st.books.size + " محدد" : ""; };
  const drawCats = () => {
    const l = $("#scats", B); l.innerHTML = "";
    st.catList.forEach(c => {
      const r = el(`<div class="row${st.focusCat === c.id ? " sel" : ""}"><input type="checkbox" ${st.cats.has(c.id) ? "checked" : ""}><span>${esc(c.name)}</span></div>`);
      r.onclick = e => {
        if (e.target.type === "checkbox") { e.target.checked ? st.cats.add(c.id) : st.cats.delete(c.id); count(); return; }
        st.focusCat = st.focusCat === c.id ? null : c.id; drawCats(); drawBooks();
      };
      l.appendChild(r);
    });
    count();
  };
  const visibleBooks = () => {
    const f = normAr($("#sbq", B).value);
    return st.all.filter(b => (st.focusCat == null || b.cat === st.focusCat) && (!f || normAr(b.title + " " + (b.author || "")).includes(f)));
  };
  const drawBooks = () => {
    const l = $("#sbooks", B); l.innerHTML = "";
    const frag = document.createDocumentFragment();
    visibleBooks().slice(0, 3000).forEach(b => {
      const r = el(`<div class="row"><input type="checkbox" ${st.books.has(b.id) ? "checked" : ""}><span>${esc(b.title)}</span></div>`);
      r.onclick = e => { const cb = $("input", r); if (e.target !== cb) cb.checked = !cb.checked; cb.checked ? st.books.add(b.id) : st.books.delete(b.id); count(); };
      frag.appendChild(r);
    });
    l.appendChild(frag); count();
  };
  const drawSets = () => {
    const l = $("#sets", B); l.innerHTML = "";
    (pref("sh_sets", []) || []).filter(s => s.src === st.src).forEach((s, i) => {
      const r = el(`<div class="row"><span>${esc(s.name)}</span><span class="n">${(s.books || []).length ? s.books.length + " كتاب" : (s.cats || []).length + " قسم"}</span></div>`);
      r.onclick = () => { $$(".row.sel", l).forEach(x => x.classList.remove("sel")); r.classList.add("sel"); st.setSel = s; st.cats = new Set(s.cats || []); st.books = new Set(s.books || []); drawCats(); drawBooks(); };
      l.appendChild(r);
    });
  };
  st.prefill = o => {
    if (o.field) { st.field = o.field; $$('input[name=fld]', B).forEach(r => r.checked = r.value === o.field); }
    st.oneBook = o.book || null;
    $("#onebook", B).innerHTML = st.oneBook ? `البحث في كتاب واحد: <b>${esc(st.oneBook.title)}</b> <button class="b" id="unone">كل الكتب</button>` : "";
    if (st.oneBook) $("#unone", B).onclick = () => st.prefill({});
    if (o.q) { $$(".sq", B)[0].value = o.q; }
    if (st.oneBook && st.oneBook.src !== st.src && st.oneBook.src !== "s3") st.setSrc(st.oneBook.src);
    setTimeout(() => $$(".sq", B)[0].focus(), 50);
  };
  $$(".srcsel .s", B).forEach(x => x.onclick = () => st.setSrc(x.dataset.s));
  $("#sbq", B).oninput = drawBooks;
  $$(".tabs .tab", B).forEach(t => t.onclick = () => { st.tab = t.dataset.t; $$(".tabs .tab", B).forEach(x => x.classList.toggle("on", x === t)); $("#tabw", B).textContent = st.tab === "and" ? "جميع" : "أيٍّ من"; });
  $$('input[name=fld]', B).forEach(r => r.onchange = () => st.field = r.value);
  $$(".sq", B).forEach(i => i.onkeydown = e => { if (e.key === "Enter") run(); });
  B.addEventListener("click", async e => {
    const b = e.target.closest("button[data-a]"); if (!b) return;
    const a = b.dataset.a;
    if (a === "go") run();
    else if (a === "clear") $$(".sq", B).forEach(i => i.value = "");
    else if (a === "last") openLastResults();
    else if (a === "allbooks") { st.books.clear(); st.cats.clear(); st.catList.forEach(c => st.cats.add(c.id)); drawCats(); drawBooks(); }
    else if (a === "nobooks") { st.books.clear(); st.cats.clear(); drawCats(); drawBooks(); }
    else if (a === "grp") { visibleBooks().forEach(x => st.books.add(x.id)); if (st.focusCat != null) st.cats.add(st.focusCat); drawCats(); drawBooks(); }
    else if (a === "nogrp") { visibleBooks().forEach(x => st.books.delete(x.id)); if (st.focusCat != null) st.cats.delete(st.focusCat); drawCats(); drawBooks(); }
    else if (a === "saveset") {
      if (!st.books.size && !st.cats.size) return toast("حدد كتبًا أو أقسامًا أولًا");
      const n = await ask("حفظ مجال البحث", "اسم المجال (مثل: تخريج الأحاديث)"); if (!n) return;
      const l = (pref("sh_sets", []) || []).concat([{ name: n, src: st.src, cats: Array.from(st.cats), books: Array.from(st.books) }]);
      setPref("sh_sets", l); drawSets();
    } else if (a === "delset" && st.setSel) { setPref("sh_sets", (pref("sh_sets", []) || []).filter(s => s !== st.setSel && !(s.name === st.setSel.name && s.src === st.setSel.src))); st.setSel = null; drawSets(); }
  });
  const run = async () => {
    const parts = $$(".srow", B).map(r => ({ q: $(".sq", r).value.trim(), whole: $(".sm", r).value === "whole" })).filter(x => x.q);
    if (!parts.length) return toast("اكتب كلمة أو عبارة للبحث");
    const q = parts.map(p => p.q).join(" ");
    const ord = $("#ord", B).checked, whole = parts.some(p => p.whole) ? 1 : "";
    const mode = st.tab === "or" ? "any" : ord ? "exact" : "all";
    status("… جارٍ البحث"); const t0 = Date.now();
    try {
      let r, src = st.src;
      if (st.oneBook) {
        src = st.oneBook.src;
        if (src === "own") r = await api("search?" + qs({ q, mode, whole, books: st.oneBook.id, body: $("#infoot", B).checked ? "" : 1 }));
        else if (src === "s4") r = await api("sh/search?" + qs({ q, mode, whole, books: st.oneBook.id, foot: $("#infoot", B).checked ? 1 : 0 }));
        else r = await api("sh/findin?" + qs({ src, id: st.oneBook.id, q, mode }));
      } else {
        const books = st.books.size ? Array.from(st.books).join(",") : "", cats = !books && st.cats.size ? Array.from(st.cats).join(",") : "";
        if (st.field === "titles") {
          if (src === "own") { r = await api("titles?" + qs({ q, cats })); r.groups.forEach(g => g.hits.forEach(h => h.snip = esc(h.t))); }
          else r = await api("sh/search?" + qs({ q, mode, whole, books, cats, field: "titles" }));
        } else if (src === "own") r = await api("search?" + qs({ q, mode, whole, books, cats, body: $("#infoot", B).checked ? "" : 1 }));
        else r = await api("sh/search?" + qs({ q, mode, whole, books, cats, foot: $("#infoot", B).checked ? 1 : 0 }));
      }
      r.src = src; r.q = q; r.ms = r.ms || Date.now() - t0;
      S.lastRes = r;
      status(`${r.hits} نتيجة في ${r.books != null ? r.books : r.groups.length} كتاب — ${r.ms} م.ث`);
      openResults(r);
    } catch (e) { status("جاهز"); fail(e); }
  };
  st.setSrc("own");
}
function openLastResults() { if (!S.lastRes) return toast("لم تبحث بعد في هذه الجلسة"); openResults(S.lastRes); }
function openResults(r) {
  const w = WM.open("results", { title: "نتائج البحث", icon: "last", max: true, build: w => {
    w.body.innerHTML = `<div class="srcsel"><b class="rh"></b><span class="grow"></span><button class="b" data-a="again">${ic("search")} تعديل البحث</button></div>
      <div class="res"><div class="pane"><div class="ph">الكتب</div><div class="list rbooks"></div></div><div class="pane"><div class="ph rbt">النتائج</div><div class="list rhits"></div></div></div>`;
    $('[data-a="again"]', w.body).onclick = () => openSearch({});
  } });
  w.res = r;
  w.setTitle(`نتائج البحث: ${r.q}`);
  $(".rh", w.body).innerHTML = `«${esc(r.q)}» — ${r.hits} نتيجة في ${r.groups.length} كتاب${r.capped ? " (عُرض أول ما وُجد)" : ""} — ${SRC_NAME[r.src] || ""}`;
  const bl = $(".rbooks", w.body), hl = $(".rhits", w.body);
  bl.innerHTML = "";
  const all = el(`<div class="row sel"><b>كل الكتب</b><span class="n">${r.hits}</span></div>`);
  bl.appendChild(all);
  const showHits = gs => {
    hl.innerHTML = "";
    const frag = document.createDocumentFragment();
    gs.forEach(g => g.hits.forEach(h => {
      const where = `${esc(g.title)} — ${h.part ? "ج " + esc(h.part) + " " : ""}${h.page ? "ص " + esc(h.page) : h.pid ? "صفحة " + h.pid : ""}${h.foot ? " (في الحاشية)" : ""}`;
      const x = el(`<div class="hit"><div class="where">${where}</div><div>${h.snip || ""}</div></div>`);
      x.onclick = () => openReader(r.src, g.book, h.pno != null ? h.pno : 0, { hl: r.terms || r.q.split(/\s+/), pid: h.pno == null ? h.pid : null });
      frag.appendChild(x);
    }));
    hl.appendChild(frag);
  };
  all.onclick = () => { $$(".row.sel", bl).forEach(x => x.classList.remove("sel")); all.classList.add("sel"); showHits(r.groups); };
  r.groups.forEach(g => {
    const x = el(`<div class="row"><span>${esc(g.title)}</span><span class="n">${g.hits.length}</span></div>`);
    x.onclick = () => { $$(".row.sel", bl).forEach(y => y.classList.remove("sel")); x.classList.add("sel"); showHits([g]); };
    bl.appendChild(x);
  });
  showHits(r.groups);
  if (!r.groups.length) hl.innerHTML = `<div class="pad muted">لا نتائج. جرّب «أو» بدل «و»، أو ألغِ «مرتبة»، أو وسّع الأقسام.</div>`;
}

// ------------------------------------------------------------------ الخيارات
function openOptions(tab = "look") {
  const w = WM.open("options", { title: "خيارات البرنامج", icon: "options", w: 860, h: 620, center: true, build: buildOptions });
  w.opt.show(tab);
}
function buildOptions(w) {
  const st = {}; w.opt = st;
  w.body.innerHTML = `<div class="tabs"><span class="tab" data-t="look">${ic("palette", 16)} الألوان والخلفيات</span><span class="tab" data-t="font">${ic("font", 16)} الخطوط</span><span class="tab" data-t="paths">${ic("s4", 16)} المسارات والمكتبات</span><span class="tab" data-t="ui">${ic("bar2", 16)} الواجهة</span></div><div class="tabbody pad" id="ob"></div>`;
  const ob = $("#ob", w.body);
  st.show = async t => {
    st.t = t; $$(".tabs .tab", w.body).forEach(x => x.classList.toggle("on", x.dataset.t === t));
    if (t === "look") {
      const cur = pref("sh_theme", "orig"), cus = pref("sh_custom", {}) || {};
      ob.innerHTML = `<fieldset><legend>الهيئات الجاهزة (يبدأ البرنامج بالأصلية حتى تختار غيرها)</legend><div class="themes">${THEMES.map(t => {
        const v = Object.assign({ "--bar": "#ECE9D8", "--title1": "#8E6A2E", "--paper": "#FFFDF5", "--desk": "#D9CCAE", "--frame": "#E3DCC6", "--head": "#8B0000" }, t.v);
        return `<div class="th${t.id === cur ? " on" : ""}" data-id="${t.id}"><div class="pv"><div class="a" style="background:${v["--title1"]}"></div><div class="c" style="background:${v["--desk"]}"><i style="background:${v["--bar"]}"></i><i style="background:${v["--paper"]};border:1px solid ${v["--head"]}"></i><i style="background:${v["--frame"]}"></i></div></div><div class="nm">${t.name}</div></div>`;
      }).join("")}</div></fieldset>
      <fieldset><legend>تخصيص الألوان (فوق الهيئة المختارة)</legend>${CUSTOM_VARS.map(([k, n]) => `<div class="field"><label>${n}</label><input type="color" data-k="${k}" value="${cus[k] || getComputedStyle(document.documentElement).getPropertyValue(k).trim() || "#ffffff"}"><button class="b" data-r="${k}">الافتراضي</button></div>`).join("")}
      <div class="btnrow"><button class="b" id="resetc">إرجاع كل الألوان إلى الهيئة</button></div></fieldset>
      <fieldset><legend>خلفية سطح البرنامج</legend><div class="btnrow"><button class="b" id="bgpick">${ic("folder")} اختيار صورة من الحاسوب…</button><button class="b" id="bgreset">الزخرفة الافتراضية</button></div></fieldset>`;
      $$(".th", ob).forEach(x => x.onclick = () => { setPref("sh_theme", x.dataset.id); applyLook(); st.show("look"); });
      $$("input[type=color]", ob).forEach(i => i.oninput = () => { const c = Object.assign({}, pref("sh_custom", {})); c[i.dataset.k] = i.value; setPref("sh_custom", c); applyLook(); });
      $$("[data-r]", ob).forEach(b => b.onclick = () => { const c = Object.assign({}, pref("sh_custom", {})); delete c[b.dataset.r]; setPref("sh_custom", c); applyLook(); st.show("look"); });
      $("#resetc", ob).onclick = () => { setPref("sh_custom", {}); applyLook(); st.show("look"); };
      $("#bgpick", ob).onclick = pickBackground;
      $("#bgreset", ob).onclick = () => { setPref("sh_bgimg", ""); applyLook(); };
    } else if (t === "font") {
      const f = Object.assign({}, DEFAULT_FONT, pref("sh_font", {}));
      let sys = []; try { sys = await api("sh/sysfonts"); } catch (e) { }
      let user = []; try { user = (await api("fonts")).map(x => x.family || x.name).filter(Boolean); } catch (e) { }
      const fams = Array.from(new Set(["Traditional Arabic", "Simplified Arabic", "Arabic Typesetting", "Sakkal Majalla", "Amiri", "Scheherazade", "Lateef", "Markazi", "Naskh", "Noto Kufi", "Tajawal"].concat(user, sys)));
      ob.innerHTML = `<fieldset><legend>خط النص</legend>
        <div class="field"><label>الخط</label><select id="ff" style="min-width:260px">${fams.map(x => `<option ${x === f.tfont ? "selected" : ""} style="font-family:'${esc(x)}'">${esc(x)}</option>`).join("")}</select><button class="b" id="fadd">${ic("plus")} إضافة خط من ملف…</button></div>
        <div class="field"><label>حجم النص</label><input type="range" id="fs" min="12" max="48" value="${f.tsize}"><span id="fsv">${f.tsize}</span></div>
        <div class="field"><label>تباعد الأسطر</label><input type="range" id="fl" min="1.2" max="2.6" step=".05" value="${f.tline}"><span id="flv">${f.tline}</span></div>
        <div class="field"><label>حجم الحواشي</label><input type="range" id="fo" min="11" max="40" value="${f.fsize}"><span id="fov">${f.fsize}</span></div></fieldset>
        <div class="preview"><p style="margin:0">قَالَ ابْنُ مَهْدِيٍّ: كُتُبُهُ صِحَاحٌ. ﴿وَقُلْ رَبِّ زِدْنِي عِلْمًا﴾ (1)</p><div style="border-top:1px solid #777;width:35%;margin:.6em 0 .3em"></div><p style="font-size:var(--fsize);color:var(--foot);margin:0">(1) سورة طه: 114.</p></div>
        <div class="btnrow"><button class="b" id="freset">الخط الافتراضي</button></div>`;
      const save = () => { const g = { tfont: $("#ff", ob).value, tsize: +$("#fs", ob).value, tline: +$("#fl", ob).value, fsize: +$("#fo", ob).value }; $("#fsv", ob).textContent = g.tsize; $("#flv", ob).textContent = g.tline; $("#fov", ob).textContent = g.fsize; setPref("sh_font", g); applyLook(); };
      ["#ff", "#fs", "#fl", "#fo"].forEach(s => $(s, ob).oninput = save);
      $("#freset", ob).onclick = () => { setPref("sh_font", {}); applyLook(); st.show("font"); };
      $("#fadd", ob).onclick = async () => { try { await api("font/add", {}); toast("أُضيف الخط؛ يظهر بعد إعادة فتح البرنامج"); } catch (e) { fail(e); } };
    } else if (t === "paths") {
      await loadStatus();
      const s4 = S.status.s4 || {}, s3 = S.status.s3 || {};
      const box = (k, name, help, s) => `<fieldset><legend>${ic(k, 16)} ${name}</legend><p class="muted mini" style="margin:0 0 6px">${help}</p>
        <div class="field"><input type="text" id="p${k}" style="flex:1;direction:ltr;text-align:left" value="${esc(s.path || "")}"><button class="b" data-pick="${k}">${ic("folder")} اختيار المجلد…</button><button class="b" data-set="${k}">حفظ</button><button class="b pri" data-check="${k}">فحص</button></div>
        <div class="${s.ok ? "ok" : "err"}">${s.ok ? "✓ متصلة: " + s.books + " كتابًا — " + esc(s.root) : esc(s.err || "")}</div><div id="rep${k}"></div></fieldset>`;
      ob.innerHTML = box("s4", "قاعدة بيانات الشاملة 4", "اختر مجلد الشاملة 4 (مثل D:\\shamela4) أو مجلد database داخله. يقرأ البرنامج منه فقط ولا يكتب فيه شيئًا، فتبقى الشاملة 4 تعمل وتحدّث كتبها كعادتها.", s4)
        + box("s3", "مكتبة شاملة 3.65 أخرى", "اختر مجلد الشاملة 3.65 الذي فيه Books وFiles. تظهر كتبها في غرفة التحكم فتقرؤها أو تستوردها، ولا يُغيَّر فيها شيء.", s3)
        + `<fieldset><legend>${ic("export", 16)} مجلد الكتب المصدَّرة</legend><div class="field"><input type="text" readonly style="flex:1;direction:ltr;text-align:left" value="${esc(S.status.out || "")}"><button class="b" id="outpick">${ic("folder")} تغيير…</button><button class="b" id="outopen">فتح</button></div></fieldset>`;
      $$("[data-pick]", ob).forEach(b => b.onclick = async () => { try { S.status = await api("sh/path/pick", { kind: b.dataset.pick }); st.show("paths"); } catch (e) { fail(e); } });
      $$("[data-set]", ob).forEach(b => b.onclick = async () => { try { S.status = await api("sh/path/set", { kind: b.dataset.set, path: $("#p" + b.dataset.set, ob).value }); st.show("paths"); } catch (e) { fail(e); } });
      $$("[data-check]", ob).forEach(b => b.onclick = async () => {
        const k = b.dataset.check, rep = $("#rep" + k, ob);
        rep.innerHTML = `<span class="muted">… جارٍ الفحص</span>`;
        try {
          const r = await api("sh/check?" + qs({ src: k }));
          const s = r.sample;
          rep.innerHTML = r.ok ? `<div class="ok">✓ ${r.books} كتابًا في ${r.cats} قسمًا.${s ? ` قرأت «${esc(s.title)}»: ${s.pages} صفحة (${s.withText} فيها نص) و${s.toc} عنوانًا في ${s.ms} م.ث.` : ""}</div>${s && s.first ? `<div class="card" style="font-size:16px;max-height:120px">${esc(s.first)}</div>` : ""}<details><summary class="mini">تفاصيل الفحص (أرسل صورتها إن ظهر خلل)</summary><pre class="rep">${esc(JSON.stringify(r, null, 1))}</pre></details>`
            : `<div class="err">${esc(r.err)}</div>`;
        } catch (e) { rep.innerHTML = `<div class="err">${esc(e.message)}</div>`; }
      });
      $("#outpick", ob).onclick = async () => { try { const r = await api("sh/outdir/pick", {}); S.status.out = r.path; st.show("paths"); } catch (e) { fail(e); } };
      $("#outopen", ob).onclick = () => api("reveal", { path: S.status.out }).catch(fail);
    } else {
      ob.innerHTML = `<fieldset><legend>الأشرطة</legend><div class="field"><label><input type="checkbox" id="ub2" ${pref("sh_bar2", true) ? "checked" : ""}> إظهار الشريط الإضافي (المكتبات، الاستيراد والبحث الخارجي)</label></div>
        <div class="field"><label>حجم أيقونات الشريط</label><input type="range" id="uico" min="20" max="40" value="${pref("sh_ico", 26)}"><span id="uicov">${pref("sh_ico", 26)}</span></div></fieldset>
        <fieldset><legend>العرض</legend><div class="field"><label><input type="checkbox" id="utree" ${pref("sh_tree", true) ? "checked" : ""}> إظهار شجرة العناوين في شاشة العرض</label></div></fieldset>`;
      $("#ub2", ob).onchange = e => { setPref("sh_bar2", e.target.checked); applyLook(); Menu.build(); };
      $("#uico", ob).oninput = e => { setPref("sh_ico", +e.target.value); $("#uicov", ob).textContent = e.target.value; applyLook(); };
      $("#utree", ob).onchange = e => { setPref("sh_tree", e.target.checked); WM.wins.forEach(x => x.reader && x.reader.root.classList.toggle("notree", !e.target.checked)); };
    }
  };
  $$(".tabs .tab", w.body).forEach(x => x.onclick = () => st.show(x.dataset.t));
}
function pickBackground() {
  const i = el(`<input type="file" accept="image/*">`);
  i.onchange = () => {
    const f = i.files[0]; if (!f) return;
    const img = new Image(), url = URL.createObjectURL(f);
    img.onload = () => { // تصغير معقول حتى تُحفظ في الإعدادات
      const k = Math.min(1, 1920 / Math.max(img.width, img.height)), c = document.createElement("canvas");
      c.width = Math.round(img.width * k); c.height = Math.round(img.height * k);
      c.getContext("2d").drawImage(img, 0, 0, c.width, c.height);
      setPref("sh_bgimg", c.toDataURL("image/jpeg", .85)); applyLook(); URL.revokeObjectURL(url);
    };
    img.src = url;
  };
  i.click();
}

// ------------------------------------------------------------------ الاستيراد
function openImport() {
  WM.open("import", { title: "استيراد ملفات", icon: "import", w: 720, h: 520, center: true, build: async w => {
    const cats = await api("cats").catch(() => []);
    w.body.innerHTML = `<div class="pad">
      <fieldset><legend>الصيغ</legend><div>كتب الشاملة القديمة <b>bok</b> (3.65 وما قبلها، ومعها الأرشيف mdb)، و<b>EPUB</b> (ومنه ما تصدّره الشاملة 4)، و<b>Word</b> (docx)، و<b>HTML</b>، و<b>TXT</b>، والمضغوطة <b>zip</b> و<b>rar</b>. يُحفظ الفهرس إن وُجد، ويُصنع إن لم يوجد.</div></fieldset>
      <fieldset><legend>القسم</legend><select id="icat" style="min-width:300px"><option value="-1">بانتظار التصنيف</option>${cats.filter(c => !c.pending).map(c => `<option value="${c.id}">${esc(c.name)}</option>`).join("")}</select></fieldset>
      <div class="btnrow"><button class="b pri" data-f="0">${ic("import")} اختيار ملفات…</button><button class="b" data-f="1">${ic("folder")} اختيار مجلد كامل…</button></div>
      <fieldset><legend>من المكتبات المنصّبة على الحاسوب</legend><div class="btnrow"><button class="b" id="i4">${ic("s4")} من الشاملة 4</button><button class="b" id="i3">${ic("s3")} من الشاملة 3.65</button><button class="b" id="ix">${ic("globe")} الاستيراد الخارجي من المواقع</button></div><div class="muted mini">في غرفة التحكم: حدّد الكتب (أو قسمًا كاملًا بـ«الكل») ثم «استيراد إلى مكتبتي».</div></fieldset>
      <div id="ijobs"></div></div>`;
    $$("[data-f]", w.body).forEach(b => b.onclick = async () => {
      try { const r = await api("import/pick", { folder: b.dataset.f === "1", cat: +$("#icat", w.body).value }); if (r.job >= 0) watchJob(r.job, "استيراد"); } catch (e) { fail(e); }
    });
    $("#i4", w.body).onclick = () => openCtr("s4"); $("#i3", w.body).onclick = () => openCtr("s3"); $("#ix", w.body).onclick = openXImport;
  } });
}
function watchJob(id, label) {
  if (id == null || id < 0) return;
  S.jobs.add(id); toast(label + ": بدأ");
  if (!S.jobTimer) S.jobTimer = setInterval(pollJobs, 1500);
}
async function pollJobs() {
  let l; try { l = await api("jobs"); } catch (e) { return; }
  const mine = l.filter(j => S.jobs.has(j.id));
  const run = mine.filter(j => j.running);
  $("#stjob").textContent = run.length ? "⏳ " + run[0].title + " — " + run[0].status : "";
  mine.filter(j => !j.running).forEach(j => {
    S.jobs.delete(j.id);
    const ok = j.items.filter(i => !i.error).length, bad = j.items.filter(i => i.error);
    toast(`${j.title}: انتهى — ${ok} بنجاح${bad.length ? "، و" + bad.length + " تعذر" : ""}`, 5000);
    if (bad.length) modal("ما تعذر استيراده", bad.map(b => `<div><b>${esc(b.file)}</b>: <span class="err">${esc(b.error)}</span></div>`).join(""));
    const c = WM.wins.get("ctr"); if (c && c.ctr && c.ctr.src === "own") c.ctr.loadCats();
  });
  if (!S.jobs.size) { clearInterval(S.jobTimer); S.jobTimer = null; $("#stjob").textContent = ""; }
}

// ------------------------------------------------------------------ التصدير بالخيارات
function openExport(b) {
  if (!b) b = S.active && S.active.book ? Object.assign({}, S.active.book) : null;
  const w = WM.open("export", { title: "تصدير كتب", icon: "export", w: 640, h: 560, center: true, build: w => {
    w.body.innerHTML = `<div class="pad">
      <fieldset><legend>الكتاب</legend><div id="xb" class="muted">افتح كتابًا أو حدّده في غرفة التحكم ثم اضغط «تصدير».</div></fieldset>
      <fieldset><legend>الصيغة</legend>
        ${[["bok", "الشاملة 3.65 (bok) — غير مختوم، ببصمة الشاملة الأصلية"], ["epub", "كتاب إلكتروني EPUB بفهرسه"], ["docx", "Word (docx)"], ["doc", "Word متوافق (doc / HTML)"], ["html", "صفحة HTML"], ["txt", "نص خالص TXT"]].map(([v, n], i) => `<div><label><input type="radio" name="xf" value="${v}" ${i === 0 ? "checked" : ""}> ${n}</label></div>`).join("")}
      </fieldset>
      <fieldset><legend>المحتوى</legend>
        <div><label><input type="checkbox" id="xt" checked> بالتشكيل</label> <span class="muted mini">(أزل العلامة لتصدير النص بلا تشكيل)</span></div>
        <div><label><input type="checkbox" id="xh" checked> بالحواشي</label> <span class="muted mini">(أزلها لتصدير المتن وحده)</span></div>
        <div><label><input type="checkbox" id="xc" checked> مع الفهرس (العناوين)</label></div>
      </fieldset>
      <fieldset><legend>مجلد الحفظ</legend><div class="field"><input type="text" id="xo" readonly style="flex:1;direction:ltr;text-align:left"><button class="b" id="xop">${ic("folder")} تغيير…</button></div></fieldset>
      <div class="btnrow"><button class="b pri" id="xgo">${ic("export")} تصدير</button><span id="xr"></span></div></div>`;
    $("#xo", w.body).value = S.status.out || "";
    $("#xop", w.body).onclick = async () => { try { const r = await api("sh/outdir/pick", {}); S.status.out = r.path; $("#xo", w.body).value = r.path; } catch (e) { fail(e); } };
    $("#xgo", w.body).onclick = async () => {
      const x = w.xbook; if (!x) return toast("لا كتاب محدد");
      const xr = $("#xr", w.body); xr.innerHTML = `<span class="muted">… جارٍ التصدير</span>`;
      try {
        const r = await api("sh/export", { src: x.src, ids: x.ids || [x.id], fmt: $("input[name=xf]:checked", w.body).value, tash: $("#xt", w.body).checked, foot: $("#xh", w.body).checked, toc: $("#xc", w.body).checked });
        xr.innerHTML = `<span class="ok">✓ ${r.files.length} ملف</span> <button class="b" id="xopen">${ic("folder")} فتح المجلد</button>`;
        $("#xopen", w.body).onclick = () => api("reveal", { path: r.files[0] ? r.files[0].path : r.dir }).catch(fail);
      } catch (e) { xr.innerHTML = `<span class="err">${esc(e.message)}</span>`; }
    };
  } });
  if (b) { w.xbook = b; $("#xb", w.body).innerHTML = `<b>${esc(b.title || "")}</b> — ${SRC_NAME[b.src] || ""}${b.ids && b.ids.length > 1 ? ` (${b.ids.length} كتب)` : ""}`; }
  loadStatus().then(() => { const o = $("#xo", w.body); if (o) o.value = S.status.out || ""; });
}

// ------------------------------------------------------------------ الحافظات (النسخ التراكمي)
const Clip = {
  async load() { try { S.clip = await api("sh/clip"); } catch (e) { } if (!S.clip.lists || !S.clip.lists.length) S.clip = { lists: [{ id: 1, name: "الحافظة العامة", items: [] }], cur: 1 }; },
  save() { api("sh/clip/save", S.clip).catch(fail); const w = WM.wins.get("clip"); if (w && w.draw) w.draw(); },
  cur() { return S.clip.lists.find(l => l.id === S.clip.cur) || S.clip.lists[0]; },
  add(it) { it.at = Date.now(); this.cur().items.push(it); this.save(); },
};
function openClip() {
  WM.open("clip", { title: "الحافظات", icon: "clip", w: 980, h: 600, center: true, build: w => {
    w.body.innerHTML = `<div class="srcsel"><label><input type="checkbox" id="ccum"> النسخ التراكمي: كل ما يُنسخ من شاشات العرض يُضاف إلى الحافظة الحالية</label><span class="grow"></span><button class="b" data-a="copyall">${ic("copy")} نسخ الحافظة كلها</button><button class="b" data-a="txt">${ic("export")} حفظها ملفًا نصيًّا</button></div>
      <div class="clip"><div class="pane"><div class="ph">الحافظات<span class="sp"></span><button class="b ic" data-a="new" title="حافظة جديدة">${ic("plus")}</button><button class="b ic" data-a="ren" title="إعادة تسمية">${ic("edit")}</button><button class="b ic" data-a="del" title="حذف الحافظة">${ic("trash")}</button></div><div class="list" id="cl"></div></div>
      <div class="pane"><div class="ph" id="ch">—</div><div class="list" id="ci"></div></div></div>`;
    const B = w.body;
    $("#ccum", B).checked = !!pref("sh_cum", false);
    $("#ccum", B).onchange = e => { setPref("sh_cum", e.target.checked); syncToggles(); };
    w.draw = () => {
      const cl = $("#cl", B); cl.innerHTML = "";
      S.clip.lists.forEach(l => { const r = el(`<div class="row${l.id === S.clip.cur ? " sel" : ""}"><span>${esc(l.name)}</span><span class="n">${l.items.length}</span></div>`); r.onclick = () => { S.clip.cur = l.id; Clip.save(); }; cl.appendChild(r); });
      const c = Clip.cur(); $("#ch", B).textContent = `${c.name} — ${c.items.length} مقتبسًا (الفهرس بترتيب النسخ)`;
      const ci = $("#ci", B); ci.innerHTML = "";
      c.items.forEach((it, i) => {
        const x = el(`<div class="citem"><div class="src"><b>${i + 1}.</b><span>${esc(it.ref || it.title || "")}</span><span class="sp"></span>
          <button class="b ic" data-x="open" title="فتح في موضعه">${ic("display")}</button><button class="b ic" data-x="copy" title="نسخ">${ic("copy")}</button><button class="b ic" data-x="up" title="أعلى">${ic("up")}</button><button class="b ic" data-x="down" title="أسفل">${ic("down")}</button><button class="b ic" data-x="del" title="حذف">${ic("trash")}</button></div>${esc(it.text)}</div>`);
        x.querySelectorAll("[data-x]").forEach(b => b.onclick = () => {
          const a = b.dataset.x;
          if (a === "open" && it.book != null) openReader(it.src || "own", it.book, it.pno || 0);
          else if (a === "copy") navigator.clipboard.writeText(it.text + (it.ref ? "\n" + it.ref : "")).then(() => toast("نُسخ"));
          else if (a === "del") { c.items.splice(i, 1); Clip.save(); }
          else if (a === "up" && i > 0) { [c.items[i - 1], c.items[i]] = [c.items[i], c.items[i - 1]]; Clip.save(); }
          else if (a === "down" && i < c.items.length - 1) { [c.items[i + 1], c.items[i]] = [c.items[i], c.items[i + 1]]; Clip.save(); }
        });
        ci.appendChild(x);
      });
      if (!c.items.length) ci.innerHTML = `<div class="pad muted">الحافظة فارغة. ظلّل نصًّا في شاشة العرض ثم اضغط زر الحافظة أو «إضافة إلى الحافظة الحالية» من القائمة بالزر الأيمن، أو شغّل النسخ التراكمي.</div>`;
    };
    const asText = () => Clip.cur().items.map((it, i) => `${i + 1}. ${it.text}${it.ref ? "\n" + it.ref : ""}`).join("\n\n");
    B.addEventListener("click", async e => {
      const b = e.target.closest("button[data-a]"); if (!b) return;
      const a = b.dataset.a;
      if (a === "new") { const n = await ask("حافظة جديدة", "اسم الحافظة"); if (n) { const id = Math.max(0, ...S.clip.lists.map(l => l.id)) + 1; S.clip.lists.push({ id, name: n, items: [] }); S.clip.cur = id; Clip.save(); } }
      else if (a === "ren") { const c = Clip.cur(); const n = await ask("إعادة تسمية الحافظة", "الاسم", c.name); if (n) { c.name = n; Clip.save(); } }
      else if (a === "del") { if (S.clip.lists.length < 2) return toast("تبقى حافظة واحدة على الأقل"); if (await modal("حذف الحافظة", "تُحذف الحافظة وما فيها. أتتابع؟", [["حذف", true, 1], ["إلغاء", null]])) { S.clip.lists = S.clip.lists.filter(l => l !== Clip.cur()); S.clip.cur = S.clip.lists[0].id; Clip.save(); } }
      else if (a === "copyall") navigator.clipboard.writeText(asText()).then(() => toast("نُسخت الحافظة كلها"));
      else if (a === "txt") { const blob = new Blob(["\ufeff" + asText()], { type: "text/plain;charset=utf-8" }); const u = URL.createObjectURL(blob); const x = el(`<a download="${esc(Clip.cur().name)}.txt" href="${u}"></a>`); document.body.appendChild(x); x.click(); x.remove(); }
    });
    w.draw();
  } });
}

// ------------------------------------------------------------------ الاستيراد والبحث الخارجيان (الصفحات نفسها التي نجحت في «مكتبتي الشاملة»)
function openXImport() { WM.open("ximport", { title: "الاستيراد الخارجي — مصادر الكتب", icon: "globe", max: true, build: w => { w.body.innerHTML = `<iframe class="ext" src="/index.html?embed=1#sources"></iframe>`; } }); }
function openXSearch() { WM.open("xsearch", { title: "البحث الخارجي", icon: "xsearch", max: true, build: w => { w.body.innerHTML = `<iframe class="ext" src="/index.html?embed=1#xsearch"></iframe>`; } }); }

// ------------------------------------------------------------------ مساعدة
function about() { modal("عن البرنامج", `<div style="text-align:center"><div style="font-family:Amiri;font-size:34px;color:#5C3A0E;font-weight:bold">المكتبة الشاملة المتجددة</div><div class="muted">الإصدار ${esc(S.ver || "")}</div><p>واجهة الشاملة 3.65 وطريقتها، بتقنية حديثة من الداخل.<br>مكتبة البرنامج مستقلة عن «مكتبتي الشاملة»، وتقرأ الشاملة 4 ومكتبات الشاملة 3.65 المنصّبة على الحاسوب قراءةً فقط.</p></div>`, [["إغلاق", null]], 520); }
function keysHelp() { modal("اختصارات لوحة المفاتيح", `<table style="border-collapse:collapse;width:100%">${[["Ctrl+O", "غرفة التحكم (اختيار كتاب)"], ["F3", "شاشة البحث"], ["Ctrl+F", "بحث في الكتاب الحالي"], ["←  أو  PageDown", "الصفحة التالية"], ["→  أو  PageUp", "الصفحة السابقة"], ["Ctrl+Home / Ctrl+End", "أول الكتاب / آخره"], ["Esc", "إغلاق النافذة المنبثقة"]].map(([k, v]) => `<tr><td style="padding:4px 8px;direction:ltr;text-align:left;border-bottom:1px solid #eee"><b>${k}</b></td><td style="padding:4px 8px;border-bottom:1px solid #eee">${v}</td></tr>`).join("")}</table>`); }

// ------------------------------------------------------------------ لوحة المفاتيح والإقلاع
document.addEventListener("keydown", e => {
  if (e.key === "Escape" && $("#modal").classList.contains("on")) { $("#modal").classList.remove("on"); return; }
  if (e.ctrlKey && e.key.toLowerCase() === "o") { e.preventDefault(); openCtr(); return; }
  if (e.key === "F3") { e.preventDefault(); openSearch({}); return; }
  if (e.ctrlKey && e.key.toLowerCase() === "f") { e.preventDefault(); needBook(b => openSearch({ book: b })); return; }
  const f = WM.front; if (f && f.onKey) f.onKey(e);
});
setInterval(() => fetch("/api/ping").catch(() => { }), 10000);

(async function boot() {
  try { S.prefs = await api("prefs"); } catch (e) { }
  applyLook(); Menu.build(); buildToolbar(); setActive(null);
  try { const p = await api("ping"); S.ver = p.v; $("#stver").textContent = "الإصدار " + p.v; } catch (e) { }
  await loadStatus();
  await Clip.load();
  status("جاهز — افتح غرفة التحكم لاختيار كتاب");
  const h = decodeURIComponent(location.hash.slice(1));
  if (h === "ctr") openCtr(); else if (h === "search") openSearch({}); else if (h === "options") openOptions(); else if (h === "clip") openClip();
  else if (h.startsWith("book:")) { const [, src, id, p] = h.split(":"); openReader(src, +id, +p || 0); }
  else if (h === "ctr4") openCtr("s4");
})();
