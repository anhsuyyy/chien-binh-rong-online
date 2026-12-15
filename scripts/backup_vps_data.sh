#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
DATA_DIR="$ROOT_DIR/Server/data"
BACKUP_DIR="$ROOT_DIR/Server/backups"

if [ ! -d "$DATA_DIR" ]; then
    echo "[ERROR] Missing data directory: $DATA_DIR" >&2
    exit 1
fi

mkdir -p "$BACKUP_DIR"
TS="$(date +%Y%m%d_%H%M%S)"
OUT_FILE="$BACKUP_DIR/tlr_data_${TS}.tar.gz"
TMP_FILE="${OUT_FILE}.tmp"
trap 'rm -f "$TMP_FILE"' EXIT

rc=0
tar --warning=no-file-changed --exclude='data/.res_pack_cache' --exclude='data/logs' --exclude='*.tmp' -czf "$TMP_FILE" -C "$ROOT_DIR/Server" data || rc=$?
if [ "$rc" -gt 1 ]; then
    exit "$rc"
fi
mv -f "$TMP_FILE" "$OUT_FILE"
trap - EXIT

mapfile -t ARCHIVES < <(ls -1t "$BACKUP_DIR"/tlr_data_*.tar.gz 2>/dev/null || true)
if [ "${#ARCHIVES[@]}" -gt 24 ]; then
    for ((i = 24; i < ${#ARCHIVES[@]}; i++)); do
        rm -f -- "${ARCHIVES[$i]}"
    done
fi

echo "[OK] Created backup: $OUT_FILE (retained <= 24 archives)"
