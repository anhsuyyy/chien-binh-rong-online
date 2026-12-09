package tlr.server;

import com.esotericsoftware.kryonet.Connection;

import java.text.Normalizer;
import java.util.*;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Authentic NRO × TLR Disciple (Đệ tử thường & Đệ tử Ưu Tú) System:
 *  - Normal Disciple (Đệ tử thường): Granted directly on defeating Super Broly (or using #338 Đệ tử),
 *    rolls random planet {Trái Đất (4), Namếc (3), Xayda (1)}, spawns immediately in zone and chats:
 *    "<MasterName>, xin hãy nhận con làm đồ đệ!" — Fusion adds +100% of Pet stats to Master.
 *  - Elite Disciple (Đệ tử Ưu Tú): Dropped as tradeable item #337 (or #466) from Broly Vampa Phase 3;
 *    requires existing Disciple at Level >= 10, rolls random planet with higher base growth, and
 *    Fusion adds +120% of Pet stats to Master!
 *  - Native Client UI integration:
 *      * cmd=99: 14 Pet equipment slots (afz.e), equip via cmd=41 sub=12, unequip via cmd=41 sub=13.
 *      * cmd=100 sub=0..4: Pet full info (afz.d), status (0=Đi theo, 1=Tấn công, 2=Bảo vệ, 3=Về nhà, 4=Hợp thể),
 *        4 progressive NRO skill slots (Lv.1 / Lv.10 / Lv.25 / Lv.40) + skill unlock/reroll & upgrade,
 *        and native Fusion VFX (Lưỡng Long Nhất Thể 10m & Bông tai Potara #374).
 *      * World chibi entity: playerId = -master.playerId, wire name = "#" + pet.name (renders at 0.6f chibi scale).
 */
public final class PetManager {
    private static final byte[] PLANET_CLASS_POOL = new byte[]{4, 3, 1}; // 4=Trái Đất, 3=Namếc, 1=Xayda

    private static final int[] SLOT0_MELEE_POOL = new int[]{1, 38, 39};          // Lv.1: Dragon, Demon, Galick (equal 1/3)
    private static final int[] SLOT1_BEAM_POOL  = new int[]{33, 34, 35};         // Lv.10: Kamejoko, Masenko, Antomic (equal 1/3)
    private static final int[] SLOT2_SPEC_POOL  = new int[]{37, 3, 44};          // Lv.25: Tái tạo NL, Thái Dương Hạ San, Liên hoàn (equal 1/3)
    private static final int[] SLOT3_ULT_POOL   = new int[]{7, 43, 16};          // Lv.40: Biến khỉ, Đẻ trứng, Khiên NL (equal 1/3)

    /** Strictly the 6 approved Pet equipment storage indices: 0=Áo, 1=Quần, 2=Găng, 3=Giày, 4=Cải trang, 6=Ván bay/Thú cưỡi! */
    private static final int[] PET_STORAGE_SLOTS = new int[]{0, 1, 2, 3, 4, 6};

    // Disciple Combat & Fast-Teleport Range Constants:
    private static final float NRO_ARANGE_ATT_SKILL1 = 62.0f;
    private static final float NRO_SKILL1_RANGE_X    = 60.0f;
    private static final float NRO_SKILL1_RANGE_Y    = 58.0f;
    private static final float NRO_SKILL2_RANGE      = 500.0f;  // Tầm Chưởng 500px đồng bộ Sư phụ & Đệ tử!
    private static final float BEAM_STANDOFF_GAP_X   = 260.0f;  // Cự ly dịch chuyển đứng bắn Chưởng tầm xa (không áp sát đấm!)
    private static final float PROTECT_SCAN_RADIUS   = 300.0f;  // Bảo vệ: đánh mọi mục tiêu quanh sư phụ 300px
    private static final float PROTECT_LEASH_COMBAT  = 335.0f;  // Bán kính cơ động tối đa khi Bảo vệ
    private static final float ATTACK_SCAN_RADIUS    = 1000.0f; // Tấn công: đánh hết quái/mục tiêu trong tầm 1000px
    private static final float ATTACK_LEASH_COMBAT   = 1080.0f; // Dây xích tối đa quanh sư phụ khi Tấn công
    private static final long  PET_TELEPORT_CD_MS    = 850L;    // Dịch chuyển tức thời nhanh đến quái trong tầm!
    public static final long FIXED_PET_BEAM_CD_MS    = 1000L;   // 1.0s fixed CD for #33 Kamejoko, #34 Masenko, #35 Antomic!

    public static final long LUONG_LONG_DURATION_MS = 10L * 60_000L; // 10 minutes duration & 10 minutes cooldown after unfusing!
    public static final int REROLL_SKILL_GEM_COST = 50;

    private PetManager() {}

    public static String planetName(byte classId) {
        if (classId == 4 || classId == 5) return "Trái Đất";
        if (classId == 3) return "Namếc";
        return "Xayda";
    }

    public static String getPetSpeciesName(PlayerAccount.PetData pet) {
        if (pet == null) return "Uub";
        if (pet.isElite) {
            if (pet.classId == 4 || pet.classId == 5) return "Pan";
            if (pet.classId == 3) return "Seeker";
            return "Kyabe";
        } else {
            if (pet.classId == 4 || pet.classId == 5) return "Uub";
            if (pet.classId == 3) return "Kagyu";
            return "Tarble";
        }
    }

    private static byte rollRandomPlanet() {
        return PLANET_CLASS_POOL[ThreadLocalRandom.current().nextInt(PLANET_CLASS_POOL.length)];
    }

    private static int defaultMeleeForPlanet(byte classId) {
        if (classId == 4 || classId == 5) return 1;
        if (classId == 3) return 38;
        return 39;
    }

    /**
     * Strictly equal 1/3 (uniform) probability across every candidate in pool,
     * while guaranteeing a different skill from excludeId when rerolling!
     */
    private static int rollSkillFromPool(int[] pool, int excludeId) {
        if (pool.length <= 1) return pool[0];
        if (excludeId > 0) {
            int countValid = 0;
            for (int c : pool) {
                if (c != excludeId) countValid++;
            }
            if (countValid > 0) {
                int pickIdx = ThreadLocalRandom.current().nextInt(countValid);
                for (int c : pool) {
                    if (c != excludeId && pickIdx-- == 0) return c;
                }
            }
        }
        return pool[ThreadLocalRandom.current().nextInt(pool.length)];
    }

    private static boolean containsSkill(int[] pool, int sid) {
        for (int c : pool) {
            if (c == sid) return true;
        }
        return false;
    }

    /**
     * Permanently fixed Disciple HUD portrait (118100..118600 crisp 123x123 white-circle avatars).
     * NEVER switches to Goku (100200) even when transformed into Monkey (#7 Hóa Khỉ) or wearing armor/costume!
     */
    public static int getPetAvatarIconId(PlayerAccount.PetData pet) {
        if (pet == null) return 118100;
        if (pet.isElite) {
            if (pet.classId == 4 || pet.classId == 5) return 118400; // Pan (#184 - Trái Đất Ưu Tú)
            if (pet.classId == 3) return 118600;                     // Seeker (#186 - Namếc Ưu Tú)
            return 118500;                                           // Kyabe (#185 - Xayda Ưu Tú)
        } else {
            if (pet.classId == 4 || pet.classId == 5) return 118100; // Uub (#181 - Trái Đất)
            if (pet.classId == 3) return 118200;                     // Kagyu (#182 - Namếc)
            return 118300;                                           // Tarble (#183 - Xayda)
        }
    }

    /**
     * Exact native Tinh Linh Rồng Disciple charDataId (#181..#186 from version_character):
     *  - Normal: Uub (#181, Trái Đất), Kagyu (#182, Namếc), Tarble (#183, Xayda)
     *  - Elite:  Pan (#184, Trái Đất), Kyabe (#185, Xayda), Seeker (#186, Namếc)
     *  - Only changes world body when Monkey (#7 -> charDataId 1) or wearing a full Cải trang (slot 4)!
     *  - Wearing Áo/Quần/Găng/Giày (slots 0..3) NEVER turns the Disciple into adult Goku/Gohan/Piccolo/Vegeta!
     */
    public static int getPetCharDataId(PlayerAccount.PetData pet) {
        if (pet == null) return 181;
        if (pet.isMonkey) return 1;
        int costumeId = (pet.bodyItems.length > 4 && pet.bodyItems[4] != null) ? pet.bodyItems[4].templateId : -1;
        if (costumeId > 0) {
            int mapped = WorldConfig.mapCostumeToCharData(costumeId);
            if (mapped > 0 && DataMain.VALID_CHAR_ANIMS.contains(mapped)) {
                return mapped;
            }
        }
        int nativePetCharId;
        if (pet.isElite) {
            if (pet.classId == 4 || pet.classId == 5) nativePetCharId = 184; // Pan (15026..15084)
            else if (pet.classId == 3) nativePetCharId = 186;                // Seeker (15144..15202)
            else nativePetCharId = 185;                                      // Kyabe (15085..15143)
        } else {
            if (pet.classId == 4 || pet.classId == 5) nativePetCharId = 181; // Uub (14849..14907)
            else if (pet.classId == 3) nativePetCharId = 182;                // Kagyu (14908..14966)
            else nativePetCharId = 183;                                      // Tarble (14967..15025)
        }
        return DataMain.VALID_CHAR_ANIMS.contains(nativePetCharId) ? nativePetCharId : 181;
    }

    /** Auto-unlocks progressive NRO Pet skill slots at Lv.1 / Lv.10 / Lv.25 / Lv.40 (strictly equal 1/3 probabilities) and migrates legacy IDs. */
    public static boolean checkAutoUnlockSkillMilestones(PlayerAccount.PetData pet) {
        if (pet == null || !pet.exists) return false;
        boolean changed = false;
        if (pet.skillSlots[0][0] <= 0 || !containsSkill(SLOT0_MELEE_POOL, pet.skillSlots[0][0])) {
            pet.skillSlots[0][0] = defaultMeleeForPlanet(pet.classId);
            pet.skillSlots[0][1] = Math.max(1, pet.skillSlots[0][1]);
            changed = true;
        }
        if (pet.skillSlots[1][0] > 0 && !containsSkill(SLOT1_BEAM_POOL, pet.skillSlots[1][0])) {
            pet.skillSlots[1][0] = rollSkillFromPool(SLOT1_BEAM_POOL, -1);
            changed = true;
        } else if (pet.level >= 10 && pet.skillSlots[1][0] <= 0) {
            pet.skillSlots[1][0] = rollSkillFromPool(SLOT1_BEAM_POOL, -1);
            pet.skillSlots[1][1] = 1;
            changed = true;
        }
        // Migrate legacy Slot 2 (#40 Kaioken -> #44 Liên hoàn) & unlock at Lv.25 from {37, 3, 44}
        if (pet.skillSlots[2][0] > 0 && !containsSkill(SLOT2_SPEC_POOL, pet.skillSlots[2][0])) {
            pet.skillSlots[2][0] = (pet.skillSlots[2][0] == 40) ? 44 : rollSkillFromPool(SLOT2_SPEC_POOL, -1);
            pet.skillSlots[2][1] = Math.max(1, pet.skillSlots[2][1]);
            changed = true;
        } else if (pet.level >= 25 && pet.skillSlots[2][0] <= 0) {
            pet.skillSlots[2][0] = rollSkillFromPool(SLOT2_SPEC_POOL, -1);
            pet.skillSlots[2][1] = 1;
            changed = true;
        }
        // Migrate legacy Slot 3 (#46 Huýt sáo -> random {7, 43, 16}) & unlock at Lv.40 from {7, 43, 16}
        if (pet.skillSlots[3][0] > 0 && !containsSkill(SLOT3_ULT_POOL, pet.skillSlots[3][0])) {
            pet.skillSlots[3][0] = rollSkillFromPool(SLOT3_ULT_POOL, -1);
            pet.skillSlots[3][1] = Math.max(1, pet.skillSlots[3][1]);
            changed = true;
        } else if (pet.level >= 40 && pet.skillSlots[3][0] <= 0) {
            pet.skillSlots[3][0] = rollSkillFromPool(SLOT3_ULT_POOL, -1);
            pet.skillSlots[3][1] = 1;
            changed = true;
        }
        return changed;
    }

    public static PlayerAccount buildPetAccountView(PlayerAccount master, boolean forWorldActor) {
        PlayerAccount.PetData pet = master.pet;
        PlayerAccount.recalcInlinePetStats(pet);
        checkAutoUnlockSkillMilestones(pet);

        PlayerAccount v = new PlayerAccount();
        v.playerId = -Math.abs(master.playerId);
        String cleanName = (pet.name != null && !pet.name.trim().isEmpty())
            ? pet.name.trim().replace("#", "")
            : (pet.isElite ? ("Đệ tử " + getPetSpeciesName(pet)) : ("Đệ tử " + getPetSpeciesName(pet)));
        v.name = forWorldActor ? ("#" + cleanName) : cleanName;
        v.subtitleName = (pet.isElite ? "Đệ tử Ưu Tú " : "Đệ tử ")
            + getPetSpeciesName(pet) + " · " + planetName(pet.classId)
            + (pet.isElite ? " (+120% HT)" : " (+100% HT)");
        v.classId = (pet.classId >= 1 && pet.classId <= 5) ? pet.classId : 1;
        v.bossCharDataId = getPetCharDataId(pet);
        v.bossAvatarIconId = getPetAvatarIconId(pet);
        System.arraycopy(pet.bodyItems, 0, v.bodyItems, 0, Math.min(pet.bodyItems.length, v.bodyItems.length));

        v.level = Math.max(1, Math.min(80, pet.level));
        v.exp = Math.max(0L, pet.exp);
        v.tiemNang = Math.max(0L, pet.tiemNang);
        v.allocHpPts = Math.max(0, pet.allocHpPts);
        v.allocKiPts = Math.max(0, pet.allocKiPts);
        v.allocSdPts = Math.max(0, pet.allocSdPts);
        v.allocCritPts = Math.max(0, pet.allocCritPts);
        v.statSystemV80 = true;
        v.nroHpg = Math.max(400L, pet.nroHpg);
        v.nroMpg = Math.max(400L, pet.nroMpg);
        v.nroDameg = Math.max(20L, pet.nroDameg);
        v.nroDefg = Math.max(0, pet.nroDefg);
        v.nroCritg = Math.max(0, pet.nroCritg);
        v.nroStatsInitialized = true;

        v.hp = Math.max(0L, Math.min(pet.hp, pet.maxHp));
        v.maxHp = Math.max(400L, pet.maxHp);
        v.mp = Math.max(0L, Math.min(pet.mp, pet.maxMp));
        v.maxMp = Math.max(400L, pet.maxMp);
        v.attack = Math.max(20L, pet.attack);
        v.defense = Math.max(0L, pet.defense);
        v.crit = pet.crit;              // 0.1% tenths
        v.critDmgPct = pet.critDmgPct;  // 0.1% tenths
        v.hpRegen = Math.max(20L, v.maxHp / 40L);
        v.mpRegen = Math.max(20L, v.maxMp / 30L);
        v.bonusExpPct = pet.bonusExpPct;
        v.bonusGoldPct = pet.bonusGoldPct;
        v.bonusExpGoldPct = pet.bonusExpGoldPct;
        v.leechHpPct = pet.leechHpPct;
        v.leechKiPct = pet.leechKiPct;
        v.reflectPct = pet.reflectPct;
        v.dodgePct = pet.dodgePct;
        v.pierceMeleePct = pet.pierceMeleePct;
        v.pierceKiPct = pet.pierceKiPct;
        v.regen30sHpPct = pet.regen30sHpPct;
        v.regen30sKiPct = pet.regen30sKiPct;
        v.stamina = Math.max(0, pet.stamina);
        v.maxStamina = Math.max(100, pet.maxStamina);
        v.moveSpeed = master.moveSpeed;
        v.flySpeed = master.flySpeed;
        v.x = pet.x != 0f ? pet.x : (master.x - 54f);
        v.y = pet.y != 0f ? pet.y : master.y;
        v.isFlying = pet.isFlying;
        v.isMonkey = pet.isMonkey;
        v.ssjLevel = 0; // Keep crisp 0 permanent aura unless casting!
        v.pkType = 0;

        v.skills.clear();
        int firstSkill = 1;
        for (int i = 0; i < pet.skillSlots.length; i++) {
            int sid = pet.skillSlots[i][0];
            int slv = Math.max(1, pet.skillSlots[i][1]);
            if (sid > 0 && DataMain.SKILLS.containsKey(sid)) {
                if (v.skills.isEmpty()) firstSkill = sid;
                v.skills.put(sid, slv);
            }
        }
        if (v.skills.isEmpty()) {
            int defSid = defaultMeleeForPlanet(v.classId);
            v.skills.put(defSid, 1);
            firstSkill = defSid;
        }
        v.selectedSkillId = firstSkill;
        return v;
    }

    public static boolean isPetVisibleInWorld(PlayerAccount master) {
        return master != null
            && master.pet != null
            && master.pet.exists
            && master.pet.status >= 0
            && master.pet.status <= 2; // 0=Đi theo, 1=Tấn công, 2=Bảo vệ
    }

    /** Sends cmd=100 sub=0 only (lightweight live EXP / Stamina / Stat refresh for PetInfo & Pet character card). */
    public static void sendPetStatsOnly(Connection conn, PlayerAccount master) {
        if (conn == null || !conn.isConnected() || master == null || master.pet == null || !master.pet.exists) {
            return;
        }
        master.pet.lastInfoSyncMs = System.currentTimeMillis();
        PlayerAccount view = buildPetAccountView(master, false);
        PacketWriter.send(conn, 100, out -> {
            out.writeByte(0);
            PacketWriter.writePlayerDataDivery(out, view, true, (byte) 0);
        });
    }

    /** Sends cmd=99 (6 Pet equipment slots) + cmd=100 sub=0..3 (Pet full info, passives, status, skill guide) to Master. */
    public static void sendPetFullInfo(Connection conn, PlayerAccount master) {
        if (conn == null || !conn.isConnected() || master == null || master.pet == null || !master.pet.exists) {
            return;
        }
        PlayerAccount.PetData pet = master.pet;
        pet.lastInfoSyncMs = System.currentTimeMillis();
        PlayerAccount view = buildPetAccountView(master, false);

        // 1. cmd=99: Strictly 6 Pet equipment slots (0=Áo, 1=Quần, 2=Găng, 3=Giày, 4=Cải trang, 5->bodyItems[6]=Ván bay)
        PacketWriter.send(conn, 99, out -> {
            out.writeInt(PET_STORAGE_SLOTS.length);
            for (int sIdx : PET_STORAGE_SLOTS) {
                PlayerAccount.ItemInst it = (sIdx >= 0 && sIdx < pet.bodyItems.length) ? pet.bodyItems[sIdx] : null;
                PacketWriter.writeItem(out, it);
            }
        });

        // 2. cmd=100 sub=0: Pet stats & learned skills (ady.aa case 0 -> afz.d)
        PacketWriter.send(conn, 100, out -> {
            out.writeByte(0);
            PacketWriter.writePlayerDataDivery(out, view, true, (byte) 0);
        });

        // 3. cmd=100 sub=1: Passive traits (empty array keeps UI clean)
        PacketWriter.send(conn, 100, out -> {
            out.writeByte(1);
            out.writeByte(0);
        });

        // 4. cmd=100 sub=2: Current status (0..4)
        PacketWriter.send(conn, 100, out -> {
            out.writeByte(2);
            out.writeByte(pet.status);
        });

        // 5. cmd=100 sub=3: Skill guide & '+' button ("Mở kỹ năng" / Đổi kỹ năng ngẫu nhiên)
        String guide = buildSkillUnlockGuide(pet);
        PacketWriter.send(conn, 100, out -> {
            out.writeByte(3);
            out.writeBoolean(true);
            out.writeUTF(guide);
        });
    }

    private static String buildSkillUnlockGuide(PlayerAccount.PetData pet) {
        String nextMilestone;
        if (pet.skillSlots[1][0] <= 0) {
            nextMilestone = "[#fff600]Ô Kỹ Năng 2 (Tự mở ở Cấp 10):[reset] Kamejoko / Masenko / Antomic (tỉ lệ đều 1/3, CD 1.0s)";
        } else if (pet.skillSlots[2][0] <= 0) {
            nextMilestone = "[#fff600]Ô Kỹ Năng 3 (Tự mở ở Cấp 25):[reset] Tái tạo NL / Thái Dương Hạ San / Liên hoàn (tỉ lệ đều 1/3)";
        } else if (pet.skillSlots[3][0] <= 0) {
            nextMilestone = "[#fff600]Ô Kỹ Năng 4 (Tự mở ở Cấp 40):[reset] Biến khỉ / Đẻ trứng / Khiên NL (tỉ lệ đều 1/3)";
        } else {
            nextMilestone = "[#85ff4d]Đã mở đủ 4 Ô Kỹ Năng của Đệ tử![reset]";
        }
        return "[#ffd166]" + (pet.isElite ? "Đệ tử Ưu Tú " : "Đệ tử ") + getPetSpeciesName(pet) + " (" + planetName(pet.classId) + ")[reset]\n"
            + nextMilestone + "\n"
            + "- Bấm [#85ff4d]Đổi kỹ năng[reset] (" + REROLL_SKILL_GEM_COST + " Ngọc) để mở sớm ô tiếp theo hoặc quay đổi tỉ lệ đều ở ô cao nhất đang mở!";
    }

    public static void spawnPetInZone(GameWorld.ZoneInstance z, PlayerAccount master) {
        if (z == null || !isPetVisibleInWorld(master)) return;
        PlayerAccount.PetData pet = master.pet;
        if (pet.hp <= 0L && pet.reviveAtMs > System.currentTimeMillis()) {
            return; // Waiting for 30s auto-revive or Master eating Senzu Bean!
        }
        // Always purge any stale world actor with petId BEFORE spawning so Client never accumulates duplicate tombstones!
        despawnPetFromZone(z, master, (byte) 0);
        DataMain.MapDef md = DataMain.MAPS.get(z.mapId);
        float px = Math.max(80f, Math.min((md != null ? md.pixelW : 2000) - 80f, master.x - 54f));
        float gy = md != null ? (md.findSurfaceBelow(px, master.y + 60f) + 68f) : master.y;
        pet.x = px;
        pet.y = gy;
        pet.isFlying = false;
        pet.blindUntilMs = 0L;
        pet.clientStunLocked = false;
        pet.meleeContactTargetKey = 0;
        pet.lastTargetMobId = 0;
        pet.revengeTargetActorId = 0;
        pet.revengeUntilMs = 0L;
        if (pet.hp <= 0L) {
            pet.hp = pet.maxHp;
            pet.mp = pet.maxMp;
            pet.reviveAtMs = 0L;
        }
        PlayerAccount actorView = buildPetAccountView(master, true);
        if (master.conn != null && master.conn.isConnected()) {
            PacketWriter.send(master.conn, 25, out -> PacketWriter.writePlayerDataDivery(out, actorView, true, (byte) 0));
        }
        z.broadcastExcept(master.playerId, 25, out -> PacketWriter.writePlayerDataDivery(out, actorView, false, (byte) 0));
        syncPetHpMpToZone(z, master);
        sendPetStatsOnly(master.conn, master);
    }

    public static void despawnPetFromZone(GameWorld.ZoneInstance z, PlayerAccount master, byte exitType) {
        if (z == null || master == null) return;
        final int petActorId = -Math.abs(master.playerId);
        z.broadcast(51, out -> {
            out.writeInt(petActorId);
            out.writeByte(exitType);
        });
    }

    public static void sendExistingPetsToJoiningPlayer(Connection conn, GameWorld.ZoneInstance z, PlayerAccount joiner) {
        if (conn == null || z == null) return;
        for (PlayerAccount other : z.players) {
            if (joiner != null && other.playerId == joiner.playerId) continue;
            if (isPetVisibleInWorld(other)) {
                PlayerAccount actorView = buildPetAccountView(other, true);
                PacketWriter.send(conn, 25, out -> PacketWriter.writePlayerDataDivery(out, actorView, false, (byte) 0));
                PacketWriter.send(conn, 52, out -> {
                    out.writeByte(3);
                    out.writeInt(actorView.playerId);
                    out.writeLong(Math.max(0L, actorView.hp));
                    out.writeLong(Math.max(1L, actorView.maxHp));
                    out.writeLong(Math.max(0L, actorView.mp));
                    out.writeLong(Math.max(1L, actorView.maxMp));
                });
            }
        }
    }

    public static void syncPetHpMpToZone(GameWorld.ZoneInstance z, PlayerAccount master) {
        if (z == null || !isPetVisibleInWorld(master)) return;
        final int petId = -Math.abs(master.playerId);
        final PlayerAccount.PetData pet = master.pet;
        z.broadcast(52, out -> {
            out.writeByte(3);
            out.writeInt(petId);
            out.writeLong(Math.max(0L, pet.hp));
            out.writeLong(Math.max(1L, pet.maxHp));
            out.writeLong(Math.max(0L, pet.mp));
            out.writeLong(Math.max(1L, pet.maxMp));
        });
    }

    public static void broadcastPetAppearanceInZone(GameWorld.ZoneInstance z, PlayerAccount master) {
        if (z == null || !isPetVisibleInWorld(master)) return;
        PlayerAccount actorView = buildPetAccountView(master, true);
        if (master.conn != null && master.conn.isConnected()) {
            PacketWriter.send(master.conn, 52, out -> {
                out.writeByte(1);
                PacketWriter.writePlayerDataDivery(out, actorView, true, (byte) 0);
            });
        }
        z.broadcastExcept(master.playerId, 52, out -> {
            out.writeByte(1);
            PacketWriter.writePlayerDataDivery(out, actorView, false, (byte) 0);
        });
        z.broadcast(65, out -> {
            out.writeInt(actorView.playerId);
            out.writeInt(actorView.getCharDataId());
        });
        syncPetHpMpToZone(z, master);
    }

    public static void broadcastPetChat(GameWorld.ZoneInstance z, PlayerAccount master, String text) {
        if (z == null || master == null || text == null || text.isEmpty()) return;
        final int petId = -Math.abs(master.playerId);
        z.broadcast(5, out -> {
            out.writeByte(0);
            out.writeInt(petId);
            out.writeUTF(text);
        });
    }

    private static String stripColorTagsAndPrefix(String raw) {
        if (raw == null) return "";
        String s = raw.replaceAll("\\[[^\\]]*\\]", "").trim();
        while (s.startsWith("#")) {
            s = s.substring(1).trim();
        }
        return s;
    }

    /**
     * Triggered whenever Master is attacked by a real Player or a Character Boss:
     *  - Only activates while Disciple is alive & in Tấn công (status == 1) or Bảo vệ (status == 2).
     *  - Shouts "Ngươi làm ta nổi giận rồi, <tên>" and locks onto that attacker as #1 priority target,
     *    abandoning all normal mobs while the attacker remains within 1000px (Tấn công) or 300px (Bảo vệ)!
     */
    public static void onMasterAttackedByActor(GameWorld.ZoneInstance z, PlayerAccount master,
                                               int attackerActorId, String attackerName, long now) {
        if (z == null || master == null || master.hp <= 0L || attackerActorId <= 0 || attackerActorId == master.playerId) {
            return;
        }
        if (!isPetVisibleInWorld(master)) return;
        PlayerAccount.PetData pet = master.pet;
        if (pet == null || pet.hp <= 0L || (pet.status != 1 && pet.status != 2)) {
            return;
        }
        String cleanName = stripColorTagsAndPrefix(attackerName);
        if (cleanName.isEmpty()) {
            cleanName = (attackerActorId >= 100_000) ? "Boss" : "Ngươi";
        }
        boolean switchedTarget = (pet.revengeTargetActorId != attackerActorId);
        pet.revengeTargetActorId = attackerActorId;
        pet.revengeUntilMs = now + 30_000L;
        pet.lastTargetMobId = 0; // Drop normal mob farming immediately!

        if (switchedTarget || (now - pet.lastRevengeChatMs >= 8_000L)) {
            pet.lastRevengeChatTargetId = attackerActorId;
            pet.lastRevengeChatMs = now;
            broadcastPetChat(z, master, "Ngươi làm ta nổi giận rồi, " + cleanName);
        }
    }

    /**
     * Grants a brand-new Normal Disciple (isElite=false) or upgrades/grants an Elite Disciple (isElite=true),
     * preserving equipped pet items if replacing an existing Disciple!
     */
    public static void grantOrReplaceDisciple(PlayerAccount master, boolean elite, boolean fromSuperBrolyDrop) {
        if (master == null) return;
        GameWorld.ZoneInstance z = GameWorld.ZONES != null ? GameWorld.getZone(master.mapId, master.zoneId) : null;

        // Unfuse cleanly if currently fused
        if (master.pet != null && master.pet.exists && master.pet.status == 4) {
            master.pet.status = 0;
            master.pet.fusionType = 0;
            master.pet.fusionUntilMs = 0L;
            master.pet.savedFusionRemMs = 0L;
        }
        if (z != null && master.pet != null && master.pet.exists) {
            despawnPetFromZone(z, master, (byte) 0);
        }

        if (master.pet == null) master.pet = new PlayerAccount.PetData();
        PlayerAccount.ItemInst[] keptGear = Arrays.copyOf(master.pet.bodyItems, master.pet.bodyItems.length);

        PlayerAccount.PetData pet = master.pet;
        pet.exists = true;
        pet.isElite = elite;
        pet.classId = rollRandomPlanet();
        pet.name = "Đệ tử " + getPetSpeciesName(pet);
        pet.level = 1;
        pet.exp = 0L;
        pet.statSystemV80 = true;
        pet.allocHpPts = 0;
        pet.allocKiPts = 0;
        pet.allocSdPts = 0;
        pet.allocCritPts = 0;
        pet.tiemNang = 10L;
        pet.stamina = 1000;
        pet.maxStamina = 1000;
        pet.status = 0; // Đi theo
        pet.fusionType = 0;
        pet.fusionUntilMs = 0L;
        pet.savedFusionRemMs = 0L;
        pet.isMonkey = false;
        pet.monkeyUntilMs = 0L;
        pet.shieldUntilMs = 0L;
        pet.reviveAtMs = 0L;

        System.arraycopy(keptGear, 0, pet.bodyItems, 0, pet.bodyItems.length);
        pet.skillSlots[0][0] = defaultMeleeForPlanet(pet.classId);
        pet.skillSlots[0][1] = 1;
        for (int i = 1; i < pet.skillSlots.length; i++) {
            pet.skillSlots[i][0] = -1;
            pet.skillSlots[i][1] = 0;
        }

        PlayerAccount.recalcInlinePetStats(pet);
        autoSpendPetPotential(pet);
        PlayerAccount.recalcInlinePetStats(pet);
        pet.hp = pet.maxHp;
        pet.mp = pet.maxMp;
        master.recalcStats(false);
        master.save();

        if (master.conn != null && master.conn.isConnected()) {
            sendPetFullInfo(master.conn, master);
            PacketWriter.sendFullMyPlayerRefresh(master.conn, master);
            if (z != null) {
                spawnPetInZone(z, master);
                final String greetLine = fromSuperBrolyDrop
                    ? (master.name + ", xin hãy nhận con làm đồ đệ!")
                    : (elite
                        ? ("Sư phụ " + master.name + "! Đệ tử Ưu Tú hệ " + planetName(pet.classId) + " xin ra mắt người!")
                        : (master.name + ", xin hãy nhận con làm đồ đệ!"));
                GameWorld.schedule(() -> broadcastPetChat(z, master, greetLine), 350L);
            }
            PacketWriter.sendToast(master.conn,
                elite
                    ? ("Chúc mừng! Bạn đã nhận được Đệ tử Ưu Tú hệ " + planetName(pet.classId) + " (+120% chỉ số Hợp thể)!")
                    : ("Thu phục thành công Đệ tử hệ " + planetName(pet.classId) + " (+100% chỉ số Hợp thể)!"));
        }
    }

    /** Called when Master defeats Super Broly: directly grants a Normal Disciple if Master does not own one yet! */
    public static void tryGrantDiscipleFromSuperBroly(PlayerAccount killer, String defeatedBossName, int mobTemplateId) {
        if (killer == null || (killer.pet != null && killer.pet.exists)) return;
        String lower = defeatedBossName != null ? defeatedBossName.toLowerCase(Locale.ROOT) : "";
        boolean isSuperBroly = (mobTemplateId == 32)
            || (lower.contains("super broly") && !lower.contains("vampa"));
        if (isSuperBroly) {
            grantOrReplaceDisciple(killer, false, true);
        }
    }

    /** Handles using consumable item #337 (or #466) Đệ tử Ưu Tú, #338 Đệ tử thường, #374 Bông tai Potara, #373 Táo xanh. */
    public static boolean tryHandlePetConsumable(PlayerAccount p, int bagIdx, DataMain.ItemTemplateDef tpl) {
        if (p == null || tpl == null || bagIdx < 0 || bagIdx >= p.bagItems.length || p.bagItems[bagIdx] == null) {
            return false;
        }
        PlayerAccount.ItemInst it = p.bagItems[bagIdx];

        // 1. #337 (or #466): Đệ tử Ưu Tú — requires owning a Disciple at Level >= 10!
        if (tpl.id == 337 || tpl.id == 466) {
            if (p.pet == null || !p.pet.exists) {
                PacketWriter.sendToast(p.conn, "Bạn cần thu phục Đệ tử thường (hạ Super Broly) và luyện đạt Cấp 10 trở lên trước!");
                return true;
            }
            if (p.pet.level < 10) {
                PacketWriter.sendToast(p.conn, "Đệ tử hiện tại mới đạt Cấp " + p.pet.level + "/10! Hãy luyện Đệ tử lên Cấp 10 rồi mới đổi Đệ tử Ưu Tú.");
                return true;
            }
            it.quantity -= 1;
            if (it.quantity <= 0) p.bagItems[bagIdx] = null;
            PacketWriter.sendBagItems(p.conn, p);
            PacketWriter.sendItemShortcuts(p.conn, p);
            grantOrReplaceDisciple(p, true, false);
            return true;
        }

        // 2. #338: Đệ tử thường item
        if (tpl.id == 338) {
            if (p.pet != null && p.pet.exists && p.pet.isElite) {
                PacketWriter.sendToast(p.conn, "Bạn đang sở hữu Đệ tử Ưu Tú rồi, không nên đổi về Đệ tử thường!");
                return true;
            }
            it.quantity -= 1;
            if (it.quantity <= 0) p.bagItems[bagIdx] = null;
            PacketWriter.sendBagItems(p.conn, p);
            PacketWriter.sendItemShortcuts(p.conn, p);
            grantOrReplaceDisciple(p, false, false);
            return true;
        }

        // 3. #374: Bông tai Potara (Permanent toggle fusion in Bag — VFX 15647..15656, icon 15849, 5 planet forms!)
        if (tpl.id == 374 || tpl.type == 44) {
            if (p.pet == null || !p.pet.exists) {
                PacketWriter.sendToast(p.conn, "Bạn chưa có Đệ tử để hợp thể Bông tai!");
                return true;
            }
            if (p.hp <= 0L) {
                PacketWriter.sendToast(p.conn, "Không thể hợp thể khi đang kiệt sức!");
                return true;
            }
            if (p.pet.status == 4) {
                if (p.pet.fusionType == 1) {
                    // Strict mutual exclusion: CANNOT use Potara while in Hợp thể thường!
                    PacketWriter.sendToast(p.conn, "Đang trong trạng thái Hợp thể thường, không thể dùng Bông tai!");
                    return true;
                }
                performUnfuse(p, (byte) 0, "Đã tách Hợp thể Bông tai!");
            } else {
                if (p.pet.hp <= 0L) {
                    PacketWriter.sendToast(p.conn, "Đệ tử đang kiệt sức! Hãy ăn Đậu thần hồi phục cho Đệ tử trước.");
                    return true;
                }
                performFusion(p, (byte) 2, 0L); // Permanent Potara fusion!
            }
            return true;
        }

        // 4. #373: Táo xanh (Hồi 100% thể lực Đệ tử)
        if (tpl.id == 373 || tpl.type == 43) {
            if (p.pet == null || !p.pet.exists) {
                PacketWriter.sendToast(p.conn, "Bạn chưa có Đệ tử!");
                return true;
            }
            it.quantity -= 1;
            if (it.quantity <= 0) p.bagItems[bagIdx] = null;
            boolean wasDead = (p.pet.hp <= 0L);
            p.pet.stamina = p.pet.maxStamina;
            p.pet.hp = p.pet.maxHp;
            p.pet.mp = p.pet.maxMp;
            p.pet.reviveAtMs = 0L;
            PacketWriter.sendBagItems(p.conn, p);
            sendPetFullInfo(p.conn, p);
            GameWorld.ZoneInstance z = GameWorld.getZone(p.mapId, p.zoneId);
            if (wasDead && isPetVisibleInWorld(p)) {
                despawnPetFromZone(z, p, (byte) 0);
                spawnPetInZone(z, p);
            } else {
                syncPetHpMpToZone(z, p);
            }
            PacketWriter.sendToast(p.conn, "Đệ tử đã ăn Táo xanh: hồi 100% Thể lực, HP và KI!");
            p.save();
            return true;
        }

        return false;
    }

    /** Heals Disciple alongside Master whenever Master eats a Senzu Bean! */
    public static void onMasterEatSenzuBean(PlayerAccount master) {
        if (master == null || master.pet == null || !master.pet.exists) return;
        PlayerAccount.PetData pet = master.pet;
        boolean wasDead = (pet.hp <= 0L);
        pet.hp = pet.maxHp;
        pet.mp = pet.maxMp;
        pet.stamina = pet.maxStamina;
        pet.reviveAtMs = 0L;
        GameWorld.ZoneInstance z = GameWorld.getZone(master.mapId, master.zoneId);
        if (isPetVisibleInWorld(master)) {
            if (wasDead) {
                despawnPetFromZone(z, master, (byte) 0);
                spawnPetInZone(z, master);
            } else {
                final int petId = -Math.abs(master.playerId);
                z.broadcast(17, out -> {
                    out.writeByte(0);
                    out.writeInt(petId);
                });
                syncPetHpMpToZone(z, master);
            }
            if (System.currentTimeMillis() - pet.lastChatMs > 4000L) {
                pet.lastChatMs = System.currentTimeMillis();
                broadcastPetChat(z, master, "Con cảm ơn sư phụ!");
            }
        }
        sendPetFullInfo(master.conn, master);
    }

    private static String formatCooldownVi(long remMs) {
        long totalSec = Math.max(1L, (remMs + 999L) / 1000L);
        long min = totalSec / 60L;
        long sec = totalSec % 60L;
        if (min > 0L) {
            return sec > 0L ? (min + " phút " + sec + " giây") : (min + " phút");
        }
        return sec + " giây";
    }

    /**
     * Shared status changer for both Client UI (cmd=100 sub=0) and NRO chat commands
     * ("di theo", "tan cong", "bao ve", "ve nha", "hop the").
     */
    public static void changePetStatus(PlayerAccount p, byte newStatus, boolean fromChat) {
        if (p == null || p.pet == null || !p.pet.exists) {
            if (p != null && !fromChat) PacketWriter.sendToast(p.conn, "Bạn chưa thu phục Đệ tử!");
            return;
        }
        if (newStatus < 0 || newStatus > 4) return;
        PlayerAccount.PetData pet = p.pet;
        long now = System.currentTimeMillis();

        // Strict mutual exclusion: while in Hợp thể Bông tai (fusionType >= 2), CANNOT use Pet status UI or Hợp thể thường!
        // Only using #374 Bông tai Potara in Bag can unfuse Potara!
        if (pet.status == 4 && pet.fusionType >= 2) {
            PacketWriter.sendToast(p.conn, "Đang Hợp thể Bông tai, không thể dùng chức năng Hợp thể thường! Hãy dùng Bông tai trong Hành trang để tách.");
            sendPetFullInfo(p.conn, p);
            return;
        }

        if (newStatus == 4) {
            if (pet.status == 4) {
                // Currently in Hợp thể thường (fusionType == 1): unfuse & start 10m cooldown!
                performUnfuse(p, (byte) 0, "Đã tách Hợp thể thường! Cần chờ 10 phút mới có thể Hợp thể thường tiếp.");
                return;
            }
            if (now < pet.luongLongCdUntilMs) {
                PacketWriter.sendToast(p.conn, "Cần chờ thêm " + formatCooldownVi(pet.luongLongCdUntilMs - now) + " nữa mới có thể Hợp thể thường tiếp!");
                sendPetFullInfo(p.conn, p);
                return;
            }
            if (p.hp <= 0L) {
                PacketWriter.sendToast(p.conn, "Không thể hợp thể khi đang kiệt sức!");
                sendPetFullInfo(p.conn, p);
                return;
            }
            if (pet.hp <= 0L) {
                PacketWriter.sendToast(p.conn, "Đệ tử đang kiệt sức! Hãy ăn Đậu thần hồi phục cho Đệ tử trước.");
                sendPetFullInfo(p.conn, p);
                return;
            }
            // Trạng thái Đệ tử / chat "hop the" LUÔN thực hiện Hợp thể thường (Lưỡng Long Nhất Thể 10 phút, VFX 15637-15646, icon 15848)!
            performFusion(p, (byte) 1, now + LUONG_LONG_DURATION_MS);
            return;
        }

        if (pet.status == 4) {
            // Switching from Hợp thể thường (fusionType == 1) to Đi theo / Tấn công / Bảo vệ / Về nhà -> unfuse & start 10m CD!
            performUnfuse(p, newStatus, "Đã tách Hợp thể thường! Hồi chiêu Hợp thể thường: 10 phút.");
            return;
        }

        GameWorld.ZoneInstance z = GameWorld.getZone(p.mapId, p.zoneId);
        String nroStatusText = getNroStatusChatText(newStatus);
        if (newStatus == pet.status) {
            if (fromChat && isPetVisibleInWorld(p)) {
                if (pet.hp <= 0L) {
                    PacketWriter.sendToast(p.conn, "Đệ tử đang kiệt sức! Hãy ăn Đậu thần hồi phục cho Đệ tử.");
                } else {
                    broadcastPetChat(z, p, nroStatusText);
                }
            }
            return;
        }

        boolean wasInWorld = isPetVisibleInWorld(p);
        if (newStatus == 3) {
            // Exact NRO Pet.goHome(): chats "OK con về, bibi sư phụ", walks toward Master/ship for ~1.5s, then despawns!
            pet.ttnlUntilMs = 0L;
            if (wasInWorld && pet.hp > 0L && z != null) {
                broadcastPetChat(z, p, nroStatusText);
                DataMain.MapDef md = DataMain.MAPS.get(z.mapId);
                movePetSmoothly(z, p, md, p.x, p.y, true, System.currentTimeMillis());
                pet.status = 3;
                final int expectedMasterId = p.playerId;
                GameWorld.schedule(() -> {
                    synchronized (p) {
                        if (p.playerId == expectedMasterId && p.pet != null && p.pet.status == 3) {
                            despawnPetFromZone(GameWorld.getZone(p.mapId, p.zoneId), p, (byte) 1);
                        }
                    }
                }, 1400L);
            } else {
                pet.status = 3;
                if (wasInWorld) {
                    despawnPetFromZone(z, p, (byte) 1);
                }
            }
            if (fromChat) {
                PacketWriter.sendToast(p.conn, "Đệ tử đã về nhà nghỉ ngơi!");
            }
            sendPetFullInfo(p.conn, p);
            p.save();
            return;
        }

        pet.status = newStatus;
        boolean nowInWorld = isPetVisibleInWorld(p);
        if (!wasInWorld && nowInWorld && pet.hp > 0L) {
            spawnPetInZone(z, p);
        }
        if (nowInWorld && pet.hp > 0L) {
            broadcastPetChat(z, p, nroStatusText);
        } else if (nowInWorld && pet.hp <= 0L) {
            PacketWriter.sendToast(p.conn, "Đệ tử đang kiệt sức! Hãy ăn Đậu thần hồi phục cho Đệ tử.");
        }
        sendPetFullInfo(p.conn, p);
        p.save();
    }

    /** Exact 1:1 NRO Pet.getTextStatus() dialogue lines! */
    private static String getNroStatusChatText(byte status) {
        switch (status) {
            case 1: return "Ok sư phụ để con lo cho";
            case 2: return "Ok con sẽ bảo vệ sư phụ";
            case 3: return "OK con về, bibi sư phụ";
            default: return "Ok con theo sư phụ";
        }
    }

    /**
     * Authentic Ngọc Rồng Online chat commands for Disciple (accepts both accented & unaccented Vietnamese):
     *  - "di theo" / "đi theo"  -> status 0 (Đi theo)
     *  - "tan cong" / "tấn công" -> status 1 (Tấn công — farm toàn map)
     *  - "bao ve" / "bảo vệ"    -> status 2 (Bảo vệ — đánh trong phạm vi sư phụ)
     *  - "ve nha" / "về nhà"    -> status 3 (Về nhà)
     *  - "hop the" / "hợp thể"  -> status 4 (Hợp thể / tách hợp thể)
     */
    public static boolean tryHandlePetChatCommand(PlayerAccount master, String rawText) {
        if (master == null || master.pet == null || !master.pet.exists || rawText == null) return false;
        String norm = Normalizer.normalize(rawText.trim(), Normalizer.Form.NFD)
            .replaceAll("\\p{M}+", "")
            .replace('đ', 'd')
            .replace('Đ', 'd')
            .toLowerCase(Locale.ROOT)
            .replaceAll("\\s+", " ");
        switch (norm) {
            case "di theo":
                changePetStatus(master, (byte) 0, true);
                return true;
            case "tan cong":
                changePetStatus(master, (byte) 1, true);
                return true;
            case "bao ve":
                changePetStatus(master, (byte) 2, true);
                return true;
            case "ve nha":
                changePetStatus(master, (byte) 3, true);
                return true;
            case "hop the":
                changePetStatus(master, (byte) 4, true);
                return true;
            default:
                return false;
        }
    }

    /** Handles Client cmd=100: sub=0 (status change), sub=1 (open/reroll skill), sub=2 (upgrade skill). */
    public static void handlePetCommand(PlayerAccount p, byte sub, java.io.DataInputStream in) throws Exception {
        if (p == null || p.pet == null || !p.pet.exists) {
            if (p != null) PacketWriter.sendToast(p.conn, "Bạn chưa thu phục Đệ tử!");
            return;
        }
        PlayerAccount.PetData pet = p.pet;

        if (sub == 0) {
            byte newStatus = in.readByte();
            changePetStatus(p, newStatus, false);
            return;
        }

        if (sub == 1) { // "Mở kỹ năng" / Reroll highest unlocked skill (50 Ngọc)
            if (p.gem < REROLL_SKILL_GEM_COST) {
                PacketWriter.sendToast(p.conn, "Cần " + REROLL_SKILL_GEM_COST + " Ngọc để mở / đổi ngẫu nhiên kỹ năng Đệ tử!");
                return;
            }
            int targetSlot = -1;
            for (int i = 1; i < pet.skillSlots.length; i++) {
                if (pet.skillSlots[i][0] <= 0) {
                    targetSlot = i;
                    break;
                }
            }
            boolean isNewOpen = (targetSlot >= 1);
            if (!isNewOpen) {
                // Reroll highest unlocked slot (3 -> 2 -> 1 -> 0)
                for (int i = pet.skillSlots.length - 1; i >= 0; i--) {
                    if (pet.skillSlots[i][0] > 0) {
                        targetSlot = i;
                        break;
                    }
                }
            }
            if (targetSlot < 0) targetSlot = 0;
            int[] pool = targetSlot == 0 ? SLOT0_MELEE_POOL
                : (targetSlot == 1 ? SLOT1_BEAM_POOL : (targetSlot == 2 ? SLOT2_SPEC_POOL : SLOT3_ULT_POOL));
            int prevSid = pet.skillSlots[targetSlot][0];
            int nextSid = rollSkillFromPool(pool, prevSid); // Strictly equal 1/3 probability across all slots!

            p.gem -= REROLL_SKILL_GEM_COST;
            pet.skillSlots[targetSlot][0] = nextSid;
            pet.skillSlots[targetSlot][1] = 1;
            p.save();

            DataMain.SkillTemplateDef skTpl = DataMain.SKILLS.get(nextSid);
            String skName = skTpl != null ? skTpl.name : ("Kỹ năng #" + nextSid);
            PacketWriter.sendCurrencies(p.conn, p);
            sendPetFullInfo(p.conn, p);
            PacketWriter.sendToast(p.conn, (isNewOpen ? "Đã mở Ô Kỹ Năng " + (targetSlot + 1) + ": " : "Đổi kỹ năng Đệ tử thành công: ") + skName + "!");
            return;
        }

        if (sub == 2) { // Upgrade Pet Skill (adz.cw(skillId))
            int skillId = in.readInt();
            int slotIdx = -1;
            for (int i = 0; i < pet.skillSlots.length; i++) {
                if (pet.skillSlots[i][0] == skillId) {
                    slotIdx = i;
                    break;
                }
            }
            if (slotIdx < 0) return;
            DataMain.SkillTemplateDef st = DataMain.SKILLS.get(skillId);
            if (st == null) return;
            int curLv = Math.max(1, pet.skillSlots[slotIdx][1]);
            if (curLv >= st.maxLevel()) {
                PacketWriter.sendToast(p.conn, "Kỹ năng Đệ tử đã đạt cấp tối đa!");
                return;
            }
            DataMain.SkillLevelDef nextDef = st.getLevel(curLv + 1);
            int bookReq = nextDef != null ? Math.max(1, nextDef.reqSkillPoints) : 1;
            if (!DataMain.studioUnlockAllSkillsMax && !p.consumeItemFromBag(207, bookReq)) {
                PacketWriter.sendToast(p.conn, "Cần " + bookReq + " Sách kỹ năng trong Hành trang để nâng cấp cho Đệ tử!");
                return;
            }
            pet.skillSlots[slotIdx][1] = curLv + 1;
            p.save();
            PacketWriter.sendBagItems(p.conn, p);
            sendPetFullInfo(p.conn, p);
            PacketWriter.sendToast(p.conn, "Đệ tử đã nâng " + st.name + " lên Cấp " + (curLv + 1) + "!");
        }
    }

    public static void performFusion(PlayerAccount master, byte fusionType, long fusionUntilMs) {
        if (master == null || master.pet == null || !master.pet.exists) return;
        GameWorld.ZoneInstance z = GameWorld.getZone(master.mapId, master.zoneId);
        despawnPetFromZone(z, master, (byte) 0);

        long oldMaxHp = master.maxHp;
        long oldMaxMp = master.maxMp;
        master.pet.status = 4;
        master.pet.fusionType = fusionType;
        master.pet.fusionUntilMs = fusionUntilMs;
        master.pet.savedFusionRemMs = (fusionType == 1 && fusionUntilMs > 0L)
            ? Math.max(0L, fusionUntilMs - System.currentTimeMillis())
            : 0L;
        master.recalcStats(false);
        master.hp = Math.min(master.maxHp, master.hp + Math.max(0L, master.maxHp - oldMaxHp));
        master.mp = Math.min(master.maxMp, master.mp + Math.max(0L, master.maxMp - oldMaxMp));
        master.save();

        // Strictly single clean VFX dispatch via BossEngine SUB_FUSION_VFX (cmd=92 sub=95):
        //  - mode = 1 -> zo (15637..15646) for Hợp thể thường / Lưỡng Long Nhất Thể!
        //  - mode = 2 -> zp (15647..15656) for Hợp thể Bông tai Potara!
        final byte nativeVfxMode = (byte) (fusionType >= 2 ? 2 : 1);
        if (z != null) {
            z.broadcast(92, out -> {
                out.writeByte(95);
                out.writeInt(master.playerId);
                out.writeByte(nativeVfxMode);
            });
            // Transform Master into native TLR Fusion sprite (2 Lưỡng Long #190/#192, or 5 Potara #244/#243/#188/#246/#189)!
            GameWorld.broadcastAppearance(z, master);
        }
        sendPetFullInfo(master.conn, master);
        PacketWriter.sendFullMyPlayerRefresh(master.conn, master);
        PacketWriter.sendHpMpUpdate(master.conn, master);
        String pctStr = master.pet.isElite ? "+120%" : "+100%";
        PacketWriter.sendToast(master.conn,
            (fusionType >= 2 ? "Hợp thể Bông tai Potara thành công (" : "Lưỡng Long Nhất Thể 10 phút (")
            + pctStr + " chỉ số " + (master.pet.isElite ? "Đệ tử Ưu Tú" : "Đệ tử") + ")!");
    }

    public static void performUnfuse(PlayerAccount master, byte nextStatus, String toastMsg) {
        if (master == null || master.pet == null || !master.pet.exists) return;
        final byte prevFusionType = master.pet.fusionType;
        long nowUnfuse = System.currentTimeMillis();
        master.pet.status = (nextStatus >= 0 && nextStatus <= 3) ? nextStatus : (byte) 0;
        master.pet.fusionType = 0;
        master.pet.fusionUntilMs = 0L;
        master.pet.savedFusionRemMs = 0L;
        if (prevFusionType == 1) {
            // Hợp thể thường (Lưỡng Long Nhất Thể): 10-minute cooldown starts immediately upon unfusing!
            master.pet.luongLongCdUntilMs = nowUnfuse + LUONG_LONG_DURATION_MS;
            master.pet.savedLuongLongCdRemMs = LUONG_LONG_DURATION_MS;
        }
        master.recalcStats(false);
        master.save();

        GameWorld.ZoneInstance z = GameWorld.getZone(master.mapId, master.zoneId);
        if (z != null) {
            final byte unfuseVfx = (byte) (prevFusionType >= 2 ? 12 : 11); // 11=zo unfuse, 12=zp unfuse (without force-closing dialog)
            z.broadcast(92, out -> {
                out.writeByte(95);
                out.writeInt(master.playerId);
                out.writeByte(unfuseVfx);
            });
            // Revert Master appearance cleanly back to normal outfit/SSJ!
            GameWorld.broadcastAppearance(z, master);
            if (isPetVisibleInWorld(master)) {
                spawnPetInZone(z, master);
            }
        }
        sendPetFullInfo(master.conn, master);
        PacketWriter.sendFullMyPlayerRefresh(master.conn, master);
        PacketWriter.sendHpMpUpdate(master.conn, master);
        if (toastMsg != null && !toastMsg.isEmpty()) {
            PacketWriter.sendToast(master.conn, toastMsg);
        }
    }

    /** Equip Bag[bagIdx] onto Pet (cmd=41 sub=12 "T.bị đệ tử") — strictly 6 slots: Áo, Quần, Găng, Giày, Cải trang, Ván bay! */
    public static void handleEquipPetItem(PlayerAccount p, int bagIdx) {
        if (p == null || p.pet == null || !p.pet.exists) {
            if (p != null) PacketWriter.sendToast(p.conn, "Bạn chưa có Đệ tử!");
            return;
        }
        if (bagIdx < 0 || bagIdx >= p.bagItems.length || p.bagItems[bagIdx] == null) return;
        PlayerAccount.ItemInst item = p.bagItems[bagIdx];
        DataMain.ItemTemplateDef tpl = DataMain.ITEMS.get(item.templateId);
        if (tpl == null) return;
        if (p.pet.level < tpl.levelReq) {
            PacketWriter.sendToast(p.conn, "Đệ tử cần đạt Cấp " + tpl.levelReq + " để mặc trang bị này!");
            return;
        }
        int storageSlot;
        switch (tpl.type) {
            case 1: storageSlot = 0; break;  // Áo
            case 2: storageSlot = 1; break;  // Quần
            case 3: storageSlot = 2; break;  // Găng
            case 4: storageSlot = 3; break;  // Giày
            case 6: storageSlot = 4; break;  // Cải trang
            case 17: storageSlot = 6; break; // Ván bay / Thú cưỡi (UI slot 5 -> bodyItems[6])
            case 27: storageSlot = 7; break; // Giáp luyện tập (GDD §3: 5 món trang bị chuẩn dùng chung Sư phụ & Đệ tử!)
            default:
                PacketWriter.sendToast(p.conn, "Đệ tử chỉ mặc được: Áo, Quần, Găng, Giày, Giáp luyện tập, Cải trang và Ván bay!");
                return;
        }
        PlayerAccount.ItemInst old = p.pet.bodyItems[storageSlot];
        p.pet.bodyItems[storageSlot] = item;
        p.bagItems[bagIdx] = old;

        PlayerAccount.recalcInlinePetStats(p.pet);
        p.recalcStats(false);
        PacketWriter.sendBagItems(p.conn, p);
        sendPetFullInfo(p.conn, p);
        PacketWriter.sendFullMyPlayerRefresh(p.conn, p);
        broadcastPetAppearanceInZone(GameWorld.getZone(p.mapId, p.zoneId), p);
        p.save();
    }

    /** Unequip Pet UI slot [0..5] back into Master's Bag (cmd=41 sub=13 "Tháo bỏ")! */
    public static void handleUnequipPetItem(PlayerAccount p, int uiSlot) {
        if (p == null || p.pet == null || !p.pet.exists) return;
        int storageSlot = (uiSlot == 5) ? 6 : uiSlot;
        if (storageSlot < 0 || storageSlot >= p.pet.bodyItems.length) return;
        if (p.pet.bodyItems[storageSlot] == null && uiSlot >= 0 && uiSlot < p.pet.bodyItems.length && p.pet.bodyItems[uiSlot] != null) {
            storageSlot = uiSlot;
        }
        if (p.pet.bodyItems[storageSlot] == null) return;
        int free = p.addItemToBag(p.pet.bodyItems[storageSlot]);
        if (free < 0) {
            PacketWriter.sendToast(p.conn, "Hành trang sư phụ đã đầy!");
            return;
        }
        p.pet.bodyItems[storageSlot] = null;
        PlayerAccount.recalcInlinePetStats(p.pet);
        p.recalcStats(false);
        PacketWriter.sendBagItems(p.conn, p);
        sendPetFullInfo(p.conn, p);
        PacketWriter.sendFullMyPlayerRefresh(p.conn, p);
        broadcastPetAppearanceInZone(GameWorld.getZone(p.mapId, p.zoneId), p);
        p.save();
    }

    /** Exact cumulative Sức mạnh (total EXP across Lv.1..pet.level-1 + pet.exp) matching Client aok.java! */
    public static long computePetTotalPower(PlayerAccount.PetData pet) {
        if (pet == null || !pet.exists) return 0L;
        long sum = Math.max(0L, pet.exp);
        int maxLv = Math.max(1, Math.min(80, pet.level));
        for (int lv = 1; lv < maxLv; lv++) {
            long req = DataMain.expForLevel(lv);
            if (Long.MAX_VALUE - sum < req) return Long.MAX_VALUE / 2L;
            sum += req;
        }
        return sum;
    }

    /**
     * Migrates legacy Pet data to GDD Max Lv.80 4-Stat Point System:
     *  - Every level grants +1 auto point in ALL 4 stats + 10 free points (total L*10 free points at Level L).
     *  - Auto-distributes free points cleanly across HP, KI, Sức đánh, Chí mạng so Disciple scales strongly at every level!
     */
    public static void sanitizeAndReconcileLoadedPet(PlayerAccount.PetData pet) {
        if (pet == null || !pet.exists) return;
        pet.level = Math.max(1, Math.min(80, pet.level));
        if (pet.level >= 80) {
            pet.exp = 0L;
        } else {
            long req = DataMain.expForLevel(pet.level);
            if (pet.exp >= req) pet.exp = Math.max(0L, req - 1L);
        }
        checkAutoUnlockSkillMilestones(pet);

        int maxFree = pet.level * 10;
        if (!pet.statSystemV80) {
            pet.allocHpPts = 0;
            pet.allocKiPts = 0;
            pet.allocSdPts = 0;
            pet.allocCritPts = 0;
            pet.statSystemV80 = true;
        }
        int spent = Math.max(0, pet.allocHpPts) + Math.max(0, pet.allocKiPts) + Math.max(0, pet.allocSdPts) + Math.max(0, pet.allocCritPts);
        if (spent > maxFree) {
            pet.allocHpPts = 0;
            pet.allocKiPts = 0;
            pet.allocSdPts = 0;
            pet.allocCritPts = 0;
        }
        autoSpendPetPotential(pet);
    }

    /**
     * GDD §2A 4-Stat Free Point Auto-Allocator for Disciple:
     *  - Distributes all unspent free points (pet.level * 10 - spent) across the 4 stats:
     *    45% Sức đánh (+20 SD/pt), 35% HP (+400 HP/pt), 15% KI (+400 KI/pt), 5% Chí mạng (+0.1% CM/pt).
     */
    public static boolean autoSpendPetPotential(PlayerAccount.PetData pet) {
        if (pet == null || !pet.exists) return false;
        int lv = Math.max(1, Math.min(80, pet.level));
        int maxFree = lv * 10;
        int spent = Math.max(0, pet.allocHpPts) + Math.max(0, pet.allocKiPts) + Math.max(0, pet.allocSdPts) + Math.max(0, pet.allocCritPts);
        int rem = maxFree - spent;
        if (rem <= 0) {
            pet.tiemNang = 0L;
            return false;
        }
        ThreadLocalRandom rng = ThreadLocalRandom.current();
        for (int i = 0; i < rem; i++) {
            int roll = rng.nextInt(20);
            if (roll < 9) pet.allocSdPts++;       // 45% Sức đánh (+20 SD)
            else if (roll < 16) pet.allocHpPts++; // 35% HP (+400 HP)
            else if (roll < 19) pet.allocKiPts++; // 15% KI (+400 KI)
            else pet.allocCritPts++;              // 5% Chí mạng (+0.1% CM)
        }
        pet.tiemNang = 0L;
        return true;
    }

    /** Grants Sức mạnh (EXP) to Disciple up to Max Lv.80, auto-allocating +10 free points on each level-up! */
    public static void addPetExp(GameWorld.ZoneInstance z, PlayerAccount master, long rawGain) {
        if (master == null || master.pet == null || !master.pet.exists) return;
        PlayerAccount.PetData pet = master.pet;
        long gain = Math.max(1L, Math.round(rawGain * DataMain.studioExpMultiplier));

        boolean leveled = false;
        if (pet.level < 80) {
            pet.exp += gain;
            long needed = DataMain.expForLevel(pet.level);
            while (pet.level < 80 && pet.exp >= needed) {
                pet.exp -= needed;
                pet.level++;
                leveled = true;
                needed = DataMain.expForLevel(pet.level);
            }
            if (pet.level >= 80) {
                pet.exp = 0L;
            }
        }
        boolean spentStat = autoSpendPetPotential(pet);

        boolean unlockedMilestone = checkAutoUnlockSkillMilestones(pet);
        PlayerAccount.recalcInlinePetStats(pet);
        if (leveled) {
            pet.hp = pet.maxHp;
            pet.mp = pet.maxMp;
            if (z != null && isPetVisibleInWorld(master)) {
                broadcastPetChat(z, master, "Yay! Con đã lên Cấp " + pet.level + " rồi sư phụ ơi!");
                syncPetHpMpToZone(z, master);
            }
            if (unlockedMilestone && master.conn != null) {
                PacketWriter.sendToast(master.conn, "Đệ tử đạt Cấp " + pet.level + " và vừa tự lĩnh ngộ kỹ năng mới!");
            }
        }
        // Also share +30% of Disciple's earned Tiềm năng to Master like NRO!
        GameWorld.addPlayerExp(master, Math.max(1L, gain * 30L / 100L));
        long nowExp = System.currentTimeMillis();
        if (leveled || unlockedMilestone) {
            sendPetFullInfo(master.conn, master);
        } else if (spentStat || nowExp - pet.lastInfoSyncMs >= 1000L) {
            sendPetStatsOnly(master.conn, master);
        }
    }

    private static long petTickSeq = 0L;

    /** Dedicated 100ms (10 Hz) NRO PetManager loop for responsive Disciple combat & movement! */
    public static void tickAllPets(long now) {
        long seq = ++petTickSeq;
        for (GameWorld.ZoneInstance z : GameWorld.ZONES.values()) {
            if (z == null || z.players.isEmpty()) continue;
            for (PlayerAccount p : z.players) {
                if (p == null || p.conn == null || !p.conn.isConnected()) continue;
                try {
                    synchronized (p) {
                        tickPlayerPet(z, p, now, seq);
                    }
                } catch (Throwable t) {
                    t.printStackTrace();
                }
            }
        }
    }

    /**
     * Applies a field Mob's counter-attack or aggressive strike onto Master's Disciple:
     *  - Respects Pet defense, GDD ΔLv > 5 (2x dmg), and Khiên Năng Lượng (#16).
     *  - Broadcasts cmd=92 sub=4 targeting petId = -Math.abs(master.playerId) so Client plays mob attack & -dmg text!
     *  - Leaves dead Disciple soul (xp.h) at death spot until 30s auto-revive or Master eating Senzu Bean!
     */
    public static void applyMobHitToPet(GameWorld.ZoneInstance z, PlayerAccount master, GameWorld.LiveMob m, long baseAtk, long now) {
        if (z == null || master == null) return;
        synchronized (master) {
            if (!isPetVisibleInWorld(master)) return;
            PlayerAccount.PetData pet = master.pet;
            if (pet == null || pet.hp <= 0L) return;

            long rawDmg = Math.max(5L, baseAtk - pet.defense);
            if (m.level - pet.level > 5) {
                rawDmg *= 2L; // GDD §3A: Quái vượt quá 5 cấp gây gấp đôi sát thương!
            }

            final int petId = -Math.abs(master.playerId);
            boolean shieldHeld = false;
            if (now < pet.shieldUntilMs) {
                if (rawDmg > pet.maxHp) {
                    pet.shieldUntilMs = 0L;
                    z.broadcast(18, out -> {
                        out.writeInt(petId);
                        out.writeByte(16);
                        out.writeByte(1);
                    });
                }
                rawDmg = 1L;
                shieldHeld = true;
            }

            final long dealt = rawDmg;
            if (shieldHeld) {
                pet.hp = Math.max(1L, pet.hp - 1L);
            } else {
                pet.hp = Math.max(0L, pet.hp - dealt);
            }

            z.broadcast(92, out -> {
                out.writeByte(4);
                out.writeInt(m.mobId);
                out.writeInt(petId);
                out.writeLong(dealt);
            });
            syncPetHpMpToZone(z, master);

            if (pet.hp <= 0L) {
                m.aggroPlayerId = -1;
                m.aggroUntilMs = 0L;
                handlePetKilledByEnemy(z, master, now, "Sư phụ ơi cứu con với, con kiệt sức rồi!");
            } else if (now - pet.lastInfoSyncMs >= 900L) {
                sendPetStatsOnly(master.conn, master);
            }
        }
    }

    /**
     * Builds a live Boss-targetable PlayerAccount combatant proxy representing Master's active Disciple in the zone,
     * so BossAiManager targets, chases, teleports to, attacks, drains, and stuns Disciples identically to Players!
     */
    public static PlayerAccount buildLivePetCombatant(PlayerAccount master) {
        if (!isPetVisibleInWorld(master)) return null;
        PlayerAccount.PetData pet = master.pet;
        if (pet == null || pet.hp <= 0L) return null;
        PlayerAccount c = new PlayerAccount();
        c.playerId = -Math.abs(master.playerId);
        c.petOwnerMaster = master;
        String cleanName = (pet.name != null && !pet.name.trim().isEmpty())
            ? pet.name.trim().replace("#", "")
            : ("Đệ tử " + getPetSpeciesName(pet));
        c.name = cleanName;
        c.mapId = master.mapId;
        c.zoneId = master.zoneId;
        c.x = pet.x != 0f ? pet.x : (master.x - 48f);
        c.y = pet.y != 0f ? pet.y : master.y;
        c.isFlying = pet.isFlying;
        c.hp = pet.hp;
        c.maxHp = Math.max(1L, pet.maxHp);
        c.mp = pet.mp;
        c.maxMp = Math.max(1L, pet.maxMp);
        c.defense = Math.max(0L, pet.defense);
        c.dodgePct = pet.dodgePct;
        c.reflectPct = pet.reflectPct;
        c.shieldUntilMs = pet.shieldUntilMs;
        c.blindUntilMs = pet.blindUntilMs;
        return c;
    }

    /**
     * Commits damage from any of the 19 Boss skills onto Master's Disciple (including Burn KI, Reflect, & Death Soul!).
     */
    public static boolean applyBossSkillDamageToPet(GameWorld.ZoneInstance z, PlayerAccount master,
                                                    BossAiManager.BossRuntime rt, long dealt, long now) {
        return applyBossSkillDamageToPet(z, master, rt, dealt, now, false);
    }

    public static boolean applyBossSkillDamageToPet(GameWorld.ZoneInstance z, PlayerAccount master,
                                                    BossAiManager.BossRuntime rt, long dealt, long now, boolean shieldAbsorbed) {
        if (z == null || master == null || rt == null || dealt <= 0L) return false;
        synchronized (master) {
            if (!isPetVisibleInWorld(master)) return false;
            PlayerAccount.PetData pet = master.pet;
            if (pet == null || pet.hp <= 0L) return false;

            if (shieldAbsorbed || (dealt == 1L && pet.shieldUntilMs > now)) {
                pet.hp = Math.max(1L, pet.hp - 1L);
            } else {
                pet.hp = Math.max(0L, pet.hp - dealt);
                if (rt.spec.burnKiPct > 0 && pet.hp > 0L) {
                    long kiBurn = Math.max(1L, (pet.maxMp * rt.spec.burnKiPct) / 100L);
                    pet.mp = Math.max(0L, pet.mp - kiBurn);
                }
                if (pet.reflectPct > 0 && dealt > 1L && rt.actor.hp > 1L) {
                    long refl = Math.max(1L, (dealt * pet.reflectPct) / 100L);
                    rt.actor.hp = Math.max(1L, rt.actor.hp - refl);
                }
            }
            syncPetHpMpToZone(z, master);

            if (pet.hp <= 0L) {
                handlePetKilledByEnemy(z, master, now, "Sư phụ ơi Boss mạnh quá, cứu con với!");
                return true;
            } else if (now - pet.lastInfoSyncMs >= 900L) {
                sendPetStatsOnly(master.conn, master);
            }
            return false;
        }
    }

    public static void handlePetKilledByEnemy(GameWorld.ZoneInstance z, PlayerAccount master, long now, String deathChat) {
        if (master == null || master.pet == null) return;
        PlayerAccount.PetData pet = master.pet;
        final int petId = -Math.abs(master.playerId);
        boolean wasMonkey = pet.isMonkey;
        boolean hadMobMe = (pet.mobMeUntilMs > 0L);
        boolean hadShield = (pet.shieldUntilMs > 0L);
        if (pet.ttnlUntilMs > 0L) {
            pet.ttnlUntilMs = 0L;
            if (z != null) {
                z.broadcast(18, out -> {
                    out.writeInt(petId);
                    out.writeByte(21);
                    out.writeByte(1);
                });
            }
        }
        if (pet.clientStunLocked || pet.blindUntilMs > 0L) {
            pet.clientStunLocked = false;
            pet.blindUntilMs = 0L;
            if (z != null) {
                z.broadcast(79, out -> {
                    out.writeByte(12);
                    out.writeInt(petId);
                    out.writeBoolean(false);
                });
            }
        }
        if (wasMonkey) {
            pet.isMonkey = false;
            pet.monkeyUntilMs = 0L;
            PlayerAccount.recalcInlinePetStats(pet);
            pet.hp = 0L;
            if (z != null) {
                z.broadcast(18, out -> {
                    out.writeInt(petId);
                    out.writeByte(7);
                    out.writeByte(2);
                });
                broadcastPetAppearanceInZone(z, master);
            }
        }
        if (hadShield && z != null) {
            z.broadcast(18, out -> {
                out.writeInt(petId);
                out.writeByte(16);
                out.writeByte(1);
            });
        }
        if (hadMobMe && z != null) {
            z.broadcast(18, out -> {
                out.writeInt(petId);
                out.writeByte(43);
                out.writeByte(2);
            });
        }
        pet.shieldUntilMs = 0L;
        pet.mobMeUntilMs = 0L;
        pet.revengeTargetActorId = 0;
        pet.revengeUntilMs = 0L;
        pet.lastTargetMobId = 0;
        pet.reviveAtMs = now + 30_000L;
        if (z != null && deathChat != null && !deathChat.isEmpty()) {
            broadcastPetChat(z, master, deathChat);
        }
        sendPetFullInfo(master.conn, master);
    }

    /**
     * Authentic 1:1 Ngọc Rồng Online Pet.java AI (100ms / 10 Hz loop):
     *  - FOLLOW (0): Follows Master closely + gentle NRO moveIdle() strolls around Master; never attacks.
     *  - ATTACK (1): Active roaming farm across the zone (hunts living Mobs/Bosses; returns to Master when cleared).
     *  - PROTECT (2): Guards Master's view/perimeter — follows Master immediately if outside screen, attacks enemies in Master's view.
     *  - GO_HOME (3): Walks to Master, says "OK con về, bibi sư phụ" and despawns cleanly.
     *  - FUSION (4): Merged into Master (2 Lưỡng Long forms + 5 Potara forms).
     *  - FIXED 1000ms BEAM COOLDOWN (`skill.coolDown = 1000`): All 3 Slot-1 beams (#33 Kamejoko, #34 Masenko, #35 Antomic)
     *    share an identical 1.0s cooldown at every level! Whenever disToTarget > ARANGE_ATT_SKILL1 (62px) and Beam is unlocked,
     *    Pet stands at range and fires Beam nonstop every 1.0s WITHOUT running into melee!
     */
    public static void tickPlayerPet(GameWorld.ZoneInstance z, PlayerAccount master, long now, long tickCounter) {
        if (master == null || master.pet == null || !master.pet.exists) return;
        PlayerAccount.PetData pet = master.pet;

        // 1. Auto-expire timed Lưỡng Long Nhất Thể (10m) fusion
        if (pet.status == 4 && pet.fusionType == 1 && pet.fusionUntilMs > 0L && now >= pet.fusionUntilMs) {
            performUnfuse(master, (byte) 0, "Đã hết thời gian Lưỡng Long Nhất Thể (10 phút)!");
            return;
        }
        if (!isPetVisibleInWorld(master)) return;

        // 1b. Dead Disciple wait & 30s auto-revive (leaves soul xp.h at death spot until revived!)
        if (pet.hp <= 0L) {
            pet.ttnlUntilMs = 0L;
            if (pet.reviveAtMs <= 0L) {
                pet.reviveAtMs = now + 30_000L;
            } else if (now >= pet.reviveAtMs && master.hp > 0L) {
                pet.reviveAtMs = 0L;
                pet.hp = pet.maxHp;
                pet.mp = pet.maxMp;
                despawnPetFromZone(z, master, (byte) 0);
                spawnPetInZone(z, master);
                broadcastPetChat(z, master, "Sư phụ ơi con đây nè");
                sendPetFullInfo(master.conn, master);
            }
            return;
        }

        // 1c. Stun freeze check on Disciple (e.g. from Boss #49 Choáng Boss / TDHS):
        //     While stunned, Disciple is completely immobilized (cannot move, teleport, or cast skills)!
        if (now < pet.blindUntilMs) {
            if (pet.ttnlUntilMs > 0L) {
                pet.ttnlUntilMs = 0L;
                final int petId = -Math.abs(master.playerId);
                z.broadcast(18, out -> {
                    out.writeInt(petId);
                    out.writeByte(21);
                    out.writeByte(1);
                });
            }
            return;
        } else if (pet.clientStunLocked) {
            pet.clientStunLocked = false;
            final int petId = -Math.abs(master.playerId);
            z.broadcast(79, out -> {
                out.writeByte(12);
                out.writeInt(petId);
                out.writeBoolean(false);
            });
        }

        // 2. Monkey & MobMe buff expiry on Pet
        if (pet.isMonkey && pet.monkeyUntilMs > 0L && now >= pet.monkeyUntilMs) {
            pet.isMonkey = false;
            pet.monkeyUntilMs = 0L;
            PlayerAccount.recalcInlinePetStats(pet);
            final int petId = -Math.abs(master.playerId);
            z.broadcast(18, out -> {
                out.writeInt(petId);
                out.writeByte(7);
                out.writeByte(2);
            });
            broadcastPetAppearanceInZone(z, master);
        }
        if (pet.mobMeUntilMs > 0L && now >= pet.mobMeUntilMs) {
            pet.mobMeUntilMs = 0L;
            final int petId = -Math.abs(master.playerId);
            z.broadcast(18, out -> {
                out.writeInt(petId);
                out.writeByte(43);
                out.writeByte(2);
            });
        }

        // 2b. Ongoing #37 Tái Tạo Năng Lượng channeling on Pet (exact NRO Pet.useSkill3: channels until full or time up!)
        if (pet.ttnlUntilMs > 0L) {
            final int petId = -Math.abs(master.playerId);
            if (now >= pet.ttnlUntilMs || (pet.hp >= pet.maxHp && pet.mp >= pet.maxMp)) {
                pet.ttnlUntilMs = 0L;
                z.broadcast(18, out -> {
                    out.writeInt(petId);
                    out.writeByte(21);
                    out.writeByte(1);
                });
                syncPetHpMpToZone(z, master);
                sendPetStatsOnly(master.conn, master);
            } else {
                if (now - pet.lastTtnlTickMs >= 1000L) {
                    pet.lastTtnlTickMs = now;
                    int slv = 1;
                    if (pet.skillSlots[2][0] == 37) slv = Math.max(1, pet.skillSlots[2][1]);
                    long pct = 8L + slv * 2L;
                    pet.hp = Math.min(pet.maxHp, pet.hp + Math.max(25L, pet.maxHp * pct / 100L));
                    pet.mp = Math.min(pet.maxMp, pet.mp + Math.max(25L, pet.maxMp * pct / 100L));
                    syncPetHpMpToZone(z, master);
                    sendPetStatsOnly(master.conn, master);
                }
                return;
            }
        }

        // 3. Ask Master for Senzu Bean when HP/KI < 20% or Stamina <= 0 (exact NRO Pet.askPea)
        if (pet.stamina <= 0 || pet.hp * 100L < pet.maxHp * 20L || pet.mp * 100L < pet.maxMp * 18L) {
            askPeaFromMaster(z, master, now);
        }
        // Natural passive regen every 5.0s (50 ticks @ 100ms)
        if (tickCounter % 50 == 0 && (pet.hp < pet.maxHp || pet.mp < pet.maxMp)) {
            pet.hp = Math.min(pet.maxHp, pet.hp + Math.max(20L, pet.maxHp / 40L));
            pet.mp = Math.min(pet.maxMp, pet.mp + Math.max(20L, pet.maxMp / 30L));
            syncPetHpMpToZone(z, master);
            sendPetStatsOnly(master.conn, master);
        }

        DataMain.MapDef md = DataMain.MAPS.get(z.mapId);
        if (pet.x == 0f && pet.y == 0f) {
            pet.x = master.x - 46f;
            pet.y = master.y;
        }

        double masterDist = Math.hypot(master.x - pet.x, master.y - pet.y);

        // 4. Smart Multi-Target Combat AI (1000px Tấn công / 300px Bảo vệ + Instant Teleport + Flying Mobs + Revenge Target):
        //    - Tấn công (status == 1): Sweeps ALL living mobs (ground & flying) within 1000px around Master, teleporting rapidly from mob to mob!
        //    - Bảo vệ   (status == 2): Sweeps ALL living mobs (ground & flying) within 300px around Master, returning beside Master when clear!
        //    - Revenge Priority: If a Player or Boss attacks Master, shouts "Ngươi làm ta nổi giận rồi, <tên>" and drops all mobs
        //      to focus that attacker within 1000px (Tấn công) or 300px (Bảo vệ)!
        if ((pet.status == 1 || pet.status == 2) && master.hp > 0L && pet.stamina > 0) {
            final float scanRadius = (pet.status == 1) ? ATTACK_SCAN_RADIUS : PROTECT_SCAN_RADIUS;
            final float maxLeash   = (pet.status == 1) ? ATTACK_LEASH_COMBAT : PROTECT_LEASH_COMBAT;

            // 4.0 Outer leash safety: only pull back if Pet wandered beyond maxLeash (1080px ATTACK / 335px PROTECT)
            if (masterDist > maxLeash) {
                pet.meleeContactTargetKey = 0;
                if (now - pet.lastAttackMs >= pet.lastCastAnimLockMs) {
                    float followX = master.x + (pet.x <= master.x ? -48f : 48f);
                    if (masterDist > 360.0 && now - pet.lastTeleportMs >= PET_TELEPORT_CD_MS) {
                        float masterSurfY = md != null ? (md.findSurfaceBelow(followX, master.y + 60f) + 68f) : master.y;
                        boolean masterHigh = master.isFlying && (master.y - masterSurfY) > 75f;
                        teleportPetToExactPos(z, master, md, followX, masterHigh ? master.y : masterSurfY, masterHigh, 0, now);
                    } else {
                        movePetSmoothly(z, master, md, followX, master.y, true, now);
                    }
                }
                return;
            }

            // 4a. Check Slot 2 #37 Tái Tạo Năng Lượng first when HP <= 25% or KI <= 25%
            if ((pet.hp * 100L <= pet.maxHp * 25L || pet.mp * 100L <= pet.maxMp * 25L)
                && pet.skillSlots[2][0] == 37
                && isPetSkillCooldownReady(pet, 37, now)) {
                ensurePetGroundedBeforeCast(z, master, md);
                executePetSkillCast(z, master, 37, null, null, null, now);
                return;
            }

            // 4b. Check Slot 3 Ultimate Buffs (#7 Biến khỉ, #43 Đẻ trứng, #16 Khiên NL)
            int ultSid = pet.skillSlots[3][0];
            if (ultSid > 0 && isPetSkillCooldownReady(pet, ultSid, now) && now - pet.lastAttackMs >= 260L) {
                boolean shouldCastUlt = (ultSid == 7 && !pet.isMonkey)
                    || (ultSid == 16 && now >= pet.shieldUntilMs)
                    || (ultSid == 43 && now >= pet.mobMeUntilMs);
                if (shouldCastUlt) {
                    if (hasPetManaForSkill(pet, ultSid)) {
                        ensurePetGroundedBeforeCast(z, master, md);
                        executePetSkillCast(z, master, ultSid, null, null, null, now);
                        return;
                    } else {
                        askPeaFromMaster(z, master, now);
                    }
                }
            }

            // 4c. Target Acquisition:
            //   Priority 1: Revenge Target (Player or Boss who attacked Master, within 1000px / 300px around Master!)
            //   Priority 2: All Living Mobs (ground, multi-ledge, AND flying) within 1000px / 300px around Master!
            //   Priority 3: Active Boss fallback within 1000px / 300px if no mobs remain or Master is actively hitting Boss!
            BossAiManager.BossRuntime targetBoss = null;
            PlayerAccount targetPlayer = null;
            GameWorld.LiveMob targetMob = null;

            if (pet.revengeTargetActorId > 0) {
                if (now >= pet.revengeUntilMs) {
                    pet.revengeTargetActorId = 0;
                    pet.revengeUntilMs = 0L;
                } else if (pet.revengeTargetActorId >= 100_000) {
                    BossAiManager.BossRuntime revBoss = BossAiManager.findAttackableBossInZone(z, pet.revengeTargetActorId);
                    if (revBoss != null && Math.hypot(revBoss.actor.x - master.x, revBoss.actor.y - master.y) <= scanRadius) {
                        targetBoss = revBoss;
                        pet.revengeUntilMs = Math.max(pet.revengeUntilMs, now + 15_000L);
                    }
                } else {
                    PlayerAccount revPl = GameWorld.findPlayerInZone(z, pet.revengeTargetActorId);
                    if (revPl == null || revPl.hp <= 0L) {
                        pet.revengeTargetActorId = 0;
                        pet.revengeUntilMs = 0L;
                    } else if (GameWorld.canPlayerAttackPlayer(master, revPl, now)
                               && Math.hypot(revPl.x - master.x, revPl.y - master.y) <= scanRadius) {
                        targetPlayer = revPl;
                        pet.revengeUntilMs = Math.max(pet.revengeUntilMs, now + 15_000L);
                    }
                }
            }

            if (targetBoss == null && targetPlayer == null) {
                double bestMobScore = Double.MAX_VALUE;
                GameWorld.LiveMob dummyFallback = null;
                double bestDummyDist = Double.MAX_VALUE;
                int petNegId = -Math.abs(master.playerId);

                for (GameWorld.LiveMob m : z.mobs) {
                    if (m == null || m.hp <= 0L || m.isWorldBoss) continue;
                    double dMaster = Math.hypot(m.x - master.x, m.y - master.y);
                    if (dMaster > scanRadius) continue;

                    double dPet = Math.hypot(m.x - pet.x, m.y - pet.y);
                    if (m.templateId == 95) {
                        if (dPet < bestDummyDist) {
                            bestDummyDist = dPet;
                            dummyFallback = m;
                        }
                        continue;
                    }
                    double score = dPet;
                    if (m.mobId == pet.lastTargetMobId) {
                        score -= 55.0; // Finish current live mob cleanly; switches instantly once m.hp <= 0!
                    }
                    if (pet.status == 2 && m.aggroPlayerId == master.playerId) {
                        score -= 120.0; // Bảo vệ prioritizes mobs attacking Master
                    } else if (m.aggroPlayerId == petNegId) {
                        score -= 35.0;
                    }
                    if (score < bestMobScore) {
                        bestMobScore = score;
                        targetMob = m;
                    }
                }

                // Fallback to active Boss in scanRadius if Master is hitting it or no field mobs are alive in range
                if (targetMob == null || (master.lastHitBossId > 0 && now < master.lastHitBossUntilMs)) {
                    if (master.lastHitBossId > 0 && now < master.lastHitBossUntilMs) {
                        BossAiManager.BossRuntime hitBr = BossAiManager.findAttackableBossInZone(z, master.lastHitBossId);
                        if (hitBr != null && Math.hypot(hitBr.actor.x - master.x, hitBr.actor.y - master.y) <= scanRadius) {
                            targetBoss = hitBr;
                            targetMob = null;
                        }
                    }
                    if (targetBoss == null && targetMob == null) {
                        double bestBossDist = Double.MAX_VALUE;
                        for (BossAiManager.BossRuntime br : BossAiManager.findAttackableBossesNear(z, master.x, master.y, scanRadius)) {
                            double dPet = Math.hypot(br.actor.x - pet.x, br.actor.y - pet.y);
                            if (dPet < bestBossDist) {
                                bestBossDist = dPet;
                                targetBoss = br;
                            }
                        }
                    }
                }
                if (targetBoss == null && targetMob == null && dummyFallback != null) {
                    targetMob = dummyFallback;
                }
            }

            if (targetBoss != null || targetPlayer != null || targetMob != null) {
                float tx = targetBoss != null ? targetBoss.actor.x : (targetPlayer != null ? targetPlayer.x : targetMob.x);
                float rawTy = targetBoss != null ? targetBoss.actor.y : (targetPlayer != null ? targetPlayer.y : targetMob.y);
                float groundAtTargetY = md != null ? (md.findSurfaceBelow(tx, rawTy + 65f) + 68f) : rawTy;
                boolean targetAirborne = false;
                if (targetMob != null) {
                    DataMain.MobTemplateDef mtpl = DataMain.MOBS.get(targetMob.templateId);
                    if ((mtpl != null && mtpl.moveType == 2) || (rawTy - groundAtTargetY) > 52f) {
                        targetAirborne = true;
                    }
                } else if (targetBoss != null) {
                    if (targetBoss.actor.isFlying || (rawTy - groundAtTargetY) > 52f) {
                        targetAirborne = true;
                    }
                } else if (targetPlayer != null) {
                    if (targetPlayer.isFlying || (rawTy - groundAtTargetY) > 52f) {
                        targetAirborne = true;
                    }
                }
                float ty = targetAirborne ? Math.max(groundAtTargetY, rawTy) : groundAtTargetY;

                int contactKey = targetBoss != null ? (1_000_000 + targetBoss.actor.playerId)
                    : (targetPlayer != null ? (2_000_000 + targetPlayer.playerId) : targetMob.mobId);
                boolean switchedMob = (targetMob != null && pet.lastTargetMobId != 0 && pet.lastTargetMobId != targetMob.mobId);
                pet.lastTargetMobId = (targetMob != null) ? targetMob.mobId : 0;

                double dx = Math.abs(tx - pet.x);
                double dy = Math.abs(ty - pet.y);
                double dist = Math.hypot(dx, dy);
                boolean wallBlocked = md != null && md.hasSolidObstacleBetween(pet.x, pet.y - 25f, tx, ty - 25f);

                int specSid = pet.skillSlots[2][0];
                int beamSid = pet.skillSlots[1][0];
                int meleeSid = pet.skillSlots[0][0] > 0 ? pet.skillSlots[0][0] : defaultMeleeForPlanet(pet.classId);

                boolean hasBeamSkill = (beamSid > 0);
                boolean canPayBeamKi = hasBeamSkill && hasPetManaForSkill(pet, beamSid);

                // =========================================================================================
                // MODE A: ĐÃ MỞ CHIÊU 2 (CHƯỞNG) VÀ ĐỦ KI -> DÙNG CHƯỞNG (500px, CD 1.0s) FARM LÀ CHÍNH!
                //  - Đứng giữ khoảng cách xả Chưởng liên tục mỗi 1.0s như NRO (TUYỆT ĐỐI không áp sát đấm xen kẽ!).
                //  - Chỉ dịch chuyển / di chuyển tới cự ly tầm xa (~260px, nằm gọn trong tầm 500px) khi mục tiêu
                //    ở ngoài 500px, là quái bay lệch độ cao > 195px, hoặc bị tường cứng chắn tia chưởng!
                // =========================================================================================
                if (hasBeamSkill && canPayBeamKi) {
                    pet.meleeContactTargetKey = 0;
                    boolean inBeamEnvelope = (dist <= NRO_SKILL2_RANGE) && (dy <= 195.0) && !wallBlocked;

                    if (!inBeamEnvelope) {
                        if (now - pet.lastTeleportMs >= PET_TELEPORT_CD_MS
                            && now - pet.lastAttackMs >= Math.min(260L, pet.lastCastAnimLockMs)) {
                            teleportPetNearTarget(z, master, md, tx, rawTy, groundAtTargetY, targetAirborne, scanRadius, 0, BEAM_STANDOFF_GAP_X, now);
                            dx = Math.abs(tx - pet.x);
                            dy = Math.abs(ty - pet.y);
                            dist = Math.hypot(dx, dy);
                            wallBlocked = md != null && md.hasSolidObstacleBetween(pet.x, pet.y - 25f, tx, ty - 25f);
                            inBeamEnvelope = (dist <= NRO_SKILL2_RANGE) && (dy <= 195.0) && !wallBlocked;
                        }
                        if (!inBeamEnvelope) {
                            if (now - pet.lastAttackMs >= pet.lastCastAnimLockMs) {
                                float standoffX = tx + (pet.x <= tx ? -280f : 280f);
                                movePetSmoothly(z, master, md, standoffX, ty, targetAirborne, now);
                            }
                            return;
                        }
                    }

                    if (now - pet.lastAttackMs < pet.lastCastAnimLockMs) {
                        return;
                    }

                    // Support #3 Thái Dương Hạ San if unlocked & target happens to be within 220px
                    if (specSid == 3 && isPetSkillCooldownReady(pet, 3, now) && dist <= 220.0) {
                        boolean alreadyBlinded = targetBoss != null ? (now < targetBoss.actor.blindUntilMs)
                            : (targetPlayer != null ? (now < targetPlayer.blindUntilMs) : (now < targetMob.blindUntilMs));
                        if (!alreadyBlinded && hasPetManaForSkill(pet, 3)) {
                            preparePetStanceBeforeCast(z, master, md, targetAirborne);
                            executePetSkillCast(z, master, 3, targetBoss, targetPlayer, targetMob, now);
                            return;
                        }
                    }

                    // Fire Chưởng every 1.0s from range; while 1.0s CD ticks, hold stance cleanly without rushing into melee!
                    if (isPetSkillCooldownReady(pet, beamSid, now)) {
                        preparePetStanceBeforeCast(z, master, md, targetAirborne);
                        executePetSkillCast(z, master, beamSid, targetBoss, targetPlayer, targetMob, now);
                    }
                    return;
                }

                // =========================================================================================
                // MODE B: CHƯA CÓ CHIÊU 2, HOẶC KHÔNG ĐỦ KI DÙNG CHIÊU 2 -> ÁP SÁT ĐẤM NHƯ CHƯA CÓ CHIÊU 2!
                // =========================================================================================
                if (hasBeamSkill && !canPayBeamKi) {
                    askPeaFromMaster(z, master, now);
                }
                if (!hasPetManaForSkill(pet, meleeSid)) {
                    askPeaFromMaster(z, master, now);
                    return;
                }

                boolean shouldTeleportMelee = (dist > 125.0) || (switchedMob && dist > 62.0) || (dy > 56.0) || wallBlocked;
                if (shouldTeleportMelee
                    && now - pet.lastTeleportMs >= PET_TELEPORT_CD_MS
                    && now - pet.lastAttackMs >= Math.min(260L, pet.lastCastAnimLockMs)) {
                    teleportPetNearTarget(z, master, md, tx, rawTy, groundAtTargetY, targetAirborne, scanRadius, contactKey, 36f, now);
                    dx = Math.abs(tx - pet.x);
                    dy = Math.abs(ty - pet.y);
                    dist = Math.hypot(dx, dy);
                }

                if (now - pet.lastAttackMs < pet.lastCastAnimLockMs) {
                    return;
                }

                // Slot 2 #3 Thái Dương Hạ San
                if (specSid == 3 && isPetSkillCooldownReady(pet, 3, now) && dist <= 220.0) {
                    boolean alreadyBlinded = targetBoss != null ? (now < targetBoss.actor.blindUntilMs)
                        : (targetPlayer != null ? (now < targetPlayer.blindUntilMs) : (now < targetMob.blindUntilMs));
                    if (!alreadyBlinded && hasPetManaForSkill(pet, 3)) {
                        preparePetStanceBeforeCast(z, master, md, targetAirborne);
                        executePetSkillCast(z, master, 3, targetBoss, targetPlayer, targetMob, now);
                        return;
                    }
                }

                // Slot 2 #44 Liên hoàn (if enough KI, otherwise falls through to Skill 1 Melee!)
                if (specSid == 44 && isPetSkillCooldownReady(pet, 44, now) && hasPetManaForSkill(pet, 44)) {
                    if (dx <= NRO_SKILL1_RANGE_X && dy <= NRO_SKILL1_RANGE_Y) {
                        preparePetStanceBeforeCast(z, master, md, targetAirborne);
                        broadcastExactPetPos(z, master);
                        executePetSkillCast(z, master, 44, targetBoss, targetPlayer, targetMob, now);
                        pet.lastSkillUseMs.put(meleeSid, now);
                        return;
                    } else {
                        pet.meleeContactTargetKey = 0;
                        float lhStandX = tx + (pet.x <= tx ? -32f : 32f);
                        movePetSmoothly(z, master, md, lhStandX, ty, targetAirborne, now);
                        return;
                    }
                }

                // Close-quarters Melee (Skill 1: #1 Dragon / #38 Demon / #39 Galick, 500ms CD)
                if (dx > NRO_SKILL1_RANGE_X || dy > NRO_SKILL1_RANGE_Y) {
                    pet.meleeContactTargetKey = 0;
                    float meleeStandX = tx + (pet.x <= tx ? -32f : 32f);
                    movePetSmoothly(z, master, md, meleeStandX, ty, targetAirborne, now);
                    return;
                }

                if (pet.meleeContactTargetKey != contactKey) {
                    pet.meleeContactTargetKey = contactKey;
                    preparePetStanceBeforeCast(z, master, md, targetAirborne);
                    broadcastExactPetPos(z, master);
                    return;
                }

                if (isPetSkillCooldownReady(pet, meleeSid, now)) {
                    preparePetStanceBeforeCast(z, master, md, targetAirborne);
                    broadcastExactPetPos(z, master);
                    executePetSkillCast(z, master, meleeSid, targetBoss, targetPlayer, targetMob, now);
                }
                return;
            }
        }

        pet.meleeContactTargetKey = 0;
        pet.lastTargetMobId = 0;
        // 5. Follow Master + moveIdle() when status == 0 (Đi theo) or when no enemies are in range
        if (now - pet.lastAttackMs < pet.lastCastAnimLockMs) {
            return;
        }
        if (masterDist > 72.0) {
            float followX = master.x + (pet.x <= master.x ? -48f : 48f);
            if (masterDist > 380.0 && now - pet.lastTeleportMs >= PET_TELEPORT_CD_MS) {
                float masterSurfY = md != null ? (md.findSurfaceBelow(followX, master.y + 60f) + 68f) : master.y;
                boolean masterHigh = master.isFlying && (master.y - masterSurfY) > 75f;
                teleportPetToExactPos(z, master, md, followX, masterHigh ? master.y : masterSurfY, masterHigh, 0, now);
            } else {
                movePetSmoothly(z, master, md, followX, master.y, true, now);
            }
        } else if (now >= pet.lastIdleMoveMs) {
            pet.lastIdleMoveMs = now + ThreadLocalRandom.current().nextLong(5000L, 8000L);
            float side = (pet.x <= master.x) ? 44f : -44f;
            movePetSmoothly(z, master, md, master.x + side, master.y, master.isFlying, now);
        }
    }

    /** Instant Teleport for Disciple (cmd=79 sub=0 + cmd=16 + cmd=82 -> triggers afterimage aab & sound xm.bn on Client)! */
    private static void teleportPetNearTarget(GameWorld.ZoneInstance z, PlayerAccount master, DataMain.MapDef md,
                                              float tx, float rawTy, float groundSurfY, boolean targetAirborne,
                                              float maxMasterRadius, int contactKey, float desiredGapX, long now) {
        float gapX = Math.max(28f, desiredGapX);
        float side = (master.x <= tx) ? -gapX : gapX;
        float minX = 70f;
        float maxX = md != null ? Math.max(140f, md.pixelW - 70f) : 4000f;
        float cand1 = Math.max(minX, Math.min(maxX, tx + side));
        float cand2 = Math.max(minX, Math.min(maxX, tx - side));

        float destX = cand1;
        float destY;
        if (targetAirborne) {
            destY = Math.max(groundSurfY, md != null ? Math.min(md.pixelH - 85f, rawTy) : rawTy);
        } else if (md != null) {
            float surf1 = md.findSurfaceBelow(cand1, rawTy + 55f) + 68f;
            if (Math.abs(surf1 - groundSurfY) <= 58f && !md.hasSolidObstacleBetween(cand1, surf1 - 25f, tx, groundSurfY - 25f)) {
                destX = cand1;
                destY = surf1;
            } else {
                float surf2 = md.findSurfaceBelow(cand2, rawTy + 55f) + 68f;
                if (Math.abs(surf2 - groundSurfY) <= 58f && !md.hasSolidObstacleBetween(cand2, surf2 - 25f, tx, groundSurfY - 25f)) {
                    destX = cand2;
                    destY = surf2;
                } else {
                    destX = cand1;
                    destY = groundSurfY;
                }
            }
        } else {
            destY = groundSurfY;
        }

        // Keep teleport destination comfortably inside maxMasterRadius + 20px
        double dMaster = Math.hypot(destX - master.x, destY - master.y);
        if (dMaster > maxMasterRadius + 20.0 && dMaster > 1.0) {
            double ratio = (maxMasterRadius + 10.0) / dMaster;
            destX = (float) (master.x + (destX - master.x) * ratio);
            destX = Math.max(minX, Math.min(maxX, destX));
            if (!targetAirborne && md != null) {
                destY = md.findSurfaceBelow(destX, rawTy + 55f) + 68f;
            }
        }
        teleportPetToExactPos(z, master, md, destX, destY, targetAirborne, contactKey, now);
    }

    private static void teleportPetToExactPos(GameWorld.ZoneInstance z, PlayerAccount master, DataMain.MapDef md,
                                              float destX, float destY, boolean flying, int contactKey, long now) {
        if (z == null || master == null || master.pet == null) return;
        PlayerAccount.PetData pet = master.pet;
        final int petId = -Math.abs(master.playerId);
        final float fx = md != null ? Math.max(70f, Math.min(md.pixelW - 70f, destX)) : destX;
        final float fy = md != null ? Math.max(68f, Math.min(md.pixelH - 80f, destY)) : destY;
        pet.x = fx;
        pet.y = fy;
        pet.isFlying = flying;
        pet.lastTeleportMs = now;
        pet.lastMoveMs = now;
        pet.meleeContactTargetKey = contactKey;

        z.broadcast(79, out -> {
            out.writeByte(0);
            out.writeInt(petId);
            out.writeByte(flying ? 1 : 0);
        });
        z.broadcast(16, out -> {
            out.writeInt(petId);
            out.writeFloat(fx);
            out.writeFloat(fy);
        });
        z.broadcast(82, out -> {
            out.writeInt(petId);
            out.writeFloat(fx);
            out.writeFloat(fy);
            out.writeBoolean(flying);
            out.writeBoolean(false);
        });
    }

    /** Keeps Disciple hovering in air when fighting an airborne target, or firmly grounded when fighting a ground target! */
    private static void preparePetStanceBeforeCast(GameWorld.ZoneInstance z, PlayerAccount master, DataMain.MapDef md, boolean targetAirborne) {
        if (z == null || master == null || master.pet == null) return;
        if (targetAirborne) {
            if (!master.pet.isFlying) {
                master.pet.isFlying = true;
                broadcastExactPetPos(z, master);
            }
        } else {
            ensurePetGroundedBeforeCast(z, master, md);
        }
    }

    /** Snaps Disciple onto the ground surface (isFlying = false) whenever standing to cast/shoot if not following an airborne Master! */
    private static void ensurePetGroundedBeforeCast(GameWorld.ZoneInstance z, PlayerAccount master, DataMain.MapDef md) {
        if (z == null || master == null || master.pet == null || md == null) return;
        PlayerAccount.PetData pet = master.pet;
        float masterSurfY = md.findSurfaceBelow(master.x, master.y + 60f) + 68f;
        if (master.isFlying && (master.y - masterSurfY) > 95f) {
            return; // Master is genuinely flying high in the sky
        }
        float surfY = md.findSurfaceBelow(pet.x, pet.y + 75f) + 68f;
        if (pet.isFlying || Math.abs(pet.y - surfY) > 12f) {
            pet.y = surfY;
            pet.isFlying = false;
            broadcastExactPetPos(z, master);
        }
    }

    /** Exact NRO Pet.askPea(): chats to Master (throttled to 10s) so Master / Auto-Đậu feeds a Senzu Bean! */
    private static void askPeaFromMaster(GameWorld.ZoneInstance z, PlayerAccount master, long now) {
        if (z == null || master == null || master.pet == null) return;
        PlayerAccount.PetData pet = master.pet;
        if (now - pet.lastChatMs >= 10_000L) {
            pet.lastChatMs = now;
            broadcastPetChat(z, master, pet.stamina <= 0
                ? "Sư phụ ơi con hết thể lực rồi, cho con đậu thần!"
                : "Sư phụ ơi cho con đậu thần");
        }
    }

    private static void broadcastExactPetPos(GameWorld.ZoneInstance z, PlayerAccount master) {
        if (z == null || master == null || master.pet == null) return;
        final int petId = -Math.abs(master.playerId);
        final float fx = master.pet.x;
        final float fy = master.pet.y;
        final boolean fl = master.pet.isFlying;
        z.broadcast(82, out -> {
            out.writeInt(petId);
            out.writeFloat(fx);
            out.writeFloat(fy);
            out.writeBoolean(fl);
            out.writeBoolean(false);
        });
    }

    private static void movePetSmoothly(GameWorld.ZoneInstance z, PlayerAccount master, DataMain.MapDef md,
                                        float rawX, float targetY, boolean allowAirEngagement, long now) {
        PlayerAccount.PetData pet = master.pet;
        float goalX = md != null ? Math.max(70f, Math.min(md.pixelW - 70f, rawX)) : rawX;
        float goalGroundY = md != null ? (md.findSurfaceBelow(goalX, targetY + 65f) + 68f) : targetY;
        boolean engageInAir = allowAirEngagement && (targetY - goalGroundY) > 52f;
        float goalY = engageInAir ? Math.max(goalGroundY, targetY) : goalGroundY;

        float vecX = goalX - pet.x;
        float vecY = goalY - pet.y;
        float dist = (float) Math.hypot(vecX, vecY);
        if (dist < 1.5f) {
            if (!engageInAir && pet.isFlying) {
                pet.y = goalGroundY;
                pet.isFlying = false;
                broadcastExactPetPos(z, master);
            }
            return;
        }

        // Match Pet step speed 1:1 to Client's real moveSpeed/flySpeed (~650 px/s) so Client & Server never desync!
        float dtSec = (pet.lastMoveMs > 0L) ? Math.max(0.075f, Math.min(0.15f, (now - pet.lastMoveMs) / 1000.0f)) : 0.10f;
        float speedPxPerSec = Math.max(580.0f, (engageInAir ? master.flySpeed : master.moveSpeed) * 10.0f);
        float maxStride = speedPxPerSec * dtSec;

        float dirX = vecX / dist;
        float dirY = vecY / dist;
        float stepX = dist > maxStride ? (pet.x + dirX * maxStride) : goalX;
        float stepY = dist > maxStride ? (pet.y + dirY * maxStride) : goalY;

        float curSurfY = md != null ? (md.findSurfaceBelow(stepX, Math.max(pet.y, goalY) + 65f) + 68f) : stepY;
        boolean blockedWall = md != null && md.hasSolidObstacleBetween(pet.x, pet.y - 30f, stepX, curSurfY - 30f);
        boolean climbHighLedge = !engageInAir && (goalGroundY - curSurfY) > 115f;
        if ((blockedWall || climbHighLedge) && dist > 20f) {
            stepY = Math.max(pet.y, goalY) + 68f;
        }

        boolean flying = engageInAir || blockedWall || climbHighLedge;
        float destX = stepX;
        float destY = flying ? Math.max(curSurfY, stepY) : curSurfY;

        pet.x = destX;
        pet.y = destY;
        pet.isFlying = flying;
        pet.lastMoveMs = now;
        final int petId = -Math.abs(master.playerId);
        // INVARIANT GDD §6.3 #1: 5th boolean of cmd=82 MUST be false so Box2D never drops actor through ground!
        z.broadcast(82, out -> {
            out.writeInt(petId);
            out.writeFloat(destX);
            out.writeFloat(destY);
            out.writeBoolean(flying);
            out.writeBoolean(false);
        });
    }

    public static long getPetSkillCooldownMs(PlayerAccount.PetData pet, int sid, int slv) {
        // Exact NRO Pet.openSkill2(): ALL 3 Slot-1 beams (#33 Kamejoko, #34 Masenko, #35 Antomic)
        // have a FIXED 1000ms (1.0s) cooldown at every level Lv.1..7!
        if (sid == 33 || sid == 34 || sid == 35) {
            return FIXED_PET_BEAM_CD_MS;
        }
        if (WorldConfig.isPlayerMeleeSkill(sid)) {
            return 500L; // Exact NRO Skill 1 ~500ms cooldown on Pet
        }
        if (sid == 44) {
            return 1000L; // #44 Liên hoàn on Pet (1.0s cooldown so it weaves cleanly with Skill 1 / Beam!)
        }
        DataMain.SkillTemplateDef st = DataMain.SKILLS.get(sid);
        DataMain.SkillLevelDef lvDef = st != null ? st.getLevel(slv) : null;
        return lvDef != null ? Math.max(1000L, lvDef.cooldownMs) : 3000L;
    }

    private static boolean isPetSkillCooldownReady(PlayerAccount.PetData pet, int sid, long now) {
        int slv = 1;
        for (int[] pair : pet.skillSlots) {
            if (pair[0] == sid) { slv = Math.max(1, pair[1]); break; }
        }
        long cd = getPetSkillCooldownMs(pet, sid, slv);
        long last = pet.lastSkillUseMs.getOrDefault(sid, 0L);
        return now - last >= cd;
    }

    private static boolean hasPetManaForSkill(PlayerAccount.PetData pet, int sid) {
        int slv = 1;
        for (int[] pair : pet.skillSlots) {
            if (pair[0] == sid) { slv = Math.max(1, pair[1]); break; }
        }
        DataMain.SkillTemplateDef st = DataMain.SKILLS.get(sid);
        DataMain.SkillLevelDef lvDef = st != null ? st.getLevel(slv) : null;
        long mpNeed = 0L;
        if (lvDef != null && lvDef.manaCost > 0) {
            mpNeed = (lvDef.manaType == 2) ? (pet.maxMp * lvDef.manaCost / 100L) : lvDef.manaCost;
        }
        return pet.mp >= mpNeed;
    }

    private static void executePetSkillCast(GameWorld.ZoneInstance z, PlayerAccount master, int skillId,
                                            BossAiManager.BossRuntime targetBoss, PlayerAccount targetPlayer,
                                            GameWorld.LiveMob targetMob, long now) {
        PlayerAccount.PetData pet = master.pet;
        int slv = 1;
        for (int[] pair : pet.skillSlots) {
            if (pair[0] == skillId) { slv = Math.max(1, pair[1]); break; }
        }
        DataMain.SkillTemplateDef st = DataMain.SKILLS.get(skillId);
        DataMain.SkillLevelDef lvDef = st != null ? st.getLevel(slv) : null;
        if (lvDef != null && lvDef.manaCost > 0 && skillId != 37) {
            long mpNeed = (lvDef.manaType == 2) ? (pet.maxMp * lvDef.manaCost / 100L) : lvDef.manaCost;
            pet.mp = Math.max(0L, pet.mp - mpNeed);
        }
        pet.lastSkillUseMs.put(skillId, now);
        pet.lastAttackMs = now;
        pet.lastCastAnimLockMs = (skillId == 33 || skillId == 34 || skillId == 35) ? 620L
            : ((skillId == 40 || skillId == 44) ? 440L : (WorldConfig.isPlayerMeleeSkill(skillId) ? 260L : 550L));
        if (++pet.staminaHitCounter >= 4) {
            pet.staminaHitCounter = 0;
            pet.stamina = Math.max(0, pet.stamina - 1);
        }
        final int petId = -Math.abs(master.playerId);
        final int clampedLv = Math.max(1, Math.min(7, slv));

        // Self-buffs & utility skills
        if (skillId == 7) { // Hóa Khỉ
            pet.isMonkey = true;
            pet.monkeyUntilMs = now + 60_000L + clampedLv * 10_000L;
            PlayerAccount.recalcInlinePetStats(pet);
            pet.hp = pet.maxHp;
            z.broadcast(18, out -> { out.writeInt(petId); out.writeByte(7); out.writeByte(0); });
            GameWorld.schedule(() -> {
                z.broadcast(18, out -> { out.writeInt(petId); out.writeByte(7); out.writeByte(1); });
                broadcastPetAppearanceInZone(z, master);
                sendPetStatsOnly(master.conn, master);
            }, 600L);
            return;
        }
        if (skillId == 16) { // Khiên Năng Lượng
            int durMs = (clampedLv + 2) * 5000;
            pet.shieldUntilMs = now + durMs;
            z.broadcast(18, out -> { out.writeInt(petId); out.writeByte(16); out.writeByte(0); out.writeInt(durMs); });
            return;
        }
        if (skillId == 37) { // Tái Tạo Năng Lượng channel on Pet (channels ~3.5s)
            int durMs = 3500;
            pet.ttnlUntilMs = now + durMs;
            pet.lastTtnlTickMs = now;
            long initPct = 10L + clampedLv * 2L;
            pet.hp = Math.min(pet.maxHp, pet.hp + Math.max(25L, pet.maxHp * initPct / 100L));
            pet.mp = Math.min(pet.maxMp, pet.mp + Math.max(25L, pet.maxMp * initPct / 100L));
            z.broadcast(18, out -> { out.writeInt(petId); out.writeByte(21); out.writeByte(0); out.writeInt(durMs); });
            syncPetHpMpToZone(z, master);
            sendPetStatsOnly(master.conn, master);
            return;
        }
        if (skillId == 46) { // Huýt sáo — buffs Master too!
            int durMs = 30_000;
            int hpBonus = (clampedLv + 3) * 10;
            long oldMax = master.maxHp;
            master.huytSaoUntilMs = now + durMs;
            master.huytSaoHpBonusPct = Math.max(master.huytSaoHpBonusPct, hpBonus);
            master.recalcStats(false);
            master.hp = Math.min(master.maxHp, master.hp + Math.max(0L, master.maxHp - oldMax));
            PacketWriter.sendFullMyPlayerRefresh(master.conn, master);
            z.broadcast(18, out -> {
                out.writeInt(petId);
                out.writeByte(46);
                out.writeByte((byte) clampedLv);
                out.writeInt(3000);
                out.writeByte(1);
                out.writeInt(master.playerId);
            });
            return;
        }
        if (skillId == 3) { // Thái Dương Hạ San
            int blindMs = (clampedLv + 2) * 1000;
            List<GameWorld.LiveMob> hitMobs = new ArrayList<>();
            for (GameWorld.LiveMob m : z.mobs) {
                if (m.hp > 0L && !m.isWorldBoss && Math.hypot(m.x - pet.x, m.y - pet.y) <= 240.0) {
                    m.blindUntilMs = now + blindMs;
                    hitMobs.add(m);
                }
            }
            if (targetBoss != null && !targetBoss.spec.immuneCc && Math.hypot(targetBoss.actor.x - pet.x, targetBoss.actor.y - pet.y) <= 240.0) {
                targetBoss.actor.blindUntilMs = Math.max(targetBoss.actor.blindUntilMs, now + blindMs);
                final int bId = targetBoss.actor.playerId;
                z.broadcast(80, out -> {
                    out.writeByte(4);
                    out.writeByte(0);
                    out.writeInt(bId);
                    out.writeInt(blindMs);
                });
            }
            if (targetPlayer != null && now >= targetPlayer.shieldUntilMs && Math.hypot(targetPlayer.x - pet.x, targetPlayer.y - pet.y) <= 240.0) {
                targetPlayer.blindUntilMs = Math.max(targetPlayer.blindUntilMs, now + blindMs);
                final int pId = targetPlayer.playerId;
                z.broadcast(80, out -> {
                    out.writeByte(4);
                    out.writeByte(0);
                    out.writeInt(pId);
                    out.writeInt(blindMs);
                });
                PacketWriter.sendHudBuffTimers(targetPlayer);
            }
            z.broadcast(18, out -> {
                out.writeInt(petId);
                out.writeByte(3);
                out.writeByte(0);
                out.writeByte(hitMobs.size());
                for (GameWorld.LiveMob hm : hitMobs) {
                    out.writeInt(hm.mobId);
                    out.writeInt(blindMs);
                }
            });
            return;
        }
        if (skillId == 43) { // Đẻ trứng on Pet!
            final int durMs = (60 + (clampedLv - 1) * 20) * 1000;
            pet.mobMeUntilMs = now + durMs;
            z.broadcast(18, out -> {
                out.writeInt(petId);
                out.writeByte(43);
                out.writeByte(0);
                out.writeByte((byte) clampedLv);
                out.writeInt(durMs);
            });
            return;
        }
        if (targetBoss == null && targetPlayer == null && targetMob == null) return;

        // Direct damage attack (Melee #1/#38/#39, Kaioken #40, Liên hoàn #44, or V2 Wave #33/#34/#35)
        int dmgPct = lvDef != null && lvDef.damagePercent > 0 ? lvDef.damagePercent : 120;
        if (skillId == 40) {
            pet.hp = Math.max(1L, pet.hp - Math.max(1L, pet.maxHp / 10L));
        }
        boolean isCrit = pet.isMonkey || ThreadLocalRandom.current().nextInt(1000) < pet.crit;
        double critMult = isCrit ? (1.0 + pet.critDmgPct / 1000.0) : 1.0;
        long rawDmg = Math.max(1L, Math.round(pet.attack * (dmgPct / 100.0) * critMult));

        final boolean hitBoss = (targetBoss != null);
        final boolean hitPlayer = (!hitBoss && targetPlayer != null);
        final boolean hitActor = (hitBoss || hitPlayer);
        final byte primType = (byte) (hitActor ? 1 : 0);
        final int primId = hitBoss ? targetBoss.actor.playerId : (hitPlayer ? targetPlayer.playerId : targetMob.mobId);
        boolean isBeamCast = (skillId == 33 || skillId == 34 || skillId == 35);
        long dealt;
        if (hitBoss) {
            dealt = BossAiManager.applyPlayerHitToBoss(z, master, petId, targetBoss, rawDmg, false, 120, now, skillId, false);
            long petBossExp = Math.max(30L, Math.min(dealt / 2L, 25_000L));
            if (isBeamCast) {
                GameWorld.schedule(() -> addPetExp(z, master, petBossExp), 520L);
            } else {
                addPetExp(z, master, petBossExp);
            }
        } else if (hitPlayer) {
            dealt = GameWorld.applyActorHitToPlayer(z, petId, pet.name, targetPlayer, rawDmg, isCrit, isBeamCast ? 420 : 160, now, false);
            if (targetPlayer.hp <= 0L && pet.revengeTargetActorId == targetPlayer.playerId) {
                pet.revengeTargetActorId = 0;
                pet.revengeUntilMs = 0L;
            }
        } else {
            dealt = GameWorld.applyDirectPetDamageToMob(z, master, targetMob, rawDmg, now, isBeamCast ? 520 : 0);
            if (targetMob.hp <= 0L && pet.lastTargetMobId == targetMob.mobId) {
                pet.lastTargetMobId = 0; // Freed immediately so next 100ms tick teleports straight to next mob!
            }
            long tn = GameWorld.computeNroHitTiemNangPublic(master, targetMob, dealt);
            if (isBeamCast) {
                GameWorld.schedule(() -> addPetExp(z, master, tn), 520L);
            } else {
                addPetExp(z, master, tn);
            }
        }

        final int castSid = skillId;
        final long finalDealt = dealt;
        final byte critByte = (byte) (isCrit ? 1 : 0);
        boolean isV2Wave = (castSid == 33 || castSid == 34 || castSid == 35 || castSid == 40 || castSid == 44);

        z.broadcast(18, out -> {
            out.writeInt(petId);
            out.writeByte(castSid);
            if (isV2Wave) {
                out.writeByte((byte) clampedLv);
            }
            out.writeByte(primType);
            out.writeInt(primId);
            if (hitActor) {
                out.writeByte(0);
                out.writeByte(1);
                out.writeInt(primId);
                out.writeLong(finalDealt);
                out.writeByte(critByte);
            } else {
                out.writeByte(1);
                out.writeInt(primId);
                out.writeLong(finalDealt);
                out.writeByte(critByte);
                out.writeByte(0);
            }
        });
        if (pet.mobMeUntilMs > now) {
            z.broadcast(92, out -> {
                out.writeByte(96);
                out.writeInt(petId);
                out.writeByte(primType);
                out.writeInt(primId);
            });
        }
        syncPetHpMpToZone(z, master);
    }
}
