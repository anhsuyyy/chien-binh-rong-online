package tlr.server;

import java.util.*;

import static tlr.server.ClanDataStore.*;

/**
 * 5 Kỹ năng Bang nội tại (mở Lv.2/4/6/8/10, 4 bậc) & Cửa hàng Bang hội (cmd=61 shopId=6, <= 400 dòng):
 *  - Kỹ năng 1 (Lv.2): +5/10/15/20% TNSM đánh quái (opt 117)
 *  - Kỹ năng 2 (Lv.4): +3/6/9/12% HP tối đa (opt 41)
 *  - Kỹ năng 3 (Lv.6): +3/6/9/12% KI tối đa (opt 42)
 *  - Kỹ năng 4 (Lv.8): +3/5/8/10% Sức đánh (opt 43)
 *  - Kỹ năng 5 (Lv.10): +5/10/15/20% Vàng rơi (opt 118)
 */
public final class ClanSkillChestService {
    public static final int CLAN_SHOP_ID = 6;

    public static final int[] SKILL_REQ_CLAN_LV = {2, 4, 6, 8, 10};
    public static final int[] SKILL_OPT_IDS = {117, 41, 42, 43, 118};
    public static final String[] SKILL_NAMES = {
        "Tăng TNSM đánh quái", "Tăng HP tối đa", "Tăng KI tối đa", "Tăng Sức đánh", "Tăng Vàng rơi"
    };
    public static final int[][] SKILL_VALUES = {
        {0, 5, 10, 15, 20},
        {0, 3, 6, 9, 12},
        {0, 3, 6, 9, 12},
        {0, 3, 5, 8, 10},
        {0, 5, 10, 15, 20}
    };
    public static final long[] SKILL_TIER_COST = {0L, 50L, 150L, 350L, 700L};

    private static final int[] CLAN_SHOP_LOGOS = {302, 298, 299, 300, 301, 314, 313};
    private static final int[] CLAN_SHOP_LOGO_COSTS = {100, 200, 200, 250, 250, 300, 300};
    private static final int[] CLAN_SHOP_ITEMS = {193, 195, 207, 204, 205};
    private static final int[] CLAN_SHOP_ITEM_COSTS = {10, 25, 40, 120, 250};

    private ClanSkillChestService() {}

    /** Hook bất biến cho PlayerAccount.recalcStats: không lấy CLAN_LOCK (chống deadlock với synchronized(p)). */
    public static void accumulateClanSkillBonuses(PlayerAccount p, PlayerAccount.EquipBonus eb) {
        if (!FeatureFlags.ENABLE_CLAN_SYSTEM || p == null || eb == null || p.clanId <= 0) return;
        ClanRecord c = CLANS_BY_ID.get(p.clanId);
        if (c == null) return;
        int[] tiers = c.skillTiers;
        if (tiers == null || tiers.length < SKILL_COUNT) return;
        eb.expPct += SKILL_VALUES[0][clampTier(tiers[0])];
        eb.pctHp += SKILL_VALUES[1][clampTier(tiers[1])];
        eb.pctMp += SKILL_VALUES[2][clampTier(tiers[2])];
        eb.pctAtk += SKILL_VALUES[3][clampTier(tiers[3])];
        eb.goldPct += SKILL_VALUES[4][clampTier(tiers[4])];
    }

    private static int clampTier(int t) { return Math.max(0, Math.min(4, t)); }

    public static int logoIdFromItemTemplate(int tplId) {
        switch (tplId) {
            case 302: return 1; // Mầm xanh
            case 298: return 2; // Porunga
            case 299: return 3; // Hirudegarn
            case 300: return 4; // Cell Max
            case 301: return 5; // Oozaru
            case 314: return 6; // Cỏ 4 lá
            case 313: return 7; // BA
            default: return -1;
        }
    }

    static boolean isClanShopDistributableItem(int tplId) {
        return tplId == 204 || tplId == 205; // Rương báu vật xanh/tím mua từ Cửa hàng bang
    }

    static List<int[]> buildClanStatPairsLocked(ClanRecord c) {
        List<int[]> list = new ArrayList<>(SKILL_COUNT);
        for (int i = 0; i < SKILL_COUNT; i++) {
            int tier = clampTier(c.skills.get(i).level);
            if (tier > 0) list.add(new int[]{SKILL_OPT_IDS[i], SKILL_VALUES[i][tier]});
        }
        return list;
    }

    static List<Integer> getUnlockedSkillIdsLocked(ClanRecord c) {
        List<Integer> ids = new ArrayList<>(SKILL_COUNT);
        for (int i = 0; i < SKILL_COUNT; i++) {
            if (c.skills.get(i).level > 0) ids.add(c.skills.get(i).skillId);
        }
        return ids;
    }

    static boolean hasNextUnlockableSkillLocked(ClanRecord c) {
        for (int i = 0; i < SKILL_COUNT; i++) {
            if (c.skills.get(i).level <= 0) return true;
        }
        return false;
    }

    static String describeNextSkillLocked(ClanRecord c) {
        for (int i = 0; i < SKILL_COUNT; i++) {
            if (c.skills.get(i).level <= 0) {
                return SKILL_NAMES[i] + " (+" + SKILL_VALUES[i][1] + "%)\nYêu cầu: Bang Cấp " + SKILL_REQ_CLAN_LV[i] + " | Cần " + SKILL_TIER_COST[1] + " Cống hiến";
            }
        }
        return "Đã mở toàn bộ 5 kỹ năng bang!";
    }

    public static void unlockNextSkill(PlayerAccount actor) {
        if (!FeatureFlags.ENABLE_CLAN_SYSTEM || actor == null) return;
        ClanRecord c;
        int unlockedSlot = -1;
        String clanJson;
        synchronized (CLAN_LOCK) {
            c = ClanManager.getPlayerClanLocked(actor);
            if (c == null) return;
            ClanMember am = c.findMember(actor.playerId);
            if (am == null || am.role != ROLE_LEADER) {
                PacketWriter.sendToast(actor.conn, "Chỉ Bang chủ mới có quyền mở kỹ năng bang!");
                return;
            }
            for (int i = 0; i < SKILL_COUNT; i++) {
                if (c.skills.get(i).level <= 0) { unlockedSlot = i; break; }
            }
            if (unlockedSlot < 0) {
                PacketWriter.sendToast(actor.conn, "Bang hội đã mở toàn bộ 5 kỹ năng!");
                return;
            }
            if (c.level < SKILL_REQ_CLAN_LV[unlockedSlot]) {
                PacketWriter.sendToast(actor.conn, "Cần Bang hội đạt Cấp " + SKILL_REQ_CLAN_LV[unlockedSlot] + " để mở kỹ năng này!");
                return;
            }
            long cost = SKILL_TIER_COST[1];
            if (c.contributionPoints < cost) {
                PacketWriter.sendToast(actor.conn, "Cần " + cost + " điểm Cống hiến bang để mở kỹ năng!");
                return;
            }
            c.contributionPoints -= cost;
            c.skills.get(unlockedSlot).level = 1;
            c.refreshSkillTiersCache();
            ClanChatBeanService.appendNoticeLocked(c, actor.name + " đã mở kỹ năng bang [" + SKILL_NAMES[unlockedSlot] + " Cấp 1] (+" + SKILL_VALUES[unlockedSlot][1] + "%).");
            clanJson = ClanDataStore.snapshotClanJsonLocked(c);
        }
        ClanDataStore.writeClanJsonAsyncOrDirect(c.id, clanJson);
        syncAllOnlineMembersAfterSkillChange(c);
        PacketWriter.sendToast(actor.conn, "Đã mở kỹ năng [" + SKILL_NAMES[unlockedSlot] + " Cấp 1]!");
    }

    public static void upgradeOrSwapSkill(PlayerAccount actor, int skillId) {
        if (!FeatureFlags.ENABLE_CLAN_SYSTEM || actor == null) return;
        int slotIdx = skillId - 1;
        if (slotIdx < 0 || slotIdx >= SKILL_COUNT) {
            PacketWriter.sendToast(actor.conn, "Kỹ năng bang không hợp lệ!");
            return;
        }
        ClanRecord c;
        int newTier;
        String clanJson;
        synchronized (CLAN_LOCK) {
            c = ClanManager.getPlayerClanLocked(actor);
            if (c == null) return;
            ClanMember am = c.findMember(actor.playerId);
            if (am == null || am.role != ROLE_LEADER) {
                PacketWriter.sendToast(actor.conn, "Chỉ Bang chủ mới có quyền nâng cấp kỹ năng bang!");
                return;
            }
            ClanSkillSlot sk = c.skills.get(slotIdx);
            if (sk.level >= 4) {
                PacketWriter.sendToast(actor.conn, "Kỹ năng [" + SKILL_NAMES[slotIdx] + "] đã đạt cấp tối đa (Cấp 4)!");
                return;
            }
            if (c.level < SKILL_REQ_CLAN_LV[slotIdx]) {
                PacketWriter.sendToast(actor.conn, "Cần Bang hội đạt Cấp " + SKILL_REQ_CLAN_LV[slotIdx] + "!");
                return;
            }
            newTier = sk.level + 1;
            long cost = SKILL_TIER_COST[newTier];
            if (c.contributionPoints < cost) {
                PacketWriter.sendToast(actor.conn, "Cần " + cost + " điểm Cống hiến bang để nâng lên Cấp " + newTier + "!");
                return;
            }
            c.contributionPoints -= cost;
            sk.level = newTier;
            c.refreshSkillTiersCache();
            ClanChatBeanService.appendNoticeLocked(c, actor.name + " đã nâng [" + SKILL_NAMES[slotIdx] + "] lên Cấp " + newTier + " (+" + SKILL_VALUES[slotIdx][newTier] + "%).");
            clanJson = ClanDataStore.snapshotClanJsonLocked(c);
        }
        ClanDataStore.writeClanJsonAsyncOrDirect(c.id, clanJson);
        syncAllOnlineMembersAfterSkillChange(c);
        PacketWriter.sendToast(actor.conn, "Đã nâng [" + SKILL_NAMES[slotIdx] + "] lên Cấp " + newTier + "!");
    }

    private static void syncAllOnlineMembersAfterSkillChange(ClanRecord c) {
        List<Integer> pids;
        synchronized (CLAN_LOCK) { pids = ClanPacketWriter.collectMemberIdsLocked(c); }
        for (int pid : pids) {
            PlayerAccount m = PlayerTradeExecutor.findOnlinePlayer(pid);
            if (ClanPacketWriter.isOnline(m)) {
                m.recalcStats(false);
                PacketWriter.sendFullMyPlayerRefresh(m.conn, m);
            }
        }
        ClanPacketWriter.broadcastMyClan(c);
        ClanPacketWriter.broadcastNotices(c);
    }

    public static void openClanShop(PlayerAccount p) {
        if (!FeatureFlags.ENABLE_CLAN_SYSTEM || p == null || !ClanPacketWriter.isOnline(p)) return;
        PacketWriter.send(p.conn, 61, out -> {
            out.writeInt(CLAN_SHOP_ID);
            out.writeBoolean(true);
            out.writeByte(2);
            writeClanShopTab(out, "Biểu tượng bang", CLAN_SHOP_LOGOS, CLAN_SHOP_LOGO_COSTS);
            writeClanShopTab(out, "Vật phẩm bang", CLAN_SHOP_ITEMS, CLAN_SHOP_ITEM_COSTS);
        });
    }

    private static void writeClanShopTab(java.io.DataOutputStream out, String title, int[] ids, int[] costs) throws java.io.IOException {
        out.writeUTF(title);
        out.writeByte(ids.length);
        for (int i = 0; i < ids.length; i++) {
            out.writeInt(costs[i]);
            out.writeInt(costs[i]);
            out.writeBoolean(false);
            out.writeInt(245); // icon Xu/Điểm cống hiến bang
            PacketWriter.writeItem(out, new PlayerAccount.ItemInst(ids[i], 1));
        }
    }

    public static void handleClanShopBuy(PlayerAccount p, int tabIdx, int tplId, int quantity) {
        if (!FeatureFlags.ENABLE_CLAN_SYSTEM || p == null) return;
        int unitCost = findClanShopCost(tplId);
        if (unitCost <= 0) { PacketWriter.sendToast(p.conn, "Vật phẩm không bán trong Cửa hàng bang!"); return; }
        int qty = Math.max(1, Math.min(20, quantity));
        long totalCost = (long) unitCost * qty;
        DataMain.ItemTemplateDef tpl = DataMain.ITEMS.get(tplId);
        if (tpl == null) return;
        ClanRecord c;
        String clanJson;
        synchronized (CLAN_LOCK) {
            c = ClanManager.getPlayerClanLocked(p);
            if (c == null) { PacketWriter.sendToast(p.conn, "Bạn cần gia nhập bang hội trước!"); return; }
            ClanMember am = c.findMember(p.playerId);
            if (am == null || (am.role != ROLE_LEADER && am.role != ROLE_DEPUTY)) {
                PacketWriter.sendToast(p.conn, "Chỉ Bang chủ hoặc Bang phó mới được mua từ Cửa hàng bang!");
                return;
            }
            if (c.contributionPoints < totalCost) {
                PacketWriter.sendToast(p.conn, "Không đủ Điểm cống hiến bang (cần " + totalCost + ")!");
                return;
            }
            PlayerAccount.ItemInst bought = new PlayerAccount.ItemInst(tplId, qty);
            if (!ClanChestService.addToChestLocked(c, bought)) {
                PacketWriter.sendToast(p.conn, "Rương bang đã đầy, hãy dọn trống trước khi mua!");
                return;
            }
            c.contributionPoints -= totalCost;
            ClanChatBeanService.appendNoticeLocked(c, p.name + " đã mua " + tpl.name + " x" + qty + " bằng " + totalCost + " CH bang (đưa vào Rương bang).");
            clanJson = ClanDataStore.snapshotClanJsonLocked(c);
        }
        ClanDataStore.writeClanJsonAsyncOrDirect(c.id, clanJson);
        ClanPacketWriter.broadcastMyClan(c);
        ClanPacketWriter.broadcastChest(c);
        ClanPacketWriter.broadcastNotices(c);
        PacketWriter.sendToast(p.conn, "Đã mua " + tpl.name + " x" + qty + " đưa vào Rương bang!");
    }

    public static void buyOrEquipClanLogo(PlayerAccount p, int logoOrTplId) {
        if (!FeatureFlags.ENABLE_CLAN_SYSTEM || p == null) return;
        int logoId = (logoOrTplId >= 1 && logoOrTplId <= 7) ? logoOrTplId : logoIdFromItemTemplate(logoOrTplId);
        if (logoId < 1 || logoId > 7) { PacketWriter.sendToast(p.conn, "Biểu tượng bang không hợp lệ!"); return; }
        int tplId = CLAN_SHOP_LOGOS[logoId - 1];
        int cost = CLAN_SHOP_LOGO_COSTS[logoId - 1];
        ClanRecord c;
        String clanJson;
        synchronized (CLAN_LOCK) {
            c = ClanManager.getPlayerClanLocked(p);
            if (c == null) return;
            ClanMember am = c.findMember(p.playerId);
            if (am == null || am.role != ROLE_LEADER) {
                PacketWriter.sendToast(p.conn, "Chỉ Bang chủ mới được đổi biểu tượng bang!");
                return;
            }
            if (c.contributionPoints < cost) {
                PacketWriter.sendToast(p.conn, "Cần " + cost + " Điểm cống hiến bang để đổi biểu tượng này!");
                return;
            }
            c.contributionPoints -= cost;
            c.iconId = logoId;
            c.iconExpireMs = -1L;
            DataMain.ItemTemplateDef tpl = DataMain.ITEMS.get(tplId);
            ClanChatBeanService.appendNoticeLocked(c, p.name + " đã đổi biểu tượng bang thành [" + (tpl != null ? tpl.name : ("#" + logoId)) + "].");
            clanJson = ClanDataStore.snapshotClanJsonLocked(c);
        }
        ClanDataStore.writeClanJsonAsyncOrDirect(c.id, clanJson);
        ClanPacketWriter.broadcastMyClan(c);
        ClanPacketWriter.broadcastNotices(c);
        PacketWriter.sendToast(p.conn, "Đã đổi biểu tượng bang thành công!");
    }

    private static int findClanShopCost(int tplId) {
        for (int i = 0; i < CLAN_SHOP_LOGOS.length; i++) if (CLAN_SHOP_LOGOS[i] == tplId) return CLAN_SHOP_LOGO_COSTS[i];
        for (int i = 0; i < CLAN_SHOP_ITEMS.length; i++) if (CLAN_SHOP_ITEMS[i] == tplId) return CLAN_SHOP_ITEM_COSTS[i];
        return -1;
    }
}
