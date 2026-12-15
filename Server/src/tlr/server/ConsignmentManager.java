package tlr.server;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.text.NumberFormat;
import java.util.*;

/**
 * Chợ Ký Gửi Offline (cmd=33 Trang bị/Vật phẩm [Vàng] & cmd=111 Cải trang/Phụ kiện/Thú cưỡi [Ngọc], <= 390 dòng):
 *  - Wire chuẩn ady.be / ady.bf & adz / atq$21/22/25/26:
 *      sub=0: làm mới danh sách | sub=1: treo bán | sub=2: hủy bán | sub=3: mua | sub=4 (cmd=111): gói thời hạn.
 *  - Anti-dupe: trừ đồ & p.saveNow() trước khi ghi store; mua/hủy/hết hạn gỡ tin & ghi store trước rồi mới trả đồ/tiền.
 *  - Không giữ MARKET_LOCK khi gọi IO_LOCK, p.saveNow(), MailboxManager.sendSystemMail hay gửi TCP.
 */
public final class ConsignmentManager {
    public static final int CMD_EQUIP = 33;
    public static final int CMD_SKIN = 111;
    public static final int MAX_LISTINGS_PER_PLAYER = 10;
    public static final long MIN_GOLD_PRICE = 10_000L;
    public static final long MAX_GOLD_PRICE = 2_000_000_000L;
    public static final long MIN_GEM_PRICE = 1L;
    public static final long MAX_GEM_PRICE = 100_000L;
    public static final int FLOOR_FEE_PCT = 5;
    public static final long MAX_RETENTION_MS = 7L * 86_400_000L;
    public static final long EXPIRE_TICK_INTERVAL_MS = 60_000L;

    private static final int[] DURATION_HOURS = {8, 16, 24};
    private static final int[] EQUIP_LIST_GOLD_FEES = {15_000, 30_000, 50_000};
    private static final int[] SKIN_LIST_GEM_FEES = {5, 10, 15};
    private static volatile long lastExpireTickAtMs = 0L;

    static void resetTickForTest() { lastExpireTickAtMs = 0L; }

    private ConsignmentManager() {}

    public static void openConsignment(PlayerAccount p, int cmd) {
        if (!FeatureFlags.ENABLE_CONSIGNMENT || p == null || !p.hasCharacter) return;
        if (cmd != CMD_EQUIP && cmd != CMD_SKIN) return;
        sendListings(p, cmd);
        if (p.conn != null && p.conn.isConnected()) {
            PacketWriter.send(p.conn, cmd, out -> out.writeByte(1));
        }
    }

    public static void handlePacket(PlayerAccount p, int cmd, DataInputStream in) throws IOException {
        handlePacketAt(p, cmd, in, System.currentTimeMillis());
    }

    static void handlePacketAt(PlayerAccount p, int cmd, DataInputStream in, long nowMs) throws IOException {
        if (!FeatureFlags.ENABLE_CONSIGNMENT || p == null || !p.hasCharacter || in == null) return;
        if (cmd != CMD_EQUIP && cmd != CMD_SKIN) return;
        ConsignmentDataStore.ensureLoaded();
        byte sub = in.readByte();
        switch (sub) {
            case 0: sendListings(p, cmd, nowMs); break;
            case 1: handleList(p, cmd, in.readInt(), in.readInt(), in.readInt(), in.readInt(), nowMs); break;
            case 2: handleCancel(p, cmd, in.readInt()); break;
            case 3: handleBuy(p, cmd, in.readInt(), nowMs); break;
            default: break;
        }
    }

    public static void sendListings(PlayerAccount p, int cmd) {
        sendListings(p, cmd, System.currentTimeMillis());
    }

    static void sendListings(PlayerAccount p, int cmd, long nowMs) {
        if (p == null || p.conn == null || !p.conn.isConnected()) return;
        if (cmd == CMD_SKIN) {
            PacketWriter.send(p.conn, CMD_SKIN, out -> {
                out.writeByte(4);
                out.writeByte(DURATION_HOURS.length);
                for (int i = 0; i < DURATION_HOURS.length; i++) {
                    out.writeInt(i);
                    out.writeInt(DURATION_HOURS[i]);
                    out.writeInt(SKIN_LIST_GEM_FEES[i]);
                }
            });
        }
        List<ConsignmentDataStore.Listing> active = ConsignmentDataStore.getListingsForMarket(cmd, nowMs);
        List<ConsignmentDataStore.Listing> list = ConsignmentDataStore.selectSafePacketListings(active, p.playerId);
        PacketWriter.send(p.conn, cmd, out -> {
            out.writeByte(0);
            out.writeInt(list.size());
            for (ConsignmentDataStore.Listing l : list) writeListingEntry(out, l);
        });
    }

    static void writeListingEntry(DataOutputStream out, ConsignmentDataStore.Listing l) throws IOException {
        out.writeInt(l.id);
        PacketWriter.writeItem(out, l.item);
        out.writeLong(l.price);
        out.writeInt((int) Math.min(Integer.MAX_VALUE, Math.max(0L, l.price)));
        out.writeLong(l.expireMs);
        out.writeInt(l.sellerId);
        out.writeUTF(l.sellerName != null ? l.sellerName : "");
    }

    private static void handleList(PlayerAccount p, int cmd, int bagSlot, int qty, int rawPrice, int optId, long nowMs) {
        if (Password2Manager.rejectIfLocked(p, "ký gửi vật phẩm")) return;
        if (FeatureFlags.ENABLE_PLAYER_TRADE && PlayerTradeManager.rejectIfTrading(p)) return;
        if (optId < 0 || optId >= DURATION_HOURS.length) {
            toast(p, "Thời gian ký gửi không hợp lệ!"); return;
        }
        long price = rawPrice;
        if (cmd == CMD_EQUIP && (price < MIN_GOLD_PRICE || price > MAX_GOLD_PRICE)) {
            toast(p, "Giá bán Vàng phải từ 10,000 đến 2,000,000,000 Vàng!"); return;
        }
        if (cmd == CMD_SKIN && (price < MIN_GEM_PRICE || price > MAX_GEM_PRICE)) {
            toast(p, "Giá bán Ngọc phải từ 1 đến 100,000 Ngọc!"); return;
        }
        long fee = (cmd == CMD_EQUIP) ? EQUIP_LIST_GOLD_FEES[optId] : SKIN_LIST_GEM_FEES[optId];
        int currency = (cmd == CMD_EQUIP) ? MailboxManager.ITEM_GOLD : MailboxManager.ITEM_GEM;

        synchronized (ConsignmentDataStore.MARKET_LOCK) {
            if (ConsignmentDataStore.countActiveBySellerLocked(p.playerId) >= MAX_LISTINGS_PER_PLAYER) {
                toast(p, "Bạn đã đạt tối đa " + MAX_LISTINGS_PER_PLAYER + " vật phẩm đang ký gửi!");
                return;
            }
        }

        PlayerAccount.ItemInst listedCopy = null;
        String err = null;
        synchronized (p) {
            if (bagSlot < 0 || bagSlot >= p.bagItems.length) {
                err = "Vị trí vật phẩm không hợp lệ!";
            } else {
                PlayerAccount.ItemInst cur = p.bagItems[bagSlot];
                if (cur == null || cur.templateId <= 0) {
                    err = "Không tìm thấy vật phẩm trong hành trang!";
                } else if (qty <= 0 || qty > cur.quantity) {
                    err = "Số lượng ký gửi không hợp lệ!";
                } else if (!PlayerTradeExecutor.isStackableItem(cur.templateId) && qty != cur.quantity) {
                    err = "Trang bị chỉ được ký gửi số lượng 1!";
                } else if (cur.activeTrainingArmor) {
                    err = "Không thể ký gửi Giáp Luyện Tập đang kích hoạt!";
                } else if (PetItemGearFusionService.isProtectedLastPotara(p, cur)) {
                    err = "Đang hợp thể Potara! Hãy tách hợp thể trước khi ký gửi Bông tai Potara cuối cùng.";
                } else {
                    err = validateItemForMarket(cmd, cur);
                    if (err == null) {
                        if (cmd == CMD_EQUIP && p.gold < fee) {
                            err = "Không đủ " + fmt(fee) + " Vàng trả phí ký gửi!";
                        } else if (cmd == CMD_SKIN && p.gem < fee) {
                            err = "Không đủ " + fmt(fee) + " Ngọc trả phí ký gửi!";
                        } else {
                            listedCopy = PlayerTradeExecutor.cloneItem(cur, qty);
                            if (cmd == CMD_EQUIP) p.gold -= fee;
                            else p.gem -= fee;
                            if (qty >= cur.quantity) p.bagItems[bagSlot] = null;
                            else cur.quantity -= qty;
                        }
                    }
                }
            }
        }
        if (err != null) { toast(p, err); return; }
        if (listedCopy == null) return;

        PlayerSaveScheduler.requestUrgentSave(p);

        long durMs = Math.min(MAX_RETENTION_MS, DURATION_HOURS[optId] * 3_600_000L);
        ConsignmentDataStore.Listing listing = new ConsignmentDataStore.Listing();
        ConsignmentDataStore.Snapshot snap = null;
        boolean overLimit = false;
        synchronized (ConsignmentDataStore.MARKET_LOCK) {
            if (ConsignmentDataStore.countActiveBySellerLocked(p.playerId) >= MAX_LISTINGS_PER_PLAYER) {
                overLimit = true;
            } else {
                listing.id = ConsignmentDataStore.nextIdLocked();
                listing.marketType = cmd;
                listing.item = listedCopy;
                listing.price = price;
                listing.currencyType = currency;
                listing.createdAtMs = nowMs;
                listing.expireMs = nowMs + durMs;
                listing.sellerId = p.playerId;
                listing.sellerName = p.name != null ? p.name : "";
                ConsignmentDataStore.addListingLocked(listing);
                snap = ConsignmentDataStore.captureSnapshotLocked();
            }
        }
        if (overLimit) {
            refundCancelledList(p, cmd, fee, listedCopy);
            toast(p, "Bạn đã đạt tối đa " + MAX_LISTINGS_PER_PLAYER + " vật phẩm đang ký gửi!");
            return;
        }
        ConsignmentDataStore.saveSnapshotOutsideLock(snap);
        ConsignmentDataStore.writeAuditLog("LIST", listing, p.playerId, p.name, 0L);
        syncPlayerBagAndCurrencies(p);
        sendListings(p, cmd, nowMs);
        toast(p, "Đã treo bán vật phẩm thành công!");
    }

    private static void refundCancelledList(PlayerAccount p, int cmd, long fee, PlayerAccount.ItemInst item) {
        boolean putBag;
        synchronized (p) {
            if (cmd == CMD_EQUIP) p.gold = MailboxManager.safeAdd(p.gold, fee);
            else p.gem = MailboxManager.safeAdd(p.gem, fee);
            putBag = p.addItemToBag(item) >= 0;
        }
        PlayerSaveScheduler.requestUrgentSave(p);
        if (!putBag) MailboxManager.sendSystemMail(p.playerId, "Hoàn trả ký gửi", "Hành trang đầy, hệ thống hoàn trả vật phẩm qua hòm thư.", List.of(item));
    }

    private static String validateItemForMarket(int cmd, PlayerAccount.ItemInst item) {
        DataMain.ItemTemplateDef tpl = DataMain.ITEMS.get(item.templateId);
        if (tpl == null) return "Vật phẩm không hợp lệ!";
        if (item.expireMs > 0L) return "Không thể ký gửi vật phẩm có thời hạn sử dụng!";
        boolean isCosmetic = (tpl.type == 6 || tpl.type == 5 || tpl.type == 17);
        if (cmd == CMD_EQUIP) {
            if (isCosmetic) return "Cải trang / Phụ kiện / Thú cưỡi hãy bán tại Chợ Ký Gửi Cải Trang!";
            if (ItemTradePolicy.isNonTradable(item)) return "Vật phẩm bị khóa giao dịch, không thể ký gửi!";
            return null;
        }
        if (!isCosmetic) return "Chợ Ký Gửi Cải Trang chỉ nhận Cải trang, Phụ kiện hoặc Thú cưỡi!";
        if (item.locked) return "Vật phẩm đã bị khóa vĩnh viễn, không thể ký gửi!";
        return null;
    }

    private static void handleCancel(PlayerAccount p, int cmd, int listingId) {
        ConsignmentDataStore.Listing removed = null;
        String err = null;
        synchronized (ConsignmentDataStore.MARKET_LOCK) {
            ConsignmentDataStore.Listing cur = ConsignmentDataStore.getListingLocked(listingId);
            if (cur == null || cur.marketType != cmd) {
                err = "Vật phẩm không còn trên sàn ký gửi!";
            } else if (cur.sellerId != p.playerId) {
                err = "Bạn không phải chủ vật phẩm ký gửi này!";
            } else {
                removed = ConsignmentDataStore.removeListingLocked(listingId);
            }
        }
        if (err != null) { toast(p, err); sendListings(p, cmd); return; }
        if (removed == null) return;

        PlayerAccount.ItemInst retItem = PlayerTradeExecutor.cloneItem(removed.item, removed.item.quantity);
        boolean putBag = false;
        synchronized (p) {
            if (MailboxManager.canFitAllInBag(p, List.of(retItem))) {
                putBag = p.addItemToBag(retItem) >= 0;
            }
        }
        if (!putBag) {
            synchronized (ConsignmentDataStore.MARKET_LOCK) {
                ConsignmentDataStore.addListingLocked(removed);
            }
            toast(p, "Hành trang đã đầy, hãy dọn chỗ trước khi hủy bán!");
            sendListings(p, cmd);
            return;
        }

        ConsignmentDataStore.saveSnapshot();
        PlayerSaveScheduler.requestUrgentSave(p);
        ConsignmentDataStore.writeAuditLog("CANCEL", removed, p.playerId, p.name, 0L);
        syncPlayerBagAndCurrencies(p);
        sendListings(p, cmd);
        toast(p, "Đã hủy bán và trả lại vật phẩm vào hành trang!");
    }

    private static void handleBuy(PlayerAccount p, int cmd, int listingId, long nowMs) {
        if (Password2Manager.rejectIfLocked(p, "mua ký gửi")) return;
        if (FeatureFlags.ENABLE_PLAYER_TRADE && PlayerTradeManager.rejectIfTrading(p)) return;

        ConsignmentDataStore.Listing bought = null;
        String err = null;
        synchronized (ConsignmentDataStore.MARKET_LOCK) {
            ConsignmentDataStore.Listing cur = ConsignmentDataStore.getListingLocked(listingId);
            if (cur == null || cur.marketType != cmd) {
                err = "Vật phẩm đã được người khác mua hoặc không còn tồn tại!";
            } else if (nowMs >= cur.expireMs) {
                err = "Tin ký gửi này đã hết hạn!";
            } else if (cur.sellerId == p.playerId) {
                err = "Không thể tự mua vật phẩm của chính mình!";
            } else {
                bought = ConsignmentDataStore.removeListingLocked(listingId);
            }
        }
        if (err != null) { toast(p, err); sendListings(p, cmd, nowMs); return; }
        if (bought == null) return;

        PlayerAccount.ItemInst itemCopy = PlayerTradeExecutor.cloneItem(bought.item, bought.item.quantity);
        String buyErr = null;
        synchronized (p) {
            if (cmd == CMD_EQUIP && p.gold < bought.price) {
                buyErr = "Không đủ " + fmt(bought.price) + " Vàng!";
            } else if (cmd == CMD_SKIN && p.gem < bought.price) {
                buyErr = "Không đủ " + fmt(bought.price) + " Ngọc!";
            } else if (!MailboxManager.canFitAllInBag(p, List.of(itemCopy))) {
                buyErr = "Hành trang không đủ chỗ trống!";
            } else {
                if (cmd == CMD_EQUIP) p.gold -= bought.price;
                else p.gem -= bought.price;
                if (p.addItemToBag(itemCopy) < 0) {
                    if (cmd == CMD_EQUIP) p.gold = MailboxManager.safeAdd(p.gold, bought.price);
                    else p.gem = MailboxManager.safeAdd(p.gem, bought.price);
                    buyErr = "Hành trang không đủ chỗ trống!";
                }
            }
        }
        if (buyErr != null) {
            synchronized (ConsignmentDataStore.MARKET_LOCK) {
                ConsignmentDataStore.addListingLocked(bought);
            }
            toast(p, buyErr);
            sendListings(p, cmd, nowMs);
            return;
        }

        ConsignmentDataStore.saveSnapshot();
        PlayerSaveScheduler.requestUrgentSave(p);

        long netPayout = Math.max(1L, (bought.price * (100L - FLOOR_FEE_PCT)) / 100L);
        DataMain.ItemTemplateDef tpl = DataMain.ITEMS.get(bought.item.templateId);
        String itemName = tpl != null ? tpl.name : ("Vật phẩm #" + bought.item.templateId);
        String curLabel = bought.currencyType == MailboxManager.ITEM_GEM ? "Ngọc" : "Vàng";
        MailboxManager.sendSystemMail(
            bought.sellerId,
            "Tiền bán ký gửi",
            "Vật phẩm " + itemName + " đã được " + (p.name != null ? p.name : "chiến binh")
                + " mua với giá " + fmt(bought.price) + " " + curLabel
                + ". Sau khi trừ 5% phí sàn, bạn nhận được " + fmt(netPayout) + " " + curLabel + ".",
            List.of(new PlayerAccount.ItemInst(bought.currencyType, (int) Math.min(Integer.MAX_VALUE, netPayout)))
        );

        ConsignmentDataStore.writeAuditLog("BUY", bought, p.playerId, p.name, netPayout);
        syncPlayerBagAndCurrencies(p);
        sendListings(p, cmd, nowMs);
        toast(p, "Mua thành công " + itemName + "!");
    }

    public static void tick(long nowMs) {
        if (!FeatureFlags.ENABLE_CONSIGNMENT || (nowMs - lastExpireTickAtMs) < EXPIRE_TICK_INTERVAL_MS) return;
        lastExpireTickAtMs = nowMs;
        ConsignmentDataStore.ensureLoaded();
        List<ConsignmentDataStore.Listing> expired;
        ConsignmentDataStore.Snapshot snap = null;
        synchronized (ConsignmentDataStore.MARKET_LOCK) {
            expired = ConsignmentDataStore.collectExpiredLocked(nowMs);
            if (!expired.isEmpty()) snap = ConsignmentDataStore.captureSnapshotLocked();
        }
        if (expired.isEmpty()) return;
        ConsignmentDataStore.saveSnapshotOutsideLock(snap);
        for (ConsignmentDataStore.Listing l : expired) {
            if (l == null || l.item == null) continue;
            DataMain.ItemTemplateDef tpl = DataMain.ITEMS.get(l.item.templateId);
            String itemName = tpl != null ? tpl.name : ("Vật phẩm #" + l.item.templateId);
            MailboxManager.sendSystemMail(
                l.sellerId,
                "Hoàn trả vật phẩm ký gửi hết hạn",
                "Tin ký gửi " + itemName + " đã quá hạn và được hoàn trả về Hòm thư hệ thống.",
                List.of(l.item)
            );
            ConsignmentDataStore.writeAuditLog("EXPIRE", l, 0, "SYSTEM", 0L);
        }
    }

    private static void syncPlayerBagAndCurrencies(PlayerAccount p) {
        if (p == null || p.conn == null || !p.conn.isConnected()) return;
        PacketWriter.sendCurrencies(p.conn, p);
        PacketWriter.sendBagItems(p.conn, p);
        PacketWriter.sendItemShortcuts(p.conn, p);
    }

    private static String fmt(long v) { return NumberFormat.getIntegerInstance(Locale.US).format(v); }

    private static void toast(PlayerAccount p, String msg) {
        if (p != null && p.conn != null && p.conn.isConnected() && msg != null && !msg.isEmpty()) {
            PacketWriter.sendToast(p.conn, msg);
        }
    }
}
