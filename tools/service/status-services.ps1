# 律衡 LawDesk · 服务体检（不需要管理员）
# 检查四个服务的状态、四个端口、后端与前端是否真的能响应。
$ErrorActionPreference = 'Continue'
. (Join-Path $PSScriptRoot 'repair-backend-bind.ps1')
$rootForPorts = Split-Path -Parent (Split-Path -Parent $PSScriptRoot)
$mysqlPort = Get-LvhengMysqlPort $rootForPorts
$redisPort = Get-LvhengRedisPort $rootForPorts
Write-Host '== 律衡服务体检 ==' -ForegroundColor Cyan

foreach ($n in @('LVHENG_MYSQL', 'LVHENG_REDIS', 'LVHENG_APP', 'LVHENG_WEB')) {
  $s = Get-Service -Name $n -ErrorAction SilentlyContinue
  if ($s) {
    $c = if ($s.Status -eq 'Running') { 'Green' } else { 'Red' }
    Write-Host ("  " + $n.PadRight(14) + $s.Status.ToString().PadRight(10) + $s.StartType) -ForegroundColor $c
  } else {
    Write-Host ("  " + $n.PadRight(14) + "未安装（当前为手工启动模式）") -ForegroundColor DarkGray
  }
}

Write-Host ''
Write-Host '== 端口' -ForegroundColor Cyan
foreach ($p in @($mysqlPort, $redisPort, 18080, 8080)) {
  $c = Get-NetTCPConnection -LocalPort $p -State Listen -ErrorAction SilentlyContinue
  if ($c) {
    $proc = (Get-Process -Id ($c[0].OwningProcess) -ErrorAction SilentlyContinue)
    Write-Host ("  :" + $p + "  监听中  " + $proc.ProcessName + " (pid " + $c[0].OwningProcess + ")") -ForegroundColor Green
  } else {
    Write-Host ("  :" + $p + "  未监听") -ForegroundColor Red
  }
}

Write-Host ''
Write-Host '== 接口' -ForegroundColor Cyan
foreach ($u in @('http://127.0.0.1:18080/health', 'http://127.0.0.1:8080/health', 'http://127.0.0.1:8080/')) {
  try {
    $r = Invoke-WebRequest -Uri $u -UseBasicParsing -TimeoutSec 5
    Write-Host ("  " + $u + "  HTTP " + [int]$r.StatusCode) -ForegroundColor Green
  } catch {
    Write-Host ("  " + $u + "  失败：" + $_.Exception.Message) -ForegroundColor Red
  }
}

Write-Host ''
Write-Host '== 日志位置' -ForegroundColor Cyan
$root = Split-Path -Parent (Split-Path -Parent $PSScriptRoot)
Write-Host ("  " + (Join-Path $root 'logs\LVHENG_APP.out.log') + '   后端')
Write-Host ("  " + (Join-Path $root 'logs\LVHENG_WEB.out.log') + '   网页')
Write-Host ("  " + (Join-Path $root 'logs\redis-service.log') + '   Redis')
Write-Host ("  " + (Join-Path $root 'mysql\data') + '\*.err   MySQL')
