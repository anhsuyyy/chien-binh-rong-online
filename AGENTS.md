# AGENTS.md — Quy Tắc Định Tuyến Từng File Nhỏ & Chống Lỗi Chéo (`Chiến Binh Rồng Online`)

Để làm việc chính xác, **chống hỏng chéo tính năng cũ** và **KHÔNG tốn token đọc lại toàn bộ dự án**, mọi AI Agent làm việc tại `D:\VibeCode\TLR` **BẮT BUỘC** tuân thủ quy tắc **1 Việc = Mở Đúng 1 File Nhỏ** dưới đây:

> **Kỷ luật Bắt buộc theo Vai trò**:
> - **Đội Kỹ thuật** (viết code, sửa bug, tách module): luôn đọc trước [tlr-ponytail](.agent/skills/tlr-ponytail/SKILL.md).
> - **Đội QA** (kiểm duyệt diff/PR, soi tải & hồi quy): luôn đọc trước [tlr-ponytail-review](.agent/skills/tlr-ponytail-review/SKILL.md).

## 1. Bảng Định Tuyến Từng File Đơn Nhiệm (`76 → 490` dòng/file)
- **Đọc [docs/feature-status.md](docs/feature-status.md) trước khi sửa tính năng** để biết mục nào đang **`[ĐÃ KHÓA CHUẨN TRONG MAIN]`** (cấm tự ý sửa lan man) và mục nào bật qua [FeatureFlags.java](Server/src/tlr/server/FeatureFlags.java).
- **KHÔNG** quét `Tham_Khao/`, `Assets_Game/` hoặc đọc cả `GDD.md` từ đầu đến cuối; **chỉ mở đúng file bé tương ứng với việc đang làm**:

| Việc đang sửa (1 Việc = 1 File riêng) | Skill đọc trước | File Server đơn nhiệm (`Server/src/tlr/server/`) | File Client (nếu chạm UI/VFX) | Kiểm chứng bắt buộc |
| :--- | :--- | :--- | :--- | :--- |
| **Điểm 5 chỉ số** (`HP/KI/SĐ/Giáp/CM`) | `tlr-combat-skills` | `StatPointManager.java` (`86` dòng), `PlayerAccount.java` | `aop.java`, `aga.java` | `verify_game.py` (+ `build_client.py`) |
| **Học & Nâng cấp kỹ năng** (`#207`) | `tlr-combat-skills` | `SkillLearnManager.java` (`76` dòng) | `aop.java` | `verify_game.py` |
| **EXP, Tiềm năng (`ΔLv ±5`) & Lên cấp** | `tlr-combat-skills` | `PlayerExpLevelManager.java` (`100` dòng) | — | `verify_game.py` |
| **Mở giới hạn Level** (`50-60-70-80` `#8`) | `tlr-map-quest` | `LevelCapManager.java` (`119` dòng) | — | `verify_game.py` |
| **Đấm cận chiến & 3 Chưởng V2** (`#33..35`) | `tlr-combat-skills` | `BasicAttackBeamSkills.java` (`304` dòng) | `V2SkillEngine.java` | `verify_game.py` |
| **Chiêu hệ Trái Đất** (`TDHS, Kaioken, QCKK, DCTT, Thôi miên`) | `tlr-combat-skills` | `EarthSkillExecutor.java` (`477` dòng) | `V2SkillEngine.java` | `verify_game.py` |
| **Chiêu hệ Namếc** (`Trị thương, Laze, Đẻ trứng, Liên hoàn, Sôcôla`) | `tlr-combat-skills` | `NamekSkillExecutor.java` (`245` dòng) | `V2SkillEngine.java` | `verify_game.py` |
| **Chiêu hệ Xayda & Chung** (`Khỉ, Bom, Khiên, TTNL, Huýt sáo, Trói, Biến hình`) | `tlr-combat-skills` | `XaydaSkillExecutor.java` (`395` dòng) | `V2SkillEngine.java`, `zm.java`, `abm.java`, `abr.java`, `abs.java`, `yj.java` | `verify_game.py` (+ `build_client.py`) |
| **Hồi chiêu/KI/Thể lực & Tầm đánh/Trừ máu** | `tlr-combat-skills` | `SkillCastDispatcher.java` (`176` dòng), `CombatDamageEngine.java` (`490` dòng) | `abj.java`, `yk.java` | `verify_game.py` |
| **Rơi đồ quái/Boss & Nhặt đồ dưới đất** | `tlr-forge-items` | `MobDropPickupManager.java` (`237` dòng) | `aal.java` *(<=160 dòng)*, `yj.java`, `MoveThenPickItem.java`, `abx.java`, `anf.java`, `ang.java` | `verify_game.py` (+ `build_client.py`) |
| **Hành trang, Rương, Không khóa đồ & Mặc 8 ô (`4×2`)** | `tlr-forge-items` | `BagEquipManager.java` (`240` dòng) | `aog.java`, `amc.java` | `verify_game.py` (+ `build_client.py`) |
| **Ăn Đậu thần, Dùng vật phẩm, Mở hộp quà** | `tlr-forge-items` | `ItemUseManager.java` (`234` dòng) | — | `verify_game.py` |
| **Cửa hàng NPC & Giáp luyện tập Satan (`#25`)** | `tlr-forge-items` | `ShopManager.java` (`245` dòng) | — | `verify_game.py` |
| **Cường hóa Lãi kép `+10%` (`+1..+10` `#10`)** | `tlr-forge-items` | `ForgeUpgradeManager.java` (`203` dòng), `ForgeConfig.java` (`281` dòng) | `asi.java`, `asz.java`, `all.java`, `amc.java` | `verify_game.py` (+ `build_client.py`) |
| **Khảm & Ghép Đá Ngũ Sắc (`2 đá 50% / 3 đá 100%`)** | `tlr-forge-items` | `ForgeStoneManager.java` (`300` dòng), `ForgeSystem.java` (`211` dòng) | `asx.java`, `ary.java`, `asp.java`, `aso.java` | `verify_game.py` (+ `build_client.py`) |
| **Linh Hồn Hóa (`1..5 sao`) & 7 Linh Hồn Rồng (`#8`)** | `tlr-forge-items` | `ForgeSoulManager.java` (`207` dòng) | `asu.java`, `asv.java` | `verify_game.py` (+ `build_client.py`) |
| **Giáp Luyện Tập NRO (`1,000 phút`, `10/20/30%`)** | `tlr-forge-items` | `TrainingArmorManager.java` (`293` dòng) | `aog.java`, `amc.java` | `verify_game.py` (+ `build_client.py`) |
| **Hội thoại Menu NPC & Cây Đậu thần** | `tlr-map-quest` | `NpcDialogueManager.java` (`437` dòng) | `ant.java` *(nhánh NPC `aba` ẩn HUD đỉnh)* | `verify_game.py` |
| **Tàu vũ trụ liên hành tinh & Capsule** | `tlr-map-quest` | `SpaceportCapsuleManager.java` (`187` dòng) | — | `verify_game.py` |
| **Vào game, Cổng Waypoint & Đổi Khu** | `tlr-map-quest` | `MapTransferManager.java` (`381` dòng), `WorldConfig.java`, `WorldRegions.java` | — | `verify_game.py` |
| **Vòng lặp AI Quái & Hồi phục khu vực** | `tlr-map-quest` | `MobZoneAiLoop.java` (`495` dòng), `GameWorld.java` (`640` dòng) | `aav.java`, `aqt.java` | `verify_game.py` |
| **Lệnh Chat hỗ trợ/kiểm thử (`/hs, /lv...`)** | — | `AdminChatCommandManager.java` (`197` dòng) | — | `verify_game.py` |
| **Bảng xếp hạng Sức mạnh nhân vật (Website)** | — | `PlayerPowerRankingManager.java` (`186` dòng), hook `TlrServerMain.java`, cờ `FeatureFlags.ENABLE_PLAYER_POWER_RANKING` | `WebPortal/index.html` | `verify_game.py` |
| **Chuỗi Nhiệm vụ chính tuyến (`1..36`), Vật phẩm NV (`#162/#275`), Khóa cổng & NV Ngày (`cmd=48`)** | `tlr-map-quest`, `tlr-client-ui-build` | `QuestManager.java` (`196` dòng), `StoryQuestDefinitions.java` (`363` dòng), `StoryQuestProgressHandler.java` (`393` dòng), `DailyQuestManager.java` (`187` dòng), `ItemUseManager.java` (`261` dòng), `StoryQuestSmokeTest.java` (`396` dòng), `QuestItemsRamSmokeTest.java` (`243` dòng), `NpcDialogueManager.java` (`413` dòng) | `arr.java` (`16` dòng), `ars.java` (`239` dòng), `aoa.java` (`286` dòng), `amc.java`, `aod.java` | `build_client.py` + `verify_game.py` |
| **Boss / Phó bản / Đệ tử** *(khi mở cờ)* | Skill tương ứng | `BossAiManager.java` / `DoanhTraiDungeon.java` / `PetManager.java` | `aod.java` | `verify_game.py` |
| **Hình ảnh, Âm thanh, Map nền, Web Studio** | `tlr-assets-pipeline` | `Assets_Game/` *(nguồn duy nhất)*, `ResourceSyncService.java`, `Studio/` (`:18888`) | `acx.java`, `auy.java` | `sync_assets.py` + `verify_game.py` |
| **Đóng gói Client PC (`.exe`), APK & Gói Tải Lần Đầu** | `tlr-client-ui-build` | `ClientResourcePackService.java` (`210` dòng) | `auy.java`, `akv.java`, `akl.java`, `DesktopLauncher.java` | `build_pc_client.py` + `build_tlr_apk.py` + `verify_game.py` |
| **Màn Đăng nhập NRO, HUD gốc `tlr103` & Chân dung NPC** | `tlr-client-ui-build` | — | `ake.java`, `NroLoginCreateUi.java`, `NroLoginModalHelper.java`, `NroMFont.java`, `NroMGraphics.java`, `NroPaintPopUp.java`, `ant.java`, `anr.java`, `abn.java` *(dùng `ans.class`/`abd.class` gốc `tlr103`)* | `build_client.py` + `verify_game.py` |
| **Chat Thế Giới 15s (5 Ngọc) & Nút R góc phải trên** | `tlr-new-feature` | `WorldChatManager.java` (`115` dòng), `TlrServerMain.java` (`FeatureFlags.ENABLE_WORLD_CHAT_CARD`) | `WorldChatTopHudHelper.java`, `WorldChatCardActor.java`, `UiCrispUtil.java`, `xk.java`, `anf.java`, `anq.java`, `aeq.java`, `aek.java`, `patch_ady_v2.py` | `build_client.py` + `verify_game.py` |
| **Tin nhắn 3 kênh, Tab Chức năng & Chuẩn nét UI (`>=24pt`)** | `tlr-client-ui-build` | — | `apf.java`, `ape.java`, `aod.java`, `CharacterFunctionTab.java`, `UiCrispUtil.java`, `aoa.java`, `ant.java`, `ake.java` | `build_client.py` + `verify_game.py` |
| **Bạn bè (`cmd=67`), Chat riêng (`sub=1/9`) & Xem thông tin (`cmd=53`)** | `tlr-new-feature` | `FriendSocialManager.java` (`362` dòng), `FriendSocialStore.java` (`154` dòng), `PrivateChatInspectManager.java` (`235` dòng), hook `TlrServerMain.java`/`MapTransferManager.java`/`PacketWriter.java` (`FeatureFlags.ENABLE_SOCIAL_FRIENDS_PM`) | `SocialActionPopupHelper.java`, `SocialFriendsTab.java`, `SocialFriendRowCards.java`, `aog.java`, `aok.java`, `apt.java`, `aps.java`, `aga.java`, `ara.java`, `apn.java`, `apj.java`, `apq.java`, `ant.java` | `build_client.py` + `verify_game.py` |
| **Chuẩn hóa 19 Lớp Hiển thị (`Z0 → Z18`)** | `tlr-client-ui-build` | — | `WorldLayerPipeline.java` (`Z0–Z10`), `UiStageLayerPipeline.java` (`Z11–Z18`), `ajy.java`, `anf.java`, `aci.java`, `aal.java`, `abr.java`, `abs.java`, `V2SkillEngine.java`, `zm.java`, `ya.java`, `yb.java`, `aop.java`, `patch_ady_v2.py` (`ajx.e`) | `build_client.py` + `verify_game.py` |

## 2. Quy Tắc Bắt Buộc Khi Làm Chức Năng Mới (`1 Chức Năng Mới = 1 File Riêng <= 400 Dòng`)
Khi thêm **bất kỳ chức năng mới nào** (Giao dịch, Ngọc Rồng, Bang hội, Sự kiện...) hoặc mở lại các hệ thống đang khóa cờ, **BẮT BUỘC** đọc skill `tlr-new-feature` (`.agent/skills/tlr-new-feature/SKILL.md`) và tuân thủ:
1. **Tự động tách file riêng (`<= 400` dòng/file)**: Tạo class mới độc lập trong `Server/src/tlr/server/<TenChucNang>Manager.java` (và helper riêng trong `Client/patch_src/` nếu có UI/VFX mới). Nếu tính năng lớn hơn `400` dòng, chia tiếp thành từng file con đơn nhiệm.
2. **CẤM nhồi logic mới vào file cũ**: Tuyệt đối không viết thêm hàng chục/trăm dòng xử lý vào `GameWorld.java`, `TlrServerMain.java`, `PlayerAccount.java`, `NpcDialogueManager.java`, `ItemUseManager.java` hay `BagEquipManager.java` — chỉ được đặt **1–3 dòng hook** kèm công tắc `FeatureFlags.ENABLE_...` gọi sang file mới. (Khi mở lại file cũ đang dài >500 dòng như `ForgeSystem`, `BossAiManager`, `PetManager`, `QuestManager` cũng tách nhỏ dần theo chuẩn `<= 400` dòng).
3. **Cô lập nhánh & khóa bài test**: Tạo nhánh `feature/<ten>` từ `main` -> gắn cờ `FeatureFlags.java` -> thêm bài test vào `RegressionSmokeVerifier.java` -> chạy `python scripts/verify_game.py` đạt `VERIFY_GAME_ALL_GREEN` -> thêm 1 dòng vào Bảng Định Tuyến mục 1 ở trên -> **BẮT BUỘC đẩy nhánh phụ lên GitHub (`git push -u origin feature/<ten>`)** trước khi xin duyệt gộp vào `main`. **CẤM xóa nhánh phụ `feature/<ten>` trên GitHub sau khi đã gộp vào `main`** (phải giữ nguyên làm lịch sử nghiệm thu và bảo trì).

## 3. Bảy Bất Biến Cứng CẤM Vi Phạm
1. **Chốt chặn chống lỗi chéo (`Zero-Regression`)**: Sau MỌI chỉnh sửa code/dữ liệu, bắt buộc chạy **`python scripts/verify_game.py`** đạt `VERIFY_GAME_ALL_GREEN`. Làm tính năng mới hoặc tái cấu trúc bắt buộc tạo nhánh riêng `feature/<ten>` từ `main`, không sửa trực tiếp trên `main`. **BẮT BUỘC đẩy nhánh phụ lên GitHub (`git push -u origin feature/<ten>`) và CẤM xóa nhánh phụ trên GitHub sau khi gộp vào `main`.**
2. **Build Client bắt buộc qua `python scripts/build_client.py`** (`--release 8` trên `Client/game.jar.bak_tlr103` + `patch_ady_v2.py` + `package_client_v2.py` + **`-Xverify:all`** đạt 0 lỗi).
3. **Quản lý Asset chuẩn**: Chỉ sửa/thêm ảnh đang dùng trong **`Assets_Game/`** rồi chạy `python scripts/sync_assets.py` (không tái tạo `Server/resources/` hay `Client/resources/`). **Tuyệt đối không tự ý đưa ảnh/vật phẩm chưa yêu cầu từ `Tham_Khao/` vào game.**
4. **Bảo vệ dữ liệu & bảo mật**: Cấm xóa/ghi đè `Server/data/players/*.json`, `Client/game.jar.bak_tlr103`, keystore ký APK và các file secret/token. Không in giá trị secret ra tài liệu hoặc log.
5. **Bất biến gameplay**: Không gửi `isSensor=true` ở boolean thứ 5 của `cmd=82` khi Boss ở mặt đất; không trộn `28` skill Nhân vật với `19` skill Boss; tắt thanh máu trên đầu (`yf.java`) và giữ `0` hào quang cố định trên Boss.
6. **Đồng bộ tài liệu**: Khi thay đổi cơ chế, công thức, chỉ số hoặc mở thêm công tắc trong `FeatureFlags.java`, cập nhật đúng `SKILL.md` tương ứng, [docs/feature-status.md](docs/feature-status.md) và [GDD.md](GDD.md).
7. **Độ nét Font & Khung UI Client (`1920x1080` ảo -> `1280x720`)**: Mọi giao diện mới trong `Client/patch_src/` **cấm dùng `fontSize < 24.0f`** (nhãn phụ/nút nhỏ `24–25pt`, nội dung/nút chính `26–29pt`, tab/tiêu đề `29–34pt`); trên nền nâu/tối/nút màu **bắt buộc dùng chữ sáng có viền (`aeh.g` / `aeh.f`, cấm `aeh.e` màu nâu đè nền nâu)**; **cấm vẽ bo góc thô bằng `Pixmap.fillCircle`** (phải dùng NinePatch HD gốc `acy.a("mainimg/...")` hoặc khử răng cưa SDF `UiCrispUtil` + làm tròn bước pixel vật lý `Math.round(v * physScale) / physScale`).
