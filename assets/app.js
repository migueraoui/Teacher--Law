/* التشريع المدرسي
   المسارات: #home  #grades  #saved  #files  #about  #art-25-54-107  #grade-sec-1 */
(function () {
'use strict';

const { docs, corps, topics, grades, arts } = window.LAWS;
const $ = id => document.getElementById(id);
const app = $('app');
const APP = window.AndroidApp || null;                 // موجود داخل تطبيق أندرويد فقط
const PDF = document.body.dataset.pdf || '';           // فارغ: لا تظهر روابط ملفات PDF
const wide = matchMedia('(min-width:760px)'), desk = matchMedia('(min-width:1120px)');
const key = a => a.d + '-' + a.n;
const byKey = new Map(arts.map(a => [key(a), a]));
const docOf = docs.reduce((o, d) => { o[d.id] = d; return o; }, {});
const gradeOf = new Map([].concat(...grades.map(g => g.rows.map(r => [r.id, Object.assign(r, { group: g.name })]))));
const esc = s => String(s).replace(/[&<>"']/g, c => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));
const ic = n => `<svg aria-hidden="true"><use href="#i-${n}"/></svg>`;

/* ---------- الحالة والذاكرة ---------- */
const store = {
  get(k, d) { try { const v = localStorage.getItem('qa.' + k); return v === null ? d : JSON.parse(v); } catch (e) { return d; } },
  set(k, v) { try { localStorage.setItem('qa.' + k, JSON.stringify(v)); } catch (e) { /* التصفح الخاص */ } }
};
const S = {
  tab: 'home', open: '', q: '', gq: '', doc: '', corps: '', topic: '', common: false,
  lang: 'ar', size: store.get('size', 1), saved: store.get('saved', []).filter(k => byKey.has(k))
};
const SIZES = [17, 19, 22, 25];

/* ---------- العدد والمعدود ---------- */
function countOf(n, one, two, few, many) {
  if (n === 1) return one;
  if (n === 2) return two;
  const r = n % 100;
  return n + ' ' + (r >= 3 && r <= 10 ? few : many);
}
const nArts = n => n ? countOf(n, 'مادة واحدة', 'مادتان', 'مواد', 'مادة') : 'لا توجد مواد';

/* ---------- البحث ----------
   التوحيد حرف بحرف كي نعرف موضع كل حرف في النص الأصلي عند التظليل. */
const MAP = { 'أ': 'ا', 'إ': 'ا', 'آ': 'ا', 'ٱ': 'ا', 'ى': 'ي', 'ئ': 'ي', 'ؤ': 'و', 'ة': 'ه', '’': "'", 'œ': 'o' };
'٠١٢٣٤٥٦٧٨٩'.split('').forEach((c, i) => { MAP[c] = String(i); });
'àâä:a,éèêë:e,îï:i,ôö:o,ùûü:u,ç:c'.split(',').forEach(p => { const [f, t] = p.split(':'); for (const c of f) MAP[c] = t; });
const SKIP = /[\u064b-\u0652\u0670\u0640]/;
function norm(s) {
  let o = '';
  for (const c of s.toLowerCase()) { if (!SKIP.test(c)) o += MAP[c] || c; }
  return o;
}
function normMap(s) {
  let o = ''; const at = []; const low = s.toLowerCase();
  for (let i = 0; i < low.length; i++) { const c = low[i]; if (!SKIP.test(c)) { o += MAP[c] || c; at.push(i); } }
  at.push(s.length);
  return { o, at };
}
let index = null;
function buildIndex() {
  if (index) return;
  index = arts.map(a => ({
    a, head: norm([a.h, a.s].join(' ')), ar: norm(a.ar.join('\n')), fr: a.fr ? norm(a.fr.join('\n')) : ''
  }));
}
const SYN = {                                          // كلمات يستعملها الأساتذة ومقابلها في النص
  'استاذ': ['استاذ', 'اساتذ'], 'اساتذ': ['استاذ', 'اساتذ'],
  'منح': ['منح', 'علاو', 'تعويض'], 'علاو': ['علاو'],
  'راتب': ['راتب', 'رواتب', 'مرتبات'], 'اجر': ['اجر', 'راتب', 'رواتب'],
  'تحويل': ['تحويل', 'نقل'], 'تنقل': ['تنقل', 'نقل'],
  'تثبيت': ['تثبيت', 'ترسيم'], 'عقوب': ['عقوب', 'تاديب', 'اخطاء'],
  'ساعات': ['ساع'], 'ساع': ['ساع'], 'ناظر': ['ناظر', 'نظار'],
  'تلميذ': ['تلميذ', 'تلاميذ'], 'صنف': ['صنف', 'اصناف', 'تصنيف'], 'مرض': ['مرض', 'صحي'],
  'اسبوعي': ['اسبوع'], 'سنوي': ['سنوي']
};
const STOP = new Set(['في', 'من', 'على', 'علي', 'الى', 'الي', 'عن', 'او', 'و', 'ان', 'ما', 'هل', 'كم', 'de', 'la', 'le', 'les', 'des', 'du', 'et', 'en', 'l', 'd']);
const reEsc = s => s.replace(/[.*+?^${}()|[\]\\]/g, '\\$&');

function parse(raw) {
  const text = raw.trim().replace(/\s+/g, ' ');
  const n = norm(text);
  if (!n) return null;
  const num = n.match(/^(?:الماده|ماده|الماد|المواد|م|art\.?|article)?\s*(\d{1,3})$/);
  const latin = /[a-z]/.test(n) && !/[\u0621-\u064a]/.test(n);
  let words = n.split(/[\s،,.؟?!()«»"]+/).filter(Boolean);
  const kept = words.filter(w => !STOP.has(w));
  if (kept.length) words = kept;
  const res = words.map(w => {
    if (latin) return new RegExp('()(' + reEsc(w) + ')', 'g');
    if (/^\d/.test(w)) return new RegExp('(^|[^\\d])(' + reEsc(w) + ')(?!\\d)', 'g');
    let b = w;
    if (b.length > 4) b = b.replace(/^(?:وال|بال|فال|كال|لل|ال)/, '');
    if (b.length > 3) b = b.replace(/ه$/, '');
    const alts = (SYN[b] || [b]).map(reEsc).join('|');
    return new RegExp('(^|[^\\u0621-\\u064a])((?:[وفبلك]{0,2}(?:ال|ل)?|)(?:' + alts + ')[\\u0621-\\u064a]*)', 'g');
  });
  return { text, n, num: num ? +num[1] : 0, latin, res };
}
const hits = (re, s) => { re.lastIndex = 0; let c = 0; while (re.exec(s)) { if (++c > 40) break; } return c; };

function search(Q, pool) {
  buildIndex();
  const inPool = new Set(pool);
  const run = need => {
    const out = [];
    for (const x of index) {
      if (!inPool.has(x.a)) continue;
      const body = Q.latin ? x.fr : x.ar;
      let ok = 0, score = 0;
      for (const re of Q.res) {
        const h = Q.latin ? 0 : hits(re, x.head), c = hits(re, body);
        if (h || c) ok++;
        score += h * 5 + Math.min(c, 6);
      }
      if (!ok || (need && ok < Q.res.length)) continue;
      if (Q.res.length > 1 && body.includes(Q.n)) score += 14;
      const first = body.slice(0, 160);
      if (Q.res.every(re => { re.lastIndex = 0; return re.test(first); })) score += 6;
      out.push({ a: x.a, score: score + ok * 20 });
    }
    return out.sort((p, q) => q.score - p.score).map(r => r.a);
  };
  let list = run(true), loose = false;
  if (!list.length && Q.res.length > 1) { list = run(false); loose = list.length > 0; }
  const exact = Q.num ? arts.filter(a => a.n === Q.num && inPool.has(a)) : [];
  return { list: exact.concat(list.filter(a => !exact.includes(a))), loose, exact: exact.length };
}

/* مواضع التظليل في النص الأصلي */
function ranges(s, Q) {
  if (!Q) return [];
  const { o, at } = normMap(s), out = [];
  for (const re of Q.res) {
    re.lastIndex = 0; let m;
    while ((m = re.exec(o))) {
      const i = m.index + m[1].length;
      out.push([at[i], at[i + m[2].length - 1] + 1]);
      if (m[0] === '') re.lastIndex++;
    }
  }
  out.sort((a, b) => a[0] - b[0]);
  return out.reduce((r, x) => { const l = r[r.length - 1]; if (l && x[0] <= l[1]) l[1] = Math.max(l[1], x[1]); else r.push(x); return r; }, []);
}
/* أرقام مثل 25-54 تبقى من اليسار إلى اليمين */
const numbers = h => h.replace(/\d+-\d+/g, '<span class="num">$&</span>');
function paint(s, Q) {
  let o = '', p = 0;
  for (const [a, b] of ranges(s, Q)) { o += numbers(esc(s.slice(p, a))) + '<mark>' + numbers(esc(s.slice(a, b))) + '</mark>'; p = b; }
  return o + numbers(esc(s.slice(p)));
}
function snippet(a, Q) {
  const P = Q && Q.latin && a.fr ? a.fr : a.ar;
  if (!Q) return { t: P[0], ltr: false };
  const full = P.map(x => x.replace(/^[–\-•—]\s*/, '')).join(' ');
  const r = ranges(full, Q)[0];
  if (!r || r[0] < 70) return { t: full.slice(0, 220), ltr: Q.latin };
  const st = full.indexOf(' ', r[0] - 45) + 1;
  return { t: '… ' + full.slice(st, st + 200), ltr: Q.latin };
}

/* ---------- التصفية ---------- */
const inCorps = (a, c) => !c || (!!a.c && (a.c.includes(c) || (S.common && a.c.length === 0)));
const pass = (a, f) => (!f.doc || a.d === f.doc) && inCorps(a, f.corps) && (!f.topic || a.t.includes(f.topic));
const pool = (over) => { const f = Object.assign({ doc: S.doc, corps: S.corps, topic: S.topic }, over); return arts.filter(a => pass(a, f)); };
const nameIn = (list, id) => (list.find(x => x[0] === id) || [])[1];

function filtersHTML() {
  const opt = (kind, id, label, n, on) =>
    `<button type="button" class="row opt" role="radio" aria-checked="${on}" data-${kind}="${id}" ${!n && !on ? 'disabled' : ''}><span class="tx"><span class="t">${label}</span></span><span class="v">${n}</span>${ic('check')}</button>`;
  const cAll = pool({ corps: '' }).length, tAll = pool({ topic: '' }).length;
  return `<section class="grp"><h2 id="f1">السلك</h2><div class="cells" role="radiogroup" aria-labelledby="f1">`
    + opt('corps', '', 'كل الأسلاك', cAll, !S.corps)
    + corps.map(([id, l]) => opt('corps', id, l, pool({ corps: id }).length, S.corps === id)).join('')
    + `</div>`
    + (S.corps ? `<div class="cells" style="margin-top:12px"><button type="button" class="row" role="switch" aria-checked="${S.common}" data-common><span class="tx"><span class="t" style="font-weight:400">مع الأحكام المشتركة</span></span><span class="sw"></span></button></div><p class="note">تضيف المواد التي تخص كل الموظفين، مثل النقل والتأديب والتقييم.</p>` : '')
    + `</section><section class="grp"><h2 id="f2">الموضوع</h2><div class="cells" role="radiogroup" aria-labelledby="f2">`
    + opt('topic', '', 'كل المواضيع', tAll, !S.topic)
    + topics.map(([id, l]) => opt('topic', id, l, pool({ topic: id }).length, S.topic === id)).join('')
    + `</div></section>`;
}
function onFilter(e) {
  const b = e.target.closest('button'); if (!b) return;
  const d = b.dataset;
  if ('corps' in d) S.corps = d.corps === S.corps ? '' : d.corps;
  else if ('topic' in d) S.topic = d.topic === S.topic ? '' : d.topic;
  else if ('common' in d) S.common = !S.common;
  else return;
  if (S.tab !== 'home') { S.tab = 'home'; if (!S.open) setHash('home'); }
  const at = b.parentNode && [...b.closest('#sheetFilters,#sideFilters').querySelectorAll('button')].indexOf(b);
  const box = b.closest('#sheetFilters,#sideFilters');
  renderList(true);
  const same = 'corps' in d ? `[data-corps="${d.corps}"]` : 'topic' in d ? `[data-topic="${d.topic}"]` : '[data-common]';
  const f = box.querySelector(same) || box.querySelectorAll('button')[at];
  if (f) f.focus({ preventScroll: true });
}

/* ---------- القائمة ---------- */
const rowArt = (a, Q, withDoc) => {
  const s = snippet(a, Q);
  return `<a class="row" href="#art-${key(a)}" data-k="${key(a)}"><span class="tx"><span class="t">المادة ${a.n}${withDoc ? `<i>${docOf[a.d].short} <span class="num">${a.d}</span></i>` : ''}</span><span class="d"${s.ltr ? ' dir="ltr" lang="fr"' : ''}>${paint(s.t, Q)}</span></span>${ic('fwd')}</a>`;
};
function grouped(list) {
  let o = '', h = null, s = null, d = null, open = false;
  for (const a of list) {
    if (a.d !== d || a.h !== h) {
      if (open) o += '</div></section>';
      const label = !S.doc && a.d !== d ? `<small>${esc(docOf[a.d].name)}، ${esc(docOf[a.d].title)}</small>` : '';
      o += `<section class="grp"><h2>${label}${esc(a.h)}</h2>${a.s ? `<p class="sub">${esc(a.s)}</p>` : ''}<div class="cells">`;
      open = true; d = a.d; h = a.h; s = a.s;
    } else if (a.s !== s) {
      o += `</div>${a.s ? `<p class="sub">${esc(a.s)}</p>` : '<p class="sub"></p>'}<div class="cells">`; s = a.s;
    }
    o += rowArt(a, null, false);
  }
  return open ? o + '</div></section>' : '';
}
/* ملفات التحميل: صفحات كل نص مقتطعة من عدد الجريدة الرسمية */
const FILES = [['25-54', 'ar', 44, 386], ['25-54', 'fr', 42, 272], ['25-55', 'ar', 2, 51], ['25-55', 'fr', 2, 35], ['08-04', 'ar', 12, 152]];
const BY = '<footer class="by"><b lang="en" dir="ltr">Made by Ilyes Dev</b><span>ادعوا لنا بالخير</span></footer>';
function filesHTML() {
  return docs.map(d => `<section class="grp"><h2>${numbers(esc(d.name))}<small>${esc(d.title)}</small></h2><div class="cells">${FILES.filter(f => f[0] === d.id).map(([id, l, p, sz]) =>
    `<a class="row plain get" href="${PDF}${id}-${l}.pdf" download="${esc(d.name)}${l === 'fr' ? ' (Français)' : ''}.pdf"><span class="tx"><span class="t">${l === 'fr' ? 'النسخة الفرنسية' : 'النسخة العربية'}</span><span class="d">ملف PDF من ${countOf(p, 'صفحة واحدة', 'صفحتين', 'صفحات', 'صفحة')}، ${sz} كيلوبايت</span></span>${ic('down')}</a>`).join('')}</div></section>`).join('')
    + '<p class="foot">صفحات أصلية من الجريدة الرسمية، جاهزة للطباعة.</p>';
}
/* النسخ 1.0 و1.1 من التطبيق لا تحدّث نفسها: يظهر لها رابط النسخة الجديدة */
const OLD_APP = APP && !APP.self;
const NEW_APP = `<section class="grp"><div class="cells"><a class="row plain act" href="app/Tachri3-Madrasi.apk"><span class="tx"><span class="t">نسخة جديدة من التطبيق</span><span class="d">نزّلها وثبّتها مرة واحدة، وبعدها يتحدّث التطبيق وحده.</span></span>${ic('down')}</a></div></section>`;
const IDEAS = ['الترقية على أساس الشهادة', 'النصاب الأسبوعي', 'العطلة السنوية', 'التربص والترسيم', 'حركة النقل', 'تعويض التأهيل', 'الماستر', 'الأخطاء المهنية'];
let focused = false;

function renderList(keepScroll) {
  const rows = $('rows'), home = S.tab === 'home', gr = S.tab === 'grades', sv = S.tab === 'saved', fl = S.tab === 'files';
  $('listTitle').textContent = home ? (desk.matches ? 'المواد' : 'التشريع المدرسي') : gr ? 'الرتب' : fl ? 'تحميل النصوص' : 'المحفوظات';
  $('listBar').hidden = sv || fl; $('docSeg').hidden = !home; $('chips').hidden = !home; $('filterBtn').hidden = !home;
  const q = $('q'); const val = gr ? S.gq : S.q;
  if (q.value !== val) q.value = val;
  q.placeholder = gr ? 'ابحث عن رتبة' : 'ابحث بكلمة أو رقم مادة';
  $('qClear').hidden = !val;
  document.querySelectorAll('[data-tab]').forEach(t => { t.dataset.tab === S.tab ? t.setAttribute('aria-current', 'page') : t.removeAttribute('aria-current'); });

  if (home) {
    $('docSeg').innerHTML = [['', 'الكل']].concat(docs.map(d => [d.id, d.short === 'القانون الأساسي' ? 'الأساسي' : d.short]))
      .map(([id, l]) => `<button type="button" role="radio" aria-checked="${S.doc === id}" data-doc="${id}">${l}</button>`).join('');
    $('chips').innerHTML = (S.corps ? `<button type="button" data-drop="corps">${esc(nameIn(corps, S.corps))}${S.common ? ' والأحكام المشتركة' : ''}${ic('clear')}</button>` : '')
      + (S.topic ? `<button type="button" data-drop="topic">${esc(nameIn(topics, S.topic))}${ic('clear')}</button>` : '');
    const nf = (S.corps ? 1 : 0) + (S.topic ? 1 : 0);
    $('filterN').hidden = !nf; $('filterN').textContent = nf || '';
    $('filterBtn').setAttribute('aria-label', nf ? 'تصفية، مفعّلة' : 'تصفية');
    const list = pool(), Q = parse(S.q);
    let html = '', shown = list.length;
    if (Q) {
      const r = search(Q, list); shown = r.list.length;
      if (!shown) {
        html = `<div class="empty"><strong>لا نتائج لـ «${esc(Q.text)}»</strong>${nf || S.doc ? 'البحث محصور في التصفية الحالية.<br><button type="button" data-reset>البحث في كل المواد</button>' : 'جرّب كلمة أقصر، أو رقم المادة، أو كلمة فرنسية من نص المرسوم.'}</div>`;
      } else {
        html = `<p class="count">${r.loose ? 'لا توجد مادة تجمع كل الكلمات. هذه أقرب المواد:' : nArts(shown)}</p><section class="grp" style="margin-top:8px"><div class="cells">${r.list.map(a => rowArt(a, Q, !S.doc)).join('')}</div></section>`;
      }
    } else if (focused && !wide.matches) {
      html = `<section class="grp"><h2>اقتراحات</h2><div class="cells">${IDEAS.map(t => `<button type="button" class="row plain act" data-idea="${t}"><span class="tx"><span class="t">${t}</span></span></button>`).join('')}</div></section>`;
    } else if (!shown) {
      html = `<div class="empty"><strong>لا مواد بهذه التصفية</strong>لا يتناول النص المختار هذا السلك أو الموضوع.<br><button type="button" data-reset>عرض كل المواد</button></div>`;
    } else {
      html = (OLD_APP && !nf && !S.doc ? NEW_APP : '') + (nf ? `<p class="count">${nArts(shown)}</p>` : '') + grouped(list)
        + `<section class="grp"><div class="cells"><a class="row plain act" href="#about"><span class="tx"><span class="t">حول النصوص ومصدرها</span></span>${ic('fwd')}</a></div></section>` + BY;
    }
    rows.innerHTML = html;
    $('sheetShow').textContent = shown ? 'عرض ' + (shown === 2 ? 'مادتين' : nArts(shown)) : 'لا توجد مواد';
    $('sheetClear').disabled = !nf;
    const f = filtersHTML(); $('sideFilters').innerHTML = f; $('sheetFilters').innerHTML = f;
  } else if (gr) {
    const n = norm(S.gq.trim()).split(' ').filter(Boolean).map(w => w.length > 4 ? w.replace(/^ال/, '') : w);
    const g2 = grades.map(g => ({ name: g.name, rows: g.rows.filter(r => n.every(w => norm(r.name).includes(w) || String(r.cat) === w || String(r.idx) === w)) })).filter(g => g.rows.length);
    rows.innerHTML = g2.length ? g2.map(g => `<section class="grp"><h2>${esc(g.name)}</h2><div class="cells">${g.rows.map(r =>
      `<a class="row plain" href="#grade-${r.id}" data-k="g-${r.id}"><span class="tx"><span class="t">${esc(r.name)}</span><span class="d">${catText(r)}</span></span>${ic('fwd')}</a>`).join('')}</div></section>`).join('')
      + `<p class="foot">التصنيف حسب المادة 287 من المرسوم التنفيذي <span class="num">25-54</span>.</p>` + BY
      : `<div class="empty"><strong>لا رتبة بهذا الاسم</strong>جرّب: ناظر، مشرف، مقتصد، أو رقم الصنف.</div>`;
    $('sideFilters').innerHTML = filtersHTML();
  } else if (fl) {
    rows.innerHTML = filesHTML() + BY;
    $('sideFilters').innerHTML = filtersHTML();
  } else {
    const list = S.saved.map(k => byKey.get(k));
    rows.innerHTML = list.length ? `<section class="grp" style="margin-top:8px"><div class="cells">${list.map(a => rowArt(a, null, true)).join('')}</div></section><p class="foot">تُحفظ هذه القائمة على هذا الجهاز فقط.</p>` + BY
      : `<div class="empty"><strong>لا مواد محفوظة</strong>افتح أي مادة واضغط علامة الحفظ لتجدها هنا.</div>`;
    $('sideFilters').innerHTML = filtersHTML();
  }
  markCurrent();
  if (!keepScroll) $('listScroll').scrollTop = 0;
}
const catText = r => (typeof r.cat === 'number' ? 'الصنف ' + r.cat : esc(r.cat.replace('خارج الصنف ', 'خارج الصنف، القسم الفرعي '))) + '، الرقم الاستدلالي ' + r.idx;
function markCurrent() {
  const k = S.open.startsWith('art-') ? S.open.slice(4) : S.open.startsWith('grade-') ? 'g-' + S.open.slice(6) : '';
  document.querySelectorAll('#rows .row[data-k]').forEach(r => { r.dataset.k === k ? r.setAttribute('aria-current', 'true') : r.removeAttribute('aria-current'); });
}

/* ---------- القراءة ---------- */
/* إحالات داخلية: «المادتين 3 و4 أعلاه» تصبح روابط داخل النص نفسه */
const REF = /(الماد(?:ة|تين|تان)|المواد)((?:\s*(?:و|،)?\s*\d{1,3})+)((?:\s*\([^)]*\))?\s*(?:أعلاه|أدناه))/g;
const REF_FR = /(articles?)((?:\s*(?:et|à|,)?\s*\d{1,3})+)((?:\s*\([^)]*\))?\s*ci-dessus)/g;
function body(s, a, Q, fr) {
  const cut = []; let m; const re = fr ? REF_FR : REF; re.lastIndex = 0;
  while ((m = re.exec(s))) {
    const off = m.index + m[1].length; let x; const r2 = /\d+/g;
    while ((x = r2.exec(m[2]))) if (byKey.has(a.d + '-' + x[0]) && +x[0] !== a.n) cut.push([off + x.index, off + x.index + x[0].length, x[0]]);
  }
  if (!cut.length) return paint(s, Q);
  let o = '', p = 0;
  for (const [i, j, n] of cut) { o += paint(s.slice(p, i), Q) + `<a href="#art-${a.d}-${n}">${n}</a>`; p = j; }
  return o + paint(s.slice(p), Q);
}
function lawHTML(a, lang, Q) {
  const P = lang === 'fr' ? a.fr : a.ar; let o = '', ul = false;
  for (const p of P) {
    const li = /^[–\-•—]\s*/.test(p);
    if (li !== ul) { o += li ? '<ul>' : '</ul>'; ul = li; }
    const t = p.replace(/^[–\-•—]\s*/, '');
    if (li) o += `<li>${body(t, a, Q, lang === 'fr')}</li>`;
    else o += `<p${/^[أبجد]\s*[–.\-]|^[a-d]\)/.test(p) ? ' class="head"' : ''}>${body(p, a, Q, lang === 'fr')}</p>`;
  }
  return o + (ul ? '</ul>' : '');
}
function tables(a) {
  if (a.d !== '25-54') return '';
  if (a.n === 287) return grades.map(g => `<div class="tbl"><h3>${esc(g.name)}</h3><table><thead><tr><th scope="col">الرتبة</th><th scope="col">الصنف</th><th scope="col">الرقم الاستدلالي الأدنى</th></tr></thead><tbody>${g.rows.map(r =>
    `<tr><td><a href="#grade-${r.id}">${esc(r.name)}</a></td><td>${typeof r.cat === 'number' ? r.cat : esc(r.cat.replace('خارج الصنف ', 'خ ص ق ف '))}</td><td>${r.idx}</td></tr>`).join('')}</tbody></table></div>`).join('')
    + '<p class="note" style="margin-top:14px">خ ص ق ف: خارج الصنف، القسم الفرعي.</p>';
  if (a.n === 288) return `<div class="tbl"><table><thead><tr><th scope="col">المنصب العالي</th><th scope="col">المستوى</th><th scope="col">الزيادة</th></tr></thead><tbody><tr><td>أستاذ منسق للتعليم المتوسط</td><td>2</td><td>125</td></tr><tr><td>أستاذ منسق للتعليم الثانوي</td><td>2</td><td>125</td></tr></tbody></table></div>`;
  return '';
}
const pdfRow = (d, page, label, sub) => PDF ? `<a class="row plain" data-name="${esc(d.jo)}" href="${PDF}${d.pdf}#page=${page}" target="_blank" rel="noopener"><span class="tx"><span class="t">${label}</span><span class="d">${sub}، ملف PDF</span></span>${ic('fwd')}</a>` : `<div class="row plain"><span class="tx"><span class="t">${label}</span><span class="d">${sub}</span></span></div>`;

function readArticle(a) {
  const d = docOf[a.d], i = arts.indexOf(a), Q = S.tab === 'home' ? parse(S.q) : null;
  if (Q && Q.latin && a.fr) S.lang = 'fr';
  else if (Q && !Q.latin) S.lang = 'ar';
  const lang = a.fr && S.lang === 'fr' ? 'fr' : 'ar';
  const prev = arts[i - 1] && arts[i - 1].d === a.d ? arts[i - 1] : null, next = arts[i + 1] && arts[i + 1].d === a.d ? arts[i + 1] : null;
  const step = (x, l) => x ? `<a href="#art-${key(x)}" data-step><small>${l}</small><b>المادة ${x.n}</b></a>` : '<span></span>';
  $('page').innerHTML = `<h1 tabindex="-1" id="readH">المادة ${a.n}</h1>
    <p class="of">${esc(d.name).replace(/\d+-\d+/, '<span class="num">$&</span>')}</p>
    <p class="of">${esc([a.h, a.s].filter(Boolean).join('، '))}</p>
    ${a.fr ? `<div class="seg" role="radiogroup" aria-label="لغة النص"><button type="button" role="radio" aria-checked="${lang === 'ar'}" data-lang="ar">العربية</button><button type="button" role="radio" aria-checked="${lang === 'fr'}" data-lang="fr" lang="fr">Français</button></div>` : ''}
    <div class="law" ${lang === 'fr' ? 'lang="fr" dir="ltr"' : 'lang="ar"'}>${lawHTML(a, lang, Q)}</div>
    ${tables(a)}
    <section class="grp"><div class="cells">${pdfRow(d, lang === 'fr' ? a.fp : a.pp, `النص الأصلي، الصفحة ${lang === 'fr' ? a.fp - 44 : a.pg}`, esc(d.jo) + (lang === 'fr' ? '، النسخة الفرنسية' : ''))}</div></section>
    <nav class="pn" aria-label="التنقل بين المواد">${step(prev, 'السابقة')}${step(next, 'التالية')}</nav>${BY}`;
  $('readBarTitle').textContent = 'المادة ' + a.n;
  $('acts').hidden = false;
  const on = S.saved.includes(key(a));
  $('saveBtn').setAttribute('aria-pressed', on); $('saveBtn').setAttribute('aria-label', on ? 'إزالة من المحفوظات' : 'حفظ المادة');
  document.title = `المادة ${a.n} من ${d.name} | التشريع المدرسي`;
}
function readGrade(r) {
  const A = n => byKey.get('25-54-' + n);
  const list = (t, ns, note) => ns.length ? `<section class="grp"><h2>${t}</h2><div class="cells">${ns.map(n => rowArt(A(n), null, false)).join('')}</div>${note ? `<p class="note">${note}</p>` : ''}</section>` : '';
  const ref = (n, d) => `<a href="#art-${d}-${n}">المادة ${n}</a>`;
  $('page').innerHTML = `<h1 tabindex="-1" id="readH">${esc(r.name)}</h1><p class="of">${esc(r.group)}</p>
    <section class="grp"><dl class="cells">
      <div class="kv"><dt>الصنف</dt><dd>${typeof r.cat === 'number' ? r.cat : esc(r.cat.replace('خارج الصنف ', 'خارج الصنف، القسم الفرعي '))}</dd></div>
      <div class="kv"><dt>الرقم الاستدلالي الأدنى</dt><dd>${r.idx}</dd></div>
      ${r.hours ? `<div class="kv"><dt>النصاب الأسبوعي</dt><dd>${r.hours}${r.c === 'prim' ? '<br>21 ساعة في التحضيري' : ''}</dd></div>` : ''}
    </dl></section>
    ${list('المهام', [r.task])}
    ${list('الالتحاق بهذه الرتبة', r.join)}
    ${list('الترقية من هذه الرتبة', r.next)}
    ${list('الإدماج', r.integ, 'أحكام انتقالية تخص الموظفين الذين كانوا في الخدمة عند صدور المرسوم.')}
    <section class="grp"><h2>العلاوات والتعويضات</h2><dl class="cells">${r.pay.map(p => `<div class="kv tall"><dt>${esc(p[0])}</dt><dd>${esc(p[1])}${ref(p[2], '25-55')}</dd></div>`).join('')}</dl><p class="note">حسب المرسوم التنفيذي <span class="num">25-55</span>.</p></section>${BY}`;
  $('readBarTitle').textContent = r.name.length < 30 ? r.name : '';
  $('acts').hidden = true;
  document.title = r.name + ' | التشريع المدرسي';
}
function readAbout() {
  $('page').innerHTML = `<h1 tabindex="-1" id="readH">النصوص ومصدرها</h1>
    <p class="of" style="margin-top:6px">ثلاثة نصوص رسمية، منقولة مادة بمادة من الجريدة الرسمية.</p>
    ${docs.map(d => `<section class="grp"><h2>${esc(d.title)}</h2><div class="cells">
      <a class="row plain act" href="#home" data-openDoc="${d.id}"><span class="tx"><span class="t">${esc(d.name).replace(/\d+-\d+/, '<span class="num">$&</span>')}</span><span class="d">${d.date}، ${nArts(d.count)}${d.fr ? '، بالعربية والفرنسية' : ''}</span></span>${ic('fwd')}</a>
      ${pdfRow(d, d.id === '08-04' ? 7 : d.id === '25-55' ? 45 : 1, 'النص الأصلي', esc(d.jo))}</div></section>`).join('')}
    <div class="law" style="--fs:17px"><p>${APP ? 'هذا التطبيق ليس تطبيقا رسميا' : 'هذا الموقع ليس موقعا رسميا'}. النصوص معروضة كما صدرت في العددين المذكورين، دون أي تعديل صدر بعدهما. إذا وجدت اختلافا، فالمرجع هو الجريدة الرسمية.</p>
    <p>عرضت وزارة التربية الوطنية في 4 ديسمبر 2025 مسودة مرسوم يعدّل المرسوم <span class="num">25-54</span>. قبل الاعتماد على مادة في ملف إداري، تحقق من آخر نص في <a href="https://www.joradp.dz" target="_blank" rel="noopener">موقع الجريدة الرسمية</a>.</p></div>
    ${APP ? `<section class="grp"><div class="cells"><button type="button" class="row plain act" data-update><span class="tx"><span class="t">البحث عن تحديث</span><span class="d">نسخة التطبيق ${esc(APP.version())}. ${OLD_APP ? 'تصل تعديلات الموقع إلى التطبيق تلقائيا عند الاتصال بالإنترنت.' : 'يتحدّث التطبيق وحده عند الاتصال بالإنترنت.'}</span></span></button></div></section>` : ''}${BY}`;
  $('readBarTitle').textContent = 'النصوص ومصدرها';
  $('acts').hidden = true;
  document.title = 'التشريع المدرسي';
}

/* ---------- التنقل ---------- */
let depth = 0, lastRow = null;
function setHash(h) { try { history.replaceState(null, '', '#' + h); } catch (e) { location.replace('#' + h); } }
function route(first) {
  let h = decodeURIComponent(location.hash.slice(1)); let m;
  const tab = { home: 1, grades: 1, saved: 1, files: PDF ? 1 : 0 }[h] ? h : '';
  if (tab || !h) {
    const changed = (tab || 'home') !== S.tab; S.tab = tab || 'home'; S.open = '';
    if (changed || first) renderList();
    else { markCurrent(); if (S.tab === 'saved') renderList(true); }
    app.classList.remove('reading'); bars();
    if (wide.matches && (first || !$('page').innerHTML)) readAbout();
    if (!first && !wide.matches && lastRow) { const r = document.querySelector(`#rows [data-k="${lastRow}"]`); if (r) r.focus({ preventScroll: true }); }
    document.title = 'التشريع المدرسي';
    return;
  }
  if (first) renderList();
  if ((m = h.match(/^art-(\d\d-\d\d)-(\d+)$/)) && byKey.has(m[1] + '-' + m[2])) { S.open = h; readArticle(byKey.get(m[1] + '-' + m[2])); }
  else if ((m = h.match(/^grade-([a-z0-9-]+)$/)) && gradeOf.has(m[1])) { S.open = h; readGrade(gradeOf.get(m[1])); }
  else if (h === 'about') { S.open = h; readAbout(); }
  else { setHash('home'); return route(first); }
  $('backTxt').textContent = { home: S.q ? 'النتائج' : 'المواد', grades: 'الرتب', saved: 'المحفوظات', files: 'تحميل' }[S.tab];
  $('readScroll').scrollTop = 0; $('readBar').classList.remove('stuck');
  app.classList.add('reading'); bars();
  markCurrent();
  if (!first && !wide.matches) setTimeout(() => $('readH') && $('readH').focus({ preventScroll: true }), 60);
  if (!first) firstMark();
}
function firstMark() {                                  // انزل إلى أول كلمة مطابقة إن كانت خارج الشاشة
  const mk = $('page').querySelector('.law mark'); if (!mk) return;
  const box = $('readScroll'), y = mk.getBoundingClientRect().top - box.getBoundingClientRect().top;
  if (y > box.clientHeight * .75) box.scrollTop = y - box.clientHeight * .35;
}
addEventListener('hashchange', () => { depth++; route(false); });
$('backBtn').addEventListener('click', () => { if (depth > 0) { depth -= 2; history.back(); } else { setHash(S.tab); route(false); } });
document.addEventListener('click', e => {
  const tb = e.target.closest('a[data-tab]');           // الضغط على القسم الحالي يعيد إلى أعلى القائمة
  if (tb && tb.dataset.tab === S.tab) { e.preventDefault(); if (S.open) { setHash(S.tab); route(false); } $('listScroll').scrollTop = 0; return; }
  const st = e.target.closest('a[data-step]');
  if (st) { e.preventDefault(); setHash(st.getAttribute('href').slice(1)); route(false); return; }
  const od = e.target.closest('[data-openDoc]');
  if (od) { S.doc = od.getAttribute('data-openDoc'); S.q = ''; S.corps = S.topic = ''; S.tab = 'home'; renderList(); return; }
  const r = e.target.closest('#rows .row[data-k]'); if (r) lastRow = r.dataset.k;
});

/* ---------- الأحداث ---------- */
let timer;
$('q').addEventListener('input', e => {
  if (S.tab === 'grades') S.gq = e.target.value; else S.q = e.target.value;
  $('qClear').hidden = !e.target.value;
  clearTimeout(timer); timer = setTimeout(() => renderList(), 90);
});
$('q').addEventListener('focus', () => { focused = true; if (APP && !wide.matches) app.classList.add('typing'); if (S.tab === 'home') { buildIndex(); if (!S.q && !wide.matches) renderList(); } });
$('q').addEventListener('blur', () => { app.classList.remove('typing'); setTimeout(() => { if (document.activeElement !== $('q')) { focused = false; if (S.tab === 'home' && !S.q && !wide.matches) renderList(true); } }, 160); });
$('searchForm').addEventListener('submit', e => { e.preventDefault(); $('q').blur(); });
$('qClear').addEventListener('click', () => { if (S.tab === 'grades') S.gq = ''; else S.q = ''; renderList(); $('q').focus(); });
$('docSeg').addEventListener('click', e => { const b = e.target.closest('[data-doc]'); if (!b) return; S.doc = b.dataset.doc; renderList(); $('docSeg').querySelector(`[data-doc="${S.doc}"]`).focus({ preventScroll: true }); });
$('chips').addEventListener('click', e => { const b = e.target.closest('[data-drop]'); if (!b) return; S[b.dataset.drop] = ''; if (b.dataset.drop === 'corps') S.common = false; renderList(); });
$('rows').addEventListener('mousedown', e => { if (e.target.closest('[data-idea]')) e.preventDefault(); });
$('rows').addEventListener('click', e => {
  const i = e.target.closest('[data-idea]');
  if (i) { S.q = i.dataset.idea; $('q').blur(); renderList(); return; }
  if (e.target.closest('[data-reset]')) { S.doc = S.corps = S.topic = ''; S.common = false; renderList(); }
});
$('page').addEventListener('click', e => {
  const b = e.target.closest('[data-lang]'); if (!b) return;
  const top = $('readScroll').scrollTop, Q = S.q; S.lang = b.dataset.lang;
  const a = byKey.get(S.open.slice(4)), keep = S.q; if (parse(Q)) S.q = '';
  readArticle(a); S.q = keep; $('readScroll').scrollTop = top;
  $('page').querySelector(`[data-lang="${S.lang}"]`).focus({ preventScroll: true });
});
$('sideFilters').addEventListener('click', onFilter);
$('sheetFilters').addEventListener('click', onFilter);

const sheet = $('sheet');
$('filterBtn').addEventListener('click', () => { if (sheet.showModal) sheet.showModal(); else sheet.setAttribute('open', ''); $('sheetFilters').scrollTop = 0; });
const closeSheet = () => { if (sheet.close) sheet.close(); else sheet.removeAttribute('open'); $('listScroll').scrollTop = 0; };
$('sheetDone').addEventListener('click', closeSheet);
$('sheetShow').addEventListener('click', closeSheet);
$('sheetClear').addEventListener('click', () => { S.corps = S.topic = ''; S.common = false; renderList(true); });
sheet.addEventListener('click', e => { if (e.target === sheet) closeSheet(); });

let tt;
function toast(t) { const el = $('toast'); el.textContent = t; el.classList.add('on'); clearTimeout(tt); tt = setTimeout(() => el.classList.remove('on'), 1900); }
function copy(t, ok) {
  if (APP) { APP.copy(t); toast(ok); return; }
  const old = () => { const x = document.createElement('textarea'); x.value = t; x.style.cssText = 'position:fixed;opacity:0'; document.body.append(x); x.select(); let r = false; try { r = document.execCommand('copy'); } catch (e) { /* مرفوض */ } x.remove(); toast(r ? ok : 'تعذّر النسخ. حدّد النص وانسخه يدويا.'); };
  if (navigator.clipboard && navigator.clipboard.writeText) navigator.clipboard.writeText(t).then(() => toast(ok), old); else old();
}
const current = () => byKey.get(S.open.slice(4));
$('copyBtn').addEventListener('click', () => {
  const a = current(), d = docOf[a.d], fr = a.fr && S.lang === 'fr';
  copy(fr ? `Article ${a.n} du ${d.fr} (JO n° 04, p. ${a.fp - 44}) :\n${a.fr.join('\n')}` : `المادة ${a.n} من ${d.name}، ${d.title} (${d.jo}، ص ${a.pg}):\n${a.ar.join('\n')}`, 'نُسخ نص المادة');
});
$('shareBtn').addEventListener('click', () => {
  const a = current(), title = `المادة ${a.n} من ${docOf[a.d].name}`, url = location.href;
  if (APP) APP.share(title, url);
  else if (navigator.share) navigator.share({ title, text: title, url }).catch(e => { if (e.name !== 'AbortError') copy(url, 'نُسخ رابط المادة'); });
  else copy(url, 'نُسخ رابط المادة');
});
$('saveBtn').addEventListener('click', () => {
  const k = S.open.slice(4), i = S.saved.indexOf(k);
  if (i < 0) S.saved.unshift(k); else S.saved.splice(i, 1);
  store.set('saved', S.saved);
  $('saveBtn').setAttribute('aria-pressed', i < 0); $('saveBtn').setAttribute('aria-label', i < 0 ? 'إزالة من المحفوظات' : 'حفظ المادة');
  toast(i < 0 ? 'حُفظت المادة' : 'أزيلت من المحفوظات');
  if (S.tab === 'saved') renderList(true);
});
const setSize = () => document.documentElement.style.setProperty('--fs', SIZES[S.size] + 'px');
$('sizeBtn').addEventListener('click', () => { S.size = (S.size + 1) % SIZES.length; store.set('size', S.size); setSize(); });

$('listScroll').addEventListener('scroll', e => $('listBar').classList.toggle('stuck', e.target.scrollTop > 58), { passive: true });
$('readScroll').addEventListener('scroll', e => $('readBar').classList.toggle('stuck', e.target.scrollTop > 48), { passive: true });
addEventListener('keydown', e => {
  if (e.key === '/' && !/INPUT|TEXTAREA/.test(document.activeElement.tagName)) { e.preventDefault(); if (S.tab === 'saved' || S.tab === 'files') { S.tab = 'home'; renderList(); } $('q').focus(); }
  if (e.key === 'Escape' && document.activeElement === $('q')) $('q').blur();
});
if (wide.addEventListener) {
  wide.addEventListener('change', () => { if (wide.matches && !$('page').innerHTML) readAbout(); });
  desk.addEventListener('change', () => renderList(true));
}

/* ---------- تطبيق أندرويد ----------
   التطبيق يعرض ملفات هذا الموقع نفسها، ويستدعي appBack عند زر الرجوع وappToast للرسائل. */
function bars() {                                       // لون شريط الحالة يتبع الشاشة المعروضة
  if (APP) APP.bars(getComputedStyle(document.documentElement).getPropertyValue(S.open && !wide.matches ? '--cell' : '--bg').trim());
}
if (APP) {
  let tall = innerHeight;                               // إغلاق لوحة المفاتيح ينهي الكتابة وتعود الأقسام
  addEventListener('resize', () => { const up = innerHeight - tall; tall = innerHeight; if (up > 120) $('q').blur(); });
  window.appToast = toast;
  // التحديث التلقائي: يُعرض فورا إذا كان المستعمل في أول القائمة، وإلا يُحفظ مكانه ثم يُعاد إليه
  window.appIdle = () => S.tab === 'home' && !S.open && !S.q && !focused && !sheet.open && $('listScroll').scrollTop < 40;
  window.appKeep = () => {
    const k = { list: $('listScroll').scrollTop, read: $('readScroll').scrollTop, s: {} };
    ['tab', 'q', 'gq', 'doc', 'corps', 'topic', 'common', 'lang'].forEach(n => { k.s[n] = S[n]; });
    try { sessionStorage.setItem('qa.keep', JSON.stringify(k)); } catch (e) { /* يعود إلى أول الصفحة فقط */ }
  };
  window.appBack = () => {
    if (sheet.open) { closeSheet(); return true; }
    if (S.open && (depth > 0 || !wide.matches)) { $('backBtn').click(); return true; }
    if (S.tab === 'home' && S.q) { S.q = ''; renderList(); return true; }
    if (S.tab !== 'home') { setHash('home'); route(false); return true; }
    return false;
  };
  document.addEventListener('click', e => {
    if (e.target.closest('[data-update]')) { toast('جارٍ البحث عن تحديث'); APP.update(); return; }
    const l = e.target.closest('a[href^="' + PDF + '"]'); if (!l) return;
    e.preventDefault();
    const [file, page] = l.getAttribute('href').split('#page=');
    if (l.hasAttribute('download')) APP.save(file, l.getAttribute('download'));
    else APP.view(file, +page || 1, l.dataset.name);
  });
}

/* ---------- البداية ---------- */
setSize();
if (!PDF) document.querySelectorAll('[data-tab=files]').forEach(x => x.remove());
app.classList.add('still');
let kept = null;
if (APP) try { kept = JSON.parse(sessionStorage.getItem('qa.keep')); sessionStorage.removeItem('qa.keep'); if (kept) Object.assign(S, kept.s); } catch (e) { kept = null; }
route(true);
if (kept) { $('listScroll').scrollTop = kept.list; $('readScroll').scrollTop = kept.read; }
requestAnimationFrame(() => requestAnimationFrame(() => app.classList.remove('still')));
(window.requestIdleCallback || (f => setTimeout(f, 400)))(buildIndex);
if (!APP && PDF && 'serviceWorker' in navigator && location.protocol === 'https:') navigator.serviceWorker.register('sw.js').catch(() => { /* الموقع يعمل دونه */ });
if (APP) APP.ready();
})();
