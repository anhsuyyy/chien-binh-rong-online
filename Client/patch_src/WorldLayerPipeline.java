import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.utils.Array;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;

/**
 * Pipeline dieu phoi 11 lop hien thi The gioi 2D (Z0 -> Z10) voi 0 rac GC moi frame.
 *  Z0: Bau troi/nen xa | Z1: Dia hinh | Z2: Cong, vat the, VFX dat & bui Khi (zm) | Z3: NPC -> Quai/Boss
 *  Z4: Hao quang sau lung (abr) | Z5: Nhan vat -> Thu cuoi/MobMe/Pet | Z6: VFX tren than & Khong che (CC)
 *  Z7: Dan/tia (Z7.1) -> Chop no & Song chem (Z7.2) | Z8: Tien canh | Z9: Do roi (aaj) | Z10: Ten/Chat -> So dame
 */
@SuppressWarnings({"rawtypes", "unchecked"})
public final class WorldLayerPipeline {
    public static final int Z0_PARALLAX_FAR = 0;
    public static final int Z1_TERRAIN_GROUND = 1;
    public static final int Z2_PORTALS_GROUND_VFX = 2;
    public static final int Z3_NPCS_MOBS = 3;
    public static final int Z4_BEHIND_AURA = 4;
    public static final int Z5_PLAYERS_PETS = 5;
    public static final int Z6_BODY_CC_VFX = 6;
    public static final int Z7_PROJECTILES_IMPACTS = 7;
    public static final int Z8_MAP_FOREGROUND = 8;
    public static final int Z9_DROPPED_LOOT = 9;
    public static final int Z10_WORLD_OVERLAYS = 10;

    public static final String[] LAYER_NAMES = {
        "Z0_PARALLAX_FAR", "Z1_TERRAIN_GROUND", "Z2_PORTALS_GROUND_VFX", "Z3_NPCS_MOBS", "Z4_BEHIND_AURA",
        "Z5_PLAYERS_PETS", "Z6_BODY_CC_VFX", "Z7_PROJECTILES_IMPACTS", "Z8_MAP_FOREGROUND", "Z9_DROPPED_LOOT",
        "Z10_WORLD_OVERLAYS", "Z11_BASE_COMBAT_HUD", "Z12_FLOATING_HUD_MARQUEE", "Z13_QUICK_CHAT_NPC",
        "Z14_PRIMARY_WINDOWS", "Z15_DETAIL_POPUPS", "Z16_CONTEXT_MENU", "Z17_BLOCKING_MODALS", "Z18_SYSTEM_TOP_OVERLAY"
    };

    public static boolean IN_Z4_PASS = false;
    public static boolean IN_Z6_PASS = false;

    private static final Object[] MAP_LAYERS;
    private static final MethodHandle MH_DRAW_MAP_ACW;
    private static final MethodHandle MH_DRAW_MAP;

    static {
        try {
            Class<?> layerCls = Class.forName("aar$b");
            MAP_LAYERS = layerCls.getEnumConstants();
            MethodHandles.Lookup lk = MethodHandles.lookup();
            MH_DRAW_MAP_ACW = lk.findVirtual(aar.class, "a", MethodType.methodType(void.class, acw.class, layerCls))
                .asType(MethodType.methodType(void.class, aar.class, acw.class, Object.class));
            MH_DRAW_MAP = lk.findVirtual(aar.class, "a", MethodType.methodType(void.class, layerCls))
                .asType(MethodType.methodType(void.class, aar.class, Object.class));
        } catch (Throwable ex) { throw new ExceptionInInitializerError(ex); }
    }

    private WorldLayerPipeline() {}

    private static void drawMapLayer(aar t, acw f, int ordinal) {
        try { MH_DRAW_MAP_ACW.invokeExact(t, f, MAP_LAYERS[ordinal]); }
        catch (Throwable ex) { throw new RuntimeException(ex); }
    }

    private static void drawMapLayer(aar t, int ordinal) {
        try { MH_DRAW_MAP.invokeExact(t, MAP_LAYERS[ordinal]); }
        catch (Throwable ex) { throw new RuntimeException(ex); }
    }

    public static void renderWorldPass(
        ajx screen, float dt, Array<abf>[] ao, Array<aas> ae, Array<aba> aa, Array<abg> z,
        Array<zy> af, Array<aat> x, Array<acb> ac, Array<aaj> y, Array<acb> ad, Array<zy> ag,
        Array<acl> ak, Color modalDimColor
    ) {
        acw f = screen.x();
        aar t = screen.h();
        Array<abh> w = screen.n();
        ade al = screen.q();
        abh me = abh.aa();

        f.e();
        f.j().setBlendFunction(770, 771);

        // Z0 -> Z1: Sky, far parallax, terrain ground & night overlay
        drawMapLayer(t, f, 0); drawMapLayer(t, 1); renderParticles(ao, 0, dt, f);
        drawMapLayer(t, f, 2); drawMapLayer(t, 3); drawMapLayer(t, 4);
        if (afz.bp) { f.b(); f.a(acx.a("dark_filter")); f.a(); }
        drawMapLayer(t, f, 5);

        // Z2: Portals, map objects, ground VFX & monkey transform dust (zm DUST_FRAMES)
        renderArray(ae, f); renderArray(z, f); renderArray(af, f);
        renderMonkeyGroundDust(screen, w, f);

        // Z3: NPC -> Mob/Boss body -> Behind projectiles
        renderNpcs(screen, aa, f);
        renderMobsPass(x, f, Z3_NPCS_MOBS);
        renderArray(ac, f);

        // Z4: Behind aura pass (abr: TTNL, SSJ, V2BehindAuraEffect)
        IN_Z4_PASS = true;
        try { renderPlayersLayer(w, me, f, Z4_BEHIND_AURA); } finally { IN_Z4_PASS = false; }

        // Z5: Other players -> Local player (abq, abm/abw, Socola, V2MobMe, abz/aby pets)
        renderPlayersLayer(w, me, f, Z5_PLAYERS_PETS);

        // Z6: Front body skills & CC (Khiên, V2Cast/Kaioken/LienHoan, BURST, Huyt sao, Troi/Stun/Sleep)
        IN_Z6_PASS = true;
        try { renderMobsPass(x, f, Z6_BODY_CC_VFX); renderPlayersLayer(w, me, f, Z6_BODY_CC_VFX); }
        finally { IN_Z6_PASS = false; }

        // Z7: Projectiles (Z7.1) -> Explosion & slash impacts (Z7.2)
        renderArray(ad, f);
        renderFrontZyOrdered(ag, f);

        // Z8: Map foreground particles, bushes/canopies & weather
        renderParticles(ao, 1, dt, f);
        if (afz.bp) f.a(0.09803922f, 0.09803922f, 0.09803922f, 1.0f);
        drawMapLayer(t, 6);
        renderParticles(ao, 2, dt, f);
        f.d();
        drawMapLayer(t, f, 7);
        if (al != null) al.a(f);

        // Z9: Dropped loot (aaj: icon aal + label yj) rendered strictly above Z8 map foreground
        renderDroppedLootZ9(screen, y, f);

        // Z10: Overheads (yj names/arrows + ya bubbles) in World Cam -> Floating dmg (ak: acm/acn) in UI Cam
        renderOverheadsZ10(screen, aa, x, w, me, f);
        f.b();
        if (ak != null) {
            for (int i = 0; i < ak.size; i++) {
                acl item = ak.get(i);
                if (item instanceof xv) ((xv) item).b(f);
            }
        }
        if (screen.k() != null && screen.k().bc() != null && modalDimColor != null) {
            f.a(modalDimColor, 0.0f, 0.0f, (float) ye.i, (float) ye.j);
        }
        f.i();
    }

    private static void renderArray(Array<? extends xv> list, acw f) {
        if (list == null) return;
        for (int i = 0; i < list.size; i++) { xv item = list.get(i); if (item != null) item.a(f); }
    }

    private static void renderParticles(Array<abf>[] ao, int bucket, float dt, acw f) {
        if (ao == null || bucket < 0 || bucket >= ao.length || ao[bucket] == null) return;
        Array<abf> list = ao[bucket];
        for (int i = 0; i < list.size; i++) { abf pt = list.get(i); if (pt != null) pt.a(dt, f); }
    }

    private static void renderMonkeyGroundDust(ajx screen, Array<abh> w, acw f) {
        if (w == null) return;
        for (int i = 0; i < w.size; i++) {
            abh pl = w.get(i);
            if (pl == null || !pl.f() || pl.s || !screen.a(pl)) continue;
            Array<xv> ch = pl.d();
            for (int k = 0; k < ch.size; k++) {
                xv c = ch.get(k);
                if (c instanceof zm && c.f()) ((zm) c).renderGroundDust(f);
            }
        }
    }

    private static void renderNpcs(ajx screen, Array<aba> aa, acw f) {
        if (aa == null) return;
        for (int i = 0; i < aa.size; i++) {
            aba npc = aa.get(i);
            if (npc == null) continue;
            npc.a(f);
            if (npc.equals(screen.c)) { f.b(); npc.b(f); f.a(); }
        }
    }

    private static void renderMobsPass(Array<aat> x, acw f, int zLayer) {
        if (x == null) return;
        for (int i = 0; i < x.size; i++) {
            aat mob = x.get(i);
            if (mob == null || !mob.f() || !mob.f_()) continue;
            Array<xv> ch = mob.d();
            if (zLayer == Z3_NPCS_MOBS) {
                mob.c(f);
                for (int k = 0; k < ch.size; k++) {
                    xv c = ch.get(k);
                    if (c instanceof aaw || c instanceof V2SkillEngine.V2StatusOverlayComponent) c.a(f);
                }
            } else {
                for (int k = 0; k < ch.size; k++) {
                    xv c = ch.get(k);
                    if (c instanceof V2SkillEngine.V2StatusOverlayComponent || c instanceof yn || c instanceof aau) {
                        c.a(f);
                    }
                }
            }
        }
    }

    private static void renderPlayersLayer(Array<abh> w, abh me, acw f, int zLayer) {
        if (w != null) {
            for (int i = 0; i < w.size; i++) {
                abh pl = w.get(i);
                if (pl != null && !pl.equals(me)) drawPlayerSingleLayer(pl, f, zLayer);
            }
        }
        if (me != null) drawPlayerSingleLayer(me, f, zLayer);
    }

    private static void drawPlayerSingleLayer(abh pl, acw f, int zLayer) {
        boolean visible = pl.f() && pl.f_();
        Array<xv> ch = visible ? pl.d() : null;
        if (zLayer == Z4_BEHIND_AURA) {
            if (!visible) return;
            for (int k = 0; k < ch.size; k++) { xv c = ch.get(k); if (c instanceof abr) { c.a(f); break; } }
            return;
        }
        if (zLayer == Z5_PLAYERS_PETS) {
            if (visible) {
                pl.c(f);
                for (int k = 0; k < ch.size; k++) { xv c = ch.get(k); if (c instanceof abq) c.a(f); }
                for (int k = 0; k < ch.size; k++) {
                    xv c = ch.get(k);
                    if (c instanceof abm || c instanceof V2SkillEngine.V2StatusOverlayComponent) c.a(f);
                }
                for (int k = 0; k < ch.size; k++) {
                    xv c = ch.get(k);
                    if (c instanceof V2SkillEngine.V2MobMeComponent) c.a(f);
                }
            }
            if (pl.ah != null) pl.ah.e(f);
            if (pl.ai != null) pl.ai.e(f);
            return;
        }
        if (!visible) return;
        for (int k = 0; k < ch.size; k++) { xv c = ch.get(k); if (isZ6BodySkillLayer(c)) c.a(f); }
        for (int k = 0; k < ch.size; k++) { xv c = ch.get(k); if (isZ6OverlayLayer(c)) c.a(f); }
    }

    private static boolean isZ6BodySkillLayer(xv c) {
        return c instanceof V2SkillEngine.V2CastEffect || c instanceof V2SkillEngine.V2KaiokenEffect
            || c instanceof V2SkillEngine.V2LienHoanEffect || c instanceof zm
            || c instanceof abt || c instanceof abk;
    }

    private static boolean isZ6OverlayLayer(xv c) {
        if (c == null || isZ6BodySkillLayer(c)) return false;
        return !(c instanceof abr || c instanceof abq || c instanceof abm || c instanceof abw
            || c instanceof abz || c instanceof aby || c instanceof abj || c instanceof abx || c instanceof abo
            || c instanceof yj || c instanceof ya
            || c instanceof V2SkillEngine.V2BehindAuraEffect || c instanceof V2SkillEngine.V2MobMeComponent);
    }

    private static void renderFrontZyOrdered(Array<zy> ag, acw f) {
        if (ag == null || ag.size == 0) return;
        for (int i = 0; i < ag.size; i++) { zy eff = ag.get(i); if (eff != null && !isImpactVfx(eff)) eff.a(f); }
        for (int i = 0; i < ag.size; i++) { zy eff = ag.get(i); if (eff != null && isImpactVfx(eff)) eff.a(f); }
    }

    private static boolean isImpactVfx(zy eff) {
        return eff instanceof V2SkillEngine.V2ExplosionEffect || eff instanceof V2SkillEngine.V2KaiokenImpactEffect
            || eff instanceof V2SkillEngine.V2LienHoanImpactEffect || eff instanceof aac;
    }

    private static void renderDroppedLootZ9(ajx screen, Array<aaj> y, acw f) {
        if (y == null || y.size == 0) return;
        renderArray(y, f);
        yj.FRONT_PASS = true;
        try { renderEntityListOverheads(screen, y, null, f, false); }
        finally { yj.FRONT_PASS = false; }
    }

    private static void renderOverheadsZ10(ajx screen, Array<aba> aa, Array<aat> x, Array<abh> w, abh me, acw f) {
        yj.FRONT_PASS = true;
        try {
            renderEntityListOverheads(screen, aa, null, f, true);
            renderEntityListOverheads(screen, x, null, f, true);
            renderEntityListOverheads(screen, w, me, f, true);
            if (me != null && me.f()) drawEntityOverhead(f, me, true);
        } finally { yj.FRONT_PASS = false; }
    }

    private static void renderEntityListOverheads(ajx screen, Array<? extends xy> list, abh excludeMe, acw f, boolean chat) {
        if (list == null) return;
        for (int i = 0; i < list.size; i++) {
            xy ent = list.get(i);
            if (ent != null && (excludeMe == null || !ent.equals(excludeMe)) && ent.f() && screen.a(ent)) {
                drawEntityOverhead(f, ent, chat);
            }
        }
    }

    private static void drawEntityOverhead(acw f, xy ent, boolean includeChatBubble) {
        Array<xv> ch = ent.d();
        yj holder = null;
        ya bubble = null;
        for (int k = 0; k < ch.size; k++) {
            xv c = ch.get(k);
            if (c instanceof yj) holder = (yj) c;
            else if (includeChatBubble && c instanceof ya) bubble = (ya) c;
        }
        if (holder != null && holder.f()) holder.a(f);
        if (bubble != null && bubble.f()) bubble.a(f);
    }
}
