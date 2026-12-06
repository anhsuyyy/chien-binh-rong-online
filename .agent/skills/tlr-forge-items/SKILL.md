---
name: tlr-forge-items
description: >-
  Use this skill when modifying equipment stats, item drops, or the 6 Equipment
  Forging systems at NPC Thay Boi Baba (#10): Upgrade (+1..+7), Soul Awakening
  (1..5 stars), 7 Dragon Souls, 5-Color Stone Socketing/Removal, and Stone Merging.
---

# TLR Equipment & Forging System (`Reviewed: 2026-12-06`)

## Primary Files (Read ONLY the single small file you touch!)
- **Mob Drops & Ground Pickup (`220` lines)**: [MobDropPickupManager.java](../../../Server/src/tlr/server/MobDropPickupManager.java)
- **Bag, Storage Box & 4-Slot Equip (`227` lines)**: [BagEquipManager.java](../../../Server/src/tlr/server/BagEquipManager.java)
- **Consumables, Senzu Beans & Gift Boxes (`234` lines)**: [ItemUseManager.java](../../../Server/src/tlr/server/ItemUseManager.java)
- **NPC Shops (`197` lines)**: [ShopManager.java](../../../Server/src/tlr/server/ShopManager.java)
- **Server Forging & Stat Calculation**: [ForgeSystem.java](../../../Server/src/tlr/server/ForgeSystem.java), [PlayerAccount.java](../../../Server/src/tlr/server/PlayerAccount.java) (`accumulateEquippedItem`, `createStandardEquipItem`)
- **Client Item & 6 Forge Panels/Tabs (`tlr103` names)**:
  - Core Item / Slot / Bag: [agh.java](../../../Client/patch_src/agh.java) (`Item`), [all.java](../../../Client/patch_src/all.java) (`SlotItem`), [amc.java](../../../Client/patch_src/amc.java) (`BagTable`)
  - `cmd=46` Cường hóa (`+1→+7`): [asi.java](../../../Client/patch_src/asi.java) / [asz.java](../../../Client/patch_src/asz.java)
  - `cmd=103` Linh Hồn Hóa (`1→5 sao`): [asd.java](../../../Client/patch_src/asd.java) / [asu.java](../../../Client/patch_src/asu.java)
  - `cmd=1` Khảm Linh Hồn Rồng: [ase.java](../../../Client/patch_src/ase.java) / [asv.java](../../../Client/patch_src/asv.java)
  - `cmd=11` Khảm & Tháo 5 Đá Ngũ Sắc: [asg.java](../../../Client/patch_src/asg.java) / [asx.java](../../../Client/patch_src/asx.java)
  - `cmd=43` Ghép Đá Khảm (`3→1`): [ary.java](../../../Client/patch_src/ary.java) / [asp.java](../../../Client/patch_src/asp.java)
  - `cmd=68` Ghép Đá Cực Quang (`10→1`): [arx.java](../../../Client/patch_src/arx.java) / [aso.java](../../../Client/patch_src/aso.java)

## Core Verified Rules
1. **5 Forgeable Equipment Types Only**: `#1 Áo`, `#2 Quần`, `#3 Găng`, `#4 Giày`, `#27 Giáp luyện tập` (for both Master & Pet; `#5 Ván bay` & `#6 Cải trang` are NOT forged).
2. **NPC Split (`#10 Bà Hạt Mít` at `#28 Đảo Kame` vs `#8 Quốc Vương Namek` at `#4 Đảo Guru`) & Mechanics**:
   - **`#10 Bà Hạt Mít` (`#28 Đảo Kame`)**: Handles Upgrade (`+1→+7`), 5-Color Stone Socketing/Removal, Stone Merging (`3→1` & `10→1`), and `Nguyên liệu Đá` shop (NO buff charms/Bùa!).
   - **`#8 Quốc Vương Namek` (`#4 Đảo Guru`)**: Handles **Level Cap Unlock (`50 → 60 → 70 → 80 MAX`: Free online countdown `5h / 6h / 7h` frozen on logout, or Instant `100 / 150 / 200 Gems`)**, Soul Awakening (`1→5 sao`), 7 Dragon Souls Socketing (`#103..#109`), and `Linh Hồn Rồng` shop.
   - **Upgrade (`+1 → +7`)**: Stored in `OPT_UPGRADE_LEVEL = 40` (displays `[+1]..[+7]` next to item name in `atq` + badge on `all`). Scales `+8%/lv` (`+56%` at `+7`) directly from `createStandardEquipItem` (never compounds). Uses `#102 Đá cực quang xanh` (`{1,2,3,5,8,12,18}`) + Gold (`100k→25M`, `90%→12%`) + auto `#239 Đá bảo vệ` at `+5..+7`. Never destroys gear.
   - **Soul Awakening (`1 → 5 sao`)**: Stored in `OPT_STAR_SLOTS = 3`, strictly capped `1..5` (`+1 star = +1 Dragon Soul slot` per success). Single centered item slot (no gem slot), Gold only (`500k→25M`, `80%→5%`).
   - **7 Dragon Souls (`#103..#109`, `100%`, permanent)**: Unlocks 1:1 with `1..5` stars.
   - **5-Color Stones (`cmd=11`)**: 5 independent built-in slots (NEVER inject fake `opt 3 = 10` stars!); max 1 stone per color (`Đỏ #145..151/#368`, `Xanh dương #124..130/#366`, `Vàng #131..137/#365`, `Cam #138..144/#371`, `Xanh lá #117..123/#370`); removable via `#448 Bùa gỡ đá khảm`.
3. **Zero Deprecated Stones Rule**: Never re-introduce `#110..116`, `#163..169`, `#214..215`, `#364`, `#367`, `#369`, `#437`, `#457` into shops, drops, chests, or quests.

## Build, Verify & New-Feature Rule
- **New Item / Forge Mechanic Rule (`tlr-new-feature`)**: NEVER dump new item systems (e.g. Dragon Ball wish, Trade, Lucky Wheel, new NPC craft) into `ItemUseManager.java`, `BagEquipManager.java`, or `GameWorld.java`. Create a dedicated `<Feature>Manager.java` (`<= 400` lines) with a 1-line hook + `FeatureFlags.java` flag; when unlocking `ForgeSystem.java`, split sub-modes (`Upgrade`, `SoulAwaken`, `DragonSoul`, `ColorStone`) into `<= 400`-line files if expanded.
- Note Java name-shadowing trap in Client dialogs: always resolve inner enums `alv$d`, `atq$e`, `atq$b` via `aod.resolveObfEnum(...)`.
- Always run `python scripts/verify_game.py` (`VERIFY_GAME_ALL_GREEN`) after any edit (and `python scripts/build_client.py` if Client modified).
