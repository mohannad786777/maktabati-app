"use strict";
// مصادر الكتب: صفحات أصلية للبحث والتنزيل (الشاملة الذهبية، الجامع، صفحات، أرشيف الإنترنت، مدرسة الفقاهة)، والمواقع المحمية تُفتح في المتصفح

async function px(url, form) {
  const r = await fetch("/api/proxy?url=" + encodeURIComponent(url) + (form ? "&form=" + encodeURIComponent(form) : ""));
  if (!r.ok) throw new Error("الموقع أجاب بالرمز " + r.status);
  return r.text();
}
async function pxj(url) { return JSON.parse(await px(url)); }
const mcp = (tool, args) => api("mcp", { url: "https://aljam3.com/mcp", tool, args });
const parseHtml = s => new DOMParser().parseFromString(s, "text/html");

function openSources() { Tabs.open("sources", "sources", "مصادر الكتب", renderSources); }
function renderSources(t) {
  const card = (name, desc, tag, fn) => { const d = el(`<div class="card"><b>${esc(name)} <span class="tag${tag === "في المتصفح" ? " web" : ""}">${esc(tag)}</span></b><p>${esc(desc)}</p></div>`); d.onclick = fn; return d; };
  const web = (url, msg) => () => { api("open", { url }); toast(msg || "فُتح في المتصفح؛ بعد التنزيل اختر «من مجلد التنزيلات»", 5000); };
  const xs = (src, mode) => () => { const x = openXSearch({}); x.data.src = src; x.data.mode = mode || "titles"; x.data.f = {}; renderXSearch(x); };
  t.view.innerHTML = `<div class="pad"><h1>مصادر الكتب</h1><div class="muted" style="margin-bottom:6px">ابحث بالكتاب أو المؤلف أو القسم، واستورد مباشرة إلى القسم الذي تختاره — EPUB أولًا متى وُجد، ثم Word ثم PDF. ما يُفتح في المتصفح يُنزَّل إلى مجلد التنزيلات، ثم تستورده من «من مجلد التنزيلات».</div>
    <h2>المكتبات الكبرى (نصوص بفهارسها)</h2><div class="src" id="s1"></div><h2>الكتب المصوّرة (PDF) والتعرف الضوئي</h2><div class="src" id="s3"></div>
    <h2>مواقع أخرى تسمح بالتنزيل</h2><div class="src" id="s5"></div><h2>ما نزّلته</h2><div class="src" id="s4"></div><h2>مكتبات شيعية (تسمح بالقراءة أو التنزيل)</h2><div class="src" id="s2"></div></div>`;
  const s1 = $("#s1", t.view), s2 = $("#s2", t.view), s3 = $("#s3", t.view), s4 = $("#s4", t.view), s5 = $("#s5", t.view);
  s1.appendChild(card("المكتبة الشاملة", "كل كتب الشاملة (نحو ١٠ آلاف): بحث بالكتاب والمؤلف (بوفياته) والقسم، واستيراد الكتاب كاملًا بأجزائه وأرقام صفحاته وفهرسه.", "داخل البرنامج", xs("shamela", "titles")));
  s1.appendChild(card("الشاملة الذهبية", "نحو ٣٥ ألف كتاب EPUB: بحث باسم الكتاب أو المؤلف أو في المضمون، وتصفية بالأقسام، واستيراد مباشر بفهرسه.", "داخل البرنامج", () => openGolden()));
  s1.appendChild(card("تراث", "كتب التراث كاملة بفهارسها (turath.io): بحث بالكتاب والمؤلف والقسم، واستيراد.", "داخل البرنامج", xs("turath", "titles")));
  s1.appendChild(card("الجامع", "الشاملة الوقفية والمكتبة الوقفية ومكتبة المسجد النبوي: نص مربوط بالمصوّر صفحة بصفحة. تصفية بالقسم والمكتبة.", "داخل البرنامج", () => openAljam3()));
  s1.appendChild(card("جامع الكتب الإسلامية", "ketabonline.com: عشرات الآلاف من الكتب؛ بحث بالكتاب والمؤلف والقسم، واستيراد بالأجزاء والفهرس.", "داخل البرنامج", xs("ketab", "titles")));
  s1.appendChild(card("صفحات (مؤسسة هنداوي)", "safahat.org (موقع هنداوي الجديد): آلاف الكتب المصرّح بتحميلها EPUB وPDF؛ بحث بالعنوان والمؤلف وفي المضمون.", "داخل البرنامج", () => openSafahat()));
  s1.appendChild(card("مستودع الشاملة القديمة", "كتب الشاملة 3 (bok في ملفات rar، وEPUB) من old.shamela.ws.", "في المتصفح", web("https://old.shamela.ws/")));
  s3.appendChild(card("أرشيف الإنترنت", "ملايين الكتب المصوّرة ومنها عربية كثيرة: بحث بالعنوان والمؤلف والموضوع وداخل النص، واستيراد النص المستخرج أو حفظ PDF.", "داخل البرنامج", () => openArchive()));
  s3.appendChild(card("أدوات العربية (arabi.tools)", "تفريغ المصوّر إلى Word على الإنترنت؛ والبرنامج يلتقط الملف من مجلدك ويصلحه (الأسطر والحواشي والآيات) ويضعه في قسم للمراجعة.", "أداة", () => arabiDialog()));
  s3.appendChild(card("التعرف الضوئي على كتاب مصوّر", "حوّل PDF مصوّرًا إلى كتاب نصي بفهرس وحواشٍ (Tesseract المفتوح المصدر على حاسوبك).", "أداة", () => ocrDialog()));
  s5.appendChild(card("مكتبة المصطفى الإلكترونية", "مكتبة قديمة كبيرة لكتب التراث المصوّرة PDF.", "في المتصفح", web("https://www.al-mostafa.com/")));
  s5.appendChild(card("مكتبة الألوكة", "كتب ورسائل علمية للتنزيل (PDF وWord).", "في المتصفح", web("https://www.alukah.net/library/")));
  s5.appendChild(card("صيد الفوائد — الكتب", "كتب ورسائل بصيغ Word وPDF.", "في المتصفح", web("https://saaid.net/book/index.php")));
  s5.appendChild(card("مشروع غوتنبرغ", "كتب عامة الملكية، ومنها عربية قليلة، بصيغة EPUB.", "في المتصفح", web("https://www.gutenberg.org/ebooks/search/?query=l.ar")));
  s4.appendChild(card("من مجلد التنزيلات", "ما نزّلته من المستودعات (bok، rar، EPUB، Word، PDF…) تستورده من هنا.", "استيراد", () => downloadsDialog()));
  s4.appendChild(card("ملفات PDF", "الكتب المصوّرة المحفوظة في البرنامج.", "عرض", () => openPdfs()));
  s2.appendChild(card("مكتبة مدرسة الفقاهة", "بحث في نصوص آلاف الكتب؛ كل نتيجة تُفتح صفحتها.", "داخل البرنامج", () => openEshia()));
  s2.appendChild(card("مكتبة العتبة العباسية", "كتب مصوّرة للتنزيل PDF.", "في المتصفح", web("https://alkafeel.net/library/")));
  s2.appendChild(card("شبكة رافد — الكتب", "مكتبة كتب للتنزيل بصيغ مختلفة.", "في المتصفح", web("https://www.rafed.net/books")));
}

// اختيار القسم والاستيراد
async function chooseCat(suggest) {
  await loadState();
  const items = [];
  if (suggest) items.push({ label: "حسب قسمه في المصدر: " + suggest, value: { catName: suggest } });
  items.push({ label: "بانتظار التصنيف", value: { cat: -1 } });
  S.cats.forEach(c => items.push({ label: c.name, value: { cat: c.id } }));
  return pick("إلى أي قسم في مكتبتك؟", items);
}
function srcHead(t, title, extra) {
  t.view.innerHTML = `<div class="pad"><div class="row" style="margin-bottom:12px"><button class="btn sm ghost" data-back>${ic("prev", 16)} المصادر</button><h1 style="margin:0" class="grow">${esc(title)}</h1>${extra || ""}</div><div id="sh"></div><div class="list" id="sl"></div><div id="smore"></div></div>`;
  $("[data-back]", t.view).onclick = () => openSources();
  return { head: $("#sh", t.view), list: $("#sl", t.view), more: $("#smore", t.view) };
}
const loading = box => box.innerHTML = `<div class="empty"><span class="spin"></span></div>`;

// ------------------------------------------------------------------ الشاملة الذهبية
const GS = "https://api.goldenshamela.com/api";
function openGolden() { Tabs.open("sources", "golden", "الشاملة الذهبية", renderGolden); }
function renderGolden(t) {
  const st = t.data; st.mode = st.mode || 0; st.q = st.q || ""; st.cat = st.cat || null; st.page = 1;
  const u = srcHead(t, "الشاملة الذهبية", `<span class="muted small" id="gtot"></span>`);
  u.head.innerHTML = `<div class="row"><input class="in grow" id="gsq" placeholder="اسم الكتاب" value="${esc(st.q)}"><div class="seg" id="gsm"><div data-m="0">باسم الكتاب</div><div data-m="1">باسم المؤلف</div><div data-m="2">في المضمون</div></div>
    <button class="btn" id="gsc">القسم: ${esc(st.cat ? st.cat.name : "كل الأقسام")} ▾</button><button class="btn pri" id="gsg">${ic("search")} بحث</button></div><div style="height:10px"></div>`;
  const setMode = m => { st.mode = m; $$("#gsm > div", t.view).forEach(d => d.classList.toggle("on", +d.dataset.m === m)); $("#gsq", t.view).placeholder = m === 2 ? "كلمات تبحث عنها داخل الكتب" : m ? "اسم المؤلف" : "اسم الكتاب"; };
  $$("#gsm > div", t.view).forEach(d => d.onclick = () => setMode(+d.dataset.m)); setMode(st.mode);
  const load = async reset => {
    if (reset) { st.page = 1; u.list.innerHTML = ""; }
    if (!st.q && !st.cat) { u.list.innerHTML = `<div class="empty">اكتب اسم كتاب أو مؤلف، أو اختر قسمًا.</div>`; return; }
    u.more.innerHTML = `<div class="empty"><span class="spin"></span></div>`;
    try {
      let a = [], usedV = st.q;
      for (const v of st.q ? nameVariants(st.q) : [""]) {
        let url = GS + "/guest/book?page=" + st.page;
        if (v) url += (st.mode === 1 ? "&filter%5Bauthor.authorname%5D=" : "&filter%5Bbookname%5D=") + encodeURIComponent(v);
        if (st.cat) url += "&filter%5Bcategories.categoryid%5D=" + st.cat.id;
        const r = await gsGet(url); a = gsList(r); usedV = v;
        if (a.length || st.page > 1) break;
      }
      if (usedV !== st.q && a.length && st.page === 1) u.list.appendChild(el(`<div class="muted small" style="margin-bottom:6px">لا نتائج بالصيغة كما كتبتها؛ هذه نتائج «${esc(usedV)}».</div>`));
      if (st.mode === 1 && st.q && st.page === 1) api("x/turath/authors?q=" + encodeURIComponent(st.q)).then(l => {
        if (l.length < 2) return;
        const box = el(`<div class="card" style="margin-bottom:10px"><div class="muted small">مؤلفون بهذا الاسم (للتمييز بسنة الوفاة) — اضغط اسمًا لعرض كتبه:</div><div class="row" style="flex-wrap:wrap;margin-top:6px"></div></div>`);
        l.slice(0, 14).forEach(x => { const c = el(`<div class="chip">${esc(x.line)}</div>`); c.onclick = () => { st.q = x.name; $("#gsq", t.view).value = x.name; load(true); }; $(".row", box).appendChild(c); });
        u.list.prepend(box);
      }).catch(() => { });
      a.forEach(b => {
        const d = el(`<div class="li"><b>${esc(b.bookname)}</b><span>${arNum(b.counterview)} مشاهدة • ${arNum(b.counterdownload)} تنزيل${b.publisheryear ? " • " + esc(b.publisheryear) : ""}</span></div>`);
        d.onclick = () => goldenBook(b.bookid, t, setMode, load);
        u.list.appendChild(d);
      });
      if (!a.length && st.page === 1) u.list.innerHTML = `<div class="empty">لا نتائج.</div>`;
      u.more.innerHTML = "";
      if (a.length >= 10) { const m = el(`<div class="empty"><button class="btn">المزيد</button></div>`); $("button", m).onclick = () => { st.page++; load(false); }; u.more.appendChild(m); }
    } catch (e) { u.more.innerHTML = `<div class="empty err">${esc(e.message)} <button class="btn sm" id="gre">أعد المحاولة</button></div>`; $("#gre", u.more).onclick = () => load(false); }
  };
  const go = () => {
    st.q = $("#gsq", t.view).value.trim();
    if (st.mode === 2) { const x = openXSearch({}); x.data.src = "golden"; x.data.mode = "content"; x.data.q = st.q; x.data.f = {}; renderXSearch(x); return; }
    load(true);
  };
  $("#gsg", t.view).onclick = go;
  $("#gsq", t.view).addEventListener("keydown", e => { if (e.key === "Enter") go(); });
  $("#gsc", t.view).onclick = async () => {
    try {
      const r = await pxj(GS + "/guest/category");
      const cats = (r.data || []).filter(c => c.status !== false).sort((a, b) => (b.books_count || 0) - (a.books_count || 0));
      const c = await pick("أقسام الشاملة الذهبية", [{ label: "كل الأقسام", value: 0 }, ...cats.map(c => ({ label: `${c.categoryname}  (${arNum(c.books_count)})`, value: { id: c.categoryid, name: c.categoryname } }))]);
      if (c == null) return;
      st.cat = c || null; $("#gsc", t.view).textContent = "القسم: " + (st.cat ? st.cat.name : "كل الأقسام") + " ▾"; load(true);
    } catch (e) { fail(e); }
  };
  pxj(GS + "/guest/statistic/book").then(r => { const n = r.data && (r.data.total_books_count || r.data.books_count); if (n) $("#gtot", t.view).textContent = arNum(n) + " كتابًا"; }).catch(() => { });
  load(true);
  t.goldenAuthor = name => { st.q = name; $("#gsq", t.view).value = name; setMode(1); load(true); };
}
async function goldenBook(id, t) {
  let b;
  try { b = (await pxj(GS + "/guest/book/" + id)).data; } catch (e) { return fail(e); }
  const author = (b.author && b.author[0] && b.author[0].authorname) || "";
  const cat = ((b.categories && b.categories[0] && b.categories[0].categoryname) || "").replace(/\s*عربي\s*/g, "").trim();
  const d = modal(`<h3>${esc(b.bookname)}</h3><div style="line-height:2">${author ? "المؤلف: <b>" + esc(author) + "</b><br>" : ""}${cat ? "القسم: " + esc(cat) + "<br>" : ""}${b.publisher && b.publisher.publishername ? "الناشر: " + esc(b.publisher.publishername) + "<br>" : ""}
    <span class="muted">${arNum(b.counterview)} مشاهدة • ${arNum(b.counterdownload)} تنزيل</span>${b.isdownloadable === false ? `<div class="err">هذا الكتاب غير متاح للتنزيل</div>` : ""}</div>
    <div class="acts"><button class="btn pri" id="gi" ${b.isdownloadable === false || !b.fileurl ? "disabled" : ""}>${ic("import")} استيراد EPUB</button>${author ? `<button class="btn" id="ga">كل كتب ${esc(author)}</button>` : ""}<button class="btn" id="gw">صفحة الكتاب</button><button class="btn" id="gn">إغلاق</button></div>`);
  $("#gi", d).onclick = async () => {
    closeModal();
    const c = await chooseCat(cat || null); if (c == null) return;
    await api("import/url", Object.assign({ url: b.fileurl.replace("com//storage", "com/storage"), ext: "epub", title: b.bookname, author, src: "goldenshamela:" + id,
      info: "المصدر: المكتبة الشاملة الذهبية\nhttps://goldenshamela.com/" }, c));
    watchJobs(); toast("يُنزَّل ويُستورد…");
  };
  if ($("#ga", d)) $("#ga", d).onclick = () => { closeModal(); if (t && t.goldenAuthor) t.goldenAuthor(author); else { openXSearch({}); const x = xTab(); x.data.src = "golden"; x.data.mode = "titles"; x.data.q = ""; x.data.f = { author: { name: author, gs: author } }; renderXSearch(x); } };
  $("#gw", d).onclick = () => api("open", { url: "https://goldenshamela.com/" });
  $("#gn", d).onclick = closeModal;
}

// ------------------------------------------------------------------ الجامع
function openAljam3() { Tabs.open("sources", "aljam3", "الجامع", renderAljam3); }
function renderAljam3(t) {
  const st = t.data; st.q = st.q || ""; st.page = 1;
  const u = srcHead(t, "الجامع");
  u.head.innerHTML = `<div class="row"><input class="in grow" id="aq" placeholder="اسم الكتاب أو المؤلف" value="${esc(st.q)}"><button class="btn" id="ac">القسم: ${esc(st.cat ? st.cat.name : "الكل")} ▾</button>
    <button class="btn" id="al">المكتبة: ${esc(st.lib ? st.lib.name : "الكل")} ▾</button><button class="btn pri" id="ag">${ic("search")} بحث</button></div><div style="height:10px"></div>`;
  const load = async reset => {
    if (reset) { st.page = 1; u.list.innerHTML = ""; }
    u.more.innerHTML = `<div class="empty"><span class="spin"></span></div>`;
    try {
      const a = { page: st.page, per_page: 20 };
      if (st.q) a.q = st.q; if (st.cat) a.category_id = st.cat.id; if (st.lib) a.library_id = st.lib.id;
      const r = await mcp("list_books", a);
      (r.books || []).forEach(b => {
        const d = el(`<div class="li"><b>${esc(b.title)}</b><span>${esc(b.author ? b.author.name : "")} • ${esc(b.category ? b.category.name : "")} • ${esc(b.library ? b.library.name : "")} • ${arNum(b.pages_count)} صفحة${b.volumes > 1 ? " • " + arNum(b.volumes) + " مجلدات" : ""}</span></div>`);
        d.onclick = () => aljam3Book(b.id);
        u.list.appendChild(d);
      });
      if (!(r.books || []).length && st.page === 1) u.list.innerHTML = `<div class="empty">لا نتائج.</div>`;
      u.more.innerHTML = "";
      const nx = r.pagination && r.pagination.next_page;
      if (nx) { const m = el(`<div class="empty"><button class="btn">المزيد</button></div>`); $("button", m).onclick = () => { st.page = nx; load(false); }; u.more.appendChild(m); }
    } catch (e) { u.more.innerHTML = `<div class="empty err">${esc(e.message)}</div>`; }
  };
  const go = () => { st.q = $("#aq", t.view).value.trim(); load(true); };
  $("#ag", t.view).onclick = go;
  $("#aq", t.view).addEventListener("keydown", e => { if (e.key === "Enter") go(); });
  $("#ac", t.view).onclick = async () => {
    const all = []; for (let p = 1; p <= 10; p++) { const r = await mcp("list_categories", { page: p, per_page: 100 }); all.push(...(r.categories || [])); if (!r.pagination || !r.pagination.next_page) break; }
    const c = await pick("أقسام الجامع", [{ label: "الكل", value: 0 }, ...all.map(c => ({ label: c.name + (c.books_count ? `  (${arNum(c.books_count)})` : ""), value: c }))]);
    if (c == null) return; st.cat = c || null; renderAljam3(t);
  };
  $("#al", t.view).onclick = async () => {
    const r = await mcp("list_libraries", {});
    const c = await pick("المكتبات", [{ label: "الكل", value: 0 }, ...(r.libraries || []).map(c => ({ label: c.name, value: c }))]);
    if (c == null) return; st.lib = c || null; renderAljam3(t);
  };
  load(true);
}
async function aljam3Book(id) {
  let book = null; const files = [];
  try {
    for (let p = 1; p <= 30; p++) {
      const r = await mcp("get_book", { id, page: p, per_page: 20 });
      if (!book) book = r.book; (r.files || []).forEach(f => files.push(f));
      if (!r.pagination || !r.pagination.next_page) break;
    }
  } catch (e) { return fail(e); }
  const d = modal(`<h3>${esc(book.title)}</h3><div style="line-height:2">${book.author ? "المؤلف: <b>" + esc(book.author.name) + "</b><br>" : ""}${book.category ? "القسم: " + esc(book.category.name) + "<br>" : ""}${book.library ? "المكتبة: " + esc(book.library.name) + "<br>" : ""}
    ${arNum(book.pages_count)} صفحة • ${arNum(files.length)} ملفًا</div><div class="muted small" style="line-height:1.9">النص مستخرج آليًا من المصوّر، وكل صفحة مربوطة بصورتها في الجامع.</div>
    <div class="acts"><button class="btn pri" id="ai">${ic("import")} استيراد النص</button><button class="btn" id="ap">PDF</button><button class="btn" id="aw">صفحة الكتاب</button><button class="btn" id="an">إغلاق</button></div>`);
  $("#ai", d).onclick = async () => { closeModal(); const c = await chooseCat(book.category ? book.category.name : null); if (c == null) return; await api("import/aljam3", Object.assign({ book, files }, c)); watchJobs(); };
  $("#ap", d).onclick = async () => {
    closeModal();
    for (let i = 0; i < files.length; i++) {
      const u = files[i].download_urls && files[i].download_urls.pdf; if (!u) continue;
      await api("import/url", { url: u, ext: "pdf", title: book.title + (files.length > 1 ? " - " + (i + 1) : "") });
    }
    watchJobs(); toast("يُنزَّل إلى «ملفات PDF»…");
  };
  $("#aw", d).onclick = () => api("open", { url: book.url || ("https://aljam3.com/books/" + id) });
  $("#an", d).onclick = closeModal;
}

// ------------------------------------------------------------------ صفحات (هنداوي)
const SAF_CATS = [["", "الكل"], ["religions", "الأديان"], ["philosophy", "الفلسفة"], ["history", "التاريخ"], ["literature", "الأدب"], ["poetry", "الشعر"], ["linguistics", "اللغة"],
  ["biographies", "السير"], ["novels", "الروايات"], ["literary.criticism", "النقد الأدبي"], ["social.sciences", "العلوم الاجتماعية"], ["psychology", "علم النفس"], ["politics", "السياسة"],
  ["economics", "الاقتصاد"], ["science", "العلوم"], ["geography", "الجغرافيا"], ["travel.literature", "أدب الرحلات"], ["arts", "الفنون"], ["plays", "المسرح"], ["health", "الصحة"],
  ["technology", "التقنية"], ["business", "الأعمال"], ["children.stories", "قصص الأطفال"], ["science.fiction", "الخيال العلمي"]];
const SAF_LETTERS = "أ ب ت ث ج ح خ د ذ ر ز س ش ص ض ط ظ ع غ ف ق ك ل م ن ه و ي".split(" ");
function openSafahat() { Tabs.open("sources", "safahat", "صفحات (هنداوي)", renderSafahat); }
function renderSafahat(t) {
  const st = t.data; st.tab = st.tab || "books"; st.cat = st.cat || ""; st.q = st.q || ""; st.page = 1; st.letter = st.letter || "أ";
  const u = srcHead(t, "صفحات (هنداوي)");
  u.head.innerHTML = `<div class="row"><div class="seg" id="ft"><div data-t="books">الكتب</div><div data-t="authors">المؤلفون</div></div><input class="in grow" id="fq" placeholder="ابحث في كتب صفحات أو أسماء المؤلفين" value="${esc(st.q)}"><button class="btn pri" id="fg">${ic("search")} بحث</button></div>
    <div class="chips" id="fc" style="margin:10px 0"></div>`;
  $$("#ft > div", t.view).forEach(d => { d.classList.toggle("on", d.dataset.t === st.tab); d.onclick = () => { st.tab = d.dataset.t; st.author = null; renderSafahat(t); }; });
  const fc = $("#fc", t.view);
  if (st.tab === "books") SAF_CATS.forEach(([k, n]) => { const c = el(`<div class="chip${!st.q && !st.author && st.cat === k ? " on" : ""}">${n}</div>`); c.onclick = () => { st.cat = k; st.q = ""; st.author = null; renderSafahat(t); }; fc.appendChild(c); });
  else SAF_LETTERS.forEach(L => { const c = el(`<div class="chip${st.letter === L ? " on" : ""}" style="min-width:38px;text-align:center">${L}</div>`); c.onclick = () => { st.letter = L; renderSafahat(t); }; fc.appendChild(c); });
  const go = () => { st.q = $("#fq", t.view).value.trim(); st.author = null; st.tab = "books"; renderSafahat(t); };
  $("#fg", t.view).onclick = go;
  $("#fq", t.view).addEventListener("keydown", e => { if (e.key === "Enter") go(); });
  const items = (doc) => {
    const out = [], seen = new Set();
    $$("a[href^='/books/']", doc).forEach(a => {
      const m = a.getAttribute("href").match(/^\/books\/(\d{5,})\/$/); if (!m || seen.has(m[1])) return;
      const img = $("img", a); let title = img ? (img.getAttribute("alt") || "").replace(/^كتاب بعنوان\s*/, "") : a.textContent.trim();
      if (!title) return; seen.add(m[1]); out.push({ id: m[1], title });
    });
    return out;
  };
  const authorsOf = doc => {
    const out = [], seen = new Set();
    $$("a[href^='/contributors/']", doc).forEach(a => { const m = a.getAttribute("href").match(/^\/contributors\/(\d+)\/$/); const n = a.textContent.trim(); if (m && n && !seen.has(m[1])) { seen.add(m[1]); out.push({ id: m[1], name: n }); } });
    return out;
  };
  const load = async reset => {
    if (reset) { st.page = 1; u.list.innerHTML = ""; }
    u.more.innerHTML = `<div class="empty"><span class="spin"></span></div>`;
    try {
      const pg = st.page > 1 ? st.page + "/" : "";
      let html;
      if (st.tab === "authors") html = await px("https://www.safahat.org/contributors/" + encodeURIComponent(st.letter) + "/" + pg);
      else if (st.author) html = await px("https://www.safahat.org/contributors/" + st.author.id + "/" + pg);
      else if (st.q) html = await px("https://www.safahat.org/layout/search/", "keyword=" + encodeURIComponent(st.q));
      else html = await px("https://www.safahat.org/books/" + (st.cat ? "categories/" + st.cat + "/" : "") + pg);
      const doc = parseHtml(html);
      if (st.tab === "authors") {
        const k = norm($("#fq", t.view).value);
        authorsOf(doc).filter(a => !k || norm(a.name).includes(k)).forEach(a => { const d = el(`<div class="li"><b>✍ ${esc(a.name)}</b><span>كل كتبه</span></div>`); d.onclick = () => { st.tab = "books"; st.author = a; renderSafahat(t); }; u.list.appendChild(d); });
      } else {
        if (st.page === 1 && st.author) u.list.appendChild(el(`<h2 style="margin-top:0">✍ كتب ${esc(st.author.name)}</h2>`));
        if (st.page === 1 && st.q) authorsOf(doc).slice(0, 8).forEach(a => { const d = el(`<div class="li"><b>✍ ${esc(a.name)}</b><span>مؤلف — كل كتبه</span></div>`); d.onclick = () => { st.author = a; st.q = ""; renderSafahat(t); }; u.list.appendChild(d); });
        items(doc).forEach(b => { const d = el(`<div class="li"><b>📘 ${esc(b.title)}</b></div>`); d.onclick = () => safahatBook(b, t); u.list.appendChild(d); });
      }
      if (!u.list.children.length) u.list.innerHTML = `<div class="empty">لا نتائج.</div>`;
      u.more.innerHTML = "";
      const next = st.page + 1;
      if (!st.q && (html.includes("/" + next + "/\"") || html.includes("/" + next + "/'"))) { const m = el(`<div class="empty"><button class="btn">المزيد</button></div>`); $("button", m).onclick = () => { st.page = next; load(false); }; u.more.appendChild(m); }
    } catch (e) { u.more.innerHTML = `<div class="empty err">${esc(e.message)}</div>`; }
  };
  load(true);
}
async function safahatBook(b, t) {
  const d = modal(`<h3>${esc(b.title)}</h3><div class="muted" style="line-height:1.9">من مؤسسة هنداوي، وتحميله مصرّح به. يُستورد EPUB بفهرسه.</div><div id="sa" class="muted small" style="margin-top:6px"><span class="spin"></span></div>
    <div class="acts"><button class="btn pri" id="si">${ic("import")} استيراد EPUB</button><button class="btn" id="sp">PDF</button><button class="btn" id="sw">صفحة الكتاب</button><button class="btn" id="sn">إغلاق</button></div>`);
  px("https://www.safahat.org/books/" + b.id + "/").then(html => {
    const a = $("a[href^='/contributors/']", parseHtml(html));
    const box = $("#sa", d); if (!box) return;
    if (!a) { box.textContent = ""; return; }
    const m = a.getAttribute("href").match(/\/contributors\/(\d+)\//);
    box.innerHTML = `المؤلف: <a href="#">${esc(a.textContent.trim())}</a> — كل كتبه`;
    $("a", box).onclick = e => { e.preventDefault(); closeModal(); if (!t) { openXSearch({}); const x = xTab(); x.data.src = "safahat"; x.data.mode = "authors"; x.data.q = a.textContent.trim(); renderXSearch(x); return; } t.data.tab = "books"; t.data.author = { id: m[1], name: a.textContent.trim() }; t.data.q = ""; renderSafahat(t); };
  }).catch(() => { const box = $("#sa", d); if (box) box.textContent = ""; });
  $("#si", d).onclick = async () => { closeModal(); const c = await chooseCat(); if (c == null) return; await api("import/url", Object.assign({ url: "https://downloads.hindawi.org/books/" + b.id + ".epub", ext: "epub", title: b.title, src: "safahat:" + b.id, info: "المصدر: صفحات (مؤسسة هنداوي)\nhttps://www.safahat.org/books/" + b.id + "/" }, c)); watchJobs(); };
  $("#sp", d).onclick = async () => { closeModal(); await api("import/url", { url: "https://downloads.hindawi.org/books/" + b.id + ".pdf", ext: "pdf", title: b.title }); watchJobs(); };
  $("#sw", d).onclick = () => api("open", { url: "https://www.safahat.org/books/" + b.id + "/" });
  $("#sn", d).onclick = closeModal;
}

// ------------------------------------------------------------------ أرشيف الإنترنت
function openArchive() { Tabs.open("sources", "archive", "أرشيف الإنترنت", renderArchive); }
function renderArchive(t) {
  const st = t.data; st.q = st.q || ""; st.field = st.field || 0; st.ar = st.ar ?? true; st.sort = st.sort || 0; st.page = 1;
  const u = srcHead(t, "أرشيف الإنترنت");
  u.head.innerHTML = `<div class="row"><input class="in grow" id="iq" placeholder="ابحث…" value="${esc(st.q)}"><select class="in" id="if"><option value="0">في كل البيانات</option><option value="1">العنوان</option><option value="2">المؤلف</option><option value="3">الموضوع</option><option value="4">داخل النص</option></select>
    <select class="in" id="is"><option value="0">الأنسب</option><option value="1">الأكثر تنزيلًا</option><option value="2">الأحدث</option></select><label class="ck"><input type="checkbox" id="ia" ${st.ar ? "checked" : ""}> العربية فقط</label><button class="btn pri" id="ig">${ic("search")} بحث</button></div><div style="height:10px"></div>`;
  $("#if", t.view).value = st.field; $("#is", t.view).value = st.sort;
  const load = async reset => {
    if (reset) { st.page = 1; u.list.innerHTML = ""; }
    if (!st.q) { u.list.innerHTML = `<div class="empty">اكتب كلمة للبحث.</div>`; return; }
    u.more.innerHTML = `<div class="empty"><span class="spin"></span></div>`;
    try {
      const term = st.q.replace(/"/g, " ");
      const fq = st.field == 1 ? `title:(${term})` : st.field == 2 ? `creator:(${term})` : st.field == 3 ? `subject:(${term})` : `(${term})`;
      const q = fq + " AND mediatype:texts" + (st.ar ? " AND language:(ara OR arabic OR Arabic OR العربية)" : "");
      let url = "https://archive.org/advancedsearch.php?q=" + encodeURIComponent(q) + ["identifier", "title", "creator", "date", "downloads"].map(f => "&fl%5B%5D=" + f).join("");
      if (st.field == 4) url = "https://archive.org/advancedsearch.php?q=" + encodeURIComponent(`"${term}"` + " AND mediatype:texts" + (st.ar ? " AND language:(ara OR arabic)" : "")) + ["identifier", "title", "creator", "date", "downloads"].map(f => "&fl%5B%5D=" + f).join("");
      if (st.sort == 1) url += "&sort%5B%5D=downloads+desc"; if (st.sort == 2) url += "&sort%5B%5D=addeddate+desc";
      url += "&rows=25&page=" + st.page + "&output=json";
      const r = (await pxj(url)).response;
      const one = x => Array.isArray(x) ? x.slice(0, 3).join("، ") : (x || "");
      (r.docs || []).forEach(b => {
        const d = el(`<div class="li"><b>${esc(one(b.title))}</b><span>${esc(one(b.creator))}${b.date ? " • " + esc(String(b.date).slice(0, 4)) : ""} • ${arNum(b.downloads)} تنزيل</span></div>`);
        d.onclick = () => archiveBook(b.identifier, one(b.title), one(b.creator));
        u.list.appendChild(d);
      });
      if (!(r.docs || []).length && st.page === 1) u.list.innerHTML = `<div class="empty">لا نتائج.</div>`;
      u.more.innerHTML = "";
      if (st.page * 25 < r.numFound) { const m = el(`<div class="empty"><button class="btn">المزيد (${arNum(r.numFound - st.page * 25)})</button></div>`); $("button", m).onclick = () => { st.page++; load(false); }; u.more.appendChild(m); }
    } catch (e) { u.more.innerHTML = `<div class="empty err">${esc(e.message)}</div>`; }
  };
  const go = () => { st.q = $("#iq", t.view).value.trim(); st.field = +$("#if", t.view).value; st.sort = +$("#is", t.view).value; st.ar = $("#ia", t.view).checked; load(true); };
  $("#ig", t.view).onclick = go;
  $("#iq", t.view).addEventListener("keydown", e => { if (e.key === "Enter") go(); });
  load(true);
}
async function archiveBook(id, title, author) {
  let meta;
  try { meta = await pxj("https://archive.org/metadata/" + id); } catch (e) { return fail(e); }
  const files = meta.files || [];
  const txt = files.find(f => /_djvu\.txt$/i.test(f.name));
  const pdf = files.find(f => /\.pdf$/i.test(f.name) && !/_text\.pdf$/i.test(f.name)) || files.find(f => /\.pdf$/i.test(f.name));
  const md = meta.metadata || {};
  const d = modal(`<h3>${esc(title)}</h3><div style="line-height:2">${author ? "المؤلف: " + esc(author) + "<br>" : ""}${md.date ? "التاريخ: " + esc(md.date) + "<br>" : ""}${md.language ? "اللغة: " + esc([].concat(md.language).join("، ")) + "<br>" : ""}
    ${txt ? "النص المستخرج: متاح" : "لا نص مستخرج"} • ${pdf ? "PDF: " + (pdf.size ? (pdf.size / 1048576).toFixed(1) + " م.ب" : "متاح") : "لا PDF"}</div>
    <div class="acts"><button class="btn pri" id="xt" ${txt ? "" : "disabled"}>${ic("import")} استيراد النص (مربوط بالمصوّر)</button><button class="btn" id="xp" ${pdf ? "" : "disabled"}>PDF</button><button class="btn" id="xw">صفحة الكتاب</button><button class="btn" id="xn">إغلاق</button></div>`);
  const dl = f => "https://archive.org/download/" + id + "/" + encodeURIComponent(f.name).replace(/%2F/g, "/");
  $("#xt", d).onclick = async () => { closeModal(); const c = await chooseCat(); if (c == null) return; await api("import/url", Object.assign({ url: dl(txt), ext: "txt", kind: "archive", title, author, src: "archive:" + id + "::scan", info: "المصدر: أرشيف الإنترنت\nhttps://archive.org/details/" + id + "\nالنص مستخرج آليًا (OCR) وقد يحمل أخطاء." }, c)); watchJobs(); };
  $("#xp", d).onclick = async () => { closeModal(); await api("import/url", { url: dl(pdf), ext: "pdf", title }); watchJobs(); toast("يُنزَّل إلى «ملفات PDF»…"); };
  $("#xw", d).onclick = () => api("open", { url: "https://archive.org/details/" + id });
  $("#xn", d).onclick = closeModal;
}

// ------------------------------------------------------------------ مكتبة مدرسة الفقاهة
function openEshia() { Tabs.open("sources", "eshia", "مكتبة مدرسة الفقاهة", renderEshia); }
function renderEshia(t) {
  const st = t.data; st.q = st.q || ""; st.page = 1;
  const u = srcHead(t, "مكتبة مدرسة الفقاهة");
  u.head.innerHTML = `<div class="row"><input class="in grow" id="eq" placeholder="ابحث في نصوص كل الكتب، أو اسم مؤلف" value="${esc(st.q)}"><button class="btn pri" id="eg">${ic("search")} بحث</button><button class="btn" id="ea">فهرس المؤلفين</button></div><div style="height:10px"></div>`;
  const load = async reset => {
    if (reset) { st.page = 1; u.list.innerHTML = ""; }
    if (!st.q) { u.list.innerHTML = `<div class="empty">اكتب كلمة للبحث في نصوص الكتب.</div>`; return; }
    u.more.innerHTML = `<div class="empty"><span class="spin"></span></div>`;
    try {
      const doc = parseHtml(await px("https://ar.lib.eshia.ir/search?query=" + encodeURIComponent(st.q) + "&page=" + st.page));
      let n = 0;
      $$("a[href*='?highlight=']", doc).forEach(a => {
        const href = a.getAttribute("href"); const txt = a.textContent.replace(/\s+/g, " ").trim();
        const m = txt.match(/اسم الكتاب\s*:\s*(.+?)\s*[،,]\s*المجلد\s*:\s*(\S+)\s*[،,]\s*الصفحة\s*:\s*(\S+)/);
        let prev = a.parentElement && $(".preview", a.parentElement) ? $(".preview", a.parentElement).textContent : (a.nextElementSibling && a.nextElementSibling.classList.contains("preview") ? a.nextElementSibling.textContent : "");
        const d = el(`<div class="li"><b>${esc(m ? m[1] : txt.slice(0, 100))}</b><span>${m ? "المجلد " + esc(m[2]) + " • الصفحة " + esc(m[3]) : ""}</span><div style="font-family:var(--read);font-size:16px;line-height:1.9;margin-top:4px">${esc(prev.trim().slice(0, 400))}</div></div>`);
        d.onclick = () => api("open", { url: "https://ar.lib.eshia.ir" + href.split("?")[0] });
        u.list.appendChild(d); n++;
      });
      if (!n && st.page === 1) u.list.innerHTML = `<div class="empty">لا نتائج.</div>`;
      u.more.innerHTML = "";
      if (n >= 10) { const mm = el(`<div class="empty"><button class="btn">المزيد</button></div>`); $("button", mm).onclick = () => { st.page++; load(false); }; u.more.appendChild(mm); }
    } catch (e) { u.more.innerHTML = `<div class="empty err">${esc(e.message)}</div>`; }
  };
  const go = () => { st.q = $("#eq", t.view).value.trim(); load(true); };
  $("#eg", t.view).onclick = go;
  $("#eq", t.view).addEventListener("keydown", e => { if (e.key === "Enter") go(); });
  $("#ea", t.view).onclick = () => api("open", { url: "https://ar.lib.eshia.ir/authors" });
  load(true);
}
