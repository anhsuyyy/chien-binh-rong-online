package tlr.server;

import com.badlogic.gdx.utils.JsonValue;

import java.io.DataOutputStream;
import java.io.IOException;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Hệ thống Cửa Hàng Bùa chuẩn NRO (#506..#515, <= 400 dòng):
 *  - 3 tab thời lượng (1 giờ / 8 giờ / 1 tháng), kích hoạt tức thì & trôi theo thời gian thực kể cả khi offline.
 *  - Thưởng Bùa 1h miễn phí ngẫu nhiên (#506..#512) 1 lần/ngày theo giờ Việt Nam (Asia/Ho_Chi_Minh).
 */
public final class CharmShopManager {
    public static final int CHARM_SHOP_ID_BASE = 700_000;
    public static final int CHARM_SHOP_ID_MAX  = 799_999;

    public static final int CHARM_WISDOM_X2  = 506;
    public static final int CHARM_POWER      = 507;
    public static final int CHARM_TOUGH_SKIN = 508;
    public static final int CHARM_MAJESTIC   = 509;
    public static final int CHARM_IMMORTAL   = 510;
    public static final int CHARM_STAMINA    = 511;
    public static final int CHARM_MAGNET     = 512;
    public static final int CHARM_DISCIPLE   = 513;
    public static final int CHARM_WISDOM_X3  = 514;
    public static final int CHARM_WISDOM_X4  = 515;

    public static final int[] ALL_CHARM_IDS = {
        CHARM_WISDOM_X2, CHARM_POWER, CHARM_TOUGH_SKIN, CHARM_MAJESTIC, CHARM_IMMORTAL,
        CHARM_STAMINA, CHARM_MAGNET, CHARM_DISCIPLE, CHARM_WISDOM_X3, CHARM_WISDOM_X4
    };

    public static final long DUR_1H_MS    = 3_600_000L;
    public static final long DUR_8H_MS    = 28_800_000L;
    public static final long DUR_30D_MS   = 2_592_000_000L;
    public static final long MAX_STACK_MS = 365L * 86_400_000L;
    public static final ZoneId VN_ZONE    = ZoneId.of("Asia/Ho_Chi_Minh");

    private static final long[] TAB_DURATIONS_MS = { DUR_1H_MS, DUR_8H_MS, DUR_30D_MS };
    private static final String[] TAB_LABELS     = { "1 giờ", "8 giờ", "1 tháng" };
    private static final int FREE_CHARM_COUNT    = 7; // CHARMS[0..6] = #506..#512
    private static final AtomicInteger SHOP_SEQ  = new AtomicInteger(0);

    private static final class CharmDef {
        final int templateId;
        final String name;
        final int[] prices;

        CharmDef(int templateId, String name, int p1h, int p8h, int p1m) {
            this.templateId = templateId;
            this.name = name;
            this.prices = new int[]{ p1h, p8h, p1m };
        }
    }

    private static final CharmDef[] CHARMS = {
        new CharmDef(CHARM_WISDOM_X2,  "Bùa Trí Tuệ",    5,  20,  500),
        new CharmDef(CHARM_POWER,      "Bùa Mạnh Mẽ",    5,  20,  500),
        new CharmDef(CHARM_TOUGH_SKIN, "Bùa Da Trâu",    3,  10,  250),
        new CharmDef(CHARM_MAJESTIC,   "Bùa Oai Hùng",   7,  28,  700),
        new CharmDef(CHARM_IMMORTAL,   "Bùa Bất Tử",     7,  28,  700),
        new CharmDef(CHARM_STAMINA,    "Bùa Dẻo Dai",    1,   4,  100),
        new CharmDef(CHARM_MAGNET,     "Bùa Thu Hút",    2,  10,  250),
        new CharmDef(CHARM_DISCIPLE,   "Bùa Đệ Tử",     10,  60, 1500),
        new CharmDef(CHARM_WISDOM_X3,  "Bùa Trí Tuệ x3",15,  60, 1500),
        new CharmDef(CHARM_WISDOM_X4,  "Bùa Trí Tuệ x4",45, 180, 4500)
    };

    private CharmShopManager() {}

    public static boolean isCharmItemId(int templateId) {
        return templateId >= CHARM_WISDOM_X2 && templateId <= CHARM_WISDOM_X4;
    }

    public static boolean isCharmShopId(int shopId) {
        return shopId >= CHARM_SHOP_ID_BASE && shopId <= CHARM_SHOP_ID_MAX;
    }

    public static boolean isBabaCharmMap(int mapId) {
        return mapId == 28 || mapId == 79 || mapId == 8 || mapId == 3 || mapId == 13;
    }

    public static boolean hasCharm(PlayerAccount p, int charmId, long now) {
        return getCharmExpireMs(p, charmId, now) > 0L;
    }

    public static long getCharmExpireMs(PlayerAccount p, int charmId, long now) {
        if (!FeatureFlags.ENABLE_CHARM_SHOP || p == null || !isCharmItemId(charmId)) return 0L;
        Long exp = p.charmExpireMs.get(charmId);
        return (exp != null && exp > now) ? exp : 0L;
    }

    public static double getWisdomExpBonus(PlayerAccount p, long now) {
        if (!FeatureFlags.ENABLE_CHARM_SHOP || p == null) return 0.0;
        int sum = (hasCharm(p, CHARM_WISDOM_X2, now) ? 2 : 0)
                + (hasCharm(p, CHARM_WISDOM_X3, now) ? 3 : 0)
                + (hasCharm(p, CHARM_WISDOM_X4, now) ? 4 : 0);
        return sum > 0 ? (sum - 1.0) : 0.0;
    }

    public static boolean isFieldMobForWisdom(GameWorld.LiveMob m) {
        return m != null && !m.isWorldBoss && m.worldBossId <= 0 && m.worldBossId > -100_000
            && m.bossDisplayName == null && m.templateId != 20 && m.templateId != 95;
    }

    public static boolean hasClaimedDailyFreeCharm(PlayerAccount p) {
        if (p == null) return false;
        String today = LocalDate.now(VN_ZONE).toString();
        synchronized (p) {
            return today.equals(p.lastFreeCharmDate);
        }
    }

    public static void openCharmShop(PlayerAccount p) {
        if (!FeatureFlags.ENABLE_CHARM_SHOP || p == null || p.conn == null || !p.conn.isConnected()) return;
        long now = System.currentTimeMillis();
        int shopId = CHARM_SHOP_ID_BASE + Math.floorMod(SHOP_SEQ.getAndIncrement(), 100_000);
        PacketWriter.send(p.conn, 61, out -> {
            out.writeInt(shopId);
            out.writeBoolean(true);
            out.writeByte(3);
            writeCharmTab(out, "Bùa 1 giờ", 0, now, p);
            writeCharmTab(out, "Bùa 8 giờ", 1, now, p);
            writeCharmTab(out, "Bùa 1 tháng", 2, now, p);
        });
    }

    private static void writeCharmTab(DataOutputStream out, String title, int tabIdx, long now, PlayerAccount p)
            throws IOException {
        out.writeUTF(title);
        out.writeByte(CHARMS.length);
        for (CharmDef def : CHARMS) {
            int price = def.prices[tabIdx];
            out.writeInt(price);
            out.writeInt(price);
            out.writeBoolean(false);
            out.writeInt(174);
            PlayerAccount.ItemInst inst = new PlayerAccount.ItemInst(def.templateId, 1);
            long exp = getCharmExpireMs(p, def.templateId, now);
            inst.expireMs = (exp > 0L) ? exp : -1L;
            PacketWriter.writeItem(out, inst);
        }
    }

    public static void handleCharmShopBuy(PlayerAccount p, int tabIdx, int itemTplId, int qty) {
        if (p == null) return;
        if (!FeatureFlags.ENABLE_CHARM_SHOP) {
            PacketWriter.sendToast(p.conn, "Cửa hàng bùa hiện đang tạm đóng!");
            return;
        }
        if (PlayerTradeManager.rejectIfTrading(p)) return;
        if (!isBabaCharmMap(p.mapId)) {
            PacketWriter.sendToast(p.conn, "Hãy đến gặp Bà Hạt Mít để mua bùa!");
            return;
        }
        if (qty != 1) {
            PacketWriter.sendToast(p.conn, "Chỉ có thể mua từng lá bùa một!");
            return;
        }
        if (tabIdx < 0 || tabIdx >= TAB_DURATIONS_MS.length) {
            PacketWriter.sendToast(p.conn, "Gói thời gian bùa không hợp lệ!");
            return;
        }
        CharmDef def = findCharmDef(itemTplId);
        if (def == null) {
            PacketWriter.sendToast(p.conn, "Loại bùa không hợp lệ!");
            return;
        }

        int price = def.prices[tabIdx];
        long durationMs = TAB_DURATIONS_MS[tabIdx];
        String rejectMsg = null;
        long remainMs = 0L;

        synchronized (p) {
            long now = System.currentTimeMillis();
            long cur = getCharmExpireMs(p, itemTplId, now);
            long maxExpire = now + MAX_STACK_MS;
            if (cur >= maxExpire - 5_000L) {
                rejectMsg = def.name + " đã đạt giới hạn cộng dồn tối đa 365 ngày!";
            } else if (p.gem < price) {
                rejectMsg = "Không đủ Ngọc (cần " + price + " Ngọc)!";
            } else {
                long next = Math.min(maxExpire, Math.max(now, cur) + durationMs);
                p.gem -= price;
                p.charmExpireMs.put(itemTplId, next);
                remainMs = Math.max(0L, next - now);
            }
        }

        if (rejectMsg != null) {
            PacketWriter.sendToast(p.conn, rejectMsg);
            return;
        }
        if (itemTplId == CHARM_STAMINA) restoreMinStaminaIfNeeded(p);
        QuestManager.incrementDaily(p, 3, 1);
        p.save();
        PacketWriter.sendCurrencies(p.conn, p);
        PacketWriter.sendToast(p.conn, "Đã kích hoạt " + def.name + " (+" + TAB_LABELS[tabIdx]
            + ")! Tổng còn lại: " + formatRemainDuration(remainMs));
        openCharmShop(p);
    }

    public static int handleClaimDailyFreeCharm(PlayerAccount p) {
        if (p == null) return -1;
        if (!FeatureFlags.ENABLE_CHARM_SHOP) {
            PacketWriter.sendToast(p.conn, "Cửa hàng bùa hiện đang tạm đóng!");
            return -1;
        }
        if (PlayerTradeManager.rejectIfTrading(p)) return -1;
        if (!isBabaCharmMap(p.mapId)) {
            PacketWriter.sendToast(p.conn, "Hãy đến gặp Bà Hạt Mít để nhận Bùa 1 giờ miễn phí!");
            return -1;
        }

        CharmDef granted = null;
        long remainMs = 0L;
        boolean alreadyClaimed = false;
        synchronized (p) {
            String today = LocalDate.now(VN_ZONE).toString();
            if (today.equals(p.lastFreeCharmDate)) {
                alreadyClaimed = true;
            } else {
                granted = CHARMS[ThreadLocalRandom.current().nextInt(FREE_CHARM_COUNT)];
                long now = System.currentTimeMillis();
                long cur = getCharmExpireMs(p, granted.templateId, now);
                long next = Math.min(now + MAX_STACK_MS, Math.max(now, cur) + DUR_1H_MS);
                p.charmExpireMs.put(granted.templateId, next);
                p.lastFreeCharmDate = today;
                remainMs = Math.max(0L, next - now);
            }
        }

        if (alreadyClaimed) {
            PacketWriter.sendToast(p.conn, "Hôm nay bạn đã nhận Bùa 1 giờ miễn phí rồi!");
            return -1;
        }
        if (granted.templateId == CHARM_STAMINA) restoreMinStaminaIfNeeded(p);
        p.save();
        PacketWriter.sendToast(p.conn, "Chúc mừng! Bạn nhận được 1 giờ " + granted.name
            + " miễn phí! Tổng còn lại: " + formatRemainDuration(remainMs));
        return granted.templateId;
    }

    private static void restoreMinStaminaIfNeeded(PlayerAccount p) {
        if (p == null) return;
        int staminaSnap = 0;
        int maxStaminaSnap = 0;
        boolean restored = false;
        synchronized (p) {
            if (p.stamina <= 0) {
                p.stamina = 1;
                staminaSnap = p.stamina;
                maxStaminaSnap = p.maxStamina;
                restored = true;
            }
        }
        if (restored) {
            final int st = staminaSnap;
            final int maxSt = maxStaminaSnap;
            PacketWriter.send(p.conn, 52, out -> {
                out.writeByte(11);
                out.writeInt(st);
                out.writeInt(maxSt);
            });
        }
    }

    public static void appendJsonFields(StringBuilder sb, PlayerAccount p, long now) {
        sb.append("  \"charms\": {");
        if (p != null) {
            List<Integer> ids = new ArrayList<>(p.charmExpireMs.keySet());
            Collections.sort(ids);
            boolean first = true;
            for (int id : ids) {
                if (!isCharmItemId(id)) continue;
                Long exp = p.charmExpireMs.get(id);
                if (exp == null || exp <= now) continue;
                if (!first) sb.append(", ");
                first = false;
                sb.append('"').append(id).append("\": ").append(exp);
            }
        }
        sb.append("},\n");
        String dateStr = (p != null && p.lastFreeCharmDate != null) ? p.lastFreeCharmDate : "";
        sb.append("  \"lastFreeCharmDate\": ").append(PlayerAccount.q(dateStr)).append(",\n");
    }

    public static void loadJsonFields(PlayerAccount p, JsonValue r, long now) {
        if (p == null || r == null) return;
        p.charmExpireMs.clear();
        JsonValue node = r.get("charms");
        if (node != null) {
            for (JsonValue v = node.child; v != null; v = v.next) {
                try {
                    int id = Integer.parseInt(v.name);
                    long exp = v.asLong();
                    if (isCharmItemId(id) && exp > now) {
                        p.charmExpireMs.put(id, exp);
                    }
                } catch (Exception ignored) {}
            }
        }
        p.lastFreeCharmDate = r.getString("lastFreeCharmDate", "");
    }

    public static String formatRemainDuration(long remainMs) {
        if (remainMs <= 0L) return "0 phút";
        long totalMins = Math.max(1L, (remainMs + 59_999L) / 60_000L);
        long days = totalMins / 1440L;
        long hrs = (totalMins % 1440L) / 60L;
        long mins = totalMins % 60L;
        if (days > 0L) return days + " ngày " + hrs + " giờ";
        if (hrs > 0L) return hrs + " giờ " + mins + " phút";
        return mins + " phút";
    }

    private static CharmDef findCharmDef(int templateId) {
        int idx = templateId - CHARM_WISDOM_X2;
        if (idx < 0 || idx >= CHARMS.length) return null;
        return CHARMS[idx];
    }
}
