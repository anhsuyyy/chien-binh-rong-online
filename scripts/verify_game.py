#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
Máy Quét Lỗi Chéo Tự Động Đa Nền Tảng (Zero-Regression Gate) — Chiến Binh Rồng Online.
Chạy kiểm chứng toàn diện trong ~5 giây trên cả Windows & Linux VPS:
  1. Biên dịch Server (--release 11)
  2. Kiểm tra Bytecode Client (-Xverify:all trên toàn bộ 3,283 class)
  3. Chạy giả lập RAM RegressionSmokeVerifier (71 Map, NPC V2, 5 Chỉ số + Giáp, 28 Kỹ năng, 4 Ô trang bị, Cô lập main)
"""
import os
import shutil
import subprocess
import sys

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), ".."))
WIN_JDK21 = r"C:\Program Files\Java\jdk-21.0.12.1\bin\java.exe"
BUNDLED_JAVA = os.path.join(ROOT, "Client", "jre", "bin", "java.exe")
JAVA_BIN = WIN_JDK21 if os.path.isfile(WIN_JDK21) else (BUNDLED_JAVA if os.path.isfile(BUNDLED_JAVA) else (shutil.which("java") or "java"))


def run_step(title: str, cmd: list[str], cwd: str = ROOT) -> None:
    print(f"==> {title}")
    proc = subprocess.run(cmd, cwd=cwd, text=True, capture_output=True, encoding="utf-8", errors="replace")
    if proc.stdout:
        print(proc.stdout.strip())
    if proc.returncode != 0:
        if proc.stderr:
            print(proc.stderr.strip(), file=sys.stderr)
        raise SystemExit(f"[FAILED] {title} (exit={proc.returncode})")


def main() -> None:
    run_step("[1/3] Biên dịch Server", [sys.executable, os.path.join(ROOT, "scripts", "build_server.py")])
    run_step("[2/3] Kiểm tra Bytecode Client (-Xverify:all)", [sys.executable, os.path.join(ROOT, "scripts", "verify_bytecode.py")])
    cp = f"{os.path.join(ROOT, 'Server', 'classes')}{os.pathsep}{os.path.join(ROOT, 'Server', 'lib', '*')}"
    run_step(
        "[3/3] Quét hồi quy logic & tài nguyên (RegressionSmokeVerifier)",
        [JAVA_BIN, "-Dfile.encoding=UTF-8", "-cp", cp, "tlr.server.RegressionSmokeVerifier"],
    )
    print("==========================================================")
    print("VERIFY_GAME_ALL_GREEN — Không phát hiện lỗi chéo!")
    print("==========================================================")


if __name__ == "__main__":
    main()
