"use strict";
// التحقيق في النقول عبر الخوادم (الشاملة، تراث، الجامع…) ومكتبتك والمصحف، مع حكم الذكاء الاصطناعي اختياريًا؛ و«اسأل مكتبتك»

const TQ_TEMPLATES = [["تحقيق حديثي", "ركّز على الأحاديث: هل اللفظ في كتب السنة؟ اذكر الكتاب ورقم الحديث إن ظهر في المصادر، ونبّه على الزيادات والألفاظ المختلفة."],
  ["تحقيق النسبة", "ركّز على نسبة الأقوال إلى أصحابها: هل القول موجود في الكتاب المنسوب إليه؟ وهل نُسب إلى غير قائله؟"],
  ["الآيات فقط", "تحقق من ألفاظ الآيات وأرقامها، ونبّه على كل حرف مختلف."],
  ["تقرير للنشر", "اكتب بأسلوب علمي مرتب يصلح للنشر، مع ذكر المصادر في آخر كل فقرة."]];

function openTahqiq(text) {
  const t = Tabs.open("tahqiq", "tahqiq", "التحقيق", renderTahqiq, { text: text || "" });
  if (text && t.data.text !== text) { t.data.text = text; t.data.stage = 0; renderTahqiq(t); }
}
async function renderTahqiq(t) {
  const st = t.data; st.stage = st.stage || 0; st.text = st.text || ""; st.claims = st.claims || [];
  if (!st.servers) st.servers = await api("tq/servers");
  if (!st.on) st.on = new Set(pref("tq_servers", ["shamela", "turath", "aljam3", "quran", "local"]));
  const v = t.view;
  if (st.stage === 0) {
    v.innerHTML = `<div class="pad"><h1>التحقيق في النقول</h1>
      <div class="muted" style="line-height:1.9;margin-bottom:10px">الصق نصًّا (مقالًا أو بحثًا أو منشورًا)، فيستخرج البرنامج ما فيه من آيات وأحاديث وأقوال منسوبة، ثم يبحث عن كل نقل في الخوادم المختارة ويحكم: بلفظه، أو بلفظ قريب، أو لم يوجد — مع نص المصدر والفروق.</div>
      <textarea class="in" rows="12" id="tt" placeholder="الصق النص هنا…" style="font-family:var(--read);font-size:18px">${esc(st.text)}</textarea>
      <h2>الخوادم (بالترتيب)</h2><div class="chips" id="ts"></div>
      <h2>الذكاء الاصطناعي</h2>
      <div class="card"><label class="ck"><input type="checkbox" id="tai" ${pref("tq_ai", false) ? "checked" : ""} ${S.state.ai.on ? "" : "disabled"}> يحكم على كل نقل من نصوص المصادر التي رجعت ${S.state.ai.on ? "— " + esc(S.state.ai.label) : "(فعّله من الإعدادات أولًا)"}</label>
        <div class="row" style="margin-top:8px"><span>طول التقرير</span><div class="seg" id="tl"><div data-l="0">مقتصر</div><div data-l="1">متوسط</div><div data-l="2">مطوّل</div></div></div>
        <div class="row" style="margin-top:8px"><span>أوامر جاهزة:</span>${TQ_TEMPLATES.map((x, i) => `<span class="chip" data-tp="${i}">${esc(x[0])}</span>`).join("")}</div>
        <textarea class="in" rows="2" id="ti" style="margin-top:8px" placeholder="توجيهاتك للمحقق (اختياري)">${esc(pref("tq_instr", ""))}</textarea></div>
      <div class="row" style="margin-top:14px"><button class="btn pri" id="tx">استخراج النقول ←</button><button class="btn" id="txa" ${S.state.ai.on ? "" : "disabled"}>استخراج بالذكاء الاصطناعي</button></div></div>`;
    st.servers.forEach(s => {
      const c = el(`<label class="chip${st.on.has(s.id) ? " on" : ""}" title="${esc(s.note)}">${esc(s.name)}</label>`);
      c.onclick = () => { if (!st.on.delete(s.id)) st.on.add(s.id); c.classList.toggle("on"); setPref("tq_servers", [...st.on]); };
      $("#ts", v).appendChild(c);
    });
    $$("#tl > div", v).forEach(d => { d.classList.toggle("on", +d.dataset.l === pref("tq_len", 1)); d.onclick = () => { setPref("tq_len", +d.dataset.l); $$("#tl > div", v).forEach(x => x.classList.toggle("on", x === d)); }; });
    $$("[data-tp]", v).forEach(c => c.onclick = () => { $("#ti", v).value = TQ_TEMPLATES[+c.dataset.tp][1]; setPref("tq_instr", $("#ti", v).value); });
    $("#ti", v).onchange = e => setPref("tq_instr", e.target.value);
    $("#tai", v).onchange = e => setPref("tq_ai", e.target.checked);
    $("#tt", v).oninput = e => st.text = e.target.value;
    const extract = async ai => {
      st.text = $("#tt", v).value; if (!st.text.trim()) return toast("الصق النص أولًا");
      $("#tx", v).innerHTML = `<span class="spin"></span>`;
      try { const r = await api("tq/extract", { text: st.text, ai }); st.claims = r.claims.map(c => Object.assign(c, { on: true })); st.stage = 1; renderTahqiq(t); }
      catch (e) { fail(e); $("#tx", v).textContent = "استخراج النقول ←"; }
    };
    $("#tx", v).onclick = () => extract(false);
    $("#txa", v).onclick = () => extract(true);
    return;
  }
  if (st.stage === 1) {
    v.innerHTML = `<div class="pad"><div class="row"><button class="btn sm ghost" id="tb">${ic("prev", 16)} النص</button><h1 class="grow" style="margin:0">النقول المستخرجة (${arNum(st.claims.length)})</h1>
      <button class="btn" id="tadd">${ic("plus", 16)} نقل</button><button class="btn pri" id="tgo">ابدأ التحقيق</button></div>
      <div class="muted" style="margin:6px 0 12px">راجعها قبل البدء: أزل ما لا تريده، وعدّل النص، وأضف ما فات.</div><div id="tc"></div></div>`;
    const box = $("#tc", v);
    st.claims.forEach((c, i) => {
      const d = el(`<div class="card claim"><div class="row"><label class="ck"><input type="checkbox" ${c.on ? "checked" : ""}> <b>${arNum(i + 1)}. ${esc(c.kind)}</b></label><span class="sp"></span><button class="btn sm ghost" data-e>${ic("edit", 16)}</button><button class="btn sm ghost" data-d>${ic("trash", 16)}</button></div><div class="ct">${esc(c.text)}</div></div>`);
      $("input", d).onchange = e => c.on = e.target.checked;
      $("[data-e]", d).onclick = async () => { const x = await ask("تعديل النقل", "النص", c.text, true); if (x !== null) { c.text = x.trim(); renderTahqiq(t); } };
      $("[data-d]", d).onclick = () => { st.claims.splice(i, 1); renderTahqiq(t); };
      box.appendChild(d);
    });
    if (!st.claims.length) box.innerHTML = `<div class="empty">لم أجد نقولًا (ما بين علامات التنصيص والأقواس القرآنية والجمل المنسوبة). أضفها بزر «نقل».</div>`;
    $("#tb", v).onclick = () => { st.stage = 0; renderTahqiq(t); };
    $("#tadd", v).onclick = async () => { const x = await ask("إضافة نقل", "نص الآية أو الحديث أو القول", "", true); if (x && x.trim()) { st.claims.push({ text: x.trim(), kind: "نقل", on: true }); renderTahqiq(t); } };
    $("#tgo", v).onclick = async () => {
      try {
        const r = await api("tq/start", { claims: st.claims.filter(c => c.on), servers: st.servers.map(s => s.id).filter(id => st.on.has(id)), ai: pref("tq_ai", false) && S.state.ai.on, len: pref("tq_len", 1), instr: pref("tq_instr", "") });
        st.job = r.id; st.stage = 2; st.filter = -2; renderTahqiq(t);
      } catch (e) { fail(e); }
    };
    return;
  }
  // النتائج
  let r;
  try { r = await api("tq/status?id=" + st.job); } catch (e) { v.innerHTML = `<div class="empty err">${esc(e.message)}</div>`; return; }
  st.last = r;
  const cnt = [0, 0, 0]; r.results.forEach(x => { if (x.verdict >= 0) cnt[x.verdict]++; });
  const y = v.scrollTop;
  v.innerHTML = `<div class="pad"><div class="card"><div class="row"><b class="grow" style="font-size:18px">${r.running ? `<span class="spin"></span> جارٍ التحقيق: ${arNum(r.done)} من ${arNum(r.total)}` : `✅ انتهى التحقيق: ${arNum(r.total)} نقلًا`}</b>
      ${r.running ? `<button class="btn sm" id="tstop">إيقاف</button>` : ""}<button class="btn sm" id="tnew">تحقيق جديد</button><button class="btn sm" id="tcopy">${ic("copy", 16)} نسخ التقرير</button><button class="btn sm" id="tdoc">Word</button><button class="btn sm pri" id="tsave">حفظ في مكتبتي</button></div>
      <div class="muted" style="margin-top:6px">بلفظه: ${arNum(cnt[2])} • بلفظ قريب: ${arNum(cnt[1])} • لم يوجد: ${arNum(cnt[0])}</div></div>
    <div class="chips" style="margin:12px 0" id="tf">${[["الكل", -2], ["بلفظه", 2], ["بلفظ قريب", 1], ["لم يوجد", 0]].map(([n, f]) => `<span class="chip${st.filter === f ? " on" : ""}" data-f="${f}">${n}</span>`).join("")}</div><div id="tr"></div></div>`;
  $$("#tf .chip", v).forEach(c => c.onclick = () => { st.filter = +c.dataset.f; renderTahqiq(t); });
  const VL = { 2: "بلفظه", 1: "بلفظ قريب", 0: "لم يوجد", "-1": "جارٍ…" };
  r.results.forEach((x, i) => {
    if (st.filter !== -2 && x.verdict !== st.filter) return;
    const d = el(`<div class="card claim"><div class="row"><b>${arNum(i + 1)}. ${esc(x.kind)}</b><span class="verdict v${x.verdict}">${VL[x.verdict]}</span></div><div class="ct">${esc(x.text)}</div></div>`);
    x.hits.slice(0, 4).forEach(h => {
      const hd = el(`<div class="hit"><div class="hh">${esc(h.server)} — <b>${esc(h.book)}</b> ${esc(h.ref)} • تطابق ${arNum(h.score)}٪ ${h.url ? `<a href="#">فتح</a>` : ""}</div><div>${esc(h.snippet)}</div></div>`);
      const a = $("a", hd);
      if (a) a.onclick = e => { e.preventDefault(); if (h.url.startsWith("maktabati:")) { const [, b, p] = h.url.split(":"); openBook(+b, +p, norm(x.text).split(" ").slice(0, 6)); } else api("open", { url: h.url }); };
      d.appendChild(hd);
    });
    if (x.missing && x.missing.length && x.verdict === 1) d.appendChild(el(`<div class="muted small">كلمات في النقل ليست في المصدر: ${esc(x.missing.join("، "))}</div>`));
    if (x.ai) d.appendChild(el(`<div class="ai">🤖 ${esc(x.ai)}</div>`));
    if (x.errors && x.errors.length) d.appendChild(el(`<div class="muted small err">${esc(x.errors.join(" • "))}</div>`));
    $("#tr", v).appendChild(d);
  });
  v.scrollTop = y;
  if ($("#tstop", v)) $("#tstop", v).onclick = () => api("tq/stop", { id: st.job });
  $("#tnew", v).onclick = () => { st.stage = 0; renderTahqiq(t); };
  $("#tcopy", v).onclick = async () => { await navigator.clipboard.writeText(r.report); toast("نُسخ التقرير"); };
  $("#tdoc", v).onclick = () => download("تقرير التحقيق.doc", `<html dir="rtl"><meta charset="utf-8"><body style="font-family:'Traditional Arabic';font-size:16pt;white-space:pre-wrap">${esc(r.report)}</body></html>`, "application/msword");
  $("#tsave", v).onclick = async () => { const n = await ask("حفظ التقرير كتابًا", "العنوان", "تحقيق " + new Date().toLocaleDateString("ar-EG")); if (!n) return; const s = await api("tq/save", { id: st.job, title: n }); toast("حُفظ في قسم «التحقيقات»"); openBook(s.book, 0, null, n); };
  if (r.running) { clearTimeout(st.timer); st.timer = setTimeout(() => { if (Tabs.list.includes(t) && st.stage === 2) renderTahqiq(t); }, 1500); }
}

// ------------------------------------------------------------------ اسأل مكتبتك
function openAsk() { Tabs.open("ai", "ask", "اسأل مكتبتك", renderAsk); }
async function renderAsk(t) {
  await loadState();
  const st = t.data; st.hist = st.hist || [];
  const v = t.view;
  v.innerHTML = `<div class="pad"><h1>اسأل مكتبتك</h1>
    <div class="muted" style="line-height:1.9;margin-bottom:10px">يبحث البرنامج في كتبك أولًا، ثم يعطي النموذج النصوص التي وجدها فقط فيجيب منها ويذكر رقم المصدر؛ اضغط المصدر لتفتح الكتاب على الصفحة.</div>
    ${S.state.ai.on ? "" : `<div class="card" style="margin-bottom:12px">الذكاء الاصطناعي غير مفعّل. <button class="btn sm" id="aset">فعّله من الإعدادات</button> (يوجد مزوّد مجاني بلا مفتاح، ويمكن تشغيل Ollama أو Jais على حاسوبك بلا إنترنت).</div>`}
    <div class="row"><textarea class="in grow" rows="2" id="aq" placeholder="سؤالك… مثل: ما حكم المسح على الجوربين؟" style="font-size:17px"></textarea></div>
    <div class="row" style="margin-top:8px"><span class="muted">النطاق</span><select class="in" id="ac"><option value="">كل المكتبة</option>${S.cats.filter(c => c.count).map(c => `<option value="${c.id}">${esc(c.name)}</option>`).join("")}</select>
      <button class="btn pri" id="ago" ${S.state.ai.on ? "" : "disabled"}>اسأل</button></div><div id="aa" style="margin-top:16px"></div></div>`;
  if ($("#aset", v)) $("#aset", v).onclick = () => openSettings();
  const draw = () => {
    const box = $("#aa", v); box.innerHTML = "";
    st.hist.slice().reverse().forEach(h => {
      const c = el(`<div class="card" style="margin-bottom:12px"><b>${esc(h.q)}</b><hr class="sep">${h.wait ? `<span class="spin"></span> يبحث في كتبك ثم يجيب…` : h.err ? `<div class="err">${esc(h.err)}</div>` : `<div class="answer"></div><div class="row small" style="margin-top:10px" data-src></div>`}</div>`);
      if (h.answer) {
        $(".answer", c).innerHTML = esc(h.answer).replace(/\[(\d+)\]/g, (m, n) => `<a href="#" data-n="${n}">[${n}]</a>`);
        h.sources.forEach(s => { const a = el(`<span class="chip" data-n="${s.n}">[${s.n}] ${esc(s.ref)}</span>`); $("[data-src]", c).appendChild(a); });
        $$("[data-n]", c).forEach(a => a.onclick = e => { e.preventDefault(); const s = h.sources.find(x => x.n === +a.dataset.n); if (s) openBook(s.book, s.pno, norm(h.q).split(" ").filter(w => w.length > 2)); });
      }
      box.appendChild(c);
    });
  };
  const go = async () => {
    const q = $("#aq", v).value.trim(); if (!q) return;
    const h = { q, wait: true }; st.hist.push(h); draw(); $("#aq", v).value = "";
    try { const r = await api("ai/ask", { q, cats: $("#ac", v).value }); Object.assign(h, r, { wait: false }); }
    catch (e) { h.wait = false; h.err = e.message; }
    draw();
  };
  $("#ago", v).onclick = go;
  $("#aq", v).addEventListener("keydown", e => { if (e.key === "Enter" && !e.shiftKey) { e.preventDefault(); go(); } });
  draw();
}
