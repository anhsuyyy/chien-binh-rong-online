import { APP, escapeHtml, showToast, showSyncToast, apiPost, getCharIdleIcon } from './state.js';
import { renderBossPhaseRow, parseDropsWithRates, initPhaseEditorModal } from './bossPhaseEditor.js';
import { renderMapSidebar, drawMapCanvas } from './mapEditor.js';

const BOSS_SKILL_ENGINE_ORDER = [36, 2, 5, 6, 8, 10, 11, 13, 14, 15, 17, 19, 20, 21, 23, 25, 26, 48, 49];
let editingBossId = null;
let editingBossMobTplId = 109;

function buildMapOptionsHtml(selectedMapId) {
  return (APP.DATA.maps || []).map(m =>
    `<option value="${m.id}" ${m.id === Number(selectedMapId) ? 'selected' : ''}>#${m.id} ${escapeHtml(m.name)} (${m.pixelWidth}px)</option>`
  ).join('');
}

function renderBossSpawnLocRow(mapId, x) {
  const div = document.createElement('div');
  div.className = 'boss-loc-row';
  div.style.cssText = 'display:grid;grid-template-columns:1.6fr 0.9fr auto;gap:6px;align-items:center;background:#171f2c;padding:6px 8px;border-radius:8px;border:1px solid var(--border);';
  div.innerHTML = `
    <select class="bloc-map">${buildMapOptionsHtml(mapId)}</select>
    <input type="number" class="bloc-x" min="150" step="50" value="${Math.round(x || 3400)}" title="Tọa độ X" />
    <button type="button" class="danger mini-btn bloc-del">✕</button>`;
  div.querySelector('.bloc-del').onclick = () => {
    if (document.querySelectorAll('#edBossSpawnLocsList .boss-loc-row').length <= 1) {
      showToast('Cần giữ tối thiểu 1 địa điểm xuất hiện cho Boss!', true);
      return;
    }
    div.remove();
  };
  return div;
}

export function renderBosses() {
  const bosses = APP.DATA.worldSpawns?.bosses || [];
  const q = (document.getElementById('inpBossSearch')?.value || '').trim().toLowerCase();
  const filtered = bosses.filter(b => {
    if (!q) return true;
    const mapName = APP.DATA.maps.find(m => m.id === b.mapId)?.name || '';
    return (b.name || '').toLowerCase().includes(q)
      || (b.displayName || '').toLowerCase().includes(q)
      || (b.squadKey || '').toLowerCase().includes(q)
      || mapName.toLowerCase().includes(q)
      || String(b.mapId) === q
      || `#${b.mapId}` === q;
  });

  const grid = document.getElementById('bossesGrid');
  grid.innerHTML = filtered.map(b => {
    const mapName = APP.DATA.maps.find(m => m.id === b.mapId)?.name || `Map #${b.mapId}`;
    const charFrame = getCharIdleIcon(b.charDataId);
    const iconSrc = charFrame ? `/res/icon/${charFrame}.png` : `/res/icon/${b.avatarIconId || 112800}.png`;
    const locs = Array.isArray(b.spawnLocations) && b.spawnLocations.length ? b.spawnLocations : [{ mapId: b.mapId, x: b.x }];
    const phases = Array.isArray(b.phases) && b.phases.length ? b.phases : [{ displayName: b.displayName || b.name }];
    const isAlive = (b.hp || 0) > 0;
    const hasOverride = Boolean(b.hasOverride || APP.DATA.overrides?.bossConfigs?.[String(b.id)]);
    const locSummary = locs.length > 1
      ? `🎲 Ngẫu nhiên ${locs.length} chỗ (${locs.map(l => '#' + l.mapId).join(', ')}) · Hiện: <b>#${b.mapId} ${escapeHtml(mapName)}</b>`
      : `📍 <b>#${b.mapId} ${escapeHtml(mapName)}</b> (Khu ${b.zoneId || 0}, X=${Math.round(b.x || 0)})`;
    const traits = [];
    if (b.absorbBeamPct > 0) traits.push(`🔋 Hút chưởng +${b.absorbBeamPct}%`);
    else if (b.immuneBeam) traits.push('🛡️ Kháng chưởng');
    if (b.fixedDmgTaken > 0) traits.push(`🔒 ST cố định: ${b.fixedDmgTaken}`);
    else if (b.maxDmgPctHp > 0) traits.push(`🧱 Trần ${b.maxDmgPctHp}%HP`);
    if (b.drainHpPct > 0) traits.push(`🧛 Hút ${b.drainHpPct}%HP`);
    if (b.immuneCc) traits.push('🚫 Kháng CC');
    if (b.reflectDmgPct > 0) traits.push(`🪞 Phản ${b.reflectDmgPct}%`);
    if (b.berserkHpPct > 0) traits.push(`😡 Cuồng <${b.berserkHpPct}%`);
    if (b.burnKiPct > 0) traits.push(`🔥 Đốt ${b.burnKiPct}%KI`);
    if (b.regenIdlePct > 0) traits.push(`♻️ Hồi ${b.regenIdlePct}%`);
    return `
      <div class="skill-tile boss-card" data-bid="${b.id}" style="cursor:pointer;flex-direction:column;gap:7px;">
        <div class="flex-row" style="width:100%;flex-wrap:nowrap;">
          <div class="icon-box" style="width:52px;height:52px;display:flex;align-items:center;justify-content:center;background:#0c1017;border-radius:10px;border:1px solid var(--border);">
            <img src="${iconSrc}" style="width:46px;height:46px;object-fit:contain;" />
          </div>
          <div style="flex:1;min-width:0;">
            <div class="flex-between">
              <div style="font-weight:800;font-size:13.5px;color:#fca5a5;">👑 #${b.id} ${escapeHtml(b.displayName || b.name)} (Lv.${b.level})</div>
              <span class="tag" style="background:${isAlive ? 'rgba(34,197,94,.2)' : 'rgba(148,163,184,.18)'};color:${isAlive ? '#86efac' : '#cbd5e1'};">
                ${isAlive ? 'Đang sống' : `Chờ HS (${b.respawnRemainSec || 0}s)`}
              </span>
            </div>
            <div class="meta">Dame: <b>${(b.dame || 0).toLocaleString()}</b> · MaxHP: <b>${(b.baseMaxHp || b.maxHp || 0).toLocaleString()}</b> · HS: <b>${b.respawnMinutes || 20}p</b></div>
            <div class="meta">${locSummary}</div>
          </div>
        </div>
        <div class="flex-row">
          ${hasOverride ? '<span class="tag override">✏️ Đang Override</span>' : ''}
          ${phases.length > 1 ? `<span class="tag boss">🔥 ${phases.length} Phase: ${phases.map(p => escapeHtml(p.displayName)).join(' → ')}</span>` : ''}
          ${b.squadKey ? `<span class="tag edit">👥 Tiểu đội ${escapeHtml(b.squadKey)} #${(b.squadOrder || 0) + 1}</span>` : ''}
          ${b.summonCellJrAtHalfHp ? '<span class="tag cat-aoe">🧬 50% HP gọi 7 Xên Con</span>' : ''}
          ${traits.map(t => `<span class="tag" style="background:rgba(56,189,248,.14);color:#7dd3fc;border:1px solid rgba(56,189,248,.3);">${t}</span>`).join('')}
          <span class="tag" style="background:#111824;border:1px solid var(--border);color:var(--muted);">⚡ ${(b.allowedSkills || []).length || 19}/19 skill</span>
        </div>
        <div class="flex-row" style="width:100%;margin-top:2px;">
          <button class="primary mini-btn btn-edit-boss" style="flex:1;padding:6px 10px;">✏️ Chỉnh Sửa Full Thông Số</button>
          <button class="launch mini-btn btn-spawn-boss" style="padding:6px 10px;">⚡ Triệu Hồi</button>
        </div>
      </div>`;
  }).join('');

  grid.querySelectorAll('.boss-card').forEach(card => {
    const bid = Number(card.dataset.bid);
    card.onclick = (ev) => { if (!ev.target.closest('.btn-spawn-boss')) openBossEditor(bid); };
    card.querySelector('.btn-spawn-boss').onclick = async (ev) => { ev.stopPropagation(); await forceSpawnBossNow(bid); };
  });
}

async function forceSpawnBossNow(bossId) {
  const res = await apiPost('/api/bosses/force-spawn', { id: bossId });
  if (!res.ok) return;
  if (res.worldSpawns) APP.DATA.worldSpawns = res.worldSpawns;
  renderBosses(); renderMapSidebar(); drawMapCanvas();
  const mapName = APP.DATA.maps.find(m => m.id === res.mapId)?.name || `Map #${res.mapId}`;
  showSyncToast(res, `⚡ Đã triệu hồi ngay "${res.name}" tại ${mapName} (#${res.mapId}, Khu ${res.zoneId})!`);
}

export function openBossEditor(bossId) {
  const bosses = APP.DATA.worldSpawns?.bosses || [];
  let b = bosses.find(x => x.id === bossId);
  const isNew = !b;
  if (isNew) {
    const maxId = bosses.reduce((mx, cur) => Math.max(mx, cur.id || 0), 30);
    b = {
      id: maxId + 1, mobTemplateId: 109, displayName: `Boss Mới #${maxId + 1}`, mapId: APP.activeMapId || 8,
      x: 3400, level: 50, dame: 50000, baseMaxHp: 100000000, maxHp: 100000000, respawnMinutes: 15,
      charDataId: 134, avatarIconId: 113400, squadKey: null, squadOrder: 0, summonCellJrAtHalfHp: false,
      specialDropItems: [205, 102], specialDropRates: [0, 0], allowedSkills: [...BOSS_SKILL_ENGINE_ORDER],
      spawnLocations: [{ mapId: APP.activeMapId || 8, x: 3400 }],
      phases: [{ displayName: `Boss Mới #${maxId + 1}`, charDataId: 134, avatarIconId: 113400, mobTemplateId: 109, dame: 50000, armor: 0, maxHp: 100000000, dropItems: [205, 102], dropRates: [0, 0] }],
    };
  }
  editingBossId = b.id;
  editingBossMobTplId = Number(b.mobTemplateId || 109);
  document.getElementById('edBossHeaderTitle').textContent = isNew ? `➕ Tạo Boss Mới (#${b.id})` : `👑 Chỉnh Sửa Boss #${b.id}: ${b.displayName || b.name}`;
  document.getElementById('btnForceSpawnModal').classList.toggle('hidden', isNew);
  document.getElementById('btnDeleteBossModal').classList.toggle('hidden', isNew);
  document.getElementById('btnResetBossModal').classList.toggle('hidden', isNew);

  document.getElementById('edBossLv').value = b.level || 50;
  document.getElementById('edBossRespawn').value = b.respawnMinutes || 15;
  document.getElementById('edBossSquadKey').value = b.squadKey || '';
  document.getElementById('edBossSquadOrder').value = b.squadOrder || 0;
  document.getElementById('edBossCellJr').checked = Boolean(b.summonCellJrAtHalfHp);

  document.getElementById('edTraitImmuneBeam').checked = Boolean(b.immuneBeam);
  document.getElementById('edTraitAbsorbBeamChk').checked = (b.absorbBeamPct || 0) > 0;
  document.getElementById('edTraitAbsorbBeamPct').value = (b.absorbBeamPct || 0) > 0 ? b.absorbBeamPct : 100;
  document.getElementById('edTraitMaxPctChk').checked = (b.maxDmgPctHp || 0) > 0;
  document.getElementById('edTraitMaxPctVal').value = (b.maxDmgPctHp || 0) > 0 ? b.maxDmgPctHp : 10;
  document.getElementById('edTraitFixedDmgChk').checked = (b.fixedDmgTaken || 0) > 0;
  document.getElementById('edTraitFixedDmgVal').value = (b.fixedDmgTaken || 0) > 0 ? b.fixedDmgTaken : 1;
  document.getElementById('edTraitDrainChk').checked = (b.drainHpPct || 0) > 0;
  document.getElementById('edTraitDrainPct').value = (b.drainHpPct || 0) > 0 ? b.drainHpPct : 20;
  document.getElementById('edTraitDrainMin').value = b.drainMinSec || 10;
  document.getElementById('edTraitDrainMax').value = b.drainMaxSec || 20;
  document.getElementById('edTraitImmuneCc').checked = Boolean(b.immuneCc);
  document.getElementById('edTraitReflectChk').checked = (b.reflectDmgPct || 0) > 0;
  document.getElementById('edTraitReflectPct').value = (b.reflectDmgPct || 0) > 0 ? b.reflectDmgPct : 20;
  document.getElementById('edTraitBerserkChk').checked = (b.berserkHpPct || 0) > 0;
  document.getElementById('edTraitBerserkHp').value = (b.berserkHpPct || 0) > 0 ? b.berserkHpPct : 30;
  document.getElementById('edTraitBerserkDmg').value = b.berserkBonusDmgPct || 50;
  document.getElementById('edTraitBurnKiChk').checked = (b.burnKiPct || 0) > 0;
  document.getElementById('edTraitBurnKiPct').value = (b.burnKiPct || 0) > 0 ? b.burnKiPct : 10;
  document.getElementById('edTraitRegenIdleChk').checked = (b.regenIdlePct || 0) > 0;
  document.getElementById('edTraitRegenIdlePct').value = (b.regenIdlePct || 0) > 0 ? b.regenIdlePct : 5;
  document.getElementById('edTraitRegenIdleSec').value = b.regenIdleEverySec || 4;

  const fid = getCharIdleIcon(b.charDataId || 128) || b.avatarIconId || 112800;
  document.getElementById('edBossSpritePreview').src = `/res/icon/${fid}.png`;

  const locsBox = document.getElementById('edBossSpawnLocsList');
  locsBox.innerHTML = '';
  const locs = Array.isArray(b.spawnLocations) && b.spawnLocations.length ? b.spawnLocations : [{ mapId: b.mapId || 8, x: b.x || 3400 }];
  locs.forEach(l => locsBox.appendChild(renderBossSpawnLocRow(l.mapId, l.x)));

  const phBody = document.getElementById('edBossPhasesBody');
  phBody.innerHTML = '';
  const phs = Array.isArray(b.phases) && b.phases.length ? b.phases : [{
    displayName: b.displayName || b.name, charDataId: b.charDataId || 128, avatarIconId: b.avatarIconId || 112800,
    mobTemplateId: editingBossMobTplId, dame: b.dame || 10000, armor: b.armor || 0,
    maxHp: b.baseMaxHp || b.maxHp || 1000000, dropItems: b.specialDropItems || [205, 102], dropRates: b.specialDropRates || [],
  }];
  phs.forEach((p, idx) => phBody.appendChild(renderBossPhaseRow(idx, p, editingBossMobTplId)));

  const rawAllowed = Array.isArray(b.allowedSkills) && b.allowedSkills.length ? [...b.allowedSkills] : [...BOSS_SKILL_ENGINE_ORDER];
  if (!b.v19Migrated && rawAllowed.length === 17) rawAllowed.push(48, 49);
  const allowedSet = new Set(rawAllowed.map(Number));
  const skillById = new Map(APP.DATA.skills.map(s => [s.id, s]));
  const iconVer = APP.DATA.versions?.skill ?? 92;
  document.getElementById('edBossAllowedSkillsGrid').innerHTML = BOSS_SKILL_ENGINE_ORDER.map((eid, idx) => {
    const sk = skillById.get(eid);
    const checked = allowedSet.has(eid) || (eid === 36 && allowedSet.has(1));
    return `
      <label class="trait-card" style="justify-content:flex-start;cursor:pointer;">
        <input type="checkbox" class="ed-bsk-chk" value="${eid}" ${checked ? 'checked' : ''} />
        <img src="/res/icon/${sk?.iconId || 9565}.png?v=${iconVer}" style="width:24px;height:24px;object-fit:contain;" />
        <span><b>boss${idx + 1}</b> · ${escapeHtml((sk?.name || '').replace(/ Boss$/i, ''))}</span>
      </label>`;
  }).join('');
  document.getElementById('bossEditorModal').classList.remove('hidden');
}

export function initBossEditor(saveOverridesNow) {
  initPhaseEditorModal();
  document.getElementById('inpBossSearch').oninput = renderBosses;
  document.getElementById('btnAddNewBoss').onclick = () => openBossEditor(-1);
  const closeModal = () => { document.getElementById('bossEditorModal').classList.add('hidden'); editingBossId = null; };
  document.getElementById('btnCloseBossModal').onclick = closeModal;
  document.getElementById('btnCancelBossModal').onclick = closeModal;
  document.getElementById('btnAddBossSpawnLoc').onclick = () => document.getElementById('edBossSpawnLocsList').appendChild(renderBossSpawnLocRow(APP.activeMapId || 23, 3500));
  document.getElementById('btnPresetFideMaps').onclick = () => {
    const box = document.getElementById('edBossSpawnLocsList'); box.innerHTML = '';
    [23, 24, 25, 26, 27].forEach(mid => box.appendChild(renderBossSpawnLocRow(mid, 3600)));
  };
  document.getElementById('btnPresetVampaMaps').onclick = () => {
    const box = document.getElementById('edBossSpawnLocsList'); box.innerHTML = '';
    [60, 61, 62].forEach(mid => box.appendChild(renderBossSpawnLocRow(mid, 4100)));
  };
  document.getElementById('btnAddBossPhase').onclick = () => {
    const phBody = document.getElementById('edBossPhasesBody');
    const rows = phBody.querySelectorAll('tr');
    const last = rows[rows.length - 1];
    const baseName = (last?.querySelector('.bph-name')?.value || 'Boss').replace(/\s*Cấp\s*\d+$/i, '');
    const parsedDrops = parseDropsWithRates(last?.querySelector('.bph-drops')?.value || '205, 102');
    phBody.appendChild(renderBossPhaseRow(rows.length, {
      displayName: `${baseName} Cấp ${rows.length + 1}`,
      mobTemplateId: Number(last?.dataset?.mobtpl) || editingBossMobTplId || 109,
      charDataId: Number(last?.querySelector('.bph-char')?.value || 134),
      avatarIconId: Number(last?.querySelector('.bph-icon')?.value || 113400),
      dame: Math.round(Number(last?.querySelector('.bph-dame')?.value || 50000) * 1.25),
      armor: Math.round(Number(last?.querySelector('.bph-armor')?.value || 0)),
      maxHp: Math.round(Number(last?.querySelector('.bph-hp')?.value || 100000000) * 1.4),
      dropItems: parsedDrops.dropItems,
      dropRates: parsedDrops.dropRates,
    }, editingBossMobTplId));
  };
  document.getElementById('btnBossSkAll').onclick = () => document.querySelectorAll('.ed-bsk-chk').forEach(c => { c.checked = true; });
  document.getElementById('btnBossSkCore').onclick = () => {
    const core = new Set([36, 2, 8, 14, 17, 23]);
    document.querySelectorAll('.ed-bsk-chk').forEach(c => { c.checked = core.has(Number(c.value)); });
  };
  document.getElementById('btnResetBossTraits').onclick = () => {
    ['edTraitImmuneBeam', 'edTraitAbsorbBeamChk', 'edTraitMaxPctChk', 'edTraitFixedDmgChk', 'edTraitDrainChk',
      'edTraitImmuneCc', 'edTraitReflectChk', 'edTraitBerserkChk', 'edTraitBurnKiChk', 'edTraitRegenIdleChk']
      .forEach(id => { const el = document.getElementById(id); if (el) el.checked = false; });
  };
  document.getElementById('btnForceSpawnModal').onclick = async () => { if (editingBossId) await forceSpawnBossNow(editingBossId); };
  document.getElementById('btnDeleteBossModal').onclick = async () => {
    if (!editingBossId) return;
    if (!APP.DATA.overrides.deletedBossIds) APP.DATA.overrides.deletedBossIds = [];
    if (!APP.DATA.overrides.deletedBossIds.includes(editingBossId)) APP.DATA.overrides.deletedBossIds.push(editingBossId);
    if (APP.DATA.overrides.bossConfigs) delete APP.DATA.overrides.bossConfigs[String(editingBossId)];
    const deletedId = editingBossId;
    closeModal();
    await saveOverridesNow(`🗑 Đã xóa Boss #${deletedId} & đồng bộ nóng lên Server!`);
  };
  document.getElementById('btnResetBossModal').onclick = async () => {
    if (!editingBossId) return;
    const res = await apiPost('/api/overrides/reset-entry', { section: 'boss', id: editingBossId });
    if (!res.ok) return;
    APP.DATA.overrides = res.overrides;
    if (res.worldSpawns) APP.DATA.worldSpawns = res.worldSpawns;
    const bid = editingBossId;
    closeModal();
    renderBosses(); renderMapSidebar(); drawMapCanvas();
    showSyncToast(res, `↺ Đã khôi phục chuẩn gốc Boss #${bid}!`);
  };
  document.getElementById('btnSaveBossModal').onclick = async () => {
    if (!editingBossId) return;
    const spawnLocations = Array.from(document.querySelectorAll('#edBossSpawnLocsList .boss-loc-row')).map(r => ({
      mapId: Number(r.querySelector('.bloc-map').value) || 8,
      x: Math.max(150, Number(r.querySelector('.bloc-x').value) || 3400),
    }));
    const firstLoc = spawnLocations[0] || { mapId: 8, x: 3400 };
    const phases = Array.from(document.querySelectorAll('#edBossPhasesBody .boss-phase-row')).map((r, i) => {
      const parsed = parseDropsWithRates(r.querySelector('.bph-drops').value);
      return {
        displayName: (r.querySelector('.bph-name').value || '').trim() || `Boss Phase ${i + 1}`,
        charDataId: Number(r.querySelector('.bph-char').value) || 128,
        avatarIconId: Number(r.querySelector('.bph-icon').value) || 112800,
        mobTemplateId: Number(r.dataset.mobtpl) || editingBossMobTplId || 109,
        dame: Math.max(10, Number(r.querySelector('.bph-dame').value) || 10000),
        armor: Math.max(0, Number(r.querySelector('.bph-armor')?.value) || 0),
        maxHp: Math.max(100, Number(r.querySelector('.bph-hp').value) || 1000000),
        dropItems: parsed.dropItems,
        dropRates: parsed.dropRates,
      };
    });
    const p0 = phases[0];
    const allowedSkills = Array.from(document.querySelectorAll('.ed-bsk-chk:checked')).map(c => Number(c.value));
    if (!allowedSkills.length) allowedSkills.push(36);
    const bossCfg = {
      id: editingBossId, mobTemplateId: p0?.mobTemplateId || editingBossMobTplId || 109,
      displayName: p0?.displayName || `Boss #${editingBossId}`, mapId: firstLoc.mapId, x: firstLoc.x,
      level: Math.max(1, Number(document.getElementById('edBossLv').value) || 50),
      dame: p0 ? p0.dame : 10000, armor: p0 ? p0.armor : 0, maxHp: p0 ? p0.maxHp : 1000000,
      respawnMinutes: Math.max(1, Number(document.getElementById('edBossRespawn').value) || 15),
      charDataId: p0 ? p0.charDataId : 128, avatarIconId: p0 ? p0.avatarIconId : 112800,
      specialDropItems: p0 ? p0.dropItems : [205, 102], specialDropRates: p0 ? p0.dropRates : [0, 0],
      squadKey: (document.getElementById('edBossSquadKey').value || '').trim() || null,
      squadOrder: Math.max(0, Number(document.getElementById('edBossSquadOrder').value) || 0),
      summonCellJrAtHalfHp: document.getElementById('edBossCellJr').checked,
      immuneBeam: document.getElementById('edTraitImmuneBeam').checked,
      absorbBeamPct: document.getElementById('edTraitAbsorbBeamChk').checked ? Math.max(1, Number(document.getElementById('edTraitAbsorbBeamPct').value) || 100) : 0,
      maxDmgPctHp: document.getElementById('edTraitMaxPctChk').checked ? Math.max(0.1, Number(document.getElementById('edTraitMaxPctVal').value) || 10) : 0,
      fixedDmgTaken: document.getElementById('edTraitFixedDmgChk').checked ? Math.max(1, Math.round(Number(document.getElementById('edTraitFixedDmgVal').value) || 1)) : 0,
      drainHpPct: document.getElementById('edTraitDrainChk').checked ? Math.max(1, Math.min(95, Math.round(Number(document.getElementById('edTraitDrainPct').value) || 20))) : 0,
      drainMinSec: Math.max(2, Math.round(Number(document.getElementById('edTraitDrainMin').value) || 10)),
      drainMaxSec: Math.max(2, Math.round(Number(document.getElementById('edTraitDrainMax').value) || 20)),
      immuneCc: document.getElementById('edTraitImmuneCc').checked,
      reflectDmgPct: document.getElementById('edTraitReflectChk').checked ? Math.max(1, Math.round(Number(document.getElementById('edTraitReflectPct').value) || 20)) : 0,
      berserkHpPct: document.getElementById('edTraitBerserkChk').checked ? Math.max(5, Math.min(95, Math.round(Number(document.getElementById('edTraitBerserkHp').value) || 30))) : 0,
      berserkBonusDmgPct: Math.max(5, Math.round(Number(document.getElementById('edTraitBerserkDmg').value) || 50)),
      burnKiPct: document.getElementById('edTraitBurnKiChk').checked ? Math.max(1, Math.min(100, Math.round(Number(document.getElementById('edTraitBurnKiPct').value) || 10))) : 0,
      regenIdlePct: document.getElementById('edTraitRegenIdleChk').checked ? Math.max(1, Math.min(100, Math.round(Number(document.getElementById('edTraitRegenIdlePct').value) || 5))) : 0,
      regenIdleEverySec: Math.max(1, Math.round(Number(document.getElementById('edTraitRegenIdleSec').value) || 4)),
      v19Migrated: true, allowedSkills, spawnLocations, phases,
    };
    if (!APP.DATA.overrides.bossConfigs) APP.DATA.overrides.bossConfigs = {};
    APP.DATA.overrides.bossConfigs[String(editingBossId)] = bossCfg;
    if (Array.isArray(APP.DATA.overrides.deletedBossIds)) {
      APP.DATA.overrides.deletedBossIds = APP.DATA.overrides.deletedBossIds.filter(id => id !== editingBossId);
    }
    closeModal();
    await saveOverridesNow(`💾 Đã lưu Boss "${bossCfg.displayName}" (${phases.length} Phase · ${spawnLocations.length} vị trí)!`);
  };
}
