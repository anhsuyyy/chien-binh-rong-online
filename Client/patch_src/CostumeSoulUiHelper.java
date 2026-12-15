import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.scenes.scene2d.InputEvent;
import com.badlogic.gdx.scenes.scene2d.ui.Button;
import com.badlogic.gdx.scenes.scene2d.ui.Table;
import com.badlogic.gdx.scenes.scene2d.utils.ClickListener;
import com.badlogic.gdx.utils.Array;
import com.badlogic.gdx.utils.Pool;
import com.github.tommyettinger.textra.TextraLabel;

/**
 * Shared UI & Zero-GC state helper for Costume Soul tabs (asn Master / asm Pet):
 *  - Computes status & progressive cost text (#457 Đá linh hồn + Gold, UiPalette >= 24pt).
 *  - Validates fuse readiness (max 10, #457 >= count+1, Gold >= (count+1)*1M).
 *  - Builds 20-Gem confirm action before unsocketing (atq.am / atq.an).
 */
public final class CostumeSoulUiHelper {
    public static final int ITEM_MASTER_SOUL = 176;
    public static final int ITEM_PET_SOUL = 458;
    public static final int ITEM_SOUL_STONE = 457;
    public static final int MAX_EMBEDDED = 10;
    public static final long GOLD_PER_ORDINAL = 1_000_000L;
    public static final int UNSOCKET_GEM_FEE = 20;

    private static final atq.a MASTER_UNSOCKET_ACT = buildConfirmUnsocketAction(false);
    private static final atq.a PET_UNSOCKET_ACT = buildConfirmUnsocketAction(true);

    private CostumeSoulUiHelper() {}

    public static final class UiState {
        agh lastCostume;
        agh lastSoul;
        int lastCount = -1;
        int lastStones = -1;
        long lastGold = -1L;
        boolean lastDisabled = true;
        boolean initialized;
    }

    public static final class BackdropTable extends auh {
        private final acy bg = acy.a("mainimg/95", 12);

        public BackdropTable(acw graphics) {
            super(graphics);
        }

        @Override
        public void draw(Batch batch, float parentAlpha) {
            this.h.a(1.0f, 1.0f, 1.0f, 0.5f);
            this.h.a(this.bg.a(), this.getX(), this.getY(), this.getWidth(), this.getHeight(), acv.g);
            this.h.d();
            super.draw(batch, parentAlpha);
        }
    }

    public static int getEmbeddedCount(agh soulItem) {
        return (soulItem != null && !soulItem.b() && soulItem.p != null) ? soulItem.p.length : 0;
    }

    public static int countBagSoulStones() {
        if (afz.b == null) return 0;
        int total = 0;
        for (int i = 0; i < afz.b.size; i++) {
            agh it = afz.b.get(i);
            if (it != null && !it.b() && it.c != null && it.c.a == ITEM_SOUL_STONE) {
                total += Math.max(1, it.e);
            }
        }
        return total;
    }

    public static String buildStatusCostText(boolean isPet, agh soulItem, int stoneCount, long playerGold) {
        if (soulItem == null || soulItem.b()) return "";
        int count = getEmbeddedCount(soulItem);
        String line1 = UiPalette.TAG_WHITE + "Có " + UiPalette.TAG_GOLD + count + "/10"
            + "[reset] cải trang đang trú ngụ trong linh hồn" + (isPet ? " đệ tử" : "");
        if (count >= MAX_EMBEDDED) {
            return line1 + "\n" + UiPalette.TAG_GREEN + "Đã đạt tối đa 10/10 cải trang![reset]";
        }
        int needStone = count + 1;
        long needGold = needStone * GOLD_PER_ORDINAL;
        String stoneTag = (stoneCount >= needStone) ? UiPalette.TAG_GREEN : UiPalette.TAG_RED;
        String goldTag = (playerGold >= needGold) ? UiPalette.TAG_GREEN : UiPalette.TAG_RED;
        return line1 + "\n" + UiPalette.TAG_WHITE + "Phí ô " + needStone + ": "
            + stoneTag + needStone + " Đá linh hồn (có " + stoneCount + ")[reset] | "
            + goldTag + needStone + "M Vàng[reset] | " + UiPalette.TAG_GREEN + "100%[reset]";
    }

    public static boolean canFuse(agh costumeItem, agh soulItem, int stoneCount, long playerGold) {
        if (costumeItem == null || costumeItem.b() || soulItem == null || soulItem.b()) return false;
        int count = getEmbeddedCount(soulItem);
        if (count >= MAX_EMBEDDED) return false;
        int need = count + 1;
        return stoneCount >= need && playerGold >= (long) need * GOLD_PER_ORDINAL;
    }

    public static atq.a buildConfirmUnsocketAction(final boolean isPet) {
        return new atq.a(amc.ATQ_BTN_ORANGE, "Gỡ") {
            @Override
            public void a(final agh chosen) {
                if (chosen == null || chosen.b()) return;
                ato.a().a(
                    "Gỡ cải trang này trả về hành trang?\nPhí: " + UiPalette.TAG_GOLD + UNSOCKET_GEM_FEE + " Ngọc[reset]",
                    null,
                    new ato.c() {
                        @Override
                        public void a(Object o) {
                            (isPet ? atq.an : atq.am).a(chosen);
                        }
                    }
                );
            }
        };
    }

    public static Pool<all> createEmbeddedPool(final acw graphics, final boolean isPet) {
        final atq.a unsocketAct = isPet ? PET_UNSOCKET_ACT : MASTER_UNSOCKET_ACT;
        return new Pool<all>() {
            @Override
            protected all newObject() {
                final all slot = new all(graphics);
                slot.b(false);
                slot.e(true);
                slot.addListener(new ClickListener() {
                    @Override
                    public void clicked(InputEvent event, float x, float y) {
                        agh chosen = slot.a();
                        if (chosen == null || chosen.b()) return;
                        atq.a().a(unsocketAct, (Actor) slot, chosen, amc.ATQ_MODE_C, unsocketAct);
                    }
                });
                return slot;
            }
        };
    }

    public static void syncTabState(
        UiState st,
        boolean isPet,
        agh rawCostume,
        agh rawSoul,
        Array<agh> embedded,
        all costumeSlot,
        all soulSlot,
        Button fuseBtn,
        TextraLabel statusLbl,
        Table gridTable,
        Pool<all> slotPool
    ) {
        agh safeCostume = (rawCostume != null && !rawCostume.b()) ? rawCostume : agh.a;
        agh safeSoul = (rawSoul != null && !rawSoul.b()) ? rawSoul : agh.a;
        if (costumeSlot.a() != safeCostume) costumeSlot.a(safeCostume);
        if (soulSlot.a() != safeSoul) soulSlot.a(safeSoul);

        int count = getEmbeddedCount(safeSoul);
        int stones = countBagSoulStones();
        long gold = afz.i;

        if (!st.initialized || st.lastSoul != safeSoul || st.lastCount != count
                || st.lastStones != stones || st.lastGold != gold) {
            statusLbl.setText(buildStatusCostText(isPet, safeSoul, stones, gold));
            st.lastSoul = safeSoul;
            st.lastCount = count;
            st.lastStones = stones;
            st.lastGold = gold;
        }

        boolean can = canFuse(safeCostume, safeSoul, stones, gold);
        if (!st.initialized || st.lastDisabled != !can || st.lastCostume != safeCostume) {
            fuseBtn.setDisabled(!can);
            st.lastDisabled = !can;
            st.lastCostume = safeCostume;
        }
        st.initialized = true;

        int n = (embedded != null) ? embedded.size : 0;
        if (gridTable.getChildren().size != n) {
            for (int k = 0; k < gridTable.getChildren().size; k++) {
                Actor ch = gridTable.getChildren().get(k);
                if (ch instanceof all) slotPool.free((all) ch);
            }
            gridTable.clear();
            for (int idx = 0; idx < n; idx++) {
                all slot = slotPool.obtain();
                agh sub = embedded.get(idx);
                slot.a((sub != null && !sub.b()) ? sub : agh.a);
                gridTable.add(slot).size(115.0f).pad(5.0f).fill();
                if ((idx + 1) % 5 == 0) gridTable.row();
            }
        } else {
            for (int idx = 0; idx < n; idx++) {
                Actor ch = gridTable.getChildren().get(idx);
                if (ch instanceof all) {
                    agh sub = embedded.get(idx);
                    agh safeSub = (sub != null && !sub.b()) ? sub : agh.a;
                    if (((all) ch).a() != safeSub) ((all) ch).a(safeSub);
                }
            }
        }
    }
}
