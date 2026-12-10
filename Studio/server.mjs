import http from 'node:http';
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';
import { spawn } from 'node:child_process';
import { parseResourcesClassesAndStats, parseVersionItem } from './lib/binaryCodec.mjs';
import { parseVersionMap, patchVersionMapBuffer, parseAnimationSets, parseVersionSkill } from './lib/binaryParser.mjs';
import { readOverrides, writeOverrides, applyScopedPatch, sanitizeShopPriceOverrides, resetOverrideEntry } from './lib/studioOverrides.mjs';
import { readAccounts } from './lib/accountFallback.mjs';
import { createAssetsAndStaticHelper } from './lib/assetsProxy.mjs';
import { buildReloadResult, handleSaveSkills, handleResetSkillEntry, handleSaveAccount } from './lib/studioSaveHandlers.mjs';

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const ROOT_DIR = path.resolve(__dirname, '..');
const ASSETS_GAME_DIR = path.join(ROOT_DIR, 'Assets_Game');
const SERVER_DIR = path.join(ROOT_DIR, 'Server');
const CLIENT_DIR = path.join(ROOT_DIR, 'Client');
const VERSIONS_DIR = path.join(SERVER_DIR, 'data', 'versions');
const OVERRIDES_PATH = path.join(SERVER_DIR, 'data', 'studio-overrides.json');
const PLAYERS_DIR = path.join(SERVER_DIR, 'data', 'players');
const PUBLIC_DIR = path.join(__dirname, 'public');

const PORT = Number(process.env.TLR_STUDIO_PORT || 18888);
const GAME_HTTP_URL = process.env.TLR_GAME_HTTP_URL || 'http://127.0.0.1:7551';
const { serveAssetOrStatic } = createAssetsAndStaticHelper(ASSETS_GAME_DIR, PUBLIC_DIR);
const tableCache = new Map();
let cachedItemDefaults = null;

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
const getCharData = () => loadMtimeCached(path.join(VERSIONS_DIR, 'version_character'), parseAnimationSets);
const getMobData = () => loadMtimeCached(path.join(VERSIONS_DIR, 'version_mob'), parseAnimationSets);

async function callGameAdminApi(endpoint, opts = {}) {
  const headers = { ...(opts.headers || {}) };
  if (process.env.TLR_ADMIN_TOKEN) headers['X-Admin-Token'] = process.env.TLR_ADMIN_TOKEN;
  const fetchOpts = { method: opts.method || 'GET', headers, signal: AbortSignal.timeout(opts.timeoutMs || 5000) };
  if (opts.body !== undefined) {
    headers['Content-Type'] = 'application/json';
    fetchOpts.body = typeof opts.body === 'string' ? opts.body : JSON.stringify(opts.body);
  }
  try {
    const r = await fetch(`${GAME_HTTP_URL}${endpoint}`, fetchOpts);
    const text = await r.text();
    let data = null;
    try { data = text ? JSON.parse(text) : {}; } catch { data = { raw: text }; }
    const ok = r.ok && data?.ok !== false;
    return { ok, status: r.status, offline: false, data, error: ok ? null : (data?.error || `HTTP ${r.status}`) };
  } catch (err) {
    return { ok: false, status: 0, offline: true, data: null, error: `Game Server offline/unreachable (${err?.message || err})` };
  }
}

const EMPTY_STUDIO_META = {
  ok: false, featureFlags: {}, playerSkillIds: [], costumeToChar: {}, itemDefaults: {},
  shopCatalog: [],
};

function sendJson(res, status, obj) {
  res.writeHead(status, { 'Content-Type': 'application/json; charset=utf-8', 'Cache-Control': 'no-store' });
  res.end(JSON.stringify(obj));
}

function readJsonBody(req) {
  return new Promise((resolve, reject) => {
    let raw = '';
    req.on('data', chunk => { raw += chunk; });
    req.on('end', () => { try { resolve(raw ? JSON.parse(raw) : {}); } catch (e) { reject(e); } });
    req.on('error', reject);
  });
}

const handlerCtx = {
  readJsonBody, sendJson, versionsDir: VERSIONS_DIR, overridesPath: OVERRIDES_PATH,
  playersDir: PLAYERS_DIR, tableCache, getItemData, callGameAdminApi,
  getCachedItemDefaults: () => cachedItemDefaults,
};

async function reloadAndFetchSpawns() {
  const rReload = await callGameAdminApi('/api/reload?dataOnly=1', { method: 'POST', timeoutMs: 15000 });
  const rSpawns = await callGameAdminApi('/api/world-spawns');
  return { rReload, rSpawns };
}

async function handleApiRequest(req, res, pathname) {
  if (pathname === '/api/studio-meta' && req.method === 'GET') {
    const r = await callGameAdminApi('/api/studio-meta');
    if (r.ok && r.data?.itemDefaults) cachedItemDefaults = r.data.itemDefaults;
    return sendJson(res, 200, r.ok && r.data ? { ok: true, ...r.data } : { ...EMPTY_STUDIO_META, status: r.status, error: r.error });
  }
  if (pathname === '/api/bootstrap' && req.method === 'GET') {
    const resMeta = getResMeta(), itemData = getItemData(), mapData = getMapData();
    const skillData = getSkillData(), charData = getCharData(), mobData = getMobData();
    const [rStatus, rSpawns, rMeta] = await Promise.all([
      callGameAdminApi('/api/status'), callGameAdminApi('/api/world-spawns'), callGameAdminApi('/api/studio-meta'),
    ]);
    if (rMeta.ok && rMeta.data?.itemDefaults) cachedItemDefaults = rMeta.data.itemDefaults;
    return sendJson(res, 200, {
      versions: { resources: resMeta.version, item: itemData.itemVersion, map: mapData.mapVersion, skill: skillData.skillVersion, character: charData.version, mob: mobData.version },
      classes: resMeta.classes, stats: resMeta.stats, skills: skillData.skills, skillEffects: skillData.skillEffects,
      items: itemData.items, itemCategories: itemData.categories, itemOptions: itemData.options,
      maps: mapData.maps, mobTemplates: mapData.mobTemplates, mobSets: mobData.sets, npcs: mapData.npcTemplates, charSets: charData.sets,
      overrides: readOverrides(OVERRIDES_PATH),
      worldSpawns: rSpawns.ok ? rSpawns.data : { ok: false, status: rSpawns.status, error: rSpawns.error, maps: {}, bosses: [] },
      studioMeta: rMeta.ok ? { ok: true, ...rMeta.data } : { ...EMPTY_STUDIO_META, status: rMeta.status, error: rMeta.error },
      accounts: readAccounts(PLAYERS_DIR),
      serverStatus: rStatus.ok ? rStatus.data : { ok: false, status: rStatus.status, error: rStatus.error },
    });
  }
  if (pathname === '/api/world-spawns' && req.method === 'GET') {
    const r = await callGameAdminApi('/api/world-spawns');
    return sendJson(res, 200, r.ok ? r.data : { ok: false, status: r.status, error: r.error, maps: {}, bosses: [] });
  }
  if (pathname === '/api/overrides' && req.method === 'POST') {
    try {
      const body = await readJsonBody(req);
      const resPatch = applyScopedPatch(readOverrides(OVERRIDES_PATH), body);
      if (!resPatch.ok) return sendJson(res, resPatch.status || 409, resPatch);
      writeOverrides(OVERRIDES_PATH, resPatch.overrides);
      const { rReload, rSpawns } = await reloadAndFetchSpawns();
      return sendJson(res, 200, { ok: true, overrides: resPatch.overrides, serverReload: buildReloadResult(rReload), worldSpawns: rSpawns.ok ? rSpawns.data : null });
    } catch (err) {
      return sendJson(res, 500, { ok: false, status: 500, error: String(err?.message || err) });
    }
  }
  if (pathname === '/api/overrides/reset-entry' && req.method === 'POST') {
    try {
      const body = await readJsonBody(req);
      if (body.section === 'skill') {
        const rst = await handleResetSkillEntry(body.id, { ...handlerCtx, reloadAndFetchSpawns });
        return sendJson(res, rst.ok ? 200 : (rst.status || 400), rst);
      }
      const rst = resetOverrideEntry(OVERRIDES_PATH, body.section, body.id);
      if (!rst.ok) return sendJson(res, 400, { ok: false, status: 400, error: rst.error });
      const { rReload, rSpawns } = await reloadAndFetchSpawns();
      return sendJson(res, 200, { ok: true, overrides: rst.overrides, serverReload: buildReloadResult(rReload), worldSpawns: rSpawns.ok ? rSpawns.data : null });
    } catch (err) {
      return sendJson(res, 500, { ok: false, status: 500, error: String(err?.message || err) });
    }
  }
  if (pathname === '/api/shop/save-overrides' && req.method === 'POST') {
    try {
      const body = await readJsonBody(req);
      let ov;
      if (body.patch && typeof body.patch === 'object') {
        const resPatch = applyScopedPatch(readOverrides(OVERRIDES_PATH), { patch: { shopPriceOverrides: body.patch }, baseRevs: body.baseRevs });
        if (!resPatch.ok) return sendJson(res, resPatch.status || 409, resPatch);
        ov = resPatch.overrides;
      } else {
        ov = readOverrides(OVERRIDES_PATH);
        if (body.shopPriceOverrides && typeof body.shopPriceOverrides === 'object') {
          ov.shopPriceOverrides = sanitizeShopPriceOverrides(body.shopPriceOverrides);
          if (!ov._studioMeta) ov._studioMeta = { rev: 0, entryRevs: {} };
          ov._studioMeta.rev = Number(ov._studioMeta.rev || 0) + 1;
        }
      }
      writeOverrides(OVERRIDES_PATH, ov);
      const rReload = await callGameAdminApi('/api/reload?dataOnly=1', { method: 'POST', timeoutMs: 15000 });
      return sendJson(res, 200, { ok: true, overrides: ov, serverReload: buildReloadResult(rReload) });
    } catch (err) {
      return sendJson(res, 500, { ok: false, status: 500, error: String(err?.message || err) });
    }
  }
  if (pathname === '/api/bosses/force-spawn' && req.method === 'POST') {
    try {
      const body = await readJsonBody(req);
      const rSpawn = await callGameAdminApi('/api/boss/force-spawn', { method: 'POST', body: { id: Number(body.id || 0) } });
      if (!rSpawn.ok) return sendJson(res, rSpawn.status || 502, { ok: false, status: rSpawn.status, error: rSpawn.error });
      const rSpawns = await callGameAdminApi('/api/world-spawns');
      return sendJson(res, 200, { ...(rSpawn.data || {}), ok: true, worldSpawns: rSpawns.ok ? rSpawns.data : null });
    } catch (err) {
      return sendJson(res, 500, { ok: false, status: 500, error: String(err?.message || err) });
    }
  }
  if (pathname === '/api/maps/save-structure' && req.method === 'POST') {
    try {
      const body = await readJsonBody(req);
      const mapId = Number(body.mapId || 0);
      if (!mapId) return sendJson(res, 400, { ok: false, status: 400, error: 'Missing mapId' });
      const serverMapPath = path.join(VERSIONS_DIR, 'version_map');
      const { mapVersion: nextMapVer, buffer: outBuf } = patchVersionMapBuffer(fs.readFileSync(serverMapPath), {
        [mapId]: { name: body.name, bounds: Array.isArray(body.bounds) ? body.bounds : undefined },
      });
      fs.writeFileSync(serverMapPath, outBuf);
      tableCache.delete(serverMapPath);
      const { rReload, rSpawns } = await reloadAndFetchSpawns();
      const updatedMap = getMapData().maps.find(m => m.id === mapId) || null;
      return sendJson(res, 200, { ok: true, mapVersion: nextMapVer, map: updatedMap, worldSpawns: rSpawns.ok ? rSpawns.data : null, serverReload: buildReloadResult(rReload) });
    } catch (err) {
      return sendJson(res, 500, { ok: false, status: 500, error: String(err?.message || err) });
    }
  }
  if (pathname === '/api/skills/save' && req.method === 'POST') return handleSaveSkills(req, res, handlerCtx);
  if (pathname === '/api/accounts/save' && req.method === 'POST') return handleSaveAccount(req, res, handlerCtx);
  if (pathname === '/api/items/save-options' && req.method === 'POST') {
    try {
      const body = await readJsonBody(req);
      const itemKey = String(body.itemId ?? '').trim();
      if (!itemKey) return sendJson(res, 400, { ok: false, status: 400, error: 'Missing itemId' });
      const opts = Array.isArray(body.options) ? body.options : [];
      const baseRevs = (body.baseRev !== undefined && body.baseRev !== null)
        ? { [`item:${itemKey}`]: body.baseRev }
        : (body.baseRevs || {});
      const resPatch = applyScopedPatch(readOverrides(OVERRIDES_PATH), {
        patch: { itemOptionConfigs: { [itemKey]: opts } },
        baseRevs,
      });
      if (!resPatch.ok) return sendJson(res, resPatch.status || 409, resPatch);
      writeOverrides(OVERRIDES_PATH, resPatch.overrides);
      const rReload = await callGameAdminApi('/api/reload?dataOnly=1', { method: 'POST', timeoutMs: 15000 });
      return sendJson(res, 200, { ok: true, overrides: resPatch.overrides, serverReload: buildReloadResult(rReload) });
    } catch (err) {
      return sendJson(res, 500, { ok: false, status: 500, error: String(err?.message || err) });
    }
  }
  if (pathname === '/api/launch-client' && req.method === 'POST') {
    try {
      const javaw = path.join(CLIENT_DIR, 'jre', 'bin', 'javaw.exe'), gameJar = path.join(CLIENT_DIR, 'game.jar');
      if (!fs.existsSync(javaw)) return sendJson(res, 404, { ok: false, status: 404, error: `Không tìm thấy javaw.exe tại ${javaw}` });
      if (!fs.existsSync(gameJar)) return sendJson(res, 404, { ok: false, status: 404, error: `Không tìm thấy game.jar tại ${gameJar}` });
      const child = spawn('cmd.exe', ['/c', 'start', '""', javaw, '-Dfile.encoding=UTF-8', '-Dtlr.host=127.0.0.1', '-Dtlr.port=7550', '-Dtlr.httpPort=7551', '-jar', gameJar],
        { cwd: CLIENT_DIR, detached: true, stdio: 'ignore', windowsHide: false });
      child.unref();
      return sendJson(res, 200, { ok: true, pid: child.pid });
    } catch (err) {
      return sendJson(res, 500, { ok: false, status: 500, error: String(err?.message || err) });
    }
  }
  return false;
}

const server = http.createServer(async (req, res) => {
  let pathname;
  try {
    const url = new URL(req.url || '/', `http://${req.headers.host || '127.0.0.1'}`);
    pathname = decodeURIComponent(url.pathname);
  } catch {
    res.writeHead(400, { 'Content-Type': 'text/plain; charset=utf-8' });
    res.end('Bad Request');
    return;
  }
  if (serveAssetOrStatic(res, pathname)) return;
  const handled = await handleApiRequest(req, res, pathname);
  if (handled !== false) return;
  res.writeHead(404);
  res.end('Not found');
});

getSkillData();
server.listen(PORT, '127.0.0.1', () => {
  console.log(`[TLR Studio v102] Ready at http://127.0.0.1:${PORT}`);
});
