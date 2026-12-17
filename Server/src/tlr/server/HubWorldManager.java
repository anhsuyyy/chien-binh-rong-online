package tlr.server;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * Điều phối 6 Map Hub An Toàn (#76..#81: 3 Trạm Tàu Vũ Trụ, Siêu Thị, Căn Cứ Tương Lai, Doanh Trại Ma Giới),
 * NPC Siêu Thị (#37 Uron, #38 Ký Gửi, #28 Vòng Quay, #29 Quản Lý Bang), và luật Safe Zone >= 500px quanh NPC (<= 260 dòng).
 */
public final class HubWorldManager {
    public static final int MAP_SPACEPORT_EARTH = 76;
    public static final int MAP_SPACEPORT_NAMEK = 77;
    public static final int MAP_SPACEPORT_XAYDA = 78;
    public static final int MAP_SUPERMARKET     = 79;
    public static final int MAP_FUTURE_HUB      = 80;
    public static final int MAP_MAGIOI_HUB      = 81;

    public static final int NPC_URON        = 37;
    public static final int NPC_CONSIGNMENT = 38;
    public static final int NPC_LUCKY_WHEEL = 28;
    public static final int NPC_CLAN_ADMIN  = 29;
    public static final int NPC_TURTLE      = 30;

    public static final float SPACEPORT_FLOOR_Y = 240f;
    public static final float SPACEPORT_NPC_X   = 760f;
    public static final float SPACEPORT_OMEGA_X = 1660f;
    public static final float SPACEPORT_SPAWN_X = 520f;
    public static final float NPC_SAFE_ZONE_RADIUS = 500f;

    private HubWorldManager() {}

    public static boolean isSpaceportMap(int mapId) {
        return mapId == MAP_SPACEPORT_EARTH || mapId == MAP_SPACEPORT_NAMEK || mapId == MAP_SPACEPORT_XAYDA;
    }

    public static boolean isHubMap(int mapId) {
        return (mapId >= MAP_SPACEPORT_EARTH && mapId <= MAP_MAGIOI_HUB)
            || HubExpansionManager.isExpansionHubMap(mapId);
    }

    public static boolean isSafeNoMobHub(int mapId) {
        return mapId == 17 || mapId == 18 || mapId == 28 || mapId == 35 || isHubMap(mapId);
    }

    public static int spaceportMapForClass(byte classId) {
        if (WorldConfig.isXaydaClass(classId)) return MAP_SPACEPORT_XAYDA;
        if (WorldConfig.isNamekClass(classId)) return MAP_SPACEPORT_NAMEK;
        return MAP_SPACEPORT_EARTH;
    }

    public static String spaceportNameForClass(byte classId) {
        if (WorldConfig.isXaydaClass(classId)) return "Trạm tàu Xayda";
        if (WorldConfig.isNamekClass(classId)) return "Trạm tàu Namếc";
        return "Trạm tàu Trái Đất";
    }

    /** Đăng ký toàn bộ cổng kết nối và NPC của 6 Map Hub (#76..#81) + Turtle (#30) trên Đảo Kame. */
    public static void registerHubsPortalsAndNpcs() {
        if (!FeatureFlags.ENABLE_HUB_MAPS) return;

        // 1. Cổng từ đầu 3 Làng (#8, #3, #13) vào 3 Trạm Tàu Vũ Trụ (#76, #77, #78)
        WorldConfig.linkCustomPortal(8, 1100f, 285f, MAP_SPACEPORT_EARTH, 220f, SPACEPORT_FLOOR_Y, true);
        WorldConfig.linkCustomPortal(3,  840f, 329f, MAP_SPACEPORT_NAMEK, 220f, SPACEPORT_FLOOR_Y, true);
        WorldConfig.linkCustomPortal(13, 1080f, 356f, MAP_SPACEPORT_XAYDA, 220f, SPACEPORT_FLOOR_Y, true);

        // 2. Cổng 2 Hub cốt truyện: Căn Cứ Tương Lai (#80 -> #20) & Doanh Trại Ma Giới (#81 -> #72)
        WorldConfig.linkMaps(MAP_FUTURE_HUB, 20);
        WorldConfig.linkMaps(MAP_MAGIOI_HUB, 72);

        // 3. NPC trong 3 Trạm Tàu (#76/#77/#78): Kỹ sư hành tinh (Omega #32 do BlackStarMapNpcHelper đặt ở cả 3 trạm)
        WorldConfig.addNpcOnSurface(MAP_SPACEPORT_EARTH, 11, SPACEPORT_NPC_X, SPACEPORT_FLOOR_Y);
        WorldConfig.addNpcOnSurface(MAP_SPACEPORT_NAMEK, 12, SPACEPORT_NPC_X, SPACEPORT_FLOOR_Y);
        WorldConfig.addNpcOnSurface(MAP_SPACEPORT_XAYDA, 13, SPACEPORT_NPC_X, SPACEPORT_FLOOR_Y);

        // 4. NPC trong #79 Siêu Thị (3000x1520, sàn y=250 — Trung tâm Mua bán, Bùa, Ký gửi, Vòng quay & Bang hội)
        float mY = 250f;
        WorldConfig.addNpcOnSurface(MAP_SUPERMARKET, 11,  240f, mY);  // Tiến sĩ Brief (Phi thuyền về 3 Trạm Tàu)
        WorldConfig.addNpcOnSurface(MAP_SUPERMARKET,  4,  520f, mY);  // Bulma (Shop Trái Đất)
        WorldConfig.addNpcOnSurface(MAP_SUPERMARKET,  5,  800f, mY);  // Dende (Shop Namếc)
        WorldConfig.addNpcOnSurface(MAP_SUPERMARKET,  6, 1080f, mY);  // Appule (Shop Xayda)
        WorldConfig.addNpcOnSurface(MAP_SUPERMARKET, 10, 1360f, mY);  // Bà Hạt Mít (Cửa hàng Bùa & Đập đồ)
        WorldConfig.addNpcOnSurface(MAP_SUPERMARKET, 25, 1640f, mY);  // Mr. Satan (Cải trang, Phụ kiện, Giáp LT)
        WorldConfig.addNpcOnSurface(MAP_SUPERMARKET, NPC_URON,        1920f, mY); // Uron (Sách Kỹ Năng & Hỗ trợ)
        WorldConfig.addNpcOnSurface(MAP_SUPERMARKET, NPC_CONSIGNMENT, 2200f, mY); // Ký Gửi (Chợ Vàng cmd=33 & Ngọc cmd=111)
        WorldConfig.addNpcOnSurface(MAP_SUPERMARKET, NPC_LUCKY_WHEEL, 2480f, mY); // Vòng Quay (cmd=19)
        WorldConfig.addNpcOnSurface(MAP_SUPERMARKET, NPC_CLAN_ADMIN,  2760f, mY); // Quản Lý Bang (Bang Hội, BXH, Phúc Lợi, MK2)

        // 5. NPC & Máy đo lực đấm trong #80 Căn Cứ Tương Lai (2560x1360, sàn y=250, 0 quái)
        WorldConfig.addNpcOnSurface(MAP_FUTURE_HUB, 41,  680f, 250f); // Trunks Tương Lai
        WorldConfig.addNpcOnSurface(MAP_FUTURE_HUB, 19, 1160f, 250f); // Launch
        WorldConfig.addFixedMobs(MAP_FUTURE_HUB, 95, 1, new float[]{1680f, 2020f});

        // 6. NPC trong #81 Doanh Trại Ma Giới (2560x1360, sàn y=270, 0 quái)
        WorldConfig.addNpcOnSurface(MAP_MAGIOI_HUB, 42, 880f, 270f);  // Thần Vũ Trụ Shin

        // 7. Thêm Turtle (#30) làm bạn cạnh Quy lão Kame trên #28 Đảo Kame (Hub Biển An Toàn 0 quái)
        WorldConfig.addNpcOnSurface(28, NPC_TURTLE, 1560f, 360f);

        // 8. Đăng ký 7 Hub Mở Rộng (#82..#88: Cold, Vampa, Hang Namek, Kanassa, Phòng Tập, Beerus, Doanh Trại Bang)
        HubExpansionManager.registerExpansionHubs();
    }

    /**
     * Luật 2 lớp Safe Zone >= 500px quanh mọi NPC trên toàn bộ bản đồ quái:
     *  - Dọn sạch quái thường/bay trên mọi Map Hub an toàn (#28, #76..#81...).
     *  - Tự động loại trừ mọi quái tấn công nằm trong bán kính < 500px theo trục X quanh bất kỳ NPC nào
     *    (bảo vệ cả cụm NPC đầu map lẫn NPC đứng trước công trình giữa map như Quốc Vương Namek tại #4 Đảo Guru).
     */
    public static void enforceNpcSafeZones() {
        if (!FeatureFlags.ENABLE_HUB_MAPS) return;
        for (Integer mapIdObj : new ArrayList<>(WorldConfig.MAP_MOBS.keySet())) {
            int mapId = mapIdObj;
            List<WorldConfig.MobSpawnSpec> mobs = WorldConfig.MAP_MOBS.get(mapId);
            if (mobs == null || mobs.isEmpty()) continue;

            if (isSafeNoMobHub(mapId)) {
                mobs.removeIf(m -> m.mobTemplateId != 20 && m.mobTemplateId != 95);
                continue;
            }
            List<WorldConfig.NpcSpawnSpec> npcs = WorldConfig.MAP_NPCS.get(mapId);
            if (npcs == null || npcs.isEmpty()) continue;

            Iterator<WorldConfig.MobSpawnSpec> it = mobs.iterator();
            while (it.hasNext()) {
                WorldConfig.MobSpawnSpec m = it.next();
                if (m.mobTemplateId == 20 || m.mobTemplateId == 95) continue;
                for (WorldConfig.NpcSpawnSpec n : npcs) {
                    if (Math.abs(m.x - n.x) < NPC_SAFE_ZONE_RADIUS) {
                        it.remove();
                        break;
                    }
                }
            }
        }
    }

    /** Xử lý nói chuyện với các NPC mới tại Siêu Thị (#79) & Turtle (#30 tại #28 Đảo Kame). */
    public static boolean tryHandleHubNpcTalk(
            PlayerAccount p, int npcTemplateId, String portraitStr, String npcName, boolean isQuestTarget) {
        if (!FeatureFlags.ENABLE_HUB_MAPS || p == null) return false;

        if (npcTemplateId == NPC_TURTLE) {
            NpcDialogueManager.openNpcMenu(p, npcTemplateId, portraitStr, "Rùa Biển",
                "Chào chiến binh " + p.name + "! Đảo Kame giờ đã hoàn toàn bình yên, không còn quái vật quấy phá nữa đâu!",
                new String[]{"Đóng"});
            return true;
        }
        if (npcTemplateId == NPC_URON) {
            NpcDialogueManager.openNpcMenu(p, npcTemplateId, portraitStr, "Uron",
                "Chào mừng tới quầy Sách Kỹ Năng & Vật Phẩm Hỗ Trợ của Uron tại Siêu Thị!",
                NpcDialogueManager.withOptionalQuest(isQuestTarget, "Cửa hàng Uron", "Đóng"));
            return true;
        }
        if (npcTemplateId == NPC_CONSIGNMENT) {
            List<String> opts = new ArrayList<>();
            if (FeatureFlags.ENABLE_CONSIGNMENT) {
                opts.add("Ký gửi đồ");
                opts.add("Ký gửi cải trang");
            }
            opts.add("Đóng");
            NpcDialogueManager.openNpcMenu(p, npcTemplateId, portraitStr, "Ký Gửi",
                "Chào mừng tới Chợ Ký Gửi Offline Siêu Thị! Treo bán đồ bằng Vàng hoặc Cải trang bằng Ngọc ngay cả khi Offline.",
                opts.toArray(new String[0]));
            return true;
        }
        if (npcTemplateId == NPC_LUCKY_WHEEL) {
            List<String> opts = new ArrayList<>();
            if (FeatureFlags.ENABLE_LUCKY_WHEEL) opts.add("Vòng quay may mắn");
            opts.add("Đóng");
            NpcDialogueManager.openNpcMenu(p, npcTemplateId, portraitStr, "Vòng Quay",
                "Thử vận may tại Vòng Quay May Mắn Siêu Thị! Nhiều phần thưởng cực hiếm đang chờ đón.",
                opts.toArray(new String[0]));
            return true;
        }
        if (npcTemplateId == NPC_CLAN_ADMIN && p.mapId == MAP_SUPERMARKET) {
            List<String> opts = new ArrayList<>();
            opts.add("Về Doanh Trại Bang Hội");
            if (FeatureFlags.ENABLE_CLAN_SYSTEM) opts.add("Danh sách Bang Hội");
            if (FeatureFlags.ENABLE_IN_GAME_RANKINGS) opts.add("Bảng Xếp Hạng");
            if (FeatureFlags.ENABLE_MAILBOX) opts.add("Hòm Thư");
            if (FeatureFlags.ENABLE_WELFARE) opts.add("Phúc Lợi");
            if (FeatureFlags.ENABLE_PASSWORD2) opts.add("Mật khẩu cấp 2");
            opts.add("Hướng dẫn Bang Hội");
            opts.add("Đóng");
            NpcDialogueManager.openNpcMenu(p, npcTemplateId, portraitStr, "Quản Lý Bang",
                "Trung tâm Dịch Vụ & Bang Hội Siêu Thị! Bạn muốn mở mục nào?",
                opts.toArray(new String[0]));
            return true;
        }
        return HubExpansionManager.tryHandleExpansionNpcTalk(p, npcTemplateId, portraitStr, npcName, isQuestTarget);
    }

    /** Xử lý chọn nút menu của các NPC Hub mới. */
    public static boolean tryHandleHubNpcSelect(PlayerAccount p, int npcId, String chosen) {
        if (!FeatureFlags.ENABLE_HUB_MAPS || p == null || chosen == null) return false;
        switch (chosen) {
            case "Cửa hàng Uron":
                if (npcId == NPC_URON) ShopManager.openUronSupportShop(p);
                return true;
            case "Ký gửi đồ":
                if ((npcId == NPC_CONSIGNMENT || npcId == 25) && FeatureFlags.ENABLE_CONSIGNMENT) {
                    ConsignmentManager.openConsignment(p, ConsignmentManager.CMD_EQUIP);
                }
                return true;
            case "Ký gửi cải trang":
                if ((npcId == NPC_CONSIGNMENT || npcId == 25) && FeatureFlags.ENABLE_CONSIGNMENT) {
                    ConsignmentManager.openConsignment(p, ConsignmentManager.CMD_SKIN);
                }
                return true;
            case "Vòng quay may mắn":
                if ((npcId == NPC_LUCKY_WHEEL || npcId == 25) && FeatureFlags.ENABLE_LUCKY_WHEEL) {
                    LuckyWheelManager.openWheel(p);
                }
                return true;
            case "Danh sách Bang Hội":
                if (npcId == NPC_CLAN_ADMIN && FeatureFlags.ENABLE_CLAN_SYSTEM) {
                    ClanManager.onPlayerOnline(p);
                    ClanManager.sendClanList(p, "");
                    PacketWriter.sendToast(p.conn, "Đã đồng bộ dữ liệu Bang Hội (mở Tab Chức năng -> Bang Hội để thao tác)!");
                }
                return true;
            case "Bảng Xếp Hạng":
                if (npcId == NPC_CLAN_ADMIN && FeatureFlags.ENABLE_IN_GAME_RANKINGS) {
                    InGameRankingManager.sendCategories(p);
                    PacketWriter.sendToast(p.conn, "Đã đồng bộ Bảng Xếp Hạng (mở Tab Chức năng -> BXH để xem)!");
                }
                return true;
            case "Hòm Thư":
                if (npcId == NPC_CLAN_ADMIN && FeatureFlags.ENABLE_MAILBOX) {
                    MailboxManager.sendInboxAndSent(p);
                    PacketWriter.sendToast(p.conn, "Đã đồng bộ Hòm Thư (mở Tab Chức năng -> Hòm Thư để mở)!");
                }
                return true;
            case "Phúc Lợi":
                if (npcId == NPC_CLAN_ADMIN && FeatureFlags.ENABLE_WELFARE) {
                    WelfareManager.onPlayerOnline(p);
                    PacketWriter.sendToast(p.conn, "Đã đồng bộ Phúc Lợi 4 Tab (mở Tab Chức năng -> Phúc Lợi để nhận)!");
                }
                return true;
            case "Mật khẩu cấp 2":
                if (npcId == NPC_CLAN_ADMIN && FeatureFlags.ENABLE_PASSWORD2) {
                    Password2Manager.onPlayerOnline(p);
                    PacketWriter.sendToast(p.conn, "Đã đồng bộ trạng thái Mật Khẩu Cấp 2 (mở Tab Chức năng -> Mật khẩu cấp 2)!");
                }
                return true;
            case "Hướng dẫn Bang Hội":
                if (npcId == NPC_CLAN_ADMIN) {
                    NpcDialogueManager.openNpcMenu(p, npcId, "302903", "Quản Lý Bang",
                        "Mở Tab Chức Năng -> Bang Hội để lập Bang bằng Ngọc (100/300/800 Ngọc), hiến tài nguyên, nâng 5 Kỹ năng Bang, dùng Rương Bang và mở Phó bản Doanh Trại Độc Nhãn tại Rừng Karin!",
                        new String[]{"Đóng"});
                }
                return true;
            default:
                return HubExpansionManager.tryHandleExpansionNpcSelect(p, npcId, chosen);
        }
    }
}
