import http from 'node:http';
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';
import { spawn } from 'node:child_process';
import {
  JavaDataReader,
  parseVersionMap,
  patchVersionMapBuffer,
  parseAnimationSets,
  parseVersionSkill,
  serializeVersionSkill,
  formatSkillLevelDescription,
} from './lib/binaryParser.mjs';

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const ROOT_DIR = path.resolve(__dirname, '..');
const ASSETS_GAME_DIR = path.join(ROOT_DIR, 'Assets_Game');
const SERVER_DIR = path.join(ROOT_DIR, 'Server');
const VERSIONS_DIR = path.join(SERVER_DIR, 'data', 'versions');
const OVERRIDES_PATH = path.join(SERVER_DIR, 'data', 'studio-overrides.json');
const PLAYERS_DIR = path.join(SERVER_DIR, 'data', 'players');
const PUBLIC_DIR = path.join(__dirname, 'public');

const PORT = Number(process.env.TLR_STUDIO_PORT || 18888);
const GAME_HTTP_URL = 'http://127.0.0.1:7551';

// Direct virtual-path index over Assets_Game/ (zero Server/resources or Client/resources needed!)
let assetsVirtualMap = new Map();
let lastAssetsScanMs = 0;

function scanAssetsGame(force = false) {
  const now = Date.now();
  if (assetsVirtualMap.size > 0 && !force) return;
  if (force && now - lastAssetsScanMs < 1500) return;
  lastAssetsScanMs = now;
  const next = new Map();
  function walk(dir, relPrefix) {
    let entries;
    try { entries = fs.readdirSync(dir, { withFileTypes: true }); } catch { return; }
    for (const ent of entries) {
      if (ent.name.startsWith('.')) continue;
      const full = path.join(dir, ent.name);
      const rel = relPrefix ? `${relPrefix}/${ent.name}` : ent.name;
      if (ent.isDirectory()) {
        walk(full, rel);
        continue;
      }
      const low = ent.name.toLowerCase();
      if (low.endsWith('.json') || low.endsWith('.txt') || low.endsWith('.md')) continue;
      if (rel.startsWith('07_Giao_Dien_He_Thong/01_Khung_Giao_Dien_MainImg/')) {
        next.set('images/' + rel.slice('07_Giao_Dien_He_Thong/01_Khung_Giao_Dien_MainImg/'.length), full);
      } else if (rel.startsWith('06_Ban_Do_Map/') && low.endsWith('.png')) {
        next.set('map/backgrounds/' + ent.name, full);
      } else if (low.endsWith('.png') && /^\d+$/.test(ent.name.slice(0, -4))) {
        next.set('icon/' + ent.name, full);
      }
    }
  }
  if (fs.existsSync(ASSETS_GAME_DIR)) walk(ASSETS_GAME_DIR, '');
  assetsVirtualMap = next;
}

// Decrypt setup102 41-byte UUID XOR PNG on the fly!
const pngCache = new Map();
function decryptTlrPng(buf) {
  if (buf.length >= 8 && buf[0] === 0x89 && buf[1] === 0x50 && buf[2] === 0x4e && buf[3] === 0x47) {
    return buf;
  }
  const keyLen = buf[0];
  const origLen = buf.readInt32BE(1);
  if (1 + 4 + keyLen + origLen !== buf.length) return buf;
  const out = Buffer.allocUnsafe(origLen);
  for (let i = 0; i < origLen; i++) {
    out[i] = buf[5 + keyLen + i] ^ buf[5 + (i % keyLen)];
  }
  return out;
}

function getDecryptedPng(relPath) {
  relPath = String(relPath || '').replace(/\\/g, '/').replace(/^\/+/, '');
  const mLegacy = /^icon\/(\d{1,5})\.png$/i.exec(relPath);
  if (mLegacy) {
    relPath = `icon/${700000 + Number(mLegacy[1])}.png`;
  }
  scanAssetsGame(false);
  let diskFull = assetsVirtualMap.get(relPath);
  if (!diskFull || !fs.existsSync(diskFull)) {
    scanAssetsGame(true);
    diskFull = assetsVirtualMap.get(relPath);
  }
  if (!diskFull || !fs.existsSync(diskFull)) return null;
  const stat = fs.statSync(diskFull);
  const cacheKey = `ag:${relPath}:${stat.mtimeMs}:${stat.size}`;
  if (pngCache.has(cacheKey)) return pngCache.get(cacheKey);
  const dec = decryptTlrPng(fs.readFileSync(diskFull));
  if (pngCache.size > 1500) pngCache.delete(pngCache.keys().next().value);
  pngCache.set(cacheKey, dec);
  return dec;
}

function parseResourcesClassesAndStats(filePath) {
  const r = new JavaDataReader(fs.readFileSync(filePath));
  const version = r.readInt();
  const verStr = r.readUTF();
  const sc = r.readByte();
  const stats = [];
  for (let i = 0; i < sc; i++) {
    stats.push({ id: r.readByte(), name: r.readUTF(), iconId: r.readInt(), desc: r.readUTF() });
  }
  const cc = r.readByte();
  const classes = [];
  for (let i = 0; i < cc; i++) {
    const id = r.readByte();
    const name = r.readUTF();
    const avatarIcon = parseInt(r.readUTF(), 10) || 100200;
    const baseModelId = r.readInt();
    const gc = r.readInt();
    for (let g = 0; g < gc; g++) {
      r.readByte();
      const tc = r.readByte() & 0xff;
      for (let t = 0; t < tc; t++) { r.readByte(); r.readInt(); r.readInt(); r.readUTF(); }
    }
    classes.push({ id, name, avatarIcon, baseModelId });
  }
  return { version, verStr, stats, classes };
}

function parseVersionItem(filePath) {
  const r = new JavaDataReader(fs.readFileSync(filePath));
  const itemVersion = r.readInt();
  const count = r.readInt();
  const items = [];
  for (let i = 0; i < count; i++) {
    items.push({
      id: r.readInt(),
      type: r.readInt(),
      classId: r.readInt(),
      name: r.readUTF(),
      desc: r.readUTF(),
      iconId: r.readInt(),
      maxStack: r.readInt(),
      isUpToUp: r.readBoolean(),
      levelReq: r.readInt(),
    });
  }
  const oc = r.readInt();
  const options = [];
  for (let i = 0; i < oc; i++) options.push({ id: r.readInt(), name: r.readUTF() });
  const cc = r.readInt();
  const categories = [];
  for (let i = 0; i < cc; i++) {
    categories.push({
      id: r.readInt(),
      name: r.readUTF(),
      bodyPart: r.readByte(),
      equipSlot: r.readByte(),
      isEquip: r.readBoolean(),
    });
  }
  return { itemVersion, items, options, categories };
}

const BOSS_SKILL_ENGINE_IDS = new Set([36, 2, 5, 6, 8, 10, 11, 13, 14, 15, 17, 19, 20, 21, 23, 25, 26, 48, 49]);
const DEPRECATED_PLAYER_SKILL_IDS = new Set([24, 27]);

const DEFAULT_OVERRIDES = {
  unlockAllSkillsMax: false,
  unlockAllMaps: false,
  cooldownScale: 1.0,
  expMultiplier: 1.0,
  dropMultiplier: 1.0,
  classSkills: {
    '1': [39, 35, 37, 7, 12, 16, 46, 47, 4, 28],
    '2': [39, 35, 37, 7, 12, 16, 46, 47, 4, 29],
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
};

function sanitizeClassSkillsMap(rawMap) {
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

function readOverrides() {
  if (!fs.existsSync(OVERRIDES_PATH)) return structuredClone(DEFAULT_OVERRIDES);
  try {
    const saved = JSON.parse(fs.readFileSync(OVERRIDES_PATH, 'utf8'));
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
    };
  } catch {
    return structuredClone(DEFAULT_OVERRIDES);
  }
}

function writeOverrides(data) {
  fs.mkdirSync(path.dirname(OVERRIDES_PATH), { recursive: true });
  fs.writeFileSync(OVERRIDES_PATH, JSON.stringify(data, null, 2), 'utf8');
}

console.log('[TLR Studio] Loading binary tables (mtime-aware hot reload enabled)...');
const tableCache = new Map();
function loadMtimeCached(filePath, parserFn) {
  const stat = fs.statSync(filePath);
  const key = `${stat.mtimeMs}:${stat.size}`;
  const prev = tableCache.get(filePath);
  if (prev && prev.key === key) return prev.data;
  const data = parserFn(filePath);
  tableCache.set(filePath, { key, data });
  return data;
}
const getResMeta = () => loadMtimeCached(path.join(VERSIONS_DIR, 'version_resources'), parseResourcesClassesAndStats);
const getItemData = () => loadMtimeCached(path.join(VERSIONS_DIR, 'version_item'), parseVersionItem);
const getMapData = () => loadMtimeCached(path.join(VERSIONS_DIR, 'version_map'), parseVersionMap);
const getSkillData = () => loadMtimeCached(path.join(VERSIONS_DIR, 'version_skill'), parseVersionSkill);
const getCharData = () => loadMtimeCached(path.join(VERSIONS_DIR, 'version_character'), p => parseAnimationSets(p, false));
const getMobData = () => loadMtimeCached(path.join(VERSIONS_DIR, 'version_mob'), p => parseAnimationSets(p, false));
getSkillData();

function readAccounts() {
  if (!fs.existsSync(PLAYERS_DIR)) return [];
  return fs.readdirSync(PLAYERS_DIR)
    .filter(f => f.endsWith('.json'))
    .map(f => {
      try { return JSON.parse(fs.readFileSync(path.join(PLAYERS_DIR, f), 'utf8')); }
      catch { return null; }
    })
    .filter(Boolean);
}

function sendJson(res, status, obj) {
  const body = JSON.stringify(obj);
  res.writeHead(status, {
    'Content-Type': 'application/json; charset=utf-8',
    'Cache-Control': 'no-store',
  });
  res.end(body);
}

function readJsonBody(req) {
  return new Promise((resolve, reject) => {
    let raw = '';
    req.on('data', chunk => { raw += chunk; });
    req.on('end', () => {
      try { resolve(raw ? JSON.parse(raw) : {}); }
      catch (e) { reject(e); }
    });
    req.on('error', reject);
  });
}

const server = http.createServer(async (req, res) => {
  const url = new URL(req.url, `http://${req.headers.host}`);
  const pathname = decodeURIComponent(url.pathname);

  // 1. Decrypted PNG endpoints from Client/resources
  if (pathname.startsWith('/res/icon/')) {
    const file = pathname.slice('/res/icon/'.length);
    const buf = getDecryptedPng('icon/' + file);
    if (!buf) { res.writeHead(404); res.end(); return; }
    res.writeHead(200, { 'Content-Type': 'image/png', 'Cache-Control': 'public, max-age=3600' });
    res.end(buf);
    return;
  }
  if (pathname.startsWith('/res/bg/')) {
    const file = pathname.slice('/res/bg/'.length);
    const rel = file.endsWith('.png') ? `map/backgrounds/${file}` : `map/backgrounds/${file}.png`;
    const buf = getDecryptedPng(rel);
    if (!buf) { res.writeHead(404); res.end(); return; }
    res.writeHead(200, { 'Content-Type': 'image/png', 'Cache-Control': 'public, max-age=3600' });
    res.end(buf);
    return;
  }

  // 2. Bootstrap all data + overrides + live world spawns + server health (always fresh mtime-checked!)
  if (pathname === '/api/bootstrap' && req.method === 'GET') {
    const resMeta = getResMeta();
    const itemData = getItemData();
    const mapData = getMapData();
    const skillData = getSkillData();
    const charData = getCharData();
    const mobData = getMobData();
    let serverStatus = { ok: false };
    let worldSpawns = { ok: false, maps: {}, bosses: [] };
    try {
      const [r1, r2] = await Promise.all([
        fetch(`${GAME_HTTP_URL}/api/status`),
        fetch(`${GAME_HTTP_URL}/api/world-spawns`),
      ]);
      if (r1.ok) serverStatus = await r1.json();
      if (r2.ok) worldSpawns = await r2.json();
    } catch {}
    sendJson(res, 200, {
      versions: {
        resources: resMeta.version,
        item: itemData.itemVersion,
        map: mapData.mapVersion,
        skill: skillData.skillVersion,
        character: charData.version,
        mob: mobData.version,
      },
      classes: resMeta.classes,
      stats: resMeta.stats,
      skills: skillData.skills,
      skillEffects: skillData.skillEffects,
      items: itemData.items,
      itemCategories: itemData.categories,
      itemOptions: itemData.options,
      maps: mapData.maps,
      mobTemplates: mapData.mobTemplates,
      mobSets: mobData.sets,
      npcs: mapData.npcTemplates,
      charSets: charData.sets,
      overrides: readOverrides(),
      worldSpawns,
      accounts: readAccounts(),
      serverStatus,
    });
    return;
  }

  if (pathname === '/api/world-spawns' && req.method === 'GET') {
    try {
      const r = await fetch(`${GAME_HTTP_URL}/api/world-spawns`);
      if (r.ok) {
        sendJson(res, 200, await r.json());
        return;
      }
    } catch {}
    sendJson(res, 200, { ok: false, maps: {}, bosses: [] });
    return;
  }

  // 3. Save Studio Overrides & Hot-Reload Java KryoNet Server!
  if (pathname === '/api/overrides' && req.method === 'POST') {
    const body = await readJsonBody(req);
    const prev = readOverrides();
    const next = {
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
      deletedBossIds: Array.isArray(body.deletedBossIds) ? body.deletedBossIds.map(Number).filter(Boolean) : (prev.deletedBossIds || []),
      mapMobs: body.mapMobs ?? prev.mapMobs ?? {},
      mapNpcs: body.mapNpcs ?? prev.mapNpcs ?? {},
    };
    writeOverrides(next);
    let reloadRes = { ok: false };
    let worldSpawns = null;
    try {
      const r = await fetch(`${GAME_HTTP_URL}/api/reload`, { method: 'POST' });
      if (r.ok) reloadRes = await r.json();
      const r2 = await fetch(`${GAME_HTTP_URL}/api/world-spawns`);
      if (r2.ok) worldSpawns = await r2.json();
    } catch {}
    sendJson(res, 200, { ok: true, overrides: next, serverReload: reloadRes, worldSpawns });
    return;
  }

  // 3a. Force-Spawn a World Boss or Squad immediately on the live Game Server!
  if (pathname === '/api/bosses/force-spawn' && req.method === 'POST') {
    try {
      const body = await readJsonBody(req);
      const r = await fetch(`${GAME_HTTP_URL}/api/boss/force-spawn`, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ id: Number(body.id || 0) }),
      });
      const spawnRes = await r.json();
      let worldSpawns = null;
      try {
        const r2 = await fetch(`${GAME_HTTP_URL}/api/world-spawns`);
        if (r2.ok) worldSpawns = await r2.json();
      } catch {}
      sendJson(res, r.ok ? 200 : 400, { ...spawnRes, worldSpawns });
    } catch (err) {
      sendJson(res, 500, { ok: false, error: String(err?.message || err) });
    }
    return;
  }

  // 3a2. Save Map Title & Collision Blocks (`bounds`) directly into Server & Client `version_map` + Hot-Reload!
  if (pathname === '/api/maps/save-structure' && req.method === 'POST') {
    try {
      const body = await readJsonBody(req);
      const mapId = Number(body.mapId || 0);
      if (!mapId) {
        sendJson(res, 400, { ok: false, error: 'Missing mapId' });
        return;
      }
      const serverMapPath = path.join(VERSIONS_DIR, 'version_map');
      const clientMapPath = path.join(CLIENT_DIR, 'version-map');
      const rawBuf = fs.readFileSync(serverMapPath);
      const { mapVersion: nextMapVer, buffer: outBuf } = patchVersionMapBuffer(rawBuf, {
        [mapId]: {
          name: body.name,
          bounds: Array.isArray(body.bounds) ? body.bounds : undefined,
        },
      });
      fs.writeFileSync(serverMapPath, outBuf);
      fs.writeFileSync(clientMapPath, outBuf);
      tableCache.delete(serverMapPath);

      let reloadRes = { ok: false };
      let worldSpawns = null;
      try {
        const r = await fetch(`${GAME_HTTP_URL}/api/reload`, { method: 'POST' });
        if (r.ok) reloadRes = await r.json();
        const r2 = await fetch(`${GAME_HTTP_URL}/api/world-spawns`);
        if (r2.ok) worldSpawns = await r2.json();
      } catch {}

      const freshMaps = getMapData();
      const updatedMap = freshMaps.maps.find(m => m.id === mapId) || null;
      sendJson(res, 200, {
        ok: true,
        mapVersion: nextMapVer,
        map: updatedMap,
        worldSpawns,
        serverReload: reloadRes,
      });
    } catch (err) {
      sendJson(res, 500, { ok: false, error: String(err?.message || err) });
    }
    return;
  }

  // 3b. Save Edited Skill Definition(s) directly to Server/data/versions/version_skill + Client/version-skill & Hot-Reload!
  if (pathname === '/api/skills/save' && req.method === 'POST') {
    try {
      const body = await readJsonBody(req);
      const edits = Array.isArray(body.skills) ? body.skills : (body.skill ? [body.skill] : []);
      if (!edits.length) {
        sendJson(res, 400, { ok: false, error: 'Missing skill payload' });
        return;
      }
      const serverSkillPath = path.join(VERSIONS_DIR, 'version_skill');
      const clientSkillPath = path.join(CLIENT_DIR, 'version-skill');
      const current = parseVersionSkill(serverSkillPath);
      const ov = readOverrides();
      let ovChanged = false;
      const updatedSkills = [];

      for (const edit of edits) {
        if (!edit || !edit.id) continue;
        const target = current.skills.find(s => s.id === Number(edit.id));
        if (!target) {
          sendJson(res, 404, { ok: false, error: 'Skill not found: ' + edit.id });
          return;
        }

        if (typeof edit.name === 'string' && edit.name.trim()) {
          target.name = edit.name.trim();
        }
        if (typeof edit.description === 'string') {
          target.description = edit.description;
        }
        if (edit.iconId != null && Number(edit.iconId) > 0) {
          target.iconId = Number(edit.iconId);
          target.iconPath = String(target.iconId);
        }

        const isBossSkill = BOSS_SKILL_ENGINE_IDS.has(target.id);
        if (isBossSkill && Array.isArray(edit.levels) && edit.levels.length >= 1) {
          const refLv = target.levels[target.levels.length - 1] || target.levels[0] || {};
          const srcLv = edit.levels[0];
          const bCfg = edit.bossCdConfig || null;
          let fixedCd = target.id === 36 ? 500 : (refLv.cooldownMs || 10000);
          if (bCfg) {
            if (!ov.bossSkillConfigs) ov.bossSkillConfigs = {};
            const useRandomCd = Boolean(bCfg.useRandomCd);
            const cdSec = Math.max(0.2, Number(bCfg.cdSec) || (target.id === 36 ? 0.5 : 10));
            const minCdSec = Math.max(0.2, Number(bCfg.minCdSec) || 5);
            const maxCdSec = Math.max(minCdSec, Number(bCfg.maxCdSec) || 10);
            const durationSec = Math.max(0, Number(bCfg.durationSec) || 0);
            ov.bossSkillConfigs[String(target.id)] = {
              useRandomCd,
              cdSec,
              minCdSec,
              maxCdSec,
              durationSec,
            };
            ovChanged = true;
            fixedCd = Math.max(200, Math.round(cdSec * 1000));
          } else if (srcLv.cooldownMs != null && Number(srcLv.cooldownMs) >= 200) {
            fixedCd = Math.round(Number(srcLv.cooldownMs));
          }
          const rad = srcLv.radiusPx != null ? Math.max(20, Number(srcLv.radiusPx) || 76)
            : (srcLv.attackRangeX != null ? Math.max(20, Number(srcLv.attackRangeX) || 76) : (refLv.attackRangeX ?? 100));
          const singleLv = {
            ...refLv,
            level: 1,
            damagePercent: srcLv.damagePercent != null ? Math.max(0, Math.round(Number(srcLv.damagePercent) || 0)) : (refLv.damagePercent ?? 0),
            manaCost: 0,
            manaCostType: 1,
            cooldownMs: fixedCd,
            attackRangeX: rad,
            attackRangeY: target.id === 36 ? 72 : Math.round(rad * 0.7),
            reqPlayerLevel: 1,
            reqSkillPoints: 0,
            extraParam: 0,
          };
          singleLv.description = formatSkillLevelDescription(target.name, singleLv, null, null, null, true);
          target.levels = [singleLv];
        } else if (Array.isArray(edit.levels) && edit.levels.length === target.levels.length) {
          if (!ov.skillExtras) ov.skillExtras = {};
          const extraMap = {};
          for (let i = 0; i < target.levels.length; i++) {
            const srcLv = edit.levels[i];
            const dstLv = target.levels[i];
            if (srcLv.damagePercent != null) dstLv.damagePercent = Math.max(0, Math.round(Number(srcLv.damagePercent) || 0));
            if (srcLv.manaCost != null) dstLv.manaCost = Math.max(0, Math.round(Number(srcLv.manaCost) || 0));
            if (srcLv.manaCostType != null) dstLv.manaCostType = Math.max(0, Math.min(4, Math.round(Number(srcLv.manaCostType) || 1)));
            if (srcLv.cooldownMs != null) dstLv.cooldownMs = Math.max(0, Math.round(Number(srcLv.cooldownMs) || 0));
            if (srcLv.radiusPx != null) {
              const rad = Math.max(0, Number(srcLv.radiusPx) || 0);
              dstLv.attackRangeX = rad;
              dstLv.attackRangeY = rad > 0 ? Math.max(40, Math.round(rad * 0.72)) : 0;
            } else {
              if (srcLv.attackRangeX != null) dstLv.attackRangeX = Math.max(0, Number(srcLv.attackRangeX) || 0);
              if (srcLv.attackRangeY != null) dstLv.attackRangeY = Math.max(0, Number(srcLv.attackRangeY) || 0);
            }
            if (srcLv.reqPlayerLevel != null) dstLv.reqPlayerLevel = Math.max(1, Math.round(Number(srcLv.reqPlayerLevel) || 1));
            if (srcLv.reqSkillPoints != null) dstLv.reqSkillPoints = Math.max(0, Math.round(Number(srcLv.reqSkillPoints) || 0));

            const ep = {};
            if (srcLv.radiusPx != null && Number(srcLv.radiusPx) > 0) ep.radiusPx = Number(srcLv.radiusPx);
            if (srcLv.durationSec != null && Number(srcLv.durationSec) > 0) ep.durationSec = Number(srcLv.durationSec);
            if (srcLv.effectPercent != null && Number(srcLv.effectPercent) > 0) ep.effectPercent = Number(srcLv.effectPercent);
            if (Object.keys(ep).length > 0) {
              extraMap[String(dstLv.level)] = ep;
            }

            if (!body.autoFormatDesc && typeof srcLv.description === 'string') {
              dstLv.description = srcLv.description;
            }
          }
          if (Object.keys(extraMap).length > 0) {
            ov.skillExtras[String(target.id)] = extraMap;
            ovChanged = true;
          }
          if (body.autoFormatDesc) {
            for (let i = 0; i < target.levels.length; i++) {
              const curLv = target.levels[i];
              const nxtLv = target.levels[i + 1] || null;
              curLv.description = formatSkillLevelDescription(
                target.name,
                curLv,
                nxtLv,
                extraMap[String(curLv.level)] || null,
                nxtLv ? (extraMap[String(nxtLv.level)] || null) : null,
                false
              );
            }
          }
        }

        target.maxLevel = target.levels.reduce(
          (best, cur) => (!best || cur.level > best.level ? cur : best),
          target.levels[0] || null
        );
        updatedSkills.push(target);

        if (ov.skillCooldownMs && ov.skillCooldownMs[String(target.id)] != null) {
          delete ov.skillCooldownMs[String(target.id)];
          ovChanged = true;
        }
      }

      if (ovChanged) {
        writeOverrides(ov);
      }

      const nextSkillVersion = current.skillVersion + 1;
      const outBuf = serializeVersionSkill(nextSkillVersion, current.skills, current.trailingBytes);
      fs.writeFileSync(serverSkillPath, outBuf);
      fs.writeFileSync(clientSkillPath, outBuf);
      tableCache.delete(serverSkillPath);

      let reloadRes = { ok: false };
      try {
        const r = await fetch(`${GAME_HTTP_URL}/api/reload`, { method: 'POST' });
        if (r.ok) reloadRes = await r.json();
      } catch {}

      sendJson(res, 200, {
        ok: true,
        skillVersion: nextSkillVersion,
        skill: updatedSkills[0] || null,
        skills: updatedSkills,
        overrides: readOverrides(),
        serverReload: reloadRes,
      });
    } catch (err) {
      sendJson(res, 500, { ok: false, error: String(err?.message || err) });
    }
    return;
  }

  // 3c. Save Account stats / buff items directly into Server/data/accounts/<username>.json
  if (pathname === '/api/accounts/save' && req.method === 'POST') {
    try {
      const body = await readJsonBody(req);
      const username = String(body.username || '').trim().replace(/[^a-zA-Z0-9_\-.]/g, '');
      if (!username) return sendJson(res, 400, { ok: false, error: 'Missing username' });
      const accPath = path.join(PLAYERS_DIR, `${username}.json`);
      if (!fs.existsSync(accPath)) return sendJson(res, 404, { ok: false, error: 'Account not found' });
      // Try authoritative Java Server hot-reload & save first (handles both online & offline accounts + Pet actions cleanly!)
      let liveSync = { ok: false, onlineUpdated: false };
      let handledByJava = false;
      try {
        const rr = await fetch(`${GAME_HTTP_URL}/api/account/hot-reload`, {
          method: 'POST',
          headers: { 'Content-Type': 'application/json' },
          body: JSON.stringify(body),
        });
        if (rr.ok) {
          liveSync = await rr.json();
          handledByJava = Boolean(liveSync && liveSync.ok);
        }
      } catch {}

      let acc = JSON.parse(fs.readFileSync(accPath, 'utf8'));
      if (!handledByJava) {
        const mapFields = {
          level: 'level', allocHpPts: 'allocHpPts', allocKiPts: 'allocKiPts',
          allocSdPts: 'allocSdPts', allocCritPts: 'allocCritPts',
          gold: 'gold', gem: 'gem', mapId: 'mapId', mainQuestId: 'mainQuestId',
        };
        for (const [k, jsonKey] of Object.entries(mapFields)) {
          if (body[k] !== undefined && body[k] !== null && !Number.isNaN(Number(body[k]))) {
            acc[jsonKey] = Math.max(0, Math.round(Number(body[k])));
          }
        }
        acc.level = Math.max(1, Math.min(80, Number(acc.level || 1)));
        acc.statSystemV80 = true;
        if (typeof body.name === 'string' && body.name.trim()) acc.name = body.name.trim();
        if (body.petAction === 'grantNormal' || body.petAction === 'grantElite') {
          const isElite = body.petAction === 'grantElite';
          const planets = [4, 3, 1];
          const cls = planets[Math.floor(Math.random() * planets.length)];
          const melee = cls === 4 ? 1 : (cls === 3 ? 38 : 39);
          acc.pet = {
            exists: true,
            isElite,
            name: isElite ? 'Đệ tử Ưu Tú' : 'Đệ tử',
            classId: cls,
            level: 1,
            exp: 0,
            statSystemV80: true,
            allocHpPts: 3,
            allocKiPts: 2,
            allocSdPts: 5,
            allocCritPts: 0,
            tiemNang: 0,
            status: 0,
            fusionType: 0,
            fusionUntilMs: 0,
            bodyItems: (acc.pet && Array.isArray(acc.pet.bodyItems)) ? acc.pet.bodyItems : new Array(14).fill(null),
            skillSlots: [[melee, 1], [-1, 0], [-1, 0], [-1, 0]],
          };
        }
        if (Array.isArray(body.addItems) && body.addItems.length) {
          if (!Array.isArray(acc.bagItems)) acc.bagItems = new Array(40).fill(null);
          for (const it of body.addItems) {
            const tid = Number(it.id);
            const qty = Math.max(1, Number(it.qty || 1));
            const opts = Array.isArray(it.options)
              ? it.options.map(o => [Number(o.optId || o.id), Number(o.param || 0)]).filter(o => o[0] > 0 && o[1] !== 0)
              : [];
            if (tid > 0) {
              const emptyIdx = acc.bagItems.findIndex(x => x === null);
              const entry = { id: tid, q: qty, opts };
              if (emptyIdx >= 0) acc.bagItems[emptyIdx] = entry;
            }
          }
        }
        fs.writeFileSync(accPath, JSON.stringify(acc, null, 2), 'utf8');
      }
      sendJson(res, 200, { ok: true, accounts: readAccounts(), account: acc, liveSync });
    } catch (err) {
      sendJson(res, 500, { ok: false, error: String(err?.message || err) });
    }
    return;
  }

  // 3d. Save per-item option presets into studio-overrides.json
  if (pathname === '/api/items/save-options' && req.method === 'POST') {
    try {
      const body = await readJsonBody(req);
      const itemId = String(body.itemId || '');
      const options = Array.isArray(body.options) ? body.options : [];
      const ov = readOverrides();
      if (!ov.itemOptionConfigs) ov.itemOptionConfigs = {};
      ov.itemOptionConfigs[itemId] = options;
      fs.writeFileSync(OVERRIDES_PATH, JSON.stringify(ov, null, 2), 'utf8');
      let serverReload = { ok: false };
      try {
        const rr = await fetch(`${GAME_HTTP_URL}/api/reload`, { method: 'POST' });
        if (rr.ok) serverReload = await rr.json();
      } catch {}
      sendJson(res, 200, { ok: true, overrides: ov, serverReload });
    } catch (err) {
      sendJson(res, 500, { ok: false, error: String(err?.message || err) });
    }
    return;
  }

  // 4. Launch Client window visibly on desktop (original 1280x720)
  if (pathname === '/api/launch-client' && req.method === 'POST') {
    const javaw = path.join(CLIENT_DIR, 'jre', 'bin', 'javaw.exe');
    const child = spawn('cmd.exe', [
      '/c', 'start', '""', javaw,
      '-Dfile.encoding=UTF-8',
      '-Dtlr.host=127.0.0.1',
      '-Dtlr.port=7550',
      '-Dtlr.httpPort=7551',
      '-jar', path.join(CLIENT_DIR, 'game.jar'),
    ], {
      cwd: CLIENT_DIR,
      detached: true,
      stdio: 'ignore',
      windowsHide: false,
    });
    child.unref();
    sendJson(res, 200, { ok: true, pid: child.pid });
    return;
  }

  // 5. Static frontend files
  const relFile = pathname === '/' ? 'index.html' : pathname.replace(/^\/+/, '');
  const fullPath = path.join(PUBLIC_DIR, relFile);
  if (fullPath.startsWith(PUBLIC_DIR) && fs.existsSync(fullPath) && fs.statSync(fullPath).isFile()) {
    const ext = path.extname(fullPath).toLowerCase();
    const mime = ext === '.html' ? 'text/html; charset=utf-8'
      : ext === '.css' ? 'text/css; charset=utf-8'
      : ext === '.js' ? 'application/javascript; charset=utf-8'
      : 'application/octet-stream';
    res.writeHead(200, { 'Content-Type': mime, 'Cache-Control': 'no-store' });
    res.end(fs.readFileSync(fullPath));
    return;
  }

  res.writeHead(404);
  res.end('Not found');
});

server.listen(PORT, '127.0.0.1', () => {
  console.log(`[TLR Studio v102] Ready at http://127.0.0.1:${PORT}`);
});
