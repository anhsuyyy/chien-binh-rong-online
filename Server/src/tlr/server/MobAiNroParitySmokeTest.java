package tlr.server;

import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * Smoke test khóa hồi quy trọn bộ AI Quái chuẩn NRO & các bản vá Server (<= 400 dòng):
 *  - version_map v135+ (wanderRange=360 cho mọi mob != dummy, #6 Tambourine & #26 effectLayerId 1/2).
 *  - Vùng nguy hiểm (Tương Lai/Cold/Ma Giới/Doanh Trại) vs vùng thường 100% thụ động.
 *  - Trần 2 Tinh Anh/Thủ Lĩnh mỗi khu + cấm Doanh Trại & Sao Đen; không hồi HP ngoài giao tranh.
 *  - NPC Safe Zone >= 500px; đuổi/leash 600px/quay về spawn/wire format cmd=92 sub=91.
 *  - Bùa Oai Hùng #509 cho Đệ tử, Mafuba #15 không crash variantId 9/10, refreshZoneOnPlayerEnter, clampDropPosition & cap 120 drops.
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
        verifyPassiveVsDangerChaseAndSync();
        verifyCharmPetMafubaZoneEnterAndDropClamp(root);
        verifyQaParityEdgeCases();
        return checks;
    }

    private static void verifyVersionMapAndRegionRules(Path root) throws Exception {
        byte[] rawMap = Files.readAllBytes(root.resolve("Server/data/versions/version_map"));
        try (DataInputStream in = new DataInputStream(new ByteArrayInputStream(rawMap))) {
            int ver = in.readInt();
            check(ver >= 135, "version_map phải >= 135 (hiện tại=" + ver + ")");
        }
        check(DataMain.MOBS.size() == 123, "Tổng mob template phải là 123");
        for (DataMain.MobTemplateDef tpl : DataMain.MOBS.values()) {
            if (tpl.id == 20 || tpl.id == 95 || tpl.id == 147) {
                check(tpl.wanderRange == 0, "Dummy/Snowman #" + tpl.id + " phải giữ wanderRange=0");
            } else {
                check(tpl.wanderRange == 360, "Mob #" + tpl.id + " phải có wanderRange=360 (actual=" + tpl.wanderRange + ")");
            }
        }
        DataMain.MobTemplateDef tamb = DataMain.MOBS.get(6);
        check(tamb != null && tamb.hasVariant(1) && tamb.hasVariant(2), "#6 Tambourine phải đủ biến thể 1 & 2");
        for (int mid : new int[]{6, 26}) {
            DataMain.MobTemplateDef mt = DataMain.MOBS.get(mid);
            check(mt != null && mt.variants.size() >= 3, "Mob #" + mid + " phải đủ 3 variants");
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
        for (GameWorld.LiveMob m : dtZone.mobs) {
            check(m.variantId == 0, "Doanh Trại #38 chỉ được spawn variantId=0");
        }
        GameWorld.ZoneInstance z = GameWorld.getZone(7, 4);
        List<GameWorld.LiveMob> saved = new ArrayList<>(z.mobs);
        z.mobs.clear();
        try {
            GameWorld.LiveMob e1 = mkMob(801, 1, 20, (byte) 1, 1500f, 300f, 50_000L);
            GameWorld.LiveMob e2 = mkMob(802, 1, 20, (byte) 2, 1800f, 300f, 50_000L);
            GameWorld.LiveMob n3 = mkMob(803, 1, 20, (byte) 0, 2100f, 300f, 50_000L);
            z.mobs.add(e1); z.mobs.add(e2); z.mobs.add(n3);
            check(MobAiNroService.countActiveElites(z) == 2, "Phải đếm đúng 2 elite đang sống");
            for (int i = 0; i < 40; i++) {
                check(MobAiNroService.rollRespawnVariant(z, n3) == 0, "Đã đủ 2 elite thì rollRespawnVariant phải ép về 0");
            }
            WorldConfig.MobSpawnSpec spec = new WorldConfig.MobSpawnSpec();
            spec.mobTemplateId = 1; spec.level = 20; spec.variantId = 2;
            check(MobAiNroService.rollInitialVariant(z, spec) == 0, "Đã đủ 2 elite thì rollInitialVariant phải ép về 0");
        } finally {
            z.mobs.clear(); z.mobs.addAll(saved);
        }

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
                "Tinh Anh/Thủ Lĩnh không được đuổi hay đánh người/đệ đứng trong Safe Zone NPC");
        } finally {
            z8.players.remove(safeP); z8.mobs.clear(); z8.mobs.addAll(saved8);
        }
    }

    private static void verifyPassiveVsDangerChaseAndSync() throws Exception {
        // A. Passive normal mob on map #7 does NOT chase unprovoked, chases on aggro, and returns on >600px leash
        GameWorld.ZoneInstance z7 = GameWorld.getZone(7, 4);
        List<GameWorld.LiveMob> saved7 = new ArrayList<>(z7.mobs);
        z7.mobs.clear();
        ClanSmokeTest.MockConn mc = new ClanSmokeTest.MockConn();
        DataMain.MapDef md7 = DataMain.MAPS.get(7);
        float surf7 = md7.findSurfaceBelow(2000f, 500f);
        float mobY7 = surf7 + 45f;
        PlayerAccount p7 = mkPlayer(98102, "ChaseTester", 7, 2320f, mobY7);
        p7.conn = mc;
        GameWorld.LiveMob passMob = mkMob(810, 1, 5, (byte) 0, 2000f, mobY7, 50_000L);
        z7.players.add(p7); z7.mobs.add(passMob);
        try {
            long t0 = System.currentTimeMillis();
            MobAiNroService.tickZoneMobs(z7, t0, 1L);
            check(passMob.chaseMode == 0 && Math.abs(passMob.x - 2000f) < 0.01f, "Quái thường map #7 không bị đánh phải giữ thụ động");

            passMob.aggroPlayerId = p7.playerId; passMob.aggroUntilMs = t0 + 20_000L;
            mc.sent.clear();
            MobAiNroService.tickZoneMobs(z7, t0 + 250L, 2L);
            check(passMob.chaseMode == 1 && passMob.chaseTargetId == p7.playerId && passMob.x > 2030f,
                "Quái bị đánh phải chuyển chaseMode=1 và tiến về mục tiêu (x=" + passMob.x + ")");
            ClanSmokeTest.SentPkt syncPkt = mc.lastCmd(92);
            check(syncPkt != null && syncPkt.data[0] == MobAiNroService.SUB_MOB_AI_SYNC, "Phải gửi cmd=92 sub=91 khi đổi chaseMode");
            try (DataInputStream in = new DataInputStream(new ByteArrayInputStream(syncPkt.data))) {
                in.readByte();
                check(in.readInt() == passMob.mobId && in.readByte() == 1 && in.readInt() == p7.playerId, "Sai wire format cmd=92 sub=91");
            }

            // Move player past 600px leash -> cancel aggro, switch mode=3 return_spawn -> back to mode=0
            p7.x = 2700f;
            MobAiNroService.tickZoneMobs(z7, t0 + 500L, 3L);
            check(passMob.aggroPlayerId == -1 && (passMob.chaseMode == 3 || passMob.chaseMode == 0),
                "Vượt leash 600px phải hủy đuổi & quay về spawn (mode=" + passMob.chaseMode + ")");
            for (int i = 0; i < 6; i++) MobAiNroService.tickZoneMobs(z7, t0 + 750L + i * 250L, 4L + i);
            check(passMob.chaseMode == 0 && Math.abs(passMob.x - 2000f) < 0.01f, "Quái quay về spawn xong phải reset chaseMode=0");
        } finally {
            z7.players.remove(p7); z7.mobs.clear(); z7.mobs.addAll(saved7);
        }

        // B. Danger map (#44 Future) normal mob IS aggressively chasing unprovoked
        GameWorld.ZoneInstance z44 = GameWorld.getZone(44, 4);
        List<GameWorld.LiveMob> saved44 = new ArrayList<>(z44.mobs);
        z44.mobs.clear();
        DataMain.MapDef md44 = DataMain.MAPS.get(44);
        float mobY44 = md44.findSurfaceBelow(2000f, 500f) + 45f;
        PlayerAccount p44 = mkPlayer(98103, "FutureRunner", 44, 2320f, mobY44);
        p44.conn = new ClanSmokeTest.MockConn();
        GameWorld.LiveMob fMob = mkMob(811, 82, 48, (byte) 0, 2000f, mobY44, 100_000L);
        z44.players.add(p44); z44.mobs.add(fMob);
        try {
            MobAiNroService.tickZoneMobs(z44, System.currentTimeMillis(), 1L);
            check(fMob.chaseMode == 1 && fMob.chaseTargetId == p44.playerId, "Quái thường Vực U Linh (#44) phải chủ động đuổi người chơi");
        } finally {
            z44.players.remove(p44); z44.mobs.clear(); z44.mobs.addAll(saved44);
        }
    }

    private static void verifyCharmPetMafubaZoneEnterAndDropClamp(Path root) throws Exception {
        // 1. Charm #509 reduces Thủ Lĩnh damage to Disciple to m.level * 12L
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
            check(50_000L - master.pet.hp == 120L, "Bùa Oai Hùng #509 phải hạ dame Thủ Lĩnh đánh Đệ tử về 120 (actual=" + (50_000L - master.pet.hp) + ")");

            // 2. Mafuba tick & expiry NEVER emits variantId 9 or 10 in cmd=92 sub=2
            ClanSmokeTest.MockConn mc = (ClanSmokeTest.MockConn) master.conn;
            mc.sent.clear();
            leader.mafubaUntilMs = now + 1000L; leader.mafubaCasterId = master.playerId; leader.mafubaTrueDmgPerSec = 500L;
            MobAiNroService.tickZoneMobs(z8, now + 100L, 4L);
            MobAiNroService.tickZoneMobs(z8, now + 1200L, 5L);
            boolean sawUnseal80 = false;
            for (ClanSmokeTest.SentPkt pkt : mc.sent) {
                if (pkt.cmd == 92 && pkt.data.length >= 7 && pkt.data[0] == 2) {
                    int vid = pkt.data[5] & 0xFF;
                    check(vid <= 2, "Mafuba cmd=92 sub=2 cấm gửi variantId=9/10 (actual=" + vid + ")");
                }
                if (pkt.cmd == 80 && pkt.data.length >= 6 && pkt.data[0] == 6 && pkt.data[1] == 1) sawUnseal80 = true;
            }
            check(sawUnseal80, "Hết Mafuba phải gửi cmd=80 sub=6 targetType=1 để tắt hiệu ứng");
        } finally {
            z8.players.remove(master); z8.mobs.clear(); z8.mobs.addAll(saved8);
        }

        // 3. refreshZoneOnPlayerEnter respawns dead mob, expires old drop, and resets stale chase on empty zone
        GameWorld.ZoneInstance zEmpty = GameWorld.getZone(2, 4);
        List<GameWorld.LiveMob> saved2 = new ArrayList<>(zEmpty.mobs);
        zEmpty.mobs.clear(); zEmpty.drops.clear(); zEmpty.players.clear();
        try {
            GameWorld.LiveMob deadM = mkMob(830, 5, 3, (byte) 0, 1200f, 300f, 1000L);
            deadM.hp = 0L; deadM.respawnAtMs = now - 1000L;
            GameWorld.LiveMob staleChase = mkMob(831, 5, 3, (byte) 0, 1200f, 300f, 1000L);
            staleChase.x = 1520f; staleChase.chaseMode = 1; staleChase.chaseTargetId = 999; staleChase.aggroPlayerId = 999; staleChase.aggroUntilMs = now + 10_000L;
            zEmpty.mobs.add(deadM); zEmpty.mobs.add(staleChase);
            GameWorld.GroundDrop expired = new GameWorld.GroundDrop();
            expired.dropId = 999888; expired.expireAtMs = now - 5000L;
            zEmpty.drops.put(expired.dropId, expired);

            MobAiNroService.refreshZoneOnPlayerEnter(zEmpty, now);
            check(deadM.hp > 0L && deadM.respawnAtMs == 0L, "Khu trống vào lại phải hồi sinh quái đã quá respawnAtMs");
            check(!zEmpty.drops.containsKey(expired.dropId), "Khu trống vào lại phải dọn đồ hết hạn");
            check(staleChase.chaseMode == 0 && staleChase.aggroPlayerId == -1 && Math.abs(staleChase.x - 1200f) < 0.01f,
                "Khu trống vào lại phải trả quái đuổi dở về spawn");
        } finally {
            zEmpty.mobs.clear(); zEmpty.mobs.addAll(saved2); zEmpty.drops.clear();
        }

        // 4. clampDropPosition keeps drops on narrow oneWay platform instead of falling to bottom floor
        DataMain.MapDef ledgeMap = new DataMain.MapDef();
        ledgeMap.pixelW = 2400; ledgeMap.pixelH = 1200;
        DataMain.BoundRect floor = new DataMain.BoundRect(); floor.type = 0; floor.cx = 1200f; floor.cy = 180f; floor.w = 2400f; floor.h = 40f;
        DataMain.BoundRect ledge = new DataMain.BoundRect(); ledge.type = 0; ledge.oneWay = true; ledge.cx = 1000f; ledge.cy = 590f; ledge.w = 220f; ledge.h = 20f;
        ledgeMap.bounds.add(floor); ledgeMap.bounds.add(ledge);
        float[] clampedDrop = MobAiNroService.clampDropPosition(ledgeMap, 1085f, 60f, 650f);
        check(clampedDrop[0] <= 1115f && Math.abs(clampedDrop[1] - 622f) < 1f,
            "Rơi đồ rìa bục phải lật/kẹp giữ trên mặt bục y=622 (actual=" + clampedDrop[0] + "," + clampedDrop[1] + ")");

        // 5. CombatDamageEngine patrol allowance & MapTransferManager 120 drop cap
        GameWorld.LiveMob chaseMob = mkMob(840, 1, 5, (byte) 0, 500f, 300f, 1000L);
        chaseMob.chaseMode = 1;
        check(CombatDamageEngine.getMobPatrolAllowanceX(chaseMob) == 160f, "Đang chaseMode=1 allowance phải là 160f");
        chaseMob.chaseMode = 0;
        check(CombatDamageEngine.getMobPatrolAllowanceX(chaseMob) == 360f, "Đang tuần tra (chaseMode=0) allowance phải là 360f");
        String mtmSrc = Files.readString(root.resolve("Server/src/tlr/server/MapTransferManager.java"), StandardCharsets.UTF_8);
        String legSrc = Files.readString(root.resolve("Server/src/tlr/server/LegacyAuxSkillExecutor.java"), StandardCharsets.UTF_8);
        check(mtmSrc.contains("Math.min(120, drops.size())") && !legSrc.contains("writeByte((byte) 10)"),
            "MapTransferManager phải nâng trần gửi drop lên 120 và LegacyAuxSkillExecutor bỏ variantId=10");

        // 6. Client source contracts: MoveThenPickItem 120x120, BossEngine sub=91, aay 155 px/s + CC + Safe Zone
        String pickSrc = Files.readString(root.resolve("Client/patch_src/MoveThenPickItem.java"), StandardCharsets.UTF_8);
        String bossSrc = Files.readString(root.resolve("Client/patch_src/BossEngine.java"), StandardCharsets.UTF_8);
        String aaySrc = Files.readString(root.resolve("Client/patch_src/aay.java"), StandardCharsets.UTF_8);
        check(pickSrc.contains("PICK_RANGE_X = 1.20f") && pickSrc.contains("PICK_RANGE_Y = 1.20f"),
            "MoveThenPickItem phải mở rộng tầm nhặt thủ công lên 1.20f x 1.20f (120x120px)");
        check(bossSrc.contains("SUB_MOB_AI_SYNC = 91") && bossSrc.contains("aay.onServerAiSync("),
            "BossEngine phải xử lý cmd=92 sub=91 chuyển vào aay.onServerAiSync");
        check(aaySrc.contains("1.55f") && aaySrc.contains("mob.x.e") && aaySrc.contains("500.0f / scale")
                && aaySrc.contains("isEntityCcActive") && aaySrc.contains("haltHorizontalMovement")
                && aaySrc.contains("lastObservedHp < 0L") && aaySrc.contains("mob.aa().d <= 0"),
            "aay.java phải có tốc độ 1.55f, khóa CC, guard Safe Zone 500px, giữ syncMode frame 1 và chặn dummy d<=0");

        // 7. Server edge-cases: 0 HP regen OOC, pet chase mode=2 + sync on zone join, flying 2D chase, Black Star elite=0
        GameWorld.ZoneInstance z111 = GameWorld.getZone(111, 4);
        WorldConfig.MobSpawnSpec bsSpec = new WorldConfig.MobSpawnSpec();
        bsSpec.mobTemplateId = 1; bsSpec.level = 30; bsSpec.variantId = 2;
        check(MobAiNroService.rollInitialVariant(z111, bsSpec) == 0, "Map Sao Đen #111 cấm spawn Tinh Anh/Thủ Lĩnh");

        GameWorld.ZoneInstance z44b = GameWorld.getZone(44, 3);
        List<GameWorld.LiveMob> saved44b = new ArrayList<>(z44b.mobs);
        z44b.mobs.clear();
        PlayerAccount petOwner = mkPlayer(98105, "PetChaseOwner", 44, 1200f, 520f);
        petOwner.conn = new ClanSmokeTest.MockConn();
        PetManager.grantOrReplaceDisciple(petOwner, false, false);
        petOwner.pet.status = 1; petOwner.pet.maxHp = 100_000L; petOwner.pet.hp = 100_000L;
        petOwner.pet.x = 2060f; petOwner.pet.y = 720f;
        GameWorld.LiveMob flyMob = mkMob(850, 71, 45, (byte) 0, 1800f, 550f, 50_000L);
        flyMob.hp = 35_000L;
        z44b.players.add(petOwner); z44b.mobs.add(flyMob);
        try {
            long tStart = System.currentTimeMillis();
            for (int t = 0; t < 4; t++) MobAiNroService.tickZoneMobs(z44b, tStart + t * 250L, 10L + t);
            check(flyMob.hp == 35_000L, "Quái không được tự hồi HP khi đang sống");
            check(flyMob.chaseMode == 2 && flyMob.chaseTargetId == PetZoneSyncService.petActorId(petOwner.playerId)
                    && flyMob.y > 550f && flyMob.x > 1800f,
                "Quái bay #71 phải đuổi được Đệ tử theo cả 2 trục X/Y với mode=2 (mode=" + flyMob.chaseMode
                    + ", x=" + flyMob.x + ", y=" + flyMob.y + ")");

            PlayerAccount joiner = mkPlayer(98106, "JoinerSync", 44, 1600f, 300f);
            ClanSmokeTest.MockConn jMc = new ClanSmokeTest.MockConn();
            joiner.conn = jMc;
            MobAiNroService.sendActiveChaseStatesToPlayer(z44b, joiner);
            ClanSmokeTest.SentPkt jPkt = jMc.lastCmd(92);
            check(jPkt != null && jPkt.data[0] == MobAiNroService.SUB_MOB_AI_SYNC,
                "sendActiveChaseStatesToPlayer phải gửi cmd=92 sub=91 cho người mới vào khu");

            flyMob.aggroPlayerId = -petOwner.playerId; flyMob.aggroUntilMs = tStart + 20_000L;
            petOwner.x = 1100f; petOwner.pet.x = 1800f; petOwner.pet.y = 550f + 650f;
            MobAiNroService.tickZoneMobs(z44b, tStart + 1500L, 16L);
            check(flyMob.aggroPlayerId == -1 && flyMob.chaseMode == 3,
                "Quái bay #71 phải hủy đuổi & quay về spawn (mode=3) khi mục tiêu bay cao >600px theo trục Y");
        } finally {
            z44b.players.remove(petOwner); z44b.mobs.clear(); z44b.mobs.addAll(saved44b);
        }
    }

    private static void verifyQaParityEdgeCases() throws Exception {
        DataMain.MapDef md2 = DataMain.MAPS.get(2);
        DataMain.BoundRect ow2 = null;
        for (DataMain.BoundRect b : md2.bounds) if (b.oneWay && b.w >= 400f && b.cy > 500f && b.cy < 650f) { ow2 = b; break; }
        check(ow2 != null, "Map #2 phải có bục oneWay kiểm thử");
        float bL = ow2.cx - ow2.w * 0.5f, bR = ow2.cx + ow2.w * 0.5f, top = ow2.cy + ow2.h * 0.5f;
        for (float bx : new float[]{bR - 4f, bR + 15f}) {
            float[] d = MobAiNroService.clampDropPosition(md2, bx, 20f, top + 45f);
            check(d[0] >= bL + 6f && d[0] <= bR - 6f && Math.abs(d[1] - (top + 22f)) < 1f,
                "clampDropPosition sát mép bục thật phải kẹp trong [bL+6, bR-6] (x=" + d[0] + ", y=" + d[1] + ")");
        }

        GameWorld.ZoneInstance z2 = GameWorld.getZone(2, 4);
        List<GameWorld.LiveMob> saved2 = new ArrayList<>(z2.mobs);
        z2.mobs.clear();
        PlayerAccount belowP = mkPlayer(98107, "BelowTarget", 2, bR + 140f, md2.findGroundY(bR + 140f) + 45f);
        belowP.conn = new ClanSmokeTest.MockConn();
        GameWorld.LiveMob ledgeMob = mkMob(860, 5, 5, (byte) 0, bR - 25f, top + 45f, 50_000L);
        ledgeMob.aggroPlayerId = belowP.playerId; ledgeMob.aggroUntilMs = System.currentTimeMillis() + 20_000L;
        z2.players.add(belowP); z2.mobs.add(ledgeMob);
        try {
            long t0 = System.currentTimeMillis();
            for (int t = 0; t < 4; t++) MobAiNroService.tickZoneMobs(z2, t0 + t * 250L, 30L + t);
            check(ledgeMob.x <= bR && ledgeMob.y >= top + 18f, "Quái đất trên bục oneWay không được bước tụt xuống tầng dưới");
        } finally {
            z2.players.remove(belowP); z2.mobs.clear(); z2.mobs.addAll(saved2);
        }

        GameWorld.ZoneInstance z7 = GameWorld.getZone(7, 4);
        List<GameWorld.LiveMob> saved7 = new ArrayList<>(z7.mobs);
        z7.mobs.clear();
        float mobY7 = DataMain.MAPS.get(7).findSurfaceBelow(2000f, 500f) + 45f;
        PlayerAccount vic = mkPlayer(98108, "KillVictim", 7, 2015f, mobY7);
        ClanSmokeTest.MockConn vMc = new ClanSmokeTest.MockConn();
        vic.conn = vMc; vic.hp = 10L;
        GameWorld.LiveMob kMob = mkMob(861, 1, 5, (byte) 0, 2000f, mobY7, 50_000L);
        long t0 = System.currentTimeMillis();
        kMob.aggroPlayerId = vic.playerId; kMob.aggroUntilMs = t0 + 20_000L; kMob.chaseMode = 1; kMob.chaseTargetId = vic.playerId;
        z7.players.add(vic); z7.mobs.add(kMob);
        try {
            MobAiNroService.tickZoneMobs(z7, t0, 40L);
            check(vic.hp == 0L && kMob.aggroPlayerId == -1 && kMob.chaseMode != 0,
                "onMobKilledPlayer sát spawn phải giữ chaseMode != 0 để tick sau phát mode=0");
            vMc.sent.clear();
            MobAiNroService.tickZoneMobs(z7, t0 + 250L, 41L);
            ClanSmokeTest.SentPkt m0 = vMc.lastCmd(92);
            check(kMob.chaseMode == 0 && m0 != null && m0.data[0] == MobAiNroService.SUB_MOB_AI_SYNC, "Tick sau giết người phải phát sub=91 mode=0");
            try (DataInputStream in = new DataInputStream(new ByteArrayInputStream(m0.data))) {
                in.readByte();
                check(in.readInt() == kMob.mobId && in.readByte() == 0, "Gói tin sub=91 sau giết người phải mang mode=0");
            }
        } finally {
            z7.players.remove(vic); z7.mobs.clear(); z7.mobs.addAll(saved7);
        }
    }
}
