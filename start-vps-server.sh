#!/usr/bin/env bash
# ==============================================================================
# CHIẾN BINH RỒNG ONLINE — Kịch Bản Khởi Chạy Máy Chủ VPS Linux (Ubuntu/Debian)
# Cách dùng trên VPS:
#   1. Cài đặt Java 17/21 & Python 3 (nếu chưa có):
#        sudo apt update && sudo apt install -y openjdk-21-jdk-headless python3 git
#   2. Chạy trực tiếp:
#        bash start-vps-server.sh
#   (Tùy chọn: truyền VPS_IP=103.x.x.x bash start-vps-server.sh nếu không qua Cloudflare Tunnel)
#   3. Bảo mật & Vận hành Production (tùy chọn):
#      - Admin HTTP token: export TLR_ADMIN_TOKEN="<random-secret>" trước khi chạy
#      - Dịch vụ nền: cấu hình systemd unit gọi script này (Restart=always)
#      - Sao lưu tự động mỗi giờ (cron): 0 * * * * bash /path/to/TLR/scripts/backup_vps_data.sh
# ==============================================================================
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
cd "$ROOT_DIR"

if ! command -v java >/dev/null 2>&1 || ! command -v javac >/dev/null 2>&1; then
    echo "[ERROR] Chưa cài đặt JDK (java/javac)! Trên Ubuntu/Debian hãy chạy:"
    echo "        sudo apt update && sudo apt install -y openjdk-21-jdk-headless python3"
    exit 1
fi

echo "==> [1/2] Biên dịch mã nguồn Server mới nhất..."
python3 "$ROOT_DIR/scripts/build_server.py"

if [ -z "${VPS_IP:-}" ]; then
    VPS_IP="$(curl -4 -fsSL --max-time 3 https://api.ipify.org 2>/dev/null || true)"
fi

mkdir -p "$ROOT_DIR/Server/data/players"
cd "$ROOT_DIR/Server"

echo "==> [2/2] Khởi chạy Máy Chủ Chiến Binh Rồng Online (TCP :7550 | HTTP :7551 | WS :7552)..."
if [ -n "${VPS_IP:-}" ]; then
    echo "    -> Public VPS IP detected: ${VPS_IP} (nhớ mở tường lửa port 7550, 7551, 7552)"
    exec java -Xms512M -Xmx2G -XX:+UseG1GC -XX:MaxGCPauseMillis=50 -Dfile.encoding=UTF-8 -Dtlr.serverMode="VPS Server" -Dtlr.publicHost="${VPS_IP}" -cp "$ROOT_DIR/Server/classes:$ROOT_DIR/Server/lib/*" tlr.server.TlrServerMain
else
    exec java -Xms512M -Xmx2G -XX:+UseG1GC -XX:MaxGCPauseMillis=50 -Dfile.encoding=UTF-8 -Dtlr.serverMode="VPS Server" -cp "$ROOT_DIR/Server/classes:$ROOT_DIR/Server/lib/*" tlr.server.TlrServerMain
fi
