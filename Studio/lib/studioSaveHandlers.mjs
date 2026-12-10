import fs from 'node:fs';
import path from 'node:path';
import {
  parseVersionSkill,
  serializeVersionSkill,
  formatSkillLevelDescription,
} from './binaryParser.mjs';
import {
  BOSS_SKILL_ENGINE_IDS,
  readOverrides,
  writeOverrides,
} from './studioOverrides.mjs';
import { readAccounts, applyAccountFallback, sanitizeAccountForClient } from './accountFallback.mjs';

export function buildReloadResult(r) {
  if (r.ok && r.data) return { ok: true, status: r.status, ...r.data };
  return { ok: false, status: r.status, offline: r.offline, error: r.error };
}

export async function handleSaveSkills(req, res, ctx) {
  const { readJsonBody, sendJson, versionsDir, overridesPath, tableCache, callGameAdminApi } = ctx;
  try {
    const body = await readJsonBody(req);
    const edits = Array.isArray(body.skills) ? body.skills : (body.skill ? [body.skill] : []);
    if (!edits.length) return sendJson(res, 400, { ok: false, status: 400, error: 'Missing skill payload' });
    const serverSkillPath = path.join(versionsDir, 'version_skill');
    const current = parseVersionSkill(serverSkillPath);
    const ov = readOverrides(overridesPath);
    let ovChanged = false;
    const updatedSkills = [];

    for (const edit of edits) {
      if (!edit || !edit.id) continue;
      const target = current.skills.find(s => s.id === Number(edit.id));
      if (!target) return sendJson(res, 404, { ok: false, status: 404, error: `Skill not found: ${edit.id}` });
      if (!ov.skillOriginals) ov.skillOriginals = {};
      if (!ov.skillOriginals[String(target.id)]) {
        ov.skillOriginals[String(target.id)] = structuredClone(target);
        ovChanged = true;
      }
      if (typeof edit.name === 'string' && edit.name.trim()) target.name = edit.name.trim();
      if (typeof edit.description === 'string') target.description = edit.description;
      if (edit.iconId != null && Number(edit.iconId) > 0) {
        target.iconId = Number(edit.iconId);
        target.iconPath = String(target.iconId);
      }

      if (BOSS_SKILL_ENGINE_IDS.has(target.id) && Array.isArray(edit.levels) && edit.levels.length >= 1) {
        const refLv = target.levels[target.levels.length - 1] || target.levels[0] || {};
        const srcLv = edit.levels[0];
        let bCfg = edit.bossCdConfig || null;
        let fixedCd = target.id === 36 ? 500 : (refLv.cooldownMs || 10000);
        if (bCfg) {
          if (!ov.bossSkillConfigs) ov.bossSkillConfigs = {};
          const cdSec = Math.max(0.2, Number(bCfg.cdSec) || (target.id === 36 ? 0.5 : 10));
          const minCdSec = Math.max(0.2, Number(bCfg.minCdSec) || 5);
          bCfg = {
            useRandomCd: Boolean(bCfg.useRandomCd),
            cdSec,
            minCdSec,
            maxCdSec: Math.max(minCdSec, Number(bCfg.maxCdSec) || 10),
            durationSec: Math.max(0, Number(bCfg.durationSec) || 0),
          };
          ov.bossSkillConfigs[String(target.id)] = bCfg;
          ovChanged = true;
          fixedCd = Math.max(200, Math.round(cdSec * 1000));
        } else if (srcLv.cooldownMs != null && Number(srcLv.cooldownMs) >= 200) {
          fixedCd = Math.round(Number(srcLv.cooldownMs));
        }
        const rad = srcLv.radiusPx != null ? Math.max(20, Number(srcLv.radiusPx) || 76)
          : (srcLv.attackRangeX != null ? Math.max(20, Number(srcLv.attackRangeX) || 76) : (refLv.attackRangeX ?? 100));
        const singleLv = {
          ...refLv, level: 1,
          damagePercent: srcLv.damagePercent != null ? Math.max(0, Math.round(Number(srcLv.damagePercent) || 0)) : (refLv.damagePercent ?? 0),
          manaCost: 0, manaCostType: 1, cooldownMs: fixedCd,
          attackRangeX: rad, attackRangeY: target.id === 36 ? 72 : Math.round(rad * 0.7),
          reqPlayerLevel: 1, reqSkillPoints: 0, extraParam: 0,
        };
        const effBossCfg = bCfg || ov.bossSkillConfigs?.[String(target.id)] || null;
        singleLv.description = formatSkillLevelDescription(target.name, singleLv, null, null, null, true, effBossCfg);
        target.levels = [singleLv];
      } else if (Array.isArray(edit.levels) && edit.levels.length === target.levels.length) {
        if (!ov.skillExtras) ov.skillExtras = {};
        const extraMap = {};
        for (let i = 0; i < target.levels.length; i++) {
          const srcLv = edit.levels[i], dstLv = target.levels[i];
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
          if (Object.keys(ep).length > 0) extraMap[String(dstLv.level)] = ep;
          if (!body.autoFormatDesc && typeof srcLv.description === 'string') dstLv.description = srcLv.description;
        }
        if (Object.keys(extraMap).length > 0) {
          ov.skillExtras[String(target.id)] = extraMap;
          ovChanged = true;
        } else if (ov.skillExtras[String(target.id)] !== undefined) {
          delete ov.skillExtras[String(target.id)];
          ovChanged = true;
        }
        if (body.autoFormatDesc) {
          for (let i = 0; i < target.levels.length; i++) {
            const curLv = target.levels[i], nxtLv = target.levels[i + 1] || null;
            curLv.description = formatSkillLevelDescription(
              target.name, curLv, nxtLv,
              extraMap[String(curLv.level)] || null,
              nxtLv ? (extraMap[String(nxtLv.level)] || null) : null,
              false
            );
          }
        }
      }
      target.maxLevel = target.levels.reduce((best, cur) => (!best || cur.level > best.level ? cur : best), target.levels[0] || null);
      updatedSkills.push(target);
      if (ov.skillCooldownMs && ov.skillCooldownMs[String(target.id)] != null) {
        delete ov.skillCooldownMs[String(target.id)];
        ovChanged = true;
      }
    }

    if (ovChanged) writeOverrides(overridesPath, ov);
    const nextSkillVersion = current.skillVersion + 1;
    fs.writeFileSync(serverSkillPath, serializeVersionSkill(nextSkillVersion, current.skills, current.trailingBytes));
    tableCache.delete(serverSkillPath);
    const rReload = await callGameAdminApi('/api/reload?dataOnly=1', { method: 'POST', timeoutMs: 15000 });
    return sendJson(res, 200, {
      ok: true,
      skillVersion: nextSkillVersion,
      skill: updatedSkills[0] || null,
      skills: updatedSkills,
      overrides: readOverrides(overridesPath),
      serverReload: buildReloadResult(rReload),
    });
  } catch (err) {
    return sendJson(res, 500, { ok: false, status: 500, error: String(err?.message || err) });
  }
}

export async function handleResetSkillEntry(skillId, ctx) {
  const { versionsDir, overridesPath, tableCache, callGameAdminApi, reloadAndFetchSpawns } = ctx;
  const numId = Number(skillId);
  const key = String(skillId ?? '').trim();
  if (!key || !(numId > 0)) {
    return { ok: false, status: 400, error: `Invalid skill id: ${skillId}` };
  }
  const ov = readOverrides(overridesPath);
  let ovChanged = false;
  if (ov.skillExtras && key in ov.skillExtras) { delete ov.skillExtras[key]; ovChanged = true; }
  if (ov.skillCooldownMs && key in ov.skillCooldownMs) { delete ov.skillCooldownMs[key]; ovChanged = true; }
  if (ov.bossSkillConfigs && key in ov.bossSkillConfigs) { delete ov.bossSkillConfigs[key]; ovChanged = true; }

  const origSkill = ov.skillOriginals?.[key] || null;
  const serverSkillPath = path.join(versionsDir, 'version_skill');
  const current = parseVersionSkill(serverSkillPath);
  let restoredBinary = false;
  let skillVersion = current.skillVersion;
  let skill = null;

  if (origSkill) {
    const idx = current.skills.findIndex(s => s.id === numId);
    if (idx >= 0) {
      current.skills[idx] = structuredClone(origSkill);
      skillVersion = current.skillVersion + 1;
      fs.writeFileSync(serverSkillPath, serializeVersionSkill(skillVersion, current.skills, current.trailingBytes));
      tableCache?.delete(serverSkillPath);
      skill = current.skills[idx];
      restoredBinary = true;
    }
    delete ov.skillOriginals[key];
    ovChanged = true;
  }
  if (!skill) {
    skill = current.skills.find(s => s.id === numId) || null;
  }
  if (ovChanged) {
    if (!ov._studioMeta) ov._studioMeta = { rev: 0, entryRevs: {} };
    ov._studioMeta.rev = Number(ov._studioMeta.rev || 0) + 1;
    ov._studioMeta.entryRevs[`skill:${key}`] = Number(ov._studioMeta.entryRevs[`skill:${key}`] || 0) + 1;
    writeOverrides(overridesPath, ov);
  }

  let rReload = { ok: false, offline: true, status: 0, error: 'Game Server offline' };
  let rSpawns = { ok: false, data: null };
  if (typeof reloadAndFetchSpawns === 'function') {
    ({ rReload, rSpawns } = await reloadAndFetchSpawns());
  } else if (typeof callGameAdminApi === 'function') {
    rReload = await callGameAdminApi('/api/reload?dataOnly=1', { method: 'POST', timeoutMs: 15000 });
    rSpawns = await callGameAdminApi('/api/world-spawns');
  }
  return {
    ok: true,
    restoredBinary,
    skill,
    skillVersion,
    overrides: readOverrides(overridesPath),
    serverReload: buildReloadResult(rReload),
    worldSpawns: rSpawns?.ok ? rSpawns.data : null,
  };
}

function resolveAccountPath(playersDir, rawUsername) {
  const raw = String(rawUsername || '').trim();
  if (!raw) return null;
  const baseDir = path.resolve(playersDir);
  const rawClean = raw.replace(/[^a-zA-Z0-9_\-.]/g, '').replace(/^\.+/, '');
  const normalized = raw.toLowerCase().replace(/[^a-z0-9_-]/g, '_');
  const candidates = [];
  if (rawClean && !rawClean.includes('..')) candidates.push(path.join(baseDir, `${rawClean}.json`));
  if (normalized) {
    const normPath = path.join(baseDir, `${normalized}.json`);
    if (!candidates.includes(normPath)) candidates.push(normPath);
  }
  return candidates.find(p => path.resolve(p).startsWith(baseDir + path.sep) && fs.existsSync(p)) || '';
}

export async function handleSaveAccount(req, res, ctx) {
  const { readJsonBody, sendJson, playersDir, overridesPath, getItemData, callGameAdminApi, getCachedItemDefaults } = ctx;
  try {
    const body = await readJsonBody(req);
    const accPath = resolveAccountPath(playersDir, body.username);
    if (accPath === null) return sendJson(res, 400, { ok: false, status: 400, error: 'Missing username' });
    if (!accPath) return sendJson(res, 404, { ok: false, status: 404, error: 'Account not found' });

    const javaRes = await callGameAdminApi('/api/account/hot-reload', { method: 'POST', body });
    if (!javaRes.ok && !javaRes.offline) {
      return sendJson(res, javaRes.status || 502, { ok: false, status: javaRes.status, error: javaRes.error });
    }

    let acc;
    if (!javaRes.ok && javaRes.offline) {
      const itemsMap = new Map(getItemData().items.map(it => [it.id, it]));
      const ov = readOverrides(overridesPath);
      const cachedDefaults = typeof getCachedItemDefaults === 'function' ? getCachedItemDefaults() : null;
      acc = applyAccountFallback(accPath, body, itemsMap, ov.itemOptionConfigs, cachedDefaults);
    } else {
      acc = sanitizeAccountForClient(JSON.parse(fs.readFileSync(accPath, 'utf8')));
    }

    return sendJson(res, 200, {
      ok: true,
      accounts: readAccounts(playersDir),
      account: sanitizeAccountForClient(acc),
      liveSync: javaRes.ok ? javaRes.data : { ok: false, offline: true, error: javaRes.error },
      serverReload: buildReloadResult(javaRes),
    });
  } catch (err) {
    const status = err?.statusCode || 500;
    return sendJson(res, status, { ok: false, status, error: String(err?.message || err) });
  }
}
