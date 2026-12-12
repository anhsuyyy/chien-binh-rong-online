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
    public static final long BASE_WALK_SPEED = 55L;
    public static final long BASE_FLY_SPEED = 55L;

    public static final class CostumeSpec {
        public final int tier;
        public final int atkPct;
        public final int hpKiPct;
        public final int gemPrice;
        public final boolean coldResist;

        CostumeSpec(int tier, int atkPct, int hpKiPct, int gemPrice, boolean coldResist) {
            this.tier = tier;
            this.atkPct = atkPct;
            this.hpKiPct = hpKiPct;
            this.gemPrice = gemPrice;
            this.coldResist = coldResist;
        }
    }

    public static final class AccSpec {
        public final int gemPrice;
        public final int critPct;
        public final int atkPct;
        public final int hpKiPct;

        AccSpec(int gemPrice, int critPct, int atkPct, int hpKiPct) {
            this.gemPrice = gemPrice;
            this.critPct = critPct;
            this.atkPct = atkPct;
            this.hpKiPct = hpKiPct;
        }
    }

    public static final class MountSpec {
        public final int gemPrice;
        public final long moveSpeed;
        public final long flySpeed;
        public final int optMove;
        public final int optFly;
        public final int expGoldPct;
        public final int leechBothPct;
        public final int leechHpPct;
        public final int leechKiPct;
        public final int hpRegen5s;
        public final int mpRegen5s;

        MountSpec(int gemPrice, long moveSpeed, long flySpeed, int optMove, int optFly,
                  int expGoldPct, int leechBothPct, int leechHpPct, int leechKiPct, int hpRegen5s, int mpRegen5s) {
            this.gemPrice = gemPrice;
            this.moveSpeed = moveSpeed;
            this.flySpeed = flySpeed;
            this.optMove = optMove;
            this.optFly = optFly;
            this.expGoldPct = expGoldPct;
            this.leechBothPct = leechBothPct;
            this.leechHpPct = leechHpPct;
            this.leechKiPct = leechKiPct;
            this.hpRegen5s = hpRegen5s;
            this.mpRegen5s = mpRegen5s;
        }
    }

    private static final CostumeSpec DEFAULT_COSTUME = new CostumeSpec(1, 10, 15, 80, false);
    private static final AccSpec DEFAULT_ACC = new AccSpec(60, 2, 3, 6);
    private static final MountSpec DEFAULT_MOUNT = new MountSpec(80, 60L, 60L, 5, 5, 5, 0, 0, 0, 0, 0);

    private static final Map<Integer, CostumeSpec> COSTUME_SPECS = new HashMap<>();
    private static final Map<Integer, AccSpec> ACC_SPECS = new HashMap<>();
    private static final Map<Integer, MountSpec> MOUNT_SPECS = new HashMap<>();

    static {
        // Bậc 1: Phổ thông (80 Ngọc, +15% HP/KI, +10% SĐ, không chống lạnh — 17 cải trang)
        regCostumes(1, 10, 15, 80, false,
            157, 158, 159, 160, 161, 261, 262, 269, 270, 277, 375, 377, 396, 397, 413, 490, 491);

        // Bậc 2: Chiến binh / Boss Trung (200 Ngọc, +25% HP/KI, +15% SĐ, chống lạnh — 30 cải trang)
        regCostumes(2, 15, 25, 200, true,
            152, 153, 154, 208, 209, 210, 211, 212, 253, 263, 280,
            381, 386, 387, 426, 431,
            465, 467, 468, 469, 470, 471, 472, 473, 475, 487, 488, 494, 496, 497);

        // Bậc 3A: Huyền thoại (400 Ngọc, +30% HP/KI, +20% SĐ, chống lạnh — 17 cải trang)
        regCostumes(3, 20, 30, 400, true,
            264, 281, 310, 311, 404, 405, 406, 407, 408, 474, 476, 477, 492, 495, 498, 499, 501);

        // Bậc 3B: Thần / Tối thượng (450-500 Ngọc, +35% HP/KI, +22% SĐ, chống lạnh — 21 cải trang)
        regCostumes(3, 22, 35, 450, true, 312, 329, 380, 409, 411, 483, 489);
        regCostumes(3, 22, 35, 480, true, 484);
        regCostumes(3, 22, 35, 500, true, 466, 478, 479, 480, 481, 482, 485, 486, 493, 500, 502, 503, 504);

        // Phụ kiện 4 bậc (type == 5, Ô 5): opt 83 (+% CM), opt 41/42 (+% HP/KI), opt 43 (+% SĐ)
        ACC_SPECS.put(248, new AccSpec(60, 2, 3, 6));
        ACC_SPECS.put(249, new AccSpec(120, 4, 5, 10));
        ACC_SPECS.put(274, new AccSpec(220, 6, 8, 12));
        ACC_SPECS.put(309, new AccSpec(350, 8, 10, 15));

        // Thú cưỡi / Ván bay (type == 17, Ô 6): nền tốc độ 55, tăng +5..+15; KHÔNG cộng HP/KI/SĐ phẳng
        MOUNT_SPECS.put(213, new MountSpec(80,  60L, 60L,  5,  5,  5,  0, 0, 0,    0,    0));
        MOUNT_SPECS.put(179, new MountSpec(150, 62L, 62L,  7,  7,  8,  0, 0, 0,  300,  300));
        MOUNT_SPECS.put(217, new MountSpec(220, 63L, 63L,  8,  8,  0,  5, 0, 0,  500,  500));
        MOUNT_SPECS.put(272, new MountSpec(320, 64L, 64L,  9,  9, 10,  5, 0, 0,    0,    0));
        MOUNT_SPECS.put(446, new MountSpec(400, 66L, 66L, 11, 11, 12,  0, 0, 0,  800,  800));
        MOUNT_SPECS.put(451, new MountSpec(420, 67L, 67L, 12, 12, 10,  0, 0, 8,    0, 1000));
        MOUNT_SPECS.put(266, new MountSpec(450, 68L, 68L, 13, 13, 15,  8, 0, 0, 1000, 1000));
        MOUNT_SPECS.put(452, new MountSpec(460, 69L, 69L, 14, 14, 12,  0, 8, 0, 1000,    0));
        MOUNT_SPECS.put(453, new MountSpec(500, 70L, 70L, 15, 15, 15, 10, 0, 0, 1200, 1200));
    }

    private static void regCostumes(int tier, int atkPct, int hpKiPct, int gemPrice, boolean coldResist, int... ids) {
        CostumeSpec spec = new CostumeSpec(tier, atkPct, hpKiPct, gemPrice, coldResist);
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
        return getCostumeSpec(templateId).atkPct;
    }

    public static int getCostumeHpKiPct(int templateId) {
        return getCostumeSpec(templateId).hpKiPct;
    }

    public static boolean isBrolyCostumeId(int templateId) {
        return templateId == 465 || templateId == 466 || (templateId >= 310 && templateId <= 312);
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
        switch (templateId) {
            case 239: return 25;
            case 448: return 15;
            case 192: return 50;
            case 235: return 30;
            case 374: return 1_000;
            default: break;
        }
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
                it.options.add(new PlayerAccount.ItemOpt(83, a.critPct));
                it.options.add(new PlayerAccount.ItemOpt(41, a.hpKiPct));
                it.options.add(new PlayerAccount.ItemOpt(42, a.hpKiPct));
                it.options.add(new PlayerAccount.ItemOpt(43, a.atkPct));
                break;
            }
            case 6: {
                CostumeSpec cs = getCostumeSpec(tpl.id);
                it.options.add(new PlayerAccount.ItemOpt(41, cs.hpKiPct));
                it.options.add(new PlayerAccount.ItemOpt(42, cs.hpKiPct));
                it.options.add(new PlayerAccount.ItemOpt(43, cs.atkPct));
                break;
            }
            case 17: {
                MountSpec m = getMountSpec(tpl.id);
                it.options.add(new PlayerAccount.ItemOpt(19, m.optMove));
                it.options.add(new PlayerAccount.ItemOpt(27, m.optFly));
                if (m.expGoldPct > 0)   it.options.add(new PlayerAccount.ItemOpt(28, m.expGoldPct));
                if (m.leechBothPct > 0) it.options.add(new PlayerAccount.ItemOpt(89, m.leechBothPct));
                if (m.leechHpPct > 0)   it.options.add(new PlayerAccount.ItemOpt(24, m.leechHpPct));
                if (m.leechKiPct > 0)   it.options.add(new PlayerAccount.ItemOpt(25, m.leechKiPct));
                if (m.hpRegen5s > 0)    it.options.add(new PlayerAccount.ItemOpt(20, m.hpRegen5s));
                if (m.mpRegen5s > 0)    it.options.add(new PlayerAccount.ItemOpt(21, m.mpRegen5s));
                break;
            }
            case 27: {
                if (isWinterCoatId(tpl.id)) {
                    it.options.add(new PlayerAccount.ItemOpt(11, 6000));
                    it.options.add(new PlayerAccount.ItemOpt(15, 150));
                }
                break;
            }
        }
    }

    /** Đồng bộ trang bị mở rộng (Phụ kiện type=5, Cải trang type=6) từ save cũ sang quy chuẩn HP/KI > SĐ mới. */
    public static void normalizeLegacyEquipStats(PlayerAccount.ItemInst it) {
        if (it == null || it.templateId <= 0) return;
        DataMain.ItemTemplateDef tpl = DataMain.ITEMS.get(it.templateId);
        if (tpl == null || (tpl.type != 5 && tpl.type != 6)) return;
        List<int[]> customOpts = DataMain.studioItemOptionConfigs.get(it.templateId);
        if (customOpts != null && !customOpts.isEmpty()) return;
        it.options.removeIf(op -> op == null || op.id == 11 || op.id == 12 || op.id == 13
            || op.id == 15 || op.id == 16 || op.id == 17
            || op.id == 41 || op.id == 42 || op.id == 43 || op.id == 83);
        populateEquipOptions(it, tpl);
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

    private static MountSpec getEquippedMountSpec(PlayerAccount p) {
        if (p == null || FeatureFlags.ACTIVE_EQUIP_SLOTS <= 6 || p.bodyItems == null
                || p.bodyItems.length <= 6 || p.bodyItems[6] == null) {
            return null;
        }
        int tid = p.bodyItems[6].templateId;
        DataMain.ItemTemplateDef tpl = DataMain.ITEMS.get(tid);
        if (tpl != null ? (tpl.type != 17) : !MOUNT_SPECS.containsKey(tid)) {
            return null;
        }
        return getMountSpec(tid);
    }

    public static long getMountMoveSpeed(PlayerAccount p) {
        MountSpec spec = getEquippedMountSpec(p);
        return spec != null ? spec.moveSpeed : BASE_WALK_SPEED;
    }

    public static long getMountFlySpeed(PlayerAccount p) {
        MountSpec spec = getEquippedMountSpec(p);
        return spec != null ? spec.flySpeed : BASE_FLY_SPEED;
    }

    public static List<PlayerAccount.ItemInst> buildShopCostumes() {
        // Tạm gỡ toàn bộ cải trang khỏi Shop Mr. Satan để Admin tự cấu hình lại sau
        return Collections.emptyList();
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
