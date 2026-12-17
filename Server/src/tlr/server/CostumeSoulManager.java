package tlr.server;

import com.badlogic.gdx.utils.JsonValue;

import java.io.*;
import java.util.*;
import java.util.concurrent.*;

/**
 * Hệ thống Linh Hồn Cải Trang (#176 Nhân vật, #458 Đệ tử, #457 Đá linh hồn) tại Quốc Vương Namek (#8 Đảo Guru):
 *  - Ghép tối đa 10 cải trang vĩnh viễn khác nhau (100% thành công), mỗi món kế thừa 10% chỉ số gốc (Half-Up, min 1).
 *  - Không kế thừa Kháng lạnh và không đổi ngoại hình nhân vật; hỗ trợ Gỡ trả nguyên gốc với phí 20 Ngọc.
 */
public final class CostumeSoulManager {
    public static final int ITEM_MASTER_SOUL = 176, ITEM_PET_SOUL = 458, ITEM_SOUL_STONE = 457;
    public static final int SLOT_COSTUME_SOUL = 8, MAX_EMBEDDED_COSTUMES = 10, NPC_GURU_MAP_ID = 4;
    public static final int SOUL_SHOP_GEM_PRICE = 300, UNSOCKET_GEM_FEE = 20;
    public static final long GOLD_COST_PER_ORDINAL = 1_000_000L;
    public static final int CMD_MASTER_SOUL = 35, CMD_PET_SOUL = 112;

    private static final class TabSession {
        int soulSlot = -1, costumeSlot = -1;
        PlayerAccount.ItemInst soulRef, costumeRef;
    }

    private static final Map<Integer, TabSession> MASTER_SESSIONS = new ConcurrentHashMap<>();
    private static final Map<Integer, TabSession> PET_SESSIONS = new ConcurrentHashMap<>();

    private CostumeSoulManager() {}

    public static boolean isMasterCostumeSoul(PlayerAccount.ItemInst item) { return item != null && item.templateId == ITEM_MASTER_SOUL; }
    public static boolean isPetCostumeSoul(PlayerAccount.ItemInst item) { return item != null && item.templateId == ITEM_PET_SOUL; }
    public static boolean isCostumeSoulId(int templateId) { return templateId == ITEM_MASTER_SOUL || templateId == ITEM_PET_SOUL; }

    public static boolean rejectIfHasEmbeddedCostumes(PlayerAccount p, PlayerAccount.ItemInst item, String action) {
        if (item == null || !isCostumeSoulId(item.templateId)
                || item.embeddedCostumes == null || item.embeddedCostumes.isEmpty()) return false;
        if (p != null) {
            PacketWriter.sendToast(p.conn, "Linh hồn cải trang đang chứa " + item.embeddedCostumes.size()
                + " cải trang! Hãy đến Đảo Guru gỡ hết cải trang trước khi " + action + ".");
        }
        return true;
    }

    private static final int[] SCALABLE_OPT_IDS = {
        11, 12, 13, 14, 15, 18, 23, 24, 25, 28, 41, 42, 43, 44, 49, 50,
        83, 85, 88, 89, 117, 118, 119, 120, 121, 122, 123, 128, 129, 130
    };

    public static List<PlayerAccount.ItemOpt> buildScaledOptions(PlayerAccount.ItemInst rawCostume) {
        if (rawCostume == null || rawCostume.options == null || rawCostume.options.isEmpty()) return Collections.emptyList();
        List<PlayerAccount.ItemOpt> out = new ArrayList<>(rawCostume.options.size());
        for (PlayerAccount.ItemOpt op : rawCostume.options) {
            if (op == null || op.param <= 0 || Arrays.binarySearch(SCALABLE_OPT_IDS, op.id) < 0) continue;
            out.add(new PlayerAccount.ItemOpt(op.id, (int) Math.max(1L, ((long) op.param + 5L) / 10L)));
        }
        return out;
    }

    public static PlayerAccount.ItemInst buildScaledWireView(PlayerAccount.ItemInst rawCostume) {
        if (rawCostume == null || rawCostume.templateId <= 0 || !DataMain.ITEMS.containsKey(rawCostume.templateId)) return null;
        PlayerAccount.ItemInst view = new PlayerAccount.ItemInst(rawCostume.templateId, 1);
        view.expireMs = -1L; // Tránh Client atq hiển thị 1970 khi agh.g != -1L
        view.locked = rawCostume.locked;
        view.options.addAll(buildScaledOptions(rawCostume));
        return view;
    }

    public static void writeEmbeddedCostumesWire(DataOutputStream out, PlayerAccount.ItemInst item) throws IOException {
        if (!FeatureFlags.ENABLE_COSTUME_SOUL || item == null || item.embeddedCostumes == null || item.embeddedCostumes.isEmpty()) {
            out.writeByte(0);
            return;
        }
        List<PlayerAccount.ItemInst> views = collectScaledViews(item);
        out.writeByte(views.size());
        for (PlayerAccount.ItemInst view : views) PacketWriter.writeItem(out, view);
    }

    private static List<PlayerAccount.ItemInst> collectScaledViews(PlayerAccount.ItemInst soul) {
        if (soul == null || soul.embeddedCostumes == null || soul.embeddedCostumes.isEmpty()) return Collections.emptyList();
        List<PlayerAccount.ItemInst> views = new ArrayList<>(Math.min(MAX_EMBEDDED_COSTUMES, soul.embeddedCostumes.size()));
        for (PlayerAccount.ItemInst sub : soul.embeddedCostumes) {
            PlayerAccount.ItemInst view = buildScaledWireView(sub);
            if (view != null) {
                views.add(view);
                if (views.size() >= MAX_EMBEDDED_COSTUMES) break;
            }
        }
        return views;
    }

    public static void appendEmbeddedJson(StringBuilder sb, PlayerAccount.ItemInst it) {
        if (it == null || it.embeddedCostumes == null || it.embeddedCostumes.isEmpty()) return;
        List<PlayerAccount.ItemInst> valid = new ArrayList<>(Math.min(MAX_EMBEDDED_COSTUMES, it.embeddedCostumes.size()));
        for (PlayerAccount.ItemInst sub : it.embeddedCostumes) {
            if (sub != null && sub.templateId > 0) {
                valid.add(sub);
                if (valid.size() >= MAX_EMBEDDED_COSTUMES) break;
            }
        }
        if (valid.isEmpty()) return;
        sb.append(",\"embeddedCostumes\":[");
        for (int i = 0; i < valid.size(); i++) {
            if (i > 0) sb.append(',');
            PlayerAccount.ItemInst sub = valid.get(i);
            sb.append("{\"id\":").append(sub.templateId).append(",\"q\":").append(Math.max(1, sub.quantity));
            if (sub.expireMs != -1L) sb.append(",\"exp\":").append(sub.expireMs);
            if (sub.locked) sb.append(",\"locked\":true");
            sb.append(",\"opts\":[");
            boolean firstOpt = true;
            for (PlayerAccount.ItemOpt op : sub.options) {
                if (op == null) continue;
                if (!firstOpt) sb.append(',');
                firstOpt = false;
                sb.append('[').append(op.id).append(',').append(op.param).append(']');
            }
            sb.append("]}");
        }
        sb.append(']');
    }

    public static void readEmbeddedJson(JsonValue itemVal, PlayerAccount.ItemInst it) {
        if (itemVal == null || it == null) return;
        JsonValue arr = itemVal.get("embeddedCostumes");
        if (arr == null) return;
        List<PlayerAccount.ItemInst> list = new CopyOnWriteArrayList<>();
        for (JsonValue v = arr.child; v != null && list.size() < MAX_EMBEDDED_COSTUMES; v = v.next) {
            int tid = v.getInt("id", -1);
            if (tid <= 0) continue;
            PlayerAccount.ItemInst sub = new PlayerAccount.ItemInst(tid, Math.max(1, v.getInt("q", 1)));
            sub.expireMs = v.getLong("exp", -1L);
            sub.locked = v.getBoolean("locked", false);
            JsonValue opts = v.get("opts");
            if (opts != null) {
                for (JsonValue o = opts.child; o != null; o = o.next) {
                    if (o.size >= 2) sub.options.add(new PlayerAccount.ItemOpt(o.get(0).asInt(), o.get(1).asInt()));
                }
            }
            if (sub.options.isEmpty()) sub.options.addAll(PlayerAccount.createStandardEquipItem(tid).options);
            else ExtendedEquipManager.normalizeLegacyEquipStats(sub);
            list.add(sub);
        }
        if (!list.isEmpty()) it.embeddedCostumes = list;
    }

    public static void accumulateEmbeddedBonus(PlayerAccount.ItemInst soul, PlayerAccount.EquipBonus eb) {
        if (!FeatureFlags.ENABLE_COSTUME_SOUL || soul == null || eb == null
                || !isCostumeSoulId(soul.templateId) || soul.embeddedCostumes == null || soul.embeddedCostumes.isEmpty()) {
            return;
        }
        for (PlayerAccount.ItemInst sub : soul.embeddedCostumes) {
            if (sub != null) PlayerAccount.applyOptionListToEquipBonus(buildScaledOptions(sub), false, eb);
        }
    }

    public static void openPanel(PlayerAccount p) {
        if (!FeatureFlags.ENABLE_COSTUME_SOUL || p == null) return;
        if (p.mapId != NPC_GURU_MAP_ID) {
            PacketWriter.sendToast(p.conn, "Hãy đến Đảo Guru gặp Quốc Vương Namek để ghép Linh hồn cải trang!");
            return;
        }
        clearSession(p.playerId);
        PacketWriter.sendBagItems(p.conn, p);
        PacketWriter.send(p.conn, CMD_MASTER_SOUL, out -> out.writeByte(2));
        synchronized (p) {
            sendTabState(p, CMD_MASTER_SOUL, sessionFor(CMD_MASTER_SOUL, p.playerId));
            sendTabState(p, CMD_PET_SOUL, sessionFor(CMD_PET_SOUL, p.playerId));
        }
    }

    public static void clearSession(int playerId) {
        MASTER_SESSIONS.remove(playerId);
        PET_SESSIONS.remove(playerId);
    }

    private static TabSession sessionFor(int cmd, int playerId) {
        return (cmd == CMD_PET_SOUL ? PET_SESSIONS : MASTER_SESSIONS).computeIfAbsent(playerId, k -> new TabSession());
    }

    public static void handlePacket(PlayerAccount p, int cmd, DataInputStream in) throws IOException {
        if (!FeatureFlags.ENABLE_COSTUME_SOUL || p == null || !p.hasCharacter || in == null) return;
        if (cmd != CMD_MASTER_SOUL && cmd != CMD_PET_SOUL) return;
        byte sub = in.readByte();
        int arg = (sub == 0 || sub == 1 || sub == 3) ? in.readInt() : 0;
        if (PlayerTradeManager.rejectIfTrading(p)) return;
        if (p.mapId != NPC_GURU_MAP_ID) {
            clearSession(p.playerId);
            PacketWriter.sendToast(p.conn, "Hãy đến Đảo Guru gặp Quốc Vương Namek để ghép Linh hồn cải trang!");
            return;
        }
        switch (sub) {
            case 0: handleSelectSlot(p, cmd, arg); break;
            case 1: handleClearSlot(p, cmd, arg); break;
            case 2: if (!Password2Manager.rejectIfLocked(p, "ghép linh hồn cải trang")) handleMerge(p, cmd); break;
            case 3: if (!Password2Manager.rejectIfLocked(p, "gỡ linh hồn cải trang")) handleUnsocket(p, cmd, arg); break;
        }
    }

    private static void handleSelectSlot(PlayerAccount p, int cmd, int bagIdx) {
        boolean isPet = (cmd == CMD_PET_SOUL);
        int expectedSoulId = isPet ? ITEM_PET_SOUL : ITEM_MASTER_SOUL;
        int wrongSoulId = isPet ? ITEM_MASTER_SOUL : ITEM_PET_SOUL;
        synchronized (p) {
            TabSession s = sessionFor(cmd, p.playerId);
            if (bagIdx < 0 || bagIdx >= p.bagItems.length || p.bagItems[bagIdx] == null) { sendTabState(p, cmd, s); return; }
            PlayerAccount.ItemInst it = p.bagItems[bagIdx];
            DataMain.ItemTemplateDef tpl = DataMain.ITEMS.get(it.templateId);
            if (tpl == null) return;
            if (it.templateId == expectedSoulId) {
                s.soulSlot = bagIdx;
                s.soulRef = it;
            } else if (it.templateId == wrongSoulId) {
                PacketWriter.sendToast(p.conn, isPet
                    ? "Linh hồn cải trang thường chỉ dùng cho Nhân vật! Hãy chuyển sang tab Cải trang."
                    : "Linh hồn cải trang đệ tử chỉ dùng cho Đệ tử! Hãy chuyển sang tab Cải trang đệ tử.");
                return;
            } else if (tpl.type == 6) {
                if (it.expireMs > 0L) { PacketWriter.sendToast(p.conn, "Chỉ ghép được cải trang vĩnh viễn!"); return; }
                if (it.options.isEmpty()) it.options.addAll(PlayerAccount.createStandardEquipItem(it.templateId).options);
                s.costumeSlot = bagIdx;
                s.costumeRef = it;
            } else {
                PacketWriter.sendToast(p.conn, isPet
                    ? "Hãy chọn Linh hồn cải trang đệ tử (#458) hoặc Cải trang vĩnh viễn!"
                    : "Hãy chọn Linh hồn cải trang (#176) hoặc Cải trang vĩnh viễn!");
                return;
            }
            sendTabState(p, cmd, s);
        }
    }

    private static void handleClearSlot(PlayerAccount p, int cmd, int tplId) {
        int expectedSoulId = (cmd == CMD_PET_SOUL) ? ITEM_PET_SOUL : ITEM_MASTER_SOUL;
        synchronized (p) {
            TabSession s = sessionFor(cmd, p.playerId);
            if (tplId == expectedSoulId) { s.soulSlot = -1; s.soulRef = null; }
            else { s.costumeSlot = -1; s.costumeRef = null; }
            sendTabState(p, cmd, s);
        }
    }

    private static void handleMerge(PlayerAccount p, int cmd) {
        int expectedSoulId = (cmd == CMD_PET_SOUL) ? ITEM_PET_SOUL : ITEM_MASTER_SOUL;
        synchronized (p) {
            TabSession s = sessionFor(cmd, p.playerId);
            validateSessionRefs(p, expectedSoulId, s);
            if (s.soulRef == null) { PacketWriter.sendToast(p.conn, "Hãy đặt Linh hồn cải trang vào ô bên phải!"); sendTabState(p, cmd, s); return; }
            if (s.costumeRef == null || s.soulSlot == s.costumeSlot) {
                PacketWriter.sendToast(p.conn, "Hãy đặt cải trang vĩnh viễn muốn ghép vào ô bên trái!");
                sendTabState(p, cmd, s);
                return;
            }
            PlayerAccount.ItemInst soul = s.soulRef, costume = s.costumeRef;
            DataMain.ItemTemplateDef cTpl = DataMain.ITEMS.get(costume.templateId);
            if (cTpl == null || cTpl.type != 6 || costume.expireMs > 0L) { PacketWriter.sendToast(p.conn, "Chỉ ghép được cải trang vĩnh viễn!"); return; }
            if (soul.embeddedCostumes == null) soul.embeddedCostumes = new CopyOnWriteArrayList<>();
            if (soul.embeddedCostumes.size() >= MAX_EMBEDDED_COSTUMES) { PacketWriter.sendToast(p.conn, "Linh hồn cải trang đã đạt tối đa 10/10 cải trang!"); return; }
            for (PlayerAccount.ItemInst ex : soul.embeddedCostumes) {
                if (ex != null && ex.templateId == costume.templateId) {
                    PacketWriter.sendToast(p.conn, "Cải trang này đã trú ngụ trong Linh hồn rồi! Hãy chọn mẫu cải trang khác.");
                    return;
                }
            }
            int ordinal = soul.embeddedCostumes.size() + 1;
            long goldCost = ordinal * GOLD_COST_PER_ORDINAL;
            if (p.gold < goldCost) { PacketWriter.sendToast(p.conn, "Không đủ " + String.format("%,d", goldCost) + " Vàng!"); return; }
            if (ForgeConfig.countItem(p, ITEM_SOUL_STONE) < ordinal) { PacketWriter.sendToast(p.conn, "Cần đủ " + ordinal + " viên Đá linh hồn!"); return; }
            if (costume.options.isEmpty()) costume.options.addAll(PlayerAccount.createStandardEquipItem(costume.templateId).options);
            p.gold -= goldCost;
            if (!ForgeConfig.consumeItem(p, ITEM_SOUL_STONE, ordinal)) { p.gold += goldCost; return; }
            if (costume.quantity > 1) {
                costume.quantity--;
                PlayerAccount.ItemInst single = costume.copy();
                single.quantity = 1;
                soul.embeddedCostumes.add(single);
            } else {
                p.bagItems[s.costumeSlot] = null;
                soul.embeddedCostumes.add(costume);
            }
            s.costumeSlot = -1; s.costumeRef = null;
            int otherCmd = (cmd == CMD_PET_SOUL) ? CMD_MASTER_SOUL : CMD_PET_SOUL;
            TabSession other = (otherCmd == CMD_PET_SOUL ? PET_SESSIONS : MASTER_SESSIONS).get(p.playerId);
            if (other != null && other.costumeRef == costume) {
                other.costumeSlot = -1; other.costumeRef = null;
                sendTabState(p, otherCmd, other);
            }
            PacketWriter.send(p.conn, cmd, out -> out.writeByte(1));
            syncAfterMutation(p, cmd, s, "Ghép cải trang thành công! (" + ordinal + "/" + MAX_EMBEDDED_COSTUMES + ")");
        }
    }

    private static void handleUnsocket(PlayerAccount p, int cmd, int embeddedIdx) {
        int expectedSoulId = (cmd == CMD_PET_SOUL) ? ITEM_PET_SOUL : ITEM_MASTER_SOUL;
        synchronized (p) {
            TabSession s = sessionFor(cmd, p.playerId);
            validateSessionRefs(p, expectedSoulId, s);
            PlayerAccount.ItemInst soul = s.soulRef;
            if (soul == null || soul.embeddedCostumes == null || embeddedIdx < 0 || embeddedIdx >= soul.embeddedCostumes.size()) {
                sendTabState(p, cmd, s);
                return;
            }
            if (p.gem < UNSOCKET_GEM_FEE) { PacketWriter.sendToast(p.conn, "Cần " + UNSOCKET_GEM_FEE + " Ngọc để gỡ cải trang!"); return; }
            int freeSlot = -1;
            for (int i = 0; i < p.bagItems.length; i++) if (p.bagItems[i] == null) { freeSlot = i; break; }
            if (freeSlot < 0) { PacketWriter.sendToast(p.conn, "Hành trang đã đầy, hãy dọn 1 ô trống trước khi gỡ!"); return; }
            p.gem -= UNSOCKET_GEM_FEE;
            p.bagItems[freeSlot] = soul.embeddedCostumes.remove(embeddedIdx);
            syncAfterMutation(p, cmd, s, "Đã gỡ cải trang trả về hành trang (-20 Ngọc)!");
        }
    }

    private static void syncAfterMutation(PlayerAccount p, int cmd, TabSession s, String toastMsg) {
        sendTabState(p, cmd, s);
        PacketWriter.sendBagItems(p.conn, p);
        PacketWriter.sendCurrencies(p.conn, p);
        PacketWriter.sendItemShortcuts(p.conn, p);
        PlayerSaveScheduler.requestUrgentSave(p);
        PacketWriter.sendToast(p.conn, toastMsg);
    }

    private static int findRefSlot(PlayerAccount.ItemInst[] bag, PlayerAccount.ItemInst ref) {
        if (bag == null || ref == null) return -1;
        for (int i = 0; i < bag.length; i++) if (bag[i] == ref) return i;
        return -1;
    }

    public static void onBagSorted(PlayerAccount p) {
        if (p == null) return;
        synchronized (p) {
            for (int cmd : new int[]{CMD_MASTER_SOUL, CMD_PET_SOUL}) {
                TabSession s = (cmd == CMD_PET_SOUL ? PET_SESSIONS : MASTER_SESSIONS).get(p.playerId);
                if (s == null) continue;
                s.soulSlot = findRefSlot(p.bagItems, s.soulRef);
                if (s.soulSlot < 0) s.soulRef = null;
                s.costumeSlot = findRefSlot(p.bagItems, s.costumeRef);
                if (s.costumeSlot < 0) s.costumeRef = null;
                sendTabState(p, cmd, s);
            }
        }
    }

    private static void validateSessionRefs(PlayerAccount p, int expectedSoulId, TabSession s) {
        if (s.soulSlot < 0 || s.soulSlot >= p.bagItems.length || s.soulRef == null
                || p.bagItems[s.soulSlot] != s.soulRef || s.soulRef.templateId != expectedSoulId) {
            s.soulSlot = -1; s.soulRef = null;
        }
        if (s.costumeSlot < 0 || s.costumeSlot >= p.bagItems.length || s.costumeRef == null
                || p.bagItems[s.costumeSlot] != s.costumeRef) {
            s.costumeSlot = -1; s.costumeRef = null;
        }
    }

    private static void sendTabState(PlayerAccount p, int cmd, TabSession s) {
        validateSessionRefs(p, (cmd == CMD_PET_SOUL) ? ITEM_PET_SOUL : ITEM_MASTER_SOUL, s);
        PlayerAccount.ItemInst soul = s.soulRef, costume = s.costumeRef;
        List<PlayerAccount.ItemInst> views = collectScaledViews(soul);
        PacketWriter.send(p.conn, cmd, out -> {
            out.writeByte(0);
            PacketWriter.writeItem(out, soul);
            PacketWriter.writeItem(out, costume);
            out.writeInt(views.size());
            for (PlayerAccount.ItemInst v : views) PacketWriter.writeItem(out, v);
        });
    }

    public static void tryDropSoulStone(GameWorld.ZoneInstance z, List<GameWorld.GroundDrop> spawned,
            PlayerAccount killer, GameWorld.LiveMob m, double dropScale, double dMult, float dropX, float dropY, long now) {
        if (!FeatureFlags.ENABLE_COSTUME_SOUL || z == null || killer == null || m == null || spawned == null
                || !DataMain.ITEMS.containsKey(ITEM_SOUL_STONE)) return;
        ThreadLocalRandom rng = ThreadLocalRandom.current();
        if (m.isWorldBoss) {
            if (rollPer1000(rng, 350.0 * dMult)) MobDropPickupManager.spawnDrop(z, spawned, ITEM_SOUL_STONE, 1, 0L, dropX + 40f, dropY, killer.playerId, now);
        } else if (m.variantId == 2 && m.level >= 30) {
            if (rollPer1000(rng, 120.0 * dropScale)) MobDropPickupManager.spawnDrop(z, spawned, ITEM_SOUL_STONE, 1, 0L, dropX + 40f, dropY, killer.playerId, now);
        }
    }

    public static void tryDropSoulStoneFromDungeonBoss(GameWorld.ZoneInstance z, List<GameWorld.GroundDrop> spawned,
            PlayerAccount killer, GameWorld.LiveMob bossMob, long now) {
        if (!FeatureFlags.ENABLE_COSTUME_SOUL || z == null || spawned == null || !DataMain.ITEMS.containsKey(ITEM_SOUL_STONE)) return;
        if (rollPer1000(ThreadLocalRandom.current(), 250.0 * DataMain.studioDropMultiplier)) {
            int ownerId = killer != null ? killer.playerId : -1;
            float dropX = bossMob != null ? bossMob.x : 1400f;
            DataMain.MapDef md = DataMain.MAPS.get(z.mapId);
            float dropY = (md != null ? md.findSurfaceBelow(dropX, bossMob != null ? bossMob.y : 300f) : 300f) + 22f;
            MobDropPickupManager.spawnDrop(z, spawned, ITEM_SOUL_STONE, 1, 0L, dropX + 42f, dropY, ownerId, now);
        }
    }

    private static boolean rollPer1000(ThreadLocalRandom rng, double threshold) {
        return rng.nextInt(1000) < Math.min(1000L, Math.round(threshold));
    }
}
