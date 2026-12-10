import fs from 'node:fs';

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

  readUnsignedByte() {
    return this.buf[this.pos++];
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
    this.buf[this.pos++] = Number(v) & 0xff;
  }

  writeUnsignedByte(v) {
    this.ensure(1);
    this.buf[this.pos++] = Number(v) & 0xff;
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

export function decryptTlrPng(buf) {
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

export function parseResourcesClassesAndStats(filePath) {
  const r = new JavaDataReader(fs.readFileSync(filePath));
  const version = r.readInt();
  const verStr = r.readUTF();
  const sc = r.readUnsignedByte();
  const stats = [];
  for (let i = 0; i < sc; i++) {
    stats.push({ id: r.readByte(), name: r.readUTF(), iconId: r.readInt(), desc: r.readUTF() });
  }
  const cc = r.readUnsignedByte();
  const classes = [];
  for (let i = 0; i < cc; i++) {
    const id = r.readByte();
    const name = r.readUTF();
    const avatarIcon = parseInt(r.readUTF(), 10) || 100200;
    const baseModelId = r.readInt();
    const gc = r.readInt();
    for (let g = 0; g < gc; g++) {
      r.readByte();
      const tc = r.readUnsignedByte();
      for (let t = 0; t < tc; t++) { r.readByte(); r.readInt(); r.readInt(); r.readUTF(); }
    }
    classes.push({ id, name, avatarIcon, baseModelId });
  }
  return { version, verStr, stats, classes };
}

export function parseVersionItem(filePath) {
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
