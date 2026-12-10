export const APP = {
  DATA: null,
  activeClassId: 1,
  activeMapId: 6,
  mapStructureDirty: false,
  mapSnapshots: new Map(),
  imgCache: new Map(),
  mobIconMap: new Map(),
  mobTplMap: new Map(),
  npcTplMap: new Map(),
  dirty: {
    global: new Set(),
    classSkills: new Set(),
    mapMobs: new Set(),
    mapNpcs: new Set(),
    shopDraft: new Map(), // idStr -> { goldStr, gemStr }
  },
};

export function getEntryRev(key) {
  return Number(APP.DATA?.overrides?._studioMeta?.entryRevs?.[key] ?? 0);
}

export function clearOverridesDirty() {
  APP.dirty.global.clear();
  APP.dirty.classSkills.clear();
  APP.dirty.mapMobs.clear();
  APP.dirty.mapNpcs.clear();
}

export function applyServerOverrides(nextOv) {
  if (!nextOv) return;
  const prevOv = APP.DATA?.overrides;
  const prevRevs = prevOv?._studioMeta?.entryRevs || {};
  nextOv._studioMeta = nextOv._studioMeta || { rev: 0, entryRevs: {} };
  nextOv._studioMeta.entryRevs = { ...(nextOv._studioMeta.entryRevs || {}) };
  const preserveRev = (key) => { nextOv._studioMeta.entryRevs[key] = prevRevs[key] ?? 0; };
  for (const k of APP.dirty.global) {
    if (prevOv && k in prevOv) nextOv[k] = prevOv[k];
    preserveRev(`global:${k}`);
  }
  for (const cid of APP.dirty.classSkills) {
    if (prevOv?.classSkills && cid in prevOv.classSkills) {
      nextOv.classSkills = nextOv.classSkills || {};
      nextOv.classSkills[cid] = prevOv.classSkills[cid];
    }
    preserveRev(`classSkills:${cid}`);
  }
  for (const field of ['mapMobs', 'mapNpcs']) {
    for (const mid of APP.dirty[field]) {
      if (prevOv?.[field] && mid in prevOv[field]) {
        nextOv[field] = nextOv[field] || {};
        nextOv[field][mid] = prevOv[field][mid];
      }
      preserveRev(`${field}:${mid}`);
    }
  }
  for (const id of APP.dirty.shopDraft.keys()) preserveRev(`shop:${id}`);
  APP.DATA.overrides = nextOv;
}

export const COSTUME_TO_CHAR_FALLBACK = {
  152: 134, 153: 135, 154: 129, 155: 178, 156: 127, 157: 131, 158: 133, 159: 136,
  160: 130, 161: 132, 208: 137, 209: 138, 210: 140, 211: 139, 212: 141, 216: 145,
  253: 142, 261: 143, 262: 144, 263: 146, 264: 147, 269: 148, 270: 149, 277: 175,
  280: 176, 281: 177, 303: 242, 304: 245, 310: 178, 311: 179, 312: 180, 329: 187,
  375: 191, 377: 194, 380: 195, 381: 196, 386: 199, 387: 198, 396: 203, 397: 202,
  404: 205, 405: 206, 406: 207, 407: 208, 408: 209, 409: 210, 411: 211, 413: 212,
  426: 213, 431: 239, 455: 247, 456: 248, 465: 249, 466: 250, 467: 251, 468: 252,
  469: 253, 470: 254, 471: 255, 472: 256, 473: 257, 474: 258, 475: 259, 476: 260,
  477: 261, 478: 262, 479: 263, 480: 264, 481: 265, 482: 266, 483: 183, 484: 185,
  485: 186, 486: 187, 487: 210, 488: 190,
};

export function getCostumeToCharMap() {
  return {
    ...COSTUME_TO_CHAR_FALLBACK,
    ...(APP.DATA?.studioMeta?.costumeToChar || {}),
  };
}

export function escapeHtml(str) {
  return String(str ?? '')
    .replace(/&/g, '&amp;')
    .replace(/</g, '&lt;')
    .replace(/>/g, '&gt;')
    .replace(/"/g, '&quot;')
    .replace(/'/g, '&#39;');
}

let toastTimer = null;
export function showToast(msg, isError = false) {
  const el = document.getElementById('toast');
  if (!el) return;
  if (toastTimer) clearTimeout(toastTimer);
  el.textContent = String(msg ?? '');
  el.classList.toggle('error', Boolean(isError));
  el.style.display = 'block';
  toastTimer = setTimeout(() => {
    el.style.display = 'none';
  }, isError ? 4500 : 3000);
}

export function showSyncToast(res, successMsg) {
  const reloadFail = res?.serverReload && res.serverReload.ok === false;
  const liveFail = res?.liveSync && res.liveSync.ok === false;
  if (reloadFail || liveFail) {
    const errMsg = res?.serverReload?.error || res?.liveSync?.error || 'Server offline';
    showToast(`⚠️ Đã lưu nhưng Server Java :7551 chưa đồng bộ nóng: ${errMsg}`, true);
    return;
  }
  if (successMsg) showToast(successMsg);
}

export async function apiGet(url) {
  try {
    const r = await fetch(url);
    const data = await r.json();
    if (!r.ok) {
      showToast(`Lỗi HTTP ${r.status}: ${data?.error || url}`, true);
      return { ok: false, status: r.status, error: data?.error || `HTTP ${r.status}` };
    }
    return data;
  } catch (err) {
    showToast(`Lỗi kết nối ${url}: ${err?.message || err}`, true);
    return { ok: false, status: 0, error: String(err?.message || err) };
  }
}

export async function apiPost(url, payload) {
  try {
    const r = await fetch(url, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify(payload ?? {}),
    });
    const text = await r.text();
    let data = {};
    try { data = text ? JSON.parse(text) : {}; } catch { data = { ok: false, error: text }; }
    if (!r.ok || data?.ok === false) {
      const msg = data?.error || `HTTP ${r.status}`;
      showToast(r.status === 409 ? `⚠️ Xung đột dữ liệu (409): ${msg}` : `Lỗi ${url}: ${msg}`, true);
      return {
        ok: false,
        status: r.status,
        error: msg,
        conflict: Boolean(data?.conflict || r.status === 409),
        conflictKeys: data?.conflictKeys,
        overrides: data?.overrides,
        data,
      };
    }
    return data;
  } catch (err) {
    showToast(`Lỗi kết nối ${url}: ${err?.message || err}`, true);
    return { ok: false, status: 0, error: String(err?.message || err) };
  }
}

export function computeStandardMobHp(tplId, lv) {
  if (Number(tplId) === 20) return 10;
  if (Number(tplId) === 95) return 99999999;
  const s = Math.max(1, Math.min(80, Math.round(Number(lv) || 1)));
  if (s <= 15) return s * 300;
  if (s <= 30) return Math.round(5500 + (s - 16) * (14500 / 14));
  if (s <= 50) return Math.round(23000 + (s - 31) * (52000 / 19));
  if (s <= 65) return Math.round(85000 + (s - 51) * (115000 / 14));
  return Math.round(220000 + (s - 66) * (280000 / 14));
}

export function getDefaultItemInfo(itemId) {
  const info = APP.DATA?.studioMeta?.itemDefaults?.[String(itemId)];
  return info || null;
}

export function isEquipItem(it) {
  if (!it) return false;
  return (it.type >= 1 && it.type <= 6) || it.type === 17 || it.type === 27 || it.type === 34;
}

export function getCharIdleIcon(charDataId) {
  const cs = (APP.DATA?.charSets || []).find(s => s.id === Number(charDataId));
  const clip = cs?.clips?.idle || cs?.clips?.stand || (cs?.clips ? Object.values(cs.clips)[0] : null);
  return clip && clip.length ? clip[0] : null;
}

export function loadCachedImage(url, onLoadCb) {
  if (APP.imgCache.has(url)) return APP.imgCache.get(url);
  const im = new Image();
  if (onLoadCb) im.onload = onLoadCb;
  im.src = url;
  APP.imgCache.set(url, im);
  return im;
}

export function buildAllItemOptionsHtml(selectedOptId) {
  const raw = APP.DATA?.itemOptions;
  const allOpts = Array.isArray(raw)
    ? raw
    : Object.entries(raw || {}).map(([id, name]) => ({ id: Number(id), name }));
  return allOpts.map(o => {
    const cleanName = String(o.name || '').replace(/\[#[0-9a-fA-F]{6}\]/g, '').trim();
    const sel = Number(o.id) === Number(selectedOptId) ? 'selected' : '';
    return `<option value="${o.id}" ${sel}>#${o.id} · ${escapeHtml(cleanName)}</option>`;
  }).join('');
}

export const ITEM_TYPE_NAMES = {
  1: 'Áo',
  2: 'Quần',
  3: 'Găng',
  4: 'Giày',
  5: 'Phụ kiện',
  6: 'Cải trang',
  7: 'Ngọc/Đá',
  8: 'Sách KN',
  10: 'Tiêu hao',
  14: 'Đậu thần',
  17: 'Thú cưỡi / Ván bay',
  27: 'Giáp luyện tập',
  34: 'Linh hồn CT Đệ tử',
};
