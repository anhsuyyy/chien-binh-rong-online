import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.scenes.scene2d.InputEvent;
import com.badlogic.gdx.scenes.scene2d.ui.ButtonGroup;
import com.badlogic.gdx.scenes.scene2d.ui.ScrollPane;
import com.badlogic.gdx.scenes.scene2d.ui.Table;
import com.badlogic.gdx.scenes.scene2d.utils.ClickListener;
import com.badlogic.gdx.utils.Array;
import com.badlogic.gdx.utils.Pool;
import com.github.tommyettinger.textra.TextraLabel;

/**
 * DailyQuestTab (ars in tlr103):
 *  - Tiêu đề ô thưởng thống nhất "Phần thưởng" (Server trao đủ cả 3 phần thưởng).
 *  - Null-guard an toàn cho afz.cf / afz.cf.a / ail.g, sửa chọn mặc định & gửi cmd=48 đồng bộ khi mở tab.
 *  - Font sáng có viền aeh.g >= 24pt sắc nét trên nền tối mainimg/46, 128, 129.
 */
public class ars extends aly {
    private static final agh[] EMPTY_REWARDS = new agh[0];
    private static final atq.e ATQ_MODE_C = aod.resolveObfEnum("atq$e", "c");

    private final acy panelPatch = acy.a("mainimg/46", 10);
    private final Pool<DailyRow> rowPool;
    private final Pool<all> slotPool;
    private Table listTable;
    private TextraLabel detailTitleLabel;
    private TextraLabel detailLabel;
    private TextraLabel rewardHeaderLabel;
    private Table rewardsTable;
    private ail selectedQuest;
    private long lastSyncMs;

    public ars(acw graphics) {
        super(graphics);
        this.rowPool = new Pool<DailyRow>() {
            private final ButtonGroup<DailyRow> group = new ButtonGroup<DailyRow>();
            @Override protected DailyRow newObject() {
                final DailyRow row = new DailyRow(ars.this.h);
                this.group.add(row);
                row.addListener(new ClickListener() {
                    @Override public void clicked(InputEvent event, float x, float y) {
                        ars.this.selectedQuest = row.quest;
                        ars.this.showQuestDetail(row.quest);
                    }
                });
                return row;
            }
        };
        this.slotPool = new Pool<all>() {
            @Override protected all newObject() {
                final all slot = new all(ars.this.h);
                slot.b(false);
                slot.e(true);
                slot.addListener(new ClickListener() {
                    @Override public void clicked(InputEvent event, float x, float y) {
                        if (slot.a() != null && !slot.a().b()) atq.a().a((Actor) slot, slot.a(), ATQ_MODE_C, atq.m);
                    }
                });
                return slot;
            }
        };
        buildUi();
    }

    private void buildUi() {
        this.top().left();

        NineBox leftBox = new NineBox(this.h, this.panelPatch);
        leftBox.pad(5.0f);
        this.add(leftBox).width(500.0f).expandY().fill().padRight(5.0f);

        this.listTable = new Table();
        this.listTable.top().left().padRight(5.0f);
        ScrollPane listScroll = avb.c(this.listTable, true);
        leftBox.add(listScroll).expand().fill();

        Table rightCol = new Table();
        rightCol.top().left();
        this.add(rightCol).expand().fill();

        NineBox detailBox = new NineBox(this.h, this.panelPatch);
        detailBox.pad(5.0f);
        rightCol.add(detailBox).height(450.0f).expandX().fill().padBottom(5.0f).row();

        this.detailTitleLabel = new TextraLabel("", aeh.a(aeh.g, (int) UiPalette.SIZE_TITLE, 1.85f));
        this.detailTitleLabel.setWrap(true);
        this.detailTitleLabel.setAlignment(10);

        this.detailLabel = new TextraLabel("", aeh.a(aeh.g, (int) UiPalette.SIZE_SLOT, 1.85f));
        this.detailLabel.setWrap(true);
        this.detailLabel.setAlignment(10);
        Table detailWrap = new Table();
        detailWrap.top().left().pad(15.0f);
        detailWrap.add(this.detailTitleLabel).expandX().fillX().top().left().padBottom(12.0f).row();
        detailWrap.add(this.detailLabel).expand().fill().top().left();
        detailBox.add(avb.c(detailWrap, true)).expand().fill();

        NineBox rewardBox = new NineBox(this.h, this.panelPatch);
        rewardBox.top().left().pad(10.0f);
        rightCol.add(rewardBox).expand().fill();

        this.rewardHeaderLabel = new TextraLabel("", aeh.a(aeh.g, (int) UiPalette.SIZE_BTN));
        rewardBox.add(this.rewardHeaderLabel).expandX().fill().padBottom(25.0f).row();

        this.rewardsTable = new Table();
        this.rewardsTable.left().pad(10.0f);
        ScrollPane rewardScroll = avb.c(this.rewardsTable, false);
        rewardScroll.setScrollingDisabled(false, true);
        rewardBox.add(rewardScroll).expand().fill();
    }

    @Override
    public void b() {
        requestDailySyncIfNeeded();
    }

    private void requestDailySyncIfNeeded() {
        boolean empty = afz.cf == null || afz.cf.a == null || afz.cf.a.size == 0;
        long now = System.currentTimeMillis();
        if ((!empty && (now - this.lastSyncMs) < 5000L) || adz.a() == null || !adz.a().c()) return;
        this.lastSyncMs = now;
        aee msg = new aee(48);
        try { adz.a().b().a(msg); } catch (Throwable ignored) {} finally { msg.r(); }
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    private static void clearPoolChildren(Table tbl, Pool pool, Class<?> itemType) {
        for (Actor child : tbl.getChildren()) {
            if (itemType.isInstance(child)) pool.free(child);
        }
        tbl.clear();
    }

    private void showQuestDetail(ail q) {
        if (q == null) {
            this.detailTitleLabel.setText("");
            this.detailLabel.setText("");
            this.rewardHeaderLabel.setText("");
            clearPoolChildren(this.rewardsTable, this.slotPool, all.class);
            return;
        }
        String title = q.b != null ? q.b : "";
        String hint = q.c != null ? q.c : "";
        this.detailTitleLabel.setText(title.isEmpty() ? "" : (UiPalette.TAG_GOLD + title));
        this.detailLabel.setText(hint.isEmpty() ? "" : (UiPalette.TAG_GREEN + "Gợi ý: " + UiPalette.TAG_WHITE + hint));

        agh[] rewards = q.g != null ? q.g : EMPTY_REWARDS;
        if (this.rewardsTable.getChildren().size != rewards.length) {
            clearPoolChildren(this.rewardsTable, this.slotPool, all.class);
            for (int idx = 0; idx < rewards.length; idx++) {
                this.rewardsTable.add(this.slotPool.obtain()).size(115.0f).pad(6.0f).fill();
            }
        }
        for (int idx = 0; idx < rewards.length; idx++) {
            ((all) this.rewardsTable.getChild(idx)).a(rewards[idx]);
        }
        this.rewardHeaderLabel.setText(UiPalette.TAG_GOLD + "Phần thưởng");
    }

    @Override
    public void a(float dt) {
        aik daily = afz.cf;
        Array<ail> list = (daily != null) ? daily.a : null;
        if (list == null || list.size == 0) {
            this.selectedQuest = null;
            clearPoolChildren(this.listTable, this.rowPool, DailyRow.class);
            showQuestDetail(null);
            return;
        }
        if (this.listTable.getChildren().size != list.size) {
            clearPoolChildren(this.listTable, this.rowPool, DailyRow.class);
            for (int idx = 0; idx < list.size; idx++) {
                this.listTable.add(this.rowPool.obtain()).minHeight(90.0f).growX().pad(5.0f).row();
            }
        }
        ail matched = null;
        int selectedId = this.selectedQuest != null ? this.selectedQuest.a : -1;
        for (int idx = 0; idx < list.size; idx++) {
            ail q = list.get(idx);
            DailyRow row = (DailyRow) this.listTable.getChild(idx);
            row.setQuest(q);
            if (q != null && (q == this.selectedQuest || (selectedId > 0 && q.a == selectedId))) {
                matched = q;
                row.setChecked(true);
            }
        }
        if (matched == null) {
            matched = list.get(0);
            ((DailyRow) this.listTable.getChild(0)).setChecked(true);
        }
        this.selectedQuest = matched;
        showQuestDetail(matched);
    }

    private static final class NineBox extends auh {
        private final acy patch;
        NineBox(acw graphics, acy patch) { super(graphics); this.patch = patch; }
        @Override public void draw(Batch batch, float parentAlpha) {
            this.h.a(this.patch.a(), this.getX(), this.getY(), this.getWidth(), this.getHeight(), acv.g);
            super.draw(batch, parentAlpha);
        }
    }

    private static final class DailyRow extends akz {
        private final acy bgNormal = acy.a("mainimg/128", 12);
        private final acy bgSelected = acy.a("mainimg/129", 12);
        private TextraLabel titleLabel;
        private TextraLabel progressLabel;
        ail quest;

        DailyRow(acw graphics) {
            super(graphics);
            this.top().left().pad(8.0f, 12.0f, 8.0f, 12.0f);
            this.titleLabel = new TextraLabel("", aeh.a(aeh.g, (int) UiPalette.SIZE_BTN, 1.85f));
            this.titleLabel.setWrap(true);
            this.titleLabel.setAlignment(10);
            this.add(this.titleLabel).expandX().fillX().top().left().padBottom(4.0f).row();

            this.progressLabel = new TextraLabel("", aeh.a(aeh.g, (int) UiPalette.SIZE_DESC, 1.85f));
            this.progressLabel.setWrap(true);
            this.progressLabel.setAlignment(10);
            this.add(this.progressLabel).expandX().fillX().top().left();
        }

        void setQuest(ail q) {
            this.quest = q;
            if (q == null) {
                this.titleLabel.setText("");
                this.progressLabel.setText("");
                return;
            }
            this.titleLabel.setText(q.b != null ? (UiPalette.TAG_WHITE + q.b) : "");
            this.progressLabel.setText(q.e < q.d
                ? (UiPalette.TAG_GOLD + q.e + "/" + q.d)
                : (UiPalette.TAG_GREEN + "Đã hoàn thành"));
        }

        @Override
        public void draw(Batch batch, float parentAlpha) {
            acy patch = this.isChecked() ? this.bgSelected : this.bgNormal;
            this.a.a(patch.a(), this.getX(), this.getY(), this.getWidth(), this.getHeight(), acv.g);
            this.a.d();
            super.draw(batch, parentAlpha);
        }
    }
}
