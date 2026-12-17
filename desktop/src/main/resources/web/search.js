"use strict";
// البحث: السريع من الشريط العلوي، والمفصّل بنطاق من الأقسام أو الكتب، ونتائج مجمّعة بالكتب

function quickSearch(q) {
  q = (q || "").trim();
  if (!q) return toast("اكتب كلمة أو عبارة للبحث");
  openSearch({ q, run: true, fresh: true });
}

let searchSeq = 1;
function openSearch(o = {}) {
  // كل بحث جديد في تبويب جديد (كما في الشاملة)، والبحث المفصّل بلا كلمة يفتح تبويبًا واحدًا
  const key = o.fresh ? "search:" + (searchSeq++) : "search";
  const t = Tabs.open("search", key, o.q ? "🔍 " + o.q : "البحث المفصّل", tab => renderSearch(tab, o), o);
  return t;
}

function renderSearch(t, o) {
  const st = t.data;
  st.q = o.q || st.q || ""; st.mode = st.mode || pref("smode2", "smart"); st.whole = st.whole ?? pref("swhole", false); st.body = st.body ?? false;
  st.scope = o.books ? { books: o.books } : o.cats ? { cats: o.cats } : st.scope || null;
  t.onData = d => { if (d.q) { st.q = d.q; draw(); run(); } if (d.books) { st.scope = { books: d.books }; draw(); } };
  const v = t.view; v.classList.add("flex");
  const draw = () => {
    v.innerHTML = `<div style="display:flex;flex-direction:column;flex:1;min-width:0">
      <div class="sform"><div class="row"><input class="in grow" id="sq" style="font-size:17px" placeholder="كلمات البحث… ضع − قبل كلمة لاستبعادها" value="${esc(st.q)}">
          <button class="btn pri" id="sgo">${ic("search")} بحث</button><button class="btn" id="ssem" title="بحث دلالي بالذكاء الاصطناعي: اكتب ما تقصده بكلامك، فيستخرج الكلمات والعبارات التي تُرجَّح في الكتب ويبحث بها">🧠 دلالي</button><button class="btn" id="sauth" title="حصر البحث في كتب مؤلف">✍ مؤلف</button><button class="btn" id="sext" title="ابحث بالكلمات نفسها في المكتبات الكبرى">🌐 خارجي</button><button class="btn" id="shist" title="سجل البحث">${ic("clock")}</button></div>
        <div class="muted small" id="ssemr" style="display:none;line-height:1.9"></div>
        <div class="row"><div class="seg" id="skind"><div data-k="text">في النصوص</div><div data-k="titles">في العناوين</div><div data-k="books">في أسماء الكتب والمؤلفين</div></div>
          <div class="seg" id="smode"><div data-m="smart" title="كل الكلمات، والنتائج تبدأ بالعبارة المتصلة كما كتبتها ثم الأقرب فالأقرب">ذكي</div><div data-m="all">كل الكلمات</div><div data-m="any">أي كلمة</div><div data-m="exact">عبارة متصلة</div><div data-m="adv">متقدم</div></div>
          <label class="ck"><input type="checkbox" id="swhole" ${st.whole ? "checked" : ""}> الكلمة كاملة</label>
          <label class="ck"><input type="checkbox" id="sbody" ${st.body ? "checked" : ""}> المتن دون الحواشي</label>
          <span class="sp"></span><span class="muted">النطاق:</span><button class="btn sm" id="sscope">${esc(scopeLabel())}</button>${st.scope ? `<button class="btn sm ghost" id="sall">كل المكتبة</button>` : ""}</div>
        <div class="muted small" id="shelp" style="display:${st.mode === "adv" ? "block" : "none"};line-height:1.9">البحث المتقدم: "عبارة متصلة" بين علامتي تنصيص • أو | بين البدائل: الصلاة | الزكاة • ‎+كلمة لازمة • −كلمة مستبعدة. مثال: "إنما الأعمال" | "الأعمال بالنيات" −ضعيف</div></div>
      <div class="sres" style="flex:1;min-height:0"><div class="sbooks" id="sb"></div><div class="smain" id="sm"><div class="empty">اكتب كلمات البحث ثم اضغط «بحث». البحث يتجاهل التشكيل والهمزات والتاء المربوطة، ويجد الكلمة بحروف العطف والجر الملتصقة بها.</div></div></div></div>`;
    st.kind = st.kind || "text";
    $$("#skind > div", v).forEach(d => { d.classList.toggle("on", d.dataset.k === st.kind); d.onclick = () => { st.kind = d.dataset.k; $$("#skind > div", v).forEach(x => x.classList.toggle("on", x === d)); if (st.q) run(); }; });
    $$("#smode > div", v).forEach(d => { d.classList.toggle("on", d.dataset.m === st.mode); d.onclick = () => { st.mode = d.dataset.m; setPref("smode2", st.mode); $$("#smode > div", v).forEach(x => x.classList.toggle("on", x === d)); $("#shelp", v).style.display = st.mode === "adv" ? "block" : "none"; }; });
    $("#swhole", v).onchange = e => { st.whole = e.target.checked; setPref("swhole", st.whole); };
    $("#sbody", v).onchange = e => st.body = e.target.checked;
    $("#sq", v).addEventListener("keydown", e => { if (e.key === "Enter") { st.q = $("#sq", v).value; run(); } });
    $("#sgo", v).onclick = () => { st.q = $("#sq", v).value; run(); };
    $("#sscope", v).onclick = () => scopeDialog(st, draw);
    $("#sext", v).onclick = () => openXSearch({ q: $("#sq", v).value.trim() });
    $("#sauth", v).onclick = async () => {
      const l = await api("x/authors");
      const a = await pick("حصر البحث في كتب مؤلف", l.map(x => ({ label: `${x.name}  (${arNum(x.books.length)})`, value: x })));
      if (a) { st.scope = { books: a.books }; st.scopeName = a.name; st.scopeBooks = a.books; draw(); if (st.q) run(); }
    };
    $("#ssem", v).onclick = async () => {
      const q = $("#sq", v).value.trim(); if (!q) return toast("اكتب ما تبحث عنه بكلامك");
      const box = $("#ssemr", v); box.style.display = ""; box.innerHTML = `<span class="spin"></span> يفهم الذكاء الاصطناعي ما تقصده…`;
      try {
        const r = await api("x/ai/expand", { q });
        const all = [...(r.phrases || []).map(p => '"' + p + '"'), ...(r.terms || [])];
        box.innerHTML = `${r.note ? "<b>" + esc(r.note) + "</b><br>" : ""}يبحث بـ: ${all.map(x => `<span class="chip" style="padding:2px 9px">${esc(x)}</span>`).join(" ")}`;
        st.q = all.join(" | "); st.mode = "adv"; st.semantic = q; run(); st.mode = pref("smode2", "smart");
      } catch (e) { box.innerHTML = `<span class="err">${esc(e.message)}</span> — اضبط الذكاء الاصطناعي من «الإعدادات».`; }
    };
    if ($("#sall", v)) $("#sall", v).onclick = () => { st.scope = null; st.scopeName = null; draw(); };
    $("#shist", v).onclick = async e => {
      const h = await api("history");
      menu(e.clientX, e.clientY + 14, h.length ? [...h.slice(0, 20).map(q => [q, () => { st.q = q; draw(); run(); }]), "-", ["مسح السجل", () => api("history/clear", {})]] : [["لا سجل بعد", () => { }]]);
    };
    if (st.res) showRes();
  };
  const scopeLabel = () => !st.scope ? "كل المكتبة" : st.scopeName && st.scope.books === st.scopeBooks ? "كتب " + st.scopeName : st.scope.books ? arNum(st.scope.books.length) + " كتابًا محددًا" : arNum(st.scope.cats.length) + " قسمًا";
  const run = async () => {
    const q = (st.q || "").trim(); if (!q) return toast("اكتب كلمة للبحث");
    Tabs.title(t, "🔍 " + q);
    $("#sm", v).innerHTML = `<div class="empty"><span class="spin"></span> جارٍ البحث…</div>`; $("#sb", v).innerHTML = "";
    if (st.kind === "titles" || st.kind === "books") return runOther(q);
    if (st.mode !== "adv") st.semantic = null;
    let u = `search?q=${encodeURIComponent(q)}&mode=${st.mode}&whole=${st.whole ? 1 : 0}&body=${st.body ? 1 : 0}`;
    if (st.scope && st.scope.books) u += "&books=" + st.scope.books.join(",");
    if (st.scope && st.scope.cats) u += "&cats=" + st.scope.cats.join(",");
    try { st.res = await api(u); st.sel = -1; st.shown = 0; showRes(); }
    catch (e) { $("#sm", v).innerHTML = `<div class="empty err">${esc(e.message)}</div>`; }
  };
  const runOther = async q => {
    const sm = $("#sm", v), sb = $("#sb", v);
    try {
      if (st.kind === "books") {
        const l = await api("findbooks?q=" + encodeURIComponent(q));
        sm.innerHTML = `<b>${arNum(l.length)} كتابًا</b><div class="list" style="margin-top:10px"></div>`;
        l.forEach(b => { const d = el(`<div class="li"><b>${esc(b.title)}</b><span>${esc(b.author)} • ${esc(b.catName)} • ${arNum(b.pages)} صفحة</span></div>`); d.onclick = () => openBook(b.id, b.lastPg, null, b.title); $(".list", sm).appendChild(d); });
        if (!l.length) sm.innerHTML = `<div class="empty">لا كتب بهذا الاسم.</div>`;
        return;
      }
      let u = "titles?q=" + encodeURIComponent(q);
      if (st.scope && st.scope.cats) u += "&cats=" + st.scope.cats.join(",");
      const r = await api(u);
      sm.innerHTML = `<b>${arNum(r.hits)} عنوانًا في ${arNum(r.groups.length)} كتابًا</b><div style="margin-top:10px" id="tl"></div>`;
      r.groups.forEach((g, i) => {
        sb.appendChild(el(`<div class="sb" data-i="${i}"><span class="t">${esc(g.title)}</span><span class="badge">${arNum(g.hits.length)}</span></div>`));
        const c = el(`<div class="card" style="margin-bottom:10px" id="tg${i}"><b>${esc(g.title)}</b><div class="toc" style="margin-top:6px"></div></div>`);
        g.hits.forEach(h => { const d = el(`<div class="ti" style="padding-right:${8 + (Math.max(1, h.lvl) - 1) * 14}px"><span>${esc(h.t)}</span></div>`); d.onclick = () => openBook(g.book, h.pno, r.terms, g.title); $(".toc", c).appendChild(d); });
        highlight(c, r.terms);
        $("#tl", sm).appendChild(c);
      });
      sb.onclick = e => { const d = e.target.closest(".sb"); if (d) $("#tg" + d.dataset.i, sm).scrollIntoView({ behavior: "smooth" }); };
      if (!r.groups.length) sm.innerHTML = `<div class="empty">لا عناوين مطابقة.</div>`;
    } catch (e) { sm.innerHTML = `<div class="empty err">${esc(e.message)}</div>`; }
  };
  const showRes = () => {
    const r = st.res, sb = $("#sb", v);
    sb.innerHTML = `<div class="sb${st.sel < 0 ? " on" : ""}" data-i="-1"><span class="t">كل الكتب</span><span class="badge">${arNum(r.hits)}</span></div>`;
    r.groups.forEach((g, i) => sb.appendChild(el(`<div class="sb${st.sel === i ? " on" : ""}" data-i="${i}" title="${esc(g.title)}\n${esc(g.author)}"><span class="t">${esc(g.title)}</span><span class="badge">${arNum(g.hits.length)}</span></div>`)));
    sb.onclick = e => { const d = e.target.closest(".sb"); if (!d) return; st.sel = +d.dataset.i; st.shown = 0; showRes(); };
    const sm = $("#sm", v);
    sm.innerHTML = `<div class="row" style="margin-bottom:10px"><b class="grow">${arNum(r.hits)} صفحة في ${arNum(r.books)} كتابًا${r.capped ? " — أول النتائج فقط، ضيّق البحث" : ""}</b><span class="muted small">${arNum(r.ms)} ملّي ثانية</span>
      <button class="btn sm" id="sexp">${ic("export", 16)} تصدير النتائج</button></div><div id="sl"></div>`;
    $("#sexp", sm).onclick = () => exportResults(st);
    st.shown = 0;
    more();
  };
  const flat = () => {
    const r = st.res;
    if (st.sel >= 0) return r.groups[st.sel].hits.map(h => [r.groups[st.sel], h]);
    return r.groups.flatMap(g => g.hits.map(h => [g, h]));
  };
  const more = () => {
    const l = flat(), box = $("#sl", v); if (!box) return;
    const end = Math.min(l.length, st.shown + 150);
    for (let i = st.shown; i < end; i++) {
      const [g, h] = l[i];
      const d = el(`<div class="res"><div class="rh"><b>${esc(g.title)}</b><span>${esc(g.author || "")}</span><span class="sp"></span><span>${esc((h.part ? "ج" + h.part + " " : "") + "ص" + (h.page || h.pno + 1))}${h.foot ? " • الحاشية" : ""}</span></div>
        <div>${h.snip || ""}</div></div>`);
      d.onclick = e => openBook(g.book, h.pno, st.res.terms, g.title, e.ctrlKey);
      d.onauxclick = e => { if (e.button === 1) openBook(g.book, h.pno, st.res.terms, g.title, true); };
      box.appendChild(d);
    }
    st.shown = end;
    if (end < l.length) {
      const m = el(`<div class="empty"><button class="btn">المزيد (${arNum(l.length - end)})</button></div>`);
      $("button", m).onclick = () => { m.remove(); more(); };
      box.appendChild(m);
    }
  };
  draw();
  if (o.run || (o.q && o.fresh)) run();
}

async function scopeDialog(st, after) {
  await loadState();
  const books = await api("books");
  const selB = new Set(st.scope && st.scope.books ? st.scope.books : []);
  const selC = new Set(st.scope && st.scope.cats ? st.scope.cats : []);
  const d = modal(`<h3>نطاق البحث</h3><div class="muted small" style="margin-bottom:8px">حدّد أقسامًا كاملة، أو افتح القسم وحدّد كتبًا بعينها.</div>
    <input class="in" style="width:100%;margin-bottom:8px" id="scf" placeholder="تصفية الكتب بالعنوان أو المؤلف…">
    <div id="sct" style="max-height:56vh;overflow:auto"></div>
    <div class="acts"><button class="btn pri" id="scok">تطبيق</button><button class="btn" id="scall">كل المكتبة</button><button class="btn" id="scno">إلغاء</button></div>`, true);
  const open = new Set();
  const draw = () => {
    const k = norm($("#scf", d).value), box = $("#sct", d); box.innerHTML = "";
    S.cats.forEach(c => {
      const bs = books.filter(b => b.cat === c.id && (!k || norm(b.title + " " + b.author).includes(k)));
      if (!bs.length && (k || !c.count)) return;
      const allOn = selC.has(c.id);
      const row = el(`<div class="cat"><span class="tw" style="width:16px;cursor:pointer">${open.has(c.id) || k ? "▾" : "◂"}</span><label class="ck grow"><input type="checkbox" ${allOn ? "checked" : ""}> <b>${esc(c.name)}</b></label><span class="n">${arNum(c.count)}</span></div>`);
      $(".tw", row).onclick = () => { if (!open.delete(c.id)) open.add(c.id); draw(); };
      $("input", row).onchange = e => { if (e.target.checked) { selC.add(c.id); bs.forEach(b => selB.delete(b.id)); } else selC.delete(c.id); draw(); };
      box.appendChild(row);
      if (open.has(c.id) || k) bs.forEach(b => {
        const r = el(`<label class="ck cat" style="padding-right:42px"><input type="checkbox" ${allOn || selB.has(b.id) ? "checked" : ""} ${allOn ? "disabled" : ""}><span>${esc(b.title)}</span><span class="n">${esc(b.author || "")}</span></label>`);
        $("input", r).onchange = e => { if (e.target.checked) selB.add(b.id); else selB.delete(b.id); };
        box.appendChild(r);
      });
    });
  };
  $("#scf", d).oninput = draw; draw();
  $("#scok", d).onclick = () => {
    if (!selC.size && !selB.size) st.scope = null;
    else if (!selB.size) st.scope = { cats: [...selC] };
    else { const ids = new Set(selB); books.forEach(b => { if (selC.has(b.cat)) ids.add(b.id); }); st.scope = { books: [...ids] }; }
    closeModal(); after();
  };
  $("#scall", d).onclick = () => { st.scope = null; closeModal(); after(); };
  $("#scno", d).onclick = closeModal;
}

function exportResults(st) {
  const r = st.res;
  let h = `<html dir="rtl"><head><meta charset="utf-8"><title>نتائج البحث</title><style>body{font-family:'Traditional Arabic','Amiri';font-size:16pt;direction:rtl}mark{background:#ffe08a}h2{color:#6b3a0a}.r{margin:.4em 0 .8em}small{color:#777}</style></head><body>
    <h1>نتائج البحث: ${esc(st.q)}</h1><p>${r.hits} صفحة في ${r.books} كتابًا</p>`;
  r.groups.forEach(g => {
    h += `<h2>${esc(g.title)}${g.author ? " — " + esc(g.author) : ""} (${g.hits.length})</h2>`;
    g.hits.forEach(x => h += `<div class="r"><small>${esc((x.part ? "ج" + x.part + " " : "") + "ص" + (x.page || x.pno + 1))}</small> ${x.snip || ""}</div>`);
  });
  download("نتائج البحث - " + st.q.slice(0, 40) + ".doc", h + "</body></html>", "application/msword");
}
