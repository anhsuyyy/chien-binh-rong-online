package tlr.server;

import java.io.DataInputStream;
import java.io.IOException;

/**
 * Điều phối gói tin Bang hội từ Client (<= 400 dòng):
 *  - cmd=95 sub=0..29 (tạo bang, danh sách, tìm, rời, giải tán, xin/duyệt, chức vụ, hiến, kỹ năng, khẩu hiệu, rương bang, chat, xin/cho đậu).
 *  - cmd=96 (phản hồi hộp thoại mời vào bang & phân phát đồ rương bang).
 *  - cmd=98 (phản hồi chọn đồ từ hành trang cất vào rương bang).
 *  - cmd=5 sub=3/4 (nhánh Chat Bang hội).
 */
public final class ClanPacketHandler {
    private ClanPacketHandler() {}

    public static void handlePacket(PlayerAccount p, byte cmd, DataInputStream in) throws IOException {
        if (!FeatureFlags.ENABLE_CLAN_SYSTEM || p == null || !p.hasCharacter || in == null) return;
        switch (cmd) {
            case 95:
                handleCmd95(p, in);
                break;
            case 96: {
                int actionId = in.readInt();
                String input = in.available() > 0 ? in.readUTF() : "";
                if (!ClanJoinInviteService.acceptPendingInvite(p, actionId)) {
                    ClanChestService.completeDistributePrompt(p, actionId, input);
                }
                break;
            }
            case 98: {
                int actionId = in.readInt();
                int chosenIdx = in.readInt();
                ClanChestService.handleDepositPickerResponse(p, actionId, chosenIdx);
                break;
            }
            default:
                break;
        }
    }

    public static void handleCmd5ClanChat(PlayerAccount p, DataInputStream in) throws IOException {
        if (!FeatureFlags.ENABLE_CLAN_SYSTEM || p == null || !p.hasCharacter || in == null) return;
        String text = in.readUTF();
        ClanChatBeanService.handleClanChat(p, text);
    }

    private static void handleCmd95(PlayerAccount p, DataInputStream in) throws IOException {
        byte sub = in.readByte();
        switch (sub) {
            case 0: {
                String name = in.readUTF();
                int iconId = (in.available() >= 4) ? in.readInt() : 1;
                ClanManager.createClan(p, name, iconId);
                break;
            }
            case 1:
                ClanManager.sendClanList(p, "");
                break;
            case 2:
                ClanManager.sendClanList(p, in.readUTF());
                break;
            case 3:
                ClanMembershipService.leaveClan(p);
                break;
            case 4:
                ClanMembershipService.disbandClan(p);
                break;
            case 5:
                ClanJoinInviteService.requestJoinClan(p, in.readInt());
                break;
            case 6:
                ClanJoinInviteService.reviewJoinRequest(p, in.readInt(), true);
                break;
            case 7:
                ClanJoinInviteService.reviewJoinRequest(p, in.readInt(), false);
                break;
            case 8:
                ClanMembershipService.setDeputyRole(p, in.readInt(), true);
                break;
            case 9:
                ClanMembershipService.setDeputyRole(p, in.readInt(), false);
                break;
            case 10:
                ClanMembershipService.transferLeadership(p, in.readInt());
                break;
            case 11:
                ClanMembershipService.kickMember(p, in.readInt());
                break;
            case 12:
                ClanJoinInviteService.sendClanInvite(p, in.readInt());
                break;
            case 13:
                ClanManager.donateGold(p, in.readLong());
                break;
            case 14:
                ClanManager.donateGem(p, in.readLong());
                break;
            case 15:
                ClanSkillChestService.unlockNextSkill(p);
                break;
            case 16:
                ClanManager.updateSlogan(p, in.readUTF());
                break;
            case 17: {
                int chestSlot = in.readInt();
                if (in.available() >= 4) {
                    int targetPid = in.readInt();
                    PlayerAccount target = ClanManager.findAccountById(targetPid);
                    if (target != null) {
                        ClanChestService.withdrawOrDistributeChestItem(p, chestSlot, target, Integer.MAX_VALUE);
                    } else {
                        PacketWriter.sendToast(p.conn, "Không tìm thấy thành viên nhận vật phẩm!");
                    }
                } else {
                    ClanChestService.promptDistributeChestItem(p, chestSlot);
                }
                break;
            }
            case 18:
                ClanSkillChestService.upgradeOrSwapSkill(p, in.readInt());
                break;
            case 19:
                ClanChestService.useOrWithdrawChestItem(p, in.readInt());
                break;
            case 20:
                ClanChatBeanService.handleClanChat(p, in.readUTF());
                break;
            case 21: {
                if (in.available() >= 4) {
                    ClanChestService.depositBagSlotToChest(p, in.readInt());
                } else {
                    ClanChestService.openDepositItemPicker(p);
                }
                break;
            }
            case 22: {
                int chestSlot = in.readInt();
                int qty = (in.available() >= 4) ? in.readInt() : Integer.MAX_VALUE;
                ClanChestService.withdrawOrDistributeChestItem(p, chestSlot, p, qty);
                break;
            }
            case 23: {
                int reqCount = (in.available() >= 4) ? in.readInt() : ClanChatBeanService.MAX_BEANS_PER_REQUEST;
                ClanChatBeanService.requestBean(p, reqCount);
                break;
            }
            case 24:
                ClanChatBeanService.donateBean(p, in.readInt());
                break;
            case 25: {
                int targetPid = in.readInt();
                byte spRole = in.readByte();
                ClanMembershipService.setSpecialRole(p, targetPid, spRole);
                break;
            }
            case 26:
                ClanManager.sendSingleClanInfo(p, in.readInt());
                break;
            case 27:
                ClanJoinInviteService.cancelJoinRequest(p, in.readInt());
                break;
            case 28:
                ClanSkillChestService.buyOrEquipClanLogo(p, in.readInt());
                break;
            case 29: {
                ClanDataStore.ClanRecord c = ClanManager.getPlayerClan(p);
                if (c != null) ClanPacketWriter.sendFullClanSync(p, c);
                else ClanPacketWriter.sendMyClan(p, null);
                break;
            }
            default:
                break;
        }
    }
}
