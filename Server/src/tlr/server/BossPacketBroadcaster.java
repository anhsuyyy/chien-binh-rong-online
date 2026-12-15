package tlr.server;

/**
 * Network packet broadcasts for Boss entities (cmd=25/51/52/79/5/82/16).
 * Hard invariant: 5th boolean of cmd=82 (isSensor) is ALWAYS false.
 */
final class BossPacketBroadcaster {
    static final class PendingMove {
        final GameWorld.ZoneInstance zone;
        final BossRuntime rt;
        final int bossPlayerId;
        final float destX, destY;
        final boolean flying, hop;
        PendingMove(GameWorld.ZoneInstance zone, BossRuntime rt, int bossPlayerId, float destX, float destY, boolean flying, boolean hop) {
            this.zone = zone; this.rt = rt; this.bossPlayerId = bossPlayerId; this.destX = destX; this.destY = destY;
            this.flying = flying; this.hop = hop;
        }
    }

    private static final ThreadLocal<java.util.List<PendingMove>> DEFERRED_MOVES = new ThreadLocal<>();

    static void setDeferredMoveCollector(java.util.List<PendingMove> list) { DEFERRED_MOVES.set(list); }
    static void clearDeferredMoveCollector() { DEFERRED_MOVES.remove(); }

    private BossPacketBroadcaster() {}

    static void broadcastBossSpawn(GameWorld.ZoneInstance z, BossRuntime rt, boolean capsuleLanding) {
        if (z == null || z.players.isEmpty()) return;
        final byte enterType = (byte) (capsuleLanding ? 1 : 0);
        z.broadcast(25, out -> PacketWriter.writePlayerDataDivery(out, rt.actor, false, enterType));
        z.broadcast(52, out -> {
            out.writeByte(16);
            out.writeInt(rt.actor.playerId);
            out.writeLong(rt.actor.mp);
            out.writeLong(rt.actor.maxMp);
        });
    }

    static void broadcastBossExitMap(GameWorld.ZoneInstance z, int bossPlayerId, byte exitType) {
        if (z == null || z.players.isEmpty()) return;
        z.broadcast(51, out -> {
            out.writeInt(bossPlayerId);
            out.writeByte(exitType);
        });
    }

    static void setBossPkType(GameWorld.ZoneInstance z, BossRuntime rt, byte pkType) {
        rt.actor.pkType = pkType;
        if (z != null && !z.players.isEmpty()) {
            z.broadcast(79, out -> {
                out.writeByte(3);
                out.writeInt(rt.actor.playerId);
                out.writeByte(pkType);
            });
        }
    }

    static void broadcastBossChat(GameWorld.ZoneInstance z, int bossPlayerId, String text) {
        if (z == null || z.players.isEmpty() || text == null || text.isEmpty()) return;
        z.broadcast(5, out -> {
            out.writeByte(0);
            out.writeInt(bossPlayerId);
            out.writeUTF(text);
        });
    }

    static void notifyCcImmuneBoss(GameWorld.ZoneInstance z, BossRuntime rt) {
        if (z == null || rt == null) return;
        long now = System.currentTimeMillis();
        boolean shouldChat;
        int bossId;
        synchronized (BossAiManager.BOSS_LOCK) {
            shouldChat = (now - rt.lastDodgeChatMs >= 1400L);
            if (shouldChat) rt.lastDodgeChatMs = now;
            bossId = rt.actor.playerId;
        }
        if (shouldChat) {
            broadcastBossChat(z, bossId, "Chiêu khống chế vô tác dụng với ta!!");
        }
    }

    static void broadcastBossHpUpdate(GameWorld.ZoneInstance z, BossRuntime rt) {
        BossRuntime.syncMetadataMirror(rt);
        rt.lastHpSyncSentMs = System.currentTimeMillis();
        if (z == null || z.players.isEmpty()) return;
        z.broadcast(52, out -> {
            out.writeByte(5);
            out.writeInt(rt.actor.playerId);
            out.writeLong(rt.actor.hp);
            out.writeLong(rt.actor.maxHp);
        });
    }

    static void broadcastBossHop(GameWorld.ZoneInstance z, BossRuntime rt) {
        if (z == null || rt == null || rt.actor == null || z.players.isEmpty()) return;
        final int bossId = rt.actor.playerId;
        java.util.List<PendingMove> batch = DEFERRED_MOVES.get();
        if (batch != null) { batch.add(new PendingMove(z, rt, bossId, 0f, 0f, false, true)); return; }
        z.broadcast(47, out -> { out.writeInt(bossId); out.writeByte(0); });
    }

    static void broadcastBossMove(
        GameWorld.ZoneInstance z, BossRuntime rt, float destX, float destY, boolean flying, boolean isSensor, long now
    ) {
        rt.actor.x = destX;
        rt.actor.y = destY;
        rt.actor.isFlying = flying;
        rt.lastMovePacketMs = now;
        BossRuntime.syncMetadataMirror(rt);
        if (z == null || z.players.isEmpty()) return;
        java.util.List<PendingMove> batch = DEFERRED_MOVES.get();
        if (batch != null) {
            batch.add(new PendingMove(z, rt, rt.actor.playerId, destX, destY, flying, false));
            return;
        }
        broadcastBossMovePacket(z, rt.actor.playerId, destX, destY, flying);
    }

    static void flushPendingMove(PendingMove pm) {
        if (pm == null || pm.zone == null || pm.zone.players.isEmpty()) return;
        BossRuntime rt = pm.rt;
        synchronized (BossAiManager.BOSS_LOCK) {
            if (rt == null || rt.actor == null || rt.actor.hp <= 0L
                    || rt.state == BossRuntime.STATE_REST || rt.state == BossRuntime.STATE_DYING
                    || rt.actor.mapId != pm.zone.mapId || rt.actor.zoneId != pm.zone.zoneId) {
                return;
            }
        }
        if (pm.hop) { pm.zone.broadcast(47, out -> { out.writeInt(pm.bossPlayerId); out.writeByte(0); }); return; }
        broadcastBossMovePacket(pm.zone, pm.bossPlayerId, pm.destX, pm.destY, pm.flying);
    }

    static void broadcastBossMovePacket(
        GameWorld.ZoneInstance z, int bossPlayerId, float destX, float destY, boolean flying
    ) {
        if (z == null || z.players.isEmpty()) return;
        // CRITICAL: 5th boolean of cmd=82 (Box2D setSensor) MUST ALWAYS be false on ground.
        final boolean safeSensor = false;
        z.broadcast(82, out -> {
            out.writeInt(bossPlayerId);
            out.writeFloat(destX);
            out.writeFloat(destY);
            out.writeBoolean(flying);
            out.writeBoolean(safeSensor);
        });
    }

    static void broadcastBossTeleport(
        GameWorld.ZoneInstance z, BossRuntime rt, float destX, float destY, boolean flying, long now
    ) {
        rt.actor.x = destX;
        rt.actor.y = destY;
        rt.actor.isFlying = flying;
        rt.lastMovePacketMs = now;
        BossRuntime.syncMetadataMirror(rt);
        if (z == null || z.players.isEmpty()) return;
        z.broadcast(79, out -> {
            out.writeByte(0);
            out.writeInt(rt.actor.playerId);
            out.writeByte(flying ? 1 : 0);
        });
        z.broadcast(16, out -> {
            out.writeInt(rt.actor.playerId);
            out.writeFloat(destX);
            out.writeFloat(destY);
        });
        final boolean safeSensor = false;
        z.broadcast(82, out -> {
            out.writeInt(rt.actor.playerId);
            out.writeFloat(destX);
            out.writeFloat(destY);
            out.writeBoolean(flying);
            out.writeBoolean(safeSensor);
        });
    }

    static String[][] resolveBossDialogue(String nm, String squadKey, boolean multiPhase) {
        if (nm.contains("Xên") || nm.contains("Cell")) {
            return new String[][]{
                {"Cơ thể hoàn mỹ của Xên sẽ nghiền nát tất cả!!", "Bước lên võ đài chịu chết đi!"},
                {"Kamehameha của ta còn mạnh hơn cả Goku!", "Tế bào Saiyan và Namek đang sôi sục!!", "Quá yếu ớt!"},
                {multiPhase ? "Hấp thụ hoàn tất! Tiến hóa lên cấp độ tiếp theo!!" : "Không thể nào... cơ thể hoàn mỹ của ta...!!"}
            };
        }
        if ("APK_19_20".equals(squadKey) || "PIC_POC_KK".equals(squadKey) || nm.contains("APK") || nm.contains("Android")) {
            return new String[][]{
                {"Dữ liệu chiến đấu của ngươi đã phân tích xong!", "Để xem ngươi trụ được bao lâu!"},
                {"Hấp thụ năng lượng!", "Mục tiêu đã bị khóa!", "Ngươi không thể thắng người máy đâu!"},
                {"Hệ thống... quá tải năng lượng rồi..."}
            };
        }
        if (nm.contains("Broly")) {
            return new String[][]{
                {"Tránh xa ta ra đừng để ta nóng!!", "Kakarot!! Sức mạnh Saiyan đang trào dâng!!"},
                {"Hahaha! Chỉ có bấy nhiêu thôi sao?!", "Kakarot!! Ta sẽ nghiền nát tất cả!", "Mi làm ta nổi giận rồi đấy!!"},
                {"Các ngươi chờ đấy, ta sẽ quay lại sau!"}
            };
        }
        if (nm.contains("Fide") || nm.contains("Frieza") || nm.contains("Cooler")
            || nm.contains("Zarbon") || nm.contains("Dodoria") || nm.contains("Kiwi")
            || nm.contains("Kuku") || nm.contains("Mập Đầu Đinh") || nm.contains("Rambo")) {
            return new String[][]{
                {"Xem bản lĩnh của ngươi tới đâu nào!", "Các ngươi tới số mới gặp phải bản đại vương!"},
                {"Ta chính là bá chủ vũ trụ!", "Đỡ lấy Đĩa Hủy Diệt này!!", "Quá chậm chạp!"},
                {multiPhase ? "Ác quỷ biến hình, hêy aaa......." : "Không thể tin nổi... ta lại bại dưới tay ngươi..."}
            };
        }
        if (nm.contains("Dabura") || nm.contains("Ma Bư") || nm.contains("Super Bư") || nm.contains("Kid Bư")) {
            return new String[][]{
                {"Khí lực Ma Giới đã hồi sinh!! Bước vào đây chỉ có đường chết!", "Ma vương Babidi sẽ thống trị vũ trụ này!"},
                {"Hahahaha! Biến thành sôcôla hết đi!!", "Sức mạnh Ma Giới là bất diệt!!", "Ngươi không đủ sức chống lại Ma Bư đâu!"},
                {multiPhase ? "Nộ khí Ma Bư bùng nổ! Tiến hóa hình thái mới!!" : "Không thể nào... sức mạnh Ma Giới của ta...!!"}
            };
        }
        if ("GINYU".equals(squadKey)) {
            return new String[][]{
                {"Tiểu đội Sát Thủ Ginyu xin trình diện!", "Chuẩn bị chịu trận đi!"},
                {"Đội hình tấn công chớp nhoáng!", "Ngươi không thoát khỏi Tiểu đội Ginyu đâu!"},
                {"Ngài Fide... xin hãy báo thù cho chúng thần..."}
            };
        }
        if ("BARDOCK".equals(squadKey) || nm.contains("Raditz")) {
            return new String[][]{
                {"Chiến binh Saiyan tinh nhuệ xuất kích!", "Muốn bước qua đây hãy thắng bọn ta trước!"},
                {"Đỡ đòn chưởng Saiyan này!!", "Niềm kiêu hãnh chiến binh Saiyan bất diệt!"},
                {multiPhase ? "Nappa!! Tiếp ứng ngay!!" : "Khá lắm chiến binh..."}
            };
        }
        if (nm.contains("Piccolo") || nm.contains("Garlic")) {
            return new String[][]{
                {"Thế giới này sẽ thuộc về Đại Ma Vương!", "Lũ sâu kiến dám ngáng đường ta sao?!"},
                {"Ma Quang Sát Pháo!!", "Sức mạnh bóng tối vô biên!"},
                {"Không thể nào... ta sẽ còn tái sinh!"}
            };
        }
        if (nm.contains("Jiren") || nm.contains("Black") || nm.contains("Omega") || nm.contains("Janemba") || nm.contains("Bojack")) {
            return new String[][]{
                {"Sức mạnh tuyệt đối không dung thứ kẻ yếu!", "Bước lên đây nếu ngươi dám đối đầu ta!"},
                {"Hãy nếm thử uy lực thần thánh!!", "Ngươi khá đấy, nhưng vẫn chưa đủ đâu!", "Biến mất đi!!"},
                {multiPhase ? "Ta sẽ tung toàn bộ 100% sức mạnh thật sự!!" : "Thật đáng kinh ngạc... ngươi đã vượt qua giới hạn rồi!"}
            };
        }
        return new String[][]{
            {"Ai to gan dám bước vào lãnh địa của " + nm + "?!", "Muốn qua đây thì hãy thắng ta trước đã!"},
            {"Xem tuyệt kỹ của " + nm + " đây!!", "Đừng hòng chạy thoát!"},
            {"Khá lắm... hôm nay ta nhận thua!"}
        };
    }
}
