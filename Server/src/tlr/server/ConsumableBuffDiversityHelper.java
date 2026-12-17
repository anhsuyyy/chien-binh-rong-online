package tlr.server;

import com.esotericsoftware.kryonet.Connection;

/**
 * Diversity consumable buff & food/apple handler (#222..#227, #237, #238, #254, #258, #259, #306..#308, #317..#320, #418..#423).
 */
public final class ConsumableBuffDiversityHelper {
    public static final int ITEM_PHO_MAI            = 222;
    public static final int ITEM_MAT_ONG            = 223;
    public static final int ITEM_FOOD_BREAD         = 224;
    public static final int ITEM_FOOD_CHICKEN_LEG   = 225;
    public static final int ITEM_FOOD_STEAK         = 226;
    public static final int ITEM_FOOD_ROAST_CHICKEN = 227;
    public static final int ITEM_SIEU_THANH_THUY    = 237;
    public static final int ITEM_SIEU_THAN_THUY     = 238;
    public static final int ITEM_CARROT             = 254;
    public static final int ITEM_APPLE_RED          = 258;
    public static final int ITEM_APPLE_GOLD         = 259;
    public static final int ITEM_CUONG_HUYET        = 306;
    public static final int ITEM_NO_KHI             = 307;
    public static final int ITEM_GIAP_XEN           = 308;
    public static final int ITEM_BO_HUYET           = 317;
    public static final int ITEM_BO_KHI             = 318;
    public static final int ITEM_THAN_GIAP_CELL_MAX = 319;
    public static final int ITEM_CUONG_NO           = 320;
    public static final int ITEM_CANDY_RED          = 418;
    public static final int ITEM_CANDY_YELLOW       = 419;
    public static final int ITEM_CANDY_PURPLE       = 420;
    public static final int ITEM_CANDY_GREEN        = 421;
    public static final int ITEM_CANDY_BLUE         = 422;
    public static final int ITEM_CANDY_ORANGE       = 423;

    public static final long FOOD_DURATION_MS          = 10L * 60_000L;
    public static final long COMBAT_POTION_DURATION_MS = 10L * 60_000L;
    public static final long CARROT_DURATION_MS        = 5L * 60_000L;
    public static final long LONG_BUFF_DURATION_MS     = 30L * 60_000L;

    public static final int[] ALL_PERSISTENT_BUFF_ITEMS = {
        ITEM_FOOD_BREAD, ITEM_FOOD_CHICKEN_LEG, ITEM_FOOD_STEAK, ITEM_FOOD_ROAST_CHICKEN,
        ITEM_CUONG_NO, ITEM_BO_HUYET, ITEM_CUONG_HUYET, ITEM_BO_KHI, ITEM_NO_KHI,
        ITEM_GIAP_XEN, ITEM_THAN_GIAP_CELL_MAX, ITEM_SIEU_THAN_THUY, ITEM_CARROT,
        ITEM_PHO_MAI, ITEM_MAT_ONG, ITEM_SIEU_THANH_THUY, MysteryCapsuleManager.ITEM_CAPSULE_DETECTOR,
        ITEM_CANDY_RED, ITEM_CANDY_YELLOW, ITEM_CANDY_PURPLE,
        ITEM_CANDY_GREEN, ITEM_CANDY_BLUE, ITEM_CANDY_ORANGE
    };

    private ConsumableBuffDiversityHelper() {}

    public static final class BuffBonus {
        public long flatHp, flatMp, flatAtk, flatDef, flatMobAtk;
        public int pctHp, pctMp, pctAtk, pctMobAtk, critPct, critDmgPct, dodgePct, expPct, goldPct, dmgReductionPct;
        public int regen5sHp, regen5sMp;
        public long petFlatAtk;
        public int petPctAtk;

        public void reset() {
            flatHp = flatMp = flatAtk = flatDef = flatMobAtk = 0L;
            pctHp = pctMp = pctAtk = pctMobAtk = critPct = critDmgPct = dodgePct = expPct = goldPct = dmgReductionPct = 0;
            regen5sHp = regen5sMp = 0;
            petFlatAtk = 0L;
            petPctAtk = 0;
        }
    }

    public static boolean isFoodBuffItem(int itemId) {
        return itemId >= ITEM_FOOD_BREAD && itemId <= ITEM_FOOD_ROAST_CHICKEN;
    }

    public static long getTimedBuffDurationMs(int itemId) {
        switch (itemId) {
            case ITEM_CARROT:
                return CARROT_DURATION_MS;
            case ITEM_PHO_MAI:
            case ITEM_MAT_ONG:
            case ITEM_SIEU_THANH_THUY:
                return LONG_BUFF_DURATION_MS;
            case MysteryCapsuleManager.ITEM_CAPSULE_DETECTOR:
                return MysteryCapsuleManager.DETECTOR_DURATION_MS;
            case ITEM_FOOD_BREAD:
            case ITEM_FOOD_CHICKEN_LEG:
            case ITEM_FOOD_STEAK:
            case ITEM_FOOD_ROAST_CHICKEN:
            case ITEM_CUONG_HUYET:
            case ITEM_NO_KHI:
            case ITEM_GIAP_XEN:
            case ITEM_BO_HUYET:
            case ITEM_BO_KHI:
            case ITEM_THAN_GIAP_CELL_MAX:
            case ITEM_CUONG_NO:
            case ITEM_SIEU_THAN_THUY:
            case ITEM_CANDY_RED:
            case ITEM_CANDY_YELLOW:
            case ITEM_CANDY_PURPLE:
            case ITEM_CANDY_GREEN:
            case ITEM_CANDY_BLUE:
            case ITEM_CANDY_ORANGE:
                return COMBAT_POTION_DURATION_MS;
            default:
                return -1L;
        }
    }

    public static boolean tryHandleConsumableUse(Connection conn, PlayerAccount p, int bagSlot,
                                                  DataMain.ItemTemplateDef tpl, long now) {
        if (p == null || tpl == null || bagSlot < 0 || p.bagItems == null || bagSlot >= p.bagItems.length) {
            return false;
        }
        final int itemId = tpl.id;
        final boolean isApple = (itemId == ITEM_APPLE_RED || itemId == ITEM_APPLE_GOLD);
        final long durMs = isApple ? 0L : getTimedBuffDurationMs(itemId);
        if (!isApple && durMs <= 0L) return false;
        if (PlayerTradeManager.rejectIfTrading(p)) return true;

        final Connection c = conn != null ? conn : p.conn;
        final String itemName = tpl.name != null ? tpl.name : ("#" + itemId);
        synchronized (p) {
            PlayerAccount.ItemInst it = p.bagItems[bagSlot];
            if (it == null || it.templateId != itemId || it.quantity <= 0) return false;
            if (p.hp <= 0L) {
                PacketWriter.sendToast(c, "Bạn đang kiệt sức, không thể sử dụng vật phẩm này!");
                return true;
            }
            if (p.isCrowdControlled(now)) {
                PacketWriter.sendToast(c, "Đang bị khống chế, không thể sử dụng vật phẩm này!");
                return true;
            }
            if (itemId == ITEM_BO_HUYET && hasActive(p, ITEM_CUONG_HUYET, now)) {
                PacketWriter.sendToast(c, "Đang có hiệu lực Cuồng huyết (Cấp 2) mạnh hơn!");
                return true;
            }
            if (itemId == ITEM_BO_KHI && hasActive(p, ITEM_NO_KHI, now)) {
                PacketWriter.sendToast(c, "Đang có hiệu lực Nộ khí (Cấp 2) mạnh hơn!");
                return true;
            }
            if (itemId == ITEM_GIAP_XEN && hasActive(p, ITEM_THAN_GIAP_CELL_MAX, now)) {
                PacketWriter.sendToast(c, "Đang có hiệu lực Thần giáp Cell Max (Cấp 2) mạnh hơn!");
                return true;
            }
            if (isApple && p.hp >= p.maxHp && p.mp >= p.maxMp && p.stamina >= p.maxStamina) {
                PacketWriter.sendToast(c, "HP, KI và Thể lực đã đầy!");
                return true;
            }
            it.quantity -= 1;
            if (it.quantity <= 0) p.bagItems[bagSlot] = null;

            if (isApple) {
                p.stamina = p.maxStamina;
                if (itemId == ITEM_APPLE_GOLD) {
                    p.hp = p.maxHp;
                    p.mp = p.maxMp;
                } else {
                    p.hp = Math.min(p.maxHp, p.hp + p.maxHp / 2L);
                    p.mp = Math.min(p.maxMp, p.mp + p.maxMp / 2L);
                }
            } else {
                removeExclusiveCounterpartsLocked(p, itemId);
                long prevMaxHp = p.maxHp;
                long prevMaxMp = p.maxMp;
                long baseUntil = Math.max(now, p.itemBuffUntilMs.getOrDefault(itemId, 0L));
                p.itemBuffUntilMs.put(itemId, baseUntil + durMs);
                p.recalcStats(false);
                if (itemId == ITEM_CARROT) {
                    p.hp = Math.min(p.maxHp, p.hp + p.maxHp / 2L);
                    p.mp = Math.min(p.maxMp, p.mp + p.maxMp / 2L);
                } else {
                    if (p.maxHp > prevMaxHp) p.hp = Math.min(p.maxHp, p.hp + (p.maxHp - prevMaxHp));
                    if (p.maxMp > prevMaxMp) p.mp = Math.min(p.maxMp, p.mp + (p.maxMp - prevMaxMp));
                }
            }
        }

        if (isApple) {
            PacketWriter.send(c, 52, out -> {
                out.writeByte(11);
                out.writeInt(p.stamina);
                out.writeInt(p.maxStamina);
            });
            PacketWriter.sendHpMpUpdate(c, p);
            PacketWriter.sendBagItems(c, p);
            PacketWriter.sendItemShortcuts(c, p);
        } else {
            PacketWriter.sendFullMyPlayerRefresh(c, p);
            PacketWriter.sendHpMpUpdate(c, p);
            PacketWriter.sendBagItems(c, p);
            PacketWriter.sendItemShortcuts(c, p);
            PacketWriter.sendHudBuffTimers(p);
            if (isFoodBuffItem(itemId) && FeatureFlags.ENABLE_PETS && p.pet != null && p.pet.exists && c != null) {
                PetZoneSyncService.sendPetStatsOnly(c, p);
            }
        }
        PacketWriter.sendToast(c, "Đã sử dụng " + itemName + "!");
        p.save();
        return true;
    }

    private static void removeExclusiveCounterpartsLocked(PlayerAccount p, int itemId) {
        if (isFoodBuffItem(itemId)) {
            for (int fid = ITEM_FOOD_BREAD; fid <= ITEM_FOOD_ROAST_CHICKEN; fid++) {
                if (fid != itemId) p.itemBuffUntilMs.remove(fid);
            }
            return;
        }
        switch (itemId) {
            case ITEM_CUONG_HUYET:        p.itemBuffUntilMs.remove(ITEM_BO_HUYET); break;
            case ITEM_BO_HUYET:           p.itemBuffUntilMs.remove(ITEM_CUONG_HUYET); break;
            case ITEM_NO_KHI:             p.itemBuffUntilMs.remove(ITEM_BO_KHI); break;
            case ITEM_BO_KHI:             p.itemBuffUntilMs.remove(ITEM_NO_KHI); break;
            case ITEM_THAN_GIAP_CELL_MAX: p.itemBuffUntilMs.remove(ITEM_GIAP_XEN); break;
            case ITEM_GIAP_XEN:           p.itemBuffUntilMs.remove(ITEM_THAN_GIAP_CELL_MAX); break;
            default: break;
        }
    }

    private static boolean hasActive(PlayerAccount p, int itemId, long now) {
        return p.itemBuffUntilMs.getOrDefault(itemId, 0L) > now;
    }

    public static BuffBonus computeActiveBuffBonuses(PlayerAccount p, long now) {
        BuffBonus bonus = new BuffBonus();
        computeActiveBuffBonuses(p, now, bonus);
        return bonus;
    }

    public static void computeActiveBuffBonuses(PlayerAccount p, long now, BuffBonus b) {
        if (b == null) return;
        b.reset();
        if (p == null || p.isBoss || p.itemBuffUntilMs.isEmpty()) return;

        // Food (mutually exclusive: highest tier takes priority if both exist)
        if (hasActive(p, ITEM_FOOD_ROAST_CHICKEN, now)) {
            b.regen5sHp += 800; b.regen5sMp += 800;
            b.flatAtk += 1_200L; b.pctAtk += 10;
            b.petFlatAtk += 1_200L; b.petPctAtk += 10;
        } else if (hasActive(p, ITEM_FOOD_STEAK, now)) {
            b.regen5sHp += 500; b.regen5sMp += 500;
            b.flatAtk += 800L; b.pctAtk += 8; b.critPct += 5;
        } else if (hasActive(p, ITEM_FOOD_CHICKEN_LEG, now)) {
            b.regen5sHp += 300; b.regen5sMp += 300;
            b.flatAtk += 500L; b.pctAtk += 5;
        } else if (hasActive(p, ITEM_FOOD_BREAD, now)) {
            b.regen5sHp += 150; b.regen5sMp += 150;
            b.flatAtk += 300L;
        }

        // Tier 2 vs Tier 1 mutually exclusive combat buffs
        if (hasActive(p, ITEM_CUONG_HUYET, now)) {
            b.pctHp += 120; b.flatHp += 25_000L;
        } else if (hasActive(p, ITEM_BO_HUYET, now)) {
            b.pctHp += 100;
        }

        if (hasActive(p, ITEM_NO_KHI, now)) {
            b.pctMp += 120; b.flatMp += 25_000L;
        } else if (hasActive(p, ITEM_BO_KHI, now)) {
            b.pctMp += 100;
        }

        if (hasActive(p, ITEM_THAN_GIAP_CELL_MAX, now)) {
            b.dmgReductionPct = Math.max(b.dmgReductionPct, 60);
            b.flatDef += 800L;
        } else if (hasActive(p, ITEM_GIAP_XEN, now)) {
            b.dmgReductionPct = Math.max(b.dmgReductionPct, 50);
        }

        if (hasActive(p, ITEM_CUONG_NO, now)) b.pctAtk += 100;
        if (hasActive(p, ITEM_CARROT, now)) { b.flatAtk += 1_500L; b.pctMobAtk += 10; }
        if (hasActive(p, ITEM_SIEU_THAN_THUY, now)) {
            b.pctHp += 30; b.pctMp += 30; b.pctAtk += 15; b.flatAtk += 1_000L;
        }
        if (hasActive(p, ITEM_PHO_MAI, now)) { b.expPct += 50; b.goldPct += 20; }
        if (hasActive(p, ITEM_MAT_ONG, now)) b.expPct += 100;
        if (hasActive(p, ITEM_SIEU_THANH_THUY, now)) { b.expPct += 50; b.pctMobAtk += 10; }

        // 6 Event Candies (#418..#423)
        if (hasActive(p, ITEM_CANDY_RED, now))    { b.expPct += 20; b.goldPct += 20; b.flatMobAtk += 500L; }
        if (hasActive(p, ITEM_CANDY_YELLOW, now)) { b.dodgePct += 6; b.flatDef += 300L; }
        if (hasActive(p, ITEM_CANDY_PURPLE, now)) { b.critPct += 10; b.critDmgPct += 10; }
        if (hasActive(p, ITEM_CANDY_GREEN, now))  { b.pctHp += 30; b.flatHp += 10_000L; }
        if (hasActive(p, ITEM_CANDY_BLUE, now))   { b.pctMp += 30; b.flatMp += 10_000L; }
        if (hasActive(p, ITEM_CANDY_ORANGE, now)) { b.pctAtk += 10; b.flatAtk += 1_000L; }
    }

    public static long getActiveFlatMobAtk(PlayerAccount p, long now) {
        if (p == null || p.isBoss || p.itemBuffUntilMs.isEmpty()) return 0L;
        return hasActive(p, ITEM_CANDY_RED, now) ? 500L : 0L;
    }

    public static int getActivePctMobAtk(PlayerAccount p, long now) {
        if (p == null || p.isBoss || p.itemBuffUntilMs.isEmpty()) return 0;
        int pct = 0;
        if (hasActive(p, ITEM_CARROT, now)) pct += 10;
        if (hasActive(p, ITEM_SIEU_THANH_THUY, now)) pct += 10;
        return pct;
    }

    public static int getActiveDamageReductionPct(PlayerAccount p, long now) {
        if (p == null || p.isBoss || p.itemBuffUntilMs.isEmpty()) return 0;
        if (hasActive(p, ITEM_THAN_GIAP_CELL_MAX, now)) return 60;
        if (hasActive(p, ITEM_GIAP_XEN, now)) return 50;
        return 0;
    }

    public static int getActiveExpBonusPct(PlayerAccount p, long now) {
        if (p == null || p.isBoss || p.itemBuffUntilMs.isEmpty()) return 0;
        int exp = 0;
        if (hasActive(p, ITEM_PHO_MAI, now)) exp += 50;
        if (hasActive(p, ITEM_MAT_ONG, now)) exp += 100;
        if (hasActive(p, ITEM_SIEU_THANH_THUY, now)) exp += 50;
        if (hasActive(p, ITEM_CANDY_RED, now)) exp += 20;
        return exp;
    }

    public static int getActiveGoldBonusPct(PlayerAccount p, long now) {
        if (p == null || p.isBoss || p.itemBuffUntilMs.isEmpty()) return 0;
        int gold = 0;
        if (hasActive(p, ITEM_PHO_MAI, now)) gold += 20;
        if (hasActive(p, ITEM_CANDY_RED, now)) gold += 20;
        return gold;
    }
}
