package tlr.server;

import com.esotericsoftware.kryonet.Connection;

import java.io.IOException;
import java.util.*;
import java.util.concurrent.*;

import static tlr.server.GameWorld.*;
import static tlr.server.CombatDamageEngine.*;

/**
 * Vòng Lặp 250ms Toàn Khu Vực: Hồi Sinh Quái, AI Quái Đánh Người, Tự Hồi Phục & Tự Ăn Đậu.
 */
public final class MobZoneAiLoop {
    private MobZoneAiLoop() {}

    static void tickWorld() {
        long now = System.currentTimeMillis();
        tickCounter++;
        boolean fiveSecTick = (tickCounter % 20 == 0);
        if (FeatureFlags.ENABLE_DOANH_TRAI) {
            DoanhTraiDungeon.tick(now);
        }
        if (FeatureFlags.ENABLE_HUB_MAPS) {
            ClanHallInstanceManager.tick();
        }

        for (ZoneInstance z : ACTIVE_ZONES) {
            if (z == null || z.players.isEmpty()) continue;

            // 1. Respawn, Mafuba/Sôcôla, Chase, Safe Zone & Combat AI (cmd=92 sub=4/91)
            MobAiNroService.tickZoneMobs(z, now, tickCounter);

            // 2. Expire old ground drops
            if (!z.drops.isEmpty()) expireZoneDrops(z, now);

            // 3. Player buff expirations, Auto-Pick, Auto-Bean/Apple & regen
            for (PlayerAccount p : z.players) {
                if (p.conn == null || !p.conn.isConnected()) continue;
                EconomyFlightHelper.tickFlightKiDrain(p, now);

                // Auto-Pick Items (Tự nhặt vật phẩm: picks up eligible drops within 640px after 350ms landing grace!)
                tryAutoPickInZone(z, p, now);

                // Server-assisted Auto-Bean (Master & Disciple) + Auto-Apple (Stamina)
                if (p.hp > 0L) {
                    boolean needMasterBean = p.autoUseBean && (
                        (p.autoBeanHpPct > 0 && (p.hp * 100L) < (p.maxHp * p.autoBeanHpPct))
                        || (p.autoBeanMpPct > 0 && (p.mp * 100L) < (p.maxMp * p.autoBeanMpPct))
                    );
                    boolean needPetBean = FeatureFlags.ENABLE_PETS && p.petAutoBean && p.pet != null && p.pet.exists && p.pet.status < 3 && (
                        p.pet.hp <= 0L || p.pet.stamina <= 0
                        || (p.petBeanHpPct > 0 && (p.pet.hp * 100L) < (p.pet.maxHp * p.petBeanHpPct))
                        || (p.petBeanMpPct > 0 && (p.pet.mp * 100L) < (p.pet.maxMp * p.petBeanMpPct))
                    );
                    if (!p.isCrowdControlled(now) && (needMasterBean || needPetBean)
                            && now - p.lastServerAutoBeanMs >= MagicTreeManager.BEAN_COOLDOWN_MS
                            && now - p.lastBeanUseMs >= MagicTreeManager.BEAN_COOLDOWN_MS) {
                        for (int bi = 0; bi < p.bagItems.length; bi++) {
                            if (p.bagItems[bi] != null) {
                                DataMain.ItemTemplateDef bt = DataMain.ITEMS.get(p.bagItems[bi].templateId);
                                if (bt != null && bt.type == 14) {
                                    if (MagicTreeManager.tryUseSenzuBean(p, bi, true)) {
                                        p.lastServerAutoBeanMs = now;
                                    }
                                    break;
                                }
                            }
                        }
                    }
                    if (p.autoUseApple && !p.isCrowdControlled(now) && p.stamina <= 10 && now - p.lastServerAutoAppleMs >= 3000L) {
                        for (int bi = 0; bi < p.bagItems.length; bi++) {
                            if (p.bagItems[bi] != null) {
                                DataMain.ItemTemplateDef ft = DataMain.ITEMS.get(p.bagItems[bi].templateId);
                                if (ft != null && ft.type == 31) {
                                    p.lastServerAutoAppleMs = now;
                                    ItemUseManager.useConsumable(p, bi, 1);
                                    break;
                                }
                            }
                        }
                    }
                }

                boolean statsChanged = false;
                boolean itemBuffExpired = false;
                if (!p.itemBuffUntilMs.isEmpty()) {
                    for (Iterator<Map.Entry<Integer, Long>> it = p.itemBuffUntilMs.entrySet().iterator(); it.hasNext(); ) {
                        Map.Entry<Integer, Long> e = it.next();
                        if (now >= e.getValue()) {
                            it.remove();
                            statsChanged = true;
                            itemBuffExpired = true;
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
                if (p.socolaUntilMs > 0 && now >= p.socolaUntilMs) {
                    p.socolaUntilMs = 0L;
                    p.socolaBonusPct = 0;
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
                    // Authentic NRO: auto-stop as soon as BOTH HP & KI reach 100%; normal damage does NOT interrupt, ONLY CC or death!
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
                        if (p.hp >= p.maxHp && p.mp >= p.maxMp) {
                            cancelEnergyRecovery(p);
                        }
                    }
                }
                if (FeatureFlags.ENABLE_FORGE) {
                    TrainingArmorManager.tickOnlinePlayer(p, now);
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
                    if (itemBuffExpired && FeatureFlags.ENABLE_PETS && p.pet != null && p.pet.exists && p.conn != null) {
                        PetZoneSyncService.sendPetStatsOnly(p.conn, p);
                    }
                } else if (fiveSecTick && p.hp > 0 && (p.hpRegen > 0 || p.mpRegen > 0) && (p.hp < p.maxHp || p.mp < p.maxMp)) {
                    p.hp = Math.min(p.maxHp, p.hp + p.hpRegen);
                    p.mp = Math.min(p.maxMp, p.mp + p.mpRegen);
                    PacketWriter.sendHpMpUpdate(p.conn, p);
                }
                if (p.hp > 0 && (p.regen30sHpPct > 0 || p.regen30sKiPct > 0)) {
                    if (p.last30sRegenMs == 0L) {
                        p.last30sRegenMs = now;
                    } else if (now - p.last30sRegenMs >= 30_000L) {
                        p.last30sRegenMs = now;
                        long addHp = (p.regen30sHpPct > 0) ? Math.round(p.maxHp * p.regen30sHpPct / 100.0) : 0L;
                        long addMp = (p.regen30sKiPct > 0) ? Math.round(p.maxMp * p.regen30sKiPct / 100.0) : 0L;
                        long prevHp = p.hp;
                        long prevMp = p.mp;
                        p.hp = Math.min(p.maxHp, p.hp + addHp);
                        p.mp = Math.min(p.maxMp, p.mp + addMp);
                        if (p.hp != prevHp || p.mp != prevMp) {
                            PacketWriter.sendHpMpUpdate(p.conn, p);
                            PacketWriter.syncPlayerHpMpToZone(p);
                        }
                    }
                }
                if (PacketWriter.computeHudBuffSignature(p, now) != p.lastHudBuffSig) {
                    PacketWriter.sendHudBuffTimers(p);
                }
            }
        }
        for (ZoneInstance z : DROP_ACTIVE_ZONES) {
            if (z == null) continue;
            if (z.drops.isEmpty()) { z.syncDropActive(); continue; }
            if (z.players.isEmpty()) {
                expireZoneDrops(z, now);
            }
        }
    }

    static void onMobKilledPlayer(ZoneInstance z, LiveMob m, PlayerAccount victim) {
        m.aggroPlayerId = -1;
        m.aggroUntilMs = 0L;
        boolean hadSsj = victim.ssjLevel > 0;
        victim.ssjLevel = 0;
        victim.hp = 0L;
        XaydaSkillExecutor.clearMonkeyOnDeathIfActive(victim);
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
        PacketWriter.syncPlayerHpMpToZone(victim);
    }

    static void expireZoneDrops(ZoneInstance z, long now) {
        if (z == null) return;
        if (z.drops.isEmpty()) { z.syncDropActive(); return; }
        for (Map.Entry<Integer, GroundDrop> e : z.drops.entrySet()) {
            GroundDrop gd = e.getValue();
            if (gd == null) continue;
            if (FeatureFlags.ENABLE_BLACK_STAR_EVENT && BlackStarEventManager.isEventBallDrop(z.mapId, z.zoneId, gd.dropId)) continue;
            if (now >= gd.expireAtMs) {
                int did = e.getKey();
                z.drops.remove(did);
                z.broadcast(20, out -> { out.writeByte(1); out.writeInt(did); });
            }
        }
        z.syncDropActive();
    }

    static void tryAutoPickInZone(ZoneInstance z, PlayerAccount p, long now) {
        boolean hasMagnet = FeatureFlags.ENABLE_CHARM_SHOP && CharmShopManager.hasCharm(p, CharmShopManager.CHARM_MAGNET, now);
        if ((!p.autoPickItem && !hasMagnet) || p.hp <= 0L || z.drops.isEmpty()) return;
        if (FeatureFlags.ENABLE_SERVER_ANTI_SPAM && !PickupAntiSpamGuard.allowAutoPickTick(p.playerId, now)) return;
        for (GroundDrop gd : z.drops.values()) {
            if (gd == null || now - gd.createdAtMs < 350L) continue;
            if (FeatureFlags.ENABLE_BLACK_STAR_EVENT && BlackStarEventManager.isEventBallDrop(z.mapId, z.zoneId, gd.dropId)) continue;
            if (hasMagnet && gd.templateId >= 289 && gd.templateId <= 295) continue;
            boolean isOwned = (gd.ownerPlayerId > 0 && gd.ownerPlayerId == p.playerId);
            if (!isOwned && gd.ownerPlayerId > 0 && (now - gd.createdAtMs) < 30_000L) continue;
            if ((hasMagnet && isOwned) || (p.autoPickItem && Math.hypot(gd.x - p.x, gd.y - p.y) <= 640.0)) {
                if (gd.goldAmount > 0L || gd.templateId == 174 || p.canFitInBag(gd.templateId)) {
                    MobDropPickupManager.handleAutoPickItem(p, gd.dropId);
                    break;
                }
            }
        }
    }
}
