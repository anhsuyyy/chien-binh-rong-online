package tlr.server;

import java.util.*;
import java.util.concurrent.*;

/**
 * Helper Shop 3 Hành Tinh, Menu Nâng Bậc NPC #8 & Phân Tầng Rơi Đồ / 5 Đá Đệ Tử (<= 240 dòng).
 */
final class PetGearDropShopHelper {
    private PetGearDropShopHelper() {}

    private static final int PAGE_SIZE = 8;

    private static final class PendingSelection {
        final int slot;
        final PlayerAccount.ItemInst ref;
        final int templateId;
        final int expectedTier;
        PendingSelection(int slot, PlayerAccount.ItemInst ref, int templateId, int expectedTier) {
            this.slot = slot;
            this.ref = ref;
            this.templateId = templateId;
            this.expectedTier = expectedTier;
        }
    }

    private static final ConcurrentHashMap<Integer, int[]> MENU_SLOTS_BY_PID = new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<Integer, PendingSelection> SELECTED_SLOT_BY_PID = new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<Integer, Integer> MENU_PAGE_BY_PID = new ConcurrentHashMap<>();

    static void clearMenuSession(int playerId) {
        MENU_SLOTS_BY_PID.remove(playerId);
        SELECTED_SLOT_BY_PID.remove(playerId);
        MENU_PAGE_BY_PID.remove(playerId);
    }

    private static boolean isGuruPetMenuAction(String chosen) {
        return "Nâng bậc đồ Đệ tử".equals(chosen) || "Quay lại".equals(chosen) || "Chọn món khác".equals(chosen)
            || "Trang sau".equals(chosen) || "Trang trước".equals(chosen)
            || "Nâng tiếp".equals(chosen) || "Xác nhận nâng bậc".equals(chosen) || chosen.startsWith("[Ô ");
    }

    static boolean tryHandleGuruMenuSelect(PlayerAccount p, String chosen) {
        if (p == null || chosen == null || !isGuruPetMenuAction(chosen)) return false;
        if (p.mapId != 4) {
            clearMenuSession(p.playerId);
            PacketWriter.sendToast(p.conn, "Hãy đến Đảo Guru gặp Quốc Vương Namek để nâng bậc trang bị Đệ tử!");
            return true;
        }
        if ("Nâng bậc đồ Đệ tử".equals(chosen) || "Chọn món khác".equals(chosen)) {
            MENU_PAGE_BY_PID.remove(p.playerId);
            SELECTED_SLOT_BY_PID.remove(p.playerId);
            openUpgradeMenu(p);
            return true;
        }
        if ("Quay lại".equals(chosen)) {
            SELECTED_SLOT_BY_PID.remove(p.playerId);
            openUpgradeMenu(p);
            return true;
        }
        if ("Trang sau".equals(chosen) || "Trang trước".equals(chosen)) {
            int cur = MENU_PAGE_BY_PID.getOrDefault(p.playerId, 0);
            MENU_PAGE_BY_PID.put(p.playerId, "Trang sau".equals(chosen) ? cur + 1 : Math.max(0, cur - 1));
            openUpgradeMenu(p);
            return true;
        }
        if ("Nâng tiếp".equals(chosen)) {
            PendingSelection sel = SELECTED_SLOT_BY_PID.get(p.playerId);
            if (sel != null && sel.slot >= 0 && sel.slot < p.bagItems.length
                    && p.bagItems[sel.slot] == sel.ref
                    && PetGearTierManager.getTier(sel.ref) == sel.expectedTier) {
                openConfirmMenu(p, sel.slot);
            } else {
                SELECTED_SLOT_BY_PID.remove(p.playerId);
                openUpgradeMenu(p);
            }
            return true;
        }
        if ("Xác nhận nâng bậc".equals(chosen)) {
            PendingSelection sel = SELECTED_SLOT_BY_PID.get(p.playerId);
            if (sel == null) { openUpgradeMenu(p); return true; }
            int code = PetGearTierManager.executeUpgradeWithCode(
                p, sel.slot, sel.ref, sel.expectedTier, ThreadLocalRandom.current().nextInt(100));
            if (code == -1) {
                SELECTED_SLOT_BY_PID.remove(p.playerId);
                return true;
            }
            int newTier = PetGearTierManager.getTier(sel.ref);
            if (newTier < PetGearTierManager.MAX_TIER) {
                SELECTED_SLOT_BY_PID.put(p.playerId, new PendingSelection(sel.slot, sel.ref, sel.templateId, newTier));
            } else {
                SELECTED_SLOT_BY_PID.remove(p.playerId);
            }
            if (p.conn != null && p.conn.isConnected()) {
                String msg = (code == 1)
                    ? ("Nâng bậc thành công lên Bậc " + newTier + "/5 (Lv." + PetGearTierManager.TIER_REQ_LEVELS[newTier] + ")!")
                    : ("Nâng bậc thất bại! Đã mất 1 Đá & Vàng, trang bị vẫn giữ nguyên Bậc " + newTier + "/5.");
                String[] opts = newTier < PetGearTierManager.MAX_TIER
                    ? new String[]{"Nâng tiếp", "Chọn món khác", "Đóng"} : new String[]{"Chọn món khác", "Đóng"};
                openGuruDialog(p, msg, opts);
            }
            return true;
        }
        if (chosen.startsWith("[Ô ")) {
            int close = chosen.indexOf(']');
            if (close > 3) {
                try {
                    int slot = Integer.parseInt(chosen.substring(3, close).trim()) - 1;
                    int[] allowed = MENU_SLOTS_BY_PID.get(p.playerId);
                    if (allowed != null) {
                        for (int s : allowed) if (s == slot) { openConfirmMenu(p, slot); return true; }
                    }
                } catch (NumberFormatException ignored) {}
            }
            openUpgradeMenu(p);
            return true;
        }
        return false;
    }

    private static void openGuruDialog(PlayerAccount p, String text, String[] opts) {
        DataMain.NpcTemplateDef npc = DataMain.NPCS.get(8);
        String name = npc != null ? npc.name : "Quốc Vương Namek";
        String portrait = (npc != null && npc.portraitFrame > 0) ? String.valueOf(npc.portraitFrame) : "10456";
        NpcDialogueManager.openNpcMenu(p, 8, portrait, name, text, opts);
    }

    static void openUpgradeMenu(PlayerAccount p) {
        if (p == null) return;
        if (p.mapId != 4) {
            clearMenuSession(p.playerId);
            PacketWriter.sendToast(p.conn, "Hãy đến Đảo Guru gặp Quốc Vương Namek để nâng bậc trang bị Đệ tử!");
            return;
        }
        List<Integer> slots = new ArrayList<>();
        List<String> allOpts = new ArrayList<>();
        for (int i = 0; i < p.bagItems.length; i++) {
            PlayerAccount.ItemInst it = p.bagItems[i];
            if (it == null || !PetGearTierManager.isPetDedicatedEquip(it.templateId)) continue;
            PetGearTierManager.ensurePetTierOptions(it);
            int tier = PetGearTierManager.getTier(it);
            if (tier >= PetGearTierManager.MAX_TIER) continue;
            DataMain.ItemTemplateDef tpl = DataMain.ITEMS.get(it.templateId);
            String name = tpl != null ? tpl.name : ("Trang bị #" + it.templateId);
            int upLv = ForgeSystem.getUpgradeLevel(it);
            slots.add(i);
            allOpts.add("[Ô " + (i + 1) + "] " + name + (upLv > 0 ? " +" + upLv : "") + " (B" + tier + "→" + (tier + 1) + ")");
        }
        if (slots.isEmpty()) {
            MENU_SLOTS_BY_PID.remove(p.playerId);
            MENU_PAGE_BY_PID.remove(p.playerId);
            openGuruDialog(p, "Hành trang chưa có trang bị Đệ tử nào chưa đạt Bậc 5.\n"
                + "Hãy mua Set Trắng Lv.1 tại Shop Bunma (#4), Dende (#5), Appule (#6) hoặc săn Quái/Boss để nhặt đồ Vàng/Đỏ!", new String[]{"Đóng"});
            return;
        }
        int total = slots.size();
        int totalPages = (total + PAGE_SIZE - 1) / PAGE_SIZE;
        int page = Math.max(0, Math.min(totalPages - 1, MENU_PAGE_BY_PID.getOrDefault(p.playerId, 0)));
        MENU_PAGE_BY_PID.put(p.playerId, page);
        int from = page * PAGE_SIZE;
        int to = Math.min(total, from + PAGE_SIZE);
        int[] slotArr = new int[to - from];
        List<String> pageOpts = new ArrayList<>((to - from) + 3);
        for (int idx = from; idx < to; idx++) {
            slotArr[idx - from] = slots.get(idx);
            pageOpts.add(allOpts.get(idx));
        }
        MENU_SLOTS_BY_PID.put(p.playerId, slotArr);
        if (page > 0) pageOpts.add("Trang trước");
        if (page + 1 < totalPages) pageOpts.add("Trang sau");
        pageOpts.add("Đóng");
        String title = totalPages > 1
            ? ("Chọn trang bị Đệ tử trong hành trang để nâng bậc (Bậc 0 Lv.1 → Bậc 5 Lv.50, Trang " + (page + 1) + "/" + totalPages + "):")
            : "Chọn trang bị Đệ tử trong hành trang để nâng bậc (Bậc 0 Lv.1 → Bậc 5 Lv.50):";
        openGuruDialog(p, title, pageOpts.toArray(new String[0]));
    }

    static void openConfirmMenu(PlayerAccount p, int bagSlot) {
        if (p == null) return;
        if (p.mapId != 4) {
            clearMenuSession(p.playerId);
            PacketWriter.sendToast(p.conn, "Hãy đến Đảo Guru gặp Quốc Vương Namek để nâng bậc trang bị Đệ tử!");
            return;
        }
        if (bagSlot < 0 || bagSlot >= p.bagItems.length) { openUpgradeMenu(p); return; }
        PlayerAccount.ItemInst item = p.bagItems[bagSlot];
        if (item == null || !PetGearTierManager.isPetDedicatedEquip(item.templateId)) { openUpgradeMenu(p); return; }
        PetGearTierManager.ensurePetTierOptions(item);
        int curTier = PetGearTierManager.getTier(item);
        if (curTier >= PetGearTierManager.MAX_TIER) { PacketWriter.sendToast(p.conn, "Trang bị đã đạt Bậc tối đa 5/5!"); return; }

        DataMain.ItemTemplateDef tpl = DataMain.ITEMS.get(item.templateId);
        if (tpl == null) return;
        int nextTier = curTier + 1, curLv = PetGearTierManager.getEffectiveReqLevel(item), nextLv = PetGearTierManager.TIER_REQ_LEVELS[nextTier];
        int upLv = ForgeSystem.getUpgradeLevel(item), qTier = ForgeSystem.getOptParam(item, ForgeConfig.OPT_QUALITY);
        int qualPct = PetGearTierManager.resolveQualityPct(item, tpl.type);
        String qualLabel = qTier == 2 ? "Đỏ" : (qTier == 1 ? "Vàng" : "Trắng");

        int stoneId = PetGearTierManager.STONE_IDS[curTier];
        DataMain.ItemTemplateDef stTpl = DataMain.ITEMS.get(stoneId);
        String stoneName = stTpl != null ? stTpl.name : ("Đá #" + stoneId);
        int ownedStone = ForgeConfig.countItem(p, stoneId);

        StringBuilder preview = new StringBuilder();
        for (PlayerAccount.ItemOpt bo : PetGearTierManager.computeTierBaseOpts(tpl.type, nextTier, qualPct)) {
            if (preview.length() > 0) preview.append(", ");
            int val = ForgeConfig.calcCompoundUpgradedStat(bo.param, upLv);
            String label = bo.id == 15 ? "Giáp" : (bo.id == 11 ? "HP" : (bo.id == 20 ? "Hồi HP/5s" : (bo.id == 13 ? "Sức đánh" : (bo.id == 12 ? "KI" : "Hồi KI/5s"))));
            preview.append("+").append(String.format("%,d", val)).append(" ").append(label);
        }
        SELECTED_SLOT_BY_PID.put(p.playerId, new PendingSelection(bagSlot, item, item.templateId, curTier));
        String text = tpl.name + (upLv > 0 ? " +" + upLv : "") + " [" + qualLabel + " · " + qualPct + "%]\n"
            + "• Bậc: " + curTier + " → " + nextTier + " (Yêu cầu Đệ: Lv." + curLv + " → Lv." + nextLv + ")\n"
            + "• Nguyên liệu: 1x " + stoneName + " (đang có " + ownedStone + ") + " + String.format("%,d", PetGearTierManager.GOLD_COSTS[curTier]) + " Vàng\n"
            + "• Tỉ lệ thành công: " + PetGearTierManager.SUCCESS_RATES[curTier] + "%\n"
            + "• Chỉ số sau nâng: " + preview + "\n"
            + "Lưu ý: Trượt chỉ mất 1 Đá + Vàng, KHÔNG vỡ đồ & KHÔNG tụt bậc!";
        openGuruDialog(p, text, new String[]{"Xác nhận nâng bậc", "Quay lại"});
    }

    private static final int[] BUNMA_GEAR_IDS  = { 339, 340, 341, 342, 356, 357, 358, 359 };
    private static final int[] DENDE_GEAR_IDS  = { 343, 344, 345, 346, 360, 361, 362, 363 };
    private static final int[] APPULE_GEAR_IDS = { 347, 348, 349, 350, 351, 352, 353, 355 };

    static List<PlayerAccount.ItemInst> buildShopTabForNpc(int npcId) {
        int[] ids = npcId == 4 ? BUNMA_GEAR_IDS : (npcId == 5 ? DENDE_GEAR_IDS : (npcId == 6 ? APPULE_GEAR_IDS : null));
        if (ids == null) return Collections.emptyList();
        List<PlayerAccount.ItemInst> list = new ArrayList<>(ids.length);
        for (int id : ids) list.add(PetGearTierManager.createShopPetEquip(id));
        return list;
    }

    static boolean canBuyPetGearAtShop(PlayerAccount p, int gearClassId) {
        if (p == null || !FeatureFlags.ENABLE_PETS || gearClassId < 6 || gearClassId > 11) return false;
        if (p.lastNpcId == 4 || p.lastNpcId == 5 || p.lastNpcId == 6) {
            return isGearSoldByNpc(gearClassId, p.lastNpcId) && mapHasNpc(p.mapId, p.lastNpcId);
        }
        if (p.lastNpcId > 0) return false;
        if (p.mapId == 79) return true;
        if (p.mapId == 84) return isGearSoldByNpc(gearClassId, 4) || isGearSoldByNpc(gearClassId, 5);
        if (p.mapId == 8) return isGearSoldByNpc(gearClassId, 4);
        if (p.mapId == 3) return isGearSoldByNpc(gearClassId, 5);
        return p.mapId == 13 && isGearSoldByNpc(gearClassId, 6);
    }

    private static boolean isGearSoldByNpc(int gearClassId, int npcId) {
        return (npcId == 4 && (gearClassId == 6 || gearClassId == 10))
            || (npcId == 5 && (gearClassId == 7 || gearClassId == 11))
            || (npcId == 6 && (gearClassId == 8 || gearClassId == 9));
    }

    private static boolean mapHasNpc(int mapId, int npcId) {
        if (mapId == 79) return npcId >= 4 && npcId <= 6;
        if (mapId == 84) return npcId == 4 || npcId == 5;
        return (npcId == 4 && mapId == 8) || (npcId == 5 && mapId == 3) || (npcId == 6 && mapId == 13);
    }

    static void tryDropPetGearAndStones(GameWorld.ZoneInstance z, List<GameWorld.GroundDrop> spawned,
            PlayerAccount killer, GameWorld.LiveMob m, double dropScale, double dMult, float dropX, float dropY, long now) {
        if (z == null || killer == null || m == null || spawned == null) return;
        ThreadLocalRandom rng = ThreadLocalRandom.current();
        if (m.isWorldBoss) {
            if (m.level >= 10 && m.level <= 24 && rollPer1000(rng, 250 * dMult)) dropItem(z, spawned, 365, dropX - 32f, dropY, killer.playerId, now);
            if (m.level >= 25 && m.level <= 34 && rollPer1000(rng, 250 * dMult)) dropItem(z, spawned, 366, dropX - 18f, dropY, killer.playerId, now);
            if (m.level >= 35 && m.level <= 44 && rollPer1000(rng, 250 * dMult)) dropItem(z, spawned, 368, dropX + 18f, dropY, killer.playerId, now);
            if (m.level >= 35 && m.level <= 55 && rollPer1000(rng, 250 * dMult)) dropItem(z, spawned, 370, dropX + 34f, dropY, killer.playerId, now);
            if (m.level >= 45 && rollPer1000(rng, 250 * dMult)) dropItem(z, spawned, 371, dropX + 50f, dropY, killer.playerId, now);
            if (rollPer1000(rng, 300 * dMult)) dropRandomPetGear(z, spawned, killer.playerId, m.variantId, true, dropX - 46f, dropY, now, rng);
            return;
        }
        double stoneRate = m.variantId == 2 ? 150.0 : (m.variantId == 1 ? 80.0 : 8.0);
        if (m.level >= 8 && m.level <= 19 && rollPer1000(rng, stoneRate * dropScale)) dropItem(z, spawned, 365, dropX + 32f, dropY, killer.playerId, now);
        else if (m.level >= 20 && m.level <= 29 && rollPer1000(rng, stoneRate * dropScale)) dropItem(z, spawned, 366, dropX + 32f, dropY, killer.playerId, now);
        else if (m.level >= 30 && m.level <= 39 && rollPer1000(rng, stoneRate * dropScale)) dropItem(z, spawned, 368, dropX + 32f, dropY, killer.playerId, now);
        else if (m.level >= 40 && m.variantId >= 1 && rollPer1000(rng, stoneRate * dropScale)) dropItem(z, spawned, 370, dropX + 32f, dropY, killer.playerId, now);
        if (m.variantId == 2 && (WorldRegions.isColdMap(z.mapId) || WorldRegions.isMaGioiMap(z.mapId))
                && rollPer1000(rng, 150.0 * dropScale)) {
            dropItem(z, spawned, 371, dropX + 54f, dropY, killer.playerId, now);
        }
        double gearRate = m.variantId == 2 ? 200.0 : (m.variantId == 1 ? 80.0 : 5.0);
        if (rollPer1000(rng, gearRate * dropScale)) dropRandomPetGear(z, spawned, killer.playerId, m.variantId, false, dropX - 56f, dropY, now, rng);
    }

    static void tryDropDungeonBossPetLoot(GameWorld.ZoneInstance z, List<GameWorld.GroundDrop> spawned,
            PlayerAccount killer, GameWorld.LiveMob bossMob, boolean isFinalBoss, long now) {
        if (z == null || spawned == null) return;
        ThreadLocalRandom rng = ThreadLocalRandom.current();
        int ownerId = killer != null ? killer.playerId : -1;
        float dropX = bossMob != null ? bossMob.x : 1400f;
        DataMain.MapDef md = DataMain.MAPS.get(z.mapId);
        float dropY = (md != null ? md.findSurfaceBelow(dropX, bossMob != null ? bossMob.y : 300f) : 300f) + 22f;
        double dMult = DataMain.studioDropMultiplier;
        if (rollPer1000(rng, 200 * dMult)) dropItem(z, spawned, 370, dropX - 24f, dropY, ownerId, now);
        if (isFinalBoss && rollPer1000(rng, 350 * dMult)) dropItem(z, spawned, 371, dropX + 24f, dropY, ownerId, now);
        if (rollPer1000(rng, 350 * dMult)) dropRandomPetGear(z, spawned, ownerId, 0, true, dropX - 48f, dropY, now, rng);
    }

    private static void dropRandomPetGear(GameWorld.ZoneInstance z, List<GameWorld.GroundDrop> spawned, int ownerId,
            int variantId, boolean isBoss, float x, float y, long now, ThreadLocalRandom rng) {
        int id = PetGearTierManager.ALL_PET_GEAR_IDS[rng.nextInt(PetGearTierManager.ALL_PET_GEAR_IDS.length)];
        if (!DataMain.ITEMS.containsKey(id)) return;
        GameWorld.GroundDrop d = MobDropPickupManager.addDrop(z, spawned, id, 1, 0L, x, y, ownerId, now);
        d.equipQuality = MobDropPickupManager.rollDroppedEquipQuality(variantId, isBoss, rng.nextInt(100));
    }

    private static void dropItem(GameWorld.ZoneInstance z, List<GameWorld.GroundDrop> spawned, int id, float x, float y, int ownerId, long now) {
        if (DataMain.ITEMS.containsKey(id)) MobDropPickupManager.addDrop(z, spawned, id, 1, 0L, x, y, ownerId, now);
    }

    private static boolean rollPer1000(ThreadLocalRandom rng, double threshold) {
        return rng.nextInt(1000) < Math.min(1000L, Math.round(threshold));
    }
}
