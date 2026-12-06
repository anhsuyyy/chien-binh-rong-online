package tlr.server;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;

/**
 * Máy Quét Lỗi Chéo Tự Động (Headless Regression Smoke Verifier) — Chiến Binh Rồng Online.
 * Chạy trực tiếp trên RAM (saveDir = null, TUYỆT ĐỐI KHÔNG đụng vào dữ liệu players/*.json thật).
 */
public final class RegressionSmokeVerifier {
    private static int passed = 0;

    private static void check(boolean cond, String msg) {
        if (!cond) {
            throw new IllegalStateException("REGRESSION_FAIL: " + msg);
        }
        passed++;
    }

    public static void main(String[] args) throws Exception {
        Path root = Paths.get("").toAbsolutePath();
        if (root.getFileName() != null && "Server".equalsIgnoreCase(root.getFileName().toString())) {
            root = root.getParent();
        }
        Path serverDir = root.resolve("Server");
        Path assetsDir = root.resolve("Assets_Game");

        check(Files.isDirectory(assetsDir), "Thiếu thư mục nguồn ảnh chuẩn Assets_Game/");
        check(!Files.exists(serverDir.resolve("resources")), "Không được phép tái tạo Server/resources/");
        check(!Files.exists(root.resolve("Client").resolve("resources")), "Không được phép tái tạo Client/resources/");

        // 1. Nạp bảng dữ liệu nhị phân & cấu hình thế giới
        DataMain.loadAll(
            serverDir.resolve("data").resolve("versions"),
            serverDir.resolve("data").resolve("studio-overrides.json")
        );
        WorldConfig.buildWorld();

        check(DataMain.MAPS.size() == 71, "Số lượng bản đồ chuẩn phải là 71 (hiện tại: " + DataMain.MAPS.size() + ")");
        for (int m = 1; m <= 71; m++) {
            check(DataMain.MAPS.containsKey(m), "Thiếu bản đồ gốc #" + m);
        }
        check(!DataMain.MAPS.containsKey(72) && !DataMain.MAPS.containsKey(84), "Còn sót bản đồ ngoài phạm vi #1..#71");
        check(DataMain.CLASSES.size() == 5, "Phải có đủ 5 nhân vật (Goku, Vegeta, Piccolo, Gohan, Trunks)");
        check(DataMain.ITEMS.size() >= 480, "Bảng vật phẩm thiếu dữ liệu: " + DataMain.ITEMS.size());

        // Kiểm tra 5 icon chỉ số Tiềm năng (HP, KI, SĐ, Giáp, Chí mạng)
        Path hudIcons = assetsDir.resolve("07_Giao_Dien_He_Thong").resolve("02_Bang_Tiem_Nang_HUD");
        for (int ic = 735301; ic <= 735305; ic++) {
            check(Files.isRegularFile(hudIcons.resolve(ic + ".png")), "Thiếu icon bảng chỉ số " + ic + ".png");
        }

        // 2. Kiểm tra quy hoạch NPC V2
        for (int mapId : DataMain.MAPS.keySet()) {
            List<WorldConfig.NpcSpawnSpec> npcs = WorldConfig.MAP_NPCS.get(mapId);
            if (npcs == null) continue;
            for (WorldConfig.NpcSpawnSpec s : npcs) {
                if (s.npcTemplateId == 23) {
                    check(mapId == 6 || mapId == 1 || mapId == 11,
                        "Rương đồ (#23) chỉ được đặt tại 3 Map Nhà (#6, #1, #11), phát hiện ở Map #" + mapId);
                }
            }
        }
        boolean hasGuruAt4 = WorldConfig.MAP_NPCS.getOrDefault(4, List.of()).stream().anyMatch(n -> n.npcTemplateId == 8);
        check(hasGuruAt4, "Thiếu Quốc Vương Namek (#8) tại #4 Đảo Guru");

        // 3. Kiểm tra tách biệt tuyệt đối 28 Kỹ năng Nhân vật vs 19 Kỹ năng Boss
        for (int cls = 1; cls <= 5; cls++) {
            List<Integer> sks = WorldConfig.defaultSkillsForClass(cls);
            check(!sks.isEmpty(), "Danh sách kỹ năng trống cho classId=" + cls);
            for (int sid : sks) {
                check(!BossAiManager.isBossExclusiveSkill(sid), "Kỹ năng Boss rò rỉ sang Nhân vật: skillId=" + sid);
                check(!WorldConfig.isDeprecatedPlayerSkill(sid), "Kỹ năng đã xóa (#24/#27) xuất hiện lại: skillId=" + sid);
            }
        }

        // 4. Kiểm tra Hệ thống 5 Chỉ Số gốc (HP, KI, Sức đánh, Giáp, Chí mạng) & Mở giới hạn Level
        DataMain.studioUnlockAllSkillsMax = false;
        PlayerAccount p = new PlayerAccount();
        p.username = "__smoke_test_ram_only__";
        p.initCharacter("TestChiBinh", 1); // Goku (Xayda)
        p.recalcStats(true);

        check(p.level == 1, "Level khởi tạo phải là 1");
        check(p.nroHpg == 400L, "Lv.1 HP gốc phải là 400 (hiện tại: " + p.nroHpg + ")");
        check(p.nroMpg == 400L, "Lv.1 KI gốc phải là 400 (hiện tại: " + p.nroMpg + ")");
        check(p.nroDameg == 20L, "Lv.1 SĐ gốc phải là 20 (hiện tại: " + p.nroDameg + ")");
        check(p.nroDefg == 2, "Lv.1 Giáp gốc phải là 2 (hiện tại: " + p.nroDefg + ")");
        check(p.nroCritg == 1, "Lv.1 Chí mạng gốc phải là 0.1% / 1 tenth (hiện tại: " + p.nroCritg + ")");
        check(p.getFreeStatPoints() == 10, "Lv.1 phải có 10 điểm tự do");

        // Phân bổ 2 điểm vào từng chỉ số trong cả 5 chỉ số (tổng 10 điểm)
        GameWorld.handleUpgradePotential(p, 1 * 1000 + 2); // +2 HP (+800)
        GameWorld.handleUpgradePotential(p, 2 * 1000 + 2); // +2 KI (+800)
        GameWorld.handleUpgradePotential(p, 3 * 1000 + 2); // +2 SĐ (+40)
        GameWorld.handleUpgradePotential(p, 5 * 1000 + 2); // +2 Giáp (+4)
        GameWorld.handleUpgradePotential(p, 4 * 1000 + 2); // +2 CM (+0.2%)

        check(p.nroHpg == 1200L, "Sau +2đ HP, HP gốc phải là 1200");
        check(p.nroMpg == 1200L, "Sau +2đ KI, KI gốc phải là 1200");
        check(p.nroDameg == 60L, "Sau +2đ SĐ, SĐ gốc phải là 60");
        check(p.nroDefg == 6 && p.defense >= 6L, "Sau +2đ Giáp, Giáp gốc phải là 6 (nroDefg=" + p.nroDefg + ", def=" + p.defense + ")");
        check(p.nroCritg == 3, "Sau +2đ CM, CM gốc phải là 0.3% (3 tenths)");
        check(p.getFreeStatPoints() == 0, "Đã cộng hết 10 điểm tự do nhưng vẫn còn dư: " + p.getFreeStatPoints());

        // Tăng lên Lv.50 -> kiểm tra tự động +1 điểm cả 5 chỉ số mỗi cấp & khóa trần Lv.50
        p.level = 50;
        p.recalcStats(true);
        check(p.nroHpg == (50 + 2) * 400L, "Lv.50 auto +1/cấp sai HP gốc: " + p.nroHpg);
        check(p.nroDefg == (50 + 2) * 2, "Lv.50 auto +1/cấp sai Giáp gốc: " + p.nroDefg);
        check(p.getFreeStatPoints() == 490, "Lv.50 điểm tự do còn lại phải là 490: " + p.getFreeStatPoints());
        check(p.getEffectiveLevelCap() == 50 && p.getNextLevelCap() == 60, "Mốc khóa Level đầu tiên phải là 50 -> 60");
        check(p.getNormalUnlockHours() == 5 && p.getInstantUnlockGemCost() == 100, "Thông số mở khóa Lv.50->60 phải là 5h / 100 Ngọc");

        // Kiểm tra Tẩy điểm hoàn trả đủ cả 5 chỉ số
        long refunded = p.refundAllNroPotentials();
        p.recalcStats(true);
        check(refunded == 10L && p.allocDefPts == 0 && p.getFreeStatPoints() == 500,
            "Tẩy điểm 5 chỉ số hoàn trả sai: refunded=" + refunded + ", free=" + p.getFreeStatPoints());

        // 5. Kiểm tra đóng gói Wire Packet writePlayerDataDivery (không lệch byte với aga.java)
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        PacketWriter.writePlayerDataDivery(new DataOutputStream(baos), p, true, (byte) 0);
        check(baos.size() > 120, "Gói tin writePlayerDataDivery bất thường: " + baos.size() + " bytes");
        try (DataInputStream dis = new DataInputStream(new ByteArrayInputStream(baos.toByteArray()))) {
            check(dis.readBoolean(), "isFullData phải là true");
            check(dis.readInt() == p.playerId, "Sai playerId trên gói tin");
        }

        // 6. Kiểm tra Trang bị 4 món cơ bản & Cô lập tính năng bản main
        check(FeatureFlags.STRICT_4_EQUIP_SLOTS, "Bản main phải bật STRICT_4_EQUIP_SLOTS = true");
        check(!FeatureFlags.ENABLE_PETS && !FeatureFlags.ENABLE_FORGE && !FeatureFlags.ENABLE_WORLD_BOSSES && !FeatureFlags.ENABLE_DOANH_TRAI,
            "Bản main phải tắt Đệ tử / Đập đồ / Boss / Phó bản để cô lập sạch");

        long defBeforeArmor = p.defense;
        p.bodyItems[0] = PlayerAccount.createStandardEquipItem(1); // Áo tân thủ Goku (#1, type=1)
        p.bodyItems[4] = PlayerAccount.createStandardEquipItem(152); // Giả lập Cải trang ở ô 4 -> phải bị bỏ qua ở STRICT_4_EQUIP_SLOTS
        p.recalcStats(true);
        check(p.defense > defBeforeArmor, "Mặc Áo (#1) phải cộng thêm Giáp (trước=" + defBeforeArmor + ", sau=" + p.defense + ")");
        check(p.getMountTemplateId() == -1, "STRICT_4_EQUIP_SLOTS phải khóa Thú cưỡi = -1");
        check(QuestManager.checkMapGateReason(p, 28) == null && QuestManager.checkMapGateReason(p, 54) == null,
            "Bản main phải mở thông cổng di chuyển giữa các bản đồ");

        // 7. Kiểm tra cầu nối KryoNet NetBridge sẵn sàng cho VPS mới tinh
        Class<?> bridgeCls = Class.forName("NetBridge");
        check(bridgeCls.getMethod("createPacket", int.class, byte[].class) != null,
            "Thiếu NetBridge.createPacket trong Server/classes");

        // 8. Chốt chặn chống phình file (ép buộc mọi chức năng mới phải tách file riêng <= 400-550 dòng)
        Path srvPkgDir = serverDir.resolve("src").resolve("tlr").resolve("server");
        try (java.util.stream.Stream<Path> paths = Files.list(srvPkgDir)) {
            for (Path jf : paths.filter(f -> f.toString().endsWith(".java")).toArray(Path[]::new)) {
                String fn = jf.getFileName().toString();
                long lines = Files.readAllLines(jf, java.nio.charset.StandardCharsets.UTF_8).size();
                long maxAllowed = 550;
                if ("BossAiManager.java".equals(fn)) maxAllowed = 3000;
                else if ("PetManager.java".equals(fn)) maxAllowed = 2400;
                else if ("PlayerAccount.java".equals(fn)) maxAllowed = 1800;
                else if ("TlrServerMain.java".equals(fn)) maxAllowed = 1400;
                else if ("WorldConfig.java".equals(fn)) maxAllowed = 1200;
                else if ("QuestManager.java".equals(fn) || "ForgeSystem.java".equals(fn) || "DataMain.java".equals(fn)) maxAllowed = 1100;
                else if ("GameWorld.java".equals(fn)) maxAllowed = 700;
                else if ("PacketWriter.java".equals(fn)) maxAllowed = 600;
                check(lines <= maxAllowed,
                    "File " + fn + " dài " + lines + " dòng (vượt trần " + maxAllowed + ") — BẮT BUỘC tách chức năng mới ra file riêng theo skill tlr-new-feature!");
            }
        }

        System.out.println("REGRESSION_SMOKE_ALL_PASSED=" + passed);
    }
}
