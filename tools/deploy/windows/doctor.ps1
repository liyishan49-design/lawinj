# Read-only self-check for Windows. Exit 0 pass, 21 warnings, 20 failures.
param([string]$StateDir = '')
$script:Tool = 'doctor'
. "$PSScriptRoot\lib.ps1"
if ($StateDir) { $script:State = $StateDir; $script:SecretsFile = Join-Path $script:State 'secrets.env' }
Initialize-LvState
$fails = 0
$warns = 0
function Pass([string]$m) { Write-LvLog "CHECK pass $m" }
function Fail([string]$m) { Write-LvLog "CHECK fail $m"; $script:Fails++ }
function Warn([string]$m) { Write-LvLog "CHECK warn $m"; $script:Warns++ }
$script:Fails = 0
$script:Warns = 0
if (-not (Get-Command java -ErrorAction SilentlyContinue)) { Fail 'java missing'; Write-LvLog 'FIX install JDK 17+' }
else {
  $major = Get-LvJavaMajor
  if ($major -lt 17) { Fail "java $major"; Write-LvLog 'FIX install JDK 17+' } else { Pass "java $major" }
}
if (-not (Test-Path -LiteralPath $script:SecretsFile)) {
  Fail 'secrets file missing'
  Write-LvLog 'FIX powershell -File tools\deploy\windows\deploy.ps1 -Yes'
} else { Pass 'secrets file present' }
foreach ($key in @('LVHENG_DB_PASSWORD','LVHENG_TOKEN_SECRET','LVHENG_DRUID_PASSWORD','LVHENG_LICENSE_SECRET')) {
  if (Read-LvKey $key) { Pass "secret $key is set" } else { Fail "secret $key empty"; Write-LvLog "FIX remove the empty $key line and re-run deploy.ps1 -Yes" }
}
$script:MysqlPort = Read-LvIniPort (Join-Path $script:Repo 'mysql\my.ini') 3306
$script:RedisPort = Read-LvIniPort (Join-Path $script:Repo 'redis\redis-service.conf') 6379
if (Test-LvPort $script:MysqlPort) { Pass "port $($script:MysqlPort)" } else { Fail "MySQL port $($script:MysqlPort) closed"; Write-LvLog 'FIX start the MySQL service, then re-run deploy.ps1 -Yes' }
if (Test-LvPort $script:RedisPort) { Pass "port $($script:RedisPort)" } else { Fail "Redis port $($script:RedisPort) closed"; Write-LvLog 'FIX start Redis on 127.0.0.1' }
if (Test-LvPort $script:HttpPort) { Pass "published port $($script:HttpPort)" } else { Fail "nothing is listening on $($script:HttpPort)"; Write-LvLog 'FIX re-run deploy.ps1 -Yes -Restart' }
if (Test-LvHealth) { Pass 'GET /health ok on the published port' } else { Fail 'GET /health is not healthy'; Write-LvLog ("FIX read " + (Join-Path $script:State 'logs') + " and run deploy.ps1 -Yes -Restart") }
try {
  $ui = Invoke-WebRequest -Uri "http://127.0.0.1:$($script:HttpPort)/" -UseBasicParsing -TimeoutSec 5
  if ($ui.StatusCode -eq 200 -and $ui.Content -match 'id=("app"|app[> ])') { Pass 'UI is on the published port' } else { Fail 'published port is not the UI'; Write-LvLog 'FIX re-run deploy.ps1 -Yes -Restart' }
} catch { Fail 'published port is not the UI'; Write-LvLog 'FIX re-run deploy.ps1 -Yes -Restart' }
$script:Mysql = Find-LvMysql
if ($script:Mysql -and (Test-Path -LiteralPath $script:RootCnf)) {
  if (Test-LvAdminStock) { Fail 'admin still has the stock password'; Write-LvLog 'FIX re-run deploy.ps1 -Yes -AdminPassword <new> (not logged)' }
  else { Pass 'admin password is not the stock hash' }
  $druidPw = Read-LvKey 'LVHENG_DRUID_PASSWORD'
  $druidOn = $false
  try {
    $d = Invoke-WebRequest -Uri "http://127.0.0.1:$($script:BackendPort)/druid/login.html" -UseBasicParsing -TimeoutSec 3
    if ($d.StatusCode -eq 200 -and $d.Content -match '<html' -and $d.Content -match 'druid') { $druidOn = $true }
  } catch { }
  if ($druidOn -and -not $druidPw) { Fail 'Druid console is enabled and LVHENG_DRUID_PASSWORD is empty'; Write-LvLog 'FIX keep the console disabled, or set LVHENG_DRUID_PASSWORD and restart' }
  else { Pass 'Druid console is not enabled with an empty password' }
}
$err = Join-Path $script:State 'logs\sys-error.log'
if (Test-Path -LiteralPath $err) {
  $n = @(Select-String -Path $err -Pattern 'ERROR' -SimpleMatch | Select-Object -Last 200).Count
  if ($n -gt 0) { Warn "sys-error.log contains ERROR lines"; Write-LvLog 'FIX open that log. Database access denied means the password in secrets.env does not match MySQL.' }
  else { Pass 'no recent note from a quick ERROR scan of sys-error.log' }
}
Write-LvLog "DOCTOR fails=$($script:Fails) warns=$($script:Warns)"
if ($script:Fails -gt 0) { Exit-Lv 20 "doctor failures=$($script:Fails)" }
if ($script:Warns -gt 0) { Exit-Lv 21 "doctor warnings=$($script:Warns)" }
Exit-Lv 0 'doctor clean'
