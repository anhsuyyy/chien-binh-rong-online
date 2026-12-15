package tlr.server;

import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;

/** Băm và xác thực mật khẩu tài khoản bằng PBKDF2WithHmacSHA256 (tương thích plaintext cũ & tự nâng cấp khi đăng nhập). */
public final class PasswordAuthHelper {
    public static final String PREFIX = "pbkdf2$";
    public static final int DEFAULT_ITERATIONS = 65_536;
    public static final int MIN_ITERATIONS = 10_000;
    public static final int MAX_ITERATIONS = 500_000;
    public static final int SALT_BYTES = 16;
    public static final int KEY_BITS = 256;
    public static final int MAX_PASSWORD_LENGTH = 128;

    private static final String ALGORITHM = "PBKDF2WithHmacSHA256";
    private static final SecureRandom RNG = new SecureRandom();

    private static final class ParsedHash {
        final int iterations; final byte[] salt, hash;
        ParsedHash(int iterations, byte[] salt, byte[] hash) { this.iterations = iterations; this.salt = salt; this.hash = hash; }
    }

    private PasswordAuthHelper() {}

    public static boolean isHashed(String stored) { return parseHash(stored) != null; }

    public static String hashPassword(String rawPassword) {
        if (rawPassword == null || rawPassword.isEmpty()) throw new IllegalArgumentException("Password must not be null or empty");
        if (rawPassword.length() > MAX_PASSWORD_LENGTH) throw new IllegalArgumentException("Password exceeds max length " + MAX_PASSWORD_LENGTH);
        byte[] salt = new byte[SALT_BYTES]; RNG.nextBytes(salt);
        byte[] hash = deriveKey(rawPassword, salt, DEFAULT_ITERATIONS);
        Base64.Encoder enc = Base64.getEncoder();
        return PREFIX + DEFAULT_ITERATIONS + "$" + enc.encodeToString(salt) + "$" + enc.encodeToString(hash);
    }

    public static boolean verifyPassword(String rawInput, String stored) {
        if (rawInput == null || stored == null || rawInput.isEmpty() || stored.isEmpty() || rawInput.length() > MAX_PASSWORD_LENGTH) return false;
        if (stored.startsWith(PREFIX)) {
            ParsedHash parsed = parseHash(stored);
            if (parsed == null) return false;
            return MessageDigest.isEqual(deriveKey(rawInput, parsed.salt, parsed.iterations), parsed.hash);
        }
        return MessageDigest.isEqual(rawInput.getBytes(StandardCharsets.UTF_8), stored.getBytes(StandardCharsets.UTF_8));
    }

    public static boolean verifyAndMigrate(PlayerAccount acc, String rawInput) {
        if (acc == null) return false;
        synchronized (acc) {
            if (!verifyPassword(rawInput, acc.password)) return false;
            if (!isHashed(acc.password)) {
                acc.password = hashPassword(rawInput);
                PlayerSaveScheduler.requestUrgentSave(acc);
            }
            return true;
        }
    }

    private static ParsedHash parseHash(String stored) {
        if (stored == null || !stored.startsWith(PREFIX)) return null;
        String[] parts = stored.split("\\$", -1);
        if (parts.length != 4 || !"pbkdf2".equals(parts[0]) || parts[1].isEmpty() || parts[1].length() > 7) return null;
        for (int i = 0; i < parts[1].length(); i++) if (parts[1].charAt(i) < '0' || parts[1].charAt(i) > '9') return null;
        int iterations = Integer.parseInt(parts[1]);
        if (iterations < MIN_ITERATIONS || iterations > MAX_ITERATIONS || parts[2].isEmpty() || parts[3].isEmpty()) return null;
        try {
            Base64.Decoder dec = Base64.getDecoder();
            byte[] salt = dec.decode(parts[2]), hash = dec.decode(parts[3]);
            return (salt.length >= SALT_BYTES && hash.length == (KEY_BITS / 8)) ? new ParsedHash(iterations, salt, hash) : null;
        } catch (IllegalArgumentException e) { return null; }
    }

    private static byte[] deriveKey(String rawPassword, byte[] salt, int iterations) {
        PBEKeySpec spec = new PBEKeySpec(rawPassword.toCharArray(), salt, iterations, KEY_BITS);
        try { return SecretKeyFactory.getInstance(ALGORITHM).generateSecret(spec).getEncoded(); }
        catch (Exception e) { throw new IllegalStateException("PBKDF2WithHmacSHA256 derivation failed", e); }
        finally { spec.clearPassword(); }
    }

    private static void check(boolean cond, String msg) { if (!cond) throw new IllegalStateException("PASSWORD_AUTH_SMOKE_FAIL: " + msg); }

    private static DataInputStream cmd29CreatePkt(String accPass, String p2) throws IOException {
        ByteArrayOutputStream baos = new ByteArrayOutputStream(64);
        try (DataOutputStream dos = new DataOutputStream(baos)) { dos.writeByte(0); dos.writeUTF(accPass); dos.writeUTF(p2); dos.writeUTF(p2); }
        return new DataInputStream(new ByteArrayInputStream(baos.toByteArray()));
    }

    public static void verifySmokeTests() throws Exception {
        String h1 = hashPassword("Abc12345"), h2 = hashPassword("Abc12345");
        check(h1.startsWith("pbkdf2$65536$") && h2.startsWith("pbkdf2$65536$") && !h1.equals(h2), "Hash phải có tiền tố pbkdf2$65536$ & salt duy nhất");
        check(!h1.contains("Abc12345") && isHashed(h1) && isHashed(h2), "Hash không chứa plaintext");
        String fakeHash = "pbkdf2$10000$AA==$AA==";
        String reHashed = hashPassword(fakeHash);
        check(reHashed.startsWith("pbkdf2$65536$") && !reHashed.equals(fakeHash) && verifyPassword(fakeHash, reHashed),
            "hashPassword phải luôn băm mới input có tiền tố pbkdf2$ với salt 16-byte ngẫu nhiên");

        boolean threwEmpty = false, threwNull = false, threwLong = false;
        try { hashPassword(""); } catch (IllegalArgumentException e) { threwEmpty = true; }
        try { hashPassword(null); } catch (IllegalArgumentException e) { threwNull = true; }
        String longPass = "a".repeat(200);
        try { hashPassword(longPass); } catch (IllegalArgumentException e) { threwLong = true; }
        check(threwEmpty && threwNull && threwLong, "hashPassword phải từ chối null/empty/vượt quá MAX_PASSWORD_LENGTH");
        check(!verifyPassword(longPass, h1) && !verifyPassword(longPass, longPass), "verifyPassword phải từ chối mật khẩu 200 ký tự");

        check(verifyPassword("Abc12345", h1) && verifyPassword("Abc12345", h2), "verifyPassword phải nhận đúng mật khẩu");
        check(!verifyPassword("WrongPass", h1) && !verifyPassword("", h1) && !verifyPassword(null, h1) && !verifyPassword("Abc12345", null) && !verifyPassword("Abc12345", ""), "Từ chối sai/rỗng/null");
        String b64 = Base64.getEncoder().encodeToString(new byte[SALT_BYTES]);
        for (String bad : new String[]{"pbkdf2$99999999$" + b64 + "$" + b64, "pbkdf2$9999$" + b64 + "$" + b64, "pbkdf2$abc$" + b64 + "$" + b64,
                "pbkdf2$65536$!notb64!$" + b64, "pbkdf2$65536$$" + b64, "pbkdf2$65536$" + b64 + "$", "pbkdf2$65536$" + b64,
                "pbkdf2$65536$" + b64 + "$AAAA$BBBB"}) {
            check(!verifyPassword("Abc12345", bad) && !isHashed(bad), "Phải từ chối chuỗi lỗi/DoS: " + bad);
        }
        String badShortSalt = Base64.getEncoder().encodeToString(new byte[SALT_BYTES - 1]);
        String validHashB64 = Base64.getEncoder().encodeToString(new byte[KEY_BITS / 8]);
        check(!isHashed("pbkdf2$65536$" + badShortSalt + "$" + validHashB64)
            && !verifyPassword("Abc12345", "pbkdf2$65536$" + badShortSalt + "$" + validHashB64),
            "parseHash phải từ chối salt ngắn hơn 16 byte");
        check(!isHashed("pbkdf2$65536$" + b64 + "$AAAA") && !verifyPassword("Abc12345", "pbkdf2$65536$" + b64 + "$AAAA"),
            "verifyPassword phải từ chối hash bị cắt cụt");
        check(!isHashed("legacyPlain") && verifyPassword("legacyPlain", "legacyPlain") && !verifyPassword("other", "legacyPlain"), "Tương thích plaintext");

        PlayerAccount acc = new PlayerAccount(); acc.username = "__pw_migrate_test__"; acc.password = "Legacy99";
        check(!verifyAndMigrate(acc, "WrongPass") && "Legacy99".equals(acc.password), "Sai mật khẩu không được migrate");
        check(verifyAndMigrate(acc, "Legacy99") && isHashed(acc.password), "Đúng mật khẩu phải tự động nâng cấp sang PBKDF2");
        String migrated = acc.password;
        check(verifyPassword("Legacy99", migrated) && verifyAndMigrate(acc, "Legacy99") && migrated.equals(acc.password), "Giữ nguyên hash sau migrate");

        Password2Manager.setStorageFileForTest(null);
        PlayerAccount p2Acc = new PlayerAccount(); p2Acc.username = "__pw2_hash_test__";
        p2Acc.initCharacter("Pw2HashTester", 1); p2Acc.playerId = 889901; p2Acc.password = hashPassword("Secret123");
        try {
            Password2Manager.handleCmd29At(p2Acc, cmd29CreatePkt("WrongPass", "123456"), 1_700_000_000_000L);
            check(!Password2Manager.hasPass2(p2Acc.playerId), "Password2Manager phải từ chối sai mật khẩu tài khoản PBKDF2");
            Password2Manager.handleCmd29At(p2Acc, cmd29CreatePkt("Secret123", "123456"), 1_700_000_001_000L);
            check(Password2Manager.hasPass2(p2Acc.playerId), "Password2Manager phải chấp nhận đúng mật khẩu tài khoản PBKDF2");
        } finally { Password2Manager.onPlayerDisconnect(p2Acc); Password2Manager.setStorageFileForTest(null); }
    }
}
