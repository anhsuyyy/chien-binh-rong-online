package tlr.server;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

import static tlr.server.ClanDataStore.*;

/**
 * Rương Bang hội 40 ô (<= 400 dòng):
 *  - Cất vật phẩm từ hành trang (chặn cứng vật phẩm khóa giao dịch theo ItemTradePolicy).
 *  - Phát cho thành viên / rút về túi (phân quyền Bang chủ / Bang phó, chống race/dupe).
 *  - Kích hoạt biểu tượng bang (type=40) trực tiếp từ Rương bang.
 */
public final class ClanChestService {
    private static final Map<Integer, PendingDistribute> DISTRIBUTE_PROMPTS = new ConcurrentHashMap<>();
    private static final Map<Integer, PendingDeposit> DEPOSIT_PICKERS = new ConcurrentHashMap<>();
    private static final AtomicInteger NEXT_ACTION_ID = new AtomicInteger(200_000);

    private static final class PendingDistribute {
        final int actionId, actorId, clanId, chestSlot;
        final long expiresAtMs;
        PendingDistribute(int actionId, int actorId, int clanId, int chestSlot, long expiresAtMs) {
            this.actionId = actionId; this.actorId = actorId; this.clanId = clanId;
            this.chestSlot = chestSlot; this.expiresAtMs = expiresAtMs;
        }
    }

    private static final class PendingDeposit {
        final int ownerPlayerId;
        final int[] bagSlots;
        final long expiresAtMs;
        PendingDeposit(int ownerPlayerId, int[] bagSlots, long expiresAtMs) {
            this.ownerPlayerId = ownerPlayerId; this.bagSlots = bagSlots; this.expiresAtMs = expiresAtMs;
        }
    }

    private ClanChestService() {}

    public static void depositBagSlotToChest(PlayerAccount p, int bagSlot) {
        if (!FeatureFlags.ENABLE_CLAN_SYSTEM || p == null || !p.hasCharacter || PlayerTradeManager.rejectIfTrading(p)) return;
        ClanRecord c;
        String itemName, clanJson;
        int qty;
        synchronized (CLAN_LOCK) {
            c = ClanManager.getPlayerClanLocked(p);
            if (c == null) { PacketWriter.sendToast(p.conn, "Bạn chưa gia nhập bang hội!"); return; }
            synchronized (p) {
                if (p.bagItems == null || bagSlot < 0 || bagSlot >= p.bagItems.length || p.bagItems[bagSlot] == null) return;
                PlayerAccount.ItemInst bagItem = p.bagItems[bagSlot];
                if (ItemTradePolicy.isNonTradable(bagItem)) {
                    PacketWriter.sendToast(p.conn, "Vật phẩm đã khoá giao dịch, không thể cất vào rương bang!");
                    return;
                }
                DataMain.ItemTemplateDef tpl = DataMain.ITEMS.get(bagItem.templateId);
                if (tpl == null) return;
                qty = Math.max(1, bagItem.quantity);
                itemName = tpl.name;
                PlayerAccount.ItemInst copy = PlayerTradeExecutor.cloneItem(bagItem, qty);
                if (!addToChestLocked(c, copy)) {
                    PacketWriter.sendToast(p.conn, "Rương bang hội đã đầy (tối đa " + MAX_CHEST_SLOTS + " ô)!");
                    return;
                }
                p.bagItems[bagSlot] = null;
                ClanChatBeanService.appendNoticeLocked(c, p.name + " đã cất " + itemName + " x" + qty + " vào rương bang.");
                clanJson = ClanDataStore.snapshotClanJsonLocked(c);
            }
        }
        PlayerSaveScheduler.requestUrgentSave(p);
        ClanDataStore.writeClanJsonAsyncOrDirect(c.id, clanJson);
        PacketWriter.sendBagItems(p.conn, p);
        PacketWriter.sendItemShortcuts(p.conn, p);
        ClanPacketWriter.broadcastChest(c);
        ClanPacketWriter.broadcastNotices(c);
        PacketWriter.sendToast(p.conn, "Đã cất " + itemName + " vào rương bang!");
    }

    public static void openDepositItemPicker(PlayerAccount p) {
        if (!FeatureFlags.ENABLE_CLAN_SYSTEM || p == null || !ClanPacketWriter.isOnline(p) || PlayerTradeManager.rejectIfTrading(p)) return;
        if (ClanManager.getPlayerClan(p) == null) { PacketWriter.sendToast(p.conn, "Bạn chưa gia nhập bang hội!"); return; }
        List<PlayerAccount.ItemInst> pickerItems = new ArrayList<>();
        int[] rawSlots = new int[0];
        synchronized (p) {
            if (p.bagItems != null) {
                rawSlots = new int[p.bagItems.length];
                for (int i = 0; i < p.bagItems.length; i++) {
                    PlayerAccount.ItemInst it = p.bagItems[i];
                    if (it != null && !ItemTradePolicy.isNonTradable(it)) {
                        rawSlots[pickerItems.size()] = i;
                        pickerItems.add(PlayerTradeExecutor.cloneItem(it, Math.max(1, it.quantity)));
                    }
                }
            }
        }
        if (pickerItems.isEmpty()) {
            PacketWriter.sendToast(p.conn, "Không có vật phẩm nào hợp lệ (tự do giao dịch) để cất vào rương bang!");
            return;
        }
        long now = System.currentTimeMillis();
        DEPOSIT_PICKERS.values().removeIf(pd -> now >= pd.expiresAtMs || pd.ownerPlayerId == p.playerId);
        int actionId = NEXT_ACTION_ID.getAndIncrement();
        DEPOSIT_PICKERS.put(actionId, new PendingDeposit(p.playerId, Arrays.copyOf(rawSlots, pickerItems.size()), now + 60_000L));
        PacketWriter.send(p.conn, 98, out -> {
            out.writeInt(actionId);
            out.writeUTF("Chọn vật phẩm cất vào rương bang");
            out.writeByte(pickerItems.size());
            for (PlayerAccount.ItemInst snap : pickerItems) PacketWriter.writeItem(out, snap);
        });
    }

    static boolean handleDepositPickerResponse(PlayerAccount p, int actionId, int pickerIdx) {
        long now = System.currentTimeMillis();
        PendingDeposit pd = DEPOSIT_PICKERS.get(actionId);
        if (pd == null) {
            DEPOSIT_PICKERS.values().removeIf(e -> now >= e.expiresAtMs);
            return false;
        }
        if (p == null || p.playerId != pd.ownerPlayerId) {
            if (now >= pd.expiresAtMs) DEPOSIT_PICKERS.remove(actionId, pd);
            return true;
        }
        if (!DEPOSIT_PICKERS.remove(actionId, pd) || now >= pd.expiresAtMs || pickerIdx < 0 || pickerIdx >= pd.bagSlots.length) return true;
        int realSlot = pd.bagSlots[pickerIdx];
        synchronized (p) {
            if (p.bagItems == null || realSlot < 0 || realSlot >= p.bagItems.length
                    || p.bagItems[realSlot] == null || ItemTradePolicy.isNonTradable(p.bagItems[realSlot])) {
                PacketWriter.sendToast(p.conn, "Vật phẩm trong hành trang đã thay đổi hoặc bị khoá giao dịch!");
                return true;
            }
        }
        depositBagSlotToChest(p, realSlot);
        return true;
    }

    public static void promptDistributeChestItem(PlayerAccount actor, int chestSlot) {
        if (!FeatureFlags.ENABLE_CLAN_SYSTEM || actor == null || PlayerTradeManager.rejectIfTrading(actor)) return;
        ClanRecord c;
        synchronized (CLAN_LOCK) {
            c = ClanManager.getPlayerClanLocked(actor);
            if (c == null) return;
            ClanMember am = c.findMember(actor.playerId);
            if (am == null || (am.role != ROLE_LEADER && am.role != ROLE_DEPUTY)) {
                PacketWriter.sendToast(actor.conn, "Chỉ Bang chủ hoặc Bang phó mới được phân phát đồ trong rương bang!");
                return;
            }
            if (chestSlot < 0 || chestSlot >= MAX_CHEST_SLOTS || c.chestItems[chestSlot] == null) return;
        }
        long now = System.currentTimeMillis();
        DISTRIBUTE_PROMPTS.values().removeIf(pr -> now >= pr.expiresAtMs || pr.actorId == actor.playerId);
        int actionId = NEXT_ACTION_ID.getAndIncrement();
        DISTRIBUTE_PROMPTS.put(actionId, new PendingDistribute(actionId, actor.playerId, c.id, chestSlot, now + 60_000L));
        PacketWriter.send(actor.conn, 96, out -> {
            out.writeInt(actionId);
            out.writeUTF("Nhập tên thành viên nhận vật phẩm");
            out.writeByte(0);
        });
    }

    static boolean completeDistributePrompt(PlayerAccount actor, int actionId, String memberName) {
        long now = System.currentTimeMillis();
        PendingDistribute pd = DISTRIBUTE_PROMPTS.get(actionId);
        if (pd == null) {
            DISTRIBUTE_PROMPTS.values().removeIf(pr -> now >= pr.expiresAtMs);
            return false;
        }
        if (actor == null || actor.playerId != pd.actorId) {
            if (now >= pd.expiresAtMs) DISTRIBUTE_PROMPTS.remove(actionId, pd);
            return true;
        }
        if (!DISTRIBUTE_PROMPTS.remove(actionId, pd) || now >= pd.expiresAtMs) return true;
        PlayerAccount target = ClanManager.findAccountByName(memberName);
        if (target == null) {
            PacketWriter.sendToast(actor.conn, "Không tìm thấy thành viên tên \"" + memberName + "\"!");
            return true;
        }
        withdrawOrDistributeChestItem(actor, pd.chestSlot, target, Integer.MAX_VALUE);
        return true;
    }

    public static void useOrWithdrawChestItem(PlayerAccount actor, int chestSlot) {
        if (!FeatureFlags.ENABLE_CLAN_SYSTEM || actor == null) return;
        withdrawOrDistributeChestItem(actor, chestSlot, actor, Integer.MAX_VALUE);
    }

    public static void withdrawOrDistributeChestItem(PlayerAccount actor, int chestSlot, PlayerAccount receiver, int requestedQty) {
        if (!FeatureFlags.ENABLE_CLAN_SYSTEM || actor == null || receiver == null || requestedQty <= 0) return;
        if (PlayerTradeManager.rejectIfTrading(actor)) return;
        if (FeatureFlags.ENABLE_PLAYER_TRADE && PlayerTradeManager.isInActiveTrade(receiver.playerId)) {
            PacketWriter.sendToast(actor.conn, "Đang giao dịch, không thể thực hiện thao tác này!");
            return;
        }
        PlayerAccount firstLock = actor.playerId <= receiver.playerId ? actor : receiver;
        PlayerAccount secondLock = actor.playerId <= receiver.playerId ? receiver : actor;
        ClanRecord c;
        boolean activatedLogo = false, saveReceiver = false;
        String itemName, clanJson;
        synchronized (CLAN_LOCK) {
            c = ClanManager.getPlayerClanLocked(actor);
            if (c == null) return;
            ClanMember am = c.findMember(actor.playerId);
            if (am == null || (am.role != ROLE_LEADER && am.role != ROLE_DEPUTY)) {
                PacketWriter.sendToast(actor.conn, "Chỉ Bang chủ hoặc Bang phó mới được rút/phát đồ rương bang!");
                return;
            }
            if (c.findMember(receiver.playerId) == null || receiver.clanId != c.id) {
                PacketWriter.sendToast(actor.conn, "Người nhận không thuộc bang hội này!");
                return;
            }
            if (chestSlot < 0 || chestSlot >= MAX_CHEST_SLOTS || c.chestItems[chestSlot] == null) {
                PacketWriter.sendToast(actor.conn, "Vật phẩm trong rương bang không còn tồn tại!");
                return;
            }
            PlayerAccount.ItemInst src = c.chestItems[chestSlot];
            DataMain.ItemTemplateDef tpl = DataMain.ITEMS.get(src.templateId);
            if (tpl == null) return;
            itemName = tpl.name;
            if (tpl.type == 40) {
                if (actor.playerId != receiver.playerId || am.role != ROLE_LEADER) {
                    PacketWriter.sendToast(actor.conn, "Chỉ Bang chủ mới có quyền kích hoạt biểu tượng trực tiếp từ Rương bang!");
                    return;
                }
                int newLogoId = ClanSkillChestService.logoIdFromItemTemplate(tpl.id);
                if (newLogoId <= 0) return;
                c.iconId = newLogoId;
                c.iconExpireMs = -1L;
                c.refreshSkillTiersCache();
                if (src.quantity <= 1) c.chestItems[chestSlot] = null;
                else src.quantity--;
                activatedLogo = true;
                ClanChatBeanService.appendNoticeLocked(c, actor.name + " đã đổi biểu tượng bang sang [" + itemName + "].");
                clanJson = ClanDataStore.snapshotClanJsonLocked(c);
            } else {
                if (src.locked || (ItemTradePolicy.isNonTradable(src) && !ClanSkillChestService.isClanShopDistributableItem(src.templateId))) {
                    PacketWriter.sendToast(actor.conn, "Vật phẩm này bị khoá giao dịch, không thể rút/phát!");
                    return;
                }
                int moveQty = Math.min(Math.max(1, src.quantity), requestedQty);
                synchronized (firstLock) {
                    synchronized (secondLock) {
                        PlayerAccount.ItemInst give = PlayerTradeExecutor.cloneItem(src, moveQty);
                        if (receiver.addItemToBag(give) < 0) {
                            PacketWriter.sendToast(actor.conn, "Hành trang của " + receiver.name + " đã đầy!");
                            return;
                        }
                        if (moveQty >= src.quantity) c.chestItems[chestSlot] = null;
                        else src.quantity -= moveQty;
                        saveReceiver = true;
                        String msg = (actor.playerId == receiver.playerId)
                            ? (actor.name + " đã rút " + itemName + " x" + moveQty + " từ rương bang.")
                            : (actor.name + " đã phát " + itemName + " x" + moveQty + " cho " + receiver.name + ".");
                        ClanChatBeanService.appendNoticeLocked(c, msg);
                        clanJson = ClanDataStore.snapshotClanJsonLocked(c);
                    }
                }
            }
        }
        if (saveReceiver) PlayerSaveScheduler.requestUrgentSave(receiver);
        ClanDataStore.writeClanJsonAsyncOrDirect(c.id, clanJson);
        if (activatedLogo) {
            ClanPacketWriter.broadcastChest(c);
            ClanSkillChestService.syncAllOnlineMembersAfterSkillChange(c);
            PacketWriter.sendToast(actor.conn, "Đã thay đổi biểu tượng bang sang " + itemName + "!");
        } else {
            if (ClanPacketWriter.isOnline(receiver)) {
                PacketWriter.sendBagItems(receiver.conn, receiver);
                PacketWriter.sendItemShortcuts(receiver.conn, receiver);
                if (receiver.playerId != actor.playerId) {
                    PacketWriter.sendToast(receiver.conn, "Bạn nhận được " + itemName + " từ rương bang!");
                }
            }
            ClanPacketWriter.broadcastChest(c);
            ClanPacketWriter.broadcastNotices(c);
            PacketWriter.sendToast(actor.conn, "Đã xuất " + itemName + " từ rương bang!");
        }
    }

    static boolean addToChestLocked(ClanRecord c, PlayerAccount.ItemInst item) {
        if (item == null || item.templateId <= 0) return false;
        boolean stackable = PlayerTradeExecutor.isStackableItem(item.templateId);
        if (stackable && !item.locked) {
            for (int i = 0; i < MAX_CHEST_SLOTS; i++) {
                PlayerAccount.ItemInst slot = c.chestItems[i];
                if (slot != null && slot.templateId == item.templateId && !slot.locked) {
                    long sum = (long) slot.quantity + item.quantity;
                    if (sum <= Integer.MAX_VALUE) { slot.quantity = (int) sum; return true; }
                }
            }
        }
        for (int i = 0; i < MAX_CHEST_SLOTS; i++) {
            if (c.chestItems[i] == null) { c.chestItems[i] = item; return true; }
        }
        return false;
    }

    static void clearPromptsForPlayer(int playerId) {
        DISTRIBUTE_PROMPTS.values().removeIf(pr -> pr.actorId == playerId);
        DEPOSIT_PICKERS.values().removeIf(pd -> pd.ownerPlayerId == playerId);
    }
}
