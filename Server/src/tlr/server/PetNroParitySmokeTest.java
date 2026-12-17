package tlr.server;

import com.esotericsoftware.kryonet.Connection;
import java.io.*;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;

/**
 * Smoke test khóa hồi quy toàn bộ Cụm 1 NRO Pet Parity (<= 400 dòng):
 * JSON HP/KI/Thể lực, Cô lập 3 chế độ Solo, TNSM theo cấp/đồ Đệ tử + #513,
 * #43 Đẻ trứng (MobMe) thật, Bỏ 50 Ngọc & giữ Rồng Thần, Đậu về nhà, Táo xanh #373,
 * Hợp thể + Potara rương + Kháng lạnh, Hồi 5s/30s & Boss/PvP Xuyên/Hút/Phản.
 */
public final class PetNroParitySmokeTest {
    private static int checks = 0;
    private PetNroParitySmokeTest() {}
    private static void check(boolean cond, String msg) { if (!cond) throw new IllegalStateException("PET_NRO_PARITY_SMOKE_FAIL: " + msg); checks++; }

    private static final class SentPkt { final int cmd; final byte[] data; SentPkt(int cmd, byte[] data) { this.cmd = cmd; this.data = data; } }
    private static final class RecordingConn extends Connection {
        final List<SentPkt> sent = Collections.synchronizedList(new ArrayList<>()); private Method mCmd, mData;
        @Override public boolean isConnected() { return true; }
        @Override public int sendTCP(Object obj) {
            try {
                if (mCmd == null) { Class<?> b = Class.forName("NetBridge"); mCmd = b.getMethod("getCmd", Object.class); mData = b.getMethod("getData", Object.class); }
                sent.add(new SentPkt(((Byte) mCmd.invoke(null, obj)) & 0xFF, Optional.ofNullable((byte[]) mData.invoke(null, obj)).orElse(new byte[0])));
            } catch (Exception e) { throw new RuntimeException(e); } return 1;
        }
        int indexOfCmdSub(int cmd, int sub) { synchronized (sent) { for (int i = 0; i < sent.size(); i++) { SentPkt p = sent.get(i); if (p.cmd == cmd && (sub < 0 || (p.data.length > 0 && (p.data[0] & 0xFF) == sub))) return i; } } return -1; }
        boolean hasCmd92Sub(int sub) { return indexOfCmdSub(92, sub) >= 0; }
    }

    private static PlayerAccount mkMaster(int pid, String name, int cls, int mapId, int zoneId) {
        PlayerAccount p = new PlayerAccount(); p.username = "__smoke_nro_pet_" + pid + "__"; p.initCharacter(name, cls);
        p.playerId = pid; p.mapId = mapId; p.zoneId = zoneId; p.level = 80; p.hasCharacter = true;
        p.recalcStats(true); p.hp = p.maxHp; p.mp = p.maxMp; return p;
    }

    private static GameWorld.LiveMob mkMob(int id, int tpl, int lv, float x, float y, long hp) {
        GameWorld.LiveMob m = new GameWorld.LiveMob(); m.mobId = id; m.templateId = tpl; m.level = lv; m.x = x; m.y = y; m.baseMaxHp = hp; m.maxHp = hp; m.hp = hp; return m;
    }

    public static int runAll(Path root) throws Exception {
        checks = 0;
        verifyJsonHpMpStaminaRoundTrip();
        verifySoloModeIsolationAcrossAllThreeModes();
        verifySelfTiemNangAndRealMobMe43();
        verifyRemove50GemSkillAndKeepShenron();
        verifyBeanHomeAndGreenApple373();
        verifyFusionRulesDeadUnfuseLevelUpPotaraAndCold();
        verifyRegenAndBossPvpPierceLeechReflect();
        verifyV2BeamAndMeleeImpactDelaySync();
        verifyLineLimits(root);
        return checks;
    }

    private static void verifyJsonHpMpStaminaRoundTrip() throws Exception {
        Path tmp = Files.createTempDirectory("tlr_pet_json_"), prevDir = PlayerAccount.saveDir;
        try {
            PlayerAccount.saveDir = tmp;
            PlayerAccount p = mkMaster(9601, "JsonPetMaster", 4, 11, 0);
            PetManager.grantOrReplaceDisciple(p, false, false); p.pet.level = 15; PlayerAccount.recalcInlinePetStats(p.pet);
            p.pet.hp = 123L; p.pet.mp = 89L; p.pet.stamina = 42; p.saveImmediate();
            Path jf = tmp.resolve(p.username + ".json");
            PlayerAccount loaded = PlayerAccount.loadFromJson(jf);
            check(loaded != null && loaded.pet.exists && loaded.pet.hp == 123L && loaded.pet.mp == 89L && loaded.pet.stamina == 42,
                "Lưu & đọc lại JSON phải giữ đúng pet hp/mp/stamina");
            String raw = Files.readString(jf, StandardCharsets.UTF_8).replaceAll("\\s*\"hp\":\\s*\\d+,", "").replaceAll("\\s*\"mp\":\\s*\\d+,", "").replaceAll("\\s*\"stamina\":\\s*\\d+,", "");
            Files.writeString(jf, raw, StandardCharsets.UTF_8);
            PlayerAccount legacy = PlayerAccount.loadFromJson(jf);
            check(legacy != null && legacy.pet.hp == legacy.pet.maxHp && legacy.pet.mp == legacy.pet.maxMp && legacy.pet.stamina == legacy.pet.maxStamina,
                "Save cũ thiếu hp/mp/stamina phải mặc định đầy bình");
            p.pet.hp = 0L; p.pet.mp = 0L; p.pet.stamina = 0; p.saveImmediate();
            PlayerAccount deadLoaded = PlayerAccount.loadFromJson(jf);
            check(deadLoaded != null && deadLoaded.pet.hp == 0L && deadLoaded.pet.reviveAtMs > System.currentTimeMillis(),
                "Save Pet chết (hp=0) phải giữ hp=0 và đặt reviveAtMs");
        } finally {
            PlayerAccount.saveDir = prevDir;
            try (var s = Files.walk(tmp)) { s.sorted(Comparator.reverseOrder()).forEach(f -> { try { Files.deleteIfExists(f); } catch (Exception ignored) {} }); }
        }
    }

    private static void verifySoloModeIsolationAcrossAllThreeModes() throws Exception {
        long now = System.currentTimeMillis();
        GameWorld.ZoneInstance z17 = GameWorld.getZone(17, 0); DataMain.MapDef md17 = DataMain.MAPS.get(17);
        float surf17 = md17 != null ? (md17.findGroundY(800f) + 68f) : 300f;
        PlayerAccount p1 = mkMaster(9602, "SoloOne", 1, 17, 0), p2 = mkMaster(9603, "SoloTwo", 4, 17, 0);
        p1.conn = new RecordingConn(); p2.conn = new RecordingConn();
        p1.x = 800f; p1.y = surf17; p2.x = 840f; p2.y = surf17; p1.pkType = 3; p2.pkType = 3;
        PetManager.grantOrReplaceDisciple(p1, false, false);
        p1.pet.status = 1; p1.pet.level = 40; p1.pet.nroDameg = 1000L; PlayerAccount.recalcInlinePetStats(p1.pet);
        p1.pet.hp = p1.pet.maxHp; p1.pet.mp = p1.pet.maxMp; p1.pet.x = 810f; p1.pet.y = surf17;
        GameWorld.LiveMob mob = mkMob(89601, 1, 1, 825f, surf17, 500_000L);
        List<GameWorld.LiveMob> savedMobs = new ArrayList<>(z17.mobs); z17.mobs.clear();
        try {
            z17.players.add(p1); z17.players.add(p2); z17.mobs.add(mob);
            BossAiManager.BossRuntime duelRt = PrivateDuelBossManager.trySpawnPrivateDuel(p1, PrivateDuelBossManager.BOSS_YAJIROBE);
            check(duelRt != null && PetNroParityHelper.isMasterInSoloMode(z17, p1, now), "Boss 1v1 phải bật solo mode");
            assertPetIdleAndImmune(z17, p1, p2, mob, duelRt, now);
            PrivateDuelBossManager.despawnByOwner(p1.playerId);

            PlayerPvpDuelManager.resetForTest();
            ByteArrayOutputStream b0 = new ByteArrayOutputStream(), b1 = new ByteArrayOutputStream();
            try (DataOutputStream d0 = new DataOutputStream(b0); DataOutputStream d1 = new DataOutputStream(b1)) { d0.writeByte(0); d0.writeInt(p2.playerId); d1.writeByte(1); d1.writeInt(p1.playerId); }
            PlayerPvpDuelManager.handleCmd7At(p1, new DataInputStream(new ByteArrayInputStream(b0.toByteArray())), now);
            PlayerPvpDuelManager.handleCmd7At(p2, new DataInputStream(new ByteArrayInputStream(b1.toByteArray())), now + 10L);
            check(PlayerPvpDuelManager.isInActiveDuel(p1.playerId) && PetNroParityHelper.isMasterInSoloMode(z17, p1, now + 20L), "PvP 1v1 phải bật solo mode");
            assertPetIdleAndImmune(z17, p1, p2, mob, null, now + 30L);
            PlayerPvpDuelManager.resetForTest();

            GameWorld.ZoneInstance z35 = GameWorld.getZone(35, 0);
            p1.mapId = 35; p1.zoneId = 0; p1.pkType = 0; z17.players.remove(p1); z35.players.add(p1);
            try {
                BossAiManager.BossRuntime arenaRt = MartialArtsArenaManager.startArenaMatch(p1, 1);
                check(arenaRt != null && PetNroParityHelper.isMasterInSoloMode(z35, p1, now + 40L), "ĐHVT phải bật solo mode");
                assertPetIdleAndImmune(z35, p1, p2, mob, arenaRt, now + 50L);
            } finally { MartialArtsArenaManager.resetAllForTest(); z35.players.remove(p1); }
        } finally {
            PrivateDuelBossManager.despawnByOwner(p1.playerId); PlayerPvpDuelManager.resetForTest(); MartialArtsArenaManager.resetAllForTest();
            z17.players.remove(p1); z17.players.remove(p2); z17.mobs.clear(); z17.mobs.addAll(savedMobs);
        }
    }

    private static void assertPetIdleAndImmune(GameWorld.ZoneInstance z, PlayerAccount p1, PlayerAccount p2,
                                               GameWorld.LiveMob mob, BossAiManager.BossRuntime rt, long now) {
        long mobHp0 = mob.hp, petHp0 = p1.pet.hp; float petX0 = p1.pet.x;
        p1.pet.lastAttackMs = 0L; p1.pet.lastIdleMoveMs = 0L;
        PetAiLoopService.tickPlayerPet(z, p1, now, 1L);
        check(mob.hp == mobHp0 && Math.abs(p1.pet.x - petX0) < 0.01f, "Solo mode: Đệ phải đứng yên hoàn toàn");
        check(PetCombatDamageHandler.buildLivePetCombatant(p1) == null, "Solo mode: buildLivePetCombatant phải trả null");
        PetCombatDamageHandler.applyMobHitToPet(z, p1, mob, 1000L, now);
        check(p1.pet.hp == petHp0, "Solo mode: Quái không được gây sát thương Đệ");
        if (rt != null) check(!PetCombatDamageHandler.applyBossSkillDamageToPet(z, p1, rt, 1000L, now) && p1.pet.hp == petHp0, "Solo mode: Boss không được đánh Đệ");
        check(!PetCombatDamageHandler.applyPvpCcToPet(z, p2, p1, 47, 5000, 0, now) && p1.pet.bindUntilMs == 0L, "Solo mode: PvP không được CC Đệ");
        check(!CombatDamageEngine.hasValidCombatTargetInRange(z, p2, 47, 7, 1, -p1.playerId), "Solo mode: hasValidCombatTargetInRange phải từ chối target Đệ");
    }

    private static void verifySelfTiemNangAndRealMobMe43() {
        long now = System.currentTimeMillis();
        GameWorld.ZoneInstance z = GameWorld.getZone(11, 4);
        PlayerAccount master = mkMaster(9604, "TnPetMaster", 3, 11, 4); RecordingConn rc = new RecordingConn(); master.conn = rc;
        PetManager.grantOrReplaceDisciple(master, false, false);
        master.level = 80; master.bonusExpPct = 200; master.pet.level = 10; master.pet.bonusExpPct = 0; master.pet.nroDameg = 500L;
        master.pet.status = 1; master.pet.skillSlots[0] = new int[]{38, 1}; master.pet.skillSlots[3] = new int[]{43, 1};
        PlayerAccount.recalcInlinePetStats(master.pet); master.pet.hp = master.pet.maxHp; master.pet.mp = master.pet.maxMp;
        GameWorld.LiveMob mob = mkMob(89602, 1, 10, 500f, 300f, 5_000_000L);
        try {
            z.players.add(master); z.mobs.add(mob);
            long tnBase = PetNroParityHelper.computePetSelfCombatTiemNang(master, mob, 1000L, now);
            check(tnBase == 1200L, "TNSM Đệ phải dùng pet.level & pet.bonusExpPct -> 1200 (got " + tnBase + ")");
            PlayerAccount.ItemInst expSoul = new PlayerAccount.ItemInst(458, 1); expSoul.options.add(new PlayerAccount.ItemOpt(117, 25));
            master.pet.bodyItems[8] = expSoul; PlayerAccount.recalcInlinePetStats(master.pet);
            check(master.pet.bonusExpPct == 25 && PetNroParityHelper.computePetSelfCombatTiemNang(master, mob, 1000L, now) == 1500L, "Trang bị Đệ +25% TNSM phải ra 1500");
            master.charmExpireMs.put(CharmShopManager.CHARM_DISCIPLE, now + 60_000L);
            check(PetNroParityHelper.computePetSelfCombatTiemNang(master, mob, 1000L, now) == 3000L, "Có Bùa Đệ Tử #513 phải x2 lên 3000");
            master.charmExpireMs.remove(CharmShopManager.CHARM_DISCIPLE);

            master.pet.bodyItems[8] = null; PlayerAccount.recalcInlinePetStats(master.pet); master.pet.crit = 0L; master.pet.mp = master.pet.maxMp;
            PetSkillCastExecutor.executePetSkillCast(z, master, 43, null, null, null, now);
            check(master.pet.mobMeUntilMs - now >= 119_000L && master.pet.mobMeUntilMs - now <= 121_000L && master.pet.mobMeLevel == 1, "#43 Lv.1 phải 120s & mobMeLevel=1");
            master.pet.skillSlots[3][1] = 7; master.pet.lastSkillUseMs.clear(); master.pet.mp = master.pet.maxMp;
            PetSkillCastExecutor.executePetSkillCast(z, master, 43, null, null, null, now + 100L);
            check(master.pet.mobMeUntilMs - (now + 100L) >= 239_000L && master.pet.mobMeUntilMs - (now + 100L) <= 241_000L && master.pet.mobMeLevel == 7, "#43 Lv.7 phải 240s & mobMeLevel=7");

            rc.sent.clear(); long mobHp0 = mob.hp;
            PetSkillCastExecutor.executePetSkillCast(z, master, 38, null, null, mob, now + 200L);
            DataMain.SkillLevelDef lv38 = DataMain.SKILLS.get(38).getLevel(1);
            int mainPct = (lv38 != null && lv38.damagePercent > 0) ? lv38.damagePercent : 120;
            long mainExpected = Math.max(1L, Math.round(master.pet.attack * (mainPct / 100.0)));
            long mobMeExpected = Math.max(1L, Math.round(master.pet.attack * (NroSkillPvpHelper.getMobMeDamagePct(7) / 100.0)));
            check((mobHp0 - mob.hp) == (mainExpected + mobMeExpected) && rc.hasCmd92Sub(96), "#43 MobMe phải bắn đòn 90% SĐ Đệ và gửi cmd=92 sub=96");

            PetAiLoopService.tickPlayerPet(z, master, master.pet.mobMeUntilMs + 10L, 1L);
            check(master.pet.mobMeUntilMs == 0L && master.pet.mobMeLevel == 0, "Hết hạn MobMe phải reset mobMeUntilMs & mobMeLevel");
        } finally { z.players.remove(master); z.mobs.remove(mob); }
    }

    private static void verifyRemove50GemSkillAndKeepShenron() throws Exception {
        PlayerAccount p = mkMaster(9605, "NoGemReroll", 1, 11, 0); p.gem = 500L;
        PetManager.grantOrReplaceDisciple(p, false, false);
        check(p.pet.skillSlots[1][0] == -1, "Lv.1 phải khóa Ô 2");
        PetManager.handlePetCommand(p, (byte) 1, new DataInputStream(new ByteArrayInputStream(new byte[0])));
        check(p.gem == 500L && p.pet.skillSlots[1][0] == -1, "cmd=100 sub=1 phải từ chối và KHÔNG trừ 50 Ngọc");
        String guide = PetProfileGrowthService.buildSkillUnlockGuide(p.pet);
        check(!guide.contains("50 Ngọc") && guide.contains("Điều ước Rồng Thần"), "Mô tả kỹ năng Đệ phải bỏ 50 Ngọc");

        DragonShenronManager.resetAllForTest(); p.pet.level = 30; PetProfileGrowthService.checkAutoUnlockSkillMilestones(p.pet);
        int prev1 = p.pet.skillSlots[1][0], prev2 = p.pet.skillSlots[2][0];
        p.pet.skillSlots[1][1] = 5; p.pet.skillSlots[2][1] = 4;
        for (int b = DragonShenronManager.BALL_MIN_ID; b <= DragonShenronManager.BALL_MAX_ID; b++) p.bagItems[b - DragonShenronManager.BALL_MIN_ID] = new PlayerAccount.ItemInst(b, 1);
        long now = System.currentTimeMillis();
        check(DragonShenronManager.trySummonFromBag(p, 0, now) && DragonShenronManager.handleWishMenuSelect(p, DragonShenronManager.WISH_OPTIONS[2], now + 100L), "Ước Rồng Thần đổi chiêu Đệ phải thành công");
        check(p.pet.skillSlots[1][0] != prev1 && p.pet.skillSlots[1][1] == 1 && p.pet.skillSlots[2][0] != prev2 && p.pet.skillSlots[2][1] == 1, "Rồng Thần phải đổi chiêu Ô 2 & 3 và reset về Lv.1");
        DragonShenronManager.resetAllForTest();
    }

    private static void verifyBeanHomeAndGreenApple373() {
        PlayerAccount p = mkMaster(9606, "BeanApple", 1, 11, 0);
        PetManager.grantOrReplaceDisciple(p, false, false);
        p.pet.status = 3; p.pet.hp = 0L; p.pet.mp = 10L; p.pet.stamina = 10;
        PetManager.onMasterEatSenzuBean(p);
        check(p.pet.hp == 0L && p.pet.mp == 10L && p.pet.stamina == 10, "Đệ Về nhà chết: Đậu thần KHÔNG hồi sinh Đệ");
        p.pet.hp = 100L; PetManager.onMasterEatSenzuBean(p);
        check(p.pet.hp == 100L && p.pet.mp == 10L && p.pet.stamina == 10, "Đệ Về nhà sống: Đậu thần KHÔNG hồi HP/KI/Thể lực Đệ");

        p.pet.status = 0; p.pet.hp = 0L; p.pet.stamina = 10; p.bagItems[0] = new PlayerAccount.ItemInst(373, 2);
        PetManager.tryHandlePetConsumable(p, 0, DataMain.ITEMS.get(373));
        check(p.pet.hp == 0L && p.pet.stamina == 10 && p.countItemInBag(373) == 2, "Táo xanh #373 khi Đệ chết phải từ chối và không trừ táo");
        p.pet.hp = 100L; p.pet.mp = 50L; p.pet.stamina = 10;
        PetManager.tryHandlePetConsumable(p, 0, DataMain.ITEMS.get(373));
        check(p.pet.stamina == p.pet.maxStamina && p.pet.hp == 100L && p.pet.mp == 50L && p.countItemInBag(373) == 1, "Táo xanh #373 CHỈ hồi 100% Thể lực, không hồi HP/KI");
    }

    private static void verifyFusionRulesDeadUnfuseLevelUpPotaraAndCold() {
        long now = System.currentTimeMillis();
        PlayerAccount p = mkMaster(9607, "FusionRule", 1, 52, 0);
        PetManager.grantOrReplaceDisciple(p, false, false);
        p.pet.bodyItems[4] = PlayerAccount.createStandardEquipItem(466);
        p.pet.status = 3; p.pet.stamina = 0; p.pet.hp = p.pet.maxHp;
        PetManager.changePetStatus(p, (byte) 4, false);
        check(p.pet.status == 4 && p.pet.fusionType == 1, "Cho phép Hợp thể khi Đệ Về nhà (status=3) & cạn Thể lực (0)");
        check(!ExtendedEquipManager.hasColdResist(p) && ExtendedEquipManager.isColdDebuffActive(p), "Cải trang kháng lạnh Đệ KHÔNG truyền kháng lạnh sang Sư phụ");

        long fusedMaxHp0 = p.maxHp;
        PetManager.addPetExp(null, p, DataMain.expForLevel(1));
        check(p.pet.level == 2 && p.maxHp > fusedMaxHp0, "Đệ lên cấp khi đang Hợp thể phải cập nhật ngay maxHp Sư phụ");

        p.hp = 0L; p.pet.fusionUntilMs = now - 10L;
        PetAiLoopService.tickPlayerPet(null, p, now, 1L);
        check(p.pet.status == 3 && p.pet.fusionType == 0 && p.hp == 0L, "Hết Lưỡng Long khi Sư phụ chết phải đưa Đệ Về nhà (status=3)");

        p.hp = p.maxHp; p.pet.status = 0; p.pet.luongLongCdUntilMs = 0L; p.blindUntilMs = now + 5000L;
        PetManager.performFusion(p, (byte) 1, now + PetManager.LUONG_LONG_DURATION_MS);
        check(p.pet.status == 0, "Sư phụ dính CC PvP phải chặn Hợp thể"); p.blindUntilMs = 0L;

        p.hp = 0L; PetManager.performFusion(p, (byte) 1, now + PetManager.LUONG_LONG_DURATION_MS); check(p.pet.status == 0, "Sư phụ chết phải chặn Hợp thể");
        p.hp = p.maxHp; p.pet.hp = 0L; PetManager.performFusion(p, (byte) 1, now + PetManager.LUONG_LONG_DURATION_MS); check(p.pet.status == 0, "Đệ chết phải chặn Hợp thể");

        p.pet.hp = p.pet.maxHp; p.bagItems[0] = new PlayerAccount.ItemInst(374, 1); Arrays.fill(p.boxItems, null);
        PetManager.tryHandlePetConsumable(p, 0, DataMain.ITEMS.get(374));
        check(p.pet.status == 4 && p.pet.fusionType == 2, "Bật Potara fusionType=2");
        BagEquipManager.handleInventoryAction(p, (byte) 6, 0, 0);
        check(p.bagItems[0] != null && p.bagItems[0].templateId == 374 && p.boxItems[0] == null, "Đang Potara phải chặn cất Potara #374 cuối cùng vào Rương (case 6)");
    }

    private static void verifyRegenAndBossPvpPierceLeechReflect() {
        long now = System.currentTimeMillis();
        GameWorld.ZoneInstance z = GameWorld.getZone(11, 4);
        PlayerAccount master = mkMaster(9608, "StatPetMaster", 1, 11, 4), pvpVic = mkMaster(9609, "PvpVictim", 4, 11, 4);
        PetManager.grantOrReplaceDisciple(master, false, false);
        master.pet.level = 40; master.pet.nroDameg = 500L; master.pet.status = 1; master.pet.crit = 0L;
        PlayerAccount.ItemInst regenGear = new PlayerAccount.ItemInst(458, 1);
        regenGear.options.add(new PlayerAccount.ItemOpt(20, 500)); regenGear.options.add(new PlayerAccount.ItemOpt(21, 300));
        regenGear.options.add(new PlayerAccount.ItemOpt(121, 10)); regenGear.options.add(new PlayerAccount.ItemOpt(122, 10));
        regenGear.options.add(new PlayerAccount.ItemOpt(119, 50)); regenGear.options.add(new PlayerAccount.ItemOpt(24, 20)); regenGear.options.add(new PlayerAccount.ItemOpt(25, 20));
        master.pet.bodyItems[8] = regenGear; PlayerAccount.recalcInlinePetStats(master.pet);
        check(master.pet.hpRegen == 500L && master.pet.mpRegen == 300L && master.pet.regen30sHpPct == 10 && master.pet.regen30sKiPct == 10 && master.pet.pierceMeleePct == 50,
            "recalcInlinePetStats phải lưu đủ hpRegen/mpRegen/regen30s/pierceMeleePct");
        try {
            z.players.add(master); z.players.add(pvpVic);
            master.pet.hp = 100L; master.pet.mp = 100L; master.pet.last30sRegenMs = now;
            PetNroParityHelper.tickPetMapRegen(z, master, master.pet, now + 1000L, 50L);
            check(master.pet.hp >= 600L && master.pet.mp >= 400L, "Nhịp 5s ngoài map phải cộng pet.hpRegen/mpRegen");
            long hpBefore30 = master.pet.hp;
            PetNroParityHelper.tickPetMapRegen(z, master, master.pet, now + 30_000L, 51L);
            check(master.pet.hp >= hpBefore30 + Math.round(master.pet.maxHp * 0.10), "Nhịp 30s ngoài map phải hồi regen30sHpPct/KiPct");

            WorldConfig.WorldBossSpec bSpec = new WorldConfig.WorldBossSpec(9902, 1, 0, "PierceBoss", 11, 500f, 50, 1000L, 5_000_000L, 15, null);
            PlayerAccount bActor = BossRuntime.createBossPlayerAccount(bSpec);
            bActor.playerId = BossRuntime.BOSS_PLAYER_ID_BASE + 9902; bActor.zoneId = 4; bActor.x = 500f; bActor.y = 300f; bActor.pkType = 3; bActor.hp = 5_000_000L;
            GameWorld.LiveMob bMob = mkMob(bActor.playerId, 1, 50, 500f, 300f, 5_000_000L);
            BossAiManager.BossRuntime rt = new BossAiManager.BossRuntime(bSpec, bActor, bMob);
            rt.state = BossRuntime.STATE_ACTIVE; rt.actor.blindUntilMs = now + 60_000L;
            master.pierceMeleePct = 0; master.leechHpPct = 0; master.hp = 100L; master.maxHp = 10_000L; master.pet.hp = 500L; master.pet.mp = 500L;
            long bossDealt = BossAiManager.applyPlayerHitToBoss(z, master, -master.playerId, rt, 10_000L, false, 0, now, 1, false);
            check(bossDealt == 9_250L && master.hp == 100L && master.pet.hp > 500L && master.pet.mp > 500L,
                "Đệ đánh Boss phải dùng piercePct của Đệ và hút HP/KI về Đệ (dealt=" + bossDealt + ")");
            RecordingConn bossRc = new RecordingConn(); master.conn = bossRc;
            synchronized (BossAiManager.BOSS_LOCK) { rt.state = BossRuntime.STATE_ACTIVE; rt.actor.pkType = 3; rt.actor.hp = 1L; }
            master.pet.mp = master.pet.maxMp; master.pet.lastSkillUseMs.clear();
            PetSkillCastExecutor.executePetSkillCast(z, master, 1, rt, null, null, now + 10L);
            waitUntil(400L, () -> bossRc.indexOfCmdSub(52, 5) >= 0);
            int idx18 = bossRc.indexOfCmdSub(18, -1), idx52 = bossRc.indexOfCmdSub(52, 5);
            check(idx18 >= 0 && idx52 > idx18 && rt.actor.hp == 0L, "Cận chiến #1 hạ Boss phải gửi cmd=18 trước cmd=52 sub=5 (idx18=" + idx18 + ", idx52=" + idx52 + ")");
            master.conn = null; master.pet.lastSkillUseMs.clear();

            pvpVic.defense = 1000L; pvpVic.dodgePct = 0; pvpVic.reflectPct = 20; pvpVic.hp = 50_000L; pvpVic.maxHp = 50_000L;
            master.pet.skillSlots[0] = new int[]{1, 1}; master.pet.hp = 5_000L; master.pet.crit = 0L;
            long petHpBeforeRefl = master.pet.hp;
            PetSkillCastExecutor.executePetSkillCast(z, master, 1, null, pvpVic, null, now);
            DataMain.SkillLevelDef lv1 = DataMain.SKILLS.get(1).getLevel(1);
            int pct1 = (lv1 != null && lv1.damagePercent > 0) ? lv1.damagePercent : 120;
            long expectedPvpDealt = Math.max(1L, Math.max(1L, Math.round(master.pet.attack * (pct1 / 100.0))) - 500L);
            long actualPvpDealt = 50_000L - pvpVic.hp, expectedRefl = Math.max(1L, (actualPvpDealt * 20L) / 100L);
            check(actualPvpDealt == expectedPvpDealt && master.pet.hp == petHpBeforeRefl - expectedRefl, "Đệ PvP phải xuyên giáp & phản ST về pet.hp");
        } finally { z.players.remove(master); z.players.remove(pvpVic); z.drops.clear(); }
    }

    private static long waitUntil(long maxMs, java.util.function.BooleanSupplier cond) {
        long t0 = System.currentTimeMillis();
        while (!cond.getAsBoolean() && System.currentTimeMillis() - t0 < maxMs) {
            try { Thread.sleep(15L); } catch (InterruptedException e) { Thread.currentThread().interrupt(); break; }
        }
        return System.currentTimeMillis() - t0;
    }

    private static void verifyV2BeamAndMeleeImpactDelaySync() throws Exception {
        int ePb = BasicAttackBeamSkills.computeV2BeamImpactDelayMs(33, 1, false, 0f, 0f, 30f, 0f);
        int eGnd5 = BasicAttackBeamSkills.computeV2BeamImpactDelayMs(33, 5, false, 0f, 0f, 100f, 0f);
        int eAir5 = BasicAttackBeamSkills.computeV2BeamImpactDelayMs(33, 5, true, 0f, 0f, 100f, 0f);
        int nGnd3 = BasicAttackBeamSkills.computeV2BeamImpactDelayMs(34, 3, false, 0f, 0f, 100f, 0f);
        int nAir3 = BasicAttackBeamSkills.computeV2BeamImpactDelayMs(34, 3, true, 0f, 0f, 100f, 0f);
        int xClose = BasicAttackBeamSkills.computeV2BeamImpactDelayMs(35, 1, false, 0f, 0f, 100f, 0f);
        int xFar = BasicAttackBeamSkills.computeV2BeamImpactDelayMs(35, 7, false, 0f, 0f, 700f, 0f);
        int xFarAir = BasicAttackBeamSkills.computeV2BeamImpactDelayMs(35, 7, true, 0f, 0f, 700f, 0f);
        check(ePb == 133 && eGnd5 == 453 && eAir5 == 253 && nGnd3 == 273 && nAir3 == 133, "Công thức #33/#34 đất/bay phải khớp V2SkillEngine");
        check(xClose == 173 && xClose < 260 && xFar == 760 && xFarAir == 580 && xFar > xClose, "Công thức #35 gần/xa đất/bay phải khớp V2SkillEngine");
        check(BasicAttackBeamSkills.computeV2BeamImpactDelayMs(33, 0, false, 0f, 0f, 100f, 0f) == ePb
                && BasicAttackBeamSkills.computeV2BeamImpactDelayMs(34, 99, true, 0f, 0f, 700f, 0f) == BasicAttackBeamSkills.computeV2BeamImpactDelayMs(34, 7, true, 0f, 0f, 700f, 0f), "Biên cấp 0/99");
        check(BasicAttackBeamSkills.computeV2BeamImpactDelayMs(33, 7, true, 0f, 0f, Float.NaN, 0f) == 273
                && BasicAttackBeamSkills.computeV2BeamImpactDelayMs(33, 7, true, 0f, 0f, Float.POSITIVE_INFINITY, 0f) == 273, "Chặn NaN/Infinity");

        long now = System.currentTimeMillis();
        GameWorld.ZoneInstance z = GameWorld.getZone(11, 4);
        PlayerAccount master = mkMaster(9610, "SyncMaster", 1, 11, 4), ally = mkMaster(9611, "SyncAlly", 3, 11, 4);
        master.level = 20; master.nroDameg = 120L; master.skills.put(33, 7); master.recalcStats(true); master.hp = master.maxHp; master.mp = master.maxMp;
        ally.level = 20; ally.recalcStats(true); ally.hp = ally.maxHp; ally.mp = ally.maxMp;
        master.x = 460f; master.y = 300f; ally.x = 700f; ally.y = 300f;
        master.conn = new RecordingConn(); ally.conn = new RecordingConn();
        PetManager.grantOrReplaceDisciple(master, false, false);
        master.pet.status = 0; master.pet.level = 20; master.pet.nroDameg = 100L; master.pet.crit = 0L;
        master.pet.lastAttackMs = now + 10_000L; master.pet.lastIdleMoveMs = now + 60_000L;
        master.pet.skillSlots[0] = new int[]{1, 1}; master.pet.skillSlots[1] = new int[]{35, 1}; master.pet.skillSlots[2] = new int[]{44, 1};
        PlayerAccount.recalcInlinePetStats(master.pet);
        master.pet.hp = master.pet.maxHp; master.pet.mp = master.pet.maxMp; master.pet.x = 430f; master.pet.y = 300f; master.pet.isFlying = false;
        GameWorld.LiveMob mob = mkMob(89610, 1, 20, 530f, 300f, 50_000_000L);
        ClanDataStore.setStoreDirForTest(null, true);
        try {
            z.players.add(master); z.players.add(ally); z.mobs.add(mob);
            master.gem = 500L; ClanManager.createClan(master, "ExpSyncClan", 1);
            ClanDataStore.ClanRecord clan = ClanManager.getPlayerClan(master);
            ClanJoinInviteService.requestJoinClan(ally, clan.id); ClanJoinInviteService.reviewJoinRequest(master, ally.playerId, true);

            master.exp = 0L; ally.exp = 0L;
            BasicAttackBeamSkills.tryExecute(z, master, 1, 1, 1, DataMain.SKILLS.get(1) != null ? DataMain.SKILLS.get(1).getLevel(1) : null, 100, 0L, 0, mob.mobId, now);
            check(master.exp > 0L && ally.exp > 0L, "Cận chiến #1 phải cộng Tiềm năng ngay (0ms) cho người đánh & đồng bang");
            master.exp = 0L; ally.exp = 0L; master.pet.exp = 0L;
            PetSkillCastExecutor.executePetSkillCast(z, master, 1, null, null, mob, now + 10L);
            check(master.pet.exp > 0L && master.exp > 0L && ally.exp > 0L, "Đệ cận chiến #1 phải cộng EXP ngay (0ms) cho Đệ, Sư phụ & đồng bang");

            int petCloseBeamMs = BasicAttackBeamSkills.computeV2BeamImpactDelayMs(35, 1, false, master.pet.x, master.pet.y, mob.x, mob.y);
            check(petCloseBeamMs > 0 && petCloseBeamMs < 260, "Đệ bắn #35 Lv.1 gần < 260ms (got " + petCloseBeamMs + ")");
            check(PetSkillCastExecutor.computePetSkillImpactDelayMs(44, 1, false, 0f, 0f, 50f, 0f) == 220
                    && PetSkillCastExecutor.computePetSkillImpactDelayMs(40, 1, false, 0f, 0f, 50f, 0f) == 240
                    && PetSkillCastExecutor.computePetSkillImpactDelayMs(1, 1, false, 0f, 0f, 50f, 0f) == 0
                    && PetSkillCastExecutor.computePetSkillImpactDelayMs(35, 1, false, 430f, 300f, 530f, 300f) == petCloseBeamMs, "Delay 44/40/1/35");
            master.exp = 0L; ally.exp = 0L; master.pet.exp = 0L;
            PetSkillCastExecutor.executePetSkillCast(z, master, 35, null, null, mob, now + 20L);
            long elapsed35 = waitUntil(450L, () -> { synchronized (master) { return master.pet.exp > 0L && master.exp > 0L && ally.exp > 0L; } });
            synchronized (master) { check(master.pet.exp > 0L && master.exp > 0L && ally.exp > 0L && elapsed35 < 440L, "Đệ #35 gần < 440ms (elapsed=" + elapsed35 + ")"); }

            master.exp = 0L; ally.exp = 0L; master.pet.exp = 0L;
            PetSkillCastExecutor.executePetSkillCast(z, master, 35, null, null, mob, now + 30L);
            z.players.remove(master);
            Thread.sleep(petCloseBeamMs + 90L);
            synchronized (master) { check(master.pet.exp == 0L && master.exp == 0L && ally.exp == 0L, "Rời khu/disconnect trước khi nổ đòn Đệ không cộng EXP"); }
            z.players.add(master);
            master.exp = 0L; ally.exp = 0L; master.pet.exp = 0L;
            PetSkillCastExecutor.executePetSkillCast(z, master, 44, null, null, mob, now + 40L);
            check(master.pet.exp == 0L, "Đệ #44 không cộng EXP ở 0ms");
            long elapsed44 = waitUntil(480L, () -> { synchronized (master) { return master.pet.exp > 0L && master.exp > 0L && ally.exp > 0L; } });
            synchronized (master) { check(master.pet.exp > 0L && master.exp > 0L && ally.exp > 0L && elapsed44 < 460L, "Đệ #44 sau ~220ms (elapsed=" + elapsed44 + ")"); }
            master.exp = 0L; ally.exp = 0L; master.isFlying = true;
            BasicAttackBeamSkills.tryExecute(z, master, 33, 7, 7, DataMain.SKILLS.get(33).getLevel(7), 180, 0L, 0, mob.mobId, now + 50L);
            check(master.exp == 0L, "Player #33 Lv.7 bay không cộng EXP ở 0ms");
            long elapsed33 = waitUntil(520L, () -> master.exp > 0L && ally.exp > 0L);
            check(master.exp > 0L && ally.exp > 0L && elapsed33 < 500L, "Player #33 Lv.7 bay gần sau ~273ms (<500ms, elapsed=" + elapsed33 + ")");
            master.exp = 0L; ally.exp = 0L; master.pet.exp = 0L;
            synchronized (master) { PetSkillCastExecutor.executePetSkillCast(z, master, 1, null, null, mob, now + 60L); }
            long elapsedLock = waitUntil(350L, () -> ally.exp > 0L);
            check(master.pet.exp > 0L && master.exp > 0L && ally.exp > 0L, "Giữ lock master gọi #1 vẫn an toàn & chia EXP (elapsed=" + elapsedLock + ")");
        } finally { z.players.remove(master); z.players.remove(ally); z.mobs.remove(mob); ClanDataStore.setStoreDirForTest(null, false); ClanDataStore.loadAll(); }
    }

    private static void verifyLineLimits(Path root) throws Exception {
        Path srv = root.resolve("Server/src/tlr/server");
        check(Files.readAllLines(srv.resolve("PlayerAccount.java"), StandardCharsets.UTF_8).size() <= 1800, "PlayerAccount <= 1800");
        check(Files.readAllLines(srv.resolve("PetNroParityHelper.java"), StandardCharsets.UTF_8).size() <= 380, "PetNroParityHelper <= 380");
        for (String fn : new String[]{"PetAiLoopService.java", "PetItemGearFusionService.java", "PetSkillCastExecutor.java",
                "PetProfileGrowthService.java", "PetStatusCommandService.java", "PetCombatDamageHandler.java",
                "PetZoneSyncService.java", "BossDamagePassiveHandler.java", "BasicAttackBeamSkills.java", "PetNroParitySmokeTest.java"}) {
            check(Files.readAllLines(srv.resolve(fn), StandardCharsets.UTF_8).size() <= 400, fn + " vượt 400 dòng");
        }
    }
}
