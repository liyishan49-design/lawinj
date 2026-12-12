# 律衡 LawDesk · 卸载全部 Windows 服务（回到手工启动方式）
# 必须管理员权限。不删除数据，只卸载服务。
param([switch]$KeepData)

$ErrorActionPreference = 'Continue'
if ($env:LVHENG_ROOT) { $root = $env:LVHENG_ROOT }
else { $root = Split-Path -Parent (Split-Path -Parent $PSScriptRoot) }
$svcDir = Join-Path $root 'tools\service'
$mysql  = Join-Path $root 'mysql'
$redis  = Join-Path $root 'redis'

$id = [Security.Principal.WindowsIdentity]::GetCurrent()
$pr = New-Object Security.Principal.WindowsPrincipal($id)
if (-not $pr.IsInRole([Security.Principal.WindowsBuiltInRole]::Administrator)) {
  Write-Host '!! 需要管理员权限：右键 tools\service\卸载服务-右键以管理员运行.cmd → 以管理员身份运行' -ForegroundColor Red
  exit 1
}

Write-Host '== 律衡服务卸载' -ForegroundColor Cyan
foreach ($n in @('LVHENG_WEB', 'LVHENG_APP', 'LVHENG_REDIS', 'LVHENG_MYSQL')) {
  $s = Get-Service -Name $n -ErrorAction SilentlyContinue
  if (-not $s) { Write-Host ("  -- " + $n + " 未安装"); continue }
  Write-Host ("  停止并卸载 " + $n)
  if ($s.Status -ne 'Stopped') { Stop-Service -Name $n -Force -ErrorAction SilentlyContinue; Start-Sleep -Seconds 2 }
  if ($n -eq 'LVHENG_MYSQL') { & (Join-Path $mysql 'bin\mysqld.exe') --remove $n | Out-Null }
  elseif ($n -eq 'LVHENG_REDIS') { & (Join-Path $redis 'redis-server.exe') --service-uninstall --service-name $n | Out-Null }
  else {
    $exe = Join-Path $svcDir ($n + '.exe')
    if (Test-Path $exe) { & $exe uninstall | Out-Null }
    & sc.exe delete $n | Out-Null
  }
  Start-Sleep -Milliseconds 800
}
Write-Host ''
Write-Host ("已卸载服务。数据库、日志和本机密钥都还在，避免误删案件数据。") -ForegroundColor Green
Write-Host ("  " + (Join-Path $root 'mysql\data'))
Write-Host ("  " + (Join-Path $root 'logs'))
$stateKept = if ($env:ProgramData) { Join-Path $env:ProgramData 'Lvheng' } else { '%ProgramData%\Lvheng' }
Write-Host ("  " + $stateKept)
Write-Host "彻底删除见 tools\installer\BUILD.md 。" 
Write-Host ("以后手工启动：双击 " + (Join-Path $root '启动律衡.cmd')) -ForegroundColor Green
