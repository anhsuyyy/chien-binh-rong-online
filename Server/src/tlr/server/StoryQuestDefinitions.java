package tlr.server;

import static tlr.server.QuestManager.*;

/**
 * Định nghĩa 36 Nhiệm Vụ Chính Tuyến chuẩn NRO (văn phong tối giản, thích ứng theo FeatureFlags).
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
        v.qId = Math.max(1, Math.min(36, p.mainQuestId));
        v.stepId = Math.max(1, p.mainQuestStep);
        if (v.qId <= 3) buildTutorialQuest(v, p);
        else if (v.qId <= 24) buildEarlyAndFideQuest(v, p);
        else buildCityToEndgameQuest(v, p);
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

    private static void buildEarlyAndFideQuest(QuestView v, PlayerAccount p) {
        int elderNpc = elderNpcFor(p.classId), homeMap = WorldConfig.homeMapForClass(p.classId), vilMap = villageMapFor(p.classId);
        int shopNpc = villageShopNpcFor(p.classId), shipNpc = villageShipNpcFor(p.classId), leadNpc = villageLeaderNpcFor(p.classId);
        String elderName = elderNameFor(p.classId), homeName = homeMapNameFor(p.classId), t1Name = tier1MapNameFor(p.classId);
        String vilName = villageMapNameFor(p.classId), shopName = nName(shopNpc), shipName = nName(shipNpc), leadName = nName(leadNpc);
        String neiru = "Neiru tại Làng Neiru";

        switch (v.qId) {
            case 4: {
                String m = WorldConfig.isXaydaClass(p.classId) ? "Khỉ Saiyan" : WorldConfig.isNamekClass(p.classId) ? "Cymbal" : "Giran";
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
                v.desc = "Đến " + vilName + " làm quen với thương nhân trang bị và kỹ sư trạm tàu vũ trụ.";
                v.steps = new String[][]{{"Gặp " + shopName, "Tìm " + shopName + " tại " + vilName + " để trò chuyện"},
                    {"Gặp " + shipName, "Đến sân đỗ tàu vũ trụ tại " + vilName + " gặp " + shipName}};
                v.curStepIdx = (v.stepId <= 1) ? 0 : 1;
                v.targetCount = 1;
                v.goldReward = 300_000;
                v.expReward = 15_000;
                v.targetNpcId = (v.stepId <= 1) ? shopNpc : shipNpc;
                v.targetMapId = vilMap;
                return;
            case 7: {
                String m = WorldConfig.isXaydaClass(p.classId) ? "Linh cẩu Saiyan" : WorldConfig.isNamekClass(p.classId) ? "Heo rừng Namek" : "Heo Tím";
                setupKillOrCollect(v, p, "Dự Trữ Lương Thực", "Săn " + m + " tại " + vilName + " thu thập 10 Thịt heo rừng đem về cho " + shopName + ".",
                    "Thu thập 10 Thịt heo rừng", "Đánh " + m + " tại " + vilName + " nhặt đủ 10 Thịt heo rừng", 10, shopNpc, vilMap, shopName, 450_000, 24_000, 224, 5);
                return;
            }
            case 8: {
                String m = WorldConfig.isXaydaClass(p.classId) ? "Rồng 2 sừng" : WorldConfig.isNamekClass(p.classId) ? "Thằn lằn da xanh" : "Diều hâu";
                setupKillOrCollect(v, p, "Chinh Phục Bầu Trời", "Bay lên không trung tại " + vilName + " đánh " + m + " thu thập 10 Lông vũ.",
                    "Thu thập 10 Lông vũ", "Bay lên tại " + vilName + ", đánh " + m + " nhặt 10 Lông vũ", 10, shipNpc, vilMap, shipName, 550_000, 32_000, 102, 2);
                return;
            }
            case 9:
                setupKillOrCollect(v, p, "Đối Đầu Tinh Anh", "Hạ 1 quái Tinh Anh hoặc Thủ Lĩnh vùng Làng để mở khóa du hành liên vùng.",
                    "Hạ 1 Tinh Anh hoặc Thủ Lĩnh", "Tìm quái Tinh Anh hoặc Thủ Lĩnh để tiêu diệt", 1, leadNpc, vilMap, leadName, 800_000, 50_000, 207, 1);
                return;
            case 10: {
                String r = WorldConfig.isXaydaClass(p.classId) ? "Thảo nguyên Zita" : WorldConfig.isNamekClass(p.classId) ? "Đảo Guru" : "Thác nước Naoki";
                setupKillOrCollect(v, p, "Luyện Cấp Ngoại Ô", "Tiến sang " + r + " tiêu diệt 25 quái vật để tăng cấp.",
                    "Tiêu diệt 25 quái " + r, "Luyện cấp và tiêu diệt 25 quái tại " + r, 25, shopNpc, vilMap, shopName, 900_000, 65_000, 145, 2);
                return;
            }
            case 11: {
                String r = WorldConfig.isXaydaClass(p.classId) ? "Đồng bằng Zita" : WorldConfig.isNamekClass(p.classId) ? "Nam Guru" : "Sông Naoki hoặc Núi đá";
                setupKillOrCollect(v, p, "Chinh Phục Hành Tinh", "Tiến sâu vào " + r + " diệt 30 quái vật rồi đến Đảo Kame gặp Quy lão Kame.",
                    "Tiêu diệt 30 quái vùng sâu", "Luyện cấp và tiêu diệt 30 quái tại " + r, 30, 7, 28, "Quy lão Kame tại Đảo Kame", 1_200_000, 90_000, 102, 3);
                return;
            }
            case 12:
                setupKillOrCollect(v, p, "Quà Biếu Quy Lão", "Thu thập 15 Vỏ ốc anh vũ tại Đảo Kame tặng Quy lão Kame để mở đường lên Rừng Karin.",
                    "Thu thập 15 Vỏ ốc anh vũ", "Đánh quái tại Đảo Kame nhặt 15 Vỏ ốc anh vũ", 15, 7, 28, "Quy lão Kame",
                    1_500_000, 120_000, FeatureFlags.STRICT_4_EQUIP_SLOTS ? 204 : 248, 1);
                return;
            case 13:
                setupSequentialPhaseQuest(v, p, "Leo Tháp Karin và Thần Điện",
                    "Từ Thác nước Naoki qua Núi đá vào Thánh địa Karin, leo lên Tháp Karin gặp Thần mèo Karin rồi lên Thần điện gặp Thượng đế.",
                    new String[][]{{"Gặp Bora tại Thánh địa Karin", "Tiến vào Thánh địa Karin nói chuyện với Bora"},
                        {"Gặp Thần mèo Karin", "Bước vào cổng chân tháp leo lên Tháp Karin gặp Thần mèo Karin"},
                        {"Diện kiến Thượng đế", "Tiến lên Thần điện nói chuyện với Thượng đế"}}, 18, 18, 2_200_000, 200_000, 237, 2);
                v.progress = 1;
                if (v.stepId == 1) { v.targetNpcId = 14; v.targetMapId = 16; }
                else if (v.stepId == 2) { v.targetNpcId = 16; v.targetMapId = 17; }
                return;
            case 14:
                if (FeatureFlags.ENABLE_DOANH_TRAI) {
                    setupKillOrCollect(v, p, "Phó Bản Doanh Trại Độc Nhãn", "Gặp Lính canh tháp tại Rừng Karin mở Phó bản Doanh Trại Độc Nhãn, diệt 30 quân Độc Nhãn để mở Chiến trường Fide.",
                        "Diệt 30 quân Độc Nhãn", "Gặp Lính canh tháp tại Rừng Karin vào Phó bản Trại Độc Nhãn", 30, 35, 19, "Lính canh tháp tại Rừng Karin", 3_000_000, 320_000, 250, 2);
                } else {
                    setupDualMobFarmQuest(v, p, "Thử Thách Rừng Karin", "Tiến xuống Rừng Karin tiêu diệt 40 quái vật, hạ 2 quái Tinh Anh hoặc Thủ Lĩnh rồi báo cáo Lính canh tháp.",
                        "Tiêu diệt 40 quái Rừng Karin", "Đánh 40 quái vật tại Rừng Karin", 40,
                        "Hạ 2 Tinh Anh hoặc Thủ Lĩnh tại Rừng Karin", "Tìm và hạ 2 Tinh Anh hoặc Thủ Lĩnh tại Rừng Karin", 2, 35, 19, "Lính canh tháp tại Rừng Karin", 3_000_000, 320_000, 204, 1);
                }
                return;
            case 15:
                setupDualMobFarmQuest(v, p, "Quét Sạch Cao Nguyên Nazin", "Từ Thị trấn Neiru sang Cao nguyên Nazin, diệt 80 Soldier và 80 Blueberry rồi báo cáo Neiru.",
                    "Tiêu diệt 80 Soldier", "Đánh 80 Soldier tại Cao nguyên Nazin", 80, "Tiêu diệt 80 Blueberry", "Đánh 80 Blueberry tại Cao nguyên Nazin", 80, 12, 3, neiru, 4_000_000, 480_000, 102, 4);
                return;
            case 16:
                setupAdaptive(v, p, "Cận Vệ Kiwi", "Boss Kiwi", "Săn Boss Kiwi tại Chiến trường Fide", "Cận Vệ Kiwi", "Cao nguyên Nazin hoặc Đỉnh núi mờ sương", 3, 12, 3, neiru, 5_200_000, 650_000, 207, 1);
                return;
            case 17:
                setupDualMobFarmQuest(v, p, "Chinh Phục Đỉnh Núi Mờ Sương", "Tiến sang Đỉnh núi mờ sương, diệt 100 Blueberry và 100 Raspberry rồi báo cáo Neiru.",
                    "Tiêu diệt 100 Blueberry", "Đánh 100 Blueberry tại Đỉnh núi mờ sương", 100, "Tiêu diệt 100 Raspberry", "Đánh 100 Raspberry tại Đỉnh núi mờ sương", 100, 12, 3, neiru, 5_800_000, 760_000, 102, 4);
                return;
            case 18:
                setupAdaptive(v, p, "Mập Đầu Đinh Dodoria", "Boss Dodoria", "Săn Boss Dodoria tại Chiến trường Fide", "Mập Đầu Đinh Dodoria", "Đỉnh núi mờ sương hoặc Dốc ba tầng", 3, 12, 3, neiru, 6_800_000, 900_000, 207, 1);
                return;
            case 19:
                setupDualMobFarmQuest(v, p, "Vượt Dốc Ba Tầng", "Tiến sang Dốc ba tầng, diệt 130 Raspberry và 130 Nabana rồi báo cáo Neiru.",
                    "Tiêu diệt 130 Raspberry", "Đánh 130 Raspberry tại Dốc ba tầng", 130, "Tiêu diệt 130 Nabana", "Đánh 130 Nabana tại Dốc ba tầng", 130, 12, 3, neiru, 7_400_000, 1_020_000, 102, 5);
                return;
            case 20:
                setupAdaptive(v, p, "Chiến Binh Zarbon", "Boss Zarbon", "Săn Boss Zarbon tại Chiến trường Fide", "Chiến Binh Zarbon", "Dốc ba tầng hoặc Núi Maima", 4, 12, 3, neiru, 8_200_000, 1_200_000, 204, 1);
                return;
            case 21:
                setupDualMobFarmQuest(v, p, "Tiến Quân Núi Maima và Thung Lũng Namek", "Quét sạch 160 quái tại Núi Maima và 160 quái tại Thung lũng Namek rồi báo cáo Neiru.",
                    "Tiêu diệt 160 quái Núi Maima", "Đánh 160 Nabana hoặc Beeta tại Núi Maima", 160, "Tiêu diệt 160 quái Thung lũng Namek", "Đánh 160 Yuno hoặc Muno tại Thung lũng Namek", 160, 12, 3, neiru, 9_200_000, 1_400_000, 102, 5);
                return;
            case 22:
                setupAdaptive(v, p, "Tiểu Đội Sát Thủ Ginyu", "Đội trưởng Ginyu", "Hạ lần lượt 5 thành viên Tiểu đội Sát Thủ Ginyu", "Tiểu Đội Sát Thủ Ginyu", "Núi Maima hoặc Thung lũng Namek", 5, 12, 3, neiru, 10_800_000, 1_700_000, 275, 2);
                return;
            case 23:
                setupDualMobFarmQuest(v, p, "Càn Quét Chiến Trường Namek", "Tiến vào Chiến trường Namek, diệt 200 Salza hoặc Neiz và 200 Dore hoặc Glacius rồi báo cáo Neiru.",
                    "Tiêu diệt 200 Salza hoặc Neiz", "Đánh 200 Salza hoặc Neiz tại Chiến trường Namek", 200, "Tiêu diệt 200 Dore hoặc Glacius", "Đánh 200 Dore hoặc Glacius tại Chiến trường Namek", 200, 12, 3, neiru, 12_500_000, 2_000_000, 102, 6);
                return;
            case 24:
                if (FeatureFlags.ENABLE_WORLD_BOSSES) {
                    setupSequentialPhaseQuest(v, p, "Quyết Chiến Fide Đại Đế", "Tiến vào Chiến trường Namek đánh bại lần lượt Fide Cấp 1, Cấp 2, Cấp 3 rồi gặp Bulma tại Làng Aru.",
                        new String[][]{{"Tiêu diệt Fide Cấp 1", "Đến Chiến trường Namek hạ gục Fide Cấp 1"}, {"Tiêu diệt Fide Cấp 2", "Tiếp tục hạ gục Fide Cấp 2 tại Chiến trường Namek"},
                            {"Tiêu diệt Fide Cấp 3", "Hạ gục Fide Cấp 3 tại Chiến trường Namek"}, {"Gặp Bulma tại Làng Aru", "Quay về Làng Aru gặp Bulma nhận thưởng mở nhánh Thành phố"}}, 4, 8, 16_000_000, 2_600_000, 205, 1);
                } else {
                    setupKillOrCollect(v, p, "Quyết Chiến Tại Chiến Trường Namek", "Hạ 6 quái Tinh Anh hoặc Thủ Lĩnh tại Chiến trường Namek rồi báo cáo Bulma tại Làng Aru.",
                        "Hạ 6 Tinh Anh hoặc Thủ Lĩnh", "Săn 6 Tinh Anh hoặc Thủ Lĩnh tại Chiến trường Namek", 6, 4, 8, "Bulma tại Làng Aru", 16_000_000, 2_600_000, 205, 1);
                }
        }
    }

    private static void buildCityToEndgameQuest(QuestView v, PlayerAccount p) {
        String trunks = "Trunks Tương Lai", suno = "Suno tại Làng Jingle";
        switch (v.qId) {
            case 25:
                setupKillOrCollect(v, p, "Giải Cứu Thành Phố Phía Tây", "Từ Thác nước Naoki sang Thành phố phía tây, diệt 300 Lưu manh hoặc Kẻ cướp rồi báo cáo Trunks Tương Lai.",
                    "Tiêu diệt 300 quái Thành phố phía tây", "Đánh 300 Lưu manh hoặc Kẻ cướp tại Thành phố phía tây", 300, 41, 20, trunks, 18_500_000, 3_300_000, 102, 6);
                return;
            case 26:
                setupAdaptive(v, p, "Cặp Android APK 19 và 20", "Boss APK 19 và APK 20", "Hạ lần lượt APK 19 rồi APK 20 tại Thành phố phía tây", "Truy Quét Thành Phố Phía Tây", "Thành phố phía tây", 5, 41, 20, trunks, 22_000_000, 4_200_000, 207, 2);
                return;
            case 27:
                setupKillOrCollect(v, p, "Dọn Sạch Thành Phố Satan và Phía Đông", "Qua Thành phố Satan sang Thành phố phía đông, diệt 400 Du côn hoặc Đầu gấu rồi báo cáo Trunks Tương Lai.",
                    "Tiêu diệt 400 quái Thành phố Satan và Phía Đông", "Đánh 400 Kẻ cướp, Du côn hoặc Đầu gấu tại Thành phố Satan và Phía Đông", 400, 41, 20, trunks, 25_000_000, 4_900_000, 102, 7);
                return;
            case 28:
                setupAdaptive(v, p, "Bộ Ba Pic, Poc và King Kong", "Boss Pic, Poc và King Kong", "Hạ lần lượt Pic, Poc rồi King Kong tại Thành phố phía đông", "Truy Quét Thành Phố Phía Đông", "Thành phố phía đông", 6, 41, 20, trunks, 29_000_000, 5_800_000, 205, 1);
                return;
            case 29:
                setupDualMobFarmQuest(v, p, "Băng Qua Sa Mạc Manta", "Từ Làng Aru vào Sa mạc Manta, diệt 450 quái vùng đầu và 450 quái vùng sâu rồi báo cáo Trunks Tương Lai.",
                    "Tiêu diệt 450 quái Thung lũng cát hoặc Sa mạc quỷ", "Đánh 450 quái tại Thung lũng cát hoặc Sa mạc quỷ", 450,
                    "Tiêu diệt 450 quái Manta, Ốc đảo hoặc Làng cát", "Đánh 450 quái tại Thị trấn Manta, Ốc đảo hoặc Làng cát", 450, 41, 20, trunks, 33_000_000, 6_600_000, 102, 7);
                return;
            case 30:
                setupDualMobFarmQuest(v, p, "Đột Kích Vực U Linh", "Từ Đông Karin vào Vực U Linh, diệt 600 quái Vách núi đen hoặc Sương mù và 600 quái Vực u linh.",
                    "Tiêu diệt 600 quái Vách núi đen hoặc Sương mù", "Đánh 600 quái tại Vách núi đen, Thung lũng hoặc Bờ vực sương mù", 600,
                    "Tiêu diệt 600 quái Vực u linh hoặc Dòng sông chết", "Đánh 600 quái tại Vực u linh hoặc Dòng sông chết", 600, 41, 20, trunks, 36_000_000, 7_200_000, 102, 8);
                return;
            case 31:
                if (FeatureFlags.ENABLE_WORLD_BOSSES) {
                    setupSequentialPhaseQuest(v, p, "Xên Bọ Hung Tiến Hóa", "Tiến vào Vực u linh đánh bại lần lượt Xên Sơ Sinh, Xên Bán Hoàn Thiện và Xên Hoàn Thiện.",
                        new String[][]{{"Tiêu diệt Xên Sơ Sinh", "Đến Vực u linh hạ gục Xên Bọ Hung Cấp 1"}, {"Tiêu diệt Xên Bán Hoàn Thiện", "Tiếp tục hạ gục Xên Bọ Hung Cấp 2 tại Vực u linh"},
                            {"Tiêu diệt Xên Hoàn Thiện", "Hạ gục Xên Bọ Hung Cấp 3 tại Vực u linh"}, {"Báo cáo Trunks Tương Lai", "Quay về Thành phố phía tây báo cáo Trunks Tương Lai"}}, 41, 20, 42_000_000, 8_500_000, 205, 2);
                } else {
                    setupKillOrCollect(v, p, "Chinh Phục Vực U Linh", "Hạ 8 quái Tinh Anh hoặc Thủ Lĩnh tại Vực u linh rồi báo cáo Trunks Tương Lai.",
                        "Hạ 8 Tinh Anh hoặc Thủ Lĩnh", "Săn 8 Tinh Anh hoặc Thủ Lĩnh tại Vực u linh", 8, 41, 20, trunks, 42_000_000, 8_500_000, 205, 2);
                }
                return;
            case 32:
                setupAdaptive(v, p, "Xên Hoàn Thiện và 7 Xên Con", "Xên Hoàn Thiện tại Dòng sông chết", "Chiến thắng tại Dòng sông chết rồi về Làng Aru gặp Tiến sĩ Brief", "Thủ Lĩnh Dòng Sông Chết", "Dòng sông chết", 6, 11, 8, "Tiến sĩ Brief tại Làng Aru", 50_000_000, 11_000_000, 207, 2);
                return;
            case 33:
                setupDualMobFarmQuest(v, p, "Cơn Lạnh Làng Jingle và Núi Băng", "Bay từ Trạm tàu vũ trụ sang Làng Jingle, diệt 1,000 quái Làng Jingle và 1,000 quái Núi băng rồi báo cáo Suno.",
                    "Tiêu diệt 1,000 quái Làng Jingle", "Đánh 1,000 Cánh cụt hoặc Cáo tuyết tại Làng Jingle", 1_000,
                    "Tiêu diệt 1,000 quái Núi băng", "Đánh 1,000 Cáo tuyết, Báo tuyết hoặc Cú tuyết tại Núi băng", 1_000, 36, 54, suno, 75_000_000, 18_000_000, 102, 8);
                return;
            case 34:
                setupDualMobFarmQuest(v, p, "Chinh Phục Rừng Băng và Cánh Đồng Tuyết", "Qua Rừng băng, Cánh đồng tuyết và Dòng sông băng, diệt 1,200 quái Rừng băng và 1,500 quái Tuyết.",
                    "Tiêu diệt 1,200 quái Rừng băng", "Đánh 1,200 Báo tuyết, Gấu tuyết hoặc Cú tuyết tại Rừng băng", 1_200,
                    "Tiêu diệt 1,500 quái Cánh đồng tuyết và Sông băng", "Đánh 1,500 Gấu tuyết, Sói tuyết hoặc Người tuyết tại Cánh đồng tuyết và Dòng sông băng", 1_500, 36, 54, suno, 95_000_000, 25_000_000, 102, 10);
                return;
            case 35: {
                int bonus35 = FeatureFlags.ENABLE_PETS ? 338 : 205;
                int qty35 = FeatureFlags.ENABLE_PETS ? 1 : 3;
                if (FeatureFlags.ENABLE_WORLD_BOSSES) {
                    setupSequentialPhaseQuest(v, p, "Hoàng Đế Băng Giá Cooler", "Tiến tới Dòng sông băng đánh bại lần lượt Cooler Thường và Cooler Hoàn Thiện để mở khóa Kanassa và Vampa.",
                        new String[][]{{"Tiêu diệt Cooler Thường", "Đến Dòng sông băng hạ gục Cooler Cấp 1"}, {"Tiêu diệt Cooler Hoàn Thiện", "Tiếp tục hạ gục Cooler Hoàn Thiện tại Dòng sông băng"},
                            {"Báo cáo Suno tại Làng Jingle", "Quay về Làng Jingle báo cáo Suno nhận thưởng tối thượng"}}, 36, 54, 120_000_000, 35_000_000, bonus35, qty35);
                } else {
                    setupKillOrCollect(v, p, "Chinh Phục Dòng Sông Băng", "Hạ 10 quái Tinh Anh hoặc Thủ Lĩnh tại Cánh đồng tuyết hoặc Dòng sông băng rồi báo cáo Suno tại Làng Jingle.",
                        "Hạ 10 Tinh Anh hoặc Thủ Lĩnh", "Săn 10 Tinh Anh hoặc Thủ Lĩnh tại Cánh đồng tuyết hoặc Dòng sông băng", 10, 36, 54, suno, 120_000_000, 35_000_000, bonus35, qty35);
                }
                return;
            }
            default:
                v.title = "Huyền Thoại Chiến Binh Rồng";
                v.desc = "Bạn đã mở toàn bộ lộ trình tới vùng đất tối thượng! Hãy chinh phục Hành tinh Kanassa qua Bardock và Hành tinh Vampa qua Vua Vegeta tại Làng Kakarot.";
                v.steps = new String[][]{{"Chinh phục Kanassa và Vampa", "Gặp Bardock hoặc Vua Vegeta tại Làng Kakarot để tới Kanassa và Vampa"}};
                v.curStepIdx = 0;
                v.targetCount = 1;
                v.progress = 1;
                v.goldReward = 1_000_000;
                v.expReward = 100_000;
                v.targetNpcId = -1;
                v.targetMapId = -1;
        }
    }

    private static void setupAdaptive(
            QuestView v, PlayerAccount p, String bossTitle, String bossStepTarget, String bossHint,
            String eliteTitle, String mapDesc, int eliteCount, int reportNpcId, int reportMapId,
            String reportNpcLabel, int gold, int exp, int bonusItem, int bonusQty) {
        if (FeatureFlags.ENABLE_WORLD_BOSSES) {
            setupKillOrCollect(v, p, bossTitle, "Tìm và đánh bại " + bossStepTarget + " rồi báo cáo " + reportNpcLabel + ".",
                "Hạ " + bossStepTarget, bossHint, 1, reportNpcId, reportMapId, reportNpcLabel, gold, exp, bonusItem, bonusQty);
        } else {
            setupKillOrCollect(v, p, eliteTitle, "Hạ " + eliteCount + " quái Tinh Anh hoặc Thủ Lĩnh tại " + mapDesc + " rồi báo cáo " + reportNpcLabel + ".",
                "Hạ " + eliteCount + " Tinh Anh hoặc Thủ Lĩnh", "Săn " + eliteCount + " Tinh Anh hoặc Thủ Lĩnh tại " + mapDesc,
                eliteCount, reportNpcId, reportMapId, reportNpcLabel, gold, exp, bonusItem, bonusQty);
        }
    }

    private static void setupSequentialPhaseQuest(
            QuestView v, PlayerAccount p, String title, String desc, String[][] steps,
            int reportNpcId, int reportMapId, int gold, int exp, int bonusItem, int bonusQty) {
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
        v.targetNpcId = (v.curStepIdx == lastIdx) ? reportNpcId : -1;
        v.targetMapId = (v.curStepIdx == lastIdx) ? reportMapId : -1;
    }

    private static void setupDualMobFarmQuest(
            QuestView v, PlayerAccount p, String title, String desc,
            String s1Title, String s1Hint, int c1, String s2Title, String s2Hint, int c2,
            int reportNpcId, int reportMapId, String reportNpcLabel, int gold, int exp, int bonusItem, int bonusQty) {
        v.title = title;
        v.desc = desc;
        v.steps = new String[][]{{s1Title, s1Hint}, {s2Title, s2Hint},
            {"Báo cáo với " + reportNpcLabel, "Đến gặp " + reportNpcLabel + " để hoàn thành nhiệm vụ"}};
        v.curStepIdx = Math.max(0, Math.min(2, v.stepId - 1));
        v.targetCount = (v.curStepIdx == 0) ? c1 : (v.curStepIdx == 1) ? c2 : 1;
        v.progress = (v.curStepIdx < 2) ? Math.min(v.targetCount, p.mainQuestProgress) : 1;
        v.targetNpcId = (v.curStepIdx == 2) ? reportNpcId : -1;
        v.targetMapId = (v.curStepIdx == 2) ? reportMapId : -1;
        v.goldReward = gold;
        v.expReward = exp;
        v.bonusItemId = bonusItem;
        v.bonusItemQty = bonusQty;
    }

    private static void setupKillOrCollect(
            QuestView v, PlayerAccount p, String title, String desc,
            String s1Title, String s1Hint, int count, int reportNpcId, int reportMapId,
            String reportNpcLabel, int gold, int exp, int bonusItem, int bonusQty) {
        v.title = title;
        v.desc = desc;
        v.steps = new String[][]{{s1Title, s1Hint},
            {"Báo cáo với " + reportNpcLabel, "Đến gặp " + reportNpcLabel + " để nhận phần thưởng nhiệm vụ"}};
        v.curStepIdx = (v.stepId <= 1) ? 0 : 1;
        v.targetCount = (v.stepId <= 1) ? count : 1;
        v.progress = (v.stepId <= 1) ? Math.min(count, p.mainQuestProgress) : 1;
        v.goldReward = gold;
        v.expReward = exp;
        v.bonusItemId = bonusItem;
        v.bonusItemQty = bonusQty;
        v.targetNpcId = (v.stepId >= 2) ? reportNpcId : -1;
        v.targetMapId = (v.stepId >= 2) ? reportMapId : -1;
    }
}
