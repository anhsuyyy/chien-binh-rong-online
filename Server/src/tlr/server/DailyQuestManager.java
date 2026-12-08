package tlr.server;

import com.esotericsoftware.kryonet.Connection;

import java.time.LocalDate;
import java.util.Arrays;

/**
 * Quản lý 5 Nhiệm Vụ Hàng Ngày (cmd=48), tự reset theo ngày & thích ứng NV #5 theo ENABLE_WORLD_BOSSES.
 */
public final class DailyQuestManager {
    private DailyQuestManager() {}

    public static final class DailyDef {
        public final byte id;
        public final String title;
        public final String hint;
        public final int targetCount;
        public final int activityReward;
        public final long goldReward;
        public final long expReward;
        public final int rewardItemId;
        public final int rewardItemQty;

        public DailyDef(int id, String title, String hint, int targetCount, int activityReward,
                        long goldReward, long expReward, int rewardItemId, int rewardItemQty) {
            this.id = (byte) id;
            this.title = title;
            this.hint = hint;
            this.targetCount = targetCount;
            this.activityReward = activityReward;
            this.goldReward = goldReward;
            this.expReward = expReward;
            this.rewardItemId = rewardItemId;
            this.rewardItemQty = rewardItemQty;
        }
    }

    private static final DailyDef[] BASE_DAILIES = new DailyDef[]{
        new DailyDef(1, "Luyện Tập Chăm Chỉ",
            "Tiêu diệt 100 quái vật trên các bản đồ luyện cấp để rèn luyện thể lực",
            100, 20, 150_000L, 12_000L, 195, 5),
        new DailyDef(2, "Khắc Tinh Tinh Anh",
            "Hạ gục 3 quái Tinh Anh hoặc Thủ Lĩnh xuất hiện trên các bản đồ",
            3, 20, 250_000L, 20_000L, 145, 2),
        new DailyDef(3, "Nguồn Năng Lượng Xanh",
            "Thu hoạch hoặc sử dụng Đậu thần Senzu 3 lần",
            3, 15, 100_000L, 8_000L, 258, 3),
        new DailyDef(4, "Tiếp Tế Chiến Trường",
            "Nhặt vật phẩm rơi dưới đất hoặc giao dịch tại Cửa hàng 15 lần",
            15, 20, 200_000L, 15_000L, 102, 2)
    };

    private static final DailyDef DAILY_5_BOSS = new DailyDef(
        5, "Thợ Săn Huyền Thoại",
        "Tham gia tiêu diệt 1 Boss Thế Giới bất kỳ",
        1, 25, 500_000L, 45_000L, 203, 1
    );

    private static final DailyDef DAILY_5_LEADER_OR_FORGE = new DailyDef(
        5, "Chinh Phục Thủ Lĩnh",
        "Hạ gục 2 quái Thủ Lĩnh trên các bản đồ hoặc thực hiện 2 lần đập đồ tại Bà Hạt Mít",
        2, 25, 500_000L, 45_000L, 203, 1
    );

    public static DailyDef[] getDailyDefs() {
        DailyDef d5 = FeatureFlags.ENABLE_WORLD_BOSSES ? DAILY_5_BOSS : DAILY_5_LEADER_OR_FORGE;
        return new DailyDef[]{
            BASE_DAILIES[0], BASE_DAILIES[1], BASE_DAILIES[2], BASE_DAILIES[3], d5
        };
    }

    public static void ensureDailyReset(PlayerAccount p) {
        if (p == null) return;
        long today = LocalDate.now().toEpochDay();
        if (p.dailyQuestEpochDay != today) {
            p.dailyQuestEpochDay = today;
            Arrays.fill(p.dailyProgress, 0);
            Arrays.fill(p.dailyClaimed, false);
        }
    }

    public static void onMobKilled(PlayerAccount killer, GameWorld.LiveMob m) {
        if (killer == null || m == null || m.templateId == 20 || m.templateId == 95) return;
        incrementDaily(killer, 0, 1);
        if (m.variantId == 1 || m.variantId == 2) {
            incrementDaily(killer, 1, 1);
        }
        if (m.isWorldBoss || (!FeatureFlags.ENABLE_WORLD_BOSSES && m.variantId == 2)) {
            incrementDaily(killer, 4, 1);
        }
    }

    public static void sendDailyQuests(Connection conn, PlayerAccount p) {
        if (p == null) return;
        ensureDailyReset(p);
        DailyDef[] defs = getDailyDefs();
        PacketWriter.send(conn, 48, out -> {
            out.writeByte(0);
            out.writeByte(defs.length);
            for (int i = 0; i < defs.length; i++) {
                DailyDef d = defs[i];
                int prog = Math.min(d.targetCount, p.dailyProgress[i]);
                out.writeByte(d.id);
                out.writeUTF(d.title);
                out.writeUTF(d.hint);
                out.writeInt(d.targetCount);
                out.writeInt(prog);
                out.writeByte(3);
                out.writeByte(3);
                PacketWriter.writeItem(out, new PlayerAccount.ItemInst(173, (int) Math.min(Integer.MAX_VALUE, d.goldReward)));
                PacketWriter.writeItem(out, new PlayerAccount.ItemInst(257, (int) Math.min(Integer.MAX_VALUE, d.expReward)));
                PacketWriter.writeItem(out, new PlayerAccount.ItemInst(d.rewardItemId, d.rewardItemQty));
            }
        });
    }

    public static void incrementDaily(PlayerAccount p, int idx, int delta) {
        if (!FeatureFlags.ENABLE_STORY_QUESTS || p == null || delta <= 0) return;
        DailyDef[] defs = getDailyDefs();
        if (idx < 0 || idx >= defs.length) return;
        ensureDailyReset(p);
        if (p.dailyClaimed[idx]) return;

        DailyDef d = defs[idx];
        int prev = p.dailyProgress[idx];
        int next = Math.min(d.targetCount, prev + delta);
        if (next == prev) return;
        p.dailyProgress[idx] = next;

        PacketWriter.send(p.conn, 48, out -> {
            out.writeByte(1);
            out.writeByte(d.id);
            out.writeInt(next);
        });

        if (next >= d.targetCount && !p.dailyClaimed[idx]) {
            p.dailyClaimed[idx] = true;
            p.gold += d.goldReward;
            GameWorld.addPlayerExp(p, d.expReward);
            boolean sentToBox = false;
            DataMain.ItemTemplateDef rt = DataMain.ITEMS.get(d.rewardItemId);
            if (rt != null) {
                PlayerAccount.ItemInst reward = ((rt.type >= 1 && rt.type <= 6) || rt.type == 17 || rt.type == 27)
                    ? PlayerAccount.createStandardEquipItem(d.rewardItemId)
                    : new PlayerAccount.ItemInst(d.rewardItemId, Math.max(1, d.rewardItemQty));
                if (p.addItemToBag(reward) < 0) sentToBox = addRewardToBox(p, reward);
            }
            PacketWriter.sendCurrencies(p.conn, p);
            PacketWriter.sendBagItems(p.conn, p);
            if (sentToBox) PacketWriter.sendBoxItems(p.conn, p);
            PacketWriter.sendFullMyPlayerRefresh(p.conn, p);
            PacketWriter.sendToast(p.conn, sentToBox
                ? "Hoàn thành NV Hàng Ngày: " + d.title + " (Thưởng đã chuyển vào Rương đồ do đầy túi)!"
                : "Hoàn thành NV Hàng Ngày: " + d.title + "!");
            p.save();
        }
    }

    private static boolean isStackableTemplate(int templateId) {
        DataMain.ItemTemplateDef tpl = DataMain.ITEMS.get(templateId);
        if (tpl == null) return false;
        boolean isEquip = (tpl.type >= 1 && tpl.type <= 6) || tpl.type == 17 || tpl.type == 27;
        return !isEquip && (tpl.isUpToUp || tpl.type == 14 || tpl.type == 18 || tpl.type == 19
            || tpl.type == 31 || tpl.type == 10 || tpl.type == 12 || tpl.type == 75
            || tpl.type == 7 || tpl.type == 8 || tpl.type == 33 || tpl.type == 22
            || tpl.type == 26 || tpl.type == 39 || tpl.type == 41 || tpl.type == 47 || tpl.type == 15);
    }

    private static boolean addRewardToBox(PlayerAccount p, PlayerAccount.ItemInst item) {
        if (isStackableTemplate(item.templateId)) {
            for (int i = 0; i < p.boxItems.length; i++) {
                if (p.boxItems[i] != null && p.boxItems[i].templateId == item.templateId) {
                    p.boxItems[i].quantity += item.quantity;
                    return true;
                }
            }
        }
        for (int i = 0; i < p.boxItems.length; i++) {
            if (p.boxItems[i] == null) {
                p.boxItems[i] = item;
                return true;
            }
        }
        return false;
    }
}
