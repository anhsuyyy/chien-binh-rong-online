import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.scenes.scene2d.InputEvent;
import com.badlogic.gdx.scenes.scene2d.ui.Button;
import com.badlogic.gdx.scenes.scene2d.ui.ButtonGroup;
import com.badlogic.gdx.scenes.scene2d.ui.Cell;
import com.badlogic.gdx.scenes.scene2d.ui.ScrollPane;
import com.badlogic.gdx.scenes.scene2d.ui.Table;
import com.badlogic.gdx.scenes.scene2d.utils.ClickListener;
import com.badlogic.gdx.utils.Array;
import com.badlogic.gdx.utils.Pool;
import java.util.Comparator;

/**
 * BagTable (amc in tlr103):
 *  - Enforces GDD §2B & §2B.6 strictly across all 6 Forge tabs:
 *    * 5 forgeable equip types: #1 Áo, #2 Quần, #3 Găng, #4 Giày, #27 Giáp luyện tập
 *    * j (Cường hóa +1..+7): 5 equips + #102 Đá cực quang xanh + #239 Đá bảo vệ
 *    * t (Linh Hồn Hóa 1..5 sao): ONLY the 5 forgeable equips (removed unused Đá bảo thạch!)
 *    * k (Khảm Linh Hồn Rồng): 5 equips + 7 Linh Hồn Rồng (#103..#109)
 *    * p (Khảm & Tháo 5 loại Đá): 5 equips + 5 valid Stone series (#117..#151) + #448 Bùa gỡ đá khảm
 *    * m (Ghép Đá Khảm 3->1): ONLY upgradable valid 5-color stones Lv.1..6 (excludes Lv.7 & deprecated pink/purple stones!)
 *    * i (Ghép Đá Cực Quang 10->1): ONLY #101 Mảnh đá cực quang xanh
 */
public class amc extends aly {
    public static final atq.e ATQ_MODE_C = aod.resolveObfEnum("atq$e", "c");
    public static final atq.b ATQ_BTN_ORANGE = aod.resolveObfEnum("atq$b", "b");

    private final int a = 5;
    private b b;
    private Array<all> c;
    private Table d;
    private ScrollPane e;
    private Pool<all> f;
    private aui g;
    private a i;
    private boolean j;

    /** Chỉ 4 món chính (Áo, Quần, Găng, Giày) mới được Cường hóa (+1..+7) và Khảm Đá Ngũ Sắc! */
    public static boolean isMain4EquipType(int type) {
        return type >= 1 && type <= 4;
    }

    /** 4 món chính + Giáp luyện tập (#219..#221, #449..#450) được Linh Hồn Hóa (1..5 sao) và Ép Linh Hồn Rồng / Ngọc Rồng (loại #432..#436 Áo khoác mùa đông)! */
    public static boolean isSoulEquipItem(int type, int tplId) {
        if (type >= 1 && type <= 4) return true;
        return type == 27 && !ExtendedEquipTooltipHelper.isWinterCoatId(tplId)
            && ExtendedEquipTooltipHelper.isTrainingArmorId(tplId);
    }

    /** 7 Linh Hồn Rồng (#103..#109) và 7 Ngọc Rồng (#182..#188) dùng cho tab Ép sao (cmd=1). */
    public static boolean isStarSocketOrbId(int tplId) {
        return (tplId >= 103 && tplId <= 109) || (tplId >= 182 && tplId <= 188);
    }

    public static boolean isForgeableEquipType(int type) {
        return isMain4EquipType(type);
    }

    public static boolean isValidSocketStoneId(int tplId) {
        return tplId >= 117 && tplId <= 151; // 5 colors Lv.1..7
    }

    public static boolean isMergeableStoneId(int tplId) {
        // 5 colors Lv.1..6 (excludes Lv.7: 123, 130, 137, 144, 151)
        if (tplId < 117 || tplId > 151) return false;
        return tplId != 123 && tplId != 130 && tplId != 137 && tplId != 144 && tplId != 151;
    }

    public amc(acw acw2, b b2) {
        super(acw2);
        this.top().left();
        this.b = b2;
        this.c = new Array<all>();
        this.f = new Pool<all>(){
            private ButtonGroup<Button> grp = new ButtonGroup<Button>();

            protected all a() {
                final all slot = new all(amc.this.h);
                this.grp.add(slot);
                slot.addListener(new ClickListener(){
                    @Override
                    public void clicked(InputEvent inputEvent, float f2, float f3) {
                        agh item = slot.a();
                        if (item == null || item.b() || item.c == null) {
                            return;
                        }
                        int tplId = item.c.a;
                        int iType = item.c.b;
                        switch (amc.this.b) {
                            case a: {
                                // Không có cơ chế Khóa đồ (atq.d là Khóa -> bỏ hẳn; atq.i là Vứt bỏ)!
                                agp cat = agp.a(iType);
                                if (cat == null) break;
                                boolean hasPet = (afz.d != null && afz.d.f < 0);
                                boolean canEquip = tplId != 201 && ((cat.c >= 0 && cat.c < 8) || cat.c == 9 || cat.c == 10 || cat.c == 12 || cat.c == 13);
                                boolean canPetEquip = hasPet && ((iType >= 1 && iType <= 4) || iType == 6 || tplId == 458);
                                boolean canUseConsumable = !canEquip && tplId != 458 && (iType == 13 || iType == 14 || iType == 15 || iType == 18 || iType == 19 || iType == 31 || iType == 38 || iType == 43 || iType == 44 || tplId == 162 || tplId == 235 || tplId == 275 || tplId == 373 || tplId == 374 || tplId == 428);
                                if (canEquip) {
                                    if (canPetEquip) {
                                        atq.a().a(atq.e, (Actor) slot, slot.a(), ATQ_MODE_C, atq.e, atq.f, atq.i);
                                    } else {
                                        atq.a().a(atq.e, (Actor) slot, slot.a(), ATQ_MODE_C, atq.e, atq.i);
                                    }
                                } else if (canPetEquip) {
                                    atq.a().a(atq.f, (Actor) slot, slot.a(), ATQ_MODE_C, atq.f, atq.i);
                                } else if (canUseConsumable) {
                                    if (tplId == 162 || tplId == 275 || iType == 38) {
                                        atq.a useOne = new atq.a(ATQ_BTN_ORANGE, "Sử dụng"){
                                            @Override
                                            public void a(agh chosen) {
                                                if (chosen != null) {
                                                    adz.a().c(chosen.b, 1);
                                                }
                                            }
                                        };
                                        atq.a().a(useOne, (Actor) slot, slot.a(), ATQ_MODE_C, useOne, atq.i);
                                    } else if (item.c.h) {
                                        atq.a().a(atq.c, (Actor) slot, slot.a(), ATQ_MODE_C, atq.c, atq.be, atq.i);
                                    } else {
                                        atq.a().a(atq.c, (Actor) slot, slot.a(), ATQ_MODE_C, atq.c, atq.i);
                                    }
                                } else {
                                    atq.a().a(atq.m, (Actor) slot, slot.a(), ATQ_MODE_C, atq.m, atq.i);
                                }
                                break;
                            }
                            case b: {
                                if (amc.this.j) {
                                    atq.a().a(atq.b, (Actor) slot, slot.a(), ATQ_MODE_C, atq.b);
                                } else {
                                    atq.a().a(atq.a, (Actor) slot, slot.a(), ATQ_MODE_C, atq.a);
                                }
                                break;
                            }
                            case c: {
                                atq.a().a((Actor) slot, slot.a(), ATQ_MODE_C, atq.j);
                                break;
                            }
                            case e: {
                                atq.a().a(atq.t, (Actor) slot, slot.a(), ATQ_MODE_C, atq.t);
                                break;
                            }
                            case f: {
                                atq.a().a(atq.aa, (Actor) slot, slot.a(), ATQ_MODE_C, atq.aa);
                                break;
                            }
                            case g: {
                                if (iType != 6 && iType != 5 && iType != 17) {
                                    atq.a().a((Actor) slot, slot.a(), ATQ_MODE_C, atq.m);
                                } else {
                                    atq.a().a(atq.ad, (Actor) slot, slot.a(), ATQ_MODE_C, atq.ad);
                                }
                                break;
                            }
                            case h: {
                                atq.a().a(atq.af, (Actor) slot, slot.a(), ATQ_MODE_C, atq.af);
                                break;
                            }
                            case i: { // Ghép Đá Cực Quang (#101 -> #102)
                                atq.a().a(atq.ai, (Actor) slot, slot.a(), ATQ_MODE_C, atq.ai);
                                break;
                            }
                            case l: {
                                atq.a().a(atq.aj, (Actor) slot, slot.a(), ATQ_MODE_C, atq.aj);
                                break;
                            }
                            case j: { // Cường hóa Trang bị (+1 -> +7): chọn ngay không bắt gõ số lượng!
                                atq.a pickUpgrade = new atq.a(ATQ_BTN_ORANGE, "Chọn"){
                                    @Override
                                    public void a(agh chosen) {
                                        if (chosen != null) {
                                            adz.a().i(chosen.b, Math.max(1, chosen.e));
                                        }
                                    }
                                };
                                atq.a().a(pickUpgrade, (Actor) slot, slot.a(), ATQ_MODE_C, pickUpgrade);
                                break;
                            }
                            case k: { // Ép Sao Trang bị (cmd=1): 4 món chính + Giáp LT + 7 Linh Hồn Rồng (#103..#109) & 7 Ngọc Rồng (#182..#188)
                                atq.a act;
                                if (isSoulEquipItem(iType, tplId)) {
                                    act = atq.az; // Chọn trang bị
                                } else if (isStarSocketOrbId(tplId)) {
                                    act = new atq.a(ATQ_BTN_ORANGE, "Ép sao"){
                                        @Override
                                        public void a(final agh chosen) {
                                            if (chosen == null || chosen.c == null) return;
                                            ato.a().a("Xác nhận ép " + chosen.c.d + " vào lỗ sao trang bị (cố định vĩnh viễn, không ép đè)?", null, new ato.c(){
                                                @Override
                                                public void a(Object o) {
                                                    adz.a().aw(chosen.b);
                                                }
                                            });
                                        }
                                    };
                                } else {
                                    act = atq.m;
                                }
                                atq.a().a(act, (Actor) slot, slot.a(), ATQ_MODE_C, act);
                                break;
                            }
                            case p: { // Khảm & Tháo 5 loại Đá Ngũ Sắc (cmd=11): chỉ 4 món chính (có xác nhận!)
                                atq.a act;
                                if (isMain4EquipType(iType)) {
                                    act = atq.ar; // Chọn trang bị
                                } else if (isValidSocketStoneId(tplId)) {
                                    act = new atq.a(ATQ_BTN_ORANGE, "Khảm đá"){
                                        @Override
                                        public void a(final agh chosen) {
                                            if (chosen == null || chosen.c == null) return;
                                            ato.a().a("Xác nhận khảm " + chosen.c.d + " vào trang bị?", null, new ato.c(){
                                                @Override
                                                public void a(Object o) {
                                                    atq.as.a(chosen);
                                                }
                                            });
                                        }
                                    };
                                } else {
                                    act = atq.m;
                                }
                                atq.a().a(act, (Actor) slot, slot.a(), ATQ_MODE_C, act);
                                break;
                            }
                            case m: { // Ghép Đá Khảm (3 -> 1, cmd=43)
                                atq.a().a(atq.bf, (Actor) slot, slot.a(), ATQ_MODE_C, atq.bf);
                                break;
                            }
                            case n: {
                                atq.a().a(atq.ag, (Actor) slot, slot.a(), ATQ_MODE_C, atq.ag);
                                break;
                            }
                            case o: {
                                if (tplId == 457) {
                                    atq.a().a((Actor) slot, slot.a(), ATQ_MODE_C, new atq.a[0]);
                                } else {
                                    atq.a().a(atq.ah, (Actor) slot, slot.a(), ATQ_MODE_C, atq.ah);
                                }
                                break;
                            }
                            case q: {
                                atq.a().a(atq.r, (Actor) slot, slot.a(), ATQ_MODE_C, atq.r);
                                break;
                            }
                            case r: {
                                atq.a().a(atq.p, (Actor) slot, slot.a(), ATQ_MODE_C, atq.p);
                                break;
                            }
                            case v: {
                                atq.a().a(atq.n, (Actor) slot, slot.a(), ATQ_MODE_C, atq.n);
                                break;
                            }
                            case s: {
                                atq.a act = (iType >= 1 && iType <= 5) ? atq.ba : (iType == 12 ? atq.av : atq.m);
                                atq.a().a(act, (Actor) slot, slot.a(), ATQ_MODE_C, act);
                                break;
                            }
                            case t: { // Linh Hồn Hóa (1 -> 5 sao, cmd=103): chọn 1 trong 5 trang bị chuẩn
                                atq.a().a(atq.bk, (Actor) slot, slot.a(), ATQ_MODE_C, atq.bk);
                                break;
                            }
                            case u: {
                                atq.a().a(atq.bo, (Actor) slot, slot.a(), ATQ_MODE_C, atq.bo);
                                break;
                            }
                            case w: {
                                atq.a().a(atq.bm, (Actor) slot, slot.a(), ATQ_MODE_C, atq.bm);
                                break;
                            }
                        }
                    }
                });
                return slot;
            }

            @Override
            protected all newObject() {
                return this.a();
            }
        };
        this.d();
        this.c();
    }

    private void c() {
        switch (this.b) {
            case e:
            case h: {
                this.i = new a(){
                    @Override
                    public boolean a(agh it) {
                        return it != null && !it.b();
                    }
                };
                break;
            }
            case n: {
                this.i = new a(){
                    @Override
                    public boolean a(agh it) {
                        return it != null && !it.b() && it.c != null && (it.c.b == 34 || it.c.b == 6);
                    }
                };
                break;
            }
            case o: {
                this.i = new a(){
                    @Override
                    public boolean a(agh it) {
                        return it != null && !it.b() && it.c != null && (it.c.a == 458 || it.c.a == 457 || it.c.b == 6);
                    }
                };
                break;
            }
            case m: { // Ghép Đá Khảm (3 -> 1): chỉ hiển thị Đá khảm 5 màu chuẩn Cấp 1..6!
                this.i = new a(){
                    @Override
                    public boolean a(agh it) {
                        return it != null && !it.b() && it.c != null && isMergeableStoneId(it.c.a);
                    }
                };
                break;
            }
            case i: { // Ghép Đá Cực Quang (10 -> 1): chỉ hiển thị #101 Mảnh đá cực quang xanh!
                this.i = new a(){
                    @Override
                    public boolean a(agh it) {
                        return it != null && !it.b() && it.c != null && it.c.a == 101;
                    }
                };
                break;
            }
            case l: {
                this.i = new a(){
                    @Override
                    public boolean a(agh it) {
                        return it != null && !it.b() && it.c != null && it.c.b == 12;
                    }
                };
                break;
            }
            case k: { // Ép sao trang bị: 4 món chính + Giáp luyện tập + 7 Linh Hồn Rồng (#103..#109) & 7 Ngọc Rồng (#182..#188)!
                this.i = new a(){
                    @Override
                    public boolean a(agh it) {
                        if (it == null || it.b() || it.c == null) return false;
                        return isSoulEquipItem(it.c.b, it.c.a) || isStarSocketOrbId(it.c.a);
                    }
                };
                break;
            }
            case p: { // Khảm & Tháo 5 loại Đá Ngũ Sắc: chỉ 4 món chính + 5 loại đá chuẩn + #448 Bùa gỡ đá khảm!
                this.i = new a(){
                    @Override
                    public boolean a(agh it) {
                        if (it == null || it.b() || it.c == null) return false;
                        return isMain4EquipType(it.c.b) || isValidSocketStoneId(it.c.a) || it.c.a == 448;
                    }
                };
                break;
            }
            case j: { // Cường hóa (+1 -> +7): chỉ 4 món chính + #102 Đá cực quang xanh + #239 Đá bảo vệ!
                this.i = new a(){
                    @Override
                    public boolean a(agh it) {
                        if (it == null || it.b() || it.c == null) return false;
                        return isMain4EquipType(it.c.b) || it.c.a == 102 || it.c.a == 239;
                    }
                };
                break;
            }
            case q: {
                this.i = new a(){
                    @Override
                    public boolean a(agh it) {
                        return it != null && !it.b() && it.c != null && (it.c.b < 5 || it.c.a == 278);
                    }
                };
                break;
            }
            case r: {
                this.i = new a(){
                    @Override
                    public boolean a(agh it) {
                        return it != null && !it.b() && it.c != null && (it.c.a == 296 || it.c.a == 297);
                    }
                };
                break;
            }
            case v: {
                this.i = new a(){
                    @Override
                    public boolean a(agh it) {
                        return it != null && !it.b() && it.c != null && (it.c.a == 384 || it.c.a == 297);
                    }
                };
                break;
            }
            case s: {
                this.i = new a(){
                    @Override
                    public boolean a(agh it) {
                        if (it == null || it.b() || it.c == null) return false;
                        if (it.c.b >= 1 && it.c.b <= 4) return true;
                        return it.c.b == 12 && it.c.a >= 282 && it.c.a <= 288;
                    }
                };
                break;
            }
            case t: { // Linh Hồn Hóa (1 -> 5 sao): 4 món chính + Giáp luyện tập!
                this.i = new a(){
                    @Override
                    public boolean a(agh it) {
                        return it != null && !it.b() && it.c != null && isSoulEquipItem(it.c.b, it.c.a);
                    }
                };
                break;
            }
            case w: {
                this.i = new a(){
                    @Override
                    public boolean a(agh it) {
                        if (it == null || it.b() || it.c == null) return false;
                        return isForgeableEquipType(it.c.b) || it.c.a == 448;
                    }
                };
                break;
            }
            case u: {
                this.i = new a(){
                    @Override
                    public boolean a(agh it) {
                        return it != null && !it.b() && it.c != null && (it.c.a == 102 || it.c.b == 44);
                    }
                };
                break;
            }
            default:
                break;
        }
    }

    private void d() {
        this.d = new Table();
        this.d.top().left();
        this.e = avb.c(this.d, false);
        this.add(this.e).expand().fill().pad(7.0f).row();
        this.g = new aui(this.h, "Số lượng: 0/40", aeh.g, 24.0f, Color.WHITE);
        this.g.center().left();
        alg sortBtn = new alg(this.h, aeh.g, 24, "Sắp xếp");
        sortBtn.addListener(new ClickListener(){
            @Override
            public void clicked(InputEvent inputEvent, float f2, float f3) {
                if (amc.this.j) {
                    adz.a().p();
                } else {
                    adz.a().o();
                }
            }
        });
        Table bottom = new Table();
        bottom.center();
        this.add(bottom).height(90.0f).expandX().fill();
        bottom.add(this.g).width(300.0f).height(30.0f).fill().padLeft(15.0f).left();
        bottom.add(sortBtn).expandX().width(126.0f).height(49.0f).fill().padRight(29.0f).right();
    }

    @Override
    public void a(float f2) {
        if (abh.aa() == null || abh.aa().t == null) {
            return;
        }
        Array<agh> source = this.j ? afz.c : afz.b;
        Array<agh> filtered = new Array<agh>();
        if (this.i == null) {
            filtered.addAll(source);
        } else {
            for (agh item : source) {
                if (item == null || item.b()) {
                    filtered.add(agh.a);
                } else if (this.i.a(item)) {
                    filtered.add(item);
                } else {
                    filtered.add(agh.a);
                }
            }
            filtered.sort(new Comparator<agh>(){
                @Override
                public int compare(agh o1, agh o2) {
                    boolean e1 = (o1 == null || o1.b());
                    boolean e2 = (o2 == null || o2.b());
                    if (e1 && !e2) return 1;
                    if (!e1 && e2) return -1;
                    return 0;
                }
            });
        }

        if (filtered.size > this.c.size) {
            int diff = filtered.size - this.c.size;
            for (int idx = 0; idx < diff; ++idx) {
                all slot = this.f.obtain();
                slot.e(true);
                this.c.add(slot);
                Cell<all> cell = this.d.add(slot).size(115.0f).pad(7.0f);
                if (this.c.size % 5 == 0) {
                    cell.row();
                }
            }
        } else if (filtered.size < this.c.size) {
            this.d.clear();
            for (all slot : this.c) {
                this.f.free(slot);
            }
            this.c.clear();
            for (int idx = 0; idx < filtered.size; ++idx) {
                all slot = this.f.obtain();
                slot.e(true);
                this.c.add(slot);
                Cell<all> cell = this.d.add(slot).size(115.0f).pad(7.0f);
                if (this.c.size % 5 == 0) {
                    cell.row();
                }
            }
        }

        int count = 0;
        for (int idx = 0; idx < filtered.size; ++idx) {
            agh item = filtered.get(idx);
            this.c.get(idx).a(item);
            if (item != null && !item.b()) {
                ++count;
            }
        }
        this.g.a("Số lượng: " + count + "/" + this.c.size);
    }

    public Array<all> a() {
        return this.c;
    }

    public amc a(boolean bl2) {
        this.j = bl2;
        return this;
    }

    @Override
    public void draw(Batch batch, float f2) {
        this.a("mainimg/46", 10);
        super.draw(batch, f2);
    }

    public static enum b {
        a,
        b,
        c,
        d,
        e,
        f,
        g,
        h,
        i,
        j,
        k,
        l,
        m,
        n,
        o,
        p,
        q,
        r,
        s,
        t,
        u,
        v,
        w;
    }

    public static interface a {
        boolean a(agh var1);
    }
}
