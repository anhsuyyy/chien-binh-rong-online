package tlr.server;

import java.io.DataInputStream;
import java.io.IOException;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Quản lý Ghép Ngọc Rồng Thường (cmd=66), Ngọc Rồng Sao Đen (cmd=97) & Ngọc Rồng Namếc (cmd=106, <= 350 dòng):
 *  - cmd=66: Ghép 7 viên N sao (#183..#188) + 500.000 Vàng -> 1 viên N-1 sao (#182..#187), 100% thành công.
 *  - cmd=97: Ghép 7 viên Sao Đen (#290..#295) -> (#289..#294), đổi thưởng 1★ (#289), hoặc 99 #296 + 1 #297.
 *  - cmd=106: Ghép 7 viên Namếc (#389..#394) -> (#388..#393), hoặc 99 #384 + 1 #297.
 */
public final class DragonBallFusionManager {
    public static final int REQUIRED_BALLS_PER_MERGE = 7, REQUIRED_SHARDS_PER_MERGE = 99;
    public static final long REGULAR_GOLD_COST = 500_000L, REGULAR_GEM_COST = 5L, SHARD_GOLD_COST = 1_000_000L, SHARD_GEM_COST = 10L;
    public static final int ITEM_BLACK_STAR_SHARD = 296, ITEM_MAGIC_WATER = 297, ITEM_NAMEK_SHARD = 384;

    private static final class SeriesSlotState { int slot0Tpl = -1, targetStar = 1; boolean hasWater = false; }
    private static final class FusionSession {
        int regularTplId = -1;
        final SeriesSlotState blackStar = new SeriesSlotState(), namek = new SeriesSlotState();
    }

    private static final ConcurrentHashMap<Integer, FusionSession> SESSIONS = new ConcurrentHashMap<>();
    private DragonBallFusionManager() {}
    private static FusionSession session(PlayerAccount p) { return SESSIONS.computeIfAbsent(p.playerId, k -> new FusionSession()); }
    public static void clearSession(int playerId) { SESSIONS.remove(playerId); }

    // ==================== CMD 66: GHÉP NGỌC RỒNG THƯỜNG ====================
    public static void openRegularFusionUi(PlayerAccount p) {
        if (p == null) return;
        FusionSession s = session(p);
        synchronized (p) { s.regularTplId = -1; }
        PacketWriter.sendBagItems(p.conn, p); PacketWriter.send(p.conn, 66, out -> out.writeByte(3));
        sendRegularPreview(p, s);
    }

    public static void handleCmd66(PlayerAccount p, DataInputStream in) throws IOException {
        if (!FeatureFlags.ENABLE_SHENRON || p == null || PlayerTradeManager.rejectIfTrading(p)) return;
        FusionSession s = session(p);
        byte sub = in.readByte();
        if (sub == 0) {
            int bagIdx = in.readInt(); String err = null;
            synchronized (p) {
                PlayerAccount.ItemInst it = getBagItem(p, bagIdx);
                if (it == null) return;
                if (it.templateId == 182 || it.templateId == 228 || it.templateId == 282) err = "Ngọc Rồng 1 sao đã ở cấp cao nhất, không thể ghép lên nữa!";
                else if (nextHigherBallId66(it.templateId) <= 0) err = "Hãy chọn Ngọc Rồng từ 2 sao đến 7 sao để ghép lên sao cao hơn!";
                else s.regularTplId = it.templateId;
            }
            if (err != null) PacketWriter.sendToast(p.conn, err); else sendRegularPreview(p, s);
        } else if (sub == 2) {
            synchronized (p) { s.regularTplId = -1; }
            sendRegularPreview(p, s);
        } else if (sub == 1 || sub == 3) {
            executeRegularMerge(p, s, sub == 3, (in.available() >= 4) ? in.readInt() : 0);
        }
    }

    static int nextHigherBallId66(int tplId) {
        return ((tplId >= 183 && tplId <= 188) || (tplId >= 229 && tplId <= 234) || (tplId >= 283 && tplId <= 288)) ? (tplId - 1) : -1;
    }

    private static void sendRegularPreview(PlayerAccount p, FusionSession s) {
        int matId, owned, outId;
        synchronized (p) {
            matId = s.regularTplId; outId = nextHigherBallId66(matId);
            owned = (outId > 0) ? p.countItemInBag(matId) : 0;
            if (owned <= 0) { s.regularTplId = -1; matId = -1; outId = -1; }
        }
        final PlayerAccount.ItemInst mat = (outId > 0) ? new PlayerAccount.ItemInst(matId, owned) : null;
        final PlayerAccount.ItemInst res = (outId > 0) ? new PlayerAccount.ItemInst(outId, 1) : null;
        PacketWriter.send(p.conn, 66, out -> {
            out.writeByte(0); PacketWriter.writeItem(out, mat); PacketWriter.writeItem(out, res);
            out.writeInt(mat != null ? REQUIRED_BALLS_PER_MERGE : 0); out.writeInt(mat != null ? 1 : 0);
            out.writeInt(mat != null ? (int) REGULAR_GOLD_COST : 0); out.writeInt(mat != null ? (int) REGULAR_GEM_COST : 0);
        });
    }

    private static void executeRegularMerge(PlayerAccount p, FusionSession s, boolean mergeAll, int payType) {
        if (payType != 0 && payType != 1) return;
        int outId = -1; int[] timesOut = new int[1]; String err;
        synchronized (p) {
            int tplId = s.regularTplId; outId = nextHigherBallId66(tplId);
            if (outId <= 0) err = "Hãy đặt Ngọc Rồng 2→7 sao vào ô Nguyên liệu trước!";
            else {
                err = mergeSevenBallsLocked(p, tplId, outId, mergeAll, payType, timesOut);
                if (err == null && p.countItemInBag(tplId) <= 0) s.regularTplId = -1;
            }
        }
        if (err != null) { PacketWriter.sendToast(p.conn, err); return; }
        p.saveNow();
        DataMain.ItemTemplateDef outTpl = DataMain.ITEMS.get(outId);
        PacketWriter.send(p.conn, 66, out -> out.writeByte(1));
        syncBagCurrencies(p); sendRegularPreview(p, s);
        PacketWriter.sendToast(p.conn, "Ghép thành công " + timesOut[0] + "x " + (outTpl != null ? outTpl.name : ("#" + outId)) + "!");
    }

    // ==================== CMD 97 & CMD 106: SAO ĐEN & NAMẾC ====================
    public static void openBlackStarFusionUi(PlayerAccount p) { openSeriesUi(p, 97, session(p).blackStar, true); }
    public static void openNamekFusionUi(PlayerAccount p) { openSeriesUi(p, 106, session(p).namek, false); }

    private static void openSeriesUi(PlayerAccount p, int cmd, SeriesSlotState st, boolean isBlackStar) {
        if (p == null) return;
        synchronized (p) { st.slot0Tpl = -1; st.hasWater = false; }
        PacketWriter.sendBagItems(p.conn, p); PacketWriter.send(p.conn, cmd, out -> out.writeByte(3));
        sendSeriesPreview(p, cmd, st, isBlackStar);
    }

    public static void handleCmd97(PlayerAccount p, DataInputStream in) throws IOException {
        if (FeatureFlags.ENABLE_SHENRON && p != null) handleSeriesCmd(p, 97, session(p).blackStar, true, in);
    }

    public static void handleCmd106(PlayerAccount p, DataInputStream in) throws IOException {
        if (FeatureFlags.ENABLE_SHENRON && p != null) handleSeriesCmd(p, 106, session(p).namek, false, in);
    }

    private static void handleSeriesCmd(PlayerAccount p, int cmd, SeriesSlotState st, boolean isBlackStar, DataInputStream in) throws IOException {
        if (PlayerTradeManager.rejectIfTrading(p)) return;
        byte sub = in.readByte();
        int shardId = isBlackStar ? ITEM_BLACK_STAR_SHARD : ITEM_NAMEK_SHARD;
        int minBall = isBlackStar ? 289 : 389, maxBall = isBlackStar ? 295 : 394;
        if (sub == 0) {
            int bagIdx = in.readInt(); String err = null;
            synchronized (p) {
                PlayerAccount.ItemInst it = getBagItem(p, bagIdx);
                if (it == null) return;
                if (it.templateId == shardId || (it.templateId >= minBall && it.templateId <= maxBall)) st.slot0Tpl = it.templateId;
                else if (it.templateId == ITEM_MAGIC_WATER) st.hasWater = true;
                else err = "Vật phẩm không phù hợp bảng ghép này!";
            }
            if (err != null) PacketWriter.sendToast(p.conn, err); else sendSeriesPreview(p, cmd, st, isBlackStar);
        } else if (sub == 1) {
            int slot = in.readInt();
            synchronized (p) {
                if (slot == 0) st.slot0Tpl = -1;
                else if (slot == 1) st.hasWater = false;
                else if (slot == 2) st.targetStar = (st.targetStar % 7) + 1;
            }
            sendSeriesPreview(p, cmd, st, isBlackStar);
        } else if (sub == 2) {
            synchronized (p) { st.targetStar = (st.targetStar % 7) + 1; }
            sendSeriesPreview(p, cmd, st, isBlackStar);
        } else if (sub == 3 || sub == 4) {
            executeSeriesFusion(p, cmd, st, isBlackStar, sub == 4, (in.available() >= 4) ? in.readInt() : 0);
        }
    }

    private static void sendSeriesPreview(PlayerAccount p, int cmd, SeriesSlotState st, boolean isBlackStar) {
        int slot0, owned0, ownedWater, targetStar;
        synchronized (p) {
            slot0 = st.slot0Tpl; owned0 = slot0 > 0 ? p.countItemInBag(slot0) : 0;
            if (owned0 <= 0) { st.slot0Tpl = -1; slot0 = -1; }
            ownedWater = st.hasWater ? p.countItemInBag(ITEM_MAGIC_WATER) : 0;
            if (ownedWater <= 0) st.hasWater = false;
            targetStar = st.targetStar;
        }
        int base = isBlackStar ? 288 : 387, minUp = isBlackStar ? 290 : 389, maxUp = isBlackStar ? 295 : 394;
        PlayerAccount.ItemInst i0 = slot0 > 0 ? new PlayerAccount.ItemInst(slot0, owned0) : null;
        PlayerAccount.ItemInst i1 = ownedWater > 0 ? new PlayerAccount.ItemInst(ITEM_MAGIC_WATER, ownedWater) : null;
        int outId = (isBlackStar && slot0 == 289) ? 174 : ((slot0 >= minUp && slot0 <= maxUp) ? (slot0 - 1) : (base + targetStar));
        PlayerAccount.ItemInst i2 = new PlayerAccount.ItemInst(outId, (isBlackStar && slot0 == 289) ? 20 : 1);
        String g = (slot0 >= minUp && slot0 <= maxUp) ? (owned0 + "/7 viên -> Lên " + (slot0 - base - 1) + "★")
            : ((isBlackStar && slot0 == 289) ? "Đổi 1 viên 1★ -> +10M Vàng & +20 Ngọc" : (owned0 + "/99 Mảnh vỡ"));
        String h = (isBlackStar && slot0 == 289) ? "Miễn phí" : ((slot0 >= minUp && slot0 <= maxUp) ? "Phí: 500.000 Vàng" : ("Nước phép: " + ownedWater + "/1"));
        PacketWriter.send(p.conn, cmd, out -> {
            out.writeByte(0); PacketWriter.writeItem(out, i0); PacketWriter.writeItem(out, i1); PacketWriter.writeItem(out, i2);
            out.writeUTF(g); out.writeUTF(h);
        });
    }

    private static void executeSeriesFusion(PlayerAccount p, int cmd, SeriesSlotState st, boolean isBlackStar, boolean mergeAll, int payType) {
        if (payType != 0 && payType != 1) return;
        String toastMsg = null, err = null;
        synchronized (p) {
            int slot0 = st.slot0Tpl, minUp = isBlackStar ? 290 : 389, maxUp = isBlackStar ? 295 : 394;
            int shardId = isBlackStar ? ITEM_BLACK_STAR_SHARD : ITEM_NAMEK_SHARD;
            String[] costErr = new String[1];
            if (isBlackStar && slot0 == 289) {
                int owned = p.countItemInBag(289), times = mergeAll ? owned : 1;
                if (times <= 0 || !p.consumeItemFromBag(289, times)) err = "Không có Ngọc Rồng Sao Đen 1 sao!";
                else {
                    p.gold = MailboxManager.safeAdd(p.gold, (long) times * 10_000_000L);
                    p.gem = MailboxManager.safeAdd(p.gem, (long) times * 20L);
                    if (p.countItemInBag(289) <= 0) st.slot0Tpl = -1;
                    toastMsg = "Đổi thưởng " + times + "x Sao Đen 1★ thành công: +" + (times * 10) + "M Vàng & +" + (times * 20) + " Ngọc!";
                }
            } else if (slot0 >= minUp && slot0 <= maxUp) {
                int outId = slot0 - 1; int[] timesOut = new int[1];
                err = mergeSevenBallsLocked(p, slot0, outId, mergeAll, payType, timesOut);
                if (err == null) {
                    if (p.countItemInBag(slot0) <= 0) st.slot0Tpl = -1;
                    DataMain.ItemTemplateDef outTpl = DataMain.ITEMS.get(outId);
                    toastMsg = "Ghép thành công " + timesOut[0] + "x " + (outTpl != null ? outTpl.name : ("#" + outId)) + "!";
                }
            } else {
                int outId = (isBlackStar ? 288 : 387) + Math.max(1, Math.min(7, st.targetStar));
                int shards = p.countItemInBag(shardId), waters = p.countItemInBag(ITEM_MAGIC_WATER);
                if (slot0 != shardId || !st.hasWater) err = "Hãy đặt đủ Mảnh vỡ và Bình nước phép (hoặc 7 viên cùng sao)!";
                else if (shards < REQUIRED_SHARDS_PER_MERGE || waters < 1) err = "Cần đủ 99 Mảnh vỡ + 1 Bình nước phép!";
                else {
                    int times = computeMergeTimes(p, Math.min(shards / REQUIRED_SHARDS_PER_MERGE, waters), mergeAll, payType, SHARD_GOLD_COST, SHARD_GEM_COST, costErr);
                    if (times <= 0) err = costErr[0];
                    else {
                        int inspS = inspectConsume(p, shardId, times * REQUIRED_SHARDS_PER_MERGE), inspW = inspectConsume(p, ITEM_MAGIC_WATER, times);
                        boolean locked = inspS >= 0 && inspW >= 0 && (((inspS | inspW) & 1) != 0);
                        int freed = (inspS >= 0 && inspW >= 0) ? ((inspS >>> 1) + (inspW >>> 1)) : 0;
                        if (inspS < 0 || inspW < 0 || !canFitResult(p, outId, times, locked, freed)) err = "Hành trang đã đầy!";
                        else {
                            consumeExact(p, shardId, times * REQUIRED_SHARDS_PER_MERGE); consumeExact(p, ITEM_MAGIC_WATER, times);
                            deductCost(p, times, payType, SHARD_GOLD_COST, SHARD_GEM_COST);
                            PlayerAccount.ItemInst res = new PlayerAccount.ItemInst(outId, times); res.locked = locked;
                            p.addItemToBag(res);
                            if (p.countItemInBag(shardId) <= 0) st.slot0Tpl = -1;
                            if (p.countItemInBag(ITEM_MAGIC_WATER) <= 0) st.hasWater = false;
                            DataMain.ItemTemplateDef outTpl = DataMain.ITEMS.get(outId);
                            toastMsg = "Ghép thành công " + times + "x " + (outTpl != null ? outTpl.name : ("#" + outId)) + "!";
                        }
                    }
                }
            }
        }
        if (err != null) { PacketWriter.sendToast(p.conn, err); return; }
        p.saveNow();
        PacketWriter.send(p.conn, cmd, out -> out.writeByte(1));
        syncBagCurrencies(p); sendSeriesPreview(p, cmd, st, isBlackStar);
        PacketWriter.sendToast(p.conn, toastMsg);
    }

    private static String mergeSevenBallsLocked(PlayerAccount p, int tplId, int outId, boolean mergeAll, int payType, int[] timesOut) {
        int owned = p.countItemInBag(tplId);
        if (owned < REQUIRED_BALLS_PER_MERGE) return "Cần đủ 7 viên cùng loại để ghép (hiện có " + owned + "/7)!";
        String[] costErr = new String[1];
        int times = computeMergeTimes(p, owned / REQUIRED_BALLS_PER_MERGE, mergeAll, payType, REGULAR_GOLD_COST, REGULAR_GEM_COST, costErr);
        if (times <= 0) return costErr[0];
        int insp = inspectConsume(p, tplId, times * REQUIRED_BALLS_PER_MERGE);
        boolean locked = insp >= 0 && (insp & 1) != 0;
        int freed = insp >= 0 ? (insp >>> 1) : 0;
        if (insp < 0 || !canFitResult(p, outId, times, locked, freed)) return "Hành trang đã đầy, không đủ chỗ chứa Ngọc Rồng mới!";
        consumeExact(p, tplId, times * REQUIRED_BALLS_PER_MERGE);
        deductCost(p, times, payType, REGULAR_GOLD_COST, REGULAR_GEM_COST);
        PlayerAccount.ItemInst res = new PlayerAccount.ItemInst(outId, times);
        res.locked = locked;
        p.addItemToBag(res);
        timesOut[0] = times;
        return null;
    }

    private static void syncBagCurrencies(PlayerAccount p) {
        PacketWriter.sendBagItems(p.conn, p); PacketWriter.sendItemShortcuts(p.conn, p); PacketWriter.sendCurrencies(p.conn, p);
    }

    private static int inspectConsume(PlayerAccount p, int tplId, int needed) {
        int rem = needed, freed = 0; boolean locked = false;
        for (PlayerAccount.ItemInst it : p.bagItems) {
            if (rem <= 0) break;
            if (it != null && it.templateId == tplId && it.quantity > 0) {
                if (it.locked) locked = true;
                int take = Math.min(rem, it.quantity); rem -= take;
                if (take >= it.quantity) freed++;
            }
        }
        return rem > 0 ? -1 : ((freed << 1) | (locked ? 1 : 0));
    }

    private static void consumeExact(PlayerAccount p, int tplId, int needed) {
        int rem = needed;
        for (int i = 0; i < p.bagItems.length && rem > 0; i++) {
            PlayerAccount.ItemInst it = p.bagItems[i];
            if (it != null && it.templateId == tplId && it.quantity > 0) {
                int take = Math.min(rem, it.quantity); it.quantity -= take; rem -= take;
                if (it.quantity <= 0) p.bagItems[i] = null;
            }
        }
    }

    private static boolean canFitResult(PlayerAccount p, int outId, int qty, boolean locked, int freedSlots) {
        if (freedSlots > 0) return true;
        DataMain.ItemTemplateDef tpl = DataMain.ITEMS.get(outId);
        boolean isEquip = tpl != null && ((tpl.type >= 1 && tpl.type <= 6) || tpl.type == 17 || tpl.type == 27 || tpl.type == 34);
        boolean stackable = tpl != null && !isEquip && (tpl.isUpToUp || tpl.type == 14 || tpl.type == 18 || tpl.type == 19 || tpl.type == 31 || tpl.type == 10 || tpl.type == 12 || tpl.type == 75 || tpl.type == 7 || tpl.type == 8 || tpl.type == 33 || tpl.type == 22 || tpl.type == 26 || tpl.type == 39 || tpl.type == 41 || tpl.type == 47 || tpl.type == 15);
        if (stackable) for (PlayerAccount.ItemInst cur : p.bagItems)
            if (cur != null && cur.templateId == outId && cur.locked == locked && (long) cur.quantity + qty <= Integer.MAX_VALUE) return true;
        for (PlayerAccount.ItemInst cur : p.bagItems) if (cur == null) return true;
        return false;
    }

    private static int computeMergeTimes(PlayerAccount p, int maxMat, boolean mergeAll, int payType, long gCost, long gemCost, String[] errOut) {
        int times = mergeAll ? maxMat : 1;
        long unit = (payType == 0) ? gCost : gemCost, bal = (payType == 0) ? p.gold : p.gem;
        if (bal < unit) { errOut[0] = payType == 0 ? ("Không đủ " + String.format("%,d", gCost) + " Vàng!") : ("Không đủ " + gemCost + " Ngọc!"); return 0; }
        return mergeAll ? (int) Math.min(times, bal / unit) : times;
    }

    private static void deductCost(PlayerAccount p, int times, int payType, long gCost, long gemCost) {
        if (payType == 0) p.gold -= (long) times * gCost; else p.gem -= (long) times * gemCost;
    }

    private static PlayerAccount.ItemInst getBagItem(PlayerAccount p, int bagIdx) {
        return (bagIdx >= 0 && bagIdx < p.bagItems.length) ? p.bagItems[bagIdx] : null;
    }
}
