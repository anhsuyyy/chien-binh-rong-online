import fs from 'node:fs';
import path from 'node:path';

export const BOSS_SKILL_ENGINE_IDS = new Set([
  36, 2, 5, 6, 8, 10, 11, 13, 14, 15, 17, 19, 20, 21, 23, 25, 26, 48, 49,
]);

export const DEPRECATED_PLAYER_SKILL_IDS = new Set([4, 24, 27]);

export const DEFAULT_OVERRIDES = {
  unlockAllSkillsMax: false,
  unlockAllMaps: false,
  cooldownScale: 1.0,
  expMultiplier: 1.0,
  dropMultiplier: 1.0,
  classSkills: {
    '1': [39, 35, 37, 7, 12, 16, 46, 47, 28],
    '2': [39, 35, 37, 7, 12, 16, 46, 47, 29],
    '3': [38, 34, 44, 18, 22, 43, 45, 16, 32],
    '4': [1, 33, 3, 40, 9, 16, 41, 42, 30],
    '5': [1, 33, 3, 40, 9, 16, 41, 42, 31],
  },
  skillCooldownMs: {},
  skillExtras: {},
  bossSkillConfigs: {},
  itemOptionConfigs: {},
  bossConfigs: {},
  deletedBossIds: [],
  mapMobs: {},
  mapNpcs: {},
  shopPriceOverrides: {},
  skillOriginals: {},
  _studioMeta: { rev: 0, entryRevs: {} },
};

function sanitizeStudioMeta(raw) {
  const rev = Math.max(0, Math.round(Number(raw?.rev ?? 0)) || 0);
  const entryRevs = {};
  if (raw?.entryRevs && typeof raw.entryRevs === 'object') {
    for (const [k, v] of Object.entries(raw.entryRevs)) {
      const key = String(k || '').trim();
      const num = Math.max(0, Math.round(Number(v ?? 0)) || 0);
      if (key && num > 0) entryRevs[key] = num;
    }
  }
  return { rev, entryRevs };
}

function sanitizeSkillOriginals(raw) {
  if (!raw || typeof raw !== 'object' || Array.isArray(raw)) return {};
  return structuredClone(raw);
}

function bumpMetaRevs(ov, keys = []) {
  ov._studioMeta = sanitizeStudioMeta(ov._studioMeta);
  ov._studioMeta.rev += 1;
  for (const key of keys) {
    if (key) ov._studioMeta.entryRevs[key] = Number(ov._studioMeta.entryRevs[key] || 0) + 1;
  }
}

export function sanitizeClassSkillsMap(rawMap) {
  const merged = { ...DEFAULT_OVERRIDES.classSkills, ...(rawMap || {}) };
  const clean = {};
  for (const [k, arr] of Object.entries(merged)) {
    const filtered = Array.isArray(arr)
      ? arr.map(Number).filter(sid => sid > 0 && !BOSS_SKILL_ENGINE_IDS.has(sid) && !DEPRECATED_PLAYER_SKILL_IDS.has(sid))
      : [];
    clean[k] = filtered.length ? filtered : [...(DEFAULT_OVERRIDES.classSkills[k] || DEFAULT_OVERRIDES.classSkills['1'])];
  }
  return clean;
}

export function sanitizeShopPriceOverrides(rawMap) {
  if (!rawMap || typeof rawMap !== 'object') return {};
  const out = {};
  for (const [k, val] of Object.entries(rawMap)) {
    const id = String(k || '').trim();
    if (!id || !val || typeof val !== 'object') continue;
    const entry = {};
    const rawGold = (val.gold !== undefined && val.gold !== null && val.gold !== '') ? val.gold : val.goldPrice;
    if (rawGold !== undefined && rawGold !== null && rawGold !== '') {
      const g = Math.round(Number(rawGold));
      if (Number.isFinite(g) && g >= -1) entry.gold = g;
    }
    const rawGem = (val.gem !== undefined && val.gem !== null && val.gem !== '') ? val.gem : val.gemPrice;
    if (rawGem !== undefined && rawGem !== null && rawGem !== '') {
      const m = Math.round(Number(rawGem));
      if (Number.isFinite(m) && m >= -1) entry.gem = m;
    }
    if ((entry.gold !== undefined && entry.gold >= 0) || (entry.gem !== undefined && entry.gem >= 0)) {
      out[id] = {
        gold: entry.gold !== undefined ? entry.gold : -1,
        gem: entry.gem !== undefined ? entry.gem : -1,
      };
    }
  }
  return out;
}

export function readOverrides(overridesPath) {
  if (!fs.existsSync(overridesPath)) return structuredClone(DEFAULT_OVERRIDES);
  try {
    const saved = JSON.parse(fs.readFileSync(overridesPath, 'utf8'));
    return {
      unlockAllSkillsMax: Boolean(saved.unlockAllSkillsMax ?? false),
      unlockAllMaps: Boolean(saved.unlockAllMaps ?? false),
      cooldownScale: Number(saved.cooldownScale ?? 1.0),
      expMultiplier: Number(saved.expMultiplier ?? 1.0),
      dropMultiplier: Number(saved.dropMultiplier ?? 1.0),
      classSkills: sanitizeClassSkillsMap(saved.classSkills),
      skillCooldownMs: { ...(saved.skillCooldownMs || {}) },
      skillExtras: { ...(saved.skillExtras || {}) },
      bossSkillConfigs: { ...(saved.bossSkillConfigs || {}) },
      itemOptionConfigs: { ...(saved.itemOptionConfigs || {}) },
      bossConfigs: { ...(saved.bossConfigs || {}) },
      deletedBossIds: Array.isArray(saved.deletedBossIds) ? saved.deletedBossIds.map(Number).filter(Boolean) : [],
      mapMobs: { ...(saved.mapMobs || {}) },
      mapNpcs: { ...(saved.mapNpcs || {}) },
      shopPriceOverrides: sanitizeShopPriceOverrides(saved.shopPriceOverrides),
      skillOriginals: sanitizeSkillOriginals(saved.skillOriginals),
      _studioMeta: sanitizeStudioMeta(saved._studioMeta),
    };
  } catch {
    return structuredClone(DEFAULT_OVERRIDES);
  }
}

export function writeOverrides(overridesPath, data) {
  fs.mkdirSync(path.dirname(overridesPath), { recursive: true });
  fs.writeFileSync(overridesPath, JSON.stringify(data, null, 2), 'utf8');
}

export function mergeOverrides(prev, body) {
  return {
    unlockAllSkillsMax: Boolean(body.unlockAllSkillsMax ?? prev.unlockAllSkillsMax),
    unlockAllMaps: Boolean(body.unlockAllMaps ?? prev.unlockAllMaps),
    cooldownScale: Math.max(0.05, Number(body.cooldownScale ?? prev.cooldownScale ?? 1.0)),
    expMultiplier: Math.max(0.1, Number(body.expMultiplier ?? prev.expMultiplier ?? 1.0)),
    dropMultiplier: Math.max(0.1, Number(body.dropMultiplier ?? prev.dropMultiplier ?? 1.0)),
    classSkills: sanitizeClassSkillsMap(body.classSkills ?? prev.classSkills),
    skillCooldownMs: body.skillCooldownMs ?? prev.skillCooldownMs ?? {},
    skillExtras: body.skillExtras ?? prev.skillExtras ?? {},
    bossSkillConfigs: body.bossSkillConfigs ?? prev.bossSkillConfigs ?? {},
    itemOptionConfigs: body.itemOptionConfigs ?? prev.itemOptionConfigs ?? {},
    bossConfigs: body.bossConfigs ?? prev.bossConfigs ?? {},
    deletedBossIds: Array.isArray(body.deletedBossIds)
      ? body.deletedBossIds.map(Number).filter(Boolean)
      : (prev.deletedBossIds || []),
    mapMobs: body.mapMobs ?? prev.mapMobs ?? {},
    mapNpcs: body.mapNpcs ?? prev.mapNpcs ?? {},
    shopPriceOverrides: sanitizeShopPriceOverrides(body.shopPriceOverrides ?? prev.shopPriceOverrides),
    skillOriginals: sanitizeSkillOriginals(body.skillOriginals ?? prev.skillOriginals),
    _studioMeta: {
      ...sanitizeStudioMeta(prev._studioMeta),
      rev: sanitizeStudioMeta(prev._studioMeta).rev + 1,
    },
  };
}

export function applyScopedPatch(prev, reqBody) {
  const base = prev ? structuredClone(prev) : structuredClone(DEFAULT_OVERRIDES);
  base._studioMeta = sanitizeStudioMeta(base._studioMeta);
  base.skillOriginals = sanitizeSkillOriginals(base.skillOriginals);
  if (!reqBody || !reqBody.patch || typeof reqBody.patch !== 'object') {
    return { ok: true, overrides: mergeOverrides(base, reqBody || {}) };
  }

  const patch = reqBody.patch;
  const baseRevs = (reqBody.baseRevs && typeof reqBody.baseRevs === 'object') ? reqBody.baseRevs : {};
  const next = structuredClone(base);
  const touched = new Set();
  const touch = k => { if (k) touched.add(k); };

  if (patch.unlockAllSkillsMax !== undefined) { next.unlockAllSkillsMax = Boolean(patch.unlockAllSkillsMax); touch('global:unlockAllSkillsMax'); }
  if (patch.unlockAllMaps !== undefined) { next.unlockAllMaps = Boolean(patch.unlockAllMaps); touch('global:unlockAllMaps'); }
  if (patch.cooldownScale !== undefined && Number.isFinite(Number(patch.cooldownScale))) {
    next.cooldownScale = Math.max(0.05, Number(patch.cooldownScale));
    touch('global:cooldownScale');
  }
  if (patch.expMultiplier !== undefined && Number.isFinite(Number(patch.expMultiplier))) {
    next.expMultiplier = Math.max(0.1, Number(patch.expMultiplier));
    touch('global:expMultiplier');
  }
  if (patch.dropMultiplier !== undefined && Number.isFinite(Number(patch.dropMultiplier))) {
    next.dropMultiplier = Math.max(0.1, Number(patch.dropMultiplier));
    touch('global:dropMultiplier');
  }

  if (patch.classSkills && typeof patch.classSkills === 'object') {
    const sanitized = sanitizeClassSkillsMap({ ...(next.classSkills || {}), ...patch.classSkills });
    if (!next.classSkills) next.classSkills = {};
    for (const rawCid of Object.keys(patch.classSkills)) {
      const cid = String(rawCid || '').trim();
      if (!cid) continue;
      next.classSkills[cid] = sanitized[cid];
      touch(`classSkills:${cid}`);
    }
  }

  if (patch.bossConfigs && typeof patch.bossConfigs === 'object') {
    if (!next.bossConfigs) next.bossConfigs = {};
    for (const [rawId, val] of Object.entries(patch.bossConfigs)) {
      const bid = String(rawId || '').trim();
      if (!bid) continue;
      if (val === null || val === undefined) delete next.bossConfigs[bid];
      else next.bossConfigs[bid] = structuredClone(val);
      touch(`boss:${bid}`);
    }
  }

  if (patch.deletedBossIdsPatch && typeof patch.deletedBossIdsPatch === 'object') {
    const delSet = new Set((next.deletedBossIds || []).map(Number).filter(Boolean));
    for (const rawBid of (patch.deletedBossIdsPatch.add || [])) {
      const bid = Number(rawBid);
      if (bid > 0) { delSet.add(bid); touch(`boss:${bid}`); }
    }
    for (const rawBid of (patch.deletedBossIdsPatch.remove || [])) {
      const bid = Number(rawBid);
      if (bid > 0) { delSet.delete(bid); touch(`boss:${bid}`); }
    }
    next.deletedBossIds = [...delSet];
  }

  for (const [field, prefix] of [['mapMobs', 'mapMobs'], ['mapNpcs', 'mapNpcs']]) {
    if (patch[field] && typeof patch[field] === 'object') {
      if (!next[field]) next[field] = {};
      for (const [rawMid, val] of Object.entries(patch[field])) {
        const mid = String(rawMid || '').trim();
        if (!mid) continue;
        if (val === null || val === undefined) delete next[field][mid];
        else next[field][mid] = structuredClone(val);
        touch(`${prefix}:${mid}`);
      }
    }
  }

  if (patch.shopPriceOverrides && typeof patch.shopPriceOverrides === 'object') {
    if (!next.shopPriceOverrides) next.shopPriceOverrides = {};
    for (const [rawId, val] of Object.entries(patch.shopPriceOverrides)) {
      const id = String(rawId || '').trim();
      if (!id) continue;
      if (val === null || val === undefined) {
        delete next.shopPriceOverrides[id];
      } else {
        const sanitized = sanitizeShopPriceOverrides({ [id]: val });
        if (sanitized[id]) next.shopPriceOverrides[id] = sanitized[id];
        else delete next.shopPriceOverrides[id];
      }
      touch(`shop:${id}`);
    }
  }

  if (patch.itemOptionConfigs && typeof patch.itemOptionConfigs === 'object') {
    if (!next.itemOptionConfigs) next.itemOptionConfigs = {};
    for (const [rawId, val] of Object.entries(patch.itemOptionConfigs)) {
      const id = String(rawId || '').trim();
      if (!id) continue;
      if (val === null || val === undefined || (Array.isArray(val) && val.length === 0)) {
        delete next.itemOptionConfigs[id];
      } else {
        next.itemOptionConfigs[id] = structuredClone(val);
      }
      touch(`item:${id}`);
    }
  }

  const conflictKeys = [];
  for (const key of touched) {
    if (Object.prototype.hasOwnProperty.call(baseRevs, key) && baseRevs[key] !== undefined && baseRevs[key] !== null) {
      const curRev = Number(base._studioMeta?.entryRevs?.[key] ?? 0);
      if (Number(baseRevs[key]) !== curRev) conflictKeys.push(key);
    }
  }
  if (conflictKeys.length > 0) {
    return {
      ok: false,
      status: 409,
      conflict: true,
      conflictKeys,
      error: `Xung đột cấu hình: mục [${conflictKeys.join(', ')}] vừa được tab/admin khác chỉnh sửa trước đó. Hãy tải lại trang để cập nhật bản mới nhất trước khi lưu!`,
      overrides: prev,
    };
  }

  bumpMetaRevs(next, touched);
  return { ok: true, overrides: next };
}

export function resetOverrideEntry(overridesPath, section, id) {
  const key = String(id ?? '').trim();
  const numId = Number(id);
  const ov = readOverrides(overridesPath);
  const touched = [];
  switch (section) {
    case 'boss':
      if (ov.bossConfigs) delete ov.bossConfigs[key];
      if (Array.isArray(ov.deletedBossIds) && Number.isFinite(numId)) {
        ov.deletedBossIds = ov.deletedBossIds.filter(x => x !== numId);
      }
      touched.push(`boss:${key}`);
      break;
    case 'skill':
      if (ov.skillExtras) delete ov.skillExtras[key];
      if (ov.skillCooldownMs) delete ov.skillCooldownMs[key];
      if (ov.bossSkillConfigs) delete ov.bossSkillConfigs[key];
      touched.push(`skill:${key}`);
      break;
    case 'item':
      if (ov.itemOptionConfigs) delete ov.itemOptionConfigs[key];
      touched.push(`item:${key}`);
      break;
    case 'map':
      if (ov.mapMobs) delete ov.mapMobs[key];
      if (ov.mapNpcs) delete ov.mapNpcs[key];
      touched.push(`mapMobs:${key}`, `mapNpcs:${key}`);
      break;
    case 'shop':
      if (ov.shopPriceOverrides) delete ov.shopPriceOverrides[key];
      touched.push(`shop:${key}`);
      break;
    default:
      return { ok: false, error: `Invalid reset section: ${section}` };
  }
  bumpMetaRevs(ov, touched);
  writeOverrides(overridesPath, ov);
  return { ok: true, overrides: ov };
}
