"use strict";
// نوافذ نسخة 2026.12.17: التصدير (ومنه الشاملة القديمة وجمع الكتب في ملف واحد)، وإصلاح الكتاب كله، والفهرسة الآلية،
// والتعرف الضوئي على الكتب المصوّرة، والأغلفة من الإنترنت، وأشكال الأغلفة والرفوف، والسمات الإضافية، وحسابات الذكاء الاصطناعي

// ------------------------------------------------------------------ التصدير
async function exportDialog(ids) {
  ids = [...ids];
  const many = ids.length > 1;
  const first = S.books.get(ids[0]) || {};
  const d = modal(`<h3>تصدير ${many ? arNum(ids.length) + " كتب" : "«" + esc(first.title || "الكتاب") + "»"}</h3>
    <div class="col" style="gap:10px">
      <div class="row"><span>الصيغة:</span><div class="seg" id="ef">${[["bok", "الشاملة القديمة (bok)"], ["epub", "EPUB"], ["doc", "Word"], ["pdf", "PDF"], ["html", "HTML"], ["txt", "نص TXT"]].map(([k, l]) => `<div data-f="${k}">${l}</div>`).join("")}</div></div>
      <div class="row"><span>الحواشي:</span><div class="seg" id="eft"><div data-v="1">مع الحواشي</div><div data-v="0">بدون حواشٍ</div></div>
        <span style="margin-inline-start:12px">الفهرس:</span><div class="seg" id="etc"><div data-v="1">بالفهرس</div><div data-v="0">بدون فهرس</div></div>
        <span style="margin-inline-start:12px">التشكيل:</span><div class="seg" id="ets"><div data-v="1">بالتشكيل</div><div data-v="0">بدون تشكيل</div></div></div>
      <div id="ebok" class="card" style="display:none;line-height:2">
        ${many ? `<label class="ck"><input type="radio" name="ecm" value="1" checked> اجمعها في كتاب واحد (كل كتاب جزء مستقل بترقيمه، وفرع في الفهرس الشجري)</label><br><label class="ck"><input type="radio" name="ecm" value="0"> كل كتاب في ملف مستقل</label>
        <div class="row" id="ecmt"><span>عنوان الكتاب الجامع:</span><input class="in grow" id="etit" value="مجموعة كتب"><span>المؤلف:</span><input class="in" id="eau" style="width:200px" value="${esc(first.author || "")}"></div>` : ""}
        <div class="row"><span>رقم الكتاب في الشاملة (خمسة أرقام):</span><input class="in" id="ebid" style="width:110px" placeholder="آلي"><span class="muted small">إن كان في شاملتك كتاب بالرقم نفسه فاحذفه أولًا.</span></div>
        <div class="muted small">الملف بصيغة الشاملة 3.65 الأصلية (Access 97، ترميز Windows-1256)، مبني على قالب الشاملة نفسها ومقروء بعد الكتابة للتحقق. يُضاف من «إضافة كتب» أو من «إدارة الكتب» في الشاملة.</div></div>
      <div class="muted small" id="edir">يُحفظ في: التنزيلات ← «مكتبتي - تصدير».</div></div>
    <div class="acts"><button class="btn pri" id="ego">${ic("export")} تصدير</button><button class="btn" id="eno">إغلاق</button></div>`, true);
  let fmt = pref("exp_fmt", "bok"), foot = pref("exp_foot", "1"), toc = pref("exp_toc", "1"), tash = pref("exp_tash", "1");
  const sync = () => {
    $$("#ef > div", d).forEach(x => x.classList.toggle("on", x.dataset.f === fmt));
    $$("#eft > div", d).forEach(x => x.classList.toggle("on", x.dataset.v === foot));
    $$("#etc > div", d).forEach(x => x.classList.toggle("on", x.dataset.v === toc));
    $$("#ets > div", d).forEach(x => x.classList.toggle("on", x.dataset.v === tash));
    $("#ebok", d).style.display = fmt === "bok" ? "" : "none";
    const cm = $("input[name=ecm]:checked", d); if ($("#ecmt", d)) $("#ecmt", d).style.display = cm && cm.value === "1" ? "" : "none";
  };
  $$("#ef > div", d).forEach(x => x.onclick = () => { fmt = x.dataset.f; setPref("exp_fmt", fmt); sync(); });
  $$("#eft > div", d).forEach(x => x.onclick = () => { foot = x.dataset.v; setPref("exp_foot", foot); sync(); });
  $$("#etc > div", d).forEach(x => x.onclick = () => { toc = x.dataset.v; setPref("exp_toc", toc); sync(); });
  $$("#ets > div", d).forEach(x => x.onclick = () => { tash = x.dataset.v; setPref("exp_tash", tash); sync(); });
  $$("input[name=ecm]", d).forEach(x => x.onchange = sync);
  sync();
  $("#eno", d).onclick = closeModal;
  $("#ego", d).onclick = async () => {
    const b = $("#ego", d); b.disabled = true; b.innerHTML = `<span class="spin"></span> جارٍ التصدير…`;
    try {
      let r;
      const combineBok = fmt === "bok" && many && ($("input[name=ecm]:checked", d) || {}).value === "1";
      if (tash === "0" && fmt !== "pdf" && !combineBok) { // بلا تشكيل: التصدير بالخيارات كلها في الخلفية
        const st = await api("sh/export", { src: "own", ids, fmt: fmt === "doc" ? "docx" : fmt, tash: false, foot: foot === "1", toc: toc === "1" });
        const j = await waitShJob(st.job, m => b.innerHTML = `<span class="spin"></span> ${esc(m)}`);
        const bad = j.items.filter(i => i.error);
        if (bad.length) throw new Error(bad[0].error);
        r = { files: j.items.map(i => ({ path: i.path, pages: i.pages })), dir: "" };
      } else if (fmt === "bok") {
        const combine = many && ($("input[name=ecm]:checked", d) || {}).value === "1";
        r = await api("x/bok", { books: ids, combine, foot: foot === "1" ? "keep" : "none", toc: toc === "1", bkid: +($("#ebid", d).value || 0), title: $("#etit", d) ? $("#etit", d).value.trim() : "", author: $("#eau", d) ? $("#eau", d).value.trim() : "" });
      } else if (fmt === "pdf") r = await api("x/pdf", { books: ids, foot: foot === "1", toc: toc === "1" });
      else if (!many) { exportBook(ids[0], fmt, foot === "1", toc === "1"); closeModal(); toast("يُحفظ الملف في مجلد التنزيلات"); return; }
      else r = await api("x/files", { books: ids, fmt, foot: foot === "1", toc: toc === "1" });
      closeModal();
      const m = modal(`<h3>تم التصدير</h3><div style="line-height:2">${r.files.map(f => `• ${esc(f.path.split(/[\\/]/).pop())}${f.bkid ? ` — رقمه في الشاملة <b>${f.bkid}</b>، ${arNum(f.pages)} صفحة، ${arNum(f.toc)} عنوانًا في الفهرس` : ""}`).join("<br>")}</div>
        <div class="acts"><button class="btn pri" id="eop">فتح المجلد</button><button class="btn" id="ecl">إغلاق</button></div>`);
      $("#eop", m).onclick = () => { api("reveal", { path: r.files.length ? r.files[0].path : r.dir }); closeModal(); };
      $("#ecl", m).onclick = closeModal;
    } catch (e) { fail(e); b.disabled = false; b.innerHTML = `${ic("export")} تصدير`; }
  };
}

// ------------------------------------------------------------------ إصلاح الكتاب كله (فحص وإحصاء ← تطبيق ← تراجع)
function fixOpsHtml(pfx, o = {}) {
  const ck = (id, on, label) => `<label class="ck"><input type="checkbox" id="${pfx}${id}" ${on ? "checked" : ""}> ${label}</label>`;
  const q = o.quran || {};
  return `<div class="col" style="gap:6px;line-height:1.9">
    <b>كتاب محوَّل من صور (الأدوات العربية، Word أو PDF مصوَّر)</b>
    ${ck("oc", !!o.ocr, "إصلاح ما يفسده التحويل: أرقام الصفحات المنفردة، والأسطر التائهة (6، 127)، والكلمة التي قفزت من سطرها تُرد إلى مكانها، وجمع الأسطر فقرات")}
    <div class="row" style="flex-wrap:wrap;margin-inline-start:22px">${ck("ot", o.ocrToc !== false, "مع فهرس من عناوين الكتاب (الجزء، المحور، الباب، الصفة…)")}${ck("od", !!o.ocrDrop, "واحذف الكلمة القافزة التي لم يُعرف مكانها")}</div>
    <b>الفقرات والأسطر</b>
    ${ck("rf", o.reflow !== false, "ربط الأسطر المكسورة في فقرات (كلمة أو كلمتان في سطر، وسطر فارغ وسط الجملة)")}
    ${ck("st", o.stray !== false, "الحروف والكلمات المبعثرة في سطر وحدها: تُرد إلى مكانها («و» تلتصق بما بعدها)، وإلا تُحذف")}
    ${ck("pu", o.punct !== false, "علامات الترقيم المنفصلة في سطر وحدها (. ، ؛) تُلحق بما قبلها، والرموز المتفرقة (■ • *) تُحذف")}
    ${ck("cl", o.clean !== false, "تنظيف: المحارف الخفية، وبقايا الوورد وأدوات التحويل، والفراغات الزائدة، والمسافة قبل علامات الترقيم")}
    ${ck("hd", !!o.headers, "حذف الرؤوس والتذييلات المتكررة أعلى الصفحات وأسفلها")}
    <b style="margin-top:6px">الحواشي المتداخلة مع المتن</b> <span class="muted small">تُكشف بأرقامها (1) [1] ¹ وبموضعها</span>
    <div class="seg" id="${pfx}ft">${[["off", "لا تغيّر"], ["move", "انقلها إلى أسفل الصفحة"], ["inplace", "اعزلها بخط في مكانها"], ["remove", "احذف الحواشي"]].map(([k, l]) => `<div data-v="${k}" class="${(o.foot || "move") === k ? "on" : ""}">${l}</div>`).join("")}</div>
    ${ck("rr", !!o.refs, "توحيد أرقام الإحالات في المتن إلى (1)")}
    <b style="margin-top:6px">الآيات</b>
    ${ck("qo", !!q.on, "تدقيق الآيات (المعلَّمة وغير المعلَّمة)، والتزام ما استشهد به الكاتب فقط")}
    <div class="row" style="flex-wrap:wrap;margin-inline-start:22px">${ck("qt", q.tashkeel !== false, "بتشكيل المصحف")}${ck("qb", q.brackets !== false, "بين القوسين ﴿ ﴾")}${ck("qr", !!q.ref, "مع رقم الآية [السورة: الآية]")}${ck("qu", q.unmarked !== false, "واكتشف غير المعلَّمة (٤ كلمات فأكثر)")}</div>
    <b style="margin-top:6px">أخرى</b>
    ${ck("sp", !!o.spell, "تصحيح إملائي يتعلم من الكتاب نفسه (ه/ة، ى/ي، الهمزات)")}
    ${ck("ai", !!o.ai, "إصلاح ذكي بالذكاء الاصطناعي للصفحات التي تبقى فيها أسطر مكسورة (أبطأ؛ يحتاج ضبط الذكاء الاصطناعي)")}</div>`;
}
function fixOpsRead(box, pfx) {
  const v = id => { const e = $("#" + pfx + id, box); return e ? e.checked : false; };
  const ft = $("#" + pfx + "ft > div.on", box);
  return { ocr: v("oc"), ocrToc: v("ot"), ocrDrop: v("od"), reflow: v("rf"), stray: v("st"), punct: v("pu"), clean: v("cl"), headers: v("hd"), foot: ft ? ft.dataset.v : "off", refs: v("rr"), spell: v("sp"), ai: v("ai"),
    quran: { on: v("qo"), tashkeel: v("qt"), brackets: v("qb"), ref: v("qr"), unmarked: v("qu") }, toc: v("tc") };
}
function fixOpsBind(box, pfx) { $$("#" + pfx + "ft > div", box).forEach(x => x.onclick = () => $$("#" + pfx + "ft > div", box).forEach(y => y.classList.toggle("on", y === x))); }
function statsHtml(r) {
  const s = r.stats || {}, rows = [["رقم صفحة منفردًا حُذف", s.ocrPageNums], ["سطرًا تائهًا بلا حروف حُذف", s.ocrNoise], ["كلمة قافزة رُدّت إلى مكانها", s.ocrPlaced], ["كلمة قافزة حُذفت", s.ocrDropped],
    ["سطرًا جُمع في فقرته", s.ocrJoined], ["عنوانًا في الفهرس الجديد", s.ocrToc], ["سطرًا مكسورًا وُصل", s.joined], ["منها كلمة أو كلمتان في سطر", s.fragments], ["حرفًا أو كلمة مبعثرة", s.stray], ["علامة ترقيم منفصلة", s.punct],
    ["رمزًا غريبًا", s.symbols], ["محرفًا خفيًا", s.invisible], ["موضع فراغات", s.spaces], ["سطرًا فارغًا وسط الجملة", s.emptyLines], ["كتلة حاشية متداخلة", s.notes],
    ["آية وُجدت", s.quranFound], ["منها مطابقة", s.quranExact], ["منها تختلف عن المصحف", s.quranWrong], ["غير معلَّمة", s.quranUnmarked], ["آية ستتغير", s.quranChanged], ["تصحيحًا إملائيًا", r.spellCount]];
  return `<div class="fxstat">${rows.filter(x => x[1]).map(([l, n]) => `<div><b>${arNum(n)}</b><span>${l}</span></div>`).join("") || `<div class="muted">لم أجد ما يحتاج إصلاحًا بهذه الخيارات.</div>`}</div>`;
}

async function fixBookDialog(id, after) {
  const b = S.books.get(id) || {};
  const saved = pref("fix_ops", null) || {};
  const d = modal(`<h3>إصلاح الكتاب${b.title ? ": " + esc(b.title) : ""}</h3>${fixOpsHtml("fx", saved)}
    <div class="muted small" style="margin-top:8px">أولًا «افحص»: أعرض لك كم وجدت من كل نوع، وعينة قبل وبعد. ولا يتغير شيء حتى تضغط «طبّق». ويُحفظ أصل الكتاب فتستطيع التراجع.</div>
    <div id="fxo"></div>
    <div class="acts"><button class="btn pri" id="fxp">افحص وأحصِ</button><button class="btn" id="fxa" disabled>طبّق على الكتاب كله</button><button class="btn" id="fxu">↶ تراجع عن آخر إصلاح</button><button class="btn ghost" id="fxn">إغلاق</button></div>`, true);
  fixOpsBind(d, "fx");
  $$("input,.seg>div", d).forEach(x => x.addEventListener("click", () => { $("#fxa", d).disabled = true; }));
  $("#fxn", d).onclick = closeModal;
  $("#fxp", d).onclick = async () => {
    const o = $("#fxo", d); o.innerHTML = `<div class="empty"><span class="spin"></span> يُفحص الكتاب صفحة صفحة…</div>`;
    const ops = fixOpsRead(d, "fx"); setPref("fix_ops", ops);
    try {
      const r = await api("x/fix/preview", { book: id, ops });
      o.innerHTML = `<div class="card" style="margin-top:10px"><b>وجدتُ في ${arNum(r.pages)} صفحة — ستتغير ${arNum(r.changed)} صفحة${r.broken ? ` • في ${arNum(r.broken)} صفحة أسطر مكسورة كثيرة` : ""}:</b>${statsHtml(r)}
        ${r.spell && r.spell.length ? `<div class="muted small" style="margin-top:6px">عينة التصحيح الإملائي: ${r.spell.map(esc).join(" • ")}</div>` : ""}
        ${r.toc && r.toc.length ? `<details style="margin-top:6px"><summary>الفهرس الذي سيُبنى (${arNum(r.stats.ocrToc)} عنوانًا)</summary><div style="max-height:30vh;overflow:auto;line-height:1.8">${r.toc.map(t => `<div style="padding-inline-start:${(t.l - 1) * 18}px">${esc(t.t)} <span class="muted small">ص ${arNum(t.p)}</span></div>`).join("")}</div></details>` : ""}
        ${r.sample.map(x => `<div class="fxs"><div class="muted small">صفحة ${esc(x.label)}</div><div class="fxc"><div><div class="muted small">قبل</div><pre>${esc(x.before)}</pre></div><div><div class="muted small">بعد</div><pre>${esc(x.after)}</pre></div></div></div>`).join("")}</div>`;
      $("#fxa", d).disabled = !r.changed && !ops.ai && !(r.toc && r.toc.length);
      $("#fxa", d).textContent = `طبّق على ${arNum(r.changed)} صفحة`;
    } catch (e) { o.innerHTML = `<div class="empty err">${esc(e.message)}</div>`; }
  };
  $("#fxa", d).onclick = async () => {
    try {
      const r = await api("x/fix/apply", { book: id, ops: fixOpsRead(d, "fx") });
      closeModal(); toast(`أُصلحت ${arNum(r.changed)} صفحة${r.job ? " — والإصلاح الذكي يعمل في «سجل الاستيراد»" : ""}`, 5000);
      if (r.job) watchJobs();
      Tabs.refresh("book"); after && after();
    } catch (e) { fail(e); }
  };
  $("#fxu", d).onclick = async () => {
    if (!await confirmDlg("إعادة الكتاب إلى ما كان عليه قبل آخر إصلاح شامل؟", "تراجع")) return;
    try { const r = await api("x/fix/undo", { book: id }); toast(`أُعيدت ${arNum(r.pages)} صفحة`); Tabs.refresh("book"); after && after(); } catch (e) { fail(e); }
  };
}

// ------------------------------------------------------------------ تدقيق الآيات في صفحة (بإحصاء وخيارات)
async function quranDialog(text, onApply) {
  const o = pref("quran_ops", { tashkeel: true, brackets: true, ref: false, unmarked: true });
  let r;
  try { r = await api("x/quran/scan", { text, opts: o }); } catch (e) { return fail(e); }
  const d = modal(`<h3>الآيات في هذه الصفحة</h3>
    <div class="fxstat"><div><b>${arNum(r.items.length)}</b><span>آية وُجدت</span></div><div><b>${arNum(r.exact)}</b><span>مطابقة للمصحف</span></div><div><b>${arNum(r.wrong)}</b><span>تختلف</span></div><div><b>${arNum(r.unmarked)}</b><span>بلا قوسين</span></div></div>
    <div id="qlist" style="max-height:40vh;overflow:auto;margin:10px 0"></div>
    <div class="row" style="flex-wrap:wrap"><label class="ck"><input type="checkbox" id="qt" ${o.tashkeel ? "checked" : ""}> أضف تشكيل المصحف</label><label class="ck"><input type="checkbox" id="qb" ${o.brackets ? "checked" : ""}> ضعها بين ﴿ ﴾</label>
      <label class="ck"><input type="checkbox" id="qr" ${o.ref ? "checked" : ""}> أضف [السورة: الآية]</label><label class="ck"><input type="checkbox" id="qu" ${o.unmarked ? "checked" : ""}> مع غير المعلَّمة</label></div>
    <div class="muted small">يلتزم بما استشهد به الكاتب: نصف آية يبقى نصف آية، ولا يزيد عليها.</div>
    <div class="acts">${onApply ? `<button class="btn pri" id="qa">طبّق على الصفحة</button>` : ""}<button class="btn" id="qn">إغلاق</button></div>`, true);
  $("#qlist", d).innerHTML = r.items.length ? r.items.map(x => `<div class="card" style="margin-bottom:6px"><div class="row"><span class="verdict ${x.marked ? (x.exact ? "v2" : "v1") : "v1"}">${x.marked ? (x.exact ? "مطابقة" : "تختلف") : "بلا قوسين"}</span><b>${esc(x.ref)}</b></div>
    <div style="font-family:var(--read);font-size:17px;line-height:1.9">${esc(x.found)}</div><div style="font-family:var(--read);font-size:17px;line-height:1.9;color:var(--quran,#1f6f43)">${esc(x.mushaf)}</div></div>`).join("") : `<div class="empty">لم أجد آيات في هذه الصفحة.</div>`;
  $("#qn", d).onclick = closeModal;
  if (onApply) $("#qa", d).onclick = async () => {
    const opts = { tashkeel: $("#qt", d).checked, brackets: $("#qb", d).checked, ref: $("#qr", d).checked, unmarked: $("#qu", d).checked };
    setPref("quran_ops", opts);
    try { const a = await api("x/quran/apply", { text, opts }); closeModal(); onApply(a.text); toast(`تغيّرت ${arNum(a.changed)} آية من ${arNum(a.found)}`); } catch (e) { fail(e); }
  };
}

// ------------------------------------------------------------------ أدوات العربية: مجلد مراقب وقسم للمراجعة
async function arabiDialog() {
  await loadState();
  let st = await api("x/arabi/status");
  const d = modal(`<h3>أدوات العربية (arabi.tools)</h3>
    <div class="muted" style="line-height:1.9">تفرّغ «أدوات العربية» الكتب المصوّرة إلى Word على الإنترنت. نزّل الملف كالعادة، فيلتقطه البرنامج من المجلد الذي تحدده، ويصلحه بالخيارات أدناه، ويضعه في قسم خاص للمراجعة.</div>
    <div class="row" style="margin-top:8px"><button class="btn" id="ao">🌐 افتح أدوات العربية</button></div>
    <div class="card" style="margin-top:10px;line-height:2">
      <div class="row"><span>المجلد:</span><code id="adir" class="grow">${esc(st.dir)}</code><button class="btn sm" id="apick">تغيير…</button></div>
      <div class="row"><span>إلى القسم:</span><select class="in" id="acat"><option value="-1">«محوّل بأدوات العربية — للمراجعة» (يُنشأ آليًا)</option>${S.cats.map(c => `<option value="${c.id}">${esc(c.name)}</option>`).join("")}</select></div>
      <div class="row"><span>اسم الملف يحتوي (اختياري):</span><input class="in" id="apat" style="width:200px" value="${esc(st.pattern || "")}" placeholder="مثل: arabi"></div>
      <label class="ck"><input type="checkbox" id="awatch" ${st.watch ? "checked" : ""}> التقط الملفات الجديدة آليًا ما دام البرنامج مفتوحًا</label></div>
    <h4 style="margin:12px 0 4px">ما يُفعل بكل ملف عند استيراده</h4>
    ${fixOpsHtml("ar", st.ops)}<label class="ck"><input type="checkbox" id="artc" ${st.ops.toc !== false ? "checked" : ""}> فهرسة آلية إن لم يكن في الملف فهرس</label>
    <div class="card" style="margin-top:10px"><b id="anew"></b><div id="alist" class="muted small"></div></div>
    <div class="acts"><button class="btn pri" id="asave">احفظ الإعدادات</button><button class="btn" id="ago">استورد الجديد الآن</button><button class="btn ghost" id="aseen">تجاهل الموجود</button><button class="btn" id="an">إغلاق</button></div>`, true);
  fixOpsBind(d, "ar");
  if (st.cat > 0) $("#acat", d).value = String(st.cat);
  const drawNew = () => { $("#anew", d).textContent = st.new.length ? `${arNum(st.new.length)} ملفًا جديدًا في المجلد:` : "لا ملفات جديدة في المجلد."; $("#alist", d).innerHTML = st.new.slice(0, 12).map(f => "• " + esc(f.name)).join("<br>"); };
  drawNew();
  const save = async () => { const ops = fixOpsRead(d, "ar"); ops.toc = $("#artc", d).checked; st = await api("x/arabi/set", { ops, cat: +$("#acat", d).value, pattern: $("#apat", d).value.trim(), watch: $("#awatch", d).checked }); drawNew(); };
  $("#ao", d).onclick = () => api("open", { url: "https://arabi.tools/" });
  $("#apick", d).onclick = async () => { st = await api("x/arabi/pickdir", {}); $("#adir", d).textContent = st.dir; drawNew(); };
  $("#asave", d).onclick = async () => { await save(); toast("حُفظت إعدادات أدوات العربية"); };
  $("#ago", d).onclick = async () => { await save(); const r = await api("x/arabi/scan", {}); if (r.job > 0) { closeModal(); watchJobs(); toast("يُستورد ويُصلح…"); } else toast("لا ملفات جديدة"); };
  $("#aseen", d).onclick = async () => { st = await api("x/arabi/set", { markAllSeen: true }); drawNew(); };
  $("#an", d).onclick = closeModal;
}

// ------------------------------------------------------------------ القراءة الصوتية (أصوات Windows الطبيعية عبر Edge)
const TTS = { on: false, reader: null, q: [], i: 0 };
function ttsVoices() { return speechSynthesis.getVoices().filter(v => /^ar/i.test(v.lang)); }
async function ttsPrep(text) { try { return (await api("x/tts", { text, secs: pref("tts_secs", true) })).text; } catch (e) { return text; } }
async function ttsSpeakPage(reader) {
  const pg = reader.cur || await reader.page(reader.pno);
  let t = pg.body || "";
  if (pref("tts_foot", false) && pg.foot) t += "\n" + pg.foot;
  t = await ttsPrep(t);
  TTS.q = t.split(/\n+/).map(x => x.trim()).filter(Boolean); TTS.i = 0; TTS.reader = reader;
  ttsNext();
}
function ttsNext() {
  if (!TTS.on) return;
  if (TTS.i >= TTS.q.length) { // الصفحة التالية
    const r = TTS.reader; if (!r || r.pno + 1 >= r.b.pages) { ttsStop(); return; }
    r.go(r.pno + 1); setTimeout(() => ttsSpeakPage(r), 700); return;
  }
  const u = new SpeechSynthesisUtterance(TTS.q[TTS.i++]);
  const vs = ttsVoices(), want = pref("tts_voice", "");
  u.voice = vs.find(v => v.name === want) || vs.find(v => /Natural|Online/i.test(v.name)) || vs[0] || null;
  u.lang = u.voice ? u.voice.lang : "ar-SA";
  u.rate = +pref("tts_rate", 1); u.pitch = +pref("tts_pitch", 1);
  u.onend = () => ttsNext(); u.onerror = () => ttsNext();
  speechSynthesis.speak(u);
}
function ttsStop() { TTS.on = false; speechSynthesis.cancel(); $$(".ib[data-a=tts]").forEach(b => b.classList.remove("on")); }
function ttsToggle(reader, btn) {
  if (TTS.on) return ttsStop();
  if (!ttsVoices().length) toast("لا صوت عربي في Windows: الإعدادات ← الوقت واللغة ← الكلام ← إضافة أصوات ← العربية. وأصوات Edge الطبيعية تظهر مع الإنترنت.", 7000);
  TTS.on = true; if (btn) btn.classList.add("on"); ttsSpeakPage(reader);
}
function ttsSettings(box) {
  const draw = () => {
    const vs = ttsVoices();
    box.innerHTML = `<div class="col" style="gap:8px"><div class="row"><span>الصوت:</span><select class="in" id="tv">${vs.map(v => `<option ${pref("tts_voice", "") === v.name ? "selected" : ""}>${esc(v.name)}</option>`).join("") || "<option>لا صوت عربي بعد</option>"}</select><button class="btn sm" id="tt">جرّب</button></div>
      <div class="row"><span>السرعة</span><input type="range" id="tr" min="0.6" max="1.6" step="0.05" value="${pref("tts_rate", 1)}"><span>طبقة الصوت</span><input type="range" id="tp" min="0.6" max="1.4" step="0.05" value="${pref("tts_pitch", 1)}"></div>
      <label class="ck"><input type="checkbox" id="tf" ${pref("tts_foot", false) ? "checked" : ""}> اقرأ الحواشي أيضًا</label>
      <label class="ck"><input type="checkbox" id="ts" ${pref("tts_secs", true) ? "checked" : ""}> اقرأ الثواني في الأوقات (00:03:24 ← «عند الدقيقة الثالثة و٢٤ ثانية»)</label>
      <div class="muted small">لا تُقرأ الروابط ولا الرموز ولا الأرقام الطويلة. أصوات Microsoft الطبيعية بالعربية (حامد، زارية، شاكر…) تأتي مع Edge. وصوت «عبد الله» من ElevenLabs متاح في تطبيق ElevenReader على الهاتف، أما على Windows فتفتح نسخته على الإنترنت من زر «ElevenReader» في القارئ.</div></div>`;
    $("#tv", box).onchange = e => setPref("tts_voice", e.target.value);
    $("#tr", box).onchange = e => setPref("tts_rate", +e.target.value);
    $("#tp", box).onchange = e => setPref("tts_pitch", +e.target.value);
    $("#tf", box).onchange = e => setPref("tts_foot", e.target.checked);
    $("#ts", box).onchange = e => setPref("tts_secs", e.target.checked);
    $("#tt", box).onclick = async () => { speechSynthesis.cancel(); const u = new SpeechSynthesisUtterance(await ttsPrep("بسم الله الرحمن الرحيم. قال في الحلقة 00:03:24 كذا، والرابط https://example.com/x?id=13.")); const v = ttsVoices().find(v => v.name === pref("tts_voice", "")) || ttsVoices()[0]; if (v) { u.voice = v; u.lang = v.lang; } u.rate = +pref("tts_rate", 1); u.pitch = +pref("tts_pitch", 1); speechSynthesis.speak(u); };
  };
  draw();
  speechSynthesis.onvoiceschanged = draw;
}

async function autoTocDialog(id, after) {
  const ok = await confirmDlg("فهرسة آلية للكتاب من عناوينه («باب»، «فصل»، «كتاب»، «مسألة»… والأسطر القصيرة البارزة)؟ يُستبدل الفهرس الحالي. الدقة من «الإعدادات ← القراءة».", "افهرس");
  if (!ok) return;
  try { const r = await api("toc/auto?book=" + id); toast("الفهرس الجديد: " + arNum(r.count) + " عنوانًا"); after && after(); } catch (e) { fail(e); }
}

// ------------------------------------------------------------------ التعرف الضوئي على الكتب المصوّرة
async function ocrDialog(pdfName) {
  let st = await api("x/ocr/status").catch(() => ({}));
  await loadState();
  const d = modal(`<h3>التعرف الضوئي على كتاب مصوّر (PDF)</h3>
    <div id="ocs" class="card" style="line-height:1.9"></div>
    <div class="col" style="gap:8px;margin-top:10px;line-height:1.9">
      <div class="row"><span>إلى القسم:</span><select class="in" id="occ"><option value="-1">بانتظار التصنيف</option>${S.cats.map(c => `<option value="${c.id}">${esc(c.name)}</option>`).join("")}</select>
        <span>المؤلف:</span><input class="in" id="oca" style="width:220px"></div>
      <div class="row"><span>الحواشي:</span><div class="seg" id="ocf"><div data-v="move">افصلها إلى أسفل الصفحة</div><div data-v="keep">اتركها كما هي</div><div data-v="remove">بدون حواشٍ</div></div></div>
      <div class="row"><span>الفهرس:</span><div class="seg" id="oct"><div data-v="1">فهرسة آلية</div><div data-v="0">بلا فهرس (أفهرسه بنفسي)</div></div></div>
      <label class="ck"><input type="checkbox" id="ocl" checked> تنظيف النص، وحذف الرؤوس المتكررة وأرقام الصفحات (ويُحفظ الرقم المطبوع للصفحة)</label>
      <label class="ck"><input type="checkbox" id="ocx"> استعمل طبقة النص في PDF إن كانت سليمة (أسرع؛ وتُترك إن كانت مقلوبة أو مشوهة)</label>
      <div class="row"><span>الدقة:</span><select class="in" id="ocd"><option value="250">250 نقطة (أسرع)</option><option value="300" selected>300 نقطة (موصى بها)</option><option value="400">400 نقطة (للخطوط الصغيرة)</option></select></div></div>
    <div class="acts"><button class="btn pri" id="ocg">${ic("import")} اختر الملفات وابدأ</button><button class="btn" id="ocn">إغلاق</button></div>`, true);
  const drawSt = () => {
    $("#ocs", d).innerHTML = st.tesseract
      ? `✓ Tesseract موجود: <code>${esc(st.tesseract)}</code><br>${st.arabic ? "✓ نموذج العربية موجود" + (st.own ? " (الأدق tessdata_best)" : "") : "⚠ نموذج العربية غير موجود"} — <a href="#" id="ocm">تنزيل النموذج الأدق للعربية (نحو ١٢ م.ب)</a>`
      : `⚠ لم أجد Tesseract على حاسوبك. هو برنامج مفتوح المصدر للتعرف على الحروف، ويدعم العربية جيدًا.<br>
         ١) نزّله من <a href="#" id="ocd1">صفحة جامعة مانهايم (UB-Mannheim)</a> وثبّته، واختر Arabic عند التثبيت.<br>٢) ثم اضغط <a href="#" id="ocr">أعد الفحص</a>، أو <a href="#" id="ocp">حدد مكان tesseract.exe</a>.
         <div class="muted small" style="margin-top:4px">بديل على الإنترنت: «الأدوات العربية» (arabi.tools) تفرّغ المصوّر إلى Word، ثم تستورد ملف Word هنا وتصلحه من «إصلاح الكتاب».</div>`;
    const a = id => $("#" + id, d);
    if (a("ocm")) a("ocm").onclick = async e => { e.preventDefault(); await api("x/ocr/lang"); watchJobs(); toast("يُنزَّل نموذج العربية…"); };
    if (a("ocd1")) a("ocd1").onclick = e => { e.preventDefault(); api("open", { url: "https://github.com/UB-Mannheim/tesseract/wiki" }); };
    if (a("ocr")) a("ocr").onclick = async e => { e.preventDefault(); st = await api("x/ocr/status"); drawSt(); };
    if (a("ocp")) a("ocp").onclick = async e => { e.preventDefault(); st = await api("x/ocr/pick", {}); drawSt(); };
  };
  drawSt();
  let foot = "move", toc = "1";
  $$("#ocf > div", d).forEach(x => { x.classList.toggle("on", x.dataset.v === foot); x.onclick = () => { foot = x.dataset.v; $$("#ocf > div", d).forEach(y => y.classList.toggle("on", y === x)); }; });
  $$("#oct > div", d).forEach(x => { x.classList.toggle("on", x.dataset.v === toc); x.onclick = () => { toc = x.dataset.v; $$("#oct > div", d).forEach(y => y.classList.toggle("on", y === x)); }; });
  $("#ocn", d).onclick = closeModal;
  $("#ocg", d).onclick = async () => {
    if (!st.tesseract) return toast("ثبّت Tesseract أولًا", 4000);
    const body = { cat: +$("#occ", d).value, author: $("#oca", d).value.trim(), foot, toc: toc === "1", clean: $("#ocl", d).checked, textLayer: $("#ocx", d).checked, dpi: +$("#ocd", d).value };
    if (pdfName) body.pdf = pdfName;
    try { const r = await api("x/ocr/import", body); if (r.job > 0) { closeModal(); watchJobs(); toast("بدأ التعرف الضوئي؛ تتابعه في «سجل الاستيراد»", 5000); } } catch (e) { fail(e); }
  };
}

// ------------------------------------------------------------------ الأغلفة من الإنترنت (تقرير ثم موافقة)
async function coversDialog(ids, after) {
  const d = modal(`<h3>أغلفة من الإنترنت لـ ${arNum(ids.length)} كتاب</h3><div id="cvr"><div class="empty"><span class="spin"></span> يُبحث في أرشيف الإنترنت وGoogle Books…</div></div>
    <div class="acts"><button class="btn pri" id="cva" disabled>ألصق ما اخترته</button><button class="btn" id="cvn">إغلاق</button></div>`, true);
  $("#cvn", d).onclick = closeModal;
  let r;
  try { r = await api("x/covers/find", { books: ids.slice(0, 60) }); } catch (e) { $("#cvr", d).innerHTML = `<div class="empty err">${esc(e.message)}</div>`; return; }
  const choice = new Map();
  const box = $("#cvr", d); box.innerHTML = "";
  const found = r.items.filter(x => x.cands.length).length;
  box.appendChild(el(`<div class="muted" style="margin-bottom:8px">وجدتُ مرشحين لـ ${arNum(found)} من ${arNum(r.items.length)}. اختر غلافًا لكل كتاب (أو اتركه)، ثم «ألصق».</div>`));
  r.items.forEach(it => {
    const row = el(`<div class="cvrow"><div class="cvt"><b>${esc(it.title)}</b><span class="muted small">${esc(it.author || "")}</span></div><div class="cvc"></div></div>`);
    const c = $(".cvc", row);
    if (!it.cands.length) c.appendChild(el(`<span class="muted small">لم يُعثر على غلاف</span>`));
    it.cands.forEach(x => {
      const im = el(`<div class="cvi" title="${esc(x.src)}: ${esc(x.label)}"><img loading="lazy" src="/api/proxy?url=${encodeURIComponent(x.img)}"><span>${esc(x.src)}</span></div>`);
      im.onclick = () => { if (choice.get(it.book) === x.img) { choice.delete(it.book); im.classList.remove("on"); } else { $$(".cvi", c).forEach(y => y.classList.remove("on")); im.classList.add("on"); choice.set(it.book, x.img); } $("#cva", d).disabled = !choice.size; };
      $("img", im).onerror = () => im.remove();
      c.appendChild(im);
    });
    box.appendChild(row);
  });
  $("#cva", d).onclick = async () => {
    try { const res = await api("x/covers/apply", { items: [...choice].map(([book, img]) => ({ book, img })) }); closeModal(); toast(`أُلصق ${arNum(res.done)} غلافًا`); after && after(); } catch (e) { fail(e); }
  };
}

// ------------------------------------------------------------------ أشكال الأغلفة والرفوف
const COVER_STYLES = [["grad", "تدرّج بإطار"], ["classic", "تجليد كلاسيكي"], ["ornament", "زخرفة هندسية"], ["leather", "جلد وذهب"], ["minimal", "بسيط"], ["spine", "كعوب على الرف"]];
const SHELF_STYLES = [["grid", "شبكة"], ["shelf", "رفوف خشبية"], ["compact", "مضغوط"]];
const TITLE_STYLES = [["full", "العنوان كاملًا"], ["split", "العنوان الرئيس كبيرًا والفرعي صغيرًا"], ["initial", "رمز الكتاب (أول حرف) والعنوان"]];
function coverStyleClass() { return "cs-" + pref("coverStyle", "grad") + " ts-" + pref("titleStyle", "full"); }
function coverTitleHtml(title) {
  const t = title || "", st = pref("titleStyle", "full");
  if (st === "split") { const m = t.match(/^(.+?)\s*[:،(=\-–]\s*(.+)$/); if (m) return `<span class="m">${esc(m[1].slice(0, 50))}</span><span class="s">${esc(m[2].slice(0, 60))}</span>`; }
  if (st === "initial") return `<span class="ini">${esc((t.replace(/^(ال|كتاب\s+)/, "").trim()[0]) || "ك")}</span><span class="s">${esc(t.slice(0, 60))}</span>`;
  return `<span>${esc(t.slice(0, 70))}</span>`;
}
function applyShelf() {
  const r = document.documentElement.style;
  r.setProperty("--cvw", pref("coverW", 150) + "px");
  document.body.dataset.shelf = pref("shelf", "grid");
  document.body.dataset.bg = pref("paperbg", "plain");
}

// ------------------------------------------------------------------ سمات إضافية جاهزة
const MORE_THEMES = [["th-emerald", "الزمردي الفاخر", "#e6efe9", "#0f4d36"], ["th-maroon", "العنابي", "#f2e8e4", "#5e1a24"], ["th-indigo", "النيلي الليلي", "#10131f", "#8ea2ff"],
  ["th-gray", "الرمادي الهادئ", "#eceef0", "#3b4250"], ["th-sand", "الرملي", "#efe6d3", "#7a5a2b"], ["th-olive", "الزيتوني", "#ebeedd", "#4b5320"], ["th-contrast", "تباين عالٍ", "#ffffff", "#000000"]];
const PAPER_BG = [["plain", "سادة"], ["paper", "ورق ملمسه خفيف"], ["lined", "مسطّر"], ["parchment", "رقّ قديم"], ["dark", "داكن هادئ للقراءة ليلًا"]];

function lookSettings(box) {
  box.innerHTML = `<div class="col" style="gap:10px">
    <div class="row"><span>شكل الغلاف:</span><div class="seg" id="lcs">${COVER_STYLES.map(([k, l]) => `<div data-v="${k}">${l}</div>`).join("")}</div></div>
    <div class="row"><span>العنوان على الغلاف:</span><div class="seg" id="lts">${TITLE_STYLES.map(([k, l]) => `<div data-v="${k}">${l}</div>`).join("")}</div></div>
    <div class="row"><span>عرض الكتب:</span><div class="seg" id="lsh">${SHELF_STYLES.map(([k, l]) => `<div data-v="${k}">${l}</div>`).join("")}</div>
      <span class="muted">حجم الغلاف</span><input type="range" id="lcw" min="90" max="240" step="10" value="${pref("coverW", 150)}"><b id="lcwv">${pref("coverW", 150)}</b></div>
    <div class="row"><span>خلفية صفحة القراءة:</span><div class="seg" id="lpb">${PAPER_BG.map(([k, l]) => `<div data-v="${k}">${l}</div>`).join("")}</div></div>
    <div class="row" id="lprev" style="gap:14px"></div>
    <div class="muted small">الأغلفة المولّدة ألوان وأشكال بالـCSS فلا تستهلك الذاكرة. ولصورة حقيقية: من قائمة الكتاب (الزر الأيمن) «الغلاف: صورة من حاسوبك» أو «ابحث عنه في الإنترنت»، أو حدد كتبًا كثيرة في المكتبة ثم «أغلفة من الإنترنت» فيعرض تقريرًا توافق عليه قبل الإلصاق.</div></div>`;
  const seg = (id, key, def, after) => $$("#" + id + " > div", box).forEach(x => { x.classList.toggle("on", x.dataset.v === pref(key, def)); x.onclick = async () => { await setPref(key, x.dataset.v); $$("#" + id + " > div", box).forEach(y => y.classList.toggle("on", y === x)); applyShelf(); prev(); after && after(); }; });
  const prev = () => { const p = $("#lprev", box); p.innerHTML = ""; [{ id: 1, title: "بداية المجتهد ونهاية المقتصد" }, { id: 2, title: "الموافقات: في أصول الشريعة" }, { id: 3, title: "إحياء علوم الدين" }].forEach(b => p.appendChild(el(`<div class="bk" style="width:var(--cvw)">${coverHtml(b)}<div class="t">${esc(b.title)}</div></div>`))); };
  seg("lcs", "coverStyle", "grad"); seg("lts", "titleStyle", "full"); seg("lsh", "shelf", "grid"); seg("lpb", "paperbg", "plain", () => Tabs.refresh("book"));
  $("#lcw", box).oninput = e => { $("#lcwv", box).textContent = e.target.value; setPref("coverW", +e.target.value); applyShelf(); };
  prev();
}

// ------------------------------------------------------------------ حساباتك في الذكاء الاصطناعي
function aiAccounts(box) {
  box.innerHTML = `<div style="line-height:2">
    <b>اربط حسابك</b> — يعمل البرنامج بأي مزوّد بطريقة OpenAI. اشتراكات المواقع (ChatGPT Plus وGemini Advanced) لا تعطي البرامج الأخرى مفتاحًا، لكن:
    <div class="row" style="margin:6px 0;flex-wrap:wrap"><button class="btn sm" data-u="https://aistudio.google.com/apikey">مفتاح Gemini المجاني بحساب Google</button><button class="btn sm" data-u="https://platform.openai.com/api-keys">مفتاح OpenAI (حساب المطورين)</button>
      <button class="btn sm" data-u="https://console.groq.com/keys">مفتاح Groq المجاني</button><button class="btn sm" data-u="https://openrouter.ai/keys">مفتاح OpenRouter</button><button class="btn sm" data-u="https://ollama.com/download">Ollama على حاسوبك (بلا إنترنت)</button></div>
    <b>اختبر:</b> بعد لصق المفتاح اضغط «اختبار» أعلاه؛ إن ظهر خطأ فالرسالة تقول السبب (مفتاح خطأ، أو نموذج غير موجود، أو حد الاستعمال).<br>
    سجّل دخولك في الصفحة، وانسخ المفتاح، والصقه في «المفتاح» أعلاه، ثم «اختبار».<br>
    <b>واستعمال اشتراكك مباشرة:</b> في القارئ والبحث، الزر الأيمن على نص محدد ← «اسأل ChatGPT» أو «اسأل Gemini» يفتح الموقع بحسابك والنص جاهز.</div>`;
  $$("[data-u]", box).forEach(b => b.onclick = () => api("open", { url: b.dataset.u }));
}
function askWeb(site, text) {
  const q = "أنا باحث في التراث. " + (text || "").slice(0, 6000);
  if (site === "chatgpt") return api("open", { url: "https://chatgpt.com/?q=" + encodeURIComponent(q) });
  navigator.clipboard.writeText(q).catch(() => { });
  api("open", { url: site === "gemini" ? "https://gemini.google.com/app" : "https://claude.ai/new" });
  toast("نُسخ النص؛ الصقه في الموقع (Ctrl+V)", 5000);
}
document.addEventListener("contextmenu", e => {
  const sel = String(getSelection() || "").trim();
  if (!sel || sel.length < 3 || e.target.closest("input,textarea,.tab")) return;
  if (!e.target.closest(".rscroll,.smain,.xsnip,#xpb,.page")) return;
  e.preventDefault();
  menu(e.clientX, e.clientY, [["نسخ", () => navigator.clipboard.writeText(sel)], ["🔎 ابحث عنه في مكتبتي", () => openSearch({ q: sel.slice(0, 120), run: true, fresh: true })],
    ["🌐 ابحث عنه في المكتبات الكبرى", () => openXSearch({ q: sel.slice(0, 120) })], ["التحقيق فيه", () => openTahqiq(sel)], "-",
    ["اسأل ChatGPT (بحسابك)", () => askWeb("chatgpt", sel)], ["اسأل Gemini (بحسابك)", () => askWeb("gemini", sel)]]);
});

// ------------------------------------------------------------------ مكتبات الحاسوب: الشاملة 4 والشاملة 3.65 المنصّبتان (قراءة فقط)
const LSRC = { s4: "الشاملة 4", s3: "الشاملة 3.65" };
async function waitShJob(id, onStatus) {
  for (;;) {
    await new Promise(r => setTimeout(r, 700));
    let l; try { l = await api("jobs"); } catch (e) { continue; }
    const j = l.find(x => x.id === id);
    if (!j) continue;
    if (onStatus) onStatus(j.status || "");
    if (!j.running) return j;
  }
}
const kbSize = n => n > 1048576 ? (n / 1048576).toFixed(1) + " م.ب" : Math.max(1, Math.round(n / 1024)) + " ك.ب";
// تصدير بالخيارات كلها (الصيغة، التشكيل، الحواشي، الفهرس) في الخلفية: من مكتبتي أو من المكتبتين المنصّبتين
async function shExportDialog(src, ids, title) {
  const d = modal(`<h3>تصدير ${ids.length > 1 ? arNum(ids.length) + " كتب" : "«" + esc(title || "الكتاب") + "»"}${src !== "own" ? " من " + LSRC[src] : ""}</h3>
    <div class="col" style="gap:10px">
      <div class="row"><span>الصيغة:</span><div class="seg" id="xf">${[["bok", "الشاملة 3.65 (bok)"], ["epub", "EPUB"], ["docx", "Word"], ["doc", "Word متوافق"], ["html", "HTML"], ["txt", "نص TXT"]].map(([k, l]) => `<div data-f="${k}">${l}</div>`).join("")}</div></div>
      <div class="row"><label class="ck"><input type="checkbox" id="xt" checked> بالتشكيل</label><label class="ck"><input type="checkbox" id="xh" checked> بالحواشي</label><label class="ck"><input type="checkbox" id="xc" checked> بالفهرس</label></div>
      <div class="muted small">ملف الشاملة 3.65 بحجم نصه كما تصدّر الشاملة نفسها (لا يُنفخ). يجري التصدير في الخلفية، فلا تتوقف الواجهة مع الكتب الكبيرة.</div>
      <div id="xr"></div></div>
    <div class="acts"><button class="btn pri" id="xgo">${ic("export")} تصدير</button><button class="btn" id="xno">إغلاق</button></div>`);
  let fmt = pref("shx_fmt", "epub");
  const sync = () => $$("#xf > div", d).forEach(x => x.classList.toggle("on", x.dataset.f === fmt));
  $$("#xf > div", d).forEach(x => x.onclick = () => { fmt = x.dataset.f; setPref("shx_fmt", fmt); sync(); });
  sync();
  $("#xno", d).onclick = closeModal;
  $("#xgo", d).onclick = async () => {
    const b = $("#xgo", d), xr = $("#xr", d); b.disabled = true;
    try {
      const st = await api("sh/export", { src, ids, fmt, tash: $("#xt", d).checked, foot: $("#xh", d).checked, toc: $("#xc", d).checked });
      const j = await waitShJob(st.job, m => xr.innerHTML = `<span class="spin"></span> ${esc(m)}`);
      const ok = j.items.filter(i => !i.error), bad = j.items.filter(i => i.error);
      xr.innerHTML = ok.map(f => `<div>✓ ${esc(f.name)} — ${kbSize(f.size)}</div>`).join("") + bad.map(f => `<div class="err">✕ ${esc(f.error)}</div>`).join("")
        + (ok.length ? `<button class="btn sm" id="xop">${ic("folder", 16)} فتح المجلد</button>` : "");
      if (ok.length) $("#xop", d).onclick = () => api("reveal", { path: ok[0].path });
    } catch (e) { xr.innerHTML = `<span class="err">${esc(e.message)}</span>`; }
    b.disabled = false;
  };
}
function openLocalLibs() { Tabs.open("local", "local", "مكتبات الحاسوب", renderLocalLibs); }
async function renderLocalLibs(t) {
  const st = t.data; st.src = st.src || "s4"; st.sel = st.sel || new Set();
  t.view.innerHTML = `<div class="pad"><h1>مكتبات الحاسوب</h1>
    <div class="muted" style="margin-bottom:12px">الشاملة 4 ومكتبة الشاملة 3.65 المنصّبتان على حاسوبك: تُقرآن قراءة فقط ولا يُكتب فيهما شيء. استورد منهما إلى مكتبتي بالأقسام والفهارس، أو صدّر منهما مباشرة.</div>
    <div class="row" style="gap:12px;align-items:stretch" id="lpaths"></div>
    <div class="card" style="margin-top:14px"><div class="row"><div class="seg" id="lsrc"><div data-s="s4">الشاملة 4</div><div data-s="s3">الشاملة 3.65</div></div>
      <select class="in" id="lcat" style="min-width:220px"></select><input class="in grow" id="lq" placeholder="تصفية باسم الكتاب أو المؤلف"><span class="muted small" id="lcount"></span></div>
      <div class="row" style="margin-top:8px"><label class="ck"><input type="checkbox" id="lall"> تحديد الكل</label><span class="grow"></span>
        <button class="btn pri" id="limp">${ic("jobs", 16)} استيراد المحدد إلى مكتبتي</button><button class="btn" id="lexp">${ic("export", 16)} تصدير المحدد…</button></div>
      <div id="lbooks" style="max-height:52vh;overflow:auto;margin-top:8px"></div></div></div>`;
  let status = {};
  const paths = async () => {
    try { status = await api("sh/status"); } catch (e) { status = {}; }
    const box = $("#lpaths", t.view); box.innerHTML = "";
    [["s4", "قاعدة بيانات الشاملة 4", "مجلد الشاملة 4 (مثل D:\\shamela4) أو مجلد database داخله"], ["s3", "مكتبة الشاملة 3.65", "مجلد الشاملة الذي فيه Books وFiles"]].forEach(([k, n, h]) => {
      const s = status[k] || {};
      const c = el(`<div class="card grow"><b>${n}</b><div class="muted small">${h}</div>
        <div class="row" style="margin-top:6px"><input class="in grow" style="direction:ltr" value="${esc(s.path || "")}"><button class="btn sm" data-a="pick">${ic("folder", 16)} اختيار…</button><button class="btn sm" data-a="set">حفظ</button><button class="btn sm pri" data-a="check">فحص</button></div>
        <div class="small ${s.ok ? "" : "err"}" style="margin-top:6px">${s.ok ? "✓ متصلة: " + arNum(s.books) + " كتابًا" : esc(s.err || "")}</div><div class="rep small"></div></div>`);
      $('[data-a="pick"]', c).onclick = async () => { await api("sh/path/pick", { kind: k }); await paths(); if (st.src === k) loadCats(); };
      $('[data-a="set"]', c).onclick = async () => { await api("sh/path/set", { kind: k, path: $("input", c).value }); await paths(); if (st.src === k) loadCats(); };
      $('[data-a="check"]', c).onclick = async () => {
        const rep = $(".rep", c); rep.innerHTML = `<span class="spin"></span>`;
        const r = await api("sh/check?src=" + k).catch(e => ({ ok: false, err: e.message }));
        const sm = r.sample;
        rep.innerHTML = r.ok ? `✓ ${arNum(r.books)} كتابًا في ${arNum(r.cats)} قسمًا${sm ? ` — قرأت «${esc(sm.title)}»: ${arNum(sm.pages)} صفحة و${arNum(sm.toc)} عنوانًا` : ""}<details><summary>التفاصيل</summary><pre style="white-space:pre-wrap;direction:ltr;text-align:left;font-size:11px">${esc(JSON.stringify(r, null, 1))}</pre></details>` : `<span class="err">${esc(r.err)}</span>`;
      };
      box.appendChild(c);
    });
  };
  let books = [], cats = [];
  const draw = () => {
    const f = norm($("#lq", t.view).value);
    const l = books.filter(b => !f || norm(b.title + " " + (b.author || "")).includes(f));
    const box = $("#lbooks", t.view); box.innerHTML = "";
    l.slice(0, 1500).forEach(b => {
      const r = el(`<label class="ck" style="display:flex;padding:5px 4px;border-bottom:1px solid var(--line)"><input type="checkbox" ${st.sel.has(b.id) ? "checked" : ""}> <b class="grow">${esc(b.title)}</b><span class="muted small">${esc(b.author || "")}${b.death ? " (ت " + esc(b.death) + ")" : ""}</span></label>`);
      $("input", r).onchange = e => e.target.checked ? st.sel.add(b.id) : st.sel.delete(b.id);
      box.appendChild(r);
    });
    $("#lcount", t.view).textContent = arNum(l.length) + " كتابًا";
  };
  const loadBooks = async () => {
    const box = $("#lbooks", t.view); box.innerHTML = `<div class="empty"><span class="spin"></span></div>`;
    try { books = await api("sh/books?src=" + st.src + "&cat=" + $("#lcat", t.view).value); } catch (e) { box.innerHTML = `<div class="empty err">${esc(e.message)}</div>`; return; }
    st.sel.clear(); $("#lall", t.view).checked = false; draw();
  };
  const loadCats = async () => {
    $$("#lsrc > div", t.view).forEach(x => x.classList.toggle("on", x.dataset.s === st.src));
    if (!(status[st.src] || {}).ok) { $("#lcat", t.view).innerHTML = ""; $("#lbooks", t.view).innerHTML = `<div class="empty">حدّد مسار ${LSRC[st.src]} أعلاه ثم اضغط «حفظ».</div>`; return; }
    try { cats = await api("sh/cats?src=" + st.src); } catch (e) { cats = []; }
    $("#lcat", t.view).innerHTML = cats.map(c => `<option value="${c.id}">${esc(c.name)} (${arNum(c.count)})</option>`).join("") + `<option value="-1">كل الكتب</option>`;
    loadBooks();
  };
  $$("#lsrc > div", t.view).forEach(x => x.onclick = () => { st.src = x.dataset.s; loadCats(); });
  $("#lcat", t.view).onchange = loadBooks;
  $("#lq", t.view).oninput = draw;
  $("#lall", t.view).onchange = e => { st.sel.clear(); if (e.target.checked) { const f = norm($("#lq", t.view).value); books.filter(b => !f || norm(b.title + " " + (b.author || "")).includes(f)).forEach(b => st.sel.add(b.id)); } draw(); };
  $("#limp", t.view).onclick = async () => {
    if (!st.sel.size) return toast("حدّد كتابًا أو أكثر");
    const catName = ($("#lcat", t.view).selectedOptions[0] || {}).textContent || "";
    const c = await chooseCat(catName.replace(/\s*\([^)]*\)\s*$/, ""));
    if (!c) return;
    const cat = c.catName ? -1 : c.cat === -1 ? -2 : c.cat;
    const r = await api("sh/import", { src: st.src, ids: [...st.sel], cat });
    toast("بدأ الاستيراد — تتابعه في «سجل الاستيراد»"); watchJobs(); if (r.job == null) fail("تعذر البدء");
  };
  $("#lexp", t.view).onclick = () => { if (!st.sel.size) return toast("حدّد كتابًا أو أكثر"); const ids = [...st.sel]; const b = books.find(x => x.id === ids[0]); shExportDialog(st.src, ids, b && b.title); };
  await paths();
  loadCats();
}
