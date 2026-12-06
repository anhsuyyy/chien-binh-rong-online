import fs from 'node:fs';
import path from 'node:path';

export class JavaDataReader {
  constructor(buffer) {
    this.buf = buffer;
    this.pos = 0;
  }

  readInt() {
    const v = this.buf.readInt32BE(this.pos);
    this.pos += 4;
    return v;
  }

  readFloat() {
    const v = this.buf.readFloatBE(this.pos);
    this.pos += 4;
    return v;
  }

  readByte() {
    const v = this.buf.readInt8(this.pos);
    this.pos += 1;
    return v;
  }

  readBoolean() {
    const v = this.buf[this.pos] !== 0;
    this.pos += 1;
    return v;
  }

  readUnsignedShort() {
    const v = this.buf.readUInt16BE(this.pos);
    this.pos += 2;
    return v;
  }

  readUTF() {
    const len = this.readUnsignedShort();
    const end = this.pos + len;
    const chars = [];
    while (this.pos < end) {
      const b = this.buf[this.pos++];
      if (b < 0x80) {
        chars.push(String.fromCharCode(b));
      } else if ((b & 0xe0) === 0xc0) {
        const b2 = this.buf[this.pos++];
        chars.push(String.fromCharCode(((b & 0x1f) << 6) | (b2 & 0x3f)));
      } else {
        const b2 = this.buf[this.pos++];
        const b3 = this.buf[this.pos++];
        chars.push(String.fromCharCode(((b & 0x0f) << 12) | ((b2 & 0x3f) << 6) | (b3 & 0x3f)));
      }
    }
    return chars.join('');
  }
}

function parseBound(type, oneWay, dataStr) {
  const parts = dataStr.split('|').map(Number);
  if (type === 2) {
    return {
      type,
      oneWay,
      centerX: parts[0] || 0,
      centerY: parts[1] || 0,
      width: 0,
      height: 0,
      vertices: parts.slice(2),
    };
  }
  return {
    type,
    oneWay,
    centerX: parts[0] || 0,
    centerY: parts[1] || 0,
    width: parts[2] || 0,
    height: parts[3] || 0,
    vertices: [],
  };
}

function readParallaxGroups(r) {
  const groupCount = r.readInt();
  const groups = [];
  for (let i = 0; i < groupCount; i++) {
    const parallaxFactorX = r.readFloat();
    const parallaxFactorY = r.readFloat();
    const imageCount = r.readInt();
    const images = [];
    for (let j = 0; j < imageCount; j++) {
      images.push({
        imageName: r.readUTF(),
        baseX: r.readFloat(),
        baseY: r.readFloat(),
        width: r.readInt(),
        height: r.readInt(),
        autoScroll: r.readBoolean(),
        scrollSpeed: r.readFloat(),
        clampToCameraTop: r.readBoolean(),
      });
    }
    groups.push({ parallaxFactorX, parallaxFactorY, images });
  }
  return groups;
}

export function parseVersionMap(filePath) {
  const r = new JavaDataReader(fs.readFileSync(filePath));
  const mapVersion = r.readInt();
  const mapCount = r.readInt();
  const maps = [];

  for (let m = 0; m < mapCount; m++) {
    const id = r.readInt();
    const name = r.readUTF();
    const tileWidth = r.readInt();
    const tileHeight = r.readInt();
    const widthInTiles = r.readInt();
    const heightInTiles = r.readInt();

    const tilesetCount = r.readByte();
    for (let i = 0; i < tilesetCount; i++) {
      r.readUTF();
      r.readInt();
      r.readInt();
      r.readInt();
    }

    const boundCount = r.readInt();
    const bounds = [];
    for (let i = 0; i < boundCount; i++) {
      const type = r.readByte();
      const oneWay = r.readBoolean();
      const dataStr = r.readUTF();
      if (type >= 0 && type <= 2) {
        bounds.push(parseBound(type, oneWay, dataStr));
      }
    }

    const backgroundGroups = readParallaxGroups(r);
    const midgroundGroups = readParallaxGroups(r);
    const foregroundGroups = readParallaxGroups(r);

    const decorLayerCount = Math.max(0, r.readByte());
    const decorLayers = [];
    for (let i = 0; i < decorLayerCount; i++) {
      const list = [];
      const n = r.readByte();
      for (let j = 0; j < n; j++) {
        list.push({
          animationId: r.readInt(),
          x: r.readFloat(),
          y: r.readFloat(),
        });
      }
      decorLayers.push(list);
    }

    const particleCount = r.readByte();
    const particles = [];
    for (let i = 0; i < particleCount; i++) {
      particles.push({
        particleName: r.readUTF(),
        layerIndex: r.readByte(),
        drawAnchor: r.readByte(),
        offsetX: r.readFloat(),
        offsetY: r.readFloat(),
      });
    }

    maps.push({
      id,
      name,
      sourceType: 'binary',
      pixelWidth: tileWidth * widthInTiles,
      pixelHeight: tileHeight * heightInTiles,
      bounds,
      backgroundGroups,
      midgroundGroups,
      foregroundGroups,
      decorLayers,
      particles,
    });
  }

  const mobCount = r.readInt();
  const mobTemplates = [];
  for (let i = 0; i < mobCount; i++) {
    const mob = {
      id: r.readInt(),
      name: r.readUTF(),
      moveType: r.readInt(),
      wanderRange: r.readInt(),
      bodySize: r.readInt(),
      drawOffsetX: r.readInt(),
      drawOffsetY: r.readInt(),
      variants: [],
    };
    const variantCount = r.readByte();
    for (let j = 0; j < variantCount; j++) {
      mob.variants.push({
        variantId: r.readInt(),
        displayName: r.readUTF(),
        animationSetId: r.readInt(),
        moveSpeed: r.readInt(),
        effectLayerId: r.readInt(),
        hpBarSizeMode: r.readByte(),
      });
    }
    mobTemplates.push(mob);
  }

  const effectCount = r.readInt();
  for (let i = 0; i < effectCount; i++) {
    r.readInt();
    r.readInt();
    r.readInt();
    const n = r.readByte();
    for (let j = 0; j < n; j++) r.readInt();
  }

  const npcCount = r.readInt();
  const npcTemplates = [];
  for (let i = 0; i < npcCount; i++) {
    const id = r.readInt();
    const name = r.readUTF();
    const n = r.readByte();
    const frames = [];
    for (let j = 0; j < n; j++) {
      const f = parseInt(r.readUTF(), 10);
      if (!Number.isNaN(f)) frames.push(f);
    }
    const frameOffsetX = r.readInt();
    const frameOffsetY = r.readInt();
    const turnToFacePlayer = r.readBoolean();
    r.readBoolean();
    npcTemplates.push({
      id,
      name,
      frameOffsetX,
      frameOffsetY,
      turnToFacePlayer,
      frames,
      avatar: frames[0] || -1,
    });
  }

  const bgAnimCount = r.readInt();
  const backgroundAnimations = {};
  for (let i = 0; i < bgAnimCount; i++) {
    const animationId = r.readInt();
    const framesPerSecond = r.readInt();
    const n = Math.max(0, r.readByte());
    const frameImageNames = [];
    for (let j = 0; j < n; j++) frameImageNames.push(r.readUTF());
    backgroundAnimations[animationId] = { animationId, framesPerSecond, frameImageNames };
  }

  return { mapVersion, maps, mobTemplates, npcTemplates, backgroundAnimations };
}

export function parseAnimationSets(filePath, fixOzaru = false) {
  const r = new JavaDataReader(fs.readFileSync(filePath));
  const version = r.readInt();
  const count = r.readInt();
  const sets = [];
  for (let i = 0; i < count; i++) {
    const id = r.readInt();
    const clipCount = r.readByte();
    const clips = {};
    for (let j = 0; j < clipCount; j++) {
      const name = r.readUTF();
      const frameCount = Math.max(0, r.readByte());
      const frames = [];
      for (let k = 0; k < frameCount; k++) {
        const fid = r.readInt();
        frames.push(fid);
      }
      clips[name] = frames;
    }
    sets.push({ id, clips });
  }
  return { version, sets };
}

export class JavaDataWriter {
  constructor(initialSize = 65536) {
    this.buf = Buffer.allocUnsafe(initialSize);
    this.pos = 0;
  }

  ensure(extra) {
    if (this.pos + extra <= this.buf.length) return;
    let nextLen = this.buf.length * 2;
    while (nextLen < this.pos + extra) nextLen *= 2;
    const next = Buffer.allocUnsafe(nextLen);
    this.buf.copy(next, 0, 0, this.pos);
    this.buf = next;
  }

  writeInt(v) {
    this.ensure(4);
    this.buf.writeInt32BE(Number(v) | 0, this.pos);
    this.pos += 4;
  }

  writeFloat(v) {
    this.ensure(4);
    this.buf.writeFloatBE(Number(v) || 0, this.pos);
    this.pos += 4;
  }

  writeByte(v) {
    this.ensure(1);
    this.buf.writeInt8((Number(v) << 24) >> 24, this.pos);
    this.pos += 1;
  }

  writeUnsignedShort(v) {
    this.ensure(2);
    this.buf.writeUInt16BE(Number(v) & 0xffff, this.pos);
    this.pos += 2;
  }

  writeUTF(str) {
    const s = String(str ?? '');
    const bytes = [];
    for (let i = 0; i < s.length; i++) {
      const c = s.charCodeAt(i);
      if (c >= 0x0001 && c <= 0x007f) {
        bytes.push(c);
      } else if (c > 0x07ff) {
        bytes.push(0xe0 | ((c >> 12) & 0x0f));
        bytes.push(0x80 | ((c >> 6) & 0x3f));
        bytes.push(0x80 | (c & 0x3f));
      } else {
        bytes.push(0xc0 | ((c >> 6) & 0x1f));
        bytes.push(0x80 | (c & 0x3f));
      }
    }
    this.writeUnsignedShort(bytes.length);
    this.ensure(bytes.length);
    for (let i = 0; i < bytes.length; i++) {
      this.buf[this.pos++] = bytes[i];
    }
  }

  writeRawBuffer(raw) {
    if (!raw || !raw.length) return;
    this.ensure(raw.length);
    raw.copy(this.buf, this.pos);
    this.pos += raw.length;
  }

  toBuffer() {
    return this.buf.subarray(0, this.pos);
  }
}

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
    const levelCount = r.readByte();
    const levels = [];
    for (let j = 0; j < levelCount; j++) {
      const level = r.readByte();
      const attackRangeX = r.readFloat();
      const attackRangeY = r.readFloat();
      const manaCostType = r.readByte();
      const manaCost = r.readInt();
      const unkByte1 = r.readByte();
      const damagePercent = r.readInt();
      const unkByte2 = r.readByte();
      const unkByte3 = r.readByte();
      const unkInt1 = r.readInt();
      const unkInt2 = r.readInt();
      const cooldownMs = r.readInt();
      const effectAnimId = r.readInt();
      const lvlDesc = r.readUTF();
      const reqSkillPoints = r.readInt();
      const reqPlayerLevel = r.readInt();
      const extraParam = r.readInt();
      levels.push({
        level,
        attackRangeX,
        attackRangeY,
        manaCostType,
        manaCost,
        unkByte1,
        damagePercent,
        unkByte2,
        unkByte3,
        unkInt1,
        unkInt2,
        cooldownMs,
        effectAnimId,
        description: lvlDesc,
        reqSkillPoints,
        reqPlayerLevel,
        extraParam,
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

  const skillsEndPos = r.pos;
  const trailingBytes = Buffer.from(fullBuf.subarray(skillsEndPos));

  const effectCount = r.readInt();
  const skillEffects = [];
  for (let i = 0; i < effectCount; i++) {
    const effectId = r.readInt();
    const fps = r.readByte();
    const n = r.readByte();
    const frames = [];
    for (let j = 0; j < n; j++) {
      const fid = parseInt(r.readUTF(), 10);
      if (!Number.isNaN(fid)) frames.push(fid);
    }
    skillEffects.push({ effectId, fps, frames });
  }

  return { skillVersion, skills, skillEffects, trailingBytes };
}

function fmtCdSec(ms) {
  const s = (Number(ms) || 0) / 1000;
  return Number.isInteger(s) ? String(s) : String(Number(s.toFixed(2)));
}

export function formatSkillLevelDescription(skillName, lvObj, nextLvObj, extraCur = null, extraNext = null, isBossSkill = false) {
  if (isBossSkill) {
    const lines = [`[#fff600]${skillName}[reset]`];
    if (Number(lvObj.damagePercent) > 0) {
      lines.push(`- Gây sát thương cố định [#fff600]${lvObj.damagePercent}%[reset] Tấn công`);
    }
    if (Number(lvObj.cooldownMs) <= 600) {
      lines.push(`- Hồi chiêu cố định [#fff600]0.5[reset] giây`);
    } else {
      lines.push(`- Hồi chiêu [#85ff4d]ngẫu nhiên 5 – 15 giây[reset] mỗi lần thi triển`);
    }
    return lines.join('\r\n');
  }
  const isLazeKi = /Makankosappo/i.test(skillName);
  const isSelfExplode = /Tự phát nổ|Vụ Nổ Cuối Cùng|Bom Hi Sinh/i.test(skillName);
  const isBeamFixed = /Kamejoko|Masenko|Antomic/i.test(skillName);

  const lines = [`[#fff600]${skillName} Cấp ${lvObj.level}[reset]`];
  if (isLazeKi && Number(lvObj.damagePercent) > 0) {
    lines.push(`- Sát thương xuyên giáp bằng [#fff600]${lvObj.damagePercent}%[reset] KI hiện có`);
  } else if (isSelfExplode && (Number(extraCur?.effectPercent) > 0 || Number(lvObj.damagePercent) > 0)) {
    const hpPct = Number(extraCur?.effectPercent) || Number(lvObj.damagePercent);
    lines.push(`- Phát nổ gây sát thương bằng [#fff600]${hpPct}%[reset] HP tối đa`);
  } else if (Number(lvObj.damagePercent) > 0) {
    lines.push(`- Gây sát thương bằng [#fff600]${lvObj.damagePercent}%[reset] Tấn công`);
  }
  if (!isSelfExplode && extraCur && Number(extraCur.effectPercent) > 0) {
    lines.push(`- Hiệu lực kỹ năng: [#fff600]${extraCur.effectPercent}%[reset]`);
  }
  if (extraCur && Number(extraCur.durationSec) > 0) {
    if (skillName === 'Thái Dương Hạ San') {
      lines.push(`- Làm choáng trong [#fff600]${extraCur.durationSec}[reset] giây`);
    } else {
      lines.push(`- Thời gian hiệu lực: [#fff600]${extraCur.durationSec}[reset] giây`);
    }
  }
  if (Number(lvObj.attackRangeX) > 0) {
    if (isBeamFixed || isLazeKi) {
      lines.push(`- Tầm bắn cố định: [#fff600]${Math.round(lvObj.attackRangeX)}px[reset]`);
    } else {
      lines.push(`- Phạm vi tác dụng: bán kính [#fff600]${Math.round(lvObj.attackRangeX)}px[reset]`);
    }
  }
  if (Number(lvObj.cooldownMs) > 0) {
    lines.push(`- Hồi chiêu [#fff600]${fmtCdSec(lvObj.cooldownMs)}[reset] giây`);
  }
  if (skillName === 'Kaioken') {
    const mpUnit = Number(lvObj.manaCostType) === 2 ? '% KI' : ' KI';
    lines.push(`- Tiêu hao [#ff6b6b]10% HP[reset] & [#fff600]${lvObj.manaCost}[reset]${mpUnit}`);
  } else if (Number(lvObj.manaCostType) === 3) {
    lines.push(`- Tiêu hao [#fff600]100% KI[reset] hiện có`);
  } else if (Number(lvObj.manaCost) > 0) {
    const unit = Number(lvObj.manaCostType) === 2 ? '% KI' : (Number(lvObj.manaCostType) === 4 ? ' KI/s' : ' KI');
    lines.push(`- Tiêu hao [#fff600]${lvObj.manaCost}[reset]${unit}`);
  }
  if (nextLvObj) {
    lines.push('');
    lines.push(`[#85ff4d]Cấp ${nextLvObj.level}[reset]`);
    if (isLazeKi && Number(nextLvObj.damagePercent) > 0) {
      lines.push(`- Sát thương xuyên giáp bằng [#85ff4d]${nextLvObj.damagePercent}%[reset] KI hiện có`);
    } else if (isSelfExplode && (Number(extraNext?.effectPercent) > 0 || Number(nextLvObj.damagePercent) > 0)) {
      const hpPctNext = Number(extraNext?.effectPercent) || Number(nextLvObj.damagePercent);
      lines.push(`- Phát nổ gây sát thương bằng [#85ff4d]${hpPctNext}%[reset] HP tối đa`);
    } else if (Number(nextLvObj.damagePercent) > 0) {
      lines.push(`- Gây sát thương bằng [#85ff4d]${nextLvObj.damagePercent}%[reset] Tấn công`);
    }
    if (!isSelfExplode && extraNext && Number(extraNext.effectPercent) > 0) {
      lines.push(`- Hiệu lực kỹ năng: [#85ff4d]${extraNext.effectPercent}%[reset]`);
    }
    if (extraNext && Number(extraNext.durationSec) > 0) {
      if (skillName === 'Thái Dương Hạ San') {
        lines.push(`- Làm choáng trong [#85ff4d]${extraNext.durationSec}[reset] giây`);
      } else {
        lines.push(`- Thời gian hiệu lực: [#85ff4d]${extraNext.durationSec}[reset] giây`);
      }
    }
    if (!isBeamFixed && !isLazeKi && Number(nextLvObj.attackRangeX) > 0
        && Math.round(nextLvObj.attackRangeX) !== Math.round(lvObj.attackRangeX || 0)) {
      lines.push(`- Phạm vi tác dụng: bán kính [#85ff4d]${Math.round(nextLvObj.attackRangeX)}px[reset]`);
    }
    if (Number(nextLvObj.cooldownMs) > 0) {
      lines.push(`- Hồi chiêu [#85ff4d]${fmtCdSec(nextLvObj.cooldownMs)}[reset] giây`);
    }
    if (skillName === 'Kaioken') {
      const mpUnit = Number(nextLvObj.manaCostType) === 2 ? '% KI' : ' KI';
      lines.push(`- Tiêu hao [#ff6b6b]10% HP[reset] & [#85ff4d]${nextLvObj.manaCost}[reset]${mpUnit}`);
    } else if (Number(nextLvObj.manaCostType) === 3) {
      lines.push(`- Tiêu hao [#85ff4d]100% KI[reset] hiện có`);
    } else if (Number(nextLvObj.manaCost) > 0) {
      const unit = Number(nextLvObj.manaCostType) === 2 ? '% KI' : (Number(nextLvObj.manaCostType) === 4 ? ' KI/s' : ' KI');
      lines.push(`- Tiêu hao [#85ff4d]${nextLvObj.manaCost}[reset]${unit}`);
    }
  }
  return lines.join('\r\n');
}

function serializeBoundDataStr(b) {
  const cx = Number(Number(b.centerX || 0).toFixed(2));
  const cy = Number(Number(b.centerY || 0).toFixed(2));
  if (Number(b.type) === 2 && Array.isArray(b.vertices) && b.vertices.length >= 4) {
    return [cx, cy, ...b.vertices.map(v => Number(Number(v || 0).toFixed(2)))].join('|');
  }
  const w = Math.max(4, Number(Number(b.width || 40).toFixed(2)));
  const h = Math.max(4, Number(Number(b.height || 20).toFixed(2)));
  return `${cx}|${cy}|${w}|${h}`;
}

function skipParallaxGroups(r) {
  const groupCount = r.readInt();
  for (let i = 0; i < groupCount; i++) {
    r.readFloat();
    r.readFloat();
    const imageCount = r.readInt();
    for (let j = 0; j < imageCount; j++) {
      r.readUTF();
      r.readFloat();
      r.readFloat();
      r.readInt();
      r.readInt();
      r.readBoolean();
      r.readFloat();
      r.readBoolean();
    }
  }
}

/**
 * Surgically patches map Title (`name`) and collision `bounds` in a `version_map` binary buffer
 * while preserving 100% of tilesets, parallax layers, decor animations, particles, mobs, effects, NPCs & bgAnims!
 */
export function patchVersionMapBuffer(fullBuf, patchesByMapId) {
  const r = new JavaDataReader(fullBuf);
  const oldMapVersion = r.readInt();
  const mapCount = r.readInt();
  const nextMapVersion = oldMapVersion + 1;

  const w = new JavaDataWriter(fullBuf.length + 32768);
  w.writeInt(nextMapVersion);
  w.writeInt(mapCount);

  for (let m = 0; m < mapCount; m++) {
    const mapStartPos = r.pos;
    const id = r.readInt();
    const origName = r.readUTF();
    const afterNamePos = r.pos;

    // tileW, tileH, cols, rows
    r.readInt(); r.readInt(); r.readInt(); r.readInt();
    const tilesetCount = r.readByte();
    for (let i = 0; i < tilesetCount; i++) {
      r.readUTF(); r.readInt(); r.readInt(); r.readInt();
    }

    const beforeBoundsPos = r.pos;
    const boundCount = r.readInt();
    for (let i = 0; i < boundCount; i++) {
      r.readByte();
      r.readBoolean();
      r.readUTF();
    }
    const afterBoundsPos = r.pos;

    skipParallaxGroups(r);
    skipParallaxGroups(r);
    skipParallaxGroups(r);

    const decorLayerCount = Math.max(0, r.readByte());
    for (let i = 0; i < decorLayerCount; i++) {
      const n = r.readByte();
      for (let j = 0; j < n; j++) {
        r.readInt(); r.readFloat(); r.readFloat();
      }
    }
    const particleCount = r.readByte();
    for (let i = 0; i < particleCount; i++) {
      r.readUTF(); r.readByte(); r.readByte(); r.readFloat(); r.readFloat();
    }
    const mapEndPos = r.pos;

    const patch = patchesByMapId?.[id] || patchesByMapId?.[String(id)];
    if (!patch) {
      w.writeRawBuffer(fullBuf.subarray(mapStartPos, mapEndPos));
    } else {
      w.writeInt(id);
      const newName = (typeof patch.name === 'string' && patch.name.trim()) ? patch.name.trim() : origName;
      w.writeUTF(newName);
      w.writeRawBuffer(fullBuf.subarray(afterNamePos, beforeBoundsPos));

      if (Array.isArray(patch.bounds)) {
        w.writeInt(patch.bounds.length);
        for (const b of patch.bounds) {
          const bType = Number(b.type);
          w.writeByte(Number.isFinite(bType) ? bType : 0);
          w.ensure(1);
          w.buf[w.pos++] = b.oneWay ? 1 : 0;
          w.writeUTF(serializeBoundDataStr(b));
        }
      } else {
        w.writeRawBuffer(fullBuf.subarray(beforeBoundsPos, afterBoundsPos));
      }

      w.writeRawBuffer(fullBuf.subarray(afterBoundsPos, mapEndPos));
    }
  }

  // Copy trailing mobTemplates + effects + npcs + backgroundAnimations 1:1 untouched!
  w.writeRawBuffer(fullBuf.subarray(r.pos));
  return { mapVersion: nextMapVersion, buffer: w.toBuffer() };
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
    w.writeByte(levels.length);
    for (const lv of levels) {
      w.writeByte(lv.level);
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

export function readPngSize(filePath) {
  try {
    const fd = fs.openSync(filePath, 'r');
    const buf = Buffer.alloc(24);
    fs.readSync(fd, buf, 0, 24, 0);
    fs.closeSync(fd);
    if (buf[0] === 0x89 && buf[1] === 0x50 && buf[2] === 0x4e && buf[3] === 0x47) {
      return { w: buf.readUInt32BE(16), h: buf.readUInt32BE(20) };
    }
  } catch {}
  return { w: 0, h: 0 };
}
