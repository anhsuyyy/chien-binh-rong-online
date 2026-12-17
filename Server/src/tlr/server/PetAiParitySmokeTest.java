package tlr.server;

import com.esotericsoftware.kryonet.Connection;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;

/**
 * Smoke test chuẩn hóa AI Đệ tử NRO: 130px/175px, đảo mép map/chống rớt bục, chưởng 800px/460px không yo-yo,
 * thu hẹp teleport vượt tường, Bảo vệ cố định trước #513, PvP CC (#3/#42/#45/#47), chặn Về nhà khi CC & hồi sinh 60s.
 */
public final class PetAiParitySmokeTest {
    private static int checks = 0;

    private PetAiParitySmokeTest() {}
    private static void check(boolean cond, String msg) { if (!cond) throw new IllegalStateException("PET_AI_PARITY_SMOKE_FAIL: " + msg); checks++; }

    private static Connection onlineConn() {
        return new Connection() { @Override public boolean isConnected() { return true; } @Override public int sendTCP(Object obj) { return 1; } };
    }

    private static PlayerAccount mkMaster(int pid, String name, int cls, int mapId, int zoneId) {
        PlayerAccount p = new PlayerAccount(); p.initCharacter(name, cls);
        p.playerId = pid; p.mapId = mapId; p.zoneId = zoneId; p.level = 80; p.hasCharacter = true; p.recalcStats(true); return p;
    }

    private static GameWorld.LiveMob mkMob(int mobId, int tplId, int lv, float x, float y, long hp) {
        GameWorld.LiveMob m = new GameWorld.LiveMob(); m.mobId = mobId; m.templateId = tplId; m.level = lv; m.x = x; m.y = y; m.hp = hp; m.maxHp = hp; return m;
    }

    private static DataMain.BoundRect mkRect(float cx, float cy, float w, float h, boolean oneWay) {
        DataMain.BoundRect r = new DataMain.BoundRect(); r.type = 0; r.oneWay = oneWay; r.cx = cx; r.cy = cy; r.w = w; r.h = h; return r;
    }

    private static float surfAt(DataMain.MapDef md, float x, float fromY, float defY) { return md != null ? (md.findSurfaceBelow(x, fromY) + 68f) : defY; }

    private static Path resolveRepoRoot() {
        Path p = Paths.get(".").toAbsolutePath().normalize();
        if (Files.isDirectory(p.resolve("Server/src/tlr/server"))) return p;
        return (p.getParent() != null && Files.isDirectory(p.getParent().resolve("Server/src/tlr/server"))) ? p.getParent() : p;
    }

    public static int runAll() throws Exception { return runAll(resolveRepoRoot()); }

    public static int runAll(Path root) throws Exception {
        checks = 0;
        verifyFollowDistanceEdgeFlipAndAntiDrop();
        verifyFollowOneWayStepDescentCliffAndIdle();
        verifyBeam800GroundNoYoYoAndWallTeleport();
        verifyProtectFixedRadiusAndMasterDeadStop();
        verifyAutoBeanStaminaDodgeAndReflect();
        verifyPvpCrowdControlFriendlyRejectAndHomeBlock();
        verifyRevive60sAndLineCaps(root);
        return checks;
    }

    private static void verifyFollowDistanceEdgeFlipAndAntiDrop() {
        PlayerAccount p = mkMaster(9501, "FollowMaster", 4, 11, 4);
        PetManager.grantOrReplaceDisciple(p, false, false);
        GameWorld.ZoneInstance z = GameWorld.getZone(11, 4);
        DataMain.MapDef md11 = DataMain.MAPS.get(11);
        float surfY = surfAt(md11, 900f, 750f, WorldConfig.homeSpawnYForClass(4));
        p.x = 900f; p.y = surfY; p.isFlying = false; p.pet.status = 0; p.pet.hp = p.pet.maxHp;
        try {
            z.players.add(p);
            PetZoneSyncService.spawnPetInZone(z, p);
            check(Math.abs(p.x - p.pet.x) >= 110f && Math.abs(p.x - p.pet.x) <= 155f && !p.pet.isFlying, "Spawn Đệ ~130px trên đất");
            long now = System.currentTimeMillis();
            p.pet.x = p.x - 160f; p.pet.y = surfY; p.pet.lastIdleMoveMs = now + 50_000L; p.pet.lastAttackMs = 0L;
            PetManager.tickPlayerPet(z, p, now, 1L);
            check(Math.abs(p.pet.x - (p.x - 160f)) < 0.5f, "Trong ngưỡng 175px không chạy díu vào Sư phụ");
            p.pet.x = p.x - 210f; p.pet.lastTeleportMs = now;
            PetManager.tickPlayerPet(z, p, now + 100L, 2L);
            check(p.pet.x > p.x - 210f && !p.pet.isFlying, "Ngoài 175px khi Sư phụ ở đất phải chạy bộ theo");
        } finally { z.players.remove(p); }

        DataMain.MapDef ledgeMap = new DataMain.MapDef(); ledgeMap.pixelW = 2400; ledgeMap.pixelH = 1200;
        DataMain.BoundRect floor = mkRect(1200f, 100f, 2400f, 40f, false), ledge = mkRect(1000f, 420f, 240f, 20f, true);
        ledgeMap.bounds.add(floor); ledgeMap.bounds.add(ledge);

        p.x = 940f; p.y = 498f; p.isFlying = false;
        float safeX = PetMovementHelper.resolveSafeFollowX(ledgeMap, p, -1, 130f);
        check(Math.abs(safeX - 1070f) < 1f && Math.abs(surfAt(ledgeMap, safeX, p.y + 60f, 0f) - 498f) < 1f, "Sát mép trái bục cao đảo phải");

        p.x = 90f; p.y = 188f; p.isFlying = false;
        check(PetMovementHelper.resolveSafeFollowX(ledgeMap, p, -1, 130f) >= 180f, "Sát mép trái map (đất) đảo +130f");
        p.y = 420f; p.isFlying = true;
        check(PetMovementHelper.resolveSafeFollowX(ledgeMap, p, -1, 130f) >= 180f, "Sát mép trái map (bay) đảo +130f");

        ledge.w = 40f; p.x = 1000f; p.y = 498f; p.isFlying = false;
        float narrowX = PetMovementHelper.resolveSafeFollowX(ledgeMap, p, -1, 130f);
        check(Math.abs(narrowX - 1000f) < 1f && Math.abs(surfAt(ledgeMap, narrowX, p.y + 60f, 0f) - 498f) < 1f, "Bục siêu hẹp giữ nguyên trên bục");
    }

    private static void verifyFollowOneWayStepDescentCliffAndIdle() {
        GameWorld.ZoneInstance z = GameWorld.getZone(11, 4);
        PlayerAccount p = mkMaster(9509, "MoveFixMaster", 1, 11, 4);
        PetManager.grantOrReplaceDisciple(p, false, false);
        p.pet.status = 0; p.pet.hp = p.pet.maxHp;
        DataMain.MapDef m1 = new DataMain.MapDef(); m1.pixelW = 2400; m1.pixelH = 1200;
        m1.bounds.add(mkRect(1200f, 100f, 2400f, 40f, false)); m1.bounds.add(mkRect(1200f, 240f, 1600f, 20f, true));
        long t = System.currentTimeMillis();
        p.x = 900f; p.y = 188f; p.isFlying = false; p.pet.x = 620f; p.pet.y = 188f; p.pet.isFlying = false;
        for (int i = 0; i < 8; i++) {
            p.x += 35f; PetMovementHelper.movePetSmoothly(z, p, m1, PetMovementHelper.resolveSafeFollowX(m1, p, -1, 130f), p.y, false, t + i * 100L);
            check(!p.pet.isFlying && p.pet.y < 220f, "Đi dưới bục OneWay +130px không được hút bay lên bục");
        }
        DataMain.MapDef m2 = new DataMain.MapDef(); m2.pixelW = 2400; m2.pixelH = 1200;
        m2.bounds.add(mkRect(500f, 100f, 1000f, 40f, false)); m2.bounds.add(mkRect(1300f, 115f, 600f, 70f, false));
        p.x = 1200f; p.y = 218f; p.pet.x = 940f; p.pet.y = 188f; p.pet.isFlying = false; p.pet.lastMoveMs = 0L;
        for (int i = 0; i < 8; i++) {
            PetMovementHelper.movePetSmoothly(z, p, m2, 1070f, p.y, false, t + 2000L + i * 100L);
            check(!p.pet.isFlying && p.pet.y <= 225f, "Leo bậc thềm +30px phải giữ đi bộ & không vọt +68px/tick");
        }
        DataMain.MapDef m3 = new DataMain.MapDef(); m3.pixelW = 2400; m3.pixelH = 1200;
        m3.bounds.add(mkRect(1200f, 100f, 2400f, 40f, false)); m3.bounds.add(mkRect(720f, 190f, 60f, 140f, false));
        p.x = 900f; p.y = 188f; p.pet.x = 670f; p.pet.y = 188f; p.pet.isFlying = false; p.pet.lastMoveMs = 0L;
        float maxY = 0f;
        for (int i = 0; i < 10; i++) {
            PetMovementHelper.movePetSmoothly(z, p, m3, 770f, p.y, false, t + 4000L + i * 100L);
            if (p.pet.y > maxY) maxY = p.pet.y;
        }
        check(maxY > 260f && maxY <= 350f, "Vượt vách đá cao >120px phải bay qua & giữ trần cố định (maxY=" + maxY + ")");
        DataMain.MapDef m4 = new DataMain.MapDef(); m4.pixelW = 2400; m4.pixelH = 1200;
        m4.bounds.add(mkRect(500f, 120f, 1000f, 240f, false)); m4.bounds.add(mkRect(1700f, 60f, 1400f, 120f, false));
        p.x = 1250f; p.y = 188f; p.pet.x = 980f; p.pet.y = 308f; p.pet.isFlying = false; p.pet.lastMoveMs = 0L;
        for (int i = 0; i < 8; i++) { PetMovementHelper.movePetSmoothly(z, p, m4, 1120f, 188f, false, t + 5200L + i * 100L); check(p.pet.y <= 310f, "Xuống dốc không nảy ngược"); }
        check(!p.pet.isFlying && Math.abs(p.pet.y - 188f) <= 6f, "Bước xuống dốc 120px phải lướt đáp đất mượt");
        p.x = 1950f; p.y = 363f; p.isFlying = false; p.pet.x = 1990f; p.pet.y = 188f; p.pet.isFlying = false; p.pet.lastTeleportMs = 0L;
        p.pet.followingMaster = false; p.pet.masterLandedSinceMs = 0L; p.pet.lastMasterStableY = Float.NaN; p.pet.lastIdleMoveMs = t + 60_000L;
        DataMain.MapDef oldMd11 = DataMain.MAPS.put(11, m1);
        try {
            z.players.add(p); PetAiLoopService.tickPlayerPet(z, p, t + 5900L, 1L);
            check(!p.pet.isFlying && p.pet.lastTeleportMs == 0L, "Sư phụ chưa chạm đất không được tốc biến sớm hay bay đâm vách");
            p.y = 318f; PetAiLoopService.tickPlayerPet(z, p, t + 6000L, 2L); PetAiLoopService.tickPlayerPet(z, p, t + 6200L, 3L);
            check(!p.pet.isFlying && p.pet.lastTeleportMs == 0L, "Sư phụ vừa chạm đất <450ms chưa được tốc biến ngay");
            PetAiLoopService.tickPlayerPet(z, p, t + 6700L, 4L);
            check(!p.pet.isFlying && Math.abs(p.pet.y - 318f) <= 6f && p.pet.x <= 1982f && p.pet.lastTeleportMs == t + 6700L, "Chạm đất >=450ms tốc biến gọn trong lòng bục");
        } finally { DataMain.MAPS.put(11, oldMd11); z.players.remove(p); }
        DataMain.MapDef md11 = DataMain.MAPS.get(11); float g11 = md11 != null ? (md11.findGroundY(900f) + 68f) : 188f;
        try {
            z.players.add(p); p.x = 900f; p.y = g11; p.isFlying = false; p.pet.masterLandedSinceMs = 0L; p.pet.lastMasterStableY = Float.NaN;
            p.pet.x = 800f; p.pet.y = g11 + 120f; p.pet.isFlying = true; p.pet.followingMaster = false; p.pet.lastIdleMoveMs = t + 60_000L;
            for (int i = 0; i < 6; i++) PetAiLoopService.tickPlayerPet(z, p, t + 6000L + i * 100L, i + 1L);
            check(!p.pet.isFlying && Math.abs(p.pet.y - g11) <= 6f, "Đệ bay gần Sư phụ <=175px phải đáp đất mượt");
            for (int i = 0; i < 5; i++) { p.pet.lastIdleMoveMs = 0L; PetAiLoopService.tickPlayerPet(z, p, t + 10_000L + i * 9000L, 10L + i); check(!p.pet.isFlying && p.pet.x <= p.x && Math.abs(p.pet.y - g11) <= 6f, "Idle wander đất không bay & giữ phía"); }
        } finally { z.players.remove(p); }
    }

    private static void verifyBeam800GroundNoYoYoAndWallTeleport() {
        PlayerAccount p = mkMaster(9502, "BeamMaster", 4, 11, 4);
        PetManager.grantOrReplaceDisciple(p, false, false);
        GameWorld.ZoneInstance z = GameWorld.getZone(11, 4);
        List<GameWorld.LiveMob> savedMobs = new ArrayList<>(z.mobs);
        z.mobs.clear();
        DataMain.MapDef md11 = DataMain.MAPS.get(11);
        float surfY = surfAt(md11, 600f, 750f, WorldConfig.homeSpawnYForClass(4));
        p.x = 500f; p.y = surfY; p.isFlying = false;
        p.pet.status = 1; p.pet.level = 30; p.pet.nroDameg = 500L; PlayerAccount.recalcInlinePetStats(p.pet);
        p.pet.hp = p.pet.maxHp; p.pet.mp = p.pet.maxMp; p.pet.x = 500f; p.pet.y = surfY; p.pet.isFlying = true;
        p.pet.skillSlots[0] = new int[]{1, 1}; p.pet.skillSlots[1] = new int[]{33, 1}; p.pet.skillSlots[2] = new int[]{44, 1};
        GameWorld.LiveMob flyMob = mkMob(89501, 6, 10, 1200f, surfY + 260f, 500_000L);
        long t0 = System.currentTimeMillis();
        try {
            z.players.add(p); z.mobs.add(flyMob);
            PetManager.tickPlayerPet(z, p, t0, 1L);
            check(flyMob.hp < 500_000L && Long.valueOf(t0).equals(p.pet.lastSkillUseMs.get(33))
                && !p.pet.isFlying && Math.abs(p.pet.x - 500f) < 1f, "Tầm ~747px (dy=260<=460) phải hạ đất bắn #33");
            PetManager.tickPlayerPet(z, p, t0 + 700L, 2L);
            check(Math.abs(p.pet.x - 500f) < 1f && !p.pet.isFlying, "Đang CD Chưởng 1.0s phải đứng yên");

            flyMob.x = 1600f; p.pet.lastAttackMs = 0L; p.pet.lastTeleportMs = 0L;
            PetManager.tickPlayerPet(z, p, t0 + 2000L, 3L);
            check(p.pet.lastTeleportMs == t0 + 2000L && !p.pet.isFlying && Math.abs(flyMob.x - p.pet.x) <= 535f,
                "Teleport tầm chưởng quái bay (dy<=460) phải đáp đất ~520px");

            // Quái bay dy > 460px -> bay lên chưởng & giữ isFlying=true không yo-yo
            flyMob.x = 1200f; flyMob.y = surfY + 780f; flyMob.hp = 500_000L; p.pet.x = 500f; p.pet.y = surfY; p.pet.isFlying = false;
            p.pet.lastAttackMs = 0L; p.pet.lastTeleportMs = 0L; p.pet.lastSkillUseMs.clear();
            PetManager.tickPlayerPet(z, p, t0 + 4000L, 4L);
            check(flyMob.hp < 500_000L && p.pet.isFlying && p.pet.y > surfY + 460f, "Quái dy>460px phải bay lên chưởng");
            long hpAfterFirst = flyMob.hp;
            PetManager.tickPlayerPet(z, p, t0 + 5200L, 5L);
            check(flyMob.hp < hpAfterFirst && p.pet.isFlying && p.pet.y > surfY + 460f, "Lượt kế ở dy>460px giữ isFlying=true");

            // Quái bị tường chặn cả 2 bên +-520px -> thu hẹp hoặc đáp cùng phía tường
            DataMain.MapDef wallMap = new DataMain.MapDef(); wallMap.pixelW = 2400; wallMap.pixelH = 1200;
            wallMap.bounds.add(mkRect(1200f, 100f, 2400f, 40f, false));
            DataMain.BoundRect wallL = mkRect(900f, 220f, 40f, 240f, false), wallR = mkRect(1500f, 220f, 40f, 240f, false);
            wallMap.bounds.add(wallL); wallMap.bounds.add(wallR); p.x = 700f; p.y = 188f;
            PetMovementHelper.teleportPetNearTarget(z, p, wallMap, 1200f, 188f, 188f, false, 1300f, 0, 520f, t0 + 7000L);
            check(Math.abs(p.pet.x - 940f) < 1f && !wallMap.hasSolidObstacleBetween(p.pet.x, p.pet.y - 25f, 1200f, 163f), "Tường +-520px thu hẹp về +-260px");
            wallL.cx = 1175f; wallL.w = 30f; wallR.cx = 1225f; wallR.w = 30f;
            PetMovementHelper.teleportPetNearTarget(z, p, wallMap, 1200f, 188f, 188f, false, 1300f, 0, 520f, t0 + 9000L);
            check(Math.abs(p.pet.x - 1200f) < 1f && !wallMap.hasSolidObstacleBetween(p.pet.x, p.pet.y - 25f, 1200f, 163f), "Tường kẹp kín +-36px đáp cùng phía tường");
        } finally { z.players.remove(p); z.mobs.clear(); z.mobs.addAll(savedMobs); }
    }

    private static void verifyProtectFixedRadiusAndMasterDeadStop() {
        PlayerAccount p = mkMaster(9503, "LeashMaster", 1, 11, 4); PetManager.grantOrReplaceDisciple(p, false, false);
        GameWorld.ZoneInstance z = GameWorld.getZone(11, 4); List<GameWorld.LiveMob> savedMobs = new ArrayList<>(z.mobs); z.mobs.clear();
        DataMain.MapDef md11 = DataMain.MAPS.get(11); float surfY = surfAt(md11, 300f, 750f, WorldConfig.homeSpawnYForClass(1));
        p.x = 300f; p.y = surfY; p.pet.level = 30; p.pet.nroDameg = 500L; PlayerAccount.recalcInlinePetStats(p.pet);
        p.pet.hp = p.pet.maxHp; p.pet.mp = p.pet.maxMp; p.pet.skillSlots[0] = new int[]{39, 1}; p.pet.skillSlots[1] = new int[]{35, 1};
        GameWorld.LiveMob mob = mkMob(89502, 1, 10, 1900f, surfY, 500_000L); long now = System.currentTimeMillis();
        try {
            z.players.add(p); z.mobs.add(mob);
            p.charmExpireMs.put(CharmShopManager.CHARM_DISCIPLE, now + 60_000L); p.pet.status = 2; p.pet.x = 320f; p.pet.y = surfY; p.pet.lastAttackMs = 0L;
            PetManager.tickPlayerPet(z, p, now + 100L, 1L);
            check(mob.hp == 500_000L, "Bảo vệ dù có Bùa #513 cũng KHÔNG đánh quái xa 1600px");
            p.pet.x = 1000f; p.pet.lastTeleportMs = now; PetManager.tickPlayerPet(z, p, now + 200L, 2L);
            check(p.pet.x < 1000f, "Bảo vệ vượt leash 620px phải quay về Sư phụ kể cả khi có #513");
            mob.x = 800f; mob.y = surfAt(md11, 800f, 750f, surfY); p.pet.x = 550f; p.pet.y = mob.y; p.pet.lastAttackMs = 0L; p.pet.lastSkillUseMs.clear();
            PetManager.tickPlayerPet(z, p, now + 2000L, 3L);
            check(mob.hp < 500_000L, "Bảo vệ phải đánh được quái trong 560px");
            p.charmExpireMs.remove(CharmShopManager.CHARM_DISCIPLE);
            p.pet.status = 1; mob.hp = 500_000L; mob.x = 1520f; mob.y = surfAt(md11, 1520f, 750f, surfY);
            p.pet.x = 1350f; p.pet.y = mob.y; p.pet.mp = p.pet.maxMp; p.pet.lastAttackMs = 0L; p.pet.lastSkillUseMs.clear();
            PetManager.tickPlayerPet(z, p, now + 4000L, 4L);
            check(mob.hp < 500_000L, "Tấn công không bùa đánh được quái 1220px (<=1300px)");
            mob.hp = 500_000L; mob.x = 1850f; mob.y = surfAt(md11, 1850f, 750f, surfY);
            p.pet.x = 1350f; p.pet.y = mob.y; p.pet.mp = p.pet.maxMp; p.pet.lastAttackMs = 0L; p.pet.lastSkillUseMs.clear();
            PetManager.tickPlayerPet(z, p, now + 6000L, 5L);
            check(mob.hp == 500_000L, "Tấn công không bùa chặn quái ngoài 1300px (1550px)");
            p.charmExpireMs.put(CharmShopManager.CHARM_DISCIPLE, now + 60_000L);
            mob.x = 2100f; mob.y = surfAt(md11, 2100f, 750f, surfY); p.pet.x = 1950f; p.pet.y = mob.y; p.pet.mp = p.pet.maxMp; p.pet.lastAttackMs = 0L; p.pet.lastSkillUseMs.clear();
            PetManager.tickPlayerPet(z, p, now + 8000L, 6L);
            check(mob.hp < 500_000L, "Tấn công CÓ Bùa #513 đánh được quái 1800px (<=2200px)");
            p.hp = 0L; p.x = 1200f; p.pet.x = 500f; p.pet.y = surfY; p.pet.lastIdleMoveMs = 0L; p.pet.lastAttackMs = 0L; mob.x = 530f; mob.y = surfY; mob.hp = 500_000L;
            PetManager.tickPlayerPet(z, p, now + 10_000L, 7L);
            check(mob.hp == 500_000L && Math.abs(p.pet.x - 500f) < 0.5f && p.pet.lastTargetMobId == 0, "Khi Sư phụ chết Đệ phải đứng yên");
        } finally { z.players.remove(p); z.mobs.clear(); z.mobs.addAll(savedMobs); }
    }

    private static void verifyAutoBeanStaminaDodgeAndReflect() {
        PlayerAccount p = mkMaster(9504, "TankMaster", 1, 11, 4);
        PetManager.grantOrReplaceDisciple(p, false, false);
        GameWorld.ZoneInstance z = GameWorld.getZone(11, 4);
        p.conn = onlineConn(); p.petAutoBean = true; p.lastServerAutoBeanMs = 0L;
        p.pet.status = 1; p.pet.hp = p.pet.maxHp; p.pet.mp = p.pet.maxMp; p.pet.stamina = 0;
        p.bagItems[0] = new PlayerAccount.ItemInst(193, 2);
        try {
            z.players.add(p); MobZoneAiLoop.tickWorld();
            check(p.pet.stamina == (p.pet.maxStamina * MagicTreeManager.getBeanStaminaPct(193)) / 100
                && p.countItemInBag(193) == 1, "petAutoBean tự ăn Đậu #193 khi stamina<=0");
        } finally { z.players.remove(p); }

        long now = System.currentTimeMillis();
        GameWorld.LiveMob mob = mkMob(89503, 1, 1, 500f, 300f, 5_000L);
        p.pet.maxHp = 50_000L; p.pet.hp = 50_000L; p.pet.defense = 0L; p.pet.dodgePct = 100; p.pet.reflectPct = 0;
        PetCombatDamageHandler.applyMobHitToPet(z, p, mob, 1000L, now);
        check(p.pet.hp == 50_000L, "dodgePct=100 phải né hoàn toàn đòn quái");

        p.pet.dodgePct = 0; p.pet.reflectPct = 50;
        PetCombatDamageHandler.applyMobHitToPet(z, p, mob, 1000L, now);
        check(p.pet.hp == 49_000L && mob.hp == 4_500L, "reflectPct=50 phải phản 500 về quái");
        mob.hp = 100L;
        PetCombatDamageHandler.applyMobHitToPet(z, p, mob, 1000L, now);
        check(mob.hp == 1L, "Phản ST phải giữ m.hp >= 1L");

        GameWorld.LiveMob straw = mkMob(89504, 20, 1, 500f, 300f, 10L), dummy = mkMob(89505, 95, 1, 500f, 300f, 5000L);
        PetCombatDamageHandler.applyMobHitToPet(z, p, straw, 1000L, now);
        PetCombatDamageHandler.applyMobHitToPet(z, p, dummy, 1000L, now);
        check(straw.hp == 10L && dummy.hp == 5000L, "Không phản ST lên Người rơm #20 hoặc Cọc gỗ #95");
    }

    private static void verifyPvpCrowdControlFriendlyRejectAndHomeBlock() throws Exception {
        PlayerAccount master = mkMaster(9505, "CcMaster", 1, 12, 4), caster = mkMaster(9506, "CcCaster", 4, 12, 4), ally = mkMaster(9507, "CcAlly", 1, 12, 4);
        PetManager.grantOrReplaceDisciple(master, false, false);
        GameWorld.ZoneInstance z = GameWorld.getZone(12, 4);
        List<GameWorld.LiveMob> savedMobs = new ArrayList<>(z.mobs);
        z.mobs.clear();
        float surfY = surfAt(DataMain.MAPS.get(12), 500f, 750f, WorldConfig.homeSpawnYForClass(1));
        master.x = 500f; master.y = surfY; master.pkType = 0;
        caster.x = 540f; caster.y = surfY; caster.pkType = 0; caster.stamina = 100; caster.mp = caster.maxMp;
        ally.x = 520f; ally.y = surfY; ally.pkType = 0; ally.stamina = 100; ally.mp = ally.maxMp;
        caster.skills.put(3, 7); caster.skills.put(42, 7); caster.skills.put(45, 7); caster.skills.put(47, 7); ally.skills.put(46, 7);
        master.pet.status = 1; master.pet.x = 510f; master.pet.y = surfY; master.pet.maxHp = 50_000L; master.pet.hp = 50_000L; master.pet.defense = 0L;
        GameWorld.LiveMob mob = mkMob(89506, 1, 1, 530f, surfY, 500_000L);
        final int petId = -master.playerId;
        long now = System.currentTimeMillis();

        BossAiManager.initBosses();
        BossAiManager.BossRuntime rt = BossAiManager.getRuntimeByWorldBossId(WorldConfig.WORLD_BOSSES.get(0).id);
        byte oldSt = rt.state, oldPk = rt.actor.pkType; long oldHp = rt.actor.hp;
        int oldMap = rt.actor.mapId, oldZone = rt.actor.zoneId; float oldBx = rt.actor.x, oldBy = rt.actor.y;
        try {
            z.players.add(master); z.players.add(caster); z.players.add(ally); z.mobs.add(mob);
            rt.state = BossAiManager.STATE_ACTIVE; rt.actor.pkType = 3; rt.actor.hp = 100_000L;
            rt.actor.mapId = z.mapId; rt.actor.zoneId = z.zoneId; rt.actor.x = 560f; rt.actor.y = surfY;

            long preMp = caster.mp;
            for (int ccSid : new int[]{42, 45, 47}) {
                check(CombatDamageEngine.resolveTargetBossInRange(z, caster, ccSid, 7, 1, petId) == null, "resolveTargetBossInRange(targetId<0) phải trả null");
                check(!CombatDamageEngine.hasValidCombatTargetInRange(z, caster, ccSid, 7, 1, petId), "Từ chối #" + ccSid + " lên Đệ thân thiện cạnh World Boss");
                SkillCastDispatcher.handleUseSkill(caster, 0, ccSid, 1, petId);
                check(caster.mp == preMp && !caster.lastSkillUseMs.containsKey(ccSid), "Cast #" + ccSid + " lên Đệ thân thiện 0 mất KI, 0 kích CD");
            }

            master.pkType = 3; caster.pkType = 3;
            master.pet.shieldUntilMs = now + 10_000L;
            EarthSkillExecutor.tryExecute(z, caster, 3, 7, 7, DataMain.SKILLS.get(3).getLevel(7), 0, 0L, 0, 0, now);
            SkillCastDispatcher.handleUseSkill(caster, 0, 42, 1, petId);
            SkillCastDispatcher.handleUseSkill(caster, 0, 47, 1, petId);
            SkillCastDispatcher.handleUseSkill(caster, 0, 45, 1, petId);
            check(master.pet.blindUntilMs == 0L && master.pet.sleepUntilMs == 0L && master.pet.bindUntilMs == 0L
                && caster.holdingTroiUntilMs == 0L, "Khiên NL #16 trên Đệ chặn #3/#42/#47/#45");
            master.pet.shieldUntilMs = 0L;

            master.pet.ttnlUntilMs = now + 5000L;
            EarthSkillExecutor.tryExecute(z, caster, 3, 7, 7, DataMain.SKILLS.get(3).getLevel(7), 0, 0L, 0, 0, now);
            check(master.pet.blindUntilMs > now && master.pet.clientStunLocked && master.pet.ttnlUntilMs == 0L, "#3 TDHS choáng Đệ & ngắt TTNL");
            PetManager.tickPlayerPet(z, master, now + 50L, 1L);
            check(mob.hp == 500_000L, "Đệ choáng #3 phải khóa AI");
            master.pet.blindUntilMs = now - 1L;
            PetManager.tickPlayerPet(z, master, now + 100L, 2L);
            check(!master.pet.clientStunLocked, "Hết #3 mở khóa clientStunLocked");

            caster.lastSkillUseMs.clear(); master.pet.ttnlUntilMs = now + 5000L;
            SkillCastDispatcher.handleUseSkill(caster, 0, 42, 1, petId);
            check(master.pet.sleepUntilMs > now && master.pet.ttnlUntilMs == 0L, "#42 ru ngủ Đệ & ngắt TTNL");
            PetManager.tickPlayerPet(z, master, System.currentTimeMillis(), 3L);
            check(mob.hp == 500_000L, "Đệ ngủ #42 phải khóa AI");
            PetCombatDamageHandler.applyMobHitToPet(z, master, mob, 100L, System.currentTimeMillis());
            check(master.pet.sleepUntilMs == 0L, "Đệ ăn đòn phải tỉnh dậy (#42)");

            caster.lastSkillUseMs.clear(); master.pet.ttnlUntilMs = now + 5000L;
            SkillCastDispatcher.handleUseSkill(caster, 0, 47, 1, petId);
            check(master.pet.bindUntilMs > now && caster.holdingTroiTargetId == petId && master.pet.ttnlUntilMs == 0L, "#47 Trói Đệ & ngắt TTNL");
            PetManager.changePetStatus(master, (byte) 3, false);
            check(master.pet.status == 1 && master.pet.bindUntilMs > now, "Đang bị CC PvP phải chặn Về nhà (status=3)");
            PetManager.changePetStatus(master, (byte) 4, false);
            check(master.pet.status == 1 && master.pet.bindUntilMs > now, "Đang bị CC PvP phải chặn Hợp thể (status=4)");

            XaydaSkillExecutor.tryExecute(z, ally, 46, 7, 7, DataMain.SKILLS.get(46).getLevel(7), 0, 0L, 0, 0, System.currentTimeMillis());
            check(master.pet.bindUntilMs == 0L && caster.holdingTroiUntilMs == 0L, "#46 Huýt sáo giải Trói Đệ & cắt dây");

            caster.lastSkillUseMs.clear();
            SkillCastDispatcher.handleUseSkill(caster, 0, 47, 1, petId);
            GameWorld.releaseCasterTroi(caster);
            check(master.pet.bindUntilMs == 0L && caster.holdingTroiUntilMs == 0L, "releaseCasterTroi xóa bindUntilMs Đệ");

            caster.lastSkillUseMs.clear();
            SkillCastDispatcher.handleUseSkill(caster, 0, 45, 1, petId);
            Thread.sleep(380L);
            long tSoc = System.currentTimeMillis();
            check(master.pet.socolaUntilMs > tSoc && master.pet.socolaBonusPct == 40, "#45 Lv.7 biến Sôcôla Đệ (+40%)");
            PetManager.tickPlayerPet(z, master, tSoc, 4L);
            check(mob.hp == 500_000L, "Đệ dính #45 Sôcôla phải khóa AI");
            master.pet.maxHp = 50_000L; master.pet.hp = 50_000L; master.pet.defense = 0L; master.pet.dodgePct = 0;
            PetCombatDamageHandler.applyMobHitToPet(z, master, mob, 1000L, tSoc);
            check((50_000L - master.pet.hp) == 1400L, "Đệ Sôcôla +40% phải nhận 1400 dame từ 1000 baseAtk");

            SkillCastDispatcher.handleUseSkill(caster, 0, 47, 1, petId);
            PetCombatDamageHandler.clearAllPetBuffsBeforeFusionLocked(z, master);
            check(master.pet.socolaUntilMs == 0L && master.pet.socolaBonusPct == 0 && master.pet.bindUntilMs == 0L
                && caster.holdingTroiUntilMs == 0L, "Trước Hợp thể xóa sạch CC & cắt dây Trói");
            master.pet.sleepUntilMs = tSoc + 5000L; master.pet.blindUntilMs = tSoc + 5000L;
            PetCombatDamageHandler.handlePetKilledByEnemy(z, master, tSoc, null);
            check(master.pet.sleepUntilMs == 0L && master.pet.blindUntilMs == 0L, "Đệ chết phải dọn sạch CC");
        } finally { rt.state = oldSt; rt.actor.pkType = oldPk; rt.actor.hp = oldHp; rt.actor.mapId = oldMap; rt.actor.zoneId = oldZone; rt.actor.x = oldBx; rt.actor.y = oldBy; z.players.remove(master); z.players.remove(caster); z.players.remove(ally); z.mobs.clear(); z.mobs.addAll(savedMobs); }
    }

    private static void verifyRevive60sAndLineCaps(Path root) throws Exception {
        check(PetManager.PET_REVIVE_DELAY_MS == 60_000L, "PET_REVIVE_DELAY_MS phải là 60_000L");
        PlayerAccount p = mkMaster(9508, "ReviveMaster", 1, 11, 4); PetManager.grantOrReplaceDisciple(p, false, false);
        GameWorld.ZoneInstance z = GameWorld.getZone(11, 4); long t0 = System.currentTimeMillis();
        try {
            z.players.add(p); p.pet.status = 0; p.pet.hp = 0L; PetCombatDamageHandler.handlePetKilledByEnemy(z, p, t0, null);
            check(p.pet.reviveAtMs == t0 + 60_000L, "handlePetKilledByEnemy đặt hồi sinh +60_000L");
            PetManager.tickPlayerPet(z, p, t0 + 30_000L, 1L); check(p.pet.hp == 0L, "Ngoài map 30s chưa hồi sinh");
            PetManager.tickPlayerPet(z, p, t0 + 60_000L, 2L); check(p.pet.hp == p.pet.maxHp && p.pet.reviveAtMs == 0L, "Ngoài map đủ 60s phải tự hồi sinh");
            p.hp = 0L; p.pet.hp = 0L; PetCombatDamageHandler.handlePetKilledByEnemy(z, p, t0 + 100_000L, null);
            PetManager.tickPlayerPet(z, p, t0 + 160_000L, 3L); check(p.pet.hp == 0L && p.pet.reviveAtMs == t0 + 160_000L, "Cả Sư phụ & Đệ chết ở mốc 60s giữ Đệ chưa hồi sinh");
            p.hp = p.maxHp; PetManager.tickPlayerPet(z, p, t0 + 160_100L, 4L); check(p.pet.hp == p.pet.maxHp && p.pet.reviveAtMs == 0L, "Khi master.hp > 0L Đệ phải hồi sinh ngay");
            p.pet.status = 3; p.pet.hp = 0L; p.pet.reviveAtMs = 0L; PetManager.tickPlayerPet(null, p, t0, 5L);
            check(p.pet.reviveAtMs == t0 + 60_000L, "Về nhà khi chết đặt hồi sinh +60_000L");
            PetManager.tickPlayerPet(null, p, t0 + 30_000L, 6L); check(p.pet.hp == 0L, "Về nhà 30s chưa hồi sinh");
            PetManager.tickPlayerPet(null, p, t0 + 60_000L, 7L); check(p.pet.hp == p.pet.maxHp && p.pet.reviveAtMs == 0L, "Về nhà đủ 60s phải tự hồi sinh");
        } finally { z.players.remove(p); }

        Path srvDir = root.resolve("Server/src/tlr/server");
        for (String fn : new String[]{"PetAiLoopService.java", "PetMovementHelper.java", "PetCombatDamageHandler.java",
                "PetZoneSyncService.java", "PetManager.java", "PetFusionSmokeTest.java", "PetAiParitySmokeTest.java"}) {
            long lines = Files.readAllLines(srvDir.resolve(fn), StandardCharsets.UTF_8).size();
            check(lines <= 400, fn + " vượt trần 400 dòng: " + lines);
        }
        check(Files.readAllLines(srvDir.resolve("PlayerAccount.java"), StandardCharsets.UTF_8).size() <= 1800, "PlayerAccount vượt 1800 dòng");
        check(Files.readAllLines(srvDir.resolve("GameWorld.java"), StandardCharsets.UTF_8).size() <= 699, "GameWorld vượt 699 dòng");
    }
}
