package tlr.server;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Arrays;

/**
 * Smoke test Wave 3 khóa hồi quy toàn diện Cân bằng chỉ số, Kinh tế Vàng/Ngọc & Khóa giao dịch (<= 400 dòng).
 */
public final class ItemBalanceTradeLockSmokeTest {
    private static int checks = 0;

    private ItemBalanceTradeLockSmokeTest() {}

    private static void check(boolean cond, String msg) {
        if (!cond) throw new IllegalStateException("ITEM_BALANCE_TRADELOCK_FAIL: " + msg);
        checks++;
    }

    private static Path resolveRoot() {
        Path p = Paths.get("").toAbsolutePath();
        return (p.getFileName() != null && "Server".equalsIgnoreCase(p.getFileName().toString())) ? p.getParent() : p;
    }

    private static DataInputStream sockPkt(byte sub, int idx) throws Exception {
        ByteArrayOutputStream baos = new ByteArrayOutputStream(8);
        DataOutputStream dos = new DataOutputStream(baos);
        dos.writeByte(sub);
        dos.writeInt(idx);
        dos.flush();
        return new DataInputStream(new ByteArrayInputStream(baos.toByteArray()));
    }

    private static PlayerAccount mkLvPlayer(int pid, int cls, int mapId, int lv) {
        PlayerAccount p = new PlayerAccount();
        p.username = "__smoke_ib_" + pid + "__";
        p.initCharacter("Balance" + pid, cls);
        p.playerId = pid;
        p.mapId = mapId;
        p.level = lv;
        p.recalcStats(true);
        return p;
    }

    public static int runAll() {
        checks = 0;
        try {
            Path root = resolveRoot();
            if (DataMain.ITEMS.isEmpty()) {
                DataMain.loadAll(root.resolve("Server/data/versions"), root.resolve("Server/data/studio-overrides.json"));
                WorldConfig.buildWorld();
            }
            verifyTradeLockAndPacket();
            verifyEquipBalanceAndDropQuality();
            verifySingleBracketFormulaAndCold();
            verifyStarSockets14GemsAndNoOverwrite();
            verifyShopDropsVersionAndClientStatic(root);
        } catch (RuntimeException re) {
            throw re;
        } catch (Exception e) {
            throw new IllegalStateException("ITEM_BALANCE_TRADELOCK_FAIL: " + e.getMessage(), e);
        }
        return checks;
    }

    private static void verifyTradeLockAndPacket() throws Exception {
        int[] lockedIds = {
            152, 404, 486, 248, 309, 213, 453, 219, 220, 221,
            432, 433, 434, 435, 436, 203, 204, 205, 162, 177, 180, 181,
            192, 235, 250, 275, 374, 337, 338, 289, 516, 517, 518, 519, 520, 521
        };
        for (int id : lockedIds) {
            check(ItemTradePolicy.isNonTradable(id), "Phải khóa giao dịch #" + id);
        }
        int[] freeIds = { 1, 2, 3, 4, 17, 18, 19, 20, 101, 102, 239, 448, 175, 207, 428, 189, 193, 320, 373 };
        for (int id : freeIds) {
            check(!ItemTradePolicy.isNonTradable(id), "Phải giao dịch tự do #" + id);
        }
        for (int id = 117; id <= 151; id++) check(!ItemTradePolicy.isNonTradable(id), "Đá ngũ sắc #" + id + " phải tự do");
        for (int id = 103; id <= 109; id++) check(!ItemTradePolicy.isNonTradable(id), "Linh hồn rồng #" + id + " phải tự do");
        for (int id = 182; id <= 188; id++) check(!ItemTradePolicy.isNonTradable(id), "Ngọc rồng #" + id + " phải tự do");

        for (int id : new int[]{ 1, 2, 3, 4, 17, 18, 19, 20 }) {
            PlayerAccount.ItemInst forged = PlayerAccount.createStandardEquipItem(id);
            ForgeSystem.setOptParam(forged, ForgeConfig.OPT_UPGRADE_LEVEL, 10);
            ForgeSystem.setOptParam(forged, ForgeConfig.OPT_STAR_SLOTS, 5);
            forged.socketStones.add(new PlayerAccount.ItemInst(145, 1));
            forged.socketSouls.add(new PlayerAccount.ItemInst(184, 1));
            forged.socketSouls.add(new PlayerAccount.ItemInst(104, 1));
            ForgeSystem.repairLegacyForgedOptions(forged);
            check(!ItemTradePolicy.isNonTradable(forged), "4 món chính #" + id + " sau +10/khảm/ép sao vẫn phải tự do");
        }

        int[] wireLocked = { 152, 213, 248, 219 };
        for (int id : wireLocked) {
            assertWireLock(PlayerAccount.createStandardEquipItem(id), true);
        }
        PlayerAccount.ItemInst forgedArmor = PlayerAccount.createStandardEquipItem(1);
        ForgeSystem.setOptParam(forgedArmor, ForgeConfig.OPT_UPGRADE_LEVEL, 10);
        ForgeSystem.repairLegacyForgedOptions(forgedArmor);
        assertWireLock(forgedArmor, false);
        assertWireLock(new PlayerAccount.ItemInst(184, 1), false);
        assertWireLock(new PlayerAccount.ItemInst(104, 1), false);
    }

    private static void assertWireLock(PlayerAccount.ItemInst item, boolean expectedLock) throws Exception {
        ByteArrayOutputStream baos = new ByteArrayOutputStream(64);
        DataOutputStream dos = new DataOutputStream(baos);
        PacketWriter.writeItem(dos, item);
        dos.flush();
        try (DataInputStream dis = new DataInputStream(new ByteArrayInputStream(baos.toByteArray()))) {
            int tplId = dis.readInt();
            int qty = dis.readInt();
            long expire = dis.readLong();
            boolean isLock = dis.readBoolean();
            check(tplId == item.templateId && qty >= 1 && expire == item.expireMs && isLock == expectedLock,
                "Wire PacketWriter.writeItem #" + item.templateId + " isLock=" + isLock + " (kỳ vọng " + expectedLock + ")");
        }
    }

    private static void verifyEquipBalanceAndDropQuality() {
        PlayerAccount.ItemInst a50 = PlayerAccount.createStandardEquipItem(17);
        PlayerAccount.ItemInst q50 = PlayerAccount.createStandardEquipItem(18);
        PlayerAccount.ItemInst g50 = PlayerAccount.createStandardEquipItem(19);
        PlayerAccount.ItemInst j50 = PlayerAccount.createStandardEquipItem(20);
        check(ForgeSystem.getOptParam(a50, 15) == 650 && ForgeSystem.getOptParam(a50, 11) == 0, "Áo Lv.50 #17 phải thuần 650 Giáp, 0 HP");
        check(ForgeSystem.getOptParam(q50, 11) == 35_000 && ForgeSystem.getOptParam(q50, 20) == 2_500, "Quần Lv.50 #18 sai 35k HP / 2.5k hồi");
        check(ForgeSystem.getOptParam(g50, 13) == 1_700 && ForgeSystem.getOptParam(g50, 16) == 0, "Găng Lv.50 #19 phải thuần 1,700 SĐ, 0 CM");
        check(ForgeSystem.getOptParam(j50, 12) == 28_000 && ForgeSystem.getOptParam(j50, 21) == 2_500, "Giày Lv.50 #20 sai 28k KI / 2.5k hồi");

        int[][] lv50Defs = { {17, 15, 650}, {18, 11, 35_000}, {19, 13, 1_700}, {20, 12, 28_000} };
        int[][] tierBounds = { {95, 105}, {106, 115}, {116, 130} };
        for (int[] def : lv50Defs) {
            for (int tier = 0; tier <= 2; tier++) {
                int lo = (int) ((def[2] * (long) tierBounds[tier][0] + 50L) / 100L);
                int hi = (int) ((def[2] * (long) tierBounds[tier][1] + 50L) / 100L);
                for (int r = 0; r < 15; r++) {
                    PlayerAccount.ItemInst drop = PlayerAccount.createDroppedEquipItem(def[0], tier);
                    int val = ForgeSystem.getOptParam(drop, def[1]);
                    check(val >= lo && val <= hi, "Phẩm chất " + tier + " #" + def[0] + " stat=" + val + " ngoài [" + lo + "," + hi + "]");
                    check(ForgeSystem.getOptParam(drop, ForgeConfig.OPT_QUALITY) == tier, "Sai opt 124 ở tier=" + tier);
                    check(!drop.baseOpts.isEmpty(), "Đồ rớt phải lưu baseOpts");
                }
            }
        }

        PlayerAccount.ItemInst redGlove = PlayerAccount.createDroppedEquipItem(19, 2);
        int redBaseSd = ForgeSystem.getOptParam(redGlove, 13);
        ForgeSystem.setOptParam(redGlove, ForgeConfig.OPT_UPGRADE_LEVEL, 10);
        ForgeSystem.repairLegacyForgedOptions(redGlove);
        check(ForgeSystem.getOptParam(redGlove, ForgeConfig.OPT_QUALITY) == 2, "Đập +10 phải giữ trọn opt 124 == 2");
        check(ForgeSystem.getOptParam(redGlove, 13) == ForgeConfig.calcCompoundUpgradedStat(redBaseSd, 10)
            && ForgeSystem.getOptParam(redGlove, 13) > ForgeConfig.calcCompoundUpgradedStat(1700, 10),
            "Găng Đỏ +10 phải tính lãi kép từ baseOpts Đỏ");

        int[][] accExpected = { {248, 3, 0, 5}, {249, 5, 5, 10}, {274, 7, 8, 12}, {309, 9, 10, 15} };
        for (int[] ae : accExpected) {
            PlayerAccount.ItemInst acc = PlayerAccount.createStandardEquipItem(ae[0]);
            check(ForgeSystem.getOptParam(acc, 83) == ae[1] && ForgeSystem.getOptParam(acc, 41) == ae[3]
                && ForgeSystem.getOptParam(acc, 42) == ae[3] && ForgeSystem.getOptParam(acc, 43) == ae[2],
                "Phụ kiện #" + ae[0] + " sai chỉ số CM/HP/KI/SĐ");
        }

        int[][] mountSpecs = {
            {213, 28, 5, 44, 5}, {179, 28, 8, 20, 300}, {217, 89, 5, 20, 500},
            {272, 28, 10, 89, 5}, {446, 28, 12, 20, 800}, {451, 28, 10, 25, 8},
            {266, 28, 15, 89, 8}, {452, 28, 12, 24, 8}, {453, 28, 15, 20, 1200}
        };
        for (int[] ms : mountSpecs) {
            PlayerAccount.ItemInst mt = PlayerAccount.createStandardEquipItem(ms[0]);
            check(ForgeSystem.getOptParam(mt, 44) > 0 && ForgeSystem.getOptParam(mt, ms[1]) == ms[2]
                && ForgeSystem.getOptParam(mt, ms[3]) == ms[4], "Ván bay #" + ms[0] + " thiếu hiệu ứng chuẩn");
        }
        PlayerAccount p1 = mkLvPlayer(9301, 1, 8, 50);
        PlayerAccount p3 = mkLvPlayer(9302, 3, 8, 50);
        PlayerAccount p4 = mkLvPlayer(9303, 4, 8, 50);
        for (PlayerAccount px : new PlayerAccount[]{ p1, p3, p4 }) {
            px.bodyItems[6] = PlayerAccount.createStandardEquipItem(453);
            px.recalcStats(true);
        }
        check(p1.maxHp == p3.maxHp && p3.maxHp == p4.maxHp && p1.attack == p3.attack && p3.attack == p4.attack
            && p1.maxMp == p3.maxMp && p3.maxMp == p4.maxMp, "Ván bay #453 phải công bằng 3 hành tinh");

        for (int id = 432; id <= 436; id++) {
            PlayerAccount.ItemInst coat = PlayerAccount.createStandardEquipItem(id);
            check(ForgeSystem.getOptParam(coat, 11) == 6_000 && ForgeSystem.getOptParam(coat, 15) == 150,
                "Áo khoác #" + id + " sai +6,000 HP / +150 Giáp");
            PlayerAccount cp = mkLvPlayer(9304, 1, 54, 50);
            cp.bodyItems[7] = coat;
            cp.recalcStats(true);
            check(ExtendedEquipManager.hasColdResist(cp) && !ExtendedEquipManager.isColdDebuffActive(cp),
                "Áo khoác #" + id + " phải miễn lạnh Cold");
        }
    }

    private static void verifySingleBracketFormulaAndCold() {
        PlayerAccount p = mkLvPlayer(9310, 1, 8, 80);
        PlayerAccount.ItemInst glove = PlayerAccount.createStandardEquipItem(19);
        ForgeSystem.setOptParam(glove, ForgeConfig.OPT_STAR_SLOTS, 1);
        glove.socketSouls.add(new PlayerAccount.ItemInst(184, 1)); // +3% SĐ
        ForgeSystem.repairLegacyForgedOptions(glove);
        p.bodyItems[2] = glove;
        p.bodyItems[4] = PlayerAccount.createStandardEquipItem(485); // +38% HP, +26% KI, +17% SĐ
        p.bodyItems[5] = PlayerAccount.createStandardEquipItem(309); // +900 SĐ, +15% HP/KI, +10% SĐ
        PlayerAccount.ItemInst armor30 = TrainingArmorManager.createNewTrainingArmor(220, 60);
        p.bagItems[0] = armor30;
        TrainingArmorManager.onUnequipTrainingArmor(p, armor30); // +30% xả túi
        p.ssjLevel = 6; // +30%
        long now = System.currentTimeMillis();
        p.itemBuffUntilMs.put(320, now + 60_000L); // Cuồng nộ +100%
        p.recalcStats(true);

        long baseAtk = 80 * 20L + 1_700L + 900L;
        long expectedAtk = Math.round(baseAtk * (1.0 + 190.0 / 100.0));
        check(Math.abs(p.attack - expectedAtk) <= 1L && p.attack != Math.round(baseAtk * 1.60 * 1.30 * 2.00),
            "Công thức 1 ngoặc sai: attack=" + p.attack + ", expected=" + expectedAtk);

        // Kiểm tra #421/#422 (+30% + 10k trong 1 ngoặc), #254 (+1500 SĐ & +10% quái), #418 (+20% EXP/Vàng), #420 (+10% CM/STCM)
        PlayerAccount bp = mkLvPlayer(9311, 1, 8, 50);
        long bHp = bp.maxHp, bMp = bp.maxMp, bAtk = bp.attack, bCrit = bp.crit;
        bp.itemBuffUntilMs.put(421, now + 60_000L);
        bp.recalcStats(true);
        check(bp.maxHp == Math.round((bHp + 10_000L) * 1.30), "#421 phải cộng +30% HP & +10k HP, actual=" + bp.maxHp);
        bp.bodyItems[4] = PlayerAccount.createStandardEquipItem(485);
        bp.recalcStats(true);
        check(bp.maxHp == Math.round((bHp + 40_000L) * 1.68), "#421 (+30%+10k) + #485 (+38%+30k) phải gộp 1 ngoặc +68%");

        bp.itemBuffUntilMs.clear();
        bp.bodyItems[4] = null;
        bp.itemBuffUntilMs.put(422, now + 60_000L);
        bp.recalcStats(true);
        check(bp.maxMp == Math.round((bMp + 10_000L) * 1.30), "#422 phải cộng +30% KI & +10k KI");

        bp.itemBuffUntilMs.clear();
        bp.itemBuffUntilMs.put(254, now + 60_000L);
        bp.recalcStats(true);
        check(bp.attack == bAtk + 1_500L && ItemOptionDiversityHelper.applyPvEMobBonus(bp, 1_000L, now) == 1_100L,
            "#254 Cà rốt phải +1.500 SĐ & +10% SĐ quái");

        bp.itemBuffUntilMs.clear();
        bp.itemBuffUntilMs.put(418, now + 60_000L);
        bp.recalcStats(true);
        check(bp.bonusExpPct == 20 && bp.bonusGoldPct == 20, "#418 Kẹo đỏ phải +20% EXP/Vàng");

        bp.itemBuffUntilMs.clear();
        bp.itemBuffUntilMs.put(420, now + 60_000L);
        bp.recalcStats(true);
        check(bp.crit == bCrit + 100L && bp.critDmgPct == 1_100L, "#420 Kẹo tím phải +10% CM & +10% STCM");

        // Cold chia 2 ở bước cuối sau ngoặc %
        bp.itemBuffUntilMs.clear();
        bp.bodyItems[5] = PlayerAccount.createStandardEquipItem(309); // +15% HP/KI, +10% SĐ
        bp.mapId = 8;
        bp.recalcStats(true);
        long warmHp = bp.maxHp, warmAtk = bp.attack;
        bp.mapId = 54;
        bp.recalcStats(true);
        check(bp.maxHp == warmHp / 2L && bp.attack == warmAtk / 2L,
            "Hành tinh Cold phải chia 2 sau ngoặc %: " + bp.maxHp + "/" + warmHp);
    }

    private static void verifyStarSockets14GemsAndNoOverwrite() throws Exception {
        int[][] expect = {
            {103, 0}, {104, 1}, {105, 2}, {106, 3}, {107, 4}, {108, 5}, {109, 6},
            {182, 7}, {183, 8}, {184, 9}, {185, 10}, {186, 11}, {187, 12}, {188, 13}
        };
        for (int i = 0; i < expect.length; i++) {
            int gemId = expect[i][0];
            PlayerAccount sp = mkLvPlayer(9320 + i, 1, 8, 50);
            PlayerAccount.ItemInst arm = PlayerAccount.createStandardEquipItem(17);
            ForgeSystem.setOptParam(arm, ForgeConfig.OPT_STAR_SLOTS, 5);
            sp.bagItems[0] = arm;
            sp.bagItems[1] = new PlayerAccount.ItemInst(gemId, 1);
            ForgeSoulManager.handleCmd1(sp, sockPkt((byte) 0, 0));
            ForgeSoulManager.handleCmd1(sp, sockPkt((byte) 2, 1));
            check(sp.bagItems[1] == null && arm.socketSouls.size() == 1, "Ép #" + gemId + " qua cmd=1 phải thành công");

            sp.bagItems[0] = null;
            sp.bodyItems[0] = arm;
            sp.recalcStats(true);
            switch (gemId) {
                case 103: check(sp.reflectPct == 5, "#103 sai reflectPct"); break;
                case 104: check(sp.bonusExpPct == 5 && sp.bonusGoldPct == 0, "#104 sai bonusExpPct"); break;
                case 105: check(sp.leechKiPct == 5 && sp.leechHpPct == 0, "#105 sai leechKiPct"); break;
                case 106: check(sp.leechHpPct == 5 && sp.leechKiPct == 0, "#106 sai leechHpPct"); break;
                case 107: check(sp.bonusGoldPct == 5 && sp.bonusExpPct == 0, "#107 sai bonusGoldPct"); break;
                case 108: check(sp.pierceMeleePct == 5 && sp.pierceKiPct == 0, "#108 sai pierceMeleePct"); break;
                case 109: check(sp.pierceKiPct == 5 && sp.pierceMeleePct == 0, "#109 sai pierceKiPct"); break;
                case 182: check(sp.dodgePct == 2, "#182 sai dodgePct"); break;
                case 183: check(sp.defense == Math.round(750 * 1.02), "#183 sai pctDef: " + sp.defense); break;
                case 184: check(sp.attack == Math.round(1000 * 1.03), "#184 sai pctAtk: " + sp.attack); break;
                case 185: check(sp.regen30sKiPct == 5 && sp.regen30sHpPct == 0, "#185 sai regen30sKiPct"); break;
                case 186: check(sp.regen30sHpPct == 5 && sp.regen30sKiPct == 0, "#186 sai regen30sHpPct"); break;
                case 187: check(sp.maxMp == Math.round(20_000 * 1.05), "#187 sai pctMp: " + sp.maxMp); break;
                case 188: check(sp.maxHp == Math.round(20_000 * 1.05), "#188 sai pctHp: " + sp.maxHp); break;
            }
        }

        // Chặn ép đè khi đủ số sao đã mở (2 sao -> tối đa 2 viên)
        PlayerAccount fp = mkLvPlayer(9340, 1, 8, 50);
        PlayerAccount.ItemInst twoStar = PlayerAccount.createStandardEquipItem(1);
        ForgeSystem.setOptParam(twoStar, ForgeConfig.OPT_STAR_SLOTS, 2);
        fp.bagItems[0] = twoStar;
        fp.bagItems[1] = new PlayerAccount.ItemInst(103, 1);
        fp.bagItems[2] = new PlayerAccount.ItemInst(104, 1);
        fp.bagItems[3] = new PlayerAccount.ItemInst(184, 1);
        ForgeSoulManager.handleCmd1(fp, sockPkt((byte) 0, 0));
        ForgeSoulManager.handleCmd1(fp, sockPkt((byte) 2, 1));
        ForgeSoulManager.handleCmd1(fp, sockPkt((byte) 2, 2));
        ForgeSoulManager.handleCmd1(fp, sockPkt((byte) 2, 3));
        check(twoStar.socketSouls.size() == 2 && fp.countItemInBag(184) == 1,
            "Không được ép đè / vượt quá số sao đã mở (2/2)");
    }

    private static void verifyShopDropsVersionAndClientStatic(Path root) throws Exception {
        PlayerAccount sp = mkLvPlayer(9350, 1, 28, 50);
        int[][] gemShop = { {239, 25}, {448, 15}, {192, 50}, {235, 30} };
        for (int[] row : gemShop) {
            sp.gold = 100_000_000L;
            sp.gem = row[1] - 1L;
            ShopManager.handleShopBuy(sp, 0, row[0], 1);
            check(sp.gem == row[1] - 1L && sp.gold == 100_000_000L && sp.countItemInBag(row[0]) == 0,
                "Thiếu Ngọc phải từ chối mua #" + row[0] + " dù có 100M Vàng");
            sp.gem = row[1];
            ShopManager.handleShopBuy(sp, 0, row[0], 1);
            check(sp.gem == 0L && sp.gold == 100_000_000L && sp.countItemInBag(row[0]) == 1,
                "Đủ Ngọc mua #" + row[0] + " phải trừ đúng " + row[1] + " Ngọc");
        }
        check(FeatureFlags.ENABLE_PETS && ShopManager.isPurchasableInShop(sp, 373)
            && ShopManager.isPurchasableInShop(sp, 374), "Phải mở #373/#374 khi ENABLE_PETS=true");
        sp.gold = 5_000L; sp.gem = 1_500L;
        ShopManager.handleShopBuy(sp, 0, 373, 1);
        ShopManager.handleShopBuy(sp, 0, 374, 1);
        check(sp.countItemInBag(373) == 1 && sp.gold == 4_000L && sp.countItemInBag(374) == 1 && sp.gem == 500L,
            "#373 giá 1,000 Vàng & #374 giá 1,000 Ngọc");

        int[] reqLvs = { 0, 10, 20, 30, 50 };
        int[] expPrices = { 3_000, 20_000, 80_000, 250_000, 1_000_000 };
        for (int k = 0; k < reqLvs.length; k++) {
            int lvReq = reqLvs[k];
            DataMain.ItemTemplateDef eqTpl = DataMain.ITEMS.values().stream()
                .filter(t -> t.classId == 1 && t.type == 1 && t.levelReq == lvReq).findFirst().orElse(null);
            check(eqTpl != null && ShopManager.getItemShopPrice(eqTpl.id, 170) == expPrices[k],
                "Sai giá Shop 4 món chính Lv." + lvReq);
        }
        check(ShopManager.getItemShopPrice(219, 170) == 1_000_000 && ShopManager.getItemShopPrice(221, 170) == 5_000_000
            && ShopManager.getItemShopPrice(220, 170) == 20_000_000, "Sai giá Shop Giáp LT 1M/5M/20M");

        check(MobDropPickupManager.rollDroppedStoneLevel(0) == 1 && MobDropPickupManager.rollDroppedStoneLevel(74) == 1
            && MobDropPickupManager.rollDroppedStoneLevel(75) == 2 && MobDropPickupManager.rollDroppedStoneLevel(92) == 2
            && MobDropPickupManager.rollDroppedStoneLevel(93) == 3 && MobDropPickupManager.rollDroppedStoneLevel(98) == 3
            && MobDropPickupManager.rollDroppedStoneLevel(99) == 4, "Sai rollDroppedStoneLevel 75/18/6/1%");

        int[] qCnt = new int[3];
        for (int r = 0; r < 100; r++) qCnt[MobDropPickupManager.rollDroppedEquipQuality(0, true, r)]++;
        check(qCnt[0] == 0 && qCnt[1] == 65 && qCnt[2] == 35, "Boss quality phải là 0% Trắng / 65% Vàng / 35% Đỏ");
        check(Arrays.asList(186, 187, 188).contains(MobDropPickupManager.rollBossDragonBallId(15, 0))
            && Arrays.asList(184, 185, 186).contains(MobDropPickupManager.rollBossDragonBallId(30, 1))
            && Arrays.asList(183, 184, 185).contains(MobDropPickupManager.rollBossDragonBallId(45, 2))
            && Arrays.asList(182, 183, 184).contains(MobDropPickupManager.rollBossDragonBallId(70, 0)),
            "Sai rollBossDragonBallId theo cấp Boss");

        check(DataMain.itemVersion >= 179 && DataMain.ITEM_OPTIONS.size() >= 130,
            "version_item phải >= v179 và đủ >= 130 options (hiện tại v" + DataMain.itemVersion + ", opts=" + DataMain.ITEM_OPTIONS.size() + ")");
        for (int oid = 117; oid <= 124; oid++) check(DataMain.ITEM_OPTIONS.containsKey(oid), "Thiếu option #" + oid);
        String[] soulNames = {
            "Linh hồn phản kích", "Linh hồn luyện tập", "Linh hồn sinh khí",
            "Linh hồn sinh lực", "Linh hồn tài lộc", "Linh hồn phá giáp", "Linh hồn phá khí"
        };
        for (int i = 0; i < soulNames.length; i++) {
            check(soulNames[i].equals(DataMain.ITEMS.get(103 + i).name), "Sai tên Linh hồn #" + (103 + i));
        }
        String dbDesc = "Thu thập đủ 7 viên Ngọc rồng từ 1 đến 7 sao để triệu hồi Rồng Thần thực hiện điều ước.";
        for (int dbId = 182; dbId <= 188; dbId++) check(dbDesc.equals(DataMain.ITEMS.get(dbId).desc), "Sai desc Ngọc rồng #" + dbId);
        check(DataMain.ITEMS.get(219).desc.contains("10%") && DataMain.ITEMS.get(219).desc.contains("1.000 phút")
            && DataMain.ITEMS.get(239).desc.contains("+5") && DataMain.ITEMS.get(239).desc.contains("+10"),
            "Sai desc mới của #219 / #239 trong version_item");
        check(ShopManager.buildSupportTab((byte) 1, false).stream().anyMatch(i -> i.templateId == 192)
            && ShopManager.buildSupportTab((byte) 1, false).stream().anyMatch(i -> i.templateId == 235)
            && ShopManager.buildSupportTab((byte) 1, false).stream().anyMatch(i -> i.templateId == 373)
            && ShopManager.buildSupportTab((byte) 1, false).stream().noneMatch(i -> i.templateId == 374),
            "buildSupportTab phải có #192/#235/#373 và KHÔNG chứa #374");
        String shopSrc = Files.readString(root.resolve("Server/src/tlr/server/ShopManager.java"), StandardCharsets.UTF_8);
        String aopSrc = Files.readString(root.resolve("Client/patch_src/aop.java"), StandardCharsets.UTF_8);
        check(shopSrc.substring(shopSrc.indexOf("openSatanShop("), shopSrc.indexOf("openBabaForgeShop(")).contains("Đặc quyền")
            && aopSrc.contains("upgradeSelectedPotential(5)") && aopSrc.contains("upgradeSelectedPotential(10)") && !aopSrc.contains("upgradeSelectedPotential(100)"),
            "openSatanShop thiếu Tab Đặc quyền hoặc aop.java chưa dùng +5/+10");
        String allSrc = Files.readString(root.resolve("Client/patch_src/all.java"), StandardCharsets.UTF_8);
        String tipSrc = Files.readString(root.resolve("Client/patch_src/ExtendedEquipTooltipHelper.java"), StandardCharsets.UTF_8);
        check(allSrc.contains("11561") && tipSrc.contains("buildTooltipTitle") && tipSrc.contains("#FFE040") && tipSrc.contains("#FF5555")
            && tipSrc.contains("Không thể giao dịch") && tipSrc.contains("__TLR_Q__"), "all.java / Tooltip thiếu marker");
    }
}
