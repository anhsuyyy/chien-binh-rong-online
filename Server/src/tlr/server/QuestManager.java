package tlr.server;

import com.esotericsoftware.kryonet.Connection;

import java.time.LocalDate;
import java.util.*;

public final class QuestManager {

    public static class QuestView {
        public int qId;
        public int stepId;
        public String title;
        public String desc;
        public String[][] steps;
        public int curStepIdx;
        public int targetCount;
        public int progress;
        public int goldReward;
        public int expReward;
        public int bonusItemId;
        public int bonusItemQty;
        public int targetNpcId;
        public int targetMapId;
    }

    public static class DailyDef {
        public final byte id;
        public final String title;
        public final String hint;
        public final int targetCount;
        public final int activityReward;
        public final long goldReward;
        public final long expReward;
        public final int rewardItemId;
        public final int rewardItemQty;

        public DailyDef(int id, String title, String hint, int targetCount, int activityReward, long goldReward, long expReward, int rewardItemId, int rewardItemQty) {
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

    public static final DailyDef[] DAILY_DEFS = new DailyDef[]{
        new DailyDef(1, "Luyện Tập Chăm Chỉ", "Tiêu diệt 100 quái vật trên các bản đồ luyện cấp để rèn luyện thể lực", 100, 20, 150_000L, 12_000L, 195, 5),
        new DailyDef(2, "Khắc Tinh Tinh Anh", "Hạ gục 3 quái Tinh Anh hoặc Thủ Lĩnh xuất hiện trên các bản đồ", 3, 20, 250_000L, 20_000L, 110, 2),
        new DailyDef(3, "Nguồn Năng Lượng Xanh", "Thu hoạch hoặc sử dụng Đậu thần Senzu 3 lần", 3, 15, 100_000L, 8_000L, 258, 3),
        new DailyDef(4, "Tiếp Tế Chiến Trường", "Nhặt vật phẩm rơi dưới đất hoặc giao dịch tại Cửa hàng 15 lần", 15, 20, 200_000L, 15_000L, 102, 2),
        new DailyDef(5, "Thợ Săn Huyền Thoại", "Tham gia tiêu diệt 1 Boss toàn máy chủ bất kỳ", 1, 25, 500_000L, 45_000L, 203, 1)
    };

    // Planet-specific helpers for Chapters 1 & 2 (Quests 1..11):
    // - Xayda (1=Goku, 2=Vegeta): Núi Savah(#11) -> Cao nguyên Savah(#12) -> Làng Kakarot(#13)
    // - Namek (3=Piccolo):        Núi Moori(#1)  -> Thị trấn Neiru(#2)    -> Làng Neiru(#3)
    // - Trái Đất (4=Gohan, 5=Trunks): Núi Paozu(#6) -> Thung lũng Aru(#7) -> Làng Aru(#8)
    public static int elderNpcFor(int classId) { return WorldConfig.isXaydaClass(classId) ? 3 : WorldConfig.isNamekClass(classId) ? 1 : 2; }
    public static int treeNpcFor(int classId) { return WorldConfig.isXaydaClass(classId) ? 22 : WorldConfig.isNamekClass(classId) ? 21 : 20; }
    public static int tier1MapFor(int classId) { return WorldConfig.isXaydaClass(classId) ? 12 : WorldConfig.isNamekClass(classId) ? 2 : 7; }
    public static int villageMapFor(int classId) { return WorldConfig.isXaydaClass(classId) ? 13 : WorldConfig.isNamekClass(classId) ? 3 : 8; }
    public static int villageShopNpcFor(int classId) { return WorldConfig.isXaydaClass(classId) ? 6 : WorldConfig.isNamekClass(classId) ? 5 : 4; }
    public static int villageShipNpcFor(int classId) { return WorldConfig.isXaydaClass(classId) ? 13 : WorldConfig.isNamekClass(classId) ? 12 : 11; }
    public static int villageLeaderNpcFor(int classId) { return WorldConfig.isXaydaClass(classId) ? 9 : WorldConfig.isNamekClass(classId) ? 12 : 11; }

    public static String elderNameFor(int classId) { return WorldConfig.isXaydaClass(classId) ? "Ông Paragus" : WorldConfig.isNamekClass(classId) ? "Ông Moori" : "Ông Gohan"; }
    public static String homeMapNameFor(int classId) { return WorldConfig.isXaydaClass(classId) ? "Núi Savah" : WorldConfig.isNamekClass(classId) ? "Núi Moori" : "Núi Paozu"; }
    public static String tier1MapNameFor(int classId) { return WorldConfig.isXaydaClass(classId) ? "Cao nguyên Savah" : WorldConfig.isNamekClass(classId) ? "Thị trấn Neiru" : "Thung lũng Aru"; }
    public static String villageMapNameFor(int classId) { return WorldConfig.isXaydaClass(classId) ? "Làng Kakarot" : WorldConfig.isNamekClass(classId) ? "Làng Neiru" : "Làng Aru"; }

    // =========================================================
    // 1. MAP PORTAL QUEST GATES (Bypassable via Studio toggle or FeatureFlags)
    // =========================================================
    public static String checkMapGateReason(PlayerAccount p, int toMapId) {
        if (!FeatureFlags.ENABLE_STORY_QUESTS || DataMain.studioUnlockAllMaps || DataMain.studioUnlockAllSkillsMax) return null;

        // Tier 1 maps (#7, #2, #12): require finishing Tutorial Quest 3 (mainQuestId >= 4)
        if ((toMapId == 7 || toMapId == 2 || toMapId == 12) && p.mainQuestId < 4) {
            return "Hãy hoàn thành nhiệm vụ tân thủ của " + elderNameFor(p.classId) + " (Mặc võ phục & cộng điểm) trước khi rời sân nhà!";
        }
        // Village maps (#8, #3, #13): require finishing Quest 5 (mainQuestId >= 6)
        if ((toMapId == 8 || toMapId == 3 || toMapId == 13) && p.mainQuestId < 6) {
            return "Hãy hoàn thành Nhiệm vụ 5 tại " + tier1MapNameFor(p.classId) + " trước khi tiến vào Làng chính!";
        }
        // Beyond Village starter farm maps (#9, #10, #40, #28 | #4, #5 | #14, #15): require Quest 9 (mainQuestId >= 10)
        if ((toMapId == 9 || toMapId == 4 || toMapId == 14 || toMapId == 10 || toMapId == 5 || toMapId == 15
                || toMapId == 40 || toMapId == 28) && p.mainQuestId < 10) {
            return "Cần hoàn thành Chương 1 (Nhiệm vụ 9 tại " + villageMapNameFor(p.classId) + ") để mở khóa các vùng luyện cấp hành tinh!";
        }
        // Rừng Karin (#19), Thánh địa Karin (#16), Tháp Karin (#17), Thần Điện (#18): require Quest 12 (mainQuestId >= 13)
        if ((toMapId == 16 || toMapId == 17 || toMapId == 18 || toMapId == 19) && p.mainQuestId < 13) {
            return "Hãy hoàn thành Nhiệm vụ 12 (Giao Vỏ ốc anh vũ cho Quy lão Kame tại Đảo Kame) trước!";
        }
        // Phó bản Doanh Trại Độc Nhãn (#38, #39, #66..#70): require Quest 13 (mainQuestId >= 14)
        if (WorldRegions.isDoanhTraiMap(toMapId) && p.mainQuestId < 14) {
            return "Hãy hoàn thành Nhiệm vụ 13 (Leo Tháp Karin & diện kiến Thượng đế) để mở Phó bản Doanh Trại Độc Nhãn!";
        }
        // Chiến trường Fide (#23..#27, #71 — đi bộ từ #2 Thị trấn Neiru): require finishing Lv.15 starter arc (mainQuestId >= 15)
        if (((toMapId >= 23 && toMapId <= 27) || toMapId == 71) && p.mainQuestId < 15) {
            return "Hãy hoàn thành chuỗi nhiệm vụ Lv.15 (Phó bản Doanh Trại Độc Nhãn) trước khi tiến vào Chiến trường Fide (#2 -> #23)!";
        }
        // Nhánh Thành phố (#20, #22, #21), Sa mạc Manta (#29..#33) & Vực U Linh (#44..#48): require defeating Fide 3 Phase (mainQuestId >= 25)
        if (((toMapId >= 20 && toMapId <= 22) || (toMapId >= 29 && toMapId <= 33) || (toMapId >= 44 && toMapId <= 48)) && p.mainQuestId < 25) {
            return "Hãy đánh bại Fide Đại Đế (3 Phase) tại Chiến trường Namek (#71) để mở nhánh Thành phố, Sa mạc Manta & Vực U Linh!";
        }
        // Vùng Tuyết / Hành tinh Cold (#52..#56): require defeating Xên Hoàn Thiện (mainQuestId >= 33)
        if ((toMapId >= 52 && toMapId <= 56) && p.mainQuestId < 33) {
            return "Hãy đánh bại Xên Hoàn Thiện tại Dòng sông chết (#48) để bay tới Vùng Tuyết / Hành tinh Cold (#54)!";
        }
        // Khu Farm Endgame Kanassa (#49..#51) & Vampa (#60..#65): require defeating Cooler at Cold (mainQuestId >= 36)
        if (((toMapId >= 49 && toMapId <= 51) || (toMapId >= 60 && toMapId <= 65)) && p.mainQuestId < 36) {
            return "Hãy hoàn thành chuỗi nhiệm vụ Hành tinh Cold (hạ Boss Cooler) để mở khóa Kanassa & Vampa!";
        }
        return null;
    }

    // =========================================================
    // 2. 7-CHAPTER MAIN QUEST DEFINITIONS (QUESTS 1..38)
    // =========================================================
    public static QuestView buildMainQuestView(PlayerAccount p) {
        QuestView v = new QuestView();
        if (!FeatureFlags.ENABLE_STORY_QUESTS) {
            v.qId = 1;
            v.stepId = 1;
            v.title = "Chiến Binh Rồng Online";
            v.desc = "Tự do khám phá 71 bản đồ, tu luyện 28 kỹ năng, phân bổ 5 chỉ số (HP, KI, Sức đánh, Giáp, Chí mạng) và mở giới hạn cấp độ tới Lv.80 MAX tại Quốc Vương Namek (#4 Đảo Guru)!";
            v.steps = new String[][]{
                {"Tự do tu luyện & khám phá (Lv.1–80)", "Di chuyển qua cổng bản đồ, Trạm tàu vũ trụ hoặc dùng Đậu thần & Phi thuyền"}
            };
            v.curStepIdx = 0;
            v.targetCount = 1;
            v.progress = 1;
            v.goldReward = 0;
            v.expReward = 0;
            v.targetNpcId = -1;
            v.targetMapId = -1;
            return v;
        }
        v.qId = Math.max(1, Math.min(39, p.mainQuestId));
        v.stepId = Math.max(1, p.mainQuestStep);

        final int elderNpc = elderNpcFor(p.classId);
        final int treeNpc = treeNpcFor(p.classId);
        final int homeMap = WorldConfig.homeMapForClass(p.classId);
        final int tier1Map = tier1MapFor(p.classId);
        final int vilMap = villageMapFor(p.classId);
        final int shopNpc = villageShopNpcFor(p.classId);
        final int shipNpc = villageShipNpcFor(p.classId);
        final int leadNpc = villageLeaderNpcFor(p.classId);

        final String elderName = elderNameFor(p.classId);
        final String elderInline = elderName.replace("Ông ", "ông ");
        final String homeName = homeMapNameFor(p.classId);
        final String homeLower = homeName.replace("Núi ", "núi ");
        final String t1Name = tier1MapNameFor(p.classId);
        final String vilName = villageMapNameFor(p.classId);
        final String shopName = nName(shopNpc);
        final String shipName = nName(shipNpc);
        final String leadName = nName(leadNpc);

        if (v.qId == 1) {
            v.title = "Một Khởi Đầu Mới";
            v.desc = "Bắt đầu cuộc phiêu lưu với việc gặp gỡ " + elderInline + ", thu hoạch đậu thần Senzu và học cách sử dụng chúng một cách hiệu quả.";
            v.steps = new String[][]{
                {"Nói chuyện với " + elderInline, "Hãy tìm " + elderInline + " tại " + homeLower + " để nói chuyện và nhận nhiệm vụ"},
                {"Thu hoạch đậu thần", "Đến cây đậu thần bên cạnh " + elderInline + " và nhấn vào để thu hoạch"},
                {"Gán đậu thần vào ô phím tắt", "Mở Hành trang, chọn Đậu thần và gán vào ô phím tắt trên màn hình"},
                {"Sử dụng đậu thần", "Nhấn vào ô Đậu thần hoặc phím Space để hồi phục HP và MP"},
                {"Báo cáo với " + elderInline, "Quay lại nói chuyện với " + elderInline + " để hoàn thành nhiệm vụ"}
            };
            v.curStepIdx = Math.max(0, Math.min(4, v.stepId - 1));
            v.targetCount = 1;
            v.progress = (v.stepId == 5) ? 1 : 0;
            v.goldReward = 100_000;
            v.expReward = 2_000;
            if (v.stepId == 1 || v.stepId == 5) { v.targetNpcId = elderNpc; v.targetMapId = homeMap; }
            else if (v.stepId == 2) { v.targetNpcId = treeNpc; v.targetMapId = homeMap; }
            return v;
        }
        if (v.qId == 2) {
            v.title = "Bài Tập Đầu Tiên";
            v.desc = "Rèn luyện kỹ năng chiến đấu cơ bản bằng cách tấn công Người rơm quanh sân tập phía Đông.";
            v.steps = new String[][]{
                {"Đánh bại 5 Người rơm", "Di chuyển sang phải sân nhà và đánh ngã 5 Người rơm"},
                {"Báo cáo với " + elderInline, "Quay lại gặp " + elderInline + " nhận phần thưởng"}
            };
            v.curStepIdx = (v.stepId <= 1) ? 0 : 1;
            v.targetCount = (v.stepId <= 1) ? 5 : 1;
            v.progress = Math.min(v.targetCount, p.mainQuestProgress);
            v.goldReward = 150_000;
            v.expReward = 4_000;
            if (v.stepId == 2) { v.targetNpcId = elderNpc; v.targetMapId = homeMap; }
            return v;
        }
        if (v.qId == 3) {
            v.title = "Hành Trang Chiến Binh";
            v.desc = "Nhận bộ võ phục tân thủ trong Rương đồ tại nhà và nâng cấp điểm Tiềm năng đầu tiên.";
            v.steps = new String[][]{
                {"Mở Rương đồ", "Nhấn vào Rương đồ bên cạnh nhà để kiểm tra vật phẩm"},
                {"Lấy trang bị từ Rương đồ", "Chuyển võ phục tân thủ từ Rương đồ sang Hành trang"},
                {"Mặc Áo tân thủ", "Mở Hành trang, chọn Áo tân thủ và nhấn Sử dụng"},
                {"Cộng điểm Tiềm năng", "Mở mục Kỹ năng và nâng cấp 1 điểm Tiềm năng bất kỳ"},
                {"Báo cáo với " + elderInline, "Quay lại gặp " + elderInline + " để mở khóa cổng ra ngoài"}
            };
            v.curStepIdx = (v.stepId == 6) ? 4 : Math.max(0, Math.min(3, v.stepId - 1));
            v.targetCount = 1;
            v.progress = (v.stepId == 6) ? 1 : 0;
            v.goldReward = 200_000;
            v.expReward = 6_000;
            if (v.stepId == 1) { v.targetNpcId = 23; v.targetMapId = homeMap; }
            else if (v.stepId == 6) { v.targetNpcId = elderNpc; v.targetMapId = homeMap; }
            return v;
        }

        // Quests 4..38 structured across Chapters 1..7
        switch (v.qId) {
            case 4: {
                String mob = WorldConfig.isXaydaClass(p.classId) ? "Khỉ Saiyan" : WorldConfig.isNamekClass(p.classId) ? "Cymbal" : "Giran";
                setupKillOrCollect(v, p, "Bước Ra Thung Lũng",
                    "Tiến sang " + t1Name + " và tiêu diệt 15 " + mob + " (Lv.3) ở nửa phía Tây.",
                    "Tiêu diệt 15 " + mob, "Qua cổng phải " + homeName + " sang " + t1Name + " đánh 15 " + mob,
                    15, elderNpc, homeMap, elderName, 250_000, 9_000, 193, 10);
                break;
            }
            case 5: {
                String mob = WorldConfig.isXaydaClass(p.classId) ? "Bọ cạp đất" : WorldConfig.isNamekClass(p.classId) ? "Cá sấu Namek" : "Hổ răng kiếm";
                setupKillOrCollect(v, p, "Mối Đe Dọa Hoang Dã",
                    "Quét sạch 20 " + mob + " (Lv.5) ở nửa Đông " + t1Name + " để thông đường vào " + vilName + ".",
                    "Tiêu diệt 20 " + mob, "Đi về phía Đông " + t1Name + " hạ 20 " + mob,
                    20, elderNpc, homeMap, elderName, 350_000, 14_000, 207, 1);
                break;
            }
            case 6: {
                v.title = "Thăm Làng Chính";
                v.desc = "Đến " + vilName + " làm quen với thương nhân trang bị và kỹ sư trạm tàu vũ trụ.";
                v.steps = new String[][]{
                    {"Gặp " + shopName, "Tìm " + shopName + " trên đồi " + vilName + " để trò chuyện"},
                    {"Gặp " + shipName, "Đến sân đỗ tàu vũ trụ tại " + vilName + " gặp " + shipName}
                };
                v.curStepIdx = (v.stepId <= 1) ? 0 : 1;
                v.targetCount = 1;
                v.progress = 0;
                v.goldReward = 300_000;
                v.expReward = 15_000;
                v.targetNpcId = (v.stepId <= 1) ? shopNpc : shipNpc;
                v.targetMapId = vilMap;
                break;
            }
            case 7: {
                String mob = WorldConfig.isXaydaClass(p.classId) ? "Linh cẩu Saiyan" : WorldConfig.isNamekClass(p.classId) ? "Heo rừng Namek" : "Heo Tím";
                setupKillOrCollect(v, p, "Dự Trữ Lương Thực",
                    "Săn " + mob + " (Lv.10) ở nửa Đông " + vilName + " thu thập 10 Thịt heo rừng đem về cho " + shopName + ".",
                    "Thu thập 10 Thịt heo rừng", "Đánh " + mob + " tại " + vilName + " nhặt đủ 10 Thịt heo rừng",
                    10, shopNpc, vilMap, shopName, 450_000, 24_000, 224, 5);
                break;
            }
            case 8: {
                String mob = WorldConfig.isXaydaClass(p.classId) ? "Rồng 2 sừng" : WorldConfig.isNamekClass(p.classId) ? "Thằn lằn da xanh" : "Diều hâu";
                setupKillOrCollect(v, p, "Chinh Phục Bầu Trời",
                    "Bay lên tầng không trung tại " + vilName + " đánh " + mob + " (Lv.12) thu thập 10 Lông vũ.",
                    "Thu thập 10 Lông vũ", "Nhấn phím Lên để bay tại " + vilName + ", đánh " + mob + " nhặt 10 Lông vũ",
                    10, shipNpc, vilMap, shipName, 550_000, 32_000, 102, 2);
                break;
            }
            case 9: {
                setupKillOrCollect(v, p, "Đối Đầu Tinh Anh",
                    "Chứng minh bản lĩnh bằng cách hạ gục 1 Quái Tinh Anh / Thủ Lĩnh hoặc Boss vùng Làng để mở khóa du hành liên vùng!",
                    "Hạ 1 Tinh Anh / Thủ Lĩnh / Boss", "Tìm quái có hào quang Tinh Anh, Thủ Lĩnh hoặc Boss Frogu/Oolong và tiêu diệt",
                    1, leadNpc, vilMap, leadName, 800_000, 50_000, 207, 1);
                break;
            }
            case 10: {
                String rMap = WorldConfig.isXaydaClass(p.classId) ? "Thảo nguyên Zita (#14)" : WorldConfig.isNamekClass(p.classId) ? "Đảo Guru (#4)" : "Thác nước Naoki (#9)";
                setupKillOrCollect(v, p, "Luyện Cấp Ngoại Ô",
                    "Tiến sang " + rMap + " tiêu diệt 20 quái vật để tăng cấp hướng tới mốc Lv.15.",
                    "Tiêu diệt 20 quái " + rMap, "Luyện cấp và tiêu diệt 20 quái tại " + rMap,
                    20, shopNpc, vilMap, shopName, 900_000, 65_000, 145, 2);
                break;
            }
            case 11: {
                String rMap = WorldConfig.isXaydaClass(p.classId) ? "Đồng bằng Zita (#15)" : WorldConfig.isNamekClass(p.classId) ? "Nam Guru (#5)" : "Sông Naoki / Núi đá (#10, #40)";
                setupKillOrCollect(v, p, "Chinh Phục Hành Tinh",
                    "Tiến sâu vào " + rMap + " tiêu diệt 25 quái vật rồi đến Đảo Kame (#28) gặp Quy lão Kame.",
                    "Tiêu diệt 25 quái vùng sâu", "Luyện cấp Lv.10–15 tại " + rMap,
                    25, 7, 28, "Quy lão Kame (Đảo Kame)", 1_200_000, 90_000, 102, 3);
                break;
            }
            case 12: {
                setupKillOrCollect(v, p, "Quà Biếu Quy Lão",
                    "Thu thập 15 Vỏ ốc anh vũ từ quái bờ biển tại Đảo Kame (#28) mang tặng Quy lão Kame để mở đường lên Rừng Karin.",
                    "Thu thập 15 Vỏ ốc anh vũ", "Đánh Ốc mượn hồn / Hải âu trắng tại Đảo Kame (#28) nhặt 15 Vỏ ốc anh vũ",
                    15, 7, 28, "Quy lão Kame", 1_500_000, 120_000, 248, 1);
                break;
            }
            case 13: {
                v.title = "Leo Tháp Karin & Thần Điện";
                v.desc = "Từ Thác nước Naoki (#9) qua Núi đá (#40..#43) vào Thánh địa Karin (#16), leo lên Tháp Karin (#17) gặp Thần mèo Karin rồi lên Thần Điện (#18) diện kiến Thượng đế!";
                v.steps = new String[][]{
                    {"Gặp Bora tại Thánh địa Karin (#16)", "Tiến vào Thánh địa Karin (#16) nói chuyện với Bora"},
                    {"Gặp Thần mèo Karin (#17)", "Bước vào cổng chân tháp leo lên Tháp Karin (#17) gặp Thần mèo Karin"},
                    {"Diện kiến Thượng đế (#18)", "Tiến lên Thần điện (#18) nói chuyện với Thượng đế"}
                };
                v.curStepIdx = Math.max(0, Math.min(2, v.stepId - 1));
                v.targetCount = 1;
                v.progress = 1;
                v.goldReward = 2_200_000;
                v.expReward = 200_000;
                v.bonusItemId = 237; v.bonusItemQty = 2;
                if (v.stepId == 1) { v.targetNpcId = 14; v.targetMapId = 16; }
                else if (v.stepId == 2) { v.targetNpcId = 16; v.targetMapId = 17; }
                else { v.targetNpcId = 18; v.targetMapId = 18; }
                break;
            }
            case 14: {
                setupKillOrCollect(v, p, "Phó Bản Doanh Trại Độc Nhãn",
                    "Gặp Lính canh tháp (#35) tại Rừng Karin (#19) mở Phó bản Doanh Trại Độc Nhãn (30 phút), diệt 30 quân Độc Nhãn (hoặc phá đảo hạ Buyon) để mở khóa Chiến trường Fide!",
                    "Diệt 30 quân Độc Nhãn / Phá đảo Phó bản", "Gặp Lính canh tháp (#19 Rừng Karin) -> Phó bản Trại Độc Nhãn",
                    30, 35, 19, "Lính canh tháp (Rừng Karin)", 3_000_000, 320_000, 250, 2);
                break;
            }
            // ---- CHƯƠNG 3: CHIẾN TRƯỜNG FIDE (Lv.16-30 · #2 Thị trấn Neiru -> #23..#27 -> #71) ----
            case 15: {
                setupDualMobFarmQuest(v, p, "Quét Sạch Cao Nguyên Nazin",
                    "Từ Thị trấn Neiru (#2) tiến sang Cao nguyên Nazin (#23), tiêu diệt 100 Soldier và 100 Blueberry rồi báo cáo Neiru (#3 Làng Neiru).",
                    "Tiêu diệt 100 Soldier (#23)", "Đánh 100 Soldier tại Cao nguyên Nazin (#23)", 100,
                    "Tiêu diệt 100 Blueberry (#23)", "Đánh 100 Blueberry tại Cao nguyên Nazin (#23)", 100,
                    12, 3, "Neiru (Làng Neiru)", 4_000_000, 480_000, 102, 4);
                break;
            }
            case 16: {
                setupKillOrCollect(v, p, "Cận Vệ Kiwi",
                    "Tìm và đánh bại Boss Kiwi xuất hiện ngẫu nhiên trong 5 map đầu Chiến trường Fide (#23..#27).",
                    "Hạ Boss Kiwi", "Săn Boss Kiwi xuất hiện ngẫu nhiên tại #23..#27",
                    1, 12, 3, "Neiru (Làng Neiru)", 5_200_000, 650_000, 207, 1);
                break;
            }
            case 17: {
                setupDualMobFarmQuest(v, p, "Chinh Phục Đỉnh Núi Mờ Sương",
                    "Tiến sang Đỉnh núi mờ sương (#24), tiêu diệt 120 Blueberry và 120 Raspberry.",
                    "Tiêu diệt 120 Blueberry (#24)", "Đánh 120 Blueberry tại Đỉnh núi mờ sương (#24)", 120,
                    "Tiêu diệt 120 Raspberry (#24)", "Đánh 120 Raspberry tại Đỉnh núi mờ sương (#24)", 120,
                    12, 3, "Neiru (Làng Neiru)", 5_800_000, 760_000, 102, 4);
                break;
            }
            case 18: {
                setupKillOrCollect(v, p, "Mập Đầu Đinh Dodoria",
                    "Tìm và đánh bại Boss Dodoria xuất hiện ngẫu nhiên trong 5 map đầu Chiến trường Fide (#23..#27).",
                    "Hạ Boss Dodoria", "Săn Boss Dodoria xuất hiện ngẫu nhiên tại #23..#27",
                    1, 12, 3, "Neiru (Làng Neiru)", 6_800_000, 900_000, 207, 1);
                break;
            }
            case 19: {
                setupDualMobFarmQuest(v, p, "Vượt Dốc Ba Tầng",
                    "Tiến sang Dốc ba tầng (#25), tiêu diệt 150 Raspberry và 150 Nabana.",
                    "Tiêu diệt 150 Raspberry (#25)", "Đánh 150 Raspberry tại Dốc ba tầng (#25)", 150,
                    "Tiêu diệt 150 Nabana (#25)", "Đánh 150 Nabana tại Dốc ba tầng (#25)", 150,
                    12, 3, "Neiru (Làng Neiru)", 7_400_000, 1_020_000, 102, 5);
                break;
            }
            case 20: {
                setupKillOrCollect(v, p, "Chiến Binh Zarbon",
                    "Tìm và đánh bại Boss Zarbon xuất hiện ngẫu nhiên trong 5 map đầu Chiến trường Fide (#23..#27).",
                    "Hạ Boss Zarbon", "Săn Boss Zarbon xuất hiện ngẫu nhiên tại #23..#27",
                    1, 12, 3, "Neiru (Làng Neiru)", 8_200_000, 1_200_000, 204, 1);
                break;
            }
            case 21: {
                setupDualMobFarmQuest(v, p, "Tiến Quân Núi Maima & Thung Lũng Namek",
                    "Quét sạch 180 Nabana / Beeta tại Núi Maima (#26) và 180 Yuno / Muno tại Thung lũng Namek (#27).",
                    "Tiêu diệt 180 Nabana / Beeta (#26)", "Đánh 180 quái tại Núi Maima (#26)", 180,
                    "Tiêu diệt 180 Yuno / Muno (#27)", "Đánh 180 Yuno hoặc Muno tại Thung lũng Namek (#27)", 180,
                    12, 3, "Neiru (Làng Neiru)", 9_200_000, 1_400_000, 102, 5);
                break;
            }
            case 22: {
                setupKillOrCollect(v, p, "Tiểu Đội Sát Thủ Ginyu",
                    "Đánh bại lần lượt 5 thành viên Tiểu đội Sát Thủ (Số 4 → Số 3 → Số 2 → Số 1 → Đội trưởng Ginyu) xuất hiện ngẫu nhiên tại #23..#27!",
                    "Hạ Đội trưởng Ginyu (TDST)", "Hạ lần lượt Số 4 -> Số 3 -> Số 2 -> Số 1 -> Đội trưởng Ginyu tại #23..#27",
                    1, 12, 3, "Neiru (Làng Neiru)", 10_800_000, 1_700_000, 275, 2);
                break;
            }
            case 23: {
                setupDualMobFarmQuest(v, p, "Càn Quét Chiến Trường Namek",
                    "Tiến vào Chiến trường Namek (#71), tiêu diệt 200 Salza / Neiz và 200 Dore / Glacius trước khi đối đầu Fide!",
                    "Tiêu diệt 200 Salza / Neiz (#71)", "Đánh 200 Salza hoặc Neiz tại Chiến trường Namek (#71)", 200,
                    "Tiêu diệt 200 Dore / Glacius (#71)", "Đánh 200 Dore hoặc Glacius tại Chiến trường Namek (#71)", 200,
                    12, 3, "Neiru (Làng Neiru)", 12_500_000, 2_000_000, 102, 6);
                break;
            }
            case 24: {
                setupSequentialPhaseQuest(v, p, "Quyết Chiến Fide Đại Đế",
                    "Tiến vào Chiến trường Namek (#71) đánh bại lần lượt Fide Cấp 1 → Fide Cấp 2 → Fide Cấp 3 để mở khóa nhánh Thành phố, Sa mạc Manta & Vực U Linh!",
                    new String[][]{
                        {"Tiêu diệt Fide Cấp 1", "Đến Chiến trường Namek (#71) hạ gục Fide Cấp 1"},
                        {"Tiêu diệt Fide Cấp 2", "Tiếp tục hạ gục Fide Cấp 2 tại Chiến trường Namek (#71)"},
                        {"Tiêu diệt Fide Cấp 3", "Hạ gục Fide Cấp 3 (Tối Thượng) tại Chiến trường Namek (#71)"},
                        {"Gặp Bulma tại Làng Aru (#8)", "Quay về Làng Aru (#8) nói chuyện Bulma nhận thưởng mở nhánh Thành phố"}
                    },
                    4, 8, 16_000_000, 2_600_000, 205, 1);
                break;
            }
            // ---- CHƯƠNG 4: NHÁNH THÀNH PHỐ, SA MẠC MANTA & VỰC U LINH (Lv.31-60) ----
            case 25: {
                setupKillOrCollect(v, p, "Giải Cứu Thành Phố Phía Tây",
                "Từ Thác nước Naoki (#9) tiến vào Thành phố phía tây (#20), tiêu diệt 200 Lưu manh / Kẻ cướp.",
                    "Tiêu diệt 200 quái TP Phía Tây (#20)", "Đánh 200 Lưu manh / Kẻ cướp tại Thành phố phía tây (#20)",
                    200, 41, 20, "Trunks Tương Lai (TP Phía Tây)", 18_500_000, 3_300_000, 102, 6);
                break;
            }
            case 26: {
                setupKillOrCollect(v, p, "Cặp Android APK 19 & 20",
                    "Đánh bại lần lượt APK 19 → APK 20 tại Thành phố phía tây (#20).",
                    "Hạ Boss APK 19 & APK 20", "Hạ lần lượt APK 19 -> APK 20 tại #20 Thành phố phía tây",
                    1, 41, 20, "Trunks Tương Lai (TP Phía Tây)", 22_000_000, 4_200_000, 207, 2);
                break;
            }
            case 27: {
                setupKillOrCollect(v, p, "Dọn Sạch TP Satan & Phía Đông",
                    "Tiến qua Thành phố Satan (#22) sang Thành phố phía đông (#21), tiêu diệt 200 Du côn / Đầu gấu.",
                    "Tiêu diệt 200 quái (#22 / #21)", "Đánh 200 Kẻ cướp / Du côn / Đầu gấu tại #22 hoặc #21",
                    200, 41, 20, "Trunks Tương Lai (TP Phía Tây)", 25_000_000, 4_900_000, 102, 7);
                break;
            }
            case 28: {
                setupKillOrCollect(v, p, "Bộ Ba Pic, Poc & King Kong",
                    "Đánh bại lần lượt Pic → Poc → King Kong tại Thành phố phía đông (#21).",
                    "Hạ Boss Pic, Poc & King Kong", "Hạ lần lượt Pic -> Poc -> King Kong tại #21 Thành phố phía đông",
                    1, 41, 20, "Trunks Tương Lai (TP Phía Tây)", 29_000_000, 5_800_000, 205, 1);
                break;
            }
            case 29: {
                setupDualMobFarmQuest(v, p, "Băng Qua Sa Mạc Manta",
                    "Từ Làng Aru (#8) tiến vào nhánh Sa mạc Manta (#33 -> #29 -> #30 -> #31 -> #32), diệt 200 quái Sa mạc đầu và 200 quái Ốc đảo / Làng cát.",
                    "Tiêu diệt 200 quái Thung lũng cát / Sa mạc quỷ (#33/#29)", "Đánh 200 quái tại #33 hoặc #29", 200,
                    "Tiêu diệt 200 quái Manta / Ốc đảo / Làng cát (#30..#32)", "Đánh 200 quái tại #30, #31 hoặc #32", 200,
                    41, 20, "Trunks Tương Lai (TP Phía Tây)", 33_000_000, 6_600_000, 102, 7);
                break;
            }
            case 30: {
                setupDualMobFarmQuest(v, p, "Đột Kích Vực U Linh",
                    "Từ Đông Karin (#43) tiến vào Vực U Linh (#44..#48), diệt 200 quái Vách núi đen / Sương mù (#44..#46) và 200 quái Vực u linh (#47/#48).",
                    "Tiêu diệt 200 quái Vách núi đen / Sương mù (#44..#46)", "Đánh 200 quái tại #44, #45 hoặc #46", 200,
                    "Tiêu diệt 200 quái Vực u linh (#47/#48)", "Đánh 200 quái tại Vực u linh (#47) hoặc Dòng sông chết (#48)", 200,
                    41, 20, "Trunks Tương Lai (TP Phía Tây)", 36_000_000, 7_200_000, 102, 8);
                break;
            }
            case 31: {
                setupSequentialPhaseQuest(v, p, "Xên Bọ Hung Tiến Hóa",
                    "Tiến vào Vực u linh (#47) đánh bại lần lượt Xên Sơ Sinh (Cấp 1) → Xên Bán Hoàn Thiện (Cấp 2) → Xên Hoàn Thiện (Cấp 3)!",
                    new String[][]{
                        {"Tiêu diệt Xên Sơ Sinh (Cấp 1)", "Đến Vực u linh (#47) hạ gục Xên Bọ Hung Cấp 1"},
                        {"Tiêu diệt Xên Bán Hoàn Thiện (Cấp 2)", "Tiếp tục hạ gục Xên Bọ Hung Cấp 2 tại #47"},
                        {"Tiêu diệt Xên Hoàn Thiện (Cấp 3)", "Hạ gục Xên Bọ Hung Cấp 3 tại Vực u linh (#47)"},
                        {"Báo cáo Trunks Tương Lai (#20 TP Phía Tây)", "Quay về Thành phố phía tây (#20) báo cáo Trunks Tương Lai"}
                    },
                    41, 20, 42_000_000, 8_500_000, 205, 2);
                break;
            }
            case 32: {
                setupKillOrCollect(v, p, "Xên Hoàn Thiện & 7 Xên Con",
                    "Tiến sang Dòng sông chết (#48) đánh bại Xên Hoàn Thiện (và 7 Xên Con nếu bị triệu hồi) rồi báo cáo Tiến sĩ Brief (#8 Làng Aru) để mở phi thuyền tới Hành tinh Cold!",
                    "Hạ Xên Hoàn Thiện tại Dòng sông chết (#48)", "Chiến thắng tại #48 Dòng sông chết rồi về Làng Aru (#8) gặp Tiến sĩ Brief",
                    1, 11, 8, "Tiến sĩ Brief (Làng Aru)", 50_000_000, 11_000_000, 207, 2);
                break;
            }
            // ---- CHƯƠNG 5: VÙNG TUYẾT / HÀNH TINH COLD (Lv.55-65 · #54 -> #52 -> #53 -> #55 -> #56) ----
            case 33: {
                setupDualMobFarmQuest(v, p, "Cơn Lạnh Làng Jingle & Núi Băng",
                    "Bay từ Trạm tàu vũ trụ sang Làng Jingle (#54), mặc Cải trang chống lạnh, diệt 200 quái Làng Jingle (#54) và 200 quái Núi băng (#52).",
                    "Tiêu diệt 200 Cánh cụt / Cáo tuyết (#54)", "Đánh 200 quái tại Làng Jingle (#54)", 200,
                    "Tiêu diệt 200 Báo tuyết / Cú tuyết (#52)", "Đánh 200 quái tại Núi băng (#52)", 200,
                    36, 54, "Suno (Làng Jingle)", 56_000_000, 13_500_000, 102, 8);
                break;
            }
            case 34: {
                setupDualMobFarmQuest(v, p, "Chinh Phục Rừng Băng & Cánh Đồng Tuyết",
                    "Tiến sâu qua Rừng băng (#53), Cánh đồng tuyết (#55) và Dòng sông băng (#56), diệt 250 quái Rừng băng (#53) và 250 quái Tuyết (#55/#56).",
                    "Tiêu diệt 250 quái Rừng băng (#53)", "Đánh 250 Báo tuyết / Gấu tuyết / Cú tuyết tại #53", 250,
                    "Tiêu diệt 250 quái Cánh đồng tuyết & Sông băng (#55/#56)", "Đánh 250 Gấu tuyết / Sói tuyết / Người tuyết tại #55/#56", 250,
                    36, 54, "Suno (Làng Jingle)", 64_000_000, 16_000_000, 102, 10);
                break;
            }
            case 35: {
                setupSequentialPhaseQuest(v, p, "Hoàng Đế Băng Giá Cooler",
                    "Tiến tới Dòng sông băng (#56) đánh bại lần lượt Cooler Thường (Cấp 1) → Cooler Hoàn Thiện (Cấp 2) để hoàn tất cốt truyện chính & mở khóa Kanassa / Vampa (Lv.66–80 MAX)!",
                    new String[][]{
                        {"Tiêu diệt Cooler Thường (Cấp 1)", "Đến Dòng sông băng (#56) hạ gục Cooler Cấp 1"},
                        {"Tiêu diệt Cooler Hoàn Thiện (Cấp 2)", "Tiếp tục hạ gục Cooler Hoàn Thiện (Cấp 2) tại #56"},
                        {"Báo cáo Suno (#54 Làng Jingle)", "Quay về Làng Jingle (#54) báo cáo Suno nhận thưởng tối thượng"}
                    },
                    36, 54, 85_000_000, 22_000_000, 338, 1);
                break;
            }
            default: {
                v.title = "Huyền Thoại Chiến Binh Rồng";
                v.desc = "Bạn đã mở toàn bộ lộ trình tới Endgame! Hãy chinh phục Hành tinh Kanassa (#49..#51, Lv.66–72) qua Bardock (#13) & Hành tinh Vampa (#60..#65, Lv.73–80 MAX) qua Vua Vegeta (#13), đi Phó bản Doanh Trại (#19) và săn Boss toàn máy chủ!";
                v.steps = new String[][]{
                    {"Farm Endgame Kanassa / Vampa (Lv.66–80 MAX)", "Gặp Bardock / Vua Vegeta (#13) đi Kanassa & Vampa, hoặc đi Phó bản Doanh Trại (#19)"}
                };
                v.curStepIdx = 0;
                v.targetCount = 1;
                v.progress = 1;
                v.goldReward = 1_000_000;
                v.expReward = 100_000;
                v.targetNpcId = -1;
                v.targetMapId = -1;
                break;
            }
        }
        return v;
    }

    private static void setupSequentialPhaseQuest(QuestView v, PlayerAccount p, String title, String desc,
                                                  String[][] steps, int reportNpcId, int reportMapId,
                                                  int gold, int exp, int bonusItem, int bonusQty) {
        v.title = title;
        v.desc = desc;
        v.steps = steps;
        int lastIdx = steps.length - 1;
        v.curStepIdx = Math.max(0, Math.min(lastIdx, v.stepId - 1));
        v.targetCount = 1;
        v.progress = (v.curStepIdx == lastIdx) ? 1 : 0;
        v.goldReward = gold;
        v.expReward = exp;
        v.bonusItemId = bonusItem;
        v.bonusItemQty = bonusQty;
        if (v.curStepIdx == lastIdx) {
            v.targetNpcId = reportNpcId;
            v.targetMapId = reportMapId;
        } else {
            v.targetNpcId = -1;
            v.targetMapId = -1;
        }
    }

    private static void setupDualMobFarmQuest(QuestView v, PlayerAccount p, String title, String desc,
                                              String step1Title, String step1Hint, int count1,
                                              String step2Title, String step2Hint, int count2,
                                              int reportNpcId, int reportMapId, String reportNpcLabel,
                                              int gold, int exp, int bonusItem, int bonusQty) {
        v.title = title;
        v.desc = desc;
        v.steps = new String[][]{
            {step1Title, step1Hint},
            {step2Title, step2Hint},
            {"Báo cáo với " + reportNpcLabel, "Đến gặp " + reportNpcLabel + " để hoàn thành nhiệm vụ và mở bước kế tiếp"}
        };
        v.curStepIdx = Math.max(0, Math.min(2, v.stepId - 1));
        if (v.curStepIdx == 0) {
            v.targetCount = count1;
            v.progress = Math.min(count1, p.mainQuestProgress);
            v.targetNpcId = -1;
            v.targetMapId = -1;
        } else if (v.curStepIdx == 1) {
            v.targetCount = count2;
            v.progress = Math.min(count2, p.mainQuestProgress);
            v.targetNpcId = -1;
            v.targetMapId = -1;
        } else {
            v.targetCount = 1;
            v.progress = 1;
            v.targetNpcId = reportNpcId;
            v.targetMapId = reportMapId;
        }
        v.goldReward = gold;
        v.expReward = exp;
        v.bonusItemId = bonusItem;
        v.bonusItemQty = bonusQty;
    }

    private static void setupKillOrCollect(QuestView v, PlayerAccount p, String title, String desc, String step1Title, String step1Hint, int count, int reportNpcId, int reportMapId, String reportNpcLabel, int gold, int exp, int bonusItem, int bonusQty) {
        v.title = title;
        v.desc = desc;
        v.steps = new String[][]{
            {step1Title, step1Hint},
            {"Báo cáo với " + reportNpcLabel, "Đến gặp " + reportNpcLabel + " để nhận phần thưởng nhiệm vụ"}
        };
        v.curStepIdx = (v.stepId <= 1) ? 0 : 1;
        v.targetCount = (v.stepId <= 1) ? count : 1;
        v.progress = (v.stepId <= 1) ? Math.min(count, p.mainQuestProgress) : 1;
        v.goldReward = gold;
        v.expReward = exp;
        v.bonusItemId = bonusItem;
        v.bonusItemQty = bonusQty;
        if (v.stepId >= 2) {
            v.targetNpcId = reportNpcId;
            v.targetMapId = reportMapId;
        } else {
            v.targetNpcId = -1;
            v.targetMapId = -1;
        }
    }

    private static String nName(int npcId) {
        DataMain.NpcTemplateDef d = DataMain.NPCS.get(npcId);
        return d != null ? d.name : ("NPC #" + npcId);
    }

    // =========================================================
    // 3. MOB KILL & QUEST ITEM DROP HOOKS
    // =========================================================
    public static int rollQuestItemDrop(PlayerAccount killer, GameWorld.LiveMob m) {
        int q = killer.mainQuestId;
        int st = killer.mainQuestStep;
        if (st != 1) return -1;
        int tpl = m.templateId;
        int chance = (int) Math.min(100, Math.round(80 * DataMain.studioDropMultiplier));
        if (java.util.concurrent.ThreadLocalRandom.current().nextInt(100) >= chance) return -1;

        if (q == 7 && (tpl == 15 || tpl == 58 || tpl == 26)) return 180; // Thịt heo rừng
        if (q == 8 && (tpl == 18 || tpl == 21 || tpl == 24 || tpl == 3 || tpl == 45 || tpl == 51)) return 181; // Lông vũ
        if (q == 12 && (tpl == 91 || tpl == 90 || tpl == 11 || tpl == 23 || tpl == 59 || tpl == 60 || tpl == 41 || tpl == 42)) return 177; // Vỏ ốc anh vũ
        return -1;
    }

    public static void onQuestItemPicked(PlayerAccount p, int itemTemplateId) {
        int targetItem = (p.mainQuestId == 7) ? 180 : (p.mainQuestId == 8) ? 181 : (p.mainQuestId == 12) ? 177 : -1;
        if (targetItem <= 0 || itemTemplateId != targetItem || p.mainQuestStep != 1) return;
        int req = (p.mainQuestId == 12) ? 15 : 10;
        p.mainQuestProgress = Math.min(req, p.countItemInBag(targetItem));
        if (p.mainQuestProgress >= req) {
            p.mainQuestStep = 2;
            p.mainQuestProgress = 1;
            PacketWriter.sendMainQuest(p.conn, p);
            PacketWriter.sendToast(p.conn, "Đã thu thập đủ vật phẩm nhiệm vụ! Hãy quay về giao nhiệm vụ.");
        } else {
            PacketWriter.send(p.conn, 27, out -> {
                out.writeByte(1);
                out.writeInt(p.mainQuestProgress);
            });
        }
        p.save();
    }

    public static void onMobKilled(PlayerAccount killer, GameWorld.LiveMob m) {
        // Daily Quests #1 (any mob), #2 (Tinh Anh / Thủ Lĩnh), #5 (World Boss)
        if (m.templateId != 20 && m.templateId != 95) {
            incrementDaily(killer, 0, 1);
            if (m.variantId == 1 || m.variantId == 2) {
                incrementDaily(killer, 1, 1);
            }
            if (m.isWorldBoss) {
                incrementDaily(killer, 4, 1);
            }
        }

        int q = killer.mainQuestId;
        int st = killer.mainQuestStep;
        int tpl = m.templateId;

        if (q == 2 && st == 1 && tpl == 20) {
            advanceKillCounter(killer, 5, "Đã đánh ngã 5 Người rơm! Hãy quay lại báo cáo.");
            return;
        }
        // Sequential Phase quests (NV 24 Fide 1->2->3, NV 31 Xên 1->2->3, NV 35 Cooler 1->2)
        if (m.isWorldBoss && m.bossDisplayName != null) {
            String bn = m.bossDisplayName.toLowerCase();
            if (q == 24 && bn.contains("fide") && st >= 1 && st <= 3) {
                onBossPhaseDefeated(killer, m.bossDisplayName, st);
                return;
            }
            if (q == 31 && (bn.contains("xên") || bn.contains("cell")) && st >= 1 && st <= 3) {
                onBossPhaseDefeated(killer, m.bossDisplayName, st);
                return;
            }
            if (q == 35 && bn.contains("cooler") && st >= 1 && st <= 2) {
                onBossPhaseDefeated(killer, m.bossDisplayName, st);
                return;
            }
        }

        // Dual-step mob farm quests (Step 1: Mob A -> Step 2: Mob B -> Step 3: Report NPC)
        if (st == 1 || st == 2) {
            switch (q) {
                // Chiến trường Fide (#23..#27, #71)
                case 15: // #23 Cao nguyên Nazin: 100 Soldier (#46) -> 100 Blueberry (#47)
                    if (st == 1 && killer.mapId == 23 && tpl == 46) { advanceMultiStepKill(killer, 100, 2, "Đã đủ 100 Soldier! Tiếp tục tiêu diệt 100 Blueberry tại #23."); return; }
                    if (st == 2 && killer.mapId == 23 && tpl == 47) { advanceMultiStepKill(killer, 100, 3, "Đã quét sạch Cao nguyên Nazin! Báo cáo Neiru (#3 Làng Neiru)."); return; }
                    return;
                case 17: // #24 Đỉnh núi mờ sương: 120 Blueberry (#47) -> 120 Raspberry (#48)
                    if (st == 1 && killer.mapId == 24 && tpl == 47) { advanceMultiStepKill(killer, 120, 2, "Đã đủ 120 Blueberry! Tiếp tục tiêu diệt 120 Raspberry tại #24."); return; }
                    if (st == 2 && killer.mapId == 24 && tpl == 48) { advanceMultiStepKill(killer, 120, 3, "Đã chinh phục Đỉnh núi mờ sương! Báo cáo Neiru (#3 Làng Neiru)."); return; }
                    return;
                case 19: // #25 Dốc ba tầng: 150 Raspberry (#48) -> 150 Nabana (#49)
                    if (st == 1 && killer.mapId == 25 && tpl == 48) { advanceMultiStepKill(killer, 150, 2, "Đã đủ 150 Raspberry! Tiếp tục tiêu diệt 150 Nabana tại #25."); return; }
                    if (st == 2 && killer.mapId == 25 && tpl == 49) { advanceMultiStepKill(killer, 150, 3, "Đã vượt Dốc ba tầng! Báo cáo Neiru (#3 Làng Neiru)."); return; }
                    return;
                case 21: // #26 Núi Maima (180 Beeta #82 / Nabana #49) -> #27 Thung lũng Namek (180 Yuno #83 / Muno #84)
                    if (st == 1 && killer.mapId == 26 && (tpl == 82 || tpl == 49)) { advanceMultiStepKill(killer, 180, 2, "Đã đủ 180 quái Núi Maima! Tiến sang Thung lũng Namek (#27) diệt 180 Yuno / Muno."); return; }
                    if (st == 2 && killer.mapId == 27 && (tpl == 83 || tpl == 84)) { advanceMultiStepKill(killer, 180, 3, "Đã hoàn thành! Báo cáo Neiru (#3) để nhận NV Tiểu Đội Sát Thủ."); return; }
                    return;
                case 23: // #71 Chiến trường Namek: 200 Salza (#111)/Neiz (#112) -> 200 Dore (#113)/Glacius (#114)
                    if (st == 1 && killer.mapId == 71 && (tpl == 111 || tpl == 112)) { advanceMultiStepKill(killer, 200, 2, "Đã đủ 200 Salza / Neiz! Tiếp tục tiêu diệt 200 Dore / Glacius tại #71."); return; }
                    if (st == 2 && killer.mapId == 71 && (tpl == 113 || tpl == 114)) { advanceMultiStepKill(killer, 200, 3, "Đã càn quét Chiến trường Namek! Báo cáo Neiru (#3) để khiêu chiến Fide."); return; }
                    return;
                // Sa mạc Manta (#33 -> #29 -> #30 -> #31 -> #32) & Vực U Linh (#44..#48)
                case 29:
                    if (st == 1 && (killer.mapId == 33 || killer.mapId == 29) && tpl != 20 && tpl != 95) { advanceMultiStepKill(killer, 200, 2, "Đã đủ 200 quái Sa mạc đầu! Tiến sang #30..#32 diệt 200 quái tiếp theo."); return; }
                    if (st == 2 && (killer.mapId >= 30 && killer.mapId <= 32) && tpl != 20 && tpl != 95) { advanceMultiStepKill(killer, 200, 3, "Đã băng qua Sa mạc Manta! Báo cáo Trunks Tương Lai (#20 TP Phía Tây)."); return; }
                    return;
                case 30:
                    if (st == 1 && (killer.mapId >= 44 && killer.mapId <= 46) && tpl != 20 && tpl != 95) { advanceMultiStepKill(killer, 200, 2, "Đã vượt vùng sương mù! Tiến vào Vực u linh (#47/#48) diệt 200 quái."); return; }
                    if (st == 2 && (killer.mapId == 47 || killer.mapId == 48) && tpl != 20 && tpl != 95) { advanceMultiStepKill(killer, 200, 3, "Đã đột kích Vực U Linh! Báo cáo Trunks Tương Lai (#20 TP Phía Tây) để khiêu chiến Xên."); return; }
                    return;
                // Vùng Tuyết / Hành tinh Cold (#54, #52, #53, #55, #56)
                case 33:
                    if (st == 1 && killer.mapId == 54 && tpl != 20 && tpl != 95) { advanceMultiStepKill(killer, 200, 2, "Đã đủ 200 quái Làng Jingle! Tiến sang Núi băng (#52) diệt 200 quái."); return; }
                    if (st == 2 && killer.mapId == 52 && tpl != 20 && tpl != 95) { advanceMultiStepKill(killer, 200, 3, "Đã chinh phục Làng Jingle & Núi băng! Báo cáo Suno (#54)."); return; }
                    return;
                case 34:
                    if (st == 1 && killer.mapId == 53 && tpl != 20 && tpl != 95) { advanceMultiStepKill(killer, 250, 2, "Đã đủ 250 quái Rừng băng! Tiến sang #55/#56 diệt 250 quái Tuyết."); return; }
                    if (st == 2 && (killer.mapId == 55 || killer.mapId == 56) && tpl != 20 && tpl != 95) { advanceMultiStepKill(killer, 250, 3, "Đã dọn sạch vùng băng! Báo cáo Suno (#54) để đối đầu Cooler."); return; }
                    return;
            }
        }
        if (st != 1) return;

        switch (q) {
            case 4:
                if (tpl == 1 || tpl == 2 || tpl == 14) advanceKillCounter(killer, 15, null);
                break;
            case 5:
                if (tpl == 17 || tpl == 19 || tpl == 25) advanceKillCounter(killer, 20, null);
                break;
            case 9:
                if (m.variantId >= 1 || m.isWorldBoss) advanceKillCounter(killer, 1, null);
                break;
            case 10:
                if (killer.mapId == 9 || killer.mapId == 4 || killer.mapId == 14)
                    advanceKillCounter(killer, 20, null);
                break;
            case 11:
                if (killer.mapId == 10 || killer.mapId == 40 || killer.mapId == 5 || killer.mapId == 15)
                    advanceKillCounter(killer, 25, null);
                break;
            case 14:
                if (WorldRegions.isDoanhTraiMap(killer.mapId)
                        || tpl == 75 || tpl == 76 || tpl == 77 || tpl == 88 || tpl == 89 || tpl == 85
                        || tpl == 128 || tpl == 87 || tpl == 73 || tpl == 81 || tpl == 61 || tpl == 138
                        || tpl == 134 || tpl == 80 || tpl == 137 || tpl == 74 || tpl == 79 || tpl == 133 || tpl == 78)
                    advanceKillCounter(killer, 30, "Đã tiêu diệt đủ quân Độc Nhãn! Hãy báo cáo Lính canh tháp tại Rừng Karin (#19).");
                break;
            case 16:
                if (tpl == 140 || (m.bossDisplayName != null && (m.bossDisplayName.toLowerCase().contains("kuku") || m.bossDisplayName.toLowerCase().contains("kiwi"))))
                    advanceKillCounter(killer, 1, null);
                break;
            case 18:
                if (tpl == 142 || (m.bossDisplayName != null && (m.bossDisplayName.toLowerCase().contains("đầu đinh") || m.bossDisplayName.toLowerCase().contains("dodoria"))))
                    advanceKillCounter(killer, 1, null);
                break;
            case 20:
                if (tpl == 141 || (m.bossDisplayName != null && (m.bossDisplayName.toLowerCase().contains("rambo") || m.bossDisplayName.toLowerCase().contains("zarbon"))))
                    advanceKillCounter(killer, 1, null);
                break;
            case 22:
                if (tpl == 35 || (m.bossDisplayName != null && m.bossDisplayName.toLowerCase().contains("đội trưởng ginyu")))
                    advanceKillCounter(killer, 1, "Đã đánh bại Đội trưởng Ginyu cùng toàn bộ Tiểu đội Sát Thủ!");
                break;
            case 25:
                if (killer.mapId == 20 && tpl != 20 && tpl != 95 && !m.isWorldBoss)
                    advanceKillCounter(killer, 200, "Đã tiêu diệt 200 quái Thành phố phía tây! Báo cáo Trunks Tương Lai (#20) để đối đầu APK 19 & 20.");
                break;
            case 26:
                if (m.isWorldBoss && m.bossDisplayName != null && m.bossDisplayName.toLowerCase().contains("20"))
                    advanceKillCounter(killer, 1, "Đã đánh bại cặp Android APK 19 & 20!");
                break;
            case 27:
                if ((killer.mapId == 22 || killer.mapId == 21) && tpl != 20 && tpl != 95 && !m.isWorldBoss)
                    advanceKillCounter(killer, 200, "Đã dọn sạch TP Satan & TP Phía Đông! Báo cáo Trunks Tương Lai (#20) để đối đầu Pic, Poc & King Kong.");
                break;
            case 28:
                if (m.isWorldBoss && m.bossDisplayName != null && m.bossDisplayName.toLowerCase().contains("king"))
                    advanceKillCounter(killer, 1, "Đã đánh bại bộ ba Pic, Poc & King Kong!");
                break;
            case 32:
                if ((killer.mapId == 48 || killer.mapId == 35) && m.isWorldBoss && m.bossDisplayName != null && (m.bossDisplayName.toLowerCase().contains("xên") || m.bossDisplayName.toLowerCase().contains("cell")))
                    advanceKillCounter(killer, 1, "Đã chiến thắng Xên Hoàn Thiện!");
                break;
        }
    }

    /**
     * Hook for BossAiManager when a multi-phase Boss finishes a Phase (1, 2, or 3):
     * advances sequential Phase-1 -> Phase-2 -> Phase-3 quests cleanly in order!
     */
    public static void onBossPhaseDefeated(PlayerAccount killer, String bossName, int defeatedPhase) {
        if (killer == null || bossName == null) return;
        String bn = bossName.toLowerCase();
        int q = killer.mainQuestId;
        int st = killer.mainQuestStep;

        if (q == 24 && bn.contains("fide") && st == defeatedPhase && defeatedPhase >= 1 && defeatedPhase <= 3) {
            killer.mainQuestStep = defeatedPhase + 1;
            killer.mainQuestProgress = (defeatedPhase == 3) ? 1 : 0;
            PacketWriter.sendMainQuest(killer.conn, killer);
            PacketWriter.sendToast(killer.conn, defeatedPhase < 3
                ? ("Đã hạ Fide Cấp " + defeatedPhase + "! Tiếp tục tiêu diệt Fide Cấp " + (defeatedPhase + 1) + "!")
                : "Đã hạ gục Fide Cấp 3! Hãy quay về Làng Aru (#8) gặp Bulma nhận thưởng mở nhánh Thành phố!");
            killer.save();
        } else if (q == 31 && (bn.contains("xên") || bn.contains("cell")) && st == defeatedPhase && defeatedPhase >= 1 && defeatedPhase <= 3) {
            killer.mainQuestStep = defeatedPhase + 1;
            killer.mainQuestProgress = (defeatedPhase == 3) ? 1 : 0;
            PacketWriter.sendMainQuest(killer.conn, killer);
            PacketWriter.sendToast(killer.conn, defeatedPhase < 3
                ? ("Đã hạ Xên Bọ Hung Cấp " + defeatedPhase + "! Tiếp tục tiêu diệt Xên Bọ Hung Cấp " + (defeatedPhase + 1) + "!")
                : "Đã hạ gục Xên Hoàn Thiện Cấp 3! Hãy quay về Thành phố phía tây (#20) báo cáo Trunks Tương Lai!");
            killer.save();
        } else if (q == 35 && bn.contains("cooler") && st == defeatedPhase && defeatedPhase >= 1 && defeatedPhase <= 2) {
            killer.mainQuestStep = defeatedPhase + 1;
            killer.mainQuestProgress = (defeatedPhase == 2) ? 1 : 0;
            PacketWriter.sendMainQuest(killer.conn, killer);
            PacketWriter.sendToast(killer.conn, defeatedPhase == 1
                ? "Đã hạ Cooler Thường (Cấp 1)! Tiếp tục tiêu diệt Cooler Hoàn Thiện (Cấp 2)!"
                : "Đã hạ gục Cooler Hoàn Thiện! Hãy về Làng Jingle (#54) báo cáo Suno!");
            killer.save();
        }
    }

    private static void advanceMultiStepKill(PlayerAccount p, int target, int nextStep, String doneMsg) {
        p.mainQuestProgress++;
        if (p.mainQuestProgress >= target) {
            p.mainQuestStep = nextStep;
            p.mainQuestProgress = (nextStep >= 3) ? 1 : 0;
            PacketWriter.sendMainQuest(p.conn, p);
            PacketWriter.sendToast(p.conn, doneMsg);
        } else {
            PacketWriter.send(p.conn, 27, out -> {
                out.writeByte(1);
                out.writeInt(p.mainQuestProgress);
            });
        }
        p.save();
    }

    private static void advanceKillCounter(PlayerAccount p, int target, String customDoneMsg) {
        p.mainQuestProgress++;
        if (p.mainQuestProgress >= target) {
            p.mainQuestStep = 2;
            p.mainQuestProgress = 1;
            PacketWriter.sendMainQuest(p.conn, p);
            PacketWriter.sendToast(p.conn, customDoneMsg != null ? customDoneMsg : "Đã hoàn thành mục tiêu! Hãy đến gặp NPC để báo cáo nhiệm vụ.");
        } else {
            PacketWriter.send(p.conn, 27, out -> {
                out.writeByte(1);
                out.writeInt(p.mainQuestProgress);
            });
        }
        p.save();
    }

    // =========================================================
    // 4. NPC QUEST INTERACTION & REWARD DELIVERY
    // =========================================================
    public static boolean isQuestTargetNpc(PlayerAccount p, int npcId) {
        QuestView v = buildMainQuestView(p);
        return v.targetNpcId == npcId;
    }

    public static String handleQuestStepOrTurnIn(PlayerAccount p, int npcId) {
        QuestView v = buildMainQuestView(p);
        if (v.targetNpcId != npcId) return null;

        // Tutorial Q1..Q3
        if (p.mainQuestId == 1 && p.mainQuestStep == 1) {
            p.mainQuestStep = 2;
            p.mainQuestProgress = 0;
            PacketWriter.sendMainQuest(p.conn, p);
            p.save();
            return "\"Con thấy bụi cây ở đằng kia không? Đó chính là đậu thần Senzu, hãy qua đó và thu hoạch lấy vài hạt nhé\"";
        }
        if (p.mainQuestId == 1 && p.mainQuestStep == 5) {
            grantQuestRewards(p, v, 2, 1);
            return "\"Giỏi lắm! Giờ con hãy ra sân tập phía bên phải và đánh ngã 5 Người rơm để rèn luyện đòn đánh cơ bản nhé!\"";
        }
        if (p.mainQuestId == 2 && p.mainQuestStep == 2) {
            grantQuestRewards(p, v, 3, 1);
            return "\"Rất khá! Hãy mở Rương đồ ngay cạnh nhà, lấy bộ võ phục mặc lên người và cộng điểm Tiềm năng đầu tiên nhé!\"";
        }
        if (p.mainQuestId == 3 && p.mainQuestStep == 6) {
            p.gem += 25L;
            grantQuestRewards(p, v, 4, 1);
            return "\"Con đã trưởng thành thật rồi! Cổng sang " + tier1MapNameFor(p.classId) + " đã mở, hãy lên đường rèn luyện nhé!\"";
        }

        // Q6 multi-talk in Village
        if (p.mainQuestId == 6 && p.mainQuestStep == 1) {
            p.mainQuestStep = 2;
            p.mainQuestProgress = 0;
            PacketWriter.sendMainQuest(p.conn, p);
            p.save();
            return "\"Chào mừng chiến binh mới tới " + villageMapNameFor(p.classId) + "! Hãy ghé qua sân tàu vũ trụ gặp " + nName(villageShipNpcFor(p.classId)) + " nhé!\"";
        }
        if (p.mainQuestId == 6 && p.mainQuestStep == 2) {
            grantQuestRewards(p, v, 7, 1);
            return "\"Trạm tàu vũ trụ luôn sẵn sàng! Trước khi bay xa, hãy giúp dân làng thu thập 10 Thịt heo rừng nhé!\"";
        }

        // Q13 (Leo Tháp Karin & Thần Điện: Bora -> Thần mèo Karin -> Thượng đế)
        if (p.mainQuestId == 13 && p.mainQuestStep == 1) {
            p.mainQuestStep = 2;
            p.mainQuestProgress = 1;
            PacketWriter.sendMainQuest(p.conn, p);
            p.save();
            return "\"Chào chiến binh trẻ! Hãy bước vào cổng chân tháp để leo lên gặp Thần mèo Karin nhé!\"";
        }
        if (p.mainQuestId == 13 && p.mainQuestStep == 2) {
            p.mainQuestStep = 3;
            p.mainQuestProgress = 1;
            PacketWriter.sendMainQuest(p.conn, p);
            p.save();
            return "\"Meo~ Khá lắm! Hãy tiến lên Thần điện (#18) diện kiến Thượng đế ngay đi!\"";
        }
        if (p.mainQuestId == 13 && p.mainQuestStep == 3) {
            grantQuestRewards(p, v, 14, 1);
            return "\"Tốt lắm! Giờ con đã đủ sức mở Phó bản Doanh Trại Độc Nhãn tại Rừng Karin (#19) và tiến ra vũ trụ rồi!\"";
        }

        // Consume quest items for Q7, Q8, Q12
        if (p.mainQuestId == 7) p.consumeItemFromBag(180, 10);
        else if (p.mainQuestId == 8) p.consumeItemFromBag(181, 10);
        else if (p.mainQuestId == 12) p.consumeItemFromBag(177, 15);

        // Generic turn-in for Q4..Q35 (when at final report step)
        if (p.mainQuestId >= 4 && p.mainQuestId <= 35 && v.steps != null && v.curStepIdx == v.steps.length - 1 && v.progress >= v.targetCount) {
            int completedId = p.mainQuestId;
            p.gem += (completedId >= 32 ? 80L : completedId >= 24 ? 50L : completedId >= 15 ? 30L : 15L);
            grantQuestRewards(p, v, completedId + 1, 1);
            return "\"Xuất sắc lắm chiến binh " + p.name + "! Đây là phần thưởng xứng đáng cho nỗ lực của bạn. Hãy tiếp tục nhiệm vụ tiếp theo nhé!\"";
        }
        return null;
    }

    private static void grantQuestRewards(PlayerAccount p, QuestView v, int nextQuestId, int nextStepId) {
        p.gold += v.goldReward;
        p.skillPoints += (nextQuestId >= 20 ? 3 : 2);
        GameWorld.addPlayerExp(p, v.expReward);
        if (v.bonusItemId > 0 && DataMain.ITEMS.containsKey(v.bonusItemId)) {
            DataMain.ItemTemplateDef tpl = DataMain.ITEMS.get(v.bonusItemId);
            PlayerAccount.ItemInst reward = (tpl.type >= 1 && tpl.type <= 6 || tpl.type == 17)
                ? PlayerAccount.createStandardEquipItem(v.bonusItemId)
                : new PlayerAccount.ItemInst(v.bonusItemId, Math.max(1, v.bonusItemQty));
            p.addItemToBag(reward);
        }
        p.mainQuestId = nextQuestId;
        p.mainQuestStep = nextStepId;
        p.mainQuestProgress = 0;

        // If new quest is a collect quest and player already holds quest items, sync progress!
        if (p.mainQuestId == 7) p.mainQuestProgress = Math.min(10, p.countItemInBag(180));
        else if (p.mainQuestId == 8) p.mainQuestProgress = Math.min(10, p.countItemInBag(181));
        else if (p.mainQuestId == 12) p.mainQuestProgress = Math.min(15, p.countItemInBag(177));

        PacketWriter.sendCurrencies(p.conn, p);
        PacketWriter.sendBagItems(p.conn, p);
        PacketWriter.sendItemShortcuts(p.conn, p);
        PacketWriter.sendSkillPoints(p.conn, p);
        PacketWriter.sendMainQuest(p.conn, p);
        PacketWriter.sendToast(p.conn, "Hoàn thành nhiệm vụ: +" + v.goldReward + " Vàng, +" + v.expReward + " EXP!");
        p.save();
    }

    // =========================================================
    // 5. 5 DAILY QUESTS (cmd=48) & ACTIVITY POINTS
    // =========================================================
    public static void ensureDailyReset(PlayerAccount p) {
        long today = LocalDate.now().toEpochDay();
        if (p.dailyQuestEpochDay != today) {
            p.dailyQuestEpochDay = today;
            Arrays.fill(p.dailyProgress, 0);
            Arrays.fill(p.dailyClaimed, false);
        }
    }

    public static void sendDailyQuests(Connection conn, PlayerAccount p) {
        ensureDailyReset(p);
        PacketWriter.send(conn, 48, out -> {
            out.writeByte(0);
            out.writeByte(DAILY_DEFS.length);
            for (int i = 0; i < DAILY_DEFS.length; i++) {
                DailyDef d = DAILY_DEFS[i];
                int prog = Math.min(d.targetCount, p.dailyProgress[i]);
                out.writeByte(d.id);
                out.writeUTF(d.title);
                out.writeUTF(d.hint); // Client ard.java automatically prepends "Gợi ý: "!
                out.writeInt(d.targetCount);
                out.writeInt(prog);
                out.writeByte(3); // Grants all 3 displayed rewards on completion!
                out.writeByte(3);
                PacketWriter.writeItem(out, new PlayerAccount.ItemInst(173, (int) Math.min(Integer.MAX_VALUE, d.goldReward)));
                PacketWriter.writeItem(out, new PlayerAccount.ItemInst(257, (int) Math.min(Integer.MAX_VALUE, d.expReward)));
                PacketWriter.writeItem(out, new PlayerAccount.ItemInst(d.rewardItemId, d.rewardItemQty));
            }
        });
    }

    public static void incrementDaily(PlayerAccount p, int idx, int delta) {
        if (idx < 0 || idx >= DAILY_DEFS.length || delta <= 0) return;
        ensureDailyReset(p);
        if (p.dailyClaimed[idx]) return;

        DailyDef d = DAILY_DEFS[idx];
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
            if (DataMain.ITEMS.containsKey(d.rewardItemId)) {
                p.addItemToBag(new PlayerAccount.ItemInst(d.rewardItemId, d.rewardItemQty));
            }
            PacketWriter.sendCurrencies(p.conn, p);
            PacketWriter.sendBagItems(p.conn, p);
            PacketWriter.sendFullMyPlayerRefresh(p.conn, p);
            PacketWriter.sendToast(p.conn, "Hoàn thành NV Hàng Ngày [" + d.title + "]!");
            p.save();
        }
    }
}
