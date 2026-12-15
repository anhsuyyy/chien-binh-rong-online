#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""Idempotently update Server/data/versions/version_item for Costume Soul system (v176 -> v177)."""

import argparse
import os
import pathlib
import sys

SCRIPT_DIR = pathlib.Path(__file__).resolve().parent
sys.path.insert(0, str(SCRIPT_DIR))

from update_item_balance_version import (  # noqa: E402
    VERSION_ITEM_PATH,
    parse_version_item,
    serialize_version_item,
)

COSTUME_SOUL_UPDATES = {
    176: {
        "maxStack": 1,
        "isUpToUp": False,
        "desc": (
            "Ghép tối đa 10 cải trang khác nhau tại Quốc Vương Namek (Đảo Guru). "
            "Mỗi cải trang kế thừa 10% chỉ số gốc. Chỉ dùng cho Nhân vật."
        ),
    },
    458: {
        "maxStack": 1,
        "isUpToUp": False,
        "desc": (
            "Ghép tối đa 10 cải trang khác nhau tại Quốc Vương Namek (Đảo Guru). "
            "Mỗi cải trang kế thừa 10% chỉ số gốc. Chỉ dùng cho Đệ tử."
        ),
    },
    457: {
        "maxStack": 20,
        "isUpToUp": True,
        "desc": (
            "Nguyên liệu ghép cải trang vào Linh hồn cải trang (Nhân vật & Đệ tử) "
            "tại Quốc Vương Namek (Đảo Guru). Rớt từ Boss Thế Giới, Thủ Lĩnh Lv.30+ và Phó bản Doanh Trại."
        ),
    },
}


def apply_costume_soul_updates(path: pathlib.Path, dry_run: bool = False) -> int:
    raw = path.read_bytes()
    item_ver, items, options, categories = parse_version_item(raw)
    if serialize_version_item(item_ver, items, options, categories) != raw:
        raise ValueError("Pre-edit round-trip byte check failed for version_item")

    changed_items = 0
    seen_ids = set()
    for it in items:
        tid = it["id"]
        seen_ids.add(tid)
        spec = COSTUME_SOUL_UPDATES.get(tid)
        if spec is None:
            continue
        item_changed = False
        for key, target_val in spec.items():
            if it[key] != target_val:
                it[key] = target_val
                item_changed = True
        if item_changed:
            changed_items += 1

    missing = sorted(set(COSTUME_SOUL_UPDATES) - seen_ids)
    if missing:
        raise KeyError(f"Missing expected item IDs in version_item: {missing}")

    new_ver = item_ver + 1 if changed_items > 0 else item_ver

    if changed_items > 0 and not dry_run:
        payload = serialize_version_item(new_ver, items, options, categories)
        v2, it2, op2, ca2 = parse_version_item(payload)
        assert v2 == new_ver and len(it2) == len(items) and len(op2) == len(options) and len(ca2) == len(categories)
        assert serialize_version_item(v2, it2, op2, ca2) == payload
        tmp_path = path.with_suffix(".tmp_costume_soul")
        tmp_path.write_bytes(payload)
        os.replace(tmp_path, path)

    print(
        f"version_item: ver {item_ver} -> {new_ver} | items={len(items)} (changed={changed_items}) "
        f"| dry_run={dry_run}"
    )
    return new_ver


def main() -> int:
    parser = argparse.ArgumentParser(description="Update version_item for Costume Soul system (v176 -> v177).")
    parser.add_argument("--dry-run", action="store_true")
    args = parser.parse_args()
    if not VERSION_ITEM_PATH.is_file():
        print(f"ERROR: Not found: {VERSION_ITEM_PATH}", file=sys.stderr)
        return 1
    apply_costume_soul_updates(VERSION_ITEM_PATH, dry_run=args.dry_run)
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
