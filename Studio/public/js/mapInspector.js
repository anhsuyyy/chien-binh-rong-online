import { APP, escapeHtml, computeStandardMobHp } from './state.js';

export function renderMapInspector(mapState, actions) {
  const { getActiveMapMobs, getActiveMapNpcs, ensureMutableMapMobs, ensureMutableMapNpcs, renderMapSidebar, renderMapSummary, drawMapCanvas } = actions;
  const box = document.getElementById('entityInspector');
  const m = APP.DATA.maps.find(x => x.id === APP.activeMapId);
  const sel = mapState.selectedEntity;
  if (!sel) {
    box.innerHTML = mapState.mapEditMode === 'bounds'
      ? '<p class="meta"><b>🧱 Chế độ Sửa Block:</b> Nhấp vào Block xanh lá hoặc Bệ xanh dương để sửa tọa độ, kích thước hoặc kéo-thả trực tiếp.</p>'
      : '<p class="meta">Nhấp vào một <b>Quái</b> hoặc <b>NPC</b> trên bản đồ để chỉnh cấp độ, mẫu, biến thể hoặc tọa độ.</p>';
    return;
  }

  if (sel.kind === 'bound') {
    const b = m?.bounds?.[sel.index];
    if (!b) { mapState.selectedEntity = null; renderMapInspector(mapState, actions); return; }
    const topY = Math.round(b.centerY + b.height / 2);
    const leftX = Math.round(b.centerX - b.width / 2);
    box.innerHTML = `
      <div class="form-row"><label>Loại Block (#${sel.index + 1})</label>
        <select id="insBoundOneWay"><option value="0" ${!b.oneWay ? 'selected' : ''}>🟢 Block Chặn Cứng</option><option value="1" ${b.oneWay ? 'selected' : ''}>🔵 Bệ Nhảy 1 Chiều</option></select>
      </div>
      <div class="grid-2">
        <div class="form-row"><label style="color:#fde68a;">Top-Y</label><input type="number" id="insBoundTopY" step="5" value="${topY}" /></div>
        <div class="form-row"><label>Tâm X</label><input type="number" id="insBoundCx" step="5" value="${Math.round(b.centerX)}" /></div>
        <div class="form-row"><label>Rộng (px)</label><input type="number" id="insBoundW" min="10" step="10" value="${Math.round(b.width)}" /></div>
        <div class="form-row"><label>Dày (px)</label><input type="number" id="insBoundH" min="6" step="5" value="${Math.round(b.height)}" /></div>
      </div>
      <div class="meta" style="margin-bottom:8px;">X=${leftX} → ${Math.round(leftX + b.width)} · Tâm Y: ${Math.round(b.centerY)}</div>
      <div class="flex-row" style="margin-bottom:6px;"><button id="btnDupBound" style="flex:1;">📋 Nhân bản</button><button class="danger" id="btnDelBound" style="flex:1;">🗑 Xóa</button></div>
      <button class="primary" id="btnQuickSaveBounds" style="width:100%;">💾 Lưu Cấu Trúc Map &amp; Block</button>`;
    const syncBound = (fromTopY) => {
      b.oneWay = document.getElementById('insBoundOneWay').value === '1';
      b.type = 0;
      b.width = Math.max(10, Number(document.getElementById('insBoundW').value) || 100);
      b.height = Math.max(6, Number(document.getElementById('insBoundH').value) || 24);
      b.centerX = Number(document.getElementById('insBoundCx').value) || 0;
      if (fromTopY) b.centerY = (Number(document.getElementById('insBoundTopY').value) || 200) - b.height / 2;
      else document.getElementById('insBoundTopY').value = Math.round(b.centerY + b.height / 2);
      APP.mapStructureDirty = true;
      renderMapSummary();
      drawMapCanvas();
    };
    document.getElementById('insBoundOneWay').onchange = () => syncBound(false);
    document.getElementById('insBoundTopY').oninput = () => syncBound(true);
    document.getElementById('insBoundCx').oninput = () => syncBound(false);
    document.getElementById('insBoundW').oninput = () => syncBound(true);
    document.getElementById('insBoundH').oninput = () => syncBound(true);
    document.getElementById('btnDupBound').onclick = () => {
      m.bounds.push({ type: 0, oneWay: b.oneWay, centerX: Math.min(m.pixelWidth - 100, b.centerX + 180), centerY: b.centerY + 90, width: b.width, height: b.height, vertices: [] });
      mapState.selectedEntity = { kind: 'bound', index: m.bounds.length - 1 };
      APP.mapStructureDirty = true;
      renderMapInspector(mapState, actions); renderMapSummary(); drawMapCanvas();
    };
    document.getElementById('btnDelBound').onclick = () => {
      m.bounds.splice(sel.index, 1);
      mapState.selectedEntity = null;
      APP.mapStructureDirty = true;
      renderMapInspector(mapState, actions); renderMapSummary(); drawMapCanvas();
    };
    document.getElementById('btnQuickSaveBounds').onclick = () => document.getElementById('btnSaveMapStructure').click();
    return;
  }

  if (sel.kind === 'mob') {
    const mb = getActiveMapMobs(APP.activeMapId)[sel.index];
    if (!mb) { mapState.selectedEntity = null; renderMapInspector(mapState, actions); return; }
    const opts = APP.DATA.mobTemplates.map(t => `<option value="${t.id}" ${t.id === mb.mobTemplateId ? 'selected' : ''}>#${t.id} ${escapeHtml(t.name)} (${t.moveType === 2 ? 'Bay' : 'Bộ'})</option>`).join('');
    box.innerHTML = `
      <div class="form-row"><label>Loại Quái (${APP.DATA.mobTemplates.length} mẫu)</label><select id="insMobTpl">${opts}</select></div>
      <div class="form-row"><label>Biến thể</label>
        <select id="insMobVar">
          <option value="0" ${mb.variantId === 0 ? 'selected' : ''}>0 — Quái Thường</option>
          <option value="1" ${mb.variantId === 1 ? 'selected' : ''}>1 — Tinh Anh</option>
          <option value="2" ${mb.variantId === 2 ? 'selected' : ''}>2 — Thủ Lĩnh</option>
        </select>
      </div>
      <div class="grid-2">
        <div class="form-row"><label>Cấp độ (Lv)</label><input type="number" id="insMobLv" min="1" max="150" value="${mb.level}" /></div>
        <div class="form-row"><label>Max HP</label><input type="number" id="insMobHp" min="1" value="${mb.maxHp}" /></div>
        <div class="form-row"><label>Tọa độ X</label><input type="number" id="insMobX" value="${Math.round(mb.x)}" /></div>
        <div class="form-row"><label>Tọa độ Y</label><input type="number" id="insMobY" value="${Math.round(mb.y)}" /></div>
      </div>
      <button class="danger" id="btnDelEntity" style="width:100%;">🗑 Xóa Quái Này</button>`;
    const syncMob = (recalcHp) => {
      const mut = ensureMutableMapMobs(APP.activeMapId)[sel.index];
      mut.mobTemplateId = Number(document.getElementById('insMobTpl').value);
      mut.variantId = Number(document.getElementById('insMobVar').value);
      mut.level = Math.max(1, Number(document.getElementById('insMobLv').value) || 1);
      if (recalcHp) {
        mut.maxHp = computeStandardMobHp(mut.mobTemplateId, mut.level);
        document.getElementById('insMobHp').value = mut.maxHp;
      } else {
        mut.maxHp = Math.max(1, Number(document.getElementById('insMobHp').value) || 500);
      }
      mut.x = Number(document.getElementById('insMobX').value) || 0;
      mut.y = Number(document.getElementById('insMobY').value) || 0;
      renderMapSidebar(); renderMapSummary(); drawMapCanvas();
    };
    document.getElementById('insMobTpl').onchange = () => syncMob(true);
    document.getElementById('insMobVar').onchange = () => syncMob(false);
    document.getElementById('insMobLv').onchange = () => syncMob(true);
    document.getElementById('insMobHp').onchange = () => syncMob(false);
    document.getElementById('insMobX').onchange = () => syncMob(false);
    document.getElementById('insMobY').onchange = () => syncMob(false);
    document.getElementById('btnDelEntity').onclick = () => {
      ensureMutableMapMobs(APP.activeMapId).splice(sel.index, 1);
      mapState.selectedEntity = null;
      renderMapSidebar(); renderMapInspector(mapState, actions); renderMapSummary(); drawMapCanvas();
    };
    return;
  }

  const np = getActiveMapNpcs(APP.activeMapId)[sel.index];
  if (!np) { mapState.selectedEntity = null; renderMapInspector(mapState, actions); return; }
  const opts = APP.DATA.npcs.map(t => `<option value="${t.id}" ${t.id === np.npcTemplateId ? 'selected' : ''}>#${t.id} ${escapeHtml(t.name)}</option>`).join('');
  box.innerHTML = `
    <div class="form-row"><label>Mẫu NPC</label><select id="insNpcTpl">${opts}</select></div>
    <div class="grid-2">
      <div class="form-row"><label>Tọa độ X</label><input type="number" id="insNpcX" value="${Math.round(np.x)}" /></div>
      <div class="form-row"><label>Tọa độ Y</label><input type="number" id="insNpcY" value="${Math.round(np.y)}" /></div>
    </div>
    <button class="danger" id="btnDelEntity" style="width:100%;">🗑 Xóa NPC Này</button>`;
  const syncNpc = () => {
    const mut = ensureMutableMapNpcs(APP.activeMapId)[sel.index];
    mut.npcTemplateId = Number(document.getElementById('insNpcTpl').value);
    mut.x = Number(document.getElementById('insNpcX').value) || 0;
    mut.y = Number(document.getElementById('insNpcY').value) || 0;
    renderMapSidebar(); renderMapSummary(); drawMapCanvas();
  };
  document.getElementById('insNpcTpl').onchange = syncNpc;
  document.getElementById('insNpcX').onchange = syncNpc;
  document.getElementById('insNpcY').onchange = syncNpc;
  document.getElementById('btnDelEntity').onclick = () => {
    ensureMutableMapNpcs(APP.activeMapId).splice(sel.index, 1);
    mapState.selectedEntity = null;
    renderMapSidebar(); renderMapInspector(mapState, actions); renderMapSummary(); drawMapCanvas();
  };
}
