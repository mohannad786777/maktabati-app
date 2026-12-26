"use strict";
// البحث الخارجي: واجهة واحدة لكل المكتبات الكبرى (الشاملة، الذهبية، تراث، الجامع، جامع الكتب، صفحات/هنداوي، أرشيف الإنترنت، ثم الشيعية)
// في المضمون وفي العناوين وفي المؤلفين، مع التصفية بالمؤلف والقسم والكتاب، والبحث الذكي افتراضيًا (العبارة المتصلة أولًا ثم الأقرب فالأقرب)

// ------------------------------------------------------------------ الترتيب الذكي
function xWords(q) { return norm(String(q || "").replace(/"/g, " ")).split(" ").filter(Boolean); }
function xMatch(tw, qw) {
  if (tw === qw) return 2;
  if (tw.endsWith(qw) && tw.length - qw.length <= 3 && /^([وفبلكس]?(ال)?|[وف]?[بلك]ال|[وف]?ل)$/.test(tw.slice(0, tw.length - qw.length))) return 1;
  if (tw.startsWith(qw) && tw.length - qw.length <= 2) return 1;
  return 0;
}
function phraseScore(text, q) {
  const w = xWords(q); if (!w.length) return 0;
  const t = norm(String(text || "").replace(/<[^>]+>/g, " ").replace(/\{\{\{|\}\}\}/g, " ")).split(" ").filter(Boolean);
  const n = w.length; let seq = 0;
  for (let i = 0; i + n <= t.length; i++) { let s = 0, ok = true; for (let k = 0; k < n; k++) { const m = xMatch(t[i + k], w[k]); if (!m) { ok = false; break; } s += m; } if (ok) seq = Math.max(seq, s); }
  const cnt = Math.min(99, t.reduce((c, x) => c + (w.some(q => xMatch(x, q)) ? 1 : 0), 0));
  if (seq) return 10000 + seq * 10 + cnt;
  const last = new Array(n).fill(-1e6); let win = Infinity, ord = false;
  t.forEach((x, i) => { w.forEach((q, k) => { if (xMatch(x, q)) last[k] = i; }); const lo = Math.min(...last), hi = Math.max(...last); if (lo >= 0 && hi - lo < win) { win = hi - lo; ord = last.every((v, k) => !k || v >= last[k - 1]); } });
  if (win !== Infinity) return Math.max(1000, 8000 - win * 60) + (ord ? 500 : 0) + cnt;
  return w.filter(q => t.some(x => xMatch(x, q))).length * 100 + cnt;
}

// ------------------------------------------------------------------ المصادر
const XS_SRC = [
  { k: "shamela", name: "المكتبة الشاملة", modes: ["content", "titles", "authors"], f: ["author", "cat", "book"], note: "shamela.ws — النصوص بأرقام الصفحات المطبوعة" },
  { k: "golden", name: "الشاملة الذهبية", modes: ["titles", "authors", "content"], f: ["author", "cat"], note: "نحو ٣٤ ألف كتاب EPUB. البحث في المضمون حقيقي في كتب الذهبية نفسها: اختر مؤلفًا أو قسمًا فتُنزَّل كتبه وتُفتَّش" },
  { k: "turath", name: "تراث", modes: ["content", "titles", "authors"], f: ["author", "cat", "book"], note: "turath.io — نصوص كتب التراث كاملة بالفهرس" },
  { k: "aljam3", name: "الجامع", modes: ["content", "titles", "authors"], f: ["author", "cat", "book", "lib"], note: "الشاملة الوقفية والمكتبة الوقفية والمسجد النبوي: نص مربوط بالمصوّر" },
  { k: "ketab", name: "جامع الكتب الإسلامية", modes: ["titles", "authors"], f: ["cat"], note: "ketabonline.com — قراءة واستيراد بالفهرس" },
  { k: "safahat", name: "صفحات (مؤسسة هنداوي)", modes: ["content", "titles", "authors"], f: ["author"], note: "safahat.org (هنداوي): البحث في المضمون داخل كتب مؤلف تختاره، فصلًا فصلًا" },
  { k: "archive", name: "أرشيف الإنترنت", modes: ["content", "titles", "authors"], f: [], note: "archive.org — البحث داخل نصوص الكتب المصوّرة (OCR) وفي بياناتها" },
  { k: "eshia", name: "مكتبة مدرسة الفقاهة", modes: ["content"], f: [], shia: true, note: "ar.lib.eshia.ir — البحث في نصوص آلاف الكتب" },
];
const XS_MODE = { content: "في المضمون", titles: "في أسماء الكتب", authors: "في المؤلفين" };
const XS_MATCH = [["smart", "ذكي (المتصل أولًا)"], ["exact", "عبارة مطابقة"], ["all", "كل الكلمات"], ["site", "ترتيب الموقع"]];

function openXSearch(o = {}) { const t = Tabs.open("xsearch", "xsearch", "البحث الخارجي", renderXSearch, o); if (o.q && t.onData) t.onData(o); return t; }

function renderXSearch(t) {
  const st = t.data;
  st.src = st.src || pref("xs_src", "shamela"); st.mode = st.mode || "content"; st.match = st.match || pref("xs_match", "smart");
  st.q = st.q || ""; st.f = st.f || {}; st.items = []; st.page = 1;
  t.onData = d => { if (d.q != null) { st.q = d.q; draw(); run(true); } };
  const S0 = () => XS_SRC.find(s => s.k === st.src) || XS_SRC[0];
  const draw = () => {
    const s = S0(); if (!s.modes.includes(st.mode)) st.mode = s.modes[0];
    t.view.innerHTML = `<div class="pad xs"><div class="row" style="margin-bottom:10px"><h1 style="margin:0" class="grow">البحث الخارجي</h1><span class="muted small">${esc(s.note)}</span></div>
      <div class="xsrc" id="xsrc"></div>
      <div class="card" style="margin-top:10px"><div class="row"><input class="in grow" id="xq" style="font-size:17px" placeholder="${st.mode === "authors" ? "اسم المؤلف…" : st.mode === "titles" ? "اسم الكتاب…" : "كلمات البحث… («عبارة بين علامتي تنصيص» تبقى متصلة)"}" value="${esc(st.q)}">
        <button class="btn pri" id="xgo">${ic("search")} بحث</button></div>
        <div class="row" style="margin-top:8px"><div class="seg" id="xmode">${["content", "titles", "authors"].map(m => `<div data-m="${m}" class="${s.modes.includes(m) ? "" : "dis"}" title="${s.modes.includes(m) ? "" : "هذا المصدر لا يتيح هذا النوع من البحث"}">${XS_MODE[m]}</div>`).join("")}</div>
          <div class="seg" id="xmatch">${XS_MATCH.map(([k, l]) => `<div data-k="${k}">${l}</div>`).join("")}</div></div>
        <div class="row" id="xf" style="margin-top:8px"></div></div>
      <div class="row" style="margin:10px 2px"><b id="xtot" class="grow"></b><button class="btn sm ghost" id="xsend" title="أرسل كلمات البحث إلى بحث مكتبتي">${ic("search", 14)} في مكتبتي</button></div>
      <div class="list" id="xl"></div><div id="xmore"></div></div>`;
    const bar = $("#xsrc", t.view);
    const grp = (label, list) => { bar.appendChild(el(`<span class="muted small" style="margin-inline-start:6px">${label}</span>`)); list.forEach(x => { const d = el(`<div class="chip${x.k === st.src ? " on" : ""}">${esc(x.name)}</div>`); d.onclick = () => { st.src = x.k; setPref("xs_src", x.k); st.f = {}; st.items = []; draw(); if (st.q) run(true); }; bar.appendChild(d); }); };
    grp("المكتبات:", XS_SRC.filter(x => !x.shia)); grp("الشيعية:", XS_SRC.filter(x => x.shia));
    $$("#xmode > div", t.view).forEach(d => { d.classList.toggle("on", d.dataset.m === st.mode); d.onclick = () => { if (d.classList.contains("dis")) return toast(d.title); st.mode = d.dataset.m; draw(); if (st.q) run(true); }; });
    $$("#xmatch > div", t.view).forEach(d => { d.classList.toggle("on", d.dataset.k === st.match); d.onclick = () => { st.match = d.dataset.k; setPref("xs_match", st.match); $$("#xmatch > div", t.view).forEach(x => x.classList.toggle("on", x === d)); if (st.q) run(true); }; });
    $("#xmatch", t.view).style.display = st.mode === "content" ? "" : "none";
    const xf = $("#xf", t.view);
    const fb = (key, label, fn) => { if (!s.f.includes(key)) return; const v = st.f[key]; const b = el(`<button class="btn sm${v ? " pri" : ""}">${label}: ${esc(v ? v.name : "الكل")} ▾</button>`); b.onclick = fn; xf.appendChild(b); if (v) { const x = el(`<button class="btn sm ghost">✕</button>`); x.onclick = () => { delete st.f[key]; draw(); if (st.q) run(true); }; xf.appendChild(x); } };
    fb("author", "المؤلف", () => pickAuthor());
    fb("cat", "القسم", () => pickCat());
    fb("lib", "المكتبة", () => pickLib());
    if (st.f.book) fb("book", "الكتاب", () => { });
    if (!xf.children.length) xf.style.display = "none";
    const go = () => { st.q = $("#xq", t.view).value.trim(); run(true); };
    $("#xgo", t.view).onclick = go;
    $("#xq", t.view).addEventListener("keydown", e => { if (e.key === "Enter") go(); });
    $("#xsend", t.view).onclick = () => openSearch({ q: st.q, run: true, fresh: true });
    show();
  };

  // ---------------------------------------------------------------- التصفية
  const pickAuthor = async () => {
    const q = await ask("التصفية بالمؤلف", "اكتب جزءًا من اسم المؤلف (مثل: ابن رشد)", st.q && st.mode === "authors" ? st.q : ""); if (!q) return;
    let items = [];
    try {
      if (st.src === "aljam3") items = ((await mcp("list_authors", { q, per_page: 50 })).authors || []).map(a => ({ label: a.name + (a.books_count ? `  (${arNum(a.books_count)} كتابًا)` : ""), value: { id: a.id, name: a.name } }));
      else items = (await api("x/turath/authors?q=" + encodeURIComponent(q))).map(a => ({ label: a.line + `  (${arNum(a.books)} كتابًا)`, value: { id: a.id, name: a.name, line: a.line } }));
    } catch (e) { return fail(e); }
    if (!items.length) return toast("لا مؤلف بهذا الاسم");
    const v = await pick("اختر المؤلف (تمييز المتشابهين بسنة الوفاة)", items); if (v == null) return;
    st.f.author = v; draw(); if (st.q || st.mode !== "content") run(true);
  };
  const pickCat = async () => {
    let items = [];
    try {
      if (st.src === "aljam3") items = ((await mcp("list_categories", {})).categories || []).map(c => ({ label: c.name, value: { id: c.id, name: c.name } }));
      else if (st.src === "golden") items = ((await gsGet(GS + "/guest/category")).data || []).filter(c => c.status !== false).map(c => ({ label: `${c.categoryname}  (${arNum(c.books_count)})`, value: { id: c.categoryid, name: c.categoryname } }));
      else if (st.src === "ketab") items = ((await pxj(KTB + "/categories")).data || []).map(c => ({ label: c.name, value: { id: c.id, name: c.name } }));
      else items = (await api("x/turath/cats")).map(c => ({ label: `${c.name}  (${arNum(c.books)})`, value: { id: c.id, name: c.name } }));
    } catch (e) { return fail(e); }
    const v = await pick("القسم", items); if (v == null) return;
    st.f.cat = v; draw(); if (st.q || st.mode === "titles") run(true);
  };
  const pickLib = async () => {
    try { const l = (await mcp("list_libraries", {})).libraries || []; const v = await pick("المكتبة", l.map(x => ({ label: x.name, value: { id: x.id, name: x.name } }))); if (v != null) { st.f.lib = v; draw(); if (st.q) run(true); } } catch (e) { fail(e); }
  };

  // ---------------------------------------------------------------- الجلب
  const run = async reset => {
    if (reset) { st.items = []; st.page = 1; st.more = false; st.total = ""; st.err = ""; }
    const q = st.q;
    if (!q && !(st.mode === "titles" && (st.f.cat || st.f.author)) && !(st.mode === "content" && st.f.book)) { show(); return; }
    st.loading = true; show();
    const seq = st.seq = (st.seq || 0) + 1;
    try {
      const smart = st.mode === "content" && st.match !== "site";
      const rounds = smart && reset && !["archive", "safahat", "eshia", "golden"].includes(st.src) ? 3 : 1;
      const keep = x => st.mode !== "content" || st.match === "smart" || st.match === "site" ? true : st.match === "exact" ? phraseScore(x.snip + " " + x.title, q) >= 10000 : phraseScore(x.snip + " " + x.title, q) >= 1000;
      for (let r = 0; r < rounds; r++) {
        let res;
        try { res = await xsFetch(st, q, st.page); }
        catch (e) { if (r > 0 || st.items.length) { st.more = false; break; } throw e; }
        if (seq !== st.seq) return;
        st.total = res.total || st.total; st.more = res.more; st.page++;
        st.items = st.items.concat(res.items.filter(keep));
        if (smart) { const sc = new Map(st.items.map(x => [x, phraseScore(x.snip + " " + x.title, q)])); st.items.sort((a, b) => sc.get(b) - sc.get(a)); }
        st.loading = r + 1 < rounds && res.more; show(); // تظهر النتائج دفعة دفعة
        if (!res.more) break;
      }
    } catch (e) { if (seq !== st.seq) return; st.err = e.message || String(e); if (e.keep) st.items = st.items.concat(e.keep); }
    st.loading = false; show();
  };
  const show = () => {
    const l = $("#xl", t.view); if (!l) return;
    l.innerHTML = "";
    $("#xtot", t.view).textContent = st.items.length ? arNum(st.items.length) + " نتيجة معروضة" + (st.total ? " — " + st.total : "") : "";
    if (st.err && st.items.length) l.appendChild(el(`<div class="card" style="margin-bottom:10px;line-height:1.9">${esc(st.err)}</div>`));
    if (!st.items.length && !st.loading) l.innerHTML = `<div class="empty">${st.err ? `<span class="err">${esc(st.err)}</span><br><button class="btn sm" id="xre">أعد المحاولة</button>` : st.q ? "لا نتائج. جرّب «كل الكلمات» أو مصدرًا آخر." : "اختر المكتبة، واكتب ما تبحث عنه. الافتراضي: البحث الذكي يبدأ بالعبارة المتصلة كما كتبتها ثم الأقرب فالأقرب."}</div>`;
    if ($("#xre", l)) $("#xre", l).onclick = () => run(true);
    const terms = xWords(st.q);
    st.items.forEach((x, idx) => {
      const d = el(`<div class="li" data-i="${idx}"><b>${esc(x.title)}</b><span>${esc(x.sub || "")}</span>${x.snip ? `<div class="xsnip">${x.html ? x.snip : esc(x.snip)}</div>` : ""}</div>`);
      if (x.snip && !x.html) highlight($(".xsnip", d), terms);
      d.onclick = () => x.open();
      if (x.menu) d.oncontextmenu = e => { e.preventDefault(); menu(e.clientX, e.clientY, x.menu()); };
      l.appendChild(d);
    });
    const m = $("#xmore", t.view); m.innerHTML = "";
    if (st.loading) m.innerHTML = `<div class="empty"><span class="spin"></span> جارٍ البحث…</div>`;
    else if (st.more && st.items.length) { const b = el(`<div class="empty"><button class="btn">المزيد</button></div>`); $("button", b).onclick = () => run(false); m.appendChild(b); }
  };
  t.xsetBook = (id, name) => { st.f.book = { id, name }; st.mode = "content"; draw(); if (st.q) run(true); };
  t.xsetAuthor = (a) => { st.f.author = a; draw(); run(true); };
  draw();
  if (st.q) run(true);
}

// ------------------------------------------------------------------ جلب دفعة من مصدر
const KTB = "https://backend.ketabonline.com/api/v2";
const stripH = s => String(s || "").replace(/<[^>]+>/g, " ").replace(/&nbsp;/g, " ").replace(/&quot;/g, '"').replace(/&amp;/g, "&").replace(/\s+/g, " ").trim();
async function gsGet(url, tries = 3) {
  let last;
  for (let i = 0; i < tries; i++) {
    try { return await pxj(url); } catch (e) { last = e; await new Promise(r => setTimeout(r, 900 * (i + 1))); }
  }
  throw new Error("الشاملة الذهبية لم تُجب (" + (last && last.message) + ") — أعد المحاولة بعد قليل");
}
const gsList = r => Array.isArray(r.data) ? r.data : (r.data && r.data.data) || [];
// صيغ بديلة لاسم المؤلف أو الكتاب: بلا همزات، وبلا «ال»، وأطول كلمة — كي لا يضيع البحث بفرق إملائي
function nameVariants(q) {
  const v = [q], plain = q.replace(/[أإآ]/g, "ا").replace(/ى/g, "ي").replace(/ة(\s|$)/g, "ه$1");
  if (plain !== q) v.push(plain);
  const words = q.split(/\s+/).filter(w => w.length > 2);
  if (words.length > 1) v.push(words.sort((a, b) => b.length - a.length)[0]);
  return [...new Set(v)];
}

async function xsFetch(st, q, pg) {
  const f = st.f, src = st.src, mode = st.mode, items = []; let total = "", more = false;
  const exactQ = st.match === "exact" && q.includes(" ") && !q.startsWith('"') ? `"${q}"` : q;
  if (src === "shamela" && mode === "content") {
    let form = "term=" + encodeURIComponent(exactQ) + "&page=" + pg;
    if (f.cat) form += "&aqsam%5B%5D=" + f.cat.id; if (f.author) form += "&authors%5B%5D=" + f.author.id; if (f.book) form += "&books%5B%5D=" + f.book.id;
    const h = await px("https://shamela.ws/ajax/search", form);
    for (const m of h.matchAll(/<article class="srch-result">([\s\S]*?)<\/article>/g)) {
      const a = m[1], href = (a.match(/href="(https:\/\/shamela\.ws\/book\/\d+\/\d+)"/) || [])[1] || "";
      const title = stripH((a.match(/<span class="text-primaryy">([\s\S]*?)<\/span>/) || [])[1]), author = stripH((a.match(/<span class="text-gray">\[([\s\S]*?)\]<\/span>/) || [])[1]);
      const ref = stripH((a.match(/srch-page-ref">([\s\S]*?)<\/span>/) || [])[1]), snip = stripH((a.match(/<span class="srch-snippet-text">([\s\S]*?)<\/span>\s*<button/) || [])[1]);
      const [bid, pid] = href.replace("https://shamela.ws/book/", "").split("/");
      items.push(xItem("sh", bid, pid, title, author + "  " + ref, snip, author));
    }
    more = items.length >= 10; total = "";
  } else if (src === "turath" && mode === "content") {
    let u = "https://api.turath.io/search?q=" + encodeURIComponent(exactQ) + "&ver=3&page=" + pg;
    if (f.cat && src === "turath") u += "&cat_id=" + f.cat.id; if (f.author) u += "&author_id=" + f.author.id; if (f.book) u += "&book_id=" + f.book.id;
    const r = await pxj(u);
    (r.data || []).forEach(x => {
      let meta = {}; try { meta = JSON.parse(x.meta || "{}"); } catch (e) { }
      const loc = (meta.vol && meta.vol !== "0" ? "ج " + meta.vol + "، " : "") + "ص " + meta.page, hd = meta.headings || [];
      items.push(xItem("tr", x.book_id, meta.page_id, meta.book_name, (meta.author_name || "") + "  •  " + loc + (hd.length ? "  •  " + hd[hd.length - 1] : ""), stripH(x.snip || x.text), meta.author_name));
    });
    total = arNum(r.count || 0) + " صفحة مطابقة"; more = pg * 10 < (r.count || 0) && (r.data || []).length > 0;
  } else if ((src === "shamela" || src === "turath") && mode !== "content") {
    if (mode === "authors") {
      (await api("x/turath/authors?q=" + encodeURIComponent(q))).forEach(a => items.push({ title: "✍ " + a.line, sub: arNum(a.books) + " كتابًا — اضغط: كتبه، أو حدده في البحث", open: () => authorMenu(st, a) }));
      if (!items.length) throw new Error("لا مؤلف بهذا الاسم في فهرس " + (src === "shamela" ? "الشاملة" : "تراث") + ". هذا الفهرس لكتب التراث (نحو ١٠ آلاف كتاب)، والمؤلفون المعاصرون مثل توفيق الحكيم وسيد قطب ليسوا فيه — جرّبهم في الذهبية أو صفحات أو جامع الكتب.");
    }
    else {
      let u = "x/turath/books?q=" + encodeURIComponent(q); if (f.cat) u += "&cat=" + f.cat.id; if (f.author) u += "&author=" + f.author.id;
      (await api(u)).forEach(b => items.push({ title: b.name, sub: b.author + "  •  " + b.cat + (b.pages ? "  •  " + arNum(b.pages) + " صفحة" : ""), open: () => turathBookDlg(b, src === "shamela" ? "المكتبة الشاملة" : "تراث") }));
    }
    total = arNum(items.length) + (items.length >= 120 ? "+" : "") + " نتيجة";
  } else if (src === "golden" && mode === "content") {
    // بحث حقيقي في نصوص كتب الذهبية: تُجلب قائمة كتب المؤلف أو القسم، وتُنزَّل وتُفتَّش (١٥ كتابًا في كل دفعة)
    if (!f.author && !f.cat && !f.book) throw new Error("الذهبية لا تتيح البحث في نصوص كل كتبها دفعة واحدة. اختر «المؤلف» أو «القسم» أعلاه، فأنزّل كتبه وأبحث في نصوصها هي — أو اختر «تراث» للبحث في نصوص كتب الشاملة (نحو ١٠ آلاف كتاب).");
    let list = [];
    if (f.book) list = [{ id: String(f.book.id), title: f.book.name }];
    else {
      let u = GS + "/guest/book?page=" + pg;
      if (f.author) u += "&filter%5Bauthor.authorname%5D=" + encodeURIComponent(f.author.gs || f.author.name);
      if (f.cat) u += "&filter%5Bcategories.categoryid%5D=" + f.cat.id;
      const r = await gsGet(u); list = gsList(r).map(b => ({ id: String(b.bookid), title: b.bookname }));
      more = !!(r.links && r.links.next);
      if (r.meta) total = "فُتّش " + arNum(Math.min(r.meta.to || 0, r.meta.total || 0)) + " من " + arNum(r.meta.total) + " كتابًا";
    }
    const r = await api("x/gs/search", { books: list, q });
    r.hits.forEach(h => items.push({ title: h.title, sub: "الشاملة الذهبية • ص " + h.label, snip: h.snip, open: () => openXPage("gsx", h.book, h.pno, h.title, f.author ? f.author.name : "") }));
    if (r.errors.length) total += " • تعذّر " + arNum(r.errors.length);
  } else if (src === "golden") {
    if (mode === "authors" && !f.author) {
      // المؤلفون المطابقون بوفياتهم أولًا (للتمييز بين المتشابهين: ابن رشد الجد والحفيد)، ثم كتبهم في الذهبية
      try { (await api("x/turath/authors?q=" + encodeURIComponent(q))).slice(0, 12).forEach(a => items.push({ title: "✍ " + a.line, sub: "اضغط لعرض كتبه في الشاملة الذهبية", open: () => { st.f.author = { id: a.id, name: a.name, gs: a.name }; st.q = a.name; renderXSearchRefresh(st); } })); } catch (e) { }
    }
    let list = [], used = "";
    const name = f.author ? (f.author.gs || f.author.name) : q;
    const field = mode === "authors" || f.author ? "author.authorname" : "bookname";
    for (const v of nameVariants(name || "")) {
      let u = GS + "/guest/book?page=" + pg;
      if (v) u += "&filter%5B" + field + "%5D=" + encodeURIComponent(v);
      if (f.author && mode === "titles" && q) u += "&filter%5Bbookname%5D=" + encodeURIComponent(q);
      if (f.cat) u += "&filter%5Bcategories.categoryid%5D=" + f.cat.id;
      const r = await gsGet(u); list = gsList(r); used = v;
      if (list.length || pg > 1) { more = !!(r.links && r.links.next) || (r.meta ? r.meta.current_page < r.meta.last_page : list.length >= 15); if (r.meta && r.meta.total != null) total = arNum(r.meta.total) + " كتابًا" + (used !== name ? ` (بالصيغة «${used}»)` : ""); break; }
    }
    list.forEach(b => { const it = { title: b.bookname, sub: `${arNum(b.counterview)} مشاهدة • ${arNum(b.counterdownload)} تنزيل`, gsid: b.bookid, open: () => goldenBook(b.bookid, { goldenAuthor: n => { st.f.author = { name: n, gs: n }; st.mode = "titles"; st.q = ""; renderXSearchRefresh(st); } }), menu: () => [["🔎 البحث في نص هذا الكتاب", () => { st.f = { book: { id: b.bookid, name: b.bookname } }; st.mode = "content"; renderXSearchRefresh(st); }]] }; items.push(it); });
    if (mode === "authors" || f.author) setTimeout(() => gsFillAuthors(), 50);
  } else if (src === "aljam3") {
    const a = { q, page: pg, per_page: 20 };
    if (f.cat) a.category_id = f.cat.id; if (f.author) a.author_id = f.author.id; if (f.book) a.book_id = f.book.id; if (f.lib) a.library_id = f.lib.id;
    if (mode === "content") {
      const r = await mcp("search", a);
      (r.results || []).forEach(x => { const bk = x.book || {}; items.push(xItem("aj", bk.id, x.file_id + ":" + x.page_number, bk.title, ((bk.author || {}).name || "") + "  •  " + ((bk.library || {}).name || "") + "  •  صفحة " + x.page_number, stripH(x.excerpt), (bk.author || {}).name)); });
      const p = r.pagination || {}; more = (p.next_page || 0) > 0; if (p.total != null) total = arNum(p.total) + " نتيجة";
    } else if (mode === "titles") {
      const r = await mcp("list_books", a);
      (r.books || []).forEach(bk => items.push({ title: bk.title, sub: ((bk.author || {}).name || "") + "  •  " + ((bk.category || {}).name || "") + "  •  " + arNum(bk.pages_count) + " صفحة", open: () => aljam3Book(bk.id), menu: () => [["🔎 البحث في هذا الكتاب", () => xTab().xsetBook(bk.id, bk.title)]] }));
      more = ((r.pagination || {}).next_page || 0) > 0;
    } else {
      const r = await mcp("list_authors", { q, page: pg, per_page: 20 });
      (r.authors || []).forEach(au => items.push({ title: "✍ " + au.name, sub: au.books_count ? arNum(au.books_count) + " كتابًا — اضغط لتحديده في البحث" : "اضغط لتحديده في البحث", open: () => { st.f.author = { id: au.id, name: au.name }; st.mode = "content"; renderXSearchRefresh(st); } }));
      more = ((r.pagination || {}).next_page || 0) > 0;
    }
  } else if (src === "ketab") {
    const u = mode === "authors" ? KTB + "/authors?q=" + encodeURIComponent(q) + "&page=" + pg : KTB + "/books?" + (q ? "q=" + encodeURIComponent(q) + "&" : "") + (f.cat ? "categories%5B%5D=" + f.cat.id + "&" : "") + "page=" + pg;
    const r = await pxj(u);
    (r.data || []).forEach(x => {
      if (mode === "authors") items.push({ title: "✍ " + stripH(x.name), sub: stripH(x.long_name).slice(0, 120), open: () => { st.mode = "titles"; st.q = stripH(x.name); renderXSearchRefresh(st); } });
      else { if (JSON.stringify(x.services || "").includes("translation")) return; const an = ((x.authors || [])[0] || {}).name || ""; items.push({ title: stripH(x.title), sub: (an || "جامع الكتب الإسلامية") + (x.pages_count ? "  •  " + arNum(x.pages_count) + " صفحة" : ""), open: () => ketabBookDlg(x.id, stripH(x.title), an) }); }
    });
    const m = r.meta || {}; more = m.current_page ? m.current_page < m.last_page : (r.data || []).length >= 10; if (m.total != null) total = arNum(m.total) + " نتيجة";
  } else if (src === "safahat" && mode === "authors") {
    (await api("x/hw/authors?q=" + encodeURIComponent(q))).forEach(a => items.push({ title: "✍ " + a.name, sub: (a.match ? "" : "ورد في نتائج البحث • ") + "اضغط: كتبه، أو البحث في نصوص كتبه", open: () => menu(innerWidth / 2, innerHeight / 3, [["🔎 البحث في نصوص كتبه", () => { st.f.author = { id: a.id, name: a.name }; st.mode = "content"; renderXSearchRefresh(st); }], ["📚 كتبه", () => api("open", { url: "https://www.safahat.org/contributors/" + a.id + "/" })]]) }));
    if (!items.length) throw new Error("لا كاتب بهذا الاسم في صفحات");
  } else if (src === "safahat" && mode === "content") {
    if (!f.author) {
      (await api("x/hw/authors?q=" + encodeURIComponent(q.split(/\s+/).slice(0, 2).join(" ")))).slice(0, 8).forEach(a => items.push({ title: "✍ " + a.name, sub: "اختره لأبحث عن «" + q + "» في نصوص كتبه", open: () => { st.f.author = { id: a.id, name: a.name }; renderXSearchRefresh(st); } }));
      throw Object.assign(new Error("صفحات لا تتيح البحث في نصوص كل كتبها دفعة واحدة (بحثها في العناوين والوصف فقط). اختر «المؤلف» أعلاه، فأبحث داخل كتبه فصلًا فصلًا."), { keep: items.slice() });
    }
    const r = await api("x/hw/inauthor?id=" + f.author.id + "&q=" + encodeURIComponent(q));
    r.hits.forEach(h => items.push({ title: h.btitle + " — " + h.title, sub: f.author.name, snip: h.snip, open: () => openXPage("hw", h.book, h.chapter, h.btitle, f.author.name) }));
    total = "فُتّش " + arNum(r.books) + " من " + arNum(r.total) + " كتابًا للمؤلف";
  } else if (src === "safahat") {
    const kind = mode === "titles" ? "title" : "keyword";
    const doc = parseHtml(await px("https://www.safahat.org/search/" + kind + "/" + encodeURIComponent(q) + "/" + (pg > 1 ? pg + "/" : "")));
    const seen = new Set();
    $$("a[href*='/books/']", doc).forEach(a => {
      const m = (a.getAttribute("href") || "").match(/\/books\/(\d+)\/?$/); if (!m || seen.has(m[1])) return; seen.add(m[1]);
      const li = a.closest("li") || a.parentElement; const au = li ? $("a[href*='/contributors/']", li) : null;
      const title = a.textContent.trim(); if (!title) return;
      items.push({ title, sub: (au ? au.textContent.trim() : "") + (mode === "content" ? "  •  اضغط لعرض مواضع «" + q + "» داخل الكتاب" : ""), open: () => mode === "content" ? hwInBook(m[1], title, q) : (safahatBook({ id: m[1], title }, null)) });
    });
    more = !!$("a[rel=next], .pagination a.next", doc);
    total = arNum(items.length) + " كتابًا" + (mode === "content" ? " فيها كلمتك" : "");
  } else if (src === "archive") {
    const term = exactQ;
    if (mode === "content") {
      const fm = { mediatype: { texts: "inc" }, language: { Arabic: "inc" } };
      const u = "https://archive.org/services/search/beta/page_production/?service_backend=fts&user_query=" + encodeURIComponent(term) + "&hits_per_page=20&page=" + pg + "&filter_map=" + encodeURIComponent(JSON.stringify(fm));
      const r = await pxj(u); const hits = ((r.response || {}).body || {}).hits || {};
      (hits.hits || []).forEach(h => {
        const fl = h.fields || {}, one = x => Array.isArray(x) ? x.slice(0, 2).join("، ") : (x || "");
        const hl = ((h.highlight || {}).text || []).slice(0, 2).map(s => esc(s).replace(/\{\{\{/g, "<mark>").replace(/\}\}\}/g, "</mark>")).join(" … ");
        items.push({ title: one(fl.title), sub: one(fl.creator), snip: hl, html: true, open: () => archiveBook(fl.identifier, one(fl.title), one(fl.creator)) });
      });
      total = arNum(hits.total || 0) + " كتابًا"; more = pg * 20 < (hits.total || 0);
    } else {
      const fq = mode === "authors" ? `creator:(${term})` : `title:(${term})`;
      const u = "https://archive.org/advancedsearch.php?q=" + encodeURIComponent(fq + " AND mediatype:texts") + ["identifier", "title", "creator", "date", "downloads"].map(x => "&fl%5B%5D=" + x).join("") + "&rows=25&page=" + pg + "&output=json";
      const r = (await pxj(u)).response; const one = x => Array.isArray(x) ? x.slice(0, 2).join("، ") : (x || "");
      (r.docs || []).forEach(b => items.push({ title: one(b.title), sub: one(b.creator) + (b.date ? " • " + String(b.date).slice(0, 4) : "") + " • " + arNum(b.downloads) + " تنزيل", open: () => archiveBook(b.identifier, one(b.title), one(b.creator)) }));
      total = arNum(r.numFound) + " نتيجة"; more = pg * 25 < r.numFound;
    }
  } else if (src === "eshia") {
    const doc = parseHtml(await pxRetry("https://ar.lib.eshia.ir/search?query=" + encodeURIComponent(q) + "&page=" + pg));
    $$("a[href*='?highlight=']", doc).forEach(a => {
      const href = a.getAttribute("href"), txt = a.textContent.replace(/\s+/g, " ").trim();
      const m = txt.match(/اسم الكتاب\s*:\s*(.+?)\s*[،,]\s*المجلد\s*:\s*(\S+)\s*[،,]\s*الصفحة\s*:\s*(\S+)/);
      const pv = a.parentElement && $(".preview", a.parentElement) ? $(".preview", a.parentElement).textContent : "";
      items.push({ title: m ? m[1] : txt.slice(0, 100), sub: m ? "المجلد " + m[2] + " • الصفحة " + m[3] : "", snip: pv.trim().slice(0, 400), open: () => api("open", { url: "https://ar.lib.eshia.ir" + href.split("?")[0] }) });
    });
    more = items.length >= 10;
  }
  // أسماء الكتب والمؤلفين: ما فيه كل كلماتك أولًا، ويُستبعد ما لا يحويها (توفيق ≠ تدقيق)
  const filt = items.filter(x => mode === "titles" || String(x.title).startsWith("✍"));
  if ((mode === "titles" || mode === "authors") && q && filt.length && !(src === "golden" && mode === "titles" && f.author && !q)) {
    const sc = new Map(items.map(x => [x, filt.includes(x) ? phraseScore(x.title, q) : 99999]));
    const good = items.filter(x => sc.get(x) >= 1000);
    if (good.length) { const dropped = items.length - good.length; good.sort((a, b) => sc.get(b) - sc.get(a)); items.length = 0; items.push(...good); if (dropped) total = (total ? total + " — " : "") + "أُخفي " + arNum(dropped) + " لا يحوي كل كلماتك"; }
  }
  return { items, total, more };
}
async function pxRetry(url, form, tries = 3) {
  let last;
  for (let i = 0; i < tries; i++) { try { return await px(url, form); } catch (e) { last = e; await new Promise(r => setTimeout(r, 1200 * (i + 1))); } }
  throw new Error(/500|502|503|504/.test(String(last && last.message)) ? "الموقع نفسه أجاب بخطأ داخلي (" + String(last.message).match(/5\d\d/)[0] + ") — العطل من جهته؛ أعد المحاولة بعد قليل" : (last && last.message) || "تعذر الوصول");
}
function xTab() { return Tabs.list.find(t => t.key === "xsearch"); }
function renderXSearchRefresh(st) { const t = xTab(); if (t) renderXSearch(t); }
function authorMenu(st, a) {
  menu(innerWidth / 2, innerHeight / 3, [["🔎 حدده في البحث في المضمون", () => { st.f.author = { id: a.id, name: a.name }; st.mode = "content"; renderXSearchRefresh(st); }],
    ["📚 كتبه", () => { st.f.author = { id: a.id, name: a.name }; st.mode = "titles"; st.q = ""; renderXSearchRefresh(st); }]]);
}

// عنصر نتيجة في المضمون: يُفتح نصه داخل البرنامج
function xItem(src, book, page, title, sub, snip, author) {
  return { title: title || "", sub, snip, open: () => openXPage(src, book, page, title, author), menu: () => [["📖 افتح الصفحة", () => openXPage(src, book, page, title, author)], ["🔎 البحث في هذا الكتاب فقط", () => xTab().xsetBook(book, title)], ["⬇ استورد الكتاب كاملًا", () => xImport(src, book, title, author)]] };
}
async function xImport(src, book, title, author) {
  if (src === "kt") return ketabBookDlg(book, title, author);
  if (src === "aj") return aljam3Book(book);
  if (src === "gs") { // الذهبية أولًا (EPUB)، وإلا من تراث
    try { const l = gsList(await gsGet(GS + "/guest/book?page=1&filter%5Bbookname%5D=" + encodeURIComponent(title))); const hit = l.find(b => norm(b.bookname) === norm(title)) || l[0]; if (hit) return goldenBook(hit.bookid, null); } catch (e) { }
  }
  const c = await chooseCat(); if (c == null) return;
  await api("x/import/turath", Object.assign({ id: +book, title, author: author || "", via: src === "sh" ? "المكتبة الشاملة" : src === "gs" ? "الشاملة الذهبية" : "تراث" }, c)); watchJobs(); toast("يُنزَّل ويُستورد بفهرسه…");
}
function turathBookDlg(b, via) {
  const d = modal(`<h3>${esc(b.name)}</h3><div style="line-height:2">المؤلف: <b>${esc(b.author)}</b><br>القسم: ${esc(b.cat)}<br>${b.pages ? arNum(b.pages) + " صفحة" : "عدد الصفحات يظهر بعد التنزيل"}${b.pdf ? " • له نسخة مصوّرة" : ""}</div>
    <div class="acts"><button class="btn pri" id="ti">${ic("import")} استيراد إلى مكتبتي (بفهرسه)</button><button class="btn" id="ts">🔎 البحث فيه</button><button class="btn" id="tr">قراءته هنا</button><button class="btn" id="tw">صفحته في الموقع</button><button class="btn" id="tn">إغلاق</button></div>`);
  $("#ti", d).onclick = async () => { closeModal(); const c = await chooseCat(b.cat); if (c == null) return; await api("x/import/turath", Object.assign({ id: b.id, title: b.name, author: b.author.replace(/\s*\(ت.*\)$/, ""), via }, c)); watchJobs(); toast("يُنزَّل ويُستورد…"); };
  $("#ts", d).onclick = () => { closeModal(); const t = xTab(); if (t) { t.data.src = "turath"; t.xsetBook(b.id, b.name); } };
  $("#tr", d).onclick = () => { closeModal(); openXPage("tr", b.id, 1, b.name, b.author); };
  $("#tw", d).onclick = () => api("open", { url: "https://app.turath.io/book/" + b.id });
  $("#tn", d).onclick = closeModal;
}
async function ketabBookDlg(id, title, author) {
  let info = {}; try { info = (await pxj(KTB + "/books/" + id)).data || {}; } catch (e) { }
  const d = modal(`<h3>${esc(title)}</h3><div style="line-height:2">${author ? "المؤلف: <b>" + esc(author) + "</b><br>" : ""}${info.pages_count ? arNum(info.pages_count) + " صفحة • " + arNum(info.parts_count || 1) + " جزء<br>" : ""}<span class="muted">${esc(stripH(info.description || "").slice(0, 400))}</span></div>
    <div class="acts"><button class="btn pri" id="ki">${ic("import")} استيراد إلى مكتبتي (بفهرسه)</button><button class="btn" id="kw">صفحته في الموقع</button><button class="btn" id="kn">إغلاق</button></div>`);
  $("#ki", d).onclick = async () => { closeModal(); const c = await chooseCat(); if (c == null) return; await api("x/import/ketab", Object.assign({ id, title, author }, c)); watchJobs(); toast("تُجلب الصفحات والفهرس…"); };
  $("#kw", d).onclick = () => api("open", { url: "https://ketabonline.com/ar/books/" + id });
  $("#kn", d).onclick = closeModal;
}

// ------------------------------------------------------------------ مواضع الكلمة داخل كتاب من صفحات (هنداوي)
async function hwInBook(id, title, q) {
  const d = modal(`<h3>«${esc(q)}» في: ${esc(title)}</h3><div id="hwr"><div class="empty"><span class="spin"></span> تُقرأ فصول الكتاب…</div></div><div class="acts"><button class="btn" id="hwi">${ic("import")} استيراد الكتاب (EPUB)</button><button class="btn" id="hwn">إغلاق</button></div>`, true);
  $("#hwn", d).onclick = closeModal;
  $("#hwi", d).onclick = () => { closeModal(); safahatBook({ id, title }, null); };
  try {
    const r = await api("x/hw/inbook?id=" + id + "&q=" + encodeURIComponent(q));
    const box = $("#hwr", d); box.innerHTML = `<div class="muted small" style="margin-bottom:8px">${arNum(r.hits.length)} موضعًا في ${arNum(r.chapters)} فصلًا — مرتبة: العبارة المتصلة أولًا</div>`;
    r.hits.forEach(h => { const x = el(`<div class="li"><b>${esc(h.title)}</b><div class="xsnip">${esc(h.snip)}</div></div>`); highlight($(".xsnip", x), xWords(q)); x.onclick = () => { closeModal(); openXPage("hw", id, h.chapter, title, ""); }; box.appendChild(x); });
    if (!r.hits.length) box.innerHTML = `<div class="empty">لم أجد الكلمة في نص الفصول (قد تكون في الحواشي أو بصيغة أخرى).</div>`;
  } catch (e) { $("#hwr", d).innerHTML = `<div class="empty err">${esc(e.message)}</div>`; }
}

// ------------------------------------------------------------------ قراءة صفحة من مصدر خارجي داخل البرنامج
function openXPage(src, book, page, title, author) {
  const key = "xp:" + src + ":" + book;
  const t = Tabs.open("xpage", key, "🌐 " + (title || "صفحة"), tab => drawXPage(tab), { src, book, page, title, author });
  if (t.data.page !== page) { t.data.page = page; drawXPage(t); }
  return t;
}
async function drawXPage(t) {
  const st = t.data;
  t.view.innerHTML = `<div class="pad"><div class="row" style="margin-bottom:10px"><h2 style="margin:0" class="grow" id="xpt">${esc(st.title || "")}</h2>
    <button class="btn sm" id="xpp">السابقة ‹</button><button class="btn sm" id="xpn">› التالية</button><button class="btn sm" id="xpi">${ic("import", 14)} استيراد الكتاب</button><button class="btn sm" id="xpq">إلى التحقيق</button><button class="btn sm ghost" id="xpw">في الموقع</button></div>
    <div class="muted small" id="xpl"></div><div class="page" id="xpb" style="margin-top:10px"><div class="empty"><span class="spin"></span></div></div></div>`;
  let r;
  try { r = await api(`x/xpage?src=${st.src}&book=${encodeURIComponent(st.book)}&page=${encodeURIComponent(st.page)}`); }
  catch (e) { $("#xpb", t.view).innerHTML = `<div class="empty err">${esc(e.message)}</div>`; return; }
  if (r.title && !st.title) { st.title = r.title; Tabs.title(t, "🌐 " + r.title); $("#xpt", t.view).textContent = r.title; }
  $("#xpl", t.view).textContent = (st.author ? st.author + " • " : "") + (r.loc || "");
  $("#xpb", t.view).innerHTML = r.body.split("\n").filter(s => s.trim()).map(p => `<p>${esc(p)}</p>`).join("") + (r.foot ? `<div class="foot">${r.foot.split("\n").map(p => `<p>${esc(p)}</p>`).join("")}</div>` : "");
  const xt = Tabs.list.find(x => x.key === "xsearch"); if (xt && xt.data.q) highlight($("#xpb", t.view), xWords(xt.data.q));
  $("#xpp", t.view).disabled = !r.prev; $("#xpn", t.view).disabled = !r.next;
  $("#xpp", t.view).onclick = () => { st.page = r.prev; drawXPage(t); };
  $("#xpn", t.view).onclick = () => { st.page = r.next; drawXPage(t); };
  $("#xpw", t.view).onclick = () => api("open", { url: r.url });
  $("#xpi", t.view).onclick = () => st.src === "hw" ? safahatBook({ id: st.book, title: st.title }, null) : xImport(st.src, st.book, st.title, st.author);
  $("#xpq", t.view).onclick = () => openTahqiq(r.body.slice(0, 3000));
}

// أسماء المؤلفين لكتب الذهبية (القائمة لا تحملها، فتُجلب من صفحة كل كتاب)
async function gsFillAuthors() {
  const t = xTab(); if (!t) return;
  const todo = t.data.items.filter(x => x.gsid && !x.au).slice(0, 30);
  for (let i = 0; i < todo.length; i += 4) {
    await Promise.all(todo.slice(i, i + 4).map(async x => { try { const d = (await gsGet(GS + "/guest/book/" + x.gsid, 2)).data || {}; x.au = ((d.author || [])[0] || {}).authorname || ""; x.sub = (x.au ? "✍ " + x.au + " • " : "") + x.sub + (d.fileurl ? "" : d.booklink ? " • رابط خارجي" : ""); } catch (e) { x.au = " "; } }));
    $$("#xl .li[data-i]", t.view).forEach(d => { const x = t.data.items[+d.dataset.i]; if (x && x.au) { const sp = $("span", d); if (sp) sp.textContent = x.sub; } });
  }
}
