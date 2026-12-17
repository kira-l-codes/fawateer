/*
 * فاتورتي — the printed sheet.
 *
 * This is the page's copy of the phone app's sheet layout (SheetRenderer.kt). It builds the same
 * neutral list of draw operations, in millimetres, and then paints that list on a canvas. Keeping
 * the layout here and the painting separate is what makes the page and the app print one sheet
 * instead of two that drift apart.
 */

const MEASURE = 8; // measurement scale in px per mm; the ops never depend on the output scale

// The families the sheet can be set in, and the three real weights each one ships.
const FONTS = { ALMARAI: 'Almarai', CAIRO: 'Cairo', ZAIN: 'Zain' };
const WEIGHT_STEPS = [400, 700, 900];
const WEIGHTS = { NORMAL: 0, MEDIUM: 1, BOLD: 2 };

// The family and step the layout is being built for, set at the top of sheetLayout. A heading is
// one step above the sheet's own weight, the same rule the phone app follows.
let FACE = { family: FONTS.ALMARAI, step: 0 };
let INK = '#FF12263A';

const COL = {
  navy: '#FF12263A',
  muted: '#FF4D6076',
  line: '#FFE3E0D8',
  tint: '#FFF2F1ED',
  white: '#FFFFFFFF',
};

const TYPES = {
  INVOICE: { title: 'فاتورة', numberLabel: 'رقم الفاتورة' },
  QUOTE: { title: 'عرض سعر', numberLabel: 'رقم العرض' },
  RECEIPT: { title: 'إيصال استلام', numberLabel: 'رقم الإيصال' },
};

const DEFAULT_TERMS =
  'البضاعة المباعة لا تُرد ولا تُستبدل بعد 3 أيام، ويُرجى التحقق من الكميات عند الاستلام';

const FOOTER = 'شكراً لتعاملكم معنا — الدفع نقداً عند الاستلام';

const BAND_COLORS = [
  ['كحلي', '#FF12263A'],
  ['حبري', '#FF1F2A37'],
  ['أخضر', '#FF2F6F4E'],
  ['عنابي', '#FF7A2E2E'],
  ['برتقالي', '#FFC05621'],
  ['رمادي', '#FF4D6076'],
];

const TEMPLATES = {
  CLASSIC: {
    title: 'كلاسيكي',
    hint: 'شريط ملوّن، جدول مسطّر، صندوق المبلغ والتوقيع',
    style: {},
  },
  MODERN: {
    title: 'عصري',
    hint: 'شريط ملوّن وخطوط رقيقة، بلا صناديق',
    style: { amountBox: false, ruled: false },
  },
  PLAIN: {
    title: 'مختصر',
    hint: 'اسم النشاط وسطر واحد لكل صنف، أقل حبر',
    style: {
      band: false, logo: false, address: false,
      amountBox: false, ruled: false, signature: false, terms: false,
    },
  },
};

// ------------------------------------------------------------------ text helpers

let _mctx = null;
function measureCtx() {
  if (!_mctx) _mctx = document.createElement('canvas').getContext('2d');
  return _mctx;
}

function fontAt(sizeMm, bold, mono, scale) {
  const weight = mono ? (bold ? 700 : 400) : WEIGHT_STEPS[Math.min(FACE.step + (bold ? 1 : 0), 2)];
  const family = mono ? '"Source Code Pro"' : '"' + FACE.family + '", sans-serif';
  return weight + ' ' + (sizeMm * scale) + 'px ' + family;
}

function fontFor(sizeMm, bold, mono) {
  return fontAt(sizeMm, bold, mono, MEASURE);
}

function measure(value, sizeMm, bold, mono) {
  const ctx = measureCtx();
  ctx.font = fontFor(sizeMm, bold, mono);
  return ctx.measureText(String(value)).width;
}

/** One line, trimmed with an ellipsis rather than spilling into the next column. */
function fit(value, sizeMm, bold, mono, maxMm) {
  let cut = String(value);
  if (measure(cut, sizeMm, bold, mono) <= maxMm * MEASURE) return cut;
  while (cut.length && measure(cut + '…', sizeMm, bold, mono) > maxMm * MEASURE) {
    cut = cut.slice(0, -1);
  }
  return cut + '…';
}

/**
 * The words of a cell, wrapped to the width it has and capped: the last line kept is cut with an
 * ellipsis rather than running into the next column. A blank value gives no lines at all, so an
 * empty description draws nothing. The phone does the same in fitLines.
 */
function fitLines(value, sizeMm, bold, mono, maxMm, maxLines) {
  const lines = wrapText(value, sizeMm, bold, mono, maxMm);
  if (lines.length <= maxLines) return lines;
  const kept = lines.slice(0, maxLines - 1);
  kept.push(fit(lines.slice(maxLines - 1).join(' '), sizeMm, bold, mono, maxMm));
  return kept;
}

/** Breaks a phrase into lines that fit maxMm, the way the phone does it. */
function wrapText(value, sizeMm, bold, mono, maxMm) {
  const words = String(value).split(' ').filter((w) => w.trim() !== '');
  if (!words.length) return [];
  const max = maxMm * MEASURE;
  const lines = [];
  let current = '';
  for (const word of words) {
    const candidate = current ? current + ' ' + word : word;
    if (measure(candidate, sizeMm, bold, mono) <= max || !current) current = candidate;
    else {
      lines.push(current);
      current = word;
    }
  }
  if (current) lines.push(current);
  return lines;
}

// ------------------------------------------------------------------ formatting

/** 12.5 -> "$ 12.50"; 150000 -> "150,000 ل.ل" */
function formatMoney(value, money) {
  const decimals = money === 'LBP' ? 0 : 2;
  const body = Number(value || 0).toLocaleString('en-US', {
    minimumFractionDigits: decimals,
    maximumFractionDigits: decimals,
  });
  return money === 'USD' ? '$ ' + body : body + ' ل.ل';
}

/** Keeps a Latin amount or number reading left to right inside the Arabic layout. */
function ltr(value) {
  return '\u2066' + value + '\u2069';
}

/** Numeric DD/MM/YYYY everywhere, never a month name. */
function formatDate(ms) {
  const d = new Date(ms);
  const p = (n) => String(n).padStart(2, '0');
  return p(d.getDate()) + '/' + p(d.getMonth() + 1) + '/' + d.getFullYear();
}

function needsFooter(note) {
  return !String(note || '').replace(/\u0640/g, '').includes('شكراً لتعاملكم معنا');
}

function invoiceTotals(inv) {
  const subtotal = (inv.items || []).reduce(
    (sum, it) => sum + Number(it.qty || 0) * Number(it.unitPrice || 0),
    0
  );
  const total = Math.max(0, subtotal - Number(inv.discount || 0));
  const balance = Math.max(0, total - Number(inv.paid || 0));
  return { subtotal, total, balance };
}

// ------------------------------------------------------------------ the layout

/**
 * Lays one sheet out and hands back the operations that describe it.
 * inv: the invoice, set: the shop settings (with set.sheet holding the switches).
 */
/**
 * The largest copy of a mark of the given width/height ratio that fits a box, centred in it. The
 * mark is fitted, never stretched: a wide shop mark squeezed into a square prints too small to read.
 */
// The three size steps, as [A4 width, A4 height, 80mm width, 80mm height] in millimetres.
const LOGO_SIZES = { SMALL: [26, 16, 20, 9], MEDIUM: [36, 22, 28, 12], LARGE: [46, 28, 36, 15] };

function fitLogo(boxW, boxH, aspect) {
  if (!aspect || aspect <= 0) return [0, 0, boxW, boxH];
  const w = Math.min(boxW, boxH * aspect);
  const h = w / aspect;
  return [(boxW - w) / 2, (boxH - h) / 2, w, h];
}

function sheetLayout(inv, set, paper) {
  const style = set.sheet || {};
  FACE = { family: FONTS[style.font] || FONTS.ALMARAI, step: WEIGHTS[style.weight] || 0 };
  INK = style.ink || COL.navy;
  const type = TYPES[inv.type] || TYPES.INVOICE;
  const ops = [];
  const { subtotal, total, balance } = invoiceTotals(inv);
  const money = inv.money === 'LBP' ? 'LBP' : 'USD';
  const moneyLtr = (v) => ltr(formatMoney(v, money));

  const fill = (x, y, w, h, c, r = 0) => ops.push({ t: 'rect', x, y, w, h, c, r });
  const stroke = (x, y, w, h, c, sw = 0.25, r = 0, dashed = false) =>
    ops.push({ t: 'rect', x, y, w, h, c, stroke: true, sw, r, dashed });
  const line = (x1, y1, x2, y2, c = COL.line, w = 0.25) =>
    ops.push({ t: 'line', x1, y1, x2, y2, c, w });
  const image = (x, y, w, h) => ops.push({ t: 'image', x, y, w, h });
  const text = (s, x, y, size, c, bold = false, mono = false, align = 'right') =>
    ops.push({ t: 'text', s: String(s), x, y, size, c, bold, mono, align });

  const address = String(set.address || '')
    .split('\n')
    .map((s) => s.trim())
    .filter((s) => s !== '');
  const phone = String(set.phone || '').trim();

  function totalsRows() {
    const rows = [['المجموع الجزئي', moneyLtr(subtotal), false]];
    if (Number(inv.discount || 0) > 0) {
      rows.push(['خصم', ltr('- ' + formatMoney(inv.discount, money)), false]);
    }
    rows.push(['المجموع', moneyLtr(total), false]);
    if (style.paidRows) {
      rows.push(['المبلغ المدفوع', moneyLtr(inv.paid), false]);
      rows.push(['الرصيد المستحق', moneyLtr(balance), true]);
    }
    return rows;
  }

  // ---------------------------------------------------------------- A4

  function a4() {
    const margin = 10;
    const left = margin;
    const right = 210 - margin;
    const contentW = right - left;
    let y = margin;

    if (style.band) {
      fill(left, y, contentW, 10, style.bandColor, 1.5);
      text(type.title, left + contentW / 2, y + 6.9, 5.2, COL.white, true, false, 'center');
      y += 16;
    }

    // Shop mark on the right, the shop name and address centred beside it.
    const headTop = y;
    const size = LOGO_SIZES[style.logoSize] || LOGO_SIZES.MEDIUM;
    const logoW = size[0];
    const logoH = size[1];
    const place = style.logoPlace || 'RIGHT';
    const stacked = place === 'CENTER';
    const logoRoom = style.logo && !stacked ? logoW + 6 : 0;
    let logoBottom = headTop;
    if (style.logo) {
      const boxX = place === 'RIGHT' ? right - logoW : place === 'LEFT' ? left : left + (contentW - logoW) / 2;
      if (set.logoDataUrl) {
        const f = fitLogo(logoW, logoH, set.logoAspect);
        image(boxX + f[0], headTop + f[1], f[2], f[3]);
      } else {
        stroke(boxX, headTop, logoW, logoH, COL.muted, 0.3, 1.5, true);
        text('الشعار', boxX + logoW / 2, headTop + logoH / 2 + 1, 3, COL.muted, false, false, 'center');
      }
      logoBottom = headTop + logoH;
    }
    const nameLeft = style.logo && place === 'LEFT' ? left + logoRoom : left;
    const nameWidth = contentW - logoRoom;
    const centre = nameLeft + nameWidth / 2;
    const business = String(set.businessName || '').trim() || type.title;
    let ty = stacked ? logoBottom + 5 : headTop + 5.6;
    wrapText(business, 5.4, true, false, nameWidth).forEach((l) => {
      text(l, centre, ty, 5.4, INK, true, false, 'center');
      ty += 6.2;
    });
    if (style.address) {
      address.forEach((l) => {
        text(l, centre, ty, 3.2, COL.muted, false, false, 'center');
        ty += 4.4;
      });
      if (phone) {
        let size = 3.2;
        while (measure(phone, size, false, true) > 60 * MEASURE && size > 2.2) size -= 0.1;
        text(phone, centre, ty, size, COL.muted, false, true, 'center');
        ty += 4.4;
      }
    }
    y = Math.max(headTop + (style.logo ? 20 : 0), ty) + 6;

    // The amount-due box, and the customer beside it.
    const boxW = 78;
    const boxH = 21;
    const boxTop = y;
    if (style.amountBox) {
      stroke(right - boxW, boxTop, boxW, boxH, INK, 0.3, 1);
      const rows = [
        [type.numberLabel, ltr(String(inv.number).padStart(4, '0'))],
        ['التاريخ', formatDate(inv.date)],
        ['المبلغ المستحق', moneyLtr(total)],
      ];
      rows.forEach(([label, value], i) => {
        const rowTop = boxTop + i * 7;
        fill(right - 30, rowTop, 30, 7, COL.tint);
        if (i > 0) line(right - boxW, rowTop, right, rowTop);
        line(right - 30, rowTop, right - 30, rowTop + 7);
        text(label, right - 2, rowTop + 4.7, 3.1, INK, true, false, 'right');
        text(value, right - 32, rowTop + 4.7, 3.4, INK, false, true, 'right');
      });
    }
    let billBottom = boxTop;
    const customerName = String(inv.customerName || '').trim();
    const customerPhone = String(inv.customerPhone || '').trim();
    if (customerName || customerPhone) {
      let by = boxTop + 3.2;
      text('إلى', left + 60, by, 3, COL.muted, false, false, 'right');
      by += 5.2;
      text(customerName || 'بلا زبون', left + 60, by, 4.4, INK, true, false, 'right');
      by += 4.8;
      if (customerPhone) {
        text(ltr(customerPhone), left + 60, by, 3.2, COL.muted, false, true, 'right');
        by += 4.4;
      }
      billBottom = by;
    }
    y = Math.max(boxTop + (style.amountBox ? boxH : 0), billBottom) + 8;

    // Items.
    // الصنف gets the width its words need and الوصف gives it up: a printed invoice that cuts an
    // item's name hands the customer a document that names the wrong thing.
    const cols = [46, 58, 28, 16, 42];
    const headerH = 7.5;
    const rowH = 8.5;
    const colX = [right];
    for (let i = 0; i < cols.length - 1; i++) colX.push(colX[i] - cols[i]);
    if (style.ruled) {
      fill(left, y, contentW, headerH, COL.tint);
      stroke(left, y, contentW, headerH, COL.line);
    }
    text('الصنف', colX[0] - 2, y + 5, 3.2, INK, true, false, 'right');
    text('الوصف', colX[1] - 2, y + 5, 3.2, INK, true, false, 'right');
    text('سعر الوحدة', colX[2] - cols[2] / 2, y + 5, 3.2, INK, true, false, 'center');
    text('الكمية', colX[3] - cols[3] / 2, y + 5, 3.2, INK, true, false, 'center');
    text('السعر', colX[4] - cols[4] / 2, y + 5, 3.2, INK, true, false, 'center');
    if (style.ruled) {
      for (let i = 1; i < cols.length; i++) line(colX[i], y, colX[i], y + headerH);
    } else {
      line(left, y + headerH, right, y + headerH, COL.line, 0.4);
    }
    y += headerH;

    // One line of text in a cell, and the room a row needs when it holds two of them. A row of
    // single lines is exactly the height it always was.
    const cellLineH = 4.4;
    (inv.items || []).forEach((item) => {
      const itemTotal = Number(item.qty || 0) * Number(item.unitPrice || 0);
      const nameLines = fitLines(item.name || '', 3.4, false, false, cols[0] - 4, 2);
      const descLines = fitLines(item.desc || '', 3, false, false, cols[1] - 4, 2);
      const lines = Math.max(nameLines.length, descLines.length, 1);
      const height = Math.max(rowH, 5.5 + (lines - 1) * cellLineH + 3);
      nameLines.forEach((line, index) => {
        text(line, colX[0] - 2, y + 5.5 + index * cellLineH, 3.4, INK, false, false, 'right');
      });
      descLines.forEach((line, index) => {
        text(line, colX[1] - 2, y + 5.5 + index * cellLineH, 3, COL.muted, false, false, 'right');
      });
      text(ltr(formatMoney(item.unitPrice, money)), colX[2] - cols[2] / 2, y + 5.5, 3.3, INK, false, true, 'center');
      text(String(item.qty), colX[3] - cols[3] / 2, y + 5.5, 3.3, INK, false, true, 'center');
      text(ltr(formatMoney(itemTotal, money)), colX[4] - cols[4] / 2, y + 5.5, 3.3, INK, false, true, 'center');
      if (style.ruled) {
        stroke(left, y, contentW, height, COL.line);
        for (let i = 1; i < cols.length; i++) line(colX[i], y, colX[i], y + height);
      } else {
        line(left, y + height, right, y + height);
      }
      y += height;
    });

    // Totals, at the left of the page under the last column.
    y += 5;
    const rows = totalsRows();
    const totalsW = 88;
    const totalRowH = 7;
    const totalsTop = y;
    const totalsLeft = left;
    const totalsRight = left + totalsW;
    if (style.ruled) stroke(totalsLeft, totalsTop, totalsW, totalRowH * rows.length, INK, 0.3, 1);
    rows.forEach(([label, value, last], i) => {
      const rowTop = totalsTop + i * totalRowH;
      const highlight = last && style.paidRows;
      if (highlight) fill(totalsLeft, rowTop, totalsW, totalRowH, style.bandColor);
      if (style.ruled) {
        fill(totalsRight - 34, rowTop, 34, totalRowH, highlight ? style.bandColor : COL.tint);
        if (i > 0) line(totalsLeft, rowTop, totalsRight, rowTop);
        line(totalsRight - 34, rowTop, totalsRight - 34, rowTop + totalRowH);
      } else if (i > 0) {
        line(totalsLeft, rowTop, totalsRight, rowTop);
      }
      const color = highlight ? COL.white : INK;
      text(label, totalsRight - 2, rowTop + 4.8, 3.2, color, true, false, 'right');
      text(value, totalsLeft + 2, rowTop + 4.8, 3.5, color, last, true, 'left');
    });
    y = totalsTop + totalRowH * rows.length + 6;

    // Note, signature, terms.
    if (String(inv.note || '').trim()) {
      wrapText(inv.note, 3, false, false, contentW).forEach((l) => {
        text(l, right, y + 3.6, 3, COL.muted, false, false, 'right');
        y += 4.2;
      });
      y += 4;
    }
    if (style.signature) {
      y = Math.max(y + 14, 246);
      line(left + 15, y, left + 95, y, COL.muted, 0.3);
      text('التوقيع', left + 55, y - 2, 3.2, INK, true, false, 'center');
      y += 8;
    }
    if (style.terms && String(set.termsText || '').trim()) {
      y += 4;
      text('شروط الفاتورة', 105, y, 3.2, INK, true, false, 'center');
      y += 4.6;
      wrapText(set.termsText, 3, false, false, 150).forEach((l) => {
        text(l, 105, y, 3, COL.muted, false, false, 'center');
        y += 4.2;
      });
    }
    if (needsFooter(inv.note)) {
      y += 4;
      let size = 3;
      while (measure(FOOTER, size, false, false) > 150 * MEASURE && size > 2.2) size -= 0.1;
      text(FOOTER, 105, y, size, COL.muted, false, false, 'center');
      y += 4;
    }
    return Math.max(297, y + 6);
  }

  // ------------------------------------------------------------- 80mm receipt

  function receipt() {
    const margin = 4;
    const left = margin;
    const right = 80 - margin;
    const contentW = right - left;
    let y = 5;

    if (style.band) {
      fill(left, y, contentW, 8, style.bandColor, 1);
      text(type.title, left + contentW / 2, y + 5.5, 3.9, COL.white, true, false, 'center');
      y += 12;
    }

    if (style.logo) {
      const size = LOGO_SIZES[style.logoSize] || LOGO_SIZES.MEDIUM;
      const logoW = size[2];
      const logoH = size[3];
      const place = style.logoPlace || 'RIGHT';
      const x = place === 'RIGHT' ? left + contentW - logoW : place === 'LEFT' ? left : left + contentW / 2 - logoW / 2;
      if (set.logoDataUrl) {
        const f = fitLogo(logoW, logoH, set.logoAspect);
        image(x + f[0], y + f[1], f[2], f[3]);
      } else {
        stroke(x, y, logoW, logoH, COL.muted, 0.25, 1, true);
        text('الشعار', x + logoW / 2, y + logoH / 2 + 1, 2.2, COL.muted, false, false, 'center');
      }
      y += logoH + 3;
    }

    const business = String(set.businessName || '').trim() || type.title;
    wrapText(business, 3.9, true, false, contentW).forEach((l) => {
      text(l, left + contentW / 2, y + 3, 3.9, INK, true, false, 'center');
      y += 4.6;
    });
    if (style.address) {
      const centre = left + contentW / 2;
      address.forEach((l) => {
        text(l, centre, y + 2.6, 2.6, COL.muted, false, false, 'center');
        y += 3.6;
      });
      if (phone) {
        let size = 2.7;
        while (measure(phone, size, false, true) > contentW * MEASURE && size > 1.8) size -= 0.1;
        text(phone, centre, y + 2.6, size, COL.muted, false, true, 'center');
        y += 3.8;
      }
    }
    y += 2;

    if (style.amountBox) {
      const rows = [
        [type.numberLabel, ltr(String(inv.number).padStart(4, '0'))],
        ['التاريخ', formatDate(inv.date)],
        ['المبلغ المستحق', moneyLtr(total)],
      ];
      const h = 5.6;
      stroke(left, y, contentW, h * 3, INK, 0.25, 0.8);
      rows.forEach(([label, value], i) => {
        const rowTop = y + i * h;
        fill(right - 26, rowTop, 26, h, COL.tint);
        if (i > 0) line(left, rowTop, right, rowTop);
        line(right - 26, rowTop, right - 26, rowTop + h);
        text(label, right - 1.5, rowTop + 3.7, 2.5, INK, true, false, 'right');
        text(value, right - 27.5, rowTop + 3.7, 2.7, INK, false, true, 'right');
      });
      y += h * 3 + 3;
    }

    const customerName = String(inv.customerName || '').trim();
    const customerPhone = String(inv.customerPhone || '').trim();
    if (customerName || customerPhone) {
      text('إلى', right, y + 2.6, 2.4, COL.muted, false, false, 'right');
      y += 4;
      text(customerName || 'بلا زبون', right, y + 2.8, 3.2, INK, true, false, 'right');
      y += 4.4;
      if (customerPhone) {
        text(ltr(customerPhone), right, y + 2.6, 2.6, COL.muted, false, true, 'right');
        y += 3.8;
      }
    }
    line(left, y + 1, right, y + 1, COL.line, 0.3);
    y += 4;

    (inv.items || []).forEach((item) => {
      const itemTotal = Number(item.qty || 0) * Number(item.unitPrice || 0);
      wrapText(item.name || '', 3, true, false, contentW).forEach((l) => {
        text(l, right, y + 2.9, 3, INK, true, false, 'right');
        y += 4;
      });
      if (String(item.desc || '').trim()) {
        wrapText(item.desc, 2.6, false, false, contentW).forEach((l) => {
          text(l, right, y + 2.6, 2.6, COL.muted, false, false, 'right');
          y += 3.6;
        });
      }
      text(String(item.qty) + ' × ' + formatMoney(item.unitPrice, money), right, y + 2.7, 2.6, COL.muted, false, true, 'right');
      text(formatMoney(itemTotal, money), left, y + 2.9, 3, INK, true, true, 'left');
      y += 4;
      line(left, y, right, y, COL.line, 0.25);
      y += 2.4;
    });

    const rows = totalsRows();
    const rowH = 5.2;
    const totalsTop = y;
    if (style.ruled) stroke(left, totalsTop, contentW, rowH * rows.length, INK, 0.25, 0.8);
    rows.forEach(([label, value, last], i) => {
      const rowTop = totalsTop + i * rowH;
      const highlight = last && style.paidRows;
      if (highlight) fill(left, rowTop, contentW, rowH, style.bandColor);
      if (style.ruled && !highlight) fill(right - 26, rowTop, 26, rowH, COL.tint);
      if (i > 0) line(left, rowTop, right, rowTop);
      if (style.ruled) line(right - 26, rowTop, right - 26, rowTop + rowH);
      const color = highlight ? COL.white : INK;
      text(label, right - 1.5, rowTop + 3.5, 2.6, color, true, false, 'right');
      text(value, left + 1.5, rowTop + 3.5, 2.8, color, last, true, 'left');
    });
    y = totalsTop + rowH * rows.length + 3;

    if (String(inv.note || '').trim()) {
      wrapText(inv.note, 2.5, false, false, contentW).forEach((l) => {
        text(l, left + contentW / 2, y + 2.6, 2.5, COL.muted, false, false, 'center');
        y += 3.6;
      });
      y += 1.5;
    }
    if (style.signature) {
      y += 6;
      line(left + 8, y, right - 8, y, COL.muted, 0.25);
      text('التوقيع', left + contentW / 2, y - 1.6, 2.5, INK, true, false, 'center');
      y += 4.5;
    }
    if (style.terms && String(set.termsText || '').trim()) {
      y += 2;
      wrapText(set.termsText, 2.4, false, false, contentW).forEach((l) => {
        text(l, left + contentW / 2, y + 2.5, 2.4, COL.muted, false, false, 'center');
        y += 3.4;
      });
    }
    if (needsFooter(inv.note)) {
      y += 2.5;
      let size = 2.4;
      while (measure(FOOTER, size, false, false) > contentW * MEASURE && size > 1.6) size -= 0.1;
      text(FOOTER, left + contentW / 2, y, size, COL.muted, false, false, 'center');
      y += 3;
    }
    return y + 4;
  }

  const isA4 = paper !== '80mm';
  const heightMm = isA4 ? a4() : receipt();
  return {
    widthMm: isA4 ? 210 : 80,
    heightMm,
    logo: set.logoDataUrl || null,
    ops,
  };
}

// ------------------------------------------------------------------ the painter

function cssColor(argb) {
  const hex = String(argb).replace('#', '');
  if (hex.length !== 8) return '#' + hex;
  const a = parseInt(hex.slice(0, 2), 16) / 255;
  const r = parseInt(hex.slice(2, 4), 16);
  const g = parseInt(hex.slice(4, 6), 16);
  const b = parseInt(hex.slice(6, 8), 16);
  return 'rgba(' + r + ',' + g + ',' + b + ',' + a + ')';
}

/** Paints a laid-out sheet onto a canvas at pxPerMm. Returns the canvas. */
function paintSheet(canvas, sheet, pxPerMm, logoImage) {
  const w = Math.round(sheet.widthMm * pxPerMm);
  const h = Math.round(sheet.heightMm * pxPerMm);
  canvas.width = w;
  canvas.height = h;
  const g = canvas.getContext('2d');
  g.fillStyle = '#FFFFFF';
  g.fillRect(0, 0, w, h);
  g.textBaseline = 'alphabetic';
  // The sheet is an Arabic page, but a run with no strong character (a phone number, an amount)
  // reads left to right, exactly as the phone app draws it.
  g.direction = 'ltr';
  const k = pxPerMm;

  sheet.ops.forEach((op) => {
    if (op.t === 'rect') {
      g.beginPath();
      const x = op.x * k, y = op.y * k, rw = op.w * k, rh = op.h * k;
      if (op.r) {
        if (g.roundRect) g.roundRect(x, y, rw, rh, op.r * k);
        else g.rect(x, y, rw, rh);
      } else {
        g.rect(x, y, rw, rh);
      }
      if (op.stroke) {
        g.strokeStyle = cssColor(op.c);
        g.lineWidth = Math.max(1, (op.sw || 0.25) * k);
        g.setLineDash(op.dashed ? [1.2 * k, 1.2 * k] : []);
        g.stroke();
        g.setLineDash([]);
      } else {
        g.fillStyle = cssColor(op.c);
        g.fill();
      }
    } else if (op.t === 'line') {
      g.beginPath();
      g.strokeStyle = cssColor(op.c);
      g.lineWidth = Math.max(1, op.w * k);
      g.moveTo(op.x1 * k, op.y1 * k);
      g.lineTo(op.x2 * k, op.y2 * k);
      g.stroke();
    } else if (op.t === 'text') {
      g.font = fontAt(op.size, op.bold, op.mono, k);
      g.fillStyle = cssColor(op.c);
      g.textAlign = op.align === 'left' ? 'left' : op.align === 'center' ? 'center' : 'right';
      g.fillText(op.s, op.x * k, op.y * k);
    } else if (op.t === 'image') {
      if (logoImage && logoImage.complete && logoImage.naturalWidth) {
        g.drawImage(logoImage, op.x * k, op.y * k, op.w * k, op.h * k);
      }
    }
  });
  return canvas;
}
