package tlr.server;

import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * Smoke test khóa hồi quy AI Quái chuẩn NRO & các bản vá Server (<= 400 dòng):
 *  - version_map v136+ (wanderRange=200 cho 120 mob thường, 0 cho 3 dummy, #6/#26 effectLayerId 1/2).
 *  - Tốc độ 100 px/s, Server stand-and-fight tại spawn (không chạy rượt đuổi), Client aaw.java run 8 FPS (Boss 15).
 *  - Vùng nguy hiểm (Tương Lai/Cold/Ma Giới/Doanh Trại) vs vùng thường 100% thụ động, trần 2 Elite/khu, 0 hồi HP OOC.
 *  - NPC Safe Zone >= 500px, Bùa #509 cho Đệ tử, Mafuba #15 không NPE, refreshZoneOnPlayerEnter, clampDropPosition & cap 120 drops.
 */
public final class MobAiNroParitySmokeTest {
    private static int checks = 0;

    private MobAiNroParitySmokeTest() {}

    private static void check(boolean cond, String msg) {
        if (!cond) throw new IllegalStateException("MOB_AI_NRO_SMOKE_FAIL: " + msg);
        checks++;
    }

    private static PlayerAccount mkPlayer(int pid, String name, int mapId, float x, float y) {
        PlayerAccount p = new PlayerAccount();
        p.username = "__smoke_mobai_" + pid + "__";
        p.initCharacter(name, 1);
        p.playerId = pid; p.mapId = mapId; p.zoneId = 4; p.level = 30; p.hasCharacter = true;
        p.recalcStats(true); p.maxHp = 100_000L; p.hp = 100_000L; p.defense = 0L; p.dodgePct = 0; p.reflectPct = 0;
        p.x = x; p.y = y;
        return p;
    }

    private static GameWorld.LiveMob mkMob(int mobId, int tplId, int lv, byte varId, float x, float y, long hp) {
        GameWorld.LiveMob m = new GameWorld.LiveMob();
        m.mobId = mobId; m.templateId = tplId; m.level = lv; m.variantId = varId;
        m.x = m.spawnX = m.lastSyncX = x; m.y = m.spawnY = m.lastSyncY = y;
        m.baseMaxHp = m.maxHp = m.hp = hp;
        return m;
    }

    public static int verifyAll(Path root) throws Exception {
        checks = 0;
        verifyVersionMapAndRegionRules(root);
        verifyEliteCapsAndSafeZone();
        verifyStandAndFightBehavior();
        verifyCharmPetMafubaDropAndContracts(root);
        checks += MobSpawnLayoutSmokeTest.verifyAll(root);
        return checks;
    }

    private static void verifyVersionMapAndRegionRules(Path root) throws Exception {
        byte[] rawMap = Files.readAllBytes(root.resolve("Server/data/versions/version_map"));
        try (DataInputStream in = new DataInputStream(new ByteArrayInputStream(rawMap))) {
            int ver = in.readInt();
            check(ver >= 136, "version_map phải >= 136 (hiện tại=" + ver + ")");
        }
        check(DataMain.MOBS.size() == 123, "Tổng mob template phải là 123");
        int normalCount = 0, dummyCount = 0;
        for (DataMain.MobTemplateDef tpl : DataMain.MOBS.values()) {
            if (tpl.id == 20 || tpl.id == 95 || tpl.id == 147) {
                check(tpl.wanderRange == 0, "Dummy/Snowman #" + tpl.id + " phải giữ wanderRange=0");
                dummyCount++;
            } else {
                check(tpl.wanderRange == 200, "Mob #" + tpl.id + " phải có wanderRange=200 (actual=" + tpl.wanderRange + ")");
                normalCount++;
            }
        }
        check(normalCount == 120 && dummyCount == 3, "Phải có đúng 120 mob thường và 3 dummy (normal=" + normalCount + ", dummy=" + dummyCount + ")");
        check(MobAiNroService.MOB_MOVE_SPEED_PX == 100.0f && MobAiNroService.MOB_PATROL_RANGE == 200.0f,
            "MobAiNroService phải dùng MOB_MOVE_SPEED_PX=100f và MOB_PATROL_RANGE=200f");
        GameWorld.LiveMob rangeMob = mkMob(799, 1, 5, (byte) 0, 500f, 300f, 1000L);
        check(CombatDamageEngine.getMobPatrolAllowanceX(rangeMob) == 200f, "CombatDamageEngine.getMobPatrolAllowanceX phải là 200f");

        for (int mid : new int[]{6, 26}) {
            DataMain.MobTemplateDef mt = DataMain.MOBS.get(mid);
            check(mt != null && mt.variants.size() >= 3 && mt.hasVariant(1) && mt.hasVariant(2), "Mob #" + mid + " phải đủ 3 variants");
            boolean okE1 = false, okE2 = false;
            for (DataMain.MobVariant v : mt.variants) {
                if (v.id == 1 && v.effectLayerId == 1) okE1 = true;
                if (v.id == 2 && v.effectLayerId == 2) okE2 = true;
            }
            check(okE1 && okE2, "Mob #" + mid + " phải có effectLayerId=1 (Tinh anh) & 2 (Thủ lĩnh)");
        }
        for (int m : new int[]{20, 44, 48, 52, 54, 56, 72, 75, 38, 70}) {
            check(MobAiNroService.isDangerAggressiveMap(m), "Map #" + m + " phải là vùng nguy hiểm chủ động");
        }
        for (int m : new int[]{7, 8, 2, 14, 24, 30, 41, 82}) {
            check(!MobAiNroService.isDangerAggressiveMap(m), "Map #" + m + " phải là vùng quái thường thụ động");
        }
        check(!MobAiNroService.canSpawnEliteInMap(38) && !MobAiNroService.canSpawnEliteInMap(111) && MobAiNroService.canSpawnEliteInMap(7),
            "Doanh Trại & Sao Đen cấm Tinh Anh/Thủ Lĩnh");
    }

    private static void verifyEliteCapsAndSafeZone() {
        GameWorld.ZoneInstance dtZone = GameWorld.getZone(38, 0);
        for (GameWorld.LiveMob m : dtZone.mobs) check(m.variantId == 0, "Doanh Trại #38 chỉ được spawn variantId=0");

        GameWorld.ZoneInstance z = GameWorld.getZone(7, 4);
        List<GameWorld.LiveMob> saved = new ArrayList<>(z.mobs);
        z.mobs.clear();
        try {
            GameWorld.LiveMob e1 = mkMob(801, 1, 20, (byte) 1, 1500f, 300f, 50_000L);
            GameWorld.LiveMob e2 = mkMob(802, 1, 20, (byte) 2, 1800f, 300f, 50_000L);
            GameWorld.LiveMob n3 = mkMob(803, 1, 20, (byte) 0, 2100f, 300f, 50_000L);
            z.mobs.add(e1); z.mobs.add(e2); z.mobs.add(n3);
            check(MobAiNroService.countActiveElites(z) == 2, "Phải đếm đúng 2 elite đang sống");
            for (int i = 0; i < 40; i++) check(MobAiNroService.rollRespawnVariant(z, n3) == 0, "Đã đủ 2 elite thì rollRespawnVariant phải ép về 0");
            WorldConfig.MobSpawnSpec spec = new WorldConfig.MobSpawnSpec();
            spec.mobTemplateId = 1; spec.level = 20; spec.variantId = 2;
            check(MobAiNroService.rollInitialVariant(z, spec) == 0, "Đã đủ 2 elite thì rollInitialVariant phải ép về 0");
        } finally { z.mobs.clear(); z.mobs.addAll(saved); }

        check(MobAiNroService.isInsideNpcSafeZone(8, 1399f) && !MobAiNroService.isInsideNpcSafeZone(8, 1400f),
            "Map #8 Safe Zone NPC #10 (900f) phải đúng 500px");
        float clamped = MobAiNroService.clampXOutsideNpcSafeZone(8, 1460f, 1350f);
        check(Math.abs(clamped - 1400f) < 0.01f, "clampXOutsideNpcSafeZone phải kẹp ở 1400f (actual=" + clamped + ")");

        GameWorld.ZoneInstance z8 = GameWorld.getZone(8, 4);
        List<GameWorld.LiveMob> saved8 = new ArrayList<>(z8.mobs);
        z8.mobs.clear();
        PlayerAccount safeP = mkPlayer(98101, "SafeZonePlayer", 8, 1320f, 300f);
        safeP.conn = new ClanSmokeTest.MockConn();
        PetManager.grantOrReplaceDisciple(safeP, false, false);
        safeP.pet.status = 1; safeP.pet.x = 1310f; safeP.pet.y = 300f; safeP.pet.hp = safeP.pet.maxHp;
        GameWorld.LiveMob elite = mkMob(804, 17, 10, (byte) 2, 1450f, 300f, 50_000L);
        z8.players.add(safeP); z8.mobs.add(elite);
        try {
            long hpBefore = safeP.hp, petHpBefore = safeP.pet.hp;
            for (int t = 0; t < 4; t++) MobAiNroService.tickZoneMobs(z8, System.currentTimeMillis() + t * 250L, t);
            check(elite.x >= 1400f && elite.chaseMode == 0 && safeP.hp == hpBefore && safeP.pet.hp == petHpBefore,
                "Tinh Anh/Thủ Lĩnh không được đánh người/đệ đứng trong Safe Zone NPC");
        } finally { z8.players.remove(safeP); z8.mobs.clear(); z8.mobs.addAll(saved8); }
    }

    private static void verifyStandAndFightBehavior() {
        // A. Passive normal mob on map #7: unprovoked does NOT hit; provoked stands at spawn and hits within patrol(200)+210px, skips outside
        GameWorld.ZoneInstance z7 = GameWorld.getZone(7, 4);
        List<GameWorld.LiveMob> saved7 = new ArrayList<>(z7.mobs);
        z7.mobs.clear();
        float mobY7 = DataMain.MAPS.get(7).findSurfaceBelow(2000f, 500f) + 45f;
        PlayerAccount p7 = mkPlayer(98102, "StandTester", 7, 2380f, mobY7);
        p7.conn = new ClanSmokeTest.MockConn();
        GameWorld.LiveMob passMob = mkMob(810, 1, 5, (byte) 0, 2000f, mobY7, 50_000L);
        z7.players.add(p7); z7.mobs.add(passMob);
        try {
            long t0 = System.currentTimeMillis();
            MobAiNroService.tickZoneMobs(z7, t0, 1L);
            check(passMob.chaseMode == 0 && passMob.x == 2000f && p7.hp == 100_000L,
                "Quái thường map #7 chưa bị đánh phải thụ động, không đánh người");

            passMob.aggroPlayerId = p7.playerId; passMob.aggroUntilMs = t0 + 20_000L;
            MobAiNroService.tickZoneMobs(z7, t0 + 250L, 2L);
            check(passMob.x == 2000f && passMob.y == mobY7 && passMob.chaseMode == 0 && p7.hp < 100_000L,
                "Quái bị đánh đứng yên tại spawn (không chạy đuổi) và đánh trúng trong 200+210px");

            long hpAfterHit = p7.hp;
            p7.x = 2430f; // > patrolSpan(200) + atkRange(210)
            MobAiNroService.tickZoneMobs(z7, t0 + 3000L, 3L);
            check(passMob.x == 2000f && passMob.chaseMode == 0 && p7.hp == hpAfterHit,
                "Ngoài tầm 200+210px quái giữ nguyên spawn và không đánh được người chơi");
        } finally { z7.players.remove(p7); z7.mobs.clear(); z7.mobs.addAll(saved7); }

        // B. Danger map (#44) & Elite (#7): stand-and-fight within 200+240px, 0 HP regen OOC, flying mob stays at spawn
        GameWorld.ZoneInstance z44 = GameWorld.getZone(44, 4);
        List<GameWorld.LiveMob> saved44 = new ArrayList<>(z44.mobs);
        z44.mobs.clear();
        float mobY44 = DataMain.MAPS.get(44).findSurfaceBelow(2000f, 500f) + 45f;
        PlayerAccount p44 = mkPlayer(98103, "FutureTester", 44, 2410f, mobY44);
        p44.conn = new ClanSmokeTest.MockConn();
        PetManager.grantOrReplaceDisciple(p44, false, false);
        p44.pet.status = 1; p44.pet.maxHp = 100_000L; p44.pet.hp = 100_000L; p44.pet.x = 1800f; p44.pet.y = 750f;
        GameWorld.LiveMob fMob = mkMob(811, 82, 48, (byte) 0, 2000f, mobY44, 100_000L);
        fMob.hp = 35_000L;
        GameWorld.LiveMob flyMob = mkMob(850, 71, 45, (byte) 0, 1800f, 550f, 50_000L);
        z44.players.add(p44); z44.mobs.add(fMob); z44.mobs.add(flyMob);
        try {
            long t0 = System.currentTimeMillis();
            MobAiNroService.tickZoneMobs(z44, t0, 10L);
            check(fMob.hp == 35_000L, "Quái không được tự hồi HP khi đang sống");
            check(fMob.x == 2000f && fMob.chaseMode == 0 && p44.hp < 100_000L,
                "Quái thường Vực U Linh (#44) đứng tại spawn và chủ động đánh trong 200+240px");
            check(flyMob.x == 1800f && flyMob.y == 550f && flyMob.chaseMode == 0 && p44.pet.hp < 100_000L,
                "Quái bay #71 đứng tại spawn đánh trúng Đệ tử trong tầm 240px mà không dịch chuyển");

            long hpOut = p44.hp, petOut = p44.pet.hp;
            p44.x = 2460f; p44.pet.y = 850f;
            MobAiNroService.tickZoneMobs(z44, t0 + 3000L, 11L);
            check(p44.hp == hpOut && p44.pet.hp == petOut && fMob.x == 2000f && flyMob.y == 550f,
                "Ngoài tầm 200+240px quái đất & quái bay không được đánh trúng hoặc chạy theo");
        } finally { z44.players.remove(p44); z44.mobs.clear(); z44.mobs.addAll(saved44); }
    }

    private static void verifyCharmPetMafubaDropAndContracts(Path root) throws Exception {
        // 1. Charm #509 + Mafuba #15 + Black Star elite ban
        GameWorld.ZoneInstance z8 = GameWorld.getZone(8, 4);
        List<GameWorld.LiveMob> saved8 = new ArrayList<>(z8.mobs);
        z8.mobs.clear();
        PlayerAccount master = mkPlayer(98104, "MajesticMaster", 8, 2200f, 300f);
        master.conn = new ClanSmokeTest.MockConn();
        PetManager.grantOrReplaceDisciple(master, false, false);
        master.pet.status = 1; master.pet.level = 10; master.pet.defense = 0L; master.pet.dodgePct = 0; master.pet.reflectPct = 0;
        master.pet.maxHp = 50_000L; master.pet.hp = 50_000L; master.pet.x = 2000f; master.pet.y = 300f;
        long now = System.currentTimeMillis();
        master.charmExpireMs.put(CharmShopManager.CHARM_MAJESTIC, now + 600_000L);
        GameWorld.LiveMob leader = mkMob(820, 17, 10, (byte) 2, 2000f, 300f, 50_000L);
        z8.players.add(master); z8.mobs.add(leader);
        try {
            MobAiNroService.tickZoneMobs(z8, now, 1L);
            check(50_000L - master.pet.hp == 120L, "Bùa Oai Hùng #509 phải hạ dame Thủ Lĩnh đánh Đệ tử về 120");
            ClanSmokeTest.MockConn mc = (ClanSmokeTest.MockConn) master.conn;
            mc.sent.clear();
            leader.mafubaUntilMs = now + 1000L; leader.mafubaCasterId = master.playerId; leader.mafubaTrueDmgPerSec = 500L;
            MobAiNroService.tickZoneMobs(z8, now + 100L, 4L);
            MobAiNroService.tickZoneMobs(z8, now + 1200L, 5L);
            boolean sawUnseal80 = false;
            for (ClanSmokeTest.SentPkt pkt : mc.sent) {
                if (pkt.cmd == 92 && pkt.data.length >= 7 && pkt.data[0] == 2) check((pkt.data[5] & 0xFF) <= 2, "Mafuba cấm gửi variantId 9/10");
                if (pkt.cmd == 80 && pkt.data.length >= 6 && pkt.data[0] == 6 && pkt.data[1] == 1) sawUnseal80 = true;
            }
            check(sawUnseal80, "Hết Mafuba phải gửi cmd=80 sub=6 targetType=1");
        } finally { z8.players.remove(master); z8.mobs.clear(); z8.mobs.addAll(saved8); }

        WorldConfig.MobSpawnSpec bsSpec = new WorldConfig.MobSpawnSpec();
        bsSpec.mobTemplateId = 1; bsSpec.level = 30; bsSpec.variantId = 2;
        check(MobAiNroService.rollInitialVariant(GameWorld.getZone(111, 4), bsSpec) == 0, "Map Sao Đen #111 cấm Tinh Anh/Thủ Lĩnh");

        // 2. refreshZoneOnPlayerEnter & clampDropPosition + MapTransferManager 120 drops
        GameWorld.ZoneInstance zEmpty = GameWorld.getZone(2, 4);
        List<GameWorld.LiveMob> saved2 = new ArrayList<>(zEmpty.mobs);
        zEmpty.mobs.clear(); zEmpty.drops.clear(); zEmpty.players.clear();
        try {
            GameWorld.LiveMob deadM = mkMob(830, 5, 3, (byte) 0, 1200f, 300f, 1000L);
            deadM.hp = 0L; deadM.respawnAtMs = now - 1000L;
            GameWorld.LiveMob staleM = mkMob(831, 5, 3, (byte) 0, 1200f, 300f, 1000L);
            staleM.x = 1520f; staleM.chaseMode = 1; staleM.chaseTargetId = 999; staleM.aggroPlayerId = 999; staleM.aggroUntilMs = now + 10_000L;
            zEmpty.mobs.add(deadM); zEmpty.mobs.add(staleM);
            GameWorld.GroundDrop expired = new GameWorld.GroundDrop();
            expired.dropId = 999888; expired.expireAtMs = now - 5000L;
            zEmpty.drops.put(expired.dropId, expired);
            MobAiNroService.refreshZoneOnPlayerEnter(zEmpty, now);
            check(deadM.hp > 0L && deadM.respawnAtMs == 0L && !zEmpty.drops.containsKey(expired.dropId)
                && staleM.chaseMode == 0 && staleM.aggroPlayerId == -1 && Math.abs(staleM.x - 1200f) < 0.01f,
                "refreshZoneOnPlayerEnter phải hồi sinh quái, dọn drop hết hạn và reset tọa độ/aggro");
        } finally { zEmpty.mobs.clear(); zEmpty.mobs.addAll(saved2); zEmpty.drops.clear(); }

        DataMain.MapDef md2 = DataMain.MAPS.get(2);
        DataMain.BoundRect ow2 = null;
        for (DataMain.BoundRect b : md2.bounds) if (b.oneWay && b.w >= 400f && b.cy > 500f && b.cy < 650f) { ow2 = b; break; }
        check(ow2 != null, "Map #2 phải có bục oneWay kiểm thử");
        float bL = ow2.cx - ow2.w * 0.5f, bR = ow2.cx + ow2.w * 0.5f, top = ow2.cy + ow2.h * 0.5f;
        for (float bx : new float[]{bR - 4f, bR + 15f}) {
            float[] d = MobAiNroService.clampDropPosition(md2, bx, 20f, top + 45f);
            check(d[0] >= bL + 6f && d[0] <= bR - 6f && Math.abs(d[1] - (top + 22f)) < 1f, "clampDropPosition phải giữ drop trên mặt bục");
        }

        // 3. Client/Server file line budgets & contracts
        String mtmSrc = Files.readString(root.resolve("Server/src/tlr/server/MapTransferManager.java"), StandardCharsets.UTF_8);
        String legSrc = Files.readString(root.resolve("Server/src/tlr/server/LegacyAuxSkillExecutor.java"), StandardCharsets.UTF_8);
        check(mtmSrc.contains("Math.min(120, drops.size())") && !legSrc.contains("writeByte((byte) 10)"),
            "MapTransferManager phải giữ trần 120 drop và LegacyAuxSkillExecutor bỏ variantId=10");

        String pickSrc = Files.readString(root.resolve("Client/patch_src/MoveThenPickItem.java"), StandardCharsets.UTF_8);
        String bossSrc = Files.readString(root.resolve("Client/patch_src/BossEngine.java"), StandardCharsets.UTF_8);
        List<String> aayLines = Files.readAllLines(root.resolve("Client/patch_src/aay.java"), StandardCharsets.UTF_8);
        List<String> aawLines = Files.readAllLines(root.resolve("Client/patch_src/aaw.java"), StandardCharsets.UTF_8);
        List<String> svcLines = Files.readAllLines(root.resolve("Server/src/tlr/server/MobAiNroService.java"), StandardCharsets.UTF_8);
        List<String> testLines = Files.readAllLines(root.resolve("Server/src/tlr/server/MobAiNroParitySmokeTest.java"), StandardCharsets.UTF_8);
        String aaySrc = String.join("\n", aayLines), aawSrc = String.join("\n", aawLines);

        check(pickSrc.contains("PICK_RANGE_X = 1.20f") && pickSrc.contains("PICK_RANGE_Y = 1.20f"), "MoveThenPickItem giữ 1.20f x 1.20f");
        check(bossSrc.contains("SUB_MOB_AI_SYNC = 91") && bossSrc.contains("aay.onServerAiSync("), "BossEngine giữ hook sub=91");
        check(!aaySrc.contains("1.55f") && aaySrc.contains("isMobHardCc") && aaySrc.contains("hitsNpcSafeZone")
                && aaySrc.contains("isStaticDummy") && aaySrc.contains("ignoreOneWayRay")
                && aaySrc.contains("mob.x.e") && aaySrc.contains("mobPos.x >= mob.q.x")
                && aaySrc.contains("lastObservedHp < 0L") && aaySrc.contains("mob.aa().d <= 0") && aaySrc.contains("xp.db"),
            "aay.java phải bỏ 1.55f, giữ CC/SafeZone/Dummy/OneWay/patrol-turn và stand-and-fight");
        check(aawSrc.contains("BossEngine.isBoss((aat) this.b) ? 15 : 8") && aawSrc.contains("\"run\"")
                && aawSrc.contains("((ajx) mob.b).a((xv)") && aawSrc.contains("new xv[]{"),
            "aaw.java phải đặt animation run 8 FPS cho quái thường (Boss 15 FPS) và gọi đúng overload ajx.a(xv) / xy.a(xv...)");
        check(aayLines.size() <= 400 && aawLines.size() <= 200 && svcLines.size() <= 400 && testLines.size() <= 400,
            "Vượt trần số dòng: aay=" + aayLines.size() + ", aaw=" + aawLines.size() + ", svc=" + svcLines.size() + ", test=" + testLines.size());
    }
}
