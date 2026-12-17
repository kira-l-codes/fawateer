/*
 * فاتورتي — the page around the sheet: the form, what it remembers, and printing.
 * The sheet itself is laid out in sheet.js, the same layout the phone app prints.
 */

const KEY = 'fawateer.v1';

const el = (id) => document.getElementById(id);

function todayMs() {
  const d = new Date();
  d.setHours(0, 0, 0, 0);
  return d.getTime();
}

function isoDate(ms) {
  const d = new Date(ms);
  const p = (n) => String(n).padStart(2, '0');
  return d.getFullYear() + '-' + p(d.getMonth() + 1) + '-' + p(d.getDate());
}

function styleOf(template) {
  const base = {
    template: 'CLASSIC',
    band: true,
    bandColor: '#FF12263A',
    logo: true,
    logoSize: 'MEDIUM',
    logoPlace: 'RIGHT',
    address: true,
    amountBox: true,
    ruled: true,
    paidRows: false,
    signature: true,
    terms: true,
    font: 'ALMARAI',
    weight: 'NORMAL',
    ink: '#FF12263A',
  };
  const t = TEMPLATES[template] || TEMPLATES.CLASSIC;
  return Object.assign(base, { template }, t.style);
}

function fresh() {
  return {
    type: 'INVOICE',
    number: 1,
    date: todayMs(),
    money: 'USD',
    customerName: '',
    customerPhone: '',
    items: [{ name: '', desc: '', qty: 1, unitPrice: 0 }],
    discount: 0,
    paid: 0,
    note: '',
    settings: {
      businessName: '',
      phone: '',
      address: '',
      logoDataUrl: '',
      termsText: DEFAULT_TERMS,
      paper: 'A4',
      sheet: styleOf('CLASSIC'),
    },
    nextNumbers: { INVOICE: 1, QUOTE: 1, RECEIPT: 1 },
    saved: [],
  };
}

/**
 * The first time the page opens it shows one filled example, so the sheet is not a blank grid.
 * Everything in it is editable and «جديد» clears it.
 */
function sample() {
  const s = fresh();
  s.number = 1;
  s.customerName = 'محمد سعيد';
  s.customerPhone = '03 123 456';
  s.items = [
    { name: 'دهان أبيض 20 لتر', desc: 'مطفي، درجة أولى', qty: 2, unitPrice: 35 },
    { name: 'فرشاة 4 إنش', desc: '', qty: 3, unitPrice: 2.5 },
  ];
  s.settings.businessName = 'مؤسسة النور للتجارة';
  s.settings.phone = '+961 70 000 000';
  s.settings.address = 'السوق التجاري\nصيدا، لبنان';
  return s;
}

function load() {
  try {
    const raw = localStorage.getItem(KEY);
    if (!raw) return null;
    const data = JSON.parse(raw);
    const base = fresh();
    const merged = Object.assign(base, data);
    merged.settings = Object.assign(base.settings, data.settings || {});
    merged.settings.sheet = Object.assign(styleOf('CLASSIC'), (data.settings || {}).sheet || {});
    merged.nextNumbers = Object.assign(base.nextNumbers, data.nextNumbers || {});
    merged.items = Array.isArray(data.items) && data.items.length ? data.items : base.items;
    merged.saved = Array.isArray(data.saved) ? data.saved : [];
    return merged;
  } catch (e) {
    return null;
  }
}

const firstRun = !load();
const state = load() || sample();

let logoImage = null;
let saveTimer = null;

function persist() {
  clearTimeout(saveTimer);
  saveTimer = setTimeout(() => {
    try {
      localStorage.setItem(KEY, JSON.stringify(state));
    } catch (e) {
      /* a full browser store is not worth breaking the page over */
    }
  }, 250);
}

function invoiceOf(s) {
  return {
    type: s.type,
    number: Number(s.number) || 1,
    date: Number(s.date) || todayMs(),
    money: s.money,
    customerName: s.customerName,
    customerPhone: s.customerPhone,
    items: s.items,
    discount: Number(s.discount) || 0,
    paid: Number(s.paid) || 0,
    note: s.note,
  };
}

// ------------------------------------------------------------------ the sheet

function render() {
  const inv = invoiceOf(state);
  const sheet = sheetLayout(inv, state.settings, state.settings.paper);
  const wrap = el('paperwrap');
  const canvas = el('sheet');
  const available = Math.max(240, wrap.clientWidth - 20);
  const cssW = Math.min(available, sheet.widthMm * 2.6);
  const dpr = Math.min(3, window.devicePixelRatio || 1);
  paintSheet(canvas, sheet, (cssW * dpr) / sheet.widthMm, logoImage);
  canvas.style.width = cssW + 'px';
  canvas.style.height = 'auto';

  const { subtotal, total, balance } = invoiceTotals(inv);
  el('sums').innerHTML =
    '<span>المجموع الجزئي <b class="num">' + formatMoney(subtotal, inv.money) + '</b></span>' +
    '<span>المجموع <b class="num">' + formatMoney(total, inv.money) + '</b></span>' +
    '<span>الرصيد <b class="num">' + formatMoney(balance, inv.money) + '</b></span>';

  const t = TEMPLATES[state.settings.sheet.template] || TEMPLATES.CLASSIC;
  el('hint').textContent = t.title + ' · ' + (state.settings.paper === '80mm' ? '80mm' : 'A4') + ' · يُحفظ تلقائياً';
  el('dateNote').textContent = formatDate(state.date);

  persist();
}

// -------------------------------------------------------------------- items

function cell(labelText, input) {
  const l = document.createElement('label');
  const sp = document.createElement('span');
  sp.textContent = labelText;
  l.append(sp, input);
  return l;
}

function renderItems() {
  const box = el('items');
  box.innerHTML = '';
  state.items.forEach((item, i) => {
    const row = document.createElement('div');
    row.className = 'item';

    const name = document.createElement('input');
    name.placeholder = 'اسم الصنف';
    name.value = item.name || '';
    name.dataset.i = i;
    name.dataset.k = 'name';

    const desc = document.createElement('input');
    desc.placeholder = 'الوصف';
    desc.value = item.desc || '';
    desc.dataset.i = i;
    desc.dataset.k = 'desc';

    const qty = document.createElement('input');
    qty.type = 'number';
    qty.inputMode = 'numeric';
    qty.min = '1';
    qty.step = '1';
    qty.value = item.qty;
    qty.dataset.i = i;
    qty.dataset.k = 'qty';

    const price = document.createElement('input');
    price.type = 'number';
    price.inputMode = 'decimal';
    price.min = '0';
    price.step = '0.01';
    price.value = item.unitPrice;
    price.dataset.i = i;
    price.dataset.k = 'unitPrice';

    const total = document.createElement('span');
    total.className = 'rowtotal num';
    total.textContent = formatMoney(Number(item.qty || 0) * Number(item.unitPrice || 0), state.money);

    const del = document.createElement('button');
    del.type = 'button';
    del.className = 'del';
    del.textContent = '×';
    del.title = 'حذف الصنف';
    del.addEventListener('click', () => {
      state.items.splice(i, 1);
      if (!state.items.length) state.items.push({ name: '', desc: '', qty: 1, unitPrice: 0 });
      renderItems();
      render();
    });

    row.append(
      cell('الصنف', name),
      cell('الوصف', desc),
      cell('الكمية', qty),
      cell('السعر', price),
      total,
      del
    );
    box.append(row);
  });
}

el('items').addEventListener('input', (e) => {
  const input = e.target;
  if (!input.dataset || input.dataset.k === undefined) return;
  const i = Number(input.dataset.i);
  const k = input.dataset.k;
  const item = state.items[i];
  if (!item) return;
  if (k === 'qty') item.qty = input.value === '' ? 0 : Math.max(0, parseInt(input.value, 10) || 0);
  else if (k === 'unitPrice') item.unitPrice = input.value === '' ? 0 : Number(input.value) || 0;
  else item[k] = input.value;
  const rowTotal = input.closest('.item').querySelector('.rowtotal');
  if (rowTotal) {
    rowTotal.textContent = formatMoney(Number(item.qty || 0) * Number(item.unitPrice || 0), state.money);
  }
  render();
});

el('btnAddItem').addEventListener('click', () => {
  state.items.push({ name: '', desc: '', qty: 1, unitPrice: 0 });
  renderItems();
  render();
  const inputs = el('items').querySelectorAll('input[data-k="name"]');
  if (inputs.length) inputs[inputs.length - 1].focus();
});

// -------------------------------------------------------------------- fields

const bindings = [
  ['f-number', (v) => (state.number = Math.max(1, parseInt(v, 10) || 1))],
  ['f-date', (v) => (state.date = v ? new Date(v + 'T00:00:00').getTime() : todayMs())],
  ['f-money', (v) => (state.money = v)],
  ['f-customerName', (v) => (state.customerName = v)],
  ['f-customerPhone', (v) => (state.customerPhone = v)],
  ['f-discount', (v) => (state.discount = v === '' ? 0 : Number(v) || 0)],
  ['f-paid', (v) => (state.paid = v === '' ? 0 : Number(v) || 0)],
  ['f-businessName', (v) => (state.settings.businessName = v)],
  ['f-phone', (v) => (state.settings.phone = v)],
  ['f-address', (v) => (state.settings.address = v)],
  ['f-termsText', (v) => (state.settings.termsText = v)],
  ['f-note', (v) => (state.note = v)],
];

bindings.forEach(([id, apply]) => {
  el(id).addEventListener('input', (e) => {
    apply(e.target.value);
    if (id === 'f-money') renderItems();
    render();
  });
});

el('f-paidRows').addEventListener('change', (e) => {
  state.settings.sheet.paidRows = e.target.checked;
  render();
});

el('f-logo').addEventListener('change', (e) => {
  const file = e.target.files && e.target.files[0];
  if (!file) return;
  const reader = new FileReader();
  reader.onload = () => {
    state.settings.logoDataUrl = String(reader.result);
    loadLogo(() => {
      el('logoState').textContent = 'الشعار محفوظ';
      render();
    });
  };
  reader.readAsDataURL(file);
});

el('btnClearLogo').addEventListener('click', () => {
  state.settings.logoDataUrl = '';
  state.settings.logoAspect = 0;
  logoImage = null;
  el('f-logo').value = '';
  el('logoState').textContent = 'لا شعار';
  render();
});

function loadLogo(done) {
  if (!state.settings.logoDataUrl) {
    logoImage = null;
    if (done) done();
    return;
  }
  const img = new Image();
  img.onload = () => {
    logoImage = img;
    // The sheet fits the mark in its own shape, so the layout needs to know that shape.
    state.settings.logoAspect = img.naturalWidth && img.naturalHeight ? img.naturalWidth / img.naturalHeight : 0;
    if (done) done();
  };
  img.onerror = () => {
    logoImage = null;
    state.settings.logoAspect = 0;
    if (done) done();
  };
  img.src = state.settings.logoDataUrl;
}

// ------------------------------------------------------------------ switches

// The mark's size and place, the same two steps the phone app offers.
document.querySelectorAll('[data-logo]').forEach((pick) => {
  pick.addEventListener('change', () => {
    state.settings.sheet[pick.dataset.logo] = pick.value;
    render();
  });
});

document.querySelectorAll('[data-sw]').forEach((box) => {
  box.addEventListener('change', () => {
    state.settings.sheet[box.dataset.sw] = box.checked;
    render();
  });
});

function renderTemplates() {
  const box = el('templates');
  box.innerHTML = '';
  Object.keys(TEMPLATES).forEach((key) => {
    const t = TEMPLATES[key];
    const b = document.createElement('button');
    b.type = 'button';
    b.innerHTML = '<b>' + t.title + '</b><small>' + t.hint + '</small>';
    if (state.settings.sheet.template === key) b.classList.add('on');
    b.addEventListener('click', () => {
      const paidRows = state.settings.sheet.paidRows;
      const kept = {
        font: state.settings.sheet.font,
        weight: state.settings.sheet.weight,
        ink: state.settings.sheet.ink,
      };
      state.settings.sheet = styleOf(key);
      state.settings.sheet.paidRows = paidRows;
      // A template sets the switches; the type he chose stays his.
      Object.assign(state.settings.sheet, kept);
      syncForm();
      render();
    });
    box.append(b);
  });
}

function renderColors() {
  const box = el('colors');
  box.innerHTML = '';
  BAND_COLORS.forEach(([name, argb]) => {
    const b = document.createElement('button');
    b.type = 'button';
    b.title = name;
    b.style.background = cssColor(argb);
    if (state.settings.sheet.bandColor === argb) b.classList.add('on');
    b.addEventListener('click', () => {
      state.settings.sheet.bandColor = argb;
      renderColors();
      render();
    });
    box.append(b);
  });
}

// The type of the sheet: the family, how heavy it is, and the ink it is printed in. The same three
// choices the phone app offers, kept in the same order.

const FONT_LIST = [
  ['ALMARAI', 'Almarai'],
  ['CAIRO', 'Cairo'],
  ['ZAIN', 'Zain'],
];

const WEIGHT_LIST = [
  ['NORMAL', 'عادي'],
  ['MEDIUM', 'متوسط'],
  ['BOLD', 'عريض'],
];

const INK_LIST = [
  ['كحلي', '#FF12263A'],
  ['أسود', '#FF1A1A1A'],
  ['طيني', '#FFC05621'],
  ['زيتوني', '#FF55663C'],
  ['عنابي', '#FF7A2E2E'],
  ['رمادي دافئ', '#FF7C7669'],
  ['أزرق', '#FF2F5D8A'],
  ['بنفسجي', '#FF5B3A8A'],
];

function renderFonts() {
  const box = el('fonts');
  box.innerHTML = '';
  FONT_LIST.forEach(([key, name]) => {
    const b = document.createElement('button');
    b.type = 'button';
    b.textContent = name;
    // The label stays in the page's own font, like the phone's chips: three names each set in a
    // different face read as three different sizes in one row.
    if ((state.settings.sheet.font || 'ALMARAI') === key) b.classList.add('on');
    b.addEventListener('click', () => {
      state.settings.sheet.font = key;
      renderFonts();
      render();
    });
    box.append(b);
  });
}

function renderWeights() {
  const box = el('weights');
  box.innerHTML = '';
  WEIGHT_LIST.forEach(([key, name]) => {
    const b = document.createElement('button');
    b.type = 'button';
    b.textContent = name;
    if ((state.settings.sheet.weight || 'NORMAL') === key) b.classList.add('on');
    b.addEventListener('click', () => {
      state.settings.sheet.weight = key;
      renderWeights();
      render();
    });
    box.append(b);
  });
}

function renderInks() {
  const box = el('inks');
  box.innerHTML = '';
  INK_LIST.forEach(([name, argb]) => {
    const b = document.createElement('button');
    b.type = 'button';
    b.title = name;
    b.style.background = cssColor(argb);
    if ((state.settings.sheet.ink || '#FF12263A') === argb) b.classList.add('on');
    b.addEventListener('click', () => {
      state.settings.sheet.ink = argb;
      renderInks();
      render();
    });
    box.append(b);
  });
}

// --------------------------------------------------------------------- types

document.querySelectorAll('#types button').forEach((b) => {
  b.addEventListener('click', () => {
    state.type = b.dataset.type;
    state.number = state.nextNumbers[state.type] || 1;
    document.querySelectorAll('#types button').forEach((x) => x.classList.toggle('on', x === b));
    syncForm();
    render();
  });
});

document.querySelectorAll('#papers button').forEach((b) => {
  b.addEventListener('click', () => {
    state.settings.paper = b.dataset.paper;
    document.querySelectorAll('#papers button').forEach((x) => x.classList.toggle('on', x === b));
    render();
  });
});

// --------------------------------------------------------------------- saved

function renderSaved() {
  const box = el('saved');
  box.innerHTML = '';
  if (!state.saved.length) {
    const p = document.createElement('div');
    p.className = 'empty';
    p.textContent = 'لا محفوظات بعد. زر «حفظ» يضيف الورقة هنا.';
    box.append(p);
    return;
  }
  state.saved.forEach((entry, i) => {
    const row = document.createElement('div');
    row.className = 'row';

    const open = document.createElement('button');
    open.type = 'button';
    open.className = 't';
    open.style.textAlign = 'start';
    open.textContent = (TYPES[entry.type] || TYPES.INVOICE).title + ' ' + String(entry.number).padStart(4, '0') +
      ' — ' + (entry.customerName || 'بلا زبون') + ' — ' + formatDate(entry.date);
    open.addEventListener('click', () => {
      Object.keys(entry).forEach((k) => {
        if (k !== 'id' && k !== 'total') state[k] = entry[k];
      });
      document.querySelectorAll('#types button').forEach((x) => x.classList.toggle('on', x.dataset.type === state.type));
      renderItems();
      syncForm();
      render();
      toast('فُتحت الورقة');
    });

    const money = document.createElement('span');
    money.className = 'm';
    money.textContent = formatMoney(entry.total, entry.money);

    const del = document.createElement('button');
    del.type = 'button';
    del.className = 'del';
    del.textContent = '×';
    del.title = 'حذف';
    del.addEventListener('click', () => {
      state.saved.splice(i, 1);
      renderSaved();
      persist();
    });

    row.append(open, money, del);
    box.append(row);
  });
}

el('btnSave').addEventListener('click', () => {
  const inv = invoiceOf(state);
  const { total } = invoiceTotals(inv);
  const entry = Object.assign({}, inv, { id: String(Date.now()), total });
  state.saved.unshift(entry);
  state.saved = state.saved.slice(0, 60);
  state.nextNumbers[state.type] = (Number(state.number) || 0) + 1;
  renderSaved();
  persist();
  toast('حُفظت الورقة');
});

el('btnNew').addEventListener('click', () => {
  state.number = state.nextNumbers[state.type] || 1;
  state.date = todayMs();
  state.customerName = '';
  state.customerPhone = '';
  state.items = [{ name: '', desc: '', qty: 1, unitPrice: 0 }];
  state.discount = 0;
  state.paid = 0;
  state.note = '';
  renderItems();
  syncForm();
  render();
  toast('ورقة جديدة');
});

// ------------------------------------------------------------------- printing

function printSheet() {
  const inv = invoiceOf(state);
  const sheet = sheetLayout(inv, state.settings, state.settings.paper);
  const canvas = document.createElement('canvas');
  paintSheet(canvas, sheet, 300 / 25.4, logoImage);
  const img = new Image();
  img.onload = () => {
    const area = el('printArea');
    area.innerHTML = '';
    img.style.width = sheet.widthMm + 'mm';
    img.style.height = 'auto';
    area.append(img);
    const style = document.createElement('style');
    style.textContent = '@page { size: ' + sheet.widthMm + 'mm auto; margin: 0; }';
    document.head.append(style);
    setTimeout(() => {
      window.print();
      setTimeout(() => style.remove(), 2000);
    }, 60);
  };
  img.src = canvas.toDataURL('image/png');
}

function downloadPng() {
  const inv = invoiceOf(state);
  const sheet = sheetLayout(inv, state.settings, state.settings.paper);
  const canvas = document.createElement('canvas');
  paintSheet(canvas, sheet, 300 / 25.4, logoImage);
  const name = 'fawateer-' + String(inv.number).padStart(4, '0') + '.png';
  canvas.toBlob((blob) => {
    const a = document.createElement('a');
    a.href = URL.createObjectURL(blob);
    a.download = name;
    a.click();
    setTimeout(() => URL.revokeObjectURL(a.href), 4000);
    toast('نُزّلت الصورة');
  }, 'image/png');
}

el('btnPrint').addEventListener('click', printSheet);
el('btnPrint').addEventListener('contextmenu', (e) => {
  e.preventDefault();
  downloadPng();
});

// --------------------------------------------------------------------- toast

let toastTimer = null;
function toast(message) {
  const t = el('toast');
  t.textContent = message;
  t.classList.add('on');
  clearTimeout(toastTimer);
  toastTimer = setTimeout(() => t.classList.remove('on'), 1800);
}

// ---------------------------------------------------------------------- boot

function syncForm() {
  el('f-number').value = state.number;
  el('f-date').value = isoDate(state.date);
  el('f-money').value = state.money;
  el('f-customerName').value = state.customerName || '';
  el('f-customerPhone').value = state.customerPhone || '';
  el('f-discount').value = state.discount || 0;
  el('f-paid').value = state.paid || 0;
  el('f-paidRows').checked = !!state.settings.sheet.paidRows;
  el('f-businessName').value = state.settings.businessName || '';
  el('f-phone').value = state.settings.phone || '';
  el('f-address').value = state.settings.address || '';
  el('f-termsText').value = state.settings.termsText || '';
  el('f-note').value = state.note || '';
  el('logoState').textContent = state.settings.logoDataUrl ? 'الشعار محفوظ' : 'لا شعار';
  document.querySelectorAll('[data-sw]').forEach((box) => {
    box.checked = !!state.settings.sheet[box.dataset.sw];
  });
  document.querySelectorAll('[data-logo]').forEach((pick) => {
    pick.value = state.settings.sheet[pick.dataset.logo] || '';
  });
  document.querySelectorAll('#types button').forEach((x) => x.classList.toggle('on', x.dataset.type === state.type));
  document.querySelectorAll('#papers button').forEach((x) => x.classList.toggle('on', x.dataset.paper === state.settings.paper));
  renderTemplates();
  renderColors();
  renderFonts();
  renderWeights();
  renderInks();
}

function boot() {
  renderItems();
  syncForm();
  renderSaved();
  loadLogo(() => render());
  window.addEventListener('resize', () => render());
  if (firstRun) setTimeout(() => toast('هذه ورقة مثال — عدّلها أو اضغط «جديد»'), 600);
  if (document.fonts && document.fonts.ready) {
    document.fonts.ready.then(() => {
      _mctx = null;
      render();
    });
  }
}

boot();
