package tlr.server;

import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

/**
 * Kiểm thử khóa hồi quy toàn bộ bộ 8 kỹ năng đầu 3 hành tinh chuẩn Ngọc Rồng (#1..#47 trừ Biến hình #28..#32):
 *  - Đồng bộ version_skill & classSkills (gỡ #4 khỏi Xayda, sửa mô tả Khiên/Đẻ trứng/Sôcôla/Bom/DCTT/Makankosappo/QCKK/Huýt sáo/Trói)
 *  - Thực thi runtime Server: Kaioken Crit, Bom thường/Khỉ, QCKK tổng HP khu, Makankosappo 950px, Khiên 1.0x vỡ vẫn mất 1 HP,
 *    DCTT 1100px + 100% Crit đòn kế, Trị thương AoE + hồi sinh + tự hồi, Đẻ trứng 120..240s & 30..90%, Sôcôla 30s, Thôi miên 0 wake bonus,
 *    Huýt sáo không +Crit & giải Trói, và PvP Player cho #3, #9, #12, #22, #42, #45, #47 (tôn trọng Khiên NL).
 */
public final class NroEightSkillsSmokeTest {
    private NroEightSkillsSmokeTest() {}

    private static void check(boolean cond, String msg) {
        if (!cond) {
            throw new IllegalStateException("NRO_8_SKILLS_SMOKE_FAIL: " + msg);
        }
    }

    private static PlayerAccount makeTester(String name, int classId, int pid, float x, float y) {
        PlayerAccount p = new PlayerAccount();
        p.username = "__smoke_" + pid + "__";
        p.initCharacter(name, classId);
        p.playerId = pid;
        p.mapId = 3;
        p.zoneId = 0;
        p.x = x;
        p.y = y;
        p.level = 50;
        for (int sid : WorldConfig.defaultSkillsForClass(classId)) {
            DataMain.SkillTemplateDef st = DataMain.SKILLS.get(sid);
            if (st != null) p.skills.put(sid, st.maxLevel());
        }
        p.recalcStats(true);
        return p;
    }

    private static GameWorld.LiveMob makeMob(int mobId, int tplId, float x, float y, long hp) {
        GameWorld.LiveMob m = new GameWorld.LiveMob();
        m.mobId = mobId;
        m.templateId = tplId;
        m.x = x;
        m.y = y;
        m.level = 20;
        m.baseMaxHp = hp;
        m.maxHp = hp;
        m.hp = hp;
        return m;
    }

    public static int verifyAll(Path rootDir) throws Exception {
        int checks = 0;
        checks += verifyVersionSkillAndClassConfig();
        checks += verifyInstantSkillMechanics();
        checks += verifyScheduledAndPvpSkills();
        checks += verifyQaRegressionGuards(rootDir);
        return checks;
    }

    private static int verifyVersionSkillAndClassConfig() {
        check(DataMain.skillVersion >= 193 && DataMain.SKILLS.size() == 49,
            "version_skill phải >= 193 và đủ 49 skill (ver=" + DataMain.skillVersion + ", cnt=" + DataMain.SKILLS.size() + ")");
        for (int cls = 1; cls <= 5; cls++) {
            List<Integer> list = WorldConfig.defaultSkillsForClass(cls);
            check(!list.contains(4) && list.size() == 9, "Class " + cls + " phải có đúng 9 skill và không còn #4: " + list);
        }
        PlayerAccount legacy = new PlayerAccount();
        legacy.initCharacter("LegacyXayda", 1);
        legacy.skills.put(4, 5);
        legacy.skills.put(39, 4);
        legacy.skillShortcuts[3] = 4;
        boolean oldUnlockAll = DataMain.studioUnlockAllSkillsMax;
        DataMain.studioUnlockAllSkillsMax = false;
        try {
            legacy.syncSkillsWithConfig();
            check(!legacy.skills.containsKey(4) && legacy.skillShortcuts[3] == -1 && legacy.skills.getOrDefault(39, 0) == 4,
                "syncSkillsWithConfig phải tự xóa #4 khỏi save cũ và giữ nguyên cấp các chiêu khác");
        } finally {
            DataMain.studioUnlockAllSkillsMax = oldUnlockAll;
        }

        int[] meleeCosts = {1, 2, 4, 8, 16, 32, 70};
        for (int sid : new int[]{1, 38, 39}) {
            DataMain.SkillTemplateDef st = DataMain.SKILLS.get(sid);
            for (int lv = 1; lv <= 7; lv++) {
                DataMain.SkillLevelDef d = st.getLevel(lv);
                check(d.manaType == 1 && d.manaCost == meleeCosts[lv - 1] && d.rangeX == 90f && d.rangeY == 75f,
                    "Sai thông số Đấm cơ bản #" + sid + " Lv." + lv);
            }
        }
        DataMain.SkillLevelDef q1 = DataMain.SKILLS.get(9).getLevel(1), q7 = DataMain.SKILLS.get(9).getLevel(7);
        check(q1.rangeX == 450f && q7.rangeX == 750f && q1.damagePercent == 500 && q7.damagePercent == 1100
            && q1.desc.contains("mục tiêu trong khu") && !q7.desc.contains("px"), "Sai #9 QCKK");
        DataMain.SkillLevelDef s1 = DataMain.SKILLS.get(16).getLevel(1), s7 = DataMain.SKILLS.get(16).getLevel(7);
        check(s1.desc.contains("15") && !s1.desc.contains("25 giây") && s1.desc.contains("1 HP") && s7.desc.contains("45"),
            "Sai mô tả #16 Khiên NL Lv.1..7");
        DataMain.SkillLevelDef d1 = DataMain.SKILLS.get(41).getLevel(1), d7 = DataMain.SKILLS.get(41).getLevel(7);
        check(d1.rangeX == 1100f && d1.rangeY == 650f && d1.manaType == 1 && d1.manaCost == 400 && d7.manaCost == 4500
            && d1.damagePercent == 200 && d1.desc.contains("100% Chí mạng"), "Sai #41 DCTT");
        DataMain.SkillLevelDef h1 = DataMain.SKILLS.get(42).getLevel(1);
        check(h1.manaType == 1 && h1.manaCost == 1500 && h1.rangeX == 340f && h1.rangeY == 245f, "Sai #42 Thôi miên");
        DataMain.SkillLevelDef t7 = DataMain.SKILLS.get(18).getLevel(7);
        check(t7.rangeX == 320f && t7.rangeY == 220f && !t7.desc.contains("px") && t7.desc.contains("hồi sinh"), "Sai #18 Trị thương");
        DataMain.SkillLevelDef m1 = DataMain.SKILLS.get(22).getLevel(1), m7 = DataMain.SKILLS.get(22).getLevel(7);
        check(m1.damagePercent == 70 && m7.damagePercent == 130 && m1.rangeX == 950f && m1.rangeY == 550f && m1.manaType == 3 && !m7.desc.contains("px"), "Sai #22 Makankosappo");
        DataMain.SkillLevelDef e1 = DataMain.SKILLS.get(43).getLevel(1), e7 = DataMain.SKILLS.get(43).getLevel(7);
        check(e1.cooldownMs == 360000 && e1.damagePercent == 30 && !e1.desc.contains("(120s)") && e1.desc.contains("120")
            && e7.cooldownMs == 540000 && e7.damagePercent == 90 && e7.desc.contains("240"), "Sai #43 Đẻ trứng");
        DataMain.SkillLevelDef l1 = DataMain.SKILLS.get(44).getLevel(1), l7 = DataMain.SKILLS.get(44).getLevel(7);
        check(l1.manaType == 1 && l1.manaCost == 15 && l7.manaCost == 350 && l7.cooldownMs == 325, "Sai #44 Liên hoàn");
        DataMain.SkillLevelDef c1 = DataMain.SKILLS.get(45).getLevel(1), c7 = DataMain.SKILLS.get(45).getLevel(7);
        check(c1.desc.contains("30") && !c1.desc.contains("15s") && c7.desc.contains("30") && c7.desc.contains("+40%"), "Sai #45 Sôcôla");
        DataMain.SkillLevelDef b1 = DataMain.SKILLS.get(12).getLevel(1), b7 = DataMain.SKILLS.get(12).getLevel(7);
        check(b1.rangeX == 430f && b7.rangeX == 610f && b1.damagePercent == 50 && b1.desc.contains("HP tối đa") && !b1.desc.contains("px"), "Sai #12 Bom");
        DataMain.SkillLevelDef hs1 = DataMain.SKILLS.get(46).getLevel(1), tr7 = DataMain.SKILLS.get(47).getLevel(7);
        check(hs1.manaType == 1 && hs1.manaCost == 500 && hs1.rangeX == 450f && hs1.desc.contains("giải Trói") && !hs1.desc.contains("px"), "Sai #46 Huýt sáo");
        check(tr7.manaType == 1 && tr7.manaCost == 5000 && tr7.rangeX == 320f && tr7.rangeY == 340f && tr7.cooldownMs == 45000, "Sai #47 Trói");
        return 14;
    }

    private static int verifyInstantSkillMechanics() {
        GameWorld.ZoneInstance z = GameWorld.getZone(3, (byte) 0);
        List<GameWorld.LiveMob> savedMobs = new ArrayList<>(z.mobs);
        z.mobs.clear();
        PlayerAccount earth = makeTester("EarthTest", 4, 8201, 500f, 300f);
        PlayerAccount namek = makeTester("NamekTest", 3, 8202, 500f, 300f);
        PlayerAccount xayda = makeTester("XaydaTest", 1, 8203, 500f, 300f);
        PlayerAccount enemy = makeTester("EnemyTest", 2, 8204, 620f, 300f);
        enemy.pkType = 3;
        earth.pkType = 3;
        namek.pkType = 0;
        xayda.pkType = 0;
        GameWorld.LiveMob mob = makeMob(99101, 1, 550f, 300f, 100_000_000L);
        z.mobs.add(mob);
        z.players.addAll(Arrays.asList(earth, namek, xayda, enemy));
        try {
            long now = System.currentTimeMillis();
            // 1) Kaioken (#40) mob crit bug fixed: 10% crit (100/1000) across 30 hits must NOT crit 30/30 times
            earth.attack = 1000L;
            earth.crit = 100;
            earth.hp = earth.maxHp;
            long prevHp = mob.hp;
            int critCount = 0;
            for (int i = 0; i < 30; i++) {
                mob.hp = 100_000_000L;
                earth.hp = earth.maxHp;
                EarthSkillExecutor.tryExecute(z, earth, 40, 1, 1, DataMain.SKILLS.get(40).getLevel(1), 160, 500L, 0, mob.mobId, now);
                if (100_000_000L - mob.hp > 2200L) critCount++;
            }
            check(critCount < 25, "Kaioken với p.crit=100 (10%) không được ép Crit 100% lên quái (critCount=" + critCount + "/30)");
            check(prevHp > 0L, "sanity");

            // 2) DCTT (#41) 1100x650 range + sets dcttNextHitCrit = true + consumed for 100% Crit next hit
            mob.x = 1580f; mob.y = 300f; mob.hp = 100_000_000L;
            earth.x = 500f; earth.y = 300f; earth.crit = 0; earth.critDmgPct = 1000; earth.dcttNextHitCrit = false;
            check(CombatDamageEngine.resolveTargetMobInRange(z, earth, 41, 7, 0, mob.mobId, false) == mob,
                "#41 DCTT tầm 1080px phải nằm trong tầm 1100px");
            EarthSkillExecutor.tryExecute(z, earth, 41, 7, 7, DataMain.SKILLS.get(41).getLevel(7), 200, 4500L, 0, mob.mobId, now);
            long dcttDmg = 100_000_000L - mob.hp;
            check(earth.dcttNextHitCrit && dcttDmg >= 1800L && dcttDmg <= 2300L,
                "#41 lúc dịch chuyển gây 200% thường không ép crit sẵn, và bật dcttNextHitCrit (dmg=" + dcttDmg + ")");
            mob.hp = 100_000_000L;
            BasicAttackBeamSkills.tryExecute(z, earth, 1, 1, 1, DataMain.SKILLS.get(1).getLevel(1), 100, 1L, 0, mob.mobId, now);
            long nextDmg = 100_000_000L - mob.hp;
            check(!earth.dcttNextHitCrit && nextDmg >= 1850L,
                "Đòn kế tiếp sau DCTT phải tiêu thụ dcttNextHitCrit và ép 100% Chí mạng (nextDmg=" + nextDmg + ")");

            // 3) Thôi miên (#42) 0% wake bonus + Mob/PvP wake + #3 TDHS PvP & Shield break 1.0x still loses 1 HP
            mob.hp = 100_000_000L; mob.sleepUntilMs = now + 5000L; mob.sleepWakeBonusPct = 110;
            CombatDamageEngine.applyMobDamage(z, earth, mob, 100, false, 0);
            long wakeDmg = 100_000_000L - mob.hp;
            check(mob.sleepUntilMs == 0L && wakeDmg <= 1150L,
                "Thôi miên bị đánh phải tỉnh dậy với 0% bonus (wakeDmg=" + wakeDmg + ")");

            enemy.maxHp = 1000L; enemy.hp = 1000L; enemy.defense = 0L; enemy.dodgePct = 0;
            enemy.shieldUntilMs = now + 15_000L;
            long shHeld = CombatDamageEngine.applyActorHitToPlayer(z, earth.playerId, earth.name, enemy, 1000L, false, 0, now, false);
            check(shHeld == 1L && enemy.hp == 999L && enemy.shieldUntilMs > now, "Đòn == 1.0x MaxHP KHÔNG làm vỡ Khiên");
            long shBreak = CombatDamageEngine.applyActorHitToPlayer(z, earth.playerId, earth.name, enemy, 1001L, false, 0, now, false);
            check(shBreak == 1L && enemy.hp == 998L && enemy.shieldUntilMs == 0L,
                "Đòn > 1.0x MaxHP phải làm vỡ Khiên NHƯNG đòn vỡ vẫn chỉ trừ 1 HP (hp=" + enemy.hp + ")");

            // 4) Trị thương (#18): bỏ qua bystander đã đầy 100% HP & KI; hồi sinh bất kỳ nhân vật nào trong 900px + tự hồi
            enemy.hp = enemy.maxHp; enemy.mp = enemy.maxMp; earth.hp = earth.maxHp; earth.mp = earth.maxMp;
            xayda.x = 1350f; xayda.y = 300f; xayda.hp = xayda.maxHp; xayda.mp = xayda.maxMp;
            namek.x = 500f; namek.y = 300f; namek.hp = 1000L; namek.maxHp = 5000L; namek.mp = 1000L; namek.maxMp = 5000L;
            NamekSkillExecutor.tryExecute(z, namek, 18, 7, 7, DataMain.SKILLS.get(18).getLevel(7), 0, 0L, 1, namek.playerId, now);
            check(namek.hp == 5000L && namek.mp == 5000L,
                "Trị thương khi đồng đội cạnh bên đầy 100% HP/KI phải bỏ qua allySet và tự hồi đầy MaxHP/MaxKI (hp=" + namek.hp + ")");

            xayda.hp = 0L; xayda.mp = 0L;
            namek.hp = 1000L; namek.maxHp = 5000L;
            NamekSkillExecutor.tryExecute(z, namek, 18, 7, 7, DataMain.SKILLS.get(18).getLevel(7), 0, 0L, 1, namek.playerId, now);
            check(xayda.hp == (xayda.maxHp * 80L) / 100L && namek.hp == 1800L,
                "Trị thương Lv.7 phải hồi sinh đồng đội trong 900px và tự hồi +80% HP hiện có cho caster");

            // 5) Đẻ trứng (#43), #46 tự giải Trói qua SkillCastDispatcher, #16 bị chặn khi Trói, #41 0 stun khi khiên/chết
            NamekSkillExecutor.tryExecute(z, namek, 43, 1, 1, DataMain.SKILLS.get(43).getLevel(1), 0, 0L, 0, 0, now);
            long dur1 = namek.mobMeUntilMs - now;
            check(dur1 >= 119_000L && dur1 <= 121_000L && NroSkillPvpHelper.getMobMeDamagePct(1) == 30 && NroSkillPvpHelper.getMobMeDamagePct(7) == 90,
                "Đẻ trứng Lv.1 phải là 120s & MobMe 30..90%");

            earth.x = 500f; enemy.x = 620f; enemy.shieldUntilMs = 0L; enemy.hp = 100_000L; enemy.maxHp = 100_000L;
            XaydaSkillExecutor.tryExecute(z, earth, 47, 7, 7, DataMain.SKILLS.get(47).getLevel(7), 0, 0L, 1, enemy.playerId, now);
            check(enemy.bindUntilMs > now && earth.holdingTroiTargetId == enemy.playerId, "#47 phải Trói được mục tiêu PvP");

            enemy.stamina = 100; enemy.mp = enemy.maxMp; enemy.lastSkillUseMs.clear(); enemy.shieldUntilMs = 0L;
            SkillCastDispatcher.handleUseSkill(enemy, 0, 16, 0, 0);
            check(enemy.shieldUntilMs == 0L, "#16 Khiên NL phải bị chặn khi đang bị Trói #47");

            long baseCrit = enemy.crit;
            SkillCastDispatcher.handleUseSkill(enemy, 0, 46, 0, 0);
            check(enemy.bindUntilMs == 0L && earth.holdingTroiUntilMs == 0L && enemy.huytSaoHpBonusPct == 100 && enemy.crit == baseCrit,
                "#46 Huýt sáo qua SkillCastDispatcher phải tự giải Trói, cắt dây kẻ trói, +100% MaxHP và không +Crit");

            // #41 DCTT: khi mục tiêu bật Khiên (kể cả vỡ khiên) hoặc chết -> 0 stun
            enemy.shieldUntilMs = now + 5000L; enemy.blindUntilMs = 0L; enemy.maxHp = 1000L; enemy.hp = 1000L; earth.attack = 5000L;
            EarthSkillExecutor.tryExecute(z, earth, 41, 7, 7, DataMain.SKILLS.get(41).getLevel(7), 200, 4500L, 1, enemy.playerId, now);
            check(enemy.shieldUntilMs == 0L && enemy.hp == 999L && enemy.blindUntilMs == 0L,
                "#41 DCTT làm vỡ Khiên PvP chỉ mất 1 HP và KHÔNG được gây choáng xuyên Khiên");
            enemy.hp = 100L; enemy.shieldUntilMs = 0L; enemy.blindUntilMs = 0L;
            EarthSkillExecutor.tryExecute(z, earth, 41, 7, 7, DataMain.SKILLS.get(41).getLevel(7), 200, 4500L, 1, enemy.playerId, now);
            check(enemy.hp == 0L && enemy.blindUntilMs == 0L, "#41 DCTT kết liễu PvP không được đặt blindUntilMs lên xác chết");

            // TDHS (#3) PvP + Socola / Sleep / Bind PvP respect Shield
            enemy.hp = 10_000L; enemy.maxHp = 10_000L; enemy.x = 550f;
            enemy.pkType = 3; enemy.shieldUntilMs = now + 5000L; enemy.blindUntilMs = 0L;
            EarthSkillExecutor.tryExecute(z, earth, 3, 1, 1, DataMain.SKILLS.get(3).getLevel(1), 0, 0L, 0, 0, now);
            check(enemy.blindUntilMs == 0L, "#3 TDHS PvP phải tôn trọng Khiên NL");
            enemy.shieldUntilMs = 0L;
            EarthSkillExecutor.tryExecute(z, earth, 3, 1, 1, DataMain.SKILLS.get(3).getLevel(1), 0, 0L, 0, 0, now);
            check(enemy.blindUntilMs > now, "#3 TDHS PvP phải làm choáng địch PK trong tầm");

            // MapTransferManager.removeFromCurrentZone dọn CC & cắt dây Trói
            XaydaSkillExecutor.tryExecute(z, earth, 47, 7, 7, DataMain.SKILLS.get(47).getLevel(7), 0, 0L, 1, enemy.playerId, now);
            check(earth.holdingTroiUntilMs > 0L && enemy.bindUntilMs > 0L, "Setup Trói trước khi chuyển khu");
            MapTransferManager.removeFromCurrentZone(enemy, (byte) 0);
            check(!z.players.contains(enemy) && earth.holdingTroiUntilMs == 0L && enemy.bindUntilMs == 0L,
                "removeFromCurrentZone phải cắt dây kẻ trói và xóa sạch CC của nạn nhân");
        } finally {
            z.players.removeAll(Arrays.asList(earth, namek, xayda, enemy));
            z.mobs.clear();
            z.mobs.addAll(savedMobs);
        }
        return 12;
    }

    private static int verifyScheduledAndPvpSkills() throws Exception {
        GameWorld.ZoneInstance z = GameWorld.getZone(3, (byte) 0);
        List<GameWorld.LiveMob> savedMobs = new ArrayList<>(z.mobs);
        z.mobs.clear();
        PlayerAccount earth = makeTester("QckkTester", 4, 8301, 500f, 300f);
        PlayerAccount namek = makeTester("MakanTester", 3, 8302, 500f, 300f);
        PlayerAccount xayda = makeTester("BomTester", 1, 8303, 500f, 300f);
        PlayerAccount monkey = makeTester("BomMonkey", 1, 8304, 500f, 300f);
        PlayerAccount pvpTarget = makeTester("PvpVictim", 2, 8305, 550f, 300f);
        earth.pkType = 3; namek.pkType = 3; pvpTarget.pkType = 3;
        xayda.pkType = 0; monkey.pkType = 0;

        GameWorld.LiveMob mobQ = makeMob(99201, 1, 550f, 300f, 5_000_000L);
        GameWorld.LiveMob mobExtra = makeMob(99202, 1, 2000f, 300f, 2_000_000L); // ngoài AOE nổ lan nhưng TRONG khu!
        GameWorld.LiveMob mobM = makeMob(99203, 1, 1300f, 300f, 5_000_000L); // cách 800px <= Makankosappo 950px
        z.mobs.addAll(Arrays.asList(mobQ, mobExtra, mobM));
        z.players.addAll(Arrays.asList(earth, namek, xayda, monkey, pvpTarget));
        try {
            long now = System.currentTimeMillis();
            // Đợt 1: Sôcôla (#45) + Makankosappo (#22) + QCKK (#9) nổ trên mobQ & pvpTarget
            NamekSkillExecutor.tryExecute(z, namek, 45, 7, 7, DataMain.SKILLS.get(45).getLevel(7), 0, 0L, 1, pvpTarget.playerId, now);

            namek.equipMaxMp = 10_000L; namek.maxMp = 10_000L; namek.mp = 10_000L;
            check(CombatDamageEngine.resolveTargetMobInRange(z, namek, 22, 7, 0, mobM.mobId, false) == mobM,
                "#22 Makankosappo phải khóa mục tiêu ở 800px (tầm 950px)");
            NamekSkillExecutor.tryExecute(z, namek, 22, 7, 7, DataMain.SKILLS.get(22).getLevel(7), 130, 0L, 0, mobM.mobId, now);

            earth.equipAttack = 1000L;
            pvpTarget.maxHp = 5_000_000L; pvpTarget.hp = 5_000_000L; pvpTarget.shieldUntilMs = 0L; pvpTarget.dodgePct = 0; pvpTarget.defense = 9999L;
            long expectedZoneHp = 0L;
            for (GameWorld.LiveMob zm : z.mobs) if (!zm.isWorldBoss && zm.templateId != 95 && zm.hp > 0) expectedZoneHp += zm.maxHp / 10L;
            for (PlayerAccount pl : z.players) if (!pl.isBoss && pl.hp > 0) expectedZoneHp += pl.maxHp / 10L;
            EarthSkillExecutor.tryExecute(z, earth, 9, 1, 1, DataMain.SKILLS.get(9).getLevel(1), 500, 0L, 0, mobQ.mobId, now);

            Thread.sleep(2700L);

            long makanDealt = 5_000_000L - mobM.hp;
            check(makanDealt == 13_000L, "#22 Lv.7 130% của 10k KI hành trang phải gây đúng 13000 (actual=" + makanDealt + ")");
            check(pvpTarget.socolaBonusPct == 40 && pvpTarget.socolaUntilMs > now,
                "#45 Sôcôla Lv.7 PvP phải bật +40% sát thương (actual=" + pvpTarget.socolaBonusPct + ")");
            long qckkExpected = 5000L + expectedZoneHp;
            long pvpQckkTaken = 5_000_000L - pvpTarget.hp;
            long mobQckkTaken = 5_000_000L - mobQ.hp;
            check(mobQckkTaken == qckkExpected && pvpQckkTaken == qckkExpected,
                "QCKK (#9=" + qckkExpected + ") xuyên giáp phải trúng cả Quái & PvP (mob=" + mobQckkTaken + ", pvp=" + pvpQckkTaken + ")");
            pvpTarget.defense = 0L;
            long socoHit = CombatDamageEngine.applyActorHitToPlayer(z, namek.playerId, namek.name, pvpTarget, 1000L, false, 0, System.currentTimeMillis(), false);
            check(socoHit == 1400L, "Sôcôla +40% PvP phải tăng sát thương từ 1000 lên 1400 (actual=" + socoHit + ")");
            check(!pvpTarget.isCrowdControlled(System.currentTimeMillis()), "#45 Sôcôla KHÔNG được khóa kỹ năng (isCrowdControlled=false)");
            pvpTarget.stamina = 100; pvpTarget.mp = pvpTarget.maxMp; pvpTarget.lastSkillUseMs.clear(); pvpTarget.shieldUntilMs = 0L;
            SkillCastDispatcher.handleUseSkill(pvpTarget, 0, 16, 0, 0);
            check(pvpTarget.shieldUntilMs > System.currentTimeMillis(), "Khi bị #45 Sôcôla vẫn phải cast được kỹ năng (#16)");
            pvpTarget.shieldUntilMs = 0L; pvpTarget.socolaUntilMs = 0L; pvpTarget.socolaBonusPct = 0;

            // Đợt 2: Thôi miên (#42) PvP + Bom (#12) thường (50% equipMaxHp = 5000) & Hóa Khỉ Lv.7 ((10k*2.0)/2.5 = 8000)
            long now2 = System.currentTimeMillis();
            EarthSkillExecutor.tryExecute(z, earth, 42, 7, 7, DataMain.SKILLS.get(42).getLevel(7), 0, 0L, 1, pvpTarget.playerId, now2);
            check(pvpTarget.sleepUntilMs > now2, "#42 phải ru ngủ được mục tiêu PvP");
            long pvpWakeHit = CombatDamageEngine.applyActorHitToPlayer(z, earth.playerId, earth.name, pvpTarget, 1000L, false, 0, now2, false);
            check(pvpTarget.sleepUntilMs == 0L && pvpWakeHit == 1000L, "#42 PvP đánh tỉnh dậy 0% bonus (actual=" + pvpWakeHit + ")");
            pvpTarget.defense = 9999L;
            xayda.pkType = 3;
            xayda.equipMaxHp = 10_000L; xayda.hp = 10_000L; xayda.isMonkey = false;
            pvpTarget.hp = 5_000_000L;
            GameWorld.LiveMob mobB1 = makeMob(99204, 1, 510f, 300f, 5_000_000L);
            GameWorld.LiveMob mobB2 = makeMob(99205, 1, 2000f, 300f, 5_000_000L);
            z.mobs.addAll(Arrays.asList(mobB1, mobB2));
            XaydaSkillExecutor.tryExecute(z, xayda, 12, 1, 1, DataMain.SKILLS.get(12).getLevel(1), 50, 0L, 0, 0, now2);
            monkey.equipMaxHp = 10_000L; monkey.hp = 20_000L; monkey.x = 2000f; monkey.isMonkey = true; monkey.monkeySkillLevel = 7;
            XaydaSkillExecutor.tryExecute(z, monkey, 12, 1, 1, DataMain.SKILLS.get(12).getLevel(1), 50, 0L, 0, 0, now2);

            Thread.sleep(2250L);

            check(5_000_000L - mobB1.hp == 5000L && 5_000_000L - pvpTarget.hp == 5000L,
                "#12 Bom thường phải gây 5000 xuyên giáp cho cả Mob & PvP (mob=" + (5_000_000L - mobB1.hp) + ", pvp=" + (5_000_000L - pvpTarget.hp) + ")");
            check(5_000_000L - mobB2.hp == 8000L, "#12 Bom Hóa Khỉ Lv.7 phải gây 8000 (actual=" + (5_000_000L - mobB2.hp) + ")");
        } finally {
            z.players.removeAll(Arrays.asList(earth, namek, xayda, monkey, pvpTarget));
            z.mobs.clear();
            z.mobs.addAll(savedMobs);
        }
        return 6;
    }

    private static int verifyQaRegressionGuards(Path rootDir) throws Exception {
        // BossAiManager: đòn làm vỡ Khiên (dealt > maxHp) phải giữ victim.hp >= 1 và không đốt KI
        GameWorld.ZoneInstance z = GameWorld.getZone(3, (byte) 0);
        WorldConfig.WorldBossSpec spec = WorldConfig.WORLD_BOSSES.get(0);
        BossAiManager.BossRuntime rt = BossAiManager.getRuntimeByWorldBossId(spec.id);
        PlayerAccount vic = makeTester("BossShieldVic", 1, 8401, 500f, 300f);
        long oldDame = rt.currentDame; int oldBurn = rt.spec.burnKiPct;
        long oldBossHp = rt.actor.hp, oldBossMaxHp = rt.actor.maxHp, oldShield = rt.shieldUntilMs;
        byte oldState = rt.state, oldPk = rt.actor.pkType;
        int oldMap = rt.actor.mapId, oldTgt = rt.targetPlayerId; byte oldZone = rt.actor.zoneId;
        try {
            rt.state = BossAiManager.STATE_ACTIVE; rt.actor.pkType = 3; rt.actor.mapId = z.mapId; rt.actor.zoneId = z.zoneId;
            rt.currentDame = 50_000L; rt.spec.burnKiPct = 25; rt.actor.maxHp = 10_000L; rt.actor.hp = 5000L;
            vic.maxHp = 1000L; vic.hp = 1L; vic.maxMp = 1000L; vic.mp = 500L; vic.defense = 0L; vic.dodgePct = 0;
            vic.shieldUntilMs = System.currentTimeMillis() + 10_000L;
            Method mHit = BossAiManager.class.getDeclaredMethod("computeBossHitDamage", BossAiManager.BossRuntime.class, PlayerAccount.class, int.class, boolean.class);
            Method mCommit = BossAiManager.class.getDeclaredMethod("applyCommittedDamageToPlayer", GameWorld.ZoneInstance.class, BossAiManager.BossRuntime.class, PlayerAccount.class, long.class, int.class, boolean.class);
            mHit.setAccessible(true); mCommit.setAccessible(true);
            long[] res = (long[]) mHit.invoke(null, rt, vic, 100, true);
            check(res[2] == 1L && res[0] == 1L && vic.shieldUntilMs == 0L, "Boss đánh vỡ Khiên phải trả res={1,0,1}");
            mCommit.invoke(null, z, rt, vic, res[0], 0, res[2] == 1L);
            check(vic.hp == 1L && vic.mp == 500L, "Boss làm vỡ Khiên vẫn giữ hp >= 1 và không đốt KI (hp=" + vic.hp + ", mp=" + vic.mp + ")");

            rt.shieldUntilMs = System.currentTimeMillis() + 10_000L;
            long bBreak = BossAiManager.applyPlayerHitToBoss(z, vic, rt, 25_000L, true, 0, System.currentTimeMillis(), 22, true);
            check(bBreak == 1L && rt.shieldUntilMs == 0L && rt.actor.hp == 4999L, "Đòn vỡ Khiên Boss chỉ trừ 1 HP");
        } finally {
            rt.currentDame = oldDame; rt.spec.burnKiPct = oldBurn;
            rt.actor.hp = oldBossHp; rt.actor.maxHp = oldBossMaxHp; rt.shieldUntilMs = oldShield;
            rt.state = oldState; rt.actor.pkType = oldPk; rt.actor.mapId = oldMap; rt.actor.zoneId = oldZone; rt.targetPlayerId = oldTgt;
        }
        String petSrc = Files.readString(rootDir.resolve("Server/src/tlr/server/PetCombatDamageHandler.java"));
        check(!petSrc.contains("pet.maxHp * 1.5") && petSrc.contains("rawDmg > pet.maxHp")
            && petSrc.contains("shieldAbsorbed || (dealt == 1L && pet.shieldUntilMs > now)"),
            "PetCombatDamageHandler phải đồng bộ vỡ Khiên 1.0x và giữ pet.hp >= 1");
        check(CombatDamageEngine.computeMaxSkillRangeY(vic, 22, 1) == 615f && WorldConfig.isDeprecatedPlayerSkill(4),
            "Makankosappo rangeY=615f & isDeprecatedPlayerSkill(4)=true");
        return 5;
    }
}
