---
name: tlr-forge-items
description: >-
  Use this skill when modifying equipment stats, item drops, NRO Training Armor
  (1000 mins at #25 Mr. Satan), or the Equipment Forging systems at NPC Ba Hat Mit
  (#10) and Quoc Vuong Namek (#8): Compound +10% Upgrade (+1..+10), Soul Awakening
  (1..5 stars), 7 Dragon Souls, 5-Color Stone Socketing/Removal, and 2/3 Stone Merging.
---

# TLR Equipment, Forging & NRO Training Armor (`Reviewed: 2026-12-06`)

## Primary Single-Responsibility Files (`<= 400` lines each!)
- **Math, Rates & Stone/Soul Config (`281` lines)**: [ForgeConfig.java](../../../Server/src/tlr/server/ForgeConfig.java)
- **Upgrade `+1 → +10` (`203` lines)**: [ForgeUpgradeManager.java](../../../Server/src/tlr/server/ForgeUpgradeManager.java) + Client [asi.java](../../../Client/patch_src/asi.java), [asz.java](../../../Client/patch_src/asz.java)
- **5-Color Stone Socket/Remove & 2/3 Merge (`300` lines)**: [ForgeStoneManager.java](../../../Server/src/tlr/server/ForgeStoneManager.java) + Client [asx.java](../../../Client/patch_src/asx.java), [ary.java](../../../Client/patch_src/ary.java), [asp.java](../../../Client/patch_src/asp.java), [aso.java](../../../Client/patch_src/aso.java)
- **Soul Awakening `1 → 5 sao` & 7 Dragon Souls (`207` lines)**: [ForgeSoulManager.java](../../../Server/src/tlr/server/ForgeSoulManager.java) + Client [asu.java](../../../Client/patch_src/asu.java), [asv.java](../../../Client/patch_src/asv.java)
- **NRO Training Armor `1,000 mins` (`220` lines)**: [TrainingArmorManager.java](../../../Server/src/tlr/server/TrainingArmorManager.java) + Client [aog.java](../../../Client/patch_src/aog.java) (`slot 7 "Giáp LT"`)
- **Facade & Tooltip Rebuilder (`211` lines)**: [ForgeSystem.java](../../../Server/src/tlr/server/ForgeSystem.java)
- **Extended Equips (Ô 4/5/6/7, Cold `-50%`, Free-Flight Mounts & Suno `#36`)**: [ExtendedEquipManager.java](../../../Server/src/tlr/server/ExtendedEquipManager.java), [ExtendedEquipSmokeTest.java](../../../Server/src/tlr/server/ExtendedEquipSmokeTest.java) + Client [ExtendedEquipTooltipHelper.java](../../../Client/patch_src/ExtendedEquipTooltipHelper.java), [BossEngine.java](../../../Client/patch_src/BossEngine.java) (`Lạnh -50%`)
- **Mob Drops, Bag Equip & Shops**: [MobDropPickupManager.java](../../../Server/src/tlr/server/MobDropPickupManager.java), [BagEquipManager.java](../../../Server/src/tlr/server/BagEquipManager.java), [ShopManager.java](../../../Server/src/tlr/server/ShopManager.java), [amc.java](../../../Client/patch_src/amc.java)

## Core Verified Rules
1. **Equipment Scope Split**:
   - **4 Main Equips (`#1 Áo, #2 Quần, #3 Găng, #4 Giày`)**: Eligible for ALL forging (Upgrade `+1→+10`, 5-Color Stones, Soul Awakening `1→5 sao`, 7 Dragon Souls).
   - **NRO Training Armor (`type=27`, `bodyPart=7`: `#219` `10%`, `#221` `20%`, `#220` `30%`)**: Sold at `#25 Mr. Satan` (`#28 Đảo Kame`). **CANNOT** Upgrade `+1→+10` or Socket 5-Color Stones; **CAN** Soul Awaken (`1→5 sao`) & Socket duplicate Dragon Souls at `#8 Quốc Vương Namek`.
   - Accumulates `+1 min/online min` up to **`1,000` mins** (`opt 38` in Bag tooltip, NO HUD icon, frozen offline):
     - **While WEARING (`bodyItems[7]`)**: `-10%/-20%/-30%` Atk + activates all socketed Dragon Souls (e.g. `-30% + 15% = -15%` Atk).
     - **While IN BAG (`bodyItems[7] == null`, `mins > 0`)**: ONLY the **last unequipped** Training Armor (`activeTrainingArmor=true`) gives `+10%/+20%/+30%` Atk (`-1 min/online min`); other armors in bag with remaining mins stay inactive and do NOT lose mins until equipped & unequipped again. **Socketed Dragon Souls are INACTIVE**.
2. **Compound `+10%` Half-Up Upgrade (`+1 → +10`, `cmd=46` at `#10 Bà Hạt Mít`)**:
   - Formula: `next = (prev * 11L + 5L) / 10L` (`1000 → 1100 → ... → 2593` at `+10`; `1005 → 1106`).
   - Slot visuals (`all.java`): NO `+N` text on slot icon; ONLY upgrade level (`1..10`) changes slot border (`2` levels per color `b[(upLv-1)/2]`) & `10` aura rows `c[upLv-1]`. Star icons (`atq$d.class` patched in `patch_ady_v2.py`) step `1..5 sao` across `5` colors (`1 sao` Gold → `5 sao` Purple).
   - Decreasing rates `{90, 80, 70, 55, 42, 32, 24, 16, 10, 5}%`, Gold `{100k..60M}`, `#102` `{1,2,3,5,7,10,14,18,24,30}`.
   - Checkpoints without `#239 Đá bảo vệ` (toggleable): `curLv < 4` only loses Gold & stones; `curLv 4..6` drops back to `+4` & `-10%` base; `curLv 7..9` drops back to `+7` & `-10%` base.
   - All forge actions require `ato` (`PopupConfirm`) confirmation; `4–5 sao` Linh Hồn Hóa broadcasts World Notice via `TlrServerMain.broadcastWorldNotice`.
3. **5-Color Stone Merging (`cmd=43`) & Drops**:
   - `sub=1`: **2 stones (`50%`)**, fail loses both stones. `sub=4`: **3 stones (`100%`)**. Gold scales by input stone level `{100k, 250k, 500k, 1M, 2.5M, 5M}`.
   - Field drops: `#101` (`30%`), `#102` (`15%`), `5-Color Stone` (`10%`) — Tinh Anh `×2`, Thủ Lĩnh `×3`; dropped stone levels `70% Lv.1 / 17% Lv.2 / 10% Lv.3 / 3% Lv.4`. Boss drops `25%` random Dragon Soul (`#103..#109`).
   - `#10 Bà Hạt Mít` shop ONLY sells `#448` & `#239`; `#8 Quốc Vương Namek` has NO soul shop; duplicate Dragon Souls on the same item ARE allowed.
4. **Extended Equips (`STRICT_4_EQUIP_SLOTS = false`) & Planet Cold (`#52..#56`)**:
   - **Slot 4 Costumes (`type == 6`)**: Tier 1 (`80 Gem`, `+15%`, NO cold resist), Tier 2 (`200 Gem`, `+22%`, Cold resist), Tier 3 (`400–500 Gem`, `+28–30%`, Cold resist); Broly `#155/#156` stay hidden while `!ENABLE_BROLY_BOSSES`.
   - **Slot 5 Accessories (`type == 5`)**: 4 tiers (`#248/#249/#274/#309`, `60..350 Gem`, `+40..220 Atk`, `+3..10% Crit`, `+15..60 Dodge`); `#374 Potara` stays hidden while `!ENABLE_PETS`.
   - **Slot 6 Mounts/Flyboards (`type == 17`)**: Tiered `moveSpeed/flySpeed` (`78/84` to `96/104`) + **free flight (`0` KI cost, works at `mp <= 0`)**; tooltip shows `Bay không tốn KI`.
   - **Slot 7 Winter Coats (`#432..#436`, `type == 27`)**: Sold by **Suno (`#36`, map `#54`)** for `500,000 Gold` (`+300 HP`, `+25 Def`, Cold resist). **NOT Training Armor**: strictly excluded from Upgrade, 5-Color Stones, Soul Awakening (`amc.isSoulEquipItem` & `ForgeConfig.isSoulForgeEquip`), and Training Armor penalty.
   - **Forge Exclusion Lock**: Costumes, Accessories, Mounts, and Winter Coats `#432..#436` CANNOT be Upgraded, Socketed with 5-Color Stones, or Soul Awakened — forging remains strictly limited to the `4` main equips (`#1..#4`) + Training Armor (`#219..#221, #449..#450`).

## Build & Verify
- Always run `python scripts/build_client.py` (when touching Client) and `python scripts/verify_game.py` (`VERIFY_GAME_ALL_GREEN`).
