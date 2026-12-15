#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""Idempotently update Senzu Bean (#193..#200) descriptions in Server/data/versions/version_item (v174 -> v175)."""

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

SENZU_BEAN_DESC = {
    193: "Đậu thần cấp 1: Hồi +200 HP, +200 KI và +20% Thể lực (hồi chiêu 5 giây).",
    194: "Đậu thần cấp 2: Hồi +500 HP, +500 KI và +30% Thể lực (hồi chiêu 5 giây).",
    195: "Đậu thần cấp 3: Hồi +1.500 HP, +1.500 KI và +40% Thể lực (hồi chiêu 5 giây).",
    196: "Đậu thần cấp 4: Hồi +4.000 HP, +4.000 KI và +50% Thể lực (hồi chiêu 5 giây).",
    197: "Đậu thần cấp 5: Hồi +10.000 HP, +10.000 KI và +65% Thể lực (hồi chiêu 5 giây).",
    198: "Đậu thần cấp 6: Hồi +25.000 HP, +25.000 KI và +80% Thể lực (hồi chiêu 5 giây).",
    199: "Đậu thần cấp 7: Hồi +60.000 HP, +60.000 KI và +90% Thể lực (hồi chiêu 5 giây).",
    200: "Đậu thần siêu cấp: Hồi +150.000 HP, +150.000 KI và +100% Thể lực (hồi chiêu 5 giây).",
}


def apply_senzu_updates(path: pathlib.Path, dry_run: bool = False) -> int:
    raw = path.read_bytes()
    item_ver, items, options, categories = parse_version_item(raw)
    if serialize_version_item(item_ver, items, options, categories) != raw:
        raise ValueError("Pre-edit round-trip byte check failed for version_item")

    changed = 0
    seen = set()
    for it in items:
        tid = it["id"]
        if tid in SENZU_BEAN_DESC:
            seen.add(tid)
            target_desc = SENZU_BEAN_DESC[tid]
            if it["desc"] != target_desc:
                it["desc"] = target_desc
                changed += 1

    missing = sorted(set(SENZU_BEAN_DESC) - seen)
    if missing:
        raise KeyError(f"Missing bean template IDs in version_item: {missing}")

    new_ver = item_ver + 1 if changed > 0 else item_ver
    if changed > 0 and not dry_run:
        payload = serialize_version_item(new_ver, items, options, categories)
        v2, it2, op2, ca2 = parse_version_item(payload)
        assert v2 == new_ver and len(it2) == len(items) and len(op2) == len(options) and len(ca2) == len(categories)
        assert serialize_version_item(v2, it2, op2, ca2) == payload
        tmp_path = path.with_suffix(".tmp_senzu")
        tmp_path.write_bytes(payload)
        os.replace(tmp_path, path)

    print(
        f"version_item: ver {item_ver} -> {new_ver} | items={len(items)} "
        f"(changed={changed}) | dry_run={dry_run}"
    )
    return new_ver


def main() -> int:
    parser = argparse.ArgumentParser(description="Update version_item for Senzu Beans #193..#200.")
    parser.add_argument("--dry-run", action="store_true")
    args = parser.parse_args()
    if not VERSION_ITEM_PATH.is_file():
        print(f"ERROR: Not found: {VERSION_ITEM_PATH}", file=sys.stderr)
        return 1
    apply_senzu_updates(VERSION_ITEM_PATH, dry_run=args.dry_run)
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
