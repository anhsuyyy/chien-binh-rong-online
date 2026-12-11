package tlr.server;

import com.badlogic.gdx.utils.JsonReader;
import com.badlogic.gdx.utils.JsonValue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.*;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Smoke test kiểm chứng Cụm 1 Web Studio:
 *  - /api/studio-meta (488 itemDefaults, option thật, costumeToChar, featureFlags, shopCatalog, 27 playerSkillIds)
 *  - Boss armor, dropRates ("id:rate" & mảng song song), giảm sát thương theo giáp & drop 100%/0%/#337
 *  - StudioAccountApiHandler (5 chỉ số, mapId, petEdit, addItems type 27/34 & custom options/tradeLocked).
 */
public final class WebStudioSmokeTest {
    private static int checks = 0;

    private WebStudioSmokeTest() {}

    private static void check(boolean cond, String msg) {
        if (!cond) throw new IllegalStateException("WEB_STUDIO_SMOKE_FAIL: " + msg);
        checks++;
    }

    public static int runAll() throws Exception {
        checks = 0;
        Path dataDir = Files.isDirectory(Paths.get("Server/data/versions"))
            ? Paths.get("Server/data")
            : Paths.get("data");
        Path versionsDir = dataDir.resolve("versions");
        Path studioJson = dataDir.resolve("studio-overrides.json");
        if (DataMain.ITEMS.isEmpty()) {
            DataMain.loadAll(versionsDir, studioJson);
            WorldConfig.buildWorld();
        }

        verifyStudioMetaJson();
        verifyItemLockedJsonRoundTrip();
        verifyBossOverridesArmorAndDrops(studioJson);
        verifyBossArmorDamageAndCustomDrops();
        verifyAccountHotReloadApi();
        return checks;
    }

    private static void verifyItemLockedJsonRoundTrip() {
        PlayerAccount.ItemInst[] src = new PlayerAccount.ItemInst[2];
        src[0] = new PlayerAccount.ItemInst(1, 1);
        src[0].locked = true;
        src[1] = new PlayerAccount.ItemInst(2, 1);
        src[1].locked = false;
        String raw = PlayerAccount.itemsToJson(src);
        check(raw.contains("\"locked\":true"), "itemsToJson phải ghi \"locked\":true khi ItemInst.locked=true");
        PlayerAccount.ItemInst[] dst = new PlayerAccount.ItemInst[2];
        PlayerAccount.readItemsJson(new JsonReader().parse(raw), dst);
        check(dst[0] != null && dst[0].locked && ItemTradePolicy.isNonTradable(dst[0]),
            "readItemsJson phải khôi phục ItemInst.locked=true");
        check(dst[1] != null && !dst[1].locked && !ItemTradePolicy.isNonTradable(dst[1]),
            "Item thường locked=false không được tự thành khóa giao dịch");
    }

    private static void verifyStudioMetaJson() {
        String raw = StudioDataExportService.buildStudioMetaJson();
        JsonValue root = new JsonReader().parse(raw);
        check(root != null && root.getBoolean("ok", false), "studio-meta phải trả ok=true");

        JsonValue flags = root.get("featureFlags");
        check(flags != null && flags.has("ENABLE_PETS") && flags.has("ENABLE_FORGE") && flags.has("ENABLE_WORLD_BOSSES"),
            "featureFlags thiếu các cờ ENABLE_*");
        check(flags.getBoolean("ENABLE_PETS", false) == FeatureFlags.ENABLE_PETS
            && flags.getBoolean("ENABLE_DOANH_TRAI", true) == FeatureFlags.ENABLE_DOANH_TRAI,
            "featureFlags không khớp FeatureFlags.java");

        JsonValue skills = root.get("playerSkillIds");
        check(skills != null && skills.size == 27, "playerSkillIds phải có đúng 27 chiêu (got " + (skills != null ? skills.size : -1) + ")");
        for (JsonValue v = skills.child; v != null; v = v.next) {
            int sid = v.asInt();
            check(!WorldConfig.isDeprecatedPlayerSkill(sid) && !BossRuntime.isBossExclusiveSkill(sid),
                "playerSkillIds không được chứa #4/#24/#27 hoặc skill Boss: " + sid);
        }

        JsonValue c2c = root.get("costumeToChar");
        check(c2c != null && c2c.getInt("465", 0) == 134 && c2c.getInt("466", 0) == 135 && c2c.getInt("310", 0) == 178
            && c2c.getInt("311", 0) == 179 && c2c.getInt("312", 0) == 180 && c2c.getInt("485", 0) == 267 && c2c.getInt("486", 0) == 268
            && !c2c.has("155") && !c2c.has("156"), "costumeToChar sai mapping Broly/Jiren hoặc còn sót #155/#156");
        JsonValue items = root.get("itemDefaults");
        check(items != null && items.size == DataMain.ITEMS.size() && items.size >= 480,
            "itemDefaults phải đủ tất cả item (" + (items != null ? items.size : -1) + "/" + DataMain.ITEMS.size() + ")");
        assertItemOpt(items, "1", true, false, 15, 30); assertItemOpt(items, "3", true, false, 13, 45);
        assertItemOpt(items, "465", true, true, 41, 22); assertItemOpt(items, "310", true, true, 41, 28);
        assertItemOpt(items, "248", true, true, 83, 2);     // Phụ kiện Kính mắt quy lão
        assertItemOpt(items, "213", true, true, 19, 5);     // Ván bay Cân đẩu vân +5
        assertItemOpt(items, "213", true, true, 27, 5);
        assertItemOpt(items, "453", true, true, 19, 15);    // Frieza Pod trắng +15
        assertItemOpt(items, "453", true, true, 20, 1200);
        assertItemOpt(items, "219", true, true, 59, 10);    // Giáp LT 10%
        assertItemOpt(items, "432", true, true, 11, 6000);  // Áo khoác mùa đông
        assertItemOpt(items, "117", false, false, 110, 1);  // Đá xanh lá C1
        assertItemOpt(items, "145", false, false, 11, 1000);// Đá đỏ C1
        assertItemOpt(items, "104", false, false, 117, 5);  // Linh hồn luyện tập

        JsonValue item458 = items.get("458");
        check(item458 != null && item458.getBoolean("isEquip", false) && item458.getBoolean("tradeLocked", false)
            && item458.get("options") != null, "#458 phải là isEquip=true & tradeLocked=true");

        JsonValue catalog = root.get("shopCatalog");
        check(catalog != null && catalog.size >= 50, "shopCatalog thiếu danh sách cửa hàng");
        boolean found374 = false, found373 = false, found248 = false, found453 = false, found219 = false;
        for (JsonValue c = catalog.child; c != null; c = c.next) {
            int cid = c.getInt("id", 0);
            if (cid == 374) {
                found374 = true;
                check(c.getInt("gemPrice", 0) == 1000 && c.getBoolean("tradeLocked", false), "#374 Potara phải giá 1,000 Ngọc & tradeLocked");
            } else if (cid == 373) {
                found373 = true;
                check(c.getInt("goldPrice", 0) == 1000 && !c.getBoolean("tradeLocked", true), "#373 Táo xanh phải giá 1,000 Vàng & tự do GD");
            } else if (cid == 248) {
                found248 = true;
                check(c.getInt("gemPrice", 0) == 60, "#248 phải giá 60 Ngọc");
            } else if (cid == 453) {
                found453 = true;
                check(c.getInt("gemPrice", 0) == 500, "#453 phải giá 500 Ngọc");
            } else if (cid == 219) {
                found219 = true;
                check(c.getInt("goldPrice", 0) == 1_000_000, "#219 Giáp LT phải giá 1,000,000 Vàng");
            }
        }
        check(found374 && found373 && found248 && found453 && found219, "shopCatalog thiếu #374/#373/#248/#453/#219");
    }

    private static void assertItemOpt(JsonValue items, String idKey, boolean expEquip, boolean expLocked, int optId, int param) {
        JsonValue item = items.get(idKey);
        check(item != null, "Thiếu itemDefaults #" + idKey);
        check(item.getBoolean("isEquip", !expEquip) == expEquip, "Sai isEquip ở #" + idKey);
        check(item.getBoolean("tradeLocked", !expLocked) == expLocked, "Sai tradeLocked ở #" + idKey);
        JsonValue opts = item.get("options");
        boolean hit = false;
        if (opts != null) {
            for (JsonValue o = opts.child; o != null; o = o.next) {
                if (o.getInt("optId", 0) == optId && o.getInt("param", 0) == param) { hit = true; break; }
            }
        }
        check(hit, "Thiếu option {optId:" + optId + ", param:" + param + "} ở #" + idKey);
    }

    private static void verifyBossOverridesArmorAndDrops(Path studioJson) throws Exception {
        Path tmp = Files.createTempFile("tlr_studio_smoke_", ".json");
        try {
            String mockJson = "{"
                + "\"shopPriceOverrides\":{\"248\":{\"goldPrice\":50000,\"gemPrice\":-1},\"219\":{\"goldPrice\":555000,\"gemPrice\":-1}},"
                + "\"bossConfigs\":{"
                + "\"1\":{\"id\":1,\"mobTemplateId\":38,\"displayName\":\"Nappa Test\",\"mapId\":15,\"x\":3850,\"level\":25,\"dame\":500,\"maxHp\":100000,"
                + "\"specialDropItems\":[310,\"205:50\",\"102:100\"],"
                + "\"phases\":[{\"displayName\":\"Nappa P1\",\"charDataId\":131,\"avatarIconId\":113100,\"mobTemplateId\":38,\"dame\":500,\"maxHp\":100000,\"armor\":1200,\"dropItems\":[310,\"205:50\",\"102:100\"]},"
                + "{\"displayName\":\"Nappa P2\",\"charDataId\":131,\"avatarIconId\":113100,\"mobTemplateId\":38,\"dame\":800,\"maxHp\":200000,\"armor\":2500,\"dropItems\":[205,102],\"dropRates\":[25,80]}]}"
                + "}}";
            Files.writeString(tmp, mockJson, StandardCharsets.UTF_8);
            DataMain.loadStudioOverrides(tmp);
            WorldConfig.buildWorld();

            check(!ShopManager.isGemShopItem(248) && ShopManager.getItemShopPrice(248, 170) == 50_000
                && ShopManager.isBaseGemShopItem(248) && ShopManager.getBaseItemShopPrice(248, 174) == 60L,
                "Override món Ngọc #248 sang Vàng phải giữ nguyên giá gốc 60 Ngọc");
            check(ShopManager.getItemShopPrice(219, 170) == 555_000
                && !ShopManager.isBaseGemShopItem(219) && ShopManager.getBaseItemShopPrice(219, 170) == 1_000_000L,
                "Shop price override #219 chưa có hiệu lực hoặc làm sai giá gốc");
            JsonValue ovCatalog = new JsonReader().parse(StudioDataExportService.buildStudioMetaJson()).get("shopCatalog");
            boolean checkedBase248 = false;
            for (JsonValue c = ovCatalog != null ? ovCatalog.child : null; c != null; c = c.next) {
                if (c.getInt("id", 0) == 248) {
                    checkedBase248 = "gem".equals(c.getString("currency", "")) && c.getInt("price", 0) == 60
                        && c.getInt("baseGold", 0) == -1 && c.getInt("baseGem", 0) == 60;
                    break;
                }
            }
            check(checkedBase248, "shopCatalog phải luôn xuất giá gốc 60 Ngọc cho #248 khi đang override sang Vàng");

            WorldConfig.WorldBossSpec b1 = DataMain.studioBossOverrides.get(1);
            check(b1 != null && b1.phases.size() == 2, "Không đọc được bossConfig override #1");
            WorldConfig.BossPhaseSpec p0 = b1.phases.get(0);
            WorldConfig.BossPhaseSpec p1 = b1.phases.get(1);
            check(p0.armor == 1200L && Arrays.equals(p0.dropItems, new int[]{310, 205, 102}) && Arrays.equals(p0.dropRates, new int[]{0, 50, 100}),
                "Sai parse phase 0 armor / id:rate");
            check(p1.armor == 2500L && Arrays.equals(p1.dropItems, new int[]{205, 102}) && Arrays.equals(p1.dropRates, new int[]{25, 80}),
                "Sai parse phase 1 armor / mảng dropRates song song");
            check(Arrays.equals(b1.specialDropRates, new int[]{0, 50, 100}), "spec.specialDropRates phải đồng bộ từ phase 0");

            BossAiManager.initBosses();
            BossAiManager.BossRuntime rt = BossAiManager.getRuntimeByWorldBossId(1);
            check(rt != null && rt.actor.defense == 1200L && Arrays.equals(rt.mob.bossSpecialDropRates, new int[]{0, 50, 100}),
                "BossSpawnSyncService phải gán actor.defense & bossSpecialDropRates từ Phase 0");

            String spawnsJson = TlrServerMain.buildWorldSpawnsJson();
            JsonValue sjv = new JsonReader().parse(spawnsJson);
            JsonValue bNode0 = sjv != null && sjv.get("bosses") != null ? sjv.get("bosses").child : null;
            check(bNode0 != null && bNode0.getBoolean("hasOverride", false) && bNode0.get("specialDropRates") != null
                && bNode0.get("phases").child.getLong("armor", 0L) == 1200L
                && bNode0.get("phases").child.get("dropRates") != null,
                "buildWorldSpawnsJson thiếu hasOverride / specialDropRates / armor / dropRates");
        } finally {
            Files.deleteIfExists(tmp);
            DataMain.loadStudioOverrides(studioJson);
            WorldConfig.buildWorld();
            BossAiManager.initBosses();
        }
    }

    private static void verifyBossArmorDamageAndCustomDrops() {
        long now = System.currentTimeMillis();
        BossAiManager.BossRuntime rt = BossAiManager.getRuntimeByWorldBossId(1);
        check(rt != null, "Thiếu Boss #1 để test armor");
        GameWorld.ZoneInstance z = GameWorld.getZone(rt.actor.mapId, rt.actor.zoneId);
        PlayerAccount atk = new PlayerAccount();
        atk.username = "__ws_atk__";
        atk.initCharacter("StudioAtk", 1);
        atk.playerId = 99401;
        atk.level = 60;
        atk.recalcStats(true);
        z.players.add(atk);

        long oldHp = rt.actor.hp, oldMax = rt.actor.maxHp, oldDef = rt.actor.defense, oldBlind = rt.actor.blindUntilMs;
        byte oldState = rt.state, oldPk = rt.actor.pkType;
        long oldShield = rt.shieldUntilMs;
        try {
            synchronized (BossAiManager.BOSS_LOCK) {
                rt.state = BossRuntime.STATE_ACTIVE;
                rt.actor.pkType = 3;
                rt.shieldUntilMs = 0L;
                rt.actor.blindUntilMs = now + 10_000L; // Khóa né 8% để test định lượng không bị RNG
                rt.actor.maxHp = 10_000_000L;
                rt.actor.hp = 10_000_000L;
                rt.actor.defense = 10_000L;
            }
            // Non-piercing: raw=40_000 -> /2=20_000 -> -bossDef(700) = 19_300 -> -armor(10_000) = 9_300
            long dealtArmor = BossAiManager.applyPlayerHitToBoss(z, atk, rt, 40_000L, false, 0, now, 1, false);
            atk.pierceMeleePct = 20;
            synchronized (BossAiManager.BOSS_LOCK) { rt.actor.hp = 10_000_000L; }
            long dealtPierce = BossAiManager.applyPlayerHitToBoss(z, atk, rt, 40_000L, false, 0, now, 1, false);
            atk.pierceMeleePct = 0;
            synchronized (BossAiManager.BOSS_LOCK) {
                rt.actor.hp = 10_000_000L;
                rt.actor.defense = 0L;
            }
            long dealtNoArmor = BossAiManager.applyPlayerHitToBoss(z, atk, rt, 40_000L, false, 0, now, 1, false);
            check(dealtArmor > 0L && dealtNoArmor - dealtArmor == 10_000L && dealtPierce > dealtArmor,
                "Giáp Phase 10,000 phải trừ đúng 10,000 sát thương & tôn trọng pierce (noArmor=" + dealtNoArmor + ", withArmor=" + dealtArmor + ", pierce20=" + dealtPierce + ")");

            // Piercing hit ignores armor & floor is >= 1L
            synchronized (BossAiManager.BOSS_LOCK) {
                rt.actor.hp = 10_000_000L;
                rt.actor.defense = 999_999L;
            }
            long minFloor = BossAiManager.applyPlayerHitToBoss(z, atk, rt, 40_000L, false, 0, now, 1, false);
            long pierceHit = BossAiManager.applyPlayerHitToBoss(z, atk, rt, 40_000L, true, 0, now, 1, false);
            check(minFloor == 1L && pierceHit == 40_000L, "Giáp quá cao phải chặn min 1 và isPiercing phải xuyên giáp");

            // Drop helper: 100% drops every time, 0% goes to pool, #337 excluded on Broly Vampa P3
            GameWorld.ZoneInstance zd = new GameWorld.ZoneInstance(4, (byte) 14);
            GameWorld.LiveMob fake = new GameWorld.LiveMob();
            fake.isWorldBoss = true;
            fake.bossDisplayName = "Broly Huyền Thoại Vampa";
            fake.bossSpecialDrops = new int[]{337, 102, 205};
            fake.bossSpecialDropRates = new int[]{100, 100, 0};
            List<GameWorld.GroundDrop> spawned = new ArrayList<>();
            int[] pool = StudioDataExportService.spawnBossCustomRateDrops(zd, spawned, atk, fake, 1.0, 500f, 300f, now, ThreadLocalRandom.current());
            check(Arrays.equals(pool, new int[]{205}), "Món rate=0 phải vào pool còn lại");
            check(spawned.size() == 1 && spawned.get(0).templateId == 102, "Món 100% (#102) phải rơi ngay và #337 phải bị loại trên Broly Vampa P3");
        } finally {
            z.players.remove(atk);
            synchronized (BossAiManager.BOSS_LOCK) {
                rt.actor.hp = oldHp;
                rt.actor.maxHp = oldMax;
                rt.actor.defense = oldDef;
                rt.actor.blindUntilMs = oldBlind;
                rt.state = oldState;
                rt.actor.pkType = oldPk;
                rt.shieldUntilMs = oldShield;
            }
        }
    }

    private static void verifyAccountHotReloadApi() {
        String key = "__ws_hot_reload_test__";
        PlayerAccount pl = new PlayerAccount();
        pl.username = key;
        pl.initCharacter("StudioUser", 1);
        pl.playerId = 99402;
        PlayerAccount.ACCOUNTS.put(key, pl);
        try {
            String payload = "{"
                + "\"username\":\"" + key + "\","
                + "\"level\":50,"
                + "\"allocHpPts\":5,\"allocKiPts\":5,\"allocSdPts\":5,\"allocDefPts\":7,\"allocCritPts\":3,"
                + "\"gold\":123456,\"gem\":789,\"mapId\":28,"
                + "\"petAction\":\"grantElite\","
                + "\"petEdit\":{\"name\":\"UubStudio\",\"level\":40,\"status\":1,\"allocHpPts\":10,\"allocKiPts\":10,\"allocSdPts\":10,\"allocDefPts\":8,\"allocCritPts\":5},"
                + "\"addItems\":[{\"id\":432},{\"id\":458,\"options\":[{\"optId\":43,\"param\":15}]},{\"id\":1,\"tradeLocked\":true,\"options\":[{\"optId\":13,\"param\":999}]},{\"id\":219,\"options\":[{\"optId\":59,\"param\":10},{\"optId\":60,\"param\":10},{\"optId\":38,\"param\":0}]}]"
                + "}";
            String resRaw = StudioAccountApiHandler.applyHotReloadBody(payload);
            JsonValue res = new JsonReader().parse(resRaw);
            check(res != null && res.getBoolean("ok", false), "hot-reload phải trả ok=true");
            JsonValue acc = res.get("account");
            check(acc != null && acc.getInt("allocDefPts", 0) == 7 && acc.getInt("mapId", 0) == 28
                && acc.getLong("gold", 0L) == 123456L && acc.getLong("gem", 0L) == 789L,
                "hot-reload sai allocDefPts / mapId / currencies");
            check(pl.allocDefPts == 7 && pl.nroDefg == (50 + 7) * 2 && pl.defense >= pl.nroDefg,
                "allocDefPts=7 ở Lv.50 phải cập nhật nroDefg=114 & defense");

            check(pl.pet != null && pl.pet.exists && pl.pet.isElite && "UubStudio".equals(pl.pet.name)
                && pl.pet.level == 40 && pl.pet.status == 1 && pl.pet.allocDefPts == 8 && pl.pet.allocCritPts == 5,
                "petEdit chưa cập nhật đủ 5 chỉ số & thông tin Đệ tử");

            check(pl.countItemInBag(432) == 1 && pl.countItemInBag(458) == 1 && pl.countItemInBag(1) == 1 && pl.countItemInBag(219) == 1,
                "addItems thiếu #432 / #458 / #1 / #219");
            PlayerAccount.ItemInst i458 = findBagItem(pl, 458);
            PlayerAccount.ItemInst i1 = findBagItem(pl, 1);
            PlayerAccount.ItemInst i219 = findBagItem(pl, 219);
            check(i458 != null && ForgeSystem.getOptParam(i458, 43) == 15 && ItemTradePolicy.isNonTradable(i458),
                "#458 custom options không khớp");
            check(i1 != null && ForgeSystem.getOptParam(i1, 13) == 999 && ItemTradePolicy.isNonTradable(i1),
                "#1 với custom option & tradeLocked=true phải được giữ nguyên");
            check(i219 != null && hasItemOpt(i219, 59, 10) && hasItemOpt(i219, 38, 0),
                "#219 Giáp LT phải giữ nguyên optId=38 param=0");

            for (int i = 0; i < pl.bagItems.length; i++) {
                if (pl.bagItems[i] == null) pl.bagItems[i] = new PlayerAccount.ItemInst(1, 1);
            }
            JsonValue fullRes = new JsonReader().parse(StudioAccountApiHandler.applyHotReloadBody(
                "{\"username\":\"" + key + "\",\"gold\":999999,\"addItems\":[{\"id\":1}]}"));
            check(fullRes != null && !fullRes.getBoolean("ok", true)
                && fullRes.getString("error", "").contains("40/40") && pl.gold == 123456L,
                "Khi hành trang đầy 40/40 phải trả ok=false (400) và không lưu nửa vời");

            pl.level = 50; pl.exp = 1234L;
            pl.pet.level = 40; pl.pet.exp = 321L;
            JsonValue keepExp = new JsonReader().parse(StudioAccountApiHandler.applyHotReloadBody(
                "{\"username\":\"" + key + "\",\"level\":50,\"gold\":222333,\"petEdit\":{\"level\":40}}"));
            check(keepExp != null && keepExp.getBoolean("ok", false) && pl.gold == 222333L
                && pl.exp == 1234L && pl.pet.exp == 321L,
                "Đổi vàng không đổi cấp phải giữ nguyên pl.exp=1234 và pet.exp=321");

            JsonValue lvChanged = new JsonReader().parse(StudioAccountApiHandler.applyHotReloadBody(
                "{\"username\":\"" + key + "\",\"level\":51,\"petEdit\":{\"level\":41}}"));
            check(lvChanged != null && lvChanged.getBoolean("ok", false) && pl.level == 51 && pl.exp == 0L
                && pl.pet.level == 41 && pl.pet.exp == 0L,
                "Đổi cấp thực sự (50->51, pet 40->41) phải reset EXP về 0");

            pl.level = 10; pl.allocHpPts = 0; pl.allocKiPts = 0; pl.allocSdPts = 0; pl.allocDefPts = 0; pl.allocCritPts = 0;
            pl.pet.level = 10; pl.pet.allocHpPts = 0; pl.pet.allocKiPts = 0; pl.pet.allocSdPts = 0; pl.pet.allocDefPts = 0; pl.pet.allocCritPts = 0;
            pl.gold = 777L;
            JsonValue overPlayer = new JsonReader().parse(StudioAccountApiHandler.applyHotReloadBody(
                "{\"username\":\"" + key + "\",\"level\":10,\"gold\":999,\"allocHpPts\":200,\"allocDefPts\":7}"));
            check(overPlayer != null && !overPlayer.getBoolean("ok", true)
                && overPlayer.getString("error", "").contains("107") && pl.gold == 777L && pl.allocHpPts == 0,
                "Vượt ngân sách điểm nhân vật Lv.10 (207/100) phải trả ok=false chứa 107 và không sửa dữ liệu");
            JsonValue overPet = new JsonReader().parse(StudioAccountApiHandler.applyHotReloadBody(
                "{\"username\":\"" + key + "\",\"gold\":999,\"petEdit\":{\"level\":10,\"allocHpPts\":105}}"));
            check(overPet != null && !overPet.getBoolean("ok", true) && pl.gold == 777L && pl.pet.allocHpPts == 0,
                "Vượt ngân sách điểm Đệ tử Lv.10 (105/100) phải trả ok=false và không sửa dữ liệu");

            pl.pet.level = 10; pl.pet.exp = 5000L;
            JsonValue lv40Low = new JsonReader().parse(StudioAccountApiHandler.applyHotReloadBody(
                "{\"username\":\"" + key + "\",\"petAction\":\"levelUp40\"}"));
            check(lv40Low != null && lv40Low.getBoolean("ok", false) && pl.pet.level == 40 && pl.pet.exp == 0L,
                "levelUp40 từ Lv.10 phải lên Lv.40 và reset pet.exp về 0");
            pl.pet.exp = 999L;
            JsonValue lv40Keep = new JsonReader().parse(StudioAccountApiHandler.applyHotReloadBody(
                "{\"username\":\"" + key + "\",\"petAction\":\"levelUp40\"}"));
            check(lv40Keep != null && lv40Keep.getBoolean("ok", false) && pl.pet.level == 40 && pl.pet.exp == 999L,
                "levelUp40 khi đã >= Lv.40 phải giữ nguyên pet.exp=999");
            JsonValue badGold = new JsonReader().parse(StudioAccountApiHandler.applyHotReloadBody(
                "{\"username\":\"" + key + "\",\"level\":20,\"gold\":null}"));
            check(badGold != null && !badGold.getBoolean("ok", true) && pl.gold == 777L && pl.level == 10,
                "gold=null phải trả ok=false (400) và không sửa pl.gold / pl.level");
        } finally {
            PlayerAccount.ACCOUNTS.remove(key);
        }
    }

    private static boolean hasItemOpt(PlayerAccount.ItemInst it, int optId, int param) {
        if (it == null) return false;
        for (PlayerAccount.ItemOpt op : it.options) {
            if (op != null && op.id == optId && op.param == param) return true;
        }
        return false;
    }

    private static PlayerAccount.ItemInst findBagItem(PlayerAccount p, int tid) {
        for (PlayerAccount.ItemInst it : p.bagItems) {
            if (it != null && it.templateId == tid) return it;
        }
        return null;
    }
}
