package tlr.server;

import static tlr.server.QuestManager.*;

/**
 * Định nghĩa Nhiệm Vụ Chính Tuyến 26..42 và mốc hoàn thành 43 (Chương 4..6: Tương Lai Đổ Nát, Cold, Ma Giới).
 */
public final class StoryQuestLateDefinitions {
    private StoryQuestLateDefinitions() {}

    public static void buildLateQuest(QuestView v, PlayerAccount p) {
        String trunks = "Trunks Tương Lai";
        String suno = FeatureFlags.ENABLE_HUB_MAPS ? "Suno tại Trạm Đáp Hành Tinh Cold" : "Suno tại Làng Jingle";
        String shin = "Thần Vũ Trụ Shin";
        int futureHubMap = FeatureFlags.ENABLE_HUB_MAPS ? HubWorldManager.MAP_FUTURE_HUB : 20;
        int earthSpaceport = FeatureFlags.ENABLE_HUB_MAPS ? HubWorldManager.MAP_SPACEPORT_EARTH : 8;
        int coldHubMap = FeatureFlags.ENABLE_HUB_MAPS ? HubExpansionManager.MAP_COLD_HUB : 54;
        int magioiHubMap = FeatureFlags.ENABLE_HUB_MAPS ? HubWorldManager.MAP_MAGIOI_HUB : 72;

        switch (v.qId) {
            case 26:
                setupDualMobFarmQuest(v, p, "Đổ Bộ Vùng Tương Lai Đổ Nát",
                    "Tiến sang Vùng Tương Lai Đổ Nát diệt 450 quái Vách núi đen và 450 quái Thung lũng sương mù rồi báo cáo Trunks Tương Lai.",
                    "Tiêu diệt 450 quái Vách núi đen", "Đánh 450 quái tại Vách núi đen", 450,
                    "Tiêu diệt 450 quái Thung lũng sương mù", "Đánh 450 quái tại Thung lũng sương mù", 450,
                    41, futureHubMap, trunks, 38_000_000, 7_600_000, 102, 8);
                return;
            case 27:
                if (FeatureFlags.ENABLE_MYSTERY_CAPSULE) {
                    setupKillOrCollect(v, p, "Săn Capsule Kỳ Bí Tương Lai",
                        "Bật Máy dò Capsule và săn quái Vùng Tương Lai Đổ Nát để nhặt đủ 30 Capsule Kỳ Bí rồi báo Trunks Tương Lai.",
                        "Nhặt 30 Capsule Kỳ Bí", "Dùng Máy dò Capsule rồi đánh quái Tương Lai Đổ Nát nhặt đủ 30 Capsule Kỳ Bí", 30,
                        41, futureHubMap, trunks, 40_000_000, 8_000_000, MysteryCapsuleManager.ITEM_CAPSULE_DETECTOR, 3);
                } else {
                    setupKillOrCollect(v, p, "Thám Hiểm Tương Lai Đổ Nát",
                        "Tiêu diệt 300 quái tại Vùng Tương Lai Đổ Nát rồi báo cáo Trunks Tương Lai.",
                        "Tiêu diệt 300 quái Tương Lai Đổ Nát", "Đánh 300 quái từ Vách núi đen đến Dòng sông chết", 300,
                        41, futureHubMap, trunks, 40_000_000, 8_000_000, 102, 8);
                }
                return;
            case 28:
                setupDualMobFarmQuest(v, p, "Áp Sát Vực U Linh",
                    "Diệt 550 quái tại Bờ vực sương mù và 550 quái tại Vực u linh rồi báo cáo Trunks Tương Lai.",
                    "Tiêu diệt 550 quái Bờ vực sương mù", "Đánh 550 quái tại Bờ vực sương mù", 550,
                    "Tiêu diệt 550 quái Vực u linh", "Đánh 550 quái tại Vực u linh", 550,
                    41, futureHubMap, trunks, 42_000_000, 8_500_000, 102, 8);
                return;
            case 29:
                if (FeatureFlags.ENABLE_WORLD_BOSSES) {
                    setupSequentialPhaseQuest(v, p, "Xên Bọ Hung Tiến Hóa",
                        "Tiến vào Vực u linh đánh bại lần lượt Xên Bọ Hung Cấp 1, Cấp 2 và Xên Hoàn Thiện rồi báo Trunks Tương Lai.",
                        new String[][]{
                            {"Tiêu diệt Xên Bọ Hung Cấp 1", "Đến Vực u linh hạ gục Xên Bọ Hung Cấp 1"},
                            {"Tiêu diệt Xên Bọ Hung Cấp 2", "Tiếp tục hạ gục Xên Bọ Hung Cấp 2 tại Vực u linh"},
                            {"Tiêu diệt Xên Hoàn Thiện", "Hạ gục Xên Hoàn Thiện tại Vực u linh"},
                            {"Báo cáo " + trunks, "Gặp Trunks Tương Lai để báo cáo"}
                        }, 41, futureHubMap, 45_000_000, 9_200_000, 205, 2);
                } else {
                    setupKillOrCollect(v, p, "Chinh Phục Vực U Linh",
                        "Tiêu diệt 500 quái tại Vực u linh rồi báo cáo Trunks Tương Lai.",
                        "Tiêu diệt 500 quái Vực u linh", "Đánh 500 quái tại Vực u linh", 500,
                        41, futureHubMap, trunks, 45_000_000, 9_200_000, 205, 2);
                }
                return;
            case 30:
                if (FeatureFlags.ENABLE_MYSTERY_CAPSULE) {
                    setupKillOrCollect(v, p, "Cuộc Dạo Chơi Của Xên",
                        "Tiếp tục bật Máy dò Capsule tại Vùng Tương Lai Đổ Nát để thu nhặt đủ 50 Capsule Kỳ Bí rồi báo Trunks Tương Lai.",
                        "Nhặt 50 Capsule Kỳ Bí", "Dùng Máy dò Capsule rồi đánh quái Tương Lai Đổ Nát nhặt đủ 50 Capsule Kỳ Bí", 50,
                        41, futureHubMap, trunks, 47_500_000, 10_000_000, 205, 1);
                } else {
                    setupKillOrCollect(v, p, "Quét Sạch Tương Lai Đổ Nát",
                        "Tiêu diệt 500 quái tại Vùng Tương Lai Đổ Nát rồi báo cáo Trunks Tương Lai.",
                        "Tiêu diệt 500 quái Tương Lai Đổ Nát", "Đánh 500 quái từ Vách núi đen đến Dòng sông chết", 500,
                        41, futureHubMap, trunks, 47_500_000, 10_000_000, 205, 1);
                }
                return;
            case 31:
                setupKillOrCollect(v, p, "Bờ Vực Dòng Sông Chết",
                    "Tiến tới Dòng sông chết tiêu diệt 750 quái vật rồi báo cáo Trunks Tương Lai mở lối lên Võ đài Xên Bọ Hung.",
                    "Tiêu diệt 750 quái Dòng sông chết", "Đánh 750 quái vật tại Dòng sông chết", 750,
                    41, futureHubMap, trunks, 50_000_000, 10_800_000, 102, 8);
                return;
            case 32:
                if (FeatureFlags.ENABLE_WORLD_BOSSES) {
                    setupKillOrCollect(v, p, "Đại Hội Xên: Siêu Xên và 7 Xên Con",
                        "Bước lên Võ đài Xên Bọ Hung đánh bại Xên Hoàn Thiện rồi về Làng Aru báo Tiến sĩ Brief mở đường tới Hành tinh Cold.",
                        "Hạ Xên Hoàn Thiện tại Võ đài Xên", "Lên Võ đài Xên Bọ Hung hạ gục Xên Hoàn Thiện và 7 Xên Con", 1,
                        11, earthSpaceport, "Tiến sĩ Brief tại Trạm tàu Trái Đất", 55_000_000, 12_500_000, 207, 2);
                } else {
                    setupKillOrCollect(v, p, "Dọn Sạch Dòng Sông Chết",
                        "Tiêu diệt 750 quái tại Dòng sông chết rồi về Làng Aru báo Tiến sĩ Brief.",
                        "Tiêu diệt 750 quái Dòng sông chết", "Đánh 750 quái tại Dòng sông chết", 750,
                        11, earthSpaceport, "Tiến sĩ Brief tại Trạm tàu Trái Đất", 55_000_000, 12_500_000, 207, 2);
                }
                return;
            case 33:
                setupDualMobFarmQuest(v, p, "Cơn Lạnh Hành Tinh Cold",
                    "Bay sang Hành tinh Cold, tiêu diệt 600 quái Làng Jingle và 700 quái Núi băng rồi báo cáo Suno.",
                    "Tiêu diệt 600 quái Làng Jingle", "Đánh 600 Lính trinh sát Cold hoặc Lính bắn tỉa Cold tại Làng Jingle", 600,
                    "Tiêu diệt 700 quái Núi băng", "Đánh 700 Lính bắn tỉa Cold, Cận vệ Đao băng hoặc Robot trinh sát Cold tại Núi băng", 700,
                    36, coldHubMap, suno, 75_000_000, 18_000_000, 102, 8);
                return;
            case 34:
                setupDualMobFarmQuest(v, p, "Xuyên Qua Bão Tuyết",
                    "Tiến vào Rừng băng diệt 850 quái và qua Cánh đồng tuyết diệt 900 quái rồi báo cáo Suno.",
                    "Tiêu diệt 850 quái Rừng băng", "Đánh 850 Cận vệ Đao băng, Tai tím hoặc Robot trinh sát Cold tại Rừng băng", 850,
                    "Tiêu diệt 900 quái Cánh đồng tuyết", "Đánh 900 Tai tím, Abo hoặc Da xanh tại Cánh đồng tuyết", 900,
                    36, coldHubMap, suno, 95_000_000, 25_000_000, 102, 10);
                return;
            case 35:
                setupKillOrCollect(v, p, "Tiến Về Dòng Sông Băng",
                    "Tiến tới Dòng sông băng tiêu diệt 1,000 quái vật giữa bão tuyết rồi báo cáo Suno.",
                    "Tiêu diệt 1,000 quái Dòng sông băng", "Đánh 1,000 Abo, Kado hoặc Da xanh tại Dòng sông băng", 1_000,
                    36, coldHubMap, suno, 110_000_000, 30_000_000, 205, 2);
                return;
            case 36: {
                int bonus36 = FeatureFlags.ENABLE_PETS ? 338 : 205;
                int qty36 = FeatureFlags.ENABLE_PETS ? 1 : 3;
                if (FeatureFlags.ENABLE_WORLD_BOSSES) {
                    setupSequentialPhaseQuest(v, p, "Hoàng Đế Băng Giá Cooler",
                        "Tới Dòng sông băng hạ gục Cooler và Cooler Hoàn Thiện rồi báo cáo Suno để mở cổng Vùng Ma Giới.",
                        new String[][]{
                            {"Tiêu diệt Cooler", "Đến Dòng sông băng hạ gục Cooler"},
                            {"Tiêu diệt Cooler Hoàn Thiện", "Tiếp tục hạ gục Cooler Hoàn Thiện tại Dòng sông băng"},
                            {"Báo cáo " + suno, FeatureFlags.ENABLE_HUB_MAPS ? "Quay về Trạm Đáp Hành Tinh Cold báo cáo Suno" : "Quay về Làng Jingle báo cáo Suno"}
                        }, 36, coldHubMap, 130_000_000, 36_000_000, bonus36, qty36);
                } else {
                    setupKillOrCollect(v, p, "Chinh Phục Dòng Sông Băng",
                        "Tiêu diệt 1,000 quái tại Dòng sông băng rồi báo cáo Suno.",
                        "Tiêu diệt 1,000 quái Dòng sông băng", "Đánh 1,000 quái tại Dòng sông băng", 1_000,
                        36, coldHubMap, suno, 130_000_000, 36_000_000, bonus36, qty36);
                }
                return;
            }
            case 37:
                setupKillOrCollect(v, p, "Lời Triệu Tập Của Kaioshin",
                    "Gặp Thần Vũ Trụ Shin tiến vào Cửa Tàu Babidi, diệt 900 quái vật rồi báo cáo Thần Vũ Trụ Shin.",
                    "Tiêu diệt 900 quái Cửa Tàu Babidi", "Đánh 900 quái vật tại Cửa Tàu Babidi", 900,
                    42, magioiHubMap, shin, 140_000_000, 40_000_000, 102, 10);
                return;
            case 38:
                setupKillOrCollect(v, p, "Đột Nhập Tầng Hầm Ma Giới",
                    "Tiến xuống Tầng Hầm Ma Giới tiêu diệt 1,000 quái vật rồi báo cáo Thần Vũ Trụ Shin.",
                    "Tiêu diệt 1,000 quái Tầng Hầm Ma Giới", "Đánh 1,000 quái vật tại Tầng Hầm Ma Giới", 1_000,
                    42, magioiHubMap, shin, 155_000_000, 45_000_000, 205, 2);
                return;
            case 39:
                if (FeatureFlags.ENABLE_WORLD_BOSSES) {
                    setupKillOrCollect(v, p, "Vua Ma Giới Dabura",
                        "Đánh bại Vua Ma Giới Dabura tại Tầng Hầm Ma Giới rồi báo cáo Thần Vũ Trụ Shin.",
                        "Hạ Boss Vua Ma Giới Dabura", "Tìm và hạ gục Vua Ma Giới Dabura tại Tầng Hầm Ma Giới", 1,
                        42, magioiHubMap, shin, 165_000_000, 48_000_000, 207, 3);
                } else {
                    setupKillOrCollect(v, p, "Quét Sạch Tầng Hầm Ma Giới",
                        "Tiêu diệt 1,000 quái tại Tầng Hầm Ma Giới rồi báo cáo Thần Vũ Trụ Shin.",
                        "Tiêu diệt 1,000 quái Tầng Hầm Ma Giới", "Đánh 1,000 quái tại Tầng Hầm Ma Giới", 1_000,
                        42, magioiHubMap, shin, 165_000_000, 48_000_000, 207, 3);
                }
                return;
            case 40:
                if (FeatureFlags.ENABLE_WORLD_BOSSES) {
                    setupSequentialPhaseQuest(v, p, "Phá Vỡ Phong Ấn Kén Ma Bư",
                        "Vào Phòng Kén Ma Bư diệt 1,200 quái, rồi hạ Ma Bư Mập và Ma Bư Gầy trước khi báo cáo Thần Vũ Trụ Shin.",
                        new String[][]{
                            {"Tiêu diệt 1,200 quái Phòng Kén Ma Bư", "Đánh 1,200 quái vật tại Phòng Kén Ma Bư"},
                            {"Hạ Boss Ma Bư Mập", "Đánh bại Ma Bư Mập tại Phòng Kén Ma Bư"},
                            {"Hạ Boss Ma Bư Gầy", "Tiếp tục đánh bại Ma Bư Gầy tại Phòng Kén Ma Bư"},
                            {"Báo cáo " + shin, "Quay gặp Thần Vũ Trụ Shin để báo cáo"}
                        }, 42, magioiHubMap, 180_000_000, 52_000_000, 205, 2);
                    if (v.curStepIdx == 0) {
                        v.targetCount = 1_200;
                        v.progress = Math.min(1_200, p.mainQuestProgress);
                    }
                } else {
                    setupKillOrCollect(v, p, "Phá Vỡ Phòng Kén Ma Bư",
                        "Vào Phòng Kén Ma Bư tiêu diệt 1,200 quái vật rồi báo cáo Thần Vũ Trụ Shin.",
                        "Tiêu diệt 1,200 quái Phòng Kén Ma Bư", "Đánh 1,200 quái vật tại Phòng Kén Ma Bư", 1_200,
                        42, magioiHubMap, shin, 180_000_000, 52_000_000, 205, 2);
                }
                return;
            case 41:
                setupKillOrCollect(v, p, "Thử Thách Thánh Địa Kaio",
                    "Tiến lên Thánh Địa Kaio tiêu diệt 1,400 quái vật rồi báo cáo Thần Vũ Trụ Shin.",
                    "Tiêu diệt 1,400 quái Thánh Địa Kaio", "Đánh 1,400 quái vật tại Thánh Địa Kaio", 1_400,
                    42, magioiHubMap, shin, 190_000_000, 56_000_000, 102, 12);
                return;
            case 42:
                if (FeatureFlags.ENABLE_WORLD_BOSSES) {
                    setupSequentialPhaseQuest(v, p, "Trận Chiến Cuối Cùng: Kid Bư",
                        "Tại Thánh Địa Kaio đánh bại lần lượt Super Bư và Kid Bư rồi báo Thần Vũ Trụ Shin nhận phần thưởng tối thượng.",
                        new String[][]{
                            {"Hạ Boss Super Bư", "Đến Thánh Địa Kaio hạ gục Super Bư"},
                            {"Hạ Boss Kid Bư", "Tiếp tục hạ gục Kid Bư tại Thánh Địa Kaio"},
                            {"Báo cáo " + shin, "Gặp Thần Vũ Trụ Shin nhận thưởng tối thượng"}
                        }, 42, magioiHubMap, 200_000_000, 60_000_000, 175, 3);
                } else {
                    setupKillOrCollect(v, p, "Bảo Vệ Thánh Địa Kaio",
                        "Tiêu diệt 1,500 quái vật tại Thánh Địa Kaio rồi báo cáo Thần Vũ Trụ Shin.",
                        "Tiêu diệt 1,500 quái Thánh Địa Kaio", "Đánh 1,500 quái vật tại Thánh Địa Kaio", 1_500,
                        42, magioiHubMap, shin, 200_000_000, 60_000_000, 175, 3);
                }
                return;
            default:
                v.title = "Huyền Thoại Chiến Binh Rồng";
                v.desc = FeatureFlags.ENABLE_ENDGAME_EXPANSION_REGIONS
                    ? "Bạn đã mở toàn bộ lộ trình tới vùng đất tối thượng! Hãy chinh phục Hành tinh Kanassa qua Bardock và Hành tinh Vampa qua Vua Vegeta tại Làng Kakarot."
                    : "Bạn đã chinh phục toàn bộ 6 Chương và đánh bại Kid Bư tại Vùng Ma Giới! Hãy tiếp tục săn Boss và chờ đón bản mở rộng Kanassa, Kugan và Vampa.";
                v.steps = new String[][]{{
                    FeatureFlags.ENABLE_ENDGAME_EXPANSION_REGIONS ? "Chinh phục Kanassa và Vampa" : "Chiến binh huyền thoại tối thượng",
                    FeatureFlags.ENABLE_ENDGAME_EXPANSION_REGIONS
                        ? "Gặp Bardock hoặc Vua Vegeta tại Làng Kakarot để tới Kanassa và Vampa"
                        : "Tiếp tục săn Boss Thế Giới, rèn trang bị và chờ bản mở rộng mới"
                }};
                v.curStepIdx = 0;
                v.targetCount = 1;
                v.progress = 1;
                v.goldReward = 1_000_000;
                v.expReward = 100_000;
                v.targetNpcId = -1;
                v.targetMapId = -1;
        }
    }

    static void setupSequentialPhaseQuest(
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

    static void setupDualMobFarmQuest(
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

    static void setupKillOrCollect(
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
