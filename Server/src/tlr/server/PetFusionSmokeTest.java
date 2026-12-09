package tlr.server;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;

/**
 * Smoke test khóa hồi quy Hệ thống Đệ tử 6 ô (#458), Cộng điểm thủ công 5 chỉ số (cmd=100 sub=3),
 * Vá #466/#337, Hợp thể Lưỡng Long vs Potara, Super Broly P2, Drop 20% Vampa P3 & Shop/TradeLock (<= 380 dòng).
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
        p.playerId = pid;
        p.mapId = 8;
        p.zoneId = 0;
        p.level = 80;
        p.hasCharacter = true;
        p.recalcStats(true);
        return p;
    }

    public static int verifyAll(Path root) throws Exception {
        checks = 0;
        verifyModulesAndFlags(root);
        verifySixEquipSlotsAndLegacyReconcile();
        verifyManualFiveStatAllocationAndWireParity();
        verifyItem466FixEgg337SkillsAndFusions();
        verifyBrolyP2FixVampaDrop20AndAntiSpamPrio2();
        verifyShopAndTradeLocks();
        verifyClientStaticParity(root);
        return checks;
    }

    private static void verifyModulesAndFlags(Path root) throws Exception {
        check(FeatureFlags.ENABLE_PETS && FeatureFlags.ENABLE_BROLY_BOSSES,
            "FeatureFlags phải bật cả ENABLE_PETS và ENABLE_BROLY_BOSSES");
        Path srvDir = root.resolve("Server/src/tlr/server");
        String[] petModules = {
            "PetManager.java", "PetProfileGrowthService.java", "PetZoneSyncService.java",
            "PetItemGearFusionService.java", "PetStatusCommandService.java",
            "PetCombatDamageHandler.java", "PetAiLoopService.java",
            "PetMovementHelper.java", "PetSkillCastExecutor.java"
        };
        for (String fn : petModules) {
            Path f = srvDir.resolve(fn);
            check(Files.isRegularFile(f), "Thiếu module Đệ tử: " + fn);
            long lines = Files.readAllLines(f, StandardCharsets.UTF_8).size();
            check(lines <= 400, fn + " vượt trần 400 dòng: " + lines);
        }
        long selfLines = Files.readAllLines(srvDir.resolve("PetFusionSmokeTest.java"), StandardCharsets.UTF_8).size();
        check(selfLines <= 380, "PetFusionSmokeTest.java vượt trần 380 dòng: " + selfLines);
    }

    private static void verifySixEquipSlotsAndLegacyReconcile() {
        check(Arrays.equals(PetManager.PET_STORAGE_SLOTS, new int[]{0, 1, 2, 3, 4, 8}),
            "PET_STORAGE_SLOTS phải đúng 6 ô {0,1,2,3,4,8}");
        PlayerAccount p = mkMaster(9401, "GearMaster", 1);
        PetManager.grantOrReplaceDisciple(p, false, false);
        p.pet.level = 80;

        int[] validGear = {17, 18, 19, 20, 157, 458};
        int[] expectedSlots = {0, 1, 2, 3, 4, 8};
        for (int i = 0; i < validGear.length; i++) {
            p.bagItems[i] = PlayerAccount.createStandardEquipItem(validGear[i]);
            PetManager.handleEquipPetItem(p, i);
            check(p.pet.bodyItems[expectedSlots[i]] != null
                && p.pet.bodyItems[expectedSlots[i]].templateId == validGear[i],
                "Đệ tử phải mặc được #" + validGear[i] + " vào ô " + expectedSlots[i]);
        }
        int[] rejectedGear = {176, 248, 213, 219};
        for (int i = 0; i < rejectedGear.length; i++) {
            p.bagItems[10 + i] = PlayerAccount.createStandardEquipItem(rejectedGear[i]);
            PetManager.handleEquipPetItem(p, 10 + i);
            check(p.bagItems[10 + i] != null && p.bagItems[10 + i].templateId == rejectedGear[i],
                "Đệ tử phải từ chối trang bị không hợp lệ #" + rejectedGear[i]);
        }
        PetManager.handleUnequipPetItem(p, 5);
        check(p.pet.bodyItems[8] == null && p.countItemInBag(458) == 1,
            "Tháo UI slot 5 phải trả #458 về túi sư phụ");

        p.pet.bodyItems[5] = PlayerAccount.createStandardEquipItem(248);
        p.pet.bodyItems[6] = PlayerAccount.createStandardEquipItem(213);
        p.pet.bodyItems[7] = PlayerAccount.createStandardEquipItem(219);
        p.pet.bodyItems[8] = PlayerAccount.createStandardEquipItem(176);
        PetManager.sanitizeAndReconcileLoadedPet(p);
        check(p.pet.bodyItems[5] == null && p.pet.bodyItems[6] == null
            && p.pet.bodyItems[7] == null && p.pet.bodyItems[8] == null
            && p.countItemInBag(248) == 2 && p.countItemInBag(213) == 2
            && p.countItemInBag(219) == 2 && p.countItemInBag(176) == 2,
            "sanitizeAndReconcileLoadedPet phải hoàn trả đồ legacy ô 5/6/7 & #176 không mất đồ");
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
            int shortTn = dis.readInt();
            dis.readLong(); dis.readLong(); dis.readLong(); dis.readLong();
            dis.readInt(); dis.readInt(); dis.readInt();
            for (int i = 0; i < 14; i++) dis.readLong();
            long ax = dis.readLong(), ay = dis.readLong();
            int az = dis.readInt(), ba = dis.readInt();
            int[] bb = new int[6], bc = new int[6];
            for (int i = 1; i <= 5; i++) bb[i] = dis.readInt();
            for (int i = 1; i <= 5; i++) bc[i] = dis.readInt();
            check(shortTn == 3 && ax == 3L && ay == 2_800L && az == 2_800 && ba == 140
                && bb[1] == 5 && bb[2] == 3 && bb[3] == 5 && bb[4] == 5 && bb[5] == 1
                && bc[1] == 6 && bc[2] == 1,
                "Wire cmd=100 lệch trường với PetStatUpgradeTab (ax/ay/az/ba/bb/bc)");
        }

        for (int badCode : new int[]{-5, 0, 1000, 9001}) PetManager.handleUpgradePetStat(p, badCode);
        check(p.pet.allocHpPts == 5 && p.pet.allocKiPts == 5 && p.pet.allocSdPts == 5
            && p.pet.allocCritPts == 1 && p.pet.allocDefPts == 1
            && PlayerAccount.getPetFreeStatPoints(p.pet) == 3,
            "rawCode không hợp lệ (<=0, 1000, 9001) không được cộng sai hoặc âm điểm");

        PetManager.performFusion(p, (byte) 2, 0L);
        long fusedHpBefore = p.maxHp;
        PetManager.handleUpgradePetStat(p, 1 * 1000 + 10); // còn 3 điểm -> clamp còn 3 (+1200 HP Đệ = +1200 HP Master)
        check(p.pet.allocHpPts == 8 && PlayerAccount.getPetFreeStatPoints(p.pet) == 0
            && p.maxHp == fusedHpBefore + 1_200L,
            "Cộng điểm Đệ khi đang Hợp thể phải clamp đúng điểm còn và cập nhật tức thì HP Master");
    }

    private static void verifyItem466FixEgg337SkillsAndFusions() {
        PlayerAccount p = mkMaster(9403, "FusionMaster", 1);
        PetManager.grantOrReplaceDisciple(p, false, false);
        p.pet.level = 9;
        p.bagItems[0] = PlayerAccount.createStandardEquipItem(466);
        boolean used466 = PetManager.tryHandlePetConsumable(p, 0, DataMain.ITEMS.get(466));
        check(!used466 && !p.pet.isElite && p.bagItems[0] != null && p.bagItems[0].templateId == 466,
            "Cải trang #466 Golden Frieza tuyệt đối không được biến Đệ thành Ưu Tú");

        p.bagItems[1] = new PlayerAccount.ItemInst(337, 1);
        PetManager.tryHandlePetConsumable(p, 1, DataMain.ITEMS.get(337));
        check(!p.pet.isElite && p.countItemInBag(337) == 1,
            "Dùng #337 khi Đệ tử Lv.9 (< 10) phải từ chối và giữ nguyên vật phẩm");

        p.pet.level = 10;
        PetManager.tryHandlePetConsumable(p, 1, DataMain.ITEMS.get(337));
        check(p.pet.isElite && p.countItemInBag(337) == 0,
            "Dùng #337 khi Đệ tử Lv.10+ phải nâng cấp Đệ tử Ưu Tú (#184..#186)");
        int eliteCharId = PetManager.getPetCharDataId(p.pet);
        check(eliteCharId >= 184 && eliteCharId <= 186, "Sai charDataId Đệ tử Ưu Tú: " + eliteCharId);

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

        // Test 1-ngoặc % không nhân chéo khi Hợp thể: mặc Cải trang #404 (+28%) cho Sư phụ, Đệ Ưu Tú +120%
        p.bodyItems[4] = PlayerAccount.createStandardEquipItem(404);
        p.recalcStats(true);
        long masterSoloHp = p.maxHp;
        long petMaxHp = p.pet.maxHp;
        p.bagItems[2] = new PlayerAccount.ItemInst(374, 1);
        long now = System.currentTimeMillis();
        PetManager.changePetStatus(p, (byte) 4, false);
        check(p.pet.status == 4 && p.pet.fusionType == 1 && p.pet.fusionUntilMs > now,
            "Hợp thể Lưỡng Long phải bật fusionType=1, thời hạn 10 phút");
        check(p.maxHp == masterSoloHp + Math.round(petMaxHp * 1.20),
            "Hợp thể phải cộng độc lập 120% HP Đệ Ưu Tú, KHÔNG nhân chéo % cải trang Sư phụ");

        PetManager.tryHandlePetConsumable(p, 2, DataMain.ITEMS.get(374));
        check(p.pet.fusionType == 1, "Đang Lưỡng Long phải chặn dùng Potara #374");
        PetManager.changePetStatus(p, (byte) 4, false);
        check(p.pet.status == 0 && p.pet.luongLongCdUntilMs > now,
            "Tách Lưỡng Long phải đặt hồi chiêu 10 phút");
        PetManager.changePetStatus(p, (byte) 4, false);
        check(p.pet.status == 0, "Trong 10 phút hồi chiêu phải chặn Lưỡng Long lại");

        PetManager.tryHandlePetConsumable(p, 2, DataMain.ITEMS.get(374));
        check(p.pet.status == 4 && p.pet.fusionType == 2 && p.pet.fusionUntilMs == 0L,
            "Potara #374 phải bật fusionType=2 vĩnh viễn");
        ShopManager.handleShopSell(p, 2, (byte) 1);
        BagEquipManager.handleInventoryAction(p, (byte) 3, 2, 0);
        check(p.countItemInBag(374) == 1, "Đang Potara phải chặn bán & vứt #374 cuối cùng");
        PetManager.changePetStatus(p, (byte) 4, false);
        check(p.pet.status == 4 && p.pet.fusionType == 2, "Đang Potara phải chặn tách bằng nút Lưỡng Long");
        PetManager.tryHandlePetConsumable(p, 2, DataMain.ITEMS.get(374));
        check(p.pet.status == 0 && p.pet.fusionType == 0, "Dùng lại #374 phải tách Hợp thể Potara");
    }

    private static void verifyBrolyP2FixVampaDrop20AndAntiSpamPrio2() {
        BossAiManager.initBosses();
        WorldConfig.WorldBossSpec brolySpec = null;
        for (WorldConfig.WorldBossSpec bs : WorldConfig.WORLD_BOSSES) {
            if ("Broly".equals(bs.displayName)) { brolySpec = bs; break; }
        }
        check(brolySpec != null, "Thiếu spec Broly");
        BossAiManager.BossRuntime rt = BossAiManager.getRuntimeByWorldBossId(brolySpec.id);
        check(rt != null && rt.isBaseBroly, "Broly runtime phải được nạp với isBaseBroly=true");

        GameWorld.ZoneInstance z = GameWorld.getZone(rt.actor.mapId, rt.actor.zoneId);
        PlayerAccount hero = mkMaster(9404, "BrolySlayer", 1);
        hero.mapId = rt.actor.mapId; hero.zoneId = rt.actor.zoneId;
        z.players.add(hero);
        long now = System.currentTimeMillis();
        try {
            synchronized (BossAiManager.BOSS_LOCK) {
                rt.state = BossRuntime.STATE_ACTIVE; rt.actor.pkType = 3;
                rt.currentPhaseIdx = 0; rt.actor.maxHp = 15_000_000L; rt.actor.hp = 15_000_000L;
                rt.shieldUntilMs = 0L; rt.actor.blindUntilMs = now + 10_000L;
            }
            long dP1 = BossAiManager.applyPlayerHitToBoss(z, hero, rt, 100_000L, false, 0, now);
            check(dP1 == 1L, "Broly Phase 1 đòn non-pierce < maxHp/80 phải ép còn 1 dmg (actual=" + dP1 + ")");

            synchronized (BossAiManager.BOSS_LOCK) {
                BossPhaseDeathManager.completeNextPhaseEvolutionLocked(z, rt, now);
                rt.state = BossRuntime.STATE_ACTIVE; rt.actor.pkType = 3;
                rt.shieldUntilMs = 0L; rt.actor.blindUntilMs = now + 10_000L;
            }
            check(rt.currentPhaseIdx == 1 && rt.actor.maxHp == 420_000_000L,
                "Phase 2 phải là Super Broly Huyền Thoại 420M HP");
            long dP2 = BossAiManager.applyPlayerHitToBoss(z, hero, rt, 100_000L, false, 0, now);
            check(dP2 > 1L, "Super Broly Phase 2 KHÔNG được ép < 5.25M thành 1 dmg (actual=" + dP2 + ")");
        } finally {
            z.players.remove(hero);
            BossAiManager.initBosses();
        }

        check(MobDropPickupManager.rollBrolyVampaP3EliteEgg(0)
            && MobDropPickupManager.rollBrolyVampaP3EliteEgg(19)
            && !MobDropPickupManager.rollBrolyVampaP3EliteEgg(20)
            && !MobDropPickupManager.rollBrolyVampaP3EliteEgg(99),
            "rollBrolyVampaP3EliteEgg phải trả true đúng 20% (0..19)");

        GameWorld.ZoneInstance zDrop = new GameWorld.ZoneInstance(63, (byte) 9);
        GameWorld.LiveMob vampaP3 = new GameWorld.LiveMob();
        vampaP3.mobId = 99998; vampaP3.templateId = 117; vampaP3.level = 78;
        vampaP3.isWorldBoss = true; vampaP3.bossDisplayName = "Broly Huyền Thoại Vampa";
        vampaP3.bossSpecialDrops = new int[]{337, 312};
        int eggDrops = 0;
        for (int i = 0; i < 200; i++) {
            zDrop.drops.clear();
            MobDropPickupManager.onMobKilled(zDrop, hero, vampaP3);
            for (GameWorld.GroundDrop d : zDrop.drops.values()) {
                if (d.templateId == 337) eggDrops++;
            }
        }
        check(eggDrops > 10 && eggDrops < 80, "Broly Vampa P3 rớt #337 bất thường qua 200 lần: " + eggDrops);

        for (int id : new int[]{337, 338, 374}) {
            GameWorld.GroundDrop gd = new GameWorld.GroundDrop();
            gd.templateId = id;
            check(PickupAntiSpamGuard.dropPriority(gd) == 2, "#" + id + " phải ở prio=2 chống mất drop");
        }
        check(ServerRateLimiter.cooldownMsFor((byte) 100, (byte) 3) == 80L
            && ServerRateLimiter.cooldownMsFor((byte) 100, (byte) 0) == 200L,
            "ServerRateLimiter cmd=100 phải là 80ms (sub=3) và 200ms (sub!=3)");
        WorldConfig.WorldBossSpec vampaSpec = WorldConfig.WORLD_BOSSES.stream().filter(b -> b.id == 29).findFirst().orElse(null);
        BossAiManager.BossRuntime vampaRt = BossAiManager.getRuntimeByWorldBossId(29);
        check(vampaSpec != null && "Broly Vampa".equals(vampaSpec.displayName)
            && vampaSpec.level == 78 && vampaSpec.maxHp == 600_000_000L && vampaRt != null && vampaRt.phases.size() == 3,
            "Broly Vampa (#29) phải dùng đúng spec WorldConfig (Lv.78, 600M HP, 3 Phase)");
        for (WorldConfig.BossPhaseSpec ph : vampaRt.phases) {
            if (ph.dropItems != null) for (int d : ph.dropItems) check(d != 374, "Broly Vampa không được còn drop #374");
        }
        check(Arrays.stream(vampaRt.phases.get(2).dropItems).anyMatch(id -> id == 337), "Broly Vampa P3 phải giữ #337");
    }

    private static void verifyShopAndTradeLocks() {
        PlayerAccount buyer = mkMaster(9405, "ShopPet", 1);
        buyer.gold = 10_000L;
        buyer.gem = 2_000L;

        check(!ShopManager.isPurchasableInShop(buyer, 374), "Ngoài Đảo Kame (#28) phải chặn isPurchasableInShop #374");
        ShopManager.handleShopBuy(buyer, 0, 374, 1);
        check(buyer.countItemInBag(374) == 0 && buyer.gem == 2_000L, "Ngoài Đảo Kame (#28) phải chặn mua #374");
        buyer.mapId = 28; // Đảo Kame (NPC Mr. Satan #25)

        check(ShopManager.isPurchasableInShop(buyer, 374)
            && ShopManager.getItemShopPrice(374, 174) == 1_000
            && ShopManager.buildSatanPrivilegeTab().stream().anyMatch(i -> i.templateId == 374)
            && ShopManager.buildSupportTab((byte) 1, false).stream().noneMatch(i -> i.templateId == 374),
            "Potara #374 phải bán 1,000 Ngọc tại Tab Đặc quyền Satan và bỏ khỏi Tab Vật phẩm hành tinh");
        check(ShopManager.isPurchasableInShop(buyer, 373)
            && ShopManager.getItemShopPrice(373, 170) == 1_000
            && ShopManager.buildSupportTab((byte) 1, false).stream().anyMatch(i -> i.templateId == 373),
            "Táo xanh #373 phải bán 1,000 Vàng tại Tab Vật phẩm hành tinh");
        check(ShopManager.isPurchasableInShop(buyer, 155) && ShopManager.getItemShopPrice(155, 174) == 200
            && ShopManager.isPurchasableInShop(buyer, 156) && ShopManager.getItemShopPrice(156, 174) == 400,
            "Cải trang Broly #155 (200N) & #156 (400N) phải mở ở Shop Satan");

        ShopManager.handleShopBuy(buyer, 0, 374, 1);
        ShopManager.handleShopBuy(buyer, 0, 373, 2);
        check(buyer.countItemInBag(374) == 1 && buyer.gem == 1_000L
            && buyer.countItemInBag(373) == 2 && buyer.gold == 8_000L,
            "Mua #374 (1,000N) & #373 (1,000V) trừ tiền sai");
        check(ItemTradePolicy.isNonTradable(337) && ItemTradePolicy.isNonTradable(338)
            && ItemTradePolicy.isNonTradable(374) && !ItemTradePolicy.isNonTradable(373),
            "TradeLock sai: #337/#338/#374 phải khóa GD còn #373 tự do");
    }

    private static void verifyClientStaticParity(Path root) throws Exception {
        Path cli = root.resolve("Client/patch_src");
        String aodSrc = Files.readString(cli.resolve("aod.java"), StandardCharsets.UTF_8);
        String aogSrc = Files.readString(cli.resolve("aog.java"), StandardCharsets.UTF_8);
        String statSrc = Files.readString(cli.resolve("PetStatUpgradeTab.java"), StandardCharsets.UTF_8);
        String aonSrc = Files.readString(cli.resolve("aon.java"), StandardCharsets.UTF_8);
        String aojSrc = Files.readString(cli.resolve("aoj.java"), StandardCharsets.UTF_8);
        String aoiSrc = Files.readString(cli.resolve("aoi.java"), StandardCharsets.UTF_8);
        String amcSrc = Files.readString(cli.resolve("amc.java"), StandardCharsets.UTF_8);

        check(aodSrc.contains("syncPetTabVisibility"), "aod.java thiếu syncPetTabVisibility");
        check(aogSrc.contains("\"Linh hồn CT\"") && aogSrc.contains("PET_6_SLOT_INDICES"),
            "aog.java thiếu 6 ô hoặc nhãn Linh hồn CT");
        check(statSrc.contains("new aee(100)") && statSrc.contains("pkt.b(3)"),
            "PetStatUpgradeTab.java phải gửi cmd=100 sub=3");
        check(aonSrc.contains("\"Thông tin\"") && aonSrc.contains("\"Cộng điểm\"")
            && aonSrc.contains("\"Kỹ năng\"") && aonSrc.contains("\"Trạng thái\""),
            "aon.java phải có đủ 4 sub-tab Đệ tử");
        check(aojSrc.contains("aeh.g") && !aojSrc.contains("aeh.e"), "aoj.java phải dùng aeh.g");
        check(!aoiSrc.contains("22.0f"), "aoi.java không được còn cỡ chữ 22.0f");
        check(amcSrc.contains("tplId == 458") && amcSrc.contains("atq.f")
            && amcSrc.contains("canUseConsumable") && amcSrc.contains("tplId == 373") && amcSrc.contains("tplId == 374"),
            "amc.java phải mở atq.f cho #458 và canUseConsumable cho #373/#374");
    }
}
