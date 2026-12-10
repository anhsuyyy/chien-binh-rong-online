import fs from 'node:fs';
import path from 'node:path';
import { decryptTlrPng } from './binaryCodec.mjs';

export function createAssetsAndStaticHelper(assetsGameDir, publicDir) {
  let assetsVirtualMap = new Map();
  let lastAssetsScanMs = 0;
  const pngCache = new Map();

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
        if (ent.isDirectory()) { walk(full, rel); continue; }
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
    if (fs.existsSync(assetsGameDir)) walk(assetsGameDir, '');
    assetsVirtualMap = next;
  }

  function getDecryptedPng(relPath) {
    relPath = String(relPath || '').replace(/\\/g, '/').replace(/^\/+/, '');
    const mLegacy = /^icon\/(\d{1,5})\.png$/i.exec(relPath);
    if (mLegacy) relPath = `icon/${700000 + Number(mLegacy[1])}.png`;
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

  function serveAssetOrStatic(res, pathname) {
    if (pathname === '/favicon.ico') {
      const svg = '<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 32 32"><circle cx="16" cy="16" r="15" fill="#f97316" stroke="#7c2d12" stroke-width="2"/><path d="M16 7l2.5 5.6 6.1.7-4.5 4.2 1.2 6-5.3-3-5.3 3 1.2-6-4.5-4.2 6.1-.7z" fill="#fef08a"/></svg>';
      res.writeHead(200, { 'Content-Type': 'image/svg+xml; charset=utf-8', 'Cache-Control': 'public, max-age=86400' });
      res.end(svg);
      return true;
    }
    if (pathname.startsWith('/res/icon/')) {
      const buf = getDecryptedPng('icon/' + pathname.slice('/res/icon/'.length));
      if (!buf) { res.writeHead(404); res.end(); return true; }
      res.writeHead(200, { 'Content-Type': 'image/png', 'Cache-Control': 'public, max-age=3600' });
      res.end(buf);
      return true;
    }
    if (pathname.startsWith('/res/bg/')) {
      const file = pathname.slice('/res/bg/'.length);
      const rel = file.endsWith('.png') ? `map/backgrounds/${file}` : `map/backgrounds/${file}.png`;
      const buf = getDecryptedPng(rel);
      if (!buf) { res.writeHead(404); res.end(); return true; }
      res.writeHead(200, { 'Content-Type': 'image/png', 'Cache-Control': 'public, max-age=3600' });
      res.end(buf);
      return true;
    }

    const relFile = pathname === '/' ? 'index.html' : pathname.replace(/^\/+/, '');
    const fullPath = path.resolve(publicDir, relFile);
    const relCheck = path.relative(publicDir, fullPath);
    if (!relCheck.startsWith('..') && !path.isAbsolute(relCheck) && fs.existsSync(fullPath) && fs.statSync(fullPath).isFile()) {
      const ext = path.extname(fullPath).toLowerCase();
      const mime = ext === '.html' ? 'text/html; charset=utf-8'
        : ext === '.css' ? 'text/css; charset=utf-8'
        : (ext === '.js' || ext === '.mjs') ? 'application/javascript; charset=utf-8'
        : ext === '.json' ? 'application/json; charset=utf-8'
        : 'application/octet-stream';
      res.writeHead(200, { 'Content-Type': mime, 'Cache-Control': 'no-store' });
      res.end(fs.readFileSync(fullPath));
      return true;
    }
    return false;
  }

  return { serveAssetOrStatic };
}
