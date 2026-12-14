package tlr.server;

import java.util.*;

public final class WorldConfig {
    public static class WaypointSpec {
        public byte id;
        public String name;
        public int toMapId;
        public float x, y, w, h;
        public boolean enterOnClick;
        public float destX, destY;
    }

    public static class NpcSpawnSpec {
        public int npcTemplateId;
        public float x, y, w, h;
    }

    public static class MobSpawnSpec {
        public int mobTemplateId;
        public byte variantId;
        public float x, y;
        public int level;
        public long maxHp;
    }

    public static class SpawnLocation {
        public int mapId;
        public float x;

        public SpawnLocation(int mapId, float x) {
            this.mapId = mapId;
            this.x = x;
        }
    }

    public static class BossPhaseSpec {
        public String displayName;
        public int charDataId;
        public int avatarIconId;
        public int mobTemplateId;
        public long dame;
        public long maxHp;
        public long armor = 0L;
        public int[] dropItems;
        public int[] dropRates = new int[0];

        public BossPhaseSpec(String displayName, int charDataId, int avatarIconId, int mobTemplateId, long dame, long maxHp, int[] dropItems) {
            this.displayName = displayName;
            this.charDataId = charDataId;
            this.avatarIconId = avatarIconId;
            this.mobTemplateId = mobTemplateId;
            this.dame = dame;
            this.maxHp = maxHp;
            this.dropItems = dropItems != null ? dropItems : new int[0];
        }
    }

    public static class WorldBossSpec {
        public int id;
        public int mobTemplateId;
        public int nextFormTemplateId;
        public String displayName;
        public int mapId;
        public float x;
        public int level;
        public long dame;
        public long maxHp;
        public int respawnMinutes;
        public int[] specialDropItems;
        public int[] specialDropRates = new int[0];

        public String squadKey = null;
        public int squadOrder = 0;
        public int charDataId = 178;
        public int phase2CharDataId = 0;
        public int avatarIconId = 117800;
        public int phase2AvatarIconId = 0;
        public int[] allowedSkills = null;
        public boolean summonCellJrAtHalfHp = false;

        // 10 Selectable Boss Special Passives (editable per-Boss on Web Studio!)
        public boolean immuneBeam = false;          // 1. Miễn nhiễm kỹ năng chưởng
        public int absorbBeamPct = 0;               // 2. Hấp thụ chưởng hồi X% sát thương thành HP (APK 19/20)
        public double maxDmgPctHp = 0.0;            // 3. Trần sát thương tối đa X% MaxHP mỗi đòn
        public long fixedDmgTaken = 0L;             // 4. Sát thương nhận cố định X dame mỗi đòn
        public int drainHpPct = 0;                  // 5. Hút X% máu 1 người chơi ngẫu nhiên hồi cho Boss
        public int drainMinSec = 12;
        public int drainMaxSec = 22;
        public boolean immuneCc = false;            // 6. Miễn nhiễm Khống chế (TDHS, Trói, Thôi miên, Sôcôla)
        public int reflectDmgPct = 0;               // 7. Phản sát thương X% lại người đánh
        public int berserkHpPct = 0;                // 8. Cuồng nộ dưới X% HP (+Y% Dame & -40% CD)
        public int berserkBonusDmgPct = 50;
        public int burnKiPct = 0;                   // 9. Đốt X% KI mục tiêu mỗi đòn trúng
        public int regenIdlePct = 0;                // 10. Tự hồi X% HP mỗi Z giây khi ngưng bị đánh >=5s
        public int regenIdleEverySec = 5;

        public final List<SpawnLocation> spawnLocations = new ArrayList<>();
        public final List<BossPhaseSpec> phases = new ArrayList<>();

        public WorldBossSpec(int id, int mobTemplateId, int nextFormTemplateId, String displayName, int mapId, float x, int level, long dame, long maxHp, int respawnMinutes, int[] specialDropItems) {
            this.id = id;
            this.mobTemplateId = mobTemplateId;
            this.nextFormTemplateId = nextFormTemplateId;
            this.displayName = displayName;
            this.mapId = mapId;
            this.x = x;
            this.level = level;
            this.dame = dame;
            this.maxHp = maxHp;
            this.respawnMinutes = respawnMinutes;
            this.specialDropItems = specialDropItems != null ? specialDropItems : new int[0];
            this.spawnLocations.add(new SpawnLocation(mapId, x));
        }

        public WorldBossSpec withSquad(String key, int order) {
            this.squadKey = key;
            this.squadOrder = order;
            return this;
        }

        public WorldBossSpec withAppearance(int charDataId, int phase2CharDataId, int avatarIconId, int phase2AvatarIconId) {
            this.charDataId = charDataId;
            this.phase2CharDataId = phase2CharDataId;
            this.avatarIconId = avatarIconId;
            this.phase2AvatarIconId = phase2AvatarIconId > 0 ? phase2AvatarIconId : avatarIconId;
            if (!this.phases.isEmpty()) {
                BossPhaseSpec p0 = this.phases.get(0);
                p0.charDataId = charDataId;
                p0.avatarIconId = avatarIconId;
            }
            return this;
        }

        public WorldBossSpec withRandomMaps(int[] mapIds, float defaultX) {
            this.spawnLocations.clear();
            for (int m : mapIds) {
                this.spawnLocations.add(new SpawnLocation(m, defaultX));
            }
            if (!this.spawnLocations.isEmpty()) {
                this.mapId = this.spawnLocations.get(0).mapId;
                this.x = this.spawnLocations.get(0).x;
            }
            return this;
        }

        public WorldBossSpec withSpawnLocations(SpawnLocation... locs) {
            this.spawnLocations.clear();
            if (locs != null) {
                Collections.addAll(this.spawnLocations, locs);
            }
            if (!this.spawnLocations.isEmpty()) {
                this.mapId = this.spawnLocations.get(0).mapId;
                this.x = this.spawnLocations.get(0).x;
            }
            return this;
        }

        public WorldBossSpec addPhase(String phaseName, int pCharDataId, int pAvatarIconId, int pMobTplId, long pDame, long pMaxHp, int[] pDrops) {
            if (this.phases.isEmpty()) {
                BossPhaseSpec p0 = new BossPhaseSpec(
                    this.displayName, this.charDataId, this.avatarIconId, this.mobTemplateId,
                    this.dame, this.maxHp, this.specialDropItems
                );
                if (this.specialDropRates != null) p0.dropRates = this.specialDropRates;
                this.phases.add(p0);
            }
            this.phases.add(new BossPhaseSpec(
                phaseName, pCharDataId, pAvatarIconId > 0 ? pAvatarIconId : this.avatarIconId,
                pMobTplId > 0 ? pMobTplId : this.mobTemplateId, pDame, pMaxHp, pDrops
            ));
            return this;
        }

        public WorldBossSpec withAllowedSkills(int... sids) {
            this.allowedSkills = sids;
            return this;
        }

        public WorldBossSpec withCellJr50Pct(boolean enabled) {
            this.summonCellJrAtHalfHp = enabled;
            return this;
        }

        public WorldBossSpec withAbsorbBeam(int pct) {
            this.absorbBeamPct = Math.max(0, pct);
            return this;
        }

        public WorldBossSpec withImmuneBeam(boolean enabled) {
            this.immuneBeam = enabled;
            return this;
        }

        public WorldBossSpec withMaxDmgPctHp(double pct) {
            this.maxDmgPctHp = Math.max(0.0, pct);
            return this;
        }

        public WorldBossSpec withBerserk(int hpPct, int bonusDmgPct) {
            this.berserkHpPct = Math.max(0, Math.min(95, hpPct));
            this.berserkBonusDmgPct = Math.max(5, bonusDmgPct);
            return this;
        }

        public List<BossPhaseSpec> effectivePhases() {
            if (!this.phases.isEmpty()) return this.phases;
            List<BossPhaseSpec> list = new ArrayList<>();
            BossPhaseSpec p0 = new BossPhaseSpec(
                this.displayName, this.charDataId, this.avatarIconId, this.mobTemplateId,
                this.dame, this.maxHp, this.specialDropItems
            );
            if (this.specialDropRates != null) p0.dropRates = this.specialDropRates;
            list.add(p0);
            if (this.phase2CharDataId > 0) {
                String p2Name = this.displayName.contains("Broly")
                    ? (this.displayName.contains("Vampa") ? "Super Broly Vampa" : "Super Broly Huyền Thoại")
                    : (this.displayName + " Tối Thượng");
                BossPhaseSpec p1 = new BossPhaseSpec(
                    p2Name, this.phase2CharDataId,
                    this.phase2AvatarIconId > 0 ? this.phase2AvatarIconId : this.avatarIconId,
                    this.nextFormTemplateId > 0 ? this.nextFormTemplateId : this.mobTemplateId,
                    Math.round(this.dame * 1.35), Math.round(this.maxHp * 1.5), this.specialDropItems
                );
                if (this.specialDropRates != null) p1.dropRates = this.specialDropRates;
                list.add(p1);
            }
            return list;
        }
    }

    private static class PlatformSeg {
        final float x1, x2, topY;
        final boolean oneWay;
        PlatformSeg(float x1, float x2, float topY, boolean oneWay) {
            this.x1 = x1;
            this.x2 = x2;
            this.topY = topY;
            this.oneWay = oneWay;
        }
        float width() { return x2 - x1; }
    }

    public static final Map<Integer, List<WaypointSpec>> MAP_WAYPOINTS = new HashMap<>();
    public static final Map<Integer, List<NpcSpawnSpec>> MAP_NPCS = new HashMap<>();
    public static final Map<Integer, List<MobSpawnSpec>> MAP_MOBS = new HashMap<>();
    public static final List<WorldBossSpec> WORLD_BOSSES = new ArrayList<>();

    // 3-Planet NRO Architecture across 5 Characters:
    // - Xayda (Núi Savah #11 -> Làng Kakarot #13):   1=Goku, 2=Vegeta
    // - Namek (Núi Moori #1  -> Làng Neiru #3):      3=Piccolo
    // - Trái Đất (Núi Paozu #6 -> Làng Aru #8):      4=Gohan, 5=Trunks
    public static boolean isXaydaClass(int classId) { return classId == 1 || classId == 2; }
    public static boolean isNamekClass(int classId) { return classId == 3; }
    public static boolean isEarthClass(int classId) { return classId == 4 || classId == 5; }

    public static byte spaceshipTypeForClass(int classId) {
        if (isXaydaClass(classId)) return 1; // Saiyan Round Pod (#66)
        if (isNamekClass(classId)) return 2; // Namek Spaceship (#65)
        return 0;                            // Capsule Corp Ship (#64)
    }

    public static int homeMapForClass(int classId) {
        if (isXaydaClass(classId)) return 11; // Goku, Vegeta -> Núi Savah
        if (isNamekClass(classId)) return 1;  // Piccolo -> Núi Moori
        return 6;                             // Gohan, Trunks -> Núi Paozu
    }

    public static float homeSpawnXForClass(int classId) {
        if (isXaydaClass(classId)) return 1270f; // Núi Savah courtyard (x=287..1475, y=658.1)
        if (isNamekClass(classId)) return 900f;  // Núi Moori courtyard (x=0..1413, y=508.1)
        return 1330f;                            // Núi Paozu courtyard (x=520..1720, y=732.1)
    }

    public static float homeSpawnYForClass(int classId) {
        if (isXaydaClass(classId)) return 658.1f + 68f;
        if (isNamekClass(classId)) return 508.1f + 68f;
        return 732.1f + 68f;
    }

    public static boolean isPlayerMeleeSkill(int skillId) {
        return skillId == 1 || skillId == 38 || skillId == 39;
    }

    public static int primaryMeleeSkillForClass(int classId) {
        if (isXaydaClass(classId)) return 39; // Chiêu đấm Galick (Xayda)
        if (isNamekClass(classId)) return 38; // Chiêu đấm Demon (Namếc)
        return 1;                             // Chiêu đấm Dragon (Trái Đất)
    }

    public static boolean isDeprecatedPlayerSkill(int skillId) {
        return skillId == 4 || skillId == 24 || skillId == 27;
    }

    // Strictly separated 27 Player-Only Skills across 3 Planets (ZERO Boss-exclusive or legacy 4/24/27 skills!):
    // - Xayda (1=Goku, 2=Vegeta):    [39 Đấm Galick, 35 Antomic V2, 37 Tái Tạo NL, 7 Ozaru, 12 Vụ Nổ Cuối Cùng, 16 Khiên NL, 46 Huýt Sáo, 47 Trói, 28/29 Biến hình]
    // - Namếc (3=Piccolo):           [38 Đấm Demon, 34 Masenko V2, 44 Liên Hoàn, 18 Trị Thương, 22 Makankosappo, 43 Đẻ Trứng, 45 Biến Sôcôla, 16 Khiên NL, 32 Biến hình]
    // - Trái Đất (4=Gohan, 5=Trunks):[1 Đấm Dragon, 33 Kamejoko V2, 3 Thái Dương Hạ San, 40 Kaioken, 9 Genki Dama, 16 Khiên NL, 41 Dịch Chuyển Tức Thời, 42 Thôi Miên, 30/31 Biến hình]
    public static List<Integer> defaultSkillsForClass(int classId) {
        List<Integer> custom = DataMain.studioClassSkills.get(classId);
        if (custom != null && !custom.isEmpty()) {
            List<Integer> clean = new ArrayList<>();
            for (int sid : custom) {
                if (!BossAiManager.isBossExclusiveSkill(sid) && !isDeprecatedPlayerSkill(sid)) {
                    clean.add(sid);
                }
            }
            if (!clean.isEmpty()) return clean;
        }
        return canonicalSkillsForClass(classId);
    }

    public static List<Integer> canonicalSkillsForClass(int classId) {
        switch (classId) {
            case 1: return Arrays.asList(39, 35, 37, 7, 12, 16, 46, 47, 28);
            case 2: return Arrays.asList(39, 35, 37, 7, 12, 16, 46, 47, 29);
            case 3: return Arrays.asList(38, 34, 44, 18, 22, 43, 45, 16, 32);
            case 4: return Arrays.asList(1, 33, 3, 40, 9, 16, 41, 42, 30);
            case 5: return Arrays.asList(1, 33, 3, 40, 9, 16, 41, 42, 31);
            default: return Arrays.asList(39, 35, 37, 7, 12, 16, 46, 47, 28);
        }
    }

    public static int[] defaultShortcutsForClass(int classId) {
        switch (classId) {
            case 1: return new int[]{39, 35, 37, 46, 47, 7, 28};
            case 2: return new int[]{39, 35, 37, 46, 47, 7, 29};
            case 3: return new int[]{38, 34, 44, 43, 45, 22, 32};
            case 4: return new int[]{1, 33, 40, 41, 42, 3, 30};
            case 5: return new int[]{1, 33, 40, 41, 42, 3, 31};
            default: return new int[]{39, 35, 37, 46, 47, 7, 28};
        }
    }

    // Verified 1:1 from decrypted setup102 version_character sprite sheets across all 5 armor tiers (0..4) and 6 transformation stages (1..6)!
    private static final int[] GOKU_STAGE6        = {214, 215, 216, 217, 218}; // Mastered Ultra Instinct
    private static final int[] VEGETA_STAGE6      = {221, 220, 219, 222, 223}; // Ultra Ego (tier 0=shoulder-pad #221, tier 1=GT #220, tier 2=sleeveless #219)
    private static final int[] PICCOLO_STAGE1_SET = {160, 155, 150, 165, 170}; // Namek Awakening stages 1..5 per armor tier (62..66)
    private static final int[] PICCOLO_STAGE6     = {226, 225, 224, 227, 228}; // Orange/Yellow Potential Piccolo per armor tier
    private static final int[] GOHAN_STAGE6       = {229, 230, 231, 232, 233}; // Gohan Beast
    private static final int[] TRUNKS_STAGE6      = {234, 235, 236, 237, 238}; // Ultimate Silver Trunks

    public static int computeCharDataId(int classId, int armorTemplateId, int costumeTemplateId, int ssjLevel, boolean isMonkey) {
        if (isMonkey && DataMain.VALID_CHAR_ANIMS.contains(1)) {
            return 1; // Built-in TLR Monkey / Khỉ Đột (icons 8647..8705)
        }
        if (costumeTemplateId > 0) {
            int mapped = mapCostumeToCharData(costumeTemplateId);
            if (mapped > 0 && DataMain.VALID_CHAR_ANIMS.contains(mapped)) {
                return mapped;
            }
        }
        int tier = 0;
        DataMain.ItemTemplateDef armor = DataMain.ITEMS.get(armorTemplateId);
        if (armor != null && armor.type == 1) {
            if (armor.levelReq >= 50) tier = 4;
            else if (armor.levelReq >= 30) tier = 3;
            else if (armor.levelReq >= 20) tier = 2;
            else if (armor.levelReq >= 10) tier = 1;
            else tier = 0;
        }
        int stage = Math.max(0, Math.min(6, ssjLevel));
        int candidate;
        switch (classId) {
            case 1:
                candidate = (stage <= 5) ? (2 + tier * 6 + stage) : GOKU_STAGE6[tier];
                break;
            case 2:
                candidate = (stage <= 5) ? (32 + tier * 6 + stage) : VEGETA_STAGE6[tier];
                break;
            case 3:
                if (stage == 0) candidate = 62 + tier;
                else if (stage <= 5) candidate = PICCOLO_STAGE1_SET[tier] + (stage - 1);
                else candidate = PICCOLO_STAGE6[tier];
                break;
            case 4:
                candidate = (stage <= 5) ? (67 + tier * 6 + stage) : GOHAN_STAGE6[tier];
                break;
            case 5:
                candidate = (stage <= 5) ? (97 + tier * 6 + stage) : TRUNKS_STAGE6[tier];
                break;
            default:
                candidate = 2;
        }
        if (DataMain.VALID_CHAR_ANIMS.contains(candidate)) return candidate;
        DataMain.CharClassDef cls = DataMain.CLASSES.get(classId);
        return cls != null ? cls.baseModelId : 2;
    }

    public static int mapCostumeToCharData(int itemId) {
        switch (itemId) {
            case 152: return 127; // Cải trang Fide Cấp 1
            case 153: return 128; // Cải trang Fide Cấp 2
            case 154: return 129; // Cải trang Fide Cấp 3
            case 157: return 132; // Cải trang Krillin
            case 158: return 133; // Cải trang Tienshinhan
            case 159: return 136; // Cải trang Yamcha
            case 160: return 130; // Cải trang Raditz
            case 161: return 131; // Cải trang Nappa
            case 208: return 137; // Cải trang Jeice
            case 209: return 138; // Cải trang Burter
            case 210: return 140; // Cải trang Guldo
            case 211: return 139; // Cải trang Recoome
            case 212: return 141; // Cải trang Đội Trưởng Ginyu
            case 253: return 142; // Cải trang Bardock
            case 261: return 143; // Cải trang Yajirobe
            case 262: return 144; // Cải trang ChiChi
            case 263: return 145; // Cải trang Android 21
            case 264: return 146; // Cải trang Majin Android 21
            case 269: return 148; // Cải trang Đại Tướng Blue
            case 270: return 149; // Cải trang Đại Tá Violet
            case 277: return 175; // Cải trang Ginger
            case 280: return 176; // Cải trang Cooler
            case 281: return 177; // Cải trang Cooler Hoàn Thiện
            case 310: return 178; // Cải trang Broly Vampa
            case 311: return 179; // Cải trang SSJ Broly Vampa
            case 312: return 180; // Cải trang Super Broly Vampa
            case 329: return 187; // Cải trang Janemba Ác Thần
            case 375: return 191; // Cải trang Ninja Murasaki
            case 377: return 194; // Cải trang Đại Tá Silver
            case 380: return 195; // Cải trang Super Android 17
            case 381: return 196; // Cải trang Dodoria
            case 386: return 199; // Cải trang Kiwi
            case 387: return 198; // Cải trang Zarbon
            case 396: return 203; // Cải trang Thỏ Đại Ca
            case 397: return 202; // Cải trang Thỏ Bulma
            case 404: return 205; // Cải trang Goku SSJ4
            case 405: return 206; // Cải trang Gohan SSJ4
            case 406: return 207; // Cải trang Vegeta SSJ4
            case 407: return 208; // Cải trang Trunks SSJ4
            case 408: return 209; // Cải trang Red Piccolo
            case 409: return 210; // Cải trang Rồng Omega
            case 411: return 147; // Cải trang Devil Android 21
            case 413: return 212; // Cải trang Võ Sĩ Dracula
            case 426: return 213; // Cải trang Thần Kaio
            case 431: return 239; // Cải trang Quy Lão Santa
            case 465: return 134; // Cải trang Broly Type A
            case 466: return 135; // Cải trang Super Broly Huyền Thoại
            case 467: return 249; // Cải trang APK 19
            case 468: return 250; // Cải trang APK 20
            case 469: return 251; // Cải trang Pic
            case 470: return 252; // Cải trang Poc
            case 471: return 253; // Cải trang King Kong
            case 472: return 254; // Cải trang Xên Bọ Hung Cấp 1
            case 473: return 255; // Cải trang Xên Bọ Hung Cấp 2
            case 474: return 256; // Cải trang Xên Hoàn Thiện
            case 475: return 257; // Cải trang Xên Con
            case 476: return 258; // Cải trang Ma Bư Mập
            case 477: return 259; // Cải trang Super Bư
            case 478: return 260; // Cải trang Kid Bư
            case 479: return 261; // Cải trang Golden Fide
            case 480: return 262; // Cải trang Black Goku SSJ Rosé
            case 481: return 263; // Cải trang Thần Hủy Diệt Beerus
            case 482: return 264; // Cải trang Sát Thủ Hit
            case 483: return 265; // Cải trang Jiren
            case 484: return 266; // Cải trang Jiren Cuồng Nộ
            case 485: return 267; // Cải trang Jiren Hủy Diệt
            case 486: return 268; // Cải trang Jiren Zeno
            case 487: return 183; // Cải trang Tarble
            case 488: return 185; // Cải trang Cabba
            case 489: return 274; // Cải trang Bojack Hủy Diệt
            case 490: return 190; // Cải trang Garlic Jr.
            case 491: return 269; // Cải trang Tàu Pảy Pảy
            case 492: return 270; // Cải trang Cumber
            case 493: return 271; // Cải trang Super Cumber
            case 494: return 272; // Cải trang King Kong Gorilla
            case 495: return 273; // Cải trang Bojack
            case 496: return 275; // Cải trang Đại Ma Vương Piccolo
            case 497: return 276; // Cải trang Đại Ma Vương Piccolo Trẻ
            case 498: return 277; // Cải trang Ma Bư Gầy
            case 499: return 278; // Cải trang Dabura
            case 500: return 279; // Cải trang Thiên Sứ Whis
            case 501: return 280; // Cải trang Toppo
            case 502: return 281; // Cải trang Toppo Thần Hủy Diệt
            case 503: return 282; // Cải trang Zamasu Hợp Thể
            case 504: return 283; // Cải trang Zamasu Dị Dạng
            default: return -1;
        }
    }

    // GDD Chapter 2C: Exact Mob MaxHP curve for Lv.1 -> Lv.80 MAX
    public static long computeStandardMobHp(int mobTemplateId, int lv) {
        if (mobTemplateId == 20) return 10L;           // Người rơm: 10/10 HP
        if (mobTemplateId == 95) return 99_999_999L;   // Máy đo lực đấm
        int safeLv = Math.max(1, Math.min(80, lv));
        if (safeLv <= 15) return safeLv * 300L;                                              // Lv.1-15: 300 -> 4,500
        if (safeLv <= 30) return Math.round(5_500.0 + (safeLv - 16) * (14_500.0 / 14.0));    // Lv.16-30: 5,500 -> 20,000
        if (safeLv <= 50) return Math.round(23_000.0 + (safeLv - 31) * (52_000.0 / 19.0));   // Lv.31-50: 23,000 -> 75,000
        if (safeLv <= 65) return Math.round(85_000.0 + (safeLv - 51) * (115_000.0 / 14.0));  // Lv.51-65: 85,000 -> 200,000
        return Math.round(220_000.0 + (safeLv - 66) * (280_000.0 / 14.0));                   // Lv.66-80: 220,000 -> 500,000
    }

    public static synchronized void buildWorld() {
        MAP_WAYPOINTS.clear();
        MAP_NPCS.clear();
        MAP_MOBS.clear();
        WORLD_BOSSES.clear();

        // =========================================================
        // 1. WORLD TOPOLOGY & PORTALS — 100% CHUẨN 3 BẢN ĐỒ GỐC TINH LINH RỒNG
        // =========================================================
        // 1) HÀNH TINH TRÁI ĐẤT (Khớp 100% Bản đồ Trái Đất gốc TLR)
        linkChain(new int[]{6, 7, 8, 9, 10, 28});         // Núi Paozu -> Thung lũng Aru -> Làng Aru -> Thác nước Naoki -> Sông Naoki -> Đảo Kame
        linkMaps(8, 33);
        linkChain(new int[]{33, 29, 30, 31, 32});         // Làng Aru -> Thung lũng cát -> Sa mạc quỷ -> Thị trấn Manta -> Ốc đảo -> Làng cát
        linkMaps(9, 40);
        linkChain(new int[]{40, 41, 42, 43, 16, 19});     // Thác nước Naoki -> Núi đá -> Thung lũng đá -> Cao nguyên đá -> Đông Karin -> Thánh địa Karin -> Rừng Karin
        linkCustomPortal(16, 1480f, 396f, 17, 780f, 569f, true); // Thánh địa Karin -> Tháp Karin
        linkCustomPortal(17, 1780f, 569f, 18, 460f, 343f, true); // Tháp Karin -> Thần điện
        linkCustomPortal(8, 420f, 439f, 35, 360f, 258f, true);  // Làng Aru (bậc trái Safe Zone) -> Đại hội võ thuật (#35)

        // 1b) VÙNG TƯƠNG LAI (Tách riêng — vào qua Trunks Tương Lai #41 tại #8)
        linkChain(new int[]{20, 22, 21, 44, 45, 46, 47, 48, 34}); // TP.Phía Tây -> TP.Satan -> TP.Phía Đông -> Vách núi đen..Dòng sông chết -> Võ đài Xên Bọ Hung

        // 2) HÀNH TINH NAMẾC & CHIẾN TRƯỜNG FIDE (Khớp 100% Bản đồ Namếc gốc TLR)
        linkChain(new int[]{1, 2, 3, 4, 5});              // Núi Moori -> Thị trấn Neiru -> Làng Neiru -> Đảo Guru -> Nam Guru
        if (!FeatureFlags.ENABLE_HUB_MAPS) linkMaps(2, 23); // Khi bật Hub: #2 <-> #84 Hang Trú Ẩn Namek <-> #23
        linkChain(new int[]{23, 24, 25, 26, 27, 71});     // Thị trấn Neiru -> Cao nguyên Nazin -> Đỉnh núi mờ sương -> Dốc ba tầng -> Núi Maima -> Thung lũng Namek -> Chiến trường Namek

        // 3) HÀNH TINH XAYDA (Khớp 100% Bản đồ Xayda gốc TLR)
        linkChain(new int[]{11, 12, 13, 14, 15});         // Núi Savah -> Cao nguyên Savah -> Làng Kakarot -> Thảo nguyên Zita -> Đồng bằng Zita

        // 4) HÀNH TINH COLD / VÙNG TUYẾT Làng Jingle (5 maps Lv.61-70 — qua Tàu vũ trụ)
        linkChain(new int[]{54, 52, 53, 55, 56});

        // 5) KHU FARM ENDGAME DỰ TRỮ (Kanassa/Kugan & Vampa — ENABLE_ENDGAME_EXPANSION_REGIONS)
        linkChain(new int[]{49, 50, 51, 57, 58, 59});
        linkChain(new int[]{60, 61, 62, 63, 64, 65});

        // 6) PHÓ BẢN DOANH TRẠI ĐỘC NHÃN (7 phòng — vào qua Lính canh tháp #35 ở Rừng Karin #19)
        linkChain(new int[]{38, 39, 68, 67, 66, 69, 70});

        // 7) VÙNG MA GIỚI (#72..#75 — mở 24/7, vào qua Thần Vũ Trụ Shin #42 / Capsule)
        linkCustomPortal(72, 3620f, 330f, 73, 180f, 340f, true); // Cửa sắt Tàu Babidi (#72) <-> Tầng Hầm Ma Giới (#73)
        linkChain(new int[]{73, 74, 75});

        // =========================================================
        // 2. QUY HOẠCH NPC CHUẨN V2 TRÊN 75 BẢN ĐỒ
        // =========================================================
        // 1) 3 Map Nhà Khởi Đầu — DUY NHẤT có Rương đồ (#23) + Cây Đậu Thần + Trưởng lão
        addNpcOnSurface(6, 20, 785f, 732.1f);    // Cây Đậu Thần (Trái Đất)
        addNpcOnSurface(6, 2, 1190f, 732.1f);    // Ông Gohan
        addNpcOnSurface(6, 23, 1485f, 732.1f);   // Rương đồ

        addNpcOnSurface(11, 22, 580f, 658.1f);   // Cây Đậu Thần (Xayda)
        addNpcOnSurface(11, 3, 1140f, 658.1f);   // Ông Paragus
        addNpcOnSurface(11, 23, 1390f, 658.1f);  // Rương đồ

        addNpcOnSurface(1, 21, 360f, 508.1f);    // Cây Đậu Thần (Namếc)
        addNpcOnSurface(1, 1, 760f, 508.1f);     // Ông Moori
        addNpcOnSurface(1, 23, 1050f, 508.1f);   // Rương đồ

        // 2) 3 Làng Trung Tâm — gom cụm đầu map bên trái Safe Zone >= 500px (Kỹ sư Trạm tàu chuyển vào #76/#77/#78)
        addNpcOnGround(8, 4, 580f);              // Bulma (Shop Trái Đất — đầu Làng Aru)
        addNpcOnGround(8, 41, 740f);             // Trunks Tương Lai (Vận chuyển & NV Tương Lai)
        addNpcOnGround(8, 10, 900f);             // Bà Hạt Mít (Cửa hàng Bùa & Đập đồ — cách quái 1420f = 520px >= 500px)

        addNpcOnGround(3, 5, 420f);              // Dende (Shop Namếc — đầu Làng Neiru)
        addNpcOnGround(3, 10, 640f);             // Bà Hạt Mít (Cửa hàng Bùa & Đập đồ — cách quái 1160f = 520px >= 500px)

        addNpcOnGround(13, 6, 340f);             // Appule (Shop Xayda — đầu Làng Kakarot)
        addNpcOnGround(13, 9, 520f);             // Vua Vegeta (Đi Vampa #60)
        addNpcOnGround(13, 31, 700f);            // Bardock (Đi Kanassa #49)
        addNpcOnGround(13, 10, 880f);            // Bà Hạt Mít (Cửa hàng Bùa & Đập đồ — cách quái 1400f = 520px >= 500px)

        // 3) Hai Trung Tâm Nâng Cấp Trang Bị & Mở Giới Hạn Level
        // #28 Đảo Kame (Hub Biển An Toàn 0 quái): Bà Hạt Mít (#10) + Quy lão Kame (#7) + Turtle (#30) + Mr. Satan (#25)
        addNpcOnSurface(28, 10, 1080f, 360f);    // Bà Hạt Mít (Cường hóa +1..+10, Khảm/Tháo Đá, Ghép Đá)
        addNpcOnSurface(28, 7, 1400f, 360f);     // Quy lão Kame
        addNpcOnSurface(28, 25, 1760f, 360f);    // Mr. Satan (Shop Cải trang / Phụ kiện / Giáp LT)

        // #4 Đảo Guru: Quốc Vương Namek (#8: Mở giới hạn Level 50-60-70-80 + Linh Hồn Hóa + Ép Linh Hồn Rồng; Safe Zone khoét >=500px quanh cửa nhà Guru)
        addNpcOnSurface(4, 8, 2320f, 505f);      // Quốc Vương Namek (Trước cửa nhà Trưởng lão Guru)

        // 4) Chuỗi Karin, Thần Điện & Phó Bản Doanh Trại Độc Nhãn
        addNpcOnSurface(16, 15, 1040f, 396f);    // Upa
        addNpcOnSurface(16, 14, 1260f, 396f);    // Bora
        addNpcOnSurface(17, 16, 1280f, 569f);    // Thần mèo Karin (Đã bỏ chức năng Bùa)
        addNpcOnSurface(18, 17, 820f, 343f);     // Mr.Popo
        addNpcOnSurface(18, 18, 1140f, 343f);    // Thượng đế
        addNpcOnSurface(18, 42, 1460f, 343f);    // Thần Vũ Trụ (Shin)
        addNpcOnSurface(18, 43, 1780f, 343f);    // Thiên Sứ Whis
        addNpcOnGround(19,  35, 460f);           // Lính canh tháp (Đầu Rừng Karin — Safe Zone >=500px, mở Phó bản Doanh Trại #38..#70)
        addNpcOnSurface(38, 35, 7600f, 268f);    // Lính canh tháp (Trong #38 Trại độc nhãn)
        addNpcOnGround(70,  35, 260f);           // Lính canh tháp (Thoát phó bản tại #70 Hầm quái vật)

        // 5) ĐHVT & Trạm Quay Về Ngoài Hành Tinh (Khi bật Hub: Suno/Tàu Cold -> #82, Cheelai/Lemo Vampa -> #83, Cheelai Kanassa -> #85)
        addNpcOnSurface(35, 27, 960f, 258f);     // Ghi danh (Đại hội võ thuật)
        addNpcOnSurface(35, 26, 1270f, 258f);    // Trọng tài (Đại hội võ thuật)
        if (!FeatureFlags.ENABLE_HUB_MAPS) {
            addNpcOnGround(54,  13, 360f);       // Tàu vũ trụ (Đầu Làng Jingle -> Về 3 Trạm Tàu)
            addNpcOnGround(54,  36, 580f);       // Suno (Đầu Làng Jingle)
            addNpcOnGround(49,  34, 480f);       // Cheelai (Tàu Kanassa -> Về Làng Kakarot #13)
            addNpcOnGround(60,  34, 430f);       // Cheelai (Tàu Đồi hoang Vampa -> Về Làng Kakarot #13)
            addNpcOnSurface(63, 33, 430f, 741f); // Lemo (Tàu Núi Vampa -> Về Làng Kakarot #13)
            addNpcOnSurface(63, 34, 990f, 741f); // Cheelai (Núi Vampa)
        }

        // 6) Đăng ký 6 Map Hub An Toàn (#76..#81: 3 Trạm Tàu, Siêu Thị, Căn Cứ Tương Lai, Doanh Trại Ma Giới)
        HubWorldManager.registerHubsPortalsAndNpcs();

        // =========================================================
        // 3. 81-MAP RELAY MONSTER TABLE (WEST -> EAST + SKY FLYING + SAFE ZONE >=500px)
        // =========================================================
        // 0. Home Maps: 5x Người rơm (#20, Lv.1, 10 HP) in eastern valley
        addStrawMen(6, new float[]{1920f, 2320f, 2920f, 3820f, 4420f});
        addStrawMen(11, new float[]{1850f, 2280f, 2750f, 3850f, 4400f});
        addStrawMen(1, new float[]{1580f, 2150f, 2650f, 3250f, 3950f});

        // Punching Machines (#95) in Satan City (#22); West City's 2 machines moved to #80 Căn Cứ Tương Lai
        addFixedMobs(22, 95, 1, new float[]{1650f, 3380f});

        // 1. Starter & Village Relay (Symmetric across Earth, Namek, Xayda — Safe Zone >= 500px from left NPC cluster)
        placeRelayMapMobs(7,  1, 3,   17, 5,   0, 0,   240f, 4900f, true);   // Thung lũng Aru: Giran Lv3 -> Hổ răng kiếm Lv5
        placeRelayMapMobs(8,  17, 7,  15, 10,  18, 12, 1420f, 4920f, false); // Làng Aru: cách Bulma/Trunks >=540px
        placeRelayMapMobs(2,  5, 3,   19, 5,   0, 0,   240f, 4900f, true);   // Thị trấn Neiru: Frogu Lv3 -> Cá sấu Namek Lv5
        placeRelayMapMobs(3,  19, 7,  58, 10,  21, 12, 1160f, 4920f, false); // Làng Neiru: cách Bà Hạt Mít (640f) 520px >= 500px
        placeRelayMapMobs(12, 14, 3,  25, 5,   0, 0,   240f, 4900f, true);   // Cao nguyên Savah: Khỉ Saiyan Lv3 -> Bọ cạp đất Lv5
        placeRelayMapMobs(13, 25, 7,  26, 10,  24, 12, 1400f, 4920f, false); // Làng Kakarot: cách Appule/Vegeta/Bardock >=540px

        // 2. Rivers, Islands & Zita Plains (Lv.10 -> Lv.15) — #28 Đảo Kame là Hub Biển An Toàn (0 quái); Ốc mượn hồn (#91) dời sang bờ Đông #10 Sông Naoki
        placeRelayMapMobs(9,  15, 10, 16, 11,  3, 12,  240f, 4900f, true);   // Thác nước Naoki: Heo Tím Lv10 -> Trâu xanh Lv11 + Thằn lằn bay Lv12
        placeRelayMapMobs(10, 11, 11, 23, 12,  90, 13, 240f, 3400f, true);   // Sông Naoki: Gấu tướng cướp Lv11 -> Rùa cá sấu Lv12 + Hải âu trắng Lv13
        appendExtraGroundMobs(10, 91, 14, new float[]{3600f, 3920f, 4240f, 4560f, 4800f}); // + Ốc mượn hồn Lv14 bờ Đông sát Đảo Kame (NV 8)

        // Nhánh Thành phố Trái Đất (#80 -> #20 TP Phía Tây -> #22 TP Satan -> #21 TP Phía Đông): Lv.31 -> Lv.42
        placeRelayMapMobs(20, 129, 31, 130, 34, 0, 0, 600f,  4860f, false);  // Thành phố phía tây: Renkon Lv31 -> Bokka Lv34
        placeRelayMapMobs(22, 130, 35, 131, 38, 0, 0, 260f,  4820f, false);  // Thành phố Satan: Bokka Lv35 -> Kabocha Lv38
        placeRelayMapMobs(21, 131, 39, 132, 42, 0, 0, 300f,  4820f, false);  // Thành phố phía đông: Kabocha Lv39 -> Chibana Lv42

        placeRelayMapMobs(4,  58, 10, 59, 11,  45, 12, 240f, 4900f, true);   // Đảo Guru: Heo rừng Namek Lv10 -> Kỳ nhông xanh Lv11 + Rồng xanh Lv12
        placeRelayMapMobs(5,  59, 12, 60, 14,  45, 15, 240f, 4900f, true);   // Nam Guru: Kỳ nhông xanh Lv12 -> Ếch độc Namek Lv14 + Rồng xanh Lv15

        placeRelayMapMobs(14, 26, 10, 40, 11,  51, 12, 240f, 4900f, true);   // Thảo nguyên Zita: Linh cẩu Lv10 -> Zikku Lv11 + Zerak Lv12
        placeRelayMapMobs(15, 40, 12, 41, 13,  51, 15, 240f, 3500f, true);   // Đồng bằng Zita: Zikku Lv12 -> Moah Lv13 + Zerak Lv15
        appendExtraGroundMobs(15, 42, 14, new float[]{3680f, 4020f});        // + Tomo Lv14
        appendExtraGroundMobs(15, 4,  15, new float[]{4320f, 4600f, 4840f}); // + Khỉ giáp vàng Lv15 (đón từ Karin về Xayda)

        // 3. Nhánh Núi đá & Karin (#9 -> #40 -> #41 -> #42 -> #43 -> #16 -> #19): Lv.12 -> Lv.16 (bỏ #10 Chuỳ gai, thêm #172 Bulon, #173 Khủng long mẹ, #174 Thằn lằn mẹ [BAY])!
        placeRelayMapMobs(40, 9,   12, 8,   13, 0,   0,  240f, 4900f, true);   // Núi đá: Thỏ ốm Lv12 -> Thỏ mập Lv13
        placeRelayMapMobs(41, 8,   13, 172, 14, 174, 14, 240f, 4900f, true);   // Thung lũng đá: Thỏ mập Lv13 -> Bulon Lv14 + Thằn lằn mẹ Lv14
        placeRelayMapMobs(42, 172, 14, 173, 15, 174, 15, 240f, 4900f, true);   // Cao nguyên đá: Bulon Lv14 -> Khủng long mẹ Lv15 + Thằn lằn mẹ Lv15
        placeRelayMapMobs(43, 173, 15, 2,   15, 6,   16, 240f, 4900f, true);   // Đông Karin: Khủng long mẹ Lv15 -> Cymbal Lv15 + Tambourine Lv16
        placeRelayMapMobs(16, 2,   15, 12,  16, 0,   0,  1850f, 3980f, true);  // Thánh địa Karin: Cymbal Lv15 -> Piano Lv16
        placeRelayMapMobs(19, 12,  16, 13,  16, 6,   16, 1000f, 4900f, true);  // Rừng Karin: Piano Lv16 -> Drum Lv16 + Tambourine Lv16 (cách Lính canh tháp >=540px)

        // 4. Nhánh Sa mạc Manta (#8 -> #33 -> #29 -> #30 -> #31 -> #32): Lv.36 -> Lv.51 (bỏ #66/#62/#63/#64, thêm #170 Quỷ đất & #171 Quỷ đất mẹ)!
        placeRelayMapMobs(33, 65,  36, 170, 38, 22, 38, 260f, 6320f, true);   // Thung lũng cát: Bọ cạp sa mạc Lv36 -> Quỷ đất Lv38 + Rồng cát Lv38
        placeRelayMapMobs(29, 170, 39, 171, 41, 22, 41, 260f, 6320f, true);   // Sa mạc quỷ: Quỷ đất Lv39 -> Quỷ đất mẹ Lv41 + Rồng cát Lv41
        placeRelayMapMobs(30, 171, 42, 27,  44, 0,  0,  260f, 6320f, true);   // Thị trấn Manta: Quỷ đất mẹ Lv42 -> Lưu manh Lv44
        placeRelayMapMobs(31, 27,  45, 28,  48, 22, 48, 260f, 6320f, true);   // Ốc đảo: Lưu manh Lv45 -> Kẻ cướp Lv48 + Rồng cát Lv48
        placeRelayMapMobs(32, 28,  49, 29,  51, 0,  0,  260f, 6320f, true);   // Làng cát: Kẻ cướp Lv49 -> Du côn Lv51
        appendExtraGroundMobs(32, 30, 51, new float[]{5300f, 5820f});         // + Đầu gấu Lv51

        // 4b. Nhánh Vực U Linh / Tương Lai Đổ Nát (#44 -> #45 -> #46 -> #47 -> #48): Lv.48 -> Lv.60 (bỏ #67..#70 One Piece/Sói & #146 Usher, tận dụng #82..#84/#118/#119/#71/#72 + thêm #175 Kinkarn & #176 Quỷ chim [BAY])!
        placeRelayMapMobs(44, 82,  48, 83,  50, 71,  51, 260f, 6320f, true); // Vách núi đen: Beeta Lv48 -> Yuno Lv50 + Thằn lằn tím Lv51
        placeRelayMapMobs(45, 83,  51, 84,  53, 71,  54, 260f, 6320f, true); // Thung lũng sương mù: Yuno Lv51 -> Muno Lv53 + Thằn lằn tím Lv54
        placeRelayMapMobs(46, 84,  54, 118, 56, 72,  56, 260f, 6320f, true); // Bờ vực sương mù: Muno Lv54 -> Bọ MA Lv56 + Dơi hút máu Lv56
        placeRelayMapMobs(47, 118, 56, 119, 58, 72,  58, 260f, 6320f, true); // Vực u linh: Bọ MA Lv56 -> BA Lv58 + Dơi hút máu Lv58
        placeRelayMapMobs(48, 119, 58, 175, 60, 176, 60, 260f, 6320f, true); // Dòng sông chết: BA Lv58 -> Kinkarn Lv60 + Quỷ chim Lv60

        // 5. Phó bản Doanh Trại Độc Nhãn (#38 -> #39 -> #68 -> #67 -> #66 -> #69 -> #70): Lv.50 -> Lv.60 (bỏ #88 Sói đỏ & vá trùng #73 bằng #169 Robot bảo vệ)!
        placeRelayMapMobs(38, 75,  50, 76,  51, 77, 52, 1750f, 7050f, true);  // Trại độc nhãn: cách Lính canh #35 (7600) >=550px
        placeRelayMapMobs(39, 76,  52, 89,  53, 85, 54, 280f,  7900f, true);  // Tháp canh: Lính độc nhãn Lv52 -> Lính cảnh vệ Lv53 + Máy giám sát Lv54
        placeRelayMapMobs(68, 128, 54, 76,  55, 73, 55, 260f,  2650f, false); // Tầng 1: Lính canh tháp + Lính độc nhãn + Robot thép [BAY] (+ Boss Đại tá Silver!)
        placeRelayMapMobs(67, 81,  56, 169, 57, 73, 57, 260f,  2650f, false); // Tầng 2: Robot titan + Robot bảo vệ + Robot thép [BAY] (+ Boss Đại tướng Blue!)
        placeRelayMapMobs(66, 128, 57, 89,  58, 0,  0,  260f,  2650f, false); // Tầng 3: Lính canh tháp + Lính cảnh vệ (+ Boss Ninja Murasaki!)
        placeRelayMapMobs(69, 81,  58, 128, 59, 0,  0,  260f,  2650f, false); // Tầng 4: Robot titan + Lính canh tháp (+ Boss Đại tá Violet!)
        placeRelayMapMobs(70, 169, 59, 81,  60, 0,  0,  800f,  1550f, false); // Hầm quái vật: Robot bảo vệ + Robot titan (cách Lính canh #35 (260) >=540px)

        // 5b. Hành tinh Cold (#54 -> #52 -> #53 -> #55 -> #56): Lv.61 -> Lv.70 (100% Đội Quân Hoàng Gia Cold đủ 8 quái #156..#163 — bỏ sạch động vật & người tuyết)!
        placeRelayMapMobs(54, 156, 61, 163, 62, 0,   0,  1150f, 6320f, false); // Làng Jingle: Lính trinh sát Cold Lv61 -> Lính bắn tỉa Cold Lv62 (cách Tàu/Suno >=570px)
        placeRelayMapMobs(52, 163, 63, 157, 64, 161, 64, 260f,  6320f, true);  // Núi băng: Lính bắn tỉa Cold Lv63 -> Cận vệ Đao băng Lv64 + Robot trinh sát Cold Lv64
        placeRelayMapMobs(53, 157, 65, 158, 66, 161, 66, 260f,  6320f, true);  // Rừng băng: Cận vệ Đao băng Lv65 -> Tai tím Lv66 + Robot trinh sát Cold Lv66
        placeRelayMapMobs(55, 158, 67, 159, 68, 162, 68, 260f,  6320f, true);  // Cánh đồng tuyết: Tai tím Lv67 -> Abo Lv68 + Da xanh Lv68
        placeRelayMapMobs(56, 159, 69, 160, 70, 162, 70, 260f,  6320f, true);  // Dòng sông băng: Abo Lv69 -> Kado Lv70 + Da xanh Lv70 (bảo vệ Boss Cooler!)

        // 6. Chiến trường Fide (#2 -> #23 -> #24 -> #25 -> #26 -> #27 -> #71): Lv.16 -> Lv.30 (thay #82/#83/#84 bằng 5 quái Fide mới #164..#168)!
        placeRelayMapMobs(23, 46,  16, 47,  18, 0,   0,  260f, 6320f, true);  // Cao nguyên Nazin: Soldier Lv16 -> Blueberry Lv18
        placeRelayMapMobs(24, 47,  19, 48,  21, 167, 21, 260f, 6320f, true);  // Đỉnh núi mờ sương: Blueberry Lv19 -> Raspberry Lv21 + Quỷ đầu to Lv21
        placeRelayMapMobs(25, 48,  22, 49,  24, 167, 24, 260f, 6320f, true);  // Dốc ba tầng: Raspberry Lv22 -> Nabana Lv24 + Quỷ đầu to Lv24
        placeRelayMapMobs(26, 49,  25, 164, 27, 167, 27, 260f, 6320f, true);  // Núi Maima: Nabana Lv25 -> Lính đầu trọc Lv27 + Quỷ đầu to Lv27
        placeRelayMapMobs(27, 164, 27, 165, 29, 168, 29, 260f, 6320f, true);  // Thung lũng Namek: Lính đầu trọc Lv27 -> Lính tai dài Lv29 + Dơi da xanh Lv29
        appendExtraGroundMobs(27, 166, 29, new float[]{4750f, 5400f, 6050f}); // + Lính vũ trụ Lv29 cuối bãi gối vào Chiến trường Namek
        placeRelayMapMobs(71, 111, 29, 113, 30, 168, 30, 320f, 8880f, true);  // Chiến trường Namek: Salza Lv29 -> Dore Lv30 + Dơi da xanh Lv30
        appendExtraGroundMobs(71, 166, 29, new float[]{720f, 1380f});         // + Lính vũ trụ Lv29 gối từ Thung lũng Namek
        appendExtraGroundMobs(71, 112, 29, new float[]{2100f, 2900f});        // + Neiz Lv29
        appendExtraGroundMobs(71, 114, 30, new float[]{6400f, 7900f});        // + Glacius Lv30

        // 7. Endgame Kanassa (#49..#51: Lv.66-72) & Endgame Vampa (#60..#65: Lv.73-80 MAX)!
        placeRelayMapMobs(49, 50, 66, 55, 68,  51, 68, 1050f, 6320f, true);   // Thung lũng Kanassa: cách Cheelai >=570px
        placeRelayMapMobs(50, 55, 68, 50, 70,  52, 70, 320f, 6320f, true);   // Vách núi Kanassa: Lemony Lv68 -> Nuzar Lv70 + Strawberry Lv70
        placeRelayMapMobs(51, 50, 70, 55, 72,  53, 72, 260f, 6320f, true);   // TP.Kanassa: Nuzar Lv70 -> Lemony Lv72 + Yebal Lv72
        placeRelayMapMobs(57, 96, 68, 97, 70,  54, 70, 420f, 6160f, true);   // Sông Kugan (dự phòng)
        placeRelayMapMobs(58, 97, 70, 129, 72, 0, 0,   420f, 6320f, true);   // Thung lũng Kugan (dự phòng)
        placeRelayMapMobs(59, 129, 71, 130, 72, 0, 0,  260f, 6320f, true);   // Đồng cỏ lau (dự phòng)
        placeRelayMapMobs(60, 130, 73, 131, 74, 0, 0,  1000f, 6320f, true);  // Đồi hoang: cách Cheelai >=570px
        placeRelayMapMobs(61, 131, 74, 132, 75, 0, 0,  260f, 6320f, true);   // Sông Acid: Kabocha Lv74 -> Chibana Lv75
        placeRelayMapMobs(62, 132, 75, 97, 76,  0, 0,  260f, 6320f, true);   // Vực cấm: Chibana Lv75 -> Davol Lv76
        placeRelayMapMobs(63, 118, 76, 119, 78, 0, 0,  1720f, 6320f, true);  // Núi Vampa (east of ship): Bọ MA Lv76 -> BA Lv78
        placeRelayMapMobs(64, 118, 78, 119, 79, 0, 0,  260f, 6320f, true);   // Cao nguyên Vampa: Bọ MA Lv78 -> BA Lv79
        placeRelayMapMobs(65, 119, 79, 120, 80, 0, 0,  260f, 6320f, true);   // Đồi cánh cứng: BA Lv79 -> Cua hoàng đế Lv80 MAX!

        // 8. Vùng Ma Giới (#72 -> #73 -> #74 -> #75): Lv.71 -> Lv.80 MAX (8 bộ quái Ma Giới chuẩn nguyên tác)!
        placeRelayMapMobs(72, 148, 71, 149, 72, 154, 72, 260f, 4860f, true);  // Cửa Tàu Babidi (5120x1600): Võ sĩ Ấn M Lv71 -> Chó sói Địa ngục Lv72 + Ác quỷ có cánh Lv72
        placeRelayMapMobs(73, 149, 73, 150, 75, 154, 75, 260f, 4860f, true);  // Tầng Hầm Ma Giới (5120x1280): Chó sói Địa ngục Lv73 -> Chiến binh Ma giới Lv75 + Ác quỷ có cánh Lv75
        placeRelayMapMobs(74, 150, 76, 151, 78, 155, 78, 260f, 4860f, true);  // Phòng Kén Ma Bư (5120x1600): Chiến binh Ma giới Lv76 -> Ác quỷ cầm đao Lv78 + Long quỷ Hắc ám Lv78
        appendExtraGroundMobs(74, 152, 78, new float[]{2120f, 3000f});        // + Quỷ khổng lồ Ma giới Lv78 hộ vệ 2 bên Kén Ma Bư
        placeRelayMapMobs(75, 151, 79, 153, 80, 155, 80, 260f, 6320f, true);  // Thánh Địa Kaio (6580x1800): Ác quỷ cầm đao Lv79 -> Tướng quỷ Babidi Lv80 + Long quỷ Hắc ám Lv80 MAX!
        appendExtraGroundMobs(75, 152, 79, new float[]{2850f, 3450f, 4050f}); // + Quỷ khổng lồ Ma giới Lv79 gối từ Phòng Kén

        // =========================================================
        // 4. APPLY WEB STUDIO CUSTOM MAP VISUAL EDITOR OVERRIDES
        // =========================================================
        for (Map.Entry<Integer, List<MobSpawnSpec>> e : DataMain.studioMapMobs.entrySet()) {
            MAP_MOBS.put(e.getKey(), new ArrayList<>(e.getValue()));
        }
        for (Map.Entry<Integer, List<NpcSpawnSpec>> e : DataMain.studioMapNpcs.entrySet()) {
            MAP_NPCS.put(e.getKey(), new ArrayList<>(e.getValue()));
        }
        BlackStarMapNpcHelper.registerVirtualMapsAndSpawns();
        HubWorldManager.enforceNpcSafeZones();

        // =========================================================
        // 5. AUTHENTIC NRO × TLR GDD MULTI-PHASE BOSSES, SQUADS & RANDOM MULTI-MAP SPAWNS
        // =========================================================
        WORLD_BOSSES.clear();
        int bid = 1;
        int[] fide5Maps = new int[]{23, 24, 25, 26, 27};

        // Giai đoạn 1: Trái Đất / Namếc / Xayda tự do
        WORLD_BOSSES.add(new WorldBossSpec(bid++, 38,  0,   "Nappa",                  15, 3850f, 25,  2_800L,   480_000L,       20, new int[]{161, 204, 102, 239}).withAppearance(131, 0, 113100, 0));
        WORLD_BOSSES.add(new WorldBossSpec(bid++, 56,  0,   "Đại Ma Vương Piccolo",   43, 3850f, 33,  9_500L,   2_800_000L,     20, new int[]{496, 207, 184, 185, 204})
            .withAppearance(275, 276, 127500, 127600)
            .addPhase("Đại Ma Vương Piccolo Trẻ", 276, 127600, 56, 14_000L, 4_500_000L, new int[]{497, 207, 184, 205, 105}));

        // Giai đoạn 2: Chiến trường Fide (#23..#27 Random 5 Maps + #71 Fide 3 Phase!)
        WORLD_BOSSES.add(new WorldBossSpec(bid++, 140, 0,   "Kuku",                   23, 3600f, 18,  2_500L,   1_200_000L,     10, new int[]{386, 392, 393, 146})
            .withAppearance(199, 0, 119900, 0)
            .withRandomMaps(fide5Maps, 3600f));
        WORLD_BOSSES.add(new WorldBossSpec(bid++, 142, 0,   "Mập Đầu Đinh",           24, 3800f, 22,  4_200L,   2_400_000L,     10, new int[]{381, 391, 392, 118})
            .withAppearance(196, 0, 119600, 0)
            .withRandomMaps(fide5Maps, 3800f));
        WORLD_BOSSES.add(new WorldBossSpec(bid++, 141, 0,   "Rambo",                  25, 4100f, 25,  6_000L,   4_200_000L,     10, new int[]{387, 390, 391, 204})
            .withAppearance(198, 0, 119800, 0)
            .withRandomMaps(fide5Maps, 4100f));

        // Tiểu đội Sát Thủ Ginyu (5 người xuất chiến lần lượt, random trong 5 map #23..#27!)
        WORLD_BOSSES.add(new WorldBossSpec(bid++, 43,  0,   "Số 4 (Guldo)",           26, 3220f, 27,  7_200L,   6_000_000L,     15, new int[]{210, 388, 204}).withSquad("GINYU", 0).withAppearance(140, 0, 114000, 0).withRandomMaps(fide5Maps, 3220f));
        WORLD_BOSSES.add(new WorldBossSpec(bid++, 44,  0,   "Số 3 (Recoome)",         26, 3380f, 28,  8_500L,   8_000_000L,     15, new int[]{211, 389, 204}).withSquad("GINYU", 1).withAppearance(139, 0, 113900, 0).withRandomMaps(fide5Maps, 3380f));
        WORLD_BOSSES.add(new WorldBossSpec(bid++, 37,  0,   "Số 2 (Burter)",          26, 3540f, 28,  9_800L,   10_000_000L,    15, new int[]{209, 389, 204}).withSquad("GINYU", 2).withAppearance(138, 0, 113800, 0).withRandomMaps(fide5Maps, 3540f));
        WORLD_BOSSES.add(new WorldBossSpec(bid++, 36,  0,   "Số 1 (Jeice)",           26, 3700f, 29,  11_200L,  12_500_000L,    15, new int[]{208, 389, 205}).withSquad("GINYU", 3).withAppearance(137, 0, 113700, 0).withRandomMaps(fide5Maps, 3700f));
        WORLD_BOSSES.add(new WorldBossSpec(bid++, 35,  0,   "Đội Trưởng Ginyu",       26, 3860f, 30,  13_500L,  16_000_000L,    15, new int[]{212, 388, 389, 205}).withSquad("GINYU", 4).withAppearance(141, 0, 114100, 0).withRandomMaps(fide5Maps, 3860f));

        // Fide 3 Phase tại #71 Chiến trường Namek (Lv.30, charDataId 127 -> 128 -> 129, chốt chương 30p)
        WORLD_BOSSES.add(new WorldBossSpec(bid++, 109, 110, "Fide Cấp 1",             71, 3600f, 30,  16_000L,  22_000_000L,    30, new int[]{152, 204, 102})
            .withAppearance(127, 128, 112700, 112800)
            .addPhase("Fide Cấp 2", 128, 112800, 109, 20_000L, 32_000_000L, new int[]{153, 205, 102})
            .addPhase("Fide Cấp 3", 129, 112900, 110, 25_000L, 48_000_000L, new int[]{154, 205, 207}));

        // Giai đoạn 3: Tương Lai (#20 APK 19/20 -> #21 Pic/Poc/KK -> #47 Xên 3 Phase -> #34 Võ đài Xên Bọ Hung!)
        WORLD_BOSSES.add(new WorldBossSpec(bid++, 93,  0,   "APK 19",                 20, 3550f, 35,  18_000L,  35_000_000L,    15, new int[]{467, 204, 102, 245}).withSquad("APK_19_20", 0).withAppearance(249, 0, 124900, 0).withAbsorbBeam(100));
        WORLD_BOSSES.add(new WorldBossSpec(bid++, 94,  0,   "APK 20",                 20, 3730f, 37,  22_000L,  48_000_000L,    15, new int[]{468, 207, 205, 102}).withSquad("APK_19_20", 1).withAppearance(250, 0, 125000, 0).withAbsorbBeam(100));

        WORLD_BOSSES.add(new WorldBossSpec(bid++, 140, 0,   "Pic",                    21, 3380f, 40,  25_000L,  60_000_000L,    30, new int[]{469, 204, 102}).withSquad("PIC_POC_KK", 0).withAppearance(251, 0, 125100, 0));
        WORLD_BOSSES.add(new WorldBossSpec(bid++, 141, 0,   "Poc",                    21, 3550f, 41,  28_000L,  75_000_000L,    30, new int[]{470, 205, 102}).withSquad("PIC_POC_KK", 1).withAppearance(252, 0, 125200, 0));
        WORLD_BOSSES.add(new WorldBossSpec(bid++, 103, 0,   "King Kong",              21, 3720f, 42,  32_000L,  95_000_000L,    30, new int[]{471, 205, 207, 102}).withSquad("PIC_POC_KK", 2).withAppearance(253, 0, 125300, 0));

        // Xên Bọ Hung 3 Phase tại #47 Vực u linh (Lv.58, charDataId 254 -> 255 -> 256)
        WORLD_BOSSES.add(new WorldBossSpec(bid++, 107, 108, "Xên Bọ Hung Cấp 1",      47, 3400f, 56,  38_000L,  120_000_000L,   15, new int[]{472, 204, 102})
            .withAppearance(254, 255, 125400, 125500)
            .addPhase("Xên Bọ Hung Cấp 2", 255, 125500, 107, 44_000L,  160_000_000L, new int[]{473, 205, 102})
            .addPhase("Xên Hoàn Thiện", 256, 125600, 108, 52_000L, 220_000_000L, new int[]{474, 205, 207, 102}));

        // Siêu Xên Hoàn Thiện + 7 Xên Con tại #34 Võ đài Xên Bọ Hung (Lv.60, 50% HP -> gọi 7 Xên Con charDataId 257!)
        WORLD_BOSSES.add(new WorldBossSpec(bid++, 108, 0,   "Xên Hoàn Thiện",         34, 1270f, 60,  58_000L,  280_000_000L,   30, new int[]{474, 205, 207, 102})
            .withAppearance(256, 0, 125600, 0)
            .withCellJr50Pct(true));

        // Giai đoạn 4: Vùng Tuyết / Hành tinh Cold — Cooler 2 Phase (#56, 30p) & Android 21 (#53, 30p)!
        WORLD_BOSSES.add(new WorldBossSpec(bid++, 109, 110, "Cooler",                 56, 3600f, 65,  68_000L,  360_000_000L,   30, new int[]{280, 182, 102})
            .withAppearance(176, 177, 117600, 117700)
            .addPhase("Cooler Hoàn Thiện", 177, 117700, 110, 82_000L, 500_000_000L, new int[]{281, 183, 338}));
        WORLD_BOSSES.add(new WorldBossSpec(bid++, 93,  94,  "Android 21",             53, 3450f, 68,  78_000L,  320_000_000L,   30, new int[]{263, 176, 239, 106})
            .withAppearance(145, 146, 114500, 114600)
            .addPhase("Majin Android 21", 146, 114600, 94, 95_000L, 480_000_000L, new int[]{264, 411, 205, 108, 109}));

        // Giai đoạn 4b: Broly, Broly Vampa & Bojack (Mở săn tự do Lv.1-80 khi 3 vùng Endgame đang khóa!)
        WORLD_BOSSES.add(new WorldBossSpec(bid++, 33,  32,  "Broly Type A",           9,  2500f, 50,  55_000L,  15_000_000L,    15, new int[]{465, 205, 245})
            .withAppearance(134, 135, 113400, 113500)
            .withRandomMaps(new int[]{9, 4, 14, 29, 31, 44}, 2500f)
            .withImmuneBeam(true)
            .withMaxDmgPctHp(10.0)
            .withBerserk(30, 25)
            .addPhase("Super Broly Huyền Thoại", 135, 113500, 32, 95_000L, 420_000_000L, new int[]{466, 205, 245}));
        int brolyVampaMap = FeatureFlags.ENABLE_ENDGAME_EXPANSION_REGIONS ? 63 : 55;
        float brolyVampaX = FeatureFlags.ENABLE_ENDGAME_EXPANSION_REGIONS ? 4150f : 3200f;
        WORLD_BOSSES.add(new WorldBossSpec(bid++, 115, 117, "Broly Vampa",            brolyVampaMap, brolyVampaX, 78, 105_000L, 600_000_000L, 30, new int[]{310, 205})
            .withAppearance(178, 179, 117800, 117900)
            .addPhase("SSJ Broly Vampa", 179, 117900, 117, 130_000L, 900_000_000L, new int[]{311, 205})
            .addPhase("Super Broly Vampa", 180, 118000, 117, 155_000L, 1_250_000_000L, new int[]{337, 312}));
        WORLD_BOSSES.add(new WorldBossSpec(bid++, 103, 0,   "Bojack",                 30, 3200f, 55,  72_000L,  320_000_000L,   30, new int[]{495, 175, 205})
            .withAppearance(273, 274, 127300, 127400)
            .withRandomMaps(new int[]{30, 31, 32}, 3200f)
            .addPhase("Bojack Hủy Diệt", 274, 127400, 103, 85_000L, 420_000_000L, new int[]{489, 175, 205}));

        // Giai đoạn 5: Vùng Ma Giới (#73, #74, #75 — Dabura, Ma Bư, Super Bư -> Kid Bư)
        WORLD_BOSSES.add(new WorldBossSpec(bid++, 146, 0,   "Vua Ma Giới Dabura",     73, 4250f, 75,  88_000L,  520_000_000L,   15, new int[]{499, 205, 175})
            .withAppearance(278, 0, 127800, 0));
        WORLD_BOSSES.add(new WorldBossSpec(bid++, 96,  97,  "Ma Bư Mập",              74, 2560f, 78,  95_000L,  600_000_000L,   15, new int[]{476, 205})
            .withAppearance(258, 277, 125800, 127700)
            .addPhase("Ma Bư Gầy", 277, 127700, 97, 112_000L, 760_000_000L, new int[]{498, 205, 175}));
        WORLD_BOSSES.add(new WorldBossSpec(bid++, 130, 132, "Super Bư",               75, 4380f, 80,  115_000L, 900_000_000L,   30, new int[]{477, 205, 175})
            .withAppearance(259, 260, 125900, 126000)
            .addPhase("Kid Bư", 260, 126000, 132, 145_000L, 1_200_000_000L, new int[]{478, 182, 175, 205}));

        // Giai đoạn 6: Khu Farm Endgame Dự Trữ (ENABLE_ENDGAME_EXPANSION_REGIONS) & Boss Sao Đen (ENABLE_BLACK_STAR_BOSSES)
        WORLD_BOSSES.add(new WorldBossSpec(bid++, 98,  0,   "Tarble",                 51, 3200f, 68,  65_000L,  220_000_000L,   15, new int[]{487, 253, 205, 245}).withSquad("BARDOCK", 0).withAppearance(183, 0, 118399, 0));
        WORLD_BOSSES.add(new WorldBossSpec(bid++, 99,  0,   "Cabba",                  51, 3380f, 70,  72_000L,  260_000_000L,   15, new int[]{488, 253, 205, 245}).withSquad("BARDOCK", 1).withAppearance(185, 0, 118599, 0));
        WORLD_BOSSES.add(new WorldBossSpec(bid++, 100, 0,   "Nappa",                  51, 3560f, 71,  78_000L,  310_000_000L,   15, new int[]{161, 205, 245}).withSquad("BARDOCK", 2).withAppearance(131, 0, 113100, 0));
        WORLD_BOSSES.add(new WorldBossSpec(bid++, 101, 0,   "Đội Trưởng Bardock",     51, 3740f, 72,  86_000L,  380_000_000L,   15, new int[]{253, 205, 207}).withSquad("BARDOCK", 3).withAppearance(142, 0, 114200, 0));

        // 6 Boss Tối Thượng giữ Ngọc Rồng Sao Đen (#289, #291..#295) — cân bằng cho bản mở rộng!
        WORLD_BOSSES.add(new WorldBossSpec(bid++, 106, 0,   "Super Android 17",       61, 4350f, 75,  96_000L,  520_000_000L,   15, new int[]{293, 380, 205}).withAppearance(195, 0,   119500, 0));
        WORLD_BOSSES.add(new WorldBossSpec(bid++, 107, 0,   "Janemba Ác Thần",        62, 3950f, 77,  108_000L, 620_000_000L,   15, new int[]{294, 329, 205}).withAppearance(187, 0,   118700, 0));
        WORLD_BOSSES.add(new WorldBossSpec(bid++, 108, 0,   "Golden Fide",            64, 3950f, 79,  120_000L, 750_000_000L,   15, new int[]{295, 479, 205}).withAppearance(261, 0,   126100, 0));
        WORLD_BOSSES.add(new WorldBossSpec(bid++, 105, 0,   "Black Goku SSJ Rosé",    65, 4350f, 80,  132_000L, 880_000_000L,   15, new int[]{292, 480, 205}).withAppearance(262, 0,   126200, 0));
        WORLD_BOSSES.add(new WorldBossSpec(bid++, 104, 0,   "Jiren",                  55, 5200f, 80,  140_000L, 980_000_000L,   15, new int[]{291, 483, 484})
            .withAppearance(265, 266, 126500, 126600)
            .addPhase("Jiren Cuồng Nộ", 266, 126600, 104, 165_000L, 1_300_000_000L, new int[]{291, 484, 485}));
        WORLD_BOSSES.add(new WorldBossSpec(bid++, 102, 0,   "Rồng Omega",             65, 5350f, 80,  160_000L, 1_350_000_000L, 15, new int[]{289, 409, 205}).withAppearance(210, 0,   121000, 0));

        // Giai đoạn 7: Boss Sự Kiện mùa (ENABLE_EVENT_BOSSES)
        WORLD_BOSSES.add(new WorldBossSpec(bid++, 5,   0,   "Garlic Jr.",             4,  4350f, 14,  420L,     65_000L,        15, new int[]{490, 186, 187, 188, 102}).withAppearance(190, 0,   119000, 0));
        WORLD_BOSSES.add(new WorldBossSpec(bid++, 39,  0,   "Võ Sĩ Dracula",          9,  4450f, 14,  420L,     65_000L,        15, new int[]{413, 245, 187, 188, 102}).withAppearance(212, 0,   121200, 0));

        // Apply Web Studio Boss Overrides & Custom Bosses!
        if (!DataMain.studioDeletedBossIds.isEmpty()) {
            WORLD_BOSSES.removeIf(b -> DataMain.studioDeletedBossIds.contains(b.id));
        }
        if (!DataMain.studioBossOverrides.isEmpty()) {
            Map<Integer, Integer> idxById = new HashMap<>();
            for (int i = 0; i < WORLD_BOSSES.size(); i++) {
                idxById.put(WORLD_BOSSES.get(i).id, i);
            }
            for (Map.Entry<Integer, WorldBossSpec> ov : DataMain.studioBossOverrides.entrySet()) {
                if (DataMain.studioDeletedBossIds.contains(ov.getKey())) continue;
                WorldBossSpec spec = ov.getValue();
                spec.spawnLocations.removeIf(loc -> !DataMain.MAPS.containsKey(loc.mapId));
                Integer existingIdx = idxById.get(ov.getKey());
                if (existingIdx != null) {
                    WorldBossSpec base = WORLD_BOSSES.get(existingIdx);
                    if (!DataMain.MAPS.containsKey(spec.mapId) && DataMain.MAPS.containsKey(base.mapId)) {
                        spec.mapId = base.mapId;
                        spec.x = base.x;
                    }
                    WORLD_BOSSES.set(existingIdx, spec);
                } else if (DataMain.MAPS.containsKey(spec.mapId)) {
                    WORLD_BOSSES.add(spec);
                }
            }
        }
    }

    private static void addStrawMen(int mapId, float[] xs) {
        addFixedMobs(mapId, 20, 1, xs);
    }

    static void addFixedMobs(int mapId, int mobId, int level, float[] xs) {
        DataMain.MapDef md = DataMain.MAPS.get(mapId);
        DataMain.MobTemplateDef tpl = DataMain.MOBS.get(mobId);
        if (md == null || tpl == null) return;
        List<MobSpawnSpec> list = MAP_MOBS.computeIfAbsent(mapId, k -> new ArrayList<>());
        for (float x : xs) {
            float sx = Math.max(180f, Math.min(md.pixelW - 180f, x));
            float gy = md.findGroundY(sx);
            MobSpawnSpec ms = new MobSpawnSpec();
            ms.mobTemplateId = mobId;
            ms.variantId = tpl.defaultVariantId();
            ms.x = sx;
            ms.y = gy + Math.max(36f, tpl.bodySize / 2f + 2f);
            ms.level = level;
            ms.maxHp = computeStandardMobHp(mobId, level);
            list.add(ms);
        }
    }

    private static void appendExtraGroundMobs(int mapId, int mobId, int level, float[] xs) {
        addFixedMobs(mapId, mobId, level, xs);
    }

    // Places West ground mobs, East ground mobs, and Sky flying mobs strictly on safe flat bounds + oneWay ledges!
    static void placeRelayMapMobs(int mapId, int westMobId, int westLv, int eastMobId, int eastLv, int skyMobId, int skyLv, float minX, float maxX, boolean allowOneWayLedges) {
        DataMain.MapDef md = DataMain.MAPS.get(mapId);
        if (md == null) return;
        float lo = Math.max(220f, minX);
        float hi = Math.min(md.pixelW - 220f, maxX);
        if (hi - lo < 400f) return;
        float midX = (lo + hi) * 0.5f;

        List<MobSpawnSpec> spawns = MAP_MOBS.computeIfAbsent(mapId, k -> new ArrayList<>());

        if (westMobId > 0 && DataMain.MOBS.containsKey(westMobId)) {
            spawnGroundHalf(md, spawns, westMobId, westLv, lo, midX - 40f, 5, allowOneWayLedges);
        }
        if (eastMobId > 0 && DataMain.MOBS.containsKey(eastMobId)) {
            spawnGroundHalf(md, spawns, eastMobId, eastLv, midX + 40f, hi, 5, allowOneWayLedges);
        }
        if (skyMobId > 0 && DataMain.MOBS.containsKey(skyMobId)) {
            DataMain.MobTemplateDef skyTpl = DataMain.MOBS.get(skyMobId);
            int skyCount = 4;
            for (int i = 0; i < skyCount; i++) {
                float sx = lo + ((hi - lo) * (i + 0.55f)) / skyCount;
                // Always spawn flying mobs ABOVE the highest horizontal block at sx (never wedged between cliff blocks!)
                float highY = md.findHighestSurfaceY(sx);
                float flyOffset = 185f + (i % 2) * 45f;
                float sy = Math.min(md.pixelH - 180f, highY + flyOffset);
                MobSpawnSpec ms = new MobSpawnSpec();
                ms.mobTemplateId = skyMobId;
                ms.variantId = skyTpl.defaultVariantId();
                ms.x = sx;
                ms.y = sy;
                ms.level = skyLv;
                ms.maxHp = computeStandardMobHp(skyMobId, skyLv);
                spawns.add(ms);
            }
        }
    }

    private static void spawnGroundHalf(DataMain.MapDef md, List<MobSpawnSpec> out, int mobId, int level, float rangeStart, float rangeEnd, int count, boolean allowOneWay) {
        DataMain.MobTemplateDef tpl = DataMain.MOBS.get(mobId);
        if (tpl == null) return;
        List<PlatformSeg> solids = new ArrayList<>();
        List<PlatformSeg> ledges = new ArrayList<>();

        for (DataMain.BoundRect b : md.bounds) {
            if (b.type != 0 && b.type != 1) continue;
            if (!b.oneWay && b.h <= 5f) continue;
            float left = Math.max(rangeStart, b.cx - b.w / 2f + 65f);
            float right = Math.min(rangeEnd, b.cx + b.w / 2f - 65f);
            float top = b.cy + b.h / 2f;
            if (top <= 25f || top >= md.pixelH - 150f) continue;
            if (right - left < 60f) continue;
            if (b.oneWay) {
                if (allowOneWay && b.w >= 200f) ledges.add(new PlatformSeg(left, right, top, true));
            } else if (b.w >= 180f) {
                solids.add(new PlatformSeg(left, right, top, false));
            }
        }
        solids.sort(Comparator.comparingDouble(s -> s.x1));
        ledges.sort(Comparator.comparingDouble(s -> s.x1));

        int ledgeQuota = (!ledges.isEmpty() && count >= 3) ? Math.min(ledges.size(), count >= 5 ? 2 : 1) : 0;
        int solidQuota = count - ledgeQuota;

        float halfBody = Math.max(38f, tpl.bodySize / 2f + 3f);

        if (!solids.isEmpty()) {
            float totalW = 0f;
            for (PlatformSeg s : solids) totalW += s.width();
            for (int i = 0; i < solidQuota; i++) {
                float targetDist = totalW * ((i + 0.5f) / solidQuota);
                PlatformSeg chosen = solids.get(solids.size() - 1);
                float acc = 0f;
                float sx = (chosen.x1 + chosen.x2) * 0.5f;
                for (PlatformSeg s : solids) {
                    if (acc + s.width() >= targetDist) {
                        chosen = s;
                        sx = s.x1 + (targetDist - acc);
                        break;
                    }
                    acc += s.width();
                }
                // Use highest solid surface at sx; if mob is a flying type (moveType == 2), elevate above highest horizontal block!
                float surfaceY = (tpl.moveType == 2) ? md.findHighestSurfaceY(sx) : Math.max(chosen.topY, findSolidTopAt(md, sx));
                float sy = (tpl.moveType == 2) ? Math.min(md.pixelH - 180f, surfaceY + 185f + (i % 2) * 40f) : (surfaceY + halfBody);
                // Anti-overlap: if too close to an already-placed mob on the same elevation, nudge along the platform!
                if (isTooClose(out, sx, sy, 160f, 110f)) {
                    float bestX = sx;
                    float bestClearance = minClearance(out, sx, sy, 110f);
                    for (PlatformSeg cand : solids) {
                        for (int step = 0; step <= 4; step++) {
                            float tx = cand.x1 + (cand.width() * step) / 4f;
                            float ty = (tpl.moveType == 2)
                                ? Math.min(md.pixelH - 180f, md.findHighestSurfaceY(tx) + 185f + (i % 2) * 40f)
                                : (Math.max(cand.topY, findSolidTopAt(md, tx)) + halfBody);
                            float clr = minClearance(out, tx, ty, 110f);
                            if (clr > bestClearance) {
                                bestClearance = clr;
                                bestX = tx;
                                sy = ty;
                            }
                        }
                    }
                    sx = bestX;
                }
                MobSpawnSpec ms = new MobSpawnSpec();
                ms.mobTemplateId = mobId;
                ms.variantId = tpl.defaultVariantId();
                ms.x = sx;
                ms.y = sy;
                ms.level = level;
                ms.maxHp = computeStandardMobHp(mobId, level);
                out.add(ms);
            }
        } else {
            for (int i = 0; i < solidQuota; i++) {
                float sx = rangeStart + ((rangeEnd - rangeStart) * (i + 0.5f)) / solidQuota;
                float surfaceY = (tpl.moveType == 2) ? md.findHighestSurfaceY(sx) : md.findGroundY(sx);
                MobSpawnSpec ms = new MobSpawnSpec();
                ms.mobTemplateId = mobId;
                ms.variantId = tpl.defaultVariantId();
                ms.x = sx;
                ms.y = (tpl.moveType == 2) ? Math.min(md.pixelH - 180f, surfaceY + 185f + (i % 2) * 40f) : (surfaceY + halfBody);
                ms.level = level;
                ms.maxHp = computeStandardMobHp(mobId, level);
                out.add(ms);
            }
        }

        for (int i = 0; i < ledgeQuota; i++) {
            int idx = Math.min(ledges.size() - 1, (int) Math.floor(((i + 0.5f) * ledges.size()) / ledgeQuota));
            PlatformSeg l = ledges.get(idx);
            float sx = (l.x1 + l.x2) * 0.5f;
            float surfaceY = (tpl.moveType == 2) ? md.findHighestSurfaceY(sx) : l.topY;
            float sy = (tpl.moveType == 2) ? Math.min(md.pixelH - 180f, surfaceY + 185f + (i % 2) * 40f) : (surfaceY + halfBody);
            if (isTooClose(out, sx, sy, 150f, 100f)) continue;
            MobSpawnSpec ms = new MobSpawnSpec();
            ms.mobTemplateId = mobId;
            ms.variantId = tpl.defaultVariantId();
            ms.x = sx;
            ms.y = sy;
            ms.level = level;
            ms.maxHp = computeStandardMobHp(mobId, level);
            out.add(ms);
        }
    }

    private static boolean isTooClose(List<MobSpawnSpec> out, float x, float y, float minDx, float minDy) {
        for (MobSpawnSpec other : out) {
            if (Math.abs(other.x - x) < minDx && Math.abs(other.y - y) < minDy) return true;
        }
        return false;
    }

    private static float minClearance(List<MobSpawnSpec> out, float x, float y, float minDy) {
        float best = Float.MAX_VALUE;
        for (MobSpawnSpec other : out) {
            if (Math.abs(other.y - y) < minDy) {
                float dx = Math.abs(other.x - x);
                if (dx < best) best = dx;
            }
        }
        return best;
    }

    private static float findSolidTopAt(DataMain.MapDef md, float x) {
        float best = -1f;
        for (DataMain.BoundRect b : md.bounds) {
            if ((b.type == 0 || b.type == 1) && !b.oneWay && b.w >= 40f && b.h > 5f) {
                float l = b.cx - b.w / 2f;
                float r = b.cx + b.w / 2f;
                float top = b.cy + b.h / 2f;
                if (x >= l && x <= r && top < md.pixelH - 100f && top > best) best = top;
            }
        }
        return best > 0f ? best : md.findGroundY(x);
    }

    private static void linkChain(int[] mapIds) {
        for (int i = 0; i + 1 < mapIds.length; i++) {
            linkMaps(mapIds[i], mapIds[i + 1]);
        }
    }

    // ---------------------------------------------------------------------------------------------
    // NRO-style portals
    //  * EDGE exit  (enterOnClick=false): a thin sensor flush with the map border. The player has to RUN INTO
    //    the border to change map. Only ONE such exit exists per side (the "main road" of the world chain).
    //  * IN-MAP door (enterOnClick=true): every additional link on an already-used side becomes a door standing
    //    inside the map. The player has to click it (auto-walk + enter) or press ENTER while standing in it.
    // Player body is 60x135px (half width 30px) and every map has a hard wall exactly on x=0 / x=pixelW.
    // ---------------------------------------------------------------------------------------------
    public static final float EDGE_PORTAL_W = 60f;          // sensor width, centred EDGE_PORTAL_INSET px inside the border
    public static final float EDGE_PORTAL_H = 130f;
    public static final float EDGE_PORTAL_INSET = 10f;
    public static final float PLAYER_HALF_BODY = 30f;
    private static final float INMAP_PORTAL_FIRST_INSET = 420f;
    private static final float INMAP_PORTAL_STEP = 260f;
    private static final float EDGE_ARRIVAL_INSET = 175f;

    private static int countPortalsOnSide(DataMain.MapDef m, List<WaypointSpec> list, boolean right, boolean click) {
        int n = 0;
        for (WaypointSpec w : list) {
            if (w.enterOnClick == click && (w.x > m.pixelW / 2f) == right) n++;
        }
        return n;
    }

    /** First link on a side = border exit; every further link on that side = in-map click/ENTER door. */
    private static WaypointSpec placeLinkPortal(DataMain.MapDef m, List<WaypointSpec> existing, boolean right, int toMapId, String toName) {
        WaypointSpec w = new WaypointSpec();
        w.id = (byte) (existing.size() + 1);
        w.name = toName;
        w.toMapId = toMapId;
        if (countPortalsOnSide(m, existing, right, false) == 0) {
            w.enterOnClick = false;
            w.w = EDGE_PORTAL_W;
            w.h = EDGE_PORTAL_H;
            w.x = right ? m.pixelW - EDGE_PORTAL_INSET : EDGE_PORTAL_INSET;
        } else {
            w.enterOnClick = true;
            w.w = 110f;
            w.h = 130f;
            float off = INMAP_PORTAL_FIRST_INSET + countPortalsOnSide(m, existing, right, true) * INMAP_PORTAL_STEP;
            w.x = right ? m.pixelW - off : off;
        }
        w.y = m.findGroundY(w.x) + w.h / 2f;
        return w;
    }

    /** Where a player appears on map {@code m} when arriving through its portal {@code target}. */
    private static void setArrival(WaypointSpec from, WaypointSpec target, DataMain.MapDef m) {
        float x;
        if (target.enterOnClick) {
            x = target.x; // door inside the map: appear standing in the door (no re-trigger, doors need click/ENTER)
        } else {
            boolean right = target.x > m.pixelW / 2f;
            x = right ? m.pixelW - EDGE_ARRIVAL_INSET : EDGE_ARRIVAL_INSET; // well clear of the border sensor
        }
        from.destX = x;
        from.destY = m.findGroundY(x) + 70f;
    }

    static void linkMaps(int mapA, int mapB) {
        DataMain.MapDef a = DataMain.MAPS.get(mapA);
        DataMain.MapDef b = DataMain.MAPS.get(mapB);
        if (a == null || b == null) return;

        List<WaypointSpec> wa = MAP_WAYPOINTS.computeIfAbsent(mapA, k -> new ArrayList<>());
        List<WaypointSpec> wb = MAP_WAYPOINTS.computeIfAbsent(mapB, k -> new ArrayList<>());

        WaypointSpec w1 = placeLinkPortal(a, wa, true, mapB, b.name);   // A -> B : leaves A on its right side
        WaypointSpec w2 = placeLinkPortal(b, wb, false, mapA, a.name);  // B -> A : leaves B on its left side
        setArrival(w1, w2, b);
        setArrival(w2, w1, a);
        wa.add(w1);
        wb.add(w2);
    }

    static void linkCustomPortal(int mapA, float ax, float aSurfaceY, int mapB, float bx, float bSurfaceY, boolean clickPortal) {
        DataMain.MapDef a = DataMain.MAPS.get(mapA);
        DataMain.MapDef b = DataMain.MAPS.get(mapB);
        if (a == null || b == null) return;

        List<WaypointSpec> wa = MAP_WAYPOINTS.computeIfAbsent(mapA, k -> new ArrayList<>());
        List<WaypointSpec> wb = MAP_WAYPOINTS.computeIfAbsent(mapB, k -> new ArrayList<>());

        WaypointSpec w1 = new WaypointSpec();
        w1.id = (byte) (wa.size() + 1);
        w1.name = b.name;
        w1.toMapId = mapB;
        w1.x = ax; w1.y = aSurfaceY + 65f; w1.w = 110f; w1.h = 130f;
        w1.enterOnClick = clickPortal;
        w1.destX = bx; w1.destY = bSurfaceY + 70f;
        wa.add(w1);

        WaypointSpec w2 = new WaypointSpec();
        w2.id = (byte) (wb.size() + 1);
        w2.name = a.name;
        w2.toMapId = mapA;
        w2.x = bx; w2.y = bSurfaceY + 65f; w2.w = 110f; w2.h = 130f;
        w2.enterOnClick = clickPortal;
        w2.destX = ax; w2.destY = aSurfaceY + 70f;
        wb.add(w2);
    }

    static void addNpcOnGround(int mapId, int npcId, float x) {
        DataMain.MapDef md = DataMain.MAPS.get(mapId);
        if (md == null) return;
        addNpcOnSurface(mapId, npcId, x, md.findGroundY(Math.max(80f, Math.min(md.pixelW - 80f, x))));
    }

    static void addNpcOnSurface(int mapId, int npcId, float x, float surfaceY) {
        DataMain.MapDef md = DataMain.MAPS.get(mapId);
        if (md == null || !DataMain.NPCS.containsKey(npcId)) return;
        List<NpcSpawnSpec> list = MAP_NPCS.computeIfAbsent(mapId, k -> new ArrayList<>());
        NpcSpawnSpec s = new NpcSpawnSpec();
        s.npcTemplateId = npcId;
        s.x = Math.max(80f, Math.min(md.pixelW - 80f, x));
        boolean isTree = (npcId == 20 || npcId == 21 || npcId == 22);
        s.w = isTree ? 90f : 64f;
        s.h = isTree ? 180f : 92f;
        s.y = surfaceY + s.h / 2f;
        list.add(s);
    }
}
