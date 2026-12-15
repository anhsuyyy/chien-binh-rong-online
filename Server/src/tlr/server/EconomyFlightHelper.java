package tlr.server;

import com.badlogic.gdx.utils.JsonValue;

import java.time.LocalDate;
import java.time.ZoneId;

/**
 * Helper Kinh tế & Tiêu hao KI bay (Cụm 2A, <= 380 dòng):
 *  - Hạn mức #175 Thỏi vàng (1.000.000 Vàng/thỏi, tối đa 20 thỏi/ngày theo giờ VN Asia/Ho_Chi_Minh).
 *  - Định giá bán vật phẩm vào Shop NPC (25% giá Shop Vàng, phẩm chất & +1..+10 đồ rơi, 500V/Ngọc).
 *  - Tiêu hao 2% MaxKI/s (tối thiểu 15 KI/s) khi bay không dùng Thú cưỡi/Ván bay miễn phí KI.
 */
public final class EconomyFlightHelper {
    public static final int ITEM_GOLD_BAR = 175;
    public static final long GOLD_BAR_VALUE = 1_000_000L;
    public static final int GOLD_BAR_DAILY_LIMIT = 20;
    public static final ZoneId VN_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

    public static final long FLIGHT_DRAIN_INTERVAL_MS = 1_000L;
    public static final long FLIGHT_MIN_DRAIN_MP = 15L;
    public static final long FLIGHT_TOAST_COOLDOWN_MS = 3_000L;

    private EconomyFlightHelper() {}

    // ==================== 1. HẠN MỨC #175 THỎI VÀNG (20 THỎI / NGÀY VN) ====================

    public static String todayVnDate() {
        return LocalDate.now(VN_ZONE).toString();
    }

    private static void ensureGoldBarDayLocked(PlayerAccount p, String today) {
        if (!today.equals(p.goldBarUsedDate)) {
            p.goldBarUsedDate = today;
            p.goldBarUsedCount = 0;
        } else if (p.goldBarUsedCount < 0) {
            p.goldBarUsedCount = 0;
        }
    }

    public static int getRemainingGoldBarQuota(PlayerAccount p) {
        if (p == null) return 0;
        synchronized (p) {
            ensureGoldBarDayLocked(p, todayVnDate());
            return Math.max(0, GOLD_BAR_DAILY_LIMIT - p.goldBarUsedCount);
        }
    }

    public static boolean tryConsumeGoldBarQuota(PlayerAccount p, int count) {
        if (p == null || count <= 0 || count > GOLD_BAR_DAILY_LIMIT) return false;
        synchronized (p) {
            ensureGoldBarDayLocked(p, todayVnDate());
            if (p.goldBarUsedCount + count > GOLD_BAR_DAILY_LIMIT) return false;
            p.goldBarUsedCount += count;
            return true;
        }
    }

    public static void useGoldBar(PlayerAccount p, int bagIdx) {
        if (p == null || PlayerTradeManager.rejectIfTrading(p)) return;
        final String toastMsg;
        synchronized (p) {
            if (p.bagItems == null || bagIdx < 0 || bagIdx >= p.bagItems.length) return;
            PlayerAccount.ItemInst it = p.bagItems[bagIdx];
            if (it == null || it.templateId != ITEM_GOLD_BAR || it.quantity <= 0) return;
            if (!tryConsumeGoldBarQuota(p, 1)) {
                PacketWriter.sendToast(p.conn, "Bạn đã dùng hết hạn mức 20 Thỏi vàng hôm nay! Quay lại sau 00:00.");
                return;
            }
            it.quantity -= 1;
            if (it.quantity <= 0) p.bagItems[bagIdx] = null;
            p.gold = (p.gold > Long.MAX_VALUE - GOLD_BAR_VALUE) ? Long.MAX_VALUE : (p.gold + GOLD_BAR_VALUE);
            toastMsg = "+1.000.000 Vàng! (Hôm nay đã dùng " + p.goldBarUsedCount + "/" + GOLD_BAR_DAILY_LIMIT + " thỏi)";
            PacketWriter.sendCurrencies(p.conn, p);
            PacketWriter.sendBagItems(p.conn, p);
            PacketWriter.sendItemShortcuts(p.conn, p);
            PacketWriter.sendToast(p.conn, toastMsg);
            p.save();
        }
    }

    // ==================== 2. GIÁ BÁN ĐỒ VÀO SHOP NPC (25% & CHỐNG LÁCH #175) ====================

    private static long getGoldShopBasePrice(DataMain.ItemTemplateDef tpl) {
        if (tpl == null || ShopManager.isBaseGemShopItem(tpl.id)) return 0L;
        int id = tpl.id;
        boolean soldInGoldShop = ExtendedEquipManager.isWinterCoatId(id)
            || id == TrainingArmorManager.ITEM_TIER1_10PCT
            || id == TrainingArmorManager.ITEM_TIER2_20PCT
            || id == TrainingArmorManager.ITEM_TIER3_30PCT
            || PetGearTierManager.isPetDedicatedEquip(id)
            || (tpl.type >= 1 && tpl.type <= 4 && tpl.classId >= 1 && tpl.classId <= 5)
            || id == 189 || id == 190 || id == 191 || id == 224
            || id == 193 || id == 373
            || id == MysteryCapsuleManager.ITEM_CAPSULE_DETECTOR
            || id == 207;
        if (!soldInGoldShop) return 0L;
        long basePrice = ShopManager.getBaseItemShopPrice(id, 170);
        long effPrice = ShopManager.getItemShopPrice(id, 170);
        return (basePrice > 0L && effPrice > 0L) ? Math.min(basePrice, effPrice) : basePrice;
    }

    public static long computeUnitSellPrice(PlayerAccount.ItemInst inst, DataMain.ItemTemplateDef tpl) {
        if (tpl == null) return 500L;
        int id = tpl.id;
        if (id == 337) return 5_000_000L;
        if (id == 338) return 1_000_000L;
        if (id == ITEM_GOLD_BAR) return GOLD_BAR_VALUE;

        long baseGoldPrice = getGoldShopBasePrice(tpl);
        boolean isEquip = (tpl.type >= 1 && tpl.type <= 4) || (tpl.classId >= 6 && tpl.classId <= 11);
        if (isEquip) {
            int opt126 = PetGearTierManager.isPetDedicatedEquip(id)
                ? PetGearTierManager.getEffectiveReqLevel(inst)
                : PetGearTierManager.getRawOptParam(inst, ForgeConfig.OPT_PET_GEAR_REQ_LV, 0);
            int effectiveLv = Math.max(1, Math.max(tpl.levelReq, opt126));
            long base = (baseGoldPrice > 0L)
                ? Math.max(500L, baseGoldPrice / 4L)
                : Math.max(500L, effectiveLv * 200L);
            // OPT_QUALITY (124): 0=Trắng (1.0x), 1=Vàng (1.5x), 2=Đỏ (2.5x)
            int quality = ForgeSystem.getOptParam(inst, ForgeConfig.OPT_QUALITY);
            double mult = (quality >= 2) ? 2.5 : (quality == 1 ? 1.5 : 1.0);
            long price = Math.max(500L, Math.round(base * mult));
            int upLv = ForgeSystem.getUpgradeLevel(inst);
            if (upLv > 0) price += upLv * 25_000L;
            return price;
        }

        if (baseGoldPrice > 0L) {
            return Math.max(500L, baseGoldPrice / 4L);
        }
        if (ShopManager.isBaseGemShopItem(id)) {
            long baseGemPrice = ShopManager.getBaseItemShopPrice(id, 174);
            if (baseGemPrice > 0L) {
                return Math.max(1_000L, Math.min(500_000L, baseGemPrice * 500L));
            }
        }
        return 500L;
    }

    public static void handleShopSell(PlayerAccount p, int slotIdx, byte container) {
        if (p == null || PlayerTradeManager.rejectIfTrading(p) || container != 1 || p.bagItems == null
                || slotIdx < 0 || slotIdx >= p.bagItems.length) {
            return;
        }
        synchronized (p) {
            PlayerAccount.ItemInst soldItem = p.bagItems[slotIdx];
            if (soldItem == null) return;
            if (soldItem.templateId <= 0 || soldItem.quantity <= 0) {
                p.bagItems[slotIdx] = null;
                PacketWriter.sendBagItems(p.conn, p);
                p.save();
                return;
            }
            if (PetManager.rejectIfLastPotaraInFusion(p, soldItem)) return;
            if (CostumeSoulManager.rejectIfHasEmbeddedCostumes(p, soldItem, "bán")) return;
            int soldTplId = soldItem.templateId;
            int soldQty = soldItem.quantity;
            if (soldTplId == ITEM_GOLD_BAR && !tryConsumeGoldBarQuota(p, soldQty)) {
                int rem = getRemainingGoldBarQuota(p);
                PacketWriter.sendToast(p.conn, rem <= 0
                    ? "Bạn đã dùng hết hạn mức 20 Thỏi vàng hôm nay! Quay lại sau 00:00."
                    : "Hôm nay bạn chỉ còn hạn mức " + rem + "/20 Thỏi vàng (không thể bán " + soldQty + " thỏi cùng lúc)!");
                return;
            }
            long unitSell = computeUnitSellPrice(soldItem, DataMain.ITEMS.get(soldTplId));
            long sellGold = (unitSell > Long.MAX_VALUE / soldQty) ? Long.MAX_VALUE : (unitSell * soldQty);
            p.bagItems[slotIdx] = null;
            p.gold = (p.gold > Long.MAX_VALUE - sellGold) ? Long.MAX_VALUE : (p.gold + sellGold);
            TrainingArmorManager.onRemoveFromActiveBag(p, soldItem);
            PacketWriter.sendCurrencies(p.conn, p);
            PacketWriter.sendBagItems(p.conn, p);
            PacketWriter.sendItemShortcuts(p.conn, p);
            PacketWriter.sendToast(p.conn, "Đã bán vật phẩm (+" + sellGold + " Vàng)");
            if (FeatureFlags.ENABLE_STORY_QUESTS) QuestManager.syncCollectQuestProgress(p, soldTplId);
            p.save();
        }
    }

    // ==================== 3. TIÊU HAO KI LIÊN TỤC KHI BAY (2% MAX KI / S) ====================

    public static long computeFlightKiDrainPerSec(PlayerAccount p) {
        if (p == null) return FLIGHT_MIN_DRAIN_MP;
        return Math.max(FLIGHT_MIN_DRAIN_MP, Math.round(p.maxMp * 0.02));
    }

    public static boolean canStartOrKeepFlying(PlayerAccount p) {
        if (p == null || p.hp <= 0L) return false;
        if (ExtendedEquipManager.isFreeFlightMount(p)) return true;
        long minNeed = Math.min(Math.max(1L, p.maxMp), computeFlightKiDrainPerSec(p));
        return p.mp > 0L && p.mp >= minNeed;
    }

    public static void sendFlightToast(PlayerAccount p, String msg, long now) {
        if (p == null || p.conn == null || !p.conn.isConnected()) return;
        if (now - p.lastFlightToastMs < FLIGHT_TOAST_COOLDOWN_MS) return;
        p.lastFlightToastMs = now;
        PacketWriter.sendToast(p.conn, msg);
    }

    public static void onFlightToggled(PlayerAccount p, boolean wasFlying, boolean fly, long now) {
        if (p == null) return;
        if (!fly || ExtendedEquipManager.isFreeFlightMount(p)) {
            p.lastFlightKiDrainMs = 0L;
        } else if (!wasFlying) {
            p.lastFlightKiDrainMs = now;
        }
    }

    private static void broadcastForceLand(PlayerAccount p, GameWorld.ZoneInstance z) {
        if (p == null) return;
        if (z != null) {
            z.broadcast(79, out -> {
                out.writeByte(0);
                out.writeInt(p.playerId);
                out.writeByte(0);
            });
        } else if (p.conn != null) {
            PacketWriter.send(p.conn, 79, out -> {
                out.writeByte(0);
                out.writeInt(p.playerId);
                out.writeByte(0);
            });
        }
    }

    public static boolean handleFlightToggle(PlayerAccount p, GameWorld.ZoneInstance z, boolean wantFly) {
        if (p == null) return false;
        long now = System.currentTimeMillis();
        boolean wasFlying = p.isFlying;
        boolean freeFlight = ExtendedEquipManager.isFreeFlightMount(p);
        boolean fly = wantFly;
        if (wantFly && !freeFlight && !canStartOrKeepFlying(p)) {
            fly = false;
            sendFlightToast(p, "Không đủ KI để bay!", now);
        } else if (wantFly && !wasFlying && !freeFlight) {
            p.mp = Math.max(0L, p.mp - 5L);
            PacketWriter.sendHpMpUpdate(p.conn, p);
        }
        p.isFlying = fly;
        onFlightToggled(p, wasFlying, fly, now);
        final boolean finalFly = fly;
        if (z != null) {
            z.broadcast(79, out -> {
                out.writeByte(0);
                out.writeInt(p.playerId);
                out.writeByte(finalFly ? 1 : 0);
            });
        }
        return finalFly;
    }

    public static boolean filterCmd82Flying(PlayerAccount p, boolean clientFlying, long now) {
        if (p == null || !clientFlying || p.hp <= 0L) {
            if (p != null) p.lastFlightKiDrainMs = 0L;
            return false;
        }
        if (ExtendedEquipManager.isFreeFlightMount(p)) {
            p.lastFlightKiDrainMs = 0L;
            return true;
        }
        if (!p.isFlying) {
            if (!canStartOrKeepFlying(p)) {
                GameWorld.ZoneInstance z = GameWorld.ZONES != null ? GameWorld.getZone(p.mapId, p.zoneId) : null;
                broadcastForceLand(p, z);
                sendFlightToast(p, "Không đủ KI để bay!", now);
                p.lastFlightKiDrainMs = 0L;
                return false;
            }
            p.mp = Math.max(0L, p.mp - 5L);
            PacketWriter.sendHpMpUpdate(p.conn, p);
            p.lastFlightKiDrainMs = now;
            return true;
        }
        if (p.mp <= 0L) {
            GameWorld.ZoneInstance z = GameWorld.ZONES != null ? GameWorld.getZone(p.mapId, p.zoneId) : null;
            broadcastForceLand(p, z);
            sendFlightToast(p, "Hết KI! Không thể tiếp tục bay.", now);
            p.lastFlightKiDrainMs = 0L;
            return false;
        }
        return true;
    }

    public static void tickFlightKiDrain(PlayerAccount p, long now) {
        if (p == null || p.isBoss || !p.isFlying || p.hp <= 0L || ExtendedEquipManager.isFreeFlightMount(p)) {
            if (p != null) p.lastFlightKiDrainMs = 0L;
            return;
        }
        if (p.lastFlightKiDrainMs <= 0L) {
            p.lastFlightKiDrainMs = now;
            return;
        }
        if (now - p.lastFlightKiDrainMs < FLIGHT_DRAIN_INTERVAL_MS) {
            return;
        }
        long drain = computeFlightKiDrainPerSec(p);
        p.lastFlightKiDrainMs = now;
        if (p.mp <= drain) {
            p.mp = 0L;
            p.isFlying = false;
            p.lastFlightKiDrainMs = 0L;
            PacketWriter.sendHpMpUpdate(p.conn, p);
            PacketWriter.syncPlayerHpMpToZone(p);
            GameWorld.ZoneInstance z = GameWorld.ZONES != null ? GameWorld.getZone(p.mapId, p.zoneId) : null;
            broadcastForceLand(p, z);
            sendFlightToast(p, "Hết KI! Không thể tiếp tục bay.", now);
        } else {
            p.mp -= drain;
            PacketWriter.sendHpMpUpdate(p.conn, p);
        }
    }

    // ==================== 4. LƯU / ĐỌC TRƯỜNG KINH TẾ & RỒNG THẦN TRONG JSON ====================

    static void appendJsonFields(StringBuilder sb, PlayerAccount p) {
        sb.append("  \"goldBarUsedDate\": ").append(PlayerAccount.q(p.goldBarUsedDate)).append(",\n");
        sb.append("  \"goldBarUsedCount\": ").append(p.goldBarUsedCount).append(",\n");
        sb.append("  \"shenronCooldownUntilMs\": ").append(p.shenronCooldownUntilMs).append(",\n");
        sb.append("  \"shenronBuffType\": ").append(p.shenronBuffType).append(",\n");
        sb.append("  \"shenronBuffUntilMs\": ").append(p.shenronBuffUntilMs).append(",\n");
    }

    static void loadJsonFields(PlayerAccount a, JsonValue r) {
        a.goldBarUsedDate = r.getString("goldBarUsedDate", "");
        a.goldBarUsedCount = Math.max(0, r.getInt("goldBarUsedCount", 0));
        a.shenronCooldownUntilMs = Math.max(0L, r.getLong("shenronCooldownUntilMs", 0L));
        a.shenronBuffType = Math.max(0, r.getInt("shenronBuffType", 0));
        a.shenronBuffUntilMs = Math.max(0L, r.getLong("shenronBuffUntilMs", 0L));
    }
}
