package tlr.server;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Kiểm thử hồi quy Mảng 3A — 4 Ô Trang bị mới (Pet bay #9, Đeo lưng #10, Danh hiệu #12, Hồn ma Gotenks #13).
 */
public final class TitleWingEquipSmokeTest {
    private static int checks = 0;

    private TitleWingEquipSmokeTest() {}

    private static void check(boolean cond, String msg) {
        if (!cond) throw new IllegalStateException("TITLE_WING_FAIL: " + msg);
        checks++;
    }

    public static int verifyAll(Path root) throws Exception {
        checks = 0;
        verifyFlagsSpecsAssetsAndBalance(root);
        verifyBagNonStackAndJsonMigration();
        verifyEquipUnequipStatsAndPackets();
        verifySatanShopPurchases();
        verifyClientStaticParity(root);
        return checks;
    }

    private static void verifyFlagsSpecsAssetsAndBalance(Path root) throws Exception {
        check(FeatureFlags.ENABLE_TITLES_WINGS && FeatureFlags.ACTIVE_EQUIP_SLOTS == 8 && !FeatureFlags.STRICT_4_EQUIP_SLOTS,
            "ENABLE_TITLES_WINGS phải bật với ACTIVE_EQUIP_SLOTS=8");

        Path srv = root.resolve("Server/src/tlr/server");
        Path cli = root.resolve("Client/patch_src");
        check(Files.readAllLines(srv.resolve("TitleWingEquipManager.java"), StandardCharsets.UTF_8).size() <= 400,
            "TitleWingEquipManager.java vượt 400 dòng");
        check(Files.readAllLines(srv.resolve("TitleWingEquipSmokeTest.java"), StandardCharsets.UTF_8).size() <= 400,
            "TitleWingEquipSmokeTest.java vượt 400 dòng");
        check(Files.readAllLines(srv.resolve("PlayerAccount.java"), StandardCharsets.UTF_8).size() <= 1800,
            "PlayerAccount.java vượt 1800 dòng");
        check(Files.readAllLines(cli.resolve("aog.java"), StandardCharsets.UTF_8).size() <= 400,
            "aog.java vượt 400 dòng");
        check(Files.readAllLines(cli.resolve("abz.java"), StandardCharsets.UTF_8).size() <= 140,
            "abz.java vượt 140 dòng");
        check(Files.readAllLines(cli.resolve("BossEngine.java"), StandardCharsets.UTF_8).size() <= 400,
            "BossEngine.java vượt 400 dòng");

        for (int s : new int[]{9, 10, 12, 13}) {
            check(TitleWingEquipManager.isSupportedSlot(s) && TitleWingEquipManager.isBodySlotExposed(s),
                "Slot mới #" + s + " phải mở");
        }
        for (int s : new int[]{-1, 8, 11, 14}) {
            check(!TitleWingEquipManager.isSupportedSlot(s) && !TitleWingEquipManager.isBodySlotExposed(s),
                "Slot #" + s + " phải giữ khóa");
        }
        check(TitleWingEquipManager.isBlockedJunkItem(201) && !TitleWingEquipManager.isAllowedTemplateId(201),
            "Phải chặn hoàn toàn item test #201");
        check(TitleWingEquipManager.ALL_ITEM_IDS.length == 11, "Phải có đúng 11 vật phẩm Mảng 3A");

        int[][] expected = {
            {265, 9, 36, 1, 180, 3}, {271, 9, 36, 2, 180, 4}, {305, 9, 36, 3, 220, 3},
            {410, 9, 36, 4, 320, 4}, {464, 9, 36, 7, 480, 4}, {462, 9, 36, 5, 550, 4},
            {463, 9, 36, 6, 550, 4}, {267, 10, 37, 1, 400, 4},
            {383, 12, 46, 1, 650, 4}, {385, 12, 46, 2, 650, 3}, {412, 13, 48, 1, 550, 5}
        };
        for (int[] row : expected) {
            int id = row[0];
            DataMain.ItemTemplateDef tpl = DataMain.ITEMS.get(id);
            TitleWingEquipManager.EquipSpec sp = TitleWingEquipManager.getSpec(id);
            check(tpl != null && sp != null && tpl.type == row[2], "Thiếu hoặc sai type item #" + id);
            check(sp.slot == row[1] && sp.itemType == row[2] && sp.renderId == row[3]
                && sp.gemPrice == row[4] && sp.opts.length == row[5],
                "Sai spec item #" + id);
            check(ItemTradePolicy.isNonTradable(id), "Item #" + id + " bắt buộc khóa giao dịch");
            PlayerAccount.ItemInst inst = PlayerAccount.createStandardEquipItem(id);
            check(inst.options.size() == row[5], "Item #" + id + " thiếu options chuẩn");
            int hp = 0, ki = 0, atk = 0;
            for (PlayerAccount.ItemOpt op : inst.options) {
                check(DataMain.ITEM_OPTIONS.containsKey(op.id), "OptionId không tồn tại: " + op.id);
                check(op.id != 117 && op.id != 118 && op.id != 119 && op.id != 120,
                    "Không dùng tách lẻ TNSM/Vàng (117/118) hay Xuyên giáp (119/120) ở #" + id);
                if (op.id == 41) hp += op.param;
                if (op.id == 42) ki += op.param;
                if (op.id == 43) atk += op.param;
            }
            if (atk > 0) {
                check(hp * 2 >= atk * 3 && ki * 2 >= atk * 3,
                    "Vi phạm tỉ lệ %HP/%KI >= 1.5x %SĐ ở #" + id + ": HP=" + hp + ", KI=" + ki + ", SD=" + atk);
            }
        }

        // Kiểm tra đủ PNG icon & sprite frames trên Assets_Game/04_Vat_Pham/
        Path vp = root.resolve("Assets_Game/04_Vat_Pham");
        String[] assetChecks = {
            "36_Pet_bay/265_Puar/436265.png", "36_Pet_bay/265_Puar/436804.png",
            "36_Pet_bay/271_Gregory/436271.png", "36_Pet_bay/271_Gregory/436808.png",
            "36_Pet_bay/305_Giru/436305.png", "36_Pet_bay/305_Giru/436812.png",
            "36_Pet_bay/410_Usher/436410.png", "36_Pet_bay/410_Usher/436816.png",
            "36_Pet_bay/462_Pet_bay_Friza/436462.png", "36_Pet_bay/462_Pet_bay_Friza/436821.png",
            "36_Pet_bay/463_Pet_Janempa/436463.png", "36_Pet_bay/463_Pet_Janempa/436826.png",
            "36_Pet_bay/464_Pet_Frost/436464.png", "36_Pet_bay/464_Pet_Frost/436831.png",
            "37_Deo_lung/267_Gay_nhu_y/437267.png", "37_Deo_lung/267_Gay_nhu_y/437808.png",
            "46_Danh_hieu/383_Thong_linh/446383.png", "46_Danh_hieu/383_Thong_linh/446804.png",
            "46_Danh_hieu/385_Dai_gia/446385.png", "46_Danh_hieu/385_Dai_gia/446808.png",
            "48_Pet_dac_biet/412_Hon_ma_Gotenks/448412.png", "48_Pet_dac_biet/412_Hon_ma_Gotenks/448808.png"
        };
        for (String rel : assetChecks) {
            check(Files.isRegularFile(vp.resolve(rel)), "Thiếu asset PNG: " + rel);
        }
    }

    private static void verifyBagNonStackAndJsonMigration() {
        PlayerAccount p = new PlayerAccount();
        p.initCharacter("BagNonStack", 1);
        PlayerAccount.ItemInst a = PlayerAccount.createStandardEquipItem(265);
        PlayerAccount.ItemInst b = PlayerAccount.createStandardEquipItem(265);
        int s1 = p.addItemToBag(a);
        int s2 = p.addItemToBag(b);
        check(s1 >= 0 && s2 >= 0 && s1 != s2 && p.bagItems[s1].quantity == 1 && p.bagItems[s2].quantity == 1,
            "Pet bay/Danh hiệu không được phép cộng dồn stack trong hành trang (s1=" + s1 + ", s2=" + s2 + ")");
        for (int id : TitleWingEquipManager.ALL_ITEM_IDS) {
            check(!PlayerTradeExecutor.isStackableItem(id), "Item #" + id + " không được phép stack");
        }
        check(!PlayerTradeExecutor.isStackableItem(201), "Item #201 không được phép stack");
        java.util.Arrays.fill(p.bagItems, PlayerAccount.createStandardEquipItem(1));
        p.bagItems[0] = PlayerAccount.createStandardEquipItem(265);
        check(!MailboxManager.canFitAllInBag(p, List.of(PlayerAccount.createStandardEquipItem(265))),
            "Túi đầy 40/40 có sẵn #265 không được coi là còn chỗ nhận thư #265");

        PlayerAccount.ItemInst[] arr = {
            new PlayerAccount.ItemInst(265, 1), new PlayerAccount.ItemInst(267, 1),
            new PlayerAccount.ItemInst(383, 1), new PlayerAccount.ItemInst(412, 1)
        };
        PlayerAccount.ItemInst[] loaded = new PlayerAccount.ItemInst[4];
        PlayerAccount.readItemsJson(new com.badlogic.gdx.utils.JsonReader().parse(PlayerAccount.itemsToJson(arr)), loaded);
        for (int i = 0; i < loaded.length; i++) {
            check(loaded[i] != null && !loaded[i].options.isEmpty(),
                "readItemsJson phải tự chuẩn hóa option khi thiếu ở #" + arr[i].templateId);
        }
    }

    private static void verifyEquipUnequipStatsAndPackets() throws Exception {
        PlayerAccount p = new PlayerAccount();
        p.playerId = 77701;
        p.username = "__tw_smoke_player__";
        p.initCharacter("SmokeTW", 1);
        p.level = 10;
        p.bodyItems[0] = PlayerAccount.createStandardEquipItem(1); // Áo +30 Giáp nền cho test % Giáp
        p.recalcStats(true);

        long baseHp = p.maxHp, baseMp = p.maxMp, baseAtk = p.attack, baseDef = p.defense, baseCrit = p.crit;
        int baseExp = p.bonusExpPct, baseGold = p.bonusGoldPct, baseDodge = p.dodgePct, baseReflect = p.reflectPct;
        int basePierceM = p.pierceMeleePct, basePierceK = p.pierceKiPct;
        int baseRegHp = p.regen30sHpPct, baseRegKi = p.regen30sKiPct;
        int baseLeechHp = p.leechHpPct, baseLeechKi = p.leechKiPct;

        // Chặn item rác #201 và các ô khóa 8, 11
        p.bagItems[0] = new PlayerAccount.ItemInst(201, 1);
        BagEquipManager.handleInventoryAction(p, (byte) 0, 0, 0);
        check(p.bodyItems[10] == null && p.bagItems[0] != null && p.bagItems[0].templateId == 201,
            "Phải chặn mặc item rác #201 vào ô 10");

        p.bagItems[1] = PlayerAccount.createStandardEquipItem(458); // type=34 (slot 8)
        BagEquipManager.handleInventoryAction(p, (byte) 0, 1, 0);
        check(p.bodyItems[8] == null && p.bagItems[1] != null, "Ô 8 (Linh hồn CT đệ tử) trên Sư phụ phải giữ khóa");

        for (DataMain.ItemTemplateDef it : DataMain.ITEMS.values()) {
            DataMain.ItemCategoryDef cat = DataMain.ITEM_CATEGORIES.get(it.type);
            if (cat != null && cat.bodyPart == 11) {
                p.bagItems[2] = new PlayerAccount.ItemInst(it.id, 1);
                BagEquipManager.handleInventoryAction(p, (byte) 0, 2, 0);
                check(p.bodyItems[11] == null, "Ô 11 phải giữ khóa");
                p.bagItems[2] = null;
                break;
            }
        }
        p.bagItems[0] = null;
        p.bagItems[1] = null;

        // Test từng Pet bay (7 mẫu) theo thế mạnh riêng
        int[][] petChecks = {
            {265, 1}, {271, 2}, {305, 3}, {410, 4}, {462, 5}, {463, 6}, {464, 7}
        };
        for (int[] pc : petChecks) {
            int slotBag = p.addItemToBag(PlayerAccount.createStandardEquipItem(pc[0]));
            BagEquipManager.handleInventoryAction(p, (byte) 0, slotBag, 0);
            check(p.bodyItems[9] != null && p.bodyItems[9].templateId == pc[0]
                && TitleWingEquipManager.getFlyingPetRenderId(p) == pc[1],
                "Mặc Pet bay #" + pc[0] + " sai renderId");
            if (pc[0] == 265) check(p.bonusExpPct == baseExp + 15 && p.bonusGoldPct == baseGold + 15 && p.maxHp > baseHp && p.maxMp > baseMp, "Sai stat Puar");
            if (pc[0] == 271) check(p.regen30sHpPct == baseRegHp + 6 && p.regen30sKiPct == baseRegKi + 6, "Sai stat Gregory");
            if (pc[0] == 305) check(p.leechHpPct == baseLeechHp + 8 && p.leechKiPct == baseLeechKi + 8, "Sai stat Giru");
            if (pc[0] == 410) check(p.dodgePct == baseDodge + 10 && p.reflectPct == baseReflect + 10, "Sai stat Usher");
            if (pc[0] == 462) check(p.attack > baseAtk && p.crit == baseCrit + 60, "Sai stat Friza");
            if (pc[0] == 463) check(p.defense > baseDef && p.leechHpPct == baseLeechHp + 8, "Sai stat Janempa");
            if (pc[0] == 464) check(p.maxMp > baseMp && p.leechKiPct == baseLeechKi + 6 && p.regen30sKiPct == baseRegKi + 6, "Sai stat Frost");
            BagEquipManager.handleInventoryAction(p, (byte) 1, 9, 0);
            p.bagItems[0] = null;
            p.bagItems[1] = null;
        }

        // Mặc đồng thời cả 4 ô mới: #464 (Pet Frost, 7), #267 (Gậy như ý, 1), #383 (Thống lĩnh, 1), #412 (Gotenks, 1)
        for (int id : new int[]{464, 267, 383, 412}) {
            int b = p.addItemToBag(PlayerAccount.createStandardEquipItem(id));
            BagEquipManager.handleInventoryAction(p, (byte) 0, b, 0);
        }
        check(TitleWingEquipManager.getFlyingPetRenderId(p) == 7
            && TitleWingEquipManager.getBackEquipRenderId(p) == 1
            && TitleWingEquipManager.getTitleRenderId(p) == 1
            && TitleWingEquipManager.getGhostPetRenderId(p) == 1,
            "Thiếu renderId khi mặc đủ 4 ô mới");
        check(p.pierceMeleePct == basePierceM && p.pierceKiPct == basePierceK
            && p.crit == baseCrit + 100 && p.dodgePct == baseDodge + 5
            && p.leechHpPct == baseLeechHp + 6 && p.leechKiPct == baseLeechKi + 12
            && p.regen30sKiPct == baseRegKi + 6
            && p.maxHp > baseHp && p.maxMp > baseMp && p.attack > baseAtk,
            "Tổng hợp chỉ số 4 ô mới sai");

        // Kiểm tra #385 Đại gia (gộp chung TNSM & Vàng +25% qua opt 28)
        int b385 = p.addItemToBag(PlayerAccount.createStandardEquipItem(385));
        BagEquipManager.handleInventoryAction(p, (byte) 0, b385, 0);
        check(TitleWingEquipManager.getTitleRenderId(p) == 2
            && p.bonusGoldPct == baseGold + 25 && p.bonusExpPct == baseExp + 25,
            "Danh hiệu #385 Đại gia sai renderId/stat");

        // Kiểm tra gói tin writePlayerDataDivery khớp byte Client aga.a(abh) (aby.j = false để Gotenks hiển thị!)
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        PacketWriter.writePlayerDataDivery(new DataOutputStream(baos), p, false, (byte) 0);
        try (DataInputStream dis = new DataInputStream(new ByteArrayInputStream(baos.toByteArray()))) {
            check(!dis.readBoolean(), "isFullData=false");
            check(dis.readInt() == p.playerId, "playerId");
            dis.readUTF(); dis.readUTF();
            dis.readInt(); dis.readInt(); dis.readInt();
            check(dis.readInt() == 7, "wire flyingPetRenderId phải = 7");
            check(dis.readInt() == 1, "wire ghostPetRenderId phải = 1");
            check(!dis.readBoolean(), "wire ghostHidden (aby.j) BẮT BUỘC là false");
            check(dis.readInt() == 1, "wire backEquipRenderId phải = 1");
            dis.readFloat(); dis.readFloat(); dis.readByte(); dis.readInt();
            dis.readLong(); dis.readLong(); dis.readLong(); dis.readLong();
            for (int k = 0; k < 3; k++) dis.readBoolean();
            for (int k = 0; k < 3; k++) dis.readByte();
            dis.readBoolean(); dis.readByte(); dis.readBoolean();
            int skCnt = dis.readByte() & 0xFF;
            for (int s = 0; s < skCnt; s++) { dis.readInt(); dis.readByte(); }
            dis.readInt(); dis.readByte(); dis.readInt(); dis.readInt();
            check(dis.readInt() == 2, "wire titleRenderId cuối gói phải = 2");
            check(dis.available() == 0, "Còn dư byte trên wire packet writePlayerDataDivery(false)");
        }

        // Kiểm tra cmd=49 & cmd=53 giữ null ở slot 8/11 nhưng mở đủ 9/10/12/13
        p.bodyItems[8] = PlayerAccount.createStandardEquipItem(458);
        p.bodyItems[11] = new PlayerAccount.ItemInst(201, 1);
        ByteArrayOutputStream b49 = new ByteArrayOutputStream();
        DataOutputStream d49 = new DataOutputStream(b49);
        d49.writeByte(p.bodyItems.length);
        for (int i = 0; i < p.bodyItems.length; i++) {
            PacketWriter.writeItem(d49, TitleWingEquipManager.isBodySlotExposed(i) ? p.bodyItems[i] : null);
        }
        try (DataInputStream in = new DataInputStream(new ByteArrayInputStream(b49.toByteArray()))) {
            check(in.readByte() == 14, "bodyItems.length phải = 14");
            for (int i = 0; i < 14; i++) {
                int tid = readItemIdAndSkip(in);
                if (i == 8 || i == 11) check(tid == -1, "Slot " + i + " phải bị ẩn (-1) trên wire");
                if (i == 9) check(tid == 464, "Slot 9 phải gửi #464");
                if (i == 10) check(tid == 267, "Slot 10 phải gửi #267");
                if (i == 12) check(tid == 385, "Slot 12 phải gửi #385");
                if (i == 13) check(tid == 412, "Slot 13 phải gửi #412");
            }
        }
        p.bodyItems[8] = null;
        p.bodyItems[11] = null;

        // Tháo cả 4 ô và xác nhận hoàn trả chỉ số gốc
        for (int s : TitleWingEquipManager.EXTRA_SLOTS) {
            BagEquipManager.handleInventoryAction(p, (byte) 1, s, 0);
            check(p.bodyItems[s] == null, "Tháo ô #" + s + " thất bại");
        }
        check(TitleWingEquipManager.getFlyingPetRenderId(p) == -1
            && TitleWingEquipManager.getBackEquipRenderId(p) == -1
            && TitleWingEquipManager.getTitleRenderId(p) == -1
            && TitleWingEquipManager.getGhostPetRenderId(p) == -1,
            "Sau khi tháo cả 4 ô phải trả renderId = -1");
        check(p.maxHp == baseHp && p.maxMp == baseMp && p.attack == baseAtk
            && p.pierceMeleePct == basePierceM && p.pierceKiPct == basePierceK
            && p.bonusGoldPct == baseGold && p.bonusExpPct == baseExp,
            "Tháo hết 4 ô mới phải trả nguyên chỉ số nền");
    }

    private static int readItemIdAndSkip(DataInputStream in) throws Exception {
        int id = in.readInt();
        if (id == -1) return -1;
        in.readInt(); in.readLong(); in.readBoolean();
        int oc = in.readByte() & 0xFF;
        for (int i = 0; i < oc; i++) {
            in.readInt(); in.readInt();
            if (in.readBoolean()) { in.readInt(); in.readInt(); }
        }
        int sc = in.readByte() & 0xFF;
        for (int i = 0; i < sc; i++) readItemIdAndSkip(in);
        int zc = in.readByte() & 0xFF;
        for (int i = 0; i < zc; i++) readItemIdAndSkip(in);
        in.readByte(); in.readByte(); in.readByte();
        return id;
    }

    private static void verifySatanShopPurchases() {
        List<PlayerAccount.ItemInst> shop = TitleWingEquipManager.buildShopItems();
        check(shop.size() == 11 && shop.stream().noneMatch(i -> i.templateId == 201),
            "Shop Pet & Danh hiệu phải có đúng 11 món và không chứa #201");
        for (PlayerAccount.ItemInst it : shop) check(!it.options.isEmpty(), "Shop item #" + it.templateId + " thiếu options");

        PlayerAccount buyer = new PlayerAccount();
        buyer.username = "__tw_shop__";
        buyer.initCharacter("ShopTW", 1);
        buyer.mapId = 6;
        buyer.gem = 10_000L;
        check(!ShopManager.isPurchasableInShop(buyer, 265), "Không được mua Pet/Danh hiệu ngoài map #28/#79");

        for (int map : new int[]{28, 79}) {
            buyer.mapId = map;
            ShopManager.openSatanShop(buyer);
            java.util.Arrays.fill(buyer.bagItems, null);
            buyer.gem = 10_000L;
            for (int id : TitleWingEquipManager.ALL_ITEM_IDS) {
                long before = buyer.gem;
                int price = TitleWingEquipManager.getGemPrice(id);
                ShopManager.handleShopBuy(buyer, 0, id, 5);
                check(before - buyer.gem == price && buyer.countItemInBag(id) == 1,
                    "Mua #" + id + " tại map #" + map + " sai giá Ngọc");
            }
            long before201 = buyer.gem;
            ShopManager.handleShopBuy(buyer, 0, 201, 1);
            check(buyer.gem == before201 && buyer.countItemInBag(201) == 0, "Phải chặn mua #201 ở Shop");
        }
    }

    private static void verifyClientStaticParity(Path root) throws Exception {
        Path cli = root.resolve("Client/patch_src");
        String aogSrc = Files.readString(cli.resolve("aog.java"), StandardCharsets.UTF_8);
        String amcSrc = Files.readString(cli.resolve("amc.java"), StandardCharsets.UTF_8);
        String abzSrc = Files.readString(cli.resolve("abz.java"), StandardCharsets.UTF_8);
        String bossSrc = Files.readString(cli.resolve("BossEngine.java"), StandardCharsets.UTF_8);
        String twMgrSrc = Files.readString(root.resolve("Server/src/tlr/server/TitleWingEquipManager.java"), StandardCharsets.UTF_8);

        check(aogSrc.contains("MASTER_12_SLOT_INDICES") && aogSrc.contains("9, 10, 12, 13")
            && aogSrc.contains("avb.d(this.e, true)")
            && aogSrc.contains("sp.setScrollingDisabled(true, false)") && aogSrc.contains("width(282.0f)"),
            "aog.java thiếu cấu trúc 12 ô ScrollPane 2x6 cuộn dọc");
        check(abzSrc.contains("this.j = 0;") && abzSrc.contains("this.i.b.length"),
            "abz.java thiếu reset this.j = 0 hoặc kiểm tra biên this.i.b.length");
        check(!twMgrSrc.contains("sendOrBroadcast(z, p, 107"),
            "TitleWingEquipManager.java không được gửi gói cmd=107 trùng");
        check(amcSrc.contains("tplId != 201") && amcSrc.contains("cat.c == 9")
            && amcSrc.contains("cat.c == 10") && amcSrc.contains("cat.c == 12") && amcSrc.contains("cat.c == 13"),
            "amc.java thiếu điều kiện mở 4 ô 9/10/12/13 và chặn #201");
        check(bossSrc.contains("SUB_TITLE_GHOST_SYNC = 93") && bossSrc.contains("pl.as.b(renderId)")
            && bossSrc.contains("pl.ai.a(renderId, false)"),
            "BossEngine.java thiếu sync live Danh hiệu/Hồn ma Gotenks");

        Path gameJar = root.resolve("Client/game.jar");
        if (Files.isRegularFile(gameJar)) {
            try (ZipFile zf = new ZipFile(gameJar.toFile())) {
                ZipEntry eAog = zf.getEntry("aog.class");
                ZipEntry eAmc = zf.getEntry("amc.class");
                ZipEntry eAbz = zf.getEntry("abz.class");
                ZipEntry eBoss = zf.getEntry("BossEngine.class");
                check(eAog != null && eAmc != null && eAbz != null && eBoss != null,
                    "Client/game.jar thiếu aog/amc/abz/BossEngine");
                String bossCp = new String(zf.getInputStream(eBoss).readAllBytes(), StandardCharsets.ISO_8859_1);
                check(bossCp.contains("handleCmd92"), "BossEngine.class thiếu handleCmd92");
            }
        }
    }
}
