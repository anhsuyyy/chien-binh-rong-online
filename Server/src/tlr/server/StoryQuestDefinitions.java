package tlr.server;

import static tlr.server.QuestManager.*;
import static tlr.server.StoryQuestLateDefinitions.*;

/**
 * Định nghĩa Nhiệm Vụ Chính Tuyến 1..25 (Chương 1..3 · Không ràng buộc Level / Không Tinh Anh / Không Thủ Lĩnh).
 */
public final class StoryQuestDefinitions {
    private StoryQuestDefinitions() {}

    public static QuestView buildMainQuestView(PlayerAccount p) {
        QuestView v = new QuestView();
        if (!FeatureFlags.ENABLE_STORY_QUESTS) {
            v.qId = 1;
            v.stepId = 1;
            v.title = "";
            v.desc = "Chưa có nhiệm vụ";
            v.steps = new String[][]{{"Chưa có nhiệm vụ", ""}};
            v.targetCount = 1;
            v.progress = 1;
            v.targetNpcId = -1;
            v.targetMapId = -1;
            return v;
        }
        v.qId = Math.max(1, Math.min(43, p.mainQuestId));
        v.stepId = Math.max(1, p.mainQuestStep);
        if (v.qId <= 3) buildTutorialQuest(v, p);
        else if (v.qId <= 25) buildChapter1To3Quest(v, p);
        else StoryQuestLateDefinitions.buildLateQuest(v, p);
        return v;
    }

    private static void buildTutorialQuest(QuestView v, PlayerAccount p) {
        int elderNpc = elderNpcFor(p.classId), treeNpc = treeNpcFor(p.classId), homeMap = WorldConfig.homeMapForClass(p.classId);
        String elderInline = elderNameFor(p.classId).replace("Ông ", "ông ");
        String homeLower = homeMapNameFor(p.classId).replace("Núi ", "núi ");

        if (v.qId == 1) {
            v.title = "Một Khởi Đầu Mới";
            v.desc = "Gặp gỡ " + elderInline + ", thu hoạch đậu thần Senzu và học cách sử dụng để hồi phục.";
            v.steps = new String[][]{
                {"Nói chuyện với " + elderInline, "Tìm " + elderInline + " tại " + homeLower + " để nói chuyện"},
                {"Thu hoạch đậu thần", "Nhấn vào cây đậu thần bên cạnh " + elderInline + " để thu hoạch"},
                {"Gán đậu thần vào ô phím tắt", "Mở Hành trang, chọn Đậu thần và gán vào ô phím tắt"},
                {"Sử dụng đậu thần", "Nhấn ô Đậu thần hoặc phím Space để hồi phục HP và KI"},
                {"Báo cáo với " + elderInline, "Quay lại nói chuyện với " + elderInline + " để hoàn thành"}
            };
            v.curStepIdx = Math.max(0, Math.min(4, v.stepId - 1));
            v.targetCount = 1;
            v.progress = (v.stepId == 5) ? 1 : 0;
            v.goldReward = 100_000;
            v.expReward = 2_000;
            if (v.stepId == 1 || v.stepId == 5) { v.targetNpcId = elderNpc; v.targetMapId = homeMap; }
            else if (v.stepId == 2) { v.targetNpcId = treeNpc; v.targetMapId = homeMap; }
        } else if (v.qId == 2) {
            v.title = "Bài Tập Đầu Tiên";
            v.desc = "Rèn luyện kỹ năng chiến đấu cơ bản bằng cách đánh bại Người rơm ở sân tập phía Đông.";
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
        } else {
            v.title = "Hành Trang Chiến Binh";
            v.desc = "Nhận võ phục tân thủ trong Rương đồ tại nhà và nâng cấp điểm Tiềm năng đầu tiên.";
            v.steps = new String[][]{
                {"Mở Rương đồ", "Nhấn vào Rương đồ bên cạnh nhà để kiểm tra vật phẩm"},
                {"Lấy trang bị từ Rương đồ", "Chuyển võ phục tân thủ từ Rương đồ sang Hành trang"},
                {"Mặc Áo tân thủ", "Mở Hành trang, chọn Áo tân thủ và nhấn Sử dụng"},
                {"Cộng điểm Tiềm năng", "Mở mục Kỹ năng và nâng cấp 1 điểm Tiềm năng bất kỳ"},
                {"Báo cáo với " + elderInline, "Quay lại gặp " + elderInline + " để mở cổng ra ngoài"}
            };
            v.curStepIdx = (v.stepId == 6) ? 4 : Math.max(0, Math.min(3, v.stepId - 1));
            v.targetCount = 1;
            v.progress = (v.stepId == 6) ? 1 : 0;
            v.goldReward = 200_000;
            v.expReward = 6_000;
            if (v.stepId == 1) { v.targetNpcId = 23; v.targetMapId = homeMap; }
            else if (v.stepId == 6) { v.targetNpcId = elderNpc; v.targetMapId = homeMap; }
        }
    }

    private static void buildChapter1To3Quest(QuestView v, PlayerAccount p) {
        int elderNpc = elderNpcFor(p.classId), homeMap = WorldConfig.homeMapForClass(p.classId), vilMap = villageMapFor(p.classId);
        int shipMap = FeatureFlags.ENABLE_HUB_MAPS ? HubWorldManager.spaceportMapForClass(p.classId) : vilMap;
        int shopNpc = villageShopNpcFor(p.classId), shipNpc = villageShipNpcFor(p.classId);
        String elderName = elderNameFor(p.classId), homeName = homeMapNameFor(p.classId), t1Name = tier1MapNameFor(p.classId);
        String vilName = villageMapNameFor(p.classId), shipMapName = FeatureFlags.ENABLE_HUB_MAPS ? HubWorldManager.spaceportNameForClass(p.classId) : vilName;
        String shopName = nName(shopNpc), shipName = nName(shipNpc);
        int neiruMap = FeatureFlags.ENABLE_HUB_MAPS ? HubWorldManager.MAP_SPACEPORT_NAMEK : 3;
        int futureHubMap = FeatureFlags.ENABLE_HUB_MAPS ? HubWorldManager.MAP_FUTURE_HUB : 20;
        String neiru = FeatureFlags.ENABLE_HUB_MAPS ? "Neiru tại Trạm tàu Namếc" : "Neiru tại Làng Neiru", trunks = "Trunks Tương Lai";

        switch (v.qId) {
            case 4: {
                String m = WorldConfig.isXaydaClass(p.classId) ? "Khỉ Saiyan" : WorldConfig.isNamekClass(p.classId) ? "Frogu" : "Giran";
                setupKillOrCollect(v, p, "Bước Ra Thung Lũng", "Tiến sang " + t1Name + " tiêu diệt 15 " + m + ".",
                    "Tiêu diệt 15 " + m, "Qua cổng phải " + homeName + " sang " + t1Name + " đánh 15 " + m, 15, elderNpc, homeMap, elderName, 250_000, 9_000, 193, 10);
                return;
            }
            case 5: {
                String m = WorldConfig.isXaydaClass(p.classId) ? "Bọ cạp đất" : WorldConfig.isNamekClass(p.classId) ? "Cá sấu Namek" : "Hổ răng kiếm";
                setupKillOrCollect(v, p, "Mối Đe Dọa Hoang Dã", "Quét sạch 20 " + m + " ở phía Đông " + t1Name + " để vào " + vilName + ".",
                    "Tiêu diệt 20 " + m, "Đi về phía Đông " + t1Name + " hạ 20 " + m, 20, elderNpc, homeMap, elderName, 350_000, 14_000, 207, 1);
                return;
            }
            case 6:
                v.title = "Thăm Làng Chính";
                v.desc = "Đến " + vilName + " làm quen thương nhân trang bị rồi vào " + shipMapName + " gặp kỹ sư trạm tàu vũ trụ.";
                v.steps = new String[][]{{"Gặp " + shopName, "Tìm " + shopName + " tại " + vilName + " để trò chuyện"},
                    {"Gặp " + shipName, "Vào " + shipMapName + " gặp " + shipName}};
                v.curStepIdx = (v.stepId <= 1) ? 0 : 1;
                v.targetCount = 1;
                v.progress = 1;
                v.goldReward = 300_000;
                v.expReward = 15_000;
                v.targetNpcId = (v.stepId <= 1) ? shopNpc : shipNpc;
                v.targetMapId = (v.stepId <= 1) ? vilMap : shipMap;
                return;
            case 7: {
                String m1 = WorldConfig.isXaydaClass(p.classId) ? "Linh cẩu Saiyan" : WorldConfig.isNamekClass(p.classId) ? "Heo rừng Namek" : "Heo Tím";
                String m2 = WorldConfig.isXaydaClass(p.classId) ? "Rồng 2 sừng" : WorldConfig.isNamekClass(p.classId) ? "Thằn lằn da xanh" : "Diều hâu";
                setupDualMobFarmQuest(v, p, "Lương Thực và Bầu Trời",
                    "Thu thập 10 Thịt heo rừng và 10 Lông vũ tại " + vilName + " rồi giao cho " + shipName + " tại " + shipMapName + ".",
                    "Thu thập 10 Thịt heo rừng", "Đánh " + m1 + " tại " + vilName + " nhặt đủ 10 Thịt heo rừng", 10,
                    "Thu thập 10 Lông vũ", "Bay lên tại " + vilName + ", đánh " + m2 + " nhặt đủ 10 Lông vũ", 10,
                    shipNpc, shipMap, shipName, 650_000, 40_000, 224, 5);
                return;
            }
            case 8: {
                String outer = WorldConfig.isXaydaClass(p.classId) ? "Thảo nguyên hoặc Đồng bằng Zita"
                    : WorldConfig.isNamekClass(p.classId) ? "Đảo Guru hoặc Nam Guru" : "Thác nước hoặc Sông Naoki";
                int reward8 = FeatureFlags.STRICT_4_EQUIP_SLOTS ? 204 : 248;
                setupDualMobFarmQuest(v, p, "Hành Trình Đảo Kame",
                    "Tiêu diệt 25 quái tại " + outer + ", rồi thu thập 15 Vỏ ốc anh vũ tại Sông Naoki mang sang Đảo Kame tặng Quy lão Kame.",
                    "Tiêu diệt 25 quái ngoại ô", "Diệt 25 quái vật tại " + outer, 25,
                    "Thu thập 15 Vỏ ốc anh vũ", "Tới Sông Naoki đánh Ốc mượn hồn nhặt đủ 15 Vỏ ốc anh vũ rồi mang sang Đảo Kame", 15,
                    7, 28, "Quy lão Kame tại Đảo Kame", 1_500_000, 120_000, reward8, 1);
                return;
            }
            case 9:
                if (FeatureFlags.ENABLE_PRIVATE_DUEL_BOSS) {
                    setupSequentialPhaseQuest(v, p, "Sát Thủ Tàu Pảy Pảy",
                        "Gặp Bora tại Thánh địa Karin, leo Tháp Karin hỏi thăm Thần mèo Karin rồi quay xuống khiêu chiến 1v1 hạ Tàu Pảy Pảy.",
                        new String[][]{
                            {"Gặp Bora tại Thánh địa Karin", "Tiến vào Thánh địa Karin trò chuyện với Bora"},
                            {"Gặp Thần mèo Karin", "Leo lên Tháp Karin gặp Thần mèo Karin"},
                            {"Khiêu chiến hạ Tàu Pảy Pảy", "Quay xuống gặp Bora bấm Khiêu chiến Tàu Pảy Pảy và đánh bại hắn"},
                            {"Báo cáo Bora tại Thánh địa Karin", "Nói chuyện lại với Bora để nhận thưởng"}
                        }, 14, 16, 1_800_000, 160_000, 237, 2);
                    if (v.stepId == 1) { v.targetNpcId = 14; v.targetMapId = 16; v.progress = 1; }
                    else if (v.stepId == 2) { v.targetNpcId = 16; v.targetMapId = 17; v.progress = 1; }
                } else {
                    setupSequentialPhaseQuest(v, p, "Thử Thách Thánh Địa Karin",
                        "Gặp Bora tại Thánh địa Karin, leo Tháp Karin gặp Thần mèo Karin rồi diệt 25 quái Thánh địa Karin.",
                        new String[][]{
                            {"Gặp Bora tại Thánh địa Karin", "Tiến vào Thánh địa Karin trò chuyện với Bora"},
                            {"Gặp Thần mèo Karin", "Leo lên Tháp Karin gặp Thần mèo Karin"},
                            {"Tiêu diệt 25 quái Thánh địa Karin", "Quay xuống Thánh địa Karin tiêu diệt 25 quái vật"},
                            {"Báo cáo Bora tại Thánh địa Karin", "Nói chuyện lại với Bora để nhận thưởng"}
                        }, 14, 16, 1_800_000, 160_000, 237, 2);
                    if (v.stepId == 1) { v.targetNpcId = 14; v.targetMapId = 16; v.progress = 1; }
                    else if (v.stepId == 2) { v.targetNpcId = 16; v.targetMapId = 17; v.progress = 1; }
                    else if (v.stepId == 3) { v.targetCount = 25; v.progress = Math.min(25, p.mainQuestProgress); }
                }
                return;
            case 10:
                if (FeatureFlags.ENABLE_PRIVATE_DUEL_BOSS) {
                    setupSequentialPhaseQuest(v, p, "Khách Không Mời Từ Vũ Trụ",
                        "Lên Thần điện diện kiến Thượng đế, khiêu chiến 1v1 đánh bại Raditz rồi báo cáo lại Thượng đế.",
                        new String[][]{
                            {"Diện kiến Thượng đế", "Lên Thần điện nói chuyện với Thượng đế"},
                            {"Khiêu chiến hạ Raditz", "Bấm Khiêu chiến Raditz tại Thượng đế và đánh bại hắn"},
                            {"Báo cáo Thượng đế tại Thần điện", "Nói chuyện lại với Thượng đế để hoàn thành"}
                        }, 18, 18, 2_400_000, 240_000, 204, 1);
                    if (v.stepId == 1) { v.targetNpcId = 18; v.targetMapId = 18; v.progress = 1; }
                } else {
                    setupSequentialPhaseQuest(v, p, "Khảo Nghiệm Thần Điện",
                        "Lên Thần điện gặp Thượng đế rồi xuống Rừng Karin tiêu diệt 25 quái vật.",
                        new String[][]{
                            {"Diện kiến Thượng đế", "Lên Thần điện nói chuyện với Thượng đế"},
                            {"Tiêu diệt 25 quái Rừng Karin", "Xuống Rừng Karin tiêu diệt 25 quái vật"},
                            {"Báo cáo Thượng đế tại Thần điện", "Quay lên Thần điện báo cáo Thượng đế"}
                        }, 18, 18, 2_400_000, 240_000, 204, 1);
                    if (v.stepId == 1) { v.targetNpcId = 18; v.targetMapId = 18; v.progress = 1; }
                    else if (v.stepId == 2) { v.targetCount = 25; v.progress = Math.min(25, p.mainQuestProgress); }
                }
                return;
            case 11:
                setupKillOrCollect(v, p, "Tín Hiệu Cầu Cứu Từ Namek",
                    "Tiêu diệt 30 quái vật tại Rừng Karin rồi bay tới Làng Neiru gặp Neiru mở đường ra Chiến trường Fide.",
                    "Tiêu diệt 30 quái Rừng Karin", "Xuống Rừng Karin đánh 30 quái vật", 30,
                    12, neiruMap, neiru, 3_200_000, 340_000, 204, 1);
                return;
            case 12:
                setupDualMobFarmQuest(v, p, "Đổ Bộ Cao Nguyên Nazin",
                    "Từ Thị trấn Neiru sang Cao nguyên Nazin diệt 80 Soldier và 100 Blueberry rồi báo cáo Neiru.",
                    "Tiêu diệt 80 Soldier", "Đánh 80 Soldier tại Cao nguyên Nazin", 80,
                    "Tiêu diệt 100 Blueberry", "Đánh 100 Blueberry tại Cao nguyên Nazin hoặc Đỉnh núi mờ sương", 100,
                    12, neiruMap, neiru, 4_000_000, 480_000, 102, 4);
                return;
            case 13:
                if (FeatureFlags.ENABLE_WORLD_BOSSES) {
                    setupSequentialPhaseQuest(v, p, "Tìm Diệt Đệ Tử Fide",
                        "Truy quét Chiến trường Fide đánh bại lần lượt Kuku, Mập Đầu Đinh và Rambo rồi báo cáo Neiru.",
                        new String[][]{
                            {"Hạ Boss Kuku", "Tìm và đánh bại Kuku tại Chiến trường Fide"},
                            {"Hạ Boss Mập Đầu Đinh", "Tìm và đánh bại Mập Đầu Đinh tại Chiến trường Fide"},
                            {"Hạ Boss Rambo", "Tìm và đánh bại Rambo tại Chiến trường Fide"},
                            {"Báo cáo " + neiru, "Quay về báo cáo " + neiru}
                        }, 12, neiruMap, 6_000_000, 800_000, 207, 2);
                } else {
                    setupKillOrCollect(v, p, "Truy Quét Chiến Trường Fide",
                        "Tiêu diệt 60 quái vật tại Chiến trường Fide rồi báo cáo Neiru.",
                        "Tiêu diệt 60 quái Chiến trường Fide", "Đánh 60 quái tại Cao nguyên Nazin, Đỉnh núi mờ sương hoặc Dốc ba tầng", 60,
                        12, neiruMap, neiru, 6_000_000, 800_000, 207, 2);
                }
                return;
            case 14:
                setupDualMobFarmQuest(v, p, "Xuyên Thủng Phòng Tuyến Namek",
                    "Quét sạch 130 Raspberry tại Dốc ba tầng và 160 Nabana hoặc Lính đầu trọc tại Núi Maima rồi báo cáo Neiru.",
                    "Tiêu diệt 130 Raspberry", "Đánh 130 Raspberry tại Dốc ba tầng", 130,
                    "Tiêu diệt 160 Nabana hoặc Lính đầu trọc", "Đánh 160 Nabana, Lính đầu trọc hoặc Quỷ đầu to tại Núi Maima", 160,
                    12, neiruMap, neiru, 7_500_000, 1_100_000, 102, 5);
                return;
            case 15:
                if (FeatureFlags.ENABLE_WORLD_BOSSES) {
                    setupSequentialPhaseQuest(v, p, "Tiểu Đội Sát Thủ Ginyu",
                        "Đánh bại lần lượt 5 thành viên Tiểu đội Sát Thủ Ginyu tại Chiến trường Fide rồi báo cáo Neiru.",
                        new String[][]{
                            {"Hạ Số 4 Guldo", "Tìm và hạ Số 4 Guldo tại Chiến trường Fide"},
                            {"Hạ Số 3 Recoome", "Tiếp tục hạ Số 3 Recoome"},
                            {"Hạ Số 2 Burter", "Tiếp tục hạ Số 2 Burter"},
                            {"Hạ Số 1 Jeice", "Tiếp tục hạ Số 1 Jeice"},
                            {"Hạ Đội Trưởng Ginyu", "Hạ gục Đội Trưởng Ginyu để kết thúc tiểu đội"},
                            {"Báo cáo " + neiru, "Quay về báo cáo " + neiru}
                        }, 12, neiruMap, 10_500_000, 1_600_000, 205, 1);
                } else {
                    setupKillOrCollect(v, p, "Phá Vòng Vây Fide",
                        "Tiêu diệt 120 quái vật tại Dốc ba tầng, Núi Maima hoặc Thung lũng Namek rồi báo cáo Neiru.",
                        "Tiêu diệt 120 quái vùng sâu Fide", "Đánh 120 quái tại Dốc ba tầng, Núi Maima hoặc Thung lũng Namek", 120,
                        12, neiruMap, neiru, 10_500_000, 1_600_000, 205, 1);
                }
                return;
            case 16:
                setupKillOrCollect(v, p, "Tiến Vào Thung Lũng Namek",
                    "Tiến vào Thung lũng Namek tiêu diệt 180 Lính đầu trọc, Lính tai dài hoặc Lính vũ trụ rồi báo cáo Neiru.",
                    "Tiêu diệt 180 lính Fide Thung lũng Namek", "Đánh 180 Lính đầu trọc, Lính tai dài, Lính vũ trụ hoặc Dơi da xanh tại Thung lũng Namek", 180,
                    12, neiruMap, neiru, 11_500_000, 1_850_000, 102, 5);
                return;
            case 17:
                setupDualMobFarmQuest(v, p, "Càn Quét Chiến Trường Namek",
                    "Vào Chiến trường Namek diệt 200 Salza hoặc Neiz và 200 Dore hoặc Glacius rồi báo cáo Neiru.",
                    "Tiêu diệt 200 Salza hoặc Neiz", "Đánh 200 Salza hoặc Neiz tại Chiến trường Namek", 200,
                    "Tiêu diệt 200 Dore hoặc Glacius", "Đánh 200 Dore hoặc Glacius tại Chiến trường Namek", 200,
                    12, neiruMap, neiru, 13_000_000, 2_100_000, 102, 6);
                return;
            case 18:
                if (FeatureFlags.ENABLE_WORLD_BOSSES) {
                    setupSequentialPhaseQuest(v, p, "Quyết Chiến Fide Đại Đế",
                        "Vào Chiến trường Namek đánh bại lần lượt Fide Cấp 1, Cấp 2, Cấp 3 rồi về Làng Aru báo Bulma mở cổng Tương Lai.",
                        new String[][]{
                            {"Tiêu diệt Fide Cấp 1", "Đến Chiến trường Namek hạ gục Fide Cấp 1"},
                            {"Tiêu diệt Fide Cấp 2", "Tiếp tục hạ gục Fide Cấp 2 tại Chiến trường Namek"},
                            {"Tiêu diệt Fide Cấp 3", "Hạ gục Fide Cấp 3 tại Chiến trường Namek"},
                            {"Báo cáo Bulma tại Làng Aru", "Về Làng Aru gặp Bulma mở cổng Tương Lai và Sa mạc Manta"}
                        }, 4, 8, 16_000_000, 2_600_000, 205, 1);
                } else {
                    setupKillOrCollect(v, p, "Giải Phóng Chiến Trường Namek",
                        "Tiêu diệt 250 quái tại Chiến trường Namek rồi về Làng Aru báo cáo Bulma.",
                        "Tiêu diệt 250 quái Chiến trường Namek", "Đánh 250 quái tại Chiến trường Namek", 250,
                        4, 8, "Bulma tại Làng Aru", 16_000_000, 2_600_000, 205, 1);
                }
                return;
            case 19:
                setupKillOrCollect(v, p, "Bước Qua Cánh Cổng Tương Lai",
                    "Gặp Trunks Tương Lai tại Làng Aru sang Thành phố phía tây, diệt 250 Renkon hoặc Bokka rồi báo Trunks Tương Lai.",
                    "Tiêu diệt 250 quái Thành phố phía tây", "Qua Trunks sang Thành phố phía tây đánh 250 Renkon hoặc Bokka", 250,
                    41, futureHubMap, trunks, 18_500_000, 3_300_000, 102, 6);
                return;
            case 20:
                if (FeatureFlags.ENABLE_WORLD_BOSSES) {
                    setupSequentialPhaseQuest(v, p, "Cặp Đôi Hấp Thụ Năng Lượng",
                        "Đánh bại lần lượt APK 19 và APK 20 tại Thành phố phía tây rồi báo cáo Trunks Tương Lai.",
                        new String[][]{
                            {"Hạ Boss APK 19", "Đánh bại APK 19 tại Thành phố phía tây"},
                            {"Hạ Boss APK 20", "Tiếp tục đánh bại APK 20 tại Thành phố phía tây"},
                            {"Báo cáo " + trunks, "Gặp Trunks Tương Lai để báo cáo"}
                        }, 41, futureHubMap, 22_000_000, 4_200_000, 207, 2);
                } else {
                    setupKillOrCollect(v, p, "Bảo Vệ Thành Phố Phía Tây",
                        "Tiêu diệt 250 quái tại Thành phố phía tây rồi báo cáo Trunks Tương Lai.",
                        "Tiêu diệt 250 quái Thành phố phía tây", "Đánh 250 quái tại Thành phố phía tây", 250,
                        41, futureHubMap, trunks, 22_000_000, 4_200_000, 207, 2);
                }
                return;
            case 21:
                setupKillOrCollect(v, p, "Giải Phóng Thành Phố Satan",
                    "Tiến sang Thành phố Satan tiêu diệt 300 Bokka hoặc Kabocha rồi báo cáo Trunks Tương Lai.",
                    "Tiêu diệt 300 quái Thành phố Satan", "Đánh 300 Bokka hoặc Kabocha tại Thành phố Satan", 300,
                    41, futureHubMap, trunks, 24_000_000, 4_700_000, 102, 7);
                return;
            case 22:
                setupKillOrCollect(v, p, "Tiến Quân Thành Phố Phía Đông",
                    "Tiến sang Thành phố phía đông tiêu diệt 350 Kabocha hoặc Chibana rồi báo cáo Trunks Tương Lai.",
                    "Tiêu diệt 350 quái Thành phố phía đông", "Đánh 350 Kabocha hoặc Chibana tại Thành phố phía đông", 350,
                    41, futureHubMap, trunks, 26_500_000, 5_200_000, 102, 7);
                return;
            case 23:
                if (FeatureFlags.ENABLE_WORLD_BOSSES) {
                    setupSequentialPhaseQuest(v, p, "Bộ Ba Người Máy Sát Thủ",
                        "Hạ gục lần lượt Pic, Poc và King Kong tại Thành phố phía đông rồi báo cáo Trunks Tương Lai.",
                        new String[][]{
                            {"Hạ Boss Pic", "Đánh bại Pic tại Thành phố phía đông"},
                            {"Hạ Boss Poc", "Tiếp tục đánh bại Poc tại Thành phố phía đông"},
                            {"Hạ Boss King Kong", "Hạ gục King Kong tại Thành phố phía đông"},
                            {"Báo cáo " + trunks, "Quay gặp Trunks Tương Lai để báo cáo"}
                        }, 41, futureHubMap, 30_000_000, 6_000_000, 205, 1);
                } else {
                    setupKillOrCollect(v, p, "Giải Phóng Thành Phố Phía Đông",
                        "Tiêu diệt 350 quái tại Thành phố phía đông rồi báo cáo Trunks Tương Lai.",
                        "Tiêu diệt 350 quái Thành phố phía đông", "Đánh 350 quái tại Thành phố phía đông", 350,
                        41, futureHubMap, trunks, 30_000_000, 6_000_000, 205, 1);
                }
                return;
            case 24:
                setupDualMobFarmQuest(v, p, "Vượt Sa Mạc Manta Đợt 1",
                    "Tiêu diệt 400 quái tại Thung lũng cát và 400 quái tại Sa mạc quỷ rồi báo cáo Trunks Tương Lai.",
                    "Tiêu diệt 400 quái Thung lũng cát", "Đánh 400 quái tại Thung lũng cát", 400,
                    "Tiêu diệt 400 quái Sa mạc quỷ", "Tiến sang Sa mạc quỷ đánh 400 quái", 400,
                    41, futureHubMap, trunks, 33_000_000, 6_600_000, 102, 7);
                return;
            default:
                setupDualMobFarmQuest(v, p, "Bí Ẩn Cỗ Máy Thời Gian",
                    "Tiêu diệt 450 quái tại Thị trấn Manta hoặc Ốc đảo và 450 quái tại Làng cát rồi báo Trunks nhận Máy dò Capsule.",
                    "Tiêu diệt 450 quái Manta hoặc Ốc đảo", "Đánh 450 quái tại Thị trấn Manta hoặc Ốc đảo", 450,
                    "Tiêu diệt 450 quái Làng cát", "Tiến tới Làng cát đánh 450 quái", 450,
                    41, futureHubMap, trunks, 36_000_000, 7_200_000, MysteryCapsuleManager.ITEM_CAPSULE_DETECTOR, 3);
        }
    }
}
