# Back up, apply migrations, swap the jar, and roll back if /health fails.
#   powershell -NoProfile -ExecutionPolicy Bypass -File tools\deploy\windows\upgrade.ps1 -Yes
param(
  [switch]$Yes,
  [string]$Jar = '',
  [string]$Dist = '',
  [string]$ExtraSql = '',
  [string]$StateDir = '',
  [int]$HealthTimeout = 0
)
$script:Tool = 'upgrade'
. "$PSScriptRoot\lib.ps1"
if ($StateDir) { $script:State = $StateDir; $script:SecretsFile = Join-Path $script:State 'secrets.env'; $script:RootCnf = Join-Path $script:State 'mysql-root.cnf'; $script:AppCnf = Join-Path $script:State 'mysql-app.cnf' }
if ($HealthTimeout) { $script:HealthTimeout = $HealthTimeout }
Assert-LvYes $Yes.IsPresent
Initialize-LvState
$script:Mysql = Find-LvMysql
if (-not $script:Mysql) { Exit-Lv 3 'mysql client missing' }
$script:MysqlDump = Join-Path (Split-Path -Parent $script:Mysql) 'mysqldump.exe'
if (-not (Test-LvHealth)) {
  Write-LvLog 'ERROR refusing to upgrade because /health is not ok'
  Write-LvLog 'FIX run doctor.ps1, or rollback.ps1 -Yes'
  Exit-Lv 7 'unhealthy before upgrade'
}
$stamp = Get-Date -Format 'yyyyMMdd-HHmmss'
$backup = Join-Path $script:State ("backups\lvheng-" + $stamp + ".sql")
$rel = Join-Path $script:State ("releases\" + $stamp)
New-Item -ItemType Directory -Force -Path $rel | Out-Null
Ensure-LvSecrets
if ([string](@(Backup-LvDatabase $backup)[-1]) -ne '0') { Exit-Lv 8 'backup failed; upgrade not started' }
$live = Join-Path $script:State 'app\ruoyi-admin.jar'
if (-not (Test-Path -LiteralPath $live)) { Exit-Lv 2 'no runtime jar; run deploy.ps1 -Yes first' }
Copy-Item -LiteralPath $live -Destination (Join-Path $rel 'ruoyi-admin.jar') -Force
$distDir = Join-Path $script:State 'app\dist'
if (Test-Path -LiteralPath $distDir) {
  Compress-Archive -Path $distDir -DestinationPath (Join-Path $rel 'dist.zip') -Force
}
$manifest = @{ created = (Get-Date).ToString('s'); db_backup = $backup; jar = (Join-Path $rel 'ruoyi-admin.jar'); dist = (Join-Path $rel 'dist.zip'); release_dir = $rel } | ConvertTo-Json
Set-Content -LiteralPath (Join-Path $script:State 'rollback\manifest.json') -Value $manifest -Encoding UTF8
function Undo-Upgrade([string]$Why) {
  Write-LvLog "UPGRADE failed ($Why); rolling back"
  $rb = @(Invoke-LvRollback)[-1]
  if ([string]$rb -eq '0') { Exit-Lv 10 'upgrade failed; rollback succeeded' }
  Exit-Lv 11 'upgrade failed; rollback failed'
}
Get-CimInstance Win32_Process -ErrorAction SilentlyContinue | Where-Object { $_.CommandLine -and ($_.CommandLine -like '*ruoyi-admin.jar*' -or $_.CommandLine -like '*serve-dist.py*') } | ForEach-Object { Stop-Process -Id $_.ProcessId -Force -ErrorAction SilentlyContinue }
Start-Sleep -Seconds 2
$code = @(Apply-LvSql $ExtraSql)[-1]
if ([string]$code -ne '0') { Undo-Upgrade 'migration failed' }
$newJar = $Jar
if (-not $newJar) { $newJar = Join-Path $script:Repo 'ruoyi\ruoyi-admin\target\ruoyi-admin.jar' }
if (Test-Path -LiteralPath $newJar) { Copy-Item -LiteralPath $newJar -Destination $live -Force }
if ($Dist -and (Test-Path -LiteralPath (Join-Path $Dist 'index.html'))) { Copy-LvRuntime $live $Dist }
$start = @(Start-LvProcesses)[-1]
if ([string]$start -ne '0') { Undo-Upgrade 'process failed to start' }
if (-not (Test-LvHealth)) { Undo-Upgrade 'health check failed' }
Write-LvLog 'UPGRADE ok'
Exit-Lv 0 'upgraded'
