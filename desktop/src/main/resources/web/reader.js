"use strict";
// القارئ: صفحة الكتاب، والفهرس الشجري، والبحث في الكتاب، والعلامات والتعليقات، والتحرير، وتقسيم الشاشة

function openBook(id, pno, terms, title, background) {
  const key = "book:" + id;
  const ex = Tabs.list.find(t => t.key === key);
  if (ex) { Tabs.select(ex); if (pno != null && ex.reader) ex.reader.go(pno, terms); return ex; }
  const prev = Tabs.cur;
  const t = Tabs.open("book", key, title || "…", tab => {
    tab.data = { book: id, pno: pno || 0 };
    tab.view.classList.add("flex");
    tab.reader = new Reader(tab, tab.view, id, pno || 0, terms);
    tab.onKey = e => tab.reader.key(e);
    tab.reload = () => tab.reader.reload();
    tab.onShow = () => tab.reader.focus();
  });
  if (background && prev) Tabs.select(prev);
  return t;
}

class Reader {
  constructor(tab, host, id, pno, terms) {
    this.tab = tab; this.id = id; this.pno = pno; this.terms = terms || []; this.cache = new Map(); this.side = pref("rside", "toc");
    this.host = host; this.cont = pref("cont", false); this.editing = false;
    host.innerHTML = `<div class="reader" style="flex:1"><div class="rside${pref("rsideHide", false) ? " hide" : ""}">
        <div class="rtabs"><div data-s="toc">الفهرس</div><div data-s="find">البحث فيه</div><div data-s="marks">علاماته</div><div data-s="info">بطاقته</div></div>
        <div class="rbody"></div></div>
      <div class="rmain"><div class="rbar"></div><div class="rscroll" tabindex="0"></div></div></div>`;
    this.el = host.firstElementChild;
    this.sideEl = $(".rside", this.el); this.bodyEl = $(".rbody", this.el); this.bar = $(".rbar", this.el); this.scroll = $(".rscroll", this.el);
    $$(".rtabs > div", this.el).forEach(d => d.onclick = () => { this.side = d.dataset.s; setPref("rside", this.side); this.drawSide(); });
    this.scroll.addEventListener("copy", e => this.onCopy(e));
    this.scroll.addEventListener("scroll", () => this.onScroll());
    this.load();
  }

  async load() {
    try {
      this.b = await api("book?id=" + this.id);
    } catch (e) { this.scroll.innerHTML = `<div class="empty err">${esc(e.message)}</div>`; return; }
    Tabs.title(this.tab, this.b.title);
    // الفهرس: لكل صفحة عناوينها
    this.tocAt = new Map();
    this.b.tocList.forEach((t, i) => { if (!this.tocAt.has(t[0])) this.tocAt.set(t[0], []); this.tocAt.get(t[0]).push(i); });
    this.pno = Math.max(0, Math.min(this.pno, this.b.pages - 1));
    this.drawBar(); this.drawSide(); this.show();
  }
  async reload() { this.cache.clear(); await this.load(); }
  focus() { setTimeout(() => this.scroll.focus({ preventScroll: true }), 10); }

  label(p) {
    const l = this.b.labels[p]; if (!l) return "";
    return (l[0] ? "ج" + l[0] + " " : "") + "ص" + (l[1] || p + 1);
  }

  drawBar() {
    const b = this.b, multi = b.parts.length > 1;
    this.bar.innerHTML = `<button class="ib" data-a="side" title="الفهرس والبحث">${ic("toc")}</button>
      <span class="ttl" title="${esc(b.title)}\n${esc(b.author)}">${esc(b.title)}</span>
      <button class="ib" data-a="first" title="أول الكتاب (Home)">${ic("first")}</button><button class="ib" data-a="prev" title="السابقة (→)">${ic("prev")}</button>
      <span class="loc">${multi ? `<select class="in" data-a="part" title="الجزء">${b.parts.map(p => `<option value="${p[1]}">ج${esc(p[0])}</option>`).join("")}</select>` : ""}
        <span>ص</span><input class="in" data-a="page" title="رقم الصفحة المطبوع (Ctrl+G)"><span class="pc"></span></span>
      <button class="ib" data-a="next" title="التالية (←)">${ic("next")}</button><button class="ib" data-a="last" title="آخر الكتاب (End)">${ic("last")}</button>
      <span class="sp"></span>
      <button class="ib" data-a="mark" title="علامة (Ctrl+B)">${ic("mark")}</button>
      <button class="ib opt" data-a="note" title="تعليق أو تظليل على النص المحدد">${ic("note")}</button>
      <button class="ib opt" data-a="copy" title="نسخ الصفحة مع التوثيق">${ic("copy")}</button>
      <button class="ib opt" data-a="smaller" title="تصغير الخط (Ctrl+-)">${ic("minus")}</button><button class="ib opt" data-a="bigger" title="تكبير الخط (Ctrl+=)">${ic("plus")}</button>
      <button class="ib opt" data-a="font" title="الخط والمظهر">${ic("font")}</button>
      <button class="ib opt${this.cont ? " on" : ""}" data-a="cont" title="عرض متصل">${ic("cont")}</button>
      <button class="ib" data-a="edit" title="تحرير الصفحة (Ctrl+E)">${ic("edit")}</button>
      <button class="ib opt" data-a="split" title="كتاب آخر بجانبه (مقارنة)">${ic("split")}</button>
      <button class="ib opt" data-a="quran" title="تدقيق الآيات في هذه الصفحة">${ic("quran")}</button>
      <button class="ib opt" data-a="tts" title="استمع إلى الكتاب (الأوقات تُقرأ دقائق وثواني، والروابط والرموز لا تُقرأ)">🔊</button>
      <button class="ib opt" data-a="print" title="طباعة (Ctrl+P)">${ic("print")}</button>
      <button class="ib" data-a="more" title="المزيد">⋯</button>`;
    this.bar.onclick = e => { const a = e.target.closest("[data-a]"); if (a && a.tagName !== "SELECT" && a.tagName !== "INPUT") this.act(a.dataset.a, e); };
    const ps = $("[data-a=part]", this.bar);
    if (ps) ps.onchange = () => this.go(+ps.value);
    const pi = $("[data-a=page]", this.bar);
    pi.addEventListener("keydown", e => { if (e.key === "Enter") { this.gotoPrinted(pi.value); e.stopPropagation(); } });
  }

  gotoPrinted(v) {
    v = String(v).trim().replace(/[٠-٩]/g, d => "٠١٢٣٤٥٦٧٨٩".indexOf(d));
    const part = this.b.parts.length > 1 ? this.b.labels[this.pno][0] : null;
    let i = this.b.labels.findIndex(l => l[1] === v && (part == null || l[0] === part));
    if (i < 0) i = this.b.labels.findIndex(l => l[1] === v);
    if (i < 0 && /^\d+$/.test(v)) i = Math.min(this.b.pages - 1, Math.max(0, +v - 1));
    if (i < 0) return toast("لا صفحة بهذا الرقم");
    this.go(i);
  }

  updateBar() {
    const l = this.b.labels[this.pno] || ["", ""];
    const pi = $("[data-a=page]", this.bar); if (pi && document.activeElement !== pi) pi.value = l[1] || this.pno + 1;
    const ps = $("[data-a=part]", this.bar);
    if (ps) { let v = this.b.parts[0][1]; this.b.parts.forEach(p => { if (p[1] <= this.pno) v = p[1]; }); ps.value = String(v); }
    $(".pc", this.bar).textContent = `(${arNum(this.pno + 1)} من ${arNum(this.b.pages)})`;
    $("[data-a=mark]", this.bar).classList.toggle("on", !!(this.cur && this.cur.marked));
    $("[data-a=edit]", this.bar).classList.toggle("on", this.editing);
  }

  async page(p) {
    if (this.cache.has(p)) return this.cache.get(p);
    const r = api("page?book=" + this.id + "&pno=" + p);
    this.cache.set(p, r);
    try { return await r; } catch (e) { this.cache.delete(p); throw e; }
  }

  go(p, terms) {
    if (terms) this.terms = terms;
    p = Math.max(0, Math.min(this.b ? this.b.pages - 1 : p, p));
    this.pno = p;
    if (this.b) this.show();
  }

  fmtBody(text, p) {
    let s = String(text || "");
    if (pref("nodiac", false)) s = s.replace(/[ً-ٰٟ]/g, "");
    const heads = (this.tocAt.get(p) || []).map(i => norm(this.b.tocList[i][2]));
    const color = pref("colorize", true);
    const lines = s.split("\n");
    return lines.map(line => {
      const ln = line.trim(); if (!ln) return "";
      let h = esc(ln);
      if (color) {
        h = h.replace(/﴿[^﴾]{1,1500}﴾/g, m => `<span class="q">${m}</span>`)
          .replace(/«[^»]{1,1500}»/g, m => `<span class="hdth">${m}</span>`)
          .replace(/\(([0-9٠-٩]{1,3})\)/g, (m, n) => `<span class="fn" data-n="${n}">(${n})</span>`)
          .replace(/\[([0-9٠-٩]{1,3})\]/g, (m, n) => `<span class="fn" data-n="${n}">[${n}]</span>`);
      }
      const nl = norm(ln);
      const isHead = nl && nl.length < 160 && heads.some(x => x && (nl === x || (x.length > 6 && nl.startsWith(x))));
      return isHead ? `<p class="hd">${h}</p>` : `<p>${h}</p>`;
    }).join("");
  }

  pageHtml(pg, p) {
    const l = this.b.labels[p] || ["", ""];
    const toc = (this.tocAt.get(p) || []).map(i => this.b.tocList[i][2]);
    let ctx = "";
    for (let i = this.b.tocList.length - 1; i >= 0; i--) if (this.b.tocList[i][0] <= p) { ctx = this.b.tocList[i][2]; break; }
    return `<div class="page${pref("frame", false) ? " framed" : ""}${this.cont ? " cont" : ""}" data-p="${p}">
      <div class="ph"><span>${esc(this.b.title)}</span><span>${esc(toc[0] || ctx || "")}</span><span>${l[0] ? "الجزء " + esc(l[0]) + " • " : ""}الصفحة ${esc(l[1] || p + 1)}</span></div>
      <div class="pb">${this.fmtBody(pg.body, p) || `<p class="muted" style="text-align:center">(صفحة فارغة)</p>`}</div>
      ${pg.foot && pg.foot.trim() ? `<div class="foot">${this.fmtBody(pg.foot, -1)}</div>` : ""}
      <div class="pn">${l[0] ? "ج" + esc(l[0]) + " / " : ""}ص ${esc(l[1] || p + 1)}</div></div>`;
  }

  async show() {
    const p = this.pno;
    this.tab.data.pno = p; Tabs.save();
    api("last", { book: this.id, pno: p }).catch(() => { });
    let pg;
    try { pg = await this.page(p); } catch (e) { this.scroll.innerHTML = `<div class="empty err">${esc(e.message)}</div>`; return; }
    if (p !== this.pno) return;
    this.cur = pg;
    if (this.editing) { this.drawEditor(pg); this.updateBar(); return; }
    if (this.cont) {
      this.scroll.innerHTML = this.pageHtml(pg, p);
      this.contEnd = p; this.contStart = p;
      this.fillCont();
    } else {
      this.scroll.innerHTML = this.pageHtml(pg, p) + `<div class="navfloat"><button class="btn" data-n="-1">${ic("prev")} السابقة</button><button class="btn" data-n="1">التالية ${ic("next")}</button></div>`;
      $$(".navfloat .btn", this.scroll).forEach(b => b.onclick = () => this.go(this.pno + +b.dataset.n));
      this.scroll.scrollTop = 0;
    }
    this.afterRender(this.scroll);
    this.updateBar();
    this.markToc();
    for (const q of [p + 1, p + 2, p - 1]) if (q >= 0 && q < this.b.pages) this.page(q).catch(() => { });
  }

  afterRender(root) {
    if (this.terms && this.terms.length) {
      $$(".pb, .foot", root).forEach(x => highlight(x, this.terms));
      const m = $("mark", root);
      if (m && !this.cont) { m.classList.add("cur"); setTimeout(() => m.scrollIntoView({ block: "center" }), 30); }
    }
    $$(".fn", root).forEach(f => f.onclick = () => { const fo = f.closest(".page").querySelector(".foot"); if (fo) { fo.scrollIntoView({ block: "center", behavior: "smooth" }); fo.style.background = "var(--bg2)"; setTimeout(() => fo.style.background = "", 1200); } });
  }

  async fillCont() {
    if (this.filling) return; this.filling = true;
    try {
      while (this.cont && this.scroll.scrollHeight - this.scroll.scrollTop - this.scroll.clientHeight < 1600 && this.contEnd < this.b.pages - 1) {
        const q = this.contEnd + 1;
        const pg = await this.page(q);
        if (!this.cont) break;
        const d = el(this.pageHtml(pg, q)); this.scroll.appendChild(d); this.afterRender(d); this.contEnd = q;
      }
    } finally { this.filling = false; }
  }
  onScroll() {
    if (!this.cont) return;
    this.fillCont();
    const pages = $$(".page", this.scroll), top = this.scroll.getBoundingClientRect().top + 80;
    let cur = this.pno;
    for (const d of pages) if (d.getBoundingClientRect().top <= top) cur = +d.dataset.p;
    if (cur !== this.pno) { this.pno = cur; this.tab.data.pno = cur; this.cur = null; this.page(cur).then(pg => { this.cur = pg; this.updateBar(); }); this.updateBar(); this.markToc(); clearTimeout(this._ls); this._ls = setTimeout(() => api("last", { book: this.id, pno: cur }).catch(() => { }), 900); Tabs.save(); }
  }

  // ---------------------------------------------------------------- الشريط الجانبي
  drawSide() {
    $$(".rtabs > div", this.el).forEach(d => d.classList.toggle("on", d.dataset.s === this.side));
    const b = this.bodyEl;
    if (this.side === "toc") return this.drawToc();
    if (this.side === "find") {
      b.innerHTML = `<div class="row" style="margin-bottom:8px"><input class="in grow" id="bf" placeholder="ابحث في هذا الكتاب… (Ctrl+F)" value="${esc(this.findQ || "")}"></div>
        <div class="row small" style="margin-bottom:6px"><label class="ck"><input type="checkbox" id="bfx"> عبارة متصلة</label><label class="ck"><input type="checkbox" id="bfw"> الكلمة كاملة</label></div>
        <div class="hitlist" id="bfl"></div>`;
      const run = async () => {
        const q = $("#bf", b).value.trim(); this.findQ = q; if (!q) return;
        $("#bfl", b).innerHTML = `<div class="empty"><span class="spin"></span></div>`;
        try {
          const r = await api(`search?q=${encodeURIComponent(q)}&books=${this.id}&mode=${$("#bfx", b).checked ? "exact" : "all"}&whole=${$("#bfw", b).checked ? 1 : 0}&nohist=1&limit=2000`);
          const hits = r.groups.length ? r.groups[0].hits : [];
          $("#bfl", b).innerHTML = `<div class="muted small" style="padding:4px">${arNum(hits.length)} صفحة${r.capped ? " (أول النتائج)" : ""}</div>`;
          hits.forEach(h => {
            const d = el(`<div class="h"><small>${esc((h.part ? "ج" + h.part + " " : "") + "ص" + (h.page || h.pno + 1))}${h.foot ? " • في الحاشية" : ""}</small>${h.snip || ""}</div>`);
            d.onclick = () => { $$(".h.on", b).forEach(x => x.classList.remove("on")); d.classList.add("on"); this.go(h.pno, r.terms); };
            $("#bfl", b).appendChild(d);
          });
        } catch (e) { $("#bfl", b).innerHTML = `<div class="err">${esc(e.message)}</div>`; }
      };
      $("#bf", b).addEventListener("keydown", e => { if (e.key === "Enter") run(); e.stopPropagation(); });
      setTimeout(() => $("#bf", b).focus(), 20);
      return;
    }
    if (this.side === "marks") return this.drawMarks();
    if (this.side === "info") {
      b.innerHTML = `<div style="padding:6px;line-height:2"><b style="font-size:17px">${esc(this.b.title)}</b><div>${esc(this.b.author)}</div>
        <div class="muted small">${arNum(this.b.pages)} صفحة • ${this.b.parts.length > 1 ? arNum(this.b.parts.length) + " أجزاء • " : ""}${esc(this.b.catName)}</div>
        <div style="white-space:pre-wrap;margin-top:8px;font-size:14px">${esc(this.b.info || "")}</div>
        <div class="row" style="margin-top:10px"><button class="btn sm" id="bie">تعديل</button><button class="btn sm" id="bix">تصدير…</button></div></div>`;
      $("#bie", b).onclick = () => bookInfo(this.id, () => this.reload());
      $("#bix", b).onclick = e => menu(e.clientX, e.clientY, [["EPUB", () => exportBook(this.id, "epub")], ["Word", () => exportBook(this.id, "doc")], ["HTML", () => exportBook(this.id, "html")], ["نص TXT", () => exportBook(this.id, "txt")]]);
    }
  }

  drawToc() {
    const b = this.bodyEl, list = this.b.tocList;
    b.innerHTML = `<div class="row" style="margin-bottom:6px"><input class="in grow" id="tf" placeholder="تصفية الفهرس…"><button class="btn sm ghost" id="tedit" title="تحرير الفهرس">${ic("edit", 16)}</button></div><div class="toc" id="tl"></div>`;
    if (!list.length) { $("#tl", b).innerHTML = `<div class="empty small">لا فهرس لهذا الكتاب.<br><button class="btn sm" id="tauto" style="margin-top:8px">توليد فهرس آلي</button></div>`; $("#tauto", b).onclick = () => this.autoToc(); }
    // شجرة: كل عنوان أدنى مستوى يُطوى تحت ما فوقه
    this.tocOpen = this.tocOpen || new Set();
    const hasKids = i => i + 1 < list.length && list[i + 1][1] > list[i][1];
    const render = filter => {
      const tl = $("#tl", b); if (!list.length) return;
      tl.innerHTML = "";
      const k = norm(filter || "");
      const frag = document.createDocumentFragment();
      let hideBelow = 99;
      list.forEach((t, i) => {
        const lvl = Math.max(1, t[1]);
        if (!k) {
          if (lvl > hideBelow) return;
          hideBelow = hasKids(i) && !this.tocOpen.has(i) ? lvl : 99;
        } else if (!norm(t[2]).includes(k)) return;
        const d = el(`<div class="ti" data-i="${i}" style="padding-right:${8 + (k ? 0 : (lvl - 1) * 16)}px"><span class="tw">${!k && hasKids(i) ? (this.tocOpen.has(i) ? "▾" : "◂") : ""}</span><span>${esc(t[2])}</span><span class="tp">${esc(this.label(t[0]))}</span></div>`);
        d.onclick = e => {
          if (e.target.classList.contains("tw") && hasKids(i)) { if (!this.tocOpen.delete(i)) this.tocOpen.add(i); render(filter); return; }
          this.go(t[0]);
        };
        frag.appendChild(d);
      });
      tl.appendChild(frag);
      this.markToc();
    };
    $("#tf", b).oninput = e => render(e.target.value);
    $("#tf", b).addEventListener("keydown", e => e.stopPropagation());
    $("#tedit", b).onclick = () => this.editToc();
    render("");
  }

  markToc() {
    if (this.side !== "toc" || !this.b) return;
    const list = this.b.tocList; let cur = -1;
    for (let i = 0; i < list.length; i++) if (list[i][0] <= this.pno) cur = i;
    // افتح الآباء حتى يظهر العنوان الحالي
    if (cur >= 0 && !$(`.ti[data-i="${cur}"]`, this.bodyEl) && !$("#tf", this.bodyEl)?.value) {
      let lvl = list[cur][1], changed = false;
      for (let i = cur - 1; i >= 0; i--) if (list[i][1] < lvl) { if (!this.tocOpen.has(i)) { this.tocOpen.add(i); changed = true; } lvl = list[i][1]; }
      if (changed) { this.drawToc(); return; }
    }
    $$(".ti.on", this.bodyEl).forEach(x => x.classList.remove("on"));
    const d = $(`.ti[data-i="${cur}"]`, this.bodyEl);
    if (d) { d.classList.add("on"); d.scrollIntoView({ block: "nearest" }); }
  }

  async autoToc() {
    const r = await api("toc/auto?book=" + this.id);
    toast("وُلّد فهرس من " + arNum(r.count) + " عنوانًا"); this.reload();
  }

  editToc() {
    const rows = this.b.tocList.map(t => ({ pno: t[0], lvl: t[1], title: t[2] }));
    const d = modal(`<h3>تحرير الفهرس</h3><div class="row" style="margin-bottom:8px"><button class="btn sm" id="eadd">${ic("plus", 16)} عنوان للصفحة الحالية (${esc(this.label(this.pno))})</button><button class="btn sm" id="eauto">توليد آلي</button></div>
      <div id="el" style="max-height:56vh;overflow:auto"></div><div class="acts"><button class="btn pri" id="esave">حفظ الفهرس</button><button class="btn" id="eno">إلغاء</button></div>`, true);
    const draw = () => {
      const box = $("#el", d); box.innerHTML = "";
      rows.sort((a, b) => a.pno - b.pno);
      rows.forEach((r, i) => {
        const x = el(`<div class="row" style="margin-bottom:5px"><select class="in" style="width:80px">${[1, 2, 3, 4, 5].map(n => `<option ${n === r.lvl ? "selected" : ""}>${n}</option>`).join("")}</select>
          <input class="in grow" value="${esc(r.title)}"><input class="in" style="width:90px" value="${r.pno + 1}" title="ترتيب الصفحة"><button class="btn sm ghost">${ic("trash", 16)}</button></div>`);
        const [sel, ti, pn] = $$("select,input", x);
        sel.onchange = () => r.lvl = +sel.value; ti.oninput = () => r.title = ti.value; pn.onchange = () => r.pno = Math.max(0, (+pn.value || 1) - 1);
        $("button", x).onclick = () => { rows.splice(i, 1); draw(); };
        box.appendChild(x);
      });
    };
    $("#eadd", d).onclick = async () => {
      const sel = String(getSelection()).trim();
      rows.push({ pno: this.pno, lvl: 1, title: sel.slice(0, 120) || "عنوان جديد" }); draw();
    };
    $("#eauto", d).onclick = async () => { closeModal(); await this.autoToc(); };
    $("#esave", d).onclick = async () => { await api("toc/save", { book: this.id, toc: rows.filter(r => r.title.trim()) }); closeModal(); toast("حُفظ الفهرس"); this.reload(); };
    $("#eno", d).onclick = closeModal;
    draw();
  }

  async drawMarks() {
    const b = this.bodyEl;
    b.innerHTML = `<div class="empty"><span class="spin"></span></div>`;
    const [marks, notes] = await Promise.all([api("marks"), api("notes?book=" + this.id)]);
    b.innerHTML = `<div class="hitlist"></div>`;
    const hl = $(".hitlist", b);
    marks.filter(m => m.book === this.id).forEach(m => {
      const d = el(`<div class="h">🔖 <b>${esc(this.label(m.pno))}</b> ${esc(m.note || "")}</div>`);
      d.onclick = () => this.go(m.pno); hl.appendChild(d);
    });
    notes.forEach(n => {
      const d = el(`<div class="h" style="border-inline-start:4px solid ${esc(n.color)}"><small>${esc(this.label(n.pno))}</small>${n.quote ? `«${esc(n.quote.slice(0, 140))}»<br>` : ""}${esc(n.note)}</div>`);
      d.onclick = () => this.go(n.pno, n.quote ? norm(n.quote).split(" ").slice(0, 5) : null); hl.appendChild(d);
    });
    if (!hl.children.length) hl.innerHTML = `<div class="empty small">لا علامات ولا تعليقات في هذا الكتاب.<br>اضغط 🔖 لوضع علامة، أو حدّد نصًّا واضغط زر التعليق.</div>`;
  }

  // ---------------------------------------------------------------- الأوامر
  async act(a, e) {
    if (a === "side") { this.sideEl.classList.toggle("hide"); setPref("rsideHide", this.sideEl.classList.contains("hide")); }
    else if (a === "first") this.go(0);
    else if (a === "last") this.go(this.b.pages - 1);
    else if (a === "prev") this.go(this.pno - 1);
    else if (a === "next") this.go(this.pno + 1);
    else if (a === "mark") {
      if (this.cur && this.cur.marked) {
        const m = (await api("marks")).find(m => m.book === this.id && m.pno === this.pno);
        if (m) await api("mark/delete", { id: m.id });
        toast("أُزيلت العلامة");
      } else { const n = await ask("علامة", "ملاحظة (اختياري)"); if (n === null) return; await api("mark/add", { book: this.id, pno: this.pno, note: n }); toast("🔖 وُضعت علامة"); }
      this.cache.delete(this.pno); this.cur = await this.page(this.pno); this.updateBar(); if (this.side === "marks") this.drawMarks();
    }
    else if (a === "note") this.addNote();
    else if (a === "copy") this.copyPage();
    else if (a === "bigger" || a === "smaller") { await setPref("size", Math.max(12, Math.min(48, pref("size", 22) + (a === "bigger" ? 2 : -2)))); applyLook(); }
    else if (a === "font") this.fontMenu(e);
    else if (a === "cont") { this.cont = !this.cont; setPref("cont", this.cont); this.drawBar(); this.show(); }
    else if (a === "edit") { this.editing = !this.editing; this.show(); }
    else if (a === "split") this.splitWith();
    else if (a === "quran") this.quranCheck();
    else if (a === "tts") ttsToggle(this, e && e.target ? e.target.closest(".ib") : null);
    else if (a === "print") window.print();
    else if (a === "more") menu(e.clientX, e.clientY + 16, [["نسخ الصفحة مع التوثيق", () => this.copyPage()], ["تعليق أو تظليل", () => this.addNote()],
      ["تكبير الخط", () => this.act("bigger")], ["تصغير الخط", () => this.act("smaller")], ["الخط والمظهر…", () => this.fontMenu(e)],
      [(this.cont ? "✓ " : "") + "عرض متصل", () => this.act("cont")], [(this.panes && this.panes.length >= 2) ? "إغلاق الكتب المجاورة" : (this.panes && this.panes.length ? "كتاب ثالث بجانبهما (مقارنة)" : "كتاب آخر بجانبه (مقارنة)"), () => this.splitWith()],
      ["تدقيق الآيات في الصفحة", () => this.quranCheck()], ["🔊 استمع من هذه الصفحة", () => ttsToggle(this)], ["أرسل الصفحة إلى ElevenReader (الإنترنت)", async () => { const pg = this.cur || await this.page(this.pno); navigator.clipboard.writeText(await ttsPrep(pg.body)); api("open", { url: "https://elevenreader.io/" }); toast("نُسخ نص الصفحة مهيأً للقراءة؛ الصقه في ElevenReader", 6000); }], ["طباعة", () => window.print()], "-",
      ["معلومات الكتاب وتعديلها", () => bookInfo(this.id, () => this.reload())], ["تحرير الفهرس", () => this.editToc()],
      ["البحث في هذا الكتاب (بحث مفصّل)", () => openSearch({ books: [this.id] })], ["التحقيق في نص هذه الصفحة", () => openTahqiq(this.cur ? this.cur.body : "")], "-",
      ["إصلاح الكتاب (الحواشي، التنظيف، الإملاء)…", () => fixBookDialog(this.id, () => { this.cache.clear(); this.show(); })], ["الفهرسة الآلية من جديد", () => autoTocDialog(this.id, () => this.reload())],
      ["تصدير… (الشاملة القديمة bok، EPUB، Word، PDF، HTML، TXT)", () => exportDialog([this.id])], "-",
      ["فتح في نافذة جديدة", () => api("window", { hash: "#book:" + this.id + ":" + this.pno })], ["المصوّر (إن كان من الجامع أو الأرشيف)", () => this.openScan()]]);
  }

  fontMenu(e) {
    menu(e.clientX, e.clientY + 16, [...FONTS.slice(0, 12).map(f => [(pref("font", "Amiri") === f[0] ? "✓ " : "") + f[1], async () => { await setPref("font", f[0]); applyLook(); }]), "-",
      ...THEMES.map(([c, n]) => [(pref("theme", "") === c ? "✓ " : "") + n, async () => { await setPref("theme", c); applyLook(); }]), "-",
      [(pref("nodiac", false) ? "✓ " : "") + "إخفاء التشكيل", async () => { await setPref("nodiac", !pref("nodiac", false)); this.cache.clear(); this.show(); }],
      [(pref("frame", false) ? "✓ " : "") + "إطار حول الصفحة", async () => { await setPref("frame", !pref("frame", false)); this.show(); }],
      ["كل الإعدادات…", () => openSettings()]]);
  }

  openScan() {
    const s = this.b.src || "";
    const l = this.b.labels[this.pno] || ["", ""];
    let u = null;
    if (s.startsWith("aljam3:")) {
      const [, id, files] = s.split(":"); const ids = (files || "").split(",");
      let vol = +String(l[0]).trim() || 1; if (vol < 1 || vol > ids.length) vol = 1;
      const page = String(l[1]).replace(/[^0-9]/g, "") || this.pno + 1;
      u = `https://aljam3.com/ar/${id}/${ids[vol - 1]}/${page}`;
    } else if (s.startsWith("archive:")) { const id = s.split(":")[1]; u = `https://archive.org/details/${id}/page/n${this.pno}/mode/1up`; }
    if (!u) return toast("لا نسخة مصوّرة مرتبطة بهذا الكتاب");
    api("open", { url: u });
  }

  addNote() {
    const sel = String(getSelection()).trim();
    const d = modal(`<h3>تعليق على ${esc(this.label(this.pno))}</h3>${sel ? `<div style="font-family:var(--read);font-size:18px;line-height:1.9;background:var(--bg2);padding:8px 12px;border-radius:10px;margin-bottom:8px">«${esc(sel.slice(0, 600))}»</div>` : `<div class="muted small" style="margin-bottom:8px">لتظليل نص: حدّده في الصفحة أولًا ثم اضغط زر التعليق.</div>`}
      <textarea class="in" rows="4" id="nt" placeholder="تعليقك (اختياري)"></textarea>
      <div class="row" style="margin-top:8px"><span class="muted">اللون</span>${["#F5D76E", "#9AE6B4", "#90CDF4", "#FBB6CE", "#F6AD55"].map((c, i) => `<label class="ck"><input type="radio" name="nc" value="${c}" ${i ? "" : "checked"}><span style="width:22px;height:22px;border-radius:6px;background:${c};display:inline-block"></span></label>`).join("")}</div>
      <div class="acts"><button class="btn pri" id="nok">حفظ</button><button class="btn" id="nno">إلغاء</button></div>`);
    $("#nok", d).onclick = async () => { await api("note/add", { book: this.id, pno: this.pno, quote: sel, note: $("#nt", d).value, color: $("input[name=nc]:checked", d).value }); closeModal(); toast("حُفظ التعليق"); if (this.side === "marks") this.drawMarks(); };
    $("#nno", d).onclick = closeModal;
  }

  cite(p) {
    const l = this.b.labels[p] || ["", ""];
    return `[${this.b.title}${this.b.author ? "، " + this.b.author : ""}، ${l[0] ? "ج" + l[0] + " " : ""}ص${l[1] || p + 1}]`;
  }
  onCopy(e) {
    if (!pref("cite", true) || this.editing) return;
    const s = String(getSelection()); if (s.trim().length < 3) return;
    e.preventDefault();
    e.clipboardData.setData("text/plain", s.trim() + "\n" + this.cite(this.pno));
    toast("نُسخ مع التوثيق");
  }
  async copyPage() {
    const pg = this.cur || await this.page(this.pno);
    const t = pg.body.trim() + (pg.foot && pg.foot.trim() ? "\n__________\n" + pg.foot.trim() : "") + "\n" + this.cite(this.pno);
    await navigator.clipboard.writeText(t); toast("نُسخت الصفحة مع التوثيق");
  }

  drawEditor(pg) {
    this.scroll.innerHTML = `<div class="page"><div class="ph"><span>تحرير ${esc(this.label(this.pno))}</span><span class="muted">يُحفظ أصل الصفحة للتراجع</span></div>
      <div class="muted small">المتن</div><textarea id="eb" rows="16">${esc(pg.body)}</textarea>
      <div class="muted small" style="margin-top:10px">الحواشي</div><textarea id="ef" rows="6">${esc(pg.foot)}</textarea>
      <div class="row" style="margin-top:12px"><button class="btn pri" id="es">حفظ (Ctrl+S)</button><button class="btn" id="ec">إلغاء</button><span class="muted small">التعديل يُحدّث فهرس البحث لهذه الصفحة.</span></div>
      <div class="etools"><span class="muted small">أدوات الصفحة (لا تُحفظ حتى تضغط «حفظ»):</span>
        <button class="btn sm pri" data-op="all" title="ربط الأسطر، والمبعثر، والتنظيف، والحواشي معًا">إصلاح شامل للصفحة</button>
        <button class="btn sm" data-op="reflow" title="يصل الأسطر المكسورة في فقرات، ويرد الحروف المبعثرة، ويلحق علامات الترقيم المنفصلة">ربط الأسطر والفقرات</button>
        <button class="btn sm" data-op="move" title="يكشف الحواشي المتداخلة مع المتن بأرقامها وينقلها إلى الحاشية">الحواشي ← أسفل الصفحة</button>
        <button class="btn sm" data-op="inplace" title="يعزل كل كتلة حاشية بخط في مكانها">عزل الحاشية في مكانها</button>
        <button class="btn sm" data-op="refs" title="يوحّد أرقام الإحالات إلى (1)">توحيد أرقام الإحالات</button>
        <button class="btn sm" data-op="clean" title="المحارف الخفية والرموز الغريبة والفراغات">تنظيف</button>
        <button class="btn sm" data-op="spell">تصحيح إملائي</button>
        <button class="btn sm" data-op="quran" title="الآيات: التشكيل والقوسان ورقم الآية، بإحصاء قبل التطبيق">الآيات…</button>
        <button class="btn sm" data-op="ai" title="بالذكاء الاصطناعي: يصحح أخطاء التحويل دون تغيير الكلام">إصلاح ذكي</button>
        <button class="btn sm" data-op="mark">↶ كما كانت</button>
        <button class="btn sm ghost" data-op="book">إصلاح الكتاب كله…</button></div></div>`;
    const orig = { body: pg.body, foot: pg.foot };
    $$(".etools [data-op]", this.scroll).forEach(b => b.onclick = async () => {
      const op = b.dataset.op, eb = $("#eb", this.scroll), ef = $("#ef", this.scroll);
      if (op === "book") return fixBookDialog(this.id, () => { this.cache.clear(); this.editing = false; this.show(); });
      if (op === "mark") { eb.value = orig.body; ef.value = orig.foot; return; }
      if (op === "quran") return quranDialog(eb.value, t => { eb.value = t; });
      try {
        b.disabled = true;
        if (op === "ai") { const r = await api("x/ai/fix", { text: eb.value }); if (r.text) eb.value = r.text; }
        else {
          const r = await api("x/fix/page", { op, body: eb.value, foot: ef.value }); eb.value = r.body; ef.value = r.foot;
          const s = r.stats || {}, parts = [[s.joined, "سطرًا وُصل"], [s.stray, "مبعثرًا"], [s.punct, "علامة ترقيم"], [s.symbols, "رمزًا"], [s.invisible, "محرفًا خفيًا"], [s.notes, "كتلة حاشية"]].filter(x => x[0]).map(x => arNum(x[0]) + " " + x[1]);
          toast((parts.length ? parts.join("، ") : "لا تغيير") + " — راجع ثم احفظ", 4000); return;
        }
        toast("تم — راجع ثم احفظ");
      } catch (e) { fail(e); } finally { b.disabled = false; }
    });
    const save = async () => {
      await api("page/save", { book: this.id, pno: this.pno, body: $("#eb", this.scroll).value, foot: $("#ef", this.scroll).value });
      this.cache.delete(this.pno); this.editing = false; toast("حُفظت الصفحة"); this.show();
    };
    $("#es", this.scroll).onclick = save;
    $("#ec", this.scroll).onclick = () => { this.editing = false; this.show(); };
    $$("textarea", this.scroll).forEach(t => t.addEventListener("keydown", e => { e.stopPropagation(); if (e.ctrlKey && e.key.toLowerCase() === "s") { e.preventDefault(); save(); } }));
  }

  async quranCheck() {
    const pg = this.cur || await this.page(this.pno);
    quranDialog(pg.body, async t => { await api("page/save", { book: this.id, pno: this.pno, body: t, foot: pg.foot }); this.cache.delete(this.pno); this.show(); });
  }

  // المقارنة: حتى ثلاثة كتب جنبًا إلى جنب (هذا + كتابان)
  closeSplits() { (this.panes || []).forEach(p => p.el.remove()); this.panes = []; this.splitPane = null; if (!pref("rsideHide", false)) this.sideEl.classList.remove("hide"); }
  async splitWith(bid, bpno) {
    this.panes = this.panes || [];
    if (bid == null && this.panes.length >= 2) return this.closeSplits();
    const books = await api("books");
    let id = bid;
    if (id == null) {
      const open = Tabs.list.filter(t => t.kind === "book" && t.data.book !== this.id).map(t => ({ label: "📖 " + t.title + " (مفتوح)", value: t.data.book }));
      const items = [{ label: "هذا الكتاب نفسه (موضع آخر)", value: this.id }, ...open, ...books.filter(b => b.id !== this.id && !open.find(o => o.value === b.id)).map(b => ({ label: b.title + (b.author ? " — " + b.author : ""), value: b.id }))];
      if (this.panes.length) items.unshift({ label: "✕ إغلاق الكتب المجاورة", value: -1 });
      id = await pick(this.panes.length ? "كتاب ثالث بجانبهما" : "كتاب يُعرض بجانب هذا (للمقارنة)", items);
      if (id == null) return; if (id === -1) return this.closeSplits();
    }
    const tb = Tabs.list.find(t => t.kind === "book" && t.data.book === id);
    const pno = bpno != null ? bpno : id === this.id ? this.pno : tb ? tb.data.pno : (books.find(b => b.id === id) || {}).lastPg || 0;
    const pane = el(`<div style="flex:1;min-width:0;border-inline-end:2px solid var(--line);display:flex"></div>`);
    (this.panes.length ? this.panes[this.panes.length - 1].el : this.el).after(pane);
    this.sideEl.classList.add("hide");
    const sub = new Reader({ data: {}, title: "", view: pane }, pane, id, pno);
    sub.sideEl.classList.add("hide");
    const rec = { el: pane, reader: sub }; this.panes.push(rec); this.splitPane = pane; this.split = sub;
    const close = el(`<button class="ib" title="إغلاق هذا الكتاب المجاور">✕</button>`);
    setTimeout(() => { sub.bar.prepend(close); close.onclick = () => { pane.remove(); this.panes = this.panes.filter(x => x !== rec); if (!this.panes.length) this.closeSplits(); }; }, 300);
  }

  key(e) {
    if ($("#modal").classList.contains("on")) return;
    const tag = (e.target.tagName || "").toLowerCase();
    const typing = tag === "input" || tag === "textarea" || tag === "select";
    if (e.ctrlKey && e.key.toLowerCase() === "f") { e.preventDefault(); this.sideEl.classList.remove("hide"); this.side = "find"; this.drawSide(); return; }
    if (e.ctrlKey && e.key.toLowerCase() === "g") { e.preventDefault(); const pi = $("[data-a=page]", this.bar); pi.focus(); pi.select(); return; }
    if (e.ctrlKey && e.key.toLowerCase() === "b") { e.preventDefault(); this.act("mark"); return; }
    if (e.ctrlKey && e.key.toLowerCase() === "e") { e.preventDefault(); this.act("edit"); return; }
    if (e.ctrlKey && (e.key === "=" || e.key === "+")) { e.preventDefault(); this.act("bigger"); return; }
    if (e.ctrlKey && e.key === "-") { e.preventDefault(); this.act("smaller"); return; }
    if (typing || this.editing) return;
    if (this.cont && (e.key === "ArrowDown" || e.key === "ArrowUp" || e.key === "PageDown" || e.key === "PageUp" || e.key === " ")) return;
    if (e.key === "ArrowLeft" || e.key === "PageDown") { e.preventDefault(); this.go(this.pno + 1); }
    else if (e.key === "ArrowRight" || e.key === "PageUp") { e.preventDefault(); this.go(this.pno - 1); }
    else if (e.key === "Home") { e.preventDefault(); this.go(0); }
    else if (e.key === "End") { e.preventDefault(); this.go(this.b.pages - 1); }
  }
}
