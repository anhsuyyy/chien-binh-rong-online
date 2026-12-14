package tlr.server;

import com.esotericsoftware.kryonet.Connection;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;

/**
 * Smoke test chuẩn hóa AI Đệ tử NRO: 130px/175px, chống rớt mép bục, chưởng đất 800px/460px,
 * Bảo vệ cố định trước #513, đứng yên khi Sư phụ chết, Auto Đậu hết thể lực, Né/Phản ST, PvP CC (#3/#42/#47/#45) & hồi sinh 60s.
 */
public final class PetAiParitySmokeTest {
    private static int checks = 0;

    private PetAiParitySmokeTest() {}

    private static void check(boolean cond, String msg) {
        if (!cond) throw new IllegalStateException("PET_AI_PARITY_SMOKE_FAIL: " + msg);
        checks++;
    }

    private static Connection onlineConn() {
        return new Connection() {
            @Override public boolean isConnected() { return true; }
            @Override public int sendTCP(Object obj) { return 1; }
        };
    }

    private static PlayerAccount mkMaster(int pid, String name, int cls, int mapId, int zoneId) {
        PlayerAccount p = new PlayerAccount();
        p.initCharacter(name, cls);
        p.playerId = pid; p.mapId = mapId; p.zoneId = zoneId; p.level = 80; p.hasCharacter = true;
        p.recalcStats(true);
        return p;
    }

    private static GameWorld.LiveMob mkMob(int mobId, int tplId, int lv, float x, float y, long hp) {
        GameWorld.LiveMob m = new GameWorld.LiveMob();
        m.mobId = mobId; m.templateId = tplId; m.level = lv; m.x = x; m.y = y; m.hp = hp; m.maxHp = hp;
        return m;
    }

    private static Path resolveRepoRoot() {
        Path p = Paths.get(".").toAbsolutePath().normalize();
        if (Files.isDirectory(p.resolve("Server/src/tlr/server"))) return p;
        if (p.getParent() != null && Files.isDirectory(p.getParent().resolve("Server/src/tlr/server"))) return p.getParent();
        return p;
    }

    public static int runAll() throws Exception {
        return runAll(resolveRepoRoot());
    }

    public static int runAll(Path root) throws Exception {
        checks = 0;
        verifyFollowDistanceAndAntiDrop();
        verifyBeam800GroundShotAndNoCdCreep();
        verifyProtectFixedRadiusAndMasterDeadStop();
        verifyAutoBeanStaminaDodgeAndReflect();
        verifyPvpCrowdControlOnPet();
        verifyRevive60sAndLineCaps(root);
        return checks;
    }

    private static void verifyFollowDistanceAndAntiDrop() {
        PlayerAccount p = mkMaster(9501, "FollowMaster", 4, 11, 8);
        PetManager.grantOrReplaceDisciple(p, false, false);
        GameWorld.ZoneInstance z = GameWorld.getZone(11, 8);
        DataMain.MapDef md11 = DataMain.MAPS.get(11);
        float surfY = md11 != null ? (md11.findSurfaceBelow(900f, 750f) + 68f) : WorldConfig.homeSpawnYForClass(4);
        p.x = 900f; p.y = surfY; p.isFlying = false;
        p.pet.status = 0; p.pet.hp = p.pet.maxHp;
        try {
            z.players.add(p);
            PetZoneSyncService.spawnPetInZone(z, p);
            check(Math.abs(p.x - p.pet.x) >= 110f && Math.abs(p.x - p.pet.x) <= 155f && !p.pet.isFlying,
                "Spawn Đệ phải đứng cách Sư phụ ~130px (>=110px) trên mặt đất, actual dx=" + Math.abs(p.x - p.pet.x));

            long now = System.currentTimeMillis();
            p.pet.x = p.x - 160f; p.pet.y = surfY; p.pet.lastIdleMoveMs = now + 50_000L; p.pet.lastAttackMs = 0L;
            PetManager.tickPlayerPet(z, p, now, 1L);
            check(Math.abs(p.pet.x - (p.x - 160f)) < 0.5f, "Trong ngưỡng 175px không được chạy díu vào Sư phụ");

            p.pet.x = p.x - 210f; p.pet.lastTeleportMs = now;
            PetManager.tickPlayerPet(z, p, now + 100L, 2L);
            check(p.pet.x > p.x - 210f && !p.pet.isFlying, "Ngoài 175px khi Sư phụ ở đất phải chạy bộ theo");
        } finally {
            z.players.remove(p);
        }

        // Bục cao hẹp chống rớt sàn đáy
        DataMain.MapDef ledgeMap = new DataMain.MapDef();
        ledgeMap.pixelW = 2400; ledgeMap.pixelH = 1200;
        DataMain.BoundRect floor = new DataMain.BoundRect();
        floor.type = 0; floor.oneWay = false; floor.cx = 1200f; floor.cy = 100f; floor.w = 2400f; floor.h = 40f;
        DataMain.BoundRect ledge = new DataMain.BoundRect();
        ledge.type = 0; ledge.oneWay = true; ledge.cx = 1000f; ledge.cy = 420f; ledge.w = 240f; ledge.h = 20f;
        ledgeMap.bounds.add(floor); ledgeMap.bounds.add(ledge); // ledge top=430 (surfY=498), floor top=120 (surfY=188)

        p.x = 940f; p.y = 498f; p.isFlying = false;
        float safeX = PetMovementHelper.resolveSafeFollowX(ledgeMap, p, -1, 130f);
        float safeSurf = ledgeMap.findSurfaceBelow(safeX, p.y + 60f) + 68f;
        check(Math.abs(safeX - 1070f) < 1f && Math.abs(safeSurf - 498f) < 1f,
            "Sát mép trái bục cao phải tự đảo sang phải giữ bục, actual=" + safeX + " surf=" + safeSurf);

        ledge.w = 40f; // [980..1020] (+25px margin -> [955..1045]) quá hẹp cho ±130 lẫn ±65 -> fallback về tâm master.x
        p.x = 1000f; p.y = 498f;
        float narrowX = PetMovementHelper.resolveSafeFollowX(ledgeMap, p, -1, 130f);
        float narrowSurf = ledgeMap.findSurfaceBelow(narrowX, p.y + 60f) + 68f;
        check(Math.abs(narrowX - 1000f) < 1f && Math.abs(narrowSurf - 498f) < 1f,
            "Bục siêu hẹp phải fallback giữ nguyên trên bục không rớt đáy, actual=" + narrowX);
    }

    private static void verifyBeam800GroundShotAndNoCdCreep() {
        PlayerAccount p = mkMaster(9502, "BeamMaster", 4, 11, 8);
        PetManager.grantOrReplaceDisciple(p, false, false);
        GameWorld.ZoneInstance z = GameWorld.getZone(11, 8);
        List<GameWorld.LiveMob> savedMobs = new ArrayList<>(z.mobs);
        z.mobs.clear();
        DataMain.MapDef md11 = DataMain.MAPS.get(11);
        float surfY = md11 != null ? (md11.findSurfaceBelow(600f, 750f) + 68f) : WorldConfig.homeSpawnYForClass(4);
        p.x = 500f; p.y = surfY; p.isFlying = false;
        p.pet.status = 1; p.pet.level = 30; p.pet.nroDameg = 500L; PlayerAccount.recalcInlinePetStats(p.pet);
        p.pet.hp = p.pet.maxHp; p.pet.mp = p.pet.maxMp;
        p.pet.x = 500f; p.pet.y = surfY; p.pet.isFlying = true;
        p.pet.skillSlots[0] = new int[]{1, 1}; p.pet.skillSlots[1] = new int[]{33, 1}; p.pet.skillSlots[2] = new int[]{44, 1};
        GameWorld.LiveMob flyMob = mkMob(89501, 6, 10, 1200f, surfY + 260f, 500_000L);
        long t0 = System.currentTimeMillis();
        try {
            z.players.add(p); z.mobs.add(flyMob);
            PetManager.tickPlayerPet(z, p, t0, 1L);
            check(flyMob.hp < 500_000L && Long.valueOf(t0).equals(p.pet.lastSkillUseMs.get(33))
                && !p.pet.isFlying && Math.abs(p.pet.x - 500f) < 1f,
                "Tầm ~747px (dy=260<=460) phải hạ đất (isFlying=false) bắn #33 chéo lên quái bay");

            // Trong 1.0s CD (sau animLock 620ms, trước 1000ms) PHẢI đứng yên, không nhích vào
            PetManager.tickPlayerPet(z, p, t0 + 700L, 2L);
            check(Math.abs(p.pet.x - 500f) < 1f && !p.pet.isFlying,
                "Đang hồi chiêu Chưởng 1.0s phải đứng yên tại chỗ, không nhích tới");

            // Quái bay xa > 800px nhưng dy <= 460px -> teleport đáp ĐẤT ở standoff ~520px
            flyMob.x = 1600f; p.pet.lastAttackMs = 0L; p.pet.lastTeleportMs = 0L;
            PetManager.tickPlayerPet(z, p, t0 + 2000L, 3L);
            check(p.pet.lastTeleportMs == t0 + 2000L && !p.pet.isFlying && Math.abs(flyMob.x - p.pet.x) <= 535f,
                "Teleport vào tầm chưởng quái bay (dy<=460) phải đáp đất ở ~520px, isFlying=" + p.pet.isFlying);
        } finally {
            z.players.remove(p); z.mobs.clear(); z.mobs.addAll(savedMobs);
        }
    }

    private static void verifyProtectFixedRadiusAndMasterDeadStop() {
        PlayerAccount p = mkMaster(9503, "LeashMaster", 1, 11, 8);
        PetManager.grantOrReplaceDisciple(p, false, false);
        GameWorld.ZoneInstance z = GameWorld.getZone(11, 8);
        List<GameWorld.LiveMob> savedMobs = new ArrayList<>(z.mobs);
        z.mobs.clear();
        DataMain.MapDef md11 = DataMain.MAPS.get(11);
        float surfY = md11 != null ? (md11.findSurfaceBelow(300f, 750f) + 68f) : WorldConfig.homeSpawnYForClass(1);
        p.x = 300f; p.y = surfY; p.pet.level = 30; p.pet.nroDameg = 500L; PlayerAccount.recalcInlinePetStats(p.pet);
        p.pet.hp = p.pet.maxHp; p.pet.mp = p.pet.maxMp;
        p.pet.skillSlots[0] = new int[]{39, 1}; p.pet.skillSlots[1] = new int[]{35, 1};
        GameWorld.LiveMob mob = mkMob(89502, 1, 10, 1900f, surfY, 500_000L);
        long now = System.currentTimeMillis();
        try {
            z.players.add(p); z.mobs.add(mob);
            p.charmExpireMs.put(CharmShopManager.CHARM_DISCIPLE, now + 60_000L);

            p.pet.status = 2; p.pet.x = 320f; p.pet.y = surfY; p.pet.lastAttackMs = 0L;
            PetManager.tickPlayerPet(z, p, now + 100L, 1L);
            check(mob.hp == 500_000L, "Bảo vệ (status=2) dù có Bùa #513 cũng KHÔNG được đánh quái xa 1600px");

            p.pet.x = 1000f; p.pet.lastTeleportMs = now;
            PetManager.tickPlayerPet(z, p, now + 200L, 2L);
            check(p.pet.x < 1000f, "Bảo vệ vượt leash 620px phải quay về Sư phụ kể cả khi có #513");

            mob.x = 800f; mob.y = md11 != null ? (md11.findSurfaceBelow(800f, 750f) + 68f) : surfY;
            p.pet.x = 550f; p.pet.y = mob.y; p.pet.lastAttackMs = 0L; p.pet.lastSkillUseMs.clear();
            PetManager.tickPlayerPet(z, p, now + 2000L, 3L);
            check(mob.hp < 500_000L, "Bảo vệ phải đánh được quái trong 560px (500px)");

            p.charmExpireMs.remove(CharmShopManager.CHARM_DISCIPLE);
            p.pet.status = 1; mob.hp = 500_000L; mob.x = 1520f;
            mob.y = md11 != null ? (md11.findSurfaceBelow(1520f, 750f) + 68f) : surfY;
            p.pet.x = 1350f; p.pet.y = mob.y; p.pet.mp = p.pet.maxMp; p.pet.lastAttackMs = 0L; p.pet.lastSkillUseMs.clear();
            PetManager.tickPlayerPet(z, p, now + 4000L, 4L);
            check(mob.hp < 500_000L, "Tấn công không bùa phải đánh được quái trong 1300px (1220px)");

            mob.hp = 500_000L; mob.x = 1850f;
            mob.y = md11 != null ? (md11.findSurfaceBelow(1850f, 750f) + 68f) : surfY;
            p.pet.x = 1350f; p.pet.y = mob.y; p.pet.mp = p.pet.maxMp; p.pet.lastAttackMs = 0L; p.pet.lastSkillUseMs.clear();
            PetManager.tickPlayerPet(z, p, now + 6000L, 5L);
            check(mob.hp == 500_000L, "Tấn công không bùa phải chặn quái ngoài 1300px (1550px)");

            p.charmExpireMs.put(CharmShopManager.CHARM_DISCIPLE, now + 60_000L);
            mob.x = 2100f; mob.y = md11 != null ? (md11.findSurfaceBelow(2100f, 750f) + 68f) : surfY;
            p.pet.x = 1950f; p.pet.y = mob.y; p.pet.mp = p.pet.maxMp; p.pet.lastAttackMs = 0L; p.pet.lastSkillUseMs.clear();
            PetManager.tickPlayerPet(z, p, now + 8000L, 6L);
            check(mob.hp < 500_000L, "Tấn công CÓ Bùa #513 phải đánh được quái 1800px (<= 2200px)");

            // Sư phụ chết -> Đệ đứng yên hoàn toàn (không đánh, không chạy, không moveIdle)
            p.hp = 0L; p.x = 1200f; p.pet.x = 500f; p.pet.y = surfY; p.pet.lastIdleMoveMs = 0L; p.pet.lastAttackMs = 0L;
            mob.x = 530f; mob.y = surfY; mob.hp = 500_000L;
            PetManager.tickPlayerPet(z, p, now + 10_000L, 7L);
            check(mob.hp == 500_000L && Math.abs(p.pet.x - 500f) < 0.5f && p.pet.lastTargetMobId == 0,
                "Khi Sư phụ chết (hp<=0), Đệ phải đứng yên hoàn toàn không đánh không moveIdle");
        } finally {
            z.players.remove(p); z.mobs.clear(); z.mobs.addAll(savedMobs);
        }
    }

    private static void verifyAutoBeanStaminaDodgeAndReflect() {
        PlayerAccount p = mkMaster(9504, "TankMaster", 1, 11, 8);
        PetManager.grantOrReplaceDisciple(p, false, false);
        GameWorld.ZoneInstance z = GameWorld.getZone(11, 8);
        p.conn = onlineConn();
        p.petAutoBean = true; p.lastServerAutoBeanMs = 0L;
        p.pet.status = 1; p.pet.hp = p.pet.maxHp; p.pet.mp = p.pet.maxMp; p.pet.stamina = 0;
        p.bagItems[0] = new PlayerAccount.ItemInst(193, 2);
        try {
            z.players.add(p);
            MobZoneAiLoop.tickWorld();
            check(p.pet.stamina == p.pet.maxStamina && p.countItemInBag(193) == 1,
                "petAutoBean phải tự cho ăn Đậu #193 khi pet.stamina <= 0 dù HP/KI đầy");
        } finally {
            z.players.remove(p);
        }

        long now = System.currentTimeMillis();
        GameWorld.LiveMob mob = mkMob(89503, 1, 1, 500f, 300f, 5_000L);
        p.pet.maxHp = 50_000L; p.pet.hp = 50_000L; p.pet.defense = 0L; p.pet.dodgePct = 100; p.pet.reflectPct = 0;
        PetCombatDamageHandler.applyMobHitToPet(z, p, mob, 1000L, now);
        check(p.pet.hp == 50_000L, "dodgePct=100 phải né hoàn toàn đòn quái (0 dame)");

        p.pet.dodgePct = 0; p.pet.reflectPct = 50;
        PetCombatDamageHandler.applyMobHitToPet(z, p, mob, 1000L, now);
        check(p.pet.hp == 49_000L && mob.hp == 4_500L,
            "reflectPct=50 khi nhận 1000 dame phải phản 500 về quái, actual mob.hp=" + mob.hp);

        mob.hp = 100L;
        PetCombatDamageHandler.applyMobHitToPet(z, p, mob, 1000L, now);
        check(mob.hp == 1L, "Phản ST không được giết chết quái (phải giữ m.hp >= 1L)");

        GameWorld.LiveMob straw = mkMob(89504, 20, 1, 500f, 300f, 10L);
        GameWorld.LiveMob dummy = mkMob(89505, 95, 1, 500f, 300f, 5000L);
        PetCombatDamageHandler.applyMobHitToPet(z, p, straw, 1000L, now);
        PetCombatDamageHandler.applyMobHitToPet(z, p, dummy, 1000L, now);
        check(straw.hp == 10L && dummy.hp == 5000L, "Không được phản ST lên Người rơm #20 hoặc Cọc gỗ #95");
    }

    private static void verifyPvpCrowdControlOnPet() throws Exception {
        PlayerAccount master = mkMaster(9505, "CcMaster", 1, 11, 8);
        PlayerAccount caster = mkMaster(9506, "CcCaster", 4, 11, 8);
        PlayerAccount ally = mkMaster(9507, "CcAlly", 1, 11, 8);
        PetManager.grantOrReplaceDisciple(master, false, false);
        GameWorld.ZoneInstance z = GameWorld.getZone(11, 8);
        List<GameWorld.LiveMob> savedMobs = new ArrayList<>(z.mobs);
        z.mobs.clear();
        DataMain.MapDef md11 = DataMain.MAPS.get(11);
        float surfY = md11 != null ? (md11.findSurfaceBelow(500f, 750f) + 68f) : WorldConfig.homeSpawnYForClass(1);
        master.x = 500f; master.y = surfY; master.pkType = 3;
        caster.x = 540f; caster.y = surfY; caster.pkType = 3; caster.stamina = 100; caster.mp = caster.maxMp;
        ally.x = 520f; ally.y = surfY; ally.pkType = 0; ally.stamina = 100; ally.mp = ally.maxMp;
        caster.skills.put(3, 7); caster.skills.put(42, 7); caster.skills.put(45, 7); caster.skills.put(47, 7);
        ally.skills.put(46, 7);
        master.pet.status = 1; master.pet.x = 510f; master.pet.y = surfY;
        master.pet.maxHp = 50_000L; master.pet.hp = 50_000L; master.pet.defense = 0L;
        GameWorld.LiveMob mob = mkMob(89506, 1, 1, 530f, surfY, 500_000L);
        final int petId = -master.playerId;
        long now = System.currentTimeMillis();
        try {
            z.players.add(master); z.players.add(caster); z.players.add(ally); z.mobs.add(mob);

            // Khiên chặn toàn bộ CC PvP
            master.pet.shieldUntilMs = now + 10_000L;
            EarthSkillExecutor.tryExecute(z, caster, 3, 7, 7, DataMain.SKILLS.get(3).getLevel(7), 0, 0L, 0, 0, now);
            SkillCastDispatcher.handleUseSkill(caster, 0, 42, 1, petId);
            SkillCastDispatcher.handleUseSkill(caster, 0, 47, 1, petId);
            SkillCastDispatcher.handleUseSkill(caster, 0, 45, 1, petId);
            check(master.pet.blindUntilMs == 0L && master.pet.sleepUntilMs == 0L
                && master.pet.bindUntilMs == 0L && caster.holdingTroiUntilMs == 0L,
                "Khiên NL #16 trên Đệ phải chặn toàn bộ #3/#42/#47/#45");
            master.pet.shieldUntilMs = 0L;

            // #3 TDHS: ngắt TTNL, khóa AI, hết hạn tự mở clientStunLocked
            master.pet.ttnlUntilMs = now + 5000L;
            EarthSkillExecutor.tryExecute(z, caster, 3, 7, 7, DataMain.SKILLS.get(3).getLevel(7), 0, 0L, 0, 0, now);
            check(master.pet.blindUntilMs > now && master.pet.clientStunLocked && master.pet.ttnlUntilMs == 0L,
                "#3 TDHS phải choáng Đệ, bật clientStunLocked và ngắt TTNL");
            PetManager.tickPlayerPet(z, master, now + 50L, 1L);
            check(mob.hp == 500_000L, "Đệ đang choáng #3 phải bị khóa AI không đánh quái");
            master.pet.blindUntilMs = now - 1L;
            PetManager.tickPlayerPet(z, master, now + 100L, 2L);
            check(!master.pet.clientStunLocked, "Hết #3 phải mở khóa clientStunLocked");

            // #42 Thôi miên: ngắt TTNL, khóa AI, ăn đòn quái đánh thức ngay
            caster.lastSkillUseMs.clear(); master.pet.ttnlUntilMs = now + 5000L;
            SkillCastDispatcher.handleUseSkill(caster, 0, 42, 1, petId);
            check(master.pet.sleepUntilMs > now && master.pet.ttnlUntilMs == 0L, "#42 phải ru ngủ Đệ & ngắt TTNL");
            PetManager.tickPlayerPet(z, master, System.currentTimeMillis(), 3L);
            check(mob.hp == 500_000L, "Đệ đang ngủ #42 phải bị khóa AI");
            PetCombatDamageHandler.applyMobHitToPet(z, master, mob, 100L, System.currentTimeMillis());
            check(master.pet.sleepUntilMs == 0L, "Đệ bị quái đánh trúng phải tỉnh dậy ngay (#42)");

            // #47 Trói: khóa AI + #46 Huýt sáo giải Trói + releaseCasterTroi giải Trói
            caster.lastSkillUseMs.clear(); master.pet.ttnlUntilMs = now + 5000L;
            SkillCastDispatcher.handleUseSkill(caster, 0, 47, 1, petId);
            check(master.pet.bindUntilMs > now && caster.holdingTroiTargetId == petId && master.pet.ttnlUntilMs == 0L,
                "#47 phải Trói Đệ, giữ dây holdingTroiTargetId=petId & ngắt TTNL");
            XaydaSkillExecutor.tryExecute(z, ally, 46, 7, 7, DataMain.SKILLS.get(46).getLevel(7), 0, 0L, 0, 0, System.currentTimeMillis());
            check(master.pet.bindUntilMs == 0L && caster.holdingTroiUntilMs == 0L, "#46 Huýt sáo phải giải Trói cho Đệ & cắt dây caster");

            caster.lastSkillUseMs.clear();
            SkillCastDispatcher.handleUseSkill(caster, 0, 47, 1, petId);
            GameWorld.releaseCasterTroi(caster);
            check(master.pet.bindUntilMs == 0L && caster.holdingTroiUntilMs == 0L, "releaseCasterTroi phải xóa bindUntilMs của Đệ");

            // #45 Sôcôla sau 320ms: khóa AI & tăng ST nhận vào, chết/hợp thể dọn sạch CC
            caster.lastSkillUseMs.clear();
            SkillCastDispatcher.handleUseSkill(caster, 0, 45, 1, petId);
            Thread.sleep(380L);
            long tSoc = System.currentTimeMillis();
            check(master.pet.socolaUntilMs > tSoc && master.pet.socolaBonusPct == 40, "#45 Lv.7 phải biến Sôcôla Đệ (+40% ST nhận)");
            PetManager.tickPlayerPet(z, master, tSoc, 4L);
            check(mob.hp == 500_000L, "Đệ dính #45 Sôcôla phải bị khóa AI");
            master.pet.maxHp = 50_000L; master.pet.hp = 50_000L;
            master.pet.defense = 0L; master.pet.dodgePct = 0;
            long hpPreSoc = master.pet.hp;
            PetCombatDamageHandler.applyMobHitToPet(z, master, mob, 1000L, tSoc);
            check((hpPreSoc - master.pet.hp) == 1400L, "Đệ bị Sôcôla +40% phải nhận 1400 dame từ 1000 baseAtk, actual=" + (hpPreSoc - master.pet.hp));

            SkillCastDispatcher.handleUseSkill(caster, 0, 47, 1, petId);
            PetCombatDamageHandler.clearAllPetBuffsBeforeFusionLocked(z, master);
            check(master.pet.socolaUntilMs == 0L && master.pet.socolaBonusPct == 0 && master.pet.bindUntilMs == 0L && caster.holdingTroiUntilMs == 0L,
                "Trước Hợp thể phải xóa sạch mọi CC & cắt dây Trói trên Đệ");
            master.pet.sleepUntilMs = tSoc + 5000L; master.pet.blindUntilMs = tSoc + 5000L;
            PetCombatDamageHandler.handlePetKilledByEnemy(z, master, tSoc, null);
            check(master.pet.sleepUntilMs == 0L && master.pet.blindUntilMs == 0L, "Đệ chết phải dọn sạch toàn bộ CC");
        } finally {
            z.players.remove(master); z.players.remove(caster); z.players.remove(ally);
            z.mobs.clear(); z.mobs.addAll(savedMobs);
        }
    }

    private static void verifyRevive60sAndLineCaps(Path root) throws Exception {
        check(PetManager.PET_REVIVE_DELAY_MS == 60_000L, "PET_REVIVE_DELAY_MS phải là 60_000L");
        PlayerAccount p = mkMaster(9508, "ReviveMaster", 1, 11, 8);
        PetManager.grantOrReplaceDisciple(p, false, false);
        GameWorld.ZoneInstance z = GameWorld.getZone(11, 8);
        long t0 = System.currentTimeMillis();
        try {
            z.players.add(p);
            p.pet.status = 0; p.pet.hp = 0L;
            PetCombatDamageHandler.handlePetKilledByEnemy(z, p, t0, null);
            check(p.pet.reviveAtMs == t0 + 60_000L, "handlePetKilledByEnemy phải đặt hồi sinh +60_000L");
            PetManager.tickPlayerPet(z, p, t0 + 30_000L, 1L);
            check(p.pet.hp == 0L, "Ngoài map ở mốc 30s Đệ chưa được hồi sinh");
            PetManager.tickPlayerPet(z, p, t0 + 60_000L, 2L);
            check(p.pet.hp == p.pet.maxHp && p.pet.reviveAtMs == 0L, "Ngoài map đủ 60s Đệ phải tự hồi sinh");

            p.pet.status = 3; p.pet.hp = 0L; p.pet.reviveAtMs = 0L;
            PetManager.tickPlayerPet(null, p, t0, 3L);
            check(p.pet.reviveAtMs == t0 + 60_000L, "Về nhà khi chết phải đặt hồi sinh +60_000L");
            PetManager.tickPlayerPet(null, p, t0 + 30_000L, 4L);
            check(p.pet.hp == 0L, "Về nhà ở mốc 30s chưa được hồi sinh");
            PetManager.tickPlayerPet(null, p, t0 + 60_000L, 5L);
            check(p.pet.hp == p.pet.maxHp && p.pet.reviveAtMs == 0L, "Về nhà đủ 60s phải tự hồi sinh");
        } finally {
            z.players.remove(p);
        }

        Path srvDir = root.resolve("Server/src/tlr/server");
        String[] max400 = {
            "PetAiLoopService.java", "PetMovementHelper.java", "PetCombatDamageHandler.java",
            "PetZoneSyncService.java", "PetManager.java", "PetFusionSmokeTest.java", "PetAiParitySmokeTest.java"
        };
        for (String fn : max400) {
            long lines = Files.readAllLines(srvDir.resolve(fn), StandardCharsets.UTF_8).size();
            check(lines <= 400, fn + " vượt trần 400 dòng: " + lines);
        }
        long paLines = Files.readAllLines(srvDir.resolve("PlayerAccount.java"), StandardCharsets.UTF_8).size();
        long gwLines = Files.readAllLines(srvDir.resolve("GameWorld.java"), StandardCharsets.UTF_8).size();
        check(paLines <= 1800, "PlayerAccount.java vượt trần 1800 dòng: " + paLines);
        check(gwLines <= 699, "GameWorld.java vượt trần 699 dòng: " + gwLines);
    }
}
