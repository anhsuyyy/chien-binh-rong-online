package tlr.server;

import java.io.*;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.*;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;

/**
 * Smoke test Cụm 1 & Cụm 2 Tối ưu Hiệu năng Server:
 *  - Cụm 1: AsyncStoreIoExecutor, PlayerSaveScheduler, PacketWriter MethodHandle + ThreadLocal, KryoNet/WsTcpBridge.
 *  - Cụm 2: SCHEDULER(4), ACTIVE_ZONES/DROP_ACTIVE_ZONES, O(1) removeFromCurrentZone, BossTickRoamAi ngoài BOSS_LOCK,
 *           Zero-GC computeHudBuffSignature/InGameRankingManager/PetCombatDamageHandler, Ranking cache 15s, JVM flags.
 */
public final class ServerPerfCluster1SmokeTest {
    private static int checks = 0;

    private ServerPerfCluster1SmokeTest() {}

    private static void check(boolean cond, String msg) {
        if (!cond) throw new IllegalStateException("PERF_SMOKE_FAIL: " + msg);
        checks++;
    }

    public static int runAll(Path root) throws Exception {
        checks = 0;
        Path tmpDir = Files.createTempDirectory("tlr_perf_c1_");
        Path prevSaveDir = PlayerAccount.saveDir;
        try {
            testAsyncCoalesceAndOrdered(tmpDir);
            testRequestUrgentSave(tmpDir);
            testPacketWriterMethodHandleAndThreadLocal();
            testCluster1Contracts(root);
            testZoneIndexAndO1Remove();
            testHudSigCacheDotFormatAndPetView();
            testQaPerfFixes(tmpDir);
            testCluster2Contracts(root);
        } finally {
            AsyncStoreIoExecutor.flushAllSync(3000L);
            PlayerAccount.saveDir = prevSaveDir;
            try (Stream<Path> walk = Files.walk(tmpDir)) {
                walk.sorted(Comparator.reverseOrder()).forEach(p -> { try { Files.deleteIfExists(p); } catch (IOException ignored) {} });
            }
        }
        return checks;
    }

    private static void testAsyncCoalesceAndOrdered(Path tmpDir) throws Exception {
        AsyncStoreIoExecutor.flushAllSync(3000L);
        AsyncStoreIoExecutor.resetMetricsForTest();

        CountDownLatch gate = new CountDownLatch(1);
        CountDownLatch started = new CountDownLatch(1);
        AsyncStoreIoExecutor.enqueueOrdered(() -> {
            started.countDown();
            try { gate.await(2L, TimeUnit.SECONDS); } catch (InterruptedException ignored) { Thread.currentThread().interrupt(); }
        });
        check(started.await(2L, TimeUnit.SECONDS), "TLR-AsyncStoreIO worker phải chạy");

        Path coalFile = tmpDir.resolve("coal.txt");
        for (int i = 0; i < 10; i++) {
            final String val = "v" + i;
            AsyncStoreIoExecutor.enqueueCoalesced("smoke:coal", () -> {
                try { Files.writeString(coalFile, val, StandardCharsets.UTF_8); } catch (IOException ignored) {}
            });
        }
        Path orderFile = tmpDir.resolve("ordered.log");
        for (int i = 0; i < 5; i++) {
            final String line = i + "\n";
            AsyncStoreIoExecutor.enqueueOrdered(() -> {
                try {
                    Files.write(orderFile, line.getBytes(StandardCharsets.UTF_8),
                        StandardOpenOption.CREATE, StandardOpenOption.WRITE, StandardOpenOption.APPEND);
                } catch (IOException ignored) {}
            });
        }
        gate.countDown();
        check(AsyncStoreIoExecutor.flushAllSync(3000L), "flushAllSync phải rút cạn hàng đợi");
        check("v9".equals(Files.readString(coalFile, StandardCharsets.UTF_8)), "Coalesce phải giữ bản ghi cuối v9");
        check(AsyncStoreIoExecutor.getCoalescedSkipped() == 9L && AsyncStoreIoExecutor.getTotalEnqueued() == 16L
            && AsyncStoreIoExecutor.getTotalWritten() == 7L, "Metric coalesce/written sai");
        check("0\n1\n2\n3\n4\n".equals(Files.readString(orderFile, StandardCharsets.UTF_8)), "enqueueOrdered phải giữ đúng thứ tự FIFO");
    }

    private static void testRequestUrgentSave(Path tmpDir) throws Exception {
        PlayerAccount.saveDir = tmpDir;
        PlayerAccount pa = new PlayerAccount();
        pa.username = "urgent_smoke_u1";
        pa.initCharacter("UrgentHero", 1);
        pa.gold = 77_777L;
        PlayerSaveScheduler.requestUrgentSave(pa);
        pa.gold = 88_888L;
        PlayerSaveScheduler.requestUrgentSave(pa);
        check(AsyncStoreIoExecutor.flushAllSync(3000L), "flushAllSync sau requestUrgentSave phải thành công");
        PlayerAccount loaded = PlayerAccount.loadFromJson(tmpDir.resolve("urgent_smoke_u1.json"));
        check(loaded != null && loaded.gold == 88_888L && PlayerSaveScheduler.getPendingCount() == 0,
            "requestUrgentSave phải ghi bản mới nhất 88888 Vàng và xóa dirty");
    }

    private static void testPacketWriterMethodHandleAndThreadLocal() throws Exception {
        Class<?> bridge = Class.forName("NetBridge");
        Method mIsPkt = bridge.getMethod("isPacket", Object.class);
        Method mCmd = bridge.getMethod("getCmd", Object.class);
        Method mData = bridge.getMethod("getData", Object.class);

        Object smallPkt = PacketWriter.build(92, out -> {
            out.writeByte(99);
            out.writeInt(123456);
            out.writeUTF("PerfOk");
        });
        check((Boolean) mIsPkt.invoke(null, smallPkt) && ((Byte) mCmd.invoke(null, smallPkt) & 0xFF) == 92,
            "PacketWriter MethodHandle build sai cmd");
        try (DataInputStream in = new DataInputStream(new ByteArrayInputStream((byte[]) mData.invoke(null, smallPkt)))) {
            check(in.readByte() == 99 && in.readInt() == 123456 && "PerfOk".equals(in.readUTF()) && in.available() == 0,
                "Payload PacketWriter nhỏ sai byte");
        }

        byte[] big = new byte[10_000];
        big[0] = 42;
        big[9999] = 99;
        Object bigPkt = PacketWriter.build(55, out -> out.write(big));
        byte[] bigOut = (byte[]) mData.invoke(null, bigPkt);
        check(bigOut.length == 10_000 && bigOut[0] == 42 && bigOut[9999] == 99,
            "Payload >8192 bytes sai dữ liệu sau thu hồi buffer");

        final byte[][] innerData = new byte[1][];
        Object outer = PacketWriter.build(9, out -> {
            out.writeUTF("OUTER");
            Object inner = PacketWriter.build(10, iOut -> iOut.writeInt(777));
            try { innerData[0] = (byte[]) mData.invoke(null, inner); } catch (Exception e) { throw new IOException(e); }
        });
        try (DataInputStream inO = new DataInputStream(new ByteArrayInputStream((byte[]) mData.invoke(null, outer)));
             DataInputStream inI = new DataInputStream(new ByteArrayInputStream(innerData[0]))) {
            check("OUTER".equals(inO.readUTF()) && inO.available() == 0 && inI.readInt() == 777 && inI.available() == 0,
                "Re-entrant PacketWriter.build không được làm lẫn buffer");
        }
    }

    private static void testCluster1Contracts(Path root) throws Exception {
        Path srv = root.resolve("Server/src/tlr/server");
        check(Files.readAllLines(srv.resolve("AsyncStoreIoExecutor.java"), StandardCharsets.UTF_8).size() <= 220,
            "AsyncStoreIoExecutor.java phải <= 220 dòng");
        check(Files.readAllLines(srv.resolve("ServerPerfCluster1SmokeTest.java"), StandardCharsets.UTF_8).size() <= 400,
            "ServerPerfCluster1SmokeTest.java phải <= 400 dòng");
        String mainSrc = Files.readString(srv.resolve("TlrServerMain.java"), StandardCharsets.UTF_8);
        check(mainSrc.contains("new Server(262144, 131072)") && !mainSrc.contains("new Server(524288")
            && mainSrc.contains("MH_IS_PACKET") && mainSrc.contains("MH_GET_CMD") && mainSrc.contains("MH_GET_DATA"),
            "TlrServerMain phải dùng buffer 262144/131072 và cached MethodHandle");
        String pwSrc = Files.readString(srv.resolve("PacketWriter.java"), StandardCharsets.UTF_8);
        check(pwSrc.contains("MH_CREATE_PACKET") && pwSrc.contains("ThreadLocal") && pwSrc.contains("8192"),
            "PacketWriter phải dùng MethodHandle + ThreadLocal <= 8192");
        check(WsTcpBridge.MAX_TOTAL_CONNECTIONS == 1500 && WsTcpBridge.MAX_CONNECTIONS_PER_IP == 32,
            "WsTcpBridge phải nâng lên 1500 / 32");
    }

    private static void testZoneIndexAndO1Remove() {
        GameWorld.ZoneInstance z1 = GameWorld.getZone(8, 2);
        GameWorld.ZoneInstance z2 = GameWorld.getZone(7, 2);
        PlayerAccount p = new PlayerAccount();
        p.username = "__perf_c2_zone";
        p.playerId = 890_101;
        p.initCharacter("PerfZoneC2", 1);
        p.conn = new ClanSmokeTest.MockConn();
        p.mapId = 8;
        p.zoneId = 2;

        final int dropId = 991_234;
        try {
            z1.players.clear();
            z1.players.add(p);
            check(p.currentZone == z1 && GameWorld.ACTIVE_ZONES.contains(z1),
                "ZonePlayerList.add phải gán p.currentZone và ACTIVE_ZONES");

            z1.players.remove(p);
            check(p.currentZone == null && !GameWorld.ACTIVE_ZONES.contains(z1),
                "ZonePlayerList.remove phải xóa currentZone và ACTIVE_ZONES khi rỗng");

            ((java.util.concurrent.CopyOnWriteArrayList<PlayerAccount>) z1.players).addIfAbsent(p);
            check(p.currentZone == z1 && GameWorld.ACTIVE_ZONES.contains(z1),
                "ZonePlayerList.addIfAbsent phải giữ đồng bộ ACTIVE_ZONES");
            z1.players.clear();
            check(p.currentZone == null && !GameWorld.ACTIVE_ZONES.contains(z1),
                "ZonePlayerList.clear phải dọn currentZone và ACTIVE_ZONES");

            z1.players.add(p);
            MapTransferManager.removeFromCurrentZone(p, (byte) 0);
            check(!z1.players.contains(p) && p.currentZone == null && !GameWorld.ACTIVE_ZONES.contains(z1),
                "removeFromCurrentZone O(1) phải gỡ player khỏi currentZone");

            z2.players.clear();
            z2.drops.clear();
            GameWorld.GroundDrop gd = new GameWorld.GroundDrop();
            gd.dropId = dropId;
            gd.templateId = 170;
            gd.expireAtMs = System.currentTimeMillis() - 5_000L;
            z2.drops.put(dropId, gd);
            check(GameWorld.DROP_ACTIVE_ZONES.contains(z2), "ZoneDropMap.put phải đánh dấu DROP_ACTIVE_ZONES");
            GameWorld.GroundDrop gdKeep = new GameWorld.GroundDrop();
            gdKeep.dropId = dropId + 1; gdKeep.templateId = 170; gdKeep.expireAtMs = System.currentTimeMillis() + 60_000L;
            z2.drops.put(dropId + 1, gdKeep);
            MobZoneAiLoop.tickWorld();
            check(!z2.drops.containsKey(dropId) && z2.drops.containsKey(dropId + 1) && GameWorld.DROP_ACTIVE_ZONES.contains(z2),
                "DROP_ACTIVE_ZONES phải giữ lại khu khi còn drop mới");
            GameWorld.DROP_ACTIVE_ZONES.remove(z2);
            z2.syncDropActive();
            check(GameWorld.DROP_ACTIVE_ZONES.contains(z2), "syncDropActive phải phục hồi khu khi có drop mới");
            z2.drops.remove(dropId + 1);
            check(!GameWorld.DROP_ACTIVE_ZONES.contains(z2), "DROP_ACTIVE_ZONES phải gỡ khu khi rỗng");
        } finally {
            z1.players.remove(p);
            z2.drops.remove(dropId);
            z2.drops.remove(dropId + 1);
        }
    }

    private static void testHudSigCacheDotFormatAndPetView() {
        long now = System.currentTimeMillis();
        PlayerAccount p = new PlayerAccount();
        p.username = "__perf_c2_hud";
        p.playerId = 890_102;
        p.initCharacter("PerfHudC2", 1);
        p.mapId = 8;
        p.zoneId = 2;
        p.conn = new ClanSmokeTest.MockConn();

        long sigBase = PacketWriter.computeHudBuffSignature(p, now);
        p.itemBuffUntilMs.put(320, now + 60_000L);
        long sigItem = PacketWriter.computeHudBuffSignature(p, now);
        check(sigItem != sigBase, "computeHudBuffSignature phải đổi khi bật item buff #320");
        p.itemBuffUntilMs.clear();
        check(PacketWriter.computeHudBuffSignature(p, now) == sigBase, "computeHudBuffSignature phải về gốc khi tắt item buff");

        p.shenronBuffType = 3;
        p.shenronBuffUntilMs = now + 60_000L;
        long sigShen = PacketWriter.computeHudBuffSignature(p, now);
        check(sigShen != sigBase, "computeHudBuffSignature phải đổi khi bật buff Rồng Thần");
        p.shenronBuffType = 0;
        p.shenronBuffUntilMs = 0L;
        check(PacketWriter.computeHudBuffSignature(p, now) == sigBase, "computeHudBuffSignature phải về gốc khi tắt buff Rồng Thần");

        p.mapId = 54;
        long sigCold = PacketWriter.computeHudBuffSignature(p, now);
        check(sigCold != sigBase, "computeHudBuffSignature phải đổi khi chịu lạnh Cold #54");
        p.mapId = 8;
        check(PacketWriter.computeHudBuffSignature(p, now) == sigBase, "computeHudBuffSignature phải về gốc khi rời Cold");

        check("0".equals(InGameRankingManager.formatDotNumber(0L))
            && "999".equals(InGameRankingManager.formatDotNumber(999L))
            && "1.000".equals(InGameRankingManager.formatDotNumber(1000L))
            && "1.234.567.890".equals(InGameRankingManager.formatVnNumber(1_234_567_890L))
            && "-1.000.000".equals(InGameRankingManager.formatDotNumber(-1_000_000L))
            && "-9.223.372.036.854.775.808".equals(InGameRankingManager.formatDotNumber(Long.MIN_VALUE)),
            "InGameRankingManager.formatDotNumber sai định dạng dấu chấm");

        String k1 = "__perf_c2_rk1", k2 = "__perf_c2_rk2";
        PlayerAccount a1 = new PlayerAccount();
        a1.username = k1; a1.initCharacter("PerfRankOne", 1); a1.level = 40; a1.exp = 1000L;
        PlayerAccount a2 = new PlayerAccount();
        a2.username = k2; a2.initCharacter("PerfRankTwo", 2); a2.level = 79; a2.exp = 9_000_000L;
        GameWorld.ZoneInstance z1 = GameWorld.getZone(8, 2);
        try {
            PlayerAccount.ACCOUNTS.put(k1, a1);
            PlayerPowerRankingManager.invalidateCache();
            long tCache = 1_000_000L;
            String j1 = PlayerPowerRankingManager.getRankingJson(10, tCache);
            PlayerAccount.ACCOUNTS.put(k2, a2);
            String j2 = PlayerPowerRankingManager.getRankingJson(10, tCache + 5_000L);
            check(j1.equals(j2), "PlayerPowerRankingManager phải giữ nguyên snapshot trong TTL 15s");
            String j3 = PlayerPowerRankingManager.getRankingJson(10, tCache + 16_000L);
            check(!j3.equals(j1) && j3.contains("PerfRankTwo"), "PlayerPowerRankingManager phải làm mới sau TTL 15s");
            PlayerPowerRankingManager.invalidateCache();
            String j4 = PlayerPowerRankingManager.getRankingJson(10, tCache + 16_100L);
            check(j4.contains("PerfRankTwo"), "invalidateCache phải cho phép build lại ngay");

            z1.players.add(p);
            PetManager.grantOrReplaceDisciple(p, false, false);
            p.pet.status = 1;
            p.pet.hp = p.pet.maxHp;
            PlayerAccount view1 = PetCombatDamageHandler.buildLivePetCombatant(p);
            p.pet.hp = Math.max(1L, p.pet.hp - 35L);
            PlayerAccount view2 = PetCombatDamageHandler.buildLivePetCombatant(p);
            check(view1 != null && view1 == view2 && view1 == p.pet.cachedCombatantView && view2.hp == p.pet.hp,
                "buildLivePetCombatant phải tái sử dụng cachedCombatantView và cập nhật đúng HP");
        } finally {
            z1.players.remove(p);
            PlayerAccount.ACCOUNTS.remove(k1);
            PlayerAccount.ACCOUNTS.remove(k2);
            PlayerPowerRankingManager.invalidateCache();
        }
    }

    private static void testQaPerfFixes(Path tmpDir) throws Exception {
        Path wfDir = tmpDir.resolve("wf"), clanDir = tmpDir.resolve("clans");
        Files.createDirectories(wfDir); Files.createDirectories(clanDir);
        try {
            WelfareDataStore.setStorageDirForTest(wfDir);
            WelfareDataStore.PlayerWelfareState st = WelfareDataStore.getOrLoadState(890_201, System.currentTimeMillis());
            CountDownLatch wfStart = new CountDownLatch(1), wfGate = new CountDownLatch(1);
            AsyncStoreIoExecutor.enqueueOrdered(() -> { wfStart.countDown(); try { wfGate.await(2L, TimeUnit.SECONDS); } catch (InterruptedException ignored) {} });
            check(wfStart.await(2L, TimeUnit.SECONDS), "Welfare gate worker phải chạy");
            st.onlineSecondsToday = 111L; WelfareDataStore.savePlayerStateNow(st);
            st.onlineSecondsToday = 222L; WelfareDataStore.savePlayerStateNow(st);
            wfGate.countDown(); check(AsyncStoreIoExecutor.flushAllSync(3000L), "flush welfare coalesce");
            check(Files.readString(wfDir.resolve("welfare_890201.json"), StandardCharsets.UTF_8).contains("\"onlineSecondsToday\": 222"),
                "Welfare coalesce phải ghi bản mới nhất json2=222");

            ClanDataStore.setStoreDirForTest(clanDir, false);
            ClanDataStore.ClanRecord cr = new ClanDataStore.ClanRecord(); cr.id = 777; cr.name = "NoZombie";
            ClanDataStore.saveClan(cr); check(AsyncStoreIoExecutor.flushAllSync(3000L), "flush save clan");
            check(Files.exists(clanDir.resolve("clan_777.json")), "Phải tồn tại clan_777.json trước khi giải tán");
            Files.writeString(clanDir.resolve("clan_777.json.tmp"), "{}", StandardCharsets.UTF_8);
            CountDownLatch clStart = new CountDownLatch(1), clGate = new CountDownLatch(1);
            AsyncStoreIoExecutor.enqueueOrdered(() -> { clStart.countDown(); try { clGate.await(2L, TimeUnit.SECONDS); } catch (InterruptedException ignored) {} });
            check(clStart.await(2L, TimeUnit.SECONDS), "Clan gate worker phải chạy");
            synchronized (ClanDataStore.CLAN_LOCK) { ClanDataStore.markDeletedLocked(777); }
            ClanDataStore.deleteClanFile(777);
            ClanDataStore.writeClanJsonAsyncOrDirect(777, "{\"id\":777}");
            clGate.countDown(); check(AsyncStoreIoExecutor.flushAllSync(3000L), "flush delete clan");
            check(!Files.exists(clanDir.resolve("clan_777.json")) && !Files.exists(clanDir.resolve("clan_777.json.tmp")),
                "Clan giải tán không được hồi sinh file zombie");

            List<MailboxDataStore.MailRecord> bigBox = new ArrayList<>(50);
            for (int i = 0; i < 50; i++) {
                MailboxDataStore.MailRecord m = new MailboxDataStore.MailRecord();
                m.id = i + 1; m.senderName = "Sender"; m.receiverName = "Receiver";
                m.title = "Title_" + i; m.content = "X".repeat(400);
                for (int j = 0; j < 127; j++) m.items.add(new PlayerAccount.ItemInst(170, 1));
                bigBox.add(m);
            }
            List<MailboxDataStore.MailRecord> safe = MailboxManager.selectSafeMailPacketList(bigBox, true);
            check(!safe.isEmpty() && safe.size() < 50, "Mailbox phải cắt danh sách theo trần 48000 bytes: " + safe.size());
            ByteArrayOutputStream baos = new ByteArrayOutputStream(); DataOutputStream dos = new DataOutputStream(baos);
            dos.writeByte(0); dos.writeByte(safe.size());
            for (MailboxDataStore.MailRecord m : safe) MailboxManager.writeMailEntry(dos, m, true);
            dos.flush();
            check(baos.size() <= MailboxManager.MAX_MAIL_PACKET_BYTES, "Payload cmd=60 phải <= 48000 bytes: " + baos.size());
            MailboxDataStore.MailRecord giant = new MailboxDataStore.MailRecord();
            giant.id = 999; giant.content = "G".repeat(50_000);
            check(MailboxManager.selectSafeMailPacketList(Collections.singletonList(giant), false).size() == 1,
                "Phải luôn cho phép ít nhất 1 thư đầu nếu hợp lệ");
        } finally {
            WelfareDataStore.setStorageDirForTest(null);
            ClanDataStore.setStoreDirForTest(null, false);
        }
    }

    private static void testCluster2Contracts(Path root) throws Exception {
        Path srv = root.resolve("Server/src/tlr/server");
        String gw = Files.readString(srv.resolve("GameWorld.java"), StandardCharsets.UTF_8);
        check(gw.contains("newScheduledThreadPool(4") && gw.contains("ACTIVE_ZONES") && gw.contains("DROP_ACTIVE_ZONES"),
            "GameWorld phải dùng 4 luồng scheduler + ACTIVE_ZONES + DROP_ACTIVE_ZONES");
        check(Files.readAllLines(srv.resolve("GameWorld.java"), StandardCharsets.UTF_8).size() <= 699,
            "GameWorld.java phải <= 699 dòng");

        String btr = Files.readString(srv.resolve("BossTickRoamAi.java"), StandardCharsets.UTF_8);
        check(btr.contains("flushPendingMove") && btr.contains("clearDeferredMoveCollector"),
            "BossTickRoamAi phải broadcast move ngoài BOSS_LOCK");
        for (String fn : java.util.List.of("PetAiLoopService.java", "DragonShenronManager.java", "MobZoneAiLoop.java")) {
            String src = Files.readString(srv.resolve(fn), StandardCharsets.UTF_8);
            check(src.contains("ACTIVE_ZONES") && !src.contains("ZONES.values()"),
                fn + " phải duyệt ACTIVE_ZONES thay vì ZONES.values()");
        }
        String mtm = Files.readString(srv.resolve("MapTransferManager.java"), StandardCharsets.UTF_8);
        check(mtm.contains("p.currentZone") && mtm.contains("ACTIVE_ZONES"),
            "MapTransferManager phải gỡ zone O(1) qua p.currentZone");
        String ig = Files.readString(srv.resolve("InGameRankingManager.java"), StandardCharsets.UTF_8);
        check(ig.contains("formatDotNumber") && !ig.contains("DecimalFormat"),
            "InGameRankingManager phải bỏ DecimalFormat và dùng formatDotNumber");
        String rk = Files.readString(srv.resolve("PlayerPowerRankingManager.java"), StandardCharsets.UTF_8);
        check(rk.contains("15_000L") && rk.contains("invalidateCache"),
            "PlayerPowerRankingManager phải có cache 15s + invalidateCache");
        String pcd = Files.readString(srv.resolve("PetCombatDamageHandler.java"), StandardCharsets.UTF_8);
        check(pcd.contains("cachedCombatantView"), "PetCombatDamageHandler phải tái sử dụng cachedCombatantView");

        String bat = Files.readString(root.resolve("Chay-Server-TLR.bat"), StandardCharsets.UTF_8);
        String sh = Files.readString(root.resolve("start-vps-server.sh"), StandardCharsets.UTF_8);
        check(bat.contains("-Xms512M") && bat.contains("-XX:+UseG1GC") && bat.contains("-XX:MaxGCPauseMillis=50"),
            "Chay-Server-TLR.bat thiếu JVM flags G1GC");
        check(sh.contains("-Xms512M") && sh.contains("-XX:+UseG1GC") && sh.contains("-XX:MaxGCPauseMillis=50"),
            "start-vps-server.sh thiếu JVM flags G1GC");
    }
}
