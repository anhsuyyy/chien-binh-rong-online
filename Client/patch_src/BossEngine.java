import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.scenes.scene2d.Touchable;
import com.badlogic.gdx.utils.Array;

/**
 * Handles custom cmd=92 sub-opcodes:
 *  - sub=91: Server-authoritative Mob AI chase / return / spawn sync (aay.onServerAiSync)
 *  - sub=95: Native TLR Fusion VFX (zo Lưỡng Long 15637..15646 / zp Potara 15647..15656) on Master!
 *  - sub=96: Auxiliary MobMe bolt shot (keeps cmd=18 & caster.u.c untouched so Namek melee/beam never locks up!)
 *  - sub=97: Persistent Auto-Settings sync
 *  - sub=98: Unified TDHS stun stars + hurt pose freeze (no whiteout screen!)
 *  - sub=99: HUD Buff / Skill / Fusion ItemTime timeline icons & smart compact countdowns
 */
public final class BossEngine {
    public static final int SUB_BLACK_STAR_HOLDER = 62;
    public static final int SUB_MOB_AI_SYNC = 91;
    public static final int SUB_TITLE_GHOST_SYNC = 93;
    public static final int SUB_CLEAR_ALL_DEBUFFS = 94;
    public static final int SUB_FUSION_VFX = 95;
    public static final int SUB_MOBME_SHOT = 96;
    public static final int SUB_AUTO_SETTINGS_SYNC = 97;
    public static final int SUB_PLAYER_STUN_STARS = 98;
    public static final int SUB_HUD_BUFF_TIMERS = 99;
    public static final int COLD_DEBUFF_HUD_SENTINEL_MS = -2;
    private static final String COLD_DEBUFF_LABEL = "Lạnh -50%";

    private static final class HudBuffEntry {
        final int iconId;
        final boolean persistent;
        final long expireAtMs;
        final String staticLabel;
        final Color staticColor;

        HudBuffEntry(int iconId, boolean persistent, long expireAtMs, String staticLabel, Color staticColor) {
            this.iconId = iconId;
            this.persistent = persistent;
            this.expireAtMs = expireAtMs;
            this.staticLabel = staticLabel;
            this.staticColor = staticColor;
        }
    }

    private static final Array<HudBuffEntry> HUD_BUFFS = new Array<HudBuffEntry>(10);
    private static final Color TIMER_TEXT_WHITE = new Color(1.0f, 1.0f, 1.0f, 1.0f);
    private static final Color TIMER_TEXT_WARN = new Color(1.0f, 0.90f, 0.28f, 1.0f);
    private static final Color TIMER_TEXT_COLD = new Color(0.55f, 0.90f, 1.0f, 1.0f);
    private static acx miniFrameTex;

    public static final class HudBuffActor extends Actor {
        private final acw graphics;
        private final ans myHud;

        public HudBuffActor(acw graphics, ans myHud) {
            this.graphics = graphics;
            this.myHud = myHud;
            this.setTouchable(Touchable.disabled);
        }

        @Override
        public void draw(Batch batch, float parentAlpha) {
            if (this.graphics == null || this.myHud == null || !this.myHud.isVisible()) return;
            Batch prevBatch = this.graphics.j();
            boolean swapped = (batch != null && prevBatch != batch);
            if (swapped) {
                this.graphics.a(batch);
            }
            try {
                drawHudBuffTimers(this.graphics, this.myHud.getX() + 185.0f, this.myHud.getY() - 31.0f);
            } finally {
                if (swapped) {
                    this.graphics.a(prevBatch);
                }
            }
        }
    }

    private BossEngine() {}

    public static boolean isBoss(aat mob) {
        return false;
    }

    /**
     * Hooked from patched abh.a(xy, long, boolean): subtracts predictive client damage from target.t.j.
     * For World/Dungeon Bosses (target.a >= 100_000), Boss HP is server-authoritative (cmd=52 sub=5):
     * NEVER let predictive client damage drop a live Boss to <= 0 or trigger fake tombstone/focus-loss!
     * Returns true ONLY when the actor should enter death/tombstone pose (xp.h).
     */
    public static boolean applyClientDamageHp(abh target, long dmg) {
        if (target == null || target.t == null) {
            return false;
        }
        long cur = target.t.j;
        long next = cur - Math.max(0L, dmg);
        if (target.a >= 100_000) {
            if (cur > 0L) {
                target.t.j = (next > 1L) ? next : 1L;
            }
            return false;
        }
        if (next <= 0L) {
            target.t.j = 0L;
            return true;
        }
        target.t.j = next;
        return false;
    }

    public static void onMobStatsSynced(aat mob) {
        if (mob == null || mob.t <= 0L) {
            return;
        }
        xp st = mob.h();
        if (mob.f() && (st == xp.cx || st == xp.cy || st == xp.h)) {
            if (mob.q != null) {
                mob.a(mob.q, 0.0f);
            }
            mob.a(xp.db);
        }
    }

    public static void updateBossMovement(aat mob, float delta) {
        // No-op: Bosses use abx PlayerMovement natively!
    }

    public static void triggerLocalBlind(int durationMs) {
        // Whiteout overlay intentionally disabled per user preference (stun freezes in hurt pose with TDHS stars).
    }

    public static void clearLocalBlind() {
    }

    public static boolean isLocalPlayerBlinded() {
        return false;
    }

    public static void drawWorldBlindWhiteout(acw g) {
        // Whiteout screen disabled.
    }

    public static void handleCmd92(ajx screen, int sub, aee in) {
        if (sub == SUB_MOB_AI_SYNC && in != null) {
            try {
                int mobId = in.e();
                int mode = in.c() & 0xFF;
                int targetActorId = in.e();
                float x = in.g();
                float y = in.g();
                aay.onServerAiSync(screen, mobId, mode, targetActorId, x, y);
            } catch (Throwable ignored) {
            }
            return;
        }
        if (sub == SUB_BLACK_STAR_HOLDER && in != null) {
            BlackStarClientState.handlePacket(in);
            return;
        }
        if (sub == SUB_TITLE_GHOST_SYNC && in != null) {
            try {
                int pid = in.e();
                int slot = in.c() & 0xFF;
                int renderId = in.e();
                abh pl = (abh.aa() != null && abh.aa().a == pid) ? abh.aa() : (screen != null ? screen.a(pid) : null);
                if (pl != null) {
                    if (slot == 12 && pl.as != null) pl.as.b(renderId);
                    else if (slot == 13 && pl.ai != null) pl.ai.a(renderId, false);
                }
            } catch (Throwable ignored) {}
            return;
        }
        if (sub == SUB_CLEAR_ALL_DEBUFFS && in != null) {
            try {
                int pid = in.e();
                abh pl = (abh.aa() != null && abh.aa().a == pid)
                    ? abh.aa()
                    : (screen != null ? screen.a(pid) : null);
                if (pl != null) {
                    V2SkillEngine.clearAllStatusOverlays(pl);
                }
            } catch (Throwable ignored) {
            }
            return;
        }
        if (sub == SUB_FUSION_VFX && in != null) {
            try {
                int pid = in.e();
                int fusionMode = in.c() & 0xFF;
                boolean closeDialog = (fusionMode <= 10);
                int fusionType = (fusionMode > 10) ? (fusionMode - 10) : fusionMode;
                abh pl = (abh.aa() != null && abh.aa().a == pid)
                    ? abh.aa()
                    : (screen != null ? screen.a(pid) : null);
                if (pl != null) {
                    if (fusionType == 1) {
                        // Hợp thể thường / Lưỡng Long Nhất Thể: frames 15637..15646 (zo)!
                        zo eff = zo.r.obtain();
                        eff.b(pl);
                        pl.a(new xv[]{eff});
                    } else {
                        // Hợp thể Bông tai Potara (#374): frames 15647..15656 (zp)!
                        zp eff = zp.r.obtain();
                        eff.b(pl);
                        pl.a(new xv[]{eff});
                    }
                    aem.a().a(xm.af);
                    if (closeDialog && pl == abh.aa() && screen != null && screen.k() != null) {
                        screen.k().b((alv) null);
                    }
                }
            } catch (Throwable ignored) {
            }
            return;
        }
        if (sub == SUB_MOBME_SHOT && in != null) {
            try {
                int casterId = in.e();
                byte tType = in.c();
                int tId = in.e();
                V2SkillEngine.handleMobMeShot(screen, casterId, tType, tId);
            } catch (Throwable ignored) {
            }
            return;
        }
        if (sub == SUB_AUTO_SETTINGS_SYNC && in != null) {
            try {
                boolean avBoss = in.b();
                boolean atkMob = in.b();
                boolean atkBoss = in.b();
                int mobTplId = in.e();
                AutoSettingsExt.applyServerSync(avBoss, atkMob, atkBoss, mobTplId);
            } catch (Throwable ignored) {
            }
            return;
        }
        if (sub == SUB_PLAYER_STUN_STARS && in != null) {
            try {
                int pid = in.e();
                int stunMs = in.e();
                try {
                    in.b();
                } catch (Throwable ignored) {
                }
                V2SkillEngine.attachPlayerBlindStars(screen, pid, stunMs);
            } catch (Throwable ignored) {
            }
            return;
        }
        if (sub == SUB_HUD_BUFF_TIMERS && in != null) {
            try {
                int count = in.c() & 0xFF;
                long now = System.currentTimeMillis();
                synchronized (HUD_BUFFS) {
                    HUD_BUFFS.clear();
                    for (int i = 0; i < count; i++) {
                        int iconId = in.e();
                        int remainMs = in.e();
                        if (iconId <= 0) continue;
                        if (remainMs == COLD_DEBUFF_HUD_SENTINEL_MS) {
                            HUD_BUFFS.add(new HudBuffEntry(iconId, true, Long.MAX_VALUE, COLD_DEBUFF_LABEL, TIMER_TEXT_COLD));
                        } else if (remainMs < 0) {
                            HUD_BUFFS.add(new HudBuffEntry(iconId, true, Long.MAX_VALUE, null, null));
                        } else if (remainMs > 0) {
                            HUD_BUFFS.add(new HudBuffEntry(iconId, false, now + remainMs, null, null));
                        }
                    }
                }
            } catch (Throwable ignored) {
            }
        }
    }

    /**
     * Draws active timed skill / Fusion icons + crisp compact countdowns (45s, 1p5s, 1h30p, 1d5h)
     * in a clean horizontal row right beneath the Character Name bar on MyPlayerHud (ans.java).
     */
    public static void drawHudBuffTimers(acw g, float startX, float iconCenterY) {
        if (g == null || abh.aa() == null || abh.aa().q()) {
            return;
        }
        long now = System.currentTimeMillis();
        synchronized (HUD_BUFFS) {
            if (HUD_BUFFS.size == 0) {
                return;
            }
            if (miniFrameTex == null) {
                miniFrameTex = acx.a("mainimg/105");
            }
            final float frameSize = 52.0f;
            final float iconSize = 44.0f;
            final float stepX = 66.0f;
            float curX = startX;
            int drawnIdx = 0;

            for (int i = 0; i < HUD_BUFFS.size; i++) {
                HudBuffEntry e = HUD_BUFFS.get(i);
                if (e == null) continue;
                int remainSec = 0;
                if (!e.persistent) {
                    long remMs = e.expireAtMs - now;
                    if (remMs <= 0L) {
                        HUD_BUFFS.removeIndex(i--);
                        continue;
                    }
                    remainSec = Math.max(1, (int) ((remMs + 999L) / 1000L));
                }

                boolean hasStaticLabel = (e.staticLabel != null);
                float slotW = hasStaticLabel ? 104.0f : stepX;
                float cx = curX + (hasStaticLabel ? (slotW * 0.5f) : (frameSize * 0.5f));
                if (miniFrameTex != null && miniFrameTex.d() != null) {
                    g.b(miniFrameTex, cx, iconCenterY, frameSize, frameSize, 0.0f, acv.e);
                }
                acx iconTex = acx.a(e.iconId);
                if (iconTex != null && iconTex.d() != null) {
                    g.b(iconTex, cx, iconCenterY, iconSize, iconSize, 0.0f, acv.e);
                }
                if (hasStaticLabel) {
                    HudTextUtil.drawFittedCentered(
                        g,
                        HudTextUtil.getTimerFont(),
                        e.staticLabel,
                        cx,
                        iconCenterY - frameSize * 0.5f - 15.0f,
                        24.5f,
                        24.0f,
                        114.0f,
                        e.staticColor != null ? e.staticColor : TIMER_TEXT_COLD
                    );
                } else if (!e.persistent && remainSec > 0) {
                    String label = HudTextUtil.formatCompactDuration(remainSec);
                    Color col = (remainSec <= 5) ? TIMER_TEXT_WARN : TIMER_TEXT_WHITE;
                    HudTextUtil.drawFittedCentered(
                        g,
                        HudTextUtil.getTimerFont(),
                        label,
                        cx,
                        iconCenterY - frameSize * 0.5f - 15.0f,
                        25.0f,
                        18.5f,
                        stepX - 2.0f,
                        col
                    );
                }
                curX += slotW;
                drawnIdx++;
                if (drawnIdx >= 9) {
                    break;
                }
            }
        }
        g.d();
    }
}
