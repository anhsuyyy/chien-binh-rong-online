package tlr.server;

import java.util.*;

/**
 * Quản lý Trang bị mở rộng (Ô 4 Cải trang, Ô 5 Phụ kiện, Ô 6 Thú cưỡi/Ván bay, Ô 7 Áo khoác mùa đông #432..#436)
 * và cơ chế đóng băng -50% Hành tinh Cold (#52..#56).
 * Mọi Option ID đều khớp trực tiếp bảng DataMain.ITEM_OPTIONS trong version_item.
 */
public final class ExtendedEquipManager {
    private ExtendedEquipManager() {}

    public static final int COLD_DEBUFF_HUD_SENTINEL_MS = -2;
    public static final int WINTER_COAT_GOLD_PRICE = 500_000;
    public static final long BASE_WALK_SPEED = 65L;
    public static final long BASE_FLY_SPEED = 65L;

    public static final class CostumeSpec {
        public final int tier;
        public final int pctBonus;
        public final int gemPrice;
        public final boolean coldResist;

        CostumeSpec(int tier, int pctBonus, int gemPrice, boolean coldResist) {
            this.tier = tier;
            this.pctBonus = pctBonus;
            this.gemPrice = gemPrice;
            this.coldResist = coldResist;
        }
    }

    public static final class AccSpec {
        public final int gemPrice;
        public final int atk;
        public final int critPct;
        public final int dodge;

        AccSpec(int gemPrice, int atk, int critPct, int dodge) {
            this.gemPrice = gemPrice;
            this.atk = atk;
            this.critPct = critPct;
            this.dodge = dodge;
        }
    }

    public static final class MountSpec {
        public final int gemPrice;
        public final long moveSpeed;
        public final long flySpeed;
        public final int hpBonus;
        public final int optMove;
        public final int optFly;

        MountSpec(int gemPrice, long moveSpeed, long flySpeed, int hpBonus, int optMove, int optFly) {
            this.gemPrice = gemPrice;
            this.moveSpeed = moveSpeed;
            this.flySpeed = flySpeed;
            this.hpBonus = hpBonus;
            this.optMove = optMove;
            this.optFly = optFly;
        }
    }

    private static final CostumeSpec DEFAULT_COSTUME = new CostumeSpec(1, 15, 80, false);
    private static final AccSpec DEFAULT_ACC = new AccSpec(60, 40, 3, 15);
    private static final MountSpec DEFAULT_MOUNT = new MountSpec(80, 78L, 84L, 500, 12, 18);

    private static final Map<Integer, CostumeSpec> COSTUME_SPECS = new HashMap<>();
    private static final Map<Integer, AccSpec> ACC_SPECS = new HashMap<>();
    private static final Map<Integer, MountSpec> MOUNT_SPECS = new HashMap<>();

    static {
        // Bậc 1: Phổ thông (80 Ngọc, +15% HP/KI/SĐ, không chống lạnh)
        regCostumes(1, 15, 80, false,
            157, 158, 159, 261, 262, 396, 397, 160, 161, 269, 270, 277, 375, 377, 413, 488);

        // Bậc 2: Chiến binh / Boss Trung (200 Ngọc, +22% HP/KI/SĐ, chống lạnh)
        regCostumes(2, 22, 200, true,
            152, 153, 154, 208, 209, 210, 211, 212, 216, 253, 263, 280,
            381, 386, 387, 426, 431, 468, 469, 470, 471, 472, 473, 474, 477, 483, 484);

        // Bậc 3A: Huyền thoại (400 Ngọc, +28% HP/KI/SĐ, chống lạnh)
        regCostumes(3, 28, 400, true,
            404, 405, 406, 407, 408, 264, 281, 475, 155, 310, 311, 478, 479);

        // Bậc 3B: Thần / Tối thượng (450-500 Ngọc, +30% HP/KI/SĐ, chống lạnh)
        regCostumes(3, 30, 450, true, 303, 156, 312, 411, 329, 380, 409, 485, 486, 487);
        regCostumes(3, 30, 480, true, 304);
        regCostumes(3, 30, 500, true, 455, 456, 465, 466, 467, 476, 480, 481, 482);

        // Phụ kiện 4 bậc (type == 5, Ô 5): opt 13 (SĐ), opt 16 (% Chí mạng nguyên -> x10 tenths), opt 17 (Né tránh)
        ACC_SPECS.put(248, new AccSpec(60, 40, 3, 15));
        ACC_SPECS.put(249, new AccSpec(120, 80, 5, 25));
        ACC_SPECS.put(274, new AccSpec(220, 140, 7, 40));
        ACC_SPECS.put(309, new AccSpec(350, 220, 10, 60));

        // Thú cưỡi / Ván bay (type == 17, Ô 6): opt 19 (Tốc chạy), opt 27 (Tốc bay), opt 11 (HP), tất cả miễn KI bay
        MOUNT_SPECS.put(213, new MountSpec(80, 78L, 84L, 500, 12, 18));
        MOUNT_SPECS.put(179, new MountSpec(150, 82L, 88L, 1000, 16, 22));
        MOUNT_SPECS.put(217, new MountSpec(220, 86L, 92L, 1500, 20, 26));
        MOUNT_SPECS.put(272, new MountSpec(320, 90L, 96L, 2500, 24, 30));
        MOUNT_SPECS.put(446, new MountSpec(400, 92L, 98L, 3000, 25, 32));
        MOUNT_SPECS.put(451, new MountSpec(420, 93L, 100L, 3500, 27, 34));
        MOUNT_SPECS.put(266, new MountSpec(450, 95L, 102L, 4000, 28, 36));
        MOUNT_SPECS.put(452, new MountSpec(460, 95L, 102L, 4000, 29, 36));
        MOUNT_SPECS.put(453, new MountSpec(500, 96L, 104L, 4500, 31, 39));
    }

    private static void regCostumes(int tier, int pctBonus, int gemPrice, boolean coldResist, int... ids) {
        CostumeSpec spec = new CostumeSpec(tier, pctBonus, gemPrice, coldResist);
        for (int id : ids) COSTUME_SPECS.put(id, spec);
    }

    public static CostumeSpec getCostumeSpec(int templateId) {
        return COSTUME_SPECS.getOrDefault(templateId, DEFAULT_COSTUME);
    }

    public static AccSpec getAccSpec(int templateId) {
        return ACC_SPECS.getOrDefault(templateId, DEFAULT_ACC);
    }

    public static MountSpec getMountSpec(int templateId) {
        return MOUNT_SPECS.getOrDefault(templateId, DEFAULT_MOUNT);
    }

    public static boolean isWinterCoatId(int templateId) {
        return templateId >= 432 && templateId <= 436;
    }

    public static int getWinterCoatIdForClass(int classId) {
        return (classId >= 1 && classId <= 5) ? (431 + classId) : 432;
    }

    public static boolean isColdResistCostumeId(int templateId) {
        return getCostumeSpec(templateId).coldResist;
    }

    public static int getCostumeTier(int templateId) {
        return getCostumeSpec(templateId).tier;
    }

    public static int getCostumePct(int templateId) {
        return getCostumeSpec(templateId).pctBonus;
    }

    public static boolean isBrolyCostumeId(int templateId) {
        return templateId == 155 || templateId == 156 || templateId == 216
            || (templateId >= 310 && templateId <= 312) || templateId == 465;
    }

    public static boolean isGemEquipItem(int templateId) {
        DataMain.ItemTemplateDef tpl = DataMain.ITEMS.get(templateId);
        if (tpl != null) {
            return tpl.type == 5 || tpl.type == 6 || tpl.type == 17;
        }
        return COSTUME_SPECS.containsKey(templateId)
            || ACC_SPECS.containsKey(templateId)
            || MOUNT_SPECS.containsKey(templateId);
    }

    public static int getShopGemPrice(int templateId) {
        DataMain.ItemTemplateDef tpl = DataMain.ITEMS.get(templateId);
        int type = tpl != null ? tpl.type : 0;
        if (type == 6 || (type == 0 && COSTUME_SPECS.containsKey(templateId))) {
            return getCostumeSpec(templateId).gemPrice;
        }
        if (type == 5 || (type == 0 && ACC_SPECS.containsKey(templateId))) {
            return getAccSpec(templateId).gemPrice;
        }
        if (type == 17 || (type == 0 && MOUNT_SPECS.containsKey(templateId))) {
            return getMountSpec(templateId).gemPrice;
        }
        return 80;
    }

    /** Gán dòng chỉ số chuẩn cho Phụ kiện (5), Cải trang (6), Thú cưỡi (17) và Áo khoác mùa đông (#432..#436). */
    public static void populateEquipOptions(PlayerAccount.ItemInst it, DataMain.ItemTemplateDef tpl) {
        if (it == null || tpl == null) return;
        switch (tpl.type) {
            case 5: {
                AccSpec a = getAccSpec(tpl.id);
                it.options.add(new PlayerAccount.ItemOpt(13, a.atk));
                it.options.add(new PlayerAccount.ItemOpt(16, a.critPct));
                it.options.add(new PlayerAccount.ItemOpt(17, a.dodge));
                break;
            }
            case 6: {
                int pct = getCostumeSpec(tpl.id).pctBonus;
                it.options.add(new PlayerAccount.ItemOpt(41, pct));
                it.options.add(new PlayerAccount.ItemOpt(42, pct));
                it.options.add(new PlayerAccount.ItemOpt(43, pct));
                break;
            }
            case 17: {
                MountSpec m = getMountSpec(tpl.id);
                it.options.add(new PlayerAccount.ItemOpt(19, m.optMove));
                it.options.add(new PlayerAccount.ItemOpt(27, m.optFly));
                it.options.add(new PlayerAccount.ItemOpt(11, m.hpBonus));
                break;
            }
            case 27: {
                if (isWinterCoatId(tpl.id)) {
                    it.options.add(new PlayerAccount.ItemOpt(11, 300));
                    it.options.add(new PlayerAccount.ItemOpt(15, 25));
                }
                break;
            }
        }
    }

    /** Đường 1: Cải trang bậc 2/3 ở Ô 4; Đường 2: Áo khoác mùa đông #432..#436 ở Ô 7. */
    public static boolean hasColdResist(PlayerAccount p) {
        if (p == null || p.bodyItems == null) return false;
        if (FeatureFlags.ACTIVE_EQUIP_SLOTS > 4 && p.bodyItems.length > 4 && p.bodyItems[4] != null
                && isColdResistCostumeId(p.bodyItems[4].templateId)) {
            return true;
        }
        return FeatureFlags.ACTIVE_EQUIP_SLOTS > 7 && p.bodyItems.length > 7 && p.bodyItems[7] != null
            && isWinterCoatId(p.bodyItems[7].templateId);
    }

    public static boolean isColdDebuffActive(PlayerAccount p) {
        return p != null && !p.isBoss && !FeatureFlags.STRICT_4_EQUIP_SLOTS
            && WorldRegions.isColdMap(p.mapId) && !hasColdResist(p);
    }

    public static void onEquipOrUnequipColdCheck(PlayerAccount p, boolean wasFrozenBefore) {
        if (p == null || p.conn == null || !p.conn.isConnected()
                || FeatureFlags.STRICT_4_EQUIP_SLOTS || !WorldRegions.isColdMap(p.mapId)) {
            return;
        }
        boolean nowFrozen = isColdDebuffActive(p);
        if (wasFrozenBefore != nowFrozen) {
            PacketWriter.sendToast(p.conn, nowFrozen
                ? "Không còn trang bị chống lạnh! HP và Sức đánh bị giảm 50% vì cái lạnh của Hành tinh Cold."
                : "Trang bị chống lạnh đang bảo vệ bạn khỏi cái lạnh của Hành tinh Cold! HP và Sức đánh đã hồi phục.");
        }
    }

    public static int getColdDebuffIconId() {
        DataMain.ItemTemplateDef coat = DataMain.ITEMS.get(432);
        return (coat != null && coat.iconId > 0) ? coat.iconId : 427432;
    }

    public static boolean isFreeFlightMount(PlayerAccount p) {
        return p != null && p.getMountTemplateId() > 0;
    }

    public static long getMountMoveSpeed(PlayerAccount p) {
        if (p == null || FeatureFlags.ACTIVE_EQUIP_SLOTS <= 6 || p.bodyItems == null
                || p.bodyItems.length <= 6 || p.bodyItems[6] == null) {
            return BASE_WALK_SPEED;
        }
        return getMountSpec(p.bodyItems[6].templateId).moveSpeed;
    }

    public static long getMountFlySpeed(PlayerAccount p) {
        if (p == null || FeatureFlags.ACTIVE_EQUIP_SLOTS <= 6 || p.bodyItems == null
                || p.bodyItems.length <= 6 || p.bodyItems[6] == null) {
            return BASE_FLY_SPEED;
        }
        return getMountSpec(p.bodyItems[6].templateId).flySpeed;
    }

    public static List<PlayerAccount.ItemInst> buildShopCostumes() {
        int[] baseIds = {
            157, 158, 159, 396, 397,              // Bậc 1 (80N)
            152, 154, 212, 253, 263, 280,         // Bậc 2 (200N)
            404, 405, 406, 407, 408,              // Bậc 3A (400N)
            303, 304, 455, 456                    // Bậc 3B (450-500N)
        };
        List<PlayerAccount.ItemInst> out = new ArrayList<>(baseIds.length + 2);
        for (int cid : baseIds) {
            if (DataMain.ITEMS.containsKey(cid)) out.add(PlayerAccount.createStandardEquipItem(cid));
        }
        if (FeatureFlags.ENABLE_BROLY_BOSSES) {
            for (int bid : new int[]{155, 156}) {
                if (DataMain.ITEMS.containsKey(bid)) out.add(PlayerAccount.createStandardEquipItem(bid));
            }
        }
        return out;
    }

    public static List<PlayerAccount.ItemInst> buildShopMountsAndAccs() {
        int[] ids = {248, 249, 274, 309, 213, 179, 217, 272, 266};
        List<PlayerAccount.ItemInst> out = new ArrayList<>(ids.length);
        for (int id : ids) {
            if (DataMain.ITEMS.containsKey(id)) out.add(PlayerAccount.createStandardEquipItem(id));
        }
        return out;
    }
}
