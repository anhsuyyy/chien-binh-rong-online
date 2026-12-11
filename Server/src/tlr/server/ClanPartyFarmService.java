package tlr.server;

import java.util.*;

import static tlr.server.GameWorld.*;

/**
 * Cơ chế Thành viên Bang Farm Cùng Nhau kiểu Tổ đội (<= 400 dòng):
 *  - Kích hoạt khi cùng Bang (clanId > 0), cùng Map, cùng Khu, còn sống (hp > 0) — không giới hạn khoảng cách trong khu.
 *  - Bonus TNSM cho người đánh (+5% / đồng đội cùng khu, tối đa +25%) & chia 35% TNSM cho đồng đội cùng khu (kể cả khi Đệ tử đánh).
 *  - Chia tiến độ NV quái/Boss (chặn Boss 1v1 & Boss Thế Giới AFK không gây sát thương).
 *  - Nhân đôi điểm Cống hiến Bang (x2) & +10% Bonus Vàng rơi khi có đồng đội cùng Bang trong khu.
 */
public final class ClanPartyFarmService {
    public static final int PARTY_EXP_BONUS_PER_ALLY_PCT = 5;
    public static final int PARTY_EXP_BONUS_MAX_PCT = 25;
    public static final double ALLY_EXP_SHARE_RATIO = 0.35;
    public static final int ALLY_EXP_MAX_LEVEL_PCT = 25;
    public static final int PARTY_GOLD_DROP_BONUS_PCT = 10;

    private ClanPartyFarmService() {}

    public static boolean isSameClanAlly(PlayerAccount a, PlayerAccount b) {
        return FeatureFlags.ENABLE_CLAN_SYSTEM
            && a != null && b != null && a != b
            && !a.isBoss && !b.isBoss
            && a.hasCharacter && b.hasCharacter
            && a.clanId > 0 && a.clanId == b.clanId;
    }

    private static boolean isEligiblePartyAlly(PlayerAccount leader, PlayerAccount other) {
        return isSameClanAlly(leader, other)
            && other.hp > 0L
            && (other.conn == null || other.conn.isConnected());
    }

    public static List<PlayerAccount> getNearbyClanAllies(ZoneInstance z, PlayerAccount leader) {
        if (!FeatureFlags.ENABLE_CLAN_SYSTEM || z == null || leader == null || leader.clanId <= 0) {
            return Collections.emptyList();
        }
        List<PlayerAccount> allies = null;
        for (PlayerAccount other : z.players) {
            if (isEligiblePartyAlly(leader, other)) {
                if (allies == null) allies = new ArrayList<>(4);
                allies.add(other);
            }
        }
        return allies != null ? allies : Collections.emptyList();
    }

    public static int countNearbyClanAllies(ZoneInstance z, PlayerAccount leader) {
        if (!FeatureFlags.ENABLE_CLAN_SYSTEM || z == null || leader == null || leader.clanId <= 0) {
            return 0;
        }
        int count = 0;
        for (PlayerAccount other : z.players) {
            if (isEligiblePartyAlly(leader, other)) {
                count++;
            }
        }
        return count;
    }

    public static long computeLeaderPartyBonusExp(ZoneInstance z, PlayerAccount killer, long baseExp) {
        if (!FeatureFlags.ENABLE_CLAN_SYSTEM || baseExp <= 0L || z == null || killer == null || killer.clanId <= 0) {
            return baseExp;
        }
        int allyCount = countNearbyClanAllies(z, killer);
        if (allyCount <= 0) return baseExp;
        int bonusPct = Math.min(PARTY_EXP_BONUS_MAX_PCT, allyCount * PARTY_EXP_BONUS_PER_ALLY_PCT);
        return Math.max(baseExp, Math.round(baseExp * (100.0 + bonusPct) / 100.0));
    }

    public static void shareHitExpToClanAllies(ZoneInstance z, PlayerAccount killer, LiveMob m,
                                               long dealt, long leaderBaseExp) {
        if (!FeatureFlags.ENABLE_CLAN_SYSTEM || z == null || killer == null || m == null
                || dealt <= 0L || leaderBaseExp <= 0L || killer.clanId <= 0) {
            return;
        }
        List<PlayerAccount> allies = getNearbyClanAllies(z, killer);
        if (allies.isEmpty()) return;

        for (PlayerAccount ally : allies) {
            int cap = ally.getEffectiveLevelCap();
            if (ally.level >= 80 || ally.level >= cap) continue;
            long allyRaw = PlayerExpLevelManager.computeNroHitTiemNang(ally, m, dealt);
            if (allyRaw <= 0L) continue;
            long shared = Math.max(1L, Math.round(allyRaw * ALLY_EXP_SHARE_RATIO));
            long maxPerHit = Math.max(1L, (DataMain.expForLevel(ally.level) * ALLY_EXP_MAX_LEVEL_PCT) / 100L);
            if (shared > maxPerHit) shared = maxPerHit;
            PlayerExpLevelManager.addPlayerExp(ally, shared);
        }
    }

    public static void grantHitExpOnImpact(ZoneInstance z, PlayerAccount attacker, LiveMob m,
                                           long dealt, long leaderBaseExp) {
        if (attacker == null || leaderBaseExp <= 0L) return;
        if (m != null && (m.worldBossId <= -100_000 || m.templateId == 95 || m.templateId == 20)) {
            PlayerExpLevelManager.addPlayerExp(attacker, leaderBaseExp);
            return;
        }
        long leaderGain = computeLeaderPartyBonusExp(z, attacker, leaderBaseExp);
        PlayerExpLevelManager.addPlayerExp(attacker, leaderGain);
        shareHitExpToClanAllies(z, attacker, m, dealt, leaderBaseExp);
    }

    /** Chia 35% TNSM cho đồng đội cùng Bang trong cùng khu khi Đệ tử gây sát thương lên Quái/Boss TG. */
    public static void sharePetHitExpToClanAllies(ZoneInstance z, PlayerAccount master, LiveMob m,
                                                  long dealt, long petBaseExp) {
        if (!FeatureFlags.ENABLE_CLAN_SYSTEM || z == null || master == null || m == null
                || dealt <= 0L || petBaseExp <= 0L || master.clanId <= 0) {
            return;
        }
        if (m.worldBossId <= -100_000 || m.templateId == 95 || m.templateId == 20) {
            return;
        }
        shareHitExpToClanAllies(z, master, m, dealt, petBaseExp);
    }

    public static void onMobKilledByClanMember(ZoneInstance z, PlayerAccount killer, LiveMob m,
                                               Set<Integer> bossDamagers) {
        if (!FeatureFlags.ENABLE_CLAN_SYSTEM || z == null || killer == null || m == null) return;
        if (m.worldBossId <= -100_000) return; // Tuyệt đối không chia Boss khiêu chiến 1v1

        // 1. Chia sẻ tiến độ nhiệm vụ đánh quái / Boss cho đồng đội cùng Bang
        if (m.isWorldBoss) {
            if (killer.clanId > 0 && bossDamagers != null && !bossDamagers.isEmpty()) {
                for (PlayerAccount ally : z.players) {
                    if (isSameClanAlly(killer, ally) && ally.hp > 0L
                            && (ally.conn == null || ally.conn.isConnected())
                            && bossDamagers.contains(ally.playerId)) {
                        if (FeatureFlags.ENABLE_STORY_QUESTS) {
                            QuestManager.onMobKilled(ally, m);
                        }
                    }
                }
            }
        } else {
            List<PlayerAccount> allies = getNearbyClanAllies(z, killer);
            if (!allies.isEmpty() && FeatureFlags.ENABLE_STORY_QUESTS) {
                for (PlayerAccount ally : allies) {
                    QuestManager.onMobKilled(ally, m);
                }
            }
        }

        // 2. Cộng điểm Cống hiến Bang (x2 khi có >= 1 đồng đội cùng Bang trong tầm <= 1000 px)
        if (killer.clanId > 0 && m.templateId != 20 && m.templateId != 95) {
            int basePts = m.isWorldBoss ? 10 : ((m.variantId == 1 || m.variantId == 2) ? 3 : 1);
            boolean hasPartyAlly = countNearbyClanAllies(z, killer) > 0;
            ClanManager.addFarmContribution(killer, hasPartyAlly ? basePts * 2 : basePts);
        }
    }

    public static void onWorldBossPhaseDefeatedByClanMember(ZoneInstance z, PlayerAccount killer,
                                                            String bossName, int defeatedPhase,
                                                            Set<Integer> bossDamagers) {
        if (!FeatureFlags.ENABLE_CLAN_SYSTEM || !FeatureFlags.ENABLE_STORY_QUESTS
                || z == null || killer == null || killer.clanId <= 0
                || bossName == null || bossDamagers == null || bossDamagers.isEmpty()) {
            return;
        }
        for (PlayerAccount ally : z.players) {
            if (isSameClanAlly(killer, ally) && ally.hp > 0L
                    && (ally.conn == null || ally.conn.isConnected())
                    && bossDamagers.contains(ally.playerId)) {
                QuestManager.onBossPhaseDefeated(ally, bossName, defeatedPhase);
            }
        }
    }

    public static int getPartyGoldDropBonusPct(ZoneInstance z, PlayerAccount killer) {
        if (!FeatureFlags.ENABLE_CLAN_SYSTEM || z == null || killer == null || killer.clanId <= 0) {
            return 0;
        }
        return countNearbyClanAllies(z, killer) > 0 ? PARTY_GOLD_DROP_BONUS_PCT : 0;
    }
}
