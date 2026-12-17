import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.graphics.glutils.ShaderProgram;
import com.badlogic.gdx.math.Matrix4;
import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.scenes.scene2d.Group;
import com.badlogic.gdx.scenes.scene2d.Stage;
import com.badlogic.gdx.scenes.scene2d.Touchable;
import com.badlogic.gdx.utils.Array;
import com.badlogic.gdx.utils.SnapshotArray;
import com.github.tommyettinger.textra.TextraLabel;

/**
 * Pipeline khoa cung 8 tang Giao dien man hinh UI (Z11 -> Z18) voi 0 rac GC moi frame.
 *  - Trong anf (HUD): Z11 Base Combat HUD < Z12 Floating HUD (aoa/anz, worldChatHud) < Z13 QuickChat (anq)
 *  - Tren Stage:
 *      Z11/Z12: anf + MarqueeStageActor (aci dai den thong bao he thong)
 *      Z13: aty (PopupNpc)
 *      Z14: alv Primary Windows (+ atz/aua), tu an atq mo coi neu tat ca da dong
 *      Z15: atq (PopupInfoItem), aop.SubModalBackdrop (skill/pot), auc, aub
 *      Z16: atu (Context Menu)
 *      Z17: ato (PopupConfirm), atr/atp/atx/auh Input Modals, att, atv (Bang Hoi sinh)
 *      Z18: TextraLabel noi cua ajy & lop ajx.c(float) (acj Toast, Tu dong danh, Khan gia)
 */
public final class UiStageLayerPipeline {
    public static final int Z11_BASE_COMBAT_HUD = 11;
    public static final int Z12_FLOATING_HUD_MARQUEE = 12;
    public static final int Z13_QUICK_CHAT_NPC = 13;
    public static final int Z14_PRIMARY_WINDOWS = 14;
    public static final int Z15_DETAIL_POPUPS = 15;
    public static final int Z16_CONTEXT_MENU = 16;
    public static final int Z17_BLOCKING_MODALS = 17;
    public static final int Z18_SYSTEM_TOP_OVERLAY = 18;

    private static final MarqueeStageActor MARQUEE_STAGE_ACTOR = new MarqueeStageActor();

    private UiStageLayerPipeline() {}

    public static boolean isMarqueeHostedOnStage() {
        return true;
    }

    public static void enforceAnfZOrder(anf panel) {
        if (panel == null) return;
        sortChildrenInPlace(panel, 0);
    }

    public static void enforceStageZOrder(ajy rawScreen, Stage stage) {
        if (rawScreen == null || stage == null) {
            return;
        }
        Group root = stage.getRoot();
        if (root == null) {
            return;
        }
        if (!(rawScreen instanceof ajx)) {
            sortChildrenInPlace(root, 1);
            return;
        }
        ajx screen = (ajx) rawScreen;
        MARQUEE_STAGE_ACTOR.bind(screen);
        if (MARQUEE_STAGE_ACTOR.getParent() != root) {
            root.addActor(MARQUEE_STAGE_ACTOR);
        }
        ye canvas = screen.k();
        if (canvas != null && canvas.bd() != null) {
            enforceAnfZOrder(canvas.bd());
        }
        hideOrphanItemPopupIfNeeded(root);
        sortChildrenInPlace(root, 2);
    }

    private static void hideOrphanItemPopupIfNeeded(Group root) {
        SnapshotArray<Actor> ch = root.getChildren();
        boolean anyOwnerWindowOpen = false;
        atq visiblePopupInfo = null;
        for (int i = 0; i < ch.size; i++) {
            Actor a = ch.get(i);
            if (a == null || !a.isVisible()) continue;
            if (a instanceof alv || a instanceof atz || a instanceof aua) {
                anyOwnerWindowOpen = true;
            } else if (a instanceof atq) {
                visiblePopupInfo = (atq) a;
            }
        }
        if (!anyOwnerWindowOpen && visiblePopupInfo != null) {
            visiblePopupInfo.setVisible(false);
        }
    }

    private static int rankChild(Actor actor, int mode) {
        if (mode == 0) return rankAnf(actor);
        if (mode == 1) return rankNonGameStage(actor);
        return rankStage(actor);
    }

    private static void sortChildrenInPlace(Group group, int mode) {
        SnapshotArray<Actor> ch = group.getChildren();
        int n = ch.size;
        if (n <= 1) return;
        int prevRank = rankChild(ch.get(0), mode);
        boolean ordered = true;
        for (int i = 1; i < n; i++) {
            int r = rankChild(ch.get(i), mode);
            if (r < prevRank) {
                ordered = false;
                break;
            }
            prevRank = r;
        }
        if (ordered) return;

        for (int i = 1; i < n; i++) {
            Actor cur = ch.get(i);
            int curRank = rankChild(cur, mode);
            int insertIdx = i;
            while (insertIdx > 0) {
                int leftRank = rankChild(ch.get(insertIdx - 1), mode);
                if (leftRank <= curRank) break;
                insertIdx--;
            }
            if (insertIdx < i) {
                cur.setZIndex(insertIdx);
            }
        }
    }

    private static int rankNonGameStage(Actor actor) {
        if (actor instanceof NroLoginCreateUi) {
            return Z12_FLOATING_HUD_MARQUEE;
        }
        if (actor instanceof atu) {
            return Z16_CONTEXT_MENU;
        }
        if (actor instanceof ato || actor instanceof atr || actor instanceof atp
            || actor instanceof att || actor instanceof atv || actor instanceof atw
            || actor instanceof ats || actor instanceof atx || actor instanceof auh) {
            return Z17_BLOCKING_MODALS;
        }
        if (actor instanceof TextraLabel) {
            return Z18_SYSTEM_TOP_OVERLAY;
        }
        return Z11_BASE_COMBAT_HUD;
    }

    private static int rankAnf(Actor actor) {
        if (actor instanceof anq) {
            return Z13_QUICK_CHAT_NPC * 10;
        }
        if (actor instanceof anw) {
            return Z12_FLOATING_HUD_MARQUEE * 10 + 1;
        }
        if (actor instanceof aoa || actor instanceof anz || actor instanceof WorldChatTopHudHelper.HudGroup || actor instanceof anr || actor instanceof BossEngine.HudBuffActor || actor instanceof ClanOffscreenEdgeActor) {
            return Z12_FLOATING_HUD_MARQUEE * 10;
        }
        return Z11_BASE_COMBAT_HUD * 10;
    }

    private static int rankStage(Actor actor) {
        if (actor instanceof anf) {
            return Z11_BASE_COMBAT_HUD;
        }
        if (actor instanceof MarqueeStageActor) {
            return Z12_FLOATING_HUD_MARQUEE;
        }
        if (actor instanceof aty) {
            return Z13_QUICK_CHAT_NPC;
        }
        if (actor instanceof alv || actor instanceof atz || actor instanceof aua) {
            return Z14_PRIMARY_WINDOWS;
        }
        if (actor instanceof atq || actor instanceof aop.SubModalBackdrop
            || actor instanceof auc || actor instanceof aub) {
            return Z15_DETAIL_POPUPS;
        }
        if (actor instanceof atu) {
            return Z16_CONTEXT_MENU;
        }
        if (actor instanceof ato || actor instanceof atr || actor instanceof atp
            || actor instanceof att || actor instanceof atv || actor instanceof atw
            || actor instanceof ats || actor instanceof atx || actor instanceof auh) {
            return Z17_BLOCKING_MODALS;
        }
        if (actor instanceof TextraLabel) {
            return Z18_SYSTEM_TOP_OVERLAY;
        }
        return Z14_PRIMARY_WINDOWS;
    }

    public static final class MarqueeStageActor extends Actor {
        private ajx screen;
        private ajx cachedForScreen;
        private aci cachedMarquee;
        private final Color savedColor = new Color(1.0f, 1.0f, 1.0f, 1.0f);
        private final Matrix4 savedProj = new Matrix4();
        private final Matrix4 savedTrans = new Matrix4();

        public MarqueeStageActor() {
            this.setTouchable(Touchable.disabled);
            this.setBounds(0.0f, 0.0f, (float) ye.i, (float) ye.j);
        }

        void bind(ajx screen) {
            this.screen = screen;
        }

        private static aci resolveMarquee(ajx screen) {
            if (screen == null || screen.l() == null) return null;
            Array<xv> ch = screen.l().d();
            for (int i = 0; i < ch.size; i++) {
                xv c = ch.get(i);
                if (c instanceof aci) return (aci) c;
            }
            return null;
        }

        @Override
        public void draw(Batch batch, float parentAlpha) {
            if (this.screen == null || batch == null) return;
            if (this.cachedForScreen != this.screen || this.cachedMarquee == null) {
                this.cachedForScreen = this.screen;
                this.cachedMarquee = resolveMarquee(this.screen);
            }
            if (this.cachedMarquee == null || !this.cachedMarquee.f()) return;
            acw g = this.screen.x();
            if (g == null) return;
            boolean wasDrawing = batch.isDrawing();
            this.savedColor.set(batch.getColor());
            this.savedProj.set(batch.getProjectionMatrix());
            this.savedTrans.set(batch.getTransformMatrix());
            int prevSrc = batch.getBlendSrcFunc();
            int prevDst = batch.getBlendDstFunc();
            int prevSrcA = batch.getBlendSrcFuncAlpha();
            int prevDstA = batch.getBlendDstFuncAlpha();
            ShaderProgram prevShader = batch.getShader();
            Batch prevBatch = g.j();
            boolean swapped = (prevBatch != batch);
            if (swapped) {
                g.a(batch);
            }
            try {
                this.cachedMarquee.renderOnStage(g);
            } finally {
                if (swapped) {
                    g.a(prevBatch);
                }
                if (batch.getShader() != prevShader) {
                    batch.setShader(prevShader);
                }
                if (batch.getBlendSrcFunc() != prevSrc || batch.getBlendDstFunc() != prevDst
                    || batch.getBlendSrcFuncAlpha() != prevSrcA || batch.getBlendDstFuncAlpha() != prevDstA) {
                    batch.setBlendFunctionSeparate(prevSrc, prevDst, prevSrcA, prevDstA);
                }
                if (!batch.getProjectionMatrix().equals(this.savedProj)) {
                    batch.setProjectionMatrix(this.savedProj);
                }
                if (!batch.getTransformMatrix().equals(this.savedTrans)) {
                    batch.setTransformMatrix(this.savedTrans);
                }
                batch.setColor(this.savedColor);
                if (wasDrawing && !batch.isDrawing()) {
                    batch.begin();
                }
            }
        }
    }
}
