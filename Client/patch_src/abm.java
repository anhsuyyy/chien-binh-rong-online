import com.badlogic.gdx.graphics.g2d.Animation;
import com.badlogic.gdx.math.Interpolation;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.utils.Array;

/**
 * Patched PlayerModel (abm):
 *  1. Fixes Kaioken (#6, xp.ad / xp.ae) 2-frame fps=1 (1000ms/frame) pose-lock bug:
 *     runs "kaioken" & "kaioken_air" at fps=8 (~0.25s total) so Bosses & Players cleanly
 *     finish the Kaioken burst pose and return to xp.db / xp.de BEFORE firing subsequent
 *     beam/projectile skills — keeping bl2 == true and 100% of beam VFX intact!
 *  2. Adds a safe fallback frame if a custom/Boss CharacterData clip is empty, plus a
 *     0.95s throw-pose watchdog so packet overlap can NEVER permanently freeze a character
 *     in kamejoko_throw / big_bang_attack_throw / ki_blast_throw.
 */
@SuppressWarnings({"rawtypes", "unchecked"})
public class abm extends xz {
    private boolean s = ((abh) this.b).ai();
    private adb t;
    private int u = -1;
    private float v;
    private float w = this.s ? 0.6f : 0.7f;
    private float x;
    private float y;
    private float z;
    private float aa;
    private float ab = 0.18f;
    private float ac = 0.025f;
    private float ad;
    private boolean flyBobActive = false;
    private xp watchedThrowPose = null;
    private float watchedThrowSec = 0.0f;
    private acx troiHoldGroundTex = null;
    private acx troiHoldAirTex = null;

    public abm(xy entity) {
        super(entity);
        abh pl = (abh) entity;
        boolean dead = isDeadOrTomb(pl);
        float initScale = computeDesiredScale(pl, !dead && (pl.z || pl.aa), dead);
        float initDy = computeFootOffsetY(pl.w, initScale, dead);
        this.w = initScale;
        this.v = initScale;
        this.a(this.w, this.w);
        this.m = acv.h;
        this.n = acv.h;
        this.d.y = initDy;
        this.z = initDy;
        this.y = initDy;
    }

    private static boolean isDeadOrTomb(abh pl) {
        return pl != null && (pl.q() || pl.h() == xp.h);
    }

    private float computeDesiredScale(abh pl, boolean hugeOrMonkey, boolean dead) {
        int cid = pl != null ? pl.w : -1;
        if (dead) {
            boolean disc = pl != null && pl.ai();
            return disc ? 0.6f : 0.7f;
        }
        boolean monkey = (pl != null && pl.aa) || cid == 1;
        float base;
        if (monkey) {
            // Monkey Oozaru (cid=1) always uses full 1.0f scale so rig & poses never shift on chibi/disciple!
            base = 1.0f;
        } else {
            boolean disc = pl != null && pl.ai();
            base = hugeOrMonkey ? (disc ? 0.9f : 1.0f) : (disc ? 0.6f : 0.7f);
        }
        if (cid == 237) {
            // cid=237 sheet is 1500x1500 instead of 365x365
            base *= (365.0f / 1500.0f);
        }
        return base;
    }

    /**
     * Aligns character boot soles to the exact same ground contact baseline (-2.2px = -0.022m) as NPCs (off_e = -54)
     * across standard 365x365 sheets (eb=74.5), Grand Priest chibi (cid=241, eb=93), Buyon (cid=193, eb=67),
     * 1500x1500 Trunks (cid=237, eb=307), Monkey (cid=1, eb=74), and Disciples (scale=0.6)!
     */
    private static float computeFootOffsetY(int cid, float scale, boolean dead) {
        float emptyBelowPx;
        if (dead) {
            emptyBelowPx = 71.0f;
        } else if (cid == 241) {
            emptyBelowPx = 93.0f;
        } else if (cid == 193) {
            emptyBelowPx = 67.0f;
        } else if (cid == 237) {
            emptyBelowPx = 307.0f;
        } else if (cid == 210) {
            emptyBelowPx = 71.0f;
        } else {
            emptyBelowPx = 74.5f;
        }
        return -((emptyBelowPx * scale) / 100.0f + 0.022f);
    }

    private static boolean isLoopingSkillThrowOrBurstPose(xp pose) {
        if (pose == null) {
            return false;
        }
        switch (pose) {
            case ab:
            case ac:
            case ad:
            case ae:
            case ar:
            case as:
            case bc:
            case bd:
            case bt:
            case bu:
            case cb:
            case cc:
            case di:
            case dj: {
                return true;
            }
            default: {
                return false;
            }
        }
    }

    @Override
    protected void b(float dt) {
        abh plSync = (abh) this.b;
        if (plSync != null && this.u != plSync.w) {
            this.o();
        }
        if (plSync != null) {
            boolean dead = isDeadOrTomb(plSync);
            float expectedScale = computeDesiredScale(plSync, !dead && (plSync.z || plSync.aa), dead);
            float expectedDy = computeFootOffsetY(plSync.w, expectedScale, dead);
            if (dead) {
                if (Math.abs(this.v - expectedScale) > 0.001f
                        || Math.abs(this.p - expectedScale) > 0.001f
                        || Math.abs(this.d.y - expectedDy) > 0.001f
                        || this.x < 1.0f) {
                    this.b(false);
                }
            } else if (Math.abs(this.v - expectedScale) > 0.001f || Math.abs(this.y - expectedDy) > 0.001f) {
                this.b(plSync.z || plSync.aa);
            }
        }
        super.b(dt);
        if (this.p != this.v || this.q != this.v || Math.abs(this.d.y - this.y) > 0.0005f) {
            this.x += dt * 2.0f;
            if (this.x > 1.0f) {
                this.x = 1.0f;
            }
            float scl = Interpolation.sineOut.apply(this.w, this.v, this.x);
            this.a(scl, scl);
            this.d.y = (this.x >= 1.0f) ? this.y : Interpolation.sineOut.apply(this.z, this.y, this.x);
        }
        abh pl = (abh) this.b;
        xp curPose = pl.h();
        if (isLoopingSkillThrowOrBurstPose(curPose)) {
            if (curPose == this.watchedThrowPose) {
                this.watchedThrowSec += dt;
                if (this.watchedThrowSec >= 0.95f) {
                    this.watchedThrowSec = 0.0f;
                    pl.a(pl.x ? xp.de : xp.db);
                    curPose = pl.h();
                }
            } else {
                this.watchedThrowPose = curPose;
                this.watchedThrowSec = 0.0f;
            }
        } else {
            this.watchedThrowPose = null;
            this.watchedThrowSec = 0.0f;
        }

        if (isDeadOrTomb(pl)) {
            this.flyBobActive = false;
            this.aa = 0.0f;
            this.ac = 0.025f;
            this.ad = 0.0f;
            this.r.set(0.0f, 0.0f);
        } else {
            switch (curPose) {
                case de:
                case q: {
                    if (!this.flyBobActive) {
                        this.flyBobActive = true;
                        this.aa = 0.0f;
                        this.ac = 0.025f;
                        this.ad = 0.0f;
                    }
                    this.aa += dt;
                    float tNorm = this.aa / this.ab;
                    if (tNorm >= 1.0f) {
                        this.aa = 0.0f;
                        this.ac *= -1.0f;
                        this.ad = -this.ac;
                        tNorm = 0.0f;
                    }
                    this.r.y = Interpolation.sine.apply(this.ad, this.ac, tNorm);
                    break;
                }
                default: {
                    this.flyBobActive = false;
                    this.aa = 0.0f;
                    this.ac = 0.025f;
                    this.ad = 0.0f;
                    this.r.set(0.0f, 0.0f);
                    break;
                }
            }
        }
    }

    public void b(boolean huge) {
        abh pl = (abh) this.b;
        this.s = pl != null && pl.ai();
        boolean dead = isDeadOrTomb(pl);
        float target = computeDesiredScale(pl, !dead && (huge || (pl != null && (pl.z || pl.aa))), dead);
        float targetDy = computeFootOffsetY(pl != null ? pl.w : -1, target, dead);
        this.v = target;
        if (dead) {
            this.w = target;
            this.p = target;
            this.q = target;
            this.a(target, target);
            this.y = targetDy;
            this.z = targetDy;
            this.d.y = targetDy;
            this.x = 1.0f;
            return;
        }
        this.w = this.p;
        this.z = this.d.y;
        this.x = 0.0f;
        this.y = targetDy;
    }

    private add a(Array<acx> array, aif charData, String clipName, int fps, xp state, Animation.PlayMode playMode) {
        try {
            aie clip = charData != null && charData.b != null ? charData.b.get(clipName) : null;
            int[] frameIds = (clip != null && clip.b != null && clip.b.length > 0) ? clip.b : null;
            if (frameIds == null && charData != null && charData.b != null) {
                aie idleClip = charData.b.get("idle");
                if (idleClip != null && idleClip.b != null && idleClip.b.length > 0) {
                    frameIds = new int[]{idleClip.b[0]};
                }
            }
            if (frameIds != null) {
                for (int fid : frameIds) {
                    array.add(acx.a(fid));
                }
                add<acx> anim = new add<acx>(fps, array);
                anim.a(this.t);
                anim.setPlayMode(playMode);
                this.i.a(state, anim);
                return anim;
            }
        } catch (Exception ignored) {
        }
        return new add<acx>(fps, array);
    }

    public void o() {
        abh ownerPl = (abh) this.b;
        int cid = ownerPl.w;
        if (this.u == cid) {
            return;
        }
        this.u = cid;
        this.s = ownerPl.ai();
        boolean dead = isDeadOrTomb(ownerPl);
        float desiredScale = computeDesiredScale(ownerPl, !dead && (ownerPl.z || ownerPl.aa), dead);
        float desiredDy = computeFootOffsetY(cid, desiredScale, dead);
        this.v = desiredScale;
        this.w = desiredScale;
        this.a(desiredScale, desiredScale);
        this.y = desiredDy;
        this.z = desiredDy;
        this.d.y = desiredDy;
        this.x = 1.0f;

        Array<acx> array = new Array<acx>();
        aif charData = aif.a(cid);
        if (cid == 1) {
            this.troiHoldGroundTex = acx.a(100155);
            this.troiHoldAirTex = acx.a(100156);
        } else {
            this.troiHoldGroundTex = resolveLastClipFrame(charData, "melee_2", null);
            this.troiHoldAirTex = resolveLastClipFrame(charData, "melee_2_air", "melee_2");
        }
        aco onSkillAnimEnd = new aco() {
            @Override
            public void a() {
                abm.this.c(((xy) abm.this.b).h());
            }
        };
        aco onSimpleIdleEnd = new aco() {
            @Override
            public void a() {
                if (((abh) abm.this.b).x) {
                    ((xy) abm.this.b).a(xp.de);
                } else {
                    ((xy) abm.this.b).a(xp.db);
                }
            }
        };
        this.a(array, charData, "idle", 6, xp.db, Animation.PlayMode.LOOP);
        this.a(array, charData, "run", 15, xp.dc, Animation.PlayMode.LOOP);
        this.a(array, charData, "hurt", 5, xp.m, Animation.PlayMode.LOOP).a(onSimpleIdleEnd);
        this.a(array, charData, "jump", 14, xp.dd, Animation.PlayMode.LOOP);
        this.a(array, charData, "fall", 14, xp.o, Animation.PlayMode.LOOP);
        this.a(array, charData, "fly_up", 12, xp.de, Animation.PlayMode.LOOP);
        this.a(array, charData, "fly_move", 12, xp.q, Animation.PlayMode.LOOP);
        this.a(array, charData, "melee_1", 32, xp.r, Animation.PlayMode.LOOP).a(onSkillAnimEnd);
        this.a(array, charData, "melee_2", 32, xp.s, Animation.PlayMode.LOOP).a(onSkillAnimEnd);
        this.a(array, charData, "melee_3", 32, xp.t, Animation.PlayMode.LOOP).a(onSkillAnimEnd);
        this.a(array, charData, "melee_1_air", 32, xp.u, Animation.PlayMode.LOOP).a(onSkillAnimEnd);
        this.a(array, charData, "melee_2_air", 32, xp.v, Animation.PlayMode.LOOP).a(onSkillAnimEnd);
        this.a(array, charData, "melee_3_air", 32, xp.w, Animation.PlayMode.LOOP).a(onSkillAnimEnd);
        this.a(array, charData, "melee_crit", 25, xp.x, Animation.PlayMode.LOOP).a(onSkillAnimEnd);
        this.a(array, charData, "melee_crit_air", 25, xp.y, Animation.PlayMode.LOOP).a(onSkillAnimEnd);
        this.a(array, charData, "kamejoko_prepare", 15, xp.z, Animation.PlayMode.NORMAL);
        this.a(array, charData, "kamejoko_prepare_air", 15, xp.aa, Animation.PlayMode.NORMAL);
        this.a(array, charData, "kamejoko_throw", 15, xp.ab, Animation.PlayMode.LOOP);
        this.a(array, charData, "kamejoko_throw_air", 15, xp.ac, Animation.PlayMode.LOOP);
        // CRITICAL FIX: fps=8 (instead of fps=1) so 2-frame Kaioken finishes in ~0.25s and returns to idle!
        this.a(array, charData, "kaioken", 8, xp.ad, Animation.PlayMode.LOOP).a(onSkillAnimEnd);
        this.a(array, charData, "kaioken_air", 8, xp.ae, Animation.PlayMode.LOOP).a(onSkillAnimEnd);
        this.a(array, charData, "big_bang_attack_prepare", 15, xp.ba, Animation.PlayMode.NORMAL);
        this.a(array, charData, "big_bang_attack_prepare_air", 15, xp.bb, Animation.PlayMode.NORMAL);
        this.a(array, charData, "big_bang_attack_throw", 15, xp.bc, Animation.PlayMode.LOOP);
        this.a(array, charData, "big_bang_attack_throw_air", 15, xp.bd, Animation.PlayMode.LOOP);
        this.a(array, charData, "taiyoken", 3, xp.af, Animation.PlayMode.LOOP).a(onSkillAnimEnd);
        this.a(array, charData, "taiyoken_air", 3, xp.ag, Animation.PlayMode.LOOP).a(onSkillAnimEnd);
        this.a(array, charData, "god_bind_1", 15, xp.ah, Animation.PlayMode.LOOP);
        this.a(array, charData, "god_bind_2", 15, xp.ai, Animation.PlayMode.LOOP);
        this.a(array, charData, "god_bind_1_air", 15, xp.aj, Animation.PlayMode.LOOP);
        this.a(array, charData, "god_bind_2_air", 15, xp.ak, Animation.PlayMode.LOOP);
        this.a(array, charData, "kienzan_prepare", 30, xp.al, Animation.PlayMode.LOOP);
        this.a(array, charData, "kienzan_prepare_air", 30, xp.am, Animation.PlayMode.LOOP);
        this.a(array, charData, "kienzan_throw", 5, xp.an, Animation.PlayMode.LOOP).a(onSkillAnimEnd);
        this.a(array, charData, "kienzan_throw_air", 5, xp.ao, Animation.PlayMode.LOOP).a(onSkillAnimEnd);
        this.a(array, charData, "galick_ho_prepare", 15, xp.ap, Animation.PlayMode.LOOP);
        this.a(array, charData, "galick_ho_prepare_air", 15, xp.aq, Animation.PlayMode.LOOP);
        this.a(array, charData, "galick_ho", 15, xp.ar, Animation.PlayMode.LOOP);
        this.a(array, charData, "galick_ho_air", 15, xp.as, Animation.PlayMode.LOOP);
        this.a(array, charData, "genki_dama_prepare", 5, xp.at, Animation.PlayMode.NORMAL);
        this.a(array, charData, "genki_dama_throw", 5, xp.au, Animation.PlayMode.NORMAL).a(onSkillAnimEnd);
        this.a(array, charData, "genki_dama_go_up", 2, xp.av, Animation.PlayMode.NORMAL).a(new aco() {
            @Override
            public void a() {
                ((xy) abm.this.b).a(xp.at);
            }
        });
        this.a(array, charData, "final_flash_prepare", 12, xp.aw, Animation.PlayMode.NORMAL);
        this.a(array, charData, "final_flash_prepare_air", 12, xp.ax, Animation.PlayMode.NORMAL);
        this.a(array, charData, "final_flash", 12, xp.ay, Animation.PlayMode.NORMAL);
        this.a(array, charData, "final_flash_air", 12, xp.az, Animation.PlayMode.NORMAL);
        this.a(array, charData, "final_explosion_prepare", 5, xp.be, Animation.PlayMode.NORMAL);
        this.a(array, charData, "final_explosion_air_prepare", 5, xp.bf, Animation.PlayMode.NORMAL);
        this.a(array, charData, "final_explosion", 5, xp.bg, Animation.PlayMode.LOOP).a(onSkillAnimEnd);
        this.a(array, charData, "atomic_blast_prepare_1", 15, xp.bj, Animation.PlayMode.NORMAL);
        this.a(array, charData, "atomic_blast_prepare_2", 15, xp.bk, Animation.PlayMode.NORMAL);
        this.a(array, charData, "atomic_blast_throw_1", 15, xp.bl, Animation.PlayMode.NORMAL);
        this.a(array, charData, "atomic_blast_throw_2", 15, xp.bm, Animation.PlayMode.NORMAL);
        this.a(array, charData, "atomic_blast_prepare_1_air", 15, xp.bn, Animation.PlayMode.NORMAL);
        this.a(array, charData, "atomic_blast_prepare_2_air", 15, xp.bo, Animation.PlayMode.NORMAL);
        this.a(array, charData, "atomic_blast_throw_1_air", 15, xp.bp, Animation.PlayMode.NORMAL);
        this.a(array, charData, "atomic_blast_throw_2_air", 15, xp.bq, Animation.PlayMode.NORMAL);
        this.a(array, charData, "masenko_prepare", 15, xp.br, Animation.PlayMode.NORMAL);
        this.a(array, charData, "masenko_prepare_air", 15, xp.bs, Animation.PlayMode.NORMAL);
        this.a(array, charData, "masenko_throw", 15, xp.bt, Animation.PlayMode.LOOP);
        this.a(array, charData, "masenko_throw_air", 15, xp.bu, Animation.PlayMode.LOOP);
        this.a(array, charData, "ki_blast_prepare", 15, xp.bz, Animation.PlayMode.NORMAL);
        this.a(array, charData, "ki_blast_prepare_air", 15, xp.ca, Animation.PlayMode.NORMAL);
        this.a(array, charData, "ki_blast_throw", 15, xp.cb, Animation.PlayMode.LOOP);
        this.a(array, charData, "ki_blast_throw_air", 15, xp.cc, Animation.PlayMode.LOOP);
        this.a(array, charData, "multiple_explosion", 5, xp.bv, Animation.PlayMode.LOOP).a(onSkillAnimEnd);
        this.a(array, charData, "multiple_explosion_air", 5, xp.bw, Animation.PlayMode.LOOP).a(onSkillAnimEnd);
        this.a(array, charData, "shield", 5, xp.bx, Animation.PlayMode.LOOP);
        this.a(array, charData, "shield_air", 5, xp.by, Animation.PlayMode.LOOP);
        this.a(array, charData, "healing", 5, xp.cd, Animation.PlayMode.LOOP);
        this.a(array, charData, "healing_air", 5, xp.ce, Animation.PlayMode.LOOP);
        this.a(array, charData, "demon_wave_prepare", 5, xp.cf, Animation.PlayMode.LOOP);
        this.a(array, charData, "demon_wave_air_prepare", 5, xp.cg, Animation.PlayMode.LOOP);
        this.a(array, charData, "demon_wave", 5, xp.ch, Animation.PlayMode.LOOP).a(onSkillAnimEnd);
        this.a(array, charData, "demon_wave_air", 5, xp.ci, Animation.PlayMode.LOOP).a(onSkillAnimEnd);
        this.a(array, charData, "multi_ki_blast", 5, xp.cj, Animation.PlayMode.LOOP);
        this.a(array, charData, "multi_ki_blast_air", 5, xp.ck, Animation.PlayMode.LOOP);
        this.a(array, charData, "energy_recovery", 15, xp.cl, Animation.PlayMode.NORMAL);
        this.a(array, charData, "energy_recovery_air", 15, xp.cm, Animation.PlayMode.NORMAL);
        this.a(array, charData, "makankosappo_prepare", 15, xp.cn, Animation.PlayMode.NORMAL);
        this.a(array, charData, "makankosappo_air_prepare", 15, xp.co, Animation.PlayMode.NORMAL);
        this.a(array, charData, "makankosappo", 15, xp.cp, Animation.PlayMode.NORMAL);
        this.a(array, charData, "makankosappo_air", 15, xp.cq, Animation.PlayMode.NORMAL);
        this.a(array, charData, "lien_hoan_chuong_prepare_1", 15, xp.cr, Animation.PlayMode.NORMAL);
        this.a(array, charData, "lien_hoan_chuong_throw_1", 15, xp.cs, Animation.PlayMode.NORMAL);
        this.a(array, charData, "lien_hoan_chuong_prepare_2", 15, xp.ct, Animation.PlayMode.NORMAL);
        this.a(array, charData, "lien_hoan_chuong_throw_2", 15, xp.cu, Animation.PlayMode.NORMAL);
        this.a(array, charData, "transform_to_huge", 15, xp.cv, Animation.PlayMode.NORMAL);
        this.a(array, charData, "transform_to_huge_air", 15, xp.cw, Animation.PlayMode.NORMAL);
        this.a(array, charData, "eyes_laser", 15, xp.df, Animation.PlayMode.NORMAL);
        this.a(array, charData, "burning_attack_prepare", 15, xp.dg, Animation.PlayMode.NORMAL);
        this.a(array, charData, "burning_attack_prepare_air", 15, xp.dh, Animation.PlayMode.NORMAL);
        this.a(array, charData, "burning_attack_throw", 15, xp.di, Animation.PlayMode.LOOP);
        this.a(array, charData, "burning_attack_throw_air", 15, xp.dj, Animation.PlayMode.LOOP);
        this.a(array, charData, "transform_monkey", 15, xp.dk, Animation.PlayMode.NORMAL);
        this.a(array, charData, "transform_monkey_air", 15, xp.dl, Animation.PlayMode.NORMAL);
        this.a(array, charData, "death", 7, xp.h, Animation.PlayMode.LOOP);
    }

    @Override
    protected void a(Array<acx> array) {
        this.t = new adb() {
            @Override
            public void a(int frameIdx, float elapsed) {
                aje curSkill = ((abh) abm.this.b).u.c;
                abh pl = (abh) abm.this.b;
                if (curSkill != null && curSkill.at != null) {
                    switch (curSkill.at.a) {
                        case 20: {
                            for (ajb hit : pl.v.ak) {
                                aem.a().a(xm.bp);
                                Vector2 dir = hit.a.e().cpy().sub(pl.e()).nor();
                                Vector2 spawnPos = pl.e().cpy().add(dir.scl(1.25f));
                                acb dart = aew.a().a(20, hit, spawnPos.x, spawnPos.y);
                                ((ajx) pl.b).a((xv) dart);
                            }
                            pl.v.b();
                            break;
                        }
                        case 5: {
                            if (frameIdx != 0 || pl.v.ak.isEmpty()) {
                                break;
                            }
                            ajb hit = pl.v.ak.get(0);
                            acb dart = aew.a().a(5, hit, pl.e().x, pl.e().y + 1.0f);
                            ((ajx) pl.b).a((xv) dart);
                            pl.v.b();
                            break;
                        }
                        case 15: {
                            if (pl.v.ak.isEmpty()) {
                                break;
                            }
                            for (ajb hit : pl.v.ak) {
                                acb dart = aew.a().a(15, hit, pl.e().x, pl.e().y);
                                dart.a(new xv[]{new ace(dart).d(0.2f).e(avc.a(0.1f, 0.2f)).d(avc.a(pl.e(), 2.0f))});
                                ((ajx) pl.b).a((xv) dart);
                            }
                            pl.v.b();
                            break;
                        }
                        default: {
                            break;
                        }
                    }
                }
            }
        };
        this.o();
    }

    private void c(xp state) {
        aje curSkill = ((abh) this.b).u.c;
        abh pl = (abh) this.b;
        if (curSkill != null && curSkill.at != null) {
            int animId = curSkill.au != null ? curSkill.au.m : -1;
            switch (curSkill.at.a) {
                case 1:
                case 38:
                case 39:
                case 40: {
                    for (ajb hit : pl.v.ak) {
                        hit.a((xy) this.b);
                        if (hit.a != null && hit.a.f_()) {
                            zr spark = zr.t.obtain();
                            spark.a(pl.aa ? zr.s : zr.r, pl.aa ? 0.0f : 0.3f, pl.aa ? 0.0f : 0.2f);
                            spark.b(hit.a);
                            spark.c(((xy) this.b).i);
                            hit.a.a(new xv[]{spark});
                        }
                    }
                    pl.v.b();
                    break;
                }
                case 2:
                case 8:
                case 10:
                case 11:
                case 13:
                case 14:
                case 17: {
                    if (pl.v.ak.isEmpty()) {
                        break;
                    }
                    acb dart = new acb(curSkill.at.a, 1.0f, animId);
                    dart.a(new xv[]{new acf(dart).e(20.0f)});
                    dart.r = pl.v.ak.get(0).a;
                    dart.q.addAll(pl.v.ak);
                    dart.a(((xy) this.b).e(), 0.0f);
                    ((ajx) ((xy) this.b).b).a((xv) dart);
                    pl.v.b();
                    break;
                }
                case 9: {
                    acb dart = new acb(curSkill.at.a, pl.v.w, animId);
                    dart.a(new xv[]{new acf(dart)});
                    dart.r = pl.v.a;
                    dart.q.addAll(pl.v.ak);
                    Vector2 spawnPos = ((xy) this.b).e().cpy();
                    spawnPos.y += 2.0f;
                    dart.a(spawnPos, 0.0f);
                    ((ajx) ((xy) this.b).b).a((xv) dart);
                    pl.v.b();
                    break;
                }
                default: {
                    break;
                }
            }
        } else if (pl.v != null && !pl.v.ak.isEmpty()
                && (state == xp.r || state == xp.s || state == xp.t
                || state == xp.u || state == xp.v || state == xp.w
                || state == xp.x || state == xp.y)) {
            for (ajb hit : pl.v.ak) {
                hit.a((xy) this.b);
                if (hit.a != null && hit.a.f_()) {
                    zr spark = zr.t.obtain();
                    spark.a(pl.aa ? zr.s : zr.r, pl.aa ? 0.0f : 0.3f, pl.aa ? 0.0f : 0.2f);
                    spark.b(hit.a);
                    spark.c(((xy) this.b).i);
                    hit.a.a(new xv[]{spark});
                }
            }
            pl.v.b();
        }
        if (pl.x) {
            ((xy) this.b).a(xp.de);
        } else {
            ((xy) this.b).a(xp.db);
        }
    }

    private static acx resolveLastClipFrame(aif charData, String primaryClip, String fallbackClip) {
        if (charData == null || charData.b == null) return null;
        try {
            aie c1 = charData.b.get(primaryClip);
            if (c1 != null && c1.b != null && c1.b.length > 0 && c1.b[c1.b.length - 1] > 0) {
                return acx.a(c1.b[c1.b.length - 1]);
            }
            aie c2 = charData.b.get(fallbackClip);
            if (c2 != null && c2.b != null && c2.b.length > 0 && c2.b[c2.b.length - 1] > 0) {
                return acx.a(c2.b[c2.b.length - 1]);
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    private acx resolveLiveTroiHoldTex(abh pl) {
        if (pl == null) return null;
        if (pl.aa || pl.w == 1) {
            return acx.a(pl.x ? 100156 : 100155);
        }
        if (this.u != pl.w) {
            this.o();
        }
        acx cached = pl.x ? this.troiHoldAirTex : this.troiHoldGroundTex;
        if (cached != null) {
            return cached;
        }
        aif charData = aif.a(pl.w);
        this.troiHoldGroundTex = resolveLastClipFrame(charData, "melee_2", null);
        this.troiHoldAirTex = resolveLastClipFrame(charData, "melee_2_air", "melee_2");
        return pl.x ? this.troiHoldAirTex : this.troiHoldGroundTex;
    }

    @Override
    protected void c(acw g) {
        abh pl = (abh) this.b;
        if (!pl.s) {
            pl.ag.e(g);
            pl.q.e(g);
            pl.r.e(g);
            if (V2SkillEngine.isHoldingTroi(pl)) {
                acx holdTex = resolveLiveTroiHoldTex(pl);
                if (holdTex != null) {
                    add savedJ = this.j;
                    acx savedL = this.l;
                    this.j = null;
                    this.l = holdTex;
                    super.c(g);
                    this.j = savedJ;
                    this.l = savedL;
                } else {
                    super.c(g);
                }
            } else {
                super.c(g);
            }
            pl.ag.f(g);
            pl.q.f(g);
        }
    }

    public float p() {
        return this.p;
    }
}
