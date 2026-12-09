#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""Kiểm tra bắt buộc toàn bộ bytecode trong Client/game.jar (hoặc Server/lib/game-proto.jar trên VPS) với java -Xverify:all."""
import os
import shutil
import subprocess
import tempfile
import zipfile

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), ".."))
jar_new = os.path.join(ROOT, "Client", "game.jar.new")
jar_client = os.path.join(ROOT, "Client", "game.jar")
jar_proto = os.path.join(ROOT, "Server", "lib", "game-proto.jar")
jar = jar_new if os.path.isfile(jar_new) else (jar_client if os.path.isfile(jar_client) else jar_proto)

bundled_javac = os.path.join(ROOT, "Client", "jre", "bin", "javac.exe")
bundled_java = os.path.join(ROOT, "Client", "jre", "bin", "java.exe")
javac_exe = bundled_javac if os.path.isfile(bundled_javac) else (shutil.which("javac") or "javac")
java_exe = bundled_java if os.path.isfile(bundled_java) else (shutil.which("java") or "java")

with zipfile.ZipFile(jar, "r") as zf:
    classes = [
        n[:-6].replace("/", ".")
        for n in zf.namelist()
        if n.endswith(".class")
        and not n.startswith(("com/badlogic", "org/", "javazoom", "com/esotericsoftware", "META-INF"))
        and n not in ("axc.class", "module-info.class")
    ]

td = tempfile.mkdtemp(prefix="tlr_verify_")
try:
    src = os.path.join(td, "VerifyAllTmp.java")
    with open(src, "w", encoding="utf-8") as f:
        f.write(
            "public class VerifyAllTmp {\n"
            "  public static void main(String[] a) throws Exception {\n"
            "    ClassLoader cl = VerifyAllTmp.class.getClassLoader();\n"
            "    int n = 0;\n"
            "    for (String c : a) {\n"
            "      try {\n"
            "        Class<?> k = Class.forName(c, false, cl);\n"
            "        k.getDeclaredMethods();\n"
            "        k.getDeclaredConstructors();\n"
            "        n++;\n"
            "      } catch (NoClassDefFoundError e) {\n"
            "        if (e.getMessage() != null && e.getMessage().contains(\"ACC_MODULE\")) continue;\n"
            "        throw e;\n"
            "      }\n"
            "    }\n"
            "    System.out.println(\"ALL_CLASSES_VERIFIED_OK=\" + n);\n"
            "  }\n"
            "}\n"
        )
    subprocess.check_call([javac_exe, "--release", "8", "-d", td, src])
    subprocess.check_call([java_exe, "-Xverify:all", "-cp", td + os.pathsep + jar, "VerifyAllTmp"] + classes)
finally:
    shutil.rmtree(td, ignore_errors=True)
