package tlr.server;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class DataMain {
    public static int resourceVersion = 170;
    public static String resourceVerStr = "ver_1;ver_2;";
    public static int itemVersion = 139;
    public static int mapVersion = 94;
    public static int skillVersion = 89;
    public static int charVersion = 87;
    public static int mobVersion = 66;

    public static final Map<Integer, StatDef> STATS = new LinkedHashMap<>();
    public static final Map<Integer, CharClassDef> CLASSES = new LinkedHashMap<>();
    public static final List<Long> LEVEL_EXP = new ArrayList<>(); // index 0 = lv1 (1500)
    public static final List<int[]> MAGIC_TREE_LEVELS = new ArrayList<>();

    public static final Map<Integer, ItemTemplateDef> ITEMS = new LinkedHashMap<>();
    public static final Map<Integer, String> ITEM_OPTIONS = new LinkedHashMap<>();
    public static final Map<Integer, ItemCategoryDef> ITEM_CATEGORIES = new LinkedHashMap<>();

    public static final Map<Integer, SkillTemplateDef> SKILLS = new LinkedHashMap<>();
    public static final Map<Integer, MapDef> MAPS = new LinkedHashMap<>();
    public static final Map<Integer, MobTemplateDef> MOBS = new LinkedHashMap<>();
    public static final Map<Integer, NpcTemplateDef> NPCS = new LinkedHashMap<>();
    public static final Set<Integer> VALID_CHAR_ANIMS = new HashSet<>();

    // Studio runtime overrides (vanilla setup102 default: 1.0x & false)
    public static boolean studioUnlockAllSkillsMax = false;
    public static boolean studioUnlockAllMaps = false;
    public static double studioCooldownScale = 1.0;
    public static double studioExpMultiplier = 1.0;
    public static double studioDropMultiplier = 1.0;
    public static final Map<Integer, List<Integer>> studioClassSkills = new HashMap<>();
    public static final Map<Integer, Map<Integer, Integer>> studioSkillCooldownOverride = new HashMap<>();
    public static final Map<Integer, List<WorldConfig.MobSpawnSpec>> studioMapMobs = new HashMap<>();
    public static final Map<Integer, List<WorldConfig.NpcSpawnSpec>> studioMapNpcs = new HashMap<>();

    public static class SkillExtraParam {
        public float radiusPx = -1f;
        public float durationSec = -1f;
        public float effectPercent = -1f;
    }

    public static class BossSkillConfig {
        public boolean useRandomCd = true;
        public float cdSec = 10f;
        public float minCdSec = 5f;
        public float maxCdSec = 10f;
        public float durationSec = 0f;

        public BossSkillConfig() {}

        public BossSkillConfig(boolean useRandomCd, float cdSec, float minCdSec, float maxCdSec, float durationSec) {
            this.useRandomCd = useRandomCd;
            this.cdSec = cdSec;
            this.minCdSec = minCdSec;
            this.maxCdSec = maxCdSec;
            this.durationSec = durationSec;
        }
    }

    public static final Map<Integer, Map<Integer, SkillExtraParam>> studioSkillExtras = new HashMap<>();
    public static final Map<Integer, BossSkillConfig> studioBossSkillConfigs = new HashMap<>();
    public static final Map<Integer, List<int[]>> studioItemOptionConfigs = new HashMap<>();
    public static final Map<Integer, WorldConfig.WorldBossSpec> studioBossOverrides = new LinkedHashMap<>();
    public static final Set<Integer> studioDeletedBossIds = new HashSet<>();
    public static final Map<Integer, long[]> studioShopPriceOverrides = new HashMap<>();

    public static BossSkillConfig defaultBossSkillConfig(int skillId) {
        switch (skillId) {
            case 36:
            case 1:
                return new BossSkillConfig(false, 0.5f, 0.5f, 0.5f, 0f);
            case 48: // Khiên Năng Lượng Boss (hiệu lực 10s, CD ngẫu nhiên 60s-180s)
                return new BossSkillConfig(true, 120f, 60f, 180f, 10f);
            case 49: // Choáng Boss (hiệu lực 5s, CD ngẫu nhiên 30s-100s)
                return new BossSkillConfig(true, 60f, 30f, 100f, 5f);
            case 21: // Tái Tạo Năng Lượng Boss (hiệu lực 3.2s, CD ngẫu nhiên 45s-90s — tránh hồi máu liên tục!)
                return new BossSkillConfig(true, 60f, 45f, 90f, 3.2f);
            case 6:  // Kaioken Boss (hiệu lực 8s, CD ngẫu nhiên 25s-45s)
                return new BossSkillConfig(true, 30f, 25f, 45f, 8f);
            default: // Các chiêu tấn công Boss: mặc định tích Ngẫu nhiên 5s-10s (bỏ tích dùng CD cố định)
                return new BossSkillConfig(true, 10f, 5f, 10f, 0f);
        }
    }

    public static BossSkillConfig getBossSkillConfig(int skillId) {
        BossSkillConfig ov = studioBossSkillConfigs.get(skillId);
        return ov != null ? ov : defaultBossSkillConfig(skillId);
    }

    public static int getSkillExtraDurationMs(int skillId, int level, int defaultMs) {
        Map<Integer, SkillExtraParam> byLv = studioSkillExtras.get(skillId);
        if (byLv != null) {
            SkillExtraParam p = byLv.get(level);
            if (p == null) p = byLv.get(0);
            if (p != null && p.durationSec > 0f) {
                return Math.max(250, Math.round(p.durationSec * 1000f));
            }
        }
        return defaultMs;
    }

    public static float getSkillExtraRadiusPx(int skillId, int level, float defaultPx) {
        Map<Integer, SkillExtraParam> byLv = studioSkillExtras.get(skillId);
        if (byLv != null) {
            SkillExtraParam p = byLv.get(level);
            if (p == null) p = byLv.get(0);
            if (p != null && p.radiusPx > 0f) {
                return p.radiusPx;
            }
        }
        return defaultPx;
    }

    public static int getSkillExtraEffectPct(int skillId, int level, int defaultPct) {
        Map<Integer, SkillExtraParam> byLv = studioSkillExtras.get(skillId);
        if (byLv != null) {
            SkillExtraParam p = byLv.get(level);
            if (p == null) p = byLv.get(0);
            if (p != null && p.effectPercent > 0f) {
                return Math.round(p.effectPercent);
            }
        }
        return defaultPct;
    }

    public static class StatDef {
        public int id;
        public String name;
        public int iconId;
        public String desc;
    }

    public static class CharClassDef {
        public int id;
        public String name;
        public int avatarIcon;
        public int baseModelId;
    }

    public static class ItemTemplateDef {
        public int id;
        public int type;
        public int classId;
        public String name;
        public String desc;
        public int iconId;
        public int maxStack;
        public boolean isUpToUp;
        public int levelReq;
    }

    public static class ItemCategoryDef {
        public int id;
        public String name;
        public byte bodyPart;
        public byte equipSlot;
        public boolean isEquip;
    }

    public static class SkillLevelDef {
        public int level;
        public float rangeX;
        public float rangeY;
        public byte manaType;
        public int manaCost;
        public int damagePercent;
        public int cooldownMs;
        public int effectAnimId;
        public String desc;
        public int reqSkillPoints;
        public int reqPlayerLevel;
        public int extraParam;
    }

    public static class SkillTemplateDef {
        public int id;
        public String name;
        public int skillType;
        public String desc;
        public String iconPath;
        public final List<SkillLevelDef> levels = new ArrayList<>();

        public SkillLevelDef getLevel(int lv) {
            if (levels.isEmpty() || lv <= 0) return null;
            for (SkillLevelDef d : levels) {
                if (d.level == lv) return d;
            }
            return levels.get(Math.min(Math.max(0, lv - 1), levels.size() - 1));
        }

        public int maxLevel() {
            return levels.isEmpty() ? 1 : levels.get(levels.size() - 1).level;
        }
    }

    public static class BoundRect {
        public int type; // 0=box, 1=ellipse, 2=poly
        public boolean oneWay;
        public float cx, cy, w, h;
        public float[] poly;
    }

    public static class MapDef {
        public int id;
        public int visualMapId; // defaults to id; virtual maps (e.g. TP Vegeta #101, Tuong Lai #102..105, Champa #106..107) reuse a base visualMapId!
        public String name;
        public int tileW, tileH, cols, rows;
        public int pixelW, pixelH;
        public final List<BoundRect> bounds = new ArrayList<>();

        public float findGroundY(float xPixels) {
            float x = Math.max(40f, Math.min(pixelW - 40f, xPixels));
            float bestTop = -1f;
            for (BoundRect b : bounds) {
                if (b.type == 0 || b.type == 1) {
                    if (b.w < 25f || b.h <= 5f) continue; // skip 0-width walls & 0-height kill floor!
                    float left = b.cx - b.w / 2f;
                    float right = b.cx + b.w / 2f;
                    float top = b.cy + b.h / 2f;
                    if (top > pixelH - 80f) continue;
                    if (x >= left && x <= right) {
                        if (!b.oneWay) {
                            if (bestTop < 0f || top > bestTop) bestTop = top;
                        } else if (bestTop < 0f) {
                            bestTop = top;
                        }
                    }
                } else if (b.type == 2 && b.poly != null && b.poly.length >= 4) {
                    for (int i = 0; i + 3 < b.poly.length; i += 2) {
                        float x1 = b.cx + b.poly[i], y1 = b.cy + b.poly[i + 1];
                        float x2 = b.cx + b.poly[i + 2], y2 = b.cy + b.poly[i + 3];
                        float minX = Math.min(x1, x2), maxX = Math.max(x1, x2);
                        if (maxX - minX >= 20f && x >= minX && x <= maxX) {
                            float t = (x - x1) / (x2 - x1);
                            float y = y1 + t * (y2 - y1);
                            if (y > 20f && y < pixelH - 80f && y > bestTop) bestTop = y;
                        }
                    }
                }
            }
            if (bestTop > 0f) return bestTop;
            for (BoundRect b : bounds) {
                if ((b.type == 0 || b.type == 1) && b.w >= 60f && b.h > 10f) {
                    float top = b.cy + b.h / 2f;
                    if (top > 20f && top < pixelH - 80f) return top;
                }
            }
            return 285f;
        }

        /** Finds the HIGHEST horizontal block/platform topY overlapping [x - 120, x + 120] so flying mobs NEVER spawn wedged between lower & upper cliff blocks! */
        public float findHighestSurfaceY(float x) {
            float highest = findGroundY(x);
            for (BoundRect b : bounds) {
                if (b.type == 0 || b.type == 1) {
                    if (b.w < 40f) continue;
                    float left = b.cx - b.w / 2f - 120f;
                    float right = b.cx + b.w / 2f + 120f;
                    if (x >= left && x <= right) {
                        float top = b.cy + b.h / 2f;
                        if (top > highest && top < pixelH - 120f) highest = top;
                    }
                } else if (b.type == 2 && b.poly != null && b.poly.length >= 4) {
                    float minPx = Float.MAX_VALUE, maxPx = -Float.MAX_VALUE, maxPy = -Float.MAX_VALUE;
                    for (int k = 0; k + 1 < b.poly.length; k += 2) {
                        float vx = b.cx + b.poly[k];
                        float vy = b.cy + b.poly[k + 1];
                        if (vx < minPx) minPx = vx;
                        if (vx > maxPx) maxPx = vx;
                        if (vy > maxPy) maxPy = vy;
                    }
                    if (x >= minPx - 120f && x <= maxPx + 120f && maxPy > highest && maxPy < pixelH - 120f) {
                        highest = maxPy;
                    }
                }
            }
            return highest;
        }

        /** Finds the HIGHEST horizontal block/platform topY directly underneath fromY (so drops land on the exact block the mob was on/above, never teleporting to the bottom floor!). */
        public float findSurfaceBelow(float x, float fromY) {
            float best = -1f;
            float ceil = fromY + 35f;
            for (BoundRect b : bounds) {
                if (b.type == 0 || b.type == 1) {
                    if (b.w < 40f) continue;
                    float left = b.cx - b.w / 2f - 25f;
                    float right = b.cx + b.w / 2f + 25f;
                    if (x >= left && x <= right) {
                        float top = b.cy + b.h / 2f;
                        if (top <= ceil && top > best && top < pixelH - 80f) best = top;
                    }
                } else if (b.type == 2 && b.poly != null && b.poly.length >= 4) {
                    float minPx = Float.MAX_VALUE, maxPx = -Float.MAX_VALUE, maxPy = -Float.MAX_VALUE;
                    for (int k = 0; k + 1 < b.poly.length; k += 2) {
                        float vx = b.cx + b.poly[k];
                        float vy = b.cy + b.poly[k + 1];
                        if (vx < minPx) minPx = vx;
                        if (vx > maxPx) maxPx = vx;
                        if (vy > maxPy) maxPy = vy;
                    }
                    if (x >= minPx - 25f && x <= maxPx + 25f && maxPy <= ceil && maxPy > best && maxPy < pixelH - 80f) {
                        best = maxPy;
                    }
                }
            }
            return best > 0f ? best : findGroundY(x);
        }

        /** Checks if any non-oneWay solid cliff/wall blocks direct ground movement between (x1, y1) and (x2, y2). */
        public boolean hasSolidObstacleBetween(float x1, float y1, float x2, float y2) {
            float minX = Math.min(x1, x2) + 8f;
            float maxX = Math.max(x1, x2) - 8f;
            if (maxX <= minX) return false;
            float bodyBottom = Math.min(y1, y2) - 38f;
            float bodyTop = Math.max(y1, y2) + 28f;
            for (BoundRect b : bounds) {
                if (b.oneWay) continue;
                if (b.type == 0 || b.type == 1) {
                    if (b.w < 24f || b.h < 28f) continue;
                    float bl = b.cx - b.w * 0.5f;
                    float br = b.cx + b.w * 0.5f;
                    float bb = b.cy - b.h * 0.5f;
                    float bt = b.cy + b.h * 0.5f;
                    if (bt >= pixelH - 80f || bt <= 25f) continue;
                    // Solid block protruding above the lower actor's feet inside [minX, maxX]
                    if (br > minX && bl < maxX && bt > bodyBottom + 24f && bb < bodyTop) {
                        return true;
                    }
                }
            }
            return false;
        }
    }

    public static class MobVariant {
        public byte id;
        public String name;
        public int animId;
        public int moveSpeed;
    }

    public static class MobTemplateDef {
        public int id;
        public String name;
        public int moveType;
        public int wanderRange;
        public int bodySize;
        public final List<MobVariant> variants = new ArrayList<>();

        public byte defaultVariantId() {
            for (MobVariant v : variants) {
                if (v.id == 0) return 0; // Always prefer normal mob (id=0), NOT Thủ lĩnh (index 0 = id 2)!
            }
            return variants.isEmpty() ? 0 : variants.get(variants.size() - 1).id;
        }

        public boolean hasVariant(int vid) {
            for (MobVariant v : variants) {
                if (v.id == vid) return true;
            }
            return false;
        }
    }

    public static class NpcTemplateDef {
        public int id;
        public String name;
        public int avatarFrame;
        public int portraitFrame; // HD dialogue portrait (lastFrame + 1)
    }

    public static synchronized void loadAll(Path versionsDir, Path studioJsonPath) throws Exception {
        loadResourcesVersion(versionsDir.resolve("version_resources"));
        loadItemVersion(versionsDir.resolve("version_item"));
        loadSkillVersion(versionsDir.resolve("version_skill"));
        loadMapVersion(versionsDir.resolve("version_map"));
        loadCharacterVersion(versionsDir.resolve("version_character"));
        loadMobVersion(versionsDir.resolve("version_mob"));
        loadStudioOverrides(studioJsonPath);
        System.out.printf(
            "[DataMain] Loaded setup102 data: res=%d, classes=%d, items=%d, skills=%d, maps=%d, mobs=%d, npcs=%d, charAnims=%d%n",
            resourceVersion, CLASSES.size(), ITEMS.size(), SKILLS.size(), MAPS.size(), MOBS.size(), NPCS.size(), VALID_CHAR_ANIMS.size()
        );
    }

    private static void loadResourcesVersion(Path p) throws Exception {
        STATS.clear();
        CLASSES.clear();
        LEVEL_EXP.clear();
        MAGIC_TREE_LEVELS.clear();
        try (DataInputStream in = new DataInputStream(new ByteArrayInputStream(Files.readAllBytes(p)))) {
            resourceVersion = in.readInt();
            resourceVerStr = in.readUTF();
            int statCount = in.readByte();
            for (int i = 0; i < statCount; i++) {
                StatDef s = new StatDef();
                s.id = in.readByte();
                s.name = in.readUTF();
                s.iconId = in.readInt();
                s.desc = in.readUTF();
                STATS.put(s.id, s);
            }
            int classCount = in.readByte();
            for (int i = 0; i < classCount; i++) {
                CharClassDef c = new CharClassDef();
                c.id = in.readByte();
                c.name = in.readUTF();
                String iconStr = in.readUTF();
                try { c.avatarIcon = Integer.parseInt(iconStr.trim()); } catch (Exception ignored) { c.avatarIcon = 100200; }
                c.baseModelId = in.readInt();
                int groupCount = in.readInt();
                for (int g = 0; g < groupCount; g++) {
                    in.readByte();
                    int tierCount = in.readByte() & 0xFF;
                    for (int t = 0; t < tierCount; t++) {
                        in.readByte();
                        in.readInt();
                        in.readInt();
                        in.readUTF();
                    }
                }
                CLASSES.put(c.id, c);
            }
            int ahoCount = in.readInt();
            for (int i = 0; i < ahoCount; i++) {
                in.readInt();
                int n1 = in.readByte(); for (int k = 0; k < n1; k++) in.readInt();
                int n2 = in.readByte(); for (int k = 0; k < n2; k++) in.readInt();
                in.readInt(); in.readInt(); in.readInt(); in.readInt();
            }
            int ahwCount = in.readInt();
            for (int i = 0; i < ahwCount; i++) {
                in.readInt();
                int n = in.readByte(); for (int k = 0; k < n; k++) in.readInt();
                in.readByte();
            }
            int ahxCount = in.readInt();
            for (int i = 0; i < ahxCount; i++) {
                in.readInt();
                int n = in.readByte(); for (int k = 0; k < n; k++) in.readInt();
                in.readByte();
            }
            int ahtCount = in.readInt();
            for (int i = 0; i < ahtCount; i++) {
                in.readInt(); in.readUTF(); in.readInt(); in.readUTF();
            }
            int agmCount = in.readInt();
            for (int i = 0; i < agmCount; i++) {
                in.readInt();
                LEVEL_EXP.add(in.readLong());
            }
            int aewCount = in.readInt();
            for (int i = 0; i < aewCount; i++) {
                in.readInt();
                int n = in.readByte(); for (int k = 0; k < n; k++) in.readInt();
                in.readByte(); in.readFloat(); in.readFloat();
            }
            int ahvCount = in.readInt();
            for (int i = 0; i < ahvCount; i++) {
                in.readInt();
                int n1 = in.readByte(); for (int k = 0; k < n1; k++) in.readInt();
                in.readByte();
                int n2 = in.readByte(); for (int k = 0; k < n2; k++) in.readInt();
                in.readByte();
            }
            try {
                in.readInt();
                int treeCount = in.readByte();
                for (int i = 0; i < treeCount; i++) {
                    int maxPeas = in.readInt();
                    int minsOrSec = in.readInt();
                    MAGIC_TREE_LEVELS.add(new int[]{maxPeas, minsOrSec});
                }
            } catch (Exception ignored) {}
        }
    }

    private static void loadItemVersion(Path p) throws Exception {
        ITEMS.clear();
        ITEM_OPTIONS.clear();
        ITEM_CATEGORIES.clear();
        try (DataInputStream in = new DataInputStream(new ByteArrayInputStream(Files.readAllBytes(p)))) {
            itemVersion = in.readInt();
            int count = in.readInt();
            for (int i = 0; i < count; i++) {
                ItemTemplateDef it = new ItemTemplateDef();
                it.id = in.readInt();
                it.type = in.readInt();
                it.classId = in.readInt();
                it.name = in.readUTF();
                it.desc = in.readUTF();
                it.iconId = in.readInt();
                it.maxStack = in.readInt();
                it.isUpToUp = in.readBoolean();
                it.levelReq = in.readInt();
                ITEMS.put(it.id, it);
            }
            int optCount = in.readInt();
            for (int i = 0; i < optCount; i++) {
                ITEM_OPTIONS.put(in.readInt(), in.readUTF());
            }
            int catCount = in.readInt();
            for (int i = 0; i < catCount; i++) {
                ItemCategoryDef c = new ItemCategoryDef();
                c.id = in.readInt();
                c.name = in.readUTF();
                c.bodyPart = in.readByte();
                c.equipSlot = in.readByte();
                c.isEquip = in.readBoolean();
                ITEM_CATEGORIES.put(c.id, c);
            }
        }
    }

    private static void loadSkillVersion(Path p) throws Exception {
        SKILLS.clear();
        try (DataInputStream in = new DataInputStream(new ByteArrayInputStream(Files.readAllBytes(p)))) {
            skillVersion = in.readInt();
            int count = in.readInt();
            for (int i = 0; i < count; i++) {
                SkillTemplateDef s = new SkillTemplateDef();
                s.id = in.readInt();
                s.name = in.readUTF();
                s.skillType = in.readInt();
                s.desc = in.readUTF();
                s.iconPath = in.readUTF();
                int lc = in.readByte();
                for (int j = 0; j < lc; j++) {
                    SkillLevelDef l = new SkillLevelDef();
                    l.level = in.readByte();
                    l.rangeX = in.readFloat();
                    l.rangeY = in.readFloat();
                    l.manaType = in.readByte();
                    l.manaCost = in.readInt();
                    in.readByte();
                    l.damagePercent = in.readInt();
                    in.readByte();
                    in.readByte();
                    in.readInt();
                    in.readInt();
                    l.cooldownMs = in.readInt();
                    l.effectAnimId = in.readInt();
                    l.desc = in.readUTF();
                    l.reqSkillPoints = in.readInt();
                    l.reqPlayerLevel = in.readInt();
                    l.extraParam = in.readInt();
                    s.levels.add(l);
                }
                SKILLS.put(s.id, s);
            }
        }
    }

    private static void loadMapVersion(Path p) throws Exception {
        MAPS.clear();
        MOBS.clear();
        NPCS.clear();
        try (DataInputStream in = new DataInputStream(new ByteArrayInputStream(Files.readAllBytes(p)))) {
            mapVersion = in.readInt();
            int mapCount = in.readInt();
            for (int m = 0; m < mapCount; m++) {
                MapDef md = new MapDef();
                md.id = in.readInt();
                md.visualMapId = md.id;
                md.name = in.readUTF();
                md.tileW = in.readInt();
                md.tileH = in.readInt();
                md.cols = in.readInt();
                md.rows = in.readInt();
                md.pixelW = md.tileW * md.cols;
                md.pixelH = md.tileH * md.rows;
                int ts = in.readByte();
                for (int i = 0; i < ts; i++) { in.readUTF(); in.readInt(); in.readInt(); in.readInt(); }
                int bc = in.readInt();
                for (int i = 0; i < bc; i++) {
                    int type = in.readByte();
                    boolean oneWay = in.readBoolean();
                    String s = in.readUTF();
                    String[] parts = s.split("\\|");
                    BoundRect br = new BoundRect();
                    br.type = type;
                    br.oneWay = oneWay;
                    if (type == 2 && parts.length >= 2) {
                        br.cx = Float.parseFloat(parts[0]);
                        br.cy = Float.parseFloat(parts[1]);
                        br.poly = new float[parts.length - 2];
                        for (int k = 2; k < parts.length; k++) br.poly[k - 2] = Float.parseFloat(parts[k]);
                    } else if (parts.length >= 4) {
                        br.cx = Float.parseFloat(parts[0]);
                        br.cy = Float.parseFloat(parts[1]);
                        br.w = Float.parseFloat(parts[2]);
                        br.h = Float.parseFloat(parts[3]);
                    }
                    md.bounds.add(br);
                }
                for (int g = 0; g < 3; g++) {
                    int gc = in.readInt();
                    for (int i = 0; i < gc; i++) {
                        in.readFloat(); in.readFloat();
                        int ic = in.readInt();
                        for (int j = 0; j < ic; j++) {
                            in.readUTF(); in.readFloat(); in.readFloat();
                            in.readInt(); in.readInt(); in.readBoolean();
                            in.readFloat(); in.readBoolean();
                        }
                    }
                }
                int dc = in.readByte();
                for (int i = 0; i < dc; i++) {
                    int n = in.readByte();
                    for (int j = 0; j < n; j++) { in.readInt(); in.readFloat(); in.readFloat(); }
                }
                int pc = in.readByte();
                for (int i = 0; i < pc; i++) {
                    in.readUTF(); in.readByte(); in.readByte(); in.readFloat(); in.readFloat();
                }
                MAPS.put(md.id, md);
            }
            int mobCount = in.readInt();
            for (int i = 0; i < mobCount; i++) {
                MobTemplateDef mb = new MobTemplateDef();
                mb.id = in.readInt();
                mb.name = in.readUTF();
                mb.moveType = in.readInt();
                mb.wanderRange = in.readInt();
                mb.bodySize = in.readInt();
                in.readInt(); in.readInt();
                int vc = in.readByte();
                for (int j = 0; j < vc; j++) {
                    MobVariant v = new MobVariant();
                    v.id = (byte) in.readInt();
                    v.name = in.readUTF();
                    v.animId = in.readInt();
                    v.moveSpeed = in.readInt();
                    in.readInt();
                    in.readByte();
                    mb.variants.add(v);
                }
                MOBS.put(mb.id, mb);
            }
            int effCount = in.readInt();
            for (int i = 0; i < effCount; i++) {
                in.readInt(); in.readInt(); in.readInt();
                int n = in.readByte();
                for (int j = 0; j < n; j++) in.readInt();
            }
            int npcCount = in.readInt();
            for (int i = 0; i < npcCount; i++) {
                NpcTemplateDef npc = new NpcTemplateDef();
                npc.id = in.readInt();
                npc.name = in.readUTF();
                int fn = in.readByte();
                int lastFrame = 0;
                for (int j = 0; j < fn; j++) {
                    String fs = in.readUTF();
                    try {
                        int parsed = Integer.parseInt(fs.trim());
                        if (j == 0) npc.avatarFrame = parsed;
                        lastFrame = parsed;
                    } catch (Exception ignored) {}
                }
                // HD dialogue portrait is stored right at lastFrame + 1 for humanoid NPCs (1..19, 25..38 except #32)!
                if (npc.id == 32) {
                    npc.portraitFrame = 303200;
                } else if (lastFrame > 0 && (npc.id <= 19 || (npc.id >= 25 && npc.id <= 38) || npc.id >= 41)) {
                    npc.portraitFrame = lastFrame + 1;
                } else {
                    npc.portraitFrame = npc.avatarFrame;
                }
                in.readInt(); in.readInt(); in.readBoolean(); in.readBoolean();
                NPCS.put(npc.id, npc);
            }
        }
    }

    private static void loadCharacterVersion(Path p) throws Exception {
        VALID_CHAR_ANIMS.clear();
        try (DataInputStream in = new DataInputStream(new ByteArrayInputStream(Files.readAllBytes(p)))) {
            charVersion = in.readInt();
            int count = in.readInt();
            for (int i = 0; i < count; i++) {
                int id = in.readInt();
                VALID_CHAR_ANIMS.add(id);
                int cc = in.readByte();
                for (int j = 0; j < cc; j++) {
                    in.readUTF();
                    int fc = in.readByte();
                    for (int k = 0; k < fc; k++) in.readInt();
                }
            }
        }
    }

    private static void loadMobVersion(Path p) throws Exception {
        try (DataInputStream in = new DataInputStream(new ByteArrayInputStream(Files.readAllBytes(p)))) {
            mobVersion = in.readInt();
        }
    }

    public static void loadStudioOverrides(Path studioJsonPath) {
        studioClassSkills.clear();
        studioSkillCooldownOverride.clear();
        studioMapMobs.clear();
        studioMapNpcs.clear();
        studioSkillExtras.clear();
        studioBossSkillConfigs.clear();
        studioItemOptionConfigs.clear();
        studioBossOverrides.clear();
        studioDeletedBossIds.clear();
        studioShopPriceOverrides.clear();
        studioUnlockAllSkillsMax = false;
        studioUnlockAllMaps = false;
        studioCooldownScale = 1.0;
        studioExpMultiplier = 1.0;
        studioDropMultiplier = 1.0;
        if (studioJsonPath == null || !Files.exists(studioJsonPath)) return;
        try {
            String raw = Files.readString(studioJsonPath, StandardCharsets.UTF_8);
            com.badlogic.gdx.utils.JsonValue root = new com.badlogic.gdx.utils.JsonReader().parse(raw);
            if (root == null) return;
            studioUnlockAllSkillsMax = root.getBoolean("unlockAllSkillsMax", false);
            studioUnlockAllMaps = root.getBoolean("unlockAllMaps", false);
            studioCooldownScale = Math.max(0.05, root.getDouble("cooldownScale", 1.0));
            studioExpMultiplier = Math.max(0.1, root.getDouble("expMultiplier", 1.0));
            studioDropMultiplier = Math.max(0.1, root.getDouble("dropMultiplier", 1.0));
            com.badlogic.gdx.utils.JsonValue cs = root.get("classSkills");
            if (cs != null) {
                for (com.badlogic.gdx.utils.JsonValue entry = cs.child; entry != null; entry = entry.next) {
                    int cid = Integer.parseInt(entry.name);
                    List<Integer> sids = new ArrayList<>();
                    for (com.badlogic.gdx.utils.JsonValue v = entry.child; v != null; v = v.next) {
                        int sid = v.asInt();
                        if (!BossAiManager.isBossExclusiveSkill(sid)) {
                            sids.add(sid);
                        }
                    }
                    if (!sids.isEmpty()) studioClassSkills.put(cid, sids);
                }
            }
            com.badlogic.gdx.utils.JsonValue cd = root.get("skillCooldownMs");
            if (cd != null) {
                for (com.badlogic.gdx.utils.JsonValue entry = cd.child; entry != null; entry = entry.next) {
                    int sid = Integer.parseInt(entry.name);
                    int val = entry.asInt();
                    Map<Integer, Integer> lvMap = new HashMap<>();
                    lvMap.put(0, val);
                    studioSkillCooldownOverride.put(sid, lvMap);
                }
            }
            com.badlogic.gdx.utils.JsonValue mm = root.get("mapMobs");
            if (mm != null) {
                for (com.badlogic.gdx.utils.JsonValue entry = mm.child; entry != null; entry = entry.next) {
                    int mid = Integer.parseInt(entry.name);
                    List<WorldConfig.MobSpawnSpec> list = new ArrayList<>();
                    for (com.badlogic.gdx.utils.JsonValue item = entry.child; item != null; item = item.next) {
                        int tplId = item.getInt("mobTemplateId", item.getInt("templateId", 1));
                        MobTemplateDef tpl = MOBS.get(tplId);
                        if (tpl == null) continue;
                        WorldConfig.MobSpawnSpec sp = new WorldConfig.MobSpawnSpec();
                        sp.mobTemplateId = tplId;
                        byte reqVar = (byte) item.getInt("variantId", tpl.defaultVariantId());
                        sp.variantId = tpl.hasVariant(reqVar) ? reqVar : tpl.defaultVariantId();
                        sp.x = item.getFloat("x", 600f);
                        sp.y = item.getFloat("y", 400f);
                        sp.level = Math.max(1, Math.min(150, item.getInt("level", 1)));
                        sp.maxHp = item.getLong("maxHp", WorldConfig.computeStandardMobHp(tplId, sp.level));
                        list.add(sp);
                    }
                    studioMapMobs.put(mid, list);
                }
            }
            com.badlogic.gdx.utils.JsonValue mn = root.get("mapNpcs");
            if (mn != null) {
                for (com.badlogic.gdx.utils.JsonValue entry = mn.child; entry != null; entry = entry.next) {
                    int mid = Integer.parseInt(entry.name);
                    List<WorldConfig.NpcSpawnSpec> list = new ArrayList<>();
                    for (com.badlogic.gdx.utils.JsonValue item = entry.child; item != null; item = item.next) {
                        int npcId = item.getInt("npcTemplateId", item.getInt("templateId", 1));
                        if (!NPCS.containsKey(npcId)) continue;
                        WorldConfig.NpcSpawnSpec sp = new WorldConfig.NpcSpawnSpec();
                        sp.npcTemplateId = npcId;
                        boolean isTree = (npcId == 20 || npcId == 21 || npcId == 22);
                        sp.w = item.getFloat("w", isTree ? 90f : 64f);
                        sp.h = item.getFloat("h", isTree ? 180f : 92f);
                        sp.x = item.getFloat("x", 600f);
                        sp.y = item.getFloat("y", 400f);
                        list.add(sp);
                    }
                    studioMapNpcs.put(mid, list);
                }
            }
            com.badlogic.gdx.utils.JsonValue se = root.get("skillExtras");
            if (se != null) {
                for (com.badlogic.gdx.utils.JsonValue entry = se.child; entry != null; entry = entry.next) {
                    int sid = Integer.parseInt(entry.name);
                    Map<Integer, SkillExtraParam> lvMap = new HashMap<>();
                    for (com.badlogic.gdx.utils.JsonValue lvEntry = entry.child; lvEntry != null; lvEntry = lvEntry.next) {
                        int lv = Integer.parseInt(lvEntry.name);
                        SkillExtraParam ep = new SkillExtraParam();
                        ep.radiusPx = lvEntry.getFloat("radiusPx", -1f);
                        ep.durationSec = lvEntry.getFloat("durationSec", -1f);
                        ep.effectPercent = lvEntry.getFloat("effectPercent", -1f);
                        lvMap.put(lv, ep);
                    }
                    if (!lvMap.isEmpty()) studioSkillExtras.put(sid, lvMap);
                }
            }
            com.badlogic.gdx.utils.JsonValue bsc = root.get("bossSkillConfigs");
            if (bsc != null) {
                for (com.badlogic.gdx.utils.JsonValue entry = bsc.child; entry != null; entry = entry.next) {
                    try {
                        int sid = Integer.parseInt(entry.name);
                        BossSkillConfig def = defaultBossSkillConfig(sid);
                        BossSkillConfig cfg = new BossSkillConfig();
                        cfg.useRandomCd = entry.getBoolean("useRandomCd", def.useRandomCd);
                        cfg.cdSec = Math.max(0.2f, entry.getFloat("cdSec", def.cdSec));
                        cfg.minCdSec = Math.max(0.2f, entry.getFloat("minCdSec", def.minCdSec));
                        cfg.maxCdSec = Math.max(cfg.minCdSec, entry.getFloat("maxCdSec", def.maxCdSec));
                        cfg.durationSec = Math.max(0f, entry.getFloat("durationSec", def.durationSec));
                        studioBossSkillConfigs.put(sid, cfg);
                    } catch (Exception ignored) {}
                }
            }
            com.badlogic.gdx.utils.JsonValue ioc = root.get("itemOptionConfigs");
            if (ioc != null) {
                for (com.badlogic.gdx.utils.JsonValue entry = ioc.child; entry != null; entry = entry.next) {
                    try {
                        int iid = Integer.parseInt(entry.name);
                        List<int[]> opts = new ArrayList<>();
                        for (com.badlogic.gdx.utils.JsonValue o = entry.child; o != null; o = o.next) {
                            int oid = o.getInt("optId", 0);
                            int prm = o.getInt("param", 0);
                            if (oid > 0 && prm != 0) opts.add(new int[]{oid, prm});
                        }
                        if (!opts.isEmpty()) studioItemOptionConfigs.put(iid, opts);
                    } catch (Exception ignored) {}
                }
            }
            com.badlogic.gdx.utils.JsonValue spo = root.get("shopPriceOverrides");
            if (spo != null) {
                for (com.badlogic.gdx.utils.JsonValue entry = spo.child; entry != null; entry = entry.next) {
                    try {
                        int tid = Integer.parseInt(entry.name);
                        long gPrice = -1L, gemPrice = -1L;
                        if (entry.isArray() && entry.size >= 2) {
                            gPrice = entry.get(0).asLong();
                            gemPrice = entry.get(1).asLong();
                        } else if (entry.isObject()) {
                            gPrice = readOptionalLong(entry, "goldPrice", "gold", -1L);
                            gemPrice = readOptionalLong(entry, "gemPrice", "gem", -1L);
                        }
                        if (gPrice >= 0L || gemPrice >= 0L) {
                            studioShopPriceOverrides.put(tid, new long[]{gPrice >= 0L ? gPrice : -1L, gemPrice >= 0L ? gemPrice : -1L});
                        }
                    } catch (Exception ignored) {}
                }
            }
            com.badlogic.gdx.utils.JsonValue delBoss = root.get("deletedBossIds");
            if (delBoss != null) {
                for (com.badlogic.gdx.utils.JsonValue v = delBoss.child; v != null; v = v.next) {
                    studioDeletedBossIds.add(v.asInt());
                }
            }
            com.badlogic.gdx.utils.JsonValue bc = root.get("bossConfigs");
            if (bc != null) {
                for (com.badlogic.gdx.utils.JsonValue bNode = bc.child; bNode != null; bNode = bNode.next) {
                    int bid = bNode.getInt("id", bNode.name != null && bNode.name.matches("\\d+") ? Integer.parseInt(bNode.name) : 0);
                    if (bid <= 0) continue;
                    String bName = bNode.getString("displayName", bNode.getString("name", "Boss #" + bid));
                    int mobTpl = bNode.getInt("mobTemplateId", bNode.getInt("templateId", 109));
                    int mapId = bNode.getInt("mapId", 1);
                    float bx = bNode.getFloat("x", 3200f);
                    int blv = Math.max(1, bNode.getInt("level", 50));
                    long bdame = Math.max(10L, bNode.getLong("dame", 10_000L));
                    long bmaxHp = Math.max(100L, bNode.getLong("maxHp", 1_000_000L));
                    int brespawn = Math.max(1, bNode.getInt("respawnMinutes", 15));

                    int[][] rootDrops = parseBossDropsWithRates(
                        bNode.get("specialDropItems"),
                        bNode.get("specialDropRates") != null ? bNode.get("specialDropRates") : bNode.get("dropRates"),
                        new int[]{205, 102}, new int[0]
                    );
                    int[] drops = rootDrops[0];
                    int[] dropRates = rootDrops[1];
                    WorldConfig.WorldBossSpec spec = new WorldConfig.WorldBossSpec(
                        bid, mobTpl, bNode.getInt("nextFormTemplateId", 0), bName, mapId, bx, blv, bdame, bmaxHp, brespawn, drops
                    );
                    spec.specialDropRates = dropRates;
                    spec.charDataId = bNode.getInt("charDataId", 128);
                    spec.avatarIconId = bNode.getInt("avatarIconId", 10383);
                    spec.phase2CharDataId = bNode.getInt("phase2CharDataId", 0);
                    spec.phase2AvatarIconId = bNode.getInt("phase2AvatarIconId", spec.avatarIconId);
                    String sq = bNode.getString("squadKey", null);
                    if (sq != null && !sq.trim().isEmpty()) {
                        spec.squadKey = sq.trim();
                        spec.squadOrder = bNode.getInt("squadOrder", 0);
                    }
                    spec.summonCellJrAtHalfHp = bNode.getBoolean("summonCellJrAtHalfHp", false);
                    spec.immuneBeam = bNode.getBoolean("immuneBeam", false);
                    spec.absorbBeamPct = Math.max(0, bNode.getInt("absorbBeamPct", 0));
                    spec.maxDmgPctHp = Math.max(0.0, bNode.getDouble("maxDmgPctHp", 0.0));
                    spec.fixedDmgTaken = Math.max(0L, bNode.getLong("fixedDmgTaken", 0L));
                    spec.drainHpPct = Math.max(0, Math.min(95, bNode.getInt("drainHpPct", 0)));
                    spec.drainMinSec = Math.max(2, bNode.getInt("drainMinSec", 12));
                    spec.drainMaxSec = Math.max(spec.drainMinSec, bNode.getInt("drainMaxSec", 22));
                    spec.immuneCc = bNode.getBoolean("immuneCc", false);
                    spec.reflectDmgPct = Math.max(0, Math.min(200, bNode.getInt("reflectDmgPct", 0)));
                    spec.berserkHpPct = Math.max(0, Math.min(95, bNode.getInt("berserkHpPct", 0)));
                    spec.berserkBonusDmgPct = Math.max(5, bNode.getInt("berserkBonusDmgPct", 50));
                    spec.burnKiPct = Math.max(0, Math.min(100, bNode.getInt("burnKiPct", 0)));
                    spec.regenIdlePct = Math.max(0, Math.min(100, bNode.getInt("regenIdlePct", 0)));
                    spec.regenIdleEverySec = Math.max(1, bNode.getInt("regenIdleEverySec", 5));

                    int[] skillsArr = parseJsonIntArray(bNode.get("allowedSkills"), null);
                    if (skillsArr != null && skillsArr.length > 0) {
                        if (!bNode.getBoolean("v19Migrated", false) && skillsArr.length == 17) {
                            int[] ext = Arrays.copyOf(skillsArr, 19);
                            ext[17] = 48;
                            ext[18] = 49;
                            skillsArr = ext;
                        }
                        spec.allowedSkills = skillsArr;
                    }

                    com.badlogic.gdx.utils.JsonValue locsNode = bNode.get("spawnLocations");
                    if (locsNode != null && locsNode.child != null) {
                        spec.spawnLocations.clear();
                        for (com.badlogic.gdx.utils.JsonValue ln = locsNode.child; ln != null; ln = ln.next) {
                            int lm = ln.getInt("mapId", mapId);
                            float lx = ln.getFloat("x", bx);
                            spec.spawnLocations.add(new WorldConfig.SpawnLocation(lm, lx));
                        }
                        if (!spec.spawnLocations.isEmpty()) {
                            spec.mapId = spec.spawnLocations.get(0).mapId;
                            spec.x = spec.spawnLocations.get(0).x;
                        }
                    }

                    com.badlogic.gdx.utils.JsonValue phNode = bNode.get("phases");
                    if (phNode != null && phNode.child != null) {
                        spec.phases.clear();
                        for (com.badlogic.gdx.utils.JsonValue pn = phNode.child; pn != null; pn = pn.next) {
                            int[][] phDrops = parseBossDropsWithRates(pn.get("dropItems"), pn.get("dropRates"), drops, dropRates);
                            WorldConfig.BossPhaseSpec ps = new WorldConfig.BossPhaseSpec(
                                pn.getString("displayName", bName),
                                pn.getInt("charDataId", spec.charDataId),
                                pn.getInt("avatarIconId", spec.avatarIconId),
                                pn.getInt("mobTemplateId", spec.mobTemplateId),
                                Math.max(10L, pn.getLong("dame", spec.dame)),
                                Math.max(100L, pn.getLong("maxHp", spec.maxHp)),
                                phDrops[0]
                            );
                            ps.dropRates = phDrops[1];
                            ps.armor = Math.max(0L, pn.getLong("armor", 0L));
                            spec.phases.add(ps);
                        }
                        if (!spec.phases.isEmpty()) {
                            WorldConfig.BossPhaseSpec p0 = spec.phases.get(0);
                            spec.displayName = p0.displayName;
                            spec.charDataId = p0.charDataId;
                            spec.avatarIconId = p0.avatarIconId;
                            spec.dame = p0.dame;
                            spec.maxHp = p0.maxHp;
                            spec.specialDropItems = p0.dropItems;
                            spec.specialDropRates = p0.dropRates;
                        }
                    }
                    studioBossOverrides.put(bid, spec);
                }
            }
        } catch (Exception e) {
            System.err.println("[DataMain] Warning reading studio-overrides.json: " + e.getMessage());
        }
    }

    private static long readOptionalLong(com.badlogic.gdx.utils.JsonValue obj, String k1, String k2, long def) {
        com.badlogic.gdx.utils.JsonValue c = obj.get(k1);
        if ((c == null || c.isNull()) && k2 != null) c = obj.get(k2);
        return (c == null || c.isNull()) ? def : c.asLong();
    }

    private static int[][] parseBossDropsWithRates(com.badlogic.gdx.utils.JsonValue itemsNode, com.badlogic.gdx.utils.JsonValue ratesNode, int[] fbItems, int[] fbRates) {
        int[] parsedRates = parseJsonIntArray(ratesNode, null);
        if (itemsNode == null) {
            int[] outItems = fbItems != null ? fbItems : new int[0];
            int[] outRates = new int[outItems.length];
            for (int i = 0; i < outItems.length; i++) {
                int r = (parsedRates != null && i < parsedRates.length) ? parsedRates[i]
                    : ((fbRates != null && i < fbRates.length) ? fbRates[i] : 0);
                outRates[i] = Math.max(0, Math.min(100, r));
            }
            return new int[][]{outItems, outRates};
        }
        List<Integer> ids = new ArrayList<>();
        List<Integer> rates = new ArrayList<>();
        for (com.badlogic.gdx.utils.JsonValue v = itemsNode.child; v != null; v = v.next) {
            int id = 0, rate = 0;
            try {
                if (v.isString()) {
                    String s = v.asString().trim();
                    int sep = s.indexOf(':');
                    id = Integer.parseInt((sep >= 0 ? s.substring(0, sep) : s).trim());
                    if (sep >= 0) rate = Integer.parseInt(s.substring(sep + 1).trim());
                } else if (v.isObject()) {
                    id = v.getInt("id", v.getInt("itemId", 0));
                    rate = v.getInt("rate", 0);
                } else {
                    id = v.asInt();
                }
            } catch (Exception ignored) {}
            if (id > 0) {
                ids.add(id);
                rates.add(Math.max(0, Math.min(100, rate)));
            }
        }
        if (ids.isEmpty()) {
            int[] outItems = fbItems != null ? fbItems : new int[0];
            int[] outRates = new int[outItems.length];
            for (int i = 0; i < outItems.length; i++) {
                int r = (parsedRates != null && i < parsedRates.length) ? parsedRates[i]
                    : ((fbRates != null && i < fbRates.length) ? fbRates[i] : 0);
                outRates[i] = Math.max(0, Math.min(100, r));
            }
            return new int[][]{outItems, outRates};
        }
        int[] outItems = new int[ids.size()];
        int[] outRates = new int[ids.size()];
        for (int i = 0; i < ids.size(); i++) {
            outItems[i] = ids.get(i);
            int r = rates.get(i);
            if (r == 0 && parsedRates != null && i < parsedRates.length) r = Math.max(0, Math.min(100, parsedRates[i]));
            outRates[i] = r;
        }
        return new int[][]{outItems, outRates};
    }

    private static int[] parseJsonIntArray(com.badlogic.gdx.utils.JsonValue arrNode, int[] fallback) {
        if (arrNode == null) return fallback;
        List<Integer> tmp = new ArrayList<>();
        for (com.badlogic.gdx.utils.JsonValue v = arrNode.child; v != null; v = v.next) {
            tmp.add(v.asInt());
        }
        if (tmp.isEmpty()) return fallback != null ? fallback : new int[0];
        int[] out = new int[tmp.size()];
        for (int i = 0; i < tmp.size(); i++) out[i] = tmp.get(i);
        return out;
    }

    public static long expForLevel(int level) {
        if (LEVEL_EXP.isEmpty()) return 1500L * level;
        int idx = Math.max(0, Math.min(level - 1, LEVEL_EXP.size() - 1));
        return Math.max(1500L, LEVEL_EXP.get(idx));
    }

    public static int getEffectiveCooldownMs(int skillId, int level) {
        SkillTemplateDef st = SKILLS.get(skillId);
        int base = 500;
        if (st != null) {
            SkillLevelDef lv = st.getLevel(Math.max(1, level));
            if (lv != null) base = lv.cooldownMs;
        }
        Map<Integer, Integer> ov = studioSkillCooldownOverride.get(skillId);
        if (ov != null && ov.containsKey(0)) {
            base = ov.get(0);
        }
        return Math.max(200, (int) Math.round(base * studioCooldownScale));
    }
}
