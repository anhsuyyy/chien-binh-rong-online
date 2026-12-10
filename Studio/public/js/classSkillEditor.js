import { APP, escapeHtml, showToast } from './state.js';
import { openSkillEditorModal, initSkillModalEditor } from './skillModalEditor.js';

export const PLAYER_SKILL_ENGINE_ORDER = [
  1, 38, 39, 40, 44,
  33, 34, 35,
  41, 42, 43, 45, 46, 47,
  3, 7, 9, 12, 16, 18, 22,
  28, 29, 30, 31, 32, 37,
];
export const DEPRECATED_PLAYER_SKILL_SET = new Set([4, 24, 27]);
export const PLAYER_MELEE_IDS = new Set([1, 38, 39]);
export const BOSS_SKILL_ENGINE_ORDER = [36, 2, 5, 6, 8, 10, 11, 13, 14, 15, 17, 19, 20, 21, 23, 25, 26, 48, 49];
export const BOSS_ENGINE_SET = new Set(BOSS_SKILL_ENGINE_ORDER);
export const PLAYER_DISPLAY_NUM = new Map(PLAYER_SKILL_ENGINE_ORDER.map((eid, i) => [eid, i + 1]));
export const BOSS_DISPLAY_CODE = new Map(BOSS_SKILL_ENGINE_ORDER.map((eid, i) => [eid, `boss${i + 1}`]));

const PLANET_BY_CLASS = {
  1: '🪐 Xayda (Núi Savah)', 2: '🪐 Xayda (Núi Savah)',
  3: '🟢 Namek (Núi Moori)', 4: '🌍 Trái Đất (Núi Paozu)', 5: '🌍 Trái Đất (Núi Paozu)',
};

const PLAYER_SKILL_META = {
  1: { cat: 'target', catLabel: '🎯 Chọn Mục Tiêu (Đấm Trái Đất)', hasRadius: true, defRad: () => 120 },
  38: { cat: 'target', catLabel: '🎯 Chọn Mục Tiêu (Đấm Namếc)', hasRadius: true, defRad: () => 115 },
  39: { cat: 'target', catLabel: '🎯 Chọn Mục Tiêu (Đấm Xayda)', hasRadius: true, defRad: () => 125 },
  40: { cat: 'target', catLabel: '🎯 Chọn Mục Tiêu (Kaioken)', hasRadius: true, defRad: () => 120 },
  44: { cat: 'target', catLabel: '🎯 Chọn Mục Tiêu (Liên Hoàn)', hasRadius: true, defRad: () => 120 },
  41: { cat: 'target', catLabel: '🎯 Chọn Mục Tiêu (DCTT)', hasRadius: true, defRad: () => 450, durLabel: 'TG Choáng (s)', defDur: lv => Number(((lv + 1) * 0.5).toFixed(1)) },
  42: { cat: 'target', catLabel: '🎯 Chọn Mục Tiêu (Thôi Miên)', hasRadius: true, defRad: () => 340, durLabel: 'TG Ru Ngủ (s)', defDur: lv => lv + 4, effLabel: '+% Đòn Đánh Thức', defEff: lv => 40 + lv * 10 },
  45: { cat: 'target', catLabel: '🎯 Chọn Mục Tiêu (Sôcôla)', hasRadius: true, defRad: () => 400, durLabel: 'TG Sôcôla (s)', defDur: lv => 13 + lv * 2, effLabel: '+% ST Nhận', defEff: lv => 5 + lv * 5 },
  47: { cat: 'target', catLabel: '🎯 Chọn Mục Tiêu (Trói)', hasRadius: true, defRad: () => 260, durLabel: 'TG Trói (s)', defDur: lv => lv * 5 },
  43: { cat: 'buff', catLabel: '🛡️ Buff Bản Thân (Đẻ Trứng)', hasRadius: false, durLabel: 'TG MobMe (s)', defDur: lv => 110 + lv * 10, effLabel: '+% SĐ Phụ Trợ', defEff: lv => 45 + lv * 5 },
  46: { cat: 'aoe', catLabel: '💥 Diện Rộng (Huýt Sáo +HP)', hasRadius: true, defRad: () => 450, durLabel: 'TG Duy Trì (s)', defDur: () => 30, effLabel: '+% HP Tối Đa', defEff: lv => (lv + 3) * 10 },
  33: { cat: 'target', catLabel: '🎯 Chưởng Tầm Cố Định (TĐ)', hasRadius: true, fixedRad: true, defRad: () => 400 },
  34: { cat: 'target', catLabel: '🎯 Chưởng Tầm Cố Định (Namếc)', hasRadius: true, fixedRad: true, defRad: () => 400 },
  35: { cat: 'target', catLabel: '🎯 Chưởng Tầm Cố Định (Xayda)', hasRadius: true, fixedRad: true, defRad: () => 400 },
  9: { cat: 'target', catLabel: '🎯 Chọn Mục Tiêu (Nổ Lan)', hasRadius: true, defRad: lv => (lv + 2) * 100 },
  18: { cat: 'target', catLabel: '🎯 Chọn Mục Tiêu / Hồi Phục', hasRadius: true, defRad: () => 360, effLabel: '% Hồi HP & KI', defEff: lv => 45 + lv * 5 },
  22: { cat: 'target', catLabel: '🎯 Xuyên Giáp Theo KI', hasRadius: true, fixedRad: true, scaleByKi: true, defRad: () => 440 },
  7: { cat: 'buff', catLabel: '🛡️ Buff Bản Thân (Hóa Khỉ)', hasRadius: false, durLabel: 'TG Hóa Khỉ (s)', defDur: lv => (lv + 5) * 10, effLabel: '+% HP Tối Đa', defEff: lv => (lv + 3) * 10 },
  16: { cat: 'buff', catLabel: '🛡️ Buff Bản Thân (Khiên)', hasRadius: false, durLabel: 'TG Khiên (s)', defDur: lv => 25 + lv },
  37: { cat: 'buff', catLabel: '🛡️ Buff Bản Thân (TTNL)', hasRadius: false, durLabel: 'TG Gồng (s)', defDur: () => 10, effLabel: '% Hồi HP&KI/s', defEff: lv => 3 + lv },
  28: { cat: 'buff', catLabel: '🛡️ Buff Biến Hình SSJ', hasRadius: false, effLabel: '+% Sức Đánh', defEff: lv => [10, 14, 18, 22, 26, 30][Math.min(5, lv - 1)] },
  29: { cat: 'buff', catLabel: '🛡️ Buff Biến Hình SSJ', hasRadius: false, effLabel: '+% Sức Đánh', defEff: lv => [10, 14, 18, 22, 26, 30][Math.min(5, lv - 1)] },
  30: { cat: 'buff', catLabel: '🛡️ Buff Biến Hình SSJ', hasRadius: false, effLabel: '+% Sức Đánh', defEff: lv => [10, 14, 18, 22, 26, 30][Math.min(5, lv - 1)] },
  31: { cat: 'buff', catLabel: '🛡️ Buff Biến Hình SSJ', hasRadius: false, effLabel: '+% Sức Đánh', defEff: lv => [10, 14, 18, 22, 26, 30][Math.min(5, lv - 1)] },
  32: { cat: 'buff', catLabel: '🛡️ Buff Biến Hình (Namek)', hasRadius: false, effLabel: '+% Sức Đánh', defEff: lv => [10, 14, 18, 22, 26, 30][Math.min(5, lv - 1)] },
  3: { cat: 'aoe', catLabel: '💥 Diện Rộng (TDHS)', hasRadius: true, defRad: lv => 260 + lv * 40, durLabel: 'Choáng (s)', defDur: lv => lv + 2 },
  12: { cat: 'aoe', catLabel: '💥 Diện Rộng (Bom HP)', hasRadius: true, scaleByHp: true, defRad: lv => [200, 300, 400, 500, 600, 700, 900][Math.min(6, lv - 1)], effLabel: '% MaxHP Nổ', defEff: lv => 95 + lv * 5 },
};

let activeSkillCatFilter = 'all';
let animTimer = null;
let animFrameIdx = 0;

function getPlayerDisplayLabel(eid) { return `ID #${eid}`; }
function getPlayerOrderBadge(eid) { const n = PLAYER_DISPLAY_NUM.get(eid); return n ? `STT ${n}` : ''; }
function setActiveClassSkills(next) {
  APP.DATA.overrides.classSkills[String(APP.activeClassId)] = next;
  APP.dirty.classSkills.add(String(APP.activeClassId));
  renderClasses();
}

const skillModalHelpers = {
  getSkillMeta: (sid) => PLAYER_SKILL_META[sid] || { cat: 'target', catLabel: '🎯 Chọn Mục Tiêu', hasRadius: true, defRad: () => 360 },
  getSavedSkillExtra: (sid, lvNum) => APP.DATA.overrides?.skillExtras?.[String(sid)]?.[String(lvNum)] || {},
  getDisplayLabel: (eid) => BOSS_DISPLAY_CODE.get(eid) || getPlayerDisplayLabel(eid),
  getOrderBadge: (eid) => (BOSS_DISPLAY_CODE.has(eid) ? '' : getPlayerOrderBadge(eid)),
};

export function openSkillEditor(skillId) {
  openSkillEditorModal(skillId, skillModalHelpers);
}

export function updateClipsDropdown(setId) {
  const set = (APP.DATA?.charSets || []).find(s => s.id === setId);
  const selClip = document.getElementById('selClip');
  if (!set || !selClip) return;
  const keys = Object.keys(set.clips);
  const prev = selClip.value;
  selClip.innerHTML = keys.map(k => `<option value="${escapeHtml(k)}">${escapeHtml(k)} (${set.clips[k].length}f)</option>`).join('');
  selClip.value = keys.includes(prev) ? prev : (keys.includes('idle') ? 'idle' : keys[0]);
  animFrameIdx = 0;
}

export function renderClasses() {
  const box = document.getElementById('classList');
  box.innerHTML = '';
  for (const cls of APP.DATA.classes) {
    const btn = document.createElement('button');
    btn.className = 'class-btn' + (cls.id === APP.activeClassId ? ' active' : '');
    const cleanCls = (APP.DATA.overrides.classSkills[String(cls.id)] || [])
      .filter(sid => !BOSS_ENGINE_SET.has(sid) && !DEPRECATED_PLAYER_SKILL_SET.has(sid));
    APP.DATA.overrides.classSkills[String(cls.id)] = cleanCls;
    btn.innerHTML = `
      <div class="flex-row" style="flex-wrap:nowrap;">
        <img src="/res/icon/${cls.avatarIcon}.png" alt="${escapeHtml(cls.name)}" />
        <div>
          <div style="font-weight:700;font-size:13.5px;">Class #${cls.id}: ${escapeHtml(cls.name)}</div>
          <div class="meta">${PLANET_BY_CLASS[cls.id] || '🌍 Trái Đất'} · ${cleanCls.length} kỹ năng</div>
        </div>
      </div>`;
    btn.onclick = () => {
      APP.activeClassId = cls.id;
      document.getElementById('selCharSet').value = String(cls.baseModelId);
      updateClipsDropdown(cls.baseModelId);
      renderClasses();
    };
    box.appendChild(btn);
  }
  const curCls = APP.DATA.classes.find(c => c.id === APP.activeClassId) || APP.DATA.classes[0];
  if (curCls && !document.getElementById('selClip').options.length) {
    document.getElementById('selCharSet').value = String(curCls.baseModelId);
    updateClipsDropdown(curCls.baseModelId);
  }
  document.getElementById('clsSkillTitle').textContent = `Thứ Tự Chiêu Thức Hệ ${PLANET_BY_CLASS[curCls.id] || ''} — ${curCls.name} (Class #${curCls.id})`;

  const skillById = new Map(APP.DATA.skills.map(s => [s.id, s]));
  const orderedIds = (APP.DATA.overrides.classSkills[String(APP.activeClassId)] || [])
    .filter(sid => !BOSS_ENGINE_SET.has(sid) && !DEPRECATED_PLAYER_SKILL_SET.has(sid));
  const iconVer = APP.DATA.versions?.skill ?? 92;

  const orderBox = document.getElementById('classSkillOrderList');
  orderBox.innerHTML = '';
  let dragSrcIdx = null;
  orderedIds.forEach((sid, idx) => {
    const sk = skillById.get(sid);
    if (!sk || BOSS_ENGINE_SET.has(sk.id)) return;
    const row = document.createElement('div');
    row.className = 'order-row';
    row.draggable = true;
    const canDel = !PLAYER_MELEE_IDS.has(sk.id) || orderedIds.filter(x => PLAYER_MELEE_IDS.has(x)).length > 1;
    const orderBadge = getPlayerOrderBadge(sk.id);
    row.innerHTML = `
      <span class="order-rank">${idx + 1}</span>
      <div class="icon-box"><img src="/res/icon/${sk.iconId}.png?v=${iconVer}" /></div>
      <div style="flex:1;">
        <div style="font-weight:700;font-size:13px;">${getPlayerDisplayLabel(sk.id)} ${escapeHtml(sk.name)}${orderBadge ? ` <span class="meta">(${orderBadge})</span>` : ''}</div>
        <div class="meta">Dame cuối: ${sk.maxLevel?.damagePercent || 0}% · MP: ${sk.maxLevel?.manaCost || 0} · CD: ${sk.maxLevel?.cooldownMs || 0}ms</div>
      </div>
      <div class="flex-row">
        <button class="mini-btn" data-act="up" ${idx === 0 ? 'disabled' : ''}>⬆</button>
        <button class="mini-btn" data-act="down" ${idx === orderedIds.length - 1 ? 'disabled' : ''}>⬇</button>
        <button class="mini-btn" data-act="edit">✏️</button>
        ${canDel ? '<button class="mini-btn danger" data-act="del">✕</button>' : ''}
      </div>`;
    row.ondragstart = (ev) => { dragSrcIdx = idx; ev.dataTransfer.effectAllowed = 'move'; };
    row.ondragover = (ev) => { ev.preventDefault(); row.classList.add('drag-over'); };
    row.ondragleave = () => row.classList.remove('drag-over');
    row.ondrop = (ev) => {
      ev.preventDefault(); row.classList.remove('drag-over');
      if (dragSrcIdx === null || dragSrcIdx === idx) return;
      const next = [...orderedIds];
      const [moved] = next.splice(dragSrcIdx, 1);
      next.splice(idx, 0, moved);
      setActiveClassSkills(next);
    };
    row.querySelector('[data-act="up"]').onclick = (ev) => {
      ev.stopPropagation(); if (idx <= 0) return;
      const next = [...orderedIds];
      [next[idx - 1], next[idx]] = [next[idx], next[idx - 1]];
      setActiveClassSkills(next);
    };
    row.querySelector('[data-act="down"]').onclick = (ev) => {
      ev.stopPropagation(); if (idx >= orderedIds.length - 1) return;
      const next = [...orderedIds];
      [next[idx], next[idx + 1]] = [next[idx + 1], next[idx]];
      setActiveClassSkills(next);
    };
    row.querySelector('[data-act="edit"]').onclick = (ev) => { ev.stopPropagation(); openSkillEditor(sk.id); };
    const delBtn = row.querySelector('[data-act="del"]');
    if (delBtn) delBtn.onclick = (ev) => { ev.stopPropagation(); setActiveClassSkills(orderedIds.filter(x => x !== sk.id)); };
    orderBox.appendChild(row);
  });

  const picker = document.getElementById('classSkillPicker');
  picker.innerHTML = '';
  const assigned = new Set(orderedIds);
  for (const eid of PLAYER_SKILL_ENGINE_ORDER) {
    const sk = skillById.get(eid);
    if (!sk) continue;
    const checked = assigned.has(sk.id);
    const div = document.createElement('div');
    div.className = 'skill-tile' + (checked ? ' checked' : '');
    div.style.cursor = 'pointer';
    div.innerHTML = `
      <div class="icon-box"><img src="/res/icon/${sk.iconId}.png?v=${iconVer}" /></div>
      <div style="flex:1">
        <div style="font-weight:700;font-size:13px;"><input type="checkbox" ${checked ? 'checked' : ''} style="margin-right:5px;" />${getPlayerDisplayLabel(sk.id)} ${escapeHtml(sk.name)}</div>
        <div class="meta">Cấp ${sk.levels.length} · Dame: ${sk.maxLevel?.damagePercent || 0}% · CD: ${sk.maxLevel?.cooldownMs || 0}ms</div>
      </div>`;
    div.onclick = () => {
      let next = [...orderedIds];
      if (assigned.has(sk.id)) {
        if (!PLAYER_MELEE_IDS.has(sk.id) || orderedIds.filter(x => PLAYER_MELEE_IDS.has(x)).length > 1) {
          next = next.filter(x => x !== sk.id);
        } else {
          showToast('Cần giữ tối thiểu 1 chiêu đấm cơ bản cho nhân vật!', true); return;
        }
      } else {
        next.push(sk.id);
      }
      setActiveClassSkills(next);
    };
    picker.appendChild(div);
  }
}

export function renderAllSkills() {
  const iconVer = APP.DATA.versions?.skill ?? 92;
  const skillById = new Map(APP.DATA.skills.map(s => [s.id, s]));
  const playerSkills = PLAYER_SKILL_ENGINE_ORDER.map(eid => skillById.get(eid)).filter(Boolean);
  const navBtn = document.getElementById('navSkillsBtn');
  if (navBtn) navBtn.textContent = `⚡ Kỹ Năng Nhân Vật (${playerSkills.length})`;
  const allBtn = document.querySelector('#skillCategoryBar [data-skcat="all"]');
  if (allBtn) allBtn.textContent = `Tất cả (${playerSkills.length})`;
  const h3 = document.getElementById('skillsTabHeading');
  if (h3) h3.textContent = `⚡ Bảng ${playerSkills.length} Kỹ Năng Nhân Vật (Theo ID Game · v${iconVer})`;

  const q = (document.getElementById('inpSkillSearch')?.value || '').trim().toLowerCase();
  const box = document.getElementById('allSkillsList');
  box.innerHTML = '';

  playerSkills.forEach((sk, idx) => {
    const dispNum = idx + 1;
    const meta = skillModalHelpers.getSkillMeta(sk.id);
    if (activeSkillCatFilter !== 'all' && meta.cat !== activeSkillCatFilter) return;
    if (q) {
      const matchName = sk.name.toLowerCase().includes(q);
      const matchGameId = String(sk.id) === q || `#${sk.id}` === q || `id #${sk.id}` === q;
      const matchStt = `stt ${dispNum}` === q || String(dispNum) === q || `#${dispNum}` === q;
      if (!matchName && !matchGameId && !matchStt) return;
    }

    const lv1 = sk.levels[0] || {}, lvMax = sk.maxLevel || lv1;
    const ex1 = skillModalHelpers.getSavedSkillExtra(sk.id, 1), exMax = skillModalHelpers.getSavedSkillExtra(sk.id, sk.levels.length);
    const hasOv = Boolean(APP.DATA.overrides?.skillExtras?.[String(sk.id)] || APP.DATA.overrides?.skillCooldownMs?.[String(sk.id)] || APP.DATA.overrides?.skillOriginals?.[String(sk.id)]);
    const rad1 = Math.round(ex1.radiusPx ?? (lv1.attackRangeX > 0 ? lv1.attackRangeX : (meta.hasRadius ? meta.defRad(1) : 0)));
    const radMax = Math.round(exMax.radiusPx ?? (lvMax.attackRangeX > 0 ? lvMax.attackRangeX : (meta.hasRadius ? meta.defRad(sk.levels.length) : 0)));
    const dur1 = ex1.durationSec ?? (meta.defDur ? meta.defDur(1) : 0), durMax = exMax.durationSec ?? (meta.defDur ? meta.defDur(sk.levels.length) : 0);
    const eff1 = ex1.effectPercent ?? (meta.defEff ? meta.defEff(1) : 0), effMax = exMax.effectPercent ?? (meta.defEff ? meta.defEff(sk.levels.length) : 0);

    const catCls = meta.cat === 'buff' ? 'cat-buff' : (meta.cat === 'aoe' ? 'cat-aoe' : 'cat-target');
    const mpStr = lv1.manaCostType === 3 ? '100% KI'
      : (lv1.manaCostType === 2 ? `${lv1.manaCost || 0}% → ${lvMax.manaCost || 0}% KI` : `${lv1.manaCost || 0} → ${lvMax.manaCost || 0} KI`);
    const dmgLine = meta.scaleByKi
      ? `<div class="meta">Theo KI (Xuyên giáp): <b style="color:#67e8f9;">${lv1.damagePercent || 0}% → ${lvMax.damagePercent || 0}% KI</b> · KI: <b>${mpStr}</b></div>`
      : (!meta.scaleByHp && (lvMax.damagePercent || 0) > 0
        ? `<div class="meta">Dame: <b>${lv1.damagePercent || 0}% → ${lvMax.damagePercent || 0}%</b> · KI: <b>${mpStr}</b></div>`
        : `<div class="meta">Tiêu hao: <b>${mpStr}</b></div>`);

    const div = document.createElement('div');
    div.className = 'skill-tile';
    div.innerHTML = `
      <div class="icon-box"><img src="/res/icon/${sk.iconId}.png?v=${iconVer}" /></div>
      <div style="flex:1">
        <div class="flex-between">
          <div style="font-weight:700;font-size:13.5px;color:var(--accent);">ID #${sk.id} · ${escapeHtml(sk.name)} <span class="meta" style="font-weight:500;">(STT ${dispNum})</span></div>
          <span class="tag ${catCls}">${meta.cat === 'buff' ? '🛡️ Buff' : (meta.cat === 'aoe' ? '💥 Diện Rộng' : '🎯 Mục Tiêu')}</span>
        </div>
        <div class="meta">Cấp: <b>${sk.levels.length}</b> · CD: <b>${(lv1.cooldownMs || 0) / 1000}s → ${(lvMax.cooldownMs || 0) / 1000}s</b> ${hasOv ? '<span class="tag override">✏️ Đang Override</span>' : ''}</div>
        ${dmgLine}
        ${meta.durLabel ? `<div class="meta" style="color:#fde68a;">⏱ ${meta.durLabel}: <b>${dur1}s → ${durMax}s</b></div>` : ''}
        ${meta.effLabel ? `<div class="meta" style="color:#fde68a;">✨ ${meta.effLabel}: <b>${eff1}% → ${effMax}%</b></div>` : ''}
        <div class="meta">${meta.hasRadius ? (meta.fixedRad ? `📏 Tầm bắn: <b>${rad1}px</b>` : `📏 Bán kính: <b>${rad1}px → ${radMax}px</b>`) : '📏 Phạm vi: <b>Bản thân</b>'}</div>
        <button class="primary mini-btn" style="width:100%;padding:6px 10px;margin-top:8px;">✏️ Chỉnh sửa thông số</button>
      </div>`;
    div.querySelector('button').onclick = () => openSkillEditor(sk.id);
    box.appendChild(div);
  });
}

export function initClassSkillEditor(onBossSkillsReRender) {
  if (!animTimer) {
    animTimer = setInterval(() => {
      const sec = document.getElementById('tab-classes');
      if (!APP.DATA || !sec || sec.classList.contains('hidden')) return;
      const set = APP.DATA.charSets.find(s => s.id === Number(document.getElementById('selCharSet').value));
      const frames = set?.clips?.[document.getElementById('selClip').value];
      if (frames && frames.length) {
        document.getElementById('charAnimImg').src = `/res/icon/${frames[animFrameIdx % frames.length]}.png`;
        animFrameIdx++;
      }
    }, 140);
  }
  document.getElementById('inpSkillSearch').oninput = renderAllSkills;
  document.querySelectorAll('#skillCategoryBar .flt-pill').forEach(btn => {
    btn.onclick = () => {
      document.querySelectorAll('#skillCategoryBar .flt-pill').forEach(b => b.classList.remove('active'));
      btn.classList.add('active');
      activeSkillCatFilter = btn.dataset.skcat || 'all';
      renderAllSkills();
    };
  });
  document.getElementById('btnSyncPlanetOrder').onclick = () => {
    if (!APP.DATA) return;
    const srcOrder = [...(APP.DATA.overrides.classSkills[String(APP.activeClassId)] || [])];
    if (APP.activeClassId === 1 || APP.activeClassId === 2) {
      const peer = APP.activeClassId === 1 ? 2 : 1;
      APP.DATA.overrides.classSkills[String(peer)] = srcOrder.map(id => (id === 28 ? 29 : (id === 29 ? 28 : id)));
      APP.dirty.classSkills.add(String(peer));
      showToast('Đã đồng bộ thứ tự skill Goku & Vegeta! Bấm Lưu & Đồng Bộ Nóng.');
    } else if (APP.activeClassId === 4 || APP.activeClassId === 5) {
      const peer = APP.activeClassId === 4 ? 5 : 4;
      APP.DATA.overrides.classSkills[String(peer)] = srcOrder.map(id => (id === 30 ? 31 : (id === 31 ? 30 : id)));
      APP.dirty.classSkills.add(String(peer));
      showToast('Đã đồng bộ thứ tự skill Gohan & Trunks! Bấm Lưu & Đồng Bộ Nóng.');
    } else {
      showToast('Hệ Namek chỉ có Piccolo (Class #3)!');
    }
    renderClasses();
  };
  initSkillModalEditor(() => {
    renderClasses();
    renderAllSkills();
    if (onBossSkillsReRender) onBossSkillsReRender();
  });
}
