import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.math.MathUtils;
import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.math.Vector3;
import com.badlogic.gdx.utils.Array;
import space.earlygrey.shapedrawer.ShapeDrawer;

public final class V2SkillEngine {
    public static final int SKILL_KAMEJOKO_V2 = 33;   // Trái Đất: Hào quang Khí Trắng bay (175..179), Cầu & Đạn Xanh dương
    public static final int SKILL_GALICK_HO_V2 = 34;  // Namek: Hào quang Xanh lá (157..160), Dáng 1314/1315, Cầu & Đạn Tím
    public static final int SKILL_MASENKO_V2 = 35;    // Xayda: Hào quang Vàng (129..132), Dáng 1305/1306 (2 cầu) -> 1312/1313
    public static final int SKILL_KAIOKEN_NRO = 40;   // Trái Đất: Kaioken 7 cấp chuẩn NRO + Hào quang Tinh Linh Rồng (15..18)
    public static final int SKILL_DCTT_NRO = 41;      // Trái Đất: Dịch chuyển tức thời NRO (tàn ảnh + chớp nổ + sao choáng)
    public static final int SKILL_THOI_MIEN_NRO = 42; // Trái Đất: Thôi miên NRO (sóng xoắn ốc + Zzz đỏ NRO)
    public static final int SKILL_DE_TRUNG_NRO = 43;  // Namếc: Đẻ trứng & MobMe 7 cấp NRO ({8,11,32,25,43,49,50})
    public static final int SKILL_LIEN_HOAN_NRO = 44; // Namếc: Liên hoàn 7 cấp chuẩn NRO (Pose riêng + sóng quyền cước)
    public static final int SKILL_SOCOLA_NRO = 45;    // Namếc: Biến Sôcôla NRO (tia hồng + hóa hình thanh Sôcôla #4133)
    public static final int SKILL_HUYT_SAO_NRO = 46;  // Xayda: Huýt sáo NRO (nốt nhạc eff_39 + tăng MaxHP%)
    public static final int SKILL_TROI_NRO = 47;      // Xayda: Trói NRO (lưới năng lượng hồng/vàng eff_32 khóa mục tiêu)
    public static final int QCKK_CHARGE_MS = 4000;
    public static final int MAKANKOSAPPO_CHARGE_MS = 3000;
    public static final int BOM_CHARGE_MS = 2000;

    // 7 New NRO Skills Sprites (6-digit 5KKKSS convention: 5040xx..5047xx)
    private static final int LH_POSE_EMERALD      = 504401;
    private static final int LH_POSE_GOLDLIME     = 504402;
    private static final int LH_POSE_DASH         = 504403;
    private static final int LH_WAVE_HORIZ        = 504404;
    private static final int LH_WAVE_UP           = 504405;
    private static final int LH_WAVE_CRESCENT     = 504406;
    private static final int LH_COMET_UP_R        = 504407;
    private static final int LH_COMET_DN_R        = 504408;
    private static final int LH_SPHERE_EMERALD    = 504409;

    private static final int SOCOLA_BAR_ICON      = 504501; // #45 Biến Sôcôla Bar
    private static final int[] TROI_WEB_ICONS     = {504701, 504702}; // #47 Trói Spider-Web rings
    private static final int[] HUYT_SAO_NOTES     = {504601, 504602, 504603}; // #46 Huýt sáo musical notes
    private static final int[] SLEEP_Z_ICONS      = {504201, 504202, 504203}; // #42 Thôi miên red Zzz
    private static final int HYPNO_SPIRAL_ICON    = 504204;
    private static final int[] EGG_LAY_ICONS      = {504301, 504302, 504303, 504304, 504305}; // #43 Đẻ trứng
    private static final int[] EGG_HATCH_ICONS    = {504306, 504307, 504308}; // #43 Trứng nở
    // Full 9-pose NRO MobMe sprite sets per level (504310..504372 = 7 levels * 9 poses [f1..f9]: 0..2 fly, 3..5 melee claw, 6..8 blast)
    private static final int MOBME_FULL_POSE_BASE = 504310;
    // Full 7-level unique NRO MonsterDarts (504373..504393 = 7 levels * 3 animated frames: dartType 12, 28, 15, 34, 43, 46, 48)
    private static final int MOBME_DART_BASE      = 504373;
    private static final int[] TDHS_STUN_RING     = {700037, 700038, 700039, 700040}; // Native TLR Thái Dương Hạ San stun ring!

    // 100% Built-in Tinh Linh Rồng HD icon sequences (mapped to 6-digit 7xxxxx engine band)
    // #33 Trái Đất: Flying White Ki Aura (700175..700179) + Steady Blue Charge Ball (700203..700206) + Blue Dart (700300..700303)
    private static final int[] EARTH_WHITE_AURA   = {700175, 700176, 700177, 700178, 700179};
    private static final int[] KAIOKEN_RED_AURA   = {700015, 700016, 700017, 700018};
    private static final int[] BLUE_CHARGE_BALL   = {700203, 700204, 700205, 700206};
    private static final int[] BLUE_DART_FRAMES   = {700300, 700301, 700302, 700303};

    // #40 Kaioken NRO HD Pose & VFX Icons (504001..504014)
    private static final int KAIOKEN_POSE_RED       = 504001;
    private static final int KAIOKEN_POSE_ORANGE    = 504002;
    private static final int KAIOKEN_POSE_DASH      = 504003;
    private static final int KAIOKEN_SPHERE_RED     = 504004;
    private static final int KAIOKEN_SPHERE_ORANGE  = 504005;
    private static final int KAIOKEN_BURST_UP_R     = 504006;
    private static final int KAIOKEN_WAVE_HORIZ     = 504007;
    private static final int KAIOKEN_WAVE_UP        = 504008;
    private static final int KAIOKEN_WAVE_CRESCENT  = 504009;
    private static final int KAIOKEN_COMET_UP_R     = 504010;
    private static final int KAIOKEN_COMET_DN_R     = 504011;
    private static final int KAIOKEN_BURST_DN_R     = 504012;
    private static final int KAIOKEN_OOZARU_RED     = 504013;
    private static final int KAIOKEN_OOZARU_GOLD    = 504014;

    // #34 Masenko V2 (Namek): Green Flame Aura (700157..700160) + Purple Charge Ball (700098..700102) + Centered Lightning Spark (700762..700766) + Purple Dart (700094..700097)
    private static final int[] NAMEK_GREEN_AURA     = {700157, 700158, 700159, 700160};
    private static final int[] PURPLE_CHARGE_BALL   = {700098, 700099, 700100, 700101, 700102};
    private static final int[] MAKANKO_SPARK_FRAMES = {700762, 700763, 700764, 700765, 700766};
    private static final float[] MAKANKO_SPARK_DX   = {2.0f, 12.0f, -0.5f, -1.1f, -6.5f};
    private static final float[] MAKANKO_SPARK_DY   = {3.7f, 1.1f, 7.0f, 8.0f, 2.4f};
    private static final int[] PURPLE_DART_FRAMES   = {700094, 700095, 700096, 700097};

    // #35 Xayda: Gold SSJ Aura (700129..700132) + 2x Steady Full Gold Lightning Orbs (700425..700427) + Gold Dart (700416..700419)
    private static final int[] XAYDA_GOLD_AURA    = {700129, 700130, 700131, 700132};
    private static final int[] GOLD_CHARGE_BALL   = {700425, 700426, 700427};
    private static final int[] GOLD_DART_FRAMES   = {700416, 700417, 700418, 700419};

    private static final int[] EXPLODE_FRAMES     = {700108, 700109, 700110, 700111, 700112};

    // 3-tier scale progression across ALL 3 PHASES (Charge Sphere + Flying Dart + Impact Explosion):
    // Lv.1-3 = 40% (0.40f), Lv.4-6 = 70% (0.70f), Lv.7 = 100% (1.00f)
    private static final float[] DART_SCALE_BY_LEVEL = {
        0.40f, 0.40f, 0.40f, 0.70f, 0.70f, 0.70f, 1.00f
    };

    // Authentic NR_skill (update_data/skill) stand & fly frame counts per level (Lv.1..7):
    private static final float[] EARTH_PREP_GROUND  = {0.12f, 0.16f, 0.26f, 0.28f, 0.44f, 0.38f, 0.45f};
    private static final float[] EARTH_TOTAL_GROUND = {0.24f, 0.28f, 0.38f, 0.40f, 0.56f, 0.50f, 0.58f};
    private static final float[] EARTH_PREP_AIR     = {0.12f, 0.16f, 0.20f, 0.28f, 0.24f, 0.22f, 0.26f};
    private static final float[] EARTH_TOTAL_AIR    = {0.24f, 0.28f, 0.32f, 0.40f, 0.36f, 0.34f, 0.38f};

    private static final float[] NAMEK_PREP_GROUND  = {0.11f, 0.26f, 0.26f, 0.28f, 0.28f, 0.28f, 0.24f};
    private static final float[] NAMEK_TOTAL_GROUND = {0.22f, 0.38f, 0.38f, 0.40f, 0.40f, 0.40f, 0.36f};
    private static final float[] NAMEK_PREP_AIR     = {0.11f, 0.16f, 0.12f, 0.16f, 0.21f, 0.24f, 0.24f};
    private static final float[] NAMEK_TOTAL_AIR    = {0.22f, 0.28f, 0.24f, 0.28f, 0.33f, 0.36f, 0.36f};

    private static final float[] XAYDA_PREP_GROUND  = {0.16f, 0.19f, 0.24f, 0.22f, 0.22f, 0.30f, 0.42f};
    private static final float[] XAYDA_TOTAL_GROUND = {0.28f, 0.31f, 0.36f, 0.34f, 0.34f, 0.44f, 0.55f};
    private static final float[] XAYDA_PREP_AIR     = {0.16f, 0.19f, 0.17f, 0.17f, 0.22f, 0.22f, 0.24f};
    private static final float[] XAYDA_TOTAL_AIR    = {0.28f, 0.31f, 0.29f, 0.29f, 0.34f, 0.34f, 0.36f};

    // Slot offsets in RIG_OFFSETS (14 shorts per charAnimId)
    private static final int SLOT_DEMON_WAVE_L = 0;
    private static final int SLOT_DEMON_WAVE_R = 2;
    private static final int SLOT_FINAL_FLASH  = 4;
    private static final int SLOT_MAKANKO_PREP = 6;
    private static final int SLOT_MASENKO_THRW = 8;
    private static final int SLOT_KAME_PREP    = 10;
    private static final int SLOT_KAME_THRW    = 12;

    // Auto-calibrated relative pixel offsets from BOTTOM_CENTER (dx = px - W/2, dy = H - py) for all 248 charAnimIds:
    // [0:dwLx, 1:dwLy, 2:dwRx, 3:dwRy, 4:ffX, 5:ffY, 6:mkX, 7:mkY, 8:mtX, 9:mtY, 10:kpX, 11:kpY, 12:ktX, 13:ktY]
    private static final short[] RIG_OFFSETS = {
        /* cid=  1 */ -104, 192, 114, 192, 60, 183, 46, 217, 94, 183, -15, 155, 72, 186,
        /* cid=  2 */ -88, 164, 94, 164, 43, 166, 19, 214, 60, 163, -12, 139, 52, 162,
        /* cid=  3 */ -88, 164, 94, 164, 43, 166, 19, 214, 60, 163, -12, 139, 52, 162,
        /* cid=  4 */ -88, 164, 94, 164, 43, 166, 19, 214, 60, 163, -12, 139, 52, 162,
        /* cid=  5 */ -88, 164, 94, 164, 43, 166, 19, 214, 60, 163, -12, 139, 52, 162,
        /* cid=  6 */ -88, 164, 94, 164, 43, 166, 19, 214, 60, 163, -12, 139, 52, 162,
        /* cid=  7 */ -88, 164, 94, 164, 43, 166, 19, 214, 60, 163, -12, 139, 52, 162,
        /* cid=  8 */ -88, 164, 94, 164, 43, 166, 19, 214, 60, 163, -12, 139, 52, 162,
        /* cid=  9 */ -88, 164, 94, 164, 43, 166, 19, 214, 60, 163, -12, 139, 52, 162,
        /* cid= 10 */ -88, 164, 94, 164, 43, 166, 19, 214, 60, 163, -12, 139, 52, 162,
        /* cid= 11 */ -88, 164, 94, 164, 43, 166, 19, 214, 60, 163, -12, 139, 52, 162,
        /* cid= 12 */ -88, 164, 94, 164, 43, 166, 19, 214, 60, 163, -12, 139, 52, 162,
        /* cid= 13 */ -88, 164, 94, 164, 43, 166, 19, 214, 60, 163, -12, 139, 52, 162,
        /* cid= 14 */ -88, 164, 94, 164, 43, 166, 19, 214, 60, 163, -12, 139, 52, 162,
        /* cid= 15 */ -88, 164, 94, 164, 43, 166, 19, 214, 60, 163, -12, 139, 52, 162,
        /* cid= 16 */ -88, 164, 94, 164, 43, 166, 19, 214, 60, 163, -12, 139, 52, 162,
        /* cid= 17 */ -88, 164, 94, 164, 43, 166, 19, 214, 60, 163, -12, 139, 52, 162,
        /* cid= 18 */ -88, 164, 94, 164, 43, 166, 19, 214, 60, 163, -12, 139, 52, 162,
        /* cid= 19 */ -88, 164, 94, 164, 43, 166, 19, 214, 60, 163, -12, 139, 52, 162,
        /* cid= 20 */ -88, 164, 94, 164, 43, 166, 19, 214, 60, 163, -12, 139, 52, 162,
        /* cid= 21 */ -88, 164, 94, 164, 43, 166, 19, 214, 60, 163, -12, 139, 52, 162,
        /* cid= 22 */ -88, 164, 94, 164, 43, 166, 19, 214, 60, 163, -12, 139, 52, 162,
        /* cid= 23 */ -88, 164, 94, 164, 43, 166, 19, 214, 60, 163, -12, 139, 52, 162,
        /* cid= 24 */ -88, 164, 94, 164, 43, 166, 19, 214, 60, 163, -12, 139, 52, 162,
        /* cid= 25 */ -88, 164, 94, 164, 43, 166, 19, 214, 60, 163, -12, 139, 52, 162,
        /* cid= 26 */ -88, 164, 94, 164, 43, 166, 19, 214, 60, 163, -12, 139, 52, 162,
        /* cid= 27 */ -88, 164, 94, 164, 43, 166, 19, 214, 60, 163, -12, 139, 52, 162,
        /* cid= 28 */ -88, 164, 94, 164, 43, 166, 19, 214, 60, 163, -12, 139, 52, 162,
        /* cid= 29 */ -88, 164, 94, 164, 43, 166, 19, 214, 60, 163, -12, 139, 52, 162,
        /* cid= 30 */ -88, 164, 94, 164, 43, 166, 19, 214, 60, 163, -12, 139, 52, 162,
        /* cid= 31 */ -88, 164, 94, 164, 43, 166, 19, 214, 60, 163, -12, 139, 52, 162,
        /* cid= 32 */ -88, 164, 94, 164, 43, 166, 19, 214, 60, 163, -12, 139, 52, 162,
        /* cid= 33 */ -88, 164, 94, 164, 43, 166, 19, 214, 60, 163, -12, 139, 52, 162,
        /* cid= 34 */ -88, 164, 94, 164, 43, 166, 19, 214, 60, 163, -12, 139, 52, 162,
        /* cid= 35 */ -88, 164, 94, 164, 43, 166, 19, 214, 60, 163, -12, 139, 52, 162,
        /* cid= 36 */ -88, 164, 94, 164, 43, 166, 19, 214, 60, 163, -12, 139, 52, 162,
        /* cid= 37 */ -88, 164, 94, 164, 43, 166, 19, 214, 60, 163, -12, 139, 52, 162,
        /* cid= 38 */ -88, 164, 94, 164, 43, 166, 19, 214, 60, 163, -12, 139, 52, 162,
        /* cid= 39 */ -88, 164, 94, 164, 43, 166, 19, 214, 60, 163, -12, 139, 52, 162,
        /* cid= 40 */ -88, 164, 94, 164, 43, 166, 19, 214, 60, 163, -12, 139, 52, 162,
        /* cid= 41 */ -88, 164, 94, 164, 43, 166, 19, 214, 60, 163, -12, 139, 52, 162,
        /* cid= 42 */ -88, 164, 94, 164, 43, 166, 19, 214, 60, 163, -12, 139, 52, 162,
        /* cid= 43 */ -88, 164, 94, 164, 43, 166, 19, 214, 60, 163, -12, 139, 52, 162,
        /* cid= 44 */ -88, 164, 94, 164, 43, 166, 19, 214, 60, 163, -12, 139, 52, 162,
        /* cid= 45 */ -88, 164, 94, 164, 43, 166, 19, 214, 60, 163, -12, 139, 52, 162,
        /* cid= 46 */ -88, 164, 94, 164, 43, 166, 19, 214, 60, 163, -12, 139, 52, 162,
        /* cid= 47 */ -88, 164, 94, 164, 43, 166, 19, 214, 60, 163, -12, 139, 52, 162,
        /* cid= 48 */ -88, 164, 94, 164, 43, 166, 19, 214, 60, 163, -12, 139, 52, 162,
        /* cid= 49 */ -88, 164, 94, 164, 43, 166, 19, 214, 60, 163, -12, 139, 52, 162,
        /* cid= 50 */ -88, 164, 94, 164, 43, 166, 19, 214, 60, 163, -12, 139, 52, 162,
        /* cid= 51 */ -88, 164, 94, 164, 43, 166, 19, 214, 60, 163, -12, 139, 52, 162,
        /* cid= 52 */ -88, 164, 94, 164, 43, 166, 19, 214, 60, 163, -12, 139, 52, 162,
        /* cid= 53 */ -88, 164, 94, 164, 43, 166, 19, 214, 60, 163, -12, 139, 52, 162,
        /* cid= 54 */ -88, 164, 94, 164, 43, 166, 19, 214, 60, 163, -12, 139, 52, 162,
        /* cid= 55 */ -88, 164, 94, 164, 43, 166, 19, 214, 60, 163, -12, 139, 52, 162,
        /* cid= 56 */ -88, 164, 94, 164, 43, 166, 19, 214, 60, 163, -12, 139, 52, 162,
        /* cid= 57 */ -88, 164, 94, 164, 43, 166, 19, 214, 60, 163, -12, 139, 52, 162,
        /* cid= 58 */ -88, 164, 94, 164, 43, 166, 19, 214, 60, 163, -12, 139, 52, 162,
        /* cid= 59 */ -88, 164, 94, 164, 43, 166, 19, 214, 60, 163, -12, 139, 52, 162,
        /* cid= 60 */ -88, 164, 94, 164, 43, 166, 19, 214, 60, 163, -12, 139, 52, 162,
        /* cid= 61 */ -88, 164, 94, 164, 43, 166, 19, 214, 60, 163, -12, 139, 52, 162,
        /* cid= 62 */ -88, 164, 94, 164, 43, 166, 19, 214, 60, 163, -12, 139, 52, 162,
        /* cid= 63 */ -88, 164, 94, 164, 43, 166, 19, 214, 60, 163, -12, 139, 52, 162,
        /* cid= 64 */ -88, 164, 94, 164, 43, 166, 19, 214, 60, 163, -12, 139, 52, 162,
        /* cid= 65 */ -88, 164, 94, 164, 43, 166, 19, 214, 60, 163, -12, 139, 52, 162,
        /* cid= 66 */ -88, 164, 94, 164, 43, 166, 19, 214, 60, 163, -12, 139, 52, 162,
        /* cid= 67 */ -88, 164, 94, 164, 43, 166, 19, 214, 60, 163, -12, 139, 52, 162,
        /* cid= 68 */ -88, 164, 94, 164, 43, 166, 19, 214, 60, 163, -12, 139, 52, 162,
        /* cid= 69 */ -88, 164, 94, 164, 43, 166, 19, 214, 60, 163, -12, 139, 52, 162,
        /* cid= 70 */ -88, 164, 94, 164, 43, 166, 19, 214, 60, 163, -12, 139, 52, 162,
        /* cid= 71 */ -88, 164, 94, 164, 43, 166, 19, 214, 60, 163, -12, 139, 52, 162,
        /* cid= 72 */ -88, 164, 94, 164, 43, 166, 19, 214, 60, 163, -12, 139, 52, 162,
        /* cid= 73 */ -88, 164, 94, 164, 43, 166, 19, 214, 60, 163, -12, 139, 52, 162,
        /* cid= 74 */ -88, 164, 94, 164, 43, 166, 19, 214, 60, 163, -12, 139, 52, 162,
        /* cid= 75 */ -88, 164, 94, 164, 43, 166, 19, 214, 60, 163, -12, 139, 52, 162,
        /* cid= 76 */ -88, 164, 94, 164, 43, 166, 19, 214, 60, 163, -12, 139, 52, 162,
        /* cid= 77 */ -88, 164, 94, 164, 43, 166, 19, 214, 60, 163, -12, 139, 52, 162,
        /* cid= 78 */ -88, 164, 94, 164, 43, 166, 19, 214, 60, 163, -12, 139, 52, 162,
        /* cid= 79 */ -88, 164, 94, 164, 43, 166, 19, 214, 60, 163, -12, 139, 52, 162,
        /* cid= 80 */ -88, 164, 94, 164, 43, 166, 19, 214, 60, 163, -12, 139, 52, 162,
        /* cid= 81 */ -88, 164, 94, 164, 43, 166, 19, 214, 60, 163, -12, 139, 52, 162,
        /* cid= 82 */ -88, 164, 94, 164, 43, 166, 19, 214, 60, 163, -12, 139, 52, 162,
        /* cid= 83 */ -88, 164, 94, 164, 43, 166, 19, 214, 60, 163, -12, 139, 52, 162,
        /* cid= 84 */ -88, 164, 94, 164, 43, 166, 19, 214, 60, 163, -12, 139, 52, 162,
        /* cid= 85 */ -88, 164, 94, 164, 43, 166, 19, 214, 60, 163, -12, 139, 52, 162,
        /* cid= 86 */ -88, 164, 94, 164, 43, 166, 19, 214, 60, 163, -12, 139, 52, 162,
        /* cid= 87 */ -88, 164, 94, 164, 43, 166, 19, 214, 60, 163, -12, 139, 52, 162,
        /* cid= 88 */ -88, 164, 94, 164, 43, 166, 19, 214, 60, 163, -12, 139, 52, 162,
        /* cid= 89 */ -88, 164, 94, 164, 43, 166, 19, 214, 60, 163, -12, 139, 52, 162,
        /* cid= 90 */ -88, 164, 94, 164, 43, 166, 19, 214, 60, 163, -12, 139, 52, 162,
        /* cid= 91 */ -88, 164, 94, 164, 43, 166, 19, 214, 60, 163, -12, 139, 52, 162,
        /* cid= 92 */ -88, 164, 94, 164, 43, 166, 19, 214, 60, 163, -12, 139, 52, 162,
        /* cid= 93 */ -88, 164, 94, 164, 43, 166, 19, 214, 60, 163, -12, 139, 52, 162,
        /* cid= 94 */ -88, 164, 94, 164, 43, 166, 19, 214, 60, 163, -12, 139, 52, 162,
        /* cid= 95 */ -88, 164, 94, 164, 43, 166, 19, 214, 60, 163, -12, 139, 52, 162,
        /* cid= 96 */ -88, 164, 94, 164, 43, 166, 19, 214, 60, 163, -12, 139, 52, 162,
        /* cid= 97 */ -88, 164, 94, 164, 43, 166, 19, 214, 60, 163, -12, 139, 52, 162,
        /* cid= 98 */ -88, 164, 94, 164, 43, 166, 19, 214, 60, 163, -12, 139, 52, 162,
        /* cid= 99 */ -88, 164, 94, 164, 43, 166, 19, 214, 60, 163, -12, 139, 52, 162,
        /* cid=100 */ -88, 164, 94, 164, 43, 166, 19, 214, 60, 163, -12, 139, 52, 162,
        /* cid=101 */ -88, 164, 94, 164, 43, 166, 19, 214, 60, 163, -12, 139, 52, 162,
        /* cid=102 */ -88, 164, 94, 164, 43, 166, 19, 214, 60, 163, -12, 139, 52, 162,
        /* cid=103 */ -88, 164, 94, 164, 43, 166, 19, 214, 60, 163, -12, 139, 52, 162,
        /* cid=104 */ -88, 164, 94, 164, 43, 166, 19, 214, 60, 163, -12, 139, 52, 162,
        /* cid=105 */ -88, 164, 94, 164, 43, 166, 19, 214, 60, 163, -12, 139, 52, 162,
        /* cid=106 */ -88, 164, 94, 164, 43, 166, 19, 214, 60, 163, -12, 139, 52, 162,
        /* cid=107 */ -88, 164, 94, 164, 43, 166, 19, 214, 60, 163, -12, 139, 52, 162,
        /* cid=108 */ -88, 164, 94, 164, 43, 166, 19, 214, 60, 163, -12, 139, 52, 162,
        /* cid=109 */ -88, 164, 94, 164, 43, 166, 19, 214, 60, 163, -12, 139, 52, 162,
        /* cid=110 */ -88, 164, 94, 164, 43, 166, 19, 214, 60, 163, -12, 139, 52, 162,
        /* cid=111 */ -88, 164, 94, 164, 43, 166, 19, 214, 60, 163, -12, 139, 52, 162,
        /* cid=112 */ -88, 164, 94, 164, 43, 166, 19, 214, 60, 163, -12, 139, 52, 162,
        /* cid=113 */ -88, 164, 94, 164, 43, 166, 19, 214, 60, 163, -12, 139, 52, 162,
        /* cid=114 */ -88, 164, 94, 164, 43, 166, 19, 214, 60, 163, -12, 139, 52, 162,
        /* cid=115 */ -88, 164, 94, 164, 43, 166, 19, 214, 60, 163, -12, 139, 52, 162,
        /* cid=116 */ -88, 164, 94, 164, 43, 166, 19, 214, 60, 163, -12, 139, 52, 162,
        /* cid=117 */ -88, 164, 94, 164, 43, 166, 19, 214, 60, 163, -12, 139, 52, 162,
        /* cid=118 */ -88, 164, 94, 164, 43, 166, 19, 214, 60, 163, -12, 139, 52, 162,
        /* cid=119 */ -88, 164, 94, 164, 43, 166, 19, 214, 60, 163, -12, 139, 52, 162,
        /* cid=120 */ -88, 164, 94, 164, 43, 166, 19, 214, 60, 163, -12, 139, 52, 162,
        /* cid=121 */ -88, 164, 94, 164, 43, 166, 19, 214, 60, 163, -12, 139, 52, 162,
        /* cid=122 */ -88, 164, 94, 164, 43, 166, 19, 214, 60, 163, -12, 139, 52, 162,
        /* cid=123 */ -88, 164, 94, 164, 43, 166, 19, 214, 60, 163, -12, 139, 52, 162,
        /* cid=124 */ -88, 164, 94, 164, 43, 166, 19, 214, 60, 163, -12, 139, 52, 162,
        /* cid=125 */ -88, 164, 94, 164, 43, 166, 19, 214, 60, 163, -12, 139, 52, 162,
        /* cid=126 */ -88, 164, 94, 164, 43, 166, 19, 214, 60, 163, -12, 139, 52, 162,
        /* cid=127 */ -80, 157, 87, 155, 38, 153, 16, 199, 54, 153, -20, 127, 44, 167,
        /* cid=128 */ -105, 173, 108, 172, 54, 169, 32, 221, 76, 167, -10, 152, 62, 157,
        /* cid=129 */ -79, 155, 84, 154, 36, 151, 14, 198, 50, 151, -20, 124, 42, 166,
        /* cid=130 */ -88, 166, 94, 164, 42, 163, 20, 210, 60, 162, -10, 141, 50, 154,
        /* cid=131 */ -103, 172, 109, 171, 54, 166, 30, 221, 74, 165, -10, 131, 54, 163,
        /* cid=132 */ -86, 166, 95, 164, 42, 163, 22, 210, 60, 162, -12, 127, 52, 159,
        /* cid=133 */ -87, 166, 95, 164, 42, 163, 22, 208, 60, 162, -10, 127, 50, 159,
        /* cid=134 */ -87, 167, 96, 165, 42, 163, 22, 209, 60, 163, -10, 147, 50, 157,
        /* cid=135 */ -106, 175, 113, 174, 58, 173, 34, 224, 80, 170, -10, 155, 66, 181,
        /* cid=136 */ -86, 168, 95, 167, 44, 168, 22, 207, 60, 164, -12, 135, 52, 161,
        /* cid=137 */ -86, 166, 94, 164, 42, 163, 20, 212, 60, 162, -24, 139, 50, 160,
        /* cid=138 */ -103, 173, 109, 172, 54, 168, 30, 222, 74, 167, -12, 134, 54, 165,
        /* cid=139 */ -103, 173, 109, 172, 56, 168, 30, 223, 74, 167, -14, 141, 60, 163,
        /* cid=140 */ -101, 164, 102, 162, 34, 161, 28, 190, 64, 150, -16, 127, 52, 152,
        /* cid=141 */ -86, 166, 94, 164, 42, 163, 20, 210, 60, 162, -12, 130, 50, 159,
        /* cid=142 */ -86, 166, 94, 164, 42, 162, 22, 209, 60, 162, -10, 141, 50, 159,
        /* cid=143 */ -99, 164, 103, 161, 34, 157, 28, 193, 64, 154, -16, 134, 48, 149,
        /* cid=144 */ -86, 166, 95, 164, 42, 163, 22, 210, 60, 162, -12, 134, 42, 167,
        /* cid=145 */ -88, 166, 94, 164, 48, 158, 32, 237, 60, 162, -24, 139, 52, 168,
        /* cid=146 */ -88, 165, 95, 163, 46, 161, 32, 237, 60, 162, -24, 139, 52, 167,
        /* cid=147 */ -88, 166, 94, 164, 42, 161, 26, 212, 60, 162, -24, 139, 52, 167,
        /* cid=148 */ -86, 166, 96, 164, 42, 162, 22, 211, 60, 162, -12, 137, 50, 158,
        /* cid=149 */ -86, 166, 95, 164, 42, 163, 22, 211, 56, 163, -12, 135, 44, 164,
        /* cid=150 */ -86, 166, 95, 164, 43, 166, 19, 214, 60, 163, -12, 139, 52, 162,
        /* cid=151 */ -86, 166, 95, 164, 43, 166, 19, 214, 60, 163, -12, 139, 52, 162,
        /* cid=152 */ -86, 166, 95, 164, 43, 166, 19, 214, 60, 163, -12, 139, 52, 162,
        /* cid=153 */ -86, 166, 95, 164, 43, 166, 19, 214, 60, 163, -12, 139, 52, 162,
        /* cid=154 */ -86, 166, 95, 164, 43, 166, 19, 214, 60, 163, -12, 139, 52, 162,
        /* cid=155 */ -86, 166, 95, 164, 43, 166, 19, 214, 60, 163, -12, 139, 52, 162,
        /* cid=156 */ -86, 166, 95, 164, 43, 166, 19, 214, 60, 163, -12, 139, 52, 162,
        /* cid=157 */ -86, 166, 95, 164, 43, 166, 19, 214, 60, 163, -12, 139, 52, 162,
        /* cid=158 */ -86, 166, 95, 164, 43, 166, 19, 214, 60, 163, -12, 139, 52, 162,
        /* cid=159 */ -86, 166, 95, 164, 43, 166, 19, 214, 60, 163, -12, 139, 52, 162,
        /* cid=160 */ -86, 166, 95, 164, 43, 166, 19, 214, 60, 163, -12, 139, 52, 162,
        /* cid=161 */ -86, 166, 95, 164, 43, 166, 19, 214, 60, 163, -12, 139, 52, 162,
        /* cid=162 */ -86, 166, 95, 164, 43, 166, 19, 214, 60, 163, -12, 139, 52, 162,
        /* cid=163 */ -86, 166, 95, 164, 43, 166, 19, 214, 60, 163, -12, 139, 52, 162,
        /* cid=164 */ -86, 166, 95, 164, 43, 166, 19, 214, 60, 163, -12, 139, 52, 162,
        /* cid=165 */ -86, 166, 95, 164, 43, 166, 19, 214, 60, 163, -12, 139, 52, 162,
        /* cid=166 */ -86, 166, 95, 164, 43, 166, 19, 214, 60, 163, -12, 139, 52, 162,
        /* cid=167 */ -86, 166, 95, 164, 43, 166, 19, 214, 60, 163, -12, 139, 52, 162,
        /* cid=168 */ -86, 166, 95, 164, 43, 166, 19, 214, 60, 163, -12, 139, 52, 162,
        /* cid=169 */ -86, 166, 95, 164, 43, 166, 19, 214, 60, 163, -12, 139, 52, 162,
        /* cid=170 */ -86, 166, 95, 164, 43, 166, 19, 214, 60, 163, -12, 139, 52, 162,
        /* cid=171 */ -86, 166, 95, 164, 43, 166, 19, 214, 60, 163, -12, 139, 52, 162,
        /* cid=172 */ -86, 166, 95, 164, 43, 166, 19, 214, 60, 163, -12, 139, 52, 162,
        /* cid=173 */ -86, 166, 95, 164, 43, 166, 19, 214, 60, 163, -12, 139, 52, 162,
        /* cid=174 */ -86, 166, 95, 164, 43, 166, 19, 214, 60, 163, -12, 139, 52, 162,
        /* cid=175 */ -86, 166, 94, 164, 42, 163, 20, 209, 60, 162, -12, 140, 50, 158,
        /* cid=176 */ -78, 155, 86, 154, 36, 151, 14, 198, 52, 151, -20, 123, 42, 152,
        /* cid=177 */ -105, 174, 108, 172, 56, 169, 32, 224, 76, 168, -14, 149, 56, 165,
        /* cid=178 */ -87, 166, 94, 164, 42, 163, 22, 209, 60, 161, -10, 141, 52, 159,
        /* cid=179 */ -87, 166, 94, 164, 42, 165, 22, 212, 60, 161, -16, 153, 56, 162,
        /* cid=180 */ -107, 175, 113, 174, 58, 172, 34, 228, 80, 170, -20, 157, 54, 168,
        /* cid=181 */ -82, 158, 88, 156, 36, 154, 16, 202, 52, 154, -10, 138, 44, 155,
        /* cid=182 */ -84, 158, 86, 156, 36, 155, 16, 200, 52, 155, -12, 129, 44, 155,
        /* cid=183 */ -82, 158, 87, 156, 38, 155, 14, 200, 54, 155, -10, 144, 44, 154,
        /* cid=184 */ -87, 164, 86, 157, 34, 155, 16, 200, 52, 154, -14, 135, 42, 154,
        /* cid=185 */ -82, 158, 87, 156, 38, 155, 16, 201, 52, 154, -10, 139, 42, 154,
        /* cid=186 */ -88, 158, 85, 156, 34, 155, 14, 202, 50, 155, -24, 139, 42, 173,
        /* cid=187 */ -86, 166, 94, 164, 44, 162, 20, 211, 60, 162, -24, 149, 52, 159,
        /* cid=188 */ -87, 167, 94, 165, 40, 164, 22, 209, 60, 162, -12, 130, 50, 158,
        /* cid=189 */ -86, 166, 94, 164, 42, 162, 22, 210, 60, 162, -10, 141, 56, 189,
        /* cid=190 */ -101, 174, 111, 173, 58, 168, 32, 220, 76, 167, -14, 134, 56, 164,
        /* cid=191 */ -87, 166, 95, 164, 42, 162, 22, 210, 60, 162, -10, 139, 50, 159,
        /* cid=192 */ -87, 166, 95, 164, 42, 162, 22, 209, 58, 162, -10, 149, 46, 163,
        /* cid=193 */ -108, 156, 101, 155, 43, 166, 19, 214, 60, 163, -12, 139, 52, 162,
        /* cid=194 */ -88, 166, 94, 164, 38, 162, 22, 210, 56, 163, -8, 139, 44, 163,
        /* cid=195 */ -91, 171, 99, 169, 44, 167, 24, 213, 64, 167, -12, 134, 48, 162,
        /* cid=196 */ -108, 171, 110, 168, 38, 165, 34, 199, 70, 155, -18, 130, 58, 157,
        /* cid=197 */ -78, 154, 82, 171, 42, 166, 18, 214, 60, 163, -12, 139, 52, 162,
        /* cid=198 */ -104, 174, 108, 172, 54, 169, 30, 218, 72, 168, -24, 137, 54, 164,
        /* cid=199 */ -86, 166, 94, 164, 42, 162, 20, 209, 60, 162, -12, 134, 48, 159,
        /* cid=200 */ -113, 177, 133, 176, 84, 182, 56, 215, 120, 185, -24, 143, 108, 177,
        /* cid=201 */ -113, 177, 133, 176, 84, 182, 56, 212, 120, 185, -24, 143, 108, 177,
        /* cid=202 */ -82, 159, 89, 157, 36, 151, 18, 202, 56, 156, -8, 153, 46, 155,
        /* cid=203 */ -101, 150, 101, 150, 44, 137, 26, 189, 64, 143, -14, 128, 52, 151,
        /* cid=204 */ -78, 163, 82, 163, 12, 158, 4, 229, 12, 158, -10, 143, 12, 158,
        /* cid=205 */ -86, 166, 95, 164, 42, 163, 22, 212, 62, 162, -24, 150, 52, 160,
        /* cid=206 */ -87, 166, 95, 164, 44, 163, 22, 211, 62, 161, -24, 143, 52, 159,
        /* cid=207 */ -86, 166, 95, 164, 42, 164, 22, 211, 62, 162, -24, 151, 58, 188,
        /* cid=208 */ -86, 166, 94, 164, 42, 162, 22, 210, 58, 160, -24, 145, 44, 163,
        /* cid=209 */ -78, 172, 82, 171, 42, 163, 20, 206, 60, 162, -10, 141, 44, 162,
        /* cid=210 */ -121, 167, 118, 166, 66, 169, 40, 220, 110, 172, -16, 143, 98, 168,
        /* cid=211 */ -88, 166, 94, 164, 42, 161, 26, 212, 60, 162, -24, 139, 52, 167,
        /* cid=212 */ -81, 161, 90, 159, 38, 158, 16, 201, 56, 159, -10, 136, 40, 157,
        /* cid=213 */ -101, 150, 101, 150, 44, 136, 26, 191, 64, 143, -14, 133, 48, 152,
        /* cid=214 */ -86, 166, 95, 164, 43, 166, 19, 214, 60, 163, -12, 139, 52, 162,
        /* cid=215 */ -86, 166, 95, 164, 43, 166, 19, 214, 60, 163, -12, 139, 52, 162,
        /* cid=216 */ -86, 166, 95, 164, 43, 166, 19, 214, 60, 163, -12, 139, 52, 162,
        /* cid=217 */ -86, 166, 94, 164, 43, 166, 19, 214, 60, 163, -12, 139, 52, 162,
        /* cid=218 */ -86, 166, 95, 164, 43, 166, 19, 214, 60, 163, -12, 139, 52, 162,
        /* cid=219 */ -86, 166, 94, 164, 43, 166, 19, 214, 60, 163, -12, 139, 52, 162,
        /* cid=220 */ -86, 166, 94, 164, 43, 166, 19, 214, 60, 163, -12, 139, 52, 162,
        /* cid=221 */ -86, 166, 94, 164, 43, 166, 19, 214, 60, 163, -12, 139, 52, 162,
        /* cid=222 */ -86, 166, 95, 164, 43, 166, 19, 214, 60, 163, -12, 139, 52, 162,
        /* cid=223 */ -86, 166, 95, 164, 43, 166, 19, 214, 60, 163, -12, 139, 52, 162,
        /* cid=224 */ -95, 174, 101, 173, 43, 166, 19, 214, 60, 163, -12, 139, 52, 162,
        /* cid=225 */ -95, 174, 101, 173, 43, 166, 19, 214, 60, 163, -12, 139, 52, 162,
        /* cid=226 */ -95, 174, 101, 172, 43, 166, 19, 214, 60, 163, -12, 139, 52, 162,
        /* cid=227 */ -95, 174, 102, 173, 43, 166, 19, 214, 60, 163, -12, 139, 52, 162,
        /* cid=228 */ -95, 174, 101, 173, 43, 166, 19, 214, 60, 163, -12, 139, 52, 162,
        /* cid=229 */ -86, 166, 95, 164, 43, 166, 19, 214, 60, 163, -12, 139, 52, 162,
        /* cid=230 */ -86, 166, 95, 164, 43, 166, 19, 214, 60, 163, -12, 139, 52, 162,
        /* cid=231 */ -86, 166, 94, 164, 43, 166, 19, 214, 60, 163, -12, 139, 52, 162,
        /* cid=232 */ -86, 166, 95, 164, 43, 166, 19, 214, 60, 163, -12, 139, 52, 162,
        /* cid=233 */ -86, 166, 94, 164, 43, 166, 19, 214, 60, 163, -12, 139, 52, 162,
        /* cid=234 */ -86, 166, 95, 164, 43, 166, 19, 214, 60, 163, -12, 139, 52, 162,
        /* cid=235 */ -86, 166, 94, 164, 43, 166, 19, 214, 60, 163, -12, 139, 52, 162,
        /* cid=236 */ -86, 166, 94, 164, 43, 166, 19, 214, 60, 163, -12, 139, 52, 162,
        /* cid=237 */ -86, 166, 95, 164, 43, 166, 19, 214, 60, 163, -12, 139, 52, 162,
        /* cid=238 */ -86, 166, 95, 164, 43, 166, 19, 214, 60, 163, -12, 139, 52, 162,
        /* cid=239 */ -78, 160, 86, 158, 28, 166, 20, 193, 60, 153, -10, 127, 50, 157,
        /* cid=240 */ -87, 165, 95, 163, 44, 163, 20, 209, 60, 163, -10, 143, 50, 165,
        /* cid=241 */ -78, 162, 82, 164, 34, 162, 10, 184, 32, 162, -24, 136, 34, 162,
        /* cid=242 */ -87, 164, 94, 163, 50, 160, 22, 211, 60, 157, -8, 130, 50, 165,
        /* cid=243 */ -86, 166, 94, 164, 42, 163, 22, 210, 60, 162, -10, 145, 50, 159,
        /* cid=244 */ -86, 166, 94, 164, 50, 159, 22, 210, 60, 162, -10, 148, 50, 159,
        /* cid=245 */ -86, 166, 93, 166, 52, 158, 22, 211, 52, 158, -8, 130, 52, 158,
        /* cid=246 */ -86, 166, 94, 164, 42, 162, 22, 210, 60, 162, -10, 140, 48, 185,
        /* cid=247 */ -86, 166, 94, 166, 52, 163, 22, 212, 50, 163, -8, 130, 52, 163,
        /* cid=248 */ -96, 167, 99, 168, 56, 164, 26, 213, 54, 164, -8, 135, 56, 163,
        /* cid=249 */ -86, 166, 95, 164, 43, 166, 19, 214, 60, 163, -12, 139, 52, 162,
        /* cid=250 */ -86, 166, 95, 164, 43, 166, 19, 214, 60, 163, -12, 139, 52, 162,
        /* cid=251 */ -86, 166, 95, 164, 43, 166, 19, 214, 60, 163, -12, 139, 52, 162,
        /* cid=252 */ -86, 166, 95, 164, 43, 166, 19, 214, 60, 163, -12, 139, 52, 162,
        /* cid=253 */ -96, 167, 99, 168, 54, 164, 26, 213, 66, 164, -10, 139, 56, 163,
        /* cid=254 */ -86, 166, 95, 164, 43, 166, 19, 214, 60, 163, -12, 139, 52, 162,
        /* cid=255 */ -86, 166, 95, 164, 43, 166, 19, 214, 60, 163, -12, 139, 52, 162,
        /* cid=256 */ -86, 166, 95, 164, 43, 166, 19, 214, 60, 163, -12, 139, 52, 162,
        /* cid=257 */ -82, 158, 88, 156, 36, 154, 16, 202, 52, 154, -10, 138, 44, 155,
        /* cid=258 */ -96, 167, 99, 168, 54, 164, 26, 213, 66, 164, -10, 139, 56, 163,
        /* cid=259 */ -86, 166, 95, 164, 43, 166, 19, 214, 60, 163, -12, 139, 52, 162,
        /* cid=260 */ -82, 158, 88, 156, 36, 154, 16, 202, 52, 154, -10, 138, 44, 155,
        /* cid=261 */ -79, 155, 84, 154, 36, 151, 14, 198, 50, 151, -20, 124, 42, 166,
        /* cid=262 */ -86, 166, 95, 164, 43, 166, 19, 214, 60, 163, -12, 139, 52, 162,
        /* cid=263 */ -86, 166, 95, 164, 43, 166, 19, 214, 60, 163, -12, 139, 52, 162,
        /* cid=264 */ -86, 166, 95, 164, 43, 166, 19, 214, 60, 163, -12, 139, 52, 162,
        /* cid=265 */ -87, 164, 94, 163, 50, 160, 22, 211, 60, 157, -8, 130, 50, 165,
        /* cid=266 */ -86, 166, 93, 166, 52, 158, 22, 211, 52, 158, -8, 130, 52, 158,
        /* cid=267 */ -86, 166, 94, 166, 52, 163, 22, 212, 50, 163, -8, 130, 52, 163,
        /* cid=268 */ -96, 167, 99, 168, 56, 164, 26, 213, 54, 164, -8, 135, 56, 163
    };

    private V2SkillEngine() {}

    public static float dartScaleForLevel(int lv) {
        int idx = Math.max(0, Math.min(6, lv - 1));
        return DART_SCALE_BY_LEVEL[idx];
    }

    static float liveModelScale(abh caster) {
        abm model = caster.ac();
        if (model != null && model.p > 0.05f) {
            return model.p;
        }
        boolean giant = caster.aa || caster.z;
        boolean chibi = caster.ai();
        if (giant) return chibi ? 0.9f : 1.0f;
        return chibi ? 0.6f : 0.7f;
    }

    public static float bodyScaleRatio(abh caster) {
        return liveModelScale(caster) / 0.7f;
    }

    public static float silhouetteBulkFactor(abh caster) {
        int cid = caster.w;
        int base = (cid >= 1 && cid <= 268) ? ((cid - 1) * 14) : 14;
        float dwRx = RIG_OFFSETS[base + SLOT_DEMON_WAVE_R];
        if (dwRx >= 106f) {
            return Math.min(1.30f, dwRx / 94.0f);
        }
        return 1.0f;
    }

    public static boolean isHoldingTroi(abh pl) {
        return pl != null && pl.b(V2TroiHoldComponent.class) != null;
    }

    public static void dismissLocalTroi(abh pl) {
        if (pl == null) return;
        V2TroiHoldComponent hold = pl.b(V2TroiHoldComponent.class);
        if (hold != null) {
            hold.dismiss();
        }
    }

    public static boolean isChargingBigSkillPose(abh pl) {
        if (pl == null || pl.q()) return false;
        xp pose = pl.h();
        return pose == xp.at || pose == xp.au || pose == xp.av
            || pose == xp.cn || pose == xp.co || pose == xp.cp || pose == xp.cq
            || pose == xp.be || pose == xp.bf || pose == xp.bg;
    }

    public static boolean isPlayerStunned(abh pl) {
        if (pl == null || pl.q()) return false;
        if (pl.v != null && (pl.v.c()
                || (pl.v.e && !avc.b(pl.v.f, pl.v.g))
                || (pl.v.k && !avc.b(pl.v.l, pl.v.m)))) {
            return true;
        }
        long now = System.currentTimeMillis();
        V2StatusOverlayComponent ov = pl.b(V2StatusOverlayComponent.class);
        return ov != null && (ov.isBlindStunActive(now) || ov.isSleepActive(now) || ov.isTroiBoundActive(now));
    }

    public static boolean isEntityCcActive(xy ent) {
        if (ent == null || ent.q()) return false;
        Array<xv> ch = ent.d();
        if (ch == null) return false;
        long now = System.currentTimeMillis();
        for (int i = 0, n = ch.size; i < n; i++) {
            xv c = ch.get(i);
            if (c instanceof V2StatusOverlayComponent) {
                V2StatusOverlayComponent ov = (V2StatusOverlayComponent) c;
                return ov.isBlindStunActive(now) || ov.isSleepActive(now)
                    || ov.isSocolaActive(now) || ov.isTroiBoundActive(now);
            }
        }
        return false;
    }

    public static void handleMobMeShot(ajx screen, int casterId, byte tType, int tId) {
        if (screen == null) return;
        abh caster = (abh.aa() != null && abh.aa().a == casterId) ? abh.aa() : screen.a(casterId);
        if (caster == null) return;
        xy shotTarget = (tType == 0) ? screen.d(tId) : screen.a(tId);
        V2MobMeComponent curMob = caster.b(V2MobMeComponent.class);
        if (curMob != null && shotTarget != null) {
            curMob.fireBoltAt(screen, shotTarget);
        }
    }

    public static void getHeadTopWorld(abh caster, Vector2 out) {
        Vector2 pos = caster.e();
        Rectangle bounds = caster.g();
        float halfH = (bounds != null && bounds.height > 0f) ? (bounds.height * 0.5f) : 0.45f;
        abm model = caster.ac();
        float modelScale;
        float dyOff;
        float dxOff;
        if (model != null) {
            modelScale = model.p;
            dxOff = model.d.x + model.r.x;
            dyOff = model.d.y + model.r.y;
        } else {
            boolean giant = caster.aa || caster.z;
            boolean chibi = caster.ai();
            modelScale = giant ? (chibi ? 0.9f : 1.0f) : (chibi ? 0.6f : 0.7f);
            dxOff = 0f;
            dyOff = giant ? (chibi ? -0.675f : -0.755f) : (chibi ? -0.45f : -0.525f);
        }
        float dirSign = caster.i ? -1f : 1f;
        out.x = pos.x + dxOff * dirSign;
        out.y = (pos.y - halfH + dyOff) + (2.82f * modelScale);
    }

    public static void getBodyCenterWorld(abh caster, Vector2 out) {
        Vector2 pos = caster.e();
        Rectangle bounds = caster.g();
        float halfH = (bounds != null && bounds.height > 0f) ? (bounds.height * 0.5f) : 0.45f;
        abm model = caster.ac();
        float modelScale;
        float dyOff;
        float dxOff;
        if (model != null) {
            modelScale = model.p;
            dxOff = model.d.x + model.r.x;
            dyOff = model.d.y + model.r.y;
        } else {
            boolean giant = caster.aa || caster.z;
            boolean chibi = caster.ai();
            modelScale = giant ? (chibi ? 0.9f : 1.0f) : (chibi ? 0.6f : 0.7f);
            dxOff = 0f;
            dyOff = giant ? (chibi ? -0.675f : -0.755f) : (chibi ? -0.45f : -0.525f);
        }
        float dirSign = caster.i ? -1f : 1f;
        out.x = pos.x + dxOff * dirSign;
        out.y = (pos.y - halfH + dyOff) + (1.60f * modelScale);
    }

    /**
     * Universal O(1) hand/forehead world-coordinate resolver across all 248 character models,
     * Monkey transformation (cid=1, model.p=1.0f), Giant Namek, Chibi (0.6f), and Giant Boss costumes!
     * Uses exact relative pixel offsets (dxPx, dyPx) from PlayerModel's BOTTOM_CENTER (acv.h) anchor.
     */
    static void getRigWorld(abh caster, int slotOffset, Vector2 out) {
        int cid = caster.w;
        int base = (cid >= 1 && cid <= 268) ? ((cid - 1) * 14) : 14;
        float dxPx = RIG_OFFSETS[base + slotOffset];
        float dyPx = RIG_OFFSETS[base + slotOffset + 1];

        Vector2 pos = caster.e();
        Rectangle bounds = caster.g();
        float halfH = (bounds != null && bounds.height > 0f) ? (bounds.height * 0.5f) : 0.45f;
        abm model = caster.ac();
        float modelScale;
        float dyOff;
        float dxOff;
        if (model != null) {
            modelScale = model.p;
            dxOff = model.d.x + model.r.x;
            dyOff = model.d.y + model.r.y;
        } else {
            boolean giant = caster.aa || caster.z;
            boolean chibi = caster.ai();
            modelScale = giant ? (chibi ? 0.9f : 1.0f) : (chibi ? 0.6f : 0.7f);
            dxOff = 0f;
            dyOff = giant ? (chibi ? -0.675f : -0.755f) : (chibi ? -0.45f : -0.525f);
        }
        float dirSign = caster.i ? -1f : 1f;
        float drawX = pos.x + dxOff * dirSign;
        float drawY = pos.y - halfH + dyOff;
        out.x = drawX + dirSign * (dxPx * modelScale / 100.0f);
        out.y = drawY + (dyPx * modelScale / 100.0f);
    }

    public static void handleCmd18(ajx screen, abh caster, int skillId, boolean isIdle, aee in) {
        try {
            if (screen == null || caster == null || in == null) return;
            V2KaiokenEffect prevKaio = caster.b(V2KaiokenEffect.class);
            if (prevKaio != null && skillId != SKILL_DE_TRUNG_NRO) {
                prevKaio.interruptAndFlush();
            }
            V2LienHoanEffect prevLh = caster.b(V2LienHoanEffect.class);
            if (prevLh != null && skillId != SKILL_DE_TRUNG_NRO) {
                prevLh.interruptAndFlush();
            }
            if (skillId == 32) {
                byte sub = in.c();
                if (sub == 0) {
                    zn eff = (zn) zn.r.obtain();
                    eff.b(caster);
                    caster.a(new xv[]{eff});
                }
                return;
            }
            // #41 Dịch chuyển tức thời (Trái Đất, NRO tid=20):
            if (skillId == SKILL_DCTT_NRO) {
                int dcttLv = Math.max(1, Math.min(7, (int) in.c()));
                float oldXPx = in.g();
                float oldYPx = in.g();
                byte primType = in.c();
                int primId = in.e();
                int stunMs = in.e();
                xy primTarget = (primType == 0) ? screen.d(primId) : screen.a(primId);

                Array<ajb> hits = new Array<ajb>();
                int mobCount = in.c() & 0xFF;
                for (int i = 0; i < mobCount; i++) {
                    int mid = in.e();
                    long dmg = in.f();
                    boolean crit = in.c() == 1;
                    aat mob = screen.d(mid);
                    if (mob != null) hits.add(new ajb(mob, dmg, crit));
                }
                int playerCount = in.c() & 0xFF;
                for (int i = 0; i < playerCount; i++) {
                    int pid = in.e();
                    long dmg = in.f();
                    boolean crit = in.c() == 1;
                    abh pl = screen.a(pid);
                    if (pl != null) hits.add(new ajb(pl, dmg, crit));
                }
                if (primTarget != null) {
                    caster.a(primTarget);
                }
                // Spawn afterimage at departure + arrival & play NRO teleport sound
                aab depGhost = new aab(screen);
                depGhost.a(oldXPx / xk.f, oldYPx / xk.f, 0f);
                screen.a((xv) depGhost);
                aab arrGhost = new aab(screen);
                arrGhost.a(caster.e().x, caster.e().y, 0f);
                screen.a((xv) arrGhost);
                aem.a().a(xm.bn);

                if (caster.v != null) {
                    caster.v.a = primTarget;
                }
                V2CastEffect prevCast = caster.b(V2CastEffect.class);
                if (prevCast != null) {
                    prevCast.interruptAndFlush();
                }
                V2BehindAuraEffect prevAura = caster.b(V2BehindAuraEffect.class);
                if (prevAura != null) {
                    prevAura.finishNow();
                }

                // Authentic NRO arrival Kaioken strike (dash punch + horizontal shockwave + stun stars on target)!
                int kaioStrikeLv = Math.max(2, Math.min(3, dcttLv));
                float totalStrikeSec = 0.36f;
                V2BehindAuraEffect dcttAura = new V2BehindAuraEffect(caster, SKILL_KAIOKEN_NRO, totalStrikeSec + 0.04f, 1.04f);
                int modelIdx = (caster.aj != null) ? caster.b((xv) caster.aj) : -1;
                if (modelIdx >= 0) {
                    caster.a(modelIdx, (xv) dcttAura);
                } else {
                    caster.a(0, (xv) dcttAura);
                }
                V2KaiokenEffect dcttStrike = new V2KaiokenEffect(
                    screen, caster, primTarget, kaioStrikeLv, totalStrikeSec, dcttAura, hits
                );
                caster.a(new xv[]{dcttStrike});

                if (primTarget != null && stunMs > 0) {
                    activateTdhsStunVfx(primTarget, stunMs);
                }
                return;
            }
            // #42 Thôi miên (Trái Đất, NRO tid=22):
            if (skillId == SKILL_THOI_MIEN_NRO) {
                byte sub = in.c();
                byte primType = in.c();
                int primId = in.e();
                xy primTarget = (primType == 0) ? screen.d(primId) : screen.a(primId);
                if (sub == 2) {
                    if (primTarget != null) {
                        clearStatusOverlay(primTarget, STATUS_SLEEP);
                    }
                    return;
                }
                int sleepMs = in.e();
                if (primTarget != null) {
                    caster.a(primTarget);
                }
                caster.a(caster.x ? xp.dh : xp.dg);
                aem.a().a(xm.bk);
                if (primTarget != null) {
                    Vector2 cPos = new Vector2();
                    getBodyCenterWorld(caster, cPos);
                    V2HypnoWaveProjectile wave = new V2HypnoWaveProjectile(screen, caster, cPos.x, cPos.y, primTarget, sleepMs);
                    screen.a((xv) wave);
                }
                return;
            }
            // #43 Đẻ trứng & MobMe 7 cấp (Namếc, NRO tid=12):
            if (skillId == SKILL_DE_TRUNG_NRO) {
                byte sub = in.c();
                if (sub == 2) {
                    V2MobMeComponent oldMob = caster.b(V2MobMeComponent.class);
                    if (oldMob != null) oldMob.dismiss();
                    return;
                }
                if (sub == 3) {
                    byte tType = in.c();
                    int tId = in.e();
                    xy shotTarget = (tType == 0) ? screen.d(tId) : screen.a(tId);
                    V2MobMeComponent curMob = caster.b(V2MobMeComponent.class);
                    if (curMob != null && shotTarget != null) {
                        curMob.fireBoltAt(screen, shotTarget);
                    }
                    return;
                }
                int eggLv = Math.max(1, Math.min(7, (int) in.c()));
                int durMs = in.e();
                V2MobMeComponent prevMob = caster.b(V2MobMeComponent.class);
                if (prevMob != null) prevMob.dismiss();
                boolean playEggBirth = (sub == 0);
                if (playEggBirth && !caster.aa) {
                    caster.a(caster.x ? xp.cw : xp.cv);
                    aem.a().a(xm.af);
                }
                V2MobMeComponent mobMe = new V2MobMeComponent(caster, eggLv, durMs, playEggBirth);
                caster.a(new xv[]{mobMe});
                return;
            }
            // #44 Liên hoàn (Namếc, 7 cấp chuẩn NRO SkillPaint 107..113 + Hào quang xanh Namếc 157..160):
            if (skillId == SKILL_LIEN_HOAN_NRO) {
                int lhLv = Math.max(1, Math.min(7, (int) in.c()));
                byte primType = in.c();
                int primId = in.e();
                xy primTarget = (primType == 0) ? screen.d(primId) : screen.a(primId);

                Array<ajb> lhHits = new Array<ajb>();
                int mobCount = in.c() & 0xFF;
                for (int i = 0; i < mobCount; i++) {
                    int mid = in.e();
                    long dmg = in.f();
                    boolean crit = in.c() == 1;
                    aat mob = screen.d(mid);
                    if (mob != null) lhHits.add(new ajb(mob, dmg, crit));
                }
                int playerCount = in.c() & 0xFF;
                for (int i = 0; i < playerCount; i++) {
                    int pid = in.e();
                    long dmg = in.f();
                    boolean crit = in.c() == 1;
                    abh pl = screen.a(pid);
                    if (pl != null) lhHits.add(new ajb(pl, dmg, crit));
                }
                if (primTarget == null && lhHits.size > 0) {
                    primTarget = lhHits.get(0).a;
                }
                if (caster.v != null) {
                    caster.v.a = primTarget;
                }
                if (primTarget != null) {
                    caster.a(primTarget);
                }

                V2CastEffect prevCast = caster.b(V2CastEffect.class);
                if (prevCast != null) prevCast.interruptAndFlush();
                V2BehindAuraEffect prevAura = caster.b(V2BehindAuraEffect.class);
                if (prevAura != null) prevAura.finishNow();

                float totalLhSec = 0.34f + (lhLv >= 5 ? 0.04f : 0.0f);
                float auraScale = 0.96f + (lhLv - 1) * 0.03f;
                V2BehindAuraEffect lhAura = new V2BehindAuraEffect(caster, SKILL_GALICK_HO_V2, totalLhSec + 0.04f, auraScale);
                int modelIdx = (caster.aj != null) ? caster.b((xv) caster.aj) : -1;
                if (modelIdx >= 0) {
                    caster.a(modelIdx, (xv) lhAura);
                } else {
                    caster.a(0, (xv) lhAura);
                }

                V2LienHoanEffect lhEff = new V2LienHoanEffect(screen, caster, primTarget, lhLv, totalLhSec, lhAura, lhHits);
                caster.a(new xv[]{lhEff});
                return;
            }
            // #45 Biến Sôcôla (Namếc, NRO tid=18):
            if (skillId == SKILL_SOCOLA_NRO) {
                byte sub = in.c();
                byte primType = in.c();
                int primId = in.e();
                int socolaMs = in.e();
                xy primTarget = (primType == 0) ? screen.d(primId) : screen.a(primId);
                if (sub == 0) {
                    if (primTarget != null) {
                        caster.a(primTarget);
                    }
                    caster.a(caster.x ? xp.bu : xp.df);
                    aem.a().a(xm.bg);
                    if (primTarget != null) {
                        Vector2 cPos = new Vector2();
                        getBodyCenterWorld(caster, cPos);
                        V2SocolaRayEffect ray = new V2SocolaRayEffect(screen, caster, cPos.x, cPos.y, primTarget, socolaMs);
                        screen.a((xv) ray);
                    }
                }
                return;
            }
            // #46 Huýt sáo (Xayda, NRO tid=21): 3s musical notes floating ABOVE character's head!
            if (skillId == SKILL_HUYT_SAO_NRO) {
                int hsLv = Math.max(1, Math.min(7, (int) in.c()));
                int vfxMs = in.e();
                int count = in.c() & 0xFF;
                if (!caster.aa) {
                    caster.a(caster.x ? xp.ae : xp.ad);
                }
                aem.a().a(xm.af);
                V2BehindAuraEffect hsAura = new V2BehindAuraEffect(caster, SKILL_MASENKO_V2, 0.70f, 1.05f + hsLv * 0.02f);
                int modelIdx = (caster.aj != null) ? caster.b((xv) caster.aj) : -1;
                if (modelIdx >= 0) caster.a(modelIdx, (xv) hsAura);
                else caster.a(0, (xv) hsAura);

                int noteDurationMs = Math.max(2200, Math.min(3200, vfxMs));
                boolean casterIncluded = false;
                for (int i = 0; i < count; i++) {
                    int aid = in.e();
                    abh ally = (abh.aa() != null && abh.aa().a == aid) ? abh.aa() : screen.a(aid);
                    if (ally != null) {
                        if (ally == caster) casterIncluded = true;
                        V2WhistleNotesEffect prevNotes = ally.b(V2WhistleNotesEffect.class);
                        if (prevNotes != null) prevNotes.finishNow();
                        ally.a(new xv[]{new V2WhistleNotesEffect(ally, noteDurationMs)});
                    }
                }
                if (!casterIncluded) {
                    V2WhistleNotesEffect prevNotes = caster.b(V2WhistleNotesEffect.class);
                    if (prevNotes != null) prevNotes.finishNow();
                    caster.a(new xv[]{new V2WhistleNotesEffect(caster, noteDurationMs)});
                }
                return;
            }
            // #47 Trói (Xayda, NRO tid=23): shoots rope from outstretched hand & holds taut until broken/expired!
            if (skillId == SKILL_TROI_NRO) {
                byte sub = in.c();
                byte primType = in.c();
                int primId = in.e();
                xy primTarget = (primType == 0) ? screen.d(primId) : screen.a(primId);
                if (sub == 2) {
                    V2TroiHoldComponent prevHold = caster.b(V2TroiHoldComponent.class);
                    if (prevHold != null) {
                        prevHold.dismiss();
                    } else if (!caster.q()) {
                        xp curPose = caster.h();
                        if (curPose == xp.ah || curPose == xp.ai || curPose == xp.aj || curPose == xp.ak
                            || curPose == xp.aw || curPose == xp.ax || curPose == xp.be || curPose == xp.bf) {
                            caster.a(caster.x ? xp.de : xp.db);
                        }
                    }
                    if (primTarget != null) {
                        clearStatusOverlay(primTarget, STATUS_TROI);
                    }
                    return;
                }
                int bindMs = in.e();
                if (sub == 0) {
                    V2TroiHoldComponent prevHold = caster.b(V2TroiHoldComponent.class);
                    if (prevHold != null) {
                        prevHold.dismiss();
                    }
                    if (primTarget != null) {
                        caster.a(primTarget);
                    }
                    aem.a().a(xm.bq);
                    if (primTarget != null && bindMs > 0) {
                        V2TroiHoldComponent holdComp = new V2TroiHoldComponent(caster, primTarget, bindMs);
                        caster.a(new xv[]{holdComp});
                    }
                }
                return;
            }
            // #40 Kaioken (Trái Đất, 7 cấp chuẩn NRO SkillPaint 63..69 + Hào quang lửa đỏ Tinh Linh Rồng 15..18):
            if (skillId == SKILL_KAIOKEN_NRO) {
                int kaioLv = Math.max(1, Math.min(7, (int) in.c()));
                byte primType = in.c();
                int primId = in.e();
                xy primTarget = (primType == 0) ? screen.d(primId) : screen.a(primId);

                Array<ajb> kaioHits = new Array<ajb>();
                int mobCount = in.c() & 0xFF;
                for (int i = 0; i < mobCount; i++) {
                    int mid = in.e();
                    long dmg = in.f();
                    boolean crit = in.c() == 1;
                    aat mob = screen.d(mid);
                    if (mob != null) {
                        kaioHits.add(new ajb(mob, dmg, crit));
                    }
                }
                int playerCount = in.c() & 0xFF;
                for (int i = 0; i < playerCount; i++) {
                    int pid = in.e();
                    long dmg = in.f();
                    boolean crit = in.c() == 1;
                    abh pl = screen.a(pid);
                    if (pl != null) {
                        kaioHits.add(new ajb(pl, dmg, crit));
                    }
                }

                if (primTarget == null && kaioHits.size > 0) {
                    primTarget = kaioHits.get(0).a;
                }
                if (caster.v != null) {
                    caster.v.a = primTarget;
                }
                if (primTarget != null) {
                    caster.a(primTarget);
                }

                V2CastEffect prevCast = caster.b(V2CastEffect.class);
                if (prevCast != null) {
                    prevCast.interruptAndFlush();
                }
                V2BehindAuraEffect prevAura = caster.b(V2BehindAuraEffect.class);
                if (prevAura != null) {
                    prevAura.finishNow();
                }

                float totalKaioSec = (kaioLv >= 6) ? 0.48f : (kaioLv >= 5 ? 0.46f : (kaioLv >= 3 ? 0.44f : 0.42f));
                float auraScale = 1.05f + (kaioLv - 1) * 0.03f;
                V2BehindAuraEffect kaioAura = new V2BehindAuraEffect(caster, SKILL_KAIOKEN_NRO, totalKaioSec + 0.06f, auraScale);
                int modelIdx = (caster.aj != null) ? caster.b((xv) caster.aj) : -1;
                if (modelIdx >= 0) {
                    caster.a(modelIdx, (xv) kaioAura);
                } else {
                    caster.a(0, (xv) kaioAura);
                }

                V2KaiokenEffect kaioEff = new V2KaiokenEffect(
                    screen, caster, primTarget, kaioLv, totalKaioSec, kaioAura, kaioHits
                );
                caster.a(new xv[]{kaioEff});
                return;
            }
            // Planet-specific NRO Melee Clones (#38 Chiêu đấm Demon - Namếc, #39 Chiêu đấm Galick - Xayda):
            if (skillId == 38 || skillId == 39) {
                if (caster.aa) {
                    caster.a(caster.x ? xp.u : xp.r);
                } else if (caster.x) {
                    caster.a((xp) avc.a(new xp[]{xp.u, xp.v, xp.w}));
                } else {
                    caster.a((xp) avc.a(new xp[]{xp.r, xp.s, xp.t}));
                }
                byte primType = in.c();
                int primId = in.e();
                xy primTarget = (primType == 0) ? screen.d(primId) : screen.a(primId);
                if (caster.v != null) {
                    caster.v.a = primTarget;
                }
                if (primTarget != null) {
                    caster.a(primTarget);
                }
                int mobCount = in.c() & 0xFF;
                for (int i = 0; i < mobCount; i++) {
                    int mid = in.e();
                    long dmg = in.f();
                    boolean crit = in.c() == 1;
                    aat mob = screen.d(mid);
                    if (mob != null) {
                        if (!isIdle || caster.v == null) {
                            mob.a(caster, dmg, crit);
                            if (mob.f_()) {
                                zr spark = zr.t.obtain();
                                spark.a(caster.aa ? zr.s : zr.r, caster.aa ? 0.0f : 0.3f, caster.aa ? 0.0f : 0.2f);
                                spark.b(mob);
                                spark.c(caster.i);
                                mob.a(new xv[]{spark});
                            }
                        } else {
                            caster.v.ak.add(new ajb(mob, dmg, crit));
                        }
                    }
                }
                int playerCount = in.c() & 0xFF;
                for (int i = 0; i < playerCount; i++) {
                    int pid = in.e();
                    long dmg = in.f();
                    boolean crit = in.c() == 1;
                    abh pl = screen.a(pid);
                    if (pl != null) {
                        if (!isIdle || caster.v == null) {
                            pl.a(caster, dmg, crit);
                            if (pl.f_()) {
                                zr spark = zr.t.obtain();
                                spark.a(caster.aa ? zr.s : zr.r, caster.aa ? 0.0f : 0.3f, caster.aa ? 0.0f : 0.2f);
                                spark.b(pl);
                                spark.c(caster.i);
                                pl.a(new xv[]{spark});
                            }
                        } else {
                            caster.v.ak.add(new ajb(pl, dmg, crit));
                        }
                    }
                }
                return;
            }
            if (skillId != SKILL_KAMEJOKO_V2 && skillId != SKILL_GALICK_HO_V2 && skillId != SKILL_MASENKO_V2) {
                return;
            }

            int skillLv = Math.max(1, Math.min(7, (int) in.c()));
            byte targetType = in.c();
            int primaryId = in.e();
            xy primaryTarget = (targetType == 0) ? screen.d(primaryId) : screen.a(primaryId);

            Array<ajb> hits = new Array<ajb>();
            int mobCount = in.c() & 0xFF;
            for (int i = 0; i < mobCount; i++) {
                int mid = in.e();
                long dmg = in.f();
                boolean crit = in.c() == 1;
                aat mob = screen.d(mid);
                if (mob != null) {
                    hits.add(new ajb(mob, dmg, crit));
                }
            }
            int playerCount = in.c() & 0xFF;
            for (int i = 0; i < playerCount; i++) {
                int pid = in.e();
                long dmg = in.f();
                boolean crit = in.c() == 1;
                abh pl = screen.a(pid);
                if (pl != null) {
                    hits.add(new ajb(pl, dmg, crit));
                }
            }

            if (primaryTarget == null && hits.size > 0) {
                primaryTarget = hits.get(0).a;
            }
            if (caster.v != null) {
                caster.v.a = primaryTarget;
            }
            if (primaryTarget != null) {
                caster.a(primaryTarget);
            }

            V2CastEffect prevCast = caster.b(V2CastEffect.class);
            if (prevCast != null) {
                prevCast.interruptAndFlush();
            }
            V2BehindAuraEffect prevAura = caster.b(V2BehindAuraEffect.class);
            if (prevAura != null) {
                prevAura.finishNow();
            }

            int lvIdx = skillLv - 1;
            boolean inAir = caster.x;
            float prepSec;
            float totalCastSec;
            if (skillId == SKILL_GALICK_HO_V2) {
                prepSec = inAir ? NAMEK_PREP_AIR[lvIdx] : NAMEK_PREP_GROUND[lvIdx];
                totalCastSec = inAir ? NAMEK_TOTAL_AIR[lvIdx] : NAMEK_TOTAL_GROUND[lvIdx];
            } else if (skillId == SKILL_MASENKO_V2) {
                prepSec = inAir ? XAYDA_PREP_AIR[lvIdx] : XAYDA_PREP_GROUND[lvIdx];
                totalCastSec = inAir ? XAYDA_TOTAL_AIR[lvIdx] : XAYDA_TOTAL_GROUND[lvIdx];
            } else {
                prepSec = inAir ? EARTH_PREP_AIR[lvIdx] : EARTH_PREP_GROUND[lvIdx];
                totalCastSec = inAir ? EARTH_TOTAL_AIR[lvIdx] : EARTH_TOTAL_GROUND[lvIdx];
            }

            // 1. Insert Charging Ki Aura STRICTLY BEHIND character model (before caster.aj)
            V2BehindAuraEffect behindAura = new V2BehindAuraEffect(caster, skillId, totalCastSec);
            int modelIdx = (caster.aj != null) ? caster.b((xv) caster.aj) : -1;
            if (modelIdx >= 0) {
                caster.a(modelIdx, (xv) behindAura);
            } else {
                caster.a(0, (xv) behindAura);
            }

            // 2. Attach front V2CastEffect for palm charge sphere(s) + poses + dart launch
            V2CastEffect castEff = new V2CastEffect(
                screen, caster, primaryTarget, skillId, skillLv, prepSec, totalCastSec, behindAura, hits
            );
            caster.a(new xv[]{castEff});
        } catch (Throwable t) {
            System.err.println("[V2SkillEngine] handleCmd18 error: " + t);
        }
    }

    static void drawIconScaled(acw g, int iconId, float wx, float wy, float scale, float angleDeg, boolean flipX, acv anchor) {
        if (iconId <= 0 || scale <= 0.005f) return;
        acx img = acx.a(iconId);
        if (img == null || img.d() == null) return;
        img.a(flipX);
        float w = img.b() * scale;
        float h = img.c() * scale;
        g.a(img, wx, wy, w, h, angleDeg, anchor);
        img.e();
    }

    // =========================================================================
    // LAYER BEHIND CHARACTER: HÀO QUANG ĐẰNG SAU LỚP NHÂN VẬT
    // Tự động co giãn theo kích thước nhân vật (Chibi / Người lớn / Khỉ Đột / Khổng Lồ)
    // =========================================================================
    public static final class V2BehindAuraEffect extends yn {
        private final abh caster;
        private final int skillId;
        private final int[] auraFrames;
        private final float baseAuraScale;
        private final float durationSec;
        private float elapsedSec = 0f;
        private long animTickMs;
        private int animIdx = 0;
        private boolean finished = false;

        public V2BehindAuraEffect(abh caster, int skillId, float durationSec) {
            this(caster, skillId, durationSec, -1f);
        }

        public V2BehindAuraEffect(abh caster, int skillId, float durationSec, float customScale) {
            super();
            this.caster = caster;
            this.skillId = skillId;
            this.durationSec = durationSec;
            if (skillId == SKILL_GALICK_HO_V2) {
                this.auraFrames = NAMEK_GREEN_AURA;
                this.baseAuraScale = (customScale > 0f) ? customScale : 1.00f;
            } else if (skillId == SKILL_MASENKO_V2) {
                this.auraFrames = XAYDA_GOLD_AURA;
                this.baseAuraScale = (customScale > 0f) ? customScale : 1.00f;
            } else if (skillId == SKILL_KAIOKEN_NRO) {
                this.auraFrames = KAIOKEN_RED_AURA;
                this.baseAuraScale = (customScale > 0f) ? customScale : 1.08f;
            } else {
                this.auraFrames = EARTH_WHITE_AURA;
                this.baseAuraScale = (customScale > 0f) ? customScale : 1.00f;
            }
            this.b(caster);
            this.a(true);
            this.animTickMs = System.currentTimeMillis();
        }

        @Override
        protected void b(float dt) {
            super.b(dt);
            if (finished) return;
            if (caster == null || caster.q()) {
                finishNow();
                return;
            }
            if (avc.b(animTickMs, 45)) {
                animTickMs = System.currentTimeMillis();
                animIdx++;
            }
            elapsedSec += Math.min(dt, 0.06f);
            if (elapsedSec >= durationSec) {
                finishNow();
            }
        }

        @Override
        protected void c(acw g) {
            // Drawn in Z4 EffectBehind pass (abr.java) via renderBehind(g) so aura never covers character face/body.
        }

        /** Z4: Called by abr.java during EffectBehind pass before character body (Z5) is drawn. */
        public void renderBehind(acw g) {
            if (finished || caster == null || caster.s) return;
            Vector2 pos = caster.e();
            Rectangle bounds = caster.g();
            float halfH = (bounds != null && bounds.height > 0f) ? (bounds.height * 0.5f) : 0.45f;
            float bodyRatio = bodyScaleRatio(caster);
            float bulk = silhouetteBulkFactor(caster);
            float dynScale = baseAuraScale * bodyRatio * bulk;
            float yBase = (skillId == SKILL_KAMEJOKO_V2) ? 0.20f : 0.26f;
            float footX = pos.x;
            float footY = pos.y - halfH - (yBase * bodyRatio);
            int frameId = auraFrames[animIdx % auraFrames.length];
            drawIconScaled(g, frameId, footX, footY, dynScale, 0f, caster.i, acv.h);
        }

        void finishNow() {
            if (finished) return;
            finished = true;
            this.aa();
        }

        @Override
        public void ab() {
        }
    }

    // =========================================================================
    // PHASE 1: DÁNG VẬN CHIÊU + QUẢ CẦU TỤ CHUẨN TÂM BÀN TAY CHO MỌI HÌNH DÁNG (1..248)
    // =========================================================================
    public static final class V2CastEffect extends yn {
        private final ajx screen;
        private final abh caster;
        private final xy target;
        private final int skillId;
        private final int skillLv;
        private final float dartScale;
        private final float prepDurationSec;
        private final float totalDurationSec;
        private final V2BehindAuraEffect behindAura;
        private final Array<ajb> hits;
        private final Vector2 tmpHandA = new Vector2();
        private final Vector2 tmpHandB = new Vector2();

        private float elapsedSec = 0f;
        private boolean thrown = false;
        private boolean finished = false;
        private boolean hidNativeBehindRing = false;
        private long animTickMs;
        private int animStep = 0;

        public V2CastEffect(
            ajx screen, abh caster, xy target, int skillId, int skillLv,
            float prepDurationSec, float totalDurationSec, V2BehindAuraEffect behindAura, Array<ajb> hits
        ) {
            super();
            this.screen = screen;
            this.caster = caster;
            this.target = target;
            this.skillId = skillId;
            this.skillLv = skillLv;
            this.dartScale = dartScaleForLevel(skillLv);
            this.prepDurationSec = prepDurationSec;
            this.totalDurationSec = totalDurationSec;
            this.behindAura = behindAura;
            this.hits = hits;
            this.b(caster);
            this.a(true);
            this.animTickMs = System.currentTimeMillis();

            applyPreparePose();
            if (skillId == SKILL_GALICK_HO_V2) {
                aem.a().a(xm.bk);
            } else if (skillId == SKILL_MASENKO_V2) {
                aem.a().a(xm.bq);
            } else {
                aem.a().a(xm.ad);
            }
        }

        private void applyPreparePose() {
            if (skillId == SKILL_GALICK_HO_V2) {
                caster.a(caster.x ? xp.co : xp.cn);
            } else if (skillId == SKILL_MASENKO_V2) {
                // Horizontal 2-arms-wide pose: Monkey (cid=1 / caster.aa) uses xp.ah/xp.aj (8685/8686 WITHOUT triggering abt Self-Destruct yellow whirlwind!); Humans use xp.aw/xp.ax (1310/1311)!
                if (caster.aa || caster.w == 1) {
                    caster.a(caster.x ? xp.aj : xp.ah);
                } else {
                    caster.a(caster.x ? xp.ax : xp.aw);
                }
            } else {
                caster.a(caster.x ? xp.aa : xp.z);
            }
        }

        private void applyThrowPose() {
            if (skillId == SKILL_GALICK_HO_V2) {
                caster.a(caster.x ? xp.bu : xp.bt);
            } else if (skillId == SKILL_MASENKO_V2) {
                caster.a(caster.x ? xp.az : xp.ay);
            } else {
                caster.a(caster.x ? xp.ac : xp.ab);
            }
        }

        private void restoreNativeBehindIfHidden() {
            if (!hidNativeBehindRing) return;
            hidNativeBehindRing = false;
            if (caster != null) {
                abr eb = caster.b(abr.class);
                if (eb != null) eb.a(true);
            }
        }

        @Override
        protected void b(float dt) {
            super.b(dt);
            if (finished) return;
            if (caster == null || caster.q()) {
                flushHitsWithoutProjectile();
                finishNow();
                return;
            }
            if (target != null && !thrown) {
                caster.a(target);
            }

            if (avc.b(animTickMs, 38)) {
                animTickMs = System.currentTimeMillis();
                animStep++;
            }

            elapsedSec += Math.min(dt, 0.06f);
            if (!thrown && elapsedSec >= prepDurationSec) {
                triggerThrow();
            } else if (!thrown) {
                applyPreparePose();
            } else {
                applyThrowPose();
            }

            if (elapsedSec >= totalDurationSec) {
                if (!caster.q()) {
                    caster.a(caster.x ? xp.q : xp.db);
                }
                finishNow();
            }
        }

        private void triggerThrow() {
            if (thrown) return;
            thrown = true;
            restoreNativeBehindIfHidden();
            if (target != null) {
                caster.a(target);
            }
            applyThrowPose();
            spawnProjectile();
        }

        void interruptAndFlush() {
            if (finished) return;
            if (!thrown) {
                triggerThrow();
            }
            finishNow();
        }

        private void spawnProjectile() {
            if (skillId == SKILL_GALICK_HO_V2) {
                getRigWorld(caster, SLOT_MASENKO_THRW, tmpHandA);
            } else if (skillId == SKILL_MASENKO_V2) {
                getRigWorld(caster, SLOT_FINAL_FLASH, tmpHandA);
            } else {
                getRigWorld(caster, SLOT_KAME_THRW, tmpHandA);
            }
            float dirSign = caster.i ? -1f : 1f;
            V2ProjectileEffect proj = new V2ProjectileEffect(
                screen, caster, target, skillId, skillLv, dartScale, tmpHandA.x, tmpHandA.y, dirSign, hits
            );
            screen.a((xv) proj);
        }

        private void flushHitsWithoutProjectile() {
            if (thrown || hits == null) return;
            for (int i = 0; i < hits.size; i++) {
                ajb h = hits.get(i);
                if (h != null) h.a(caster);
            }
            hits.clear();
        }

        private void finishNow() {
            if (finished) return;
            finished = true;
            restoreNativeBehindIfHidden();
            if (behindAura != null) {
                behindAura.finishNow();
            }
            this.aa();
        }

        @Override
        protected void c(acw g) {
            if (finished || thrown || caster == null || caster.s) return;
            boolean flip = caster.i;
            float orbRatio = bodyScaleRatio(caster);
            float tierScale = dartScale * orbRatio;
            float dirSign = flip ? -1.0f : 1.0f;

            if (skillId == SKILL_GALICK_HO_V2) {
                getRigWorld(caster, SLOT_MAKANKO_PREP, tmpHandA);
                int frame = PURPLE_CHARGE_BALL[animStep % PURPLE_CHARGE_BALL.length];
                drawIconScaled(g, frame, tmpHandA.x, tmpHandA.y, tierScale, 0f, flip, acv.e);
                // Overlay crackling lightning spark (762..766) dead-center on the exact same orb core!
                int sIdx = animStep % MAKANKO_SPARK_FRAMES.length;
                float sx = tmpHandA.x - dirSign * (MAKANKO_SPARK_DX[sIdx] * tierScale / 100.0f);
                float sy = tmpHandA.y - (MAKANKO_SPARK_DY[sIdx] * tierScale / 100.0f);
                drawIconScaled(g, MAKANKO_SPARK_FRAMES[sIdx], sx, sy, tierScale, 0f, flip, acv.e);
            } else if (skillId == SKILL_MASENKO_V2) {
                getRigWorld(caster, SLOT_DEMON_WAVE_L, tmpHandA);
                getRigWorld(caster, SLOT_DEMON_WAVE_R, tmpHandB);
                // Pull smaller orbs (40%/70%) slightly inward to stay right on the open horizontal fingertips!
                float inwardShift = (1.0f - dartScale) * 0.16f * orbRatio;
                int syncFrame = GOLD_CHARGE_BALL[animStep % GOLD_CHARGE_BALL.length];
                drawIconScaled(g, syncFrame, tmpHandA.x + dirSign * inwardShift, tmpHandA.y, tierScale, 0f, flip, acv.e);
                drawIconScaled(g, syncFrame, tmpHandB.x - dirSign * inwardShift, tmpHandB.y, tierScale, 0f, !flip, acv.e);
            } else {
                getRigWorld(caster, SLOT_KAME_PREP, tmpHandA);
                int frame = BLUE_CHARGE_BALL[animStep % BLUE_CHARGE_BALL.length];
                drawIconScaled(g, frame, tmpHandA.x, tmpHandA.y, tierScale, 0f, flip, acv.e);
            }
        }

        @Override
        public void ab() {
        }
    }

    // =========================================================================
    // PHASE 2: 1 VIÊN ĐẠN DUY NHẤT (10% -> 20% -> 30% -> 40% -> 50% -> 70% -> 100%)
    //          CĂN TÂM CHUẨN GIỮA BÀN TAY KHI THU NHỎ HAY PHÓNG TO CHO MỌI NHÂN VẬT
    // =========================================================================
    public static final class V2ProjectileEffect extends zy {
        private static final float SPEED_UNITS_PER_SEC = 15.5f;
        private static final float WHITE_CORE_OFFSET_UNITS = 0.545f;
        private static final float PALM_TO_CORE_LAUNCH_UNITS = 1.42f;

        private final ajx screen;
        private final abh caster;
        private final xy target;
        private final int skillId;
        private final int skillLv;
        private final float dartScale;
        private final Array<ajb> hits;
        private final int[] dartFrames;

        private float curX;
        private float curY;
        private float targetX;
        private float targetY;
        private float curAngleDeg;
        private float lifeSec = 0f;
        private int liveTicks = 0;
        private boolean impacted = false;
        private boolean pointBlankOvershoot = false;

        private long animTickMs;
        private int animIdx = 0;

        public V2ProjectileEffect(
            ajx screen, abh caster, xy target, int skillId, int skillLv,
            float dartScale, float palmX, float palmY, float dirSign, Array<ajb> hits
        ) {
            super(screen);
            this.screen = screen;
            this.caster = caster;
            this.target = target;
            this.skillId = skillId;
            this.skillLv = skillLv;
            this.dartScale = dartScale;
            this.hits = hits;

            if (skillId == SKILL_GALICK_HO_V2) {
                this.dartFrames = PURPLE_DART_FRAMES;
            } else if (skillId == SKILL_MASENKO_V2) {
                this.dartFrames = GOLD_DART_FRAMES;
            } else {
                this.dartFrames = BLUE_DART_FRAMES;
            }

            if (target != null) {
                Vector2 tp = target.e();
                this.targetX = tp.x;
                this.targetY = tp.y;
            } else {
                this.targetX = palmX + dirSign * 4.8f;
                this.targetY = palmY;
            }

            float dx0 = this.targetX - palmX;
            float dy0 = this.targetY - palmY;
            float initDist = (float) Math.hypot(dx0, dy0);
            float rad0 = MathUtils.atan2(dy0, dx0);
            this.curAngleDeg = rad0 * 57.295776f;

            float forwardStart = PALM_TO_CORE_LAUNCH_UNITS * dartScale;
            if (forwardStart >= initDist - 0.15f) {
                this.pointBlankOvershoot = true;
            }
            this.curX = palmX + MathUtils.cos(rad0) * forwardStart;
            this.curY = palmY + MathUtils.sin(rad0) * forwardStart;

            this.animTickMs = System.currentTimeMillis();
            this.c(false);
            this.a(true);
            this.a(curX, curY, 0f);
        }

        @Override
        protected void b(float dt) {
            if (impacted) return;
            float stepDt = Math.min(dt, 0.05f);
            lifeSec += stepDt;
            liveTicks++;

            if (avc.b(animTickMs, 42)) {
                animTickMs = System.currentTimeMillis();
                animIdx++;
            }

            if (target != null && target.f() && !target.j()) {
                Vector2 tp = target.e();
                targetX = tp.x;
                targetY = tp.y;
            }

            if (pointBlankOvershoot) {
                if (liveTicks >= 2) {
                    triggerImpact();
                }
                return;
            }

            float dx = targetX - curX;
            float dy = targetY - curY;
            float distRem = (float) Math.hypot(dx, dy);
            if (distRem > 0.001f) {
                curAngleDeg = MathUtils.atan2(dy, dx) * 57.295776f;
            }

            float stepMove = SPEED_UNITS_PER_SEC * stepDt;
            if (distRem <= Math.max(0.20f, stepMove) || lifeSec >= 2.6f) {
                curX = targetX;
                curY = targetY;
                triggerImpact();
                return;
            }

            curX += (dx / distRem) * stepMove;
            curY += (dy / distRem) * stepMove;
            this.a(curX, curY, 0f);
        }

        private void triggerImpact() {
            if (impacted) return;
            impacted = true;

            if (hits != null) {
                for (int i = 0; i < hits.size; i++) {
                    ajb h = hits.get(i);
                    if (h != null) h.a(this);
                }
                hits.clear();
            }

            aem.a().a(xm.y);
            V2ExplosionEffect exp = new V2ExplosionEffect(screen, targetX, targetY, dartScale);
            screen.a((xv) exp);

            this.aa();
        }

        @Override
        protected void c(acw g) {
            if (impacted) return;
            int frameId = dartFrames[animIdx % dartFrames.length];
            float rad = curAngleDeg * 0.017453292f;
            float shift = WHITE_CORE_OFFSET_UNITS * dartScale;
            float drawCx = curX - MathUtils.cos(rad) * shift;
            float drawCy = curY - MathUtils.sin(rad) * shift;
            drawIconScaled(g, frameId, drawCx, drawCy, dartScale, curAngleDeg, false, acv.e);
        }
    }

    // =========================================================================
    // PHASE 3: VỤ NỔ TRÚNG ĐÍCH — CO GIÃN ĐỒNG BỘ 40% (Lv.1-3) / 70% (Lv.4-6) / 100% (Lv.7)
    // =========================================================================
    public static final class V2ExplosionEffect extends zy {
        private final float wx;
        private final float wy;
        private final float expScale;
        private long lastFrameMs;
        private int frameIdx = 0;
        private boolean done = false;

        public V2ExplosionEffect(ajx screen, float wx, float wy) {
            this(screen, wx, wy, 1.0f);
        }

        public V2ExplosionEffect(ajx screen, float wx, float wy, float expScale) {
            super(screen);
            this.wx = wx;
            this.wy = wy;
            this.expScale = expScale;
            this.lastFrameMs = System.currentTimeMillis();
            this.c(false);
            this.a(true);
            this.a(wx, wy, 0f);
        }

        @Override
        protected void b(float dt) {
            if (done) return;
            if (avc.b(lastFrameMs, 50)) {
                lastFrameMs = System.currentTimeMillis();
                frameIdx++;
                if (frameIdx >= EXPLODE_FRAMES.length) {
                    done = true;
                    this.aa();
                }
            }
        }

        @Override
        protected void c(acw g) {
            if (done || frameIdx >= EXPLODE_FRAMES.length) return;
            drawIconScaled(g, EXPLODE_FRAMES[frameIdx], wx, wy, expScale, 0f, false, acv.e);
        }
    }

    // =========================================================================
    // #40 KAIOKEN NRO (7 CẤP CHUẨN SKILLPAINT 63..69 + HÀO QUANG LỬA ĐỎ TINH LINH RỒNG 15..18)
    //   - Layer sau lưng: V2BehindAuraEffect (15, 16, 17, 18 gốc Tinh Linh Rồng)
    //   - Pose rực sáng Kaioken NRO: 35311 (Đỏ) <-> 35312 (Cam vàng) -> 35313 (Lướt tấn công)
    //   - Cầu sét Kaioken quanh người & nổ trúng đích: 35314 (Đỏ) <-> 35315 (Cam)
    //   - Sóng xung kích cận chiến đa hướng: 35316..35322
    //   - Linh hồn Khỉ Đột Oozaru gầm thét (Lv.6 Vàng 35324, Lv.7 Đỏ 35323 <-> Vàng 35324)
    // =========================================================================
    public static final class V2KaiokenEffect extends yn {
        private final ajx screen;
        private final abh caster;
        private final xy target;
        private final int kaioLv;
        private final float totalSec;
        private final V2BehindAuraEffect behindAura;
        private final Array<ajb> hits;
        private final Vector2 tmpCenter = new Vector2();
        private final Vector2 tmpTarget = new Vector2();

        private float elapsedSec = 0f;
        private boolean impacted = false;
        private boolean earlyOozaruBurstDone = false;
        private boolean finished = false;
        private boolean baseModelHidden = false;
        private int curStep = -1;

        public V2KaiokenEffect(
            ajx screen, abh caster, xy target, int kaioLv,
            float totalSec, V2BehindAuraEffect behindAura, Array<ajb> hits
        ) {
            super();
            this.screen = screen;
            this.caster = caster;
            this.target = target;
            this.kaioLv = Math.max(1, Math.min(7, kaioLv));
            this.totalSec = totalSec;
            this.behindAura = behindAura;
            this.hits = hits;
            this.b(caster);
            this.a(true);

            aem.a().a(xm.af);
            applyStepPose(0);
        }

        private void setBaseModelHidden(boolean hide) {
            if (caster == null) return;
            boolean wantHide = hide && !caster.aa;
            if (baseModelHidden == wantHide) return;
            abm model = caster.ac();
            if (model != null) {
                model.a(!wantHide);
                baseModelHidden = wantHide;
            }
        }

        private void restoreBaseModel() {
            if (caster != null) {
                abm model = caster.ac();
                if (model != null) {
                    model.a(true);
                }
            }
            baseModelHidden = false;
        }

        private int customPoseForStep(int step) {
            if (caster == null || caster.aa) return 0;
            switch (kaioLv) {
                case 1:
                    return (step == 2 || step == 7) ? KAIOKEN_POSE_DASH : 0;
                case 2:
                    return (step == 0 || step == 3) ? KAIOKEN_POSE_DASH : 0;
                case 3:
                    return (step == 2 || step == 6) ? KAIOKEN_POSE_DASH : 0;
                case 4:
                    return (step == 3 || step == 7) ? KAIOKEN_POSE_DASH : 0;
                case 5:
                    if (step == 0 || step == 2) return KAIOKEN_POSE_RED;
                    if (step == 1 || step == 3) return KAIOKEN_POSE_ORANGE;
                    if (step == 4 || step == 8) return KAIOKEN_POSE_DASH;
                    return 0;
                case 6:
                    if (step == 0 || step == 2) return KAIOKEN_POSE_RED;
                    if (step == 1 || step == 8) return KAIOKEN_POSE_ORANGE;
                    if (step == 3 || step == 9) return KAIOKEN_POSE_DASH;
                    return 0;
                default: // Lv.7 (Skill 69 Max Kaioken)
                    if (step == 0 || step == 6) return KAIOKEN_POSE_ORANGE;
                    if (step == 5) return KAIOKEN_POSE_RED;
                    if (step == 1 || step == 9) return KAIOKEN_POSE_DASH;
                    return 0;
            }
        }

        private void applyStepPose(int step) {
            if (caster == null || caster.q()) return;
            int customPose = customPoseForStep(step);
            if (customPose != 0) {
                setBaseModelHidden(true);
                return;
            }
            setBaseModelHidden(false);
            boolean air = caster.x;
            if (caster.aa) {
                caster.a(air ? xp.u : xp.r);
                return;
            }
            if (step <= 1 && kaioLv <= 4) {
                caster.a(air ? xp.ae : xp.ad);
            } else if (step >= 8) {
                caster.a(air ? xp.w : xp.t);
            } else if ((step & 1) == 0) {
                caster.a(air ? xp.u : xp.r);
            } else {
                caster.a(air ? xp.v : xp.s);
            }
        }

        private void resolveTargetVisualCenter(Vector2 out, float fallbackX, float fallbackY) {
            if (target != null && target.f()) {
                if (target instanceof abh) {
                    getBodyCenterWorld((abh) target, out);
                    return;
                }
                Vector2 tp = target.e();
                Rectangle tb = target.g();
                out.x = tp.x;
                out.y = tp.y + ((tb != null && tb.height > 0.25f) ? tb.height * 0.12f : 0.08f);
                return;
            }
            out.set(fallbackX, fallbackY);
        }

        private void triggerImpactNow() {
            if (impacted) return;
            impacted = true;

            if (hits != null) {
                for (int i = 0; i < hits.size; i++) {
                    ajb h = hits.get(i);
                    if (h == null) continue;
                    xy ht = h.a;
                    h.a(caster != null ? (xy) caster : (xy) this);
                    if (ht != null) {
                        zr spark = zr.t.obtain();
                        spark.a((caster != null && caster.aa) ? zr.s : zr.r, (caster != null && caster.aa) ? 0.0f : 0.3f, (caster != null && caster.aa) ? 0.0f : 0.2f);
                        spark.b(ht);
                        spark.c(caster != null && caster.i);
                        ht.a(new xv[]{spark});
                    }
                }
                hits.clear();
            }

            if (screen != null && caster != null) {
                getBodyCenterWorld(caster, tmpCenter);
                float dirSign = caster.i ? -1f : 1f;
                float ratio = bodyScaleRatio(caster);
                resolveTargetVisualCenter(tmpTarget, tmpCenter.x + dirSign * 0.95f * ratio, tmpCenter.y);
                float impScale = (0.44f + (kaioLv - 1) * 0.03f) * ratio;
                V2KaiokenImpactEffect imp = new V2KaiokenImpactEffect(screen, tmpTarget.x, tmpTarget.y, impScale);
                screen.a((xv) imp);
                aem.a().a(xm.y);
            }
        }

        void interruptAndFlush() {
            if (finished) return;
            triggerImpactNow();
            finishNow();
        }

        private void finishNow() {
            if (finished) return;
            finished = true;
            restoreBaseModel();
            if (behindAura != null) {
                behindAura.finishNow();
            }
            this.aa();
        }

        @Override
        protected void b(float dt) {
            super.b(dt);
            if (finished) return;
            if (caster == null || caster.q()) {
                triggerImpactNow();
                finishNow();
                return;
            }
            if (target != null && !impacted) {
                caster.a(target);
            }

            elapsedSec += Math.min(dt, 0.05f);
            int totalSteps = (kaioLv >= 5) ? 12 : 11;
            int step = Math.min(totalSteps - 1, (int) ((elapsedSec / totalSec) * totalSteps));
            if (step != curStep) {
                curStep = step;
                applyStepPose(step);
            }

            if (kaioLv == 7 && step >= 3 && !earlyOozaruBurstDone && screen != null) {
                earlyOozaruBurstDone = true;
                getBodyCenterWorld(caster, tmpCenter);
                float dirSign = caster.i ? -1f : 1f;
                float ratio = bodyScaleRatio(caster);
                resolveTargetVisualCenter(tmpTarget, tmpCenter.x + dirSign * 0.95f * ratio, tmpCenter.y);
                V2KaiokenImpactEffect miniImp = new V2KaiokenImpactEffect(screen, tmpTarget.x, tmpTarget.y, 0.42f * ratio);
                screen.a((xv) miniImp);
            }

            int impactStep = (kaioLv >= 6) ? 9 : (kaioLv == 5 ? 7 : (kaioLv == 2 ? 5 : 8));
            if (!impacted && step >= impactStep) {
                triggerImpactNow();
            }

            if (elapsedSec >= totalSec) {
                triggerImpactNow();
                restoreBaseModel();
                if (!caster.q()) {
                    caster.a(caster.x ? xp.de : xp.db);
                }
                finishNow();
            }
        }

        @Override
        protected void c(acw g) {
            if (finished || caster == null || caster.s) return;

            Vector2 pos = caster.e();
            Rectangle bounds = caster.g();
            float halfH = (bounds != null && bounds.height > 0f) ? (bounds.height * 0.5f) : 0.45f;
            abm model = caster.ac();
            float modelScale = liveModelScale(caster);
            boolean giant = caster.aa || caster.z;
            boolean chibi = caster.ai();
            float dxOff = (model != null) ? (model.d.x + model.r.x) : 0f;
            float dyOff = (model != null) ? (model.d.y + model.r.y) : (giant ? (chibi ? -0.675f : -0.755f) : (chibi ? -0.45f : -0.525f));
            boolean flip = caster.i;
            float dirSign = flip ? -1f : 1f;
            float ratio = modelScale / 0.7f;

            int step = Math.max(0, curStep);
            int poseIcon = customPoseForStep(step);

            // 1. Caster Kaioken Lightning Sphere (NRO eff 139: #2146 Red <-> #2147 Orange) at Lv.3, 4, 6, 7
            float cx = pos.x + dxOff * dirSign;
            float footBaseY = pos.y - halfH;
            float torsoY = footBaseY + 0.62f * ratio;
            if ((kaioLv == 3 && step <= 3) || (kaioLv == 4 && step <= 2) || (kaioLv == 6 && step <= 2) || (kaioLv == 7 && step <= 2)) {
                int sphIcon = ((step & 1) == 0) ? KAIOKEN_SPHERE_RED : KAIOKEN_SPHERE_ORANGE;
                drawIconScaled(g, sphIcon, cx, torsoY, 0.48f * ratio, 0f, flip, acv.e);
            }

            // 2. Full-Body NRO Kaioken Glowing Pose (35311 Red, 35312 Orange-Gold, 35313 Red Dash)
            if (poseIcon != 0) {
                float lunge = (poseIcon == KAIOKEN_POSE_DASH) ? (0.16f * ratio) : 0f;
                float poseDrawX = cx + dirSign * lunge;
                float poseDrawY = footBaseY + dyOff;
                drawIconScaled(g, poseIcon, poseDrawX, poseDrawY, modelScale, 0f, flip, acv.h);
            }

            // 3. Directional Crimson Rush Waves, Crescent Sweeps, Corner Plumes & Oozaru Spirit Finisher
            boolean air = caster.x;
            float vfxScale = (0.48f + (kaioLv - 1) * 0.015f) * ratio;

            switch (kaioLv) {
                case 1: {
                    if (step == 3 || step == 4) {
                        drawIconScaled(g, KAIOKEN_WAVE_UP, cx + dirSign * 0.34f * ratio, torsoY + 0.08f * ratio, vfxScale, 0f, flip, acv.e);
                    } else if ((step == 5 || step == 6) && !air) {
                        drawIconScaled(g, KAIOKEN_WAVE_CRESCENT, cx + dirSign * 0.42f * ratio, torsoY - 0.14f * ratio, vfxScale, 0f, flip, acv.e);
                    } else if (step == 8) {
                        drawIconScaled(g, KAIOKEN_BURST_UP_R, cx + dirSign * 0.46f * ratio, torsoY + 0.18f * ratio, vfxScale, 0f, flip, acv.e);
                    } else if (step >= 9) {
                        drawIconScaled(g, KAIOKEN_COMET_UP_R, cx + dirSign * 0.64f * ratio, torsoY + 0.28f * ratio, vfxScale, 0f, flip, acv.e);
                    }
                    break;
                }
                case 2: {
                    if (step == 1) {
                        drawIconScaled(g, KAIOKEN_BURST_UP_R, cx + dirSign * 0.42f * ratio, torsoY + 0.16f * ratio, vfxScale, 0f, flip, acv.e);
                    } else if (step == 2) {
                        drawIconScaled(g, KAIOKEN_COMET_UP_R, cx + dirSign * 0.60f * ratio, torsoY + 0.26f * ratio, vfxScale, 0f, flip, acv.e);
                    } else if (step == 4 || step == 5 || step == 6) {
                        float push = (step - 4) * 0.16f * ratio;
                        drawIconScaled(g, KAIOKEN_WAVE_HORIZ, cx + dirSign * (0.52f * ratio + push), torsoY + 0.04f * ratio, vfxScale, 0f, flip, acv.e);
                    } else if (step == 7 || step == 8) {
                        drawIconScaled(g, KAIOKEN_WAVE_CRESCENT, cx + dirSign * 0.46f * ratio, torsoY - 0.12f * ratio, vfxScale, 0f, flip, acv.e);
                    } else if (step >= 9) {
                        drawIconScaled(g, KAIOKEN_COMET_UP_R, cx + dirSign * 0.58f * ratio, torsoY + 0.24f * ratio, vfxScale, 0f, flip, acv.e);
                    }
                    break;
                }
                case 3: {
                    if (step == 3) {
                        drawIconScaled(g, KAIOKEN_BURST_UP_R, cx + dirSign * 0.44f * ratio, torsoY + 0.16f * ratio, vfxScale, 0f, flip, acv.e);
                    } else if (step == 4) {
                        drawIconScaled(g, KAIOKEN_COMET_UP_R, cx + dirSign * 0.64f * ratio, torsoY + 0.28f * ratio, vfxScale, 0f, flip, acv.e);
                    } else if (step == 5 || step == 6) {
                        drawIconScaled(g, KAIOKEN_WAVE_UP, cx + dirSign * 0.40f * ratio, torsoY + 0.12f * ratio, vfxScale, 0f, flip, acv.e);
                    } else if (step >= 7) {
                        float push = ((step - 7) % 2) * 0.22f * ratio;
                        drawIconScaled(g, KAIOKEN_WAVE_HORIZ, cx + dirSign * (0.56f * ratio + push), torsoY + 0.04f * ratio, vfxScale * 1.05f, 0f, flip, acv.e);
                    }
                    break;
                }
                case 4: {
                    if (step == 4 || step == 5) {
                        drawIconScaled(g, KAIOKEN_WAVE_CRESCENT, cx + dirSign * 0.48f * ratio, torsoY - 0.10f * ratio, vfxScale, 0f, flip, acv.e);
                    } else if (step == 6) {
                        drawIconScaled(g, KAIOKEN_WAVE_HORIZ, cx + dirSign * 0.62f * ratio, torsoY + 0.04f * ratio, vfxScale, 0f, flip, acv.e);
                    } else if (step == 8) {
                        drawIconScaled(g, KAIOKEN_COMET_DN_R, cx + dirSign * 0.52f * ratio, torsoY - 0.08f * ratio, vfxScale * 1.05f, 0f, flip, acv.e);
                    } else if (step >= 9) {
                        drawIconScaled(g, KAIOKEN_BURST_DN_R, cx + dirSign * 0.68f * ratio, torsoY - 0.18f * ratio, vfxScale * 1.06f, 0f, flip, acv.e);
                    }
                    break;
                }
                case 5: {
                    if (step == 5 || step == 6) {
                        drawIconScaled(g, KAIOKEN_WAVE_CRESCENT, cx + dirSign * 0.46f * ratio, torsoY - 0.12f * ratio, vfxScale, 0f, flip, acv.e);
                    } else if (step == 7 || step == 8) {
                        float push = (step - 7) * 0.20f * ratio;
                        drawIconScaled(g, KAIOKEN_WAVE_HORIZ, cx + dirSign * (0.58f * ratio + push), torsoY + 0.04f * ratio, vfxScale * 1.06f, 0f, flip, acv.e);
                    } else if (step == 9) {
                        drawIconScaled(g, KAIOKEN_BURST_UP_R, cx + dirSign * 0.48f * ratio, torsoY + 0.18f * ratio, vfxScale * 1.05f, 0f, flip, acv.e);
                    } else if (step >= 10) {
                        drawIconScaled(g, KAIOKEN_COMET_UP_R, cx + dirSign * 0.68f * ratio, torsoY + 0.28f * ratio, vfxScale * 1.06f, 0f, flip, acv.e);
                    }
                    break;
                }
                case 6: {
                    if (step == 4 || step == 5) {
                        float push = (step - 4) * 0.18f * ratio;
                        drawIconScaled(g, KAIOKEN_WAVE_HORIZ, cx + dirSign * (0.54f * ratio + push), torsoY + 0.04f * ratio, vfxScale, 0f, flip, acv.e);
                    } else if (step == 6) {
                        drawIconScaled(g, KAIOKEN_BURST_UP_R, cx + dirSign * 0.46f * ratio, torsoY + 0.18f * ratio, vfxScale, 0f, flip, acv.e);
                    } else if (step == 7) {
                        drawIconScaled(g, KAIOKEN_COMET_UP_R, cx + dirSign * 0.66f * ratio, torsoY + 0.28f * ratio, vfxScale, 0f, flip, acv.e);
                    } else if (step >= 9) {
                        // Golden Oozaru Spirit Head (NRO eff 149: #2163) surging into target!
                        resolveTargetVisualCenter(tmpTarget, cx + dirSign * 1.15f * ratio, torsoY + 0.08f * ratio);
                        float tProg = Math.min(1.0f, (step - 9 + 0.5f) / 2.5f);
                        float ozX = MathUtils.lerp(cx + dirSign * 0.45f * ratio, tmpTarget.x + dirSign * 0.18f * ratio, tProg);
                        float ozY = MathUtils.lerp(torsoY + 0.10f * ratio, tmpTarget.y + 0.06f * ratio, tProg);
                        drawIconScaled(g, KAIOKEN_OOZARU_GOLD, ozX, ozY, 0.50f * ratio, 0f, flip, acv.e);
                    }
                    break;
                }
                default: { // Lv.7 (NRO Skill 69 Ultimate Twin Oozaru + Full Kaioken Barrage!)
                    resolveTargetVisualCenter(tmpTarget, cx + dirSign * 1.20f * ratio, torsoY + 0.08f * ratio);
                    if (step >= 2 && step <= 4) {
                        // First Oozaru Spirit Rush: Crimson (#2162) <-> Golden (#2163)
                        float tProg = (step - 2 + 0.35f) / 2.6f;
                        float ozX = MathUtils.lerp(cx + dirSign * 0.40f * ratio, tmpTarget.x + dirSign * 0.14f * ratio, tProg);
                        float ozY = MathUtils.lerp(torsoY + 0.10f * ratio, tmpTarget.y + 0.06f * ratio, tProg);
                        int ozIcon = (step == 3) ? KAIOKEN_OOZARU_GOLD : KAIOKEN_OOZARU_RED;
                        drawIconScaled(g, ozIcon, ozX, ozY, 0.52f * ratio, 0f, flip, acv.e);
                    } else if (step == 7) {
                        drawIconScaled(g, KAIOKEN_BURST_UP_R, cx + dirSign * 0.48f * ratio, torsoY + 0.20f * ratio, vfxScale * 1.06f, 0f, flip, acv.e);
                        drawIconScaled(g, KAIOKEN_COMET_UP_R, cx + dirSign * 0.68f * ratio, torsoY + 0.28f * ratio, vfxScale * 1.04f, 0f, flip, acv.e);
                    } else if (step == 8) {
                        drawIconScaled(g, KAIOKEN_COMET_DN_R, cx + dirSign * 0.54f * ratio, torsoY - 0.08f * ratio, vfxScale * 1.06f, 0f, flip, acv.e);
                        drawIconScaled(g, KAIOKEN_BURST_DN_R, cx + dirSign * 0.72f * ratio, torsoY - 0.18f * ratio, vfxScale * 1.06f, 0f, flip, acv.e);
                    } else if (step >= 10) {
                        // Final Roaring Oozaru Finisher + Forward Crimson Wave!
                        float tProg = Math.min(1.0f, (step - 10 + 0.5f) / 1.8f);
                        float ozX = MathUtils.lerp(cx + dirSign * 0.50f * ratio, tmpTarget.x + dirSign * 0.22f * ratio, tProg);
                        float ozY = MathUtils.lerp(torsoY + 0.10f * ratio, tmpTarget.y + 0.06f * ratio, tProg);
                        drawIconScaled(g, KAIOKEN_WAVE_HORIZ, cx + dirSign * 0.55f * ratio, torsoY + 0.04f * ratio, vfxScale * 1.05f, 0f, flip, acv.e);
                        int ozIcon = (step == 10) ? KAIOKEN_OOZARU_RED : KAIOKEN_OOZARU_GOLD;
                        drawIconScaled(g, ozIcon, ozX, ozY, 0.56f * ratio, 0f, flip, acv.e);
                    }
                    break;
                }
            }
        }

        @Override
        public void ab() {
            restoreBaseModel();
        }

        @Override
        public void dispose() {
            restoreBaseModel();
            super.dispose();
        }
    }

    // =========================================================================
    // VỤ NỔ CẦU SÉT KAIOKEN ĐỎ <-> CAM TRÊN MỤC TIÊU (35314 <-> 35315)
    // =========================================================================
    public static final class V2KaiokenImpactEffect extends zy {
        private static final float[] SCALE_CURVE = {0.72f, 1.00f, 1.08f, 0.88f};
        private final float wx;
        private final float wy;
        private final float baseScale;
        private long lastFrameMs;
        private int frameIdx = 0;
        private boolean done = false;

        public V2KaiokenImpactEffect(ajx screen, float wx, float wy, float baseScale) {
            super(screen);
            this.wx = wx;
            this.wy = wy;
            this.baseScale = baseScale;
            this.lastFrameMs = System.currentTimeMillis();
            this.c(false);
            this.a(true);
            this.a(wx, wy, 0f);
        }

        @Override
        protected void b(float dt) {
            if (done) return;
            if (avc.b(lastFrameMs, 38)) {
                lastFrameMs = System.currentTimeMillis();
                frameIdx++;
                if (frameIdx >= SCALE_CURVE.length) {
                    done = true;
                    this.aa();
                }
            }
        }

        @Override
        protected void c(acw g) {
            if (done || frameIdx >= SCALE_CURVE.length) return;
            int iconId = ((frameIdx & 1) == 0) ? KAIOKEN_SPHERE_RED : KAIOKEN_SPHERE_ORANGE;
            float s = baseScale * SCALE_CURVE[frameIdx];
            drawIconScaled(g, iconId, wx, wy, s, (frameIdx * 25f), false, acv.e);
        }
    }

    // =========================================================================
    // STATUS OVERLAY HELPERS (DCTT Blind Stars, Thôi miên Zzz, Sôcôla #4133, Trói Web)
    // =========================================================================
    public static final int STATUS_BLIND  = 1;
    public static final int STATUS_SLEEP  = 2;
    public static final int STATUS_SOCOLA = 3;
    public static final int STATUS_TROI   = 4;

    public static void activateTdhsStunVfx(xy target, int durationMs) {
        if (target == null || durationMs <= 0) return;
        long now = System.currentTimeMillis();
        if (target instanceof abh) {
            abh pl = (abh) target;
            if (pl.v != null) {
                pl.v.c = now;
                pl.v.d = durationMs;
                pl.v.b = true; // Native TDHS overhead stun ring (37..40) without whiteout screen!
                pl.v.h = false;
            }
            attachStatusOverlay(pl, STATUS_BLIND, durationMs);
            if (!pl.q() && pl.a < 100_000) {
                pl.a(xp.m);
            }
        } else if (target instanceof aat) {
            aat mob = (aat) target;
            if (mob.x != null) {
                mob.x.c = now;
                mob.x.d = durationMs;
                mob.x.b = true;
            }
        }
    }

    public static void attachPlayerBlindStars(ajx screen, int playerId, int durationMs) {
        if (durationMs <= 0) return;
        abh pl = (abh.aa() != null && abh.aa().a == playerId)
            ? abh.aa()
            : (screen != null ? screen.a(playerId) : null);
        if (pl != null) {
            activateTdhsStunVfx(pl, durationMs);
        }
    }

    public static void attachStatusOverlay(xy target, int kind, int durationMs) {
        if (target == null || durationMs <= 0) return;
        V2StatusOverlayComponent ov = target.b(V2StatusOverlayComponent.class);
        if (ov == null) {
            ov = new V2StatusOverlayComponent(target);
            target.a(new xv[]{ov});
        }
        ov.activate(kind, durationMs);
    }

    public static void clearStatusOverlay(xy target, int kind) {
        if (target == null) return;
        V2StatusOverlayComponent ov = target.b(V2StatusOverlayComponent.class);
        if (ov != null) {
            ov.clearKind(kind);
        }
        if (target instanceof abh) {
            abh pl = (abh) target;
            if (pl.v != null) {
                if (kind == STATUS_BLIND) { pl.v.b = false; pl.v.d = 0; pl.v.h = false; pl.v.j = 0; }
                else if (kind == STATUS_SLEEP) { pl.v.e = false; pl.v.g = 0; }
                else if (kind == STATUS_TROI) { pl.v.k = false; pl.v.m = 0; }
            }
            if (!pl.q() && pl.h() == xp.m && !isPlayerStunned(pl)) {
                pl.a(pl.x ? xp.de : xp.db);
            }
        }
    }

    public static void clearAllStatusOverlays(xy target) {
        if (target == null) return;
        V2StatusOverlayComponent ov = target.b(V2StatusOverlayComponent.class);
        if (ov != null) {
            ov.clearKind(STATUS_BLIND);
            ov.clearKind(STATUS_SLEEP);
            ov.clearKind(STATUS_SOCOLA);
            ov.clearKind(STATUS_TROI);
        }
        if (target instanceof abh) {
            abh pl = (abh) target;
            if (pl.v != null) {
                pl.v.b = false; pl.v.d = 0;
                pl.v.h = false; pl.v.j = 0;
                pl.v.e = false; pl.v.g = 0;
                pl.v.k = false; pl.v.m = 0;
            }
            setEntityBaseModelVisible(pl, true);
            if (!pl.q() && pl.h() == xp.m) {
                pl.a(pl.x ? xp.de : xp.db);
            }
        }
    }

    private static void setEntityBaseModelVisible(xy entity, boolean visible) {
        if (entity == null) return;
        if (entity instanceof abh) {
            abm m = ((abh) entity).ac();
            if (m != null) m.a(visible);
        } else if (entity instanceof aat) {
            aaw m = entity.b(aaw.class);
            if (m != null) m.a(visible);
        }
    }

    public static final class V2StatusOverlayComponent extends xv<xy> {
        private long blindUntilMs = 0L;
        private long sleepUntilMs = 0L;
        private long socolaUntilMs = 0L;
        private long troiUntilMs = 0L;
        private boolean hidBaseForSocola = false;
        private long animTickMs = System.currentTimeMillis();
        private int animStep = 0;
        private final Vector2 tmpPos = new Vector2();

        public V2StatusOverlayComponent(xy host) {
            super(host);
        }

        public void activate(int kind, int durMs) {
            long exp = System.currentTimeMillis() + durMs;
            if (kind == STATUS_BLIND) blindUntilMs = Math.max(blindUntilMs, exp);
            else if (kind == STATUS_SLEEP) sleepUntilMs = Math.max(sleepUntilMs, exp);
            else if (kind == STATUS_SOCOLA) socolaUntilMs = Math.max(socolaUntilMs, exp);
            else if (kind == STATUS_TROI) troiUntilMs = Math.max(troiUntilMs, exp);
        }

        public boolean isBlindStunActive(long now) {
            return now < blindUntilMs;
        }

        public boolean isSleepActive(long now) {
            return now < sleepUntilMs;
        }

        public boolean isSocolaActive(long now) {
            return now < socolaUntilMs;
        }

        public boolean isTroiBoundActive(long now) {
            return now < troiUntilMs;
        }

        public void clearKind(int kind) {
            if (kind == STATUS_BLIND) blindUntilMs = 0L;
            else if (kind == STATUS_SLEEP) sleepUntilMs = 0L;
            else if (kind == STATUS_SOCOLA) {
                socolaUntilMs = 0L;
                if (hidBaseForSocola) {
                    setEntityBaseModelVisible((xy) this.b, true);
                    hidBaseForSocola = false;
                }
            } else if (kind == STATUS_TROI) troiUntilMs = 0L;
        }

        @Override
        protected void b(float dt) {
            xy host = (xy) this.b;
            if (host == null || host.q()) {
                if (hidBaseForSocola) {
                    setEntityBaseModelVisible(host, true);
                    hidBaseForSocola = false;
                }
                blindUntilMs = sleepUntilMs = socolaUntilMs = troiUntilMs = 0L;
                return;
            }
            long now = System.currentTimeMillis();
            if (avc.b(animTickMs, 95)) {
                animTickMs = now;
                animStep++;
            }
            if (host instanceof abh) {
                abh pl = (abh) host;
                if ((now < blindUntilMs || now < sleepUntilMs || now < troiUntilMs)
                        && pl.a < 100_000 && !pl.q() && pl.h() != xp.m) {
                    pl.a(xp.m);
                }
            }
            boolean socoActive = (now < socolaUntilMs);
            if (socoActive && !hidBaseForSocola) {
                setEntityBaseModelVisible(host, false);
                hidBaseForSocola = true;
            } else if (!socoActive && hidBaseForSocola) {
                setEntityBaseModelVisible(host, true);
                hidBaseForSocola = false;
            }
        }

        @Override
        protected void c(acw g) {
            xy host = (xy) this.b;
            if (host == null || host.q()) return;
            if (host instanceof abh && ((abh) host).s) return;
            long now = System.currentTimeMillis();

            float cx;
            float cy;
            float footY;
            float headY;
            if (host instanceof abh) {
                abh pl = (abh) host;
                getBodyCenterWorld(pl, tmpPos);
                cx = tmpPos.x;
                cy = tmpPos.y;
                Rectangle b = pl.g();
                float hh = (b != null && b.height > 0f) ? b.height * 0.5f : 0.45f;
                footY = pl.e().y - hh;
                headY = cy + 0.65f * bodyScaleRatio(pl);
            } else {
                Vector2 p = host.e();
                Rectangle b = host.g();
                float hh = (b != null && b.height > 0f) ? b.height * 0.5f : 0.42f;
                cx = p.x;
                footY = p.y - hh;
                cy = footY + hh * 0.95f;
                headY = footY + hh * 1.95f;
            }

            // Z3/Z5 Body pass (!IN_Z6_PASS): Socola Polymorph replaces target sprite cleanly with bobbing Chocolate Bar!
            if (!WorldLayerPipeline.IN_Z6_PASS) {
                if (now < socolaUntilMs) {
                    float bob = MathUtils.sinDeg((now % 1200L) * 0.30f) * 0.06f;
                    float tilt = MathUtils.sinDeg((now % 900L) * 0.40f) * 5.0f;
                    drawIconScaled(g, SOCOLA_BAR_ICON, cx, footY + 0.04f + bob, 0.72f, tilt, false, acv.h);
                }
                return;
            }

            // Z6 Front Status/CC pass (IN_Z6_PASS): renders above characters/mobs & Z4 auras!
            // 2. NRO Trói Glowing Energy Web (eff_32 -> 35338 <-> 35339):
            if (now < troiUntilMs) {
                int webIcon = TROI_WEB_ICONS[animStep % TROI_WEB_ICONS.length];
                float pulse = 0.78f + 0.05f * MathUtils.sinDeg((now % 600L) * 0.60f);
                drawIconScaled(g, webIcon, cx, cy, pulse, (animStep * 7f) % 360f, false, acv.e);
            }

            // 3. NRO Thôi miên Floating Red 'Zzz' (eff_41 -> 35343..35345):
            if (now < sleepUntilMs) {
                for (int k = 0; k < 2; k++) {
                    float phase = (((now + k * 550L) % 1100L) / 1100.0f);
                    int zIcon = SLEEP_Z_ICONS[(animStep + k) % SLEEP_Z_ICONS.length];
                    float zx = cx + 0.16f + phase * 0.28f;
                    float zy = headY + 0.05f + phase * 0.52f;
                    float zScale = 0.55f + phase * 0.35f;
                    drawIconScaled(g, zIcon, zx, zy, zScale, 0f, false, acv.e);
                }
            }

            // 4. Unified Thái Dương Hạ San Stun Ring (37..40):
            if (now < blindUntilMs) {
                int stunIcon = TDHS_STUN_RING[animStep % TDHS_STUN_RING.length];
                acx img = acx.a(stunIcon);
                if (img != null) {
                    g.a(img, cx, headY + 0.08f, 0.0f, acv.e);
                }
            }
        }

        @Override
        public void dispose() {
            if (hidBaseForSocola) {
                setEntityBaseModelVisible((xy) this.b, true);
                hidBaseForSocola = false;
            }
            super.dispose();
        }
    }

    // =========================================================================
    // #44 LIÊN HOÀN NRO (7 CẤP NAMẾC: POSE RIÊNG 35325..35327 + SÓNG QUYỀN CƯỚC 35328..35333)
    // =========================================================================
    public static final class V2LienHoanEffect extends yn {
        private final ajx screen;
        private final abh caster;
        private final xy target;
        private final int lhLv;
        private final float totalSec;
        private final V2BehindAuraEffect behindAura;
        private final Array<ajb> hits;
        private final Vector2 tmpCenter = new Vector2();
        private final Vector2 tmpTarget = new Vector2();

        private float elapsedSec = 0f;
        private boolean impacted = false;
        private boolean finished = false;
        private boolean baseModelHidden = false;
        private int curStep = -1;

        public V2LienHoanEffect(
            ajx screen, abh caster, xy target, int lhLv,
            float totalSec, V2BehindAuraEffect behindAura, Array<ajb> hits
        ) {
            super();
            this.screen = screen;
            this.caster = caster;
            this.target = target;
            this.lhLv = Math.max(1, Math.min(7, lhLv));
            this.totalSec = totalSec;
            this.behindAura = behindAura;
            this.hits = hits;
            this.b(caster);
            this.a(true);
            aem.a().a(xm.av);
            applyStepPose(0);
        }

        private void setBaseModelHidden(boolean hide) {
            if (caster == null) return;
            boolean wantHide = hide && !caster.aa;
            if (baseModelHidden == wantHide) return;
            abm model = caster.ac();
            if (model != null) {
                model.a(!wantHide);
                baseModelHidden = wantHide;
            }
        }

        private void restoreBaseModel() {
            if (caster != null) {
                abm model = caster.ac();
                if (model != null) model.a(true);
            }
            baseModelHidden = false;
        }

        private int customPoseForStep(int step) {
            if (caster == null || caster.aa) return 0;
            // Rapid Namekian multi-strike pose swaps (just like Kaioken 63..69 -> 107..113!)
            if (lhLv >= 5) {
                if (step == 0 || step == 4) return LH_POSE_EMERALD;
                if (step == 1 || step == 5) return LH_POSE_GOLDLIME;
                if (step == 2 || step == 7) return LH_POSE_DASH;
                return 0;
            }
            if (step == 1 || step == 6) return LH_POSE_DASH;
            if (lhLv >= 3 && step == 0) return LH_POSE_EMERALD;
            return 0;
        }

        private void applyStepPose(int step) {
            if (caster == null || caster.q()) return;
            if (customPoseForStep(step) != 0) {
                setBaseModelHidden(true);
                return;
            }
            setBaseModelHidden(false);
            boolean air = caster.x;
            if (caster.aa) {
                caster.a(air ? xp.u : xp.r);
                return;
            }
            int mod = step % 4;
            if (mod == 0) caster.a(air ? xp.u : xp.r);
            else if (mod == 1) caster.a(air ? xp.v : xp.s);
            else if (mod == 2) caster.a(air ? xp.w : xp.t);
            else caster.a(air ? xp.y : xp.x);
        }

        private void triggerImpactNow() {
            if (impacted) return;
            impacted = true;
            if (hits != null) {
                for (int i = 0; i < hits.size; i++) {
                    ajb h = hits.get(i);
                    if (h == null) continue;
                    xy ht = h.a;
                    h.a(caster != null ? (xy) caster : (xy) this);
                    if (ht != null) {
                        zr spark = zr.t.obtain();
                        spark.a((caster != null && caster.aa) ? zr.s : zr.r, 0.28f, 0.20f);
                        spark.b(ht);
                        spark.c(caster != null && caster.i);
                        ht.a(new xv[]{spark});
                    }
                }
                hits.clear();
            }
            if (screen != null && caster != null) {
                getBodyCenterWorld(caster, tmpCenter);
                float dirSign = caster.i ? -1f : 1f;
                float ratio = bodyScaleRatio(caster);
                if (target != null && target.f()) {
                    if (target instanceof abh) getBodyCenterWorld((abh) target, tmpTarget);
                    else tmpTarget.set(target.e().x, target.e().y + 0.08f);
                } else {
                    tmpTarget.set(tmpCenter.x + dirSign * 0.88f * ratio, tmpCenter.y);
                }
                float impScale = (0.40f + (lhLv - 1) * 0.025f) * ratio;
                screen.a((xv) new V2LienHoanImpactEffect(screen, tmpTarget.x, tmpTarget.y, impScale));
                aem.a().a(xm.y);
            }
        }

        void interruptAndFlush() {
            if (finished) return;
            triggerImpactNow();
            finishNow();
        }

        private void finishNow() {
            if (finished) return;
            finished = true;
            restoreBaseModel();
            if (behindAura != null) behindAura.finishNow();
            this.aa();
        }

        @Override
        protected void b(float dt) {
            super.b(dt);
            if (finished) return;
            if (caster == null || caster.q()) {
                triggerImpactNow();
                finishNow();
                return;
            }
            if (target != null && !impacted) caster.a(target);

            elapsedSec += Math.min(dt, 0.05f);
            int totalSteps = 10;
            int step = Math.min(totalSteps - 1, (int) ((elapsedSec / totalSec) * totalSteps));
            if (step != curStep) {
                curStep = step;
                applyStepPose(step);
            }
            if (!impacted && step >= 6) {
                triggerImpactNow();
            }
            if (elapsedSec >= totalSec) {
                triggerImpactNow();
                restoreBaseModel();
                if (!caster.q()) {
                    caster.a(caster.x ? xp.de : xp.db);
                }
                finishNow();
            }
        }

        @Override
        protected void c(acw g) {
            if (finished || caster == null || caster.s) return;
            Vector2 pos = caster.e();
            Rectangle bounds = caster.g();
            float halfH = (bounds != null && bounds.height > 0f) ? (bounds.height * 0.5f) : 0.45f;
            abm model = caster.ac();
            float modelScale = liveModelScale(caster);
            boolean giant = caster.aa || caster.z;
            boolean chibi = caster.ai();
            float dxOff = (model != null) ? (model.d.x + model.r.x) : 0f;
            float dyOff = (model != null) ? (model.d.y + model.r.y) : (giant ? (chibi ? -0.675f : -0.755f) : (chibi ? -0.45f : -0.525f));
            boolean flip = caster.i;
            float dirSign = flip ? -1f : 1f;
            float ratio = modelScale / 0.7f;

            int step = Math.max(0, curStep);
            int poseIcon = customPoseForStep(step);
            float cx = pos.x + dxOff * dirSign;
            float footBaseY = pos.y - halfH;
            float torsoY = footBaseY + 0.62f * ratio;

            if (lhLv >= 4 && step <= 2) {
                drawIconScaled(g, LH_SPHERE_EMERALD, cx, torsoY, 0.44f * ratio, step * 35f, flip, acv.e);
            }
            if (poseIcon != 0) {
                float lunge = (poseIcon == LH_POSE_DASH) ? (0.18f * ratio) : 0.04f * ratio;
                drawIconScaled(g, poseIcon, cx + dirSign * lunge, footBaseY + dyOff, modelScale, 0f, flip, acv.h);
            }

            float vfxScale = (0.45f + (lhLv - 1) * 0.02f) * ratio;
            if (step == 2 || step == 3) {
                drawIconScaled(g, LH_WAVE_HORIZ, cx + dirSign * 0.52f * ratio, torsoY + 0.05f * ratio, vfxScale, 0f, flip, acv.e);
            } else if (step == 4 || step == 5) {
                drawIconScaled(g, LH_WAVE_UP, cx + dirSign * 0.40f * ratio, torsoY + 0.14f * ratio, vfxScale, 0f, flip, acv.e);
                if (lhLv >= 3) {
                    drawIconScaled(g, LH_WAVE_CRESCENT, cx + dirSign * 0.48f * ratio, torsoY - 0.12f * ratio, vfxScale * 0.95f, 0f, flip, acv.e);
                }
            } else if (step == 6 || step == 7) {
                drawIconScaled(g, LH_COMET_UP_R, cx + dirSign * 0.62f * ratio, torsoY + 0.24f * ratio, vfxScale, 0f, flip, acv.e);
                drawIconScaled(g, LH_WAVE_HORIZ, cx + dirSign * 0.68f * ratio, torsoY + 0.02f * ratio, vfxScale * 1.05f, 0f, flip, acv.e);
            } else if (step >= 8) {
                drawIconScaled(g, LH_COMET_DN_R, cx + dirSign * 0.60f * ratio, torsoY - 0.08f * ratio, vfxScale * 1.04f, 0f, flip, acv.e);
            }
        }

        @Override
        public void ab() {
            restoreBaseModel();
        }

        @Override
        public void dispose() {
            restoreBaseModel();
            super.dispose();
        }
    }

    public static final class V2LienHoanImpactEffect extends zy {
        private static final float[] SCALE_CURVE = {0.68f, 0.98f, 1.06f, 0.82f};
        private final float wx;
        private final float wy;
        private final float baseScale;
        private long lastFrameMs;
        private int frameIdx = 0;
        private boolean done = false;

        public V2LienHoanImpactEffect(ajx screen, float wx, float wy, float baseScale) {
            super(screen);
            this.wx = wx;
            this.wy = wy;
            this.baseScale = baseScale;
            this.lastFrameMs = System.currentTimeMillis();
            this.c(false);
            this.a(true);
            this.a(wx, wy, 0f);
        }

        @Override
        protected void b(float dt) {
            if (done) return;
            if (avc.b(lastFrameMs, 34)) {
                lastFrameMs = System.currentTimeMillis();
                frameIdx++;
                if (frameIdx >= SCALE_CURVE.length) {
                    done = true;
                    this.aa();
                }
            }
        }

        @Override
        protected void c(acw g) {
            if (done || frameIdx >= SCALE_CURVE.length) return;
            float s = baseScale * SCALE_CURVE[frameIdx];
            drawIconScaled(g, LH_SPHERE_EMERALD, wx, wy, s, frameIdx * 32f, false, acv.e);
        }
    }

    // =========================================================================
    // #43 ĐẺ TRỨNG & MOBME 7 CẤP CHUẨN NRO:
    //   - Trứng 35347..35351 -> Nở 35352..35354 -> Khôi phục ngay pose đứng/bay của chủ nhân (không bị kẹt bất động ở xp.cv/cw!)
    //   - Trọn bộ 9 Pose thật/cấp (35400..35462: 4 nhịp đập cánh {0,1,2,1} + lao vồ cận chiến {3,4,5} + gồng khạc chưởng {6,7,8})
    //   - Đúng hướng nhìn NRO (ảnh gốc quay PHẢI -> flipX = facingLeft) & đúng kích thước lớn ~1.0f
    //   - 7 Đạn chưởng MonsterDart riêng biệt cho từng cấp (35463..35483: dartType 12, 28, 15, 34, 43, 46, 48)!
    // =========================================================================
    public static final class V2MobMeComponent extends xv<abh> {
        private static final int[] FLY_SEQUENCE   = {0, 1, 2, 1};
        private static final int[] MELEE_SEQUENCE = {3, 4, 5, 5};
        private static final int[] BLAST_SEQUENCE = {6, 7, 8, 7};

        private final int eggLv;
        private final long expireAtMs;
        private final long bornStartMs;
        private final boolean hasBirthPhase;
        private boolean releasedOwnerPose = false;
        private float curX;
        private float curY;
        private float eggStartX;
        private float eggStartY;
        private float eggGroundY;
        private boolean posInitialized = false;
        private boolean facingLeft = false;
        private long animTickMs = System.currentTimeMillis();
        private int flyStep = 0;

        // Active attack state (1 = melee swoop claw, 2 = ranged level-specific blast)
        private int attackMode = 0;
        private long attackStartMs = 0L;
        private boolean dartLaunched = false;
        private ajx pendingScreen = null;
        private xy attackTarget = null;
        private final Vector2 tmpTargetPos = new Vector2();
        private final Vector2 rayTop = new Vector2();
        private final Vector2 rayBot = new Vector2();

        public V2MobMeComponent(abh owner, int eggLv, int durMs, boolean playEggBirth) {
            super(owner);
            this.eggLv = Math.max(1, Math.min(7, eggLv));
            long now = System.currentTimeMillis();
            this.bornStartMs = now;
            this.expireAtMs = now + Math.max(1000, durMs);
            this.hasBirthPhase = playEggBirth;
            this.releasedOwnerPose = !playEggBirth;
            if (owner != null) {
                this.facingLeft = owner.i;
            }
        }

        private float resolveGroundBelow(abh owner, float worldX, float fallbackFootY) {
            try {
                if (owner != null && owner.l() != null && owner.l().f() != null) {
                    final float[] bestY = new float[]{-9999.0f};
                    final float maxStartY = owner.e().y + 0.35f;
                    rayTop.set(worldX, maxStartY);
                    rayBot.set(worldX, -2.0f);
                    owner.l().f().rayCast(new com.badlogic.gdx.physics.box2d.RayCastCallback() {
                        @Override
                        public float reportRayFixture(com.badlogic.gdx.physics.box2d.Fixture fixture, Vector2 point, Vector2 normal, float fraction) {
                            if (fixture.getUserData() != null && fixture.getUserData() instanceof xr && (normal == null || normal.y > 0.5f)) {
                                if (point.y <= maxStartY && point.y > bestY[0]) {
                                    bestY[0] = point.y;
                                }
                            }
                            return 1.0f;
                        }
                    }, rayTop, rayBot);
                    if (bestY[0] > -9000.0f) {
                        return bestY[0];
                    }
                }
            } catch (Throwable ignored) {
            }
            return fallbackFootY;
        }

        private void releaseOwnerBirthPoseIfNeeded(abh owner) {
            if (releasedOwnerPose) return;
            releasedOwnerPose = true;
            if (owner != null && !owner.q()) {
                xp cur = owner.h();
                if (cur == xp.cv || cur == xp.cw) {
                    owner.a(owner.x ? xp.de : xp.db);
                }
            }
        }

        public void dismiss() {
            abh owner = (abh) this.b;
            releaseOwnerBirthPoseIfNeeded(owner);
            this.a(false);
            if (owner != null) {
                owner.b(new xv[]{this});
            }
        }

        public void fireBoltAt(ajx screen, xy target) {
            if (screen == null || target == null || !posInitialized) return;
            long now = System.currentTimeMillis();
            if (hasBirthPhase && (now - bornStartMs) < 620L) {
                releaseOwnerBirthPoseIfNeeded((abh) this.b);
            }
            this.pendingScreen = screen;
            this.attackTarget = target;
            if (target instanceof abh) getBodyCenterWorld((abh) target, tmpTargetPos);
            else tmpTargetPos.set(target.e().x, target.e().y + 0.08f);

            this.facingLeft = (tmpTargetPos.x < curX);
            float dist = (float) Math.hypot(tmpTargetPos.x - curX, tmpTargetPos.y - curY);
            // Exactly like NRO Mob.cs attackOtherMob: close range (< 1.55m) -> swoop melee claw (attack1); medium/far -> mouth/hand blast + unique level dart (attack2)!
            this.attackMode = (dist <= 1.55f) ? 1 : 2;
            this.attackStartMs = now;
            this.dartLaunched = false;
        }

        @Override
        protected void b(float dt) {
            abh owner = (abh) this.b;
            long now = System.currentTimeMillis();
            if (owner == null || owner.q() || now >= expireAtMs) {
                dismiss();
                return;
            }

            // Release owner back to idle/fly pose at 300ms right after slamming the egg down so Namek never locks up!
            if (!releasedOwnerPose && (now - bornStartMs) >= 300L) {
                releaseOwnerBirthPoseIfNeeded(owner);
            }

            if (avc.b(animTickMs, 95)) {
                animTickMs = now;
                flyStep = (flyStep + 1) % FLY_SEQUENCE.length;
            }

            Vector2 p = owner.e();
            // Hover cleanly HIGH above owner's head & hair so MobMe never overlaps the character!
            float side = owner.i ? 0.54f : -0.54f;
            float bob = MathUtils.sinDeg((now % 1300L) * 0.277f) * 0.09f;
            float hoverLift = (owner.aa || owner.z) ? 1.64f : 1.32f;
            float goalX = p.x + side;
            float goalY = p.y + hoverLift + bob;

            if (!posInitialized) {
                Rectangle b = owner.g();
                float hh = (b != null && b.height > 0f) ? (b.height * 0.5f) : 0.45f;
                eggStartX = p.x + (owner.i ? -0.44f : 0.44f);
                eggStartY = p.y + 0.10f;
                eggGroundY = resolveGroundBelow(owner, eggStartX, p.y - hh);
                if (hasBirthPhase) {
                    curX = eggStartX;
                    curY = eggStartY;
                } else {
                    curX = goalX;
                    curY = goalY;
                }
                facingLeft = owner.i;
                posInitialized = true;
                return;
            }

            long birthElapsed = now - bornStartMs;
            if (hasBirthPhase && birthElapsed < 960L) {
                if (birthElapsed < 220L) {
                    // Slam egg straight down onto the ground!
                    float t = birthElapsed / 220.0f;
                    curX = eggStartX;
                    curY = MathUtils.lerp(eggStartY, eggGroundY, t * t);
                } else if (birthElapsed < 350L) {
                    // Crisp impact bounce on the ground!
                    float bt = (birthElapsed - 220L) / 130.0f;
                    curX = eggStartX;
                    curY = eggGroundY + MathUtils.sinDeg(bt * 180.0f) * 0.16f;
                } else if (birthElapsed < 660L) {
                    curX = eggStartX;
                    curY = eggGroundY;
                } else {
                    // Hatch from smoke on the ground & fly smoothly up above owner's head!
                    float ht = (birthElapsed - 660L) / 300.0f;
                    curX = MathUtils.lerp(eggStartX, goalX, ht);
                    curY = MathUtils.lerp(eggGroundY + 0.28f, goalY, ht);
                }
                return;
            }

            if (attackMode != 0) {
                long atkElapsed = now - attackStartMs;
                if (attackTarget != null && attackTarget.f() && !attackTarget.q()) {
                    if (attackTarget instanceof abh) getBodyCenterWorld((abh) attackTarget, tmpTargetPos);
                    else tmpTargetPos.set(attackTarget.e().x, attackTarget.e().y + 0.08f);
                    facingLeft = (tmpTargetPos.x < curX);
                }
                if (attackMode == 1) {
                    // Melee swoop in -> slash -> glide back
                    if (atkElapsed < 210L && attackTarget != null && attackTarget.f()) {
                        float stopX = tmpTargetPos.x + (facingLeft ? 0.42f : -0.42f);
                        float stopY = tmpTargetPos.y + 0.08f;
                        curX = MathUtils.lerp(curX, stopX, Math.min(1f, dt * 15f));
                        curY = MathUtils.lerp(curY, stopY, Math.min(1f, dt * 15f));
                    } else if (!dartLaunched) {
                        dartLaunched = true;
                        if (attackTarget != null && attackTarget.f()) {
                            zr spark = zr.t.obtain();
                            spark.a(zr.r, 0.25f, 0.18f);
                            spark.b(attackTarget);
                            spark.c(facingLeft);
                            attackTarget.a(new xv[]{spark});
                        }
                    }
                    if (atkElapsed >= 360L) {
                        attackMode = 0;
                    }
                } else {
                    // Ranged mouth/hand blast (poses 6 -> 7 -> 8) -> launch level-specific MonsterDart at 140ms!
                    if (!dartLaunched && atkElapsed >= 135L) {
                        dartLaunched = true;
                        if (pendingScreen != null && attackTarget != null && attackTarget.f()) {
                            float muzzleX = curX + (facingLeft ? -0.34f : 0.34f);
                            float muzzleY = curY - 0.04f;
                            V2MobMeBoltEffect bolt = new V2MobMeBoltEffect(pendingScreen, eggLv, muzzleX, muzzleY, attackTarget);
                            pendingScreen.a((xv) bolt);
                        }
                    }
                    float alpha = Math.min(1.0f, dt * 7.0f);
                    curX = MathUtils.lerp(curX, goalX, alpha);
                    curY = MathUtils.lerp(curY, goalY, alpha);
                    if (atkElapsed >= 380L) {
                        attackMode = 0;
                    }
                }
                return;
            }

            facingLeft = owner.i;
            float alpha = Math.min(1.0f, dt * 8.5f);
            curX = MathUtils.lerp(curX, goalX, alpha);
            curY = MathUtils.lerp(curY, goalY, alpha);
        }

        @Override
        protected void c(acw g) {
            abh owner = (abh) this.b;
            if (owner == null || owner.s || !posInitialized) return;
            long now = System.currentTimeMillis();
            long elapsed = now - bornStartMs;
            if (hasBirthPhase && elapsed < 960L) {
                if (elapsed < 660L) {
                    int eIdx = (elapsed < 220L)
                        ? 0
                        : Math.min(EGG_LAY_ICONS.length - 1, (int) (((elapsed - 220L) * EGG_LAY_ICONS.length) / 440L));
                    float shakeDeg = (elapsed >= 350L) ? (MathUtils.sinDeg(elapsed * 2.4f) * 8.0f) : 0.0f;
                    drawIconScaled(g, EGG_LAY_ICONS[eIdx], curX, curY, 0.86f, shakeDeg, false, acv.h);
                    return;
                }
                // Smoke burst stays anchored on eggGroundY while hatched MobMe rises out of the smoke!
                int hIdx = Math.min(EGG_HATCH_ICONS.length - 1, (int) (((elapsed - 660L) * EGG_HATCH_ICONS.length) / 300L));
                drawIconScaled(g, EGG_HATCH_ICONS[hIdx], eggStartX, eggGroundY, 0.92f, 0f, false, acv.h);
            }

            int poseOffset;
            if (attackMode == 1) {
                int step = Math.min(MELEE_SEQUENCE.length - 1, (int) (((now - attackStartMs) * MELEE_SEQUENCE.length) / 360L));
                poseOffset = MELEE_SEQUENCE[Math.max(0, step)];
            } else if (attackMode == 2) {
                int step = Math.min(BLAST_SEQUENCE.length - 1, (int) (((now - attackStartMs) * BLAST_SEQUENCE.length) / 380L));
                poseOffset = BLAST_SEQUENCE[Math.max(0, step)];
            } else {
                poseOffset = FLY_SEQUENCE[flyStep % FLY_SEQUENCE.length];
            }

            int mobIcon = MOBME_FULL_POSE_BASE + (eggLv - 1) * 9 + poseOffset;
            // NRO assembled monster sprites face RIGHT (+X) natively -> flip ONLY when facing LEFT (facingLeft == true)!
            drawIconScaled(g, mobIcon, curX, curY, 1.0f, 0f, facingLeft, acv.e);
        }
    }

    public static final class V2MobMeBoltEffect extends zy {
        private final int eggLv;
        private final xy target;
        private float curX;
        private float curY;
        private float angleDeg = 0f;
        private float elapsed = 0f;
        private boolean done = false;
        private final float[] trailX = new float[4];
        private final float[] trailY = new float[4];
        private int trailCount = 0;
        private final Vector2 tmpT = new Vector2();

        public V2MobMeBoltEffect(ajx screen, int eggLv, float startX, float startY, xy target) {
            super(screen);
            this.eggLv = Math.max(1, Math.min(7, eggLv));
            this.curX = startX;
            this.curY = startY;
            this.target = target;
            this.c(false);
            this.a(true);
            this.a(startX, startY, 0f);
        }

        @Override
        protected void b(float dt) {
            if (done) return;
            elapsed += dt;
            if (target == null || !target.f() || elapsed > 0.75f) {
                done = true;
                this.aa();
                return;
            }
            if (target instanceof abh) getBodyCenterWorld((abh) target, tmpT);
            else tmpT.set(target.e().x, target.e().y + 0.08f);

            // Shift trail history
            int nextCount = Math.min(trailX.length, trailCount + 1);
            for (int i = nextCount - 1; i > 0; i--) {
                trailX[i] = trailX[i - 1];
                trailY[i] = trailY[i - 1];
            }
            trailX[0] = curX;
            trailY[0] = curY;
            trailCount = nextCount;

            float dx = tmpT.x - curX;
            float dy = tmpT.y - curY;
            float dist = (float) Math.hypot(dx, dy);
            angleDeg = MathUtils.atan2(dy, dx) * MathUtils.radiansToDegrees;
            float step = 16.5f * dt;
            if (dist <= step + 0.20f) {
                done = true;
                if (this.b instanceof ajx) {
                    ((ajx) this.b).a((xv) new V2ExplosionEffect((ajx) this.b, tmpT.x, tmpT.y, 0.42f + eggLv * 0.035f));
                }
                zr spark = zr.t.obtain();
                spark.a(zr.r, 0.24f, 0.18f);
                spark.b(target);
                target.a(new xv[]{spark});
                aem.a().a(xm.y);
                this.aa();
                return;
            }
            curX += (dx / dist) * step;
            curY += (dy / dist) * step;
            this.a(curX, curY, 0f);
        }

        @Override
        protected void c(acw g) {
            if (done) return;
            int baseDart = MOBME_DART_BASE + (eggLv - 1) * 3;
            int fIdx = ((int) (elapsed * 26f)) % 3;
            int dartIcon = baseDart + fIdx;
            // Draw NRO SmallDart afterglow trail
            for (int i = trailCount - 1; i >= 1; i--) {
                float tScale = 0.72f * (1.0f - i * 0.20f);
                drawIconScaled(g, baseDart + ((fIdx + i) % 3), trailX[i], trailY[i], tScale, angleDeg, false, acv.e);
            }
            // Draw main level-specific NRO MonsterDart head oriented straight toward target!
            drawIconScaled(g, dartIcon, curX, curY, 0.92f, angleDeg, false, acv.e);
        }
    }

    // =========================================================================
    // #45 BIẾN SÔCÔLA RAY, #42 THÔI MIÊN SPIRAL, #47 TRÓI WEB, #46 HUÝT SÁO NOTES
    // =========================================================================
    public static final class V2SocolaRayEffect extends zy {
        private final abh caster;
        private final xy target;
        private final int socolaMs;
        private float curX;
        private float curY;
        private float elapsed = 0f;
        private boolean done = false;
        private final Vector2 tmpT = new Vector2();

        public V2SocolaRayEffect(ajx screen, abh caster, float sx, float sy, xy target, int socolaMs) {
            super(screen);
            this.caster = caster;
            this.curX = sx;
            this.curY = sy;
            this.target = target;
            this.socolaMs = socolaMs;
            this.c(false);
            this.a(true);
            this.a(sx, sy, 0f);
        }

        @Override
        protected void b(float dt) {
            if (done) return;
            elapsed += dt;
            if (target == null || !target.f() || elapsed > 0.75f) {
                done = true;
                if (caster != null && !caster.q()) caster.a(caster.x ? xp.de : xp.db);
                this.aa();
                return;
            }
            if (target instanceof abh) getBodyCenterWorld((abh) target, tmpT);
            else tmpT.set(target.e().x, target.e().y + 0.05f);

            float dx = tmpT.x - curX;
            float dy = tmpT.y - curY;
            float dist = (float) Math.hypot(dx, dy);
            float step = 14.0f * dt;
            if (dist <= step + 0.20f) {
                done = true;
                boolean bossNonPk = (target instanceof abh)
                    && ((abh) target).a >= 100_000
                    && ((abh) target).t != null && ((abh) target).t.d != null
                    && ((abh) target).t.d.f == 0;
                if (!bossNonPk) {
                    attachStatusOverlay(target, STATUS_SOCOLA, socolaMs);
                }
                if (this.b instanceof ajx) {
                    ((ajx) this.b).a((xv) new V2ExplosionEffect((ajx) this.b, tmpT.x, tmpT.y, 0.55f));
                }
                if (caster != null && !caster.q()) caster.a(caster.x ? xp.de : xp.db);
                aem.a().a(xm.y);
                this.aa();
                return;
            }
            curX += (dx / dist) * step;
            curY += (dy / dist) * step;
            this.a(curX, curY, 0f);
        }

        @Override
        protected void c(acw g) {
            if (done) return;
            int orb = PURPLE_CHARGE_BALL[((int) (elapsed * 25f)) % PURPLE_CHARGE_BALL.length];
            drawIconScaled(g, orb, curX, curY, 0.52f, elapsed * 420f, false, acv.e);
        }
    }

    public static final class V2HypnoWaveProjectile extends zy {
        private final abh caster;
        private final xy target;
        private final int sleepMs;
        private float curX;
        private float curY;
        private float elapsed = 0f;
        private boolean done = false;
        private final Vector2 tmpT = new Vector2();

        public V2HypnoWaveProjectile(ajx screen, abh caster, float sx, float sy, xy target, int sleepMs) {
            super(screen);
            this.caster = caster;
            this.curX = sx;
            this.curY = sy;
            this.target = target;
            this.sleepMs = sleepMs;
            this.c(false);
            this.a(true);
            this.a(sx, sy, 0f);
        }

        @Override
        protected void b(float dt) {
            if (done) return;
            elapsed += dt;
            if (target == null || !target.f() || elapsed > 0.75f) {
                done = true;
                if (caster != null && !caster.q()) caster.a(caster.x ? xp.de : xp.db);
                this.aa();
                return;
            }
            if (target instanceof abh) getBodyCenterWorld((abh) target, tmpT);
            else tmpT.set(target.e().x, target.e().y + 0.08f);

            float dx = tmpT.x - curX;
            float dy = tmpT.y - curY;
            float dist = (float) Math.hypot(dx, dy);
            float step = 12.5f * dt;
            if (dist <= step + 0.22f) {
                done = true;
                boolean bossNonPk = (target instanceof abh)
                    && ((abh) target).a >= 100_000
                    && ((abh) target).t != null && ((abh) target).t.d != null
                    && ((abh) target).t.d.f == 0;
                boolean stillSleeping = !target.q() && (!(target instanceof abh)
                    || (((abh) target).v != null && ((abh) target).v.e && !avc.b(((abh) target).v.f, ((abh) target).v.g)));
                if (!bossNonPk && stillSleeping) {
                    attachStatusOverlay(target, STATUS_SLEEP, sleepMs);
                }
                if (caster != null && !caster.q()) caster.a(caster.x ? xp.de : xp.db);
                this.aa();
                return;
            }
            curX += (dx / dist) * step;
            curY += (dy / dist) * step;
            this.a(curX, curY, 0f);
        }

        @Override
        protected void c(acw g) {
            if (done) return;
            drawIconScaled(g, HYPNO_SPIRAL_ICON, curX, curY, 0.62f, elapsed * 540f, false, acv.e);
        }
    }

    /**
     * Authentic NRO #47 Trói Hold Rope Component (Char.cs holder + rHold + eff_32):
     *  - Phase 1 (0..0.13s): Rapidly shoots the energy rope out from caster's outstretched hand to target!
     *  - Phase 2 (0.13s..bindMs): Keeps caster in god_bind_2 outstretched-arm stance facing target and draws
     *    the taut, glowing NRO energy rope connecting caster's hand directly to the bound target (wrapped in eff_32 web)!
     *  - Instantly breaks & removes both rope and target web if caster moves, uses another skill, gets CC'd, or target dies!
     */
    public static final class V2TroiHoldComponent extends xv<abh> {
        private static final Color ROPE_OUTER_GLOW = new Color(1.0f, 0.25f, 0.68f, 0.52f);
        private static final Color ROPE_MID_STRAND = new Color(1.0f, 0.72f, 0.88f, 0.90f);
        private static final Color ROPE_NRO_CORE   = new Color(0.97f, 0.98f, 0.76f, 1.0f); // NRO 0xF6F9C0!

        private final xy target;
        private final int bindMs;
        private final float totalSec;
        private float anchorStartX;
        private float anchorStartY;
        private float elapsed = 0f;
        private boolean webAttached = false;
        private boolean dismissed = false;
        private final Vector2 handWorld = new Vector2();
        private final Vector2 targetWorld = new Vector2();
        private final Vector3 scrStart = new Vector3();
        private final Vector3 scrEnd = new Vector3();

        private static xp holdPoseFor(abh owner) {
            // Uses xp.ah / xp.aj (static hold state with ZERO abt Self-Destruct whirlwind or melee swoosh),
            // while abm.c(acw) renders the exact uploaded melee_2 / melee_2_air final frame (1291 / 1292 on Goku, 8666 / 8667 on Monkey)!
            return owner.x ? xp.aj : xp.ah;
        }

        public V2TroiHoldComponent(abh caster, xy target, int bindMs) {
            super(caster);
            this.target = target;
            this.bindMs = bindMs;
            this.totalSec = Math.max(0.5f, bindMs / 1000.0f);
            if (caster.k() != null) {
                caster.k().setLinearVelocity(0.0f, 0.0f);
                caster.k().setGravityScale(0.0f);
            }
            if (caster.equals(abh.aa()) && caster.ad() != null) {
                caster.ad().a(-1.0f, -1.0f, false);
            }
            Vector2 p = caster.e();
            this.anchorStartX = p.x;
            this.anchorStartY = p.y;
            caster.a(holdPoseFor(caster));
        }

        public void dismiss() {
            if (dismissed) return;
            dismissed = true;
            if (target != null) {
                clearStatusOverlay(target, STATUS_TROI);
            }
            abh owner = (abh) this.b;
            this.a(false);
            if (owner != null) {
                if (owner.k() != null && !owner.x) {
                    owner.k().setGravityScale(1.0f);
                }
                if (!owner.q()) {
                    xp cur = owner.h();
                    if (cur == xp.ah || cur == xp.ai || cur == xp.aj || cur == xp.ak
                        || cur == xp.aw || cur == xp.ax || cur == xp.be || cur == xp.bf) {
                        owner.a(owner.x ? xp.de : xp.db);
                    }
                }
                owner.b(new xv[]{this});
            }
        }

        @Override
        protected void b(float dt) {
            if (dismissed) return;
            abh owner = (abh) this.b;
            if (owner == null || owner.q() || isPlayerStunned(owner) || target == null || !target.f() || target.q()) {
                dismiss();
                return;
            }
            elapsed += dt;
            if (elapsed >= totalSec) {
                dismiss();
                return;
            }
            Vector2 curP = owner.e();
            boolean localMovingInput = owner.equals(abh.aa()) && (
                Math.abs(aeq.a().a("Horizontal")) > 0.05f
                || Math.abs(aeq.a().a("Vertical")) > 0.05f
                || !aeq.a().b.epsilonEquals(Vector2.Zero)
            );
            // Allow 0.35s mid-air physics settle when caster is NOT pressing movement keys so flying Trói NEVER self-cancels!
            if (elapsed < 0.35f && !localMovingInput) {
                this.anchorStartX = curP.x;
                this.anchorStartY = curP.y;
            } else if (Math.hypot(curP.x - anchorStartX, curP.y - anchorStartY) > 0.18f) {
                dismiss();
                return;
            }
            xp pose = owner.h();
            if (elapsed >= 0.12f && (pose == xp.dc || pose == xp.dd || pose == xp.cl || pose == xp.cm || (pose == xp.q && localMovingInput))) {
                dismiss();
                return;
            }

            // Face target & maintain 2-hand crossed Trói stance until broken by movement, any skill cast, CC, or timeout.
            owner.i = target.e().x < curP.x;
            xp wantPose = holdPoseFor(owner);
            if (pose != wantPose) {
                owner.a(wantPose);
            }

            if (!webAttached && elapsed >= 0.10f) {
                webAttached = true;
                int remMs = Math.max(200, bindMs - (int) (elapsed * 1000f));
                attachStatusOverlay(target, STATUS_TROI, remMs);
            }
        }

        @Override
        protected void c(acw g) {
            if (dismissed) return;
            abh owner = (abh) this.b;
            if (owner == null || owner.s || target == null || !target.f()) return;

            // Anchor dead-center between the two hands on 1291/1292/15246 (dx=-31px, dy=163px) & Monkey 8666/8667 (dx=-31px, dy=177px)!
            boolean isMonkeyForm = owner.aa || owner.w == 1;
            float spriteRatio = (!isMonkeyForm && owner.w == 237) ? (1500.0f / 365.0f) : 1.0f;
            float fistDxPx = -31.0f * spriteRatio;
            float fistDyPx = (isMonkeyForm ? 177.0f : 163.0f) * spriteRatio;
            Rectangle ob = owner.g();
            float oHalfH = (ob != null && ob.height > 0f) ? (ob.height * 0.5f) : 0.675f;
            abm mdl = owner.ac();
            float mScale = (mdl != null) ? mdl.p : liveModelScale(owner);
            float mDx = (mdl != null) ? (mdl.d.x + mdl.r.x) : 0f;
            float mDy = (mdl != null) ? (mdl.d.y + mdl.r.y) : -0.542f;
            float dirSign = owner.i ? -1f : 1f;
            handWorld.set(
                owner.e().x + dirSign * (mDx + fistDxPx * mScale / 100.0f),
                owner.e().y - oHalfH + mDy + (fistDyPx * mScale / 100.0f)
            );
            if (target instanceof abh) {
                getBodyCenterWorld((abh) target, targetWorld);
            } else {
                Rectangle b = target.g();
                float hh = (b != null && b.height > 0f) ? b.height * 0.5f : 0.40f;
                targetWorld.set(target.e().x, target.e().y - hh + hh * 0.95f);
            }

            float shootProgress = Math.min(1.0f, elapsed / 0.10f);
            float endX = MathUtils.lerp(handWorld.x, targetWorld.x, shootProgress);
            float endY = MathUtils.lerp(handWorld.y, targetWorld.y, shootProgress);

            // Convert hand -> target endpoints to screen space & draw ONLY the clean taut NRO energy thread!
            scrStart.set(handWorld.x, handWorld.y, 0f);
            scrEnd.set(endX, endY, 0f);
            g.b(scrStart);
            g.b(scrEnd);
            g.b();
            ShapeDrawer sd = g.q();
            if (sd != null) {
                float pulse = 1.0f + 0.16f * MathUtils.sinDeg(elapsed * 1080f);
                sd.line(scrStart.x, scrStart.y, scrEnd.x, scrEnd.y, ROPE_OUTER_GLOW, 6.2f * pulse);
                sd.line(scrStart.x, scrStart.y, scrEnd.x, scrEnd.y, ROPE_MID_STRAND, 3.4f);
                // Authentic NRO 30Hz high-voltage core shimmer (Char.cs: GameCanvas.gameTick % 2 == 0 -> #F6F9C0)
                if (((int) (elapsed * 36f) & 1) == 0) {
                    sd.line(scrStart.x, scrStart.y, scrEnd.x, scrEnd.y, ROPE_NRO_CORE, 1.8f);
                }
            }
            g.d();
            g.a();
        }
    }

    public static final class V2WhistleNotesEffect extends yn {
        private final abh target;
        private final float totalSec;
        private float elapsed = 0f;
        private boolean restoredPose = false;
        private boolean finished = false;
        private final Vector2 tmpHead = new Vector2();

        public V2WhistleNotesEffect(abh target, int vfxMs) {
            super();
            this.target = target;
            this.totalSec = Math.max(1.5f, vfxMs / 1000.0f);
            this.b(target);
            this.a(true);
        }

        void finishNow() {
            if (finished) return;
            finished = true;
            this.aa();
        }

        @Override
        protected void b(float dt) {
            super.b(dt);
            if (finished) return;
            if (target == null || target.q()) {
                finishNow();
                return;
            }
            elapsed += dt;
            if (!restoredPose && elapsed >= 0.50f) {
                restoredPose = true;
                if (target.h() == xp.ad || target.h() == xp.ae) {
                    target.a(target.x ? xp.de : xp.db);
                }
            }
            if (elapsed >= totalSec) {
                finishNow();
            }
        }

        @Override
        protected void c(acw g) {
            if (finished || target == null || target.s) return;
            getHeadTopWorld(target, tmpHead);
            float ratio = bodyScaleRatio(target);
            // 3 NRO musical notes (eff_39: 35340..35342) floating & swaying gracefully ABOVE the character's head!
            for (int i = 0; i < 3; i++) {
                float cycle = (elapsed * 0.95f + i * 0.333f) % 1.0f;
                float swayX = MathUtils.sinDeg(cycle * 360f + i * 120f) * (0.30f * ratio);
                float riseY = (0.08f + cycle * 0.62f) * ratio;
                float fadeScale = MathUtils.sinDeg(Math.min(180f, cycle * 180f));
                float ns = (0.36f + 0.24f * fadeScale) * ratio;
                drawIconScaled(g, HUYT_SAO_NOTES[i % HUYT_SAO_NOTES.length], tmpHead.x + swayX, tmpHead.y + riseY, ns, 0f, false, acv.e);
            }
        }

        @Override
        public void ab() {
        }
    }
}
