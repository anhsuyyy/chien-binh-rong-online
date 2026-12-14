package tlr.server;

import java.text.Normalizer;
import java.util.Locale;

/**
 * Quản lý Trạng thái Đệ tử (0=Đi theo, 1=Tấn công, 2=Bảo vệ, 3=Về nhà, 4=Hợp thể),
 * Lệnh chat NRO ("di theo", "tan cong", "bao ve", "ve nha", "hop the")
 * và Điều phối gói cmd=100 (sub=0 trạng thái, sub=1 mở/đổi chiêu, sub=2 nâng chiêu, sub=3 cộng điểm).
 */
final class PetStatusCommandService {
    private PetStatusCommandService() {}

    static String formatCooldownVi(long remMs) {
        long totalSec = Math.max(1L, (remMs + 999L) / 1000L);
        long min = totalSec / 60L;
        long sec = totalSec % 60L;
        if (min > 0L) {
            return sec > 0L ? (min + " phút " + sec + " giây") : (min + " phút");
        }
        return sec + " giây";
    }

    static void changePetStatus(PlayerAccount p, byte newStatus, boolean fromChat) {
        if (p == null) return;
        synchronized (p) {
            changePetStatusLocked(p, newStatus, fromChat);
        }
    }

    private static void changePetStatusLocked(PlayerAccount p, byte newStatus, boolean fromChat) {
        if (p.pet == null || !p.pet.exists) {
            if (!fromChat) PacketWriter.sendToast(p.conn, "Bạn chưa thu phục Đệ tử!");
            return;
        }
        if (newStatus < 0 || newStatus > 4) return;
        PlayerAccount.PetData pet = p.pet;
        long now = System.currentTimeMillis();

        if (pet.status == 4 && pet.fusionType >= 2) {
            PacketWriter.sendToast(p.conn, "Đang Hợp thể Bông tai, không thể dùng chức năng Hợp thể thường! Hãy dùng Bông tai trong Hành trang để tách.");
            PetZoneSyncService.sendPetFullInfo(p.conn, p);
            return;
        }

        if (newStatus == 4) {
            if (pet.status == 4) {
                PetItemGearFusionService.performUnfuse(p, (byte) 0, "Đã tách Hợp thể thường! Cần chờ 10 phút mới có thể Hợp thể thường tiếp.");
                return;
            }
            if (now < pet.luongLongCdUntilMs) {
                PacketWriter.sendToast(p.conn, "Cần chờ thêm " + formatCooldownVi(pet.luongLongCdUntilMs - now) + " nữa mới có thể Hợp thể thường tiếp!");
                PetZoneSyncService.sendPetFullInfo(p.conn, p);
                return;
            }
            if (p.hp <= 0L) {
                PacketWriter.sendToast(p.conn, "Không thể hợp thể khi đang kiệt sức!");
                PetZoneSyncService.sendPetFullInfo(p.conn, p);
                return;
            }
            if (pet.hp <= 0L) {
                PacketWriter.sendToast(p.conn, "Đệ tử đang kiệt sức! Hãy ăn Đậu thần hồi phục cho Đệ tử trước.");
                PetZoneSyncService.sendPetFullInfo(p.conn, p);
                return;
            }
            PetItemGearFusionService.performFusion(p, (byte) 1, now + PetManager.LUONG_LONG_DURATION_MS);
            return;
        }

        if (pet.status == 4) {
            PetItemGearFusionService.performUnfuse(p, newStatus, "Đã tách Hợp thể thường! Hồi chiêu Hợp thể thường: 10 phút.");
            return;
        }
        ++pet.pendingFusionSeq;
        pet.pendingFusion = false;

        GameWorld.ZoneInstance z = GameWorld.getZone(p.mapId, p.zoneId);
        String nroStatusText = getNroStatusChatText(newStatus);
        if (newStatus == pet.status) {
            if (fromChat && PetZoneSyncService.isPetVisibleInWorld(p)) {
                if (pet.hp <= 0L) {
                    PacketWriter.sendToast(p.conn, "Đệ tử đang kiệt sức! Hãy ăn Đậu thần hồi phục cho Đệ tử.");
                } else {
                    PetZoneSyncService.broadcastPetChat(z, p, nroStatusText);
                }
            }
            return;
        }

        boolean wasInWorld = PetZoneSyncService.isPetVisibleInWorld(p);
        if (newStatus == 3) {
            if (PetCombatDamageHandler.isPetCrowdControlled(pet, now)) {
                PacketWriter.sendToast(p.conn, "Đệ tử đang bị khống chế, không thể về nhà!");
                PetZoneSyncService.sendPetFullInfo(p.conn, p);
                return;
            }
            pet.ttnlUntilMs = 0L;
            if (wasInWorld && pet.hp > 0L && z != null) {
                PetZoneSyncService.broadcastPetChat(z, p, nroStatusText);
                DataMain.MapDef md = DataMain.MAPS.get(z.mapId);
                PetMovementHelper.movePetSmoothly(z, p, md, p.x, p.y, true, System.currentTimeMillis());
                pet.status = 3;
                final int expectedMasterId = p.playerId;
                GameWorld.schedule(() -> {
                    synchronized (p) {
                        if (p.playerId == expectedMasterId && p.pet != null && p.pet.status == 3) {
                            PetZoneSyncService.despawnPetFromZone(GameWorld.getZone(p.mapId, p.zoneId), p, (byte) 1);
                        }
                    }
                }, 1400L);
            } else {
                pet.status = 3;
                if (wasInWorld) {
                    PetZoneSyncService.despawnPetFromZone(z, p, (byte) 1);
                }
            }
            if (fromChat) {
                PacketWriter.sendToast(p.conn, "Đệ tử đã về nhà nghỉ ngơi!");
            }
            PetZoneSyncService.sendPetFullInfo(p.conn, p);
            p.save();
            return;
        }

        pet.status = newStatus;
        boolean nowInWorld = PetZoneSyncService.isPetVisibleInWorld(p);
        if (!wasInWorld && nowInWorld && pet.hp > 0L) {
            PetZoneSyncService.spawnPetInZone(z, p);
        }
        if (nowInWorld && pet.hp > 0L) {
            PetZoneSyncService.broadcastPetChat(z, p, nroStatusText);
        } else if (nowInWorld && pet.hp <= 0L) {
            PacketWriter.sendToast(p.conn, "Đệ tử đang kiệt sức! Hãy ăn Đậu thần hồi phục cho Đệ tử.");
        }
        PetZoneSyncService.sendPetFullInfo(p.conn, p);
        p.save();
    }

    static String getNroStatusChatText(byte status) {
        switch (status) {
            case 1: return "Ok sư phụ để con lo cho";
            case 2: return "Ok con sẽ bảo vệ sư phụ";
            case 3: return "OK con về, bibi sư phụ";
            default: return "Ok con theo sư phụ";
        }
    }

    static boolean tryHandlePetChatCommand(PlayerAccount master, String rawText) {
        if (master == null || master.pet == null || !master.pet.exists || rawText == null) return false;
        String norm = Normalizer.normalize(rawText.trim(), Normalizer.Form.NFD)
            .replaceAll("\\p{M}+", "")
            .replace('đ', 'd')
            .replace('Đ', 'd')
            .toLowerCase(Locale.ROOT)
            .replaceAll("\\s+", " ");
        switch (norm) {
            case "di theo": changePetStatus(master, (byte) 0, true); return true;
            case "tan cong": changePetStatus(master, (byte) 1, true); return true;
            case "bao ve": changePetStatus(master, (byte) 2, true); return true;
            case "ve nha": changePetStatus(master, (byte) 3, true); return true;
            case "hop the": changePetStatus(master, (byte) 4, true); return true;
            default: return false;
        }
    }

    /** Handles cmd=100: sub=0 (status), sub=1 (open/reroll skill 50 Ngọc), sub=2 (upgrade skill #207), sub=3 (add free stat points). */
    static void handlePetCommand(PlayerAccount p, byte sub, java.io.DataInputStream in) throws Exception {
        if (p == null) return;
        synchronized (p) {
            handlePetCommandLocked(p, sub, in);
        }
    }

    private static void handlePetCommandLocked(PlayerAccount p, byte sub, java.io.DataInputStream in) throws Exception {
        if (p.pet == null || !p.pet.exists) {
            PacketWriter.sendToast(p.conn, "Bạn chưa thu phục Đệ tử!");
            return;
        }
        PlayerAccount.PetData pet = p.pet;

        if (sub == 0) {
            changePetStatus(p, in.readByte(), false);
            return;
        }

        if (sub == 1) {
            if (p.gem < PetManager.REROLL_SKILL_GEM_COST) {
                PacketWriter.sendToast(p.conn, "Cần " + PetManager.REROLL_SKILL_GEM_COST + " Ngọc để mở / đổi ngẫu nhiên kỹ năng Đệ tử!");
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
                for (int i = pet.skillSlots.length - 1; i >= 0; i--) {
                    if (pet.skillSlots[i][0] > 0) {
                        targetSlot = i;
                        break;
                    }
                }
            }
            if (targetSlot < 0) targetSlot = 0;
            int[] pool = targetSlot == 0 ? PetProfileGrowthService.SLOT0_MELEE_POOL
                : (targetSlot == 1 ? PetProfileGrowthService.SLOT1_BEAM_POOL
                    : (targetSlot == 2 ? PetProfileGrowthService.SLOT2_SPEC_POOL : PetProfileGrowthService.SLOT3_ULT_POOL));
            int prevSid = pet.skillSlots[targetSlot][0];
            int nextSid = PetProfileGrowthService.rollSkillFromPool(pool, prevSid);

            p.gem -= PetManager.REROLL_SKILL_GEM_COST;
            pet.skillSlots[targetSlot][0] = nextSid;
            pet.skillSlots[targetSlot][1] = 1;
            p.save();

            DataMain.SkillTemplateDef skTpl = DataMain.SKILLS.get(nextSid);
            String skName = skTpl != null ? skTpl.name : ("Kỹ năng #" + nextSid);
            PacketWriter.sendCurrencies(p.conn, p);
            PetZoneSyncService.sendPetFullInfo(p.conn, p);
            PacketWriter.sendToast(p.conn, (isNewOpen ? "Đã mở Ô Kỹ Năng " + (targetSlot + 1) + ": " : "Đổi kỹ năng Đệ tử thành công: ") + skName + "!");
            return;
        }

        if (sub == 2) {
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
            PetZoneSyncService.sendPetFullInfo(p.conn, p);
            PacketWriter.sendToast(p.conn, "Đệ tử đã nâng " + st.name + " lên Cấp " + (curLv + 1) + "!");
            return;
        }

        if (sub == 3) {
            int rawCode = in.readInt();
            PetProfileGrowthService.handleUpgradePetStat(p, rawCode);
        }
    }
}
