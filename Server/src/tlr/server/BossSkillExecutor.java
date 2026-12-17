package tlr.server;

import java.util.concurrent.ThreadLocalRandom;

/**
 * Executes the 19 Boss-exclusive skills (no dead case 9 / case 22), Boss damage formula,
 * and committed damage application onto Players & Disciples.
 */
final class BossSkillExecutor {
    private BossSkillExecutor() {}

    /** Balanced Boss damage formula (fixed skill %, 1.35x crit, +15% Kaioken, Shield -1 & >1.0x MaxHP shatter). */
    static long[] computeBossHitDamage(
        BossAiManager.BossRuntime rt, PlayerAccount victim, int skillDmgPercent, boolean ignoreDefense
    ) {
        return computeBossHitDamage(rt, victim, skillDmgPercent, ignoreDefense ? 100 : 0);
    }

    static long[] computeBossHitDamage(
        BossAiManager.BossRuntime rt, PlayerAccount victim, int skillDmgPercent, int armorPiercePct
    ) {
        long now = System.currentTimeMillis();
        if (SurvivalPkGuardHelper.isReviveImmune(victim, now)) {
            return new long[]{0L, 0L, 0L};
        }
        if (victim.petOwnerMaster != null && PetNroParityHelper.isMasterInSoloMode(GameWorld.getZone(victim.mapId, victim.zoneId), victim.petOwnerMaster, now)) {
            return new long[]{0L, 0L, 0L};
        }
        int clampedPierce = Math.max(0, Math.min(100, armorPiercePct));
        if (clampedPierce < 100 && victim.dodgePct > 0 && ThreadLocalRandom.current().nextInt(100) < victim.dodgePct) {
            return new long[]{0L, 0L, 0L};
        }
        double base;
        synchronized (BossAiManager.BOSS_LOCK) {
            base = rt.currentDame * (skillDmgPercent / 100.0);
            if (rt.berserkActive && rt.spec.berserkBonusDmgPct > 0) {
                base *= (1.0 + rt.spec.berserkBonusDmgPct / 100.0);
            }
            if (now < rt.kaiokenUntilMs) {
                base *= 1.15;
            }
        }
        boolean isCrit = ThreadLocalRandom.current().nextInt(100) < 8;
        if (isCrit) base *= 1.35;
        base *= (0.96 + ThreadLocalRandom.current().nextDouble() * 0.08);
        long raw = Math.max(1L, Math.round(base));
        GameWorld.ZoneInstance vz = (victim.currentZone != null && victim.currentZone.mapId == victim.mapId && victim.currentZone.zoneId == victim.zoneId)
            ? victim.currentZone : (GameWorld.ZONES != null ? GameWorld.getZone(victim.mapId, victim.zoneId) : null);
        long totalDef = Math.max(0L, victim.defense)
            + (victim.petOwnerMaster == null ? ItemOptionDiversityHelper.getClanProximityDefBonus(vz, victim) : 0L);
        long def = totalDef * (100L - clampedPierce) / 100L;
        long dealt = Math.max(1L, raw - def);
        int itemDrPct = victim.getItemDamageReductionPct(now);
        if (itemDrPct > 0) {
            dealt = Math.max(1L, Math.round(dealt * (100 - itemDrPct) / 100.0));
        }
        dealt = ItemOptionDiversityHelper.applyCritDmgTakenReduction(victim, dealt, isCrit);

        if (victim.shieldUntilMs > now) {
            if (dealt > victim.maxHp) {
                if (victim.petOwnerMaster != null && victim.petOwnerMaster.pet != null) {
                    synchronized (victim.petOwnerMaster.pet) {
                        victim.petOwnerMaster.pet.shieldUntilMs = 0L;
                        victim.shieldUntilMs = 0L;
                    }
                } else {
                    victim.shieldUntilMs = 0L;
                }
                if (vz != null) {
                    final int vid = victim.playerId;
                    vz.broadcast(18, out -> { out.writeInt(vid); out.writeByte(16); out.writeByte(1); });
                }
                if (victim.petOwnerMaster == null) {
                    PacketWriter.sendHudBuffTimers(victim);
                    if (victim.conn != null) {
                        PacketWriter.sendToast(victim.conn, "Khiên năng lượng đã vỡ vì sát thương vượt quá 100% HP tối đa!");
                    }
                }
            }
            return new long[]{1L, 0L, 1L};
        }
        return new long[]{dealt, isCrit ? 1L : 0L, 0L};
    }

    static void applyCommittedDamageToPlayer(
        GameWorld.ZoneInstance z, BossAiManager.BossRuntime rt, PlayerAccount victim,
        long dealt, int syncDelayMs, boolean shieldAbsorbed
    ) {
        if (victim == null || victim.hp <= 0L || dealt <= 0L) return;
        if (victim.petOwnerMaster == null && SurvivalPkGuardHelper.isReviveImmune(victim, System.currentTimeMillis())) return;
        if (victim.petOwnerMaster != null) {
            long prevBossHp;
            synchronized (BossAiManager.BOSS_LOCK) {
                prevBossHp = rt.actor.hp;
            }
            boolean petDied = PetManager.applyBossSkillDamageToPet(z, victim.petOwnerMaster, rt, dealt, System.currentTimeMillis(), shieldAbsorbed);
            synchronized (BossAiManager.BOSS_LOCK) {
                if (rt.actor.hp != prevBossHp) {
                    BossPacketBroadcaster.broadcastBossHpUpdate(z, rt);
                }
                if (petDied && rt.targetPlayerId == victim.playerId) {
                    rt.targetPlayerId = 0;
                }
            }
            return;
        }

        int bossId;
        String bossName;
        int burnKiPct;
        int bossLevel;
        synchronized (BossAiManager.BOSS_LOCK) {
            bossId = rt.actor.playerId;
            bossName = rt.actor.name;
            burnKiPct = rt.spec.burnKiPct;
            bossLevel = rt.spec.level;
        }

        if (shieldAbsorbed || (dealt == 1L && victim.shieldUntilMs > System.currentTimeMillis())) {
            victim.hp = Math.max(1L, victim.hp - 1L);
        } else {
            victim.hp = Math.max(0L, victim.hp - dealt);
            ItemOptionDiversityHelper.applyAbsorbDmgToKi(victim, dealt);
            if (burnKiPct > 0 && victim.hp > 0L) {
                long kiBurn = Math.max(1L, (victim.maxMp * burnKiPct) / 100L);
                victim.mp = Math.max(0L, victim.mp - kiBurn);
            }
            if (victim.reflectPct > 0 && dealt > 1L) {
                synchronized (BossAiManager.BOSS_LOCK) {
                    if (rt.actor.hp > 1L) {
                        long refl = Math.max(1L, (dealt * victim.reflectPct) / 100L);
                        rt.actor.hp = Math.max(1L, rt.actor.hp - refl);
                        BossPacketBroadcaster.broadcastBossHpUpdate(z, rt);
                    }
                }
            }
        }
        final boolean died = (victim.hp <= 0L);
        if (died) {
            synchronized (BossAiManager.BOSS_LOCK) {
                if (rt.targetPlayerId == victim.playerId) rt.targetPlayerId = 0;
                if (rt.isPrivateDuel() && !rt.isArenaBoss && victim.playerId == rt.duelOwnerPlayerId) {
                    PrivateDuelBossManager.despawnPrivateDuelLocked(z, rt, null);
                }
            }
            XaydaSkillExecutor.clearMonkeyOnDeathIfActive(victim);
            GameWorld.clearMonkeyAndMobMeOnDeath(z, victim);
        } else {
            PetManager.onMasterAttackedByActor(z, victim, bossId, bossName, System.currentTimeMillis());
        }
        PacketWriter.syncPlayerHpMpToZone(victim);
        final int finalBossId = bossId;
        final int finalBossLv = bossLevel;
        GameWorld.schedule(() -> {
            if (victim.conn != null && victim.conn.isConnected()) {
                PacketWriter.sendHpMpUpdate(victim.conn, victim);
                if (died && victim.hp <= 0L) {
                    if (finalBossLv >= 70 && ThreadLocalRandom.current().nextInt(100) < 45) {
                        BossPacketBroadcaster.broadcastBossChat(z, finalBossId, "Hahaha! Quá yếu ớt, về luyện tập thêm đi!");
                    }
                    PacketWriter.send(victim.conn, 30, out -> {
                        out.writeByte(1);
                        out.writeUTF(BossRuntime.DEATH_POPUP_TEXT);
                    });
                }
            }
        }, Math.max(180, syncDelayMs));
    }

    /** Executes any of the 19 Boss-exclusive skills outside BOSS_LOCK to avoid lock nesting with PetManager. */
    static void executeBossCharacterSkill(
        GameWorld.ZoneInstance z, BossAiManager.BossRuntime rt, PlayerAccount victim,
        BossRuntime.BossSkillSlot slot, long now
    ) {
        if (victim.petOwnerMaster != null && PetNroParityHelper.isMasterInSoloMode(z, victim.petOwnerMaster, now)) return;
        int sid = slot.skillId;
        if (sid != 6 && sid != 21 && sid != 48 && victim.petOwnerMaster == null && SurvivalPkGuardHelper.isReviveImmune(victim, now)) return;
        int victimId = victim.playerId;
        final int bossId;
        final String bossName;
        synchronized (BossAiManager.BOSS_LOCK) {
            bossId = rt.actor.playerId;
            bossName = rt.actor.name;
            rt.castLockUntilMs = now + slot.castLockMs;
        }
        if (sid != 6 && sid != 21 && sid != 48 && victim.petOwnerMaster == null) {
            PetManager.onMasterAttackedByActor(z, victim, bossId, bossName, now);
        }

        switch (sid) {
            case 6: {
                DataMain.BossSkillConfig cfg6 = DataMain.getBossSkillConfig(6);
                final int kaioDurMs = Math.max(1000, Math.round(((cfg6 != null && cfg6.durationSec > 0f) ? cfg6.durationSec : 8.0f) * 1000f));
                synchronized (BossAiManager.BOSS_LOCK) {
                    rt.kaiokenUntilMs = now + kaioDurMs;
                }
                BossPacketBroadcaster.broadcastBossChat(z, bossId, "Kaioken!!");
                z.broadcast(18, out -> { out.writeInt(bossId); out.writeByte(6); out.writeByte(0); out.writeInt(kaioDurMs); });
                break;
            }
            case 21:
                BossSkillEffectsHelper.startBossRegen(z, rt, now);
                synchronized (BossAiManager.BOSS_LOCK) {
                    if (rt.isBaseBroly && rt.currentPhaseIdx == 0) BossDamagePassiveHandler.growBrolyPowerLocked(z, rt, 10, now);
                }
                break;
            case 48: {
                DataMain.BossSkillConfig cfg48 = DataMain.getBossSkillConfig(48);
                int shieldMs = Math.max(1000, Math.round(((cfg48 != null && cfg48.durationSec > 0f) ? cfg48.durationSec : 10.0f) * 1000f));
                BossSkillEffectsHelper.activateBossShield(z, rt, shieldMs, now);
                break;
            }
            case 49:
                BossSkillEffectsHelper.castBossStun49(z, rt, now);
                break;
            case 23:
                BossSkillEffectsHelper.castMultiVolley23(z, rt, bossId, victimId, slot.dmgPercent);
                break;
            case 15:
                BossSkillEffectsHelper.castMultiShotDirect(z, rt, bossId, victimId, 15, 5, Math.max(18, (int) Math.round(slot.dmgPercent / 5.0)), 150L, 540);
                break;
            case 13:
                BossSkillEffectsHelper.castMultiShotDirect(z, rt, bossId, victimId, 13, 2, Math.max(35, (int) Math.round(slot.dmgPercent / 2.0)), 80L, 520);
                break;
            case 5: {
                z.broadcast(18, out -> {
                    out.writeInt(bossId); out.writeByte(5); out.writeByte(0); out.writeByte(1); out.writeInt(victimId); out.writeInt(500);
                });
                GameWorld.schedule(() -> {
                    if (!BossSkillEffectsHelper.isBossAliveInZone(rt, z)) return;
                    PlayerAccount curVic = BossMovementAi.findCombatantInZone(z, victimId);
                    if (curVic == null || curVic.hp <= 0L) {
                        z.broadcast(18, out -> { out.writeInt(bossId); out.writeByte(5); out.writeByte(2); });
                        return;
                    }
                    long[] res = computeBossHitDamage(rt, curVic, slot.dmgPercent, 50);
                    applyCommittedDamageToPlayer(z, rt, curVic, res[0], 280, res[2] == 1L);
                    z.broadcast(18, out -> {
                        out.writeInt(bossId); out.writeByte(5); out.writeByte(1); out.writeByte(1); out.writeInt(victimId); out.writeLong(res[0]);
                    });
                    GameWorld.schedule(() -> z.broadcast(18, out -> { out.writeInt(bossId); out.writeByte(5); out.writeByte(2); }), 420);
                }, 500);
                break;
            }
            case 25: {
                z.broadcast(18, out -> {
                    out.writeInt(bossId); out.writeByte(25); out.writeByte(0); out.writeByte(1); out.writeInt(victimId); out.writeInt(520);
                });
                GameWorld.schedule(() -> {
                    if (!BossSkillEffectsHelper.isBossAliveInZone(rt, z)) return;
                    PlayerAccount curVic = BossMovementAi.findCombatantInZone(z, victimId);
                    if (curVic != null && curVic.hp > 0L) {
                        long[] res = computeBossHitDamage(rt, curVic, slot.dmgPercent, 50);
                        applyCommittedDamageToPlayer(z, rt, curVic, res[0], 220, res[2] == 1L);
                        z.broadcast(18, out -> {
                            out.writeInt(bossId); out.writeByte(25); out.writeByte(2); out.writeByte(1); out.writeInt(victimId); out.writeLong(res[0]);
                        });
                    }
                    GameWorld.schedule(() -> z.broadcast(18, out -> { out.writeInt(bossId); out.writeByte(25); out.writeByte(1); }), 220);
                }, 520);
                break;
            }
            case 19:
                BossSkillEffectsHelper.castExplosiveWave19(z, rt, bossId, slot.dmgPercent);
                break;
            case 20:
                BossSkillEffectsHelper.castEnergyWaves20(z, rt, bossId, slot.dmgPercent);
                break;
            default: {
                final int cmdSkill = (sid == 2 || sid == 8 || sid == 10 || sid == 11 || sid == 14 || sid == 17 || sid == 26) ? sid : 1;
                if (cmdSkill == 1) {
                    synchronized (BossAiManager.BOSS_LOCK) {
                        if (Math.abs(victim.x - rt.actor.x) > BossRuntime.BOSS_MELEE_RANGE_X + 14.0
                            || Math.abs(victim.y - rt.actor.y) > BossRuntime.BOSS_MELEE_RANGE_Y + 18.0) {
                            rt.castLockUntilMs = now;
                            return;
                        }
                    }
                }
                int syncDelay = (cmdSkill == 1) ? 220 : 480;
                long[] res = computeBossHitDamage(rt, victim, slot.dmgPercent, false);
                applyCommittedDamageToPlayer(z, rt, victim, res[0], syncDelay, res[2] == 1L);
                z.broadcast(18, out -> {
                    out.writeInt(bossId); out.writeByte(cmdSkill); out.writeByte(1); out.writeInt(victimId);
                    out.writeByte(0); out.writeByte(1); out.writeInt(victimId); out.writeLong(res[0]); out.writeByte((byte) res[1]);
                });
                break;
            }
        }
    }
}
