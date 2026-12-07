#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""Đóng gói Client/game.jar.bak_tlr103 + Client/patch_classes -> Client/game.jar (& Server/lib/game-proto.jar)."""
import os
import shutil
import socket
import zipfile

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), ".."))
src_jar = os.path.join(ROOT, "Client", "game.jar.bak_tlr103")
patch_dir = os.path.join(ROOT, "Client", "patch_classes")
out_jar = os.path.join(ROOT, "Client", "game.jar")
tmp_jar = os.path.join(ROOT, "Client", "game.jar.tmp_build")
proto_jar = os.path.join(ROOT, "Server", "lib", "game-proto.jar")

patches = {}
for root, _, files in os.walk(patch_dir):
    for f in files:
        if f.endswith(".class"):
            full = os.path.join(root, f)
            rel = os.path.relpath(full, patch_dir).replace("\\", "/")
            patches[rel] = full

ver_dir = os.path.join(ROOT, "Server", "data", "versions")
initial_tables = {
    "version-item": os.path.join(ver_dir, "version_item"),
    "version-map": os.path.join(ver_dir, "version_map"),
    "version-skill": os.path.join(ver_dir, "version_skill"),
    "version-character-data": os.path.join(ver_dir, "version_character"),
    "version-mob-data": os.path.join(ver_dir, "version_mob"),
}
for arc_name, src_ver in initial_tables.items():
    if os.path.isfile(src_ver):
        patches[arc_name] = src_ver

nro_ui_dir = os.path.join(ROOT, "Assets_Game", "07_Giao_Dien_He_Thong", "04_Giao_Dien_NRO")
nro_asset_count = 0
if os.path.isdir(nro_ui_dir):
    for fn in sorted(os.listdir(nro_ui_dir)):
        if fn.lower().endswith(".png") and fn[:-4].isdigit():
            patches[f"resources/icon/{fn}"] = os.path.join(nro_ui_dir, fn)
            nro_asset_count += 1
    nro_x4_dir = os.path.join(nro_ui_dir, "nro_x4")
    if os.path.isdir(nro_x4_dir):
        for dp, _, fns in os.walk(nro_x4_dir):
            for fn in sorted(fns):
                full = os.path.join(dp, fn)
                rel = os.path.relpath(full, nro_x4_dir).replace("\\", "/")
                patches[f"nro_x4/{rel}"] = full
                nro_asset_count += 1

print(f"Packaging {len(patches)} entries ({nro_asset_count} Login UI assets) into {out_jar}...")
with zipfile.ZipFile(src_jar, "r") as zin, zipfile.ZipFile(tmp_jar, "w", zipfile.ZIP_DEFLATED) as zout:
    for item in zin.infolist():
        if item.filename in patches:
            continue
        zout.writestr(item, zin.read(item.filename))
    for rel, full in sorted(patches.items()):
        zout.write(full, rel)

with zipfile.ZipFile(tmp_jar, "r") as zchk:
    names = zchk.namelist()
    assert len(names) == len(set(names)), "Duplicate zip entries found!"

def is_port_open(port):
    with socket.socket(socket.AF_INET, socket.SOCK_STREAM) as s:
        s.settimeout(0.2)
        return s.connect_ex(("127.0.0.1", port)) == 0


built_target = out_jar
try:
    shutil.move(tmp_jar, out_jar)
    new_stale = os.path.join(ROOT, "Client", "game.jar.new")
    if os.path.exists(new_stale):
        os.remove(new_stale)
except PermissionError:
    built_target = os.path.join(ROOT, "Client", "game.jar.new")
    shutil.move(tmp_jar, built_target)
    print(f"Client is open; wrote {built_target} (Chay-Client-TLR.bat will swap on next launch)")

if not is_port_open(7550):
    try:
        os.makedirs(os.path.dirname(proto_jar), exist_ok=True)
        shutil.copy2(built_target, proto_jar)
        print(f"Built {built_target} ({os.path.getsize(built_target)} bytes) and synced {proto_jar}")
    except PermissionError:
        print(f"Built {built_target} ({os.path.getsize(built_target)} bytes)")
else:
    print(f"Built {built_target} ({os.path.getsize(built_target)} bytes) (Server live on :7550; skipped open {proto_jar})")

# Tự động đồng bộ luôn sang bản cài PC (Releases/ChienBinhRong_PC_v0/app/game.jar) để mở ChienBinhRong.exe nhận code mới ngay!
pc_rel_jar = os.path.join(ROOT, "Releases", "ChienBinhRong_PC_v0", "app", "game.jar")
if os.path.isdir(os.path.dirname(pc_rel_jar)):
    try:
        shutil.copy2(built_target, pc_rel_jar)
        print(f"Synced PC Release JAR -> {pc_rel_jar}")
    except PermissionError:
        print(f"Note: {pc_rel_jar} is currently open in ChienBinhRong.exe (close ChienBinhRong.exe to update)")

