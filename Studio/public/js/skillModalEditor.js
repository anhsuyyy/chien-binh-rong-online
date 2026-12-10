import { APP, showToast, showSyncToast, apiPost, applyServerOverrides } from './state.js';

let editingSkillId = null;

export function openSkillEditorModal(skillId, helpers) {
  const sk = APP.DATA.skills.find(s => s.id === skillId);
  if (!sk) return;
  editingSkillId = sk.id;
  const { getSkillMeta, getSavedSkillExtra, getDisplayLabel, getOrderBadge } = helpers;
  const iconVer = APP.DATA.versions?.skill ?? 92;
  const meta = getSkillMeta(sk.id);
  const orderBadge = getOrderBadge ? getOrderBadge(sk.id) : '';

  document.getElementById('edSkHeaderTitle').textContent =
    `Chỉnh Sửa Kỹ Năng ${getDisplayLabel(sk.id)}: ${sk.name}${orderBadge ? ` (${orderBadge})` : ''}`;
  const badge = document.getElementById('edSkCategoryBadge');
  badge.className = 'tag ' + (meta.cat === 'buff' ? 'cat-buff' : (meta.cat === 'aoe' ? 'cat-aoe' : 'cat-target'));
  badge.textContent = meta.catLabel;

  document.getElementById('edSkName').value = sk.name || '';
  document.getElementById('edSkIconId').value = sk.iconId || '';
  document.getElementById('edSkDesc').value = sk.description || '';
  document.getElementById('edSkIconPreview').src = `/res/icon/${sk.iconId}.png?v=${iconVer}`;
  document.getElementById('edSkAutoDesc').checked = true;
  document.getElementById('edSkRadiusPresetBox').classList.toggle('hidden', !meta.hasRadius);

  const showDur = Boolean(meta.durLabel), showEff = Boolean(meta.effLabel), showRad = Boolean(meta.hasRadius);
  document.getElementById('edSkLevelsHead').innerHTML = `
    <tr>
      <th style="width:54px;">Cấp</th>
      <th ${meta.scaleByKi ? 'style="color:#67e8f9;"' : ''}>${meta.scaleByKi ? '% KI (Xuyên)' : 'Dame (%)'}</th>
      ${showEff ? `<th style="color:#fde68a;">${meta.effLabel}</th>` : ''}
      ${showDur ? `<th style="color:#86efac;">${meta.durLabel}</th>` : ''}
      <th>KI tiêu hao</th><th style="width:120px;">Loại KI</th><th>Hồi chiêu (ms)</th>
      ${showRad ? `<th style="color:#7dd3fc;">${meta.fixedRad ? 'Tầm bắn (px)' : 'Bán kính (px)'}</th>` : '<th>Phạm vi</th>'}
      <th>Cấp YC</th><th>Điểm KN</th>
    </tr>`;
  document.getElementById('edSkLevelsBody').innerHTML = sk.levels.map((lv, idx) => {
    const lvNum = lv.level || (idx + 1);
    const ex = getSavedSkillExtra(sk.id, lvNum);
    const radVal = Math.round(ex.radiusPx ?? (lv.attackRangeX > 0 ? lv.attackRangeX : (meta.defRad ? meta.defRad(lvNum) : 0)));
    const durVal = ex.durationSec ?? (meta.defDur ? meta.defDur(lvNum) : 0);
    const effVal = ex.effectPercent ?? (meta.defEff ? meta.defEff(lvNum) : 0);
    return `
      <tr data-lvidx="${idx}">
        <td><b>Cấp ${lvNum}</b></td>
        <td><input type="number" class="lv-dmg" min="0" value="${lv.damagePercent ?? 0}" /></td>
        ${showEff ? `<td><input type="number" class="lv-eff" min="0" step="1" value="${effVal}" /></td>` : ''}
        ${showDur ? `<td><input type="number" class="lv-dur" min="0" step="0.5" value="${durVal}" /></td>` : ''}
        <td><input type="number" class="lv-mp" min="0" value="${lv.manaCost ?? 0}" /></td>
        <td><select class="lv-mptype"><option value="1" ${(lv.manaCostType ?? 1) === 1 ? 'selected' : ''}>MP phẳng</option><option value="2" ${lv.manaCostType === 2 ? 'selected' : ''}>% Max MP</option><option value="3" ${lv.manaCostType === 3 ? 'selected' : ''}>Toàn bộ MP</option><option value="4" ${lv.manaCostType === 4 ? 'selected' : ''}>Duy trì/s</option></select></td>
        <td><input type="number" class="lv-cd" min="0" step="100" value="${lv.cooldownMs ?? 500}" /></td>
        ${showRad ? `<td><input type="number" class="lv-rad" min="0" step="10" value="${radVal}" /></td>` : '<td><span class="meta">Bản thân</span><input type="hidden" class="lv-rad" value="0" /></td>'}
        <td><input type="number" class="lv-reqlv" min="1" value="${lv.reqPlayerLevel ?? 1}" /></td>
        <td><input type="number" class="lv-reqsp" min="0" value="${lv.reqSkillPoints ?? 1}" /></td>
      </tr>`;
  }).join('');
  document.getElementById('skillEditorModal').classList.remove('hidden');
}

export function initSkillModalEditor(onAfterChange) {
  document.querySelectorAll('.sk-rad-preset').forEach(btn => {
    btn.onclick = () => {
      const rad = Number(btn.dataset.rad || 420);
      document.querySelectorAll('#edSkLevelsBody .lv-rad').forEach(inp => { inp.value = rad; });
      showToast(`📏 Đã điền bán kính ${rad}px!`);
    };
  });
  document.getElementById('btnScaleRadiusByLv').onclick = () => {
    const inps = Array.from(document.querySelectorAll('#edSkLevelsBody .lv-rad'));
    inps.forEach((inp, i) => {
      const ratio = inps.length > 1 ? (i / (inps.length - 1)) : 1;
      inp.value = Math.round(240 + ratio * 380);
    });
    showToast('📈 Đã rải bán kính tăng dần (240px → 620px)!');
  };
  document.getElementById('edSkIconId').oninput = (e) => {
    const id = Number(e.target.value);
    if (id > 0) document.getElementById('edSkIconPreview').src = `/res/icon/${id}.png?t=${Date.now()}`;
  };
  const closeSkillModal = () => { document.getElementById('skillEditorModal').classList.add('hidden'); editingSkillId = null; };
  document.getElementById('btnCloseSkModal').onclick = closeSkillModal;
  document.getElementById('btnCancelSkModal').onclick = closeSkillModal;
  document.getElementById('btnLinearFill').onclick = () => {
    const rows = Array.from(document.querySelectorAll('#edSkLevelsBody tr'));
    if (rows.length < 2) return;
    const interp = (cls, dec = false) => {
      const firstEl = rows[0].querySelector(cls);
      if (!firstEl || firstEl.type === 'hidden') return;
      const v0 = Number(firstEl.value) || 0, vN = Number(rows[rows.length - 1].querySelector(cls).value) || 0;
      rows.forEach((r, i) => {
        const val = v0 + ((vN - v0) * i) / (rows.length - 1);
        r.querySelector(cls).value = dec ? Number(val.toFixed(1)) : Math.round(val);
      });
    };
    interp('.lv-dmg'); interp('.lv-eff'); interp('.lv-dur', true); interp('.lv-mp'); interp('.lv-cd'); interp('.lv-rad');
    showToast('📈 Đã nội suy tuyến tính toàn bộ cột!');
  };
  document.getElementById('btnResetSkModal').onclick = async () => {
    if (!editingSkillId) return;
    const sid = editingSkillId;
    const res = await apiPost('/api/overrides/reset-entry', { section: 'skill', id: sid });
    if (!res.ok) return;
    applyServerOverrides(res.overrides);
    if (res.skill) {
      const idx = APP.DATA.skills.findIndex(s => s.id === res.skill.id);
      if (idx >= 0) APP.DATA.skills[idx] = res.skill;
    }
    if (res.skillVersion && APP.DATA.versions) APP.DATA.versions.skill = res.skillVersion;
    if (res.worldSpawns) APP.DATA.worldSpawns = res.worldSpawns;
    closeSkillModal();
    onAfterChange();
    const msg = res.restoredBinary
      ? `↺ Đã khôi phục bản gốc (cả version_skill v${res.skillVersion}) cho kỹ năng #${sid}!`
      : `↺ Đã xóa tùy chỉnh kỹ năng #${sid}!`;
    showSyncToast(res, msg);
  };
  document.getElementById('btnSaveSkModal').onclick = async () => {
    if (!editingSkillId) return;
    const rows = Array.from(document.querySelectorAll('#edSkLevelsBody tr'));
    const levels = rows.map((r, idx) => {
      const rad = Number(r.querySelector('.lv-rad')?.value || 0);
      const durEl = r.querySelector('.lv-dur'), effEl = r.querySelector('.lv-eff');
      return {
        level: idx + 1,
        damagePercent: Number(r.querySelector('.lv-dmg').value) || 0,
        manaCost: Number(r.querySelector('.lv-mp').value) || 0,
        manaCostType: Number(r.querySelector('.lv-mptype').value) || 1,
        cooldownMs: Number(r.querySelector('.lv-cd').value) || 0,
        radiusPx: rad, attackRangeX: rad, attackRangeY: rad > 0 ? Math.max(40, Math.round(rad * 0.72)) : 0,
        durationSec: durEl ? (Number(durEl.value) || 0) : undefined,
        effectPercent: effEl ? (Number(effEl.value) || 0) : undefined,
        reqPlayerLevel: Number(r.querySelector('.lv-reqlv').value) || 1,
        reqSkillPoints: Number(r.querySelector('.lv-reqsp').value) || 0,
      };
    });
    const res = await apiPost('/api/skills/save', {
      autoFormatDesc: document.getElementById('edSkAutoDesc').checked,
      skill: { id: editingSkillId, name: document.getElementById('edSkName').value.trim(), iconId: Number(document.getElementById('edSkIconId').value) || 1, description: document.getElementById('edSkDesc').value, levels },
    });
    if (!res.ok) return;
    APP.DATA.versions.skill = res.skillVersion;
    if (res.overrides) applyServerOverrides(res.overrides);
    const idx = APP.DATA.skills.findIndex(s => s.id === res.skill.id);
    if (idx >= 0) APP.DATA.skills[idx] = res.skill;
    closeSkillModal();
    onAfterChange();
    showSyncToast(res, `💾 Đã lưu ${res.skill.name} (v${res.skillVersion})!`);
  };
}
