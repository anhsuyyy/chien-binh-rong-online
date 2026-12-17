package tlr.server;

import com.esotericsoftware.kryonet.Connection;

import java.io.IOException;
import java.util.*;
import java.util.concurrent.*;

import static tlr.server.GameWorld.*;
import static tlr.server.CombatDamageEngine.*;

/**
 * Quản lý Vào Thế Giới, Chuyển Cổng Waypoint, Đổi Khu Vực & Đồng Bộ Người Chơi Giữa 75 Bản Đồ.
 */
public final class MapTransferManager {
    private MapTransferManager() {}

    public static void enterGame(PlayerAccount p, boolean isCapsuleLanding) {
        Connection conn = p.conn;
        if (conn == null) return;
        long loginNow = System.currentTimeMillis();
        RankingTitleRewardManager.purgeExpiredItems(p, loginNow, false);
        // Ensure all temporary skill buffs are cleared on login, while resuming exact remaining ms of consumable item buffs!
        p.clearAllSkillBuffFieldsOnly();
        p.resumeItemBuffTimersOnLogin(loginNow);
        p.syncSkillsWithConfig();
        if (FeatureFlags.ENABLE_FORGE && ForgeSystem.sanitizeAllPlayerForgeItems(p)) p.save();
        p.recalcStats(false);
        if (p.hp <= 0) p.hp = p.maxHp;

        if (!DataMain.MAPS.containsKey(p.mapId)) {
            p.mapId = WorldConfig.homeMapForClass(p.classId);
            p.x = WorldConfig.homeSpawnXForClass(p.classId);
            p.y = WorldConfig.homeSpawnYForClass(p.classId);
        }
        if (WorldRegions.isDoanhTraiMap(p.mapId)) {
            DoanhTraiDungeon.Instance inst = FeatureFlags.ENABLE_DOANH_TRAI ? DoanhTraiDungeon.findReconnectableInstance(p) : null;
            if (inst == null) {
                p.mapId = DoanhTraiDungeon.ENTRY_NPC_MAP_ID;
                p.zoneId = pickZoneForMapChange(p.mapId);
                p.x = DoanhTraiDungeon.EXIT_X;
                DataMain.MapDef exitMd = DataMain.MAPS.get(p.mapId);
                p.y = exitMd != null ? (exitMd.findGroundY(p.x) + 68f) : 360f;
                p.doanhTraiInstanceId = -1;
            } else {
                p.zoneId = inst.id;
                p.doanhTraiInstanceId = inst.id;
            }
        }
        if (WorldRegions.isClanHallMap(p.mapId)) {
            ClanHallInstanceManager.resolveReconnect(p);
        }
        if (!FeatureFlags.ENABLE_ENDGAME_EXPANSION_REGIONS && WorldRegions.isEndgameExpansionMap(p.mapId)) {
            DataMain.MapDef kakarot = DataMain.MAPS.get(13);
            p.mapId = 13;
            p.zoneId = 0;
            p.x = 2500f;
            p.y = (kakarot != null ? kakarot.findGroundY(2500f) : 493f) + 68f;
        }
        if (WorldRegions.isBlackStarMap(p.mapId)) {
            p.mapId = BlackStarMapNpcHelper.returnMapFor(p);
            p.zoneId = pickZoneForMapChange(p.mapId);
            p.x = BlackStarMapNpcHelper.RETURN_X;
            p.y = BlackStarMapNpcHelper.RETURN_Y;
            p.pkType = 0;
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
        if (FeatureFlags.ENABLE_STORY_QUESTS) {
            QuestManager.syncLegacyHighLevelQuestIfUntouched(p);
        }
        PacketWriter.sendMainQuest(conn, p);
        if (FeatureFlags.ENABLE_STORY_QUESTS) {
            PacketWriter.sendDailyQuests(conn, p);
        }
        PacketWriter.sendSettings(conn, p);
        if (FeatureFlags.ENABLE_PETS) {
            PetManager.sendPetFullInfo(conn, p);
        }

        joinZoneAndSendMap(p, p.mapId, p.zoneId, p.x, p.y, isCapsuleLanding);
        if (FeatureFlags.ENABLE_SOCIAL_FRIENDS_PM) {
            FriendSocialManager.onPlayerOnline(p);
        }
        if (FeatureFlags.ENABLE_CLAN_SYSTEM) {
            ClanManager.onPlayerOnline(p);
        }
        if (FeatureFlags.ENABLE_IN_GAME_RANKINGS) InGameRankingManager.sendCategories(p);
        if (FeatureFlags.ENABLE_MAILBOX) MailboxManager.sendInboxAndSent(p);
        if (FeatureFlags.ENABLE_WELFARE) WelfareManager.onPlayerOnline(p);
        if (FeatureFlags.ENABLE_PASSWORD2) Password2Manager.onPlayerOnline(p);
    }

    /** Authentic NRO MapService.getMapCanJoin: join the FIRST zone that is not full (instead of keeping the current zone number). */
    public static final int MAP_CHANGE_ZONE_CAPACITY = 15;

    public static byte pickZoneForMapChange(int mapId) {
        int maxZ = getMaxZones(mapId);
        if (maxZ <= 0) return 0;
        for (int zi = 0; zi < maxZ; zi++) {
            if (getZone(mapId, zi).players.size() < MAP_CHANGE_ZONE_CAPACITY) {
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
        if (p.isCrowdControlled(now)) return false;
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
        int nextZone = WorldRegions.isDoanhTraiMap(w.toMapId) ? p.zoneId : pickZoneForMapChange(w.toMapId);
        joinZoneAndSendMap(p, w.toMapId, nextZone, w.destX, w.destY, false);
        return true;
    }

    public static void joinZoneAndSendMap(PlayerAccount p, int targetMapId, int targetZoneId, float spawnX, float spawnY, boolean capsuleLanding) {
        p.shipMenu = null;
        final int prevMapId = p.mapId;
        removeFromCurrentZone(p, (byte) (capsuleLanding ? 1 : 0));

        DataMain.MapDef md = DataMain.MAPS.get(targetMapId);
        if (md == null) return;
        final boolean wasCold = WorldRegions.isColdMap(prevMapId);
        final boolean nowCold = WorldRegions.isColdMap(targetMapId);
        final boolean wasBlackStar = WorldRegions.isBlackStarMap(prevMapId);
        final boolean nowBlackStar = WorldRegions.isBlackStarMap(targetMapId);
        final int visId = md.visualMapId > 0 ? md.visualMapId : md.id;
        p.mapId = targetMapId;
        p.zoneId = WorldRegions.isNoZonePrivateMap(targetMapId)
            ? Math.max(0, targetZoneId)
            : Math.max(0, Math.min(getMaxZones(targetMapId) - 1, targetZoneId));
        if (FeatureFlags.ENABLE_BLACK_STAR_EVENT) {
            if (nowBlackStar) {
                if (!BlackStarEventManager.isPlayerHoldingBall(p.playerId)) p.pkType = 2;
            } else if (wasBlackStar) {
                p.pkType = 0;
            }
        }
        boolean resetSafeMapPk = false;
        if (!nowBlackStar && SurvivalPkGuardHelper.isPkSafeMap(targetMapId) && p.pkType != 0
                && !(FeatureFlags.ENABLE_PVP_DUEL && PlayerPvpDuelManager.isInActiveDuel(p.playerId))
                && !(FeatureFlags.ENABLE_BLACK_STAR_EVENT && BlackStarEventManager.isPlayerHoldingBall(p.playerId))) {
            p.pkType = 0;
            resetSafeMapPk = true;
        }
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
        long mapJoinNow = System.currentTimeMillis();
        MobAiNroService.refreshZoneOnPlayerEnter(z, mapJoinNow);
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
            out.writeByte(WorldRegions.isNoZonePrivateMap(p.mapId) ? -1 : z.zoneId);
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
                float sx = (m.spawnX > 0f || m.spawnY > 0f) ? m.spawnX : m.x;
                float sy = (m.spawnX > 0f || m.spawnY > 0f) ? m.spawnY : m.y;
                out.writeInt(m.mobId);
                out.writeInt(m.templateId);
                out.writeFloat(sx);
                out.writeFloat(sy);
                out.writeByte(m.variantId); // CRITICAL: byte #1 = variantId (0), NEVER level!
                out.writeByte(m.level);     // CRITICAL: byte #2 = mobLevel (Lv1..)!
                out.writeLong(m.hp);
                out.writeLong(m.maxHp);
            }

            Collection<GroundDrop> drops = z.drops.values();
            out.writeByte(Math.min(120, drops.size()));
            int dc = 0;
            for (GroundDrop d : drops) {
                if (dc++ >= 120) break;
                out.writeInt(d.dropId);
                out.writeInt(d.templateId);
                out.writeFloat(d.x);
                out.writeFloat(d.y);
                out.writeInt(MobDropPickupManager.encodeDropTimeWithTier(d, mapJoinNow));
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
        if (FeatureFlags.ENABLE_WORLD_BOSSES || FeatureFlags.ENABLE_PRIVATE_DUEL_BOSS || FeatureFlags.ENABLE_DOANH_TRAI) {
            BossAiManager.syncBossesOnJoinZone(conn, z);
        }
        if (FeatureFlags.ENABLE_PETS) {
            PetManager.sendExistingPetsToJoiningPlayer(conn, z, p);
        }
        z.players.addIfAbsent(p);
        MobAiNroService.sendActiveChaseStatesToPlayer(z, p);
        z.broadcastExcept(p.playerId, 25, out -> PacketWriter.writePlayerDataDivery(out, p, false, (byte) (capsuleLanding ? 1 : 0)));
        if (FeatureFlags.ENABLE_CLAN_SYSTEM) {
            ClanManager.syncZoneClanBadgesOnJoin(p, z);
        }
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
        if (FeatureFlags.ENABLE_BLACK_STAR_EVENT) {
            BlackStarEventManager.syncZoneHolderOnJoin(conn, p.mapId, p.zoneId);
            if (nowBlackStar || wasBlackStar) {
                BlackStarEventManager.syncPkToPlayerAndZone(z, p, p.pkType);
            }
        }
        if (resetSafeMapPk) {
            PacketWriter.send(conn, 79, out -> { out.writeByte(3); out.writeInt(p.playerId); out.writeByte((byte) 0); });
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
                        PacketWriter.sendToast(conn, "Trang bị chống lạnh đang giúp bạn miễn nhiễm cái lạnh của Hành tinh Cold!");
                    } else {
                        PacketWriter.sendToast(conn, "Bạn đã đến Hành tinh Cold! HP và Sức đánh bị giảm 50% vì quá lạnh (mặc Cải trang bậc 2+ hoặc Áo khoác mùa đông để chống lạnh).");
                    }
                } else if (!nowCold && wasCold && !p.hasColdResistCostume()) {
                    PacketWriter.sendToast(conn, "Bạn đã rời Hành tinh Cold! HP và Sức đánh đã trở lại bình thường.");
                }
            }
        }
    }

    public static void sendMagicTreeInfo(Connection conn, PlayerAccount p, int npcTemplateId) {
        MagicTreeManager.sendMagicTreeInfo(conn, p, npcTemplateId);
    }

    public static void removeFromCurrentZone(PlayerAccount p, byte exitType) {
        if (p == null) return;
        p.pendingPetChangeConfirm = false; p.pendingBagExpandMenu = false; PetGearDropShopHelper.clearMenuSession(p.playerId);
        if (FeatureFlags.ENABLE_COSTUME_SOUL) CostumeSoulManager.clearSession(p.playerId);
        if (FeatureFlags.ENABLE_PLAYER_TRADE) {
            PlayerTradeManager.onPlayerChangeZoneOrMap(p);
        }
        if (FeatureFlags.ENABLE_SHENRON) {
            DragonShenronManager.onPlayerLeaveMapOrDisconnect(p);
        }
        if (FeatureFlags.ENABLE_BLACK_STAR_EVENT) {
            BlackStarEventManager.onPlayerLeaveOrDisconnect(p);
        }
        if (FeatureFlags.ENABLE_PRIVATE_DUEL_BOSS) {
            PrivateDuelBossManager.despawnByOwner(p.playerId);
        }
        if (FeatureFlags.ENABLE_PVP_DUEL) {
            PlayerPvpDuelManager.onPlayerLeaveOrDisconnect(p);
        }
        if (FeatureFlags.ENABLE_MARTIAL_ARTS_ARENA) {
            MartialArtsArenaManager.onPlayerLeaveOrDisconnect(p);
        }
        if (p.holdingTroiUntilMs > 0L) {
            releaseCasterTroi(p);
        }
        if (p.energyRecovUntilMs > 0L) {
            cancelEnergyRecovery(p);
        }
        ZoneInstance cur = p.currentZone;
        if (cur != null && cur.players.remove(p)) {
            onRemovedFromZone(cur, p, exitType);
            if (exitType != 0) return;
        }
        for (ZoneInstance z : ACTIVE_ZONES) {
            if (z != null && z.players.remove(p)) {
                onRemovedFromZone(z, p, exitType);
            }
        }
    }

    private static void onRemovedFromZone(ZoneInstance z, PlayerAccount p, byte exitType) {
        if (p.currentZone == z) p.currentZone = null;
        releaseTroiOnTarget(z, (byte) 1, p.playerId);
        p.bindUntilMs = 0L;
        p.sleepUntilMs = 0L;
        p.blindUntilMs = 0L;
        p.socolaUntilMs = 0L;
        p.socolaBonusPct = 0;
        p.clientStunLocked = false;
        p.chargingBigSkillUntilMs = 0L;
        p.skillLockUntilMs = 0L;
        if (FeatureFlags.ENABLE_PETS) {
            if (p.pet != null) {
                ++p.pet.pendingFusionSeq;
                p.pet.pendingFusion = false;
            }
            PetManager.despawnPetFromZone(z, p, exitType);
        }
        z.broadcastExcept(p.playerId, 51, out -> {
            out.writeInt(p.playerId);
            out.writeByte(exitType);
        });
        if (WorldRegions.isClanHallMap(z.mapId) && z.players.isEmpty() && z.drops.isEmpty()) {
            GameWorld.removePrivateZone(z.mapId, z.zoneId);
        }
    }

    /** Switches player to a Boss-free zone on the same map when [Né Boss] triggers on Client! */
    public static void handleAvoidBossEscape(PlayerAccount p) {
        if (p == null || p.conn == null || !p.conn.isConnected() || p.hp <= 0L) return;
        if (WorldRegions.isNoZonePrivateMap(p.mapId)) return;
        long now = System.currentTimeMillis();
        if (p.isCrowdControlled(now)) return;
        if (now - p.lastMapChangeMs < 1500L) return;
        if (!BossAiManager.hasAnyBossInZone(p.mapId, p.zoneId)) return;

        int maxZ = getMaxZones(p.mapId);
        for (int offset = 1; offset < maxZ; offset++) {
            byte candZone = (byte) ((p.zoneId + offset) % maxZ);
            if (!BossAiManager.hasAnyBossInZone(p.mapId, candZone)
                    && getZone(p.mapId, candZone).players.size() < MAP_CHANGE_ZONE_CAPACITY) {
                joinZoneAndSendMap(p, p.mapId, candZone, p.x, p.y, false);
                PacketWriter.sendToast(p.conn, "Né Boss: Đã tự động đổi sang Khu " + candZone + " an toàn!");
                return;
            }
        }
    }
}
