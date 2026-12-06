import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.graphics.g2d.NinePatch;
import com.badlogic.gdx.scenes.scene2d.InputEvent;
import com.badlogic.gdx.scenes.scene2d.utils.ClickListener;
import com.badlogic.gdx.utils.Array;

/**
 * Redesigned Target HUD (top-center-right, used for real Players & NPCs; routes Bosses to anr):
 *  1. Real Players (playerId < 100_000): circular portrait + HP/KI bars + Level + Name pill.
 *  2. NPCs (aba, xq.g): circular HD NPC Avatar (35200 + npcTemplateId) + "[NPC] Giao tiếp" + NPC Name pill!
 *     Clicking the NPC HUD walks up & opens the NPC dialogue directly.
 *  3. Auto-Unfocus ONLY When Target Leaves Screen (or Dies):
 *     Keeps Focus locked as long as the target remains alive and visible on the camera screen (screen.a(cur)).
 *     Only when the target leaves the visible screen or dies/despawns does it clear Focus and switch to the
 *     nearest visible on-screen entity (Mob, NPC, or Player/Boss).
 */
public class ant extends akz {
    private static final float TARGET_HUD_W = 555.0f;
    private static final float TARGET_HUD_H = 151.0f;
    private static final float AUTO_REFOCUS_RADIUS_PX = 1600.0f;

    private static final Color b = new Color(0.2901961f, 0.20784314f, 0.14901961f, 1.0f);
    private static final Color NPC_HEADER_GOLD = new Color(1.0f, 0.90f, 0.36f, 1.0f);
    private static final Color NPC_SUB_CREAM = new Color(0.96f, 0.96f, 0.98f, 0.95f);

    private acx c;
    private acx d;
    private acx e;
    private acx f;
    private acz g;
    private float h;
    private float i;
    private float j;
    private a k;
    private abh l;
    private aba npcTarget;
    private long m;
    private long n;

    private NinePatch framePatch;
    private NinePatch hpPatch;
    private NinePatch mpPatch;

    public ant(acw graphics) {
        super(graphics);
        this.c = acx.a("mainimg/103");
        this.d = acx.a("mainimg/102");
        this.e = acx.a("mainimg/101");
        this.f = acx.a("mainimg/99");

        if (this.f != null && this.f.d() != null) {
            this.framePatch = new NinePatch(this.f.d(), 195, 30, 0, 0);
        }
        if (this.d != null && this.d.d() != null) {
            this.hpPatch = new NinePatch(this.d.d(), 11, 11, 0, 0);
        }
        if (this.e != null && this.e.d() != null) {
            this.mpPatch = new NinePatch(this.e.d(), 11, 11, 0, 0);
        }

        this.g = new acz(acx.a("mainimg/103").d());
        this.g.a(true);
        this.g.a(true, true);
        this.g.a(new Color(1.0f, 0.9019608f, 0.2509804f, 1.0f));

        this.k = new a(this.a, this);
        this.k.setSize(343.0f, 32.0f);
        this.k.setPosition(180.0f, 22.0f);
        this.addActor(this.k);

        this.addListener(new ClickListener() {
            @Override
            public void clicked(InputEvent event, float x, float y) {
                if (ant.this.npcTarget != null) {
                    ajx sc = xk.a != null ? xk.a.a() : null;
                    if (sc != null) {
                        sc.d();
                    }
                    return;
                }
                ant.a(ant.this, x, y - 150.0f);
            }
        });
    }

    private void ensureExpandedLayout() {
        if (this.getWidth() < TARGET_HUD_W) {
            this.setSize(TARGET_HUD_W, TARGET_HUD_H);
        }
        float pillW = Math.max(219.0f, this.getWidth() - 212.0f);
        if (Math.abs(this.k.getWidth() - pillW) > 0.5f) {
            this.k.setSize(pillW, 32.0f);
            this.k.setPosition(180.0f, 22.0f);
        }
    }

    @Override
    public void act(float delta) {
        super.act(delta);
        try {
            syncFocusRangeAndNpcHud();
        } catch (Throwable ignored) {
        }
    }

    private void syncFocusRangeAndNpcHud() {
        ajx screen = xk.a != null ? xk.a.a() : null;
        abh me = abh.aa();
        if (screen == null || me == null) {
            return;
        }
        xy cur = screen.c;
        if (cur != null) {
            boolean deadOrInactive = !cur.f()
                || (cur.k == xq.j && cur.q())
                || (cur.k == xq.a && cur.q());
            boolean offScreen = !screen.a(cur);

            if (deadOrInactive || offScreen) {
                if (cur.k == xq.a && me.at != null) {
                    me.at.b(false);
                }
                screen.g();
                anr.clearBossTargetGlobal();
                this.l = null;
                this.npcTarget = null;

                xy nearest = pickNearestEntityInRange(screen, me, AUTO_REFOCUS_RADIUS_PX);
                if (nearest != null) {
                    nearest.m();
                }
                cur = screen.c;
            }
        }

        if (cur instanceof aba) {
            aba npc = (aba) cur;
            anr.clearBossTargetGlobal();
            this.l = null;
            this.npcTarget = npc;
            if (!this.isVisible()) {
                this.setVisible(true);
            }
        } else if (this.npcTarget != null) {
            this.npcTarget = null;
            if (this.l == null && this.isVisible()) {
                this.setVisible(false);
            }
        }
    }

    private static xy pickNearestEntityInRange(ajx screen, abh me, float maxRadiusPx) {
        xy best = null;
        float bestDistPx = maxRadiusPx;

        // 1. Living Mobs (aat)
        Array<aat> mobs = screen.o();
        if (mobs != null) {
            for (int idx = 0; idx < mobs.size; idx++) {
                aat mob = mobs.get(idx);
                if (mob == null || !mob.f() || mob.q() || !screen.a(mob)) continue;
                float d = mob.e().dst(me.e()) * xk.f;
                if (d <= bestDistPx) {
                    bestDistPx = d;
                    best = mob;
                }
            }
        }

        // 2. NPCs (aba) in world EntityHolder
        if (screen.p() != null && screen.p().d() != null) {
            Array<xv> entities = screen.p().d();
            for (int idx = 0; idx < entities.size; idx++) {
                xv ent = entities.get(idx);
                if (!(ent instanceof aba) || !ent.f()) continue;
                aba npc = (aba) ent;
                if (!screen.a(npc)) continue;
                float d = npc.e().dst(me.e()) * xk.f;
                if (d <= bestDistPx) {
                    bestDistPx = d;
                    best = npc;
                }
            }
        }

        // 3. Other Players / Active Bosses (abh)
        Array<abh> players = screen.n();
        if (players != null) {
            for (int idx = 0; idx < players.size; idx++) {
                abh pl = players.get(idx);
                if (pl == null || pl == me || !pl.f() || pl.q() || !screen.a(pl)) continue;
                float d = pl.e().dst(me.e()) * xk.f;
                if (d <= bestDistPx) {
                    bestDistPx = d;
                    best = pl;
                }
            }
        }

        return best;
    }

    public void a(abh target) {
        this.npcTarget = null;
        if (target != null && target.a >= 100_000) {
            // Route 101-pose Character Bosses (World & Dungeon Bosses) to top-center wide Boss HP bar (anr)!
            this.l = null;
            this.setVisible(false);
            anr.setBossTargetGlobal(target);
            return;
        }
        anr.clearBossTargetGlobal();
        this.l = target;
        this.setVisible(this.l != null);
    }

    private void a(float x, float y) {
        if (this.l == null || this.l.a >= 100_000 || abh.aa() == null) {
            return;
        }
        // Disciple Target HUD (playerId < 0): NEVER open the social popup menu (Kết bạn / Giao dịch / Thách đấu / Chat riêng)!
        // Instead, jump straight into the Disciple's Thông tin + Đồ đạc + Kỹ năng inspector!
        if (this.l.a < 0) {
            ye ui = (xk.a != null && xk.a.a() != null) ? xk.a.a().k() : null;
            if (this.l.a == -abh.aa().a && ui != null && afz.d != null) {
                // Own Disciple -> immediately open Character Dialog switched directly to Tab 3 [Đệ tử]!
                ui.k();
                alv panel = ui.bh();
                if (panel != null) {
                    panel.a(3, true);
                    panel.a(3);
                }
            } else {
                // Another player's Disciple -> request cmd=53 directly to open the 3-pane Disciple Inspector (Thông tin + Đồ đạc + Kỹ năng)!
                adz.a().be(this.l.a);
            }
            return;
        }
        Array<atu.a> menu = new Array<atu.a>();
        menu.add(atu.b.a(Integer.valueOf(this.l.a)));
        if (afz.k != null) {
            ajn myMember = afz.k.a(abh.aa().a);
            if (myMember != null && myMember.c == 0) {
                menu.add(atu.a.a(Integer.valueOf(this.l.a)));
            }
        }
        if (afz.cm != null) {
            afg pt = afz.cm.a(abh.aa().a);
            if (pt != null && pt.a == 0 && this.l.aq != null && this.l.aq.i == -1) {
                menu.add(atu.q.a(Integer.valueOf(this.l.a)));
            }
        }
        menu.add(atu.e.a(Integer.valueOf(this.l.a)));
        menu.add(atu.f.a(Integer.valueOf(this.l.a)));
        menu.add(atu.g.a(Integer.valueOf(this.l.a)));
        menu.add(atu.h.a(Integer.valueOf(this.l.a)));
        atu.a().a(this, x, y, menu);
    }

    private void a(float dt) {
        if (this.l == null || this.l.t == null) {
            return;
        }
        long maxHp = Math.max(1L, this.l.t.o);
        long maxMp = Math.max(1L, this.l.t.p);
        this.h = Math.max(0.0f, Math.min(1.0f, (float) this.l.t.j / (float) maxHp));
        this.i = Math.max(0.0f, Math.min(1.0f, (float) this.l.t.k / (float) maxMp));
        this.a(this.l.t.h, this.l.t.i);
    }

    private void a(long exp, long maxExp) {
        if (this.m == exp && this.n == maxExp) {
            return;
        }
        this.m = exp;
        this.n = Math.max(1L, maxExp);
        this.j = ((float) this.m / (float) this.n) * 360.0f;
        if (this.j > 360.0f) {
            this.j = 0.0f;
        }
    }

    private void drawBarFill(NinePatch patch, acx tex, float x, float y, float fullW, float ratio) {
        float fillW = fullW * Math.max(0.0f, Math.min(1.0f, ratio));
        if (fillW <= 0.5f) return;
        if (patch != null && fillW >= 24.0f) {
            this.a.a(patch, x, y, fillW, 26.0f, acv.g);
        } else if (tex != null) {
            this.a.a(tex, x, y, 0.0f, 0.0f, Math.min(fillW, (float) tex.b()), 26.0f, acv.g);
        }
    }

    private void drawNpcHud(Batch batch, float parentAlpha) {
        ahw tpl = this.npcTarget != null ? this.npcTarget.aa() : null;
        if (tpl == null) {
            return;
        }
        float x = this.getX();
        float y = this.getY();
        float w = this.getWidth();
        float hgt = this.getHeight();
        float barW = Math.max(254.0f, w - 177.0f);

        if (this.isPressed()) {
            this.a.a(akx.a.b);
        }
        this.a.a(b);
        this.a.b(this.c, x + 73.0f, y + 77.0f, 0.0f, acv.e);
        this.a.d();

        acx npcAvatar = acx.a(300000 + tpl.a * 100);
        if (npcAvatar != null) {
            this.a.b(npcAvatar, x + 74.5f, y + 77.0f, 122.0f, 122.0f, 0.0f, acv.e);
        } else if (tpl.c != null && tpl.c.length > 0) {
            acx fallback = acx.a(tpl.c[0]);
            if (fallback != null) {
                float maxDim = Math.max(1.0f, Math.max((float) fallback.b(), (float) fallback.c()));
                float sc = 112.0f / maxDim;
                this.a.b(fallback, x + 74.5f, y + 77.0f, fallback.b() * sc, fallback.c() * sc, 0.0f, acv.e);
            }
        }

        if (this.framePatch != null) {
            this.a.a(this.framePatch, x, y, w, hgt, acv.g);
        } else {
            this.a.b(this.f, x, y, w, hgt, 0.0f, acv.g);
        }

        float infoCenterX = x + 161.0f + barW * 0.5f;
        HudTextUtil.drawFittedCentered(
            this.a,
            HudTextUtil.getBarFont(),
            "NHÂN VẬT GIAO TIẾP (NPC)",
            infoCenterX,
            y + 118.5f,
            21.5f,
            14.0f,
            barW - 18.0f,
            NPC_HEADER_GOLD
        );
        HudTextUtil.drawFittedCentered(
            this.a,
            HudTextUtil.getBarFont(),
            "Nhấn vào để trò chuyện",
            infoCenterX,
            y + 84.5f,
            20.0f,
            13.5f,
            barW - 18.0f,
            NPC_SUB_CREAM
        );

        HudTextUtil.drawFittedCentered(
            this.a,
            HudTextUtil.getBarFont(),
            "NPC",
            x + 144.0f,
            y + 25.0f,
            18.0f,
            13.0f,
            38.0f,
            Color.WHITE
        );

        this.a.d();
        super.draw(batch, parentAlpha);
    }

    private static boolean isPetAvatarIcon(int id) {
        return id >= 118100 && id <= 118600 && (id % 100) == 0;
    }

    @Override
    public void draw(Batch batch, float parentAlpha) {
        ensureExpandedLayout();
        if (this.npcTarget != null && this.npcTarget.aa() != null) {
            drawNpcHud(batch, parentAlpha);
            return;
        }
        this.a(Gdx.graphics.getDeltaTime());
        if (this.l == null || this.l.t == null) {
            return;
        }
        float x = this.getX();
        float y = this.getY();
        float w = this.getWidth();
        float hgt = this.getHeight();
        float barW = Math.max(254.0f, w - 177.0f);

        if (this.isPressed()) {
            this.a.a(akx.a.b);
        }
        this.a.a(b);
        this.a.b(this.c, x + 73.0f, y + 77.0f, 0.0f, acv.e);
        this.a.d();
        this.a.a(this.g, x + 73.0f, y + 77.0f, (float) this.c.b(), (float) this.c.c(), acv.e, this.j);
        // Crisp white circular inner backdrop (122x122) so every Player / Costume / Disciple portrait has a white background!
        this.a.a(Color.WHITE);
        this.a.b(this.c, x + 74.5f, y + 77.0f, 122.0f, 122.0f, 0.0f, acv.e);
        this.a.d();
        int avatarIconId = this.l.t.c;
        // Permanently lock Disciple HUD avatar portrait to the Disciple's true face (118100..118600), even during Monkey (#7)!
        if (this.l.a < 0) {
            if (abh.aa() != null && this.l.a == -abh.aa().a && afz.d != null && isPetAvatarIcon(afz.d.i)) {
                avatarIconId = afz.d.i;
            } else if (!isPetAvatarIcon(avatarIconId)) {
                avatarIconId = 118100;
            }
        }
        this.a.b(acx.a(avatarIconId), x + 74.5f, y + 77.0f, 0.0f, acv.e);

        if (this.framePatch != null) {
            this.a.a(this.framePatch, x, y, w, hgt, acv.g);
        } else {
            this.a.b(this.f, x, y, w, hgt, 0.0f, acv.g);
        }

        // HP bar & crisp dot-formatted HP text
        float hpX = x + 161.0f;
        float hpY = y + 106.0f;
        drawBarFill(this.hpPatch, this.d, hpX, hpY, barW, this.h);
        HudTextUtil.drawFittedCentered(
            this.a,
            HudTextUtil.getBarFont(),
            HudTextUtil.formatPair(this.l.t.j, this.l.t.o),
            hpX + barW * 0.5f,
            hpY + 13.5f,
            23.0f,
            14.5f,
            barW - 18.0f,
            Color.WHITE
        );

        // KI bar & crisp dot-formatted KI text
        float mpX = x + 161.0f;
        float mpY = y + 72.0f;
        drawBarFill(this.mpPatch, this.e, mpX, mpY, barW, this.i);
        HudTextUtil.drawFittedCentered(
            this.a,
            HudTextUtil.getBarFont(),
            HudTextUtil.formatPair(this.l.t.k, this.l.t.p),
            mpX + barW * 0.5f,
            mpY + 13.5f,
            23.0f,
            14.5f,
            barW - 18.0f,
            Color.WHITE
        );

        // Level badge inside green circle
        String lvStr = Integer.toString(this.l.t.g);
        HudTextUtil.drawFittedCentered(
            this.a,
            HudTextUtil.getBarFont(),
            lvStr,
            x + 144.0f,
            y + 25.0f,
            lvStr.length() >= 3 ? 19.5f : 22.0f,
            15.0f,
            38.0f,
            Color.WHITE
        );

        this.a.d();
        super.draw(batch, parentAlpha);
    }

    static void a(ant hud, float x, float y) {
        hud.a(x, y);
    }

    static abh a(ant hud) {
        return hud.l;
    }

    static aba getNpcTarget(ant hud) {
        return hud.npcTarget;
    }

    static class a extends auh {
        private acx a;
        private ant b;
        private NinePatch pillPatch;

        public a(acw graphics, ant owner) {
            super(graphics);
            this.a = acx.a("mainimg/100");
            this.b = owner;
            if (this.a != null && this.a.d() != null) {
                this.pillPatch = new NinePatch(this.a.d(), 16, 16, 6, 6);
            }
        }

        @Override
        public void draw(Batch batch, float parentAlpha) {
            if (this.pillPatch != null) {
                this.h.a(this.pillPatch, this.getX(), this.getY(), this.getWidth(), this.getHeight(), acv.g);
            } else {
                this.h.b(this.a, this.getX(), this.getY(), this.getWidth(), this.getHeight(), 0.0f, acv.g);
            }
            aba npc = ant.getNpcTarget(this.b);
            if (npc != null) {
                String npcName = npc.r();
                if (npcName != null && !npcName.isEmpty()) {
                    HudTextUtil.drawFittedCentered(
                        this.h,
                        HudTextUtil.getPillFont(),
                        npcName,
                        this.getX() + this.getWidth() * 0.5f,
                        this.getY() + this.getHeight() * 0.53f,
                        23.5f,
                        14.5f,
                        this.getWidth() - 22.0f,
                        akx.a.d
                    );
                }
                return;
            }
            abh target = ant.a(this.b);
            if (target == null) {
                return;
            }
            String disp = target.r();
            if (disp != null && !disp.isEmpty() && disp.charAt(0) == '#') {
                disp = disp.substring(1);
            }
            boolean isCombatBoss = (target.t != null && target.t.d != null && target.t.d.f == 3);
            Color nameColor = isCombatBoss ? HudTextUtil.BOSS_PILL_CRIMSON : akx.a.d;

            HudTextUtil.drawFittedCentered(
                this.h,
                HudTextUtil.getPillFont(),
                disp,
                this.getX() + this.getWidth() * 0.5f,
                this.getY() + this.getHeight() * 0.53f,
                23.5f,
                14.5f,
                this.getWidth() - 22.0f,
                nameColor
            );
        }
    }
}
