# Sổ Đăng Kiểm & Trạng Thái Tính Năng — Chiến Binh Rồng Online (`feature-status.md`)

> **Quy tắc bắt buộc cho AI Agent & Developer**:
> 1. Các hạng mục gắn nhãn **`[ĐÃ KHÓA CHUẨN TRONG MAIN]`** đã vượt qua kiểm thử tự động (`python scripts/verify_game.py`). **TUYỆT ĐỐI CẤM tự ý sửa công thức, giao diện hoặc dữ liệu** của các mục này khi đang làm tính năng khác, trừ khi người dùng yêu cầu đích danh.
> 2. Mỗi tính năng mới ở mục **`[CHỜ MỞ TRÊN NHÁNH RIÊNG]`** khi triển khai bắt buộc tách nhánh `feature/<ten-tinh-nang>` từ `main`, bật công tắc tương ứng trong [FeatureFlags.java](../Server/src/tlr/server/FeatureFlags.java), vượt qua `python scripts/verify_game.py` và được người dùng duyệt trước khi gộp vào `main`.

---

## 1. `[ĐÃ KHÓA CHUẨN TRONG MAIN]` — Nền tảng cơ bản sạch (`main`)

| Phân hệ | Quy chuẩn đã khóa | File chính |
| :--- | :--- | :--- |
| **Đăng nhập & Nhân vật** | Đăng nhập, tạo nhân vật `5` hệ thuộc `3` hành tinh (**Goku, Vegeta, Piccolo, Gohan, Trunks**), khởi đầu `Lv.1`, lưu hồ sơ JSON an toàn. | [TlrServerMain.java](../Server/src/tlr/server/TlrServerMain.java), [PlayerAccount.java](../Server/src/tlr/server/PlayerAccount.java) |
| **71 Bản đồ, Di chuyển & NPC cơ bản V2** | Chuẩn `71` map gốc (`#1..#71`), cổng Waypoint biên/trong map, `3` Trạm tàu vũ trụ (`#8, #3, #13`), tàu Kanassa/Vampa, Phi thuyền & Chiến thuyền Tenis `#192`, Rương đồ `#23` chỉ đặt ở `3` Map Nhà (`#6, #1, #11`). | [MapTransferManager.java](../Server/src/tlr/server/MapTransferManager.java), [NpcDialogueManager.java](../Server/src/tlr/server/NpcDialogueManager.java), [SpaceportCapsuleManager.java](../Server/src/tlr/server/SpaceportCapsuleManager.java), [WorldConfig.java](../Server/src/tlr/server/WorldConfig.java) |
| **Hệ thống 5 Chỉ Số & Mở giới hạn Level (`Max Lv.80`)** | Mỗi `+1 Level` tự động `+1 điểm` vào **cả 5 chỉ số** + nhận `+10 điểm tự do` (`Lv.80 = 800 điểm`): **HP (`+400/đ`)**, **KI (`+400/đ`)**, **Sức đánh (`+20/đ`)**, **Giáp (`+2/đ`)**, **Chí mạng (`+0.1%/đ`)**. Khóa trần `Lv.50 → 60 → 70 → 80` mở tại **Quốc Vương Namek `#8` (`#4 Đảo Guru`)** (`5h/6h/7h` miễn phí online hoặc `100/150/200 Ngọc`). | [StatPointManager.java](../Server/src/tlr/server/StatPointManager.java), [LevelCapManager.java](../Server/src/tlr/server/LevelCapManager.java), [PlayerExpLevelManager.java](../Server/src/tlr/server/PlayerExpLevelManager.java), [aop.java](../Client/patch_src/aop.java) |
| **28 Kỹ năng, Đánh quái & Đậu thần** | Tách biệt tuyệt đối `28` kỹ năng Nhân vật theo từng hệ (`BasicAttackBeamSkills`, `EarthSkillExecutor`, `NamekSkillExecutor`, `XaydaSkillExecutor`), đánh quái theo luật `ΔLv ±5`, thu hoạch & ăn Đậu thần (`ItemUseManager`), bảng Tự động cơ bản (`aqt.java`). | [SkillCastDispatcher.java](../Server/src/tlr/server/SkillCastDispatcher.java), [CombatDamageEngine.java](../Server/src/tlr/server/CombatDamageEngine.java), [MobZoneAiLoop.java](../Server/src/tlr/server/MobZoneAiLoop.java), [V2SkillEngine.java](../Client/patch_src/V2SkillEngine.java) |
| **Rơi đồ, Hành trang, Rương & Cửa hàng 2 Tab** | Tách riêng rơi/nhặt đồ (`MobDropPickupManager`), hành trang & rương (`BagEquipManager`, `amc.java`), dùng vật phẩm (`ItemUseManager`) và Cửa hàng NPC cơ bản 2 tab (`STRICT_4_EQUIP_SLOTS = true` giữ tạm tắt Cải trang/Thú cưỡi ở shop thường & debuff lạnh Hành tinh Cold). | [BagEquipManager.java](../Server/src/tlr/server/BagEquipManager.java), [MobDropPickupManager.java](../Server/src/tlr/server/MobDropPickupManager.java), [ItemUseManager.java](../Server/src/tlr/server/ItemUseManager.java), [ShopManager.java](../Server/src/tlr/server/ShopManager.java) |
| **Trang bị 8 Ô (`4×2`), Không Khóa Đồ, Đập Đồ Cấp 10 & Giáp Luyện Tập NRO (`feature/forge-system`)** | `ENABLE_FORGE = true`, `ACTIVE_EQUIP_SLOTS = 8`: `8` ô mặc (`Áo, Quần, Găng, Giày, Cải trang, Phụ kiện, Thú cưỡi, Giáp LT`), không Khóa đồ, hộp thoại xác nhận mọi thao tác đập đồ, Cường hóa `+1→+10` lãi kép `+10%` Half-Up (`2` cấp đổi `1` màu viền, bỏ chữ `+N` trên ô, mốc rớt về `+4` / `+7` kèm giảm `10%` gốc khi không `#239`), Khảm `5` Đá Ngũ Sắc, Ghép `2 đá (50%) / 3 đá (100%)`, Linh Hồn Hóa `1→5 sao` (`5` màu sao riêng, loa Thế giới `4–5 sao`) & Ép trùng `7` Linh Hồn Rồng (`#8`), Giáp luyện tập `10%/20%/30%` tích `1,000` phút tại Mr. Satan (`#25`). | [ForgeConfig.java](../Server/src/tlr/server/ForgeConfig.java), [ForgeUpgradeManager.java](../Server/src/tlr/server/ForgeUpgradeManager.java), [ForgeStoneManager.java](../Server/src/tlr/server/ForgeStoneManager.java), [ForgeSoulManager.java](../Server/src/tlr/server/ForgeSoulManager.java), [TrainingArmorManager.java](../Server/src/tlr/server/TrainingArmorManager.java), [ForgeSystem.java](../Server/src/tlr/server/ForgeSystem.java) |
| **Kho Tài Nguyên `Assets_Game/` & Máy Quét Hồi Quy** | Nguồn tài nguyên duy nhất `Assets_Game/` theo mã 6 chữ số (`1CCCSS .. 7xxxxx`), kiểm tra tự động qua `python scripts/verify_game.py` + `-Xverify:all` trên `3,293` class. | [verify_game.py](../scripts/verify_game.py), [RegressionSmokeVerifier.java](../Server/src/tlr/server/RegressionSmokeVerifier.java) |

---

## 2. `[TẠM TẮT — CHỜ MỞ TRÊN NHÁNH FEATURE/* RIÊNG]`

| Tính năng chờ mở | Công tắc trong `FeatureFlags.java` | Nhánh dự kiến khi mở |
| :--- | :--- | :--- |
| **Chuỗi Nhiệm vụ chính tuyến & Hàng ngày** | `ENABLE_STORY_QUESTS = false` | `feature/story-quests` |
| **Boss Thế giới Đa Phase & Tiểu đội** | `ENABLE_WORLD_BOSSES = false` | `feature/world-bosses` |
| **Phó bản Doanh Trại Độc Nhãn 7 phòng** | `ENABLE_DOANH_TRAI = false` | `feature/doanh-trai` |
| **Đệ tử chiến đấu & Hợp thể Lưỡng Long / Potara** | `ENABLE_PETS = false` | `feature/pet-fusion` |
| **Mở bán Cải trang (Cold `-50%`), Ván bay, Thú cưỡi & Danh hiệu** | `STRICT_4_EQUIP_SLOTS = true` *(8 ô bảng nhân vật đã mở qua `ACTIVE_EQUIP_SLOTS = 8`)* | `feature/extended-equips` |
| **Gọi Rồng Thần ước Ngọc Rồng / Bang hội / Giao dịch** | *(Chưa mở)* | `feature/shenron`, `feature/clan` |
