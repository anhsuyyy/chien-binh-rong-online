package tlr.server;

import java.util.ArrayList;
import java.util.List;

/**
 * Điều phối 7 Map Hub Mở Rộng (#82..#88):
 *  - Nhóm 1 (4 Hub Vùng Quái/Endgame): #82 Trạm Đáp Hành Tinh Cold, #83 Trạm Đáp Hành Tinh Vampa,
 *    #84 Hang Trú Ẩn Namek (Chiến trường Fide), #85 Tiền Đồn Kanassa.
 *  - Nhóm 3 (3 Hub Đặc Trưng Dragon Ball / NRO): #86 Phòng Tập Thời Gian,
 *    #87 Hành Tinh Thần Hủy Diệt, #88 Doanh Trại Bang Hội.
 * Toàn bộ 7 Hub có 0 quái tấn công, tuân thủ <= 400 dòng đơn nhiệm.
 */
public final class HubExpansionManager {
    public static final int MAP_COLD_HUB       = 82;
    public static final int MAP_VAMPA_HUB      = 83;
    public static final int MAP_NAMEK_HIDEOUT  = 84;
    public static final int MAP_KANASSA_HUB    = 85;
    public static final int MAP_TIME_CHAMBER   = 86;
    public static final int MAP_BEERUS_PLANET  = 87;
    public static final int MAP_CLAN_HALL      = 88;

    public static final float EXPANSION_FLOOR_Y = 250f;

    private HubExpansionManager() {}

    public static boolean isExpansionHubMap(int mapId) {
        return mapId >= MAP_COLD_HUB && mapId <= MAP_CLAN_HALL;
    }

    /** Đăng ký cổng kết nối, NPC và máy đo lực đấm cho 7 Hub mở rộng (#82..#88). */
    public static void registerExpansionHubs() {
        if (!FeatureFlags.ENABLE_HUB_MAPS) return;

        // 1. #82 Trạm Đáp Hành Tinh Cold (ấm áp, 0 quái, nối phải <-> #54 Làng Jingle)
        WorldConfig.linkMaps(MAP_COLD_HUB, 54);
        WorldConfig.addNpcOnSurface(MAP_COLD_HUB, 13,  680f, EXPANSION_FLOOR_Y); // Tàu vũ trụ (Về 3 Trạm Tàu)
        WorldConfig.addNpcOnSurface(MAP_COLD_HUB, 36, 1260f, EXPANSION_FLOOR_Y); // Suno (Shop Áo khoác & NV 33..36)

        // 2. #83 Trạm Đáp Hành Tinh Vampa (Hang Tàu Cheelai & Lemo, 0 quái, nối phải <-> #60 Đồi hoang)
        WorldConfig.linkMaps(MAP_VAMPA_HUB, 60);
        WorldConfig.addNpcOnSurface(MAP_VAMPA_HUB, 34,  780f, EXPANSION_FLOOR_Y); // Cheelai (Về Xayda + Tắt Núi Vampa)
        WorldConfig.addNpcOnSurface(MAP_VAMPA_HUB, 33, 1280f, EXPANSION_FLOOR_Y); // Lemo (Hồi phục & Shop)

        // 3. #84 Hang Trú Ẩn Namek (Chốt hồi sức giữa #2 Thị trấn Neiru <-> #23 Cao nguyên Nazin)
        WorldConfig.linkMaps(2, MAP_NAMEK_HIDEOUT);
        WorldConfig.linkMaps(MAP_NAMEK_HIDEOUT, 23);
        WorldConfig.addNpcOnSurface(MAP_NAMEK_HIDEOUT, 4,  820f, EXPANSION_FLOOR_Y); // Bulma (Hang Capsule: Hồi phục, Shop, Tàu)
        WorldConfig.addNpcOnSurface(MAP_NAMEK_HIDEOUT, 5, 1360f, EXPANSION_FLOOR_Y); // Dende (Hồi năng lượng Namek & Shop)

        // 4. #85 Tiền Đồn Kanassa (0 quái, nối phải <-> #49 Thung lũng Kanassa)
        WorldConfig.linkMaps(MAP_KANASSA_HUB, 49);
        WorldConfig.addNpcOnSurface(MAP_KANASSA_HUB, 34,  780f, EXPANSION_FLOOR_Y); // Cheelai (Tàu về Xayda & Shop)
        WorldConfig.addNpcOnSurface(MAP_KANASSA_HUB, 31, 1320f, EXPANSION_FLOOR_Y); // Bardock (Chỉ huy tiền đồn)

        // 5. #86 Phòng Tập Thời Gian (Vào qua Mr. Popo #17 ở #18 Thần Điện; cổng trái đi bộ về #18)
        WorldConfig.linkCustomPortal(MAP_TIME_CHAMBER, 180f, EXPANSION_FLOOR_Y, 18, 820f, 343f, false);
        WorldConfig.addNpcOnSurface(MAP_TIME_CHAMBER, 17, 620f, EXPANSION_FLOOR_Y); // Mr. Popo
        WorldConfig.addFixedMobs(MAP_TIME_CHAMBER, 95, 1, new float[]{1320f, 1740f, 2160f});

        // 6. #87 Hành Tinh Thần Hủy Diệt (Vào qua Thiên Sứ Whis #43 ở #18 Thần Điện)
        WorldConfig.addNpcOnSurface(MAP_BEERUS_PLANET, 43, 820f, EXPANSION_FLOOR_Y); // Thiên Sứ Whis
        WorldConfig.addFixedMobs(MAP_BEERUS_PLANET, 95, 1, new float[]{1660f, 2060f});

        // 7. #88 Doanh Trại Bang Hội (Vào qua #29 Quản Lý Bang ở #79 Siêu Thị; cổng trái đi bộ về #79)
        WorldConfig.linkCustomPortal(MAP_CLAN_HALL, 180f, EXPANSION_FLOOR_Y,
            HubWorldManager.MAP_SUPERMARKET, 2890f, 250f, false);
        List<WorldConfig.WaypointSpec> clanHallWps = WorldConfig.MAP_WAYPOINTS.get(MAP_CLAN_HALL);
        if (clanHallWps != null && !clanHallWps.isEmpty()) {
            clanHallWps.get(clanHallWps.size() - 1).destX = ClanHallInstanceManager.EXIT_SUPERMARKET_X;
        }
        WorldConfig.addNpcOnSurface(MAP_CLAN_HALL, HubWorldManager.NPC_CLAN_ADMIN, 680f, EXPANSION_FLOOR_Y);
        WorldConfig.addFixedMobs(MAP_CLAN_HALL, 95, 1, new float[]{1360f, 1740f, 2120f});
    }

    /** Xử lý nói chuyện với các NPC thuộc 7 Hub Mở Rộng & lối vào từ #18 Thần Điện. */
    public static boolean tryHandleExpansionNpcTalk(
            PlayerAccount p, int npcTemplateId, String portraitStr, String npcName, boolean isQuestTarget) {
        if (!FeatureFlags.ENABLE_HUB_MAPS || p == null) return false;

        // #84 Hang Trú Ẩn Namek: Bulma (#4) & Dende (#5) hồi phục 100% trước khi đánh Fide/Ginyu
        if (p.mapId == MAP_NAMEK_HIDEOUT && (npcTemplateId == 4 || npcTemplateId == 5)) {
            if (npcTemplateId == 4) {
                NpcDialogueManager.openNpcMenu(p, npcTemplateId, portraitStr, npcName,
                    "Hang trú ẩn Capsule an toàn tuyệt đối! Nghỉ ngơi hồi sức rồi hãy tiến ra Chiến trường Fide nhé.",
                    NpcDialogueManager.withOptionalQuest(isQuestTarget, "Hồi phục", "Cửa hàng", "Tàu vũ trụ", "Đóng"));
            } else {
                NpcDialogueManager.openNpcMenu(p, npcTemplateId, portraitStr, npcName,
                    "Ta là Dende! Hãy để ta dùng phép hồi phục Namek giúp cậu lấy lại toàn bộ sinh lực trước trận chiến!",
                    NpcDialogueManager.withOptionalQuest(isQuestTarget, "Hồi phục", "Cửa hàng", "Đóng"));
            }
            return true;
        }

        // #83 Trạm Đáp Vampa: Cheelai (#34) & Lemo (#33)
        if (p.mapId == MAP_VAMPA_HUB && (npcTemplateId == 34 || npcTemplateId == 33)) {
            if (npcTemplateId == 34) {
                NpcDialogueManager.openNpcMenu(p, npcTemplateId, portraitStr, npcName,
                    "Chào mừng tới Hang Tàu Vampa! Cậu muốn bay thẳng tới Núi Vampa hay quay về Trạm tàu Xayda?",
                    NpcDialogueManager.withOptionalQuest(isQuestTarget, "Tới Núi Vampa", "Về Kakarot", "Cửa hàng", "Đóng"));
            } else {
                NpcDialogueManager.openNpcMenu(p, npcTemplateId, portraitStr, npcName,
                    "Ta vừa nấu xong bữa nóng hổi tại trại Vampa! Ăn chút hồi sức rồi hãy ra săn Broly nhé.",
                    NpcDialogueManager.withOptionalQuest(isQuestTarget, "Hồi phục", "Về Kakarot", "Cửa hàng", "Đóng"));
            }
            return true;
        }

        // #85 Tiền Đồn Kanassa: Cheelai (#34) & Bardock (#31)
        if (p.mapId == MAP_KANASSA_HUB && (npcTemplateId == 34 || npcTemplateId == 31)) {
            if (npcTemplateId == 34) {
                NpcDialogueManager.openNpcMenu(p, npcTemplateId, portraitStr, npcName,
                    "Tiền đồn Kanassa luôn có phi thuyền sẵn sàng đưa cậu về Trạm tàu Xayda bất cứ lúc nào.",
                    NpcDialogueManager.withOptionalQuest(isQuestTarget, "Về Kakarot", "Cửa hàng", "Đóng"));
            } else {
                NpcDialogueManager.openNpcMenu(p, npcTemplateId, portraitStr, npcName,
                    "Đây là Tiền Đồn Kanassa an toàn. Bước qua cổng phải là Thung lũng Kanassa, hãy chuẩn bị kỹ trước khi xuất kích!",
                    NpcDialogueManager.withOptionalQuest(isQuestTarget, "Hồi phục", "Về Kakarot", "Đóng"));
            }
            return true;
        }

        // #18 Thần Điện <-> #86 Phòng Tập Thời Gian (Mr. Popo #17)
        if (npcTemplateId == 17 && (p.mapId == 18 || p.mapId == MAP_TIME_CHAMBER)) {
            if (p.mapId == 18) {
                NpcDialogueManager.openNpcMenu(p, npcTemplateId, portraitStr, npcName,
                    "Một ngày bên ngoài bằng một năm trong Phòng Tập Thời Gian! Chiến binh muốn vào luyện tập không?",
                    NpcDialogueManager.withOptionalQuest(isQuestTarget, "Vào Phòng Tập Thời Gian", "Hồi phục", "Đóng"));
            } else {
                NpcDialogueManager.openNpcMenu(p, npcTemplateId, portraitStr, npcName,
                    "Phòng Tập Thời Gian có sẵn 3 Máy đo lực đấm để thử sức! Cậu muốn hồi sức hay quay lại Thần Điện?",
                    NpcDialogueManager.withOptionalQuest(isQuestTarget, "Hồi phục", "Quay về Thần Điện", "Đóng"));
            }
            return true;
        }

        // #18 Thần Điện <-> #87 Hành Tinh Thần Hủy Diệt (Thiên Sứ Whis #43)
        if (npcTemplateId == 43 && (p.mapId == 18 || p.mapId == MAP_BEERUS_PLANET)) {
            if (p.mapId == 18) {
                NpcDialogueManager.openNpcMenu(p, npcTemplateId, portraitStr, npcName,
                    "Ồ, ta là Thiên Sứ Whis! Cậu có muốn theo ta tới Hành Tinh Thần Hủy Diệt để tu luyện cảnh giới mới không?",
                    NpcDialogueManager.withOptionalQuest(isQuestTarget, "Đến Hành Tinh Thần Hủy Diệt", "Đóng"));
            } else {
                NpcDialogueManager.openNpcMenu(p, npcTemplateId, portraitStr, npcName,
                    "Đây là Hành Tinh Thần Hủy Diệt thanh tịnh của Ngài Beerus! Hãy giữ trật tự khi luyện tập nhé.",
                    NpcDialogueManager.withOptionalQuest(isQuestTarget, "Hồi phục", "Quay về Thần Điện", "Đóng"));
            }
            return true;
        }

        // #88 Doanh Trại Bang Hội: Quản Lý Bang (#29)
        if (npcTemplateId == HubWorldManager.NPC_CLAN_ADMIN && p.mapId == MAP_CLAN_HALL) {
            List<String> opts = new ArrayList<>();
            opts.add("Quay về Siêu Thị");
            opts.add("Hồi phục");
            if (FeatureFlags.ENABLE_CLAN_SYSTEM) opts.add("Danh sách Bang Hội");
            if (FeatureFlags.ENABLE_IN_GAME_RANKINGS) opts.add("Bảng Xếp Hạng");
            if (FeatureFlags.ENABLE_MAILBOX) opts.add("Hòm Thư");
            if (FeatureFlags.ENABLE_WELFARE) opts.add("Phúc Lợi");
            if (FeatureFlags.ENABLE_PASSWORD2) opts.add("Mật khẩu cấp 2");
            opts.add("Đóng");
            NpcDialogueManager.openNpcMenu(p, npcTemplateId, portraitStr, "Quản Lý Bang",
                "Chào mừng tới Doanh Trại Bang Hội! Nơi anh em cùng Bang tụ họp, thử sức Máy đo lực đấm và quản lý Bang.",
                opts.toArray(new String[0]));
            return true;
        }
        return false;
    }

    /** Xử lý chọn nút menu của các Hub mở rộng (#82..#88). */
    public static boolean tryHandleExpansionNpcSelect(PlayerAccount p, int npcId, String chosen) {
        if (!FeatureFlags.ENABLE_HUB_MAPS || p == null || chosen == null) return false;
        switch (chosen) {
            case "Hồi phục":
                if (p.mapId == MAP_NAMEK_HIDEOUT || p.mapId == MAP_VAMPA_HUB || p.mapId == MAP_KANASSA_HUB
                        || p.mapId == MAP_TIME_CHAMBER || p.mapId == MAP_BEERUS_PLANET
                        || p.mapId == MAP_CLAN_HALL || (p.mapId == 18 && npcId == 17)) {
                    NpcDialogueManager.healPlayerFull(p);
                    return true;
                }
                return false;
            case "Tới Núi Vampa":
                if (npcId == 34 && p.mapId == MAP_VAMPA_HUB) {
                    NpcDialogueManager.travelViaNpc(p, 63, 430f);
                    return true;
                }
                return false;
            case "Vào Phòng Tập Thời Gian":
                if (npcId == 17 && p.mapId == 18) {
                    NpcDialogueManager.travelViaNpc(p, MAP_TIME_CHAMBER, 420f);
                    return true;
                }
                return false;
            case "Đến Hành Tinh Thần Hủy Diệt":
                if (npcId == 43 && p.mapId == 18) {
                    NpcDialogueManager.travelViaNpc(p, MAP_BEERUS_PLANET, 560f);
                    return true;
                }
                return false;
            case "Quay về Thần Điện":
                if ((npcId == 17 && p.mapId == MAP_TIME_CHAMBER) || (npcId == 43 && p.mapId == MAP_BEERUS_PLANET)) {
                    NpcDialogueManager.travelViaNpc(p, 18, npcId == 43 ? 1780f : 820f);
                    return true;
                }
                return false;
            case "Về Doanh Trại Bang Hội":
                if (npcId == HubWorldManager.NPC_CLAN_ADMIN && p.mapId == HubWorldManager.MAP_SUPERMARKET) {
                    ClanHallInstanceManager.enterClanHall(p);
                    return true;
                }
                return false;
            case "Quay về Siêu Thị":
                if (npcId == HubWorldManager.NPC_CLAN_ADMIN && p.mapId == MAP_CLAN_HALL) {
                    NpcDialogueManager.travelViaNpc(p, HubWorldManager.MAP_SUPERMARKET, 2580f);
                    return true;
                }
                return false;
            default:
                return false;
        }
    }
}
