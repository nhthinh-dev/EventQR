<#
  EventQR – Phase 4 (Phụ lục B.2): chuyển ảnh cũ ra khỏi gốc uploads/.
    - Ảnh sự kiện  /uploads/<f>  → <UploadDir>\events\<f'>   (URL /uploads/events/<f'>, công khai)
    - Ảnh check-in /uploads/<f>  → <PrivateDir>\<f'>          (URL /api/files/checkins/<f'>, có kiểm tra quyền)
  <f'> = tên cũ với đuôi chuẩn hóa theo NỘI DUNG (.jpg/.png từ magic bytes).

  An toàn: SAO CHÉP (không di chuyển) → so hash → UPDATE trong MỘT giao dịch (file SQL + source). Bản gốc giữ
  nguyên cho tới hết thời gian rollback. Dừng giữa chừng vẫn an toàn: chạy lại sẽ làm tiếp các dòng còn trỏ
  /uploads/<file>.

  Chuẩn bị: DỪNG backend, sao lưu DB, chạy upgrade-phase4.sql. Một lần, lưu thông tin đăng nhập quản trị (mã hóa):
    mysql_config_editor set --login-path=eventqr-admin --host=<host> --port=<port> --user=<admin_user> --password
  Chạy:
    powershell -ExecutionPolicy Bypass -File backend\db\migrate-uploads-phase4.ps1 `
      -Database event_ticket_db -UploadDir D:\EventQR\backend\uploads -PrivateDir D:\EventQR\backend\private-uploads\checkins
#>
param(
  [Parameter(Mandatory)] [string]$Database,             # tên database trong DB_URL
  [Parameter(Mandatory)] [string]$UploadDir,      # đường dẫn TUYỆT ĐỐI của app.upload.dir
  [Parameter(Mandatory)] [string]$PrivateDir,     # đường dẫn TUYỆT ĐỐI của app.upload.private-dir
  [string]$LoginPath = 'eventqr-admin'
)
$ErrorActionPreference = 'Stop'                    # Copy-Item / Get-FileHash lỗi → dừng, không chạy UPDATE
$conn = @("--login-path=$LoginPath", '--protocol=TCP')
foreach ($d in @($UploadDir, $PrivateDir)) {
  if (-not [System.IO.Path]::IsPathRooted($d)) { throw "Cần đường dẫn tuyệt đối: $d" }
}
if (-not (Test-Path -LiteralPath $UploadDir -PathType Container)) { throw "Không thấy thư mục upload: $UploadDir" }

function Move-LegacyUploads([string]$Table, [string]$Column, [string]$DestDir, [string]$NewPrefix) {
  New-Item -ItemType Directory -Force $DestDir | Out-Null
  # Chỉ các URL ở GỐC /uploads/ (không có thư mục con)
  $files = mysql @conn -N -D $Database -e "SELECT SUBSTRING_INDEX($Column,'/',-1) FROM $Table WHERE $Column LIKE '/uploads/%' AND $Column NOT LIKE '/uploads/%/%'"
  if ($LASTEXITCODE -ne 0) { throw "Không đọc được $Table.$Column từ database $Database" }
  $files = @($files | Where-Object { $_ } | Sort-Object -Unique)
  $bad = @()
  $renamed = @{}                                                # tên cũ → tên mới
  foreach ($f in $files) {                                      # 1. SAO CHÉP + kiểm tra (bản gốc giữ nguyên)
    if ($f -notmatch '^[A-Za-z0-9._-]+$') { $bad += "$f (tên file không hợp lệ)"; continue }   # cũng chặn ký tự lạ vào SQL
    $src = Join-Path $UploadDir $f
    if (-not (Test-Path -LiteralPath $src -PathType Leaf)) { $bad += "$f (không có trong $UploadDir)"; continue }
    $fs = [System.IO.File]::OpenRead($src); $h = New-Object byte[] 8; $n = $fs.Read($h, 0, 8); $fs.Close()
    if ($n -ge 8 -and $h[0] -eq 0x89 -and $h[1] -eq 0x50 -and $h[2] -eq 0x4E -and $h[3] -eq 0x47) { $ext = '.png' }
    elseif ($n -ge 3 -and $h[0] -eq 0xFF -and $h[1] -eq 0xD8 -and $h[2] -eq 0xFF) { $ext = '.jpg' }
    else { $bad += "$f (không phải ảnh JPEG/PNG)"; continue }
    $new = [System.IO.Path]::GetFileNameWithoutExtension($f) + $ext
    if ($renamed.Values -contains $new) { $bad += "$f (trùng tên đích $new với file khác)"; continue }
    $dst = Join-Path $DestDir $new
    Copy-Item -LiteralPath $src $dst -Force
    $h1 = (Get-FileHash -LiteralPath $src).Hash; $h2 = (Get-FileHash -LiteralPath $dst).Hash
    if (-not $h1 -or $h1 -ne $h2) { $bad += "$f (bản sao không khớp)"; continue }
    $renamed[$f] = $new
  }
  if ($bad.Count -gt 0) { throw "${Table}: KHÔNG cập nhật, uploads giữ nguyên. Lỗi: $($bad -join '; ')" }
  if ($renamed.Count -eq 0) { return @() }
  # 2. UPDATE từng dòng đã kiểm tra trong MỘT giao dịch (file SQL: không vướng giới hạn dòng lệnh Windows)
  $sql = New-TemporaryFile
  $lines = @('START TRANSACTION;') +
           @($renamed.GetEnumerator() | ForEach-Object { "UPDATE $Table SET $Column = '$NewPrefix$($_.Value)' WHERE $Column = '/uploads/$($_.Key)';" }) +
           @('COMMIT;')
  [System.IO.File]::WriteAllLines($sql.FullName, [string[]]$lines)
  mysql @conn -D $Database -e "source $($sql.FullName -replace '\\', '/')"
  $code = $LASTEXITCODE; Remove-Item $sql
  if ($code -ne 0) { throw "${Table}: UPDATE thất bại, đã rollback – uploads giữ nguyên, DB vẫn trỏ ảnh cũ; sửa lỗi rồi chạy lại" }
  return @($renamed.Keys)
}

$events   = Move-LegacyUploads 'events'    'image_url' (Join-Path $UploadDir 'events') '/uploads/events/'
$checkins = Move-LegacyUploads 'check_ins' 'photo_url' $PrivateDir                  '/api/files/checkins/'

# 3. KHÔNG xóa bản gốc (cần cho rollback). Ghi danh sách để dọn về sau.
$moved = [string[]](@($events) + @($checkins))
if ($moved.Count -gt 0) {
  $list = Join-Path (Split-Path $UploadDir -Parent) ("legacy-uploads-migrated-" + (Get-Date -Format 'yyyyMMdd-HHmmss') + ".txt")
  [System.IO.File]::WriteAllLines($list, $moved)
  "Đã chuyển $($moved.Count) file; bản gốc giữ nguyên. Danh sách: $list"
} else {
  "Không có ảnh nào cần chuyển."
}
# Hết thời gian rollback (đã kiểm tra R10, R12), dọn bản gốc:
#   Get-Content <list> | ForEach-Object { Remove-Item -LiteralPath (Join-Path $UploadDir $_) }
