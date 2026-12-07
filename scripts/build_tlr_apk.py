import sys
import tempfile
import os, shutil, struct, subprocess, zipfile

VERSION_TAG = "v0"
BUNDLE_FULL_OFFLINE = ("--full" in sys.argv)

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), ".."))
JAVA_EXE = r"C:\Program Files\Java\jdk-21.0.12.1\bin\java.exe"
JAVAC_EXE = r"C:\Program Files\Java\jdk-21.0.12.1\bin\javac.exe"
JDK_HOME = r"C:\Program Files\Java\jdk-21.0.12.1"
APK_TOOLS = os.path.join(ROOT, "tools", "apk_tools")
R8_JAR = os.path.join(APK_TOOLS, "r8.jar")
APKTOOL_JAR = os.path.join(APK_TOOLS, "apktool.jar")
SIGNER_JAR = os.path.join(APK_TOOLS, "uber-apk-signer.jar")
RELEASE_KS = os.path.join(APK_TOOLS, "tlr_release.jks")

GAME_JAR = os.path.join(ROOT, "Client", "game.jar")
RELEASES_DIR = os.path.join(ROOT, "Releases")
OUT_APK = os.path.join(RELEASES_DIR, f"ChienBinhRong_{VERSION_TAG}.apk")
LEGACY_APK = os.path.join(RELEASES_DIR, "TLR_Online.apk")
BAK_APK = os.path.join(APK_TOOLS, "TLR_Online.bak_vanilla.apk")
SMALI18_SRC = os.path.join(APK_TOOLS, "smali_classes18")
ASSETS_GAME_DIR = os.path.join(ROOT, "Assets_Game")
SERVER_VER_DIR = os.path.join(ROOT, "Server", "data", "versions")
os.makedirs(RELEASES_DIR, exist_ok=True)

WORK = tempfile.mkdtemp(prefix="tlr_apk_sync_")
if os.path.exists(WORK):
    shutil.rmtree(WORK)
os.makedirs(WORK, exist_ok=True)

base_libs_dex = os.path.join(WORK, "base_libs.dex")
r_classes_dex = os.path.join(WORK, "r_classes.dex")
with zipfile.ZipFile(BAK_APK, "r") as za:
    open(base_libs_dex, "wb").write(za.read("classes.dex"))
    open(r_classes_dex, "wb").write(za.read("classes17.dex"))


def is_module_info_class(raw_bytes):
    try:
        pos = 8
        cp_cnt = struct.unpack_from(">H", raw_bytes, pos)[0]
        pos += 2
        i = 1
        while i < cp_cnt:
            t = raw_bytes[pos]
            pos += 1
            if t == 1:
                ln = struct.unpack_from(">H", raw_bytes, pos)[0]
                pos += 2 + ln
            elif t in (3, 4, 9, 10, 11, 12, 17, 18):
                pos += 4
            elif t in (5, 6):
                pos += 8
                i += 1
            elif t in (7, 8, 16, 19, 20):
                pos += 2
            elif t == 15:
                pos += 3
            i += 1
        acc, _, super_cls = struct.unpack_from(">HHH", raw_bytes, pos)
        return (acc & 0x8000) != 0 or super_cls == 0
    except Exception:
        return False


# 1. Build tiny compile-time Android SDK stubs + standard non-reflective AndroidFpsHelper
stubs_src = os.path.join(WORK, "android_stubs_src")
stubs_cls = os.path.join(WORK, "android_stubs_cls")
helper_src = os.path.join(WORK, "helper_src")
helper_cls = os.path.join(WORK, "helper_cls")
for d in (stubs_src, stubs_cls, helper_src, helper_cls):
    os.makedirs(d, exist_ok=True)

stub_files = {
    "android/app/Activity.java": """
package android.app;
import android.view.Window;
import android.view.WindowManager;
public class Activity {
    public Window getWindow() { return null; }
    public WindowManager getWindowManager() { return null; }
    public final void runOnUiThread(Runnable action) {}
}
""",
    "android/os/Build.java": """
package android.os;
public class Build {
    public static class VERSION {
        public static int SDK_INT;
    }
}
""",
    "android/view/View.java": """
package android.view;
public class View {
    public boolean postDelayed(Runnable action, long delayMillis) { return false; }
}
""",
    "android/view/Surface.java": """
package android.view;
public class Surface {
    public boolean isValid() { return false; }
    public void setFrameRate(float frameRate, int compatibility) {}
}
""",
    "android/view/SurfaceHolder.java": """
package android.view;
public interface SurfaceHolder {
    Surface getSurface();
}
""",
    "android/view/SurfaceView.java": """
package android.view;
public class SurfaceView extends View {
    public SurfaceHolder getHolder() { return null; }
}
""",
    "android/view/Window.java": """
package android.view;
public abstract class Window {
    public WindowManager.LayoutParams getAttributes() { return null; }
    public void setAttributes(WindowManager.LayoutParams a) {}
}
""",
    "android/view/WindowManager.java": """
package android.view;
public interface WindowManager {
    Display getDefaultDisplay();
    public static class LayoutParams {
        public float preferredRefreshRate;
        public int preferredDisplayModeId;
    }
}
""",
    "android/view/Display.java": """
package android.view;
public final class Display {
    public Mode getMode() { return null; }
    public Mode[] getSupportedModes() { return null; }
    public static final class Mode {
        public int getModeId() { return 0; }
        public int getPhysicalWidth() { return 0; }
        public int getPhysicalHeight() { return 0; }
        public float getRefreshRate() { return 60.0f; }
    }
}
""",
    "com/badlogic/gdx/backends/android/AndroidGraphics.java": """
package com.badlogic.gdx.backends.android;
import android.view.View;
public class AndroidGraphics {
    public View getView() { return null; }
}
""",
    "com/badlogic/gdx/backends/android/AndroidApplication.java": """
package com.badlogic.gdx.backends.android;
import android.app.Activity;
public class AndroidApplication extends Activity {
    public AndroidGraphics getGraphics() { return null; }
}
""",
}

stub_java_list = []
for rel, code in stub_files.items():
    p = os.path.join(stubs_src, rel)
    os.makedirs(os.path.dirname(p), exist_ok=True)
    open(p, "w", encoding="utf-8").write(code.strip() + "\n")
    stub_java_list.append(p)

subprocess.run([JAVAC_EXE, "--release", "8", "-d", stubs_cls] + stub_java_list, check=True)
android_stubs_jar = os.path.join(WORK, "android_stubs.jar")
with zipfile.ZipFile(android_stubs_jar, "w", zipfile.ZIP_DEFLATED) as zs:
    for r, _, fs in os.walk(stubs_cls):
        for f in fs:
            if f.endswith(".class"):
                full = os.path.join(r, f)
                rel = os.path.relpath(full, stubs_cls).replace("\\", "/")
                zs.write(full, rel)

fps_helper_java = os.path.join(helper_src, "AndroidFpsHelper.java")
open(fps_helper_java, "w", encoding="utf-8").write("""
import android.os.Build;
import android.view.Display;
import android.view.Surface;
import android.view.SurfaceHolder;
import android.view.SurfaceView;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import com.badlogic.gdx.backends.android.AndroidApplication;
import com.badlogic.gdx.backends.android.AndroidGraphics;

public class AndroidFpsHelper {
    private static AndroidApplication currentApp;

    public static void install(final AndroidApplication app) {
        if (app == null) {
            return;
        }
        currentApp = app;
        aek.setFpsApplier(new aek.FpsApplier() {
            @Override
            public void apply(final int fps) {
                applyRefreshRate(currentApp, fps);
            }
        });
        applyRefreshRate(app, aek.getTargetFps());
    }

    private static void applySurfaceRateOnly(AndroidApplication app, int targetFps) {
        try {
            if (Build.VERSION.SDK_INT >= 30 && app != null) {
                AndroidGraphics ag = app.getGraphics();
                if (ag != null) {
                    View v = ag.getView();
                    if (v instanceof SurfaceView) {
                        SurfaceHolder holder = ((SurfaceView) v).getHolder();
                        if (holder != null) {
                            Surface surface = holder.getSurface();
                            if (surface != null && surface.isValid()) {
                                surface.setFrameRate((float) targetFps, 1);
                            }
                        }
                    }
                }
            }
        } catch (Throwable ignored) {}
    }

    private static void applyRefreshRate(final AndroidApplication app, final int targetFps) {
        if (app == null) {
            return;
        }
        app.runOnUiThread(new Runnable() {
            @Override
            public void run() {
                try {
                    Window window = app.getWindow();
                    if (window != null) {
                        WindowManager.LayoutParams lp = window.getAttributes();
                        if (lp != null) {
                            lp.preferredRefreshRate = (float) targetFps;
                            WindowManager wm = app.getWindowManager();
                            if (wm != null) {
                                Display display = wm.getDefaultDisplay();
                                if (display != null) {
                                    Display.Mode cur = display.getMode();
                                    Display.Mode[] modes = display.getSupportedModes();
                                    if (cur != null && modes != null) {
                                        int cw = cur.getPhysicalWidth();
                                        int ch = cur.getPhysicalHeight();
                                        int bestId = 0;
                                        float bestDiff = 9999.0f;
                                        for (int i = 0; i < modes.length; i++) {
                                            Display.Mode m = modes[i];
                                            if (m.getPhysicalWidth() == cw && m.getPhysicalHeight() == ch) {
                                                float diff = Math.abs(m.getRefreshRate() - (float) targetFps);
                                                if (diff < bestDiff) {
                                                    bestDiff = diff;
                                                    bestId = m.getModeId();
                                                }
                                            }
                                        }
                                        if (bestId == 0) {
                                            for (int i = 0; i < modes.length; i++) {
                                                Display.Mode m = modes[i];
                                                float diff = Math.abs(m.getRefreshRate() - (float) targetFps);
                                                if (diff < bestDiff) {
                                                    bestDiff = diff;
                                                    bestId = m.getModeId();
                                                }
                                            }
                                        }
                                        if (bestId != 0) {
                                            lp.preferredDisplayModeId = bestId;
                                        }
                                    }
                                }
                            }
                            window.setAttributes(lp);
                        }
                    }
                    applySurfaceRateOnly(app, targetFps);
                    AndroidGraphics ag = app.getGraphics();
                    if (ag != null && ag.getView() != null) {
                        ag.getView().postDelayed(new Runnable() {
                            @Override
                            public void run() {
                                applySurfaceRateOnly(app, aek.getTargetFps());
                            }
                        }, 600L);
                    }
                } catch (Throwable ignored) {
                }
            }
        });
    }
}
""".strip() + "\n")

subprocess.run(
    [JAVAC_EXE, "--release", "8", "-cp", f"{android_stubs_jar};{GAME_JAR}", "-d", helper_cls, fps_helper_java],
    check=True,
)

# 2. Extract all default-package game classes + AndroidFpsHelper into game_core.jar, and library classes into libs_cp.jar
game_core_jar = os.path.join(WORK, "game_core.jar")
libs_cp_jar = os.path.join(WORK, "libs_cp.jar")
cls_count = 0
with zipfile.ZipFile(GAME_JAR, "r") as zj, \
     zipfile.ZipFile(game_core_jar, "w", zipfile.ZIP_DEFLATED) as zout, \
     zipfile.ZipFile(libs_cp_jar, "w", zipfile.ZIP_DEFLATED) as zlib:
    for item in zj.infolist():
        if item.filename.endswith(".class"):
            raw_cls = zj.read(item.filename)
            if is_module_info_class(raw_cls):
                continue
            if "/" not in item.filename:
                zout.writestr(item.filename, raw_cls)
                cls_count += 1
            else:
                zlib.writestr(item.filename, raw_cls)
    for f in sorted(os.listdir(helper_cls)):
        if f.endswith(".class"):
            raw_h = open(os.path.join(helper_cls, f), "rb").read()
            assert b"java/lang/reflect" not in raw_h, f"Reflection found in {f}!"
            zout.writestr(f, raw_h)
            cls_count += 1
    with zipfile.ZipFile(android_stubs_jar, "r") as zst:
        for item in zst.infolist():
            if item.filename.endswith(".class"):
                zlib.writestr(item.filename, zst.read(item.filename))

print(f"Prepared {cls_count} classes in game_core.jar (0 reflection in helper)")

# 3. Run Google D8 to compile game_core.jar -> dex
dex_game_dir = os.path.join(WORK, "dex_game")
os.makedirs(dex_game_dir, exist_ok=True)
d8_cmd = [
    JAVA_EXE, "-cp", R8_JAR, "com.android.tools.r8.D8",
    "--release",
    "--min-api", "26",
    "--lib", JDK_HOME,
    "--classpath", libs_cp_jar,
    "--output", dex_game_dir,
    game_core_jar,
]
print("Running D8 on game_core.jar...")
subprocess.run(d8_cmd, check=True)
game_dex_files = sorted(f for f in os.listdir(dex_game_dir) if f.endswith(".dex"))
print("D8 produced:", [(f, os.path.getsize(os.path.join(dex_game_dir, f))) for f in game_dex_files])

# 4. Bridge smali_classes18 (AndroidLauncher & AndroidNativeTextFieldBar)
s18_dst = os.path.join(WORK, "smali_launcher")
shutil.copytree(SMALI18_SRC, s18_dst)

replacements = [
    ("Lcom/girlkun/NinninGame;->keyboardSizeChanged(I)V", "Lxk;->a(I)V"),
    ("Lcom/girlkun/NinninGame;-><init>()V", "Lxk;-><init>()V"),
    ("Lcom/girlkun/NinninGame;", "Lxk;"),
    ("Lcom/girlkun/managers/inputs/nativeinput/NativeTextFieldManager;->setProvider(Lcom/girlkun/managers/inputs/nativeinput/INativeTextFieldProvider;)V", "Laeu;->a(Laer;)V"),
    ("Lcom/girlkun/managers/inputs/nativeinput/NativeTextFieldCallback;->onTextChanged(Ljava/lang/String;)V", "Laes;->a(Ljava/lang/String;)V"),
    ("Lcom/girlkun/managers/inputs/nativeinput/NativeTextFieldCallback;->onDone(Ljava/lang/String;)V", "Laes;->b(Ljava/lang/String;)V"),
    ("Lcom/girlkun/managers/inputs/nativeinput/NativeTextFieldConfig;->initialText:Ljava/lang/String;", "Laet;->a:Ljava/lang/String;"),
    ("Lcom/girlkun/managers/inputs/nativeinput/NativeTextFieldConfig;->hint:Ljava/lang/String;", "Laet;->b:Ljava/lang/String;"),
    ("Lcom/girlkun/managers/inputs/nativeinput/NativeTextFieldConfig;->passwordMode:Z", "Laet;->c:Z"),
    ("Lcom/girlkun/managers/inputs/nativeinput/NativeTextFieldConfig;->numericOnly:Z", "Laet;->d:Z"),
    ("Lcom/girlkun/managers/inputs/nativeinput/NativeTextFieldConfig;->multiline:Z", "Laet;->e:Z"),
    ("Lcom/girlkun/managers/inputs/nativeinput/NativeTextFieldConfig;->maxLength:I", "Laet;->f:I"),
    ("Lcom/girlkun/managers/inputs/nativeinput/INativeTextFieldProvider;", "Laer;"),
    ("Lcom/girlkun/managers/inputs/nativeinput/NativeTextFieldCallback;", "Laes;"),
    ("Lcom/girlkun/managers/inputs/nativeinput/NativeTextFieldConfig;", "Laet;"),
]

for r, _, fs in os.walk(s18_dst):
    for f in fs:
        if not f.endswith(".smali"):
            continue
        fp = os.path.join(r, f)
        txt = open(fp, encoding="utf-8").read()
        for old, new in replacements:
            txt = txt.replace(old, new)
        if f == "AndroidLauncher.smali":
            hook_target = "invoke-virtual {p0, v1, v0}, Lcom/girlkun/AndroidLauncher;->initialize(Lcom/badlogic/gdx/ApplicationListener;Lcom/badlogic/gdx/backends/android/AndroidApplicationConfiguration;)V"
            assert hook_target in txt, "AndroidLauncher initialize hook target not found!"
            txt = txt.replace(
                hook_target,
                hook_target + "\n\n    invoke-static {p0}, LAndroidFpsHelper;->install(Lcom/badlogic/gdx/backends/android/AndroidApplication;)V",
            )
        if f == "AndroidNativeTextFieldBar.smali":
            txt += """
.method public a()V
    .locals 0
    invoke-virtual {p0}, Lcom/girlkun/AndroidNativeTextFieldBar;->hide()V
    return-void
.end method

.method public a(Laet;Laes;)V
    .locals 0
    invoke-virtual {p0, p1, p2}, Lcom/girlkun/AndroidNativeTextFieldBar;->show(Laet;Laes;)V
    return-void
.end method
"""
        open(fp, "w", encoding="utf-8").write(txt)

asm_java = os.path.join(WORK, "AssembleLauncherDex.java")
open(asm_java, "w", encoding="utf-8").write("""
import brut.androlib.mod.SmaliMod;
import com.android.tools.smali.dexlib2.Opcodes;
import com.android.tools.smali.dexlib2.writer.builder.DexBuilder;
import com.android.tools.smali.dexlib2.writer.io.FileDataStore;
import java.io.File;

public class AssembleLauncherDex {
    public static void main(String[] args) throws Exception {
        File dir = new File(args[0]);
        File out = new File(args[1]);
        DexBuilder db = new DexBuilder(new Opcodes(26, -1));
        walk(dir, db);
        db.writeTo(new FileDataStore(out));
        System.out.println("Assembled launcher.dex: " + out.length() + " bytes");
    }
    static void walk(File d, DexBuilder db) throws Exception {
        File[] fs = d.listFiles();
        if (fs == null) return;
        for (File f : fs) {
            if (f.isDirectory()) walk(f, db);
            else if (f.getName().endsWith(".smali")) {
                if (!SmaliMod.assembleSmaliFile(f, db, 24)) {
                    throw new RuntimeException("Failed smali: " + f);
                }
            }
        }
    }
}
""")
subprocess.run([JAVAC_EXE, "--release", "11", "-cp", APKTOOL_JAR, "-d", WORK, asm_java], check=True)
launcher_dex = os.path.join(WORK, "launcher.dex")
subprocess.run([JAVA_EXE, "-cp", f"{WORK};{APKTOOL_JAR}", "AssembleLauncherDex", s18_dst, launcher_dex], check=True)

# 5. Build unsigned APK preserving exact compression modes for native .so & resources.arsc
unsigned_apk = os.path.join(WORK, "TLR_release_unsigned.apk")
with zipfile.ZipFile(BAK_APK, "r") as zin, zipfile.ZipFile(unsigned_apk, "w") as zout:
    for item in zin.infolist():
        fn = item.filename
        if fn.startswith("META-INF/") and (fn.endswith(".SF") or fn.endswith(".RSA") or fn.endswith(".DSA") or fn == "META-INF/MANIFEST.MF"):
            continue
        if fn.endswith(".dex") and fn != "classes.dex":
            continue
        raw = zin.read(fn)
        if fn == "resources.arsc":
            old_entry = b"\x11\x13" + "Tinh linh rồng 2d".encode("utf-8") + b"\x00"
            new_entry = b"\x0f\x13" + "Chiến Binh Rồng".encode("utf-8") + b"\x00"
            assert len(old_entry) == len(new_entry), "ResStringPool UTF-8 byte length mismatch!"
            if old_entry in raw:
                raw = raw.replace(old_entry, new_entry, 1)
        zi = zipfile.ZipInfo(filename=fn, date_time=item.date_time)
        zi.compress_type = item.compress_type
        zi.external_attr = item.external_attr
        zout.writestr(zi, raw)

    next_idx = 2
    for gf in game_dex_files:
        raw = open(os.path.join(dex_game_dir, gf), "rb").read()
        zi = zipfile.ZipInfo(filename=f"classes{next_idx}.dex")
        zi.compress_type = zipfile.ZIP_DEFLATED
        zout.writestr(zi, raw)
        next_idx += 1

    for extra_dex in (r_classes_dex, launcher_dex):
        raw = open(extra_dex, "rb").read()
        zi = zipfile.ZipInfo(filename=f"classes{next_idx}.dex")
        zi.compress_type = zipfile.ZIP_DEFLATED
        zout.writestr(zi, raw)
        next_idx += 1

    # Mặc định build chuẩn APK gốc siêu gọn (~17 MB): chỉ nhúng 5 bảng định nghĩa cơ bản,
    # để lần đầu mở APK tự tải gói tài nguyên từ Server (:7551/android-res/*) giống hệt APK gốc!
    # (Nếu truyền --full thì mới nhúng toàn bộ Assets_Game + resources-version offline).
    version_map_pairs = [
        ("version_item", "assets/version-item"),
        ("version_map", "assets/version-map"),
        ("version_skill", "assets/version-skill"),
        ("version_character", "assets/version-character-data"),
        ("version_mob", "assets/version-mob-data"),
    ]
    if BUNDLE_FULL_OFFLINE:
        version_map_pairs.insert(0, ("version_resources", "assets/resources-version"))

    for src_name, dst_entry in version_map_pairs:
        vp = os.path.join(SERVER_VER_DIR, src_name)
        if os.path.exists(vp):
            zi = zipfile.ZipInfo(filename=dst_entry)
            zi.compress_type = zipfile.ZIP_DEFLATED
            zout.writestr(zi, open(vp, "rb").read())

    bundled_res = 0
    NO_COMPRESS_EXT = (".png", ".jpg", ".jpeg", ".mp3", ".ogg", ".wav", ".mp4")
    nro_ui_dir = os.path.join(ASSETS_GAME_DIR, "07_Giao_Dien_He_Thong", "04_Giao_Dien_NRO")
    bundled_entries = set()
    if os.path.isdir(nro_ui_dir):
        for fn in sorted(os.listdir(nro_ui_dir)):
            if fn.lower().endswith(".png") and fn[:-4].isdigit():
                arc_name = f"assets/resources/icon/{fn}"
                zout.write(os.path.join(nro_ui_dir, fn), arcname=arc_name, compress_type=zipfile.ZIP_STORED)
                bundled_entries.add(arc_name)
                bundled_res += 1
        nro_x4_dir = os.path.join(nro_ui_dir, "nro_x4")
        if os.path.isdir(nro_x4_dir):
            for dp, _, fns in os.walk(nro_x4_dir):
                for fn in sorted(fns):
                    full_p = os.path.join(dp, fn)
                    rel = os.path.relpath(full_p, nro_x4_dir).replace("\\", "/")
                    arc_name = f"assets/nro_x4/{rel}"
                    if arc_name in bundled_entries:
                        continue
                    ctype = zipfile.ZIP_STORED if fn.lower().endswith(NO_COMPRESS_EXT + (".ttf",)) else zipfile.ZIP_DEFLATED
                    zout.write(full_p, arcname=arc_name, compress_type=ctype)
                    bundled_entries.add(arc_name)
                    bundled_res += 1
    if BUNDLE_FULL_OFFLINE:
        for r, _, fs in os.walk(ASSETS_GAME_DIR):
            for f in sorted(fs):
                low = f.lower()
                if f.startswith(".") or low.endswith((".json", ".txt", ".md", ".tmp", ".bak")):
                    continue
                full_p = os.path.join(r, f)
                rel = os.path.relpath(full_p, ASSETS_GAME_DIR).replace("\\", "/")
                if rel.startswith("07_Giao_Dien_He_Thong/01_Khung_Giao_Dien_MainImg/"):
                    vrel = "images/" + rel[len("07_Giao_Dien_He_Thong/01_Khung_Giao_Dien_MainImg/"):]
                elif rel.startswith("08_Am_Thanh_Va_Hat/01_Hieu_Ung_Hat_Particles/"):
                    vrel = "particles/" + rel[len("08_Am_Thanh_Va_Hat/01_Hieu_Ung_Hat_Particles/"):]
                elif rel.startswith("08_Am_Thanh_Va_Hat/02_Am_Thanh_Hieu_Ung_SFX/"):
                    vrel = "sounds/" + rel[len("08_Am_Thanh_Va_Hat/02_Am_Thanh_Hieu_Ung_SFX/"):]
                elif rel.startswith("08_Am_Thanh_Va_Hat/03_Nhac_Nen_BGM/"):
                    vrel = "musics/" + rel[len("08_Am_Thanh_Va_Hat/03_Nhac_Nen_BGM/"):]
                elif rel.startswith("06_Ban_Do_Map/") and low.endswith(".png"):
                    vrel = "map/backgrounds/" + f
                elif low.endswith(".png") and f[:-4].isdigit():
                    vrel = "icon/" + f
                else:
                    continue
                arc_name = f"assets/resources/{vrel}"
                if arc_name in bundled_entries:
                    continue
                ctype = zipfile.ZIP_STORED if low.endswith(NO_COMPRESS_EXT) else zipfile.ZIP_DEFLATED
                zout.write(full_p, arcname=arc_name, compress_type=ctype)
                bundled_entries.add(arc_name)
                bundled_res += 1

mode_str = "FULL-OFFLINE" if BUNDLE_FULL_OFFLINE else "ORIGINAL-SLIM"
print(f"Packaged {mode_str} unsigned APK ({os.path.getsize(unsigned_apk)} bytes, {bundled_res} extra bundled resources) with classes.dex..classes{next_idx-1}.dex")

# 6. Zipalign + V1/V2/V3 Release Sign using dedicated tlr_release.jks
signed_dir = os.path.join(WORK, "signed")
os.makedirs(signed_dir, exist_ok=True)
subprocess.run([
    JAVA_EXE, "-Xmx2g", "-jar", SIGNER_JAR,
    "-a", unsigned_apk,
    "-o", signed_dir,
    "--ks", RELEASE_KS,
    "--ksAlias", "tlr_key",
    "--ksPass", "tlr2026pass",
    "--ksKeyPass", "tlr2026pass",
], check=True)

signed_candidates = [os.path.join(signed_dir, f) for f in os.listdir(signed_dir) if f.endswith(".apk")]
assert len(signed_candidates) == 1, f"Expected 1 signed APK, got {signed_candidates}"
shutil.copy2(signed_candidates[0], OUT_APK)
if os.path.exists(LEGACY_APK):
    try:
        os.remove(LEGACY_APK)
    except OSError:
        pass
shutil.rmtree(WORK, ignore_errors=True)
apk_mb = os.path.getsize(OUT_APK) / (1024 * 1024)
print(f"APK_BUILD_SUCCESS ({VERSION_TAG} - {mode_str}): {OUT_APK} ({apk_mb:.2f} MB)")
