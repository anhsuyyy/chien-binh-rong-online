package tlr.server;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Hệ thống Giáp Luyện Tập Chuẩn NRO (<= 400 dòng):
 *  - 3 cấp cố định % Sức đánh bán tại Mr. Satan (#25 ở #28 Đảo Kame):
 *      + Cấp 1 (#219 Tạ đeo tay): 10%
 *      + Cấp 2 (#221 Mai rùa / #449): 20%
 *      + Cấp 3 (#220 Giáp luyện tập / #450): 30%
 *  - Tích thời gian tối đa 1,000 phút (hiển thị qua opt 38 trong Hành trang, KHÔNG hiện dưới HUD):
 *      + ĐANG MẶC online (bodyItems[7]): trừ -10%/-20%/-30% SĐ, mỗi phút online +1 phút (max 1,000),
 *        kích hoạt đầy đủ dòng Linh Hồn Rồng đã ép trên giáp (VD: -30% + 15% = -15% SĐ).
 *      + THÁO ĐỂ HÀNH TRANG: CHỈ tính duy nhất chiếc Giáp LT cuối cùng vừa được cởi ra nếu còn phút > 0
 *        (+10%/+20%/+30% SĐ, KHÔNG tính dòng Linh Hồn Rồng), mỗi phút online trừ -1 phút, về 0 tự ngắt.
 *        Các chiếc khác trong hành trang dù còn phút vẫn không được tính/trừ cho tới khi được mặc rồi cởi ra.
 */
public final class TrainingArmorManager {
    private TrainingArmorManager() {}

    public static final int BODY_SLOT_TRAINING_ARMOR = 7;
    public static final int MAX_TRAINING_MINUTES = 1000;
    public static final long ONE_MINUTE_MS = 60_000L;

    public static final int ITEM_TIER1_10PCT = 219; // Tạ đeo tay (10%)
    public static final int ITEM_TIER2_20PCT = 221; // Mai rùa (20%)
    public static final int ITEM_TIER3_30PCT = 220; // Giáp luyện tập ấn Whis (30%)

    private static final Map<Integer, Long> LAST_TICK_MS = new ConcurrentHashMap<>();
    private static final Map<Integer, Long> ACCUM_ONLINE_MS = new ConcurrentHashMap<>();

    public static boolean isTrainingArmorId(int templateId) {
        return getFixedPercent(templateId) > 0;
    }

    /** % Sức đánh cố định của từng mẫu Giáp luyện tập (0 nếu không phải Giáp luyện tập). */
    public static int getFixedPercent(int templateId) {
        switch (templateId) {
            case 219: return 10;
            case 221:
            case 449: return 20;
            case 220:
            case 450: return 30;
            default:  return 0;
        }
    }

    public static int getShopGoldPrice(int templateId) {
        switch (templateId) {
            case 219: return 500_000;
            case 221: return 2_500_000;
            case 220: return 10_000_000;
            default:  return 1_000_000;
        }
    }

    public static int getMinutes(PlayerAccount.ItemInst it) {
        if (it == null) return 0;
        int m = ForgeSystem.getOptParam(it, ForgeConfig.OPT_TRAINING_MINUTES);
        return Math.max(0, Math.min(MAX_TRAINING_MINUTES, m));
    }

    public static void setMinutes(PlayerAccount.ItemInst it, int minutes) {
        if (it == null || !isTrainingArmorId(it.templateId)) return;
        int clamped = Math.max(0, Math.min(MAX_TRAINING_MINUTES, minutes));
        rebuildTrainingArmorOptions(it, clamped);
    }

    public static PlayerAccount.ItemInst createNewTrainingArmor(int templateId, int initialMinutes) {
        PlayerAccount.ItemInst it = new PlayerAccount.ItemInst(templateId, 1);
        rebuildTrainingArmorOptions(it, initialMinutes);
        return it;
    }

    /** Chuẩn hóa toàn bộ dòng hiển thị của Giáp luyện tập: opt 59, opt 60, opt 38 (phút), sao Linh Hồn & Linh Hồn Rồng! */
    public static void rebuildTrainingArmorOptions(PlayerAccount.ItemInst eq, int overrideMinutes) {
        if (eq == null || !isTrainingArmorId(eq.templateId)) return;
        int pct = getFixedPercent(eq.templateId);
        int mins = overrideMinutes >= 0 ? Math.max(0, Math.min(MAX_TRAINING_MINUTES, overrideMinutes)) : getMinutes(eq);

        // Giáp luyện tập KHÔNG khảm Đá Ngũ Sắc và KHÔNG đập cấp +1..+7!
        if (eq.socketStones != null) eq.socketStones.clear();
        if (eq.baseOpts != null) eq.baseOpts.clear();

        if (eq.socketSouls != null && !eq.socketSouls.isEmpty()) {
            List<PlayerAccount.ItemInst> cleanSouls = new ArrayList<>();
            for (PlayerAccount.ItemInst sl : eq.socketSouls) {
                if (sl != null && sl.templateId >= 103 && sl.templateId <= 109 && cleanSouls.size() < 5) {
                    cleanSouls.add(new PlayerAccount.ItemInst(sl.templateId, 1));
                }
            }
            eq.socketSouls = cleanSouls;
        }

        int soulStars = ForgeSystem.getSoulStarCount(eq);
        eq.options.clear();
        eq.options.add(new PlayerAccount.ItemOpt(ForgeConfig.OPT_WEAR_ATK_PENALTY, pct));
        eq.options.add(new PlayerAccount.ItemOpt(ForgeConfig.OPT_UNWEAR_ATK_BONUS, pct));
        // Luôn hiển thị dòng Thời gian hiệu lực (kể cả 0 phút -> hiện 0 phút hoặc cập nhật ngay khi có phút)
        eq.options.add(new PlayerAccount.ItemOpt(ForgeConfig.OPT_TRAINING_MINUTES, mins));

        if (soulStars > 0) {
            ForgeSystem.setOptParam(eq, ForgeConfig.OPT_STAR_SLOTS, soulStars);
        }
        // Dòng "Linh hồn rồng đã ép:" & chỉ số % hiển thị gọn ở dưới popup qua agh.d()!
    }

    private static void clearFlagOnArray(PlayerAccount.ItemInst[] arr) {
        if (arr == null) return;
        for (PlayerAccount.ItemInst it : arr) {
            if (it != null) it.activeTrainingArmor = false;
        }
    }

    /** Xóa cờ kích hoạt trên toàn bộ trang bị của nhân vật (túi, người, rương, đệ tử). */
    public static void clearAllActiveArmors(PlayerAccount p) {
        if (p == null) return;
        clearFlagOnArray(p.bodyItems);
        clearFlagOnArray(p.bagItems);
        clearFlagOnArray(p.boxItems);
        if (p.pet != null) clearFlagOnArray(p.pet.bodyItems);
    }

    /** Khi mặc Giáp luyện tập vào ô 7: tắt hiệu lực chiếc cũ trong túi & reset bộ đếm lẻ phút. */
    public static void onEquipTrainingArmor(PlayerAccount p) {
        clearAllActiveArmors(p);
        if (p != null) ACCUM_ONLINE_MS.put(p.playerId, 0L);
    }

    /** Khi cởi Giáp luyện tập từ ô 7 ra túi: chỉ đánh dấu duy nhất chiếc vừa cởi ra này được tính. */
    public static void onUnequipTrainingArmor(PlayerAccount p, PlayerAccount.ItemInst unequipped) {
        clearAllActiveArmors(p);
        if (unequipped != null && isTrainingArmorId(unequipped.templateId)) {
            unequipped.activeTrainingArmor = true;
        }
        if (p != null) ACCUM_ONLINE_MS.put(p.playerId, 0L);
    }

    /** Tắt cờ kích hoạt khi vật phẩm rời Hành trang (cất Rương, lấy từ Rương ra, hoặc vứt bỏ). */
    public static void onRemoveFromActiveBag(PlayerAccount.ItemInst it) {
        if (it != null) it.activeTrainingArmor = false;
    }

    /** Tắt cờ kích hoạt khi bán/xóa vật phẩm khỏi Hành trang; tự recalcStats & gửi refresh nếu món đó đang active. */
    public static boolean onRemoveFromActiveBag(PlayerAccount p, PlayerAccount.ItemInst it) {
        if (it == null) return false;
        boolean wasActive = it.activeTrainingArmor;
        it.activeTrainingArmor = false;
        if (p != null && wasActive) {
            p.recalcStats(false);
            if (p.conn != null && p.conn.isConnected()) {
                PacketWriter.sendFullMyPlayerRefresh(p.conn, p);
            }
            return true;
        }
        return false;
    }

    /** Chuẩn hóa trạng thái cờ sau khi đọc JSON: tối đa 1 chiếc active trong Hành trang khi không mặc trên người. */
    public static void sanitizePlayerTrainingArmors(PlayerAccount p) {
        if (p == null) return;
        clearFlagOnArray(p.bodyItems);
        clearFlagOnArray(p.boxItems);
        if (p.pet != null) clearFlagOnArray(p.pet.bodyItems);
        PlayerAccount.ItemInst worn = (p.bodyItems != null && BODY_SLOT_TRAINING_ARMOR < p.bodyItems.length)
            ? p.bodyItems[BODY_SLOT_TRAINING_ARMOR] : null;
        if (worn != null && isTrainingArmorId(worn.templateId)) {
            clearFlagOnArray(p.bagItems);
            return;
        }
        boolean found = false;
        if (p.bagItems != null) {
            for (PlayerAccount.ItemInst it : p.bagItems) {
                if (it == null) continue;
                if (!found && isTrainingArmorId(it.templateId) && it.activeTrainingArmor) {
                    found = true;
                } else {
                    it.activeTrainingArmor = false;
                }
            }
        }
    }

    /** Chỉ tìm chiếc Giáp luyện tập cuối cùng được cởi ra trong Hành trang nếu vẫn còn phút (> 0). */
    public static int findActiveBagArmorIndex(PlayerAccount p) {
        if (p == null || p.bagItems == null) return -1;
        for (int i = 0; i < p.bagItems.length; i++) {
            PlayerAccount.ItemInst it = p.bagItems[i];
            if (it == null || !isTrainingArmorId(it.templateId) || !it.activeTrainingArmor) continue;
            return getMinutes(it) > 0 ? i : -1;
        }
        return -1;
    }

    /**
     * Tính chỉ số Giáp luyện tập vào nhân vật:
     *  - ĐANG MẶC (bodyItems[7] != null): trừ -pct% SĐ + cộng toàn bộ dòng Linh Hồn Rồng đang ép trên giáp!
     *  - THÁO ĐỂ TÚI (bodyItems[7] == null): chỉ cộng +pct% SĐ của chiếc giáp cuối cùng được cởi ra nếu còn phút (KHÔNG tính Linh Hồn)!
     */
    public static void applyToPlayerStats(PlayerAccount p, PlayerAccount.EquipBonus eb) {
        if (p == null || eb == null || p.bodyItems == null) return;
        PlayerAccount.ItemInst worn = (BODY_SLOT_TRAINING_ARMOR < p.bodyItems.length)
            ? p.bodyItems[BODY_SLOT_TRAINING_ARMOR] : null;
        if (worn != null && isTrainingArmorId(worn.templateId)) {
            int pct = getFixedPercent(worn.templateId);
            eb.pctAtk -= pct;
            if (worn.socketSouls != null) {
                for (PlayerAccount.ItemInst sl : worn.socketSouls) {
                    if (sl == null) continue;
                    switch (sl.templateId) {
                        case ForgeConfig.SOUL_EXP_GOLD: eb.expGoldPct += 5; break;
                        case ForgeConfig.SOUL_HP:       eb.pctHp += 5;      break;
                        case ForgeConfig.SOUL_KI:       eb.pctMp += 5;      break;
                        case ForgeConfig.SOUL_LEECH:    eb.leechPct += 5;   break;
                        case ForgeConfig.SOUL_DODGE:    eb.dodgePct += 2;   break;
                        case ForgeConfig.SOUL_REFLECT:  eb.reflectPct += 5; break;
                        case ForgeConfig.SOUL_DMG:      eb.pctAtk += 3;     break;
                    }
                }
            }
            return;
        }
        int bagIdx = findActiveBagArmorIndex(p);
        PlayerAccount.ItemInst bagArmor = (bagIdx >= 0 && p.bagItems != null && bagIdx < p.bagItems.length)
            ? p.bagItems[bagIdx] : null;
        if (bagArmor != null) {
            eb.pctAtk += getFixedPercent(bagArmor.templateId);
        }
    }

    /** Tick mỗi nhịp trên người chơi đang online: tích +1p/phút khi mặc (max 1000p), trừ -1p/phút chiếc vừa cởi ra. */
    public static void tickOnlinePlayer(PlayerAccount p, long now) {
        if (p == null || p.isBoss || p.conn == null || !p.conn.isConnected()) return;
        Long prev = LAST_TICK_MS.put(p.playerId, now);
        if (prev == null) return;
        long delta = now - prev;
        if (delta <= 0L || delta > 15_000L) return; // Bỏ qua khoảng nghỉ khi vừa đăng nhập lại (đóng băng khi offline!)

        PlayerAccount.ItemInst worn = (p.bodyItems != null && BODY_SLOT_TRAINING_ARMOR < p.bodyItems.length)
            ? p.bodyItems[BODY_SLOT_TRAINING_ARMOR] : null;
        boolean wearing = (worn != null && isTrainingArmorId(worn.templateId));
        int activeBagIdx = wearing ? -1 : findActiveBagArmorIndex(p);

        if (!wearing && activeBagIdx < 0) {
            ACCUM_ONLINE_MS.remove(p.playerId);
            return;
        }
        if (wearing && getMinutes(worn) >= MAX_TRAINING_MINUTES) {
            ACCUM_ONLINE_MS.put(p.playerId, 0L);
            return;
        }

        long acc = ACCUM_ONLINE_MS.getOrDefault(p.playerId, 0L) + delta;
        if (acc < ONE_MINUTE_MS) {
            ACCUM_ONLINE_MS.put(p.playerId, acc);
            return;
        }
        int elapsedMins = (int) (acc / ONE_MINUTE_MS);
        ACCUM_ONLINE_MS.put(p.playerId, acc % ONE_MINUTE_MS);

        if (wearing) {
            int oldM = getMinutes(worn);
            int newM = Math.min(MAX_TRAINING_MINUTES, oldM + elapsedMins);
            if (newM != oldM) {
                setMinutes(worn, newM);
                p.save();
                PacketWriter.sendBodyItems(p.conn, p);
            }
        } else {
            PlayerAccount.ItemInst bagArmor = (activeBagIdx >= 0 && p.bagItems != null && activeBagIdx < p.bagItems.length)
                ? p.bagItems[activeBagIdx] : null;
            if (bagArmor == null || !isTrainingArmorId(bagArmor.templateId) || !bagArmor.activeTrainingArmor) {
                ACCUM_ONLINE_MS.remove(p.playerId);
                return;
            }
            int oldM = getMinutes(bagArmor);
            int newM = Math.max(0, oldM - elapsedMins);
            setMinutes(bagArmor, newM);
            p.save();
            PacketWriter.sendBagItems(p.conn, p);
            if (newM == 0) {
                p.recalcStats(false);
                PacketWriter.sendFullMyPlayerRefresh(p.conn, p);
                PacketWriter.sendToast(p.conn, "Giáp luyện tập trong hành trang đã hết thời gian hiệu lực!");
            }
        }
    }

    public static void clearSessionOnLogout(int playerId) {
        LAST_TICK_MS.remove(playerId);
    }
}
