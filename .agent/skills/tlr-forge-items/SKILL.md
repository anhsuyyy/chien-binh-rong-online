---
name: tlr-forge-items
description: >-
  Use this skill when modifying equipment stats, item drops, NRO Training Armor
  (1000 mins at #25 Mr. Satan), or the Equipment Forging systems at NPC Ba Hat Mit
  (#10) and Quoc Vuong Namek (#8): Compound +10% Upgrade (+1..+10), Soul Awakening
  (1..5 stars), 7 Dragon Souls, 5-Color Stone Socketing/Removal, and 2/3 Stone Merging.
---

# TLR Equipment, Forging & NRO Training Armor (`Reviewed: 2026-12-09`)

## Primary Single-Responsibility Files (`<= 400` lines each!)
- **Math, Rates & Stone/Soul Config (`<= 400` lines)**: [ForgeConfig.java](../../../Server/src/tlr/server/ForgeConfig.java)
- **Upgrade `+1 → +10` (`<= 400` lines)**: [ForgeUpgradeManager.java](../../../Server/src/tlr/server/ForgeUpgradeManager.java) + Client [asi.java](../../../Client/patch_src/asi.java), [asz.java](../../../Client/patch_src/asz.java)
- **5-Color Stone Socket/Remove & 2/3 Merge (`<= 400` lines)**: [ForgeStoneManager.java](../../../Server/src/tlr/server/ForgeStoneManager.java) + Client [asx.java](../../../Client/patch_src/asx.java), [ary.java](../../../Client/patch_src/ary.java), [asp.java](../../../Client/patch_src/asp.java), [aso.java](../../../Client/patch_src/aso.java)
- **Soul Awakening `1 → 5 sao`, 7 Dragon Balls & 7 Dragon Souls (`<= 400` lines)**: [ForgeSoulManager.java](../../../Server/src/tlr/server/ForgeSoulManager.java) + Client [asu.java](../../../Client/patch_src/asu.java), [asv.java](../../../Client/patch_src/asv.java)
- **NRO Training Armor `1,000 mins` (`<= 400` lines)**: [TrainingArmorManager.java](../../../Server/src/tlr/server/TrainingArmorManager.java) + Client [aog.java](../../../Client/patch_src/aog.java) (`slot 7 "Giáp LT"`)
- **Facade & Tooltip Rebuilder (`<= 400` lines)**: [ForgeSystem.java](../../../Server/src/tlr/server/ForgeSystem.java)
- **Trade Lock Policy & Smoke Tests (`<= 400` lines)**: [ItemTradePolicy.java](../../../Server/src/tlr/server/ItemTradePolicy.java), [ItemBalanceTradeLockSmokeTest.java](../../../Server/src/tlr/server/ItemBalanceTradeLockSmokeTest.java), [all.java](../../../Client/patch_src/all.java) (lock sprite `11561`)
- **Extended Equips (Ô 4/5/6/7, Cold `-50%`, Free-Flight Mounts & Suno `#36`)**: [ExtendedEquipManager.java](../../../Server/src/tlr/server/ExtendedEquipManager.java), [ExtendedEquipSmokeTest.java](../../../Server/src/tlr/server/ExtendedEquipSmokeTest.java) + Client [ExtendedEquipTooltipHelper.java](../../../Client/patch_src/ExtendedEquipTooltipHelper.java), [BossEngine.java](../../../Client/patch_src/BossEngine.java) (`Lạnh -50%`)
- **Mob Drops, Bag Equip, Shops & Data**: [MobDropPickupManager.java](../../../Server/src/tlr/server/MobDropPickupManager.java), [BagEquipManager.java](../../../Server/src/tlr/server/BagEquipManager.java), [ShopManager.java](../../../Server/src/tlr/server/ShopManager.java), [amc.java](../../../Client/patch_src/amc.java), `Server/data/versions/version_item` (`v164`, synced via `scripts/update_item_balance_version.py`)

## Core Verified Rules
1. **1-Bracket `%` Stat Formula & Caps (`PlayerAccount`)**:
   - Compute `Base_HP` (`400*(Lv+alloc)` + Pants + Red Stones + Winter Coat), `Base_KI` (`400*(Lv+alloc)` + Shoes + Blue Stones), `Base_Atk` (`20*(Lv+alloc)` + Gloves + Yellow Stones), `Base_Def` (`2*(Lv+alloc)` + Armor + Winter Coat + Piccolo Transform), then multiply by ONE combined `%` bracket `(1 + sum(%)/100)` (`MaxHP`: Costume+Acc+DB7+Transform+Monkey+Whistle+Buff; `MaxKI`: Costume+Acc+DB6+Transform+Buff; `Atk`: Costume+Acc+DB3+TrainingArmor+Transform+Kaioken+Buff; `Def`: DB2+Transform). Cold `-50%` halves final `MaxHP` and `Atk` if uninsulated.
   - Caps: `Crit 95%` (`Monkey 100%`), `Dodge 60%`, `HP Leech 50%`, `KI Leech 50%`, `Reflect 60%`, `Melee/Beam Armor Pierce 60%`.
2. **Equipment Scope, Quality Tiers (`White/Yellow/Red`) & Trade Lock (`11561`)**:
   - **4 Main Equips (`#0 Áo` Def, `#1 Quần` HP+HP/5s, `#2 Găng` Atk, `#3 Giày` KI+KI/5s)**: Free trade (`🔓`). NPC Shop sells `100%` White (`Lv.0/10/20/30/50 = 3k/20k/80k/250k/1M Gold`). Field drops roll **White (`-5%..+5%`, `#FFFFFF`)**, **Yellow (`+6%..+15%`, `#FFE040`)**, or **Red (`+16%..+30%`, `#FF5555`)** with hidden `opt 124 (__TLR_Q__#)` stripped from body and rendered as colored item name in `atq`.
   - **Trade Lock (`ItemTradePolicy`)**: **🔒 Locked** (renders corner lock icon `11561` in `all.java` + `"Không thể giao dịch"` in `atq`): Costumes (`76`), Accessories (`4`), Mounts (`9`), Training Armors (`#219..#221`), Winter Coats (`#432..#436`), Chests/Capsules (`#203..#205`, `#337/#338`), Quest items (`type=75` except `#448`), `#192 Tenis Ship`, Dungeon/Zone tickets (`#178, #250, #275, #315, #378`), `#235 Stat Reset`. **🔓 Free**: 4 Main Equips (any upgrade/stone/star), `#101/#102`, 5-Color Stones, 7 Dragon Souls, 7 Dragon Balls, `#239`, `#448`, `#175`, `#207`, Beans, 1-use Ships, Buffs/Food.
   - **NRO Training Armor (`bodyPart=7`: `#219` `1M`, `#221` `5M`, `#220` `20M Gold`)**: Sold at `#25 Mr. Satan`. CANNOT Upgrade/Socket 5-Color Stones; CAN Soul Awaken (`1→5 sao`) & Socket Dragon Balls/Souls at `#8 Quốc Vương Namek`. Accumulates `+1 min/online min` up to `1,000 mins` (`opt 38`): wearing gives `-10/-20/-30%` Atk + activates socketed stars; unequipped (last unequipped only) gives `+10/+20/+30%` Atk (`-1 min/min`) with socketed stars INACTIVE.
3. **Compound `+10%` Half-Up Upgrade (`+1 → +10`, `cmd=46` at `#10 Bà Hạt Mít`)**:
   - Formula: `next = (prev * 11L + 5L) / 10L` (4 Main Equips only). NO `+N` text on slot; 5 border colors (every 2 levels) + 10 aura rows.
   - Rates `{85, 70, 55, 40, 28, 20, 14, 9, 5, 3}%`, Gold `{50k, 150k, 400k, 800k, 2M, 4M, 8M, 15M, 28M, 50M}`, `#102` `{2, 4, 6, 9, 12, 16, 20, 26, 32, 40}`. Checkpoints without `#239`: `curLv 4..6 → +4`, `curLv 7..9 → +7` (both `-10%` base). Merge `cmd=68`: `10 × #101 + 100,000 Gold → 1 × #102` (`100%`).
4. **5-Color Stones (`Lv.1..7`), Merging (`cmd=43`) & Star Socketing (`cmd=103, 1`)**:
   - Stones: **Red** (`1,000..25,000 HP`), **Blue** (`1,000..25,000 KI`), **Yellow** (`60..1,400 Atk`), **Orange** (`0.5%..4.5% CritDmg`), **Green** (`0.2%..2.0% Crit`). Merge: `2 stones (50%)` or `3 stones (100%)`, Gold `{100k, 250k, 500k, 1M, 2.5M, 5M}`. Remove via `#448`.
   - **Star Socketing (`1..5` stars at `#8`, 100%, permanent, duplicates allowed)**: accepts BOTH **7 Dragon Balls (`#182..#188`)** (`#188 +5% MaxHP`, `#187 +5% MaxKI`, `#186 +5% HP/30s`, `#185 +5% KI/30s`, `#184 +3% Atk`, `#183 +2% Def`, `#182 +2% Dodge`) AND **7 Dragon Souls (`#103..#109`, matched to `409103..409109.png`)** (`#103 Phản kích +5% Reflect`, `#104 Luyện tập +5% TNSM`, `#105 Sinh khí +5% KI Leech`, `#106 Sinh lực +5% HP Leech`, `#107 Tài lộc +5% Mob Gold`, `#108 Phá giáp +5% Melee Pierce`, `#109 Phá khí +5% Beam Pierce`).
5. **Spawns, Field Drops, Shop Currency Split & Extended Equips**:
   - Spawns: **Tinh Anh `1.5%` (`×4` Gold)**, **Thủ Lĩnh `0.4%` (`×8` Gold)**, Boss (`×25` Gold); `baseGold = 120 + lv*150 + rand(100)`. Regular mobs cap `2` drops (+ separate quest items); weak zones (`mobLv < playerLv - 10`) cut drops to `1/3`. Stone drop tiers: `75% Lv.1 / 18% Lv.2 / 6% Lv.3 / 1% Lv.4`.
   - Drops: Normal (`45%` Gold, `3%` Bean, `18%` `#101`, `5%` `#102`, `4%` Stone, `0.5%` Soul, `1.2%` Equip 80/18/2, `0.15%` DB7, `0.10%` DB6); TA (`100%` Gold, `5%` Bean, `45%` `#101`, `20%` `#102`, `18%` Stone, `6%` Soul, `12%` Equip 50/40/10, `4.5%` DB5–7); TL (`100%` Gold, `60%` `1–2` `#102`, `35%` Stone, `18%` Soul, `35%` Equip 25/50/25, `20%` DB4–7, `25%` `1–2` Gem); Boss (`100%` Gold, `100%` `3` `#102`, `30%` Soul, `40%` Equip 0/65/35, `25%` DB by tier, `25%` Boss equip/costume, `5–15` Gem, `15%` `#175` at Lv.40+).
   - **Gem Shop (`#174`) vs Gold Shop (`#170`)**: `#10 Bà Hạt Mít` sells `#448` (`15 Gem`) & `#239` (`25 Gem`); `#192` (`50 Gem`); `#235` (`30 Gem`); Costumes (`80/200/400/450–500 Gem`, max `+30%`); Accessories (`#248/#249/#274/#309`: `60/120/220/350 Gem`, `+2/4/6/8% Crit`, `+3/6/9/12% HP/KI/Atk`); 9 Mounts (`#213..#453`: `80..500 Gem`, free flight, NO flat HP/KI/Atk, tiered TNSM/Gold/Leech/Regen). Suno `#36` (`#54`) sells Winter Coats `#432..#436` (`500,000 Gold`, `+6,000 HP`, `+150 Def`, Cold resist, excluded from all forging).

## Build & Verify
- Always run `python scripts/build_client.py` (when touching Client) and `python scripts/verify_game.py` (`VERIFY_GAME_ALL_GREEN`).
