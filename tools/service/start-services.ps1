# LVHENG start services (run as Administrator) - only start Stopped services, skip healthy APP
$ErrorActionPreference = 'Continue'
$id = [Security.Principal.WindowsIdentity]::GetCurrent()
$pr = New-Object Security.Principal.WindowsPrincipal($id)
if (-not $pr.IsInRole([Security.Principal.WindowsBuiltInRole]::Administrator)) {
  Write-Host 'Need Administrator. Right-click the cmd -> Run as administrator.' -ForegroundColor Red
  exit 1
}

. (Join-Path $PSScriptRoot 'repair-backend-bind.ps1')
$appXml = Join-Path $PSScriptRoot 'LVHENG_APP.xml'
if (-not (Repair-LvhengAppXml -Path $appXml)) { exit 1 }

Write-Host '== check current status =='
$appBackend = Get-NetTCPConnection -LocalPort 18080 -State Listen -ErrorAction SilentlyContinue
if ($appBackend) {
  Write-Host '  [OK] backend 127.0.0.1:18080 already listening (APP healthy, skip restart)'
} else {
  Write-Host '  18080 not listening, will restart LVHENG_APP below'
  $app = Get-Service -Name 'LVHENG_APP' -ErrorAction SilentlyContinue
  if ($app -and $app.Status -eq 'Running') {
    Stop-Service -Name 'LVHENG_APP' -Force -ErrorAction SilentlyContinue
    Start-Sleep -Seconds 4
    Write-Host '  LVHENG_APP stopped (will restart)'
  }
}

Write-Host '== start Stopped services =='
foreach ($s in @('LVHENG_MYSQL','LVHENG_APP','LVHENG_WEB')) {
  $svc = Get-Service -Name $s -ErrorAction SilentlyContinue
  if (-not $svc) { Write-Host ('  [!!] ' + $s + ' not found') -ForegroundColor Red; continue }
  if ($svc.Status -eq 'Running') { Write-Host ('  [OK] ' + $s + ' already running'); continue }
  try {
    Start-Service -Name $s -ErrorAction Stop
    Write-Host ('  [OK] ' + $s + ' started') -ForegroundColor Green
  } catch {
    Write-Host ('  [!!] ' + $s + ' start failed: ' + $_.Exception.Message) -ForegroundColor Red
  }
  Start-Sleep -Seconds 2
}

Start-Sleep -Seconds 8
Write-Host ''
Write-Host '== Final status =='
Get-Service -Name LVHENG_MYSQL,LVHENG_APP,LVHENG_WEB,LVHENG_REDIS -ErrorAction SilentlyContinue | ForEach-Object { Write-Host ('  ' + $_.Name + ' : ' + $_.Status) }
Write-Host ''
Write-Host '== Port check =='
$root = Split-Path -Parent (Split-Path -Parent $PSScriptRoot)
$mysqlPort = Get-LvhengMysqlPort $root
$redisPort = Get-LvhengRedisPort $root
foreach ($p in @($mysqlPort,$redisPort,18080,8080)) {
  $c = Get-NetTCPConnection -LocalPort $p -State Listen -ErrorAction SilentlyContinue
  $label = if ($p -eq 18080) { 'backend' } elseif ($p -eq 8080) { 'page' } else { '' }
  Write-Host ('  port ' + $p + ' ' + $label + ' : ' + $(if ($c) { 'LISTENING' } else { 'not listening' }))
}
Write-Host ''
Write-Host 'Then open http://localhost:8080  （页面和 /health；首次登录若仍是初始密码，必须先修改）'
Write-Host 'Page and /health: http://localhost:8080  (change the stock admin password on first login)'
