package tlr.server;

import com.sun.net.httpserver.HttpExchange;

import java.io.IOException;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.*;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Xuất metadata cho Web Studio (/api/studio-meta) & xử lý tỷ lệ rơi vật phẩm Boss riêng (<= 400 dòng).
 */
public final class StudioDataExportService {
    private StudioDataExportService() {}

    static boolean isEquipItemType(int type) {
        return (type >= 1 && type <= 6) || type == 17 || type == 27 || type == 34 || type == 48 || TitleWingEquipManager.isAllowedType(type);
    }

    static String q(String s) {
        if (s == null) return "\"\"";
        StringBuilder sb = new StringBuilder(s.length() + 4);
        sb.append('"');
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            switch (c) {
                case '"': sb.append("\\\""); break;
                case '\\': sb.append("\\\\"); break;
                case '\n': sb.append("\\n"); break;
                case '\r': sb.append("\\r"); break;
                case '\t': sb.append("\\t"); break;
                default:
                    if (c < 0x20) sb.append(String.format(Locale.ROOT, "\\u%04x", (int) c));
                    else sb.append(c);
            }
        }
        return sb.append('"').toString();
    }

    public static void handleStudioMeta(HttpExchange ex) throws IOException {
        TlrServerMain.addCors(ex);
        if ("OPTIONS".equalsIgnoreCase(ex.getRequestMethod())) {
            ex.sendResponseHeaders(204, -1);
            ex.close();
            return;
        }
        TlrServerMain.sendJson(ex, 200, buildStudioMetaJson());
    }

    public static String buildStudioMetaJson() {
        StringBuilder sb = new StringBuilder(65536);
        sb.append("{\"ok\":true,\"featureFlags\":{");
        boolean firstFlag = true;
        for (Field f : FeatureFlags.class.getDeclaredFields()) {
            int mod = f.getModifiers();
            if (Modifier.isPublic(mod) && Modifier.isStatic(mod)
                    && f.getType() == boolean.class && f.getName().startsWith("ENABLE_")) {
                try {
                    if (!firstFlag) sb.append(',');
                    firstFlag = false;
                    sb.append(q(f.getName())).append(':').append(f.getBoolean(null));
                } catch (IllegalAccessException ignored) {}
            }
        }

        sb.append("},\"playerSkillIds\":[");
        Set<Integer> playerSkills = new LinkedHashSet<>();
        for (int cls = 1; cls <= 5; cls++) {
            for (int sid : WorldConfig.canonicalSkillsForClass(cls)) {
                if (!BossRuntime.isBossExclusiveSkill(sid) && !WorldConfig.isDeprecatedPlayerSkill(sid)) {
                    playerSkills.add(sid);
                }
            }
        }
        boolean firstSk = true;
        for (int sid : playerSkills) {
            if (!firstSk) sb.append(',');
            firstSk = false;
            sb.append(sid);
        }

        sb.append("],\"costumeToChar\":{");
        boolean firstCostume = true;
        for (DataMain.ItemTemplateDef it : DataMain.ITEMS.values()) {
            if (it == null || it.type != 6) continue;
            int charDataId = WorldConfig.mapCostumeToCharData(it.id);
            if (charDataId > 0) {
                if (!firstCostume) sb.append(',');
                firstCostume = false;
                sb.append('"').append(it.id).append("\":").append(charDataId);
            }
        }

        sb.append("},\"itemDefaults\":{");
        boolean firstItem = true;
        for (DataMain.ItemTemplateDef tpl : DataMain.ITEMS.values()) {
            if (tpl == null) continue;
            if (!firstItem) sb.append(',');
            firstItem = false;
            boolean isEquip = isEquipItemType(tpl.type);
            boolean tradeLocked = ItemTradePolicy.isNonTradable(tpl.id);
            List<int[]> opts = resolveItemDefaultOptions(tpl, isEquip);
            sb.append('"').append(tpl.id).append("\":{\"id\":").append(tpl.id)
              .append(",\"name\":").append(q(tpl.name))
              .append(",\"type\":").append(tpl.type)
              .append(",\"isEquip\":").append(isEquip)
              .append(",\"tradeLocked\":").append(tradeLocked)
              .append(",\"options\":[");
            for (int i = 0; i < opts.size(); i++) {
                if (i > 0) sb.append(',');
                int[] op = opts.get(i);
                sb.append("{\"optId\":").append(op[0]).append(",\"param\":").append(op[1]).append('}');
            }
            sb.append("]}");
        }

        sb.append("},\"shopCatalog\":[");
        appendShopCatalogJson(sb);
        sb.append("]}");
        return sb.toString();
    }

    private static List<int[]> resolveItemDefaultOptions(DataMain.ItemTemplateDef tpl, boolean isEquip) {
        List<int[]> out = new ArrayList<>();
        if (isEquip) {
            PlayerAccount.ItemInst inst = PlayerAccount.createStandardEquipItem(tpl.id);
            if (TitleWingEquipManager.isAllowedTemplateId(tpl.id)) {
                TitleWingEquipManager.populatePreviewOptions(inst);
            }
            for (PlayerAccount.ItemOpt op : inst.options) {
                if (op != null && op.id > 0) out.add(new int[]{op.id, op.param});
            }
            return out;
        }
        List<int[]> custom = DataMain.studioItemOptionConfigs.get(tpl.id);
        if (custom != null && !custom.isEmpty()) {
            for (int[] pair : custom) {
                if (pair != null && pair.length >= 2 && pair[0] > 0) out.add(new int[]{pair[0], pair[1]});
            }
            return out;
        }
        int stoneColor = ForgeConfig.getStoneColor(tpl.id);
        int stoneLv = ForgeConfig.getStoneLevel(tpl.id);
        if (stoneColor >= 0 && stoneLv > 0) {
            int[] stat = ForgeConfig.getStoneStat(stoneColor, stoneLv);
            if (stat != null) {
                out.add(new int[]{stat[0], stoneColor >= 3 ? 1 : stat[1]});
            }
            return out;
        }
        int[] starOpt = resolveStarSocketOption(tpl.id);
        if (starOpt != null) out.add(starOpt);
        return out;
    }

    private static int[] resolveStarSocketOption(int id) {
        switch (id) {
            case ForgeConfig.SOUL_REFLECT:      return new int[]{23, 5};
            case ForgeConfig.SOUL_EXP:          return new int[]{117, 5};
            case ForgeConfig.SOUL_LEECH_KI:     return new int[]{25, 5};
            case ForgeConfig.SOUL_LEECH_HP:     return new int[]{24, 5};
            case ForgeConfig.SOUL_GOLD:         return new int[]{118, 5};
            case ForgeConfig.SOUL_PIERCE_MELEE: return new int[]{119, 5};
            case ForgeConfig.SOUL_PIERCE_KI:    return new int[]{120, 5};
            case ForgeConfig.DRAGON_BALL_1:     return new int[]{88, 2};
            case ForgeConfig.DRAGON_BALL_2:     return new int[]{123, 2};
            case ForgeConfig.DRAGON_BALL_3:     return new int[]{43, 3};
            case ForgeConfig.DRAGON_BALL_4:     return new int[]{122, 5};
            case ForgeConfig.DRAGON_BALL_5:     return new int[]{121, 5};
            case ForgeConfig.DRAGON_BALL_6:     return new int[]{42, 5};
            case ForgeConfig.DRAGON_BALL_7:     return new int[]{41, 5};
            default: return null;
        }
    }

    private static void appendShopCatalogJson(StringBuilder sb) {
        Set<Integer> npcShopIds = new HashSet<>();
        for (PlayerAccount.ItemInst it : ExtendedEquipManager.buildShopCostumes()) npcShopIds.add(it.templateId);
        for (PlayerAccount.ItemInst it : ExtendedEquipManager.buildShopMountsAndAccs()) npcShopIds.add(it.templateId);
        for (PlayerAccount.ItemInst it : TitleWingEquipManager.buildShopItems()) npcShopIds.add(it.templateId);
        for (int id : new int[]{219, 221, 220, 432, 433, 434, 435, 436, 374, 373, 176, 458, 189, 190, 191, 192, 193, 224, 235, 239, 448, 516, 517, 518, 519, 520, 521}) {
            npcShopIds.add(id);
        }

        List<Integer> orderedIds = new ArrayList<>();
        Map<Integer, String> categories = new HashMap<>();
        List<DataMain.ItemTemplateDef> mainGear = new ArrayList<>();
        for (DataMain.ItemTemplateDef it : DataMain.ITEMS.values()) {
            if (it != null && it.type >= 1 && it.type <= 4) mainGear.add(it);
        }
        mainGear.sort(Comparator.comparingInt((DataMain.ItemTemplateDef a) -> a.levelReq)
            .thenComparingInt(a -> a.classId).thenComparingInt(a -> a.type));
        for (DataMain.ItemTemplateDef it : mainGear) {
            orderedIds.add(it.id);
            categories.put(it.id, "gear");
            npcShopIds.add(it.id);
        }
        addCatalogGroup(orderedIds, categories, "coat", 432, 433, 434, 435, 436);
        addCatalogGroup(orderedIds, categories, "training", 219, 221, 220);
        for (DataMain.ItemTemplateDef it : DataMain.ITEMS.values()) {
            if (it != null && it.type == 6 && !categories.containsKey(it.id)) {
                orderedIds.add(it.id);
                categories.put(it.id, "costume");
            }
        }
        addCatalogGroup(orderedIds, categories, "accessory", 248, 249, 274, 309);
        addCatalogGroup(orderedIds, categories, "mount", 213, 179, 217, 272, 446, 451, 266, 452, 453);
        addCatalogGroup(orderedIds, categories, "title_wing", TitleWingEquipManager.ALL_ITEM_IDS);
        addCatalogGroup(orderedIds, categories, "charm", CharmShopManager.ALL_CHARM_IDS);
        addCatalogGroup(orderedIds, categories, "privilege", 374, 373, 176, 458);
        addCatalogGroup(orderedIds, categories, "pet_card", 516, 517, 518, 519, 520, 521);
        addCatalogGroup(orderedIds, categories, "support", 189, 190, 191, 192, 193, 224, 235);
        addCatalogGroup(orderedIds, categories, "forge", 239, 448);

        boolean first = true;
        for (int id : orderedIds) {
            DataMain.ItemTemplateDef tpl = DataMain.ITEMS.get(id);
            if (tpl == null) continue;
            if (!first) sb.append(',');
            first = false;
            boolean nonRegularShop = (TitleWingEquipManager.isAllowedTemplateId(id) && !TitleWingEquipManager.isShopItemId(id))
                || CharmShopManager.isCharmItemId(id);
            boolean isGem = nonRegularShop || ShopManager.isBaseGemShopItem(id);
            int curId = isGem ? 174 : 170;
            int price = nonRegularShop ? 0 : (int) Math.min(Integer.MAX_VALUE, ShopManager.getBaseItemShopPrice(id, curId));
            long[] ov = DataMain.studioShopPriceOverrides.get(id);
            boolean effGem = nonRegularShop || ShopManager.isGemShopItem(id);
            int goldPrice = (ov != null && ov.length >= 2 && ov[0] >= 0L) ? (int) Math.min(Integer.MAX_VALUE, ov[0]) : (effGem ? 0 : price);
            int gemPrice = (ov != null && ov.length >= 2 && ov[1] >= 0L) ? (int) Math.min(Integer.MAX_VALUE, ov[1]) : (effGem ? price : 0);
            sb.append("{\"id\":").append(id)
              .append(",\"name\":").append(q(tpl.name))
              .append(",\"type\":").append(tpl.type)
              .append(",\"classId\":").append(tpl.classId)
              .append(",\"levelReq\":").append(tpl.levelReq)
              .append(",\"category\":").append(q(categories.getOrDefault(id, "other")))
              .append(",\"currency\":").append(isGem ? "\"gem\"" : "\"gold\"")
              .append(",\"currencyId\":").append(curId)
              .append(",\"price\":").append(price)
              .append(",\"baseGold\":").append(isGem ? -1 : price)
              .append(",\"baseGem\":").append(isGem ? price : -1)
              .append(",\"goldPrice\":").append(goldPrice)
              .append(",\"gemPrice\":").append(gemPrice)
              .append(",\"tradeLocked\":").append(ItemTradePolicy.isNonTradable(id))
              .append(",\"inNpcShop\":").append(npcShopIds.contains(id))
              .append('}');
        }
    }

    private static void addCatalogGroup(List<Integer> orderedIds, Map<Integer, String> categories, String cat, int... ids) {
        for (int id : ids) {
            if (!categories.containsKey(id) && DataMain.ITEMS.containsKey(id)) {
                orderedIds.add(id);
                categories.put(id, cat);
            }
        }
    }

    /**
     * Roll các món Boss có tỷ lệ % độc lập (dropRates[i] > 0, nhân dMult kẹp 100%, loại trừ #337 khi Broly Vampa P3 đã roll),
     * đồng thời trả về mảng pool còn lại cho những món có rate == 0 để giữ nguyên logic pool 25% cũ.
     */
    static int[] spawnBossCustomRateDrops(
        GameWorld.ZoneInstance z, List<GameWorld.GroundDrop> spawned, PlayerAccount killer,
        GameWorld.LiveMob m, double dMult, float dropX, float dropY, long now, ThreadLocalRandom rng
    ) {
        if (m == null || m.bossSpecialDrops == null || m.bossSpecialDrops.length == 0) return null;
        boolean brolyVampaP3 = MobDropPickupManager.isBrolyVampaP3Drop(m);
        int[] rates = m.bossSpecialDropRates;
        List<Integer> pool = new ArrayList<>();
        int spawnIdx = 0;

        for (int i = 0; i < m.bossSpecialDrops.length; i++) {
            int itemId = m.bossSpecialDrops[i];
            if (itemId <= 0) continue;
            if (itemId == 337 && brolyVampaP3) continue;
            int rate = (rates != null && i < rates.length) ? rates[i] : 0;
            if (rate > 0) {
                double effPct = Math.min(100.0, rate * Math.max(0.0, dMult));
                if ((effPct >= 100.0 || rng.nextDouble() * 100.0 < effPct) && DataMain.ITEMS.containsKey(itemId)) {
                    float sx = dropX - 60f + ((spawnIdx % 5) - 2) * 24f;
                    GameWorld.GroundDrop sd = MobDropPickupManager.addDrop(z, spawned, itemId, 1, 0L, sx, dropY, killer.playerId, now);
                    DataMain.ItemTemplateDef stpl = DataMain.ITEMS.get(itemId);
                    if (stpl != null && stpl.type >= 1 && stpl.type <= 4) {
                        sd.equipQuality = MobDropPickupManager.rollDroppedEquipQuality(m.variantId, true, rng.nextInt(100));
                    }
                    spawnIdx++;
                }
            } else {
                pool.add(itemId);
            }
        }
        if (pool.isEmpty()) return new int[0];
        int[] out = new int[pool.size()];
        for (int i = 0; i < pool.size(); i++) out[i] = pool.get(i);
        return out;
    }
}
