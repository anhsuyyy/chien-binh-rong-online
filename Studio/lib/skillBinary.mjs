import fs from 'node:fs';
import { JavaDataReader, JavaDataWriter } from './binaryCodec.mjs';

export function parseVersionSkill(filePath) {
  const fullBuf = fs.readFileSync(filePath);
  const r = new JavaDataReader(fullBuf);
  const skillVersion = r.readInt();
  const count = r.readInt();
  const skills = [];

  for (let i = 0; i < count; i++) {
    const id = r.readInt();
    const name = r.readUTF();
    const skillType = r.readInt();
    const description = r.readUTF();
    const iconPath = r.readUTF();
    const levelCount = r.readUnsignedByte();
    const levels = [];
    for (let j = 0; j < levelCount; j++) {
      levels.push({
        level: r.readUnsignedByte(),
        attackRangeX: r.readFloat(),
        attackRangeY: r.readFloat(),
        manaCostType: r.readByte(),
        manaCost: r.readInt(),
        unkByte1: r.readByte(),
        damagePercent: r.readInt(),
        unkByte2: r.readByte(),
        unkByte3: r.readByte(),
        unkInt1: r.readInt(),
        unkInt2: r.readInt(),
        cooldownMs: r.readInt(),
        effectAnimId: r.readInt(),
        description: r.readUTF(),
        reqSkillPoints: r.readInt(),
        reqPlayerLevel: r.readInt(),
        extraParam: r.readInt(),
      });
    }
    const maxLevel = levels.reduce((best, cur) => (!best || cur.level > best.level ? cur : best), levels[0] || null);
    skills.push({
      id,
      name,
      skillType,
      description,
      iconPath,
      iconId: parseInt(iconPath, 10) || -1,
      maxLevel,
      levels,
    });
  }

  const trailingBytes = Buffer.from(fullBuf.subarray(r.pos));
  const effectCount = r.readInt();
  const skillEffects = [];
  for (let i = 0; i < effectCount; i++) {
    const effectId = r.readInt();
    const fps = r.readUnsignedByte();
    const n = r.readUnsignedByte();
    const frames = [];
    for (let j = 0; j < n; j++) {
      const fid = parseInt(r.readUTF(), 10);
      if (!Number.isNaN(fid)) frames.push(fid);
    }
    skillEffects.push({ effectId, fps, frames });
  }
  return { skillVersion, skills, skillEffects, trailingBytes };
}

function fmtNum(v) {
  const n = Number(v) || 0;
  return Number.isInteger(n) ? String(n) : String(Number(n.toFixed(2)));
}

function fmtCdSec(ms) {
  return fmtNum((Number(ms) || 0) / 1000);
}

export function formatSkillLevelDescription(
  skillName, lvObj, nextLvObj, extraCur = null, extraNext = null, isBossSkill = false, bossCdConfig = null
) {
  if (isBossSkill) {
    const lines = [`[#FFE040]${skillName}[reset]`];
    if (Number(lvObj.damagePercent) > 0) {
      lines.push(`- Gây sát thương cố định [#FFE040]${lvObj.damagePercent}%[reset] Tấn công`);
    }
    const durSec = Number(bossCdConfig?.durationSec || 0);
    if (durSec > 0) {
      lines.push(`- Hiệu lực: [#7CFF5B]${fmtNum(durSec)}[reset] giây`);
    }
    if (bossCdConfig && bossCdConfig.useRandomCd) {
      const minS = Math.max(0.2, Number(bossCdConfig.minCdSec ?? 5));
      const maxS = Math.max(minS, Number(bossCdConfig.maxCdSec ?? 10));
      lines.push(`- Hồi chiêu [#7CFF5B]ngẫu nhiên ${fmtNum(minS)} - ${fmtNum(maxS)} giây[reset] mỗi lần thi triển`);
    } else {
      const cdS = (bossCdConfig && bossCdConfig.cdSec != null)
        ? Math.max(0.2, Number(bossCdConfig.cdSec))
        : Math.max(0.2, (Number(lvObj.cooldownMs) || 500) / 1000);
      lines.push(`- Hồi chiêu cố định [#FFE040]${fmtNum(cdS)}[reset] giây`);
    }
    return lines.join('\r\n');
  }

  const isLazeKi = /Makankosappo/i.test(skillName);
  const isSelfExplode = /Tự phát nổ|Vụ Nổ Cuối Cùng|Bom Hi Sinh/i.test(skillName);
  const lines = [];
  if (isLazeKi && Number(lvObj.damagePercent) > 0) {
    lines.push(`Sát thương: [#FFE040]${lvObj.damagePercent}%[reset] KI hiện có (xuyên giáp)`);
  } else if (isSelfExplode && (Number(extraCur?.effectPercent) > 0 || Number(lvObj.damagePercent) > 0)) {
    const hpPct = Number(extraCur?.effectPercent) || Number(lvObj.damagePercent);
    lines.push(`Sát thương: [#FFE040]${hpPct}%[reset] HP tối đa`);
  } else if (Number(lvObj.damagePercent) > 0) {
    lines.push(`Sát thương: [#FFE040]${lvObj.damagePercent}%[reset] Sức đánh`);
  } else if (extraCur && (Number(extraCur.effectPercent) > 0 || Number(extraCur.durationSec) > 0)) {
    const parts = [];
    if (Number(extraCur.effectPercent) > 0) parts.push(`[#FFE040]+${extraCur.effectPercent}%[reset] hiệu lực`);
    if (Number(extraCur.durationSec) > 0) parts.push(`[#FFE040]${extraCur.durationSec}[reset] giây`);
    lines.push(`Tác dụng: ${parts.join(', ')}`);
  } else {
    lines.push(`Tác dụng: Kích hoạt kỹ năng`);
  }
  lines.push(`Hồi chiêu: [#FFE040]${fmtCdSec(lvObj.cooldownMs)}[reset] giây`);
  if (skillName === 'Kaioken') {
    const mpUnit = Number(lvObj.manaCostType) === 2 ? '% KI' : ' KI';
    lines.push(`KI tiêu hao: [#FF6B5B]10% HP[reset], [#FFE040]${lvObj.manaCost}[reset]${mpUnit}`);
  } else if (Number(lvObj.manaCostType) === 3) {
    lines.push(`KI tiêu hao: [#FFE040]100%[reset] KI hiện có`);
  } else if (Number(lvObj.manaCost) > 0) {
    const unit = Number(lvObj.manaCostType) === 2 ? '%' : '';
    lines.push(`KI tiêu hao: [#FFE040]${lvObj.manaCost}${unit}[reset] KI`);
  } else {
    lines.push(`KI tiêu hao: [#7CFF5B]0[reset] KI`);
  }
  return lines.join('\r\n');
}

export function serializeVersionSkill(skillVersion, skills, trailingBytes) {
  const w = new JavaDataWriter(131072);
  w.writeInt(skillVersion);
  w.writeInt(skills.length);

  for (const sk of skills) {
    w.writeInt(sk.id);
    w.writeUTF(sk.name);
    w.writeInt(sk.skillType ?? 1);
    w.writeUTF(sk.description ?? '');
    const iconStr = sk.iconId != null && Number(sk.iconId) > 0
      ? String(Number(sk.iconId))
      : String(sk.iconPath ?? '');
    w.writeUTF(iconStr);
    const levels = sk.levels || [];
    w.writeUnsignedByte(levels.length);
    for (const lv of levels) {
      w.writeUnsignedByte(lv.level);
      w.writeFloat(lv.attackRangeX ?? 100);
      w.writeFloat(lv.attackRangeY ?? 100);
      w.writeByte(lv.manaCostType ?? 1);
      w.writeInt(lv.manaCost ?? 0);
      w.writeByte(lv.unkByte1 ?? 0);
      w.writeInt(lv.damagePercent ?? 0);
      w.writeByte(lv.unkByte2 ?? 1);
      w.writeByte(lv.unkByte3 ?? 1);
      w.writeInt(lv.unkInt1 ?? 0);
      w.writeInt(lv.unkInt2 ?? 0);
      w.writeInt(lv.cooldownMs ?? 500);
      w.writeInt(lv.effectAnimId ?? -1);
      w.writeUTF(lv.description ?? '');
      w.writeInt(lv.reqSkillPoints ?? 1);
      w.writeInt(lv.reqPlayerLevel ?? 1);
      w.writeInt(lv.extraParam ?? 0);
    }
  }

  if (trailingBytes && trailingBytes.length > 0) {
    w.writeRawBuffer(trailingBytes);
  } else {
    w.writeInt(0);
  }
  return w.toBuffer();
}
