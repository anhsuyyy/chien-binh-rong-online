package tlr.server;

import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

import static tlr.server.GameWorld.*;

/**
 * Điều phối AI Quái chuẩn NRO (<= 400 dòng):
 *  - Di chuyển gốc 100 px/s, tuần tra nhẹ 200px quanh spawn, Server giữ stand-and-fight tại bãi spawn.
 *  - Quái thường chủ động CHỈ ở 4 vùng nguy hiểm (Tương Lai, Cold, Ma Giới, Doanh Trại); các vùng khác 100% thụ động.
 *  - Tối đa 2 Tinh Anh / Thủ Lĩnh đồng thời mỗi khu (cấm tại Doanh Trại & Sao Đen); 0 hồi HP ngoài giao tranh.
 *  - Bảo vệ NPC Safe Zone >= 500px; vá Mafuba #15 không NPE, Bùa #509 cho Đệ tử, làm mới khu trống & kẹp rơi đồ rìa bục.
 */
public final class MobAiNroService {
    public static final float MOB_MOVE_SPEED_PX = 100.0f;
    public static final float MOB_PATROL_RANGE = 200.0f;
    public static final int MAX_ACTIVE_ELITES_PER_ZONE = 2;

    private MobAiNroService() {}

    public static boolean isDangerAggressiveMap(int mapId) { return WorldRegions.isFutureMap(mapId) || WorldRegions.isColdMap(mapId) || WorldRegions.isMaGioiMap(mapId) || WorldRegions.isDoanhTraiMap(mapId); }

    public static boolean canSpawnEliteInMap(int mapId) { return !WorldRegions.isDoanhTraiMap(mapId) && !WorldRegions.isBlackStarMap(mapId); }

    public static int countActiveElites(ZoneInstance z) {
        if (z == null) return 0;
        int cnt = 0;
        for (LiveMob m : z.mobs) if (!m.isWorldBoss && m.hp > 0L && (m.variantId == 1 || m.variantId == 2)) cnt++;
        return cnt;
    }

    private static byte rollVariantWithCap(ZoneInstance z, int level, byte baseVar, DataMain.MobTemplateDef tpl) {
        if (z == null || !canSpawnEliteInMap(z.mapId)) return 0;
        byte vId = baseVar;
        if (vId == 0 && level >= 5 && tpl != null && tpl.hasVariant(1) && countActiveElites(z) < MAX_ACTIVE_ELITES_PER_ZONE) {
            int roll = ThreadLocalRandom.current().nextInt(1000);
            if (roll < 4 && tpl.hasVariant(2)) vId = 2;
            else if (roll >= 4 && roll < 19) vId = 1;
        }
        return ((vId == 1 || vId == 2) && countActiveElites(z) >= MAX_ACTIVE_ELITES_PER_ZONE) ? 0 : vId;
    }

    static byte rollInitialVariant(ZoneInstance z, WorldConfig.MobSpawnSpec sp) {
        if (sp == null) return 0;
        return rollVariantWithCap(z, sp.level, sp.variantId, DataMain.MOBS.get(sp.mobTemplateId));
    }

    static byte rollRespawnVariant(ZoneInstance z, LiveMob m) {
        if (m == null) return 0;
        DataMain.MobTemplateDef tpl = DataMain.MOBS.get(m.templateId);
        return rollVariantWithCap(z, m.level, tpl != null ? tpl.defaultVariantId() : 0, tpl);
    }

    public static boolean isInsideNpcSafeZone(int mapId, float x) {
        List<WorldConfig.NpcSpawnSpec> npcs = WorldConfig.MAP_NPCS.get(mapId);
        if (npcs == null || npcs.isEmpty()) return false;
        for (int i = 0, n = npcs.size(); i < n; i++) if (Math.abs(x - npcs.get(i).x) < HubWorldManager.NPC_SAFE_ZONE_RADIUS) return true;
        return false;
    }

    public static float clampXOutsideNpcSafeZone(int mapId, float fromX, float destX) {
        List<WorldConfig.NpcSpawnSpec> npcs = WorldConfig.MAP_NPCS.get(mapId);
        if (npcs == null || npcs.isEmpty()) return destX;
        float r = HubWorldManager.NPC_SAFE_ZONE_RADIUS, cur = destX;
        for (int pass = 0; pass < 2; pass++) {
            boolean adj = false;
            for (int i = 0, n = npcs.size(); i < n; i++) {
                float nx = npcs.get(i).x;
                if (Math.abs(cur - nx) < r) { cur = (fromX >= nx) ? (nx + r) : (nx - r); adj = true; }
            }
            if (!adj) break;
        }
        DataMain.MapDef md = DataMain.MAPS.get(mapId);
        if (md != null) cur = Math.max(40f, Math.min(md.pixelW - 40f, cur));
        return isInsideNpcSafeZone(mapId, cur) ? fromX : cur;
    }

    private static boolean boundSpan(DataMain.BoundRect b, float[] out) {
        if ((b.type == 0 || b.type == 1) && b.w >= 40f) {
            out[0] = b.cx - b.w * 0.5f; out[1] = b.cx + b.w * 0.5f; out[2] = b.cy + b.h * 0.5f; return true;
        }
        if (b.type == 2 && b.poly != null && b.poly.length >= 4) {
            float minX = Float.MAX_VALUE, maxX = -Float.MAX_VALUE, maxY = -Float.MAX_VALUE;
            for (int k = 0; k + 1 < b.poly.length; k += 2) {
                minX = Math.min(minX, b.cx + b.poly[k]); maxX = Math.max(maxX, b.cx + b.poly[k]); maxY = Math.max(maxY, b.cy + b.poly[k + 1]);
            }
            if (maxX - minX >= 40f) { out[0] = minX; out[1] = maxX; out[2] = maxY; return true; }
        }
        return false;
    }

    private static float findStrictSurfaceBelow(DataMain.MapDef md, float x, float fromY) { return findSurfaceWithInset(md, x, fromY, 6f); }

    private static float findSurfaceWithInset(DataMain.MapDef md, float x, float fromY, float inset) {
        float best = -1f, ceil = fromY + 35f;
        float[] sp = new float[3];
        for (DataMain.BoundRect b : md.bounds) {
            if (boundSpan(b, sp) && x >= sp[0] + inset && x <= sp[1] - inset && sp[2] > 0f && sp[2] <= ceil && sp[2] > best && sp[2] < md.pixelH - 80f) best = sp[2];
        }
        return best;
    }

    public static float[] clampDropPosition(DataMain.MapDef md, float baseX, float offsetX, float mobY) {
        if (md == null) return new float[]{baseX + offsetX, mobY + 22f};
        float clampedBase = Math.max(50f, Math.min(md.pixelW - 50f, baseX));
        float baseSurf = md.findSurfaceBelow(clampedBase, mobY);
        float safeBaseX = clampedBase, strictBase = findStrictSurfaceBelow(md, clampedBase, mobY);
        if (strictBase <= 0f || Math.abs(strictBase - baseSurf) > 1.0f) {
            float[] sp = new float[3];
            for (DataMain.BoundRect b : md.bounds) {
                if (boundSpan(b, sp) && sp[2] > 0f && sp[2] <= mobY + 35f && sp[2] < md.pixelH - 80f
                        && Math.abs(sp[2] - baseSurf) <= 1.0f && clampedBase >= sp[0] - 25f && clampedBase <= sp[1] + 25f) {
                    safeBaseX = Math.max(50f, Math.min(md.pixelW - 50f, Math.max(sp[0] + 8f, Math.min(sp[1] - 8f, clampedBase))));
                    break;
                }
            }
        }
        float[] cands = Math.abs(offsetX) > 0.5f ? new float[]{offsetX, -offsetX, offsetX * 0.35f, 0f} : new float[]{0f};
        for (float off : cands) {
            float cx = Math.max(50f, Math.min(md.pixelW - 50f, safeBaseX + off)), cs = findStrictSurfaceBelow(md, cx, mobY);
            if (cs > 0f && Math.abs(cs - baseSurf) <= 65f) return new float[]{cx, cs + 22f};
        }
        float finalSurf = findStrictSurfaceBelow(md, safeBaseX, mobY);
        return new float[]{safeBaseX, (finalSurf > 0f ? finalSurf : baseSurf) + 22f};
    }

    public static void refreshZoneOnPlayerEnter(ZoneInstance z, long now) {
        if (z == null) return;
        synchronized (z) {
            boolean wasEmpty = z.players.isEmpty();
            for (LiveMob m : z.mobs) {
                if (m.isWorldBoss) continue;
                ensureSpawnAnchor(m);
                if (!m.noRespawn && m.hp <= 0L && m.respawnAtMs > 0L && now >= m.respawnAtMs) {
                    m.respawnAtMs = 0L; applyMobVariantStats(m, rollRespawnVariant(z, m));
                    if (!wasEmpty) broadcastMobHpVariant(z, m);
                    continue;
                }
                if (m.hp <= 0L || !wasEmpty) continue;
                m.blindUntilMs = 0L; m.bindUntilMs = 0L; m.sleepUntilMs = 0L;
                m.socolaUntilMs = 0L; m.socolaBonusPct = 0;
                m.mafubaUntilMs = 0L; m.mafubaTrueDmgPerSec = 0L; m.mafubaCasterId = -1;
                m.aggroPlayerId = -1; m.aggroUntilMs = 0L;
                m.x = m.spawnX; m.y = m.spawnY; m.lastSyncX = m.x; m.lastSyncY = m.y;
                m.chaseMode = 0; m.chaseTargetId = 0;
            }
        }
        MobZoneAiLoop.expireZoneDrops(z, now);
    }

    public static void sendActiveChaseStatesToPlayer(ZoneInstance z, PlayerAccount p) {
        // Stand-and-fight around spawn: keep signature for MapTransferManager compatibility (no-op).
    }

    static void tickZoneMobs(ZoneInstance z, long now, long tickCounter) {
        boolean dangerMap = isDangerAggressiveMap(z.mapId);
        for (LiveMob m : z.mobs) {
            if (m.isWorldBoss) continue;
            ensureSpawnAnchor(m);
            m.x = m.spawnX; m.y = m.spawnY; m.chaseMode = 0; m.chaseTargetId = 0;
            boolean respawned = false;
            if (!m.noRespawn && m.hp <= 0L && m.respawnAtMs > 0L && now >= m.respawnAtMs) {
                synchronized (z) {
                    if (!m.noRespawn && m.hp <= 0L && m.respawnAtMs > 0L && now >= m.respawnAtMs) {
                        m.respawnAtMs = 0L; applyMobVariantStats(m, rollRespawnVariant(z, m)); broadcastMobHpVariant(z, m); respawned = true;
                    }
                }
            }
            if (respawned) continue;
            if (m.hp <= 0L || tickStatusAndMafuba(z, m, now, tickCounter)) continue;
            if (m.templateId == 20 || m.templateId == 95) continue;
            if (now < m.blindUntilMs || now < m.bindUntilMs || now < m.sleepUntilMs || now < m.socolaUntilMs || now < m.mafubaUntilMs) continue;

            DataMain.MobTemplateDef tpl = DataMain.MOBS.get(m.templateId);
            float patrolSpan = (tpl != null && tpl.wanderRange > 0) ? Math.min(MOB_PATROL_RANGE, tpl.wanderRange) : 0f;
            boolean aggressive = (m.variantId >= 1 && m.variantId <= 8) || dangerMap;
            double atkRange = aggressive ? 240.0 : 210.0;

            PlayerAccount target = null, targetPetMaster = null;
            if (m.aggroPlayerId != -1 && now < m.aggroUntilMs) {
                if (m.aggroPlayerId > 0) {
                    PlayerAccount cand = findPlayer(z, m.aggroPlayerId, true);
                    if (cand == null) { m.aggroPlayerId = -1; m.aggroUntilMs = 0L; }
                    else if (isInStandFightRange(z.mapId, m, cand.x, cand.y, patrolSpan, atkRange)) target = cand;
                } else {
                    PlayerAccount owner = findPetMaster(z, m.aggroPlayerId, now);
                    if (owner == null) { m.aggroPlayerId = -1; m.aggroUntilMs = 0L; }
                    else if (isInStandFightRange(z.mapId, m, owner.pet.x, owner.pet.y, patrolSpan, atkRange)) targetPetMaster = owner;
                }
            }
            if (target == null && targetPetMaster == null && aggressive) {
                double bestD = Double.MAX_VALUE;
                for (PlayerAccount p : z.players) {
                    if (p.hp > 0L && isInStandFightRange(z.mapId, m, p.x, p.y, patrolSpan, atkRange)) {
                        double d = Math.hypot(p.x - m.x, p.y - m.y);
                        if (d < bestD) { bestD = d; target = p; targetPetMaster = null; }
                    }
                    if (PetManager.isPetVisibleInWorld(p) && p.pet.hp > 0L && !PetNroParityHelper.isMasterInSoloMode(z, p, now)
                            && isInStandFightRange(z.mapId, m, p.pet.x, p.pet.y, patrolSpan, atkRange)) {
                        double dPet = Math.hypot(p.pet.x - m.x, p.pet.y - m.y);
                        if (dPet < bestD) { bestD = dPet; target = null; targetPetMaster = p; }
                    }
                }
            }
            if (target == null && targetPetMaster == null) continue;

            if (now - m.lastAttackMs >= 2500L) {
                if (targetPetMaster != null) { m.lastAttackMs = now; PetManager.applyMobHitToPet(z, targetPetMaster, m, computeBaseMobAtk(m, targetPetMaster, now), now); }
                else executeMobAttackOnPlayer(z, m, target, now);
            }
        }
    }

    private static boolean isInStandFightRange(int mapId, LiveMob m, float tx, float ty, float patrolSpan, double atkRange) {
        if (isInsideNpcSafeZone(mapId, tx)) return false;
        double dx = Math.max(0.0, Math.abs(tx - m.x) - patrolSpan);
        return Math.hypot(dx, ty - m.y) <= atkRange;
    }

    private static boolean tickStatusAndMafuba(ZoneInstance z, LiveMob m, long now, long tickCounter) {
        if (m.socolaUntilMs > 0L && now >= m.socolaUntilMs) { m.socolaUntilMs = 0L; m.socolaBonusPct = 0; if (m.mafubaUntilMs <= now) broadcastMobHpVariant(z, m); }
        if (m.mafubaUntilMs <= 0L) return false;
        if (now >= m.mafubaUntilMs) {
            m.mafubaUntilMs = 0L; m.mafubaTrueDmgPerSec = 0L; broadcastMobHpVariant(z, m);
            z.broadcast(80, out -> { out.writeByte(6); out.writeByte(1); out.writeInt(m.mobId); out.writeInt(0); });
        } else if (tickCounter % 4 == 0 && m.mafubaTrueDmgPerSec > 0L && m.templateId != 95) {
            PlayerAccount caster = findPlayer(z, m.mafubaCasterId, false);
            m.hp = Math.max(0L, m.hp - (m.templateId == 20 ? 1L : m.mafubaTrueDmgPerSec));
            if (m.hp <= 0L) {
                m.mafubaUntilMs = 0L; m.socolaUntilMs = 0L; m.aggroPlayerId = -1; m.aggroUntilMs = 0L;
                m.chaseMode = 0; m.chaseTargetId = 0; m.respawnAtMs = now + (m.templateId == 20 ? 3000L : 5000L);
                z.broadcast(92, out -> { out.writeByte(1); out.writeInt(m.mobId); });
                z.broadcast(80, out -> { out.writeByte(6); out.writeByte(1); out.writeInt(m.mobId); out.writeInt(0); });
                if (caster != null) { PlayerExpLevelManager.addPlayerExp(caster, Math.max(50L, m.level * 60L), CharmShopManager.isFieldMobForWisdom(m)); MobDropPickupManager.onMobKilled(z, caster, m); }
                return true;
            }
            broadcastMobHpVariant(z, m);
        }
        return false;
    }

    private static final long[] MOB_ATK_ANCHORS = {
        20L, 90L, 200L, 350L, 550L, 1_100L, 1_800L, 2_800L, 4_200L, 5_800L, 7_800L
    };

    public static long computeStandardMobAtk(int level) {
        if (level <= 1) return MOB_ATK_ANCHORS[0];
        if (level > 80) return 7_800L + (level - 80L) * 220L;
        return WorldConfig.interpolateCurve(level, WorldConfig.MOB_CURVE_LEVELS, MOB_ATK_ANCHORS);
    }

    static long computeBaseMobAtk(LiveMob m, PlayerAccount charmOwner, long now) {
        if (m == null) return MOB_ATK_ANCHORS[0];
        if (m.customAttack > 0L) return m.customAttack;
        long base = computeStandardMobAtk(m.level);
        if (m.variantId > 0 && FeatureFlags.ENABLE_CHARM_SHOP && CharmShopManager.hasCharm(charmOwner, CharmShopManager.CHARM_MAJESTIC, now)) return base;
        return m.variantId == 2 ? Math.round(base * 2.0) : (m.variantId == 1 ? Math.round(base * 1.5) : base);
    }

    static void executeMobAttackOnPlayer(ZoneInstance z, LiveMob m, PlayerAccount victim, long now) {
        if (SurvivalPkGuardHelper.isReviveImmune(victim, now)) return;
        m.lastAttackMs = now;
        if (victim.dodgePct > 0 && ThreadLocalRandom.current().nextInt(100) < victim.dodgePct) {
            z.broadcast(92, out -> { out.writeByte(4); out.writeInt(m.mobId); out.writeInt(victim.playerId); out.writeLong(0L); }); return;
        }
        long effDef = Math.max(0L, victim.defense) + ItemOptionDiversityHelper.getClanProximityDefBonus(z, victim);
        long rawDmg = Math.max(5L, computeBaseMobAtk(m, victim, now) - effDef);
        if (m.customAttack <= 0L && m.level - victim.level > 5) rawDmg *= 2L;
        if (FeatureFlags.ENABLE_CHARM_SHOP && CharmShopManager.hasCharm(victim, CharmShopManager.CHARM_TOUGH_SKIN, now)) rawDmg = Math.max(1L, rawDmg / 2L);
        int itemDrPct = victim.getItemDamageReductionPct(now);
        if (itemDrPct > 0) rawDmg = Math.max(1L, Math.round(rawDmg * (100 - itemDrPct) / 100.0));
        boolean shieldHeld = false, immortalSaved = false;
        if (now < victim.shieldUntilMs) {
            if (rawDmg > victim.maxHp) {
                victim.shieldUntilMs = 0L; final int vid = victim.playerId;
                z.broadcast(18, out -> { out.writeInt(vid); out.writeByte(16); out.writeByte(1); });
                PacketWriter.sendHudBuffTimers(victim);
                if (victim.conn != null) PacketWriter.sendToast(victim.conn, "Khiên năng lượng đã vỡ vì sát thương vượt quá 100% HP tối đa!");
            }
            rawDmg = 1L; shieldHeld = true;
        } else if (FeatureFlags.ENABLE_CHARM_SHOP && CharmShopManager.hasCharm(victim, CharmShopManager.CHARM_IMMORTAL, now) && victim.hp > 0L && rawDmg >= victim.hp) {
            rawDmg = Math.max(0L, victim.hp - 1L); immortalSaved = true;
        }
        final long dealt = rawDmg; boolean wasAlive = victim.hp > 0L; long prevMp = victim.mp;
        victim.hp = shieldHeld ? Math.max(1L, victim.hp - 1L) : (immortalSaved ? 1L : Math.max(0L, victim.hp - dealt));
        if (!shieldHeld) ItemOptionDiversityHelper.applyAbsorbDmgToKi(victim, dealt);
        if (victim.reflectPct > 0 && dealt > 1L && m.hp > 1L && m.templateId != 20 && m.templateId != 95) m.hp = Math.max(1L, m.hp - Math.max(1L, (dealt * victim.reflectPct) / 100L));
        z.broadcast(92, out -> { out.writeByte(4); out.writeInt(m.mobId); out.writeInt(victim.playerId); out.writeLong(dealt); });
        if ((immortalSaved || victim.mp != prevMp) && victim.conn != null) PacketWriter.sendHpMpUpdate(victim.conn, victim);
        if (wasAlive && victim.hp == 0L) MobZoneAiLoop.onMobKilledPlayer(z, m, victim);
    }

    private static void ensureSpawnAnchor(LiveMob m) {
        if (m.spawnX == 0f && m.spawnY == 0f && (m.x != 0f || m.y != 0f)) { m.spawnX = m.lastSyncX = m.x; m.spawnY = m.lastSyncY = m.y; }
    }

    private static void broadcastMobHpVariant(ZoneInstance z, LiveMob m) {
        byte safeVar = (m.variantId >= 0 && m.variantId <= 2) ? m.variantId : 0;
        z.broadcast(92, out -> { out.writeByte(2); out.writeInt(m.mobId); out.writeByte(safeVar); out.writeByte(m.level); out.writeLong(m.hp); out.writeLong(m.maxHp); });
    }

    private static PlayerAccount findPlayer(ZoneInstance z, int pid, boolean mustBeAlive) {
        for (PlayerAccount p : z.players) if (p.playerId == pid && (!mustBeAlive || p.hp > 0L)) return p; return null;
    }

    private static PlayerAccount findPetMaster(ZoneInstance z, int petActorId, long now) {
        int wanted = Math.abs(petActorId);
        for (PlayerAccount p : z.players) if (p.playerId == wanted && PetManager.isPetVisibleInWorld(p) && p.pet.hp > 0L && !PetNroParityHelper.isMasterInSoloMode(z, p, now)) return p; return null;
    }
}
