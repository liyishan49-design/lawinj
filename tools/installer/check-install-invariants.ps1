# Locks two installer bugs: comma-vs-plus in @() arrays, and log lines polluting return values.
# powershell -NoProfile -ExecutionPolicy Bypass -File tools\installer\check-install-invariants.ps1
$ErrorActionPreference = 'Stop'
$failed = $false
function Fail([string]$Message) {
  Write-Host ("FAIL " + $Message)
  $script:failed = $true
}

$RootPassword = 'SECRETVALUE'
$AppPassword = 'APPVALUE99'
$MysqlListen = 3306
$bad = @('[client]', 'user=root', 'password=' + $RootPassword, 'protocol=tcp', 'host=127.0.0.1', ('port=' + $MysqlListen))
if (-not ($bad -contains 'password=' -and $bad -contains $RootPassword)) {
  Fail 'expected the unparenthesized array to split password= and the secret'
}
$rootCnf = @('[client]', 'user=root', ('password=' + $RootPassword), 'protocol=tcp', 'host=127.0.0.1', ('port=' + $MysqlListen))
$appCnf = @('[client]', 'user=lvheng', ('password=' + $AppPassword), 'protocol=tcp', 'host=127.0.0.1', ('port=' + $MysqlListen))
if ($rootCnf -contains 'password=' -or $rootCnf -contains $RootPassword) { Fail 'root cnf still splits the password' }
if ($rootCnf -notcontains ('password=' + $RootPassword)) { Fail 'root cnf missing password=SECRETVALUE' }
if ($appCnf -notcontains ('password=' + $AppPassword)) { Fail 'app cnf missing password line' }
$src = Get-Content -LiteralPath (Join-Path $PSScriptRoot 'finalize-install.ps1') -Raw
if ($src -match ', ''password='' \+ \$RootPassword') { Fail 'finalize still has unparenthesized root password concat' }
if ($src -match ', ''password='' \+ \$AppPassword') { Fail 'finalize still has unparenthesized app password concat' }
if ($src -notmatch '\(''password='' \+ \$RootPassword\)') { Fail 'finalize missing parenthesized root password concat' }

$scratch = Join-Path ([IO.Path]::GetTempPath()) ('lvheng-invariant-' + [guid]::NewGuid().ToString('n'))
try {
  $env:LVHENG_STATE_DIR = $scratch
  New-Item -ItemType Directory -Force -Path $env:LVHENG_STATE_DIR | Out-Null
  $script:LvRedact = @($RootPassword)
  . (Join-Path $PSScriptRoot '..\deploy\windows\lib.ps1')
  $ErrorActionPreference = 'Stop'
  function Test-LoggedReturn {
    Write-LvLog 'SKIP example.sql'
    Write-LvLog ('saw ' + $RootPassword)
    return 0
  }
  $code = @(Test-LoggedReturn)
  if ($code.Count -ne 1 -or [string]$code[-1] -ne '0') { Fail ("return value polluted: " + ($code -join ' | ')) }
  if ($code[-1] -ne 0) { Fail 'numeric compare against the return value failed' }

  $iss = Get-Content -LiteralPath (Join-Path $PSScriptRoot 'lvheng.iss') -Raw
  $filesBody = ($iss -split '(?m)^\[Files\]\r?\n', 2)[1]
  $filesBody = ($filesBody -split '(?m)^\[[A-Za-z]')[0]
  $sources = @()
  foreach ($line in ($filesBody -split "`n")) {
    $t = $line.Trim().TrimEnd("`r")
    if ($t.StartsWith('Source:')) { $sources += $t }
  }
  $marked = @($sources | Where-Object { $_ -match 'AfterInstall:\s*RecordFinalizeResult' })
  if ($sources.Count -lt 1) { Fail '[Files] has no Source lines' }
  elseif ($marked.Count -ne 1) { Fail ('RecordFinalizeResult count is ' + $marked.Count) }
  elseif ($sources[-1] -notmatch 'AfterInstall:\s*RecordFinalizeResult') { Fail 'AfterInstall is not on the last Source' }
  elseif ($sources[-1] -notmatch 'install-marker\.txt') { Fail 'last Source is not the dedicated marker file' }
  elseif (@($sources | Where-Object { $_ -match 'release-failed-install\.ps1' }).Count -ne 1) { Fail 'release-failed-install.ps1 is not packaged' }
  if ($iss -match 'Mode snapshot' -or $iss -match 'SnapshotFile') { Fail 'snapshot logic is still in the installer' }
  $fresh = [regex]::Match($iss, '(?s)else\s+begin\s+ReleaseFailedInstall;').Success
  $before = [regex]::Match($iss, '(?s)ReleaseFailedInstall;\s+if HadMysqlData then').Success
  if (-not $fresh -or $before) { Fail 'release script must run only on the fresh-install failure path' }
  if ($iss -match '(?m)^\[UninstallDelete\]') { Fail '[UninstallDelete] would remove logs on a normal uninstall' }
  $branch = [regex]::Match($iss, '(?s)if HadMysqlData then\s+begin(?<keep>.*?)end\s+else\s+begin(?<fresh>.*?)end;')
  if (-not $branch.Success) { Fail 'could not find the fresh-failure branch' }
  elseif ($branch.Groups['keep'].Value -match 'ReleaseFailedInstall|RemoveAbandonedInstallDir') { Fail 'existing install still runs cleanup' }
  elseif ($branch.Groups['fresh'].Value -notmatch 'ReleaseFailedInstall;' -or $branch.Groups['fresh'].Value -notmatch 'RemoveAbandonedInstallDir;') { Fail 'fresh failure does not remove the leftover directory' }

  . (Join-Path $PSScriptRoot 'release-failed-install.ps1')
  if (-not (Test-LvhengPathUnderApp 'C:\律衡测试\mysql\bin\mysqld.exe' 'C:\律衡测试')) { Fail 'path under the install dir was rejected' }
  if (Test-LvhengPathUnderApp 'C:\律衡\mysql\bin\mysqld.exe' 'C:\律衡测试') { Fail 'shorter directory was treated as a prefix' }
  if (Test-LvhengPathUnderApp 'C:\律衡测试2\mysql\bin\mysqld.exe' 'C:\律衡测试') { Fail 'sibling directory was treated as inside' }
  if (Test-LvhengPathUnderApp 'D:\律衡\mysql\bin\mysqld.exe' 'C:\律衡测试') { Fail 'other drive was treated as inside' }
  $exe = Get-LvhengExeFromCommandLine '"D:\律衡\mysql\bin\mysqld.exe" --defaults-file=D:\律衡\mysql\my.ini'
  if ($exe -ne 'D:\律衡\mysql\bin\mysqld.exe') { Fail ('service command line parsed as ' + $exe) }
  if (Test-LvhengPathUnderApp $exe 'C:\律衡测试') { Fail 'production service path matched the test dir' }

  $keepLogs = Join-Path $scratch 'keep-logs'
  New-Item -ItemType Directory -Force -Path (Join-Path $keepLogs 'logs') | Out-Null
  New-Item -ItemType Directory -Force -Path (Join-Path $keepLogs 'mysql\data\mysql') | Out-Null
  Set-Content -LiteralPath (Join-Path $keepLogs 'logs\finalize-install.log') -Value 'log' -Encoding ASCII
  Set-Content -LiteralPath (Join-Path $keepLogs 'notes.txt') -Value 'user' -Encoding ASCII
  Remove-LvAbandonedInstallDir $keepLogs
  if (-not (Test-Path -LiteralPath (Join-Path $keepLogs 'mysql\data\mysql'))) { Fail 'finished database was deleted' }
  if (-not (Test-Path -LiteralPath (Join-Path $keepLogs 'notes.txt'))) { Fail 'unrelated file was deleted with a finished database' }

  $foreign = Join-Path $scratch 'foreign'
  New-Item -ItemType Directory -Force -Path (Join-Path $foreign 'logs') | Out-Null
  New-Item -ItemType Directory -Force -Path (Join-Path $foreign 'mysql') | Out-Null
  Set-Content -LiteralPath (Join-Path $foreign 'logs\finalize-install.log') -Value 'log' -Encoding ASCII
  Set-Content -LiteralPath (Join-Path $foreign 'mysql\my.ini') -Value "port=3307`r`n" -Encoding ASCII
  Set-Content -LiteralPath (Join-Path $foreign 'keep.txt') -Value 'user' -Encoding ASCII
  Remove-LvAbandonedInstallDir $foreign
  if (-not (Test-Path -LiteralPath $foreign)) { Fail 'directory with an unrelated file was removed' }
  if (Test-Path -LiteralPath (Join-Path $foreign 'logs')) { Fail 'logs were left next to an unrelated file' }
  if (Test-Path -LiteralPath (Join-Path $foreign 'mysql\my.ini')) { Fail 'generated my.ini was left next to an unrelated file' }
  if (-not (Test-Path -LiteralPath (Join-Path $foreign 'keep.txt'))) { Fail 'unrelated file was removed' }

  $only = Join-Path $scratch 'only-leftovers'
  New-Item -ItemType Directory -Force -Path (Join-Path $only 'logs') | Out-Null
  New-Item -ItemType Directory -Force -Path (Join-Path $only 'mysql'), (Join-Path $only 'redis') | Out-Null
  Set-Content -LiteralPath (Join-Path $only 'logs\finalize-install.log') -Value 'log' -Encoding ASCII
  Set-Content -LiteralPath (Join-Path $only 'mysql\my.ini') -Value "port=3307`r`n" -Encoding ASCII
  Set-Content -LiteralPath (Join-Path $only 'redis\redis-service.conf') -Value "port 6379`r`n" -Encoding ASCII
  Remove-LvAbandonedInstallDir $only
  if (Test-Path -LiteralPath $only) { Fail 'fresh-failure leftovers were not removed' }

  . (Join-Path $PSScriptRoot 'finalize-install.ps1')
  $keptPort = Resolve-LvConfiguredPort -ConfiguredPort 3307 -RequestedPort 3306 -Explicit $false -RequestedBusy $true -Name 'MySQL'
  if ($keptPort -ne 3307) { Fail 'existing MySQL port did not win' }
  $samePort = Resolve-LvConfiguredPort -ConfiguredPort 3307 -RequestedPort 3307 -Explicit $true -RequestedBusy $true -Name 'MySQL'
  if ($samePort -ne 3307) { Fail 'the port already in my.ini was treated as a busy override' }
  $rejected = $false
  try { Resolve-LvConfiguredPort -ConfiguredPort 3307 -RequestedPort 3306 -Explicit $true -RequestedBusy $true -Name 'MySQL' } catch { $rejected = $true }
  if (-not $rejected) { Fail 'a busy explicit port was accepted' }
  $freePort = Resolve-LvConfiguredPort -ConfiguredPort 3307 -RequestedPort 3399 -Explicit $true -RequestedBusy $false -Name 'MySQL'
  if ($freePort -ne 3399) { Fail 'a free explicit port was rejected' }
  $missing = $false
  try { Resolve-LvConfiguredPort -ConfiguredPort 0 -RequestedPort 3306 -Explicit $true -RequestedBusy $false -Name 'MySQL' } catch { $missing = $true }
  if (-not $missing) { Fail 'missing configured port fell through' }

  $sample = Join-Path $scratch 'sample.ini'
  Set-Content -LiteralPath $sample -Value "port=3307`r`n" -Encoding ASCII
  $saved = @(Backup-LvConfigFiles @($sample))
  Set-Content -LiteralPath $sample -Value "port=3399`r`n" -Encoding ASCII
  Restore-LvConfigFiles $saved
  $restored = [IO.File]::ReadAllText($sample)
  if ($restored -notmatch '3307') { Fail 'config backup was not restored' }
  if (Test-Path -LiteralPath ($sample + '.lvheng-bak')) { Fail 'config backup file was left behind' }

  $fin = Get-Content -LiteralPath (Join-Path $PSScriptRoot 'finalize-install.ps1') -Raw
  if ($fin -notmatch 'LVHENG_TEST_FAIL_AFTER_INIT') { Fail 'test hook is missing' }
  if ($fin -notmatch 'mysqld --initialize 之后强制失败') { Fail 'test hook does not fail after initialize' }
  $sqlAt = $fin.IndexOf('Invoke-LvhengSqlManifest $AppDir')
  $secretAt = $fin.LastIndexOf('Write-LvhengSecretFiles $StateDir')
  $portAt = $fin.LastIndexOf('Set-LvPortLine $item.Path')
  if ($sqlAt -lt 0 -or $secretAt -lt $sqlAt -or $portAt -lt $sqlAt) { Fail 'secrets are written before SQL import succeeds' }
  if ($fin -notmatch "'--connect-timeout=10'") { Fail 'finalize mysql client has no connect timeout' }
  if ($fin -match '--connect-timeout=\d+.*--defaults-') { Fail 'finalize puts connect-timeout before a defaults option' }

  $lib = Get-Content -LiteralPath (Join-Path $PSScriptRoot '..\deploy\windows\lib.ps1') -Raw
  . (Join-Path $PSScriptRoot '..\deploy\windows\lib.ps1')
  $withTimeout = @(Get-LvMysqlClientArgs @('--batch', '-e', 'SELECT 1'))
  if ($withTimeout[0] -ne '--connect-timeout=10') { Fail 'mysql client args did not add a connect timeout' }
  $ordered = @(Get-LvMysqlClientArgs @('--defaults-extra-file=C:\client.cnf', '--batch', '-e', 'SELECT 1'))
  if ($ordered[0] -ne '--defaults-extra-file=C:\client.cnf') { Fail 'defaults-extra-file is not the first mysql argument' }
  if ($ordered[1] -ne '--connect-timeout=10') { Fail 'connect-timeout does not follow defaults-extra-file' }
  $reordered = @(Get-LvMysqlClientArgs @('--connect-timeout=10', '--defaults-extra-file=C:\client.cnf', '--batch'))
  if ($reordered[0] -ne '--defaults-extra-file=C:\client.cnf' -or $reordered[1] -ne '--connect-timeout=10') { Fail 'a leading connect-timeout stayed ahead of defaults-extra-file' }
  $once = @(Get-LvMysqlClientArgs @('--connect-timeout=10', '--batch'))
  if (@($once | Where-Object { $_ -eq '--connect-timeout=10' }).Count -ne 1) { Fail 'connect timeout was added twice' }
  $dump = @(Get-LvMysqlClientArgs -SkipConnectTimeout -ArgumentList @('--defaults-extra-file=C:\client.cnf', '--no-data'))
  if ($dump[0] -ne '--defaults-extra-file=C:\client.cnf') { Fail 'mysqldump defaults-extra-file is not first' }
  if (@($dump | Where-Object { $_ -like '--connect-timeout*' }).Count -ne 0) { Fail 'mysqldump was given connect-timeout, which MySQL 8.0 rejects' }
  $toolsRoot = Split-Path -Parent $PSScriptRoot
  Get-ChildItem -LiteralPath $toolsRoot -Recurse -File | Where-Object { $_.Extension -in '.ps1', '.sh' } | ForEach-Object {
    if ($_.FullName -match '[\\/]staging[\\/]' -or $_.Name -eq 'check-install-invariants.ps1') { return }
    foreach ($line in (Get-Content -LiteralPath $_.FullName)) {
      if ($line -match '--connect-timeout=\d+.*--defaults-') { Fail ('defaults option is not first: ' + $_.Name + ': ' + $line.Trim()) }
      if ($line -match 'mysqldump|MYSQLDUMP' -and $line -match '--connect-timeout') { Fail ('mysqldump cannot take connect-timeout: ' + $_.Name + ': ' + $line.Trim()) }
    }
  }
  $code = ($iss -split '(?m)^\[Code\]\r?\n', 2)[1]
  $i = 0
  while ($i -lt $code.Length) {
    $ch = $code[$i]
    if ($ch -eq "'") {
      $i++
      while ($i -lt $code.Length -and $code[$i] -ne "'") { $i++ }
      $i++
      continue
    }
    if ($ch -eq '/' -and ($i + 1) -lt $code.Length -and $code[$i + 1] -eq '/') {
      while ($i -lt $code.Length -and $code[$i] -ne "`n") { $i++ }
      continue
    }
    if ($ch -eq '{') {
      $i++
      while ($i -lt $code.Length -and $code[$i] -ne '}') {
        if ($code[$i] -eq '{') { Fail 'Inno brace comment contains another brace'; break }
        $i++
      }
    }
    $i++
  }
  foreach ($line in ($lib -split "`n")) {
    if ($line -match '&\s+\$script:Mysql\b' -and $line -notmatch 'Get-LvMysqlClientArgs' -and $line -notmatch '@ArgumentList' -and $line -notmatch '@mysqlArgs') {
      Fail ('mysql client call has no connect timeout: ' + $line.Trim())
    }
  }
} finally {
  Remove-Item -LiteralPath $scratch -Recurse -Force -ErrorAction SilentlyContinue
  Remove-Item Env:LVHENG_STATE_DIR -ErrorAction SilentlyContinue
}

if (Test-Path -LiteralPath (Join-Path $PSScriptRoot 'not-a-log-dir')) { Fail 'not-a-log-dir was left behind' }
if ($script:failed) { exit 1 }
Write-Host 'OK array precedence, log return value, failure cleanup, and port handling'
exit 0
