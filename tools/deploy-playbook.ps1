# LawDesk - deploy playbook ruleset (needs Administrator / UAC)
# Stop APP/WEB -> backup old jar + review.js -> copy new jar + review.js -> start APP -> health -> start WEB
$ErrorActionPreference = 'Stop'
$root = Split-Path $PSScriptRoot -Parent
$jar = Join-Path $root 'ruoyi\ruoyi-admin\target\ruoyi-admin.jar'
$newJar = Join-Path $root '_buildtemp\ruoyi-build\ruoyi-admin\target\ruoyi-admin.jar'
$srcJs = Join-Path $root 'ruoyi-ui\public\lvheng\js\review.js'
$dstJs = Join-Path $root 'ruoyi-ui\dist\lvheng\js\review.js'

$identity = [Security.Principal.WindowsIdentity]::GetCurrent()
$principal = New-Object Security.Principal.WindowsPrincipal($identity)
if (-not $principal.IsInRole([Security.Principal.WindowsBuiltInRole]::Administrator)) {
  Write-Host 'Administrator is required. Requesting UAC ...'
  $args = @('-NoProfile', '-ExecutionPolicy', 'Bypass', '-File', ('"' + $PSCommandPath + '"'))
  Start-Process powershell -Verb RunAs -ArgumentList $args
  exit
}

foreach ($f in @($newJar, $srcJs, $dstJs)) {
  if (-not (Test-Path $f)) { throw "Missing file: $f" }
}

$stamp = Get-Date -Format 'yyyyMMdd-HHmmss'
$backup = Join-Path $root ('backup\playbook-' + $stamp)
New-Item -ItemType Directory -Force $backup | Out-Null
Copy-Item $jar (Join-Path $backup 'ruoyi-admin.jar') -Force
Copy-Item $dstJs (Join-Path $backup 'review.js') -Force
Write-Host "Backup: $backup"

Write-Host 'Stopping WEB / APP ...'
Stop-Service LVHENG_WEB -Force -ErrorAction SilentlyContinue
Stop-Service LVHENG_APP -Force -ErrorAction SilentlyContinue
Start-Sleep -Seconds 4

Copy-Item $newJar $jar -Force
Copy-Item $srcJs $dstJs -Force
Write-Host 'New jar and review.js are in place.'

Start-Service LVHENG_APP
Write-Host 'Waiting for backend 8080 ...'
$ok = $false
for ($i = 0; $i -lt 90; $i++) {
  Start-Sleep -Seconds 1
  try {
    $r = Invoke-WebRequest -Uri 'http://127.0.0.1:8080/health' -UseBasicParsing -TimeoutSec 3
    if ($r.StatusCode -eq 200) { $ok = $true; Write-Host ("Backend is up after " + ($i + 1) + "s"); break }
  } catch { }
}
if (-not $ok) { throw 'Backend did not start in 90s. Backup: ' + $backup }

Start-Service LVHENG_WEB
Write-Host 'WEB service started.'
Write-Host 'Check: open Contract Review, a "Ruleset" dropdown appears at top right.'
Write-Host "Rollback: stop APP/WEB, copy $backup\ruoyi-admin.jar back, copy $backup\review.js back, start services."
Read-Host 'Press Enter to close'
