package tlr.server;

import com.esotericsoftware.kryonet.Connection;

import java.io.IOException;
import java.util.*;
import java.util.concurrent.*;

import static tlr.server.GameWorld.*;
import static tlr.server.CombatDamageEngine.*;

/**
 * Kiểm tra Hồi Chiêu (CD), KI, Thể Lực & Điều Phối Thi Triển Kỹ Năng Sang Từng Hệ Riêng.
 */
public final class SkillCastDispatcher {
    private SkillCastDispatcher() {}

    // === COMBAT & ALL 32 SKILLS (cmd=18) ===
    public static void handleUseSkill(PlayerAccount p, int skillType, int skillId, int targetType, int targetId) {
        if (p.hp <= 0) return;
        ZoneInstance z = getZone(p.mapId, p.zoneId);
        int learnedLv = p.skills.getOrDefault(skillId, 0);
        if (learnedLv <= 0 || BossAiManager.isBossExclusiveSkill(skillId) || WorldConfig.isDeprecatedPlayerSkill(skillId)) {
            PacketWriter.sendToast(p.conn, BossAiManager.isBossExclusiveSkill(skillId)
                ? "Kỹ năng này chỉ dành riêng cho Boss!"
                : "Kỹ năng này không khả dụng!");
            return;
        }
        long now = System.currentTimeMillis();
        if (now < p.skillLockUntilMs || p.isCrowdControlled(now)) {
            return;
        }
        boolean isRecovSkill = (skillId == 21 || skillId == 37);
        boolean isHuytSao = (skillId == 17 || skillId == 46);
        if (p.energyRecovUntilMs > 0 && !isRecovSkill && !isHuytSao) {
            cancelEnergyRecovery(p);
        }
        if (isRecovSkill && p.energyRecovUntilMs > 0) {
            cancelEnergyRecovery(p);
            return;
        }
        if (skillId == 47 && p.holdingTroiUntilMs > 0L) {
            releaseCasterTroi(p);
            return;
        }
        DataMain.SkillTemplateDef st = DataMain.SKILLS.get(skillId);
        if (st == null) return;
        DataMain.SkillLevelDef lvDef = st.getLevel(learnedLv);
        int baseCdMs = DataMain.getEffectiveCooldownMs(skillId, learnedLv);
        if (baseCdMs <= 0 && (WorldConfig.isPlayerMeleeSkill(skillId) || skillId == 40 || skillId == 44)) {
            baseCdMs = (skillId == 38 || skillId == 44) ? 400 : 500;
        }
        int cdMs = (int) ItemOptionDiversityHelper.applySkillCooldownReduction(p, baseCdMs);
        final int cdOffsetMs = Math.max(0, baseCdMs - cdMs);
        long lastUse = p.lastSkillUseMs.getOrDefault(skillId, 0L);
        if (WorldConfig.isPlayerMeleeSkill(skillId) || skillId == 40 || skillId == 44) {
            if (now - lastUse < cdMs - 110) return;
        } else if (now - lastUse < cdMs - 150) {
            return;
        }
        if (skillId == 7 && p.isMonkey) {
            return;
        }
        if (skillId == 6 || skillId == 40) {
            if (!hasValidCombatTargetInRange(z, p, skillId, learnedLv, targetType, targetId)) {
                return;
            }
            long hpNeed = Math.max(1L, p.maxHp / 10L);
            if (p.hp <= hpNeed) {
                PacketWriter.sendToast(p.conn, "Không đủ 10% HP để sử dụng Kaioken!");
                return;
            }
        }
        if (skillId == 9 && !hasValidCombatTargetInRange(z, p, 9, learnedLv, targetType, targetId)) {
            return;
        }
        if (skillId == 22) {
            if (!hasValidCombatTargetInRange(z, p, 22, learnedLv, targetType, targetId)) return;
            if (p.mp < Math.max(10L, p.maxMp / 10L)) {
                PacketWriter.sendToast(p.conn, "Không đủ KI để sử dụng!");
                return;
            }
        }
        // Pre-validate attack range for single-target offensive skills BEFORE consuming KI or starting cooldown (exact NRO SkillService)!
        if (WorldConfig.isPlayerMeleeSkill(skillId) || skillId == 2 || skillId == 4 || skillId == 5 || skillId == 8 || skillId == 10
            || skillId == 11 || skillId == 13 || skillId == 14 || skillId == 15 || skillId == 23 || skillId == 25 || skillId == 26
            || skillId == 33 || skillId == 34 || skillId == 35
            || skillId == 41 || skillId == 42 || skillId == 44 || skillId == 45 || skillId == 47) {
            if (!hasValidCombatTargetInRange(z, p, skillId, learnedLv, targetType, targetId)) {
                return;
            }
        }
        if (skillId == 47 && NroSkillPvpHelper.rejectTroiOnChargingTarget(z, p, learnedLv, targetType, targetId, now)) {
            return;
        }
        // Authentic NRO Stamina (Thể lực) check & gradual consumption on combat skills!
        boolean consumesStamina = (WorldConfig.isPlayerMeleeSkill(skillId) || skillId == 2 || skillId == 4 || skillId == 5 || skillId == 6 || skillId == 40
            || skillId == 8 || skillId == 9 || skillId == 10 || skillId == 11 || skillId == 12 || skillId == 13
            || skillId == 14 || skillId == 15 || skillId == 19 || skillId == 20 || skillId == 22 || skillId == 23 || skillId == 25
            || skillId == 33 || skillId == 34 || skillId == 35
            || skillId == 41 || skillId == 42 || skillId == 44 || skillId == 45 || skillId == 47);
        boolean hasStaminaCharm = FeatureFlags.ENABLE_CHARM_SHOP
            && CharmShopManager.hasCharm(p, CharmShopManager.CHARM_STAMINA, now);
        if (consumesStamina && !hasStaminaCharm) {
            if (p.stamina <= 0) {
                PacketWriter.sendToast(p.conn, "Thể lực đã cạn! Hãy dùng Đậu thần, Thức ăn hoặc gặp Trưởng lão để hồi phục.");
                return;
            }
        }
        if (skillId == 18) {
            int healLv = Math.max(1, Math.min(7, learnedLv));
            float healRadius = 200f + healLv * 100f;
            boolean anyNeed = (p.hp < p.maxHp || p.mp < p.maxMp);
            if (!anyNeed && targetType == 1 && targetId > 0) {
                for (PlayerAccount other : z.players) {
                    if (other.playerId == targetId && !NroSkillPvpHelper.isHostilePk(p, other, now)
                            && !(FeatureFlags.ENABLE_PVP_DUEL && PlayerPvpDuelManager.isInActiveDuel(other.playerId))
                            && (other.hp <= 0L || other.hp < other.maxHp || other.mp < other.maxMp)) {
                        anyNeed = true;
                        break;
                    }
                }
            }
            if (!anyNeed) {
                for (PlayerAccount other : z.players) {
                    if (other.playerId != p.playerId && !NroSkillPvpHelper.isHostilePk(p, other, now)
                            && !(FeatureFlags.ENABLE_PVP_DUEL && PlayerPvpDuelManager.isInActiveDuel(other.playerId))
                            && Math.hypot(other.x - p.x, other.y - p.y) <= healRadius
                            && (other.hp <= 0L || other.hp < other.maxHp || other.mp < other.maxMp)) {
                        anyNeed = true;
                        break;
                    }
                }
            }
            if (!anyNeed) {
                PacketWriter.sendToast(p.conn, "Mục tiêu đã đầy 100% HP và KI!");
                return;
            }
        }

        // Exact MP cost matching setup102 aiu.b(aiv) (manaType 1=flat, 2=%MaxMP, 3=all current MP, 4=0 upfront / MP per sec)
        long mpCost = 0L;
        if (lvDef != null && skillId != 21 && skillId != 37 && skillId != 22) {
            if (lvDef.manaType == 1) mpCost = lvDef.manaCost;
            else if (lvDef.manaType == 2) mpCost = (p.maxMp * lvDef.manaCost) / 100L;
            else if (lvDef.manaType == 3) {
                if (p.mp <= 0L) {
                    PacketWriter.sendToast(p.conn, "Không đủ KI để sử dụng!");
                    return;
                }
                mpCost = p.mp;
            }
        }
        if (p.mp < mpCost) {
            PacketWriter.sendToast(p.conn, "Không đủ KI để sử dụng!");
            return;
        }
        SurvivalPkGuardHelper.clearReviveImmunity(p);
        // Chuẩn NRO: đang giữ #47 Trói mà thi triển BẤT KỲ kỹ năng nào khác đều cắt dây Trói ngay!
        if (p.holdingTroiUntilMs > 0L) {
            releaseCasterTroi(p);
        }
        if (consumesStamina && !hasStaminaCharm) {
            p.staminaHitCounter++;
            if (p.staminaHitCounter >= 5) {
                p.staminaHitCounter = 0;
                p.stamina = Math.max(0, p.stamina - 1);
                PacketWriter.send(p.conn, 52, out -> {
                    out.writeByte(11);
                    out.writeInt(p.stamina);
                    out.writeInt(p.maxStamina);
                });
            }
        }
        // In NRO, Skills #9 (QCKK 4s), #12 (Tự phát nổ 2s), and #22 (Makankosappo 3s) consume KI & start CD when charge completes!
        if (skillId != 9 && skillId != 12 && skillId != 22) {
            if (mpCost > 0) {
                p.mp = Math.max(0L, p.mp - mpCost);
                PacketWriter.sendHpMpUpdate(p.conn, p);
            }
            p.lastSkillUseMs.put(skillId, now);
            PacketWriter.send(p.conn, 28, out -> {
                out.writeByte(0);
                out.writeByte(skillId);
                out.writeInt(cdOffsetMs);
            });
        }

        int dmgPct = (lvDef != null && lvDef.damagePercent > 0) ? lvDef.damagePercent : 100;
        int clampedLv = Math.max(1, Math.min(7, learnedLv));

        if (BasicAttackBeamSkills.tryExecute(z, p, skillId, learnedLv, clampedLv, lvDef, dmgPct, mpCost, targetType, targetId, now)) return;
        if (EarthSkillExecutor.tryExecute(z, p, skillId, learnedLv, clampedLv, lvDef, dmgPct, mpCost, targetType, targetId, now)) return;
        if (NamekSkillExecutor.tryExecute(z, p, skillId, learnedLv, clampedLv, lvDef, dmgPct, mpCost, targetType, targetId, now)) return;
        if (XaydaSkillExecutor.tryExecute(z, p, skillId, learnedLv, clampedLv, lvDef, dmgPct, mpCost, targetType, targetId, now)) return;
        LegacyAuxSkillExecutor.tryExecute(z, p, skillId, learnedLv, clampedLv, lvDef, dmgPct, mpCost, targetType, targetId, now);
    }

    static int computeCooldownOffsetMs(PlayerAccount p, int skillId, int learnedLv) {
        int baseCdMs = DataMain.getEffectiveCooldownMs(skillId, learnedLv);
        return Math.max(0, baseCdMs - (int) ItemOptionDiversityHelper.applySkillCooldownReduction(p, baseCdMs));
    }
}
