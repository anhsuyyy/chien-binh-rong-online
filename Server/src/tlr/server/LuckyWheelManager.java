package tlr.server;

import java.io.DataInputStream;
import java.io.IOException;
import java.util.*;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Vòng Quay May Mắn 16 ô (cmd=19, <= 360 dòng):
 *  - Khớp agr / aor / ady.bw: 16 ô phần thưởng (0..15), sub=0 nạp bảng, sub=1 quay x1 (10 Ngọc), sub=2 quay x20 (180 Ngọc).
 *  - Khi quay: trừ Ngọc trước khi trao quà, cuối lượt gọi PlayerSaveScheduler.requestUrgentSave(p); đầy túi fallback MailboxManager.sendSystemMail.
 */
public final class LuckyWheelManager {
    public static final int SLOT_COUNT = 16;
    public static final int SPIN_1_GEM_COST = 10;
    public static final int SPIN_20_GEM_COST = 180;

    static final class WheelSlot {
        final int templateId;
        final int quantity;
        final int weight;
        final boolean rareNotice;

        WheelSlot(int templateId, int quantity, int weight, boolean rareNotice) {
            this.templateId = templateId;
            this.quantity = quantity;
            this.weight = weight;
            this.rareNotice = rareNotice;
        }
    }

    static final WheelSlot[] SLOTS = {
        new WheelSlot(170, 500_000, 180, false),    // 0: 500k Vàng
        new WheelSlot(317, 2, 120, false),          // 1: 2 Bổ huyết
        new WheelSlot(318, 2, 120, false),          // 2: 2 Bổ khí
        new WheelSlot(188, 1, 110, false),          // 3: Ngọc rồng 7 sao
        new WheelSlot(174, 15, 90, false),          // 4: 15 Ngọc
        new WheelSlot(320, 2, 85, false),           // 5: 2 Cuồng nộ
        new WheelSlot(308, 2, 85, false),           // 6: 2 Giáp Xên Bọ Hung
        new WheelSlot(187, 1, 75, false),           // 7: Ngọc rồng 6 sao
        new WheelSlot(170, 2_000_000, 55, false),   // 8: 2M Vàng
        new WheelSlot(448, 1, 40, false),           // 9: Bùa gỡ đá khảm
        new WheelSlot(186, 1, 35, false),           // 10: Ngọc rồng 5 sao
        new WheelSlot(102, 1, 20, true),            // 11: Đá cực quang xanh
        new WheelSlot(239, 1, 20, true),            // 12: Đá bảo vệ
        new WheelSlot(185, 1, 18, true),            // 13: Ngọc rồng 4 sao
        new WheelSlot(174, 50, 10, true),           // 14: 50 Ngọc
        new WheelSlot(170, 10_000_000, 5, true)     // 15: 10M Vàng (Jackpot)
    };

    private static final int TOTAL_WEIGHT;
    static {
        int sum = 0;
        for (WheelSlot s : SLOTS) sum += s.weight;
        TOTAL_WEIGHT = sum;
    }

    private LuckyWheelManager() {}

    public static void openWheel(PlayerAccount p) {
        if (!FeatureFlags.ENABLE_LUCKY_WHEEL || p == null || !p.hasCharacter) return;
        sendWheelConfig(p);
        if (p.conn != null && p.conn.isConnected()) {
            PacketWriter.send(p.conn, 19, out -> out.writeByte(1));
        }
    }

    public static void handleCmd19(PlayerAccount p, DataInputStream in) throws IOException {
        if (!FeatureFlags.ENABLE_LUCKY_WHEEL || p == null || !p.hasCharacter || in == null) return;
        byte sub = in.readByte();
        if (sub == 0) {
            openWheel(p);
        } else if (sub == 1) {
            handleSpin(p, 1, SPIN_1_GEM_COST);
        } else if (sub == 2) {
            handleSpin(p, 20, SPIN_20_GEM_COST);
        }
    }

    static void sendWheelConfig(PlayerAccount p) {
        if (p == null || p.conn == null || !p.conn.isConnected()) return;
        PacketWriter.send(p.conn, 19, out -> {
            out.writeByte(0);
            out.writeByte(SLOT_COUNT);
            for (int i = 0; i < SLOT_COUNT; i++) {
                PacketWriter.writeItem(out, new PlayerAccount.ItemInst(SLOTS[i].templateId, SLOTS[i].quantity));
            }
        });
        PacketWriter.send(p.conn, 19, out -> {
            out.writeByte(4);
            out.writeUTF("[#FFE6A8][150%]Vòng quay may mắn\nQuay 1 lần (" + SPIN_1_GEM_COST + " Ngọc) - Quay 20 lần (" + SPIN_20_GEM_COST + " Ngọc)");
            out.writeUTF("Quay 1 lần (" + SPIN_1_GEM_COST + "N)");
            out.writeUTF("Quay 20 lần (" + SPIN_20_GEM_COST + "N)");
        });
    }

    private static void handleSpin(PlayerAccount p, int spinCount, int gemCost) {
        if (Password2Manager.rejectIfLocked(p, "quay Vòng Quay May Mắn")) return;
        if (FeatureFlags.ENABLE_PLAYER_TRADE && PlayerTradeManager.rejectIfTrading(p)) return;
        boolean enoughGem = false;
        synchronized (p) {
            if (p.gem >= gemCost) {
                p.gem -= gemCost;
                enoughGem = true;
            }
        }
        if (!enoughGem) {
            toast(p, "Cần đủ " + gemCost + " Ngọc để quay " + spinCount + " lần!");
            return;
        }

        int[] rolledIdx = new int[spinCount];
        for (int i = 0; i < spinCount; i++) rolledIdx[i] = rollSlotIndex();

        List<PlayerAccount.ItemInst> overflowMail = new ArrayList<>();
        long addGold = 0L, addGem = 0L;
        int highlightIdx = rolledIdx[0];

        synchronized (p) {
            for (int idx : rolledIdx) {
                WheelSlot ws = SLOTS[idx];
                if (ws.weight < SLOTS[highlightIdx].weight) highlightIdx = idx;
                if (ws.templateId == MailboxManager.ITEM_GOLD) {
                    addGold = MailboxManager.safeAdd(addGold, ws.quantity);
                } else if (ws.templateId == MailboxManager.ITEM_GEM) {
                    addGem = MailboxManager.safeAdd(addGem, ws.quantity);
                } else {
                    PlayerAccount.ItemInst reward = new PlayerAccount.ItemInst(ws.templateId, ws.quantity);
                    if (p.addItemToBag(reward) < 0) overflowMail.add(reward);
                }
            }
            p.gold = MailboxManager.safeAdd(p.gold, addGold);
            p.gem = MailboxManager.safeAdd(p.gem, addGem);
        }
        PlayerSaveScheduler.requestUrgentSave(p);

        if (!overflowMail.isEmpty()) {
            MailboxManager.sendSystemMail(
                p.playerId,
                "Quà Vòng Quay May Mắn",
                "Hành trang đầy, phần thưởng Vòng Quay May Mắn đã được gửi qua Hòm thư.",
                overflowMail
            );
        }

        final int winSlot = highlightIdx;
        String winLabel = formatSlotReward(SLOTS[winSlot]);
        String historyLine = (spinCount == 1)
            ? (p.name + " vừa quay trúng " + winLabel + "!")
            : (p.name + " quay 20 lần (nổi bật: " + winLabel + ")!");

        if (p.conn != null && p.conn.isConnected()) {
            PacketWriter.sendCurrencies(p.conn, p);
            PacketWriter.sendBagItems(p.conn, p);
            PacketWriter.sendItemShortcuts(p.conn, p);
            PacketWriter.send(p.conn, 19, out -> {
                out.writeByte(2);
                out.writeByte(winSlot);
            });
            PacketWriter.send(p.conn, 19, out -> {
                out.writeByte(3);
                out.writeUTF(historyLine);
            });
        }
        if (SLOTS[winSlot].rareNotice) {
            TlrServerMain.broadcastWorldNotice("Chúc mừng " + historyLine);
        }
        toast(p, overflowMail.isEmpty()
            ? ("Chúc mừng bạn trúng " + winLabel + "!")
            : ("Trúng " + winLabel + " (một số quà đã gửi vào Hòm thư vì túi đầy)!"));
    }

    static int rollSlotIndex() {
        int r = ThreadLocalRandom.current().nextInt(TOTAL_WEIGHT);
        int acc = 0;
        for (int i = 0; i < SLOTS.length; i++) {
            acc += SLOTS[i].weight;
            if (r < acc) return i;
        }
        return 0;
    }

    static String formatSlotReward(WheelSlot ws) {
        DataMain.ItemTemplateDef tpl = DataMain.ITEMS.get(ws.templateId);
        String name = tpl != null ? tpl.name : ("#" + ws.templateId);
        if (ws.templateId == MailboxManager.ITEM_GOLD || ws.templateId == MailboxManager.ITEM_GEM) {
            return String.format(Locale.US, "%,d %s", ws.quantity, name);
        }
        return ws.quantity > 1 ? (ws.quantity + "x " + name) : name;
    }

    private static void toast(PlayerAccount p, String msg) {
        if (p != null && p.conn != null && p.conn.isConnected() && msg != null && !msg.isEmpty()) {
            PacketWriter.sendToast(p.conn, msg);
        }
    }
}
