# 律衡 · 启动后端
# 密钥查找顺序：LVHENG_SECRETS_FILE、%ProgramData%\Lvheng\secrets.env、安装目录 config\secrets.env、config\secrets.ini。
# 不把密钥写进本脚本。安装根目录默认是本文件的上一级（兼容 D:\律衡），也可用 LVHENG_ROOT。
param([string]$Root)
$ErrorActionPreference = 'Stop'
. (Join-Path $PSScriptRoot 'service\repair-backend-bind.ps1')
if (-not $Root) {
  if ($env:LVHENG_ROOT) { $Root = $env:LVHENG_ROOT }
  else { $Root = Split-Path -Parent $PSScriptRoot }
}

function Import-LvSecrets([string]$Path) {
  if (-not (Test-Path -LiteralPath $Path)) { return $false }
  foreach ($line in (Get-Content -LiteralPath $Path -Encoding UTF8)) {
    $t = $line.Trim()
    if ($t -eq '' -or $t.StartsWith('#')) { continue }
    if ($t -match '^([A-Za-z0-9_]+)\s*=\s*(.*)$') {
      $name = $Matches[1]
      $val = $Matches[2].Trim().Trim('"').Trim("'")
      if ($val) { Set-Item -Path "Env:$name" -Value $val }
    }
  }
  return $true
}

$candidates = @()
if ($env:LVHENG_SECRETS_FILE) { $candidates += $env:LVHENG_SECRETS_FILE }
if ($env:ProgramData) { $candidates += (Join-Path $env:ProgramData 'Lvheng\secrets.env') }
$candidates += (Join-Path $Root 'config\secrets.env')
$candidates += (Join-Path $Root 'config\secrets.ini')
$found = $false
foreach ($c in $candidates) {
  if ($c -and (Import-LvSecrets $c)) { $found = $true; break }
}
if (-not $found) {
  Write-Output "警告：未找到密钥文件（ProgramData\Lvheng\secrets.env 或 config\secrets.ini）。后端可能因缺少数据库口令启动失败。"
}
$dbIni = Join-Path $Root 'config\db.ini'
if ((-not $env:LVHENG_DB_PASSWORD) -and (Test-Path -LiteralPath $dbIni)) {
  foreach ($line in (Get-Content -LiteralPath $dbIni -Encoding UTF8)) {
    if ($line -match '^\s*app_password\s*=\s*(.+)\s*$') { $env:LVHENG_DB_PASSWORD = $Matches[1].Trim() }
  }
}
if (-not $env:HUOSHAN_API_KEY) {
  $k = [Environment]::GetEnvironmentVariable('HUOSHAN_API_KEY', 'User')
  if (-not $k) { $k = [Environment]::GetEnvironmentVariable('HUOSHAN_API_KEY', 'Machine') }
  if ($k) { $env:HUOSHAN_API_KEY = $k }
}

$java = Join-Path $Root 'jdk\bin\javaw.exe'
if (-not (Test-Path -LiteralPath $java)) { $java = Join-Path $Root 'jdk\bin\java.exe' }
if (-not (Test-Path -LiteralPath $java)) {
  $cmd = Get-Command java -ErrorAction SilentlyContinue
  if ($cmd) { $java = $cmd.Source } else { Write-Output '找不到 java'; exit 1 }
}
$jar = Join-Path $Root 'ruoyi\ruoyi-admin\target\ruoyi-admin.jar'
if ($env:LVHENG_JAR -and (Test-Path -LiteralPath $env:LVHENG_JAR)) { $jar = $env:LVHENG_JAR }
if (-not (Test-Path -LiteralPath $jar)) { Write-Output "找不到 $jar"; exit 1 }
$logDir = if ($env:LVHENG_LOG_DIR) { $env:LVHENG_LOG_DIR } else { Join-Path $Root 'logs' }
New-Item -ItemType Directory -Force -Path $logDir | Out-Null
if (-not $env:LOG_PATH) { $env:LOG_PATH = $logDir }
$listen = Repair-LvhengListen -Port $(if ($env:LVHENG_BACKEND_PORT) { $env:LVHENG_BACKEND_PORT } else { '18080' }) -Bind $(if ($env:LVHENG_BACKEND_BIND) { $env:LVHENG_BACKEND_BIND } else { '127.0.0.1' })
if ($listen.Notes.Count -gt 0) {
  Write-Output '已校正后端监听 / corrected backend listen address'
  foreach ($n in $listen.Notes) { Write-Output ("  " + $n) }
}
$port = $listen.Port
$bind = $listen.Bind
$profile = if ($env:LVHENG_PROFILE) { $env:LVHENG_PROFILE } else { Join-Path $Root 'upload' }
New-Item -ItemType Directory -Force -Path $profile | Out-Null
$outLog = Join-Path $logDir 'backend.log'
$errLog = Join-Path $logDir 'backend.err.log'
$mysqlPort = Get-LvhengMysqlPort $Root
$redisPort = Get-LvhengRedisPort $Root
if ($env:LVHENG_MYSQL_PORT) { $mysqlPort = [int]$env:LVHENG_MYSQL_PORT }
if ($env:LVHENG_REDIS_PORT) { $redisPort = [int]$env:LVHENG_REDIS_PORT }
$jdbc = Get-LvhengJdbcUrl $mysqlPort
$args = @('-Dfile.encoding=UTF-8', '-Duser.timezone=Asia/Shanghai', '-jar', $jar, "--server.port=$port", "--server.address=$bind", "--ruoyi.profile=$profile", '--spring.devtools.restart.enabled=false', "--spring.datasource.druid.master.url=$jdbc", '--spring.data.redis.host=127.0.0.1', "--spring.data.redis.port=$redisPort")
Start-Process -FilePath $java -ArgumentList $args -WorkingDirectory (Join-Path $Root 'ruoyi\ruoyi-admin') -WindowStyle Hidden -RedirectStandardOutput $outLog -RedirectStandardError $errLog
$deadline = 120
for ($i = 0; $i -lt $deadline; $i++) {
  Start-Sleep -Seconds 1
  try {
    $r = Invoke-WebRequest -Uri "http://127.0.0.1:$port/health" -UseBasicParsing -TimeoutSec 2
    if ($r.StatusCode -eq 200 -and $r.Content -match '"ok"\s*:\s*true') {
      Write-Output ("UP after " + ($i + 1) + "s")
      exit 0
    }
  } catch { }
}
Write-Output 'TIMEOUT'
exit 7
