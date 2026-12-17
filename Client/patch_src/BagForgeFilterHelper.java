import com.badlogic.gdx.scenes.scene2d.Actor;

/**
 * Helper lọc vật phẩm & xử lý click ở các tab Đập đồ / Rương / Giao dịch cho BagTable (amc).
 */
public final class BagForgeFilterHelper {
    private BagForgeFilterHelper() {}

    public static void handleModeClick(amc.b mode, all slot, agh item, int tplId, int iType, boolean isBox) {
        switch (mode) {
            case b: {
                if (isBox) atq.a().a(atq.b, (Actor) slot, item, amc.ATQ_MODE_C, atq.b);
                else atq.a().a(atq.a, (Actor) slot, item, amc.ATQ_MODE_C, atq.a);
                break;
            }
            case c: atq.a().a((Actor) slot, item, amc.ATQ_MODE_C, atq.j); break;
            case e: atq.a().a(atq.t, (Actor) slot, item, amc.ATQ_MODE_C, atq.t); break;
            case f: atq.a().a(atq.aa, (Actor) slot, item, amc.ATQ_MODE_C, atq.aa); break;
            case g: {
                if (iType != 6 && iType != 5 && iType != 17) atq.a().a((Actor) slot, item, amc.ATQ_MODE_C, atq.m);
                else atq.a().a(atq.ad, (Actor) slot, item, amc.ATQ_MODE_C, atq.ad);
                break;
            }
            case h: atq.a().a(atq.af, (Actor) slot, item, amc.ATQ_MODE_C, atq.af); break;
            case i: atq.a().a(atq.ai, (Actor) slot, item, amc.ATQ_MODE_C, atq.ai); break;
            case l: atq.a().a(atq.aj, (Actor) slot, item, amc.ATQ_MODE_C, atq.aj); break;
            case j: {
                atq.a pickUpgrade = new atq.a(amc.ATQ_BTN_ORANGE, "Chọn") {
                    @Override
                    public void a(agh chosen) {
                        if (chosen != null) adz.a().i(chosen.b, Math.max(1, chosen.e));
                    }
                };
                atq.a().a(pickUpgrade, (Actor) slot, item, amc.ATQ_MODE_C, pickUpgrade);
                break;
            }
            case k: {
                atq.a act;
                if (amc.isSoulEquipItem(iType, tplId)) {
                    act = atq.az;
                } else if (amc.isStarSocketOrbId(tplId)) {
                    act = new atq.a(amc.ATQ_BTN_ORANGE, "Ép sao") {
                        @Override
                        public void a(final agh chosen) {
                            if (chosen == null || chosen.c == null) return;
                            ato.a().a("Xác nhận ép " + chosen.c.d + " vào lỗ sao trang bị (cố định vĩnh viễn, không ép đè)?", null, new ato.c() {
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
                atq.a().a(act, (Actor) slot, item, amc.ATQ_MODE_C, act);
                break;
            }
            case p: {
                atq.a act;
                if (amc.isMain4EquipType(iType)) {
                    act = atq.ar;
                } else if (amc.isValidSocketStoneId(tplId)) {
                    act = new atq.a(amc.ATQ_BTN_ORANGE, "Khảm đá") {
                        @Override
                        public void a(final agh chosen) {
                            if (chosen == null || chosen.c == null) return;
                            ato.a().a("Xác nhận khảm " + chosen.c.d + " vào trang bị?", null, new ato.c() {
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
                atq.a().a(act, (Actor) slot, item, amc.ATQ_MODE_C, act);
                break;
            }
            case m: atq.a().a(atq.bf, (Actor) slot, item, amc.ATQ_MODE_C, atq.bf); break;
            case n: {
                if (tplId == 457) atq.a().a((Actor) slot, item, amc.ATQ_MODE_C, new atq.a[0]);
                else atq.a().a(atq.ag, (Actor) slot, item, amc.ATQ_MODE_C, atq.ag);
                break;
            }
            case o: {
                if (tplId == 457) atq.a().a((Actor) slot, item, amc.ATQ_MODE_C, new atq.a[0]);
                else atq.a().a(atq.ah, (Actor) slot, item, amc.ATQ_MODE_C, atq.ah);
                break;
            }
            case q: atq.a().a(atq.r, (Actor) slot, item, amc.ATQ_MODE_C, atq.r); break;
            case r: atq.a().a(atq.p, (Actor) slot, item, amc.ATQ_MODE_C, atq.p); break;
            case v: atq.a().a(atq.n, (Actor) slot, item, amc.ATQ_MODE_C, atq.n); break;
            case s: {
                atq.a act = (iType >= 1 && iType <= 5) ? atq.ba : (iType == 12 ? atq.av : atq.m);
                atq.a().a(act, (Actor) slot, item, amc.ATQ_MODE_C, act);
                break;
            }
            case t: atq.a().a(atq.bk, (Actor) slot, item, amc.ATQ_MODE_C, atq.bk); break;
            case u: atq.a().a(atq.bo, (Actor) slot, item, amc.ATQ_MODE_C, atq.bo); break;
            case w: atq.a().a(atq.bm, (Actor) slot, item, amc.ATQ_MODE_C, atq.bm); break;
            default: break;
        }
    }

    public static amc.a buildFilter(amc.b mode) {
        switch (mode) {
            case e:
            case h:
                return new amc.a() {
                    @Override public boolean a(agh it) { return it != null && !it.b(); }
                };
            case n:
                return new amc.a() {
                    @Override public boolean a(agh it) { return it != null && !it.b() && it.c != null && (it.c.a == 176 || it.c.a == 457 || it.c.b == 6); }
                };
            case o:
                return new amc.a() {
                    @Override public boolean a(agh it) { return it != null && !it.b() && it.c != null && (it.c.a == 458 || it.c.a == 457 || it.c.b == 6); }
                };
            case m:
                return new amc.a() {
                    @Override public boolean a(agh it) { return it != null && !it.b() && it.c != null && amc.isMergeableStoneId(it.c.a); }
                };
            case i:
                return new amc.a() {
                    @Override public boolean a(agh it) { return it != null && !it.b() && it.c != null && it.c.a == 101; }
                };
            case l:
                return new amc.a() {
                    @Override public boolean a(agh it) { return it != null && !it.b() && it.c != null && it.c.b == 12; }
                };
            case k:
                return new amc.a() {
                    @Override public boolean a(agh it) { return it != null && !it.b() && it.c != null && (amc.isSoulEquipItem(it.c.b, it.c.a) || amc.isStarSocketOrbId(it.c.a)); }
                };
            case p:
                return new amc.a() {
                    @Override public boolean a(agh it) { return it != null && !it.b() && it.c != null && (amc.isMain4EquipType(it.c.b) || amc.isValidSocketStoneId(it.c.a) || it.c.a == 448); }
                };
            case j:
                return new amc.a() {
                    @Override public boolean a(agh it) { return it != null && !it.b() && it.c != null && (amc.isMain4EquipType(it.c.b) || it.c.a == 102 || it.c.a == 239); }
                };
            case q:
                return new amc.a() {
                    @Override public boolean a(agh it) { return it != null && !it.b() && it.c != null && (it.c.b < 5 || it.c.a == 278); }
                };
            case r:
                return new amc.a() {
                    @Override public boolean a(agh it) { return it != null && !it.b() && it.c != null && (it.c.a == 296 || it.c.a == 297 || (it.c.a >= 289 && it.c.a <= 295)); }
                };
            case v:
                return new amc.a() {
                    @Override public boolean a(agh it) { return it != null && !it.b() && it.c != null && (it.c.a == 384 || it.c.a == 297 || (it.c.a >= 389 && it.c.a <= 394)); }
                };
            case s:
                return new amc.a() {
                    @Override
                    public boolean a(agh it) {
                        if (it == null || it.b() || it.c == null) return false;
                        if (it.c.b >= 1 && it.c.b <= 4) return true;
                        return it.c.b == 12 && it.c.a >= 282 && it.c.a <= 288;
                    }
                };
            case t:
                return new amc.a() {
                    @Override public boolean a(agh it) { return it != null && !it.b() && it.c != null && amc.isSoulEquipItem(it.c.b, it.c.a); }
                };
            case w:
                return new amc.a() {
                    @Override public boolean a(agh it) { return it != null && !it.b() && it.c != null && (amc.isForgeableEquipType(it.c.b) || it.c.a == 448); }
                };
            case u:
                return new amc.a() {
                    @Override public boolean a(agh it) { return it != null && !it.b() && it.c != null && (it.c.a == 102 || it.c.b == 44); }
                };
            default:
                return null;
        }
    }
}
