---
name: tlr-new-feature
description: >-
  Use this skill whenever adding ANY new game feature, mechanic, item system, NPC
  service, PvP/Trade/Clan/DragonBall/Event system, or unlocking/refactoring a gated
  feature in Chien Binh Rong Online. Enforces strict 1-feature = 1-separate-file
  (<=400 lines), FeatureFlags isolation, feature/* branching, and verify_game.py.
---

# Quy Trình Bắt Buộc Khi Làm Chức Năng Mới (`1 Chức Năng = 1 File Riêng <= 400 Dòng`)

Mọi tính năng mới hoặc tính năng mở rộng trong **Chiến Binh Rồng Online** **BẮT BUỘC** đi theo 5 bước cô lập dưới đây để **không bao giờ phình file cũ** và **không bao giờ làm hỏng tính năng đã chạy ổn**:

## Bước 1: Tạo nhánh Git riêng từ `main` (Cấm làm thẳng trên `main`)
```powershell
git checkout main
git pull origin main
git checkout -b feature/<ten-chuc-nang>
```

## Bước 2: Tạo File Đơn Nhiệm Riêng (`<= 400` dòng/file) — CẤM Nhồi Vào File Cũ
1. **Phía Server (`Server/src/tlr/server/`)**:
   - Tạo class mới độc lập tên rõ nghĩa, ví dụ: `DragonBallSummonManager.java`, `PlayerTradeManager.java`, `ForgeUpgradeManager.java`...
   - **Giới hạn cứng**: Mỗi file **không quá `400` dòng**. Nếu tính năng có nhiều mảng nhỏ (ví dụ Đập đồ có Cường hóa, Linh hồn hóa, Khảm đá, Ghép đá), **bắt buộc chia mỗi mảng thành 1 file riêng** thay vì gộp chung 1 file nghìn dòng.
   - **CẤM viết logic trực tiếp vào**: `GameWorld.java`, `TlrServerMain.java`, `PlayerAccount.java`, `NpcDialogueManager.java`, `ItemUseManager.java`, `BagEquipManager.java`.
   - Ở các file điều phối (`TlrServerMain`, `NpcDialogueManager`, `ItemUseManager`...), **chỉ được đặt đúng `1–3` dòng gọi sang file mới** kèm công tắc:
     ```java
     if (FeatureFlags.ENABLE_TEN_CHUC_NANG && TenChucNangManager.tryHandle(p, ...)) return;
     ```
2. **Phía Client (`Client/patch_src/`)** *(nếu cần giao diện / hiệu ứng mới)*:
   - Viết toàn bộ logic xử lý mới ra class helper riêng (ví dụ `TradeUiHelper.java`, `DragonShenronVfx.java` `<= 400` dòng), còn trong class obfuscated gốc (`ajx.java`, `aod.java`, `ant.java`...) chỉ đặt **1 dòng hook gọi sang helper**.
3. **Hình ảnh / Vật phẩm (`Assets_Game/`)**:
   - Chỉ thêm đúng ảnh của tính năng được yêu cầu vào `Assets_Game/` theo chuẩn 6 chữ số (`tlr-assets-pipeline`). Tuyệt đối không tự ý kéo vật phẩm/ảnh chưa yêu cầu từ `Tham_Khao/` vào game.

## Bước 3: Gắn Công Tắc Trong `FeatureFlags.java`
- Khai báo hằng số `public static final boolean ENABLE_<TEN_CHUC_NANG> = ...;` trong [FeatureFlags.java](../../../Server/src/tlr/server/FeatureFlags.java).
- Nhờ công tắc này, nếu phát hiện lỗi khi vận hành VPS chỉ cần tắt cờ về `false` là cô lập tức thì mà không ảnh hưởng các chức năng khác.

## Bước 4: Khóa Bài Test Chống Lỗi Chéo (`verify_game.py`)
1. Thêm hàm kiểm tra tự động cho tính năng mới vào [RegressionSmokeVerifier.java](../../../Server/src/tlr/server/RegressionSmokeVerifier.java) (kiểm tra công thức, giới hạn chỉ số, đóng gói packet, không làm lệch dữ liệu nhân vật cũ).
2. Chạy kiểm chứng toàn cục bắt buộc:
   ```powershell
   python scripts/verify_game.py
   ```
   *(Phải in ra `SERVER_BUILD_SUCCESS`, `ALL_CLASSES_VERIFIED_OK=...` và `VERIFY_GAME_ALL_GREEN` — nếu đụng Client phải chạy `python scripts/build_client.py` trước).*

## Bước 5: Cập Nhật Bảng Định Tuyến & Đẩy Nhánh Chờ Duyệt
1. Thêm **1 dòng định tuyến** của file mới vào bảng trong [AGENTS.md](../../../AGENTS.md) và cập nhật trạng thái trong [docs/feature-status.md](../../../docs/feature-status.md) (+ `GDD.md` nếu thêm quy tắc thiết kế).
2. Commit & push nhánh `feature/<ten-chuc-nang>` lên GitHub, báo cáo kết quả kiểm chứng cho người dùng duyệt trước khi `merge` vào `main`.
