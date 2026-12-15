package tlr.server;

/**
 * Quản lý Vật phẩm Đệ tử (#337 Ưu Tú, #338 Thường, #373 Táo xanh, #374 Potara),
 * Ăn Đậu thần hồi Đệ, Hợp thể / Tách Hợp thể (Lưỡng Long 10p vs Potara vĩnh viễn)
 * và Mặc / Tháo chuẩn 6 ô trang bị Đệ tử (Áo, Quần, Găng, Giày, Cải trang, Linh hồn CT đệ tử #458).
 */
final class PetItemGearFusionService {
    private PetItemGearFusionService() {}

    /** Handles #337 Đệ tử Ưu Tú (strictly #337), #338 Đệ tử thường, #374 Bông tai Potara, #373 Táo xanh. */
    static boolean tryHandlePetConsumable(PlayerAccount p, int bagIdx, DataMain.ItemTemplateDef tpl) {
        if (p == null) return false;
        if (PlayerTradeManager.rejectIfTrading(p)) return true;
        synchronized (p) {
            return tryHandlePetConsumableLocked(p, bagIdx, tpl);
        }
    }

    private static boolean tryHandlePetConsumableLocked(PlayerAccount p, int bagIdx, DataMain.ItemTemplateDef tpl) {
        if (tpl == null || bagIdx < 0 || bagIdx >= p.bagItems.length || p.bagItems[bagIdx] == null) {
            return false;
        }
        PlayerAccount.ItemInst it = p.bagItems[bagIdx];

        if ((tpl.id == 337 || tpl.id == 338) && p.hp <= 0L) {
            PacketWriter.sendToast(p.conn, "Bạn đang gục ngã, hãy hồi sinh trước khi gọi Đệ tử!");
            return true;
        }

        if (tpl.id == 337) {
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
            PetProfileGrowthService.grantOrReplaceDisciple(p, true, false);
            return true;
        }

        if (tpl.id == 338) {
            if (p.pet != null && p.pet.exists && p.pet.isElite) {
                PacketWriter.sendToast(p.conn, "Bạn đang sở hữu Đệ tử Ưu Tú rồi, không nên đổi về Đệ tử thường!");
                return true;
            }
            it.quantity -= 1;
            if (it.quantity <= 0) p.bagItems[bagIdx] = null;
            PacketWriter.sendBagItems(p.conn, p);
            PacketWriter.sendItemShortcuts(p.conn, p);
            PetProfileGrowthService.grantOrReplaceDisciple(p, false, false);
            return true;
        }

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
                    PacketWriter.sendToast(p.conn, "Đang trong trạng thái Hợp thể thường, không thể dùng Bông tai!");
                    return true;
                }
                performUnfuse(p, (byte) 0, "Đã tách Hợp thể Bông tai!");
            } else {
                if (p.pet.hp <= 0L) {
                    PacketWriter.sendToast(p.conn, "Đệ tử đang kiệt sức! Hãy ăn Đậu thần hồi phục cho Đệ tử trước.");
                    return true;
                }
                performFusion(p, (byte) 2, 0L);
            }
            return true;
        }

        if (tpl.id == 373 || tpl.type == 43) {
            if (p.pet == null || !p.pet.exists) {
                PacketWriter.sendToast(p.conn, "Bạn chưa có Đệ tử!");
                return true;
            }
            if (p.pet.hp <= 0L) {
                PacketWriter.sendToast(p.conn, "Đệ tử đã kiệt sức, hãy dùng Đậu thần hoặc chờ hồi sinh!");
                return true;
            }
            it.quantity -= 1;
            if (it.quantity <= 0) p.bagItems[bagIdx] = null;
            p.pet.stamina = p.pet.maxStamina;
            PacketWriter.sendBagItems(p.conn, p);
            PacketWriter.sendItemShortcuts(p.conn, p);
            PetZoneSyncService.sendPetFullInfo(p.conn, p);
            PacketWriter.sendToast(p.conn, "Đệ tử đã ăn Táo xanh: hồi 100% Thể lực!");
            p.save();
            return true;
        }

        return false;
    }

    static void onMasterEatSenzuBean(PlayerAccount master) {
        onMasterEatSenzuBean(master, Long.MAX_VALUE / 4L, 100);
    }

    static void onMasterEatSenzuBean(PlayerAccount master, long healAmount, int staminaPct) {
        if (master == null || master.pet == null || !master.pet.exists) return;
        PlayerAccount.PetData pet = master.pet;
        if (pet.status == 3) return;
        long safeHeal = Math.max(0L, healAmount);
        int safePct = Math.max(0, Math.min(100, staminaPct));
        boolean wasDead = (pet.hp <= 0L);
        long curHp = Math.max(0L, pet.hp);
        long curMp = Math.max(0L, pet.mp);
        pet.hp = curHp + Math.min(Math.max(0L, pet.maxHp - curHp), safeHeal);
        pet.mp = curMp + Math.min(Math.max(0L, pet.maxMp - curMp), safeHeal);
        int addStam = safePct >= 100 ? pet.maxStamina : Math.max(1, (int) ((long) pet.maxStamina * safePct / 100L));
        pet.stamina = Math.min(pet.maxStamina, Math.max(0, pet.stamina) + addStam);
        pet.reviveAtMs = 0L;
        GameWorld.ZoneInstance z = GameWorld.getZone(master.mapId, master.zoneId);
        if (PetZoneSyncService.isPetVisibleInWorld(master)) {
            if (wasDead) {
                PetZoneSyncService.despawnPetFromZone(z, master, (byte) 0);
                PetZoneSyncService.spawnPetInZone(z, master);
            } else {
                final int petId = -Math.abs(master.playerId);
                z.broadcast(17, out -> {
                    out.writeByte(0);
                    out.writeInt(petId);
                });
                PetZoneSyncService.syncPetHpMpToZone(z, master);
            }
            if (System.currentTimeMillis() - pet.lastChatMs > 4000L) {
                pet.lastChatMs = System.currentTimeMillis();
                PetZoneSyncService.broadcastPetChat(z, master, "Con cảm ơn sư phụ!");
            }
        }
        PetZoneSyncService.sendPetFullInfo(master.conn, master);
    }

    static void performFusion(PlayerAccount master, byte fusionType, long fusionUntilMs) {
        if (master == null || master.pet == null || !master.pet.exists) return;
        PlayerAccount.PetData pet = master.pet;
        if (pet.pendingFusion) {
            PacketWriter.sendToast(master.conn, "Đệ tử đang bay về hợp thể...");
            return;
        }
        long now = System.currentTimeMillis();
        if (master.hp <= 0L) {
            PacketWriter.sendToast(master.conn, "Không thể hợp thể khi đang kiệt sức!");
            PetZoneSyncService.sendPetFullInfo(master.conn, master);
            return;
        }
        if (pet.hp <= 0L) {
            PacketWriter.sendToast(master.conn, "Đệ tử đang kiệt sức! Hãy ăn Đậu thần hồi phục cho Đệ tử trước.");
            PetZoneSyncService.sendPetFullInfo(master.conn, master);
            return;
        }
        if (master.isCrowdControlled(now) || (pet.status != 4 && PetCombatDamageHandler.isPetCrowdControlled(pet, now))) {
            PacketWriter.sendToast(master.conn, "Đang bị khống chế, không thể hợp thể!");
            PetZoneSyncService.sendPetFullInfo(master.conn, master);
            return;
        }
        GameWorld.ZoneInstance z = GameWorld.getZone(master.mapId, master.zoneId);
        boolean inLiveZone = z != null && z.players.contains(master) && (pet.x != 0f || pet.y != 0f);
        if (PetZoneSyncService.isPetVisibleInWorld(master) && inLiveZone
                && Math.hypot(master.x - pet.x, master.y - pet.y) > 85.0) {
            pet.pendingFusion = true;
            final long fusionToken = ++pet.pendingFusionSeq;
            PetZoneSyncService.broadcastPetChat(z, master, "Hợp thể thôi sư phụ!");
            DataMain.MapDef md = DataMain.MAPS.get(z.mapId);
            float sideX = (pet.x <= master.x) ? -30f : 30f;
            float destX = md != null ? Math.max(70f, Math.min(md.pixelW - 70f, master.x + sideX)) : (master.x + sideX);
            float surfY = md != null ? (md.findSurfaceBelow(destX, master.y + 65f) + 68f) : master.y;
            boolean masterAir = master.isFlying && (master.y - surfY) > 52f;
            float[] safeXY = PetMovementHelper.clampPetPos(md, destX, masterAir ? master.y : surfY);
            pet.x = safeXY[0];
            pet.y = safeXY[1];
            pet.isFlying = true;
            pet.lastMoveMs = System.currentTimeMillis();
            PetZoneSyncService.broadcastExactPetPos(z, master);

            final int expectedMasterId = master.playerId;
            final int expectedMapId = master.mapId;
            final int expectedZoneId = master.zoneId;
            GameWorld.schedule(() -> {
                synchronized (master) {
                    try {
                        if (master.playerId != expectedMasterId || master.pet == null || !master.pet.exists
                                || !master.pet.pendingFusion || master.pet.pendingFusionSeq != fusionToken) {
                            return;
                        }
                        GameWorld.ZoneInstance zNow = GameWorld.getZone(expectedMapId, expectedZoneId);
                        if (master.mapId != expectedMapId || master.zoneId != expectedZoneId
                                || zNow == null || !zNow.players.contains(master)) {
                            return;
                        }
                        long tAsync = System.currentTimeMillis();
                        if (master.hp <= 0L || master.pet.hp <= 0L || master.pet.status == 4
                                || master.isCrowdControlled(tAsync)
                                || PetCombatDamageHandler.isPetCrowdControlled(master.pet, tAsync)) {
                            return;
                        }
                        if (fusionType >= 2 && master.countItemInBag(374) <= 0) {
                            return;
                        }
                        if (fusionType == 1 && System.currentTimeMillis() < master.pet.luongLongCdUntilMs) {
                            return;
                        }
                        long resolvedUntil = (fusionType == 1)
                            ? (System.currentTimeMillis() + PetManager.LUONG_LONG_DURATION_MS)
                            : fusionUntilMs;
                        completeFusionLocked(master, fusionType, resolvedUntil);
                    } finally {
                        if (master.pet != null && master.pet.pendingFusionSeq == fusionToken) {
                            master.pet.pendingFusion = false;
                        }
                    }
                }
            }, 350L);
            return;
        }
        completeFusionLocked(master, fusionType, fusionUntilMs);
    }

    private static void completeFusionLocked(PlayerAccount master, byte fusionType, long fusionUntilMs) {
        if (master == null || master.pet == null || !master.pet.exists) return;
        ++master.pet.pendingFusionSeq;
        master.pet.pendingFusion = false;
        GameWorld.ZoneInstance z = GameWorld.getZone(master.mapId, master.zoneId);
        PetCombatDamageHandler.clearAllPetBuffsBeforeFusionLocked(z, master);
        PetZoneSyncService.despawnPetFromZone(z, master, (byte) 0);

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

        final byte nativeVfxMode = (byte) (fusionType >= 2 ? 2 : 1);
        if (z != null) {
            z.broadcast(92, out -> {
                out.writeByte(95);
                out.writeInt(master.playerId);
                out.writeByte(nativeVfxMode);
            });
            GameWorld.broadcastAppearance(z, master);
        }
        PetZoneSyncService.sendPetFullInfo(master.conn, master);
        PacketWriter.sendFullMyPlayerRefresh(master.conn, master);
        PacketWriter.sendHpMpUpdate(master.conn, master);
        String pctStr = master.pet.isElite ? "+120%" : "+100%";
        PacketWriter.sendToast(master.conn,
            (fusionType >= 2 ? "Hợp thể Bông tai Potara thành công (" : "Lưỡng Long Nhất Thể 10 phút (")
            + pctStr + " chỉ số " + (master.pet.isElite ? "Đệ tử Ưu Tú" : "Đệ tử") + ")!");
    }

    static void performUnfuse(PlayerAccount master, byte nextStatus, String toastMsg) {
        if (master == null || master.pet == null || !master.pet.exists) return;
        final byte prevFusionType = master.pet.fusionType;
        long nowUnfuse = System.currentTimeMillis();
        ++master.pet.pendingFusionSeq;
        master.pet.pendingFusion = false;
        master.pet.status = (nextStatus >= 0 && nextStatus <= 3) ? nextStatus : (byte) 0;
        master.pet.fusionType = 0;
        master.pet.fusionUntilMs = 0L;
        master.pet.savedFusionRemMs = 0L;
        if (prevFusionType == 1) {
            master.pet.luongLongCdUntilMs = nowUnfuse + PetManager.LUONG_LONG_DURATION_MS;
            master.pet.savedLuongLongCdRemMs = PetManager.LUONG_LONG_DURATION_MS;
        }
        master.recalcStats(false);
        master.save();

        GameWorld.ZoneInstance z = GameWorld.getZone(master.mapId, master.zoneId);
        if (z != null) {
            final byte unfuseVfx = (byte) (prevFusionType >= 2 ? 12 : 11);
            z.broadcast(92, out -> {
                out.writeByte(95);
                out.writeInt(master.playerId);
                out.writeByte(unfuseVfx);
            });
            GameWorld.broadcastAppearance(z, master);
            if (PetZoneSyncService.isPetVisibleInWorld(master)) {
                PetZoneSyncService.spawnPetInZone(z, master);
            } else if (nextStatus == 3) {
                PetZoneSyncService.despawnPetFromZone(z, master, (byte) 0);
            }
        }
        PetZoneSyncService.sendPetFullInfo(master.conn, master);
        PacketWriter.sendFullMyPlayerRefresh(master.conn, master);
        PacketWriter.sendHpMpUpdate(master.conn, master);
        if (toastMsg != null && !toastMsg.isEmpty()) {
            PacketWriter.sendToast(master.conn, toastMsg);
        }
    }

    static boolean isProtectedLastPotara(PlayerAccount p, PlayerAccount.ItemInst item) {
        return p != null && item != null && item.templateId == 374
            && p.pet != null && p.pet.status == 4 && p.pet.fusionType >= 2
            && (p.countItemInBag(374) - Math.max(1, item.quantity)) <= 0;
    }

    /** Equip Bag[bagIdx] onto Pet (cmd=41 sub=12): strictly 6 slots (0..4 + slot 8 for #458 only). */
    static void handleEquipPetItem(PlayerAccount p, int bagIdx) {
        if (p == null || PlayerTradeManager.rejectIfTrading(p)) return;
        synchronized (p) {
            handleEquipPetItemLocked(p, bagIdx);
        }
    }

    private static void handleEquipPetItemLocked(PlayerAccount p, int bagIdx) {
        if (p.pet == null || !p.pet.exists) {
            PacketWriter.sendToast(p.conn, "Bạn chưa có Đệ tử!");
            return;
        }
        if (bagIdx < 0 || bagIdx >= p.bagItems.length || p.bagItems[bagIdx] == null) return;
        PlayerAccount.ItemInst item = p.bagItems[bagIdx];
        DataMain.ItemTemplateDef tpl = DataMain.ITEMS.get(item.templateId);
        if (tpl == null) return;
        String equipErr = PetGearTierManager.validatePetEquip(p, item);
        if (equipErr != null) {
            PacketWriter.sendToast(p.conn, equipErr);
            return;
        }
        int storageSlot = PetGearTierManager.resolvePetStorageSlot(tpl);
        if (storageSlot < 0) return;
        ExtendedEquipManager.normalizeLegacyEquipStats(item);
        PetGearTierManager.ensurePetTierOptions(item);
        PlayerAccount.ItemInst old = p.pet.bodyItems[storageSlot];
        p.pet.bodyItems[storageSlot] = item;
        p.bagItems[bagIdx] = old;

        PlayerAccount.recalcInlinePetStats(p.pet);
        p.recalcStats(false);
        PacketWriter.sendBagItems(p.conn, p);
        PetZoneSyncService.sendPetFullInfo(p.conn, p);
        PacketWriter.sendFullMyPlayerRefresh(p.conn, p);
        PetZoneSyncService.broadcastPetAppearanceInZone(GameWorld.getZone(p.mapId, p.zoneId), p);
        p.save();
    }

    /** Unequip Pet UI slot [0..5] (0..4 -> 0..4, 5 -> 8, direct fallback 8 -> 8) back to Master's Bag. */
    static void handleUnequipPetItem(PlayerAccount p, int uiSlot) {
        if (p == null || PlayerTradeManager.rejectIfTrading(p)) return;
        synchronized (p) {
            handleUnequipPetItemLocked(p, uiSlot);
        }
    }

    private static void handleUnequipPetItemLocked(PlayerAccount p, int uiSlot) {
        if (p.pet == null || !p.pet.exists) return;
        int storageSlot;
        if (uiSlot >= 0 && uiSlot <= 4) {
            storageSlot = uiSlot;
        } else if (uiSlot == 5 || uiSlot == 8) {
            storageSlot = 8;
        } else {
            return;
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
        PetZoneSyncService.sendPetFullInfo(p.conn, p);
        PacketWriter.sendFullMyPlayerRefresh(p.conn, p);
        PetZoneSyncService.broadcastPetAppearanceInZone(GameWorld.getZone(p.mapId, p.zoneId), p);
        p.save();
    }
}
