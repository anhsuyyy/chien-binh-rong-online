package tlr.server;

import com.badlogic.gdx.utils.JsonReader;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.zip.ZipFile;

/**
 * Smoke test khóa hồi quy Hệ thống Linh Hồn Cải Trang (#176 Nhân vật, #458 Đệ tử, #457 Đá linh hồn).
 */
public final class CostumeSoulSmokeTest {
    private static int checks = 0;

    private CostumeSoulSmokeTest() {}

    private static void check(boolean cond, String msg) {
        if (!cond) throw new IllegalStateException("COSTUME_SOUL_FAIL: " + msg);
        checks++;
    }

    private static DataInputStream pkt(byte sub, int arg) throws IOException {
        ByteArrayOutputStream baos = new ByteArrayOutputStream(16);
        try (DataOutputStream dos = new DataOutputStream(baos)) {
            dos.writeByte(sub);
            if (sub == 0 || sub == 1 || sub == 3) dos.writeInt(arg);
            dos.flush();
        }
        return new DataInputStream(new ByteArrayInputStream(baos.toByteArray()));
    }

    private static int optVal(PlayerAccount.ItemInst it, int optId) {
        if (it == null || it.options == null) return 0;
        for (PlayerAccount.ItemOpt op : it.options) if (op != null && op.id == optId) return op.param;
        return 0;
    }

    private static PlayerAccount mkPlayer(int pid, String name) {
        PlayerAccount p = new PlayerAccount();
        p.username = "__cs_smoke_" + pid + "__";
        p.initCharacter(name, 1);
        p.playerId = pid; p.hasCharacter = true; p.level = 50; p.mapId = 4; p.zoneId = 0;
        p.recalcStats(true);
        return p;
    }

    public static void verifyAll(Path root) throws Exception {
        checks = 0;
        verifyDataTradeLocksAndShop();
        verifyEquipSeparationAndScalingNoCold();
        verifyPacketFlowsAndAntiDupe();
        verifyStatsJsonAndWireReadback();
        verifyStoneDropRates();
        verifyQaLocks();
        verifyCeilingsAndClientParity(root);
        check(checks >= 55, "Thiếu assertions trong CostumeSoulSmokeTest: " + checks);
    }

    private static void verifyQaLocks() throws Exception {
        PlayerAccount p = mkPlayer(9706, "SoulQaLock");
        PetManager.grantOrReplaceDisciple(p, false, false);
        p.gold = 10_000_000L; p.mapId = 4;
        PlayerAccount.ItemInst mFull = PlayerAccount.createStandardEquipItem(176);
        mFull.embeddedCostumes = new CopyOnWriteArrayList<>(List.of(PlayerAccount.createStandardEquipItem(485)));
        PlayerAccount.ItemInst pFull = PlayerAccount.createStandardEquipItem(458);
        pFull.embeddedCostumes = new CopyOnWriteArrayList<>(List.of(PlayerAccount.createStandardEquipItem(404)));
        p.bagItems[0] = mFull; p.bagItems[1] = pFull;
        p.bagItems[2] = PlayerAccount.createStandardEquipItem(176);
        p.bagItems[3] = PlayerAccount.createStandardEquipItem(458);
        BagEquipManager.handleInventoryAction(p, (byte) 3, 0, 0);
        BagEquipManager.handleInventoryAction(p, (byte) 3, 1, 0);
        ShopManager.handleShopSell(p, 0, (byte) 1);
        ShopManager.handleShopSell(p, 1, (byte) 1);
        check(p.bagItems[0] == mFull && p.bagItems[1] == pFull && p.gold == 10_000_000L, "Phải chặn vứt/bán #176/#458 còn cải trang");
        BagEquipManager.handleInventoryAction(p, (byte) 3, 2, 0);
        ShopManager.handleShopSell(p, 3, (byte) 1);
        check(p.bagItems[2] == null && p.bagItems[3] == null && p.gold > 10_000_000L, "Rỗng #176/#458 phải vứt & bán bình thường");

        PlayerAccount.ItemInst cloned = PlayerTradeExecutor.cloneItem(mFull, 1);
        check(cloned != mFull && cloned.embeddedCostumes != null && cloned.embeddedCostumes.size() == 1
            && cloned.embeddedCostumes.get(0) != mFull.embeddedCostumes.get(0)
            && optVal(cloned.embeddedCostumes.get(0), 41) == 38, "cloneItem phải deep-copy embeddedCostumes & giữ chỉ số gốc");
        PlayerAccount.ItemInst mOther = PlayerAccount.createStandardEquipItem(176);
        mOther.embeddedCostumes = new CopyOnWriteArrayList<>(List.of(PlayerAccount.createStandardEquipItem(404)));
        check(!PlayerTradeExecutor.itemFingerprint(mFull).equals(PlayerTradeExecutor.itemFingerprint(mOther)),
            "itemFingerprint phải phân biệt #176 khác embeddedCostumes");
        StringBuilder msb = new StringBuilder();
        MailboxDataStore.appendItemJson(msb, mFull);
        PlayerAccount.ItemInst mailLoaded = MailboxDataStore.readItemJson(new JsonReader().parse(msb.toString()));
        check(mailLoaded != null && mailLoaded.embeddedCostumes != null && mailLoaded.embeddedCostumes.size() == 1
            && mailLoaded.embeddedCostumes.get(0).templateId == 485, "MailboxDataStore phải giữ embeddedCostumes");
        check(ServerRateLimiter.cooldownMsFor((byte) 35, (byte) 0) > 0 && ServerRateLimiter.cooldownMsFor((byte) 35, (byte) 2) >= 200
            && ServerRateLimiter.cooldownMsFor((byte) 112, (byte) 0) > 0 && ServerRateLimiter.cooldownMsFor((byte) 112, (byte) 2) >= 200,
            "Thiếu rate-limit cmd=35/112");

        Arrays.fill(p.bagItems, null); p.gold = 10_000_000L;
        PlayerAccount.ItemInst mEmpty = PlayerAccount.createStandardEquipItem(176);
        PlayerAccount.ItemInst stackCos = PlayerAccount.createStandardEquipItem(466); stackCos.quantity = 2;
        p.bagItems[5] = mEmpty; p.bagItems[8] = stackCos; p.bagItems[9] = new PlayerAccount.ItemInst(457, 5);
        CostumeSoulManager.openPanel(p);
        CostumeSoulManager.handlePacket(p, 35, pkt((byte) 0, 5));
        CostumeSoulManager.handlePacket(p, 35, pkt((byte) 0, 8));
        BagEquipManager.handleInventoryAction(p, (byte) 4, 0, 0);
        check(p.bagItems[0] == mEmpty && p.bagItems[1] == stackCos, "Sắp xếp phải dồn về 0..1");
        CostumeSoulManager.handlePacket(p, 35, pkt((byte) 2, 0));
        check(mEmpty.embeddedCostumes != null && mEmpty.embeddedCostumes.size() == 1
            && mEmpty.embeddedCostumes.get(0).quantity == 1 && stackCos.quantity == 1 && p.bagItems[1] == stackCos,
            "onBagSorted + ghép stack qty=2 phải giữ qty-1 trong túi & nhúng qty=1");
    }

    private static void verifyDataTradeLocksAndShop() {
        check(FeatureFlags.ENABLE_COSTUME_SOUL && DataMain.itemVersion >= 177, "Cần ENABLE_COSTUME_SOUL & version_item >= 177");
        DataMain.ItemTemplateDef t176 = DataMain.ITEMS.get(176), t458 = DataMain.ITEMS.get(458), t457 = DataMain.ITEMS.get(457);
        check(t176 != null && t176.type == 34 && t176.maxStack == 1 && !t176.isUpToUp, "Sai template #176");
        check(t458 != null && t458.type == 34 && t458.maxStack == 1 && !t458.isUpToUp, "Sai template #458");
        check(t457 != null && t457.type == 33 && t457.isUpToUp && t457.maxStack >= 20, "Sai template #457");
        check(!ForgeConfig.isDeprecatedJunkForgeItem(457) && ForgeConfig.convertDeprecatedForgeItemId(457) == 457, "#457 không được vào danh sách đá rác cũ");
        check(ItemTradePolicy.isNonTradable(176) && ItemTradePolicy.isNonTradable(458) && !ItemTradePolicy.isNonTradable(457), "Khóa GD #176/#458 🔒, #457 🔓");
        check(ShopManager.buildSatanPrivilegeTab().stream().anyMatch(i -> i.templateId == 176)
            && ShopManager.buildSatanPrivilegeTab().stream().anyMatch(i -> i.templateId == 458), "Tab Đặc quyền Satan thiếu #176/#458");

        PlayerAccount buyer = mkPlayer(9701, "SoulBuyer");
        buyer.gem = 1_000L;
        for (int badMap : new int[]{8, 4}) {
            buyer.mapId = badMap;
            check(!ShopManager.isPurchasableInShop(buyer, 176) && !ShopManager.isPurchasableInShop(buyer, 458), "Chặn shop ở map #" + badMap);
            ShopManager.handleShopBuy(buyer, 0, 176, 1);
            ShopManager.handleShopBuy(buyer, 0, 458, 1);
            check(buyer.gem == 1_000L && buyer.countItemInBag(176) == 0 && buyer.countItemInBag(458) == 0, "Không bán #176/#458 ở #" + badMap);
        }
        for (int okMap : new int[]{28, 79}) {
            buyer.mapId = okMap; buyer.gem = 1_000L; Arrays.fill(buyer.bagItems, null);
            ShopManager.handleShopBuy(buyer, 0, 176, 3);
            ShopManager.handleShopBuy(buyer, 0, 458, 3);
            check(buyer.gem == 400L && buyer.countItemInBag(176) == 1 && buyer.countItemInBag(458) == 1
                && buyer.bagItems[0].locked && buyer.bagItems[1].locked, "Mua #176/#458 tại #" + okMap + " sai giá 300N hoặc không locked");
            ShopManager.handleShopBuy(buyer, 0, 457, 1);
            check(buyer.gem == 400L && buyer.countItemInBag(457) == 0, "Shop phải chặn mua #457");
        }
    }

    private static void verifyEquipSeparationAndScalingNoCold() {
        PlayerAccount p = mkPlayer(9702, "SoulEquip");
        PetManager.grantOrReplaceDisciple(p, false, false);
        p.bagItems[0] = PlayerAccount.createStandardEquipItem(176);
        p.bagItems[1] = PlayerAccount.createStandardEquipItem(458);
        BagEquipManager.handleInventoryAction(p, (byte) 0, 1, 0);
        check(p.bodyItems[8] == null && p.bagItems[1] != null && p.bagItems[1].templateId == 458, "Nhân vật phải từ chối #458 ở ô 8");
        BagEquipManager.handleInventoryAction(p, (byte) 0, 0, 0);
        check(p.bodyItems[8] != null && p.bodyItems[8].templateId == 176 && p.bagItems[0] == null, "Nhân vật phải mặc được #176 vào ô 8");
        BagEquipManager.handleInventoryAction(p, (byte) 1, 8, 0);
        check(p.bodyItems[8] == null && p.countItemInBag(176) == 1, "Tháo ô 8 phải trả #176 về túi");

        int mSlot = p.addItemToBag(PlayerAccount.createStandardEquipItem(176)), petSlot = p.addItemToBag(PlayerAccount.createStandardEquipItem(458));
        PetManager.handleEquipPetItem(p, mSlot);
        check(p.pet.bodyItems[8] == null && p.bagItems[mSlot] != null, "Đệ tử phải từ chối #176");
        PetManager.handleEquipPetItem(p, petSlot);
        check(p.pet.bodyItems[8] != null && p.pet.bodyItems[8].templateId == 458 && p.bagItems[petSlot] == null, "Đệ tử phải mặc được #458 vào ô 8");

        for (int[] sc : new int[][]{{157, 1, 1, 1}, {152, 2, 3, 1}, {404, 2, 2, 2}, {485, 4, 3, 2}}) {
            int hp = 0, ki = 0, atk = 0;
            for (PlayerAccount.ItemOpt op : CostumeSoulManager.buildScaledOptions(PlayerAccount.createStandardEquipItem(sc[0]))) {
                if (op.id == 41) hp = op.param; else if (op.id == 42) ki = op.param; else if (op.id == 43) atk = op.param;
            }
            check(hp == sc[1] && ki == sc[2] && atk == sc[3], "Sai scale 10% #" + sc[0] + ": " + hp + "/" + ki + "/" + atk);
        }

        int[] b3bIds = {485, 466, 478, 479, 480, 481, 482, 486, 493, 500};
        PlayerAccount.ItemInst fullSoul = PlayerAccount.createStandardEquipItem(176);
        fullSoul.embeddedCostumes = new CopyOnWriteArrayList<>();
        for (int cid : b3bIds) fullSoul.embeddedCostumes.add(PlayerAccount.createStandardEquipItem(cid));
        PlayerAccount.EquipBonus eb = new PlayerAccount.EquipBonus();
        CostumeSoulManager.accumulateEmbeddedBonus(fullSoul, eb);
        check(eb.flatHp == 6_000L && eb.flatMp == 9_000L && eb.flatAtk == 1_020L
            && eb.pctHp == 27 && eb.pctMp == 28 && eb.pctAtk == 23, "10 B3B sai scale tổng: " + eb.pctHp + "/" + eb.pctMp + "/" + eb.pctAtk);

        Arrays.fill(p.bodyItems, null);
        p.bodyItems[8] = fullSoul; p.mapId = 54; p.recalcStats(true);
        check(!ExtendedEquipManager.hasColdResist(p) && ExtendedEquipManager.isColdDebuffActive(p),
            "Mặc #176 chứa 10 B3B Cold KHÔNG được kế thừa kháng lạnh");
    }

    private static void verifyPacketFlowsAndAntiDupe() throws Exception {
        PlayerAccount p = mkPlayer(9703, "SoulPacket");
        PetManager.grantOrReplaceDisciple(p, false, false);
        p.bagItems[0] = PlayerAccount.createStandardEquipItem(176);
        p.bagItems[1] = PlayerAccount.createStandardEquipItem(485);
        p.bagItems[2] = new PlayerAccount.ItemInst(457, 20);
        p.gold = 5_000_000L;

        p.mapId = 28;
        CostumeSoulManager.handlePacket(p, 35, pkt((byte) 0, 0));
        CostumeSoulManager.handlePacket(p, 35, pkt((byte) 0, 1));
        CostumeSoulManager.handlePacket(p, 35, pkt((byte) 2, 0));
        check(p.bagItems[0].embeddedCostumes == null && p.gold == 5_000_000L && p.bagItems[1] != null, "Ngoài Map #4 phải chặn ghép");

        p.mapId = 4;
        CostumeSoulManager.openPanel(p);
        p.bagItems[3] = PlayerAccount.createStandardEquipItem(466);
        p.bagItems[3].expireMs = System.currentTimeMillis() + 60_000L;
        CostumeSoulManager.handlePacket(p, 35, pkt((byte) 0, 0));
        CostumeSoulManager.handlePacket(p, 35, pkt((byte) 0, 3));
        CostumeSoulManager.handlePacket(p, 35, pkt((byte) 2, 0));
        check(p.bagItems[0].embeddedCostumes == null && p.bagItems[3] != null, "Phải chặn cải trang có hạn sử dụng");

        p.bagItems[4] = PlayerAccount.createStandardEquipItem(458);
        CostumeSoulManager.handlePacket(p, 35, pkt((byte) 0, 1));
        CostumeSoulManager.handlePacket(p, 112, pkt((byte) 0, 4));
        CostumeSoulManager.handlePacket(p, 112, pkt((byte) 0, 1));
        CostumeSoulManager.handlePacket(p, 35, pkt((byte) 2, 0));
        check(p.bagItems[1] == null && p.gold == 4_000_000L && p.countItemInBag(457) == 19
            && p.bagItems[0].embeddedCostumes.size() == 1, "Ghép #485 lần 1 thất bại");
        CostumeSoulManager.handlePacket(p, 112, pkt((byte) 2, 0));
        check(p.bagItems[4].embeddedCostumes == null && p.gold == 4_000_000L, "Phải chặn dupe cross-tab #35 vs #112");

        p.bagItems[5] = PlayerAccount.createStandardEquipItem(466);
        CostumeSoulManager.handlePacket(p, 35, pkt((byte) 0, 5));
        p.bagItems[5] = PlayerAccount.createStandardEquipItem(478);
        CostumeSoulManager.handlePacket(p, 35, pkt((byte) 2, 0));
        check(p.bagItems[0].embeddedCostumes.size() == 1 && p.bagItems[5].templateId == 478, "Stale ref slot phải bị hủy");

        p.bagItems[6] = PlayerAccount.createStandardEquipItem(485);
        CostumeSoulManager.handlePacket(p, 35, pkt((byte) 0, 6));
        CostumeSoulManager.handlePacket(p, 35, pkt((byte) 2, 0));
        check(p.bagItems[0].embeddedCostumes.size() == 1 && p.bagItems[6] != null, "Phải chặn ghép trùng mẫu #485");

        p.gold = 1_999_999L;
        CostumeSoulManager.handlePacket(p, 35, pkt((byte) 0, 5));
        CostumeSoulManager.handlePacket(p, 35, pkt((byte) 2, 0));
        check(p.bagItems[0].embeddedCostumes.size() == 1 && p.bagItems[5] != null && p.countItemInBag(457) == 19, "Thiếu Vàng phải chặn");

        p.gold = 54_000_000L; p.bagItems[2].quantity = 1;
        CostumeSoulManager.handlePacket(p, 35, pkt((byte) 2, 0));
        check(p.bagItems[0].embeddedCostumes.size() == 1 && p.gold == 54_000_000L && p.bagItems[5] != null, "Thiếu #457 phải chặn");

        p.bagItems[2] = new PlayerAccount.ItemInst(457, 20);
        p.bagItems[7] = new PlayerAccount.ItemInst(457, 20);
        p.bagItems[8] = new PlayerAccount.ItemInst(457, 14);
        for (int cid : new int[]{478, 466, 479, 480, 481, 482, 486, 493, 500}) {
            p.bagItems[9] = PlayerAccount.createStandardEquipItem(cid);
            CostumeSoulManager.handlePacket(p, 35, pkt((byte) 0, 9));
            CostumeSoulManager.handlePacket(p, 35, pkt((byte) 2, 0));
        }
        check(p.bagItems[0].embeddedCostumes.size() == 10 && p.gold == 0L && p.countItemInBag(457) == 0,
            "Ghép 10 cải trang phải trừ sạch 55M Vàng & 55 Đá #457");

        p.gold = 20_000_000L; p.bagItems[2] = new PlayerAccount.ItemInst(457, 20);
        p.bagItems[9] = PlayerAccount.createStandardEquipItem(502);
        CostumeSoulManager.handlePacket(p, 35, pkt((byte) 0, 9));
        CostumeSoulManager.handlePacket(p, 35, pkt((byte) 2, 0));
        check(p.bagItems[0].embeddedCostumes.size() == 10 && p.bagItems[9] != null && p.gold == 20_000_000L, "Phải chặn cải trang thứ 11");

        for (int s = 0; s < p.bagItems.length; s++) if (p.bagItems[s] == null) p.bagItems[s] = new PlayerAccount.ItemInst(193, 1);
        p.gem = 19L;
        CostumeSoulManager.handlePacket(p, 35, pkt((byte) 3, 0));
        check(p.gem == 19L && p.bagItems[0].embeddedCostumes.size() == 10, "Thiếu 20 Ngọc phải chặn gỡ");
        p.gem = 20L;
        CostumeSoulManager.handlePacket(p, 35, pkt((byte) 3, 0));
        check(p.gem == 20L && p.bagItems[0].embeddedCostumes.size() == 10, "Đầy túi phải chặn gỡ và không trừ Ngọc");
        p.bagItems[10] = null;
        CostumeSoulManager.handlePacket(p, 35, pkt((byte) 3, 0));
        check(p.gem == 0L && p.bagItems[0].embeddedCostumes.size() == 9 && p.bagItems[10] != null && p.bagItems[10].templateId == 485
            && optVal(p.bagItems[10], 41) == 38 && optVal(p.bagItems[10], 42) == 26 && optVal(p.bagItems[10], 43) == 17,
            "Gỡ trả #485 phải trừ 20N và giữ nguyên chỉ số gốc +38/26/17%");

        p.gold = 5_000_000L; p.gem = 30L; p.bagItems[11] = PlayerAccount.createStandardEquipItem(404);
        CostumeSoulManager.handlePacket(p, 112, pkt((byte) 0, 4));
        CostumeSoulManager.handlePacket(p, 112, pkt((byte) 0, 11));
        CostumeSoulManager.handlePacket(p, 112, pkt((byte) 2, 0));
        check(p.bagItems[4].embeddedCostumes.size() == 1 && p.bagItems[11] == null && p.gold == 4_000_000L, "cmd=112 ghép #404 thất bại");
        CostumeSoulManager.handlePacket(p, 112, pkt((byte) 3, 0));
        check(p.bagItems[4].embeddedCostumes.isEmpty() && p.gem == 10L && p.countItemInBag(404) == 1, "cmd=112 gỡ #404 thất bại");
    }

    private static void verifyStatsJsonAndWireReadback() throws Exception {
        int[] b3bIds = {485, 466, 478, 479, 480, 481, 482, 486, 493, 500};
        PlayerAccount p = mkPlayer(9704, "SoulStats");
        PetManager.grantOrReplaceDisciple(p, false, false);
        p.pet.level = 50;
        PlayerAccount.recalcInlinePetStats(p.pet);
        check(p.maxHp == 20_000L && p.attack == 1_000L && p.pet.maxHp == 20_000L && p.pet.attack == 1_000L, "Base Lv.50 sai");

        PlayerAccount.ItemInst mSoul = PlayerAccount.createStandardEquipItem(176);
        mSoul.embeddedCostumes = new CopyOnWriteArrayList<>();
        PlayerAccount.ItemInst pSoul = PlayerAccount.createStandardEquipItem(458);
        pSoul.embeddedCostumes = new CopyOnWriteArrayList<>();
        for (int cid : b3bIds) {
            mSoul.embeddedCostumes.add(PlayerAccount.createStandardEquipItem(cid));
            pSoul.embeddedCostumes.add(PlayerAccount.createStandardEquipItem(cid));
        }

        p.bodyItems[8] = mSoul; p.pet.bodyItems[8] = pSoul;
        p.recalcStats(true);
        check(p.maxHp == 33_020L && p.maxMp == 37_120L && p.attack == 2_485L, "Master #176 full B3B sai stats: " + p.maxHp + "/" + p.attack);
        check(p.pet.maxHp == 33_020L && p.pet.maxMp == 37_120L && p.pet.attack == 2_485L, "Pet #458 full B3B sai stats: " + p.pet.maxHp + "/" + p.pet.attack);

        PlayerAccount.ItemInst[] loaded = new PlayerAccount.ItemInst[2];
        PlayerAccount.readItemsJson(new JsonReader().parse(PlayerAccount.itemsToJson(new PlayerAccount.ItemInst[]{mSoul, pSoul})), loaded);
        for (int idx = 0; idx < 2; idx++) {
            check(loaded[idx] != null && loaded[idx].embeddedCostumes != null && loaded[idx].embeddedCostumes.size() == 10, "JSON mất embeddedCostumes");
            PlayerAccount.ItemInst firstSub = loaded[idx].embeddedCostumes.get(0);
            check(firstSub.templateId == 485 && optVal(firstSub, 41) == 38 && optVal(firstSub, 43) == 17, "JSON mất chỉ số gốc");
        }

        ByteArrayOutputStream baos = new ByteArrayOutputStream(512);
        try (DataOutputStream dos = new DataOutputStream(baos)) { PacketWriter.writeItem(dos, mSoul); dos.flush(); }
        try (DataInputStream in = new DataInputStream(new ByteArrayInputStream(baos.toByteArray()))) {
            check(in.readInt() == 176 && in.readInt() == 1, "Wire header #176 sai");
            in.readLong(); check(in.readBoolean(), "Wire #176 phải locked=true");
            check((in.readByte() & 0xFF) == 0 && (in.readByte() & 0xFF) == 0 && (in.readByte() & 0xFF) == 0, "Wire options/stones/souls phải rỗng");
            int embCnt = in.readByte() & 0xFF;
            check(embCnt == 10, "Wire agh.p phải có 10 cải trang");
            int[][] expS = {{4,3,2},{2,2,3},{2,2,2},{3,4,2},{2,2,3},{3,4,2},{2,2,2},{4,3,2},{2,2,3},{3,4,2}};
            for (int i = 0; i < embCnt; i++) {
                int sid = in.readInt(), sq = in.readInt(); long sExp = in.readLong(); in.readBoolean();
                int oc = in.readByte() & 0xFF, hp = 0, ki = 0, atk = 0;
                for (int k = 0; k < oc; k++) {
                    int oid = in.readInt(), oval = in.readInt();
                    if (in.readBoolean()) { in.readInt(); in.readInt(); }
                    if (oid == 41) hp = oval; else if (oid == 42) ki = oval; else if (oid == 43) atk = oval;
                }
                check(sid == b3bIds[i] && sq == 1 && sExp == -1L && hp == expS[i][0] && ki == expS[i][1] && atk == expS[i][2], "Wire #" + sid + " sai");
                check((in.readByte() & 0xFF) == 0 && (in.readByte() & 0xFF) == 0 && (in.readByte() & 0xFF) == 0, "Wire nested phải rỗng");
                in.readByte(); in.readByte();
            }
            in.readByte(); in.readByte();
            check(in.available() == 0, "Wire writeItem #176 dư byte: " + in.available());
        }
    }

    private static int rollStoneDrops(boolean dungeon, boolean isBoss, int variantId, int lv, int trials) {
        PlayerAccount k = mkPlayer(9705, "SoulDrop");
        GameWorld.ZoneInstance z = new GameWorld.ZoneInstance(dungeon ? 38 : 3, (byte) 0);
        GameWorld.LiveMob m = new GameWorld.LiveMob();
        m.mobId = 1; m.isWorldBoss = isBoss; m.variantId = (byte) variantId; m.level = lv; m.x = 1200f; m.y = 300f;
        List<GameWorld.GroundDrop> spawned = new ArrayList<>();
        long now = System.currentTimeMillis();
        int drops = 0;
        for (int i = 0; i < trials; i++) {
            z.drops.clear(); spawned.clear();
            if (dungeon) CostumeSoulManager.tryDropSoulStoneFromDungeonBoss(z, spawned, k, m, now);
            else CostumeSoulManager.tryDropSoulStone(z, spawned, k, m, 1.0, 1.0, 400f, 300f, now);
            if (!spawned.isEmpty() && spawned.get(0).templateId == 457) drops++;
        }
        return drops;
    }

    private static void verifyStoneDropRates() {
        double savedMult = DataMain.studioDropMultiplier;
        DataMain.studioDropMultiplier = 1.0;
        try {
            int wb = rollStoneDrops(false, true, 0, 50, 2000);
            int tl30 = rollStoneDrops(false, false, 2, 30, 2000);
            int tl29 = rollStoneDrops(false, false, 2, 29, 500);
            int dt = rollStoneDrops(true, true, 0, 50, 2000);
            check(wb >= 550 && wb <= 850, "Drop #457 WB (~35%/2000): " + wb);
            check(tl30 >= 150 && tl30 <= 330, "Drop #457 TL Lv.30+ (~12%/2000): " + tl30);
            check(tl29 == 0, "TL Lv.29 không được rớt #457: " + tl29);
            check(dt >= 370 && dt <= 630, "Drop #457 Doanh Trại (~25%/2000): " + dt);
        } finally {
            DataMain.studioDropMultiplier = savedMult;
        }
    }

    private static void verifyCeilingsAndClientParity(Path root) throws Exception {
        Path srv = root.resolve("Server/src/tlr/server"), cli = root.resolve("Client/patch_src");
        for (String fn : new String[]{"CostumeSoulManager.java", "CostumeSoulSmokeTest.java", "BagEquipManager.java", "EconomyFlightHelper.java", "PlayerTradeExecutor.java", "MailboxDataStore.java", "ServerRateLimiter.java"}) {
            check(Files.readAllLines(srv.resolve(fn), StandardCharsets.UTF_8).size() <= 400, fn + " > 400 dòng");
        }
        for (String fn : new String[]{"CostumeSoulUiHelper.java", "ExtendedEquipTooltipHelper.java", "asn.java", "asm.java", "aog.java"}) {
            check(Files.readAllLines(cli.resolve(fn), StandardCharsets.UTF_8).size() <= 400, fn + " > 400 dòng");
        }
        check(Files.readAllLines(cli.resolve("amc.java"), StandardCharsets.UTF_8).size() <= 300, "amc.java > 300 dòng");
        check(Files.readAllLines(srv.resolve("PlayerAccount.java"), StandardCharsets.UTF_8).size() <= 1800, "PlayerAccount > 1800");
        check(Files.readAllLines(srv.resolve("RegressionSmokeVerifier.java"), StandardCharsets.UTF_8).size() <= 550, "RegressionSmokeVerifier > 550");
        check(Files.size(root.resolve("AGENTS.md")) <= 23800L, "AGENTS.md > 23800 bytes");

        String asnSrc = Files.readString(cli.resolve("asn.java"), StandardCharsets.UTF_8);
        String asmSrc = Files.readString(cli.resolve("asm.java"), StandardCharsets.UTF_8);
        String bffSrc = Files.readString(cli.resolve("BagForgeFilterHelper.java"), StandardCharsets.UTF_8);
        check(!asnSrc.contains("23,") && !asmSrc.contains("23,"), "asn/asm cấm cỡ chữ 23pt");
        check(asnSrc.contains("CostumeSoulUiHelper") && asmSrc.contains("CostumeSoulUiHelper"), "asn/asm phải dùng CostumeSoulUiHelper");
        check(bffSrc.contains("tplId == 457") && bffSrc.contains("it.c.a == 176"), "BagForgeFilterHelper phải lọc #176/#457 đúng tab Master");
        check(Files.readString(cli.resolve("ExtendedEquipTooltipHelper.java"), StandardCharsets.UTF_8).contains("isEmbeddedCostumePreview"),
            "ExtendedEquipTooltipHelper thiếu isEmbeddedCostumePreview");
        check(Files.readString(cli.resolve("CostumeSoulUiHelper.java"), StandardCharsets.UTF_8).contains("Phí ô "),
            "CostumeSoulUiHelper thiếu tiền tố ngắn Phí ô");

        Path gameJar = root.resolve("Client/game.jar");
        if (Files.isRegularFile(gameJar)) {
            try (ZipFile zf = new ZipFile(gameJar.toFile())) {
                for (String cls : new String[]{"CostumeSoulUiHelper.class", "asn.class", "asn$a.class", "asm.class", "asm$a.class"}) {
                    check(zf.getEntry(cls) != null, "Client/game.jar thiếu " + cls);
                }
            }
        }
    }
}
