import com.badlogic.gdx.utils.Array;

/**
 * Patched PlayerAttack (abj in tlr103):
 *  1. Fixes l() to return the true horizontal cast radius (yk.computeEffectiveCastRangeMeters) instead of
 *     vanilla sqrt(rangeX^2 + rangeY^2) which inflated range and stopped players from walking into range!
 *  2. Skips white-HP non-PK Bosses / non-attackable players during Auto-Attack (p()).
 *  3. Uses MoveThenAttackAbh when Auto-Attack targets an attackable Boss/Player out of range.
 */
@SuppressWarnings({"rawtypes", "unchecked"})
public class abj extends xv {
    private aht i;
    private boolean j = false;
    private boolean k = true;
    private long lastBossAvoidReqMs = 0L;

    public abj(abh player) {
        super(player);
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
        for (abh other : screen.n()) {
            if (other == null || other.a < 100_000 || other.q()) continue;
            float d = other.c((xv) me);
            if (d < minBossDist) {
                minBossDist = d;
                nearestBoss = other;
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
        this.j = autoAttack;
        if (((abh) this.b).ad) {
            this.j = false;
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

    private void p() {
        if (!this.j) {
            return;
        }
        abh me = (abh) this.b;
        ajx screen = (ajx) me.b;
        // Restore persisted target mob template on map load if needed
        if (this.i == null && AutoSettingsExt.targetMobTemplateId > 0) {
            for (aat mob : screen.o()) {
                if (mob != null && mob.aa() != null && mob.aa().a == AutoSettingsExt.targetMobTemplateId) {
                    this.i = mob.aa();
                    break;
                }
            }
        }
        xy cur = screen.c;
        if (cur != null) {
            if (cur.k == xq.g) {
                cur = null;
            } else if (cur.k == xq.a) {
                if (!(cur instanceof abh)) {
                    cur = null;
                } else {
                    abh abhCur = (abh) cur;
                    boolean isBossEntity = (abhCur.a >= 100_000);
                    if (abhCur.a < 0) {
                        cur = null; // Never auto-attack Disciples!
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
            } else if (cur.q()) {
                cur = null;
            }
        }
        if (cur == null || (cur.k != xq.j && cur.k != xq.a) || cur.q()) {
            // 1. Check Bosses (when Đánh Boss is checked and Né Boss is off) OR PK Players (when Không đánh người is unchecked)
            float bestDist = Float.MAX_VALUE;
            for (abh other : screen.n()) {
                if (other == null || other.a < 0 || other.q() || other.ah()) continue;
                boolean isBossEntity = (other.a >= 100_000);
                if (isBossEntity) {
                    if (!AutoSettingsExt.attackBoss || AutoSettingsExt.avoidBoss) continue;
                } else {
                    if (aek.af) continue;
                }
                float d = other.c((xv) me);
                if (this.a(other) && d < bestDist) {
                    bestDist = d;
                    cur = other;
                    other.m();
                }
            }
            // 2. Check Mobs (when Đánh Quái is checked)
            if (cur == null && AutoSettingsExt.attackMob) {
                Array<aat> mobs = screen.o();
                if (mobs.isEmpty()) {
                    return;
                }
                float bestMobDist = 2.14748365E9f;
                aat nearestMob = null;
                for (aat mob : mobs) {
                    if (mob.q() || (this.i != null && !mob.aa().equals(this.i))) continue;
                    float d = mob.c(abh.aa());
                    if (d <= bestMobDist) {
                        nearestMob = mob;
                        bestMobDist = d;
                    }
                }
                if (nearestMob == null || nearestMob.q()) {
                    return;
                }
                nearestMob.m();
                cur = nearestMob;
                if (this.k && afz.bw > 0) {
                    adz.a().a(
                        nearestMob.e().x + nearestMob.g().width / 2.0f * (float) (nearestMob.e().x < me.e().x ? 1 : -1),
                        nearestMob.e().y - nearestMob.g().height / 2.0f + me.g().height / 2.0f
                    );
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
                aje activeSk = abh.aa().u.a;
                aje bestReady = null;
                for (int idx = 0; idx < aek.ae.length; idx++) {
                    if (!aek.ae[idx]) continue;
                    aje sk = this.b(idx);
                    if (sk == null || !sk.a() || sk.at.c == 3 || !this.a(sk)) continue;
                    boolean skip = false;
                    switch (sk.at.a) {
                        case 28:
                        case 29:
                        case 30:
                        case 31:
                        case 32:
                            if (me.ab != 0) skip = true;
                            break;
                        case 21:
                        case 37:
                            if (me.t() > 50.0f) skip = true;
                            break;
                        default:
                            break;
                    }
                    if (skip) continue;
                    if (bestReady == null || sk.au.l > bestReady.au.l) {
                        bestReady = sk;
                    }
                }

                boolean activeEnabledAndReady = false;
                if (activeSk != null && activeSk.a() && this.a(activeSk)) {
                    for (int idx = 0; idx < aek.ae.length; idx++) {
                        if (!aek.ae[idx]) continue;
                        aje sk = this.b(idx);
                        if (sk != null && sk.equals(activeSk)) {
                            activeEnabledAndReady = true;
                            break;
                        }
                    }
                }

                if (bestReady != null) {
                    if (bestReady.at.c == 4 || bestReady.at.c == 6 || bestReady.at.c == 9) {
                        // Self-buff / Non-target AoE (e.g. #43 Đẻ trứng, #46 Huýt sáo, #3 Thái Dương Hạ San, #16 Khiên NL, #7 Hóa Khỉ):
                        // Fire directly without switching active attack skill or stalling on target!
                        adz.a().a(bestReady.at.c, bestReady.at.a, -1, -1);
                        return;
                    }
                    if ((!activeEnabledAndReady || (activeSk != null && bestReady.au.l > activeSk.au.l)) && !bestReady.equals(activeSk)) {
                        adz.a().af(bestReady.at.a);
                    }
                }
                if (activeEnabledAndReady && activeSk != null && (activeSk.at.c == 4 || activeSk.at.c == 6 || activeSk.at.c == 9)) {
                    adz.a().a(activeSk.at.c, activeSk.at.a, -1, -1);
                    return;
                }
                if (activeEnabledAndReady || bestReady != null) {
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
        if (me.equals(other)) {
            return false;
        }
        if (other.ak == 2) {
            return false;
        }
        if (me.al != -1 && me.al == other.al) {
            return false;
        }
        if (me.am != -1 && me.am == other.am) {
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
                    return afz.cm == null || afz.cm.a != other.aq.i;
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
        if (me.equals(other)) {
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
            case cl:
            case cm:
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
        Array<aje> list = abh.aa().u.b;
        if (list != null && slotIdx < list.size) {
            aje sk = list.get(slotIdx);
            if (sk != null) {
                return sk;
            }
        }
        try {
            ann[] btns = xk.a.a().k().bd().b;
            if (btns != null && slotIdx < btns.length && btns[slotIdx] != null) {
                return btns[slotIdx].a();
            }
        } catch (Exception ignored) {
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
        long cost = 0L;
        switch (sk.au.d) {
            case 1:
                cost = sk.au.e;
                break;
            case 2:
                cost = (me.t.p / 100L) * (long) sk.au.e;
                break;
            case 3:
                cost = me.t.k;
                break;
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
