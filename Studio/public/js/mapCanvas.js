import { APP, loadCachedImage } from './state.js';

export function findMapGroundY(mapDef, x) {
  let best = -1;
  for (const b of mapDef.bounds) {
    if (b.type === 0 || b.type === 1) {
      if (b.width < 25 || (!b.oneWay && b.height <= 5)) continue;
      const l = b.centerX - b.width / 2;
      const r = b.centerX + b.width / 2;
      const top = b.centerY + b.height / 2;
      if (top > mapDef.pixelHeight - 60) continue;
      if (x >= l && x <= r) {
        if (!b.oneWay) {
          if (best < 0 || top > best) best = top;
        } else if (best < 0) {
          best = top;
        }
      }
    }
  }
  return best > 0 ? best : 340;
}

export function findSurfaceNearY(mapDef, x, wy, halfOffset = 46) {
  let bestTop = -1;
  let bestDist = Infinity;
  for (const b of mapDef.bounds) {
    if (b.type !== 0 && b.type !== 1) continue;
    if (b.width < 20 || (!b.oneWay && b.height <= 5)) continue;
    const l = b.centerX - b.width / 2;
    const r = b.centerX + b.width / 2;
    const top = b.centerY + b.height / 2;
    if (top <= 10 || top > mapDef.pixelHeight - 55) continue;
    if (x >= l && x <= r) {
      const dist = Math.abs(top + halfOffset - wy);
      if (dist < bestDist) {
        bestDist = dist;
        bestTop = top;
      }
    }
  }
  return bestTop > 0 ? bestTop : findMapGroundY(mapDef, x);
}

export function drawMapCanvasState(state) {
  if (!APP.DATA) return;
  const m = APP.DATA.maps.find(x => x.id === APP.activeMapId);
  const canvas = document.getElementById('mapCanvas');
  if (!m || !canvas) return;
  const ctx = canvas.getContext('2d');
  const zoom = Number(document.getElementById('selZoom').value || 0.3);
  const W = Math.max(600, Math.round(m.pixelWidth * zoom));
  const H = Math.max(360, Math.round(m.pixelHeight * zoom));
  if (canvas.width !== W || canvas.height !== H) {
    canvas.width = W;
    canvas.height = H;
  }

  const sky = ctx.createLinearGradient(0, 0, 0, H);
  sky.addColorStop(0, '#16253b');
  sky.addColorStop(1, '#0c131f');
  ctx.fillStyle = sky;
  ctx.fillRect(0, 0, W, H);

  const redraw = () => drawMapCanvasState(state);
  const drawGroups = (groups, alpha) => {
    ctx.save();
    ctx.globalAlpha = alpha;
    for (const g of (groups || [])) {
      for (const im of (g.images || [])) {
        const imgObj = loadCachedImage(`/res/bg/${im.imageName}`, redraw);
        if (imgObj.complete && imgObj.naturalWidth > 0) {
          ctx.drawImage(imgObj, im.baseX * zoom, H - (im.baseY + im.height) * zoom, im.width * zoom, im.height * zoom);
        }
      }
    }
    ctx.restore();
  };
  drawGroups(m.backgroundGroups, 0.55);
  drawGroups(m.midgroundGroups, 1.0);

  if (document.getElementById('chkShowBounds').checked || state.mapEditMode === 'bounds') {
    m.bounds.forEach((b, idx) => {
      if (b.type !== 0 && b.type !== 1) return;
      if (b.width < 8 && state.mapEditMode !== 'bounds') return;
      const x = (b.centerX - b.width / 2) * zoom;
      const topY = b.centerY + b.height / 2;
      const y = H - topY * zoom;
      const bw = Math.max(4, b.width * zoom);
      const bh = Math.max(4, b.height * zoom);
      const isSel = state.selectedEntity?.kind === 'bound' && state.selectedEntity?.index === idx;

      ctx.fillStyle = b.oneWay
        ? (isSel ? 'rgba(56,189,248,0.52)' : 'rgba(56,189,248,0.28)')
        : (isSel ? 'rgba(34,197,94,0.45)' : 'rgba(34,197,94,0.22)');
      ctx.strokeStyle = isSel ? '#fff' : (b.oneWay ? '#38bdf8' : '#22c55e');
      ctx.lineWidth = isSel ? 2.5 : (state.mapEditMode === 'bounds' ? 1.8 : 1.4);
      ctx.fillRect(x, y, bw, bh);
      ctx.strokeRect(x, y, bw, bh);

      ctx.save();
      ctx.strokeStyle = isSel ? '#fde047' : (b.oneWay ? '#7dd3fc' : '#86efac');
      ctx.lineWidth = isSel ? 3.5 : 2.2;
      ctx.beginPath();
      ctx.moveTo(x, y);
      ctx.lineTo(x + bw, y);
      ctx.stroke();
      ctx.restore();

      if (state.mapEditMode === 'bounds' && (isSel || bw >= 45)) {
        ctx.fillStyle = isSel ? '#fde047' : 'rgba(255,255,255,0.85)';
        ctx.font = 'bold 10.5px system-ui';
        ctx.fillText(`${b.oneWay ? '1-Chiều' : 'Chặn'} Y=${Math.round(topY)}`, x + 4, Math.max(11, y - 4));
      }
      if (isSel && state.mapEditMode === 'bounds') {
        ctx.fillStyle = '#ff9f2e';
        const hs = 5;
        ctx.fillRect(x - hs, y + bh / 2 - hs, hs * 2, hs * 2);
        ctx.fillRect(x + bw - hs, y + bh / 2 - hs, hs * 2, hs * 2);
        ctx.fillRect(x + bw / 2 - hs, y - hs, hs * 2, hs * 2);
      }
    });
  }

  ctx.font = 'bold 11px system-ui';
  const wps = APP.DATA.worldSpawns?.maps?.[String(m.id)]?.waypoints || [];
  for (const wp of wps) {
    const wx = wp.x * zoom;
    const wy = H - wp.y * zoom;
    ctx.fillStyle = 'rgba(250, 204, 21, 0.25)';
    ctx.strokeStyle = '#facc15';
    ctx.strokeRect(wx - 16, wy - 22, 32, 44);
    ctx.fillStyle = '#fef08a';
    ctx.fillText(`🚪→${wp.name}`, Math.max(4, Math.min(W - 95, wx - 35)), wy - 26);
  }

  const bosses = (APP.DATA.worldSpawns?.bosses || []).filter(b => b.mapId === m.id);
  for (const b of bosses) {
    const bx = b.x * zoom;
    const by = H - b.y * zoom;
    ctx.fillStyle = 'rgba(239, 68, 68, 0.9)';
    ctx.beginPath();
    ctx.arc(bx, by, 14, 0, Math.PI * 2);
    ctx.fill();
    ctx.fillStyle = '#fff';
    ctx.fillText(`👑 ${b.name} (Lv.${b.level})`, bx - 42, by - 18);
  }

  state.getActiveMapNpcs(m.id).forEach((np, idx) => {
    const nx = np.x * zoom;
    const ny = H - np.y * zoom;
    const isSel = state.selectedEntity?.kind === 'npc' && state.selectedEntity?.index === idx;
    const tpl = APP.npcTplMap.get(np.npcTemplateId);
    if (tpl?.avatar > 0) {
      const ic = loadCachedImage(`/res/icon/${tpl.avatar}.png`, redraw);
      if (ic.complete && ic.naturalWidth > 0) ctx.drawImage(ic, nx - 16, ny - 22, 32, 36);
    }
    ctx.strokeStyle = isSel ? '#fff' : '#facc15';
    ctx.lineWidth = isSel ? 3 : 2;
    ctx.fillStyle = 'rgba(234, 179, 8, 0.85)';
    ctx.beginPath();
    ctx.arc(nx, ny, 9, 0, Math.PI * 2);
    ctx.fill();
    ctx.stroke();
    ctx.fillStyle = '#fef08a';
    ctx.fillText(tpl?.name || `NPC #${np.npcTemplateId}`, nx - 28, ny - 25);
  });

  state.getActiveMapMobs(m.id).forEach((mb, idx) => {
    const mx = mb.x * zoom;
    const my = H - mb.y * zoom;
    const isSel = state.selectedEntity?.kind === 'mob' && state.selectedEntity?.index === idx;
    const tpl = APP.mobTplMap.get(mb.mobTemplateId);
    const fid = APP.mobIconMap.get(mb.mobTemplateId);
    if (fid) {
      const ic = loadCachedImage(`/res/icon/${fid}.png`, redraw);
      if (ic.complete && ic.naturalWidth > 0) ctx.drawImage(ic, mx - 18, my - 20, 36, 36);
    }
    ctx.fillStyle = mb.variantId >= 1 ? 'rgba(168, 85, 247, 0.92)'
      : (tpl?.moveType === 2 ? 'rgba(56, 189, 248, 0.9)' : 'rgba(239, 68, 68, 0.9)');
    ctx.strokeStyle = isSel ? '#fff' : '#111';
    ctx.lineWidth = isSel ? 3 : 1.5;
    ctx.beginPath();
    ctx.arc(mx, my, 8.5, 0, Math.PI * 2);
    ctx.fill();
    ctx.stroke();
    ctx.fillStyle = '#fff';
    ctx.fillText(`${tpl?.name || ('#' + mb.mobTemplateId)} Lv.${mb.level}`, mx - 34, my - 22);
  });
}
