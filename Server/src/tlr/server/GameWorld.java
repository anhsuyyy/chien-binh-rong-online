package tlr.server;

import com.esotericsoftware.kryonet.Connection;

import java.io.IOException;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

public final class GameWorld {
    public static final int ZONES_PER_MAP = 5; // 5 zones per map (Khu 0..4)
    static final AtomicInteger NEXT_DROP_ID = new AtomicInteger(1);
    private static final ScheduledExecutorService SCHEDULER = Executors.newScheduledThreadPool(4, r -> {
        Thread t = new Thread(r, "tlr-sched");
        t.setDaemon(true);
        return t;
    });
    private static volatile boolean schedulerStarted = false;

    public static class LiveMob {
        public int mobId;
        public int templateId;
        public byte variantId;
        public float x, y;
        public float spawnX, spawnY, lastSyncX, lastSyncY;
        public byte chaseMode; public int chaseTargetId;
        public int level;
        public long baseMaxHp;
        public long hp, maxHp;
        public long customAttack = 0L;
        public long respawnAtMs = 0L;
        public boolean noRespawn = false;
        public long blindUntilMs = 0L;
        public long bindUntilMs = 0L;
        public long sleepUntilMs = 0L;
        public int sleepWakeBonusPct = 50;
        public long socolaUntilMs = 0L;
        public int socolaBonusPct = 0;
        public long mafubaUntilMs = 0L;
        public int mafubaCasterId = -1;
        public long mafubaTrueDmgPerSec = 0L;
        public long lastAttackMs = 0L;
        // Passive vs Aggressive AI state
        public int aggroPlayerId = -1;
        public long aggroUntilMs = 0L;
        // Server-wide World Boss metadata
        public boolean isWorldBoss = false;
        public int worldBossId = -1;
        public String bossDisplayName = null;
        public int bossZoneId = 0;
        public int bossMapId = 0;
        public int bossRespawnMinutes = 15;
        public int[] bossSpecialDrops = null;
        public int[] bossSpecialDropRates = null;
    }

    public static final List<LiveMob> ACTIVE_WORLD_BOSSES = new CopyOnWriteArrayList<>();

    public static class GroundDrop {
        public int dropId;
        public int templateId;
        public int quantity;
        public long goldAmount;
        public float x, y;
        public int ownerPlayerId;
        public long createdAtMs;
        public long expireAtMs;
        public int equipQuality = -1;
    }

    public static final Set<ZoneInstance> ACTIVE_ZONES = ConcurrentHashMap.newKeySet();
    public static final Set<ZoneInstance> DROP_ACTIVE_ZONES = ConcurrentHashMap.newKeySet();

    static final class ZonePlayerList extends CopyOnWriteArrayList<PlayerAccount> {
        private final ZoneInstance ownerZone;
        ZonePlayerList(ZoneInstance ownerZone) { this.ownerZone = ownerZone; }
        private void onAdded(PlayerAccount p) { if (p != null) p.currentZone = ownerZone; ACTIVE_ZONES.add(ownerZone); }
        private void onRemoved(Object o) {
            if (o instanceof PlayerAccount && ((PlayerAccount) o).currentZone == ownerZone) ((PlayerAccount) o).currentZone = null;
            if (isEmpty()) ACTIVE_ZONES.remove(ownerZone);
        }
        @Override public synchronized boolean add(PlayerAccount p) { boolean ok = super.add(p); if (ok) onAdded(p); return ok; }
        @Override public synchronized void add(int i, PlayerAccount p) { super.add(i, p); onAdded(p); }
        @Override public synchronized boolean addIfAbsent(PlayerAccount p) { boolean ok = super.addIfAbsent(p); if (ok) onAdded(p); return ok; }
        @Override public synchronized boolean addAll(Collection<? extends PlayerAccount> c) {
            boolean ok = super.addAll(c);
            if (ok && c != null) { for (PlayerAccount p : c) if (p != null) p.currentZone = ownerZone; if (!isEmpty()) ACTIVE_ZONES.add(ownerZone); }
            return ok;
        }
        @Override public synchronized boolean addAll(int i, Collection<? extends PlayerAccount> c) {
            boolean ok = super.addAll(i, c);
            if (ok && c != null) { for (PlayerAccount p : c) if (p != null) p.currentZone = ownerZone; if (!isEmpty()) ACTIVE_ZONES.add(ownerZone); }
            return ok;
        }
        @Override public synchronized boolean remove(Object o) { boolean ok = super.remove(o); if (ok) onRemoved(o); return ok; }
        @Override public synchronized PlayerAccount remove(int i) { PlayerAccount old = super.remove(i); onRemoved(old); return old; }
        @Override public synchronized boolean removeAll(Collection<?> c) {
            boolean ok = super.removeAll(c);
            if (ok && c != null) { for (Object o : c) onRemoved(o); if (isEmpty()) ACTIVE_ZONES.remove(ownerZone); }
            return ok;
        }
        @Override public synchronized boolean retainAll(Collection<?> c) {
            List<PlayerAccount> prev = new ArrayList<>(this); boolean ok = super.retainAll(c);
            if (ok) { for (PlayerAccount p : prev) if (p != null && p.currentZone == ownerZone && !contains(p)) p.currentZone = null; if (isEmpty()) ACTIVE_ZONES.remove(ownerZone); }
            return ok;
        }
        @Override public synchronized boolean removeIf(java.util.function.Predicate<? super PlayerAccount> f) {
            List<PlayerAccount> prev = new ArrayList<>(this); boolean ok = super.removeIf(f);
            if (ok) { for (PlayerAccount p : prev) if (p != null && p.currentZone == ownerZone && !contains(p)) p.currentZone = null; if (isEmpty()) ACTIVE_ZONES.remove(ownerZone); }
            return ok;
        }
        @Override public synchronized void clear() {
            for (PlayerAccount p : this) if (p != null && p.currentZone == ownerZone) p.currentZone = null;
            super.clear(); ACTIVE_ZONES.remove(ownerZone);
        }
    }

    static final class ZoneDropMap extends ConcurrentHashMap<Integer, GroundDrop> {
        private final ZoneInstance ownerZone;
        ZoneDropMap(ZoneInstance ownerZone) { this.ownerZone = ownerZone; }
        private void syncRemove() { ownerZone.syncDropActive(); }
        @Override public GroundDrop put(Integer k, GroundDrop v) { GroundDrop p = super.put(k, v); if (!DROP_ACTIVE_ZONES.contains(ownerZone)) DROP_ACTIVE_ZONES.add(ownerZone); return p; }
        @Override public GroundDrop putIfAbsent(Integer k, GroundDrop v) { GroundDrop p = super.putIfAbsent(k, v); if (p == null && !DROP_ACTIVE_ZONES.contains(ownerZone)) DROP_ACTIVE_ZONES.add(ownerZone); return p; }
        @Override public void putAll(Map<? extends Integer, ? extends GroundDrop> m) { super.putAll(m); if (!isEmpty() && !DROP_ACTIVE_ZONES.contains(ownerZone)) DROP_ACTIVE_ZONES.add(ownerZone); }
        @Override public GroundDrop remove(Object k) { GroundDrop p = super.remove(k); syncRemove(); return p; }
        @Override public boolean remove(Object k, Object v) { boolean ok = super.remove(k, v); if (ok) syncRemove(); return ok; }
        @Override public void clear() { super.clear(); DROP_ACTIVE_ZONES.remove(ownerZone); if (!isEmpty()) DROP_ACTIVE_ZONES.add(ownerZone); }
    }

    public static class ZoneInstance {
        public final int mapId;
        public final int zoneId;
        public final CopyOnWriteArrayList<PlayerAccount> players = new ZonePlayerList(this);
        public final List<LiveMob> mobs = new CopyOnWriteArrayList<>();
        public final Map<Integer, GroundDrop> drops = new ZoneDropMap(this);

        void syncDropActive() {
            if (drops.isEmpty()) { DROP_ACTIVE_ZONES.remove(this); if (!drops.isEmpty()) DROP_ACTIVE_ZONES.add(this); }
            else if (!DROP_ACTIVE_ZONES.contains(this)) DROP_ACTIVE_ZONES.add(this);
        }

        public ZoneInstance(int mapId, int zoneId) {
            this.mapId = mapId;
            this.zoneId = zoneId;
            rebuildMobs();
        }

        public void rebuildMobs() {
            mobs.clear();
            List<WorldConfig.MobSpawnSpec> specs = WorldConfig.MAP_MOBS.getOrDefault(mapId, Collections.emptyList());
            int idx = 1;
            for (WorldConfig.MobSpawnSpec sp : specs) {
                LiveMob m = new LiveMob();
                m.mobId = idx++;
                m.templateId = sp.mobTemplateId;
                m.x = m.spawnX = m.lastSyncX = sp.x;
                m.y = m.spawnY = m.lastSyncY = sp.y;
                m.level = sp.level;
                m.baseMaxHp = sp.maxHp;
                m.customAttack = 0L;
                applyMobVariantStats(m, MobAiNroService.rollInitialVariant(this, sp));
                mobs.add(m);
            }
        }

        public LiveMob findMob(int mobId) {
            for (LiveMob m : mobs) if (m.mobId == mobId) return m;
            return null;
        }

        public void broadcast(int cmd, PacketWriter.PayloadBuilder writer) {
            Object pkt = PacketWriter.build(cmd, writer);
            for (PlayerAccount p : players) {
                if (p.conn != null && p.conn.isConnected()) {
                    p.conn.sendTCP(pkt);
                }
            }
        }

        public void broadcastExcept(int excludePlayerId, int cmd, PacketWriter.PayloadBuilder writer) {
            Object pkt = PacketWriter.build(cmd, writer);
            for (PlayerAccount p : players) {
                if (p.playerId != excludePlayerId && p.conn != null && p.conn.isConnected()) {
                    p.conn.sendTCP(pkt);
                }
            }
        }
    }

    static void applyMobVariantStats(LiveMob m, byte variantId) {
        m.variantId = variantId;
        if (m.isWorldBoss) {
            m.maxHp = m.baseMaxHp;
        } else if (variantId == 2) {
            m.maxHp = m.baseMaxHp * 5L; // Thủ Lĩnh: 5x MaxHP
        } else if (variantId == 1) {
            m.maxHp = m.baseMaxHp * 3L; // Tinh Anh: 3x MaxHP
        } else {
            m.maxHp = m.baseMaxHp;      // Normal: 1x MaxHP
        }
        m.hp = m.maxHp;
        m.aggroPlayerId = -1;
        m.aggroUntilMs = 0L;
        m.sleepUntilMs = 0L;
        m.socolaUntilMs = 0L;
        m.socolaBonusPct = 0;
        m.mafubaUntilMs = 0L;
        m.mafubaCasterId = -1;
        m.mafubaTrueDmgPerSec = 0L;
        if (m.spawnX > 0f || m.spawnY > 0f) { m.x = m.spawnX; m.y = m.spawnY; }
        m.lastSyncX = m.x; m.lastSyncY = m.y; m.chaseMode = 0; m.chaseTargetId = 0;
    }

    public static final Map<Long, ZoneInstance> ZONES = new ConcurrentHashMap<>();
    static long tickCounter = 0L;

    public static synchronized void init() {
        ZONES.clear(); ACTIVE_ZONES.clear(); DROP_ACTIVE_ZONES.clear();
        if (FeatureFlags.ENABLE_DOANH_TRAI) {
            DoanhTraiDungeon.resetAll();
        }
        for (Integer mapId : DataMain.MAPS.keySet()) {
            int maxZ = getMaxZones(mapId);
            for (int z = 0; z < maxZ; z++) {
                ZONES.put(zoneKey(mapId, z), new ZoneInstance(mapId, z));
            }
        }
        if (FeatureFlags.ENABLE_WORLD_BOSSES) {
            spawnAllWorldBosses();
        }
        if (!schedulerStarted) {
            schedulerStarted = true;
            // Dedicated 100ms (10 Hz) NRO BossManager & PetManager loops + 250ms World Mob loop
            SCHEDULER.scheduleAtFixedRate(() -> {
                if (FeatureFlags.ENABLE_WORLD_BOSSES || FeatureFlags.ENABLE_DOANH_TRAI || FeatureFlags.ENABLE_PRIVATE_DUEL_BOSS || FeatureFlags.ENABLE_MARTIAL_ARTS_ARENA) {
                    BossAiManager.tickAllBosses(System.currentTimeMillis());
                }
            }, 100, 100, TimeUnit.MILLISECONDS);
            SCHEDULER.scheduleAtFixedRate(() -> {
                long now = System.currentTimeMillis();
                if (FeatureFlags.ENABLE_PETS) PetManager.tickAllPets(now);
                if (FeatureFlags.ENABLE_PLAYER_TRADE) PlayerTradeManager.tick(now);
                if (FeatureFlags.ENABLE_PVP_DUEL) PlayerPvpDuelManager.tick(now);
                if (FeatureFlags.ENABLE_CLAN_SYSTEM) ClanDataStore.flushDirtyClansIfDue(now);
                if (FeatureFlags.ENABLE_MAILBOX) MailboxDataStore.flushIfDirty(now);
                if (FeatureFlags.ENABLE_WELFARE) WelfareManager.tick(now);
                if (FeatureFlags.ENABLE_SHENRON) DragonShenronManager.tick(now);
                if (FeatureFlags.ENABLE_BLACK_STAR_EVENT) BlackStarEventManager.tick(now);
                if (FeatureFlags.ENABLE_CONSIGNMENT) ConsignmentManager.tick(now);
                if (FeatureFlags.ENABLE_TITLES_WINGS) RankingTitleRewardManager.tick(now);
            }, 100, 100, TimeUnit.MILLISECONDS);
            SCHEDULER.scheduleAtFixedRate(MobZoneAiLoop::tickWorld, 250, 250, TimeUnit.MILLISECONDS);
        }
    }

    private static final String[] CELL_GAMES_COMMENTARY = new String[]{
        "Thưa quý vị! Trận chiến tại Võ Đài Xên đang vô cùng nghẹt thở!",
        "Không thể tin nổi! Áp lực năng lượng đang làm rung chuyển cả sân đấu!",
        "Tốc độ ra đòn quá kinh khủng! Máy quay không kịp bắt hình luôn!",
        "Cẩn thận! Một đòn Kamehameha có thể thổi bay cả đấu trường!",
        "Ai sẽ là người đứng vững cuối cùng trên Võ Đài Xên đây?!",
        "Cố lên các chiến binh Trái Đất! Số phận nhân loại đang đặt trên vai các bạn!"
    };
    private static int cellGamesCommentIdx = 0;

    private static void tickCellGamesCommentator() {
        try {
            String line = null;
            for (ZoneInstance z : ACTIVE_ZONES) {
                if (z == null || z.mapId != 83 || z.players.isEmpty()) continue;
                if (line == null) {
                    line = CELL_GAMES_COMMENTARY[Math.floorMod(cellGamesCommentIdx++, CELL_GAMES_COMMENTARY.length)];
                }
                final String chatText = line;
                z.broadcast(78, out -> {
                    out.writeByte(0);    // cmd=78 sub=0: NPC white speech bubble (ya.class)!
                    out.writeInt(26);    // NPC #26 Trọng tài
                    out.writeUTF(chatText);
                });
            }
        } catch (Throwable ignored) {}
    }

    private static void spawnAllWorldBosses() {
        if (FeatureFlags.ENABLE_WORLD_BOSSES) {
            BossAiManager.initBosses();
        }
    }

    public static synchronized void reloadWorldSpawns() {
        for (ZoneInstance z : ZONES.values()) {
            z.rebuildMobs();
        }
        spawnAllWorldBosses();
        for (ZoneInstance z : ACTIVE_ZONES) {
            for (PlayerAccount p : new ArrayList<>(z.players)) {
                if (p.conn != null && p.conn.isConnected()) {
                    joinZoneAndSendMap(p, p.mapId, p.zoneId, p.x, p.y, false);
                }
            }
        }
    }

    static String formatBossListStatus(LiveMob b, long now) {
        if (b.hp > 0) return "Khu " + b.bossZoneId;
        if (b.respawnAtMs <= 0L) return "Đã hạ (chờ đội)";
        return "Hồi sinh " + Math.max(1L, (b.respawnAtMs - now + 59_999L) / 60_000L) + "p";
    }

    public static void sendBossList(Connection conn) {
        long now = System.currentTimeMillis();
        PacketWriter.send(conn, 110, out -> {
            out.writeShort(ACTIVE_WORLD_BOSSES.size());
            for (LiveMob b : ACTIVE_WORLD_BOSSES) {
                DataMain.MapDef md = DataMain.MAPS.get(b.bossMapId);
                String mapName = md != null ? md.name : ("Map " + b.bossMapId);
                boolean alive = b.hp > 0;
                out.writeUTF(b.bossDisplayName != null ? b.bossDisplayName : "Boss");
                out.writeUTF(mapName);
                out.writeUTF(formatBossListStatus(b, now));
                out.writeBoolean(alive);
            }
        });
    }

    public static void schedule(Runnable task, long delayMs) {
        SCHEDULER.schedule(() -> {
            try { task.run(); } catch (Exception e) { e.printStackTrace(); }
        }, delayMs, TimeUnit.MILLISECONDS);
    }

    private static long zoneKey(int mapId, int zoneId) {
        return (((long) mapId) << 32) | (zoneId & 0xFFFFFFFFL);
    }

    public static int getMaxZones(int mapId) {
        if (WorldRegions.isNoZonePrivateMap(mapId)) return 0;
        return WorldRegions.isBlackStarMap(mapId) ? BlackStarMapNpcHelper.BLACK_STAR_ZONES : ZONES_PER_MAP;
    }

    public static ZoneInstance getZone(int mapId, int zoneId) {
        if (WorldRegions.isNoZonePrivateMap(mapId)) {
            int safeInst = Math.max(0, zoneId);
            return ZONES.computeIfAbsent(zoneKey(mapId, safeInst), k -> new ZoneInstance(mapId, safeInst));
        }
        int maxZ = getMaxZones(mapId);
        int safeZone = Math.max(0, Math.min(maxZ - 1, zoneId));
        return ZONES.computeIfAbsent(zoneKey(mapId, safeZone), k -> new ZoneInstance(mapId, safeZone));
    }

    /** Tra cứu ZoneInstance đang tồn tại trong RAM mà không tạo mới (tránh sinh phòng rỗng khi dọn phó bản). */
    public static ZoneInstance getZoneIfPresent(int mapId, int zoneId) {
        return ZONES.get(zoneKey(mapId, Math.max(0, zoneId)));
    }

    /** Dọn sạch phòng riêng (Doanh Trại Độc Nhãn / Doanh Trại Bang Hội) khỏi RAM khi đóng hoặc trống. */
    public static void removePrivateZone(int mapId, int instanceId) {
        if (!WorldRegions.isNoZonePrivateMap(mapId)) return;
        ZoneInstance rem = ZONES.remove(zoneKey(mapId, Math.max(0, instanceId)));
        if (rem != null) { ACTIVE_ZONES.remove(rem); DROP_ACTIVE_ZONES.remove(rem); }
    }

    public static void cancelEnergyRecovery(PlayerAccount p) {
        if (p == null || p.energyRecovUntilMs <= 0L) return;
        p.energyRecovUntilMs = 0L;
        p.energyRecovStartedAtMs = 0L;
        p.energyRecovTicks = 0;
        ZoneInstance z = getZone(p.mapId, p.zoneId);
        z.broadcast(18, out -> {
            out.writeInt(p.playerId);
            out.writeByte(21);
            out.writeByte(1);
        });
    }

    public static void releaseCasterTroi(PlayerAccount p) {
        if (p == null || p.holdingTroiUntilMs <= 0L) return;
        final byte tType = p.holdingTroiTargetType;
        final int tId = p.holdingTroiTargetId;
        p.holdingTroiUntilMs = 0L;
        p.holdingTroiTargetType = -1;
        p.holdingTroiTargetId = -1;
        ZoneInstance z = getZone(p.mapId, p.zoneId);
        if (z != null) {
            if (tType == 0 && tId > 0) {
                LiveMob m = z.findMob(tId);
                if (m != null) m.bindUntilMs = 0L;
                z.broadcast(80, out -> {
                    out.writeByte(6);
                    out.writeByte(1);
                    out.writeInt(tId);
                    out.writeInt(0);
                });
            } else if (tType == 1 && tId != 0) {
                if (tId < 0) PetCombatDamageHandler.onTroiReleasedOnPet(z, tId);
                else {
                    BossAiManager.BossRuntime br = BossAiManager.getBossByPlayerId(tId);
                    if (br != null && br.actor != null) br.actor.bindUntilMs = 0L;
                    for (PlayerAccount pl : z.players) {
                        if (pl.playerId == tId) { pl.bindUntilMs = 0L; if (pl != p) PacketWriter.sendHudBuffTimers(pl); }
                    }
                }
                z.broadcast(80, out -> { out.writeByte(6); out.writeByte(0); out.writeInt(tId); out.writeInt(0); });
            }
            z.broadcast(18, out -> {
                out.writeInt(p.playerId);
                out.writeByte(47);
                out.writeByte(2); // Break hold rope + clear web on target!
                out.writeByte(tType);
                out.writeInt(tId);
            });
        }
        PacketWriter.sendHudBuffTimers(p);
    }

    public static void releaseTroiOnTarget(ZoneInstance z, byte targetType, int targetId) {
        if (z == null || targetId == 0) return;
        for (PlayerAccount p : z.players) {
            if (p.holdingTroiUntilMs > 0L && p.holdingTroiTargetType == targetType && p.holdingTroiTargetId == targetId) {
                releaseCasterTroi(p);
            }
        }
    }

    public static void broadcastAppearance(ZoneInstance z, PlayerAccount p) {
        int cdId = p.getCharDataId();
        z.broadcast(65, out -> {
            out.writeInt(p.playerId);
            out.writeInt(cdId);
        });
    }

    public static void clearMonkeyAndMobMeOnDeath(ZoneInstance z, PlayerAccount p) {
        if (p == null) return;
        if (FeatureFlags.ENABLE_PLAYER_TRADE) PlayerTradeManager.onPlayerDied(p);
        if (FeatureFlags.ENABLE_PVP_DUEL) PlayerPvpDuelManager.onPlayerDied(p);
        if (FeatureFlags.ENABLE_MARTIAL_ARTS_ARENA) MartialArtsArenaManager.onPlayerDied(p);
        if (FeatureFlags.ENABLE_SHENRON) DragonShenronManager.onPlayerLeaveMapOrDisconnect(p);
        if (FeatureFlags.ENABLE_BLACK_STAR_EVENT) BlackStarEventManager.onPlayerDeath(z, p);
        p.skillLockUntilMs = 0L; p.chargingBigSkillUntilMs = 0L;
        p.dcttNextHitCrit = false;
        if (p.energyRecovUntilMs > 0L) {
            cancelEnergyRecovery(p);
        }
        if (p.holdingTroiUntilMs > 0L) {
            releaseCasterTroi(p);
        }
        boolean hadShield = (p.shieldUntilMs > 0L);
        boolean hadKaioken = (p.kaiokenUntilMs > 0L);
        boolean hadSsj = (p.ssjLevel > 0);
        boolean hadHuge = p.isHuge;
        p.shieldUntilMs = 0L;
        p.kaiokenUntilMs = 0L;
        p.huytSaoUntilMs = 0L;
        p.huytSaoHpBonusPct = 0;
        p.ssjLevel = 0;
        p.isHuge = false;
        p.hugeUntilMs = 0L;
        // Lưỡng Long Nhất Thể (fusionType == 1) & Bông tai Potara (fusionType >= 2) BOTH stay active across death!
        if (p.clientStunLocked) {
            p.clientStunLocked = false;
            if (z != null) {
                z.broadcast(79, out -> {
                    out.writeByte(12);
                    out.writeInt(p.playerId);
                    out.writeBoolean(false);
                });
            }
        }
        p.blindUntilMs = 0L;
        p.sleepUntilMs = 0L;
        p.bindUntilMs = 0L;
        if (z != null) releaseTroiOnTarget(z, (byte) 1, p.playerId);
        p.socolaUntilMs = 0L;
        p.socolaBonusPct = 0;
        if (p.pet != null) {
            p.pet.revengeTargetActorId = 0;
            p.pet.revengeUntilMs = 0L;
        }
        if (z != null) {
            if (hadShield) {
                z.broadcast(18, out -> {
                    out.writeInt(p.playerId);
                    out.writeByte(16);
                    out.writeByte(1);
                });
            }
            if (hadKaioken) {
                z.broadcast(18, out -> {
                    out.writeInt(p.playerId);
                    out.writeByte(6);
                    out.writeByte(1);
                });
            }
            if (hadSsj) {
                int transSkillId = p.classId == 1 ? 28 : p.classId == 2 ? 29 : p.classId == 3 ? 32 : p.classId == 4 ? 30 : 31;
                byte vfxId = (byte) (transSkillId == 32 ? 28 : transSkillId);
                z.broadcast(79, out -> {
                    out.writeByte(2);
                    out.writeInt(p.playerId);
                    out.writeByte((byte) 0);
                });
                z.broadcast(18, out -> {
                    out.writeInt(p.playerId);
                    out.writeByte(vfxId);
                    out.writeByte(0);
                });
            }
            if (hadHuge) {
                z.broadcast(18, out -> {
                    out.writeInt(p.playerId);
                    out.writeByte(24);
                    out.writeByte(2);
                });
                z.broadcast(79, out -> {
                    out.writeByte(1);
                    out.writeInt(p.playerId);
                    out.writeByte(0);
                });
            }
        }
        final boolean hadMonkey = p.isMonkey || p.monkeyUntilMs > 0L;
        if (p.isMonkey) {
            p.isMonkey = false;
            p.monkeyUntilMs = 0L;
            if (z != null) {
                z.broadcast(18, out -> {
                    out.writeInt(p.playerId);
                    out.writeByte(7);
                    out.writeByte(2);
                });
            }
        }
        if (p.mobMeUntilMs > 0L || p.mobMeLevel > 0) {
            p.mobMeUntilMs = 0L;
            p.mobMeLevel = 0;
            if (z != null) {
                z.broadcast(18, out -> {
                    out.writeInt(p.playerId);
                    out.writeByte(43);
                    out.writeByte(2);
                });
            }
        }
        if (z != null && (hadSsj || hadMonkey || hadHuge)) {
            broadcastAppearance(z, p);
        }
        p.recalcStats(false);
        if (p.conn != null) {
            PacketWriter.sendFullMyPlayerRefresh(p.conn, p);
            PacketWriter.sendHudBuffTimers(p);
        }
    }

    public static void ensureHumanFormOnRevive(ZoneInstance z, PlayerAccount p) {
        if (p == null) return;
        p.skillLockUntilMs = 0L; p.chargingBigSkillUntilMs = 0L;
        if (p.isMonkey) {
            p.isMonkey = false;
            p.monkeyUntilMs = 0L;
            p.recalcStats(false);
        }
        if (z != null) {
            z.broadcast(18, out -> {
                out.writeInt(p.playerId);
                out.writeByte(7);
                out.writeByte(2);
            });
            broadcastAppearance(z, p);
        }
    }


    /** Applies direct Pet combat damage to a field Mob and triggers normal drop/respawn on kill. */
    public static long applyDirectPetDamageToMob(ZoneInstance z, PlayerAccount master, LiveMob m, long rawDmg, long now) {
        return applyDirectPetDamageToMob(z, master, m, rawDmg, now, 0);
    }

    public static long applyDirectPetDamageToMob(ZoneInstance z, PlayerAccount master, LiveMob m, long rawDmg, long now, int impactDelayMs) {
        if (z == null || master == null || m == null || m.hp <= 0L) return 0L;
        long dmg = (m.templateId == 20) ? 1L : Math.max(1L, rawDmg);
        if (m.templateId == 95) {
            m.hp = m.maxHp;
            return dmg;
        }
        // Negative aggroPlayerId identifies Master's Disciple so field mobs counter-attack the Disciple directly!
        m.aggroPlayerId = -Math.abs(master.playerId);
        m.aggroUntilMs = now + 20_000L;
        long actualDealtToMob = Math.min(m.hp, dmg);
        m.hp = Math.max(0L, m.hp - dmg);
        if (master.pet != null && master.pet.exists && master.pet.hp > 0L && actualDealtToMob > 0L) {
            if (master.pet.leechHpPct > 0) {
                long leechHp = Math.max(1L, Math.round(actualDealtToMob * (master.pet.leechHpPct / 100.0)));
                master.pet.hp = Math.min(master.pet.maxHp, master.pet.hp + Math.min(leechHp, master.pet.maxHp / 5L));
            }
            if (master.pet.leechKiPct > 0) {
                long leechKi = Math.max(1L, Math.round(actualDealtToMob * (master.pet.leechKiPct / 100.0)));
                master.pet.mp = Math.min(master.pet.maxMp, master.pet.mp + Math.min(leechKi, master.pet.maxMp / 5L));
            }
        }
        if (m.hp <= 0L) {
            m.aggroPlayerId = -1;
            m.aggroUntilMs = 0L;
            m.bindUntilMs = 0L;
            releaseTroiOnTarget(z, (byte) 0, m.mobId);
            long extraWait = Math.max(0, impactDelayMs);
            m.respawnAtMs = now + extraWait + (m.templateId == 20 ? 3000L : 5000L);
            if (impactDelayMs > 0) {
                schedule(() -> MobDropPickupManager.onMobKilled(z, master, m), impactDelayMs);
            } else {
                MobDropPickupManager.onMobKilled(z, master, m);
            }
        }
        return dmg;
    }

    // =========================================================================
    // CỔNG NỐI GỌN 1 DÒNG SANG CÁC FILE CHỨC NĂNG ĐƠN NHIỆM (TƯƠNG THÍCH NGƯỢC)
    // =========================================================================
    public static final int MAP_CHANGE_ZONE_CAPACITY = MapTransferManager.MAP_CHANGE_ZONE_CAPACITY;

    public static void enterGame(PlayerAccount p, boolean isCapsuleLanding) { MapTransferManager.enterGame(p, isCapsuleLanding); }
    public static byte pickZoneForMapChange(int mapId) { return MapTransferManager.pickZoneForMapChange(mapId); }
    public static boolean isPlayerInsideWaypoint(PlayerAccount p, WorldConfig.WaypointSpec w, float px, float py, boolean clickRequest) { return MapTransferManager.isPlayerInsideWaypoint(p, w, px, py, clickRequest); }
    public static boolean tryUseWaypoint(PlayerAccount p, WorldConfig.WaypointSpec w, boolean clickRequest) { return MapTransferManager.tryUseWaypoint(p, w, clickRequest); }
    public static void joinZoneAndSendMap(PlayerAccount p, int targetMapId, int targetZoneId, float spawnX, float spawnY, boolean capsuleLanding) { MapTransferManager.joinZoneAndSendMap(p, targetMapId, targetZoneId, spawnX, spawnY, capsuleLanding); }
    public static void sendMagicTreeInfo(Connection conn, PlayerAccount p, int npcTemplateId) { MapTransferManager.sendMagicTreeInfo(conn, p, npcTemplateId); }
    public static void removeFromCurrentZone(PlayerAccount p, byte exitType) { MapTransferManager.removeFromCurrentZone(p, exitType); }
    public static void handleAvoidBossEscape(PlayerAccount p) { MapTransferManager.handleAvoidBossEscape(p); }
    public static void handleLearnOrUpgradeSkill(PlayerAccount p, int skillId) { SkillLearnManager.handleLearnOrUpgradeSkill(p, skillId); }
    public static void handleUpgradePotential(PlayerAccount p, int rawCode) { StatPointManager.handleUpgradePotential(p, rawCode); }
    public static void handleUseSkill(PlayerAccount p, int skillType, int skillId, int targetType, int targetId) { SkillCastDispatcher.handleUseSkill(p, skillType, skillId, targetType, targetId); }
    public static boolean canPlayerAttackPlayer(PlayerAccount attacker, PlayerAccount victim, long now) { return CombatDamageEngine.canPlayerAttackPlayer(attacker, victim, now); }
    public static PlayerAccount findPlayerInZone(ZoneInstance z, int playerId) { return CombatDamageEngine.findPlayerInZone(z, playerId); }
    public static long applyActorHitToPlayer(ZoneInstance z, int attackerActorId, String attackerName, PlayerAccount victim, long rawDmg, boolean isCrit, int syncDelayMs, long now, boolean notifyVictimPetRevenge) { return CombatDamageEngine.applyActorHitToPlayer(z, attackerActorId, attackerName, victim, rawDmg, isCrit, syncDelayMs, now, notifyVictimPetRevenge); }
    public static long computeNroHitTiemNangPublic(PlayerAccount p, LiveMob m, long dealt) { return PlayerExpLevelManager.computeNroHitTiemNangPublic(p, m, dealt); }
    public static void applyPlayerLeechOnHit(PlayerAccount p, long dealt) { CombatDamageEngine.applyPlayerLeechOnHit(p, dealt); }
    public static void addPlayerExp(PlayerAccount p, long gain) { PlayerExpLevelManager.addPlayerExp(p, gain); }
    static void onMobKilled(ZoneInstance z, PlayerAccount killer, LiveMob m) { MobDropPickupManager.onMobKilled(z, killer, m, null); }
    static void onMobKilled(ZoneInstance z, PlayerAccount killer, LiveMob m, Set<Integer> bossDamagers) { MobDropPickupManager.onMobKilled(z, killer, m, bossDamagers); }
    static void spawnDrop(ZoneInstance z, List<GroundDrop> list, int tplId, int qty, long goldAmt, float x, float y, int ownerId, long now) { MobDropPickupManager.spawnDrop(z, list, tplId, qty, goldAmt, x, y, ownerId, now); }
    public static void handlePickItem(PlayerAccount p, int itemMapId) { MobDropPickupManager.handlePickItem(p, itemMapId); }
    public static void handleInventoryAction(PlayerAccount p, byte sub, int idx1, int idx2) { BagEquipManager.handleInventoryAction(p, sub, idx1, idx2); }
    public static void handleNpcTalk(PlayerAccount p, int npcTemplateId) { NpcDialogueManager.handleNpcTalk(p, npcTemplateId); }
    public static void handleNpcMenuSelect(PlayerAccount p, int optionIndex) { NpcDialogueManager.handleNpcMenuSelect(p, optionIndex); }
    public static void openSpaceshipMenu(PlayerAccount p) { SpaceportCapsuleManager.openSpaceshipMenu(p); }
    public static void openStarterSpaceportMenu(PlayerAccount p) { SpaceportCapsuleManager.openStarterSpaceportMenu(p); }
    public static void openCapsuleMenu(PlayerAccount p) { SpaceportCapsuleManager.openCapsuleMenu(p); }
    public static void handleSpaceshipTravel(PlayerAccount p, int destIndex) { SpaceportCapsuleManager.handleSpaceshipTravel(p, destIndex); }
    public static void openClassShop(PlayerAccount p) { ShopManager.openClassShop(p); }
    public static void openBabaForgeShop(PlayerAccount p) { ShopManager.openBabaForgeShop(p); }
    public static void openSatanShop(PlayerAccount p) { ShopManager.openSatanShop(p); }
    public static void handleShopBuy(PlayerAccount p, int tabIndex, int itemTemplateId, int quantity) { ShopManager.handleShopBuy(p, tabIndex, itemTemplateId, quantity); }
    public static boolean handleChatCommand(PlayerAccount p, String msg) { return AdminChatCommandManager.handleChatCommand(p, msg); }
}
