# Shop Bùa Chuẩn NRO (`Cửa Hàng Bùa`) Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Build the authentic Ngọc Rồng Online 10-Charm Shop (`1 giờ / 8 giờ / 1 tháng`) + Daily Free 1h Random Charm at NPC Bà Hạt Mít (`#10` across `#8/#3/#13/#28/#79`), with real-time offline-counting expiry, additive Wisdom stacking (`×9` max, no `×24`), NRO `x4` icons (`419506..419515.png`), and full PC + Android Client compatibility.

**Architecture:** Isolate all charm definitions, gem pricing, real-time duration stacking, daily free 1h claim, JSON helpers, and gameplay query helpers into a single `<= 400`-line server module (`CharmShopManager.java`) gated by `FeatureFlags.ENABLE_CHARM_SHOP = true`. Reuse native Client `ShopPanel` (`cmd=61`) with dedicated `shopId` band `[700_000..799_999]`, fix `TlrServerMain` `cmd=61 sub=0` wire field order (`itemSlotIdx, tabIdx, shopId, itemTplId, qty`), and add lightweight Client hooks (`CharmShopClientHelper`, `aqw.java`, `ExtendedEquipTooltipHelper`, `patch_ady_v2.py` on `ye.r()` & `aqv$a$1`) for seamless live refresh, tab preservation, remaining-time display, and hiding `"Mua nhiều"`.

**Tech Stack:** Java 8 (`--release 8` Client, Java 17/21 Server), LibGDX (`tlr103` bytecode), Python 3 (`version_item` binary updater + `patch_ady_v2.py` + `build_client.py` + `verify_game.py`), KryoNet binary protocol (`cmd=61`, `cmd=54`).

**Spec:** [docs/superpowers/specs/2026-12-14-charm-shop-design.md](../specs/2026-12-14-charm-shop-design.md)

## Global Constraints
- Branch strictly off `main` as `feature/charm-shop` (leave `feature/fix-apk-camera-zoom` untouched on GitHub until explicitly merged; NEVER edit directly on `main`; NEVER delete feature branches after merge).
- File caps (hard-enforced by `RegressionSmokeVerifier`): `CharmShopManager.java <= 400`, `CharmShopSmokeTest.java <= 400`, `PlayerAccount.java <= 1800` (currently `1793`!), `TlrServerMain.java <= 1400`, `WorldConfig.java <= 1200`, `GameWorld.java <= 700` (do NOT touch `GameWorld.java`), `AGENTS.md < 23,800` bytes.
- Never delete/overwrite `Server/data/players/*.json`, `Client/game.jar.bak_tlr103`, or APK keystores.
- Only read the 7 requested NRO icon PNGs (`1403..1409.png`) from `Tham_Khao/Nguon_Ngoai/SRC NRO NEW 01/Server/resources/normal/image/4/icon/`; place 10 isolated 6-digit PNGs (`419506..419515.png`) in `Assets_Game/04_Vat_Pham/19_Item_Time/` and run `python scripts/sync_assets.py`.
- Client UI strictly uses `UiPalette` (`#FFE040`, `#FFFFFF`, `#7CFF5B`, `#7AE8FF`, `#FF6B5B`) and font size `>= 24.0f`, Zero-GC on render/tick paths, D8/Android safe.
- Mandatory verification gates: `python scripts/build_client.py` (`ALL_CLASSES_VERIFIED_OK=3484` + `-Xverify:all` 0 errors) and `python scripts/verify_game.py` (`VERIFY_GAME_ALL_GREEN`).

## Review Focus
1. **365-day stack cap & negative/spoofed packet inputs on `cmd=61 sub=0`**: Buying when already at cap must reject BEFORE deducting gems; spoofed `qty <= 0`, `qty > 1`, `tabIdx` outside `0..2`, non-charm `itemTplId`, or buying from a map without NPC `#10` must fail with zero gem loss.
2. **Real-time offline expiry vs JSON persistence**: Expired charms (`expireMs <= now`) must immediately stop granting effects, be omitted from JSON save/load, and NOT freeze remaining ms on logout/login.
3. **Concurrent/repeated claim of Daily Free 1h Charm (`Asia/Ho_Chi_Minh`)**: Claiming twice on the same VN date must reject atomically inside `synchronized (p)` without adding time; claiming on the next VN date must succeed and stack onto any existing charm duration; must require a valid Bà Hạt Mít map.
4. **`Bùa Bất Tử` (`#510`) at `1 HP` vs Bosses/PvP/Shield**: When `p.hp == 1L` with active `#510`, mob hits deal `0` damage (`applyMobDamage` & `applyFixedEquipMobDamage`) and grant `0` EXP until `p.hp > 1L`, while Boss/PvP attacks and self-heals (`#18`, `#21`, `#37`, Senzu Bean) continue working normally and Bosses/PvP can still kill the player.
5. **Non-leakage firewall for PvE charms**: `Bùa Trí Tuệ` (`×9` max) must NOT multiply World/Dungeon/Duel Boss EXP, `#95` punching dummy EXP, `#20` straw man EXP, Story/Daily/Doanh Trại clear EXP, or AFK clan-share EXP; `Bùa Mạnh Mẽ / Da Trâu / Oai Hùng / Đệ Tử` must NOT apply in Boss or PvP combat; `Bùa Thu Hút` must pick up both Master-killed AND Pet-killed owned drops while NEVER auto-picking Black Star Event Balls (`#289..#295`).

---

### Task 1: Branch Setup + Import 10 NRO Charm Icons & `version_item` Entries (`#506..#515`)

**Files:**
- Create: `scripts/import_charm_icons.py`
- Create: `Assets_Game/04_Vat_Pham/19_Item_Time/419506.png` .. `419515.png` (10 isolated `64×64` PNGs)
- Modify: `Server/data/versions/version_item` (append `#506..#515`, bump `itemVersion` +1)
- Modify (if present): `Assets_Game/04_Vat_Pham/19_Item_Time/danh_sach_vat_pham.json`

**Interfaces:**
- Produces: Item templates `#506..#515` (`type=19`, `classId=0`, `iconId=419506..419515`, `maxStack=1`, `isUpToUp=false`, `levelReq=0`) in `DataMain.ITEMS` and synced icon files `419506.png..419515.png` in `Assets_Game/04_Vat_Pham/19_Item_Time/`.

- [ ] **Step 1: Switch to clean `feature/charm-shop` branch off `main`**

Run: `git checkout main; git checkout -b feature/charm-shop`
Expected: Switched cleanly to new branch `feature/charm-shop` at `main` (`a82206e1`), with `docs/superpowers/specs/2026-12-14-charm-shop-design.md` and `docs/superpowers/plans/2026-12-14-charm-shop.md` present.

- [ ] **Step 2: Write idempotent `scripts/import_charm_icons.py`**

Reuse `parse_version_item` / `serialize_version_item` format from `scripts/update_item_balance_version.py`:
- Copy the 7 NRO x4 `64×64` PNGs from `Tham_Khao/Nguon_Ngoai/SRC NRO NEW 01/Server/resources/normal/image/4/icon/` (`1403..1409.png`) into 10 dedicated files `419506.png..419515.png` per Spec Section 4.1 (`506->1403`, `507->1404`, `508->1405`, `509->1406`, `510->1407`, `511->1408`, `512->1409`, `513->1403`, `514->1406`, `515->1407`).
- Insert or update items `#506..#515` in `Server/data/versions/version_item` (`type=19`, `classId=0`, `maxStack=1`, `isUpToUp=False`, `levelReq=0`) with exact Vietnamese names & descriptions from Spec Section 4.1; bump `itemVersion` by 1 only when changed; round-trip verify with `parse_version_item`.
- Update `Assets_Game/04_Vat_Pham/19_Item_Time/danh_sach_vat_pham.json` if that JSON exists.

- [ ] **Step 3: Execute import and asset sync**

Run: `python scripts/import_charm_icons.py; python scripts/sync_assets.py`
Expected: `10` PNGs created (`64×64`), `version_item` bumped cleanly (`items=508`), `sync_assets.py` exits `0`.

- [ ] **Step 4: Verify DataMain loads `#506..#515` cleanly**

Run: `python scripts/verify_game.py`
Expected: `VERIFY_GAME_ALL_GREEN` (baseline stays green with new item templates & icons).

- [ ] **Step 5: Commit Task 1**

Run: `git add scripts/import_charm_icons.py Assets_Game/04_Vat_Pham/19_Item_Time/ Server/data/versions/version_item docs/architecture/asset-manifest.jsonl docs/superpowers/; git commit -m "feat(charm-shop): import 10 NRO charm icons and version_item #506..#515"`

---

### Task 2: Core `CharmShopManager.java`, Persistence, NPC `#10` Placement & `cmd=61` Wire Fix

**Files:**
- Create: `Server/src/tlr/server/CharmShopManager.java` (`<= 400` lines)
- Modify: `Server/src/tlr/server/FeatureFlags.java` (add `ENABLE_CHARM_SHOP = true`)
- Modify: `Server/src/tlr/server/PlayerAccount.java` (keep `<= 1800` lines — add `charmExpireMs` & `lastFreeCharmDate` + 2-line JSON save/load delegation to `CharmShopManager`, trimming a few excess blank/comment lines if needed to stay `<= 1796`)
- Modify: `Server/src/tlr/server/TlrServerMain.java:1014-1027` (fix `cmd=61 sub=0` wire order: `itemSlotIdx`, `tabIdx`, `shopId`, `itemTplId`, `qty` + route `CharmShopManager.isCharmShopId(shopId)`)
- Modify: `Server/src/tlr/server/ItemTradePolicy.java` (lock `#506..#515`)
- Modify: `Server/src/tlr/server/ShopManager.java` (reject `#506..#515` in regular `isPurchasableInShop` / `handleShopBuy`)
- Modify: `Server/src/tlr/server/NpcDialogueManager.java` (add `"Thưởng Bùa 1h miễn phí"` when `!hasClaimedDailyFreeCharm(p)` + `"Cửa hàng bùa"` to NPC `#10` menu and handler)
- Modify: `Server/src/tlr/server/WorldConfig.java:538-602` (add NPC `#10` to `#8 Làng Aru` at `900f`, `#3 Làng Neiru` at `640f` shifting mobs to `1160f`, `#13 Làng Kakarot` at `880f`, keeping Safe Zone `>= 500px`)
- Modify: `Server/src/tlr/server/HubWorldManager.java:76-88` (add NPC `#10` at `1360f` in `#79 Siêu Thị`, spacing 10 NPCs `240..2760` step `280px`)
- Modify: `Server/src/tlr/server/HubMapsSmokeTest.java:85-92` (include `#10` in `#79 Siêu Thị` NPC list assertion)
- Modify: `Server/src/tlr/server/StudioDataExportService.java` (mark `#506..#515` as non-regular shop / charm shop metadata safely)

**Interfaces:**
- Consumes: `DataMain.ITEMS` (`#506..#515`), `PacketWriter.send`, `PacketWriter.writeItem`, `PacketWriter.sendCurrencies`, `PacketWriter.sendToast`, `PlayerTradeManager.rejectIfTrading`, `QuestManager.incrementDaily`.
- Produces (used by Tasks 3 & 5):
  - Constants: `CHARM_SHOP_ID_BASE = 700_000`, `CHARM_SHOP_ID_MAX = 799_999`, `CHARM_WISDOM_X2 = 506`, `CHARM_POWER = 507`, `CHARM_TOUGH_SKIN = 508`, `CHARM_MAJESTIC = 509`, `CHARM_IMMORTAL = 510`, `CHARM_STAMINA = 511`, `CHARM_MAGNET = 512`, `CHARM_DISCIPLE = 513`, `CHARM_WISDOM_X3 = 514`, `CHARM_WISDOM_X4 = 515`.
  - `public static boolean isCharmItemId(int templateId)`
  - `public static boolean isCharmShopId(int shopId)`
  - `public static boolean isBabaCharmMap(int mapId)` (`28, 79, 8, 3, 13`)
  - `public static boolean hasCharm(PlayerAccount p, int charmId, long now)`
  - `public static long getCharmExpireMs(PlayerAccount p, int charmId, long now)`
  - `public static double getWisdomExpBonus(PlayerAccount p, long now)` (returns `0.0` if none, else `(sum - 1.0)` where `sum = (has506?2:0)+(has514?3:0)+(has515?4:0)`)
  - `public static boolean isFieldMobForWisdom(GameWorld.LiveMob m)` (`m != null && !m.isWorldBoss && m.worldBossId == 0 && m.templateId != 20 && m.templateId != 95`)
  - `public static boolean hasClaimedDailyFreeCharm(PlayerAccount p)`
  - `public static void openCharmShop(PlayerAccount p)`
  - `public static void handleCharmShopBuy(PlayerAccount p, int tabIdx, int itemTplId, int qty)`
  - `public static int handleClaimDailyFreeCharm(PlayerAccount p)` (returns granted charmId `506..512`, or `-1` if rejected)
  - `public static void appendJsonFields(StringBuilder sb, PlayerAccount p, long now)`
  - `public static void loadJsonFields(PlayerAccount p, String json, long now)`
  - `public static String formatRemainDuration(long remainMs)`

- [ ] **Step 1: Implement `FeatureFlags.ENABLE_CHARM_SHOP` and `CharmShopManager.java` (`<= 400` lines)**

Implement exact Spec Sections 4.1 & 5.1:
- `CharmDef` table with all 10 charms and exact NRO gem prices for `tab 0 (1h = 3_600_000L)`, `tab 1 (8h = 28_800_000L)`, `tab 2 (30d = 2_592_000_000L)`.
- `openCharmShop(p)`: sends `cmd=61` with rotating `shopId` in `[700_000..799_999]`, `writeBoolean(true)`, `3` tabs (`"Bùa 1 giờ"`, `"Bùa 8 giờ"`, `"Bùa 1 tháng"`), each tab containing all 10 charms with currency `174` (Ngọc) and `inst.expireMs = getCharmExpireMs(p, id, now)` (0L if inactive).
- `handleCharmShopBuy(p, tabIdx, itemTplId, qty)`: reject if `!FeatureFlags.ENABLE_CHARM_SHOP`, trading, `!isBabaCharmMap(p.mapId)`, invalid `tabIdx` (`<0 || >2`), `!isCharmItemId(itemTplId)`, or `qty != 1`. Inside `synchronized (p)`: check `MAX_STACK_MS` (`365L * 86_400_000L`) BEFORE deducting `p.gem`, check `p.gem >= price`, deduct `p.gem`, compute `next = Math.min(now + MAX_STACK_MS, Math.max(now, cur) + durationMs)`, put into `p.charmExpireMs`, if `itemTplId == CHARM_STAMINA && p.stamina <= 0` restore `p.stamina = 1`. Outside lock: `p.save()`, `sendCurrencies`, `incrementDaily(p, 3, 1)`, `sendToast` with `formatRemainDuration(next - now)`, and call `openCharmShop(p)` to refresh UI.
- `handleClaimDailyFreeCharm(p)`: reject if `!FeatureFlags.ENABLE_CHARM_SHOP` or `!isBabaCharmMap(p.mapId)`; inside `synchronized (p)`: check `today = LocalDate.now(VN_ZONE).toString()`; if `today.equals(p.lastFreeCharmDate)` return `-1` with toast; pick random `506..512`, extend `+3_600_000L` (respecting `MAX_STACK_MS`), set `p.lastFreeCharmDate = today`; outside lock `p.save()` & toast.
- JSON save/load helpers pruning expired entries (`<= now`).

- [ ] **Step 2: Wire `PlayerAccount`, `TlrServerMain`, `ItemTradePolicy`, `ShopManager`, `NpcDialogueManager`, `WorldConfig`, `HubWorldManager`, `HubMapsSmokeTest`, `StudioDataExportService`**

- Verify `TlrServerMain.java:1017-1026`:
  ```java
  int itemSlotIdx = in.readInt();
  int tabIdx = in.readInt();
  int shopId = in.readInt();
  int itemTplId = in.readInt();
  int qty = in.readInt();
  if (FeatureFlags.ENABLE_CHARM_SHOP && CharmShopManager.isCharmShopId(shopId)) {
      CharmShopManager.handleCharmShopBuy(p, tabIdx, itemTplId, qty);
  } else if (FeatureFlags.ENABLE_CLAN_SYSTEM && shopId == ClanSkillChestService.CLAN_SHOP_ID) {
      ClanSkillChestService.handleClanShopBuy(p, tabIdx, itemTplId, qty);
  } else {
      GameWorld.handleShopBuy(p, tabIdx, itemTplId, qty);
  }
  ```
- Verify `PlayerAccount.java` stays `<= 1800` lines!
- Verify `WorldConfig.java` & `HubWorldManager.java` place NPC `#10` cleanly at `#8 (900f)`, `#3 (640f)`, `#13 (880f)`, `#79 (1360f)` + existing `#28 (1080f)` with Safe Zone `>= 500px`.

- [ ] **Step 3: Compile & run verification**

Run: `python scripts/verify_game.py`
Expected: `SERVER_BUILD_SUCCESS` and `VERIFY_GAME_ALL_GREEN`.

- [ ] **Step 4: Commit Task 2**

Run: `git add Server/src/tlr/server/; git commit -m "feat(charm-shop): add CharmShopManager, daily free 1h charm, NPC #10 spawns, and cmd=61 shopId fix"`

---

### Task 3: Wire All 10 Authentic NRO Charm Combat, Drop & Pet Hooks

**Files:**
- Modify: `Server/src/tlr/server/PlayerExpLevelManager.java` (add `addPlayerExp(PlayerAccount p, long gain, boolean isMobCombat)` keeping `addPlayerExp(p, gain)` forwarding `false`)
- Modify: `Server/src/tlr/server/ClanPartyFarmService.java:105-115` (pass `CharmShopManager.isFieldMobForWisdom(m)` to `addPlayerExp` for direct attacker only; leave `shareHitExpToClanAllies` at `false`)
- Modify: `Server/src/tlr/server/CombatDamageEngine.java` (`#510 Bùa Bất Tử` `p.hp <= 1L` -> `0L` damage on `LiveMob` in both `applyMobDamage` and `applyFixedEquipMobDamage`; `#507 Bùa Mạnh Mẽ` `raw *= 2.5` in `applyMobDamage` for `!m.isWorldBoss && m.templateId != 20`)
- Modify: `Server/src/tlr/server/MobZoneAiLoop.java` (Mafuba mob kill `addPlayerExp(..., isFieldMobForWisdom(m))`; `#509 Bùa Oai Hùng` clamp `baseAtk = m.level * 12L` for `variantId > 0`; `#508 Bùa Da Trâu` `rawDmg = Math.max(1L, rawDmg / 2L)`; `#510 Bùa Bất Tử` clamp `dealt = Math.max(0L, victim.hp - 1L)` so `victim.hp >= 1L` & sync HP; `#512 Bùa Thu Hút` auto-pick owned drops whole-zone regardless of `p.autoPickItem`, skipping `#289..#295`)
- Modify: `Server/src/tlr/server/SkillCastDispatcher.java:99-171` (`#511 Bùa Dẻo Dai` skips stamina decrement when active)
- Modify: `Server/src/tlr/server/PetSkillCastExecutor.java:63-126` (`#513 Bùa Đệ Tử`: stamina hit threshold `4 -> 10`; mob `rawDmg *= 2L`; mob `tn *= 2L`; pass `fromFieldMob = CharmShopManager.isFieldMobForWisdom(targetMob)` to `PetProfileGrowthService.addPetExp`)
- Modify: `Server/src/tlr/server/PetCombatDamageHandler.java:47-52` (`#513 Bùa Đệ Tử`: mob `rawDmg = Math.max(1L, rawDmg / 2L)`)
- Modify: `Server/src/tlr/server/PetProfileGrowthService.java:273-314` (overload `addPetExp(z, master, rawGain, boolean fromFieldMob)` forwarding `masterShare` via `PlayerExpLevelManager.addPlayerExp(master, masterShare, fromFieldMob)` when `master.hp > 0L`)
- Modify: `Server/src/tlr/server/PetAiLoopService.java:192-205` (`#513 Bùa Đệ Tử`: widen mob `scanRadius` & `maxLeash` when `master.hp > 0L` so Disciple actively hunts mobs wider around Master without requiring Master to stand right next to each mob, while keeping normal `master.hp <= 0L` stop rule)

**Interfaces:**
- Consumes: All query methods from `CharmShopManager` (Task 2).
- Produces: End-to-end live behavior for all 10 charms strictly respecting NRO combat rules and Boss/PvP firewalls.

- [ ] **Step 1: Wire EXP & Combat hooks (`PlayerExpLevelManager`, `ClanPartyFarmService`, `CombatDamageEngine`, `MobZoneAiLoop`, `SkillCastDispatcher`)**

Keep every hook to `1–4` crisp lines gated by `FeatureFlags.ENABLE_CHARM_SHOP` (`tlr-ponytail` & `tlr-new-feature`).
Double-check `Bùa Bất Tử`:
- In `MobZoneAiLoop`: when `!shieldHeld && FeatureFlags.ENABLE_CHARM_SHOP && CharmShopManager.hasCharm(victim, CharmShopManager.CHARM_IMMORTAL, now) && victim.hp > 0L && rawDmg >= victim.hp`, set `rawDmg = Math.max(0L, victim.hp - 1L)` and ensure `victim.hp = 1L` + `PacketWriter.sendHpMpUpdate(victim.conn, victim)` so Client immediately reflects `1 HP` (never `0 HP` / death popup!).
- In `CombatDamageEngine.applyMobDamage` & `applyFixedEquipMobDamage`: right after `m.hp <= 0` guard, if `FeatureFlags.ENABLE_CHARM_SHOP && p.hp <= 1L && CharmShopManager.hasCharm(p, CharmShopManager.CHARM_IMMORTAL, now)` return `0L` immediately (no mob HP loss, no EXP, no leech!).

- [ ] **Step 2: Wire Disciple hooks (`PetSkillCastExecutor`, `PetCombatDamageHandler`, `PetProfileGrowthService`, `PetAiLoopService`)**

- Verify `PetSkillCastExecutor` applies `×2` damage & `×2` TNSM ONLY in the `else` (mob) branch when `!targetMob.isWorldBoss`, NEVER on `hitBoss` or `hitPlayer`!
- Verify `PetProfileGrowthService.addPetExp(z, master, rawGain)` keeps its 3-arg overload forwarding `(z, master, rawGain, false)` so all existing callers/tests compile without breakage, and only calls `PlayerExpLevelManager.addPlayerExp(master, masterShare, fromFieldMob)` when `master.hp > 0L`!
- Verify `PetAiLoopService.java` stays `<= 400` lines (`398` lines right now — stay concise!).

- [ ] **Step 3: Compile & run verification**

Run: `python scripts/verify_game.py`
Expected: `SERVER_BUILD_SUCCESS` and `VERIFY_GAME_ALL_GREEN`.

- [ ] **Step 4: Commit Task 3**

Run: `git add Server/src/tlr/server/; git commit -m "feat(charm-shop): wire all 10 authentic NRO charm combat, drop, and disciple hooks"`

---

### Task 4: Client Polish (`CharmShopClientHelper`, `aqw`, `ExtendedEquipTooltipHelper`, `ye.r()` & `aqv$a$1`)

**Files:**
- Create: `Client/patch_src/CharmShopClientHelper.java` (`<= 140` lines)
- Create: `Client/patch_src/aqw.java` (`<= 100` lines — clean override of `TabShopV2` preserving active tab on Charm Shop refresh)
- Modify: `Client/patch_src/ExtendedEquipTooltipHelper.java` (append active remaining-time / inactive status line for `#506..#515` using `UiPalette`)
- Modify: `scripts/patch_ady_v2.py` (2 targeted bytecode hooks: (1) in `ye.r()` keep `ShopPanel` open if already visible & receiving Charm Shop refresh; (2) in `aqv$a$1.clicked` pass single-button `[atq.u]` via `CharmShopClientHelper.buildShopPopupButtons(ait)` so `"Mua nhiều"` is hidden for Charm Shop `[700_000..799_999]`)

**Interfaces:**
- Consumes: `afz.al` (`aiu`), `ait`, `aiv`, `agh`, `atq.u`, `atq.v`, `UiPalette`.
- Produces:
  - `CharmShopClientHelper.isCharmShopId(int shopId)`
  - `CharmShopClientHelper.isCharmItemId(int tplId)`
  - `CharmShopClientHelper.shouldKeepShopOpenOnRefresh(alv shopPanel)`
  - `CharmShopClientHelper.buildShopPopupButtons(ait itemShop)`
  - `CharmShopClientHelper.appendCharmTooltipLine(agh item, StringBuilder sb)`

- [ ] **Step 1: Inspect `alx.class` & `ye.r()` & `aqv$a$1` with `javap` before writing Client patch**

Verify exact field/method signatures in `Client/game.jar.bak_tlr103` for `alx` (active tab index getter/field on `alx` superclass of `aqw`) and exact bytecode offsets in `ye.r()` and `aqv$a$1.clicked`.

- [ ] **Step 2: Create `CharmShopClientHelper.java`, `aqw.java`, hook `ExtendedEquipTooltipHelper.java`, and add `patch_ye_shop_refresh()` + `patch_aqv_shop_buttons()` in `scripts/patch_ady_v2.py`**

- Ensure `aqw.java` keeps Zero-GC pool behavior identical to vanilla `aqw` while preserving the active tab index `0..2` whenever both previous `this.b` and new `afz.al.a` are in `[700_000..799_999]`.
- Ensure `CharmShopClientHelper.appendCharmTooltipLine` uses `UiPalette.DESC_SCALE_TAG` + `UiPalette.TAG_GREEN` (`"Đang kích hoạt · Còn lại: ..."`) or `UiPalette.TAG_ICE` (`"Chưa kích hoạt — bấm Mua để cộng dồn ngay"`), `>= 24pt`, Zero-GC.

- [ ] **Step 3: Build & bytecode-verify Client (`-Xverify:all`)**

Run: `python scripts/build_client.py`
Expected: `CLIENT_BUILD_AND_VERIFY_SUCCESS` and `ALL_CLASSES_VERIFIED_OK=3484` with `0` bytecode errors.

- [ ] **Step 4: Commit Task 4**

Run: `git add Client/patch_src/ scripts/patch_ady_v2.py; git commit -m "feat(charm-shop): preserve shop tab, hide Mua nhieu, and render live charm duration on Client"`

---

### Task 5: Comprehensive `CharmShopSmokeTest.java`, Docs Sync & Full Verification

**Files:**
- Create: `Server/src/tlr/server/CharmShopSmokeTest.java` (`<= 400` lines)
- Modify: `Server/src/tlr/server/RegressionSmokeVerifier.java` (register `CharmShopManager.java` & `CharmShopSmokeTest.java` in 400-line cap set + invoke `CharmShopSmokeTest.verifyAll(root)`)
- Modify: `AGENTS.md` (add concise routing entry while keeping total file size `< 23,800` bytes!)
- Modify: `docs/feature-status.md` (document `Shop Bùa` entry under locked features)
- Modify: `GDD.md` (document Bà Hạt Mít `#10` 5 locations + 10 Charms + Daily Free 1h Charm)

**Interfaces:**
- Consumes: `CharmShopManager`, `DataMain`, `WorldConfig`, `PlayerAccount`, `PlayerExpLevelManager`, `CombatDamageEngine`, `MobZoneAiLoop`, `SkillCastDispatcher`, `PetCombatDamageHandler`, `PetSkillCastExecutor`, `PetProfileGrowthService`, `NpcDialogueManager`, `ItemTradePolicy`, `ShopManager`.
- Produces: `CharmShopSmokeTest.verifyAll(Path rootDir)` returning passed check count.

- [ ] **Step 1: Write `CharmShopSmokeTest.java` (`<= 400` lines) covering all 10 charms + all 5 Review Focus items**

Assertions must cover:
1. All 10 item templates `#506..#515` loaded in `DataMain.ITEMS` (`type=19`, `maxStack=1`, `isUpToUp=false`, `iconId=419506..419515`) & all 10 PNGs exist (`64×64`) in `Assets_Game/04_Vat_Pham/19_Item_Time/`.
2. NPC `#10` present in all 5 maps (`#28, #79, #8, #3, #13`) with Safe Zone `>= 500px` and menu containing `"Thưởng Bùa 1h miễn phí"` (before claim) & `"Cửa hàng bùa"`.
3. `handleCharmShopBuy`: exact gem deduction for `1h / 8h / 1 tháng`, stacking `Math.max(now, cur) + durationMs`, `365d` cap rejection without deducting gems, spoofed `qty != 1` / invalid `tabIdx` / wrong map / insufficient gems / trading rejection, `ItemTradePolicy` lock & `ShopManager.isPurchasableInShop == false`.
4. `handleClaimDailyFreeCharm`: claims once (`506..512`, `+1h`), second claim same VN day returns `-1`, next-day date resets cleanly, wrong map rejected.
5. JSON persistence round-trip: active charm preserved with wall-clock `expireMs` (NOT frozen on logout!), expired charm pruned on load/save, `lastFreeCharmDate` persisted.
6. Wisdom additive stacking matrix (`#506/#514/#515`): `0 -> ×1`, `x2 -> ×2`, `x3 -> ×3`, `x4 -> ×4`, `x2+x3 -> ×5`, `x2+x4 -> ×6`, `x3+x4 -> ×7`, `x2+x3+x4 -> ×9` (NEVER `×24`), plus `Mật ong -> ×10`; firewall verifying Boss / `#95` / `#20` / Quest EXP / AFK clan-share are NOT multiplied, while Master's `30%` share from Pet field-mob hit IS multiplied.
7. Combat & utility charms: `#507` Mạnh Mẽ (`+150%` mob dmg, `0%` Boss/PvP), `#508` Da Trâu (`-50%` mob dmg, `0%` Boss/PvP), `#509` Oai Hùng (Elite/Leader `baseAtk == normal`), `#510` Bất Tử (lethal mob clamps to `1 HP`, at `1 HP` mob damage == `0L` & `0` EXP, heals to `> 1 HP` resumes normal damage, PvP/Boss still kill), `#511` Dẻo Dai (no stamina drain), `#512` Thu Hút (auto-picks Master & Pet owned drops even with `autoPickItem=false`, skips `#289..#295`), `#513` Đệ Tử (`×2` mob dmg, `-50%` mob dmg taken, `×2` pet mob EXP, `10`-hit stamina step, dead master receives `0` EXP).
8. Client static lock checks: `CharmShopClientHelper.java`, `aqw.java`, `ExtendedEquipTooltipHelper.java`, `patch_ady_v2.py` hooks, and `TlrServerMain.java` wire order fix (`itemSlotIdx, tabIdx, shopId`).

- [ ] **Step 2: Register in `RegressionSmokeVerifier.java`, update `AGENTS.md` (`< 23,800` B), `docs/feature-status.md`, `GDD.md`**

- [ ] **Step 3: Run full verification suite**

Run: `python scripts/build_client.py; python scripts/verify_game.py`
Expected: `CLIENT_BUILD_AND_VERIFY_SUCCESS`, `ALL_CLASSES_VERIFIED_OK=3484`, `VERIFY_GAME_ALL_GREEN`.

- [ ] **Step 4: Commit & push `feature/charm-shop`, then run Independent QA (`tlr-ponytail-review`)**

Run: `git add Server/src/tlr/server/CharmShopSmokeTest.java Server/src/tlr/server/RegressionSmokeVerifier.java AGENTS.md docs/feature-status.md GDD.md; git status --short; git commit -m "test(charm-shop): add CharmShopSmokeTest and sync docs"; git push -u origin feature/charm-shop`
Expected: Clean push to `origin/feature/charm-shop` (keeping `asset new/` untracked and untouched), ready for QA review before merge approval.
