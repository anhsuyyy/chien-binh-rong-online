package tlr.server;

import java.io.DataInputStream;
import java.io.IOException;
import java.util.*;

/**
 * Hệ thống Phúc Lợi 4 Tab (<= 390 dòng):
 *  - Online ngày (cmd=75), Mốc nạp (cmd=39), Điểm danh 7 ngày (cmd=59), Giftcode (cmd=44).
 *  - Gửi kèm sub=1 sau sub=0 để ady.cd/ce/cg gọi ye.az() làm mới giao diện ngay lập tức.
 */
public final class WelfareManager {
    public static final int CMD_ONLINE = 75;
    public static final int CMD_RECHARGE = 39;
    public static final int CMD_ATTENDANCE = 59;
    public static final int CMD_GIFTCODE = 44;
    private static volatile long lastTickAtMs = 0L;

    private WelfareManager() {}

    static final class TierDef {
        final int id; final long reqValue; final int[][] rawRewards;
        TierDef(int id, long reqValue, int[][] rawRewards) {
            this.id = id; this.reqValue = reqValue; this.rawRewards = rawRewards;
        }
    }

    static final class TierView {
        final int id; final String title; final List<PlayerAccount.ItemInst> items; final byte status;
        TierView(int id, String title, List<PlayerAccount.ItemInst> items, byte status) {
            this.id = id; this.title = title; this.items = items; this.status = status;
        }
    }

    static final List<TierDef> ONLINE_TIERS = List.of(
        new TierDef(1, 15,  new int[][]{{170, 100_000, 0},   {174, 10, 0},  {317, 1, 1}}),
        new TierDef(2, 30,  new int[][]{{170, 200_000, 0},   {174, 15, 0},  {318, 1, 1}}),
        new TierDef(3, 60,  new int[][]{{170, 350_000, 0},   {174, 25, 0},  {320, 1, 1}}),
        new TierDef(4, 120, new int[][]{{170, 500_000, 0},   {174, 40, 0},  {308, 1, 1}}),
        new TierDef(5, 180, new int[][]{{170, 750_000, 0},   {174, 60, 0},  {317, 2, 1}, {318, 2, 1}}),
        new TierDef(6, 240, new int[][]{{170, 1_000_000, 0}, {174, 100, 0}, {239, 1, 1}})
    );

    static final List<TierDef> RECHARGE_TIERS = List.of(
        new TierDef(1, 50_000L,    new int[][]{{170, 1_000_000, 0},  {174, 100, 0},   {320, 2, 1}}),
        new TierDef(2, 200_000L,   new int[][]{{170, 3_000_000, 0},  {174, 300, 0},   {239, 1, 1}}),
        new TierDef(3, 500_000L,   new int[][]{{170, 6_000_000, 0},  {174, 700, 0},   {239, 2, 1}}),
        new TierDef(4, 1_000_000L, new int[][]{{170, 12_000_000, 0}, {174, 1_500, 0}, {239, 3, 1}, {320, 3, 1}}),
        new TierDef(5, 2_000_000L, new int[][]{{170, 25_000_000, 0}, {174, 3_500, 0}, {239, 5, 1}, {317, 5, 1}})
    );

    static final List<TierDef> ATTENDANCE_TIERS = List.of(
        new TierDef(1, 1, new int[][]{{170, 200_000, 0},   {174, 20, 0},  {317, 1, 1}}),
        new TierDef(2, 2, new int[][]{{170, 300_000, 0},   {174, 30, 0},  {318, 1, 1}}),
        new TierDef(3, 3, new int[][]{{170, 400_000, 0},   {174, 40, 0},  {308, 1, 1}}),
        new TierDef(4, 4, new int[][]{{170, 500_000, 0},   {174, 50, 0},  {320, 1, 1}}),
        new TierDef(5, 5, new int[][]{{170, 700_000, 0},   {174, 70, 0},  {317, 2, 1}, {318, 2, 1}}),
        new TierDef(6, 6, new int[][]{{170, 1_000_000, 0}, {174, 100, 0}, {320, 2, 1}, {308, 2, 1}}),
        new TierDef(7, 7, new int[][]{{170, 2_000_000, 0}, {174, 200, 0}, {239, 1, 1}})
    );

    public static void onPlayerOnline(PlayerAccount p) { onPlayerOnlineAt(p, System.currentTimeMillis()); }
    public static void onPlayerOffline(PlayerAccount p) { onPlayerOfflineAt(p, System.currentTimeMillis()); }

    static void onPlayerOnlineAt(PlayerAccount p, long nowMs) {
        if (!FeatureFlags.ENABLE_WELFARE || p == null || !p.hasCharacter) return;
        WelfareDataStore.ensureGiftcodesLoaded();
        WelfareDataStore.PlayerWelfareState st = WelfareDataStore.getOrLoadState(p.playerId, nowMs);
        synchronized (st) { accumulateOnlineTimeLocked(st, nowMs); st.lastOnlineTickMs = nowMs; }
        sendTierPacket(p, CMD_ATTENDANCE, buildAttendanceViews(p.playerId, nowMs), true);
        sendTierPacket(p, CMD_ONLINE, buildOnlineViews(p.playerId, nowMs), true);
        sendTierPacket(p, CMD_RECHARGE, buildRechargeViews(p.playerId, nowMs), true);
        sendGiftcodeList(p, nowMs);
    }

    static void onPlayerOfflineAt(PlayerAccount p, long nowMs) {
        if (!FeatureFlags.ENABLE_WELFARE || p == null || !p.hasCharacter) return;
        WelfareDataStore.PlayerWelfareState st = WelfareDataStore.getOrLoadState(p.playerId, nowMs);
        synchronized (st) { accumulateOnlineTimeLocked(st, nowMs); st.lastOnlineTickMs = 0L; }
        WelfareDataStore.savePlayerStateNow(st);
    }

    public static void tick(long nowMs) {
        if (!FeatureFlags.ENABLE_WELFARE || (nowMs - lastTickAtMs) < 5_000L) return;
        lastTickAtMs = nowMs;
        for (PlayerAccount online : TlrServerMain.getOnlinePlayers()) {
            if (online == null || !online.hasCharacter || online.isBoss) continue;
            WelfareDataStore.PlayerWelfareState st = WelfareDataStore.getOrLoadState(online.playerId, nowMs);
            synchronized (st) { accumulateOnlineTimeLocked(st, nowMs); }
        }
        WelfareDataStore.flushDirtyStatesIfDue(nowMs, false);
    }

    private static void accumulateOnlineTimeLocked(WelfareDataStore.PlayerWelfareState st, long nowMs) {
        WelfareDataStore.ensureDayReset(st, nowMs);
        if (st.lastOnlineTickMs > 0L && nowMs > st.lastOnlineTickMs) {
            long addSec = Math.min(3600L, (nowMs - st.lastOnlineTickMs) / 1000L);
            if (addSec > 0L) { st.onlineSecondsToday += addSec; st.dirty = true; st.lastOnlineTickMs += addSec * 1000L; }
        } else if (st.lastOnlineTickMs <= 0L) st.lastOnlineTickMs = nowMs;
    }

    public static void handleOnlinePacket(PlayerAccount p, DataInputStream in) throws IOException { handleOnlinePacketAt(p, in, System.currentTimeMillis()); }
    public static void handleRechargePacket(PlayerAccount p, DataInputStream in) throws IOException { handleRechargePacketAt(p, in, System.currentTimeMillis()); }
    public static void handleAttendancePacket(PlayerAccount p, DataInputStream in) throws IOException { handleAttendancePacketAt(p, in, System.currentTimeMillis()); }
    public static void handleGiftcodePacket(PlayerAccount p, DataInputStream in) throws IOException { handleGiftcodePacketAt(p, in, System.currentTimeMillis()); }

    static void handleOnlinePacketAt(PlayerAccount p, DataInputStream in, long nowMs) throws IOException {
        if (!FeatureFlags.ENABLE_WELFARE || p == null || !p.hasCharacter || in == null) return;
        byte sub = in.readByte();
        if (sub == 0) {
            WelfareDataStore.PlayerWelfareState st = WelfareDataStore.getOrLoadState(p.playerId, nowMs);
            synchronized (st) { accumulateOnlineTimeLocked(st, nowMs); }
            sendTierPacket(p, CMD_ONLINE, buildOnlineViews(p.playerId, nowMs), true);
        } else if (sub == 1) claimOnlineTierAt(p, in.readInt(), nowMs);
    }

    private static void claimOnlineTierAt(PlayerAccount p, int tierId, long nowMs) {
        TierDef tier = findTier(ONLINE_TIERS, tierId);
        if (tier == null) return;
        WelfareDataStore.PlayerWelfareState st = WelfareDataStore.getOrLoadState(p.playerId, nowMs);
        String err = null;
        synchronized (st) {
            accumulateOnlineTimeLocked(st, nowMs);
            if (st.claimedOnlineIds.contains(tierId)) err = "Bạn đã nhận mốc Online này rồi!";
            else if (st.onlineSecondsToday < tier.reqValue * 60L) err = "Chưa đủ thời gian Online (" + tier.reqValue + " phút)!";
            else { st.claimedOnlineIds.add(tierId); st.dirty = true; }
        }
        if (err != null) { toast(p, err); return; }
        WelfareDataStore.savePlayerStateNow(st);
        if (!grantRewardItems(p, buildItems(tier.rawRewards))) {
            synchronized (st) { if (st.claimedOnlineIds.remove(tierId)) st.dirty = true; }
            WelfareDataStore.savePlayerStateNow(st);
            toast(p, "Hành trang không đủ chỗ trống!"); return;
        }
        sendTierPacket(p, CMD_ONLINE, buildOnlineViews(p.playerId, nowMs), true);
        toast(p, "Đã nhận quà Online " + tier.reqValue + " phút!");
    }

    static void handleRechargePacketAt(PlayerAccount p, DataInputStream in, long nowMs) throws IOException {
        if (!FeatureFlags.ENABLE_WELFARE || p == null || !p.hasCharacter || in == null) return;
        byte sub = in.readByte();
        if (sub == 0) sendTierPacket(p, CMD_RECHARGE, buildRechargeViews(p.playerId, nowMs), true);
        else if (sub == 1) claimRechargeTierAt(p, in.readInt(), nowMs);
    }

    private static void claimRechargeTierAt(PlayerAccount p, int tierId, long nowMs) {
        TierDef tier = findTier(RECHARGE_TIERS, tierId);
        if (tier == null) return;
        WelfareDataStore.PlayerWelfareState st = WelfareDataStore.getOrLoadState(p.playerId, nowMs);
        String err = null;
        synchronized (st) {
            if (st.claimedRechargeIds.contains(tierId)) err = "Bạn đã nhận mốc nạp này rồi!";
            else if (st.totalRechargedVnd < tier.reqValue) err = "Chưa đạt mốc nạp " + InGameRankingManager.formatVnNumber(tier.reqValue) + "đ!";
            else { st.claimedRechargeIds.add(tierId); st.dirty = true; }
        }
        if (err != null) { toast(p, err); return; }
        WelfareDataStore.savePlayerStateNow(st);
        if (!grantRewardItems(p, buildItems(tier.rawRewards))) {
            synchronized (st) { if (st.claimedRechargeIds.remove(tierId)) st.dirty = true; }
            WelfareDataStore.savePlayerStateNow(st);
            toast(p, "Hành trang không đủ chỗ trống!"); return;
        }
        sendTierPacket(p, CMD_RECHARGE, buildRechargeViews(p.playerId, nowMs), true);
        toast(p, "Đã nhận quà Mốc nạp " + InGameRankingManager.formatVnNumber(tier.reqValue) + "đ!");
    }

    public static void addRechargeVnd(PlayerAccount p, long amountVnd) { addRechargeVndAt(p, amountVnd, System.currentTimeMillis()); }

    static void addRechargeVndAt(PlayerAccount p, long amountVnd, long nowMs) {
        if (!FeatureFlags.ENABLE_WELFARE || p == null || !p.hasCharacter || amountVnd <= 0L) return;
        WelfareDataStore.PlayerWelfareState st = WelfareDataStore.getOrLoadState(p.playerId, nowMs);
        synchronized (st) { st.totalRechargedVnd = MailboxManager.safeAdd(st.totalRechargedVnd, amountVnd); st.dirty = true; }
        WelfareDataStore.savePlayerStateNow(st);
        sendTierPacket(p, CMD_RECHARGE, buildRechargeViews(p.playerId, nowMs), true);
    }

    static void handleAttendancePacketAt(PlayerAccount p, DataInputStream in, long nowMs) throws IOException {
        if (!FeatureFlags.ENABLE_WELFARE || p == null || !p.hasCharacter || in == null) return;
        if (in.readByte() != 0) return;
        int dayId = in.readInt();
        TierDef tier = findTier(ATTENDANCE_TIERS, dayId);
        if (tier == null) return;
        WelfareDataStore.PlayerWelfareState st = WelfareDataStore.getOrLoadState(p.playerId, nowMs);
        String today = WelfareDataStore.todayVnDate(nowMs), err = null, prevDate = "";
        int prevDay = 0;
        synchronized (st) {
            WelfareDataStore.ensureDayReset(st, nowMs);
            if (today.equals(st.lastAttendanceDate)) err = "Hôm nay bạn đã điểm danh rồi!";
            else if (dayId != st.attendanceCycleDay + 1) err = "Hãy điểm danh theo đúng thứ tự Ngày " + (st.attendanceCycleDay + 1) + "!";
            else {
                prevDay = st.attendanceCycleDay; prevDate = st.lastAttendanceDate;
                st.attendanceCycleDay = dayId; st.lastAttendanceDate = today; st.dirty = true;
            }
        }
        if (err != null) { toast(p, err); return; }
        WelfareDataStore.savePlayerStateNow(st);
        if (!grantRewardItems(p, buildItems(tier.rawRewards))) {
            synchronized (st) {
                if (st.attendanceCycleDay == dayId && today.equals(st.lastAttendanceDate)) {
                    st.attendanceCycleDay = prevDay; st.lastAttendanceDate = prevDate; st.dirty = true;
                }
            }
            WelfareDataStore.savePlayerStateNow(st);
            toast(p, "Hành trang không đủ chỗ trống!"); return;
        }
        sendTierPacket(p, CMD_ATTENDANCE, buildAttendanceViews(p.playerId, nowMs), true);
        toast(p, "Điểm danh Ngày " + dayId + " thành công!");
    }

    static void handleGiftcodePacketAt(PlayerAccount p, DataInputStream in, long nowMs) throws IOException {
        if (!FeatureFlags.ENABLE_WELFARE || p == null || !p.hasCharacter || in == null) return;
        WelfareDataStore.ensureGiftcodesLoaded();
        byte sub = in.readByte();
        if (sub == 0) sendGiftcodeList(p, nowMs);
        else if (sub == 1) redeemGiftcodeAt(p, in.readUTF(), nowMs);
    }

    private static void redeemGiftcodeAt(PlayerAccount p, String rawCode, long nowMs) {
        String code = rawCode == null ? "" : rawCode.trim().toUpperCase(Locale.ROOT);
        if (code.isEmpty()) { toast(p, "Vui lòng nhập mã quà tặng!"); return; }
        WelfareDataStore.PlayerWelfareState st = WelfareDataStore.getOrLoadState(p.playerId, nowMs);
        String err = null;
        List<PlayerAccount.ItemInst> rewards = null;
        synchronized (WelfareDataStore.WELFARE_LOCK) {
            synchronized (st) {
                WelfareDataStore.GiftcodeDef def = WelfareDataStore.GIFTCODES.get(code);
                if (def == null) err = "Mã quà tặng không tồn tại!";
                else if (def.expireAtMs > 0L && nowMs >= def.expireAtMs) err = "Mã quà tặng đã hết hạn!";
                else if (def.maxUses > 0 && def.usedCount >= def.maxUses) err = "Mã quà tặng đã hết lượt sử dụng!";
                else if (st.redeemedGiftcodes.contains(code)) err = "Bạn đã sử dụng mã này rồi!";
                else {
                    rewards = new ArrayList<>(def.rewards.size());
                    for (WelfareDataStore.GiftRewardSpec s : def.rewards) {
                        if (DataMain.ITEMS.isEmpty() || DataMain.ITEMS.containsKey(s.templateId)) {
                            PlayerAccount.ItemInst it = new PlayerAccount.ItemInst(s.templateId, s.quantity);
                            boolean isCur = (s.templateId == MailboxManager.ITEM_GOLD || s.templateId == MailboxManager.ITEM_GEM);
                            it.locked = !isCur || s.locked;
                            rewards.add(it);
                        }
                    }
                    st.redeemedGiftcodes.add(code); st.dirty = true; def.usedCount++;
                }
            }
        }
        if (err != null) { toast(p, err); return; }
        WelfareDataStore.savePlayerStateNow(st); WelfareDataStore.saveGiftcodesNow();
        String toastMsg;
        if (grantRewardItems(p, rewards)) toastMsg = "Đổi mã " + code + " thành công!";
        else if (FeatureFlags.ENABLE_MAILBOX && MailboxManager.sendSystemMail(p.playerId, "Quà Mã Quà Tặng: " + code,
                "Hành trang đã đầy nên phần thưởng mã " + code + " được gửi qua Hòm thư.", rewards)) {
            toastMsg = "Hành trang đầy! Quà mã " + code + " đã được gửi vào Hòm thư!";
        } else {
            synchronized (WelfareDataStore.WELFARE_LOCK) {
                synchronized (st) {
                    if (st.redeemedGiftcodes.remove(code)) st.dirty = true;
                    WelfareDataStore.GiftcodeDef def = WelfareDataStore.GIFTCODES.get(code);
                    if (def != null) def.usedCount = Math.max(0, def.usedCount - 1);
                }
            }
            WelfareDataStore.savePlayerStateNow(st); WelfareDataStore.saveGiftcodesNow();
            toast(p, "Hành trang đã đầy, hãy dọn bớt chỗ trống để nhận mã!"); return;
        }
        sendGiftcodeList(p, nowMs); toast(p, toastMsg);
    }

    static boolean grantRewardItems(PlayerAccount p, List<PlayerAccount.ItemInst> rewards) {
        long goldAdd = 0L, gemAdd = 0L;
        List<PlayerAccount.ItemInst> bagItems = new ArrayList<>();
        for (PlayerAccount.ItemInst it : rewards) {
            if (it == null || it.templateId <= 0 || (!DataMain.ITEMS.isEmpty() && !DataMain.ITEMS.containsKey(it.templateId))) continue;
            int qty = Math.max(1, it.quantity);
            if (it.templateId == MailboxManager.ITEM_GOLD) goldAdd = MailboxManager.safeAdd(goldAdd, qty);
            else if (it.templateId == MailboxManager.ITEM_GEM) gemAdd = MailboxManager.safeAdd(gemAdd, qty);
            else { PlayerAccount.ItemInst clone = PlayerTradeExecutor.cloneItem(it, qty); clone.locked = true; bagItems.add(clone); }
        }
        synchronized (p) {
            if (!MailboxManager.canFitAllInBag(p, bagItems)) return false;
            p.gold = MailboxManager.safeAdd(p.gold, goldAdd); p.gem = MailboxManager.safeAdd(p.gem, gemAdd);
            for (PlayerAccount.ItemInst it : bagItems) p.addItemToBag(it);
        }
        PlayerSaveScheduler.requestUrgentSave(p);
        if (p.conn != null && p.conn.isConnected()) {
            PacketWriter.sendBagItems(p.conn, p); PacketWriter.sendCurrencies(p.conn, p); PacketWriter.sendItemShortcuts(p.conn, p);
        }
        return true;
    }

    static List<TierView> buildOnlineViews(int playerId, long nowMs) {
        WelfareDataStore.PlayerWelfareState st = WelfareDataStore.getOrLoadState(playerId, nowMs);
        long onlineSec;
        Set<Integer> claimed;
        synchronized (st) {
            WelfareDataStore.ensureDayReset(st, nowMs);
            onlineSec = st.onlineSecondsToday; claimed = new HashSet<>(st.claimedOnlineIds);
        }
        long curMin = onlineSec / 60L;
        List<TierView> views = new ArrayList<>(ONLINE_TIERS.size());
        for (TierDef t : ONLINE_TIERS) {
            byte stt = claimed.contains(t.id) ? (byte) 2 : (onlineSec >= t.reqValue * 60L ? (byte) 1 : (byte) 0);
            views.add(new TierView(t.id, "Online " + t.reqValue + " phút (" + Math.min(curMin, t.reqValue) + "/" + t.reqValue + "p)", buildItems(t.rawRewards), stt));
        }
        return views;
    }

    static List<TierView> buildRechargeViews(int playerId, long nowMs) {
        WelfareDataStore.PlayerWelfareState st = WelfareDataStore.getOrLoadState(playerId, nowMs);
        long totalRecharged;
        Set<Integer> claimed;
        synchronized (st) { totalRecharged = st.totalRechargedVnd; claimed = new HashSet<>(st.claimedRechargeIds); }
        List<TierView> views = new ArrayList<>(RECHARGE_TIERS.size());
        for (TierDef t : RECHARGE_TIERS) {
            byte stt = claimed.contains(t.id) ? (byte) 2 : (totalRecharged >= t.reqValue ? (byte) 1 : (byte) 0);
            String title = "Nạp " + InGameRankingManager.formatVnNumber(t.reqValue) + "đ ("
                + InGameRankingManager.formatVnNumber(Math.min(totalRecharged, t.reqValue)) + "/" + InGameRankingManager.formatVnNumber(t.reqValue) + ")";
            views.add(new TierView(t.id, title, buildItems(t.rawRewards), stt));
        }
        return views;
    }

    static List<TierView> buildAttendanceViews(int playerId, long nowMs) {
        WelfareDataStore.PlayerWelfareState st = WelfareDataStore.getOrLoadState(playerId, nowMs);
        boolean claimedToday;
        int cycleDay;
        synchronized (st) {
            WelfareDataStore.ensureDayReset(st, nowMs);
            claimedToday = WelfareDataStore.todayVnDate(nowMs).equals(st.lastAttendanceDate);
            cycleDay = st.attendanceCycleDay;
        }
        List<TierView> views = new ArrayList<>(ATTENDANCE_TIERS.size());
        for (TierDef t : ATTENDANCE_TIERS) {
            byte stt = (t.id <= cycleDay) ? (byte) 2 : ((!claimedToday && t.id == cycleDay + 1) ? (byte) 1 : (byte) 0);
            views.add(new TierView(t.id, "Điểm danh Ngày " + t.id, buildItems(t.rawRewards), stt));
        }
        return views;
    }

    private static void sendTierPacket(PlayerAccount p, int cmd, List<TierView> views, boolean sendSub0) {
        if (p == null || p.conn == null || !p.conn.isConnected()) return;
        if (sendSub0) {
            PacketWriter.send(p.conn, cmd, out -> {
                out.writeByte(0); out.writeByte(views.size());
                for (TierView v : views) {
                    out.writeInt(v.id); out.writeUTF(v.title); out.writeByte(v.items.size());
                    for (PlayerAccount.ItemInst it : v.items) PacketWriter.writeItem(out, it);
                    out.writeByte(v.status);
                }
            });
        }
        PacketWriter.send(p.conn, cmd, out -> {
            out.writeByte(1); out.writeByte(views.size());
            for (TierView v : views) { out.writeUTF(v.title); out.writeByte(v.status); }
        });
    }

    static void sendGiftcodeList(PlayerAccount p, long nowMs) {
        if (p == null || p.conn == null || !p.conn.isConnected()) return;
        WelfareDataStore.PlayerWelfareState st = WelfareDataStore.getOrLoadState(p.playerId, nowMs);
        List<Map.Entry<String, Boolean>> rows = new ArrayList<>();
        synchronized (WelfareDataStore.WELFARE_LOCK) {
            synchronized (st) {
                for (WelfareDataStore.GiftcodeDef d : WelfareDataStore.GIFTCODES.values()) {
                    if (d.isPublic && (d.expireAtMs <= 0L || nowMs < d.expireAtMs)) {
                        rows.add(new AbstractMap.SimpleImmutableEntry<>(d.code, st.redeemedGiftcodes.contains(d.code)));
                    }
                }
            }
        }
        PacketWriter.send(p.conn, CMD_GIFTCODE, out -> {
            out.writeByte(0); out.writeInt(rows.size());
            for (Map.Entry<String, Boolean> e : rows) { out.writeUTF(e.getKey()); out.writeBoolean(e.getValue()); }
        });
    }

    static List<PlayerAccount.ItemInst> buildItems(int[][] raw) {
        List<PlayerAccount.ItemInst> list = new ArrayList<>(raw.length);
        for (int[] r : raw) {
            if (!DataMain.ITEMS.isEmpty() && !DataMain.ITEMS.containsKey(r[0])) continue;
            PlayerAccount.ItemInst it = new PlayerAccount.ItemInst(r[0], r[1]); it.locked = (r[2] != 0); list.add(it);
        }
        return list;
    }

    private static TierDef findTier(List<TierDef> tiers, int id) {
        for (TierDef t : tiers) if (t.id == id) return t;
        return null;
    }

    private static void toast(PlayerAccount p, String msg) {
        if (p != null && p.conn != null && p.conn.isConnected() && msg != null && !msg.isEmpty()) PacketWriter.sendToast(p.conn, msg);
    }
}
