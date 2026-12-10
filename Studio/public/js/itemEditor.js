import {
  APP, ITEM_TYPE_NAMES, escapeHtml, showSyncToast, apiPost,
  getDefaultItemInfo, buildAllItemOptionsHtml, getEntryRev, applyServerOverrides,
} from './state.js';

let _editingItemId = null;

function appendItemOptionRow(optId, param) {
  const box = document.getElementById('ieOptionsBox');
  const row = document.createElement('div');
  row.className = 'ie-opt-row';
  row.style.cssText = 'display:grid;grid-template-columns:minmax(0,1fr) 100px auto;gap:8px;align-items:center;background:#111824;padding:8px 10px;border-radius:8px;border:1px solid var(--border);';
  row.innerHTML = `
    <select class="ie-opt-id" style="min-width:0;width:100%;">${buildAllItemOptionsHtml(optId)}</select>
    <input type="number" class="ie-opt-val" value="${param ?? 0}" placeholder="Chỉ số" style="width:100%;" />
    <button type="button" class="danger mini-btn ie-opt-del" title="Xóa option này">✕</button>`;
  row.querySelector('.ie-opt-del').onclick = () => row.remove();
  box.appendChild(row);
}

export function renderItems() {
  const clsFlt = document.getElementById('fltItemClass').value;
  const typeFlt = document.getElementById('fltItemType').value;
  const q = document.getElementById('inpItemSearch').value.trim().toLowerCase();
  const clsNames = { 0: 'Dùng chung', 1: 'Goku', 2: 'Vegeta', 3: 'Piccolo', 4: 'Gohan', 5: 'Trunks' };
  const optCfgs = APP.DATA.overrides?.itemOptionConfigs || {};

  const list = APP.DATA.items.filter(it => {
    if (clsFlt !== 'all' && String(it.classId) !== clsFlt) return false;
    if (typeFlt !== 'all' && String(it.type) !== typeFlt) return false;
    if (q && !it.name.toLowerCase().includes(q) && String(it.id) !== q) return false;
    return true;
  });

  const navItBtn = document.getElementById('navItemsBtn');
  if (navItBtn) navItBtn.textContent = `🎒 ${APP.DATA.items.length} Vật Phẩm Gốc`;
  const heading = document.getElementById('itemsTabHeading');
  if (heading) heading.textContent = `Kho ${APP.DATA.items.length} Vật Phẩm Gốc (version-item v${APP.DATA.versions?.item ?? ''})`;

  const grid = document.getElementById('itemsGrid');
  grid.innerHTML = list.map(it => {
    const cfgs = optCfgs[String(it.id)] || [];
    const defInfo = getDefaultItemInfo(it.id);
    const defCnt = defInfo?.options?.length || 0;
    const lockedBadge = defInfo?.tradeLocked ? '<span class="tag locked">🔒 Khóa GD</span>' : '';
    const ovBadge = cfgs.length ? `<span class="tag override">✏️ Override (${cfgs.length})</span>` : '';
    const defBadge = !cfgs.length && defCnt ? `<span class="meta" style="color:#7dd3fc;"> · ${defCnt} opt gốc</span>` : '';
    const typeLbl = ITEM_TYPE_NAMES[it.type] || `Loại #${it.type}`;
    return `
      <div class="item-tile" data-itemid="${it.id}" style="cursor:pointer;" title="Bấm để xem &amp; chỉnh Option">
        <div class="icon-box"><img src="/res/icon/${it.iconId}.png" loading="lazy" /></div>
        <div style="flex:1;min-width:0;">
          <div style="font-weight:700;font-size:13px;">#${it.id} ${escapeHtml(it.name)}</div>
          <div class="meta">Hệ: <b>${clsNames[it.classId] || `Class ${it.classId}`}</b> · Lv.${it.levelReq} · <b>${typeLbl}</b>${defBadge}</div>
          <div class="flex-row" style="margin-top:3px;">${lockedBadge}${ovBadge}</div>
          <div class="meta">${escapeHtml((it.desc || '').slice(0, 68))}</div>
        </div>
      </div>`;
  }).join('');

  grid.querySelectorAll('.item-tile').forEach(tile => {
    tile.onclick = () => openItemEditor(Number(tile.dataset.itemid));
  });
}

export function openItemEditor(itemId) {
  const it = (APP.DATA.items || []).find(x => x.id === Number(itemId));
  if (!it) return;
  _editingItemId = it.id;
  const typeLbl = ITEM_TYPE_NAMES[it.type] || `Loại #${it.type}`;
  document.getElementById('ieTitle').textContent = `🎒 #${it.id}: ${it.name} (${typeLbl})`;
  document.getElementById('ieIcon').src = `/res/icon/${it.iconId}.png`;
  document.getElementById('ieDesc').textContent = it.desc || '';

  const box = document.getElementById('ieOptionsBox');
  box.innerHTML = '';
  const saved = APP.DATA.overrides?.itemOptionConfigs?.[String(it.id)];
  const defInfo = getDefaultItemInfo(it.id);
  const defOpts = defInfo?.options || [];
  const srcEl = document.getElementById('ieSourceBadge');

  if (Array.isArray(saved) && saved.length > 0) {
    saved.forEach(o => appendItemOptionRow(o.optId ?? o.id, o.param));
    srcEl.innerHTML = `<span class="tag override">✏️ Đang dùng Preset Override (${saved.length} dòng)</span>${defInfo?.tradeLocked ? ' <span class="tag locked">🔒 Khóa GD</span>' : ''}`;
  } else if (defOpts.length > 0) {
    defOpts.forEach(o => appendItemOptionRow(o.optId ?? o.id, o.param));
    srcEl.innerHTML = `<span class="tag cat-target">🎮 Chỉ số mặc định trong Game (${defOpts.length} dòng)</span>${defInfo?.tradeLocked ? ' <span class="tag locked">🔒 Khóa GD</span>' : ''}`;
  } else {
    appendItemOptionRow(11, 0);
    srcEl.innerHTML = `${defInfo?.tradeLocked ? '<span class="tag locked">🔒 Khóa GD</span> · ' : ''}Chưa có option mặc định — thêm tùy chỉnh bên dưới`;
  }
  document.getElementById('itemEditorModal').classList.remove('hidden');
}

export function initItemEditor() {
  document.getElementById('fltItemClass').onchange = renderItems;
  document.getElementById('fltItemType').onchange = renderItems;
  document.getElementById('inpItemSearch').oninput = renderItems;
  document.getElementById('ieBtnClose').onclick = () => document.getElementById('itemEditorModal').classList.add('hidden');
  document.getElementById('ieBtnAddOpt').onclick = () => appendItemOptionRow(11, 0);

  document.getElementById('ieBtnReset').onclick = async () => {
    if (!_editingItemId) return;
    const res = await apiPost('/api/overrides/reset-entry', { section: 'item', id: _editingItemId });
    if (!res.ok) return;
    applyServerOverrides(res.overrides);
    renderItems();
    openItemEditor(_editingItemId);
    showSyncToast(res, `↺ Đã khôi phục option gốc cho vật phẩm #${_editingItemId}!`);
  };

  document.getElementById('ieBtnSave').onclick = async () => {
    if (!_editingItemId) return;
    const options = Array.from(document.querySelectorAll('#ieOptionsBox .ie-opt-row'))
      .map(row => ({
        optId: Number(row.querySelector('.ie-opt-id').value || 0),
        param: Number(row.querySelector('.ie-opt-val').value || 0),
      }))
      .filter(o => o.optId > 0 && (o.param !== 0 || o.optId === 38));
    const baseRev = getEntryRev(`item:${_editingItemId}`);
    const res = await apiPost('/api/items/save-options', { itemId: _editingItemId, options, baseRev });
    if (!res.ok) return;
    applyServerOverrides(res.overrides);
    document.getElementById('itemEditorModal').classList.add('hidden');
    renderItems();
    showSyncToast(res, `💾 Đã lưu ${options.length} option cho vật phẩm #${_editingItemId}!`);
  };
}
