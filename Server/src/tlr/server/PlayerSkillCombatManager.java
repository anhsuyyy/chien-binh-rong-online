package tlr.server;

import com.esotericsoftware.kryonet.Connection;

import java.io.IOException;
import java.util.*;
import java.util.concurrent.*;

import static tlr.server.GameWorld.*;

/**
 * Quản lý Cộng điểm 5 Chỉ Số (HP, KI, SĐ, Giáp, CM), Học Kỹ Năng, Chiến Đấu 28 Kỹ Năng Nhân Vật & EXP.
 */
public final class PlayerSkillCombatManager {
    private PlayerSkillCombatManager() {}

    public static void handleLearnOrUpgradeSkill(PlayerAccount p, int skillId) {
        if (BossAiManager.isBossExclusiveSkill(skillId)) {
            PacketWriter.sendToast(p.conn, "Kỹ năng này thuộc bộ chiêu thức độc quyền của Boss!");
            return;
        }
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
                PacketWriter.sendToast(p.conn, "Yêu cầu nhân vật đạt Cấp " + targetDef.reqPlayerLevel + "!");
                return;
            }
            int reqBooks = Math.max(0, targetDef.extraParam);
            if (reqBooks > 0) {
                int haveBooks = p.countItemInBag(207);
                if (haveBooks < reqBooks) {
                    PacketWriter.sendToast(p.conn, "Cần " + reqBooks + " Sách kỹ năng (Hiện có " + haveBooks + ")!");
                    return;
                }
                p.consumeItemFromBag(207, reqBooks);
                PacketWriter.sendBagItems(p.conn, p);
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
            PacketWriter.sendToast(p.conn, "Bạn đã phân bổ hết điểm tự do! Hãy lên thêm cấp độ (+10 điểm/cấp) hoặc dùng Vé tẩy điểm (#235).");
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

        if (p.mainQuestId == 3 && p.mainQuestStep == 4) {
            p.mainQuestStep = 6;
            p.mainQuestProgress = 1;
            PacketWriter.sendMainQuest(p.conn, p);
        }
        p.save();
    }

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

        long now = System.currentTimeMillis();
        if (now < p.skillLockUntilMs || p.isCrowdControlled(now)) {
            return;
        }
        int cdMs = DataMain.getEffectiveCooldownMs(skillId, learnedLv);
        if (cdMs <= 0 && (WorldConfig.isPlayerMeleeSkill(skillId) || skillId == 40 || skillId == 44)) {
            cdMs = (skillId == 38 || skillId == 44) ? 400 : 500;
        }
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
        // Authentic NRO Stamina (Thể lực) check & gradual consumption on combat skills!
        boolean consumesStamina = (WorldConfig.isPlayerMeleeSkill(skillId) || skillId == 2 || skillId == 4 || skillId == 5 || skillId == 6 || skillId == 40
            || skillId == 8 || skillId == 9 || skillId == 10 || skillId == 11 || skillId == 12 || skillId == 13
            || skillId == 14 || skillId == 15 || skillId == 19 || skillId == 20 || skillId == 22 || skillId == 23 || skillId == 25
            || skillId == 33 || skillId == 34 || skillId == 35
            || skillId == 41 || skillId == 42 || skillId == 44 || skillId == 45 || skillId == 47);
        if (consumesStamina) {
            if (p.stamina <= 0) {
                PacketWriter.sendToast(p.conn, "Thể lực đã cạn! Hãy dùng Đậu thần, Thức ăn hoặc gặp Trưởng lão để hồi phục.");
                return;
            }
        }
        if (skillId == 18) {
            PlayerAccount checkHeal = p;
            if (targetType == 1 && targetId > 0) {
                for (PlayerAccount other : z.players) if (other.playerId == targetId) checkHeal = other;
            }
            if (checkHeal.hp >= checkHeal.maxHp && checkHeal.mp >= checkHeal.maxMp) {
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
        // Target-selection / offensive skills break Trói (#47), while non-target self-buffs
        // (#37 Tái tạo năng lượng, #46 Huýt sáo, #16 Khiên NL, #7 Hóa khỉ, #43 Đẻ trứng, #28..32 Biến hình)
        // co-exist simultaneously WITHOUT breaking Trói!
        boolean keepsTroiActive = (skillId == 21 || skillId == 37 || skillId == 17 || skillId == 46
            || skillId == 16 || skillId == 7 || skillId == 43 || skillId == 24
            || (skillId >= 28 && skillId <= 32));
        if (p.holdingTroiUntilMs > 0L && !keepsTroiActive) {
            releaseCasterTroi(p);
        }
        if (consumesStamina) {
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
        // In NRO, Skills #9 (QCKK), #12 (Tự phát nổ), and #22 (Makankosappo) consume KI & start CD when the 2.0s charge completes!
        if (skillId != 9 && skillId != 12 && skillId != 22) {
            if (mpCost > 0) {
                p.mp = Math.max(0L, p.mp - mpCost);
                PacketWriter.sendHpMpUpdate(p.conn, p);
            }
            p.lastSkillUseMs.put(skillId, now);
            PacketWriter.send(p.conn, 28, out -> {
                out.writeByte(0);
                out.writeByte(skillId);
                out.writeInt(0);
            });
        }

        int dmgPct = (lvDef != null && lvDef.damagePercent > 0) ? lvDef.damagePercent : 100;
        int clampedLv = Math.max(1, Math.min(7, learnedLv));

        switch (skillId) {
            case 1: case 38: case 39: case 2: case 8: case 10: case 11: case 14: {
                float splashRadius = 0f;
                int effPct = dmgPct;
                int impactDropDelayMs = 0;
                if (WorldConfig.isPlayerMeleeSkill(skillId)) {
                    // Reads live Studio-configured damagePercent from version_skill (NRO defaults: Dragon 100->160%, Demon 95->155%, Galick 110->170%)!
                    if (lvDef != null && lvDef.damagePercent > 0) {
                        effPct = lvDef.damagePercent;
                    } else if (skillId == 38) {
                        effPct = 85 + clampedLv * 10;
                    } else if (skillId == 39) {
                        effPct = 100 + clampedLv * 10;
                    } else {
                        effPct = 90 + clampedLv * 10;
                    }
                    splashRadius = 0f; // Authentic NRO: Biến khỉ đấm đơn mục tiêu, không lan sang mục tiêu cạnh bên!
                    impactDropDelayMs = 180;
                } else if (skillId == 2) {
                    // Kamejoko: reads live Studio-configured damagePercent from version_skill!
                    effPct = dmgPct;
                    impactDropDelayMs = 450 + clampedLv * 65;
                } else if (skillId == 8) {
                    // Antomic: reads live Studio-configured damagePercent from version_skill!
                    splashRadius = 0f;
                    impactDropDelayMs = p.isMonkey ? 920 : (400 + clampedLv * 65);
                } else if (skillId == 14) {
                    // Masenko: reads live Studio-configured damagePercent from version_skill!
                    effPct = dmgPct;
                    impactDropDelayMs = 340 + clampedLv * 30;
                } else if (skillId == 10) {
                    splashRadius = 300f;
                    effPct = Math.max(100, dmgPct);
                    impactDropDelayMs = 350;
                } else {
                    splashRadius = 240f;
                    impactDropDelayMs = 350;
                }
                executeStandardAttack(z, p, skillId, targetType, targetId, effPct, splashRadius, impactDropDelayMs);
                break;
            }
            case 33: case 34: case 35: {
                // V2 Energy Waves (#33 Kamejoko V2, #34 Masenko V2, #35 Antomic V2):
                // Reads live damage %, MP, cooldown, and range directly from Studio-editable version_skill!
                int v2Pct = dmgPct;
                int v2ImpactDelayMs;
                if (skillId == 33) {
                    int[] prepMs = {120, 160, 260, 280, 440, 380, 450};
                    v2ImpactDelayMs = prepMs[clampedLv - 1] + 240;
                } else if (skillId == 34) {
                    int[] prepMs = {110, 260, 260, 280, 280, 280, 240};
                    v2ImpactDelayMs = prepMs[clampedLv - 1] + 220;
                } else {
                    int[] prepMs = {160, 190, 240, 220, 220, 300, 420};
                    v2ImpactDelayMs = prepMs[clampedLv - 1] + 240;
                }
                executeV2WaveAttack(z, p, skillId, clampedLv, targetType, targetId, v2Pct, v2ImpactDelayMs);
                break;
            }
            case 17: {
                // Xayda (#17 Huýt sáo): TLR power-up pose + NRO eff_39 musical notes (cmd=80 sub=1) + AoE +MaxHP% & Crit buff!
                final int durMs = 30_000;
                final int vfxMs = 5_500;
                final int hpBonusPct = 25 + learnedLv * 4;
                z.broadcast(18, out -> {
                    out.writeInt(p.playerId);
                    out.writeByte(6);
                    out.writeByte(0);
                    out.writeInt(650);
                });
                for (PlayerAccount ally : z.players) {
                    if (ally.hp <= 0 || Math.hypot(ally.x - p.x, ally.y - p.y) > 550.0) continue;
                    long oldMax = ally.maxHp;
                    ally.huytSaoUntilMs = now + durMs;
                    ally.huytSaoHpBonusPct = Math.max(ally.huytSaoHpBonusPct, hpBonusPct);
                    ally.recalcStats(false);
                    long gainedHp = Math.max(0L, ally.maxHp - oldMax);
                    ally.hp = Math.min(ally.maxHp, ally.hp + gainedHp);
                    final int allyId = ally.playerId;
                    z.broadcast(80, out -> {
                        out.writeByte(1);
                        out.writeInt(allyId);
                        out.writeInt(vfxMs);
                    });
                    PacketWriter.sendHpMpUpdate(ally.conn, ally);
                    PacketWriter.sendHudBuffTimers(ally);
                }
                break;
            }
            case 13: {
                // Atomic Blast — ys component fires 2 consecutive Atomic Blasts!
                int blastPct = Math.max(400, dmgPct * 3);
                executeStandardAttack(z, p, 13, targetType, targetId, blastPct, 280f, 320);
                schedule(() -> executeStandardAttack(z, p, 13, targetType, targetId, blastPct, 280f, 320), 350);
                break;
            }
            case 15: {
                // Namếc Skill 9 (#15 Ma phong ba): TLR demon_wave seal pose + NRO Bình Ma Phong Ba (variantId=10) + True HP% DoT!
                BossAiManager.BossRuntime bossTarget = resolveTargetBoss(z, p, targetType, targetId);
                if (bossTarget != null && (targetType == 1 || resolveTargetMob(z, p, targetType, targetId) == null)) {
                    final int sealMs = 4500;
                    final long trueDot = Math.max(500L, (p.maxHp * (8L + learnedLv * 2L)) / 100L);
                    z.broadcast(18, out -> { out.writeInt(p.playerId); out.writeByte(19); out.writeByte(0); });
                    schedule(() -> {
                        long tNow = System.currentTimeMillis();
                        if (!BossAiManager.isBossAttackableInZone(bossTarget, z)) return;
                        bossTarget.mafubaUntilMs = tNow + sealMs;
                        bossTarget.mafubaCasterId = p.playerId;
                        bossTarget.mafubaTrueDmgPerSec = trueDot;
                        bossTarget.nextMafubaTickMs = tNow + 1000L;
                        z.broadcast(18, out -> {
                            out.writeInt(p.playerId);
                            out.writeByte(19);
                            out.writeByte(1);
                            out.writeByte(0);
                            out.writeByte(0);
                        });
                        z.broadcast(80, out -> {
                            out.writeByte(6);
                            out.writeByte(0);
                            out.writeInt(bossTarget.actor.playerId);
                            out.writeInt(sealMs);
                        });
                    }, 420);
                    break;
                }
                LiveMob m = resolveTargetMob(z, p, targetType, targetId);
                if (m == null) break;
                final int sealMs = 5000;
                final long trueDot = Math.max(50L, (p.maxHp * (12L + learnedLv * 2L)) / 100L);
                z.broadcast(18, out -> { out.writeInt(p.playerId); out.writeByte(19); out.writeByte(0); });
                schedule(() -> {
                    if (m.hp <= 0) return;
                    m.mafubaUntilMs = System.currentTimeMillis() + sealMs;
                    m.mafubaCasterId = p.playerId;
                    m.mafubaTrueDmgPerSec = trueDot;
                    m.aggroPlayerId = p.playerId;
                    m.aggroUntilMs = System.currentTimeMillis() + 20_000L;
                    z.broadcast(18, out -> {
                        out.writeInt(p.playerId);
                        out.writeByte(19);
                        out.writeByte(1);
                        out.writeByte(0);
                        out.writeByte(0);
                    });
                    z.broadcast(92, out -> {
                        out.writeByte(2);
                        out.writeInt(m.mobId);
                        out.writeByte((byte) 10); // Phong Ấn Mafuba (Bình Ma Phong Ba 11183.png)!
                        out.writeByte(m.level);
                        out.writeLong(m.hp);
                        out.writeLong(m.maxHp);
                    });
                }, 420);
                break;
            }
            case 3: {
                // NRO Thái Dương Hạ San (Studio-editable stun duration & radius!)
                int blindMs = DataMain.getSkillExtraDurationMs(3, clampedLv, (clampedLv + 2) * 1000);
                float defaultBlindRad = (lvDef != null && lvDef.rangeX > 0f) ? lvDef.rangeX : (260f + clampedLv * 62f);
                float blindRadius = DataMain.getSkillExtraRadiusPx(3, clampedLv, defaultBlindRad);
                List<LiveMob> hitMobs = findMobsNear(z, p.x, p.y, blindRadius);
                List<BossAiManager.BossRuntime> rawBosses = BossAiManager.findAttackableBossesNear(z, p.x, p.y, blindRadius);
                List<BossAiManager.BossRuntime> hitBosses = new ArrayList<>();
                for (BossAiManager.BossRuntime br : rawBosses) {
                    if (br.spec.immuneCc) {
                        BossAiManager.notifyCcImmuneBoss(z, br);
                    } else {
                        br.actor.blindUntilMs = now + blindMs;
                        hitBosses.add(br);
                    }
                }
                for (LiveMob m : hitMobs) m.blindUntilMs = now + blindMs;
                z.broadcast(18, out -> {
                    out.writeInt(p.playerId);
                    out.writeByte(3);
                    out.writeByte(hitBosses.size());
                    for (BossAiManager.BossRuntime br : hitBosses) {
                        out.writeInt(br.actor.playerId);
                        out.writeInt(blindMs);
                    }
                    out.writeByte(hitMobs.size());
                    for (LiveMob m : hitMobs) {
                        out.writeInt(m.mobId);
                        out.writeInt(blindMs);
                    }
                });
                for (BossAiManager.BossRuntime br : hitBosses) {
                    final int bid = br.actor.playerId;
                    z.broadcast(80, out -> {
                        out.writeByte(0);
                        out.writeByte(0);
                        out.writeInt(bid);
                        out.writeInt(blindMs);
                    });
                }
                for (LiveMob m : hitMobs) {
                    z.broadcast(80, out -> {
                        out.writeByte(0);
                        out.writeByte(1);
                        out.writeInt(m.mobId);
                        out.writeInt(blindMs);
                    });
                }
                break;
            }
            case 4: {
                // Xayda (#4 Trói): TLR god_bind pose + NRO eff_32 glowing Spider-Web VFX (Studio-editable bind duration!)
                int bindMs = DataMain.getSkillExtraDurationMs(4, clampedLv, 5000 + learnedLv * 500);
                BossAiManager.BossRuntime bossTarget = resolveTargetBoss(z, p, targetType, targetId);
                if (bossTarget != null && (targetType == 1 || resolveTargetMob(z, p, targetType, targetId) == null)) {
                    bossTarget.actor.bindUntilMs = now + bindMs;
                    z.broadcast(18, out -> {
                        out.writeInt(p.playerId);
                        out.writeByte(4);
                        out.writeByte(0);
                        out.writeInt(bossTarget.actor.playerId);
                        out.writeInt(bindMs);
                    });
                    z.broadcast(80, out -> {
                        out.writeByte(6);
                        out.writeByte(0);
                        out.writeInt(bossTarget.actor.playerId);
                        out.writeInt(bindMs);
                    });
                    break;
                }
                LiveMob m = resolveTargetMob(z, p, targetType, targetId);
                if (m == null) break;
                m.bindUntilMs = now + bindMs;
                z.broadcast(18, out -> {
                    out.writeInt(p.playerId);
                    out.writeByte(4);
                    out.writeByte(1);
                    out.writeInt(m.mobId);
                    out.writeInt(bindMs);
                });
                z.broadcast(80, out -> {
                    out.writeByte(6);
                    out.writeByte(1);
                    out.writeInt(m.mobId);
                    out.writeInt(bindMs);
                });
                break;
            }
            case 5: {
                int prepMs = 600;
                BossAiManager.BossRuntime bossTarget = resolveTargetBoss(z, p, targetType, targetId);
                if (bossTarget != null && (targetType == 1 || resolveTargetMob(z, p, targetType, targetId) == null)) {
                    final int bId = bossTarget.actor.playerId;
                    z.broadcast(18, out -> {
                        out.writeInt(p.playerId);
                        out.writeByte(5);
                        out.writeByte(0);
                        out.writeByte(1);
                        out.writeInt(bId);
                        out.writeInt(prepMs);
                    });
                    schedule(() -> {
                        long tNow = System.currentTimeMillis();
                        long raw = computeRawPlayerSkillDamage(p, Math.max(300, dmgPct), true);
                        long dealt = BossAiManager.applyPlayerHitToBoss(z, p, bossTarget, raw, true, 180, tNow);
                        z.broadcast(18, out -> {
                            out.writeInt(p.playerId);
                            out.writeByte(5);
                            out.writeByte(1);
                            out.writeByte(1);
                            out.writeInt(bId);
                            out.writeLong(dealt);
                        });
                        schedule(() -> z.broadcast(18, out -> {
                            out.writeInt(p.playerId);
                            out.writeByte(5);
                            out.writeByte(2);
                        }), 450);
                    }, prepMs);
                    break;
                }
                LiveMob m = resolveTargetMob(z, p, targetType, targetId);
                if (m == null) break;
                z.broadcast(18, out -> {
                    out.writeInt(p.playerId);
                    out.writeByte(5);
                    out.writeByte(0);
                    out.writeByte(0);
                    out.writeInt(m.mobId);
                    out.writeInt(prepMs);
                });
                schedule(() -> {
                    long dmg = applyMobDamage(z, p, m, Math.max(300, dmgPct), true);
                    z.broadcast(18, out -> {
                        out.writeInt(p.playerId);
                        out.writeByte(5);
                        out.writeByte(1);
                        out.writeByte(0);
                        out.writeInt(m.mobId);
                        out.writeLong(dmg);
                    });
                    schedule(() -> z.broadcast(18, out -> {
                        out.writeInt(p.playerId);
                        out.writeByte(5);
                        out.writeByte(2);
                    }), 450);
                }, prepMs);
                break;
            }
            case 6:
            case 40: {
                // NRO Kaioken (#40 cloned 7-level Earth skill: 160%->220%, CD 0.5s, burns 10% HP & 10% MP):
                final int kaioPct = (lvDef != null && lvDef.damagePercent > 0) ? lvDef.damagePercent : (150 + clampedLv * 10);
                final int finishDelayMs = 240;
                final byte wireSid = (byte) (skillId == 40 ? 40 : 1);
                BossAiManager.BossRuntime bossTarget = resolveTargetBossInRange(z, p, skillId, clampedLv, targetType, targetId);
                PlayerAccount pvpTarget = (bossTarget == null && targetType == 1)
                    ? resolveTargetPvpPlayerInRange(z, p, skillId, clampedLv, targetType, targetId, now) : null;
                if ((bossTarget != null || pvpTarget != null) && (targetType == 1 || resolveTargetMob(z, p, targetType, targetId) == null)) {
                    long hpBurn = Math.max(1L, p.maxHp / 10L);
                    p.hp = Math.max(1L, p.hp - hpBurn);
                    PacketWriter.sendHpMpUpdate(p.conn, p);
                    boolean isCrit = ThreadLocalRandom.current().nextInt(1000) < p.crit;
                    long raw = computeRawPlayerSkillDamage(p, kaioPct, isCrit);
                    final int bId = bossTarget != null ? bossTarget.actor.playerId : pvpTarget.playerId;
                    long mainDmg = bossTarget != null
                        ? BossAiManager.applyPlayerHitToBoss(z, p, bossTarget, raw, false, finishDelayMs, now)
                        : applyActorHitToPlayer(z, p.playerId, p.name, pvpTarget, raw, isCrit, finishDelayMs, now, true);
                    List<long[]> bossHits = new ArrayList<>();
                    bossHits.add(new long[]{bId, mainDmg, isCrit ? 1L : 0L});
                    if (p.mobMeUntilMs > now && p.mobMeLevel > 0) {
                        int mobMePct = 45 + Math.min(7, p.mobMeLevel) * 5;
                        long mRaw = computeRawPlayerSkillDamage(p, mobMePct, false);
                        long mobMeDmg = 0L;
                        if (bossTarget != null && BossAiManager.isBossAttackableInZone(bossTarget, z)) {
                            mobMeDmg = BossAiManager.applyPlayerHitToBoss(z, p, bossTarget, mRaw, false, finishDelayMs, now);
                        } else if (pvpTarget != null && pvpTarget.hp > 0L) {
                            mobMeDmg = applyActorHitToPlayer(z, p.playerId, p.name, pvpTarget, mRaw, false, finishDelayMs, now, true);
                        }
                        if (mobMeDmg > 0L) bossHits.add(new long[]{bId, mobMeDmg, 0L});
                    }
                    if (skillId == 40) {
                        z.broadcast(18, out -> {
                            out.writeInt(p.playerId);
                            out.writeByte(40);
                            out.writeByte(clampedLv);
                            out.writeByte(1);
                            out.writeInt(bId);
                            out.writeByte(0);
                            out.writeByte(bossHits.size());
                            for (long[] r : bossHits) {
                                out.writeInt((int) r[0]);
                                out.writeLong(r[1]);
                                out.writeByte((byte) r[2]);
                            }
                        });
                    } else {
                        z.broadcast(18, out -> {
                            out.writeInt(p.playerId);
                            out.writeByte(wireSid);
                            out.writeByte(1);
                            out.writeInt(bId);
                            out.writeByte(0);
                            out.writeByte(bossHits.size());
                            for (long[] r : bossHits) {
                                out.writeInt((int) r[0]);
                                out.writeLong(r[1]);
                                out.writeByte((byte) r[2]);
                            }
                        });
                        z.broadcast(18, out -> {
                            out.writeInt(p.playerId);
                            out.writeByte(6);
                            out.writeByte(0);
                            out.writeInt(700 + clampedLv);
                        });
                    }
                    if (p.mobMeUntilMs > now && p.mobMeLevel > 0) {
                        broadcastMobMeVisualShot(z, p.playerId, (byte) 1, bId);
                    }
                    break;
                }
                LiveMob kaioTarget = resolveTargetMobInRange(z, p, skillId, clampedLv, targetType, targetId, false);
                if (kaioTarget == null) kaioTarget = resolveTargetMob(z, p, targetType, targetId);
                if (kaioTarget == null) break;
                long hpBurn = Math.max(1L, p.maxHp / 10L);
                p.hp = Math.max(1L, p.hp - hpBurn);
                PacketWriter.sendHpMpUpdate(p.conn, p);
                boolean isCrit = ThreadLocalRandom.current().nextInt(100) < p.crit;
                long mainDmg = applyMobDamage(z, p, kaioTarget, kaioPct, isCrit, finishDelayMs);
                List<long[]> kaioHits = new ArrayList<>();
                kaioHits.add(new long[]{kaioTarget.mobId, mainDmg, isCrit ? 1L : 0L});
                if (p.mobMeUntilMs > now && p.mobMeLevel > 0 && kaioTarget.hp > 0) {
                    int mobMePct = 45 + Math.min(7, p.mobMeLevel) * 5;
                    long mobMeDmg = applyMobDamage(z, p, kaioTarget, mobMePct, false, finishDelayMs);
                    if (mobMeDmg > 0) {
                        kaioHits.add(new long[]{kaioTarget.mobId, mobMeDmg, 0L});
                    }
                }
                final int mId = kaioTarget.mobId;
                final byte mLv = p.mobMeLevel;
                if (skillId == 40) {
                    z.broadcast(18, out -> {
                        out.writeInt(p.playerId);
                        out.writeByte(40);
                        out.writeByte(clampedLv);
                        out.writeByte(0);
                        out.writeInt(mId);
                        out.writeByte(kaioHits.size());
                        for (long[] r : kaioHits) {
                            out.writeInt((int) r[0]);
                            out.writeLong(r[1]);
                            out.writeByte((byte) r[2]);
                        }
                        out.writeByte(0);
                    });
                } else {
                    z.broadcast(18, out -> {
                        out.writeInt(p.playerId);
                        out.writeByte(1);
                        out.writeByte(0);
                        out.writeInt(mId);
                        out.writeByte(kaioHits.size());
                        for (long[] r : kaioHits) {
                            out.writeInt((int) r[0]);
                            out.writeLong(r[1]);
                            out.writeByte((byte) r[2]);
                        }
                        out.writeByte(0);
                    });
                    z.broadcast(18, out -> {
                        out.writeInt(p.playerId);
                        out.writeByte(6);
                        out.writeByte(0);
                        out.writeInt(700 + clampedLv);
                    });
                }
                if (p.mobMeUntilMs > now && mLv > 0) {
                    broadcastMobMeVisualShot(z, p.playerId, (byte) 0, mId);
                }
                break;
            }
            case 7: {
                final int mkLv = Math.max(1, Math.min(7, learnedLv));
                final long monkeyDurMs = DataMain.getSkillExtraDurationMs(7, mkLv, (mkLv + 5) * 10_000);
                final int monkeyHpPct = DataMain.getSkillExtraEffectPct(7, mkLv, (mkLv + 3) * 10);
                // Authentic NRO stacking: DO NOT reset p.ssjLevel! Hóa Khỉ (#7) stacks with Biến Hình (#28..32)!
                p.skillLockUntilMs = now + 2000L; // NRO EffectSkillService.setIsMonkey: exact 2000ms (2.0s) transform!
                z.broadcast(18, out -> { out.writeInt(p.playerId); out.writeByte(7); out.writeByte(0); });
                schedule(() -> {
                    synchronized (p) {
                        p.skillLockUntilMs = 0L;
                        if (p.hp <= 0) return;
                        long oldMaxHp = p.maxHp;
                        p.isMonkey = true;
                        p.monkeySkillLevel = (byte) mkLv;
                        p.monkeyUntilMs = System.currentTimeMillis() + monkeyDurMs;
                        p.recalcStats(false);
                        long gainedHp = Math.max(0L, p.maxHp - oldMaxHp);
                        p.hp = Math.min(p.maxHp, p.hp + gainedHp);
                        // Send cmd=18 byte 7 byte 1 FIRST so Client sets pl.aa = true & clears xp.dk/xp.dl BEFORE model rebuild!
                        z.broadcast(18, out -> { out.writeInt(p.playerId); out.writeByte(7); out.writeByte(1); });
                        broadcastAppearance(z, p);
                        PacketWriter.sendFullMyPlayerRefresh(p.conn, p);
                        PacketWriter.sendHpMpUpdate(p.conn, p);
                        PacketWriter.sendHudBuffTimers(p);
                    }
                }, 2000);
                break;
            }
            case 9: {
                // NRO Quả cầu kênh khi (id=70..76): 450ms fly-up + 2000ms overhead Spirit Bomb -> hurl at EXACT primary target (Mob OR Character-Boss)!
                BossAiManager.BossRuntime bossPrimary = resolveTargetBoss(z, p, targetType, targetId);
                LiveMob mobPrimary = resolveTargetMob(z, p, targetType, targetId);
                final boolean useBossPrimary = (bossPrimary != null && (targetType == 1 || mobPrimary == null));
                if (!useBossPrimary && mobPrimary == null) break;

                final int qckkLv = clampedLv;
                final int chargeMs = 2450;
                final int flightImpactMs = 380;
                final float aoeRadius = DataMain.getSkillExtraRadiusPx(9, qckkLv, 350f + qckkLv * 30f);
                final int qckkPct = (lvDef != null && lvDef.damagePercent > 0) ? lvDef.damagePercent : (400 + qckkLv * 100);
                final long qckkMpCost = mpCost;
                final byte primType = (byte) (useBossPrimary ? 1 : 0);
                final int primId = useBossPrimary ? bossPrimary.actor.playerId : mobPrimary.mobId;

                p.skillLockUntilMs = now + chargeMs;
                z.broadcast(18, out -> {
                    out.writeInt(p.playerId);
                    out.writeByte(9);
                    out.writeByte(0);
                    out.writeInt(chargeMs);
                    out.writeByte(primType);
                    out.writeInt(primId);
                });
                schedule(() -> {
                    p.skillLockUntilMs = 0L;
                    if (p.hp <= 0 || getZone(p.mapId, p.zoneId) != z) {
                        z.broadcast(18, out -> { out.writeInt(p.playerId); out.writeByte(9); out.writeByte(3); });
                        return;
                    }
                    long nowThrow = System.currentTimeMillis();
                    p.mp = Math.max(0L, p.mp - qckkMpCost);
                    p.lastSkillUseMs.put(9, nowThrow);
                    PacketWriter.sendHpMpUpdate(p.conn, p);
                    PacketWriter.send(p.conn, 28, out -> {
                        out.writeByte(0);
                        out.writeByte(9);
                        out.writeInt(0);
                    });
                    float cx = useBossPrimary ? bossPrimary.actor.x : mobPrimary.x;
                    float cy = useBossPrimary ? bossPrimary.actor.y : mobPrimary.y;

                    List<LiveMob> hits = findMobsNear(z, cx, cy, aoeRadius);
                    if (!useBossPrimary && mobPrimary != null) {
                        hits.remove(mobPrimary);
                        if (mobPrimary.hp > 0) hits.add(0, mobPrimary);
                    }
                    // Authentic NRO Quả cầu kênh khi: strictly SĐ hành trang (equipAttack) * % + 10% surrounding normal mob MaxHP, NO buffs/debuffs/crit!
                    long surroundingMobHpBonus = 0L;
                    for (LiveMob hm : hits) {
                        if (!hm.isWorldBoss && hm.templateId != 95 && hm.hp > 0) {
                            surroundingMobHpBonus += hm.maxHp / 10L;
                        }
                    }
                    final long fixedQckkDmg = Math.max(50L, Math.round(p.equipAttack * (qckkPct / 100.0)) + surroundingMobHpBonus);

                    Map<Integer, Long> mobDmgs = new LinkedHashMap<>();
                    for (LiveMob hm : hits) {
                        mobDmgs.put(hm.mobId, applyFixedEquipMobDamage(z, p, hm, fixedQckkDmg, flightImpactMs));
                    }

                    List<BossAiManager.BossRuntime> bHits = BossAiManager.findAttackableBossesNear(z, cx, cy, aoeRadius);
                    if (useBossPrimary && BossAiManager.isBossAttackableInZone(bossPrimary, z)) {
                        bHits.remove(bossPrimary);
                        bHits.add(0, bossPrimary);
                    }
                    Map<Integer, Long> bossDmgs = new LinkedHashMap<>();
                    for (BossAiManager.BossRuntime br : bHits) {
                        bossDmgs.put(br.actor.playerId, BossAiManager.applyPlayerHitToBoss(z, p, br, fixedQckkDmg, true, flightImpactMs, nowThrow, 9, true));
                    }

                    z.broadcast(18, out -> {
                        out.writeInt(p.playerId);
                        out.writeByte(9);
                        out.writeByte(1);
                        out.writeFloat(1.35f + qckkLv * 0.08f);
                        out.writeByte(primType);
                        out.writeInt(primId);
                        out.writeByte(mobDmgs.size());
                        for (Map.Entry<Integer, Long> e : mobDmgs.entrySet()) {
                            out.writeInt(e.getKey());
                            out.writeLong(e.getValue());
                            out.writeByte(0);
                        }
                        out.writeByte(bossDmgs.size());
                        for (Map.Entry<Integer, Long> e : bossDmgs.entrySet()) {
                            out.writeInt(e.getKey());
                            out.writeLong(e.getValue());
                            out.writeByte(0);
                        }
                    });
                    schedule(() -> z.broadcast(18, out -> {
                        out.writeInt(p.playerId);
                        out.writeByte(9);
                        out.writeByte(3);
                    }), 600);
                }, chargeMs);
                break;
            }
            case 12: {
                // NRO Tự phát nổ (Bom Hi Sinh): strictly HP hành trang (equipMaxHp) * (100%->130%), NO buffs/debuffs/crit!
                final int boomLv = Math.max(1, Math.min(7, learnedLv));
                final int chargeMs = 2000 + boomLv;
                float defBoomRad = (lvDef != null && lvDef.rangeX > 0f) ? lvDef.rangeX : (400f + boomLv * 30f);
                final float boomRadius = DataMain.getSkillExtraRadiusPx(12, boomLv, defBoomRad);
                final int boomPct = (lvDef != null && lvDef.damagePercent > 0) ? lvDef.damagePercent : DataMain.getSkillExtraEffectPct(12, boomLv, 95 + boomLv * 5);
                final long rawBoomDmg = Math.max(100L, Math.round(p.equipMaxHp * (boomPct / 100.0)));
                final long bomMpCost = mpCost;
                p.skillLockUntilMs = now + 2000L;
                z.broadcast(18, out -> {
                    out.writeInt(p.playerId);
                    out.writeByte(12);
                    out.writeByte(0);
                    out.writeInt(chargeMs);
                });
                schedule(() -> {
                    p.skillLockUntilMs = 0L;
                    if (p.hp <= 0 || getZone(p.mapId, p.zoneId) != z) {
                        z.broadcast(18, out -> {
                            out.writeInt(p.playerId);
                            out.writeByte(12);
                            out.writeByte(1);
                            out.writeByte(0);
                            out.writeByte(0);
                        });
                        return;
                    }
                    long nowBoom = System.currentTimeMillis();
                    p.mp = Math.max(0L, p.mp - bomMpCost);
                    p.lastSkillUseMs.put(12, nowBoom);
                    PacketWriter.send(p.conn, 28, out -> {
                        out.writeByte(0);
                        out.writeByte(12);
                        out.writeInt(0);
                    });
                    List<LiveMob> hits = findMobsNear(z, p.x, p.y, boomRadius);
                    Map<Integer, Long> dmgs = new LinkedHashMap<>();
                    for (LiveMob hm : hits) {
                        if (hm.hp <= 0) continue;
                        dmgs.put(hm.mobId, applyFixedEquipMobDamage(z, p, hm, rawBoomDmg, 0));
                    }
                    // Also blast all attackable Character-Bosses in boomRadius (piercing NRO Boom, pure equipMaxHp, NO debuff mults)!
                    List<BossAiManager.BossRuntime> hitBosses = BossAiManager.findAttackableBossesNear(z, p.x, p.y, boomRadius);
                    for (BossAiManager.BossRuntime br : hitBosses) {
                        long bDealt = BossAiManager.applyPlayerHitToBoss(z, p, br, rawBoomDmg, true, 0, nowBoom, 12, true);
                        final int bId = br.actor.playerId;
                        final long newHp = br.actor.hp;
                        final long newMax = br.actor.maxHp;
                        if (bDealt > 0L) {
                            if (newHp <= 0L) {
                                // Trigger native xp.h death pose on Boss abh via 0-delay hit!
                                z.broadcast(18, out -> {
                                    out.writeInt(p.playerId);
                                    out.writeByte(19);
                                    out.writeByte(1);
                                    out.writeByte(0);
                                    out.writeByte(1);
                                    out.writeInt(bId);
                                    out.writeLong(bDealt);
                                    out.writeByte(0);
                                });
                            } else {
                                z.broadcast(52, out -> {
                                    out.writeByte(5);
                                    out.writeInt(bId);
                                    out.writeLong(newHp);
                                    out.writeLong(newMax);
                                });
                            }
                        }
                    }
                    final long selfSacrifice = Math.max(1L, p.hp + p.maxHp);
                    clearMonkeyAndMobMeOnDeath(z, p);
                    p.hp = 0L;
                    z.broadcast(18, out -> {
                        out.writeInt(p.playerId);
                        out.writeByte(12);
                        out.writeByte(1);
                        out.writeByte(dmgs.size());
                        for (Map.Entry<Integer, Long> e : dmgs.entrySet()) {
                            out.writeInt(e.getKey());
                            out.writeLong(e.getValue());
                            out.writeByte(0);
                        }
                        out.writeByte(1);
                        out.writeInt(p.playerId);
                        out.writeLong(selfSacrifice);
                        out.writeByte(0);
                    });
                    PacketWriter.sendHpMpUpdate(p.conn, p);
                    schedule(() -> {
                        if (p.hp <= 0 && p.conn != null && p.conn.isConnected()) {
                            PacketWriter.send(p.conn, 30, out -> {
                                out.writeByte(1);
                                out.writeUTF("Bạn đã kiệt sức! Chọn hồi sinh hoặc quay về!");
                            });
                        }
                    }, 350);
                }, chargeMs);
                break;
            }
            case 16: {
                int durMs = DataMain.getSkillExtraDurationMs(16, clampedLv, (clampedLv + 2) * 5_000);
                p.shieldUntilMs = now + durMs;
                z.broadcast(18, out -> {
                    out.writeInt(p.playerId);
                    out.writeByte(16);
                    out.writeByte(0);
                    out.writeInt(durMs);
                });
                PacketWriter.sendHudBuffTimers(p);
                break;
            }
            case 18: {
                // NRO Trị thương (Studio-editable % HP & KI heal, revives knocked-out teammate!)
                PlayerAccount targetPlayer = p;
                if (targetType == 1 && targetId > 0) {
                    for (PlayerAccount other : z.players) if (other.playerId == targetId) targetPlayer = other;
                }
                final PlayerAccount healed = targetPlayer;
                boolean wasDead = (healed.hp <= 0);
                long healPct = DataMain.getSkillExtraEffectPct(18, clampedLv, 45 + clampedLv * 5);
                if (wasDead) {
                    ensureHumanFormOnRevive(z, healed);
                    healed.hp = Math.max(1L, (healed.maxHp * healPct) / 100L);
                    healed.mp = Math.max(1L, (healed.maxMp * healPct) / 100L);
                    if (healed.conn != null) PacketWriter.send(healed.conn, 30, out -> out.writeByte(0));
                    z.broadcast(17, out -> { out.writeByte(1); out.writeInt(healed.playerId); });
                } else {
                    healed.hp = Math.min(healed.maxHp, healed.hp + (healed.maxHp * healPct) / 100L);
                    healed.mp = Math.min(healed.maxMp, healed.mp + (healed.maxMp * healPct) / 100L);
                }
                z.broadcast(18, out -> {
                    out.writeInt(p.playerId);
                    out.writeByte(18);
                    out.writeInt(healed.playerId);
                });
                PacketWriter.sendHpMpUpdate(healed.conn, healed);
                break;
            }
            case 19: {
                z.broadcast(18, out -> { out.writeInt(p.playerId); out.writeByte(19); out.writeByte(0); });
                schedule(() -> {
                    long tNow = System.currentTimeMillis();
                    int expPct = Math.max(400, dmgPct * 4);
                    List<LiveMob> hits = findMobsNear(z, p.x, p.y, 550f);
                    Map<Integer, Long> dmgs = new LinkedHashMap<>();
                    for (LiveMob hm : hits) dmgs.put(hm.mobId, applyMobDamage(z, p, hm, expPct, true));

                    List<BossAiManager.BossRuntime> bHits = BossAiManager.findAttackableBossesNear(z, p.x, p.y, 550f);
                    Map<Integer, Long> bossDmgs = new LinkedHashMap<>();
                    for (BossAiManager.BossRuntime br : bHits) {
                        long raw = computeRawPlayerSkillDamage(p, expPct, true);
                        bossDmgs.put(br.actor.playerId, BossAiManager.applyPlayerHitToBoss(z, p, br, raw, false, 0, tNow));
                    }

                    z.broadcast(18, out -> {
                        out.writeInt(p.playerId);
                        out.writeByte(19);
                        out.writeByte(1);
                        out.writeByte(dmgs.size());
                        for (Map.Entry<Integer, Long> e : dmgs.entrySet()) {
                            out.writeInt(e.getKey());
                            out.writeLong(e.getValue());
                            out.writeByte(1);
                        }
                        out.writeByte(bossDmgs.size());
                        for (Map.Entry<Integer, Long> e : bossDmgs.entrySet()) {
                            out.writeInt(e.getKey());
                            out.writeLong(e.getValue());
                            out.writeByte(1);
                        }
                    });
                }, 600);
                break;
            }
            case 20: {
                // Gohan Ultimate (#20 Giải Phóng Năng Lượng) — abm.java drains multi_ki_blast waves every 500ms!
                final int totalMs = 1800;
                z.broadcast(18, out -> { out.writeInt(p.playerId); out.writeByte(20); out.writeByte(0); out.writeInt(totalMs); });
                int wavePct = Math.max(250, dmgPct * 2);
                for (int w = 0; w < 3; w++) {
                    schedule(() -> {
                        long tNow = System.currentTimeMillis();
                        List<LiveMob> hits = findMobsNear(z, p.x, p.y, 650f);
                        List<BossAiManager.BossRuntime> bHits = BossAiManager.findAttackableBossesNear(z, p.x, p.y, 650f);
                        if (hits.isEmpty() && bHits.isEmpty()) return;
                        Map<Integer, Long> dmgs = new LinkedHashMap<>();
                        for (LiveMob hm : hits) {
                            boolean crit = ThreadLocalRandom.current().nextInt(1000) < p.crit;
                            dmgs.put(hm.mobId, applyMobDamage(z, p, hm, wavePct, crit));
                        }
                        List<long[]> bossRes = new ArrayList<>();
                        for (BossAiManager.BossRuntime br : bHits) {
                            boolean crit = ThreadLocalRandom.current().nextInt(1000) < p.crit;
                            long raw = computeRawPlayerSkillDamage(p, wavePct, crit);
                            long dealt = BossAiManager.applyPlayerHitToBoss(z, p, br, raw, false, 150, tNow);
                            bossRes.add(new long[]{br.actor.playerId, dealt, crit ? 1L : 0L});
                        }
                        z.broadcast(18, out -> {
                            out.writeInt(p.playerId);
                            out.writeByte(20);
                            out.writeByte(1);
                            out.writeByte(dmgs.size());
                            for (Map.Entry<Integer, Long> e : dmgs.entrySet()) {
                                out.writeInt(e.getKey());
                                out.writeLong(e.getValue());
                                out.writeByte(1);
                            }
                            out.writeByte(bossRes.size());
                            for (long[] r : bossRes) {
                                out.writeInt((int) r[0]);
                                out.writeLong(r[1]);
                                out.writeByte((byte) r[2]);
                            }
                        });
                    }, 250L + w * 500L);
                }
                schedule(() -> z.broadcast(18, out -> { out.writeInt(p.playerId); out.writeByte(20); out.writeByte(2); }), totalMs);
                break;
            }
            case 21:
            case 37: {
                // Authentic NRO Tái tạo năng lượng (#37): 10 ticks (10s), +(lv+3)% MaxHP & MaxKI per sec, cancelled on move!
                int recLv = Math.max(1, Math.min(7, learnedLv));
                int baseDurMs = DataMain.getSkillExtraDurationMs(37, recLv, 10_000);
                int durMs = ((baseDurMs + 400) / 10) * 10 + recLv; // Remainder encodes Lv.1..7 for Client HD VFX via cmd=18 byte 21!
                p.energyRecovSkillLevel = (byte) recLv;
                p.energyRecovTicks = 0;
                p.energyRecovStartX = p.x;
                p.energyRecovStartY = p.y;
                p.energyRecovUntilMs = now + baseDurMs;
                z.broadcast(18, out -> {
                    out.writeInt(p.playerId);
                    out.writeByte(21);
                    out.writeByte(0);
                    out.writeInt(durMs);
                });
                PacketWriter.sendHudBuffTimers(p);
                break;
            }
            case 22: {
                // NRO Makankosappo (id=77..83): 2.0s locked 2-finger forehead charge -> drains 100% current KI,
                // dealing strictly KI hành trang (equipMaxMp) * (200%->500%) * (drainedKi/maxMp) — NO buffs/debuffs/crit!
                BossAiManager.BossRuntime bossTarget = resolveTargetBoss(z, p, targetType, targetId);
                LiveMob mobTarget = resolveTargetMob(z, p, targetType, targetId);
                final boolean hitBoss = (bossTarget != null && (targetType == 1 || mobTarget == null));
                if (!hitBoss && mobTarget == null) break;
                final int makanLv = clampedLv;
                final int makanPct = (lvDef != null && lvDef.damagePercent > 0) ? lvDef.damagePercent : (150 + makanLv * 50);
                final byte primType = (byte) (hitBoss ? 1 : 0);
                final int primId = hitBoss ? bossTarget.actor.playerId : mobTarget.mobId;
                p.skillLockUntilMs = now + 2000L;
                z.broadcast(18, out -> {
                    out.writeInt(p.playerId);
                    out.writeByte(22);
                    out.writeByte(0);
                    out.writeByte(primType);
                    out.writeInt(primId);
                });
                schedule(() -> {
                    p.skillLockUntilMs = 0L;
                    if (p.hp <= 0 || getZone(p.mapId, p.zoneId) != z) {
                        z.broadcast(18, out -> { out.writeInt(p.playerId); out.writeByte(22); out.writeByte(2); });
                        return;
                    }
                    long nowLaser = System.currentTimeMillis();
                    long drainedKi = p.mp;
                    double kiRatio = Math.min(1.0, Math.max(0.05, (double) drainedKi / Math.max(1.0, (double) p.maxMp)));
                    p.mp = 0L;
                    p.lastSkillUseMs.put(22, nowLaser);
                    PacketWriter.sendHpMpUpdate(p.conn, p);
                    PacketWriter.send(p.conn, 28, out -> {
                        out.writeByte(0);
                        out.writeByte(22);
                        out.writeInt(0);
                    });
                    final long fixedMakanDmg = Math.max(50L, Math.round(p.equipMaxMp * (makanPct / 100.0) * kiRatio));
                    final long dmg;
                    if (hitBoss) {
                        dmg = BossAiManager.applyPlayerHitToBoss(z, p, bossTarget, fixedMakanDmg, true, 200, nowLaser, 22, true);
                    } else {
                        dmg = applyFixedEquipMobDamage(z, p, mobTarget, fixedMakanDmg, 200);
                    }
                    z.broadcast(18, out -> {
                        out.writeInt(p.playerId);
                        out.writeByte(22);
                        out.writeByte(1);
                        out.writeByte(primType);
                        out.writeInt(primId);
                        out.writeLong(dmg);
                    });
                    if (p.mobMeUntilMs > nowLaser && p.mobMeLevel > 0) {
                        broadcastMobMeVisualShot(z, p.playerId, primType, primId);
                    }
                    schedule(() -> z.broadcast(18, out -> { out.writeInt(p.playerId); out.writeByte(22); out.writeByte(2); }), 450);
                }, 2000);
                break;
            }
            case 23: {
                BossAiManager.BossRuntime bossTarget = resolveTargetBoss(z, p, targetType, targetId);
                if (bossTarget != null && (targetType == 1 || resolveTargetMob(z, p, targetType, targetId) == null)) {
                    final int bId = bossTarget.actor.playerId;
                    for (int hit = 0; hit < 5; hit++) {
                        final byte hitIdx = (byte) hit;
                        schedule(() -> {
                            long tNow = System.currentTimeMillis();
                            if (!BossAiManager.isBossAttackableInZone(bossTarget, z)) return;
                            boolean crit = ThreadLocalRandom.current().nextInt(1000) < p.crit;
                            long raw = computeRawPlayerSkillDamage(p, Math.max(110, dmgPct), crit);
                            long dmg = BossAiManager.applyPlayerHitToBoss(z, p, bossTarget, raw, false, 80, tNow);
                            z.broadcast(18, out -> {
                                out.writeInt(p.playerId);
                                out.writeByte(23);
                                out.writeByte(1);
                                out.writeInt(bId);
                                out.writeLong(dmg);
                                out.writeByte(crit ? 1 : 0);
                                out.writeByte(hitIdx);
                            });
                        }, hit * 130L);
                    }
                    break;
                }
                LiveMob m = resolveTargetMob(z, p, targetType, targetId);
                if (m == null) break;
                for (int hit = 0; hit < 5; hit++) {
                    final byte hitIdx = (byte) hit;
                    schedule(() -> {
                        if (m.hp <= 0) return;
                        boolean crit = ThreadLocalRandom.current().nextInt(1000) < p.crit;
                        long dmg = applyMobDamage(z, p, m, Math.max(110, dmgPct), crit);
                        z.broadcast(18, out -> {
                            out.writeInt(p.playerId);
                            out.writeByte(23);
                            out.writeByte(0);
                            out.writeInt(m.mobId);
                            out.writeLong(dmg);
                            out.writeByte(crit ? 1 : 0);
                            out.writeByte(hitIdx);
                        });
                    }, hit * 130L);
                }
                break;
            }
            case 24: {
                // NRO Đẻ trứng / Hoá Khổng Lồ (Studio-editable duration & % bonus attack)!
                final int eggLv = clampedLv;
                final long mobMeDurMs = DataMain.getSkillExtraDurationMs(24, eggLv, (150 + eggLv * 30) * 1000);
                final int mobMePct = DataMain.getSkillExtraEffectPct(24, eggLv, 45 + eggLv * 5);
                p.isHuge = false;
                p.hugeUntilMs = 0L;
                p.mobMeLevel = (byte) eggLv;
                p.mobMeUntilMs = now + mobMeDurMs;
                z.broadcast(18, out -> { out.writeInt(p.playerId); out.writeByte(24); out.writeByte(0); });
                PacketWriter.sendHudBuffTimers(p);
                break;
            }
            case 25: {
                // Namếc (#25 Biến Sôcôla): TLR eyes_laser beam pose + weakens target!
                final int socolaMs = (5 + learnedLv / 2) * 1000;
                final int bonusPct = 30 + learnedLv * 5;
                BossAiManager.BossRuntime bossTarget = resolveTargetBoss(z, p, targetType, targetId);
                if (bossTarget != null && (targetType == 1 || resolveTargetMob(z, p, targetType, targetId) == null)) {
                    final int bId = bossTarget.actor.playerId;
                    z.broadcast(18, out -> {
                        out.writeInt(p.playerId);
                        out.writeByte(25);
                        out.writeByte(0);
                        out.writeByte(1);
                        out.writeInt(bId);
                        out.writeInt(420);
                    });
                    schedule(() -> {
                        z.broadcast(18, out -> { out.writeInt(p.playerId); out.writeByte(25); out.writeByte(1); });
                        if (!BossAiManager.isBossAttackableInZone(bossTarget, z)) return;
                        bossTarget.actor.socolaUntilMs = System.currentTimeMillis() + socolaMs;
                        bossTarget.actor.socolaBonusPct = bonusPct;
                    }, 420);
                    break;
                }
                LiveMob m = resolveTargetMob(z, p, targetType, targetId);
                if (m == null) break;
                z.broadcast(18, out -> {
                    out.writeInt(p.playerId);
                    out.writeByte(25);
                    out.writeByte(0);
                    out.writeByte(0);
                    out.writeInt(m.mobId);
                    out.writeInt(420);
                });
                schedule(() -> {
                    z.broadcast(18, out -> { out.writeInt(p.playerId); out.writeByte(25); out.writeByte(1); });
                    if (m.hp <= 0) return;
                    m.socolaUntilMs = System.currentTimeMillis() + socolaMs;
                    m.socolaBonusPct = bonusPct;
                    z.broadcast(92, out -> {
                        out.writeByte(2);
                        out.writeInt(m.mobId);
                        out.writeByte((byte) 9); // Sôcôla variant (4133.png)!
                        out.writeByte(m.level);
                        out.writeLong(m.hp);
                        out.writeLong(m.maxHp);
                    });
                }, 420);
                break;
            }
            case 26: {
                // Trái Đất (#26 Thôi miên): TLR burning_attack_prepare hand-sign pose + NRO eff_41 red Zzz VFX!
                final int sleepMs = (5 + learnedLv / 2) * 1000;
                BossAiManager.BossRuntime bossTarget = resolveTargetBoss(z, p, targetType, targetId);
                if (bossTarget != null && (targetType == 1 || resolveTargetMob(z, p, targetType, targetId) == null)) {
                    final int bId = bossTarget.actor.playerId;
                    bossTarget.actor.sleepUntilMs = now + sleepMs;
                    z.broadcast(18, out -> {
                        out.writeInt(p.playerId);
                        out.writeByte(26);
                        out.writeByte(1);
                        out.writeInt(bId);
                        out.writeByte(0);
                        out.writeByte(0);
                    });
                    z.broadcast(80, out -> {
                        out.writeByte(5);
                        out.writeByte(0);
                        out.writeInt(bId);
                        out.writeInt(sleepMs);
                    });
                    break;
                }
                LiveMob m = resolveTargetMob(z, p, targetType, targetId);
                if (m == null) break;
                m.sleepUntilMs = now + sleepMs;
                z.broadcast(18, out -> {
                    out.writeInt(p.playerId);
                    out.writeByte(26);
                    out.writeByte(0);
                    out.writeInt(m.mobId);
                    out.writeByte(0);
                    out.writeByte(0);
                });
                z.broadcast(80, out -> {
                    out.writeByte(5);
                    out.writeByte(1);
                    out.writeInt(m.mobId);
                    out.writeInt(sleepMs);
                });
                break;
            }
            case 27: {
                // Trái Đất (#27 Dịch chuyển tức thời): Instant teleport + Stun target (cmd=80 sub=4) + Next hit deals 2x damage!
                BossAiManager.BossRuntime bossTarget = resolveTargetBoss(z, p, targetType, targetId);
                LiveMob m = resolveTargetMob(z, p, targetType, targetId);
                boolean toBoss = (bossTarget != null && (targetType == 1 || m == null));
                DataMain.MapDef md = DataMain.MAPS.get(p.mapId);
                float destX;
                float destY;
                if (toBoss) {
                    destX = bossTarget.actor.x + (p.x < bossTarget.actor.x ? -58f : 58f);
                    destX = Math.max(80f, Math.min((md != null ? md.pixelW : 1600) - 80f, destX));
                    destY = bossTarget.actor.y;
                } else {
                    destX = m != null ? (m.x + (p.x < m.x ? -55f : 55f)) : (p.x + 220f);
                    destX = Math.max(80f, Math.min((md != null ? md.pixelW : 1600) - 80f, destX));
                    destY = m != null ? m.y : ((md != null ? md.findGroundY(destX) : 220f) + 68f);
                }
                p.x = destX;
                p.y = destY;
                p.dcttNextHitDouble = true;
                z.broadcast(16, out -> {
                    out.writeInt(p.playerId);
                    out.writeFloat(p.x);
                    out.writeFloat(p.y);
                });
                final int stunMs = DataMain.getSkillExtraDurationMs(27, clampedLv, 2000 + learnedLv * 200);
                if (toBoss) {
                    final int bId = bossTarget.actor.playerId;
                    bossTarget.actor.blindUntilMs = Math.max(bossTarget.actor.blindUntilMs, now + stunMs);
                    z.broadcast(80, out -> {
                        out.writeByte(4);
                        out.writeByte(0);
                        out.writeInt(bId);
                        out.writeInt(stunMs);
                    });
                } else if (m != null) {
                    m.blindUntilMs = Math.max(m.blindUntilMs, now + stunMs);
                    z.broadcast(80, out -> {
                        out.writeByte(4);
                        out.writeByte(1);
                        out.writeInt(m.mobId);
                        out.writeInt(stunMs);
                    });
                }
                break;
            }
            case 28: case 29: case 30: case 31: case 32: {
                // Authentic NRO × TLR stacking: DO NOT cancel p.isMonkey! Biến Hình (#28..32) stacks with Hóa Khỉ (#7)!
                int maxStage = Math.max(1, Math.min(6, learnedLv));
                long oldMaxHp = p.maxHp;
                long oldMaxMp = p.maxMp;
                p.ssjLevel = (byte) ((p.ssjLevel + 1) > maxStage ? 0 : (p.ssjLevel + 1));
                p.recalcStats(false);
                if (p.ssjLevel > 0) {
                    long gainedHp = Math.max(0L, p.maxHp - oldMaxHp);
                    long gainedMp = Math.max(0L, p.maxMp - oldMaxMp);
                    p.hp = Math.min(p.maxHp, p.hp + gainedHp);
                    p.mp = Math.min(p.maxMp, p.mp + gainedMp);
                }
                z.broadcast(79, out -> {
                    out.writeByte(2);
                    out.writeInt(p.playerId);
                    out.writeByte(p.ssjLevel);
                });
                broadcastAppearance(z, p);
                byte vfxSkillId = (byte) (skillId == 32 ? 28 : skillId);
                z.broadcast(18, out -> {
                    out.writeInt(p.playerId);
                    out.writeByte(vfxSkillId);
                    out.writeByte(0);
                });
                PacketWriter.sendFullMyPlayerRefresh(p.conn, p);
                PacketWriter.sendHpMpUpdate(p.conn, p);
                break;
            }
            // =========================================================================
            // 7 NEW NRO SKILLS (#41 .. #47) — Exact NRO Mechanics, Poses & Sprites!
            // =========================================================================
            case 41: {
                // #41 Dịch chuyển tức thời (Trái Đất, NRO tid=20): Instant teleport to target + 200% Crit strike + Stun (lv+1)*500ms!
                BossAiManager.BossRuntime bossTarget = resolveTargetBossInRange(z, p, 41, clampedLv, targetType, targetId);
                PlayerAccount pvpTarget = (bossTarget == null && targetType == 1)
                    ? resolveTargetPvpPlayerInRange(z, p, 41, clampedLv, targetType, targetId, now) : null;
                LiveMob mobTarget = resolveTargetMobInRange(z, p, 41, clampedLv, targetType, targetId, false);
                boolean hitBoss = (bossTarget != null && (targetType == 1 || mobTarget == null));
                boolean hitPvp = (!hitBoss && pvpTarget != null && (targetType == 1 || mobTarget == null));
                if (!hitBoss && !hitPvp && mobTarget == null) break;

                DataMain.MapDef md = DataMain.MAPS.get(p.mapId);
                final float oldX = p.x;
                final float oldY = p.y;
                float destX;
                float destY;
                if (hitBoss) {
                    destX = bossTarget.actor.x + (p.x < bossTarget.actor.x ? -54f : 54f);
                    destX = Math.max(70f, Math.min((md != null ? md.pixelW : 1600) - 70f, destX));
                    destY = bossTarget.actor.y;
                } else if (hitPvp) {
                    destX = pvpTarget.x + (p.x < pvpTarget.x ? -54f : 54f);
                    destX = Math.max(70f, Math.min((md != null ? md.pixelW : 1600) - 70f, destX));
                    destY = pvpTarget.y;
                } else {
                    destX = mobTarget.x + (p.x < mobTarget.x ? -52f : 52f);
                    destX = Math.max(70f, Math.min((md != null ? md.pixelW : 1600) - 70f, destX));
                    destY = mobTarget.y;
                }
                p.x = destX;
                p.y = destY;
                z.broadcast(16, out -> {
                    out.writeInt(p.playerId);
                    out.writeFloat(p.x);
                    out.writeFloat(p.y);
                });

                final int stunMs = DataMain.getSkillExtraDurationMs(41, clampedLv, (clampedLv + 1) * 500);
                final int strikePct = (lvDef != null && lvDef.damagePercent > 0) ? lvDef.damagePercent : 200;
                List<long[]> mobHits = new ArrayList<>();
                List<long[]> bossHits = new ArrayList<>();
                final byte primType = (byte) ((hitBoss || hitPvp) ? 1 : 0);
                final int primId = hitBoss ? bossTarget.actor.playerId : (hitPvp ? pvpTarget.playerId : mobTarget.mobId);

                if (hitBoss) {
                    long raw = computeRawPlayerSkillDamage(p, strikePct, true);
                    long dealt = BossAiManager.applyPlayerHitToBoss(z, p, bossTarget, raw, false, 180, now, 41, false);
                    bossHits.add(new long[]{primId, dealt, 1L});
                    if (bossTarget.spec.immuneCc) {
                        BossAiManager.notifyCcImmuneBoss(z, bossTarget);
                    } else {
                        bossTarget.actor.blindUntilMs = Math.max(bossTarget.actor.blindUntilMs, now + stunMs);
                        z.broadcast(80, out -> {
                            out.writeByte(4);
                            out.writeByte(0);
                            out.writeInt(primId);
                            out.writeInt(stunMs);
                        });
                    }
                    if (p.mobMeUntilMs > now && p.mobMeLevel > 0 && BossAiManager.isBossAttackableInZone(bossTarget, z)) {
                        int mobMePct = 45 + Math.min(7, p.mobMeLevel) * 5;
                        long mRaw = computeRawPlayerSkillDamage(p, mobMePct, false);
                        long mobMeDmg = BossAiManager.applyPlayerHitToBoss(z, p, bossTarget, mRaw, false, 240, now, 43, false);
                        if (mobMeDmg > 0L) bossHits.add(new long[]{primId, mobMeDmg, 0L});
                    }
                } else if (hitPvp) {
                    long raw = computeRawPlayerSkillDamage(p, strikePct, true);
                    long dealt = applyActorHitToPlayer(z, p.playerId, p.name, pvpTarget, raw, true, 180, now, true);
                    bossHits.add(new long[]{primId, dealt, 1L});
                    if (now >= pvpTarget.shieldUntilMs) {
                        pvpTarget.blindUntilMs = Math.max(pvpTarget.blindUntilMs, now + stunMs);
                        z.broadcast(80, out -> {
                            out.writeByte(4);
                            out.writeByte(0);
                            out.writeInt(primId);
                            out.writeInt(stunMs);
                        });
                        PacketWriter.sendHudBuffTimers(pvpTarget);
                    }
                } else {
                    long dealt = applyMobDamage(z, p, mobTarget, strikePct, true, 180);
                    mobHits.add(new long[]{primId, dealt, 1L});
                    mobTarget.blindUntilMs = Math.max(mobTarget.blindUntilMs, now + stunMs);
                    if (p.mobMeUntilMs > now && p.mobMeLevel > 0 && mobTarget.hp > 0) {
                        int mobMePct = 45 + Math.min(7, p.mobMeLevel) * 5;
                        long mobMeDmg = applyMobDamage(z, p, mobTarget, mobMePct, false, 240);
                        if (mobMeDmg > 0L) mobHits.add(new long[]{primId, mobMeDmg, 0L});
                    }
                    z.broadcast(80, out -> {
                        out.writeByte(4);
                        out.writeByte(1);
                        out.writeInt(primId);
                        out.writeInt(stunMs);
                    });
                }

                z.broadcast(18, out -> {
                    out.writeInt(p.playerId);
                    out.writeByte(41);
                    out.writeByte(clampedLv);
                    out.writeFloat(oldX);
                    out.writeFloat(oldY);
                    out.writeByte(primType);
                    out.writeInt(primId);
                    out.writeInt(stunMs);
                    out.writeByte(mobHits.size());
                    for (long[] r : mobHits) {
                        out.writeInt((int) r[0]);
                        out.writeLong(r[1]);
                        out.writeByte((byte) r[2]);
                    }
                    out.writeByte(bossHits.size());
                    for (long[] r : bossHits) {
                        out.writeInt((int) r[0]);
                        out.writeLong(r[1]);
                        out.writeByte((byte) r[2]);
                    }
                });
                if (p.mobMeUntilMs > now && p.mobMeLevel > 0) {
                    broadcastMobMeVisualShot(z, p.playerId, primType, primId);
                }
                break;
            }
            case 42: {
                // #42 Thôi miên (Trái Đất, NRO tid=22): Puts target to sleep (lv+4)*1000ms (5s->11s) + NRO red Zzz!
                BossAiManager.BossRuntime bossTarget = resolveTargetBossInRange(z, p, 42, clampedLv, targetType, targetId);
                LiveMob mobTarget = resolveTargetMobInRange(z, p, 42, clampedLv, targetType, targetId, false);
                boolean hitBoss = (bossTarget != null && (targetType == 1 || mobTarget == null));
                if (!hitBoss && mobTarget == null) break;

                final int sleepMs = DataMain.getSkillExtraDurationMs(42, clampedLv, (clampedLv + 4) * 1000);
                final int wakeBonus = DataMain.getSkillExtraEffectPct(42, clampedLv, 40 + clampedLv * 10);
                final byte primType = (byte) (hitBoss ? 1 : 0);
                final int primId = hitBoss ? bossTarget.actor.playerId : mobTarget.mobId;

                if (hitBoss) {
                    if (bossTarget.spec.immuneCc) {
                        BossAiManager.notifyCcImmuneBoss(z, bossTarget);
                        break;
                    }
                    bossTarget.actor.sleepUntilMs = now + sleepMs;
                    bossTarget.actor.sleepWakeBonusPct = wakeBonus;
                    z.broadcast(80, out -> {
                        out.writeByte(5);
                        out.writeByte(0);
                        out.writeInt(primId);
                        out.writeInt(sleepMs);
                    });
                } else {
                    mobTarget.sleepUntilMs = now + sleepMs;
                    mobTarget.sleepWakeBonusPct = wakeBonus;
                    z.broadcast(80, out -> {
                        out.writeByte(5);
                        out.writeByte(1);
                        out.writeInt(primId);
                        out.writeInt(sleepMs);
                    });
                }
                z.broadcast(18, out -> {
                    out.writeInt(p.playerId);
                    out.writeByte(42);
                    out.writeByte(0);
                    out.writeByte(primType);
                    out.writeInt(primId);
                    out.writeInt(sleepMs);
                });
                break;
            }
            case 43: {
                // #43 Đẻ trứng (Namếc, NRO tid=12): Slams Namekian Egg onto ground -> hatches into NRO MobMe Lv.1..7 (60s -> 180s = 1p..3p)!
                final int eggLv = clampedLv;
                final int mobMeDurMs = DataMain.getSkillExtraDurationMs(43, eggLv, (60 + (eggLv - 1) * 20) * 1000);
                p.isHuge = false;
                p.hugeUntilMs = 0L;
                p.mobMeLevel = (byte) eggLv;
                p.mobMeUntilMs = now + mobMeDurMs;
                z.broadcast(18, out -> {
                    out.writeInt(p.playerId);
                    out.writeByte(43);
                    out.writeByte(0); // Full egg-slam + hatch animation!
                    out.writeByte((byte) eggLv);
                    out.writeInt(mobMeDurMs);
                });
                PacketWriter.sendHudBuffTimers(p);
                break;
            }
            case 44: {
                // #44 Liên hoàn (Namếc, NRO tid=17): Rapid multi-strike combo with dedicated NRO poses & shockwaves (160% -> 190%)!
                final int lhPct = (lvDef != null && lvDef.damagePercent > 0) ? lvDef.damagePercent : (155 + clampedLv * 5);
                final int finishDelayMs = 220;
                BossAiManager.BossRuntime bossTarget = resolveTargetBossInRange(z, p, 44, clampedLv, targetType, targetId);
                PlayerAccount pvpTarget = (bossTarget == null && targetType == 1)
                    ? resolveTargetPvpPlayerInRange(z, p, 44, clampedLv, targetType, targetId, now) : null;
                LiveMob mobTarget = resolveTargetMobInRange(z, p, 44, clampedLv, targetType, targetId, false);
                boolean hitBoss = (bossTarget != null && (targetType == 1 || mobTarget == null));
                boolean hitPvp = (!hitBoss && pvpTarget != null && (targetType == 1 || mobTarget == null));
                if (!hitBoss && !hitPvp && mobTarget == null) break;

                List<long[]> mobHits = new ArrayList<>();
                List<long[]> bossHits = new ArrayList<>();
                final byte primType = (byte) ((hitBoss || hitPvp) ? 1 : 0);
                final int primId = hitBoss ? bossTarget.actor.playerId : (hitPvp ? pvpTarget.playerId : mobTarget.mobId);

                if (hitBoss) {
                    boolean forceCrit = (now < bossTarget.actor.bindUntilMs);
                    boolean isCrit = forceCrit || (ThreadLocalRandom.current().nextInt(1000) < p.crit);
                    long raw = computeRawPlayerSkillDamage(p, lhPct, isCrit);
                    long mainDmg = BossAiManager.applyPlayerHitToBoss(z, p, bossTarget, raw, false, finishDelayMs, now);
                    bossHits.add(new long[]{primId, mainDmg, isCrit ? 1L : 0L});
                    if (p.mobMeUntilMs > now && p.mobMeLevel > 0 && BossAiManager.isBossAttackableInZone(bossTarget, z)) {
                        int mobMePct = DataMain.getSkillExtraEffectPct(43, p.mobMeLevel, 45 + Math.min(7, p.mobMeLevel) * 5);
                        long mRaw = computeRawPlayerSkillDamage(p, mobMePct, false);
                        long mobMeDmg = BossAiManager.applyPlayerHitToBoss(z, p, bossTarget, mRaw, false, finishDelayMs + 60, now);
                        if (mobMeDmg > 0L) bossHits.add(new long[]{primId, mobMeDmg, 0L});
                    }
                } else if (hitPvp) {
                    boolean forceCrit = (now < pvpTarget.bindUntilMs);
                    boolean isCrit = forceCrit || (ThreadLocalRandom.current().nextInt(1000) < p.crit);
                    long raw = computeRawPlayerSkillDamage(p, lhPct, isCrit);
                    long mainDmg = applyActorHitToPlayer(z, p.playerId, p.name, pvpTarget, raw, isCrit, finishDelayMs, now, true);
                    bossHits.add(new long[]{primId, mainDmg, isCrit ? 1L : 0L});
                    if (p.mobMeUntilMs > now && p.mobMeLevel > 0 && pvpTarget.hp > 0L) {
                        int mobMePct = DataMain.getSkillExtraEffectPct(43, p.mobMeLevel, 45 + Math.min(7, p.mobMeLevel) * 5);
                        long mRaw = computeRawPlayerSkillDamage(p, mobMePct, false);
                        long mobMeDmg = applyActorHitToPlayer(z, p.playerId, p.name, pvpTarget, mRaw, false, finishDelayMs + 60, now, true);
                        if (mobMeDmg > 0L) bossHits.add(new long[]{primId, mobMeDmg, 0L});
                    }
                } else {
                    boolean forceCrit = (now < mobTarget.bindUntilMs);
                    boolean isCrit = forceCrit || (ThreadLocalRandom.current().nextInt(1000) < p.crit);
                    long mainDmg = applyMobDamage(z, p, mobTarget, lhPct, isCrit, finishDelayMs);
                    mobHits.add(new long[]{primId, mainDmg, isCrit ? 1L : 0L});
                    if (p.mobMeUntilMs > now && p.mobMeLevel > 0 && mobTarget.hp > 0) {
                        int mobMePct = DataMain.getSkillExtraEffectPct(43, p.mobMeLevel, 45 + Math.min(7, p.mobMeLevel) * 5);
                        long mobMeDmg = applyMobDamage(z, p, mobTarget, mobMePct, false, finishDelayMs + 60);
                        if (mobMeDmg > 0L) mobHits.add(new long[]{primId, mobMeDmg, 0L});
                    }
                }

                z.broadcast(18, out -> {
                    out.writeInt(p.playerId);
                    out.writeByte(44);
                    out.writeByte((byte) clampedLv);
                    out.writeByte(primType);
                    out.writeInt(primId);
                    out.writeByte(mobHits.size());
                    for (long[] r : mobHits) {
                        out.writeInt((int) r[0]);
                        out.writeLong(r[1]);
                        out.writeByte((byte) r[2]);
                    }
                    out.writeByte(bossHits.size());
                    for (long[] r : bossHits) {
                        out.writeInt((int) r[0]);
                        out.writeLong(r[1]);
                        out.writeByte((byte) r[2]);
                    }
                });
                if (p.mobMeUntilMs > now && p.mobMeLevel > 0) {
                    broadcastMobMeVisualShot(z, p.playerId, primType, primId);
                }
                break;
            }
            case 45: {
                // #45 Biến Sôcôla (Namếc, NRO tid=18): Transforms target into NRO Sôcôla (#4133 / 35334) for (13+lv*2)s = 15s..27s!
                BossAiManager.BossRuntime bossTarget = resolveTargetBossInRange(z, p, 45, clampedLv, targetType, targetId);
                LiveMob mobTarget = resolveTargetMobInRange(z, p, 45, clampedLv, targetType, targetId, false);
                boolean hitBoss = (bossTarget != null && (targetType == 1 || mobTarget == null));
                if (!hitBoss && mobTarget == null) break;

                final int socolaMs = DataMain.getSkillExtraDurationMs(45, clampedLv, (13 + clampedLv * 2) * 1000);
                final int bonusPct = DataMain.getSkillExtraEffectPct(45, clampedLv, 25 + clampedLv * 5);
                final byte primType = (byte) (hitBoss ? 1 : 0);
                final int primId = hitBoss ? bossTarget.actor.playerId : mobTarget.mobId;

                if (hitBoss && bossTarget.spec.immuneCc) {
                    BossAiManager.notifyCcImmuneBoss(z, bossTarget);
                    break;
                }
                z.broadcast(18, out -> {
                    out.writeInt(p.playerId);
                    out.writeByte(45);
                    out.writeByte(0);
                    out.writeByte(primType);
                    out.writeInt(primId);
                    out.writeInt(socolaMs);
                });
                schedule(() -> {
                    long tNow = System.currentTimeMillis();
                    if (hitBoss) {
                        if (!BossAiManager.isBossAttackableInZone(bossTarget, z)) return;
                        bossTarget.actor.socolaUntilMs = tNow + socolaMs;
                        bossTarget.actor.socolaBonusPct = bonusPct;
                    } else {
                        if (mobTarget.hp <= 0) return;
                        mobTarget.socolaUntilMs = tNow + socolaMs;
                        mobTarget.socolaBonusPct = bonusPct;
                    }
                }, 320);
                break;
            }
            case 46: {
                // #46 Huýt sáo (Xayda, NRO tid=21): +40% -> +100% MaxHP for 30s on self & allies within 450px!
                final int durMs = DataMain.getSkillExtraDurationMs(46, clampedLv, 30_000);
                final int hpBonusPct = DataMain.getSkillExtraEffectPct(46, clampedLv, (clampedLv + 3) * 10);
                final float radPx = DataMain.getSkillExtraRadiusPx(46, clampedLv, 450f);

                List<Integer> buffedIds = new ArrayList<>();
                for (PlayerAccount ally : z.players) {
                    if (ally.hp <= 0 || Math.hypot(ally.x - p.x, ally.y - p.y) > radPx) continue;
                    long oldMax = ally.maxHp;
                    ally.huytSaoUntilMs = now + durMs;
                    ally.huytSaoHpBonusPct = Math.max(ally.huytSaoHpBonusPct, hpBonusPct);
                    ally.recalcStats(false);
                    long gainedHp = Math.max(0L, ally.maxHp - oldMax);
                    ally.hp = Math.min(ally.maxHp, ally.hp + gainedHp);
                    buffedIds.add(ally.playerId);
                    PacketWriter.sendFullMyPlayerRefresh(ally.conn, ally);
                    PacketWriter.syncPlayerHpMpToZone(ally);
                }
                final int vfxMs = 3000; // 3s overhead musical notes right on cast (HUD icon counts down full 30s)
                z.broadcast(18, out -> {
                    out.writeInt(p.playerId);
                    out.writeByte(46);
                    out.writeByte((byte) clampedLv);
                    out.writeInt(vfxMs);
                    out.writeByte(buffedIds.size());
                    for (int aid : buffedIds) {
                        out.writeInt(aid);
                    }
                });
                break;
            }
            case 47: {
                // #47 Trói (Xayda, NRO tid=23): Caster shoots rope & stands holding target in NRO energy web for lv*5s (5s -> 35s) + 100% Crit!
                // Moving, using another skill, or getting CC'd immediately breaks the rope!
                BossAiManager.BossRuntime bossTarget = resolveTargetBossInRange(z, p, 47, clampedLv, targetType, targetId);
                LiveMob mobTarget = resolveTargetMobInRange(z, p, 47, clampedLv, targetType, targetId, false);
                boolean hitBoss = (bossTarget != null && (targetType == 1 || mobTarget == null));
                if (!hitBoss && mobTarget == null) break;

                final int bindMs = DataMain.getSkillExtraDurationMs(47, clampedLv, clampedLv * 5000);
                final byte primType = (byte) (hitBoss ? 1 : 0);
                final int primId = hitBoss ? bossTarget.actor.playerId : mobTarget.mobId;

                if (hitBoss && bossTarget.spec.immuneCc) {
                    BossAiManager.notifyCcImmuneBoss(z, bossTarget);
                    break;
                }
                // Release any other player's previous Trói on the same target cleanly
                releaseTroiOnTarget(z, primType, primId);

                p.holdingTroiUntilMs = now + bindMs;
                p.holdingTroiStartedAtMs = now;
                p.holdingTroiTargetType = primType;
                p.holdingTroiTargetId = primId;
                p.holdingTroiStartX = p.x;
                p.holdingTroiStartY = p.y;

                if (hitBoss) {
                    bossTarget.actor.bindUntilMs = now + bindMs;
                    z.broadcast(80, out -> {
                        out.writeByte(6);
                        out.writeByte(0);
                        out.writeInt(primId);
                        out.writeInt(bindMs);
                    });
                } else {
                    mobTarget.bindUntilMs = now + bindMs;
                    z.broadcast(80, out -> {
                        out.writeByte(6);
                        out.writeByte(1);
                        out.writeInt(primId);
                        out.writeInt(bindMs);
                    });
                }
                z.broadcast(18, out -> {
                    out.writeInt(p.playerId);
                    out.writeByte(47);
                    out.writeByte(0);
                    out.writeByte(primType);
                    out.writeInt(primId);
                    out.writeInt(bindMs);
                });
                PacketWriter.sendHudBuffTimers(p);
                break;
            }
        }
    }

    private static void executeStandardAttack(ZoneInstance z, PlayerAccount p, int skillId, int targetType, int targetId, int dmgPct, float splashRadius, int impactDropDelayMs) {
        executeStandardAttack(z, p, skillId, targetType, targetId, dmgPct, splashRadius, impactDropDelayMs, false);
    }

    private static void executeStandardAttack(ZoneInstance z, PlayerAccount p, int skillId, int targetType, int targetId, int dmgPct, float splashRadius, int impactDropDelayMs, boolean skipRangeCheck) {
        int learnedLv = Math.max(1, p.skills.getOrDefault(skillId, 1));
        long now = System.currentTimeMillis();

        BossAiManager.BossRuntime bossPrimary = skipRangeCheck
            ? resolveTargetBoss(z, p, targetType, targetId)
            : resolveTargetBossInRange(z, p, skillId, learnedLv, targetType, targetId);
        PlayerAccount pvpPrimary = (bossPrimary == null && targetType == 1)
            ? resolveTargetPvpPlayerInRange(z, p, skillId, learnedLv, targetType, targetId, now)
            : null;
        LiveMob mobPrimary = skipRangeCheck
            ? resolveTargetMob(z, p, targetType, targetId)
            : resolveTargetMobInRange(z, p, skillId, learnedLv, targetType, targetId, false);

        boolean useBossPrimary = (bossPrimary != null && (targetType == 1 || mobPrimary == null));
        boolean usePvpPrimary = (!useBossPrimary && pvpPrimary != null && (targetType == 1 || mobPrimary == null));
        if (!useBossPrimary && !usePvpPrimary && mobPrimary == null) return;

        float centerX = useBossPrimary ? bossPrimary.actor.x : (usePvpPrimary ? pvpPrimary.x : mobPrimary.x);
        float centerY = useBossPrimary ? bossPrimary.actor.y : (usePvpPrimary ? pvpPrimary.y : mobPrimary.y);

        List<long[]> mobResults = new ArrayList<>();
        List<long[]> playerResults = new ArrayList<>();

        if (useBossPrimary) {
            boolean forceCrit = (now < bossPrimary.actor.bindUntilMs);
            boolean isCrit = forceCrit || (ThreadLocalRandom.current().nextInt(1000) < p.crit);
            long raw = computeRawPlayerSkillDamage(p, dmgPct, isCrit);
            long dealt = BossAiManager.applyPlayerHitToBoss(z, p, bossPrimary, raw, false, impactDropDelayMs, now, skillId, false);
            playerResults.add(new long[]{bossPrimary.actor.playerId, dealt, isCrit ? 1L : 0L});

            if (p.mobMeUntilMs > now && p.mobMeLevel > 0 && BossAiManager.isBossAttackableInZone(bossPrimary, z)) {
                int mobMePct = DataMain.getSkillExtraEffectPct(43, p.mobMeLevel, 45 + Math.min(7, p.mobMeLevel) * 5);
                long mRaw = computeRawPlayerSkillDamage(p, mobMePct, false);
                long mobMeDmg = BossAiManager.applyPlayerHitToBoss(z, p, bossPrimary, mRaw, false, impactDropDelayMs, now, 43, false);
                if (mobMeDmg > 0L) {
                    playerResults.add(new long[]{bossPrimary.actor.playerId, mobMeDmg, 0L});
                }
            }
        } else if (usePvpPrimary) {
            boolean forceCrit = (now < pvpPrimary.bindUntilMs);
            boolean isCrit = forceCrit || (ThreadLocalRandom.current().nextInt(1000) < p.crit);
            long raw = computeRawPlayerSkillDamage(p, dmgPct, isCrit);
            long dealt = applyActorHitToPlayer(z, p.playerId, p.name, pvpPrimary, raw, isCrit, impactDropDelayMs, now, true);
            playerResults.add(new long[]{pvpPrimary.playerId, dealt, isCrit ? 1L : 0L});

            if (p.mobMeUntilMs > now && p.mobMeLevel > 0 && pvpPrimary.hp > 0L) {
                int mobMePct = DataMain.getSkillExtraEffectPct(43, p.mobMeLevel, 45 + Math.min(7, p.mobMeLevel) * 5);
                long mRaw = computeRawPlayerSkillDamage(p, mobMePct, false);
                long mobMeDmg = applyActorHitToPlayer(z, p.playerId, p.name, pvpPrimary, mRaw, false, impactDropDelayMs, now, true);
                if (mobMeDmg > 0L) {
                    playerResults.add(new long[]{pvpPrimary.playerId, mobMeDmg, 0L});
                }
            }
        } else {
            boolean forceCrit = (now < mobPrimary.bindUntilMs);
            boolean isCrit = forceCrit || (ThreadLocalRandom.current().nextInt(1000) < p.crit);
            long dmg = applyMobDamage(z, p, mobPrimary, dmgPct, isCrit, impactDropDelayMs);
            mobResults.add(new long[]{mobPrimary.mobId, dmg, isCrit ? 1L : 0L});

            if (p.mobMeUntilMs > now && p.mobMeLevel > 0 && mobPrimary.hp > 0) {
                int mobMePct = DataMain.getSkillExtraEffectPct(43, p.mobMeLevel, 45 + Math.min(7, p.mobMeLevel) * 5);
                long mobMeDmg = applyMobDamage(z, p, mobPrimary, mobMePct, false, impactDropDelayMs);
                if (mobMeDmg > 0) {
                    mobResults.add(new long[]{mobPrimary.mobId, mobMeDmg, 0L});
                }
            }
        }

        if (splashRadius > 0f) {
            int mobCap = mobResults.size();
            for (LiveMob other : z.mobs) {
                if (!useBossPrimary && !usePvpPrimary && other.mobId == mobPrimary.mobId) continue;
                if (other.hp > 0 && Math.hypot(other.x - centerX, other.y - centerY) <= splashRadius) {
                    boolean isCrit = ThreadLocalRandom.current().nextInt(1000) < p.crit;
                    long dmg = applyMobDamage(z, p, other, dmgPct, isCrit, impactDropDelayMs);
                    mobResults.add(new long[]{other.mobId, dmg, isCrit ? 1L : 0L});
                    if (++mobCap >= 6) break;
                }
            }
            for (BossAiManager.BossRuntime br : BossAiManager.findAttackableBossesNear(z, centerX, centerY, splashRadius)) {
                if (useBossPrimary && br.actor.playerId == bossPrimary.actor.playerId) continue;
                boolean isCrit = ThreadLocalRandom.current().nextInt(1000) < p.crit;
                long raw = computeRawPlayerSkillDamage(p, dmgPct, isCrit);
                long dealt = BossAiManager.applyPlayerHitToBoss(z, p, br, raw, false, impactDropDelayMs, now);
                playerResults.add(new long[]{br.actor.playerId, dealt, isCrit ? 1L : 0L});
            }
        }

        final byte primType = (byte) ((useBossPrimary || usePvpPrimary) ? 1 : 0);
        final int primId = useBossPrimary ? bossPrimary.actor.playerId : (usePvpPrimary ? pvpPrimary.playerId : mobPrimary.mobId);

        z.broadcast(18, out -> {
            out.writeInt(p.playerId);
            out.writeByte(skillId);
            out.writeByte(primType);
            out.writeInt(primId);
            out.writeByte(mobResults.size());
            for (long[] r : mobResults) {
                out.writeInt((int) r[0]);
                out.writeLong(r[1]);
                out.writeByte((byte) r[2]);
            }
            out.writeByte(playerResults.size());
            for (long[] r : playerResults) {
                out.writeInt((int) r[0]);
                out.writeLong(r[1]);
                out.writeByte((byte) r[2]);
            }
        });
        if (p.mobMeUntilMs > now && p.mobMeLevel > 0) {
            broadcastMobMeVisualShot(z, p.playerId, primType, primId);
        }
    }

    /**
     * Broadcasts MobMe's auxiliary dart shot via cmd=92 sub=96 (BossEngine.SUB_MOBME_SHOT) instead of cmd=18!
     * Sending cmd=18 with skillId=43 caused Client ady.bd to overwrite abh.u.c mid-swing on Namek #38/#34!
     */
    private static void broadcastMobMeVisualShot(ZoneInstance z, int casterId, byte targetType, int targetId) {
        if (z == null) return;
        z.broadcast(92, out -> {
            out.writeByte(96);
            out.writeInt(casterId);
            out.writeByte(targetType);
            out.writeInt(targetId);
        });
    }

    private static void executeV2WaveAttack(ZoneInstance z, PlayerAccount p, int skillId, int clampedLv, int targetType, int targetId, int dmgPct, int impactDropDelayMs) {
        long now = System.currentTimeMillis();
        BossAiManager.BossRuntime bossPrimary = resolveTargetBossInRange(z, p, skillId, clampedLv, targetType, targetId);
        PlayerAccount pvpPrimary = (bossPrimary == null && targetType == 1)
            ? resolveTargetPvpPlayerInRange(z, p, skillId, clampedLv, targetType, targetId, now)
            : null;
        LiveMob mobPrimary = resolveTargetMobInRange(z, p, skillId, clampedLv, targetType, targetId, false);
        boolean useBossPrimary = (bossPrimary != null && (targetType == 1 || mobPrimary == null));
        boolean usePvpPrimary = (!useBossPrimary && pvpPrimary != null && (targetType == 1 || mobPrimary == null));
        if (!useBossPrimary && !usePvpPrimary && mobPrimary == null) return;

        List<long[]> mobResults = new ArrayList<>();
        List<long[]> playerResults = new ArrayList<>();

        if (useBossPrimary) {
            boolean forceCrit = (now < bossPrimary.actor.bindUntilMs);
            boolean isCrit = forceCrit || (ThreadLocalRandom.current().nextInt(1000) < p.crit);
            long raw = computeRawPlayerSkillDamage(p, dmgPct, isCrit);
            long dealt = BossAiManager.applyPlayerHitToBoss(z, p, bossPrimary, raw, false, impactDropDelayMs, now, skillId, false);
            playerResults.add(new long[]{bossPrimary.actor.playerId, dealt, isCrit ? 1L : 0L});

            if (p.mobMeUntilMs > now && p.mobMeLevel > 0 && BossAiManager.isBossAttackableInZone(bossPrimary, z)) {
                int mobMePct = DataMain.getSkillExtraEffectPct(43, p.mobMeLevel, 45 + Math.min(7, p.mobMeLevel) * 5);
                long mRaw = computeRawPlayerSkillDamage(p, mobMePct, false);
                long mobMeDmg = BossAiManager.applyPlayerHitToBoss(z, p, bossPrimary, mRaw, false, impactDropDelayMs, now, 43, false);
                if (mobMeDmg > 0L) {
                    playerResults.add(new long[]{bossPrimary.actor.playerId, mobMeDmg, 0L});
                }
            }
        } else if (usePvpPrimary) {
            boolean forceCrit = (now < pvpPrimary.bindUntilMs);
            boolean isCrit = forceCrit || (ThreadLocalRandom.current().nextInt(1000) < p.crit);
            long raw = computeRawPlayerSkillDamage(p, dmgPct, isCrit);
            long dealt = applyActorHitToPlayer(z, p.playerId, p.name, pvpPrimary, raw, isCrit, impactDropDelayMs, now, true);
            playerResults.add(new long[]{pvpPrimary.playerId, dealt, isCrit ? 1L : 0L});

            if (p.mobMeUntilMs > now && p.mobMeLevel > 0 && pvpPrimary.hp > 0L) {
                int mobMePct = DataMain.getSkillExtraEffectPct(43, p.mobMeLevel, 45 + Math.min(7, p.mobMeLevel) * 5);
                long mRaw = computeRawPlayerSkillDamage(p, mobMePct, false);
                long mobMeDmg = applyActorHitToPlayer(z, p.playerId, p.name, pvpPrimary, mRaw, false, impactDropDelayMs, now, true);
                if (mobMeDmg > 0L) {
                    playerResults.add(new long[]{pvpPrimary.playerId, mobMeDmg, 0L});
                }
            }
        } else {
            boolean forceCrit = (now < mobPrimary.bindUntilMs);
            boolean isCrit = forceCrit || (ThreadLocalRandom.current().nextInt(1000) < p.crit);
            long dmg = applyMobDamage(z, p, mobPrimary, dmgPct, isCrit, impactDropDelayMs);
            mobResults.add(new long[]{mobPrimary.mobId, dmg, isCrit ? 1L : 0L});

            if (p.mobMeUntilMs > now && p.mobMeLevel > 0 && mobPrimary.hp > 0) {
                int mobMePct = DataMain.getSkillExtraEffectPct(43, p.mobMeLevel, 45 + Math.min(7, p.mobMeLevel) * 5);
                long mobMeDmg = applyMobDamage(z, p, mobPrimary, mobMePct, false, impactDropDelayMs);
                if (mobMeDmg > 0) {
                    mobResults.add(new long[]{mobPrimary.mobId, mobMeDmg, 0L});
                }
            }
        }

        final byte primType = (byte) ((useBossPrimary || usePvpPrimary) ? 1 : 0);
        final int primId = useBossPrimary ? bossPrimary.actor.playerId : (usePvpPrimary ? pvpPrimary.playerId : mobPrimary.mobId);

        z.broadcast(18, out -> {
            out.writeInt(p.playerId);
            out.writeByte(skillId);
            out.writeByte((byte) clampedLv);
            out.writeByte(primType);
            out.writeInt(primId);
            out.writeByte(mobResults.size());
            for (long[] r : mobResults) {
                out.writeInt((int) r[0]);
                out.writeLong(r[1]);
                out.writeByte((byte) r[2]);
            }
            out.writeByte(playerResults.size());
            for (long[] r : playerResults) {
                out.writeInt((int) r[0]);
                out.writeLong(r[1]);
                out.writeByte((byte) r[2]);
            }
        });
        if (p.mobMeUntilMs > now && p.mobMeLevel > 0) {
            broadcastMobMeVisualShot(z, p.playerId, primType, primId);
        }
    }

    private static boolean hasValidCombatTargetInRange(ZoneInstance z, PlayerAccount p, int skillId, int learnedLv, int targetType, int targetId) {
        long now = System.currentTimeMillis();
        if (targetType == 1) {
            if (resolveTargetBossInRange(z, p, skillId, learnedLv, targetType, targetId) != null) return true;
            return resolveTargetPvpPlayerInRange(z, p, skillId, learnedLv, targetType, targetId, now) != null;
        }
        if (resolveTargetMobInRange(z, p, skillId, learnedLv, targetType, targetId, true) != null) {
            return true;
        }
        return resolveTargetBossInRange(z, p, skillId, learnedLv, targetType, targetId) != null;
    }

    /** Authoritative PK check matching Client abj.a(abh) + retaliation window for Master & Disciple! */
    public static boolean canPlayerAttackPlayer(PlayerAccount attacker, PlayerAccount victim, long now) {
        if (attacker == null || victim == null || attacker.playerId == victim.playerId) return false;
        if (victim.isBoss || victim.playerId <= 0 || victim.playerId >= 100_000 || victim.hp <= 0L) return false;
        if (attacker.pkType == 3 || victim.pkType == 3) return true; // PK Đồ sát
        if ((attacker.pkType == 2 || attacker.pkType == 4) && (victim.pkType == 2 || victim.pkType == 4)) return true; // Cờ PK
        if (attacker.pkType == 1 && victim.pkType == 1) return true; // Thách đấu
        return attacker.lastPvpAttackerId == victim.playerId && now < attacker.lastPvpAttackedUntilMs;
    }

    public static PlayerAccount findPlayerInZone(ZoneInstance z, int playerId) {
        if (z == null || playerId <= 0 || playerId >= 100_000) return null;
        for (PlayerAccount other : z.players) {
            if (other != null && other.playerId == playerId && !other.isBoss) {
                return other;
            }
        }
        return null;
    }

    private static PlayerAccount resolveTargetPvpPlayerInRange(ZoneInstance z, PlayerAccount p, int skillId, int learnedLv, int targetType, int targetId, long now) {
        if (targetType != 1 || targetId <= 0 || targetId >= 100_000) return null;
        PlayerAccount victim = findPlayerInZone(z, targetId);
        if (!canPlayerAttackPlayer(p, victim, now)) return null;
        float maxRx = computeMaxSkillRangeX(p, skillId, learnedLv);
        float maxRy = computeMaxSkillRangeY(p, skillId, learnedLv);
        float maxDist = computeMaxSkillDist(p, skillId, learnedLv);
        double dist = Math.hypot(victim.x - p.x, victim.y - p.y);
        if (WorldConfig.isPlayerMeleeSkill(skillId) || skillId == 6 || skillId == 40 || skillId == 44) {
            if (Math.abs(victim.x - p.x) <= maxRx && Math.abs(victim.y - p.y) <= maxRy) {
                return victim;
            }
            if (dist <= MAX_PLAYER_MELEE_STEP_DIST && Math.abs(victim.y - p.y) <= 145f) {
                DataMain.MapDef md = DataMain.MAPS.get(p.mapId);
                float standX = victim.x + (p.x <= victim.x ? -54f : 54f);
                p.x = Math.max(60f, Math.min((md != null ? md.pixelW : 1600) - 60f, standX));
                p.y = victim.y;
                return victim;
            }
            return null;
        }
        return (dist <= maxDist && Math.abs(victim.x - p.x) <= maxRx && Math.abs(victim.y - p.y) <= maxRy) ? victim : null;
    }

    /**
     * Applies PvP (Player -> Player) or Disciple Revenge (Pet -> Player) damage to a real online PlayerAccount,
     * respecting Defense, Dodge (#107), Shield (#16), Item DR, and triggering Disciple Revenge on the victim!
     */
    public static long applyActorHitToPlayer(ZoneInstance z, int attackerActorId, String attackerName,
                                             PlayerAccount victim, long rawDmg, boolean isCrit, int syncDelayMs,
                                             long now, boolean notifyVictimPetRevenge) {
        if (z == null || victim == null || victim.hp <= 0L) return 0L;
        if (attackerActorId > 0 && attackerActorId < 100_000 && attackerActorId != victim.playerId) {
            victim.lastPvpAttackerId = attackerActorId;
            victim.lastPvpAttackedUntilMs = now + 60_000L;
        }
        if (notifyVictimPetRevenge && attackerActorId > 0 && attackerActorId != victim.playerId) {
            PetManager.onMasterAttackedByActor(z, victim, attackerActorId, attackerName, now);
        }
        if (victim.dodgePct > 0 && ThreadLocalRandom.current().nextInt(100) < victim.dodgePct) {
            return 0L;
        }
        long dealt = Math.max(1L, rawDmg - Math.max(0L, victim.defense));
        int itemDrPct = victim.getItemDamageReductionPct(now);
        if (itemDrPct > 0) {
            dealt = Math.max(1L, Math.round(dealt * (100 - itemDrPct) / 100.0));
        }
        if (victim.shieldUntilMs > now) {
            long breakThreshold = Math.round(victim.maxHp * 1.5);
            if (dealt > breakThreshold) {
                victim.shieldUntilMs = 0L;
                final int vid = victim.playerId;
                z.broadcast(18, out -> {
                    out.writeInt(vid);
                    out.writeByte(16);
                    out.writeByte(1);
                });
                PacketWriter.sendHudBuffTimers(victim);
            } else {
                victim.hp = Math.max(1L, victim.hp - 1L);
                PacketWriter.syncPlayerHpMpToZone(victim);
                return 1L;
            }
        }
        victim.hp = Math.max(0L, victim.hp - dealt);
        final boolean died = (victim.hp <= 0L);
        if (died) {
            clearMonkeyAndMobMeOnDeath(z, victim);
        }
        PacketWriter.syncPlayerHpMpToZone(victim);
        schedule(() -> {
            if (victim.conn != null && victim.conn.isConnected()) {
                PacketWriter.sendHpMpUpdate(victim.conn, victim);
                if (died && victim.hp <= 0L) {
                    PacketWriter.send(victim.conn, 30, out -> {
                        out.writeByte(1);
                        out.writeUTF("Bạn đã kiệt sức! Chọn hồi sinh hoặc quay về!");
                    });
                }
            }
        }, Math.max(120, syncDelayMs));
        return dealt;
    }

    // On-screen combat range ceiling (aligned with Client yk / MoveThenAttackAbh & Web Studio radiusPx!)
    private static final float MAX_PLAYER_RANGED_DIST = 1200.0f;
    private static final float MAX_PLAYER_MELEE_STEP_DIST = 225.0f;

    private static float computeMaxSkillDist(PlayerAccount p, int skillId, int learnedLv) {
        float rx = computeMaxSkillRangeX(p, skillId, learnedLv);
        float ry = computeMaxSkillRangeY(p, skillId, learnedLv);
        return Math.min(MAX_PLAYER_RANGED_DIST, (float) Math.hypot(rx, ry));
    }

    private static BossAiManager.BossRuntime resolveTargetBossInRange(ZoneInstance z, PlayerAccount p, int skillId, int learnedLv, int targetType, int targetId) {
        float maxRx = computeMaxSkillRangeX(p, skillId, learnedLv);
        float maxRy = computeMaxSkillRangeY(p, skillId, learnedLv);
        float maxDist = computeMaxSkillDist(p, skillId, learnedLv);
        if (targetType == 1 && targetId > 0) {
            BossAiManager.BossRuntime rt = BossAiManager.findAttackableBossInZone(z, targetId);
            if (rt == null) return null;
            double dist = Math.hypot(rt.actor.x - p.x, rt.actor.y - p.y);
            if (WorldConfig.isPlayerMeleeSkill(skillId) || skillId == 6 || skillId == 40 || skillId == 44) {
                if (Math.abs(rt.actor.x - p.x) <= maxRx && Math.abs(rt.actor.y - p.y) <= maxRy) {
                    return rt;
                }
                if (dist <= MAX_PLAYER_MELEE_STEP_DIST && Math.abs(rt.actor.y - p.y) <= 145f) {
                    DataMain.MapDef md = DataMain.MAPS.get(p.mapId);
                    float standX = rt.actor.x + (p.x <= rt.actor.x ? -54f : 54f);
                    p.x = Math.max(60f, Math.min((md != null ? md.pixelW : 1600) - 60f, standX));
                    p.y = rt.actor.y;
                    return rt;
                }
                return null;
            }
            if (dist <= maxDist && Math.abs(rt.actor.x - p.x) <= maxRx && Math.abs(rt.actor.y - p.y) <= maxRy) {
                return rt;
            }
            return null;
        }
        return BossAiManager.findNearestAttackableBossInZone(z, p.x, p.y, maxRx, maxRy);
    }

    private static BossAiManager.BossRuntime resolveTargetBoss(ZoneInstance z, PlayerAccount p, int targetType, int targetId) {
        if (targetType == 1 && targetId > 0) {
            BossAiManager.BossRuntime rt = BossAiManager.findAttackableBossInZone(z, targetId);
            if (rt == null) return null;
            double dist = Math.hypot(rt.actor.x - p.x, rt.actor.y - p.y);
            return dist <= MAX_PLAYER_RANGED_DIST ? rt : null;
        }
        return BossAiManager.findNearestAttackableBossInZone(z, p.x, p.y, 480f, 340f);
    }

    private static long computeRawPlayerSkillDamage(PlayerAccount p, int dmgPct, boolean isCrit) {
        double raw = p.attack * (dmgPct / 100.0);
        if (isCrit) raw *= (1.0 + p.critDmgPct / 1000.0); // p.critDmgPct in 0.1% tenths (1000 = +100.0%, 1045 = +104.5%)
        if (p.dcttNextHitDouble) {
            raw *= 2.0;
            p.dcttNextHitDouble = false;
        }
        raw *= (0.95 + ThreadLocalRandom.current().nextDouble() * 0.10);
        return Math.max(1L, Math.round(raw));
    }

    private static float computeMaxSkillRangeX(PlayerAccount p, int skillId, int learnedLv) {
        if (skillId == 33 || skillId == 34 || skillId == 35) {
            // Chưởng (Kamejoko / Masenko / Antomic) ALWAYS has fixed constant 500px range across all levels!
            return 500f + 85f;
        }
        DataMain.SkillTemplateDef st = DataMain.SKILLS.get(skillId);
        DataMain.SkillLevelDef lvDef = st != null ? st.getLevel(Math.max(1, learnedLv)) : null;
        float defaultRad = (skillId == 41) ? 460f : ((skillId == 9 || skillId == 22) ? 440f
            : ((lvDef != null && lvDef.rangeX > 0f) ? lvDef.rangeX : ((WorldConfig.isPlayerMeleeSkill(skillId) || skillId == 6 || skillId == 40 || skillId == 44) ? 120f : 340f)));
        float customRad = DataMain.getSkillExtraRadiusPx(skillId, Math.max(1, learnedLv), -1f);
        float baseRad = customRad > 0f ? Math.max(defaultRad, customRad) : defaultRad;
        if (WorldConfig.isPlayerMeleeSkill(skillId) || skillId == 6 || skillId == 40 || skillId == 44) {
            return Math.min(240f, baseRad + (p.isMonkey ? 85f : 65f));
        }
        return Math.min(1180f, baseRad + 85f);
    }

    private static float computeMaxSkillRangeY(PlayerAccount p, int skillId, int learnedLv) {
        DataMain.SkillTemplateDef st = DataMain.SKILLS.get(skillId);
        DataMain.SkillLevelDef lvDef = st != null ? st.getLevel(Math.max(1, learnedLv)) : null;
        float customRad = DataMain.getSkillExtraRadiusPx(skillId, Math.max(1, learnedLv), -1f);
        if (customRad > 0f) {
            return Math.min(860f, customRad * 0.80f + 75f);
        }
        if (skillId == 47) return 380f; // Allow airborne #47 Trói onto ground targets!
        if (skillId == 27 || skillId == 41) return 350f;
        if (skillId == 9 || skillId == 22) return 340f;
        float base = (lvDef != null && lvDef.rangeY > 0f) ? lvDef.rangeY : ((WorldConfig.isPlayerMeleeSkill(skillId) || skillId == 6 || skillId == 40 || skillId == 44) ? 105f : 230f);
        if (WorldConfig.isPlayerMeleeSkill(skillId) || skillId == 6 || skillId == 40 || skillId == 44) {
            return base + (p.isMonkey ? 85f : 65f);
        }
        return Math.min(860f, Math.max(base, computeMaxSkillRangeX(p, skillId, learnedLv) * 0.72f) + 65f);
    }

    /**
     * Normal mobs patrol client-side (aay.java) within +-wanderRange around their spawn anchor (m.x, m.y).
     * Accounting for wanderRange prevents false range rejections (which caused the player to stall next to moving mobs!).
     */
    private static float getMobPatrolAllowanceX(LiveMob m) {
        if (m == null || m.isWorldBoss) return 0f;
        DataMain.MobTemplateDef tpl = DataMain.MOBS.get(m.templateId);
        int wr = (tpl != null) ? Math.max(0, tpl.wanderRange) : 160;
        return Math.min(380f, wr + 75f);
    }

    private static LiveMob resolveTargetMobInRange(ZoneInstance z, PlayerAccount p, int skillId, int learnedLv, int targetType, int targetId, boolean notifyOutOfRange) {
        float maxRx = computeMaxSkillRangeX(p, skillId, learnedLv);
        float maxRy = computeMaxSkillRangeY(p, skillId, learnedLv);
        float maxDist = computeMaxSkillDist(p, skillId, learnedLv);
        if (targetType == 0 && targetId > 0) {
            LiveMob m = z.findMob(targetId);
            if (m == null || m.hp <= 0) {
                return null;
            }
            float patrolAllowX = getMobPatrolAllowanceX(m);
            double effDx = Math.max(0.0, Math.abs(m.x - p.x) - patrolAllowX);
            double effDy = Math.max(0.0, Math.abs(m.y - p.y) - 75.0);
            double effDist = Math.hypot(effDx, effDy);
            if (WorldConfig.isPlayerMeleeSkill(skillId) || skillId == 6 || skillId == 40 || skillId == 44) {
                if ((effDx <= maxRx && effDy <= maxRy)
                        || (effDist <= MAX_PLAYER_MELEE_STEP_DIST && effDy <= 155.0)) {
                    return m;
                }
                return null;
            }
            if (effDist <= maxDist && effDx <= maxRx && effDy <= maxRy) {
                return m;
            }
            return null;
        }
        LiveMob best = null;
        double bestDist = Double.MAX_VALUE;
        for (LiveMob m : z.mobs) {
            if (m.hp <= 0) continue;
            float patrolAllowX = getMobPatrolAllowanceX(m);
            double effDx = Math.max(0.0, Math.abs(m.x - p.x) - patrolAllowX);
            double effDy = Math.max(0.0, Math.abs(m.y - p.y) - 75.0);
            if (effDx > maxRx || effDy > maxRy) continue;
            double d = Math.hypot(effDx, effDy);
            if (d <= maxDist && d < bestDist) {
                bestDist = d;
                best = m;
            }
        }
        return best;
    }

    private static LiveMob resolveTargetMob(ZoneInstance z, PlayerAccount p, int targetType, int targetId) {
        if (targetType == 0 && targetId > 0) {
            LiveMob m = z.findMob(targetId);
            if (m == null || m.hp <= 0) return null;
            float patrolAllowX = getMobPatrolAllowanceX(m);
            double effDx = Math.max(0.0, Math.abs(m.x - p.x) - patrolAllowX);
            double effDy = Math.max(0.0, Math.abs(m.y - p.y) - 75.0);
            return Math.hypot(effDx, effDy) <= MAX_PLAYER_RANGED_DIST + 45.0 ? m : null;
        }
        LiveMob best = null;
        double bestDist = MAX_PLAYER_RANGED_DIST + 45.0;
        for (LiveMob m : z.mobs) {
            if (m.hp <= 0) continue;
            float patrolAllowX = getMobPatrolAllowanceX(m);
            double effDx = Math.max(0.0, Math.abs(m.x - p.x) - patrolAllowX);
            double effDy = Math.max(0.0, Math.abs(m.y - p.y) - 75.0);
            double d = Math.hypot(effDx, effDy);
            if (d < bestDist) {
                bestDist = d;
                best = m;
            }
        }
        return best;
    }

    private static List<LiveMob> findMobsNear(ZoneInstance z, float cx, float cy, float radius) {
        List<LiveMob> list = new ArrayList<>();
        for (LiveMob m : z.mobs) {
            if (m.hp > 0 && Math.hypot(m.x - cx, m.y - cy) <= radius) list.add(m);
        }
        return list;
    }

    private static long applyMobDamage(ZoneInstance z, PlayerAccount p, LiveMob m, int dmgPct, boolean isCrit) {
        return applyMobDamage(z, p, m, dmgPct, isCrit, 0);
    }

    /**
     * Authentic NRO Mob.getTiemNangForPlayer (Mob.java:123..153):
     * Grants +Tiềm năng / +Sức mạnh on EVERY hit (including Người rơm #20 and Cọc gỗ #95),
     * scaled by damage dealt & level difference (+10%/lv against stronger mobs, -15%/lv if >3 levels below).
     */
    public static long computeNroHitTiemNangPublic(PlayerAccount p, LiveMob m, long dealt) {
        return computeNroHitTiemNang(p, m, dealt);
    }

    private static long computeNroHitTiemNang(PlayerAccount p, LiveMob m, long dealt) {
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
        if (p.bonusExpGoldPct > 0) {
            base = Math.round(base * (1.0 + p.bonusExpGoldPct / 100.0)); // #103 Linh hồn luyện tập (+5% TNSM & Vàng/viên)
        }
        long eliteMult = m.isWorldBoss ? 5L : (m.variantId == 2 ? 3L : (m.variantId == 1 ? 2L : 1L));
        return Math.max(5L, base * eliteMult);
    }

    public static void applyPlayerLeechOnHit(PlayerAccount p, long dealt) {
        if (p == null || p.isBoss || p.hp <= 0L || p.leechHpKiPct <= 0 || dealt <= 0L) return;
        long leechAmt = Math.max(1L, Math.round(dealt * (p.leechHpKiPct / 100.0)));
        long prevHp = p.hp;
        long prevMp = p.mp;
        p.hp = Math.min(p.maxHp, p.hp + Math.min(leechAmt, p.maxHp / 5L));
        p.mp = Math.min(p.maxMp, p.mp + Math.min(leechAmt, p.maxMp / 5L));
        if ((p.hp != prevHp || p.mp != prevMp) && p.conn != null) {
            PacketWriter.sendHpMpUpdate(p.conn, p);
        }
    }

    /**
     * Applies pure Equipment-based fixed damage (used by #9 Quả cầu kênh khi, #12 Tự phát nổ, #22 Makankosappo):
     * NEVER crits, NEVER consumes dcttNextHitDouble, and NEVER multiplies by Sôcôla or Thôi miên wake bonus!
     */
    private static long applyFixedEquipMobDamage(ZoneInstance z, PlayerAccount p, LiveMob m, long fixedDmg, int impactDropDelayMs) {
        if (m.hp <= 0) return 0L;
        long now = System.currentTimeMillis();
        long dmg = (m.templateId == 20) ? 1L : Math.max(1L, fixedDmg);

        if (now < m.sleepUntilMs) {
            m.sleepUntilMs = 0L;
            z.broadcast(80, out -> {
                out.writeByte(5);
                out.writeByte(1);
                out.writeInt(m.mobId);
                out.writeInt(0);
            });
            z.broadcast(18, out -> {
                out.writeInt(p.playerId);
                out.writeByte(42);
                out.writeByte(2);
                out.writeByte(0);
                out.writeInt(m.mobId);
            });
        }

        final long tnGain = computeNroHitTiemNang(p, m, dmg);
        if (m.templateId == 95) {
            m.hp = m.maxHp;
            if (impactDropDelayMs > 0) {
                schedule(() -> {
                    if (p.conn != null && p.conn.isConnected()) addPlayerExp(p, tnGain);
                }, impactDropDelayMs);
            } else {
                addPlayerExp(p, tnGain);
            }
            return dmg;
        }

        m.aggroPlayerId = p.playerId;
        m.aggroUntilMs = now + 20_000L;
        long actualDealtToMob = Math.min(m.hp, dmg);
        m.hp = Math.max(0L, m.hp - dmg);
        applyPlayerLeechOnHit(p, actualDealtToMob);

        if (impactDropDelayMs > 0) {
            schedule(() -> {
                if (p.conn != null && p.conn.isConnected()) addPlayerExp(p, tnGain);
            }, impactDropDelayMs);
        } else {
            addPlayerExp(p, tnGain);
        }

        if (m.hp <= 0L) {
            m.aggroPlayerId = -1;
            m.aggroUntilMs = 0L;
            m.bindUntilMs = 0L;
            releaseTroiOnTarget(z, (byte) 0, m.mobId);
            long extraWait = Math.max(0, impactDropDelayMs);
            m.respawnAtMs = now + extraWait + (m.templateId == 20 ? 3000L : 5000L);
            if (impactDropDelayMs > 0) {
                schedule(() -> InventoryDropManager.onMobKilled(z, p, m), impactDropDelayMs);
            } else {
                InventoryDropManager.onMobKilled(z, p, m);
            }
        }
        return dmg;
    }

    private static long applyMobDamage(ZoneInstance z, PlayerAccount p, LiveMob m, int dmgPct, boolean isCrit, int impactDropDelayMs) {
        if (m.hp <= 0) return 0L;
        long now = System.currentTimeMillis();
        long dmg;
        if (m.templateId == 20) {
            // Exact live setup102 behavior: Người rơm (10/10 HP) always takes 1 damage per hit!
            dmg = 1L;
        } else {
            double raw = p.attack * (dmgPct / 100.0);
            if (isCrit) raw *= (1.0 + p.critDmgPct / 1000.0);
            if (p.dcttNextHitDouble) {
                raw *= 2.0; // Dịch chuyển tức thời: +100% next hit damage!
                p.dcttNextHitDouble = false;
            }
            if (now < m.socolaUntilMs && m.socolaBonusPct > 0) {
                raw *= (1.0 + m.socolaBonusPct / 100.0); // Biến Sôcôla bonus damage!
            }
            if (now < m.sleepUntilMs) {
                int wakePct = Math.max(50, m.sleepWakeBonusPct);
                raw *= (1.0 + wakePct / 100.0); // Thôi miên wake-up strike +50%..+110% damage!
                m.sleepUntilMs = 0L;
                z.broadcast(80, out -> {
                    out.writeByte(5);
                    out.writeByte(1);
                    out.writeInt(m.mobId);
                    out.writeInt(0);
                });
                z.broadcast(18, out -> {
                    out.writeInt(p.playerId);
                    out.writeByte(42);
                    out.writeByte(2); // Wake up & clear NRO sleep Zzz
                    out.writeByte(0);
                    out.writeInt(m.mobId);
                });
            }
            raw *= (0.95 + ThreadLocalRandom.current().nextDouble() * 0.10);
            dmg = Math.max(1L, Math.round(raw));
        }

        final long tnGain = computeNroHitTiemNang(p, m, dmg);
        if (m.templateId == 95) {
            // Punching machine / Cọc gỗ (#95) measures damage AND grants NRO per-hit Tiềm năng ON IMPACT without dying!
            m.hp = m.maxHp;
            if (impactDropDelayMs > 0) {
                schedule(() -> {
                    if (p.conn != null && p.conn.isConnected()) addPlayerExp(p, tnGain);
                }, impactDropDelayMs);
            } else {
                addPlayerExp(p, tnGain);
            }
            return dmg;
        }

        // Provoke normal mob so it counter-attacks this attacker!
        m.aggroPlayerId = p.playerId;
        m.aggroUntilMs = now + 20_000L;

        long actualDealtToMob = Math.min(m.hp, dmg);
        m.hp = Math.max(0L, m.hp - dmg);
        applyPlayerLeechOnHit(p, actualDealtToMob);

        // Credit +Tiềm năng STRICTLY when the skill explodes/hits the target, NEVER while charging!
        if (impactDropDelayMs > 0) {
            schedule(() -> {
                if (p.conn != null && p.conn.isConnected()) addPlayerExp(p, tnGain);
            }, impactDropDelayMs);
        } else {
            addPlayerExp(p, tnGain);
        }

        if (m.hp <= 0L) {
            m.aggroPlayerId = -1;
            m.aggroUntilMs = 0L;
            m.bindUntilMs = 0L;
            releaseTroiOnTarget(z, (byte) 0, m.mobId);
            long extraWait = Math.max(0, impactDropDelayMs);
            m.respawnAtMs = now + extraWait + (m.templateId == 20 ? 3000L : 5000L);
            if (impactDropDelayMs > 0) {
                schedule(() -> InventoryDropManager.onMobKilled(z, p, m), impactDropDelayMs);
            } else {
                InventoryDropManager.onMobKilled(z, p, m);
            }
        }
        return dmg;
    }

    public static void addPlayerExp(PlayerAccount p, long gain) {
        p.ensureNroStatsMigrated();
        double itemExpMult = p.getItemExpMultiplier(System.currentTimeMillis());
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
                    PacketWriter.sendToast(p.conn, "Đang khai phá giới hạn Lv." + p.getNextLevelCap() + " (" + NpcTravelManager.formatRemainDuration(p.levelCapUnlockUntilMs - nowMs) + " online)!");
                } else {
                    PacketWriter.sendToast(p.conn, "Đã chạm giới hạn Lv." + effectiveCap + "! Hãy đến Đảo Guru (#4) gặp Quốc Vương Namek để mở giới hạn!");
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
                out.writeInt(p.skillPoints);
            });
            PacketWriter.sendFullMyPlayerRefresh(p.conn, p);
            PacketWriter.sendHpMpUpdate(p.conn, p);
        } else {
            PacketWriter.sendSkillPoints(p.conn, p);
        }
    }
}
