package tlr.server;

import java.io.*;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

/**
 * Smoke test Đợt A (<= 400 dòng): Cây Đậu Thần Lv.1..8, Đậu Thần #193..#200 (v175, CD 5s, 20 Túi/20 Rương),
 * Cho Đậu Bang từ Rương, PK Safe Map + CD 60s + Hồi sinh 1 Ngọc miễn thương 3s, Party Off & Admin Flag.
 */
public final class SurvivalPkMagicTreeSmokeTest {
    private static int checks = 0;

    private SurvivalPkMagicTreeSmokeTest() {}

    private static void check(boolean cond, String msg) {
        if (!cond) throw new IllegalStateException("SURVIVAL_PK_MAGIC_TREE_FAIL: " + msg);
        checks++;
    }

    private static PlayerAccount mkPlayer(GameWorld.ZoneInstance z, int pid, String name, int cls, int lv, float x) {
        PlayerAccount p = new PlayerAccount();
        p.username = "__survival_smoke_" + pid + "__";
        p.initCharacter(name, cls);
        p.playerId = pid;
        if (z != null) { p.mapId = z.mapId; p.zoneId = z.zoneId; }
        p.x = x; p.y = 300f; p.level = lv;
        p.recalcStats(true);
        p.conn = new ClanSmokeTest.MockConn();
        if (z != null) z.players.add(p);
        return p;
    }

    private static DataInputStream pktSubInt(int sub, int val) throws IOException {
        ByteArrayOutputStream b = new ByteArrayOutputStream(8); DataOutputStream o = new DataOutputStream(b);
        o.writeByte(sub); o.writeInt(val); o.flush();
        return new DataInputStream(new ByteArrayInputStream(b.toByteArray()));
    }

    public static int runAll() throws Exception {
        checks = 0;
        verifyMagicTreeLevelsAndHarvest();
        verifySenzuBeansAndLimits();
        verifyPkSafetyArenaAndRevive1Gem();
        verifyPartyOffAndAdminFlags();
        return checks;
    }

    private static void verifyMagicTreeLevelsAndHarvest() throws Exception {
        PlayerAccount p = mkPlayer(null, 99101, "MagicTreeHero", 1, 20, 500f);
        ClanSmokeTest.MockConn mc = (ClanSmokeTest.MockConn) p.conn;
        long now = System.currentTimeMillis();
        p.magicTreeLevel = 1; p.magicTreeLastHarvestMs = now;
        check(MagicTreeManager.getReadyPeas(p, now) == 0, "Khi vừa thu hoạch ready phải bằng 0");
        MagicTreeManager.handleTreeMenuChoice(p, 20, "Thu hoạch");
        check(MagicTreeManager.countBeans(p.bagItems) == 0 && MagicTreeManager.countBeans(p.boxItems) == 0 && mc.lastToast().contains("chưa có hạt"), "ready == 0 không được phép thu hoạch");

        check(MagicTreeManager.getReadyPeas(p, now + 185_000L) == 3, "Lv.1 sau 185s (60s/hạt) phải có 3 hạt chín");
        check(MagicTreeManager.getReadyPeas(p, now + 600_000L) == 5, "Lv.1 tối đa 5 hạt chín");

        // Đổ tối đa 20 viên vào Túi rồi phần dư tràn sang Rương (tối đa 20)
        p.bagItems[0] = new PlayerAccount.ItemInst(193, 18); p.boxItems[0] = new PlayerAccount.ItemInst(193, 17);
        p.magicTreeLastHarvestMs = now - 600_000L;
        MagicTreeManager.handleTreeMenuChoice(p, 20, "Thu hoạch");
        check(MagicTreeManager.countBeans(p.bagItems) == 20 && MagicTreeManager.countBeans(p.boxItems) == 20, "Thu hoạch 5 hạt phải tràn đúng 20 Túi + 20 Rương");

        // Chặn khi cả túi & rương đạt 20, và thu hoạch một phần giữ phần dư trên cây
        p.magicTreeLastHarvestMs = now - 600_000L;
        MagicTreeManager.handleTreeMenuChoice(p, 20, "Thu hoạch");
        check(MagicTreeManager.countBeans(p.bagItems) == 20 && MagicTreeManager.countBeans(p.boxItems) == 20 && mc.lastToast().contains("đã đầy"), "Túi 20 + Rương 20 phải chặn thu hoạch");
        p.boxItems[0].quantity = 18;
        MagicTreeManager.handleTreeMenuChoice(p, 20, "Thu hoạch");
        check(MagicTreeManager.countBeans(p.boxItems) == 20 && MagicTreeManager.getReadyPeas(p, System.currentTimeMillis()) >= 3, "Rương còn 2 chỗ phải giữ lại 3 hạt trên cây");

        // Nâng cấp Vàng + thời gian + Hủy hoàn 50% + Nâng nhanh Ngọc + tự lên cấp Lv.1 -> Lv.8
        p.gold = 10_000L; p.gem = 10L;
        MagicTreeManager.handleTreeMenuChoice(p, 20, "Nâng cấp");
        check(p.magicTreeUpgradeEndMs == 0L && p.gold == 10_000L, "Thiếu 20k Vàng phải chặn nâng cấp Lv.1->2");
        p.gold = 100_000L;
        MagicTreeManager.handleTreeMenuChoice(p, 20, "Nâng cấp");
        check(p.gold == 80_000L && p.magicTreeUpgradeEndMs > System.currentTimeMillis(), "Nâng cấp Lv.1->2 trừ 20k Vàng");
        p.boxItems[0] = null;
        MagicTreeManager.handleTreeMenuChoice(p, 20, "Thu hoạch");
        check(MagicTreeManager.countBeans(p.boxItems) == 0 && mc.lastToast().contains("đang nâng cấp"), "Đang nâng cấp phải chặn thu hoạch");

        MagicTreeManager.handleTreeMenuChoice(p, 20, "Hủy nâng cấp");
        check(p.gold == 90_000L && p.magicTreeUpgradeEndMs == 0L && p.magicTreeLevel == 1, "Hủy nâng cấp phải hoàn 50% & giữ nguyên Lv.1");

        MagicTreeManager.handleTreeMenuChoice(p, 20, "Nâng cấp");
        MagicTreeManager.openTreeMenu(p, 20, "0");
        check(Arrays.asList(p.lastNpcMenuOpts).contains("Nâng nhanh (5 Ngọc)"), "Menu nâng cấp phải hiện Nâng nhanh (5 Ngọc)");
        MagicTreeManager.handleTreeMenuChoice(p, 20, "Nâng nhanh (5 Ngọc)");
        check(p.gem == 5L && p.magicTreeLevel == 2 && p.magicTreeUpgradeEndMs == 0L && MagicTreeManager.getReadyPeas(p, System.currentTimeMillis()) == 6, "Nâng nhanh lên Lv.2 & đầy 6 hạt");

        for (int lv = 2; lv < MagicTreeManager.MAX_LEVEL; lv++) {
            p.gold = MagicTreeManager.UPGRADE_GOLD_COST[lv - 1];
            MagicTreeManager.handleTreeMenuChoice(p, 20, "Nâng cấp");
            check(p.gold == 0L && p.magicTreeUpgradeEndMs > System.currentTimeMillis(), "Trừ Vàng nâng cấp Lv." + lv);
            p.magicTreeUpgradeEndMs = System.currentTimeMillis() - 1_000L;
            check(MagicTreeManager.refreshUpgradeState(p, System.currentTimeMillis()) && p.magicTreeLevel == lv + 1, "Hết chờ phải lên Lv." + (lv + 1));
        }
        check(p.magicTreeLevel == 8 && MagicTreeManager.getMaxPeas(8) == 12 && MagicTreeManager.getMsPerPea(8) == 420_000 && MagicTreeManager.getBeanTemplateId(8) == 200, "Cây đậu Lv.8 phải max 12 hạt, 420s/hạt, #200");
        MagicTreeManager.openTreeMenu(p, 20, "0");
        check(Arrays.equals(p.lastNpcMenuOpts, new String[]{"Thu hoạch", "Đóng"}), "Lv.8 max chỉ giữ Thu hoạch & Đóng");

        // Chặn thao tác Cây Đậu từ xa ngoài map nhà (#1/#6/#11) & kẹp clock skew magicTreeLastHarvestMs > now
        check(MagicTreeManager.isHomeMagicTreeMap(1) && MagicTreeManager.isHomeMagicTreeMap(6) && MagicTreeManager.isHomeMagicTreeMap(11) && !MagicTreeManager.isHomeMagicTreeMap(7), "Sai whitelist map nhà Cây Đậu");
        p.mapId = 7; p.magicTreeLastHarvestMs = now - 600_000L; p.bagItems[0] = null; p.boxItems[0] = null;
        int sentBefore = mc.sent.size();
        MagicTreeManager.sendMagicTreeInfo(p.conn, p, 20);
        check(mc.sent.subList(sentBefore, mc.sent.size()).stream().noneMatch(s -> s.cmd == 64), "Ngoài map nhà không được gửi cmd=64");
        MagicTreeManager.openTreeMenu(p, 20, "0");
        check(mc.lastToast().contains("về nhà"), "openTreeMenu ngoài map nhà phải chặn");
        MagicTreeManager.handleTreeMenuChoice(p, 20, "Thu hoạch");
        check(MagicTreeManager.countBeans(p.bagItems) == 0 && MagicTreeManager.countBeans(p.boxItems) == 0 && mc.lastToast().contains("về nhà"), "Remote harvest map #7 phải bị chặn");

        p.mapId = 11; p.magicTreeLevel = 1; long skewNow = System.currentTimeMillis();
        p.magicTreeLastHarvestMs = skewNow + 300_000L;
        check(MagicTreeManager.getReadyPeas(p, skewNow) == 0 && p.magicTreeLastHarvestMs <= skewNow, "Clock skew tương lai phải kẹp <= now và ready == 0");
        p.magicTreeLastHarvestMs = System.currentTimeMillis() + 300_000L;
        MagicTreeManager.sendMagicTreeInfo(p.conn, p, 20);
        check(p.magicTreeLastHarvestMs <= System.currentTimeMillis(), "sendMagicTreeInfo phải kẹp clock skew <= now");
        p.magicTreeLastHarvestMs = System.currentTimeMillis() + 300_000L;
        MagicTreeManager.handleTreeMenuChoice(p, 20, "Thu hoạch");
        check(p.magicTreeLastHarvestMs <= System.currentTimeMillis() && mc.lastToast().contains("chưa có hạt"), "harvestTree phải kẹp clock skew <= now");
        Path tmpAcc = Files.createTempFile("tlr_tree_skew_", ".json");
        try {
            Files.writeString(tmpAcc, "{\"username\":\"skew\",\"magicTreeLastHarvestMs\":" + (System.currentTimeMillis() + 300_000L) + "}");
            PlayerAccount loaded = PlayerAccount.loadFromJson(tmpAcc);
            check(loaded != null && loaded.magicTreeLastHarvestMs <= System.currentTimeMillis(), "loadFromJson phải kẹp magicTreeLastHarvestMs <= now");
        } finally { Files.deleteIfExists(tmpAcc); }
    }

    private static void verifySenzuBeansAndLimits() throws Exception {
        check(DataMain.itemVersion >= 175, "version_item phải >= 175 (hiện tại=" + DataMain.itemVersion + ")");
        long[] expectedHeal = {200L, 500L, 1_500L, 4_000L, 10_000L, 25_000L, 60_000L, 150_000L};
        int[] expectedStamPct = {20, 30, 40, 50, 65, 80, 90, 100};

        GameWorld.ZoneInstance z = GameWorld.getZone(2, (byte) 0);
        PlayerAccount p = mkPlayer(z, 99102, "BeanTester", 1, 50, 500f);
        PetManager.grantOrReplaceDisciple(p, false, false);
        p.pet.status = 1; p.pet.x = 520f; p.pet.y = 300f;
        p.maxHp = 200_000L; p.maxMp = 200_000L; p.maxStamina = 1000;
        p.pet.level = 50; p.pet.allocHpPts = 450; p.pet.allocKiPts = 450; p.pet.maxStamina = 1000;
        PlayerAccount.recalcInlinePetStats(p.pet);
        ClanSmokeTest.MockConn mc = (ClanSmokeTest.MockConn) p.conn;
        try {
            for (int i = 0; i < 8; i++) {
                int tplId = 193 + i;
                DataMain.ItemTemplateDef tpl = DataMain.ITEMS.get(tplId);
                check(tpl != null && tpl.type == 14, "Thiếu template Đậu thần #" + tplId);
                Arrays.fill(p.bagItems, null);
                p.bagItems[0] = new PlayerAccount.ItemInst(tplId, 2);
                p.lastBeanUseMs = 0L; p.hp = 10L; p.mp = 10L; p.stamina = 0;
                p.pet.hp = 0L; p.pet.mp = 10L; p.pet.stamina = 0;
                check(MagicTreeManager.tryUseSenzuBean(p, 0, false), "Ăn Đậu #" + tplId + " phải thành công");
                int expStam = expectedStamPct[i] >= 100 ? 1000 : expectedStamPct[i] * 10;
                check(p.hp == 10L + expectedHeal[i] && p.mp == 10L + expectedHeal[i] && p.stamina == expStam,
                    "Chủ ăn Đậu #" + tplId + " sai HP/KI/Thể lực (" + p.hp + "/" + p.mp + "/" + p.stamina + ")");
                check(p.pet.hp == expectedHeal[i] && p.pet.mp == 10L + expectedHeal[i] && p.pet.stamina == expStam,
                    "Đệ tử hưởng Đậu #" + tplId + " sai HP/KI/Thể lực");
            }
            p.petAutoBean = false; p.pet.status = 3;

            // CD 5s dùng chung giữa bấm tay & Auto-Bean
            p.bagItems[0] = new PlayerAccount.ItemInst(193, 5);
            p.hp = 100L; p.mp = 100L; p.lastBeanUseMs = 0L; p.lastServerAutoBeanMs = 0L;
            p.autoUseBean = true; p.autoBeanHpPct = 80; p.autoBeanMpPct = 80;
            check(MagicTreeManager.tryUseSenzuBean(p, 0, false), "Ăn Đậu tay lần 1 phải thành công");
            check(!MagicTreeManager.tryUseSenzuBean(p, 0, false) && p.bagItems[0].quantity == 4
                && mc.lastToast().contains("hồi chiêu"), "Bấm tay liên tiếp < 5s phải bị chặn CD");
            p.hp = 100L;
            MobZoneAiLoop.tickWorld();
            check(p.bagItems[0].quantity == 4 && p.hp == 100L, "Auto-Bean < 5s sau ăn tay phải bị chặn CD chung");
            p.lastBeanUseMs = System.currentTimeMillis() - 6_000L;
            MobZoneAiLoop.tickWorld();
            check(p.bagItems[0].quantity == 3 && p.hp == 300L, "Sau 5s Auto-Bean phải tự ăn Đậu");
            check(!MagicTreeManager.tryUseSenzuBean(p, 0, false) && p.bagItems[0].quantity == 3,
                "Sau khi Auto-Bean vừa ăn phải chặn bấm tay 5s");

            // Cất / lấy đậu Túi <-> Rương bị chặn ở trần 20 + đồng bộ phím tắt + dọn quantity <= 0
            Arrays.fill(p.bagItems, null); Arrays.fill(p.boxItems, null);
            p.bagItems[0] = new PlayerAccount.ItemInst(193, 10);
            p.boxItems[0] = new PlayerAccount.ItemInst(193, 15);
            p.itemShortcuts[0] = 0; int scBefore = mc.sent.size();
            BagEquipManager.handleInventoryAction(p, (byte) 6, 0, 0);
            check(MagicTreeManager.countBeans(p.boxItems) == 20 && MagicTreeManager.countBeans(p.bagItems) == 5, "Cất đậu Túi -> Rương phải kẹp trần 20");
            check(mc.sent.subList(scBefore, mc.sent.size()).stream().anyMatch(s -> s.cmd == 41 && s.data.length > 0 && s.data[0] == 0), "Chuyển Đậu phải gửi sendItemShortcuts");
            BagEquipManager.handleInventoryAction(p, (byte) 6, 0, 0);
            check(MagicTreeManager.countBeans(p.boxItems) == 20 && MagicTreeManager.countBeans(p.bagItems) == 5, "Rương đạt 20 đậu phải chặn cất thêm");
            p.bagItems[0].quantity = 16;
            BagEquipManager.handleInventoryAction(p, (byte) 7, 0, 0);
            check(MagicTreeManager.countBeans(p.bagItems) == 20 && MagicTreeManager.countBeans(p.boxItems) == 16, "Lấy đậu Rương -> Túi phải kẹp trần 20");
            BagEquipManager.handleInventoryAction(p, (byte) 7, 0, 0);
            check(MagicTreeManager.countBeans(p.bagItems) == 20 && MagicTreeManager.countBeans(p.boxItems) == 16, "Túi đạt 20 đậu phải chặn lấy thêm");
            p.bagItems[0] = new PlayerAccount.ItemInst(193, 0); Arrays.fill(p.boxItems, null);
            BagEquipManager.handleInventoryAction(p, (byte) 6, 0, 0);
            check(p.bagItems[0] == null && MagicTreeManager.countBeans(p.boxItems) == 0, "Bag đậu qty<=0 phải dọn null không đẻ thêm hạt");
            p.boxItems[0] = new PlayerAccount.ItemInst(193, -2); Arrays.fill(p.bagItems, null);
            BagEquipManager.handleInventoryAction(p, (byte) 7, 0, 0);
            check(p.boxItems[0] == null && MagicTreeManager.countBeans(p.bagItems) == 0, "Box đậu qty<=0 phải dọn null không đẻ thêm hạt");

            // #273 không bật buff 8h
            p.bagItems[0] = new PlayerAccount.ItemInst(273, 1);
            p.itemBuffUntilMs.clear();
            ItemUseManager.useConsumable(p, 0, 1);
            check(p.bagItems[0] != null && p.bagItems[0].quantity == 1 && !p.itemBuffUntilMs.containsKey(273),
                "#273 không được tiêu thụ hay bật buff 8h");
        } finally {
            z.players.remove(p);
        }

        // Cho Đậu Bang CHỈ rút từ donor.boxItems & người nhận được phép vượt 20 viên trong túi
        Path tmpClan = Files.createTempDirectory("tlr_bean_clan_smoke_");
        try {
            ClanDataStore.setStoreDirForTest(tmpClan, false);
            ClanChatBeanService.resetCooldownsForTest();
            PlayerAccount donor = mkPlayer(z, 99103, "DonorBean", 1, 20, 400f);
            PlayerAccount recv = mkPlayer(z, 99104, "RecvBean", 2, 20, 430f);
            donor.gem = 500L;
            ClanManager.createClan(donor, "BeanClan", 1);
            ClanDataStore.ClanRecord c = ClanManager.getPlayerClan(donor);
            ClanJoinInviteService.requestJoinClan(recv, c.id);
            ClanJoinInviteService.reviewJoinRequest(donor, recv.playerId, true);

            long t0 = 6_000_000L;
            ClanChatBeanService.requestBeanAt(recv, 3, t0);
            donor.bagItems[0] = new PlayerAccount.ItemInst(195, 5);
            ClanChatBeanService.donateBeanAt(donor, recv.playerId, t0 + 100L);
            check(donor.bagItems[0].quantity == 5 && c.beanRequests.get(0).receivedCount == 0
                && ((ClanSmokeTest.MockConn) donor.conn).lastToast().contains("Rương nhà"),
                "Cho Đậu Bang phải từ chối nếu chỉ có đậu trong bagItems");

            donor.boxItems[0] = new PlayerAccount.ItemInst(195, 2);
            recv.bagItems[0] = new PlayerAccount.ItemInst(193, 20);
            ClanChatBeanService.donateBeanAt(donor, recv.playerId, t0 + 200L);
            check(donor.boxItems[0].quantity == 1 && donor.bagItems[0].quantity == 5
                && MagicTreeManager.countBeans(recv.bagItems) == 21 && recv.countItemInBag(195) == 1,
                "Cho Đậu Bang phải rút từ donor.boxItems & cho phép receiver vượt 20 viên trong túi");
            ClanMembershipService.disbandClan(donor);
            z.players.remove(donor); z.players.remove(recv);
        } finally {
            ClanChatBeanService.resetCooldownsForTest();
            ClanDataStore.setStoreDirForTest(null, false);
            try (var st = Files.walk(tmpClan)) { st.sorted(Comparator.reverseOrder()).forEach(f -> { try { Files.deleteIfExists(f); } catch (IOException ignored) {} }); }
            ClanDataStore.loadAll();
        }
    }

    private static void verifyPkSafetyArenaAndRevive1Gem() throws Exception {
        for (int safe : new int[]{1, 3, 6, 8, 11, 13, 79}) check(SurvivalPkGuardHelper.isPkSafeMap(safe), "Map #" + safe + " phải là Safe Map");
        for (int open : new int[]{2, 7, 28, 35}) check(!SurvivalPkGuardHelper.isPkSafeMap(open), "Map #" + open + " không phải Safe Map");

        GameWorld.ZoneInstance z8 = GameWorld.getZone(8, (byte) 0);
        GameWorld.ZoneInstance z2 = GameWorld.getZone(2, (byte) 0);
        GameWorld.ZoneInstance z35 = GameWorld.getZone(35, (byte) 0);
        GameWorld.ZoneInstance z44 = GameWorld.getZone(44, (byte) 0);
        PlayerAccount a = mkPlayer(z8, 99105, "SafePkA", 1, 50, 500f);
        PlayerAccount b = mkPlayer(z8, 99106, "SafePkB", 2, 50, 540f);
        PlayerAccount healer = mkPlayer(z8, 99107, "HealerC", 3, 50, 520f);
        healer.skills.put(18, 7);
        List<GameWorld.LiveMob> saved44 = new ArrayList<>(z44.mobs);
        try {
            PlayerPvpDuelManager.resetForTest();
            MartialArtsArenaManager.resetAllForTest();
            for (int safe : new int[]{1, 3, 6, 8, 11, 13, 79}) {
                a.mapId = safe; b.mapId = safe; a.pkType = 0; b.pkType = 0; a.lastPkFlagChangeMs = 0L;
                SurvivalPkGuardHelper.handlePkTypeChange(a, NroPkFlagHelper.FLAG_BLUE);
                check(a.pkType == 0, "Safe Map #" + safe + " phải chặn bật cờ PK=4");
                SurvivalPkGuardHelper.handlePkTypeChange(a, NroPkFlagHelper.FLAG_BLACK);
                check(a.pkType == 0, "Safe Map #" + safe + " phải chặn bật Cờ Đen=3");
                a.pkType = NroPkFlagHelper.FLAG_BLACK; b.pkType = NroPkFlagHelper.FLAG_BLACK;
                check(!CombatDamageEngine.canPlayerAttackPlayer(a, b, 1000L) && !NroSkillPvpHelper.isHostilePk(a, b, 1000L),
                    "Safe Map #" + safe + " phải chặn PK cờ 4/3");
            }
            // PvP Duel 1v1 vẫn đánh được trong Safe Map #8 & chặn người thứ 3 bơm #18
            a.mapId = 8; b.mapId = 8; a.pkType = 0; b.pkType = 0;
            long td = 7_000_000L;
            PlayerPvpDuelManager.handleCmd7At(a, pktSubInt(0, b.playerId), td);
            PlayerPvpDuelManager.handleCmd7At(b, pktSubInt(1, a.playerId), td + 100L);
            check(CombatDamageEngine.canPlayerAttackPlayer(a, b, td + 200L), "PvP Duel 1v1 vẫn đánh được trong Safe Map #8");
            a.hp = 100L; healer.mp = healer.maxMp; healer.stamina = 100; healer.lastSkillUseMs.clear();
            SkillCastDispatcher.handleUseSkill(healer, 0, 18, 1, a.playerId);
            NamekSkillExecutor.tryExecute(z8, healer, 18, 7, 7, DataMain.SKILLS.get(18).getLevel(7), 0, 0L, 1, a.playerId, System.currentTimeMillis());
            check(a.hp == 100L, "Phải chặn người thứ 3 bơm #18 Trị thương vào trận PvP 1v1");
            PlayerPvpDuelManager.resetForTest();

            // Chặn Cờ Đen đánh người đang ĐHVT (#35)
            z8.players.remove(a); a.mapId = 35; a.zoneId = 0; a.x = 1270f; a.pkType = 0; z35.players.add(a);
            z8.players.remove(b); b.mapId = 35; b.zoneId = 0; b.x = 1290f; b.pkType = 3; z35.players.add(b);
            BossAiManager.initBosses();
            BossAiManager.BossRuntime arenaRt = MartialArtsArenaManager.startArenaMatch(a, 1);
            check(arenaRt != null && !CombatDamageEngine.canPlayerAttackPlayer(b, a, System.currentTimeMillis())
                && !NroSkillPvpHelper.isHostilePk(b, a, System.currentTimeMillis()),
                "Phải chặn Cờ Đen đánh người đang thi đấu ĐHVT (#35)");
            MartialArtsArenaManager.resetAllForTest();

            // Ngoài Safe Map (#2, #7, #28) cho PK bình thường + CD đổi/hạ cờ PK 60s
            z35.players.remove(a); z35.players.remove(b);
            a.mapId = 2; b.mapId = 2; a.pkType = NroPkFlagHelper.FLAG_OFF; b.pkType = NroPkFlagHelper.FLAG_BLACK; a.lastPkFlagChangeMs = 0L;
            z2.players.add(a); z2.players.add(b);
            check(!CombatDamageEngine.canPlayerAttackPlayer(b, a, System.currentTimeMillis()), "Cờ Đen 3 không đánh được người Tắt cờ 0");
            SurvivalPkGuardHelper.handlePkTypeChange(a, NroPkFlagHelper.FLAG_BLUE);
            check(a.pkType == NroPkFlagHelper.FLAG_BLUE && CombatDamageEngine.canPlayerAttackPlayer(b, a, System.currentTimeMillis()),
                "Ngoài Safe Map #2 phải bật cờ màu 4 & Cờ Đen đánh được cờ màu");
            SurvivalPkGuardHelper.handlePkTypeChange(a, NroPkFlagHelper.FLAG_OFF);
            check(a.pkType == NroPkFlagHelper.FLAG_BLUE && ((ClanSmokeTest.MockConn) a.conn).lastToast().contains("giây"),
                "Đổi/hạ cờ PK < 60s phải bị chặn cooldown");
            a.lastPkFlagChangeMs = System.currentTimeMillis() - SurvivalPkGuardHelper.PK_FLAG_COOLDOWN_MS - 1_000L;
            SurvivalPkGuardHelper.handlePkTypeChange(a, NroPkFlagHelper.FLAG_OFF);
            check(a.pkType == NroPkFlagHelper.FLAG_OFF, "Sau 60s phải hạ cờ PK=0 thành công");

            // #18 hồi sinh đồng đội phải reset isFlying = false
            a.hp = 0L; a.isFlying = true; a.x = 500f; healer.mapId = 2; healer.x = 520f;
            z8.players.remove(healer); z2.players.add(healer);
            NamekSkillExecutor.tryExecute(z2, healer, 18, 7, 7, DataMain.SKILLS.get(18).getLevel(7), 0, 0L, 1, a.playerId, System.currentTimeMillis());
            check(a.hp > 0L && !a.isFlying, "#18 Trị thương hồi sinh phải reset isFlying = false");

            // Hồi sinh 1 Ngọc: 100% HP+KI, KHÔNG hồi stamina, miễn thương 3s (Mob/Boss/Player), mất khi ra chiêu
            z2.players.remove(a); z2.players.remove(b);
            a.mapId = 44; a.zoneId = 0; a.x = 500f; a.y = 300f; b.mapId = 44; b.zoneId = 0; b.x = 520f; b.y = 300f;
            z44.players.add(a); z44.players.add(b); z44.mobs.clear();
            GameWorld.LiveMob aggMob = new GameWorld.LiveMob();
            aggMob.mobId = 99441; aggMob.templateId = 82; aggMob.level = 40; aggMob.x = 510f; aggMob.y = 300f;
            aggMob.spawnX = 510f; aggMob.spawnY = 300f; aggMob.baseMaxHp = 50_000L; aggMob.maxHp = 50_000L; aggMob.hp = 50_000L;
            z44.mobs.add(aggMob);

            a.hp = 0L; a.mp = 0L; a.stamina = 15; a.gem = 5L; a.isFlying = true; a.blindUntilMs = System.currentTimeMillis() + 5000L;
            a.defense = 0L; a.dodgePct = 0; a.pkType = 3; b.pkType = 3;
            SurvivalPkGuardHelper.handleRevive(a, 1);
            long immNow = System.currentTimeMillis();
            check(a.gem == 4L && a.hp == a.maxHp && a.mp == a.maxMp && a.stamina == 15 && !a.isFlying && a.blindUntilMs == 0L
                && SurvivalPkGuardHelper.isReviveImmune(a, immNow),
                "Hồi sinh 1 Ngọc phải hồi 100% HP/KI, không hồi stamina, tắt bay/CC & bật miễn thương 3s");
            check(!CombatDamageEngine.canPlayerAttackPlayer(b, a, immNow)
                && CombatDamageEngine.applyActorHitToPlayer(z44, b.playerId, b.name, a, 1000L, false, 0, immNow, false) == 0L,
                "Đang miễn thương 3s phải chặn sát thương từ Player");
            MobAiNroService.tickZoneMobs(z44, immNow, 1L);
            check(a.hp == a.maxHp, "Đang miễn thương 3s phải chặn sát thương từ Quái chủ động");

            BossAiManager.BossRuntime rt = BossAiManager.getRuntimeByWorldBossId(WorldConfig.WORLD_BOSSES.get(0).id);
            byte oSt = rt.state, oPk = rt.actor.pkType; int oMap = rt.actor.mapId, oZone = rt.actor.zoneId;
            float oX = rt.actor.x, oY = rt.actor.y; long oDame = rt.currentDame;
            try {
                rt.state = BossRuntime.STATE_ACTIVE; rt.actor.pkType = 3; rt.actor.mapId = 44; rt.actor.zoneId = 0;
                rt.actor.x = 510f; rt.actor.y = 300f; rt.currentDame = 5000L;
                long[] bRes = BossSkillExecutor.computeBossHitDamage(rt, a, 100, true);
                BossSkillExecutor.applyCommittedDamageToPlayer(z44, rt, a, 5000L, 0, false);
                BossSkillEffectsHelper.castBossStun49(z44, rt, System.currentTimeMillis());
                check(bRes[0] == 0L && a.hp == a.maxHp && a.blindUntilMs == 0L, "Đang miễn thương 3s phải chặn sát thương & CC từ Boss");
                check(!NroSkillPvpHelper.applySocolaHitIfVulnerable(z44, a, 4000, 20, System.currentTimeMillis()) && a.socolaUntilMs == 0L, "Callback #45 Sôcôla phải bỏ qua khi đang miễn thương 3s");

                a.skills.put(1, 1); a.lastSkillUseMs.clear(); a.mp = a.maxMp; a.stamina = 0;
                SkillCastDispatcher.handleUseSkill(a, 0, 1, 0, aggMob.mobId);
                check(SurvivalPkGuardHelper.isReviveImmune(a, System.currentTimeMillis()), "Cast bị từ chối vì stamina==0 KHÔNG được xóa miễn thương 3s");
                a.stamina = 15;
                SkillCastDispatcher.handleUseSkill(a, 0, 1, 0, aggMob.mobId);
                check(!SurvivalPkGuardHelper.isReviveImmune(a, System.currentTimeMillis()) && a.reviveImmuneUntilMs == 0L, "Ra chiêu hợp lệ qua SkillCastDispatcher phải hủy miễn thương ngay");
                aggMob.lastAttackMs = 0L;
                MobAiNroService.tickZoneMobs(z44, System.currentTimeMillis(), 2L);
                check(a.hp < a.maxHp && CombatDamageEngine.canPlayerAttackPlayer(b, a, System.currentTimeMillis()), "Sau khi mất miễn thương Mob & Player phải đánh trúng bình thường");
            } finally {
                rt.state = oSt; rt.actor.pkType = oPk; rt.actor.mapId = oMap; rt.actor.zoneId = oZone;
                rt.actor.x = oX; rt.actor.y = oY; rt.currentDame = oDame;
            }
        } finally {
            PlayerPvpDuelManager.resetForTest(); MartialArtsArenaManager.resetAllForTest();
            z8.players.removeAll(Arrays.asList(a, b, healer)); z2.players.removeAll(Arrays.asList(a, b, healer));
            z35.players.removeAll(Arrays.asList(a, b, healer)); z44.players.removeAll(Arrays.asList(a, b, healer));
            z44.mobs.clear(); z44.mobs.addAll(saved44);
        }
    }

    private static void verifyPartyOffAndAdminFlags() {
        check(!FeatureFlags.ENABLE_PARTY_TEAM, "FeatureFlags.ENABLE_PARTY_TEAM phải tắt (false)");
        check(FeatureFlags.ENABLE_ADMIN_COMMANDS_FOR_ALL, "FeatureFlags.ENABLE_ADMIN_COMMANDS_FOR_ALL phải bật (true)");
        PlayerAccount normal = mkPlayer(null, 99108, "DanThuong", 1, 10, 0f); normal.username = "player01";
        PlayerAccount gm = mkPlayer(null, 99109, "GmUser", 1, 10, 0f); gm.username = "GM_Alpha";
        Set<String> allow = Set.of("gm_alpha");
        check(SurvivalPkGuardHelper.isAuthorizedAdmin(normal, true, Set.of()), "allowAllFlag=true phải cho phép mọi người");
        check(!SurvivalPkGuardHelper.isAuthorizedAdmin(normal, false, allow), "allowAllFlag=false phải chặn thường dân");
        check(SurvivalPkGuardHelper.isAuthorizedAdmin(gm, false, allow), "allowAllFlag=false phải mở whitelist GM");
        check(!SurvivalPkGuardHelper.isAuthorizedAdmin(normal, false, Set.of()), "Whitelist rỗng phải chặn khi allowAll=false");
        Set<String> objAdmins = SurvivalPkGuardHelper.parseAdminUsernames("{\"note\":\"owner\",\"admins\":[\"gm1\"]}");
        PlayerAccount fakeOwner = mkPlayer(null, 99110, "FakeOwner", 1, 10, 0f); fakeOwner.username = "owner";
        PlayerAccount realGm1 = mkPlayer(null, 99111, "RealGm1", 1, 10, 0f); realGm1.username = "GM1";
        check(!SurvivalPkGuardHelper.isAuthorizedAdmin(fakeOwner, false, objAdmins) && SurvivalPkGuardHelper.isAuthorizedAdmin(realGm1, false, objAdmins), "admins.json object phải từ chối 'owner' và chấp nhận 'gm1'");
        check(SurvivalPkGuardHelper.parseAdminUsernames("[\"gm2\"]").contains("gm2"), "admins.json array phải đọc được 'gm2'");
        normal.gold = 0L;
        check(AdminChatCommandManager.handleChatCommand(normal, "/vang") && normal.gold == 10_000_000L, "Khi ENABLE_ADMIN_COMMANDS_FOR_ALL=true phải chạy được /vang");
    }
}
