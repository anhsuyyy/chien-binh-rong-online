package tlr.server;

import com.esotericsoftware.kryonet.Connection;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Authentic 1:1 NRO Character-Boss AI Engine (Boss extends Player / abh, 101 native poses):
 *  - Every Boss spawns as a genuine Player entity (abh, playerId = 100_000 + spec.id) using its
 *    exact 101-pose version_character sprite sheet (#127..#248), HD portrait icon in PlayerTargetHud,
 *    Spaceship/Capsule arrival (enterMapType = 1), Non-PK intro/standby (pkType = 0) -> Boss PK (pkType = 3),
 *    and ZERO persistent aura (ssjLevel = 0).
 *  - Runs on a snappy 100ms (10 Hz) loop matching SRC NRO NEW 01 (Boss.java, BossData.java, FutureBoss.java, Broly.java).
 *  - Executes 100% genuine character skills via cmd=18 with native prepare/throw/combo poses:
 *      Melee (#1 melee_1/2/3, #6 Kaioken, #23 Liên Hoàn),
 *      Ki Beams & Ultimates (#2 Kamejoko, #8 Antomic/Galick, #14 Masenko, #10 Final Flash,
 *      #11 Big Bang Attack, #13 Atomic Blast, #5 Kienzan, #22 Makankosappo, #19 Vụ Nổ Năng Lượng),
 *      Special Tactical Skills (#21 Tái tạo năng lượng, #16 Khiên năng lượng, #3 Thái Dương Hạ San, #4 Trói).
 */
public final class BossAiManager {

    public static final int BOSS_PLAYER_ID_BASE = 100_000;
    public static final int BOSS_DUNGEON_ID_BASE = 200_000;
    public static final int BOSS_CELL_JR_ID_BASE = 250_000;
    public static final String DEATH_POPUP_TEXT = "Bạn đã kiệt sức! Chọn hồi sinh hoặc quay về!";

    // Approved GDD Boss Combat, 5s Instant Teleport, Strict Melee Contact & Map-Wide Roaming Constants
    public static final double BOSS_DETECT_RANGE = 520.0;      // Range to spot & engage a nearby player
    public static final double BOSS_AGGRO_LEASH_DIST = 680.0;  // Beyond 680px Boss stops in place -> roams map every 10-15s!
    public static final double BOSS_MELEE_RANGE_X = 74.0;      // Strict true fist contact X (NEVER punch from afar!)
    public static final double BOSS_MELEE_RANGE_Y = 70.0;      // Strict true fist contact Y
    public static final double BOSS_MELEE_RANGE = 74.0;
    public static final int BOSS_MELEE_CADENCE_MS = 500;       // Exact 0.5s/hit melee speed (boss1)
    public static final long BOSS_TELEPORT_CD_MS = 5_000L;     // Instant Teleport cooldown = 5s!
    public static final long BOSS_SKILL_MIN_CD_MS = 5_000L;    // Dynamic random CD min = 5s on EVERY cast!
    public static final long BOSS_SKILL_MAX_CD_MS = 15_000L;   // Dynamic random CD max = 15s on EVERY cast!
    public static final long BOSS_ROAM_MIN_WAIT_MS = 10_000L;  // Stand 10-15s before roaming to a new map spot
    public static final long BOSS_ROAM_MAX_WAIT_MS = 15_000L;
    public static final long BOSS_TALK_BEFORE_TOTAL_MS = 5_000L; // Speak ~5s when meeting player before entering STATE_ACTIVE!
    public static final long BOSS_IDLE_RESET_MS = 15L * 60_000L; // Reset & respawn fresh Boss after 15m with 0 player damage!
    public static final int DEFAULT_BOSS_RESPAWN_MINUTES = 15;   // Spawn next wave 15m after Boss death!

    // Exact NRO BossStatus lifecycle
    public static final byte STATE_REST          = 0;
    public static final byte STATE_SQUAD_STANDBY = 1; // Non-PK squadmate waiting its turn
    public static final byte STATE_JOIN_ARRIVE   = 2; // Capsule landing (Non-PK)
    public static final byte STATE_TALK_BEFORE   = 3; // Pre-combat dialogue (Non-PK)
    public static final byte STATE_ACTIVE        = 4; // PK=3 relentless NRO combat
    public static final byte STATE_TRANSFORMING  = 5; // N-Phase evolution roar (Non-PK)
    public static final byte STATE_DYING         = 6; // Lying in xp.h death pose + talkAfter before despawn
    public static final byte STATE_CELL_WAIT_JR  = 7; // Xên Hoàn Thiện waiting (pkType=0) while 7 Xên Con fight!
    public static final byte STATE_PHASE_TALK    = 8; // Post-evolution ~3s Non-PK dialogue before flipping to pkType=3!

    private static final String[] DODGE_CHATS = {
        "Xí hụt!", "Quá chậm!", "Bắt được ta đâu có dễ!", "Hụt rồi nhóc!"
    };

    // Strictly the 19 Boss-Exclusive Skills (boss1..boss19, completely separated from Player skills):
    // boss1 = #36 ("Đánh thường Boss", cloned from #1), boss2..boss19 = {2, 5, 6, 8, 10, 11, 13, 14, 15, 17, 19, 20, 21, 23, 25, 26, 48, 49}
    public static final int BOSS_MELEE_SKILL_ID = 36;
    public static final int[] ALL_17_TLR_BOSS_SKILLS = {
        36, 2, 5, 6, 8, 10, 11, 13, 14, 15, 17, 19, 20, 21, 23, 25, 26, 48, 49
    };
    private static final Set<Integer> ALLOWED_TLR_BOSS_SKILLS = new HashSet<>(Arrays.asList(
        36, 2, 5, 6, 8, 10, 11, 13, 14, 15, 17, 19, 20, 21, 23, 25, 26, 48, 49
    ));

    public static boolean isBossExclusiveSkill(int sid) {
        return ALLOWED_TLR_BOSS_SKILLS.contains(sid);
    }

    public static void notifyCcImmuneBoss(GameWorld.ZoneInstance z, BossRuntime rt) {
        if (z == null || rt == null) return;
        long now = System.currentTimeMillis();
        if (now - rt.lastDodgeChatMs >= 1400L) {
            rt.lastDodgeChatMs = now;
            broadcastBossChat(z, rt.actor.playerId, "Chiêu khống chế vô tác dụng với ta!!");
        }
    }

    public static boolean isBeamPlayerSkill(int sid) {
        switch (sid) {
            case 2: case 5: case 8: case 9: case 10: case 11: case 13:
            case 14: case 19: case 20: case 22: case 23:
            case 33: case 34: case 35:
                return true;
            default:
                return false;
        }
    }

    private static int tlrSkillCooldownMs(int sid) {
        DataMain.BossSkillConfig cfg = DataMain.getBossSkillConfig(sid);
        if (cfg != null) {
            float nomSec = cfg.useRandomCd ? ((cfg.minCdSec + cfg.maxCdSec) * 0.5f) : cfg.cdSec;
            return Math.max(200, Math.round(nomSec * 1000f));
        }
        if (sid == BOSS_MELEE_SKILL_ID || sid == 1) {
            return BOSS_MELEE_CADENCE_MS;
        }
        return 10_000;
    }

    private static int tlrBossDmgPercent(int sid) {
        if (sid == 6 || sid == 21 || sid == 48 || sid == 49) return 0;
        DataMain.SkillTemplateDef st = DataMain.SKILLS.get(sid);
        DataMain.SkillLevelDef lv = st != null ? st.getLevel(1) : null;
        if (lv != null && lv.damagePercent > 0) {
            return lv.damagePercent;
        }
        if (sid == BOSS_MELEE_SKILL_ID || sid == 1) return 100;
        return 120;
    }

    private static int tlrSkillCastLockMs(int sid) {
        switch (sid) {
            case 1:
            case BOSS_MELEE_SKILL_ID: return 260;
            case 6: return 720; // Gives 2-frame Kaioken (0.25s) + zn burst ample time to return to xp.db!
            case 11: case 17: case 26: return 1020;
            case 2: case 8: case 14: return 1050;
            case 10: return 1180;
            case 5: return 1050;
            case 25: return 860;
            case 15: return 1050;
            case 13: return 1180;
            case 23: return 1020;
            case 19: return 920;
            case 20: return 1900;
            case 21: {
                DataMain.BossSkillConfig cfg21 = DataMain.getBossSkillConfig(21);
                float dur = (cfg21 != null && cfg21.durationSec > 0f) ? cfg21.durationSec : 3.2f;
                return Math.max(1050, Math.round(dur * 1000f) + 50);
            }
            case 48: return 550; // Khiên Năng Lượng Boss
            case 49: return 850; // Choáng Boss (Thái Dương Hạ San)
            default: return 950;
        }
    }

    public static final class BossSkillSlot {
        public final int skillId;       // Strictly original TLR VersionSkill ID
        public final boolean isRanged;
        public final int dmgPercent;
        public final int cooldownMs;    // Nominal CD; actual CD reads DataMain.getBossSkillConfig(skillId) live on EVERY cast!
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

    public static final class BossRuntime {
        public final WorldConfig.WorldBossSpec spec;
        public final PlayerAccount actor;       // Real abh character entity (101 poses)!
        public final GameWorld.LiveMob mob;     // Metadata mirror ONLY for cmd=110 BossList, Studio /api/state & QuestManager!

        public byte state = STATE_REST;
        public int currentPhaseIdx = 0;
        public final List<WorldConfig.BossPhaseSpec> phases;
        public boolean evolvedPhase2 = false;
        public boolean checkedCellJr50Pct = false;
        public boolean isCellJrMinion = false;
        public int parentCellBossPlayerId = -1;
        public long currentDame;
        public float homeX, homeY;

        public int targetPlayerId = 0; // 0 = no target; >0 = PlayerAccount; <0 = Disciple (-master.playerId)
        public int countChangePlayerAttack = 0;
        public int targetCountChangePlayerAttack = 15;
        public long lastCombatActivityMs = 0L;
        public long lastTimeAttackMs = 0L;
        public long nextSpecialSkillAtMs = 0L;
        public long lastTeleportMs = 0L;
        public long castLockUntilMs = 0L;
        public long lastMovePacketMs = 0L;

        // Map-wide roaming state when no player is within aggro range
        public boolean roamActive = false;
        public boolean roamFlyMode = false;
        public float roamDestX = -1f;
        public float roamFlyAltitude = 120f;
        public long nextRoamAtMs = 0L;
        public long roamDeadlineMs = 0L;

        // Phó bản Doanh Trại instance-scoped 101-pose Boss flags
        public boolean isDungeonBoss = false;
        public int dungeonInstanceId = -1;

        // Broly.java special angry/resetPoint state
        public final boolean isBaseBroly;
        public final boolean isFutureBossTier;
        public int brolyHitCount = 0;
        public int brolyNextResetHits = 12;

        // Intro / Talk / Dying timers
        public int talkStep = 0;
        public long stateUntilMs = 0L;
        public long nextMidTalkMs = 0L;
        public long lastDodgeChatMs = 0L;
        public long lastPlayerDamageAtMs = 0L;

        // Active channels / buffs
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

        public final List<BossSkillSlot> skillsAttack = new ArrayList<>();
        public final List<BossSkillSlot> skillsSpecial = new ArrayList<>();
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
            this.isBaseBroly = nm.equals("Broly") && spec.mobTemplateId == 33;
            this.isFutureBossTier = (spec.level >= 75);

            if (nm.contains("Xên") || nm.contains("Cell")) {
                this.talkBefore = new String[]{"Cơ thể hoàn mỹ của Xên sẽ nghiền nát tất cả!!", "Bước lên võ đài chịu chết đi!"};
                this.talkMiddle = new String[]{"Kamehameha của ta còn mạnh hơn cả Goku!", "Tế bào Saiyan và Namek đang sôi sục!!", "Quá yếu ớt!"};
                this.talkAfter = new String[]{this.phases.size() > 1 ? "Hấp thụ hoàn tất! Tiến hóa lên cấp độ tiếp theo!!" : "Không thể nào... cơ thể hoàn mỹ của ta...!!"};
            } else if ("APK_19_20".equals(spec.squadKey) || "PIC_POC_KK".equals(spec.squadKey) || nm.contains("APK") || nm.contains("Android")) {
                this.talkBefore = new String[]{"Dữ liệu chiến đấu của ngươi đã phân tích xong!", "Để xem ngươi trụ được bao lâu!"};
                this.talkMiddle = new String[]{"Hấp thụ năng lượng!", "Mục tiêu đã bị khóa!", "Ngươi không thể thắng người máy đâu!"};
                this.talkAfter = new String[]{"Hệ thống... quá tải năng lượng rồi..."};
            } else if (nm.contains("Broly")) {
                this.talkBefore = new String[]{"Tránh xa ta ra đừng để ta nóng!!", "Kakarot!! Sức mạnh Saiyan đang trào dâng!!"};
                this.talkMiddle = new String[]{"Hahaha! Chỉ có bấy nhiêu thôi sao?!", "Kakarot!! Ta sẽ nghiền nát tất cả!", "Mi làm ta nổi giận rồi đấy!!"};
                this.talkAfter = new String[]{"Các ngươi chờ đấy, ta sẽ quay lại sau!"};
            } else if (nm.contains("Fide") || nm.contains("Frieza") || nm.contains("Cooler") || nm.contains("Zarbon") || nm.contains("Dodoria") || nm.contains("Kiwi")) {
                this.talkBefore = new String[]{"Xem bản lĩnh của ngươi tới đâu nào!", "Các ngươi tới số mới gặp phải bản đại vương!"};
                this.talkMiddle = new String[]{"Ta chính là bá chủ vũ trụ!", "Đỡ lấy Đĩa Hủy Diệt này!!", "Quá chậm chạp!"};
                this.talkAfter = new String[]{this.phases.size() > 1 ? "Ác quỷ biến hình, hêy aaa......." : "Không thể tin nổi... ta lại bại dưới tay ngươi..."};
            } else if ("GINYU".equals(spec.squadKey)) {
                this.talkBefore = new String[]{"Tiểu đội Sát Thủ Ginyu xin trình diện!", "Chuẩn bị chịu trận đi!"};
                this.talkMiddle = new String[]{"Đội hình tấn công chớp nhoáng!", "Ngươi không thoát khỏi Tiểu đội Ginyu đâu!"};
                this.talkAfter = new String[]{"Ngài Fide... xin hãy báo thù cho chúng thần..."};
            } else if ("BARDOCK".equals(spec.squadKey) || nm.contains("Raditz")) {
                this.talkBefore = new String[]{"Chiến binh Saiyan tinh nhuệ xuất kích!", "Muốn bước qua đây hãy thắng bọn ta trước!"};
                this.talkMiddle = new String[]{"Đỡ đòn chưởng Saiyan này!!", "Niềm kiêu hãnh chiến binh Saiyan bất diệt!"};
                this.talkAfter = new String[]{this.phases.size() > 1 ? "Nappa!! Tiếp ứng ngay!!" : "Khá lắm chiến binh..."};
            } else if (nm.contains("Piccolo") || nm.contains("Garlic")) {
                this.talkBefore = new String[]{"Thế giới này sẽ thuộc về Đại Ma Vương!", "Lũ sâu kiến dám ngáng đường ta sao?!"};
                this.talkMiddle = new String[]{"Ma Quang Sát Pháo!!", "Sức mạnh bóng tối vô biên!"};
                this.talkAfter = new String[]{"Không thể nào... ta sẽ còn tái sinh!"};
            } else if (nm.contains("Jiren") || nm.contains("Black") || nm.contains("Omega") || nm.contains("Janemba") || nm.contains("Bojack")) {
                this.talkBefore = new String[]{"Sức mạnh tuyệt đối không dung thứ kẻ yếu!", "Bước lên đây nếu ngươi dám đối đầu ta!"};
                this.talkMiddle = new String[]{"Hãy nếm thử uy lực thần thánh!!", "Ngươi khá đấy, nhưng vẫn chưa đủ đâu!", "Biến mất đi!!"};
                this.talkAfter = new String[]{this.phases.size() > 1 ? "Ta sẽ tung toàn bộ 100% sức mạnh thật sự!!" : "Thật đáng kinh ngạc... ngươi đã vượt qua giới hạn rồi!"};
            } else {
                this.talkBefore = new String[]{"Ai to gan dám bước vào lãnh địa của " + nm + "?!", "Muốn qua đây thì hãy thắng ta trước đã!"};
                this.talkMiddle = new String[]{"Xem tuyệt kỹ của " + nm + " đây!!", "Đừng hòng chạy thoát!"};
                this.talkAfter = new String[]{"Khá lắm... hôm nay ta nhận thua!"};
            }

            WorldConfig.BossPhaseSpec p2 = this.phases.size() > 1 ? this.phases.get(1) : this.phases.get(0);
            this.phase2DisplayName = p2.displayName;
            this.phase2Dame = p2.dame;
            this.phase2MaxHp = p2.maxHp;
            buildCharacterSkills(spec.allowedSkills, false, false);
        }

        private void buildCharacterSkills(int[] customAllowed, boolean hasRegen, boolean hasShield) {
            skillsAttack.clear();
            skillsSpecial.clear();

            int[] sourceSkills = (customAllowed != null && customAllowed.length > 0) ? customAllowed : ALL_17_TLR_BOSS_SKILLS;
            Set<Integer> added = new LinkedHashSet<>();
            for (int rawSid : sourceSkills) {
                int sid = (rawSid == 1) ? BOSS_MELEE_SKILL_ID : rawSid;
                if (!ALLOWED_TLR_BOSS_SKILLS.contains(sid) || !added.add(sid)) continue;
                boolean isBasic = (sid == BOSS_MELEE_SKILL_ID);
                skillsAttack.add(new BossSkillSlot(
                    sid,
                    !isBasic,
                    tlrBossDmgPercent(sid),
                    tlrSkillCooldownMs(sid),
                    tlrSkillCastLockMs(sid)
                ));
            }
            if (skillsAttack.isEmpty()) {
                skillsAttack.add(new BossSkillSlot(
                    BOSS_MELEE_SKILL_ID,
                    false,
                    tlrBossDmgPercent(BOSS_MELEE_SKILL_ID),
                    tlrSkillCooldownMs(BOSS_MELEE_SKILL_ID),
                    tlrSkillCastLockMs(BOSS_MELEE_SKILL_ID)
                ));
            }
        }
    }

    private static final Map<Integer, BossRuntime> RUNTIMES_BY_PLAYER_ID = new ConcurrentHashMap<>();
    private static long bossLoopTicks = 0L;

    private BossAiManager() {}

    private static byte determinePlanetClass(WorldConfig.WorldBossSpec spec) {
        String nm = spec.displayName != null ? spec.displayName : "";
        if (nm.contains("Piccolo") || nm.contains("Garlic") || nm.contains("Fide") || nm.contains("Cooler")
            || nm.contains("Zarbon") || nm.contains("Dodoria") || nm.contains("Kiwi") || "GINYU".equals(spec.squadKey)) {
            return 3; // Namek / Frieza spaceship (#65)
        }
        if (nm.contains("Broly") || nm.contains("Raditz") || nm.contains("Bardock") || "BARDOCK".equals(spec.squadKey)
            || nm.contains("Black") || nm.contains("Bojack")) {
            return 1; // Saiyan Round Pod (#66)
        }
        return 4; // Capsule Corp Spaceship (#64)
    }

    private static PlayerAccount createBossPlayerAccount(WorldConfig.WorldBossSpec bs) {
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
        // Slower than player (650 px/s) so low-HP players can always cleanly outrun & kite!
        acc.moveSpeed = 38L;
        acc.flySpeed = 42L;
        acc.hp = 0L;
        acc.maxHp = bs.maxHp;
        acc.mp = 1_000_000L;
        acc.maxMp = 1_000_000L;
        acc.attack = bs.dame;
        acc.defense = Math.max(0L, bs.level * 50L);
        acc.isFlying = false;
        acc.isHuge = false;
        acc.isMonkey = false;
        acc.ssjLevel = 0; // Strictly ZERO persistent aura!
        acc.pkType = 0;   // Starts Non-PK; flips to 3 on STATE_ACTIVE!
        for (Map.Entry<Integer, DataMain.SkillTemplateDef> entry : DataMain.SKILLS.entrySet()) {
            acc.skills.put(entry.getKey(), entry.getValue().maxLevel()); // Lv.1 for Boss skills, Lv.7 for #1 melee wire anim!
        }
        acc.selectedSkillId = 1;
        return acc;
    }

    public static void initBosses() {
        // Despawn any previously active character-bosses from zones before rebuilding
        for (BossRuntime old : RUNTIMES_BY_PLAYER_ID.values()) {
            if (old.actor.hp > 0) {
                GameWorld.ZoneInstance oz = GameWorld.getZone(old.actor.mapId, old.actor.zoneId);
                broadcastBossExitMap(oz, old.actor.playerId, (byte) 0);
            }
        }
        RUNTIMES_BY_PLAYER_ID.clear();
        GameWorld.ACTIVE_WORLD_BOSSES.clear();
        long now = System.currentTimeMillis();

        List<BossRuntime> ordered = new ArrayList<>();
        for (WorldConfig.WorldBossSpec bs : WorldConfig.WORLD_BOSSES) {
            DataMain.MapDef md = DataMain.MAPS.get(bs.mapId);
            if (md == null) continue;

            PlayerAccount actor = createBossPlayerAccount(bs);

            // Metadata mirror for cmd=110 Boss List, Studio /api/state, and QuestManager.onMobKilled
            GameWorld.LiveMob meta = new GameWorld.LiveMob();
            meta.mobId = actor.playerId;
            meta.templateId = bs.mobTemplateId;
            meta.variantId = 0;
            meta.level = bs.level;
            meta.baseMaxHp = bs.maxHp;
            meta.maxHp = bs.maxHp;
            meta.hp = 0L;
            meta.isWorldBoss = true;
            meta.worldBossId = bs.id;
            meta.bossDisplayName = bs.displayName;
            meta.bossMapId = bs.mapId;
            meta.bossRespawnMinutes = bs.respawnMinutes;
            meta.bossSpecialDrops = bs.specialDropItems;

            BossRuntime rt = new BossRuntime(bs, actor, meta);
            RUNTIMES_BY_PLAYER_ID.put(actor.playerId, rt);
            GameWorld.ACTIVE_WORLD_BOSSES.add(meta);
            ordered.add(rt);
        }

        Set<String> spawnedSquads = new HashSet<>();
        for (BossRuntime rt : ordered) {
            if (rt.spec.squadKey != null) {
                if (spawnedSquads.add(rt.spec.squadKey)) {
                    spawnSquadIntoWorld(rt.spec.squadKey, now, false);
                }
            } else {
                spawnBossIntoWorld(rt, now, false);
            }
        }
    }

    public static BossRuntime getBossByPlayerId(int bossPlayerId) {
        return RUNTIMES_BY_PLAYER_ID.get(bossPlayerId);
    }

    public static BossRuntime getRuntimeByWorldBossId(int worldBossId) {
        return RUNTIMES_BY_PLAYER_ID.get(BOSS_PLAYER_ID_BASE + worldBossId);
    }

    public static void forceSpawnNow(BossRuntime rt) {
        if (rt == null) return;
        long now = System.currentTimeMillis();
        if (rt.spec.squadKey != null) {
            spawnSquadIntoWorld(rt.spec.squadKey, now, true);
        } else {
            spawnBossIntoWorld(rt, now, true);
        }
    }

    public static boolean isBossPresentInZone(BossRuntime rt, GameWorld.ZoneInstance z) {
        if (rt == null || z == null) return false;
        if (rt.actor.mapId != z.mapId || rt.actor.zoneId != z.zoneId) return false;
        return rt.state == STATE_SQUAD_STANDBY
            || rt.state == STATE_JOIN_ARRIVE
            || rt.state == STATE_TALK_BEFORE
            || rt.state == STATE_ACTIVE
            || rt.state == STATE_TRANSFORMING
            || rt.state == STATE_DYING
            || rt.state == STATE_CELL_WAIT_JR
            || rt.state == STATE_PHASE_TALK;
    }

    public static boolean isBossAttackableInZone(BossRuntime rt, GameWorld.ZoneInstance z) {
        return isBossPresentInZone(rt, z) && rt.actor.hp > 0L && rt.actor.pkType == 3 && rt.state == STATE_ACTIVE;
    }

    public static BossRuntime findAttackableBossInZone(GameWorld.ZoneInstance z, int targetPlayerId) {
        BossRuntime rt = RUNTIMES_BY_PLAYER_ID.get(targetPlayerId);
        return isBossAttackableInZone(rt, z) ? rt : null;
    }

    public static boolean hasAnyBossInZone(int mapId, int zoneId) {
        for (BossRuntime rt : RUNTIMES_BY_PLAYER_ID.values()) {
            if (rt.actor.mapId == mapId && rt.actor.zoneId == zoneId
                && rt.actor.hp > 0L && rt.state != STATE_REST && rt.state != STATE_DYING) {
                return true;
            }
        }
        return false;
    }

    public static BossRuntime findNearestAttackableBossInZone(GameWorld.ZoneInstance z, float px, float py, float maxRx, float maxRy) {
        BossRuntime best = null;
        double bestDist = Double.MAX_VALUE;
        for (BossRuntime rt : RUNTIMES_BY_PLAYER_ID.values()) {
            if (!isBossAttackableInZone(rt, z)) continue;
            if (Math.abs(rt.actor.x - px) > maxRx || Math.abs(rt.actor.y - py) > maxRy) continue;
            double d = Math.hypot(rt.actor.x - px, rt.actor.y - py);
            if (d < bestDist) {
                bestDist = d;
                best = rt;
            }
        }
        return best;
    }

    public static List<BossRuntime> findAttackableBossesNear(GameWorld.ZoneInstance z, float cx, float cy, float radius) {
        List<BossRuntime> list = new ArrayList<>();
        for (BossRuntime rt : RUNTIMES_BY_PLAYER_ID.values()) {
            if (isBossAttackableInZone(rt, z) && Math.hypot(rt.actor.x - cx, rt.actor.y - cy) <= radius) {
                list.add(rt);
            }
        }
        return list;
    }

    private static List<BossRuntime> getSquadMembers(String squadKey) {
        List<BossRuntime> list = new ArrayList<>();
        if (squadKey == null) return list;
        for (BossRuntime rt : RUNTIMES_BY_PLAYER_ID.values()) {
            if (squadKey.equals(rt.spec.squadKey)) list.add(rt);
        }
        list.sort(Comparator.comparingInt(a -> a.spec.squadOrder));
        return list;
    }

    public static void spawnSquadIntoWorld(String squadKey, long now, boolean announceWorld) {
        List<BossRuntime> members = getSquadMembers(squadKey);
        if (members.isEmpty()) return;
        BossRuntime leader = members.get(0);
        boolean questFixedZone = (leader.spec.level <= 65);
        byte sharedZone = questFixedZone ? 0 : (byte) ThreadLocalRandom.current().nextInt(3);

        int chosenMapId = leader.spec.mapId;
        float baseSquadX = leader.spec.x;
        if (!leader.spec.spawnLocations.isEmpty()) {
            WorldConfig.SpawnLocation loc = leader.spec.spawnLocations.get(
                ThreadLocalRandom.current().nextInt(leader.spec.spawnLocations.size())
            );
            chosenMapId = loc.mapId;
            baseSquadX = loc.x;
        }
        DataMain.MapDef md = DataMain.MAPS.get(chosenMapId);
        if (md != null) {
            baseSquadX = Math.max(240f, Math.min(md.pixelW - 900f, baseSquadX));
        }

        for (BossRuntime member : members) {
            float memberX = baseSquadX + member.spec.squadOrder * 165f;
            spawnBossIntoWorldAt(member, chosenMapId, memberX, sharedZone, now, false, member.spec.squadOrder > 0);
        }
        if (announceWorld && md != null) {
            TlrServerMain.broadcastWorldNotice("Tiểu đội Boss (" + leader.actor.name + " và đồng đội) vừa xuất hiện tại " + md.name + "!");
        }
    }

    private static float charGroundY(DataMain.MapDef md, float x) {
        return (md != null ? md.findGroundY(x) : 285f) + 68f;
    }

    private static void syncMetadataMirror(BossRuntime rt) {
        rt.mob.bossDisplayName = rt.actor.name;
        rt.mob.bossMapId = rt.actor.mapId;
        rt.mob.bossZoneId = rt.actor.zoneId;
        rt.mob.x = rt.actor.x;
        rt.mob.y = rt.actor.y;
        rt.mob.hp = rt.actor.hp;
        rt.mob.maxHp = rt.actor.maxHp;
    }

    public static void spawnBossIntoWorld(BossRuntime rt, long now, boolean announceWorld) {
        boolean questFixedZone = (rt.spec.level <= 65);
        byte chosenZone = questFixedZone ? 0 : (byte) ThreadLocalRandom.current().nextInt(3);
        int chosenMapId = rt.spec.mapId;
        float chosenX = rt.spec.x;
        if (!rt.spec.spawnLocations.isEmpty()) {
            WorldConfig.SpawnLocation loc = rt.spec.spawnLocations.get(
                ThreadLocalRandom.current().nextInt(rt.spec.spawnLocations.size())
            );
            chosenMapId = loc.mapId;
            chosenX = loc.x;
        }
        spawnBossIntoWorldAt(rt, chosenMapId, chosenX, chosenZone, now, announceWorld, false);
    }

    private static void spawnBossIntoWorldOnZone(BossRuntime rt, byte chosenZone, long now, boolean announceWorld, boolean squadStandby) {
        spawnBossIntoWorldAt(rt, rt.spec.mapId, rt.spec.x, chosenZone, now, announceWorld, squadStandby);
    }

    private static void spawnBossIntoWorldAt(BossRuntime rt, int targetMapId, float targetX, byte chosenZone, long now, boolean announceWorld, boolean squadStandby) {
        DataMain.MapDef md = DataMain.MAPS.get(targetMapId);
        if (md == null) return;

        // Clean up any leftover Cell Jr minions from a previous run
        clearCellJrMinionsForParent(rt.actor.playerId);

        // Despawn previous actor if somehow still present
        GameWorld.ZoneInstance prevZ = GameWorld.getZone(rt.actor.mapId, rt.actor.zoneId);
        broadcastBossExitMap(prevZ, rt.actor.playerId, (byte) 0);

        float sx = Math.max(180f, Math.min(md.pixelW - 180f, targetX));
        float groundY = charGroundY(md, sx);

        rt.currentPhaseIdx = 0;
        rt.evolvedPhase2 = false;
        rt.checkedCellJr50Pct = false;
        rt.berserkActive = false;
        rt.nextDrainAtMs = 0L;
        rt.nextIdleRegenAtMs = 0L;
        WorldConfig.BossPhaseSpec p0 = rt.phases.isEmpty()
            ? new WorldConfig.BossPhaseSpec(rt.spec.displayName, rt.spec.charDataId, rt.spec.avatarIconId, rt.spec.mobTemplateId, rt.spec.dame, rt.spec.maxHp, rt.spec.specialDropItems)
            : rt.phases.get(0);

        rt.currentDame = Math.max(100L, p0.dame);
        rt.brolyHitCount = 0;
        rt.brolyNextResetHits = ThreadLocalRandom.current().nextInt(10, 16);

        PlayerAccount a = rt.actor;
        a.name = p0.displayName;
        a.bossCharDataId = p0.charDataId;
        a.bossAvatarIconId = p0.avatarIconId;
        a.mapId = targetMapId;
        a.zoneId = chosenZone;
        a.x = sx;
        a.y = groundY;
        a.maxHp = p0.maxHp;
        a.hp = p0.maxHp;
        a.maxMp = 1_000_000L;
        a.mp = 1_000_000L;
        a.attack = rt.currentDame;
        a.isFlying = false;
        a.ssjLevel = 0;
        a.pkType = 0; // Starts Non-PK during Capsule arrival / Standby / Intro chat!
        a.blindUntilMs = 0L;
        a.bindUntilMs = 0L;
        a.sleepUntilMs = 0L;
        a.socolaUntilMs = 0L;
        a.socolaBonusPct = 0;

        rt.homeX = sx;
        rt.homeY = groundY;
        rt.mob.templateId = p0.mobTemplateId;
        rt.mob.bossSpecialDrops = p0.dropItems;
        rt.mob.respawnAtMs = 0L;
        syncMetadataMirror(rt);

        rt.targetPlayerId = 0;
        rt.countChangePlayerAttack = 0;
        rt.targetCountChangePlayerAttack = ThreadLocalRandom.current().nextInt(12, 22);
        rt.lastCombatActivityMs = now;
        rt.lastTimeAttackMs = now;
        rt.castLockUntilMs = 0L;
        rt.roamActive = false;
        rt.roamDestX = -1f;
        rt.nextRoamAtMs = now + ThreadLocalRandom.current().nextLong(BOSS_ROAM_MIN_WAIT_MS, BOSS_ROAM_MAX_WAIT_MS + 1L);
        rt.talkStep = 0;
        rt.kaiokenUntilMs = 0L;
        rt.shieldUntilMs = 0L;
        rt.regenUntilMs = 0L;
        rt.mafubaUntilMs = 0L;
        rt.transformTriggerAttacker = null;
        rt.finalKiller = null;
        rt.lastPlayerDamageAtMs = now;
        for (BossSkillSlot s : rt.skillsAttack) {
            s.lastUseMs = 0L;
            s.nextReadyAtMs = 0L;
            s.useCount = 0;
        }
        for (BossSkillSlot s : rt.skillsSpecial) {
            s.lastUseMs = 0L;
            s.nextReadyAtMs = 0L;
            s.useCount = 0;
        }

        GameWorld.ZoneInstance z = GameWorld.getZone(a.mapId, chosenZone);
        if (squadStandby) {
            rt.state = STATE_SQUAD_STANDBY;
            rt.stateUntilMs = 0L;
            broadcastBossSpawn(z, rt, true);
        } else if (!z.players.isEmpty()) {
            rt.state = STATE_JOIN_ARRIVE;
            rt.stateUntilMs = now + 950L;
            broadcastBossSpawn(z, rt, true);
        } else {
            // Zone currently empty: wait for challenger, then flip to PK=3 after intro chat!
            rt.state = STATE_TALK_BEFORE;
            rt.talkStep = 0;
            rt.stateUntilMs = 0L;
        }

        if (announceWorld && !rt.isDungeonBoss && !rt.isCellJrMinion && rt.spec.squadKey == null) {
            TlrServerMain.broadcastWorldNotice("BOSS " + a.name + " vừa xuất hiện tại " + md.name + "!");
        }
    }

    /** Sends Boss abh character to a newly-entering player via cmd=25 + cmd=52 sub=16. */
    public static void syncBossesOnJoinZone(Connection conn, GameWorld.ZoneInstance z) {
        if (conn == null || z == null) return;
        long now = System.currentTimeMillis();
        for (BossRuntime rt : RUNTIMES_BY_PLAYER_ID.values()) {
            if (!isBossPresentInZone(rt, z) || rt.state == STATE_DYING) continue;
            PacketWriter.send(conn, 25, out -> PacketWriter.writePlayerDataDivery(out, rt.actor, false, (byte) 0));
            PacketWriter.send(conn, 52, out -> {
                out.writeByte(16);
                out.writeInt(rt.actor.playerId);
                out.writeLong(rt.actor.mp);
                out.writeLong(rt.actor.maxMp);
            });
            if (now < rt.kaiokenUntilMs) {
                int rem = (int) Math.max(500L, rt.kaiokenUntilMs - now);
                PacketWriter.send(conn, 18, out -> {
                    out.writeInt(rt.actor.playerId);
                    out.writeByte(6);
                    out.writeByte(0);
                    out.writeInt(rem);
                });
            }
            if (now < rt.shieldUntilMs) {
                int sRem = (int) Math.max(500L, rt.shieldUntilMs - now);
                PacketWriter.send(conn, 18, out -> {
                    out.writeInt(rt.actor.playerId);
                    out.writeByte(16);
                    out.writeByte(0);
                    out.writeInt(sRem);
                });
            }
        }
    }

    private static void broadcastBossSpawn(GameWorld.ZoneInstance z, BossRuntime rt, boolean capsuleLanding) {
        if (z == null || z.players.isEmpty()) return;
        final byte enterType = (byte) (capsuleLanding ? 1 : 0);
        z.broadcast(25, out -> PacketWriter.writePlayerDataDivery(out, rt.actor, false, enterType));
        z.broadcast(52, out -> {
            out.writeByte(16);
            out.writeInt(rt.actor.playerId);
            out.writeLong(rt.actor.mp);
            out.writeLong(rt.actor.maxMp);
        });
    }

    private static void broadcastBossExitMap(GameWorld.ZoneInstance z, int bossPlayerId, byte exitType) {
        if (z == null || z.players.isEmpty()) return;
        z.broadcast(51, out -> {
            out.writeInt(bossPlayerId);
            out.writeByte(exitType);
        });
    }

    private static void setBossPkType(GameWorld.ZoneInstance z, BossRuntime rt, byte pkType) {
        rt.actor.pkType = pkType;
        if (z != null && !z.players.isEmpty()) {
            z.broadcast(79, out -> {
                out.writeByte(3);
                out.writeInt(rt.actor.playerId);
                out.writeByte(pkType);
            });
        }
    }

    public static void broadcastBossChat(GameWorld.ZoneInstance z, int bossPlayerId, String text) {
        if (z == null || z.players.isEmpty() || text == null || text.isEmpty()) return;
        z.broadcast(5, out -> {
            out.writeByte(0);
            out.writeInt(bossPlayerId);
            out.writeUTF(text);
        });
    }

    private static void broadcastBossHpUpdate(GameWorld.ZoneInstance z, BossRuntime rt) {
        syncMetadataMirror(rt);
        if (z == null || z.players.isEmpty()) return;
        z.broadcast(52, out -> {
            out.writeByte(5);
            out.writeInt(rt.actor.playerId);
            out.writeLong(rt.actor.hp);
            out.writeLong(rt.actor.maxHp);
        });
    }

    private static void broadcastBossMove(GameWorld.ZoneInstance z, BossRuntime rt, float destX, float destY, boolean flying, boolean isSensor, long now) {
        rt.actor.x = destX;
        rt.actor.y = destY;
        rt.actor.isFlying = flying;
        rt.lastMovePacketMs = now;
        syncMetadataMirror(rt);
        if (z == null || z.players.isEmpty()) return;
        // CRITICAL: The 5th parameter of cmd=82 on Client (ady.m -> abh.b(bl3)) is Box2D fixture.setSensor!
        // Never send true on ground or Box2D gravity drops the Boss straight through solid terrain!
        // Client abx.smoothStepBoss glides (X, Y) smoothly with ZERO cmd=16 hard-snaps or sonic clones!
        final boolean safeSensor = false;
        z.broadcast(82, out -> {
            out.writeInt(rt.actor.playerId);
            out.writeFloat(destX);
            out.writeFloat(destY);
            out.writeBoolean(flying);
            out.writeBoolean(safeSensor);
        });
    }

    private static void broadcastBossTeleport(GameWorld.ZoneInstance z, BossRuntime rt, float destX, float destY, boolean flying, long now) {
        rt.actor.x = destX;
        rt.actor.y = destY;
        rt.actor.isFlying = flying;
        rt.lastMovePacketMs = now;
        syncMetadataMirror(rt);
        if (z == null || z.players.isEmpty()) return;
        z.broadcast(79, out -> {
            out.writeByte(0);
            out.writeInt(rt.actor.playerId);
            out.writeByte(flying ? 1 : 0);
        });
        z.broadcast(16, out -> {
            out.writeInt(rt.actor.playerId);
            out.writeFloat(destX);
            out.writeFloat(destY);
        });
        z.broadcast(82, out -> {
            out.writeInt(rt.actor.playerId);
            out.writeFloat(destX);
            out.writeFloat(destY);
            out.writeBoolean(flying);
            out.writeBoolean(false);
        });
    }

    /** Called every 100ms (10 Hz) on GameWorld.SCHEDULER — exact NRO Boss loop! */
    public static void tickAllBosses(long now) {
        bossLoopTicks++;
        Set<String> checkedRespawnSquads = null;
        Set<String> checkedIdleSquads = null;

        for (BossRuntime rt : RUNTIMES_BY_PLAYER_ID.values()) {
            try {
                if (rt.state == STATE_REST) {
                    if (rt.isDungeonBoss) {
                        continue; // Phó bản Doanh Trại Bosses never auto-respawn inside an active run!
                    }
                    if (rt.spec.squadKey != null) {
                        if (checkedRespawnSquads == null) checkedRespawnSquads = new HashSet<>();
                        if (checkedRespawnSquads.add(rt.spec.squadKey)) {
                            List<BossRuntime> members = getSquadMembers(rt.spec.squadKey);
                            boolean allReady = !members.isEmpty();
                            for (BossRuntime mem : members) {
                                if (mem.state != STATE_REST || mem.mob.respawnAtMs <= 0L || now < mem.mob.respawnAtMs) {
                                    allReady = false;
                                    break;
                                }
                            }
                            if (allReady) {
                                spawnSquadIntoWorld(rt.spec.squadKey, now, true);
                            }
                        }
                    } else if (rt.mob.respawnAtMs > 0L && now >= rt.mob.respawnAtMs) {
                        spawnBossIntoWorld(rt, now, true);
                    }
                    continue;
                }

                GameWorld.ZoneInstance z = GameWorld.getZone(rt.actor.mapId, rt.actor.zoneId);

                if (rt.state == STATE_DYING) {
                    if (now >= rt.stateUntilMs) {
                        finalizeBossDeathAndDespawn(z, rt, now);
                    }
                    continue;
                }

                // 15-Minute No-Damage Idle Reset: if nobody deals damage to a World Boss / Squad for 15 minutes,
                // automatically despawn and spawn a fresh Boss / Squad (new random map if configured, announced once)!
                if (!rt.isDungeonBoss && !rt.isCellJrMinion) {
                    if (rt.spec.squadKey != null) {
                        if (checkedIdleSquads == null) checkedIdleSquads = new HashSet<>();
                        if (checkedIdleSquads.add(rt.spec.squadKey)) {
                            List<BossRuntime> members = getSquadMembers(rt.spec.squadKey);
                            long latestSquadDmg = 0L;
                            for (BossRuntime mem : members) {
                                if (mem.lastPlayerDamageAtMs > latestSquadDmg) {
                                    latestSquadDmg = mem.lastPlayerDamageAtMs;
                                }
                            }
                            if (latestSquadDmg > 0L && now - latestSquadDmg >= BOSS_IDLE_RESET_MS) {
                                spawnSquadIntoWorld(rt.spec.squadKey, now, true);
                                continue;
                            }
                        }
                    } else if (rt.lastPlayerDamageAtMs > 0L && now - rt.lastPlayerDamageAtMs >= BOSS_IDLE_RESET_MS) {
                        spawnBossIntoWorld(rt, now, true);
                        continue;
                    }
                }

                if (rt.state == STATE_SQUAD_STANDBY) {
                    continue;
                }

                // Tick Mafuba DoT on Boss if sealed
                if (rt.mafubaUntilMs > 0L && rt.actor.hp > 0L) {
                    if (now >= rt.mafubaUntilMs) {
                        rt.mafubaUntilMs = 0L;
                    } else if (now >= rt.nextMafubaTickMs) {
                        rt.nextMafubaTickMs = now + 1000L;
                        long dot = Math.min(rt.actor.hp - 1L, Math.max(1L, rt.mafubaTrueDmgPerSec));
                        if (dot > 0L) {
                            rt.actor.hp -= dot;
                            broadcastBossHpUpdate(z, rt);
                        }
                    }
                }

                // Expire Kaioken (#6) flame cleanly
                if (rt.kaiokenUntilMs > 0L && now >= rt.kaiokenUntilMs) {
                    rt.kaiokenUntilMs = 0L;
                    if (!z.players.isEmpty()) {
                        z.broadcast(18, out -> {
                            out.writeInt(rt.actor.playerId);
                            out.writeByte(6);
                            out.writeByte(1);
                        });
                    }
                }

                // Expire Khiên Năng Lượng Boss (#48) cleanly when durationSec elapses
                if (rt.shieldUntilMs > 0L && now >= rt.shieldUntilMs) {
                    rt.shieldUntilMs = 0L;
                    if (!z.players.isEmpty()) {
                        z.broadcast(18, out -> {
                            out.writeInt(rt.actor.playerId);
                            out.writeByte(16);
                            out.writeByte(1);
                        });
                    }
                }

                // Tick Tái tạo năng lượng channel (heals +6% MaxHP every 800ms via cmd=52 sub=5!)
                if (rt.regenUntilMs > 0L) {
                    if (now >= rt.regenUntilMs || rt.actor.hp >= rt.actor.maxHp) {
                        rt.regenUntilMs = 0L;
                        if (!z.players.isEmpty()) {
                            z.broadcast(18, out -> {
                                out.writeInt(rt.actor.playerId);
                                out.writeByte(21);
                                out.writeByte(1);
                            });
                        }
                    } else if (now >= rt.nextRegenTickMs) {
                        rt.nextRegenTickMs = now + 800L;
                        long heal = Math.max(500L, (rt.actor.maxHp * 6L) / 100L);
                        rt.actor.hp = Math.min(rt.actor.maxHp, rt.actor.hp + heal);
                        broadcastBossHpUpdate(z, rt);
                    }
                    continue;
                }

                if (rt.state == STATE_TRANSFORMING) {
                    if (now >= rt.stateUntilMs) {
                        completeNextPhaseEvolution(z, rt, now);
                    }
                    continue;
                }

                if (rt.state == STATE_PHASE_TALK) {
                    if (now >= rt.stateUntilMs) {
                        int nextPid = (rt.transformTriggerAttacker != null && rt.transformTriggerAttacker.hp > 0L)
                            ? rt.transformTriggerAttacker.playerId
                            : 0;
                        if (nextPid == 0) {
                            PlayerAccount chal = pickNearestLivingPlayer(z, rt.actor.x, rt.actor.y, 1200f);
                            if (chal != null) nextPid = chal.playerId;
                        }
                        engageActiveCombat(z, rt, nextPid, now);
                    }
                    continue;
                }

                if (rt.state == STATE_CELL_WAIT_JR) {
                    int aliveJr = countAliveCellJrMinions(rt.actor.playerId);
                    if (aliveJr <= 0) {
                        broadcastBossChat(z, rt.actor.playerId, "Cái gì?! 7 đứa Xên Con đều bị hạ hết rồi sao?! Đích thân ta sẽ kết liễu ngươi!!");
                        PlayerAccount chal = pickNearestLivingPlayer(z, rt.actor.x, rt.actor.y, 1200f);
                        engageActiveCombat(z, rt, chal != null ? chal.playerId : 0, now);
                    } else if (z.players.isEmpty() && now - rt.lastCombatActivityMs > 45_000L) {
                        clearCellJrMinionsForParent(rt.actor.playerId);
                        rt.checkedCellJr50Pct = false;
                        rt.actor.hp = rt.actor.maxHp;
                        rt.state = STATE_TALK_BEFORE;
                        rt.talkStep = 0;
                        syncMetadataMirror(rt);
                    }
                    continue;
                }

                if (z.players.isEmpty()) {
                    // Reset full HP & return to Non-PK intro state if players abandon the map for > 15s
                    if ((rt.actor.hp < rt.actor.maxHp || rt.state == STATE_ACTIVE) && now - rt.lastCombatActivityMs > 15_000L) {
                        rt.actor.hp = rt.actor.maxHp;
                        rt.targetPlayerId = 0;
                        if (!rt.isCellJrMinion) {
                            rt.actor.pkType = 0;
                            rt.state = STATE_TALK_BEFORE;
                            rt.talkStep = 0;
                            rt.stateUntilMs = 0L;
                        }
                        syncMetadataMirror(rt);
                    }
                    continue;
                }

                if (rt.state == STATE_JOIN_ARRIVE) {
                    if (now >= rt.stateUntilMs) {
                        rt.state = STATE_TALK_BEFORE;
                        rt.talkStep = 0;
                        rt.stateUntilMs = now;
                    }
                    continue;
                }

                if (rt.state == STATE_TALK_BEFORE) {
                    tickTalkBefore(z, rt, now);
                    continue;
                }

                if (rt.state == STATE_ACTIVE) {
                    tickActiveCombat(z, rt, now);
                }
            } catch (Exception e) {
                System.err.println("[BossAiManager] tick error on " + rt.actor.name + ": " + e);
            }
        }
    }

    private static void tickTalkBefore(GameWorld.ZoneInstance z, BossRuntime rt, long now) {
        PlayerAccount challenger = pickNearestLivingPlayer(z, rt.actor.x, rt.actor.y, (float) BOSS_DETECT_RANGE);
        if (challenger == null) {
            if (rt.talkStep > 0) {
                rt.talkStep = 0;
                rt.stateUntilMs = 0L;
            }
            DataMain.MapDef md = DataMain.MAPS.get(rt.actor.mapId);
            if (md != null) {
                tickMapRoam(z, rt, md, now);
            }
            return;
        }
        if (rt.roamActive || rt.actor.isFlying) {
            rt.roamActive = false;
            DataMain.MapDef md = DataMain.MAPS.get(rt.actor.mapId);
            float gY = md != null ? (md.findSurfaceBelow(rt.actor.x, rt.actor.y + 85f) + 68f) : rt.actor.y;
            broadcastBossMove(z, rt, rt.actor.x, gY, false, false, now);
        }
        if (now < rt.stateUntilMs) return;

        int totalLines = Math.max(1, rt.talkBefore.length);
        long stepDurationMs = Math.max(1_500L, BOSS_TALK_BEFORE_TOTAL_MS / totalLines); // 2 lines * 2500ms = exact 5.0s!
        if (rt.talkStep < rt.talkBefore.length) {
            broadcastBossChat(z, rt.actor.playerId, rt.talkBefore[rt.talkStep]);
            rt.talkStep++;
            rt.stateUntilMs = now + stepDurationMs;
            return;
        }

        engageActiveCombat(z, rt, challenger.playerId, now);
    }

    private static void engageActiveCombat(GameWorld.ZoneInstance z, BossRuntime rt, int targetPid, long now) {
        rt.state = STATE_ACTIVE;
        rt.targetPlayerId = targetPid;
        rt.lastCombatActivityMs = now;
        rt.lastTimeAttackMs = 0L;
        rt.nextSpecialSkillAtMs = 0L;
        rt.lastTeleportMs = now - BOSS_TELEPORT_CD_MS; // Ready to Instant-Teleport on engagement!
        rt.nextMidTalkMs = now + ThreadLocalRandom.current().nextLong(9_000L, 16_000L);
        if (rt.spec.drainHpPct > 0) {
            long minD = Math.max(2L, rt.spec.drainMinSec) * 1000L;
            long maxD = Math.max(minD, rt.spec.drainMaxSec * 1000L);
            rt.nextDrainAtMs = now + (minD == maxD ? minD : ThreadLocalRandom.current().nextLong(minD, maxD + 1L));
        }

        // Shuffle the non-basic Boss skills (boss2..boss17) and stagger their initial readiness gently;
        // every time a skill is cast, markCast(now) dynamically rolls a fresh 5s-15s random cooldown!
        List<BossSkillSlot> nonBasics = new ArrayList<>();
        for (BossSkillSlot s : rt.skillsAttack) {
            s.useCount = 0;
            if (s.skillId == BOSS_MELEE_SKILL_ID || s.skillId == 1) {
                s.lastUseMs = 0L;
                s.nextReadyAtMs = 0L;
            } else {
                nonBasics.add(s);
            }
        }
        Collections.shuffle(nonBasics, ThreadLocalRandom.current());
        for (int i = 0; i < nonBasics.size(); i++) {
            BossSkillSlot s = nonBasics.get(i);
            if (s.skillId == 21 || s.skillId == 48 || s.skillId == 49) {
                // Tactical long-CD skills (Hồi máu / Khiên / Choáng) start with a fair initial window (10s-24s)
                // so Bosses do not spam all 3 crowd-control/shield skills on second 0 of combat!
                DataMain.BossSkillConfig cfg = DataMain.getBossSkillConfig(s.skillId);
                long baseCap = (cfg != null)
                    ? Math.round((cfg.useRandomCd ? cfg.minCdSec : cfg.cdSec) * 1000.0)
                    : 30_000L;
                long minInit = Math.min(Math.max(1500L, baseCap), 10_000L);
                long maxInit = Math.min(Math.max(minInit, baseCap), 24_000L);
                s.nextReadyAtMs = now + (minInit >= maxInit ? minInit : ThreadLocalRandom.current().nextLong(minInit, maxInit + 1L));
            } else {
                long openingDelayMs = 800L + i * 1_100L;
                s.nextReadyAtMs = now + openingDelayMs;
            }
        }

        setBossPkType(z, rt, (byte) 3); // Flip to PK=3 (red Boss name + attackable)!
    }

    private static boolean isBossIncapacitated(BossRuntime rt, long now) {
        return now < rt.actor.blindUntilMs
            || now < rt.actor.bindUntilMs
            || now < rt.actor.sleepUntilMs
            || now < rt.mafubaUntilMs;
    }

    /** Exact NRO Boss.active() -> Boss.attack() on 100ms ticks using real character movement & original TLR cmd=18 skills! */
    private static void tickActiveCombat(GameWorld.ZoneInstance z, BossRuntime rt, long now) {
        PlayerAccount a = rt.actor;
        if (a.hp <= 0L) return;
        if (a.pkType != 3) {
            setBossPkType(z, rt, (byte) 3);
        }

        // Trait #10: Tái tạo tế bào khi người chơi ngưng gây sát thương >= 5s!
        if (rt.spec.regenIdlePct > 0 && a.hp < a.maxHp && now - rt.lastPlayerDamageAtMs >= 5_000L && now >= rt.nextIdleRegenAtMs) {
            rt.nextIdleRegenAtMs = now + Math.max(1L, rt.spec.regenIdleEverySec) * 1000L;
            long idleHeal = Math.max(100L, (a.maxHp * rt.spec.regenIdlePct) / 100L);
            a.hp = Math.min(a.maxHp, a.hp + idleHeal);
            syncMetadataMirror(rt);
            broadcastBossHpUpdate(z, rt);
            broadcastBossChat(z, a.playerId, "Tế bào đang tự động tái tạo +" + rt.spec.regenIdlePct + "% HP!!");
        }

        // Trait #5: Hấp thụ máu ngẫu nhiên 1 mục tiêu (Người chơi hoặc Đệ tử) trong khu -> hồi thẳng cho Boss!
        if (rt.spec.drainHpPct > 0) {
            if (rt.nextDrainAtMs <= 0L) {
                long minD = Math.max(2L, rt.spec.drainMinSec) * 1000L;
                long maxD = Math.max(minD, rt.spec.drainMaxSec * 1000L);
                rt.nextDrainAtMs = now + (minD == maxD ? minD : ThreadLocalRandom.current().nextLong(minD, maxD + 1L));
            } else if (now >= rt.nextDrainAtMs) {
                long minD = Math.max(2L, rt.spec.drainMinSec) * 1000L;
                long maxD = Math.max(minD, rt.spec.drainMaxSec * 1000L);
                rt.nextDrainAtMs = now + (minD == maxD ? minD : ThreadLocalRandom.current().nextLong(minD, maxD + 1L));
                List<PlayerAccount> drainPool = new ArrayList<>();
                for (PlayerAccount cand : collectLivingCombatantsInZone(z)) {
                    if (cand.hp > 1L && Math.hypot(cand.x - a.x, cand.y - a.y) <= 850.0) {
                        drainPool.add(cand);
                    }
                }
                if (!drainPool.isEmpty()) {
                    PlayerAccount picked = drainPool.get(ThreadLocalRandom.current().nextInt(drainPool.size()));
                    long drainAmt = Math.min(picked.hp - 1L, Math.max(1L, (picked.maxHp * rt.spec.drainHpPct) / 100L));
                    if (drainAmt > 0L) {
                        if (picked.petOwnerMaster != null) {
                            PlayerAccount m = picked.petOwnerMaster;
                            synchronized (m) {
                                if (m.pet != null && m.pet.hp > 1L) {
                                    m.pet.hp = Math.max(1L, m.pet.hp - drainAmt);
                                    PetManager.syncPetHpMpToZone(z, m);
                                    PetManager.sendPetStatsOnly(m.conn, m);
                                }
                            }
                        } else {
                            picked.hp = Math.max(1L, picked.hp - drainAmt);
                            PacketWriter.sendHpMpUpdate(picked.conn, picked);
                            PacketWriter.sendToast(picked.conn, a.name + " vừa hấp thụ " + rt.spec.drainHpPct + "% máu của bạn (-" + drainAmt + " HP)!");
                        }
                        a.hp = Math.min(a.maxHp, a.hp + drainAmt);
                        syncMetadataMirror(rt);
                        broadcastBossHpUpdate(z, rt);
                        broadcastBossChat(z, a.playerId, "Hahaha!! Hấp thụ " + rt.spec.drainHpPct + "% sinh lực của " + picked.name + "!!");
                    }
                }
            }
        }

        if (isBossIncapacitated(rt, now)) return;
        if (now < rt.castLockUntilMs) return; // Let current 101-pose skill animation finish cleanly!

        DataMain.MapDef md = DataMain.MAPS.get(a.mapId);
        if (md == null) return;

        PlayerAccount victim = getPlayerAttack(z, rt);
        if (victim == null) {
            // If Boss has been completely disengaged for > 45s (and at Phase 1 full HP), return to Non-PK intro talk state
            // so the next player who meets this Boss gets the 5s pre-combat dialogue!
            if (!rt.isCellJrMinion && rt.currentPhaseIdx == 0 && a.hp >= a.maxHp && now - rt.lastCombatActivityMs > 45_000L) {
                setBossPkType(z, rt, (byte) 0);
                rt.state = STATE_TALK_BEFORE;
                rt.talkStep = 0;
                rt.stateUntilMs = 0L;
                return;
            }
            tickMapRoam(z, rt, md, now);
            return;
        }

        rt.roamActive = false;
        rt.lastCombatActivityMs = now;

        // NRO Base Broly (#14): angrily powers up when players stall nearby!
        if (rt.isBaseBroly && bossLoopTicks % 25L == 0L && ThreadLocalRandom.current().nextInt(100) < 35) {
            growBrolyPower(z, rt, 3, now);
        }

        if (now >= rt.nextMidTalkMs && rt.talkMiddle.length > 0) {
            rt.nextMidTalkMs = now + ThreadLocalRandom.current().nextLong(10_000L, 18_000L);
            String line = rt.talkMiddle[ThreadLocalRandom.current().nextInt(rt.talkMiddle.length)];
            broadcastBossChat(z, a.playerId, line);
        }

        double dist = Math.hypot(victim.x - a.x, victim.y - a.y);

        // Escape Leash (> 680px): release current target cleanly (or switch if another combatant/Disciple is right here!)
        if (dist > BOSS_AGGRO_LEASH_DIST) {
            stopInPlaceAndScheduleMapRoam(z, rt, md, now);
            return;
        }

        // 1. Select next ready Boss skill (boss1=0.5s melee, boss2..boss19=configurable random/fixed CD)
        double hpRatio = (double) a.hp / Math.max(1L, a.maxHp);
        BossSkillSlot chosen = pickReadyAttackSkill(rt, victim, dist, hpRatio, now);
        boolean inMeleeContact = Math.abs(victim.x - a.x) <= BOSS_MELEE_RANGE_X
            && Math.abs(victim.y - a.y) <= BOSS_MELEE_RANGE_Y;

        if (chosen == null) {
            if (!inMeleeContact && now - rt.lastMovePacketMs >= 95L) {
                goToPlayerNro(z, rt, md, victim, false, now);
            }
            return;
        }

        // 2. Positioning: Boss MUST either Instant-Teleport (CD = 5s) onto player's exact floor OR fly/walk into range!
        boolean verticalOrWallBlocked = Math.abs(victim.y - a.y) > 58.0
            || md.hasSolidObstacleBetween(a.x, a.y, victim.x, victim.y);

        if (chosen.isRanged) {
            DataMain.SkillTemplateDef stChosen = DataMain.SKILLS.get(chosen.skillId);
            DataMain.SkillLevelDef lvChosen = stChosen != null ? stChosen.getLevel(1) : null;
            double maxCastDist = (lvChosen != null && lvChosen.rangeX > 0f)
                ? lvChosen.rangeX
                : ((chosen.skillId == 19) ? 350.0 : ((chosen.skillId == 20) ? 390.0 : 420.0));
            boolean selfCastNoPos = (chosen.skillId == 6 || chosen.skillId == 21 || chosen.skillId == 48);
            if (!selfCastNoPos && (dist > maxCastDist || verticalOrWallBlocked)) {
                if (now - rt.lastTeleportMs >= BOSS_TELEPORT_CD_MS) {
                    teleportBossNearPlayer(z, rt, md, victim, 125f, now);
                } else {
                    if (now - rt.lastMovePacketMs >= 95L) {
                        goToPlayerNro(z, rt, md, victim, true, now);
                    }
                    return;
                }
            }
        } else {
            // Melee punch (boss1 #36): NEVER punch thin air from afar or from an upper/lower cliff!
            // Must either Instant-Teleport (CD 5s) right onto victim's floor to punch, OR fly/walk into <= 74px contact!
            if (!inMeleeContact) {
                if (now - rt.lastTeleportMs >= BOSS_TELEPORT_CD_MS && (dist >= 95.0 || verticalOrWallBlocked)) {
                    teleportBossNearPlayer(z, rt, md, victim, 42f, now);
                    inMeleeContact = Math.abs(victim.x - a.x) <= BOSS_MELEE_RANGE_X
                        && Math.abs(victim.y - a.y) <= BOSS_MELEE_RANGE_Y;
                    if (!inMeleeContact) {
                        return;
                    }
                } else {
                    if (now - rt.lastMovePacketMs >= 95L) {
                        goToPlayerNro(z, rt, md, victim, false, now);
                    }
                    return;
                }
            }
        }

        // 3. Fire the ready skill immediately & dynamically roll cooldown on this cast (-40% CD when Berserk)!
        rt.lastTimeAttackMs = now;
        chosen.markCast(now, rt.berserkActive);
        rt.countChangePlayerAttack++;

        executeBossCharacterSkill(z, rt, victim, chosen, now);
    }

    private static void teleportBossNearPlayer(GameWorld.ZoneInstance z, BossRuntime rt, DataMain.MapDef md, PlayerAccount pl, float gapX, long now) {
        PlayerAccount a = rt.actor;
        float plFloorY = md.findSurfaceBelow(pl.x, pl.y + 42f) + 68f;
        boolean plInAir = pl.isFlying || pl.y > (plFloorY + 75f);

        float side = (a.x <= pl.x) ? -gapX : gapX;
        float cand1 = clampX(md, pl.x + side);
        float cand2 = clampX(md, pl.x - side);

        float destX = cand1;
        float destY;
        if (plInAir) {
            destY = Math.max(plFloorY, Math.min(md.pixelH - 95f, pl.y));
        } else {
            // CRITICAL FIX: Search surface relative to pl.y (NEVER Math.max(a.y, pl.y)), so Boss on an upper cliff
            // teleports straight down onto the player's lower floor instead of snapping back onto the upper cliff!
            float surf1 = md.findSurfaceBelow(cand1, pl.y + 45f) + 68f;
            if (Math.abs(surf1 - pl.y) <= 56f && !md.hasSolidObstacleBetween(cand1, surf1, pl.x, pl.y)) {
                destX = cand1;
                destY = surf1;
            } else {
                float surf2 = md.findSurfaceBelow(cand2, pl.y + 45f) + 68f;
                if (Math.abs(surf2 - pl.y) <= 56f && !md.hasSolidObstacleBetween(cand2, surf2, pl.x, pl.y)) {
                    destX = cand2;
                    destY = surf2;
                } else {
                    destX = clampX(md, pl.x + (side * 0.35f));
                    destY = pl.y;
                }
            }
        }
        rt.lastTeleportMs = now;
        broadcastBossTeleport(z, rt, destX, destY, plInAir, now);
    }

    private static BossSkillSlot pickReadyAttackSkill(BossRuntime rt, PlayerAccount victim, double dist, double hpRatio, long now) {
        if (rt.skillsAttack.isEmpty()) return null;
        BossSkillSlot bestSpecial = null;
        BossSkillSlot basicMelee = null;

        for (BossSkillSlot s : rt.skillsAttack) {
            if (!s.isReady(now)) continue;
            if (s.skillId == BOSS_MELEE_SKILL_ID || s.skillId == 1) {
                basicMelee = s;
                continue;
            }
            // Skip Tái Tạo Năng Lượng (#21) only while Boss is still near full HP (>= 92%)
            if (s.skillId == 21 && hpRatio >= 0.92) continue;
            // Skip Kaioken (#6) if Kaioken flame is already active
            if (s.skillId == 6 && now < rt.kaiokenUntilMs) continue;
            // Skip Khiên Năng Lượng Boss (#48) if Shield is already active
            if (s.skillId == 48 && now < rt.shieldUntilMs) continue;
            // Skip Choáng Boss (#49) if primary target is already stunned or shielded
            if (s.skillId == 49 && victim != null && (now < victim.blindUntilMs || now < victim.shieldUntilMs)) continue;

            if (bestSpecial == null) {
                bestSpecial = s;
            } else if (s.useCount < bestSpecial.useCount) {
                // Least-used skill ALWAYS goes first so ALL 16 non-basic skills are showcased!
                bestSpecial = s;
            } else if (s.useCount == bestSpecial.useCount && s.cooldownMs > bestSpecial.cooldownMs) {
                // Tie-breaker: longer-cooldown signature skill fires ahead of 5s filler blasts!
                bestSpecial = s;
            }
        }

        if (bestSpecial != null) {
            return bestSpecial;
        }
        return basicMelee;
    }

    private static void stopInPlaceAndScheduleMapRoam(GameWorld.ZoneInstance z, BossRuntime rt, DataMain.MapDef md, long now) {
        rt.targetPlayerId = 0;
        rt.roamActive = false;
        rt.roamDestX = -1f;
        rt.nextRoamAtMs = now + ThreadLocalRandom.current().nextLong(BOSS_ROAM_MIN_WAIT_MS, BOSS_ROAM_MAX_WAIT_MS + 1L);
        // Settle onto ground right at current X (do NOT walk back to homeX!)
        float surfaceY = md.findSurfaceBelow(rt.actor.x, rt.actor.y + 85f) + 68f;
        if (rt.actor.isFlying || Math.abs(rt.actor.y - surfaceY) > 6f) {
            broadcastBossMove(z, rt, rt.actor.x, surfaceY, false, false, now);
        }
    }

    /**
     * Map-wide Roaming AI when no target is in range:
     *  - Stands calmly at its current spot for 10-15 seconds.
     *  - Every 10-15s, picks a random destination anywhere across the entire map and smoothly runs/jumps
     *    or flies there to search for players, then pauses another 10-15s at the new location!
     */
    private static void tickMapRoam(GameWorld.ZoneInstance z, BossRuntime rt, DataMain.MapDef md, long now) {
        PlayerAccount a = rt.actor;
        if (!rt.roamActive) {
            if (rt.nextRoamAtMs <= 0L) {
                rt.nextRoamAtMs = now + ThreadLocalRandom.current().nextLong(BOSS_ROAM_MIN_WAIT_MS, BOSS_ROAM_MAX_WAIT_MS + 1L);
            }
            if (now < rt.nextRoamAtMs) {
                return;
            }
            float minX = 180f;
            float maxX = Math.max(minX + 100f, md.pixelW - 180f);
            float minTravel = Math.min(340f, (maxX - minX) * 0.30f);
            float chosenX = a.x;
            for (int attempt = 0; attempt < 8; attempt++) {
                float cand = minX + ThreadLocalRandom.current().nextFloat() * (maxX - minX);
                if (Math.abs(cand - a.x) >= minTravel) {
                    chosenX = cand;
                    break;
                }
                chosenX = cand;
            }
            rt.roamDestX = clampX(md, chosenX);
            rt.homeX = rt.roamDestX;
            rt.roamFlyMode = ThreadLocalRandom.current().nextBoolean();
            rt.roamFlyAltitude = ThreadLocalRandom.current().nextInt(95, 175);
            rt.roamActive = true;
            rt.roamDeadlineMs = now + 9_500L;
        }

        if (now - rt.lastMovePacketMs < 95L) {
            return;
        }

        float dx = rt.roamDestX - a.x;
        if (Math.abs(dx) <= 38f || now >= rt.roamDeadlineMs) {
            float finalX = clampX(md, Math.abs(dx) <= 38f ? rt.roamDestX : a.x);
            float groundY = md.findSurfaceBelow(finalX, a.y + 95f) + 68f;
            rt.homeX = finalX;
            rt.homeY = groundY;
            rt.roamActive = false;
            rt.nextRoamAtMs = now + ThreadLocalRandom.current().nextLong(BOSS_ROAM_MIN_WAIT_MS, BOSS_ROAM_MAX_WAIT_MS + 1L);
            broadcastBossMove(z, rt, finalX, groundY, false, false, now);
            return;
        }

        float step = rt.roamFlyMode ? 38f : 34f;
        float stepX = a.x + Math.signum(dx) * Math.min(Math.abs(dx), step);
        stepX = clampX(md, stepX);

        if (rt.roamFlyMode) {
            float baseGround = charGroundY(md, stepX);
            float cruiseY = Math.min(md.pixelH - 110f, baseGround + rt.roamFlyAltitude);
            float dy = cruiseY - a.y;
            float stepY = Math.abs(dy) <= 36f ? cruiseY : (a.y + Math.signum(dy) * 34f);
            broadcastBossMove(z, rt, stepX, stepY, true, false, now);
        } else {
            float surfaceY = md.findSurfaceBelow(stepX, a.y + 110f) + 68f;
            boolean hop = (surfaceY > a.y + 24f) || (ThreadLocalRandom.current().nextInt(100) < 12);
            if (hop && !a.isFlying) {
                z.broadcast(47, out -> {
                    out.writeInt(a.playerId);
                    out.writeByte(0);
                });
            }
            broadcastBossMove(z, rt, stepX, surfaceY, false, false, now);
        }
    }

    private static void goToPlayerNro(GameWorld.ZoneInstance z, BossRuntime rt, DataMain.MapDef md, PlayerAccount pl, boolean keepBeamSpacing, long now) {
        PlayerAccount a = rt.actor;
        float desiredGap = keepBeamSpacing ? 155f : 42f;
        float targetX = (a.x <= pl.x) ? (pl.x - desiredGap) : (pl.x + desiredGap);
        targetX = clampX(md, targetX);

        float plFloorY = md.findSurfaceBelow(pl.x, pl.y + 42f) + 68f;
        boolean plInAir = pl.isFlying || pl.y > (plFloorY + 75f);
        boolean solidWallBetween = md.hasSolidObstacleBetween(a.x, a.y, targetX, pl.y);
        boolean largeVerticalGap = Math.abs(pl.y - a.y) > 58f;
        boolean navigateByAir = plInAir || solidWallBetween || largeVerticalGap;

        float maxStepX = navigateByAir ? 38f : 34f;
        float dx = targetX - a.x;
        float stepX = Math.abs(dx) <= maxStepX ? targetX : (a.x + Math.signum(dx) * maxStepX);
        stepX = clampX(md, stepX);

        float destY;
        boolean outFlying;
        if (navigateByAir) {
            float goalY = pl.y;
            // If a solid cliff wall still lies horizontally between Boss and targetX, fly UP over the cliff crest first!
            if (solidWallBetween && Math.abs(dx) > 48f) {
                float crestTop = Math.max(
                    md.findHighestSurfaceY(a.x),
                    md.findHighestSurfaceY(stepX)
                ) + 92f;
                goalY = Math.min(md.pixelH - 95f, Math.max(goalY, crestTop));
            }
            float dy = goalY - a.y;
            destY = Math.abs(dy) <= 40f ? goalY : (a.y + Math.signum(dy) * 40f);
            float minSafeFloor = md.findSurfaceBelow(stepX, Math.max(destY, pl.y) + 35f) + 68f;
            if (!plInAir && Math.abs(dx) <= 48f && Math.abs(destY - pl.y) <= 22f) {
                destY = pl.y;
                outFlying = false;
            } else {
                if (destY < minSafeFloor && minSafeFloor <= pl.y + 20f) {
                    destY = minSafeFloor;
                }
                destY = Math.max(70f, Math.min(md.pixelH - 95f, destY));
                outFlying = true;
            }
        } else {
            // Same floor level, no cliff wall -> smooth ground run relative to pl.y!
            destY = md.findSurfaceBelow(stepX, pl.y + 55f) + 68f;
            if (destY > a.y + 28f && !a.isFlying) {
                z.broadcast(47, out -> {
                    out.writeInt(a.playerId);
                    out.writeByte(0);
                });
            }
            outFlying = false;
        }

        broadcastBossMove(z, rt, stepX, destY, outFlying, false, now);
    }

    private static boolean repositionCombatNro(GameWorld.ZoneInstance z, BossRuntime rt, DataMain.MapDef md, PlayerAccount pl, long now) {
        boolean jumpAir = ThreadLocalRandom.current().nextBoolean();
        float destX = clampX(md, pl.x + (ThreadLocalRandom.current().nextBoolean() ? -135f : 135f));
        float gY = md.findSurfaceBelow(destX, Math.max(rt.actor.y, pl.y) + 85f) + 68f;
        float destY = jumpAir ? Math.min(md.pixelH - 110f, Math.max(gY + 70f, pl.y + 80f)) : gY;
        broadcastBossMove(z, rt, destX, destY, jumpAir, false, now);
        return true;
    }

    private static float clampX(DataMain.MapDef md, float x) {
        return Math.max(95f, Math.min(md.pixelW - 95f, x));
    }

    /** Balanced Boss damage formula (fixed skill %, gentle 1.35x crit, +15% Kaioken, Shield -1 & >1.5x MaxHP shatter)! */
    private static long[] computeBossHitDamage(BossRuntime rt, PlayerAccount victim, int skillDmgPercent, boolean ignoreDefense) {
        // #107 Linh hồn nhanh nhẹn (+2% Né đòn mỗi viên): chance to dodge Boss strike!
        if (!ignoreDefense && victim.dodgePct > 0 && ThreadLocalRandom.current().nextInt(100) < victim.dodgePct) {
            return new long[]{0L, 0L, 0L};
        }
        long now = System.currentTimeMillis();
        double base = rt.currentDame * (skillDmgPercent / 100.0);
        if (rt.berserkActive && rt.spec.berserkBonusDmgPct > 0) {
            base *= (1.0 + rt.spec.berserkBonusDmgPct / 100.0);
        }
        if (now < rt.kaiokenUntilMs) {
            base *= 1.15; // Kaioken (#6) temporary +15% surge!
        }
        boolean isCrit = ThreadLocalRandom.current().nextInt(100) < 8;
        if (isCrit) {
            base *= 1.35;
        }
        base *= (0.96 + ThreadLocalRandom.current().nextDouble() * 0.08);
        long raw = Math.max(1L, Math.round(base));
        long def = ignoreDefense ? 0L : Math.max(0L, victim.defense);
        long dealt = Math.max(1L, raw - def);
        int itemDrPct = victim.getItemDamageReductionPct(now);
        if (itemDrPct > 0) {
            dealt = Math.max(1L, Math.round(dealt * (100 - itemDrPct) / 100.0));
        }

        if (victim.shieldUntilMs > now) {
            long breakThreshold = Math.round(victim.maxHp * 1.5);
            if (dealt > breakThreshold) {
                victim.shieldUntilMs = 0L;
                if (victim.petOwnerMaster != null && victim.petOwnerMaster.pet != null) {
                    victim.petOwnerMaster.pet.shieldUntilMs = 0L;
                }
                GameWorld.ZoneInstance vz = GameWorld.getZone(victim.mapId, victim.zoneId);
                if (vz != null) {
                    final int vid = victim.playerId;
                    vz.broadcast(18, out -> {
                        out.writeInt(vid);
                        out.writeByte(16);
                        out.writeByte(1);
                    });
                }
                if (victim.petOwnerMaster == null) {
                    PacketWriter.sendHudBuffTimers(victim);
                    if (victim.conn != null) {
                        PacketWriter.sendToast(victim.conn, "Khiên năng lượng đã vỡ vì sát thương vượt quá 1.5 lần HP tổng!");
                    }
                }
            } else {
                // Shield absorbs hit and shows -1 instead of dodge!
                return new long[]{1L, 0L, 1L};
            }
        }
        return new long[]{dealt, isCrit ? 1L : 0L, 0L};
    }

    private static void applyCommittedDamageToPlayer(GameWorld.ZoneInstance z, BossRuntime rt, PlayerAccount victim, long dealt, int syncDelayMs) {
        if (victim == null || victim.hp <= 0L) return;
        if (dealt <= 0L) return;
        // Disciple combatant target: apply Boss skill damage, burn KI, reflect, and death soul directly onto Master's Pet!
        if (victim.petOwnerMaster != null) {
            long prevBossHp = rt.actor.hp;
            boolean petDied = PetManager.applyBossSkillDamageToPet(z, victim.petOwnerMaster, rt, dealt, System.currentTimeMillis());
            if (rt.actor.hp != prevBossHp) {
                syncMetadataMirror(rt);
                broadcastBossHpUpdate(z, rt);
            }
            if (petDied && rt.targetPlayerId == victim.playerId) {
                rt.targetPlayerId = 0;
            }
            return;
        }
        // Authentic NRO: normal damage does NOT interrupt Tái tạo năng lượng (#37) — only CC or death does!
        if (dealt == 1L && victim.shieldUntilMs > System.currentTimeMillis()) {
            victim.hp = Math.max(1L, victim.hp - 1L);
        } else {
            victim.hp = Math.max(0L, victim.hp - dealt);
            if (rt.spec.burnKiPct > 0 && victim.hp > 0L) {
                long kiBurn = Math.max(1L, (victim.maxMp * rt.spec.burnKiPct) / 100L);
                victim.mp = Math.max(0L, victim.mp - kiBurn);
            }
            // #108 Linh hồn phản kích (+5% Phản sát thương mỗi viên)
            if (victim.reflectPct > 0 && dealt > 1L && rt.actor.hp > 1L) {
                long refl = Math.max(1L, (dealt * victim.reflectPct) / 100L);
                rt.actor.hp = Math.max(1L, rt.actor.hp - refl);
                syncMetadataMirror(rt);
                broadcastBossHpUpdate(z, rt);
            }
        }
        final boolean died = (victim.hp <= 0L);
        if (died) {
            if (rt.targetPlayerId == victim.playerId) {
                rt.targetPlayerId = 0;
            }
            XaydaSkillExecutor.clearMonkeyOnDeathIfActive(victim);
            GameWorld.clearMonkeyAndMobMeOnDeath(z, victim);
        } else {
            PetManager.onMasterAttackedByActor(z, victim, rt.actor.playerId, rt.actor.name, System.currentTimeMillis());
        }
        PacketWriter.syncPlayerHpMpToZone(victim);
        // Sync authoritative HP/MP slightly after client impact frame so client ais pops the damage once cleanly!
        GameWorld.schedule(() -> {
            if (victim.conn != null && victim.conn.isConnected()) {
                PacketWriter.sendHpMpUpdate(victim.conn, victim);
                if (died && victim.hp <= 0L) {
                    if (rt.spec.level >= 70 && ThreadLocalRandom.current().nextInt(100) < 45) {
                        broadcastBossChat(z, rt.actor.playerId, "Hahaha! Quá yếu ớt, về luyện tập thêm đi!");
                    }
                    PacketWriter.send(victim.conn, 30, out -> {
                        out.writeByte(1);
                        out.writeUTF(DEATH_POPUP_TEXT);
                    });
                }
            }
        }, Math.max(180, syncDelayMs));
    }

    /** Broadcasts genuine original TLR cmd=18 character skills from Boss (abh) onto Player or Disciple (abh)! */
    private static void executeBossCharacterSkill(GameWorld.ZoneInstance z, BossRuntime rt, PlayerAccount victim, BossSkillSlot slot, long now) {
        int sid = slot.skillId;
        int bossId = rt.actor.playerId;
        int victimId = victim.playerId;
        rt.castLockUntilMs = now + slot.castLockMs;
        if (sid != 6 && sid != 21 && sid != 48 && victim.petOwnerMaster == null) {
            PetManager.onMasterAttackedByActor(z, victim, bossId, rt.actor.name, now);
        }

        switch (sid) {
            case 6: {
                // Kaioken Boss (#6): crimson Kaioken burst (zn) + Kaioken flame (abs) + 15% Attack boost!
                DataMain.BossSkillConfig cfg6 = DataMain.getBossSkillConfig(6);
                final int kaioDurMs = Math.max(1000, Math.round(((cfg6 != null && cfg6.durationSec > 0f) ? cfg6.durationSec : 8.0f) * 1000f));
                rt.kaiokenUntilMs = now + kaioDurMs;
                broadcastBossChat(z, bossId, "Kaioken!!");
                z.broadcast(18, out -> {
                    out.writeInt(bossId);
                    out.writeByte(6);
                    out.writeByte(0);
                    out.writeInt(kaioDurMs);
                });
                break;
            }
            case 21: {
                // Tái Tạo Năng Lượng Boss (#21): configurable healing channel!
                startBossRegen(z, rt, now);
                break;
            }
            case 48: {
                // Khiên Năng Lượng Boss (#48, boss18): configurable energy shield (default 10s, CD 60s-180s)!
                DataMain.BossSkillConfig cfg48 = DataMain.getBossSkillConfig(48);
                int shieldMs = Math.max(1000, Math.round(((cfg48 != null && cfg48.durationSec > 0f) ? cfg48.durationSec : 10.0f) * 1000f));
                activateBossShield(z, rt, shieldMs, now);
                break;
            }
            case 49: {
                // Choáng Boss (#49, boss19 — Thái Dương Hạ San): AoE stun around Boss hitting BOTH Players & Disciples!
                DataMain.BossSkillConfig cfg49 = DataMain.getBossSkillConfig(49);
                final int stunMs = Math.max(500, Math.round(((cfg49 != null && cfg49.durationSec > 0f) ? cfg49.durationSec : 5.0f) * 1000f));
                DataMain.SkillTemplateDef st49 = DataMain.SKILLS.get(49);
                DataMain.SkillLevelDef lv49 = st49 != null ? st49.getLevel(1) : null;
                final float radPx = (lv49 != null && lv49.rangeX > 0f) ? lv49.rangeX : 380f;

                List<PlayerAccount> stunnedActors = new ArrayList<>();
                for (PlayerAccount pl : collectLivingCombatantsInZone(z)) {
                    if (Math.hypot(pl.x - rt.actor.x, pl.y - rt.actor.y) <= radPx) {
                        if (pl.shieldUntilMs > now) {
                            continue; // Player or Disciple's Khiên Năng Lượng blocks Boss Stun cleanly!
                        }
                        if (pl.petOwnerMaster != null) {
                            PlayerAccount master = pl.petOwnerMaster;
                            synchronized (master) {
                                if (master.pet != null && master.pet.hp > 0L) {
                                    master.pet.blindUntilMs = Math.max(master.pet.blindUntilMs, now + stunMs);
                                    master.pet.clientStunLocked = true;
                                    if (master.pet.ttnlUntilMs > 0L) {
                                        master.pet.ttnlUntilMs = 0L;
                                        final int pId = pl.playerId;
                                        z.broadcast(18, out -> {
                                            out.writeInt(pId);
                                            out.writeByte(21);
                                            out.writeByte(1);
                                        });
                                    }
                                    stunnedActors.add(pl);
                                }
                            }
                        } else {
                            pl.blindUntilMs = Math.max(pl.blindUntilMs, now + stunMs);
                            pl.clientStunLocked = true;
                            if (pl.energyRecovUntilMs > 0L) {
                                GameWorld.cancelEnergyRecovery(pl);
                            }
                            if (pl.holdingTroiUntilMs > 0L) {
                                GameWorld.releaseCasterTroi(pl);
                            }
                            PetManager.onMasterAttackedByActor(z, pl, bossId, rt.actor.name, now);
                            stunnedActors.add(pl);
                        }
                    }
                }

                broadcastBossChat(z, bossId, "Thái Dương Hạ San!!");
                z.broadcast(18, out -> {
                    out.writeInt(bossId);
                    out.writeByte(3); // Native Taiyoken flash + pose!
                    out.writeByte(stunnedActors.size());
                    for (PlayerAccount sp : stunnedActors) {
                        out.writeInt(sp.playerId);
                        out.writeInt(stunMs);
                    }
                    out.writeByte(0); // 0 mobs stunned
                });
                for (PlayerAccount sp : stunnedActors) {
                    final int spId = sp.playerId;
                    z.broadcast(79, out -> {
                        out.writeByte(12); // Freeze local & remote player/disciple movement!
                        out.writeInt(spId);
                        out.writeBoolean(true);
                    });
                    z.broadcast(80, out -> {
                        out.writeByte(4); // Native TDHS stun ring (37..40) synced with TDHS & DCTT!
                        out.writeByte(0);
                        out.writeInt(spId);
                        out.writeInt(stunMs);
                    });
                    z.broadcast(92, out -> {
                        out.writeByte(98); // TDHS stun stars + hurt pose freeze on Player or Disciple!
                        out.writeInt(spId);
                        out.writeInt(stunMs);
                        out.writeBoolean(true);
                    });
                    if (sp.petOwnerMaster == null) {
                        PacketWriter.sendHudBuffTimers(sp);
                    }
                }
                break;
            }
            case 23: {
                // Liên Hoàn Chưởng (#23): 6 rapid volleys sharing fixed total slot.dmgPercent cleanly!
                int perVolleyPct = Math.max(15, (int) Math.round(slot.dmgPercent / 6.0));
                for (int hit = 0; hit < 6; hit++) {
                    final byte hitIdx = (byte) hit;
                    GameWorld.schedule(() -> {
                        PlayerAccount curVic = findCombatantInZone(z, victimId);
                        if (rt.actor.hp <= 0L || curVic == null || curVic.hp <= 0L) return;
                        long[] res = computeBossHitDamage(rt, curVic, perVolleyPct, false);
                        long dealt = res[0];
                        byte crit = (byte) res[1];
                        applyCommittedDamageToPlayer(z, rt, curVic, dealt, 220);
                        z.broadcast(18, out -> {
                            out.writeInt(bossId);
                            out.writeByte(23);
                            out.writeByte(1); // targetType = 1 (Player / Disciple)
                            out.writeInt(victimId);
                            out.writeLong(dealt);
                            out.writeByte(crit);
                            out.writeByte(hitIdx);
                        });
                    }, hit * 45L);
                }
                break;
            }
            case 15: {
                // Liên Hoàn Pháo Kích (#15): 5 arcing missiles sharing fixed total slot.dmgPercent cleanly!
                int perMissilePct = Math.max(18, (int) Math.round(slot.dmgPercent / 5.0));
                for (int mIdx = 0; mIdx < 5; mIdx++) {
                    GameWorld.schedule(() -> {
                        PlayerAccount curVic = findCombatantInZone(z, victimId);
                        if (rt.actor.hp <= 0L || curVic == null || curVic.hp <= 0L) return;
                        long[] res = computeBossHitDamage(rt, curVic, perMissilePct, false);
                        applyCommittedDamageToPlayer(z, rt, curVic, res[0], 540);
                        z.broadcast(18, out -> {
                            out.writeInt(bossId);
                            out.writeByte(15);
                            out.writeByte(1); // targetType = 1 (Player / Disciple)
                            out.writeInt(victimId);
                            out.writeByte(0); // 0 mob hits
                            out.writeByte(1); // 1 player hit
                            out.writeInt(victimId);
                            out.writeLong(res[0]);
                            out.writeByte((byte) res[1]);
                        });
                    }, mIdx * 150L);
                }
                break;
            }
            case 13: {
                // Atomic Blast (#13): 2-stage blast sharing fixed total slot.dmgPercent cleanly!
                int perBlastPct = Math.max(35, (int) Math.round(slot.dmgPercent / 2.0));
                for (int bIdx = 0; bIdx < 2; bIdx++) {
                    GameWorld.schedule(() -> {
                        PlayerAccount curVic = findCombatantInZone(z, victimId);
                        if (rt.actor.hp <= 0L || curVic == null || curVic.hp <= 0L) return;
                        long[] res = computeBossHitDamage(rt, curVic, perBlastPct, false);
                        applyCommittedDamageToPlayer(z, rt, curVic, res[0], 520);
                        z.broadcast(18, out -> {
                            out.writeInt(bossId);
                            out.writeByte(13);
                            out.writeByte(1); // targetType = 1 (Player / Disciple)
                            out.writeInt(victimId);
                            out.writeByte(0); // 0 mob hits
                            out.writeByte(1); // 1 player hit
                            out.writeInt(victimId);
                            out.writeLong(res[0]);
                            out.writeByte((byte) res[1]);
                        });
                    }, bIdx * 80L);
                }
                break;
            }
            case 5: {
                // Lưỡi Cưa Khí (#5, TLR CD 40s): armor-piercing slicing disc!
                z.broadcast(18, out -> {
                    out.writeInt(bossId);
                    out.writeByte(5);
                    out.writeByte(0);
                    out.writeByte(1);
                    out.writeInt(victimId);
                    out.writeInt(500);
                });
                GameWorld.schedule(() -> {
                    if (rt.actor.hp <= 0L || GameWorld.getZone(rt.actor.mapId, rt.actor.zoneId) != z) return;
                    PlayerAccount curVic = findCombatantInZone(z, victimId);
                    if (curVic == null || curVic.hp <= 0L) {
                        z.broadcast(18, out -> { out.writeInt(bossId); out.writeByte(5); out.writeByte(2); });
                        return;
                    }
                    long[] res = computeBossHitDamage(rt, curVic, slot.dmgPercent, true);
                    long dealt = res[0];
                    applyCommittedDamageToPlayer(z, rt, curVic, dealt, 280);
                    z.broadcast(18, out -> {
                        out.writeInt(bossId);
                        out.writeByte(5);
                        out.writeByte(1);
                        out.writeByte(1);
                        out.writeInt(victimId);
                        out.writeLong(dealt);
                    });
                    GameWorld.schedule(() -> z.broadcast(18, out -> {
                        out.writeInt(bossId);
                        out.writeByte(5);
                        out.writeByte(2);
                    }), 420);
                }, 500);
                break;
            }
            case 25: {
                // Ánh Mắt Laser (#25, original TLR eye-laser beam, CD 70s)!
                z.broadcast(18, out -> {
                    out.writeInt(bossId);
                    out.writeByte(25);
                    out.writeByte(0);
                    out.writeByte(1);
                    out.writeInt(victimId);
                    out.writeInt(520);
                });
                GameWorld.schedule(() -> {
                    if (rt.actor.hp <= 0L || GameWorld.getZone(rt.actor.mapId, rt.actor.zoneId) != z) return;
                    PlayerAccount curVic = findCombatantInZone(z, victimId);
                    if (curVic != null && curVic.hp > 0L) {
                        long[] res = computeBossHitDamage(rt, curVic, slot.dmgPercent, true);
                        long dealt = res[0];
                        applyCommittedDamageToPlayer(z, rt, curVic, dealt, 220);
                        z.broadcast(18, out -> {
                            out.writeInt(bossId);
                            out.writeByte(25);
                            out.writeByte(2);
                            out.writeByte(1);
                            out.writeInt(victimId);
                            out.writeLong(dealt);
                        });
                    }
                    GameWorld.schedule(() -> z.broadcast(18, out -> {
                        out.writeInt(bossId);
                        out.writeByte(25);
                        out.writeByte(1);
                    }), 220);
                }, 520);
                break;
            }
            case 22: {
                // Makankosappo (#22, TLR CD 20s): 2-finger forehead charge -> piercing spiral laser!
                z.broadcast(18, out -> {
                    out.writeInt(bossId);
                    out.writeByte(22);
                    out.writeByte(0);
                    out.writeByte(1);
                    out.writeInt(victimId);
                });
                GameWorld.schedule(() -> {
                    if (rt.actor.hp <= 0L || GameWorld.getZone(rt.actor.mapId, rt.actor.zoneId) != z) return;
                    PlayerAccount curVic = findCombatantInZone(z, victimId);
                    if (curVic == null || curVic.hp <= 0L) {
                        z.broadcast(18, out -> { out.writeInt(bossId); out.writeByte(22); out.writeByte(2); });
                        return;
                    }
                    long[] res = computeBossHitDamage(rt, curVic, slot.dmgPercent, true);
                    long dealt = res[0];
                    applyCommittedDamageToPlayer(z, rt, curVic, dealt, 220);
                    z.broadcast(18, out -> {
                        out.writeInt(bossId);
                        out.writeByte(22);
                        out.writeByte(1);
                        out.writeByte(1);
                        out.writeInt(victimId);
                        out.writeLong(dealt);
                    });
                    GameWorld.schedule(() -> z.broadcast(18, out -> {
                        out.writeInt(bossId);
                        out.writeByte(22);
                        out.writeByte(2);
                    }), 420);
                }, 1350);
                break;
            }
            case 19: {
                // Sóng Ma Bùng Nổ (#19, TLR CD 150s): Super Explosive Wave hitting Players & Disciples!
                z.broadcast(18, out -> {
                    out.writeInt(bossId);
                    out.writeByte(19);
                    out.writeByte(0);
                });
                GameWorld.schedule(() -> {
                    if (rt.actor.hp <= 0L || GameWorld.getZone(rt.actor.mapId, rt.actor.zoneId) != z) return;
                    List<long[]> playerHits = new ArrayList<>();
                    for (PlayerAccount pl : collectLivingCombatantsInZone(z)) {
                        if (Math.hypot(pl.x - rt.actor.x, pl.y - rt.actor.y) <= 420.0) {
                            long[] res = computeBossHitDamage(rt, pl, slot.dmgPercent, false);
                            applyCommittedDamageToPlayer(z, rt, pl, res[0], 180);
                            playerHits.add(new long[]{pl.playerId, res[0], res[1]});
                        }
                    }
                    z.broadcast(18, out -> {
                        out.writeInt(bossId);
                        out.writeByte(19);
                        out.writeByte(1);
                        out.writeByte(0); // mobCount
                        out.writeByte(playerHits.size());
                        for (long[] h : playerHits) {
                            out.writeInt((int) h[0]);
                            out.writeLong(h[1]);
                            out.writeByte((byte) h[2]);
                        }
                    });
                }, 600);
                break;
            }
            case 20: {
                // Giải Phóng Năng Lượng (#20, TLR CD 265s): 3-wave multi_ki_blast hitting Players & Disciples!
                final int totalMs = 1750;
                z.broadcast(18, out -> {
                    out.writeInt(bossId);
                    out.writeByte(20);
                    out.writeByte(0);
                    out.writeInt(totalMs);
                });
                int perWavePct = Math.max(25, (int) Math.round(slot.dmgPercent / 3.0));
                for (int w = 0; w < 3; w++) {
                    GameWorld.schedule(() -> {
                        if (rt.actor.hp <= 0L || GameWorld.getZone(rt.actor.mapId, rt.actor.zoneId) != z) return;
                        List<long[]> playerHits = new ArrayList<>();
                        for (PlayerAccount pl : collectLivingCombatantsInZone(z)) {
                            if (Math.hypot(pl.x - rt.actor.x, pl.y - rt.actor.y) <= 460.0) {
                                long[] res = computeBossHitDamage(rt, pl, perWavePct, false);
                                applyCommittedDamageToPlayer(z, rt, pl, res[0], 200);
                                playerHits.add(new long[]{pl.playerId, res[0], res[1]});
                            }
                        }
                        if (!playerHits.isEmpty()) {
                            z.broadcast(18, out -> {
                                out.writeInt(bossId);
                                out.writeByte(20);
                                out.writeByte(1);
                                out.writeByte(0); // mobCount
                                out.writeByte(playerHits.size());
                                for (long[] h : playerHits) {
                                    out.writeInt((int) h[0]);
                                    out.writeLong(h[1]);
                                    out.writeByte((byte) h[2]);
                                }
                            });
                        }
                    }, 280L + w * 480L);
                }
                GameWorld.schedule(() -> z.broadcast(18, out -> {
                    out.writeInt(bossId);
                    out.writeByte(20);
                    out.writeByte(2);
                }), totalMs);
                break;
            }
            case 9: {
                // Genki Dama (#9, TLR CD 420s): overhead Spirit Bomb charge & hurl hitting Players & Disciples!
                final int chargeMs = 1900;
                z.broadcast(18, out -> {
                    out.writeInt(bossId);
                    out.writeByte(9);
                    out.writeByte(0);
                    out.writeInt(chargeMs);
                    out.writeByte(1);
                    out.writeInt(victimId);
                });
                GameWorld.schedule(() -> {
                    if (rt.actor.hp <= 0L || GameWorld.getZone(rt.actor.mapId, rt.actor.zoneId) != z) return;
                    PlayerAccount curVic = findCombatantInZone(z, victimId);
                    if (curVic == null || curVic.hp <= 0L) {
                        z.broadcast(18, out -> { out.writeInt(bossId); out.writeByte(9); out.writeByte(3); });
                        return;
                    }
                    List<long[]> playerHits = new ArrayList<>();
                    for (PlayerAccount pl : collectLivingCombatantsInZone(z)) {
                        if (Math.hypot(pl.x - curVic.x, pl.y - curVic.y) <= 450.0) {
                            long[] res = computeBossHitDamage(rt, pl, slot.dmgPercent, true);
                            applyCommittedDamageToPlayer(z, rt, pl, res[0], 550);
                            playerHits.add(new long[]{pl.playerId, res[0], res[1]});
                        }
                    }
                    z.broadcast(18, out -> {
                        out.writeInt(bossId);
                        out.writeByte(9);
                        out.writeByte(1);
                        out.writeFloat(1.55f);
                        out.writeByte(1);
                        out.writeInt(victimId);
                        out.writeByte(0); // mobCount
                        out.writeByte(playerHits.size());
                        for (long[] h : playerHits) {
                            out.writeInt((int) h[0]);
                            out.writeLong(h[1]);
                            out.writeByte((byte) h[2]);
                        }
                    });
                    GameWorld.schedule(() -> z.broadcast(18, out -> {
                        out.writeInt(bossId);
                        out.writeByte(9);
                        out.writeByte(3);
                    }), 650);
                }, chargeMs);
                break;
            }
            default: {
                // Direct Boss skills:
                // boss1 (#36 -> cmd=18 byte 1 Đánh thường Boss), #2 Kamehameha Boss, #8 Galick Ho Boss,
                // #10 Final Flash Boss, #11 Bigbang Attack Boss, #13 Atomic Blast Boss, #14 Masenko Boss,
                // #15 Liên Hoàn Pháo Kích Boss, #17 Ki Blast Boss, #26 Hỏa Công Khí Boss!
                final int cmdSkill = (sid == 2 || sid == 8 || sid == 10 || sid == 11 || sid == 13
                    || sid == 14 || sid == 15 || sid == 17 || sid == 26) ? sid : 1;
                if (cmdSkill == 1) {
                    // Final safety guard: NEVER allow melee swing packet if victim already moved out of contact!
                    if (Math.abs(victim.x - rt.actor.x) > BOSS_MELEE_RANGE_X + 14.0
                        || Math.abs(victim.y - rt.actor.y) > BOSS_MELEE_RANGE_Y + 18.0) {
                        rt.castLockUntilMs = now;
                        break;
                    }
                }
                int syncDelay = (cmdSkill == 1) ? 220 : 480;
                long[] res = computeBossHitDamage(rt, victim, slot.dmgPercent, false);
                applyCommittedDamageToPlayer(z, rt, victim, res[0], syncDelay);
                z.broadcast(18, out -> {
                    out.writeInt(bossId);
                    out.writeByte(cmdSkill);
                    out.writeByte(1); // targetType = 1 (Player)
                    out.writeInt(victimId);
                    out.writeByte(0); // 0 mob hits
                    out.writeByte(1); // 1 player hit
                    out.writeInt(victimId);
                    out.writeLong(res[0]);
                    out.writeByte((byte) res[1]);
                });
                break;
            }
        }
    }

    private static void startBossRegen(GameWorld.ZoneInstance z, BossRuntime rt, long now) {
        DataMain.BossSkillConfig cfg21 = DataMain.getBossSkillConfig(21);
        int rawMs = Math.max(1000, Math.round(((cfg21 != null && cfg21.durationSec > 0f) ? cfg21.durationSec : 3.2f) * 1000f));
        final int durMs = (rawMs / 10) * 10 + 7; // Preserve %10=7 Lv.7 VFX!
        rt.regenUntilMs = now + rawMs;
        rt.nextRegenTickMs = now + 800L;
        rt.castLockUntilMs = now + rawMs;
        broadcastBossChat(z, rt.actor.playerId, "Tái tạo năng lượng!!");
        z.broadcast(18, out -> {
            out.writeInt(rt.actor.playerId);
            out.writeByte(21);
            out.writeByte(0);
            out.writeInt(durMs);
        });
    }

    private static void activateBossShield(GameWorld.ZoneInstance z, BossRuntime rt, int shieldMs, long now) {
        final int effShieldMs = Math.max(1000, shieldMs);
        rt.shieldUntilMs = now + effShieldMs;
        rt.castLockUntilMs = now + 500L;
        broadcastBossChat(z, rt.actor.playerId, "Khiên năng lượng kích hoạt!!");
        z.broadcast(18, out -> {
            out.writeInt(rt.actor.playerId);
            out.writeByte(16);
            out.writeByte(0);
            out.writeInt(effShieldMs);
        });
    }

    /** Exact NRO Broly.resetPoint(): grows MaxHP & Dame as Broly fights! */
    private static void growBrolyPower(GameWorld.ZoneInstance z, BossRuntime rt, int pctBoost, long now) {
        long oldMax = rt.actor.maxHp;
        if (oldMax >= 50_000_000L) return;
        long addHp = Math.max(250_000L, (oldMax * pctBoost) / 100L);
        long newMax = Math.min(50_000_000L, oldMax + addHp);
        rt.actor.maxHp = newMax;
        rt.actor.hp = Math.min(newMax, rt.actor.hp + addHp);
        rt.currentDame = Math.min(280_000L, Math.max(rt.spec.dame, newMax / 100L));
        rt.actor.attack = rt.currentDame;
        broadcastBossHpUpdate(z, rt);
        if (ThreadLocalRandom.current().nextInt(100) < 45) {
            broadcastBossChat(z, rt.actor.playerId, "Càng đánh ta càng mạnh lên!! Hahaha!!");
        }
    }

    private static void touchBossPlayerDamageTimer(BossRuntime rt, long now) {
        if (rt == null) return;
        rt.lastPlayerDamageAtMs = now;
        if (rt.isCellJrMinion && rt.parentCellBossPlayerId > 0) {
            BossRuntime parent = RUNTIMES_BY_PLAYER_ID.get(rt.parentCellBossPlayerId);
            if (parent != null) {
                parent.lastPlayerDamageAtMs = now;
            }
        }
        if (rt.spec.squadKey != null) {
            for (BossRuntime mem : getSquadMembers(rt.spec.squadKey)) {
                mem.lastPlayerDamageAtMs = now;
            }
        }
    }

    /**
     * Authoritative NRO Boss.injured() + FutureBoss.injured() + Broly.injured() handler!
     * Applies damage to rt.actor, grants NRO per-hit Tiềm năng, triggers Phase-2 transformation or final kill,
     * and returns the exact dealt damage to write into cmd=18 playerHits!
     */
    public static synchronized long applyPlayerHitToBoss(
        GameWorld.ZoneInstance z, PlayerAccount attacker, BossRuntime rt,
        long rawPlayerDmg, boolean isPiercing, int impactDropDelayMs, long now
    ) {
        return applyPlayerHitToBoss(z, attacker, rt, rawPlayerDmg, isPiercing, impactDropDelayMs, now, -1, false);
    }

    public static synchronized long applyPlayerHitToBoss(
        GameWorld.ZoneInstance z, PlayerAccount attacker, BossRuntime rt,
        long rawPlayerDmg, boolean isPiercing, int impactDropDelayMs, long now,
        int skillId, boolean ignoreTargetDebuffs
    ) {
        int actorId = attacker != null ? attacker.playerId : 0;
        return applyPlayerHitToBoss(z, attacker, actorId, rt, rawPlayerDmg, isPiercing, impactDropDelayMs, now, skillId, ignoreTargetDebuffs);
    }

    public static synchronized long applyPlayerHitToBoss(
        GameWorld.ZoneInstance z, PlayerAccount attacker, int attackerActorId, BossRuntime rt,
        long rawPlayerDmg, boolean isPiercing, int impactDropDelayMs, long now,
        int skillId, boolean ignoreTargetDebuffs
    ) {
        if (rt == null || !isBossAttackableInZone(rt, z)) return 0L;

        // Refresh 15-minute idle reset clock whenever any player/disciple actively attacks this Boss!
        if (rawPlayerDmg > 0L) {
            touchBossPlayerDamageTimer(rt, now);
        }

        // Immediately lock aggro onto attacker (Player >0 or Disciple <0) if Boss had no active target!
        if (attackerActorId != 0 && rt.targetPlayerId == 0) {
            rt.targetPlayerId = attackerActorId;
            rt.roamActive = false;
            rt.lastCombatActivityMs = now;
        }

        // Wake up sleep on hit (+50%..+110% wake-up bonus unless ignoreTargetDebuffs is true!)
        if (now < rt.actor.sleepUntilMs) {
            int wakePct = Math.max(50, rt.actor.sleepWakeBonusPct);
            rt.actor.sleepUntilMs = 0L;
            if (!ignoreTargetDebuffs) {
                rawPlayerDmg = Math.round(rawPlayerDmg * (1.0 + wakePct / 100.0));
            }
            z.broadcast(80, out -> {
                out.writeByte(5);
                out.writeByte(0);
                out.writeInt(rt.actor.playerId);
                out.writeInt(0);
            });
            z.broadcast(18, out -> {
                out.writeInt(rt.actor.playerId);
                out.writeByte(42);
                out.writeByte(2); // Wake up & clear NRO sleep Zzz
                out.writeByte(1);
                out.writeInt(rt.actor.playerId);
            });
        }
        if (!ignoreTargetDebuffs && now < rt.actor.socolaUntilMs && rt.actor.socolaBonusPct > 0) {
            rawPlayerDmg = Math.round(rawPlayerDmg * (1.0 + rt.actor.socolaBonusPct / 100.0));
        }

        // Interrupt Regen channel if hit by piercing ultimate
        if (rt.regenUntilMs > now && isPiercing) {
            rt.regenUntilMs = 0L;
            z.broadcast(18, out -> {
                out.writeInt(rt.actor.playerId);
                out.writeByte(21);
                out.writeByte(1);
            });
        }

        // Trait #1 & #2: Miễn nhiễm chưởng / Hấp thụ chưởng hồi HP (kiểu APK 19 / APK 20)!
        if (isBeamPlayerSkill(skillId)) {
            if (rt.spec.absorbBeamPct > 0) {
                long healAmt = Math.max(1L, (rawPlayerDmg * rt.spec.absorbBeamPct) / 100L);
                rt.actor.hp = Math.min(rt.actor.maxHp, rt.actor.hp + healAmt);
                syncMetadataMirror(rt);
                GameWorld.schedule(() -> {
                    if (rt.actor.hp > 0L && rt.state != STATE_DYING && rt.state != STATE_REST) {
                        broadcastBossHpUpdate(z, rt);
                    }
                }, Math.max(25, impactDropDelayMs + 25));
                if (now - rt.lastDodgeChatMs >= 1400L) {
                    rt.lastDodgeChatMs = now;
                    broadcastBossChat(z, rt.actor.playerId, "Hahaha!! Năng lượng chưởng ngon quá (+" + healAmt + " HP)!!");
                }
                return 0L;
            }
            if (rt.spec.immuneBeam) {
                if (now - rt.lastDodgeChatMs >= 1400L) {
                    rt.lastDodgeChatMs = now;
                    broadcastBossChat(z, rt.actor.playerId, "Vô ích thôi! Chưởng năng lượng không gây được sát thương lên ta đâu!!");
                }
                return 0L;
            }
        }

        // 1. Energy Shield reduces hits to -1, and shatters immediately if incoming damage > 1.5x MaxHP!
        if (now < rt.shieldUntilMs) {
            long breakThreshold = Math.round(rt.actor.maxHp * 1.5);
            if (rawPlayerDmg > breakThreshold) {
                rt.shieldUntilMs = 0L;
                z.broadcast(18, out -> {
                    out.writeInt(rt.actor.playerId);
                    out.writeByte(16);
                    out.writeByte(1);
                });
                broadcastBossChat(z, rt.actor.playerId, "Cái gì?! Khiên năng lượng bị phá vỡ rồi sao?!");
            } else {
                if (now - rt.lastDodgeChatMs >= 1800L) {
                    rt.lastDodgeChatMs = now;
                    broadcastBossChat(z, rt.actor.playerId, "Vô ích thôi! Khiên năng lượng chắn hết rồi!");
                }
                if (rt.actor.hp > 1L) {
                    rt.actor.hp -= 1L;
                    syncMetadataMirror(rt);
                    GameWorld.schedule(() -> {
                        if (rt.actor.hp > 0L && rt.state != STATE_DYING && rt.state != STATE_REST) {
                            broadcastBossHpUpdate(z, rt);
                        }
                    }, Math.max(25, impactDropDelayMs + 30));
                }
                return 1L;
            }
        }

        // 2. NRO Boss 8% Dodge ("Xí hụt") on non-piercing attacks when not stunned/bound
        if (!isPiercing && !isBossIncapacitated(rt, now) && ThreadLocalRandom.current().nextInt(100) < 8) {
            if (now - rt.lastDodgeChatMs >= 1300L) {
                rt.lastDodgeChatMs = now;
                broadcastBossChat(z, rt.actor.playerId, DODGE_CHATS[ThreadLocalRandom.current().nextInt(DODGE_CHATS.length)]);
            }
            return 0L;
        }

        // 3. NRO FutureBoss.injured (*0.8) + Boss.injured (/2 - def) on non-piercing hits
        long dmg = rawPlayerDmg;
        if (!isPiercing) {
            if (rt.isFutureBossTier) {
                dmg = (dmg * 80L) / 100L;
            }
            long bossDef = Math.max(0L, rt.spec.level * 50L);
            dmg = (dmg / 2L) - bossDef;
            if (dmg < 1L) dmg = 1L;
        }

        // 4. NRO Broly.java: Base Broly resists weak/basic attacks and caps single-hit damage!
        boolean brolySurgeAfterHit = false;
        if (rt.isBaseBroly) {
            if (!isPiercing && dmg < rt.actor.maxHp / 80L) {
                dmg = 1L;
            }
            long cap = Math.max(50_000L, rt.actor.maxHp / 3L);
            if (dmg > cap) dmg = cap;
            rt.brolyHitCount++;
            if (rt.brolyHitCount >= rt.brolyNextResetHits) {
                rt.brolyHitCount = 0;
                rt.brolyNextResetHits = ThreadLocalRandom.current().nextInt(10, 16);
                brolySurgeAfterHit = true;
            }
        }

        // Trait #3 & #4: Sát thương nhận cố định X (fixedDmgTaken) & Trần sát thương tối đa X% MaxHP (maxDmgPctHp)!
        if (rt.spec.fixedDmgTaken > 0L) {
            dmg = rt.spec.fixedDmgTaken;
        } else if (rt.spec.maxDmgPctHp > 0.0) {
            long maxCap = Math.max(1L, Math.round(rt.actor.maxHp * (rt.spec.maxDmgPctHp / 100.0)));
            if (dmg > maxCap) dmg = maxCap;
        }

        if (attackerActorId != 0 && (rt.targetPlayerId == 0 || ThreadLocalRandom.current().nextInt(100) < 35)) {
            rt.targetPlayerId = attackerActorId;
        }
        if (attackerActorId > 0 && attacker != null) {
            attacker.lastHitBossId = rt.actor.playerId;
            attacker.lastHitBossUntilMs = now + 12_000L;
        }
        rt.lastCombatActivityMs = now;

        // 5. Grant NRO per-hit Tiềm năng (when hit directly by Player; Pet hits grant Pet EXP in PetManager)!
        syncMetadataMirror(rt);
        if (attackerActorId > 0 && attacker != null) {
            final long tnGain = GameWorld.computeNroHitTiemNangPublic(attacker, rt.mob, dmg);
            if (impactDropDelayMs > 0) {
                GameWorld.schedule(() -> {
                    if (attacker.conn != null && attacker.conn.isConnected()) {
                        GameWorld.addPlayerExp(attacker, tnGain);
                    }
                }, impactDropDelayMs);
            } else {
                GameWorld.addPlayerExp(attacker, tnGain);
            }
        }

        // 6. Check Multi-Phase Transformation (Fide 1->2->3, Xên 1->2->3, Cooler 1->2, Broly -> Super Broly!)
        boolean hasNextPhase = (rt.currentPhaseIdx + 1 < rt.phases.size())
            || (rt.isBaseBroly && rt.currentPhaseIdx == 0 && rt.actor.maxHp >= 12_000_000L);
        if (rt.actor.hp - dmg <= 0L && hasNextPhase) {
            long clampedDealt = Math.max(0L, rt.actor.hp - 1L);
            rt.actor.hp = 1L;
            syncMetadataMirror(rt);
            triggerNextPhaseEvolution(z, rt, attacker, impactDropDelayMs, now);
            GameWorld.schedule(() -> {
                if (rt.actor.hp > 0L && rt.state != STATE_DYING && rt.state != STATE_REST) {
                    broadcastBossHpUpdate(z, rt);
                }
            }, Math.max(25, impactDropDelayMs + 25));
            return clampedDealt;
        }

        // 7. Apply damage, #106 Hút HP/KI, Trait #7 Phản sát thương, Trait #8 Cuồng nộ, Xên Hoàn Thiện 50% HP, & Final Kill!
        long actualDealt = Math.min(rt.actor.hp, Math.max(1L, dmg));
        rt.actor.hp = Math.max(0L, rt.actor.hp - actualDealt);
        if (attacker != null && actualDealt > 0L) {
            GameWorld.applyPlayerLeechOnHit(attacker, actualDealt);
        }
        if (brolySurgeAfterHit && rt.actor.hp > 0L) {
            growBrolyPower(z, rt, 10, now);
        }
        if (rt.spec.reflectDmgPct > 0 && actualDealt > 0L && attacker != null && attacker.playerId > 0 && !attacker.isBoss && attacker.hp > 1L) {
            long refl = Math.max(1L, (actualDealt * rt.spec.reflectDmgPct) / 100L);
            attacker.hp = Math.max(1L, attacker.hp - refl);
            if (attacker.conn != null) {
                PacketWriter.sendHpMpUpdate(attacker.conn, attacker);
            }
        }
        if (rt.actor.hp > 0L && rt.spec.berserkHpPct > 0 && !rt.berserkActive
            && rt.actor.hp * 100L <= rt.actor.maxHp * rt.spec.berserkHpPct) {
            rt.berserkActive = true;
            broadcastBossChat(z, rt.actor.playerId, "GRAAAA!! Cuồng nộ bùng phát (+" + rt.spec.berserkBonusDmgPct + "% Sức đánh, -40% Hồi chiêu)!!");
        }
        syncMetadataMirror(rt);

        if (rt.actor.hp > 0L && rt.spec.summonCellJrAtHalfHp && !rt.checkedCellJr50Pct && rt.actor.hp <= rt.actor.maxHp / 2L) {
            rt.checkedCellJr50Pct = true;
            if (ThreadLocalRandom.current().nextBoolean()) {
                summonSevenCellJuniors(z, rt, attacker, now);
            }
        }

        if (rt.actor.hp <= 0L) {
            startBossDyingSequence(z, rt, attacker, impactDropDelayMs, now);
        } else {
            // Authoritatively sync surviving Boss HP right after client impact so Client abh.t.j NEVER falsely drops to 0 (tombstone bug)!
            GameWorld.schedule(() -> {
                if (rt.actor.hp > 0L && rt.state != STATE_DYING && rt.state != STATE_REST) {
                    broadcastBossHpUpdate(z, rt);
                }
            }, Math.max(25, impactDropDelayMs + 30));
        }
        return actualDealt;
    }

    private static void triggerNextPhaseEvolution(GameWorld.ZoneInstance z, BossRuntime rt, PlayerAccount attacker, int impactDropDelayMs, long now) {
        final int finishedPhaseNum = rt.currentPhaseIdx + 1;
        final String finishedName = rt.actor.name;
        rt.evolvedPhase2 = true;
        rt.state = STATE_TRANSFORMING;
        rt.stateUntilMs = now + Math.max(0, impactDropDelayMs) + 850L;
        rt.castLockUntilMs = rt.stateUntilMs + 100L;
        if (rt.kaiokenUntilMs > 0L) {
            rt.kaiokenUntilMs = 0L;
            z.broadcast(18, out -> {
                out.writeInt(rt.actor.playerId);
                out.writeByte(6);
                out.writeByte(1);
            });
        }
        rt.shieldUntilMs = 0L;
        rt.regenUntilMs = 0L;
        rt.actor.bindUntilMs = 0L;
        GameWorld.releaseTroiOnTarget(z, (byte) 1, rt.actor.playerId);
        rt.transformTriggerAttacker = attacker;
        setBossPkType(z, rt, (byte) 0); // Invulnerable Non-PK during transformation roar!

        // Drop current Phase items & advance sequential Phase Quest (Fide 1->2->3, Xên 1->2->3, Cooler 1->2)!
        Runnable dropPhaseRewards = () -> {
            if (attacker != null) {
                QuestManager.onBossPhaseDefeated(attacker, finishedName, finishedPhaseNum);
                DataMain.MapDef md = DataMain.MAPS.get(z.mapId);
                float dropY = (md != null ? md.findGroundY(rt.actor.x) : (rt.actor.y - 68f)) + 22f;
                rt.mob.x = rt.actor.x;
                rt.mob.y = dropY;
                GameWorld.onMobKilled(z, attacker, rt.mob);
            }
        };
        if (impactDropDelayMs > 0) {
            GameWorld.schedule(dropPhaseRewards, impactDropDelayMs);
        } else {
            dropPhaseRewards.run();
        }

        String roar = rt.talkAfter.length > 0 ? rt.talkAfter[0] : "Ác quỷ biến hình, hêy aaa.......";
        broadcastBossChat(z, rt.actor.playerId, roar);

        // Play character power-up scream pose using allowed TLR skill #21!
        z.broadcast(18, out -> {
            out.writeInt(rt.actor.playerId);
            out.writeByte(21);
            out.writeByte(0);
            out.writeInt(1407);
        });
    }

    private static void completeNextPhaseEvolution(GameWorld.ZoneInstance z, BossRuntime rt, long now) {
        PlayerAccount a = rt.actor;
        z.broadcast(18, out -> {
            out.writeInt(a.playerId);
            out.writeByte(21);
            out.writeByte(1);
        });

        rt.currentPhaseIdx++;
        WorldConfig.BossPhaseSpec nextP;
        if (rt.currentPhaseIdx < rt.phases.size()) {
            nextP = rt.phases.get(rt.currentPhaseIdx);
        } else {
            nextP = new WorldConfig.BossPhaseSpec(
                rt.phase2DisplayName,
                rt.spec.phase2CharDataId > 0 ? rt.spec.phase2CharDataId : a.bossCharDataId,
                rt.spec.phase2AvatarIconId > 0 ? rt.spec.phase2AvatarIconId : a.bossAvatarIconId,
                rt.spec.nextFormTemplateId > 0 ? rt.spec.nextFormTemplateId : rt.mob.templateId,
                rt.phase2Dame,
                rt.phase2MaxHp,
                rt.spec.specialDropItems
            );
        }

        if (nextP.charDataId > 0) a.bossCharDataId = nextP.charDataId;
        if (nextP.avatarIconId > 0) a.bossAvatarIconId = nextP.avatarIconId;
        if (nextP.mobTemplateId > 0) rt.mob.templateId = nextP.mobTemplateId;
        rt.mob.bossSpecialDrops = nextP.dropItems;
        a.name = nextP.displayName;
        rt.currentDame = Math.max(100L, nextP.dame);
        a.attack = rt.currentDame;
        a.maxHp = Math.max(100L, nextP.maxHp);
        a.hp = a.maxHp;
        syncMetadataMirror(rt);

        // 1) Swap 101-pose character sprite (cmd=65)!
        final int newCharId = a.getCharDataId();
        z.broadcast(65, out -> {
            out.writeInt(a.playerId);
            out.writeInt(newCharId);
        });
        // 2) Update overhead & HUD name (cmd=79 sub=10)!
        z.broadcast(79, out -> {
            out.writeByte(10);
            out.writeInt(a.playerId);
            out.writeUTF(a.name);
        });
        // 3) Refill HP bar to 100% (cmd=52 sub=5)!
        broadcastBossHpUpdate(z, rt);
        // 4) Hold Non-PK (pkType=0, white name) for ~3s speaking Phase dialogue BEFORE turning red (pkType=3)!
        setBossPkType(z, rt, (byte) 0);
        rt.state = STATE_PHASE_TALK;
        rt.stateUntilMs = now + 3_000L;
        rt.castLockUntilMs = rt.stateUntilMs;
        broadcastBossChat(z, a.playerId, "Hãy chiêm ngưỡng sức mạnh thật sự của " + a.name + "!!");
    }

    private static void clearCellJrMinionsForParent(int parentPlayerId) {
        Iterator<Map.Entry<Integer, BossRuntime>> it = RUNTIMES_BY_PLAYER_ID.entrySet().iterator();
        while (it.hasNext()) {
            BossRuntime m = it.next().getValue();
            if (m.isCellJrMinion && m.parentCellBossPlayerId == parentPlayerId) {
                GameWorld.ZoneInstance mz = GameWorld.getZone(m.actor.mapId, m.actor.zoneId);
                broadcastBossExitMap(mz, m.actor.playerId, (byte) 0);
                it.remove();
            }
        }
    }

    private static int countAliveCellJrMinions(int parentPlayerId) {
        int cnt = 0;
        for (BossRuntime m : RUNTIMES_BY_PLAYER_ID.values()) {
            if (m.isCellJrMinion
                && m.parentCellBossPlayerId == parentPlayerId
                && m.actor.hp > 0L
                && m.state != STATE_REST
                && m.state != STATE_DYING) {
                cnt++;
            }
        }
        return cnt;
    }

    private static void summonSevenCellJuniors(GameWorld.ZoneInstance z, BossRuntime cellRt, PlayerAccount attacker, long now) {
        clearCellJrMinionsForParent(cellRt.actor.playerId);
        cellRt.state = STATE_CELL_WAIT_JR;
        cellRt.roamActive = false;
        setBossPkType(z, cellRt, (byte) 0); // Xên Hoàn Thiện turns Non-PK (white name) standing back watching!
        broadcastBossChat(z, cellRt.actor.playerId, "Hahaha!! Ra đây chơi đùa với đối thủ đi, 7 đứa con Xên Con của ta!!");

        DataMain.MapDef md = DataMain.MAPS.get(z.mapId);
        float center = cellRt.actor.x;
        float[] offsets = new float[]{-330f, -220f, -110f, 90f, 190f, 290f, 390f};
        int jrLv = Math.max(35, cellRt.spec.level - 4);
        long jrDame = Math.max(8_000L, cellRt.currentDame / 3L);
        long jrHp = Math.max(2_000_000L, cellRt.actor.maxHp / 9L);

        for (int i = 0; i < 7; i++) {
            float sx = md != null ? Math.max(180f, Math.min(md.pixelW - 180f, center + offsets[i])) : (center + offsets[i]);
            float sy = charGroundY(md, sx);
            int jrSpecId = 5000 + (cellRt.spec.id * 10) + i;
            String jrName = "Xên Con " + (i + 1);
            WorldConfig.WorldBossSpec jrSpec = new WorldConfig.WorldBossSpec(
                jrSpecId, 155, 0, jrName, z.mapId, sx, jrLv, jrDame, jrHp, 999, new int[]{102, 195}
            ).withAppearance(182, 0, 14908, 0);

            PlayerAccount jrActor = createBossPlayerAccount(jrSpec);
            jrActor.playerId = BOSS_CELL_JR_ID_BASE + (cellRt.spec.id * 10) + i;
            jrActor.zoneId = z.zoneId;
            jrActor.x = sx;
            jrActor.y = sy;
            jrActor.hp = jrHp;
            jrActor.maxHp = jrHp;
            jrActor.pkType = 3;

            GameWorld.LiveMob meta = new GameWorld.LiveMob();
            meta.mobId = jrActor.playerId;
            meta.templateId = 155;
            meta.level = jrLv;
            meta.baseMaxHp = jrHp;
            meta.maxHp = jrHp;
            meta.hp = jrHp;
            meta.x = sx;
            meta.y = sy;
            meta.noRespawn = true;
            meta.isWorldBoss = false;
            meta.bossDisplayName = jrName;
            meta.bossMapId = z.mapId;
            meta.bossZoneId = z.zoneId;
            meta.bossSpecialDrops = new int[]{102, 195};

            BossRuntime jrRt = new BossRuntime(jrSpec, jrActor, meta);
            jrRt.isCellJrMinion = true;
            jrRt.parentCellBossPlayerId = cellRt.actor.playerId;
            jrRt.homeX = sx;
            jrRt.homeY = sy;
            RUNTIMES_BY_PLAYER_ID.put(jrActor.playerId, jrRt);
            broadcastBossSpawn(z, jrRt, true);
            engageActiveCombat(z, jrRt, attacker != null ? attacker.playerId : -1, now);
        }
        if (attacker != null && attacker.conn != null) {
            PacketWriter.sendToast(attacker.conn, "Xên Hoàn Thiện đã triệu hồi 7 Xên Con! Hãy tiêu diệt hết 7 Xên Con để đánh tiếp Xên Hoàn Thiện!");
        }
    }

    private static void startBossDyingSequence(GameWorld.ZoneInstance z, BossRuntime rt, PlayerAccount killer, int impactDropDelayMs, long now) {
        final int finalPhaseNum = rt.currentPhaseIdx + 1;
        final String defeatedBossName = rt.actor.name;
        rt.state = STATE_DYING;
        // Snappy 650ms defeat line + puff despawn so Boss never lingers on the ground as a tombstone!
        rt.stateUntilMs = now + Math.max(0, impactDropDelayMs) + 650L;
        rt.finalKiller = killer;
        if (rt.kaiokenUntilMs > 0L) {
            rt.kaiokenUntilMs = 0L;
            z.broadcast(18, out -> {
                out.writeInt(rt.actor.playerId);
                out.writeByte(6);
                out.writeByte(1);
            });
        }
        rt.shieldUntilMs = 0L;
        rt.regenUntilMs = 0L;
        rt.actor.bindUntilMs = 0L;
        GameWorld.releaseTroiOnTarget(z, (byte) 1, rt.actor.playerId);
        rt.targetPlayerId = 0;
        setBossPkType(z, rt, (byte) 0);

        // Speak defeat line, sync authoritative hp=0, advance final Phase Quest & drop rewards right on impact!
        Runnable rewardAndChat = () -> {
            rt.actor.hp = 0L;
            broadcastBossHpUpdate(z, rt);
            if (rt.talkAfter.length > 0) {
                broadcastBossChat(z, rt.actor.playerId, rt.talkAfter[rt.talkAfter.length - 1]);
            }
            if (killer != null) {
                if (!rt.isCellJrMinion && !rt.isDungeonBoss) {
                    QuestManager.onBossPhaseDefeated(killer, defeatedBossName, finalPhaseNum);
                    PetManager.tryGrantDiscipleFromSuperBroly(killer, defeatedBossName, rt.mob.templateId);
                }
                DataMain.MapDef md = DataMain.MAPS.get(z.mapId);
                float dropY = (md != null ? md.findGroundY(rt.actor.x) : (rt.actor.y - 68f)) + 22f;
                rt.mob.x = rt.actor.x;
                rt.mob.y = dropY;
                GameWorld.onMobKilled(z, killer, rt.mob);
            }
        };
        if (impactDropDelayMs > 0) {
            GameWorld.schedule(rewardAndChat, impactDropDelayMs);
        } else {
            rewardAndChat.run();
        }
    }

    private static void finalizeBossDeathAndDespawn(GameWorld.ZoneInstance z, BossRuntime rt, long now) {
        PlayerAccount killer = rt.finalKiller;
        rt.finalKiller = null;
        rt.state = STATE_REST;

        if (rt.isDungeonBoss || rt.isCellJrMinion) {
            rt.mob.respawnAtMs = 0L;
            rt.mob.noRespawn = true;
            syncMetadataMirror(rt);
            broadcastBossExitMap(z, rt.actor.playerId, (byte) 0);
            RUNTIMES_BY_PLAYER_ID.remove(rt.actor.playerId);
            return;
        }

        rt.mob.respawnAtMs = now + Math.max(1, rt.spec.respawnMinutes) * 60_000L;
        syncMetadataMirror(rt);

        // Vanish puff (cmd=51 exitType=0) clears PlayerTargetHud automatically!
        broadcastBossExitMap(z, rt.actor.playerId, (byte) 0);

        // Squad Relay (GINYU / BARDOCK): immediately activate the next waiting squadmate!
        if (rt.spec.squadKey != null) {
            List<BossRuntime> members = getSquadMembers(rt.spec.squadKey);
            BossRuntime nextMember = null;
            for (BossRuntime mem : members) {
                if (mem.spec.squadOrder > rt.spec.squadOrder && mem.state == STATE_SQUAD_STANDBY && mem.actor.hp > 0) {
                    nextMember = mem;
                    break;
                }
            }
            if (nextMember != null) {
                nextMember.state = STATE_TALK_BEFORE;
                nextMember.talkStep = 0;
                nextMember.stateUntilMs = now + 600L; // +600ms step-up + 2x2200ms..2500ms (~5s total intro before PK=3!)
                nextMember.targetPlayerId = killer != null ? killer.playerId : 0;
                touchBossPlayerDamageTimer(nextMember, now);
                if (killer != null && killer.conn != null) {
                    PacketWriter.sendToast(killer.conn, nextMember.actor.name + " đã bước lên tiếp chiến!");
                }
            } else {
                long squadRespawnAt = now + Math.max(1, rt.spec.respawnMinutes) * 60_000L;
                for (BossRuntime mem : members) {
                    mem.mob.respawnAtMs = squadRespawnAt;
                }
            }
            return;
        }
    }

    // =========================================================================
    // PHÓ BẢN DOANH TRẠI ĐỘC NHÃN — 5 INSTANCE-SCOPED 101-POSE FLOOR BOSSES
    // =========================================================================
    public static synchronized void clearDoanhTraiInstanceBosses(int instanceSlotId) {
        Iterator<Map.Entry<Integer, BossRuntime>> it = RUNTIMES_BY_PLAYER_ID.entrySet().iterator();
        while (it.hasNext()) {
            BossRuntime rt = it.next().getValue();
            if (rt.isDungeonBoss && rt.dungeonInstanceId == instanceSlotId) {
                GameWorld.ZoneInstance z = GameWorld.getZone(rt.actor.mapId, rt.actor.zoneId);
                broadcastBossExitMap(z, rt.actor.playerId, (byte) 0);
                it.remove();
            }
        }
    }

    public static int countAliveDungeonBossesInZone(GameWorld.ZoneInstance z) {
        if (z == null) return 0;
        int alive = 0;
        for (BossRuntime rt : RUNTIMES_BY_PLAYER_ID.values()) {
            if (rt.isDungeonBoss
                && rt.actor.mapId == z.mapId
                && rt.actor.zoneId == z.zoneId
                && rt.actor.hp > 0L
                && rt.state != STATE_REST
                && rt.state != STATE_DYING) {
                alive++;
            }
        }
        return alive;
    }

    /**
     * Spawns the 5 Red Ribbon 101-pose Bosses across Muscle Tower rooms (#68 -> #67 -> #66 -> #69 -> #70)
     * for a newly opened Doanh Trại instance slot (0..4):
     *   - Tầng 1 (#68): Đại tá Silver   (charData=194, icon=15845)
     *   - Tầng 2 (#67): Đại tướng Blue  (charData=148, icon=12498)
     *   - Tầng 3 (#66): Ninja Murasaki  (charData=191, icon=15636)
     *   - Tầng 4 (#69): Đại tá Violet   (charData=149, icon=12560)
     *   - Hầm cuối (#70): Buyon         (charData=193, icon=15785)
     */
    public static synchronized void spawnDoanhTraiInstanceBosses(int instanceSlotId, long now) {
        clearDoanhTraiInstanceBosses(instanceSlotId);
        byte zId = (byte) instanceSlotId;

        Object[][] floors = new Object[][]{
            // {floorIdx, mapId, spawnX, mobTplId, name, lv, dame, maxHp, charDataId, iconId, dropItems, skills, talkBefore, talkAfter}
            {0, 68, 3050f, 87,  "Đại tá Silver",  54, 15_000L,  4_500_000L, 194, 119400, new int[]{377, 102, 245}, new int[]{1, 17, 8, 15, 23},
                new String[]{"Kẻ nào dám xông vào Tháp Cơ Bắp?!", "Đỡ cú đấm tốc độ của Đại tá Silver đây!"},
                new String[]{"Cấp trên... có kẻ đột nhập lên tầng 2 rồi..."}},
            {1, 67, 3050f, 79,  "Đại tướng Blue", 56, 18_000L,  6_500_000L, 148, 114800, new int[]{269, 102, 204}, new int[]{1, 17, 14, 25, 23},
                new String[]{"Quân đoàn Độc Nhãn sẽ chôn vùi ngươi tại đây!", "Nếm thử tuyệt kỹ của Đại tướng Blue!"},
                new String[]{"Không thể nào... sao ngươi phá được chiêu thức của ta?!"}},
            {2, 66, 3050f, 80,  "Ninja Murasaki", 57, 22_000L,  9_000_000L, 191, 119100, new int[]{375, 102, 204}, new int[]{1, 26, 5, 15, 23},
                new String[]{"Nhẫn thuật tối thượng của Ninja Murasaki!", "Đừng hòng bước qua Tầng 3!"},
                new String[]{"Ái da... nhẫn thuật thất bại mất rồi..."}},
            {3, 69, 3050f, 74,  "Đại tá Violet",  59, 26_000L, 12_000_000L, 149, 114900, new int[]{270, 102, 205}, new int[]{1, 17, 2, 10, 19},
                new String[]{"Ngươi đi được tới Tầng 4 cũng khá đấy!", "Nhưng đây là điểm dừng cuối cùng của ngươi!"},
                new String[]{"Cẩn thận... dưới Hầm quái vật là con quái vật Buyon..."}},
            {4, 70, 1420f, 133, "Buyon",          60, 32_000L, 18_000_000L, 193, 119300, new int[]{185, 186, 102}, new int[]{1, 17, 14, 25, 19, 20},
                new String[]{"Bư... Buyon!! Đói quá, thịt ngon tự tìm tới cửa!!", "Gừaaaa!! Ta sẽ nuốt chửng ngươi!!"},
                new String[]{"Bư... ự... thân thể đàn hồi của ta bị phá vỡ rồi..."}}
        };

        for (Object[] f : floors) {
            int floorIdx = (Integer) f[0];
            int mapId = (Integer) f[1];
            float sx = (Float) f[2];
            int mobTplId = (Integer) f[3];
            String name = (String) f[4];
            int lv = (Integer) f[5];
            long dame = (Long) f[6];
            long maxHp = (Long) f[7];
            int charDataId = (Integer) f[8];
            int iconId = (Integer) f[9];
            int[] drops = (int[]) f[10];
            int[] skillSet = (int[]) f[11];
            String[] tBefore = (String[]) f[12];
            String[] tAfter = (String[]) f[13];

            DataMain.MapDef md = DataMain.MAPS.get(mapId);
            if (md == null) continue;

            int customSpecId = 1000 + instanceSlotId * 10 + floorIdx;
            WorldConfig.WorldBossSpec spec = new WorldConfig.WorldBossSpec(
                customSpecId, mobTplId, 0, name, mapId, sx, lv, dame, maxHp, 999, drops
            ).withAppearance(charDataId, 0, iconId, 0);

            PlayerAccount actor = createBossPlayerAccount(spec);
            actor.playerId = BOSS_DUNGEON_ID_BASE + instanceSlotId * 10 + floorIdx;
            actor.zoneId = zId;
            float clampedX = Math.max(180f, Math.min(md.pixelW - 180f, sx));
            float gy = charGroundY(md, clampedX);
            actor.x = clampedX;
            actor.y = gy;
            actor.hp = maxHp;
            actor.maxHp = maxHp;
            actor.pkType = 0;

            GameWorld.LiveMob meta = new GameWorld.LiveMob();
            meta.mobId = actor.playerId;
            meta.templateId = mobTplId;
            meta.variantId = 0;
            meta.level = lv;
            meta.baseMaxHp = maxHp;
            meta.maxHp = maxHp;
            meta.hp = maxHp;
            meta.x = clampedX;
            meta.y = gy;
            meta.noRespawn = true;
            meta.isWorldBoss = false; // Scoped to Doanh Trại instance, not global Boss list!
            meta.bossDisplayName = name;
            meta.bossMapId = mapId;
            meta.bossZoneId = zId;
            meta.bossSpecialDrops = drops;

            BossRuntime rt = new BossRuntime(spec, actor, meta);
            rt.isDungeonBoss = true;
            rt.dungeonInstanceId = instanceSlotId;
            rt.homeX = clampedX;
            rt.homeY = gy;
            rt.buildCharacterSkills(skillSet, floorIdx == 4, false);
            System.arraycopy(tBefore, 0, rt.talkBefore, 0, Math.min(tBefore.length, rt.talkBefore.length));
            if (tAfter.length > 0 && rt.talkAfter.length > 0) {
                rt.talkAfter[rt.talkAfter.length - 1] = tAfter[0];
            }
            rt.state = STATE_TALK_BEFORE;
            rt.talkStep = 0;
            rt.stateUntilMs = 0L;

            RUNTIMES_BY_PLAYER_ID.put(actor.playerId, rt);
        }
    }

    private static PlayerAccount getPlayerAttack(GameWorld.ZoneInstance z, BossRuntime rt) {
        if (rt.targetPlayerId != 0 && rt.countChangePlayerAttack < rt.targetCountChangePlayerAttack) {
            PlayerAccount cur = findCombatantInZone(z, rt.targetPlayerId);
            if (cur != null && cur.hp > 0L) {
                if (Math.hypot(cur.x - rt.actor.x, cur.y - rt.actor.y) <= BOSS_AGGRO_LEASH_DIST) {
                    return cur;
                }
                // Current target escaped beyond leash distance -> check if another combatant (Player or Disciple) is right here in 520px!
                rt.targetPlayerId = 0;
            } else {
                rt.targetPlayerId = 0;
            }
        }
        // Spot & lock onto any living Player OR Disciple within BOSS_DETECT_RANGE (520px)!
        List<PlayerAccount> candidates = new ArrayList<>();
        for (PlayerAccount c : collectLivingCombatantsInZone(z)) {
            if (Math.hypot(c.x - rt.actor.x, c.y - rt.actor.y) <= BOSS_DETECT_RANGE) {
                candidates.add(c);
            }
        }
        if (candidates.isEmpty()) {
            if (rt.targetPlayerId != 0) {
                DataMain.MapDef md = DataMain.MAPS.get(rt.actor.mapId);
                if (md != null) {
                    stopInPlaceAndScheduleMapRoam(z, rt, md, System.currentTimeMillis());
                } else {
                    rt.targetPlayerId = 0;
                }
            }
            return null;
        }
        PlayerAccount picked = candidates.get(ThreadLocalRandom.current().nextInt(candidates.size()));
        rt.targetPlayerId = picked.playerId;
        rt.countChangePlayerAttack = 0;
        rt.targetCountChangePlayerAttack = ThreadLocalRandom.current().nextInt(12, 22);
        return picked;
    }

    /** Collects both living online Players (>0) and living visible Disciples (<0) in the zone as equal combatants! */
    private static List<PlayerAccount> collectLivingCombatantsInZone(GameWorld.ZoneInstance z) {
        List<PlayerAccount> list = new ArrayList<>();
        if (z == null) return list;
        for (PlayerAccount p : z.players) {
            if (p == null || p.conn == null || !p.conn.isConnected()) continue;
            if (p.hp > 0L) {
                list.add(p);
            }
            PlayerAccount petComb = PetManager.buildLivePetCombatant(p);
            if (petComb != null && petComb.hp > 0L) {
                list.add(petComb);
            }
        }
        return list;
    }

    private static PlayerAccount findCombatantInZone(GameWorld.ZoneInstance z, int actorId) {
        if (z == null || actorId == 0) return null;
        if (actorId > 0) {
            for (PlayerAccount p : z.players) {
                if (p.playerId == actorId && p.conn != null && p.conn.isConnected() && p.hp > 0L) {
                    return p;
                }
            }
            return null;
        }
        int masterId = Math.abs(actorId);
        for (PlayerAccount p : z.players) {
            if (p.playerId == masterId && p.conn != null && p.conn.isConnected()) {
                return PetManager.buildLivePetCombatant(p);
            }
        }
        return null;
    }

    private static PlayerAccount pickNearestLivingPlayer(GameWorld.ZoneInstance z, float x, float y, float maxRadius) {
        PlayerAccount best = null;
        double bestDist = maxRadius;
        for (PlayerAccount c : collectLivingCombatantsInZone(z)) {
            double d = Math.hypot(c.x - x, c.y - y);
            if (d <= bestDist) {
                bestDist = d;
                best = c;
            }
        }
        return best;
    }
}
