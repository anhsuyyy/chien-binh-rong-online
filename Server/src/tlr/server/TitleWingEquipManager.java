package tlr.server;

import java.util.*;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Quản lý 3 ô trang bị mở rộng mới khi bật FeatureFlags.ENABLE_TITLES_WINGS:
 *  - Ô 9:  Pet bay (type=36, 7 mẫu flyingPetId 1..7; 3 Pet Săn Boss #462/#463/#464 roll random [min, max])
 *  - Ô 10: Đeo lưng (type=37, #267 Gậy như ý backEquipId=1; chặn vĩnh viễn #201 test)
 *  - Ô 12: Danh hiệu (type=46, #383 Thống lĩnh & #385 Đại gia titleId 1..2)
 * Giữ khóa tuyệt đối Ô 8 (Linh hồn CT đệ tử), Ô 11 (Pet đồng hành) và Ô 13 (#412 Hồn ma Gotenks tách đợt sau).
 */
public final class TitleWingEquipManager {
    public static final int SLOT_FLYING_PET = 9;
    public static final int SLOT_BACK_EQUIP = 10;
    public static final int SLOT_TITLE      = 12;
    public static final int SLOT_GHOST_PET  = 13;
    public static final int BLOCKED_JUNK_ID = 201;
    public static final int CMD92_SUB_TITLE_GHOST_SYNC = 93;

    public static final int[] EXTRA_SLOTS = {
        SLOT_FLYING_PET, SLOT_BACK_EQUIP, SLOT_TITLE
    };

    public static final int[] SHOP_ITEM_IDS = {
        265, 271, 305, 410, 464, 462, 463,
        267
    };

    public static final int[] ALL_ITEM_IDS = {
        265, 271, 305, 410, 464, 462, 463,
        267,
        383, 385
    };

    public static final class EquipSpec {
        public final int templateId;
        public final int slot;
        public final int itemType;
        public final int renderId;
        public final int gemPrice;
        final int[][] optRanges; // {optId, minVal, maxVal}

        EquipSpec(int templateId, int slot, int itemType, int renderId, int gemPrice, int[][] optRanges) {
            this.templateId = templateId;
            this.slot = slot;
            this.itemType = itemType;
            this.renderId = renderId;
            this.gemPrice = gemPrice;
            this.optRanges = optRanges;
        }

        public boolean isRandomRollSpec() {
            for (int[] r : optRanges) {
                if (r.length >= 3 && r[2] > r[1]) return true;
            }
            return false;
        }
    }

    private static final Map<Integer, EquipSpec> SPECS = new LinkedHashMap<>();

    static {
        // Ô 9 — 4 Pet bay đầu (cố định)
        reg(265, SLOT_FLYING_PET, 36, 1, 180, new int[][]{{11, 3000, 3000}, {12, 3000, 3000}, {28, 10, 10}, {89, 5, 5}, {44, 10, 10}});
        reg(271, SLOT_FLYING_PET, 36, 2, 180, new int[][]{{12, 6000, 6000}, {42, 10, 10}, {122, 5, 5}, {130, 5, 5}});
        reg(305, SLOT_FLYING_PET, 36, 3, 220, new int[][]{{11, 6000, 6000}, {15, 200, 200}, {41, 10, 10}, {23, 10, 10}});
        reg(410, SLOT_FLYING_PET, 36, 4, 320, new int[][]{{13, 450, 450}, {43, 8, 8}, {89, 5, 5}, {119, 5, 5}});

        // Ô 9 — 3 Pet bay Săn Boss (roll RANDOM trong khoảng [min, max] khi mua/tạo vật phẩm)
        reg(464, SLOT_FLYING_PET, 36, 7, 550, new int[][]{{12, 8000, 16000}, {42, 15, 20}, {122, 5, 10}, {88, 5, 10}, {130, 5, 10}});
        reg(462, SLOT_FLYING_PET, 36, 5, 550, new int[][]{{13, 600, 1200}, {43, 10, 15}, {89, 10, 15}, {18, 5, 10}});
        reg(463, SLOT_FLYING_PET, 36, 6, 550, new int[][]{{11, 8000, 16000}, {15, 250, 450}, {41, 15, 20}, {23, 15, 20}});

        // Ô 10 — Đeo lưng (type=37, backEquipId=1)
        reg(267, SLOT_BACK_EQUIP, 37, 1, 400, new int[][]{{13, 800, 800}, {41, 10, 10}, {42, 10, 10}, {43, 8, 8}, {119, 8, 8}});

        // Ô 12 — Danh hiệu (type=46, titleId 1..2)
        reg(383, SLOT_TITLE, 46, 1, 650, new int[][]{{13, 1200, 1200}, {41, 16, 16}, {42, 16, 16}, {43, 10, 10}, {18, 6, 6}});
        reg(385, SLOT_TITLE, 46, 2, 650, new int[][]{{11, 10000, 10000}, {12, 10000, 10000}, {28, 20, 20}, {89, 10, 10}, {44, 10, 10}});
    }

    private static void reg(int templateId, int slot, int itemType, int renderId, int gemPrice, int[][] optRanges) {
        SPECS.put(templateId, new EquipSpec(templateId, slot, itemType, renderId, gemPrice, optRanges));
    }

    private TitleWingEquipManager() {}

    public static boolean isSupportedSlot(int slot) {
        return FeatureFlags.ENABLE_TITLES_WINGS
            && (slot == SLOT_FLYING_PET || slot == SLOT_BACK_EQUIP || slot == SLOT_TITLE);
    }

    public static boolean isBodySlotExposed(int slot) {
        return (slot >= 0 && slot < FeatureFlags.ACTIVE_EQUIP_SLOTS) || isSupportedSlot(slot)
            || (FeatureFlags.ENABLE_COSTUME_SOUL && slot == CostumeSoulManager.SLOT_COSTUME_SOUL);
    }

    public static boolean isAllowedType(int itemType) {
        return itemType == 36 || itemType == 37 || itemType == 46;
    }

    public static boolean isAllowedTemplateId(int templateId) {
        return SPECS.containsKey(templateId);
    }

    public static boolean isShopItemId(int templateId) {
        for (int id : SHOP_ITEM_IDS) {
            if (id == templateId) return true;
        }
        return false;
    }

    public static boolean isBlockedJunkItem(int templateId) {
        return templateId == BLOCKED_JUNK_ID;
    }

    public static EquipSpec getSpec(int templateId) {
        return SPECS.get(templateId);
    }

    public static int getGemPrice(int templateId) {
        EquipSpec sp = SPECS.get(templateId);
        return sp != null ? sp.gemPrice : 0;
    }

    public static boolean isSatanShopMap(int mapId) {
        return mapId == 28 || mapId == HubWorldManager.MAP_SUPERMARKET;
    }

    public static void populateOptions(PlayerAccount.ItemInst inst) {
        if (inst == null) return;
        EquipSpec sp = SPECS.get(inst.templateId);
        if (sp == null) return;
        inst.options.clear();
        ThreadLocalRandom rng = ThreadLocalRandom.current();
        for (int[] r : sp.optRanges) {
            int minV = r[1];
            int maxV = (r.length >= 3) ? Math.max(minV, r[2]) : minV;
            int val = (maxV > minV) ? rng.nextInt(minV, maxV + 1) : minV;
            inst.options.add(new PlayerAccount.ItemOpt(r[0], val));
        }
    }

    public static void populatePreviewOptions(PlayerAccount.ItemInst inst) {
        if (inst == null) return;
        EquipSpec sp = SPECS.get(inst.templateId);
        if (sp == null) return;
        inst.options.clear();
        List<int[]> custom = DataMain.studioItemOptionConfigs.get(inst.templateId);
        if (custom != null && !custom.isEmpty()) {
            for (int[] pair : custom) {
                if (pair != null && pair.length >= 2) {
                    inst.options.add(new PlayerAccount.ItemOpt(pair[0], pair[1]));
                }
            }
            return;
        }
        for (int[] r : sp.optRanges) {
            int maxV = (r.length >= 3) ? Math.max(r[1], r[2]) : r[1];
            inst.options.add(new PlayerAccount.ItemOpt(r[0], maxV));
        }
    }

    public static void normalizeLoadedItem(PlayerAccount.ItemInst inst) {
        if (inst == null || !isAllowedTemplateId(inst.templateId)) return;
        List<int[]> custom = DataMain.studioItemOptionConfigs.get(inst.templateId);
        if (custom != null && !custom.isEmpty()) return;
        EquipSpec sp = SPECS.get(inst.templateId);
        if (sp == null) return;
        if (inst.options.isEmpty() || !sp.isRandomRollSpec()) {
            populateOptions(inst);
            return;
        }
        ThreadLocalRandom rng = ThreadLocalRandom.current();
        for (int[] r : sp.optRanges) {
            boolean found = false;
            for (PlayerAccount.ItemOpt op : inst.options) {
                if (op != null && op.id == r[0]) { found = true; break; }
            }
            if (!found) {
                int minV = r[1];
                int maxV = (r.length >= 3) ? Math.max(minV, r[2]) : minV;
                int val = (maxV > minV) ? rng.nextInt(minV, maxV + 1) : minV;
                inst.options.add(new PlayerAccount.ItemOpt(r[0], val));
            }
        }
    }

    public static void accumulateExtraSlots(PlayerAccount p, PlayerAccount.EquipBonus eb) {
        if (!FeatureFlags.ENABLE_TITLES_WINGS || p == null || p.isBoss || p.bodyItems == null || eb == null) {
            return;
        }
        long nowMs = System.currentTimeMillis();
        for (int slot : EXTRA_SLOTS) {
            if (slot >= p.bodyItems.length) continue;
            PlayerAccount.ItemInst it = p.bodyItems[slot];
            if (it == null || RankingTitleRewardManager.isExpired(it, nowMs)) continue;
            EquipSpec sp = SPECS.get(it.templateId);
            if (sp != null && sp.slot == slot) {
                PlayerAccount.accumulateEquippedItem(it, eb);
            }
        }
    }

    private static int getSlotRenderId(PlayerAccount p, int slot) {
        if (!FeatureFlags.ENABLE_TITLES_WINGS || p == null || p.isBoss || p.bodyItems == null
                || slot < 0 || slot >= p.bodyItems.length) {
            return -1;
        }
        PlayerAccount.ItemInst it = p.bodyItems[slot];
        if (it == null || RankingTitleRewardManager.isExpired(it, System.currentTimeMillis())) return -1;
        EquipSpec sp = SPECS.get(it.templateId);
        return (sp != null && sp.slot == slot) ? sp.renderId : -1;
    }

    public static int getFlyingPetRenderId(PlayerAccount p) {
        return getSlotRenderId(p, SLOT_FLYING_PET);
    }

    public static int getBackEquipRenderId(PlayerAccount p) {
        return getSlotRenderId(p, SLOT_BACK_EQUIP);
    }

    public static int getTitleRenderId(PlayerAccount p) {
        return getSlotRenderId(p, SLOT_TITLE);
    }

    public static int getGhostPetRenderId(PlayerAccount p) {
        return -1;
    }

    public static List<PlayerAccount.ItemInst> buildShopItems() {
        if (!FeatureFlags.ENABLE_TITLES_WINGS) {
            return Collections.emptyList();
        }
        List<PlayerAccount.ItemInst> out = new ArrayList<>(SHOP_ITEM_IDS.length);
        for (int id : SHOP_ITEM_IDS) {
            if (DataMain.ITEMS.containsKey(id)) {
                PlayerAccount.ItemInst it = new PlayerAccount.ItemInst(id, 1);
                populatePreviewOptions(it);
                out.add(it);
            }
        }
        return out;
    }

    public static void broadcastLiveSlotChange(PlayerAccount p, int rawSlot) {
        if (p == null || p.isBoss || !isSupportedSlot(rawSlot)) return;
        GameWorld.ZoneInstance z = (GameWorld.ZONES != null) ? GameWorld.getZone(p.mapId, p.zoneId) : null;
        if (rawSlot == SLOT_FLYING_PET) {
            int renderId = getFlyingPetRenderId(p);
            sendOrBroadcast(z, p, 79, out -> {
                out.writeByte(7);
                out.writeInt(p.playerId);
                out.writeInt(renderId);
            });
        } else if (rawSlot == SLOT_BACK_EQUIP) {
            int renderId = getBackEquipRenderId(p);
            sendOrBroadcast(z, p, 79, out -> {
                out.writeByte(8);
                out.writeInt(p.playerId);
                out.writeInt(renderId);
            });
        } else if (rawSlot == SLOT_TITLE) {
            int renderId = getTitleRenderId(p);
            sendOrBroadcast(z, p, 92, out -> {
                out.writeByte(CMD92_SUB_TITLE_GHOST_SYNC);
                out.writeInt(p.playerId);
                out.writeByte(rawSlot);
                out.writeInt(renderId);
            });
        }
    }

    private static void sendOrBroadcast(GameWorld.ZoneInstance z, PlayerAccount p, int cmd, PacketWriter.PayloadBuilder writer) {
        if (z != null && !z.players.isEmpty()) {
            z.broadcast(cmd, writer);
        } else if (p.conn != null && p.conn.isConnected()) {
            PacketWriter.send(p.conn, cmd, writer);
        }
    }
}
