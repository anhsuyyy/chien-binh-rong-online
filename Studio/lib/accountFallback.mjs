import fs from 'node:fs';
import path from 'node:path';

const PET_PLANETS = [4, 3, 1];
const PET_MELEE_POOL = [1, 38, 39];
const PET_BEAM_POOL = [33, 34, 35];
const PET_SPEC_POOL = [37, 3, 44];
const PET_ULT_POOL = [7, 43, 16];

function pickRandom(arr) {
  return arr[Math.floor(Math.random() * arr.length)];
}

function getPetSpeciesName(classId, isElite) {
  const earth = classId === 4 || classId === 5;
  const namek = classId === 3;
  if (isElite) return earth ? 'Pan' : (namek ? 'Seeker' : 'Kyabe');
  return earth ? 'Uub' : (namek ? 'Kagyu' : 'Tarble');
}

function defaultMeleeForClass(classId) {
  return (classId === 4 || classId === 5) ? 1 : (classId === 3 ? 38 : 39);
}

function isEquipType(type) {
  return (type >= 1 && type <= 6) || type === 17 || type === 27 || type === 34;
}

const FALLBACK_ACC_OPTS = {
  248: [[83, 2], [41, 3], [42, 3], [43, 3]],
  249: [[83, 4], [41, 6], [42, 6], [43, 6]],
  274: [[83, 6], [41, 9], [42, 9], [43, 9]],
  309: [[83, 8], [41, 12], [42, 12], [43, 12]],
};

const FALLBACK_MOUNT_OPTS = {
  213: [[19, 5], [27, 5], [28, 5]],
  179: [[19, 7], [27, 7], [28, 8], [20, 300], [21, 300]],
  217: [[19, 8], [27, 8], [89, 5], [20, 500], [21, 500]],
  272: [[19, 9], [27, 9], [28, 10], [89, 5]],
  446: [[19, 11], [27, 11], [28, 12], [20, 800], [21, 800]],
  451: [[19, 12], [27, 12], [28, 10], [25, 8], [21, 1000]],
  266: [[19, 13], [27, 13], [28, 15], [89, 8], [20, 1000], [21, 1000]],
  452: [[19, 14], [27, 14], [28, 12], [24, 8], [20, 1000]],
  453: [[19, 15], [27, 15], [28, 15], [89, 10], [20, 1200], [21, 1200]],
};

function mapOptPairs(arr) {
  if (!Array.isArray(arr) || !arr.length) return [];
  return arr.map(o => [Number(o.optId ?? o.id), Number(o.param || 0)]).filter(o => o[0] > 0 && (o[1] !== 0 || o[0] === 38));
}

function createFallbackEquipOpts(tpl, itemOptionConfigs, cachedItemDefaults) {
  const custom = mapOptPairs(itemOptionConfigs?.[String(tpl.id)]);
  if (custom.length) return custom;
  const cached = mapOptPairs(cachedItemDefaults?.[String(tpl.id)]?.options);
  if (cached.length) return cached;
  if (FALLBACK_ACC_OPTS[tpl.id]) return FALLBACK_ACC_OPTS[tpl.id].map(pair => [...pair]);
  if (FALLBACK_MOUNT_OPTS[tpl.id]) return FALLBACK_MOUNT_OPTS[tpl.id].map(pair => [...pair]);
  const lv = tpl.levelReq || 0;
  const tier = lv >= 50 ? 5 : lv >= 30 ? 4 : lv >= 20 ? 3 : lv >= 10 ? 2 : 1;
  switch (tpl.type) {
    case 1: return [[15, [30, 90, 200, 380, 650][tier - 1]]];
    case 2: return [[11, [1000, 4000, 10000, 20000, 35000][tier - 1]], [20, [100, 300, 700, 1400, 2500][tier - 1]]];
    case 3: return [[13, [45, 160, 420, 900, 1700][tier - 1]]];
    case 4: return [[12, [800, 3200, 8000, 16000, 28000][tier - 1]], [21, [100, 300, 700, 1400, 2500][tier - 1]]];
    case 5: return [[83, 2], [41, 3], [42, 3], [43, 3]];
    case 6: return [[41, 15], [42, 15], [43, 15]];
    case 17: return [[19, 5], [27, 5], [28, 5]];
    case 27: {
      if (tpl.id >= 432 && tpl.id <= 436) return [[11, 6000], [15, 150]];
      if (tpl.id === 221 || tpl.id === 449) return [[59, 20], [60, 20], [38, 0]];
      if (tpl.id === 220 || tpl.id === 450) return [[59, 30], [60, 30], [38, 0]];
      return [[59, 10], [60, 10], [38, 0]];
    }
    default: return [];
  }
}

function reconcilePetState(pet) {
  pet.level = Math.max(1, Math.min(80, Math.round(Number(pet.level || 1))));
  pet.statSystemV80 = true;
  pet.allocHpPts = Math.max(0, Math.round(Number(pet.allocHpPts || 0)));
  pet.allocKiPts = Math.max(0, Math.round(Number(pet.allocKiPts || 0)));
  pet.allocSdPts = Math.max(0, Math.round(Number(pet.allocSdPts || 0)));
  pet.allocDefPts = Math.max(0, Math.round(Number(pet.allocDefPts || 0)));
  pet.allocCritPts = Math.max(0, Math.round(Number(pet.allocCritPts || 0)));
  const maxFree = pet.level * 10;
  const spent = pet.allocHpPts + pet.allocKiPts + pet.allocSdPts + pet.allocDefPts + pet.allocCritPts;
  if (spent > maxFree) {
    const err = new Error(`Vượt ngân sách ${spent - maxFree} điểm Đệ tử (đã nhập ${spent} / tối đa ${maxFree} điểm ở Lv.${pet.level})!`);
    err.statusCode = 400;
    throw err;
  }
  pet.tiemNang = Math.max(0, maxFree - spent);
  pet.nroHpg = (pet.level + pet.allocHpPts) * 400;
  pet.nroMpg = (pet.level + pet.allocKiPts) * 400;
  pet.nroDameg = (pet.level + pet.allocSdPts) * 20;
  pet.nroDefg = (pet.level + pet.allocDefPts) * 2;
  pet.nroCritg = pet.level + pet.allocCritPts;
  pet.stamina = pet.stamina ?? 1000;
  pet.maxStamina = pet.maxStamina ?? 1000;

  if (!Array.isArray(pet.skillSlots) || pet.skillSlots.length < 4) {
    pet.skillSlots = [[defaultMeleeForClass(pet.classId), 1], [-1, 0], [-1, 0], [-1, 0]];
  }
  if (!PET_MELEE_POOL.includes(pet.skillSlots[0]?.[0])) {
    pet.skillSlots[0] = [defaultMeleeForClass(pet.classId), 1];
  }
  if (pet.level >= 10 && (!PET_BEAM_POOL.includes(pet.skillSlots[1]?.[0]))) {
    pet.skillSlots[1] = [pickRandom(PET_BEAM_POOL), 1];
  }
  if (pet.level >= 25 && (!PET_SPEC_POOL.includes(pet.skillSlots[2]?.[0]))) {
    pet.skillSlots[2] = [pickRandom(PET_SPEC_POOL), 1];
  }
  if (pet.level >= 40 && (!PET_ULT_POOL.includes(pet.skillSlots[3]?.[0]))) {
    pet.skillSlots[3] = [pickRandom(PET_ULT_POOL), 1];
  }
}

function buildFreshPet(isElite, existingBodyItems) {
  const cls = pickRandom(PET_PLANETS);
  const melee = defaultMeleeForClass(cls);
  const bodyItems = new Array(9).fill(null);
  if (Array.isArray(existingBodyItems)) {
    for (let i = 0; i < 9; i++) {
      const it = existingBodyItems[i];
      if (it && (i <= 4 || (i === 8 && it.id === 458))) bodyItems[i] = it;
    }
  }
  const pet = {
    exists: true,
    isElite: Boolean(isElite),
    name: `Đệ tử ${getPetSpeciesName(cls, isElite)}`,
    classId: cls,
    level: 1,
    exp: 0,
    tiemNang: 10,
    statSystemV80: true,
    allocHpPts: 0,
    allocKiPts: 0,
    allocSdPts: 0,
    allocDefPts: 0,
    allocCritPts: 0,
    nroHpg: 400,
    nroMpg: 400,
    nroDameg: 20,
    nroDefg: 2,
    nroCritg: 1,
    stamina: 1000,
    maxStamina: 1000,
    status: 0,
    fusionType: 0,
    fusionUntilMs: 0,
    fusionRemMs: 0,
    luongLongCdRemMs: 0,
    bodyItems,
    skillSlots: [[melee, 1], [-1, 0], [-1, 0], [-1, 0]],
  };
  reconcilePetState(pet);
  return pet;
}

export function sanitizeAccountForClient(acc) {
  if (!acc || typeof acc !== 'object') return acc;
  const { password, password2, ...safe } = acc;
  return safe;
}

export function readAccounts(playersDir) {
  if (!fs.existsSync(playersDir)) return [];
  return fs.readdirSync(playersDir)
    .filter(f => f.endsWith('.json'))
    .map(f => {
      try { return sanitizeAccountForClient(JSON.parse(fs.readFileSync(path.join(playersDir, f), 'utf8'))); }
      catch { return null; }
    })
    .filter(Boolean);
}

export function applyAccountFallback(accPath, body, itemsMap, itemOptionConfigs, cachedItemDefaults = null) {
  const acc = JSON.parse(fs.readFileSync(accPath, 'utf8'));
  const prevLevel = Math.max(1, Math.min(80, Math.round(Number(acc.level || 1))));
  const prevPetLevel = Math.max(1, Math.min(80, Math.round(Number(acc.pet?.level || 1))));
  const intFields = [
    'level', 'allocHpPts', 'allocKiPts', 'allocSdPts', 'allocDefPts',
    'allocCritPts', 'gold', 'gem', 'mapId', 'mainQuestId',
  ];
  for (const k of intFields) {
    if (body[k] !== undefined && body[k] !== null && Number.isFinite(Number(body[k]))) {
      acc[k] = Math.max(0, Math.round(Number(body[k])));
    }
  }
  acc.level = Math.max(1, Math.min(80, Number(acc.level || 1)));
  if (acc.level !== prevLevel) {
    acc.exp = 0;
  }
  if (body.mapId !== undefined) {
    acc.mapId = Math.max(1, Math.min(71, Number(acc.mapId || 8)));
  }
  if (body.mainQuestId !== undefined) {
    acc.mainQuestId = Math.max(1, Number(acc.mainQuestId || 1));
  }
  acc.statSystemV80 = true;
  acc.nroStatsInitialized = true;
  acc.allocHpPts = Math.max(0, Number(acc.allocHpPts || 0));
  acc.allocKiPts = Math.max(0, Number(acc.allocKiPts || 0));
  acc.allocSdPts = Math.max(0, Number(acc.allocSdPts || 0));
  acc.allocDefPts = Math.max(0, Number(acc.allocDefPts || 0));
  acc.allocCritPts = Math.max(0, Number(acc.allocCritPts || 0));
  const budget = acc.level * 10;
  const spent = acc.allocHpPts + acc.allocKiPts + acc.allocSdPts + acc.allocDefPts + acc.allocCritPts;
  if (spent > budget) {
    const err = new Error(`Vượt ngân sách ${spent - budget} điểm nhân vật (đã nhập ${spent} / tối đa ${budget} điểm ở Lv.${acc.level})!`);
    err.statusCode = 400;
    throw err;
  }
  acc.tiemNang = Math.max(0, budget - spent);
  acc.nroHpg = (acc.level + acc.allocHpPts) * 400;
  acc.nroMpg = (acc.level + acc.allocKiPts) * 400;
  acc.nroDameg = (acc.level + acc.allocSdPts) * 20;
  acc.nroDefg = (acc.level + acc.allocDefPts) * 2;
  acc.nroCritg = acc.level + acc.allocCritPts;

  if (typeof body.name === 'string' && body.name.trim()) {
    acc.name = body.name.trim();
  }

  let freshPetGranted = false;
  if (body.petAction === 'grantNormal' || body.petAction === 'grantElite') {
    acc.pet = buildFreshPet(body.petAction === 'grantElite', acc.pet?.bodyItems);
    freshPetGranted = true;
  } else if (body.petAction === 'levelUp40') {
    if (!acc.pet || !acc.pet.exists) {
      acc.pet = buildFreshPet(false, acc.pet?.bodyItems);
      freshPetGranted = true;
    }
    acc.pet.level = Math.max(40, Number(acc.pet.level || 1));
    if (!freshPetGranted && acc.pet.level !== prevPetLevel) acc.pet.exp = 0;
    reconcilePetState(acc.pet);
  }

  if (body.petEdit && typeof body.petEdit === 'object' && acc.pet && acc.pet.exists) {
    const pe = body.petEdit;
    if (typeof pe.name === 'string' && pe.name.trim()) acc.pet.name = pe.name.trim();
    if (pe.level != null && Number.isFinite(Number(pe.level))) {
      acc.pet.level = Math.max(1, Math.min(80, Math.round(Number(pe.level))));
      if (!freshPetGranted && acc.pet.level !== prevPetLevel) acc.pet.exp = 0;
    }
    if (pe.status != null && Number.isFinite(Number(pe.status))) {
      const st = Math.max(0, Math.min(4, Math.round(Number(pe.status))));
      acc.pet.status = st;
      if (st < 4) {
        acc.pet.fusionType = 0;
        acc.pet.fusionUntilMs = 0;
        acc.pet.fusionRemMs = 0;
      } else if (!acc.pet.fusionType) {
        acc.pet.fusionType = 1;
        acc.pet.fusionRemMs = 600000;
      }
    }
    for (const k of ['allocHpPts', 'allocKiPts', 'allocSdPts', 'allocDefPts', 'allocCritPts']) {
      if (pe[k] != null && Number.isFinite(Number(pe[k]))) {
        acc.pet[k] = Math.max(0, Math.round(Number(pe[k])));
      }
    }
    reconcilePetState(acc.pet);
  }

  if (Array.isArray(body.addItems) && body.addItems.length) {
    if (!Array.isArray(acc.bagItems)) acc.bagItems = new Array(40).fill(null);
    while (acc.bagItems.length < 40) acc.bagItems.push(null);
    for (const it of body.addItems) {
      const tid = Number(it.id);
      if (!(tid > 0)) continue;
      const tpl = itemsMap?.get(tid);
      const equip = tpl ? isEquipType(tpl.type) : false;
      const qty = equip ? 1 : Math.max(1, Math.round(Number(it.qty || 1)));
      let opts = Array.isArray(it.options)
        ? it.options.map(o => [Number(o.optId ?? o.id), Number(o.param || 0)]).filter(o => o[0] > 0 && (o[1] !== 0 || o[0] === 38))
        : [];
      if (equip && !opts.length && tpl) {
        opts = createFallbackEquipOpts(tpl, itemOptionConfigs, cachedItemDefaults);
      }
      const emptyIdx = acc.bagItems.findIndex(x => x == null);
      if (emptyIdx < 0) {
        const err = new Error('Hành trang tài khoản đã đầy (40/40 ô)!');
        err.statusCode = 400;
        throw err;
      }
      const entry = { id: tid, q: qty, opts };
      if (it.tradeLocked === true) entry.locked = true;
      acc.bagItems[emptyIdx] = entry;
    }
  }

  fs.writeFileSync(accPath, JSON.stringify(acc, null, 2), 'utf8');
  return sanitizeAccountForClient(acc);
}
