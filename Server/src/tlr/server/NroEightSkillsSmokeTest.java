package tlr.server;

import java.io.*;
import java.lang.reflect.Method;
import java.nio.file.*;
import java.util.*;

/**
 * Kiểm thử khóa hồi quy bộ 8 kỹ năng chuẩn NRO (#1..#47 trừ #28..#32):
 *  - version_skill/classSkills, Kaioken, DCTT, Thôi miên, Trị thương, Đẻ trứng, Sôcôla,
 *  - Huýt sáo (#46) bị chặn khi Trói & đồng đội giải Trói + buff mọi người, cắt dây Trói (#47) khi bấm skill khác,
 *  - Miễn CC (#47/#3) khi tụ QCKK (4s) / Makankosappo (3s) / Bom (2s), Khiên NL 1.0x giữ 1 HP, khóa di chuyển & ăn Đậu khi CC/chết.
 */
public final class NroEightSkillsSmokeTest {
    private NroEightSkillsSmokeTest() {}
    private static void check(boolean cond, String msg) { if (!cond) throw new IllegalStateException("NRO_8_SKILLS_SMOKE_FAIL: " + msg); }

    private static PlayerAccount makeTester(String name, int classId, int pid, float x, float y) {
        PlayerAccount p = new PlayerAccount();
        p.username = "__smoke_" + pid + "__"; p.initCharacter(name, classId);
        p.playerId = pid; p.mapId = 2; p.zoneId = 0; p.x = x; p.y = y; p.level = 50;
        for (int sid : WorldConfig.defaultSkillsForClass(classId)) {
            DataMain.SkillTemplateDef st = DataMain.SKILLS.get(sid);
            if (st != null) p.skills.put(sid, st.maxLevel());
        }
        p.recalcStats(true);
        return p;
    }

    private static GameWorld.LiveMob makeMob(int mobId, int tplId, float x, float y, long hp) {
        GameWorld.LiveMob m = new GameWorld.LiveMob();
        m.mobId = mobId; m.templateId = tplId; m.x = x; m.y = y; m.level = 20;
        m.baseMaxHp = hp; m.maxHp = hp; m.hp = hp;
        return m;
    }

    public static int verifyAll(Path rootDir) throws Exception {
        return verifyVersionSkillAndClassConfig() + verifyInstantSkillMechanics()
            + verifyScheduledAndPvpSkills() + verifyQaRegressionGuards(rootDir);
    }

    private static int verifyVersionSkillAndClassConfig() {
        check(DataMain.skillVersion >= 193 && DataMain.SKILLS.size() == 49,
            "version_skill phải >= 193 và đủ 49 skill (ver=" + DataMain.skillVersion + ", cnt=" + DataMain.SKILLS.size() + ")");
        for (int cls = 1; cls <= 5; cls++) {
            List<Integer> list = WorldConfig.defaultSkillsForClass(cls);
            check(!list.contains(4) && list.size() == 9, "Class " + cls + " phải có đúng 9 skill và không còn #4: " + list);
        }
        PlayerAccount legacy = new PlayerAccount(); legacy.initCharacter("LegacyXayda", 1);
        legacy.skills.put(4, 5); legacy.skills.put(39, 4); legacy.skillShortcuts[3] = 4;
        boolean oldUnlockAll = DataMain.studioUnlockAllSkillsMax; DataMain.studioUnlockAllSkillsMax = false;
        try {
            legacy.syncSkillsWithConfig();
            check(!legacy.skills.containsKey(4) && legacy.skillShortcuts[3] == -1 && legacy.skills.getOrDefault(39, 0) == 4,
                "syncSkillsWithConfig phải tự xóa #4 khỏi save cũ và giữ nguyên cấp các chiêu khác");
        } finally { DataMain.studioUnlockAllSkillsMax = oldUnlockAll; }

        int[] meleeCosts = {1, 2, 4, 8, 16, 32, 70};
        for (int sid : new int[]{1, 38, 39}) {
            DataMain.SkillTemplateDef st = DataMain.SKILLS.get(sid);
            for (int lv = 1; lv <= 7; lv++) {
                DataMain.SkillLevelDef d = st.getLevel(lv);
                check(d.manaType == 1 && d.manaCost == meleeCosts[lv - 1] && d.rangeX == 90f && d.rangeY == 75f, "Sai Đấm #" + sid + " Lv." + lv);
            }
        }
        DataMain.SkillLevelDef q1 = DataMain.SKILLS.get(9).getLevel(1), q7 = DataMain.SKILLS.get(9).getLevel(7);
        check(q1.rangeX == 450f && q7.rangeX == 750f && q1.damagePercent == 500 && q7.damagePercent == 1100 && q1.desc.contains("mục tiêu trong khu") && !q7.desc.contains("px"), "Sai #9 QCKK");
        DataMain.SkillLevelDef s1 = DataMain.SKILLS.get(16).getLevel(1), s7 = DataMain.SKILLS.get(16).getLevel(7);
        check(s1.desc.contains("15") && !s1.desc.contains("25 giây") && s1.desc.contains("1 HP") && s7.desc.contains("45"), "Sai mô tả #16 Khiên NL");
        DataMain.SkillLevelDef d1 = DataMain.SKILLS.get(41).getLevel(1), d7 = DataMain.SKILLS.get(41).getLevel(7);
        check(d1.rangeX == 1100f && d1.rangeY == 650f && d1.manaType == 1 && d1.manaCost == 400 && d7.manaCost == 4500 && d1.damagePercent == 200 && d1.desc.contains("100% Chí mạng"), "Sai #41 DCTT");
        DataMain.SkillLevelDef h1 = DataMain.SKILLS.get(42).getLevel(1), t7 = DataMain.SKILLS.get(18).getLevel(7);
        check(h1.manaType == 1 && h1.manaCost == 1500 && h1.rangeX == 340f && h1.rangeY == 245f, "Sai #42 Thôi miên");
        check(t7.rangeX == 320f && t7.rangeY == 220f && !t7.desc.contains("px") && t7.desc.contains("hồi sinh"), "Sai #18 Trị thương");
        DataMain.SkillLevelDef m1 = DataMain.SKILLS.get(22).getLevel(1), m7 = DataMain.SKILLS.get(22).getLevel(7);
        check(m1.damagePercent == 70 && m7.damagePercent == 130 && m1.rangeX == 950f && m1.rangeY == 550f && m1.manaType == 3 && !m7.desc.contains("px"), "Sai #22 Makankosappo");
        DataMain.SkillLevelDef e1 = DataMain.SKILLS.get(43).getLevel(1), e7 = DataMain.SKILLS.get(43).getLevel(7);
        check(e1.cooldownMs == 360000 && e1.damagePercent == 30 && !e1.desc.contains("(120s)") && e1.desc.contains("120") && e7.cooldownMs == 540000 && e7.damagePercent == 90 && e7.desc.contains("240"), "Sai #43 Đẻ trứng");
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
        GameWorld.ZoneInstance z = GameWorld.getZone(2, (byte) 0);
        List<GameWorld.LiveMob> savedMobs = new ArrayList<>(z.mobs);
        z.mobs.clear();
        PlayerAccount earth = makeTester("EarthTest", 4, 8201, 500f, 300f);
        PlayerAccount namek = makeTester("NamekTest", 3, 8202, 500f, 300f);
        PlayerAccount xayda = makeTester("XaydaTest", 1, 8203, 500f, 300f);
        PlayerAccount enemy = makeTester("EnemyTest", 2, 8204, 620f, 300f);
        enemy.pkType = 3; earth.pkType = 3; namek.pkType = 0; xayda.pkType = 0;
        GameWorld.LiveMob mob = makeMob(99101, 1, 550f, 300f, 100_000_000L);
        z.mobs.add(mob); z.players.addAll(Arrays.asList(earth, namek, xayda, enemy));
        try {
            long now = System.currentTimeMillis();
            // 1) Kaioken (#40) mob crit bug fixed
            earth.attack = 1000L; earth.crit = 100; earth.hp = earth.maxHp;
            long prevHp = mob.hp; int critCount = 0;
            for (int i = 0; i < 30; i++) {
                mob.hp = 100_000_000L; earth.hp = earth.maxHp;
                EarthSkillExecutor.tryExecute(z, earth, 40, 1, 1, DataMain.SKILLS.get(40).getLevel(1), 160, 500L, 0, mob.mobId, now);
                if (100_000_000L - mob.hp > 2200L) critCount++;
            }
            check(critCount < 25 && prevHp > 0L, "Kaioken p.crit=100 không được ép Crit 100% lên quái (" + critCount + "/30)");

            // 2) DCTT (#41) 1100x650 range + dcttNextHitCrit -> 100% Crit next hit
            mob.x = 1580f; mob.y = 300f; mob.hp = 100_000_000L;
            earth.x = 500f; earth.y = 300f; earth.crit = 0; earth.critDmgPct = 1000; earth.dcttNextHitCrit = false;
            check(CombatDamageEngine.resolveTargetMobInRange(z, earth, 41, 7, 0, mob.mobId, false) == mob, "#41 DCTT 1080px <= 1100px");
            EarthSkillExecutor.tryExecute(z, earth, 41, 7, 7, DataMain.SKILLS.get(41).getLevel(7), 200, 4500L, 0, mob.mobId, now);
            long dcttDmg = 100_000_000L - mob.hp;
            check(earth.dcttNextHitCrit && dcttDmg >= 1800L && dcttDmg <= 2300L, "#41 bật dcttNextHitCrit (dmg=" + dcttDmg + ")");
            mob.hp = 100_000_000L;
            BasicAttackBeamSkills.tryExecute(z, earth, 1, 1, 1, DataMain.SKILLS.get(1).getLevel(1), 100, 1L, 0, mob.mobId, now);
            check(!earth.dcttNextHitCrit && (100_000_000L - mob.hp) >= 1850L, "Đòn kế sau DCTT phải ép 100% Chí mạng");

            // 3) Thôi miên (#42) 0% wake bonus + Shield break 1.0x still loses 1 HP
            mob.hp = 100_000_000L; mob.sleepUntilMs = now + 5000L; mob.sleepWakeBonusPct = 110;
            CombatDamageEngine.applyMobDamage(z, earth, mob, 100, false, 0);
            check(mob.sleepUntilMs == 0L && (100_000_000L - mob.hp) <= 1150L, "Thôi miên tỉnh dậy 0% bonus");
            enemy.maxHp = 1000L; enemy.hp = 1000L; enemy.defense = 0L; enemy.dodgePct = 0; enemy.shieldUntilMs = now + 15_000L;
            check(CombatDamageEngine.applyActorHitToPlayer(z, earth.playerId, earth.name, enemy, 1000L, false, 0, now, false) == 1L
                && enemy.hp == 999L && enemy.shieldUntilMs > now, "Đòn == 1.0x MaxHP KHÔNG làm vỡ Khiên");
            check(CombatDamageEngine.applyActorHitToPlayer(z, earth.playerId, earth.name, enemy, 1001L, false, 0, now, false) == 1L
                && enemy.hp == 998L && enemy.shieldUntilMs == 0L, "Đòn > 1.0x vỡ Khiên vẫn chỉ trừ 1 HP");

            // 4) Trị thương (#18)
            enemy.hp = enemy.maxHp; enemy.mp = enemy.maxMp; earth.hp = earth.maxHp; earth.mp = earth.maxMp;
            xayda.x = 1350f; xayda.y = 300f; xayda.hp = xayda.maxHp; xayda.mp = xayda.maxMp;
            namek.x = 500f; namek.y = 300f; namek.hp = 1000L; namek.maxHp = 5000L; namek.mp = 1000L; namek.maxMp = 5000L;
            NamekSkillExecutor.tryExecute(z, namek, 18, 7, 7, DataMain.SKILLS.get(18).getLevel(7), 0, 0L, 1, namek.playerId, now);
            check(namek.hp == 5000L && namek.mp == 5000L, "Trị thương tự hồi đầy khi đồng đội đã đầy");
            xayda.hp = 0L; xayda.mp = 0L; namek.hp = 1000L; namek.maxHp = 5000L;
            NamekSkillExecutor.tryExecute(z, namek, 18, 7, 7, DataMain.SKILLS.get(18).getLevel(7), 0, 0L, 1, namek.playerId, now);
            check(xayda.hp == (xayda.maxHp * 80L) / 100L && namek.hp == 1800L, "Trị thương Lv.7 hồi sinh đồng đội 900px");

            // 5) Đẻ trứng (#43), #47 & #46 chuẩn NRO (bị Trói chặn #16/#46; đồng đội #46 phá Trói + buff Namek & Đệ; caster bấm #16/#37/#7 cắt dây; lock chặn #37/#47)
            NamekSkillExecutor.tryExecute(z, namek, 43, 1, 1, DataMain.SKILLS.get(43).getLevel(1), 0, 0L, 0, 0, now);
            long dur1 = namek.mobMeUntilMs - now;
            check(dur1 >= 119_000L && dur1 <= 121_000L && NroSkillPvpHelper.getMobMeDamagePct(1) == 30 && NroSkillPvpHelper.getMobMeDamagePct(7) == 90, "Sai Đẻ trứng");

            earth.x = 500f; enemy.x = 620f; namek.x = 500f; xayda.x = 550f;
            namek.hp = namek.maxHp; namek.huytSaoHpBonusPct = 0; namek.huytSaoUntilMs = 0L;
            xayda.hp = xayda.maxHp; xayda.huytSaoHpBonusPct = 0; xayda.huytSaoUntilMs = 0L;
            xayda.pet.exists = true; xayda.pet.status = 0; xayda.pet.x = 550f; xayda.pet.y = 300f;
            xayda.pet.maxHp = 2000L; xayda.pet.hp = 2000L; xayda.pet.huytSaoHpBonusPct = 0;
            enemy.shieldUntilMs = 0L; enemy.hp = 100_000L; enemy.maxHp = 100_000L;
            XaydaSkillExecutor.tryExecute(z, earth, 47, 7, 7, DataMain.SKILLS.get(47).getLevel(7), 0, 0L, 1, enemy.playerId, now);
            check(enemy.bindUntilMs > now && earth.holdingTroiTargetId == enemy.playerId, "#47 phải Trói được mục tiêu PvP");

            enemy.stamina = 100; enemy.mp = enemy.maxMp; enemy.lastSkillUseMs.clear(); enemy.shieldUntilMs = 0L; enemy.huytSaoHpBonusPct = 0; enemy.huytSaoUntilMs = 0L;
            SkillCastDispatcher.handleUseSkill(enemy, 0, 16, 0, 0); SkillCastDispatcher.handleUseSkill(enemy, 0, 46, 0, 0);
            check(enemy.shieldUntilMs == 0L && enemy.bindUntilMs > now && earth.holdingTroiUntilMs > 0L && enemy.huytSaoHpBonusPct == 0, "Nạn nhân bị Trói #47 bị chặn #16 & #46");
            long baseCrit = enemy.crit; xayda.stamina = 100; xayda.mp = xayda.maxMp; xayda.lastSkillUseMs.clear();
            SkillCastDispatcher.handleUseSkill(xayda, 0, 46, 0, 0);
            check(enemy.bindUntilMs == 0L && earth.holdingTroiUntilMs == 0L && enemy.huytSaoHpBonusPct == 100 && namek.huytSaoHpBonusPct == 100 && xayda.huytSaoHpBonusPct == 100 && xayda.pet.huytSaoHpBonusPct == 100 && enemy.crit == baseCrit, "Đồng đội #46 phá Trói & buff HP");
            mob.hp = 100_000_000L; mob.x = 550f; mob.bindUntilMs = 0L;
            XaydaSkillExecutor.tryExecute(z, earth, 47, 7, 7, DataMain.SKILLS.get(47).getLevel(7), 0, 0L, 0, mob.mobId, now);
            xayda.lastSkillUseMs.clear(); SkillCastDispatcher.handleUseSkill(xayda, 0, 46, 0, 0);
            check(earth.holdingTroiUntilMs == 0L && mob.bindUntilMs == 0L, "Đồng đội #46 gần caster Trói mob phải cắt dây ngay");
            xayda.pkType = 3; xayda.skillLockUntilMs = now + 5000L; xayda.holdingTroiUntilMs = now + 5000L; xayda.energyRecovUntilMs = 0L;
            SkillCastDispatcher.handleUseSkill(xayda, 0, 37, 0, 0); SkillCastDispatcher.handleUseSkill(xayda, 0, 47, 0, 0);
            check(xayda.energyRecovUntilMs == 0L && xayda.holdingTroiUntilMs > 0L, "SkillCastDispatcher chặn #37/#47 khi skillLockUntilMs > now");
            xayda.skillLockUntilMs = 0L; xayda.holdingTroiUntilMs = 0L;

            for (int brSid : new int[]{16, 37, 7}) {
                XaydaSkillExecutor.tryExecute(z, xayda, 47, 7, 7, DataMain.SKILLS.get(47).getLevel(7), 0, 0L, 1, enemy.playerId, now);
                check(xayda.holdingTroiUntilMs > 0L && enemy.bindUntilMs > now, "Setup Trói trước khi bấm #" + brSid);
                xayda.lastSkillUseMs.clear(); xayda.mp = xayda.maxMp; xayda.stamina = 100; xayda.isMonkey = false; xayda.energyRecovUntilMs = 0L; xayda.skillLockUntilMs = 0L;
                SkillCastDispatcher.handleUseSkill(xayda, 0, brSid, 0, 0);
                check(xayda.holdingTroiUntilMs == 0L && enemy.bindUntilMs == 0L, "Caster giữ #47 bấm #" + brSid + " phải cắt dây Trói ngay");
                xayda.skillLockUntilMs = 0L; xayda.energyRecovUntilMs = 0L; xayda.shieldUntilMs = 0L;
            }
            xayda.pkType = 0;

            // #41 DCTT 0 stun khi khiên/chết + #3 TDHS PvP + removeFromCurrentZone
            enemy.shieldUntilMs = now + 5000L; enemy.blindUntilMs = 0L; enemy.maxHp = 1000L; enemy.hp = 1000L; earth.attack = 5000L;
            EarthSkillExecutor.tryExecute(z, earth, 41, 7, 7, DataMain.SKILLS.get(41).getLevel(7), 200, 4500L, 1, enemy.playerId, now);
            check(enemy.shieldUntilMs == 0L && enemy.hp == 999L && enemy.blindUntilMs == 0L, "#41 vỡ Khiên mất 1 HP, 0 stun");
            enemy.hp = 100L; enemy.shieldUntilMs = 0L; enemy.blindUntilMs = 0L;
            EarthSkillExecutor.tryExecute(z, earth, 41, 7, 7, DataMain.SKILLS.get(41).getLevel(7), 200, 4500L, 1, enemy.playerId, now);
            check(enemy.hp == 0L && enemy.blindUntilMs == 0L, "#41 kết liễu 0 stun");

            enemy.hp = 10_000L; enemy.maxHp = 10_000L; enemy.x = 550f; enemy.pkType = 3; enemy.shieldUntilMs = now + 5000L; enemy.blindUntilMs = 0L;
            EarthSkillExecutor.tryExecute(z, earth, 3, 1, 1, DataMain.SKILLS.get(3).getLevel(1), 0, 0L, 0, 0, now);
            check(enemy.blindUntilMs == 0L, "#3 TDHS PvP tôn trọng Khiên NL");
            enemy.shieldUntilMs = 0L;
            EarthSkillExecutor.tryExecute(z, earth, 3, 1, 1, DataMain.SKILLS.get(3).getLevel(1), 0, 0L, 0, 0, now);
            check(enemy.blindUntilMs > now, "#3 TDHS PvP choáng địch trong tầm");

            XaydaSkillExecutor.tryExecute(z, earth, 47, 7, 7, DataMain.SKILLS.get(47).getLevel(7), 0, 0L, 1, enemy.playerId, now);
            MapTransferManager.removeFromCurrentZone(enemy, (byte) 0);
            check(!z.players.contains(enemy) && earth.holdingTroiUntilMs == 0L && enemy.bindUntilMs == 0L, "removeFromCurrentZone cắt dây Trói & CC");
        } finally {
            earth.hp = 0L; xayda.hp = 0L; xayda.pet.exists = false;
            z.players.removeAll(Arrays.asList(earth, namek, xayda, enemy));
            z.mobs.clear(); z.mobs.addAll(savedMobs);
        }
        return 12;
    }

    private static int verifyScheduledAndPvpSkills() throws Exception {
        GameWorld.ZoneInstance z = GameWorld.getZone(2, (byte) 0);
        List<GameWorld.LiveMob> savedMobs = new ArrayList<>(z.mobs);
        z.mobs.clear();
            PlayerAccount earth = makeTester("QckkTester", 4, 8301, 500f, 300f), namek = makeTester("MakanTester", 3, 8302, 500f, 300f), namek2 = makeTester("MakanShield", 3, 8307, 1250f, 300f),
                xayda = makeTester("BomTester", 1, 8303, 500f, 300f), monkey = makeTester("BomMonkey", 1, 8304, 500f, 300f),
                pvpTarget = makeTester("PvpVictim", 2, 8305, 550f, 300f), shieldVic = makeTester("ShieldVic1", 2, 8306, 550f, 300f), shieldVic2 = makeTester("ShieldVic2", 2, 8308, 1300f, 300f);
            earth.pkType = 3; namek.pkType = 3; namek2.pkType = 3; pvpTarget.pkType = 3; shieldVic.pkType = 3; shieldVic2.pkType = 3; xayda.pkType = 0; monkey.pkType = 0;
            GameWorld.LiveMob mobQ = makeMob(99201, 1, 550f, 300f, 5_000_000L), mobExtra = makeMob(99202, 1, 2000f, 300f, 2_000_000L), mobM = makeMob(99203, 1, 1300f, 300f, 5_000_000L);
            z.mobs.addAll(Arrays.asList(mobQ, mobExtra, mobM)); z.players.addAll(Arrays.asList(earth, namek, namek2, xayda, monkey, pvpTarget, shieldVic, shieldVic2));
        try {
            long now = System.currentTimeMillis();
            NamekSkillExecutor.tryExecute(z, namek, 45, 7, 7, DataMain.SKILLS.get(45).getLevel(7), 0, 0L, 1, pvpTarget.playerId, now);
            namek.equipMaxMp = 10_000L; namek.maxMp = 10_000L; namek.mp = 10_000L;
            namek2.equipMaxMp = 10_000L; namek2.maxMp = 10_000L; namek2.mp = 10_000L;
            check(CombatDamageEngine.resolveTargetMobInRange(z, namek, 22, 7, 0, mobM.mobId, false) == mobM, "#22 khóa 800px <= 950px");
            shieldVic.maxHp = 1000L; shieldVic.hp = 1000L; shieldVic.shieldUntilMs = now + 15_000L; shieldVic.defense = 0L; shieldVic.dodgePct = 0;
            shieldVic2.maxHp = 1000L; shieldVic2.hp = 1000L; shieldVic2.shieldUntilMs = now + 15_000L; shieldVic2.defense = 0L; shieldVic2.dodgePct = 0;
            NamekSkillExecutor.tryExecute(z, namek, 22, 7, 7, DataMain.SKILLS.get(22).getLevel(7), 130, 0L, 0, mobM.mobId, now);
            NamekSkillExecutor.tryExecute(z, namek2, 22, 7, 7, DataMain.SKILLS.get(22).getLevel(7), 130, 0L, 1, shieldVic2.playerId, now);

            earth.equipAttack = 1000L;
            pvpTarget.maxHp = 5_000_000L; pvpTarget.hp = 5_000_000L; pvpTarget.shieldUntilMs = 0L; pvpTarget.dodgePct = 0; pvpTarget.defense = 9999L;
            long expectedZoneHp = 0L;
            for (GameWorld.LiveMob zm : z.mobs) if (!zm.isWorldBoss && zm.templateId != 95 && zm.hp > 0) expectedZoneHp += zm.maxHp / 10L;
            for (PlayerAccount pl : z.players) if (!pl.isBoss && pl.hp > 0) expectedZoneHp += pl.maxHp / 10L;
            EarthSkillExecutor.tryExecute(z, earth, 9, 1, 1, DataMain.SKILLS.get(9).getLevel(1), 500, 0L, 0, mobQ.mobId, now);

            check(earth.isChargingBigSkill(now) && earth.skillLockUntilMs == now + 4000L && namek.isChargingBigSkill(now) && namek.skillLockUntilMs == now + 3000L, "QCKK 4000ms & Makankosappo 3000ms");
            ClanSmokeTest.MockConn troiConn = new ClanSmokeTest.MockConn();
            xayda.pkType = 3; xayda.conn = troiConn; xayda.stamina = 100; xayda.mp = xayda.maxMp; xayda.lastSkillUseMs.clear(); long preTroiMp = xayda.mp;
            SkillCastDispatcher.handleUseSkill(xayda, 0, 47, 1, earth.playerId);
            check(earth.bindUntilMs == 0L && xayda.holdingTroiUntilMs == 0L && xayda.mp == preTroiMp && !xayda.lastSkillUseMs.containsKey(47) && troiConn.lastToast().contains("tụ năng lượng"), "#47 Trói mục tiêu đang tụ QCKK phải bị chặn & không mất KI/CD");
            XaydaSkillExecutor.tryExecute(z, xayda, 47, 7, 7, DataMain.SKILLS.get(47).getLevel(7), 0, 0L, 1, namek.playerId, now);
            EarthSkillExecutor.tryExecute(z, xayda, 3, 7, 7, DataMain.SKILLS.get(3).getLevel(7), 0, 0L, 0, 0, now);
            EarthSkillExecutor.tryExecute(z, xayda, 42, 7, 7, DataMain.SKILLS.get(42).getLevel(7), 0, 0L, 1, namek.playerId, now);
            long preDcttHp = namek.hp;
            EarthSkillExecutor.tryExecute(z, xayda, 41, 7, 7, DataMain.SKILLS.get(41).getLevel(7), 200, 4500L, 1, namek.playerId, now);
            check(namek.bindUntilMs == 0L && earth.blindUntilMs == 0L && namek.blindUntilMs == 0L && namek.sleepUntilMs == 0L && namek.hp < preDcttHp, "Đang tụ #9/#22 miễn nhiễm #47/#3/#42/#41 stun nhưng vẫn nhận damage DCTT");
            namek.hp = namek.maxHp; xayda.x = 500f; xayda.dcttNextHitCrit = false; xayda.conn = null; xayda.pkType = 0; pvpTarget.blindUntilMs = 0L;
            Thread.sleep(4250L);
            check(!earth.isChargingBigSkill(System.currentTimeMillis()) && earth.skillLockUntilMs == 0L && !namek.isChargingBigSkill(System.currentTimeMillis()) && namek.skillLockUntilMs == 0L, "Sau tụ xong xóa lock");
            check(5_000_000L - mobM.hp == 13_000L, "#22 Lv.7 130% của 10k KI phải gây 13000");
            check(shieldVic.hp == 999L && shieldVic.shieldUntilMs == 0L && shieldVic2.hp == 999L && shieldVic2.shieldUntilMs == 0L, "#16 Khiên NL chặn QCKK & Makankosappo");
            check(pvpTarget.socolaBonusPct == 40 && pvpTarget.socolaUntilMs > now, "#45 Sôcôla Lv.7 +40%");
            long qckkExpected = 5000L + expectedZoneHp;
            check(5_000_000L - mobQ.hp == qckkExpected && 5_000_000L - pvpTarget.hp == qckkExpected, "QCKK xuyên giáp trúng cả Quái & PvP");
            pvpTarget.defense = 0L;
            check(CombatDamageEngine.applyActorHitToPlayer(z, namek.playerId, namek.name, pvpTarget, 1000L, false, 0, System.currentTimeMillis(), false) == 1400L, "Sôcôla +40%");
            check(!pvpTarget.isCrowdControlled(System.currentTimeMillis()), "#45 Sôcôla không khóa kỹ năng");
            pvpTarget.stamina = 100; pvpTarget.mp = pvpTarget.maxMp; pvpTarget.lastSkillUseMs.clear(); pvpTarget.shieldUntilMs = 0L;
            SkillCastDispatcher.handleUseSkill(pvpTarget, 0, 16, 0, 0);
            check(pvpTarget.shieldUntilMs > System.currentTimeMillis(), "Khi bị #45 Sôcôla vẫn cast được #16");
            pvpTarget.shieldUntilMs = 0L; pvpTarget.socolaUntilMs = 0L; pvpTarget.socolaBonusPct = 0;

            long now2 = System.currentTimeMillis();
            EarthSkillExecutor.tryExecute(z, earth, 42, 7, 7, DataMain.SKILLS.get(42).getLevel(7), 0, 0L, 1, pvpTarget.playerId, now2);
            check(pvpTarget.sleepUntilMs > now2, "#42 phải ru ngủ mục tiêu PvP");
            long pvpWakeHit = CombatDamageEngine.applyActorHitToPlayer(z, earth.playerId, earth.name, pvpTarget, 1000L, false, 0, now2, false);
            check(pvpTarget.sleepUntilMs == 0L && pvpWakeHit == 1000L, "#42 PvP đánh tỉnh dậy 0% bonus");
            pvpTarget.defense = 9999L; xayda.pkType = 3; xayda.equipMaxHp = 10_000L; xayda.hp = 10_000L; xayda.isMonkey = false; pvpTarget.hp = 5_000_000L;
            GameWorld.LiveMob mobB1 = makeMob(99204, 1, 510f, 300f, 5_000_000L), mobB2 = makeMob(99205, 1, 2000f, 300f, 5_000_000L);
            z.mobs.addAll(Arrays.asList(mobB1, mobB2));
            shieldVic.maxHp = 1000L; shieldVic.hp = 1000L; shieldVic.shieldUntilMs = now2 + 15_000L;
            XaydaSkillExecutor.tryExecute(z, xayda, 12, 1, 1, DataMain.SKILLS.get(12).getLevel(1), 50, 0L, 0, 0, now2);
            check(xayda.isChargingBigSkill(now2), "Bom #12 phải đặt chargingBigSkillUntilMs=2000ms");
            XaydaSkillExecutor.tryExecute(z, earth, 47, 7, 7, DataMain.SKILLS.get(47).getLevel(7), 0, 0L, 1, xayda.playerId, now2);
            EarthSkillExecutor.tryExecute(z, earth, 3, 7, 7, DataMain.SKILLS.get(3).getLevel(7), 0, 0L, 0, 0, now2);
            check(xayda.bindUntilMs == 0L && xayda.blindUntilMs == 0L, "Đang tụ #12 Bom miễn nhiễm #47 Trói & #3 TDHS");
            monkey.equipMaxHp = 10_000L; monkey.hp = 20_000L; monkey.x = 2000f; monkey.isMonkey = true; monkey.monkeySkillLevel = 7;
            XaydaSkillExecutor.tryExecute(z, monkey, 12, 1, 1, DataMain.SKILLS.get(12).getLevel(1), 50, 0L, 0, 0, now2);

            Thread.sleep(2250L);
            check(5_000_000L - mobB1.hp == 5000L && 5_000_000L - pvpTarget.hp == 5000L, "#12 Bom thường gây 5000 cho Mob & PvP");
            check(5_000_000L - mobB2.hp == 8000L, "#12 Bom Hóa Khỉ Lv.7 gây 8000");
            check(shieldVic.hp == 999L && shieldVic.shieldUntilMs == 0L && xayda.chargingBigSkillUntilMs == 0L, "#16 Khiên NL chặn #12 Bom về 1 HP & vỡ");
        } finally {
            z.players.removeAll(Arrays.asList(earth, namek, namek2, xayda, monkey, pvpTarget, shieldVic, shieldVic2));
            z.mobs.clear(); z.mobs.addAll(savedMobs);
        }
        return 6;
    }

    private static int verifyQaRegressionGuards(Path rootDir) throws Exception {
        GameWorld.ZoneInstance z = GameWorld.getZone(2, (byte) 0);
        BossAiManager.BossRuntime rt = BossAiManager.getRuntimeByWorldBossId(WorldConfig.WORLD_BOSSES.get(0).id);
        PlayerAccount vic = makeTester("BossShieldVic", 1, 8401, 500f, 300f);
        long oldDame = rt.currentDame, oldBossHp = rt.actor.hp, oldBossMaxHp = rt.actor.maxHp, oldShield = rt.shieldUntilMs;
        int oldBurn = rt.spec.burnKiPct, oldMap = rt.actor.mapId, oldTgt = rt.targetPlayerId, oldZone = rt.actor.zoneId;
        byte oldState = rt.state, oldPk = rt.actor.pkType;
        try {
            float oldX = rt.actor.x, oldY = rt.actor.y;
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
            check(vic.hp == 1L && vic.mp == 500L, "Boss làm vỡ Khiên vẫn giữ hp >= 1 và không đốt KI");
            rt.shieldUntilMs = System.currentTimeMillis() + 10_000L;
            check(BossAiManager.applyPlayerHitToBoss(z, vic, rt, 25_000L, true, 0, System.currentTimeMillis(), 22, true) == 1L && rt.shieldUntilMs == 0L && rt.actor.hp == 4999L, "Đòn vỡ Khiên Boss chỉ trừ 1 HP");
            vic.conn = new ClanSmokeTest.MockConn(); z.players.add(vic);
            try {
                rt.actor.x = 500f; rt.actor.y = 300f; vic.blindUntilMs = 0L; vic.shieldUntilMs = 0L;
                vic.chargingBigSkillUntilMs = System.currentTimeMillis() + 4000L;
                BossSkillEffectsHelper.castBossStun49(z, rt, System.currentTimeMillis());
                check(vic.blindUntilMs == 0L, "Boss #3 TDHS bỏ qua mục tiêu đang tụ chiêu lớn");
                vic.chargingBigSkillUntilMs = 0L;
                BossSkillEffectsHelper.castBossStun49(z, rt, System.currentTimeMillis());
                check(vic.blindUntilMs > System.currentTimeMillis(), "Boss #3 TDHS choáng mục tiêu hết tụ");
            } finally {
                rt.actor.x = oldX; rt.actor.y = oldY; z.players.remove(vic); vic.conn = null; vic.blindUntilMs = 0L;
                TerrainAntiUndergroundGuard.onPlayerRemoved(vic.playerId);
            }
        } finally {
            rt.currentDame = oldDame; rt.spec.burnKiPct = oldBurn; rt.actor.hp = oldBossHp; rt.actor.maxHp = oldBossMaxHp;
            rt.shieldUntilMs = oldShield; rt.state = oldState; rt.actor.pkType = oldPk; rt.actor.mapId = oldMap; rt.actor.zoneId = oldZone; rt.targetPlayerId = oldTgt;
        }
        String petSrc = Files.readString(rootDir.resolve("Server/src/tlr/server/PetCombatDamageHandler.java"));
        check(!petSrc.contains("pet.maxHp * 1.5") && petSrc.contains("rawDmg > pet.maxHp") && petSrc.contains("shieldAbsorbed || (dealt == 1L && pet.shieldUntilMs > now)"), "PetCombatDamageHandler vỡ Khiên 1.0x");
        check(CombatDamageEngine.computeMaxSkillRangeY(vic, 22, 1) == 615f && WorldConfig.isDeprecatedPlayerSkill(4), "Makankosappo rangeY=615f & deprecated #4");
        return 6 + verifyCcMovementAndBeanLocks(rootDir);
    }

    private static int verifyCcMovementAndBeanLocks(Path rootDir) throws Exception {
        PlayerAccount bp = makeTester("BeanMoveCc", 1, 8499, 500f, 300f);
        ClanSmokeTest.MockConn mc = new ClanSmokeTest.MockConn();
        bp.conn = mc; bp.bagItems[0] = new PlayerAccount.ItemInst(193, 2);
        try {
            long t = System.currentTimeMillis();
            bp.hp = 0L; ItemUseManager.useConsumable(bp, 0, 1);
            check(bp.hp == 0L && bp.countItemInBag(193) == 2 && mc.lastToast().contains("kiệt sức"), "Cấm ăn Đậu #193 khi hp <= 0");
            bp.hp = 100L; bp.mp = 100L;
            bp.blindUntilMs = t + 5000L; ItemUseManager.useConsumable(bp, 0, 1);
            bp.blindUntilMs = 0L; bp.sleepUntilMs = t + 5000L; ItemUseManager.useConsumable(bp, 0, 1);
            bp.sleepUntilMs = 0L; bp.bindUntilMs = t + 5000L; ItemUseManager.useConsumable(bp, 0, 1);
            check(bp.hp == 100L && bp.mp == 100L && bp.countItemInBag(193) == 2 && mc.lastToast().contains("khống chế"), "Cấm ăn Đậu #193 khi CC");
            bp.bindUntilMs = 0L; ItemUseManager.useConsumable(bp, 0, 1);
            check(bp.hp == 300L && bp.mp == 300L && bp.countItemInBag(193) == 1, "Ăn Đậu #193 hợp lệ phải hồi +200 HP/KI");
            bp.bindUntilMs = t + 5000L; mc.sent.clear();
            check(NroSkillPvpHelper.rejectMoveWhileCc(bp, 520f, 300f, t) && mc.sent.isEmpty(), "Lệch <=48px bỏ qua");
            check(NroSkillPvpHelper.rejectMoveWhileCc(bp, 620f, 300f, t + 10L) && mc.lastCmd(82) != null && mc.lastCmd(16) != null, "Lệch >48px snap cmd=82/16");
            int snapCount = mc.sent.size();
            check(NroSkillPvpHelper.rejectMoveWhileCc(bp, 700f, 300f, t + 20L) && mc.sent.size() == snapCount, "Snap cmd=82 chống flood");
            bp.bindUntilMs = 0L;
            check(!NroSkillPvpHelper.rejectMoveWhileCc(bp, 620f, 300f, t + 500L), "Hết CC cho phép di chuyển");
            bp.stamina = 100; bp.mp = bp.maxMp; bp.lastSkillUseMs.clear(); bp.energyRecovUntilMs = 0L; bp.shieldUntilMs = 0L;
            long t2 = System.currentTimeMillis(), sigOff = PacketWriter.computeHudBuffSignature(bp, t2);
            SkillCastDispatcher.handleUseSkill(bp, 0, 37, 0, 0);
            long t3 = System.currentTimeMillis();
            check(bp.energyRecovUntilMs > t3 && PacketWriter.computeHudBuffSignature(bp, t3) == sigOff, "TTNL không đổi HUD signature");
            mc.sent.clear(); PacketWriter.sendHudBuffTimers(bp);
            try (DataInputStream hin = new DataInputStream(new ByteArrayInputStream(mc.lastCmdSub(92, 99).data))) {
                hin.readByte();
                for (int hi = 0, hn = hin.readUnsignedByte(); hi < hn; hi++) { check(hin.readInt() != 503700, "HUD không hiện icon #503700"); hin.readInt(); }
            }
            SkillCastDispatcher.handleUseSkill(bp, 0, 37, 0, 0);
            check(bp.energyRecovUntilMs == 0L && bp.energyRecovStartedAtMs == 0L, "Bấm lại #37 đang CD phải hủy TTNL ngay");
            bp.lastSkillUseMs.clear(); bp.mp = bp.maxMp; bp.stamina = 100;
            SkillCastDispatcher.handleUseSkill(bp, 0, 37, 0, 0);
            SkillCastDispatcher.handleUseSkill(bp, 0, 16, 0, 0);
            check(bp.energyRecovUntilMs == 0L && bp.shieldUntilMs > t3, "Bấm #16 khi đang TTNL phải hủy TTNL ngay");
            String mainSrc = Files.readString(rootDir.resolve("Server/src/tlr/server/TlrServerMain.java")), mobLoopSrc = Files.readString(rootDir.resolve("Server/src/tlr/server/MobZoneAiLoop.java"));
            String xaydaSrc = Files.readString(rootDir.resolve("Server/src/tlr/server/XaydaSkillExecutor.java")), namekSrc = Files.readString(rootDir.resolve("Server/src/tlr/server/NamekSkillExecutor.java"));
            String cmdSrc = Files.readString(rootDir.resolve("Server/src/tlr/server/AdminChatCommandManager.java")), aiiSrc = Files.readString(rootDir.resolve("Client/patch_src/aii.java"));
            String v2Src = Files.readString(rootDir.resolve("Client/patch_src/V2SkillEngine.java")), abjSrc = Files.readString(rootDir.resolve("Client/patch_src/abj.java"));
            String abxSrc = Files.readString(rootDir.resolve("Client/patch_src/abx.java")), mtaSrc = Files.readString(rootDir.resolve("Client/patch_src/MoveThenAttackAbh.java"));
            String annSrc = Files.readString(rootDir.resolve("Client/patch_src/ann.java")), angSrc = Files.readString(rootDir.resolve("Client/patch_src/ang.java"));
            check(mainSrc.contains("NroSkillPvpHelper.rejectMoveWhileCc") && mainSrc.contains("isCrowdControlled(") && mainSrc.contains("energyRecovStartedAtMs"), "TlrServerMain thiếu khóa CC/TTNL");
            check(mobLoopSrc.contains("!p.isCrowdControlled(now) && (needMasterBean || needPetBean)") && mobLoopSrc.contains("if (p.hp >= p.maxHp && p.mp >= p.maxMp)"), "MobZoneAiLoop thiếu khóa CC Auto-Bean hoặc tự ngắt TTNL 100%");
            check(!xaydaSrc.contains("if (p.chargingBigSkillUntilMs == 0L)") && !xaydaSrc.contains("writeByte(12); out.writeByte(1); out.writeByte(0);"), "Xayda #12 hủy tụ 0 broadcast nổ giả");
            check(!namekSrc.contains("if (p.chargingBigSkillUntilMs == 0L)") && namekSrc.indexOf("writeByte(22); out.writeByte(2);") != -1 && namekSrc.indexOf("writeByte(22); out.writeByte(2);") == namekSrc.lastIndexOf("writeByte(22); out.writeByte(2);"), "Namek #22 hủy tụ 0 broadcast hủy pose");
            check(cmdSrc.contains("p.chargingBigSkillUntilMs = 0L;"), "AdminChatCommandManager thiếu xóa chargingBigSkillUntilMs");
            check(aiiSrc.contains("this.e && !avc.b(this.f, this.g)"), "aii.java thiếu khóa Thôi miên");
            check(v2Src.contains("ov.isSleepActive(now)") && v2Src.contains("ov.isTroiBoundActive(now)") && !v2Src.contains("isCoCastSelfBuffPose") && v2Src.contains("QCKK_CHARGE_MS = 4000") && v2Src.contains("MAKANKOSAPPO_CHARGE_MS = 3000") && v2Src.contains("boolean stillSleeping = !target.q()") && v2Src.contains("if (!bossNonPk && stillSleeping)"), "V2SkillEngine thiếu CC/4s/3s/stillSleeping");
            check(abjSrc.contains("me.v.e") && abjSrc.contains("me.v.k") && abjSrc.contains("QCKK_CHARGE_MS") && abjSrc.contains("MAKANKOSAPPO_CHARGE_MS") && abjSrc.contains("isChargingBigSkillPose(me)") && abjSrc.contains("isChannelingTtnl(me)") && !abjSrc.contains("case cl:") && !abjSrc.contains("case cm:"), "abj.java thiếu khóa CC/Auto tụ lực/TTNL");
            check(abxSrc.contains("isMoveBlocked(pl)") && abxSrc.contains("isChargingBigSkillPose(pl)") && abxSrc.contains("dismissLocalTtnl") && !abxSrc.substring(abxSrc.indexOf("private boolean p()"), abxSrc.indexOf("private void q()")).contains("case cm:") && mtaSrc.contains("isPlayerStunned(me)"), "abx/MoveThenAttackAbh thiếu khóa CC/TTNL");
            check(annSrc.contains("isChargingBigSkillPose(me)") && !annSrc.contains("case at:") && !annSrc.contains("case be:") && !annSrc.contains("case bf:") && annSrc.contains("dismissTroiIfReady") && annSrc.contains("dismissTtnlOnCast"), "ann.java thiếu khóa tụ lực/Trói/TTNL");
            check(angSrc.contains("isChargingBigSkillPose(me)") && angSrc.contains("dismissTroiIfReady") && angSrc.contains("dismissTtnlOnCast"), "ang.java thiếu khóa tụ lực/Trói/TTNL");
        } finally {
            bp.energyRecovUntilMs = 0L; bp.energyRecovStartedAtMs = 0L; bp.shieldUntilMs = 0L;
            TerrainAntiUndergroundGuard.onPlayerRemoved(bp.playerId);
        }
        return 10;
    }
}
