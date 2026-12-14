package tlr.server;

import java.io.DataInputStream;
import java.io.IOException;
import java.util.*;

import static tlr.server.ForgeConfig.*;

/**
 * Facade điều phối gọn Hệ thống Đập Đồ (<= 400 dòng):
 *  - Chuyển tiếp tới ForgeUpgradeManager, ForgeStoneManager, ForgeSoulManager, TrainingArmorManager & ForgeConfig.
 */
public final class ForgeSystem {
    private ForgeSystem() {}

    public static final int NPC_BABA          = ForgeConfig.NPC_BABA;
    public static final int OPT_UPGRADE_LEVEL = ForgeConfig.OPT_UPGRADE_LEVEL;
    public static final int OPT_STAR_SLOTS    = ForgeConfig.OPT_STAR_SLOTS;
    public static final int OPT_SOUL_SLOTS    = ForgeConfig.OPT_SOUL_SLOTS;
    public static final int OPT_SOUL_USED     = ForgeConfig.OPT_SOUL_USED;

    public static final int SOUL_REFLECT      = ForgeConfig.SOUL_REFLECT;
    public static final int SOUL_EXP          = ForgeConfig.SOUL_EXP;
    public static final int SOUL_LEECH_KI     = ForgeConfig.SOUL_LEECH_KI;
    public static final int SOUL_LEECH_HP     = ForgeConfig.SOUL_LEECH_HP;
    public static final int SOUL_GOLD         = ForgeConfig.SOUL_GOLD;
    public static final int SOUL_PIERCE_MELEE = ForgeConfig.SOUL_PIERCE_MELEE;
    public static final int SOUL_PIERCE_KI    = ForgeConfig.SOUL_PIERCE_KI;

    public static final int ITEM_AURORA_SHARD  = ForgeConfig.ITEM_AURORA_SHARD;
    public static final int ITEM_AURORA_STONE  = ForgeConfig.ITEM_AURORA_STONE;
    public static final int ITEM_PROTECT_STONE = ForgeConfig.ITEM_PROTECT_STONE;
    public static final int ITEM_REMOVE_CHARM  = ForgeConfig.ITEM_REMOVE_CHARM;

    public static boolean isForgeableEquip(int templateId) { return isMain4ForgeEquip(templateId); }
    public static boolean isSoulForgeEquip(int templateId) { return ForgeConfig.isSoulForgeEquip(templateId); }
    public static int getStoneColor(int templateId) { return ForgeConfig.getStoneColor(templateId); }
    public static int getStoneLevel(int templateId) { return ForgeConfig.getStoneLevel(templateId); }
    public static int[] getStoneStat(int color, int lv) { return ForgeConfig.getStoneStat(color, lv); }
    public static boolean isDeprecatedJunkForgeItem(int templateId) { return ForgeConfig.isDeprecatedJunkForgeItem(templateId); }
    public static int convertDeprecatedForgeItemId(int templateId) { return ForgeConfig.convertDeprecatedForgeItemId(templateId); }

    public static int getOptParam(PlayerAccount.ItemInst item, int optId) {
        if (item == null || item.options == null) return 0;
        for (PlayerAccount.ItemOpt op : item.options) {
            if (op.id == optId) return op.param;
        }
        return 0;
    }

    public static void setOptParam(PlayerAccount.ItemInst item, int optId, int param) {
        if (item == null) return;
        if (param <= 0) {
            item.options.removeIf(o -> o.id == optId);
            return;
        }
        for (PlayerAccount.ItemOpt op : item.options) {
            if (op.id == optId) { op.param = param; return; }
        }
        item.options.add(new PlayerAccount.ItemOpt(optId, param));
    }

    public static void addOptParam(PlayerAccount.ItemInst item, int optId, int delta) {
        int next = getOptParam(item, optId) + delta;
        if (next <= 0) item.options.removeIf(o -> o.id == optId);
        else setOptParam(item, optId, next);
    }

    public static int getUpgradeLevel(PlayerAccount.ItemInst item) {
        if (item == null) return 0;
        int lv = getOptParam(item, OPT_UPGRADE_LEVEL);
        if (lv <= 0) lv = getOptParam(item, OPT_LEGACY_UPGRADE_LV);
        return Math.max(0, Math.min(MAX_UPGRADE_LEVEL, lv));
    }

    public static int getSoulStarCount(PlayerAccount.ItemInst item) {
        if (item == null) return 0;
        int soulSlots = getOptParam(item, OPT_SOUL_SLOTS);
        int rawStars = getOptParam(item, OPT_STAR_SLOTS);
        int normalizedStars = rawStars > 5 ? (rawStars + 1) / 2 : rawStars;
        int socketedSouls = (item.socketSouls != null) ? item.socketSouls.size() : 0;
        int best = Math.max(soulSlots > 0 ? soulSlots : normalizedStars, socketedSouls);
        return Math.max(0, Math.min(5, best));
    }

    public static void applyStoneOptionTooltip(PlayerAccount.ItemInst eq, int stoneTplId, boolean adding) {
        int color = getStoneColor(stoneTplId);
        int lv = getStoneLevel(stoneTplId);
        int[] stat = getStoneStat(color, lv);
        if (stat == null) return;
        if (color >= 3) {
            if (adding) setOptParam(eq, stat[0], 1);
            else eq.options.removeIf(o -> o.id == stat[0]);
        } else {
            addOptParam(eq, stat[0], adding ? stat[1] : -stat[1]);
        }
    }

    private static boolean isForgedGeneratedOption(int optId) {
        if (optId == OPT_UPGRADE_LEVEL || optId == OPT_LEGACY_UPGRADE_LV || optId == OPT_STAR_SLOTS
                || optId == OPT_SOUL_SLOTS || optId == OPT_SOUL_USED) return true;
        if (optId >= 103 && optId <= 123) return true; // Stone (103..116) & Soul/DB tooltip opts (117..123); keep OPT_QUALITY (124)
        return optId == 28 || optId == 41 || optId == 42 || optId == 89 || optId == 88 || optId == 23 || optId == 43
                || optId == 24 || optId == 25;
    }

    /** Chuẩn hóa tooltip & chỉ số hiển thị của cả 4 món chính (Lãi kép +10%/cấp từ baseOpts) lẫn Giáp luyện tập NRO! */
    public static void repairLegacyForgedOptions(PlayerAccount.ItemInst eq) {
        if (eq == null) return;
        if (isDeprecatedJunkForgeItem(eq.templateId)) {
            eq.templateId = convertDeprecatedForgeItemId(eq.templateId);
        }
        if (TrainingArmorManager.isTrainingArmorId(eq.templateId)) {
            TrainingArmorManager.rebuildTrainingArmorOptions(eq, -1);
            return;
        }
        DataMain.ItemTemplateDef tpl = DataMain.ITEMS.get(eq.templateId);
        if (tpl != null && (tpl.type == 5 || tpl.type == 6 || tpl.type == 17 || ExtendedEquipManager.isWinterCoatId(eq.templateId))) {
            List<int[]> customOpts = DataMain.studioItemOptionConfigs.get(eq.templateId);
            if (customOpts == null || customOpts.isEmpty()) {
                if (tpl.type == 5 || tpl.type == 6) {
                    ExtendedEquipManager.normalizeLegacyEquipStats(eq);
                } else {
                    eq.options.clear();
                    ExtendedEquipManager.populateEquipOptions(eq, tpl);
                }
            }
            return;
        }
        if (!isMain4ForgeEquip(eq.templateId)) return;

        if (eq.socketStones != null && !eq.socketStones.isEmpty()) {
            Map<Integer, Integer> bestByColor = new LinkedHashMap<>();
            for (PlayerAccount.ItemInst st : eq.socketStones) {
                if (st == null) continue;
                int tid = convertDeprecatedForgeItemId(st.templateId);
                int c = getStoneColor(tid);
                int lv = getStoneLevel(tid);
                if (c < 0 || lv <= 0) continue;
                Integer existingTid = bestByColor.get(c);
                if (existingTid == null) {
                    if (bestByColor.size() < 5) bestByColor.put(c, tid);
                } else if (lv > getStoneLevel(existingTid)) {
                    bestByColor.put(c, tid);
                }
            }
            List<PlayerAccount.ItemInst> cleanStones = new java.util.concurrent.CopyOnWriteArrayList<>();
            for (Integer tid : bestByColor.values()) cleanStones.add(new PlayerAccount.ItemInst(tid, 1));
            eq.socketStones = cleanStones;
        }
        if (eq.socketSouls != null && !eq.socketSouls.isEmpty()) {
            List<PlayerAccount.ItemInst> cleanSouls = new java.util.concurrent.CopyOnWriteArrayList<>();
            for (PlayerAccount.ItemInst sl : eq.socketSouls) {
                if (sl != null && isValidStarSocketGem(sl.templateId) && cleanSouls.size() < 5) {
                    cleanSouls.add(new PlayerAccount.ItemInst(sl.templateId, 1));
                }
            }
            eq.socketSouls = cleanSouls;
        }

        int upLv = getUpgradeLevel(eq);
        int soulStars = getSoulStarCount(eq);
        List<PlayerAccount.ItemOpt> curBases = getEffectiveBaseOptions(eq);
        Set<Integer> baseIds = new HashSet<>();
        for (PlayerAccount.ItemOpt bo : curBases) baseIds.add(bo.id);

        List<PlayerAccount.ItemOpt> preservedExtra = new ArrayList<>();
        if (eq.options != null) {
            for (PlayerAccount.ItemOpt oldOp : eq.options) {
                if (oldOp == null) continue;
                if (!baseIds.contains(oldOp.id) && !isForgedGeneratedOption(oldOp.id)
                        && !isScalableBaseStatOpt(oldOp.id) && oldOp.id != 16) {
                    preservedExtra.add(new PlayerAccount.ItemOpt(oldOp.id, oldOp.param));
                }
            }
        }

        eq.options.clear();
        for (PlayerAccount.ItemOpt baseOp : curBases) {
            int val = isScalableBaseStatOpt(baseOp.id) ? calcCompoundUpgradedStat(baseOp.param, upLv) : baseOp.param;
            eq.options.add(new PlayerAccount.ItemOpt(baseOp.id, val));
        }
        eq.options.addAll(preservedExtra);

        if (upLv > 0) setOptParam(eq, OPT_UPGRADE_LEVEL, upLv);
        if (soulStars > 0) {
            setOptParam(eq, OPT_STAR_SLOTS, soulStars);
        }
        // Dòng "Linh hồn rồng đã ép:" & chỉ số % được hiển thị gọn ở phần dưới popup qua agh.d() (không nhồi OPT_SOUL_SLOTS/OPT_SOUL_USED)!
        if (eq.socketStones != null && !eq.socketStones.isEmpty()) {
            for (PlayerAccount.ItemInst st : eq.socketStones) if (st != null) applyStoneOptionTooltip(eq, st.templateId, true);
        }
        PetGearTierManager.ensurePetTierOptions(eq);
    }

    public static boolean sanitizeAllPlayerForgeItems(PlayerAccount p) {
        if (p == null) return false;
        boolean changed = false;
        if (sanitizeItemArray(p.bodyItems)) changed = true;
        if (sanitizeItemArray(p.bagItems)) changed = true;
        if (sanitizeItemArray(p.boxItems)) changed = true;
        if (p.pet != null && sanitizeItemArray(p.pet.bodyItems)) changed = true;
        return changed;
    }

    private static boolean sanitizeItemArray(PlayerAccount.ItemInst[] items) {
        if (items == null) return false;
        boolean changed = false;
        for (PlayerAccount.ItemInst it : items) {
            if (it == null) continue;
            int prevTpl = it.templateId;
            int prevCnt = (it.socketStones == null) ? 0 : it.socketStones.size();
            int[] prevStones = prevCnt > 0 ? new int[prevCnt] : null;
            for (int i = 0; i < prevCnt; i++) {
                PlayerAccount.ItemInst st = it.socketStones.get(i);
                prevStones[i] = (st != null) ? st.templateId : -1;
            }
            repairLegacyForgedOptions(it);
            int curCnt = (it.socketStones == null) ? 0 : it.socketStones.size();
            if (it.templateId != prevTpl || curCnt != prevCnt) { changed = true; continue; }
            for (int i = 0; i < curCnt; i++) {
                PlayerAccount.ItemInst st = it.socketStones.get(i);
                if (((st != null) ? st.templateId : -1) != prevStones[i]) { changed = true; break; }
            }
        }
        return changed;
    }

    public static void openUpgradeUi(PlayerAccount p)     { ForgeUpgradeManager.openUpgradeUi(p); }
    public static void openSoulAwakenUi(PlayerAccount p)  { ForgeSoulManager.openSoulAwakenUi(p); }
    public static void openSocketSoulUi(PlayerAccount p)  { ForgeSoulManager.openSocketSoulUi(p); }
    public static void openSocketStoneUi(PlayerAccount p) { ForgeStoneManager.openSocketStoneUi(p); }
    public static void openMergeStoneUi(PlayerAccount p)  { ForgeStoneManager.openMergeStoneUi(p); }
    public static void openMergeAuroraUi(PlayerAccount p) { ForgeStoneManager.openMergeAuroraUi(p); }

    public static void handleCmd46(PlayerAccount p, DataInputStream in) throws IOException  { ForgeUpgradeManager.handleCmd46(p, in); }
    public static void handleCmd103(PlayerAccount p, DataInputStream in) throws IOException { ForgeSoulManager.handleCmd103(p, in); }
    public static void handleCmd1(PlayerAccount p, DataInputStream in) throws IOException   { ForgeSoulManager.handleCmd1(p, in); }
    public static void handleCmd11(PlayerAccount p, DataInputStream in) throws IOException  { ForgeStoneManager.handleCmd11(p, in); }
    public static void handleCmd43(PlayerAccount p, DataInputStream in) throws IOException  { ForgeStoneManager.handleCmd43(p, in); }
    public static void handleCmd68(PlayerAccount p, DataInputStream in) throws IOException  { ForgeStoneManager.handleCmd68(p, in); }
}
