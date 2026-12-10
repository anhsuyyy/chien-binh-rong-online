import fs from 'node:fs';
import { JavaDataReader, JavaDataWriter } from './binaryCodec.mjs';

export { JavaDataReader, JavaDataWriter };
export { parseVersionSkill, serializeVersionSkill, formatSkillLevelDescription } from './skillBinary.mjs';

function parseBound(type, oneWay, dataStr) {
  if (type < 0 || type > 2) {
    return {
      type,
      oneWay,
      rawDataStr: dataStr,
      centerX: 0,
      centerY: 0,
      width: 0,
      height: 0,
      vertices: [],
    };
  }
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

    const tilesetCount = r.readUnsignedByte();
    for (let i = 0; i < tilesetCount; i++) {
      r.readUTF(); r.readInt(); r.readInt(); r.readInt();
    }

    const boundCount = r.readInt();
    const bounds = [];
    for (let i = 0; i < boundCount; i++) {
      const type = r.readUnsignedByte();
      const oneWay = r.readBoolean();
      const dataStr = r.readUTF();
      bounds.push(parseBound(type, oneWay, dataStr));
    }

    const backgroundGroups = readParallaxGroups(r);
    const midgroundGroups = readParallaxGroups(r);
    const foregroundGroups = readParallaxGroups(r);

    const decorLayerCount = r.readUnsignedByte();
    const decorLayers = [];
    for (let i = 0; i < decorLayerCount; i++) {
      const list = [];
      const n = r.readUnsignedByte();
      for (let j = 0; j < n; j++) {
        list.push({ animationId: r.readInt(), x: r.readFloat(), y: r.readFloat() });
      }
      decorLayers.push(list);
    }

    const particleCount = r.readUnsignedByte();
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
    const variantCount = r.readUnsignedByte();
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
    r.readInt(); r.readInt(); r.readInt();
    const n = r.readUnsignedByte();
    for (let j = 0; j < n; j++) r.readInt();
  }

  const npcCount = r.readInt();
  const npcTemplates = [];
  for (let i = 0; i < npcCount; i++) {
    const id = r.readInt();
    const name = r.readUTF();
    const n = r.readUnsignedByte();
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
    const n = r.readUnsignedByte();
    const frameImageNames = [];
    for (let j = 0; j < n; j++) frameImageNames.push(r.readUTF());
    backgroundAnimations[animationId] = { animationId, framesPerSecond, frameImageNames };
  }

  return { mapVersion, maps, mobTemplates, npcTemplates, backgroundAnimations };
}

export function parseAnimationSets(filePath) {
  const r = new JavaDataReader(fs.readFileSync(filePath));
  const version = r.readInt();
  const count = r.readInt();
  const sets = [];
  for (let i = 0; i < count; i++) {
    const id = r.readInt();
    const clipCount = r.readUnsignedByte();
    const clips = {};
    for (let j = 0; j < clipCount; j++) {
      const name = r.readUTF();
      const frameCount = r.readUnsignedByte();
      const frames = [];
      for (let k = 0; k < frameCount; k++) frames.push(r.readInt());
      clips[name] = frames;
    }
    sets.push({ id, clips });
  }
  return { version, sets };
}

function serializeBoundDataStr(b) {
  if ((Number(b.type) < 0 || Number(b.type) > 2) && typeof b.rawDataStr === 'string') {
    return b.rawDataStr;
  }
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
    r.readFloat(); r.readFloat();
    const imageCount = r.readInt();
    for (let j = 0; j < imageCount; j++) {
      r.readUTF(); r.readFloat(); r.readFloat(); r.readInt(); r.readInt();
      r.readBoolean(); r.readFloat(); r.readBoolean();
    }
  }
}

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

    r.readInt(); r.readInt(); r.readInt(); r.readInt();
    const tilesetCount = r.readUnsignedByte();
    for (let i = 0; i < tilesetCount; i++) {
      r.readUTF(); r.readInt(); r.readInt(); r.readInt();
    }

    const beforeBoundsPos = r.pos;
    const boundCount = r.readInt();
    for (let i = 0; i < boundCount; i++) {
      r.readUnsignedByte();
      r.readBoolean();
      r.readUTF();
    }
    const afterBoundsPos = r.pos;

    skipParallaxGroups(r);
    skipParallaxGroups(r);
    skipParallaxGroups(r);

    const decorLayerCount = r.readUnsignedByte();
    for (let i = 0; i < decorLayerCount; i++) {
      const n = r.readUnsignedByte();
      for (let j = 0; j < n; j++) { r.readInt(); r.readFloat(); r.readFloat(); }
    }
    const particleCount = r.readUnsignedByte();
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
          w.writeUnsignedByte(Number.isFinite(bType) ? bType : 0);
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

  w.writeRawBuffer(fullBuf.subarray(r.pos));
  return { mapVersion: nextMapVersion, buffer: w.toBuffer() };
}
