package tlr.server;

import com.badlogic.gdx.utils.JsonReader;
import com.badlogic.gdx.utils.JsonValue;

import java.io.DataInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.*;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Hệ thống Mật Khẩu Cấp 2 (cmd=29, <= 340 dòng):
 *  - Khớp aqq (sub=0 Tạo), aqp (sub=1 Đổi), aqo (sub=2 Khóa/Mở khóa) & ady.db (aia.a=hasPass2, aia.b=isLocked).
 *  - Chỉ lưu saltHex + sha256Hex (KHÔNG lưu plaintext), tách STATE_LOCK khỏi IO_LOCK + saveSeq đơn điệu.
 *  - Brute-force guard: sai 5 lần khóa thử 60s; phiên đăng nhập mới luôn mặc định Đang khóa nếu đã đặt MK2.
 */
public final class Password2Manager {
    public static final int MAX_FAIL_ATTEMPTS = 5;
    public static final long LOCKOUT_DURATION_MS = 60_000L;

    private static final Object STATE_LOCK = new Object();
    private static final Object IO_LOCK = new Object();
    private static final SecureRandom RNG = new SecureRandom();

    private static final Map<Integer, Pass2Entry> ENTRIES = new HashMap<>();
    private static final Map<Integer, FailState> FAIL_STATES = new HashMap<>();
    private static final Set<Integer> SESSION_UNLOCKED = new HashSet<>();

    private static volatile boolean loaded = false;
    private static volatile boolean ramOnlyTestMode = false;
    private static volatile Path overrideStorageFile = null;
    private static long saveSeq = 0L;
    private static long lastWrittenSeq = 0L;
    private static final AtomicReference<Snapshot> LATEST_SNAP = new AtomicReference<>();

    static final class Pass2Entry {
        final String saltHex, hashHex;
        Pass2Entry(String saltHex, String hashHex) { this.saltHex = saltHex; this.hashHex = hashHex; }
    }

    private static final class FailState { int fails; long lockedUntilMs; }

    private static final class Snapshot {
        final Path path; final long seq; final String json;
        Snapshot(Path path, long seq, String json) { this.path = path; this.seq = seq; this.json = json; }
    }

    private Password2Manager() {}

    public static void setStorageFileForTest(Path file) {
        AsyncStoreIoExecutor.flushAllSync(3000L);
        synchronized (STATE_LOCK) {
            overrideStorageFile = file; ramOnlyTestMode = (file == null);
            ENTRIES.clear(); FAIL_STATES.clear(); SESSION_UNLOCKED.clear();
            saveSeq = 0L; lastWrittenSeq = 0L; LATEST_SNAP.set(null); loaded = true;
        }
    }

    static void resetSessionForTest() {
        synchronized (STATE_LOCK) { FAIL_STATES.clear(); SESSION_UNLOCKED.clear(); }
    }

    private static Path resolveStorageFile() {
        if (ramOnlyTestMode) return null;
        if (overrideStorageFile != null) return overrideStorageFile;
        return PlayerAccount.hasSaveDir() ? TlrServerMain.resolveDataFile("password2/pass2_store.json") : null;
    }

    public static void load() {
        AsyncStoreIoExecutor.flushAllSync(3000L);
        Path file = resolveStorageFile();
        Map<Integer, Pass2Entry> readMap = new HashMap<>();
        if (file != null) {
            synchronized (IO_LOCK) {
                if (Files.exists(file)) {
                    try {
                        String raw = Files.readString(file, StandardCharsets.UTF_8);
                        JsonValue root = (raw != null && !raw.trim().isEmpty()) ? new JsonReader().parse(raw) : null;
                        JsonValue entries = root != null ? root.get("entries") : null;
                        if (entries != null) {
                            for (JsonValue v = entries.child; v != null; v = v.next) {
                                int pid = v.getInt("pid", 0);
                                String salt = v.getString("salt", ""), hash = v.getString("hash", "");
                                if (pid > 0 && !salt.isEmpty() && !hash.isEmpty()) readMap.put(pid, new Pass2Entry(salt, hash));
                            }
                        }
                    } catch (Exception e) {
                        System.err.println("[Password2Manager] Failed to load pass2_store.json: " + e.getMessage());
                    }
                }
            }
        }
        synchronized (STATE_LOCK) {
            ENTRIES.clear(); ENTRIES.putAll(readMap);
            SESSION_UNLOCKED.clear(); FAIL_STATES.clear(); loaded = true;
        }
    }

    private static void ensureLoaded() { if (!loaded) load(); }

    public static boolean hasPass2(int playerId) {
        if (playerId <= 0) return false;
        ensureLoaded();
        synchronized (STATE_LOCK) { return ENTRIES.containsKey(playerId); }
    }

    public static boolean isLocked(int playerId) {
        if (!FeatureFlags.ENABLE_PASSWORD2 || playerId <= 0) return false;
        ensureLoaded();
        synchronized (STATE_LOCK) { return ENTRIES.containsKey(playerId) && !SESSION_UNLOCKED.contains(playerId); }
    }

    public static boolean rejectIfLocked(PlayerAccount p, String actionLabel) {
        if (!FeatureFlags.ENABLE_PASSWORD2 || p == null || !isLocked(p.playerId)) return false;
        String act = (actionLabel != null && !actionLabel.trim().isEmpty()) ? actionLabel.trim() : "thực hiện thao tác này";
        toast(p, "Tài khoản đang khóa Mật khẩu cấp 2! Vui lòng mở khóa (Cài đặt -> Mật khẩu cấp 2) trước khi " + act + ".");
        return true;
    }

    public static void onPlayerOnline(PlayerAccount p) {
        if (!FeatureFlags.ENABLE_PASSWORD2 || p == null || !p.hasCharacter) return;
        ensureLoaded();
        boolean has;
        synchronized (STATE_LOCK) { SESSION_UNLOCKED.remove(p.playerId); has = ENTRIES.containsKey(p.playerId); }
        sendStatus(p, has, has);
    }

    public static void onPlayerDisconnect(PlayerAccount p) {
        if (p == null) return;
        synchronized (STATE_LOCK) { SESSION_UNLOCKED.remove(p.playerId); }
    }

    public static void handleCmd29(PlayerAccount p, DataInputStream in) throws IOException {
        handleCmd29At(p, in, System.currentTimeMillis());
    }

    static void handleCmd29At(PlayerAccount p, DataInputStream in, long nowMs) throws IOException {
        if (!FeatureFlags.ENABLE_PASSWORD2 || p == null || !p.hasCharacter || in == null) return;
        ensureLoaded();
        byte sub = in.readByte();
        if (sub == 0) handleCreate(p, in.readUTF(), in.readUTF(), in.readUTF());
        else if (sub == 1) handleChange(p, in.readUTF(), in.readUTF(), in.readUTF(), nowMs);
        else if (sub == 2) handleToggleLock(p, in.readUTF(), nowMs);
    }

    private static void handleCreate(PlayerAccount p, String accPass, String newPass2, String confirmPass2) {
        if (hasPass2(p.playerId)) {
            toast(p, "Tài khoản đã có mật khẩu cấp 2!");
            sendStatus(p, true, isLocked(p.playerId));
            return;
        }
        if (accPass == null || p.password == null || !constantTimeEquals(p.password, accPass)) {
            toast(p, "Mật khẩu tài khoản hiện tại không chính xác!"); return;
        }
        String clean2 = newPass2 != null ? newPass2.trim() : "";
        String conf2 = confirmPass2 != null ? confirmPass2.trim() : "";
        if (!isValidPass2Format(clean2)) { toast(p, "Mật khẩu cấp 2 phải gồm đúng 6 chữ số (0-9)!"); return; }
        if (!clean2.equals(conf2)) { toast(p, "Xác nhận mật khẩu cấp 2 không trùng khớp!"); return; }
        Pass2Entry entry = createHashedEntry(clean2);
        Snapshot snap = null;
        boolean duplicate = false;
        synchronized (STATE_LOCK) {
            if (ENTRIES.containsKey(p.playerId)) {
                duplicate = true;
            } else {
                ENTRIES.put(p.playerId, entry);
                SESSION_UNLOCKED.add(p.playerId);
                FAIL_STATES.remove(p.playerId);
                snap = captureSnapshotLocked();
            }
        }
        if (duplicate) { toast(p, "Tài khoản đã có mật khẩu cấp 2!"); return; }
        writeAtomicOutsideLock(snap);
        sendStatus(p, true, false);
        toast(p, "Tạo mật khẩu cấp 2 thành công!");
    }

    private static void handleChange(PlayerAccount p, String oldPass2, String newPass2, String confirmPass2, long nowMs) {
        String oldClean = oldPass2 != null ? oldPass2.trim() : "";
        String newClean = newPass2 != null ? newPass2.trim() : "";
        String confClean = confirmPass2 != null ? confirmPass2.trim() : "";
        if (!isValidPass2Format(newClean)) { toast(p, "Mật khẩu cấp 2 mới phải gồm đúng 6 chữ số (0-9)!"); return; }
        if (!newClean.equals(confClean)) { toast(p, "Xác nhận mật khẩu cấp 2 mới không trùng khớp!"); return; }
        String err;
        boolean lockedNow = false;
        Snapshot snap = null;
        synchronized (STATE_LOCK) {
            err = verifyPass2Locked(p.playerId, oldClean, nowMs);
            if (err == null) {
                ENTRIES.put(p.playerId, createHashedEntry(newClean));
                lockedNow = !SESSION_UNLOCKED.contains(p.playerId);
                snap = captureSnapshotLocked();
            }
        }
        if (err != null) { toast(p, err); return; }
        writeAtomicOutsideLock(snap);
        sendStatus(p, true, lockedNow);
        toast(p, "Đổi mật khẩu cấp 2 thành công!");
    }

    private static void handleToggleLock(PlayerAccount p, String pass2, long nowMs) {
        String clean = pass2 != null ? pass2.trim() : "";
        String err;
        boolean newLockedState = true;
        synchronized (STATE_LOCK) {
            err = verifyPass2Locked(p.playerId, clean, nowMs);
            if (err == null) {
                newLockedState = SESSION_UNLOCKED.contains(p.playerId);
                if (newLockedState) SESSION_UNLOCKED.remove(p.playerId);
                else SESSION_UNLOCKED.add(p.playerId);
            }
        }
        if (err != null) { toast(p, err); return; }
        sendStatus(p, true, newLockedState);
        toast(p, newLockedState ? "Đã khóa bảo vệ Mật khẩu cấp 2!" : "Đã mở khóa Mật khẩu cấp 2!");
    }

    private static String verifyPass2Locked(int playerId, String candidate, long nowMs) {
        Pass2Entry entry = ENTRIES.get(playerId);
        if (entry == null) return "Bạn chưa tạo mật khẩu cấp 2!";
        FailState fs = FAIL_STATES.computeIfAbsent(playerId, k -> new FailState());
        if (fs.lockedUntilMs > nowMs) {
            long rem = Math.max(1L, (fs.lockedUntilMs - nowMs + 999L) / 1000L);
            return "Bạn nhập sai quá " + MAX_FAIL_ATTEMPTS + " lần! Vui lòng chờ " + rem + "s.";
        }
        if (fs.lockedUntilMs > 0L && nowMs >= fs.lockedUntilMs) { fs.fails = 0; fs.lockedUntilMs = 0L; }
        if (constantTimeEquals(entry.hashHex, sha256Hex(entry.saltHex + ":" + candidate))) {
            FAIL_STATES.remove(playerId);
            return null;
        }
        fs.fails++;
        if (fs.fails >= MAX_FAIL_ATTEMPTS) {
            fs.lockedUntilMs = nowMs + LOCKOUT_DURATION_MS;
            return "Sai mật khẩu cấp 2 quá " + MAX_FAIL_ATTEMPTS + " lần! Tạm khóa thử trong 60 giây.";
        }
        return "Mật khẩu cấp 2 không đúng! (Còn " + (MAX_FAIL_ATTEMPTS - fs.fails) + " lần thử)";
    }

    private static boolean isValidPass2Format(String s) {
        if (s == null || s.length() != 6) return false;
        for (int i = 0; i < 6; i++) if (s.charAt(i) < '0' || s.charAt(i) > '9') return false;
        return true;
    }

    private static Pass2Entry createHashedEntry(String rawPass2) {
        byte[] salt = new byte[16]; RNG.nextBytes(salt);
        String saltHex = toHex(salt);
        return new Pass2Entry(saltHex, sha256Hex(saltHex + ":" + rawPass2));
    }

    private static String sha256Hex(String input) {
        try { return toHex(MessageDigest.getInstance("SHA-256").digest(input.getBytes(StandardCharsets.UTF_8))); }
        catch (Exception e) { throw new IllegalStateException("SHA-256 unavailable", e); }
    }

    private static String toHex(byte[] bytes) {
        char[] hex = "0123456789abcdef".toCharArray(), out = new char[bytes.length * 2];
        for (int i = 0; i < bytes.length; i++) {
            int v = bytes[i] & 0xFF; out[i * 2] = hex[v >>> 4]; out[i * 2 + 1] = hex[v & 0x0F];
        }
        return new String(out);
    }

    private static boolean constantTimeEquals(String a, String b) {
        return a != null && b != null && MessageDigest.isEqual(a.getBytes(StandardCharsets.UTF_8), b.getBytes(StandardCharsets.UTF_8));
    }

    private static Snapshot captureSnapshotLocked() {
        Path file = resolveStorageFile();
        if (file == null) return null;
        StringBuilder sb = new StringBuilder(512).append("{\n  \"entries\": [\n");
        boolean first = true;
        for (Map.Entry<Integer, Pass2Entry> e : ENTRIES.entrySet()) {
            if (!first) sb.append(",\n");
            first = false;
            sb.append("    {\"pid\":").append(e.getKey()).append(",\"salt\":").append(PlayerAccount.q(e.getValue().saltHex))
              .append(",\"hash\":").append(PlayerAccount.q(e.getValue().hashHex)).append('}');
        }
        return new Snapshot(file, ++saveSeq, sb.append("\n  ]\n}\n").toString());
    }

    private static void writeAtomicOutsideLock(Snapshot snap) {
        if (snap == null || snap.path == null || snap.json == null) return;
        LATEST_SNAP.accumulateAndGet(snap, (c, n) -> (c == null || n.seq > c.seq) ? n : c);
        AsyncStoreIoExecutor.enqueueCoalesced("password2", Password2Manager::flushLatestSnap);
    }

    private static void flushLatestSnap() {
        Snapshot snap = LATEST_SNAP.get();
        if (snap == null || snap.path == null || snap.json == null) return;
        synchronized (IO_LOCK) {
            if (snap.seq <= lastWrittenSeq) return;
            lastWrittenSeq = snap.seq;
            try { PlayerSaveScheduler.writeAtomicUtf8(snap.path, snap.json); }
            catch (Exception e) { System.err.println("[Password2Manager] Failed to save pass2_store.json: " + e.getMessage()); }
        }
    }

    private static void sendStatus(PlayerAccount p, boolean hasPass2, boolean isLocked) {
        if (p == null || p.conn == null || !p.conn.isConnected()) return;
        PacketWriter.send(p.conn, 29, out -> { out.writeByte(0); out.writeBoolean(hasPass2); out.writeBoolean(isLocked); });
    }

    private static void toast(PlayerAccount p, String msg) {
        if (p != null && p.conn != null && p.conn.isConnected() && msg != null && !msg.isEmpty()) PacketWriter.sendToast(p.conn, msg);
    }
}
