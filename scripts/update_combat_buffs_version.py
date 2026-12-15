#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""Idempotently update Server/data/versions/version_item for 10m Combat Buffs (v175 -> v176)."""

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

COMBAT_BUFF_DESC_UPDATES = {
    320: "Dược phẩm kích phát chiến ý.\n+100% Sức đánh gốc trong 10 phút.",
    317: "Dược phẩm tăng cường thể lực.\n+100% HP gốc trong 10 phút.",
    318: "Dược phẩm tăng cường nội lực.\n+100% KI gốc trong 10 phút.",
    308: "Vỏ giáp phòng thủ cường hóa.\nGiảm 50% sát thương nhận vào trong 10 phút.",
    306: "Dược phẩm tăng cường thể lực chiến đấu.\n+100% HP gốc trong 10 phút.",
    307: "Dược phẩm tăng cường nội lực chiến đấu.\n+100% KI gốc trong 10 phút.",
    319: "Thần giáp hộ thể tối thượng.\nGiảm 50% sát thương nhận vào trong 10 phút.",
}


def apply_combat_buff_updates(path: pathlib.Path, dry_run: bool = False) -> int:
    raw = path.read_bytes()
    item_ver, items, options, categories = parse_version_item(raw)
    if serialize_version_item(item_ver, items, options, categories) != raw:
        raise ValueError("Pre-edit round-trip byte check failed for version_item")

    changed_items = 0
    seen_ids = set()
    for it in items:
        tid = it["id"]
        seen_ids.add(tid)
        if tid in COMBAT_BUFF_DESC_UPDATES and it["desc"] != COMBAT_BUFF_DESC_UPDATES[tid]:
            it["desc"] = COMBAT_BUFF_DESC_UPDATES[tid]
            changed_items += 1

    missing = sorted(set(COMBAT_BUFF_DESC_UPDATES) - seen_ids)
    if missing:
        raise KeyError(f"Missing expected item IDs in version_item: {missing}")

    new_ver = item_ver + 1 if changed_items > 0 else item_ver

    if changed_items > 0 and not dry_run:
        payload = serialize_version_item(new_ver, items, options, categories)
        v2, it2, op2, ca2 = parse_version_item(payload)
        assert v2 == new_ver and len(it2) == len(items) and len(op2) == len(options) and len(ca2) == len(categories)
        assert serialize_version_item(v2, it2, op2, ca2) == payload
        tmp_path = path.with_suffix(".tmp_combat_buffs")
        tmp_path.write_bytes(payload)
        os.replace(tmp_path, path)

    print(
        f"version_item: ver {item_ver} -> {new_ver} | items={len(items)} (changed={changed_items}) "
        f"| dry_run={dry_run}"
    )
    return new_ver


def main() -> int:
    parser = argparse.ArgumentParser(description="Update version_item for 10m Combat Buffs (v175 -> v176).")
    parser.add_argument("--dry-run", action="store_true")
    args = parser.parse_args()
    if not VERSION_ITEM_PATH.is_file():
        print(f"ERROR: Not found: {VERSION_ITEM_PATH}", file=sys.stderr)
        return 1
    apply_combat_buff_updates(VERSION_ITEM_PATH, dry_run=args.dry_run)
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
