#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""Idempotently rename map #34, add maps #72..#75 + isolated assets, and add item #505 Capsule Kỳ Bí."""
import argparse
import json
import os
import pathlib
import shutil
import struct
import sys
from PIL import Image

ROOT = pathlib.Path(__file__).resolve().parent.parent
VERSIONS_DIR = ROOT / "Server" / "data" / "versions"
VERSION_MAP_PATH = VERSIONS_DIR / "version_map"
VERSION_ITEM_PATH = VERSIONS_DIR / "version_item"
MAP_ASSETS_DIR = ROOT / "Assets_Game" / "06_Ban_Do_Map"
BOX_ITEM_DIR = ROOT / "Assets_Game" / "04_Vat_Pham" / "15_Hop_qua"

MAP_W = 3200
MAP_H = 1200
TILE_W = 20
TILE_H = 20
COLS = MAP_W // TILE_W  # 160
ROWS = MAP_H // TILE_H  # 60
HALF_W = MAP_W // 2     # 1600
MAX_MAP_PNG_BYTES = 2 * 1024 * 1024

NEW_MAPS = [
    (72, "Cửa Tàu Babidi", "072_Cua_Tau_Babidi"),
    (73, "Tầng Hầm Ma Giới", "073_Tang_Ham_Ma_Gioi"),
    (74, "Phòng Kén Ma Bư", "074_Phong_Ken_Ma_Bu"),
    (75, "Thánh Địa Kaio", "075_Thanh_Dia_Kaio"),
]

ITEM_505 = {
    "id": 505,
    "type": 15,
    "classId": 0,
    "name": "Capsule Kỳ Bí",
    "desc": "Úp từ quái Tương Lai khi dùng Máy dò Capsule. Nộp nhiệm vụ hoặc mở ra nhận Vàng, Đá, Buff, Ngọc xanh, Thỏi vàng!",
    "iconId": 415505,
    "maxStack": 20,
    "isUpToUp": True,
    "levelReq": 1,
}


class BinReader:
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
        v = self.data[self.pos] != 0
        self.pos += 1
        return v

    def read_utf(self) -> str:
        ln = struct.unpack_from(">H", self.data, self.pos)[0]
        self.pos += 2
        raw = self.data[self.pos : self.pos + ln]
        self.pos += ln
        return raw.decode("utf-8")


def write_utf(s: str) -> bytes:
    b = s.encode("utf-8")
    if len(b) > 65535:
        raise ValueError(f"UTF string too long: {len(b)}")
    return struct.pack(">H", len(b)) + b


def read_parallax_groups(r: BinReader):
    gc = r.read_int()
    groups = []
    for _ in range(gc):
        px = r.read_float()
        py = r.read_float()
        ic = r.read_int()
        imgs = []
        for _ in range(ic):
            imgs.append((
                r.read_utf(),
                r.read_float(),
                r.read_float(),
                r.read_int(),
                r.read_int(),
                r.read_bool(),
                r.read_float(),
                r.read_bool(),
            ))
        groups.append((px, py, imgs))
    return groups


def write_parallax_groups(groups) -> bytes:
    out = bytearray(struct.pack(">i", len(groups)))
    for px, py, imgs in groups:
        out += struct.pack(">ffi", px, py, len(imgs))
        for name, bx, by, w, h, auto_scroll, scroll_spd, clamp_top in imgs:
            out += write_utf(name)
            out += struct.pack(">ffii?f?", bx, by, w, h, auto_scroll, scroll_spd, clamp_top)
    return bytes(out)


def parse_version_map_head(data: bytes):
    r = BinReader(data)
    map_ver = r.read_int()
    map_count = r.read_int()
    maps = []
    for _ in range(map_count):
        mid = r.read_int()
        name = r.read_utf()
        tw, th, cols, rows = r.read_int(), r.read_int(), r.read_int(), r.read_int()
        ts = r.read_ubyte()
        tilesets = [(r.read_utf(), r.read_int(), r.read_int(), r.read_int()) for _ in range(ts)]
        bc = r.read_int()
        bounds = [(r.read_byte(), r.read_bool(), r.read_utf()) for _ in range(bc)]
        layer_groups = [read_parallax_groups(r) for _ in range(3)]
        dc = r.read_ubyte()
        decor = []
        for _ in range(dc):
            n = r.read_ubyte()
            decor.append([(r.read_int(), r.read_float(), r.read_float()) for _ in range(n)])
        pc = r.read_ubyte()
        particles = [(r.read_utf(), r.read_byte(), r.read_byte(), r.read_float(), r.read_float()) for _ in range(pc)]
        maps.append({
            "id": mid,
            "name": name,
            "tileW": tw,
            "tileH": th,
            "cols": cols,
            "rows": rows,
            "tilesets": tilesets,
            "bounds": bounds,
            "layerGroups": layer_groups,
            "decor": decor,
            "particles": particles,
        })
    return map_ver, maps, data[r.pos :]


def serialize_maps_section(maps) -> bytes:
    out = bytearray(struct.pack(">i", len(maps)))
    for mp in maps:
        out += struct.pack(">i", mp["id"])
        out += write_utf(mp["name"])
        out += struct.pack(">iiiiB", mp["tileW"], mp["tileH"], mp["cols"], mp["rows"], len(mp["tilesets"]))
        for tname, a, b, c in mp["tilesets"]:
            out += write_utf(tname)
            out += struct.pack(">iii", a, b, c)
        out += struct.pack(">i", len(mp["bounds"]))
        for btype, one_way, bstr in mp["bounds"]:
            out += struct.pack(">b?", btype, one_way)
            out += write_utf(bstr)
        for lg in mp["layerGroups"]:
            out += write_parallax_groups(lg)
        out += struct.pack(">B", len(mp["decor"]))
        for dlist in mp["decor"]:
            out += struct.pack(">B", len(dlist))
            for anim_id, dx, dy in dlist:
                out += struct.pack(">iff", anim_id, dx, dy)
        out += struct.pack(">B", len(mp["particles"]))
        for pname, li, anchor, ox, oy in mp["particles"]:
            out += write_utf(pname)
            out += struct.pack(">bbff", li, anchor, ox, oy)
    return bytes(out)


def build_flat_map_spec(map_id: int, name: str) -> dict:
    bounds = [
        (0, False, f"0|{MAP_H // 2}|0|{MAP_H}"),
        (0, False, f"{MAP_W}|{MAP_H // 2}|0|{MAP_H}"),
        (0, False, f"{MAP_W // 2}|{MAP_H}|{MAP_W}|0"),
        (0, False, f"{MAP_W // 2}|0|{MAP_W}|0"),
        (0, False, f"{MAP_W // 2}|130|{MAP_W}|260"),
        (0, True, "920|460|520|0.1"),
        (0, True, "2280|460|520|0.1"),
    ]
    mg = [(
        1.0,
        1.0,
        [
            (f"60{map_id:02d}01.png", 0.0, 0.0, HALF_W, MAP_H, False, 0.0, False),
            (f"60{map_id:02d}02.png", float(HALF_W), 0.0, HALF_W, MAP_H, False, 0.0, False),
        ],
    )]
    return {
        "id": map_id,
        "name": name,
        "tileW": TILE_W,
        "tileH": TILE_H,
        "cols": COLS,
        "rows": ROWS,
        "tilesets": [],
        "bounds": bounds,
        "layerGroups": [[], mg, []],
        "decor": [[], [], [], []],
        "particles": [],
    }


def load_rgba(rel_path: str) -> Image.Image:
    return Image.open(MAP_ASSETS_DIR / rel_path).convert("RGBA")


def tile_horizontally(img: Image.Image, target_w: int, mirror_alt: bool = True) -> Image.Image:
    canvas = Image.new("RGBA", (target_w, img.height), (0, 0, 0, 0))
    x = 0
    step = 0
    while x < target_w:
        tile = img.transpose(Image.Transpose.FLIP_LEFT_RIGHT) if (mirror_alt and step % 2 == 1) else img
        canvas.paste(tile, (x, 0), tile)
        x += img.width
        step += 1
    return canvas


def align_ground(img: Image.Image, src_ground_y: int, dst_h: int = MAP_H, dst_ground_y: int = 260) -> Image.Image:
    """Shift image vertically so game-space y=src_ground_y lands at dst_ground_y from bottom."""
    canvas = Image.new("RGBA", (img.width, dst_h), (0, 0, 0, 255))
    src_y_from_top = img.height - src_ground_y
    dst_y_from_top = dst_h - dst_ground_y
    dy = dst_y_from_top - src_y_from_top
    canvas.paste(img, (0, dy), img)
    if dy > 0:
        top_strip = img.crop((0, 0, img.width, 1)).resize((img.width, dy))
        canvas.paste(top_strip, (0, 0))
    if dy + img.height < dst_h:
        bot_y = max(0, dy + img.height)
        bot_strip = img.crop((0, img.height - 1, img.width, img.height)).resize((img.width, dst_h - bot_y))
        canvas.paste(bot_strip, (0, bot_y))
    return canvas


def apply_tint(img: Image.Image, r_mul: float, g_mul: float, b_mul: float) -> Image.Image:
    rgb = img.convert("RGB")
    r, g, b = rgb.split()
    r = r.point(lambda v: max(0, min(255, int(v * r_mul))))
    g = g.point(lambda v: max(0, min(255, int(v * g_mul))))
    b = b.point(lambda v: max(0, min(255, int(v * b_mul))))
    return Image.merge("RGB", (r, g, b)).convert("RGBA")


def build_map_panorama(map_id: int) -> Image.Image:
    if map_id == 72:
        sky = tile_horizontally(load_rgba("044_Vach_nui_den/604401.png"), MAP_W, mirror_alt=True)
        far1 = tile_horizontally(load_rgba("044_Vach_nui_den/604404.png"), MAP_W, mirror_alt=True)
        far2 = tile_horizontally(load_rgba("044_Vach_nui_den/604405.png"), MAP_W, mirror_alt=True)
        flat_tile = load_rgba("044_Vach_nui_den/604406.png")
        ground = tile_horizontally(flat_tile, MAP_W, mirror_alt=True)
        base = Image.new("RGBA", (MAP_W, 1360), (20, 18, 35, 255))
        base.paste(sky.crop((0, 0, MAP_W, min(sky.height, 1360))), (0, 0), sky.crop((0, 0, MAP_W, min(sky.height, 1360))))
        base.paste(far1, (0, 1360 - far1.height), far1)
        base.paste(far2, (0, 1360 - far2.height), far2)
        base.paste(ground, (0, 1360 - ground.height), ground)
        aligned = align_ground(base, src_ground_y=278, dst_h=MAP_H, dst_ground_y=260)
        return apply_tint(aligned, 0.96, 0.90, 1.05)

    if map_id == 73:
        parts = [load_rgba(f"066_Tang_3/60660{i}.png") for i in range(1, 5)]
        full = Image.new("RGBA", (sum(p.width for p in parts), parts[0].height))
        cx = 0
        for p in parts:
            full.paste(p, (cx, 0), p)
            cx += p.width
        cropped = full.crop((0, 0, MAP_W, full.height))
        aligned = align_ground(cropped, src_ground_y=300, dst_h=MAP_H, dst_ground_y=260)
        return apply_tint(aligned, 0.92, 0.85, 1.10)

    if map_id == 74:
        p1 = load_rgba("070_Ham_quai_vat/607001.png")
        p2 = load_rgba("070_Ham_quai_vat/607002.png")
        pair = Image.new("RGBA", (p1.width + p2.width, p1.height))
        pair.paste(p1, (0, 0), p1)
        pair.paste(p2, (p1.width, 0), p2)
        full = tile_horizontally(pair, MAP_W, mirror_alt=True)
        aligned = align_ground(full, src_ground_y=356, dst_h=MAP_H, dst_ground_y=260)
        return apply_tint(aligned, 1.08, 0.86, 1.02)

    # Map 75: Thánh Địa Kaio (bright sacred sky + clouds + extended flat sanctuary court)
    sky = tile_horizontally(load_rgba("018_Than_dien/601801.png"), MAP_W, mirror_alt=True)
    clouds = tile_horizontally(load_rgba("018_Than_dien/601806.png"), MAP_W, mirror_alt=True)
    court = load_rgba("018_Than_dien/601807.png")
    left_edge = court.crop((0, 0, 960, court.height))
    mid_tile = court.crop((960, 0, 1600, court.height))
    right_edge = court.crop((1600, 0, 2560, court.height))
    court_wide = Image.new("RGBA", (MAP_W, court.height), (0, 0, 0, 0))
    court_wide.paste(left_edge, (0, 0), left_edge)
    court_wide.paste(mid_tile, (960, 0), mid_tile)
    court_wide.paste(mid_tile.transpose(Image.Transpose.FLIP_LEFT_RIGHT), (1600, 0), mid_tile.transpose(Image.Transpose.FLIP_LEFT_RIGHT))
    court_wide.paste(right_edge, (2240, 0), right_edge)

    base = Image.new("RGBA", (MAP_W, 1429), (120, 185, 240, 255))
    base.paste(sky, (0, 0), sky)
    base.paste(clouds, (0, 1429 - clouds.height), clouds)
    base.paste(court_wide, (0, 0), court_wide)
    aligned = align_ground(base, src_ground_y=343, dst_h=MAP_H, dst_ground_y=260)
    return apply_tint(aligned, 1.02, 1.04, 0.98)


def save_palette_png(rgba: Image.Image, out_path: pathlib.Path) -> None:
    rgb = rgba.convert("RGB")
    for colors in (256, 192, 128):
        pal = rgb.quantize(colors=colors, method=Image.Quantize.MEDIANCUT, dither=Image.Dither.FLOYDSTEINBERG)
        tmp = out_path.with_suffix(".tmp.png")
        pal.save(tmp, format="PNG", optimize=True)
        if tmp.stat().st_size < MAX_MAP_PNG_BYTES:
            os.replace(tmp, out_path)
            return
        tmp.unlink(missing_ok=True)
    raise RuntimeError(f"Generated map PNG exceeded 2MB cap: {out_path}")


def ensure_map_assets(rebuild: bool = False) -> None:
    for mid, name, folder_name in NEW_MAPS:
        mdir = MAP_ASSETS_DIR / folder_name
        mdir.mkdir(parents=True, exist_ok=True)
        p1 = mdir / f"60{mid:02d}01.png"
        p2 = mdir / f"60{mid:02d}02.png"
        meta = mdir / "mo_ta_map.json"
        if rebuild or not (p1.is_file() and p2.is_file()):
            pano = build_map_panorama(mid)
            save_palette_png(pano.crop((0, 0, HALF_W, MAP_H)), p1)
            save_palette_png(pano.crop((HALF_W, 0, MAP_W, MAP_H)), p2)
        meta_obj = {
            "mapId": mid,
            "tenMap": name,
            "kichThuoc": f"{MAP_W}x{MAP_H}",
            "anhNen": {
                p1.name: f"{p1.name} (left {HALF_W}x{MAP_H})",
                p2.name: f"{p2.name} (right {HALF_W}x{MAP_H})",
            },
        }
        meta_text = json.dumps(meta_obj, ensure_ascii=False, indent=2) + "\n"
        if not meta.is_file() or meta.read_text(encoding="utf-8") != meta_text:
            meta.write_text(meta_text, encoding="utf-8")


def update_version_map(dry_run: bool = False) -> None:
    raw = VERSION_MAP_PATH.read_bytes()
    old_ver, maps, tail = parse_version_map_head(raw)
    old_maps_bytes = serialize_maps_section(maps)

    by_id = {mp["id"]: mp for mp in maps}
    if 34 in by_id:
        by_id[34]["name"] = "Võ đài Xên Bọ Hung"
    for mid, name, _ in NEW_MAPS:
        spec = build_flat_map_spec(mid, name)
        by_id[mid] = spec

    ordered_maps = [by_id[k] for k in sorted(by_id)]
    new_maps_bytes = serialize_maps_section(ordered_maps)
    changed = new_maps_bytes != old_maps_bytes
    new_ver = old_ver + 1 if changed else old_ver

    if changed and not dry_run:
        payload = struct.pack(">i", new_ver) + new_maps_bytes + tail
        v2, m2, t2 = parse_version_map_head(payload)
        assert v2 == new_ver and len(m2) == len(ordered_maps) and t2 == tail
        tmp = VERSION_MAP_PATH.with_suffix(".tmp_update")
        tmp.write_bytes(payload)
        os.replace(tmp, VERSION_MAP_PATH)

    print(f"version_map: ver {old_ver} -> {new_ver} | maps={len(ordered_maps)} | changed={changed} | dry_run={dry_run}")


def parse_version_item(data: bytes):
    r = BinReader(data)
    ver = r.read_int()
    ic = r.read_int()
    items = []
    for _ in range(ic):
        items.append({
            "id": r.read_int(),
            "type": r.read_int(),
            "classId": r.read_int(),
            "name": r.read_utf(),
            "desc": r.read_utf(),
            "iconId": r.read_int(),
            "maxStack": r.read_int(),
            "isUpToUp": r.read_bool(),
            "levelReq": r.read_int(),
        })
    return ver, items, data[r.pos :]


def serialize_items_head(ver: int, items) -> bytes:
    out = bytearray(struct.pack(">ii", ver, len(items)))
    for it in items:
        out += struct.pack(">iii", it["id"], it["type"], it["classId"])
        out += write_utf(it["name"])
        out += write_utf(it["desc"])
        out += struct.pack(">ii?i", it["iconId"], it["maxStack"], it["isUpToUp"], it["levelReq"])
    return bytes(out)


def ensure_item_505_asset() -> None:
    src = BOX_ITEM_DIR / "415315.png"
    dst = BOX_ITEM_DIR / "415505.png"
    if not src.is_file():
        raise FileNotFoundError(f"Missing reference icon: {src}")
    if not dst.is_file() or dst.read_bytes() != src.read_bytes():
        shutil.copyfile(src, dst)
    catalog_path = BOX_ITEM_DIR / "danh_sach_vat_pham.json"
    if catalog_path.is_file():
        cat = json.loads(catalog_path.read_text(encoding="utf-8"))
        if cat.get("415505.png") != "#505 - Capsule Kỳ Bí":
            cat["415505.png"] = "#505 - Capsule Kỳ Bí"
            catalog_path.write_text(json.dumps(cat, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")


def update_version_item(dry_run: bool = False) -> None:
    raw = VERSION_ITEM_PATH.read_bytes()
    old_ver, items, tail = parse_version_item(raw)
    changed = False
    found = None
    for it in items:
        if it["id"] == ITEM_505["id"]:
            found = it
            break
    if found is None:
        items.append(dict(ITEM_505))
        changed = True
    else:
        for k, v in ITEM_505.items():
            if found[k] != v:
                found[k] = v
                changed = True

    new_ver = old_ver + 1 if changed else old_ver
    if changed and not dry_run:
        payload = serialize_items_head(new_ver, items) + tail
        v2, it2, t2 = parse_version_item(payload)
        assert v2 == new_ver and len(it2) == len(items) and t2 == tail
        tmp = VERSION_ITEM_PATH.with_suffix(".tmp_update")
        tmp.write_bytes(payload)
        os.replace(tmp, VERSION_ITEM_PATH)

    print(f"version_item: ver {old_ver} -> {new_ver} | items={len(items)} | changed={changed} | dry_run={dry_run}")


def main() -> int:
    parser = argparse.ArgumentParser(description="Idempotently add Ma Giới maps #72..#75 and item #505.")
    parser.add_argument("--dry-run", action="store_true")
    parser.add_argument("--rebuild-assets", action="store_true")
    args = parser.parse_args()

    if not args.dry_run:
        ensure_map_assets(rebuild=args.rebuild_assets)
        ensure_item_505_asset()
    update_version_map(dry_run=args.dry_run)
    update_version_item(dry_run=args.dry_run)
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
