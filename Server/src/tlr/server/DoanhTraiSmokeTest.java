package tlr.server;

import java.nio.file.*;
import java.util.*;

/**
 * Smoke test Phó bản Bang hội Doanh Trại Độc Nhãn (<= 360 dòng):
 *  - Chặn thiếu Bang / quest < 11, bảo toàn #178 khi bị từ chối, mở thành công trừ đúng 1 #178.
 *  - Chống clan-hop & giới hạn 1 lượt/Bang/ngày, lưu atomic DoanhTraiDailyStore, không giới hạn 5 phòng (mỗi Bang 1 phó bản riêng không có Khu), đuổi khi mất Bang.
 *  - 5 Boss tầng chỉ dùng skill thuộc ALL_19_TLR_BOSS_SKILLS (không #1), HP/DMG scale theo powerScale > 1.0f.
 *  - Khóa cổng tiến phòng, diệt quái trước rồi diệt Boss sau cùng qua onDungeonBossKilled (tầng 1..4 & phòng 7 #70).
 *  - Phá đảo #70 rơi Ngọc Rồng 4-7 sao + #247 + #102, thưởng 10M Vàng / 5M EXP (1 lần) & +200k EXP Bang, hết hạn về #19.
 */
public final class DoanhTraiSmokeTest {
    private static int checks = 0;

    private DoanhTraiSmokeTest() {}

    private static void check(boolean cond, String msg) {
        if (!cond) throw new IllegalStateException("DOANH_TRAI_SMOKE_FAIL: " + msg);
        checks++;
    }

    private static PlayerAccount mkHero(GameWorld.ZoneInstance z, int pid, String name, int lv, int allocSd) {
        PlayerAccount p = new PlayerAccount();
        p.username = "__dt_smoke_" + pid + "__";
        p.initCharacter(name, 1);
        p.playerId = pid;
        p.level = lv;
        p.levelCap = 70;
        p.mainQuestId = 11;
        p.allocSdPts = allocSd;
        p.recalcStats(true);
        p.gem = 1_000L;
        p.mapId = z.mapId;
        p.zoneId = z.zoneId;
        p.conn = new ClanSmokeTest.MockConn();
        z.players.add(p);
        return p;
    }

    private static ClanDataStore.ClanRecord createClan(PlayerAccount leader, String name) {
        ClanManager.createClan(leader, name, 1);
        ClanDataStore.ClanRecord c = ClanManager.getPlayerClan(leader);
        check(c != null, "Tạo bang " + name + " thất bại");
        return c;
    }

    private static void addMember(ClanDataStore.ClanRecord c, PlayerAccount leader, PlayerAccount mem) {
        ClanJoinInviteService.requestJoinClan(mem, c.id);
        ClanJoinInviteService.reviewJoinRequest(leader, mem.playerId, true);
        check(mem.clanId == c.id, mem.name + " phải gia nhập bang " + c.name);
    }

    private static void killZoneMobs(GameWorld.ZoneInstance z, PlayerAccount killer, long now) {
        for (GameWorld.LiveMob m : z.mobs) {
            if (m.hp > 0L) {
                m.hp = 0L;
                MobDropPickupManager.onMobKilled(z, killer, m);
            }
        }
        check(z.mobs.stream().allMatch(m -> m.hp <= 0L), "Quái map #" + z.mapId + " phải chết hết");
    }

    private static void killBossViaHitAndTick(GameWorld.ZoneInstance z, PlayerAccount killer, int floorIdx, int slotId, long now) {
        int bossPid = BossRuntime.BOSS_DUNGEON_ID_BASE + slotId * 10 + floorIdx;
        BossAiManager.BossRuntime rt = BossAiManager.getBossByPlayerId(bossPid);
        check(rt != null && rt.isDungeonBoss, "Thiếu Boss dungeon floorIdx=" + floorIdx);
        synchronized (BossAiManager.BOSS_LOCK) {
            rt.state = BossRuntime.STATE_ACTIVE;
            rt.actor.pkType = 3;
        }
        long dealt = BossAiManager.applyPlayerHitToBoss(z, killer, rt, rt.actor.maxHp * 10L, true, 0, now);
        check(dealt > 0L && rt.actor.hp == 0L && rt.state == BossRuntime.STATE_DYING, "Boss " + rt.actor.name + " phải vào STATE_DYING");
        BossAiManager.tickAllBosses(rt.stateUntilMs + 10L);
    }

    private static long totalExpSinceLevel(PlayerAccount p, int startLv) {
        long tot = p.exp;
        for (int lv = startLv; lv < p.level; lv++) tot += DataMain.expForLevel(lv);
        return tot;
    }

    public static int verifyAll(Path root) throws Exception {
        checks = 0;
        check(FeatureFlags.ENABLE_DOANH_TRAI, "ENABLE_DOANH_TRAI phải bật true");
        Path srv = root.resolve("Server/src/tlr/server");
        check(Files.readAllLines(srv.resolve("DoanhTraiDailyStore.java")).size() <= 150, "DoanhTraiDailyStore <= 150 dòng");
        check(Files.readAllLines(srv.resolve("DoanhTraiDungeon.java")).size() <= 400, "DoanhTraiDungeon <= 400 dòng");
        check(Files.readAllLines(srv.resolve("DoanhTraiBossSpawner.java")).size() <= 190, "DoanhTraiBossSpawner <= 190 dòng");
        check(Files.readAllLines(srv.resolve("ClanManager.java")).size() <= 385, "ClanManager <= 385 dòng");
        check(Files.readAllLines(srv.resolve("DoanhTraiSmokeTest.java")).size() <= 360, "DoanhTraiSmokeTest <= 360 dòng");
        check(Files.readString(srv.resolve("TlrServerMain.java")).contains("Không thể đổi khu bên trong Phó bản Trại Độc Nhãn!"),
            "TlrServerMain phải chặn đổi khu trong Doanh Trại");

        Path tmpDir = Files.createTempDirectory("tlr_dt_smoke_");
        Path dailyFile = tmpDir.resolve("doanh-trai-daily.json");
        GameWorld.ZoneInstance karin = GameWorld.getZone(19, (byte) 0);
        try {
            ClanDataStore.setStoreDirForTest(tmpDir.resolve("clans"), false);
            DoanhTraiDailyStore.setStorageFileForTest(dailyFile);
            DoanhTraiDungeon.resetAll();

            // 1. Chặn thiếu Bang & quest < 11, không trừ #178 khi bị từ chối
            PlayerAccount solo = mkHero(karin, 9701, "DtSolo", 60, 400);
            solo.addItemToBag(new PlayerAccount.ItemInst(178, 1));
            ItemUseManager.useConsumable(solo, 0, 1);
            check(solo.countItemInBag(178) == 1 && !WorldRegions.isDoanhTraiMap(solo.mapId), "Chưa có Bang phải chặn và giữ #178");

            PlayerAccount a1 = mkHero(karin, 9702, "DtLeadA", 65, 500);
            a1.allocHpPts = 150; a1.recalcStats(true); a1.maxHp = 200_000L; a1.hp = 200_000L; a1.attack = 20_000L;
            PlayerAccount a2 = mkHero(karin, 9703, "DtMemA2", 65, 900);
            PlayerAccount a3 = mkHero(karin, 9704, "DtMemA3", 60, 0);
            a3.exp = 0L;
            ClanDataStore.ClanRecord cA = createClan(a1, "DtClanA");
            addMember(cA, a1, a2);
            addMember(cA, a1, a3);

            a1.mainQuestId = 10;
            a1.addItemToBag(new PlayerAccount.ItemInst(178, 1));
            ItemUseManager.useConsumable(a1, 0, 1);
            check(a1.countItemInBag(178) == 1 && !WorldRegions.isDoanhTraiMap(a1.mapId), "Chưa xong NV10 phải chặn và giữ #178");

            // 2. Mở thành công trừ 1 #178 -> #38 (zone 0); đồng đội a2 vào chung phiên
            a1.mainQuestId = 11;
            ItemUseManager.useConsumable(a1, 0, 1);
            DoanhTraiDungeon.Instance instA = DoanhTraiDungeon.findActiveForClan(cA.id);
            check(a1.countItemInBag(178) == 0 && instA != null && a1.mapId == 38 && a1.zoneId == instA.id,
                "Dùng #178 hợp lệ phải trừ 1 vé và đưa vào #38 đúng zone");
            check(instA.powerScale > 1.0f && DoanhTraiDailyStore.hasClanRunToday(cA.id) && DoanhTraiDailyStore.hasPlayerRunToday(a1.playerId),
                "Phải ghi nhận lượt ngày và tính powerScale > 1.0f cho đội mạnh");
            AsyncStoreIoExecutor.flushAllSync(3000L);
            check(Files.isRegularFile(dailyFile), "Phải lưu atomic doanh-trai-daily.json");
            DoanhTraiDailyStore.load();
            check(DoanhTraiDailyStore.hasClanRunToday(cA.id) && DoanhTraiDailyStore.hasPlayerRunToday(a1.playerId),
                "Reload DoanhTraiDailyStore phải giữ nguyên lượt ngày");

            check(DoanhTraiDungeon.openOrEnter(a2) && a2.mapId == 38 && a2.zoneId == instA.id
                && instA.participantPlayerIds.contains(a2.playerId), "Đồng đội cùng Bang phải vào chung phiên");

            // Chặn đổi khu / mở danh sách khu / Né Boss trong Doanh Trại
            check(GameWorld.getMaxZones(38) == 0 && WorldRegions.isNoZonePrivateMap(38), "Map Doanh Trại phải ở chế độ 0 khu (phó bản riêng)");
            int zBeforeAvoid = a1.zoneId;
            MapTransferManager.handleAvoidBossEscape(a1);
            TlrServerMain.handleZoneChange(a1, (byte) 0);
            ClanHallInstanceManager.handleZoneListRequest(a1);
            check(a1.zoneId == zBeforeAvoid, "Né Boss / Đổi khu không được đổi phòng bên trong Doanh Trại");

            // 3. Chống clan-hop & chặn Bang mở lượt 2 trong ngày & test đuổi khỏi Bang
            PlayerAccount b1 = mkHero(karin, 9705, "DtLeadB", 50, 0);
            PlayerAccount b2 = mkHero(karin, 9706, "DtMemB2", 50, 0);
            ClanDataStore.ClanRecord cB = createClan(b1, "DtClanB");
            addMember(cB, b1, b2);
            check(DoanhTraiDungeon.openOrEnter(b1) && b1.zoneId != a1.zoneId && b1.zoneId > 0, "Bang B phải mở được phó bản riêng khác Bang A");
            DoanhTraiDungeon.Instance instB = DoanhTraiDungeon.findActiveForClan(cB.id);

            ClanMembershipService.leaveClan(a2);
            addMember(cB, b1, a2);
            check(!DoanhTraiDungeon.openOrEnter(a2) && a2.zoneId != instB.id, "Phải chặn đổi Bang ăn ké lượt 2 cùng ngày");
            GameWorld.ZoneInstance z38a = GameWorld.getZone(38, instA.id);
            z38a.players.add(a2);
            a2.mapId = 38; a2.zoneId = instA.id;
            DoanhTraiDungeon.tick(System.currentTimeMillis());
            check(a2.mapId == 19 && a2.doanhTraiInstanceId == -1, "Người không còn thuộc Bang chủ phiên phải bị tick() đưa về #19");

            instB.expiresAtMs = instB.openedAtMs + 5_000L;
            DoanhTraiDungeon.tick(instB.openedAtMs + 5_010L);
            check(!instB.active && GameWorld.getZoneIfPresent(38, instB.id) == null && instA.active && !DoanhTraiDungeon.openOrEnter(b1) && !DoanhTraiDungeon.openOrEnter(b2),
                "Đóng phiên Bang B phải dọn sạch phòng RAM và chặn Bang B mở lượt 2 trong ngày");

            // Test KHÔNG giới hạn 5 phòng: mở thêm 6 Bang song song (tổng 7 phó bản hoạt động đồng thời, vượt trần cũ 5/5)
            List<DoanhTraiDungeon.Instance> extraInsts = new ArrayList<>();
            PlayerAccount capSlot2Owner = null, reconNonPart = null;
            for (int i = 0; i < 6; i++) {
                PlayerAccount lx = mkHero(karin, 9710 + i, "DtCap" + i, 50, 0);
                ClanDataStore.ClanRecord cExtra = createClan(lx, "DtCapClan" + i);
                if (i == 1) {
                    capSlot2Owner = lx;
                    reconNonPart = mkHero(karin, 9721, "DtReconNonPart", 50, 0);
                    addMember(cExtra, lx, reconNonPart);
                }
                check(DoanhTraiDungeon.openOrEnter(lx), "Phải mở được phó bản song song #" + (i + 2) + " (không giới hạn 5 phòng)");
                extraInsts.add(DoanhTraiDungeon.findActiveForPlayer(lx));
            }
            check(DoanhTraiDungeon.activeInstanceCount() == 7, "Phải mở đồng thời 7 phó bản riêng cho 7 Bang (thực tế: " + DoanhTraiDungeon.activeInstanceCount() + ")");
            Set<Integer> uniqueInstIds = new HashSet<>();
            uniqueInstIds.add(instA.id);
            for (DoanhTraiDungeon.Instance ei : extraInsts) uniqueInstIds.add(ei.id);
            check(uniqueInstIds.size() == 7, "Mỗi Bang phải có 1 instance ID riêng biệt tuyệt đối");

            // Test Reconnect #70: non-participant đẩy về #19; participant với zoneId=0 ép chuẩn đúng instance ID
            DoanhTraiDungeon.Instance inst2 = extraInsts.get(1);
            check(inst2.id > 0 && !inst2.participantPlayerIds.contains(reconNonPart.playerId), "Phiên phụ phải hoạt động và chưa có reconNonPart");
            reconNonPart.mapId = 70; reconNonPart.zoneId = 0; reconNonPart.doanhTraiInstanceId = -1;
            karin.players.remove(reconNonPart);
            MapTransferManager.enterGame(reconNonPart, false);
            check(reconNonPart.mapId == 19 && reconNonPart.doanhTraiInstanceId == -1, "Non-participant reconnect ở #70 phải bị đẩy về #19");
            capSlot2Owner.mapId = 70; capSlot2Owner.zoneId = 0; capSlot2Owner.doanhTraiInstanceId = -1;
            GameWorld.getZone(38, inst2.id).players.remove(capSlot2Owner);
            MapTransferManager.enterGame(capSlot2Owner, false);
            check(capSlot2Owner.mapId == 70 && capSlot2Owner.zoneId == inst2.id && capSlot2Owner.doanhTraiInstanceId == inst2.id
                && GameWorld.getZone(70, inst2.id).players.contains(capSlot2Owner),
                "Participant reconnect với zoneId=0 phải giữ #70 và ép chuẩn đúng instanceId");
            for (DoanhTraiDungeon.Instance ei : extraInsts) {
                ei.expiresAtMs = ei.openedAtMs + 10_000L;
                DoanhTraiDungeon.tick(ei.openedAtMs + 10_010L);
                check(GameWorld.getZoneIfPresent(38, ei.id) == null, "Đóng phiên phụ phải dọn sạch RAM phòng #" + ei.id);
            }
            check(instA.active && DoanhTraiDungeon.activeInstanceCount() == 1, "Đóng các phiên phụ không được làm mất instA");

            // 4. Kiểm tra 5 Boss tầng dùng 100% ALL_19_TLR_BOSS_SKILLS (không #1) & HP/DMG scale > 1.0f
            long[] baseHp = {1_500_000L, 2_000_000L, 2_500_000L, 3_250_000L, 4_250_000L};
            long[] baseDmg = {2_000L, 2_000L, 2_000L, 2_000L, 2_000L};
            for (int fl = 0; fl < 5; fl++) {
                BossAiManager.BossRuntime rt = BossAiManager.getBossByPlayerId(BossRuntime.BOSS_DUNGEON_ID_BASE + instA.id * 10 + fl);
                check(rt != null && rt.actor.maxHp > baseHp[fl] && rt.currentDame > baseDmg[fl],
                    "Boss tầng " + fl + " phải tăng HP/DMG theo powerScale");
                check(!rt.skillsAttack.isEmpty(), "Boss tầng " + fl + " thiếu skill");
                for (BossRuntime.BossSkillSlot sk : rt.skillsAttack) {
                    check(sk.skillId != 1 && BossRuntime.isBossExclusiveSkill(sk.skillId),
                        "Boss tầng " + fl + " rò rỉ skill ngoài ALL_19_TLR_BOSS_SKILLS: " + sk.skillId);
                }
            }

            // 5 & 6. Khóa cổng khi còn quái/Boss; diệt quái trước rồi diệt Boss sau cùng qua onDungeonBossKilled
            long now = System.currentTimeMillis();
            GameWorld.ZoneInstance z38 = GameWorld.getZone(38, instA.id);
            a1.mapId = 38; a1.zoneId = instA.id;
            check(DoanhTraiDungeon.checkForwardPortalLock(a1, 38, 39) != null, "Còn quái #38 phải khóa cổng sang #39");
            killZoneMobs(z38, a1, now);
            check(DoanhTraiDungeon.checkForwardPortalLock(a1, 38, 39) == null, "Hết quái #38 phải mở cổng sang #39");

            GameWorld.ZoneInstance z68 = GameWorld.getZone(68, instA.id);
            a1.mapId = 68; a1.zoneId = instA.id;
            killZoneMobs(z68, a1, now);
            check(DoanhTraiDungeon.checkForwardPortalLock(a1, 68, 67) != null, "Hết quái nhưng còn Boss Silver phải khóa cổng #68->#67");
            killBossViaHitAndTick(z68, a1, 0, instA.id, now);
            check(instA.roomClearedAnnounced[2] && DoanhTraiDungeon.checkForwardPortalLock(a1, 68, 67) == null,
                "Hạ Boss Silver sau cùng qua onDungeonBossKilled phải mở cổng #68->#67");

            GameWorld.ZoneInstance z67 = GameWorld.getZone(67, instA.id);
            a1.mapId = 67; a1.zoneId = instA.id;
            killBossViaHitAndTick(z67, a1, 1, instA.id, now);
            check(DoanhTraiDungeon.checkForwardPortalLock(a1, 67, 66) != null, "Hạ Boss Blue nhưng còn quái phải khóa cổng #67->#66");
            killZoneMobs(z67, a1, now);
            check(DoanhTraiDungeon.checkForwardPortalLock(a1, 67, 66) == null, "Dọn nốt quái #67 phải mở cổng sang #66");

            // Phòng 7 (#70): diệt hết quái trước, rồi hạ Buyon sau cùng qua applyPlayerHitToBoss + tickAllBosses
            GameWorld.ZoneInstance z70 = GameWorld.getZone(70, instA.id);
            GameWorld.joinZoneAndSendMap(a1, 70, instA.id, 420f, 300f, false);
            GameWorld.joinZoneAndSendMap(a3, 70, instA.id, 460f, 300f, false);
            killZoneMobs(z70, a1, now);
            z70.drops.clear();
            check(!instA.cleared, "Chưa hạ Buyon tại #70 thì chưa được phá đảo");

            int buyonPid = BossRuntime.BOSS_DUNGEON_ID_BASE + instA.id * 10 + 4;
            BossAiManager.BossRuntime buyon = BossAiManager.getBossByPlayerId(buyonPid);
            check(buyon != null, "Thiếu Boss cuối Buyon tại #70");
            synchronized (BossAiManager.BOSS_LOCK) {
                buyon.state = BossRuntime.STATE_ACTIVE;
                buyon.actor.pkType = 3;
            }
            long a1Gold0 = a1.gold, a3Gold0 = a3.gold;
            a1.exp = 0L; a3.exp = 0L;
            int a1Lv0 = a1.level, a3Lv0 = a3.level;
            BossAiManager.applyPlayerHitToBoss(z70, a1, buyon, buyon.actor.maxHp * 10L, true, 0, now);
            long a1ExpBeforeClear = totalExpSinceLevel(a1, a1Lv0), a3ExpBeforeClear = totalExpSinceLevel(a3, a3Lv0);
            long clanExpBeforeClear = cA.contributionPoints;
            long clearTickNow = buyon.stateUntilMs + 10L;
            BossAiManager.tickAllBosses(clearTickNow);

            check(instA.cleared && instA.closeAtMs == clearTickNow + DoanhTraiDungeon.POST_CLEAR_GRACE_MS,
                "Hạ Buyon sau cùng phải đánh dấu cleared và đặt closeAtMs = +60s");
            long dbCount = z70.drops.values().stream().filter(d -> d.templateId >= 185 && d.templateId <= 188).count();
            long flagCount = z70.drops.values().stream().filter(d -> d.templateId == ClanManager.ITEM_CLAN_FLAG).count();
            long stoneCount = z70.drops.values().stream().filter(d -> d.templateId == 102 && d.quantity == 3).count();
            check(dbCount == 2 && flagCount == 1 && stoneCount == 1,
                "Phá đảo #70 phải rơi 2 Ngọc Rồng 4-7s, 1 #247 và 3 #102 (db=" + dbCount + ", flag=" + flagCount + ", st=" + stoneCount + ")");
            check(a1.gold - a1Gold0 == 10_000_000L && a3.gold - a3Gold0 == 10_000_000L,
                "Thành viên cùng Bang trong phiên phải nhận +10.000.000 Vàng");
            check(totalExpSinceLevel(a1, a1Lv0) - a1ExpBeforeClear == 5_000_000L
                && totalExpSinceLevel(a3, a3Lv0) - a3ExpBeforeClear == 5_000_000L,
                "Thành viên cùng Bang trong phiên phải nhận +5.000.000 EXP");
            check(cA.contributionPoints - clanExpBeforeClear == 200_000L,
                "Phá đảo #70 phải cộng đúng +200.000 EXP Bang (thực tế: " + (cA.contributionPoints - clanExpBeforeClear) + ")");

            // Chặn thưởng lặp
            DoanhTraiDungeon.onDungeonBossKilled(z70, a1, buyon.mob, clearTickNow + 20L);
            check(a1.gold - a1Gold0 == 10_000_000L && cA.contributionPoints - clanExpBeforeClear == 200_000L,
                "Không được thưởng lặp nếu onDungeonBossKilled gọi lại");

            // 7. Hết grace window closeAtMs -> đưa về #19 Rừng Karin & giải phóng phòng RAM
            DoanhTraiDungeon.tick(instA.closeAtMs + 10L);
            check(!instA.active && a1.mapId == 19 && a3.mapId == 19 && a1.doanhTraiInstanceId == -1
                && GameWorld.getZoneIfPresent(70, instA.id) == null
                && BossAiManager.countAliveDungeonBossesInZone(z70) == 0,
                "Hết closeAtMs phải đưa tất cả về #19 Rừng Karin, dọn sạch RAM và giải phóng phiên");
        } finally {
            DoanhTraiDungeon.resetAll();
            karin.players.removeIf(pl -> pl != null && pl.username != null && pl.username.startsWith("__dt_smoke_"));
            DoanhTraiDailyStore.setStorageFileForTest(null);
            ClanDataStore.setStoreDirForTest(null, false);
            deleteTree(tmpDir);
            ClanDataStore.loadAll();
        }
        return checks;
    }

    private static void deleteTree(Path dir) {
        if (dir == null || !Files.exists(dir)) return;
        try (java.util.stream.Stream<Path> walk = Files.walk(dir)) {
            walk.sorted(Comparator.reverseOrder()).forEach(p -> {
                try { Files.deleteIfExists(p); } catch (Exception ignored) {}
            });
        } catch (Exception ignored) {}
    }
}
