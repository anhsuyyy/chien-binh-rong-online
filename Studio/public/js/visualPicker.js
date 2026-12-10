import { APP, ITEM_TYPE_NAMES, escapeHtml, showToast, getCharIdleIcon, getDefaultItemInfo } from './state.js';

let _vpMode = 'char';
let _vpCallback = null;
const _vpSelectedMap = new Map();

function renderVpSelectedStrip() {
  const strip = document.getElementById('vpSelectedStrip');
  if (!_vpSelectedMap.size) {
    strip.innerHTML = '<span class="meta">Chưa chọn vật phẩm nào — bấm ô bên dưới hoặc chọn Gói Theo Bộ!</span>';
    return;
  }
  const byId = new Map((APP.DATA.items || []).map(x => [x.id, x]));
  strip.innerHTML = Array.from(_vpSelectedMap.entries()).map(([id, rate]) => {
    const it = byId.get(id);
    return `
      <div class="vp-sel-chip" data-id="${id}" style="display:flex;align-items:center;gap:5px;background:#0f291e;border:1px solid #4ade80;border-radius:8px;padding:3px 7px;font-size:12px;">
        <img src="/res/icon/${it?.iconId || 102}.png" style="width:20px;height:20px;object-fit:contain;" />
        <span><b>#${id}</b> ${escapeHtml((it?.name || '').slice(0, 18))}</span>
        <input type="number" class="vp-chip-rate" min="0" max="100" value="${rate}" style="width:52px;padding:2px 4px;font-size:11px;" title="0 = Pool chuẩn, 1..100 = % rơi riêng" />%
        <button type="button" class="vp-chip-del" style="background:none;border:none;color:#f87171;cursor:pointer;padding:0 2px;">✕</button>
      </div>`;
  }).join('');

  strip.querySelectorAll('.vp-sel-chip').forEach(chip => {
    const id = Number(chip.dataset.id);
    chip.querySelector('.vp-chip-rate').onchange = (e) => {
      const v = Math.round(Number(e.target.value) || 0);
      _vpSelectedMap.set(id, (v >= 1 && v <= 100) ? v : 0);
    };
    chip.querySelector('.vp-chip-del').onclick = () => {
      _vpSelectedMap.delete(id);
      renderVpSelectedStrip();
      renderVisualPickerGrid();
    };
  });
}

function applyVpPool(poolKey) {
  const rateRaw = Math.round(Number(document.getElementById('vpPoolRate').value || 30));
  const rate = (rateRaw >= 1 && rateRaw <= 100) ? rateRaw : 0;
  const items = APP.DATA.items || [];
  let matched = [];
  if (poolKey === 'lv15') matched = items.filter(it => it.type >= 1 && it.type <= 5 && it.levelReq >= 10 && it.levelReq <= 20);
  else if (poolKey === 'lv30') matched = items.filter(it => it.type >= 1 && it.type <= 5 && it.levelReq >= 25 && it.levelReq <= 39);
  else if (poolKey === 'lv50') matched = items.filter(it => it.type >= 1 && it.type <= 5 && it.levelReq >= 40 && it.levelReq <= 59);
  else if (poolKey === 'lv65') matched = items.filter(it => it.type >= 1 && it.type <= 5 && it.levelReq >= 60);
  else if (poolKey === 'nr47') matched = items.filter(it => it.id >= 185 && it.id <= 188);
  else if (poolKey === 'stones') matched = items.filter(it => it.id === 102 || (it.id >= 117 && it.id <= 151));
  matched.forEach(it => _vpSelectedMap.set(it.id, rate));
  renderVpSelectedStrip();
  renderVisualPickerGrid();
  showToast(`Đã thêm ${matched.length} vật phẩm gói [${poolKey.toUpperCase()}] (${rate > 0 ? rate + '%' : 'Pool chuẩn'})!`);
}

function renderVisualPickerGrid() {
  const grid = document.getElementById('vpGrid');
  const q = document.getElementById('vpSearch').value.trim().toLowerCase();
  const tFlt = document.getElementById('vpItemType').value;

  if (_vpMode === 'char') {
    const sets = (APP.DATA.charSets || []).filter(s => !q || String(s.id).includes(q));
    grid.innerHTML = sets.map(s => `
      <div class="vp-card" data-val="${s.id}">
        <img src="/res/icon/${getCharIdleIcon(s.id) || 112800}.png" loading="lazy" />
        <div class="vp-lbl"><b>#${s.id}</b></div>
      </div>`).join('');
  } else if (_vpMode === 'costume') {
    const costumes = (APP.DATA.items || []).filter(it => it.type === 6 && (!q || it.name.toLowerCase().includes(q) || String(it.id).includes(q)));
    grid.innerHTML = costumes.map(c => `
      <div class="vp-card" data-val="${c.id}">
        <img src="/res/icon/${c.iconId || 112800}.png" loading="lazy" />
        <div class="vp-lbl"><b>#${c.id}</b> ${escapeHtml(c.name.replace(/^Cải trang /i, '').slice(0, 20))}</div>
      </div>`).join('');
  } else if (_vpMode === 'icon') {
    const iconList = [], seen = new Set();
    (APP.DATA.items || []).forEach(it => {
      if (it.iconId && !seen.has(it.iconId)) { seen.add(it.iconId); iconList.push({ id: it.iconId, label: `#${it.iconId} ${it.name}` }); }
    });
    (APP.DATA.worldSpawns?.bosses || []).forEach(b => {
      if (b.avatarIconId && !seen.has(b.avatarIconId)) { seen.add(b.avatarIconId); iconList.push({ id: b.avatarIconId, label: `#${b.avatarIconId} ${b.displayName || ''}` }); }
    });
    grid.innerHTML = iconList.filter(x => !q || x.label.toLowerCase().includes(q)).slice(0, 180).map(x => `
      <div class="vp-card" data-val="${x.id}">
        <img src="/res/icon/${x.id}.png" loading="lazy" />
        <div class="vp-lbl">${escapeHtml(x.label.slice(0, 26))}</div>
      </div>`).join('');
  } else {
    const filtered = (APP.DATA.items || []).filter(it => {
      if (tFlt !== 'all' && String(it.type) !== tFlt) return false;
      if (q && !it.name.toLowerCase().includes(q) && !String(it.id).includes(q)) return false;
      return true;
    });
    const isSingle = _vpMode === 'item-single';
    grid.innerHTML = filtered.map(it => {
      const sel = !isSingle && _vpSelectedMap.has(it.id);
      const locked = getDefaultItemInfo(it.id)?.tradeLocked;
      const typeLbl = ITEM_TYPE_NAMES[it.type] || `#${it.type}`;
      return `
        <div class="vp-card ${sel ? 'vp-selected' : ''}" data-val="${it.id}">
          <img src="/res/icon/${it.iconId}.png" loading="lazy" />
          <div class="vp-lbl"><b>#${it.id}</b> ${locked ? '🔒 ' : ''}${escapeHtml(it.name.slice(0, 18))}</div>
          <div class="meta" style="font-size:10px;">${escapeHtml(typeLbl)}</div>
        </div>`;
    }).join('');
  }

  grid.querySelectorAll('.vp-card').forEach(card => {
    card.onclick = () => {
      const val = Number(card.dataset.val);
      if (_vpMode === 'items') {
        if (_vpSelectedMap.has(val)) {
          _vpSelectedMap.delete(val);
          card.classList.remove('vp-selected');
        } else {
          const defRateRaw = Math.round(Number(document.getElementById('vpPoolRate')?.value || 0));
          const defRate = (defRateRaw >= 1 && defRateRaw <= 100) ? defRateRaw : 0;
          _vpSelectedMap.set(val, defRate);
          card.classList.add('vp-selected');
        }
        renderVpSelectedStrip();
      } else {
        document.getElementById('visualPickerModal').classList.add('hidden');
        if (_vpCallback) _vpCallback(val);
      }
    };
  });
}

export function openVisualPicker(mode, currentVal, onConfirm) {
  _vpMode = mode;
  _vpCallback = onConfirm;
  const search = document.getElementById('vpSearch');
  const typeSel = document.getElementById('vpItemType');
  search.value = '';
  if (mode === 'items' || mode === 'item-single') {
    const cats = APP.DATA.itemCategories || [];
    typeSel.innerHTML = `<option value="all">Tất cả loại (${APP.DATA.items?.length || 0})</option>` +
      cats.map(c => `<option value="${c.id}">#${c.id} ${escapeHtml(ITEM_TYPE_NAMES[c.id] || c.name)}</option>`).join('');
  }
  typeSel.style.display = (mode === 'items' || mode === 'item-single') ? 'inline-block' : 'none';
  document.getElementById('vpBtnDone').style.display = mode === 'items' ? 'inline-block' : 'none';
  document.getElementById('vpPoolBar').style.display = mode === 'items' ? 'flex' : 'none';
  document.getElementById('vpSelectedStrip').style.display = mode === 'items' ? 'flex' : 'none';

  const titles = {
    char: '🎨 Chọn Ngoại Hình 101-Pose',
    costume: '🎭 Chọn Cải Trang (Sprite 101-Pose + Icon)',
    icon: '🖼️ Chọn Avatar / Icon ID',
    'item-single': '🎁 Chọn 1 Vật Phẩm Để Buff',
    items: '🎁 Chọn Vật Phẩm Rơi, Tỉ Lệ (%) & Gói Theo Bộ',
  };
  document.getElementById('vpTitle').textContent = titles[mode] || titles.items;
  if (mode === 'items') {
    _vpSelectedMap.clear();
    String(currentVal || '').split(/[,;\s]+/).forEach(tok => {
      const t = tok.trim();
      if (!t) return;
      const [idPart, ratePart] = t.split(':');
      const id = Number((idPart || '').trim());
      const rNum = ratePart !== undefined ? Math.round(Number(ratePart)) : 0;
      const rate = (rNum >= 1 && rNum <= 100) ? rNum : 0;
      if (id > 0) _vpSelectedMap.set(id, rate);
    });
    renderVpSelectedStrip();
  }
  renderVisualPickerGrid();
  document.getElementById('visualPickerModal').classList.remove('hidden');
  search.focus();
}

export function initVisualPicker() {
  document.getElementById('vpSearch').oninput = renderVisualPickerGrid;
  document.getElementById('vpItemType').onchange = renderVisualPickerGrid;
  document.getElementById('vpBtnClose').onclick = () => document.getElementById('visualPickerModal').classList.add('hidden');
  document.getElementById('vpBtnDone').onclick = () => {
    document.getElementById('visualPickerModal').classList.add('hidden');
    const csv = Array.from(_vpSelectedMap.entries()).map(([id, rate]) => (rate >= 1 && rate <= 100) ? `${id}:${rate}` : String(id)).join(', ');
    if (_vpCallback) _vpCallback(csv);
  };
  document.querySelectorAll('#vpPoolBar [data-pool]').forEach(btn => {
    btn.onclick = () => applyVpPool(btn.dataset.pool);
  });
}
