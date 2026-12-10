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
};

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
  };
}

export function resetOverrideEntry(overridesPath, section, id) {
  const key = String(id ?? '').trim();
  const numId = Number(id);
  const ov = readOverrides(overridesPath);
  switch (section) {
    case 'boss':
      if (ov.bossConfigs) delete ov.bossConfigs[key];
      if (Array.isArray(ov.deletedBossIds) && Number.isFinite(numId)) {
        ov.deletedBossIds = ov.deletedBossIds.filter(x => x !== numId);
      }
      break;
    case 'skill':
      if (ov.skillExtras) delete ov.skillExtras[key];
      if (ov.skillCooldownMs) delete ov.skillCooldownMs[key];
      if (ov.bossSkillConfigs) delete ov.bossSkillConfigs[key];
      break;
    case 'item':
      if (ov.itemOptionConfigs) delete ov.itemOptionConfigs[key];
      break;
    case 'map':
      if (ov.mapMobs) delete ov.mapMobs[key];
      if (ov.mapNpcs) delete ov.mapNpcs[key];
      break;
    case 'shop':
      if (ov.shopPriceOverrides) delete ov.shopPriceOverrides[key];
      break;
    default:
      return { ok: false, error: `Invalid reset section: ${section}` };
  }
  writeOverrides(overridesPath, ov);
  return { ok: true, overrides: ov };
}
