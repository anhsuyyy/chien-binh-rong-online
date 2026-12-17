package tlr.server;

import com.esotericsoftware.kryonet.Connection;

import java.io.IOException;
import java.util.*;
import java.util.concurrent.*;

import static tlr.server.GameWorld.*;
import static tlr.server.CombatDamageEngine.*;

/**
 * Quản lý Kinh Nghiệm (EXP), Tiềm Năng (luật chênh cấp +-5) & Lên Cấp Nhân Vật (Lv.1 -> Lv.80 MAX).
 */
public final class PlayerExpLevelManager {
    private PlayerExpLevelManager() {}

    public static long computeNroHitTiemNangPublic(PlayerAccount p, LiveMob m, long dealt) {
        return computeNroHitTiemNang(p, m, dealt);
    }

    static long computeNroHitTiemNang(PlayerAccount p, LiveMob m, long dealt) {
        if (m.templateId == 20) {
            return 35L + (long) p.level * 5L;
        }
        if (m.templateId == 95) {
            return Math.max(40L, Math.min(3500L, dealt / 2L + (long) p.level * 12L));
        }
        // GDD §2C: TNSM / Quái ≈ HP × 1.2 (chia theo sát thương thực gây ra effDmg * 1.2!)
        long effDmg = Math.min(Math.max(1L, dealt), m.maxHp);
        long base = Math.max(20L, Math.round(effDmg * 1.20));
        int levelDiff = m.level - p.level;
        if (levelDiff > 5) {
            base = (base * 125L) / 100L; // GDD: Quái cao hơn > 5 cấp -> +25% EXP / TNSM!
        } else if (levelDiff < -5) {
            base = base / 2L;            // GDD: Quái thấp hơn > 5 cấp -> giảm 50% EXP / TNSM!
        }
        int totalExpPct = Math.max(0, p.bonusExpPct) + ItemOptionDiversityHelper.getClanProximityExpPct(p.currentZone, p);
        if (totalExpPct > 0) {
            base = Math.round(base * (1.0 + totalExpPct / 100.0)); // #104, Ván bay, buff & opt 75 / Clan Skill 1
        }
        long eliteMult = m.isWorldBoss ? 5L : (m.variantId == 2 ? 3L : (m.variantId == 1 ? 2L : 1L));
        return Math.max(5L, base * eliteMult);
    }


    public static void addPlayerExp(PlayerAccount p, long gain) {
        addPlayerExp(p, gain, false);
    }

    public static void addPlayerExp(PlayerAccount p, long gain, boolean isMobCombat) {
        if (p == null) return;
        p.ensureNroStatsMigrated();
        long now = System.currentTimeMillis();
        double itemExpMult = 1.0;
        if (isMobCombat && FeatureFlags.ENABLE_CHARM_SHOP) {
            itemExpMult += CharmShopManager.getWisdomExpBonus(p, now);
        }
        long scaled = Math.max(1L, Math.round(gain * DataMain.studioExpMultiplier * itemExpMult));
        if (p.level >= 80) {
            p.exp = 0L;
            return;
        }
        final long popExpValue = p.exp + scaled;
        // Send cmd=52 sub=7 so Client pops green "+<scaled>" Sức mạnh!
        PacketWriter.send(p.conn, 52, out -> {
            out.writeByte(7);
            out.writeLong(popExpValue);
        });

        p.exp += scaled;
        int effectiveCap = p.getEffectiveLevelCap();
        long needed = DataMain.expForLevel(p.level);
        boolean leveled = false;
        while (p.level < effectiveCap && p.exp >= needed) {
            p.exp -= needed;
            p.level++;
            leveled = true;
            needed = DataMain.expForLevel(p.level);
        }
        if (p.level >= 80) {
            p.exp = 0L;
        } else if (p.level >= effectiveCap) {
            p.exp = Math.min(p.exp, Math.max(0L, needed - 1L));
            long nowMs = System.currentTimeMillis();
            if (nowMs - p.lastLevelCapToastMs >= 25_000L && p.conn != null) {
                p.lastLevelCapToastMs = nowMs;
                if (p.levelCapUnlockUntilMs > nowMs) {
                    PacketWriter.sendToast(p.conn, "Đang khai phá giới hạn Lv." + p.getNextLevelCap() + " (" + LevelCapManager.formatRemainDuration(p.levelCapUnlockUntilMs - nowMs) + " online)!");
                } else {
                    PacketWriter.sendToast(p.conn, "Đã chạm giới hạn Lv." + effectiveCap + "! Hãy đến Đảo Guru gặp Quốc Vương Namek để mở giới hạn!");
                }
            }
        }
        if (leveled) {
            p.recalcStats(true);
            PacketWriter.send(p.conn, 52, out -> {
                out.writeByte(8);
                out.writeInt(p.level);
                out.writeLong(p.exp);
                out.writeLong(DataMain.expForLevel(p.level));
                out.writeInt(p.getFreeSkillPoints());
            });
            PacketWriter.sendFullMyPlayerRefresh(p.conn, p);
            PacketWriter.sendHpMpUpdate(p.conn, p);
        } else {
            PacketWriter.sendSkillPoints(p.conn, p);
        }
    }
}
