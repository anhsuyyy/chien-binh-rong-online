package tlr.server;

import com.badlogic.gdx.utils.JsonReader;
import com.badlogic.gdx.utils.JsonValue;

import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Lưu trữ & đồng bộ dữ liệu Bang hội (Server/data/clans/clan_<id>.json, <= 400 dòng):
 *  - Quy ước khóa chống deadlock: luôn khóa CLAN_LOCK trước khi synchronized (PlayerAccount).
 *  - Nếu khóa 2 PlayerAccount cùng lúc, luôn khóa theo playerId tăng dần.
 */
public final class ClanDataStore {
    public static final byte ROLE_LEADER = 0;
    public static final byte ROLE_DEPUTY = 1;
    public static final byte ROLE_MEMBER = 2;

    public static final byte TITLE_NONE = -1;
    public static final byte TITLE_TAI_CHU = 0;
    public static final byte TITLE_KIM_CHU = 1;
    public static final byte TITLE_CONG_THAN = 2;

    public static final int MAX_CHEST_SLOTS = 40;
    public static final int MAX_NOTICES = 30;
    public static final int MAX_CHAT_HISTORY = 40;
    public static final int SKILL_COUNT = 5;

    public static final long FLUSH_INTERVAL_MS = 2500L;

    static final Object CLAN_LOCK = new Object();
    static final ConcurrentHashMap<Integer, ClanRecord> CLANS_BY_ID = new ConcurrentHashMap<>();
    static final Map<String, Integer> CLAN_NAME_INDEX = new HashMap<>();
    private static final Set<Integer> DIRTY_CLAN_IDS = ConcurrentHashMap.newKeySet();
    private static final ConcurrentHashMap<Integer, String> LATEST_JSON_BY_CLAN = new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<Integer, Object> CLAN_IO_LOCKS = new ConcurrentHashMap<>();
    private static final AtomicInteger NEXT_CLAN_ID = new AtomicInteger(1);
    private static final AtomicInteger NEXT_BEAN_REQ_ID = new AtomicInteger(1);
    private static Path overrideStoreDir = null;
    private static volatile boolean ramOnlyTestMode = false;
    private static volatile long lastFlushAtMs = 0L;

    private ClanDataStore() {}

    public static final class ClanMember {
        public int playerId;
        public String name = "";
        public byte classId = 1;
        public int level = 1;
        public byte role = ROLE_MEMBER;
        public byte specialRole = TITLE_NONE;
        public long goldDonated = 0L;
        public long gemDonated = 0L;
        public long contribution = 0L;
        public long joinedAtMs = 0L;
        public long lastBeanRequestMs = 0L;
    }

    public static final class ClanJoinRequest {
        public int playerId;
        public String name = "";
        public byte classId = 1;
        public int level = 1;
        public long power = 0L;
        public long requestedAtMs = 0L;
    }

    public static final class ClanSkillSlot {
        public int slotIndex; // 0..4
        public int skillId;   // 1..5 (khớp afj trong version_skill)
        public int level;     // 0=khóa, 1..4=đã mở
        public ClanSkillSlot() {}
        public ClanSkillSlot(int slotIndex, int skillId, int level) {
            this.slotIndex = slotIndex;
            this.skillId = skillId;
            this.level = level;
        }
    }

    public static final class ClanBeanRequest {
        public int requestId;
        public int requesterId;
        public String requesterName = "";
        public int requestedCount = 5;
        public int receivedCount = 0;
        public long createdAtMs = 0L;
        public long expiresAtMs = 0L;
    }

    public static final class ChatEntry {
        public final int senderId;
        public final String senderName;
        public final String message;
        public final long atMs;
        public ChatEntry(int senderId, String senderName, String message, long atMs) {
            this.senderId = senderId;
            this.senderName = senderName;
            this.message = message;
            this.atMs = atMs;
        }
    }

    public static final class ClanRecord {
        public int id;
        public String name = "";
        public String slogan = "";
        public int iconId = 1;
        public volatile int iconTier = 1;
        public long iconExpireMs = -1L;
        public volatile int level = 1;
        public long contributionPoints = 0L;
        public int namekBallPoints = 0;
        public long goldFund = 0L;
        public long gemFund = 0L;
        public long createdAtMs = 0L;
        public final List<ClanMember> members = new ArrayList<>();
        public final List<ClanJoinRequest> joinRequests = new ArrayList<>();
        public final LinkedList<String> notices = new LinkedList<>();
        public final List<ClanSkillSlot> skills = new ArrayList<>(SKILL_COUNT);
        public volatile int[] skillTiers = new int[SKILL_COUNT];
        public final PlayerAccount.ItemInst[] chestItems = new PlayerAccount.ItemInst[MAX_CHEST_SLOTS];
        public final List<ClanBeanRequest> beanRequests = new ArrayList<>();
        public final LinkedList<ChatEntry> chatHistory = new LinkedList<>();

        public ClanRecord() {
            for (int i = 0; i < SKILL_COUNT; i++) {
                skills.add(new ClanSkillSlot(i, i + 1, 0));
            }
        }

        public ClanMember findMember(int pid) {
            for (ClanMember m : members) {
                if (m.playerId == pid) return m;
            }
            return null;
        }

        public void refreshSkillTiersCache() {
            this.iconTier = ClanIconSkillConfig.getIconTier(this.iconId);
            int[] tiers = new int[SKILL_COUNT];
            for (int i = 0; i < Math.min(SKILL_COUNT, skills.size()); i++) {
                tiers[i] = skills.get(i).level > 0 ? 1 : 0;
            }
            this.skillTiers = tiers;
        }
    }

    static void setStoreDirForTest(Path dir, boolean ramOnly) {
        AsyncStoreIoExecutor.flushAllSync(3000L);
        synchronized (CLAN_LOCK) {
            overrideStoreDir = dir;
            ramOnlyTestMode = ramOnly;
            CLANS_BY_ID.clear();
            CLAN_NAME_INDEX.clear();
            DIRTY_CLAN_IDS.clear();
            LATEST_JSON_BY_CLAN.clear();
            lastFlushAtMs = 0L;
            NEXT_CLAN_ID.set(1);
            NEXT_BEAN_REQ_ID.set(1);
            ClanChatBeanService.resetCooldownsForTest();
        }
    }

    static int nextClanId() { return NEXT_CLAN_ID.getAndIncrement(); }
    static int nextBeanRequestId() { return NEXT_BEAN_REQ_ID.getAndIncrement(); }

    private static Path resolveClansDir() {
        if (ramOnlyTestMode) return null;
        if (overrideStoreDir != null) return overrideStoreDir;
        if (!PlayerAccount.hasSaveDir()) return null;
        return TlrServerMain.resolveDataFile("clans");
    }

    public static void loadAll() {
        AsyncStoreIoExecutor.flushAllSync(3000L);
        synchronized (CLAN_LOCK) {
            CLANS_BY_ID.clear();
            CLAN_NAME_INDEX.clear();
            DIRTY_CLAN_IDS.clear();
            LATEST_JSON_BY_CLAN.clear();
            Path dir = overrideStoreDir != null ? overrideStoreDir : TlrServerMain.resolveDataFile("clans");
            if (dir == null || !Files.isDirectory(dir)) return;
            int maxId = 0;
            try (DirectoryStream<Path> ds = Files.newDirectoryStream(dir, "clan_*.json")) {
                for (Path p : ds) {
                    ClanRecord c = readClanJson(p);
                    if (c == null || c.id <= 0 || c.name.isEmpty()) continue;
                    c.refreshSkillTiersCache();
                    CLANS_BY_ID.put(c.id, c);
                    CLAN_NAME_INDEX.put(c.name.toLowerCase(Locale.ROOT), c.id);
                    if (c.id > maxId) maxId = c.id;
                }
            } catch (Exception e) {
                System.err.println("[ClanDataStore] Failed to load clans: " + e.getMessage());
            }
            NEXT_CLAN_ID.set(Math.max(NEXT_CLAN_ID.get(), maxId + 1));
            System.out.println("[ClanDataStore] Loaded " + CLANS_BY_ID.size() + " clans from " + dir);
        }
    }

    static void markDirtyLocked(int clanId) {
        if (clanId > 0 && resolveClansDir() != null) DIRTY_CLAN_IDS.add(clanId);
    }

    static void markDeletedLocked(int clanId) {
        DIRTY_CLAN_IDS.remove(clanId);
        LATEST_JSON_BY_CLAN.put(clanId, "");
    }

    static String snapshotClanJsonLocked(ClanRecord c) {
        if (c == null || c.id <= 0 || resolveClansDir() == null) return null;
        DIRTY_CLAN_IDS.remove(c.id);
        String json = toJson(c);
        LATEST_JSON_BY_CLAN.put(c.id, json);
        return json;
    }

    static void writeClanJsonAsyncOrDirect(int clanId, String json) {
        if (clanId <= 0 || json == null) return;
        Path dir = resolveClansDir();
        if (dir != null) AsyncStoreIoExecutor.enqueueCoalesced("clan:" + clanId, () -> writeLatestClanJsonDirect(dir, clanId));
    }

    private static void writeLatestClanJsonDirect(Path dir, int clanId) { writeOrDeleteClanLocked(dir, clanId, null); }
    private static void writeClanJsonDirect(Path dir, int clanId, String json) { writeOrDeleteClanLocked(dir, clanId, json); }

    private static void writeOrDeleteClanLocked(Path dir, int clanId, String expectedJson) {
        synchronized (CLAN_IO_LOCKS.computeIfAbsent(clanId, k -> new Object())) {
            String latest = LATEST_JSON_BY_CLAN.get(clanId);
            if (latest == null) return;
            if ("".equals(latest)) {
                try {
                    Files.deleteIfExists(dir.resolve("clan_" + clanId + ".json"));
                    Files.deleteIfExists(dir.resolve("clan_" + clanId + ".json.tmp"));
                } catch (Exception e) { System.err.println("[ClanDataStore] Failed to delete clan #" + clanId + ": " + e.getMessage()); }
                return;
            }
            if (expectedJson != null && latest != expectedJson) return;
            try { PlayerSaveScheduler.writeAtomicUtf8(dir.resolve("clan_" + clanId + ".json"), latest); }
            catch (Exception e) { System.err.println("[ClanDataStore] Failed to save clan #" + clanId + ": " + e.getMessage()); }
        }
    }

    public static void flushDirtyClansIfDue(long nowMs) {
        if (nowMs - lastFlushAtMs < FLUSH_INTERVAL_MS) return;
        lastFlushAtMs = nowMs;
        flushDirtyClansNow(false);
    }

    static void flushDirtyClansNow(boolean direct) {
        if (DIRTY_CLAN_IDS.isEmpty()) return;
        Path dir = resolveClansDir();
        if (dir == null) { DIRTY_CLAN_IDS.clear(); return; }
        List<Integer> ids = new ArrayList<>();
        for (Integer id : DIRTY_CLAN_IDS) if (id != null && DIRTY_CLAN_IDS.remove(id)) ids.add(id);
        if (ids.isEmpty()) return;
        List<Map.Entry<Integer, String>> batch = new ArrayList<>(ids.size());
        synchronized (CLAN_LOCK) {
            for (int cid : ids) {
                String json = snapshotClanJsonLocked(CLANS_BY_ID.get(cid));
                if (json != null) batch.add(new AbstractMap.SimpleImmutableEntry<>(cid, json));
            }
        }
        for (Map.Entry<Integer, String> e : batch) {
            if (direct) writeClanJsonDirect(dir, e.getKey(), e.getValue());
            else writeClanJsonAsyncOrDirect(e.getKey(), e.getValue());
        }
    }

    public static void saveClan(ClanRecord c) {
        if (c == null || c.id <= 0) return;
        String json;
        synchronized (CLAN_LOCK) { json = snapshotClanJsonLocked(c); }
        writeClanJsonAsyncOrDirect(c.id, json);
    }

    public static void deleteClanFile(int clanId) {
        Path dir = resolveClansDir();
        if (dir == null || clanId <= 0) return;
        synchronized (CLAN_LOCK) { if (!CLANS_BY_ID.containsKey(clanId)) markDeletedLocked(clanId); }
        AsyncStoreIoExecutor.enqueueCoalesced("clan:" + clanId, () -> writeLatestClanJsonDirect(dir, clanId));
    }

    private static String toJson(ClanRecord c) {
        StringBuilder sb = new StringBuilder(2048);
        sb.append("{\n  \"id\": ").append(c.id).append(",\n  \"name\": ").append(PlayerAccount.q(c.name))
          .append(",\n  \"slogan\": ").append(PlayerAccount.q(c.slogan)).append(",\n  \"iconId\": ").append(c.iconId)
          .append(",\n  \"iconExpireMs\": ").append(c.iconExpireMs).append(",\n  \"level\": ").append(c.level)
          .append(",\n  \"contributionPoints\": ").append(c.contributionPoints)
          .append(",\n  \"namekBallPoints\": ").append(c.namekBallPoints).append(",\n  \"goldFund\": ").append(c.goldFund)
          .append(",\n  \"gemFund\": ").append(c.gemFund).append(",\n  \"createdAtMs\": ").append(c.createdAtMs)
          .append(",\n  \"members\": [");
        for (int i = 0; i < c.members.size(); i++) {
            if (i > 0) sb.append(",");
            ClanMember m = c.members.get(i);
            sb.append("{\"pid\":").append(m.playerId).append(",\"name\":").append(PlayerAccount.q(m.name))
              .append(",\"cls\":").append(m.classId).append(",\"lv\":").append(m.level).append(",\"role\":").append(m.role)
              .append(",\"spRole\":").append(m.specialRole).append(",\"gold\":").append(m.goldDonated)
              .append(",\"gem\":").append(m.gemDonated).append(",\"contrib\":").append(m.contribution)
              .append(",\"joined\":").append(m.joinedAtMs).append(",\"beanAt\":").append(m.lastBeanRequestMs).append("}");
        }
        sb.append("],\n  \"joinRequests\": [");
        for (int i = 0; i < c.joinRequests.size(); i++) {
            if (i > 0) sb.append(",");
            ClanJoinRequest r = c.joinRequests.get(i);
            sb.append("{\"pid\":").append(r.playerId).append(",\"name\":").append(PlayerAccount.q(r.name))
              .append(",\"cls\":").append(r.classId).append(",\"lv\":").append(r.level)
              .append(",\"pow\":").append(r.power).append(",\"at\":").append(r.requestedAtMs).append("}");
        }
        sb.append("],\n  \"notices\": [");
        for (int i = 0; i < c.notices.size(); i++) { if (i > 0) sb.append(","); sb.append(PlayerAccount.q(c.notices.get(i))); }
        sb.append("],\n  \"skills\": [");
        for (int i = 0; i < c.skills.size(); i++) {
            if (i > 0) sb.append(",");
            ClanSkillSlot sk = c.skills.get(i);
            sb.append("{\"slot\":").append(sk.slotIndex).append(",\"id\":").append(sk.skillId).append(",\"lv\":").append(sk.level).append("}");
        }
        sb.append("],\n  \"chestItems\": ").append(PlayerAccount.itemsToJson(c.chestItems)).append(",\n  \"beanRequests\": [");
        for (int i = 0; i < c.beanRequests.size(); i++) {
            if (i > 0) sb.append(",");
            ClanBeanRequest br = c.beanRequests.get(i);
            sb.append("{\"id\":").append(br.requestId).append(",\"pid\":").append(br.requesterId)
              .append(",\"name\":").append(PlayerAccount.q(br.requesterName)).append(",\"req\":").append(br.requestedCount)
              .append(",\"rec\":").append(br.receivedCount).append(",\"at\":").append(br.createdAtMs)
              .append(",\"exp\":").append(br.expiresAtMs).append("}");
        }
        return sb.append("]\n}\n").toString();
    }

    private static ClanRecord readClanJson(Path p) {
        try {
            JsonValue r = new JsonReader().parse(Files.readString(p, StandardCharsets.UTF_8));
            if (r == null) return null;
            ClanRecord c = new ClanRecord();
            c.id = r.getInt("id", 0); c.name = r.getString("name", ""); c.slogan = r.getString("slogan", "");
            c.iconId = Math.max(1, r.getInt("iconId", 1));
            c.iconTier = ClanIconSkillConfig.getIconTier(c.iconId);
            c.iconExpireMs = r.getLong("iconExpireMs", -1L);
            c.level = Math.max(1, Math.min(10, r.getInt("level", 1)));
            c.contributionPoints = Math.max(0L, r.getLong("contributionPoints", 0L));
            c.namekBallPoints = Math.max(0, r.getInt("namekBallPoints", 0));
            c.goldFund = Math.max(0L, r.getLong("goldFund", 0L)); c.gemFund = Math.max(0L, r.getLong("gemFund", 0L));
            c.createdAtMs = r.getLong("createdAtMs", 0L);

            JsonValue mems = r.get("members");
            if (mems != null) for (JsonValue v = mems.child; v != null; v = v.next) {
                ClanMember m = new ClanMember();
                m.playerId = v.getInt("pid", 0); m.name = v.getString("name", "");
                m.classId = (byte) Math.max(1, Math.min(5, v.getInt("cls", 1))); m.level = Math.max(1, v.getInt("lv", 1));
                m.role = (byte) Math.max(0, Math.min(2, v.getInt("role", ROLE_MEMBER)));
                m.specialRole = (byte) Math.max(-1, Math.min(2, v.getInt("spRole", TITLE_NONE)));
                m.goldDonated = Math.max(0L, v.getLong("gold", 0L)); m.gemDonated = Math.max(0L, v.getLong("gem", 0L));
                m.contribution = Math.max(0L, v.getLong("contrib", 0L));
                m.joinedAtMs = v.getLong("joined", 0L); m.lastBeanRequestMs = v.getLong("beanAt", 0L);
                if (m.playerId > 0) c.members.add(m);
            }
            JsonValue reqs = r.get("joinRequests");
            if (reqs != null) for (JsonValue v = reqs.child; v != null; v = v.next) {
                ClanJoinRequest jr = new ClanJoinRequest();
                jr.playerId = v.getInt("pid", 0); jr.name = v.getString("name", "");
                jr.classId = (byte) Math.max(1, Math.min(5, v.getInt("cls", 1))); jr.level = Math.max(1, v.getInt("lv", 1));
                jr.power = Math.max(0L, v.getLong("pow", 0L)); jr.requestedAtMs = v.getLong("at", 0L);
                if (jr.playerId > 0) c.joinRequests.add(jr);
            }
            JsonValue nots = r.get("notices");
            if (nots != null) for (JsonValue v = nots.child; v != null && c.notices.size() < MAX_NOTICES; v = v.next) {
                String s = v.asString();
                if (s != null && !s.isEmpty()) c.notices.add(s);
            }
            for (int i = c.notices.size() - 1; i >= 0; i--) c.chatHistory.addLast(new ChatEntry(0, "BANG HỘI", c.notices.get(i), c.createdAtMs));
            JsonValue sks = r.get("skills");
            if (sks != null) for (JsonValue v = sks.child; v != null; v = v.next) {
                int slot = v.getInt("slot", -1);
                if (slot >= 0 && slot < SKILL_COUNT) {
                    ClanSkillSlot s = c.skills.get(slot);
                    s.skillId = Math.max(1, Math.min(10, v.getInt("id", slot + 1)));
                    s.level = Math.max(0, Math.min(4, v.getInt("lv", 0)));
                }
            }
            PlayerAccount.readItemsJson(r.get("chestItems"), c.chestItems);
            JsonValue brs = r.get("beanRequests");
            if (brs != null) for (JsonValue v = brs.child; v != null; v = v.next) {
                ClanBeanRequest br = new ClanBeanRequest();
                br.requestId = v.getInt("id", nextBeanRequestId());
                br.requesterId = v.getInt("pid", 0);
                br.requesterName = v.getString("name", "");
                br.requestedCount = Math.max(1, Math.min(5, v.getInt("req", 5)));
                br.receivedCount = Math.max(0, v.getInt("rec", 0));
                br.createdAtMs = v.getLong("at", 0L);
                br.expiresAtMs = v.getLong("exp", 0L);
                if (br.requesterId > 0) c.beanRequests.add(br);
                if (br.requestId >= NEXT_BEAN_REQ_ID.get()) NEXT_BEAN_REQ_ID.set(br.requestId + 1);
            }
            return c;
        } catch (Exception e) { return null; }
    }
}
