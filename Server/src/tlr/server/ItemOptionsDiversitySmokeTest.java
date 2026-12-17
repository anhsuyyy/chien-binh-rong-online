package tlr.server;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Smoke test Wave 3 — Đa dạng hóa Option Trang bị, 6 Archetype Cải trang, Thức ăn #224..#227,
 * Buff Cấp 2 (#306/#307/#319), Nội tại 7 Biểu tượng & 5 Kỹ năng Bang, và Bất biến + Regression Locks (<= 400 dòng).
 */
public final class ItemOptionsDiversitySmokeTest {
    private static int checks = 0;

    private ItemOptionsDiversitySmokeTest() {}

    private static void check(boolean cond, String msg) {
        if (!cond) throw new IllegalStateException("ITEM_OPTIONS_DIVERSITY_FAIL: " + msg);
        checks++;
    }

    private static PlayerAccount mkPlayer(int pid, String name, int lv) {
        PlayerAccount p = new PlayerAccount();
        p.username = "__smoke_div_" + pid + "__";
        p.initCharacter(name, 1); p.playerId = pid; p.level = lv; p.mapId = 8; p.zoneId = 0;
        p.recalcStats(true);
        return p;
    }

    private static int optVal(PlayerAccount.ItemInst it, int optId) {
        if (it == null || it.options == null) return 0;
        for (PlayerAccount.ItemOpt op : it.options) if (op != null && op.id == optId) return op.param;
        return 0;
    }

    public static int verifyAll(Path root) throws Exception {
        checks = 0;
        verifyVersion179AndClientCompat(root);
        verify85CostumesAndUserInvariants(root);
        verifyAccessoriesMountsPetsAndSoulInherit();
        verifyAll15OptionLiveMechanics();
        verifyClanPassivesAndSkills();
        verifyFoodsTier2AndAllConsumableBuffs();
        return checks;
    }

    private static void verifyVersion179AndClientCompat(Path root) throws Exception {
        check(DataMain.itemVersion == 179 && DataMain.ITEM_OPTIONS.size() == 130,
            "version_item phải là v179 với 130 options (actual v" + DataMain.itemVersion + ", opts=" + DataMain.ITEM_OPTIONS.size() + ")");
        for (int oid : new int[]{14, 22, 44, 49, 50, 70, 71, 73, 74, 75, 76, 85, 128, 129, 130}) {
            check(DataMain.ITEM_OPTIONS.containsKey(oid) && !DataMain.ITEM_OPTIONS.get(oid).isBlank(), "Thiếu opt #" + oid);
        }
        check(DataMain.ITEMS.get(224).desc.contains("150") && DataMain.ITEMS.get(227).desc.contains("Đệ tử"), "Sai desc #224/#227");
        check(DataMain.ITEMS.get(306).desc.contains("120%") && DataMain.ITEMS.get(307).desc.contains("120%")
            && DataMain.ITEMS.get(319).desc.contains("60%"), "Sai desc Buff Cấp 2 #306/#307/#319");
        check(DataMain.ITEMS.get(254).desc.contains("1.500") && DataMain.ITEMS.get(238).desc.contains("15%"), "Sai desc #254/#238");

        Path srv = root.resolve("Server/src/tlr/server");
        for (String fn : new String[]{"CostumeArchetypeCatalog.java", "ItemOptionDiversityHelper.java",
                "ConsumableBuffDiversityHelper.java", "ItemOptionsDiversitySmokeTest.java"}) {
            check(Files.readAllLines(srv.resolve(fn), StandardCharsets.UTF_8).size() <= 400, fn + " > 400 dòng");
        }
        String tip = Files.readString(root.resolve("Client/patch_src/ExtendedEquipTooltipHelper.java"), StandardCharsets.UTF_8);
        check(tip.contains("buildTooltipBody") && tip.contains("normalizeBodyTags") && tip.contains("UiPalette.TAG_GOLD"),
            "ExtendedEquipTooltipHelper thiếu chuẩn hóa tag màu");
    }

    private static void verify85CostumesAndUserInvariants(Path root) throws Exception {
        int costumeCount = 0, t1Count = 0, t2Count = 0, t3Count = 0;
        for (DataMain.ItemTemplateDef tpl : DataMain.ITEMS.values()) {
            if (tpl == null || tpl.type != 6) continue;
            costumeCount++;
            check(CostumeArchetypeCatalog.containsCostumeId(tpl.id), "Thiếu Cải trang #" + tpl.id);
            ExtendedEquipManager.CostumeSpec sp = ExtendedEquipManager.getCostumeSpec(tpl.id);
            PlayerAccount.ItemInst inst = PlayerAccount.createStandardEquipItem(tpl.id);
            if (sp.tier == 1) {
                t1Count++;
                check(!sp.coldResist && optVal(inst, 11) > 0 && optVal(inst, 12) > 0 && optVal(inst, 13) > 0 && optVal(inst, 15) > 0,
                    "CT Bậc 1 #" + tpl.id + " thiếu chỉ số phẳng");
            } else {
                check(sp.coldResist, "CT Bậc 2/3 #" + tpl.id + " phải giữ Kháng lạnh");
                if (sp.tier == 2) t2Count++; else t3Count++;
            }
        }
        check(costumeCount == 85 && t1Count == 17 && t2Count == 30 && t3Count == 38,
            "Tổng CT phải là 85 (17/30/38), actual=" + costumeCount + " (" + t1Count + "/" + t2Count + "/" + t3Count + ")");

        PlayerAccount tank = mkPlayer(9801, "TankClip", 50);
        tank.bodyItems[4] = PlayerAccount.createStandardEquipItem(485); tank.recalcStats(true);
        check(tank.maxHp == Math.round((20_000L + 30_000L) * 1.38) && tank.defense == 100L + 550L, "Tank #485 bị trần cắt");
        PlayerAccount mage = mkPlayer(9802, "MageClip", 50);
        mage.bodyItems[4] = PlayerAccount.createStandardEquipItem(479); mage.recalcStats(true);
        check(mage.maxMp == Math.round((20_000L + 30_000L) * 1.38) && mage.pierceKiPct == 15 && mage.diversityStats.skillCdrPct == 15, "Mage #479 sai");

        check(optVal(PlayerAccount.createStandardEquipItem(312), 70) == 1 && optVal(PlayerAccount.createStandardEquipItem(312), 18) == 18, "Sai Warrior #312");
        check(optVal(PlayerAccount.createStandardEquipItem(280), 49) == 12, "Sai Tank #280");
        check(optVal(PlayerAccount.createStandardEquipItem(500), 74) == 1 && optVal(PlayerAccount.createStandardEquipItem(500), 130) == 0, "Sai Mage #500");
        PlayerAccount.ItemInst f426 = PlayerAccount.createStandardEquipItem(426);
        check(optVal(f426, 14) == 1000 && optVal(f426, 128) == 12 && optVal(f426, 44) == 12 && optVal(f426, 129) == 15, "Sai Farmer #426");
        check(optVal(PlayerAccount.createStandardEquipItem(482), 50) == 50 && optVal(PlayerAccount.createStandardEquipItem(478), 85) == 50, "Sai Assassin #482/#478");

        Set<Integer> divSet = Set.of(14, 22, 44, 49, 50, 70, 71, 73, 74, 75, 76, 85, 128, 129, 130);
        for (int eqId : new int[]{1, 2, 3, 4, 17, 18, 19, 20}) {
            for (PlayerAccount.ItemOpt op : PlayerAccount.createStandardEquipItem(eqId).options) check(!divSet.contains(op.id), "Shop món chính #" + eqId);
            for (PlayerAccount.ItemOpt op : PlayerAccount.createDroppedEquipItem(eqId, 2).options)
                check(!divSet.contains(op.id) && (op.id == 124 || ForgeConfig.isScalableBaseStatOpt(op.id) || op.id == 20 || op.id == 21), "Drop món chính #" + eqId);
        }
        String paSrc = Files.readString(root.resolve("Server/src/tlr/server/PlayerAccount.java"), StandardCharsets.UTF_8);
        check(!paSrc.contains("fusionType == 3") && !paSrc.contains("getItemExpMultiplier"), "PlayerAccount.java còn mã chết");

        PlayerAccount normF = mkPlayer(9803, "PotaraNorm", 50);
        PetManager.grantOrReplaceDisciple(normF, false, false);
        long soloHp = normF.maxHp, petHp = normF.pet.maxHp;
        normF.bagItems[0] = new PlayerAccount.ItemInst(374, 1);
        PetManager.performFusion(normF, (byte) 2, 0L);
        check(normF.pet.status == 4 && normF.pet.fusionType == 2 && normF.maxHp == soloHp + petHp, "Potara thường phải 1.0x");
        PetManager.performUnfuse(normF, (byte) 0, null);
        PetManager.grantOrReplaceDisciple(normF, true, false);
        long eliteHp = normF.pet.maxHp;
        PetManager.performFusion(normF, (byte) 2, 0L);
        check(normF.maxHp == soloHp + Math.round(eliteHp * 1.20), "Potara Ưu Tú phải 1.2x");
    }

    private static void verifyAccessoriesMountsPetsAndSoulInherit() {
        check(optVal(PlayerAccount.createStandardEquipItem(248), 50) == 30 && optVal(PlayerAccount.createStandardEquipItem(249), 128) == 10
            && optVal(PlayerAccount.createStandardEquipItem(274), 18) == 10 && optVal(PlayerAccount.createStandardEquipItem(309), 88) == 6,
            "Sai chỉ số Phụ kiện #248/#249/#274/#309");

        int[] allMounts = {213, 179, 217, 272, 446, 451, 266, 452, 453};
        List<PlayerAccount.ItemInst> shopList = ExtendedEquipManager.buildShopMountsAndAccs();
        PlayerAccount buyer = mkPlayer(9804, "MountBuyer", 30);
        for (int map : new int[]{28, 79}) {
            buyer.mapId = map; buyer.gem = 10_000L; Arrays.fill(buyer.bagItems, null);
            for (int mid : allMounts) {
                check(shopList.stream().anyMatch(i -> i.templateId == mid) && ShopManager.isPurchasableInShop(buyer, mid), "Shop #" + map + " thiếu #" + mid);
                ShopManager.handleShopBuy(buyer, 0, mid, 1);
                check(buyer.countItemInBag(mid) == 1, "Mua #" + mid + " thất bại");
                ExtendedEquipManager.MountSpec ms = ExtendedEquipManager.getMountSpec(mid);
                PlayerAccount.ItemInst mt = PlayerAccount.createStandardEquipItem(mid);
                buyer.bodyItems[6] = mt; buyer.recalcStats(true);
                long expSpd = Math.round(ms.moveSpeed * (1.0 + ms.movePct / 100.0));
                check(optVal(mt, 44) == ms.movePct && buyer.moveSpeed == expSpd && buyer.flySpeed == expSpd, "Ván bay #" + mid + " sai tốc độ");
            }
        }
        PlayerAccount.ItemInst legacyMount = new PlayerAccount.ItemInst(213, 1);
        ExtendedEquipManager.normalizeLegacyEquipStats(legacyMount);
        check(optVal(legacyMount, 44) == 5 && optVal(legacyMount, 11) == 2500, "N3 migrate thú cưỡi cũ #213 phải đủ opt 44 & flat HP");

        check(optVal(PlayerAccount.createStandardEquipItem(265), 44) == 10 && optVal(PlayerAccount.createStandardEquipItem(271), 130) == 5
            && optVal(PlayerAccount.createStandardEquipItem(410), 119) == 5 && optVal(PlayerAccount.createStandardEquipItem(267), 119) == 8
            && optVal(PlayerAccount.createStandardEquipItem(383), 18) == 6 && optVal(PlayerAccount.createStandardEquipItem(385), 44) == 10,
            "Sai options Pet bay / Đeo lưng / Danh hiệu");

        PlayerAccount.ItemInst soul = PlayerAccount.createStandardEquipItem(176);
        soul.embeddedCostumes = new CopyOnWriteArrayList<>(List.of(
            PlayerAccount.createStandardEquipItem(312), PlayerAccount.createStandardEquipItem(500),
            PlayerAccount.createStandardEquipItem(426), PlayerAccount.createStandardEquipItem(280), PlayerAccount.createStandardEquipItem(478)));
        for (PlayerAccount.ItemInst sub : soul.embeddedCostumes)
            for (PlayerAccount.ItemOpt op : CostumeSoulManager.buildScaledOptions(sub)) check(op.id != 70 && op.id != 74, "Soul cấm opt " + op.id);
        PlayerAccount hold = mkPlayer(9805, "SoulDiversity", 50);
        hold.mapId = 54; hold.bodyItems[8] = soul; hold.recalcStats(true);
        check(!ExtendedEquipManager.hasColdResist(hold) && ExtendedEquipManager.isColdDebuffActive(hold), "Soul cấm kháng lạnh");
        check(!hold.diversityStats.lowHpAtkBoost20 && hold.diversityStats.absorbDmgToKiPct == 0 && hold.diversityStats.petTnsmBonusPct == 2
            && hold.diversityStats.pctMobAtk == 1 && hold.diversityStats.flatMobAtk == 100L && hold.diversityStats.critDmgTakenRedPct == 1
            && hold.diversityStats.socolaDurRedPct == 5, "CostumeSoul sai 10% Half-Up");
    }

    private static void verifyAll15OptionLiveMechanics() throws Exception {
        long now = System.currentTimeMillis();
        GameWorld.ZoneInstance z = GameWorld.getZone(44, (byte) 0);
        PlayerAccount atk = mkPlayer(9810, "DivAtk", 50), vic = mkPlayer(9811, "DivVic", 50);
        atk.mapId = 44; vic.mapId = 44; atk.currentZone = z; vic.currentZone = z; atk.pkType = 3; vic.pkType = 3;
        z.players.add(atk); z.players.add(vic);
        try {
            PlayerAccount.ItemInst custom = new PlayerAccount.ItemInst(157, 1);
            Collections.addAll(custom.options, new PlayerAccount.ItemOpt(14, 500), new PlayerAccount.ItemOpt(76, 1),
                new PlayerAccount.ItemOpt(128, 50), new PlayerAccount.ItemOpt(22, 2000), new PlayerAccount.ItemOpt(44, 40),
                new PlayerAccount.ItemOpt(70, 1), new PlayerAccount.ItemOpt(73, 1), new PlayerAccount.ItemOpt(130, 15), new PlayerAccount.ItemOpt(129, 70));
            atk.bodyItems[4] = custom; atk.recalcStats(true);
            check(atk.diversityStats.pctMobAtk == 60 && atk.diversityStats.flatPierce == 1500 && atk.diversityStats.pctMoveSpeed == 30
                && atk.diversityStats.skillCdrPct == 25 && atk.diversityStats.petTnsmBonusPct == 50 && atk.diversityStats.lowHpAtkBoost20, "Sai clamp");
            check(ItemOptionDiversityHelper.applyPvEMobBonus(atk, 1_000L, now) == 2_400L, "PvE bonus sai");
            atk.hp = atk.maxHp / 4L; check(ItemOptionDiversityHelper.applyLowHpAtkBoost(atk, 1_000L) == 1_200L, "#70 <50% HP sai");
            atk.hp = atk.maxHp; check(ItemOptionDiversityHelper.applyLowHpAtkBoost(atk, 1_000L) == 1_000L, "#70 >=50% HP sai");
            check(ItemOptionDiversityHelper.applySkillCooldownReduction(atk, 10_000L) == 7_500L, "CDR 25% sai");

            // Must-fix #6a: PacketWriter.sendSkillBarAndCooldowns trừ computeCooldownOffsetMs trên lastUse > 0
            atk.skills.put(9, 1);
            int off9 = SkillCastDispatcher.computeCooldownOffsetMs(atk, 9, 1);
            check(off9 > 0, "computeCooldownOffsetMs phải > 0 khi có CDR");
            ClanSmokeTest.MockConn cdConn = new ClanSmokeTest.MockConn();
            long tUse = 1_700_000_000_000L; atk.lastSkillUseMs.put(9, tUse);
            PacketWriter.sendSkillBarAndCooldowns(cdConn, atk);
            ClanSmokeTest.SentPkt p28 = cdConn.lastCmdSub(28, 3);
            long wireLu = -1L;
            if (p28 != null) try (var dis = new DataInputStream(new ByteArrayInputStream(p28.data))) {
                dis.readByte();
                for (int i = 0, n = dis.readByte() & 0xFF; i < n; i++) { int sid = dis.readByte() & 0xFF; long lu = dis.readLong(); if (sid == 9) wireLu = lu; }
            }
            check(p28 != null && wireLu == Math.max(1L, tUse - off9), "sendSkillBarAndCooldowns phải sync CDR offset: " + wireLu);

            GameWorld.LiveMob mob = new GameWorld.LiveMob();
            mob.mobId = 98901; mob.templateId = 1; mob.level = 50; mob.baseMaxHp = 5_000_000L; mob.maxHp = 5_000_000L; mob.hp = 5_000_000L;
            atk.attack = 1_000L; atk.crit = 0L; atk.bodyItems[4] = null; atk.recalcStats(true);
            long baseMobHit = CombatDamageEngine.applyMobDamage(z, atk, mob, 100, false, 0);
            atk.bodyItems[4] = custom; atk.recalcStats(true); atk.attack = 1_000L; atk.crit = 0L;
            check(CombatDamageEngine.applyMobDamage(z, atk, mob, 100, false, 0) >= Math.round((baseMobHit + 500L) * 1.55), "#14/#76/#128 sai");

            PlayerAccount.ItemInst vicCos = new PlayerAccount.ItemInst(280, 1);
            Collections.addAll(vicCos.options, new PlayerAccount.ItemOpt(49, 30), new PlayerAccount.ItemOpt(74, 1),
                new PlayerAccount.ItemOpt(50, 50), new PlayerAccount.ItemOpt(85, 50));
            vic.bodyItems[4] = vicCos; vic.recalcStats(true);
            vic.defense = 1_500L; vic.dodgePct = 0; vic.hp = vic.maxHp; vic.mp = 0L;
            long pvpCrit = CombatDamageEngine.applyActorHitToPlayer(z, atk.playerId, atk.name, vic, 10_000L, true, 0, now, false, false);
            check(pvpCrit == 7_000L && vic.mp == 140L, "#22/#49/#74 sai: dmg=" + pvpCrit + ", mp=" + vic.mp);
            check(ItemOptionDiversityHelper.reduceBlindDurationMs(vic, 4_000L) == 2_000L && ItemOptionDiversityHelper.reduceBlindDurationMs(vic, 1_000L) == 800L, "#50 sai");
            check(ItemOptionDiversityHelper.reduceSocolaDurationMs(vic, 10_000L) == 5_000L && NroSkillPvpHelper.applySocolaHitIfVulnerable(z, vic, 10_000, 20, now)
                && vic.socolaUntilMs == now + 5_000L, "#85 giảm Sôcôla sai");

            // N2: DCTT #41 PvP blind respects #50
            atk.x = 500f; atk.y = 300f; vic.x = 560f; vic.y = 300f; atk.attack = 1_000L; vic.hp = vic.maxHp; vic.blindUntilMs = 0L; vic.socolaUntilMs = 0L;
            long tDctt = System.currentTimeMillis();
            EarthSkillExecutor.tryExecute(z, atk, 41, 7, 7, DataMain.SKILLS.get(41).getLevel(7), 200, 0L, 1, vic.playerId, tDctt);
            int rawDctt = DataMain.getSkillExtraDurationMs(41, 7, 4_000);
            check(vic.blindUntilMs == tDctt + ItemOptionDiversityHelper.reduceBlindDurationMs(vic, rawDctt), "N2 DCTT #41 PvP phải giảm mù theo #50");
            vic.blindUntilMs = 0L; vic.clientStunLocked = false;

            ClanDataStore.ClanRecord mockClan = new ClanDataStore.ClanRecord(); mockClan.id = 999888; mockClan.iconId = 1;
            ClanDataStore.CLANS_BY_ID.put(mockClan.id, mockClan);
            try {
                atk.clanId = mockClan.id; vic.clanId = mockClan.id;
                atk.bodyItems[4].options.add(new PlayerAccount.ItemOpt(71, 1)); atk.bodyItems[4].options.add(new PlayerAccount.ItemOpt(75, 1));
                atk.recalcStats(true); atk.x = 500f; atk.y = 300f; vic.x = 800f; vic.y = 300f; vic.hp = vic.maxHp;
                check(ItemOptionDiversityHelper.getClanProximityDefBonus(z, atk) == 100L && ItemOptionDiversityHelper.getClanProximityExpPct(z, atk) == 2, "#71/#75 gần sai");
                vic.x = 1200f;
                check(ItemOptionDiversityHelper.getClanProximityDefBonus(z, atk) == 0L && ItemOptionDiversityHelper.getClanProximityExpPct(z, atk) == 0, "#71/#75 xa sai");

                PetManager.grantOrReplaceDisciple(atk, false, false); atk.pet.level = 50; atk.pet.bonusExpPct = 0;
                long petTn50 = PetNroParityHelper.computePetSelfCombatTiemNang(atk, mob, 1_000L, now);
                atk.diversityStats.petTnsmBonusPct = 0;
                long petTn0 = PetNroParityHelper.computePetSelfCombatTiemNang(atk, mob, 1_000L, now);
                check(petTn50 == Math.round(petTn0 * 1.50), "#129 TNSM Đệ sai");
            } finally { ClanDataStore.CLANS_BY_ID.remove(mockClan.id); }
        } finally { z.players.remove(atk); z.players.remove(vic); }
    }

    private static void verifyClanPassivesAndSkills() {
        long[][] iconExpect = {
            {1, 2_000, 0, 0, 0, 5, 0, 0, 0, 0, 0}, {2, 8_000, 8_000, 0, 0, 0, 0, 0, 4, 0, 0},
            {3, 5_000, 5_000, 0, 150, 0, 0, 0, 0, 0, 0}, {4, 0, 0, 800, 0, 0, 0, 0, 0, 6, 0},
            {5, 0, 0, 450, 0, 0, 0, 4, 0, 0, 0}, {6, 0, 0, 150, 0, 0, 5, 0, 0, 0, 0}, {7, 6_000, 0, 0, 300, 0, 0, 0, 0, 0, 6}
        };
        ClanIconSkillConfig.ClanPassiveBonus cp = new ClanIconSkillConfig.ClanPassiveBonus();
        for (long[] r : iconExpect) {
            cp.reset(); ClanIconSkillConfig.accumulateIconPassive((int) r[0], cp);
            check(cp.flatHp == r[1] && cp.flatMp == r[2] && cp.flatAtk == r[3] && cp.flatDef == r[4] && cp.expPct == r[5] && cp.goldPct == r[6]
                && cp.critDmgPct == r[7] && cp.regen30sPct == r[8] && cp.piercePct == r[9] && cp.reflectPct == r[10], "Sai Icon #" + r[0]);
        }
        ClanDataStore.ClanRecord cl = new ClanDataStore.ClanRecord(); cl.iconId = 4; Arrays.fill(cl.skillTiers, 1);
        ClanIconSkillConfig.computeMemberPassiveBonus(cl, cp);
        check(cp.clanProximityExp && cp.clanProximityDef && cp.flatHp == 10_000L && cp.flatMp == 10_000L
            && cp.flatAtk == 1_500L && cp.critDmgPct == 6 && cp.flatDef == 400L && cp.piercePct == 6, "Sai Clan B3 + Icon #4");

        // Must-fix #5: ClanManager.createClan ngay lập tức recalc nội tại Icon & gửi full refresh
        GameWorld.ZoneInstance z5 = GameWorld.getZone(5, (byte) 0);
        PlayerAccount f1 = mkPlayer(9830, "DivClanF1", 40), f2 = mkPlayer(9831, "DivClanF2", 40);
        f1.conn = new ClanSmokeTest.MockConn(); f1.gem = 1_000L; f1.mapId = 5; z5.players.add(f1);
        f2.conn = new ClanSmokeTest.MockConn(); f2.gem = 1_000L; f2.mapId = 5; z5.players.add(f2);
        long baseHp1 = f1.maxHp, baseAtk2 = f2.attack;
        try {
            ClanManager.createClan(f1, "DivIconOne", 1); ClanManager.createClan(f2, "DivIconFour", 4);
            check(f1.clanId > 0 && f1.maxHp == baseHp1 + 2_000L && ((ClanSmokeTest.MockConn) f1.conn).lastCmdSub(52, 0) != null, "createClan #1 +2k HP");
            check(f2.clanId > 0 && f2.attack == baseAtk2 + 800L && ((ClanSmokeTest.MockConn) f2.conn).lastCmdSub(52, 0) != null, "createClan #4 +800 SD");
        } finally {
            z5.players.remove(f1); z5.players.remove(f2);
            synchronized (ClanDataStore.CLAN_LOCK) {
                if (f1.clanId > 0) { ClanDataStore.CLANS_BY_ID.remove(f1.clanId); ClanDataStore.CLAN_NAME_INDEX.remove("diviconone"); }
                if (f2.clanId > 0) { ClanDataStore.CLANS_BY_ID.remove(f2.clanId); ClanDataStore.CLAN_NAME_INDEX.remove("diviconfour"); }
            }
        }
    }

    private static void verifyFoodsTier2AndAllConsumableBuffs() throws Exception {
        PlayerAccount p = mkPlayer(9820, "FoodTester", 50);
        ClanSmokeTest.MockConn fConn = new ClanSmokeTest.MockConn(); p.conn = fConn;
        PetManager.grantOrReplaceDisciple(p, false, false); p.pet.level = 50; p.recalcStats(true);
        long bHp = p.maxHp, bMp = p.maxMp, bAtk = p.attack, bDef = p.defense, bPetAtk = p.pet.attack, bReg = p.hpRegen;

        for (int fid : new int[]{224, 225, 226, 227}) { p.bagItems[0] = new PlayerAccount.ItemInst(fid, 1); ItemUseManager.useConsumable(p, 0, 1); }
        long now = System.currentTimeMillis();
        check(!p.hasActiveItemBuff(224, now) && !p.hasActiveItemBuff(225, now) && !p.hasActiveItemBuff(226, now)
            && p.hasActiveItemBuff(227, now) && fConn.lastCmdSub(100, 0) != null, "#227 ghi đè & sync Đệ");
        check(p.hpRegen == bReg + 800L && p.mpRegen == bReg + 800L && p.attack == Math.round((bAtk + 1_200L) * 1.10)
            && p.pet.attack == Math.round((bPetAtk + 1_200L) * 1.10), "#227 Gà quay sai");
        fConn.sent.clear(); p.bagItems[0] = new PlayerAccount.ItemInst(226, 1); ItemUseManager.useConsumable(p, 0, 1);
        check(!p.hasActiveItemBuff(227, System.currentTimeMillis()) && p.crit == 100L && p.pet.attack == bPetAtk && fConn.lastCmdSub(100, 0) != null, "#226 ghi đè #227");

        Path tmpDir = Files.createTempDirectory("food_json_"), prevDir = PlayerAccount.saveDir;
        try {
            PlayerAccount.saveDir = tmpDir; p.bagItems[0] = new PlayerAccount.ItemInst(227, 1); ItemUseManager.useConsumable(p, 0, 1);
            long tFreeze = System.currentTimeMillis(); p.freezeItemBuffTimersOnLogout(tFreeze);
            check(p.saveImmediate(), "saveImmediate food thất bại");
            PlayerAccount loaded = PlayerAccount.loadFromJson(tmpDir.resolve(p.username + ".json"));
            check(loaded != null && loaded.savedItemBuffRemMs.getOrDefault(227, 0L) >= 590_000L, "JSON roundtrip #227 sai");
            long tResume = tFreeze + 2_000L; loaded.resumeItemBuffTimersOnLogin(tResume); loaded.recalcStats(true);
            check(loaded.hasActiveItemBuff(227, tResume) && !loaded.hasActiveItemBuff(226, tResume), "Resume #227 sai");
        } finally {
            PlayerAccount.saveDir = prevDir;
            try (var st = Files.walk(tmpDir)) { st.sorted(Comparator.reverseOrder()).forEach(f -> { try { Files.deleteIfExists(f); } catch (Exception ignored) {} }); }
        }

        // Tier 2 ghi đè Tier 1 + Must-fix #3: Tier 1 cấm ghi đè Tier 2 đang bật
        PlayerAccount b = mkPlayer(9821, "BuffMatrix", 50);
        for (int[] pair : new int[][]{{317, 306}, {318, 307}, {308, 319}}) {
            b.bagItems[0] = new PlayerAccount.ItemInst(pair[0], 1); ItemUseManager.useConsumable(b, 0, 1);
            b.bagItems[0] = new PlayerAccount.ItemInst(pair[1], 1); ItemUseManager.useConsumable(b, 0, 1);
            check(!b.hasActiveItemBuff(pair[0], System.currentTimeMillis()) && b.hasActiveItemBuff(pair[1], System.currentTimeMillis()), "#" + pair[1] + " ghi đè #" + pair[0]);
            b.bagItems[0] = new PlayerAccount.ItemInst(pair[0], 1); ItemUseManager.useConsumable(b, 0, 1);
            check(b.bagItems[0] != null && b.bagItems[0].quantity == 1 && !b.hasActiveItemBuff(pair[0], System.currentTimeMillis())
                && b.hasActiveItemBuff(pair[1], System.currentTimeMillis()), "Tier 1 #" + pair[0] + " cấm ghi đè Tier 2 #" + pair[1]);
        }
        check(b.maxHp == Math.round((bHp + 25_000L) * 2.20) && b.maxMp == Math.round((bMp + 25_000L) * 2.20)
            && b.getItemDamageReductionPct(System.currentTimeMillis()) == 60 && b.defense == bDef + 800L, "Sai Buff Cấp 2");

        b.itemBuffUntilMs.clear(); b.bagItems[0] = new PlayerAccount.ItemInst(254, 1); ItemUseManager.useConsumable(b, 0, 1);
        check(b.attack == bAtk + 1_500L && ItemOptionDiversityHelper.applyPvEMobBonus(b, 1_000L, System.currentTimeMillis()) == 1_100L, "#254 sai");
        b.itemBuffUntilMs.clear(); b.bagItems[0] = new PlayerAccount.ItemInst(238, 1); ItemUseManager.useConsumable(b, 0, 1);
        check(b.maxHp == Math.round(bHp * 1.30) && b.maxMp == Math.round(bMp * 1.30) && b.attack == Math.round((bAtk + 1_000L) * 1.15), "#238 sai");
        b.itemBuffUntilMs.clear(); b.bagItems[0] = new PlayerAccount.ItemInst(222, 1); ItemUseManager.useConsumable(b, 0, 1);
        check(b.bonusExpPct == 50 && b.bonusGoldPct == 20, "#222 sai");
        b.itemBuffUntilMs.clear(); b.bagItems[0] = new PlayerAccount.ItemInst(237, 1); ItemUseManager.useConsumable(b, 0, 1);
        check(b.bonusExpPct == 50 && ItemOptionDiversityHelper.applyPvEMobBonus(b, 1_000L, System.currentTimeMillis()) == 1_100L, "#237 sai");

        b.hp = 100L; b.mp = 100L; b.stamina = 0; b.bagItems[0] = new PlayerAccount.ItemInst(258, 1); ItemUseManager.useConsumable(b, 0, 1);
        check(b.stamina == b.maxStamina && b.hp == 100L + b.maxHp / 2L && b.mp == 100L + b.maxMp / 2L, "#258 Táo đỏ sai");
        b.hp = 100L; b.mp = 100L; b.stamina = 0; b.bagItems[0] = new PlayerAccount.ItemInst(259, 1); ItemUseManager.useConsumable(b, 0, 1);
        check(b.stamina == b.maxStamina && b.hp == b.maxHp && b.mp == b.maxMp, "#259 Táo vàng sai");

        // Must-fix #4 & #1: Full HP/KI/TL, Kiệt sức (hp=0), và CC chặn dùng vật phẩm không tiêu hao
        b.hp = b.maxHp; b.mp = b.maxMp; b.stamina = b.maxStamina;
        for (int aid : new int[]{258, 259}) {
            b.bagItems[0] = new PlayerAccount.ItemInst(aid, 1); ItemUseManager.useConsumable(b, 0, 1);
            check(b.bagItems[0] != null && b.bagItems[0].quantity == 1, "Đầy HP/KI/TL phải từ chối #" + aid);
        }
        b.itemBuffUntilMs.clear();
        for (int cid : new int[]{258, 259, 306, 254}) {
            b.hp = 0L; b.blindUntilMs = 0L; b.bagItems[0] = new PlayerAccount.ItemInst(cid, 1); ItemUseManager.useConsumable(b, 0, 1);
            check(b.bagItems[0] != null && b.bagItems[0].quantity == 1 && b.hp == 0L && !b.hasActiveItemBuff(cid, System.currentTimeMillis()), "Kiệt sức cấm #" + cid);
            b.hp = 100L; b.blindUntilMs = System.currentTimeMillis() + 5_000L; b.bagItems[0] = new PlayerAccount.ItemInst(cid, 1); ItemUseManager.useConsumable(b, 0, 1);
            check(b.bagItems[0] != null && b.bagItems[0].quantity == 1 && b.hp == 100L && !b.hasActiveItemBuff(cid, System.currentTimeMillis()), "CC cấm #" + cid);
        }
        b.blindUntilMs = 0L; b.hp = b.maxHp; b.itemBuffUntilMs.clear();
        for (int cid = 418; cid <= 423; cid++) { b.bagItems[0] = new PlayerAccount.ItemInst(cid, 1); ItemUseManager.useConsumable(b, 0, 1); }
        check(b.bonusExpPct == 20 && b.bonusGoldPct == 20 && b.dodgePct == 6 && b.defense == bDef + 300L
            && b.crit == 150L && b.critDmgPct == 1_100L && b.maxHp == Math.round((bHp + 10_000L) * 1.30)
            && b.maxMp == Math.round((bMp + 10_000L) * 1.30) && b.attack == Math.round((bAtk + 1_000L) * 1.10)
            && ItemOptionDiversityHelper.applyPvEMobBonus(b, 1_000L, System.currentTimeMillis()) == 1_500L, "6 Kẹo #418..#423 sai");

        // Must-fix #2 & N1: autoUseApple bỏ qua type=19 (#224/#306), chỉ ăn type=31 (#258), và hết hạn #227 sync Đệ
        GameWorld.ZoneInstance z5 = GameWorld.getZone(5, (byte) 0); ClanSmokeTest.MockConn mc = new ClanSmokeTest.MockConn();
        b.mapId = 5; b.zoneId = 0; b.conn = mc; b.autoUseApple = true; b.stamina = 0; b.lastServerAutoAppleMs = 0L;
        Arrays.fill(b.bagItems, null); b.bagItems[0] = new PlayerAccount.ItemInst(224, 1); b.bagItems[1] = new PlayerAccount.ItemInst(306, 1);
        z5.players.add(b);
        try {
            MobZoneAiLoop.tickWorld();
            check(b.countItemInBag(224) == 1 && b.countItemInBag(306) == 1 && b.stamina == 0, "autoUseApple cấm đốt type=19");
            b.bagItems[2] = new PlayerAccount.ItemInst(258, 1); b.lastServerAutoAppleMs = 0L;
            MobZoneAiLoop.tickWorld();
            check(b.countItemInBag(258) == 0 && b.countItemInBag(224) == 1 && b.countItemInBag(306) == 1 && b.stamina == b.maxStamina, "autoUseApple chỉ ăn #258");
            PetManager.grantOrReplaceDisciple(b, false, false);
            b.itemBuffUntilMs.put(227, System.currentTimeMillis() - 10L); mc.sent.clear();
            MobZoneAiLoop.tickWorld();
            check(!b.hasActiveItemBuff(227, System.currentTimeMillis()) && mc.lastCmdSub(100, 0) != null, "N1 hết hạn #227 phải sync Đệ");
        } finally { z5.players.remove(b); }
    }
}
