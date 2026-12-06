# AGENTS.md — Quy Tắc Định Tuyến Nhanh & Chống Lỗi Chéo (`Chiến Binh Rồng Online`)

Để làm việc chính xác, **chống hỏng chéo tính năng cũ** và **KHÔNG tốn token đọc lại toàn bộ dự án**, mọi AI Agent làm việc tại `D:\VibeCode\TLR` **BẮT BUỘC** tuân thủ quy tắc sau:

## 1. Quy Tắc Đọc Đúng Chỗ (Progressive Disclosure)
- **Đọc [docs/feature-status.md](docs/feature-status.md) trước khi sửa tính năng** để biết mục nào đang **`[ĐÃ KHÓA CHUẨN TRONG MAIN]`** (cấm tự ý sửa lan man) và mục nào điều khiển qua [FeatureFlags.java](Server/src/tlr/server/FeatureFlags.java).
- **KHÔNG** tự ý quét toàn bộ thư mục `Tham_Khao/`, `Assets_Game/` hoặc đọc cả file `GDD.md` từ đầu đến cuối nếu chỉ sửa 1 mảng hẹp.
- Trước khi sửa code hoặc tài nguyên, **chỉ kích hoạt đúng Skill tương ứng trong `.agent/skills/`**:

| Công việc đang làm | Skill BẮT BUỘC đọc trước | Thư mục / File chính (Đã tách nhỏ — chỉ đọc đúng file!) | Lệnh Build / Kiểm chứng BẮT BUỘC |
| :--- | :--- | :--- | :--- |
| Kỹ năng nhân vật (`28` chiêu), Sát thương, Cộng điểm **5 chỉ số** (`HP/KI/SD/Giáp/CM`), VFX | `tlr-combat-skills` | `PlayerSkillCombatManager.java`, `PlayerAccount.java`, `aop.java`, `V2SkillEngine.java` | `python scripts/build_client.py` + **`python scripts/verify_game.py`** |
| Rơi đồ quái, Nhặt đồ, Hành trang/Rương, Mặc **4 món** (`Áo/Quần/Găng/Giày`), Ăn Đậu thần | `tlr-forge-items` | `InventoryDropManager.java` (`646` dòng), `aog.java`, `amc.java` | `python scripts/build_client.py` + **`python scripts/verify_game.py`** |
| Hội thoại Menu NPC, Mở giới hạn Level (`50-60-70-80`), Tàu vũ trụ & Capsule | `tlr-map-quest` | `NpcTravelManager.java` (`706` dòng) | **`python scripts/verify_game.py`** |
| Cửa hàng NPC (`2` tab cơ bản) & Lệnh Chat hỗ trợ | `tlr-forge-items` | `ShopManager.java` (`376` dòng) | **`python scripts/verify_game.py`** |
| Bản đồ (`71` map `#1..#71`), Cổng Waypoint, Khu vực & Vòng lặp Quái, Nhiệm vụ | `tlr-map-quest` | `GameWorld.java` (`1,443` dòng), `WorldConfig.java`, `WorldRegions.java`, `QuestManager.java` | **`python scripts/verify_game.py`** |
| Giao diện Client, 4 ô Trang bị (`aog`), HUD, Auto, Class `tlr103`, Build APK | `tlr-client-ui-build` | `Client/patch_src/*.java`, `Client/game.jar.bak_tlr103` | **`python scripts/build_client.py`** + **`python scripts/verify_game.py`** |
| Đập đồ Bà Hạt Mít `#10` & Linh Hồn Quốc Vương `#8` *(khi mở `ENABLE_FORGE`)* | `tlr-forge-items` | `ForgeSystem.java`, `agh/all/amc.java`, `asi..asz.java` | `python scripts/build_client.py` + **`python scripts/verify_game.py`** |
| Boss Thế giới, AI Boss, `19` chiêu Boss, N-Phase, Doanh Trại *(khi mở cờ Boss/Phó bản)* | `tlr-boss-dungeon` | `BossAiManager.java`, `WorldConfig.java`, `DoanhTraiDungeon.java` | **`python scripts/verify_game.py`** |
| Đệ tử thường & Ưu tú, AI Đệ tử, Hợp thể *(khi mở `ENABLE_PETS`)* | `tlr-pet-fusion` | `PetManager.java`, `PlayerAccount.java`, `aod/aoi/aps/apt.java` | `python scripts/build_client.py` + **`python scripts/verify_game.py`** |
| Thêm/sửa Hình ảnh, Âm thanh, Map nền, Tra ID 6 chữ số, Web Studio | `tlr-assets-pipeline` | `Assets_Game/` *(nguồn duy nhất)*, `Studio/` (`:18888`) | **`python scripts/sync_assets.py`** + **`python scripts/verify_game.py`** |
| Cấu trúc tổng thể kho mã, phân vùng dữ liệu & vùng cấm đụng | *(Đọc trực tiếp)* | [docs/architecture/repo-map.md](docs/architecture/repo-map.md) | — |

## 2. Sáu Bất Biến Cứng CẤM Vi Phạm
1. **Chốt chặn chống lỗi chéo (`Zero-Regression`)**: Sau MỌI chỉnh sửa code/dữ liệu, bắt buộc chạy **`python scripts/verify_game.py`** đạt `VERIFY_GAME_ALL_GREEN`. Làm tính năng mới phải tạo nhánh `feature/<ten>` riêng từ `main`, không sửa trực tiếp trên `main`.
2. **Build Client bắt buộc qua `python scripts/build_client.py`** (`--release 8` trên `Client/game.jar.bak_tlr103` + `patch_ady_v2.py` + `package_client_v2.py` + **`-Xverify:all`** đạt 0 lỗi).
3. **Quản lý Asset chuẩn**: Chỉ sửa/thêm ảnh đang dùng trong **`Assets_Game/`** rồi chạy `python scripts/sync_assets.py` (không tái tạo `Server/resources/` hay `Client/resources/`). **Tuyệt đối không tự ý đưa ảnh/vật phẩm chưa yêu cầu từ `Tham_Khao/` vào game.**
4. **Bảo vệ dữ liệu & bảo mật**: Cấm xóa/ghi đè `Server/data/players/*.json`, `Client/game.jar.bak_tlr103`, keystore ký APK và các file secret/token. Không in giá trị secret ra tài liệu hoặc log.
5. **Bất biến gameplay**: Không gửi `isSensor=true` ở boolean thứ 5 của `cmd=82` khi Boss ở mặt đất; không trộn `28` skill Nhân vật với `19` skill Boss; tắt thanh máu trên đầu (`yf.java`) và giữ `0` hào quang cố định trên Boss.
6. **Đồng bộ tài liệu**: Khi thay đổi cơ chế, công thức, chỉ số hoặc mở thêm công tắc trong `FeatureFlags.java`, cập nhật đúng `SKILL.md` tương ứng, [docs/feature-status.md](docs/feature-status.md) và [GDD.md](GDD.md).
