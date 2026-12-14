#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""Idempotently update Server/data/versions/version_item for Pet Gear Tiers (v173 -> v174)."""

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

PET_GEAR_IDS = {
    339, 340, 341, 342,  # Uub (classId 6)
    343, 344, 345, 346,  # Kagyu (classId 7)
    347, 348, 349, 350,  # Tarble (classId 8)
    351, 352, 353, 355,  # Kyabe (classId 9)
    356, 357, 358, 359,  # Pan (classId 10)
    360, 361, 362, 363,  # Seeker (classId 11)
}

STONE_DESC_UPDATES = {
    365: "Nguyên liệu nâng bậc trang bị Đệ tử lên Lv.10 tại Quốc Vương Namek (tỉ lệ 80%).",
    366: "Nguyên liệu nâng bậc trang bị Đệ tử lên Lv.20 tại Quốc Vương Namek (tỉ lệ 60%).",
    368: "Nguyên liệu nâng bậc trang bị Đệ tử lên Lv.30 tại Quốc Vương Namek (tỉ lệ 40%).",
    370: "Nguyên liệu nâng bậc trang bị Đệ tử lên Lv.40 tại Quốc Vương Namek (tỉ lệ 20%).",
    371: "Nguyên liệu nâng bậc trang bị Đệ tử lên Lv.50 tại Quốc Vương Namek (tỉ lệ 10%).",
}

NEW_OPTIONS = {
    125: "Bậc trang bị Đệ tử: #/5",
    126: "Yêu cầu Đệ tử: Lv.#",
    127: "Hệ số phẩm chất gốc: #%",
}


def apply_pet_gear_updates(path: pathlib.Path, dry_run: bool = False) -> int:
    raw = path.read_bytes()
    item_ver, items, options, categories = parse_version_item(raw)
    if serialize_version_item(item_ver, items, options, categories) != raw:
        raise ValueError("Pre-edit round-trip byte check failed for version_item")

    changed_items = 0
    seen_ids = set()
    for it in items:
        tid = it["id"]
        seen_ids.add(tid)
        if tid in PET_GEAR_IDS:
            if it["classId"] not in (6, 7, 8, 9, 10, 11) or it["type"] not in (1, 2, 3, 4):
                raise ValueError(f"Unexpected template metadata for pet gear #{tid}: {it}")
            if it["levelReq"] != 1:
                it["levelReq"] = 1
                changed_items += 1
        elif 6 <= it["classId"] <= 11:
            raise ValueError(f"Found unexpected item #{tid} with pet gear classId={it['classId']}")

        if tid in STONE_DESC_UPDATES and it["desc"] != STONE_DESC_UPDATES[tid]:
            it["desc"] = STONE_DESC_UPDATES[tid]
            changed_items += 1

    missing = sorted((PET_GEAR_IDS | set(STONE_DESC_UPDATES)) - seen_ids)
    if missing:
        raise KeyError(f"Missing expected item IDs in version_item: {missing}")

    changed_opts = 0
    opt_idx = {oid: idx for idx, (oid, _) in enumerate(options)}
    for oid in sorted(NEW_OPTIONS):
        text = NEW_OPTIONS[oid]
        if oid in opt_idx:
            idx = opt_idx[oid]
            if options[idx][1] != text:
                options[idx][1] = text
                changed_opts += 1
        else:
            options.append([oid, text])
            opt_idx[oid] = len(options) - 1
            changed_opts += 1

    changed = (changed_items + changed_opts) > 0
    new_ver = item_ver + 1 if changed else item_ver

    if changed and not dry_run:
        payload = serialize_version_item(new_ver, items, options, categories)
        v2, it2, op2, ca2 = parse_version_item(payload)
        assert v2 == new_ver and len(it2) == len(items) and len(op2) == len(options) and len(ca2) == len(categories)
        assert serialize_version_item(v2, it2, op2, ca2) == payload
        tmp_path = path.with_suffix(".tmp_pet_gear")
        tmp_path.write_bytes(payload)
        os.replace(tmp_path, path)

    print(
        f"version_item: ver {item_ver} -> {new_ver} | items={len(items)} (changed={changed_items}) "
        f"| opts={len(options)} (changed={changed_opts}) | dry_run={dry_run}"
    )
    return new_ver


def main() -> int:
    parser = argparse.ArgumentParser(description="Update version_item for Pet Gear Tiers (v173 -> v174).")
    parser.add_argument("--dry-run", action="store_true")
    args = parser.parse_args()
    if not VERSION_ITEM_PATH.is_file():
        print(f"ERROR: Not found: {VERSION_ITEM_PATH}", file=sys.stderr)
        return 1
    apply_pet_gear_updates(VERSION_ITEM_PATH, dry_run=args.dry_run)
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
