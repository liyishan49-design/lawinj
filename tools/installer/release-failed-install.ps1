# Fresh-install failure only. Stop processes and LVHENG_* services whose binaries
# are under -AppDir, then park mysql\data if -MoveNewData. Do not call this for a
# directory that already had a finished database: finalize restarts those PIDs.
# powershell -NoProfile -ExecutionPolicy Bypass -File tools\installer\release-failed-install.ps1 -AppDir C:\律衡测试 -MoveNewData
param(
  [string]$AppDir = '',
  [switch]$MoveNewData,
  [switch]$RemoveInstallDir
)

function Test-LvhengPathUnderApp([string]$ImagePath, [string]$Root) {
  if (-not $ImagePath -or -not $Root) { return $false }
  $raw = $ImagePath.Trim()
  if ($raw.StartsWith('"')) {
    $end = $raw.IndexOf('"', 1)
    if ($end -gt 1) { $raw = $raw.Substring(1, $end - 1) }
  } elseif ($raw -match '^(\S+\.exe)\b') {
    $raw = $Matches[1]
  }
  $app = ''
  $img = ''
  try {
    $app = [IO.Path]::GetFullPath($Root.TrimEnd('\', '/'))
    $img = [IO.Path]::GetFullPath($raw)
  } catch { return $false }
  $prefix = $app.TrimEnd('\') + '\'
  return $img.StartsWith($prefix, [StringComparison]::OrdinalIgnoreCase)
}

function Get-LvhengExeFromCommandLine([string]$CommandLine) {
  if (-not $CommandLine) { return '' }
  $t = $CommandLine.Trim()
  if ($t.StartsWith('"')) {
    $end = $t.IndexOf('"', 1)
    if ($end -gt 1) { return $t.Substring(1, $end - 1) }
  }
  $space = $t.IndexOf(' ')
  if ($space -gt 0) { return $t.Substring(0, $space) }
  return $t
}

function Test-LvFreshLeftoverRelative([string]$RelativePath) {
  $rel = ([string]$RelativePath).TrimStart('\', '/').Replace('/', '\')
  if ($rel -match '^(?i)logs(\\|$)') { return $true }
  if ($rel -match '^(?i)mysql\\my\.ini$') { return $true }
  if ($rel -match '^(?i)redis\\redis-service\.conf$') { return $true }
  return $false
}

function Remove-LvGeneratedLeftovers([string]$Root) {
  $logs = Join-Path $Root 'logs'
  if (Test-Path -LiteralPath $logs) {
    Remove-Item -LiteralPath $logs -Recurse -Force -ErrorAction SilentlyContinue
  }
  foreach ($rel in @('mysql\my.ini', 'redis\redis-service.conf')) {
    $path = Join-Path $Root $rel
    if (Test-Path -LiteralPath $path) { Remove-Item -LiteralPath $path -Force -ErrorAction SilentlyContinue }
  }
}

function Remove-LvAbandonedInstallDir([string]$Root) {
  if (-not $Root -or -not (Test-Path -LiteralPath $Root)) { return }
  $rootFull = [IO.Path]::GetFullPath($Root.TrimEnd('\', '/'))
  $sys = Join-Path $rootFull 'mysql\data\mysql'
  $marker = Join-Path $rootFull 'mysql\data\.lvheng-incomplete'
  if ((Test-Path -LiteralPath $sys) -and -not (Test-Path -LiteralPath $marker)) {
    Write-Host ('留下 ' + $rootFull + ' ：里面有已完成的数据库')
    return
  }
  if (Test-Path -LiteralPath $sys) {
    Write-Host ('留下 ' + $rootFull + ' ：未完成的 mysql\data 还在，没有删除')
    Remove-LvGeneratedLeftovers $rootFull
    return
  }
  $files = @(Get-ChildItem -LiteralPath $rootFull -Recurse -Force -File -ErrorAction SilentlyContinue)
  foreach ($file in $files) {
    $rel = $file.FullName.Substring($rootFull.Length)
    if (-not (Test-LvFreshLeftoverRelative $rel)) {
      Write-Host ('留下 ' + $rootFull + ' ：还有本次安装程序没创建的文件')
      Remove-LvGeneratedLeftovers $rootFull
      return
    }
  }
  Remove-Item -LiteralPath $rootFull -Recurse -Force -ErrorAction SilentlyContinue
  if (Test-Path -LiteralPath $rootFull) {
    Write-Host ('没能删掉失败的新安装目录 ' + $rootFull)
  } else {
    Write-Host ('已删除失败的新安装目录 ' + $rootFull)
  }
}

if ($MyInvocation.InvocationName -ne '.') {
$ErrorActionPreference = 'Stop'
if (-not $AppDir) { Write-Host 'need -AppDir'; exit 1 }
$AppDir = [IO.Path]::GetFullPath($AppDir.TrimEnd('\', '/'))
$names = @('LVHENG_MYSQL', 'LVHENG_REDIS', 'LVHENG_APP', 'LVHENG_WEB')

function Stop-LvPid([int]$ProcessId) {
  $proc = Get-Process -Id $ProcessId -ErrorAction SilentlyContinue
  if (-not $proc) { return }
  Write-Host ("停止本目录进程 pid " + $ProcessId + " " + $proc.ProcessName)
  Stop-Process -Id $ProcessId -Force -ErrorAction SilentlyContinue
  $deadline = (Get-Date).AddSeconds(20)
  while ((Get-Date) -lt $deadline) {
    if (-not (Get-Process -Id $ProcessId -ErrorAction SilentlyContinue)) { return }
    Start-Sleep -Milliseconds 300
  }
  Stop-Process -Id $ProcessId -Force -ErrorAction SilentlyContinue
  Start-Sleep -Seconds 1
}

function Remove-LvServiceUnderApp([string]$Name) {
  $svc = Get-CimInstance Win32_Service -Filter ("Name='" + $Name + "'") -ErrorAction SilentlyContinue
  if (-not $svc) { return }
  if (-not (Test-LvhengPathUnderApp $svc.PathName $AppDir)) {
    Write-Host ("不碰其他目录的服务 " + $Name)
    return
  }
  Write-Host ("停止并删除本次安装的服务 " + $Name)
  Stop-Service -Name $Name -Force -ErrorAction SilentlyContinue
  $deadline = (Get-Date).AddSeconds(20)
  while ((Get-Date) -lt $deadline) {
    $cur = Get-Service -Name $Name -ErrorAction SilentlyContinue
    if (-not $cur -or $cur.Status -eq 'Stopped') { break }
    Start-Sleep -Milliseconds 300
  }
  $prev = $ErrorActionPreference
  $ErrorActionPreference = 'Continue'
  & sc.exe delete $Name | Out-Null
  $ErrorActionPreference = $prev
  if ($svc.ProcessId -and $svc.ProcessId -gt 0) { Stop-LvPid ([int]$svc.ProcessId) }
}

function Move-LvNewMysqlData([string]$Root) {
  $data = Join-Path $Root 'mysql\data'
  if (-not (Test-Path -LiteralPath (Join-Path $data 'mysql'))) { return }
  $destRoot = $null
  if ($env:ProgramData) { $destRoot = Join-Path $env:ProgramData 'Lvheng\data-incomplete' }
  if (-not $destRoot) { $destRoot = Join-Path $Root 'mysql\data-incomplete' }
  New-Item -ItemType Directory -Force -Path $destRoot | Out-Null
  $stamp = Get-Date -Format 'yyyyMMdd-HHmmss'
  $dest = Join-Path $destRoot $stamp
  $n = 0
  while (Test-Path -LiteralPath $dest) {
    $n++
    $dest = Join-Path $destRoot ($stamp + '-' + $n)
  }
  Move-Item -LiteralPath $data -Destination $dest
  Write-Host ("已把本次未完成的 mysql\data 挪到 " + $dest + " （没有删除）")
}

if ($RemoveInstallDir) {
  if ($MoveNewData) { Move-LvNewMysqlData $AppDir }
  Remove-LvAbandonedInstallDir $AppDir
  exit 0
}

foreach ($name in $names) { Remove-LvServiceUnderApp $name }
Get-CimInstance Win32_Process | ForEach-Object {
  if (-not (Test-LvhengPathUnderApp $_.ExecutablePath $AppDir)) { return }
  Stop-LvPid ([int]$_.ProcessId)
}
if ($MoveNewData) { Move-LvNewMysqlData $AppDir }
Remove-LvGeneratedLeftovers $AppDir
exit 0
}
