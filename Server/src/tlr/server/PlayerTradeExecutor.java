package tlr.server;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Instant;
import java.util.*;

/**
 * Bộ kiểm tra hợp lệ, mô phỏng chỗ trống hành trang, hoán đổi nguyên tử 0% thuế & ghi log kiểm toán cho PlayerTradeManager (<= 400 dòng).
 */
final class PlayerTradeExecutor {
    private PlayerTradeExecutor() {}

    static List<PlayerAccount.ItemInst> validateLockOffers(
            PlayerAccount owner, long gold, List<PlayerTradeManager.OfferItem> offers) {
        if (gold < 0L || gold > PlayerTradeManager.MAX_TRADE_GOLD || gold > owner.gold) {
            toast(owner, "Số vàng giao dịch không hợp lệ hoặc vượt quá số dư!");
            return null;
        }
        boolean[] usedSlots = new boolean[owner.bagItems.length];
        List<PlayerAccount.ItemInst> snaps = new ArrayList<>(offers.size());
        for (PlayerTradeManager.OfferItem off : offers) {
            if (off.bagSlot < 0 || off.bagSlot >= owner.bagItems.length || usedSlots[off.bagSlot] || off.quantity <= 0) {
                toast(owner, "Danh sách vật phẩm giao dịch không hợp lệ!");
                return null;
            }
            usedSlots[off.bagSlot] = true;
            PlayerAccount.ItemInst cur = owner.bagItems[off.bagSlot];
            if (cur == null || cur.templateId != off.templateId || off.quantity > cur.quantity) {
                toast(owner, "Vật phẩm trong hành trang đã thay đổi!");
                return null;
            }
            if (ItemTradePolicy.isNonTradable(cur)) {
                toast(owner, "Vật phẩm này không thể giao dịch!");
                return null;
            }
            if (!isStackableItem(cur.templateId) && off.quantity != cur.quantity) {
                toast(owner, "Số lượng trang bị giao dịch không hợp lệ!");
                return null;
            }
            off.expectedRef = cur;
            off.fingerprint = itemFingerprint(cur);
            snaps.add(cloneItem(cur, off.quantity));
        }
        return snaps;
    }

    static String tryCommitLocked(
            PlayerTradeManager.TradeSession s, PlayerAccount p1, PlayerAccount p2, Set<Integer> outTpls) {
        if (!isValidCommitSide(p1, s.side1, s.side2.gold) || !isValidCommitSide(p2, s.side2, s.side1.gold)) {
            return "Giao dịch thất bại: Vàng hoặc vật phẩm đã thay đổi/bị khoá!";
        }
        if (!canFitAfterTrade(p1, s.side1, s.side2)) {
            return "Giao dịch thất bại: hành trang của " + p1.name + " không đủ chỗ trống!";
        }
        if (!canFitAfterTrade(p2, s.side2, s.side1)) {
            return "Giao dịch thất bại: hành trang của " + p2.name + " không đủ chỗ trống!";
        }
        PlayerAccount.ItemInst[] p1Backup = snapshotBag(p1.bagItems);
        PlayerAccount.ItemInst[] p2Backup = snapshotBag(p2.bagItems);
        long p1GoldOld = p1.gold, p2GoldOld = p2.gold;
        p1.gold = p1.gold - s.side1.gold + s.side2.gold;
        p2.gold = p2.gold - s.side2.gold + s.side1.gold;
        List<PlayerAccount.ItemInst> toP2 = extractOffers(p1, s.side1, outTpls);
        List<PlayerAccount.ItemInst> toP1 = extractOffers(p2, s.side2, outTpls);
        for (PlayerAccount.ItemInst it : toP2) {
            if (p2.addItemToBag(it) < 0) {
                rollbackCommit(p1, p1Backup, p1GoldOld, p2, p2Backup, p2GoldOld, outTpls);
                return "Giao dịch thất bại: hành trang của " + p2.name + " không đủ chỗ trống!";
            }
        }
        for (PlayerAccount.ItemInst it : toP1) {
            if (p1.addItemToBag(it) < 0) {
                rollbackCommit(p1, p1Backup, p1GoldOld, p2, p2Backup, p2GoldOld, outTpls);
                return "Giao dịch thất bại: hành trang của " + p1.name + " không đủ chỗ trống!";
            }
        }
        return null;
    }

    private static boolean isValidCommitSide(PlayerAccount owner, PlayerTradeManager.TradeSide side, long incomingGold) {
        if (side.gold < 0L || side.gold > PlayerTradeManager.MAX_TRADE_GOLD || side.gold > owner.gold) return false;
        if ((owner.gold - side.gold) > (Long.MAX_VALUE - incomingGold)) return false;
        boolean[] used = new boolean[owner.bagItems.length];
        for (PlayerTradeManager.OfferItem off : side.items) {
            if (off.bagSlot < 0 || off.bagSlot >= owner.bagItems.length || used[off.bagSlot] || off.quantity <= 0) return false;
            used[off.bagSlot] = true;
            PlayerAccount.ItemInst cur = owner.bagItems[off.bagSlot];
            if (cur == null || cur != off.expectedRef || off.fingerprint == null
                    || !off.fingerprint.equals(itemFingerprint(cur))
                    || cur.templateId != off.templateId || off.quantity > cur.quantity) return false;
            if (ItemTradePolicy.isNonTradable(cur)) return false;
            if (!isStackableItem(cur.templateId) && off.quantity != cur.quantity) return false;
        }
        return true;
    }

    private static boolean canFitAfterTrade(
            PlayerAccount receiver, PlayerTradeManager.TradeSide outSide, PlayerTradeManager.TradeSide inSide) {
        int[] simTpl = new int[receiver.bagItems.length];
        long[] simQty = new long[receiver.bagItems.length];
        boolean[] simLocked = new boolean[receiver.bagItems.length];
        for (int i = 0; i < receiver.bagItems.length; i++) {
            PlayerAccount.ItemInst it = receiver.bagItems[i];
            if (it != null) { simTpl[i] = it.templateId; simQty[i] = Math.max(1, it.quantity); simLocked[i] = it.locked; }
        }
        for (PlayerTradeManager.OfferItem out : outSide.items) {
            simQty[out.bagSlot] -= out.quantity;
            if (simQty[out.bagSlot] <= 0L) { simTpl[out.bagSlot] = 0; simQty[out.bagSlot] = 0L; simLocked[out.bagSlot] = false; }
        }
        for (PlayerTradeManager.OfferItem in : inSide.items) {
            boolean stackable = isStackableItem(in.templateId);
            boolean placed = false;
            if (stackable) {
                for (int i = 0; i < simTpl.length; i++) {
                    if (simTpl[i] == in.templateId && !simLocked[i] && simQty[i] + in.quantity <= Integer.MAX_VALUE) {
                        simQty[i] += in.quantity;
                        placed = true;
                        break;
                    }
                }
            }
            if (!placed) {
                for (int i = 0; i < simTpl.length; i++) {
                    if (simTpl[i] == 0) {
                        simTpl[i] = in.templateId; simQty[i] = in.quantity; simLocked[i] = false;
                        placed = true;
                        break;
                    }
                }
            }
            if (!placed) return false;
        }
        return true;
    }

    static String itemFingerprint(PlayerAccount.ItemInst it) {
        if (it == null) return "null";
        StringBuilder sb = new StringBuilder(96);
        sb.append(it.templateId).append('|').append(it.locked ? 1 : 0).append('|').append(it.expireMs)
          .append('|').append(it.quantity).append('|').append(it.activeTrainingArmor ? 1 : 0);
        if (it.options != null) for (PlayerAccount.ItemOpt o : it.options) sb.append(";o").append(o.id).append(':').append(o.param);
        if (it.baseOpts != null) for (PlayerAccount.ItemOpt o : it.baseOpts) sb.append(";b").append(o.id).append(':').append(o.param);
        if (it.socketStones != null) for (PlayerAccount.ItemInst s : it.socketStones) sb.append(";st").append(s != null ? s.templateId : 0);
        if (it.socketSouls != null) for (PlayerAccount.ItemInst s : it.socketSouls) sb.append(";sl").append(s != null ? s.templateId : 0);
        return sb.toString();
    }

    private static PlayerAccount.ItemInst[] snapshotBag(PlayerAccount.ItemInst[] bag) {
        PlayerAccount.ItemInst[] snap = new PlayerAccount.ItemInst[bag.length];
        for (int i = 0; i < bag.length; i++) if (bag[i] != null) snap[i] = cloneItem(bag[i], bag[i].quantity);
        return snap;
    }

    private static void rollbackCommit(PlayerAccount p1, PlayerAccount.ItemInst[] b1, long g1,
            PlayerAccount p2, PlayerAccount.ItemInst[] b2, long g2, Set<Integer> outTpls) {
        System.arraycopy(b1, 0, p1.bagItems, 0, b1.length);
        System.arraycopy(b2, 0, p2.bagItems, 0, b2.length);
        p1.gold = g1; p2.gold = g2;
        outTpls.clear();
    }

    private static List<PlayerAccount.ItemInst> extractOffers(
            PlayerAccount owner, PlayerTradeManager.TradeSide side, Set<Integer> tpls) {
        List<PlayerAccount.ItemInst> out = new ArrayList<>(side.items.size());
        for (PlayerTradeManager.OfferItem off : side.items) {
            PlayerAccount.ItemInst cur = owner.bagItems[off.bagSlot];
            out.add(cloneItem(cur, off.quantity));
            tpls.add(off.templateId);
            if (off.quantity >= cur.quantity) owner.bagItems[off.bagSlot] = null;
            else cur.quantity -= off.quantity;
        }
        return out;
    }

    static PlayerAccount.ItemInst cloneItem(PlayerAccount.ItemInst src, int qty) {
        PlayerAccount.ItemInst copy = new PlayerAccount.ItemInst(src.templateId, Math.max(1, qty));
        copy.expireMs = src.expireMs;
        copy.locked = src.locked;
        copy.activeTrainingArmor = src.activeTrainingArmor;
        for (PlayerAccount.ItemOpt op : src.options) copy.options.add(new PlayerAccount.ItemOpt(op.id, op.param));
        for (PlayerAccount.ItemOpt op : src.baseOpts) copy.baseOpts.add(new PlayerAccount.ItemOpt(op.id, op.param));
        for (PlayerAccount.ItemInst st : src.socketStones) copy.socketStones.add(cloneItem(st, st.quantity));
        for (PlayerAccount.ItemInst sl : src.socketSouls) copy.socketSouls.add(cloneItem(sl, sl.quantity));
        return copy;
    }

    static void syncAfterCommit(PlayerAccount p1, PlayerAccount p2, Set<Integer> tpls) {
        for (PlayerAccount pl : new PlayerAccount[]{p1, p2}) {
            PacketWriter.sendCurrencies(pl.conn, pl);
            PacketWriter.sendBagItems(pl.conn, pl);
            PacketWriter.sendItemShortcuts(pl.conn, pl);
            if (FeatureFlags.ENABLE_STORY_QUESTS) {
                for (int tplId : tpls) QuestManager.syncCollectQuestProgress(pl, tplId);
            }
            sendCloseUi(pl);
            toast(pl, "Giao dịch thành công!");
        }
    }

    static void writeTradeAuditLog(
            PlayerAccount p1, PlayerAccount p2, PlayerTradeManager.TradeSide s1, PlayerTradeManager.TradeSide s2) {
        Path logFile = TlrServerMain.resolveDataFile("logs/trade_audit.log");
        String line = "[" + Instant.now() + "] p1=" + p1.playerId + "(" + safeLogName(p1.name) + ")"
            + " gold=" + s1.gold + " items=" + formatOfferSummary(s1)
            + " <-> p2=" + p2.playerId + "(" + safeLogName(p2.name) + ")"
            + " gold=" + s2.gold + " items=" + formatOfferSummary(s2) + System.lineSeparator();
        AsyncStoreIoExecutor.enqueueOrdered(() -> {
            try {
                if (logFile.getParent() != null) Files.createDirectories(logFile.getParent());
                Files.write(logFile, line.getBytes(StandardCharsets.UTF_8),
                    StandardOpenOption.CREATE, StandardOpenOption.WRITE, StandardOpenOption.APPEND);
            } catch (Throwable t) {
                System.err.println("[PlayerTradeManager] Audit log error: " + t);
            }
        });
    }

    private static String safeLogName(String s) {
        return s == null ? "" : s.replace('\n', ' ').replace('\r', ' ');
    }

    private static String formatOfferSummary(PlayerTradeManager.TradeSide side) {
        if (side.items.isEmpty()) return "[]";
        StringBuilder sb = new StringBuilder("[");
        for (int i = 0; i < side.items.size(); i++) {
            if (i > 0) sb.append(',');
            PlayerTradeManager.OfferItem o = side.items.get(i);
            sb.append(o.templateId).append('x').append(o.quantity);
        }
        return sb.append(']').toString();
    }

    static boolean isStackableItem(int templateId) {
        DataMain.ItemTemplateDef tpl = DataMain.ITEMS.get(templateId);
        if (tpl == null) return false;
        boolean isEquip = StudioDataExportService.isEquipItemType(tpl.type)
            || TitleWingEquipManager.isAllowedTemplateId(templateId)
            || TitleWingEquipManager.isBlockedJunkItem(templateId);
        return !isEquip && (tpl.isUpToUp || tpl.type == 14 || tpl.type == 18 || tpl.type == 19
            || tpl.type == 31 || tpl.type == 10 || tpl.type == 12 || tpl.type == 75 || tpl.type == 7
            || tpl.type == 8 || tpl.type == 33 || tpl.type == 22 || tpl.type == 26 || tpl.type == 39
            || tpl.type == 41 || tpl.type == 47 || tpl.type == 15);
    }

    static boolean sameZoneInRange(PlayerAccount a, PlayerAccount b) {
        return a != null && b != null && a.mapId == b.mapId && a.zoneId == b.zoneId
            && Math.hypot(a.x - b.x, a.y - b.y) <= PlayerTradeManager.MAX_TRADE_DISTANCE_PX;
    }

    static boolean isOnline(PlayerAccount p) {
        return p != null && p.hasCharacter && !p.isBoss && p.conn != null && p.conn.isConnected();
    }

    static boolean isInPrivateDuel(int playerId) {
        if (!FeatureFlags.ENABLE_PRIVATE_DUEL_BOSS || playerId <= 0) return false;
        for (BossAiManager.BossRuntime rt : BossSpawnSyncService.RUNTIMES_BY_PLAYER_ID.values()) {
            if (rt != null && rt.isPrivateDuel() && rt.duelOwnerPlayerId == playerId
                    && rt.actor.hp > 0L && rt.state != BossRuntime.STATE_REST && rt.state != BossRuntime.STATE_DYING) {
                return true;
            }
        }
        return false;
    }

    static PlayerAccount findOnlinePlayer(int playerId) {
        if (playerId <= 0) return null;
        for (PlayerAccount pl : TlrServerMain.getOnlinePlayers()) {
            if (pl != null && pl.playerId == playerId && pl.hasCharacter) return pl;
        }
        for (GameWorld.ZoneInstance z : GameWorld.ZONES.values()) {
            if (z == null) continue;
            for (PlayerAccount pl : z.players) {
                if (pl != null && !pl.isBoss && pl.playerId == playerId && pl.hasCharacter) return pl;
            }
        }
        return null;
    }

    static String participantError(PlayerAccount a, PlayerAccount b) {
        if (!isOnline(a) || !isOnline(b)) return "Giao dịch bị huỷ do có người chơi mất kết nối!";
        if (a.hp <= 0L || b.hp <= 0L) return "Giao dịch bị huỷ do có người chơi kiệt sức!";
        if (isInPrivateDuel(a.playerId) || isInPrivateDuel(b.playerId)) return "Giao dịch bị huỷ do đang khiêu chiến Boss 1v1!";
        if (!sameZoneInRange(a, b)) return "Giao dịch bị huỷ do rời khu hoặc khoảng cách quá xa!";
        return null;
    }

    static void sendOpenTrade(PlayerAccount to, PlayerAccount peer) {
        if (isOnline(to) && peer != null) {
            PacketWriter.send(to.conn, 91, out -> { out.writeByte(1); out.writeInt(peer.playerId); out.writeUTF(peer.name); });
        }
    }

    static void sendCloseUi(PlayerAccount p) { if (isOnline(p)) PacketWriter.send(p.conn, 91, out -> out.writeByte(2)); }
    static void sendUnlockConfirm(PlayerAccount p) { if (isOnline(p)) PacketWriter.send(p.conn, 91, out -> out.writeByte(4)); }
    static void sendUnlockLock(PlayerAccount p) { if (isOnline(p)) PacketWriter.send(p.conn, 91, out -> out.writeByte(5)); }
    static void toast(PlayerAccount p, String msg) {
        if (isOnline(p) && msg != null && !msg.isEmpty()) PacketWriter.sendToast(p.conn, msg);
    }
}
