package tlr.server;

import com.esotericsoftware.kryonet.Connection;

import java.io.IOException;
import java.util.*;
import java.util.concurrent.*;

import static tlr.server.GameWorld.*;
import static tlr.server.CombatDamageEngine.*;

/**
 * Quản lý Rơi Đồ Khi Hạ Quái / Boss & Nhặt Vật Phẩm Dưới Đất.
 */
public final class MobDropPickupManager {
    private MobDropPickupManager() {}

    static void onMobKilled(ZoneInstance z, PlayerAccount killer, LiveMob m) {
        // Bonus kill EXP for Tinh Anh / Thủ Lĩnh / World Boss
        if (m.isWorldBoss) {
            PlayerExpLevelManager.addPlayerExp(killer, m.level * 15_000L);
            DataMain.MapDef md = DataMain.MAPS.get(z.mapId);
            PacketWriter.sendToast(killer.conn, "Chiến công hiển hách! Bạn đã hạ gục Boss " + (m.bossDisplayName != null ? m.bossDisplayName : "") + " tại " + (md != null ? md.name : "") + "!");
        } else if (m.variantId == 2) {
            PlayerExpLevelManager.addPlayerExp(killer, m.level * 1_800L);
        } else if (m.variantId == 1) {
            PlayerExpLevelManager.addPlayerExp(killer, m.level * 900L);
        }

        if (FeatureFlags.ENABLE_STORY_QUESTS) {
            QuestManager.onMobKilled(killer, m);
        }
        if (m.templateId == 20 || m.templateId == 95) return;

        DataMain.MapDef md = DataMain.MAPS.get(z.mapId);
        float dropX = m.x;
        // Drop onto the exact horizontal block right beneath the mob (upper ledge stays on upper ledge; flying mob drops onto highest block below!)
        float dropY = (md != null ? md.findSurfaceBelow(dropX, m.y) : m.y) + 22f;
        double dMult = DataMain.studioDropMultiplier;
        long now = System.currentTimeMillis();

        List<GroundDrop> spawned = new ArrayList<>();

        // 1. Gold drop (3x for Tinh Anh, 6x for Thủ Lĩnh, 25x for World Boss + #103 Linh hồn luyện tập +% Vàng!)
        long goldMult = m.isWorldBoss ? 25L : (m.variantId == 2 ? 6L : (m.variantId == 1 ? 3L : 1L));
        long baseGold = (180L + (long) m.level * 160L + ThreadLocalRandom.current().nextInt(140)) * goldMult;
        double soulGoldMult = 1.0 + Math.max(0, killer.bonusExpGoldPct) / 100.0;
        spawnDrop(z, spawned, baseGold >= 5000 ? 172 : 170, 1, Math.round(baseGold * dMult * soulGoldMult), dropX, dropY, killer.playerId, now);

        // 2. Active Quest Item drop (#180 Thịt heo rừng, #181 Lông vũ, #177 Vỏ ốc anh vũ)
        if (FeatureFlags.ENABLE_STORY_QUESTS) {
            int questItem = QuestManager.rollQuestItemDrop(killer, m);
            if (questItem > 0 && DataMain.ITEMS.containsKey(questItem)) {
                spawnDrop(z, spawned, questItem, 1, 0L, dropX - 30f, dropY, killer.playerId, now);
            }
        }

        // 3. Senzu / Upgrade Stone drops
        if (ThreadLocalRandom.current().nextInt(100) < Math.min(90, (int) (22 * dMult))) {
            int beanId = m.level >= 60 ? 196 : m.level >= 30 ? 195 : 193;
            spawnDrop(z, spawned, beanId, 1, 0L, dropX + 28f, dropY, killer.playerId, now);
        }
        if (FeatureFlags.ENABLE_FORGE) {
            int stoneChance = (int) Math.round((m.isWorldBoss ? 100 : m.variantId == 2 ? 65 : m.variantId == 1 ? 35 : 8) * dMult);
            if (ThreadLocalRandom.current().nextInt(100) < Math.min(100, stoneChance)) {
                int stoneId = (m.variantId >= 1 || m.isWorldBoss) ? 102 : 101; // Đá cực quang xanh or Mảnh đá
                spawnDrop(z, spawned, stoneId, 1, 0L, dropX + 52f, dropY, killer.playerId, now);
            }
        }

        // 4. Equipment / Crystal / Gem / Boss Signature drops
        if (m.isWorldBoss) {
            // Gem pile (#174) + Lucky Coin (#245) + 2 signature boss items
            spawnDrop(z, spawned, 174, Math.max(10, m.level / 2), 0L, dropX - 52f, dropY, killer.playerId, now);
            spawnDrop(z, spawned, 245, 2, 0L, dropX + 74f, dropY, killer.playerId, now);
            if (m.bossSpecialDrops != null && m.bossSpecialDrops.length > 0) {
                int s1 = m.bossSpecialDrops[ThreadLocalRandom.current().nextInt(m.bossSpecialDrops.length)];
                if (DataMain.ITEMS.containsKey(s1)) {
                    spawnDrop(z, spawned, s1, 1, 0L, dropX - 76f, dropY, killer.playerId, now);
                }
                if (m.bossSpecialDrops.length > 1 && ThreadLocalRandom.current().nextInt(100) < Math.min(100, (int) (45 * dMult))) {
                    int s2 = m.bossSpecialDrops[ThreadLocalRandom.current().nextInt(m.bossSpecialDrops.length)];
                    if (DataMain.ITEMS.containsKey(s2)) {
                        spawnDrop(z, spawned, s2, 1, 0L, dropX + 96f, dropY, killer.playerId, now);
                    }
                }
            }
        } else if (m.variantId >= 1) {
            if (FeatureFlags.ENABLE_FORGE) {
                int crystalPool[] = new int[]{117, 124, 131, 138, 145};
                if (ThreadLocalRandom.current().nextInt(100) < Math.min(100, (int) ((m.variantId == 2 ? 75 : 40) * dMult))) {
                    int cid = crystalPool[ThreadLocalRandom.current().nextInt(crystalPool.length)];
                    spawnDrop(z, spawned, cid, 1, 0L, dropX - 50f, dropY, killer.playerId, now);
                }
            }
            if (m.variantId == 2 && ThreadLocalRandom.current().nextInt(100) < Math.min(100, (int) (55 * dMult))) {
                spawnDrop(z, spawned, 174, 5, 0L, dropX + 76f, dropY, killer.playerId, now);
            }
            int gearId = rollClassEquipForLevel(killer.classId, m.level);
            if (gearId > 0 && ThreadLocalRandom.current().nextInt(100) < Math.min(100, (int) ((m.variantId == 2 ? 50 : 25) * dMult))) {
                spawnDrop(z, spawned, gearId, 1, 0L, dropX - 72f, dropY, killer.playerId, now);
            }
        } else if (ThreadLocalRandom.current().nextInt(100) < Math.min(80, (int) (5 * dMult))) {
            int gearId = rollClassEquipForLevel(killer.classId, m.level);
            if (gearId > 0) spawnDrop(z, spawned, gearId, 1, 0L, dropX - 48f, dropY, killer.playerId, now);
        }

        if (FeatureFlags.ENABLE_DOANH_TRAI) {
            DoanhTraiDungeon.onDungeonMobKilled(z, killer, m, spawned, now);
        }

        // Character-Bosses (m.isWorldBoss / abh) have no LiveMob aat in Client GameScreen.d(mobId),
        // so cmd=92 sub=5 is ignored on Client! Spawn ground drops directly via cmd=20 sub=0 so they appear immediately!
        if (m.isWorldBoss || z.findMob(m.mobId) == null) {
            for (GroundDrop d : spawned) {
                final GroundDrop dropRef = d;
                z.broadcast(20, out -> {
                    out.writeByte(0);
                    out.writeInt(dropRef.dropId);
                    out.writeInt(dropRef.templateId);
                    out.writeFloat(dropRef.x);
                    out.writeFloat(dropRef.y);
                    out.writeInt((int) Math.max(1000L, dropRef.expireAtMs - now));
                });
            }
        } else {
            z.broadcast(92, out -> {
                out.writeByte(5);
                out.writeInt(m.mobId);
                out.writeByte(spawned.size());
                for (GroundDrop d : spawned) {
                    out.writeInt(d.dropId);
                    out.writeInt(d.templateId);
                    out.writeFloat(d.x);
                    out.writeFloat(d.y);
                    out.writeInt((int) Math.max(1000L, d.expireAtMs - now));
                }
            });
        }
    }

    static void spawnDrop(ZoneInstance z, List<GroundDrop> list, int tplId, int qty, long goldAmt, float x, float y, int ownerId, long now) {
        GroundDrop d = new GroundDrop();
        d.dropId = NEXT_DROP_ID.getAndIncrement();
        d.templateId = tplId;
        d.quantity = Math.max(1, qty);
        d.goldAmount = goldAmt;
        d.x = x;
        d.y = y;
        d.ownerPlayerId = ownerId;
        d.createdAtMs = now;
        d.expireAtMs = now + 60_000L;
        z.drops.put(d.dropId, d);
        list.add(d);
    }

    private static int rollClassEquipForLevel(int classId, int mobLevel) {
        int targetTier = mobLevel >= 55 ? 50 : mobLevel >= 35 ? 30 : mobLevel >= 22 ? 20 : mobLevel >= 10 ? 10 : 0;
        List<Integer> matches = new ArrayList<>();
        for (DataMain.ItemTemplateDef it : DataMain.ITEMS.values()) {
            if (it.classId == classId && it.type >= 1 && it.type <= 4 && it.levelReq == targetTier) {
                matches.add(it.id);
            }
        }
        if (matches.isEmpty()) return -1;
        return matches.get(ThreadLocalRandom.current().nextInt(matches.size()));
    }

    public static void handlePickItem(PlayerAccount p, int itemMapId) {
        ZoneInstance z = getZone(p.mapId, p.zoneId);
        GroundDrop d = z.drops.get(itemMapId);
        if (d == null) return;

        long now = System.currentTimeMillis();
        // 30s đầu chỉ người kết liễu (ownerPlayerId) được nhặt; từ 30s..60s ai cũng nhặt được; sau 60s tự biến mất!
        if (d.ownerPlayerId > 0 && d.ownerPlayerId != p.playerId && (now - d.createdAtMs) < 30_000L) {
            long secLeft = Math.max(1L, (30_000L - (now - d.createdAtMs) + 999L) / 1000L);
            PacketWriter.sendToast(p.conn, "Vật phẩm của người khác! Chờ " + secLeft + "s nữa.");
            return;
        }

        if (d.goldAmount <= 0 && d.templateId != 174 && !p.canFitInBag(d.templateId)) {
            PacketWriter.sendToast(p.conn, "Hành trang đã đầy!");
            return;
        }

        if (!z.drops.remove(itemMapId, d)) return;

        z.broadcast(20, out -> {
            out.writeByte(2);
            out.writeInt(d.dropId);
            out.writeInt(p.playerId);
        });

        QuestManager.incrementDaily(p, 3, 1);

        if (d.goldAmount > 0) {
            p.gold += d.goldAmount;
            PacketWriter.sendCurrencies(p.conn, p);
            PacketWriter.sendToast(p.conn, "+" + d.goldAmount + " Vàng");
        } else if (d.templateId == 174) { // Ngọc!
            p.gem += d.quantity;
            PacketWriter.sendCurrencies(p.conn, p);
            PacketWriter.sendToast(p.conn, "+" + d.quantity + " Ngọc!");
        } else {
            DataMain.ItemTemplateDef tpl = DataMain.ITEMS.get(d.templateId);
            PlayerAccount.ItemInst inst = (tpl != null && (tpl.type >= 1 && tpl.type <= 6 || tpl.type == 17))
                ? PlayerAccount.createStandardEquipItem(d.templateId)
                : new PlayerAccount.ItemInst(d.templateId, d.quantity);
            int slot = p.addItemToBag(inst);
            if (slot >= 0) {
                PacketWriter.sendBagItems(p.conn, p);
                PacketWriter.sendItemShortcuts(p.conn, p);
                PacketWriter.sendToast(p.conn, "Nhặt được " + d.quantity + " " + (tpl != null ? tpl.name : "vật phẩm"));
                QuestManager.onQuestItemPicked(p, d.templateId);
            }
        }
        p.save();
    }
}
