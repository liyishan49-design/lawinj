# 律衡 LawDesk · 一键停止（逆序优雅停机：页面 → 后端 → OCR 侧车 → Redis → MySQL）
# 用法：powershell -NoProfile -ExecutionPolicy Bypass -File D:\律衡\tools\stop-all.ps1 [-WithDb] [-Force]
#   -WithDb  连 MySQL / Redis 一起停（默认只停应用，数据库与缓存保持运行）
#   -Force   跳过优雅等待，直接结束进程（不建议；MySQL 会被 mysqladmin 关机而不是被杀）
param([switch]$WithDb, [switch]$Force)

$ErrorActionPreference = 'Continue'
. (Join-Path $PSScriptRoot 'service\repair-backend-bind.ps1')
if ($env:LVHENG_ROOT) { $root = $env:LVHENG_ROOT } else { $root = Split-Path -Parent $PSScriptRoot }
$mysqlPort = Get-LvhengMysqlPort $root
$redisPort = Get-LvhengRedisPort $root
$backendPort = 18080
if ($env:LVHENG_BACKEND_PORT -match '^\d+$') { $backendPort = [int]$env:LVHENG_BACKEND_PORT }

function Get-PortPids([int]$port) {
  $conns = Get-NetTCPConnection -LocalPort $port -State Listen -ErrorAction SilentlyContinue
  if (-not $conns) { return @() }
  return @($conns | Select-Object -ExpandProperty OwningProcess -Unique)
}

function Stop-Port([int]$port, [string]$name, [int]$GraceSec = 10) {
  $pids = Get-PortPids $port
  if ($pids.Count -eq 0) { Write-Host "  [--] $name 未在运行（:$port）"; return $true }
  foreach ($p in $pids) {
    try {
      $proc = Get-Process -Id $p -ErrorAction Stop
      Write-Host ("  停止 {0}（pid {1}，{2}）…" -f $name, $p, $proc.ProcessName)
      if (-not $Force) {
        # 先请它自己退（CloseMainWindow 对无窗口进程无效，但试一次无害），
        # 再给宽限期等端口释放；宽限期后仍占用才强杀。
        try { [void]$proc.CloseMainWindow() } catch { }
      }
      $deadline = (Get-Date).AddSeconds($(if ($Force) { 0 } else { $GraceSec }))
      while ((Get-Date) -lt $deadline) {
        Start-Sleep -Milliseconds 300
        if (-not (Get-Process -Id $p -ErrorAction SilentlyContinue)) { break }
        if ($pids.Count -gt 0 -and (Get-PortPids $port).Count -eq 0) { break }
      }
      if (Get-Process -Id $p -ErrorAction SilentlyContinue) {
        Stop-Process -Id $p -Force -ErrorAction SilentlyContinue
        Start-Sleep -Milliseconds 400
      }
    } catch {
      Write-Host ("  停止 $name 失败（pid $p）：" + $_.Exception.Message)
    }
  }
  if ((Get-PortPids $port).Count -gt 0) { Write-Host ("  [!!] :$port 仍在监听") -ForegroundColor Red; return $false }
  Write-Host ("  [OK] $name 已停止（:$port）") -ForegroundColor Green
  return $true
}

Write-Host '=== LawinJ 停止 ===' -ForegroundColor Cyan

# 1. 页面（serve-dist.py，pythonw）
Stop-Port 8080 '页面' | Out-Null

# 2. 后端（javaw，Spring Boot 停机钩子会关连接池）
Stop-Port $backendPort '后端' 20 | Out-Null

# 3. OCR 侧车（POST /shutdown 让 RapidOCR/onnxruntime 正常释放）
$stopSidecar = Join-Path $PSScriptRoot 'stop-sidecar.ps1'
if (Test-Path -LiteralPath $stopSidecar) { & $stopSidecar | Out-Host }

if ($WithDb) {
  # 4. Redis：redis-cli shutdown 若可用，否则按端口停
  $redisCli = Join-Path $root 'redis\redis-cli.exe'
  if (Test-Path -LiteralPath $redisCli) {
    & $redisCli -h 127.0.0.1 -p $redisPort shutdown nosave 2>&1 | Out-Null
    Start-Sleep -Milliseconds 600
  }
  Stop-Port $redisPort 'Redis' | Out-Null

  # 5. MySQL：必须走 mysqladmin shutdown，绝不能被强杀（InnoDB 崩溃恢复有风险）
  $admin = Join-Path $root 'mysql\bin\mysqladmin.exe'
  $shut = $false
  if ((Test-Path -LiteralPath $admin) -and (Get-PortPids $mysqlPort).Count -gt 0) {
    $dbIni = Join-Path $root 'config\db.ini'
    $user_ = 'root'; $pass_ = ''
    if (Test-Path -LiteralPath $dbIni) {
      $sec = ''
      foreach ($line in Get-Content -LiteralPath $dbIni -Encoding UTF8) {
        if ($line -match '^\s*\[(.+)\]\s*$') { $sec = $Matches[1].ToLower(); continue }
        if ($line -match '^\s*username\s*=\s*(.*?)\s*$' -and $sec -eq 'db') { $user_ = $Matches[1] }
        if ($line -match '^\s*root_password\s*=\s*(.*?)\s*$') { $pass_ = $Matches[1] }
      }
    }
    Write-Host ("  优雅关闭 MySQL（mysqladmin shutdown，:$mysqlPort）…")
    & $admin -h 127.0.0.1 -P $mysqlPort -u $user_ ("--password=" + $pass_) shutdown 2>&1 | Out-Null
    for ($i = 0; $i -lt 25; $i++) {
      Start-Sleep -Seconds 1
      if ((Get-PortPids $mysqlPort).Count -eq 0) { $shut = $true; break }
    }
    if ($shut) { Write-Host ("  [OK] MySQL 已正常关闭（:$mysqlPort）") -ForegroundColor Green }
    else { Write-Host ("  [!] mysqladmin 未生效，退化为按端口停止（:$mysqlPort）") -ForegroundColor Yellow }
  }
  if (-not $shut) { Stop-Port $mysqlPort 'MySQL' 15 | Out-Null }
  Write-Host '  （已按 -WithDb 一并停止数据库，下次启动会自动拉起）'
} else {
  Write-Host '  MySQL / Redis 保持运行（数据不中断）；要一起停加 -WithDb'
}
Write-Host '完成。'
