import {
  APP, ITEM_TYPE_NAMES, escapeHtml, showToast, showSyncToast,
  apiGet, apiPost, getEntryRev, clearOverridesDirty, applyServerOverrides,
} from './state.js';
import { initMapEditor, snapshotAllMaps, renderMapSidebar, selectEditorMap, renderMapSummary, drawMapCanvas } from './mapEditor.js';
import { initBossEditor, renderBosses } from './bossEditor.js';
import { initClassSkillEditor, renderClasses, renderAllSkills, updateClipsDropdown } from './classSkillEditor.js';
import { initBossSkillEditor, renderBossSkills } from './bossSkillEditor.js';
import { initItemEditor, renderItems } from './itemEditor.js';
import { initAccountEditor, renderAccounts } from './accountEditor.js';
import { initVisualPicker } from './visualPicker.js';
import { initSystemShopTab, renderSystemShopTab } from './systemShopTab.js';

const rngExp = document.getElementById('rngExp');
const inpExp = document.getElementById('inpExpMult');
const rngDrop = document.getElementById('rngDrop');
const inpDrop = document.getElementById('inpDropMult');

function updateServerBadge() {
  const badge = document.getElementById('srvBadge');
  const st = APP.DATA?.serverStatus;
  if (st?.ok) {
    badge.className = 'badge ok';
    badge.textContent = `KryoNet :${st.tcpPort} ONLINE (${st.online} online · ${st.maps || 71} map · ${st.bosses || 24} Boss)`;
  } else {
    badge.className = 'badge err';
    badge.textContent = 'KryoNet :7550 Offline';
  }
}

function readGlobalHeaderControls() {
  const ov = APP.DATA?.overrides || {};
  return [
    ['unlockAllSkillsMax', document.getElementById('chkMaxSkills').checked, Boolean(ov.unlockAllSkillsMax)],
    ['unlockAllMaps', document.getElementById('chkUnlockMaps').checked, Boolean(ov.unlockAllMaps)],
    ['cooldownScale', Number(document.getElementById('inpCdScale').value || 1.0), Number(ov.cooldownScale ?? 1.0)],
    ['expMultiplier', Number(inpExp.value || 1.0), Number(ov.expMultiplier ?? 1.0)],
    ['dropMultiplier', Number(inpDrop.value || 1.0), Number(ov.dropMultiplier ?? 1.0)],
  ];
}

function syncGlobalDirty(field) {
  const row = readGlobalHeaderControls().find(([k]) => k === field);
  if (!row) return;
  if (row[1] !== row[2]) APP.dirty.global.add(field);
  else APP.dirty.global.delete(field);
}

function syncHeaderInputsFromOverrides(ov) {
  if (!APP.dirty.global.has('unlockAllSkillsMax')) document.getElementById('chkMaxSkills').checked = Boolean(ov.unlockAllSkillsMax);
  if (!APP.dirty.global.has('unlockAllMaps')) document.getElementById('chkUnlockMaps').checked = Boolean(ov.unlockAllMaps);
  if (!APP.dirty.global.has('cooldownScale')) document.getElementById('inpCdScale').value = ov.cooldownScale ?? 1.0;
  if (!APP.dirty.global.has('expMultiplier')) {
    inpExp.value = ov.expMultiplier ?? 1.0;
    rngExp.value = Math.min(50, Math.max(1, Math.round(Number(inpExp.value))));
  }
  if (!APP.dirty.global.has('dropMultiplier')) {
    inpDrop.value = ov.dropMultiplier ?? 1.0;
    rngDrop.value = Math.min(20, Math.max(1, Math.round(Number(inpDrop.value))));
  }
}

function collectPendingOverridesPatch() {
  const ov = APP.DATA.overrides || {};
  const patch = {};
  const baseRevs = {};
  for (const [k, cur, orig] of readGlobalHeaderControls()) {
    if (cur !== orig) { patch[k] = cur; baseRevs[`global:${k}`] = getEntryRev(`global:${k}`); }
  }
  for (const [field, fallback] of [['classSkills', []], ['mapMobs', null], ['mapNpcs', null]]) {
    if (!APP.dirty[field].size) continue;
    patch[field] = {};
    for (const id of APP.dirty[field]) {
      patch[field][id] = ov[field]?.[id] ?? fallback;
      baseRevs[`${field}:${id}`] = getEntryRev(`${field}:${id}`);
    }
  }
  return { patch, baseRevs };
}

export async function saveOverridesNow(customMsg, explicitPatch = null, explicitBaseRevs = null) {
  if (!APP.DATA) return false;
  let patch;
  let baseRevs;
  if (explicitPatch != null) {
    patch = explicitPatch;
    baseRevs = explicitBaseRevs || {};
  } else {
    ({ patch, baseRevs } = collectPendingOverridesPatch());
    if (Object.keys(patch).length === 0) {
      showToast('Không có thay đổi mới nào cần lưu.');
      return false;
    }
  }

  const res = await apiPost('/api/overrides', { patch, baseRevs });
  if (!res.ok) return false;
  if (explicitPatch == null) clearOverridesDirty();
  applyServerOverrides(res.overrides);
  syncHeaderInputsFromOverrides(APP.DATA.overrides);
  if (res.worldSpawns) APP.DATA.worldSpawns = res.worldSpawns;
  renderMapSidebar(); renderMapSummary(); renderBosses(); drawMapCanvas();
  renderClasses(); renderSystemShopTab();
  showSyncToast(res, customMsg || `Đã lưu & đồng bộ nóng vào Server! (Online: ${res.serverReload?.reloadedOnline ?? 0})`);
  return true;
}

async function loadBootstrap() {
  const data = await apiGet('/api/bootstrap');
  if (!data || data.ok === false) return;
  APP.DATA = data;
  clearOverridesDirty();
  APP.dirty.shopDraft.clear();
  snapshotAllMaps();

  APP.mobTplMap.clear();
  APP.npcTplMap.clear();
  APP.mobIconMap.clear();
  const mobSetById = new Map((data.mobSets || []).map(s => [s.id, s]));
  for (const m of data.mobTemplates || []) {
    APP.mobTplMap.set(m.id, m);
    const normVar = m.variants.find(v => v.variantId === 0) || m.variants[m.variants.length - 1];
    const mset = normVar ? mobSetById.get(normVar.animationSetId) : null;
    const firstClip = mset?.clips ? (mset.clips.idle || mset.clips.walk || mset.clips.stand || Object.values(mset.clips)[0]) : null;
    if (firstClip?.length) APP.mobIconMap.set(m.id, firstClip[0]);
  }
  for (const n of data.npcs || []) APP.npcTplMap.set(n.id, n);

  updateServerBadge();
  syncHeaderInputsFromOverrides(data.overrides || {});

  const usedTypes = new Set((data.items || []).map(it => it.type));
  document.getElementById('fltItemType').innerHTML = '<option value="all">Tất cả Loại</option>' +
    (data.itemCategories || []).filter(c => usedTypes.has(c.id))
      .map(c => `<option value="${c.id}">#${c.id} ${escapeHtml(ITEM_TYPE_NAMES[c.id] || c.name)}</option>`).join('');

  const selSet = document.getElementById('selCharSet');
  selSet.innerHTML = (data.charSets || []).map(s => `<option value="${s.id}">Bộ Sprite #${s.id}</option>`).join('');
  selSet.onchange = () => updateClipsDropdown(Number(selSet.value));

  renderMapSidebar();
  selectEditorMap(APP.activeMapId);
  renderBosses();
  renderClasses();
  renderAllSkills();
  renderBossSkills();
  renderItems();
  renderAccounts();
  renderSystemShopTab();
}

function bindHeaderAndTabs() {
  rngExp.oninput = () => { inpExp.value = rngExp.value; syncGlobalDirty('expMultiplier'); };
  inpExp.oninput = () => { rngExp.value = Math.min(50, Math.max(1, Math.round(Number(inpExp.value) || 1))); syncGlobalDirty('expMultiplier'); };
  rngDrop.oninput = () => { inpDrop.value = rngDrop.value; syncGlobalDirty('dropMultiplier'); };
  inpDrop.oninput = () => { rngDrop.value = Math.min(20, Math.max(1, Math.round(Number(inpDrop.value) || 1))); syncGlobalDirty('dropMultiplier'); };
  document.getElementById('chkMaxSkills').onchange = () => syncGlobalDirty('unlockAllSkillsMax');
  document.getElementById('chkUnlockMaps').onchange = () => syncGlobalDirty('unlockAllMaps');
  document.getElementById('inpCdScale').oninput = () => syncGlobalDirty('cooldownScale');

  document.querySelectorAll('nav button').forEach(btn => {
    btn.addEventListener('click', () => {
      document.querySelectorAll('nav button').forEach(b => b.classList.remove('active'));
      btn.classList.add('active');
      const target = btn.dataset.tab;
      document.querySelectorAll('main > section').forEach(sec => sec.classList.toggle('hidden', sec.id !== target));
      if (target === 'tab-maps') drawMapCanvas();
      if (target === 'tab-system-shop') renderSystemShopTab();
    });
  });

  document.getElementById('btnSave').onclick = () => saveOverridesNow();
  document.getElementById('btnLaunch').onclick = async () => {
    const res = await apiPost('/api/launch-client', {});
    if (res.ok) showToast(`▶ Đã mở cửa sổ Client setup102 (PID ${res.pid})!`);
  };
}

bindHeaderAndTabs();
initMapEditor(saveOverridesNow);
initBossEditor(saveOverridesNow);
initClassSkillEditor(renderBossSkills);
initBossSkillEditor();
initItemEditor();
initAccountEditor();
initVisualPicker();
initSystemShopTab();
loadBootstrap();
