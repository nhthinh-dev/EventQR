<#
.SYNOPSIS
  Tạo chứng chỉ HTTPS cho môi trường dev (chỉ cần JDK, không cài thêm gì).
.DESCRIPTION
  Sinh một CA dùng một lần, ký chứng chỉ server cho localhost, 127.0.0.1, 10.0.2.2 (máy ảo Android) và các IP LAN
  truyền vào, rồi XÓA khóa riêng của CA: không ai có thể dùng CA này ký thêm chứng chỉ giả.
    backend/certs/eventqr-dev.p12                    khóa server (đã .gitignore)
    event_ticket_app/assets/certs/dev_root_ca.*      chứng chỉ CA công khai để app bản debug tin (đã .gitignore)
  Chạy lại khi đổi IP LAN hoặc chứng chỉ hết hạn (397 ngày), rồi khởi động lại backend và build lại app.
.EXAMPLE
  powershell -ExecutionPolicy Bypass -File backend/scripts/make-dev-cert.ps1 -LanIp 192.168.1.15
.EXAMPLE
  # Flutter web: thêm CA vào kho chứng chỉ của tài khoản Windows hiện tại (Windows sẽ hỏi xác nhận)
  powershell -ExecutionPolicy Bypass -File backend/scripts/make-dev-cert.ps1 -TrustBrowser
#>
param([string[]]$LanIp = @(), [switch]$TrustBrowser)
$ErrorActionPreference = 'Stop'

$backend = Split-Path $PSScriptRoot -Parent
$certs = Join-Path $backend 'certs'
$assets = Join-Path (Split-Path $backend -Parent) 'event_ticket_app/assets/certs'

# -File nhận "a,b" thành MỘT chuỗi → tự tách
$LanIp = @($LanIp | ForEach-Object { $_ -split ',' } | ForEach-Object { $_.Trim() } | Where-Object { $_ })
foreach ($ip in $LanIp) { if ($ip -notmatch '^\d{1,3}(\.\d{1,3}){3}$') { throw "Không phải địa chỉ IPv4: $ip" } }

$keytool = $null
if ($env:JAVA_HOME) { $keytool = Join-Path $env:JAVA_HOME 'bin/keytool.exe' }
if (-not $keytool -or -not (Test-Path $keytool)) {
  # java trên PATH có thể chỉ là bản chuyển tiếp của Oracle, không có keytool bên cạnh → hỏi chính java
  $out = cmd /c 'java -XshowSettings:properties -version 2>&1'
  $javaHome = ($out | Select-String 'java\.home = (.+)$').Matches[0].Groups[1].Value.Trim()
  $keytool = Join-Path $javaHome 'bin/keytool.exe'
}
if (-not (Test-Path $keytool)) { throw 'Không tìm thấy keytool – cài JDK 17+ hoặc đặt JAVA_HOME' }

$hadPass = [bool]$env:SSL_KEYSTORE_PASSWORD
if (-not $hadPass) { $env:SSL_KEYSTORE_PASSWORD = 'changeit' }   # trùng mặc định trong application-https.properties
$tmp = Join-Path ([System.IO.Path]::GetTempPath()) ('eventqr-cert-' + [guid]::NewGuid().ToString('N'))
New-Item -ItemType Directory $tmp | Out-Null

function Invoke-Keytool {
  # keytool ghi thông báo bình thường ra stderr → không để PowerShell coi đó là lỗi, chỉ xét mã thoát
  $ErrorActionPreference = 'Continue'
  $log = & $keytool $args 2>&1
  if ($LASTEXITCODE -ne 0) { throw "keytool lỗi: $($log -join [Environment]::NewLine)" }
}

try {
  $ca = Join-Path $tmp 'ca.p12'; $srv = Join-Path $tmp 'server.p12'
  $csr = Join-Path $tmp 'server.csr'; $crt = Join-Path $tmp 'server.crt'
  $caPem = Join-Path $tmp 'ca.pem'; $caDer = Join-Path $tmp 'ca.der'
  $pass = @('-storetype', 'PKCS12', '-storepass:env', 'SSL_KEYSTORE_PASSWORD')
  $san = (@('dns:localhost', 'ip:127.0.0.1', 'ip:10.0.2.2') + @($LanIp | ForEach-Object { "ip:$_" })) -join ','

  Invoke-Keytool -genkeypair -alias ca -keystore $ca @pass -keyalg RSA -keysize 2048 -validity 397 -dname 'CN=EventQR Dev CA' -ext 'bc:c=ca:true,pathlen:0' -ext 'ku:c=keyCertSign'
  Invoke-Keytool -exportcert -rfc -alias ca -keystore $ca @pass -file $caPem
  Invoke-Keytool -exportcert -alias ca -keystore $ca @pass -file $caDer
  Invoke-Keytool -genkeypair -alias eventqr -keystore $srv @pass -keyalg RSA -keysize 2048 -validity 397 -dname 'CN=EventQR Dev Server'
  Invoke-Keytool -certreq -alias eventqr -keystore $srv @pass -file $csr
  Invoke-Keytool -gencert -alias ca -keystore $ca @pass -infile $csr -outfile $crt -rfc -validity 397 -ext "san=$san" -ext 'ku:c=digitalSignature,keyEncipherment' -ext 'eku=serverAuth'
  Invoke-Keytool -importcert -noprompt -alias ca -keystore $srv @pass -file $caPem
  Invoke-Keytool -importcert -noprompt -alias eventqr -keystore $srv @pass -file $crt

  New-Item -ItemType Directory -Force $certs, $assets | Out-Null
  Copy-Item $srv (Join-Path $certs 'eventqr-dev.p12') -Force
  Copy-Item $caPem (Join-Path $assets 'dev_root_ca.pem') -Force
  Copy-Item $caDer (Join-Path $assets 'dev_root_ca.der') -Force
  if ($TrustBrowser) { Import-Certificate -FilePath $caDer -CertStoreLocation Cert:\CurrentUser\Root | Out-Null }
} finally {
  Remove-Item -Recurse -Force $tmp      # gồm cả khóa riêng của CA
  if (-not $hadPass) { Remove-Item Env:SSL_KEYSTORE_PASSWORD }
}
"Đã tạo chứng chỉ cho: $san"
"Chạy backend từ thư mục backend/ với SPRING_PROFILES_ACTIVE=dev,https rồi build lại app (flutter run)."
