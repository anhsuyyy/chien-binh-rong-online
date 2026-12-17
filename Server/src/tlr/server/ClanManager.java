package tlr.server;

import java.util.*;

import static tlr.server.ClanDataStore.*;

/**
 * Lõi điều hành Bang hội (<= 400 dòng):
 *  - Tạo bang (Ngọc theo Bậc Biểu tượng 100/300/800), danh sách/tìm kiếm bang, sửa khẩu hiệu.
 *  - Hiến Vàng / Ngọc vào Quỹ bang (không cộng EXP Bang), EXP Bang tăng từ Tổ đội Farm & lên cấp 1..10.
 *  - Hook tra cứu cho Tổ đội Bang (getPlayerClan, getSameClanMembersInZone, addFarmContribution).
 */
public final class ClanManager {
    public static final int ITEM_CLAN_FLAG = 247;
    public static final int MAX_CLAN_LEVEL = ClanIconSkillConfig.MAX_CLAN_LEVEL;
    public static final long MIN_GOLD_DONATE = 100_000L;

    private ClanManager() {}

    public static int getMaxMembers(int clanLevel) {
        return ClanIconSkillConfig.getMaxMembers(clanLevel);
    }

    public static ClanRecord getClanById(int clanId) {
        return clanId > 0 ? CLANS_BY_ID.get(clanId) : null;
    }

    public static ClanRecord getPlayerClan(PlayerAccount p) {
        if (p == null || p.clanId <= 0) return null;
        ClanRecord c = CLANS_BY_ID.get(p.clanId);
        if (c == null) { p.clanId = 0; return null; }
        synchronized (CLAN_LOCK) {
            if (c.findMember(p.playerId) == null) {
                p.clanId = 0;
                return null;
            }
        }
        return c;
    }

    static ClanRecord getPlayerClanLocked(PlayerAccount p) {
        if (p == null || p.clanId <= 0) return null;
        ClanRecord c = CLANS_BY_ID.get(p.clanId);
        if (c == null || c.findMember(p.playerId) == null) {
            p.clanId = 0;
            return null;
        }
        return c;
    }

    public static List<PlayerAccount> getSameClanMembersInZone(PlayerAccount p, GameWorld.ZoneInstance z) {
        if (p == null || p.clanId <= 0 || z == null) return Collections.emptyList();
        List<PlayerAccount> out = new ArrayList<>();
        for (PlayerAccount other : z.players) {
            if (other != null && !other.isBoss && other.hasCharacter && other.clanId == p.clanId) {
                out.add(other);
            }
        }
        return out;
    }

    public static void addFarmContribution(PlayerAccount p, int pts) {
        addFarmContribution(p, (long) pts);
    }

    public static void addFarmContribution(PlayerAccount p, long expGain) {
        if (p != null && p.clanId > 0) addClanExpCore(p.clanId, p, expGain, false);
    }

    public static long addClanBonusExp(int clanId, long bonusExp) {
        return addClanExpCore(clanId, null, bonusExp, true);
    }

    private static long addClanExpCore(int clanId, PlayerAccount contribPlayer, long expGain, boolean sendToast) {
        if (!FeatureFlags.ENABLE_CLAN_SYSTEM || clanId <= 0 || expGain <= 0L) return 0L;
        ClanRecord c; boolean leveledUp; String levelUpJson = null; long added; int newLv;
        synchronized (CLAN_LOCK) {
            c = contribPlayer != null ? getPlayerClanLocked(contribPlayer) : CLANS_BY_ID.get(clanId);
            if (c == null) return 0L;
            if (contribPlayer != null) {
                ClanMember m = c.findMember(contribPlayer.playerId);
                if (m != null) m.contribution = (Long.MAX_VALUE - m.contribution < expGain) ? Long.MAX_VALUE : (m.contribution + expGain);
            }
            long prev = c.contributionPoints;
            c.contributionPoints = (Long.MAX_VALUE - prev < expGain) ? Long.MAX_VALUE : (prev + expGain);
            added = c.contributionPoints - prev;
            leveledUp = checkLevelUpLocked(c);
            newLv = c.level;
            if (leveledUp) levelUpJson = ClanDataStore.snapshotClanJsonLocked(c);
            else ClanDataStore.markDirtyLocked(c.id);
        }
        if (leveledUp) {
            ClanDataStore.writeClanJsonAsyncOrDirect(c.id, levelUpJson);
            ClanPacketWriter.broadcastMyClan(c);
            ClanPacketWriter.broadcastNotices(c);
        } else if (sendToast) {
            ClanPacketWriter.broadcastMyClan(c);
        }
        if (sendToast && added > 0L) {
            broadcastClanToast(clanId, "Bang hội nhận +" + String.format(Locale.US, "%,d", added) + " EXP Bang!"
                + (leveledUp ? " (Chúc mừng Bang đạt Cấp " + newLv + "!)" : ""));
        }
        return added;
    }

    public static void broadcastClanToast(int clanId, String msg) {
        if (!FeatureFlags.ENABLE_CLAN_SYSTEM || clanId <= 0 || msg == null || msg.isEmpty()) return;
        ClanRecord c = CLANS_BY_ID.get(clanId);
        if (c == null) return;
        List<Integer> pids;
        synchronized (CLAN_LOCK) { pids = ClanPacketWriter.collectMemberIdsLocked(c); }
        for (int pid : pids) {
            PlayerAccount m = PlayerTradeExecutor.findOnlinePlayer(pid);
            if (ClanPacketWriter.isOnline(m)) PacketWriter.sendToast(m.conn, msg);
        }
    }

    static boolean checkLevelUpLocked(ClanRecord c) {
        int prev = c.level;
        while (c.level < MAX_CLAN_LEVEL && c.contributionPoints >= ClanIconSkillConfig.LEVEL_EXP_THRESHOLDS[c.level + 1]) {
            c.level++;
            ClanChatBeanService.appendNoticeLocked(c, "Chúc mừng! Bang hội đã đạt Cấp " + c.level + " (tối đa " + getMaxMembers(c.level) + " thành viên)!");
        }
        return c.level > prev;
    }

    public static void createClan(PlayerAccount p, String rawName, int requestedIconId) {
        if (!FeatureFlags.ENABLE_CLAN_SYSTEM || p == null || !p.hasCharacter || PlayerTradeManager.rejectIfTrading(p)) return;
        String cleanName = sanitizeClanName(rawName);
        if (cleanName == null) {
            PacketWriter.sendToast(p.conn, "Tên bang phải dài 3-16 ký tự chữ hoặc số hợp lệ!");
            return;
        }
        int iconId = normalizeLogoId(requestedIconId);
        long gemPrice = ClanIconSkillConfig.getIconGemPrice(iconId);
        ClanRecord created;
        String clanJson;
        synchronized (CLAN_LOCK) {
            if (getPlayerClanLocked(p) != null) {
                PacketWriter.sendToast(p.conn, "Bạn đã thuộc một bang hội rồi!");
                return;
            }
            if (CLAN_NAME_INDEX.containsKey(cleanName.toLowerCase(Locale.ROOT))) {
                PacketWriter.sendToast(p.conn, "Tên bang hội này đã tồn tại!");
                return;
            }
            synchronized (p) {
                if (p.gem < gemPrice) {
                    PacketWriter.sendToast(p.conn, "Cần " + gemPrice + " Ngọc để thành lập bang với biểu tượng này!");
                    return;
                }
                p.gem -= gemPrice;
                created = new ClanRecord();
                created.id = ClanDataStore.nextClanId();
                created.name = cleanName;
                created.slogan = "Cùng nhau chinh phục vũ trụ!";
                created.iconId = iconId;
                created.iconTier = ClanIconSkillConfig.getIconTier(iconId);
                created.iconExpireMs = -1L;
                created.level = 1;
                created.createdAtMs = System.currentTimeMillis();
                created.members.add(buildMemberFromAccount(p, ROLE_LEADER));
                created.refreshSkillTiersCache();
                ClanChatBeanService.appendNoticeLocked(created, p.name + " đã thành lập bang hội " + cleanName + "!");
                CLANS_BY_ID.put(created.id, created);
                CLAN_NAME_INDEX.put(cleanName.toLowerCase(Locale.ROOT), created.id);
                p.clanId = created.id;
                p.recalcStats(false);
                clanJson = ClanDataStore.snapshotClanJsonLocked(created);
            }
        }
        PlayerSaveScheduler.requestUrgentSave(p);
        ClanDataStore.writeClanJsonAsyncOrDirect(created.id, clanJson);
        PacketWriter.sendCurrencies(p.conn, p);
        PacketWriter.sendFullMyPlayerRefresh(p.conn, p);
        ClanPacketWriter.sendFullClanSync(p, created);
        ClanPacketWriter.broadcastBadgeInZone(p, created);
        PacketWriter.sendToast(p.conn, "Đã thành lập bang hội [" + created.name + "]!");
    }

    public static void sendClanList(PlayerAccount p, String rawQuery) {
        if (!FeatureFlags.ENABLE_CLAN_SYSTEM || p == null) return;
        String q = rawQuery == null ? "" : rawQuery.trim().toLowerCase(Locale.ROOT);
        List<ClanPacketWriter.ClanSnapshot> out = new ArrayList<>();
        synchronized (CLAN_LOCK) {
            List<ClanRecord> all = new ArrayList<>(CLANS_BY_ID.values());
            all.sort((a, b) -> {
                int cmp = Integer.compare(b.level, a.level);
                if (cmp != 0) return cmp;
                cmp = Integer.compare(b.members.size(), a.members.size());
                return cmp != 0 ? cmp : Integer.compare(a.id, b.id);
            });
            for (ClanRecord c : all) {
                if (q.isEmpty() || c.name.toLowerCase(Locale.ROOT).contains(q) || String.valueOf(c.id).equals(q)) {
                    out.add(ClanPacketWriter.snapshotClanLocked(c));
                    if (out.size() >= 30) break;
                }
            }
        }
        ClanPacketWriter.sendClanList(p, out);
    }

    public static void sendSingleClanInfo(PlayerAccount p, int clanId) {
        if (!FeatureFlags.ENABLE_CLAN_SYSTEM || p == null || clanId <= 0) return;
        ClanRecord c = CLANS_BY_ID.get(clanId);
        if (c == null) { PacketWriter.sendToast(p.conn, "Không tìm thấy bang hội!"); return; }
        ClanPacketWriter.ClanSnapshot snap;
        synchronized (CLAN_LOCK) { snap = ClanPacketWriter.snapshotClanLocked(c); }
        ClanPacketWriter.sendClanList(p, Collections.singletonList(snap));
    }

    public static void updateSlogan(PlayerAccount actor, String rawSlogan) {
        if (!FeatureFlags.ENABLE_CLAN_SYSTEM || actor == null) return;
        String clean = ServerRateLimiter.sanitizeChatText(rawSlogan, 80);
        ClanRecord c;
        String clanJson;
        synchronized (CLAN_LOCK) {
            c = getPlayerClanLocked(actor);
            if (c == null) return;
            ClanMember am = c.findMember(actor.playerId);
            if (am == null || (am.role != ROLE_LEADER && am.role != ROLE_DEPUTY)) {
                PacketWriter.sendToast(actor.conn, "Chỉ Bang chủ hoặc Bang phó mới được đổi khẩu hiệu!");
                return;
            }
            c.slogan = clean;
            clanJson = ClanDataStore.snapshotClanJsonLocked(c);
        }
        ClanDataStore.writeClanJsonAsyncOrDirect(c.id, clanJson);
        ClanPacketWriter.broadcastMyClan(c);
        PacketWriter.sendToast(actor.conn, "Đã cập nhật khẩu hiệu bang hội!");
    }

    public static void donateGold(PlayerAccount p, long amount) {
        if (!FeatureFlags.ENABLE_CLAN_SYSTEM || p == null || !p.hasCharacter || PlayerTradeManager.rejectIfTrading(p)) return;
        if (amount < MIN_GOLD_DONATE || amount > 2_000_000_000L) {
            PacketWriter.sendToast(p.conn, "Mức hiến Vàng hợp lệ tối thiểu là 100.000 Vàng!");
            return;
        }
        ClanRecord c;
        String clanJson;
        synchronized (CLAN_LOCK) {
            c = getPlayerClanLocked(p);
            if (c == null) { PacketWriter.sendToast(p.conn, "Bạn chưa gia nhập bang hội!"); return; }
            ClanMember m = c.findMember(p.playerId);
            if (m == null) return;
            synchronized (p) {
                if (p.gold < amount) { PacketWriter.sendToast(p.conn, "Không đủ Vàng để hiến bang!"); return; }
                p.gold -= amount;
                c.goldFund += amount;
                m.goldDonated += amount;
            }
            ClanChatBeanService.appendNoticeLocked(c, p.name + " đã hiến " + String.format(Locale.US, "%,d", amount) + " Vàng vào Quỹ bang.");
            clanJson = ClanDataStore.snapshotClanJsonLocked(c);
        }
        PlayerSaveScheduler.requestUrgentSave(p);
        ClanDataStore.writeClanJsonAsyncOrDirect(c.id, clanJson);
        PacketWriter.sendCurrencies(p.conn, p);
        ClanPacketWriter.broadcastMyClan(c);
        ClanPacketWriter.broadcastNotices(c);
        PacketWriter.sendToast(p.conn, "Đã hiến " + String.format(Locale.US, "%,d", amount) + " Vàng vào Quỹ bang!");
    }

    public static void donateGem(PlayerAccount p, long amount) {
        if (!FeatureFlags.ENABLE_CLAN_SYSTEM || p == null || !p.hasCharacter || PlayerTradeManager.rejectIfTrading(p)) return;
        if (amount < 1L || amount > 1_000_000L) {
            PacketWriter.sendToast(p.conn, "Mức hiến Ngọc hợp lệ tối thiểu là 1 Ngọc!");
            return;
        }
        ClanRecord c;
        String clanJson;
        synchronized (CLAN_LOCK) {
            c = getPlayerClanLocked(p);
            if (c == null) { PacketWriter.sendToast(p.conn, "Bạn chưa gia nhập bang hội!"); return; }
            ClanMember m = c.findMember(p.playerId);
            if (m == null) return;
            synchronized (p) {
                if (p.gem < amount) { PacketWriter.sendToast(p.conn, "Không đủ Ngọc để hiến bang!"); return; }
                p.gem -= amount;
                c.gemFund += amount;
                m.gemDonated += amount;
            }
            ClanChatBeanService.appendNoticeLocked(c, p.name + " đã hiến " + amount + " Ngọc vào Quỹ bang.");
            clanJson = ClanDataStore.snapshotClanJsonLocked(c);
        }
        PlayerSaveScheduler.requestUrgentSave(p);
        ClanDataStore.writeClanJsonAsyncOrDirect(c.id, clanJson);
        PacketWriter.sendCurrencies(p.conn, p);
        ClanPacketWriter.broadcastMyClan(c);
        ClanPacketWriter.broadcastNotices(c);
        PacketWriter.sendToast(p.conn, "Đã hiến " + amount + " Ngọc vào Quỹ bang!");
    }

    public static void onPlayerOnline(PlayerAccount p) {
        if (!FeatureFlags.ENABLE_CLAN_SYSTEM || p == null || !p.hasCharacter) return;
        ClanRecord c;
        synchronized (CLAN_LOCK) {
            c = getPlayerClanLocked(p);
            if (c != null) {
                ClanMember m = c.findMember(p.playerId);
                if (m != null) {
                    m.name = p.name;
                    m.classId = p.classId;
                    m.level = p.level;
                }
            }
        }
        ClanPacketWriter.sendFullClanSync(p, c);
    }

    public static void onPlayerOffline(PlayerAccount p) {
        if (p == null) return;
        ClanJoinInviteService.clearInvitesForPlayer(p.playerId);
        ClanChestService.clearPromptsForPlayer(p.playerId);
    }

    public static void syncZoneClanBadgesOnJoin(PlayerAccount p, GameWorld.ZoneInstance z) {
        if (!FeatureFlags.ENABLE_CLAN_SYSTEM || p == null || z == null) return;
        ClanRecord myClan = getPlayerClan(p);
        for (PlayerAccount other : z.players) {
            if (other == null || other.isBoss || other.playerId == p.playerId) continue;
            ClanRecord oc = getPlayerClan(other);
            if (oc != null && p.conn != null && p.conn.isConnected()) {
                ClanPacketWriter.sendZonePlayerBadge(p.conn, other, oc);
            }
            if (myClan != null && other.conn != null && other.conn.isConnected()) {
                ClanPacketWriter.sendZonePlayerBadge(other.conn, p, myClan);
            }
        }
        if (myClan != null && p.conn != null && p.conn.isConnected()) {
            ClanPacketWriter.sendZonePlayerBadge(p.conn, p, myClan);
        }
    }

    static PlayerAccount findAccountById(int playerId) {
        if (playerId <= 0) return null;
        PlayerAccount online = PlayerTradeExecutor.findOnlinePlayer(playerId);
        if (online != null) return online;
        for (PlayerAccount acc : PlayerAccount.ACCOUNTS.values()) {
            if (acc != null && acc.playerId == playerId && acc.hasCharacter) return acc;
        }
        return null;
    }

    static PlayerAccount findAccountByName(String name) {
        if (name == null || name.trim().isEmpty()) return null;
        String clean = name.trim();
        for (PlayerAccount pl : TlrServerMain.getOnlinePlayers()) {
            if (pl != null && pl.hasCharacter && clean.equalsIgnoreCase(pl.name)) return pl;
        }
        for (GameWorld.ZoneInstance z : GameWorld.ZONES.values()) {
            if (z == null) continue;
            for (PlayerAccount pl : z.players) {
                if (pl != null && !pl.isBoss && pl.hasCharacter && clean.equalsIgnoreCase(pl.name)) return pl;
            }
        }
        for (PlayerAccount acc : PlayerAccount.ACCOUNTS.values()) {
            if (acc != null && acc.hasCharacter && clean.equalsIgnoreCase(acc.name)) return acc;
        }
        return null;
    }

    static String sanitizeClanName(String raw) {
        if (raw == null) return null;
        String trimmed = raw.trim().replaceAll("\\s+", " ");
        if (trimmed.length() < 3 || trimmed.length() > 16) return null;
        for (int i = 0; i < trimmed.length(); i++) {
            char ch = trimmed.charAt(i);
            if (!Character.isLetterOrDigit(ch) && ch != ' ' && ch != '_' && ch != '-') return null;
        }
        return trimmed;
    }

    static int normalizeLogoId(int input) {
        if (input >= 1 && input <= 7) return input;
        int fromItem = ClanIconSkillConfig.logoIdFromItemTemplate(input);
        return fromItem > 0 ? fromItem : 1;
    }

    static ClanMember buildMemberFromAccount(PlayerAccount p, byte role) {
        ClanMember m = new ClanMember();
        m.playerId = p.playerId; m.name = p.name; m.classId = p.classId; m.level = p.level;
        m.role = role; m.specialRole = TITLE_NONE; m.joinedAtMs = System.currentTimeMillis();
        return m;
    }
}
