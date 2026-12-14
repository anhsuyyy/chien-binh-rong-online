#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""Idempotently import 10 NRO charm icons (64x64) and append #506..#515 into version_item."""
import argparse
import json
import os
import pathlib
import struct
import sys

SCRIPT_DIR = pathlib.Path(__file__).resolve().parent
ROOT = SCRIPT_DIR.parent
if str(SCRIPT_DIR) not in sys.path:
    sys.path.insert(0, str(SCRIPT_DIR))

from update_item_balance_version import parse_version_item, serialize_version_item

NRO_ICON_DIR = (
    ROOT / "Tham_Khao" / "Nguon_Ngoai" / "SRC NRO NEW 01" / "Server" / "resources" / "normal" / "image" / "4" / "icon"
)
ITEM_TIME_DIR = ROOT / "Assets_Game" / "04_Vat_Pham" / "19_Item_Time"
ITEM_TIME_JSON = ITEM_TIME_DIR / "danh_sach_vat_pham.json"
VERSION_ITEM_PATH = ROOT / "Server" / "data" / "versions" / "version_item"

# (item_id, icon_id, src_nro_icon_name, name, desc)
CHARM_SPECS = [
    (
        506,
        419506,
        "1403.png",
        "Bùa Trí Tuệ",
        "Tiềm năng và sức mạnh khi đánh quái tăng gấp đôi (×2). Cộng dồn thẳng với Bùa Trí Tuệ x3, x4 (tối đa ×9).",
    ),
    (
        507,
        419507,
        "1404.png",
        "Bùa Mạnh Mẽ",
        "Tăng +150% sát thương khi đánh Quái (không áp dụng cho Boss và PvP).",
    ),
    (
        508,
        419508,
        "1405.png",
        "Bùa Da Trâu",
        "Giảm 50% sát thương nhận vào khi bị Quái tấn công (không áp dụng cho Boss và PvP).",
    ),
    (
        509,
        419509,
        "1406.png",
        "Bùa Oai Hùng",
        "Quái Tinh Anh và Thủ Lĩnh khiếp sợ, đánh bạn yếu xuống ngang Quái thường.",
    ),
    (
        510,
        419510,
        "1407.png",
        "Bùa Bất Tử",
        "Không bao giờ bị Quái đánh chết (giữ lại 1 HP). Phải hồi máu trên 1 HP mới đánh tiếp được (không chống Boss và PvP).",
    ),
    (
        511,
        419511,
        "1408.png",
        "Bùa Dẻo Dai",
        "Thể lực nhân vật không bao giờ bị giảm khi chiến đấu.",
    ),
    (
        512,
        419512,
        "1409.png",
        "Bùa Thu Hút",
        "Vật phẩm rơi từ Quái/Boss thuộc quyền sở hữu của bạn tự động bay vào hành trang.",
    ),
    (
        513,
        419513,
        "1403.png",
        "Bùa Đệ Tử",
        "Đệ tử tự săn quái khắp khu không cần sư phụ đứng gần, giảm 50% sát thương từ Quái và ×2 TNSM khi đánh Quái.",
    ),
    (
        514,
        419514,
        "1406.png",
        "Bùa Trí Tuệ x3",
        "Tiềm năng và sức mạnh khi đánh quái tăng gấp ba (×3). Cộng dồn thẳng với Bùa Trí Tuệ thường & x4 (tối đa ×9).",
    ),
    (
        515,
        419515,
        "1407.png",
        "Bùa Trí Tuệ x4",
        "Tiềm năng và sức mạnh khi đánh quái tăng gấp bốn (×4). Cộng dồn thẳng với Bùa Trí Tuệ thường & x3 (tối đa ×9).",
    ),
]


def read_png_64x64(path: pathlib.Path) -> bytes:
    if not path.is_file():
        raise FileNotFoundError(f"Missing source icon: {path}")
    data = path.read_bytes()
    if len(data) < 24 or data[:8] != b"\x89PNG\r\n\x1a\n" or data[12:16] != b"IHDR":
        raise ValueError(f"Invalid PNG header: {path}")
    w, h = struct.unpack(">II", data[16:24])
    if w != 64 or h != 64:
        raise ValueError(f"Expected 64x64 icon for {path}, got {w}x{h}")
    return data


def sync_icons(dry_run: bool) -> int:
    ITEM_TIME_DIR.mkdir(parents=True, exist_ok=True)
    written = 0
    for _, icon_id, src_name, _, _ in CHARM_SPECS:
        src_bytes = read_png_64x64(NRO_ICON_DIR / src_name)
        dst_path = ITEM_TIME_DIR / f"{icon_id}.png"
        if dst_path.is_file() and dst_path.read_bytes() == src_bytes:
            continue
        if not dry_run:
            dst_path.write_bytes(src_bytes)
        written += 1
    return written


def sync_item_time_json(dry_run: bool) -> bool:
    if not ITEM_TIME_JSON.is_file():
        return False
    data = json.loads(ITEM_TIME_JSON.read_text(encoding="utf-8"))
    changed = False
    for item_id, icon_id, _, name, _ in CHARM_SPECS:
        key = f"{icon_id}.png"
        val = f"#{item_id} - {name}"
        if data.get(key) != val:
            data[key] = val
            changed = True
    if changed and not dry_run:
        ITEM_TIME_JSON.write_text(json.dumps(data, ensure_ascii=False, indent=2), encoding="utf-8")
    return changed


def sync_version_item(dry_run: bool) -> tuple[int, int, int, int]:
    raw = VERSION_ITEM_PATH.read_bytes()
    item_ver, items, options, categories = parse_version_item(raw)
    by_id = {it["id"]: idx for idx, it in enumerate(items)}
    changed_count = 0

    for item_id, icon_id, _, name, desc in CHARM_SPECS:
        entry = {
            "id": item_id,
            "type": 19,
            "classId": 0,
            "name": name,
            "desc": desc,
            "iconId": icon_id,
            "maxStack": 1,
            "isUpToUp": False,
            "levelReq": 0,
        }
        if item_id in by_id:
            idx = by_id[item_id]
            if items[idx] != entry:
                items[idx] = entry
                changed_count += 1
        else:
            items.append(entry)
            by_id[item_id] = len(items) - 1
            changed_count += 1

    new_ver = item_ver + 1 if changed_count > 0 else item_ver
    if changed_count > 0 and not dry_run:
        payload = serialize_version_item(new_ver, items, options, categories)
        v2, it2, op2, ca2 = parse_version_item(payload)
        assert v2 == new_ver and len(it2) == len(items) and len(op2) == len(options) and len(ca2) == len(categories)
        tmp_path = VERSION_ITEM_PATH.with_suffix(".tmp_charm")
        tmp_path.write_bytes(payload)
        os.replace(tmp_path, VERSION_ITEM_PATH)
    return item_ver, new_ver, len(items), changed_count


def main() -> int:
    parser = argparse.ArgumentParser(description="Import 10 NRO charm icons and #506..#515 into version_item.")
    parser.add_argument("--dry-run", action="store_true", help="Check changes without writing files.")
    args = parser.parse_args()

    icons_written = sync_icons(args.dry_run)
    json_changed = sync_item_time_json(args.dry_run)
    old_ver, new_ver, total_items, item_changes = sync_version_item(args.dry_run)
    print(
        f"import_charm_icons: icons_written={icons_written} json_changed={json_changed} "
        f"version_item={old_ver}->{new_ver} items={total_items} changed={item_changes} dry_run={args.dry_run}"
    )
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
