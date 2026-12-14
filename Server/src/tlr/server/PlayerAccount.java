package tlr.server;

import com.badlogic.gdx.Input;
import com.badlogic.gdx.utils.JsonReader;
import com.badlogic.gdx.utils.JsonValue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.atomic.AtomicInteger;

public class PlayerAccount {
    private static final AtomicInteger NEXT_ID = new AtomicInteger(1000);
    public static final Map<String, PlayerAccount> ACCOUNTS = new ConcurrentHashMap<>();
    static Path saveDir;
    static boolean hasSaveDir() { return saveDir != null; }

    public static class ItemOpt {
        public int id;
        public int param;
        public ItemOpt() {}
        public ItemOpt(int id, int param) { this.id = id; this.param = param; }
    }

    public static class ItemInst {
        public int templateId;
        public int quantity = 1;
        public long expireMs = -1L;
        public boolean locked = false;
        public final List<ItemOpt> options = new CopyOnWriteArrayList<>();
        public volatile List<ItemOpt> baseOpts = new CopyOnWriteArrayList<>();      // Chỉ số gốc hiện tại của trang bị (khi bị phạt -10%)
        public volatile List<ItemInst> socketStones = new CopyOnWriteArrayList<>(); // agd.i: 5-color stones
        public volatile List<ItemInst> socketSouls = new CopyOnWriteArrayList<>();  // agd.k: 7 Dragon Souls
        public boolean activeTrainingArmor = false;             // Đánh dấu chiếc Giáp LT cuối cùng được cởi ra

        public ItemInst() {}
        public ItemInst(int templateId, int quantity) {
            this.templateId = templateId;
            this.quantity = quantity;
        }
    }

    public static class PetData {
        public boolean exists = false;
        public boolean isElite = false; // false = Đệ tử thường (100% fusion), true = Đệ tử Ưu Tú (120% fusion)
        public String name = "Đệ tử";
        public byte classId = 1;        // 1=Xayda, 3=Namek, 4=Trái Đất
        public int level = 1;
        public long exp = 0L;
        public long tiemNang = 0L;
        public int allocHpPts = 0;
        public int allocKiPts = 0;
        public int allocSdPts = 0;
        public int allocDefPts = 0;
        public int allocCritPts = 0;
        public boolean statSystemV80 = true;
        public long nroHpg = 400L;
        public long nroMpg = 400L;
        public long nroDameg = 20L;
        public int nroDefg = 2;
        public int nroCritg = 1;

        public long hp = 400L;
        public long maxHp = 400L;
        public long mp = 400L;
        public long maxMp = 400L;
        public long attack = 20L;
        public long defense = 0L;
        public long crit = 1L;          // stored in 0.1% tenths (e.g. 15 = 1.5%, 80 = 8.0%)
        public long critDmgPct = 1000L; // stored in 0.1% tenths (e.g. 1000 = 100.0%, 1045 = 104.5%)
        public int bonusExpGoldPct, leechHpKiPct, bonusExpPct, bonusGoldPct;
        public int leechHpPct, leechKiPct, pierceMeleePct, pierceKiPct;
        public int regen30sHpPct, regen30sKiPct, dodgePct, reflectPct;
        public int stamina = 1000;
        public int maxStamina = 1000;

        public byte status = 0;         // 0=Đi theo, 1=Tấn công, 2=Bảo vệ, 3=Về nhà, 4=Hợp thể
        public byte fusionType = 0;     // 0=None, 1=Lưỡng Long (10m), 2=Porata C1, 3=Porata C2
        public long fusionUntilMs = 0L;
        public long savedFusionRemMs = 0L;      // Frozen remaining ms of Lưỡng Long Nhất Thể across logout/login!
        public long luongLongCdUntilMs = 0L;    // 10m cooldown after unfusing Hợp thể thường
        public long savedLuongLongCdRemMs = 0L; // Frozen remaining ms of 10m Hợp thể thường cooldown across logout/login!

        public final ItemInst[] bodyItems = new ItemInst[14];
        public final int[][] skillSlots = new int[][]{{1, 1}, {-1, 0}, {-1, 0}, {-1, 0}}; // Lv1, Lv10, Lv25, Lv40

        public transient float x = 0f;
        public transient float y = 0f;
        public transient boolean isFlying = false;
        public transient boolean isMonkey = false;
        public transient byte ssjLevel = 0;
        public transient long monkeyUntilMs = 0L;
        public transient long shieldUntilMs = 0L;
        public transient long mobMeUntilMs = 0L;
        public transient long ttnlUntilMs = 0L;
        public transient long blindUntilMs = 0L;
        public transient long huytSaoUntilMs = 0L; public transient int huytSaoHpBonusPct = 0;
        public transient boolean clientStunLocked = false;
        public transient long lastTtnlTickMs = 0L;
        public transient long reviveAtMs = 0L;
        public transient long goHomeDespawnAtMs = 0L;
        public transient long lastMoveMs = 0L;
        public transient long lastIdleMoveMs = 0L;
        public transient long lastAttackMs = 0L;
        public transient long lastCastAnimLockMs = 260L;
        public transient long lastChatMs = 0L;
        public transient long lastInfoSyncMs = 0L;
        public transient int staminaHitCounter = 0;
        public transient int meleeContactTargetKey = 0;
        public transient long lastTeleportMs = 0L;
        public transient int lastTargetMobId = 0;
        public transient int revengeTargetActorId = 0; // >0: Player (1..99999) or Boss (>=100000) who attacked Master!
        public transient long revengeUntilMs = 0L;
        public transient int lastRevengeChatTargetId = 0;
        public transient long lastRevengeChatMs = 0L;
        public transient byte nextStatTarget = -1; // 0=HP, 1=KI, 2=SD, 3=Giáp, 4=Chí mạng (NRO Pet auto-upgrade target)
        public transient boolean pendingFusion = false;
        public transient long pendingFusionSeq = 0L;
        public transient long stuckSinceMs = 0L; public transient int stuckTargetKey = 0; public transient double stuckBestDist = Double.MAX_VALUE;
        public transient final Map<Integer, Long> lastSkillUseMs = new ConcurrentHashMap<>();
    }

    public PetData pet = new PetData();

    public transient int lastPvpAttackerId = 0;
    public transient long lastPvpAttackedUntilMs = 0L;
    public transient int lastHitBossId = 0;
    public transient long lastHitBossUntilMs = 0L;
    /** Non-null when this PlayerAccount instance is a live Boss-target combatant proxy for petOwnerMaster.pet! */
    public transient PlayerAccount petOwnerMaster = null;

    public String username;
    public String password;
    public String password2 = "";
    public boolean hasCharacter = false;

    public int playerId;
    public String name = "";
    public String subtitleName = ""; public int clanId = 0;
    public byte classId = 1; // 1=Goku, 2=Vegeta, 3=Piccolo, 4=Gohan, 5=Trunks
    // Exact fresh Lv.1 values verified from live setup102 ("testgame"):
    public int level = 1, bossKills = 0;
    // Hệ thống Mở giới hạn Level tại Quốc Vương Namek (#8 Đảo Guru):
    // Từ mốc 50 mới bị giới hạn: 50 -> 60 -> 70 -> 80 MAX!
    //  - Mở thường (0 tốn phí): 5h -> 6h -> 7h online (thoát game đóng băng thời gian)
    //  - Mở nhanh (tức thì): 100 -> 150 -> 200 Ngọc xanh
    public int levelCap = 50;
    public transient long levelCapUnlockUntilMs = 0L;
    public long savedLevelCapUnlockRemMs = 0L;
    public transient long lastLevelCapToastMs = 0L;

    public int getEffectiveLevelCap() {
        if (levelCap >= 80) return 80;
        if (levelCap >= 70) return 70;
        if (levelCap >= 60) return 60;
        return 50;
    }

    public int getNextLevelCap() {
        int cur = getEffectiveLevelCap();
        if (cur == 50) return 60;
        if (cur == 60) return 70;
        if (cur == 70) return 80;
        return -1;
    }

    public int getNormalUnlockHours() {
        int cur = getEffectiveLevelCap();
        if (cur == 50) return 5;
        if (cur == 60) return 6;
        if (cur == 70) return 7;
        return 0;
    }

    public int getInstantUnlockGemCost() {
        int cur = getEffectiveLevelCap();
        if (cur == 50) return 100;
        if (cur == 60) return 150;
        if (cur == 70) return 200;
        return 0;
    }

    public long exp = 0L;
    public int skillPoints = 10;   // Free Stat Points (10 per level, Max 800 at Lv.80)
    public long tiemNang = 10L;
    public int allocHpPts = 0;
    public int allocKiPts = 0;
    public int allocSdPts = 0;
    public int allocDefPts = 0;
    public int allocCritPts = 0;
    public boolean statSystemV80 = false;
    public long nroHpg = 400L;     // Base HP (auto + allocated)
    public long nroMpg = 400L;     // Base KI (auto + allocated)
    public long nroDameg = 20L;    // Base SD (auto + allocated)
    public int nroDefg = 2;        // Base Def (auto + allocated, +2 Giáp/điểm)
    public int nroCritg = 1;       // Base Crit in tenths (auto + allocated, e.g. 15 = 1.5%)
    public boolean nroStatsInitialized = false;
    public long gold = 0L;         // 0 Vàng
    public long gem = 75L;         // 75 Ngọc
    public int stamina = 1000;
    public int maxStamina = 1000;

    // Derived Forge & Soul combat passives
    public transient int bonusExpGoldPct, leechHpKiPct, bonusExpPct, bonusGoldPct;
    public transient int leechHpPct, leechKiPct, pierceMeleePct, pierceKiPct;
    public transient int regen30sHpPct, regen30sKiPct, dodgePct, reflectPct;
    public transient long last30sRegenMs = 0L;

    public int mapId = 6;
    public int zoneId = 0;
    public float x = 1330f;
    public float y = 800.1f;

    public boolean isFlying = false;
    public boolean isHuge = false;
    public boolean isMonkey = false;
    public byte ssjLevel = 0;
    public byte pkType = 0;

    // Temporary combat buff expiries (epoch ms)
    public long kaiokenUntilMs = 0L;
    public long shieldUntilMs = 0L;
    public long monkeyUntilMs = 0L;
    public byte monkeySkillLevel = 1;
    public long hugeUntilMs = 0L;
    public long energyRecovUntilMs = 0L;
    public byte energyRecovSkillLevel = 1;
    public byte energyRecovTicks = 0;
    public float energyRecovStartX = 0f;
    public float energyRecovStartY = 0f;
    public long huytSaoUntilMs = 0L;
    public int huytSaoHpBonusPct = 0;
    public boolean dcttNextHitCrit = false;

    public boolean consumeDcttNextHitCrit() {
        if (!dcttNextHitCrit) return false;
        dcttNextHitCrit = false;
        return true;
    }
    public long skillLockUntilMs = 0L;
    public long mobMeUntilMs = 0L;
    public byte mobMeLevel = 0;

    // Consumable Item Buffs (Cuồng nộ #320, Bổ huyết #317, Bổ khí #318, Giáp Xên #308, Cuồng huyết #306, Nộ khí #307, Phô mai #222, Mật ong #223...):
    //  - Active epoch ms while online (NOT cleared on death!).
    //  - Exact remaining ms frozen into savedItemBuffRemMs on logout and resumed on next login!
    public transient final Map<Integer, Long> itemBuffUntilMs = new ConcurrentHashMap<>();
    public final Map<Integer, Long> savedItemBuffRemMs = new LinkedHashMap<>();

    public static final int[] PERSISTENT_BUFF_ITEM_ORDER = new int[]{
        320, 317, 306, 318, 307, 308, 319, 238, 254, 222, 223, 237, 273, 316, 418, 419, 420, 421, 422, 423
    };

    public boolean hasActiveItemBuff(int itemId, long now) {
        return itemBuffUntilMs.getOrDefault(itemId, 0L) > now;
    }

    public int getItemDamageReductionPct(long now) {
        int pct = 0;
        if (hasActiveItemBuff(319, now)) pct += 50; // Thần giáp Cell Max (-50%)
        if (hasActiveItemBuff(308, now)) pct += 25; // Giáp Xên Bọ Hung (-25%)
        return Math.min(65, pct);
    }

    public double getItemExpMultiplier(long now) {
        double mult = 1.0;
        if (hasActiveItemBuff(223, now)) mult += 1.00; // Mật ong (+100% EXP)
        if (hasActiveItemBuff(222, now)) mult += 0.50; // Phô mai (+50% EXP)
        if (hasActiveItemBuff(237, now)) mult += 0.50; // Siêu thánh thuỷ (+50% EXP)
        return mult;
    }

    /** Clears all temporary skill buffs & crowd controls when exiting/entering game (never touches consumable item buffs!). */
    public void clearAllSkillBuffFieldsOnly() {
        this.ssjLevel = 0;
        this.isMonkey = false;
        this.monkeyUntilMs = 0L;
        this.isHuge = false;
        this.hugeUntilMs = 0L;
        this.kaiokenUntilMs = 0L;
        this.shieldUntilMs = 0L;
        this.energyRecovUntilMs = 0L;
        this.energyRecovTicks = 0;
        this.huytSaoUntilMs = 0L;
        this.huytSaoHpBonusPct = 0;
        this.mobMeUntilMs = 0L;
        this.mobMeLevel = 0;
        this.dcttNextHitCrit = false;
        this.skillLockUntilMs = 0L;
        this.holdingTroiUntilMs = 0L;
        this.holdingTroiTargetType = -1;
        this.holdingTroiTargetId = -1;
        this.blindUntilMs = 0L;
        this.clientStunLocked = false;
        this.bindUntilMs = 0L;
        this.sleepUntilMs = 0L;
        this.socolaUntilMs = 0L;
        this.socolaBonusPct = 0;
        if (this.pet != null && this.pet.exists) {
            this.pet.isMonkey = false;
            this.pet.monkeyUntilMs = 0L;
            this.pet.shieldUntilMs = 0L;
            this.pet.mobMeUntilMs = 0L;
            this.pet.ssjLevel = 0;
            this.pet.pendingFusion = false; ++this.pet.pendingFusionSeq; this.pet.stuckSinceMs = 0L; this.pet.stuckTargetKey = 0; this.pet.stuckBestDist = Double.MAX_VALUE;
            // Both Lưỡng Long Nhất Thể (fusionType == 1, frozen/resumed via savedFusionRemMs) and
            // Bông tai Potara (fusionType >= 2) are preserved across death & logout!
        }
    }

    public synchronized void resumeItemBuffTimersOnLogin(long now) {
        this.itemBuffUntilMs.clear();
        for (Map.Entry<Integer, Long> e : this.savedItemBuffRemMs.entrySet()) {
            long rem = e.getValue() != null ? e.getValue() : 0L;
            if (rem >= 500L) {
                this.itemBuffUntilMs.put(e.getKey(), now + rem);
            }
        }
        if (this.savedLevelCapUnlockRemMs >= 500L && getEffectiveLevelCap() < 80) {
            this.levelCapUnlockUntilMs = now + this.savedLevelCapUnlockRemMs;
        } else {
            this.levelCapUnlockUntilMs = 0L;
            this.savedLevelCapUnlockRemMs = 0L;
        }
        if (this.pet != null && this.pet.exists) {
            if (this.pet.status == 4 && this.pet.fusionType == 1) {
                if (this.pet.savedFusionRemMs >= 500L) {
                    this.pet.fusionUntilMs = now + this.pet.savedFusionRemMs;
                } else {
                    this.pet.status = 0;
                    this.pet.fusionType = 0;
                    this.pet.fusionUntilMs = 0L;
                    this.pet.savedFusionRemMs = 0L;
                }
            }
            if (this.pet.savedLuongLongCdRemMs >= 500L) {
                this.pet.luongLongCdUntilMs = now + this.pet.savedLuongLongCdRemMs;
            } else {
                this.pet.luongLongCdUntilMs = 0L;
                this.pet.savedLuongLongCdRemMs = 0L;
            }
        }
    }

    public synchronized void freezeItemBuffTimersOnLogout(long now) {
        this.savedItemBuffRemMs.clear();
        for (Map.Entry<Integer, Long> e : this.itemBuffUntilMs.entrySet()) {
            long rem = e.getValue() - now;
            if (rem >= 500L) {
                this.savedItemBuffRemMs.put(e.getKey(), rem);
            }
        }
        this.itemBuffUntilMs.clear();
        TrainingArmorManager.clearSessionOnLogout(this.playerId);
        if (this.levelCapUnlockUntilMs > 0L) {
            long rem = this.levelCapUnlockUntilMs - now;
            this.savedLevelCapUnlockRemMs = rem >= 500L ? rem : 0L;
            this.levelCapUnlockUntilMs = 0L;
        }
        if (this.pet != null && this.pet.exists) {
            if (this.pet.status == 4 && this.pet.fusionType == 1) {
                long rem = this.pet.fusionUntilMs - now;
                if (rem >= 500L) {
                    this.pet.savedFusionRemMs = rem;
                    this.pet.fusionUntilMs = 0L;
                } else {
                    this.pet.status = 0;
                    this.pet.fusionType = 0;
                    this.pet.fusionUntilMs = 0L;
                    this.pet.savedFusionRemMs = 0L;
                    this.pet.savedLuongLongCdRemMs = PetManager.LUONG_LONG_DURATION_MS;
                }
            }
            if (this.pet.luongLongCdUntilMs > 0L) {
                long cdRem = this.pet.luongLongCdUntilMs - now;
                this.pet.savedLuongLongCdRemMs = cdRem >= 500L ? cdRem : 0L;
                this.pet.luongLongCdUntilMs = 0L;
            }
        }
    }

    // Crowd-control & Character-Boss runtime fields
    public transient long holdingTroiUntilMs = 0L;
    public transient long holdingTroiStartedAtMs = 0L;
    public transient byte holdingTroiTargetType = -1;
    public transient int holdingTroiTargetId = -1;
    public transient float holdingTroiStartX = 0f;
    public transient float holdingTroiStartY = 0f;
    public transient long lastHudBuffSig = Long.MIN_VALUE;

    public transient long blindUntilMs = 0L;
    public transient boolean clientStunLocked = false;
    public transient long bindUntilMs = 0L;
    public transient long sleepUntilMs = 0L;
    public transient int sleepWakeBonusPct = 50;
    public transient long socolaUntilMs = 0L;
    public transient int socolaBonusPct = 0;

    public boolean isCrowdControlled(long now) {
        return now < blindUntilMs || now < sleepUntilMs || now < bindUntilMs;
    }
    public transient boolean isBoss = false;
    public transient int bossWorldId = 0;
    public transient int bossCharDataId = -1;
    public transient int bossAvatarIconId = -1;

    // Magic tree (5/5 Đậu thần cấp 1)
    public int magicTreePeas = 5;
    public long magicTreeLastHarvestMs = System.currentTimeMillis() - 600_000L;

    // Authentic setup102 Main Quest state (afv.cc.a = mainQuestId, afv.cc.b = mainQuestStep)
    public int mainQuestId = 1;
    public int mainQuestStep = 1;
    public int mainQuestProgress = 0;

    // 5 Daily Quests state (cmd=48, resets each calendar day at 00:00)
    public long dailyQuestEpochDay = 0L;
    public final int[] dailyProgress = new int[5];
    public final boolean[] dailyClaimed = new boolean[5];

    public final Map<Integer, Integer> skills = Collections.synchronizedMap(new LinkedHashMap<>());
    public final int[] skillShortcuts = new int[]{1, -1, -1, -1, -1, -1, -1};
    public int selectedSkillId = 1;
    public final Map<Integer, Long> lastSkillUseMs = new ConcurrentHashMap<>();

    // Exact container sizes verified from live setup102:
    // - 14 Body slots (0..13: Áo, Quần, Găng, Giày, Cải trang, Phụ kiện, Thú cưỡi, Tập luyện, Linh hồn CT, Pet bay, Đeo lưng, Pet, Danh hiệu, Pet)
    // - 40 Bag slots ("Số lượng: 0/40")
    // - 40 Box slots
    public final ItemInst[] bodyItems = new ItemInst[14];
    public final ItemInst[] bagItems = new ItemInst[40];
    public final ItemInst[] boxItems = new ItemInst[40];
    public final int[] itemShortcuts = new int[]{-1, -1, -1};

    // Exact CÀI ĐẶT Settings & Default Keybinds verified 1:1 from live setup102!
    public boolean autoRevive = false;
    public boolean autoPickItem = false;
    public boolean autoUseApple = false;
    public boolean autoUseBean = false;
    public byte autoBeanHpPct = 30;
    public byte autoBeanMpPct = 30;
    public boolean petAutoBean = false;
    public byte petBeanHpPct = 30;
    public byte petBeanMpPct = 30;
    public final boolean[] autoSkills = new boolean[]{true, true, true, true, true, true, true};
    public boolean autoIgnorePlayers = true;
    public boolean lowGraphics = false;
    public boolean hideOtherPlayers = false;
    public boolean autoAvoidBoss = false;
    public boolean autoAttackMob = true;
    public boolean autoAttackBoss = true;
    public int autoMobTemplateId = -1;
    public transient long lastServerAutoBeanMs = 0L;
    public transient long lastServerAutoAppleMs = 0L;

    public int keyUp = Input.Keys.UP;
    public int keyDown = Input.Keys.DOWN;
    public int keyLeft = Input.Keys.LEFT;
    public int keyRight = Input.Keys.RIGHT;
    public final int[] keySkills = new int[]{
        Input.Keys.NUM_1, Input.Keys.NUM_2, Input.Keys.NUM_3, Input.Keys.NUM_4,
        Input.Keys.NUM_5, Input.Keys.NUM_6, Input.Keys.NUM_7
    };
    public int keyBasicAttack = Input.Keys.ENTER;
    public int keyChangeTarget = Input.Keys.TAB;
    public int keyUseBean = Input.Keys.SPACE;
    public int keyAutoAttack = Input.Keys.BACKSLASH;
    public int keyChat = Input.Keys.R;

    // Exact derived live stats verified from live setup102 Lv.1 PointCharacterTable!
    public long hp = 650L;
    public long maxHp = 650L;
    public long mp = 650L;
    public long maxMp = 650L;
    public long attack = 100L;
    // Equipment-only stats (base + bodyItems + Porata fusion ONLY — unaffected by temporary buffs/debuffs, for QCKK/Bom/Makankosappo!)
    public long equipMaxHp = 650L;
    public long equipMaxMp = 650L;
    public long equipAttack = 100L;
    public long defense = 0L;
    public long dodge = 0L;
    public long crit = 0L;
    public long critDmgPct = 80L;
    public long hpRegen = 0L;
    public long mpRegen = 0L;
    public long moveSpeed = 55L;
    public long flySpeed = 55L;

    public transient volatile com.esotericsoftware.kryonet.Connection conn;
    public transient int lastNpcId = -1;
    public transient String[] lastNpcMenuOpts = null;
    /** Current cmd=89 destination list: {targetMapId, spawnXInt, flags}. */
    public transient List<int[]> shipMenu = null;
    /** NRO mapBeforeCapsule: remembers last starter-world map before using Capsule (never stores Kanassa/Vampa/Doanh Trai). */
    public transient int mapBeforeCapsule = -1;
    public transient float beforeCapsuleX = 0f;
    /** Active Phó bản Doanh Trại Độc Nhãn instance slot (0..4), or -1 if outside. */
    public transient int doanhTraiInstanceId = -1;
    public transient long lastMapChangeMs = 0L;
    public transient int staminaHitCounter = 0;
    public transient long lastOutOfRangeToastMs = 0L;

    public void resetDefaultKeybinds() {
        keyUp = Input.Keys.UP;
        keyDown = Input.Keys.DOWN;
        keyLeft = Input.Keys.LEFT;
        keyRight = Input.Keys.RIGHT;
        keySkills[0] = Input.Keys.NUM_1;
        keySkills[1] = Input.Keys.NUM_2;
        keySkills[2] = Input.Keys.NUM_3;
        keySkills[3] = Input.Keys.NUM_4;
        keySkills[4] = Input.Keys.NUM_5;
        keySkills[5] = Input.Keys.NUM_6;
        keySkills[6] = Input.Keys.NUM_7;
        keyBasicAttack = Input.Keys.ENTER;
        keyChangeTarget = Input.Keys.TAB;
        keyUseBean = Input.Keys.SPACE;
        keyAutoAttack = Input.Keys.BACKSLASH;
        keyChat = Input.Keys.R;
    }

    public void initCharacter(String charName, int clsId) {
        this.hasCharacter = true;
        if (this.playerId <= 0) this.playerId = NEXT_ID.incrementAndGet();
        this.name = charName;
        this.classId = (byte) Math.max(1, Math.min(5, clsId));
        this.level = DataMain.studioUnlockAllSkillsMax ? 60 : 1;
        this.exp = 0L; this.bossKills = 0;
        this.nroStatsInitialized = true;
        this.statSystemV80 = true;
        this.allocHpPts = 0;
        this.allocKiPts = 0;
        this.allocSdPts = 0;
        this.allocDefPts = 0;
        this.allocCritPts = 0;
        this.tiemNang = this.level * 10L;
        this.skillPoints = this.level * 10;
        this.gold = DataMain.studioUnlockAllSkillsMax ? 50_000_000L : 0L;
        this.gem = DataMain.studioUnlockAllSkillsMax ? 50_000L : 75L;
        this.ssjLevel = 0;

        this.mapId = WorldConfig.homeMapForClass(this.classId);
        this.zoneId = 0;
        this.x = WorldConfig.homeSpawnXForClass(this.classId);
        this.y = WorldConfig.homeSpawnYForClass(this.classId);

        this.mainQuestId = 1;
        this.mainQuestStep = 1;
        this.mainQuestProgress = 0;
        this.dailyQuestEpochDay = java.time.LocalDate.now().toEpochDay();
        Arrays.fill(this.dailyProgress, 0);
        Arrays.fill(this.dailyClaimed, false);
        this.magicTreeLastHarvestMs = System.currentTimeMillis() - 600_000L;

        resetDefaultKeybinds();
        skills.clear();
        Arrays.fill(skillShortcuts, -1);
        syncSkillsWithConfig();

        Arrays.fill(bodyItems, null);
        Arrays.fill(bagItems, null);
        Arrays.fill(boxItems, null);
        Arrays.fill(itemShortcuts, -1);

        // Starter Lv.0 outfit in Rương đồ (boxItems[0..3]) for Quest 3 + 5 Viên Capsule (#224) in boxItems[4]!
        int[] starterSet = starterEquipIdsForClass(this.classId);
        for (int s = 0; s < starterSet.length && s < 4; s++) {
            boxItems[s] = createStandardEquipItem(starterSet[s]);
        }
        if (DataMain.ITEMS.containsKey(224)) {
            boxItems[4] = new ItemInst(224, 5);
        }

        recalcStats(true);
    }

    public void syncSkillsWithConfig() {
        List<Integer> clsSkills = WorldConfig.defaultSkillsForClass(this.classId);
        int primaryMelee = WorldConfig.primaryMeleeSkillForClass(this.classId);
        for (int sid : clsSkills) {
            if (WorldConfig.isPlayerMeleeSkill(sid)) {
                primaryMelee = sid;
                break;
            }
        }
        synchronized (skills) {
            Map<Integer, Integer> previousLevels = new HashMap<>(skills);
            int inheritedMeleeLv = Math.max(1, Math.max(
                previousLevels.getOrDefault(primaryMelee, 0),
                Math.max(previousLevels.getOrDefault(1, 0), Math.max(previousLevels.getOrDefault(38, 0), previousLevels.getOrDefault(39, 0)))
            ));
            skills.clear();

            // Always rebuild LinkedHashMap in the exact setup102 slot order (excluding all Boss-exclusive skills)!
            for (int sid : clsSkills) {
                if (BossAiManager.isBossExclusiveSkill(sid)) continue;
                DataMain.SkillTemplateDef st = DataMain.SKILLS.get(sid);
                if (st == null) continue;
                if (DataMain.studioUnlockAllSkillsMax) {
                    skills.put(sid, st.maxLevel());
                } else {
                    boolean isBaseMelee = (sid == primaryMelee);
                    int existing = previousLevels.getOrDefault(sid, isBaseMelee ? inheritedMeleeLv : 0);
                    int clamped = Math.min(st.maxLevel(), isBaseMelee ? Math.max(1, existing) : Math.max(0, existing));
                    skills.put(sid, clamped);
                }
            }
        }

        // Purge any invalid/foreign skills or duplicate shortcut entries (migrating old melee IDs cleanly)
        Set<Integer> seenShortcuts = new HashSet<>();
        boolean anyBound = false;
        for (int i = 0; i < 7; i++) {
            int sid = skillShortcuts[i];
            if (WorldConfig.isPlayerMeleeSkill(sid) && skills.getOrDefault(sid, 0) <= 0 && skills.getOrDefault(primaryMelee, 0) > 0) {
                sid = primaryMelee;
                skillShortcuts[i] = sid;
            }
            if (sid > 0 && skills.getOrDefault(sid, 0) > 0 && seenShortcuts.add(sid)) {
                anyBound = true;
            } else {
                skillShortcuts[i] = -1;
            }
        }
        if (!anyBound && skills.getOrDefault(primaryMelee, 0) > 0) {
            skillShortcuts[0] = primaryMelee;
            seenShortcuts.add(primaryMelee);
        }
        if (DataMain.studioUnlockAllSkillsMax) {
            int v2Sid = WorldConfig.isEarthClass(this.classId) ? 33 : (WorldConfig.isNamekClass(this.classId) ? 34 : 35);
            if (!seenShortcuts.contains(v2Sid) && skills.getOrDefault(v2Sid, 0) > 0) {
                boolean placed = false;
                for (int i = 0; i < 7; i++) {
                    if (skillShortcuts[i] <= 0) {
                        skillShortcuts[i] = v2Sid;
                        seenShortcuts.add(v2Sid);
                        placed = true;
                        break;
                    }
                }
                if (!placed) {
                    // Put V2 skill right on slot 2 (index 1) for existing test accounts!
                    seenShortcuts.remove(skillShortcuts[1]);
                    skillShortcuts[1] = v2Sid;
                    seenShortcuts.add(v2Sid);
                }
            }
            for (int sid : WorldConfig.defaultShortcutsForClass(this.classId)) {
                if (seenShortcuts.contains(sid) || skills.getOrDefault(sid, 0) <= 0) continue;
                for (int i = 0; i < 7; i++) {
                    if (skillShortcuts[i] <= 0) {
                        skillShortcuts[i] = sid;
                        seenShortcuts.add(sid);
                        break;
                    }
                }
            }
            if ((WorldConfig.isEarthClass(this.classId) || WorldConfig.isNamekClass(this.classId) || WorldConfig.isXaydaClass(this.classId))) {
                boolean hasNewPlanetSkill = false;
                int checkSid = WorldConfig.isEarthClass(this.classId) ? 41 : (WorldConfig.isNamekClass(this.classId) ? 44 : 46);
                if (!seenShortcuts.contains(checkSid) && skills.getOrDefault(checkSid, 0) > 0) {
                    int[] updatedBar = WorldConfig.defaultShortcutsForClass(this.classId);
                    seenShortcuts.clear();
                    for (int i = 0; i < 7; i++) {
                        int cand = updatedBar[i];
                        if (cand > 0 && skills.getOrDefault(cand, 0) > 0 && seenShortcuts.add(cand)) {
                            skillShortcuts[i] = cand;
                        } else {
                            skillShortcuts[i] = -1;
                        }
                    }
                }
            }
            for (int sid : clsSkills) {
                if (seenShortcuts.contains(sid)) continue;
                for (int i = 0; i < 7; i++) {
                    if (skillShortcuts[i] <= 0) {
                        skillShortcuts[i] = sid;
                        seenShortcuts.add(sid);
                        break;
                    }
                }
            }
        }
        synchronized (skills) {
            if (skills.getOrDefault(selectedSkillId, 0) <= 0) {
                selectedSkillId = skills.getOrDefault(primaryMelee, 0) > 0
                    ? primaryMelee
                    : (skills.isEmpty() ? 1 : skills.keySet().iterator().next());
            }
        }
    }

    public static ItemInst createStandardEquipItem(int templateId) {
        DataMain.ItemTemplateDef tpl = DataMain.ITEMS.get(templateId);
        ItemInst it = new ItemInst(templateId, 1);
        if (tpl == null) return it;
        List<int[]> customOpts = DataMain.studioItemOptionConfigs.get(templateId);
        if (customOpts != null && !customOpts.isEmpty()) {
            for (int[] pair : customOpts) {
                if (pair != null && pair.length >= 2) {
                    it.options.add(new ItemOpt(pair[0], pair[1]));
                }
            }
            return it;
        }
        int tier = tpl.levelReq >= 50 ? 5 : tpl.levelReq >= 30 ? 4 : tpl.levelReq >= 20 ? 3 : tpl.levelReq >= 10 ? 2 : 1;
        switch (tpl.type) {
            case 1: it.options.add(new ItemOpt(15, new int[]{30, 90, 200, 380, 650}[tier - 1])); break;
            case 2:
                it.options.add(new ItemOpt(11, new int[]{1000, 4000, 10000, 20000, 35000}[tier - 1]));
                it.options.add(new ItemOpt(20, new int[]{100, 300, 700, 1400, 2500}[tier - 1]));
                break;
            case 3: it.options.add(new ItemOpt(13, new int[]{45, 160, 420, 900, 1700}[tier - 1])); break;
            case 4:
                it.options.add(new ItemOpt(12, new int[]{800, 3200, 8000, 16000, 28000}[tier - 1]));
                it.options.add(new ItemOpt(21, new int[]{100, 300, 700, 1400, 2500}[tier - 1]));
                break;
            case 5: case 6: case 17: ExtendedEquipManager.populateEquipOptions(it, tpl); break;
            case 27: { // Giáp luyện tập NRO hoặc Áo khoác mùa đông (#432..#436)
                if (TrainingArmorManager.isTrainingArmorId(templateId)) {
                    return TrainingArmorManager.createNewTrainingArmor(templateId, 0);
                }
                if (ExtendedEquipManager.isWinterCoatId(templateId)) {
                    ExtendedEquipManager.populateEquipOptions(it, tpl);
                    break;
                }
                it.options.add(new ItemOpt(15, 25 * tier));
                it.options.add(new ItemOpt(11, 250 * tier));
                break;
            }
            default: if (TitleWingEquipManager.isAllowedTemplateId(templateId)) TitleWingEquipManager.populateOptions(it); break;
        }
        return it;
    }

    /** Tạo trang bị rớt từ quái/Boss theo 3 bậc phẩm chất: 0=Trắng (-5..+5%), 1=Vàng (+6..+15%), 2=Đỏ (+16..+30%). */
    public static ItemInst createDroppedEquipItem(int templateId, int qualityTier) {
        ItemInst it = createStandardEquipItem(templateId);
        if (!ForgeConfig.isMain4ForgeEquip(templateId)) return it;
        int tier = Math.max(0, Math.min(2, qualityTier));
        int pctDelta = (tier == 2)
            ? ThreadLocalRandom.current().nextInt(16, 31)
            : (tier == 1 ? ThreadLocalRandom.current().nextInt(6, 16) : ThreadLocalRandom.current().nextInt(-5, 6));
        for (ItemOpt op : it.options) {
            if (ForgeConfig.isScalableBaseStatOpt(op.id)) {
                op.param = (int) Math.max(1L, Math.min(Integer.MAX_VALUE, ((long) op.param * (100L + pctDelta) + 50L) / 100L));
            }
            it.baseOpts.add(new ItemOpt(op.id, op.param));
        }
        if (tier > 0) {
            it.options.add(new ItemOpt(ForgeConfig.OPT_QUALITY, tier));
        }
        return it;
    }

    public static int[] starterEquipIdsForClass(int classId) {
        switch (classId) {
            case 1: return new int[]{1, 2, 3, 4};
            case 2: return new int[]{29, 30, 31, 32};
            case 3: return new int[]{49, 50, 51, 52};
            case 4: return new int[]{61, 62, 63, 64};
            case 5: return new int[]{81, 82, 83, 84};
            default: return new int[]{1, 2, 3, 4};
        }
    }

    public static int getFusionCharDataId(byte classId, byte fusionType) {
        if (fusionType >= 2) {
            // Bông tai Potara: 5 dạng riêng cho 5 nhân vật gốc Tinh Linh Rồng!
            switch (classId) {
                case 1: return 244; // Son Goku Potara (Vegito SSJ tóc Goku)
                case 2: return 243; // Vegeta Potara (Vegito SSJ tóc Vegeta)
                case 3: return 188; // Piccolo Potara (Orange Piccolo đeo bông tai)
                case 4: return 246; // Son Gohan Potara (Vegito SSJ tóc Gohan)
                case 5: return 189; // Trunks Potara (Vegito SSJ tóc Trunks)
                default: return 244;
            }
        }
        // Lưỡng Long Nhất Thể: 2 dạng gốc Tinh Linh Rồng (Namếc #190 & Saiyan/Trái Đất #192)!
        return (classId == 3) ? 190 : 192;
    }

    public int getCharDataId() {
        if (this.bossCharDataId > 0 && DataMain.VALID_CHAR_ANIMS.contains(this.bossCharDataId)) {
            return this.bossCharDataId;
        }
        // Native TLR Fusion Character IDs when Master is fused (status == 4) and not in Oozaru Monkey form:
        //  - Lưỡng Long Nhất Thể (fusionType == 1): 2 dạng (#190 Namếc, #192 Goku/Vegeta/Gohan/Trunks)
        //  - Bông tai Potara (fusionType >= 2): 5 dạng riêng (#244 Goku, #243 Vegeta, #188 Piccolo, #246 Gohan, #189 Trunks)
        if (FeatureFlags.ENABLE_PETS && !this.isBoss && !this.isMonkey && this.pet != null && this.pet.exists && this.pet.status == 4) {
            int fusedId = getFusionCharDataId(this.classId, this.pet.fusionType);
            if (DataMain.VALID_CHAR_ANIMS.contains(fusedId)) {
                return fusedId;
            }
        }
        int armorId = bodyItems[0] != null ? bodyItems[0].templateId : -1;
        int costumeId = (FeatureFlags.ACTIVE_EQUIP_SLOTS > 4 && bodyItems[4] != null) ? bodyItems[4].templateId : -1;
        return WorldConfig.computeCharDataId(this.classId, armorId, costumeId, this.ssjLevel, this.isMonkey);
    }

    public int getAvatarIconId() {
        if (this.bossAvatarIconId > 0) {
            return this.bossAvatarIconId;
        }
        DataMain.CharClassDef cls = DataMain.CLASSES.get((int) this.classId);
        return cls != null ? cls.avatarIcon : 100200;
    }

    public String getClassDisplayName() {
        DataMain.CharClassDef cls = DataMain.CLASSES.get((int) this.classId);
        return cls != null ? cls.name : "Chiến binh";
    }

    public int getMountTemplateId() {
        if (FeatureFlags.ACTIVE_EQUIP_SLOTS <= 6 || bodyItems.length <= 6 || bodyItems[6] == null) return -1;
        switch (bodyItems[6].templateId) {
            case 213: return 1; // Cân đẩu vân
            case 179: return 2; // Phi cơ Độc nhãn
            case 217: return 3; // Icarus
            case 272: return 4; // Frieza Pod
            case 446: return 5; // Xe cưỡi tuần lộc
            case 266: return 6; // Icarus vàng
            case 451: return 7; // Frieza Pod xanh
            case 452: return 8; // Frieza Pod đỏ
            case 453: return 9; // Frieza Pod trắng
            default: return -1;
        }
    }

    public int getFreeStatPoints() {
        int clampedLv = Math.max(1, Math.min(80, this.level));
        int spent = Math.max(0, allocHpPts) + Math.max(0, allocKiPts) + Math.max(0, allocSdPts)
            + Math.max(0, allocDefPts) + Math.max(0, allocCritPts);
        return Math.max(0, clampedLv * 10 - spent);
    }

    public void ensureNroStatsMigrated() {
        if (this.isBoss) return;
        this.level = Math.max(1, Math.min(80, this.level));
        if (this.level >= 80) {
            this.exp = 0L;
        } else {
            long req = DataMain.expForLevel(this.level);
            if (this.exp >= req) this.exp = Math.max(0L, req - 1L);
        }
        int totalCap = this.level * 10;
        if (!this.statSystemV80) {
            this.allocHpPts = 0;
            this.allocKiPts = 0;
            this.allocSdPts = 0;
            this.allocDefPts = 0;
            this.allocCritPts = 0;
            this.statSystemV80 = true;
        }
        int spent = Math.max(0, allocHpPts) + Math.max(0, allocKiPts) + Math.max(0, allocSdPts)
            + Math.max(0, allocDefPts) + Math.max(0, allocCritPts);
        if (spent > totalCap) {
            // Proportionally clamp if level was lowered via Studio/admin
            double scale = (double) totalCap / (double) spent;
            this.allocHpPts = (int) Math.floor(Math.max(0, allocHpPts) * scale);
            this.allocKiPts = (int) Math.floor(Math.max(0, allocKiPts) * scale);
            this.allocSdPts = (int) Math.floor(Math.max(0, allocSdPts) * scale);
            this.allocDefPts = (int) Math.floor(Math.max(0, allocDefPts) * scale);
            this.allocCritPts = (int) Math.floor(Math.max(0, allocCritPts) * scale);
        }
        this.nroStatsInitialized = true;
        int free = getFreeStatPoints();
        this.tiemNang = free;
        this.skillPoints = free;
    }

    public long refundAllNroPotentials() {
        ensureNroStatsMigrated();
        int refunded = Math.max(0, allocHpPts) + Math.max(0, allocKiPts) + Math.max(0, allocSdPts)
            + Math.max(0, allocDefPts) + Math.max(0, allocCritPts);
        this.allocHpPts = 0;
        this.allocKiPts = 0;
        this.allocSdPts = 0;
        this.allocDefPts = 0;
        this.allocCritPts = 0;
        int free = getFreeStatPoints();
        this.tiemNang = free;
        this.skillPoints = free;
        return refunded;
    }

    /** True if wearing Cải trang chống lạnh (slot 4, tier 2/3) or Áo khoác mùa đông (#432..#436, slot 7). */
    public boolean hasColdResistCostume() {
        return ExtendedEquipManager.hasColdResist(this);
    }

    /** Accumulator for Equipment + Cường hóa (+10%/lv compound Half-Up) + 5 Stones + 7 Dragon Souls/Balls + Giáp luyện tập NRO. */
    static final class EquipBonus {
        long flatHp, flatMp, flatAtk, flatDef, flatDodge, flatHpRegen, flatMpRegen;
        int critTenths, critDmgTenths;
        int pctHp, pctMp, pctAtk, pctDef;
        int expPct, goldPct, leechHpPct, leechKiPct, dodgePct, reflectPct;
        int pierceMeleePct, pierceKiPct, regen30sHpPct, regen30sKiPct;
    }

    static void accumulateEquippedItem(ItemInst it, EquipBonus eb) {
        if (it == null || it.templateId <= 0) return;
        DataMain.ItemTemplateDef tpl = DataMain.ITEMS.get(it.templateId);
        int itemType = tpl != null ? tpl.type : 0;
        boolean forgeable = ForgeSystem.isForgeableEquip(it.templateId);
        boolean isCostume = (itemType == 6);

        int upgradeLv = 0;
        if (forgeable && FeatureFlags.ENABLE_FORGE) {
            upgradeLv = ForgeSystem.getUpgradeLevel(it);
        }

        // Socketed 5-color Stones: authoritative read directly from socketStones!
        if (FeatureFlags.ENABLE_FORGE && it.socketStones != null) {
            for (ItemInst st : it.socketStones) {
                if (st == null) continue;
                int c = ForgeSystem.getStoneColor(st.templateId);
                int lv = ForgeSystem.getStoneLevel(st.templateId);
                if (c < 0 || lv <= 0) continue;
                int[] stStat = ForgeSystem.getStoneStat(c, lv);
                if (stStat == null) continue;
                if (c == 0) { eb.flatHp += stStat[1]; }
                else if (c == 1) { eb.flatMp += stStat[1]; }
                else if (c == 2) { eb.flatAtk += stStat[1]; }
                else if (c == 3) { eb.critDmgTenths += stStat[1]; } // +0.5% -> +4.5% ST chí mạng
                else if (c == 4) { eb.critTenths += stStat[1]; }    // +0.2% -> +2.0% Chí mạng
            }
        }

        // Socketed 7 Dragon Souls (#103..#109) & 7 Dragon Balls (#182..#188)
        if (FeatureFlags.ENABLE_FORGE && it.socketSouls != null) {
            for (ItemInst sl : it.socketSouls) {
                if (sl != null) ForgeConfig.accumulateStarGem(sl.templateId, eb);
            }
        }

        if (forgeable) {
            List<ItemOpt> baseList = FeatureFlags.ENABLE_FORGE
                ? ForgeConfig.getEffectiveBaseOptions(it)
                : createStandardEquipItem(it.templateId).options;
            for (ItemOpt op : baseList) {
                int val = (FeatureFlags.ENABLE_FORGE && ForgeConfig.isScalableBaseStatOpt(op.id))
                    ? ForgeConfig.calcCompoundUpgradedStat(op.param, upgradeLv)
                    : op.param;
                switch (op.id) {
                    case 11: eb.flatHp += val; break;
                    case 12: eb.flatMp += val; break;
                    case 13: eb.flatAtk += val; break;
                    case 15: eb.flatDef += val; break;
                    case 16: eb.critTenths += op.param * 10; break;
                    case 17: eb.flatDodge += val; break;
                    case 20: eb.flatHpRegen += val; break;
                    case 21: eb.flatMpRegen += val; break;
                }
            }
            return;
        }

        long rawItemHp = 0L, rawItemMp = 0L, rawItemAtk = 0L, rawItemDef = 0L, rawItemDodge = 0L;
        long rawItemHpRegen = 0L, rawItemMpRegen = 0L;
        int rawItemCritPct = 0;
        int costumePctHp = 0, costumePctMp = 0, costumePctAtk = 0;

        for (ItemOpt op : it.options) {
            switch (op.id) {
                case 11: rawItemHp += op.param; break;
                case 12: rawItemMp += op.param; break;
                case 13: rawItemAtk += op.param; break;
                case 15: rawItemDef += op.param; break;
                case 16: rawItemCritPct += op.param; break;
                case 17: rawItemDodge += op.param; break;
                case 20: rawItemHpRegen += op.param; break;
                case 21: rawItemMpRegen += op.param; break;
                case 41: if (isCostume) costumePctHp += op.param; else eb.pctHp += op.param; break;
                case 42: if (isCostume) costumePctMp += op.param; else eb.pctMp += op.param; break;
                case 43: if (isCostume) costumePctAtk += op.param; else eb.pctAtk += op.param; break;
                case 23: eb.reflectPct += op.param; break;
                case 24: eb.leechHpPct += op.param; break;
                case 25: eb.leechKiPct += op.param; break;
                case 28: eb.expPct += op.param; eb.goldPct += op.param; break;
                case 83: eb.critTenths += op.param * 10; break;
                case 88: eb.dodgePct += op.param; break;
                case 89: eb.leechHpPct += op.param; eb.leechKiPct += op.param; break;
                case 117: eb.expPct += op.param; break;
                case 118: eb.goldPct += op.param; break;
                case 119: eb.pierceMeleePct += op.param; break;
                case 120: eb.pierceKiPct += op.param; break;
                case 121: eb.regen30sHpPct += op.param; break;
                case 122: eb.regen30sKiPct += op.param; break;
                case 123: eb.pctDef += op.param; break;
            }
        }

        eb.flatHp += rawItemHp;
        eb.flatMp += rawItemMp;
        eb.flatAtk += rawItemAtk;
        eb.flatDef += rawItemDef;
        eb.flatDodge += rawItemDodge;
        eb.flatHpRegen += rawItemHpRegen;
        eb.flatMpRegen += rawItemMpRegen;
        eb.critTenths += rawItemCritPct * 10; // integer % option -> tenths

        // GDD §2A Anti-inflation cap: Cải trang giới hạn tối đa +35% HP/KI & +30% SĐ!
        if (isCostume) {
            eb.pctHp += Math.min(35, costumePctHp);
            eb.pctMp += Math.min(35, costumePctMp);
            eb.pctAtk += Math.min(30, costumePctAtk);
        }
    }

    public void recalcStats(boolean refillFull) {
        if (this.isBoss) return;
        ensureNroStatsMigrated();
        int lv = Math.max(1, Math.min(80, this.level));
        int lvAbove1 = Math.max(0, lv - 1);

        // GDD §2A: Mỗi +1 Level tự động +1 điểm vào cả 5 chỉ số + nhận 10 điểm tự do!
        //  1 điểm HP = +400 HP | 1 điểm KI = +400 KI | 1 điểm Sức đánh = +20 SD | 1 điểm Giáp = +2 Giáp | 1 điểm Chí mạng = +0.1% CM
        int totalHpPts   = lv + Math.max(0, this.allocHpPts);
        int totalKiPts   = lv + Math.max(0, this.allocKiPts);
        int totalSdPts   = lv + Math.max(0, this.allocSdPts);
        int totalDefPts  = lv + Math.max(0, this.allocDefPts);
        int totalCritPts = lv + Math.max(0, this.allocCritPts); // in 0.1% tenths!

        this.nroHpg   = totalHpPts * 400L;
        this.nroMpg   = totalKiPts * 400L;
        this.nroDameg = totalSdPts * 20L;
        this.nroDefg  = totalDefPts * 2;
        this.nroCritg = totalCritPts;

        EquipBonus eb = new EquipBonus();
        int maxEquipSlot = Math.min(FeatureFlags.ACTIVE_EQUIP_SLOTS, bodyItems.length);
        for (int sIdx = 0; sIdx < maxEquipSlot; sIdx++) {
            if (sIdx == TrainingArmorManager.BODY_SLOT_TRAINING_ARMOR
                    && bodyItems[sIdx] != null
                    && TrainingArmorManager.isTrainingArmorId(bodyItems[sIdx].templateId)) {
                continue; // Giáp LT tính riêng qua TrainingArmorManager bên dưới!
            }
            accumulateEquippedItem(bodyItems[sIdx], eb);
        }
        if (FeatureFlags.ENABLE_TITLES_WINGS) TitleWingEquipManager.accumulateExtraSlots(this, eb);
        if (FeatureFlags.ENABLE_FORGE && (bodyItems.length <= TrainingArmorManager.BODY_SLOT_TRAINING_ARMOR
                || bodyItems[TrainingArmorManager.BODY_SLOT_TRAINING_ARMOR] == null
                || TrainingArmorManager.isTrainingArmorId(bodyItems[TrainingArmorManager.BODY_SLOT_TRAINING_ARMOR].templateId))) {
            TrainingArmorManager.applyToPlayerStats(this, eb);
        }
        if (FeatureFlags.ENABLE_CLAN_SYSTEM) ClanSkillChestService.accumulateClanSkillBonuses(this, eb);
        if (FeatureFlags.ENABLE_SHENRON) DragonShenronManager.applyActiveBuffs(this, eb);
        if (FeatureFlags.ENABLE_BLACK_STAR_EVENT) BlackStarEventManager.applyActiveBuffs(this, eb);

        long baseHp = this.nroHpg + eb.flatHp;
        long baseMp = this.nroMpg + eb.flatMp;
        long baseAtk = this.nroDameg + eb.flatAtk;
        long baseDef = this.nroDefg + eb.flatDef;
        long baseDodge = eb.flatDodge;
        long critTenths = totalCritPts + eb.critTenths;
        long critDmgTenths = 1000L + eb.critDmgTenths; // 100.0% base + Đá Cam (+0.5%..+4.5%)

        // Chỉ số thuần Trang bị (không gộp buff tạm thời) cho QCKK / Bom / Makankosappo
        long gearHp  = Math.round(baseHp  * Math.max(0.10, 1.0 + eb.pctHp / 100.0));
        long gearMp  = Math.round(baseMp  * Math.max(0.10, 1.0 + eb.pctMp / 100.0));
        long gearAtk = Math.round(baseAtk * Math.max(0.10, 1.0 + eb.pctAtk / 100.0));

        // Công thức Gộp 1 Ngoặc % Duy Nhất cho HP / KI / SĐ / Giáp
        int bhPct = 0;
        // Biến hình chưa cộng tốc độ (tính sau)
        if (ssjLevel > 0) {
            int[] bhPctTable = {0, 10, 14, 18, 22, 26, 30};
            int stg = Math.max(1, Math.min(6, ssjLevel));
            int transSid = classId == 1 ? 28 : classId == 2 ? 29 : classId == 3 ? 32 : classId == 4 ? 30 : 31;
            bhPct = Math.min(30, DataMain.getSkillExtraEffectPct(transSid, stg, bhPctTable[stg]));
            if (classId == 3) {
                int[] picDef = {0, 80, 120, 160, 220, 300, 400};
                baseDef += picDef[stg];
            } else {
                int[] saiyanDodge = {0, 200, 300, 400, 600, 900, 1200};
                baseDodge += saiyanDodge[stg];
            }
        }

        int itemBuffPctHp = 0, itemBuffPctMp = 0, itemBuffPctAtk = 0;
        long now = System.currentTimeMillis();
        if (!this.itemBuffUntilMs.isEmpty()) {
            if (hasActiveItemBuff(317, now)) itemBuffPctHp += 50;  // Bổ huyết
            if (hasActiveItemBuff(306, now)) itemBuffPctHp += 100; // Cuồng huyết
            if (hasActiveItemBuff(318, now)) itemBuffPctMp += 50;  // Bổ khí
            if (hasActiveItemBuff(307, now)) itemBuffPctMp += 100; // Nộ khí
            if (hasActiveItemBuff(254, now)) itemBuffPctAtk += 10; // Cà rốt
            if (hasActiveItemBuff(320, now)) itemBuffPctAtk += 25; // Cuồng nộ
            if (hasActiveItemBuff(238, now)) {                     // Siêu thần thuỷ
                itemBuffPctHp += 30;
                itemBuffPctMp += 30;
                itemBuffPctAtk += 10;
            }
            if (hasActiveItemBuff(418, now)) { eb.expPct += 20; eb.goldPct += 20; } // Kẹo đỏ
            if (hasActiveItemBuff(419, now)) baseDodge += 500L;                     // Kẹo vàng (+5% Né)
            if (hasActiveItemBuff(420, now)) critTenths += 100L;                    // Kẹo tím (+10% CM)
            if (hasActiveItemBuff(421, now)) itemBuffPctHp += 30;                   // Kẹo xanh lục
            if (hasActiveItemBuff(422, now)) itemBuffPctMp += 30;                   // Kẹo xanh lam
            if (hasActiveItemBuff(423, now)) itemBuffPctAtk += 10;                  // Kẹo cam
        }
        int kaiokenPct = (now < kaiokenUntilMs) ? 35 : 0;
        int mkHpPct = 0;
        if (isMonkey) {
            int mkLv = Math.max(1, Math.min(7, monkeySkillLevel));
            mkHpPct = DataMain.getSkillExtraEffectPct(7, mkLv, (mkLv + 3) * 10);
            // Biến Khỉ không cộng tốc độ
            critTenths = 1000L; // 100.0% Crit!
        }
        int huytSaoPct = (now < huytSaoUntilMs && huytSaoHpBonusPct > 0) ? huytSaoHpBonusPct : 0;

        int totalPctHp  = eb.pctHp + bhPct + mkHpPct + huytSaoPct + itemBuffPctHp;
        int totalPctMp  = eb.pctMp + bhPct + itemBuffPctMp;
        int totalPctAtk = eb.pctAtk + bhPct + kaiokenPct + itemBuffPctAtk;
        int totalPctDef = eb.pctDef + bhPct;

        long masterFinalHp  = Math.round(baseHp  * Math.max(0.10, 1.0 + totalPctHp / 100.0));
        long masterFinalMp  = Math.round(baseMp  * Math.max(0.10, 1.0 + totalPctMp / 100.0));
        long masterFinalAtk = Math.round(baseAtk * Math.max(0.10, 1.0 + totalPctAtk / 100.0));
        long masterFinalDef = Math.round(baseDef * Math.max(0.10, 1.0 + totalPctDef / 100.0));

        long fusedEquipHp  = gearHp;
        long fusedEquipMp  = gearMp;
        long fusedEquipAtk = gearAtk;

        // GDD §2A: Hợp thể tính riêng chỉ số Sư phụ & Đệ tử rồi mới cộng gộp (KHÔNG nhân chéo % của Sư phụ lên Đệ tử)!
        if (FeatureFlags.ENABLE_PETS && this.pet != null && this.pet.exists) {
            recalcInlinePetStats(this.pet);
            if (this.pet.status == 4) {
                double fuseMult = this.pet.isElite ? 1.20 : 1.00;
                if (this.pet.fusionType == 3) fuseMult += 0.10;
                long addPetHp  = Math.round(this.pet.maxHp * fuseMult);
                long addPetMp  = Math.round(this.pet.maxMp * fuseMult);
                long addPetAtk = Math.round(this.pet.attack * fuseMult);
                long addPetDef = Math.round(this.pet.defense * fuseMult);
                masterFinalHp  += addPetHp;
                masterFinalMp  += addPetMp;
                masterFinalAtk += addPetAtk;
                masterFinalDef += addPetDef;
                fusedEquipHp   += addPetHp;
                fusedEquipMp   += addPetMp;
                fusedEquipAtk  += addPetAtk;
                if (!isMonkey) critTenths += this.pet.crit;
                eb.expPct         += this.pet.bonusExpPct;
                eb.goldPct        += this.pet.bonusGoldPct;
                eb.leechHpPct     += this.pet.leechHpPct;
                eb.leechKiPct     += this.pet.leechKiPct;
                eb.pierceMeleePct += this.pet.pierceMeleePct;
                eb.pierceKiPct    += this.pet.pierceKiPct;
                eb.regen30sHpPct  += this.pet.regen30sHpPct;
                eb.regen30sKiPct  += this.pet.regen30sKiPct;
                eb.dodgePct       += this.pet.dodgePct;
                eb.reflectPct     += this.pet.reflectPct;
            }
        }

        this.equipMaxHp  = Math.max(100L, fusedEquipHp);
        this.equipMaxMp  = Math.max(100L, fusedEquipMp);
        this.equipAttack = Math.max(10L, fusedEquipAtk);

        this.maxHp = Math.max(100L, masterFinalHp);
        this.maxMp = Math.max(100L, masterFinalMp);
        this.attack = Math.max(10L, masterFinalAtk);

        // Hành tinh Cold freezing debuff (-50% MaxHP & -50% Attack unless protected by Cải trang bậc 2/3 or Áo khoác mùa đông)
        if (ExtendedEquipManager.isColdDebuffActive(this)) {
            this.maxHp = Math.max(100L, this.maxHp / 2L);
            this.attack = Math.max(20L, this.attack / 2L);
        }
        if (FeatureFlags.ENABLE_BLACK_STAR_EVENT) {
            int bsMult = BlackStarEventManager.getHoldProtectionMultiplier(this.playerId);
            if (bsMult > 1) {
                this.maxHp = BlackStarEventManager.safeMulLong(this.maxHp, bsMult);
                this.maxMp = BlackStarEventManager.safeMulLong(this.maxMp, bsMult);
                this.attack = BlackStarEventManager.safeMulLong(this.attack, bsMult);
            }
        }
        this.defense = Math.max(0L, masterFinalDef);
        this.crit = isMonkey ? 1000L : Math.min(950L, Math.max(0L, critTenths)); // 0.1% units!
        this.critDmgPct = Math.max(1000L, critDmgTenths);                        // 0.1% units!
        this.dodge = baseDodge;
        this.hpRegen = lvAbove1 * 5L + eb.flatHpRegen;
        this.mpRegen = lvAbove1 * 5L + eb.flatMpRegen;
        this.bonusExpPct = Math.max(0, eb.expPct);         this.bonusGoldPct = Math.max(0, eb.goldPct);
        this.leechHpPct = Math.min(50, Math.max(0, eb.leechHpPct));
        this.leechKiPct = Math.min(50, Math.max(0, eb.leechKiPct));
        this.pierceMeleePct = Math.min(60, Math.max(0, eb.pierceMeleePct));
        this.pierceKiPct = Math.min(60, Math.max(0, eb.pierceKiPct));
        this.regen30sHpPct = Math.max(0, eb.regen30sHpPct); this.regen30sKiPct = Math.max(0, eb.regen30sKiPct);
        this.bonusExpGoldPct = this.bonusExpPct;          this.leechHpKiPct = Math.max(this.leechHpPct, this.leechKiPct);
        this.dodgePct = Math.min(60, Math.max(0, eb.dodgePct + (int) (baseDodge / 100L)));
        this.reflectPct = Math.min(60, Math.max(0, eb.reflectPct));

        this.moveSpeed = ExtendedEquipManager.getMountMoveSpeed(this);
        this.flySpeed = ExtendedEquipManager.getMountFlySpeed(this);

        if (refillFull) {
            this.hp = this.maxHp;
            this.mp = this.maxMp;
        } else {
            this.hp = Math.min(this.hp, this.maxHp);
            this.mp = Math.min(this.mp, this.maxMp);
        }
    }

    public static int getPetFreeStatPoints(PetData pet) {
        if (pet == null || !pet.exists) return 0;
        int clampedLv = Math.max(1, Math.min(80, pet.level));
        int spent = Math.max(0, pet.allocHpPts) + Math.max(0, pet.allocKiPts) + Math.max(0, pet.allocSdPts)
            + Math.max(0, pet.allocDefPts) + Math.max(0, pet.allocCritPts);
        return Math.max(0, clampedLv * 10 - spent);
    }

    public static void recalcInlinePetStats(PetData pet) {
        if (pet == null || !pet.exists) return;
        pet.level = Math.max(1, Math.min(80, pet.level));
        if (pet.maxStamina <= 0) pet.maxStamina = 1000;
        if (pet.stamina < 0) pet.stamina = 0;
        if (pet.stamina > pet.maxStamina) pet.stamina = pet.maxStamina;

        // GDD §2A: Áp dụng chung cơ chế cộng điểm 5 chỉ số cho cả Sư Phụ & Đệ Tử!
        int lv = pet.level;
        int totalHpPts   = lv + Math.max(0, pet.allocHpPts);
        int totalKiPts   = lv + Math.max(0, pet.allocKiPts);
        int totalSdPts   = lv + Math.max(0, pet.allocSdPts);
        int totalDefPts  = lv + Math.max(0, pet.allocDefPts);
        int totalCritPts = lv + Math.max(0, pet.allocCritPts); // in 0.1% tenths!

        pet.nroHpg   = totalHpPts * 400L;
        pet.nroMpg   = totalKiPts * 400L;
        pet.nroDameg = totalSdPts * 20L;
        pet.nroDefg  = totalDefPts * 2;
        pet.nroCritg = totalCritPts;
        pet.tiemNang = getPetFreeStatPoints(pet);

        EquipBonus eb = new EquipBonus();
        // 6 ô chuẩn NRO: 0=Áo, 1=Quần, 2=Găng, 3=Giày, 4=Cải trang, 8=Linh hồn cải trang đệ tử (#458)
        final int[] allowedSlots = new int[]{0, 1, 2, 3, 4, 8};
        for (int sIdx : allowedSlots) {
            if (sIdx < 0 || sIdx >= pet.bodyItems.length) continue;
            ItemInst eq = pet.bodyItems[sIdx];
            if (sIdx == 8 && (eq == null || eq.templateId != 458)) continue;
            accumulateEquippedItem(eq, eb);
        }

        boolean petActiveMonkey = pet.isMonkey && pet.status != 4;
        int petHuytSaoPct = (pet.status != 4 && System.currentTimeMillis() < pet.huytSaoUntilMs && pet.huytSaoHpBonusPct > 0) ? pet.huytSaoHpBonusPct : 0;
        int petPctHp = eb.pctHp + (petActiveMonkey ? 60 : 0) + petHuytSaoPct;
        pet.maxHp = Math.max(400L, Math.round((pet.nroHpg + eb.flatHp) * Math.max(0.10, 1.0 + petPctHp / 100.0)));
        pet.maxMp = Math.max(400L, Math.round((pet.nroMpg + eb.flatMp) * Math.max(0.10, 1.0 + eb.pctMp / 100.0)));
        pet.attack = Math.max(20L, Math.round((pet.nroDameg + eb.flatAtk) * Math.max(0.10, 1.0 + eb.pctAtk / 100.0)));
        pet.defense = Math.max(0L, Math.round((pet.nroDefg + eb.flatDef) * Math.max(0.10, 1.0 + eb.pctDef / 100.0)));
        pet.crit = petActiveMonkey ? 1000L : Math.min(950L, Math.max(0L, totalCritPts + eb.critTenths));
        pet.critDmgPct = Math.max(1000L, 1000L + eb.critDmgTenths);
        pet.bonusExpPct = Math.max(0, eb.expPct);          pet.bonusGoldPct = Math.max(0, eb.goldPct);
        pet.leechHpPct = Math.min(50, Math.max(0, eb.leechHpPct));
        pet.leechKiPct = Math.min(50, Math.max(0, eb.leechKiPct));
        pet.pierceMeleePct = Math.min(60, Math.max(0, eb.pierceMeleePct));
        pet.pierceKiPct = Math.min(60, Math.max(0, eb.pierceKiPct));
        pet.regen30sHpPct = Math.max(0, eb.regen30sHpPct); pet.regen30sKiPct = Math.max(0, eb.regen30sKiPct);
        pet.bonusExpGoldPct = pet.bonusExpPct;            pet.leechHpKiPct = Math.max(pet.leechHpPct, pet.leechKiPct);
        pet.dodgePct = Math.min(60, Math.max(0, eb.dodgePct + (int) (eb.flatDodge / 100L)));
        pet.reflectPct = Math.min(60, Math.max(0, eb.reflectPct));
        if (pet.hp > pet.maxHp) pet.hp = pet.maxHp;
        if (pet.mp > pet.maxMp) pet.mp = pet.maxMp;
    }

    public boolean canFitInBag(int templateId) {
        DataMain.ItemTemplateDef tpl = DataMain.ITEMS.get(templateId);
        boolean isEquip = tpl != null && ((tpl.type >= 1 && tpl.type <= 6) || tpl.type == 17 || tpl.type == 27 || tpl.type == 34 || TitleWingEquipManager.isAllowedTemplateId(templateId));
        boolean stackable = tpl != null && !isEquip && (tpl.isUpToUp || tpl.type == 14 || tpl.type == 18 || tpl.type == 19 || tpl.type == 31 || tpl.type == 10 || tpl.type == 12 || tpl.type == 75 || tpl.type == 7 || tpl.type == 8 || tpl.type == 33 || tpl.type == 22 || tpl.type == 26 || tpl.type == 39 || tpl.type == 41 || tpl.type == 47 || tpl.type == 15);
        if (stackable) {
            for (int i = 0; i < bagItems.length; i++) {
                if (bagItems[i] != null && bagItems[i].templateId == templateId && !bagItems[i].locked && bagItems[i].quantity < Integer.MAX_VALUE) return true;
            }
        }
        for (int i = 0; i < bagItems.length; i++) if (bagItems[i] == null) return true;
        return false;
    }

    public int addItemToBag(ItemInst item) {
        if (item == null || item.templateId <= 0 || item.quantity <= 0) return -1;
        DataMain.ItemTemplateDef tpl = DataMain.ITEMS.get(item.templateId);
        boolean isEquip = tpl != null && ((tpl.type >= 1 && tpl.type <= 6) || tpl.type == 17 || tpl.type == 27 || tpl.type == 34 || TitleWingEquipManager.isAllowedTemplateId(item.templateId));
        boolean stackable = tpl != null && !isEquip && (tpl.isUpToUp || tpl.type == 14 || tpl.type == 18 || tpl.type == 19 || tpl.type == 31 || tpl.type == 10 || tpl.type == 12 || tpl.type == 75 || tpl.type == 7 || tpl.type == 8 || tpl.type == 33 || tpl.type == 22 || tpl.type == 26 || tpl.type == 39 || tpl.type == 41 || tpl.type == 47 || tpl.type == 15);
        if (stackable) {
            for (int i = 0; i < bagItems.length; i++) {
                ItemInst cur = bagItems[i];
                if (cur != null && cur.templateId == item.templateId && cur.locked == item.locked
                        && (long) cur.quantity + item.quantity <= Integer.MAX_VALUE) {
                    cur.quantity += item.quantity;
                    return i;
                }
            }
        }
        for (int i = 0; i < bagItems.length; i++) if (bagItems[i] == null) { bagItems[i] = item; return i; }
        return -1;
    }

    public int countItemInBag(int templateId) {
        int total = 0;
        for (ItemInst it : bagItems) {
            if (it != null && it.templateId == templateId) total += Math.max(1, it.quantity);
        }
        return total;
    }

    public boolean consumeItemFromBag(int templateId, int needed) {
        if (countItemInBag(templateId) < needed) return false;
        int rem = needed;
        for (int i = 0; i < bagItems.length && rem > 0; i++) {
            ItemInst it = bagItems[i];
            if (it != null && it.templateId == templateId) {
                int take = Math.min(rem, it.quantity);
                it.quantity -= take;
                rem -= take;
                if (it.quantity <= 0) bagItems[i] = null;
            }
        }
        return true;
    }

    public static void initStorage(Path dir) throws IOException {
        saveDir = dir;
        Files.createDirectories(saveDir);
        try (DirectoryStream<Path> ds = Files.newDirectoryStream(saveDir, "*.json")) {
            for (Path p : ds) {
                PlayerAccount acc = loadFromJson(p);
                if (acc != null && acc.username != null && !acc.username.isEmpty()) {
                    ACCOUNTS.put(acc.username.toLowerCase(Locale.ROOT), acc);
                    if (acc.playerId >= NEXT_ID.get()) NEXT_ID.set(acc.playerId + 1);
                    acc.save();
                }
            }
        }
        seedAccount("goku", "12345678", "SonGoku", 1);
        seedAccount("vegeta", "12345678", "Vegeta", 2);
        seedAccount("piccolo", "12345678", "Piccolo", 3);
        seedAccount("gohan", "12345678", "SonGohan", 4);
        seedAccount("trunks", "12345678", "Trunks", 5);
    }

    private static void seedAccount(String user, String pass, String charName, int clsId) {
        String key = user.toLowerCase(Locale.ROOT);
        if (ACCOUNTS.containsKey(key)) {
            PlayerAccount existing = ACCOUNTS.get(key);
            existing.syncSkillsWithConfig();
            existing.recalcStats(true);
            return;
        }
        PlayerAccount acc = new PlayerAccount();
        acc.username = user;
        acc.password = pass;
        acc.initCharacter(charName, clsId);
        ACCOUNTS.put(key, acc);
        acc.save();
    }

    public void save() {
        if (FeatureFlags.ENABLE_SERVER_ANTI_SPAM && PlayerSaveScheduler.isRunning()) PlayerSaveScheduler.markDirty(this);
        else saveImmediate();
    }
    public void saveNow() { PlayerSaveScheduler.saveNow(this); }
    public synchronized boolean saveImmediate() {
        if (this.isBoss || saveDir == null || username == null) return true;
        try {
            final Map<Integer, Integer> skillsSnap;
            synchronized (skills) { skillsSnap = new LinkedHashMap<>(skills); }
            ItemInst[] bodySnap = Arrays.copyOf(bodyItems, bodyItems.length), bagSnap = Arrays.copyOf(bagItems, bagItems.length), boxSnap = Arrays.copyOf(boxItems, boxItems.length);

            StringBuilder sb = new StringBuilder();
            sb.append("{\n");
            sb.append("  \"username\": ").append(q(username)).append(",\n");
            sb.append("  \"password\": ").append(q(password)).append(",\n");
            sb.append("  \"password2\": ").append(q(password2)).append(",\n");
            sb.append("  \"hasCharacter\": ").append(hasCharacter).append(",\n");
            sb.append("  \"playerId\": ").append(playerId).append(",\n");
            sb.append("  \"name\": ").append(q(name)).append(",\n  \"clanId\": ").append(clanId).append(",\n");
            sb.append("  \"classId\": ").append(classId).append(",\n");
            sb.append("  \"level\": ").append(level).append(",\n  \"bossKills\": ").append(bossKills).append(",\n");
            sb.append("  \"exp\": ").append(exp).append(",\n");
            sb.append("  \"skillPoints\": ").append(skillPoints).append(",\n");
            sb.append("  \"tiemNang\": ").append(tiemNang).append(",\n");
            sb.append("  \"statSystemV80\": ").append(statSystemV80).append(",\n");
            sb.append("  \"allocHpPts\": ").append(allocHpPts).append(",\n");
            sb.append("  \"allocKiPts\": ").append(allocKiPts).append(",\n");
            sb.append("  \"allocSdPts\": ").append(allocSdPts).append(",\n");
            sb.append("  \"allocDefPts\": ").append(allocDefPts).append(",\n");
            sb.append("  \"allocCritPts\": ").append(allocCritPts).append(",\n");
            sb.append("  \"nroHpg\": ").append(nroHpg).append(",\n");
            sb.append("  \"nroMpg\": ").append(nroMpg).append(",\n");
            sb.append("  \"nroDameg\": ").append(nroDameg).append(",\n");
            sb.append("  \"nroDefg\": ").append(nroDefg).append(",\n");
            sb.append("  \"nroCritg\": ").append(nroCritg).append(",\n");
            sb.append("  \"nroStatsInitialized\": ").append(nroStatsInitialized).append(",\n");
            sb.append("  \"gold\": ").append(gold).append(",\n");
            sb.append("  \"gem\": ").append(gem).append(",\n");
            sb.append("  \"mapId\": ").append(mapId).append(",\n");
            sb.append("  \"x\": ").append(x).append(",\n");
            sb.append("  \"y\": ").append(y).append(",\n");
            sb.append("  \"ssjLevel\": 0,\n");
            sb.append("  \"itemBuffRemMs\": {");
            long saveNow = System.currentTimeMillis();
            Map<Integer, Long> remSnapshot = new LinkedHashMap<>();
            if (this.conn != null && !this.itemBuffUntilMs.isEmpty()) {
                for (Map.Entry<Integer, Long> e : new LinkedHashMap<>(this.itemBuffUntilMs).entrySet()) {
                    long rem = e.getValue() - saveNow;
                    if (rem >= 500L) remSnapshot.put(e.getKey(), rem);
                }
            } else {
                for (Map.Entry<Integer, Long> e : new LinkedHashMap<>(this.savedItemBuffRemMs).entrySet()) {
                    if (e.getValue() != null && e.getValue() >= 500L) remSnapshot.put(e.getKey(), e.getValue());
                }
            }
            boolean firstBuff = true;
            for (Map.Entry<Integer, Long> e : remSnapshot.entrySet()) {
                if (!firstBuff) sb.append(", ");
                firstBuff = false;
                sb.append(q(String.valueOf(e.getKey()))).append(": ").append(e.getValue());
            }
            sb.append("},\n");
            long lvCapUnlockRemToSave = 0L;
            if (getEffectiveLevelCap() < 80) {
                lvCapUnlockRemToSave = (this.conn != null && this.levelCapUnlockUntilMs > 0L)
                    ? Math.max(0L, this.levelCapUnlockUntilMs - saveNow)
                    : Math.max(0L, this.savedLevelCapUnlockRemMs);
            }
            sb.append("  \"levelCap\": ").append(getEffectiveLevelCap()).append(",\n");
            sb.append("  \"levelCapUnlockRemMs\": ").append(lvCapUnlockRemToSave).append(",\n");
            sb.append("  \"mainQuestId\": ").append(mainQuestId).append(",\n");
            sb.append("  \"mainQuestStep\": ").append(mainQuestStep).append(",\n");
            sb.append("  \"mainQuestProgress\": ").append(mainQuestProgress).append(",\n");
            sb.append("  \"dailyQuestEpochDay\": ").append(dailyQuestEpochDay).append(",\n");
            sb.append("  \"dailyProgress\": ").append(Arrays.toString(dailyProgress)).append(",\n");
            sb.append("  \"dailyClaimed\": ").append(Arrays.toString(dailyClaimed)).append(",\n");
            sb.append("  \"skillShortcuts\": ").append(Arrays.toString(skillShortcuts)).append(",\n");
            sb.append("  \"itemShortcuts\": ").append(Arrays.toString(itemShortcuts)).append(",\n");
            sb.append("  \"selectedSkillId\": ").append(selectedSkillId).append(",\n");
            sb.append("  \"skills\": {");
            boolean first = true;
            for (Map.Entry<Integer, Integer> e : skillsSnap.entrySet()) {
                if (!first) sb.append(", ");
                first = false;
                sb.append(q(String.valueOf(e.getKey()))).append(": ").append(e.getValue());
            }
            sb.append("},\n");
            sb.append("  \"bodyItems\": ").append(itemsToJson(bodySnap)).append(",\n");
            sb.append("  \"bagItems\": ").append(itemsToJson(bagSnap)).append(",\n");
            sb.append("  \"boxItems\": ").append(itemsToJson(boxSnap)).append(",\n");
            sb.append("  \"settings\": {\n");
            sb.append("    \"autoRevive\": ").append(autoRevive).append(",\n");
            sb.append("    \"autoPickItem\": ").append(autoPickItem).append(",\n");
            sb.append("    \"autoUseApple\": ").append(autoUseApple).append(",\n");
            sb.append("    \"autoUseBean\": ").append(autoUseBean).append(",\n");
            sb.append("    \"autoBeanHpPct\": ").append(autoBeanHpPct).append(",\n");
            sb.append("    \"autoBeanMpPct\": ").append(autoBeanMpPct).append(",\n");
            sb.append("    \"petAutoBean\": ").append(petAutoBean).append(",\n");
            sb.append("    \"petBeanHpPct\": ").append(petBeanHpPct).append(",\n");
            sb.append("    \"petBeanMpPct\": ").append(petBeanMpPct).append(",\n");
            sb.append("    \"autoSkills\": ").append(Arrays.toString(autoSkills)).append(",\n");
            sb.append("    \"autoIgnorePlayers\": ").append(autoIgnorePlayers).append(",\n");
            sb.append("    \"lowGraphics\": ").append(lowGraphics).append(",\n");
            sb.append("    \"hideOtherPlayers\": ").append(hideOtherPlayers).append(",\n");
            sb.append("    \"autoAvoidBoss\": ").append(autoAvoidBoss).append(",\n");
            sb.append("    \"autoAttackMob\": ").append(autoAttackMob).append(",\n");
            sb.append("    \"autoAttackBoss\": ").append(autoAttackBoss).append(",\n");
            sb.append("    \"autoMobTemplateId\": ").append(autoMobTemplateId).append(",\n");
            sb.append("    \"keybinds\": [")
              .append(keyUp).append(",").append(keyDown).append(",").append(keyLeft).append(",").append(keyRight).append(",");
            for (int ks : keySkills) sb.append(ks).append(",");
            sb.append(keyBasicAttack).append(",").append(keyChangeTarget).append(",")
              .append(keyUseBean).append(",").append(keyAutoAttack).append(",").append(keyChat).append("]\n");
            sb.append("  },\n");
            sb.append("  \"pet\": ");
            if (pet == null || !pet.exists) {
                sb.append("null\n");
            } else {
                sb.append("{\n");
                sb.append("    \"exists\": true,\n");
                sb.append("    \"isElite\": ").append(pet.isElite).append(",\n");
                sb.append("    \"name\": ").append(q(pet.name)).append(",\n");
                sb.append("    \"classId\": ").append(pet.classId).append(",\n");
                sb.append("    \"level\": ").append(pet.level).append(",\n");
                sb.append("    \"exp\": ").append(pet.exp).append(",\n");
                sb.append("    \"tiemNang\": ").append(pet.tiemNang).append(",\n");
                sb.append("    \"statSystemV80\": true,\n");
                sb.append("    \"allocHpPts\": ").append(pet.allocHpPts).append(",\n");
                sb.append("    \"allocKiPts\": ").append(pet.allocKiPts).append(",\n");
                sb.append("    \"allocSdPts\": ").append(pet.allocSdPts).append(",\n");
                sb.append("    \"allocDefPts\": ").append(pet.allocDefPts).append(",\n");
                sb.append("    \"allocCritPts\": ").append(pet.allocCritPts).append(",\n");
                sb.append("    \"nroHpg\": ").append(pet.nroHpg).append(",\n");
                sb.append("    \"nroMpg\": ").append(pet.nroMpg).append(",\n");
                sb.append("    \"nroDameg\": ").append(pet.nroDameg).append(",\n");
                sb.append("    \"nroDefg\": ").append(pet.nroDefg).append(",\n");
                sb.append("    \"nroCritg\": ").append(pet.nroCritg).append(",\n");
                long fusionRemToSave = 0L;
                if (pet.status == 4 && pet.fusionType == 1) {
                    fusionRemToSave = (this.conn != null && pet.fusionUntilMs > 0L)
                        ? Math.max(0L, pet.fusionUntilMs - saveNow)
                        : Math.max(0L, pet.savedFusionRemMs);
                }
                long luongLongCdRemToSave = (this.conn != null && pet.luongLongCdUntilMs > 0L)
                    ? Math.max(0L, pet.luongLongCdUntilMs - saveNow)
                    : Math.max(0L, pet.savedLuongLongCdRemMs);
                sb.append("    \"status\": ").append(pet.status).append(",\n");
                sb.append("    \"fusionType\": ").append(pet.fusionType).append(",\n");
                sb.append("    \"fusionUntilMs\": ").append(pet.fusionUntilMs).append(",\n");
                sb.append("    \"fusionRemMs\": ").append(fusionRemToSave).append(",\n");
                sb.append("    \"luongLongCdRemMs\": ").append(luongLongCdRemToSave).append(",\n");
                sb.append("    \"bodyItems\": ").append(itemsToJson(Arrays.copyOf(pet.bodyItems, pet.bodyItems.length))).append(",\n");
                sb.append("    \"skillSlots\": [");
                for (int si = 0; si < pet.skillSlots.length; si++) {
                    if (si > 0) sb.append(",");
                    sb.append("[").append(pet.skillSlots[si][0]).append(",").append(pet.skillSlots[si][1]).append("]");
                }
                sb.append("]\n  }\n");
            }
            sb.append("}\n");
            Path out = saveDir.resolve(username.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_-]", "_") + ".json");
            PlayerSaveScheduler.writeAtomicUtf8(out, sb.toString());
            return true;
        } catch (Exception e) {
            e.printStackTrace();
            return false;
        }
    }

    private static void appendOptsJson(StringBuilder sb, String key, List<ItemOpt> list, boolean skipEmpty) {
        if (list == null || (skipEmpty && list.isEmpty())) { if (!skipEmpty) sb.append(",\"").append(key).append("\":[]"); return; }
        sb.append(",\"").append(key).append("\":[");
        boolean first = true;
        for (ItemOpt op : list) {
            if (op == null) continue;
            if (!first) sb.append(",");
            first = false;
            sb.append("[").append(op.id).append(",").append(op.param).append("]");
        }
        sb.append("]");
    }

    private static void appendItemIdsJson(StringBuilder sb, String key, List<ItemInst> list) {
        if (list == null || list.isEmpty()) return;
        sb.append(",\"").append(key).append("\":[");
        boolean first = true;
        for (ItemInst st : list) {
            if (st == null || st.templateId <= 0) continue;
            if (!first) sb.append(",");
            first = false;
            sb.append(st.templateId);
        }
        sb.append("]");
    }

    static String itemsToJson(ItemInst[] arr) {
        StringBuilder sb = new StringBuilder("[");
        for (int i = 0; i < arr.length; i++) {
            if (i > 0) sb.append(",");
            ItemInst it = arr[i];
            if (it == null) { sb.append("null"); continue; }
            sb.append("{\"id\":").append(it.templateId).append(",\"q\":").append(it.quantity);
            appendOptsJson(sb, "opts", it.options, false);
            appendOptsJson(sb, "base", it.baseOpts, true);
            appendItemIdsJson(sb, "stones", it.socketStones);
            appendItemIdsJson(sb, "souls", it.socketSouls);
            if (it.activeTrainingArmor) sb.append(",\"taActive\":true");
            if (it.locked) sb.append(",\"locked\":true");
            sb.append("}");
        }
        return sb.append("]").toString();
    }

    static PlayerAccount loadFromJson(Path p) {
        try {
            JsonValue r = new JsonReader().parse(Files.readString(p, StandardCharsets.UTF_8));
            PlayerAccount a = new PlayerAccount();
            a.username = r.getString("username", "");
            a.password = r.getString("password", "");
            a.password2 = r.getString("password2", "");
            a.hasCharacter = r.getBoolean("hasCharacter", false);
            a.playerId = r.getInt("playerId", NEXT_ID.incrementAndGet());
            a.name = r.getString("name", ""); a.clanId = Math.max(0, r.getInt("clanId", 0));
            a.classId = (byte) r.getInt("classId", 1);
            a.level = Math.max(1, Math.min(80, r.getInt("level", 1))); a.bossKills = Math.max(0, r.getInt("bossKills", 0));
            int inferredMinCap = a.level > 70 ? 80 : (a.level > 60 ? 70 : (a.level > 50 ? 60 : 50));
            a.levelCap = Math.max(inferredMinCap, r.getInt("levelCap", inferredMinCap));
            a.savedLevelCapUnlockRemMs = Math.max(0L, r.getLong("levelCapUnlockRemMs", 0L));
            a.exp = r.getLong("exp", 0L);
            a.skillPoints = r.getInt("skillPoints", 0);
            a.tiemNang = r.getLong("tiemNang", 0L);
            a.statSystemV80 = r.getBoolean("statSystemV80", false);
            a.allocHpPts = Math.max(0, r.getInt("allocHpPts", 0));
            a.allocKiPts = Math.max(0, r.getInt("allocKiPts", 0));
            a.allocSdPts = Math.max(0, r.getInt("allocSdPts", 0));
            a.allocDefPts = Math.max(0, r.getInt("allocDefPts", 0));
            a.allocCritPts = Math.max(0, r.getInt("allocCritPts", 0));
            a.nroHpg = r.getLong("nroHpg", 400L);
            a.nroMpg = r.getLong("nroMpg", 400L);
            a.nroDameg = r.getLong("nroDameg", 20L);
            a.nroDefg = r.getInt("nroDefg", 0);
            a.nroCritg = r.getInt("nroCritg", 1);
            a.nroStatsInitialized = r.getBoolean("nroStatsInitialized", false);
            a.gold = r.getLong("gold", 0L);
            a.gem = r.getLong("gem", 75L);
            a.mapId = r.getInt("mapId", WorldConfig.homeMapForClass(a.classId));
            a.x = r.getFloat("x", WorldConfig.homeSpawnXForClass(a.classId));
            a.y = r.getFloat("y", 555f);
            a.ssjLevel = 0; // Skill buffs (Biến hình, Huýt sáo, Khỉ, MobMe...) strictly clear when exiting game!
            JsonValue ibNode = r.get("itemBuffRemMs");
            if (ibNode != null) {
                for (JsonValue v = ibNode.child; v != null; v = v.next) {
                    try {
                        int iid = Integer.parseInt(v.name);
                        long rem = v.asLong();
                        if (rem >= 500L) a.savedItemBuffRemMs.put(iid, rem);
                    } catch (Exception ignored) {}
                }
            }
            a.mainQuestId = r.getInt("mainQuestId", 1);
            a.mainQuestStep = r.getInt("mainQuestStep", 1);
            a.mainQuestProgress = r.getInt("mainQuestProgress", 0);
            a.dailyQuestEpochDay = r.getLong("dailyQuestEpochDay", 0L);
            JsonValue dp = r.get("dailyProgress");
            if (dp != null) {
                int i = 0;
                for (JsonValue v = dp.child; v != null && i < a.dailyProgress.length; v = v.next, i++) a.dailyProgress[i] = v.asInt();
            }
            JsonValue dc = r.get("dailyClaimed");
            if (dc != null) {
                int i = 0;
                for (JsonValue v = dc.child; v != null && i < a.dailyClaimed.length; v = v.next, i++) a.dailyClaimed[i] = v.asBoolean();
            }
            JsonValue sc = r.get("skillShortcuts");
            if (sc != null) {
                int i = 0;
                for (JsonValue v = sc.child; v != null && i < a.skillShortcuts.length; v = v.next, i++) a.skillShortcuts[i] = v.asInt();
            }
            JsonValue isc = r.get("itemShortcuts");
            if (isc != null) {
                int i = 0;
                for (JsonValue v = isc.child; v != null && i < a.itemShortcuts.length; v = v.next, i++) a.itemShortcuts[i] = v.asInt();
            }
            a.selectedSkillId = r.getInt("selectedSkillId", 1);
            JsonValue sk = r.get("skills");
            if (sk != null) {
                for (JsonValue v = sk.child; v != null; v = v.next) a.skills.put(Integer.parseInt(v.name), v.asInt());
            }
            readItemsJson(r.get("bodyItems"), a.bodyItems);
            readItemsJson(r.get("bagItems"), a.bagItems);
            readItemsJson(r.get("boxItems"), a.boxItems);
            TrainingArmorManager.sanitizePlayerTrainingArmors(a);

            JsonValue stNode = r.get("settings");
            if (stNode != null) {
                a.autoRevive = stNode.getBoolean("autoRevive", false);
                a.autoPickItem = stNode.getBoolean("autoPickItem", false);
                a.autoUseApple = stNode.getBoolean("autoUseApple", false);
                a.autoUseBean = stNode.getBoolean("autoUseBean", false);
                a.autoBeanHpPct = (byte) stNode.getInt("autoBeanHpPct", 30);
                a.autoBeanMpPct = (byte) stNode.getInt("autoBeanMpPct", 30);
                a.petAutoBean = stNode.getBoolean("petAutoBean", false);
                a.petBeanHpPct = (byte) stNode.getInt("petBeanHpPct", 30);
                a.petBeanMpPct = (byte) stNode.getInt("petBeanMpPct", 30);
                JsonValue asArr = stNode.get("autoSkills");
                if (asArr != null) {
                    int i = 0;
                    for (JsonValue v = asArr.child; v != null && i < a.autoSkills.length; v = v.next, i++) {
                        a.autoSkills[i] = v.asBoolean();
                    }
                }
                a.autoIgnorePlayers = stNode.getBoolean("autoIgnorePlayers", true);
                a.lowGraphics = stNode.getBoolean("lowGraphics", false);
                a.hideOtherPlayers = stNode.getBoolean("hideOtherPlayers", false);
                a.autoAvoidBoss = stNode.getBoolean("autoAvoidBoss", false);
                a.autoAttackMob = stNode.getBoolean("autoAttackMob", true);
                a.autoAttackBoss = stNode.getBoolean("autoAttackBoss", true);
                a.autoMobTemplateId = stNode.getInt("autoMobTemplateId", -1);
                JsonValue kb = stNode.get("keybinds");
                if (kb != null && kb.size >= 16) {
                    a.keyUp = kb.get(0).asInt();
                    a.keyDown = kb.get(1).asInt();
                    a.keyLeft = kb.get(2).asInt();
                    a.keyRight = kb.get(3).asInt();
                    for (int i = 0; i < 7; i++) a.keySkills[i] = kb.get(4 + i).asInt();
                    a.keyBasicAttack = kb.get(11).asInt();
                    a.keyChangeTarget = kb.get(12).asInt();
                    a.keyUseBean = kb.get(13).asInt();
                    a.keyAutoAttack = kb.get(14).asInt();
                    a.keyChat = kb.get(15).asInt();
                }
            }

            JsonValue petNode = r.get("pet");
            if (petNode != null && !petNode.isNull() && petNode.getBoolean("exists", false)) {
                a.pet.exists = true;
                a.pet.isElite = petNode.getBoolean("isElite", false);
                a.pet.name = petNode.getString("name", a.pet.isElite ? "Đệ tử Ưu Tú" : "Đệ tử");
                a.pet.classId = (byte) petNode.getInt("classId", 1);
                a.pet.level = Math.max(1, Math.min(80, petNode.getInt("level", 1)));
                a.pet.exp = Math.max(0L, petNode.getLong("exp", 0L));
                a.pet.tiemNang = Math.max(0L, petNode.getLong("tiemNang", 0L));
                a.pet.statSystemV80 = petNode.getBoolean("statSystemV80", false);
                a.pet.allocHpPts = Math.max(0, petNode.getInt("allocHpPts", 0));
                a.pet.allocKiPts = Math.max(0, petNode.getInt("allocKiPts", 0));
                a.pet.allocSdPts = Math.max(0, petNode.getInt("allocSdPts", 0));
                a.pet.allocDefPts = Math.max(0, petNode.getInt("allocDefPts", 0));
                a.pet.allocCritPts = Math.max(0, petNode.getInt("allocCritPts", 0));
                a.pet.nroHpg = Math.max(400L, petNode.getLong("nroHpg", 400L));
                a.pet.nroMpg = Math.max(400L, petNode.getLong("nroMpg", 400L));
                a.pet.nroDameg = Math.max(20L, petNode.getLong("nroDameg", 20L));
                a.pet.nroDefg = Math.max(0, petNode.getInt("nroDefg", 0));
                a.pet.nroCritg = Math.max(0, petNode.getInt("nroCritg", 1));
                a.pet.status = (byte) Math.max(0, Math.min(4, petNode.getInt("status", 0)));
                a.pet.fusionType = (byte) petNode.getInt("fusionType", 0);
                a.pet.fusionUntilMs = petNode.getLong("fusionUntilMs", 0L);
                a.pet.savedFusionRemMs = Math.max(0L, petNode.getLong("fusionRemMs", 0L));
                a.pet.savedLuongLongCdRemMs = Math.max(0L, petNode.getLong("luongLongCdRemMs", 0L));
                if (a.pet.status == 4 && a.pet.fusionType == 1) {
                    if (a.pet.savedFusionRemMs <= 0L && a.pet.fusionUntilMs > System.currentTimeMillis()) {
                        a.pet.savedFusionRemMs = a.pet.fusionUntilMs - System.currentTimeMillis();
                    }
                    if (a.pet.savedFusionRemMs < 500L) {
                        a.pet.status = 0;
                        a.pet.fusionType = 0;
                        a.pet.fusionUntilMs = 0L;
                        a.pet.savedFusionRemMs = 0L;
                    }
                }
                readItemsJson(petNode.get("bodyItems"), a.pet.bodyItems);
                JsonValue ss = petNode.get("skillSlots");
                if (ss != null) {
                    int si = 0;
                    for (JsonValue sv = ss.child; sv != null && si < a.pet.skillSlots.length; sv = sv.next, si++) {
                        if (sv.size >= 2) {
                            a.pet.skillSlots[si][0] = sv.get(0).asInt();
                            a.pet.skillSlots[si][1] = sv.get(1).asInt();
                        }
                    }
                }
                PetManager.sanitizeAndReconcileLoadedPet(a);
                recalcInlinePetStats(a.pet);
                a.pet.hp = a.pet.maxHp;
                a.pet.mp = a.pet.maxMp;
            }

            if (a.hasCharacter) {
                a.syncSkillsWithConfig();
                a.recalcStats(true);
            }
            return a;
        } catch (Exception e) {
            return null;
        }
    }

    static void readItemsJson(JsonValue arr, ItemInst[] into) {
        if (arr == null) return;
        int i = 0;
        for (JsonValue v = arr.child; v != null && i < into.length; v = v.next, i++) {
            if (v.isNull()) into[i] = null;
            else {
                ItemInst it = new ItemInst(v.getInt("id", -1), v.getInt("q", 1));
                JsonValue opts = v.get("opts");
                if (opts != null) for (JsonValue o = opts.child; o != null; o = o.next) if (o.size >= 2) it.options.add(new ItemOpt(o.get(0).asInt(), o.get(1).asInt()));
                JsonValue base = v.get("base");
                if (base != null) for (JsonValue b = base.child; b != null; b = b.next) if (b.size >= 2) it.baseOpts.add(new ItemOpt(b.get(0).asInt(), b.get(1).asInt()));
                JsonValue stones = v.get("stones");
                if (stones != null) for (JsonValue st = stones.child; st != null; st = st.next) if (st.asInt() > 0) it.socketStones.add(new ItemInst(st.asInt(), 1));
                JsonValue souls = v.get("souls");
                if (souls != null) for (JsonValue sl = souls.child; sl != null; sl = sl.next) if (sl.asInt() > 0) it.socketSouls.add(new ItemInst(sl.asInt(), 1));
                it.activeTrainingArmor = v.getBoolean("taActive", false) && TrainingArmorManager.isTrainingArmorId(it.templateId);
                it.locked = v.getBoolean("locked", false);
                ForgeSystem.repairLegacyForgedOptions(it);
                ExtendedEquipManager.normalizeLegacyEquipStats(it); TitleWingEquipManager.normalizeLoadedItem(it);
                if (it.templateId > 0) into[i] = it;
            }
        }
    }

    static String q(String s) {
        if (s == null) return "\"\"";
        StringBuilder b = new StringBuilder(s.length() + 4).append('"');
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '\\' || c == '"') b.append('\\').append(c);
            else if (c == '\n') b.append("\\n"); else if (c == '\r') b.append("\\r"); else if (c == '\t') b.append("\\t");
            else b.append(c < 0x20 ? ' ' : c);
        }
        return b.append('"').toString();
    }
}
