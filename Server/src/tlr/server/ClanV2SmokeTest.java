package tlr.server;

import java.io.*;
import java.util.*;

import static tlr.server.ClanSmokeTest.*;

/**
 * Smoke test chi tiết Bang hội V2 (<= 400 dòng):
 *  - 7 Biểu tượng 3 Bậc (100/300/800 Ngọc), sức chứa 10..15, mốc EXP Bang (500k..1B), Max Lv.80 ally vẫn góp EXP Bang
 *  - 5 Kỹ năng Bang mở tuần tự bởi Bang chủ & Bang phó bằng #247 (trừ Rương bang trước -> Hành trang), tự co giãn theo Bậc Biểu tượng
 *  - Cửa hàng Bang shopId=600 (2 Tab: Biểu tượng 174 & Vật phẩm 170/174), bảo toàn Quỹ khi Rương đầy, Rương Bang cất/rút/phát Tab 2 & #247
 *  - Avatar 6 chữ số cmd=95 sub=29 & BagEquipManager đồng bộ cải trang Ô 4, gỡ #247 khỏi Shop Satan, World Boss cuối phase rớt #247 (25/40/55%).
 */
public final class ClanV2SmokeTest {
    private ClanV2SmokeTest() {}

    static int verifyV2(GameWorld.ZoneInstance z) throws Exception {
        int c = 0;
        c += verifyIconConfigAndThresholds(z);
        c += verifySequentialSkillsAndIconTierScaling(z);
        c += verifyClanShop600AndChest(z);
        c += verifyAvatarSyncAndBossDrop247(z);
        return c;
    }

    private static int verifyIconConfigAndThresholds(GameWorld.ZoneInstance z) {
        check(ClanIconSkillConfig.getIconTier(1) == 1 && ClanIconSkillConfig.getIconGemPrice(1) == 100, "#302 Mầm xanh phải Bậc 1 / 100N");
        check(ClanIconSkillConfig.getIconTier(6) == 1 && ClanIconSkillConfig.getIconGemPrice(6) == 100, "#314 Cỏ 4 lá phải Bậc 1 / 100N");
        check(ClanIconSkillConfig.getIconTier(5) == 2 && ClanIconSkillConfig.getIconGemPrice(5) == 300, "#301 Oozaru phải Bậc 2 / 300N");
        check(ClanIconSkillConfig.getIconTier(3) == 2 && ClanIconSkillConfig.getIconGemPrice(3) == 300, "#299 Hirudegarn phải Bậc 2 / 300N");
        check(ClanIconSkillConfig.getIconTier(2) == 3 && ClanIconSkillConfig.getIconGemPrice(2) == 800, "#298 Porunga phải Bậc 3 / 800N");
        check(ClanIconSkillConfig.getIconTier(4) == 3 && ClanIconSkillConfig.getIconGemPrice(4) == 800, "#300 Cell Max phải Bậc 3 / 800N");
        check(ClanIconSkillConfig.getIconTier(7) == 3 && ClanIconSkillConfig.getIconGemPrice(7) == 800, "#313 BA phải Bậc 3 / 800N");

        int[] expCaps = {0, 10, 11, 11, 12, 12, 13, 13, 14, 14, 15};
        for (int lv = 1; lv <= 10; lv++) {
            check(ClanManager.getMaxMembers(lv) == expCaps[lv], "Sai sức chứa Lv." + lv);
        }
        check(ClanIconSkillConfig.LEVEL_EXP_THRESHOLDS[2] == 500_000L
            && ClanIconSkillConfig.LEVEL_EXP_THRESHOLDS[10] == 1_000_000_000L, "Sai ngưỡng EXP Bang Lv.2 / Lv.10");

        // Đồng đội Max Lv.80 vẫn tích EXP Bang & kích hoạt lên cấp Bang
        PlayerAccount ld = mkPlayer(z, 9601, "ExpLeader", 1, 80, 400f);
        PlayerAccount max80 = mkPlayer(z, 9602, "Max80Ally", 1, 80, 460f);
        ld.gem = 500L;
        ClanManager.createClan(ld, "ExpFarmV2", 1);
        ClanDataStore.ClanRecord cl = ClanManager.getPlayerClan(ld);
        ClanJoinInviteService.requestJoinClan(max80, cl.id);
        ClanJoinInviteService.reviewJoinRequest(ld, max80.playerId, true);

        GameWorld.LiveMob highMob = new GameWorld.LiveMob();
        highMob.mobId = 88901; highMob.templateId = 1; highMob.level = 80; highMob.maxHp = 5_000_000L; highMob.hp = 5_000_000L;
        max80.exp = 0L;
        ClanPartyFarmService.shareHitExpToClanAllies(z, ld, highMob, 400_000L, 1_000L);
        check(max80.exp == 0L && cl.contributionPoints > 0L, "Đồng đội Lv.80 không nhận EXP cá nhân nhưng vẫn phải cộng EXP Bang");

        ClanManager.addFarmContribution(ld, 500_000L);
        check(cl.level >= 2, "Đạt 500,000 EXP Bang phải lên Bang Lv.2");
        ClanManager.addFarmContribution(ld, 1_000_000_000L);
        check(cl.level == 10, "Đạt 1 tỷ EXP Bang phải lên Bang Lv.10");
        ClanMembershipService.disbandClan(ld);
        z.players.removeAll(Arrays.asList(ld, max80));
        return 11;
    }

    private static int verifySequentialSkillsAndIconTierScaling(GameWorld.ZoneInstance z) throws Exception {
        PlayerAccount ld = mkPlayer(z, 9611, "SkillLead", 1, 50, 400f);
        PlayerAccount dep = mkPlayer(z, 9612, "SkillDep", 2, 50, 440f);
        PlayerAccount reg = mkPlayer(z, 9613, "SkillReg", 3, 50, 480f);
        ld.gem = 2_000L;
        ClanManager.createClan(ld, "SkillTier", 1); // Bậc 1 (100N)
        ClanDataStore.ClanRecord cl = ClanManager.getPlayerClan(ld);
        ClanJoinInviteService.requestJoinClan(dep, cl.id); ClanJoinInviteService.reviewJoinRequest(ld, dep.playerId, true);
        ClanJoinInviteService.requestJoinClan(reg, cl.id); ClanJoinInviteService.reviewJoinRequest(ld, reg.playerId, true);
        ClanMembershipService.setDeputyRole(ld, dep.playerId, true);

        // Chặn thành viên thường & kiểm tra thiếu #247 + kiểm tra thứ tự Cấp bang
        reg.addItemToBag(new PlayerAccount.ItemInst(247, 10));
        ClanSkillChestService.unlockNextSkill(reg);
        check(cl.skills.get(0).level == 0 && reg.countItemInBag(247) == 10, "Thành viên thường không được mở kỹ năng");

        ClanSkillChestService.unlockNextSkill(dep);
        check(cl.skills.get(0).level == 0, "Thiếu #247 phải chặn mở Kỹ năng 1");

        // Ô 1: chặn khi đang giao dịch -> rồi trừ Rương bang trước (1) -> còn dư trong Rương cho sau, Ô 2 bị khóa vì Bang Lv.1 < Lv.3
        cl.chestItems[0] = new PlayerAccount.ItemInst(247, 3);
        dep.addItemToBag(new PlayerAccount.ItemInst(247, 4));
        PlayerTradeManager.resetForTest();
        PlayerTradeManager.handleCmd91At(dep, pktTradeInt(0, reg.playerId), 1_000L);
        PlayerTradeManager.handleCmd91At(reg, pktTradeInt(1, dep.playerId), 1_100L);
        check(PlayerTradeManager.isInActiveTrade(dep.playerId), "Phải mở được phiên giao dịch test");
        ClanSkillChestService.unlockNextSkill(dep);
        check(cl.skills.get(0).level == 0 && cl.chestItems[0].quantity == 3 && dep.countItemInBag(247) == 4,
            "Đang giao dịch không được mở kỹ năng hay tiêu hao #247");
        PlayerTradeManager.resetForTest();

        ClanSkillChestService.unlockNextSkill(dep); // Bang phó mở Ô 1 (tốn 1 ở rương -> rương còn 2, túi còn 4)
        check(cl.skills.get(0).level == 1 && cl.chestItems[0].quantity == 2 && dep.countItemInBag(247) == 4,
            "Bang phó phải mở được Ô 1 và trừ #247 từ Rương bang trước");
        ClanSkillChestService.unlockNextSkill(ld); // Ô 2 cần Bang Lv.3
        check(cl.skills.get(1).level == 0, "Bang Lv.1 không được mở Ô 2 (cần Lv.3)");

        // Nâng cấp bang lên Lv.10 & mở Ô 2 (trừ 2 từ rương + 3 từ túi dep = 5), Ô 3..5
        cl.level = 10;
        ClanSkillChestService.unlockNextSkill(dep);
        check(cl.skills.get(1).level == 1 && cl.chestItems[0] == null && dep.countItemInBag(247) == 1,
            "Mở Ô 2 (5 cờ) phải trừ hết 2 cờ rương rồi lấy thêm 3 cờ túi Bang phó");

        ld.addItemToBag(new PlayerAccount.ItemInst(247, 55));
        ClanSkillChestService.unlockNextSkill(ld); // Ô 3: 10
        ClanSkillChestService.unlockNextSkill(ld); // Ô 4: 15
        ClanSkillChestService.unlockNextSkill(ld); // Ô 5: 30
        check(cl.skills.get(4).level == 1 && ld.countItemInBag(247) == 0, "Mở đủ 5 kỹ năng phải tốn 10+15+30=55 cờ còn lại");

        // upgradeOrSwapSkill phải là no-op gửi toast
        ClanSkillChestService.upgradeOrSwapSkill(ld, 1);
        check(((MockConn) ld.conn).lastToast().contains("Bậc Biểu tượng"), "cmd=95 sub=18 phải là no-op giải thích B1/B2/B3");

        // Kiểm tra Bậc 1 (icon #302: +2k HP/+5% TNSM; skill B1: 5/10/5/2/3 + phẳng 2k HP-KI / 150 SĐ / +2% STCM / 100 Giáp)
        long baseHp50 = 50 * 400L, baseMp50 = 50 * 400L, baseAtk50 = 50 * 20L, baseCrit50 = 50L;
        reg.recalcStats(true);
        check(reg.bonusExpPct == 10 && reg.bonusGoldPct == 5
            && reg.maxHp == Math.round((baseHp50 + 4_000L) * 1.10) && reg.maxMp == Math.round((baseMp50 + 2_000L) * 1.10)
            && reg.attack == Math.round((baseAtk50 + 150L) * 1.05) && reg.crit == baseCrit50 + 20L
            && reg.critDmgPct == 1_020L && reg.defense == 200L && reg.dodgePct == 3,
            "Kỹ năng Bang Bậc 1 sai stat (hp=" + reg.maxHp + ", atk=" + reg.attack + ", crit=" + reg.crit + ", dodge=" + reg.dodgePct + ")");

        // Đổi sang Bậc 2 (#299 id=3, 300N: +5k HP-KI/+150 Giáp; skill B2: 10/15/10/4/6 + phẳng 5k/350/+4% STCM/200)
        cl.gemFund = 1_200L;
        ClanSkillChestService.handleClanShopBuy(dep, 0, 299, 1);
        check(cl.iconId == 3 && cl.iconTier == 2 && cl.gemFund == 900L, "Bang phó phải đổi được Biểu tượng B2 bằng 300 Ngọc quỹ");
        check(reg.bonusExpPct == 10 && reg.bonusGoldPct == 10
            && reg.maxHp == Math.round((baseHp50 + 10_000L) * 1.15) && reg.maxMp == Math.round((baseMp50 + 10_000L) * 1.15)
            && reg.attack == Math.round((baseAtk50 + 350L) * 1.10) && reg.crit == baseCrit50 + 40L
            && reg.critDmgPct == 1_040L && reg.defense == 450L && reg.dodgePct == 6,
            "Đổi Biểu tượng B2 phải lập tức cập nhật stat B2 cho thành viên online");

        // Đổi sang Bậc 3 (#300 id=4, 800N: +800 SĐ/+6% XG; skill B3: 15/25/15/6/10 + phẳng 10k/700/+6% STCM/400)
        ClanSkillChestService.buyOrEquipClanLogo(ld, 4);
        check(cl.iconId == 4 && cl.iconTier == 3 && cl.gemFund == 100L, "Đổi Biểu tượng B3 qua sub=28 phải trừ 800 Ngọc quỹ");
        check(reg.bonusExpPct == 15 && reg.bonusGoldPct == 15
            && reg.maxHp == Math.round((baseHp50 + 10_000L) * 1.25) && reg.maxMp == Math.round((baseMp50 + 10_000L) * 1.25)
            && reg.attack == Math.round((baseAtk50 + 1_500L) * 1.15) && reg.crit == baseCrit50 + 60L
            && reg.critDmgPct == 1_060L && reg.defense == 500L && reg.pierceMeleePct == 6 && reg.pierceKiPct == 6 && reg.dodgePct == 10,
            "Đổi Biểu tượng B3 phải lập tức cập nhật stat B3 cho thành viên online");

        // buildClanStatPairsLocked xuất đủ 7 cặp [optId, val]
        List<int[]> pairs = ClanSkillChestService.buildClanStatPairsLocked(cl);
        check(pairs.size() == 7 && pairs.get(0)[0] == 117 && pairs.get(1)[0] == 118
            && pairs.get(2)[0] == 41 && pairs.get(3)[0] == 42 && pairs.get(4)[0] == 43
            && pairs.get(5)[0] == 83 && pairs.get(6)[0] == 88 && pairs.get(2)[1] == 25 && pairs.get(6)[1] == 10,
            "buildClanStatPairsLocked sai 7 cặp stat B3");

        ClanMembershipService.disbandClan(ld);
        z.players.removeAll(Arrays.asList(ld, dep, reg));
        return 12;
    }

    private static int verifyClanShop600AndChest(GameWorld.ZoneInstance z) throws Exception {
        PlayerAccount ld = mkPlayer(z, 9621, "ShopLead", 1, 30, 400f);
        PlayerAccount dep = mkPlayer(z, 9622, "ShopDep", 2, 30, 450f);
        ld.gem = 500L;
        ClanManager.createClan(ld, "Shop600Clan", 1);
        ClanDataStore.ClanRecord cl = ClanManager.getPlayerClan(ld);
        ClanJoinInviteService.requestJoinClan(dep, cl.id); ClanJoinInviteService.reviewJoinRequest(ld, dep.playerId, true);
        ClanMembershipService.setDeputyRole(ld, dep.playerId, true);

        // Kiểm tra wire cmd=61 shopId=600, 2 tab, đúng giá & tiền tệ (174 vs 170)
        ClanSkillChestService.openClanShop(ld);
        SentPkt sp = ((MockConn) ld.conn).lastCmd(61);
        check(sp != null, "openClanShop phải gửi cmd=61");
        DataInputStream in = new DataInputStream(new ByteArrayInputStream(sp.data));
        check(in.readInt() == 600 && in.readBoolean() && in.readByte() == 2, "Shop bang phải có shopId=600 & 2 tab");
        check("Biểu tượng bang".equals(in.readUTF()) && in.readByte() == 7, "Tab 1 phải có 7 biểu tượng");
        int[] expLogoIds = {302, 314, 301, 299, 298, 300, 313};
        int[] expLogoPrices = {100, 100, 300, 300, 800, 800, 800};
        for (int i = 0; i < 7; i++) {
            int p1 = in.readInt(); in.readInt(); in.readBoolean(); int cur = in.readInt();
            check(p1 == expLogoPrices[i] && cur == 174 && readWireItemTplId(in) == expLogoIds[i], "Sai Tab 1 Biểu tượng #" + i);
        }
        check("Vật phẩm bang".equals(in.readUTF()) && in.readByte() == 6, "Tab 2 phải có 6 vật phẩm");
        int[] expItIds = {193, 195, 448, 239, 204, 205};
        int[] expItCosts = {50_000, 200_000, 12, 20, 40, 80};
        int[] expItCur = {170, 170, 174, 174, 174, 174};
        for (int i = 0; i < 6; i++) {
            int p1 = in.readInt(); in.readInt(); in.readBoolean(); int cur = in.readInt();
            check(p1 == expItCosts[i] && cur == expItCur[i] && readWireItemTplId(in) == expItIds[i], "Sai Tab 2 Vật phẩm #" + i);
        }

        // Mua vật phẩm Tab 2 (#193 Vàng Quỹ, #448/#204 Ngọc Quỹ), chặn mất quỹ khi Rương đầy 40/40
        cl.goldFund = 1_000_000L; cl.gemFund = 200L;
        for (int i = 0; i < ClanDataStore.MAX_CHEST_SLOTS; i++) cl.chestItems[i] = new PlayerAccount.ItemInst(1, 1);
        ClanSkillChestService.handleClanShopBuy(ld, 1, 204, 1);
        check(cl.gemFund == 200L, "Rương bang đầy 40/40 không được trừ Ngọc quỹ");

        Arrays.fill(cl.chestItems, null);
        ClanSkillChestService.handleClanShopBuy(dep, 1, 193, 2); // 2 * 50k = 100k Vàng quỹ
        ClanSkillChestService.handleClanShopBuy(dep, 1, 448, 2); // 2 * 12 = 24 Ngọc quỹ
        ClanSkillChestService.handleClanShopBuy(ld, 1, 204, 1);  // 40 Ngọc quỹ
        check(cl.goldFund == 900_000L && cl.gemFund == 136L, "Mua Tab 2 sai trừ Quỹ Vàng/Ngọc");

        // Rút/phát tất cả đồ Tab 2 + cất/rút #247 mượt
        for (int s = 0; s < 3; s++) ClanChestService.withdrawOrDistributeChestItem(dep, s, dep, 1);
        check(dep.countItemInBag(193) == 1 && dep.countItemInBag(448) == 1 && dep.countItemInBag(204) == 1,
            "Đồ mua từ Shop Bang (#193, #448, #204) phải rút/phát được từ Rương bang");
        dep.addItemToBag(new PlayerAccount.ItemInst(247, 2));
        int flagSlot = -1;
        for (int i = 0; i < dep.bagItems.length; i++) if (dep.bagItems[i] != null && dep.bagItems[i].templateId == 247) { flagSlot = i; break; }
        ClanChestService.depositBagSlotToChest(dep, flagSlot);
        int chestFlagSlot = -1;
        for (int i = 0; i < cl.chestItems.length; i++) if (cl.chestItems[i] != null && cl.chestItems[i].templateId == 247) { chestFlagSlot = i; break; }
        check(chestFlagSlot >= 0 && cl.chestItems[chestFlagSlot].quantity == 2, "Phải cất được #247 vào Rương bang");
        ClanChestService.withdrawOrDistributeChestItem(ld, chestFlagSlot, ld, 1);
        check(ld.countItemInBag(247) == 1 && cl.chestItems[chestFlagSlot].quantity == 1, "Phải rút/phát được #247 từ Rương bang");

        // Chặn mua số lượng <= 0, mua > 1 biểu tượng & mua trùng biểu tượng đang sử dụng
        cl.goldFund = 900_000L; cl.gemFund = 1_000L; cl.iconId = 1;
        ClanSkillChestService.handleClanShopBuy(ld, 1, 193, 0);
        ClanSkillChestService.handleClanShopBuy(ld, 1, 204, -3);
        ClanSkillChestService.handleClanShopBuy(ld, 0, 299, 2);
        check(cl.goldFund == 900_000L && cl.gemFund == 1_000L && cl.iconId == 1,
            "Phải chặn mua shopId=600 khi qty<=0 hoặc biểu tượng qty>1");
        ClanSkillChestService.handleClanShopBuy(ld, 0, 302, 1);
        ClanSkillChestService.buyOrEquipClanLogo(ld, 1);
        check(cl.iconId == 1 && cl.gemFund == 1_000L,
            "Phải chặn mua trùng biểu tượng bang đang dùng & giữ nguyên Quỹ Ngọc");

        ClanMembershipService.disbandClan(ld);
        z.players.removeAll(Arrays.asList(ld, dep));
        return 8;
    }

    private static int verifyAvatarSyncAndBossDrop247(GameWorld.ZoneInstance z) throws Exception {
        // 1. cmd=95 sub=29 trả avatarIconId 6 chữ số + BagEquipManager slot 4 đồng bộ tức thì
        PlayerAccount ld = mkPlayer(z, 9631, "AvatarLead", 1, 30, 400f);
        ld.gem = 500L; ClanManager.createClan(ld, "AvatarClan", 1);
        ClanDataStore.ClanRecord cl = ClanManager.getPlayerClan(ld);
        ((MockConn) ld.conn).sent.clear();
        ClanPacketWriter.sendBeanRequests(ld, cl);
        check(readFirstAvatarInSub29(((MockConn) ld.conn).lastCmdSub(95, 29)) == DataMain.CLASSES.get(1).avatarIcon,
            "Không mặc cải trang phải gửi avatarIcon 6 chữ số theo classId");

        ld.bagItems[0] = PlayerAccount.createStandardEquipItem(492); // Cải trang iconId 127000
        ((MockConn) ld.conn).sent.clear();
        BagEquipManager.handleInventoryAction(ld, (byte) 0, 0, 0);
        check(readFirstAvatarInSub29(((MockConn) ld.conn).lastCmdSub(95, 29)) == DataMain.ITEMS.get(492).iconId,
            "Mặc cải trang Ô 4 phải đẩy sub=29 với iconId cải trang 6 chữ số");
        ((MockConn) ld.conn).sent.clear();
        BagEquipManager.handleInventoryAction(ld, (byte) 1, 4, 0);
        check(readFirstAvatarInSub29(((MockConn) ld.conn).lastCmdSub(95, 29)) == DataMain.CLASSES.get(1).avatarIcon,
            "Tháo cải trang Ô 4 phải đẩy sub=29 trả về avatarIcon classId");
        ClanMembershipService.disbandClan(ld);

        // 2. Gỡ #247 khỏi Shop Satan + mô tả version_item + World Boss drop #247 (25/40/55%)
        ld.mapId = 28; ld.gem = 1_000L;
        check(!ShopManager.isPurchasableInShop(ld, 247) && !ShopManager.isGemShopItem(247),
            "#247 phải bị gỡ hoàn toàn khỏi Shop Satan");
        ShopManager.handleShopBuy(ld, 3, 247, 1);
        check(ld.countItemInBag(247) == 0 && ld.gem == 1_000L, "Mua #247 tại Shop Satan phải bị chặn");
        check(DataMain.ITEMS.get(247).desc.contains("Boss Thế Giới") && DataMain.ITEMS.get(247).desc.contains("kỹ năng Bang hội"),
            "Sai mô tả mới của #247 trong version_item");

        GameWorld.LiveMob m = new GameWorld.LiveMob(); m.isWorldBoss = true; m.worldBossId = 1;
        m.level = 30; m.bossDisplayName = "Fide"; m.bossMapId = 71;
        check(BossPhaseDeathManager.getClanFlagDropChancePct(GameWorld.getZone(71, (byte) 0), m) == 25, "Boss <Lv.45 phải 25%");
        m.level = 60; m.bossDisplayName = "Xên Hoàn Thiện"; m.bossMapId = 34;
        check(BossPhaseDeathManager.getClanFlagDropChancePct(GameWorld.getZone(34, (byte) 0), m) == 40, "Boss Lv.45..69 phải 40%");
        m.level = 75; m.bossDisplayName = "Vua Ma Giới Dabura"; m.bossMapId = 73;
        check(BossPhaseDeathManager.getClanFlagDropChancePct(GameWorld.getZone(73, (byte) 0), m) == 55, "Boss >=Lv.70 / Ma Giới phải 55%");
        m.level = 50; m.bossDisplayName = "Broly Vampa"; m.bossMapId = 55;
        check(BossPhaseDeathManager.getClanFlagDropChancePct(GameWorld.getZone(55, (byte) 0), m) == 55, "Broly Vampa phải 55%");
        m.worldBossId = -100_001;
        check(BossPhaseDeathManager.getClanFlagDropChancePct(z, m) == 0, "Boss khiêu chiến 1v1 không được rớt #247");

        // Kiểm tra thực tế: Broly Vampa cuối phase có thể rớt #247; Boss mid-phase (Fide P1 -> P2) KHÔNG rớt #247!
        BossAiManager.BossRuntime fide = BossAiManager.getRuntimeByWorldBossId(11);
        for (BossAiManager.BossRuntime r : BossSpawnSyncService.RUNTIMES_BY_PLAYER_ID.values()) {
            if (r.phases.size() >= 2 && r.actor.mapId == 71) { fide = r; break; }
        }
        check(fide != null, "Thiếu Fide đa phase để test mid-phase vs final-phase");
        GameWorld.ZoneInstance z71 = GameWorld.getZone(71, fide.actor.zoneId);
        z71.drops.clear();
        Runnable midTask;
        synchronized (BossAiManager.BOSS_LOCK) {
            fide.currentPhaseIdx = 0; fide.state = BossRuntime.STATE_ACTIVE;
            midTask = BossPhaseDeathManager.triggerNextPhaseEvolutionLocked(z71, fide, ld, 0, System.currentTimeMillis());
        }
        midTask.run();
        for (GameWorld.GroundDrop d : z71.drops.values()) {
            check(d.templateId != 247, "Mid-phase Boss KHÔNG được rớt #247");
        }
        z71.drops.clear();
        int final247Drops = 0;
        for (int r = 0; r < 30; r++) {
            z71.drops.clear();
            Runnable finTask;
            synchronized (BossAiManager.BOSS_LOCK) {
                fide.currentPhaseIdx = fide.phases.size() - 1; fide.state = BossRuntime.STATE_ACTIVE;
                finTask = BossPhaseDeathManager.startBossDyingSequenceLocked(z71, fide, ld, 0, System.currentTimeMillis());
            }
            finTask.run();
            for (GameWorld.GroundDrop d : z71.drops.values()) {
                if (d.templateId == 247) {
                    check(d.ownerPlayerId == ld.playerId && d.quantity == 1, "#247 Boss drop phải khóa 30s cho killer");
                    final247Drops++;
                }
            }
        }
        check(final247Drops > 0, "Final-phase World Boss phải rớt #247 (got 0/30)");
        z71.drops.clear();
        BossAiManager.spawnBossIntoWorld(fide, System.currentTimeMillis(), false);

        // Kiểm tra Boss khiêu chiến 1v1 không bao giờ rớt #247 dù ở final phase
        ld.mapId = 16; ld.x = 1260f;
        GameWorld.ZoneInstance z16 = GameWorld.getZone(16, (byte) 0);
        z16.players.add(ld);
        BossAiManager.BossRuntime duelRt = PrivateDuelBossManager.trySpawnPrivateDuel(ld, PrivateDuelBossManager.BOSS_TAU_PAY_PAY);
        check(duelRt != null, "Phải spawn được Duel Boss 1v1");
        for (int r = 0; r < 20; r++) {
            z16.drops.clear();
            Runnable dTask;
            synchronized (BossAiManager.BOSS_LOCK) {
                duelRt.state = BossRuntime.STATE_ACTIVE;
                dTask = BossPhaseDeathManager.startBossDyingSequenceLocked(z16, duelRt, ld, 0, System.currentTimeMillis());
            }
            dTask.run();
            for (GameWorld.GroundDrop d : z16.drops.values()) {
                check(d.templateId != 247, "Boss khiêu chiến 1v1 KHÔNG được rớt #247");
            }
        }
        PrivateDuelBossManager.despawnByOwner(ld.playerId);
        z16.drops.clear(); z16.players.remove(ld);
        z.players.remove(ld);
        return 12;
    }

    private static DataInputStream pktTradeInt(int sub, int val) throws IOException {
        ByteArrayOutputStream b = new ByteArrayOutputStream(8);
        DataOutputStream o = new DataOutputStream(b);
        o.writeByte(sub); o.writeInt(val); o.flush();
        return new DataInputStream(new ByteArrayInputStream(b.toByteArray()));
    }

    static int readWireItemTplId(DataInputStream in) throws IOException {
        int tplId = in.readInt();
        if (tplId <= 0) return tplId;
        in.readInt(); in.readLong(); in.readBoolean();
        int oc = in.readByte() & 0xFF;
        for (int i = 0; i < oc; i++) { in.readInt(); in.readInt(); in.readBoolean(); }
        int sc = in.readByte() & 0xFF;
        for (int i = 0; i < sc; i++) readWireItemTplId(in);
        int slc = in.readByte() & 0xFF;
        for (int i = 0; i < slc; i++) readWireItemTplId(in);
        in.readByte(); in.readByte(); in.readByte();
        return tplId;
    }

    private static int readFirstAvatarInSub29(SentPkt pkt) throws IOException {
        check(pkt != null, "Thiếu gói cmd=95 sub=29");
        DataInputStream in = new DataInputStream(new ByteArrayInputStream(pkt.data));
        check(in.readByte() == 29, "Sai sub=29");
        int n = in.readByte() & 0xFF;
        for (int i = 0; i < n; i++) { in.readInt(); in.readInt(); in.readUTF(); in.readByte(); in.readByte(); in.readLong(); }
        int ac = in.readByte() & 0xFF;
        check(ac >= 1, "Thiếu avatar trong sub=29");
        in.readInt(); // pid
        return in.readInt();
    }
}
