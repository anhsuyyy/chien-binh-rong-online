package tlr.server;

import com.badlogic.gdx.utils.JsonReader;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;

/**
 * Kiểm thử hồi quy Mảng 3A — 3 Ô Trang bị mới (Pet bay #9, Đeo lưng #10, Danh hiệu #12; khóa Ô 8/11/13 #412).
 */
public final class TitleWingEquipSmokeTest {
    private static int checks = 0;

    private TitleWingEquipSmokeTest() {}

    private static void check(boolean cond, String msg) {
        if (!cond) throw new IllegalStateException("TITLE_WING_FAIL: " + msg);
        checks++;
    }

    private static int optVal(PlayerAccount.ItemInst it, int optId) {
        for (PlayerAccount.ItemOpt op : it.options) if (op.id == optId) return op.param;
        return 0;
    }

    public static int verifyAll(Path root) throws Exception {
        checks = 0;
        verifyFlagsSpecsAssetsAndBalance(root);
        verifyRandomBossRollsAndJsonPersistence();
        verifyBagNonStackAndLocks();
        verifyEquipUnequipStatsOpt18AndPackets();
        verifySatanShopPurchases();
        verifyClientStaticParity(root);
        return checks;
    }

    private static void verifyFlagsSpecsAssetsAndBalance(Path root) throws Exception {
        check(FeatureFlags.ENABLE_TITLES_WINGS && FeatureFlags.ACTIVE_EQUIP_SLOTS == 8 && !FeatureFlags.STRICT_4_EQUIP_SLOTS,
            "ENABLE_TITLES_WINGS phải bật với ACTIVE_EQUIP_SLOTS=8");

        Path srv = root.resolve("Server/src/tlr/server"), cli = root.resolve("Client/patch_src");
        check(Files.readAllLines(srv.resolve("TitleWingEquipManager.java"), StandardCharsets.UTF_8).size() <= 400, "TitleWingEquipManager <= 400");
        check(Files.readAllLines(srv.resolve("TitleWingEquipSmokeTest.java"), StandardCharsets.UTF_8).size() <= 400, "TitleWingEquipSmokeTest <= 400");
        check(Files.readAllLines(srv.resolve("PlayerAccount.java"), StandardCharsets.UTF_8).size() <= 1800, "PlayerAccount <= 1800");
        check(Files.readAllLines(cli.resolve("aog.java"), StandardCharsets.UTF_8).size() <= 400, "aog <= 400");
        check(Files.readAllLines(cli.resolve("abz.java"), StandardCharsets.UTF_8).size() <= 140, "abz <= 140");
        check(Files.readAllLines(cli.resolve("BossEngine.java"), StandardCharsets.UTF_8).size() <= 400, "BossEngine <= 400");

        for (int s : new int[]{9, 10, 12}) {
            check(TitleWingEquipManager.isSupportedSlot(s) && TitleWingEquipManager.isBodySlotExposed(s), "Slot #" + s + " phải mở");
        }
        for (int s : new int[]{-1, 11, 13, 14}) {
            check(!TitleWingEquipManager.isSupportedSlot(s) && !TitleWingEquipManager.isBodySlotExposed(s), "Slot #" + s + " phải giữ khóa");
        }
        check(!TitleWingEquipManager.isSupportedSlot(8) && TitleWingEquipManager.isBodySlotExposed(8) == FeatureFlags.ENABLE_COSTUME_SOUL, "Slot #8 phải khớp ENABLE_COSTUME_SOUL");
        check(TitleWingEquipManager.isAllowedType(36) && TitleWingEquipManager.isAllowedType(37)
            && TitleWingEquipManager.isAllowedType(46) && !TitleWingEquipManager.isAllowedType(48),
            "Chỉ cho phép type 36/37/46 và khóa type 48 (#412)");
        check(TitleWingEquipManager.isBlockedJunkItem(201) && !TitleWingEquipManager.isAllowedTemplateId(201)
            && !TitleWingEquipManager.isAllowedTemplateId(412), "Phải chặn #201 và tạm đóng #412");
        check(TitleWingEquipManager.ALL_ITEM_IDS.length == 10, "Phải có đúng 10 vật phẩm Mảng 3A");

        int[][] expected = {
            {265, 9, 36, 1, 180, 5, 0}, {271, 9, 36, 2, 180, 4, 0}, {305, 9, 36, 3, 220, 4, 0},
            {410, 9, 36, 4, 320, 4, 0}, {464, 9, 36, 7, 550, 5, 1}, {462, 9, 36, 5, 550, 4, 1},
            {463, 9, 36, 6, 550, 4, 1}, {267, 10, 37, 1, 400, 5, 0},
            {383, 12, 46, 1, 650, 5, 0}, {385, 12, 46, 2, 650, 5, 0}
        };
        for (int[] row : expected) {
            int id = row[0];
            DataMain.ItemTemplateDef tpl = DataMain.ITEMS.get(id);
            TitleWingEquipManager.EquipSpec sp = TitleWingEquipManager.getSpec(id);
            check(tpl != null && sp != null && tpl.type == row[2], "Thiếu/sai type #" + id);
            check(sp.slot == row[1] && sp.itemType == row[2] && sp.renderId == row[3]
                && sp.gemPrice == row[4] && sp.optRanges.length == row[5] && sp.isRandomRollSpec() == (row[6] == 1),
                "Sai spec #" + id);
            check(ItemTradePolicy.isNonTradable(id), "Item #" + id + " phải khóa giao dịch");
            PlayerAccount.ItemInst prev = new PlayerAccount.ItemInst(id, 1);
            TitleWingEquipManager.populatePreviewOptions(prev);
            check(prev.options.size() == row[5], "Preview #" + id + " thiếu options");
            for (int oi = 0; oi < prev.options.size(); oi++) {
                PlayerAccount.ItemOpt op = prev.options.get(oi);
                check(DataMain.ITEM_OPTIONS.containsKey(op.id)
                    && op.id != 117 && op.id != 118 && op.id != 120, "Option không hợp lệ: " + op.id);
                check(op.id == sp.optRanges[oi][0] && op.param == sp.optRanges[oi][2], "Preview phải hiển thị maxVal ở #" + id);
            }
        }
        check(ItemTradePolicy.isNonTradable(412), "#412 vẫn phải giữ khóa giao dịch");

        Path vp = root.resolve("Assets_Game/04_Vat_Pham");
        for (String rel : new String[]{
            "36_Pet_bay/265_Puar/436265.png", "36_Pet_bay/265_Puar/436804.png",
            "36_Pet_bay/271_Gregory/436271.png", "36_Pet_bay/271_Gregory/436808.png",
            "36_Pet_bay/305_Giru/436305.png", "36_Pet_bay/305_Giru/436812.png",
            "36_Pet_bay/410_Usher/436410.png", "36_Pet_bay/410_Usher/436816.png",
            "36_Pet_bay/462_Pet_bay_Friza/436462.png", "36_Pet_bay/462_Pet_bay_Friza/436821.png",
            "36_Pet_bay/463_Pet_Janempa/436463.png", "36_Pet_bay/463_Pet_Janempa/436826.png",
            "36_Pet_bay/464_Pet_Frost/436464.png", "36_Pet_bay/464_Pet_Frost/436831.png",
            "37_Deo_lung/267_Gay_nhu_y/437267.png", "37_Deo_lung/267_Gay_nhu_y/437808.png",
            "46_Danh_hieu/383_Thong_linh/446383.png", "46_Danh_hieu/383_Thong_linh/446804.png",
            "46_Danh_hieu/385_Dai_gia/446385.png", "46_Danh_hieu/385_Dai_gia/446808.png"
        }) {
            check(Files.isRegularFile(vp.resolve(rel)), "Thiếu asset PNG: " + rel);
        }
    }

    private static void verifyRandomBossRollsAndJsonPersistence() {
        for (int bossPetId : new int[]{464, 462, 463}) {
            TitleWingEquipManager.EquipSpec sp = TitleWingEquipManager.getSpec(bossPetId);
            List<Set<Integer>> seen = new ArrayList<>();
            for (int k = 0; k < sp.optRanges.length; k++) seen.add(new HashSet<>());
            for (int r = 0; r < 40; r++) {
                PlayerAccount.ItemInst rolled = PlayerAccount.createStandardEquipItem(bossPetId);
                check(rolled.options.size() == sp.optRanges.length, "Roll #" + bossPetId + " sai số option");
                for (int k = 0; k < sp.optRanges.length; k++) {
                    int[] rng = sp.optRanges[k];
                    PlayerAccount.ItemOpt op = rolled.options.get(k);
                    check(op.id == rng[0] && op.param >= rng[1] && op.param <= rng[2],
                        "Roll #" + bossPetId + " opt " + op.id + "=" + op.param + " ngoài [" + rng[1] + "," + rng[2] + "]");
                    seen.get(k).add(op.param);
                }
            }
            for (int k = 0; k < seen.size(); k++) {
                check(seen.get(k).size() > 1, "Roll 40 lần #" + bossPetId + " opt " + sp.optRanges[k][0] + " không biến thiên");
            }
        }

        // Lưu & đọc lại JSON phải giữ nguyên vĩnh viễn chỉ số đã roll (không bị roll lại!)
        PlayerAccount.ItemInst[] saved = new PlayerAccount.ItemInst[6];
        saved[0] = new PlayerAccount.ItemInst(464, 1);
        Collections.addAll(saved[0].options, new PlayerAccount.ItemOpt(42, 17), new PlayerAccount.ItemOpt(122, 7), new PlayerAccount.ItemOpt(88, 6));
        saved[1] = new PlayerAccount.ItemInst(462, 1);
        Collections.addAll(saved[1].options, new PlayerAccount.ItemOpt(43, 12), new PlayerAccount.ItemOpt(89, 11), new PlayerAccount.ItemOpt(18, 8));
        saved[2] = new PlayerAccount.ItemInst(463, 1);
        Collections.addAll(saved[2].options, new PlayerAccount.ItemOpt(41, 16), new PlayerAccount.ItemOpt(23, 18));
        saved[3] = new PlayerAccount.ItemInst(265, 1);
        saved[4] = new PlayerAccount.ItemInst(267, 1);
        saved[5] = new PlayerAccount.ItemInst(383, 1);

        PlayerAccount.ItemInst[] loaded = new PlayerAccount.ItemInst[6];
        PlayerAccount.readItemsJson(new JsonReader().parse(PlayerAccount.itemsToJson(saved)), loaded);
        check(optVal(loaded[0], 42) == 17 && optVal(loaded[0], 122) == 7 && optVal(loaded[0], 88) == 6, "Mất chỉ số roll #464 sau JSON");
        check(optVal(loaded[1], 43) == 12 && optVal(loaded[1], 89) == 11 && optVal(loaded[1], 18) == 8, "Mất chỉ số roll #462 sau JSON");
        check(optVal(loaded[2], 41) == 16 && optVal(loaded[2], 23) == 18, "Mất chỉ số roll #463 sau JSON");
        for (int i = 3; i < 6; i++) {
            check(loaded[i] != null && !loaded[i].options.isEmpty(), "readItemsJson phải tự chuẩn hóa item cũ #" + saved[i].templateId);
        }
    }

    private static void verifyBagNonStackAndLocks() {
        PlayerAccount p = new PlayerAccount();
        p.initCharacter("BagNonStack", 1);
        int s1 = p.addItemToBag(PlayerAccount.createStandardEquipItem(265));
        int s2 = p.addItemToBag(PlayerAccount.createStandardEquipItem(265));
        check(s1 >= 0 && s2 >= 0 && s1 != s2 && p.bagItems[s1].quantity == 1 && p.bagItems[s2].quantity == 1,
            "Pet bay/Danh hiệu không được stack");
        for (int id : TitleWingEquipManager.ALL_ITEM_IDS) check(!PlayerTradeExecutor.isStackableItem(id), "Cấm stack #" + id);
        check(!PlayerTradeExecutor.isStackableItem(201) && !PlayerTradeExecutor.isStackableItem(412), "Cấm stack #201/#412");
        Arrays.fill(p.bagItems, PlayerAccount.createStandardEquipItem(1));
        p.bagItems[0] = PlayerAccount.createStandardEquipItem(265);
        check(!MailboxManager.canFitAllInBag(p, List.of(PlayerAccount.createStandardEquipItem(265))), "Túi 40/40 không thể nhận thêm #265");
    }

    private static void verifyEquipUnequipStatsOpt18AndPackets() throws Exception {
        PlayerAccount p = new PlayerAccount();
        p.playerId = 77701;
        p.username = "__tw_smoke_player__";
        p.initCharacter("SmokeTW", 1);
        p.level = 10;
        p.bodyItems[0] = PlayerAccount.createStandardEquipItem(1);
        p.recalcStats(true);

        long baseHp = p.maxHp, baseMp = p.maxMp, baseAtk = p.attack, baseCritDmg = p.critDmgPct;
        int baseExp = p.bonusExpPct, baseGold = p.bonusGoldPct, baseDodge = p.dodgePct, baseReflect = p.reflectPct;
        int baseRegKi = p.regen30sKiPct, baseLeechHp = p.leechHpPct, baseLeechKi = p.leechKiPct;

        // Chặn #201, Ô 8 (#458), Ô 11 và Ô 13 (#412)
        p.bagItems[0] = new PlayerAccount.ItemInst(201, 1);
        BagEquipManager.handleInventoryAction(p, (byte) 0, 0, 0);
        check(p.bodyItems[10] == null && p.bagItems[0] != null, "Phải chặn #201");

        p.bagItems[1] = PlayerAccount.createStandardEquipItem(458);
        BagEquipManager.handleInventoryAction(p, (byte) 0, 1, 0);
        check(p.bodyItems[8] == null && p.bagItems[1] != null, "Ô 8 phải giữ khóa");

        p.bagItems[2] = new PlayerAccount.ItemInst(412, 1);
        BagEquipManager.handleInventoryAction(p, (byte) 0, 2, 0);
        check(p.bodyItems[13] == null && p.bagItems[2] != null && p.bagItems[2].templateId == 412, "Ô 13 (#412) phải giữ khóa");

        for (DataMain.ItemTemplateDef it : DataMain.ITEMS.values()) {
            DataMain.ItemCategoryDef cat = DataMain.ITEM_CATEGORIES.get(it.type);
            if (cat != null && cat.bodyPart == 11) {
                p.bagItems[3] = new PlayerAccount.ItemInst(it.id, 1);
                BagEquipManager.handleInventoryAction(p, (byte) 0, 3, 0);
                check(p.bodyItems[11] == null, "Ô 11 phải giữ khóa");
                break;
            }
        }
        Arrays.fill(p.bagItems, null);

        // Test 7 Pet bay + opt 18 (% STCM) trên #462 Friza
        int[][] petChecks = {{265, 1}, {271, 2}, {305, 3}, {410, 4}, {462, 5}, {463, 6}, {464, 7}};
        for (int[] pc : petChecks) {
            int sb = p.addItemToBag(PlayerAccount.createStandardEquipItem(pc[0]));
            BagEquipManager.handleInventoryAction(p, (byte) 0, sb, 0);
            PlayerAccount.ItemInst eq = p.bodyItems[9];
            check(eq != null && eq.templateId == pc[0] && TitleWingEquipManager.getFlyingPetRenderId(p) == pc[1], "Sai renderId #" + pc[0]);
            if (pc[0] == 265) check(p.bonusExpPct == baseExp + 10 && p.bonusGoldPct == baseGold + 10 && p.leechHpPct == baseLeechHp + 5 && p.leechKiPct == baseLeechKi + 5, "Sai Puar");
            if (pc[0] == 271) check(p.maxMp > baseMp && p.regen30sKiPct == baseRegKi + 5, "Sai Gregory");
            if (pc[0] == 305) check(p.maxHp > baseHp && p.reflectPct == baseReflect + 10, "Sai Giru");
            if (pc[0] == 410) check(p.attack > baseAtk && p.leechHpPct == baseLeechHp + 5 && p.leechKiPct == baseLeechKi + 5, "Sai Usher");
            if (pc[0] == 462) {
                int stcm = optVal(eq, 18), leech = optVal(eq, 89);
                check(stcm >= 5 && stcm <= 10 && p.critDmgPct == baseCritDmg + stcm * 10L
                    && p.attack > baseAtk && p.leechHpPct == baseLeechHp + leech && p.leechKiPct == baseLeechKi + leech,
                    "Sai Friza / opt 18 (% STCM): critDmgPct=" + p.critDmgPct + ", stcm=" + stcm);
            }
            if (pc[0] == 463) check(p.maxHp > baseHp && p.reflectPct == baseReflect + optVal(eq, 23), "Sai Janempa");
            if (pc[0] == 464) check(p.maxMp > baseMp && p.regen30sKiPct == baseRegKi + optVal(eq, 122) && p.dodgePct == baseDodge + optVal(eq, 88), "Sai Frost");
            BagEquipManager.handleInventoryAction(p, (byte) 1, 9, 0);
            Arrays.fill(p.bagItems, null);
        }

        // Mặc đồng thời 3 ô mới: #464 Frost + #267 Gậy như ý (+10% HP/KI, +7% SĐ) + #383 Thống lĩnh (+16% HP/KI, +10% SĐ)
        for (int id : new int[]{464, 267, 383}) {
            BagEquipManager.handleInventoryAction(p, (byte) 0, p.addItemToBag(PlayerAccount.createStandardEquipItem(id)), 0);
        }
        int frostKi = optVal(p.bodyItems[9], 42), frostFlatKi = optVal(p.bodyItems[9], 12);
        check(TitleWingEquipManager.getFlyingPetRenderId(p) == 7 && TitleWingEquipManager.getBackEquipRenderId(p) == 1
            && TitleWingEquipManager.getTitleRenderId(p) == 1 && TitleWingEquipManager.getGhostPetRenderId(p) == -1,
            "Sai renderId 3 ô mới (ghost phải = -1)");
        check(p.maxHp == Math.round(p.nroHpg * 1.26)
            && p.maxMp == Math.round((p.nroMpg + frostFlatKi) * (1.0 + (26 + frostKi) / 100.0))
            && p.attack == Math.round((p.nroDameg + 2_000L) * 1.18)
            && p.pierceMeleePct == 8 && p.critDmgPct == baseCritDmg + 60L,
            "Sai tổng hợp #464 + #267 + #383");

        // Kiểm tra #385 Đại gia (+20% TNSM & Vàng, +10% Hút HP & KI)
        BagEquipManager.handleInventoryAction(p, (byte) 0, p.addItemToBag(PlayerAccount.createStandardEquipItem(385)), 0);
        check(TitleWingEquipManager.getTitleRenderId(p) == 2 && p.bonusGoldPct == baseGold + 20
            && p.bonusExpPct == baseExp + 20 && p.leechHpPct == baseLeechHp + 10 && p.leechKiPct == baseLeechKi + 10,
            "Sai #385 Đại gia");

        // Kiểm tra wire packet writePlayerDataDivery gửi ghostPetRenderId = -1, ghostHidden = false
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        PacketWriter.writePlayerDataDivery(new DataOutputStream(baos), p, false, (byte) 0);
        try (DataInputStream dis = new DataInputStream(new ByteArrayInputStream(baos.toByteArray()))) {
            check(!dis.readBoolean() && dis.readInt() == p.playerId, "header writePlayerDataDivery");
            dis.readUTF(); dis.readUTF(); dis.readInt(); dis.readInt(); dis.readInt();
            check(dis.readInt() == 7, "wire flyingPetRenderId=7");
            check(dis.readInt() == -1, "wire ghostPetRenderId phải = -1");
            check(!dis.readBoolean(), "wire ghostHidden=false");
            check(dis.readInt() == 1, "wire backEquipRenderId=1");
            dis.readFloat(); dis.readFloat(); dis.readByte(); dis.readInt();
            dis.readLong(); dis.readLong(); dis.readLong(); dis.readLong();
            for (int k = 0; k < 3; k++) dis.readBoolean();
            for (int k = 0; k < 3; k++) dis.readByte();
            dis.readBoolean(); dis.readByte(); dis.readBoolean();
            int skCnt = dis.readByte() & 0xFF;
            for (int s = 0; s < skCnt; s++) { dis.readInt(); dis.readByte(); }
            dis.readInt(); dis.readByte(); dis.readInt(); dis.readInt();
            check(dis.readInt() == 2 && dis.available() == 0, "wire titleRenderId=2 & available=0");
        }

        // Kiểm tra cmd=49/53 giữ null ở slot 11/13 (và slot 8 nếu tắt ENABLE_COSTUME_SOUL), mở 9/10/12 (+ slot 8 #176 khi bật)
        p.bodyItems[8] = PlayerAccount.createStandardEquipItem(FeatureFlags.ENABLE_COSTUME_SOUL ? 176 : 458);
        p.bodyItems[11] = new PlayerAccount.ItemInst(201, 1);
        p.bodyItems[13] = new PlayerAccount.ItemInst(412, 1);
        p.recalcStats(false);
        check(TitleWingEquipManager.getGhostPetRenderId(p) == -1, "Slot 13 có sẵn cũng phải trả ghostPetRenderId = -1");
        ByteArrayOutputStream b49 = new ByteArrayOutputStream();
        DataOutputStream d49 = new DataOutputStream(b49);
        d49.writeByte(p.bodyItems.length);
        for (int i = 0; i < p.bodyItems.length; i++) {
            PacketWriter.writeItem(d49, TitleWingEquipManager.isBodySlotExposed(i) ? p.bodyItems[i] : null);
        }
        try (DataInputStream in = new DataInputStream(new ByteArrayInputStream(b49.toByteArray()))) {
            check(in.readByte() == 14, "bodyItems.length=14");
            for (int i = 0; i < 14; i++) {
                int tid = readItemIdAndSkip(in);
                if (i == 8) check(tid == (FeatureFlags.ENABLE_COSTUME_SOUL ? 176 : -1), "Slot 8 sai trạng thái ẩn/hiện");
                if (i == 11 || i == 13) check(tid == -1, "Slot " + i + " phải ẩn (-1)");
                if (i == 9) check(tid == 464, "Slot 9=#464");
                if (i == 10) check(tid == 267, "Slot 10=#267");
                if (i == 12) check(tid == 385, "Slot 12=#385");
            }
        }
        p.bodyItems[8] = null; p.bodyItems[11] = null; p.bodyItems[13] = null;

        for (int s : TitleWingEquipManager.EXTRA_SLOTS) {
            BagEquipManager.handleInventoryAction(p, (byte) 1, s, 0);
            check(p.bodyItems[s] == null, "Tháo ô #" + s + " thất bại");
        }
        check(TitleWingEquipManager.getFlyingPetRenderId(p) == -1 && TitleWingEquipManager.getBackEquipRenderId(p) == -1
            && TitleWingEquipManager.getTitleRenderId(p) == -1 && TitleWingEquipManager.getGhostPetRenderId(p) == -1
            && p.maxHp == baseHp && p.maxMp == baseMp && p.attack == baseAtk && p.critDmgPct == baseCritDmg
            && p.bonusGoldPct == baseGold && p.bonusExpPct == baseExp, "Tháo hết 3 ô phải trả nguyên chỉ số nền");
    }

    private static int readItemIdAndSkip(DataInputStream in) throws Exception {
        int id = in.readInt();
        if (id == -1) return -1;
        in.readInt(); in.readLong(); in.readBoolean();
        int oc = in.readByte() & 0xFF;
        for (int i = 0; i < oc; i++) { in.readInt(); in.readInt(); if (in.readBoolean()) { in.readInt(); in.readInt(); } }
        int sc = in.readByte() & 0xFF; for (int i = 0; i < sc; i++) readItemIdAndSkip(in);
        int zc = in.readByte() & 0xFF; for (int i = 0; i < zc; i++) readItemIdAndSkip(in);
        in.readByte(); in.readByte(); in.readByte();
        return id;
    }

    private static void verifySatanShopPurchases() {
        List<PlayerAccount.ItemInst> shop = TitleWingEquipManager.buildShopItems();
        check(TitleWingEquipManager.SHOP_ITEM_IDS.length == 8 && shop.size() == 8
            && shop.stream().noneMatch(i -> i.templateId == 201 || i.templateId == 412 || i.templateId == 383 || i.templateId == 385),
            "Shop Pet & Đeo lưng phải có đúng 8 món (không #201/#412/#383/#385)");
        for (PlayerAccount.ItemInst it : shop) {
            check(!it.options.isEmpty(), "Shop item #" + it.templateId + " thiếu options");
            if (it.templateId == 462) check(optVal(it, 43) == 15 && optVal(it, 89) == 15 && optVal(it, 18) == 10 && optVal(it, 13) == 1200, "Preview #462 phải maxVal");
            if (it.templateId == 463) check(optVal(it, 41) == 20 && optVal(it, 23) == 20 && optVal(it, 11) == 16000 && optVal(it, 15) == 450, "Preview #463 phải maxVal");
            if (it.templateId == 464) check(optVal(it, 42) == 20 && optVal(it, 122) == 10 && optVal(it, 88) == 10 && optVal(it, 12) == 16000 && optVal(it, 130) == 10, "Preview #464 phải maxVal");
        }

        PlayerAccount buyer = new PlayerAccount();
        buyer.username = "__tw_shop__";
        buyer.initCharacter("ShopTW", 1);
        buyer.mapId = 6;
        buyer.gem = 10_000L;
        check(!ShopManager.isPurchasableInShop(buyer, 265) && !ShopManager.isPurchasableInShop(buyer, 412)
            && !ShopManager.isPurchasableInShop(buyer, 383) && !ShopManager.isPurchasableInShop(buyer, 385),
            "Chặn mua ngoài #28/#79, #412 và danh hiệu BXH #383/#385");

        for (int map : new int[]{28, 79}) {
            buyer.mapId = map;
            ShopManager.openSatanShop(buyer);
            Arrays.fill(buyer.bagItems, null);
            buyer.gem = 10_000L;
            check(!ShopManager.isPurchasableInShop(buyer, 412)
                && !ShopManager.isPurchasableInShop(buyer, 383) && !ShopManager.isPurchasableInShop(buyer, 385),
                "Chặn #412/#383/#385 tại map #" + map);
            for (int id : TitleWingEquipManager.SHOP_ITEM_IDS) {
                long before = buyer.gem;
                ShopManager.handleShopBuy(buyer, 0, id, 5);
                check(before - buyer.gem == TitleWingEquipManager.getGemPrice(id) && buyer.countItemInBag(id) == 1,
                    "Mua #" + id + " tại map #" + map + " sai giá Ngọc");
            }
            long beforeBlocked = buyer.gem;
            ShopManager.handleShopBuy(buyer, 0, 201, 1);
            ShopManager.handleShopBuy(buyer, 0, 412, 1);
            ShopManager.handleShopBuy(buyer, 0, 383, 1);
            ShopManager.handleShopBuy(buyer, 0, 385, 1);
            check(buyer.gem == beforeBlocked && buyer.countItemInBag(201) == 0 && buyer.countItemInBag(412) == 0
                && buyer.countItemInBag(383) == 0 && buyer.countItemInBag(385) == 0,
                "Phải chặn mua #201/#412/#383/#385");
        }
    }

    private static void verifyClientStaticParity(Path root) throws Exception {
        Path cli = root.resolve("Client/patch_src");
        String aogSrc = Files.readString(cli.resolve("aog.java"), StandardCharsets.UTF_8);
        String amcSrc = Files.readString(cli.resolve("amc.java"), StandardCharsets.UTF_8);
        String abzSrc = Files.readString(cli.resolve("abz.java"), StandardCharsets.UTF_8);
        String bossSrc = Files.readString(cli.resolve("BossEngine.java"), StandardCharsets.UTF_8);
        String twMgrSrc = Files.readString(root.resolve("Server/src/tlr/server/TitleWingEquipManager.java"), StandardCharsets.UTF_8);

        check(aogSrc.contains("MASTER_12_SLOT_INDICES") && aogSrc.contains("8, 9, 10, 12")
            && !aogSrc.contains("9, 10, 12, 13") && aogSrc.contains("avb.d(this.e, true)")
            && aogSrc.contains("sp.setScrollingDisabled(true, false)") && aogSrc.contains("width(282.0f)"),
            "aog.java phải dùng 12 ô ScrollPane 2x6 (mở ô 8, bỏ ô 13)");
        check(abzSrc.contains("this.j = 0;") && abzSrc.contains("this.i.b.length"), "abz.java thiếu guard frame");
        check(!twMgrSrc.contains("sendOrBroadcast(z, p, 107"), "TitleWingEquipManager không gửi trùng cmd=107");
        check(amcSrc.contains("tplId != 201") && amcSrc.contains("cat.c == 9") && amcSrc.contains("cat.c == 10")
            && amcSrc.contains("cat.c == 12") && !amcSrc.contains("cat.c == 13"),
            "amc.java chỉ mở 3 ô 9/10/12 và chặn #201/#13");
        check(bossSrc.contains("SUB_TITLE_GHOST_SYNC = 93") && bossSrc.contains("pl.as.b(renderId)")
            && bossSrc.contains("pl.ai.a(renderId, false)"), "BossEngine thiếu sync live");
        String shopSrc = Files.readString(root.resolve("Server/src/tlr/server/ShopManager.java"), StandardCharsets.UTF_8);
        check(shopSrc.contains("\"Pet & Đeo lưng\"") && !shopSrc.contains("\"Pet & Danh hiệu\""), "ShopManager phải đổi tab sang Pet & Đeo lưng");

        Path gameJar = root.resolve("Client/game.jar");
        if (Files.isRegularFile(gameJar)) {
            try (ZipFile zf = new ZipFile(gameJar.toFile())) {
                ZipEntry eBoss = zf.getEntry("BossEngine.class");
                check(zf.getEntry("aog.class") != null && zf.getEntry("amc.class") != null
                    && zf.getEntry("abz.class") != null && eBoss != null, "Client/game.jar thiếu class");
                check(new String(zf.getInputStream(eBoss).readAllBytes(), StandardCharsets.ISO_8859_1).contains("handleCmd92"),
                    "BossEngine.class thiếu handleCmd92");
            }
        }
    }
}
