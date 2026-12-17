package tlr.server;

import com.badlogic.gdx.utils.JsonReader;
import com.badlogic.gdx.utils.JsonValue;
import com.esotericsoftware.kryonet.Connection;

import java.util.Locale;

/**
 * Hệ thống Mở rộng Hành trang / Rương đồ (40 -> 80 ô) & Túi đậu thần #244 (20 -> 99 viên) (<= 400 dòng):
 *  - Mua mở rộng trực tiếp tại Mr. Satan (#25) theo bậc giá Ngọc (Hành trang) / Vàng (Rương) & Túi đậu 99 (100 Ngọc).
 *  - Dùng vật phẩm Mở rộng hành trang (#243) & Túi đậu thần (#244) từ Hành trang.
 *  - Lưu/đọc bagCapacity, boxCapacity, hasBeanPouch99 trong JSON nhân vật tương thích save cũ 40/40.
 */
public final class BagExpansionManager {
    public static final int DEFAULT_BAG_SLOTS = 40;
    public static final int MAX_BAG_SLOTS = 80;
    public static final int DEFAULT_BOX_SLOTS = 40;
    public static final int MAX_BOX_SLOTS = 80;
    public static final int DEFAULT_MAX_BEANS_IN_BAG = 20;
    public static final int POUCH_MAX_BEANS_IN_BAG = 99;
    public static final int ITEM_EXPAND_BAG = 243;
    public static final int ITEM_BEAN_POUCH = 244;
    public static final int BEAN_POUCH_GEM_PRICE = 100;
    public static final int NPC_SATAN_ID = 25;
    public static final String MENU_OPEN_OPT = "Mở rộng Hành trang / Rương";

    private BagExpansionManager() {}

    public static int getNextBagGemCost(int currentCap) {
        if (currentCap >= MAX_BAG_SLOTS) return -1;
        if (currentCap < 50) return 10;
        if (currentCap < 60) return 20;
        if (currentCap < 70) return 35;
        return 50;
    }

    public static long getNextBoxGoldCost(int currentCap) {
        if (currentCap >= MAX_BOX_SLOTS) return -1L;
        if (currentCap < 50) return 5_000_000L;
        if (currentCap < 60) return 10_000_000L;
        if (currentCap < 70) return 20_000_000L;
        return 35_000_000L;
    }

    public static PlayerAccount.ItemInst[] resizeItemArray(PlayerAccount.ItemInst[] src, int newCap) {
        int clamped = Math.max(DEFAULT_BAG_SLOTS, Math.min(MAX_BAG_SLOTS, newCap));
        PlayerAccount.ItemInst[] out = new PlayerAccount.ItemInst[clamped];
        if (src != null) {
            System.arraycopy(src, 0, out, 0, Math.min(src.length, clamped));
        }
        return out;
    }

    public static int getMaxBeansInBag(PlayerAccount p) {
        return (FeatureFlags.ENABLE_BAG_EXPANSION && p != null && p.hasBeanPouch99)
            ? POUCH_MAX_BEANS_IN_BAG
            : DEFAULT_MAX_BEANS_IN_BAG;
    }

    static boolean alreadyHasBeanPouch(PlayerAccount p) {
        if (p == null) return false;
        synchronized (p) {
            return p.hasBeanPouch99 || hasItemInArray(p.bagItems, ITEM_BEAN_POUCH) || hasItemInArray(p.boxItems, ITEM_BEAN_POUCH);
        }
    }

    private static boolean hasItemInArray(PlayerAccount.ItemInst[] arr, int templateId) {
        if (arr == null) return false;
        for (PlayerAccount.ItemInst it : arr) {
            if (it != null && it.templateId == templateId && it.quantity > 0) return true;
        }
        return false;
    }

    public static boolean rejectDuplicateBeanPouchBuy(Connection conn, PlayerAccount p, int templateId) {
        if (p == null || templateId != ITEM_BEAN_POUCH || !alreadyHasBeanPouch(p)) return false;
        PacketWriter.sendToast(conn != null ? conn : p.conn,
            p.hasBeanPouch99 ? "Bạn đã mở khóa Túi đậu thần 99 viên rồi!"
                : "Bạn đã có Túi đậu thần trong Hành trang hoặc Rương rồi!");
        return true;
    }

    public static void openExpansionMenu(Connection conn, PlayerAccount p, int npcId) {
        if (!FeatureFlags.ENABLE_BAG_EXPANSION || p == null || npcId != NPC_SATAN_ID) return;
        Connection targetConn = (conn != null) ? conn : p.conn;
        if (!TitleWingEquipManager.isSatanShopMap(p.mapId)) {
            p.pendingBagExpandMenu = false;
            PacketWriter.sendToast(targetConn, "Vui lòng gặp Mr. Satan tại Đảo Kame hoặc Siêu Thị để mở rộng!");
            return;
        }
        final int bagCap, boxCap;
        final boolean hasPouch;
        synchronized (p) {
            bagCap = p.bagItems != null ? p.bagItems.length : DEFAULT_BAG_SLOTS;
            boxCap = p.boxItems != null ? p.boxItems.length : DEFAULT_BOX_SLOTS;
            hasPouch = p.hasBeanPouch99;
        }
        int bagCost = getNextBagGemCost(bagCap);
        long boxCost = getNextBoxGoldCost(boxCap);
        int beanCap = hasPouch ? POUCH_MAX_BEANS_IN_BAG : DEFAULT_MAX_BEANS_IN_BAG;
        String text = "Hành trang: " + bagCap + "/" + MAX_BAG_SLOTS + " ô | Rương đồ: " + boxCap + "/" + MAX_BOX_SLOTS
            + " ô | Túi đậu: " + beanCap + "/" + POUCH_MAX_BEANS_IN_BAG + " viên";
        String opt0 = (bagCost > 0) ? ("Mở +1 ô Hành trang (" + bagCost + " Ngọc)") : "Hành trang tối đa (80/80)";
        String opt1 = (boxCost > 0L) ? ("Mở +1 ô Rương (" + formatDots(boxCost) + " Vàng)") : "Rương đồ tối đa (80/80)";
        String[] opts = hasPouch
            ? new String[]{opt0, opt1, "Đóng"}
            : new String[]{opt0, opt1, "Mua Túi đậu 99 (" + BEAN_POUCH_GEM_PRICE + " Ngọc)", "Đóng"};

        DataMain.NpcTemplateDef npc = DataMain.NPCS.get(NPC_SATAN_ID);
        String npcName = (npc != null && npc.name != null && !npc.name.isEmpty()) ? npc.name : "Mr. Satan";
        String portraitStr = (npc != null && npc.portraitFrame > 0) ? String.valueOf(npc.portraitFrame) : "302500";
        p.pendingPetChangeConfirm = false;
        p.lastNpcMenuOpts = opts;
        p.lastNpcId = NPC_SATAN_ID;
        p.pendingBagExpandMenu = true;
        PacketWriter.send(targetConn, 54, out -> {
            out.writeByte(1);
            out.writeInt(NPC_SATAN_ID);
            out.writeUTF(portraitStr);
            out.writeUTF(npcName);
            out.writeUTF(text);
            out.writeByte(opts.length);
            for (String op : opts) out.writeUTF(op);
        });
    }

    public static void handleMenuChoice(Connection conn, PlayerAccount p, int choice) {
        if (p == null) return;
        boolean wasPending = p.pendingBagExpandMenu;
        p.pendingBagExpandMenu = false;
        if (!FeatureFlags.ENABLE_BAG_EXPANSION || !wasPending || p.lastNpcId != NPC_SATAN_ID) return;
        Connection targetConn = (conn != null) ? conn : p.conn;
        if (!TitleWingEquipManager.isSatanShopMap(p.mapId)) {
            PacketWriter.sendToast(targetConn, "Vui lòng gặp Mr. Satan tại Đảo Kame hoặc Siêu Thị để mở rộng!");
            return;
        }
        if (PlayerTradeManager.rejectIfTrading(p)) return;

        boolean bagChanged = false, boxChanged = false, success = false;
        String toastMsg = null;
        synchronized (p) {
            if (choice == 0) {
                int curCap = p.bagItems != null ? p.bagItems.length : DEFAULT_BAG_SLOTS;
                int gemCost = getNextBagGemCost(curCap);
                if (gemCost < 0) {
                    toastMsg = "Hành trang đã đạt tối đa " + MAX_BAG_SLOTS + "/" + MAX_BAG_SLOTS + " ô!";
                } else if (p.gem < gemCost) {
                    toastMsg = "Không đủ Ngọc! Cần " + gemCost + " Ngọc (hiện có " + p.gem + " Ngọc).";
                } else {
                    p.gem -= gemCost;
                    p.bagItems = resizeItemArray(p.bagItems, curCap + 1);
                    bagChanged = true;
                    success = true;
                    toastMsg = "Đã mở rộng Hành trang lên " + p.bagItems.length + "/" + MAX_BAG_SLOTS + " ô (-" + gemCost + " Ngọc)!";
                }
            } else if (choice == 1) {
                int curCap = p.boxItems != null ? p.boxItems.length : DEFAULT_BOX_SLOTS;
                long goldCost = getNextBoxGoldCost(curCap);
                if (goldCost < 0L) {
                    toastMsg = "Rương đồ đã đạt tối đa " + MAX_BOX_SLOTS + "/" + MAX_BOX_SLOTS + " ô!";
                } else if (p.gold < goldCost) {
                    toastMsg = "Không đủ Vàng! Cần " + formatDots(goldCost) + " Vàng (hiện có " + formatDots(p.gold) + ").";
                } else {
                    p.gold -= goldCost;
                    p.boxItems = resizeItemArray(p.boxItems, curCap + 1);
                    boxChanged = true;
                    success = true;
                    toastMsg = "Đã mở rộng Rương đồ lên " + p.boxItems.length + "/" + MAX_BOX_SLOTS + " ô (-" + formatDots(goldCost) + " Vàng)!";
                }
            } else if (choice == 2) {
                if (alreadyHasBeanPouch(p)) {
                    toastMsg = p.hasBeanPouch99 ? "Bạn đã kích hoạt Túi đậu thần 99 viên rồi!"
                        : "Bạn đã có Túi đậu thần trong Hành trang hoặc Rương rồi!";
                } else if (p.gem < BEAN_POUCH_GEM_PRICE) {
                    toastMsg = "Không đủ Ngọc! Cần " + BEAN_POUCH_GEM_PRICE + " Ngọc (hiện có " + p.gem + " Ngọc).";
                } else {
                    p.gem -= BEAN_POUCH_GEM_PRICE;
                    p.hasBeanPouch99 = true;
                    success = true;
                    toastMsg = "Đã mua và kích hoạt Túi đậu 99 (-" + BEAN_POUCH_GEM_PRICE + " Ngọc)!";
                }
            }
        }

        if (!success) {
            if (toastMsg != null) PacketWriter.sendToast(targetConn, toastMsg);
            return;
        }
        if (bagChanged) PacketWriter.sendBagItems(targetConn, p);
        if (boxChanged) PacketWriter.sendBoxItems(targetConn, p);
        PacketWriter.sendCurrencies(targetConn, p);
        p.save();
        if (toastMsg != null) PacketWriter.sendToast(targetConn, toastMsg);
        openExpansionMenu(targetConn, p, NPC_SATAN_ID);
    }

    public static void useBagExpandItem(Connection conn, PlayerAccount p, int bagSlot, DataMain.ItemTemplateDef tpl) {
        if (!FeatureFlags.ENABLE_BAG_EXPANSION || p == null || PlayerTradeManager.rejectIfTrading(p)) return;
        Connection targetConn = (conn != null) ? conn : p.conn;
        final String toastMsg;
        final boolean consumed;
        synchronized (p) {
            if (p.bagItems == null || bagSlot < 0 || bagSlot >= p.bagItems.length) return;
            PlayerAccount.ItemInst it = p.bagItems[bagSlot];
            if (it == null || it.templateId != ITEM_EXPAND_BAG) return;
            if (it.quantity <= 0) { p.bagItems[bagSlot] = null; return; }
            if (p.bagItems.length >= MAX_BAG_SLOTS) {
                consumed = false;
                toastMsg = "Hành trang đã đạt tối đa " + MAX_BAG_SLOTS + "/" + MAX_BAG_SLOTS + " ô!";
            } else {
                it.quantity -= 1;
                if (it.quantity <= 0) p.bagItems[bagSlot] = null;
                p.bagItems = resizeItemArray(p.bagItems, p.bagItems.length + 1);
                consumed = true;
                toastMsg = "Đã mở rộng Hành trang lên " + p.bagItems.length + "/" + MAX_BAG_SLOTS + " ô!";
            }
        }
        if (!consumed) {
            PacketWriter.sendToast(targetConn, toastMsg);
            return;
        }
        PacketWriter.sendBagItems(targetConn, p);
        PacketWriter.sendItemShortcuts(targetConn, p);
        p.save();
        PacketWriter.sendToast(targetConn, toastMsg);
    }

    public static void useBeanPouchItem(Connection conn, PlayerAccount p, int bagSlot, DataMain.ItemTemplateDef tpl) {
        if (!FeatureFlags.ENABLE_BAG_EXPANSION || p == null || PlayerTradeManager.rejectIfTrading(p)) return;
        Connection targetConn = (conn != null) ? conn : p.conn;
        final String toastMsg;
        final boolean consumed;
        synchronized (p) {
            if (p.bagItems == null || bagSlot < 0 || bagSlot >= p.bagItems.length) return;
            PlayerAccount.ItemInst it = p.bagItems[bagSlot];
            if (it == null || it.templateId != ITEM_BEAN_POUCH) return;
            if (it.quantity <= 0) { p.bagItems[bagSlot] = null; return; }
            if (p.hasBeanPouch99) {
                consumed = false;
                toastMsg = "Bạn đã kích hoạt Túi đậu thần 99 viên rồi!";
            } else {
                it.quantity -= 1;
                if (it.quantity <= 0) p.bagItems[bagSlot] = null;
                p.hasBeanPouch99 = true;
                consumed = true;
                toastMsg = "Đã kích hoạt Túi đậu thần! Hành trang có thể mang tối đa " + POUCH_MAX_BEANS_IN_BAG + " Đậu thần.";
            }
        }
        if (!consumed) {
            PacketWriter.sendToast(targetConn, toastMsg);
            return;
        }
        PacketWriter.sendBagItems(targetConn, p);
        PacketWriter.sendItemShortcuts(targetConn, p);
        p.save();
        PacketWriter.sendToast(targetConn, toastMsg);
    }

    public static void appendExpansionJson(PlayerAccount p, StringBuilder sb) {
        if (p == null || sb == null) return;
        PlayerAccount.ItemInst[] bag = p.bagItems, box = p.boxItems;
        int bagCap = bag != null ? Math.max(DEFAULT_BAG_SLOTS, Math.min(MAX_BAG_SLOTS, bag.length)) : DEFAULT_BAG_SLOTS;
        int boxCap = box != null ? Math.max(DEFAULT_BOX_SLOTS, Math.min(MAX_BOX_SLOTS, box.length)) : DEFAULT_BOX_SLOTS;
        sb.append("  \"bagCapacity\": ").append(bagCap).append(",\n");
        sb.append("  \"boxCapacity\": ").append(boxCap).append(",\n");
        sb.append("  \"hasBeanPouch99\": ").append(p.hasBeanPouch99).append(",\n");
    }

    public static void prepareCapacitiesBeforeLoad(PlayerAccount p, String json) {
        if (p == null) return;
        JsonValue r = null;
        if (json != null && !json.trim().isEmpty()) {
            try { r = new JsonReader().parse(json); } catch (Exception ignored) {}
        }
        prepareCapacitiesBeforeLoad(p, r);
    }

    public static void prepareCapacitiesBeforeLoad(PlayerAccount p, JsonValue r) {
        if (p == null) return;
        int bagCap = DEFAULT_BAG_SLOTS, boxCap = DEFAULT_BOX_SLOTS;
        boolean pouch = false;
        if (r != null && r.isObject()) {
            bagCap = readCapacity(r, "bagCapacity", "bagItems", DEFAULT_BAG_SLOTS, MAX_BAG_SLOTS);
            boxCap = readCapacity(r, "boxCapacity", "boxItems", DEFAULT_BOX_SLOTS, MAX_BOX_SLOTS);
            JsonValue pv = r.get("hasBeanPouch99");
            pouch = (pv != null && pv.isBoolean()) && pv.asBoolean();
        }
        synchronized (p) {
            p.bagItems = resizeItemArray(p.bagItems, bagCap);
            p.boxItems = resizeItemArray(p.boxItems, boxCap);
            p.hasBeanPouch99 = pouch;
        }
    }

    private static int readCapacity(JsonValue r, String capKey, String arrKey, int defCap, int maxCap) {
        int cap = defCap;
        JsonValue v = r.get(capKey);
        if (v != null && v.isNumber() && (!v.isDouble() || Double.isFinite(v.asDouble()))) {
            cap = (int) Math.max(defCap, Math.min(maxCap, v.asLong()));
        }
        JsonValue arr = r.get(arrKey);
        if (arr != null && arr.isArray()) cap = Math.max(cap, Math.min(maxCap, arr.size));
        return Math.max(defCap, Math.min(maxCap, cap));
    }

    private static String formatDots(long val) {
        return String.format(Locale.US, "%,d", val).replace(',', '.');
    }
}
