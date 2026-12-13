package tlr.server;

import com.esotericsoftware.kryonet.Connection;

/**
 * Facade điều phối Chuỗi Nhiệm Vụ Chính Tuyến (1..42), Khóa Cổng Bản Đồ, Đồng Bộ Nhân Vật Cũ & NV Hàng Ngày.
 */
public final class QuestManager {
    private QuestManager() {}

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

    public static int elderNpcFor(int classId) {
        return WorldConfig.isXaydaClass(classId) ? 3 : WorldConfig.isNamekClass(classId) ? 1 : 2;
    }

    public static int treeNpcFor(int classId) {
        return WorldConfig.isXaydaClass(classId) ? 22 : WorldConfig.isNamekClass(classId) ? 21 : 20;
    }

    public static int tier1MapFor(int classId) {
        return WorldConfig.isXaydaClass(classId) ? 12 : WorldConfig.isNamekClass(classId) ? 2 : 7;
    }

    public static int villageMapFor(int classId) {
        return WorldConfig.isXaydaClass(classId) ? 13 : WorldConfig.isNamekClass(classId) ? 3 : 8;
    }

    public static int villageShopNpcFor(int classId) {
        return WorldConfig.isXaydaClass(classId) ? 6 : WorldConfig.isNamekClass(classId) ? 5 : 4;
    }

    public static int villageShipNpcFor(int classId) {
        return WorldConfig.isXaydaClass(classId) ? 13 : WorldConfig.isNamekClass(classId) ? 12 : 11;
    }

    public static int villageLeaderNpcFor(int classId) {
        return WorldConfig.isXaydaClass(classId) ? 9 : WorldConfig.isNamekClass(classId) ? 12 : 11;
    }

    public static String elderNameFor(int classId) {
        return WorldConfig.isXaydaClass(classId) ? "Ông Paragus" : WorldConfig.isNamekClass(classId) ? "Ông Moori" : "Ông Gohan";
    }

    public static String homeMapNameFor(int classId) {
        return WorldConfig.isXaydaClass(classId) ? "Núi Savah" : WorldConfig.isNamekClass(classId) ? "Núi Moori" : "Núi Paozu";
    }

    public static String tier1MapNameFor(int classId) {
        return WorldConfig.isXaydaClass(classId) ? "Cao nguyên Savah" : WorldConfig.isNamekClass(classId) ? "Thị trấn Neiru" : "Thung lũng Aru";
    }

    public static String villageMapNameFor(int classId) {
        return WorldConfig.isXaydaClass(classId) ? "Làng Kakarot" : WorldConfig.isNamekClass(classId) ? "Làng Neiru" : "Làng Aru";
    }

    static String nName(int npcId) {
        DataMain.NpcTemplateDef d = DataMain.NPCS.get(npcId);
        return d != null ? d.name : ("NPC " + npcId);
    }

    public static String checkMapGateReason(PlayerAccount p, int toMapId) {
        if (!FeatureFlags.ENABLE_STORY_QUESTS || p == null || DataMain.studioUnlockAllMaps || DataMain.studioUnlockAllSkillsMax) {
            return null;
        }
        if (WorldRegions.isEndgameExpansionMap(toMapId)) {
            if (!FeatureFlags.ENABLE_ENDGAME_EXPANSION_REGIONS) {
                return "Vùng đất mở rộng Kanassa / Kugan / Vampa đang phong ấn — sẽ mở trong bản mở rộng Lv.80 → Lv.150!";
            }
            if (p.mainQuestId < 43) {
                return "Hãy hoàn thành toàn bộ 6 Chương cốt truyện (đánh bại Kid Bư) để mở khóa Kanassa, Kugan và Vampa!";
            }
            return null;
        }
        if ((toMapId == 7 || toMapId == 2 || toMapId == 12) && p.mainQuestId < 4) {
            return "Hãy hoàn thành nhiệm vụ tân thủ của " + elderNameFor(p.classId) + " trước khi rời sân nhà!";
        }
        if ((toMapId == 8 || toMapId == 3 || toMapId == 13
                || toMapId == HubWorldManager.MAP_SPACEPORT_EARTH
                || toMapId == HubWorldManager.MAP_SPACEPORT_NAMEK
                || toMapId == HubWorldManager.MAP_SPACEPORT_XAYDA
                || toMapId == HubWorldManager.MAP_SUPERMARKET
                || toMapId == HubExpansionManager.MAP_CLAN_HALL) && p.mainQuestId < 6) {
            return "Hãy hoàn thành nhiệm vụ tại " + tier1MapNameFor(p.classId) + " trước khi tiến vào Làng chính và Trạm tàu!";
        }
        if ((toMapId == 9 || toMapId == 4 || toMapId == 14 || toMapId == 10 || toMapId == 5 || toMapId == 15 || toMapId == 28)
                && p.mainQuestId < 8) {
            return "Hãy hoàn thành nhiệm vụ Lương Thực và Bầu Trời tại " + villageMapNameFor(p.classId) + " để ra Ngoại ô và Đảo Kame!";
        }
        if ((toMapId == 40 || toMapId == 41 || toMapId == 42 || toMapId == 43
                || toMapId == 16 || toMapId == 17 || toMapId == 18 || toMapId == 19
                || toMapId == HubExpansionManager.MAP_TIME_CHAMBER
                || toMapId == HubExpansionManager.MAP_BEERUS_PLANET) && p.mainQuestId < 9) {
            return "Hãy hoàn thành nhiệm vụ giao Vỏ ốc anh vũ cho Quy lão Kame tại Đảo Kame trước!";
        }
        if (WorldRegions.isDoanhTraiMap(toMapId)) {
            if (!FeatureFlags.ENABLE_DOANH_TRAI) {
                return "Phó bản Trại Độc Nhãn hiện chưa mở!";
            }
            if (p.mainQuestId < 11) {
                return "Hãy hoàn thành nhiệm vụ đánh bại Raditz tại Thần điện để mở Phó bản Doanh Trại Độc Nhãn!";
            }
        }
        if ((toMapId == HubExpansionManager.MAP_NAMEK_HIDEOUT || (toMapId >= 23 && toMapId <= 27) || toMapId == 71) && p.mainQuestId < 12) {
            return "Hãy hoàn thành Chương 1 tại Rừng Karin trước khi tiến vào Chiến trường Fide!";
        }
        if ((toMapId == HubWorldManager.MAP_FUTURE_HUB || (toMapId >= 20 && toMapId <= 22) || (toMapId >= 29 && toMapId <= 33)) && p.mainQuestId < 19) {
            return "Hãy đánh bại Fide Đại Đế (Chương 2) để mở khóa Thành phố Tương Lai và Sa mạc Manta!";
        }
        if ((toMapId >= 44 && toMapId <= 48) && p.mainQuestId < 26) {
            return "Hãy hoàn thành Chương 3 tại Sa mạc Manta để mở khóa Vùng Tương Lai Đổ Nát!";
        }
        if (toMapId == 34 && p.mainQuestId < 32) {
            return "Hãy hoàn thành nhiệm vụ Dòng sông chết để mở lối bước lên Võ đài Xên Bọ Hung!";
        }
        if ((toMapId == HubExpansionManager.MAP_COLD_HUB || (toMapId >= 52 && toMapId <= 56)) && p.mainQuestId < 33) {
            return "Hãy đánh bại Xên Hoàn Thiện tại Võ đài Xên Bọ Hung (Chương 4) để bay tới Hành tinh Cold!";
        }
        if (WorldRegions.isMaGioiMap(toMapId) && p.mainQuestId < 37) {
            return "Hãy đánh bại Hoàng Đế Băng Giá Cooler (Chương 5) để mở cổng Vùng Ma Giới!";
        }
        return null;
    }

    /**
     * Đồng bộ an toàn cho nhân vật cũ (clamp > 43 về 43; đồng bộ tự động 1 lần cho acc cũ chưa chạm quest).
     */
    public static void syncLegacyHighLevelQuestIfUntouched(PlayerAccount p) {
        if (!FeatureFlags.ENABLE_STORY_QUESTS || p == null) return;
        if (p.mainQuestId > 43) {
            p.mainQuestId = 43;
            p.mainQuestStep = 1;
            p.mainQuestProgress = 0;
            p.save();
            return;
        }
        if (p.mainQuestId != 1 || p.mainQuestStep != 1 || p.mainQuestProgress != 0) return;
        String curMapGate = checkMapGateReason(p, p.mapId);
        if (p.level < 5 && curMapGate == null) return;

        int targetQuestId = 1;
        if (p.level >= 71) targetQuestId = 37;
        else if (p.level >= 61) targetQuestId = 33;
        else if (p.level >= 48) targetQuestId = 26;
        else if (p.level >= 31) targetQuestId = 19;
        else if (p.level >= 16) targetQuestId = 12;
        else if (p.level >= 10) targetQuestId = 8;
        else if (p.level >= 5) targetQuestId = 6;

        p.mainQuestId = targetQuestId;
        p.mainQuestStep = 1;
        p.mainQuestProgress = 0;

        int[] chapterMilestones = {4, 6, 8, 9, 12, 19, 26, 32, 33, 37, 43};
        for (int milestone : chapterMilestones) {
            if (checkMapGateReason(p, p.mapId) == null) break;
            if (p.mainQuestId < milestone) {
                p.mainQuestId = milestone;
            }
        }
        p.save();
    }

    public static QuestView buildMainQuestView(PlayerAccount p) {
        return StoryQuestDefinitions.buildMainQuestView(p);
    }

    public static int rollQuestItemDrop(PlayerAccount killer, GameWorld.LiveMob m) {
        return StoryQuestProgressHandler.rollQuestItemDrop(killer, m);
    }

    public static void onQuestItemPicked(PlayerAccount p, int itemTemplateId) {
        StoryQuestProgressHandler.onQuestItemPicked(p, itemTemplateId);
    }

    public static void syncCollectQuestProgress(PlayerAccount p, int itemTemplateId) {
        StoryQuestProgressHandler.syncCollectQuestProgress(p, itemTemplateId);
    }

    public static void onMobKilled(PlayerAccount killer, GameWorld.LiveMob m) {
        StoryQuestProgressHandler.onMobKilled(killer, m);
    }

    public static void onBossPhaseDefeated(PlayerAccount killer, String bossName, int defeatedPhase) {
        StoryQuestProgressHandler.onBossPhaseDefeated(killer, bossName, defeatedPhase);
    }

    public static boolean isQuestTargetNpc(PlayerAccount p, int npcId) {
        return StoryQuestProgressHandler.isQuestTargetNpc(p, npcId);
    }

    public static String handleQuestStepOrTurnIn(PlayerAccount p, int npcId) {
        return StoryQuestProgressHandler.handleQuestStepOrTurnIn(p, npcId);
    }

    public static void ensureDailyReset(PlayerAccount p) {
        DailyQuestManager.ensureDailyReset(p);
    }

    public static void sendDailyQuests(Connection conn, PlayerAccount p) {
        DailyQuestManager.sendDailyQuests(conn, p);
    }

    public static void incrementDaily(PlayerAccount p, int idx, int delta) {
        DailyQuestManager.incrementDaily(p, idx, delta);
    }

    public static void useQuestSupportItem(PlayerAccount p, int bagIdx) {
        StoryQuestProgressHandler.useQuestSupportItem(p, bagIdx);
    }
}
