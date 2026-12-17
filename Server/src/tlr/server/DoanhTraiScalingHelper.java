package tlr.server;

import java.util.List;

/**
 * Dynamic NRO Doanh Trại Độc Nhãn scaling:
 *  - Mob/Boss HP scales off the highest clan member ATK (peakMaxAtk).
 *  - Mob/Boss ATK scales off the highest clan member MaxHP (peakMaxHp).
 *  - Upgrades untouched mobs/bosses upward if a stronger member joins or re-equips gear inside.
 */
final class DoanhTraiScalingHelper {
    static final long MIN_PEAK_HP = 50_000L;
    static final long MAX_PEAK_HP = 10_000_000L;
    static final long MIN_PEAK_ATK = 5_000L;
    static final long MAX_PEAK_ATK = 500_000L;

    private static final double[] BOSS_HP_MULT = {100.0, 130.0, 165.0, 210.0, 280.0};
    private static final long[] BOSS_MIN_HP = {1_500_000L, 2_000_000L, 2_500_000L, 3_250_000L, 4_250_000L};
    private static final long BOSS_MAX_HP = 150_000_000L;
    private static final double[] BOSS_ATK_PCT = {0.040, 0.045, 0.050, 0.055, 0.065};
    private static final long BOSS_MIN_ATK = 2_000L;
    private static final long BOSS_MAX_ATK = 300_000L;

    static final class ScaleSnapshot {
        long peakMaxHp;
        long peakMaxAtk;

        ScaleSnapshot(long peakMaxHp, long peakMaxAtk) {
            this.peakMaxHp = peakMaxHp;
            this.peakMaxAtk = peakMaxAtk;
        }
    }

    private DoanhTraiScalingHelper() {}

    static long clamp(long val, long min, long max) {
        return Math.max(min, Math.min(max, val));
    }

    static ScaleSnapshot computeInitialScale(ClanDataStore.ClanRecord clan, PlayerAccount opener) {
        long peakHp = 0L;
        long peakAtk = 0L;
        if (clan != null) {
            List<Integer> memberIds;
            synchronized (ClanDataStore.CLAN_LOCK) {
                memberIds = ClanPacketWriter.collectMemberIdsLocked(clan);
            }
            for (int pid : memberIds) {
                PlayerAccount online = (opener != null && pid == opener.playerId)
                    ? opener : PlayerTradeExecutor.findOnlinePlayer(pid);
                if (online != null && online.hasCharacter && !online.isBoss) {
                    if (online.maxHp > peakHp) peakHp = online.maxHp;
                    if (online.attack > peakAtk) peakAtk = online.attack;
                }
            }
        }
        if (opener != null && opener.hasCharacter && !opener.isBoss) {
            if (opener.maxHp > peakHp) peakHp = opener.maxHp;
            if (opener.attack > peakAtk) peakAtk = opener.attack;
        }
        return new ScaleSnapshot(clamp(peakHp, MIN_PEAK_HP, MAX_PEAK_HP), clamp(peakAtk, MIN_PEAK_ATK, MAX_PEAK_ATK));
    }

    static long computeRoomMobHp(int roomIdx, long peakMaxAtk) {
        int idx = Math.max(0, Math.min(6, roomIdx));
        return Math.max(60_000L, Math.min(50_000_000L, Math.round(Math.max(0L, peakMaxAtk) * (12.0 + idx * 1.5))));
    }

    static long computeRoomMobAtk(int roomIdx, long peakMaxHp) {
        int idx = Math.max(0, Math.min(6, roomIdx));
        return Math.max(1_000L, Math.min(250_000L, Math.round(Math.max(0L, peakMaxHp) * (0.020 + idx * 0.0017))));
    }

    static void applyRoomMobScale(
        GameWorld.ZoneInstance z, int roomIdx, long peakMaxHp, long peakMaxAtk, boolean onlyUntouched
    ) {
        if (z == null) return;
        long nhp = computeRoomMobHp(roomIdx, peakMaxAtk);
        long natk = computeRoomMobAtk(roomIdx, peakMaxHp);
        synchronized (z) {
            for (GameWorld.LiveMob m : z.mobs) {
                if (m == null || m.isWorldBoss) continue;
                if (onlyUntouched && (m.hp <= 0L || m.hp < m.maxHp)) continue;
                long prevMax = m.maxHp;
                long targetHp = onlyUntouched ? Math.max(prevMax, nhp) : nhp;
                long targetAtk = onlyUntouched ? Math.max(m.customAttack, natk) : natk;
                m.noRespawn = true;
                m.respawnAtMs = 0L;
                m.maxHp = targetHp;
                m.hp = targetHp;
                m.customAttack = targetAtk;
                if (onlyUntouched && targetHp > prevMax && !z.players.isEmpty()) {
                    byte safeVar = (m.variantId >= 0 && m.variantId <= 2) ? m.variantId : 0;
                    z.broadcast(92, out -> {
                        out.writeByte(2);
                        out.writeInt(m.mobId);
                        out.writeByte(safeVar);
                        out.writeByte(m.level);
                        out.writeLong(m.hp);
                        out.writeLong(m.maxHp);
                    });
                }
            }
        }
    }

    static long computeBossHp(int floorIdx, long peakMaxAtk) {
        int idx = Math.max(0, Math.min(BOSS_HP_MULT.length - 1, floorIdx));
        long raw = Math.round(Math.max(0L, peakMaxAtk) * BOSS_HP_MULT[idx]);
        return Math.max(BOSS_MIN_HP[idx], Math.min(BOSS_MAX_HP, raw));
    }

    static long computeBossAtk(int floorIdx, long peakMaxHp) {
        int idx = Math.max(0, Math.min(BOSS_ATK_PCT.length - 1, floorIdx));
        long raw = Math.round(Math.max(0L, peakMaxHp) * BOSS_ATK_PCT[idx]);
        return Math.max(BOSS_MIN_ATK, Math.min(BOSS_MAX_ATK, raw));
    }

    static boolean exceedsPeak(DoanhTraiDungeon.Instance inst, PlayerAccount p) {
        if (inst == null || p == null || p.isBoss || !p.hasCharacter) return false;
        return clamp(p.maxHp, MIN_PEAK_HP, MAX_PEAK_HP) > inst.peakMaxHp
            || clamp(p.attack, MIN_PEAK_ATK, MAX_PEAK_ATK) > inst.peakMaxAtk;
    }

    static void syncBossesIfPeakRaised(DoanhTraiDungeon.Instance inst, int instanceId, long spawnedHp, long spawnedAtk) {
        if (inst == null) return;
        final long curHp;
        final long curAtk;
        synchronized (DoanhTraiDungeon.DUNGEON_LOCK) {
            if (!inst.active || inst.closing) return;
            if (inst.peakMaxHp <= spawnedHp && inst.peakMaxAtk <= spawnedAtk) return;
            curHp = inst.peakMaxHp;
            curAtk = inst.peakMaxAtk;
        }
        DoanhTraiBossSpawner.upgradeUntouchedBosses(instanceId > 0 ? instanceId : inst.id, curHp, curAtk);
    }

    static boolean raiseScaleIfStronger(DoanhTraiDungeon.Instance st, PlayerAccount p, int instanceId) {
        if (st == null || p == null || p.isBoss) return false;
        long pHp = clamp(p.maxHp, MIN_PEAK_HP, MAX_PEAK_HP);
        long pAtk = clamp(p.attack, MIN_PEAK_ATK, MAX_PEAK_ATK);
        final long newPeakHp;
        final long newPeakAtk;
        synchronized (DoanhTraiDungeon.DUNGEON_LOCK) {
            if (!st.active || st.closing) return false;
            if (pHp <= st.peakMaxHp && pAtk <= st.peakMaxAtk) return false;
            st.peakMaxHp = Math.max(st.peakMaxHp, pHp);
            st.peakMaxAtk = Math.max(st.peakMaxAtk, pAtk);
            st.powerScale = computeLegacyPowerScale(st.peakMaxHp, st.peakMaxAtk);
            newPeakHp = st.peakMaxHp;
            newPeakAtk = st.peakMaxAtk;
        }
        int instId = instanceId > 0 ? instanceId : st.id;
        for (int roomIdx = 0; roomIdx < WorldRegions.DOANH_TRAI_ROOMS.length; roomIdx++) {
            GameWorld.ZoneInstance z = GameWorld.getZoneIfPresent(WorldRegions.DOANH_TRAI_ROOMS[roomIdx], instId);
            if (z != null) applyRoomMobScale(z, roomIdx, newPeakHp, newPeakAtk, true);
        }
        DoanhTraiBossSpawner.upgradeUntouchedBosses(instId, newPeakHp, newPeakAtk);
        return true;
    }

    static float computeLegacyPowerScale(long peakMaxHp, long peakMaxAtk) {
        double hpPart = Math.max(0.0, (double) (peakMaxHp - MIN_PEAK_HP) / 250_000.0);
        double atkPart = Math.max(0.0, (double) (peakMaxAtk - MIN_PEAK_ATK) / 15_000.0);
        return (float) Math.max(1.0, Math.min(10.0, 1.0 + hpPart + atkPart));
    }
}
