import { APP, escapeHtml, showToast, getCharIdleIcon, getCostumeToCharMap } from './state.js';
import { openVisualPicker } from './visualPicker.js';

let _peTargetRow = null;

export function formatDropsWithRates(dropItems, dropRates) {
  const items = Array.isArray(dropItems) ? dropItems : [];
  const rates = Array.isArray(dropRates) ? dropRates : [];
  return items.map((id, idx) => {
    const r = Number(rates[idx] || 0);
    return (r >= 1 && r <= 100) ? `${id}:${r}` : String(id);
  }).join(', ');
}

export function parseDropsWithRates(str, fallbackItems = [205, 102]) {
  const dropItems = [], dropRates = [];
  String(str || '').split(/[,;\s]+/).forEach(tok => {
    const t = tok.trim();
    if (!t) return;
    const [idStr, rateStr] = t.split(':');
    const id = parseInt(idStr, 10);
    if (!Number.isFinite(id) || id <= 0) return;
    let rate = rateStr !== undefined ? parseInt(rateStr, 10) : 0;
    if (!Number.isFinite(rate) || rate < 1 || rate > 100) rate = 0;
    dropItems.push(id);
    dropRates.push(rate);
  });
  if (!dropItems.length) {
    return { dropItems: [...fallbackItems], dropRates: fallbackItems.map(() => 0) };
  }
  return { dropItems, dropRates };
}

export function renderBossPhaseRow(idx, ph, fallbackMobTplId) {
  const tr = document.createElement('tr');
  tr.className = 'boss-phase-row';
  tr.dataset.mobtpl = String(ph.mobTemplateId || fallbackMobTplId || 109);
  const initCid = ph.charDataId || 128;
  const initPrev = getCharIdleIcon(initCid) || ph.avatarIconId || 112800;
  const dropsText = formatDropsWithRates(ph.dropItems || [], ph.dropRates || []);
  tr.innerHTML = `
    <td><b>Phase ${idx + 1}</b></td>
    <td><input type="text" class="bph-name" value="${escapeHtml(ph.displayName || '')}" /></td>
    <td>
      <div class="flex-row" style="flex-wrap:nowrap;">
        <img class="bph-thumb" src="/res/icon/${ph.avatarIconId || initPrev}.png?t=${Date.now()}" style="width:32px;height:32px;object-fit:contain;background:#0b1220;border-radius:6px;border:1px solid var(--border);" />
        <input type="hidden" class="bph-char" value="${initCid}" />
        <input type="hidden" class="bph-icon" value="${ph.avatarIconId || 112800}" />
        <button type="button" class="mini-btn purple-btn bph-pick-costume" style="flex:1;white-space:nowrap;">🎭 Cải Trang (#${initCid})</button>
      </div>
    </td>
    <td><input type="number" class="bph-dame" min="10" step="500" value="${ph.dame || 10000}" /></td>
    <td><input type="number" class="bph-armor" min="0" step="50" value="${ph.armor || 0}" style="width:76px;" /></td>
    <td><input type="number" class="bph-hp" min="100" step="10000" value="${ph.maxHp || 1000000}" /></td>
    <td>
      <div class="flex-row" style="flex-wrap:nowrap;">
        <input type="text" class="bph-drops" value="${escapeHtml(dropsText)}" style="flex:1;min-width:95px;" placeholder="155, 205:50" />
        <button type="button" class="mini-btn bph-pick-drops" title="Chọn đồ rơi">🎁</button>
      </div>
    </td>
    <td>
      <div class="flex-row" style="flex-wrap:nowrap;">
        <button type="button" class="mini-btn blue-btn bph-open-modal">✏️</button>
        ${idx === 0 ? '' : '<button type="button" class="danger mini-btn bph-del">✕</button>'}
      </div>
    </td>`;
  tr.querySelector('.bph-open-modal').onclick = () => openPhaseEditorModal(tr, idx);
  const selChar = tr.querySelector('.bph-char'), inpIcon = tr.querySelector('.bph-icon'), inpDrops = tr.querySelector('.bph-drops');
  const thumb = tr.querySelector('.bph-thumb'), btnCostume = tr.querySelector('.bph-pick-costume');
  btnCostume.onclick = () => openVisualPicker('costume', Number(selChar.value), (chosenItemId) => {
    const item = (APP.DATA.items || []).find(c => c.id === Number(chosenItemId));
    if (!item) return;
    const mappedChar = getCostumeToCharMap()[String(item.id)] || Number(selChar.value) || 128;
    selChar.value = String(mappedChar);
    inpIcon.value = String(item.iconId || 112800);
    btnCostume.textContent = `🎭 #${item.id} ${item.name.replace(/^Cải trang /i, '').slice(0, 14)}`;
    const fid = Number(inpIcon.value) || getCharIdleIcon(mappedChar) || 112800;
    thumb.src = `/res/icon/${fid}.png?t=${Date.now()}`;
    if (idx === 0) document.getElementById('edBossSpritePreview').src = `/res/icon/${fid}.png`;
    showToast(`🎭 Đã chọn ${item.name} → Sprite #${mappedChar} + Icon #${item.iconId}!`);
  });
  tr.querySelector('.bph-pick-drops').onclick = () => openVisualPicker('items', inpDrops.value, (csv) => { inpDrops.value = csv; });
  const del = tr.querySelector('.bph-del');
  if (del) {
    del.onclick = () => {
      tr.remove();
      Array.from(document.querySelectorAll('#edBossPhasesBody tr')).forEach((r, i) => {
        r.firstElementChild.innerHTML = `<b>Phase ${i + 1}</b>`;
      });
    };
  }
  return tr;
}

export function openPhaseEditorModal(tr, idx) {
  _peTargetRow = tr;
  const cid = Number(tr.querySelector('.bph-char').value || 128);
  const ic = Number(tr.querySelector('.bph-icon').value || 112800);
  document.getElementById('peTitle').textContent = `✏️ Chỉnh Sửa Phase ${idx + 1}`;
  document.getElementById('peName').value = tr.querySelector('.bph-name').value || '';
  document.getElementById('peDame').value = tr.querySelector('.bph-dame').value || 10000;
  document.getElementById('peArmor').value = tr.querySelector('.bph-armor')?.value || 0;
  document.getElementById('peHp').value = tr.querySelector('.bph-hp').value || 1000000;
  document.getElementById('peChar').value = String(cid);
  document.getElementById('peIcon').value = String(ic);
  document.getElementById('pePickCostume').textContent = tr.querySelector('.bph-pick-costume')?.textContent || `🎭 Chọn Cải Trang (#${cid})`;
  document.getElementById('peDrops').value = tr.querySelector('.bph-drops').value || '';
  document.getElementById('peThumb').src = `/res/icon/${ic || getCharIdleIcon(cid) || 112800}.png?t=${Date.now()}`;
  document.getElementById('phaseEditorModal').classList.remove('hidden');
}

export function initPhaseEditorModal() {
  document.getElementById('pePickCostume').onclick = () => {
    openVisualPicker('costume', Number(document.getElementById('peChar').value), (chosenItemId) => {
      const item = (APP.DATA.items || []).find(c => c.id === Number(chosenItemId));
      if (!item) return;
      const mappedChar = getCostumeToCharMap()[String(item.id)] || Number(document.getElementById('peChar').value) || 128;
      document.getElementById('peChar').value = String(mappedChar);
      document.getElementById('peIcon').value = String(item.iconId || 112800);
      document.getElementById('pePickCostume').textContent = `🎭 #${item.id} ${item.name.replace(/^Cải trang /i, '').slice(0, 18)}`;
      document.getElementById('peThumb').src = `/res/icon/${item.iconId || 112800}.png?t=${Date.now()}`;
    });
  };
  document.getElementById('pePickDrops').onclick = () => {
    openVisualPicker('items', document.getElementById('peDrops').value, (csv) => { document.getElementById('peDrops').value = csv; });
  };
  document.getElementById('peBtnClose').onclick = () => document.getElementById('phaseEditorModal').classList.add('hidden');
  document.getElementById('peBtnApply').onclick = () => {
    if (!_peTargetRow) return;
    const cid = document.getElementById('peChar').value;
    const ic = document.getElementById('peIcon').value;
    _peTargetRow.querySelector('.bph-name').value = document.getElementById('peName').value;
    _peTargetRow.querySelector('.bph-dame').value = document.getElementById('peDame').value;
    const armorEl = _peTargetRow.querySelector('.bph-armor');
    if (armorEl) armorEl.value = document.getElementById('peArmor').value;
    _peTargetRow.querySelector('.bph-hp').value = document.getElementById('peHp').value;
    _peTargetRow.querySelector('.bph-char').value = cid;
    _peTargetRow.querySelector('.bph-icon').value = ic;
    const btnC = _peTargetRow.querySelector('.bph-pick-costume');
    if (btnC) btnC.textContent = document.getElementById('pePickCostume').textContent;
    const thumb = _peTargetRow.querySelector('.bph-thumb');
    if (thumb) thumb.src = `/res/icon/${ic || getCharIdleIcon(Number(cid)) || 112800}.png?t=${Date.now()}`;
    _peTargetRow.querySelector('.bph-drops').value = document.getElementById('peDrops').value;
    if (_peTargetRow === document.querySelector('#edBossPhasesBody tr:first-child')) {
      document.getElementById('edBossSpritePreview').src = `/res/icon/${ic || getCharIdleIcon(Number(cid)) || 112800}.png`;
    }
    document.getElementById('phaseEditorModal').classList.add('hidden');
  };
}
