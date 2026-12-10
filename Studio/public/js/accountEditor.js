import {
  APP, escapeHtml, showToast, showSyncToast, apiPost,
  getDefaultItemInfo, isEquipItem, buildAllItemOptionsHtml,
} from './state.js';
import { openVisualPicker } from './visualPicker.js';

let _editingAccUsername = null;
let _editingAccOrig = null;
let _aePickedItemId = 0;
let _playerOverBudget = false;
let _petOverBudget = false;

function updateAeSaveLockState() {
  const btn = document.getElementById('aeBtnSave');
  if (!btn) return;
  const blocked = _playerOverBudget || _petOverBudget;
  btn.disabled = blocked;
  btn.style.opacity = blocked ? '0.45' : '';
  btn.style.cursor = blocked ? 'not-allowed' : '';
}

function evaluateStatBudget(lvId, statIds, outId, errId) {
  const lv = Math.min(80, Math.max(1, Math.round(Number(document.getElementById(lvId).value) || 1)));
  const spent = statIds.reduce((sum, id) => sum + Math.max(0, Math.round(Number(document.getElementById(id).value) || 0)), 0);
  const maxPts = lv * 10;
  const remaining = maxPts - spent;
  const over = remaining < 0;
  const outEl = document.getElementById(outId);
  const errEl = document.getElementById(errId);
  if (outEl) {
    outEl.value = remaining;
    outEl.style.borderColor = over ? '#ef4444' : '';
    outEl.style.color = over ? '#fca5a5' : '';
  }
  if (errEl) {
    errEl.classList.toggle('hidden', !over);
    if (over) {
      errEl.textContent = `⚠️ Vượt ngân sách ${-remaining} điểm! (Đã nhập ${spent} / tối đa ${maxPts} điểm ở Lv.${lv})`;
    }
  }
  return { over, remaining, spent, maxPts, lv };
}

function appendAeBuffOptRow(optId, param) {
  const box = document.getElementById('aeBuffOptsList');
  const row = document.createElement('div');
  row.className = 'ae-opt-row';
  row.style.cssText = 'display:grid;grid-template-columns:minmax(0,1fr) 100px auto;gap:6px;align-items:center;';
  row.innerHTML = `
    <select class="ae-opt-id" style="min-width:0;width:100%;">${buildAllItemOptionsHtml(optId)}</select>
    <input type="number" class="ae-opt-val" value="${param ?? 0}" placeholder="Chỉ số" style="width:100%;" />
    <button type="button" class="danger mini-btn ae-opt-del">✕</button>`;
  row.querySelector('.ae-opt-del').onclick = () => row.remove();
  box.appendChild(row);
}

function recalcAeFreePoints() {
  const res = evaluateStatBudget('aeLevel', ['aeHp', 'aeMp', 'aeAtk', 'aeDef', 'aeCrit'], 'aePotential', 'aePointsError');
  _playerOverBudget = res.over;
  updateAeSaveLockState();
  return res;
}

function recalcPetFreePoints() {
  const fieldsEl = document.getElementById('aePetEditFields');
  if (fieldsEl?.classList.contains('hidden')) {
    _petOverBudget = false;
    document.getElementById('aePetPointsError')?.classList.add('hidden');
    updateAeSaveLockState();
    return { over: false, remaining: 0 };
  }
  const res = evaluateStatBudget('aePetLv', ['aePetHp', 'aePetKi', 'aePetAtk', 'aePetDef', 'aePetCrit'], 'aePetFreePts', 'aePetPointsError');
  _petOverBudget = res.over;
  updateAeSaveLockState();
  return res;
}

function populatePetSection(acc) {
  const sumEl = document.getElementById('aePetSummary');
  const fieldsEl = document.getElementById('aePetEditFields');
  const pet = acc?.pet;
  if (!pet || !pet.exists) {
    sumEl.innerHTML = 'Chưa có Đệ tử — dùng các nút bên trên để cấp nhanh Đệ tử Thường / Ưu Tú.';
    fieldsEl.classList.add('hidden');
    recalcPetFreePoints();
    return;
  }
  const skillById = new Map((APP.DATA?.skills || []).map(s => [s.id, s.name]));
  const slotLabels = (pet.skillSlots || []).map((sl, i) => {
    const sid = Array.isArray(sl) ? sl[0] : -1;
    const nm = sid > 0 ? (skillById.get(sid) || `#${sid}`) : 'Chưa mở';
    return `Ô ${i + 1}: <b>${escapeHtml(nm)}</b>`;
  });
  const clsMap = { 1: 'Xayda', 3: 'Namếc', 4: 'Trái Đất', 5: 'Trái Đất' };
  const tierTag = pet.isElite
    ? '<span class="tag override">🌟 Đệ Ưu Tú (+120% HT)</span>'
    : '<span class="tag cat-target">🐣 Đệ Thường (+100% HT)</span>';
  sumEl.innerHTML = `${tierTag} · Hệ <b>${clsMap[pet.classId] || 'Xayda'}</b> · ${slotLabels.join(' · ')}`;
  fieldsEl.classList.remove('hidden');

  document.getElementById('aePetName').value = pet.name || 'Đệ tử';
  document.getElementById('aePetLv').value = Math.min(80, Math.max(1, pet.level || 1));
  document.getElementById('aePetState').value = String(Math.min(4, Math.max(0, pet.status ?? 0)));
  document.getElementById('aePetHp').value = pet.allocHpPts ?? 0;
  document.getElementById('aePetKi').value = pet.allocKiPts ?? 0;
  document.getElementById('aePetAtk').value = pet.allocSdPts ?? 0;
  document.getElementById('aePetDef').value = pet.allocDefPts ?? 0;
  document.getElementById('aePetCrit').value = pet.allocCritPts ?? 0;
  recalcPetFreePoints();
}

export function setAePickedItem(itemId) {
  _aePickedItemId = Number(itemId || 0);
  const it = (APP.DATA?.items || []).find(x => x.id === _aePickedItemId);
  const preview = document.getElementById('aeBuffItemPreview');
  const lockWrap = document.getElementById('aeBuffLockWrap');
  const qtyWrap = document.getElementById('aeBuffQtyWrap');
  const optWrap = document.getElementById('aeBuffOptWrap');
  if (!it) {
    preview.innerHTML = '<span class="meta">Chưa chọn vật phẩm nào</span>';
    lockWrap.classList.add('hidden');
    qtyWrap.style.display = 'none';
    optWrap.style.display = 'none';
    return;
  }
  const equip = isEquipItem(it);
  const defInfo = getDefaultItemInfo(it.id);
  const hasRealDef = Boolean(defInfo && Array.isArray(defInfo.options) && defInfo.options.length > 0);
  const isOnlineMeta = APP.DATA?.studioMeta?.ok === true;
  const typeNote = equip
    ? (hasRealDef
      ? 'Trang bị — nạp sẵn chỉ số thật'
      : (isOnlineMeta ? 'Trang bị — chưa có option mặc định' : 'Trang bị — chế độ Offline (chỉ số tạm, bật Java Server để nạp đủ chỉ số thật)'))
    : 'Vật phẩm — chọn Số lượng';
  preview.innerHTML = `
    <img src="/res/icon/${it.iconId}.png" style="width:28px;height:28px;object-fit:contain;" />
    <span><b>#${it.id} ${escapeHtml(it.name)}</b> <span class="meta">(${escapeHtml(typeNote)})</span></span>
    <button type="button" class="danger mini-btn" id="aeClearPickedBtn" style="margin-left:auto;">Bỏ chọn</button>`;
  document.getElementById('aeClearPickedBtn').onclick = () => setAePickedItem(0);

  lockWrap.classList.remove('hidden');
  const chk = document.getElementById('aeBuffTradeLocked');
  const chkLbl = document.getElementById('aeBuffTradeLockedLabel');
  const hardLocked = defInfo?.tradeLocked === true;
  chk.checked = hardLocked;
  chk.disabled = hardLocked;
  if (chkLbl) {
    chkLbl.textContent = hardLocked
      ? '🔒 Khóa giao dịch (Khóa cứng theo chính sách game)'
      : '🔒 Khóa giao dịch (Tùy chọn)';
  }
  qtyWrap.style.display = equip ? 'none' : 'flex';
  optWrap.style.display = equip ? 'block' : 'none';
  if (equip) {
    const box = document.getElementById('aeBuffOptsList');
    box.innerHTML = '';
    const ovPreset = APP.DATA.overrides?.itemOptionConfigs?.[String(it.id)];
    const defOpts = defInfo?.options;
    const opts = (Array.isArray(ovPreset) && ovPreset.length > 0)
      ? ovPreset
      : (Array.isArray(defOpts) && defOpts.length > 0 ? defOpts : []);
    if (opts.length > 0) {
      opts.forEach(o => appendAeBuffOptRow(o.optId ?? o.id, o.param));
    } else {
      appendAeBuffOptRow(11, 0);
    }
  } else {
    document.getElementById('aeBuffQty').value = 1;
  }
}

export function renderAccounts() {
  const clsNames = { 1: 'Goku', 2: 'Vegeta', 3: 'Piccolo', 4: 'Gohan', 5: 'Trunks' };
  const grid = document.getElementById('accountsGrid');
  grid.innerHTML = (APP.DATA.accounts || []).map(a => `
    <div class="skill-tile acc-card" data-user="${escapeHtml(a.username)}" style="cursor:pointer;display:flex;justify-content:space-between;align-items:center;gap:10px;padding:10px 14px;">
      <div style="min-width:0;">
        <div style="font-weight:700;font-size:14px;color:var(--accent);white-space:nowrap;overflow:hidden;text-overflow:ellipsis;">${escapeHtml(a.name || '(Chưa tạo)')} <span style="color:#94a3b8;font-weight:500;">(${escapeHtml(a.username)})</span></div>
        <div class="meta">Cấp <b>${a.level || 1}</b> · ${clsNames[a.classId] || 'Chiến binh'}${a.pet?.exists ? ` · 🐾 Đệ Lv.${a.pet.level || 1}` : ''}</div>
      </div>
      <button type="button" class="mini-btn blue-btn" style="white-space:nowrap;flex-shrink:0;">⚡ Chi tiết</button>
    </div>`).join('');

  grid.querySelectorAll('.acc-card').forEach(card => {
    card.onclick = () => openAccountEditor(card.dataset.user);
  });
}

export function openAccountEditor(username) {
  const a = (APP.DATA.accounts || []).find(x => x.username === username);
  if (!a) return;
  _editingAccUsername = username;
  _editingAccOrig = structuredClone(a);
  const lv = Math.min(80, Math.max(1, a.level || 1));
  document.getElementById('aeTitle').textContent = `👤 Quản Lý & Buff Tài Khoản: ${a.username} (${a.name || 'Chưa tạo'})`;
  document.getElementById('aeName').value = a.name || '';
  document.getElementById('aeLevel').value = lv;
  document.getElementById('aeHp').value = a.allocHpPts ?? 0;
  document.getElementById('aeMp').value = a.allocKiPts ?? 0;
  document.getElementById('aeAtk').value = a.allocSdPts ?? 0;
  document.getElementById('aeDef').value = a.allocDefPts ?? 0;
  document.getElementById('aeCrit').value = a.allocCritPts ?? 0;
  recalcAeFreePoints();
  document.getElementById('aeGold').value = a.gold || 0;
  document.getElementById('aeGem').value = a.gem || 0;
  document.getElementById('aeMap').value = Math.min(71, Math.max(1, a.mapId || 8));
  document.getElementById('aeQuest').value = a.mainQuestId || 1;
  populatePetSection(a);
  setAePickedItem(0);
  document.getElementById('accountEditorModal').classList.remove('hidden');
}

async function triggerQuickPetAction(petAction, label) {
  if (!_editingAccUsername) return;
  const res = await apiPost('/api/accounts/save', { username: _editingAccUsername, petAction });
  if (!res.ok) return;
  APP.DATA.accounts = res.accounts;
  renderAccounts();
  const updated = (APP.DATA.accounts || []).find(x => x.username === _editingAccUsername);
  if (updated) {
    _editingAccOrig = structuredClone(updated);
    populatePetSection(updated);
  }
  showSyncToast(res, `Đã áp dụng [${label}] cho ${_editingAccUsername}!`);
}

export function initAccountEditor() {
  ['aeLevel', 'aeHp', 'aeMp', 'aeAtk', 'aeDef', 'aeCrit'].forEach(id => {
    document.getElementById(id).oninput = recalcAeFreePoints;
  });
  ['aePetLv', 'aePetHp', 'aePetKi', 'aePetAtk', 'aePetDef', 'aePetCrit'].forEach(id => {
    document.getElementById(id).oninput = recalcPetFreePoints;
  });

  document.getElementById('aeBtnClose').onclick = () => document.getElementById('accountEditorModal').classList.add('hidden');
  document.getElementById('aeQuickGold').onclick = () => {
    document.getElementById('aeGold').value = Number(document.getElementById('aeGold').value || 0) + 1000000000;
  };
  document.getElementById('aeQuickGem').onclick = () => {
    document.getElementById('aeGem').value = Number(document.getElementById('aeGem').value || 0) + 100000;
  };
  document.getElementById('aeQuickMax').onclick = () => {
    document.getElementById('aeLevel').value = 80;
    document.getElementById('aeHp').value = 300;
    document.getElementById('aeMp').value = 100;
    document.getElementById('aeAtk').value = 300;
    document.getElementById('aeDef').value = 50;
    document.getElementById('aeCrit').value = 50;
    recalcAeFreePoints();
    document.getElementById('aeGold').value = 2000000000;
    document.getElementById('aeGem').value = 999999;
  };
  document.getElementById('aeQuickPetNormal').onclick = () => triggerQuickPetAction('grantNormal', 'Cấp Đệ Tử Thường');
  document.getElementById('aeQuickPetElite').onclick = () => triggerQuickPetAction('grantElite', 'Cấp Đệ Tử Ưu Tú');
  document.getElementById('aeQuickPetLv40').onclick = () => triggerQuickPetAction('levelUp40', 'Đệ Tử Lv.40 Mở Đủ 4 Chiêu');
  document.getElementById('aeBtnPickItems').onclick = () => openVisualPicker('item-single', _aePickedItemId, setAePickedItem);
  document.getElementById('aeBtnAddOpt').onclick = () => appendAeBuffOptRow(11, 0);

  document.getElementById('aeBtnSave').onclick = async () => {
    if (!_editingAccUsername) return;
    const pCheck = recalcAeFreePoints();
    const petCheck = recalcPetFreePoints();
    if (pCheck.over || petCheck.over) {
      const errTxt = document.getElementById(pCheck.over ? 'aePointsError' : 'aePetPointsError')?.textContent;
      showToast(errTxt || '⚠️ Tổng điểm đã vượt ngân sách cho phép!', true);
      return;
    }
    const acc = (APP.DATA.accounts || []).find(x => x.username === _editingAccUsername);
    const addItems = [];
    if (_aePickedItemId > 0) {
      const it = (APP.DATA.items || []).find(x => x.id === _aePickedItemId);
      const equip = isEquipItem(it);
      const qty = equip ? 1 : Math.max(1, Number(document.getElementById('aeBuffQty').value || 1));
      const options = equip
        ? Array.from(document.querySelectorAll('#aeBuffOptsList .ae-opt-row'))
          .map(r => ({ optId: Number(r.querySelector('.ae-opt-id').value || 0), param: Number(r.querySelector('.ae-opt-val').value || 0) }))
          .filter(o => o.optId > 0 && (o.param !== 0 || o.optId === 38))
        : [];
      addItems.push({
        id: _aePickedItemId,
        qty,
        tradeLocked: document.getElementById('aeBuffTradeLocked').checked,
        options,
      });
    }

    const newLv = Math.max(1, Math.min(80, Math.round(Number(document.getElementById('aeLevel').value) || 1)));
    const origLv = Math.min(80, Math.max(1, Number(_editingAccOrig?.level || 1)));
    const payload = {
      username: _editingAccUsername,
      name: document.getElementById('aeName').value,
      allocHpPts: Math.max(0, Math.round(Number(document.getElementById('aeHp').value) || 0)),
      allocKiPts: Math.max(0, Math.round(Number(document.getElementById('aeMp').value) || 0)),
      allocSdPts: Math.max(0, Math.round(Number(document.getElementById('aeAtk').value) || 0)),
      allocDefPts: Math.max(0, Math.round(Number(document.getElementById('aeDef').value) || 0)),
      allocCritPts: Math.max(0, Math.round(Number(document.getElementById('aeCrit').value) || 0)),
      gold: Math.max(0, Number(document.getElementById('aeGold').value || 0)),
      gem: Math.max(0, Number(document.getElementById('aeGem').value || 0)),
      mapId: Math.max(1, Math.min(71, Number(document.getElementById('aeMap').value || 8))),
      mainQuestId: Math.max(1, Number(document.getElementById('aeQuest').value || 1)),
      addItems,
    };
    if (newLv !== origLv) payload.level = newLv;

    if (acc?.pet?.exists) {
      const newPetLv = Math.max(1, Math.min(80, Math.round(Number(document.getElementById('aePetLv').value || 1))));
      const origPetLv = Math.min(80, Math.max(1, Number(_editingAccOrig?.pet?.level || 1)));
      payload.petEdit = {
        name: document.getElementById('aePetName').value.trim() || acc.pet.name,
        status: Math.max(0, Math.min(4, Number(document.getElementById('aePetState').value || 0))),
        allocHpPts: Math.max(0, Math.round(Number(document.getElementById('aePetHp').value) || 0)),
        allocKiPts: Math.max(0, Math.round(Number(document.getElementById('aePetKi').value) || 0)),
        allocSdPts: Math.max(0, Math.round(Number(document.getElementById('aePetAtk').value) || 0)),
        allocDefPts: Math.max(0, Math.round(Number(document.getElementById('aePetDef').value) || 0)),
        allocCritPts: Math.max(0, Math.round(Number(document.getElementById('aePetCrit').value) || 0)),
      };
      if (newPetLv !== origPetLv) payload.petEdit.level = newPetLv;
    }

    const res = await apiPost('/api/accounts/save', payload);
    if (!res.ok) return;
    APP.DATA.accounts = res.accounts;
    document.getElementById('accountEditorModal').classList.add('hidden');
    renderAccounts();
    showSyncToast(res, `💾 Đã lưu & buff ${_editingAccUsername}${addItems.length ? ` (+${addItems.length} vật phẩm)` : ''}!`);
  };
}
