package tlr.server;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Kiểm thử hồi quy Trang bị mở rộng (Ô 4/5/6/7), Hành tinh Cold (-50%), Shop Suno (#36),
 * Miễn KI bay Thú cưỡi & đồng bộ Client HUD/Tooltip/Lọc đồ Linh Hồn (<= 400 dòng).
 */
public final class ExtendedEquipSmokeTest {
    private static int checks = 0;

    private ExtendedEquipSmokeTest() {}

    private static void check(boolean cond, String msg) {
        if (!cond) throw new IllegalStateException("EXTENDED_EQUIP_FAIL: " + msg);
        checks++;
    }

    private static DataInputStream buildSelectPacket(byte sub, int arg1, int arg2) throws Exception {
        ByteArrayOutputStream baos = new ByteArrayOutputStream(16);
        DataOutputStream dos = new DataOutputStream(baos);
        dos.writeByte(sub);
        dos.writeInt(arg1);
        if (arg2 >= 0) dos.writeInt(arg2);
        dos.flush();
        return new DataInputStream(new ByteArrayInputStream(baos.toByteArray()));
    }

    public static int verifyAll(Path root) throws Exception {
        checks = 0;
        verifyFeatureFlagsAndSpecs();
        verifyNpcShopsAndSunoColdShop();
        verifyColdPlanetDebuffAndProtection();
        verifyMountsSpeedAndFreeFlight(root);
        verifyForgeExclusions();
        verifyLegacyMigrationAndCombatContracts();
        verifyStaticAndClientParity(root);
        return checks;
    }

    private static void verifyFeatureFlagsAndSpecs() {
        check(!FeatureFlags.STRICT_4_EQUIP_SLOTS && FeatureFlags.ACTIVE_EQUIP_SLOTS == 8,
            "Nhánh mở rộng phải đặt STRICT_4_EQUIP_SLOTS=false và ACTIVE_EQUIP_SLOTS=8");
        check(ExtendedEquipManager.COLD_DEBUFF_HUD_SENTINEL_MS == -2
            && ExtendedEquipManager.getColdDebuffIconId() == 427432,
            "Sentinel Cold HUD phải là -2 với icon 427432");

        // 3 bậc Cải trang theo 5 Archetype (80 / 200 / 400..500 Ngọc)
        ExtendedEquipManager.CostumeSpec t1 = ExtendedEquipManager.getCostumeSpec(157);
        ExtendedEquipManager.CostumeSpec t2 = ExtendedEquipManager.getCostumeSpec(152);
        ExtendedEquipManager.CostumeSpec t3a = ExtendedEquipManager.getCostumeSpec(404);
        ExtendedEquipManager.CostumeSpec t3b = ExtendedEquipManager.getCostumeSpec(485);
        check(t1.tier == 1 && t1.atkPct == 10 && t1.hpKiPct == 10 && t1.gemPrice == 80 && !t1.coldResist, "Sai Bậc 1 #157");
        check(t2.tier == 2 && t2.atkPct == 14 && t2.hpKiPct == 28 && t2.gemPrice == 200 && t2.coldResist, "Sai Bậc 2 #152");
        check(t3a.tier == 3 && t3a.atkPct == 22 && t3a.hpKiPct == 20 && t3a.gemPrice == 400 && t3a.coldResist, "Sai Bậc 3A #404");
        check(t3b.tier == 3 && t3b.atkPct == 17 && t3b.hpKiPct == 38 && t3b.gemPrice == 500 && t3b.coldResist, "Sai Bậc 3B #485");
        check(ExtendedEquipManager.getCostumePct(485) == 17 && ExtendedEquipManager.getCostumeHpKiPct(485) == 38, "Getter cải trang sai");

        // 4 bậc Phụ kiện (60..350 Ngọc: +3/5/7/9% CM, +0/5/8/10% SĐ & +5/10/12/15% HP/KI)
        int[][] accExpected = {{248, 60, 3, 0, 5}, {249, 120, 5, 5, 10}, {274, 220, 7, 8, 12}, {309, 350, 9, 10, 15}};
        for (int i = 0; i < accExpected.length; i++) {
            ExtendedEquipManager.AccSpec cur = ExtendedEquipManager.getAccSpec(accExpected[i][0]);
            check(cur.gemPrice == accExpected[i][1] && cur.critPct == accExpected[i][2]
                && cur.atkPct == accExpected[i][3] && cur.hpKiPct == accExpected[i][4],
                "Sai thông số Phụ kiện #" + accExpected[i][0]);
        }

        // Phân bậc 9 Thú cưỡi / Ván bay (nền 55, tăng đều +5..+15 tức 60..70)
        int[][] mountExpected = {
            {213, 80, 60}, {179, 150, 62}, {217, 220, 63}, {272, 320, 64},
            {446, 400, 66}, {451, 420, 67}, {266, 450, 68}, {452, 460, 69}, {453, 500, 70}
        };
        for (int[] row : mountExpected) {
            ExtendedEquipManager.MountSpec cur = ExtendedEquipManager.getMountSpec(row[0]);
            int bonus = row[2] - 55;
            check(cur.gemPrice == row[1] && cur.moveSpeed == row[2] && cur.flySpeed == row[2]
                && cur.optMove == bonus && cur.optFly == bonus,
                "Thú cưỡi #" + row[0] + " sai giá/tốc độ: " + cur.moveSpeed + "/" + cur.flySpeed);
        }

        // Mọi ItemOpt sinh ra phải hợp lệ trong DataMain.ITEM_OPTIONS
        for (int id : new int[]{157, 152, 404, 485, 248, 309, 213, 266, 432, 436}) {
            PlayerAccount.ItemInst inst = PlayerAccount.createStandardEquipItem(id);
            check(!inst.options.isEmpty(), "Thiếu options cho item #" + id);
            for (PlayerAccount.ItemOpt op : inst.options) {
                check(DataMain.ITEM_OPTIONS.containsKey(op.id), "Option ID không hợp lệ: " + op.id + " ở item #" + id);
            }
        }
    }

    private static void verifyNpcShopsAndSunoColdShop() {
        List<PlayerAccount.ItemInst> costumes = ExtendedEquipManager.buildShopCostumes();
        List<PlayerAccount.ItemInst> mountsAcc = ExtendedEquipManager.buildShopMountsAndAccs();
        List<PlayerAccount.ItemInst> support = ShopManager.buildSupportTab((byte) 1, true);
        check(costumes.isEmpty() && !mountsAcc.isEmpty(), "Shop Cải trang đang tạm gỡ (rỗng) & Thú cưỡi không được rỗng");
        check(!DataMain.ITEMS.containsKey(155) && !DataMain.ITEMS.containsKey(156),
            "Phải xóa hoàn toàn 2 cải trang Broly trùng #155/#156 khỏi version_item");
        check(support.stream().anyMatch(i -> i.templateId == 373)
            && support.stream().noneMatch(i -> i.templateId == 374)
            && ShopManager.buildSatanPrivilegeTab().stream().anyMatch(i -> i.templateId == 374),
            "#373 ở Tab Vật phẩm hành tinh & #374 ở Tab Đặc quyền Satan khi ENABLE_PETS=true");

        PlayerAccount buyer = new PlayerAccount();
        buyer.username = "__smoke_shop_ext__";
        buyer.initCharacter("ShopExt", 1);
        buyer.mapId = 28; // Đảo Kame (Mr. Satan #25 & Bà Hạt Mít #10)
        buyer.gold = 2_000_000L;
        buyer.gem = 3_500L;

        // Chặn mua lậu mọi vật phẩm ngoài whitelist cửa hàng (mọi cải trang đang gỡ khỏi Shop, #337/#338, vé/hộp quà, #449/#450, Áo khoác sai hệ/map)
        for (int badId : new int[]{152, 404, 465, 310, 337, 338, 479, 474, 204, 205, 275, 162, 449, 450, 433, 432}) {
            long goldBefore = buyer.gold, gemBefore = buyer.gem;
            check(!ShopManager.isPurchasableInShop(buyer, badId), "isPurchasableInShop phải từ chối #" + badId);
            ShopManager.handleShopBuy(buyer, 0, badId, 1);
            check(buyer.countItemInBag(badId) == 0 && buyer.gold == goldBefore && buyer.gem == gemBefore, "Phải chặn mua #" + badId);
        }

        // Bán #479 Cải trang Golden Fide (500 Ngọc) thu 250,000 Vàng (500V/Ngọc)
        buyer.bagItems[15] = PlayerAccount.createStandardEquipItem(479);
        long goldBeforeSell = buyer.gold;
        ShopManager.handleShopSell(buyer, 15, (byte) 1);
        check(buyer.bagItems[15] == null && buyer.gold - goldBeforeSell == 250_000L, "Bán #479 phải thu 250,000 Vàng: " + (buyer.gold - goldBeforeSell));

        // Mua bằng Ngọc dù client gửi tabIndex=0 và qty=5 giả vẫn trừ đúng giá phân tầng cho 1 món
        int[][] gemPurchases = {{248, 60}, {309, 350}, {213, 80}, {266, 450}};
        for (int[] row : gemPurchases) {
            long beforeGem = buyer.gem, beforeGold = buyer.gold;
            ShopManager.handleShopBuy(buyer, 0, row[0], 5);
            check(beforeGem - buyer.gem == row[1] && buyer.gold == beforeGold && buyer.countItemInBag(row[0]) == 1,
                "Mua #" + row[0] + " phải trừ đúng " + row[1] + " Ngọc (qty=1)");
        }

        // Mua bằng Ngọc các tiện ích đặc quyền & Bà Hạt Mít (#239 25N, #448 15N, #192 50N, #235 30N)
        for (int[] row : new int[][]{{239, 25}, {448, 15}, {192, 50}, {235, 30}}) {
            long beforeGem = buyer.gem, beforeGold = buyer.gold;
            ShopManager.handleShopBuy(buyer, 0, row[0], 1);
            check(beforeGem - buyer.gem == row[1] && buyer.gold == beforeGold && buyer.countItemInBag(row[0]) == 1,
                "Mua #" + row[0] + " phải trừ đúng " + row[1] + " Ngọc");
        }
        // NPC Suno (#36) tại Làng Jingle (#54) bán Áo khoác mùa đông đúng hệ bằng 500,000 Vàng
        for (int cls = 1; cls <= 5; cls++) {
            PlayerAccount sp = new PlayerAccount();
            sp.username = "__smoke_suno_" + cls; sp.initCharacter("Suno" + cls, cls);
            sp.mapId = 54; sp.gold = 600_000L; sp.gem = 100L;
            NpcDialogueManager.handleNpcTalk(sp, 36);
            check(sp.lastNpcMenuOpts != null && Arrays.asList(sp.lastNpcMenuOpts).contains("Cửa hàng"), "Suno (#36) phải có nút Cửa hàng");
            int coatId = ExtendedEquipManager.getWinterCoatIdForClass(cls);
            check(coatId == 431 + cls, "Sai mã Áo khoác mùa đông cho class " + cls);
            ShopManager.handleShopBuy(sp, 0, coatId, 1);
            check(sp.gold == 100_000L && sp.gem == 100L && sp.countItemInBag(coatId) == 1, "Mua Áo khoác #" + coatId + " sai giá Vàng/Ngọc");
        }
    }

    private static void verifyColdPlanetDebuffAndProtection() {
        PlayerAccount p = new PlayerAccount();
        p.username = "__smoke_cold__";
        p.initCharacter("ColdHero", 1);
        p.level = 50;
        p.mapId = 8; // Trái Đất (không lạnh)
        p.recalcStats(true);
        long baseHp = p.maxHp;
        long baseAtk = p.attack;
        long baseDef = p.defense;
        long now = System.currentTimeMillis();
        long sigWarm = PacketWriter.computeHudBuffSignature(p, now);
        check(!ExtendedEquipManager.isColdDebuffActive(p), "Map #8 không được kích hoạt debuff lạnh");

        // Vào Hành tinh Cold (#54 & #56) không đồ chống lạnh -> -50% HP & SĐ + đổi chữ ký HUD
        for (int coldMap : new int[]{54, 56}) {
            p.mapId = coldMap;
            p.recalcStats(true);
            long sigCold = PacketWriter.computeHudBuffSignature(p, now);
            check(ExtendedEquipManager.isColdDebuffActive(p), "Map #" + coldMap + " thiếu đồ chống lạnh phải bị đóng băng");
            check(p.maxHp == baseHp / 2L && p.attack == baseAtk / 2L,
                "Map #" + coldMap + " phải giảm đúng 50% MaxHP & Attack");
            check(sigCold != sigWarm, "computeHudBuffSignature phải thay đổi khi bị lạnh ở #" + coldMap);
        }

        // Mặc Cải trang bậc 1 (#157 Krillin) -> VẪN bị lạnh -50%!
        p.mapId = 54;
        p.bodyItems[4] = PlayerAccount.createStandardEquipItem(157);
        p.recalcStats(true);
        check(ExtendedEquipManager.isColdDebuffActive(p) && !ExtendedEquipManager.hasColdResist(p),
            "Cải trang bậc 1 #157 không được chống lạnh");
        check(p.maxHp < baseHp && p.attack < baseAtk, "Mặc #157 trên Cold vẫn phải bị giảm 50%");

        // Mặc Cải trang bậc 2 (#152, #494) & bậc 3 (#404, #474, #492, #493) -> Hết lạnh 100%, hồi đủ + bonus!
        for (int cid : new int[]{152, 404, 474}) {
            p.bodyItems[4] = PlayerAccount.createStandardEquipItem(cid);
            p.recalcStats(true);
            check(!ExtendedEquipManager.isColdDebuffActive(p) && ExtendedEquipManager.hasColdResist(p),
                "Cải trang #" + cid + " phải chống lạnh 100%");
            check(p.maxHp > baseHp && p.attack > baseAtk, "Hết lạnh với #" + cid + " phải cộng đủ chỉ số dương");
            check(PacketWriter.computeHudBuffSignature(p, now) == sigWarm,
                "Hết lạnh với #" + cid + " phải tắt cờ Cold khỏi HUD signature");
        }
        // Kiểm chứng cải trang mới (#489, #492..#504)
        int[][] newCostumes = {{489,274,127400,3,17,38,450},{492,270,127000,3,22,20,400},{493,271,127100,3,26,24,500},{494,272,127200,2,12,28,200},
            {495,273,127300,3,15,34,400},{496,275,127500,2,14,28,200},{497,276,127600,2,14,28,200},{498,277,127700,3,20,20,400},
            {499,278,127800,3,20,20,400},{500,279,127900,3,20,38,500},{501,280,128000,3,15,34,400},{502,281,128100,3,17,38,500},{503,282,128200,3,20,38,500},{504,283,128300,3,20,38,500}};
        for (int[] nc : newCostumes) {
            DataMain.ItemTemplateDef tpl = DataMain.ITEMS.get(nc[0]);
            ExtendedEquipManager.CostumeSpec sp = ExtendedEquipManager.getCostumeSpec(nc[0]);
            check(tpl != null && tpl.type == 6 && tpl.iconId == nc[2], "Sai template cải trang #" + nc[0]);
            check(WorldConfig.mapCostumeToCharData(nc[0]) == nc[1] && DataMain.VALID_CHAR_ANIMS.contains(nc[1]), "Thiếu charDataId #" + nc[1]);
            check(sp.tier == nc[3] && sp.atkPct == nc[4] && sp.hpKiPct == nc[5] && sp.gemPrice == nc[6] && sp.coldResist, "Sai spec #" + nc[0]);
            p.bodyItems[4] = PlayerAccount.createStandardEquipItem(nc[0]); p.recalcStats(true);
            check(p.getCharDataId() == nc[1] && !ExtendedEquipManager.isColdDebuffActive(p) && ItemTradePolicy.isNonTradable(p.bodyItems[4]), "Lỗi mặc #" + nc[0]);
        }

        // Tháo cải trang -> lạnh lại -> mặc Áo khoác mùa đông #432 vào Ô 7 qua BagEquipManager -> hết lạnh 100%
        p.bodyItems[4] = null;
        p.recalcStats(true);
        check(ExtendedEquipManager.isColdDebuffActive(p), "Tháo cải trang tại Cold phải lạnh trở lại");
        p.bagItems[0] = PlayerAccount.createStandardEquipItem(432);
        BagEquipManager.handleInventoryAction(p, (byte) 0, 0, 0);
        check(p.bodyItems[7] != null && p.bodyItems[7].templateId == 432, "Áo khoác #432 phải mặc vào Ô 7");
        check(!ExtendedEquipManager.isColdDebuffActive(p) && ExtendedEquipManager.hasColdResist(p),
            "Áo khoác mùa đông #432 phải chống lạnh 100%");
        check(p.maxHp == baseHp + 6_000L && p.defense == baseDef + 150L && p.attack == baseAtk,
            "Mặc #432 phải hồi đủ SĐ 100% (" + baseAtk + "), +6,000 HP (" + p.maxHp + ") & +150 Giáp (" + p.defense + ")");
        check(PacketWriter.computeHudBuffSignature(p, now) == sigWarm,
            "Mặc #432 phải tắt cờ Cold khỏi HUD signature");
    }

    private static void verifyMountsSpeedAndFreeFlight(Path root) throws Exception {
        PlayerAccount p = new PlayerAccount();
        p.username = "__smoke_mount__";
        p.initCharacter("MountFly", 1);
        p.recalcStats(true);
        long baseHp = p.maxHp, baseMp = p.maxMp, baseAtk = p.attack;
        check(!ExtendedEquipManager.isFreeFlightMount(p) && p.moveSpeed == 55L && p.flySpeed == 55L,
            "Không thú cưỡi phải giữ tốc độ 55/55 và không miễn KI");
        p.ssjLevel = 6; p.isMonkey = true; p.recalcStats(true);
        check(p.moveSpeed == 55L && p.flySpeed == 55L, "SSJ và Biến Khỉ KHÔNG được cộng tốc độ");
        p.ssjLevel = 0; p.isMonkey = false; p.bodyItems[6] = PlayerAccount.createStandardEquipItem(17);
        p.recalcStats(true);
        check(p.moveSpeed == 55L && p.flySpeed == 55L, "Ô 6 không phải type==17 phải giữ tốc độ 55/55");

        p.bodyItems[6] = PlayerAccount.createStandardEquipItem(213); p.recalcStats(true);
        check(ExtendedEquipManager.isFreeFlightMount(p) && p.moveSpeed == 63L && p.flySpeed == 63L
            && p.maxHp == baseHp + 2_500L && p.maxMp == baseMp + 2_500L && p.attack == baseAtk
            && ForgeSystem.getOptParam(p.bodyItems[6], 19) == 5 && ForgeSystem.getOptParam(p.bodyItems[6], 27) == 5
            && ForgeSystem.getOptParam(p.bodyItems[6], 44) == 5 && ForgeSystem.getOptParam(p.bodyItems[6], 28) == 5, "Cân đẩu vân #213 sai tốc độ/hiệu ứng");

        p.bodyItems[6] = PlayerAccount.createStandardEquipItem(266); p.recalcStats(true);
        check(ExtendedEquipManager.isFreeFlightMount(p) && p.moveSpeed == 77L && p.flySpeed == 77L
            && p.maxHp == baseHp + 12_000L && p.maxMp == baseMp + 12_000L && p.attack == baseAtk + 800L
            && ForgeSystem.getOptParam(p.bodyItems[6], 28) == 15 && ForgeSystem.getOptParam(p.bodyItems[6], 89) == 8, "Icarus vàng #266 sai");

        p.bodyItems[6] = PlayerAccount.createStandardEquipItem(453); p.recalcStats(true);
        check(p.moveSpeed == 81L && p.flySpeed == 81L
            && ForgeSystem.getOptParam(p.bodyItems[6], 19) == 15 && ForgeSystem.getOptParam(p.bodyItems[6], 27) == 15
            && ForgeSystem.getOptParam(p.bodyItems[6], 44) == 15, "Pod #453 sai 81/81");

        String srvMain = Files.readString(root.resolve("Server/src/tlr/server/TlrServerMain.java"), StandardCharsets.UTF_8);
        String econSrc = Files.readString(root.resolve("Server/src/tlr/server/EconomyFlightHelper.java"), StandardCharsets.UTF_8);
        check(srvMain.contains("EconomyFlightHelper.handleFlightToggle(p, z, wantFly)")
            && econSrc.contains("ExtendedEquipManager.isFreeFlightMount(p)") && econSrc.contains("!canStartOrKeepFlying(p)"),
            "TlrServerMain cmd=79 sub=0 phải gọi EconomyFlightHelper.handleFlightToggle miễn KI khi đeo thú cưỡi");
        p.isFlying = true; p.mp = 0L; p.bodyItems[6] = PlayerAccount.createStandardEquipItem(213);
        BagEquipManager.handleInventoryAction(p, (byte) 1, 6, 0);
        check(p.bodyItems[6] == null && !p.isFlying, "Tháo Thú cưỡi lúc isFlying && mp==0 phải tự hạ cánh");
    }

    private static void verifyForgeExclusions() throws Exception {
        PlayerAccount p = new PlayerAccount();
        p.username = "__smoke_forge_ext__";
        p.initCharacter("ForgeLock", 1);
        int[] forbiddenIds = {152, 404, 248, 213, 432};
        ForgeConfig.ForgeSession s = ForgeConfig.session(p);
        for (int idx = 0; idx < forbiddenIds.length; idx++) {
            int id = forbiddenIds[idx];
            check(!ForgeConfig.isMain4ForgeEquip(id) && !ForgeConfig.isSoulForgeEquip(id),
                "Item #" + id + " bị cấm Cường hóa, Khảm Đá và Linh Hồn Hóa");
            p.bagItems[idx] = PlayerAccount.createStandardEquipItem(id);
            ForgeUpgradeManager.handleCmd46(p, buildSelectPacket((byte) 0, idx, 1));
            ForgeStoneManager.handleCmd11(p, buildSelectPacket((byte) 0, idx, -1));
            ForgeSoulManager.handleCmd103(p, buildSelectPacket((byte) 0, idx, -1));
            ForgeSoulManager.handleCmd1(p, buildSelectPacket((byte) 0, idx, -1));
            check(s.upEquipIdx == -1 && s.stoneEquipIdx == -1 && s.awakenEquipIdx == -1 && s.soulEquipIdx == -1,
                "Manager Đập đồ phải từ chối #" + id);
        }
    }

    private static void verifyLegacyMigrationAndCombatContracts() {
        // (a) M1: migrate đồ mở rộng cũ từ JSON (#248, #485, #213, #432) sang chỉ số mới chuẩn xác
        PlayerAccount.ItemInst oldAcc = new PlayerAccount.ItemInst(248, 1);
        oldAcc.options.addAll(Arrays.asList(new PlayerAccount.ItemOpt(13, 500), new PlayerAccount.ItemOpt(17, 100)));
        ForgeSystem.repairLegacyForgedOptions(oldAcc);
        check(ForgeSystem.getOptParam(oldAcc, 13) == 300 && ForgeSystem.getOptParam(oldAcc, 17) == 0 && ForgeSystem.getOptParam(oldAcc, 83) == 3
            && ForgeSystem.getOptParam(oldAcc, 41) == 5 && ForgeSystem.getOptParam(oldAcc, 42) == 5 && ForgeSystem.getOptParam(oldAcc, 43) == 0
            && ForgeSystem.getOptParam(oldAcc, 50) == 30,
            "M1: Phụ kiện #248 cũ phải migrate sang +3% CM / +5% HP-KI / +300 SĐ / +30% Giảm mù");
        PlayerAccount.ItemInst oldCostume = new PlayerAccount.ItemInst(485, 1);
        oldCostume.options.addAll(Arrays.asList(new PlayerAccount.ItemOpt(41, 30), new PlayerAccount.ItemOpt(42, 30), new PlayerAccount.ItemOpt(43, 30)));
        PlayerAccount.ItemInst[] jsonArr = new PlayerAccount.ItemInst[]{oldCostume};
        PlayerAccount.ItemInst[] loaded = new PlayerAccount.ItemInst[1];
        PlayerAccount.readItemsJson(new com.badlogic.gdx.utils.JsonReader().parse(PlayerAccount.itemsToJson(jsonArr)), loaded);
        check(ForgeSystem.getOptParam(loaded[0], 41) == 38 && ForgeSystem.getOptParam(loaded[0], 42) == 26
            && ForgeSystem.getOptParam(loaded[0], 43) == 17, "M1: readItemsJson phải migrate #485 sang Tank +38% HP / +26% KI / +17% SĐ");
        PlayerAccount petHolder = new PlayerAccount(); petHolder.initCharacter("PetNorm", 1);
        petHolder.pet.exists = true; petHolder.pet.bodyItems[4] = oldCostume;
        PetProfileGrowthService.sanitizeAndReconcileLoadedPet(petHolder);
        check(ForgeSystem.getOptParam(petHolder.pet.bodyItems[4], 41) == 38 && ForgeSystem.getOptParam(petHolder.pet.bodyItems[4], 43) == 17,
            "M1: Pet slot 4 phải đồng bộ quy chuẩn Archetype");
        PlayerAccount.ItemInst oldMount = new PlayerAccount.ItemInst(213, 1);
        oldMount.options.add(new PlayerAccount.ItemOpt(11, 9999));
        ForgeSystem.repairLegacyForgedOptions(oldMount);
        check(ForgeSystem.getOptParam(oldMount, 11) == 2_500 && ForgeSystem.getOptParam(oldMount, 44) == 5 && ForgeSystem.getOptParam(oldMount, 28) == 5,
            "M1: Ván bay #213 phải đồng bộ +2.500 HP & +5% tốc chạy");
        PlayerAccount.ItemInst oldCoat = new PlayerAccount.ItemInst(432, 1);
        oldCoat.options.add(new PlayerAccount.ItemOpt(11, 300));
        ForgeSystem.repairLegacyForgedOptions(oldCoat);
        check(ForgeSystem.getOptParam(oldCoat, 11) == 6_000 && ForgeSystem.getOptParam(oldCoat, 15) == 150, "M1: Áo khoác #432 phải +6k HP/+150 Giáp");
        // (b) L3: applyFailBasePenalty10Pct trên đồ rớt Đỏ giữ opt 124 == 2 và trừ 10% từ baseOpts Đỏ
        PlayerAccount.ItemInst redGlove = PlayerAccount.createDroppedEquipItem(19, 2);
        int penBaseSd = ForgeConfig.minus10PctHalfUp(ForgeSystem.getOptParam(redGlove, 13));
        ForgeSystem.setOptParam(redGlove, ForgeConfig.OPT_UPGRADE_LEVEL, 6);
        ForgeSystem.repairLegacyForgedOptions(redGlove);
        ForgeConfig.applyFailBasePenalty10Pct(redGlove);
        ForgeSystem.repairLegacyForgedOptions(redGlove);
        check(ForgeSystem.getOptParam(redGlove, ForgeConfig.OPT_QUALITY) == 2 && !redGlove.baseOpts.isEmpty()
            && redGlove.baseOpts.get(0).param == penBaseSd && ForgeSystem.getOptParam(redGlove, 13) == ForgeConfig.calcCompoundUpgradedStat(penBaseSd, 6),
            "Phạt -10% trên đồ rớt Đỏ phải giữ opt 124==2 và trừ 10% từ baseOpts Đỏ");
        // (c) L3: getSkillPiercePct tách riêng #108 (cận chiến) vs #109 (chưởng)
        PlayerAccount pa = new PlayerAccount();
        pa.initCharacter("PierceCheck", 1);
        PlayerAccount.ItemInst arm = PlayerAccount.createStandardEquipItem(17);
        ForgeSystem.setOptParam(arm, ForgeConfig.OPT_STAR_SLOTS, 1);
        arm.socketSouls.add(new PlayerAccount.ItemInst(ForgeConfig.SOUL_PIERCE_MELEE, 1));
        pa.bodyItems[0] = arm;
        pa.recalcStats(true);
        check(CombatDamageEngine.getSkillPiercePct(pa, 1) == 5 && CombatDamageEngine.getSkillPiercePct(pa, 2) == 0, "#108 chỉ xuyên giáp cận chiến");
        arm.socketSouls.set(0, new PlayerAccount.ItemInst(ForgeConfig.SOUL_PIERCE_KI, 1));
        pa.recalcStats(true);
        check(CombatDamageEngine.getSkillPiercePct(pa, 1) == 0 && CombatDamageEngine.getSkillPiercePct(pa, 2) == 5, "#109 chỉ xuyên giáp chưởng");
    }

    private static void verifyStaticAndClientParity(Path root) throws Exception {
        Path mgrPath = root.resolve("Server/src/tlr/server/ExtendedEquipManager.java");
        Path testPath = root.resolve("Server/src/tlr/server/ExtendedEquipSmokeTest.java");
        check(Files.readAllLines(mgrPath, StandardCharsets.UTF_8).size() <= 400, "ExtendedEquipManager.java vượt 400 dòng");
        check(Files.readAllLines(testPath, StandardCharsets.UTF_8).size() <= 400, "ExtendedEquipSmokeTest.java vượt 400 dòng");
        check(Files.isRegularFile(root.resolve("Assets_Game/04_Vat_Pham/27_Tap_luyen/427432.png")), "Thiếu asset 427432.png cho icon Cold HUD");

        Path cli = root.resolve("Client/patch_src");
        String amcSrc = Files.readString(cli.resolve("amc.java"), StandardCharsets.UTF_8);
        check(amcSrc.contains("isWinterCoatId") && amcSrc.contains("isSoulEquipItem") && !amcSrc.contains("Pixmap.fillCircle"),
            "amc.java phải lọc #432..#436 khỏi Linh Hồn Hóa và cấm Pixmap.fillCircle");

        Path tipPath = cli.resolve("ExtendedEquipTooltipHelper.java"), bossPath = cli.resolve("BossEngine.java");
        check(Files.isRegularFile(tipPath) && Files.readAllLines(tipPath, StandardCharsets.UTF_8).size() <= 400, "ExtendedEquipTooltipHelper > 400");
        check(Files.readAllLines(bossPath, StandardCharsets.UTF_8).size() <= 400, "BossEngine.java > 400");
        String tipSrc = Files.readString(tipPath, StandardCharsets.UTF_8);
        check(tipSrc.contains("Không bị lạnh ở Hành tinh Cold") && tipSrc.contains("Bay không tốn KI"), "ExtendedEquipTooltipHelper thiếu text");
        check(ExtendedEquipManager.isBrolyCostumeId(465) && ExtendedEquipManager.isColdResistCostumeId(465) && tipSrc.contains("case 465:"), "#465 lệch");
        for (DataMain.ItemTemplateDef def : DataMain.ITEMS.values()) {
            if (def.type == 6) check(ExtendedEquipManager.isColdResistCostumeId(def.id) == tipSrc.contains("case " + def.id + ":"), "Lệch #" + def.id);
        }
        java.util.regex.Matcher mCase = java.util.regex.Pattern.compile("case\\s+(\\d+)\\s*:").matcher(tipSrc);
        while (mCase.find()) check(ExtendedEquipManager.isColdResistCostumeId(Integer.parseInt(mCase.group(1))), "Thừa case #" + mCase.group(1));
        String bossSrc = Files.readString(bossPath, StandardCharsets.UTF_8), anfSrc = Files.readString(cli.resolve("anf.java"), StandardCharsets.UTF_8), pipeSrc = Files.readString(cli.resolve("UiStageLayerPipeline.java"), StandardCharsets.UTF_8);
        check(bossSrc.contains("COLD_DEBUFF_HUD_SENTINEL_MS = -2") && bossSrc.contains("\"Lạnh -50%\"") && bossSrc.contains("24.0f") && bossSrc.contains("HudBuffActor") && anfSrc.contains("HudBuffActor") && pipeSrc.contains("HudBuffActor"), "Thiếu HUD Lạnh -50%");

        String patchPy = Files.readString(root.resolve("scripts/patch_ady_v2.py"), StandardCharsets.UTF_8);
        check(patchPy.contains("def patch_atq():") && patchPy.contains("ExtendedEquipTooltipHelper") && patchPy.contains("buildTooltipBody"),
            "patch_ady_v2.py thiếu hook atq.a(agh) -> ExtendedEquipTooltipHelper");

        Path gameJar = root.resolve("Client/game.jar");
        if (Files.isRegularFile(gameJar)) {
            try (ZipFile zf = new ZipFile(gameJar.toFile())) {
                check(zf.getEntry("ExtendedEquipTooltipHelper.class") != null && zf.getEntry("BossEngine$HudBuffActor.class") != null,
                    "Client/game.jar thiếu ExtendedEquipTooltipHelper.class hoặc BossEngine$HudBuffActor.class");
                ZipEntry atqEntry = zf.getEntry("atq.class");
                check(atqEntry != null, "Client/game.jar thiếu atq.class");
                String atqCp = new String(zf.getInputStream(atqEntry).readAllBytes(), StandardCharsets.ISO_8859_1);
                check(atqCp.contains("ExtendedEquipTooltipHelper") && atqCp.contains("buildTooltipBody"),
                    "atq.class trong Client/game.jar chưa hook ExtendedEquipTooltipHelper.buildTooltipBody");
            }
        }
    }
}
