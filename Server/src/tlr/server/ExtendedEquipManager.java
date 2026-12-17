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
        final int[][] extraOpts;

        AccSpec(int gemPrice, int critPct, int atkPct, int hpKiPct, int[][] extraOpts) {
            this.gemPrice = gemPrice;
            this.critPct = critPct;
            this.atkPct = atkPct;
            this.hpKiPct = hpKiPct;
            this.extraOpts = extraOpts;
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
        public final int movePct;
        public final int flatHp;
        public final int flatKi;
        public final int flatAtk;
        public final int flatDef;

        MountSpec(int gemPrice, long moveSpeed, long flySpeed, int optMove, int optFly,
                  int expGoldPct, int leechBothPct, int leechHpPct, int leechKiPct, int hpRegen5s, int mpRegen5s,
                  int movePct, int flatHp, int flatKi, int flatAtk, int flatDef) {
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
            this.movePct = movePct;
            this.flatHp = flatHp;
            this.flatKi = flatKi;
            this.flatAtk = flatAtk;
            this.flatDef = flatDef;
        }
    }

    private static final AccSpec DEFAULT_ACC = new AccSpec(60, 3, 0, 5,
        new int[][]{{13, 300}, {11, 3000}, {12, 3000}, {50, 30}});
    private static final MountSpec DEFAULT_MOUNT = new MountSpec(
        80, 60L, 60L, 5, 5, 5, 0, 0, 0, 0, 0, 5, 2500, 2500, 0, 0);

    private static final Map<Integer, AccSpec> ACC_SPECS = new HashMap<>();
    private static final Map<Integer, MountSpec> MOUNT_SPECS = new HashMap<>();

    static {
        // Phụ kiện 4 bậc (type == 5, Ô 5) — Cải trang 85 mẫu phân theo Archetype ở CostumeArchetypeCatalog
        ACC_SPECS.put(248, new AccSpec(60,  3,  0,  5, new int[][]{{13, 300}, {11, 3000}, {12, 3000}, {50, 30}}));
        ACC_SPECS.put(249, new AccSpec(120, 5,  5, 10, new int[][]{{14, 700}, {128, 10}, {28, 10}}));
        ACC_SPECS.put(274, new AccSpec(220, 7,  8, 12, new int[][]{{13, 500}, {18, 10}, {119, 8}, {120, 8}}));
        ACC_SPECS.put(309, new AccSpec(350, 9, 10, 15, new int[][]{{13, 900}, {11, 12000}, {12, 12000}, {18, 12}, {88, 6}}));

        // Thú cưỡi / Ván bay (type == 17, Ô 6): giữ tốc độ 60..70, bay miễn KI + % tốc chạy (opt 44) & chỉ số phẳng bổ trợ
        MOUNT_SPECS.put(213, new MountSpec(80,  60L, 60L,  5,  5,  5,  0, 0, 0,    0,    0,  5,  2500,  2500,    0,   0));
        MOUNT_SPECS.put(179, new MountSpec(150, 62L, 62L,  7,  7,  8,  0, 0, 0,  300,  300,  7,  3500,  3500,    0, 120));
        MOUNT_SPECS.put(217, new MountSpec(220, 63L, 63L,  8,  8,  0,  5, 0, 0,  500,  500,  8,  5000,     0,  400,   0));
        MOUNT_SPECS.put(272, new MountSpec(320, 64L, 64L,  9,  9, 10,  5, 0, 0,    0,    0,  9,     0,  7000,  550, 200));
        MOUNT_SPECS.put(446, new MountSpec(400, 66L, 66L, 11, 11, 12,  0, 0, 0,  800,  800, 11, 10000, 10000,    0, 250));
        MOUNT_SPECS.put(451, new MountSpec(420, 67L, 67L, 12, 12, 10,  0, 0, 8,    0, 1000, 12,     0, 12000,  650,   0));
        MOUNT_SPECS.put(266, new MountSpec(450, 68L, 68L, 13, 13, 15,  8, 0, 0, 1000, 1000, 13, 12000, 12000,  800,   0));
        MOUNT_SPECS.put(452, new MountSpec(460, 69L, 69L, 14, 14, 12,  0, 8, 0, 1000,    0, 14, 14000,     0,  900, 300));
        MOUNT_SPECS.put(453, new MountSpec(500, 70L, 70L, 15, 15, 15, 10, 0, 0, 1200, 1200, 15, 15000, 15000, 1100, 350));
    }

    public static CostumeSpec getCostumeSpec(int templateId) {
        return CostumeArchetypeCatalog.getCostumeSpec(templateId);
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
        return CostumeArchetypeCatalog.containsCostumeId(templateId)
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
        if (type == 6 || (type == 0 && CostumeArchetypeCatalog.containsCostumeId(templateId))) {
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
                if (a.critPct > 0) it.options.add(new PlayerAccount.ItemOpt(83, a.critPct));
                if (a.hpKiPct > 0) {
                    it.options.add(new PlayerAccount.ItemOpt(41, a.hpKiPct));
                    it.options.add(new PlayerAccount.ItemOpt(42, a.hpKiPct));
                }
                if (a.atkPct > 0) it.options.add(new PlayerAccount.ItemOpt(43, a.atkPct));
                for (int[] ex : a.extraOpts) it.options.add(new PlayerAccount.ItemOpt(ex[0], ex[1]));
                break;
            }
            case 6: {
                CostumeArchetypeCatalog.populateCostumeOptions(it, tpl.id);
                break;
            }
            case 17: {
                MountSpec m = getMountSpec(tpl.id);
                it.options.add(new PlayerAccount.ItemOpt(19, m.optMove));
                it.options.add(new PlayerAccount.ItemOpt(27, m.optFly));
                if (m.movePct > 0)      it.options.add(new PlayerAccount.ItemOpt(44, m.movePct));
                if (m.flatHp > 0)       it.options.add(new PlayerAccount.ItemOpt(11, m.flatHp));
                if (m.flatKi > 0)       it.options.add(new PlayerAccount.ItemOpt(12, m.flatKi));
                if (m.flatAtk > 0)      it.options.add(new PlayerAccount.ItemOpt(13, m.flatAtk));
                if (m.flatDef > 0)      it.options.add(new PlayerAccount.ItemOpt(15, m.flatDef));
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

    /** Đồng bộ trang bị mở rộng (Phụ kiện type=5, Cải trang type=6, Thú cưỡi type=17) từ save cũ sang quy chuẩn Archetype & phụ kiện mới. */
    public static void normalizeLegacyEquipStats(PlayerAccount.ItemInst it) {
        if (it == null || it.templateId <= 0) return;
        DataMain.ItemTemplateDef tpl = DataMain.ITEMS.get(it.templateId);
        if (tpl == null || (tpl.type != 5 && tpl.type != 6 && tpl.type != 17)) return;
        List<int[]> customOpts = DataMain.studioItemOptionConfigs.get(it.templateId);
        if (customOpts != null && !customOpts.isEmpty()) return;
        it.options.removeIf(op -> op == null || (op.id != 35 && op.id != 36 && op.id != 37
            && op.id != 38 && op.id != 40 && op.id != 124 && op.id != 125 && op.id != 126 && op.id != 127));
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
        int[] ids = {248, 249, 274, 309, 213, 179, 217, 272, 446, 451, 266, 452, 453};
        List<PlayerAccount.ItemInst> out = new ArrayList<>(ids.length);
        for (int id : ids) {
            if (DataMain.ITEMS.containsKey(id)) out.add(PlayerAccount.createStandardEquipItem(id));
        }
        return out;
    }
}
