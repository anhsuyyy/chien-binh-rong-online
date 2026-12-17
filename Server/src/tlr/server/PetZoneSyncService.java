package tlr.server;

import com.esotericsoftware.kryonet.Connection;

/**
 * Quản lý Đồng bộ gói tin Đệ tử (cmd=99, cmd=100, cmd=25/51/52/65/82/5), dựng PlayerAccount View
 * đủ 5 chỉ số & 11 chỉ số phụ, spawn/despawn và lời thoại Đệ tử trong khu.
 */
final class PetZoneSyncService {
    /** 6 ô trang bị chuẩn NRO: 0=Áo, 1=Quần, 2=Găng, 3=Giày, 4=Cải trang, 8=Linh hồn cải trang đệ tử (#458). */
    public static final int[] PET_STORAGE_SLOTS = new int[]{0, 1, 2, 3, 4, 8};

    private PetZoneSyncService() {}

    static int petActorId(int masterPlayerId) {
        return -Math.abs(masterPlayerId);
    }

    static PlayerAccount buildPetAccountView(PlayerAccount master, boolean forWorldActor) {
        PlayerAccount.PetData pet = master.pet;
        PlayerAccount.recalcInlinePetStats(pet);
        PetProfileGrowthService.checkAutoUnlockSkillMilestones(pet);

        PlayerAccount v = new PlayerAccount();
        v.playerId = -Math.abs(master.playerId);
        String cleanName = (pet.name != null && !pet.name.trim().isEmpty())
            ? pet.name.trim().replace("#", "")
            : ("Đệ tử " + PetProfileGrowthService.getPetSpeciesName(pet));
        v.name = forWorldActor ? ("#" + cleanName) : cleanName;
        v.subtitleName = (pet.isElite ? "Đệ tử Ưu Tú " : "Đệ tử ")
            + PetProfileGrowthService.getPetSpeciesName(pet) + " · " + PetProfileGrowthService.planetName(pet.classId)
            + (pet.isElite ? " (+120% HT)" : " (+100% HT)");
        v.classId = (pet.classId >= 1 && pet.classId <= 5) ? pet.classId : 1;
        v.bossCharDataId = PetProfileGrowthService.getPetCharDataId(pet);
        v.bossAvatarIconId = PetProfileGrowthService.getPetAvatarIconId(pet);
        System.arraycopy(pet.bodyItems, 0, v.bodyItems, 0, Math.min(pet.bodyItems.length, v.bodyItems.length));

        v.level = Math.max(1, Math.min(80, pet.level));
        v.exp = Math.max(0L, pet.exp);
        v.bonusStatPoints = Math.max(0, pet.bonusStatPoints);
        v.tiemNang = PlayerAccount.getPetFreeStatPoints(pet);
        v.allocHpPts = Math.max(0, pet.allocHpPts);
        v.allocKiPts = Math.max(0, pet.allocKiPts);
        v.allocSdPts = Math.max(0, pet.allocSdPts);
        v.allocDefPts = Math.max(0, pet.allocDefPts);
        v.allocCritPts = Math.max(0, pet.allocCritPts);
        v.statSystemV80 = true;
        v.nroHpg = Math.max(400L, pet.nroHpg);
        v.nroMpg = Math.max(400L, pet.nroMpg);
        v.nroDameg = Math.max(20L, pet.nroDameg);
        v.nroDefg = Math.max(2, pet.nroDefg);
        v.nroCritg = Math.max(0, pet.nroCritg);
        v.nroStatsInitialized = true;

        v.hp = Math.max(0L, Math.min(pet.hp, pet.maxHp));
        v.maxHp = Math.max(400L, pet.maxHp);
        v.mp = Math.max(0L, Math.min(pet.mp, pet.maxMp));
        v.maxMp = Math.max(400L, pet.maxMp);
        v.attack = Math.max(20L, pet.attack);
        v.defense = Math.max(0L, pet.defense);
        v.crit = pet.crit;
        v.critDmgPct = pet.critDmgPct;
        v.hpRegen = Math.max(20L, v.maxHp / 40L) + Math.max(0L, pet.hpRegen);
        v.mpRegen = Math.max(20L, v.maxMp / 30L) + Math.max(0L, pet.mpRegen);
        v.bonusExpPct = pet.bonusExpPct;
        v.bonusGoldPct = pet.bonusGoldPct;
        v.bonusExpGoldPct = pet.bonusExpGoldPct;
        v.leechHpPct = pet.leechHpPct;
        v.leechKiPct = pet.leechKiPct;
        v.leechHpKiPct = pet.leechHpKiPct;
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
        v.x = pet.x != 0f ? pet.x : (master.x - PetAiLoopService.FOLLOW_STAND_GAP_X);
        v.y = pet.y != 0f ? pet.y : master.y;
        v.isFlying = pet.isFlying;
        v.isMonkey = pet.isMonkey;
        v.ssjLevel = 0;
        v.pkType = master.pkType;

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
            int defSid = PetProfileGrowthService.defaultMeleeForPlanet(v.classId);
            v.skills.put(defSid, 1);
            firstSkill = defSid;
        }
        v.selectedSkillId = firstSkill;
        return v;
    }

    static boolean isPetVisibleInWorld(PlayerAccount master) {
        return master != null
            && master.pet != null
            && master.pet.exists
            && master.pet.status >= 0
            && master.pet.status <= 2;
    }

    /** Sends cmd=100 sub=0 only (lightweight live EXP / Stamina / Stat refresh). */
    static void sendPetStatsOnly(Connection conn, PlayerAccount master) {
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

    /** Sends cmd=99 (6 Pet equipment slots) + cmd=100 sub=0..3 (stats, passives, status, skill guide) to Master. */
    static void sendPetFullInfo(Connection conn, PlayerAccount master) {
        if (conn == null || !conn.isConnected() || master == null || master.pet == null || !master.pet.exists) {
            return;
        }
        PlayerAccount.PetData pet = master.pet;
        pet.lastInfoSyncMs = System.currentTimeMillis();
        PlayerAccount view = buildPetAccountView(master, false);

        PacketWriter.send(conn, 99, out -> {
            out.writeInt(PET_STORAGE_SLOTS.length);
            for (int sIdx : PET_STORAGE_SLOTS) {
                PlayerAccount.ItemInst it = (sIdx >= 0 && sIdx < pet.bodyItems.length) ? pet.bodyItems[sIdx] : null;
                PacketWriter.writeItem(out, it);
            }
        });
        PacketWriter.send(conn, 100, out -> {
            out.writeByte(0);
            PacketWriter.writePlayerDataDivery(out, view, true, (byte) 0);
        });
        PacketWriter.send(conn, 100, out -> {
            out.writeByte(1);
            out.writeByte(0);
        });
        PacketWriter.send(conn, 100, out -> {
            out.writeByte(2);
            out.writeByte(pet.status);
        });
        String guide = PetProfileGrowthService.buildSkillUnlockGuide(pet);
        PacketWriter.send(conn, 100, out -> {
            out.writeByte(3);
            out.writeBoolean(true);
            out.writeUTF(guide);
        });
    }

    static void spawnPetInZone(GameWorld.ZoneInstance z, PlayerAccount master) {
        if (z == null || !isPetVisibleInWorld(master)) return;
        PlayerAccount.PetData pet = master.pet;
        if (pet.hp <= 0L && pet.reviveAtMs > System.currentTimeMillis()) {
            return;
        }
        despawnPetFromZone(z, master, (byte) 0);
        DataMain.MapDef md = DataMain.MAPS.get(z.mapId);
        float px = PetMovementHelper.resolveSafeFollowX(md, master, -1, PetAiLoopService.FOLLOW_STAND_GAP_X);
        float gy = PetMovementHelper.findFootSurfaceY(md, px, master.y);
        float[] safeXY = PetMovementHelper.clampPetPos(md, px, gy);
        pet.x = safeXY[0];
        pet.y = safeXY[1];
        pet.isFlying = false;
        pet.followingMaster = false;
        pet.masterLandedSinceMs = 0L;
        pet.lastMasterStableY = Float.NaN;
        PetCombatDamageHandler.clearAllPetCc(z, master, false);
        pet.meleeContactTargetKey = 0;
        pet.lastTargetMobId = 0;
        pet.revengeTargetActorId = 0;
        pet.revengeUntilMs = 0L;
        ++pet.pendingFusionSeq;
        pet.pendingFusion = false;
        pet.stuckTargetKey = 0;
        pet.stuckSinceMs = 0L;
        pet.stuckBestDist = Double.MAX_VALUE;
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
        long nowSync = System.currentTimeMillis();
        if (pet.mobMeUntilMs > nowSync && pet.mobMeLevel > 0) {
            final int remMs = (int) Math.max(1000L, pet.mobMeUntilMs - nowSync);
            final byte mLv = (byte) Math.max(1, Math.min(7, pet.mobMeLevel));
            z.broadcast(18, out -> {
                out.writeInt(actorView.playerId); out.writeByte(43); out.writeByte(1); out.writeByte(mLv); out.writeInt(remMs);
            });
        }
        sendPetStatsOnly(master.conn, master);
    }

    static void despawnPetFromZone(GameWorld.ZoneInstance z, PlayerAccount master, byte exitType) {
        if (z == null || master == null) return;
        if (master.pet != null) {
            ++master.pet.pendingFusionSeq;
            master.pet.pendingFusion = false;
            PetCombatDamageHandler.clearAllPetCc(z, master, false);
        }
        final int petActorId = -Math.abs(master.playerId);
        z.broadcast(51, out -> {
            out.writeInt(petActorId);
            out.writeByte(exitType);
        });
    }

    static void sendExistingPetsToJoiningPlayer(Connection conn, GameWorld.ZoneInstance z, PlayerAccount joiner) {
        if (conn == null || z == null) return;
        long nowSync = System.currentTimeMillis();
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
                if (other.pet.mobMeUntilMs > nowSync && other.pet.mobMeLevel > 0) {
                    final int remMs = (int) Math.max(1000L, other.pet.mobMeUntilMs - nowSync);
                    final byte mLv = (byte) Math.max(1, Math.min(7, other.pet.mobMeLevel));
                    PacketWriter.send(conn, 18, out -> {
                        out.writeInt(actorView.playerId); out.writeByte(43); out.writeByte(1); out.writeByte(mLv); out.writeInt(remMs);
                    });
                }
            }
        }
    }

    static void syncPetHpMpToZone(GameWorld.ZoneInstance z, PlayerAccount master) {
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

    static void broadcastPetAppearanceInZone(GameWorld.ZoneInstance z, PlayerAccount master) {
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

    static void broadcastPetChat(GameWorld.ZoneInstance z, PlayerAccount master, String text) {
        if (z == null || master == null || text == null || text.isEmpty()) return;
        final int petId = -Math.abs(master.playerId);
        z.broadcast(5, out -> {
            out.writeByte(0);
            out.writeInt(petId);
            out.writeUTF(text);
        });
    }

    static String stripColorTagsAndPrefix(String raw) {
        if (raw == null) return "";
        String s = raw.replaceAll("\\[[^\\]]*\\]", "").trim();
        while (s.startsWith("#")) {
            s = s.substring(1).trim();
        }
        return s;
    }

    static void askPeaFromMaster(GameWorld.ZoneInstance z, PlayerAccount master, long now) {
        if (z == null || master == null || master.pet == null) return;
        PlayerAccount.PetData pet = master.pet;
        if (now - pet.lastChatMs >= 10_000L) {
            pet.lastChatMs = now;
            broadcastPetChat(z, master, pet.stamina <= 0
                ? "Sư phụ ơi con hết thể lực rồi, cho con đậu thần!"
                : "Sư phụ ơi cho con đậu thần");
        }
    }

    static void broadcastExactPetPos(GameWorld.ZoneInstance z, PlayerAccount master) {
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
}
