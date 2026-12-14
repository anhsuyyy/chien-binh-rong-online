package tlr.server;

import com.esotericsoftware.kryonet.Connection;
import java.io.*;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;

/**
 * Smoke test khóa hồi quy toàn diện Cụm 2: Bộ Trang Bị Đệ Tử 6 Loài, Nâng Bậc 6 Tầng (#8),
 * Kích hoạt lại 5 Đá Đệ Tử (#365/#366/#368/#370/#371), Shop 3 Hành Tinh & Phân Tầng Rơi Đồ (<= 400 dòng).
 */
public final class PetGearTierSmokeTest {
    private static int checks = 0;

    private PetGearTierSmokeTest() {}

    private static final class RecConn extends Connection {
        final List<byte[]> pkts = new ArrayList<>();
        private Method mCmd, mData;
        @Override public boolean isConnected() { return true; }
        @Override public int sendTCP(Object obj) {
            try {
                if (mCmd == null) { Class<?> b = Class.forName("NetBridge"); mCmd = b.getMethod("getCmd", Object.class); mData = b.getMethod("getData", Object.class); }
                int c = ((Byte) mCmd.invoke(null, obj)) & 0xFF;
                byte[] d = (byte[]) mData.invoke(null, obj), p = new byte[1 + (d != null ? d.length : 0)];
                p[0] = (byte) c; if (d != null) System.arraycopy(d, 0, p, 1, d.length);
                pkts.add(p);
            } catch (Exception e) { throw new RuntimeException(e); }
            return 1;
        }
        boolean hasCmd(int c) { for (byte[] p : pkts) if ((p[0] & 0xFF) == c) return true; return false; }
        boolean hasCmd54Text(String sub) {
            for (byte[] p : pkts) if ((p[0] & 0xFF) == 54 && new String(p, 1, p.length - 1, StandardCharsets.UTF_8).contains(sub)) return true;
            return false;
        }
    }

    private static void check(boolean cond, String msg) {
        if (!cond) throw new IllegalStateException("PET_GEAR_TIER_SMOKE_FAIL: " + msg);
        checks++;
    }

    private static PlayerAccount mkMaster(int pid, int cls, int mapId) {
        PlayerAccount p = new PlayerAccount();
        p.username = "__smoke_pg_" + pid + "__";
        p.initCharacter("PetGear" + pid, cls);
        p.playerId = pid; p.mapId = mapId; p.zoneId = 0; p.level = 80; p.hasCharacter = true;
        p.recalcStats(true);
        return p;
    }

    public static int runAll(Path root) throws Exception {
        checks = 0;
        verifyVersionItemAndMetadata();
        verifySpeciesMappingEquipLocksAndMigration();
        verifySixTierStatsQualityPreservationAndForgeCompound();
        verifyGuruNpcMenuAndDeterministicUpgrade();
        verifyPlanetShopsTradePolicyAndDrops();
        verifyLineLimits(root);
        verifyClientUiContracts(root);
        return checks;
    }

    private static void verifyVersionItemAndMetadata() {
        check(DataMain.itemVersion >= 174, "version_item phải >= v174 (got v" + DataMain.itemVersion + ")");
        check("Bậc trang bị Đệ tử: #/5".equals(DataMain.ITEM_OPTIONS.get(ForgeConfig.OPT_PET_GEAR_TIER))
            && "Yêu cầu Đệ tử: Lv.#".equals(DataMain.ITEM_OPTIONS.get(ForgeConfig.OPT_PET_GEAR_REQ_LV))
            && "Hệ số phẩm chất gốc: #%".equals(DataMain.ITEM_OPTIONS.get(ForgeConfig.OPT_QUALITY_PCT)), "Thiếu opt 125/126/127");
        for (int id : PetGearTierManager.ALL_PET_GEAR_IDS) {
            DataMain.ItemTemplateDef tpl = DataMain.ITEMS.get(id);
            check(tpl != null && tpl.levelReq == 1 && PetGearTierManager.isPetDedicatedEquip(id), "Đồ Đệ tử #" + id + " phải có levelReq=1");
        }
        for (int sid : PetGearTierManager.STONE_IDS) {
            DataMain.ItemTemplateDef st = DataMain.ITEMS.get(sid);
            check(st != null && !st.desc.contains("ngừng sử dụng") && st.desc.contains("Quốc Vương Namek"), "Đá #" + sid + " thiếu mô tả nâng bậc mới");
        }
        for (int oldId : new int[]{364, 367, 369}) {
            check(DataMain.ITEMS.get(oldId).desc.contains("ngừng sử dụng") && ForgeConfig.isDeprecatedJunkForgeItem(oldId), "Đá cũ #" + oldId + " phải ngừng sử dụng");
        }
    }

    private static void verifySpeciesMappingEquipLocksAndMigration() {
        int[][] speciesExpect = {{4,0,6,339},{3,0,7,343},{1,0,8,347},{1,1,9,351},{4,1,10,356},{3,1,11,360}};
        for (int[] sp : speciesExpect) {
            PlayerAccount p = mkMaster(9800 + sp[2], 1, 8);
            PetManager.grantOrReplaceDisciple(p, sp[1] == 1, false);
            p.pet.classId = (byte) sp[0];
            check(PetGearTierManager.requiredGearClassId(p.pet) == sp[2], "Sai gearClassId cho pet " + sp[0] + "/" + sp[1]);
            p.bagItems[0] = PetGearTierManager.createShopPetEquip(sp[3]);
            PetManager.handleEquipPetItem(p, 0);
            check(p.pet.bodyItems[0] != null && p.pet.bodyItems[0].templateId == sp[3], "Đệ Lv.1 phải mặc đồ Lv.1 Bậc 0 #" + sp[3]);
        }
        PlayerAccount p = mkMaster(9820, 4, 8);
        PetManager.grantOrReplaceDisciple(p, false, false); p.pet.classId = 4; p.pet.level = 9;
        p.bagItems[0] = PlayerAccount.createStandardEquipItem(61); PetManager.handleEquipPetItem(p, 0);
        check(p.pet.bodyItems[0] == null && p.bagItems[0].templateId == 61, "Đệ phải từ chối đồ Nhân vật");
        p.bagItems[1] = PetGearTierManager.createShopPetEquip(343); PetManager.handleEquipPetItem(p, 1);
        check(p.pet.bodyItems[0] == null && p.bagItems[1].templateId == 343, "Uub phải từ chối đồ Kagyu");

        PlayerAccount.ItemInst tier1 = PetGearTierManager.createShopPetEquip(339);
        PetGearTierManager.setOptAllowZero(tier1, ForgeConfig.OPT_PET_GEAR_TIER, 1);
        PetGearTierManager.setOptAllowZero(tier1, ForgeConfig.OPT_PET_GEAR_REQ_LV, 10);
        p.bagItems[2] = tier1; PetManager.handleEquipPetItem(p, 2);
        check(p.pet.bodyItems[0] == null, "Uub Lv.9 phải bị chặn mặc đồ Bậc 1 (Lv.10)");
        p.pet.level = 10; PetManager.handleEquipPetItem(p, 2);
        check(p.pet.bodyItems[0] == tier1, "Uub Lv.10 phải mặc được đồ Bậc 1 (Lv.10)");

        p.bagItems[3] = PetGearTierManager.createShopPetEquip(339);
        BagEquipManager.handleInventoryAction(p, (byte) 0, 3, 0);
        check(p.bodyItems[0] == null && p.bagItems[3] != null && p.bagItems[3].templateId == 339, "Nhân vật không được phép mặc đồ Đệ tử #339");

        Arrays.fill(p.bagItems, null); Arrays.fill(p.boxItems, null);
        p.pet.bodyItems[0] = PlayerAccount.createStandardEquipItem(1);
        p.pet.bodyItems[1] = PetGearTierManager.createShopPetEquip(344);
        check(PetGearTierManager.migrateLegacyGearOnLoad(p) && p.pet.bodyItems[0] == null && p.pet.bodyItems[1] == null
            && p.countItemInBag(1) == 1 && p.countItemInBag(344) == 1, "Đồ cũ phải migrate nguyên vẹn về bagItems");
        for (int i = 0; i < p.bagItems.length; i++) p.bagItems[i] = new PlayerAccount.ItemInst(193, 1);
        p.pet.bodyItems[2] = PlayerAccount.createStandardEquipItem(3);
        check(PetGearTierManager.migrateLegacyGearOnLoad(p) && p.pet.bodyItems[2] == null
            && p.boxItems[0] != null && p.boxItems[0].templateId == 3, "Khi túi đầy phải trả về boxItems, cấm xóa mất!");
    }

    private static void verifySixTierStatsQualityPreservationAndForgeCompound() {
        int[][] expected = {{30,1000,100,45,800,100}, {90,4000,300,160,3200,300}, {200,10000,700,420,8000,700},
            {380,20000,1400,900,16000,1400}, {515,27500,1950,1300,22000,1950}, {650,35000,2500,1700,28000,2500}};
        for (int t = 0; t <= 5; t++) {
            List<PlayerAccount.ItemOpt> ao = PetGearTierManager.computeTierBaseOpts(1, t, 100), qn = PetGearTierManager.computeTierBaseOpts(2, t, 100);
            List<PlayerAccount.ItemOpt> gn = PetGearTierManager.computeTierBaseOpts(3, t, 100), gy = PetGearTierManager.computeTierBaseOpts(4, t, 100);
            check(ao.get(0).param == expected[t][0] && qn.get(0).param == expected[t][1] && qn.get(1).param == expected[t][2]
                && gn.get(0).param == expected[t][3] && gy.get(0).param == expected[t][4] && gy.get(1).param == expected[t][5], "Sai bảng chỉ số 6 bậc ở tier=" + t);
        }
        for (int qTier = 0; qTier <= 2; qTier++) {
            int lo = qTier == 0 ? 95 : (qTier == 1 ? 106 : 116), hi = qTier == 0 ? 105 : (qTier == 1 ? 115 : 130);
            for (int r = 0; r < 10; r++) {
                PlayerAccount.ItemInst d = PlayerAccount.createDroppedEquipItem(341, qTier);
                int qPct = PetGearTierManager.getRawOptParam(d, ForgeConfig.OPT_QUALITY_PCT, -1);
                check(qPct >= lo && qPct <= hi && PetGearTierManager.getTier(d) == 0 && PetGearTierManager.getEffectiveReqLevel(d) == 1, "Sai drop qualityPct=" + qPct);
            }
        }
        PlayerAccount p = mkMaster(9830, 4, 4);
        PlayerAccount.ItemInst redGlove = PlayerAccount.createDroppedEquipItem(341, 2);
        int qPct = PetGearTierManager.getRawOptParam(redGlove, ForgeConfig.OPT_QUALITY_PCT, 0);
        ForgeSystem.setOptParam(redGlove, ForgeConfig.OPT_UPGRADE_LEVEL, 5);
        ForgeSystem.setOptParam(redGlove, ForgeConfig.OPT_STAR_SLOTS, 3);
        redGlove.socketSouls.add(new PlayerAccount.ItemInst(ForgeConfig.SOUL_EXP, 1));
        redGlove.socketSouls.add(new PlayerAccount.ItemInst(ForgeConfig.DRAGON_BALL_7, 1));
        redGlove.socketStones.add(new PlayerAccount.ItemInst(131, 1));
        ForgeSystem.repairLegacyForgedOptions(redGlove);
        p.bagItems[0] = redGlove;
        for (int sid : PetGearTierManager.STONE_IDS) p.addItemToBag(new PlayerAccount.ItemInst(sid, 1));
        p.gold = 10_000_000L;
        for (int t = 0; t < 5; t++) check(PetGearTierManager.executeUpgrade(p, 0, 0), "Nâng bậc " + t + "->" + (t + 1) + " roll=0 phải thành công");
        check(PetGearTierManager.getTier(redGlove) == 5 && PetGearTierManager.getEffectiveReqLevel(redGlove) == 50, "Phải đạt Bậc 5 Lv.50");
        check(ForgeSystem.getOptParam(redGlove, ForgeConfig.OPT_QUALITY) == 2 && PetGearTierManager.getRawOptParam(redGlove, ForgeConfig.OPT_QUALITY_PCT, 0) == qPct
            && ForgeSystem.getUpgradeLevel(redGlove) == 5 && ForgeSystem.getSoulStarCount(redGlove) == 3
            && redGlove.socketSouls.size() == 2 && redGlove.socketStones.size() == 1, "Nâng bậc phải bảo toàn phẩm chất Đỏ, +5, 3 sao, Linh hồn & Đá!");
        int expectedDisplayedAtk = ForgeConfig.calcCompoundUpgradedStat((int) Math.round(1700 * qPct / 100.0), 5) + 60;
        check(ForgeSystem.getOptParam(redGlove, 13) == expectedDisplayedAtk, "Sai SĐ Bậc 5 Đỏ +5 + Đá #131: " + ForgeSystem.getOptParam(redGlove, 13));

        // P1-1: Phạt -10% khi đập xịt giảm cả OPT_QUALITY_PCT (130->117) và giữ <95% qua các bậc nâng
        PlayerAccount.ItemInst p1Eq = PlayerAccount.createDroppedEquipItem(341, 2);
        PetGearTierManager.initDroppedTierOptions(p1Eq, 130);
        p1Eq.baseOpts.clear(); p1Eq.baseOpts.addAll(PetGearTierManager.computeTierBaseOpts(3, 0, 130));
        ForgeSystem.repairLegacyForgedOptions(p1Eq);
        ForgeConfig.applyFailBasePenalty10Pct(p1Eq);
        check(PetGearTierManager.getRawOptParam(p1Eq, ForgeConfig.OPT_QUALITY_PCT, 0) == 117, "P1-1: phạt 130% phải còn 117%");
        p.bagItems[0] = p1Eq; p.bagItems[1] = new PlayerAccount.ItemInst(365, 1); p.bagItems[2] = new PlayerAccount.ItemInst(366, 1); p.gold = 5_000_000L;
        check(PetGearTierManager.executeUpgrade(p, 0, 0) && PetGearTierManager.getRawOptParam(p1Eq, ForgeConfig.OPT_QUALITY_PCT, 0) == 117
            && ForgeSystem.getOptParam(p1Eq, 13) == Math.round(160 * 1.17), "P1-1: nâng 0->1 phải giữ 117%");
        ForgeConfig.applyFailBasePenalty10Pct(p1Eq); ForgeConfig.applyFailBasePenalty10Pct(p1Eq); ForgeConfig.applyFailBasePenalty10Pct(p1Eq);
        check(PetGearTierManager.getRawOptParam(p1Eq, ForgeConfig.OPT_QUALITY_PCT, 0) == 86
            && PetGearTierManager.executeUpgrade(p, 0, 0) && ForgeSystem.getOptParam(p1Eq, 13) == Math.round(420 * 0.86),
            "P1-1: phạt xuống 86% (<95%) phải giữ nguyên khi nâng 1->2");
    }

    private static void verifyGuruNpcMenuAndDeterministicUpgrade() throws Exception {
        PlayerAccount p = mkMaster(9840, 1, 4);
        RecConn rc = new RecConn(); p.conn = rc;
        NpcDialogueManager.handleNpcTalk(p, 8);
        check(Arrays.asList(p.lastNpcMenuOpts).contains("Nâng bậc đồ Đệ tử"), "Menu #8 thiếu Nâng bậc đồ Đệ tử");
        PetGearTierManager.tryHandleGuruMenuSelect(p, "Nâng bậc đồ Đệ tử");
        check(p.lastNpcMenuOpts.length == 1 && "Đóng".equals(p.lastNpcMenuOpts[0]), "Túi trống phải hướng dẫn mua/săn đồ Đệ tử");

        p.bagItems[0] = PetGearTierManager.createShopPetEquip(339); p.bagItems[1] = new PlayerAccount.ItemInst(365, 2); p.gold = 200_000L;
        PetGearTierManager.tryHandleGuruMenuSelect(p, "Nâng bậc đồ Đệ tử");
        check(p.lastNpcMenuOpts.length >= 2 && p.lastNpcMenuOpts[0].startsWith("[Ô 1]"), "Phải liệt kê món ở Ô 1");
        PetGearTierManager.tryHandleGuruMenuSelect(p, p.lastNpcMenuOpts[0]);
        check(Arrays.equals(p.lastNpcMenuOpts, new String[]{"Xác nhận nâng bậc", "Quay lại"}), "Confirm menu sai nút");

        check(!PetGearTierManager.executeUpgrade(p, 0, 99) && PetGearTierManager.getTier(p.bagItems[0]) == 0
            && p.countItemInBag(365) == 1 && p.gold == 150_000L, "Trượt chỉ mất 1 Đá + Vàng, KHÔNG tụt bậc/vỡ đồ");
        check(PetGearTierManager.executeUpgrade(p, 0, 0) && PetGearTierManager.getTier(p.bagItems[0]) == 1
            && p.countItemInBag(365) == 0 && p.gold == 100_000L, "Thành công phải lên Bậc 1 và trừ 1 Đá + 50k Vàng");

        check(!PetGearTierManager.executeUpgrade(p, 0, 0), "Thiếu đá #366 phải từ chối");
        p.bagItems[2] = new PlayerAccount.ItemInst(366, 1);
        // P1-2a: Thiếu Vàng bấm Xác nhận nâng bậc -> trả -1 & KHÔNG mở dialog báo mất Đá/Vàng
        PetGearTierManager.tryHandleGuruMenuSelect(p, "Nâng bậc đồ Đệ tử");
        PetGearTierManager.tryHandleGuruMenuSelect(p, p.lastNpcMenuOpts[0]);
        rc.pkts.clear();
        PetGearTierManager.tryHandleGuruMenuSelect(p, "Xác nhận nâng bậc");
        check(PetGearTierManager.executeUpgradeWithCode(p, 0, p.bagItems[0], 1, 0) == -1 && !rc.hasCmd(54)
            && !rc.hasCmd54Text("Đã mất 1 Đá & Vàng") && p.countItemInBag(366) == 1 && p.gold == 100_000L,
            "P1-2a: Thiếu Vàng không được trừ Đá hay mở dialog báo mất Đá/Vàng");

        // P1-2b/c: Tráo slot sau openConfirmMenu & gọi ngoài map #4 đều phải trả -1
        p.gold = 500_000L;
        PetGearTierManager.tryHandleGuruMenuSelect(p, "Nâng bậc đồ Đệ tử");
        PetGearTierManager.tryHandleGuruMenuSelect(p, p.lastNpcMenuOpts[0]);
        PlayerAccount.ItemInst origRef = p.bagItems[0];
        p.bagItems[0] = PetGearTierManager.createShopPetEquip(340);
        rc.pkts.clear();
        PetGearTierManager.tryHandleGuruMenuSelect(p, "Xác nhận nâng bậc");
        check(PetGearTierManager.executeUpgradeWithCode(p, 0, origRef, 1, 0) == -1 && !rc.hasCmd(54)
            && p.countItemInBag(366) == 1 && p.gold == 500_000L && PetGearTierManager.getTier(p.bagItems[0]) == 0,
            "P1-2b: Tráo vật phẩm sau openConfirmMenu phải bị chặn (-1)");
        p.bagItems[0] = origRef;
        p.mapId = 1; rc.pkts.clear();
        check(PetGearTierManager.executeUpgradeWithCode(p, 0, origRef, 1, 0) == -1 && PetGearTierManager.tryHandleGuruMenuSelect(p, "Nâng bậc đồ Đệ tử")
            && !rc.hasCmd(54), "P1-2c: Đứng ngoài map #4 phải bị chặn nâng bậc & mở menu từ xa");
        p.mapId = 4;

        p.password = "Secret123"; Password2Manager.setStorageFileForTest(null);
        try {
            ByteArrayOutputStream baos = new ByteArrayOutputStream(64);
            try (DataOutputStream dos = new DataOutputStream(baos)) {
                dos.writeByte(0); dos.writeUTF("Secret123"); dos.writeUTF("123456"); dos.writeUTF("123456"); dos.flush();
            }
            Password2Manager.handleCmd29At(p, new DataInputStream(new ByteArrayInputStream(baos.toByteArray())), System.currentTimeMillis());
            Password2Manager.onPlayerDisconnect(p);
            check(Password2Manager.isLocked(p.playerId) && !PetGearTierManager.executeUpgrade(p, 0, 0)
                && PetGearTierManager.getTier(p.bagItems[0]) == 1, "Đang khóa Password2 phải chặn nâng bậc");
        } finally {
            Password2Manager.onPlayerDisconnect(p); Password2Manager.setStorageFileForTest(null);
        }

        // P2-2: 10 món -> 8 món + "Trang sau", trang 2 -> 2 món + "Trang trước" + chặn chọn slot ngoài trang
        PlayerAccount pg = mkMaster(9841, 1, 4);
        for (int i = 0; i < 10; i++) pg.bagItems[i] = PetGearTierManager.createShopPetEquip(339);
        PetGearTierManager.tryHandleGuruMenuSelect(pg, "Nâng bậc đồ Đệ tử");
        check(pg.lastNpcMenuOpts.length == 10 && "Trang sau".equals(pg.lastNpcMenuOpts[8]) && "Đóng".equals(pg.lastNpcMenuOpts[9]),
            "P2-2: 10 món trang 1 phải hiển thị đúng 8 món + Trang sau + Đóng");
        PetGearTierManager.tryHandleGuruMenuSelect(pg, "Trang sau");
        check(pg.lastNpcMenuOpts.length == 4 && "Trang trước".equals(pg.lastNpcMenuOpts[2]) && "Đóng".equals(pg.lastNpcMenuOpts[3]),
            "P2-2: Trang 2 phải hiển thị 2 món + Trang trước + Đóng");
        PetGearTierManager.tryHandleGuruMenuSelect(pg, "[Ô 1] Áo Uub");
        check(!"Xác nhận nâng bậc".equals(pg.lastNpcMenuOpts[0]), "P2-2: Slot ngoài trang hiện tại không được mở confirm");

        // P2-1: sendExistingPetsToJoiningPlayer phải đồng bộ cmd=18 (sid=43 sub=1) khi Đệ bật Đẻ trứng
        GameWorld.ZoneInstance zSync = new GameWorld.ZoneInstance(17, (byte) 0);
        PlayerAccount owner = mkMaster(9842, 3, 17); PetManager.grantOrReplaceDisciple(owner, false, false);
        owner.pet.status = 0; owner.pet.mobMeLevel = 5; owner.pet.mobMeUntilMs = System.currentTimeMillis() + 90_000L;
        zSync.players.add(owner);
        PlayerAccount joiner = mkMaster(9843, 1, 17); RecConn jConn = new RecConn();
        PetZoneSyncService.sendExistingPetsToJoiningPlayer(jConn, zSync, joiner);
        boolean gotMobMe = false;
        for (byte[] pkt : jConn.pkts) {
            if ((pkt[0] & 0xFF) == 18 && pkt.length == 12) {
                DataInputStream dis = new DataInputStream(new ByteArrayInputStream(pkt, 1, pkt.length - 1));
                if (dis.readInt() == -9842 && dis.readByte() == 43 && dis.readByte() == 1 && dis.readByte() == 5 && dis.readInt() > 0) gotMobMe = true;
            }
        }
        check(gotMobMe, "P2-1: sendExistingPetsToJoiningPlayer phải gửi cmd=18 (sid=43 sub=1) cho người mới vào khu");
    }

    private static void verifyPlanetShopsTradePolicyAndDrops() {
        int[][] npcChecks = { {4, 8, 339, 356, 343}, {5, 3, 343, 360, 339}, {6, 13, 347, 355, 339} };
        for (int[] nc : npcChecks) {
            PlayerAccount b = mkMaster(9850 + nc[0], 1, nc[1]); b.gold = 100_000L; b.lastNpcId = nc[0];
            check(ShopManager.getItemShopPrice(nc[2], 170) == 20_000 && ShopManager.isPurchasableInShop(b, nc[2])
                && ShopManager.isPurchasableInShop(b, nc[3]) && !ShopManager.isPurchasableInShop(b, nc[4]), "Sai shop Đệ tại NPC #" + nc[0]);
            ShopManager.handleShopBuy(b, 2, nc[2], 1);
            check(b.gold == 80_000L && b.countItemInBag(nc[2]) == 1 && PetGearTierManager.getTier(b.bagItems[0]) == 0
                && PetGearTierManager.getRawOptParam(b.bagItems[0], ForgeConfig.OPT_QUALITY_PCT, 0) == 100, "Mua đồ Shop #" + nc[2] + " phải tạo B0 100%");
            ShopManager.handleShopBuy(b, 0, 365, 1); check(b.countItemInBag(365) == 0, "Cấm bán Đá Đệ tử trong Shop");
        }
        for (int id : PetGearTierManager.ALL_PET_GEAR_IDS) check(!ItemTradePolicy.isNonTradable(id), "Đồ Đệ tử #" + id + " phải giao dịch tự do");
        for (int sid : PetGearTierManager.STONE_IDS) check(!ItemTradePolicy.isNonTradable(sid), "Đá Đệ tử #" + sid + " phải giao dịch tự do");

        PlayerAccount killer = mkMaster(9860, 1, 52);
        GameWorld.ZoneInstance zLow = new GameWorld.ZoneInstance(9, (byte) 0);
        int c365 = 0, c366 = 0, c368 = 0;
        GameWorld.LiveMob e12 = mkMob(89811, 15, 12, (byte) 1, false), e25 = mkMob(89812, 48, 25, (byte) 1, false), e35 = mkMob(89813, 130, 35, (byte) 1, false);
        for (int i = 0; i < 150; i++) {
            killer.level = 12; zLow.drops.clear(); MobDropPickupManager.onMobKilled(zLow, killer, e12);
            for (GameWorld.GroundDrop d : zLow.drops.values()) if (d.templateId == 365) c365++;
            killer.level = 25; zLow.drops.clear(); MobDropPickupManager.onMobKilled(zLow, killer, e25);
            for (GameWorld.GroundDrop d : zLow.drops.values()) if (d.templateId == 366) c366++;
            killer.level = 35; zLow.drops.clear(); MobDropPickupManager.onMobKilled(zLow, killer, e35);
            for (GameWorld.GroundDrop d : zLow.drops.values()) if (d.templateId == 368) c368++;
        }
        check(c365 > 0 && c366 > 0 && c368 > 0, "Tinh Anh Lv.12/25/35 phải rớt #365/#366/#368");

        killer.level = 65; GameWorld.ZoneInstance zCold = new GameWorld.ZoneInstance(52, (byte) 0);
        GameWorld.LiveMob reg65 = mkMob(89801, 158, 65, (byte) 0, false), elite65 = mkMob(89802, 158, 65, (byte) 1, false), leader65 = mkMob(89803, 158, 65, (byte) 2, false);
        for (int i = 0; i < 300; i++) {
            zCold.drops.clear(); MobDropPickupManager.onMobKilled(zCold, killer, reg65);
            for (GameWorld.GroundDrop d : zCold.drops.values()) check(d.templateId != 370 && d.templateId != 371, "Quái thường Lv.65 KHÔNG rớt #370/#371");
        }
        int c370Elite = 0, c371Cold = 0;
        for (int i = 0; i < 200; i++) {
            zCold.drops.clear(); MobDropPickupManager.onMobKilled(zCold, killer, elite65);
            for (GameWorld.GroundDrop d : zCold.drops.values()) { check(d.templateId != 371, "Tinh Anh KHÔNG rớt #371"); if (d.templateId == 370) c370Elite++; }
            zCold.drops.clear(); MobDropPickupManager.onMobKilled(zCold, killer, leader65);
            for (GameWorld.GroundDrop d : zCold.drops.values()) if (d.templateId == 371) c371Cold++;
        }
        check(c370Elite > 0 && c371Cold > 5, "Tinh Anh phải rớt #370 & Thủ Lĩnh Cold phải rớt #371");

        GameWorld.ZoneInstance zBoss = new GameWorld.ZoneInstance(75, (byte) 0);
        GameWorld.LiveMob wb80 = mkMob(89804, 132, 80, (byte) 0, true);
        int wb371 = 0, wbPetGear = 0;
        for (int i = 0; i < 200; i++) {
            zBoss.drops.clear(); MobDropPickupManager.onMobKilled(zBoss, killer, wb80);
            for (GameWorld.GroundDrop d : zBoss.drops.values()) {
                if (d.templateId == 371) wb371++;
                if (PetGearTierManager.isPetDedicatedEquip(d.templateId)) { check(d.equipQuality >= 1, "World Boss phải rớt đồ Đệ Vàng/Đỏ"); wbPetGear++; }
            }
        }
        check(wb371 > 15 && wbPetGear > 20, "World Boss Lv.80 phải rớt #371 & đồ Đệ Vàng/Đỏ");

        GameWorld.ZoneInstance zDtFinal = new GameWorld.ZoneInstance(70, (byte) 1);
        GameWorld.LiveMob buyon = mkMob(200014, 133, 60, (byte) 0, false);
        int dt370 = 0, dt371 = 0;
        for (int i = 0; i < 160; i++) {
            zDtFinal.drops.clear(); List<GameWorld.GroundDrop> sp = new ArrayList<>();
            PetGearTierManager.tryDropDungeonBossPetLoot(zDtFinal, sp, killer, buyon, true, System.currentTimeMillis());
            for (GameWorld.GroundDrop d : sp) { if (d.templateId == 370) dt370++; if (d.templateId == 371) dt371++; }
        }
        check(dt370 > 10 && dt371 > 20, "Trùm cuối Doanh Trại phải rớt #370 (20%) & #371 (35%)");
    }

    private static GameWorld.LiveMob mkMob(int mobId, int tplId, int lv, byte variantId, boolean isWorldBoss) {
        GameWorld.LiveMob m = new GameWorld.LiveMob();
        m.mobId = mobId; m.templateId = tplId; m.level = lv; m.variantId = variantId;
        m.isWorldBoss = isWorldBoss; m.x = 1200f; m.y = 300f; m.baseMaxHp = 100_000L; m.maxHp = 100_000L; m.hp = 100_000L;
        return m;
    }

    private static void verifyLineLimits(Path root) throws Exception {
        Path srv = root.resolve("Server/src/tlr/server");
        String[] max400 = {
            "PetGearTierManager.java", "PetGearDropShopHelper.java", "PetGearTierSmokeTest.java", "PetZoneSyncService.java",
            "PetItemGearFusionService.java", "PetProfileGrowthService.java", "MobDropPickupManager.java", "ShopManager.java",
            "ForgeConfig.java", "ForgeSystem.java", "NpcDialogueManager.java", "BagEquipManager.java",
            "DoanhTraiDungeon.java", "PickupAntiSpamSmokeTest.java", "PetFusionSmokeTest.java"
        };
        for (String fn : max400) {
            long lines = Files.readAllLines(srv.resolve(fn), StandardCharsets.UTF_8).size();
            check(lines <= 400, fn + " vượt trần 400 dòng: " + lines);
        }
    }

    private static void verifyClientUiContracts(Path root) throws Exception {
        Path cli = root.resolve("Client/patch_src");
        for (String fn : new String[]{"aoi.java", "ExtendedEquipTooltipHelper.java", "amc.java", "BagForgeFilterHelper.java"}) {
            check(Files.readAllLines(cli.resolve(fn), StandardCharsets.UTF_8).size() <= 400, fn + " vượt trần 400 dòng");
        }
        String aoiSrc = Files.readString(cli.resolve("aoi.java"), StandardCharsets.UTF_8);
        check(!aoiSrc.contains("Đổi kỹ năng") && !aoiSrc.contains(".bm()") && !aoiSrc.contains("14307"),
            "aoi.java phải bỏ hoàn toàn nút Đổi kỹ năng 50 Ngọc & nút dấu +");
        check(aoiSrc.contains("Lv.10 / Lv.25 / Lv.40") && aoiSrc.contains("Rồng Thần")
            && aoiSrc.contains("adz.a().cw(") && aoiSrc.contains("UiPalette"),
            "aoi.java phải giữ nâng cấp #207 & nhắc tự mở Lv.10/25/40 + Rồng Thần");

        String tipSrc = Files.readString(cli.resolve("ExtendedEquipTooltipHelper.java"), StandardCharsets.UTF_8);
        check(tipSrc.contains("OPT_QUALITY_PCT = 127") && tipSrc.contains("Hệ số phẩm chất gốc:")
            && tipSrc.contains("OPT_PET_GEAR_TIER = 125") && tipSrc.contains("OPT_PET_GEAR_REQ_LV = 126")
            && tipSrc.contains("Bậc trang bị Đệ tử:") && tipSrc.contains("Yêu cầu Đệ tử:")
            && tipSrc.contains("Cấp độ yêu cầu:") && tipSrc.contains("UiPalette.TAG_RED")
            && tipSrc.contains("UiPalette.TAG_GOLD") && !tipSrc.contains("TAG_GREEN + \"Yêu cầu Đệ tử"),
            "ExtendedEquipTooltipHelper.java phải ẩn opt 127, bỏ lặp Cấp độ yêu cầu & tô màu 125/126 chuẩn UiPalette");

        String amcSrc = Files.readString(cli.resolve("amc.java"), StandardCharsets.UTF_8);
        check(amcSrc.contains("isPetGear") && amcSrc.contains("atq.f"),
            "amc.java phải tách đồ Đệ tử (isPetGear) khỏi nút mặc Nhân vật");

        Path gameJar = root.resolve("Client/game.jar");
        if (Files.isRegularFile(gameJar)) {
            try (java.util.zip.ZipFile zf = new java.util.zip.ZipFile(gameJar.toFile())) {
                for (String cls : new String[]{"aoi.class", "ExtendedEquipTooltipHelper.class", "amc.class", "BagForgeFilterHelper.class", "atq.class"}) {
                    check(zf.getEntry(cls) != null, "Client/game.jar thiếu " + cls);
                }
            }
        }
    }
}
