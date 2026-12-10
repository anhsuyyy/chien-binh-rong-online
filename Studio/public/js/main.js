import { APP, ITEM_TYPE_NAMES, escapeHtml, showToast, showSyncToast, apiGet, apiPost } from './state.js';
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

export async function saveOverridesNow(customMsg) {
  if (!APP.DATA) return;
  APP.DATA.overrides.unlockAllSkillsMax = document.getElementById('chkMaxSkills').checked;
  APP.DATA.overrides.unlockAllMaps = document.getElementById('chkUnlockMaps').checked;
  APP.DATA.overrides.cooldownScale = Number(document.getElementById('inpCdScale').value || 1.0);
  APP.DATA.overrides.expMultiplier = Number(inpExp.value || 1.0);
  APP.DATA.overrides.dropMultiplier = Number(inpDrop.value || 1.0);

  const res = await apiPost('/api/overrides', APP.DATA.overrides);
  if (!res.ok) return;
  APP.DATA.overrides = res.overrides;
  if (res.worldSpawns) APP.DATA.worldSpawns = res.worldSpawns;
  renderMapSidebar();
  renderMapSummary();
  renderBosses();
  drawMapCanvas();
  showSyncToast(res, customMsg || `Đã lưu & đồng bộ nóng vào Server! (Online: ${res.serverReload?.reloadedOnline ?? 0})`);
}

async function loadBootstrap() {
  const data = await apiGet('/api/bootstrap');
  if (!data || data.ok === false) return;
  APP.DATA = data;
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
  document.getElementById('chkMaxSkills').checked = Boolean(data.overrides.unlockAllSkillsMax);
  document.getElementById('chkUnlockMaps').checked = Boolean(data.overrides.unlockAllMaps);
  document.getElementById('inpCdScale').value = data.overrides.cooldownScale ?? 1.0;
  inpExp.value = data.overrides.expMultiplier ?? 1.0;
  rngExp.value = Math.min(50, Math.max(1, Math.round(Number(inpExp.value))));
  inpDrop.value = data.overrides.dropMultiplier ?? 1.0;
  rngDrop.value = Math.min(20, Math.max(1, Math.round(Number(inpDrop.value))));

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
  rngExp.oninput = () => { inpExp.value = rngExp.value; };
  inpExp.oninput = () => { rngExp.value = Math.min(50, Math.max(1, Math.round(Number(inpExp.value) || 1))); };
  rngDrop.oninput = () => { inpDrop.value = rngDrop.value; };
  inpDrop.oninput = () => { rngDrop.value = Math.min(20, Math.max(1, Math.round(Number(inpDrop.value) || 1))); };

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
