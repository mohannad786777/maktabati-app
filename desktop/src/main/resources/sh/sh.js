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
  com: `<rect x="3" y="4" width="18" height="13" rx="2" fill="${L}" stroke="${B}" stroke-width="1.3"/><path d="M8 17v4l4-4" fill="${L}" stroke="${B}" stroke-width="1.3"/><path d="M7 9h10M7 12h7" stroke="${B}"/>`,
  bkmrk: `<path d="M6 2.5h12v19l-6-4.5-6 4.5z" fill="${RD}" stroke="#7A1F14" stroke-width="1.2"/>`,
  sharh: `<rect x="3" y="3" width="8" height="18" fill="${L}" stroke="${B}"/><rect x="13" y="3" width="8" height="18" fill="${G}" stroke="${B}"/><path d="M11 12h2" stroke="${BL}" stroke-width="2"/>`,
  takreej: `<path d="M5 3h10l4 4v14H5z" fill="#fff" stroke="${B}" stroke-width="1.3"/><path d="M8 9h8M8 12h8M8 15h5" stroke="${GR}" stroke-width="1.4"/>`,
  tragim: `<circle cx="9" cy="8" r="3.5" fill="${G}" stroke="${B}"/><path d="M3 20c0-3.5 2.7-6 6-6s6 2.5 6 6" fill="${L}" stroke="${B}"/><circle cx="17.5" cy="15.5" r="3" fill="#DCEBFF" stroke="${BL}" stroke-width="1.5"/><path d="M19.6 17.6l2.4 2.4" stroke="${BL}" stroke-width="2"/>`,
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
      ["selbk", "اختيار كتاب", openSelBk, "F10"],
      ["display", "عرض كتاب (عرض كامل)", () => needBook(b => openReader(b.src, b.id, b.pno, { full: true })), "Ctrl+D"],
      ["edit", "تحرير كتاب", () => needBook(openEditorFor), "Ctrl+E"],
      ["card", "بطاقة الكتاب", () => needBook(showCard)],
      ["bkmrk", "علامات مرجعية", openMarks],
      "-",
      ["x", "خروج", () => window.close(), "Alt+F4"],
    ]],
    ["بحث", [
      ["quran", "في القرآن الكريم", null],
      ["searchbook", "في الكتاب الحالي", () => needBook(b => openSearch({ book: b })), "Ctrl+F"],
      ["search", "في النصوص", () => openSearch({ field: "text" }), "F3"],
      ["tree", "في العناوين", () => openSearch({ field: "titles" })],
      ["com", "في التعليقات", null],
      ["author", "في بيانات الكتب والمؤلفين", () => openCtr()],
      "-",
      ["saved", "عرض نتائج بحث محفوظة", openSaved, "Ctrl+L"],
      ["last", "عرض نتائج آخر بحث", openLastResults],
      ["xsearch", "البحث الخارجي (المواقع والمكتبات)", openXSearch],
    ]],
    ["شاشات", [
      ["quran", "القرآن الكريم وتفسيره", null, "Ctrl+Q"],
      ["sharh", "شرح متون", null],
      ["takreej", "تخريج", null],
      ["author", "شاشة المؤلفين", null],
      ["ctr", "غرفة التحكم", () => openCtr(), "F2"],
      "-",
      ["import", "استيراد ملفات", openImport, "Ctrl+I"],
      ["export", "تصدير كتب", () => openExport(), "Ctrl+R"],
      ["options", "خيارات البرنامج", () => openOptions(), "Ctrl+O"],
    ]],
    ["مذكرات", [
      ["clip", "النسخ التراكمي", toggleCum, null, () => pref("sh_cum", false)],
      ["clip", "شاشة الحافظة الخاصة", openClip],
      ["bkmrk", "العلامات المرجعية", openMarks],
    ]],
    ["خدمات", [
      ["tree", "حذف التشكيل من شجرة عناوين الكتاب الحالي", () => needBook(stripTocTash)],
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
      ["s4", "كتب الشاملة 4", () => openSelBk("s4")],
      ["s3", "كتب الشاملة 3.65", () => openSelBk("s3")],
      ["ctr", "الشاملة 4 في غرفة التحكم", () => openCtr("s4")],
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
      ["info", "اختصارات لوحة المفاتيح", keysHelp, "F1"],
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

// شريط الأزرار بترتيب الشاملة 3.65 (من اليمين): اختيار كتاب، عرض كامل، الشجرة، التعليق، البحث في الصفحة، البحث في القرآن/الكتاب الحالي، البحث العام،
// آخر بحث، النتائج المحفوظة، التنقل، القرآن، الشروح، التخريج، التراجم، الاستيراد، التحرير، غرفة التحكم، المؤلفون، النسخ بالمصدر، العلامات، التصدير، البطاقة، الخيارات
function buildToolbar() {
  const T = [
    ["selbk", "اختيار كتاب (F10)", openSelBk],
    ["display", "عرض الكتاب الحالي عرضًا كاملًا في شاشة مستقلة (Ctrl+D)", () => needBook(b => openReader(b.src, b.id, b.pno, { full: true })), 1],
    ["tree", "عرض / إخفاء شجرة العناوين", toggleTree, 1],
    ["com", "عرض / إخفاء التعليق", toggleCom, 1],
    "|", "pagebox", "|",
    ["searchbook", "بحث في الكتاب الحالي (Ctrl+F)", () => S.active && S.active.book ? openSearch({ book: Object.assign({}, S.active.book) }) : toast("القرآن الكريم: " + SOON)],
    ["search", "شاشة البحث العامة (F3)", () => openSearch(S.active && S.active.book ? { suggest: S.active.book } : {})],
    ["last", "عرض نتائج آخر بحث", openLastResults],
    ["saved", "نتائج البحث المحفوظة (Ctrl+L)", openSaved],
    "|",
    ["next", "الصفحة التالية (F5)", () => readerCmd("next"), 1],
    ["prev", "الصفحة السابقة (F6)", () => readerCmd("prev"), 1],
    ["first", "أول الكتاب", () => readerCmd("first"), 1],
    ["lastp", "آخر الكتاب", () => readerCmd("last"), 1],
    "|",
    ["quran", "القرآن الكريم وتفسيره (" + SOON + ")", null],
    ["sharh", "الشروح (" + SOON + ")", null],
    ["takreej", "التخريج (" + SOON + ")", null],
    ["tragim", "البحث في التراجم (" + SOON + ")", null],
    "|",
    ["import", "استيراد ملفات (Ctrl+I)", openImport],
    ["edit", "تحرير الكتاب الحالي (Ctrl+E)", () => needBook(openEditorFor), 1],
    ["ctr", "غرفة التحكم (F2)", () => openCtr()],
    ["author", "شاشة المؤلفين (" + SOON + ")", null],
    ["copy", "نسخ النص المحدد مع اسم الكتاب والجزء والصفحة (وإن لم يحدَّد شيء نُسخت الصفحة كلها)", copyWithRef, 1],
    ["bkmrk", "العلامات المرجعية: سجّل الموضع الحالي", () => needBook(addMark), 1],
    ["export", "تصدير الكتاب الحالي أو المحدد في غرفة التحكم (Ctrl+R)", () => openExport()],
    ["card", "بطاقة الكتاب", () => needBook(showCard), 1],
    "|",
    ["options", "خيارات البرنامج (Ctrl+O)", () => openOptions()],
  ];
  const tb = $("#toolbar"); tb.innerHTML = "";
  T.forEach(t => {
    if (t === "|") return tb.appendChild(el(`<span class="tsep"></span>`));
    if (t === "pagebox") {
      const b = el(`<span class="tbox"><input type="search" id="pgq" placeholder="بحث في الصفحة الحالية"><button class="tb" title="بحث في نصوص الشاشة الحالية وتلوين النتائج">${ic("searchbook")}</button></span>`);
      const go = () => { const r = activeReader(); if (r) r.mark($("#pgq").value); else if (WM.front && WM.front.ctr) WM.front.ctr.markCard($("#pgq").value); };
      $("button", b).onclick = go; $("input", b).onkeydown = e => { if (e.key === "Enter") go(); };
      return tb.appendChild(b);
    }
    const [icon, tip, fn, need] = t;
    const b = el(`<button class="tb${fn ? "" : " dis"}" title="${esc(tip)}" ${need ? "data-need=1" : ""}>${ic(icon)}</button>`);
    if (fn) b.onclick = fn;
    if (icon === "card") { b.onmouseenter = () => cardTip(b); b.onmouseleave = () => { const t = $("#cardtip"); if (t) t.remove(); }; }
    tb.appendChild(b);
  });
  // الشريط الإضافي: المكتبات، والاستيراد والبحث الخارجيان، والنسخ التراكمي
  const t2 = $("#toolbar2"); t2.innerHTML = "";
  [["own", "مكتبتي", () => openSelBk("own")], ["s4", "الشاملة 4", () => openSelBk("s4")], ["s3", "الشاملة 3.65", () => openSelBk("s3")], "|",
    ["globe", "الاستيراد الخارجي", openXImport], ["xsearch", "البحث الخارجي", openXSearch], "|",
    ["clip", "النسخ التراكمي", toggleCum, "cum"], ["clip", "الحافظة", openClip], ["tash", "إخفاء التشكيل", toggleTash, "tash"]].forEach(t => {
    if (t === "|") return t2.appendChild(el(`<span class="tsep"></span>`));
    const [icon, label, fn, id] = t;
    const b = el(`<button class="tl" ${id ? `id="t2${id}"` : ""}>${ic(icon)}<span>${label}</span></button>`);
    b.onclick = fn; t2.appendChild(b);
  });
  syncToggles();
}
// تلميح البطاقة عند الإشارة إلى زرها
async function cardTip(btn) {
  const w = S.active; if (!w || !w.book) return;
  try {
    const bk = await Src.book(w.book.src, w.book.id);
    const old = $("#cardtip"); if (old) old.remove();
    const r = btn.getBoundingClientRect();
    const t = el(`<div id="cardtip" class="card" style="position:fixed;z-index:9600;max-width:460px;max-height:320px;overflow:hidden;font-size:16px;border:1px solid #8E8A7C;box-shadow:2px 3px 8px rgba(0,0,0,.25)">${esc(`الكتاب: ${bk.title}\nالمؤلف: ${bk.author || "—"}\n${bk.info || ""}`).slice(0, 900)}</div>`);
    document.body.appendChild(t);
    t.style.top = (r.bottom + 4) + "px"; t.style.left = Math.max(4, Math.min(innerWidth - t.offsetWidth - 4, r.left - t.offsetWidth / 2)) + "px";
  } catch (e) { }
}
function toggleCom() { setPref("sh_com", !pref("sh_com", false)); WM.wins.forEach(w => w.reader && w.reader.showCom()); }
async function copyWithRef() {
  const r = activeReader(); if (!r) return toast("لا يوجد كتاب نشط");
  let t = String(getSelection()).trim();
  if (!t && r.page) t = (r.page.body || "") + (r.page.foot ? "\n__________\n" + r.page.foot : "");
  await navigator.clipboard.writeText(t + "\n" + r.ref());
  toast("نُسخ مع اسم الكتاب والجزء والصفحة");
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
    const hideBox = `<div class="btnrow" style="background:#F6F1E2;border:1px solid #D8CFB6;margin-bottom:6px;font-family:var(--uifont);font-size:12.5px"><b>إخفاء من:</b><label><input type="checkbox" data-h="search" ${hidden("search", st.src, bk.id) ? "checked" : ""}> البحث</label><label><input type="checkbox" data-h="sel" ${hidden("sel", st.src, bk.id) ? "checked" : ""}> الاختيار</label></div>`;
    if (st.tab === "card" && st.src === "own") { // البطاقة تُعدَّل وتُحفظ كما في الشاملة
      c.innerHTML = hideBox + `<div style="font-family:var(--uifont);font-size:13px"><div class="field"><label style="min-width:60px">الكتاب</label><input type="text" id="ct" style="flex:1" value="${esc(bk.title)}"></div><div class="field"><label style="min-width:60px">المؤلف</label><input type="text" id="ca" style="flex:1" value="${esc(bk.author || "")}"></div></div>
        <textarea id="ci" style="width:100%;min-height:220px;font-family:var(--tfont);font-size:18px;line-height:1.7;direction:rtl">${esc(bk.info || "")}</textarea><div class="btnrow"><button class="b pri" id="csv">${ic("check")} حفظ البطاقة</button><span class="muted mini">${bk.pages} صفحة • ${(bk.tocList || []).length} عنوانًا</span></div>`;
      $("#csv", c).onclick = async () => { await api("book/update", { id: bk.id, title: $("#ct", c).value.trim(), author: $("#ca", c).value.trim(), info: $("#ci", c).value, cat: st.cat }); toast("حُفظت البطاقة"); const keep = st.cur; await selectCat(st.cat); st.cur = keep; drawBooks(); };
    } else if (st.tab === "card") {
      c.innerHTML = hideBox + `<b>الكتاب:</b> ${esc(bk.title)}\n<b>المؤلف:</b> ${esc(bk.author || "—")}${bk.death ? " (ت " + esc(bk.death) + ")" : ""}\n<b>القسم:</b> ${esc(bk.catName || "")}\n<b>عدد الصفحات:</b> ${bk.pages}   <b>العناوين:</b> ${(bk.tocList || []).length}\n<b>المكتبة:</b> ${SRC_NAME[st.src]}\n\n${esc(bk.info || "")}`;
    }
    $$("[data-h]", c).forEach(x => x.onchange = () => { const k = "sh_hide_" + x.dataset.h, l = (pref(k, []) || []).filter(v => v !== st.src + ":" + bk.id); if (x.checked) l.push(st.src + ":" + bk.id); setPref(k, l); });
    if (st.tab === "card") return;
    if (st.tab === "toc") {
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
  st.goto = async b => { // غرفة التحكم عند كتاب بعينه
    if (st.src !== (b.src || st.src)) await st.setSrc(b.src);
    const all = await Src.books(st.src, -1); const x = all.find(y => y.id === b.id); if (!x) return;
    await selectCat(x.cat); st.cur = x.id; drawBooks(); showBookCard(x);
    const r = $(`#books .row[data-id="${x.id}"]`, B); if (r) r.scrollIntoView({ block: "center" });
  };
  st.markCard = q => { const c = $("#cardb", B); st.tab === "card" && st.curBook && drawTab().then(() => highlight(c, q.split(/\s+/))); };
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
        <div class="btnrow"><button class="b ic" data-x="comp" title="ضغط الشجرة (المستوى الأول فقط)">${ic("tree")}</button><input type="search" class="tq" placeholder="بحث عن عنوان (يدعم * و|)" style="flex:1;min-width:60px"><button class="b ic" data-x="tfind" title="بحث عن عنوان">${ic("search")}</button></div></div>
      <div class="text"><div class="bhead"></div><div class="pagetext empty">…</div>
        <div class="compane" style="display:none;flex:none;border-top:1px solid var(--line);background:#FFFDF0;padding:4px 6px"><div class="btnrow" style="padding:0 0 3px"><b class="mini">التعليق على هذه الصفحة</b><span class="grow"></span><button class="b ic" data-x="csave" title="حفظ التعليق">${ic("check")}</button><button class="b ic" data-x="cdel" title="حذف تعليقات الصفحة">${ic("x")}</button></div>
          <div class="cnotes mini" style="max-height:80px;overflow:auto"></div><textarea class="cta" rows="2" style="width:100%;font-family:var(--tfont);font-size:16px;direction:rtl" placeholder="اكتب تعليقك هنا"></textarea></div>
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
    $(".tq", w.body).oninput = () => { if (!$(".tq", w.body).value) this.drawTree(); };
    $(".tq", w.body).onkeydown = e => { if (e.key === "Enter") this.findTitle(); };
    $$("[data-x]", w.body).forEach(b => b.onclick = () => this.xcmd(b.dataset.x));
    this.showCom();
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
    rememberOpen(src, { id, title: b.title, author: b.author });
    if (pid != null && b.pids) { const i = b.pids.indexOf(pid); if (i >= 0) pno = i; }
    if (pno == null && b.lastPg) pno = b.lastPg;
    this.go(pno || 0);
  }
  showCom() { const c = $(".compane", this.w.body); if (c) c.style.display = pref("sh_com", false) ? "" : "none"; if (pref("sh_com", false)) this.loadNotes(); }
  async loadNotes() {
    const box = $(".cnotes", this.w.body); if (!box || !pref("sh_com", false)) return;
    if (this.src !== "own") { box.innerHTML = `<span class="muted">التعليقات لكتب «مكتبتي»</span>`; return; }
    try { const l = (await api("notes?" + qs({ book: this.id }))).filter(n => n.pno === this.pno); this.notes = l; box.innerHTML = l.map(n => `<div>• ${esc(n.note)}${n.quote ? ` <span class="muted">«${esc(n.quote.slice(0, 60))}»</span>` : ""}</div>`).join(""); } catch (e) { }
  }
  async xcmd(x) {
    if (x === "comp") { $$(".tkids", this.w.body).forEach(k => k.classList.add("shut")); $$(".tnode .tg", this.w.body).forEach(g => { if (g.textContent) g.textContent = "◂"; }); }
    else if (x === "tfind") this.findTitle();
    else if (x === "csave") {
      if (this.src !== "own") return toast("التعليقات لكتب «مكتبتي»");
      const t = $(".cta", this.w.body).value.trim(); if (!t) return;
      await api("note/add", { book: this.id, pno: this.pno, quote: String(getSelection()).trim().slice(0, 300), note: t });
      $(".cta", this.w.body).value = ""; this.loadNotes(); toast("حُفظ التعليق");
    } else if (x === "cdel") { for (const n of this.notes || []) await api("note/delete", { id: n.id }); this.loadNotes(); }
  }
  findTitle() {
    const q = $(".tq", this.w.body).value.trim(); if (!q) return;
    const toc = (this.book && this.book.tocList) || [];
    let cur = -1; toc.forEach((t, i) => { if (t[0] <= this.pno) cur = i; });
    for (let k = 1; k <= toc.length; k++) { const i = (cur + k) % toc.length; if (wildMatch(q, toc[i][2])) { this.go(toc[i][0]); return; } }
    toast("لا عنوان بهذا");
  }
  drawTree() {
    const l = $(".tlist", this.w.body), toc = (this.book && this.book.tocList) || [];
    $(".tcount", this.w.body).textContent = toc.length ? toc.length + " عنوانًا" : "";
    l.innerHTML = "";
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
    this.loadNotes();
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
function highlight(root, words, cls) {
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
    span.innerHTML = esc(n.nodeValue).replace(re, cls ? `<mark class="${cls}">$1</mark>` : "<mark>$1</mark>");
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
    if (o.suggest) { // الكتاب النشط يُعرض محدَّدًا في قائمة الكتب، لتختاره إن شئت
      const go = () => { const x = st.all.find(b => b.id === o.suggest.id); if (!x) return; st.focusCat = x.cat; drawCats(); drawBooks(); const r = $$("#sbooks .row", B).find(r => r.textContent.trim() === x.title.trim()); if (r) { r.classList.add("sel"); r.scrollIntoView({ block: "center" }); } };
      if (o.suggest.src !== st.src && o.suggest.src !== "s3") st.setSrc(o.suggest.src).then(go); else go();
    }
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
        // الكتب المخفية من البحث (من غرفة التحكم) لا يُبحث فيها
        const hid = (pref("sh_hide_search", []) || []).filter(k => k.startsWith(src + ":"));
        let pickB = st.books.size ? Array.from(st.books) : null;
        if (hid.length) {
          if (!pickB) pickB = st.all.filter(b => (!st.cats.size || st.cats.has(b.cat))).map(b => b.id);
          pickB = pickB.filter(id => !hidden("search", src, id));
        }
        const books = pickB ? pickB.join(",") : "", cats = !books && st.cats.size ? Array.from(st.cats).join(",") : "";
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
// ------------------------------------------------------------------ شاشة اختيار كتاب (F10): نافذة صغيرة على اليمين بثلاثة أنظمة: مجموعات، تصفية، سابق
function openSelBk(src) {
  const d = $("#desk");
  S.selWant = typeof src === "string" ? src : null;
  const w = WM.open("selbk", { title: "اختيار كتاب", icon: "selbk", w: 340, h: d.clientHeight - 16, build: buildSelBk });
  if (!w.reused) Object.assign(w.el.style, { top: "6px", left: (d.clientWidth - 346) + "px" });
  if (typeof src === "string" && w.sel && w.sel.src !== src) w.sel.setSrc(src);
  return w;
}
function hidden(kind, src, id) { return (pref("sh_hide_" + kind, []) || []).indexOf(src + ":" + id) >= 0; }
function buildSelBk(w) {
  const st = { src: "own", mode: pref("sh_selmode", "groups"), cats: [], books: [], open: new Set(), cur: null };
  w.sel = st;
  w.body.innerHTML = `<div class="srcsel" style="padding:3px"><span class="s" data-s="own">مكتبتي</span><span class="s" data-s="s4">الشاملة 4</span><span class="s" data-s="s3">3.65</span></div>
    <div class="btnrow" style="background:#F6F1E2;border-bottom:1px solid #D8CFB6"><label><input type="radio" name="sm" value="groups"> مجموعات</label><label><input type="radio" name="sm" value="filter"> تصفية</label><label><input type="radio" name="sm" value="history"> سابق</label></div>
    <div class="btnrow" id="sb_top"></div>
    <div class="list" id="sb_list" style="background:#fff;border-top:1px solid #CFC6AE"></div>
    <div class="card" id="sb_card" style="display:none;flex:none;max-height:150px;font-size:15px;border-top:1px solid #CFC6AE"></div>
    <div class="btnrow" style="border-top:1px solid #CFC6AE"><button class="b ic" data-a="info" title="عرض / إخفاء البطاقة أسفل الشاشة">${ic("info")}</button><button class="b ic" data-a="card" title="شاشة بطاقة الكتاب">${ic("card")}</button><button class="b ic" data-a="comp" title="ضغط الشجرة (المستوى الأول فقط)">${ic("tree")}</button><input type="search" id="sb_q" placeholder="اسم كتاب" style="flex:1;min-width:60px"><button class="b ic" data-a="find" title="بحث">${ic("search")}</button></div>`;
  const B = w.body, list = $("#sb_list", B);
  st.setSrc = async src => {
    st.src = src;
    $$(".srcsel .s", B).forEach(x => x.classList.toggle("on", x.dataset.s === src));
    if (!Src.ready(src)) { await loadStatus(); if (!Src.ready(src)) { list.innerHTML = `<div class="pad note">${esc((S.status[src] || {}).err || "حدّد المسار من الخيارات")}</div>`; return; } }
    list.innerHTML = `<div class="pad muted">… تحميل</div>`;
    try { st.cats = await Src.cats(src); st.books = (await Src.books(src, -1)).filter(b => !hidden("sel", src, b.id)); } catch (e) { list.innerHTML = `<div class="pad err">${esc(e.message)}</div>`; return; }
    draw();
  };
  const row = b => {
    const r = el(`<div class="row${st.cur === b.id ? " sel" : ""}" title="${esc(b.title + (b.author ? " — " + b.author : ""))}">${ic("selbk", 16)}<span>${esc(b.title)}</span></div>`);
    r.onclick = () => { $$(".row.sel", list).forEach(x => x.classList.remove("sel")); r.classList.add("sel"); st.cur = b.id; st.curB = b; showCardBelow(b); };
    r.ondblclick = () => { rememberOpen(st.src, b); openReader(st.src, b.id, null); };
    r.oncontextmenu = e => { e.preventDefault(); r.onclick(); bookCtx(e, st.src, b); };
    return r;
  };
  const showCardBelow = async b => {
    const c = $("#sb_card", B); if (c.style.display === "none") return;
    try { const bk = await Src.book(st.src, b.id); c.textContent = `القسم: ${bk.catName || ""}\nالكتاب: ${bk.title}\nالمؤلف: ${bk.author || "—"}${bk.death ? " (ت " + bk.death + ")" : ""}\n${bk.info || ""}`; } catch (e) { c.textContent = e.message; }
  };
  const draw = () => {
    $$('input[name=sm]', B).forEach(r => r.checked = r.value === st.mode);
    const top = $("#sb_top", B); list.innerHTML = "";
    if (st.mode === "groups") {
      top.innerHTML = `<input type="search" id="sb_g" placeholder="اسم مجموعة" style="flex:1">`;
      $("#sb_g", B).oninput = e => { const f = normAr(e.target.value); const n = $$(".grp", list).find(x => normAr(x.dataset.n).includes(f)); if (n && f) n.scrollIntoView({ block: "start" }); };
      const by = {}; st.books.forEach(b => (by[b.cat] = by[b.cat] || []).push(b));
      st.cats.forEach(c => {
        const l = by[c.id] || []; if (!l.length && st.src !== "own") return;
        const open = st.open.has(c.id);
        const g = el(`<div class="row grp" data-n="${esc(c.name)}" style="font-weight:bold">${ic("folder", 16)}<span class="tg">${open ? "▾" : "◂"}</span><span>${esc(c.name)}</span><span class="n">${l.length}</span></div>`);
        const kids = el(`<div style="padding-right:18px;${open ? "" : "display:none"}"></div>`);
        g.onclick = () => { const o = kids.style.display === "none"; kids.style.display = o ? "" : "none"; $(".tg", g).textContent = o ? "▾" : "◂"; o ? st.open.add(c.id) : st.open.delete(c.id); if (o && !kids.childElementCount) l.forEach(b => kids.appendChild(row(b))); };
        if (open) l.forEach(b => kids.appendChild(row(b)));
        list.appendChild(g); list.appendChild(kids);
      });
    } else if (st.mode === "filter") {
      const letters = "ا ب ت ث ج ح خ د ذ ر ز س ش ص ض ط ظ ع غ ف ق ك ل م ن ه و ي".split(" ");
      top.innerHTML = `<div style="display:flex;flex-wrap:wrap;gap:2px">${letters.map(l => `<button class="b" style="min-width:24px;padding:1px 4px;min-height:22px" data-l="${l}">${l}</button>`).join("")}</div>`;
      const show = pred => { list.innerHTML = ""; const frag = document.createDocumentFragment(); st.books.filter(pred).sort((a, b) => normAr(a.title).localeCompare(normAr(b.title), "ar")).slice(0, 3000).forEach(b => frag.appendChild(row(b))); list.appendChild(frag); };
      $$("[data-l]", top).forEach(x => x.onclick = () => { const L = normAr(x.dataset.l); show(b => { const t = normAr(b.title).replace(/^ال/, ""); return t.startsWith(L) || normAr(b.title).startsWith(L); }); });
      st.filter = q => show(b => wildMatch(q, b.title));
      if ($("#sb_q", B).value) st.filter($("#sb_q", B).value);
    } else {
      top.innerHTML = `<span class="muted mini">الكتب التي فتحتها سابقًا، الأحدث أولًا</span>`;
      (pref("sh_hist", []) || []).filter(h => h.src === st.src).forEach(h => list.appendChild(row({ id: h.id, title: h.title, author: h.author })));
    }
  };
  $$(".srcsel .s", B).forEach(x => x.onclick = () => st.setSrc(x.dataset.s));
  $$('input[name=sm]', B).forEach(r => r.onchange = () => { st.mode = r.value; setPref("sh_selmode", st.mode); draw(); });
  const find = () => {
    const q = $("#sb_q", B).value.trim(); if (!q) return;
    if (st.mode !== "filter") { st.mode = "filter"; draw(); }
    st.filter(q);
  };
  $("#sb_q", B).onkeydown = e => { if (e.key === "Enter") find(); };
  $("#sb_q", B).oninput = () => { if (st.mode === "filter" && st.filter) st.filter($("#sb_q", B).value); };
  B.addEventListener("click", e => {
    const b = e.target.closest("button[data-a]"); if (!b) return;
    if (b.dataset.a === "info") { const c = $("#sb_card", B); c.style.display = c.style.display === "none" ? "" : "none"; if (st.curB) showCardBelow(st.curB); }
    else if (b.dataset.a === "card" && st.cur != null) showCard({ src: st.src, id: st.cur });
    else if (b.dataset.a === "comp") { st.open.clear(); if (st.mode === "groups") draw(); }
    else if (b.dataset.a === "find") find();
  });
  st.setSrc(typeof S.selWant === "string" ? S.selWant : "own");
}
// الحروف العامة كما في الشاملة: * أي عدد، ؟ حرف، # رقم، و| لبداية الاسم أو نهايته؛ مع تجاهل الهمزات
function wildMatch(q, title) {
  const t = normAr(title), s = normAr(q);
  if (!/[*?؟#|]/.test(s)) return t.includes(s);
  let re = s.replace(/[.+^${}()[\]\\]/g, "\\$&").replace(/\*/g, ".*").replace(/[?؟]/g, ".").replace(/#/g, "\\d");
  if (re.startsWith("|")) re = "^" + re.slice(1); if (re.endsWith("|")) re = re.slice(0, -1) + "$";
  try { return new RegExp(re).test(t); } catch (e) { return t.includes(s); }
}
function rememberOpen(src, b) {
  const h = (pref("sh_hist", []) || []).filter(x => !(x.src === src && x.id === b.id));
  h.unshift({ src, id: b.id, title: b.title, author: b.author || "" });
  setPref("sh_hist", h.slice(0, pref("sh_histmax", 60)));
}
function bookCtx(e, src, b) {
  ctxMenu(e, [["عرض الكتاب", () => { rememberOpen(src, b); openReader(src, b.id, null); }], ["عرض كامل في شاشة مستقلة", () => openReader(src, b.id, null, { full: true })],
    ["تحرير الكتاب", () => openEditorFor({ src, id: b.id, title: b.title })], ["غرفة التحكم عند هذا الكتاب", () => { const w = openCtr(src); if (w.ctr && w.ctr.goto) w.ctr.goto(b); }],
    ["البحث في هذا الكتاب", () => openSearch({ book: { src, id: b.id, title: b.title } })], ["تصدير الكتاب…", () => openExport({ src, id: b.id, title: b.title })],
    ["بطاقة الكتاب", () => showCard({ src, id: b.id })], ["استيراد إلى مكتبتي", src === "own" ? null : async () => { const c = await chooseCat(`استيراد «${b.title}» إلى مكتبتي.`); if (c !== null) watchJob((await api("sh/import", { src, ids: [b.id], cat: c })).job, "استيراد"); }],
    ["نسخ اسم الكتاب", () => navigator.clipboard.writeText(b.title).then(() => toast("نُسخ"))]].filter(x => x[1]));
}
// النقر على سطح البرنامج يفتح «اختيار كتاب» (يمكن إيقافه من الخيارات)
function deskClick(e) { if (e.target.id === "desk" || e.target.closest("#deskTitle")) { if (pref("sh_deskclick", true)) openSelBk(); } }

// ------------------------------------------------------------------ نتائج البحث (بهيئة الشاشة الأصلية): النص أعلى، والجدول أسفل
function openLastResults() { if (!S.lastRes) return toast("لم تبحث بعد في هذه الجلسة"); openResults(S.lastRes); }
function flatHits(r) { const l = []; (r.groups || []).forEach(g => g.hits.forEach(h => l.push({ g, h }))); return l; }
function openResults(r) {
  const w = WM.open("results", { title: "نتائج البحث", icon: "last", max: true, build: w => {
    w.body.innerHTML = `<div class="pagetext rprev" style="flex:1.1;border:1px solid #A49C84;margin:3px 3px 0;min-height:120px"></div>
      <div class="navbar"><b class="rbk" style="min-width:160px"></b><span class="grow"></span><span class="lbl">ج</span><input type="text" class="rp" style="width:48px" readonly><span class="lbl">ص</span><input type="text" class="rg" style="width:56px" readonly>
        <button class="b" data-a="open">${ic("display")} عرض في شاشة العرض</button><label><input type="checkbox" class="rnt"> إخفاء التشكيل</label></div>
      <div style="flex:1;overflow:auto;background:#fff;border:1px solid #A49C84;margin:0 3px"><table class="rt" style="width:100%;border-collapse:collapse;font-size:13px"><thead><tr><th>مسلسل</th><th>النص</th><th>الكتاب</th><th>الباب</th><th>الجزء</th><th>الصفحة</th></tr></thead><tbody></tbody></table></div>
      <div class="navbar"><span class="rstat">تمت عملية البحث</span><span class="rbooks lbl"></span><span class="rcount lbl"></span><span class="grow"></span>
        <button class="tb" data-a="up" title="السابقة">${ic("up")}</button><button class="tb" data-a="down" title="التالية">${ic("down")}</button>
        <button class="tb" data-a="del" title="حذف النتيجة المحددة">${ic("x")}</button>
        <input type="text" class="rname" placeholder="اسم لحفظ النتائج" style="width:160px"><button class="tb" data-a="save" title="حفظ نتائج البحث">${ic("saved")}</button>
        <button class="tb" data-a="within" title="بحث في نتائج البحث">${ic("searchbook")}</button></div>`;
    const st = w.rs = { i: 0 };
    const tb = $("tbody", w.body);
    w.draw = () => {
      const r = w.res, l = flatHits(r);
      $(".rcount", w.body).textContent = "النتائج: " + l.length;
      tb.innerHTML = "";
      const frag = document.createDocumentFragment();
      l.forEach((x, i) => {
        const tr = el(`<tr data-i="${i}"><td>${i + 1}</td><td class="rs">${x.h.snip || ""}</td><td>${esc(x.g.title)}</td><td class="rch">${esc(x.h.chap || "")}</td><td>${esc(x.h.part || "")}</td><td>${esc(x.h.page || (x.h.pid ? x.h.pid : ""))}</td></tr>`);
        tr.onclick = () => st.sel(i);
        tr.ondblclick = () => openHit(r, x);
        frag.appendChild(tr);
      });
      tb.appendChild(frag);
      st.sel(Math.min(st.i, l.length - 1));
      chapters(w);
    };
    st.sel = async i => {
      const l = flatHits(w.res); if (i < 0 || i >= l.length) { $(".rprev", w.body).innerHTML = `<span class="muted">لا نتائج</span>`; return; }
      st.i = i;
      $$("tr.on", tb).forEach(t => t.classList.remove("on"));
      const tr = $(`tr[data-i="${i}"]`, tb); if (tr) { tr.classList.add("on"); tr.scrollIntoView({ block: "nearest" }); }
      const x = l[i], r = w.res;
      const books = [...new Set(l.map(y => y.g.book))];
      $(".rbooks", w.body).textContent = `كتاب ${books.indexOf(x.g.book) + 1} / ${books.length}`;
      $(".rbk", w.body).textContent = x.g.title;
      try {
        let pno = x.h.pno;
        if (pno == null) { const bk = await Src.book(r.src, x.g.book); pno = Math.max(0, (bk.pids || []).indexOf(x.h.pid)); x.h.pno = pno; }
        const p = await Src.page(r.src, x.g.book, pno);
        $(".rp", w.body).value = p.part || ""; $(".rg", w.body).value = p.page || pno + 1;
        const nt = $(".rnt", w.body).checked;
        const pv = $(".rprev", w.body);
        pv.className = "pagetext rprev";
        pv.innerHTML = String(p.body || "").split(/\n+/).filter(s => s.trim()).map(s => `<p>${esc(nt ? noTash(s) : s)}</p>`).join("") + (p.foot ? `<div class="footsep"></div><div class="foot">${esc(nt ? noTash(p.foot) : p.foot).replace(/\n/g, "<br>")}</div>` : "");
        highlight(pv, r.terms || r.q.split(/\s+/), "red");
        const m = $("mark", pv); if (m) m.scrollIntoView({ block: "center" });
      } catch (e) { $(".rprev", w.body).textContent = e.message; }
    };
    $(".rnt", w.body).onchange = () => st.sel(st.i);
    w.body.addEventListener("click", async e => {
      const b = e.target.closest("[data-a]"); if (!b) return;
      const a = b.dataset.a, l = flatHits(w.res);
      if (a === "up") st.sel(st.i - 1);
      else if (a === "down") st.sel(st.i + 1);
      else if (a === "open" && l[st.i]) openHit(w.res, l[st.i]);
      else if (a === "del" && l[st.i]) { const x = l[st.i]; x.g.hits.splice(x.g.hits.indexOf(x.h), 1); if (!x.g.hits.length) w.res.groups.splice(w.res.groups.indexOf(x.g), 1); w.res.hits = flatHits(w.res).length; w.draw(); }
      else if (a === "save") {
        const n = $(".rname", w.body).value.trim() || w.res.q;
        const saved = (pref("sh_saved", []) || []).filter(s => s.name !== n);
        saved.unshift({ name: n, at: Date.now(), res: w.res });
        setPref("sh_saved", saved.slice(0, 60)); toast("حُفظت النتائج باسم «" + n + "»");
      } else if (a === "within") searchWithin(w.res);
    });
    w.onKey = e => { if (e.target.closest("input")) return; if (e.key === "ArrowDown") { e.preventDefault(); st.sel(st.i + 1); return true; } if (e.key === "ArrowUp") { e.preventDefault(); st.sel(st.i - 1); return true; } if (e.key === "Enter") { const l = flatHits(w.res); if (l[st.i]) openHit(w.res, l[st.i]); return true; } };
  } });
  w.res = r; w.rs.i = 0;
  w.setTitle(`نتائج البحث: ${r.q}`);
  w.draw();
}
function openHit(r, x) { openReader(r.src, x.g.book, x.h.pno != null ? x.h.pno : 0, { hl: r.terms || r.q.split(/\s+/), pid: x.h.pno == null ? x.h.pid : null }); }
// عمود «الباب»: عنوان الفصل الذي فيه كل نتيجة
async function chapters(w) {
  const r = w.res, seen = new Set();
  for (const g of (r.groups || []).slice(0, 60)) {
    if (seen.has(g.book)) continue; seen.add(g.book);
    try {
      const bk = await Src.book(r.src, g.book), toc = bk.tocList || [];
      g.hits.forEach(h => {
        let pno = h.pno; if (pno == null && bk.pids) pno = bk.pids.indexOf(h.pid);
        let t = ""; toc.forEach(x => { if (x[0] <= pno) t = x[2]; }); h.chap = t;
      });
    } catch (e) { }
    if (w.res !== r) return;
    $$("tbody tr", w.body).forEach(tr => { const x = flatHits(r)[+tr.dataset.i]; if (x && x.g.book === g.book) $(".rch", tr).textContent = x.h.chap || ""; });
  }
}
// البحث في نتائج البحث: في صفحات النتائج نفسها، لا في الجدول وحده
async function searchWithin(r) {
  const q = await ask("بحث في نتائج البحث", "ابحث في صفحات النتائج عن"); if (!q) return;
  const words = q.split(/\s+/).map(normAr).filter(Boolean), out = { q: r.q + " ← " + q, src: r.src, terms: (r.terms || []).concat(q.split(/\s+/)), groups: [] };
  const all = flatHits(r); let n = 0;
  status("… البحث في " + all.length + " نتيجة");
  for (const x of all) {
    let pno = x.h.pno;
    try {
      if (pno == null) { const bk = await Src.book(r.src, x.g.book); pno = bk.pids.indexOf(x.h.pid); }
      const p = await Src.page(r.src, x.g.book, pno), t = normAr(p.body + " " + p.foot);
      if (!words.every(wd => t.includes(wd))) continue;
      let g = out.groups.find(y => y.book === x.g.book); if (!g) { g = Object.assign({}, x.g, { hits: [] }); out.groups.push(g); }
      g.hits.push(Object.assign({}, x.h, { pno })); n++;
    } catch (e) { }
  }
  out.hits = n; S.lastRes = out; status(n + " نتيجة بعد البحث في النتائج");
  openResults(out);
}
function openSaved() {
  WM.open("saved", { title: "نتائج البحث المحفوظة", icon: "saved", w: 520, h: 440, center: true, build: w => {
    w.draw = () => {
      const l = pref("sh_saved", []) || [];
      w.body.innerHTML = `<div class="list" style="background:#fff;margin:4px;border:1px solid #A49C84"></div><div class="btnrow"><button class="b pri" data-a="open">${ic("last")} عرض</button><button class="b" data-a="del">${ic("trash")} حذف</button></div>`;
      const box = $(".list", w.body); let cur = -1;
      l.forEach((s, i) => { const r = el(`<div class="row"><span>${esc(s.name)}</span><span class="n">${s.res.hits || 0} نتيجة • ${new Date(s.at).toLocaleDateString("ar")}</span></div>`); r.onclick = () => { $$(".row.sel", box).forEach(x => x.classList.remove("sel")); r.classList.add("sel"); cur = i; }; r.ondblclick = () => { S.lastRes = s.res; openResults(s.res); }; box.appendChild(r); });
      if (!l.length) box.innerHTML = `<div class="pad muted">لا نتائج محفوظة. احفظ النتائج من أسفل شاشة نتائج البحث.</div>`;
      $('[data-a="open"]', w.body).onclick = () => { if (cur >= 0) { S.lastRes = l[cur].res; openResults(l[cur].res); } };
      $('[data-a="del"]', w.body).onclick = () => { if (cur >= 0) { l.splice(cur, 1); setPref("sh_saved", l); w.draw(); } };
    };
    w.draw();
  } });
}

// ------------------------------------------------------------------ العلامات المرجعية
async function addMark(b) {
  if (b.src !== "own") return toast("العلامات المرجعية لكتب «مكتبتي»: استورد الكتاب أولًا");
  const n = await ask("علامة مرجعية", "وصف الموضع (اختياري)"); if (n === null) return;
  await api("mark/add", { book: b.id, pno: b.pno, note: n || "" }); toast("سُجّلت العلامة"); const w = WM.wins.get("marks"); if (w) w.draw();
}
function openMarks() {
  WM.open("marks", { title: "العلامات المرجعية", icon: "bkmrk", w: 620, h: 460, center: true, build: w => {
    w.draw = async () => {
      let l = []; try { l = await api("marks"); } catch (e) { }
      w.body.innerHTML = `<div class="list" style="background:#fff;margin:4px;border:1px solid #A49C84"></div><div class="btnrow"><button class="b pri" data-a="add">${ic("plus")} تسجيل الموضع الحالي</button></div>`;
      const box = $(".list", w.body);
      l.forEach(m => {
        const r = el(`<div class="row"><span><b>${esc(m.title || m.bookTitle || "")}</b> — ص ${esc(m.page || (m.pno + 1))} ${m.note ? "— " + esc(m.note) : ""}</span><span class="n"><button class="b ic" title="حذف">${ic("trash")}</button></span></div>`);
        r.ondblclick = () => openReader("own", m.book, m.pno);
        $("button", r).onclick = async e => { e.stopPropagation(); await api("mark/delete", { id: m.id }); w.draw(); };
        box.appendChild(r);
      });
      if (!l.length) box.innerHTML = `<div class="pad muted">لا علامات بعد. افتح كتابًا ثم اضغط زر العلامات المرجعية.</div>`;
      $('[data-a="add"]', w.body).onclick = () => needBook(addMark);
    };
    w.draw();
  } });
}
async function stripTocTash(b) {
  if (b.src !== "own") return toast("هذه الخدمة لكتب «مكتبتي»");
  if (!await modal("حذف التشكيل من العناوين", "يُحذف التشكيل من شجرة عناوين هذا الكتاب نهائيًّا، ويبقى في الصفحات كما هو. أتتابع؟", [["حذف", true, 1], ["إلغاء", null]])) return;
  const bk = await Src.book("own", b.id);
  await api("toc/save", { book: b.id, toc: (bk.tocList || []).map(t => ({ pno: t[0], lvl: t[1], title: noTash(t[2]) })) });
  toast("حُذف التشكيل من العناوين"); WM.wins.forEach(w => w.reader && w.reader.id === b.id && w.reader.open(w.reader.src, w.reader.id, w.reader.pno, w.reader.hl));
}

// ------------------------------------------------------------------ شاشة تحرير الكتاب (Ctrl+E): النص والعناوين الجانبية والترقيم، بطريقة الشاملة 3.65
// F8 عنوان رئيس، F7 عنوان فرعي، F9 عنوان مناسب (من مستوى ما قبله)، Ctrl+H بحث واستبدال، F4 البحث عن التالي
const FOOT_SEP = "\n__________\n";
function openEditorFor(b) {
  if (b.src !== "own") {
    return modal("تحرير الكتاب", `كتب ${SRC_NAME[b.src]} تُقرأ ولا تُعدَّل (حتى تبقى قاعدتها سليمة). استورد الكتاب إلى مكتبتي ثم حرّره فيها.`,
      [["استيراد إلى مكتبتي", async () => { const c = await chooseCat(`استيراد «${b.title || ""}» للتحرير.`); if (c !== null) watchJob((await api("sh/import", { src: b.src, ids: [b.id], cat: c })).job, "استيراد"); }, 1], ["إغلاق", null]]);
  }
  const w = WM.open("edit", { title: "تحرير كتاب", icon: "edit", max: true, kind: "editor", build: w => { w.editor = new Editor(w); } });
  w.editor.open(b.id, b.pno || 0);
  return w;
}
class Editor {
  constructor(w) {
    this.w = w; this.pno = 0; this.dirty = false; this.find = null;
    w.body.innerHTML = `<div class="reader">
      <div class="tree"><div class="ph">العناوين الجانبية<span class="sp"></span><span class="muted mini tcount"></span></div><div class="list tlist"></div>
        <div class="btnrow"><input type="text" class="tt" placeholder="نص العنوان" style="flex:1;min-width:80px"><button class="b ic" data-t="ren" title="تسمية العنوان المختار بالنص المكتوب">${ic("edit")}</button><button class="b ic" data-t="new" title="إضافة النص المكتوب عنوانًا عند الصفحة الحالية">${ic("plus")}</button></div>
        <div class="btnrow"><button class="b ic" data-t="up" title="أعلى">${ic("up")}</button><button class="b ic" data-t="down" title="أسفل">${ic("down")}</button><button class="b" data-t="in" title="مستوى فرعي">←</button><button class="b" data-t="out" title="مستوى أعلى">→</button><button class="b ic" data-t="del" title="حذف العنوان">${ic("x")}</button><button class="b ic" data-t="clear" title="حذف كل العناوين">${ic("trash")}</button><button class="b" data-t="auto" title="فهرسة آلية من جديد">آلي</button></div>
        <div class="btnrow"><input type="search" class="tq" placeholder="بحث عن عنوان" style="flex:1"></div></div>
      <div class="text"><div class="bhead"></div>
        <textarea class="etext" spellcheck="false" style="flex:1;border:0;resize:none;padding:12px 18px;font-family:var(--tfont);font-size:var(--tsize);line-height:var(--tline);background:#fff;color:#111;direction:rtl;outline:none"></textarea>
        <div class="navbar">
          <button class="tb" data-c="next" title="التالية (F5)">${ic("next")}</button><button class="tb" data-c="prev" title="السابقة (F6)">${ic("prev")}</button><button class="tb" data-c="first" title="الأولى">${ic("first")}</button><button class="tb" data-c="last" title="الأخيرة">${ic("lastp")}</button>
          <span class="tsep"></span><button class="tb" data-c="save" title="حفظ الصفحة (Ctrl+S)">${ic("check")}</button>
          <button class="tb" data-c="before" title="إضافة صفحة قبل الحالية">${ic("first")}<b style="font-size:10px">+</b></button><button class="tb" data-c="after" title="إضافة صفحة بعد الحالية">${ic("lastp")}<b style="font-size:10px">+</b></button>
          <button class="tb" data-c="paste" title="لصق نص طويل وتقسيمه صفحات">${ic("clip")}</button><button class="tb" data-c="delp" title="حذف الصفحة الحالية">${ic("trash")}</button>
          <span class="tsep"></span><span class="lbl">ج</span><input type="text" class="ep" style="width:44px"><span class="lbl">ص</span><input type="text" class="eg" style="width:56px"><button class="tb" data-c="label" title="حفظ الجزء والصفحة">${ic("check")}</button>
          <button class="b" data-c="renum" title="الترقيم الآلي">ترقيم آلي</button>
          <span class="lbl pinfo"></span><span class="grow"></span>
          <label><input type="checkbox" class="ea" ${pref("sh_autosave", true) ? "checked" : ""}> حفظ تلقائي</label>
          <button class="b" data-c="find" title="بحث واستبدال (Ctrl+H)">${ic("search")} بحث واستبدال</button>
          <button class="b" data-c="clean" title="أدوات التنظيف والإصلاح">${ic("palette")} أدوات التنظيف</button>
        </div></div></div>`;
    this.ta = $(".etext", w.body);
    this.ta.oninput = () => { this.dirty = true; };
    $$(".navbar [data-c]", w.body).forEach(b => b.onclick = () => this.cmd(b.dataset.c));
    $$("[data-t]", w.body).forEach(b => b.onclick = () => this.tcmd(b.dataset.t));
    $(".tq", w.body).oninput = () => this.drawTree();
    $(".ea", w.body).onchange = e => setPref("sh_autosave", e.target.checked);
    w.onKey = e => {
      if (e.key === "F7" || e.key === "F8" || e.key === "F9") { e.preventDefault(); this.markTitle(e.key); return true; }
      if (e.ctrlKey && e.key.toLowerCase() === "s") { e.preventDefault(); this.save(); return true; }
      if (e.key === "F5") { e.preventDefault(); this.cmd("next"); return true; }
      if (e.key === "F6") { e.preventDefault(); this.cmd("prev"); return true; }
    };
    w.onClose = () => { if (this.dirty) this.save(); };
  }
  async open(id, pno) {
    if (this.dirty) await this.save();
    this.id = id;
    this.book = await api("book?" + qs({ id }));
    this.toc = (this.book.tocList || []).map(t => ({ pno: t[0], lvl: t[1], title: t[2] }));
    this.w.book = { src: "own", id, title: this.book.title, author: this.book.author, srcName: "مكتبتي" };
    this.w.setTitle("تحرير: " + this.book.title);
    $(".bhead", this.w.body).textContent = "تحرير: " + this.book.title;
    setActive(this.w);
    this.drawTree();
    this.go(pno);
  }
  async go(n) {
    if (this.dirty) { if (pref("sh_autosave", true) || await modal("تغييرات لم تُحفظ", "في الصفحة تغييرات لم تُحفظ. أتحفظها؟", [["احفظ", true, 1], ["تجاهلها", false]])) await this.save(); else this.dirty = false; }
    n = Math.max(0, Math.min(this.book.pages - 1, n | 0)); this.pno = n;
    const p = await api("page?" + qs({ book: this.id, pno: n }));
    this.page = p;
    this.ta.value = (p.body || "") + (p.foot ? FOOT_SEP + p.foot : "");
    this.dirty = false;
    $(".ep", this.w.body).value = p.part || ""; $(".eg", this.w.body).value = p.page || "";
    $(".pinfo", this.w.body).textContent = `(${n + 1} من ${this.book.pages})`;
    this.curTree();
  }
  split() { const t = this.ta.value, i = t.search(/\n\s*_{5,}\s*\n/); if (i < 0) return [t.trim(), ""]; const m = t.slice(i).match(/^\n\s*_{5,}\s*\n/)[0]; return [t.slice(0, i).trim(), t.slice(i + m.length).trim()]; }
  async save() {
    if (!this.dirty) return;
    const [body, foot] = this.split();
    await api("page/save", { book: this.id, pno: this.pno, body, foot });
    this.dirty = false; status("حُفظت الصفحة " + (this.pno + 1));
    WM.wins.forEach(w => w.reader && w.reader.src === "own" && w.reader.id === this.id && w.reader.pno === this.pno && w.reader.go(this.pno));
  }
  async saveToc() { this.toc.sort((a, b) => a.pno - b.pno); await api("toc/save", { book: this.id, toc: this.toc }); this.book.tocList = this.toc.map(t => [t.pno, t.lvl, t.title]); this.drawTree(); WM.wins.forEach(w => w.reader && w.reader.src === "own" && w.reader.id === this.id && (w.reader.book.tocList = this.book.tocList, w.reader.drawTree())); }
  drawTree() {
    const l = $(".tlist", this.w.body), f = normAr($(".tq", this.w.body).value);
    $(".tcount", this.w.body).textContent = this.toc.length + " عنوانًا";
    l.innerHTML = "";
    this.toc.forEach((t, i) => {
      if (f && !wildMatch(f, t.title)) return;
      const n = el(`<div class="tnode l${t.lvl}${i === this.tsel ? " cur" : ""}" data-i="${i}" style="padding-right:${(t.lvl - 1) * 14 + 4}px" title="${esc(t.title)}"><span class="tg"></span><span>${esc(t.title)}</span></div>`);
      n.onclick = () => { this.tsel = i; $(".tt", this.w.body).value = t.title; $$(".tnode.cur", l).forEach(x => x.classList.remove("cur")); n.classList.add("cur"); this.go(t.pno); };
      l.appendChild(n);
    });
  }
  curTree() { let c = -1; this.toc.forEach((t, i) => { if (t.pno <= this.pno) c = i; }); $$(".tnode", this.w.body).forEach(x => x.classList.toggle("cur", +x.dataset.i === c)); }
  prevLevel() { let lv = 1; this.toc.forEach(t => { if (t.pno <= this.pno) lv = t.lvl; }); return lv; }
  async markTitle(key) {
    const s = this.ta.value.slice(this.ta.selectionStart, this.ta.selectionEnd).replace(/\s+/g, " ").trim();
    if (!s) return toast("ظلّل نص العنوان في الصفحة أولًا");
    const lv = key === "F8" ? 1 : key === "F7" ? Math.min(9, this.prevLevel() + 1) : this.prevLevel();
    // العنوان يُدرج بعد عناوين الصفحة نفسها، بترتيب ظهوره
    let at = this.toc.length; for (let i = 0; i < this.toc.length; i++) if (this.toc[i].pno > this.pno) { at = i; break; }
    this.toc.splice(at, 0, { pno: this.pno, lvl: lv, title: s });
    this.tsel = at; await this.saveToc(); toast(`أُضيف عنوانًا ${key === "F8" ? "رئيسًا" : key === "F7" ? "فرعيًّا" : "مناسبًا"}: ${s}`);
  }
  async tcmd(a) {
    const i = this.tsel, t = this.toc[i], txt = $(".tt", this.w.body).value.trim();
    if (a === "new") { if (!txt) return toast("اكتب نص العنوان"); this.toc.push({ pno: this.pno, lvl: this.prevLevel(), title: txt }); }
    else if (a === "auto") { if (!await modal("الفهرسة الآلية", "تُبنى العناوين من جديد آليًّا وتحل محل الحالية. أتتابع؟", [["ابنِ", true, 1], ["إلغاء", null]])) return; await api("toc/auto?" + qs({ book: this.id })); await this.open(this.id, this.pno); return; }
    else if (a === "clear") { if (!await modal("حذف كل العناوين", "تُحذف شجرة العناوين كلها. أتتابع؟", [["احذف", true, 1], ["إلغاء", null]])) return; this.toc = []; }
    else if (!t) return toast("اختر عنوانًا من الشجرة");
    else if (a === "ren") { if (!txt) return; t.title = txt; }
    else if (a === "del") { this.toc.splice(i, 1); this.tsel = null; }
    else if (a === "in") t.lvl = Math.min(9, t.lvl + 1);
    else if (a === "out") t.lvl = Math.max(1, t.lvl - 1);
    else if (a === "up" && i > 0 && this.toc[i - 1].pno === t.pno) { [this.toc[i - 1], this.toc[i]] = [this.toc[i], this.toc[i - 1]]; this.tsel = i - 1; }
    else if (a === "down" && i < this.toc.length - 1 && this.toc[i + 1].pno === t.pno) { [this.toc[i + 1], this.toc[i]] = [this.toc[i], this.toc[i + 1]]; this.tsel = i + 1; }
    else if (a === "up" || a === "down") return toast("الترتيب بين عناوين الصفحة الواحدة؛ والعنوان يتبع صفحته");
    await this.saveToc();
  }
  async cmd(c) {
    const b = this.book; if (!b) return;
    try {
      if (c === "next") this.go(this.pno + 1);
      else if (c === "prev") this.go(this.pno - 1);
      else if (c === "first") this.go(0);
      else if (c === "last") this.go(b.pages - 1);
      else if (c === "save") { this.dirty = true; await this.save(); toast("حُفظت"); }
      else if (c === "before" || c === "after") {
        await this.save();
        const at = c === "before" ? this.pno : this.pno + 1;
        const r = await api("sh/edit/insert", { book: this.id, at, pages: [{ part: this.page.part || "", page: "", body: "", foot: "" }] });
        b.pages = r.pages; await this.reloadToc(); this.go(at);
      } else if (c === "delp") {
        if (!await modal("حذف الصفحة", `تُحذف الصفحة ${this.pno + 1} نهائيًّا، وتنتقل عناوينها إلى التي تليها. أتتابع؟`, [["احذف", true, 1], ["إلغاء", null]])) return;
        this.dirty = false;
        const r = await api("sh/edit/delete", { book: this.id, pno: this.pno }); b.pages = r.pages; await this.reloadToc(); this.go(Math.min(this.pno, b.pages - 1));
      } else if (c === "label") { await api("sh/edit/label", { book: this.id, pno: this.pno, part: $(".ep", this.w.body).value.trim(), page: $(".eg", this.w.body).value.trim() }); toast("حُفظ الجزء والصفحة"); }
      else if (c === "paste") this.pasteSplit();
      else if (c === "renum") this.renumDlg();
      else if (c === "find") this.findDlg(true);
      else if (c === "clean") { await this.save(); openClean(this.id, this.book.title); }
    } catch (e) { fail(e); }
  }
  async reloadToc() { const bk = await api("book?" + qs({ id: this.id })); this.book = bk; this.toc = (bk.tocList || []).map(t => ({ pno: t[0], lvl: t[1], title: t[2] })); this.drawTree(); }
  async pasteSplit() {
    const lim = pref("sh_split", 1000);
    const v = await modal("لصق وتقسيم", `<div class="muted mini">الصق النص الطويل هنا، فيُقسَّم صفحات كل نحو <input type="number" id="psn" value="${lim}" style="width:6em"> حرف (عند نهاية فقرة)، وتُدرج بعد الصفحة الحالية.</div><textarea id="pst" rows="14" style="width:100%;font-family:var(--tfont);font-size:17px;direction:rtl"></textarea>`,
      [["ألصق وقسّم", d => ({ t: $("#pst", d).value, n: +$("#psn", d).value || 1000 }), 1], ["إلغاء", null]], 760);
    if (!v || !v.t.trim()) return;
    setPref("sh_split", v.n);
    const paras = v.t.replace(/\r/g, "").split(/\n/), pages = []; let cur = "";
    paras.forEach(p => { if (cur.length + p.length > v.n && cur.trim()) { pages.push(cur.trim()); cur = ""; } cur += p + "\n"; });
    if (cur.trim()) pages.push(cur.trim());
    await this.save();
    const r = await api("sh/edit/insert", { book: this.id, at: this.pno + 1, pages: pages.map(t => ({ part: this.page.part || "", page: "", body: t, foot: "" })) });
    this.book.pages = r.pages; toast(`أُضيفت ${pages.length} صفحة`); await this.reloadToc(); this.go(this.pno + 1);
  }
  async renumDlg() {
    const v = await modal("الترقيم الآلي", `<div class="field"><label>من الصفحة (الترتيب)</label><input type="number" id="rf" value="${this.pno + 1}"></div><div class="field"><label>إلى الصفحة</label><input type="number" id="rt" value="${this.book.pages}"></div>
      <div class="field"><label>يبدأ الترقيم برقم</label><input type="number" id="rs" value="${parseInt(this.page.page) || 1}"></div><div class="field"><label>الجزء (اختياري)</label><input type="text" id="rp" style="width:6em" value=""></div>`,
      [["رقّم", d => ({ from: +$("#rf", d).value - 1, to: +$("#rt", d).value - 1, start: +$("#rs", d).value, part: $("#rp", d).value.trim() }), 1], ["إلغاء", null]]);
    if (!v) return;
    await api("sh/edit/renumber", Object.assign({ book: this.id }, v)); toast("رُقّمت الصفحات"); this.dirty = false; this.go(this.pno);
  }
  findDlg(replace) {
    const f = this.find || { q: "", repl: "", loose: true, punct: false, bol: false, nextWord: false, foot: true };
    modal(replace ? "بحث واستبدال" : "بحث في الكتاب", `<div class="field"><label>ابحث عن</label><input type="text" id="fq" style="width:320px" value="${esc(f.q)}"></div>
      <div class="field"><label><input type="checkbox" id="fr" ${replace ? "checked" : ""}> استبدله بـ</label><input type="text" id="fp" style="width:320px" value="${esc(f.repl)}"></div>
      <div><label><input type="checkbox" id="fl" ${f.loose ? "checked" : ""}> تجاهل التشكيل والهمزات ونحوها</label></div>
      <div><label><input type="checkbox" id="fu" ${f.punct ? "checked" : ""}> تجاهل علامات الترقيم بين الكلمات</label></div>
      <div><label><input type="checkbox" id="fb" ${f.bol ? "checked" : ""}> يشترط أن تكون العبارة في أول السطر</label></div>
      <div><label><input type="checkbox" id="fn" ${f.nextWord ? "checked" : ""}> نتيجة البحث وكلمة بعدها (للفهرسة: ثم F7 أو F8)</label></div>
      <div><label><input type="checkbox" id="ff" ${f.foot ? "checked" : ""}> في الحواشي أيضًا</label></div>
      <div class="muted mini" style="margin-top:6px">F4: البحث عن التالي. وفي الفهرسة الموضوعية: F4 ثم F7/F8 بالتبادل.</div>`,
      [["بحث عن التالي", d => this.readFind(d, "next"), 1], ["استبدال الكل في الكتاب", d => this.readFind(d, "all")], ["إغلاق", null]], 560).then(a => {
        if (a === "next") this.findNext(); else if (a === "all") this.replaceAll();
      });
  }
  readFind(d, act) { this.find = { q: $("#fq", d).value, repl: $("#fp", d).value, doRepl: $("#fr", d).checked, loose: $("#fl", d).checked, punct: $("#fu", d).checked, bol: $("#fb", d).checked, nextWord: $("#fn", d).checked, foot: $("#ff", d).checked }; return act; }
  async findNext() {
    if (!this.find || !this.find.q) return this.findDlg(false);
    await this.save();
    const r = await api("sh/edit/find", Object.assign({ book: this.id, from: this.pno, pos: this.ta.selectionEnd }, this.find));
    if (!r.found) return toast("العبارة ليست موجودة في الكتاب");
    if (r.pno !== this.pno) await this.go(r.pno);
    if (r.wrapped) toast("بُحث في الكتاب كله، وعاد البحث إلى أوله");
    this.ta.focus(); this.ta.setSelectionRange(r.start, r.end);
    const line = this.ta.value.slice(0, r.start).split("\n").length; this.ta.scrollTop = Math.max(0, (line - 4) * parseFloat(getComputedStyle(this.ta).lineHeight || 30));
  }
  async replaceAll() {
    if (!this.find || !this.find.q) return;
    if (!this.find.doRepl) return this.findNext();
    await this.save();
    if (!await modal("استبدال الكل", `يُستبدل «${esc(this.find.q)}» بـ«${esc(this.find.repl)}» في الكتاب كله (وتُحفظ نسخة للتراجع). أتتابع؟`, [["استبدل", true, 1], ["إلغاء", null]])) return;
    const r = await api("sh/edit/replace", Object.assign({ book: this.id }, this.find));
    toast(`استُبدلت ${r.count} مرة في ${r.pages} صفحة`); this.go(this.pno);
  }
}
// أدوات التنظيف والإصلاح نفسها التي في «مكتبتي الشاملة» (الحواشي، الرموز، المسافات، الإملاء، ما بعد التعرف الضوئي…)
function openClean(id, title) {
  WM.open("clean:" + id, { title: "أدوات التنظيف: " + (title || ""), icon: "palette", w: 980, h: 680, center: true, build: w => { w.body.innerHTML = `<iframe class="ext" src="/index.html?embed=1#fix:${id}"></iframe>`; } });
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
        <fieldset><legend>العرض</legend><div class="field"><label><input type="checkbox" id="utree" ${pref("sh_tree", true) ? "checked" : ""}> إظهار شجرة العناوين في شاشة العرض</label></div>
        <div class="field"><label><input type="checkbox" id="udesk" ${pref("sh_deskclick", true) ? "checked" : ""}> النقر على سطح البرنامج يفتح «اختيار كتاب»</label></div>
        <div class="field"><label>عدد الكتب في قائمة «سابق»</label><input type="number" id="uhist" min="10" max="255" value="${pref("sh_histmax", 60)}"></div>
        <div class="field"><label>حد تقسيم النص الملصوق (حرف لكل صفحة)</label><input type="number" id="usplit" min="200" max="20000" value="${pref("sh_split", 1000)}"></div></fieldset>`;
      $("#udesk", ob).onchange = e => setPref("sh_deskclick", e.target.checked);
      $("#uhist", ob).onchange = e => setPref("sh_histmax", Math.max(10, Math.min(255, +e.target.value || 60)));
      $("#usplit", ob).onchange = e => setPref("sh_split", Math.max(200, +e.target.value || 1000));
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
// انتظار عمل في الخلفية مع عرض حاله
async function waitJob(id, onStatus) {
  for (;;) {
    await new Promise(r => setTimeout(r, 700));
    let l; try { l = await api("jobs"); } catch (e) { continue; }
    const j = l.find(x => x.id === id);
    if (!j) continue;
    if (onStatus) onStatus(j.status || "");
    if (!j.running) return j;
  }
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
        $("#xgo", w.body).disabled = true;
        const st = await api("sh/export", { src: x.src, ids: x.ids || [x.id], fmt: $("input[name=xf]:checked", w.body).value, tash: $("#xt", w.body).checked, foot: $("#xh", w.body).checked, toc: $("#xc", w.body).checked });
        const j = await waitJob(st.job, m => xr.innerHTML = `<span class="muted">⏳ ${esc(m)}</span>`);
        $("#xgo", w.body).disabled = false;
        const files = j.items.filter(i => !i.error), bad = j.items.filter(i => i.error);
        const kb = n => n > 1048576 ? (n / 1048576).toFixed(1) + " م.ب" : Math.max(1, Math.round(n / 1024)) + " ك.ب";
        xr.innerHTML = (files.length ? `<span class="ok">✓ ${files.map(f => esc(f.name) + " (" + kb(f.size) + ")").join("، ")}</span> <button class="b" id="xopen">${ic("folder")} فتح المجلد</button>` : "")
          + bad.map(b => `<div class="err">${esc(b.error)}</div>`).join("");
        if (files.length) $("#xopen", w.body).onclick = () => api("reveal", { path: files[0].path }).catch(fail);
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
function keysHelp() { modal("اختصارات لوحة المفاتيح", `<table style="border-collapse:collapse;width:100%">${[["F2", "غرفة التحكم"], ["F3", "شاشة البحث العامة"], ["F4", "تكرار البحث السابق (البحث عن التالي في التحرير)"], ["F5 / F6", "الصفحة التالية / السابقة"], ["F7 / F8 / F9", "في التحرير: عنوان فرعي / رئيس / مناسب"], ["F10", "اختيار كتاب"], ["Ctrl+D", "عرض الكتاب عرضًا كاملًا"], ["Ctrl+E", "تحرير الكتاب الحالي"], ["Ctrl+F", "البحث في الكتاب الحالي"], ["Ctrl+H", "بحث واستبدال (في التحرير)"], ["Ctrl+L", "نتائج البحث المحفوظة"], ["Ctrl+I", "استيراد ملفات"], ["Ctrl+R", "تصدير كتب"], ["Ctrl+O", "خيارات البرنامج"], ["Esc", "إغلاق الشاشة الحالية"]].map(([k, v]) => `<tr><td style="padding:4px 8px;direction:ltr;text-align:left;border-bottom:1px solid #eee"><b>${k}</b></td><td style="padding:4px 8px;border-bottom:1px solid #eee">${v}</td></tr>`).join("")}</table>`); }

// ------------------------------------------------------------------ لوحة المفاتيح والإقلاع
// اختصارات الشاملة 3.65
document.addEventListener("keydown", e => {
  const k = e.key, K = k.length === 1 ? k.toLowerCase() : k;
  if (k === "Escape") {
    if ($("#modal").classList.contains("on")) { $("#modal").classList.remove("on"); return; }
    if (WM.front && !e.target.closest("input,textarea,select")) { WM.close(WM.front); return; } // إغلاق الشاشة الحالية
    return;
  }
  const f = WM.front;
  if (f && f.onKey && f.onKey(e) === true) return;
  const map = {
    F1: keysHelp, F2: () => openCtr(), F3: () => openSearch(S.active && S.active.book ? { suggest: S.active.book } : {}), F4: () => (f && f.editor) ? f.editor.findNext() : openSearch(S.active && S.active.book ? { book: Object.assign({}, S.active.book) } : {}),
    F5: () => readerCmd("next"), F6: () => readerCmd("prev"), F10: () => openSelBk(),
  };
  const ctrl = { d: () => needBook(b => openReader(b.src, b.id, b.pno, { full: true })), e: () => needBook(openEditorFor), f: () => (f && f.editor) ? f.editor.findDlg(false) : needBook(b => openSearch({ book: b })),
    h: () => f && f.editor && f.editor.findDlg(true), l: openSaved, i: openImport, r: () => openExport(), o: () => openOptions(), q: () => toast("القرآن الكريم: " + SOON) };
  if (map[k] && !e.ctrlKey && !e.altKey) { e.preventDefault(); map[k](); return; }
  if (e.ctrlKey && !e.altKey && !e.shiftKey && ctrl[K]) { e.preventDefault(); ctrl[K](); return; }
});
setInterval(() => fetch("/api/ping").catch(() => { }), 10000);

(async function boot() {
  try { S.prefs = await api("prefs"); } catch (e) { }
  applyLook(); Menu.build(); buildToolbar(); setActive(null);
  $("#desk").addEventListener("click", deskClick);
  try { const p = await api("ping"); S.ver = p.v; $("#stver").textContent = "الإصدار " + p.v; } catch (e) { }
  await loadStatus();
  await Clip.load();
  status("جاهز — افتح غرفة التحكم لاختيار كتاب");
  const h = decodeURIComponent(location.hash.slice(1));
  if (h === "ctr") openCtr(); else if (h === "search") openSearch({}); else if (h === "options") openOptions(); else if (h === "clip") openClip();
  else if (h.startsWith("book:")) { const [, src, id, p] = h.split(":"); openReader(src, +id, +p || 0); }
  else if (h === "ctr4") openCtr("s4");
})();
