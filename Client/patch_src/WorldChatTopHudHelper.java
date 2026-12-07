import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.scenes.scene2d.Group;
import com.badlogic.gdx.scenes.scene2d.InputEvent;
import com.badlogic.gdx.scenes.scene2d.Touchable;
import com.badlogic.gdx.scenes.scene2d.utils.ClickListener;
import com.badlogic.gdx.utils.Array;

import java.util.ArrayDeque;

/**
 * Cụm HUD Chat góc phải trên (WorldChatTopHudHelper):
 *  - Đặt ngay dưới cụm Tên Map | Khu vực:
 *      [Thẻ Trắng Bo Góc Viền Đen 15s (WorldChatCardActor)]
 *      + [Nút Tròn Cam Icon Mess/Chat (750032/750033) bật Chat thường]
 *  - Xử lý gói cmd=5, sub=2 tách biệt:
 *      + senderId > 0: Chat Thế Giới người chơi -> afz.o + Thẻ Trắng 15s (KHÔNG xuống dải đen đáy).
 *      + senderId <= 0: Thông báo Hệ thống -> afz.t + dải đen đáy ajx.b(msg) (KHÔNG lên Thẻ Trắng).
 */
public final class WorldChatTopHudHelper {
    public static final float DISPLAY_SECONDS = 15.0f;
    private static final int MAX_QUEUE_SIZE = 20;
    private static final int MAX_SYSTEM_HISTORY = 200;

    private static final float BTN_SIZE = 88.0f;
    private static final float GAP_X = 10.0f;
    private static final float CARD_W = 416.0f;
    private static final float CARD_H = 96.0f;

    public static final class WorldChatEntry {
        public final int playerId;
        public final String senderName;
        public final String message;
        public final int charDataId;

        public WorldChatEntry(int playerId, String senderName, String message, int charDataId) {
            this.playerId = playerId;
            this.senderName = senderName != null ? senderName : "";
            this.message = message != null ? message : "";
            this.charDataId = charDataId;
        }
    }

    private static final long DISPLAY_DURATION_MS = 15_000L;
    private static final ArrayDeque<WorldChatEntry> QUEUE = new ArrayDeque<WorldChatEntry>();
    private static WorldChatEntry activeEntry = null;
    private static long activeStartMs = 0L;
    private static long activeEndMs = 0L;
    private static float scrollOffset = 0.0f;
    private static float scrollPauseTimer = 0.65f;
    private static TextureRegion cardBgRegion = null;

    private WorldChatTopHudHelper() {}

    public static synchronized void resetAll() {
        QUEUE.clear();
        activeEntry = null;
        activeStartMs = 0L;
        activeEndMs = 0L;
        scrollOffset = 0.0f;
        scrollPauseTimer = 0.65f;
    }

    public static void handleCmd5Sub2(ajx screen, aee pkt) {
        if (pkt == null) {
            return;
        }
        int senderId = pkt.e();
        String senderName = pkt.j();
        String text = pkt.j();
        int charDataId = -1;
        try {
            if (pkt.p() != null && pkt.p().available() >= 4) {
                charDataId = pkt.e();
            }
        } catch (Throwable ignored) {
        }

        if (senderId <= 0) {
            Array<ahk> sysArr = afz.t;
            if (sysArr != null) {
                if (sysArr.size >= MAX_SYSTEM_HISTORY) {
                    sysArr.removeIndex(0);
                }
                sysArr.add(new ahk(0, "Hệ thống", text != null ? text : ""));
            }
            if (screen != null && screen.k() != null) {
                screen.k().az();
            }
            if (screen != null && text != null && !text.isEmpty()) {
                screen.b(text);
            }
            return;
        }

        if (afz.o != null) {
            if (afz.o.size >= MAX_SYSTEM_HISTORY) {
                afz.o.removeIndex(0);
            }
            afz.o.add(new ahk(senderId, senderName != null ? senderName : "", text != null ? text : ""));
        }
        if (screen != null && screen.k() != null) {
            screen.k().az();
        }
        if (charDataId <= 0) {
            charDataId = resolveSenderCharDataId(screen, senderId);
        }
        enqueueWorldChat(senderId, senderName, text, charDataId);
    }

    private static int resolveSenderCharDataId(ajx screen, int senderId) {
        try {
            abh me = abh.aa();
            if (me != null && me.a == senderId && me.w > 0) {
                return me.w;
            }
            if (screen != null) {
                abh target = screen.a(senderId);
                if (target != null && target.w > 0) {
                    return target.w;
                }
            }
        } catch (Throwable ignored) {
        }
        return 102;
    }

    public static synchronized void enqueueWorldChat(int playerId, String senderName, String msg, int charDataId) {
        if (playerId <= 0 || msg == null || msg.trim().isEmpty()) {
            return;
        }
        syncWallClock();
        WorldChatEntry entry = new WorldChatEntry(playerId, senderName, msg.trim(), charDataId > 0 ? charDataId : 102);
        if (activeEntry == null) {
            activateEntry(entry, System.currentTimeMillis());
        } else {
            while (QUEUE.size() >= MAX_QUEUE_SIZE) {
                QUEUE.pollFirst();
            }
            QUEUE.addLast(entry);
        }
    }

    private static void activateEntry(WorldChatEntry entry, long startMs) {
        activeEntry = entry;
        activeStartMs = startMs;
        activeEndMs = startMs + DISPLAY_DURATION_MS;
        scrollOffset = 0.0f;
        scrollPauseTimer = 0.65f;
    }

    public static synchronized void syncWallClock() {
        long now = System.currentTimeMillis();
        if (activeEntry == null) {
            WorldChatEntry next = QUEUE.pollFirst();
            if (next != null) {
                activateEntry(next, now);
            }
            return;
        }
        while (activeEntry != null && now >= activeEndMs) {
            long expiredAt = activeEndMs;
            WorldChatEntry next = QUEUE.pollFirst();
            if (next != null) {
                activateEntry(next, expiredAt);
            } else {
                activeEntry = null;
                activeStartMs = 0L;
                activeEndMs = 0L;
            }
        }
    }

    public static synchronized void tick(float dt) {
        syncWallClock();
    }

    public static HudGroup attachToGamePanel(anf panel, ye canvas) {
        if (panel == null || canvas == null) {
            return null;
        }
        HudGroup group = new HudGroup(panel, canvas);
        panel.addActor(group);
        return group;
    }

    public static void update(Actor hudActor, float dt) {
        syncWallClock();
        if (hudActor instanceof HudGroup) {
            ((HudGroup) hudActor).syncState();
        }
    }

    static synchronized WorldChatEntry getActiveEntry() {
        syncWallClock();
        return activeEntry;
    }

    static synchronized float getRemainingSec() {
        syncWallClock();
        if (activeEntry == null) {
            return 0.0f;
        }
        return Math.max(0.0f, (float) (activeEndMs - System.currentTimeMillis()) / 1000.0f);
    }

    static synchronized float getAnimElapsed() {
        if (activeEntry == null) {
            return 0.0f;
        }
        return Math.max(0.0f, (float) (System.currentTimeMillis() - activeStartMs) / 1000.0f);
    }

    static synchronized float advanceScroll(float dt, float loopSpan) {
        if (scrollPauseTimer > 0.0f) {
            scrollPauseTimer -= dt;
        } else {
            scrollOffset += 65.0f * dt;
            if (scrollOffset >= loopSpan) {
                scrollOffset -= loopSpan;
                scrollPauseTimer = 0.55f;
            }
        }
        return scrollOffset;
    }

    static TextureRegion getCardBg() {
        if (cardBgRegion != null) {
            return cardBgRegion;
        }
        cardBgRegion = UiCrispUtil.buildSdfRoundedRegion(
            (int) CARD_W,
            (int) CARD_H,
            14.0f,
            3.0f,
            new Color(0.10f, 0.10f, 0.12f, 1.0f),
            null,
            0.0f,
            Color.WHITE,
            null,
            0
        );
        return cardBgRegion;
    }

    static acx resolveCharIdleFrame(int charDataId, float elapsed) {
        try {
            aif cd = aif.a(charDataId);
            if (cd != null && cd.b != null) {
                aie idle = cd.b.get("idle");
                if (idle != null && idle.b != null && idle.b.length > 0) {
                    int idx = Math.abs((int) (elapsed * 5.0f)) % idle.b.length;
                    int fid = idle.b[idx];
                    if (fid > 0) {
                        return acx.a(fid);
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        return acx.a(100200);
    }

    public static final class HudGroup extends Group {
        private final WorldChatCardActor card;
        private final OrangeChatButton chatBtn;

        public HudGroup(anf panel, ye canvas) {
            float btnX = (float) ye.i - 12.0f - BTN_SIZE;
            float btnY = (float) ye.j - 53.0f - 10.0f - BTN_SIZE;
            float cardX = btnX - GAP_X - CARD_W;
            float cardY = btnY + (BTN_SIZE - CARD_H) * 0.5f;

            this.setBounds(0.0f, 0.0f, (float) ye.i, (float) ye.j);
            this.setTouchable(Touchable.childrenOnly);

            this.card = new WorldChatCardActor(canvas);
            this.card.setBounds(cardX, cardY, CARD_W, CARD_H);
            this.addActor(this.card);

            this.chatBtn = new OrangeChatButton(panel, canvas);
            this.chatBtn.setBounds(btnX, btnY, BTN_SIZE, BTN_SIZE);
            this.addActor(this.chatBtn);

            syncState();
        }

        public void syncState() {
            boolean hasActive = activeEntry != null;
            this.card.setVisible(hasActive);
            this.card.setTouchable(hasActive ? Touchable.enabled : Touchable.disabled);
        }
    }

    private static final class OrangeChatButton extends akz {
        private final acx normalIcon;
        private final acx activeIcon;
        private final anf ownerPanel;

        public OrangeChatButton(final anf panel, ye canvas) {
            super(canvas.m);
            this.ownerPanel = panel;
            this.normalIcon = acx.a(750032);
            this.activeIcon = acx.a(750033);
            this.addListener(new ClickListener() {
                @Override
                public void clicked(InputEvent event, float x, float y) {
                    if (ownerPanel != null) {
                        ownerPanel.c();
                    }
                }
            });
        }

        @Override
        public void draw(Batch batch, float parentAlpha) {
            if (this.isPressed()) {
                this.a.a(akx.a.b);
            }
            acx tex = this.isPressed() && this.activeIcon != null && this.activeIcon.d() != null
                ? this.activeIcon
                : this.normalIcon;
            if (tex != null && tex.d() != null) {
                this.a.b(tex, this.getX(), this.getY(), this.getWidth(), this.getHeight(), 0.0f, acv.g);
            }
            this.a.d();
        }
    }
}
