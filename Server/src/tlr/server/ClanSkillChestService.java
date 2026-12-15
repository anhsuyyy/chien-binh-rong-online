package tlr.server;

import java.util.*;

import static tlr.server.ClanDataStore.*;

/**
 * 5 Kỹ năng Bang mở tuần tự bằng Cờ lệnh bang (#247), lực chạy theo Bậc Biểu tượng (B1/B2/B3)
 * & Cửa hàng Bang hội (cmd=61 shopId=600, <= 400 dòng).
 */
public final class ClanSkillChestService {
    public static final int CLAN_SHOP_ID = 600;

    private static final int[] CLAN_SHOP_ITEMS = { 193, 195, 207, 448, 239, 204, 205 };
    private static final int[] CLAN_SHOP_ITEM_COSTS = { 50_000, 200_000, 100_000, 12, 20, 40, 80 };
    private static final int[] CLAN_SHOP_ITEM_CURRENCIES = { 170, 170, 170, 174, 174, 174, 174 };

    private ClanSkillChestService() {}

    /** Hook bất biến cho PlayerAccount.recalcStats: đọc lock-free iconTier & skillTiers (chống deadlock với synchronized(p)). */
    public static void accumulateClanSkillBonuses(PlayerAccount p, PlayerAccount.EquipBonus eb) {
        if (!FeatureFlags.ENABLE_CLAN_SYSTEM || p == null || eb == null || p.clanId <= 0) return;
        ClanRecord c = CLANS_BY_ID.get(p.clanId);
        if (c == null) return;
        int[] tiers = c.skillTiers;
        if (tiers == null || tiers.length < SKILL_COUNT) return;
        int iconTier = ClanIconSkillConfig.clampTier(c.iconTier);
        if (tiers[0] > 0) {
            int v0 = ClanIconSkillConfig.getSkillValue(0, iconTier);
            eb.expPct += v0;
            eb.goldPct += v0;
        }
        if (tiers[1] > 0) {
            int v1 = ClanIconSkillConfig.getSkillValue(1, iconTier);
            eb.pctHp += v1;
            eb.pctMp += v1;
        }
        if (tiers[2] > 0) {
            eb.pctAtk += ClanIconSkillConfig.getSkillValue(2, iconTier);
        }
        if (tiers[3] > 0) {
            eb.critTenths += ClanIconSkillConfig.getSkillValue(3, iconTier) * 10;
        }
        if (tiers[4] > 0) {
            eb.dodgePct += ClanIconSkillConfig.getSkillValue(4, iconTier);
        }
    }

    public static int logoIdFromItemTemplate(int tplId) {
        return ClanIconSkillConfig.logoIdFromItemTemplate(tplId);
    }

    static boolean isClanShopDistributableItem(int tplId) {
        if (tplId == ClanManager.ITEM_CLAN_FLAG) return true;
        for (int id : CLAN_SHOP_ITEMS) {
            if (id == tplId) return true;
        }
        return false;
    }

    static List<int[]> buildClanStatPairsLocked(ClanRecord c) {
        List<int[]> list = new ArrayList<>(7);
        int iconTier = ClanIconSkillConfig.clampTier(c.iconTier);
        if (c.skills.get(0).level > 0) {
            int v0 = ClanIconSkillConfig.getSkillValue(0, iconTier);
            list.add(new int[]{117, v0});
            list.add(new int[]{118, v0});
        }
        if (c.skills.get(1).level > 0) {
            int v1 = ClanIconSkillConfig.getSkillValue(1, iconTier);
            list.add(new int[]{41, v1});
            list.add(new int[]{42, v1});
        }
        if (c.skills.get(2).level > 0) {
            list.add(new int[]{43, ClanIconSkillConfig.getSkillValue(2, iconTier)});
        }
        if (c.skills.get(3).level > 0) {
            list.add(new int[]{83, ClanIconSkillConfig.getSkillValue(3, iconTier)});
        }
        if (c.skills.get(4).level > 0) {
            list.add(new int[]{88, ClanIconSkillConfig.getSkillValue(4, iconTier)});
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
        int iconTier = ClanIconSkillConfig.clampTier(c.iconTier);
        for (int i = 0; i < SKILL_COUNT; i++) {
            if (c.skills.get(i).level <= 0) {
                int val = ClanIconSkillConfig.getSkillValue(i, iconTier);
                return ClanIconSkillConfig.SKILL_NAMES[i]
                    + " (+" + val + "% — " + ClanIconSkillConfig.getIconTierName(iconTier) + ")"
                    + "\nYêu cầu: Bang Cấp " + ClanIconSkillConfig.SKILL_REQ_CLAN_LV[i]
                    + " | Cần " + ClanIconSkillConfig.SKILL_REQ_FLAGS[i] + " Cờ lệnh bang (#247)";
            }
        }
        return "Đã khai mở toàn bộ 5 kỹ năng bang!";
    }

    public static void unlockNextSkill(PlayerAccount actor) {
        if (!FeatureFlags.ENABLE_CLAN_SYSTEM || actor == null) return;
        if (PlayerTradeManager.rejectIfTrading(actor)) return;
        ClanRecord c;
        int unlockedSlot = -1;
        long takenFromChest = 0L;
        long takenFromBag = 0L;
        String clanJson;
        synchronized (CLAN_LOCK) {
            c = ClanManager.getPlayerClanLocked(actor);
            if (c == null) return;
            ClanMember am = c.findMember(actor.playerId);
            if (am == null || (am.role != ROLE_LEADER && am.role != ROLE_DEPUTY)) {
                PacketWriter.sendToast(actor.conn, "Chỉ Bang chủ hoặc Bang phó mới có quyền khai mở kỹ năng bang!");
                return;
            }
            for (int i = 0; i < SKILL_COUNT; i++) {
                if (c.skills.get(i).level <= 0) { unlockedSlot = i; break; }
            }
            if (unlockedSlot < 0) {
                PacketWriter.sendToast(actor.conn, "Bang hội đã khai mở toàn bộ 5 kỹ năng!");
                return;
            }
            int reqLv = ClanIconSkillConfig.SKILL_REQ_CLAN_LV[unlockedSlot];
            if (c.level < reqLv) {
                PacketWriter.sendToast(actor.conn, "Cần Bang hội đạt Cấp " + reqLv + " để khai mở kỹ năng này!");
                return;
            }
            int reqFlags = ClanIconSkillConfig.SKILL_REQ_FLAGS[unlockedSlot];
            synchronized (actor) {
                if (FeatureFlags.ENABLE_PLAYER_TRADE && PlayerTradeManager.isInActiveTrade(actor.playerId)) {
                    PacketWriter.sendToast(actor.conn, "Không thể mở kỹ năng khi đang giao dịch!");
                    return;
                }
                long chestFlags = countFlagsInSlots(c.chestItems);
                long bagFlags = countFlagsInSlots(actor.bagItems);
                long totalFlags = chestFlags + bagFlags;
                if (totalFlags < reqFlags) {
                    PacketWriter.sendToast(actor.conn,
                        "Cần " + reqFlags + " Cờ lệnh bang (#247) trong Rương bang/Hành trang (hiện có " + totalFlags + ")!");
                    return;
                }
                long fromChest = Math.min((long) reqFlags, chestFlags);
                long fromBag = reqFlags - fromChest;
                if (fromBag > 0L) {
                    takenFromBag = consumeFlagsFromSlots(actor.bagItems, fromBag);
                    if (takenFromBag < fromBag) {
                        PacketWriter.sendToast(actor.conn, "Không đủ Cờ lệnh bang (#247) khả dụng trong Hành trang!");
                        return;
                    }
                }
                if (fromChest > 0L) {
                    takenFromChest = consumeFlagsFromSlots(c.chestItems, fromChest);
                }
                c.skills.get(unlockedSlot).level = 1;
                c.refreshSkillTiersCache();
                int iconTier = ClanIconSkillConfig.clampTier(c.iconTier);
                int val = ClanIconSkillConfig.getSkillValue(unlockedSlot, iconTier);
                ClanChatBeanService.appendNoticeLocked(c,
                    actor.name + " đã khai mở kỹ năng [" + ClanIconSkillConfig.SKILL_NAMES[unlockedSlot]
                        + "] (+" + val + "%, tiêu hao " + reqFlags + " Cờ lệnh bang).");
                clanJson = ClanDataStore.snapshotClanJsonLocked(c);
            }
        }
        if (takenFromBag > 0L) {
            PlayerSaveScheduler.requestUrgentSave(actor);
            PacketWriter.sendBagItems(actor.conn, actor);
            PacketWriter.sendItemShortcuts(actor.conn, actor);
        }
        ClanDataStore.writeClanJsonAsyncOrDirect(c.id, clanJson);
        if (takenFromChest > 0L) {
            ClanPacketWriter.broadcastChest(c);
        }
        syncAllOnlineMembersAfterSkillChange(c);
        PacketWriter.sendToast(actor.conn, "Đã khai mở kỹ năng [" + ClanIconSkillConfig.SKILL_NAMES[unlockedSlot] + "]!");
    }

    private static long countFlagsInSlots(PlayerAccount.ItemInst[] slots) {
        if (slots == null) return 0L;
        long sum = 0L;
        for (int i = 0; i < slots.length; i++) {
            PlayerAccount.ItemInst it = slots[i];
            if (it != null && it.templateId == ClanManager.ITEM_CLAN_FLAG && !it.locked && it.quantity > 0) {
                sum += it.quantity;
            }
        }
        return sum;
    }

    private static long consumeFlagsFromSlots(PlayerAccount.ItemInst[] slots, long needed) {
        if (slots == null || needed <= 0L) return 0L;
        long rem = needed;
        for (int i = 0; i < slots.length && rem > 0L; i++) {
            PlayerAccount.ItemInst it = slots[i];
            if (it != null && it.templateId == ClanManager.ITEM_CLAN_FLAG && !it.locked && it.quantity > 0) {
                long take = Math.min(rem, (long) it.quantity);
                it.quantity -= (int) take;
                rem -= take;
                if (it.quantity <= 0) slots[i] = null;
            }
        }
        return needed - rem;
    }

    public static void upgradeOrSwapSkill(PlayerAccount actor, int skillId) {
        if (!FeatureFlags.ENABLE_CLAN_SYSTEM || actor == null) return;
        PacketWriter.sendToast(actor.conn, "Kỹ năng bang tự động tăng sức mạnh theo Bậc Biểu tượng (B1/B2/B3)!");
    }

    static void syncAllOnlineMembersAfterSkillChange(ClanRecord c) {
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
            writeClanShopTab(out, "Biểu tượng bang",
                ClanIconSkillConfig.LOGO_SHOP_TEMPLATE_IDS, ClanIconSkillConfig.LOGO_SHOP_GEM_PRICES, null);
            writeClanShopTab(out, "Vật phẩm bang",
                CLAN_SHOP_ITEMS, CLAN_SHOP_ITEM_COSTS, CLAN_SHOP_ITEM_CURRENCIES);
        });
    }

    private static void writeClanShopTab(java.io.DataOutputStream out, String title,
                                         int[] ids, int[] costs, int[] currencies) throws java.io.IOException {
        out.writeUTF(title);
        out.writeByte(ids.length);
        for (int i = 0; i < ids.length; i++) {
            int cur = (currencies != null) ? currencies[i] : 174;
            out.writeInt(costs[i]);
            out.writeInt(costs[i]);
            out.writeBoolean(false);
            out.writeInt(cur);
            PacketWriter.writeItem(out, new PlayerAccount.ItemInst(ids[i], 1));
        }
    }

    public static void handleClanShopBuy(PlayerAccount p, int tabIdx, int tplId, int quantity) {
        if (!FeatureFlags.ENABLE_CLAN_SYSTEM || p == null) return;
        if (quantity <= 0) {
            PacketWriter.sendToast(p.conn, "Số lượng mua không hợp lệ!");
            return;
        }
        int logoId = ClanIconSkillConfig.logoIdFromItemTemplate(tplId);
        if (logoId > 0) {
            if (quantity > 1) {
                PacketWriter.sendToast(p.conn, "Mỗi lần chỉ có thể đổi 1 biểu tượng bang!");
                return;
            }
            changeClanLogoFromFund(p, logoId);
            return;
        }
        int itemIdx = findClanShopItemIndex(tplId);
        if (itemIdx < 0) {
            PacketWriter.sendToast(p.conn, "Vật phẩm không bán trong Cửa hàng bang!");
            return;
        }
        int unitCost = CLAN_SHOP_ITEM_COSTS[itemIdx];
        int currency = CLAN_SHOP_ITEM_CURRENCIES[itemIdx];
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
            if (currency == 170) {
                if (c.goldFund < totalCost) {
                    PacketWriter.sendToast(p.conn, "Quỹ Vàng bang không đủ (cần " + String.format(Locale.US, "%,d", totalCost) + " Vàng)!");
                    return;
                }
            } else if (c.gemFund < totalCost) {
                PacketWriter.sendToast(p.conn, "Quỹ Ngọc bang không đủ (cần " + totalCost + " Ngọc)!");
                return;
            }
            PlayerAccount.ItemInst bought = new PlayerAccount.ItemInst(tplId, qty);
            if (!ClanChestService.addToChestLocked(c, bought)) {
                PacketWriter.sendToast(p.conn, "Rương bang đã đầy, hãy dọn trống trước khi mua!");
                return;
            }
            if (currency == 170) c.goldFund -= totalCost;
            else c.gemFund -= totalCost;
            String curLabel = (currency == 170) ? (String.format(Locale.US, "%,d", totalCost) + " Vàng quỹ") : (totalCost + " Ngọc quỹ");
            ClanChatBeanService.appendNoticeLocked(c, p.name + " đã mua " + tpl.name + " x" + qty + " bằng " + curLabel + " (đưa vào Rương bang).");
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
        int logoId = (logoOrTplId >= 1 && logoOrTplId <= 7) ? logoOrTplId : ClanIconSkillConfig.logoIdFromItemTemplate(logoOrTplId);
        changeClanLogoFromFund(p, logoId);
    }

    private static void changeClanLogoFromFund(PlayerAccount p, int logoId) {
        if (logoId < 1 || logoId > 7) {
            PacketWriter.sendToast(p.conn, "Biểu tượng bang không hợp lệ!");
            return;
        }
        int tplId = ClanIconSkillConfig.templateIdFromLogoId(logoId);
        long cost = ClanIconSkillConfig.getIconGemPrice(logoId);
        DataMain.ItemTemplateDef tpl = DataMain.ITEMS.get(tplId);
        String logoName = tpl != null ? tpl.name : ("#" + logoId);
        ClanRecord c;
        String clanJson;
        synchronized (CLAN_LOCK) {
            c = ClanManager.getPlayerClanLocked(p);
            if (c == null) { PacketWriter.sendToast(p.conn, "Bạn cần gia nhập bang hội trước!"); return; }
            ClanMember am = c.findMember(p.playerId);
            if (am == null || (am.role != ROLE_LEADER && am.role != ROLE_DEPUTY)) {
                PacketWriter.sendToast(p.conn, "Chỉ Bang chủ hoặc Bang phó mới được đổi biểu tượng bang!");
                return;
            }
            if (c.iconId == logoId) {
                PacketWriter.sendToast(p.conn, "Bang hội đang sử dụng biểu tượng [" + logoName + "] rồi!");
                return;
            }
            if (c.gemFund < cost) {
                PacketWriter.sendToast(p.conn, "Quỹ Ngọc bang không đủ (cần " + cost + " Ngọc)!");
                return;
            }
            c.gemFund -= cost;
            c.iconId = logoId;
            c.iconExpireMs = -1L;
            c.refreshSkillTiersCache();
            ClanChatBeanService.appendNoticeLocked(c,
                p.name + " đã đổi biểu tượng bang thành [" + logoName + "] (" + ClanIconSkillConfig.getIconTierName(c.iconTier)
                    + ", -" + cost + " Ngọc quỹ).");
            clanJson = ClanDataStore.snapshotClanJsonLocked(c);
        }
        ClanDataStore.writeClanJsonAsyncOrDirect(c.id, clanJson);
        syncAllOnlineMembersAfterSkillChange(c);
        PacketWriter.sendToast(p.conn, "Đã đổi biểu tượng bang thành [" + logoName + "]!");
    }

    private static int findClanShopItemIndex(int tplId) {
        for (int i = 0; i < CLAN_SHOP_ITEMS.length; i++) {
            if (CLAN_SHOP_ITEMS[i] == tplId) return i;
        }
        return -1;
    }
}
