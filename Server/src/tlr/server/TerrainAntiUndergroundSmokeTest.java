package tlr.server;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/**
 * Smoke test Chống Lọt Lòng Đất 2 tầng (71 map) & Auto thoát kẹt 3s / 2.5s / 8s (<= 240 dòng).
 */
public final class TerrainAntiUndergroundSmokeTest {
    private static int checks = 0;

    private TerrainAntiUndergroundSmokeTest() {}

    private static void check(boolean cond, String msg) {
        if (!cond) {
            throw new IllegalStateException("TERRAIN_UNDERGROUND_SMOKE_FAIL: " + msg);
        }
        checks++;
    }

    public static int runAll(Path rootDir) throws Exception {
        checks = 0;
        if (DataMain.MAPS.isEmpty()) {
            Path serverDir = rootDir.resolve("Server");
            DataMain.loadAll(
                serverDir.resolve("data").resolve("versions"),
                serverDir.resolve("data").resolve("studio-overrides.json")
            );
        }
        verifyAll71MapsTeleportClamp();
        verifyMap1AndMap68StackedFloors();
        verifyMap17KarinTowerAndMap28Kame();
        verifyRescueBroadcastThrottle();
        verifyNonFiniteAndRateLimits();
        verifyClientAndServerSourceInvariants(rootDir);
        return checks;
    }

    private static void verifyNonFiniteAndRateLimits() {
        float[] outXY = new float[2];
        DataMain.MapDef map1 = DataMain.MAPS.get(1);
        check(map1 != null, "Thiếu Map #1 cho test NaN/Inf");
        check(!TerrainAntiUndergroundGuard.sanitizePlayerPosition(map1, Float.NaN, 300.0f, outXY),
            "sanitizePlayerPosition(NaN) phải trả false không crash");
        check(!TerrainAntiUndergroundGuard.sanitizePlayerPosition(map1, 500.0f, Float.POSITIVE_INFINITY, outXY),
            "sanitizePlayerPosition(+Inf) phải trả false không crash");
        check(!TerrainAntiUndergroundGuard.sanitizePlayerPosition(map1, Float.NEGATIVE_INFINITY, Float.NaN, outXY),
            "sanitizePlayerPosition(-Inf/NaN) phải trả false không crash");
        TerrainAntiUndergroundGuard.sanitizeTeleportPosition(map1, Float.NaN, Float.POSITIVE_INFINITY, outXY);
        check(Float.isFinite(outXY[0]) && Float.isFinite(outXY[1]),
            "sanitizeTeleportPosition(NaN/Inf) phải trả tọa độ hữu hạn an toàn");

        check(ServerRateLimiter.cooldownMsFor(56) == 500L,
            "ServerRateLimiter.cooldownMsFor(56) phải là 500L");
        int c56 = 776655;
        try {
            long t = 2_000_000L;
            check(ServerRateLimiter.checkPacket(c56, (byte) 56, (byte) 2, 9, t) == ServerRateLimiter.PacketDecision.ALLOW,
                "cmd=56 lần đầu phải ALLOW");
            check(ServerRateLimiter.checkPacket(c56, (byte) 56, (byte) 2, 9, t + 100L) == ServerRateLimiter.PacketDecision.DROP,
                "cmd=56 trong 500ms phải DROP");
            check(ServerRateLimiter.checkPacket(c56, (byte) 56, (byte) 2, 9, t + 501L) == ServerRateLimiter.PacketDecision.ALLOW,
                "cmd=56 sau >500ms phải ALLOW");
        } finally {
            ServerRateLimiter.onConnectionClosed(c56);
        }
    }

    private static void verifyAll71MapsTeleportClamp() {
        float[] outXY = new float[2];
        float[] fracs = new float[]{0.25f, 0.50f, 0.75f};
        for (int mapId = 1; mapId <= 71; mapId++) {
            DataMain.MapDef md = DataMain.MAPS.get(mapId);
            check(md != null, "Thiếu Map #" + mapId);
            for (float f : fracs) {
                float tx = md.pixelW * f;
                TerrainAntiUndergroundGuard.sanitizeTeleportPosition(md, tx, 20.0f, outXY);
                check(Float.isFinite(outXY[0]) && Float.isFinite(outXY[1]),
                    "Map #" + mapId + " trả NaN/Inf tại x=" + tx);
                check(outXY[0] >= 0.0f && outXY[1] >= TerrainAntiUndergroundGuard.PLAYER_HALF_H_PX,
                    "Map #" + mapId + " safeY quá thấp: " + outXY[1]);
                float floorTop = TerrainAntiUndergroundGuard.findBottomFloorTopPx(md, outXY[0]);
                if (floorTop > 0.0f) {
                    check(outXY[1] >= floorTop + TerrainAntiUndergroundGuard.PLAYER_HALF_H_PX,
                        "Map #" + mapId + " safeY=" + outXY[1] + " dưới floorTop=" + floorTop);
                }
            }
        }
    }

    private static void verifyMap1AndMap68StackedFloors() {
        float[] outXY = new float[2];
        DataMain.MapDef map1 = DataMain.MAPS.get(1);
        check(map1 != null, "Thiếu Map #1 Núi Moori");
        float floor1 = TerrainAntiUndergroundGuard.findBottomFloorTopPx(map1, 700.0f);
        check(floor1 >= 507.0f, "Map #1 ở x=700 phải thấy nền >=508, thực tế=" + floor1);
        boolean rescued1 = TerrainAntiUndergroundGuard.sanitizePlayerPosition(map1, 700.0f, 150.0f, outXY);
        check(rescued1 && outXY[1] >= 508.0f + TerrainAntiUndergroundGuard.PLAYER_HALF_H_PX,
            "Map #1 py=150 phải cứu lên >=576, thực tế rescued=" + rescued1 + " y=" + outXY[1]);
        boolean ok1 = TerrainAntiUndergroundGuard.sanitizePlayerPosition(
            map1, 700.0f, 508.0f + TerrainAntiUndergroundGuard.PLAYER_HALF_H_PX, outXY);
        check(!ok1, "Map #1 đứng chuẩn trên mặt đất không được rubber-band");

        DataMain.MapDef map68 = DataMain.MAPS.get(68);
        check(map68 != null, "Thiếu Map #68 Tầng 1");
        float floor68 = TerrainAntiUndergroundGuard.findBottomFloorTopPx(map68, 3800.0f);
        check(floor68 >= 560.0f, "Map #68 x=3800 phải lan truyền thùng xếp chồng >=561, thực tế=" + floor68);
        boolean rescued68 = TerrainAntiUndergroundGuard.sanitizePlayerPosition(map68, 3800.0f, 400.0f, outXY);
        check(rescued68 && outXY[1] >= 561.0f + TerrainAntiUndergroundGuard.PLAYER_HALF_H_PX,
            "Map #68 py=400 phải đẩy lên >=629, thực tế rescued=" + rescued68 + " y=" + outXY[1]);
    }

    private static void verifyMap17KarinTowerAndMap28Kame() {
        float[] outXY = new float[2];
        DataMain.MapDef map17 = DataMain.MAPS.get(17);
        check(map17 != null, "Thiếu Map #17 Tháp Karin");
        boolean insidePlat = TerrainAntiUndergroundGuard.sanitizePlayerPosition(map17, 1280.0f, 510.0f, outXY);
        check(insidePlat && outXY[1] >= 569.0f + TerrainAntiUndergroundGuard.PLAYER_HALF_H_PX,
            "Map #17 trong sàn (1280,510) phải đẩy lên >=637, thực tế=" + outXY[1]);

        boolean voidFall = TerrainAntiUndergroundGuard.sanitizePlayerPosition(map17, 200.0f, 15.0f, outXY);
        check(voidFall && outXY[0] >= 614.0f && outXY[0] <= 1946.0f
                && outXY[1] >= 569.0f + TerrainAntiUndergroundGuard.PLAYER_HALF_H_PX,
            "Map #17 rơi vực (200,15) phải cứu lên sàn Karin, thực tế=(" + outXY[0] + "," + outXY[1] + ")");

        boolean flyingHigh = TerrainAntiUndergroundGuard.sanitizePlayerPosition(map17, 1280.0f, 800.0f, outXY);
        check(!flyingHigh, "Map #17 bay hợp lệ ở y=800 không được kéo xuống");

        DataMain.MapDef map28 = DataMain.MAPS.get(28);
        check(map28 != null, "Thiếu Map #28 Đảo Kame");
        TerrainAntiUndergroundGuard.sanitizeTeleportPosition(map28, 700.0f, 50.0f, outXY);
        check(outXY[1] >= 360.0f + TerrainAntiUndergroundGuard.PLAYER_HALF_H_PX,
            "Map #28 teleport ty=50 phải ép >=428, thực tế=" + outXY[1]);
    }

    private static void verifyRescueBroadcastThrottle() {
        int pid = 998877;
        try {
            long t0 = 1_000_000L;
            check(TerrainAntiUndergroundGuard.allowRescueBroadcast(pid, t0), "Lần cứu đầu tiên phải allow");
            check(!TerrainAntiUndergroundGuard.allowRescueBroadcast(pid, t0 + 100L), "Trong 250ms phải throttle");
            check(TerrainAntiUndergroundGuard.allowRescueBroadcast(pid, t0 + 260L), "Sau >=250ms phải mở lại");
        } finally {
            TerrainAntiUndergroundGuard.onPlayerRemoved(pid);
        }
    }

    private static void verifyClientAndServerSourceInvariants(Path rootDir) throws Exception {
        Path guardPath = rootDir.resolve("Client/patch_src/TerrainFloorGuard.java");
        Path abxPath = rootDir.resolve("Client/patch_src/abx.java");
        Path abjPath = rootDir.resolve("Client/patch_src/abj.java");
        Path ykPath = rootDir.resolve("Client/patch_src/yk.java");
        Path mainPath = rootDir.resolve("Server/src/tlr/server/TlrServerMain.java");

        List<String> guardLines = Files.readAllLines(guardPath, StandardCharsets.UTF_8);
        check(guardLines.size() <= 400, "TerrainFloorGuard.java vượt 400 dòng: " + guardLines.size());

        String abxSrc = Files.readString(abxPath, StandardCharsets.UTF_8);
        int guardStart = abxSrc.indexOf("private boolean guardFloorAndMapLoad(");
        int enforceCall = abxSrc.indexOf("TerrainFloorGuard.enforceLocalPlayerAboveGround(pl, mapComp)", guardStart);
        int notFlyBranch = abxSrc.indexOf("if (!pl.x) {", guardStart);
        check(guardStart > 0 && enforceCall > guardStart && notFlyBranch > enforceCall,
            "abx.guardFloorAndMapLoad phải gọi enforceLocalPlayerAboveGround TRƯỚC nhánh if (!pl.x)");
        check(!abxSrc.contains("avc.b(this.o, 5000)"), "abx.java vẫn còn avc.b(this.o, 5000) cho Auto");
        check(abxSrc.contains("3000L") && abxSrc.contains("2500L") && abxSrc.contains("8000L"),
            "abx.java thiếu ngưỡng kẹt 3000L / 2500L / 8000L");
        check(abxSrc.contains("TerrainFloorGuard.clampTeleportTarget"),
            "abx.java thiếu TerrainFloorGuard.clampTeleportTarget");
        check(abxSrc.contains("autoTeleportedAtMs") && abxSrc.contains("autoStuckTargetKind")
                && abxSrc.contains("reason != 5 && reason != 8") && abxSrc.contains("setGravityScale(0.0f)")
                && abxSrc.contains("curTarget.k == xq.j || curTarget.k == xq.a"),
            "abx.java thiếu sửa deadlock autoTeleportedAtMs / giữ bay / lọc kind");

        String abjSrc = Files.readString(abjPath, StandardCharsets.UTF_8);
        check(abjSrc.contains("markTargetUnreachable") && abjSrc.contains("isTargetSkipped(xq")
                && abjSrc.contains("skipKey(xq") && abjSrc.contains("SKIP_TARGET_AT")
                && abjSrc.contains("clearSkippedTargets") && abjSrc.contains("TerrainFloorGuard.clampTeleportTarget"),
            "abj.java thiếu skipKey theo xq hoặc helper bỏ qua mục tiêu kẹt");

        String ykSrc = Files.readString(ykPath, StandardCharsets.UTF_8);
        check(ykSrc.contains("TerrainFloorGuard.getBottomFloorTopM"),
            "yk.java phải dùng TerrainFloorGuard.getBottomFloorTopM trong navigateToCombatTarget");

        String mainSrc = Files.readString(mainPath, StandardCharsets.UTF_8);
        check(mainSrc.contains("TerrainAntiUndergroundGuard.sanitizePlayerPosition")
                && mainSrc.contains("TerrainAntiUndergroundGuard.sanitizeTeleportPosition")
                && mainSrc.contains("TerrainAntiUndergroundGuard.onPlayerRemoved")
                && mainSrc.contains("p.countItemInBag(241)") && mainSrc.contains("p.isCrowdControlled"),
            "TlrServerMain.java thiếu hook TerrainAntiUndergroundGuard hoặc bảo vệ cmd=56");
    }
}
