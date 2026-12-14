package tlr.server;

import java.util.*;

/**
 * Quản lý 4 ô trang bị mở rộng mới khi bật FeatureFlags.ENABLE_TITLES_WINGS:
 *  - Ô 9:  Pet bay (type=36, 7 mẫu flyingPetId 1..7)
 *  - Ô 10: Đeo lưng (type=37, #267 Gậy như ý backEquipId=1; chặn vĩnh viễn #201 test)
 *  - Ô 12: Danh hiệu (type=46, #383 Thống lĩnh & #385 Đại gia titleId 1..2)
 *  - Ô 13: Hồn ma đặc biệt (type=48, #412 Hồn ma Gotenks ghostPetId=1)
 * Giữ khóa tuyệt đối Ô 8 (Linh hồn CT đệ tử) và Ô 11 (Pet đồng hành).
 */
public final class TitleWingEquipManager {
    public static final int SLOT_FLYING_PET = 9;
    public static final int SLOT_BACK_EQUIP = 10;
    public static final int SLOT_TITLE      = 12;
    public static final int SLOT_GHOST_PET  = 13;
    public static final int BLOCKED_JUNK_ID = 201;
    public static final int CMD92_SUB_TITLE_GHOST_SYNC = 93;

    public static final int[] EXTRA_SLOTS = {
        SLOT_FLYING_PET, SLOT_BACK_EQUIP, SLOT_TITLE, SLOT_GHOST_PET
    };

    public static final int[] ALL_ITEM_IDS = {
        265, 271, 305, 410, 464, 462, 463,
        267,
        383, 385,
        412
    };

    public static final class EquipSpec {
        public final int templateId;
        public final int slot;
        public final int itemType;
        public final int renderId;
        public final int gemPrice;
        final int[][] opts;

        EquipSpec(int templateId, int slot, int itemType, int renderId, int gemPrice, int[][] opts) {
            this.templateId = templateId;
            this.slot = slot;
            this.itemType = itemType;
            this.renderId = renderId;
            this.gemPrice = gemPrice;
            this.opts = opts;
        }
    }

    private static final Map<Integer, EquipSpec> SPECS = new LinkedHashMap<>();

    static {
        // Ô 9 — Pet bay (type=36, flyingPetId 1..7 khớp version_resources aic & mo_ta_vat_pham.json)
        reg(265, SLOT_FLYING_PET, 36, 1, 180, new int[][]{{117, 12}, {41, 6}, {42, 6}});
        reg(271, SLOT_FLYING_PET, 36, 2, 180, new int[][]{{118, 20}, {88, 6}, {41, 5}, {42, 5}});
        reg(305, SLOT_FLYING_PET, 36, 3, 220, new int[][]{{41, 10}, {42, 10}, {121, 5}, {122, 5}});
        reg(410, SLOT_FLYING_PET, 36, 4, 320, new int[][]{{88, 10}, {23, 8}, {41, 8}, {42, 8}});
        reg(464, SLOT_FLYING_PET, 36, 7, 480, new int[][]{{120, 12}, {25, 6}, {41, 8}, {42, 12}});
        reg(462, SLOT_FLYING_PET, 36, 5, 550, new int[][]{{41, 14}, {42, 14}, {43, 8}, {83, 5}});
        reg(463, SLOT_FLYING_PET, 36, 6, 550, new int[][]{{41, 16}, {42, 12}, {123, 15}, {24, 6}});

        // Ô 10 — Đeo lưng (type=37, backEquipId=1)
        reg(267, SLOT_BACK_EQUIP, 37, 1, 400, new int[][]{{119, 12}, {41, 12}, {42, 12}, {43, 6}});

        // Ô 12 — Danh hiệu (type=46, titleId 1..2 khớp version_resources ajp)
        reg(383, SLOT_TITLE, 46, 1, 650, new int[][]{{41, 16}, {42, 16}, {43, 10}, {88, 5}});
        reg(385, SLOT_TITLE, 46, 2, 650, new int[][]{{118, 30}, {117, 15}, {41, 10}, {42, 10}});

        // Ô 13 — Hồn ma đặc biệt (type=48, ghostPetId=1 khớp version_resources aib)
        reg(412, SLOT_GHOST_PET, 48, 1, 550, new int[][]{{83, 6}, {89, 5}, {41, 12}, {42, 12}, {43, 6}});
    }

    private static void reg(int templateId, int slot, int itemType, int renderId, int gemPrice, int[][] opts) {
        SPECS.put(templateId, new EquipSpec(templateId, slot, itemType, renderId, gemPrice, opts));
    }

    private TitleWingEquipManager() {}

    public static boolean isSupportedSlot(int slot) {
        return FeatureFlags.ENABLE_TITLES_WINGS
            && (slot == SLOT_FLYING_PET || slot == SLOT_BACK_EQUIP || slot == SLOT_TITLE || slot == SLOT_GHOST_PET);
    }

    public static boolean isBodySlotExposed(int slot) {
        return (slot >= 0 && slot < FeatureFlags.ACTIVE_EQUIP_SLOTS) || isSupportedSlot(slot);
    }

    public static boolean isAllowedType(int itemType) {
        return itemType == 36 || itemType == 37 || itemType == 46 || itemType == 48;
    }

    public static boolean isAllowedTemplateId(int templateId) {
        return SPECS.containsKey(templateId);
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
        for (int[] op : sp.opts) {
            inst.options.add(new PlayerAccount.ItemOpt(op[0], op[1]));
        }
    }

    public static void normalizeLoadedItem(PlayerAccount.ItemInst inst) {
        if (inst == null || !isAllowedTemplateId(inst.templateId)) return;
        List<int[]> custom = DataMain.studioItemOptionConfigs.get(inst.templateId);
        if (custom != null && !custom.isEmpty()) return;
        if (inst.options.isEmpty()) {
            populateOptions(inst);
        }
    }

    public static void accumulateExtraSlots(PlayerAccount p, PlayerAccount.EquipBonus eb) {
        if (!FeatureFlags.ENABLE_TITLES_WINGS || p == null || p.isBoss || p.bodyItems == null || eb == null) {
            return;
        }
        for (int slot : EXTRA_SLOTS) {
            if (slot >= p.bodyItems.length) continue;
            PlayerAccount.ItemInst it = p.bodyItems[slot];
            if (it == null) continue;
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
        if (it == null) return -1;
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
        return getSlotRenderId(p, SLOT_GHOST_PET);
    }

    public static List<PlayerAccount.ItemInst> buildShopItems() {
        if (!FeatureFlags.ENABLE_TITLES_WINGS) {
            return Collections.emptyList();
        }
        List<PlayerAccount.ItemInst> out = new ArrayList<>(ALL_ITEM_IDS.length);
        for (int id : ALL_ITEM_IDS) {
            if (DataMain.ITEMS.containsKey(id)) {
                out.add(PlayerAccount.createStandardEquipItem(id));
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
                out.writeByte(SLOT_TITLE);
                out.writeInt(renderId);
            });
        } else if (rawSlot == SLOT_GHOST_PET) {
            int renderId = getGhostPetRenderId(p);
            sendOrBroadcast(z, p, 107, out -> {
                out.writeByte(0);
                out.writeInt(p.playerId);
                out.writeInt(renderId);
                out.writeBoolean(false);
            });
            sendOrBroadcast(z, p, 92, out -> {
                out.writeByte(CMD92_SUB_TITLE_GHOST_SYNC);
                out.writeInt(p.playerId);
                out.writeByte(SLOT_GHOST_PET);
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
