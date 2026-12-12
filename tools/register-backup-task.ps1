# 律衡 注册每日备份计划任务（每日 02:00 跑 backup.ps1，SYSTEM 账户）
# 需右键管理员运行
$ROOT = Split-Path -Parent $PSScriptRoot
$backup = Join-Path $ROOT 'tools\backup.ps1'
$pwsh = (Get-Command powershell.exe).Source

$action = New-ScheduledTaskAction -Execute $pwsh -Argument ('-NoProfile -ExecutionPolicy Bypass -File "' + $backup + '"')
$trigger = New-ScheduledTaskTrigger -Daily -At 02:00
$principal = New-ScheduledTaskPrincipal -UserId 'SYSTEM' -LogonType ServiceAccount -RunLevel Highest
$settings = New-ScheduledTaskSettingsSet -StartWhenAvailable -MultipleInstances IgnoreNew

try {
    Register-ScheduledTask -TaskName 'LVHENG_BACKUP' -Action $action -Trigger $trigger -Principal $principal -Settings $settings -Force | Out-Null
    Write-Host "已注册计划任务 LVHENG_BACKUP（每日 02:00 备份）"
} catch {
    Write-Host ("注册失败: " + $_.Exception.Message)
}
