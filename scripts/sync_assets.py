#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
TLR Single-Source Asset Validator & Manifest Updater (scripts/sync_assets.py)
-----------------------------------------------------------------------------
D:/VibeCode/TLR/Assets_Game/ là KHO TÀI NGUYÊN DUY NHẤT của toàn bộ dự án
(KHÔNG tạo bản sao hay Hardlink sang Server/resources/ hay Client/resources/ nữa —
cả Server, Client Desktop, Web Studio lẫn trình đóng gói APK đều đọc trực tiếp từ Assets_Game/).

Chạy lệnh này (hoặc mở Dong-Bo-Assets.bat) khi bạn thêm/kiểm tra ảnh mới để:
  1. Tự chuẩn hóa header PNG nếu ảnh lấy từ nguồn mã hóa cũ.
  2. Cảnh báo nếu có ảnh nền Map >= 2 MB (trần bộ đệm của Client).
  3. Cập nhật bảng chỉ mục docs/architecture/asset-manifest.jsonl.
"""

import json
import os
import struct
import sys

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), ".."))
ASSETS_GAME = os.path.join(ROOT, "Assets_Game")
MANIFEST_PATH = os.path.join(ROOT, "docs", "architecture", "asset-manifest.jsonl")


def normalize_png_inplace_if_encrypted(path: str) -> None:
    if not path.lower().endswith(".png"):
        return
    try:
        raw = open(path, "rb").read()
        if len(raw) >= 46 and raw[:4] != b"\x89PNG":
            klen = raw[0]
            olen = struct.unpack_from(">i", raw, 1)[0]
            if klen > 0 and olen > 8 and (1 + 4 + klen + olen) == len(raw):
                key = raw[5 : 5 + klen]
                enc = raw[5 + klen :]
                out = bytes(enc[i] ^ key[i % klen] for i in range(olen))
                if out[:4] == b"\x89PNG":
                    with open(path, "wb") as f:
                        f.write(out)
    except OSError:
        pass


def run_validate_and_manifest() -> None:
    if not os.path.isdir(ASSETS_GAME):
        print(f"[sync_assets] Khong tim thay thu muc {ASSETS_GAME}!")
        sys.exit(1)

    icons = 0
    bgs = 0
    others = 0
    manifest_rows = []

    icon_cat_roots = [
        ("01_NhanVat_CaiTrang_Boss", "character_entity"),
        ("02_Quai_Mob", "mob_entity"),
        ("03_NPC", "npc_entity"),
        ("04_Vat_Pham", "item_icon"),
        ("05_Ky_Nang_VFX", "skill_vfx"),
        ("07_Giao_Dien_He_Thong/02_Bang_Tiem_Nang_HUD", "ui_stat_banner"),
        ("07_Giao_Dien_He_Thong/03_Icon_Va_Hieu_Ung_Goc_Engine", "engine_internal_icon"),
        ("07_Giao_Dien_He_Thong/04_Giao_Dien_NRO", "ui_nro_kit"),
    ]

    for rel_root, atype in icon_cat_roots:
        cdir = os.path.join(ASSETS_GAME, *rel_root.split("/"))
        if not os.path.isdir(cdir):
            continue
        for dp, _, fns in os.walk(cdir):
            for fn in sorted(fns):
                if not (fn.lower().endswith(".png") and fn[:-4].isdigit()):
                    continue
                src = os.path.join(dp, fn)
                normalize_png_inplace_if_encrypted(src)
                icons += 1
                rel_asset = os.path.relpath(src, ASSETS_GAME).replace("\\", "/")
                manifest_rows.append({
                    "id": int(fn[:-4]),
                    "asset_path": f"Assets_Game/{rel_asset}",
                    "virtual_path": f"icon/{fn}",
                    "type": atype,
                    "status": "active_runtime",
                    "consumer": os.path.basename(dp),
                    "size_bytes": os.path.getsize(src),
                })

    bg_root = os.path.join(ASSETS_GAME, "06_Ban_Do_Map")
    if os.path.isdir(bg_root):
        for dp, _, fns in os.walk(bg_root):
            for fn in sorted(fns):
                if not fn.lower().endswith(".png"):
                    continue
                src = os.path.join(dp, fn)
                normalize_png_inplace_if_encrypted(src)
                sz = os.path.getsize(src)
                if sz >= 2 * 1024 * 1024:
                    print(f"[CANH BAO] Anh nen map {src} ({sz:,} bytes) >= 2 MB! Can nen PNG 256-color < 2 MB cho Client!")
                bgs += 1
                rel_asset = os.path.relpath(src, ASSETS_GAME).replace("\\", "/")
                manifest_rows.append({
                    "id": fn,
                    "asset_path": f"Assets_Game/{rel_asset}",
                    "virtual_path": f"map/backgrounds/{fn}",
                    "type": "map_background",
                    "status": "active_runtime",
                    "consumer": os.path.basename(dp),
                    "size_bytes": sz,
                })

    extra_map = [
        ("07_Giao_Dien_He_Thong/01_Khung_Giao_Dien_MainImg", "images", "ui_internal_image"),
        ("07_Giao_Dien_He_Thong/04_Giao_Dien_NRO/nro_x4", "nro_x4", "ui_nro_x4"),
        ("08_Am_Thanh_Va_Hat/01_Hieu_Ung_Hat_Particles", "particles", "particle"),
        ("08_Am_Thanh_Va_Hat/02_Am_Thanh_Hieu_Ung_SFX", "sounds", "sound_sfx"),
        ("08_Am_Thanh_Va_Hat/03_Nhac_Nen_BGM", "musics", "music_bgm"),
    ]
    for g_sub, s_sub, atype in extra_map:
        gdir = os.path.join(ASSETS_GAME, *g_sub.split("/"))
        if not os.path.isdir(gdir):
            continue
        for dp, _, fns in os.walk(gdir):
            for fn in sorted(fns):
                src = os.path.join(dp, fn)
                if fn.lower().endswith(".png"):
                    normalize_png_inplace_if_encrypted(src)
                rel = os.path.relpath(src, gdir).replace("\\", "/")
                others += 1
                manifest_rows.append({
                    "id": rel,
                    "asset_path": f"Assets_Game/{g_sub}/{rel}",
                    "virtual_path": f"{s_sub}/{rel}",
                    "type": atype,
                    "status": "active_runtime",
                    "consumer": f"Client/Server {s_sub}",
                    "size_bytes": os.path.getsize(src),
                })

    os.makedirs(os.path.dirname(MANIFEST_PATH), exist_ok=True)
    with open(MANIFEST_PATH, "w", encoding="utf-8") as mf:
        for row in manifest_rows:
            mf.write(json.dumps(row, ensure_ascii=False) + "\n")

    print(
        f"[sync_assets] Kiem tra kho Assets_Game thanh cong: "
        f"{icons:,} icons, {bgs:,} map BGs, {others:,} UI/Audio/Particles "
        f"(Manifest: {len(manifest_rows):,} muc — 0 ban sao phu)!"
    )


if __name__ == "__main__":
    run_validate_and_manifest()
