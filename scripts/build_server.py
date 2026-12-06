#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""Biên dịch chuẩn Server đa nền tảng Windows & Linux VPS (Server/src/tlr/server/*.java -> Server/classes với --release 11)."""
import glob
import os
import shutil
import subprocess
import sys

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), ".."))
SCRIPTS = os.path.dirname(os.path.abspath(__file__))
BUNDLED_JAVAC = os.path.join(ROOT, "Client", "jre", "bin", "javac.exe")
JAVAC = BUNDLED_JAVAC if os.path.isfile(BUNDLED_JAVAC) else (shutil.which("javac") or "javac")

PROTO_JAR = os.path.join(ROOT, "Server", "lib", "game-proto.jar")
if not os.path.isfile(PROTO_JAR):
    client_jar = os.path.join(ROOT, "Client", "game.jar")
    if not os.path.isfile(client_jar):
        subprocess.check_call([sys.executable, os.path.join(SCRIPTS, "build_client.py")])
    os.makedirs(os.path.dirname(PROTO_JAR), exist_ok=True)
    shutil.copy2(client_jar, PROTO_JAR)

SRC_GLOB = os.path.join(ROOT, "Server", "src", "**", "*.java")
OUT_DIR = os.path.join(ROOT, "Server", "classes")

shutil.rmtree(OUT_DIR, ignore_errors=True)
os.makedirs(OUT_DIR, exist_ok=True)
java_files = sorted(glob.glob(SRC_GLOB, recursive=True))
print(f"Compiling {len(java_files)} Server Java files (--release 11)...")
subprocess.check_call([JAVAC, "--release", "11", "-encoding", "UTF-8", "-cp", PROTO_JAR, "-d", OUT_DIR] + java_files)
print("SERVER_BUILD_SUCCESS")
