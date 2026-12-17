package tlr.server;

import com.esotericsoftware.kryonet.Connection;

import javax.imageio.ImageIO;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.*;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.util.*;

public final class PacketWriter {
    private static final int MAX_REUSABLE_BAOS_CAP = 8192;
    private static final MethodHandle MH_CREATE_PACKET;
    static {
        try {
            MH_CREATE_PACKET = MethodHandles.publicLookup().findStatic(
                Class.forName("NetBridge"), "createPacket", MethodType.methodType(Object.class, int.class, byte[].class));
        } catch (Throwable t) { throw new ExceptionInInitializerError(t); }
    }
    private static final class PacketDos extends DataOutputStream {
        PacketDos(OutputStream out) { super(out); }
        void resetCount() { written = 0; }
    }
    private static final class PacketBuf extends ByteArrayOutputStream {
        final PacketDos dos = new PacketDos(this);
        boolean inUse = false;
        PacketBuf() { super(256); }
        int capacity() { return buf.length; }
        void clearForReuse() { super.reset(); dos.resetCount(); }
    }
    private static final ThreadLocal<PacketBuf> TL_PACKET_BUF = ThreadLocal.withInitial(PacketBuf::new);
    private static final Integer[] PERSISTENT_BUFF_ITEM_BOXED;
    static {
        int[] raw = PlayerAccount.PERSISTENT_BUFF_ITEM_ORDER;
        PERSISTENT_BUFF_ITEM_BOXED = new Integer[raw.length];
        for (int i = 0; i < raw.length; i++) PERSISTENT_BUFF_ITEM_BOXED[i] = raw[i];
    }

    @FunctionalInterface public interface PayloadBuilder { void write(DataOutputStream out) throws IOException; }

    public static Object build(int cmd, PayloadBuilder writer) {
        PacketBuf pb = TL_PACKET_BUF.get();
        boolean pooled = !pb.inUse;
        if (pooled) { pb.inUse = true; pb.clearForReuse(); }
        else pb = new PacketBuf();
        try {
            if (writer != null) writer.write(pb.dos);
            pb.dos.flush();
            return MH_CREATE_PACKET.invokeExact(cmd, pb.toByteArray());
        } catch (Throwable t) {
            if (t instanceof Error) throw (Error) t;
            throw (t instanceof RuntimeException) ? (RuntimeException) t : new RuntimeException(t);
        } finally {
            if (pooled) {
                pb.inUse = false;
                if (pb.capacity() > MAX_REUSABLE_BAOS_CAP) TL_PACKET_BUF.remove();
                else pb.clearForReuse();
            }
        }
    }

    public static void send(Connection conn, int cmd, PayloadBuilder writer) {
        if (conn == null || !conn.isConnected()) return;
        conn.sendTCP(build(cmd, writer));
    }

    public static void writeItem(DataOutputStream out, PlayerAccount.ItemInst item) throws IOException {
        if (item == null || item.templateId <= 0 || !DataMain.ITEMS.containsKey(item.templateId)) {
            out.writeInt(-1);
            return;
        }
        out.writeInt(item.templateId);
        out.writeInt(Math.max(1, item.quantity));
        out.writeLong(item.expireMs);
        out.writeBoolean(ItemTradePolicy.isNonTradable(item));
        java.util.List<PlayerAccount.ItemOpt> optSnap = new ArrayList<>(item.options);
        out.writeByte(optSnap.size());
        for (PlayerAccount.ItemOpt op : optSnap) {
            out.writeInt(op.id);
            out.writeInt(op.param);
            out.writeBoolean(false);
        }
        java.util.List<PlayerAccount.ItemInst> stones = item.socketStones;
        java.util.List<PlayerAccount.ItemInst> stoneList = new ArrayList<>(5);
        if (stones != null) {
            for (PlayerAccount.ItemInst st : stones) {
                stoneList.add(st);
                if (stoneList.size() >= 5) break;
            }
        }
        out.writeByte(stoneList.size());
        for (PlayerAccount.ItemInst st : stoneList) writeItem(out, st);
        java.util.List<PlayerAccount.ItemInst> souls = item.socketSouls;
        java.util.List<PlayerAccount.ItemInst> soulList = new ArrayList<>(5);
        if (souls != null) {
            for (PlayerAccount.ItemInst sl : souls) {
                soulList.add(sl);
                if (soulList.size() >= 5) break;
            }
        }
        out.writeByte(soulList.size());
        for (PlayerAccount.ItemInst sl : soulList) writeItem(out, sl);
        CostumeSoulManager.writeEmbeddedCostumesWire(out, item);
        out.writeByte(0);
        out.writeByte(0);
    }

    public static void writePlayerDataDivery(DataOutputStream out, PlayerAccount p, boolean isFullData, byte enterMapType) throws IOException {
        writePlayerDataDivery(out, p, isFullData, enterMapType, false);
    }

    public static void writePlayerDataDivery(DataOutputStream out, PlayerAccount p, boolean isFullData, byte enterMapType, boolean forceEmptySkills) throws IOException {
        out.writeBoolean(isFullData);
        out.writeInt(p.playerId);
        out.writeUTF(p.name);
        out.writeUTF(p.subtitleName != null ? p.subtitleName : "");
        out.writeInt(p.getAvatarIconId());
        out.writeInt(p.getCharDataId());
        out.writeInt(p.getMountTemplateId());
        out.writeInt(TitleWingEquipManager.getFlyingPetRenderId(p));
        out.writeInt(TitleWingEquipManager.getGhostPetRenderId(p));
        out.writeBoolean(false); // aby.j = exploded/hidden; must stay false so Ghost renders
        out.writeInt(TitleWingEquipManager.getBackEquipRenderId(p));
        out.writeFloat(p.x);
        out.writeFloat(p.y);
        out.writeByte(p.classId);
        out.writeInt(p.level);
        if (isFullData) {
            out.writeLong(p.exp);
            out.writeLong(DataMain.expForLevel(p.level));
            out.writeInt(p.getFreeSkillPoints());
        }
        out.writeLong(p.moveSpeed);
        out.writeLong(p.flySpeed);
        out.writeLong(p.hp);
        out.writeLong(p.maxHp);
        if (isFullData) {
            out.writeInt(0);
            out.writeInt(p.stamina);
            out.writeInt(p.maxStamina);
            out.writeLong(p.mp);             // MP
            out.writeLong(p.maxMp);          // Max MP
            out.writeLong(p.attack);         // Sức đánh
            out.writeLong(Math.max(0L, p.mpRegen)); // Hồi KI / 5s (aga.aj)
            out.writeLong(p.defense);        // Giáp
            long packedCombatPct = ((long) (Math.max(0, Math.min(0xFFFF, p.bonusExpPct)) & 0xFFFF))
                    | (((long) (Math.max(0, Math.min(0xFFFF, p.bonusGoldPct)) & 0xFFFF)) << 16)
                    | (((long) (Math.max(0, Math.min(0xFFFF, p.pierceMeleePct)) & 0xFFFF)) << 32)
                    | (((long) (Math.max(0, Math.min(0xFFFF, p.pierceKiPct)) & 0xFFFF)) << 48);
            out.writeLong(packedCombatPct);  // aga.at: Exp%/Gold%/PierceMelee%/PierceKi%
            long packedRegen30s = ((long) (Math.max(0, Math.min(0xFFFF, p.regen30sHpPct)) & 0xFFFF))
                    | (((long) (Math.max(0, Math.min(0xFFFF, p.regen30sKiPct)) & 0xFFFF)) << 16);
            out.writeLong(packedRegen30s);   // aga.an: Regen30s HP%/KI%
            out.writeLong(p.dodge);          // Né tránh
            out.writeLong(p.crit);           // Chí mạng
            out.writeLong(p.critDmgPct);     // Sát thương chí mạng %
            out.writeLong(p.hpRegen);        // Hồi máu HP/5s
            out.writeLong(p.hpRegen);        // Client aga.java đọc cả 2 slot vào this.ar (giữ hpRegen để không ghi đè sai HP/5s)
            out.writeLong(PrivateChatInspectManager.computeWireTotalPower(p)); // aga.av: Total Power (Sức mạnh)
            out.writeLong(p.getTotalStatBudget()); // aga.aw -> aih.ad: Total Stat Budget (lv*10 + bonusStatPoints)
            out.writeLong(Math.max(0L, p.tiemNang)); // aih.ae: Free Stat Points (0..800)
            out.writeLong(Math.max(400L, p.nroHpg)); // aih.af: Base HP (auto + allocated)
            out.writeInt((int) Math.min((long) Integer.MAX_VALUE, Math.max(400L, p.nroMpg)));  // aih.ag: Base KI (auto + allocated)
            out.writeInt((int) Math.min((long) Integer.MAX_VALUE, Math.max(20L, p.nroDameg))); // aih.ah: Base SD (auto + allocated)
            out.writeInt(Math.max(0, p.allocHpPts));   // aih.ai[1]: allocated HP points
            out.writeInt(Math.max(0, p.nroCritg));     // aih.ai[2]: Base Crit in 0.1% tenths
            out.writeInt(Math.max(0, p.allocKiPts));   // aih.ai[3]: allocated KI points
            out.writeInt(Math.max(0, p.allocSdPts));   // aih.ai[4]: allocated SD points
            out.writeInt(Math.max(0, p.allocCritPts)); // aih.ai[5]: allocated Crit points
            out.writeInt(Math.max(2, p.nroDefg));      // aih.aj[1]: Base Giáp (auto + allocated, +2 Giáp/điểm)
            out.writeInt(Math.max(0, p.allocDefPts));  // aih.aj[2]: allocated Giáp points
            PrivateChatInspectManager.writeExtendedIntSlots(out, p);
        }
        out.writeBoolean(p.isFlying);
        out.writeBoolean(p.isHuge);
        out.writeBoolean(p.isMonkey);
        out.writeByte(p.ssjLevel);
        out.writeByte(enterMapType);
        out.writeByte(p.pkType);
        out.writeBoolean(false);
        out.writeByte(WorldConfig.spaceshipTypeForClass(p.classId));
        out.writeBoolean(false);

        if (forceEmptySkills) {
            out.writeByte(0);
        } else {
            final Map<Integer, Integer> skillsSnap;
            synchronized (p.skills) {
                skillsSnap = new LinkedHashMap<>(p.skills);
            }
            out.writeByte(skillsSnap.size());
            for (Map.Entry<Integer, Integer> e : skillsSnap.entrySet()) {
                out.writeInt(e.getKey());
                out.writeByte(e.getValue());
            }
        }
        out.writeInt(p.selectedSkillId);
        out.writeByte(0);
        out.writeInt(-1);
        out.writeInt(-1);
        out.writeInt(TitleWingEquipManager.getTitleRenderId(p));
    }

    public static void sendToast(Connection conn, String msg) { send(conn, 9, out -> out.writeUTF(msg)); }

    public static void sendPopupOk(Connection conn, String msg) {
        send(conn, 87, out -> { out.writeUTF(msg); out.writeInt(0); out.writeByte(1); });
    }

    public static void sendServerList(Connection conn, String host, int port) {
        send(conn, 37, out -> { out.writeByte(1); out.writeUTF("Chiến Binh Rồng Online"); out.writeUTF(host); out.writeInt(port); });
    }

    public static void sendCaptcha(Connection conn, String code) {
        try {
            BufferedImage img = new BufferedImage(130, 46, BufferedImage.TYPE_INT_RGB);
            Graphics2D g = img.createGraphics();
            g.setColor(new Color(38, 26, 18));
            g.fillRect(0, 0, 130, 46);
            g.setColor(new Color(255, 214, 102));
            g.setFont(new Font("SansSerif", Font.BOLD, 28));
            g.drawString(code, 24, 33);
            g.dispose();
            ByteArrayOutputStream png = new ByteArrayOutputStream();
            ImageIO.write(img, "png", png);
            byte[] bytes = png.toByteArray();
            send(conn, 72, out -> {
                out.writeByte(0);
                out.writeInt(bytes.length);
                out.write(bytes);
            });
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    public static void sendCurrencies(Connection conn, PlayerAccount p) {
        send(conn, 69, out -> { out.writeLong(p.gold); out.writeLong(p.gem); });
    }

    public static void sendBodyItems(Connection conn, PlayerAccount p) {
        long nowMs = System.currentTimeMillis();
        send(conn, 49, out -> {
            out.writeInt(p.bodyItems.length);
            for (int i = 0; i < p.bodyItems.length; i++) {
                PlayerAccount.ItemInst it = TitleWingEquipManager.isBodySlotExposed(i) ? p.bodyItems[i] : null;
                if (RankingTitleRewardManager.isExpired(it, nowMs)) it = null;
                writeItem(out, it);
            }
        });
    }

    public static void sendBagItems(Connection conn, PlayerAccount p) {
        if (conn == null || !conn.isConnected() || p == null) return;
        final PlayerAccount.ItemInst[] snap;
        synchronized (p) { snap = p.bagItems.clone(); }
        send(conn, 57, out -> { out.writeInt(snap.length); for (PlayerAccount.ItemInst it : snap) writeItem(out, it); });
    }

    public static void sendBoxItems(Connection conn, PlayerAccount p) {
        if (conn == null || !conn.isConnected() || p == null) return;
        final PlayerAccount.ItemInst[] snap;
        synchronized (p) { snap = p.boxItems.clone(); }
        send(conn, 74, out -> { out.writeInt(snap.length); for (PlayerAccount.ItemInst it : snap) writeItem(out, it); });
    }

    public static void sendItemShortcuts(Connection conn, PlayerAccount p) {
        if (conn == null || !conn.isConnected() || p == null) return;
        final PlayerAccount.ItemInst[] sc = new PlayerAccount.ItemInst[3];
        synchronized (p) {
            PlayerAccount.ItemInst[] bag = p.bagItems;
            for (int i = 0; i < 3; i++) {
                int idx = p.itemShortcuts[i];
                sc[i] = (idx >= 0 && idx < bag.length) ? bag[idx] : null;
            }
        }
        send(conn, 41, out -> { out.writeByte(0); for (int i = 0; i < 3; i++) writeItem(out, sc[i]); });
    }

    public static void sendSkillPoints(Connection conn, PlayerAccount p) {
        send(conn, 52, out -> { out.writeByte(10); out.writeInt(p.getFreeSkillPoints()); });
    }

    public static void sendSkillBarAndCooldowns(Connection conn, PlayerAccount p) {
        send(conn, 28, out -> {
            out.writeByte(1);
            out.writeByte(7);
            for (int i = 0; i < 7; i++) out.writeByte(p.skillShortcuts[i]);
        });
        send(conn, 28, out -> {
            out.writeByte(2);
            out.writeByte(p.selectedSkillId);
        });
        send(conn, 28, out -> {
            out.writeByte(3);
            final java.util.List<Integer> sids;
            synchronized (p.skills) {
                sids = new ArrayList<>(p.skills.keySet());
            }
            out.writeByte(sids.size());
            for (Integer sid : sids) {
                out.writeByte(sid);
                long lastUse = p.lastSkillUseMs.getOrDefault(sid, 0L);
                if (lastUse > 0L) {
                    int off = SkillCastDispatcher.computeCooldownOffsetMs(p, sid, p.skills.getOrDefault(sid, 1));
                    if (off > 0) lastUse = Math.max(1L, lastUse - off);
                }
                out.writeLong(lastUse);
            }
        });
    }

    // Exact Settings & Keybinds packet matching live setup102 CÀI ĐẶT!
    public static void sendSettings(Connection conn, PlayerAccount p) {
        send(conn, 3, out -> {
            out.writeBoolean(false); // g
            out.writeBoolean(false); // h
            out.writeBoolean(false); // i
            out.writeBoolean(p.autoRevive);   // v: Tự động hồi sinh
            out.writeBoolean(p.autoPickItem); // w: Tự nhặt vật phẩm
            out.writeBoolean(p.autoUseApple); // x: Tự dùng táo khi cạn thể lực
            out.writeBoolean(p.autoUseBean);  // y: Tự dùng đậu thần
            out.writeByte(p.autoBeanHpPct);   // z: HP %
            out.writeByte(p.autoBeanMpPct);   // aa: MP %
            for (int i = 0; i < 7; i++) out.writeBoolean(p.autoSkills[i]);
            out.writeBoolean(p.autoIgnorePlayers); // af
            out.writeInt(p.keyUp);
            out.writeInt(p.keyDown);
            out.writeInt(p.keyLeft);
            out.writeInt(p.keyRight);
            for (int i = 0; i < 7; i++) out.writeInt(p.keySkills[i]);
            out.writeInt(p.keyBasicAttack);
            out.writeInt(p.keyChangeTarget);
            out.writeInt(p.keyUseBean);
            out.writeInt(p.keyAutoAttack);
            out.writeInt(p.keyChat);
            out.writeBoolean(p.lowGraphics);
            out.writeBoolean(p.hideOtherPlayers);
            out.writeBoolean(p.petAutoBean);
            out.writeByte(p.petBeanHpPct);
            out.writeByte(p.petBeanMpPct);
        });
        sendAutoSettingsExt(conn, p);
    }

    public static void sendAutoSettingsExt(Connection conn, PlayerAccount p) {
        if (conn == null || p == null) return;
        send(conn, 92, out -> {
            out.writeByte(97);
            out.writeBoolean(p.autoAvoidBoss);
            out.writeBoolean(p.autoAttackMob);
            out.writeBoolean(p.autoAttackBoss);
            out.writeInt(p.autoMobTemplateId);
        });
    }

    // Authentic setup102 Main Quest serializer powered by 7-Chapter QuestManager!
    public static void sendMainQuest(Connection conn, PlayerAccount p) {
        final QuestManager.QuestView v = QuestManager.buildMainQuestView(p);
        send(conn, 27, out -> {
            out.writeByte(0);
            out.writeByte((byte) v.qId);
            out.writeByte((byte) v.stepId);
            out.writeUTF(v.title);
            out.writeUTF(v.desc);
            out.writeByte((byte) v.curStepIdx);
            out.writeByte((byte) v.steps.length);
            for (String[] st : v.steps) {
                out.writeUTF(st[0]);
                out.writeUTF(st[1]);
            }
            out.writeInt(v.progress);
            out.writeInt(v.targetCount);
            boolean hasBonus = v.bonusItemId > 0 && DataMain.ITEMS.containsKey(v.bonusItemId);
            out.writeByte(hasBonus ? 3 : 2);
            writeItem(out, new PlayerAccount.ItemInst(173, v.goldReward));
            writeItem(out, new PlayerAccount.ItemInst(257, v.expReward));
            if (hasBonus) {
                writeItem(out, new PlayerAccount.ItemInst(v.bonusItemId, Math.max(1, v.bonusItemQty)));
            }
            // aig2.h = targetNpcId, aig2.i = targetMapId (renders quest '!' marker over NPC!)
            out.writeInt(v.targetNpcId);
            out.writeInt(v.targetMapId);
        });
    }

    public static void sendDailyQuests(Connection conn, PlayerAccount p) {
        QuestManager.sendDailyQuests(conn, p);
    }

    public static void syncPlayerHpMpToZone(PlayerAccount p) {
        if (p == null || p.isBoss || p.playerId <= 0) return;
        GameWorld.ZoneInstance z = GameWorld.ZONES != null ? GameWorld.getZone(p.mapId, p.zoneId) : null;
        if (z == null || z.players.isEmpty()) return;
        z.broadcastExcept(p.playerId, 52, out -> {
            out.writeByte(3);
            out.writeInt(p.playerId);
            out.writeLong(p.hp);
            out.writeLong(p.maxHp);
            out.writeLong(p.mp);
            out.writeLong(p.maxMp);
        });
    }

    public static void sendHpMpUpdate(Connection conn, PlayerAccount p) {
        send(conn, 52, out -> {
            out.writeByte(2);
            out.writeLong(p.hp);
            out.writeLong(p.maxHp);
            out.writeLong(p.mp);
            out.writeLong(p.maxMp);
        });
        syncPlayerHpMpToZone(p);
    }

    public static void sendAllSkillLevels(Connection conn, PlayerAccount p) {
        send(conn, 28, out -> {
            out.writeByte(5);
            final Map<Integer, Integer> skillsSnap;
            synchronized (p.skills) {
                skillsSnap = new LinkedHashMap<>(p.skills);
            }
            out.writeByte(skillsSnap.size());
            for (Map.Entry<Integer, Integer> e : skillsSnap.entrySet()) {
                out.writeByte(e.getKey());
                out.writeByte(e.getValue());
            }
        });
    }

    public static void sendForceSkillListRebuild(Connection conn, PlayerAccount p) {
        if (p == null) return;
        // afw.a(abh) only rebuilds abh.u.b() when bd.length != abh.u.b().size;
        // sending an empty bd frame followed by the full skill list guarantees an in-place hot-swap without mutating live p.skills!
        sendFullMyPlayerRefresh(conn, p, true);
        sendFullMyPlayerRefresh(conn, p, false);
        sendAllSkillLevels(conn, p);
        sendSkillBarAndCooldowns(conn, p);
    }

    public static long computeHudBuffSignature(PlayerAccount p, long now) {
        if (p == null || p.isBoss) return 0L;
        long h = 1469598103934665603L;
        boolean isFused = (FeatureFlags.ENABLE_PETS && p.pet != null && p.pet.exists && p.pet.status == 4);
        long fuseSig = isFused ? (p.pet.fusionType >= 2 ? 999999L : (p.pet.fusionUntilMs / 500L)) : 0L;
        h = (h ^ fuseSig) * 1099511628211L;
        h = (h ^ (p.ssjLevel > 0 ? (100L + p.classId * 10L + p.ssjLevel) : 0L)) * 1099511628211L;
        h = (h ^ (p.isMonkey && p.monkeyUntilMs > now ? (p.monkeyUntilMs / 500L) : 0L)) * 1099511628211L;
        h = (h ^ (p.shieldUntilMs > now ? (p.shieldUntilMs / 500L) : 0L)) * 1099511628211L;
        h = (h ^ (p.huytSaoUntilMs > now ? (p.huytSaoUntilMs / 500L) : 0L)) * 1099511628211L;
        h = (h ^ (p.mobMeUntilMs > now && p.mobMeLevel > 0 ? (p.mobMeUntilMs / 500L) : 0L)) * 1099511628211L;
        h = (h ^ (p.holdingTroiUntilMs > now ? (p.holdingTroiUntilMs / 500L) : 0L)) * 1099511628211L;
        h = (h ^ (p.hp <= 0L ? 777L : 111L)) * 1099511628211L;
        h = (h ^ (p.blindUntilMs > now ? (p.blindUntilMs / 250L) : 0L)) * 1099511628211L;
        h = (h ^ (p.sleepUntilMs > now ? (p.sleepUntilMs / 250L) : 0L)) * 1099511628211L;
        h = (h ^ (p.bindUntilMs > now ? (p.bindUntilMs / 250L) : 0L)) * 1099511628211L;
        h = (h ^ (p.socolaUntilMs > now ? (p.socolaUntilMs / 250L) : 0L)) * 1099511628211L;
        boolean hasItemBuffs = !p.itemBuffUntilMs.isEmpty();
        for (int i = 0; i < PERSISTENT_BUFF_ITEM_BOXED.length; i++) {
            long iu = 0L;
            if (hasItemBuffs) {
                Long val = p.itemBuffUntilMs.get(PERSISTENT_BUFF_ITEM_BOXED[i]);
                if (val != null) iu = val;
            }
            int iid = PlayerAccount.PERSISTENT_BUFF_ITEM_ORDER[i];
            h = (h ^ (iu > now ? (iid * 31L + iu / 500L) : 0L)) * 1099511628211L;
        }
        h = (h ^ (p.levelCapUnlockUntilMs > now ? (p.levelCapUnlockUntilMs / 1000L) : 0L)) * 1099511628211L;
        h = (h ^ (ExtendedEquipManager.isColdDebuffActive(p) ? 5456L : 0L)) * 1099511628211L;
        h = (h ^ DragonShenronManager.getHudSig(p, now)) * 1099511628211L;
        return h;
    }

    /**
     * Syncs active timed skill buffs / channels / crowd-controls (plus persistent Biến hình & Hợp thể icons)
     * to Client MyPlayerHud (ans.java) via cmd=92 sub=99!
     */
    public static void sendHudBuffTimers(PlayerAccount p) {
        if (p == null || p.isBoss || p.conn == null || !p.conn.isConnected()) return;
        long now = System.currentTimeMillis();
        java.util.List<int[]> entries = new ArrayList<>(10);

        // 0. Hợp thể:
        //    - Bông tai Potara (fusionType >= 2): persistent icon #509100
        //    - Hợp thể thường / Lưỡng Long Nhất Thể (fusionType == 1): 10m countdown icon #509000
        //    (Kept active across death & logout!)
        if (FeatureFlags.ENABLE_PETS && p.pet != null && p.pet.exists && p.pet.status == 4) {
            if (p.pet.fusionType >= 2) {
                entries.add(new int[]{509100, -1});
            } else {
                int remMs = p.pet.fusionUntilMs > now ? (int) Math.max(500L, p.pet.fusionUntilMs - now) : 1000;
                entries.add(new int[]{509000, remMs});
            }
        }
        // 1. Persistent Biến hình (#28..32) icon (no countdown text, active while transformed)
        if (p.ssjLevel > 0 && p.hp > 0) {
            int ssjIcon;
            switch (p.classId) {
                case 2: ssjIcon = 502900; break;
                case 3: ssjIcon = 503200; break;
                case 4: ssjIcon = 503000; break;
                case 5: ssjIcon = 503100; break;
                default: ssjIcon = 502800; break;
            }
            entries.add(new int[]{ssjIcon, -1});
        }
        // 2. Hóa Khỉ (#7)
        if (p.isMonkey && p.monkeyUntilMs > now && p.hp > 0) {
            entries.add(new int[]{500700, (int) Math.max(500L, p.monkeyUntilMs - now)});
        }
        // 4. Khiên Năng Lượng (#16)
        if (p.shieldUntilMs > now && p.hp > 0) {
            entries.add(new int[]{501600, (int) Math.max(500L, p.shieldUntilMs - now)});
        }
        // 5. Huýt sáo (#46)
        if (p.huytSaoUntilMs > now && p.hp > 0) {
            entries.add(new int[]{504600, (int) Math.max(500L, p.huytSaoUntilMs - now)});
        }
        // 6. Đẻ trứng MobMe (#43)
        if (p.mobMeUntilMs > now && p.mobMeLevel > 0 && p.hp > 0) {
            entries.add(new int[]{504300, (int) Math.max(500L, p.mobMeUntilMs - now)});
        }
        // 7. Đang giữ dây Trói (#47)
        if (p.holdingTroiUntilMs > now && p.hp > 0) {
            entries.add(new int[]{504700, (int) Math.max(500L, p.holdingTroiUntilMs - now)});
        }
        // 8. Crowd-control debuffs on self
        if (p.blindUntilMs > now && p.hp > 0) {
            entries.add(new int[]{500300, (int) Math.max(300L, p.blindUntilMs - now)});
        }
        if (p.sleepUntilMs > now && p.hp > 0) {
            entries.add(new int[]{504200, (int) Math.max(300L, p.sleepUntilMs - now)});
        }
        if (p.bindUntilMs > now && p.hp > 0) {
            entries.add(new int[]{504700, (int) Math.max(300L, p.bindUntilMs - now)});
        }
        if (p.socolaUntilMs > now && p.hp > 0) {
            entries.add(new int[]{504500, (int) Math.max(300L, p.socolaUntilMs - now)});
        }
        // 9. Đếm ngược Mở giới hạn Level tại Quốc Vương Namek (#8 -> icon 300800)
        if (p.levelCapUnlockUntilMs > now && p.getEffectiveLevelCap() < 80) {
            int remMs = (int) Math.min((long) Integer.MAX_VALUE, Math.max(1000L, p.levelCapUnlockUntilMs - now));
            entries.add(new int[]{300800, remMs});
        }
        // 10. Persistent Consumable Item Buffs (Cuồng nộ, Bổ huyết, Bổ khí, Giáp Xên, Phô mai, Mật ong...)
        for (int iid : PlayerAccount.PERSISTENT_BUFF_ITEM_ORDER) {
            long until = p.itemBuffUntilMs.getOrDefault(iid, 0L);
            if (until > now) {
                DataMain.ItemTemplateDef tpl = DataMain.ITEMS.get(iid);
                int iconId = (tpl != null && tpl.iconId > 0) ? tpl.iconId : 419222;
                int remMs = (int) Math.min((long) Integer.MAX_VALUE, Math.max(500L, until - now));
                entries.add(new int[]{iconId, remMs});
            }
        }

        // 11. Cảnh báo đóng băng Hành tinh Cold (-50% HP & Sức đánh)
        if (ExtendedEquipManager.isColdDebuffActive(p)) {
            entries.add(new int[]{ExtendedEquipManager.getColdDebuffIconId(), ExtendedEquipManager.COLD_DEBUFF_HUD_SENTINEL_MS});
        }
        DragonShenronManager.appendHudBuffs(p, now, entries);

        p.lastHudBuffSig = computeHudBuffSignature(p, now);
        send(p.conn, 92, out -> {
            out.writeByte(99);
            out.writeByte(entries.size());
            for (int[] e : entries) {
                out.writeInt(e[0]);
                out.writeInt(e[1]);
            }
        });
    }

    public static void sendFullMyPlayerRefresh(Connection conn, PlayerAccount p) {
        sendFullMyPlayerRefresh(conn, p, false);
    }

    private static void sendFullMyPlayerRefresh(Connection conn, PlayerAccount p, boolean forceEmptySkills) {
        send(conn, 52, out -> {
            out.writeByte(0);
            writePlayerDataDivery(out, p, true, (byte) 0, forceEmptySkills);
        });
        sendHudBuffTimers(p);
        if (p != null && !p.isBoss && p.playerId > 0 && GameWorld.ZONES != null) {
            GameWorld.ZoneInstance z = GameWorld.getZone(p.mapId, p.zoneId);
            if (z != null && !z.players.isEmpty()) {
                z.broadcastExcept(p.playerId, 52, out -> {
                    out.writeByte(1);
                    writePlayerDataDivery(out, p, false, (byte) 0, forceEmptySkills);
                });
                syncPlayerHpMpToZone(p);
            }
        }
    }
}
