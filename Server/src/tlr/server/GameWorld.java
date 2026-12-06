package tlr.server;

import com.esotericsoftware.kryonet.Connection;

import java.io.IOException;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

public final class GameWorld {
    public static final int ZONES_PER_MAP = 15; // Authentic setup102 15 zones (Khu 0..14)
    static final AtomicInteger NEXT_DROP_ID = new AtomicInteger(1);
    private static final ScheduledExecutorService SCHEDULER = Executors.newScheduledThreadPool(2);
    private static volatile boolean schedulerStarted = false;

    public static class LiveMob {
        public int mobId;
        public int templateId;
        public byte variantId;
        public float x, y;
        public int level;
        public long baseMaxHp;
        public long hp, maxHp;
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
        public byte bossZoneId = 0;
        public int bossMapId = 0;
        public int bossRespawnMinutes = 15;
        public int[] bossSpecialDrops = null;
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
    }

    public static class ZoneInstance {
        public final int mapId;
        public final byte zoneId;
        public final List<PlayerAccount> players = new CopyOnWriteArrayList<>();
        public final List<LiveMob> mobs = new CopyOnWriteArrayList<>();
        public final Map<Integer, GroundDrop> drops = new ConcurrentHashMap<>();

        public ZoneInstance(int mapId, byte zoneId) {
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
                m.x = sp.x;
                m.y = sp.y;
                m.level = sp.level;
                m.baseMaxHp = sp.maxHp;

                DataMain.MobTemplateDef tpl = DataMain.MOBS.get(sp.mobTemplateId);
                byte vId = sp.variantId;
                // Roll 5% Tinh Anh / 2% Thủ Lĩnh on Lv.6+ field mobs if not explicitly forced by Studio
                if (vId == 0 && sp.level >= 6 && tpl != null && tpl.hasVariant(1)) {
                    int roll = ThreadLocalRandom.current().nextInt(100);
                    if (roll < 2 && tpl.hasVariant(2)) vId = 2;
                    else if (roll < 7) vId = 1;
                }
                applyMobVariantStats(m, vId);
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

    private static void applyMobVariantStats(LiveMob m, byte variantId) {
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
    }

    public static final Map<Long, ZoneInstance> ZONES = new ConcurrentHashMap<>();
    private static long tickCounter = 0L;

    public static synchronized void init() {
        ZONES.clear();
        if (FeatureFlags.ENABLE_DOANH_TRAI) {
            DoanhTraiDungeon.resetAll();
        }
        for (Integer mapId : DataMain.MAPS.keySet()) {
            for (byte z = 0; z < ZONES_PER_MAP; z++) {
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
                if (FeatureFlags.ENABLE_WORLD_BOSSES) BossAiManager.tickAllBosses(System.currentTimeMillis());
            }, 100, 100, TimeUnit.MILLISECONDS);
            SCHEDULER.scheduleAtFixedRate(() -> {
                if (FeatureFlags.ENABLE_PETS) PetManager.tickAllPets(System.currentTimeMillis());
            }, 100, 100, TimeUnit.MILLISECONDS);
            SCHEDULER.scheduleAtFixedRate(GameWorld::tickWorld, 250, 250, TimeUnit.MILLISECONDS);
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
            for (ZoneInstance z : ZONES.values()) {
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
        for (ZoneInstance z : ZONES.values()) {
            for (PlayerAccount p : new ArrayList<>(z.players)) {
                if (p.conn != null && p.conn.isConnected()) {
                    joinZoneAndSendMap(p, p.mapId, p.zoneId, p.x, p.y, false);
                }
            }
        }
    }

    public static void sendBossList(Connection conn) {
        long now = System.currentTimeMillis();
        PacketWriter.send(conn, 110, out -> {
            out.writeShort(ACTIVE_WORLD_BOSSES.size());
            for (LiveMob b : ACTIVE_WORLD_BOSSES) {
                DataMain.MapDef md = DataMain.MAPS.get(b.bossMapId);
                String mapName = md != null ? md.name : ("Map " + b.bossMapId);
                boolean alive = b.hp > 0;
                String status;
                if (alive) {
                    status = "Khu " + b.bossZoneId;
                } else {
                    long remMin = Math.max(1L, (b.respawnAtMs - now + 59_999L) / 60_000L);
                    status = "Hồi sinh " + remMin + "p";
                }
                out.writeUTF(b.bossDisplayName != null ? b.bossDisplayName : "Boss");
                out.writeUTF(mapName);
                out.writeUTF(status);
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
        return (((long) mapId) << 8) | (zoneId & 0xFF);
    }

    public static ZoneInstance getZone(int mapId, int zoneId) {
        int safeZone = Math.max(0, Math.min(ZONES_PER_MAP - 1, zoneId));
        return ZONES.computeIfAbsent(zoneKey(mapId, safeZone), k -> new ZoneInstance(mapId, (byte) safeZone));
    }

    private static void tickWorld() {
        long now = System.currentTimeMillis();
        tickCounter++;
        boolean fiveSecTick = (tickCounter % 20 == 0);
        if (FeatureFlags.ENABLE_DOANH_TRAI) {
            DoanhTraiDungeon.tick(now);
        }

        for (ZoneInstance z : ZONES.values()) {
            if (z.players.isEmpty()) continue;

            // 1. Respawn dead mobs (rolling 5% Tinh Anh / 2% Thủ Lĩnh) & Passive/Aggressive AI (cmd=92 sub=4)
            for (LiveMob m : z.mobs) {
                if (m.isWorldBoss) continue; // Handled by BossAiManager!
                if (!m.noRespawn && m.hp <= 0 && m.respawnAtMs > 0 && now >= m.respawnAtMs) {
                    m.respawnAtMs = 0L;
                    if (!m.isWorldBoss) {
                        DataMain.MobTemplateDef tpl = DataMain.MOBS.get(m.templateId);
                        byte nextVar = tpl != null ? tpl.defaultVariantId() : 0;
                        if (nextVar == 0 && m.level >= 5 && tpl != null && tpl.hasVariant(1)) {
                            int roll = ThreadLocalRandom.current().nextInt(100);
                            if (roll < 2 && tpl.hasVariant(2)) nextVar = 2;
                            else if (roll < 7) nextVar = 1;
                        }
                        applyMobVariantStats(m, nextVar);
                    } else {
                        m.hp = m.maxHp;
                    }
                    z.broadcast(92, out -> {
                        out.writeByte(2);
                        out.writeInt(m.mobId);
                        out.writeByte(m.variantId); // byte #1 = variantId!
                        out.writeByte(m.level);     // byte #2 = mobLevel!
                        out.writeLong(m.hp);
                        out.writeLong(m.maxHp);
                    });
                } else if (m.hp > 0) {
                    // Expire Sôcôla polymorph -> restore original monster sprite!
                    if (m.socolaUntilMs > 0 && now >= m.socolaUntilMs) {
                        m.socolaUntilMs = 0L;
                        m.socolaBonusPct = 0;
                        if (m.mafubaUntilMs <= now) {
                            z.broadcast(92, out -> {
                                out.writeByte(2);
                                out.writeInt(m.mobId);
                                out.writeByte(m.variantId);
                                out.writeByte(m.level);
                                out.writeLong(m.hp);
                                out.writeLong(m.maxHp);
                            });
                        }
                    }
                    // Ma phong ba (Bình Mafuba) true-damage per second & unseal on expiry!
                    if (m.mafubaUntilMs > 0) {
                        if (now >= m.mafubaUntilMs) {
                            m.mafubaUntilMs = 0L;
                            m.mafubaTrueDmgPerSec = 0L;
                            byte restoreVar = (m.socolaUntilMs > now) ? (byte) 9 : m.variantId;
                            z.broadcast(92, out -> {
                                out.writeByte(2);
                                out.writeInt(m.mobId);
                                out.writeByte(restoreVar);
                                out.writeByte(m.level);
                                out.writeLong(m.hp);
                                out.writeLong(m.maxHp);
                            });
                        } else if (tickCounter % 4 == 0 && m.mafubaTrueDmgPerSec > 0 && m.templateId != 95) {
                            PlayerAccount caster = null;
                            for (PlayerAccount pl : z.players) if (pl.playerId == m.mafubaCasterId) { caster = pl; break; }
                            long dot = m.templateId == 20 ? 1L : m.mafubaTrueDmgPerSec;
                            m.hp = Math.max(0L, m.hp - dot);
                            if (m.hp <= 0L) {
                                m.mafubaUntilMs = 0L;
                                m.socolaUntilMs = 0L;
                                m.respawnAtMs = now + (m.isWorldBoss ? m.bossRespawnMinutes * 60_000L : (m.templateId == 20 ? 3000L : 5000L));
                                z.broadcast(92, out -> { out.writeByte(1); out.writeInt(m.mobId); });
                                if (caster != null) {
                                    addPlayerExp(caster, Math.max(50L, m.level * 60L));
                                    InventoryDropManager.onMobKilled(z, caster, m);
                                }
                                continue;
                            } else {
                                z.broadcast(92, out -> {
                                    out.writeByte(2);
                                    out.writeInt(m.mobId);
                                    out.writeByte((byte) 10);
                                    out.writeByte(m.level);
                                    out.writeLong(m.hp);
                                    out.writeLong(m.maxHp);
                                });
                            }
                        }
                    }

                    boolean incapacitated = (now < m.blindUntilMs) || (now < m.bindUntilMs) || (now < m.sleepUntilMs) || (now < m.socolaUntilMs) || (now < m.mafubaUntilMs);
                    if (!incapacitated && m.templateId != 20 && m.templateId != 95 && now - m.lastAttackMs >= (m.isWorldBoss ? 1900L : 2500L)) {
                        boolean aggressive = m.isWorldBoss || (m.variantId >= 1 && m.variantId <= 8);
                        double atkRange = m.isWorldBoss ? 300.0 : (aggressive ? 240.0 : 210.0);
                        DataMain.MobTemplateDef mobTpl = DataMain.MOBS.get(m.templateId);
                        double patrolSpan = (mobTpl != null && !m.isWorldBoss) ? Math.min(110.0, mobTpl.wanderRange * 0.70) : 0.0;

                        PlayerAccount target = null;
                        PlayerAccount targetPetMaster = null;
                        if (!aggressive) {
                            // Normal mob (variantId=0) is 100% PASSIVE: counter-attacks whichever Player (>0) or Disciple (<0) provoked it!
                            if (m.aggroPlayerId > 0 && now < m.aggroUntilMs) {
                                for (PlayerAccount p : z.players) {
                                    if (p.playerId == m.aggroPlayerId && p.hp > 0) {
                                        double dx = Math.max(0.0, Math.abs(p.x - m.x) - patrolSpan);
                                        if (Math.hypot(dx, p.y - m.y) <= atkRange) {
                                            target = p;
                                            break;
                                        }
                                    }
                                }
                            } else if (m.aggroPlayerId < 0 && now < m.aggroUntilMs) {
                                int wantedMasterId = -m.aggroPlayerId;
                                for (PlayerAccount p : z.players) {
                                    if (p.playerId == wantedMasterId && PetManager.isPetVisibleInWorld(p) && p.pet.hp > 0L) {
                                        double dx = Math.max(0.0, Math.abs(p.pet.x - m.x) - patrolSpan);
                                        if (Math.hypot(dx, p.pet.y - m.y) <= atkRange) {
                                            targetPetMaster = p;
                                            break;
                                        }
                                    }
                                }
                            }
                        } else {
                            double bestD = atkRange;
                            for (PlayerAccount p : z.players) {
                                if (p.hp > 0) {
                                    double dx = Math.max(0.0, Math.abs(p.x - m.x) - patrolSpan);
                                    double d = Math.hypot(dx, p.y - m.y);
                                    if (d <= bestD) {
                                        bestD = d;
                                        target = p;
                                        targetPetMaster = null;
                                    }
                                }
                                if (PetManager.isPetVisibleInWorld(p) && p.pet.hp > 0L) {
                                    double dxPet = Math.max(0.0, Math.abs(p.pet.x - m.x) - patrolSpan);
                                    double dPet = Math.hypot(dxPet, p.pet.y - m.y);
                                    if (dPet <= bestD) {
                                        bestD = dPet;
                                        target = null;
                                        targetPetMaster = p;
                                    }
                                }
                            }
                        }

                        if (targetPetMaster != null) {
                            m.lastAttackMs = now;
                            long baseAtk = m.isWorldBoss ? (m.level * 65L)
                                : (m.variantId == 2 ? Math.round(m.level * 34.0)
                                : (m.variantId == 1 ? (m.level * 24L) : (m.level * 12L)));
                            PetManager.applyMobHitToPet(z, targetPetMaster, m, baseAtk, now);
                        } else if (target != null) {
                            final PlayerAccount victim = target;
                            m.lastAttackMs = now;
                            // #107 Linh hồn nhanh nhẹn (+2% Né đòn mỗi viên): né đòn quái hoàn toàn!
                            if (victim.dodgePct > 0 && ThreadLocalRandom.current().nextInt(100) < victim.dodgePct) {
                                z.broadcast(92, out -> {
                                    out.writeByte(4);
                                    out.writeInt(m.mobId);
                                    out.writeInt(victim.playerId);
                                    out.writeLong(0L);
                                });
                                continue;
                            }
                            long baseAtk = m.isWorldBoss ? (m.level * 65L)
                                : (m.variantId == 2 ? Math.round(m.level * 34.0)
                                : (m.variantId == 1 ? (m.level * 24L) : (m.level * 12L)));
                            long rawDmg = Math.max(5L, baseAtk - victim.defense);
                            if (m.level - victim.level > 5) {
                                rawDmg *= 2L; // GDD: Quái cao hơn > 5 cấp gây sát thương gấp đôi!
                            }
                            int itemDrPct = victim.getItemDamageReductionPct(now);
                            if (itemDrPct > 0) {
                                rawDmg = Math.max(1L, Math.round(rawDmg * (100 - itemDrPct) / 100.0));
                            }
                            boolean shieldHeld = false;
                            if (now < victim.shieldUntilMs) {
                                long breakThreshold = Math.round(victim.maxHp * 1.5);
                                if (rawDmg > breakThreshold) {
                                    victim.shieldUntilMs = 0L;
                                    final int vid = victim.playerId;
                                    z.broadcast(18, out -> {
                                        out.writeInt(vid);
                                        out.writeByte(16);
                                        out.writeByte(1);
                                    });
                                    PacketWriter.sendHudBuffTimers(victim);
                                    if (victim.conn != null) {
                                        PacketWriter.sendToast(victim.conn, "Khiên năng lượng đã vỡ vì sát thương vượt quá 1.5 lần HP tổng!");
                                    }
                                } else {
                                    rawDmg = 1L; // Khiên năng lượng: hiện -1 chứ không phải né!
                                    shieldHeld = true;
                                }
                            }
                            final long dealt = rawDmg;
                            boolean wasAlive = victim.hp > 0;
                            if (shieldHeld) {
                                victim.hp = Math.max(1L, victim.hp - 1L);
                            } else {
                                victim.hp = Math.max(0L, victim.hp - dealt);
                            }
                            // #108 Linh hồn phản kích (+5% Phản sát thương mỗi viên)
                            if (victim.reflectPct > 0 && dealt > 1L && m.hp > 1L && m.templateId != 20 && m.templateId != 95) {
                                long refl = Math.max(1L, (dealt * victim.reflectPct) / 100L);
                                m.hp = Math.max(1L, m.hp - refl);
                            }
                            z.broadcast(92, out -> {
                                out.writeByte(4);
                                out.writeInt(m.mobId);
                                out.writeInt(victim.playerId);
                                out.writeLong(dealt);
                            });
                            if (wasAlive && victim.hp == 0) {
                                m.aggroPlayerId = -1;
                                m.aggroUntilMs = 0L;
                                boolean hadSsj = victim.ssjLevel > 0;
                                victim.ssjLevel = 0;
                                clearMonkeyAndMobMeOnDeath(z, victim);
                                victim.recalcStats(false);
                                victim.hp = 0L;
                                if (hadSsj) {
                                    z.broadcast(79, out -> {
                                        out.writeByte(2);
                                        out.writeInt(victim.playerId);
                                        out.writeByte((byte) 0);
                                    });
                                    broadcastAppearance(z, victim);
                                }
                                if (victim.conn != null) {
                                    PacketWriter.sendHpMpUpdate(victim.conn, victim);
                                    PacketWriter.send(victim.conn, 30, out -> {
                                        out.writeByte(1);
                                        out.writeUTF("Bạn đã kiệt sức! Chọn hồi sinh hoặc quay về!");
                                    });
                                }
                            }
                        }
                    }
                }
            }

            // 2. Expire old ground drops
            for (Map.Entry<Integer, GroundDrop> e : z.drops.entrySet()) {
                if (now >= e.getValue().expireAtMs) {
                    int did = e.getKey();
                    z.drops.remove(did);
                    z.broadcast(20, out -> {
                        out.writeByte(1);
                        out.writeInt(did);
                    });
                }
            }

            // 3. Player buff expirations, Auto-Pick, Auto-Bean/Apple & regen
            for (PlayerAccount p : z.players) {
                if (p.conn == null || !p.conn.isConnected()) continue;

                // Auto-Pick Items (Tự nhặt vật phẩm: picks up eligible drops within 640px after 350ms landing grace!)
                if (p.autoPickItem && p.hp > 0L && !z.drops.isEmpty()) {
                    for (GroundDrop gd : z.drops.values()) {
                        if (gd == null || now - gd.createdAtMs < 350L) continue;
                        if (gd.ownerPlayerId > 0 && gd.ownerPlayerId != p.playerId && (now - gd.createdAtMs) < 30_000L) continue;
                        if (Math.hypot(gd.x - p.x, gd.y - p.y) <= 640.0) {
                            if (gd.goldAmount > 0L || gd.templateId == 174 || p.canFitInBag(gd.templateId)) {
                                handlePickItem(p, gd.dropId);
                                break; // 1 item per 250ms tick for smooth magnet animation!
                            }
                        }
                    }
                }

                // Server-assisted Auto-Bean (Master & Disciple) + Auto-Apple (Stamina)
                if (p.hp > 0L) {
                    boolean needMasterBean = p.autoUseBean && (
                        (p.autoBeanHpPct > 0 && (p.hp * 100L) < (p.maxHp * p.autoBeanHpPct))
                        || (p.autoBeanMpPct > 0 && (p.mp * 100L) < (p.maxMp * p.autoBeanMpPct))
                    );
                    boolean needPetBean = FeatureFlags.ENABLE_PETS && p.petAutoBean && p.pet != null && p.pet.exists && p.pet.status < 3 && (
                        p.pet.hp <= 0L
                        || (p.petBeanHpPct > 0 && (p.pet.hp * 100L) < (p.pet.maxHp * p.petBeanHpPct))
                        || (p.petBeanMpPct > 0 && (p.pet.mp * 100L) < (p.pet.maxMp * p.petBeanMpPct))
                    );
                    if ((needMasterBean || needPetBean) && now - p.lastServerAutoBeanMs >= 5000L) {
                        for (int bi = 0; bi < p.bagItems.length; bi++) {
                            if (p.bagItems[bi] != null) {
                                DataMain.ItemTemplateDef bt = DataMain.ITEMS.get(p.bagItems[bi].templateId);
                                if (bt != null && bt.type == 14) {
                                    p.lastServerAutoBeanMs = now;
                                    InventoryDropManager.useConsumable(p, bi, 1);
                                    break;
                                }
                            }
                        }
                    }
                    if (p.autoUseApple && p.stamina <= 10 && now - p.lastServerAutoAppleMs >= 3000L) {
                        for (int bi = 0; bi < p.bagItems.length; bi++) {
                            if (p.bagItems[bi] != null) {
                                DataMain.ItemTemplateDef ft = DataMain.ITEMS.get(p.bagItems[bi].templateId);
                                if (ft != null && (ft.type == 31 || ft.type == 19)) {
                                    p.lastServerAutoAppleMs = now;
                                    InventoryDropManager.useConsumable(p, bi, 1);
                                    break;
                                }
                            }
                        }
                    }
                }

                boolean statsChanged = false;
                if (!p.itemBuffUntilMs.isEmpty()) {
                    for (Iterator<Map.Entry<Integer, Long>> it = p.itemBuffUntilMs.entrySet().iterator(); it.hasNext(); ) {
                        Map.Entry<Integer, Long> e = it.next();
                        if (now >= e.getValue()) {
                            it.remove();
                            statsChanged = true;
                        }
                    }
                }
                if (p.kaiokenUntilMs > 0 && now >= p.kaiokenUntilMs) {
                    p.kaiokenUntilMs = 0L;
                    statsChanged = true;
                    z.broadcast(18, out -> {
                        out.writeInt(p.playerId);
                        out.writeByte(6);
                        out.writeByte(1);
                    });
                }
                if (p.shieldUntilMs > 0 && now >= p.shieldUntilMs) {
                    p.shieldUntilMs = 0L;
                    z.broadcast(18, out -> {
                        out.writeInt(p.playerId);
                        out.writeByte(16);
                        out.writeByte(1);
                    });
                }
                if (p.huytSaoUntilMs > 0 && now >= p.huytSaoUntilMs) {
                    p.huytSaoUntilMs = 0L;
                    p.huytSaoHpBonusPct = 0;
                    statsChanged = true;
                }
                if (p.isMonkey && p.monkeyUntilMs > 0 && now >= p.monkeyUntilMs) {
                    p.isMonkey = false;
                    p.monkeyUntilMs = 0L;
                    statsChanged = true;
                    z.broadcast(18, out -> {
                        out.writeInt(p.playerId);
                        out.writeByte(7);
                        out.writeByte(2);
                    });
                    broadcastAppearance(z, p);
                }
                if (p.mobMeUntilMs > 0 && now >= p.mobMeUntilMs) {
                    p.mobMeUntilMs = 0L;
                    p.mobMeLevel = 0;
                    z.broadcast(18, out -> {
                        out.writeInt(p.playerId);
                        out.writeByte(43);
                        out.writeByte(2);
                    });
                    PacketWriter.sendHudBuffTimers(p);
                }
                if (p.isHuge && p.hugeUntilMs > 0 && now >= p.hugeUntilMs) {
                    p.isHuge = false;
                    p.hugeUntilMs = 0L;
                    statsChanged = true;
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
                // Authentic setup102 Biến hình MP/s drain (manaType == 4) in normal progression mode
                if (p.ssjLevel > 0 && !DataMain.studioUnlockAllSkillsMax && tickCounter % 4 == 0 && p.hp > 0) {
                    int transSkillId = p.classId == 1 ? 28 : p.classId == 2 ? 29 : p.classId == 3 ? 32 : p.classId == 4 ? 30 : 31;
                    DataMain.SkillTemplateDef tst = DataMain.SKILLS.get(transSkillId);
                    DataMain.SkillLevelDef tlv = tst != null ? tst.getLevel(p.ssjLevel) : null;
                    long drain = tlv != null ? Math.max(5L, tlv.manaCost) : (p.ssjLevel * 25L);
                    p.mp = Math.max(0L, p.mp - drain);
                    if (p.mp <= 0L) {
                        p.ssjLevel = 0;
                        statsChanged = true;
                        z.broadcast(79, out -> {
                            out.writeByte(2);
                            out.writeInt(p.playerId);
                            out.writeByte(0);
                        });
                        broadcastAppearance(z, p);
                        byte vfxId = (byte) (transSkillId == 32 ? 28 : transSkillId);
                        z.broadcast(18, out -> {
                            out.writeInt(p.playerId);
                            out.writeByte(vfxId);
                            out.writeByte(0);
                        });
                    } else {
                        PacketWriter.sendHpMpUpdate(p.conn, p);
                    }
                }
                if (p.holdingTroiUntilMs > 0L) {
                    if (now >= p.holdingTroiUntilMs || p.hp <= 0L || p.isCrowdControlled(now)) {
                        releaseCasterTroi(p);
                    }
                }
                if (p.clientStunLocked && (now >= p.blindUntilMs || p.hp <= 0L)) {
                    p.clientStunLocked = false;
                    z.broadcast(79, out -> {
                        out.writeByte(12);
                        out.writeInt(p.playerId);
                        out.writeBoolean(false);
                    });
                }
                if (p.energyRecovUntilMs > 0L) {
                    // Authentic NRO request: channel FULL duration even when 100% HP & KI; normal damage does NOT interrupt, ONLY CC or death!
                    if (now >= p.energyRecovUntilMs || p.hp <= 0L || p.isCrowdControlled(now)) {
                        cancelEnergyRecovery(p);
                    } else if (tickCounter % 4 == 0) {
                        int recLv = Math.max(1, Math.min(7, p.energyRecovSkillLevel));
                        long pct = DataMain.getSkillExtraEffectPct(37, recLv, recLv + 3); // 4% (Lv.1) -> 10% (Lv.7) per second!
                        if (p.hp < p.maxHp || p.mp < p.maxMp) {
                            p.hp = Math.min(p.maxHp, p.hp + Math.max(1L, (p.maxHp * pct) / 100L));
                            p.mp = Math.min(p.maxMp, p.mp + Math.max(1L, (p.maxMp * pct) / 100L));
                            PacketWriter.sendHpMpUpdate(p.conn, p);
                        }
                        int hpPctNow = (int) Math.min(100L, Math.max(1L, Math.round((p.hp * 100.0) / Math.max(1L, p.maxHp))));
                        int mpPctNow = (int) Math.min(100L, Math.max(1L, Math.round((p.mp * 100.0) / Math.max(1L, p.maxMp))));
                        final int dispPct = Math.min(hpPctNow, mpPctNow);
                        final int pidChat = p.playerId;
                        z.broadcast(5, out -> {
                            out.writeByte(0);
                            out.writeInt(pidChat);
                            out.writeUTF("Phục hồi năng lượng " + dispPct + "%");
                        });
                        int curTick = p.energyRecovTicks & 0xFF;
                        p.energyRecovTicks = (byte) Math.min(120, curTick + 1);
                    }
                }
                if (p.levelCapUnlockUntilMs > 0L && now >= p.levelCapUnlockUntilMs) {
                    p.levelCapUnlockUntilMs = 0L;
                    p.savedLevelCapUnlockRemMs = 0L;
                    int nextCap = p.getNextLevelCap();
                    if (nextCap > p.levelCap) {
                        p.levelCap = nextCap;
                        p.save();
                        if (p.conn != null) {
                            PacketWriter.sendToast(p.conn, "Khai phá thành công! Giới hạn cấp độ đã tăng lên Lv." + p.levelCap + "!");
                        }
                    }
                    PacketWriter.sendHudBuffTimers(p);
                }
                if (statsChanged) {
                    p.recalcStats(false);
                    PacketWriter.sendFullMyPlayerRefresh(p.conn, p);
                } else if (fiveSecTick && p.hp > 0 && (p.hpRegen > 0 || p.mpRegen > 0) && (p.hp < p.maxHp || p.mp < p.maxMp)) {
                    p.hp = Math.min(p.maxHp, p.hp + p.hpRegen);
                    p.mp = Math.min(p.maxMp, p.mp + p.mpRegen);
                    PacketWriter.sendHpMpUpdate(p.conn, p);
                }
                if (PacketWriter.computeHudBuffSignature(p, now) != p.lastHudBuffSig) {
                    PacketWriter.sendHudBuffTimers(p);
                }
            }
        }
    }

    public static void cancelEnergyRecovery(PlayerAccount p) {
        if (p == null || p.energyRecovUntilMs <= 0L) return;
        p.energyRecovUntilMs = 0L;
        p.energyRecovTicks = 0;
        ZoneInstance z = getZone(p.mapId, p.zoneId);
        z.broadcast(18, out -> {
            out.writeInt(p.playerId);
            out.writeByte(21);
            out.writeByte(1);
        });
        PacketWriter.sendHudBuffTimers(p);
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
            } else if (tType == 1 && tId > 0) {
                BossAiManager.BossRuntime br = BossAiManager.getBossByPlayerId(tId);
                if (br != null && br.actor != null) br.actor.bindUntilMs = 0L;
                for (PlayerAccount pl : z.players) {
                    if (pl.playerId == tId) pl.bindUntilMs = 0L;
                }
                z.broadcast(80, out -> {
                    out.writeByte(6);
                    out.writeByte(0);
                    out.writeInt(tId);
                    out.writeInt(0);
                });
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
        if (z == null || targetId <= 0) return;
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
        p.skillLockUntilMs = 0L;
        p.dcttNextHitDouble = false;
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
        if (z != null && (hadSsj || p.isMonkey || hadHuge)) {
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
        p.skillLockUntilMs = 0L;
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

    public static void enterGame(PlayerAccount p, boolean isCapsuleLanding) {
        Connection conn = p.conn;
        if (conn == null) return;
        long loginNow = System.currentTimeMillis();
        // Ensure all temporary skill buffs are cleared on login, while resuming exact remaining ms of consumable item buffs!
        p.clearAllSkillBuffFieldsOnly();
        p.resumeItemBuffTimersOnLogin(loginNow);
        p.syncSkillsWithConfig();
        p.recalcStats(false);
        if (p.hp <= 0) p.hp = p.maxHp;

        if (!DataMain.MAPS.containsKey(p.mapId)) {
            p.mapId = WorldConfig.homeMapForClass(p.classId);
            p.x = WorldConfig.homeSpawnXForClass(p.classId);
            p.y = WorldConfig.homeSpawnYForClass(p.classId);
        }
        if (WorldRegions.isDoanhTraiMap(p.mapId) && (!FeatureFlags.ENABLE_DOANH_TRAI || DoanhTraiDungeon.findActiveForPlayer(p) == null)) {
            p.mapId = DoanhTraiDungeon.ENTRY_NPC_MAP_ID;
            p.x = DoanhTraiDungeon.EXIT_X;
            DataMain.MapDef exitMd = DataMain.MAPS.get(p.mapId);
            p.y = exitMd != null ? (exitMd.findGroundY(p.x) + 68f) : 360f;
        }
        DataMain.MapDef md = DataMain.MAPS.get(p.mapId);
        if (p.x < 60f || p.x > md.pixelW - 60f) {
            p.x = WorldConfig.homeSpawnXForClass(p.classId);
            p.y = WorldConfig.homeSpawnYForClass(p.classId);
        }
        float groundY = md.findGroundY(p.x);
        if (p.y < groundY + 35f || p.y > md.pixelH - 60f) p.y = groundY + 68f;

        PacketWriter.send(conn, 86, out -> PacketWriter.writePlayerDataDivery(out, p, true, (byte) (isCapsuleLanding ? 1 : 0)));

        PacketWriter.sendCurrencies(conn, p);
        PacketWriter.sendBodyItems(conn, p);
        PacketWriter.sendBagItems(conn, p);
        PacketWriter.sendBoxItems(conn, p);
        PacketWriter.sendItemShortcuts(conn, p);
        PacketWriter.sendSkillBarAndCooldowns(conn, p);
        PacketWriter.sendMainQuest(conn, p);
        if (FeatureFlags.ENABLE_STORY_QUESTS) {
            PacketWriter.sendDailyQuests(conn, p);
        }
        PacketWriter.sendSettings(conn, p);
        if (FeatureFlags.ENABLE_PETS) {
            PetManager.sendPetFullInfo(conn, p);
        }

        joinZoneAndSendMap(p, p.mapId, p.zoneId, p.x, p.y, isCapsuleLanding);
    }

    /** Authentic NRO MapService.getMapCanJoin: join the FIRST zone that is not full (instead of keeping the current zone number). */
    public static final int MAP_CHANGE_ZONE_CAPACITY = 15;

    public static byte pickZoneForMapChange(int mapId) {
        for (int zi = 0; zi < ZONES_PER_MAP; zi++) {
            if (getZone(mapId, (byte) zi).players.size() < MAP_CHANGE_ZONE_CAPACITY) {
                return (byte) zi;
            }
        }
        return 0;
    }

    /** NRO Waypoint rectangle test (server-side getWaypointPlayerIn) with generous tolerance for the client auto-walk to door center. */
    public static boolean isPlayerInsideWaypoint(PlayerAccount p, WorldConfig.WaypointSpec w, float px, float py, boolean clickRequest) {
        float tolX;
        float tolY;
        if (w.enterOnClick) {
            // In-map door: click (auto-walk) / ENTER while standing in it.
            tolX = w.w * 0.65f + 70f;
            tolY = w.h * 0.90f + 90f;
        } else {
            // Map-border exit: only when the player body really touches the border sensor (half sensor + half body 30px).
            float reach = w.w * 0.5f + WorldConfig.PLAYER_HALF_BODY;
            tolX = reach + (clickRequest ? 50f : 6f);
            tolY = w.h * 0.5f + 68f + (clickRequest ? 100f : 40f);
        }
        return Math.abs(px - w.x) <= tolX && Math.abs(py - w.y) <= tolY;
    }

    /**
     * Authentic NRO Zone.changeMapWaypoint: validates (alive / not casting / not charging / not mid-change / really inside the waypoint)
     * then moves the player to the destination map's first non-full zone at the matching waypoint (goX/goY).
     * Returns true if the player was transferred (or pushed back by a quest gate), false if the request was ignored.
     */
    public static boolean tryUseWaypoint(PlayerAccount p, WorldConfig.WaypointSpec w, boolean clickRequest) {
        long now = System.currentTimeMillis();
        if (p == null || p.conn == null || w == null) return false;
        if (p.hp <= 0) return false;
        if (now - p.lastMapChangeMs < 1200L) return false;
        if (now < p.skillLockUntilMs) return false;
        if (p.energyRecovUntilMs > 0L) cancelEnergyRecovery(p);
        if (!isPlayerInsideWaypoint(p, w, p.x, p.y, clickRequest)) return false;

        String gateReason = null;
        if (!FeatureFlags.ENABLE_DOANH_TRAI && WorldRegions.isDoanhTraiMap(w.toMapId)) {
            gateReason = "Phó bản Trại Độc Nhãn hiện chưa mở!";
        }
        if (gateReason == null && FeatureFlags.ENABLE_DOANH_TRAI) {
            gateReason = DoanhTraiDungeon.checkForwardPortalLock(p, p.mapId, w.toMapId);
        }
        if (gateReason == null && FeatureFlags.ENABLE_STORY_QUESTS) {
            gateReason = QuestManager.checkMapGateReason(p, w.toMapId);
        }
        if (gateReason != null) {
            DataMain.MapDef curMd = DataMain.MAPS.get(p.mapId);
            float pushX = (curMd != null && w.x > curMd.pixelW / 2f) ? Math.max(160f, w.x - 140f) : (w.x + 140f);
            float pushY = curMd != null ? (curMd.findGroundY(pushX) + 68f) : p.y;
            p.x = pushX;
            p.y = pushY;
            p.lastMapChangeMs = now - 700L;
            getZone(p.mapId, p.zoneId).broadcast(16, out -> {
                out.writeInt(p.playerId);
                out.writeFloat(pushX);
                out.writeFloat(pushY);
            });
            PacketWriter.sendToast(p.conn, gateReason);
            return true;
        }
        byte nextZone = WorldRegions.isDoanhTraiMap(w.toMapId) ? p.zoneId : pickZoneForMapChange(w.toMapId);
        joinZoneAndSendMap(p, w.toMapId, nextZone, w.destX, w.destY, false);
        return true;
    }

    public static void joinZoneAndSendMap(PlayerAccount p, int targetMapId, byte targetZoneId, float spawnX, float spawnY, boolean capsuleLanding) {
        final int prevMapId = p.mapId;
        removeFromCurrentZone(p, (byte) (capsuleLanding ? 1 : 0));

        DataMain.MapDef md = DataMain.MAPS.get(targetMapId);
        if (md == null) return;
        final boolean wasCold = WorldRegions.isColdMap(prevMapId);
        final boolean nowCold = WorldRegions.isColdMap(targetMapId);
        final int visId = md.visualMapId > 0 ? md.visualMapId : md.id;
        p.mapId = targetMapId;
        p.zoneId = (byte) Math.max(0, Math.min(ZONES_PER_MAP - 1, targetZoneId));
        p.x = Math.max(80f, Math.min(md.pixelW - 80f, spawnX));
        float destGroundY = md.findGroundY(p.x);
        if (spawnY < destGroundY + 52f || spawnY > md.pixelH - 50f) {
            p.y = destGroundY + 68f;
        } else {
            p.y = spawnY;
        }
        p.isFlying = false;
        p.lastMapChangeMs = System.currentTimeMillis();
        if (wasCold != nowCold) {
            p.recalcStats(false);
        }

        ZoneInstance z = getZone(p.mapId, p.zoneId);
        List<WorldConfig.WaypointSpec> wps = WorldConfig.MAP_WAYPOINTS.getOrDefault(p.mapId, Collections.emptyList());
        List<WorldConfig.NpcSpawnSpec> npcs = WorldConfig.MAP_NPCS.getOrDefault(p.mapId, Collections.emptyList());

        Connection conn = p.conn;
        // Pre-send cmd=93 (0 tile layers) BEFORE cmd=4 so agu.c() is already non-null on the very first frame aar.l() runs!
        PacketWriter.send(conn, 93, out -> {
            out.writeInt(visId);
            out.writeByte(0);
        });

        PacketWriter.send(conn, 4, out -> {
            out.writeByte(capsuleLanding ? 1 : 0);
            out.writeInt(visId);
            out.writeUTF(md.name);
            out.writeByte(z.zoneId);
            out.writeInt(md.pixelW);
            out.writeInt(md.pixelH);

            out.writeByte(wps.size());
            for (WorldConfig.WaypointSpec w : wps) {
                out.writeByte(w.id);
                out.writeUTF(w.name);
                out.writeByte(w.enterOnClick ? 1 : 0);
                out.writeFloat(w.x);
                out.writeFloat(w.y);
                out.writeFloat(w.w);
                out.writeFloat(w.h);
            }

            out.writeByte(npcs.size());
            for (WorldConfig.NpcSpawnSpec n : npcs) {
                out.writeInt(n.npcTemplateId);
                out.writeFloat(n.x);
                out.writeFloat(n.y);
                out.writeFloat(n.w);
                out.writeFloat(n.h);
            }

            out.writeByte(z.mobs.size());
            for (LiveMob m : z.mobs) {
                out.writeInt(m.mobId);
                out.writeInt(m.templateId);
                out.writeFloat(m.x);
                out.writeFloat(m.y);
                out.writeByte(m.variantId); // CRITICAL: byte #1 = variantId (0), NEVER level!
                out.writeByte(m.level);     // CRITICAL: byte #2 = mobLevel (Lv1..)!
                out.writeLong(m.hp);
                out.writeLong(m.maxHp);
            }

            long mapJoinNow = System.currentTimeMillis();
            Collection<GroundDrop> drops = z.drops.values();
            out.writeByte(Math.min(100, drops.size()));
            int dc = 0;
            for (GroundDrop d : drops) {
                if (dc++ >= 100) break;
                out.writeInt(d.dropId);
                out.writeInt(d.templateId);
                out.writeFloat(d.x);
                out.writeFloat(d.y);
                out.writeInt((int) Math.max(1000L, d.expireAtMs - mapJoinNow));
            }

            out.writeByte(0);
            out.writeFloat(p.x);
            out.writeFloat(p.y);
        });
        // Guarantee Client ady.s clears Box2D fixture isSensor=false (abh.aa().b(false)) even if player jumped into portal!
        PacketWriter.send(conn, 16, out -> {
            out.writeInt(p.playerId);
            out.writeFloat(p.x);
            out.writeFloat(p.y);
        });

        for (WorldConfig.NpcSpawnSpec n : npcs) {
            if (n.npcTemplateId == 20 || n.npcTemplateId == 21 || n.npcTemplateId == 22) {
                sendMagicTreeInfo(conn, p, n.npcTemplateId);
            }
        }

        for (PlayerAccount other : z.players) {
            if (other.playerId != p.playerId) {
                PacketWriter.send(conn, 25, out -> PacketWriter.writePlayerDataDivery(out, other, false, (byte) 0));
                PacketWriter.send(conn, 52, out -> {
                    out.writeByte(3);
                    out.writeInt(other.playerId);
                    out.writeLong(other.hp);
                    out.writeLong(other.maxHp);
                    out.writeLong(other.mp);
                    out.writeLong(other.maxMp);
                });
            }
        }
        if (FeatureFlags.ENABLE_WORLD_BOSSES) {
            BossAiManager.syncBossesOnJoinZone(conn, z);
        }
        if (FeatureFlags.ENABLE_PETS) {
            PetManager.sendExistingPetsToJoiningPlayer(conn, z, p);
        }
        z.players.add(p);
        z.broadcastExcept(p.playerId, 25, out -> PacketWriter.writePlayerDataDivery(out, p, false, (byte) (capsuleLanding ? 1 : 0)));
        PacketWriter.syncPlayerHpMpToZone(p);
        if (FeatureFlags.ENABLE_PETS) {
            PetManager.spawnPetInZone(z, p);
        }

        long syncNow = System.currentTimeMillis();
        // Sync active NRO MobMe (#43 Đẻ trứng) across map transitions & other players in zone!
        if (p.mobMeUntilMs > syncNow && p.mobMeLevel > 0) {
            final int remMs = (int) Math.max(1000L, p.mobMeUntilMs - syncNow);
            final byte mLv = p.mobMeLevel;
            z.broadcast(18, out -> {
                out.writeInt(p.playerId);
                out.writeByte(43);
                out.writeByte(1); // Already hatched follower sync
                out.writeByte(mLv);
                out.writeInt(remMs);
            });
        }
        for (PlayerAccount other : z.players) {
            if (other.playerId != p.playerId && other.mobMeUntilMs > syncNow && other.mobMeLevel > 0) {
                final int remMs = (int) Math.max(1000L, other.mobMeUntilMs - syncNow);
                final byte mLv = other.mobMeLevel;
                final int oid = other.playerId;
                PacketWriter.send(conn, 18, out -> {
                    out.writeInt(oid);
                    out.writeByte(43);
                    out.writeByte(1);
                    out.writeByte(mLv);
                    out.writeInt(remMs);
                });
            }
        }

        PacketWriter.send(conn, 34, null);
        if (wasCold != nowCold) {
            PacketWriter.sendFullMyPlayerRefresh(conn, p);
        } else {
            PacketWriter.sendHudBuffTimers(p);
        }
        p.save();

        // Region arrival banner & Hành tinh Cold freezing debuff notice
        if (prevMapId != targetMapId) {
            WorldRegions.Region prevR = WorldRegions.regionOfMap(prevMapId);
            WorldRegions.Region newR = WorldRegions.regionOfMap(targetMapId);
            if (newR != null && newR != prevR) {
                String banner = WorldRegions.arrivalBanner(targetMapId);
                if (banner != null) PacketWriter.sendToast(conn, banner);
            }
            if (!FeatureFlags.STRICT_4_EQUIP_SLOTS) {
                if (nowCold && !wasCold) {
                    if (p.hasColdResistCostume()) {
                        PacketWriter.sendToast(conn, "Cải trang đang giúp bạn miễn nhiễm cái lạnh của Hành tinh Cold!");
                    } else {
                        PacketWriter.sendToast(conn, "Bạn đã đến Hành tinh Cold! HP và Sức đánh bị giảm 50% vì quá lạnh (mặc Cải trang để chống lạnh).");
                    }
                } else if (!nowCold && wasCold && !p.hasColdResistCostume()) {
                    PacketWriter.sendToast(conn, "Bạn đã rời Hành tinh Cold! HP và Sức đánh đã trở lại bình thường.");
                }
            }
        }
    }

    public static void sendMagicTreeInfo(Connection conn, PlayerAccount p, int npcTemplateId) {
        PacketWriter.send(conn, 64, out -> {
            out.writeInt(npcTemplateId);
            out.writeUTF("");               // Blank overhead label -> renders only "5/5" above Senzu plant like live setup102!
            out.writeInt(60_000);           // 60s per pea
            out.writeInt(5);                // 5/5 max peas
            out.writeLong(p.magicTreeLastHarvestMs);
            out.writeBoolean(false);
            out.writeLong(0L);
            out.writeLong(0L);
        });
    }

    public static void removeFromCurrentZone(PlayerAccount p, byte exitType) {
        if (p != null && p.holdingTroiUntilMs > 0L) {
            releaseCasterTroi(p);
        }
        if (p != null && p.energyRecovUntilMs > 0L) {
            cancelEnergyRecovery(p);
        }
        for (ZoneInstance z : ZONES.values()) {
            if (z.players.remove(p)) {
                if (FeatureFlags.ENABLE_PETS) {
                    PetManager.despawnPetFromZone(z, p, exitType);
                }
                z.broadcastExcept(p.playerId, 51, out -> {
                    out.writeInt(p.playerId);
                    out.writeByte(exitType);
                });
            }
        }
    }

    /** Switches player to a Boss-free zone on the same map when [Né Boss] triggers on Client! */
    public static void handleAvoidBossEscape(PlayerAccount p) {
        if (p == null || p.conn == null || !p.conn.isConnected() || p.hp <= 0L) return;
        if (WorldRegions.isDoanhTraiMap(p.mapId) || p.mapId == 83) return;
        long now = System.currentTimeMillis();
        if (now - p.lastMapChangeMs < 1500L) return;
        if (!BossAiManager.hasAnyBossInZone(p.mapId, p.zoneId)) return;

        for (int offset = 1; offset < ZONES_PER_MAP; offset++) {
            byte candZone = (byte) ((p.zoneId + offset) % ZONES_PER_MAP);
            if (!BossAiManager.hasAnyBossInZone(p.mapId, candZone)
                    && getZone(p.mapId, candZone).players.size() < MAP_CHANGE_ZONE_CAPACITY) {
                joinZoneAndSendMap(p, p.mapId, candZone, p.x, p.y, false);
                PacketWriter.sendToast(p.conn, "Né Boss: Đã tự động đổi sang Khu " + candZone + " an toàn!");
                return;
            }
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
        if (master.pet != null && master.pet.exists && master.pet.hp > 0L && master.pet.leechHpKiPct > 0 && actualDealtToMob > 0L) {
            long leechAmt = Math.max(1L, Math.round(actualDealtToMob * (master.pet.leechHpKiPct / 100.0)));
            master.pet.hp = Math.min(master.pet.maxHp, master.pet.hp + Math.min(leechAmt, master.pet.maxHp / 5L));
            master.pet.mp = Math.min(master.pet.maxMp, master.pet.mp + Math.min(leechAmt, master.pet.maxMp / 5L));
        }
        if (m.hp <= 0L) {
            m.aggroPlayerId = -1;
            m.aggroUntilMs = 0L;
            m.bindUntilMs = 0L;
            releaseTroiOnTarget(z, (byte) 0, m.mobId);
            long extraWait = Math.max(0, impactDelayMs);
            m.respawnAtMs = now + extraWait + (m.templateId == 20 ? 3000L : 5000L);
            if (impactDelayMs > 0) {
                schedule(() -> InventoryDropManager.onMobKilled(z, master, m), impactDelayMs);
            } else {
                InventoryDropManager.onMobKilled(z, master, m);
            }
        }
        return dmg;
    }
    // =========================================================================
    // CỔNG CHUYỂN TIẾP GỌN NHẸ SANG 4 MODULE CHỨC NĂNG ĐỘC LẬP
    // =========================================================================
    public static void handleLearnOrUpgradeSkill(PlayerAccount p, int skillId) {
        PlayerSkillCombatManager.handleLearnOrUpgradeSkill(p, skillId);
    }

    public static void handleUpgradePotential(PlayerAccount p, int rawCode) {
        PlayerSkillCombatManager.handleUpgradePotential(p, rawCode);
    }

    public static void handleUseSkill(PlayerAccount p, int skillType, int skillId, int targetType, int targetId) {
        PlayerSkillCombatManager.handleUseSkill(p, skillType, skillId, targetType, targetId);
    }

    public static boolean canPlayerAttackPlayer(PlayerAccount attacker, PlayerAccount victim, long now) {
        return PlayerSkillCombatManager.canPlayerAttackPlayer(attacker, victim, now);
    }

    public static PlayerAccount findPlayerInZone(ZoneInstance z, int playerId) {
        return PlayerSkillCombatManager.findPlayerInZone(z, playerId);
    }

    public static long applyActorHitToPlayer(ZoneInstance z, int attackerActorId, String attackerName,
                                             PlayerAccount victim, long rawDmg, boolean isCrit, int syncDelayMs,
                                             long now, boolean notifyVictimPetRevenge) {
        return PlayerSkillCombatManager.applyActorHitToPlayer(z, attackerActorId, attackerName, victim, rawDmg, isCrit, syncDelayMs, now, notifyVictimPetRevenge);
    }

    public static long computeNroHitTiemNangPublic(PlayerAccount p, LiveMob m, long dealt) {
        return PlayerSkillCombatManager.computeNroHitTiemNangPublic(p, m, dealt);
    }

    public static void applyPlayerLeechOnHit(PlayerAccount p, long dealt) {
        PlayerSkillCombatManager.applyPlayerLeechOnHit(p, dealt);
    }

    public static void addPlayerExp(PlayerAccount p, long gain) {
        PlayerSkillCombatManager.addPlayerExp(p, gain);
    }

    static void onMobKilled(ZoneInstance z, PlayerAccount killer, LiveMob m) {
        InventoryDropManager.onMobKilled(z, killer, m);
    }

    static void spawnDrop(ZoneInstance z, List<GroundDrop> list, int tplId, int qty, long goldAmt, float x, float y, int ownerId, long now) {
        InventoryDropManager.spawnDrop(z, list, tplId, qty, goldAmt, x, y, ownerId, now);
    }

    public static void handlePickItem(PlayerAccount p, int itemMapId) {
        InventoryDropManager.handlePickItem(p, itemMapId);
    }

    public static void handleInventoryAction(PlayerAccount p, byte sub, int idx1, int idx2) {
        InventoryDropManager.handleInventoryAction(p, sub, idx1, idx2);
    }

    public static void handleNpcTalk(PlayerAccount p, int npcTemplateId) {
        NpcTravelManager.handleNpcTalk(p, npcTemplateId);
    }

    public static void handleNpcMenuSelect(PlayerAccount p, int optionIndex) {
        NpcTravelManager.handleNpcMenuSelect(p, optionIndex);
    }

    public static void openSpaceshipMenu(PlayerAccount p) {
        NpcTravelManager.openSpaceshipMenu(p);
    }

    public static void openStarterSpaceportMenu(PlayerAccount p) {
        NpcTravelManager.openStarterSpaceportMenu(p);
    }

    public static void openCapsuleMenu(PlayerAccount p) {
        NpcTravelManager.openCapsuleMenu(p);
    }

    public static void handleSpaceshipTravel(PlayerAccount p, int destIndex) {
        NpcTravelManager.handleSpaceshipTravel(p, destIndex);
    }

    public static void openClassShop(PlayerAccount p) {
        ShopManager.openClassShop(p);
    }

    public static void openBabaForgeShop(PlayerAccount p) {
        ShopManager.openBabaForgeShop(p);
    }

    public static void openGuruSoulShop(PlayerAccount p) {
        ShopManager.openGuruSoulShop(p);
    }

    public static void handleShopBuy(PlayerAccount p, int tabIndex, int itemTemplateId, int quantity) {
        ShopManager.handleShopBuy(p, tabIndex, itemTemplateId, quantity);
    }

    public static boolean handleChatCommand(PlayerAccount p, String msg) {
        return ShopManager.handleChatCommand(p, msg);
    }
}
