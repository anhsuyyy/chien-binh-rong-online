package tlr.server;

import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.zip.ZipFile;

/**
 * Kiểm thử khóa hồi quy cho:
 *  - Targeting kiểu NRO (NroTargetingHelper, ano, ajy, anf, aeq, ang, ann)
 *  - Tầm dx/dy, nhích mép, chống kẹt 2.5s/5s, vượt tường, chống nhấp nhả bay & Auto UI/Task (yk, MoveThenAttackAbh, abx, abj, aqt)
 *  - Vòm gió bay trắng (abr) & Hút đồ mượt không giật (aam)
 *  - Biên bù độ trễ mạng Boss/PvP + trần chống hack 1350px (CombatDamageEngine)
 */
public final class NroCombatTargetingSmokeTest {
    private NroCombatTargetingSmokeTest() {}

    private static void check(boolean cond, String msg) {
        if (!cond) {
            throw new IllegalStateException("NRO_COMBAT_SMOKE_FAIL: " + msg);
        }
    }

    public static int verifyAll(Path rootDir) throws Exception {
        int checks = 0;
        Path cli = rootDir.resolve("Client").resolve("patch_src");

        checks += verifyTargetingAndInput(cli);
        checks += verifyCombatMovementAndAuto(cli);
        checks += verifyFlyAuraAndItemPickup(cli);
        checks += verifyServerCombatRangeTolerance();

        Path gameJar = rootDir.resolve("Client").resolve("game.jar");
        if (Files.isRegularFile(gameJar)) {
            checks += verifyBuiltClientClasses(gameJar);
        }
        return checks;
    }

    private static int verifyTargetingAndInput(Path cli) throws Exception {
        List<String> helperLines = Files.readAllLines(cli.resolve("NroTargetingHelper.java"), StandardCharsets.UTF_8);
        String helperSrc = String.join("\n", helperLines);
        int tickIdx = helperSrc.indexOf("public static void tickPassiveFocus");
        String hotHelper = tickIdx > 0 ? helperSrc.substring(tickIdx) : "";
        check(helperLines.size() <= 380, "NroTargetingHelper.java vượt 380 dòng (" + helperLines.size() + ")");
        check(helperSrc.contains("tickPassiveFocus(") && helperSrc.contains("switchTarget(")
            && helperSrc.contains("autoFocusNearestForAttack(") && helperSrc.contains("autoFocusCombatTargetOnly(")
            && helperSrc.contains("manualFocusLocked") && helperSrc.contains("combatHoldUntilMs")
            && helperSrc.contains("afz.bc") && helperSrc.contains("d.f == 3")
            && helperSrc.contains("1.20f") && helperSrc.contains("0.85f") && helperSrc.contains("0.30f") && helperSrc.contains("0.35f")
            && helperSrc.contains("suppressAutoPickOnFocus") && helperSrc.contains("isInScreen(")
            && countOcc(helperSrc, "new Array") == 1 && tickIdx > 0
            && !hotHelper.contains("new ") && !helperSrc.contains("new Vector2")
            && !helperSrc.contains("new Rectangle") && !helperSrc.contains("iterator()"),
            "NroTargetingHelper thiếu logic chuẩn NRO hoặc vi phạm Zero-GC");

        String ajySrc = Files.readString(cli.resolve("ajy.java"), StandardCharsets.UTF_8);
        check(ajySrc.contains("NroTargetingHelper.tickPassiveFocus("), "ajy.render phải gọi NroTargetingHelper.tickPassiveFocus");

        String anfSrc = Files.readString(cli.resolve("anf.java"), StandardCharsets.UTF_8);
        check(anfSrc.contains("!NroTargetingHelper.isSuppressAutoPick()")
            && anfSrc.contains("NroTargetingHelper.onManualFocusSelected(")
            && anfSrc.contains("NroTargetingHelper.isPassiveFocusSwitch()")
            && !anfSrc.contains("entity.k == xq.k"),
            "anf.a(xy) thiếu guard isSuppressAutoPick / onManualFocusSelected hoặc còn return sớm xq.k");

        List<String> anoLines = Files.readAllLines(cli.resolve("ano.java"), StandardCharsets.UTF_8);
        String anoSrc = String.join("\n", anoLines);
        check(anoLines.size() <= 55 && anoSrc.contains("NroTargetingHelper.switchTarget("),
            "ano.java phải <= 55 dòng và gọi NroTargetingHelper.switchTarget");

        String aeqSrc = Files.readString(cli.resolve("aeq.java"), StandardCharsets.UTF_8);
        check(aeqSrc.contains("NroTargetingHelper.switchTarget(") && aeqSrc.contains("ang.handleAttackAction()"),
            "aeq.java phải gọi NroTargetingHelper.switchTarget và ang.handleAttackAction");

        String angSrc = Files.readString(cli.resolve("ang.java"), StandardCharsets.UTF_8);
        check(!angSrc.contains("autoFocusNearestForAttack") && angSrc.contains("markCombatAction()")
            && angSrc.contains("cur instanceof aba") && angSrc.contains("cur instanceof abg")
            && angSrc.contains("MoveThenPickItem.onItemSelected(")
            && angSrc.contains("MoveThenAttackAbh.isTrackingTarget("),
            "ang.java phải tắt autoFocusNearestForAttack và giữ chuẩn Attack/Enter/NPC/Item/Boss");

        String annSrc = Files.readString(cli.resolve("ann.java"), StandardCharsets.UTF_8);
        check(annSrc.contains("adz.a().af(") && !annSrc.contains("autoFocusCombatTargetOnly")
            && annSrc.contains("markCombatAction()") && annSrc.contains("canUseOffensiveSkillOnTarget("),
            "ann.java phải tắt autoFocusCombatTargetOnly và giữ logic đổi ô lần 1 / đánh mục tiêu đã focus lần 2");
        return 7;
    }

    private static int verifyCombatMovementAndAuto(Path cli) throws Exception {
        String ykSrc = Files.readString(cli.resolve("yk.java"), StandardCharsets.UTF_8);
        int ykHotIdx = ykSrc.indexOf("public static float querySolidTopBelow");
        if (ykHotIdx < 0) ykHotIdx = ykSrc.indexOf("private static float querySolidTopBelow");
        String ykHot = ykHotIdx > 0 ? ykSrc.substring(ykHotIdx) : ykSrc;
        check(ykSrc.contains("computeEffectiveCastRangeX(") && ykSrc.contains("computeEffectiveCastRangeY(")
            && ykSrc.contains("resolveOverlapNudgeX(") && ykSrc.contains("isTrackingTarget(")
            && ykSrc.contains("abj.markAutoCastSent(")
            && ykSrc.contains("2500L") && ykSrc.contains("0.52f") && ykSrc.contains("0.20f")
            && countOcc(ykSrc, "new RayCastCallback()") == 4 && ykHotIdx > 0
            && !ykHot.contains("new ") && ykSrc.contains("CB_SOLID_TOP"),
            "yk.java thiếu tách tầm X/Y, nhích mép, markAutoCastSent, chống kẹt 2.5s hoặc Zero-GC RayCast");

        String mtaSrc = Files.readString(cli.resolve("MoveThenAttackAbh.java"), StandardCharsets.UTF_8);
        check(mtaSrc.contains("computeEffectiveCastRangeX(") && mtaSrc.contains("computeEffectiveCastRangeY(")
            && mtaSrc.contains("isTrackingTarget(") && mtaSrc.contains("resolveOverlapNudgeX(")
            && mtaSrc.contains("abj.markAutoCastSent(")
            && mtaSrc.contains("2500L"),
            "MoveThenAttackAbh.java thiếu tầm X/Y, isTrackingTarget, markAutoCastSent, nhích mép hoặc chống kẹt 2.5s");

        String abxSrc = Files.readString(cli.resolve("abx.java"), StandardCharsets.UTF_8);
        check(abxSrc.contains("autoFlyGraceUntilMs") && abxSrc.contains("350L")
            && abxSrc.contains("this.l(0.14f)") && abxSrc.contains("blockedWallDir")
            && abxSrc.contains("this.blockedWallDir == wantDir")
            && abxSrc.contains("target.y <= pl.e().y + 0.05f") && abxSrc.contains("3000L")
            && abxSrc.contains("2500L") && abxSrc.contains("8000L")
            && abxSrc.contains("autoProgressMs"),
            "abx.java thiếu auto-fly vượt tường, grace 350ms chống tụt KI hoặc Auto 3s teleport / 2.5s đổi quái");

        String abjSrc = Files.readString(cli.resolve("abj.java"), StandardCharsets.UTF_8);
        check(abjSrc.contains("MoveThenAttackAbh.isTrackingTarget(") && abjSrc.contains("yk.isTrackingTarget(")
            && abjSrc.contains("markAutoCastSent(") && abjSrc.contains("AUTO_CAST_GUARD_UNTIL")
            && abjSrc.contains("me.t.p / 10L") && abjSrc.contains("me.aa")
            && abjSrc.contains("me.u.a(") && abjSrc.contains("!mob.f()") && abjSrc.contains("mob.j()"),
            "abj.java thiếu isTrackingTarget hoặc các fix chống kẹt Auto (cast guard, #22 10% KI, #7 khỉ, đổi chiêu, lọc mob chết)");

        String aqtSrc = Files.readString(cli.resolve("aqt.java"), StandardCharsets.UTF_8);
        check(aqtSrc.contains("this.innerRoot.add(this.chkAttackBoss)")
            && aqtSrc.contains("this.innerRoot.add(this.chkAvoidBoss)"),
            "aqt.java phải add cả chkAttackBoss và chkAvoidBoss vào innerRoot");

        String pickSrc = Files.readString(cli.resolve("MoveThenPickItem.java"), StandardCharsets.UTF_8);
        check(!pickSrc.contains("screen.b()") && pickSrc.contains("if (activeTask == null) return;"),
            "MoveThenPickItem tuyệt đối không được gọi screen.b() làm tắt Auto-Attack");
        int stunIdx = abxSrc.indexOf("V2SkillEngine.isPlayerStunned(pl)");
        int stunEnd = abxSrc.indexOf("this.wasStunFrozen = false;", stunIdx);
        check(stunIdx > 0 && stunEnd > stunIdx && !abxSrc.substring(stunIdx, stunEnd).contains("atk.b(false)"),
            "abx.java nhánh choáng không được gọi atk.b(false) tắt Auto");
        check(abxSrc.contains("Math.abs(this.m.x) > 0.08f") && abxSrc.contains("Math.abs(aeq.a().b.x) > 0.08f")
            && abxSrc.contains("if (this.hasManualMoveInput())"),
            "abx.java phải dùng deadzone 0.08f đồng bộ ở o(), r(), f() và hasManualMoveInput()");
        String v2Src = Files.readString(cli.resolve("V2SkillEngine.java"), StandardCharsets.UTF_8);
        int troiIdx = v2Src.indexOf("public V2TroiHoldComponent(");
        int troiEnd = v2Src.indexOf("public void dismiss()", troiIdx);
        check(troiIdx > 0 && troiEnd > troiIdx && !v2Src.substring(troiIdx, troiEnd).contains("atk.b(false)"),
            "V2TroiHoldComponent không được gọi atk.b(false) tắt Auto");
        check(ykSrc.contains("return atk.n();") && mtaSrc.contains("return atk.n();"),
            "yk.java và MoveThenAttackAbh.java phải trả atk.n() khi !sk.a() để không kẹt Auto");
        return 8;
    }

    private static int verifyFlyAuraAndItemPickup(Path cli) throws Exception {
        String abrSrc = Files.readString(cli.resolve("abr.java"), StandardCharsets.UTF_8);
        check(abrSrc.contains("-0.55f : -0.60f") && abrSrc.contains("pl.g().width * 0.6f + xOff")
            && abrSrc.contains("pl.ac().r.y") && abrSrc.contains("0.18f") && abrSrc.contains("0.36f") && abrSrc.contains("0.22f"),
            "abr.java phải căn vòm gió bay lùi âm chuẩn tlr103 & bám nhịp bobbing r.y");

        List<String> aamLines = Files.readAllLines(cli.resolve("aam.java"), StandardCharsets.UTF_8);
        String aamSrc = String.join("\n", aamLines);
        check(aamLines.size() <= 95 && aamSrc.contains("extends xv<aaj>")
            && aamSrc.contains("setGravityScale(0.0f)") && aamSrc.contains("0.35f")
            && aamSrc.contains("0.45f") && aamSrc.contains("16.0f")
            && aamSrc.contains("removeQueued") && aamSrc.contains("tmpDir") && aamSrc.contains("removeTask"),
            "aam.java thiếu fix chống giật hút đồ (<=95 dòng, tắt gravity, clamp speed, ngưỡng 0.35f, Zero-GC)");
        return 2;
    }

    private static int verifyServerCombatRangeTolerance() {
        check(CombatDamageEngine.BOSS_PVP_LATENCY_ALLOW_X == 90.0f
            && CombatDamageEngine.BOSS_PVP_LATENCY_ALLOW_Y == 65.0f
            && CombatDamageEngine.MAX_PLAYER_RANGED_DIST == 1350.0f
            && CombatDamageEngine.MAX_PLAYER_MELEE_STEP_DIST == 225.0f,
            "CombatDamageEngine sai hằng số biên độ trễ Boss/PvP hoặc trần chống hack");

        GameWorld.ZoneInstance z = new GameWorld.ZoneInstance(3, (byte) 0);
        PlayerAccount p1 = new PlayerAccount();
        p1.username = "__smoke_pvp1__";
        p1.initCharacter("KakarotTest", 1);
        p1.playerId = 7101;
        p1.mapId = 3;
        p1.zoneId = 0;
        p1.pkType = 3;
        p1.hp = 10_000L;
        p1.x = 600f;
        p1.y = 300f;

        PlayerAccount p2 = new PlayerAccount();
        p2.username = "__smoke_pvp2__";
        p2.initCharacter("VegetaTest", 3);
        p2.playerId = 7102;
        p2.mapId = 3;
        p2.zoneId = 0;
        p2.pkType = 3;
        p2.hp = 10_000L;
        p2.x = 1240f; // dx=640px vs Kamejoko maxRx=585px -> effDx=550 <= 585 (hợp lệ nhờ bù 90px)
        p2.y = 350f;  // dy=50px -> effDy=0

        z.players.add(p1);
        z.players.add(p2);
        long now = System.currentTimeMillis();
        check(CombatDamageEngine.resolveTargetPvpPlayerInRange(z, p1, 33, 1, 1, p2.playerId, now) == p2,
            "PvP Kamejoko trong biên bù độ trễ 90px phải đánh trúng");

        p2.x = 1960f; // dist = 1360 > MAX_PLAYER_RANGED_DIST (1350) -> phải bị chặn dù skill tầm rộng
        check(CombatDamageEngine.resolveTargetPvpPlayerInRange(z, p1, 42, 7, 1, p2.playerId, now) == null,
            "PvP vượt trần chống hack 1350px phải bị từ chối");

        // Kiểm tra melee step PvP (<= 225f) vs ngoài tầm (> 225f khi ngoài maxRx+90)
        p1.x = 600f; p1.y = 300f;
        p2.x = 800f; p2.y = 300f; // dist = 200 <= 225 (effDx=110 <= 185 cũng hit, thử với dx=220 & dy=130 -> effDx=130<=185; thử x=810, y=420 -> dy=120, effDy=55<=170)
        check(CombatDamageEngine.resolveTargetPvpPlayerInRange(z, p1, 1, 1, 1, p2.playerId, now) == p2,
            "PvP cận chiến trong 225px phải đánh trúng");
        p1.x = 600f; p1.y = 300f;
        p2.x = 920f; p2.y = 300f; // dx=320 > maxRx(185)+90(275) và > 225
        check(CombatDamageEngine.resolveTargetPvpPlayerInRange(z, p1, 1, 1, 1, p2.playerId, now) == null,
            "PvP cận chiến ngoài tầm + bù trễ phải bị từ chối");

        // Unit test thực tế cho resolveTargetBossInRange
        BossAiManager.initBosses();
        WorldConfig.WorldBossSpec spec = WorldConfig.WORLD_BOSSES.get(0);
        BossAiManager.BossRuntime rt = BossAiManager.getRuntimeByWorldBossId(spec.id);
        check(rt != null, "Không tìm thấy BossRuntime mẫu để kiểm thử");
        byte oldState = rt.state;
        byte oldPk = rt.actor.pkType;
        long oldHp = rt.actor.hp;
        int oldMap = rt.actor.mapId;
        byte oldZone = rt.actor.zoneId;
        float oldX = rt.actor.x, oldY = rt.actor.y;
        try {
            rt.state = BossAiManager.STATE_ACTIVE;
            rt.actor.pkType = 3;
            rt.actor.hp = 100_000L;
            rt.actor.mapId = z.mapId;
            rt.actor.zoneId = z.zoneId;
            rt.actor.x = 600f;
            rt.actor.y = 300f;

            p1.x = 1240f; p1.y = 350f;
            check(CombatDamageEngine.resolveTargetBossInRange(z, p1, 33, 1, 1, rt.actor.playerId) == rt,
                "Boss Kamejoko trong biên bù độ trễ 90/65px phải đánh trúng");

            p1.x = 1960f; p1.y = 300f; // dist = 1360 > 1350 anti-hack
            check(CombatDamageEngine.resolveTargetBossInRange(z, p1, 42, 7, 1, rt.actor.playerId) == null,
                "Boss vượt trần chống hack 1350px phải bị từ chối");

            p1.x = 920f; p1.y = 300f; // melee ngoài 225 & ngoài 185+90
            check(CombatDamageEngine.resolveTargetBossInRange(z, p1, 1, 1, 1, rt.actor.playerId) == null,
                "Boss cận chiến quá xa phải bị từ chối");
        } finally {
            rt.state = oldState;
            rt.actor.pkType = oldPk;
            rt.actor.hp = oldHp;
            rt.actor.mapId = oldMap;
            rt.actor.zoneId = oldZone;
            rt.actor.x = oldX;
            rt.actor.y = oldY;
        }
        return 3;
    }

    private static int verifyBuiltClientClasses(Path gameJar) throws Exception {
        try (ZipFile zf = new ZipFile(gameJar.toFile())) {
            for (String entry : new String[]{"NroTargetingHelper.class", "aam.class", "aam$1.class", "ano.class", "ano$1.class"}) {
                check(zf.getEntry(entry) != null, "Client/game.jar thiếu " + entry);
            }
        }
        try (URLClassLoader cl = new URLClassLoader(new URL[]{gameJar.toUri().toURL()}, null)) {
            Class<?> helper = Class.forName("NroTargetingHelper", false, cl);
            Class<?> ajxCls = Class.forName("ajx", false, cl);
            Class<?> xyCls = Class.forName("xy", false, cl);
            Method mTick = helper.getMethod("tickPassiveFocus", ajxCls, float.class);
            Method mSw = helper.getMethod("switchTarget", ajxCls);
            Method mAtk = helper.getMethod("autoFocusNearestForAttack", ajxCls);
            Method mComb = helper.getMethod("autoFocusCombatTargetOnly", ajxCls);
            Method mManual = helper.getMethod("onManualFocusSelected", xyCls);
            check(mTick != null && mSw != null && mAtk != null && mComb != null && mManual != null,
                "NroTargetingHelper.class thiếu method công khai");

            Class<?> ykCls = Class.forName("yk", false, cl);
            Class<?> abhCls = Class.forName("abh", false, cl);
            Method mRx = ykCls.getMethod("computeEffectiveCastRangeX", abhCls);
            Method mRy = ykCls.getMethod("computeEffectiveCastRangeY", abhCls);
            check(mRx != null && mRy != null, "yk.class thiếu computeEffectiveCastRangeX/Y");

            Class<?> aamCls = Class.forName("aam", false, cl);
            Class<?> aajCls = Class.forName("aaj", false, cl);
            Constructor<?> aamCtor = aamCls.getConstructor(aajCls);
            Method aamStart = aamCls.getMethod("a", abhCls);
            check(aamCtor != null && aamStart != null, "aam.class sai chữ ký constructor/method");

            Class<?> anoCls = Class.forName("ano", false, cl);
            Class<?> acwCls = Class.forName("acw", false, cl);
            check(anoCls.getConstructor(acwCls) != null, "ano.class sai chữ ký constructor");
        }
        return 2;
    }

    private static int countOcc(String src, String needle) {
        int count = 0, idx = 0;
        while ((idx = src.indexOf(needle, idx)) >= 0) {
            count++;
            idx += needle.length();
        }
        return count;
    }
}
