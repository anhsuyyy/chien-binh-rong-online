import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.scenes.scene2d.InputEvent;
import com.badlogic.gdx.scenes.scene2d.Touchable;
import com.badlogic.gdx.scenes.scene2d.utils.ClickListener;

/**
 * Các loại thẻ dòng trong Giao diện Bạn bè (SocialFriendsTab):
 *  - FriendEntryRow (Danh sách bạn), ReceivedEntryRow (Lời mời), SentEntryRow (Đã gửi), ZonePlayerRow (Trong khu).
 */
final class SocialFriendRowCards {
    static final Color ONLINE_GREEN = new Color(0.24f, 0.88f, 0.36f, 1.0f);
    static final Color OFFLINE_GRAY = new Color(0.76f, 0.76f, 0.78f, 1.0f);

    private SocialFriendRowCards() {}

    static acx resolveAvatar(int classId, int directAvatarId) {
        aey cc = aey.a(classId);
        if (cc != null && cc.c != null && !cc.c.isEmpty()) {
            acx tex = acx.a(cc.c);
            if (tex != null && tex.d() != null) {
                return tex;
            }
        }
        if (directAvatarId > 0) {
            acx tex = acx.a(directAvatarId);
            if (tex != null && tex.d() != null) {
                return tex;
            }
        }
        return acx.a(110100);
    }

    static final class EmptyHintRow extends akz {
        private final String text;

        EmptyHintRow(acw graphics, String text) {
            super(graphics);
            this.text = text;
        }

        @Override
        public void draw(Batch batch, float parentAlpha) {
            this.a.a(aeh.g, this.text, this.getX() + this.getWidth() * 0.5f, this.getY() + this.getHeight() * 0.5f, acv.e, 24.0f, OFFLINE_GRAY);
            this.a.d();
        }
    }

    private static abstract class BaseSocialRow extends akz {
        private final acy cardBg = acy.a("mainimg/53", 12);
        private final acx avatarFrame = acx.a("ui/ingame/Frame_Avatar");

        BaseSocialRow(acw graphics) {
            super(graphics);
            this.setTouchable(Touchable.enabled);
        }

        protected void drawBaseCard(int classId, int fallbackAv, String name, int level, String rightLabel, Color rightColor) {
            float ps = UiCrispUtil.physScale(this);
            float dx = UiCrispUtil.snap(this.getX(), ps);
            float dy = UiCrispUtil.snap(this.getY(), ps);
            this.a.d();
            this.a.a(this.cardBg.a(), dx, dy, this.getWidth(), this.getHeight(), acv.g);
            float avX = UiCrispUtil.snap(dx + 60.0f, ps);
            float avY = UiCrispUtil.snap(dy + 47.0f, ps);
            this.a.b(this.avatarFrame, avX, avY, 72.0f, 72.0f, 0.0f, acv.e);
            acx av = resolveAvatar(classId, fallbackAv);
            if (av != null) {
                this.a.b(av, avX, avY, 64.0f, 64.0f, 0.0f, acv.e);
            }
            this.a.a(aeh.g, name != null ? name : "", UiCrispUtil.snap(dx + 114.0f, ps), UiCrispUtil.snap(dy + 64.0f, ps), acv.g, 27.0f, Color.WHITE);
            this.a.a(aeh.g, "Cấp độ: " + Math.max(1, level), UiCrispUtil.snap(dx + 114.0f, ps), UiCrispUtil.snap(dy + 26.0f, ps), acv.g, 24.0f, akx.a.h);
            if (rightLabel != null) {
                this.a.a(aeh.g, rightLabel, UiCrispUtil.snap(dx + 485.0f, ps), UiCrispUtil.snap(dy + 47.0f, ps), acv.e, 24.0f, rightColor);
            }
            this.a.d();
        }
    }

    static final class FriendEntryRow extends BaseSocialRow {
        private final agd friend;

        FriendEntryRow(acw graphics, final agd friend) {
            super(graphics);
            this.friend = friend;
            alg pmBtn = new alg(graphics, aeh.g, 24, "Chat riêng");
            pmBtn.setSize(156.0f, 50.0f);
            pmBtn.setPosition(618.0f, 22.0f);
            pmBtn.addListener(new ClickListener() {
                @Override
                public void clicked(InputEvent event, float x, float y) {
                    event.stop();
                    SocialActionPopupHelper.openPrivateChatWith(friend.a, friend.b);
                }
            });
            this.addActor(pmBtn);

            alg infoBtn = new alg(graphics, aeh.g, 24, "Thông tin");
            infoBtn.setSize(152.0f, 50.0f);
            infoBtn.setPosition(786.0f, 22.0f);
            infoBtn.addListener(new ClickListener() {
                @Override
                public void clicked(InputEvent event, float x, float y) {
                    event.stop();
                    SocialActionPopupHelper.requestInspectPlayer(friend.a);
                }
            });
            this.addActor(infoBtn);

            ali delBtn = new ali(graphics, aeh.g, 24, "Xoá bạn");
            delBtn.setSize(138.0f, 50.0f);
            delBtn.setPosition(950.0f, 22.0f);
            delBtn.addListener(new ClickListener() {
                @Override
                public void clicked(InputEvent event, float x, float y) {
                    event.stop();
                    adz.a().bg(friend.a);
                }
            });
            this.addActor(delBtn);

            this.addListener(new ClickListener() {
                @Override
                public void clicked(InputEvent event, float x, float y) {
                    SocialActionPopupHelper.openPlayerPopup(FriendEntryRow.this, x, 0.0f, friend.a, friend.b, false, false);
                }
            });
        }

        @Override
        public void draw(Batch batch, float parentAlpha) {
            drawBaseCard(
                this.friend.c, 0, this.friend.b, this.friend.d,
                this.friend.e ? "Trực tuyến" : "Ngoại tuyến",
                this.friend.e ? ONLINE_GREEN : OFFLINE_GRAY
            );
            super.draw(batch, parentAlpha);
        }
    }

    static final class ReceivedEntryRow extends BaseSocialRow {
        private final age req;

        ReceivedEntryRow(acw graphics, final age req) {
            super(graphics);
            this.req = req;
            alg okBtn = new alg(graphics, aeh.g, 24, "Đồng ý");
            okBtn.setSize(146.0f, 50.0f);
            okBtn.setPosition(764.0f, 22.0f);
            okBtn.addListener(new ClickListener() {
                @Override
                public void clicked(InputEvent event, float x, float y) {
                    event.stop();
                    adz.a().bi(req.a);
                }
            });
            this.addActor(okBtn);

            ali noBtn = new ali(graphics, aeh.g, 24, "Từ chối");
            noBtn.setSize(146.0f, 50.0f);
            noBtn.setPosition(924.0f, 22.0f);
            noBtn.addListener(new ClickListener() {
                @Override
                public void clicked(InputEvent event, float x, float y) {
                    event.stop();
                    adz.a().bj(req.a);
                }
            });
            this.addActor(noBtn);

            this.addListener(new ClickListener() {
                @Override
                public void clicked(InputEvent event, float x, float y) {
                    SocialActionPopupHelper.openPlayerPopup(ReceivedEntryRow.this, x, 0.0f, req.a, req.b, false, false);
                }
            });
        }

        @Override
        public void draw(Batch batch, float parentAlpha) {
            drawBaseCard(this.req.c, 0, this.req.b, this.req.d, null, OFFLINE_GRAY);
            super.draw(batch, parentAlpha);
        }
    }

    static final class SentEntryRow extends BaseSocialRow {
        private final agf sent;

        SentEntryRow(acw graphics, final agf sent) {
            super(graphics);
            this.sent = sent;
            ali cancelBtn = new ali(graphics, aeh.g, 24, "Huỷ lời mời");
            cancelBtn.setSize(170.0f, 50.0f);
            cancelBtn.setPosition(896.0f, 22.0f);
            cancelBtn.addListener(new ClickListener() {
                @Override
                public void clicked(InputEvent event, float x, float y) {
                    event.stop();
                    adz.a().bh(sent.a);
                }
            });
            this.addActor(cancelBtn);

            this.addListener(new ClickListener() {
                @Override
                public void clicked(InputEvent event, float x, float y) {
                    SocialActionPopupHelper.openPlayerPopup(SentEntryRow.this, x, 0.0f, sent.a, sent.b, false, false);
                }
            });
        }

        @Override
        public void draw(Batch batch, float parentAlpha) {
            drawBaseCard(this.sent.c, 0, this.sent.b, this.sent.d, null, OFFLINE_GRAY);
            super.draw(batch, parentAlpha);
        }
    }

    static final class ZonePlayerRow extends BaseSocialRow {
        private final abh player;

        ZonePlayerRow(acw graphics, final abh player) {
            super(graphics);
            this.player = player;
            alg pmBtn = new alg(graphics, aeh.g, 24, "Chat riêng");
            pmBtn.setSize(156.0f, 50.0f);
            pmBtn.setPosition(618.0f, 22.0f);
            pmBtn.addListener(new ClickListener() {
                @Override
                public void clicked(InputEvent event, float x, float y) {
                    event.stop();
                    SocialActionPopupHelper.openPrivateChatWith(player.a, player.r());
                }
            });
            this.addActor(pmBtn);

            alg infoBtn = new alg(graphics, aeh.g, 24, "Thông tin");
            infoBtn.setSize(152.0f, 50.0f);
            infoBtn.setPosition(786.0f, 22.0f);
            infoBtn.addListener(new ClickListener() {
                @Override
                public void clicked(InputEvent event, float x, float y) {
                    event.stop();
                    SocialActionPopupHelper.requestInspectPlayer(player.a);
                }
            });
            this.addActor(infoBtn);

            boolean friend = SocialActionPopupHelper.isFriend(player.a);
            boolean pending = SocialActionPopupHelper.hasSentRequest(player.a);
            alg addBtn = new alg(graphics, aeh.g, 24, friend ? "Đã bạn" : (pending ? "Đã gửi" : "Kết bạn"));
            addBtn.setSize(144.0f, 50.0f);
            addBtn.setPosition(950.0f, 22.0f);
            addBtn.addListener(new ClickListener() {
                @Override
                public void clicked(InputEvent event, float x, float y) {
                    event.stop();
                    adz.a().bf(player.a);
                }
            });
            this.addActor(addBtn);

            this.addListener(new ClickListener() {
                @Override
                public void clicked(InputEvent event, float x, float y) {
                    SocialActionPopupHelper.openPlayerPopup(ZonePlayerRow.this, x, 0.0f, player.a, player.r(), false, false);
                }
            });
        }

        @Override
        public void draw(Batch batch, float parentAlpha) {
            int cid = (this.player.t != null && this.player.t.f != null) ? this.player.t.f.a : 1;
            int fav = this.player.t != null ? this.player.t.c : 0;
            int lv = this.player.t != null ? this.player.t.g : 1;
            drawBaseCard(cid, fav, SocialActionPopupHelper.cleanDisplayName(this.player.r()), lv, "Cùng khu", ONLINE_GREEN);
            super.draw(batch, parentAlpha);
        }
    }
}
