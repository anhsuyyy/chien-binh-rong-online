package tlr.server;

import com.esotericsoftware.kryonet.Connection;

import java.io.IOException;
import java.util.*;
import java.util.concurrent.*;

import static tlr.server.GameWorld.*;
import static tlr.server.CombatDamageEngine.*;

/**
 * Quản lý Học & Nâng Cấp Kỹ Năng Nhân Vật (dùng Điểm Kỹ Năng +1/cấp).
 */
public final class SkillLearnManager {
    private SkillLearnManager() {}

    public static void handleLearnOrUpgradeSkill(PlayerAccount p, int skillId) {
        if (p == null) return;
        if (BossAiManager.isBossExclusiveSkill(skillId) || WorldConfig.isDeprecatedPlayerSkill(skillId)) {
            PacketWriter.sendToast(p.conn, "Kỹ năng này thuộc bộ chiêu thức độc quyền của Boss!");
            return;
        }
        synchronized (p) {
            DataMain.SkillTemplateDef st = DataMain.SKILLS.get(skillId);
            if (st == null || !p.skills.containsKey(skillId)) return;
            int curLv = p.skills.getOrDefault(skillId, 0);
            if (curLv >= st.maxLevel()) {
                PacketWriter.sendToast(p.conn, "Kỹ năng đã đạt cấp tối đa!");
                return;
            }
            int nextLv = curLv + 1;
            DataMain.SkillLevelDef targetDef = st.getLevel(nextLv);
            if (targetDef == null) return;

            if (!DataMain.studioUnlockAllSkillsMax) {
                if (p.level < targetDef.reqPlayerLevel) {
                    PacketWriter.sendToast(p.conn, "Yêu cầu nhân vật đạt Cấp " + targetDef.reqPlayerLevel + " để học cấp tiếp theo!");
                    return;
                }
                if (p.getFreeSkillPoints() < 1) {
                    PacketWriter.sendToast(p.conn, "Không đủ Điểm Kỹ Năng (Cần 1 điểm, lên cấp sẽ nhận +1 điểm)!");
                    return;
                }
            }

            p.skills.put(skillId, nextLv);
            if (curLv == 0) {
                boolean already = false;
                for (int sc : p.skillShortcuts) if (sc == skillId) already = true;
                if (!already) {
                    for (int i = 0; i < p.skillShortcuts.length; i++) {
                        if (p.skillShortcuts[i] <= 0) {
                            p.skillShortcuts[i] = skillId;
                            break;
                        }
                    }
                }
            }
            p.skillPoints = p.getFreeSkillPoints();

            PacketWriter.send(p.conn, 28, out -> {
                out.writeByte(4);
                out.writeByte(skillId);
                out.writeByte(nextLv);
            });
            PacketWriter.sendSkillPoints(p.conn, p);
            PacketWriter.sendFullMyPlayerRefresh(p.conn, p);
            PacketWriter.sendSkillBarAndCooldowns(p.conn, p);
            PacketWriter.sendToast(p.conn, curLv == 0 ? ("Đã học " + st.name + "!") : ("Đã nâng " + st.name + " lên Cấp " + nextLv + "!"));
            p.save();
        }
    }
}
