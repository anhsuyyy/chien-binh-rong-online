# Bản Đồ Cấu Trúc Dự Án Tinh Linh Rồng (`repo-map.md`)

> **Ngày rà soát kiểm chứng**: `2026-12-17`

## 1. Nguồn Chuẩn Duy Nhất (`Source of Truth` — Được phép chỉnh sửa)

| Vùng / Thư mục | Vai trò chính xác | Công cụ Build / Đồng bộ |
| :--- | :--- | :--- |
| `Client/patch_src/` | Mã nguồn vá Client (`144` file `.java`, Java 8 LibGDX, xác thực `-Xverify:all` trên `3,515` class) | `python scripts/build_client.py` |
| `Client/game.jar.bak_tlr103` | Base JAR gốc sạch `v1.0.3` làm nền biên dịch & đóng gói *(KHÔNG ghi đè)* | Chỉ đọc bởi `build_client.py` |
| `Server/src/tlr/server/` | Mã nguồn Server KryoNet + HTTP + WsBridge (`171` file `.java` đơn nhiệm `<= 400` dòng/file, gồm `39` bộ `*SmokeTest.java` chạy `16,000+` điểm kiểm thử tự động, Java 11+) | `python scripts/build_server.py` + `python scripts/verify_game.py` |
| `Server/data/versions/` | 6 bảng nhị phân gốc (`version_resources`, `item`, `skill`, `map`, `mob`, `character`) phục vụ `95` bản đồ (`#1..#88` + `#111..#117`) | Đọc bởi `DataMain.java`, sửa qua `Studio/` |
| `Server/data/studio-overrides.json` | Cấu hình ghi đè Boss, Skill, Shop, tỉ lệ EXP/Drop từ Web Studio | `Studio/server.mjs` (`:18888`) |
| `Server/data/vanilla_baseline.idx` | Bảng đối chiếu CRC32 `18,048` tài nguyên gốc | Đọc bởi `ResourceSyncService.java` |
| `Assets_Game/` | **Kho hình ảnh & âm thanh ĐANG DÙNG** (`18,054` icon, `1,517` ảnh nền bản đồ, `412` UI/Audio/Particles) theo hệ mã ID 6 chữ số chuẩn (`1CCCSS .. 7xxxxx`) | `python scripts/sync_assets.py` (`Dong-Bo-Assets.bat`) |
| `Studio/` | Mã nguồn công cụ quản trị LiveOps Web Studio (`24` tệp, Node.js `:18888`) | `Chay-Web-Studio.bat` |
| `WebPortal/` | Mã nguồn Trang chủ & BXH Sức mạnh | Repo riêng `WebPortal/.git` |
| `scripts/` | Toàn bộ `18` script Python chuẩn (`build_client.py`, `build_server.py`, `sync_assets.py`, `build_pc_client.py`, `build_tlr_apk.py`, `verify_game.py`...) | Python 3 |
| `README.md`, `docs/` & `GDD.md` | Trang giới thiệu GitHub, Hồ sơ khách hàng (`docs/CLIENT_BROCHURE.md`), Sổ trạng thái tính năng (`docs/feature-status.md`) & Tài liệu thiết kế tổng | Cập nhật khi đổi cơ chế game |

---

## 2. Đầu Ra Sinh Tự Động (`Generated / Build Outputs` — Không sửa tay)

- `Client/patch_classes/`: `.class` biên dịch từ `Client/patch_src/` + `ady.class` đã gắn hook.
- `Client/game.jar`: Bản chạy Desktop đóng gói từ `game.jar.bak_tlr103` + `patch_classes` (đọc tài nguyên trực tiếp từ `../Assets_Game/` qua `auy.java`).
- `Server/lib/game-proto.jar`: Bản sao `Client/game.jar` cấp thư viện KryoNet & model cho Server.
- `Server/classes/`: `.class` biên dịch từ `Server/src/tlr/server/*.java` (đọc tài nguyên trực tiếp từ `../Assets_Game/` qua `ResourceSyncService.java` — **đã xóa hoàn toàn `Server/resources/` và `Client/resources/`**).
- `Releases/TLR_Online.apk`: Bản cài Android full tài nguyên sinh trực tiếp từ `Assets_Game/` qua `python scripts/build_tlr_apk.py`.
- `CloudDeploy/`: Bản đóng gói rút gọn chạy trên GitHub Codespaces (có `.git` riêng).

---

## 3. Dữ Liệu Sống & Vùng Nhạy Cảm (`Runtime Data & Secrets` — CẤM XÓA / CẤM ĐƯA LÊN GIT PUBLIC)

- `Server/data/players/*.json`: Dữ liệu tài khoản & nhân vật của người chơi.
- `Client/resources/server_cache/`, `Client/version-*`, `Client/resources-version`: Cache runtime của Client PC.
- Các tệp cấu hình khóa/secret tunnel ở gốc dự án, `tools/ngrok/`, và keystore ký APK trong `tools/apk_tools/`.

---

## 4. Kho Lưu Trữ Tham Khảo (`Tham_Khao/` — Không tải vào Game, Không đọc nếu không được yêu cầu)

- `Tham_Khao/Assets_ThamKhao/`: Chứa `~1,955` icon dư/cũ không dùng trong game (`Icon_Chua_Dung/`), ảnh nền map dư (`Map_Background_Chua_Dung/`), các bộ sprite cắt rời (`Bo_Cat_Roi_Tu_Scratch/`) và mẫu VFX (`Bo_Mau_Tham_Khao/`). **Chỉ lấy ảnh từ đây sang `Assets_Game/` khi người dùng yêu cầu rõ ràng.**
- `Tham_Khao/Nguon_Ngoai/`: Chứa `ClientSrc` (bản decompile cũ `v1.0.2`), `SRC NRO NEW 01`, `ClientNro-build` và các file nén gốc `.zip/.rar`.
- `Tham_Khao/Backup_Builds/`: Các bản backup cũ (`android_resources.zip`, `game.jar.bak_setup102`).
