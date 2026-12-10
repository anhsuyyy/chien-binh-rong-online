import { APP, escapeHtml, showToast, showSyncToast, apiPost, applyServerOverrides } from './state.js';
import { BOSS_SKILL_ENGINE_ORDER } from './classSkillEditor.js';

const BALANCED_BOSS_DMG_DEFAULTS = {
  36: 100, 6: 0, 21: 0, 48: 0, 49: 0, 11: 110, 17: 110, 26: 110,
  2: 120, 8: 120, 14: 120, 25: 120, 5: 125, 10: 125, 15: 130, 19: 130, 23: 130, 13: 135, 20: 135,
};
const BOSS_UTILITY_IDS = new Set([6, 21, 48, 49]);

function getDefaultBossCdConfig(engineId) {
  if (engineId === 36) return { useRandomCd: false, cdSec: 0.5, minCdSec: 0.5, maxCdSec: 1.0, durationSec: 0 };
  if (engineId === 48) return { useRandomCd: true, cdSec: 120, minCdSec: 60, maxCdSec: 180, durationSec: 10 };
  if (engineId === 49) return { useRandomCd: true, cdSec: 60, minCdSec: 30, maxCdSec: 100, durationSec: 5 };
  if (engineId === 21) return { useRandomCd: true, cdSec: 60, minCdSec: 45, maxCdSec: 90, durationSec: 3.2 };
  if (engineId === 6) return { useRandomCd: true, cdSec: 30, minCdSec: 25, maxCdSec: 45, durationSec: 8 };
  return { useRandomCd: true, cdSec: 10, minCdSec: 5, maxCdSec: 10, durationSec: 0 };
}

function getEffectiveBossCdConfig(engineId, lv) {
  const def = getDefaultBossCdConfig(engineId);
  const saved = APP.DATA.overrides?.bossSkillConfigs?.[String(engineId)];
  if (saved) {
    return {
      useRandomCd: Boolean(saved.useRandomCd ?? def.useRandomCd),
      cdSec: Number(saved.cdSec ?? def.cdSec),
      minCdSec: Number(saved.minCdSec ?? def.minCdSec),
      maxCdSec: Number(saved.maxCdSec ?? def.maxCdSec),
      durationSec: Number(saved.durationSec ?? def.durationSec),
    };
  }
  const lvCdSec = lv?.cooldownMs ? Number((lv.cooldownMs / 1000).toFixed(1)) : def.cdSec;
  return { ...def, cdSec: lvCdSec > 0 ? lvCdSec : def.cdSec };
}

export function renderBossSkills() {
  const iconVer = APP.DATA.versions?.skill ?? 92;
  const skillById = new Map(APP.DATA.skills.map(s => [s.id, s]));
  const bossSkills = BOSS_SKILL_ENGINE_ORDER.map((eid, idx) => ({
    bossCode: `boss${idx + 1}`, engineId: eid, sk: skillById.get(eid),
  })).filter(x => x.sk);

  const navBoss = document.getElementById('navBossSkillsBtn');
  if (navBoss) navBoss.textContent = `👹 Kỹ Năng Boss (${bossSkills.length})`;
  const h3Boss = document.getElementById('bossSkillsHeading');
  if (h3Boss) h3Boss.textContent = `👹 Bảng ${bossSkills.length} Kỹ Năng Độc Quyền Của Boss (boss1 → boss${bossSkills.length})`;

  const q = (document.getElementById('inpBossSkillSearch')?.value || '').trim().toLowerCase();
  const box = document.getElementById('bossSkillsList');
  if (!box) return;
  box.innerHTML = '';

  for (const { bossCode, engineId, sk } of bossSkills) {
    if (q) {
      const matchCode = bossCode.includes(q);
      const matchName = sk.name.toLowerCase().includes(q);
      const matchId = String(engineId) === q || `#${engineId}` === q || `id #${engineId}` === q;
      if (!matchCode && !matchName && !matchId) continue;
    }
    const lv = sk.levels[0] || sk.maxLevel || {};
    const isMelee = engineId === 36, isUtility = BOSS_UTILITY_IDS.has(engineId);
    const cfg = getEffectiveBossCdConfig(engineId, lv);
    const hasOv = Boolean(APP.DATA.overrides?.bossSkillConfigs?.[String(engineId)] || APP.DATA.overrides?.skillOriginals?.[String(engineId)]);
    const durLabel = engineId === 48 ? 'Hiệu lực Khiên (s)' : engineId === 49 ? 'Hiệu lực Choáng (s)'
      : engineId === 21 ? 'TG Gồng Hồi (s)' : engineId === 6 ? 'Hiệu lực Kaioken (s)' : 'Hiệu lực (s)';

    const card = document.createElement('div');
    card.className = 'skill-tile boss-sk-card';
    card.dataset.eid = String(engineId);
    card.dataset.bcode = bossCode;
    card.style.flexDirection = 'column';
    card.style.gap = '8px';
    card.innerHTML = `
      <div class="flex-row" style="width:100%;flex-wrap:nowrap;">
        <div class="icon-box"><img class="bsk-img" src="/res/icon/${sk.iconId}.png?v=${iconVer}" /></div>
        <div style="flex:1;min-width:0;">
          <div class="flex-between">
            <div class="flex-row">
              <span class="tag boss">${bossCode} · ID #${engineId}</span>
              ${hasOv ? '<span class="tag override">✏️ Đang Override</span>' : ''}
            </div>
            <label class="flex-row" style="cursor:pointer;font-size:11.5px;font-weight:700;padding:2px 6px;border-radius:6px;background:#0b1220;border:1px solid var(--border);">
              <input type="checkbox" class="bsk-rand-chk" ${cfg.useRandomCd ? 'checked' : ''} />
              <span class="bsk-mode-lbl" style="color:${cfg.useRandomCd ? '#86efac' : '#fde68a'};">${cfg.useRandomCd ? '🎲 Ngẫu nhiên' : '⏱ Cố định'}</span>
            </label>
          </div>
          <input type="text" class="bsk-name" value="${escapeHtml(sk.name || '')}" style="width:100%;margin-top:5px;font-weight:700;color:#fde68a;" />
        </div>
      </div>
      <div style="background:#0f172a;border:1px solid var(--border);border-radius:8px;padding:6px 8px;width:100%;">
        <div class="bsk-rand-box grid-3" style="display:${cfg.useRandomCd ? 'grid' : 'none'};gap:6px;">
          <div><div class="meta" style="color:#86efac;">CD Min (s)</div><input type="number" class="bsk-cd-min" min="0.2" step="0.5" value="${cfg.minCdSec}" style="width:100%;" /></div>
          <div><div class="meta" style="color:#86efac;">CD Max (s)</div><input type="number" class="bsk-cd-max" min="0.2" step="0.5" value="${cfg.maxCdSec}" style="width:100%;" /></div>
          <div><div class="meta" style="color:${isUtility ? '#7dd3fc' : '#94a3b8'};">${durLabel}</div><input type="number" class="bsk-dur" min="0" step="0.5" value="${cfg.durationSec}" style="width:100%;" /></div>
        </div>
        <div class="bsk-fixed-box grid-2" style="display:${cfg.useRandomCd ? 'none' : 'grid'};gap:6px;">
          <div><div class="meta" style="color:#fde68a;">⏱ CD Cố định (s)</div><input type="number" class="bsk-cd-fixed" min="0.2" step="0.5" value="${cfg.cdSec}" style="width:100%;" /></div>
          <div><div class="meta" style="color:${isUtility ? '#7dd3fc' : '#94a3b8'};">${durLabel}</div><input type="number" class="bsk-dur-fixed" min="0" step="0.5" value="${cfg.durationSec}" style="width:100%;" /></div>
        </div>
      </div>
      <div style="display:grid;grid-template-columns:1fr 1fr 1fr auto auto;gap:6px;align-items:end;width:100%;">
        <div><div class="meta">Sát thương (%)</div><input type="number" class="bsk-dmg" min="0" max="1000" value="${lv.damagePercent ?? (BALANCED_BOSS_DMG_DEFAULTS[engineId] ?? 120)}" style="width:100%;" /></div>
        <div><div class="meta">Bán kính</div><input type="number" class="bsk-rad" min="20" value="${Math.round(lv.attackRangeX ?? (isMelee ? 74 : (engineId === 49 ? 380 : 420)))}" style="width:100%;" /></div>
        <div><div class="meta">Icon ID</div><input type="number" class="bsk-icon" min="1" value="${sk.iconId || 9565}" style="width:100%;" /></div>
        <button type="button" class="warn-btn mini-btn bsk-reset-one" style="height:30px;" title="Khôi phục gốc">↺</button>
        <button type="button" class="primary mini-btn bsk-save-one" style="padding:6px 10px;height:30px;">💾 Lưu</button>
      </div>`;

    const chk = card.querySelector('.bsk-rand-chk'), modeLbl = card.querySelector('.bsk-mode-lbl');
    const randBox = card.querySelector('.bsk-rand-box'), fixedBox = card.querySelector('.bsk-fixed-box');
    const durRand = card.querySelector('.bsk-dur'), durFixed = card.querySelector('.bsk-dur-fixed');
    durRand.oninput = () => { durFixed.value = durRand.value; };
    durFixed.oninput = () => { durRand.value = durFixed.value; };
    chk.onchange = () => {
      const on = chk.checked;
      randBox.style.display = on ? 'grid' : 'none';
      fixedBox.style.display = on ? 'none' : 'grid';
      modeLbl.textContent = on ? '🎲 Ngẫu nhiên' : '⏱ Cố định';
      modeLbl.style.color = on ? '#86efac' : '#fde68a';
    };
    card.querySelector('.bsk-icon').oninput = (e) => {
      const iid = Number(e.target.value);
      if (iid > 0) card.querySelector('.bsk-img').src = `/res/icon/${iid}.png?t=${Date.now()}`;
    };
    card.querySelector('.bsk-save-one').onclick = () => saveBossSkillCards([card]);
    card.querySelector('.bsk-reset-one').onclick = async () => {
      const res = await apiPost('/api/overrides/reset-entry', { section: 'skill', id: engineId });
      if (!res.ok) return;
      applyServerOverrides(res.overrides);
      if (res.skill) {
        const idx = APP.DATA.skills.findIndex(s => s.id === res.skill.id);
        if (idx >= 0) APP.DATA.skills[idx] = res.skill;
      }
      if (res.skillVersion && APP.DATA.versions) APP.DATA.versions.skill = res.skillVersion;
      if (res.worldSpawns) APP.DATA.worldSpawns = res.worldSpawns;
      renderBossSkills();
      const msg = res.restoredBinary
        ? `↺ Đã khôi phục bản gốc (cả version_skill v${res.skillVersion}) cho ${bossCode} (ID #${engineId})!`
        : `↺ Đã xóa tùy chỉnh ${bossCode} (ID #${engineId})!`;
      showSyncToast(res, msg);
    };
    box.appendChild(card);
  }
}

async function saveBossSkillCards(cards, customToast) {
  if (!cards?.length) return;
  const skillsPayload = cards.map(card => {
    const eid = Number(card.dataset.eid), bcode = card.dataset.bcode || '';
    const nm = card.querySelector('.bsk-name').value.trim() || `${bcode} Boss`;
    const rad = Math.max(20, Math.round(Number(card.querySelector('.bsk-rad').value) || (eid === 36 ? 74 : 420)));
    const useRandomCd = card.querySelector('.bsk-rand-chk').checked;
    const cdSec = Math.max(0.2, Number(card.querySelector('.bsk-cd-fixed').value) || (eid === 36 ? 0.5 : 10));
    const minCdSec = Math.max(0.2, Number(card.querySelector('.bsk-cd-min').value) || 5);
    const maxCdSec = Math.max(minCdSec, Number(card.querySelector('.bsk-cd-max').value) || 10);
    const durationSec = Math.max(0, Number(useRandomCd ? card.querySelector('.bsk-dur').value : card.querySelector('.bsk-dur-fixed').value) || 0);
    return {
      id: eid, name: nm, iconId: Number(card.querySelector('.bsk-icon').value) || 9565,
      description: `[${bcode}] ${useRandomCd ? `CD ${minCdSec}s–${maxCdSec}s` : `CD ${cdSec}s`}${durationSec > 0 ? ` · ${durationSec}s` : ''}`,
      bossCdConfig: { useRandomCd, cdSec, minCdSec, maxCdSec, durationSec },
      levels: [{
        level: 1, damagePercent: Math.max(0, Math.round(Number(card.querySelector('.bsk-dmg').value) || 0)),
        manaCost: 0, manaCostType: 1, cooldownMs: Math.max(200, Math.round(cdSec * 1000)),
        radiusPx: rad, attackRangeX: rad, attackRangeY: eid === 36 ? 70 : Math.round(rad * 0.7),
        reqPlayerLevel: 1, reqSkillPoints: 0,
      }],
    };
  });
  const res = await apiPost('/api/skills/save', { autoFormatDesc: true, skills: skillsPayload });
  if (!res.ok) return;
  APP.DATA.versions.skill = res.skillVersion;
  if (res.overrides) applyServerOverrides(res.overrides);
  for (const updated of (res.skills || [])) {
    const idx = APP.DATA.skills.findIndex(s => s.id === updated.id);
    if (idx >= 0) APP.DATA.skills[idx] = updated;
  }
  renderBossSkills();
  showSyncToast(res, customToast || `💾 Đã lưu ${skillsPayload.length} Kỹ Năng Boss (v${res.skillVersion})!`);
}

function readBossCardValues(card) {
  const useRandomCd = card.querySelector('.bsk-rand-chk').checked;
  return {
    name: card.querySelector('.bsk-name').value,
    useRandomCd,
    minCdSec: card.querySelector('.bsk-cd-min').value,
    maxCdSec: card.querySelector('.bsk-cd-max').value,
    cdSec: card.querySelector('.bsk-cd-fixed').value,
    durationSec: (useRandomCd ? card.querySelector('.bsk-dur') : card.querySelector('.bsk-dur-fixed')).value,
    damagePercent: card.querySelector('.bsk-dmg').value,
    rad: card.querySelector('.bsk-rad').value,
    iconId: card.querySelector('.bsk-icon').value,
  };
}

function applyBossCardValues(card, st) {
  card.querySelector('.bsk-name').value = st.name;
  const chk = card.querySelector('.bsk-rand-chk');
  chk.checked = st.useRandomCd;
  chk.dispatchEvent(new Event('change'));
  card.querySelector('.bsk-cd-min').value = st.minCdSec;
  card.querySelector('.bsk-cd-max').value = st.maxCdSec;
  card.querySelector('.bsk-cd-fixed').value = st.cdSec;
  card.querySelector('.bsk-dur').value = st.durationSec;
  card.querySelector('.bsk-dur-fixed').value = st.durationSec;
  card.querySelector('.bsk-dmg').value = st.damagePercent;
  card.querySelector('.bsk-rad').value = st.rad;
  card.querySelector('.bsk-icon').value = st.iconId;
}

export function initBossSkillEditor() {
  document.getElementById('inpBossSkillSearch').oninput = renderBossSkills;
  document.getElementById('btnApplyQuickRandRange').onclick = () => {
    const qMin = Math.max(0.5, Number(document.getElementById('inpQuickRandMin').value || 5));
    const qMax = Math.max(qMin, Number(document.getElementById('inpQuickRandMax').value || 10));
    document.getElementById('inpQuickRandMax').value = qMax;
    let count = 0;
    document.querySelectorAll('.boss-sk-card').forEach(card => {
      const eid = Number(card.dataset.eid);
      if (eid === 36 || BOSS_UTILITY_IDS.has(eid)) return;
      if (card.querySelector('.bsk-rand-chk').checked) {
        card.querySelector('.bsk-cd-min').value = qMin;
        card.querySelector('.bsk-cd-max').value = qMax;
        count++;
      }
    });
    showToast(`🎲 Đã áp ${qMin}s – ${qMax}s cho ${count} chiêu!`);
  };
  document.getElementById('btnCheckAttackRandAll').onclick = () => {
    const qMin = Math.max(0.5, Number(document.getElementById('inpQuickRandMin').value || 5));
    const qMax = Math.max(qMin, Number(document.getElementById('inpQuickRandMax').value || 10));
    document.querySelectorAll('.boss-sk-card').forEach(card => {
      const eid = Number(card.dataset.eid);
      if (eid === 36 || BOSS_UTILITY_IDS.has(eid)) return;
      const chk = card.querySelector('.bsk-rand-chk');
      chk.checked = true;
      card.querySelector('.bsk-cd-min').value = qMin;
      card.querySelector('.bsk-cd-max').value = qMax;
      chk.dispatchEvent(new Event('change'));
    });
  };
  document.getElementById('btnUncheckAllRand').onclick = () => {
    document.querySelectorAll('.boss-sk-card').forEach(card => {
      const chk = card.querySelector('.bsk-rand-chk');
      chk.checked = false;
      chk.dispatchEvent(new Event('change'));
    });
  };
  document.getElementById('btnSaveAllBossSkills').onclick = () => {
    const searchEl = document.getElementById('inpBossSkillSearch');
    const hadFilter = searchEl.value.trim() !== '';
    searchEl.value = '';
    if (hadFilter) {
      const edits = new Map();
      document.querySelectorAll('.boss-sk-card').forEach(c => edits.set(c.dataset.eid, readBossCardValues(c)));
      renderBossSkills();
      document.querySelectorAll('.boss-sk-card').forEach(c => {
        const st = edits.get(c.dataset.eid);
        if (st) applyBossCardValues(c, st);
      });
    }
    saveBossSkillCards(Array.from(document.querySelectorAll('.boss-sk-card')));
  };
  document.getElementById('btnBalanceBossSkills').onclick = () => {
    document.getElementById('inpBossSkillSearch').value = '';
    const qMin = Math.max(0.5, Number(document.getElementById('inpQuickRandMin')?.value || 5));
    const qMax = Math.max(qMin, Number(document.getElementById('inpQuickRandMax')?.value || 10));
    if (!APP.DATA.overrides.bossSkillConfigs) APP.DATA.overrides.bossSkillConfigs = {};
    for (const eid of BOSS_SKILL_ENGINE_ORDER) {
      const def = getDefaultBossCdConfig(eid);
      if (eid !== 36 && !BOSS_UTILITY_IDS.has(eid)) { def.minCdSec = qMin; def.maxCdSec = qMax; }
      APP.DATA.overrides.bossSkillConfigs[String(eid)] = def;
    }
    renderBossSkills();
    const cards = Array.from(document.querySelectorAll('.boss-sk-card'));
    for (const card of cards) card.querySelector('.bsk-dmg').value = BALANCED_BOSS_DMG_DEFAULTS[Number(card.dataset.eid)] ?? 120;
    saveBossSkillCards(cards, `⚖️ Đã đặt chuẩn cân bằng 19 Kỹ Năng Boss!`);
  };
}
