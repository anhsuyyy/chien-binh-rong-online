package tlr.server;

import java.util.*;

/**
 * Multi-wave, AoE, CC (#49), regen (#21), and shield (#48) Boss skill helpers extracted from BossSkillExecutor.
 */
final class BossSkillEffectsHelper {
    private BossSkillEffectsHelper() {}

    static void startBossRegen(GameWorld.ZoneInstance z, BossRuntime rt, long now) {
        DataMain.BossSkillConfig cfg21 = DataMain.getBossSkillConfig(21);
        int rawMs = Math.max(1000, Math.round(((cfg21 != null && cfg21.durationSec > 0f) ? cfg21.durationSec : 3.2f) * 1000f));
        final int durMs = (rawMs / 10) * 10 + 7;
        final int bossId;
        synchronized (BossAiManager.BOSS_LOCK) {
            rt.regenUntilMs = now + rawMs;
            rt.nextRegenTickMs = now + 800L;
            rt.castLockUntilMs = now + rawMs;
            bossId = rt.actor.playerId;
        }
        BossPacketBroadcaster.broadcastBossChat(z, bossId, "Tái tạo năng lượng!!");
        z.broadcast(18, out -> {
            out.writeInt(bossId);
            out.writeByte(21);
            out.writeByte(0);
            out.writeInt(durMs);
        });
    }

    static void activateBossShield(GameWorld.ZoneInstance z, BossRuntime rt, int shieldMs, long now) {
        final int effShieldMs = Math.max(1000, shieldMs);
        final int bossId;
        synchronized (BossAiManager.BOSS_LOCK) {
            rt.shieldUntilMs = now + effShieldMs;
            rt.castLockUntilMs = now + BossRuntime.tlrSkillCastLockMs(48);
            bossId = rt.actor.playerId;
        }
        BossPacketBroadcaster.broadcastBossChat(z, bossId, "Khiên năng lượng kích hoạt!!");
        z.broadcast(18, out -> {
            out.writeInt(bossId);
            out.writeByte(16);
            out.writeByte(0);
            out.writeInt(effShieldMs);
        });
    }

    static void castBossStun49(GameWorld.ZoneInstance z, BossAiManager.BossRuntime rt, long now) {
        DataMain.BossSkillConfig cfg49 = DataMain.getBossSkillConfig(49);
        final int stunMs = Math.max(500, Math.round(((cfg49 != null && cfg49.durationSec > 0f) ? cfg49.durationSec : 5.0f) * 1000f));
        DataMain.SkillTemplateDef st49 = DataMain.SKILLS.get(49);
        DataMain.SkillLevelDef lv49 = st49 != null ? st49.getLevel(1) : null;
        final float radPx = (lv49 != null && lv49.rangeX > 0f) ? lv49.rangeX : 380f;

        final int bossId;
        final float bossX, bossY;
        final String bossName;
        synchronized (BossAiManager.BOSS_LOCK) {
            bossId = rt.actor.playerId;
            bossX = rt.actor.x;
            bossY = rt.actor.y;
            bossName = rt.actor.name;
        }

        List<PlayerAccount> stunnedActors = new ArrayList<>();
        for (PlayerAccount pl : BossMovementAi.collectCombatantsForBoss(z, rt)) {
            if (Math.hypot(pl.x - bossX, pl.y - bossY) > radPx) continue;
            if (pl.shieldUntilMs > now || pl.isChargingBigSkill(now)
                    || (pl.petOwnerMaster == null && SurvivalPkGuardHelper.isReviveImmune(pl, now))) continue;
            if (pl.petOwnerMaster != null) {
                PlayerAccount master = pl.petOwnerMaster;
                synchronized (master) {
                    if (master.pet != null && master.pet.hp > 0L) {
                        master.pet.blindUntilMs = Math.max(master.pet.blindUntilMs, now + stunMs);
                        master.pet.clientStunLocked = true;
                        if (master.pet.ttnlUntilMs > 0L) {
                            master.pet.ttnlUntilMs = 0L;
                            final int pId = pl.playerId;
                            z.broadcast(18, out -> { out.writeInt(pId); out.writeByte(21); out.writeByte(1); });
                        }
                        stunnedActors.add(pl);
                    }
                }
            } else {
                int effStunMs = (int) ItemOptionDiversityHelper.reduceBlindDurationMs(pl, stunMs);
                pl.blindUntilMs = Math.max(pl.blindUntilMs, now + effStunMs);
                pl.clientStunLocked = true;
                if (pl.energyRecovUntilMs > 0L) GameWorld.cancelEnergyRecovery(pl);
                if (pl.holdingTroiUntilMs > 0L) GameWorld.releaseCasterTroi(pl);
                PetManager.onMasterAttackedByActor(z, pl, bossId, bossName, now);
                stunnedActors.add(pl);
            }
        }

        BossPacketBroadcaster.broadcastBossChat(z, bossId, "Thái Dương Hạ San!!");
        z.broadcast(18, out -> {
            out.writeInt(bossId);
            out.writeByte(3);
            out.writeByte(stunnedActors.size());
            for (PlayerAccount sp : stunnedActors) {
                int effMs = (sp.petOwnerMaster == null) ? (int) ItemOptionDiversityHelper.reduceBlindDurationMs(sp, stunMs) : stunMs;
                out.writeInt(sp.playerId);
                out.writeInt(effMs);
            }
            out.writeByte(0);
        });
        for (PlayerAccount sp : stunnedActors) {
            final int spId = sp.playerId;
            final int effMs = (sp.petOwnerMaster == null) ? (int) ItemOptionDiversityHelper.reduceBlindDurationMs(sp, stunMs) : stunMs;
            z.broadcast(79, out -> { out.writeByte(12); out.writeInt(spId); out.writeBoolean(true); });
            z.broadcast(80, out -> { out.writeByte(4); out.writeByte(0); out.writeInt(spId); out.writeInt(effMs); });
            z.broadcast(92, out -> { out.writeByte(98); out.writeInt(spId); out.writeInt(effMs); out.writeBoolean(true); });
            if (sp.petOwnerMaster == null) PacketWriter.sendHudBuffTimers(sp);
        }
    }

    static void castMultiVolley23(GameWorld.ZoneInstance z, BossAiManager.BossRuntime rt, int bossId, int victimId, int dmgPercent) {
        int perVolleyPct = Math.max(15, (int) Math.round(dmgPercent / 6.0));
        for (int hit = 0; hit < 6; hit++) {
            final byte hitIdx = (byte) hit;
            GameWorld.schedule(() -> {
                PlayerAccount curVic = BossMovementAi.findCombatantInZone(z, victimId);
                if (!isBossAliveInZone(rt, z) || curVic == null || curVic.hp <= 0L) return;
                long[] res = BossSkillExecutor.computeBossHitDamage(rt, curVic, perVolleyPct, false);
                long dealt = res[0];
                byte crit = (byte) res[1];
                BossSkillExecutor.applyCommittedDamageToPlayer(z, rt, curVic, dealt, 220, res[2] == 1L);
                z.broadcast(18, out -> {
                    out.writeInt(bossId); out.writeByte(23); out.writeByte(1);
                    out.writeInt(victimId); out.writeLong(dealt); out.writeByte(crit); out.writeByte(hitIdx);
                });
            }, hit * 45L);
        }
    }

    static void castMultiShotDirect(
        GameWorld.ZoneInstance z, BossAiManager.BossRuntime rt, int bossId, int victimId,
        int skillId, int count, int perShotPct, long intervalMs, int syncDelayMs
    ) {
        for (int idx = 0; idx < count; idx++) {
            GameWorld.schedule(() -> {
                PlayerAccount curVic = BossMovementAi.findCombatantInZone(z, victimId);
                if (!isBossAliveInZone(rt, z) || curVic == null || curVic.hp <= 0L) return;
                long[] res = BossSkillExecutor.computeBossHitDamage(rt, curVic, perShotPct, false);
                BossSkillExecutor.applyCommittedDamageToPlayer(z, rt, curVic, res[0], syncDelayMs, res[2] == 1L);
                z.broadcast(18, out -> {
                    out.writeInt(bossId); out.writeByte(skillId); out.writeByte(1); out.writeInt(victimId);
                    out.writeByte(0); out.writeByte(1); out.writeInt(victimId); out.writeLong(res[0]); out.writeByte((byte) res[1]);
                });
            }, idx * intervalMs);
        }
    }

    static void castExplosiveWave19(GameWorld.ZoneInstance z, BossAiManager.BossRuntime rt, int bossId, int dmgPercent) {
        z.broadcast(18, out -> { out.writeInt(bossId); out.writeByte(19); out.writeByte(0); });
        GameWorld.schedule(() -> {
            float bx, by;
            synchronized (BossAiManager.BOSS_LOCK) {
                if (rt.actor.hp <= 0L || GameWorld.getZone(rt.actor.mapId, rt.actor.zoneId) != z) return;
                bx = rt.actor.x;
                by = rt.actor.y;
            }
            long hitNow = System.currentTimeMillis();
            List<long[]> playerHits = new ArrayList<>();
            for (PlayerAccount pl : BossMovementAi.collectCombatantsForBoss(z, rt)) {
                if (pl.petOwnerMaster == null && SurvivalPkGuardHelper.isReviveImmune(pl, hitNow)) continue;
                if (Math.hypot(pl.x - bx, pl.y - by) <= 420.0) {
                    long[] res = BossSkillExecutor.computeBossHitDamage(rt, pl, dmgPercent, false);
                    BossSkillExecutor.applyCommittedDamageToPlayer(z, rt, pl, res[0], 180, res[2] == 1L);
                    playerHits.add(new long[]{pl.playerId, res[0], res[1]});
                }
            }
            z.broadcast(18, out -> {
                out.writeInt(bossId); out.writeByte(19); out.writeByte(1); out.writeByte(0);
                out.writeByte(playerHits.size());
                for (long[] h : playerHits) { out.writeInt((int) h[0]); out.writeLong(h[1]); out.writeByte((byte) h[2]); }
            });
        }, 600);
    }

    static void castEnergyWaves20(GameWorld.ZoneInstance z, BossAiManager.BossRuntime rt, int bossId, int dmgPercent) {
        final int totalMs = 1750;
        z.broadcast(18, out -> { out.writeInt(bossId); out.writeByte(20); out.writeByte(0); out.writeInt(totalMs); });
        int perWavePct = Math.max(25, (int) Math.round(dmgPercent / 3.0));
        for (int w = 0; w < 3; w++) {
            GameWorld.schedule(() -> {
                float bx, by;
                synchronized (BossAiManager.BOSS_LOCK) {
                    if (rt.actor.hp <= 0L || GameWorld.getZone(rt.actor.mapId, rt.actor.zoneId) != z) return;
                    bx = rt.actor.x;
                    by = rt.actor.y;
                }
                long hitNow = System.currentTimeMillis();
                List<long[]> playerHits = new ArrayList<>();
                for (PlayerAccount pl : BossMovementAi.collectCombatantsForBoss(z, rt)) {
                    if (pl.petOwnerMaster == null && SurvivalPkGuardHelper.isReviveImmune(pl, hitNow)) continue;
                    if (Math.hypot(pl.x - bx, pl.y - by) <= 460.0) {
                        long[] res = BossSkillExecutor.computeBossHitDamage(rt, pl, perWavePct, false);
                        BossSkillExecutor.applyCommittedDamageToPlayer(z, rt, pl, res[0], 200, res[2] == 1L);
                        playerHits.add(new long[]{pl.playerId, res[0], res[1]});
                    }
                }
                if (!playerHits.isEmpty()) {
                    z.broadcast(18, out -> {
                        out.writeInt(bossId); out.writeByte(20); out.writeByte(1); out.writeByte(0);
                        out.writeByte(playerHits.size());
                        for (long[] h : playerHits) { out.writeInt((int) h[0]); out.writeLong(h[1]); out.writeByte((byte) h[2]); }
                    });
                }
            }, 280L + w * 480L);
        }
        GameWorld.schedule(() -> z.broadcast(18, out -> {
            out.writeInt(bossId); out.writeByte(20); out.writeByte(2);
        }), totalMs);
    }

    static boolean isBossAliveInZone(BossRuntime rt, GameWorld.ZoneInstance z) {
        synchronized (BossAiManager.BOSS_LOCK) {
            return rt.actor.hp > 0L && GameWorld.getZone(rt.actor.mapId, rt.actor.zoneId) == z;
        }
    }
}
