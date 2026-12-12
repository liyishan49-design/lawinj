# 律衡 LawDesk · 一键启动
# 顺序：MySQL → Redis → 首次初始化(V1 迁移) → OCR 侧车 → 后端 127.0.0.1:18080 → 页面 8080
# 用法：powershell -NoProfile -ExecutionPolicy Bypass -File D:\律衡\tools\start-all.ps1 [-NoBrowser] [-Dev] [-SkipSidecar] [-SkipMigrate]
#   -NoBrowser    启动后不开浏览器
#   -Dev          前端用 dev server（8081 热更新）；默认托管 ruoyi-ui\dist
#   -SkipSidecar  不启动 OCR 侧车（案卷文件只做存档，文本解析不可用）
#   -SkipMigrate  跳过首次初始化检查
param([switch]$NoBrowser, [switch]$Dev, [switch]$SkipSidecar, [switch]$SkipMigrate)

$ErrorActionPreference = 'Stop'
. (Join-Path $PSScriptRoot 'service\repair-backend-bind.ps1')
$listen = Repair-LvhengListen -Port $(if ($env:LVHENG_BACKEND_PORT) { $env:LVHENG_BACKEND_PORT } else { '18080' }) -Bind '127.0.0.1'
if ($listen.Notes.Count -gt 0) {
  Write-Host '已校正后端监听 / corrected backend listen address' -ForegroundColor Yellow
  foreach ($n in $listen.Notes) { Write-Host ("  " + $n) -ForegroundColor Yellow }
}
$env:LVHENG_BACKEND_PORT = $listen.Port
$env:LVHENG_BACKEND_BIND = $listen.Bind
if ($env:LVHENG_ROOT) { $root = $env:LVHENG_ROOT }
else { $root = Split-Path -Parent $PSScriptRoot }
$mysqlPort = Get-LvhengMysqlPort $root
$redisPort = Get-LvhengRedisPort $root
$backendPort = [int]$listen.Port
$webPort = 8080

function Test-Port([int]$port) {
  $c = Get-NetTCPConnection -LocalPort $port -State Listen -ErrorAction SilentlyContinue
  return [bool]$c
}

function Get-PortOwner([int]$port) {
  $c = Get-NetTCPConnection -LocalPort $port -State Listen -ErrorAction SilentlyContinue | Select-Object -First 1
  if (-not $c) { return $null }
  try {
    $p = Get-Process -Id $c.OwningProcess -ErrorAction Stop
    return @{ pid = $c.OwningProcess; name = $p.ProcessName; path = $p.Path }
  } catch {
    return @{ pid = $c.OwningProcess; name = '?'; path = '' }
  }
}

function Test-Ours([string]$procName) {
  if (-not $procName) { return $false }
  $n = $procName.ToLower()
  return ($n -in @('mysqld', 'redis-server', 'java', 'javaw', 'pythonw', 'python', 'node'))
}

function Wait-Port([int]$port, [int]$seconds, [string]$name) {
  for ($i = 0; $i -lt $seconds; $i++) {
    if (Test-Port $port) { Write-Host "  [OK] $name 已就绪（:$port）" -ForegroundColor Green; return $true }
    Start-Sleep -Seconds 1
  }
  Write-Warning "  [!!] $name 等了 $seconds 秒还没起来（:$port），看 logs\ 下日志排查"
  return $false
}

Write-Host '=== LawinJ 启动 ===' -ForegroundColor Cyan

# 0. 端口预检：把五个端口的占用情况一次说清楚；关键端口被别人占着就停下来说明白
$preflight = @(
  @{ port = $mysqlPort;   name = 'MySQL';     critical = $false },
  @{ port = $redisPort;   name = 'Redis';     critical = $false },
  @{ port = $backendPort; name = '后端';      critical = $true  },
  @{ port = $webPort;     name = '页面';      critical = $true  }
)
$conflicts = @()
foreach ($p in $preflight) {
  $owner = Get-PortOwner $p.port
  if ($owner) {
    $tag = if (Test-Ours $owner.name) { '[占用-律衡]' } else { '[占用-其它]' }
    Write-Host ("  {0} :{1} ← {2}(pid {3})" -f $tag, $p.port, $owner.name, $owner.pid) -ForegroundColor $(if (Test-Ours $owner.name) { 'DarkGray' } else { 'Yellow' })
    if (-not (Test-Ours $owner.name) -and $p.critical) { $conflicts += ("{0} :{1} 被 {2}(pid {3}) 占用" -f $p.name, $p.port, $owner.name, $owner.pid) }
  } else {
    Write-Host ("  [空闲] :" + $p.port + " ← " + $p.name) -ForegroundColor DarkGray
  }
}
if ($conflicts.Count -gt 0) {
  Write-Host ''
  Write-Host '[!!] 关键端口被非律衡程序占用，为避免顶掉别的软件，本次不启动：' -ForegroundColor Red
  foreach ($c in $conflicts) { Write-Host ('     ' + $c) -ForegroundColor Red }
  Write-Host '     处理：关掉占用程序，或改 config\db.ini 的 [app] port / 设置 LVHENG_BACKEND_PORT' -ForegroundColor Yellow
  exit 2
}

# 1. MySQL
if (Test-Port $mysqlPort) {
  Write-Host "  [OK] MySQL 已在运行（:$mysqlPort）" -ForegroundColor Green
} else {
  Write-Host "  启动 MySQL（:$mysqlPort）…"
  Start-Process -FilePath (Join-Path $root 'mysql\bin\mysqld.exe') -ArgumentList "--defaults-file=$root\mysql\my.ini" -WindowStyle Hidden
  Wait-Port $mysqlPort 30 'MySQL' | Out-Null
}

# 1.5 首次初始化：V1__01 ~ V1__09（幂等 + lv_schema_migration 记账，已应用则秒过）
if (-not $SkipMigrate) {
  $mig = Join-Path $root 'tools\migrate-v1.ps1'
  if (Test-Path -LiteralPath $mig) {
    $migOut = & powershell -NoProfile -ExecutionPolicy Bypass -File $mig -Root $root 2>&1
    $migCode = $LASTEXITCODE
    $okLine = @($migOut | Where-Object { $_ -match '首次初始化完成' }).Count
    if ($migCode -ne 0) {
      Write-Host '  [!!] 首次初始化失败，下面是要点（完整日志见 tools\sql\V1__*.err.log）：' -ForegroundColor Red
      $migOut | Select-Object -Last 12 | ForEach-Object { Write-Host ('      ' + $_) -ForegroundColor Red }
      Write-Host '      数据库结构不完整时后端会启动失败；修掉后重跑本脚本即可（脚本幂等）。' -ForegroundColor Yellow
    } elseif ($okLine -gt 0) {
      Write-Host '  [OK] 数据库结构已就绪（V1 迁移已核对）' -ForegroundColor Green
    } else {
      Write-Host '  [OK] 数据库结构已就绪' -ForegroundColor Green
    }
  }
}

# 2. Redis
if (Test-Port $redisPort) {
  Write-Host "  [OK] Redis 已在运行（:$redisPort）" -ForegroundColor Green
} else {
  Write-Host "  启动 Redis（:$redisPort）…"
  Start-Process -FilePath (Join-Path $root 'redis\redis-server.exe') -ArgumentList '--port', "$redisPort", '--bind', '127.0.0.1', '--save', '""', '--appendonly', 'no' -WindowStyle Hidden
  Wait-Port $redisPort 15 'Redis' | Out-Null
}

# 3. OCR 侧车（RapidOCR + PyMuPDF，127.0.0.1:18083）
if (-not $SkipSidecar) {
  $sc = Join-Path $root 'tools\start-sidecar.ps1'
  if (Test-Path -LiteralPath $sc) {
    & $sc | Out-Host
    $ocrPortFile = Join-Path $root 'runtime\ocr.port'
    if (Test-Path -LiteralPath $ocrPortFile) {
      $env:LVHENG_OCR_PORT = (Get-Content -LiteralPath $ocrPortFile -Raw).Trim()
    }
  }
}

# 4. 后端只听本机回环，对外不发布
if (Test-Port $backendPort) {
  Write-Host "  [OK] 后端已在运行（127.0.0.1:$backendPort）" -ForegroundColor Green
} else {
  Write-Host "  启动后端（127.0.0.1:$backendPort）…"
  & (Join-Path $root 'tools\start-backend.ps1') -Root $root
  Wait-Port $backendPort 90 '后端' | Out-Null
}

# 5. 页面与 /health 都在 8080
$distIndex = Join-Path $root 'ruoyi-ui\dist\index.html'
if (Test-Port $webPort) {
  Write-Host "  [OK] 页面已在运行（:$webPort）" -ForegroundColor Green
} elseif ($Dev -or -not (Test-Path $distIndex)) {
  Write-Host '  启动前端开发服务器（8081，仅开发热更新；安装包用 8080）…'
  Start-Process -FilePath (Join-Path $root 'tools\frontend-dev.cmd') -WindowStyle Hidden
  Wait-Port 8081 150 '前端(dev)' | Out-Null
} else {
  Write-Host "  启动页面（$webPort，托管 dist，/health 与 /prod-api 转到 $backendPort）…"
  # pythonw 没有控制台，必须把 stdout/stderr 重定向到文件；
  # 否则 sys.stderr 为 None，http.server 的 log_message 抛错 -> 连接被直接断开（页面打不开）。
  New-Item -ItemType Directory -Force -Path (Join-Path $root 'logs') | Out-Null
  Start-Process -FilePath (Join-Path $root 'runtime\python\pythonw.exe') `
    -ArgumentList (Join-Path $root 'tools\serve-dist.py'), '--port', "$webPort", '--backend', "http://127.0.0.1:$backendPort" `
    -WorkingDirectory $root -WindowStyle Hidden `
    -RedirectStandardOutput (Join-Path $root 'logs\web.out.log') `
    -RedirectStandardError (Join-Path $root 'logs\web.err.log')
  Wait-Port $webPort 30 '页面' | Out-Null
}

Write-Host ''
Write-Host ("访问地址： http://localhost:" + $webPort) -ForegroundColor Yellow
if (-not $SkipSidecar -and $env:LVHENG_OCR_PORT) { Write-Host ("OCR 侧车： http://127.0.0.1:" + $env:LVHENG_OCR_PORT + "/health") -ForegroundColor DarkGray }
Write-Host ("停止服务： 双击 " + (Join-Path $root '停止律衡.cmd'))
if (-not $NoBrowser) { Start-Process ("http://localhost:" + $webPort) }
