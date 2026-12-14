package tlr.server;

import java.util.*;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Runtime state, constants, 19 Boss-exclusive skills, and FeatureFlags spec filter for TLR Bosses.
 */
public class BossRuntime {

    public static final int BOSS_PLAYER_ID_BASE = 100_000;
    public static final int BOSS_DUNGEON_ID_BASE = 200_000;
    public static final int BOSS_CELL_JR_ID_BASE = 250_000;
    public static final String DEATH_POPUP_TEXT = "Bạn đã kiệt sức! Chọn hồi sinh hoặc quay về!";

    public static final double BOSS_DETECT_RANGE = 1100.0;
    public static final double BOSS_AGGRO_LEASH_DIST = 1500.0;
    public static final double BOSS_MELEE_RANGE_X = 115.0;
    public static final double BOSS_MELEE_RANGE_Y = 110.0;
    public static final double BOSS_MELEE_RANGE = 115.0;
    public static final double BOSS_RANGED_MAX_DY = 320.0;
    public static final double BOSS_MELEE_MAX_DY = 120.0;
    public static final float BOSS_TELE_MELEE_GAP = 90f;
    public static final float BOSS_TELE_RANGED_GAP = 360f;
    public static final float BOSS_TELE_MIN_GAP = 65f;
    public static final long BOSS_GLOBAL_SKILL_CD_MIN_MS = 2500L;
    public static final long BOSS_GLOBAL_SKILL_CD_MAX_MS = 3500L;
    public static final int BOSS_MELEE_CADENCE_MS = 500;
    public static final long BOSS_TELEPORT_CD_MS = 5_000L;
    public static final long BOSS_SKILL_MIN_CD_MS = 5_000L;
    public static final long BOSS_SKILL_MAX_CD_MS = 15_000L;
    public static final long BOSS_ROAM_MIN_WAIT_MS = 10_000L;
    public static final long BOSS_ROAM_MAX_WAIT_MS = 15_000L;
    public static final long BOSS_TALK_BEFORE_TOTAL_MS = 5_000L;
    public static final long BOSS_IDLE_RESET_MS = 15L * 60_000L;
    public static final int DEFAULT_BOSS_RESPAWN_MINUTES = 15;

    public static final byte STATE_REST          = 0;
    public static final byte STATE_SQUAD_STANDBY = 1;
    public static final byte STATE_JOIN_ARRIVE   = 2;
    public static final byte STATE_TALK_BEFORE   = 3;
    public static final byte STATE_ACTIVE        = 4;
    public static final byte STATE_TRANSFORMING  = 5;
    public static final byte STATE_DYING         = 6;
    public static final byte STATE_CELL_WAIT_JR  = 7;
    public static final byte STATE_PHASE_TALK    = 8;

    static final String[] DODGE_CHATS = {
        "Xí hụt!", "Quá chậm!", "Bắt được ta đâu có dễ!", "Hụt rồi nhóc!"
    };

    // Strictly the 19 Boss-Exclusive Skills (1 level only, completely separated from Player skills)
    public static final int BOSS_MELEE_SKILL_ID = 36;
    public static final int[] ALL_19_TLR_BOSS_SKILLS = {
        36, 2, 5, 6, 8, 10, 11, 13, 14, 15, 17, 19, 20, 21, 23, 25, 26, 48, 49
    };
    private static final Set<Integer> ALLOWED_TLR_BOSS_SKILLS = new HashSet<>(Arrays.asList(
        36, 2, 5, 6, 8, 10, 11, 13, 14, 15, 17, 19, 20, 21, 23, 25, 26, 48, 49
    ));

    public static boolean isBossExclusiveSkill(int sid) {
        return ALLOWED_TLR_BOSS_SKILLS.contains(sid);
    }

    public static boolean isBossImmuneCc(BossRuntime rt) {
        return rt != null && rt.spec != null && rt.spec.immuneCc;
    }

    public static boolean isBossIncapacitated(BossRuntime rt, long now) {
        PlayerAccount a = rt.actor;
        return now < a.blindUntilMs || now < a.bindUntilMs
            || now < a.sleepUntilMs || now < a.socolaUntilMs || now < rt.mafubaUntilMs;
    }

    public static boolean isBossShieldActive(BossRuntime rt, long now) {
        return rt != null && now < rt.shieldUntilMs;
    }

    public static boolean isBeamPlayerSkill(int sid) {
        switch (sid) {
            case 2: case 5: case 8: case 9: case 10: case 11: case 13:
            case 14: case 19: case 20: case 23: case 33: case 34: case 35:
                return true;
            default:
                return false;
        }
    }

    public static boolean isBrolyBossSpec(WorldConfig.WorldBossSpec spec) {
        if (spec == null) return false;
        if (spec.mobTemplateId == 33 || spec.mobTemplateId == 115) return true;
        return spec.displayName != null && spec.displayName.toLowerCase(Locale.ROOT).contains("broly");
    }

    public static boolean isBlackStarBossSpec(WorldConfig.WorldBossSpec spec) {
        if (spec == null) return false;
        if (hasBlackStarDrop(spec.specialDropItems)) return true;
        if (spec.phases != null) {
            for (WorldConfig.BossPhaseSpec ph : spec.phases) {
                if (ph != null && hasBlackStarDrop(ph.dropItems)) return true;
            }
        }
        return false;
    }

    private static boolean hasBlackStarDrop(int[] items) {
        if (items != null) for (int id : items) if (id >= 289 && id <= 295) return true;
        return false;
    }

    public static boolean isEventBossSpec(WorldConfig.WorldBossSpec spec) {
        if (spec == null) return false;
        if (spec.charDataId == 190 || spec.charDataId == 212) return true;
        String nm = spec.displayName != null ? spec.displayName.toLowerCase(Locale.ROOT) : "";
        return nm.contains("garlic") || nm.contains("dracula");
    }

    public static boolean isEndgameExpansionBossSpec(WorldConfig.WorldBossSpec spec) { return spec != null && WorldRegions.isEndgameExpansionMap(spec.mapId); }

    public static boolean isWorldBossSpecEnabled(WorldConfig.WorldBossSpec spec) {
        if (spec == null || !FeatureFlags.ENABLE_WORLD_BOSSES) return false;
        if (isEventBossSpec(spec)) return FeatureFlags.ENABLE_EVENT_BOSSES;
        if (isEndgameExpansionBossSpec(spec)) return FeatureFlags.ENABLE_ENDGAME_EXPANSION_REGIONS;
        if (isBrolyBossSpec(spec)) return FeatureFlags.ENABLE_BROLY_BOSSES;
        if (isBlackStarBossSpec(spec)) return FeatureFlags.ENABLE_BLACK_STAR_BOSSES;
        return true;
    }

    public static void syncMetadataMirror(BossRuntime rt) {
        rt.mob.bossDisplayName = rt.actor.name;
        rt.mob.bossMapId = rt.actor.mapId;
        rt.mob.bossZoneId = rt.actor.zoneId;
        rt.mob.x = rt.actor.x;
        rt.mob.y = rt.actor.y;
        rt.mob.hp = rt.actor.hp;
        rt.mob.maxHp = rt.actor.maxHp;
    }

    static float charGroundY(DataMain.MapDef md, float x) {
        return (md != null ? md.findGroundY(x) : 285f) + 68f;
    }

    static int tlrSkillCooldownMs(int sid) {
        DataMain.BossSkillConfig cfg = DataMain.getBossSkillConfig(sid);
        if (cfg != null) {
            float nomSec = cfg.useRandomCd ? ((cfg.minCdSec + cfg.maxCdSec) * 0.5f) : cfg.cdSec;
            return Math.max(200, Math.round(nomSec * 1000f));
        }
        return (sid == BOSS_MELEE_SKILL_ID || sid == 1) ? BOSS_MELEE_CADENCE_MS : 10_000;
    }

    static int tlrBossDmgPercent(int sid) {
        if (sid == 6 || sid == 21 || sid == 48 || sid == 49) return 0;
        DataMain.SkillTemplateDef st = DataMain.SKILLS.get(sid);
        DataMain.SkillLevelDef lv = st != null ? st.getLevel(1) : null;
        if (lv != null && lv.damagePercent > 0) return lv.damagePercent;
        return (sid == BOSS_MELEE_SKILL_ID || sid == 1) ? 100 : 120;
    }

    static int tlrSkillCastLockMs(int sid) {
        switch (sid) {
            case 1:
            case BOSS_MELEE_SKILL_ID: return 260;
            case 6: return 720;
            case 11: case 17: case 26: case 23: return 1020;
            case 2: case 8: case 14: case 5: case 15: return 1050;
            case 10: case 13: return 1180;
            case 25: return 860;
            case 19: return 920;
            case 20: return 1900;
            case 21: {
                DataMain.BossSkillConfig cfg21 = DataMain.getBossSkillConfig(21);
                float dur = (cfg21 != null && cfg21.durationSec > 0f) ? cfg21.durationSec : 3.2f;
                return Math.max(1050, Math.round(dur * 1000f) + 50);
            }
            case 48: return 550;
            case 49: return 850;
            default: return 950;
        }
    }

    static byte determinePlanetClass(WorldConfig.WorldBossSpec spec) {
        String nm = spec.displayName != null ? spec.displayName : "";
        if (nm.contains("Piccolo") || nm.contains("Garlic") || nm.contains("Fide") || nm.contains("Cooler")
            || nm.contains("Zarbon") || nm.contains("Dodoria") || nm.contains("Kiwi")
            || nm.contains("Kuku") || nm.contains("Mập Đầu Đinh") || nm.contains("Rambo")
            || "GINYU".equals(spec.squadKey)) {
            return 3;
        }
        if (nm.contains("Broly") || nm.contains("Raditz") || nm.contains("Nappa") || nm.contains("Bardock")
            || "BARDOCK".equals(spec.squadKey) || nm.contains("Black") || nm.contains("Bojack")) {
            return 1;
        }
        if (nm.contains("Dabura") || nm.contains("Ma Bư") || nm.contains("Super Bư") || nm.contains("Kid Bư")) {
            return 4;
        }
        return 4;
    }

    static PlayerAccount createBossPlayerAccount(WorldConfig.WorldBossSpec bs) {
        PlayerAccount acc = new PlayerAccount();
        acc.isBoss = true;
        acc.bossWorldId = bs.id;
        acc.playerId = BOSS_PLAYER_ID_BASE + bs.id;
        acc.hasCharacter = true;
        acc.name = bs.displayName;
        acc.classId = determinePlanetClass(bs);
        acc.bossCharDataId = bs.charDataId;
        acc.bossAvatarIconId = bs.avatarIconId;
        acc.level = bs.level;
        acc.mapId = bs.mapId;
        acc.zoneId = 0;
        acc.x = bs.x;
        acc.y = 350f;
        acc.moveSpeed = 38L;
        acc.flySpeed = 42L;
        acc.hp = 0L;
        acc.maxHp = bs.maxHp;
        acc.mp = 1_000_000L;
        acc.maxMp = 1_000_000L;
        acc.attack = bs.dame;
        List<WorldConfig.BossPhaseSpec> ph = bs.effectivePhases();
        acc.defense = ph.isEmpty() ? 0L : Math.max(0L, ph.get(0).armor);
        acc.isFlying = false;
        acc.isHuge = false;
        acc.isMonkey = false;
        acc.ssjLevel = 0; // Strictly ZERO persistent aura
        acc.pkType = 0;   // Starts Non-PK; flips to 3 on STATE_ACTIVE
        for (Map.Entry<Integer, DataMain.SkillTemplateDef> entry : DataMain.SKILLS.entrySet()) {
            acc.skills.put(entry.getKey(), entry.getValue().maxLevel());
        }
        acc.selectedSkillId = 1;
        return acc;
    }

    public static final class BossSkillSlot {
        public final int skillId;
        public final boolean isRanged;
        public final int dmgPercent;
        public final int cooldownMs;
        public final int castLockMs;
        public long lastUseMs = 0L;
        public long nextReadyAtMs = 0L;
        public int useCount = 0;

        public BossSkillSlot(int skillId, boolean isRanged, int dmgPercent, int cooldownMs, int castLockMs) {
            this.skillId = skillId;
            this.isRanged = isRanged;
            this.dmgPercent = dmgPercent;
            this.cooldownMs = cooldownMs;
            this.castLockMs = castLockMs;
        }

        public boolean isReady(long now) {
            return now >= nextReadyAtMs;
        }

        public void markCast(long now) {
            markCast(now, false);
        }

        public void markCast(long now, boolean berserkFastCd) {
            this.lastUseMs = now;
            this.useCount++;
            DataMain.BossSkillConfig cfg = DataMain.getBossSkillConfig(this.skillId);
            if (this.skillId == BOSS_MELEE_SKILL_ID || this.skillId == 1) {
                long cdMs = (cfg != null && cfg.cdSec > 0f) ? Math.max(200L, Math.round(cfg.cdSec * 1000.0)) : BOSS_MELEE_CADENCE_MS;
                this.nextReadyAtMs = now + cdMs;
                return;
            }
            long rolledMs;
            if (cfg != null && cfg.useRandomCd) {
                long minMs = Math.max(300L, Math.round(cfg.minCdSec * 1000.0));
                long maxMs = Math.max(minMs, Math.round(cfg.maxCdSec * 1000.0));
                rolledMs = (minMs == maxMs) ? minMs : ThreadLocalRandom.current().nextLong(minMs, maxMs + 1L);
            } else {
                rolledMs = (cfg != null && cfg.cdSec > 0f) ? Math.max(300L, Math.round(cfg.cdSec * 1000.0)) : 10_000L;
            }
            if (berserkFastCd) {
                rolledMs = Math.max(400L, Math.round(rolledMs * 0.60));
            }
            this.nextReadyAtMs = now + rolledMs;
        }
    }

    public final WorldConfig.WorldBossSpec spec;
    public final PlayerAccount actor;
    public final GameWorld.LiveMob mob;

    public byte state = STATE_REST;
    public int spawnGen = 0;
    public int currentPhaseIdx = 0;
    public final List<WorldConfig.BossPhaseSpec> phases;
    public boolean evolvedPhase2 = false;
    public boolean checkedCellJr50Pct = false;
    public boolean isCellJrMinion = false;
    public int parentCellBossPlayerId = -1;
    public long currentDame;
    public long hpSyncSeq = 0L;
    public long lastHpSyncSentMs = 0L;
    public float homeX, homeY;

    public int targetPlayerId = 0;
    public int countChangePlayerAttack = 0;
    public int targetCountChangePlayerAttack = 15;
    public long lastCombatActivityMs = 0L;
    public long lastTimeAttackMs = 0L;
    public long nextSpecialSkillAtMs = 0L;
    public long lastTeleportMs = 0L;
    public long castLockUntilMs = 0L;
    public long lastMovePacketMs = 0L;

    public boolean roamActive = false;
    public boolean roamFlyMode = false;
    public float roamDestX = -1f;
    public float roamFlyAltitude = 120f;
    public long nextRoamAtMs = 0L;
    public long roamDeadlineMs = 0L;

    public boolean isDungeonBoss = false;
    public int dungeonInstanceId = -1;
    public int duelOwnerPlayerId = 0;
    public long duelExpireAtMs = 0L;
    public boolean isArenaBoss = false;
    public int arenaRound = 0;
    public boolean isPrivateDuel() { return duelOwnerPlayerId > 0; }

    public final boolean isBaseBroly;
    public final boolean isFutureBossTier;
    public int brolyHitCount = 0;
    public int brolyNextResetHits = 12;

    public int talkStep = 0;
    public long stateUntilMs = 0L;
    public long nextMidTalkMs = 0L;
    public long lastDodgeChatMs = 0L;
    public long lastPlayerDamageAtMs = 0L;

    public long kaiokenUntilMs = 0L;
    public long shieldUntilMs = 0L;
    public long regenUntilMs = 0L;
    public long nextRegenTickMs = 0L;
    public long mafubaUntilMs = 0L;
    public int mafubaCasterId = -1;
    public long mafubaTrueDmgPerSec = 0L;
    public long nextMafubaTickMs = 0L;
    public long nextDrainAtMs = 0L;
    public long nextIdleRegenAtMs = 0L;
    public boolean berserkActive = false;
    public PlayerAccount transformTriggerAttacker = null;
    public PlayerAccount finalKiller = null;
    public final Set<Integer> damageContributorIds = new HashSet<>();

    public final List<BossSkillSlot> skillsAttack = new ArrayList<>();
    public final String[] talkBefore;
    public final String[] talkMiddle;
    public final String[] talkAfter;
    public final String phase2DisplayName;
    public final long phase2Dame;
    public final long phase2MaxHp;

    public BossRuntime(WorldConfig.WorldBossSpec spec, PlayerAccount actor, GameWorld.LiveMob mob) {
        this.spec = spec;
        this.actor = actor;
        this.mob = mob;
        this.phases = new ArrayList<>(spec.effectivePhases());
        this.currentDame = Math.max(100L, spec.dame);

        String nm = spec.displayName != null ? spec.displayName : "Boss";
        this.isBaseBroly = nm.equals("Broly") || nm.equals("Broly Type A");
        this.isFutureBossTier = (spec.level >= 75);

        String[][] lines = BossPacketBroadcaster.resolveBossDialogue(nm, spec.squadKey, this.phases.size() > 1);
        this.talkBefore = lines[0];
        this.talkMiddle = lines[1];
        this.talkAfter = lines[2];

        WorldConfig.BossPhaseSpec p2 = this.phases.size() > 1 ? this.phases.get(1) : this.phases.get(0);
        this.phase2DisplayName = p2.displayName;
        this.phase2Dame = p2.dame;
        this.phase2MaxHp = p2.maxHp;
        buildCharacterSkills(spec.allowedSkills);
    }

    void buildCharacterSkills(int[] customAllowed) {
        skillsAttack.clear();
        int[] sourceSkills = BossSkillTierConfig.resolveAllowedSkills(
            spec, currentPhaseIdx, isPrivateDuel(), isArenaBoss, arenaRound, isCellJrMinion, customAllowed
        );
        Set<Integer> added = new LinkedHashSet<>();
        for (int rawSid : sourceSkills) {
            int sid = (rawSid == 1) ? BOSS_MELEE_SKILL_ID : rawSid;
            if (!ALLOWED_TLR_BOSS_SKILLS.contains(sid) || !added.add(sid)) continue;
            skillsAttack.add(new BossSkillSlot(sid, sid != BOSS_MELEE_SKILL_ID, tlrBossDmgPercent(sid), tlrSkillCooldownMs(sid), tlrSkillCastLockMs(sid)));
        }
        if (skillsAttack.isEmpty()) {
            skillsAttack.add(new BossSkillSlot(BOSS_MELEE_SKILL_ID, false, tlrBossDmgPercent(BOSS_MELEE_SKILL_ID), tlrSkillCooldownMs(BOSS_MELEE_SKILL_ID), tlrSkillCastLockMs(BOSS_MELEE_SKILL_ID)));
        }
    }
}
