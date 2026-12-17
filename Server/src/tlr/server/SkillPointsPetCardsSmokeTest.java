package tlr.server;

import com.badlogic.gdx.utils.JsonReader;
import com.badlogic.gdx.utils.JsonValue;

import java.io.*;
import java.nio.file.*;
import java.util.*;

/**
 * Smoke test Điểm Kỹ Năng, Sách Tiềm Năng Sư Phụ/Đệ Tử (#207/#428),
 * 6 Thẻ Đệ Tử (#516..#521), dọn #207 cũ & World Boss rare drop (<= 360 dòng).
 */
public final class SkillPointsPetCardsSmokeTest {
    private static int checks = 0;

    private SkillPointsPetCardsSmokeTest() {}

    private static void check(boolean cond, String msg) {
        if (!cond) throw new IllegalStateException("SKILL_PET_CARDS_FAIL: " + msg);
        checks++;
    }

    public static void main(String[] args) throws Exception {
        Path root = Paths.get("").toAbsolutePath();
        if (root.getFileName() != null && "Server".equalsIgnoreCase(root.getFileName().toString())) root = root.getParent();
        if (DataMain.ITEMS.isEmpty()) {
            DataMain.loadAll(root.resolve("Server/data/versions"), root.resolve("Server/data/studio-overrides.json"));
            WorldConfig.buildWorld();
        }
        int total = verifyAll(root);
        System.out.println("SKILL_POINTS_PET_CARDS_PASSED=" + total);
    }

    public static int verifyAll(Path root) throws Exception {
        checks = 0;
        check(Files.readAllLines(root.resolve("Server/src/tlr/server/SkillPointsPetCardsSmokeTest.java")).size() <= 360,
            "SkillPointsPetCardsSmokeTest.java vượt 360 dòng");
        verifyVersionDataAndIcons(root);
        verifySkillPointsWireAndReset();
        verifyBooks207And428MasterAndPet();
        verifyPetCards516To521AndSatanShop();
        verify207CleanupAndWorldBossRareDrop();
        return checks;
    }

    private static PlayerAccount mkHero(int pid, String name, int cls, int mapId) {
        PlayerAccount p = new PlayerAccount();
        p.username = "__sp_card_" + pid + "__";
        p.initCharacter(name, cls);
        p.playerId = pid;
        p.mapId = mapId;
        p.recalcStats(true);
        p.conn = new ClanSmokeTest.MockConn();
        return p;
    }

    private static long[] readWireDiverySkillBudgetFree(PlayerAccount p) throws IOException {
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        PacketWriter.writePlayerDataDivery(new DataOutputStream(baos), p, true, (byte) 0);
        try (DataInputStream in = new DataInputStream(new ByteArrayInputStream(baos.toByteArray()))) {
            in.readBoolean(); in.readInt(); in.readUTF(); in.readUTF();
            in.readInt(); in.readInt(); in.readInt(); in.readInt(); in.readInt(); in.readBoolean(); in.readInt();
            in.readFloat(); in.readFloat(); in.readByte(); in.readInt();
            in.readLong(); in.readLong();
            int skillPts = in.readInt(); // aga.w -> aih.am (PacketWriter:134)
            in.readLong(); in.readLong(); in.readLong(); in.readLong();
            check(in.readInt() == 0, "Slot 141 phải bằng 0");
            in.readInt(); in.readInt();
            for (int i = 0; i < 13; i++) in.readLong();
            long totalBudget = in.readLong();
            long freePts = in.readLong();
            return new long[]{skillPts, totalBudget, freePts};
        }
    }

    private static void verifyVersionDataAndIcons(Path root) {
        check(DataMain.itemVersion >= 178, "version_item phải >= 178 (hiện v" + DataMain.itemVersion + ")");
        check(DataMain.skillVersion >= 195, "version_skill phải >= 195 (hiện v" + DataMain.skillVersion + ")");
        Path itemsDir = root.resolve("Assets_Game/04_Vat_Pham");
        int[] checkIds = {207, 428, 516, 517, 518, 519, 520, 521};
        String[] iconPaths = {
            "18_Sach_ki_nang/418207.png", "75_Vat_pham_nhiem_vu/475428.png",
            "15_Hop_qua/415516.png", "15_Hop_qua/415517.png", "15_Hop_qua/415518.png",
            "15_Hop_qua/415519.png", "15_Hop_qua/415520.png", "15_Hop_qua/415521.png"
        };
        for (int i = 0; i < checkIds.length; i++) {
            DataMain.ItemTemplateDef it = DataMain.ITEMS.get(checkIds[i]);
            check(it != null && it.name != null && !it.name.isBlank() && it.desc != null && !it.desc.isBlank(),
                "Thiếu dữ liệu item #" + checkIds[i]);
            check(Files.isRegularFile(itemsDir.resolve(iconPaths[i])), "Thiếu icon PNG: " + iconPaths[i]);
        }

        Set<Integer> playerSkills = new LinkedHashSet<>();
        for (int cls = 1; cls <= 5; cls++) playerSkills.addAll(WorldConfig.canonicalSkillsForClass(cls));
        check(playerSkills.size() >= 25, "Thiếu danh sách chiêu nhân vật: " + playerSkills.size());
        for (int sid : playerSkills) {
            DataMain.SkillTemplateDef st = DataMain.SKILLS.get(sid);
            check(st != null && st.levels.size() >= 6, "Thiếu skill #" + sid);
            int prevLv = 0;
            for (int i = 0; i < st.levels.size(); i++) {
                DataMain.SkillLevelDef lv = st.levels.get(i);
                int expPts = (i == 0 && WorldConfig.isPlayerMeleeSkill(sid)) ? 0 : 1;
                check(lv.reqSkillPoints == expPts, "Sai reqSkillPoints ở skill #" + sid + " lv" + lv.level);
                check(lv.reqPlayerLevel > prevLv, "reqPlayerLevel không tăng dần ở skill #" + sid + " lv" + lv.level);
                prevLv = lv.reqPlayerLevel;
            }
        }
    }

    private static void verifySkillPointsWireAndReset() throws IOException {
        PlayerAccount p = mkHero(98101, "SkillHero", 4, 8);
        ClanSmokeTest.MockConn mc = (ClanSmokeTest.MockConn) p.conn;
        check(p.level == 1 && p.getFreeSkillPoints() == 1 && p.getFreeStatPoints() == 10, "Lv.1 phải có 1 điểm kỹ năng & 10 tiềm năng");

        mc.sent.clear();
        PlayerExpLevelManager.addPlayerExp(p, DataMain.expForLevel(1), false);
        check(p.level == 2 && p.getFreeSkillPoints() == 2 && p.skillPoints == 2, "Lên Lv.2 phải có 2 điểm kỹ năng");
        ClanSmokeTest.SentPkt lvUpPkt = mc.lastCmdSub(52, 8);
        check(lvUpPkt != null, "Lên cấp phải gửi cmd=52 sub=8");
        try (DataInputStream in = new DataInputStream(new ByteArrayInputStream(lvUpPkt.data))) {
            in.readByte(); in.readInt(); in.readLong(); in.readLong();
            check(in.readInt() == 2, "cmd=52 sub=8 phải gửi skillPoints=2");
        }
        long[] w1 = readWireDiverySkillBudgetFree(p);
        check(w1[0] == 2L && w1[1] == 20L && w1[2] == 20L, "Wire Divery Lv.2 sai: " + Arrays.toString(w1));

        SkillLearnManager.handleLearnOrUpgradeSkill(p, 3); // Thái Dương Hạ San lv1 req Lv.10
        check(p.skills.getOrDefault(3, 0) == 0 && p.getFreeSkillPoints() == 2, "Không đủ Level học #3 phải chặn và giữ nguyên điểm");

        SkillLearnManager.handleLearnOrUpgradeSkill(p, 33); // Kamejoko lv1 req Lv.1
        check(p.skills.getOrDefault(33, 0) == 1 && p.getFreeSkillPoints() == 1, "Học #33 lv1 phải thành công và trừ 1 điểm");

        p.level = 10; p.recalcStats(true); // tổng 10 điểm - 1 đã chi = 9 điểm
        check(p.getFreeSkillPoints() == 9, "Lv.10 đã học #33 lv1 phải còn 9 điểm kỹ năng");
        for (int sid : new int[]{33, 33, 1, 1, 3, 40, 9, 16, 41}) SkillLearnManager.handleLearnOrUpgradeSkill(p, sid);
        check(p.getFreeSkillPoints() == 0 && p.skills.get(33) == 3 && p.skills.get(1) == 3 && p.skills.get(30) == 0,
            "Chi 9 điểm kỹ năng phải đưa free về 0");
        SkillLearnManager.handleLearnOrUpgradeSkill(p, 30); // Lv.10 học được nhưng hết điểm
        check(p.skills.get(30) == 0 && p.getFreeSkillPoints() == 0, "Hết điểm kỹ năng phải chặn học #30");

        p.bagItems[0] = new PlayerAccount.ItemInst(207, 1);
        ItemUseManager.useConsumable(p, 0, 1);
        StatPointManager.handleUpgradePotential(p, 1 * 1000 + 25);
        p.bagItems[0] = new PlayerAccount.ItemInst(235, 1);
        ItemUseManager.useConsumable(p, 0, 1);
        check(p.allocHpPts == 0 && p.getFreeStatPoints() == 110 && p.bonusStatPoints == 10 && p.masterPotBooksUsed == 1
            && p.getFreeSkillPoints() == 0 && p.skills.get(33) == 3 && p.skills.get(1) == 3,
            "Vé tẩy điểm #235 phải giữ nguyên cấp chiêu, Điểm KN, bonusStatPoints & masterPotBooksUsed");
    }

    private static void verifyBooks207And428MasterAndPet() throws Exception {
        PlayerAccount p = mkHero(98102, "BookTester", 1, 8);
        check(!ItemTradePolicy.isNonTradable(207) && !ItemTradePolicy.isNonTradable(428), "#207 & #428 phải giao dịch tự do");
        p.bagItems[0] = new PlayerAccount.ItemInst(207, 11);
        for (int i = 0; i < 10; i++) ItemUseManager.useConsumable(p, 0, 1);
        check(p.masterPotBooksUsed == 10 && p.bonusStatPoints == 100 && p.getFreeStatPoints() == 110 && p.bagItems[0] != null && p.bagItems[0].quantity == 1, "Dùng 10 cuốn #207 phải đạt +100 điểm và dư 1 cuốn");
        ItemUseManager.useConsumable(p, 0, 1);
        check(p.masterPotBooksUsed == 10 && p.bonusStatPoints == 100 && p.bagItems[0].quantity == 1, "Cuốn #207 thứ 11 phải bị chặn");

        p.bagItems[1] = new PlayerAccount.ItemInst(428, 11);
        ItemUseManager.useConsumable(p, 1, 1);
        check(p.bagItems[1] != null && p.bagItems[1].quantity == 11, "Chưa có Đệ tử dùng #428 phải bị chặn");

        PetManager.grantOrReplaceDisciple(p, false, false);
        for (int i = 0; i < 10; i++) ItemUseManager.useConsumable(p, 1, 1);
        check(p.pet.potBooksUsed == 10 && p.pet.bonusStatPoints == 100 && PlayerAccount.getPetFreeStatPoints(p.pet) == 110 && p.bagItems[1] != null && p.bagItems[1].quantity == 1, "Dùng 10 cuốn #428 phải đạt +100 điểm Đệ tử");
        ItemUseManager.useConsumable(p, 1, 1);
        check(p.pet.potBooksUsed == 10 && p.pet.bonusStatPoints == 100 && p.bagItems[1].quantity == 1, "Cuốn #428 thứ 11 phải bị chặn");

        PlayerAccount petView = PetZoneSyncService.buildPetAccountView(p, false);
        check(petView.bonusStatPoints == 100 && petView.tiemNang == 110, "buildPetAccountView phải truyền bonusStatPoints=100 & tiemNang=110");
        long[] pw = readWireDiverySkillBudgetFree(petView);
        check(pw[1] == 110L && pw[2] == 110L, "Wire Đệ tử phải gửi tổng ngân sách 110 và free 110: " + Arrays.toString(pw));

        Path prevDir = PlayerAccount.saveDir;
        Path tmp = Files.createTempDirectory("tlr_sp_cards_");
        try {
            PlayerAccount.saveDir = tmp;
            check(p.saveImmediate(), "Lưu JSON phải thành công");
            PlayerAccount rd = PlayerAccount.loadFromJson(tmp.resolve(p.username + ".json"));
            check(rd != null && rd.bonusStatPoints == 100 && rd.masterPotBooksUsed == 10
                && rd.pet != null && rd.pet.bonusStatPoints == 100 && rd.pet.potBooksUsed == 10,
                "Đọc lại JSON phải bảo toàn #207/#428 (10/10 cuốn, +100 điểm)");
        } finally {
            PlayerAccount.saveDir = prevDir;
            try (var st = Files.walk(tmp)) { st.sorted(Comparator.reverseOrder()).forEach(f -> { try { Files.deleteIfExists(f); } catch (Exception ignored) {} }); }
        }

        p.pet.level = 10; PlayerAccount.recalcInlinePetStats(p.pet);
        PlayerAccount.ACCOUNTS.put(p.username, p);
        try {
            JsonValue ok = new JsonReader().parse(StudioAccountApiHandler.applyHotReloadBody("{\"username\":\"" + p.username + "\",\"petEdit\":{\"level\":10,\"allocHpPts\":200}}"));
            check(ok != null && ok.getBoolean("ok", false) && ok.get("account").getInt("masterPotBooksUsed", -1) == 10
                && ok.get("account").get("pet").getInt("bonusStatPoints", -1) == 100 && ok.get("account").get("pet").getInt("potBooksUsed", -1) == 10,
                "Studio phải chấp nhận ngân sách Đệ Lv.10 + 100 bonus = 200 và xuất JSON đủ field");
            JsonValue over = new JsonReader().parse(StudioAccountApiHandler.applyHotReloadBody("{\"username\":\"" + p.username + "\",\"petEdit\":{\"level\":10,\"allocHpPts\":201}}"));
            check(over != null && !over.getBoolean("ok", true), "Studio phải chặn vượt 201 > 200 ngân sách Đệ tử");
        } finally { PlayerAccount.ACCOUNTS.remove(p.username); }
    }

    private static void verifyPetCards516To521AndSatanShop() throws Exception {
        PlayerAccount p = mkHero(98103, "CardMaster", 1, 6);
        ClanSmokeTest.MockConn mc = (ClanSmokeTest.MockConn) p.conn;
        p.gem = 2_000L;
        ShopManager.handleShopBuy(p, 0, 516, 1);
        check(p.gem == 2_000L && p.countItemInBag(516) == 0, "Ngoài Đảo Kame/Siêu Thị phải chặn mua #516");

        p.mapId = 28;
        ShopManager.openSatanShop(p);
        ClanSmokeTest.SentPkt p61 = mc.lastCmd(61);
        check(p61 != null, "openSatanShop phải gửi cmd=61");
        boolean foundPetTab = false;
        int[] expPrices = {50, 100, 100, 150, 200, 300};
        try (DataInputStream in = new DataInputStream(new ByteArrayInputStream(p61.data))) {
            in.readInt(); in.readBoolean();
            int tabs = in.readByte() & 0xFF;
            for (int t = 0; t < tabs; t++) {
                String title = in.readUTF();
                int cnt = in.readByte() & 0xFF;
                boolean isPetTab = "Đệ Tử".equals(title);
                if (isPetTab) { foundPetTab = true; check(cnt == 6, "Tab Đệ Tử phải có 6 thẻ"); }
                for (int i = 0; i < cnt; i++) {
                    int price = in.readInt(); in.readInt(); in.readBoolean(); int cur = in.readInt();
                    int tid = ClanV2SmokeTest.readWireItemTplId(in);
                    if (isPetTab) check(tid == 516 + i && price == expPrices[i] && cur == 174, "Sai giá/ID thẻ Đệ Tử #" + tid);
                }
            }
        }
        check(foundPetTab, "openSatanShop thiếu tab Đệ Tử");

        for (int i = 0; i < 6; i++) {
            int tid = 516 + i;
            check(ItemTradePolicy.isNonTradable(tid), "Thẻ #" + tid + " phải khóa giao dịch");
            long g0 = p.gem;
            ShopManager.handleShopBuy(p, 0, tid, 1);
            check(g0 - p.gem == expPrices[i] && p.countItemInBag(tid) == 1, "Mua #" + tid + " trừ Ngọc sai");
        }
        PetManager.grantOrReplaceDisciple(p, true, false); p.pet.classId = 1; String origName = p.pet.name;
        check(PetManager.tryHandlePetChatCommand(p, "ten con la [123]") && origName.equals(p.pet.name) && p.countItemInBag(516) == 1, "#516 phải chặn ký tự đặc biệt");
        check(PetManager.tryHandlePetChatCommand(p, "ten con la GohanJr") && "GohanJr".equals(p.pet.name) && p.countItemInBag(516) == 0, "#516 phải đổi tên Đệ thành GohanJr");
        p.pet.level = 40; PetProfileGrowthService.checkAutoUnlockSkillMilestones(p.pet); p.pet.bonusStatPoints = 40; p.pet.potBooksUsed = 4;
        for (int slot : PetZoneSyncService.PET_STORAGE_SLOTS) p.pet.bodyItems[slot] = PlayerAccount.createStandardEquipItem(slot == 8 ? 458 : 1);
        p.addItemToBag(new PlayerAccount.ItemInst(193, 7)); p.addItemToBag(new PlayerAccount.ItemInst(175, 2));
        int s517 = findSlot(p.bagItems, 517); mc.sent.clear(); ItemUseManager.useConsumable(p, s517, 1);
        ClanSmokeTest.SentPkt dlg = mc.lastCmdSub(54, 1);
        check(p.pendingPetChangeConfirm && dlg != null && p.lastNpcMenuOpts != null && p.lastNpcMenuOpts.length == 2, "#517 phải mở hộp thoại xác nhận");
        try (DataInputStream in = new DataInputStream(new ByteArrayInputStream(dlg.data))) {
            in.readByte(); in.readInt(); in.readUTF(); in.readUTF();
            check(PetCardService.CHANGE_PET_CONFIRM_MSG.equals(in.readUTF()), "Sai nguyên văn cảnh báo thẻ #517");
        }
        NpcDialogueManager.handleNpcMenuSelect(p, 1);
        check(p.countItemInBag(517) == 1 && p.pet.bodyItems[0] != null && p.pet.level == 40, "Chọn Hủy không được đổi đệ");
        ItemUseManager.useConsumable(p, s517, 1);
        check(p.pendingPetChangeConfirm && p.lastNpcId == 25, "Mở lại #517 phải bật pendingPetChangeConfirm");
        NpcDialogueManager.openNpcMenu(p, 10, "302400", "Rồng Thần", "Điều ước", new String[]{"Ước 1"});
        check(!p.pendingPetChangeConfirm && !PetCardService.handleConfirmChangePet(p, "Ước 1"), "Mở menu khác phải xóa cờ #517 và không nuốt lựa chọn");
        p.pendingPetChangeConfirm = true; p.lastNpcId = 10;
        check(!PetCardService.handleConfirmChangePet(p, "Đồng ý đổi") && !p.pendingPetChangeConfirm, "Sai lastNpcId phải từ chối và xóa cờ");
        ItemUseManager.useConsumable(p, s517, 1); NpcDialogueManager.handleNpcMenuSelect(p, 0);
        check(p.countItemInBag(517) == 0 && p.pet.classId == 4 && !p.pet.isElite && p.pet.level == 1
            && p.pet.bonusStatPoints == 0 && p.pet.potBooksUsed == 0 && p.countItemInBag(193) == 7 && p.countItemInBag(175) == 2, "#517 phải đổi hành tinh & giữ nguyên bagItems");
        for (int slot : PetZoneSyncService.PET_STORAGE_SLOTS) check(p.pet.bodyItems[slot] == null, "Đổi đệ phải xóa sạch ô #" + slot);

        // #518..#521 nâng kỹ năng Đệ tử & chặn cmd=100 sub=2
        ItemUseManager.useConsumable(p, findSlot(p.bagItems, 519), 1); // ô 2 chưa mở ở Lv.1
        check(p.countItemInBag(519) == 1 && p.pet.skillSlots[1][0] <= 0, "#519 phải chặn khi ô 2 chưa mở");
        int lv1Before = p.pet.skillSlots[0][1];
        ItemUseManager.useConsumable(p, findSlot(p.bagItems, 518), 1);
        check(p.countItemInBag(518) == 0 && p.pet.skillSlots[0][1] == lv1Before + 1, "#518 phải nâng chiêu 1 lên +1");
        int maxSk1 = DataMain.SKILLS.get(p.pet.skillSlots[0][0]).maxLevel();
        p.pet.skillSlots[0][1] = maxSk1;
        p.addItemToBag(new PlayerAccount.ItemInst(518, 1));
        ItemUseManager.useConsumable(p, findSlot(p.bagItems, 518), 1);
        check(p.countItemInBag(518) == 1 && p.pet.skillSlots[0][1] == maxSk1, "Chiêu max cấp phải chặn dùng #518");

        p.pet.level = 40; PetProfileGrowthService.checkAutoUnlockSkillMilestones(p.pet);
        for (int k = 1; k <= 3; k++) {
            int bef = p.pet.skillSlots[k][1];
            ItemUseManager.useConsumable(p, findSlot(p.bagItems, 518 + k), 1);
            check(p.countItemInBag(518 + k) == 0 && p.pet.skillSlots[k][1] == bef + 1, "Thẻ #" + (518 + k) + " phải nâng chiêu " + (k + 1));
        }
        int skBefCmd = p.pet.skillSlots[0][1];
        ByteArrayOutputStream b2 = new ByteArrayOutputStream(4);
        new DataOutputStream(b2).writeInt(p.pet.skillSlots[0][0]);
        PetManager.handlePetCommand(p, (byte) 2, new DataInputStream(new ByteArrayInputStream(b2.toByteArray())));
        check(p.pet.skillSlots[0][1] == skBefCmd, "cmd=100 sub=2 phải bị vô hiệu hóa");
    }

    private static void verify207CleanupAndWorldBossRareDrop() {
        PlayerAccount p = mkHero(98104, "DropCleanup", 1, 28);
        p.gold = 1_000_000L; p.gem = 1_000L;
        check(ShopManager.buildSupportTab((byte) 1, true).stream().noneMatch(i -> i.templateId == 207),
            "Shop hỗ trợ không được còn #207");
        for (int m : new int[]{8, 28, 79}) {
            p.mapId = m;
            check(!ShopManager.isPurchasableInShop(p, 207), "Shop map #" + m + " cấm bán #207");
        }
        for (int cls = 1; cls <= 5; cls++) {
            PlayerAccount q = mkHero(98110 + cls, "QScan" + cls, cls, 8);
            for (int qid = 1; qid <= 42; qid++) {
                q.mainQuestId = qid; q.mainQuestStep = 1;
                check(QuestManager.buildMainQuestView(q).bonusItemId != 207, "Quest " + qid + " cls " + cls + " cấm thưởng #207");
            }
        }
        for (int i = 0; i < 300; i++) {
            p.bagItems[0] = new PlayerAccount.ItemInst(505, 1);
            MysteryCapsuleManager.openMysteryCapsule(p, 0);
            p.gold = 1_000_000L; p.gem = 1_000L;
            check(p.countItemInBag(207) == 0, "Mở CSKB #505 cấm ra #207");
            for (int s = 1; s < p.bagItems.length; s++) p.bagItems[s] = null;
        }
        check(!ClanSkillChestService.isClanShopDistributableItem(207), "Shop Bang hội không được còn #207");
        for (WorldConfig.WorldBossSpec bs : WorldConfig.WORLD_BOSSES) {
            for (WorldConfig.BossPhaseSpec ph : bs.phases) {
                if (ph.dropItems != null) for (int d : ph.dropItems) check(d != 207, "WorldBoss " + ph.displayName + " cấm giữ #207 ở drop thường");
            }
        }

        GameWorld.ZoneInstance z = new GameWorld.ZoneInstance(5, (byte) 4);
        GameWorld.LiveMob mob = new GameWorld.LiveMob();
        mob.mobId = 7001; mob.templateId = 1; mob.level = 20; mob.x = 500f; mob.y = 300f; mob.isWorldBoss = false;
        for (int i = 0; i < 300; i++) {
            z.drops.clear();
            MobDropPickupManager.onMobKilled(z, p, mob);
            for (GameWorld.GroundDrop d : z.drops.values()) check(d.templateId != 207 && d.templateId != 428, "Mob thường cấm rớt #207/#428");
        }
        mob.worldBossId = -100_001; // Duel Boss 1v1
        for (int i = 0; i < 200; i++) {
            z.drops.clear();
            MobDropPickupManager.onMobKilled(z, p, mob);
            for (GameWorld.GroundDrop d : z.drops.values()) check(d.templateId != 207 && d.templateId != 428, "Boss 1v1 cấm rớt #207/#428");
        }

        mob.isWorldBoss = true; mob.worldBossId = 1; mob.level = 30;
        int c207 = 0, c428 = 0;
        for (int i = 0; i < 600; i++) {
            z.drops.clear();
            MobDropPickupManager.onMobKilled(z, p, mob);
            for (GameWorld.GroundDrop d : z.drops.values()) {
                if (d.templateId == 207) { c207++; check(d.ownerPlayerId == p.playerId, "Drop #207 phải khóa owner"); }
                if (d.templateId == 428) { c428++; check(d.ownerPlayerId == p.playerId, "Drop #428 phải khóa owner"); }
            }
        }
        check(c207 > 0 && c428 > 0, "World Boss qua 600 lần phải rơi cả #207 (" + c207 + ") & #428 (" + c428 + ")");
    }

    private static int findSlot(PlayerAccount.ItemInst[] arr, int tid) {
        for (int i = 0; i < arr.length; i++) if (arr[i] != null && arr[i].templateId == tid) return i;
        return -1;
    }
}
