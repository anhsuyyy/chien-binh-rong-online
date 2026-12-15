package tlr.server;

import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.io.File;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Kiểm thử khóa hồi quy cho bản vá tụt FPS, giật khung hình, đốt CPU Server và nóng máy.
 */
public final class FpsThermalPerfSmokeTest {
    private FpsThermalPerfSmokeTest() {}

    private static void check(boolean cond, String msg) {
        if (!cond) {
            throw new IllegalStateException("FPS_PERF_SMOKE_FAIL: " + msg);
        }
    }

    public static int verifyAll(Path rootDir) throws Exception {
        int checks = 0;
        Path cli = rootDir.resolve("Client").resolve("patch_src");
        Path srv = rootDir.resolve("Server").resolve("src").resolve("tlr").resolve("server");

        String launcherSrc = Files.readString(cli.resolve("com").resolve("girlkun").resolve("DesktopLauncher.java"), StandardCharsets.UTF_8);
        check(launcherSrc.contains("setIdleFPS(15)") && !launcherSrc.contains("setIdleFPS(60)"), "DesktopLauncher phải đặt IdleFPS=15");
        check(launcherSrc.contains("setBackBufferConfig(8, 8, 8, 8, 16, 1, 0)") && !launcherSrc.contains(", 13);"), "DesktopLauncher phải tắt MSAA (samples=0)");
        checks += 2;

        String ajySrc = Files.readString(cli.resolve("ajy.java"), StandardCharsets.UTF_8);
        check(ajySrc.contains("0.033333335f") && !ajySrc.contains("0.013333334f"), "ajy.java phải nâng trần dt lên 0.033333335f");
        check(ajySrc.contains("computeAndroidWorldUnitsPerPixel")
            && ajySrc.contains("PC_REF_WORLD_W = 1280.0f")
            && ajySrc.contains("PC_REF_WORLD_H = 720.0f")
            && ajySrc.contains("ANDROID_MIN_WORLD_H = 560.0f")
            && ajySrc.contains("Application.ApplicationType.Android"),
            "ajy.java phải chuẩn hóa tỉ lệ zoom camera Android khớp khung PC 1280x720 (sàn cao 560px)");
        checks += 2;

        String patchPy = Files.readString(rootDir.resolve("scripts").resolve("patch_ady_v2.py"), StandardCharsets.UTF_8);
        check(patchPy.contains("0.033333335") && patchPy.contains("avc") && patchPy.contains("0xB8"),
            "patch_ady_v2.py thiếu logic vá ajx.aa() và dt cap ajx.a(float)");
        checks++;

        String auySrc = Files.readString(cli.resolve("auy.java"), StandardCharsets.UTF_8);
        check(auySrc.contains("putIndexed(") && auySrc.contains("40960") && auySrc.contains("toLowerCase(Locale.ROOT)")
            && !auySrc.contains("putIfAbsent(") && !auySrc.contains("registerDynamicFile(") && !auySrc.contains("invalidateIndex("),
            "auy.java thiếu putIndexed / HashMap(40960) / lowercase index hoặc còn sót dead code / putIfAbsent");
        int resIdx = auySrc.indexOf("public static File resolveAssetsGameFile");
        int resEnd = auySrc.indexOf("private static FileHandle resolveLocalHandle", resIdx);
        check(resIdx > 0 && resEnd > resIdx && !auySrc.substring(resIdx, resEnd).contains("ensureAssetsGameIndexed(true)"),
            "auy.resolveAssetsGameFile tuyệt đối không được gọi ensureAssetsGameIndexed(true) khi cache miss");
        checks += 2;

        String aehSrc = Files.readString(cli.resolve("aeh.java"), StandardCharsets.UTF_8);
        check(aehSrc.contains("1.32f") && aehSrc.contains("1.42f"),
            "aeh.java phải kẹp giãn dòng chuẩn [1.32f, 1.42f]");
        String palSrc = Files.readString(cli.resolve("UiPalette.java"), StandardCharsets.UTF_8);
        check(palSrc.contains("DESC_SCALE_TAG = \"\"") && !palSrc.contains("\"[%90]\"")
            && palSrc.contains("TAG_QUAL_RARE = \"[#FFE040]\"") && palSrc.contains("TAG_QUAL_MYTHIC = \"[#FF5555]\"")
            && palSrc.contains("#FFE040") && palSrc.contains("#7CFF5B") && palSrc.contains("#7AE8FF") && palSrc.contains("#FF6B5B"),
            "UiPalette.java phải giữ 6 nhóm màu chuẩn, 3 bậc phẩm chất Trắng/Vàng/Đỏ và cấm \"[%90]\"");
        String tipSrc = Files.readString(cli.resolve("ExtendedEquipTooltipHelper.java"), StandardCharsets.UTF_8);
        check(tipSrc.contains("highlightDescStatNumbers(") && tipSrc.contains("UiPalette.TAG_GOLD"),
            "ExtendedEquipTooltipHelper phải tô vàng số chỉ số trong mô tả vật phẩm");
        String bossEngSrc = Files.readString(cli.resolve("BossEngine.java"), StandardCharsets.UTF_8);
        check(bossEngSrc.contains("applyClientDamageHp(") && bossEngSrc.contains("onMobStatsSynced(")
            && patchPy.contains("patch_abh()") && patchPy.contains("abh.class") && patchPy.contains("onMobStatsSynced"),
            "BossEngine + patch_ady_v2.py phải vá abh.a và aat.a(BBJJ)V chống mất focus Boss và kẹt quái chết ngoài màn hình");
        String addSrc = Files.readString(cli.resolve("add.java"), StandardCharsets.UTF_8);
        check(addSrc.contains("dispatchFrameCallbacks()") && addSrc.indexOf("dispatchFrameCallbacks()") < addSrc.indexOf("public G e()"),
            "add.java phải kích hoạt callback animation trong a(float) kể cả khi thực thể ngoài vùng nhìn thấy");
        String abmSrc = Files.readString(cli.resolve("abm.java"), StandardCharsets.UTF_8);
        check(abmSrc.contains("hit.a.f_()"),
            "abm.java phải chặn gắn tia trúng đòn zr cho mục tiêu ngoài màn hình");
        for (int sid = 117; sid <= 151; sid++) {
            DataMain.ItemTemplateDef st = DataMain.ITEMS.get(sid);
            check(st != null && st.desc != null && st.desc.contains("Bà Hạt Mít") && st.desc.contains("+ "),
                "Đá Ngũ Sắc #" + sid + " phải có mô tả công dụng (Bà Hạt Mít) và dòng chỉ số");
        }
        for (int sid = 103; sid <= 109; sid++) {
            DataMain.ItemTemplateDef sl = DataMain.ITEMS.get(sid);
            check(sl != null && sl.desc != null && sl.desc.contains("Quốc Vương Namek") && sl.desc.contains("+ 5%"),
                "Linh Hồn Rồng #" + sid + " phải có mô tả Quốc Vương Namek và dòng + 5%");
        }
        String aljSrc = Files.readString(cli.resolve("alj.java"), StandardCharsets.UTF_8);
        String allSrc = Files.readString(cli.resolve("all.java"), StandardCharsets.UTF_8);
        check(aljSrc.contains("Align.center") && !aljSrc.contains("setAlignment(2)")
            && allSrc.contains("Align.center") && !allSrc.contains("padBottom(25.0f)"),
            "alj.java và all.java bắt buộc dùng Align.center và bỏ padBottom(25.0f)");
        String anrSrc = Files.readString(cli.resolve("anr.java"), StandardCharsets.UTF_8);
        check(anrSrc.contains("buildSdfGlossGradientRegion("),
            "anr.java phải dùng nền cam bóng buildSdfGlossGradientRegion đồng bộ HUD nhân vật");
        checks += 8;

        String friendCardsSrc = Files.readString(cli.resolve("SocialFriendRowCards.java"), StandardCharsets.UTF_8);
        check(friendCardsSrc.contains("ui/ingame/Frame_Avatar") && !friendCardsSrc.contains("ui/ingame/frame_avatar"),
            "SocialFriendRowCards phải dùng đúng tên hoa thường ui/ingame/Frame_Avatar");
        checks++;

        String acxSrc = Files.readString(cli.resolve("acx.java"), StandardCharsets.UTF_8);
        check(acxSrc.contains("MISSING_COOLDOWN_MS") && acxSrc.contains("missingCooldownUntilMs")
            && acxSrc.contains("applyLiveHotReloadOnGlThread") && acxSrc.contains("reloadAfterUnzip"),
            "acx.java thiếu cơ chế negative miss cooldown hoặc reset khi hot-reload");
        checks++;

        String tabSrc = Files.readString(cli.resolve("CharacterFunctionTab.java"), StandardCharsets.UTF_8);
        check(tabSrc.contains("cachedSub") && tabSrc.contains("cachedSubColor") && tabSrc.contains("cachedWidth"),
            "CharacterFunctionTab.FunctionCard thiếu cache GlyphLayout");
        String anfSrc = Files.readString(cli.resolve("anf.java"), StandardCharsets.UTF_8);
        int anfUpdIdx = anfSrc.indexOf("public void a(float dt)");
        int anfUpdEnd = anfSrc.indexOf("public void a()", anfUpdIdx);
        check(anfSrc.contains("tmpTouchpadVec") && countOcc(anfSrc, "new com.badlogic.gdx.math.Vector2(") == 1
            && anfUpdIdx > 0 && anfUpdEnd > anfUpdIdx
            && !anfSrc.substring(anfUpdIdx, anfUpdEnd).contains("Vector2("),
            "anf.java phải tái sử dụng đúng 1 field tmpTouchpadVec, không cấp phát trong a(float)");
        String aaySrc = Files.readString(cli.resolve("aay.java"), StandardCharsets.UTF_8);
        check(aaySrc.contains("solidHitCallback") && countOcc(aaySrc, "new RayCastCallback()") == 1,
            "aay.java phải tái sử dụng đúng 1 field RayCastCallback");
        String abxSrc = Files.readString(cli.resolve("abx.java"), StandardCharsets.UTF_8);
        check(abxSrc.contains("cbOneWay") && abxSrc.contains("tmpTarget") && abxSrc.contains("tmpNext")
            && countOcc(abxSrc, "new RayCastCallback()") == 9,
            "abx.java phải tái sử dụng đúng 9 field RayCastCallback tĩnh, không cấp phát mỗi frame");
        String wcaSrc = Files.readString(cli.resolve("WorldChatCardActor.java"), StandardCharsets.UTF_8);
        check(wcaSrc.contains("batch.flush()") && wcaSrc.contains("clipBegin(") && wcaSrc.contains("clipEnd()"),
            "WorldChatCardActor phải giữ nguyên batch.flush() quanh clipBegin/clipEnd");
        checks += 5;

        String syncSrc = Files.readString(srv.resolve("ResourceSyncService.java"), StandardCharsets.UTF_8);
        check(syncSrc.contains("WatchService") && syncSrc.contains("TLR-ResourceWatcher")
            && syncSrc.contains("WATCH_LOCK") && syncSrc.contains("visitFileFailed")
            && syncSrc.contains("watchService == ws") && !syncSrc.contains("public static synchronized void init")
            && !syncSrc.contains("public static synchronized void shutdown")
            && syncSrc.contains("ENTRY_CREATE") && !syncSrc.contains("scheduleWithFixedDelay"),
            "ResourceSyncService phải dùng WatchService + WATCH_LOCK tách rời + visitFileFailed + guard watchService == ws");
        checks++;

        Path gameJar = rootDir.resolve("Client").resolve("game.jar");
        if (Files.isRegularFile(gameJar)) {
            checks += verifyBuiltClientJar(rootDir, gameJar);
        } else {
            checks += verifyAndroidCameraZoom(FpsThermalPerfSmokeTest.class.getClassLoader());
        }
        checks += verifyResourceWatchServiceRuntime();
        return checks;
    }

    private static int verifyBuiltClientJar(Path rootDir, Path gameJar) throws Exception {
        byte[] ajxBytes;
        byte[] aatBytes;
        try (ZipFile zf = new ZipFile(gameJar.toFile())) {
            ZipEntry e = zf.getEntry("ajx.class");
            check(e != null, "Client/game.jar thiếu ajx.class");
            ajxBytes = zf.getInputStream(e).readAllBytes();
            ZipEntry eMob = zf.getEntry("aat.class");
            check(eMob != null, "Client/game.jar thiếu aat.class");
            aatBytes = zf.getInputStream(eMob).readAllBytes();
        }
        verifyAjxBytecode(ajxBytes);
        check(new String(aatBytes, StandardCharsets.ISO_8859_1).contains("onMobStatsSynced"),
            "aat.class trong Client/game.jar phải gắn hook BossEngine.onMobStatsSynced");

        String prevProp = System.getProperty("tlr.assetsGame");
        System.setProperty("tlr.assetsGame", rootDir.resolve("Assets_Game").toString());
        try (URLClassLoader cl = new URLClassLoader(new URL[]{gameJar.toUri().toURL()}, null)) {
            Class<?> auyCls = Class.forName("auy", true, cl);
            Method resolveM = auyCls.getMethod("resolveAssetsGameFile", String.class);
            File exactHit = (File) resolveM.invoke(null, "images/ui/ingame/Frame_Avatar.png");
            File lowerHit = (File) resolveM.invoke(null, "images/ui/ingame/frame_avatar.png");
            check(exactHit != null && exactHit.isFile(), "auy phải tìm thấy images/ui/ingame/Frame_Avatar.png");
            check(lowerHit != null && lowerHit.getCanonicalPath().equals(exactHit.getCanonicalPath()),
                "auy phải hỗ trợ tra cứu không phân biệt hoa thường cho frame_avatar.png");
            long t0 = System.nanoTime();
            File miss = (File) resolveM.invoke(null, "images/ui/ingame/not_exists_probe.png");
            double missMs = (System.nanoTime() - t0) / 1_000_000.0;
            check(miss == null && missMs < 5.0,
                "auy miss phải trả null và < 5 ms (thực tế: " + missMs + " ms)");
            verifyOffscreenAnimCallbacksRuntime(cl);
            verifyAndroidCameraZoom(cl);
        } finally {
            if (prevProp == null) System.clearProperty("tlr.assetsGame");
            else System.setProperty("tlr.assetsGame", prevProp);
        }
        return 8;
    }

    private static int verifyAndroidCameraZoom(ClassLoader cl) throws Exception {
        Method m = Class.forName("ajy", true, cl).getMethod("computeAndroidWorldUnitsPerPixel", int.class, int.class, float.class);
        checkNear((float) m.invoke(null, 1920, 1080, 100.0f), (720.0f / 1080.0f) / 100.0f, "1920x1080 phải khớp 1280x720");
        checkNear((float) m.invoke(null, 2400, 1080, 100.0f), (1280.0f / 2400.0f) / 100.0f, "2400x1080 phải khớp 1280x576");
        checkNear((float) m.invoke(null, 2520, 1080, 100.0f), (560.0f / 1080.0f) / 100.0f, "2520x1080 phải kẹp sàn cao 560");
        checkNear((float) m.invoke(null, 2048, 1536, 100.0f), (720.0f / 1536.0f) / 100.0f, "2048x1536 phải giữ chiều cao 720");
        float fallback = 2.0f / 300.0f;
        checkNear((float) m.invoke(null, 0, 1080, 100.0f), fallback, "width=0 phải fallback");
        checkNear((float) m.invoke(null, 1920, -1, 100.0f), fallback, "height=-1 phải fallback");
        checkNear((float) m.invoke(null, -1, 0, -5.0f), fallback, "ppm<=0 & w/h<=0 phải fallback về ppm=100");
        return 1;
    }

    private static void checkNear(float actual, float expected, String msg) {
        check(Math.abs(actual - expected) < 1e-5f, msg + " (expected=" + expected + ", actual=" + actual + ")");
    }

    private static void verifyOffscreenAnimCallbacksRuntime(URLClassLoader cl) throws Exception {
        Class<?> arrCls = Class.forName("com.badlogic.gdx.utils.Array", true, cl);
        Class<?> addCls = Class.forName("add", true, cl);
        Class<?> acoCls = Class.forName("aco", true, cl);
        Object frames = arrCls.getConstructor().newInstance();
        Method addItem = arrCls.getMethod("add", Object.class);
        addItem.invoke(frames, "f0");
        addItem.invoke(frames, "f1");
        Object anim = addCls.getConstructor(int.class, arrCls).newInstance(10, frames);
        int[] fired = new int[]{0};
        Object cb = Proxy.newProxyInstance(cl, new Class<?>[]{acoCls}, (proxy, method, args) -> {
            if ("a".equals(method.getName())) fired[0]++;
            return null;
        });
        addCls.getMethod("a", acoCls).invoke(anim, cb);
        addCls.getMethod("a").invoke(anim);
        Method tick = addCls.getMethod("a", float.class);
        tick.invoke(anim, 0.05f);
        check(fired[0] == 0, "Frame 0 chưa được kích hoạt callback cuối clip");
        tick.invoke(anim, 0.08f);
        check(fired[0] == 1, "add.a(float) phải kích hoạt callback khi chạy ngoài màn hình (không gọi e())");
        addCls.getMethod("e").invoke(anim);
        check(fired[0] == 1, "add.e() khi render trên màn hình không được kích hoạt lặp callback");
    }

    private static void verifyAjxBytecode(byte[] raw) throws Exception {
        DataInputStream in = new DataInputStream(new ByteArrayInputStream(raw));
        check(in.readInt() == 0xCAFEBABE, "ajx.class sai magic");
        in.readUnsignedShort(); // minor
        in.readUnsignedShort(); // major
        int cpCnt = in.readUnsignedShort();
        int[] tags = new int[cpCnt];
        String[] utf8 = new String[cpCnt];
        int[] a1 = new int[cpCnt];
        int[] a2 = new int[cpCnt];
        boolean hasNewDt = false;
        boolean hasOldDt = false;
        for (int i = 1; i < cpCnt; i++) {
            int t = in.readUnsignedByte();
            tags[i] = t;
            if (t == 1) utf8[i] = in.readUTF();
            else if (t == 3) in.readInt();
            else if (t == 4) {
                int bits = in.readInt();
                if (bits == 0x3D088889) hasNewDt = true;
                if (bits == 0x3C5A740E) hasOldDt = true;
            } else if (t == 5 || t == 6) {
                in.readLong();
                i++;
            } else if (t == 7 || t == 8 || t == 16 || t == 19 || t == 20) a1[i] = in.readUnsignedShort();
            else if (t == 9 || t == 10 || t == 11 || t == 12 || t == 17 || t == 18) {
                a1[i] = in.readUnsignedShort();
                a2[i] = in.readUnsignedShort();
            } else if (t == 15) {
                in.readUnsignedByte();
                in.readUnsignedShort();
            } else throw new IllegalStateException("Unknown CP tag " + t);
        }
        check(hasNewDt && !hasOldDt, "ajx.class phải đổi float 0.013333334f -> 0.033333335f");

        int avcCMref = -1;
        for (int i = 1; i < cpCnt; i++) {
            if (tags[i] == 10 && "avc".equals(utf8[a1[a1[i]]])
                    && "c".equals(utf8[a1[a2[i]]]) && "()V".equals(utf8[a2[a2[i]]])) {
                avcCMref = i;
            }
        }
        in.readUnsignedShort(); in.readUnsignedShort(); in.readUnsignedShort(); // acc, this, super
        int ifCnt = in.readUnsignedShort();
        in.skipBytes(ifCnt * 2);
        int fCnt = in.readUnsignedShort();
        for (int i = 0; i < fCnt; i++) {
            in.skipBytes(6);
            int ac = in.readUnsignedShort();
            for (int j = 0; j < ac; j++) { in.readUnsignedShort(); in.skipBytes(in.readInt()); }
        }
        int mCnt = in.readUnsignedShort();
        boolean checkedAa = false, checkedA = false;
        for (int i = 0; i < mCnt; i++) {
            in.readUnsignedShort();
            String mName = utf8[in.readUnsignedShort()];
            String mDesc = utf8[in.readUnsignedShort()];
            int ac = in.readUnsignedShort();
            for (int j = 0; j < ac; j++) {
                String aName = utf8[in.readUnsignedShort()];
                int aLen = in.readInt();
                byte[] ab = in.readNBytes(aLen);
                if ("Code".equals(aName) && ("aa".equals(mName) && "()V".equals(mDesc) || "a".equals(mName) && "(F)V".equals(mDesc))) {
                    DataInputStream cin = new DataInputStream(new ByteArrayInputStream(ab));
                    cin.readUnsignedShort(); cin.readUnsignedShort();
                    int codeLen = cin.readInt();
                    byte[] code = cin.readNBytes(codeLen);
                    if ("aa".equals(mName)) {
                        if (avcCMref > 0) {
                            byte bHi = (byte) ((avcCMref >> 8) & 0xFF), bLo = (byte) (avcCMref & 0xFF);
                            for (int k = 0; k <= code.length - 3; k++) {
                                check(!(code[k] == (byte) 0xB8 && code[k + 1] == bHi && code[k + 2] == bLo),
                                    "ajx.aa() vẫn còn gọi invokestatic avc.c()!");
                            }
                        }
                        checkedAa = true;
                    } else {
                        boolean hasBox2d100 = false;
                        for (int k = 0; k <= code.length - 4; k++) {
                            if (code[k] == 0x10 && code[k + 1] == 0x64 && code[k + 2] == 0x10 && code[k + 3] == 0x64) {
                                hasBox2d100 = true;
                                break;
                            }
                        }
                        check(hasBox2d100, "ajx.a(float) phải giữ nguyên World.step(..., 100, 100)");
                        checkedA = true;
                    }
                }
            }
        }
        check(checkedAa && checkedA, "Thiếu kiểm chứng phương thức ajx.aa() hoặc ajx.a(float)");
    }

    private static int verifyResourceWatchServiceRuntime() throws Exception {
        Path tmpRoot = Files.createTempDirectory("tlr_watch_smoke_");
        Path srvDir = tmpRoot.resolve("server");
        Path resIcon = srvDir.resolve("resources").resolve("icon");
        Path verDir = srvDir.resolve("data").resolve("versions");
        Files.createDirectories(resIcon);
        Files.createDirectories(verDir);
        Files.write(verDir.resolve("version_item"), new byte[]{1, 2, 3, 4});

        CountDownLatch resLatch = new CountDownLatch(1);
        CountDownLatch verLatch = new CountDownLatch(1);
        try {
            ResourceSyncService.init(srvDir, verDir, h -> resLatch.countDown(), verLatch::countDown);
            boolean watcherAlive = false;
            for (Thread t : Thread.getAllStackTraces().keySet()) {
                if ("TLR-ResourceWatcher".equals(t.getName()) && t.isAlive()) {
                    watcherAlive = true;
                    break;
                }
            }
            check(watcherAlive, "Luồng TLR-ResourceWatcher phải chạy sau ResourceSyncService.init()");

            Files.write(resIcon.resolve("999001.png"), new byte[]{(byte) 0x89, 0x50, 0x4E, 0x47, 0, 0, 0, 1});
            Files.write(verDir.resolve("version_item"), new byte[]{1, 2, 3, 5, 6});
            check(resLatch.await(4, TimeUnit.SECONDS), "WatchService không phát hiện file mới trong resources/icon");
            check(verLatch.await(4, TimeUnit.SECONDS), "WatchService không phát hiện sửa đổi version_item");

            long reinitStart = System.nanoTime();
            ResourceSyncService.init(srvDir, verDir, h -> {}, () -> {});
            double reinitMs = (System.nanoTime() - reinitStart) / 1_000_000.0;
            check(reinitMs < 1000.0, "Re-init ResourceSyncService không được kẹt deadlock 1.5s (actual=" + reinitMs + " ms)");
        } finally {
            ResourceSyncService.shutdown();
            try (var walk = Files.walk(tmpRoot)) {
                walk.sorted(Comparator.reverseOrder()).map(Path::toFile).forEach(File::delete);
            }
        }
        return 3;
    }

    private static int countOcc(String src, String needle) {
        int count = 0, idx = 0;
        while ((idx = src.indexOf(needle, idx)) >= 0) {
            count++;
            idx += needle.length();
        }
        return count;
    }
}
