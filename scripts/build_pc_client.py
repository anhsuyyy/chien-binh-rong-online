#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
Đóng gói bản Client PC độc lập chuẩn gốc (Native .exe + Runtime JRE rút gọn + game.jar gọn nhẹ):
  1. Biên dịch & kiểm chứng bytecode Client/game.jar (-Xverify:all) qua build_client.py.
  2. Tạo icon đa độ phân giải sắc nét từ icon.png gốc.
  3. Dùng jlink + jpackage (--type app-image) đóng gói thư mục độc lập:
       Releases/ChienBinhRong_PC_v0/ChienBinhRong.exe
     (Người chơi tải về giải nén bấm ChienBinhRong.exe chạy ngay, KHÔNG cần cài đặt Java).
  4. Nén sẵn bản phân phối Releases/ChienBinhRong_PC_v0.zip.
"""
import io
import os
import shutil
import stat
import struct
import subprocess
import sys
import tempfile
import zipfile

VERSION_TAG = "v0"
APP_NAME = "ChienBinhRong"
RELEASE_FOLDER_NAME = f"ChienBinhRong_PC_{VERSION_TAG}"

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), ".."))
SCRIPTS = os.path.dirname(os.path.abspath(__file__))
RELEASES_DIR = os.path.join(ROOT, "Releases")
CLIENT_DIR = os.path.join(ROOT, "Client")
GAME_JAR = os.path.join(CLIENT_DIR, "game.jar")

BUNDLED_JRE_BIN = os.path.join(CLIENT_DIR, "jre", "bin")
SYS_JDK_BIN = r"C:\Program Files\Java\jdk-21.0.12.1\bin"
JDK_BIN = BUNDLED_JRE_BIN if os.path.isfile(os.path.join(BUNDLED_JRE_BIN, "jpackage.exe")) else SYS_JDK_BIN
JLINK_EXE = os.path.join(JDK_BIN, "jlink.exe")
JPACKAGE_EXE = os.path.join(JDK_BIN, "jpackage.exe")
JMODS_DIR = os.path.join(os.path.dirname(JDK_BIN), "jmods")


def build_hd_ico_from_jar(jar_path, out_ico_path):
    with zipfile.ZipFile(jar_path, "r") as zf:
        png_bytes = zf.read("icon.png")
    try:
        from PIL import Image
        img = Image.open(io.BytesIO(png_bytes)).convert("RGBA")
        img.save(out_ico_path, format="ICO", sizes=[(256, 256), (128, 128), (64, 64), (48, 48), (32, 32), (16, 16)])
        return
    except Exception:
        pass
    # Pure-Python PNG-in-ICO fallback (Windows Vista+ native 256px PNG icon format)
    header = struct.pack("<HHH", 0, 1, 1)
    entry = struct.pack("<BBBBHHII", 0, 0, 0, 0, 1, 32, len(png_bytes), 6 + 16)
    with open(out_ico_path, "wb") as f:
        f.write(header + entry + png_bytes)


def main():
    print(f"==> [1/4] Biên dịch & kiểm chứng Client/game.jar (phiên bản {VERSION_TAG})...")
    subprocess.check_call([sys.executable, os.path.join(SCRIPTS, "build_client.py")])

    os.makedirs(RELEASES_DIR, exist_ok=True)
    out_app_dir = os.path.join(RELEASES_DIR, RELEASE_FOLDER_NAME)
    out_zip_path = os.path.join(RELEASES_DIR, f"{RELEASE_FOLDER_NAME}.zip")

    work_dir = tempfile.mkdtemp(prefix=".tmp_pc_build_", dir=RELEASES_DIR)
    try:
        input_dir = os.path.join(work_dir, "input")
        runtime_dir = os.path.join(work_dir, "runtime")
        stage_dir = os.path.join(work_dir, "stage")
        ico_path = os.path.join(work_dir, "app_hd.ico")
        os.makedirs(input_dir, exist_ok=True)
        os.makedirs(stage_dir, exist_ok=True)

        shutil.copy2(GAME_JAR, os.path.join(input_dir, "game.jar"))
        build_hd_ico_from_jar(GAME_JAR, ico_path)

        print("==> [2/4] Tạo Runtime Java rút gọn độc lập (jlink)...")
        modules = ",".join([
            "java.se",
            "jdk.crypto.ec",
            "jdk.crypto.cryptoki",
            "jdk.crypto.mscapi",
            "jdk.unsupported",
            "jdk.unsupported.desktop",
            "jdk.charsets",
            "jdk.zipfs",
        ])
        subprocess.check_call([
            JLINK_EXE,
            "--module-path", JMODS_DIR,
            "--add-modules", modules,
            "--strip-debug",
            "--no-man-pages",
            "--no-header-files",
            "--compress=2",
            "--output", runtime_dir,
        ])

        print(f"==> [3/4] Đóng gói {APP_NAME}.exe chuẩn gốc (jpackage app-image)...")
        subprocess.check_call([
            JPACKAGE_EXE,
            "--type", "app-image",
            "--dest", stage_dir,
            "--input", input_dir,
            "--name", APP_NAME,
            "--main-jar", "game.jar",
            "--main-class", "com.girlkun.DesktopLauncher",
            "--runtime-image", runtime_dir,
            "--icon", ico_path,
            "--app-version", "0.1.0",
            "--vendor", "Chien Binh Rong Online",
            "--description", f"Chien Binh Rong Online PC Client ({VERSION_TAG})",
            "--java-options", "-Dfile.encoding=UTF-8",
            "--java-options", "-Xms256m",
            "--java-options", "-Xmx1536m",
        ])

        def _force_rm(func, p, _):
            os.chmod(p, stat.S_IWRITE)
            func(p)

        built_image = os.path.join(stage_dir, APP_NAME)
        if os.path.exists(out_app_dir):
            shutil.rmtree(out_app_dir, onexc=_force_rm)
        shutil.move(built_image, out_app_dir)

        print(f"==> [4/4] Nén gói phát hành {out_zip_path}...")
        if os.path.exists(out_zip_path):
            os.remove(out_zip_path)
        with zipfile.ZipFile(out_zip_path, "w", zipfile.ZIP_DEFLATED, compresslevel=6) as zf:
            for dp, _, fns in os.walk(out_app_dir):
                for fn in sorted(fns):
                    full = os.path.join(dp, fn)
                    rel = os.path.relpath(full, RELEASES_DIR).replace("\\", "/")
                    zf.write(full, rel)

        exe_path = os.path.join(out_app_dir, f"{APP_NAME}.exe")
        zip_mb = os.path.getsize(out_zip_path) / (1024 * 1024)
        print("==========================================================")
        print(f"PC_CLIENT_BUILD_SUCCESS ({VERSION_TAG})")
        print(f"  -> Thư mục chạy ngay : {exe_path}")
        print(f"  -> File nén phát hành: {out_zip_path} ({zip_mb:.2f} MB)")
        print("==========================================================")
    finally:
        shutil.rmtree(work_dir, onexc=lambda fn, p, _: (os.chmod(p, stat.S_IWRITE), fn(p)))


if __name__ == "__main__":
    main()
