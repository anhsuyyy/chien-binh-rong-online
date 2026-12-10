package tlr.server;

import com.badlogic.gdx.utils.JsonReader;
import com.badlogic.gdx.utils.JsonValue;
import com.sun.net.httpserver.HttpExchange;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.*;

/**
 * Xử lý API Admin Studio cập nhật & hot-reload tài khoản (POST /api/account/hot-reload, <= 380 dòng).
 */
public final class StudioAccountApiHandler {
    private static final String FULL_BAG_ERROR =
        "{\"ok\":false,\"error\":\"Hành trang đã đầy (40/40 ô), không thể buff thêm vật phẩm!\"}";

    private StudioAccountApiHandler() {}

    public static void handleHotReload(HttpExchange ex) throws IOException {
        TlrServerMain.addCors(ex);
        if ("OPTIONS".equalsIgnoreCase(ex.getRequestMethod())) {
            ex.sendResponseHeaders(204, -1);
            ex.close();
            return;
        }
        if (FeatureFlags.ENABLE_SERVER_ANTI_SPAM && !ServerRateLimiter.isAdminHttpAuthorized(ex)) {
            TlrServerMain.sendJson(ex, 403, "{\"ok\":false,\"error\":\"Forbidden\"}");
            return;
        }
        try {
            String body = new String(ServerRateLimiter.readLimitedBody(ex.getRequestBody(), 65536), StandardCharsets.UTF_8);
            String resJson = applyHotReloadBody(body);
            TlrServerMain.sendJson(ex, resJson.startsWith("{\"ok\":false") ? 400 : 200, resJson);
        } catch (Exception e) {
            TlrServerMain.sendJson(ex, 500, "{\"ok\":false,\"error\":" + StudioDataExportService.q(String.valueOf(e.getMessage())) + "}");
        }
    }

    static String applyHotReloadBody(String body) {
        JsonValue jv = (body != null && !body.trim().isEmpty()) ? new JsonReader().parse(body) : null;
        String uname = jv != null ? jv.getString("username", "").trim() : "";
        boolean updatedOnline = false;
        PlayerAccount targetAcc = null;
        for (PlayerAccount pl : TlrServerMain.getOnlinePlayers()) {
            if (pl != null && pl.username != null && pl.username.equalsIgnoreCase(uname)) {
                targetAcc = pl;
                updatedOnline = true;
                break;
            }
        }
        if (targetAcc == null && !uname.isEmpty()) {
            targetAcc = PlayerAccount.ACCOUNTS.get(uname.toLowerCase(Locale.ROOT));
        }
        if (targetAcc == null || jv == null) {
            return "{\"ok\":true,\"onlineUpdated\":false,\"account\":null}";
        }

        final PlayerAccount pl = targetAcc;
        int transferMapId = -1;
        float transferX = 0f, transferY = 0f;
        boolean isOnlineChar;
        String accountJson = null;

        synchronized (pl) {
            List<PlayerAccount.ItemInst> pendingItems = prepareAddItemsLocked(pl, jv.get("addItems"));
            if (pendingItems == null) {
                return FULL_BAG_ERROR;
            }
            if (jv.has("name")) pl.name = jv.getString("name", pl.name);
            if (jv.has("level")) {
                pl.level = Math.max(1, Math.min(80, jv.getInt("level", pl.level)));
                pl.exp = 0L;
                int reqCap = pl.level > 70 ? 80 : (pl.level > 60 ? 70 : (pl.level > 50 ? 60 : 50));
                if (pl.levelCap < reqCap) pl.levelCap = reqCap;
            }
            if (jv.has("allocHpPts"))   pl.allocHpPts = Math.max(0, jv.getInt("allocHpPts", pl.allocHpPts));
            if (jv.has("allocKiPts"))   pl.allocKiPts = Math.max(0, jv.getInt("allocKiPts", pl.allocKiPts));
            if (jv.has("allocSdPts"))   pl.allocSdPts = Math.max(0, jv.getInt("allocSdPts", pl.allocSdPts));
            if (jv.has("allocDefPts"))  pl.allocDefPts = Math.max(0, jv.getInt("allocDefPts", pl.allocDefPts));
            if (jv.has("allocCritPts")) pl.allocCritPts = Math.max(0, jv.getInt("allocCritPts", pl.allocCritPts));
            if (jv.has("gold"))         pl.gold = Math.max(0L, jv.getLong("gold", pl.gold));
            if (jv.has("gem"))          pl.gem = Math.max(0L, jv.getLong("gem", pl.gem));
            if (jv.has("mainQuestId"))  pl.mainQuestId = Math.max(1, jv.getInt("mainQuestId", pl.mainQuestId));

            isOnlineChar = pl.hasCharacter && pl.conn != null && pl.conn.isConnected();
            if (jv.has("mapId")) {
                int reqMapId = jv.getInt("mapId", pl.mapId);
                DataMain.MapDef md = DataMain.MAPS.get(reqMapId);
                if (md != null) {
                    float sx = Math.max(180f, Math.min(md.pixelW - 180f, md.pixelW * 0.35f));
                    float sy = md.findGroundY(sx) + 68f;
                    if (isOnlineChar) {
                        if (reqMapId != pl.mapId) {
                            transferMapId = reqMapId;
                            transferX = sx;
                            transferY = sy;
                        }
                    } else {
                        pl.mapId = reqMapId;
                        pl.x = sx;
                        pl.y = sy;
                    }
                }
            }

            applyPetMutationsLocked(pl, jv);
            pl.recalcStats(true);
            pl.hp = pl.maxHp;
            pl.mp = pl.maxMp;
            for (PlayerAccount.ItemInst inst : pendingItems) {
                if (pl.addItemToBag(inst) < 0) return FULL_BAG_ERROR;
            }
            if (!isOnlineChar || transferMapId <= 0) {
                pl.saveNow();
                accountJson = buildAccountJson(pl);
            }
        }

        if (isOnlineChar) {
            if (transferMapId > 0) {
                MapTransferManager.joinZoneAndSendMap(pl, transferMapId, (byte) 0, transferX, transferY, false);
                synchronized (pl) {
                    pl.saveNow();
                    accountJson = buildAccountJson(pl);
                }
            }
            PacketWriter.sendFullMyPlayerRefresh(pl.conn, pl);
            PacketWriter.sendCurrencies(pl.conn, pl);
            PacketWriter.sendBagItems(pl.conn, pl);
            if (FeatureFlags.ENABLE_PETS) {
                PetManager.sendPetFullInfo(pl.conn, pl);
                if (pl.pet != null && pl.pet.exists) {
                    PetManager.syncPetHpMpToZone(GameWorld.getZone(pl.mapId, pl.zoneId), pl);
                }
            }
            PacketWriter.sendToast(pl.conn, "Admin Studio vừa cập nhật và buff tài khoản của bạn!");
        }

        return "{\"ok\":true,\"onlineUpdated\":" + updatedOnline + ",\"account\":" + accountJson + "}";
    }

    private static void applyPetMutationsLocked(PlayerAccount pl, JsonValue jv) {
        if (!FeatureFlags.ENABLE_PETS) return;
        String petAction = jv.getString("petAction", "");
        boolean petModified = false;
        if ("grantNormal".equals(petAction)) {
            PetManager.grantOrReplaceDisciple(pl, false, false);
            petModified = true;
        } else if ("grantElite".equals(petAction)) {
            PetManager.grantOrReplaceDisciple(pl, true, false);
            petModified = true;
        } else if ("levelUp40".equals(petAction)) {
            if (pl.pet == null || !pl.pet.exists) {
                PetManager.grantOrReplaceDisciple(pl, false, false);
            }
            if (pl.pet.level < 40) pl.pet.level = 40;
            petModified = true;
        }

        JsonValue pe = jv.get("petEdit");
        byte pendingStatus = -1;
        if (pe != null && !pe.isNull() && pl.pet != null && pl.pet.exists) {
            if (pe.has("name")) {
                String pn = pe.getString("name", pl.pet.name);
                if (pn != null && !pn.trim().isEmpty()) pl.pet.name = pn.trim();
            }
            if (pe.has("level")) {
                pl.pet.level = Math.max(1, Math.min(80, pe.getInt("level", pl.pet.level)));
                pl.pet.exp = 0L;
            }
            pl.pet.statSystemV80 = true;
            if (pe.has("allocHpPts"))   pl.pet.allocHpPts = Math.max(0, pe.getInt("allocHpPts", pl.pet.allocHpPts));
            if (pe.has("allocKiPts"))   pl.pet.allocKiPts = Math.max(0, pe.getInt("allocKiPts", pl.pet.allocKiPts));
            if (pe.has("allocSdPts"))   pl.pet.allocSdPts = Math.max(0, pe.getInt("allocSdPts", pl.pet.allocSdPts));
            if (pe.has("allocDefPts"))  pl.pet.allocDefPts = Math.max(0, pe.getInt("allocDefPts", pl.pet.allocDefPts));
            if (pe.has("allocCritPts")) pl.pet.allocCritPts = Math.max(0, pe.getInt("allocCritPts", pl.pet.allocCritPts));
            if (pe.has("status"))       pendingStatus = (byte) Math.max(0, Math.min(4, pe.getInt("status", pl.pet.status)));
            petModified = true;
        }

        if (petModified && pl.pet != null && pl.pet.exists) {
            PetManager.sanitizeAndReconcileLoadedPet(pl);
            PlayerAccount.recalcInlinePetStats(pl.pet);
            pl.pet.hp = pl.pet.maxHp;
            pl.pet.mp = pl.pet.maxMp;
            if (pendingStatus >= 0 && pendingStatus != pl.pet.status) {
                if (pl.hasCharacter && pl.conn != null && pl.conn.isConnected()) {
                    PetManager.changePetStatus(pl, pendingStatus, false);
                } else {
                    pl.pet.status = pendingStatus;
                    if (pendingStatus == 4 && pl.pet.fusionType == 0) {
                        pl.pet.fusionType = 1;
                        pl.pet.savedFusionRemMs = PetManager.LUONG_LONG_DURATION_MS;
                    } else if (pendingStatus != 4) {
                        pl.pet.fusionType = 0;
                        pl.pet.fusionUntilMs = 0L;
                        pl.pet.savedFusionRemMs = 0L;
                    }
                }
            }
        }
    }

    private static boolean isBagStackable(DataMain.ItemTemplateDef tpl) {
        if (tpl == null || StudioDataExportService.isEquipItemType(tpl.type)) return false;
        return tpl.isUpToUp || tpl.type == 14 || tpl.type == 18 || tpl.type == 19 || tpl.type == 31
            || tpl.type == 10 || tpl.type == 12 || tpl.type == 75 || tpl.type == 7 || tpl.type == 8
            || tpl.type == 33 || tpl.type == 22 || tpl.type == 26 || tpl.type == 39 || tpl.type == 41
            || tpl.type == 47 || tpl.type == 15;
    }

    private static List<PlayerAccount.ItemInst> prepareAddItemsLocked(PlayerAccount pl, JsonValue itemsArr) {
        if (itemsArr == null) return Collections.emptyList();
        List<PlayerAccount.ItemInst> pending = new ArrayList<>();
        int freeSlots = 0;
        Set<Integer> existingIds = new HashSet<>();
        for (PlayerAccount.ItemInst cur : pl.bagItems) {
            if (cur == null) freeSlots++;
            else existingIds.add(cur.templateId);
        }
        int neededSlots = 0;
        for (JsonValue it = itemsArr.child; it != null; it = it.next) {
            int tid = it.getInt("id", 0);
            int qty = Math.max(1, it.getInt("qty", 1));
            DataMain.ItemTemplateDef tpl = DataMain.ITEMS.get(tid);
            if (tpl == null) continue;
            boolean isEquip = StudioDataExportService.isEquipItemType(tpl.type);
            PlayerAccount.ItemInst inst = isEquip
                ? PlayerAccount.createStandardEquipItem(tid)
                : new PlayerAccount.ItemInst(tid, qty);
            JsonValue optsArr = it.get("options");
            if (optsArr != null && optsArr.size > 0) {
                inst.options.clear();
                for (JsonValue o = optsArr.child; o != null; o = o.next) {
                    int oid = o.getInt("optId", o.getInt("id", 0));
                    int prm = o.getInt("param", 0);
                    if (oid > 0 && (prm != 0 || oid == 38)) inst.options.add(new PlayerAccount.ItemOpt(oid, prm));
                }
            }
            inst.locked = it.has("tradeLocked")
                ? it.getBoolean("tradeLocked", ItemTradePolicy.isNonTradable(tid))
                : ItemTradePolicy.isNonTradable(tid);
            boolean stackable = isBagStackable(tpl);
            if (!(stackable && existingIds.contains(tid))) {
                neededSlots++;
                if (stackable) existingIds.add(tid);
            }
            pending.add(inst);
        }
        return neededSlots <= freeSlots ? pending : null;
    }

    static String buildAccountJson(PlayerAccount pl) {
        StringBuilder sb = new StringBuilder(1024);
        sb.append("{\"username\":").append(StudioDataExportService.q(pl.username))
          .append(",\"name\":").append(StudioDataExportService.q(pl.name))
          .append(",\"playerId\":").append(pl.playerId)
          .append(",\"hasCharacter\":").append(pl.hasCharacter)
          .append(",\"classId\":").append(pl.classId)
          .append(",\"level\":").append(pl.level)
          .append(",\"levelCap\":").append(pl.getEffectiveLevelCap())
          .append(",\"exp\":").append(pl.exp)
          .append(",\"tiemNang\":").append(pl.getFreeStatPoints())
          .append(",\"allocHpPts\":").append(pl.allocHpPts)
          .append(",\"allocKiPts\":").append(pl.allocKiPts)
          .append(",\"allocSdPts\":").append(pl.allocSdPts)
          .append(",\"allocDefPts\":").append(pl.allocDefPts)
          .append(",\"allocCritPts\":").append(pl.allocCritPts)
          .append(",\"hp\":").append(pl.hp)
          .append(",\"maxHp\":").append(pl.maxHp)
          .append(",\"mp\":").append(pl.mp)
          .append(",\"maxMp\":").append(pl.maxMp)
          .append(",\"attack\":").append(pl.attack)
          .append(",\"defense\":").append(pl.defense)
          .append(",\"crit\":").append(pl.crit)
          .append(",\"gold\":").append(pl.gold)
          .append(",\"gem\":").append(pl.gem)
          .append(",\"mapId\":").append(pl.mapId)
          .append(",\"zoneId\":").append(pl.zoneId)
          .append(",\"x\":").append(String.format(Locale.US, "%.1f", pl.x))
          .append(",\"y\":").append(String.format(Locale.US, "%.1f", pl.y))
          .append(",\"mainQuestId\":").append(pl.mainQuestId)
          .append(",\"mainQuestStep\":").append(pl.mainQuestStep)
          .append(",\"bagItems\":");
        appendItemArrayJson(sb, pl.bagItems);
        sb.append(",\"bodyItems\":");
        appendItemArrayJson(sb, pl.bodyItems);
        sb.append(",\"pet\":");
        if (!FeatureFlags.ENABLE_PETS || pl.pet == null || !pl.pet.exists) {
            sb.append("null");
        } else {
            PlayerAccount.PetData pet = pl.pet;
            sb.append("{\"exists\":true")
              .append(",\"isElite\":").append(pet.isElite)
              .append(",\"name\":").append(StudioDataExportService.q(pet.name))
              .append(",\"classId\":").append(pet.classId)
              .append(",\"level\":").append(pet.level)
              .append(",\"exp\":").append(pet.exp)
              .append(",\"tiemNang\":").append(PlayerAccount.getPetFreeStatPoints(pet))
              .append(",\"status\":").append(pet.status)
              .append(",\"fusionType\":").append(pet.fusionType)
              .append(",\"allocHpPts\":").append(pet.allocHpPts)
              .append(",\"allocKiPts\":").append(pet.allocKiPts)
              .append(",\"allocSdPts\":").append(pet.allocSdPts)
              .append(",\"allocDefPts\":").append(pet.allocDefPts)
              .append(",\"allocCritPts\":").append(pet.allocCritPts)
              .append(",\"hp\":").append(pet.hp)
              .append(",\"maxHp\":").append(pet.maxHp)
              .append(",\"mp\":").append(pet.mp)
              .append(",\"maxMp\":").append(pet.maxMp)
              .append(",\"attack\":").append(pet.attack)
              .append(",\"defense\":").append(pet.defense)
              .append(",\"crit\":").append(pet.crit)
              .append('}');
        }
        return sb.append('}').toString();
    }

    private static void appendItemArrayJson(StringBuilder sb, PlayerAccount.ItemInst[] arr) {
        sb.append('[');
        if (arr != null) {
            boolean first = true;
            for (int i = 0; i < arr.length; i++) {
                PlayerAccount.ItemInst it = arr[i];
                if (it == null || it.templateId <= 0) continue;
                if (!first) sb.append(',');
                first = false;
                sb.append("{\"slot\":").append(i)
                  .append(",\"id\":").append(it.templateId)
                  .append(",\"qty\":").append(it.quantity)
                  .append(",\"tradeLocked\":").append(ItemTradePolicy.isNonTradable(it))
                  .append(",\"options\":[");
                for (int k = 0; k < it.options.size(); k++) {
                    if (k > 0) sb.append(',');
                    PlayerAccount.ItemOpt op = it.options.get(k);
                    sb.append("{\"optId\":").append(op.id).append(",\"param\":").append(op.param).append('}');
                }
                sb.append("]}");
            }
        }
        sb.append(']');
    }
}
