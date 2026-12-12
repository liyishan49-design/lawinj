# 律衡 · 停止全部服务（需要管理员权限）
# 用法：powershell -NoProfile -ExecutionPolicy Bypass -File stop-services.ps1 [-NoPause]
param([switch]$NoPause)
$ErrorActionPreference = 'SilentlyContinue'
$names = @('LVHENG_WEB', 'LVHENG_APP', 'lvheng_redis', 'LVHENG_MYSQL')
foreach ($n in $names) {
  $svc = Get-Service -Name $n -ErrorAction SilentlyContinue
  if (-not $svc) { Write-Host ("跳过 {0}：未安装" -f $n) -ForegroundColor DarkGray; continue }
  if ($svc.Status -eq 'Stopped') { Write-Host ("已停止 {0}" -f $n) -ForegroundColor DarkGray; continue }
  Stop-Service -Name $n -Force -ErrorAction SilentlyContinue
  $svc.WaitForStatus('Stopped', [TimeSpan]::FromSeconds(40))
  $now = (Get-Service -Name $n).Status
  Write-Host ("{0} -> {1}" -f $n, $now) -ForegroundColor Green
}
Write-Host ""
Write-Host "端口检查（应为空）：" -ForegroundColor Cyan
$busy = Get-NetTCPConnection -State Listen | Where-Object { $_.LocalPort -in 3306, 6379, 8080, 8081 }
if ($busy) { $busy | Select-Object LocalPort, OwningProcess | Format-Table -AutoSize } else { Write-Host "3306 / 6379 / 8080 / 8081 全部已释放" -ForegroundColor Green }
Write-Host ""
if (-not $NoPause) { Read-Host "按回车关闭本窗口" }
