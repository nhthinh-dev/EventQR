<#
  EventQR – Đảo ngược ảnh check-in Phase 4, GIỮ mọi dữ liệu mới (dùng khi app ĐÃ nhận ghi mới sau khi chuyển;
  nếu chưa, khôi phục dump DB là đủ). Dừng backend trước. Ảnh sự kiện /uploads/events/<f> không cần đổi: bản cũ
  phục vụ cả cây /uploads/**. Sau khi chạy xong, triển khai lại bản trước Phase 4.
    powershell -ExecutionPolicy Bypass -File backend\db\rollback-uploads-phase4.ps1 `
      -Database event_ticket_db -UploadDir D:\EventQR\backend\uploads -PrivateDir D:\EventQR\backend\private-uploads\checkins
#>
param(
  [Parameter(Mandatory)] [string]$Database,
  [Parameter(Mandatory)] [string]$UploadDir,
  [Parameter(Mandatory)] [string]$PrivateDir,
  [string]$LoginPath = 'eventqr-admin'
)
$ErrorActionPreference = 'Stop'
$conn = @("--login-path=$LoginPath", '--protocol=TCP')
foreach ($d in @($UploadDir, $PrivateDir)) {
  if (-not [System.IO.Path]::IsPathRooted($d)) { throw "Cần đường dẫn tuyệt đối: $d" }
}
$files = mysql @conn -N -D $Database -e "SELECT SUBSTRING_INDEX(photo_url,'/',-1) FROM check_ins WHERE photo_url LIKE '/api/files/checkins/%'"
if ($LASTEXITCODE -ne 0) { throw "Không đọc được check_ins.photo_url từ database $Database" }
$files = @($files | Where-Object { $_ } | Sort-Object -Unique)
$bad = @(); $ok = @()
foreach ($f in $files) {                                        # 1. SAO CHÉP về gốc uploads/ + kiểm tra hash
  if ($f -notmatch '^[A-Za-z0-9._-]+$') { $bad += "$f (tên file không hợp lệ)"; continue }
  $src = Join-Path $PrivateDir $f; $dst = Join-Path $UploadDir $f
  if (-not (Test-Path -LiteralPath $src -PathType Leaf)) { $bad += "$f (không có trong $PrivateDir)"; continue }
  Copy-Item -LiteralPath $src $dst -Force
  if ((Get-FileHash -LiteralPath $src).Hash -ne (Get-FileHash -LiteralPath $dst).Hash) { $bad += "$f (bản sao không khớp)"; continue }
  $ok += $f
}
if ($bad.Count -gt 0) { throw "KHÔNG cập nhật DB. Lỗi: $($bad -join '; ')" }
if ($ok.Count -gt 0) {                                          # 2. UPDATE trong MỘT giao dịch
  $sql = New-TemporaryFile
  [System.IO.File]::WriteAllLines($sql.FullName, [string[]](@('START TRANSACTION;') +
      @($ok | ForEach-Object { "UPDATE check_ins SET photo_url = '/uploads/$_' WHERE photo_url = '/api/files/checkins/$_';" }) +
      @('COMMIT;')))
  mysql @conn -D $Database -e "source $($sql.FullName -replace '\\', '/')"
  $code = $LASTEXITCODE; Remove-Item $sql
  if ($code -ne 0) { throw "UPDATE thất bại, đã rollback – DB vẫn trỏ /api/files/checkins/; sửa lỗi rồi chạy lại" }
}
"Đã đưa $($ok.Count) ảnh check-in về $UploadDir. Giờ có thể triển khai lại bản trước Phase 4."
