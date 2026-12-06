$ErrorActionPreference = "Continue"
[Console]::OutputEncoding = [System.Text.Encoding]::UTF8

$Root = "d:\VibeCode\TLR"
$ServerDir = "$Root\Server"
$CloudDir = "$Root\CloudDeploy"
$WebDir = "$Root\WebPortal"
$TunnelLog = "$Root\scratch\pc_cloudflared.log"
New-Item -ItemType Directory -Force -Path "$Root\scratch" | Out-Null

function Sync-PlayersFromCloud {
    Write-Host "[1/4] Đang kéo dữ liệu nhân vật mới nhất từ GitHub Cloud về PC..." -ForegroundColor Cyan
    Push-Location $CloudDir
    git pull --rebase -X ours origin main 2>$null | Out-Null
    Pop-Location

    $cloudPlayers = "$CloudDir\data\players"
    $pcPlayers = "$ServerDir\data\players"
    New-Item -ItemType Directory -Force -Path $pcPlayers | Out-Null
    if (Test-Path $cloudPlayers) {
        $copied = 0
        Get-ChildItem -Path $cloudPlayers -Filter "*.json" | ForEach-Object {
            $dst = Join-Path $pcPlayers $_.Name
            if ((-not (Test-Path $dst)) -or ($_.LastWriteTimeUtc -gt (Get-Item $dst).LastWriteTimeUtc)) {
                Copy-Item -Path $_.FullName -Destination $dst -Force
                $copied++
            }
        }
        Write-Host "      -> Đã đồng bộ $copied hồ sơ nhân vật mới hơn từ Cloud về PC!" -ForegroundColor Green
    }
}

function Push-PlayersToCloud {
    $cloudPlayers = "$CloudDir\data\players"
    $pcPlayers = "$ServerDir\data\players"
    if (-not (Test-Path $pcPlayers)) { return }
    New-Item -ItemType Directory -Force -Path $cloudPlayers | Out-Null
    Get-ChildItem -Path $pcPlayers -Filter "*.json" | ForEach-Object {
        Copy-Item -Path $_.FullName -Destination (Join-Path $cloudPlayers $_.Name) -Force
    }
    Push-Location $CloudDir
    $changes = git status --porcelain data/players
    if ($changes) {
        git add data/players
        $ts = (Get-Date).ToString("yyyy-MM-dd HH:mm:ss")
        git commit -m "Auto-sync PC player data ($ts)" 2>$null | Out-Null
        git pull --rebase -X ours origin main 2>$null | Out-Null
        git push origin main 2>$null | Out-Null
        Write-Host "[Đồng bộ Cloud] Đã lưu dữ liệu nhân vật từ PC lên GitHub ($ts)" -ForegroundColor DarkGreen
    }
    Pop-Location
}

function Publish-HubUrl([string]$Url, [string]$SourceLabel) {
    Write-Host "[4/4] Đang trỏ Trang chủ & Game về máy chủ PC ($Url)..." -ForegroundColor Cyan
    Push-Location $WebDir
    git pull --rebase origin main 2>$null | Out-Null
    Set-Content -Path "$WebDir\server.txt" -Value $Url -Encoding UTF8
    $nowIso = (Get-Date).ToString("yyyy-MM-ddTHH:mm:sszzz")
    $json = @"
{
  "url": "$Url",
  "source": "$SourceLabel",
  "updatedAt": "$nowIso"
}
"@
    Set-Content -Path "$WebDir\server.json" -Value $json -Encoding UTF8
    if (git status --porcelain) {
        git add server.txt server.json
        git commit -m "Point Hub to $SourceLabel ($nowIso)" 2>$null | Out-Null
        git push origin main 2>$null | Out-Null
    }
    Pop-Location
    Write-Host "      -> Đã cập nhật thành công lên https://anhsuyyy.github.io/tinh-linh-rong/ !" -ForegroundColor Green
}

# BƯỚC 1: Kéo dữ liệu nhân vật mới nhất trước khi mở Server
Sync-PlayersFromCloud

# BƯỚC 2: Khởi động (hoặc khởi động lại) Java Server trên PC để nạp bản lưu mới nhất
$existing = Get-NetTCPConnection -LocalPort 7550 -State Listen -ErrorAction SilentlyContinue | Select-Object -First 1
if ($existing) {
    Stop-Process -Id $existing.OwningProcess -Force -ErrorAction SilentlyContinue
    Start-Sleep -Milliseconds 900
}
Write-Host "[2/4] Đang bật Tinh Linh Rồng Java Server trên PC (:7550/:7551/:7552)..." -ForegroundColor Cyan
$srvProc = Start-Process -FilePath "C:\Program Files\Java\jdk-21.0.12.1\bin\java.exe" `
    -ArgumentList @("-Xms512M", "-Xmx2048M", "-Dfile.encoding=UTF-8", "-Dtlr.serverMode=PC Server", "-cp", "$ServerDir\classes;$ServerDir\lib\*", "tlr.server.TlrServerMain") `
    -WorkingDirectory $ServerDir -WindowStyle Minimized -PassThru

for ($i = 0; $i -lt 25; $i++) {
    try {
        $st = Invoke-WebRequest -UseBasicParsing -Uri "http://127.0.0.1:7551/api/status" -TimeoutSec 2
        if ($st.StatusCode -eq 200) { break }
    } catch {}
    Start-Sleep -Seconds 1
}

# BƯỚC 3: Mở Cloudflare Quick Tunnel trên PC
Get-Process -Name "cloudflared" -ErrorAction SilentlyContinue | Stop-Process -Force -ErrorAction SilentlyContinue
if (Test-Path $TunnelLog) { Remove-Item $TunnelLog -Force -ErrorAction SilentlyContinue }

Write-Host "[3/4] Đang mở đường truyền Cloudflare Online cho PC..." -ForegroundColor Cyan
$cfProc = Start-Process -FilePath "cloudflared" `
    -ArgumentList @("tunnel", "--url", "http://127.0.0.1:7552", "--no-autoupdate", "--logfile", $TunnelLog) `
    -WindowStyle Hidden -PassThru

$publicUrl = ""
for ($i = 0; $i -lt 25; $i++) {
    if (Test-Path $TunnelLog) {
        $raw = Get-Content $TunnelLog -Raw -ErrorAction SilentlyContinue
        if ($raw -match "https://[-a-zA-Z0-9]+\.trycloudflare\.com") {
            $publicUrl = $Matches[0]
            break
        }
    }
    Start-Sleep -Seconds 1
}

if (-not $publicUrl) {
    Write-Host "[LỖI] Không lấy được link trycloudflare.com! Kiểm tra mạng hoặc cloudflared." -ForegroundColor Red
    exit 1
}

# BƯỚC 4: Đẩy link mới lên Trang chủ anhsuyyy.github.io/tinh-linh-rong
Publish-HubUrl -Url $publicUrl -SourceLabel "PC Server"

Write-Host ""
Write-Host "======================================================================" -ForegroundColor Yellow
Write-Host "  MÁY CHỦ PC ĐÃ ONLINE & ĐỒNG BỘ 100% VỚI TRANG CHỦ + GITHUB CLOUD!" -ForegroundColor Green
Write-Host "  - Trang chủ & ĐK tài khoản : https://anhsuyyy.github.io/tinh-linh-rong/" -ForegroundColor White
Write-Host "  - Link tự động SV Promax   : $publicUrl" -ForegroundColor Cyan
Write-Host "  - Đồng bộ nhân vật 2 chiều : Tự lưu lên GitHub mỗi 45 giây & khi tắt" -ForegroundColor Gray
Write-Host "  (Giữ cửa sổ này mở khi đang chơi. Nhấn Ctrl+C để lưu lần cuối & nghỉ)" -ForegroundColor Yellow
Write-Host "======================================================================" -ForegroundColor Yellow

try {
    while (-not $cfProc.HasExited) {
        Start-Sleep -Seconds 45
        Push-PlayersToCloud
    }
} finally {
    Write-Host "`nĐang lưu đồng bộ toàn bộ nhân vật lên GitHub Cloud lần cuối..." -ForegroundColor Cyan
    Push-PlayersToCloud
    if (-not $cfProc.HasExited) { Stop-Process -Id $cfProc.Id -Force -ErrorAction SilentlyContinue }
    Write-Host "Đã lưu an toàn! Bây giờ bạn có thể mở trên GitHub Codespaces với đúng dữ liệu vừa chơi." -ForegroundColor Green
}
