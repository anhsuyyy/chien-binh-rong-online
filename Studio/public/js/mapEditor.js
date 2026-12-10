import { APP, escapeHtml, showSyncToast, apiPost, computeStandardMobHp, applyServerOverrides } from './state.js';
import { findMapGroundY, findSurfaceNearY, drawMapCanvasState } from './mapCanvas.js';
import { renderMapInspector } from './mapInspector.js';

const mapState = {
  selectedEntity: null,
  draggingEntity: null,
  mapEditMode: 'entities',
  getActiveMapMobs,
  getActiveMapNpcs,
};

export function getActiveMapMobs(mapId) {
  const key = String(mapId);
  return APP.DATA.overrides.mapMobs?.[key] || APP.DATA.worldSpawns?.maps?.[key]?.mobs || [];
}

export function getActiveMapNpcs(mapId) {
  const key = String(mapId);
  return APP.DATA.overrides.mapNpcs?.[key] || APP.DATA.worldSpawns?.maps?.[key]?.npcs || [];
}

function ensureMutableMapMobs(mapId) {
  const key = String(mapId);
  if (!APP.DATA.overrides.mapMobs) APP.DATA.overrides.mapMobs = {};
  if (!APP.DATA.overrides.mapMobs[key]) APP.DATA.overrides.mapMobs[key] = structuredClone(getActiveMapMobs(mapId));
  APP.dirty.mapMobs.add(key);
  return APP.DATA.overrides.mapMobs[key];
}

function ensureMutableMapNpcs(mapId) {
  const key = String(mapId);
  if (!APP.DATA.overrides.mapNpcs) APP.DATA.overrides.mapNpcs = {};
  if (!APP.DATA.overrides.mapNpcs[key]) APP.DATA.overrides.mapNpcs[key] = structuredClone(getActiveMapNpcs(mapId));
  APP.dirty.mapNpcs.add(key);
  return APP.DATA.overrides.mapNpcs[key];
}

export function snapshotAllMaps() {
  APP.mapSnapshots.clear();
  for (const m of (APP.DATA?.maps || [])) {
    APP.mapSnapshots.set(m.id, { name: m.name, bounds: structuredClone(m.bounds || []) });
  }
}

export function drawMapCanvas() {
  drawMapCanvasState(mapState);
}

const inspectorActions = {
  getActiveMapMobs, getActiveMapNpcs, ensureMutableMapMobs, ensureMutableMapNpcs,
  renderMapSidebar, renderMapSummary, drawMapCanvas,
};

function renderInspector() {
  renderMapInspector(mapState, inspectorActions);
}

function setMapEditMode(mode) {
  mapState.mapEditMode = mode === 'bounds' ? 'bounds' : 'entities';
  mapState.selectedEntity = null;
  document.getElementById('btnModeEntities').classList.toggle('active', mapState.mapEditMode === 'entities');
  document.getElementById('btnModeBounds').classList.toggle('active', mapState.mapEditMode === 'bounds');
  document.getElementById('entityToolbarBtns').classList.toggle('hidden', mapState.mapEditMode !== 'entities');
  document.getElementById('boundToolbarBtns').classList.toggle('hidden', mapState.mapEditMode !== 'bounds');
  if (mapState.mapEditMode === 'bounds') document.getElementById('chkShowBounds').checked = true;
  renderInspector();
  drawMapCanvas();
}

export function renderMapSidebar() {
  const q = document.getElementById('inpMapSearch').value.trim().toLowerCase();
  const box = document.getElementById('mapSidebarList');
  const bossesByMap = new Map();
  for (const b of (APP.DATA.worldSpawns?.bosses || [])) {
    const locs = Array.isArray(b.spawnLocations) && b.spawnLocations.length ? b.spawnLocations : [{ mapId: b.mapId }];
    for (const l of locs) {
      const arr = bossesByMap.get(l.mapId) || [];
      if (!arr.includes(b.name)) arr.push(b.name);
      bossesByMap.set(l.mapId, arr);
    }
  }

  const list = APP.DATA.maps.filter(m => !q || m.name.toLowerCase().includes(q) || String(m.id) === q);
  box.innerHTML = list.map(m => {
    const mobs = getActiveMapMobs(m.id), npcs = getActiveMapNpcs(m.id);
    const hasEdit = Boolean(APP.DATA.overrides.mapMobs?.[String(m.id)] || APP.DATA.overrides.mapNpcs?.[String(m.id)]);
    const bNames = bossesByMap.get(m.id);
    return `
      <button class="map-list-btn ${m.id === APP.activeMapId ? 'active' : ''}" data-mid="${m.id}">
        <div>
          <div style="font-weight:700;font-size:12.5px;">#${m.id} ${escapeHtml(m.name)}</div>
          <div class="meta">${mobs.length} Quái · ${npcs.length} NPC · ${m.bounds.length} Block · ${m.pixelWidth}×${m.pixelHeight}</div>
        </div>
        <div style="display:flex;flex-direction:column;gap:3px;align-items:flex-end;">
          ${bNames ? `<span class="tag boss" title="${escapeHtml(bNames.join(', '))}">👑 Boss</span>` : ''}
          ${hasEdit ? '<span class="tag edit">✏️ Custom</span>' : ''}
        </div>
      </button>`;
  }).join('');
  box.querySelectorAll('.map-list-btn').forEach(btn => { btn.onclick = () => selectEditorMap(Number(btn.dataset.mid)); });
}

export function selectEditorMap(mapId) {
  if (APP.mapStructureDirty && mapId !== APP.activeMapId) {
    if (!window.confirm(`Map #${APP.activeMapId} có thay đổi Block/Tên chưa lưu. Chuyển map sẽ hủy thay đổi chưa lưu?`)) return;
    const prevMap = APP.DATA.maps.find(x => x.id === APP.activeMapId);
    const snap = APP.mapSnapshots.get(APP.activeMapId);
    if (prevMap && snap) { prevMap.name = snap.name; prevMap.bounds = structuredClone(snap.bounds); }
    APP.mapStructureDirty = false;
  }
  APP.activeMapId = mapId;
  mapState.selectedEntity = null;
  const m = APP.DATA.maps.find(x => x.id === APP.activeMapId);
  if (m) document.getElementById('inpEditMapName').value = m.name || '';
  renderMapSidebar(); renderInspector(); renderMapSummary(); drawMapCanvas();
}

export function renderMapSummary() {
  const m = APP.DATA.maps.find(x => x.id === APP.activeMapId);
  if (!m) return;
  const mobs = getActiveMapMobs(m.id), npcs = getActiveMapNpcs(m.id);
  const bosses = (APP.DATA.worldSpawns?.bosses || []).filter(b =>
    b.mapId === m.id || (Array.isArray(b.spawnLocations) && b.spawnLocations.some(l => l.mapId === m.id))
  );
  document.getElementById('editorMapTitle').textContent = `Map #${m.id}:`;
  document.getElementById('editorMapStats').textContent = `${m.pixelWidth}×${m.pixelHeight}px · ${m.bounds.length} Block · ${mobs.length} Quái · ${npcs.length} NPC`
    + (APP.mapStructureDirty ? ' · ⚠️ Chưa lưu cấu trúc Map' : '');

  const counts = new Map();
  for (const mb of mobs) {
    const tpl = APP.mobTplMap.get(mb.mobTemplateId);
    const key = `#${mb.mobTemplateId} ${tpl?.name || 'Quái'} (Lv.${mb.level}${tpl?.moveType === 2 ? ' · Bay' : ''})`;
    counts.set(key, (counts.get(key) || 0) + 1);
  }
  const lines = [];
  const solidCnt = m.bounds.filter(b => (b.type === 0 || b.type === 1) && !b.oneWay).length;
  const oneWayCnt = m.bounds.filter(b => (b.type === 0 || b.type === 1) && b.oneWay).length;
  lines.push(`<div style="color:#7dd3fc;margin-bottom:4px;">🧱 Địa hình: <b>${solidCnt}</b> Block cứng · <b>${oneWayCnt}</b> Bệ 1 chiều</div>`);
  if (bosses.length) lines.push(`<div style="color:#fca5a5;font-weight:700;margin-bottom:4px;">👑 Boss: ${bosses.map(b => `${escapeHtml(b.name)} (Lv.${b.level})`).join(', ')}</div>`);
  if (npcs.length) lines.push(`<div style="color:#fde047;margin-bottom:4px;">🟡 NPC (${npcs.length}): ${npcs.map(n => escapeHtml(APP.npcTplMap.get(n.npcTemplateId)?.name || `#${n.npcTemplateId}`)).join(', ')}</div>`);
  if (counts.size) for (const [label, cnt] of counts.entries()) lines.push(`<div>🔴 <b>${cnt}×</b> ${escapeHtml(label)}</div>`);
  else lines.push('<div class="meta">(Bản đồ an toàn / không có quái thường)</div>');
  document.getElementById('mapEntitySummary').innerHTML = lines.join('');
}

function addNewBlockToMap(oneWay) {
  const m = APP.DATA.maps.find(x => x.id === APP.activeMapId);
  if (!m) return;
  setMapEditMode('bounds');
  const cx = Math.round(m.pixelWidth * 0.5);
  const topY = Math.round(Math.min(m.pixelHeight - 160, findMapGroundY(m, cx) + 180));
  const h = oneWay ? 24 : 90;
  m.bounds.push({ type: 0, oneWay: Boolean(oneWay), centerX: cx, centerY: topY - h / 2, width: 480, height: h, vertices: [] });
  mapState.selectedEntity = { kind: 'bound', index: m.bounds.length - 1 };
  APP.mapStructureDirty = true;
  renderInspector(); renderMapSummary(); drawMapCanvas();
}

export function initMapEditor() {
  document.getElementById('btnModeEntities').onclick = () => setMapEditMode('entities');
  document.getElementById('btnModeBounds').onclick = () => setMapEditMode('bounds');
  document.getElementById('inpMapSearch').oninput = renderMapSidebar;
  document.getElementById('selZoom').onchange = drawMapCanvas;
  document.getElementById('chkShowBounds').onchange = drawMapCanvas;
  document.getElementById('btnAddSolidBlock').onclick = () => addNewBlockToMap(false);
  document.getElementById('btnAddOneWayBlock').onclick = () => addNewBlockToMap(true);

  document.getElementById('inpEditMapName').oninput = (e) => {
    const m = APP.DATA.maps.find(x => x.id === APP.activeMapId);
    if (!m) return;
    m.name = e.target.value;
    APP.mapStructureDirty = true;
    renderMapSidebar(); renderMapSummary();
  };

  document.getElementById('btnSaveMapStructure').onclick = async () => {
    const m = APP.DATA.maps.find(x => x.id === APP.activeMapId);
    if (!m) return;
    const cleanName = (document.getElementById('inpEditMapName').value || '').trim() || m.name;
    m.name = cleanName;
    const res = await apiPost('/api/maps/save-structure', { mapId: m.id, name: cleanName, bounds: m.bounds });
    if (!res.ok) return;
    APP.DATA.versions.map = res.mapVersion;
    if (res.map) {
      const idx = APP.DATA.maps.findIndex(x => x.id === m.id);
      if (idx >= 0) APP.DATA.maps[idx] = res.map;
      APP.mapSnapshots.set(m.id, { name: res.map.name, bounds: structuredClone(res.map.bounds || []) });
    }
    if (res.worldSpawns) APP.DATA.worldSpawns = res.worldSpawns;
    APP.mapStructureDirty = false;
    renderMapSidebar(); renderMapSummary(); drawMapCanvas();
    showSyncToast(res, `Đã lưu Title & ${m.bounds.length} Block Map #${m.id} (v${res.mapVersion})!`);
  };

  document.getElementById('btnAddMob').onclick = () => {
    const m = APP.DATA.maps.find(x => x.id === APP.activeMapId);
    if (!m) return;
    setMapEditMode('entities');
    const list = ensureMutableMapMobs(APP.activeMapId);
    const ref = list[list.length - 1], tplId = ref ? ref.mobTemplateId : 1, lv = ref ? ref.level : 5;
    const x = Math.round(m.pixelWidth * 0.5), y = Math.round(findSurfaceNearY(m, x, m.pixelHeight * 0.45, 45) + 45);
    list.push({ mobTemplateId: tplId, variantId: 0, x, y, level: lv, maxHp: computeStandardMobHp(tplId, lv) });
    mapState.selectedEntity = { kind: 'mob', index: list.length - 1 };
    renderMapSidebar(); renderInspector(); renderMapSummary(); drawMapCanvas();
  };

  document.getElementById('btnAddNpc').onclick = () => {
    const m = APP.DATA.maps.find(x => x.id === APP.activeMapId);
    if (!m) return;
    setMapEditMode('entities');
    const list = ensureMutableMapNpcs(APP.activeMapId);
    const x = Math.round(m.pixelWidth * 0.35), y = Math.round(findSurfaceNearY(m, x, m.pixelHeight * 0.45, 46) + 46);
    list.push({ npcTemplateId: 4, x, y, w: 64, h: 92 });
    mapState.selectedEntity = { kind: 'npc', index: list.length - 1 };
    renderMapSidebar(); renderInspector(); renderMapSummary(); drawMapCanvas();
  };

  document.getElementById('btnResetMap').onclick = async () => {
    const res = await apiPost('/api/overrides/reset-entry', { section: 'map', id: APP.activeMapId });
    if (!res.ok) return;
    APP.dirty.mapMobs.delete(String(APP.activeMapId));
    APP.dirty.mapNpcs.delete(String(APP.activeMapId));
    applyServerOverrides(res.overrides);
    if (res.worldSpawns) APP.DATA.worldSpawns = res.worldSpawns;
    mapState.selectedEntity = null;
    renderMapSidebar(); renderInspector(); renderMapSummary(); drawMapCanvas();
    showSyncToast(res, `Đã khôi phục chuẩn gốc Quái/NPC cho Map #${APP.activeMapId}!`);
  };

  const mapCanvas = document.getElementById('mapCanvas');
  const eventPos = (e) => {
    const m = APP.DATA.maps.find(x => x.id === APP.activeMapId);
    const rect = mapCanvas.getBoundingClientRect();
    const zoom = Number(document.getElementById('selZoom').value || 0.3);
    const cx = e.clientX - rect.left, cy = e.clientY - rect.top;
    return { cx, cy, zoom, m, wx: Math.max(0, Math.min(m.pixelWidth, cx / zoom)), wy: Math.max(0, Math.min(m.pixelHeight, (mapCanvas.height - cy) / zoom)) };
  };

  mapCanvas.addEventListener('mousedown', (e) => {
    if (!APP.DATA) return;
    const { cx, cy, wx, wy, zoom, m } = eventPos(e);
    const H = mapCanvas.height;
    if (mapState.mapEditMode === 'bounds') {
      if (mapState.selectedEntity?.kind === 'bound' && m.bounds[mapState.selectedEntity.index]) {
        const sb = m.bounds[mapState.selectedEntity.index];
        const sx = (sb.centerX - sb.width / 2) * zoom, sy = H - (sb.centerY + sb.height / 2) * zoom;
        const sbw = Math.max(4, sb.width * zoom), sbh = Math.max(4, sb.height * zoom);
        if (Math.hypot(cx - sx, cy - (sy + sbh / 2)) <= 10) { mapState.draggingEntity = { kind: 'bound', index: mapState.selectedEntity.index, handle: 'left', startWx: wx, startWy: wy, orig: { ...sb } }; return; }
        if (Math.hypot(cx - (sx + sbw), cy - (sy + sbh / 2)) <= 10) { mapState.draggingEntity = { kind: 'bound', index: mapState.selectedEntity.index, handle: 'right', startWx: wx, startWy: wy, orig: { ...sb } }; return; }
        if (Math.hypot(cx - (sx + sbw / 2), cy - sy) <= 10) { mapState.draggingEntity = { kind: 'bound', index: mapState.selectedEntity.index, handle: 'top', startWx: wx, startWy: wy, orig: { ...sb } }; return; }
      }
      let bestIdx = -1, bestArea = Infinity;
      m.bounds.forEach((b, idx) => {
        if (b.type !== 0 && b.type !== 1) return;
        const bx = (b.centerX - b.width / 2) * zoom, by = H - (b.centerY + b.height / 2) * zoom;
        const bw = Math.max(6, b.width * zoom), bh = Math.max(8, b.height * zoom);
        if (cx >= bx - 4 && cx <= bx + bw + 4 && cy >= by - 6 && cy <= by + bh + 4 && bw * bh < bestArea) { bestArea = bw * bh; bestIdx = idx; }
      });
      mapState.selectedEntity = bestIdx >= 0 ? { kind: 'bound', index: bestIdx } : null;
      mapState.draggingEntity = bestIdx >= 0 ? { kind: 'bound', index: bestIdx, handle: 'move', startWx: wx, startWy: wy, orig: { ...m.bounds[bestIdx] } } : null;
      renderInspector(); drawMapCanvas(); return;
    }

    const mobs = getActiveMapMobs(APP.activeMapId);
    for (let i = mobs.length - 1; i >= 0; i--) {
      if (Math.hypot(cx - mobs[i].x * zoom, cy - (H - mobs[i].y * zoom)) <= 18) {
        mapState.selectedEntity = { kind: 'mob', index: i }; mapState.draggingEntity = mapState.selectedEntity;
        renderInspector(); drawMapCanvas(); return;
      }
    }
    const npcs = getActiveMapNpcs(APP.activeMapId);
    for (let i = npcs.length - 1; i >= 0; i--) {
      if (Math.hypot(cx - npcs[i].x * zoom, cy - (H - npcs[i].y * zoom)) <= 18) {
        mapState.selectedEntity = { kind: 'npc', index: i }; mapState.draggingEntity = mapState.selectedEntity;
        renderInspector(); drawMapCanvas(); return;
      }
    }
    mapState.selectedEntity = null; renderInspector(); drawMapCanvas();
  });

  window.addEventListener('mousemove', (e) => {
    if (!APP.DATA) return;
    const m = APP.DATA.maps.find(x => x.id === APP.activeMapId);
    if (!m) return;
    const rect = mapCanvas.getBoundingClientRect();
    if (e.clientX >= rect.left && e.clientX <= rect.right && e.clientY >= rect.top && e.clientY <= rect.bottom) {
      const { wx, wy } = eventPos(e);
      document.getElementById('cursorCoords').textContent = `X: ${Math.round(wx)}, Y: ${Math.round(wy)}`;
    }
    const drag = mapState.draggingEntity;
    if (!drag) return;
    const { wx, wy } = eventPos(e);
    if (drag.kind === 'bound') {
      const b = m.bounds[drag.index];
      if (!b) return;
      const o = drag.orig;
      if (drag.handle === 'move') { b.centerX = Math.round(o.centerX + wx - drag.startWx); b.centerY = Math.round(o.centerY + wy - drag.startWy); }
      else if (drag.handle === 'left') { const r = o.centerX + o.width / 2, nl = Math.min(r - 16, Math.round(wx)); b.width = r - nl; b.centerX = nl + b.width / 2; }
      else if (drag.handle === 'right') { const l = o.centerX - o.width / 2, nr = Math.max(l + 16, Math.round(wx)); b.width = nr - l; b.centerX = l + b.width / 2; }
      else if (drag.handle === 'top') {
        const ob = o.centerY - o.height / 2;
        if (b.oneWay) b.centerY = Math.round(wy) - b.height / 2;
        else { b.height = Math.max(ob + 10, Math.round(wy)) - ob; b.centerY = ob + b.height / 2; }
      }
      APP.mapStructureDirty = true; renderInspector(); drawMapCanvas(); return;
    }

    const cwx = Math.max(40, Math.min(m.pixelWidth - 40, wx)), cwy = Math.max(40, Math.min(m.pixelHeight - 40, wy));
    const snap = document.getElementById('chkSnapGround').checked;
    if (drag.kind === 'mob') {
      const mut = ensureMutableMapMobs(APP.activeMapId)[drag.index], tpl = APP.mobTplMap.get(mut.mobTemplateId);
      mut.x = Math.round(cwx);
      const half = Math.max(38, (tpl?.bodySize || 90) / 2 + 3);
      mut.y = (snap && tpl?.moveType !== 2) ? Math.round(findSurfaceNearY(m, mut.x, cwy, half) + half) : Math.round(cwy);
    } else if (drag.kind === 'npc') {
      const mut = ensureMutableMapNpcs(APP.activeMapId)[drag.index], halfH = (mut.h || 92) / 2;
      mut.x = Math.round(cwx);
      mut.y = snap ? Math.round(findSurfaceNearY(m, mut.x, cwy, halfH) + halfH) : Math.round(cwy);
    }
    renderInspector(); drawMapCanvas();
  });

  window.addEventListener('mouseup', () => {
    if (mapState.draggingEntity) { mapState.draggingEntity = null; renderMapSidebar(); renderMapSummary(); }
  });
}
