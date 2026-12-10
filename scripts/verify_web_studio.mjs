import assert from 'node:assert/strict';
import fs from 'node:fs';
import os from 'node:os';
import path from 'node:path';
import { fileURLToPath } from 'node:url';
import { readOverrides, writeOverrides, applyScopedPatch } from '../Studio/lib/studioOverrides.mjs';
import { handleSaveSkills, handleResetSkillEntry } from '../Studio/lib/studioSaveHandlers.mjs';
import { parseVersionSkill } from '../Studio/lib/skillBinary.mjs';
import { parseVersionItem } from '../Studio/lib/binaryCodec.mjs';
import { applyAccountFallback } from '../Studio/lib/accountFallback.mjs';

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const ROOT = path.resolve(__dirname, '..');
const VERSIONS_DIR = path.join(ROOT, 'Server', 'data', 'versions');

const tmpDir = fs.mkdtempSync(path.join(os.tmpdir(), 'tlr_web_studio_test_'));
let passed = 0;
function check(cond, msg) {
  assert.ok(cond, msg);
  passed++;
}

try {
  // 1. Hai tab sửa 2 mục khác nhau -> cả 2 ok & cả 2 đều tồn tại
  const ovPath1 = path.join(tmpDir, 'ov_multi.json');
  const initOv = readOverrides(ovPath1);
  const resTabA = applyScopedPatch(initOv, {
    patch: { shopPriceOverrides: { '248': { gold: 50000, gem: -1 } } },
    baseRevs: { 'shop:248': 0 },
  });
  check(resTabA.ok === true, 'Tab A sửa shop:248 phải ok');
  writeOverrides(ovPath1, resTabA.overrides);

  const resTabB = applyScopedPatch(readOverrides(ovPath1), {
    patch: { expMultiplier: 2 },
    baseRevs: { 'shop:248': 0, 'global:expMultiplier': 0 },
  });
  check(resTabB.ok === true, 'Tab B sửa global:expMultiplier phải ok dù Tab A vừa sửa shop:248');
  writeOverrides(ovPath1, resTabB.overrides);

  const merged = readOverrides(ovPath1);
  check(merged.shopPriceOverrides['248']?.gold === 50000 && merged.expMultiplier === 2,
    'Cả 2 thay đổi shop:248=50000 và expMultiplier=2 phải cùng tồn tại');
  check(merged._studioMeta.entryRevs['shop:248'] === 1 && merged._studioMeta.entryRevs['global:expMultiplier'] === 1,
    'entryRevs phải tăng riêng từng key');

  // 2. Hai tab sửa CÙNG 1 mục -> Tab B stale bị chặn 409 Conflict & giữ nguyên giá Tab A
  const resConflict = applyScopedPatch(merged, {
    patch: { shopPriceOverrides: { '248': { gold: 99999, gem: -1 } } },
    baseRevs: { 'shop:248': 0 },
  });
  check(resConflict.ok === false && resConflict.status === 409 && resConflict.conflict === true,
    'Tab B stale sửa cùng shop:248 phải bị chặn 409 Conflict');
  check(resConflict.conflictKeys?.includes('shop:248'), 'conflictKeys phải chứa shop:248');
  check(readOverrides(ovPath1).shopPriceOverrides['248']?.gold === 50000, 'Giá của Tab A phải được giữ nguyên');

  // 3. Lưu skill #1 (500 -> 2300 -> 3100) trên bản copy tạm & khôi phục binary về đúng 500
  const tmpVersions = path.join(tmpDir, 'versions');
  fs.mkdirSync(tmpVersions, { recursive: true });
  fs.copyFileSync(path.join(VERSIONS_DIR, 'version_skill'), path.join(tmpVersions, 'version_skill'));
  const ovSkillPath = path.join(tmpDir, 'ov_skill.json');
  const tableCache = new Map();
  const mockApi = async () => ({ ok: false, offline: true, status: 0, error: 'offline' });

  const saveSkill = async (cooldownMs) => {
    const parsed = parseVersionSkill(path.join(tmpVersions, 'version_skill'));
    const s1 = structuredClone(parsed.skills.find(s => s.id === 1));
    for (const lv of s1.levels) lv.cooldownMs = cooldownMs;
    let outRes = null;
    await handleSaveSkills({}, {}, {
      readJsonBody: async () => ({ skill: s1 }),
      sendJson: (_r, status, data) => { outRes = { status, data }; },
      versionsDir: tmpVersions,
      overridesPath: ovSkillPath,
      tableCache,
      callGameAdminApi: mockApi,
    });
    return outRes;
  };

  const beforeSkill = parseVersionSkill(path.join(tmpVersions, 'version_skill')).skills.find(s => s.id === 1);
  check(beforeSkill && beforeSkill.levels.every(l => l.cooldownMs === 500), 'Skill #1 ban đầu phải có cooldown=500ms');

  const rSave1 = await saveSkill(2300);
  check(rSave1.status === 200 && rSave1.data.ok === true, 'Lưu skill #1 lên 2300ms phải ok');
  const afterEdit1 = parseVersionSkill(path.join(tmpVersions, 'version_skill')).skills.find(s => s.id === 1);
  check(afterEdit1.levels.every(l => l.cooldownMs === 2300), 'version_skill sau khi lưu phải đọc lại cooldown=2300ms');

  await saveSkill(3100);
  const ovMid = readOverrides(ovSkillPath);
  check(ovMid.skillOriginals['1']?.levels?.[0]?.cooldownMs === 500,
    'Sửa nhiều lần vẫn phải giữ bản sao gốc cooldown=500 trong skillOriginals');

  const rReset = await handleResetSkillEntry(1, {
    versionsDir: tmpVersions,
    overridesPath: ovSkillPath,
    tableCache,
    callGameAdminApi: mockApi,
  });
  check(rReset.ok === true && rReset.restoredBinary === true, 'handleResetSkillEntry(1) phải khôi phục binary');
  const afterReset = parseVersionSkill(path.join(tmpVersions, 'version_skill')).skills.find(s => s.id === 1);
  check(afterReset.levels.every(l => l.cooldownMs === 500), 'version_skill sau reset phải quay về đúng 500ms');
  check(!readOverrides(ovSkillPath).skillOriginals['1'], 'skillOriginals["1"] phải được dọn sạch sau reset');

  // 4. Offline applyAccountFallback (giữ EXP, chặn budget 400, stats 6 dòng #453)
  const itemData = parseVersionItem(path.join(VERSIONS_DIR, 'version_item'));
  const itemsMap = new Map(itemData.items.map(it => [it.id, it]));
  const accPath = path.join(tmpDir, 'test_acc.json');
  const initAcc = {
    username: 'test_acc',
    name: 'TestAcc',
    level: 50,
    exp: 1234,
    gold: 1000,
    gem: 50,
    allocHpPts: 0,
    allocKiPts: 0,
    allocSdPts: 0,
    allocDefPts: 0,
    allocCritPts: 0,
    bagItems: new Array(40).fill(null),
    pet: {
      exists: true,
      classId: 4,
      level: 40,
      exp: 321,
      allocHpPts: 0,
      allocKiPts: 0,
      allocSdPts: 0,
      allocDefPts: 0,
      allocCritPts: 0,
      skillSlots: [[1, 1], [33, 1], [3, 1], [7, 1]],
      bodyItems: new Array(9).fill(null),
    },
  };
  fs.writeFileSync(accPath, JSON.stringify(initAcc, null, 2), 'utf8');

  const accKeepExp = applyAccountFallback(
    accPath,
    { username: 'test_acc', level: 50, gold: 88888, petEdit: { level: 40 } },
    itemsMap,
    {},
    null
  );
  check(accKeepExp.gold === 88888 && accKeepExp.exp === 1234 && accKeepExp.pet.exp === 321,
    'Offline đổi vàng không đổi cấp phải giữ nguyên exp=1234 và pet.exp=321');

  let caughtPlayerBudget = null;
  try {
    applyAccountFallback(
      accPath,
      { username: 'test_acc', level: 10, gold: 111, allocHpPts: 200, allocDefPts: 7 },
      itemsMap,
      {},
      null
    );
  } catch (e) {
    caughtPlayerBudget = e;
  }
  check(caughtPlayerBudget && caughtPlayerBudget.statusCode === 400 && String(caughtPlayerBudget.message).includes('107'),
    'Offline Lv.10 200 HP + 7 Giáp phải ném statusCode=400 chứa 107');
  check(JSON.parse(fs.readFileSync(accPath, 'utf8')).gold === 88888,
    'Lỗi vượt ngân sách không được ghi đè file tài khoản');

  let caughtPetBudget = null;
  try {
    applyAccountFallback(
      accPath,
      { username: 'test_acc', petEdit: { level: 10, allocHpPts: 105 } },
      itemsMap,
      {},
      null
    );
  } catch (e) {
    caughtPetBudget = e;
  }
  check(caughtPetBudget && caughtPetBudget.statusCode === 400,
    'Offline vượt ngân sách điểm Đệ tử phải ném statusCode=400');

  const accBuff = applyAccountFallback(
    accPath,
    { username: 'test_acc', addItems: [{ id: 453 }, { id: 248 }] },
    itemsMap,
    {},
    null
  );
  const item453 = accBuff.bagItems.find(x => x && x.id === 453);
  const item248 = accBuff.bagItems.find(x => x && x.id === 248);
  check(
    JSON.stringify(item453?.opts) === JSON.stringify([[19, 15], [27, 15], [28, 15], [89, 10], [20, 1200], [21, 1200]]),
    'Offline buff #453 Frieza Pod trắng phải có đủ 6 dòng chỉ số thật'
  );
  check(
    JSON.stringify(item248?.opts) === JSON.stringify([[83, 2], [41, 3], [42, 3], [43, 3]]),
    'Offline buff #248 Phụ kiện phải có đủ 4 dòng chỉ số thật'
  );

  const accInf = applyAccountFallback(
    accPath,
    { username: 'test_acc', gold: 'Infinity' },
    itemsMap,
    {},
    null
  );
  const rawAccInf = JSON.parse(fs.readFileSync(accPath, 'utf8'));
  check(accInf.gold === 88888 && rawAccInf.gold === 88888 && rawAccInf.gold !== null,
    'Offline gold="Infinity" không được ghi null vào file JSON tài khoản');

  console.log(`VERIFY_WEB_STUDIO_ALL_GREEN (${passed} checks passed)`);
} finally {
  fs.rmSync(tmpDir, { recursive: true, force: true });
}
