package tlr.server;

import com.esotericsoftware.kryonet.Connection;

import java.io.IOException;
import java.util.*;
import java.util.concurrent.*;

import static tlr.server.GameWorld.*;
import static tlr.server.CombatDamageEngine.*;

/**
 * Quản lý Cộng Điểm 5 Chỉ Số Gốc (HP +400, KI +400, Sức đánh +20, Giáp +2, Chí mạng +0.1%).
 */
public final class StatPointManager {
    private StatPointManager() {}

    /**
     * GDD §2A 4-Stat Free Point Upgrade Handler (`Max Lv.80`, `10 điểm tự do / Level` = `Max 800 điểm`):
     *  - statId = 1: HP (+400 HP / điểm)
     *  - statId = 2: KI (+400 KI / điểm)
     *  - statId = 3 (or legacy 6): Sức đánh (+20 SD / điểm)
     *  - statId = 4: Chí mạng (+0.1% CM / điểm)
     *  - statId = 5: Giáp (+2 Giáp / điểm)
     * Supports encoded rawCode = statId * 1000 + requestedPoints (+1 / +10 / +100 điểm).
     */
    public static void handleUpgradePotential(PlayerAccount p, int rawCode) {
        p.ensureNroStatsMigrated();
        int statId = rawCode >= 1000 ? (rawCode / 1000) : rawCode;
        int reqPts = rawCode >= 1000 ? (rawCode % 1000) : 1;
        if (statId == 6) statId = 3;
        if (statId < 1 || statId > 5 || reqPts <= 0) return;

        int free = p.getFreeStatPoints();
        if (free <= 0) {
            PacketWriter.sendToast(p.conn, "Bạn đã phân bổ hết điểm tự do! Hãy lên thêm cấp độ (+10 điểm/cấp) hoặc dùng Vé tẩy điểm.");
            return;
        }
        int spend = Math.min(free, reqPts);
        long hpAdded = 0L;
        long mpAdded = 0L;
        String toastMsg;

        switch (statId) {
            case 1:
                p.allocHpPts += spend;
                hpAdded = spend * 400L;
                toastMsg = "Đã cộng +" + spend + " điểm HP (+" + hpAdded + " HP gốc)!";
                break;
            case 2:
                p.allocKiPts += spend;
                mpAdded = spend * 400L;
                toastMsg = "Đã cộng +" + spend + " điểm KI (+" + mpAdded + " KI gốc)!";
                break;
            case 3:
                p.allocSdPts += spend;
                toastMsg = "Đã cộng +" + spend + " điểm Sức đánh (+" + (spend * 20L) + " SĐ gốc)!";
                break;
            case 4:
                p.allocCritPts += spend;
                toastMsg = String.format(Locale.US, "Đã cộng +%d điểm Chí mạng (+%.1f%% Chí mạng gốc)!", spend, spend * 0.1);
                break;
            case 5:
                p.allocDefPts += spend;
                toastMsg = "Đã cộng +" + spend + " điểm Giáp (+" + (spend * 2L) + " Giáp gốc)!";
                break;
            default:
                return;
        }

        p.recalcStats(false);
        if (hpAdded > 0L) p.hp = Math.min(p.maxHp, p.hp + hpAdded);
        if (mpAdded > 0L) p.mp = Math.min(p.maxMp, p.mp + mpAdded);
        PacketWriter.sendSkillPoints(p.conn, p);
        PacketWriter.sendFullMyPlayerRefresh(p.conn, p);
        PacketWriter.sendHpMpUpdate(p.conn, p);
        PacketWriter.sendToast(p.conn, toastMsg);

        if (FeatureFlags.ENABLE_STORY_QUESTS && p.mainQuestId == 3 && p.mainQuestStep == 4) {
            p.mainQuestStep = 6;
            p.mainQuestProgress = 1;
            PacketWriter.sendMainQuest(p.conn, p);
        }
        p.save();
    }
}
