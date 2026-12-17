package tlr.server;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;

/**
 * Smoke test khóa hồi quy Hệ thống Đệ tử 6 ô (#458), Cộng điểm thủ công 5 chỉ số (cmd=100 sub=3),
 * Vá #466/#337, Hợp thể Lưỡng Long vs Potara, AI/Về nhà/Hợp thể bay về, Super Broly P2, Drop 20% Vampa P3 & Shop/TradeLock (<= 400 dòng).
 */
public final class PetFusionSmokeTest {
    private static int checks = 0;

    private PetFusionSmokeTest() {}

    private static void check(boolean cond, String msg) {
        if (!cond) throw new IllegalStateException("PET_FUSION_SMOKE_FAIL: " + msg);
        checks++;
    }

    private static PlayerAccount mkMaster(int pid, String name, int cls) {
        PlayerAccount p = new PlayerAccount();
        p.username = "__smoke_pet_" + pid + "__";
        p.initCharacter(name, cls);
        p.playerId = pid; p.mapId = 8; p.zoneId = 0; p.level = 80; p.hasCharacter = true;
        p.recalcStats(true);
        return p;
    }

    public static int verifyAll(Path root) throws Exception {
        checks = 0;
        verifyModulesAndFlags(root);
        verifySixEquipSlotsAndLegacyReconcile();
        verifyManualFiveStatAllocationAndWireParity();
        verifyItem466FixEgg337SkillsAndFusions();
        verifyPetHomeRegenAiCombatAndAsyncFusion();
        verifyBrolyP2FixVampaDrop20AndAntiSpamPrio2();
        verifyShopAndTradeLocks();
        verifyClientStaticParity(root);
        checks += PetAiParitySmokeTest.runAll() + PetNroParitySmokeTest.runAll(root);
        return checks;
    }

    private static void verifyModulesAndFlags(Path root) throws Exception {
        check(FeatureFlags.ENABLE_PETS && FeatureFlags.ENABLE_BROLY_BOSSES, "FeatureFlags phải bật cả ENABLE_PETS và ENABLE_BROLY_BOSSES");
        Path srvDir = root.resolve("Server/src/tlr/server");
        String[] petModules = {
            "PetManager.java", "PetProfileGrowthService.java", "PetZoneSyncService.java",
            "PetItemGearFusionService.java", "PetStatusCommandService.java",
            "PetCombatDamageHandler.java", "PetAiLoopService.java", "PetMovementHelper.java", "PetSkillCastExecutor.java"
        };
        for (String fn : petModules) {
            Path f = srvDir.resolve(fn);
            check(Files.isRegularFile(f), "Thiếu module Đệ tử: " + fn);
            long lines = Files.readAllLines(f, StandardCharsets.UTF_8).size();
            check(lines <= 400, fn + " vượt trần 400 dòng: " + lines);
        }
        long selfLines = Files.readAllLines(srvDir.resolve("PetFusionSmokeTest.java"), StandardCharsets.UTF_8).size();
        check(selfLines <= 400, "PetFusionSmokeTest.java vượt trần 400 dòng: " + selfLines);
    }

    private static void verifySixEquipSlotsAndLegacyReconcile() {
        check(Arrays.equals(PetManager.PET_STORAGE_SLOTS, new int[]{0, 1, 2, 3, 4, 8}), "PET_STORAGE_SLOTS phải đúng 6 ô {0,1,2,3,4,8}");
        PlayerAccount p = mkMaster(9401, "GearMaster", 1);
        PetManager.grantOrReplaceDisciple(p, false, false); p.pet.classId = 4; p.pet.level = 80;
        int[] validGear = {339, 340, 341, 342, 157, 458}, expectedSlots = {0, 1, 2, 3, 4, 8};
        for (int i = 0; i < validGear.length; i++) {
            p.bagItems[i] = PlayerAccount.createStandardEquipItem(validGear[i]);
            PetManager.handleEquipPetItem(p, i);
            check(p.pet.bodyItems[expectedSlots[i]] != null && p.pet.bodyItems[expectedSlots[i]].templateId == validGear[i],
                "Đệ tử Uub phải mặc được #" + validGear[i] + " vào ô " + expectedSlots[i]);
        }
        int[] rejectedGear = {17, 18, 343, 356, 176, 248, 213, 219};
        for (int i = 0; i < rejectedGear.length; i++) {
            p.bagItems[10 + i] = PlayerAccount.createStandardEquipItem(rejectedGear[i]);
            PetManager.handleEquipPetItem(p, 10 + i);
            check(p.bagItems[10 + i] != null && p.bagItems[10 + i].templateId == rejectedGear[i],
                "Đệ tử phải từ chối đồ không hợp lệ #" + rejectedGear[i]);
        }
        PetManager.handleUnequipPetItem(p, 5);
        check(p.pet.bodyItems[8] == null && p.countItemInBag(458) == 1, "Tháo UI slot 5 phải trả #458 về túi sư phụ");

        p.pet.bodyItems[0] = PlayerAccount.createStandardEquipItem(17); p.pet.bodyItems[5] = PlayerAccount.createStandardEquipItem(248);
        p.pet.bodyItems[6] = PlayerAccount.createStandardEquipItem(213); p.pet.bodyItems[7] = PlayerAccount.createStandardEquipItem(219);
        p.pet.bodyItems[8] = PlayerAccount.createStandardEquipItem(176);
        PetManager.sanitizeAndReconcileLoadedPet(p);
        check(p.pet.bodyItems[0] == null && p.pet.bodyItems[5] == null && p.pet.bodyItems[6] == null && p.pet.bodyItems[7] == null && p.pet.bodyItems[8] == null
            && p.countItemInBag(17) == 2 && p.countItemInBag(248) == 2 && p.countItemInBag(213) == 2 && p.countItemInBag(219) == 2 && p.countItemInBag(176) == 2,
            "sanitizeAndReconcileLoadedPet phải hoàn trả đồ Nhân vật ô 0 & đồ legacy ô 5/6/7/#176 không mất đồ");
    }

    private static void verifyManualFiveStatAllocationAndWireParity() throws Exception {
        PlayerAccount p = mkMaster(9402, "StatMaster", 4);
        PetManager.grantOrReplaceDisciple(p, false, false);
        check(p.pet.level == 1 && PlayerAccount.getPetFreeStatPoints(p.pet) == 10
            && p.pet.allocHpPts == 0 && p.pet.allocKiPts == 0 && p.pet.allocSdPts == 0
            && p.pet.allocDefPts == 0 && p.pet.allocCritPts == 0,
            "Đệ tử Lv.1 phải có 10 điểm tự do và 0 điểm đã cộng");

        PetManager.addPetExp(null, p, DataMain.expForLevel(1));
        check(p.pet.level == 2 && PlayerAccount.getPetFreeStatPoints(p.pet) == 20
            && p.pet.allocHpPts == 0 && p.pet.allocSdPts == 0,
            "Đệ tử lên Lv.2 phải có 20 điểm tự do và KHÔNG tự tiêu");

        int[][] upgrades = { {1, 5}, {2, 5}, {3, 5}, {4, 1}, {5, 1} };
        for (int[] u : upgrades) {
            ByteArrayOutputStream baos = new ByteArrayOutputStream(8);
            try (DataOutputStream dos = new DataOutputStream(baos)) {
                dos.writeInt(u[0] * 1000 + u[1]);
                dos.flush();
            }
            PetManager.handlePetCommand(p, (byte) 3, new DataInputStream(new ByteArrayInputStream(baos.toByteArray())));
        }
        check(p.pet.allocHpPts == 5 && p.pet.allocKiPts == 5 && p.pet.allocSdPts == 5
            && p.pet.allocCritPts == 1 && p.pet.allocDefPts == 1
            && p.pet.nroHpg == 2_800L && p.pet.nroMpg == 2_800L
            && p.pet.nroDameg == 140L && p.pet.nroDefg == 6 && p.pet.nroCritg == 3
            && PlayerAccount.getPetFreeStatPoints(p.pet) == 3,
            "Sai chỉ số gốc Đệ tử sau cộng điểm thủ công cmd=100 sub=3");

        PlayerAccount view = PetManager.buildPetAccountView(p, false);
        ByteArrayOutputStream wire = new ByteArrayOutputStream(256);
        try (DataOutputStream out = new DataOutputStream(wire)) {
            PacketWriter.writePlayerDataDivery(out, view, true, (byte) 0);
            out.flush();
        }
        try (DataInputStream dis = new DataInputStream(new ByteArrayInputStream(wire.toByteArray()))) {
            dis.readBoolean(); dis.readInt(); dis.readUTF(); dis.readUTF();
            for (int i = 0; i < 5; i++) dis.readInt();
            dis.readBoolean(); dis.readInt(); dis.readFloat(); dis.readFloat(); dis.readByte(); dis.readInt();
            dis.readLong(); dis.readLong();
            int freeSkillPts = dis.readInt();
            dis.readLong(); dis.readLong(); dis.readLong(); dis.readLong();
            dis.readInt(); dis.readInt(); dis.readInt();
            for (int i = 0; i < 14; i++) dis.readLong();
            long ax = dis.readLong(), ay = dis.readLong();
            int az = dis.readInt(), ba = dis.readInt();
            int[] bb = new int[6], bc = new int[6];
            for (int i = 1; i <= 5; i++) bb[i] = dis.readInt();
            for (int i = 1; i <= 5; i++) bc[i] = dis.readInt();
            check(freeSkillPts == 2 && ax == 3L && ay == 2_800L && az == 2_800 && ba == 140
                && bb[1] == 5 && bb[2] == 3 && bb[3] == 5 && bb[4] == 5 && bb[5] == 1
                && bc[1] == 6 && bc[2] == 1,
                "Wire cmd=100 lệch trường với PetStatUpgradeTab (ax/ay/az/ba/bb/bc)");
        }

        for (int badCode : new int[]{-5, 0, 1000, 9001}) PetManager.handleUpgradePetStat(p, badCode);
        check(p.pet.allocHpPts == 5 && p.pet.allocKiPts == 5 && p.pet.allocSdPts == 5
            && p.pet.allocCritPts == 1 && p.pet.allocDefPts == 1 && PlayerAccount.getPetFreeStatPoints(p.pet) == 3,
            "rawCode không hợp lệ không được cộng sai hoặc âm điểm");

        PetManager.performFusion(p, (byte) 2, 0L);
        long fusedHpBefore = p.maxHp;
        PetManager.handleUpgradePetStat(p, 1 * 1000 + 10);
        check(p.pet.allocHpPts == 8 && PlayerAccount.getPetFreeStatPoints(p.pet) == 0 && p.maxHp == fusedHpBefore + 1_200L,
            "Cộng điểm Đệ khi đang Hợp thể phải clamp điểm còn và cập nhật HP Master");
    }

    private static void verifyItem466FixEgg337SkillsAndFusions() {
        PlayerAccount p = mkMaster(9403, "FusionMaster", 1);
        PetManager.grantOrReplaceDisciple(p, false, false);
        p.pet.level = 9;
        p.bagItems[0] = PlayerAccount.createStandardEquipItem(466);
        boolean used466 = PetManager.tryHandlePetConsumable(p, 0, DataMain.ITEMS.get(466));
        check(!used466 && !p.pet.isElite && p.bagItems[0] != null && p.bagItems[0].templateId == 466, "#466 không được biến Đệ thành Ưu Tú");

        p.bagItems[1] = new PlayerAccount.ItemInst(337, 1);
        PetManager.tryHandlePetConsumable(p, 1, DataMain.ITEMS.get(337));
        check(!p.pet.isElite && p.countItemInBag(337) == 1, "Dùng #337 khi Đệ Lv.9 (<10) phải từ chối và giữ item");
        p.pet.level = 10;
        PetManager.tryHandlePetConsumable(p, 1, DataMain.ITEMS.get(337));
        check(p.pet.isElite && p.countItemInBag(337) == 0, "Dùng #337 khi Đệ Lv.10+ phải nâng Đệ Ưu Tú (#184..#186)");
        int eliteCharId = PetManager.getPetCharDataId(p.pet);
        check(eliteCharId >= 184 && eliteCharId <= 186, "Sai charDataId Đệ Ưu Tú: " + eliteCharId);

        int[][] pools = { PetProfileGrowthService.SLOT1_BEAM_POOL, PetProfileGrowthService.SLOT2_SPEC_POOL, PetProfileGrowthService.SLOT3_ULT_POOL };
        for (int[] pool : pools) {
            Set<Integer> seen = new HashSet<>();
            for (int r = 0; r < 180; r++) {
                int picked = PetProfileGrowthService.rollSkillFromPool(pool, pool[0]);
                check(picked != pool[0], "rollSkillFromPool không được trả lại excludeId");
                seen.add(picked);
            }
            check(seen.size() == 2, "rollSkillFromPool phải ra đều các chiêu còn lại");
            seen.clear();
            for (int r = 0; r < 240; r++) seen.add(PetProfileGrowthService.rollSkillFromPool(pool, -1));
            check(seen.size() == 3, "rollSkillFromPool phải có tỉ lệ 1/3 cho đủ 3 chiêu");
        }

        // Test 1-ngoặc % không nhân chéo khi Hợp thể: mặc #404 (+28%) cho Sư phụ, Đệ Ưu Tú +120%
        p.bodyItems[4] = PlayerAccount.createStandardEquipItem(404); p.recalcStats(true);
        long masterSoloHp = p.maxHp, petMaxHp = p.pet.maxHp, baseMasterCrit = p.crit, now = System.currentTimeMillis();
        p.pet.isMonkey = true; p.pet.monkeyUntilMs = now + 60_000L; p.pet.huytSaoUntilMs = now + 30_000L; p.pet.huytSaoHpBonusPct = 100; p.pet.shieldUntilMs = now + 30_000L; p.pet.ssjLevel = 3; PlayerAccount.recalcInlinePetStats(p.pet);
        p.bagItems[2] = new PlayerAccount.ItemInst(374, 1);
        PetManager.changePetStatus(p, (byte) 4, false);
        check(p.pet.status == 4 && p.pet.fusionType == 1 && p.pet.fusionUntilMs > now && !p.pet.isMonkey && p.pet.huytSaoUntilMs == 0L && p.pet.shieldUntilMs == 0L && p.pet.ssjLevel == 0, "Trước Hợp thể phải xóa hết buff Đệ tử");
        check(p.maxHp == masterSoloHp + Math.round(petMaxHp * 1.20) && p.crit == baseMasterCrit + p.pet.crit, "Hợp thể phải cộng đúng chỉ số chuẩn 120% của Đệ Ưu Tú");

        PetManager.tryHandlePetConsumable(p, 2, DataMain.ITEMS.get(374));
        check(p.pet.fusionType == 1, "Đang Lưỡng Long phải chặn dùng Potara #374");
        PetManager.changePetStatus(p, (byte) 4, false);
        check(p.pet.status == 0 && p.pet.luongLongCdUntilMs > now, "Tách Lưỡng Long phải đặt hồi chiêu 10 phút");
        PetManager.changePetStatus(p, (byte) 4, false);
        check(p.pet.status == 0, "Trong 10 phút hồi chiêu phải chặn Lưỡng Long lại");

        PetManager.tryHandlePetConsumable(p, 2, DataMain.ITEMS.get(374));
        check(p.pet.status == 4 && p.pet.fusionType == 2 && p.pet.fusionUntilMs == 0L, "Potara #374 phải bật fusionType=2 vĩnh viễn");
        ShopManager.handleShopSell(p, 2, (byte) 1); BagEquipManager.handleInventoryAction(p, (byte) 3, 2, 0);
        check(p.countItemInBag(374) == 1, "Đang Potara phải chặn bán & vứt #374 cuối cùng");
        PetManager.changePetStatus(p, (byte) 4, false);
        check(p.pet.status == 4 && p.pet.fusionType == 2, "Đang Potara phải chặn tách bằng nút Lưỡng Long");
        PetManager.tryHandlePetConsumable(p, 2, DataMain.ITEMS.get(374));
        check(p.pet.status == 0 && p.pet.fusionType == 0, "Dùng lại #374 phải tách Hợp thể Potara");
    }

    private static void verifyPetHomeRegenAiCombatAndAsyncFusion() throws Exception {
        PlayerAccount p = mkMaster(9406, "AiMaster", 1);
        p.mapId = 11; p.zoneId = 4;
        PetManager.grantOrReplaceDisciple(p, false, false);
        long t0 = System.currentTimeMillis();

        // 1. Về nhà (status=3): tự hồi 5% HP/KI + 25 Thể lực mỗi 5s (tick % 50 == 0) & hồi sinh khi đến reviveAtMs
        p.pet.status = 3; p.pet.hp = 100L; p.pet.mp = 100L; p.pet.stamina = 100;
        PetManager.tickPlayerPet(null, p, t0, 50L);
        check(p.pet.hp == 100L + Math.max(50L, p.pet.maxHp * 5L / 100L)
            && p.pet.mp == 100L + Math.max(50L, p.pet.maxMp * 5L / 100L) && p.pet.stamina == 125,
            "Về nhà (status=3) ở tick % 50 phải hồi HP/KI +5% (>=50) và Thể lực +25");
        p.pet.hp = 0L; p.pet.reviveAtMs = t0;
        PetManager.tickPlayerPet(null, p, t0, 51L);
        check(p.pet.hp == p.pet.maxHp && p.pet.mp == p.pet.maxMp && p.pet.reviveAtMs == 0L,
            "Về nhà khi đến reviveAtMs phải hồi sinh đầy HP/KI");

        // 2 & 3. AI chiến đấu chuẩn NRO (tầm gần ưu tiên #44 -> Slot 1; tầm trung 220px dùng Slot 2 không spam teleport)
        GameWorld.ZoneInstance z = GameWorld.getZone(p.mapId, p.zoneId);
        DataMain.MapDef md11 = DataMain.MAPS.get(11);
        float surfY = md11 != null ? (md11.findSurfaceBelow(950f, 750f) + 68f) : WorldConfig.homeSpawnYForClass(1);
        p.x = 900f; p.y = surfY; p.pet.status = 1; p.pet.level = 30; p.pet.nroDameg = 500L;
        PlayerAccount.recalcInlinePetStats(p.pet);
        p.pet.hp = p.pet.maxHp; p.pet.mp = p.pet.maxMp; p.pet.x = 950f; p.pet.y = surfY;
        p.pet.skillSlots[0] = new int[]{1, 1}; p.pet.skillSlots[1] = new int[]{33, 1};
        p.pet.skillSlots[2] = new int[]{44, 1}; p.pet.skillSlots[3] = new int[]{-1, 0};
        GameWorld.LiveMob mob = new GameWorld.LiveMob();
        mob.mobId = 88901; mob.templateId = 1; mob.level = 1; mob.x = 980f; mob.y = surfY; mob.hp = 500_000L; mob.maxHp = 500_000L;
        try {
            z.players.add(p); z.mobs.add(mob);
            PetManager.tickPlayerPet(z, p, t0, 1L);
            check(mob.hp < 500_000L && Long.valueOf(t0).equals(p.pet.lastSkillUseMs.get(44))
                && !p.pet.lastSkillUseMs.containsKey(33) && Math.abs(p.pet.x - 950f) < 1f,
                "Tầm gần (<=90px) có Slot 2+3 phải ưu tiên xả #44, không dùng Chưởng và không teleport lùi");
            PetManager.tickPlayerPet(z, p, t0 + 500L, 2L);
            check(Long.valueOf(t0 + 500L).equals(p.pet.lastSkillUseMs.get(1)) && p.pet.lastTeleportMs == 0L,
                "Tầm gần khi #44 đang CD phải đấm ngay bằng Slot 1 (#1) và không teleport");

            p.pet.x = 760f; p.pet.y = surfY; p.pet.lastAttackMs = 0L; p.pet.lastSkillUseMs.clear();
            PetManager.tickPlayerPet(z, p, t0 + 2000L, 3L);
            check(Long.valueOf(t0 + 2000L).equals(p.pet.lastSkillUseMs.get(33)) && p.pet.lastTeleportMs == 0L && p.pet.x == 760f,
                "Tầm trung (220px) đủ KI Slot 2 phải bắn #33 tại chỗ và không spam teleport");
            p.pet.skillSlots[1][0] = -1; p.pet.lastAttackMs = 0L;
            PetManager.tickPlayerPet(z, p, t0 + 4000L, 4L);
            check(p.pet.x > 760f && p.pet.x < 950f && p.pet.lastTeleportMs == 0L,
                "Tầm trung không có Slot 2 phải chạy mượt áp sát, không teleport");
            p.pet.stuckTargetKey = mob.mobId; p.pet.stuckBestDist = Math.hypot(mob.x - p.pet.x, mob.y - p.pet.y); p.pet.stuckSinceMs = t0 + 2500L;
            PetManager.tickPlayerPet(z, p, t0 + 4100L, 5L);
            check(p.pet.lastTeleportMs == t0 + 4100L && Math.abs(p.pet.x - mob.x) <= 45f,
                "Đệ bị kẹt >= 1200ms phải tự dịch chuyển áp sát mục tiêu");

            // 4. Hợp thể xa (>85px) bay về cạnh Sư phụ -> 350ms mới nhập thể; ở gần (<=85px) nhập thể ngay
            p.pet.status = 0; p.pet.fusionType = 0; p.pet.luongLongCdUntilMs = 0L; p.pet.pendingFusion = false;
            p.pet.x = 1200f; p.pet.y = surfY;
            PetManager.performFusion(p, (byte) 1, System.currentTimeMillis() + PetManager.LUONG_LONG_DURATION_MS);
            check(p.pet.pendingFusion && p.pet.status == 0 && Math.abs(p.pet.x - p.x) <= 35f,
                "Hợp thể khi Đệ đứng xa (>85px) phải bật pendingFusion và lướt về cạnh Sư phụ");
            for (int w = 0; w < 60 && p.pet.pendingFusion; w++) Thread.sleep(20L);
            check(!p.pet.pendingFusion && p.pet.status == 4 && p.pet.fusionType == 1,
                "Sau khi bay về cạnh Sư phụ 350ms phải hoàn tất Hợp thể Lưỡng Long");

            PetManager.performUnfuse(p, (byte) 0, null);
            p.pet.luongLongCdUntilMs = 0L; p.pet.x = 940f; p.pet.y = surfY;
            PetManager.performFusion(p, (byte) 1, System.currentTimeMillis() + PetManager.LUONG_LONG_DURATION_MS);
            check(!p.pet.pendingFusion && p.pet.status == 4 && p.pet.fusionType == 1,
                "Hợp thể khi Đệ đứng gần (<=85px) phải nhập thể ngay lập tức");
            PetManager.performUnfuse(p, (byte) 0, null); p.pet.luongLongCdUntilMs = 0L; p.pet.x = 1200f; p.pet.y = surfY;
            PetManager.performFusion(p, (byte) 1, System.currentTimeMillis() + PetManager.LUONG_LONG_DURATION_MS);
            PetManager.changePetStatus(p, (byte) 1, false);
            Thread.sleep(420L);
            check(!p.pet.pendingFusion && p.pet.status == 1 && p.pet.fusionType == 0, "Đổi trạng thái phải hủy timer pendingFusion cũ");
        } finally {
            z.players.remove(p); z.mobs.remove(mob);
        }
    }

    private static void verifyBrolyP2FixVampaDrop20AndAntiSpamPrio2() {
        BossAiManager.initBosses();
        WorldConfig.WorldBossSpec brolySpec = null;
        for (WorldConfig.WorldBossSpec bs : WorldConfig.WORLD_BOSSES) if ("Broly Type A".equals(bs.displayName) || "Broly".equals(bs.displayName)) { brolySpec = bs; break; }
        check(brolySpec != null && brolySpec.phases.size() == 2 && brolySpec.phases.get(0).charDataId == 134 && brolySpec.phases.get(1).charDataId == 135, "Thiếu spec Broly Type A (134->135)");
        BossAiManager.BossRuntime rt = BossAiManager.getRuntimeByWorldBossId(brolySpec.id);
        check(rt != null && rt.isBaseBroly, "Broly runtime phải được nạp với isBaseBroly=true");

        GameWorld.ZoneInstance z = GameWorld.getZone(rt.actor.mapId, rt.actor.zoneId);
        PlayerAccount hero = mkMaster(9404, "BrolySlayer", 1);
        hero.mapId = rt.actor.mapId; hero.zoneId = rt.actor.zoneId; z.players.add(hero);
        long now = System.currentTimeMillis();
        try {
            synchronized (BossAiManager.BOSS_LOCK) {
                rt.state = BossRuntime.STATE_ACTIVE; rt.actor.pkType = 3; rt.currentPhaseIdx = 0;
                rt.actor.maxHp = 15_000_000L; rt.actor.hp = 15_000_000L; rt.shieldUntilMs = 0L; rt.actor.blindUntilMs = now + 10_000L;
            }
            long dP1 = BossAiManager.applyPlayerHitToBoss(z, hero, rt, 100_000L, false, 0, now);
            check(dP1 == 98_500L, "Broly Phase 1 bỏ bẫy < maxHp/80 -> 1 dmg (actual=" + dP1 + ")");

            synchronized (BossAiManager.BOSS_LOCK) {
                rt.brolyKilledMaxHp = 15_000_000L; BossPhaseDeathManager.completeNextPhaseEvolutionLocked(z, rt, now);
                rt.state = BossRuntime.STATE_ACTIVE; rt.actor.pkType = 3; rt.shieldUntilMs = 0L; rt.actor.blindUntilMs = now + 10_000L;
            }
            check(rt.currentPhaseIdx == 1 && rt.actor.maxHp == 15_000_000L, "Phase 2 phải là Super Broly Huyền Thoại 15M HP");
            long dP2 = BossAiManager.applyPlayerHitToBoss(z, hero, rt, 100_000L, false, 0, now);
            check(dP2 > 1L, "Super Broly Phase 2 KHÔNG được ép < 5.25M thành 1 dmg (actual=" + dP2 + ")");
        } finally { z.players.remove(hero); BossAiManager.initBosses(); }

        check(MobDropPickupManager.rollBrolyVampaP3EliteEgg(0) && MobDropPickupManager.rollBrolyVampaP3EliteEgg(19)
            && !MobDropPickupManager.rollBrolyVampaP3EliteEgg(20) && !MobDropPickupManager.rollBrolyVampaP3EliteEgg(99),
            "rollBrolyVampaP3EliteEgg phải trả true đúng 20% (0..19)");

        GameWorld.ZoneInstance zDrop = new GameWorld.ZoneInstance(63, (byte) 4);
        GameWorld.LiveMob vampaP3 = new GameWorld.LiveMob();
        vampaP3.mobId = 99998; vampaP3.templateId = 117; vampaP3.level = 78;
        vampaP3.isWorldBoss = true; vampaP3.bossDisplayName = "Super Broly Vampa";
        vampaP3.bossSpecialDrops = new int[]{337, 312};
        int eggDrops = 0;
        for (int i = 0; i < 200; i++) {
            zDrop.drops.clear();
            MobDropPickupManager.onMobKilled(zDrop, hero, vampaP3);
            for (GameWorld.GroundDrop d : zDrop.drops.values()) if (d.templateId == 337) eggDrops++;
        }
        check(eggDrops > 10 && eggDrops < 80, "Broly Vampa P3 rớt #337 bất thường qua 200 lần: " + eggDrops);

        for (int id : new int[]{337, 338, 374}) {
            GameWorld.GroundDrop gd = new GameWorld.GroundDrop(); gd.templateId = id;
            check(PickupAntiSpamGuard.dropPriority(gd) == 2, "#" + id + " phải ở prio=2 chống mất drop");
        }
        check(ServerRateLimiter.cooldownMsFor((byte) 100, (byte) 3) == 80L && ServerRateLimiter.cooldownMsFor((byte) 100, (byte) 0) == 200L,
            "ServerRateLimiter cmd=100 phải là 80ms (sub=3) và 200ms (sub!=3)");
        WorldConfig.WorldBossSpec vampaSpec = WorldConfig.WORLD_BOSSES.stream()
            .filter(b -> "Broly Vampa".equals(b.displayName) && b.mobTemplateId == 115).findFirst().orElse(null);
        BossAiManager.BossRuntime vampaRt = vampaSpec != null ? BossAiManager.getRuntimeByWorldBossId(vampaSpec.id) : null;
        check(vampaSpec != null && vampaSpec.mapId == 55 && "Broly Vampa".equals(vampaSpec.displayName) && vampaSpec.level == 78 && vampaSpec.maxHp == 100_000_000L && vampaRt != null && vampaRt.phases.size() == 3 && vampaRt.phases.get(0).charDataId == 178 && vampaRt.phases.get(1).charDataId == 179 && vampaRt.phases.get(2).charDataId == 180, "Broly Vampa tại #55 phải đủ 3 phase liền nhau 178->179->180 (Lv.78, 100M HP)");
        for (WorldConfig.BossPhaseSpec ph : vampaRt.phases) {
            if (ph.dropItems != null) for (int d : ph.dropItems) check(d != 374, "Broly Vampa không được còn drop #374");
        }
        check(Arrays.stream(vampaRt.phases.get(2).dropItems).anyMatch(id -> id == 337), "Broly Vampa P3 phải giữ #337");
    }

    private static void verifyShopAndTradeLocks() {
        PlayerAccount buyer = mkMaster(9405, "ShopPet", 1);
        buyer.gold = 10_000L; buyer.gem = 2_000L;
        check(!ShopManager.isPurchasableInShop(buyer, 374), "Ngoài Đảo Kame (#28) phải chặn isPurchasableInShop #374");
        ShopManager.handleShopBuy(buyer, 0, 374, 1);
        check(buyer.countItemInBag(374) == 0 && buyer.gem == 2_000L, "Ngoài Đảo Kame (#28) phải chặn mua #374");
        buyer.mapId = 28; // Đảo Kame (NPC Mr. Satan #25)

        check(ShopManager.isPurchasableInShop(buyer, 374) && ShopManager.getItemShopPrice(374, 174) == 1_000
            && ShopManager.buildSatanPrivilegeTab().stream().anyMatch(i -> i.templateId == 374)
            && ShopManager.buildSupportTab((byte) 1, false).stream().noneMatch(i -> i.templateId == 374),
            "Potara #374 phải bán 1,000 Ngọc tại Tab Đặc quyền Satan");
        check(ShopManager.isPurchasableInShop(buyer, 373) && ShopManager.getItemShopPrice(373, 170) == 1_000
            && ShopManager.buildSupportTab((byte) 1, false).stream().anyMatch(i -> i.templateId == 373),
            "Táo xanh #373 phải bán 1,000 Vàng tại Tab Vật phẩm hành tinh");
        check(!ShopManager.isPurchasableInShop(buyer, 465) && !ShopManager.isPurchasableInShop(buyer, 310)
            && !DataMain.ITEMS.containsKey(155) && !DataMain.ITEMS.containsKey(156),
            "Cải trang Broly tạm gỡ khỏi Shop Satan & đã xóa bản trùng #155/#156");

        ShopManager.handleShopBuy(buyer, 0, 374, 1); ShopManager.handleShopBuy(buyer, 0, 373, 2);
        check(buyer.countItemInBag(374) == 1 && buyer.gem == 1_000L && buyer.countItemInBag(373) == 2 && buyer.gold == 8_000L,
            "Mua #374 (1,000N) & #373 (1,000V) trừ tiền sai");
        check(ItemTradePolicy.isNonTradable(337) && ItemTradePolicy.isNonTradable(338)
            && ItemTradePolicy.isNonTradable(374) && !ItemTradePolicy.isNonTradable(373),
            "TradeLock sai: #337/#338/#374 phải khóa GD còn #373 tự do");
    }

    private static void verifyClientStaticParity(Path root) throws Exception {
        Path cli = root.resolve("Client/patch_src");
        String aodSrc = Files.readString(cli.resolve("aod.java"), StandardCharsets.UTF_8), aogSrc = Files.readString(cli.resolve("aog.java"), StandardCharsets.UTF_8);
        String statSrc = Files.readString(cli.resolve("PetStatUpgradeTab.java"), StandardCharsets.UTF_8), aonSrc = Files.readString(cli.resolve("aon.java"), StandardCharsets.UTF_8);
        String aojSrc = Files.readString(cli.resolve("aoj.java"), StandardCharsets.UTF_8), aoiSrc = Files.readString(cli.resolve("aoi.java"), StandardCharsets.UTF_8);
        String amcSrc = Files.readString(cli.resolve("amc.java"), StandardCharsets.UTF_8);

        check(aodSrc.contains("syncPetTabVisibility"), "aod.java thiếu syncPetTabVisibility");
        check(aogSrc.contains("\"Linh hồn CT\"") && aogSrc.contains("PET_6_SLOT_INDICES"), "aog.java thiếu 6 ô hoặc nhãn Linh hồn CT");
        check(statSrc.contains("new aee(100)") && statSrc.contains("pkt.b(3)"), "PetStatUpgradeTab.java phải gửi cmd=100 sub=3");
        check(aonSrc.contains("\"Thông tin\"") && aonSrc.contains("\"Cộng điểm\"") && aonSrc.contains("\"Kỹ năng\"") && aonSrc.contains("\"Trạng thái\""),
            "aon.java phải có đủ 4 sub-tab Đệ tử");
        check(aojSrc.contains("aeh.g") && !aojSrc.contains("aeh.e"), "aoj.java phải dùng aeh.g");
        check(!aoiSrc.contains("22.0f"), "aoi.java không được còn cỡ chữ 22.0f");
        check(amcSrc.contains("tplId == 458") && amcSrc.contains("atq.f") && amcSrc.contains("canUseConsumable")
            && amcSrc.contains("tplId == 373") && amcSrc.contains("tplId == 374"),
            "amc.java phải mở atq.f cho #458 và canUseConsumable cho #373/#374");
    }
}
