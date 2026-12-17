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
    private static String fullBagError(PlayerAccount pl) {
        int cap = (pl != null && pl.bagItems != null) ? pl.bagItems.length : BagExpansionManager.DEFAULT_BAG_SLOTS;
        return "{\"ok\":false,\"error\":\"Hành trang đã đầy (" + cap + "/" + cap + " ô), không thể buff thêm vật phẩm!\"}";
    }

    private StudioAccountApiHandler() {}

    public static void handleHotReload(HttpExchange ex) throws IOException {
        TlrServerMain.addCors(ex);
        if ("OPTIONS".equalsIgnoreCase(ex.getRequestMethod())) { ex.sendResponseHeaders(204, -1); ex.close(); return; }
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
        try {
            return applyHotReloadBodyInner(body);
        } catch (IllegalArgumentException | com.badlogic.gdx.utils.SerializationException e) {
            return "{\"ok\":false,\"error\":" + StudioDataExportService.q(String.valueOf(e.getMessage())) + "}";
        }
    }

    private static String applyHotReloadBodyInner(String body) {
        JsonValue jv = (body != null && !body.trim().isEmpty()) ? new JsonReader().parse(body) : null;
        if (jv != null && !jv.isObject()) throw new IllegalArgumentException("Payload JSON không hợp lệ");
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
        boolean isOnlineChar, saveUrgent = false;
        String accountJson = null;

        synchronized (pl) {
            String budgetErr = validateStatBudgetsLocked(pl, jv);
            if (budgetErr != null) {
                return budgetErr;
            }
            List<PlayerAccount.ItemInst> pendingItems = prepareAddItemsLocked(pl, jv.get("addItems"));
            if (pendingItems == null) {
                return fullBagError(pl);
            }
            long newGold = Math.max(0L, optLong(jv, "gold", pl.gold));
            long newGem = Math.max(0L, optLong(jv, "gem", pl.gem));
            int newQuest = Math.max(1, optInt(jv, "mainQuestId", pl.mainQuestId));
            int reqMapId = optInt(jv, "mapId", pl.mapId);
            JsonValue peCheck = jv.get("petEdit");
            if (peCheck != null && !peCheck.isNull()) {
                if (!peCheck.isObject()) throw new IllegalArgumentException("Trường 'petEdit' không hợp lệ");
                optInt(peCheck, "status", 0);
            }
            JsonValue nv = jv.get("name");
            if (nv != null && nv.isString()) pl.name = nv.asString();
            if (jv.has("level")) {
                int newLv = Math.max(1, Math.min(80, optInt(jv, "level", pl.level)));
                if (newLv != pl.level) {
                    pl.level = newLv;
                    pl.exp = 0L;
                }
                int reqCap = pl.level > 70 ? 80 : (pl.level > 60 ? 70 : (pl.level > 50 ? 60 : 50));
                if (pl.levelCap < reqCap) pl.levelCap = reqCap;
            }
            if (jv.has("allocHpPts"))   pl.allocHpPts = Math.max(0, optInt(jv, "allocHpPts", pl.allocHpPts));
            if (jv.has("allocKiPts"))   pl.allocKiPts = Math.max(0, optInt(jv, "allocKiPts", pl.allocKiPts));
            if (jv.has("allocSdPts"))   pl.allocSdPts = Math.max(0, optInt(jv, "allocSdPts", pl.allocSdPts));
            if (jv.has("allocDefPts"))  pl.allocDefPts = Math.max(0, optInt(jv, "allocDefPts", pl.allocDefPts));
            if (jv.has("allocCritPts")) pl.allocCritPts = Math.max(0, optInt(jv, "allocCritPts", pl.allocCritPts));
            if (jv.has("gold"))         pl.gold = newGold;
            if (jv.has("gem"))          pl.gem = newGem;
            if (jv.has("mainQuestId"))  pl.mainQuestId = newQuest;

            isOnlineChar = pl.hasCharacter && pl.conn != null && pl.conn.isConnected();
            if (jv.has("mapId")) {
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
                if (pl.addItemToBag(inst) < 0) return fullBagError(pl);
            }
            if (!isOnlineChar || transferMapId <= 0) {
                saveUrgent = true;
                accountJson = buildAccountJson(pl);
            }
        }
        if (saveUrgent) PlayerSaveScheduler.requestUrgentSave(pl);

        if (isOnlineChar) {
            if (transferMapId > 0) {
                MapTransferManager.joinZoneAndSendMap(pl, transferMapId, (byte) 0, transferX, transferY, false);
                synchronized (pl) {
                    accountJson = buildAccountJson(pl);
                }
                PlayerSaveScheduler.requestUrgentSave(pl);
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

    private static JsonValue requireNum(JsonValue jv, String key) {
        JsonValue v = jv.get(key);
        if (v == null || !v.isNumber() || (v.isDouble() && !Double.isFinite(v.asDouble()))) {
            throw new IllegalArgumentException("Trường '" + key + "' không hợp lệ");
        }
        return v;
    }
    private static int optInt(JsonValue jv, String key, int def) {
        return (jv == null || !jv.has(key)) ? def : requireNum(jv, key).asInt();
    }
    private static long optLong(JsonValue jv, String key, long def) {
        return (jv == null || !jv.has(key)) ? def : requireNum(jv, key).asLong();
    }
    private static long sumAllocPts(JsonValue s, int hp, int ki, int sd, int def, int crit) {
        return (long) Math.max(0, optInt(s, "allocHpPts", hp)) + Math.max(0, optInt(s, "allocKiPts", ki))
            + Math.max(0, optInt(s, "allocSdPts", sd)) + Math.max(0, optInt(s, "allocDefPts", def))
            + Math.max(0, optInt(s, "allocCritPts", crit));
    }

    private static String validateStatBudgetsLocked(PlayerAccount pl, JsonValue jv) {
        int targetLv = Math.max(1, Math.min(80, optInt(jv, "level", pl.level)));
        long playerBudget = (long) targetLv * 10L + Math.max(0L, pl.bonusStatPoints);
        long playerSpent = sumAllocPts(jv, pl.allocHpPts, pl.allocKiPts, pl.allocSdPts, pl.allocDefPts, pl.allocCritPts);
        if (playerSpent > playerBudget) {
            return "{\"ok\":false,\"error\":\"Vượt ngân sách " + (playerSpent - playerBudget)
                + " điểm nhân vật (đã nhập " + playerSpent + " / tối đa " + playerBudget + " điểm ở Lv." + targetLv + ")!\"}";
        }
        if (!FeatureFlags.ENABLE_PETS) return null;
        JsonValue pa = jv.get("petAction");
        String petAction = (pa != null && pa.isString()) ? pa.asString() : "";
        JsonValue pe = jv.get("petEdit");
        boolean grantFresh = "grantNormal".equals(petAction) || "grantElite".equals(petAction);
        boolean hasPetAfter = grantFresh || "levelUp40".equals(petAction) || (pl.pet != null && pl.pet.exists);
        if (pe != null && !pe.isNull() && hasPetAfter) {
            if (!pe.isObject()) throw new IllegalArgumentException("Trường 'petEdit' không hợp lệ");
            boolean fresh = grantFresh || ("levelUp40".equals(petAction) && (pl.pet == null || !pl.pet.exists));
            int targetPetLv = fresh ? 1 : Math.max(1, Math.min(80, pl.pet.level));
            if ("levelUp40".equals(petAction) && targetPetLv < 40) targetPetLv = 40;
            targetPetLv = Math.max(1, Math.min(80, optInt(pe, "level", targetPetLv)));
            long petBudget = (long) targetPetLv * 10L + (fresh ? 0L : Math.max(0L, pl.pet.bonusStatPoints));
            long petSpent = fresh
                ? sumAllocPts(pe, 0, 0, 0, 0, 0)
                : sumAllocPts(pe, pl.pet.allocHpPts, pl.pet.allocKiPts, pl.pet.allocSdPts, pl.pet.allocDefPts, pl.pet.allocCritPts);
            if (petSpent > petBudget) {
                return "{\"ok\":false,\"error\":\"Vượt ngân sách " + (petSpent - petBudget)
                    + " điểm Đệ tử (đã nhập " + petSpent + " / tối đa " + petBudget + " điểm ở Lv." + targetPetLv + ")!\"}";
            }
        }
        return null;
    }

    private static void applyPetMutationsLocked(PlayerAccount pl, JsonValue jv) {
        if (!FeatureFlags.ENABLE_PETS) return;
        JsonValue pa = jv.get("petAction");
        String petAction = (pa != null && pa.isString()) ? pa.asString() : "";
        boolean petModified = false;
        if ("grantNormal".equals(petAction) || "grantElite".equals(petAction)) {
            PetManager.grantOrReplaceDisciple(pl, "grantElite".equals(petAction), false);
            petModified = true;
        } else if ("levelUp40".equals(petAction)) {
            if (pl.pet == null || !pl.pet.exists) PetManager.grantOrReplaceDisciple(pl, false, false);
            if (pl.pet.level < 40) { pl.pet.level = 40; pl.pet.exp = 0L; }
            petModified = true;
        }

        JsonValue pe = jv.get("petEdit");
        byte pendingStatus = -1;
        if (pe != null && !pe.isNull() && pe.isObject() && pl.pet != null && pl.pet.exists) {
            JsonValue pnv = pe.get("name");
            if (pnv != null && pnv.isString() && !pnv.asString().trim().isEmpty()) pl.pet.name = pnv.asString().trim();
            if (pe.has("level")) {
                int newPetLv = Math.max(1, Math.min(80, optInt(pe, "level", pl.pet.level)));
                if (newPetLv != pl.pet.level) {
                    pl.pet.level = newPetLv;
                    pl.pet.exp = 0L;
                }
            }
            pl.pet.statSystemV80 = true;
            if (pe.has("allocHpPts"))   pl.pet.allocHpPts = Math.max(0, optInt(pe, "allocHpPts", pl.pet.allocHpPts));
            if (pe.has("allocKiPts"))   pl.pet.allocKiPts = Math.max(0, optInt(pe, "allocKiPts", pl.pet.allocKiPts));
            if (pe.has("allocSdPts"))   pl.pet.allocSdPts = Math.max(0, optInt(pe, "allocSdPts", pl.pet.allocSdPts));
            if (pe.has("allocDefPts"))  pl.pet.allocDefPts = Math.max(0, optInt(pe, "allocDefPts", pl.pet.allocDefPts));
            if (pe.has("allocCritPts")) pl.pet.allocCritPts = Math.max(0, optInt(pe, "allocCritPts", pl.pet.allocCritPts));
            if (pe.has("status"))       pendingStatus = (byte) Math.max(0, Math.min(4, optInt(pe, "status", pl.pet.status)));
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
        if (itemsArr == null || itemsArr.isNull()) return Collections.emptyList();
        if (!itemsArr.isArray()) throw new IllegalArgumentException("Trường 'addItems' không hợp lệ");
        List<PlayerAccount.ItemInst> pending = new ArrayList<>();
        int freeSlots = 0;
        Set<Integer> existingIds = new HashSet<>();
        for (PlayerAccount.ItemInst cur : pl.bagItems) {
            if (cur == null) freeSlots++;
            else existingIds.add(cur.templateId);
        }
        int neededSlots = 0;
        for (JsonValue it = itemsArr.child; it != null; it = it.next) {
            int tid = optInt(it, "id", 0);
            int qty = Math.max(1, optInt(it, "qty", 1));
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
                    int oid = o.has("optId") ? optInt(o, "optId", 0) : optInt(o, "id", 0);
                    int prm = optInt(o, "param", 0);
                    if (oid > 0 && (prm != 0 || oid == 38)) inst.options.add(new PlayerAccount.ItemOpt(oid, prm));
                }
            }
            JsonValue tv = it.get("tradeLocked");
            inst.locked = (tv != null && tv.isBoolean()) ? tv.asBoolean() : ItemTradePolicy.isNonTradable(tid);
            boolean stackable = isBagStackable(tpl);
            if (!(stackable && existingIds.contains(tid))) {
                neededSlots++;
                if (stackable) existingIds.add(tid);
            }
            pending.add(inst);
        }
        return neededSlots <= freeSlots ? pending : null;
    }

    private static void appendCoreStatsJson(StringBuilder sb, int hpPts, int kiPts, int sdPts, int defPts, int critPts,
            long hp, long maxHp, long mp, long maxMp, long atk, long def, long crit) {
        sb.append(",\"allocHpPts\":").append(hpPts).append(",\"allocKiPts\":").append(kiPts)
          .append(",\"allocSdPts\":").append(sdPts).append(",\"allocDefPts\":").append(defPts)
          .append(",\"allocCritPts\":").append(critPts).append(",\"hp\":").append(hp)
          .append(",\"maxHp\":").append(maxHp).append(",\"mp\":").append(mp)
          .append(",\"maxMp\":").append(maxMp).append(",\"attack\":").append(atk)
          .append(",\"defense\":").append(def).append(",\"crit\":").append(crit);
    }

    static String buildAccountJson(PlayerAccount pl) {
        StringBuilder sb = new StringBuilder(1024);
        sb.append("{\"username\":").append(StudioDataExportService.q(pl.username))
          .append(",\"name\":").append(StudioDataExportService.q(pl.name))
          .append(",\"playerId\":").append(pl.playerId).append(",\"hasCharacter\":").append(pl.hasCharacter)
          .append(",\"classId\":").append(pl.classId).append(",\"level\":").append(pl.level)
          .append(",\"levelCap\":").append(pl.getEffectiveLevelCap()).append(",\"exp\":").append(pl.exp)
          .append(",\"tiemNang\":").append(pl.getFreeStatPoints())
          .append(",\"bonusStatPoints\":").append(Math.max(0, pl.bonusStatPoints))
          .append(",\"masterPotBooksUsed\":").append(Math.max(0, pl.masterPotBooksUsed));
        appendCoreStatsJson(sb, pl.allocHpPts, pl.allocKiPts, pl.allocSdPts, pl.allocDefPts, pl.allocCritPts,
            pl.hp, pl.maxHp, pl.mp, pl.maxMp, pl.attack, pl.defense, pl.crit);
        sb.append(",\"gold\":").append(pl.gold).append(",\"gem\":").append(pl.gem)
          .append(",\"mapId\":").append(pl.mapId).append(",\"zoneId\":").append(pl.zoneId)
          .append(",\"x\":").append(String.format(Locale.US, "%.1f", pl.x))
          .append(",\"y\":").append(String.format(Locale.US, "%.1f", pl.y))
          .append(",\"mainQuestId\":").append(pl.mainQuestId).append(",\"mainQuestStep\":").append(pl.mainQuestStep)
          .append(",\"bagItems\":");
        appendItemArrayJson(sb, pl.bagItems);
        sb.append(",\"bodyItems\":");
        appendItemArrayJson(sb, pl.bodyItems);
        sb.append(",\"pet\":");
        if (!FeatureFlags.ENABLE_PETS || pl.pet == null || !pl.pet.exists) {
            sb.append("null");
        } else {
            PlayerAccount.PetData pet = pl.pet;
            sb.append("{\"exists\":true,\"isElite\":").append(pet.isElite)
              .append(",\"name\":").append(StudioDataExportService.q(pet.name))
              .append(",\"classId\":").append(pet.classId).append(",\"level\":").append(pet.level)
              .append(",\"exp\":").append(pet.exp).append(",\"tiemNang\":").append(PlayerAccount.getPetFreeStatPoints(pet))
              .append(",\"bonusStatPoints\":").append(Math.max(0, pet.bonusStatPoints)).append(",\"potBooksUsed\":").append(Math.max(0, pet.potBooksUsed))
              .append(",\"status\":").append(pet.status).append(",\"fusionType\":").append(pet.fusionType);
            appendCoreStatsJson(sb, pet.allocHpPts, pet.allocKiPts, pet.allocSdPts, pet.allocDefPts, pet.allocCritPts,
                pet.hp, pet.maxHp, pet.mp, pet.maxMp, pet.attack, pet.defense, pet.crit);
            sb.append('}');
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
