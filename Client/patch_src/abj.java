import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.utils.Array;
import java.util.Arrays;

/**
 * Patched PlayerAttack (abj in tlr103):
 *  1. Fixes l() to return true horizontal cast radius (yk.computeEffectiveCastRangeMeters).
 *  2. Skips white-HP non-PK Bosses / non-attackable players and dead/invisible/dying entities during Auto-Attack (p()).
 *  3. Prevents Auto deadlocks: #22 Makankosappo >= 10% MaxKI, no suicide #12, no monkey-recast #7,
 *     HP > 10% check for Kaioken, Trói guard #47, 2.6s/450ms cast guard, 200ms optimistic switch, and HUD slot priority.
 */
@SuppressWarnings({"rawtypes", "unchecked"})
public class abj extends xv {
    private static final long[] AUTO_CAST_GUARD_UNTIL = new long[64];
    private static final int MAX_SKIP = 16;
    private static final int[] SKIP_TARGET_IDS = new int[MAX_SKIP];
    private static final long[] SKIP_TARGET_UNTIL = new long[MAX_SKIP];
    private static final long[] SKIP_TARGET_AT = new long[MAX_SKIP];

    private aht i;
    private boolean j = false;
    private boolean k = true;
    private long lastBossAvoidReqMs = 0L;
    private long lastSkillSwitchMs = 0L;
    private final Vector2 tmpTeleTarget = new Vector2();

    public abj(abh player) {
        super(player);
    }

    private static int skipKey(xq kind, int entityId) {
        return ((kind != null ? kind.ordinal() : 0) << 24) ^ (entityId & 0x00FFFFFF);
    }

    public static void markTargetUnreachable(xy target, long durationMs) {
        if (target == null || durationMs <= 0L || (target.k != xq.j && target.k != xq.a)) {
            return;
        }
        long now = System.currentTimeMillis();
        long until = now + durationMs;
        int id = skipKey(target.k, target.a);
        int bestIdx = 0;
        long oldestUntil = Long.MAX_VALUE;
        for (int i = 0; i < MAX_SKIP; i++) {
            if (SKIP_TARGET_UNTIL[i] > now && SKIP_TARGET_IDS[i] == id) {
                SKIP_TARGET_UNTIL[i] = until;
                SKIP_TARGET_AT[i] = now;
                return;
            }
            if (SKIP_TARGET_UNTIL[i] <= now) {
                bestIdx = i;
                oldestUntil = -1L;
                break;
            }
            if (SKIP_TARGET_UNTIL[i] < oldestUntil) {
                oldestUntil = SKIP_TARGET_UNTIL[i];
                bestIdx = i;
            }
        }
        SKIP_TARGET_IDS[bestIdx] = id;
        SKIP_TARGET_UNTIL[bestIdx] = until;
        SKIP_TARGET_AT[bestIdx] = now;
    }

    public static boolean isTargetSkipped(xq kind, int entityId, long now) {
        int key = skipKey(kind, entityId);
        for (int i = 0; i < MAX_SKIP; i++) {
            if (SKIP_TARGET_UNTIL[i] > now && SKIP_TARGET_IDS[i] == key) {
                return true;
            }
        }
        return false;
    }

    private static int findSkipSlot(xq kind, int entityId, long now) {
        int key = skipKey(kind, entityId);
        for (int i = 0; i < MAX_SKIP; i++) {
            if (SKIP_TARGET_UNTIL[i] > now && SKIP_TARGET_IDS[i] == key) {
                return i;
            }
        }
        return -1;
    }

    private static void clearSkippedTarget(xq kind, int entityId) {
        int key = skipKey(kind, entityId);
        for (int i = 0; i < MAX_SKIP; i++) {
            if (SKIP_TARGET_IDS[i] == key && SKIP_TARGET_UNTIL[i] > 0L) {
                SKIP_TARGET_UNTIL[i] = 0L;
                SKIP_TARGET_AT[i] = 0L;
                SKIP_TARGET_IDS[i] = Integer.MIN_VALUE;
            }
        }
    }

    public static void clearSkippedTargets() {
        Arrays.fill(SKIP_TARGET_IDS, Integer.MIN_VALUE);
        Arrays.fill(SKIP_TARGET_UNTIL, 0L);
        Arrays.fill(SKIP_TARGET_AT, 0L);
    }

    public static void markAutoCastSent(int skillId) {
        if (skillId < 0 || skillId >= AUTO_CAST_GUARD_UNTIL.length) {
            return;
        }
        long now = System.currentTimeMillis();
        if (skillId == 9) {
            AUTO_CAST_GUARD_UNTIL[skillId] = now + V2SkillEngine.QCKK_CHARGE_MS + 300L;
        } else if (skillId == 22) {
            AUTO_CAST_GUARD_UNTIL[skillId] = now + V2SkillEngine.MAKANKOSAPPO_CHARGE_MS + 300L;
        } else if (skillId == 7 || skillId == 43
                || skillId == 16 || skillId == 3 || skillId == 46
                || skillId == 37 || skillId == 21
                || (skillId >= 28 && skillId <= 32)) {
            AUTO_CAST_GUARD_UNTIL[skillId] = now + 2600L;
        } else {
            AUTO_CAST_GUARD_UNTIL[skillId] = now + 450L;
        }
        abh me = abh.aa();
        if (me != null && me.ad() != null) {
            me.ad().resetAutoStuckState();
        }
    }

    private static boolean isAutoCastGuarded(int skillId, long now) {
        return skillId >= 0 && skillId < AUTO_CAST_GUARD_UNTIL.length && now < AUTO_CAST_GUARD_UNTIL[skillId];
    }

    @Override
    protected void b(float dt) {
        if (!((abh) this.b).equals(abh.aa())) {
            return;
        }
        AutoSettingsExt.ensureLoaded();
        this.tickAvoidBossIfNeeded();
        this.p();
    }

    private void tickAvoidBossIfNeeded() {
        if (!AutoSettingsExt.avoidBoss) {
            return;
        }
        abh me = (abh) this.b;
        if (me == null || me.q() || !(me.b instanceof ajx)) {
            return;
        }
        ajx screen = (ajx) me.b;
        abh nearestBoss = null;
        float minBossDist = Float.MAX_VALUE;
        Array<abh> players = screen.n();
        if (players != null) {
            for (int idx = 0, n = players.size; idx < n; idx++) {
                abh other = players.get(idx);
                if (other == null || other.a < 100_000 || !other.f() || other.q() || other.j()) continue;
                float d = other.c((xv) me);
                if (d < minBossDist) {
                    minBossDist = d;
                    nearestBoss = other;
                }
            }
        }
        if (nearestBoss == null) {
            return;
        }
        // Clear target if currently focused on a Boss while Né Boss is active
        if (screen.c instanceof abh && ((abh) screen.c).a >= 100_000) {
            screen.g();
        }
        long now = System.currentTimeMillis();
        if (now - this.lastBossAvoidReqMs >= 3500L) {
            this.lastBossAvoidReqMs = now;
            AutoSettingsExt.requestSafeBossFreeZone();
        }
        // Fallback kiting if map only has 1 zone or all zones have Bosses: stay > 7.8m (780px) away!
        if (minBossDist < 7.8f && screen.h() != null) {
            float mapW = ((float) screen.h().m) / xk.f;
            float midX = mapW * 0.5f;
            float safeX = (nearestBoss.e().x < midX) ? Math.max(midX + 3.0f, mapW - 2.6f) : Math.min(midX - 3.0f, 2.6f);
            me.ad().a(safeX, me.e().y, false);
        }
    }

    public void b(boolean autoAttack) {
        boolean prev = this.j;
        this.j = autoAttack;
        if (((abh) this.b).ad) {
            this.j = false;
        }
        if (this.b != null && this.b.equals(abh.aa()) && (!this.j || !prev)) {
            this.lastSkillSwitchMs = 0L;
            Arrays.fill(AUTO_CAST_GUARD_UNTIL, 0L);
            clearSkippedTargets();
            if (((abh) this.b).ad() != null) {
                ((abh) this.b).ad().resetAutoStuckState();
            }
        }
    }

    public void k() {
        if (!((abh) this.b).equals(abh.aa())) {
            return;
        }
        this.b(!this.j);
        adz.a().b(this.j);
    }

    public void a(aht mobTpl) {
        this.i = mobTpl;
    }

    public void c(boolean allowTeleportItem) {
        this.k = allowTeleportItem;
    }

    private boolean isAutoSkillEligible(abh me, aje sk, long now) {
        if (sk == null || sk.at == null || sk.au == null) {
            return false;
        }
        int sid = sk.at.a;
        if (sk.at.c == 3 || !sk.a() || !this.a(sk) || isAutoCastGuarded(sid, now)) {
            return false;
        }
        switch (sid) {
            case 12: // Tự phát nổ: không bao giờ tự sát trong Auto
                return false;
            case 7: // Hóa Khỉ: tránh spam khi đang hóa khỉ
                return !me.aa;
            case 6:
            case 40: // Kaioken: Server cần HP > 10% MaxHP
                return me.t.j > Math.max(1L, me.t.o / 10L);
            case 47: // Trói: không lặp lại khi đang giữ Trói
                return !V2SkillEngine.isHoldingTroi(me);
            case 28:
            case 29:
            case 30:
            case 31:
            case 32: // Biến hình
                return me.ab == 0;
            case 21:
            case 37: // Tái tạo NL
                return me.t() <= 50.0f;
            default:
                return true;
        }
    }

    private static boolean isCrowdControlled(abh me) {
        if (me == null || me.q()) {
            return false;
        }
        if (V2SkillEngine.isPlayerStunned(me)) {
            return true;
        }
        if (me.v == null) {
            return false;
        }
        return me.v.c()
            || (me.v.e && !avc.b(me.v.f, me.v.g))
            || (me.v.k && !avc.b(me.v.l, me.v.m));
    }

    private void p() {
        if (!this.j) {
            return;
        }
        abh me = (abh) this.b;
        if (me == null || me.q() || me.t == null || me.u == null
                || isCrowdControlled(me) || V2SkillEngine.isChargingBigSkillPose(me)
                || abx.isChannelingTtnl(me)
                || !(me.b instanceof ajx)) {
            return;
        }
        ajx screen = (ajx) me.b;
        long now = System.currentTimeMillis();
        // Restore persisted target mob template on map load if needed
        if (this.i == null && AutoSettingsExt.targetMobTemplateId > 0) {
            Array<aat> mobs = screen.o();
            if (mobs != null) {
                for (int idx = 0, n = mobs.size; idx < n; idx++) {
                    aat mob = mobs.get(idx);
                    if (mob != null && mob.aa() != null && mob.aa().a == AutoSettingsExt.targetMobTemplateId) {
                        this.i = mob.aa();
                        break;
                    }
                }
            }
        }
        xy cur = screen.c;
        if (cur != null && isTargetSkipped(cur.k, cur.a, now)) {
            cur = null;
            screen.g();
        }
        if (cur != null) {
            if (!cur.f() || cur.q() || cur.j()) {
                cur = null;
            } else if (cur.k == xq.g) {
                cur = null;
            } else if (cur.k == xq.a) {
                if (!(cur instanceof abh)) {
                    cur = null;
                } else {
                    abh abhCur = (abh) cur;
                    boolean isBossEntity = (abhCur.a >= 100_000);
                    if (abhCur.a < 0 || abhCur.ak == 2 || abhCur.s) {
                        cur = null; // Never auto-attack Disciples, hidden, or vanished players!
                    } else if (isBossEntity && (!AutoSettingsExt.attackBoss || AutoSettingsExt.avoidBoss || !this.a(abhCur))) {
                        cur = null;
                    } else if (!isBossEntity && (aek.af || !this.a(abhCur))) {
                        cur = null;
                    }
                }
            } else if (cur.k == xq.j) {
                if (!AutoSettingsExt.attackMob) {
                    cur = null;
                } else if (this.i != null && ((aat) cur).aa() != this.i) {
                    cur = null;
                }
            } else {
                cur = null;
            }
        }
        if (cur == null || !cur.f() || (cur.k != xq.j && cur.k != xq.a) || cur.q() || cur.j()) {
            // 1. Check Bosses (when Đánh Boss is checked and Né Boss is off) OR PK Players (when Không đánh người is unchecked)
            abh bestOther = null;
            float bestDist = Float.MAX_VALUE;
            Array<abh> players = screen.n();
            if (players != null) {
                for (int idx = 0, n = players.size; idx < n; idx++) {
                    abh other = players.get(idx);
                    if (other == null || other.a < 0 || !other.f() || other.q() || other.j()
                            || other.ak == 2 || other.s || other.ah() || isTargetSkipped(xq.a, other.a, now)) {
                        continue;
                    }
                    boolean isBossEntity = (other.a >= 100_000);
                    if (isBossEntity) {
                        if (!AutoSettingsExt.attackBoss || AutoSettingsExt.avoidBoss) continue;
                    } else {
                        if (aek.af) continue;
                    }
                    float d = other.c((xv) me);
                    if (d < bestDist && this.a(other)) {
                        bestDist = d;
                        bestOther = other;
                    }
                }
            }
            if (bestOther != null) {
                cur = bestOther;
                if (screen.c != cur) {
                    bestOther.m();
                }
            }
            // 2. Check Mobs (when Đánh Quái is checked)
            if (cur == null && AutoSettingsExt.attackMob) {
                Array<aat> mobs = screen.o();
                if (mobs == null || mobs.isEmpty()) {
                    return;
                }
                float bestMobDist = Float.MAX_VALUE;
                aat nearestMob = null;
                aat fallbackMob = null;
                long earliestSkipUntil = Long.MAX_VALUE;
                long fallbackSkippedAt = 0L;
                float fallbackDist = Float.MAX_VALUE;
                for (int idx = 0, n = mobs.size; idx < n; idx++) {
                    aat mob = mobs.get(idx);
                    if (mob == null || !mob.f() || mob.q() || mob.j()
                            || (this.i != null && (mob.aa() == null || !mob.aa().equals(this.i)))) {
                        continue;
                    }
                    float d = mob.c(me);
                    int skipSlot = findSkipSlot(xq.j, mob.a, now);
                    if (skipSlot >= 0) {
                        long skipUntil = SKIP_TARGET_UNTIL[skipSlot];
                        if (skipUntil < earliestSkipUntil || (skipUntil == earliestSkipUntil && d < fallbackDist)) {
                            earliestSkipUntil = skipUntil;
                            fallbackSkippedAt = SKIP_TARGET_AT[skipSlot];
                            fallbackMob = mob;
                            fallbackDist = d;
                        }
                        continue;
                    }
                    if (d <= bestMobDist) {
                        nearestMob = mob;
                        bestMobDist = d;
                    }
                }
                if (nearestMob == null && fallbackMob != null && (now - fallbackSkippedAt) >= 1500L) {
                    clearSkippedTarget(xq.j, fallbackMob.a);
                    nearestMob = fallbackMob;
                }
                if (nearestMob == null || !nearestMob.f() || nearestMob.q() || nearestMob.j()) {
                    return;
                }
                cur = nearestMob;
                if (screen.c != cur) {
                    nearestMob.m();
                }
                if (this.k && afz.bw > 0) {
                    this.tmpTeleTarget.set(
                        nearestMob.e().x + nearestMob.g().width / 2.0f * (float) (nearestMob.e().x < me.e().x ? 1 : -1),
                        nearestMob.e().y - nearestMob.g().height / 2.0f + me.g().height / 2.0f
                    );
                    TerrainFloorGuard.clampTeleportTarget(me, screen.h(), this.tmpTeleTarget);
                    adz.a().a(this.tmpTeleTarget.x, this.tmpTeleTarget.y);
                }
            }
            if (cur == null) {
                return;
            }
        }

        switch (me.h()) {
            case q:
            case de:
            case o:
            case db:
            case dc:
            case dd:
            case m: {
                aje activeSk = me.u.a;
                aje bestReady = null;
                boolean bestIsBuffOrAoe = false;
                for (int idx = 0; idx < aek.ae.length; idx++) {
                    if (!aek.ae[idx]) continue;
                    aje sk = this.b(idx);
                    if (!this.isAutoSkillEligible(me, sk, now)) continue;
                    boolean skIsBuffOrAoe = (sk.at.c == 4 || sk.at.c == 6 || sk.at.c == 9);
                    if (bestReady == null
                            || (skIsBuffOrAoe && !bestIsBuffOrAoe)
                            || (skIsBuffOrAoe == bestIsBuffOrAoe && sk.au.l > bestReady.au.l)) {
                        bestReady = sk;
                        bestIsBuffOrAoe = skIsBuffOrAoe;
                    }
                }

                boolean activeEnabledAndReady = false;
                if (this.isAutoSkillEligible(me, activeSk, now)) {
                    for (int idx = 0; idx < aek.ae.length; idx++) {
                        if (!aek.ae[idx]) continue;
                        aje sk = this.b(idx);
                        if (sk != null && (sk.equals(activeSk) || (sk.at != null && activeSk.at != null && sk.at.a == activeSk.at.a))) {
                            activeEnabledAndReady = true;
                            break;
                        }
                    }
                }

                if (bestReady != null) {
                    if (bestIsBuffOrAoe) {
                        markAutoCastSent(bestReady.at.a);
                        adz.a().a(bestReady.at.c, bestReady.at.a, -1, -1);
                        return;
                    }
                    boolean sameAsActive = (activeSk != null && activeSk.at != null
                        && (bestReady.equals(activeSk) || bestReady.at.a == activeSk.at.a));
                    boolean shouldSwitch = !sameAsActive
                        && (!activeEnabledAndReady || (activeSk.au != null && bestReady.au.l > activeSk.au.l));
                    if (shouldSwitch && (now - this.lastSkillSwitchMs) >= 200L) {
                        this.lastSkillSwitchMs = now;
                        me.u.a(bestReady.at.a);
                        adz.a().af(bestReady.at.a);
                        activeSk = me.u.a;
                        if (activeSk != null && activeSk.at != null && activeSk.at.a == bestReady.at.a) {
                            activeEnabledAndReady = true;
                        }
                    }
                }
                if (activeEnabledAndReady && activeSk != null && activeSk.at != null
                        && (activeSk.at.c == 4 || activeSk.at.c == 6 || activeSk.at.c == 9)) {
                    markAutoCastSent(activeSk.at.a);
                    adz.a().a(activeSk.at.c, activeSk.at.a, -1, -1);
                    return;
                }
                if (activeEnabledAndReady && activeSk != null) {
                    if (cur != null && cur.k == xq.a && cur instanceof abh) {
                        if (!MoveThenAttackAbh.isTrackingTarget((abh) cur)) {
                            screen.a(new MoveThenAttackAbh((abh) cur));
                        }
                    } else if (cur instanceof aat) {
                        if (!yk.isTrackingTarget((aat) cur)) {
                            screen.d();
                        }
                    } else {
                        screen.d();
                    }
                }
                break;
            }
            default:
                break;
        }
    }

    public boolean a(abh other) {
        if (other == null) {
            return false;
        }
        abh me = (abh) this.b;
        if (me == null || me.equals(other)) {
            return false;
        }
        if (other.ak == 2) {
            return false;
        }
        if (me.t == null || me.t.d == null) {
            return false;
        }
        if (other.a < 0) {
            int selSid = (me.u != null && me.u.a != null && me.u.a.at != null) ? me.u.a.at.a : -1;
            if (selSid != 42 && selSid != 45 && selSid != 47) return false;
            ajx scr = (xk.a != null) ? xk.a.a() : null;
            abh owner = (scr != null) ? scr.a(-other.a) : null;
            return owner != null && !me.equals(owner) && this.a(owner);
        }
        if (me.al != -1 && me.al == other.al) {
            return false;
        }
        if (me.am != -1 && me.am == other.am) {
            return false;
        }
        if (other.t == null || other.t.d == null) {
            return false;
        }
        boolean isSoloOpponent = (me.t.d.f == 1 && other.t.d.f == 1 && afz.bc != null && afz.bc.c == other.a);
        if (!isSoloOpponent && other.a > 0 && other.a < 100_000 && abn.isSameClanPlayer(other)) {
            return false;
        }
        if (other.an || other.ao) {
            return true;
        }
        switch (me.t.d.f) {
            case 1: {
                if (other.t.d.f == 1 && afz.bc != null && afz.bc.c == other.a) {
                    return true;
                }
                return other.t.d.f == 3 && !me.t.d.g;
            }
            case 0: {
                return other.t.d.f == 3 && !me.t.d.g;
            }
            case 2:
            case 4: {
                if (other.t.d.f == 3) {
                    return !me.t.d.g;
                }
                if (other.t.d.f == 2 || other.t.d.f == 4) {
                    if (afz.k != null && afz.k.a(other.a) != null) {
                        return false;
                    }
                    return afz.cm == null || afz.cm.a <= 0 || other.aq == null || other.aq.i <= 0 || afz.cm.a != other.aq.i;
                }
                return false;
            }
            case 3: {
                if (other.t.d.f == 0 || other.t.d.f == 2 || other.t.d.f == 1 || other.t.d.f == 4) {
                    return !other.t.d.g;
                }
                return true;
            }
        }
        return false;
    }

    public boolean b(abh other) {
        if (other == null) {
            return false;
        }
        abh me = (abh) this.b;
        if (me.equals(other) || isCrowdControlled(me)) {
            return false;
        }
        if (V2SkillEngine.isHoldingTroi(me) && !me.q() && !V2SkillEngine.isPlayerStunned(me)) {
            return true;
        }
        switch (me.h()) {
            case a:
            case b:
            case c:
            case d:
            case e:
            case f:
            case g:
            case h:
            case l:
            case r:
            case s:
            case t:
            case u:
            case v:
            case w:
            case x:
            case y:
            case z:
            case aa:
            case ab:
            case ac:
            case af:
            case ag:
            case ah:
            case ai:
            case aj:
            case ak:
            case al:
            case am:
            case an:
            case ao:
            case ad:
            case ae:
            case ap:
            case aq:
            case ar:
            case as:
            case au:
            case av:
            case aw:
            case ax:
            case ay:
            case az:
            case ba:
            case bb:
            case bc:
            case bd:
            case be:
            case bf:
            case bg:
            case bh:
            case bi:
            case bj:
            case bk:
            case bl:
            case bm:
            case bn:
            case bo:
            case bp:
            case bq:
            case br:
            case bs:
            case bt:
            case bu:
            case bv:
            case bw:
            case bx:
            case by:
            case bz:
            case ca:
            case cb:
            case cc:
            case cd:
            case ce:
            case cf:
            case cg:
            case ch:
            case ci:
            case cj:
            case ck:
            case cn:
            case co:
            case cp:
            case cq:
            case cr:
            case cs:
            case ct:
            case cu:
            case cv:
            case cw:
            case df:
            case dg:
            case dh:
            case di:
            case dj:
            case dk:
            case dl: {
                return false;
            }
            default:
                return true;
        }
    }

    public float l() {
        return yk.computeEffectiveCastRangeMeters((abh) this.b);
    }

    public aje b(int slotIdx) {
        if (slotIdx < 0) {
            return null;
        }
        ajx screen = (xk.a != null) ? xk.a.a() : null;
        ye canvas = (screen != null) ? screen.k() : null;
        anf hud = (canvas != null) ? canvas.bd() : null;
        if (hud != null && hud.b != null) {
            if (slotIdx < hud.b.length && hud.b[slotIdx] != null) {
                return hud.b[slotIdx].a();
            }
            return null;
        }
        abh me = abh.aa();
        if (me != null && me.u != null && me.u.b != null && slotIdx < me.u.b.size) {
            return me.u.b.get(slotIdx);
        }
        return null;
    }

    public boolean m() {
        return this.a(((abh) this.b).u.a);
    }

    public boolean a(aje sk) {
        if (sk == null || sk.au == null) {
            return false;
        }
        abh me = (abh) this.b;
        if (me == null || me.t == null) {
            return false;
        }
        long cost = 0L;
        switch (sk.au.d) {
            case 1:
                cost = sk.au.e;
                break;
            case 2:
                cost = (me.t.p / 100L) * (long) sk.au.e;
                break;
            case 3: {
                int sid = (sk.at != null) ? sk.at.a : -1;
                long minNeed = (sid == 22) ? Math.max(10L, me.t.p / 10L) : 1L;
                return me.t.k >= minNeed;
            }
            default:
                break;
        }
        return me.t.k >= cost;
    }

    public boolean n() {
        return this.j;
    }

    public aht o() {
        return this.i;
    }
}
