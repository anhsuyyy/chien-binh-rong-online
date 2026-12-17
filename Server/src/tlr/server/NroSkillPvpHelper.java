package tlr.server;

import java.util.*;
import java.util.concurrent.ThreadLocalRandom;

import static tlr.server.CombatDamageEngine.*;
import static tlr.server.GameWorld.*;

/**
 * Hỗ trợ PvP chuẩn NRO cho bộ 8 kỹ năng đầu (#3, #9, #12, #22, #42, #43 MobMe, #45, #46, #47)
 * và quy đổi chí mạng / sát thương MobMe dùng chung giữa các Executor.
 */
public final class NroSkillPvpHelper {
    private NroSkillPvpHelper() {}

    /** Sát thương đệ tử trứng MobMe (#43) Lv.1..7: 30% -> 90% SĐ (20 + lv*10). */
    public static int getMobMeDamagePct(int mobMeLevel) {
        int lv = Math.max(1, Math.min(7, mobMeLevel));
        return DataMain.getSkillExtraEffectPct(43, lv, 20 + lv * 10);
    }

    /** Tính chí mạng chuẩn cho đòn đánh người chơi (tiêu thụ #41 DCTT + ép 100% Crit khi mục tiêu đang bị Trói #47). */
    public static boolean rollPlayerSkillCrit(PlayerAccount p, long targetBindUntilMs, long now) {
        boolean dcttCrit = (p != null) && p.consumeDcttNextHitCrit();
        boolean boundCrit = (now < targetBindUntilMs);
        return dcttCrit || boundCrit || (p != null && ThreadLocalRandom.current().nextInt(1000) < p.crit);
    }

    /** Kiểm tra quan hệ thù địch PK (kể cả khi một bên đang gục HP <= 0 để chặn Trị thương/Huýt sáo nhầm địch). */
    public static boolean isHostilePk(PlayerAccount a, PlayerAccount b, long now) {
        if (a == null || b == null || a.playerId == b.playerId) return false;
        if (b.isBoss || b.playerId <= 0 || b.playerId >= 100_000) return true;
        if (FeatureFlags.ENABLE_MARTIAL_ARTS_ARENA
                && (MartialArtsArenaManager.isPlayerInArena(a.playerId) || MartialArtsArenaManager.isPlayerInArena(b.playerId))) return false;
        if (SurvivalPkGuardHelper.isReviveImmune(b, now)) return false;
        if (FeatureFlags.ENABLE_PVP_DUEL) {
            if (PlayerPvpDuelManager.areDuelOpponents(a.playerId, b.playerId)) return true;
            if (PlayerPvpDuelManager.isInActiveDuel(a.playerId) || PlayerPvpDuelManager.isInActiveDuel(b.playerId)) return false;
        }
        if (SurvivalPkGuardHelper.isPkSafeMap(a.mapId) || SurvivalPkGuardHelper.isPkSafeMap(b.mapId)) return false;
        if (FeatureFlags.ENABLE_CLAN_SYSTEM && ClanPartyFarmService.isSameClanAlly(a, b)) return false;
        if (FeatureFlags.ENABLE_PARTY_TEAM && PartyTeamManager.areSameParty(a.playerId, b.playerId)
                && a.pkType != 3 && b.pkType != 3) return false;
        if (NroPkFlagHelper.canFlagsAttack(a.mapId, a.pkType, b.pkType)) return true;
        if (a.pkType == 0 || b.pkType == 0) return false;
        if (a.lastPvpAttackerId == b.playerId && now < a.lastPvpAttackedUntilMs) return true;
        return b.lastPvpAttackerId == a.playerId && now < b.lastPvpAttackedUntilMs;
    }

    /** Chặn di chuyển cmd=82 khi dính CC; gửi snap authoritative (chống flood 250ms) nếu lệch > 48px. */
    public static boolean rejectMoveWhileCc(PlayerAccount p, float px, float py, long now) {
        if (p == null || !p.isCrowdControlled(now)) return false;
        if (p.conn != null && Math.hypot(px - p.x, py - p.y) > 48.0
                && TerrainAntiUndergroundGuard.allowRescueBroadcast(p.playerId, now)) {
            PacketWriter.send(p.conn, 16, out -> {
                out.writeInt(p.playerId);
                out.writeFloat(p.x);
                out.writeFloat(p.y);
            });
            PacketWriter.send(p.conn, 82, out -> {
                out.writeInt(p.playerId);
                out.writeFloat(p.x);
                out.writeFloat(p.y);
                out.writeBoolean(p.isFlying);
                out.writeBoolean(false);
            });
        }
        return true;
    }

    /** Kiểm tra trước khi trừ KI/CD: từ chối #47 Trói nếu mục tiêu PvP đang tụ QCKK / Makankosappo / Tự phát nổ. */
    public static boolean rejectTroiOnChargingTarget(ZoneInstance z, PlayerAccount caster, int learnedLv,
                                                     int targetType, int targetId, long now) {
        if (z == null || caster == null || targetType != 1) return false;
        BossAiManager.BossRuntime bossTarget = resolveTargetBossInRange(z, caster, 47, learnedLv, targetType, targetId);
        if (bossTarget != null) return false;
        PlayerAccount pvpTarget = resolveTargetPvpPlayerInRange(z, caster, 47, learnedLv, targetType, targetId, now);
        if (pvpTarget != null && pvpTarget.isChargingBigSkill(now)) {
            if (caster.conn != null) PacketWriter.sendToast(caster.conn, "Không thể trói mục tiêu đang tụ năng lượng!");
            return true;
        }
        return false;
    }

    /** Ngắt kênh hồi phục (#37) và dây Trói (#47) khi người chơi trúng khống chế PvP. */
    public static void applyPvpCcCleanup(ZoneInstance z, PlayerAccount victim) {
        if (victim == null) return;
        if (victim.energyRecovUntilMs > 0L) {
            cancelEnergyRecovery(victim);
        }
        if (victim.holdingTroiUntilMs > 0L) {
            releaseCasterTroi(victim);
        }
    }

    /** #3 Thái Dương Hạ San PvP: làm choáng người chơi hợp lệ (tôn trọng Khiên NL #16). */
    public static List<PlayerAccount> applyPvpTaiyokenBlind(ZoneInstance z, PlayerAccount caster,
                                                             float radius, int blindMs, long now) {
        List<PlayerAccount> hitPlayers = new ArrayList<>();
        if (z == null || caster == null) return hitPlayers;
        for (PlayerAccount pl : z.players) {
            if (!CombatDamageEngine.canPlayerAttackPlayer(caster, pl, now)) continue;
            if (Math.hypot(pl.x - caster.x, pl.y - caster.y) <= radius
                    && now >= pl.shieldUntilMs && !pl.isChargingBigSkill(now)) {
                pl.blindUntilMs = Math.max(pl.blindUntilMs, now + ItemOptionDiversityHelper.reduceBlindDurationMs(pl, blindMs));
                pl.clientStunLocked = true;
                applyPvpCcCleanup(z, pl);
                hitPlayers.add(pl);
            }
            if (FeatureFlags.ENABLE_PETS && PetZoneSyncService.isPetVisibleInWorld(pl) && pl.pet.hp > 0L
                    && !PetNroParityHelper.isMasterInSoloMode(z, pl, now)
                    && now >= pl.pet.shieldUntilMs && Math.hypot(pl.pet.x - caster.x, pl.pet.y - caster.y) <= radius) {
                synchronized (pl) {
                    if (PetZoneSyncService.isPetVisibleInWorld(pl) && pl.pet.hp > 0L && now >= pl.pet.shieldUntilMs) {
                        pl.pet.blindUntilMs = Math.max(pl.pet.blindUntilMs, now + blindMs);
                        pl.pet.clientStunLocked = true;
                        if (pl.pet.ttnlUntilMs > 0L) {
                            pl.pet.ttnlUntilMs = 0L;
                            final int pId = -Math.abs(pl.playerId);
                            z.broadcast(18, out -> { out.writeInt(pId); out.writeByte(21); out.writeByte(1); });
                        }
                        PlayerAccount petComb = PetCombatDamageHandler.buildLivePetCombatant(pl);
                        if (petComb != null) hitPlayers.add(petComb);
                    }
                }
            }
        }
        return hitPlayers;
    }

    /** Phát đủ gói hiệu ứng choáng #3 lên các nạn nhân PvP sau khi đã broadcast danh sách cmd=18 byte 3. */
    public static void broadcastPvpTaiyokenEffects(ZoneInstance z, PlayerAccount caster,
                                                   List<PlayerAccount> hitPlayers, int blindMs, long now) {
        if (z == null || hitPlayers == null) return;
        for (PlayerAccount sp : hitPlayers) {
            final int spId = sp.playerId;
            final int effMs = (sp.petOwnerMaster == null)
                ? (int) ItemOptionDiversityHelper.reduceBlindDurationMs(sp, blindMs) : blindMs;
            z.broadcast(79, out -> {
                out.writeByte(12);
                out.writeInt(spId);
                out.writeBoolean(true);
            });
            z.broadcast(80, out -> {
                out.writeByte(0);
                out.writeByte(0);
                out.writeInt(spId);
                out.writeInt(effMs);
            });
            z.broadcast(80, out -> {
                out.writeByte(4);
                out.writeByte(0);
                out.writeInt(spId);
                out.writeInt(effMs);
            });
            z.broadcast(92, out -> {
                out.writeByte(98);
                out.writeInt(spId);
                out.writeInt(effMs);
                out.writeBoolean(true);
            });
            if (sp.petOwnerMaster == null) {
                if (caster != null) PetManager.onMasterAttackedByActor(z, sp, caster.playerId, caster.name, now);
                PacketWriter.sendHudBuffTimers(sp);
            }
        }
    }

    /** #9 QCKK: tổng 10% Max HP của mọi quái thường (trừ Boss & Cọc gỗ #95) và người chơi đang sống trong khu. */
    public static long computeQckkZoneHpBonus(ZoneInstance z) {
        if (z == null) return 0L;
        long bonus = 0L;
        for (LiveMob hm : z.mobs) {
            if (hm != null && !hm.isWorldBoss && hm.templateId != 95 && hm.hp > 0L) {
                bonus += hm.maxHp / 10L;
            }
        }
        for (PlayerAccount pl : z.players) {
            if (pl != null && !pl.isBoss && pl.hp > 0L) {
                bonus += pl.maxHp / 10L;
            }
        }
        return bonus;
    }

    /** #9 QCKK PvP: nổ xuyên giáp vào mục tiêu PvP chính + địch PvP trong bán kính aoeRadius (tôn trọng Khiên NL). */
    public static void applyQckkPvpBlast(ZoneInstance z, PlayerAccount caster, PlayerAccount pvpPrimary,
                                         float cx, float cy, float aoeRadius, long fixedDmg,
                                         int flightImpactMs, long nowThrow, Map<Integer, Long> playerDmgs) {
        if (z == null || caster == null) return;
        for (PlayerAccount pl : z.players) {
            if (!CombatDamageEngine.canPlayerAttackPlayer(caster, pl, nowThrow)) continue;
            boolean isPrim = (pvpPrimary != null && pl.playerId == pvpPrimary.playerId);
            if (!isPrim && Math.hypot(pl.x - cx, pl.y - cy) > aoeRadius) continue;
            long dealt = applyActorHitToPlayer(z, caster.playerId, caster.name, pl, fixedDmg, false, flightImpactMs, nowThrow, true, true);
            if (dealt > 0L) {
                playerDmgs.put(pl.playerId, dealt);
            }
        }
    }

    /** #12 Bom Hi Sinh PvP: nổ xuyên giáp toàn bộ người chơi địch PK trong boomRadius (tôn trọng Khiên NL). */
    public static void applyBomPvpBlast(ZoneInstance z, PlayerAccount caster, float boomRadius,
                                        long rawBoomDmg, long nowBoom, List<long[]> playerHitsOut) {
        if (z == null || caster == null) return;
        for (PlayerAccount pl : new ArrayList<>(z.players)) {
            if (!CombatDamageEngine.canPlayerAttackPlayer(caster, pl, nowBoom)) continue;
            if (Math.hypot(pl.x - caster.x, pl.y - caster.y) > boomRadius) continue;
            long dealt = applyActorHitToPlayer(z, caster.playerId, caster.name, pl, rawBoomDmg, false, 0, nowBoom, true, true);
            if (dealt > 0L) {
                playerHitsOut.add(new long[]{pl.playerId, dealt});
            }
        }
    }

    /** #42 Thôi miên / #45 Biến Sôcôla / #47 Trói lên mục tiêu PvP (tôn trọng Khiên NL #16). */
    public static boolean applySingleTargetPvpCc(ZoneInstance z, PlayerAccount caster, PlayerAccount victim,
                                                 int skillId, int durMs, int bonusPct, long now) {
        if (z == null || caster == null || !CombatDamageEngine.canPlayerAttackPlayer(caster, victim, now)) return false;
        if (skillId == 47 && victim.isChargingBigSkill(now)) {
            if (caster.conn != null) PacketWriter.sendToast(caster.conn, "Không thể trói mục tiêu đang tụ năng lượng!");
            return false;
        }
        if (skillId == 42 && victim.isChargingBigSkill(now)) {
            if (caster.conn != null) PacketWriter.sendToast(caster.conn, "Mục tiêu đang tụ năng lượng!");
            return false;
        }
        if (now < victim.shieldUntilMs) {
            if (caster.conn != null) {
                PacketWriter.sendToast(caster.conn, "Mục tiêu đang bật Khiên năng lượng!");
            }
            return false;
        }
        final int vid = victim.playerId;
        if (skillId == 42) {
            victim.sleepUntilMs = now + durMs;
            victim.sleepWakeBonusPct = 0;
            applyPvpCcCleanup(z, victim);
            z.broadcast(80, out -> { out.writeByte(5); out.writeByte(0); out.writeInt(vid); out.writeInt(durMs); });
            z.broadcast(18, out -> {
                out.writeInt(caster.playerId); out.writeByte(42); out.writeByte(0);
                out.writeByte(1); out.writeInt(vid); out.writeInt(durMs);
            });
            PacketWriter.sendHudBuffTimers(victim);
            return true;
        }
        if (skillId == 45) {
            final int effSocolaMs = (int) ItemOptionDiversityHelper.reduceSocolaDurationMs(victim, durMs);
            z.broadcast(18, out -> {
                out.writeInt(caster.playerId); out.writeByte(45); out.writeByte(0);
                out.writeByte(1); out.writeInt(vid); out.writeInt(effSocolaMs);
            });
            schedule(() -> applySocolaHitExactIfVulnerable(z, victim, effSocolaMs, bonusPct, System.currentTimeMillis()), 320);
            return true;
        }
        if (skillId == 47) {
            releaseTroiOnTarget(z, (byte) 1, vid);
            caster.holdingTroiUntilMs = now + durMs;
            caster.holdingTroiStartedAtMs = now;
            caster.holdingTroiTargetType = 1;
            caster.holdingTroiTargetId = vid;
            caster.holdingTroiStartX = caster.x;
            caster.holdingTroiStartY = caster.y;
            victim.bindUntilMs = now + durMs;
            applyPvpCcCleanup(z, victim);
            z.broadcast(80, out -> { out.writeByte(6); out.writeByte(0); out.writeInt(vid); out.writeInt(durMs); });
            z.broadcast(18, out -> {
                out.writeInt(caster.playerId); out.writeByte(47); out.writeByte(0);
                out.writeByte(1); out.writeInt(vid); out.writeInt(durMs);
            });
            PacketWriter.sendHudBuffTimers(caster);
            PacketWriter.sendHudBuffTimers(victim);
            return true;
        }
        return false;
    }

    static boolean applySocolaHitIfVulnerable(ZoneInstance z, PlayerAccount victim, int durMs, int bonusPct, long tNow) {
        int effMs = (int) ItemOptionDiversityHelper.reduceSocolaDurationMs(victim, durMs);
        return applySocolaHitExactIfVulnerable(z, victim, effMs, bonusPct, tNow);
    }

    private static boolean applySocolaHitExactIfVulnerable(ZoneInstance z, PlayerAccount victim, int effDurMs, int bonusPct, long tNow) {
        if (z == null || victim == null || getZone(victim.mapId, victim.zoneId) != z || victim.hp <= 0L
                || tNow < victim.shieldUntilMs || SurvivalPkGuardHelper.isReviveImmune(victim, tNow)) return false;
        victim.socolaUntilMs = tNow + effDurMs;
        victim.socolaBonusPct = bonusPct;
        PacketWriter.sendHudBuffTimers(victim);
        return true;
    }

    static PlayerAccount resolveTargetPvpPetMasterInRange(ZoneInstance z, PlayerAccount caster, int skillId, int learnedLv,
                                                          int targetType, int targetId, long now) {
        if (!FeatureFlags.ENABLE_PETS || z == null || caster == null || targetType != 1 || targetId >= 0) return null;
        PlayerAccount master = CombatDamageEngine.findPlayerInZone(z, -targetId);
        if (master == null || !CombatDamageEngine.canPlayerAttackPlayer(caster, master, now)) return null;
        if (!PetZoneSyncService.isPetVisibleInWorld(master) || master.pet.hp <= 0L || PetNroParityHelper.isMasterInSoloMode(z, master, now)) return null;
        float px = (master.pet.x != 0f || master.pet.y != 0f) ? master.pet.x : master.x;
        float py = (master.pet.x != 0f || master.pet.y != 0f) ? master.pet.y : master.y;
        return CombatDamageEngine.checkActorSkillRangeAndMeleeStep(caster, px, py, skillId, learnedLv, true) ? master : null;
    }

    public static boolean tryApplySingleTargetPvpCcToPet(ZoneInstance z, PlayerAccount caster, int skillId, int learnedLv,
                                                         int targetType, int targetId, int durMs, int bonusPct, long now) {
        PlayerAccount master = resolveTargetPvpPetMasterInRange(z, caster, skillId, learnedLv, targetType, targetId, now);
        return master != null && PetCombatDamageHandler.applyPvpCcToPet(z, caster, master, skillId, durMs, bonusPct, now);
    }
}
