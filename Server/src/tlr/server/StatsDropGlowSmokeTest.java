package tlr.server;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/**
 * Smoke test xác minh đồng bộ đầy đủ 21 chỉ số thông tin (Bản thân + cmd=53 + Đệ tử)
 * và hiệu ứng nhấp nháy đồ rớt 3 cấp Trắng / Vàng / Đỏ (<= 240 dòng).
 */
public final class StatsDropGlowSmokeTest {
    private static int checks = 0;

    private StatsDropGlowSmokeTest() {}

    private static void check(boolean cond, String msg) {
        if (!cond) throw new IllegalStateException("STATS_DROP_GLOW_SMOKE_FAIL: " + msg);
        checks++;
    }

    private static final class DecodedWireStats {
        long aj, at, an;
        int[] bc = new int[6];
    }

    private static DecodedWireStats decodePlayerDivery(byte[] raw) throws Exception {
        DecodedWireStats s = new DecodedWireStats();
        try (DataInputStream dis = new DataInputStream(new ByteArrayInputStream(raw))) {
            boolean full = dis.readBoolean();
            check(full, "Gói tin kiểm tra phải bật isFullData=true");
            dis.readInt(); // playerId
            dis.readUTF(); // name
            dis.readUTF(); // subtitle
            for (int i = 0; i < 5; i++) dis.readInt(); // avatar..petBoomTemplateId
            dis.readBoolean(); // petBoomActive
            dis.readInt(); // backpackTemplateId
            dis.readFloat(); dis.readFloat(); // x, y
            dis.readByte(); // classId
            dis.readInt(); // level
            dis.readLong(); dis.readLong(); dis.readInt(); // exp, maxExp, tiemNang
            dis.readLong(); dis.readLong(); dis.readLong(); dis.readLong(); // move, fly, hp, maxHp
            dis.readInt(); dis.readInt(); dis.readInt(); // 0, stamina, maxStamina
            dis.readLong(); dis.readLong(); dis.readLong(); // mp, maxMp, attack
            s.aj = dis.readLong(); // mpRegen
            dis.readLong(); // defense
            s.at = dis.readLong(); // packedCombatPct
            s.an = dis.readLong(); // packedRegen30s
            dis.readLong(); dis.readLong(); dis.readLong(); // dodge, crit, critDmgPct
            dis.readLong(); dis.readLong(); // hpRegen x2
            dis.readLong(); dis.readLong(); dis.readLong(); dis.readLong(); // power, 0, tiemNang, nroHpg
            dis.readInt(); dis.readInt(); // nroMpg, nroDameg
            for (int i = 1; i <= 5; i++) dis.readInt(); // bb[1..5]
            for (int i = 1; i <= 5; i++) s.bc[i] = dis.readInt(); // bc[1..5]
        }
        return s;
    }

    private static void verifyWireStatsMatches(DecodedWireStats w, PlayerAccount p, String tag) {
        check(w.aj == p.mpRegen, tag + ": slot aj phải khớp mpRegen=" + p.mpRegen + ", got=" + w.aj);
        int bonusExpPct = (int) (w.at & 0xFFFFL);
        int bonusGoldPct = (int) ((w.at >>> 16) & 0xFFFFL);
        int pierceMeleePct = (int) ((w.at >>> 32) & 0xFFFFL);
        int pierceKiPct = (int) ((w.at >>> 48) & 0xFFFFL);
        check(bonusExpPct == p.bonusExpPct, tag + ": at[0] bonusExpPct sai: " + bonusExpPct + " vs " + p.bonusExpPct);
        check(bonusGoldPct == p.bonusGoldPct, tag + ": at[1] bonusGoldPct sai: " + bonusGoldPct + " vs " + p.bonusGoldPct);
        check(pierceMeleePct == p.pierceMeleePct, tag + ": at[2] pierceMeleePct sai: " + pierceMeleePct + " vs " + p.pierceMeleePct);
        check(pierceKiPct == p.pierceKiPct, tag + ": at[3] pierceKiPct sai: " + pierceKiPct + " vs " + p.pierceKiPct);
        int regen30sHp = (int) (w.an & 0xFFFFL);
        int regen30sKi = (int) ((w.an >>> 16) & 0xFFFFL);
        check(regen30sHp == p.regen30sHpPct, tag + ": an[0] regen30sHpPct sai: " + regen30sHp + " vs " + p.regen30sHpPct);
        check(regen30sKi == p.regen30sKiPct, tag + ": an[1] regen30sKiPct sai: " + regen30sKi + " vs " + p.regen30sKiPct);
        check((w.bc[5] & 0xFFFF) == p.dodgePct, tag + ": bc5 low dodgePct sai");
        check(((w.bc[5] >>> 16) & 0xFFFF) == p.bonusGoldPct, tag + ": bc5 high bonusGoldPct sai");
    }

    public static int runAll(Path rootDir) throws Exception {
        checks = 0;
        if (DataMain.ITEMS.isEmpty()) {
            DataMain.loadAll(rootDir.resolve("Server/data/versions"), rootDir.resolve("Server/data/studio-overrides.json"));
            WorldConfig.buildWorld();
        }
        verifyPlayerInspectAndPetStats();
        verifyDropGlowTierEncoding();
        verifyClientStaticContracts(rootDir);
        return checks;
    }

    private static void verifyPlayerInspectAndPetStats() throws Exception {
        PlayerAccount p = new PlayerAccount();
        p.username = "__smoke_stats_glow_u__";
        p.initCharacter("StatsTester", 1);
        p.playerId = 88991;
        p.level = 50;
        p.hasCharacter = true;
        PlayerAccount.ItemInst armor = PlayerAccount.createStandardEquipItem(1);
        int[] gems = {
            ForgeConfig.SOUL_EXP, ForgeConfig.SOUL_GOLD, ForgeConfig.SOUL_PIERCE_MELEE,
            ForgeConfig.SOUL_PIERCE_KI, ForgeConfig.SOUL_REFLECT, ForgeConfig.SOUL_LEECH_HP,
            ForgeConfig.SOUL_LEECH_KI, ForgeConfig.DRAGON_BALL_1, ForgeConfig.DRAGON_BALL_4,
            ForgeConfig.DRAGON_BALL_5
        };
        for (int g : gems) armor.socketSouls.add(new PlayerAccount.ItemInst(g, 1));
        p.bodyItems[0] = armor;
        p.recalcStats(true);

        check(p.dodgePct > 0 && p.mpRegen > 0 && p.bonusExpPct > 0 && p.bonusGoldPct > 0
            && p.pierceMeleePct > 0 && p.pierceKiPct > 0 && p.regen30sHpPct > 0 && p.regen30sKiPct > 0,
            "Nhân vật test phải có đủ >0 các chỉ số chiến đấu/hồi phục/farm");

        ByteArrayOutputStream selfBaos = new ByteArrayOutputStream(256);
        try (DataOutputStream out = new DataOutputStream(selfBaos)) {
            PacketWriter.writePlayerDataDivery(out, p, true, (byte) 0);
            out.flush();
        }
        verifyWireStatsMatches(decodePlayerDivery(selfBaos.toByteArray()), p, "Self");

        PlayerAccount.ACCOUNTS.put(p.username, p);
        try {
            PlayerAccount found = PrivateChatInspectManager.resolveInspectTarget(null, p.playerId);
            check(found == p, "cmd=53 resolveInspectTarget phải tìm đúng nhân vật");
            found.recalcStats(true);
            ByteArrayOutputStream inspBaos = new ByteArrayOutputStream(256);
            try (DataOutputStream out = new DataOutputStream(inspBaos)) {
                PacketWriter.writePlayerDataDivery(out, found, true, (byte) 0);
                out.writeInt(0);
                out.writeByte(found.bodyItems.length);
                for (int i = 0; i < found.bodyItems.length; i++) {
                    PlayerAccount.ItemInst it = (i < FeatureFlags.ACTIVE_EQUIP_SLOTS) ? found.bodyItems[i] : null;
                    PacketWriter.writeItem(out, it);
                }
                out.flush();
            }
            verifyWireStatsMatches(decodePlayerDivery(inspBaos.toByteArray()), found, "Inspect53");
        } finally {
            PlayerAccount.ACCOUNTS.remove(p.username);
        }

        p.pet.exists = true;
        p.pet.classId = 4;
        p.pet.level = 20;
        p.pet.bodyItems[0] = armor;
        PlayerAccount petView = PetManager.buildPetAccountView(p, false);
        check(petView.mpRegen > 0 && petView.bonusExpPct > 0 && petView.bonusGoldPct > 0
            && petView.pierceMeleePct > 0 && petView.pierceKiPct > 0
            && petView.regen30sHpPct > 0 && petView.regen30sKiPct > 0 && petView.dodgePct > 0,
            "buildPetAccountView phải copy đủ chỉ số từ PetData");
        ByteArrayOutputStream petBaos = new ByteArrayOutputStream(256);
        try (DataOutputStream out = new DataOutputStream(petBaos)) {
            PacketWriter.writePlayerDataDivery(out, petView, true, (byte) 0);
            out.flush();
        }
        verifyWireStatsMatches(decodePlayerDivery(petBaos.toByteArray()), petView, "Pet100");
    }

    private static void verifyDropGlowTierEncoding() {
        long now = System.currentTimeMillis();
        for (int q = 0; q <= 2; q++) {
            GameWorld.GroundDrop eq = new GameWorld.GroundDrop();
            eq.templateId = 1; // Áo tân thủ (type=1)
            eq.equipQuality = q;
            eq.expireAtMs = now + 60_000L;
            int tier = MobDropPickupManager.resolveDropGlowTier(eq);
            int enc = MobDropPickupManager.encodeDropTimeWithTier(eq, now);
            check(tier == q && (enc % 10) == q, "Trang bị quality=" + q + " phải ra tier=" + q + ", enc=" + enc);
        }
        int[] normalIds = { 170, 117, 182, 103 };
        for (int nid : normalIds) {
            GameWorld.GroundDrop item = new GameWorld.GroundDrop();
            item.templateId = nid;
            item.equipQuality = 2; // vật phẩm thường luôn ép về tier 0
            item.expireAtMs = now + 60_000L;
            int tier = MobDropPickupManager.resolveDropGlowTier(item);
            int enc = MobDropPickupManager.encodeDropTimeWithTier(item, now);
            check(tier == 0 && (enc % 10) == 0, "Vật phẩm thường #" + nid + " phải luôn tier 0");
        }
    }

    private static void verifyClientStaticContracts(Path rootDir) throws Exception {
        Path cli = rootDir.resolve("Client").resolve("patch_src");
        String aokSrc = Files.readString(cli.resolve("aok.java"), StandardCharsets.UTF_8);
        String agaSrc = Files.readString(cli.resolve("aga.java"), StandardCharsets.UTF_8);
        String aajSrc = Files.readString(cli.resolve("aaj.java"), StandardCharsets.UTF_8);
        List<String> aalLines = Files.readAllLines(cli.resolve("aal.java"), StandardCharsets.UTF_8);
        String aalSrc = String.join("\n", aalLines);
        List<String> glowLines = Files.readAllLines(cli.resolve("DropGlowHelper.java"), StandardCharsets.UTF_8);
        String glowSrc = String.join("\n", glowLines);

        check(aokSrc.contains("ROW_COUNT = 21") && aokSrc.contains("- Né tránh") && aokSrc.contains("- Xuyên giáp")
            && aokSrc.contains("- Xuyên chưởng") && aokSrc.contains("- Hồi HP") && aokSrc.contains("- Hồi KI")
            && aokSrc.contains("- TNSM") && aokSrc.contains("- Vàng rớt từ quái")
            && aokSrc.contains("dodgePct + \"%\"") && !aokSrc.contains("src.am")
            && !aokSrc.contains("liveCopy.am") && aokSrc.contains("Arrays.fill(this.liveCopy.bc, 0)"),
            "aok.java thiếu trường mới, Arrays.fill(bc) hoặc vẫn dùng biến am thừa");
        check(agaSrc.contains("p.t.z = this.aj") && agaSrc.contains("p.t.aa = this.at") && agaSrc.contains("p.t.u = this.an"),
            "aga.java chưa đồng bộ aj/at/an sang aih");
        check(aajSrc.contains("getDropQualityTier()") && aajSrc.contains("this.u % 10"),
            "aaj.java thiếu getDropQualityTier()");
        check(aalLines.size() <= 160 && aalSrc.contains("DropGlowHelper.renderDropGlow")
            && aalSrc.contains("DropGlowHelper.renderDropOverlay"),
            "aal.java vượt 160 dòng hoặc thiếu DropGlowHelper.renderDropGlow / renderDropOverlay");
        check(glowLines.size() <= 300 && glowSrc.contains("isManaged()") && glowSrc.contains("return true")
            && glowSrc.contains("disposePixmap()") && glowSrc.contains("acx.a(113)")
            && glowSrc.contains("builtFromRealAsset") && glowSrc.contains("nextUpgradeCheckMs")
            && glowSrc.contains("loadedRealAsset") && glowSrc.contains("tier == 2") && glowSrc.contains("0.16f")
            && glowSrc.contains("renderDropOverlay") && glowSrc.contains("GL20.GL_ONE")
            && glowSrc.contains("setBlendFunctionSeparate") && glowSrc.contains("beamAcx")
            && glowSrc.contains("sparkleAcx"),
            "DropGlowHelper.java thiếu managed TextureData, Additive/LootBeam/FrontSparkle, tự nâng cấp 700113.png hoặc vượt 300 dòng");
        String mainSrc = Files.readString(rootDir.resolve("Server/src/tlr/server/TlrServerMain.java"), StandardCharsets.UTF_8);
        check(mainSrc.contains("targetPl.recalcStats(false)"),
            "TlrServerMain.java fallback cmd=53 thiếu targetPl.recalcStats(false)");
    }
}
