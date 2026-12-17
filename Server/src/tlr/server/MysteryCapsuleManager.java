package tlr.server;

import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Cơ chế Máy dò Capsule (#316) & Capsule Kỳ Bí (#505) bên Vùng Tương Lai Đổ Nát (#44..#48).
 * Khóa công tắc qua FeatureFlags.ENABLE_MYSTERY_CAPSULE.
 */
public final class MysteryCapsuleManager {
    public static final int ITEM_CAPSULE_DETECTOR = 316;
    public static final int ITEM_MYSTERY_CAPSULE = 505;
    public static final long DETECTOR_DURATION_MS = 30L * 60_000L;
    public static final long DETECTOR_SHOP_GOLD_PRICE = 50_000L;

    private static final int[] COMBAT_BUFF_POOL = { 320, 317, 318, 308 };

    private MysteryCapsuleManager() {}

    /**
     * Tỷ lệ rơi Capsule Kỳ Bí (#505):
     *  - Quái thường (variantId == 0): 18% (0..17)
     *  - Tinh Anh    (variantId == 1): 45% (0..44)
     *  - Thủ Lĩnh    (variantId == 2): 80% (0..79)
     */
    public static boolean rollDropMysteryCapsule(int variantId, int roll0To99) {
        if (roll0To99 < 0 || roll0To99 >= 100) return false;
        if (variantId == 2) return roll0To99 < 80;
        if (variantId == 1) return roll0To99 < 45;
        return roll0To99 < 18;
    }

    /** Phân nhóm phần thưởng mở #505 theo tỷ lệ 30 / 20 / 15 / 15 / 8 / 8 / 4%. */
    public static int rollRewardBucket(int roll0To99) {
        if (roll0To99 < 30) return 0; // 30% Vàng
        if (roll0To99 < 50) return 1; // 20% Đá cực quang xanh (#102)
        if (roll0To99 < 65) return 2; // 15% Đá ngũ sắc Lv2..4
        if (roll0To99 < 80) return 3; // 15% Phiếu buff chiến đấu
        if (roll0To99 < 88) return 4; // 8% Đá cực quang xanh (#102) / Ngọc Rồng 5-7 sao
        if (roll0To99 < 96) return 5; // 8% Ngọc xanh (1..5)
        return 6;                     // 4% Thỏi vàng (#175)
    }

    public static void tryDropMysteryCapsule(
        GameWorld.ZoneInstance z, List<GameWorld.GroundDrop> spawned,
        PlayerAccount killer, GameWorld.LiveMob m, float dropX, float dropY, long now
    ) {
        if (!FeatureFlags.ENABLE_MYSTERY_CAPSULE || z == null || spawned == null || killer == null || m == null) return;
        if (m.isWorldBoss || m.templateId == 20 || m.templateId == 95) return;
        if (!WorldRegions.isFutureWastelandMap(z.mapId)) return;
        if (!killer.hasActiveItemBuff(ITEM_CAPSULE_DETECTOR, now)) return;
        if (!DataMain.ITEMS.containsKey(ITEM_MYSTERY_CAPSULE)) return;
        if (!rollDropMysteryCapsule(m.variantId, ThreadLocalRandom.current().nextInt(100))) return;
        MobDropPickupManager.spawnDrop(z, spawned, ITEM_MYSTERY_CAPSULE, 1, 0L, dropX + 32f, dropY, killer.playerId, now);
    }

    public static void openMysteryCapsule(PlayerAccount p, int bagIdx) {
        if (p == null || p.bagItems == null || bagIdx < 0 || bagIdx >= p.bagItems.length) return;
        if (!FeatureFlags.ENABLE_MYSTERY_CAPSULE) {
            PacketWriter.sendToast(p.conn, "Tính năng Capsule Kỳ Bí hiện chưa mở!");
            return;
        }
        final String toastMsg;
        synchronized (p) {
            PlayerAccount.ItemInst it = p.bagItems[bagIdx];
            if (it == null || it.templateId != ITEM_MYSTERY_CAPSULE || it.quantity <= 0) return;

            int emptySlots = countEmptyBagSlots(p);
            if (it.quantity > 1 && emptySlots < 1) {
                PacketWriter.sendToast(p.conn, "Cần ít nhất 1 ô trống trong hành trang để mở Capsule Kỳ Bí!");
                return;
            }

            it.quantity -= 1;
            if (it.quantity <= 0) p.bagItems[bagIdx] = null;

            ThreadLocalRandom rng = ThreadLocalRandom.current();
            int bucket = rollRewardBucket(rng.nextInt(100));
            switch (bucket) {
                case 0: {
                    long goldGain = 500_000L + rng.nextLong(1_500_001L);
                    p.gold += goldGain;
                    toastMsg = "Mở Capsule Kỳ Bí: +" + String.format("%,d", goldGain) + " Vàng!";
                    break;
                }
                case 1: {
                    int qty = 2 + rng.nextInt(3);
                    p.addItemToBag(new PlayerAccount.ItemInst(ForgeConfig.ITEM_AURORA_STONE, qty));
                    toastMsg = "Mở Capsule Kỳ Bí: +" + qty + " Đá cực quang xanh!";
                    break;
                }
                case 2: {
                    int stoneId = ForgeConfig.getStoneTemplateId(rng.nextInt(5), 2 + rng.nextInt(3));
                    p.addItemToBag(new PlayerAccount.ItemInst(stoneId, 1));
                    DataMain.ItemTemplateDef stTpl = DataMain.ITEMS.get(stoneId);
                    toastMsg = "Mở Capsule Kỳ Bí: nhận " + (stTpl != null ? stTpl.name : "Đá ngũ sắc") + "!";
                    break;
                }
                case 3: {
                    int buffId = COMBAT_BUFF_POOL[rng.nextInt(COMBAT_BUFF_POOL.length)];
                    p.addItemToBag(new PlayerAccount.ItemInst(buffId, 1));
                    DataMain.ItemTemplateDef bTpl = DataMain.ITEMS.get(buffId);
                    toastMsg = "Mở Capsule Kỳ Bí: nhận " + (bTpl != null ? bTpl.name : "Vật phẩm bổ trợ") + "!";
                    break;
                }
                case 4: {
                    int itemId = rng.nextBoolean() ? ForgeConfig.ITEM_AURORA_STONE : (186 + rng.nextInt(3));
                    p.addItemToBag(new PlayerAccount.ItemInst(itemId, 1));
                    DataMain.ItemTemplateDef rTpl = DataMain.ITEMS.get(itemId);
                    toastMsg = "Mở Capsule Kỳ Bí: nhận 1 " + (rTpl != null ? rTpl.name : ("Vật phẩm #" + itemId)) + "!";
                    break;
                }
                case 5: {
                    int gemGain = 1 + rng.nextInt(5);
                    p.gem += gemGain;
                    toastMsg = "Mở Capsule Kỳ Bí: +" + gemGain + " Ngọc xanh!";
                    break;
                }
                default: {
                    p.addItemToBag(new PlayerAccount.ItemInst(175, 1));
                    toastMsg = "TUYỆT VỜI! Mở Capsule Kỳ Bí trúng 1 Thỏi vàng (1.000.000 Vàng)!";
                    break;
                }
            }

            PacketWriter.sendCurrencies(p.conn, p);
            PacketWriter.sendBagItems(p.conn, p);
            PacketWriter.sendItemShortcuts(p.conn, p);
            PacketWriter.sendToast(p.conn, toastMsg);
        }
        p.save();
    }

    private static int countEmptyBagSlots(PlayerAccount p) {
        int empty = 0;
        for (PlayerAccount.ItemInst slot : p.bagItems) {
            if (slot == null) empty++;
        }
        return empty;
    }
}
