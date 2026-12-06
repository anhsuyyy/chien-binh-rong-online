#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""Quy trình chuẩn 1 lệnh đa nền tảng: Biên dịch Client (--release 8) -> Vá ady.class -> Đóng gói game.jar -> Kiểm chứng -Xverify:all."""
import os
import shutil
import subprocess
import sys

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), ".."))
SCRIPTS = os.path.dirname(os.path.abspath(__file__))
BUNDLED_JAVAC = os.path.join(ROOT, "Client", "jre", "bin", "javac.exe")
JAVAC = BUNDLED_JAVAC if os.path.isfile(BUNDLED_JAVAC) else (shutil.which("javac") or "javac")
BASE_JAR = os.path.join(ROOT, "Client", "game.jar.bak_tlr103")
PATCH_SRC = os.path.join(ROOT, "Client", "patch_src")
PATCH_CLS = os.path.join(ROOT, "Client", "patch_classes")

java_files = []
for dp, _, fns in os.walk(PATCH_SRC):
    for fn in sorted(fns):
        if fn.endswith(".java"):
            java_files.append(os.path.join(dp, fn))

os.makedirs(PATCH_CLS, exist_ok=True)
print(f"[1/4] Compiling {len(java_files)} Client patch files (--release 8)...")
subprocess.check_call([JAVAC, "--release", "8", "-encoding", "UTF-8", "-Xlint:-options", "-cp", BASE_JAR, "-d", PATCH_CLS] + java_files)

print("[2/4] Patching ady.class...")
subprocess.check_call([sys.executable, os.path.join(SCRIPTS, "patch_ady_v2.py")])

print("[3/4] Packaging Client/game.jar...")
subprocess.check_call([sys.executable, os.path.join(SCRIPTS, "package_client_v2.py")])

print("[4/4] Verifying bytecode (-Xverify:all)...")
subprocess.check_call([sys.executable, os.path.join(SCRIPTS, "verify_bytecode.py")])
print("CLIENT_BUILD_AND_VERIFY_SUCCESS")
