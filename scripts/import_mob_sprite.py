#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
TLR103 1-Click Mob Importer (`scripts/import_mob_sprite.py`)
------------------------------------------------------------
Nhập quái mới từ ZIP/thư mục 2x HD (`730x730` RGBA) -> 1x game (`365x365` RGBA):
  1. Xuất ảnh vào `Assets_Game/02_Quai_Mob/<MMM>_<Slug>/2<MMM><SS>.png` + `mo_ta_pose.json`.
  2. Cập nhật nhị phân `Server/data/versions/version_mob` (giữ nguyên toàn bộ anim cũ, tự tăng mobVersion).
  3. Cập nhật nhị phân `Server/data/versions/version_map` (chỉ vá đúng khối mobTemplates, bảo toàn 100% byte map/NPC/eff/bgAnim, đủ 3 biến thể Thủ lĩnh/Tinh anh/Thường, tự tăng mapVersion).
  4. Hỗ trợ bổ sung biến thể Tinh anh/Thủ lĩnh cho mob cũ (`--ensure-variants 5,129,130,131,132`).
"""

import argparse
import io
import json
import os
import re
import struct
import sys
import unicodedata
import zipfile
from PIL import Image

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), ".."))
ASSETS_MOBS = os.path.join(ROOT, "Assets_Game", "02_Quai_Mob")
VER_DIR = os.path.join(ROOT, "Server", "data", "versions")
VER_MOB = os.path.join(VER_DIR, "version_mob")
VER_MAP = os.path.join(VER_DIR, "version_map")

CLIP_SCHEMAS = {
    "ground_10": {
        "frame_count": 10,
        "move_type": 1,
        "clips": [
            ("die_1", [10]),
            ("die_2", [10]),
            ("idle", [1, 1, 2, 2]),
            ("attack_1", [7, 8, 8]),
            ("attack_2", [9, 9, 9]),
            ("run", [3, 4, 5, 6]),
            ("hurt_2", [10]),
            ("hurt_1", [10]),
        ],
    },
    "fly_8": {
        "frame_count": 8,
        "move_type": 2,
        "clips": [
            ("die_1", [8]),
            ("die_2", [8]),
            ("idle", [1, 2, 3, 4]),
            ("attack_1", [5, 6, 6]),
            ("attack_2", [7, 7, 7]),
            ("run", [1, 2, 3, 4]),
            ("hurt_2", [8]),
            ("hurt_1", [8]),
        ],
    },
    "fly_12": {
        "frame_count": 12,
        "move_type": 2,
        "clips": [
            ("die_1", [12]),
            ("die_2", [12]),
            ("idle", [1, 2, 3, 4]),
            ("attack_1", [9, 10, 10]),
            ("attack_2", [11, 11, 11]),
            ("run", [5, 6, 7, 8]),
            ("hurt_2", [12]),
            ("hurt_1", [12]),
        ],
    },
}


class JavaReader:
    def __init__(self, data: bytes):
        self.data = data
        self.pos = 0

    def read_int(self) -> int:
        v = struct.unpack_from(">i", self.data, self.pos)[0]
        self.pos += 4
        return v

    def read_float(self) -> float:
        v = struct.unpack_from(">f", self.data, self.pos)[0]
        self.pos += 4
        return v

    def read_byte(self) -> int:
        v = struct.unpack_from(">b", self.data, self.pos)[0]
        self.pos += 1
        return v

    def read_ubyte(self) -> int:
        v = self.data[self.pos]
        self.pos += 1
        return v

    def read_bool(self) -> bool:
        return self.read_ubyte() != 0

    def read_utf(self) -> str:
        n = struct.unpack_from(">H", self.data, self.pos)[0]
        self.pos += 2
        raw = self.data[self.pos : self.pos + n]
        self.pos += n
        return raw.decode("utf-8")


class JavaWriter:
    def __init__(self):
        self.buf = io.BytesIO()

    def write_bytes(self, b: bytes):
        self.buf.write(b)

    def write_int(self, v: int):
        self.buf.write(struct.pack(">i", int(v)))

    def write_byte(self, v: int):
        self.buf.write(struct.pack(">b", int(v)))

    def write_ubyte(self, v: int):
        self.buf.write(struct.pack(">B", int(v) & 0xFF))

    def write_utf(self, s: str):
        raw = s.encode("utf-8")
        if len(raw) > 65535:
            raise ValueError(f"UTF string too long: {len(raw)}")
        self.buf.write(struct.pack(">H", len(raw)))
        self.buf.write(raw)

    def getvalue(self) -> bytes:
        return self.buf.getvalue()


def slugify(name: str) -> str:
    s = name.replace("Đ", "D").replace("đ", "d")
    s = unicodedata.normalize("NFKD", s).encode("ascii", "ignore").decode("ascii")
    s = re.sub(r"[^A-Za-z0-9]+", "_", s).strip("_")
    return s or "Mob"


def load_zip_or_dir(src_path: str):
    imgs = {}
    meta = {}
    if os.path.isfile(src_path) and src_path.lower().endswith(".zip"):
        with zipfile.ZipFile(src_path, "r") as zf:
            for name in sorted(zf.namelist()):
                if "__MACOSX" in name:
                    continue
                base = os.path.basename(name)
                if base.lower() == "meta.json":
                    meta = json.loads(zf.read(name).decode("utf-8"))
                elif base.lower().endswith(".png"):
                    stem = os.path.splitext(base)[0]
                    if len(stem) >= 2 and stem[-2:].isdigit():
                        sl = int(stem[-2:])
                        if 1 <= sl <= 20:
                            with zf.open(name) as f:
                                imgs[sl] = Image.open(f).convert("RGBA")
    elif os.path.isdir(src_path):
        mp = os.path.join(src_path, "meta.json")
        if os.path.isfile(mp):
            meta = json.load(open(mp, encoding="utf-8"))
        for fn in sorted(os.listdir(src_path)):
            if fn.lower().endswith(".png"):
                stem = os.path.splitext(fn)[0]
                if len(stem) >= 2 and stem[-2:].isdigit():
                    sl = int(stem[-2:])
                    if 1 <= sl <= 20:
                        imgs[sl] = Image.open(os.path.join(src_path, fn)).convert("RGBA")
    else:
        raise FileNotFoundError(f"Khong tim thay nguon quai: {src_path}")
    return imgs, meta


def read_version_mob(path: str):
    raw = open(path, "rb").read()
    r = JavaReader(raw)
    ver = r.read_int()
    cnt = r.read_int()
    sets = []
    for _ in range(cnt):
        aid = r.read_int()
        cc = r.read_ubyte()
        clips = []
        for _ in range(cc):
            cname = r.read_utf()
            fc = r.read_ubyte()
            frames = [r.read_int() for _ in range(fc)]
            clips.append((cname, frames))
        sets.append({"id": aid, "clips": clips})
    if r.pos != len(raw):
        raise ValueError(f"version_mob trailing bytes: {r.pos} != {len(raw)}")
    return ver, sets, raw


def write_version_mob_bytes(ver: int, sets: list) -> bytes:
    w = JavaWriter()
    w.write_int(ver)
    w.write_int(len(sets))
    for s in sets:
        w.write_int(s["id"])
        w.write_ubyte(len(s["clips"]))
        for cname, frames in s["clips"]:
            w.write_utf(cname)
            w.write_ubyte(len(frames))
            for fr in frames:
                w.write_int(fr)
    return w.getvalue()


def skip_parallax(r: JavaReader):
    gc = r.read_int()
    for _ in range(gc):
        r.read_float()
        r.read_float()
        ic = r.read_int()
        for _ in range(ic):
            r.read_utf()
            r.read_float()
            r.read_float()
            r.read_int()
            r.read_int()
            r.read_bool()
            r.read_float()
            r.read_bool()


def read_version_map_mobs(path: str):
    raw = open(path, "rb").read()
    r = JavaReader(raw)
    map_ver = r.read_int()
    maps_start = r.pos
    map_count = r.read_int()
    for _ in range(map_count):
        r.read_int()
        r.read_utf()
        r.read_int(); r.read_int(); r.read_int(); r.read_int()
        ts = r.read_ubyte()
        for _ in range(ts):
            r.read_utf(); r.read_int(); r.read_int(); r.read_int()
        bc = r.read_int()
        for _ in range(bc):
            r.read_ubyte(); r.read_bool(); r.read_utf()
        skip_parallax(r); skip_parallax(r); skip_parallax(r)
        dc = r.read_ubyte()
        for _ in range(dc):
            n = r.read_ubyte()
            for _ in range(n):
                r.read_int(); r.read_float(); r.read_float()
        pc = r.read_ubyte()
        for _ in range(pc):
            r.read_utf(); r.read_byte(); r.read_byte(); r.read_float(); r.read_float()

    mobs_start = r.pos
    mob_count = r.read_int()
    mobs = []
    for _ in range(mob_count):
        m = {
            "id": r.read_int(),
            "name": r.read_utf(),
            "moveType": r.read_int(),
            "wanderRange": r.read_int(),
            "bodySize": r.read_int(),
            "drawOffsetX": r.read_int(),
            "drawOffsetY": r.read_int(),
            "variants": [],
        }
        vc = r.read_ubyte()
        for _ in range(vc):
            m["variants"].append({
                "variantId": r.read_int(),
                "displayName": r.read_utf(),
                "animationSetId": r.read_int(),
                "moveSpeed": r.read_int(),
                "effectLayerId": r.read_int(),
                "hpBarSizeMode": r.read_byte(),
            })
        mobs.append(m)
    mobs_end = r.pos
    return map_ver, raw[maps_start:mobs_start], mobs, raw[mobs_end:], raw


def write_version_map_bytes(map_ver: int, maps_raw: bytes, mobs: list, suffix_raw: bytes) -> bytes:
    w = JavaWriter()
    w.write_int(map_ver)
    w.write_bytes(maps_raw)
    w.write_int(len(mobs))
    for m in mobs:
        w.write_int(m["id"])
        w.write_utf(m["name"])
        w.write_int(m["moveType"])
        w.write_int(m["wanderRange"])
        w.write_int(m["bodySize"])
        w.write_int(m["drawOffsetX"])
        w.write_int(m["drawOffsetY"])
        w.write_ubyte(len(m["variants"]))
        for v in m["variants"]:
            w.write_int(v["variantId"])
            w.write_utf(v["displayName"])
            w.write_int(v["animationSetId"])
            w.write_int(v["moveSpeed"])
            w.write_int(v["effectLayerId"])
            w.write_byte(v["hpBarSizeMode"])
    w.write_bytes(suffix_raw)
    return w.getvalue()


def make_standard_variants(display_name: str, anim_id: int, move_speed: int = 1):
    return [
        {"variantId": 2, "displayName": "Thủ lĩnh", "animationSetId": anim_id, "moveSpeed": move_speed, "effectLayerId": 2, "hpBarSizeMode": 1},
        {"variantId": 1, "displayName": "Tinh anh", "animationSetId": anim_id, "moveSpeed": move_speed, "effectLayerId": 1, "hpBarSizeMode": 1},
        {"variantId": 0, "displayName": display_name, "animationSetId": anim_id, "moveSpeed": move_speed, "effectLayerId": -1, "hpBarSizeMode": -1},
    ]


def ensure_three_variants(m: dict) -> bool:
    vids = {v["variantId"] for v in m["variants"]}
    if vids >= {0, 1, 2}:
        return False
    v0 = next((v for v in m["variants"] if v["variantId"] == 0), m["variants"][0])
    aid = v0["animationSetId"]
    spd = v0["moveSpeed"]
    m["variants"] = make_standard_variants(m["name"], aid, spd)
    return True


def export_mob_folder(imgs: dict, anim_id: int, name: str, schema_key: str, folder_slug: str = "") -> list:
    sc = CLIP_SCHEMAS[schema_key]
    n = sc["frame_count"]
    missing = [s for s in range(1, n + 1) if s not in imgs]
    if missing:
        raise ValueError(f"Mob {name} (anim={anim_id}) thieu frame: {missing}")

    slug = folder_slug or slugify(name)
    out_dir = os.path.join(ASSETS_MOBS, f"{anim_id:03d}_{slug}")
    os.makedirs(out_dir, exist_ok=True)

    for sl in range(1, n + 1):
        im = imgs[sl]
        if im.size == (730, 730):
            im1x = im.resize((365, 365), Image.LANCZOS)
        elif im.size == (365, 365):
            im1x = im
        else:
            raise ValueError(f"Mob {name} slot {sl:02d} kich thuoc la {im.size} (chi nhan 730x730 hoac 365x365)")
        px = im1x.load()
        for cx, cy in ((0, 0), (364, 0), (0, 364), (364, 364)):
            if px[cx, cy][3] != 0:
                raise ValueError(f"Mob {name} slot {sl:02d} goc ({cx},{cy}) khong trong suot alpha={px[cx, cy][3]}")
        fn = f"{200000 + anim_id * 100 + sl}.png"
        im1x.save(os.path.join(out_dir, fn), optimize=True, compress_level=9)

    clips_num = []
    pose_map = {f"{200000 + anim_id * 100 + sl}.png": [] for sl in range(1, n + 1)}
    clips_dict = {}
    for cname, slots in sc["clips"]:
        ids = [200000 + anim_id * 100 + sl for sl in slots]
        clips_num.append((cname, ids))
        clips_dict[cname] = ids
        for sl in slots:
            fn = f"{200000 + anim_id * 100 + sl}.png"
            if cname not in pose_map[fn]:
                pose_map[fn].append(cname)

    meta_out = {"mobAnimId": anim_id, "tenQuai": name, "chiTietPose": pose_map, "clips": clips_dict}
    with open(os.path.join(out_dir, "mo_ta_pose.json"), "w", encoding="utf-8") as f:
        json.dump(meta_out, f, ensure_ascii=False, indent=2)
    return clips_num


def main():
    ap = argparse.ArgumentParser(description="TLR103 1-Click Mob Sprite Importer")
    ap.add_argument("--batch-json", default="", help="JSON spec list of mobs to import")
    ap.add_argument("--input", default="", help="Single mob .zip or folder")
    ap.add_argument("--mob-id", type=int, default=0)
    ap.add_argument("--anim-id", type=int, default=0)
    ap.add_argument("--name", default="")
    ap.add_argument("--slug", default="")
    ap.add_argument("--body-size", type=int, default=125)
    ap.add_argument("--draw-offset-y", type=int, default=-74)
    ap.add_argument("--schema", choices=["auto", "ground_10", "fly_8", "fly_12"], default="auto")
    ap.add_argument("--ensure-variants", default="", help="Comma-separated existing mobIds to upgrade to 3 variants (0,1,2)")
    args = ap.parse_args()

    mob_ver, anim_sets, raw_mob_orig = read_version_mob(VER_MOB)
    if write_version_mob_bytes(mob_ver, anim_sets) != raw_mob_orig:
        raise RuntimeError("Round-trip version_mob mismatch! Aborting safely.")

    map_ver, maps_raw, mob_tpls, suffix_raw, raw_map_orig = read_version_map_mobs(VER_MAP)
    if write_version_map_bytes(map_ver, maps_raw, mob_tpls, suffix_raw) != raw_map_orig:
        raise RuntimeError("Round-trip version_map mismatch! Aborting safely.")

    jobs = []
    if args.batch_json:
        jobs = json.load(open(args.batch_json, encoding="utf-8"))
    elif args.input:
        jobs = [{
            "input": args.input,
            "mob_id": args.mob_id,
            "anim_id": args.anim_id,
            "name": args.name,
            "slug": args.slug,
            "body_size": args.body_size,
            "draw_offset_y": args.draw_offset_y,
            "schema": args.schema,
        }]

    mob_changed = False
    map_changed = False
    anim_by_id = {s["id"]: i for i, s in enumerate(anim_sets)}
    tpl_by_id = {m["id"]: i for i, m in enumerate(mob_tpls)}

    for j in jobs:
        src = j["input"]
        if not os.path.isabs(src):
            src = os.path.join(ROOT, src)
        imgs, meta = load_zip_or_dir(src)
        schema_key = j.get("schema", "auto")
        if schema_key == "auto":
            schema_key = meta.get("schema", "")
            if schema_key not in CLIP_SCHEMAS:
                schema_key = "fly_12" if len(imgs) == 12 else ("fly_8" if len(imgs) == 8 else "ground_10")

        aid = int(j["anim_id"])
        mid = int(j["mob_id"])
        name = j["name"]
        clips_num = export_mob_folder(imgs, aid, name, schema_key, j.get("slug", ""))

        entry = {"id": aid, "clips": clips_num}
        if aid in anim_by_id:
            anim_sets[anim_by_id[aid]] = entry
        else:
            anim_by_id[aid] = len(anim_sets)
            anim_sets.append(entry)
        mob_changed = True

        move_type = CLIP_SCHEMAS[schema_key]["move_type"]
        tpl_obj = {
            "id": mid,
            "name": name,
            "moveType": move_type,
            "wanderRange": int(j.get("wander_range", 200)),
            "bodySize": int(j.get("body_size", 125)),
            "drawOffsetX": int(j.get("draw_offset_x", 0)),
            "drawOffsetY": int(j.get("draw_offset_y", -74)),
            "variants": make_standard_variants(name, aid, int(j.get("move_speed", 1))),
        }
        if mid in tpl_by_id:
            mob_tpls[tpl_by_id[mid]] = tpl_obj
        else:
            tpl_by_id[mid] = len(mob_tpls)
            mob_tpls.append(tpl_obj)
        map_changed = True
        print(f"[IMPORTED] mobId=#{mid} animId={aid} '{name}' ({schema_key}, mv={move_type}, sz={tpl_obj['bodySize']})")

    if args.ensure_variants.strip():
        for tok in args.ensure_variants.split(","):
            tok = tok.strip()
            if not tok:
                continue
            mid = int(tok)
            if mid not in tpl_by_id:
                raise ValueError(f"Khong tim thay mobId=#{mid} de nang cap bien the")
            if ensure_three_variants(mob_tpls[tpl_by_id[mid]]):
                map_changed = True
                print(f"[UPGRADED VARIANTS] mobId=#{mid} '{mob_tpls[tpl_by_id[mid]]['name']}' -> 3 variants (2,1,0)")

    if mob_changed:
        new_mob_ver = mob_ver + 1
        out_mob = write_version_mob_bytes(new_mob_ver, anim_sets)
        tmp = VER_MOB + ".tmp"
        with open(tmp, "wb") as f:
            f.write(out_mob)
        os.replace(tmp, VER_MOB)
        print(f"[SAVED] version_mob v{mob_ver} -> v{new_mob_ver} (total animSets={len(anim_sets)})")

    if map_changed:
        new_map_ver = map_ver + 1
        out_map = write_version_map_bytes(new_map_ver, maps_raw, mob_tpls, suffix_raw)
        tmp = VER_MAP + ".tmp"
        with open(tmp, "wb") as f:
            f.write(out_map)
        os.replace(tmp, VER_MAP)
        print(f"[SAVED] version_map v{map_ver} -> v{new_map_ver} (total mobTemplates={len(mob_tpls)})")


if __name__ == "__main__":
    main()
