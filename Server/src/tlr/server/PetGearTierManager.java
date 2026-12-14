package tlr.server;

import java.util.*;
import java.util.concurrent.*;

/**
 * Hệ thống Bộ Trang Bị Đệ Tử 6 Loài (#339..#363), Nâng Bậc 6 Tầng (Lv.1->50) tại Quốc Vương Namek (#8),
 * Kích hoạt lại 5 Đá Đệ Tử (#365/#366/#368/#370/#371), Shop 3 Hành Tinh & Phân Tầng Rơi Đồ (<= 400 dòng).
 */
public final class PetGearTierManager {
    private PetGearTierManager() {}

    public static final int MAX_TIER = 5;
    public static final int SHOP_PRICE_GOLD = 20_000;
    public static final int[] TIER_REQ_LEVELS = { 1, 10, 20, 30, 40, 50 };
    public static final int[] STONE_IDS       = { 365, 366, 368, 370, 371 };
    public static final long[] GOLD_COSTS     = { 50_000L, 150_000L, 400_000L, 1_000_000L, 2_500_000L };
    public static final int[] SUCCESS_RATES   = { 80, 60, 40, 20, 10 };

    public static final int[] BASE_AO_DEF   = { 30, 90, 200, 380, 515, 650 };
    public static final int[] BASE_QUAN_HP  = { 1000, 4000, 10000, 20000, 27500, 35000 };
    public static final int[] BASE_QUAN_REG = { 100, 300, 700, 1400, 1950, 2500 };
    public static final int[] BASE_GANG_ATK = { 45, 160, 420, 900, 1300, 1700 };
    public static final int[] BASE_GIAY_KI  = { 800, 3200, 8000, 16000, 22000, 28000 };
    public static final int[] BASE_GIAY_REG = { 100, 300, 700, 1400, 1950, 2500 };

    public static final int[] ALL_PET_GEAR_IDS = {
        339, 340, 341, 342, 343, 344, 345, 346, 347, 348, 349, 350,
        351, 352, 353, 355, 356, 357, 358, 359, 360, 361, 362, 363
    };

    // ==================== 1. PHÂN LOẠI & ÁNH XẠ 6 LOÀI ĐỆ TỬ ====================
    public static boolean isPetDedicatedEquip(int templateId) {
        DataMain.ItemTemplateDef tpl = DataMain.ITEMS.get(templateId);
        return tpl != null && tpl.type >= 1 && tpl.type <= 4 && tpl.classId >= 6 && tpl.classId <= 11;
    }

    public static boolean isPetUpgradeStone(int templateId) {
        for (int id : STONE_IDS) if (id == templateId) return true;
        return false;
    }

    public static int requiredGearClassId(PlayerAccount.PetData pet) {
        if (pet == null) return 6;
        boolean earth = (pet.classId == 4 || pet.classId == 5);
        boolean namek = (pet.classId == 3);
        if (pet.isElite) return earth ? 10 : (namek ? 11 : 9);
        return earth ? 6 : (namek ? 7 : 8);
    }

    public static String speciesNameForGearClass(int gearClassId) {
        switch (gearClassId) {
            case 6:  return "Uub";
            case 7:  return "Kagyu";
            case 8:  return "Tarble";
            case 9:  return "Kyabe";
            case 10: return "Pan";
            case 11: return "Seeker";
            default: return "Đệ tử";
        }
    }

    // ==================== 2. KIỂM TRA MẶC ĐỒ & DI CHUYỂN ĐỒ CŨ AN TOÀN ====================
    public static String validatePetEquip(PlayerAccount p, PlayerAccount.ItemInst item) {
        if (p == null || p.pet == null || !p.pet.exists) return "Bạn chưa có Đệ tử!";
        if (item == null) return "Vật phẩm không hợp lệ!";
        DataMain.ItemTemplateDef tpl = DataMain.ITEMS.get(item.templateId);
        if (tpl == null) return "Vật phẩm không hợp lệ!";
        if (tpl.type >= 1 && tpl.type <= 4) {
            if (!isPetDedicatedEquip(item.templateId)) {
                return "Đệ tử chỉ mặc được trang bị riêng của loài "
                    + PetProfileGrowthService.getPetSpeciesName(p.pet) + ", không mặc được đồ Nhân vật!";
            }
            if (tpl.classId != requiredGearClassId(p.pet)) {
                return "Trang bị này dành riêng cho Đệ tử " + speciesNameForGearClass(tpl.classId) + "!";
            }
            int reqLv = getEffectiveReqLevel(item);
            if (p.pet.level < reqLv) {
                return "Đệ tử cần đạt Cấp " + reqLv + " để mặc trang bị này!";
            }
            return null;
        }
        if (tpl.type == 6) {
            int req = Math.max(1, tpl.levelReq);
            return p.pet.level < req ? ("Đệ tử cần đạt Cấp " + req + " để mặc trang bị này!") : null;
        }
        if (tpl.type == 34) {
            return item.templateId == 458 ? null : "Linh hồn cải trang thường chỉ dùng cho Nhân vật! Đệ tử chỉ dùng Linh hồn cải trang đệ tử.";
        }
        return "Đệ tử chỉ mặc được 6 ô: Áo, Quần, Găng, Giày, Cải trang và Linh hồn cải trang đệ tử!";
    }

    public static int resolvePetStorageSlot(DataMain.ItemTemplateDef tpl) {
        if (tpl == null) return -1;
        if (tpl.type >= 1 && tpl.type <= 4) return tpl.type - 1;
        if (tpl.type == 6) return 4;
        return tpl.type == 34 ? 8 : -1;
    }

    public static boolean migrateLegacyGearOnLoad(PlayerAccount p) {
        if (p == null || p.pet == null || !p.pet.exists) return false;
        boolean moved = false, unreturned = false;
        int reqCls = requiredGearClassId(p.pet);
        for (int idx = 0; idx < 4; idx++) {
            PlayerAccount.ItemInst it = p.pet.bodyItems[idx];
            if (it == null) continue;
            DataMain.ItemTemplateDef tpl = DataMain.ITEMS.get(it.templateId);
            boolean ok = tpl != null && isPetDedicatedEquip(it.templateId) && tpl.type == (idx + 1) && tpl.classId == reqCls;
            if (ok) {
                ensurePetTierOptions(it);
                continue;
            }
            if (returnItemToBagOrBox(p, it)) {
                p.pet.bodyItems[idx] = null;
                moved = true;
            } else {
                unreturned = true;
            }
        }
        PlayerAccount.recalcInlinePetStats(p.pet);
        if (unreturned && p.conn != null) {
            PacketWriter.sendToast(p.conn, "Hành trang và Rương đều đã đầy! Hãy dọn 1 ô trống rồi đăng nhập lại để nhận lại đồ Đệ tử cũ.");
        }
        return moved;
    }

    private static boolean returnItemToBagOrBox(PlayerAccount p, PlayerAccount.ItemInst it) {
        if (p.addItemToBag(it) >= 0) return true;
        for (int i = 0; i < p.boxItems.length; i++) {
            if (p.boxItems[i] == null) { p.boxItems[i] = it; return true; }
        }
        return false;
    }

    // ==================== 3. CHỈ SỐ 6 BẬC (LV.1..50) & BẢO TOÀN % PHẨM CHẤT ====================
    public static int getRawOptParam(PlayerAccount.ItemInst item, int optId, int fallback) {
        if (item == null || item.options == null) return fallback;
        for (PlayerAccount.ItemOpt op : item.options) if (op != null && op.id == optId) return op.param;
        return fallback;
    }

    public static void setOptAllowZero(PlayerAccount.ItemInst item, int optId, int param) {
        if (item == null || item.options == null) return;
        boolean updated = false;
        for (int i = item.options.size() - 1; i >= 0; i--) {
            PlayerAccount.ItemOpt op = item.options.get(i);
            if (op == null || op.id != optId) continue;
            if (!updated) { op.param = param; updated = true; }
            else item.options.remove(i);
        }
        if (!updated) item.options.add(new PlayerAccount.ItemOpt(optId, param));
    }

    public static int getTier(PlayerAccount.ItemInst item) {
        return Math.max(0, Math.min(MAX_TIER, getRawOptParam(item, ForgeConfig.OPT_PET_GEAR_TIER, 0)));
    }

    public static int getEffectiveReqLevel(PlayerAccount.ItemInst item) {
        int lv = getRawOptParam(item, ForgeConfig.OPT_PET_GEAR_REQ_LV, -1);
        return lv > 0 ? Math.max(1, Math.min(50, lv)) : TIER_REQ_LEVELS[getTier(item)];
    }

    public static int resolveQualityPct(PlayerAccount.ItemInst item, int equipType) {
        int stored = getRawOptParam(item, ForgeConfig.OPT_QUALITY_PCT, -1);
        if (stored > 0) return Math.max(1, Math.min(130, stored));
        int tier = getTier(item);
        int primaryId = equipType == 1 ? 15 : (equipType == 2 ? 11 : (equipType == 3 ? 13 : 12));
        int refBase = tierPrimaryBase(equipType, tier);
        int curVal = findOptInList(item != null ? item.baseOpts : null, primaryId);
        if (curVal <= 0 && item != null) curVal = findOptInList(item.options, primaryId);
        if (curVal <= 0 || refBase <= 0) return 100;
        int inferred = (int) Math.round(curVal * 100.0 / refBase);
        return Math.max(1, Math.min(130, inferred));
    }

    static void applyForgeFailPenaltyToQualityPct(PlayerAccount.ItemInst eq) {
        if (eq == null) return;
        DataMain.ItemTemplateDef tpl = DataMain.ITEMS.get(eq.templateId);
        if (tpl == null) return;
        int curQ = resolveQualityPct(eq, tpl.type);
        setOptAllowZero(eq, ForgeConfig.OPT_QUALITY_PCT, Math.max(1, ForgeConfig.minus10PctHalfUp(curQ)));
    }

    private static int findOptInList(List<PlayerAccount.ItemOpt> list, int optId) {
        if (list == null) return -1;
        for (PlayerAccount.ItemOpt op : list) if (op != null && op.id == optId) return op.param;
        return -1;
    }

    private static int tierPrimaryBase(int equipType, int tier) {
        int t = Math.max(0, Math.min(MAX_TIER, tier));
        switch (equipType) {
            case 1: return BASE_AO_DEF[t];
            case 2: return BASE_QUAN_HP[t];
            case 3: return BASE_GANG_ATK[t];
            case 4: return BASE_GIAY_KI[t];
            default: return 0;
        }
    }

    public static List<PlayerAccount.ItemOpt> computeTierBaseOpts(int equipType, int tier, int qualityPct) {
        int t = Math.max(0, Math.min(MAX_TIER, tier));
        int q = Math.max(1, Math.min(130, qualityPct));
        List<PlayerAccount.ItemOpt> out = new ArrayList<>(2);
        switch (equipType) {
            case 1: out.add(new PlayerAccount.ItemOpt(15, scaleByQuality(BASE_AO_DEF[t], q))); break;
            case 2:
                out.add(new PlayerAccount.ItemOpt(11, scaleByQuality(BASE_QUAN_HP[t], q)));
                out.add(new PlayerAccount.ItemOpt(20, scaleByQuality(BASE_QUAN_REG[t], q)));
                break;
            case 3: out.add(new PlayerAccount.ItemOpt(13, scaleByQuality(BASE_GANG_ATK[t], q))); break;
            case 4:
                out.add(new PlayerAccount.ItemOpt(12, scaleByQuality(BASE_GIAY_KI[t], q)));
                out.add(new PlayerAccount.ItemOpt(21, scaleByQuality(BASE_GIAY_REG[t], q)));
                break;
        }
        return out;
    }

    private static int scaleByQuality(int base, int qualityPct) {
        return Math.max(1, (int) Math.round(base * qualityPct / 100.0));
    }

    public static PlayerAccount.ItemInst createShopPetEquip(int templateId) {
        PlayerAccount.ItemInst it = new PlayerAccount.ItemInst(templateId, 1);
        DataMain.ItemTemplateDef tpl = DataMain.ITEMS.get(templateId);
        if (tpl == null || !isPetDedicatedEquip(templateId)) return it;
        List<PlayerAccount.ItemOpt> base = computeTierBaseOpts(tpl.type, 0, 100);
        for (PlayerAccount.ItemOpt op : base) {
            it.options.add(new PlayerAccount.ItemOpt(op.id, op.param));
            it.baseOpts.add(new PlayerAccount.ItemOpt(op.id, op.param));
        }
        setOptAllowZero(it, ForgeConfig.OPT_PET_GEAR_TIER, 0);
        setOptAllowZero(it, ForgeConfig.OPT_PET_GEAR_REQ_LV, 1);
        setOptAllowZero(it, ForgeConfig.OPT_QUALITY_PCT, 100);
        return it;
    }

    public static void initDroppedTierOptions(PlayerAccount.ItemInst it, int qualityPct) {
        if (it == null || !isPetDedicatedEquip(it.templateId)) return;
        setOptAllowZero(it, ForgeConfig.OPT_PET_GEAR_TIER, 0);
        setOptAllowZero(it, ForgeConfig.OPT_PET_GEAR_REQ_LV, 1);
        setOptAllowZero(it, ForgeConfig.OPT_QUALITY_PCT, Math.max(95, Math.min(130, qualityPct)));
    }

    public static void ensurePetTierOptions(PlayerAccount.ItemInst it) {
        if (it == null || !isPetDedicatedEquip(it.templateId)) return;
        DataMain.ItemTemplateDef tpl = DataMain.ITEMS.get(it.templateId);
        if (tpl == null) return;
        int tier = getTier(it);
        if (getRawOptParam(it, ForgeConfig.OPT_PET_GEAR_TIER, -1) < 0) setOptAllowZero(it, ForgeConfig.OPT_PET_GEAR_TIER, tier);
        if (getRawOptParam(it, ForgeConfig.OPT_PET_GEAR_REQ_LV, -1) <= 0) setOptAllowZero(it, ForgeConfig.OPT_PET_GEAR_REQ_LV, TIER_REQ_LEVELS[tier]);
        if (getRawOptParam(it, ForgeConfig.OPT_QUALITY_PCT, -1) <= 0) setOptAllowZero(it, ForgeConfig.OPT_QUALITY_PCT, resolveQualityPct(it, tpl.type));
    }

    // ==================== 4. MENU NÂNG BẬC TẠI QUỐC VƯƠNG NAMEK (#8) ====================
    public static boolean tryHandleGuruMenuSelect(PlayerAccount p, String chosen) {
        return PetGearDropShopHelper.tryHandleGuruMenuSelect(p, chosen);
    }

    public static void openUpgradeMenu(PlayerAccount p) {
        PetGearDropShopHelper.openUpgradeMenu(p);
    }

    public static void openConfirmMenu(PlayerAccount p, int bagSlot) {
        PetGearDropShopHelper.openConfirmMenu(p, bagSlot);
    }

    public static boolean executeUpgrade(PlayerAccount p, int bagSlot) {
        return executeUpgrade(p, bagSlot, ThreadLocalRandom.current().nextInt(100));
    }

    static boolean executeUpgrade(PlayerAccount p, int bagSlot, int roll0To99) {
        return executeUpgradeWithCode(p, bagSlot, null, -1, roll0To99) == 1;
    }

    static int executeUpgradeWithCode(PlayerAccount p, int bagSlot, PlayerAccount.ItemInst expectedRef,
            int expectedTier, int roll0To99) {
        if (p == null) return -1;
        if (p.mapId != 4) {
            PacketWriter.sendToast(p.conn, "Hãy đến Đảo Guru gặp Quốc Vương Namek để nâng bậc trang bị Đệ tử!");
            return -1;
        }
        if (PlayerTradeManager.rejectIfTrading(p) || Password2Manager.rejectIfLocked(p, "nâng bậc trang bị Đệ tử")) return -1;
        synchronized (p) {
            if (bagSlot < 0 || bagSlot >= p.bagItems.length || p.bagItems[bagSlot] == null) {
                PacketWriter.sendToast(p.conn, "Không tìm thấy trang bị trong hành trang!"); return -1;
            }
            PlayerAccount.ItemInst item = p.bagItems[bagSlot];
            if (expectedRef != null && (item != expectedRef || getTier(item) != expectedTier)) {
                PacketWriter.sendToast(p.conn, "Vật phẩm trong hành trang đã thay đổi, vui lòng chọn lại!"); return -1;
            }
            DataMain.ItemTemplateDef tpl = DataMain.ITEMS.get(item.templateId);
            if (tpl == null || !isPetDedicatedEquip(item.templateId)) {
                PacketWriter.sendToast(p.conn, "Chỉ nâng bậc trang bị Đệ tử!"); return -1;
            }
            ensurePetTierOptions(item);
            int curTier = getTier(item);
            if (curTier >= MAX_TIER) { PacketWriter.sendToast(p.conn, "Trang bị đã đạt Bậc tối đa 5/5!"); return -1; }
            int stoneId = STONE_IDS[curTier];
            long goldCost = GOLD_COSTS[curTier];
            DataMain.ItemTemplateDef stTpl = DataMain.ITEMS.get(stoneId);
            String stoneName = stTpl != null ? stTpl.name : ("Đá #" + stoneId);
            if (ForgeConfig.countItem(p, stoneId) < 1) {
                PacketWriter.sendToast(p.conn, "Cần 1 viên " + stoneName + " để nâng lên Bậc " + (curTier + 1) + "!"); return -1;
            }
            if (p.gold < goldCost) {
                PacketWriter.sendToast(p.conn, "Không đủ " + String.format("%,d", goldCost) + " Vàng!"); return -1;
            }
            if (!ForgeConfig.consumeItem(p, stoneId, 1)) return -1;
            p.gold -= goldCost;

            int roll = Math.max(0, Math.min(99, roll0To99));
            boolean success = roll < SUCCESS_RATES[curTier];
            if (success) {
                int nextTier = curTier + 1, nextLv = TIER_REQ_LEVELS[nextTier];
                int qualPct = resolveQualityPct(item, tpl.type);
                item.baseOpts.clear();
                item.baseOpts.addAll(computeTierBaseOpts(tpl.type, nextTier, qualPct));
                setOptAllowZero(item, ForgeConfig.OPT_PET_GEAR_TIER, nextTier);
                setOptAllowZero(item, ForgeConfig.OPT_PET_GEAR_REQ_LV, nextLv);
                setOptAllowZero(item, ForgeConfig.OPT_QUALITY_PCT, qualPct);
                ForgeConfig.recalculateUpgradedStats(item);
                PacketWriter.sendToast(p.conn, "Nâng bậc thành công " + tpl.name + " lên Bậc " + nextTier + " (Lv." + nextLv + ")!");
            } else {
                PacketWriter.sendToast(p.conn, "Nâng bậc thất bại! Mất 1 " + stoneName + " & Vàng, trang bị giữ nguyên Bậc " + curTier + ".");
            }
            p.save();
            PacketWriter.sendBagItems(p.conn, p);
            PacketWriter.sendCurrencies(p.conn, p);
            PacketWriter.sendItemShortcuts(p.conn, p);
            return success ? 1 : 0;
        }
    }

    // ==================== 5. SHOP 3 HÀNH TINH & RƠI ĐỒ / ĐÁ ĐỆ TỬ ====================
    public static List<PlayerAccount.ItemInst> buildShopTabForNpc(int npcId) {
        return PetGearDropShopHelper.buildShopTabForNpc(npcId);
    }

    public static boolean canBuyPetGearAtShop(PlayerAccount p, int gearClassId) {
        return PetGearDropShopHelper.canBuyPetGearAtShop(p, gearClassId);
    }

    public static void tryDropPetGearAndStones(GameWorld.ZoneInstance z, List<GameWorld.GroundDrop> spawned,
            PlayerAccount killer, GameWorld.LiveMob m, double dropScale, double dMult, float dropX, float dropY, long now) {
        PetGearDropShopHelper.tryDropPetGearAndStones(z, spawned, killer, m, dropScale, dMult, dropX, dropY, now);
    }

    public static void tryDropDungeonBossPetLoot(GameWorld.ZoneInstance z, List<GameWorld.GroundDrop> spawned,
            PlayerAccount killer, GameWorld.LiveMob bossMob, boolean isFinalBoss, long now) {
        PetGearDropShopHelper.tryDropDungeonBossPetLoot(z, spawned, killer, bossMob, isFinalBoss, now);
    }
}
