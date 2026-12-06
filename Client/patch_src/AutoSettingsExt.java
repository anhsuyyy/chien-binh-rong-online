import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Preferences;

/**
 * Extended Auto Settings (Né Boss / Đánh Quái / Đánh Boss / Loại quái tàn sát):
 *  - Persisted locally in LibGDX Preferences ("tlr_auto_ext") AND synced with Server (cmd=3 sub=20 & cmd=92 sub=97)
 *    so user settings NEVER reset across logins or restarts!
 *  - Provides cmd=3 sub=21 helper to request an instant switch to a Boss-free zone when Né Boss detects a Boss.
 */
public final class AutoSettingsExt {
    private static final String PREFS_NAME = "tlr_auto_ext";
    private static boolean loadedLocal = false;

    public static boolean avoidBoss = false;
    public static boolean attackMob = true;
    public static boolean attackBoss = true;
    public static int targetMobTemplateId = -1;

    private AutoSettingsExt() {
    }

    private static String keySuffix() {
        try {
            if (abh.aa() != null && abh.aa().a > 0) {
                return "_" + abh.aa().a;
            }
        } catch (Throwable ignored) {
        }
        return "";
    }

    public static void ensureLoaded() {
        if (loadedLocal) return;
        loadedLocal = true;
        try {
            Preferences p = Gdx.app.getPreferences(PREFS_NAME);
            String suf = keySuffix();
            avoidBoss = p.getBoolean("avoidBoss" + suf, p.getBoolean("avoidBoss", false));
            attackMob = p.getBoolean("attackMob" + suf, p.getBoolean("attackMob", true));
            attackBoss = p.getBoolean("attackBoss" + suf, p.getBoolean("attackBoss", true));
            targetMobTemplateId = p.getInteger("mobTpl" + suf, p.getInteger("mobTpl", -1));
        } catch (Throwable ignored) {
        }
    }

    public static void applyServerSync(boolean sAvoidBoss, boolean sAttackMob, boolean sAttackBoss, int sMobTplId) {
        loadedLocal = true;
        avoidBoss = sAvoidBoss;
        attackMob = sAttackMob;
        attackBoss = sAttackBoss;
        targetMobTemplateId = sMobTplId;
        saveLocalOnly();
    }

    public static void saveLocalOnly() {
        try {
            Preferences p = Gdx.app.getPreferences(PREFS_NAME);
            String suf = keySuffix();
            p.putBoolean("avoidBoss", avoidBoss);
            p.putBoolean("attackMob", attackMob);
            p.putBoolean("attackBoss", attackBoss);
            p.putInteger("mobTpl", targetMobTemplateId);
            if (!suf.isEmpty()) {
                p.putBoolean("avoidBoss" + suf, avoidBoss);
                p.putBoolean("attackMob" + suf, attackMob);
                p.putBoolean("attackBoss" + suf, attackBoss);
                p.putInteger("mobTpl" + suf, targetMobTemplateId);
            }
            p.flush();
        } catch (Throwable ignored) {
        }
    }

    public static void saveAndSyncServer() {
        saveLocalOnly();
        try {
            aee pkt = new aee(3);
            pkt.b(20);
            pkt.a(avoidBoss);
            pkt.a(attackMob);
            pkt.a(attackBoss);
            pkt.d(targetMobTemplateId);
            adz.a().b().a(pkt);
            pkt.r();
        } catch (Throwable ignored) {
        }
    }

    public static void requestSafeBossFreeZone() {
        try {
            aee pkt = new aee(3);
            pkt.b(21);
            adz.a().b().a(pkt);
            pkt.r();
        } catch (Throwable ignored) {
        }
    }
}
