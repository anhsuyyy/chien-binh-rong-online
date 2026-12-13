package tlr.server;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Kiểm thử hồi quy trọn bộ 11/11 vùng quái đã quy chuẩn (Trái Đất, Namếc, Xayda, TP Tương Lai, Ma Giới, Cold, Fide, Doanh Trại, Sa mạc Manta, Núi đá & Karin, Vực U Linh)
 * cùng 29 bộ quái mới (#148..#176, animId 164..192) & biến thể Tinh anh / Thủ lĩnh.
 */
public final class MobRebalanceSmokeTest {
    private MobRebalanceSmokeTest() {}

    private static int checks = 0;

    private static void check(boolean cond, String msg) {
        if (!cond) throw new IllegalStateException("MOB_REBALANCE_SMOKE_FAIL: " + msg);
        checks++;
    }

    private static Set<Integer> mobIdsOnMap(int mapId) {
        Set<Integer> ids = new HashSet<>();
        List<WorldConfig.MobSpawnSpec> list = WorldConfig.MAP_MOBS.get(mapId);
        if (list != null) for (WorldConfig.MobSpawnSpec s : list) ids.add(s.mobTemplateId);
        return ids;
    }

    public static int verifyAll(Path root) throws Exception {
        checks = 0;
        Path mobsDir = root.resolve("Assets_Game/02_Quai_Mob");

        // 1. Kiểm tra đủ 29 quái mới (#148..#176: 8 Ma Giới, 8 Cold, 5 Fide, 1 Doanh Trại, 2 Manta, 3 Núi đá & Karin, 2 Vực U Linh), 3 biến thể (0/1/2) và ảnh PNG sạch
        Object[][] newMobs = {
            {148, 164, 1, 10, "164_Vo_si_An_M"},
            {149, 165, 1, 10, "165_Cho_soi_Dia_nguc"},
            {150, 166, 1, 10, "166_Chien_binh_Ma_gioi"},
            {151, 167, 1, 10, "167_Ac_quy_cam_dao"},
            {152, 168, 1, 10, "168_Quy_khong_lo_Ma_gioi"},
            {153, 169, 1, 10, "169_Tuong_quy_Babidi"},
            {154, 170, 2, 8,  "170_Ac_quy_co_canh"},
            {155, 171, 2, 8,  "171_Long_quy_Hac_am"},
            {156, 172, 1, 10, "172_Linh_trinh_sat_Cold"},
            {157, 173, 1, 10, "173_Can_ve_Dao_bang"},
            {158, 174, 1, 10, "174_Tai_tim"},
            {159, 175, 1, 10, "175_Abo"},
            {160, 176, 1, 10, "176_Kado"},
            {161, 177, 2, 8,  "177_Robot_trinh_sat_Cold"},
            {162, 178, 2, 12, "178_Da_xanh"},
            {163, 179, 1, 10, "179_Linh_ban_tia_Cold"},
            {164, 180, 1, 10, "180_Linh_dau_troc"},
            {165, 181, 1, 10, "181_Linh_tai_dai"},
            {166, 182, 1, 10, "182_Linh_vu_tru"},
            {167, 183, 2, 8,  "183_Quy_dau_to"},
            {168, 184, 2, 8,  "184_Doi_da_xanh"},
            {169, 185, 1, 10, "185_Robot_bao_ve"},
            {170, 186, 1, 10, "186_Quy_dat"},
            {171, 187, 1, 10, "187_Quy_dat_me"},
            {172, 188, 1, 10, "188_Bulon"},
            {173, 189, 1, 10, "189_Khung_long_me"},
            {174, 190, 2, 8,  "190_Than_lan_me"},
            {175, 191, 1, 10, "191_Kinkarn"},
            {176, 192, 2, 8,  "192_Quy_chim"}
        };
        for (Object[] row : newMobs) {
            int mid = (Integer) row[0], aid = (Integer) row[1], mv = (Integer) row[2], fc = (Integer) row[3];
            String dirName = (String) row[4];
            DataMain.MobTemplateDef tpl = DataMain.MOBS.get(mid);
            check(tpl != null && tpl.moveType == mv && tpl.hasVariant(0) && tpl.hasVariant(1) && tpl.hasVariant(2),
                "Quái Ma Giới #" + mid + " thiếu template, sai moveType hoặc thiếu 3 biến thể (0/1/2)");
            check(tpl.variants.stream().allMatch(v -> v.animId == aid),
                "Quái Ma Giới #" + mid + " phải trỏ toàn bộ biến thể tới animId=" + aid);
            Path dir = mobsDir.resolve(dirName);
            check(Files.isRegularFile(dir.resolve("mo_ta_pose.json")), "Thiếu mo_ta_pose.json ở " + dirName);
            for (int sl = 1; sl <= fc; sl++) {
                Path png = dir.resolve((200000 + aid * 100 + sl) + ".png");
                check(Files.isRegularFile(png) && Files.size(png) > 100L, "Thiếu ảnh frame " + png.getFileName());
            }
        }

        // 2. Kiểm tra #5 Frogu và #129..#132 đều đã có đủ 3 biến thể (Thường / Tinh anh / Thủ lĩnh)
        for (int upgraded : new int[]{5, 129, 130, 131, 132}) {
            DataMain.MobTemplateDef tpl = DataMain.MOBS.get(upgraded);
            check(tpl != null && tpl.hasVariant(0) && tpl.hasVariant(1) && tpl.hasVariant(2),
                "Quái #" + upgraded + " phải có đủ 3 biến thể (0/1/2)");
        }

        // 3. Kiểm tra quy chuẩn 5 vùng đã chốt & trả #2 Cymbal về Karin
        Set<Integer> m10 = mobIdsOnMap(10);
        check(m10.contains(90) && m10.contains(11) && m10.contains(23) && m10.contains(91),
            "Trái Đất #10 Sông Naoki phải có Hải âu trắng #90 cùng #11, #23, #91");

        Set<Integer> m2 = mobIdsOnMap(2);
        check(m2.contains(5) && m2.contains(19) && !m2.contains(2),
            "Namếc #2 Thị trấn Neiru phải kích hoạt #5 Frogu và bỏ #2 Cymbal");
        PlayerAccount nam = new PlayerAccount();
        nam.initCharacter("NamekNV4", 3);
        nam.mainQuestId = 4; nam.mainQuestStep = 1; nam.mapId = 2;
        QuestManager.QuestView q4 = QuestManager.buildMainQuestView(nam);
        check(q4.desc.contains("Frogu") && !q4.desc.contains("Cymbal"), "NV 4 Namếc phải hướng dẫn đánh Frogu");
        GameWorld.LiveMob frogu = new GameWorld.LiveMob();
        frogu.templateId = 5; frogu.variantId = 0;
        for (int i = 0; i < 15; i++) QuestManager.onMobKilled(nam, frogu);
        check(nam.mainQuestStep == 2, "NV 4 Namếc diệt 15 #5 Frogu phải chuyển bước 2");

        Set<Integer> m15 = mobIdsOnMap(15);
        check(m15.contains(4) && m15.contains(40) && m15.contains(41) && m15.contains(42) && m15.contains(51),
            "Xayda #15 Đồng bằng Zita phải đón #4 Khỉ giáp vàng về cùng #40/#41/#42/#51");
        // 7. Kiểm tra Núi đá & Karin (#40..#43/#16/#19): bỏ #10 Chuỳ gai & #4 Khỉ giáp vàng, gối chuẩn #172 Bulon / #173 Khủng long mẹ / #174 Thằn lằn mẹ + bộ tứ Piccolo
        check(mobIdsOnMap(40).equals(Set.of(9, 8))
            && mobIdsOnMap(41).equals(Set.of(8, 172, 174))
            && mobIdsOnMap(42).equals(Set.of(172, 173, 174))
            && mobIdsOnMap(43).equals(Set.of(173, 2, 6))
            && mobIdsOnMap(16).equals(Set.of(2, 12))
            && mobIdsOnMap(19).equals(Set.of(12, 13, 6)),
            "Núi đá & Karin (#40..#43/#16/#19) phải loại bỏ #10 Chuỳ gai & #4 Khỉ giáp vàng, dùng chuỗi gối #172/#173/#174 + bộ tứ Piccolo");

        check(mobIdsOnMap(20).equals(Set.of(129, 130))
            && mobIdsOnMap(22).containsAll(Set.of(130, 131, 95)) && !mobIdsOnMap(22).contains(28)
            && mobIdsOnMap(21).equals(Set.of(131, 132)),
            "Thành phố Tương Lai (#20/#22/#21) phải dùng gối #129..#132");

        Set<Integer> m72 = mobIdsOnMap(72), m73 = mobIdsOnMap(73), m74 = mobIdsOnMap(74), m75 = mobIdsOnMap(75);
        check(m72.equals(Set.of(148, 149, 154))
            && m73.equals(Set.of(149, 150, 154))
            && m74.equals(Set.of(150, 151, 152, 155))
            && m75.equals(Set.of(151, 152, 153, 155)),
            "Ma Giới (#72..#75) phải dùng trọn bộ gối 8 quái mới #148..#155, loại bỏ #96/#97/#129..#132/#146");

        // 4. Kiểm tra Hành tinh Cold (#54/#52/#53/#55/#56): 100% Đội Quân Hoàng Gia Cold đủ 8 quái (#156..#163), bỏ sạch động vật & Người tuyết (#121..#127/#147)
        check(mobIdsOnMap(54).equals(Set.of(156, 163))
            && mobIdsOnMap(52).equals(Set.of(163, 157, 161))
            && mobIdsOnMap(53).equals(Set.of(157, 158, 161))
            && mobIdsOnMap(55).equals(Set.of(158, 159, 162))
            && mobIdsOnMap(56).equals(Set.of(159, 160, 162)),
            "Hành tinh Cold (#54/#52/#53/#55/#56) phải dùng trọn bộ gối 8 quái mới #156..#163, loại bỏ động vật & Người tuyết");
        nam.mainQuestId = 33; nam.mainQuestStep = 1;
        QuestManager.QuestView q33 = QuestManager.buildMainQuestView(nam);
        check(q33.steps[0][1].contains("Lính bắn tỉa Cold") && q33.steps[1][1].contains("Cận vệ Đao băng")
            && !q33.steps[0][1].contains("Cánh cụt"), "NV 33 Cold phải đồng bộ tên quái mới");
        nam.mainQuestId = 34; nam.mainQuestStep = 1;
        QuestManager.QuestView q34 = QuestManager.buildMainQuestView(nam);
        check(q34.steps[0][1].contains("Tai tím") && q34.steps[1][1].contains("Abo") && q34.steps[1][1].contains("Da xanh"),
            "NV 34 Cold phải đồng bộ tên quái mới");
        nam.mainQuestId = 35; nam.mainQuestStep = 1;
        QuestManager.QuestView q35 = QuestManager.buildMainQuestView(nam);
        check(q35.steps[0][1].contains("Abo") && q35.steps[0][1].contains("Kado") && q35.steps[0][1].contains("Da xanh")
            && !q35.steps[0][1].contains("Người tuyết"), "NV 35 Cold phải đồng bộ tên đội quân Cold mới");

        // 5. Kiểm tra Chiến trường Fide (#23..#27, #71): thay sạch #82/#83/#84 bằng 5 quái Fide mới #164..#168 + đồng bộ NV 14/16
        check(mobIdsOnMap(23).equals(Set.of(46, 47))
            && mobIdsOnMap(24).equals(Set.of(47, 48, 167))
            && mobIdsOnMap(25).equals(Set.of(48, 49, 167))
            && mobIdsOnMap(26).equals(Set.of(49, 164, 167))
            && mobIdsOnMap(27).equals(Set.of(164, 165, 166, 168))
            && mobIdsOnMap(71).equals(Set.of(166, 111, 112, 113, 114, 168)),
            "Chiến trường Fide (#23..#27/#71) phải thay sạch #82/#83/#84 bằng #164..#168 và có quái bay #167/#168");
        nam.mainQuestId = 14; nam.mainQuestStep = 2; nam.mapId = 26;
        QuestManager.QuestView q14 = QuestManager.buildMainQuestView(nam);
        check(q14.steps[1][1].contains("Lính đầu trọc") && q14.steps[1][1].contains("Quỷ đầu to") && !q14.steps[1][1].contains("Beeta"),
            "NV 14 Fide phải đồng bộ Lính đầu trọc & Quỷ đầu to");
        nam.mainQuestId = 16; nam.mainQuestStep = 1; nam.mapId = 27;
        QuestManager.QuestView q16 = QuestManager.buildMainQuestView(nam);
        check(q16.steps[0][1].contains("Lính tai dài") && q16.steps[0][1].contains("Lính vũ trụ") && !q16.steps[0][1].contains("Yuno"),
            "NV 16 Fide phải đồng bộ 4 quái mới tại Thung lũng Namek");

        // 6. Kiểm tra Doanh Trại Độc Nhãn (#39/#67/#70) & Sa mạc Manta (#33/#29..#32)
        check(mobIdsOnMap(39).equals(Set.of(76, 89, 85))
            && mobIdsOnMap(67).equals(Set.of(81, 169, 73))
            && mobIdsOnMap(70).equals(Set.of(169, 81)),
            "Doanh Trại (#39/#67/#70) phải bỏ sạch #88 Sói đỏ & dùng #169 Robot bảo vệ vá lỗi trùng #73");
        check(mobIdsOnMap(33).equals(Set.of(65, 170, 22))
            && mobIdsOnMap(29).equals(Set.of(170, 171, 22))
            && mobIdsOnMap(30).equals(Set.of(171, 27))
            && mobIdsOnMap(31).equals(Set.of(27, 28, 22))
            && mobIdsOnMap(32).equals(Set.of(28, 29, 30)),
            "Sa mạc Manta (#33/#29..#32) phải loại bỏ #62/#63/#64/#66 và dùng chuỗi gối #170 Quỷ đất -> #171 Quỷ đất mẹ -> băng cướp #27..#30");
        // 8. Kiểm tra Vực U Linh / Tương Lai Đổ Nát (#44..#48): bỏ sạch #67..#70 & #146 Usher, gối chuẩn #82..#84 -> #118/#119 -> #175 Kinkarn + #71/#72/#176 Quỷ chim
        check(mobIdsOnMap(44).equals(Set.of(82, 83, 71))
            && mobIdsOnMap(45).equals(Set.of(83, 84, 71))
            && mobIdsOnMap(46).equals(Set.of(84, 118, 72))
            && mobIdsOnMap(47).equals(Set.of(118, 119, 72))
            && mobIdsOnMap(48).equals(Set.of(119, 175, 176)),
            "Vực U Linh (#44..#48) phải loại bỏ #67..#70/#146 và dùng chuỗi gối #82..#84 -> #118/#119 -> #175 Kinkarn + #71/#72/#176 Quỷ chim");
        return checks;
    }
}
