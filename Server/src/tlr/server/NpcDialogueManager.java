package tlr.server;

import com.esotericsoftware.kryonet.Connection;

import java.io.IOException;
import java.util.*;
import java.util.concurrent.*;

import static tlr.server.GameWorld.*;
import static tlr.server.CombatDamageEngine.*;

/**
 * Quản lý Hội Thoại Menu NPC Chuẩn V2, Hồi Phục HP/KI & Thu Hoạch Cây Đậu Thần.
 */
public final class NpcDialogueManager {
    private NpcDialogueManager() {}

    // === NPC INTERACTION, HD PORTRAITS & DIALOGUE (cmd=54, 61, 89) ===
    // 100% Authentic Tinh Linh Rồng (75 maps, 5 planets + Phó bản Doanh Trại Độc Nhãn):
    //  - 3 starter spaceports (#8/#20 Brief, #3 Neiru, #13 Ginger): ONLY travel between Trái Đất / Namếc / Xayda (+ Về nhà).
    //  - Bardock (#31 at #13 Làng Kakarot): gateway to Hành tinh Kanassa (#49..#51).
    //  - Vua Vegeta (#9 at #13 Làng Kakarot): gateway to Hành tinh Vampa (#60..#65).
    //  - Lính canh tháp (#35 at #19 Rừng Karin): opens Phó bản Doanh Trại Độc Nhãn (7 rooms, 30 min, room-clear lock!).

    static String[] withOptionalQuest(boolean isQuestTarget, String... baseOpts) {
        if (!isQuestTarget) return baseOpts;
        String[] out = new String[baseOpts.length + 1];
        out[0] = "Báo cáo nhiệm vụ";
        System.arraycopy(baseOpts, 0, out, 1, baseOpts.length);
        return out;
    }

    public static void handleNpcTalk(PlayerAccount p, int npcTemplateId) {
        p.lastNpcId = npcTemplateId;
        DataMain.NpcTemplateDef npc = DataMain.NPCS.get(npcTemplateId);
        String npcName = npc != null ? npc.name : "NPC";
        String portraitStr = npc != null && npc.portraitFrame > 0 ? String.valueOf(npc.portraitFrame) : "10456";

        if (FeatureFlags.ENABLE_BLACK_STAR_EVENT && BlackStarMapNpcHelper.tryHandleNpcTalk(p, npcTemplateId)) {
            return;
        }
        if (FeatureFlags.ENABLE_HUB_MAPS && HubWorldManager.tryHandleHubNpcTalk(p, npcTemplateId, portraitStr, npcName,
                FeatureFlags.ENABLE_STORY_QUESTS && QuestManager.isQuestTargetNpc(p, npcTemplateId))) {
            return;
        }
        if (npcTemplateId == ForgeSystem.NPC_BABA) { // Bà Hạt Mít (#10 tại #28 Đảo Kame, #79 Siêu Thị, #8, #3, #13)
            if (!FeatureFlags.ENABLE_FORGE && !FeatureFlags.ENABLE_CHARM_SHOP) {
                openNpcMenu(p, npcTemplateId, portraitStr, "Bà Hạt Mít",
                    "Chào " + p.name + ", lò rèn nâng cấp vẫn chưa khai mở.",
                    new String[]{"Đóng"});
                return;
            }
            List<String> babaOpts = new ArrayList<>();
            if (FeatureFlags.ENABLE_CHARM_SHOP && !CharmShopManager.hasClaimedDailyFreeCharm(p)) {
                babaOpts.add("Thưởng Bùa 1h miễn phí");
            }
            if (FeatureFlags.ENABLE_FORGE) {
                Collections.addAll(babaOpts, "Cường hóa", "Khảm tháo đá", "Ghép đá", "Ghép cực quang");
                if (FeatureFlags.ENABLE_SHENRON) babaOpts.add("Ghép Ngọc Rồng");
            }
            if (FeatureFlags.ENABLE_CHARM_SHOP) babaOpts.add("Cửa hàng bùa");
            if (FeatureFlags.ENABLE_FORGE) babaOpts.add("Cửa hàng");
            babaOpts.add("Đóng");
            openNpcMenu(p, npcTemplateId, portraitStr, "Bà Hạt Mít",
                "Chào " + p.name + ", ta giúp cường hóa, khảm đá nâng cấp trang bị và bán Bùa phép.",
                babaOpts.toArray(new String[0]));
            return;
        }
        if (npcTemplateId == 8) { // Quốc Vương Namek (#8 tại #4 Đảo Guru): Mở giới hạn Level (+ Linh Hồn khi mở Forge)
            boolean isQuest8 = FeatureFlags.ENABLE_STORY_QUESTS && QuestManager.isQuestTargetNpc(p, npcTemplateId);
            int curCap = p.getEffectiveLevelCap();
            int nextCap = p.getNextLevelCap();
            long nowMs = System.currentTimeMillis();
            String capNote = curCap >= 80
                ? "Con đã đạt giới hạn tối đa Lv.80."
                : (p.levelCapUnlockUntilMs > nowMs
                    ? ("Đang mở Lv." + nextCap + " (còn " + LevelCapManager.formatRemainDuration(p.levelCapUnlockUntilMs - nowMs) + ").")
                    : ("Giới hạn hiện tại: Lv." + curCap + "/80."));
            if (!FeatureFlags.ENABLE_FORGE) {
                openNpcMenu(p, npcTemplateId, portraitStr, npcName,
                    "Ta giữ bí thuật khai phá giới hạn sức mạnh. " + capNote,
                    withOptionalQuest(isQuest8, "Mở giới hạn", "Đóng"));
            } else {
                openNpcMenu(p, npcTemplateId, portraitStr, npcName,
                    "Ta giữ bí thuật khai phá giới hạn và linh hồn trang bị. " + capNote,
                    withOptionalQuest(isQuest8, "Mở giới hạn", "Linh hồn hóa", "Linh hồn rồng", "Đóng"));
            }
            return;
        }
        if (npcTemplateId == 25) { // Mr. Satan (#25 tại #28 Đảo Kame & #79 Siêu Thị)
            boolean isQuest25 = FeatureFlags.ENABLE_STORY_QUESTS && QuestManager.isQuestTargetNpc(p, npcTemplateId);
            List<String> opts = new ArrayList<>();
            opts.add("Cửa hàng");
            if (!FeatureFlags.ENABLE_HUB_MAPS) {
                if (FeatureFlags.ENABLE_CONSIGNMENT) { opts.add("Ký gửi đồ"); opts.add("Ký gửi cải trang"); }
                if (FeatureFlags.ENABLE_LUCKY_WHEEL) opts.add("Vòng quay may mắn");
            }
            opts.add("Đóng");
            String msg = FeatureFlags.ENABLE_HUB_MAPS
                ? "Haha! Ta là nhà vô địch Mr. Satan — xem Shop Cải trang, Phụ kiện & Giáp Luyện Tập nhé! (Chợ Ký Gửi & Vòng Quay có quầy riêng tại Siêu Thị!)"
                : "Haha! Ta là nhà vô địch Mr. Satan, hãy xem cửa hàng hoặc thử vận may nào!";
            openNpcMenu(p, npcTemplateId, portraitStr, npcName, msg,
                withOptionalQuest(isQuest25, opts.toArray(new String[0])));
            return;
        }
        if (npcTemplateId == 16 && !FeatureFlags.ENABLE_PRIVATE_DUEL_BOSS) { // Thần mèo Karin (#16 tại #17 Tháp Karin)
            boolean isQuest16 = FeatureFlags.ENABLE_STORY_QUESTS && QuestManager.isQuestTargetNpc(p, npcTemplateId);
            openNpcMenu(p, npcTemplateId, portraitStr, npcName,
                "Meow! Leo được lên Tháp Karin là khá lắm, cứ chăm chỉ luyện tập nhé.",
                withOptionalQuest(isQuest16, "Đóng"));
            return;
        }
        if (npcTemplateId == 23) { // Rương đồ
            if (FeatureFlags.ENABLE_STORY_QUESTS && p.mainQuestId == 3 && p.mainQuestStep == 1) {
                p.mainQuestStep = 2;
                p.mainQuestProgress = 0;
                PacketWriter.sendMainQuest(p.conn, p);
                p.save();
            }
            PacketWriter.send(p.conn, 45, null);
            return;
        }
        if (npcTemplateId == 20 || npcTemplateId == 21 || npcIdEquals(npcTemplateId, 22)) { // Cây Đậu thần
            openNpcMenu(p, npcTemplateId, portraitStr, "Đậu thần",
                "Cây đậu thần xanh tốt, sẵn sàng tiếp thêm sinh lực cho con.",
                new String[]{"Thu hoạch", "Nâng cấp", "Đóng"});
            return;
        }

        boolean isQuestTarget = FeatureFlags.ENABLE_STORY_QUESTS && QuestManager.isQuestTargetNpc(p, npcTemplateId);

        if (npcTemplateId == 1 || npcTemplateId == 2 || npcTemplateId == 3) {
            openNpcMenu(p, npcTemplateId, portraitStr, npcName,
                FeatureFlags.ENABLE_STORY_QUESTS ? buildElderGreeting(p) : ("Chào con " + p.name + ", hãy kiên trì rèn luyện nhé."),
                FeatureFlags.ENABLE_STORY_QUESTS
                    ? new String[]{"Nói chuyện", "Hồi phục", "Đóng"}
                    : new String[]{"Hồi phục", "Đóng"});
            return;
        }

        // 1. Phó bản Doanh Trại Độc Nhãn — Cổng vào tại #19 Rừng Karin (Lính canh tháp #35)
        if (npcTemplateId == 35 && p.mapId == DoanhTraiDungeon.ENTRY_NPC_MAP_ID) {
            if (!FeatureFlags.ENABLE_DOANH_TRAI) {
                openNpcMenu(p, npcTemplateId, portraitStr, npcName,
                    "Khu vực Trại Độc Nhãn phía trước đang được phong tỏa.",
                    withOptionalQuest(isQuestTarget, "Đóng"));
                return;
            }
            openNpcMenu(p, npcTemplateId, portraitStr, npcName,
                DoanhTraiDungeon.describeStatusForPlayer(p),
                withOptionalQuest(isQuestTarget, "Vào Phó bản", "Đóng"));
            return;
        }
        // Bên trong Phó bản Doanh Trại Độc Nhãn (#38 Độc nhãn #29 / Lính canh tháp #35, #70 Lính canh tháp #35)
        if ((npcTemplateId == 29 || npcTemplateId == 35) && WorldRegions.isDoanhTraiMap(p.mapId)) {
            openNpcMenu(p, npcTemplateId, portraitStr, npcName,
                DoanhTraiDungeon.describeStatusForPlayer(p),
                withOptionalQuest(isQuestTarget, "Rời Phó bản", "Đóng"));
            return;
        }

        // 1b. Return from Hành tinh Cold (#82 Trạm Đáp Cold / #54 Làng Jingle) -> 3 Trạm Tàu (#76 / #77 / #78)
        if (npcTemplateId == 13 && (p.mapId == 54 || p.mapId == HubExpansionManager.MAP_COLD_HUB)) {
            openNpcMenu(p, npcTemplateId, portraitStr, "NPC Vận chuyển",
                "Hành tinh Cold lạnh thấu xương, chiến binh muốn bay về đâu?",
                withOptionalQuest(isQuestTarget, "Về Trái Đất", "Về Namếc", "Về Xayda", "Đóng"));
            return;
        }

        // 2. 3 Trạm tàu sơ cấp (#8/#20 Brief, #3 Neiru, #13 Ginger): đi lại giữa 3 hành tinh + Hành tinh Cold (#54)
        if (npcTemplateId == 11 || npcTemplateId == 12 || npcTemplateId == 13) {
            if (isQuestTarget) {
                openNpcMenu(p, npcTemplateId, portraitStr, npcName,
                    "Phi thuyền trạm trung chuyển luôn sẵn sàng đưa chiến binh khởi hành!",
                    new String[]{"Báo cáo nhiệm vụ", "Tàu vũ trụ", "Đóng"});
            } else {
                SpaceportCapsuleManager.openStarterSpaceportMenu(p);
            }
            return;
        }

        // 3-4. Boss Khiêu chiến 1v1 (#14/#18/#16) & NPC Vận chuyển vùng (Trunks #41, Shin #42, Trọng tài #26, Bardock #31, Vua Vegeta #9)
        if (FeatureFlags.ENABLE_PRIVATE_DUEL_BOSS
                && PrivateDuelBossManager.tryHandleDuelNpcTalk(p, npcTemplateId, portraitStr, npcName, isQuestTarget)) {
            return;
        }
        if (SpaceportCapsuleManager.tryHandleRegionNpcTalk(p, npcTemplateId, portraitStr, npcName, isQuestTarget)) {
            return;
        }

        // 5. Return NPCs tại Hành tinh Kanassa (#49) & Hành tinh Vampa (#60, #63) -> Về Làng Kakarot (#13, Xayda)
        if ((npcTemplateId == 33 || npcTemplateId == 34) && (p.mapId == 49 || p.mapId == 60 || p.mapId == 63)) {
            openNpcMenu(p, npcTemplateId, portraitStr, npcName,
                "Tàu thoát hiểm luôn sẵn sàng, cậu muốn bay về Làng Kakarot không?",
                withOptionalQuest(isQuestTarget, "Về Kakarot", "Cửa hàng", "Đóng"));
            return;
        }

        // 6. Regular Shop NPCs (Bulma #4, Dende #5, Appule #6, Launch #19)
        if (npcTemplateId == 4 || npcTemplateId == 5 || npcTemplateId == 6 || npcTemplateId == 19) {
            openNpcMenu(p, npcTemplateId, portraitStr, npcName,
                "Xin chào " + p.name + ", hãy chọn võ phục và vật phẩm phù hợp nhé.",
                withOptionalQuest(isQuestTarget, "Cửa hàng", "Đóng"));
            return;
        }

        // 6b. NPC Suno (#36) tại Trạm Đáp Cold (#82) / Làng Jingle (#54): giới thiệu Áo khoác mùa đông chống lạnh
        if (npcTemplateId == 36 && (p.mapId == 54 || p.mapId == HubExpansionManager.MAP_COLD_HUB)) {
            openNpcMenu(p, npcTemplateId, portraitStr, npcName,
                "Hành tinh Cold tuyết phủ quanh năm! Trong trạm tuy ấm áp nhưng bước ra Làng Jingle sẽ bị đóng băng — hãy mua Áo khoác mùa đông (500,000 Vàng) nhé!",
                withOptionalQuest(isQuestTarget, "Cửa hàng", "Đóng"));
            return;
        }

        // 7. Default NPCs (Quy lão Kame, Bora, Thượng đế, Dr. Flappe...)
        openNpcMenu(p, npcTemplateId, portraitStr, npcName,
            "Chào chiến binh " + p.name + ", hãy chăm chỉ luyện tập mỗi ngày nhé.",
            withOptionalQuest(isQuestTarget, "Cửa hàng", "Đóng"));
    }

    private static boolean npcIdEquals(int a, int b) {
        return a == b;
    }

    private static String buildElderGreeting(PlayerAccount p) {
        if (p.mainQuestId == 1 && p.mainQuestStep == 1) {
            return "\"Ồ! Chào con... Ta đã không nghĩ rằng lại có khách đến chơi nơi hẻo lánh này.\"";
        }
        if (p.mainQuestId == 1 && p.mainQuestStep == 5) {
            return "\"Tốt lắm! Con đã biết cách sử dụng đậu thần Senzu rồi đó.\"";
        }
        if (p.mainQuestId == 2 && p.mainQuestStep == 2) {
            return "\"Đòn đánh rất dứt khoát! Ta đã chuẩn bị sẵn một bộ võ phục cho con trong Rương đồ.\"";
        }
        if (p.mainQuestId == 3 && p.mainQuestStep == 6) {
            return "\"Tuyệt vời! Bây giờ con đã sẵn sàng bước ra thế giới rộng lớn rồi!\"";
        }
        return "\"Chào con " + p.name + "! Hãy kiên trì rèn luyện để trở thành chiến binh mạnh nhất nhé!\"";
    }

    public static void handleNpcMenuSelect(PlayerAccount p, int optionIndex) {
        String[] prevOpts = p.lastNpcMenuOpts;
        p.lastNpcMenuOpts = null;
        String chosen = (prevOpts != null && optionIndex >= 0 && optionIndex < prevOpts.length)
            ? prevOpts[optionIndex].trim() : null;
        if (chosen == null || "Đóng".equalsIgnoreCase(chosen)) {
            return;
        }

        int npcId = p.lastNpcId;
        if (FeatureFlags.ENABLE_SHENRON && npcId == DragonShenronManager.SHENRON_NPC_ID && DragonShenronManager.hasActiveSession(p.playerId)) {
            DragonShenronManager.handleWishMenuSelect(p, chosen);
            return;
        }
        DataMain.NpcTemplateDef npc = DataMain.NPCS.get(npcId);
        String npcName = npc != null ? npc.name : "NPC";
        String portraitStr = npc != null && npc.portraitFrame > 0 ? String.valueOf(npc.portraitFrame) : "10456";

        if (FeatureFlags.ENABLE_BLACK_STAR_EVENT && BlackStarMapNpcHelper.tryHandleNpcMenuSelect(p, npcId, chosen)) {
            return;
        }
        if (npcId == ForgeSystem.NPC_BABA) {
            if (FeatureFlags.ENABLE_CHARM_SHOP && "Thưởng Bùa 1h miễn phí".equals(chosen)) {
                CharmShopManager.handleClaimDailyFreeCharm(p);
                return;
            }
            if (FeatureFlags.ENABLE_CHARM_SHOP && "Cửa hàng bùa".equals(chosen)) {
                CharmShopManager.openCharmShop(p);
                return;
            }
            if (!FeatureFlags.ENABLE_FORGE) return;
            if (chosen.startsWith("Cường hóa")) ForgeSystem.openUpgradeUi(p);
            else if (chosen.startsWith("Khảm tháo đá") || chosen.startsWith("Khảm Đá") || chosen.startsWith("Tháo Đá")) ForgeSystem.openSocketStoneUi(p);
            else if (chosen.startsWith("Ghép cực quang") || chosen.startsWith("Ghép Đá Cực Quang")) ForgeSystem.openMergeAuroraUi(p);
            else if (chosen.startsWith("Ghép đá") || chosen.startsWith("Ghép Đá")) ForgeSystem.openMergeStoneUi(p);
            else if (FeatureFlags.ENABLE_SHENRON && chosen.startsWith("Ghép Ngọc Rồng")) DragonBallFusionManager.openRegularFusionUi(p);
            else if (chosen.startsWith("Cửa hàng")) ShopManager.openBabaForgeShop(p);
            return;
        }
        if (npcId == 8) {
            if ("Báo cáo nhiệm vụ".equals(chosen)) {
                if (!FeatureFlags.ENABLE_STORY_QUESTS) return;
                String reply = QuestManager.handleQuestStepOrTurnIn(p, npcId);
                if (reply != null) openNpcMenu(p, npcId, portraitStr, npcName, reply, new String[]{"Đóng"});
                return;
            }
            if (chosen.startsWith("Mở giới hạn")) {
                LevelCapManager.openGuruLevelCapMenu(p, portraitStr, npcName);
                return;
            }
            if (chosen.startsWith("Mở thường")) {
                LevelCapManager.handleGuruNormalUnlock(p, portraitStr, npcName);
                return;
            }
            if (chosen.startsWith("Mở nhanh")) {
                LevelCapManager.handleGuruInstantUnlock(p, portraitStr, npcName);
                return;
            }
            if (!FeatureFlags.ENABLE_FORGE) return;
            if (chosen.equalsIgnoreCase("Linh hồn hóa") || chosen.startsWith("Linh Hồn Hóa")) {
                ForgeSystem.openSoulAwakenUi(p);
                return;
            }
            if (chosen.equalsIgnoreCase("Linh hồn rồng") || chosen.startsWith("Ép Linh Hồn") || chosen.startsWith("Khảm Linh Hồn")) {
                ForgeSystem.openSocketSoulUi(p);
                return;
            }
            return;
        }
        if (npcId == 20 || npcId == 21 || npcId == 22) {
            if ("Thu hoạch".equals(chosen)) {
                int slot = p.addItemToBag(new PlayerAccount.ItemInst(193, 5));
                p.magicTreeLastHarvestMs = System.currentTimeMillis();
                PacketWriter.sendBagItems(p.conn, p);
                PacketWriter.sendItemShortcuts(p.conn, p);
                sendMagicTreeInfo(p.conn, p, npcId);
                PacketWriter.sendToast(p.conn, slot >= 0 ? "Thu hoạch được 5 Đậu thần cấp 1!" : "Hành trang đã đầy!");
                QuestManager.incrementDaily(p, 2, 1);
                if (p.mainQuestId == 1 && p.mainQuestStep == 2) {
                    p.mainQuestStep = 3;
                    p.mainQuestProgress = 0;
                    PacketWriter.sendMainQuest(p.conn, p);
                }
                p.save();
            } else if ("Nâng cấp".equals(chosen)) {
                PacketWriter.sendToast(p.conn, "Cây đậu thần hiện đang ở Cấp 1 (5/5 hạt).");
            }
            return;
        }

        if (npcId == 1 || npcId == 2 || npcId == 3) {
            if ("Nói chuyện".equals(chosen)) {
                String reply = QuestManager.handleQuestStepOrTurnIn(p, npcId);
                if (reply != null) {
                    openNpcMenu(p, npcId, portraitStr, npcName, reply, new String[]{"Đóng"});
                } else {
                    QuestManager.QuestView qv = QuestManager.buildMainQuestView(p);
                    openNpcMenu(p, npcId, portraitStr, npcName,
                        "\"Nhiệm vụ hiện tại: " + qv.title + " - " + qv.steps[qv.curStepIdx][0] + ". Hãy hoàn thành rồi quay lại gặp ta nhé!\"",
                        new String[]{"Đóng"});
                }
            } else if ("Hồi phục".equals(chosen)) {
                healPlayerFull(p);
            }
            return;
        }

        if (FeatureFlags.ENABLE_PRIVATE_DUEL_BOSS && PrivateDuelBossManager.tryHandleDuelNpcSelect(p, npcId, chosen)) {
            return;
        }
        if (FeatureFlags.ENABLE_MARTIAL_ARTS_ARENA && MartialArtsArenaManager.tryHandleArenaNpcSelect(p, npcId, chosen, portraitStr, npcName)) {
            return;
        }
        if (FeatureFlags.ENABLE_HUB_MAPS && HubWorldManager.tryHandleHubNpcSelect(p, npcId, chosen)) {
            return;
        }
        if (SpaceportCapsuleManager.tryHandleRegionNpcSelect(p, npcId, chosen)) {
            return;
        }
        switch (chosen) {
            case "Báo cáo nhiệm vụ": {
                String reply = QuestManager.handleQuestStepOrTurnIn(p, npcId);
                if (reply != null) {
                    openNpcMenu(p, npcId, portraitStr, npcName, reply, new String[]{"Đóng"});
                }
                return;
            }
            case "Tàu vũ trụ":
            case "Tàu vũ trụ (3 hành tinh)":
                SpaceportCapsuleManager.openStarterSpaceportMenu(p);
                return;
            case "Vào Phó bản":
                DoanhTraiDungeon.openOrEnter(p);
                return;
            case "Rời Phó bản":
                DoanhTraiDungeon.leaveDungeon(p, "Bạn đã rời Phó bản Trại Độc Nhãn về Rừng Karin.");
                return;
            case "Đến Hành tinh Cold":
                travelViaNpc(p, FeatureFlags.ENABLE_HUB_MAPS ? HubExpansionManager.MAP_COLD_HUB : 54, 480f);
                return;
            case "Về Trái Đất":
                travelViaNpc(p, FeatureFlags.ENABLE_HUB_MAPS ? HubWorldManager.MAP_SPACEPORT_EARTH : 8,
                    FeatureFlags.ENABLE_HUB_MAPS ? HubWorldManager.SPACEPORT_SPAWN_X : 2790f);
                return;
            case "Về Namếc":
                travelViaNpc(p, FeatureFlags.ENABLE_HUB_MAPS ? HubWorldManager.MAP_SPACEPORT_NAMEK : 3,
                    FeatureFlags.ENABLE_HUB_MAPS ? HubWorldManager.SPACEPORT_SPAWN_X : 3100f);
                return;
            case "Về Xayda":
            case "Về Kakarot":
            case "Về Làng Kakarot (Xayda)":
                travelViaNpc(p, FeatureFlags.ENABLE_HUB_MAPS ? HubWorldManager.MAP_SPACEPORT_XAYDA : 13,
                    FeatureFlags.ENABLE_HUB_MAPS ? HubWorldManager.SPACEPORT_SPAWN_X : 2500f);
                return;
            case "Cửa hàng":
                if (npcId == 25 && FeatureFlags.ENABLE_FORGE) {
                    ShopManager.openSatanShop(p);
                } else if (npcId == 36 && (p.mapId == 54 || p.mapId == HubExpansionManager.MAP_COLD_HUB)) {
                    ShopManager.openJingleColdShop(p);
                } else {
                    ShopManager.openClassShop(p);
                }
                return;
            case "Ký gửi đồ":
                if (npcId == 25 && FeatureFlags.ENABLE_CONSIGNMENT) ConsignmentManager.openConsignment(p, ConsignmentManager.CMD_EQUIP);
                return;
            case "Ký gửi cải trang":
                if (npcId == 25 && FeatureFlags.ENABLE_CONSIGNMENT) ConsignmentManager.openConsignment(p, ConsignmentManager.CMD_SKIN);
                return;
            case "Vòng quay may mắn":
                if (npcId == 25 && FeatureFlags.ENABLE_LUCKY_WHEEL) LuckyWheelManager.openWheel(p);
                return;
            default:
                return;
        }
    }

    static void travelViaNpc(PlayerAccount p, int targetMapId, float targetX) {
        if (!FeatureFlags.ENABLE_ENDGAME_EXPANSION_REGIONS && WorldRegions.isEndgameExpansionMap(targetMapId)) {
            PacketWriter.sendToast(p.conn, "Cánh cổng tới Hành tinh Kanassa / Vampa đang phong ấn — sẽ mở khi ra bản mở rộng Lv.80 → Lv.150!");
            return;
        }
        String gateMsg = QuestManager.checkMapGateReason(p, targetMapId);
        if (gateMsg != null) {
            PacketWriter.sendToast(p.conn, gateMsg);
            return;
        }
        if (!SpaceportCapsuleManager.canUseShip(p)) return;
        DataMain.MapDef md = DataMain.MAPS.get(targetMapId);
        if (md == null) return;
        p.shipMenu = null;
        float sx = Math.max(160f, Math.min(md.pixelW - 160f, targetX));
        float sy = md.findGroundY(sx) + 68f;
        joinZoneAndSendMap(p, targetMapId, pickZoneForMapChange(targetMapId), sx, sy, true);
    }

    static void healPlayerFull(PlayerAccount p) {
        boolean wasDead = (p.hp <= 0);
        ZoneInstance z = getZone(p.mapId, p.zoneId);
        if (wasDead) {
            ensureHumanFormOnRevive(z, p);
        }
        p.hp = p.maxHp;
        p.mp = p.maxMp;
        p.stamina = p.maxStamina;
        PacketWriter.send(p.conn, 52, out -> {
            out.writeByte(11);
            out.writeInt(p.stamina);
            out.writeInt(p.maxStamina);
        });
        PacketWriter.sendHpMpUpdate(p.conn, p);
        if (wasDead) {
            PacketWriter.send(p.conn, 30, out -> out.writeByte(0));
            z.broadcast(17, out -> { out.writeByte(1); out.writeInt(p.playerId); });
        } else {
            z.broadcast(17, out -> { out.writeByte(0); out.writeInt(p.playerId); });
        }
        PacketWriter.sendToast(p.conn, "Đã hồi phục 100% HP, KI và Thể lực!");
        p.save();
    }

    static void openNpcMenu(PlayerAccount p, int npcId, String avatar, String title, String text, String[] options) {
        p.lastNpcMenuOpts = options;
        PacketWriter.send(p.conn, 54, out -> {
            out.writeByte(1);
            out.writeInt(npcId);
            out.writeUTF(avatar);
            out.writeUTF(title);
            out.writeUTF(text);
            out.writeByte(options.length);
            for (String op : options) out.writeUTF(op);
        });
    }
}
