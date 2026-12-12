# 安装收尾：把 __LVHENG_ROOT__ 换成这次的安装目录，并在 %ProgramData%\Lvheng 生成本机密钥。
# 不把密钥写进安装目录，也不打印密钥。由 lvheng.iss 在复制完最后一个文件时调用（AfterInstall）。
# -SkipDatabaseInit 只给本机检查用，安装程序不会传。
# 测试人员可设 LVHENG_TEST_FAIL_AFTER_INIT=1，让新库在 mysqld --initialize 之后立刻失败。正式安装不要设。
param(
  [string]$AppDir = '',
  [string]$StateDir = '',
  [switch]$SkipDatabaseInit,
  [int]$MysqlPort = 0,
  [int]$RedisPort = 0
)

$script:LvRedact = New-Object System.Collections.Generic.List[string]
function Add-LvRedact([string]$Value) {
  if ($Value -and $Value.Length -ge 8 -and -not $script:LvRedact.Contains($Value)) {
    [void]$script:LvRedact.Add($Value)
  }
}
function Hide-LvSecrets([string]$Text) {
  if (-not $Text) { return '' }
  $out = $Text
  foreach ($secret in @($script:LvRedact)) {
    if ($secret) { $out = $out.Replace([string]$secret, '***') }
  }
  return $out
}
function Say([string]$Message) {
  $safe = Hide-LvSecrets $Message
  $line = ((Get-Date).ToString('yyyy-MM-dd HH:mm:ss')) + '  ' + $safe
  Write-Host $safe
  Add-Content -LiteralPath $logPath -Value $line -Encoding UTF8
  if ($durableLog -and ($durableLog -ne $logPath)) {
    try { Add-Content -LiteralPath $durableLog -Value $line -Encoding UTF8 } catch { }
  }
}

function Read-LvText([string]$Path) {
  $bytes = [IO.File]::ReadAllBytes($Path)
  $utf8 = New-Object Text.UTF8Encoding $false
  if ($bytes.Length -ge 3 -and $bytes[0] -eq 0xEF -and $bytes[1] -eq 0xBB -and $bytes[2] -eq 0xBF) {
    return $utf8.GetString($bytes, 3, $bytes.Length - 3)
  }
  return $utf8.GetString($bytes)
}

function Write-LvUtf8Bom([string]$Path, [string]$Text) {
  $enc = New-Object Text.UTF8Encoding $true
  [IO.File]::WriteAllText($Path, $Text, $enc)
}

function ConvertTo-LvXml([string]$Value) {
  $s = $Value
  $s = $s.Replace('&', '&amp;')
  $s = $s.Replace('<', '&lt;')
  $s = $s.Replace('>', '&gt;')
  $s = $s.Replace('"', '&quot;')
  return $s
}

function Get-LvPathEncoding([string]$Text) {
  $nonAscii = $false
  foreach ($ch in $Text.ToCharArray()) {
    if ([int]$ch -gt 127) { $nonAscii = $true; break }
  }
  $fb = New-Object Text.EncoderExceptionFallback
  $db = New-Object Text.DecoderExceptionFallback
  if (-not $nonAscii) { return [Text.Encoding]::GetEncoding('us-ascii', $fb, $db) }
  try { return [Text.Encoding]::GetEncoding(936, $fb, $db) } catch { }
  $provider = [Type]::GetType('System.Text.CodePagesEncodingProvider, System.Text.Encoding.CodePages')
  if ($provider) {
    $instance = $provider.GetProperty('Instance').GetValue($null)
    [Text.Encoding]::RegisterProvider($instance)
    return [Text.Encoding]::GetEncoding(936, $fb, $db)
  }
  throw '中文安装路径必须用 GBK 写入 my.ini。这台机器没有代码页 936，MySQL 会读错 datadir。'
}

function Write-LvIni([string]$Path, [string]$Text) {
  $norm = $Text.Replace("`r`n", "`n").Replace("`n", "`r`n")
  $enc = Get-LvPathEncoding $norm
  [IO.File]::WriteAllBytes($Path, $enc.GetBytes($norm))
}

function New-LvHex([int]$Bytes) {
  $buf = New-Object byte[] $Bytes
  $rng = [Security.Cryptography.RandomNumberGenerator]::Create()
  try { $rng.GetBytes($buf) } finally { $rng.Dispose() }
  ($buf | ForEach-Object { $_.ToString('x2') }) -join ''
}

function Read-LvMap([string]$Path) {
  $map = @{}
  if (-not (Test-Path -LiteralPath $Path)) { return $map }
  foreach ($line in (Get-Content -LiteralPath $Path -Encoding UTF8)) {
    $t = $line.Trim()
    if ($t -eq '' -or $t.StartsWith('#')) { continue }
    if ($t -match '^([A-Za-z0-9_]+)\s*=\s*(.*)$') { $map[$Matches[1]] = $Matches[2].Trim().Trim('"') }
  }
  return $map
}

function Protect-LvFile([string]$Path) {
  try { & icacls $Path /inheritance:r /grant:r '*S-1-5-18:(R,W)' '*S-1-5-32-544:(R,W)' | Out-Null } catch { }
}

function Test-LvLocalPort([int]$Port) {
  $client = New-Object Net.Sockets.TcpClient
  try {
    $iar = $client.BeginConnect('127.0.0.1', $Port, $null, $null)
    $ok = $iar.AsyncWaitHandle.WaitOne(400)
    if (-not $ok) { return $false }
    $client.EndConnect($iar)
    return $true
  } catch { return $false } finally { $client.Close() }
}

function Update-LvhengServiceXml([string]$Root) {
  $xmlRoot = ConvertTo-LvXml $Root
  $names = @(
    'tools\service\LVHENG_APP.xml',
    'tools\service\LVHENG_WEB.xml',
    'tools\service\LVHENG_APP.xml.example',
    'tools\service\LVHENG_WEB.xml.example'
  )
  $n = 0
  foreach ($rel in $names) {
    $path = Join-Path $Root $rel
    if (-not (Test-Path -LiteralPath $path)) { continue }
    $text = Read-LvText $path
    if ($text.IndexOf('__LVHENG_ROOT__') -lt 0) { continue }
    $text = $text.Replace('__LVHENG_ROOT__', $xmlRoot)
    Write-LvUtf8Bom $path $text
    $n++
  }
  return $n
}

function Find-LvFreePort {
  param([int]$Preferred, [int]$ScanFrom, [int]$ScanTo, [bool]$Explicit)
  if ($Preferred -lt 1 -or $Preferred -gt 65535) { throw "端口不合法：$Preferred" }
  if (-not (Test-LvLocalPort $Preferred)) { return $Preferred }
  if ($Explicit) { throw "指定端口 $Preferred 已被占用。没有改用别的端口，也没有初始化数据库。" }
  for ($p = $ScanFrom; $p -le $ScanTo; $p++) {
    if ($p -eq $Preferred) { continue }
    if (-not (Test-LvLocalPort $p)) { return $p }
  }
  throw "端口 $Preferred 已被占用，并且 $ScanFrom-$ScanTo 里没有空闲端口。"
}

function Read-LvExistingPort([string]$Path) {
  if (-not (Test-Path -LiteralPath $Path)) { return 0 }
  $text = [Text.Encoding]::ASCII.GetString([IO.File]::ReadAllBytes($Path))
  foreach ($line in ($text -split "`n")) {
    $t = $line.Trim()
    if ($t -match '^port(?:\s*=\s*|\s+)(\d+)\s*$') { return [int]$Matches[1] }
  }
  return 0
}

function Resolve-LvConfiguredPort {
  param(
    [int]$ConfiguredPort,
    [int]$RequestedPort,
    [bool]$Explicit,
    [bool]$RequestedBusy,
    [string]$Name
  )
  if ($ConfiguredPort -le 0) { throw "$Name 已有数据，但配置里没有端口。没有改文件，也没有连接数据库。" }
  if (-not $Explicit -or $RequestedPort -eq $ConfiguredPort) { return $ConfiguredPort }
  if ($RequestedPort -lt 1 -or $RequestedPort -gt 65535) { throw "$Name 端口不合法：$RequestedPort" }
  if ($RequestedBusy) {
    throw "指定的 $Name 端口 $RequestedPort 已被占用。已有安装仍使用 $ConfiguredPort，没有改配置，也没有去连接这个端口。"
  }
  return $RequestedPort
}

function Backup-LvConfigFiles([string[]]$Paths) {
  $saved = New-Object System.Collections.Generic.List[string]
  foreach ($path in @($Paths)) {
    if (-not $path -or -not (Test-Path -LiteralPath $path)) { continue }
    $bak = $path + '.lvheng-bak'
    Copy-Item -LiteralPath $path -Destination $bak -Force
    try { & icacls $bak /inheritance:r /grant:r '*S-1-5-18:(R,W)' '*S-1-5-32-544:(R,W)' | Out-Null } catch { }
    $saved.Add($path)
  }
  return @($saved)
}

function Restore-LvConfigFiles([string[]]$Paths) {
  foreach ($path in @($Paths)) {
    if (-not $path) { continue }
    $bak = $path + '.lvheng-bak'
    if (Test-Path -LiteralPath $bak) {
      Copy-Item -LiteralPath $bak -Destination $path -Force
      Remove-Item -LiteralPath $bak -Force -ErrorAction SilentlyContinue
    }
  }
}

function Set-LvPortLine([string]$Path, [string]$Key, [int]$Value) {
  $lines = @()
  if (Test-Path -LiteralPath $Path) {
    $lines = @(Get-Content -LiteralPath $Path -Encoding ASCII | Where-Object { $_ -notmatch ('^' + [regex]::Escape($Key) + '=') })
  }
  $lines += ($Key + '=' + $Value)
  Set-Content -LiteralPath $Path -Value $lines -Encoding ASCII
}

function Clear-LvConfigBackups([string[]]$Paths) {
  foreach ($path in @($Paths)) {
    if (-not $path) { continue }
    $bak = $path + '.lvheng-bak'
    if (Test-Path -LiteralPath $bak) { Remove-Item -LiteralPath $bak -Force -ErrorAction SilentlyContinue }
  }
}

function Test-LvPathUnderRoot([string]$ImagePath, [string]$Root) {
  if (-not $ImagePath -or -not $Root) { return $false }
  try {
    $app = [IO.Path]::GetFullPath($Root.TrimEnd('\', '/'))
    $img = [IO.Path]::GetFullPath($ImagePath.Trim())
  } catch { return $false }
  $prefix = $app.TrimEnd('\') + '\'
  return $img.StartsWith($prefix, [StringComparison]::OrdinalIgnoreCase)
}

function Get-LvMysqlListenerPath([int]$Port) {
  $result = @{ Known = $false; Path = '' }
  try {
    $conn = @(Get-NetTCPConnection -LocalPort $Port -State Listen -ErrorAction Stop | Select-Object -First 1)
    if ($conn.Count -ge 1 -and $conn[0].OwningProcess) {
      $proc = Get-CimInstance Win32_Process -Filter ("ProcessId=" + [int]$conn[0].OwningProcess) -ErrorAction Stop
      $result.Known = $true
      $result.Path = [string]$proc.ExecutablePath
      return $result
    }
  } catch { }
  $pidFound = 0
  try {
    $lines = @(& netstat.exe -ano -p tcp 2>$null)
    foreach ($line in $lines) {
      if ($line -match '^\s*TCP\s+\S+:(\d+)\s+\S+\s+\S+\s+(\d+)\s*$') {
        $state = $line.ToUpperInvariant()
        if ($state.Contains('LISTENING') -or $state.Contains('侦听')) {
          if ([int]$Matches[1] -eq $Port) { $pidFound = [int]$Matches[2]; break }
        }
      }
    }
    if ($pidFound -gt 0) {
      $proc = Get-CimInstance Win32_Process -Filter ("ProcessId=" + $pidFound) -ErrorAction Stop
      $result.Known = $true
      $result.Path = [string]$proc.ExecutablePath
    }
  } catch { }
  return $result
}

function Write-LvhengRuntimeConfig([string]$Root, [int]$MysqlListen, [int]$RedisListen) {
  $slash = $Root.Replace('\', '/')
  $mysqlIni = @"
[mysqld]
basedir=$slash/mysql
datadir=$slash/mysql/data
port=$MysqlListen
bind-address=127.0.0.1
mysqlx=0
character-set-server=utf8mb4
collation-server=utf8mb4_general_ci
max_connections=200

[client]
port=$MysqlListen
default-character-set=utf8mb4
"@
  Write-LvIni (Join-Path $Root 'mysql\my.ini') $mysqlIni
  $redisConf = @"
bind 127.0.0.1
port $RedisListen
protected-mode yes
dir $slash/redis
logfile $slash/logs/redis-service.log
loglevel notice
appendonly no
save ""
databases 16
"@
  Write-LvIni (Join-Path $Root 'redis\redis-service.conf') $redisConf
}

function Write-LvhengSecretFiles([string]$Dir, [string]$RootPassword, [string]$AppPassword, [hashtable]$Extra, [int]$MysqlListen, [int]$RedisListen) {
  $secretPath = Join-Path $Dir 'secrets.env'
  $lines = @(
    '# Generated at install time. Do not commit.',
    ('LVHENG_DB_PASSWORD=' + $AppPassword),
    ('LVHENG_TOKEN_SECRET=' + $Extra['LVHENG_TOKEN_SECRET']),
    ('LVHENG_DRUID_PASSWORD=' + $Extra['LVHENG_DRUID_PASSWORD']),
    ('LVHENG_LICENSE_SECRET=' + $Extra['LVHENG_LICENSE_SECRET']),
    ('LVHENG_MYSQL_PORT=' + $MysqlListen),
    ('LVHENG_REDIS_PORT=' + $RedisListen)
  )
  if ($Extra['HUOSHAN_API_KEY']) { $lines += ('HUOSHAN_API_KEY=' + $Extra['HUOSHAN_API_KEY']) }
  Set-Content -LiteralPath $secretPath -Value $lines -Encoding ASCII
  Protect-LvFile $secretPath
  $dbIni = @(
    '# Generated at install time. Do not commit.',
    'root_auth=password',
    ('root_password=' + $RootPassword),
    'app_user=lvheng',
    ('app_password=' + $AppPassword),
    'db_name=lvheng',
    ('mysql_port=' + $MysqlListen),
    ('redis_port=' + $RedisListen)
  )
  $dbPath = Join-Path $Dir 'db.ini'
  Set-Content -LiteralPath $dbPath -Value $dbIni -Encoding ASCII
  Protect-LvFile $dbPath
  $rootCnf = @('[client]', 'user=root', ('password=' + $RootPassword), 'protocol=tcp', 'host=127.0.0.1', ('port=' + $MysqlListen))
  $rootPath = Join-Path $Dir 'mysql-root.cnf'
  Set-Content -LiteralPath $rootPath -Value $rootCnf -Encoding ASCII
  Protect-LvFile $rootPath
  $appCnf = @('[client]', 'user=lvheng', ('password=' + $AppPassword), 'protocol=tcp', 'host=127.0.0.1', ('port=' + $MysqlListen))
  $appPath = Join-Path $Dir 'mysql-app.cnf'
  Set-Content -LiteralPath $appPath -Value $appCnf -Encoding ASCII
  Protect-LvFile $appPath
}

function Invoke-LvMysqlSql([string]$MysqlExe, [string]$Sql, [int]$ListenPort) {
  $sqlFile = Join-Path $StateDir 'mysql-bootstrap.sql'
  $outFile = Join-Path $StateDir 'mysql-bootstrap.out'
  $errFile = Join-Path $StateDir 'mysql-bootstrap.err'
  $empty = Join-Path $StateDir 'mysql-empty.cnf'
  Set-Content -LiteralPath $empty -Value @('[client]', 'user=root', 'protocol=tcp', 'host=127.0.0.1', ('port=' + $ListenPort), 'connect-timeout=10') -Encoding ASCII
  [IO.File]::WriteAllText($sqlFile, $Sql)
  try {
    $p = Start-Process -FilePath $MysqlExe -ArgumentList @("--defaults-extra-file=$empty", '--batch') -Wait -PassThru -NoNewWindow -RedirectStandardInput $sqlFile -RedirectStandardOutput $outFile -RedirectStandardError $errFile
    if ($p.ExitCode -ne 0) { throw '设置 MySQL 口令失败。没有把口令写进日志。' }
  } finally {
    Remove-Item -LiteralPath $sqlFile, $outFile, $errFile, $empty -Force -ErrorAction SilentlyContinue
  }
}

function Initialize-LvhengMysqlData([string]$Root, [string]$RootPassword, [string]$AppPassword, [int]$ListenPort) {
  $mysqld = Join-Path $Root 'mysql\bin\mysqld.exe'
  $mysql = Join-Path $Root 'mysql\bin\mysql.exe'
  $ini = Join-Path $Root 'mysql\my.ini'
  $dataMarker = Join-Path $Root 'mysql\data\mysql'
  if (Test-Path -LiteralPath $dataMarker) { return 'existing' }
  if (Test-LvLocalPort $ListenPort) { throw "端口 $ListenPort 已被占用。已停止初始化，没有改密钥文件，也没有动本机现有的 MySQL。" }
  Say ("正在初始化 MySQL 数据目录（127.0.0.1:" + $ListenPort + "，空库，不含业务数据）…")
  $initOut = Join-Path $logDir 'mysql-init.out.log'
  $initErr = Join-Path $logDir 'mysql-init.err.log'
  $init = Start-Process -FilePath $mysqld -ArgumentList @("--defaults-file=$ini", '--initialize-insecure', '--console') -Wait -PassThru -NoNewWindow -RedirectStandardOutput $initOut -RedirectStandardError $initErr
  if (Test-Path -LiteralPath (Join-Path $Root 'mysql\data\mysql')) {
    Set-Content -LiteralPath (Join-Path $Root 'mysql\data\.lvheng-incomplete') -Value 'incomplete' -Encoding ASCII
  }
  if ($init.ExitCode -ne 0) { throw 'mysqld --initialize-insecure 失败，见 logs\mysql-init.err.log' }
  if ($env:LVHENG_TEST_FAIL_AFTER_INIT -eq '1') {
    Say 'LVHENG_TEST_FAIL_AFTER_INIT=1：数据目录已创建，按测试要求在这里失败。这不是正式安装开关。'
    throw '测试钩子 LVHENG_TEST_FAIL_AFTER_INIT：mysqld --initialize 之后强制失败'
  }
  $proc = Start-Process -FilePath $mysqld -ArgumentList @("--defaults-file=$ini", '--skip-grant-tables') -PassThru -WindowStyle Hidden
  try {
    $up = $false
    for ($i = 0; $i -lt 60; $i++) {
      if (Test-LvLocalPort $ListenPort) { $up = $true; break }
      Start-Sleep -Seconds 1
    }
    if (-not $up) { throw "初始化后的 MySQL 没有在 127.0.0.1:$ListenPort 监听" }
    $sql = @'
FLUSH PRIVILEGES;
ALTER USER 'root'@'localhost' IDENTIFIED BY '__ROOT__';
CREATE USER IF NOT EXISTS 'root'@'127.0.0.1' IDENTIFIED BY '__ROOT__';
ALTER USER 'root'@'127.0.0.1' IDENTIFIED BY '__ROOT__';
GRANT ALL PRIVILEGES ON *.* TO 'root'@'127.0.0.1' WITH GRANT OPTION;
CREATE DATABASE IF NOT EXISTS `lvheng` CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci;
CREATE USER IF NOT EXISTS 'lvheng'@'localhost' IDENTIFIED BY '__APP__';
CREATE USER IF NOT EXISTS 'lvheng'@'127.0.0.1' IDENTIFIED BY '__APP__';
ALTER USER 'lvheng'@'localhost' IDENTIFIED BY '__APP__';
ALTER USER 'lvheng'@'127.0.0.1' IDENTIFIED BY '__APP__';
GRANT ALL PRIVILEGES ON `lvheng`.* TO 'lvheng'@'localhost';
GRANT ALL PRIVILEGES ON `lvheng`.* TO 'lvheng'@'127.0.0.1';
FLUSH PRIVILEGES;
SHUTDOWN;
'@
    $sql = $sql.Replace('__ROOT__', $RootPassword).Replace('__APP__', $AppPassword)
    Invoke-LvMysqlSql $mysql $sql $ListenPort
    $deadline = (Get-Date).AddSeconds(40)
    while ((Get-Date) -lt $deadline) {
      if ($proc.HasExited) { break }
      Start-Sleep -Seconds 1
    }
  } finally {
    if ($proc -and -not $proc.HasExited) { Stop-Process -Id $proc.Id -Force -ErrorAction SilentlyContinue }
  }
  Set-Content -LiteralPath (Join-Path $Root 'mysql\data\.lvheng-incomplete') -Value 'incomplete' -Encoding ASCII
  return 'created'
}

function Move-LvIncompleteMysqlData([string]$Root) {
  $marker = Join-Path $Root 'mysql\data\.lvheng-incomplete'
  $sys = Join-Path $Root 'mysql\data\mysql'
  if (-not (Test-Path -LiteralPath $marker) -or -not (Test-Path -LiteralPath $sys)) { return }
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
  Move-Item -LiteralPath (Join-Path $Root 'mysql\data') -Destination $dest
  Say ("上次未完成的 mysql\data 已挪到 " + $dest + " （没有删除）")
}

if ($MyInvocation.InvocationName -ne '.') {

$ErrorActionPreference = 'Stop'
if (-not $AppDir) { Write-Host 'need -AppDir'; exit 1 }
$AppDir = [IO.Path]::GetFullPath($AppDir.TrimEnd('\', '/'))
if (-not $StateDir) {
  if ($env:LVHENG_STATE_DIR) { $StateDir = $env:LVHENG_STATE_DIR }
  elseif ($env:ProgramData) { $StateDir = Join-Path $env:ProgramData 'Lvheng' }
  else { throw '找不到 ProgramData，无法生成本机密钥。' }
}
$StateDir = [IO.Path]::GetFullPath($StateDir)
$logDir = Join-Path $AppDir 'logs'
New-Item -ItemType Directory -Force -Path $logDir | Out-Null
New-Item -ItemType Directory -Force -Path $StateDir | Out-Null
$logPath = Join-Path $logDir 'finalize-install.log'
$durableLog = $null
if ($env:ProgramData) {
  $durableDir = Join-Path $env:ProgramData 'Lvheng\logs'
  try {
    New-Item -ItemType Directory -Force -Path $durableDir | Out-Null
    $durableLog = Join-Path $durableDir 'finalize-install.log'
  } catch { $durableLog = $null }
}

Move-LvIncompleteMysqlData $AppDir
Say ('安装目录 ' + $AppDir)
$required = @(
  'jdk\bin\java.exe',
  'runtime\python\python.exe',
  'runtime\python\pythonw.exe',
  'mysql\bin\mysqld.exe',
  'mysql\bin\mysql.exe',
  'redis\redis-server.exe',
  'downloads\WinSW-x64.exe',
  'ruoyi\ruoyi-admin\target\ruoyi-admin.jar',
  'tools\serve-dist.py'
)
foreach ($rel in $required) {
  $p = Join-Path $AppDir $rel
  if (-not (Test-Path -LiteralPath $p)) { Say ('!! 缺少 ' + $p); exit 1 }
}

$changed = Update-LvhengServiceXml $AppDir
Say ('已按安装目录改写 ' + $changed + ' 个服务配置')

$secretPath = Join-Path $StateDir 'secrets.env'
$dbPath = Join-Path $StateDir 'db.ini'
$rootCnf = Join-Path $StateDir 'mysql-root.cnf'
$appCnf = Join-Path $StateDir 'mysql-app.cnf'
$haveSecrets = (Test-Path -LiteralPath $secretPath) -and (Test-Path -LiteralPath $dbPath)
$dataExists = Test-Path -LiteralPath (Join-Path $AppDir 'mysql\data\mysql')
$mysqlExplicit = $MysqlPort -gt 0
if (-not $mysqlExplicit -and $env:LVHENG_MYSQL_PORT) { $MysqlPort = [int]$env:LVHENG_MYSQL_PORT; $mysqlExplicit = $true }
$redisExplicit = $RedisPort -gt 0
if (-not $redisExplicit -and $env:LVHENG_REDIS_PORT) { $RedisPort = [int]$env:LVHENG_REDIS_PORT; $redisExplicit = $true }

$rootPw = ''
$appPw = ''
$extra = @{
  LVHENG_TOKEN_SECRET = ''
  LVHENG_DRUID_PASSWORD = ''
  LVHENG_LICENSE_SECRET = ''
  HUOSHAN_API_KEY = ''
}
if ($haveSecrets) {
  $sec = Read-LvMap $secretPath
  $db = Read-LvMap $dbPath
  $appPw = $sec['LVHENG_DB_PASSWORD']
  if ($db['app_password']) { $appPw = $db['app_password'] }
  $rootPw = $db['root_password']
  $extra['LVHENG_TOKEN_SECRET'] = $sec['LVHENG_TOKEN_SECRET']
  $extra['LVHENG_DRUID_PASSWORD'] = $sec['LVHENG_DRUID_PASSWORD']
  $extra['LVHENG_LICENSE_SECRET'] = $sec['LVHENG_LICENSE_SECRET']
  $extra['HUOSHAN_API_KEY'] = $sec['HUOSHAN_API_KEY']
  if (-not $appPw -or -not $rootPw) { Say '!! 已有密钥文件不完整，没有覆盖它们'; exit 1 }
  Say ('沿用已有密钥，不重新生成：' + $StateDir)
} elseif ($dataExists -and -not $SkipDatabaseInit) {
  Say '!! mysql\data 已有数据，但没有 %ProgramData%\Lvheng 密钥。不会另造一套对不上的口令。'
  Say '   请恢复原来的 secrets.env / db.ini，或在空数据目录上重新安装。'
  exit 1
} else {
  $appPw = New-LvHex 24
  $rootPw = New-LvHex 24
  $extra['LVHENG_TOKEN_SECRET'] = New-LvHex 32
  $extra['LVHENG_DRUID_PASSWORD'] = New-LvHex 24
  $extra['LVHENG_LICENSE_SECRET'] = New-LvHex 32
  if ($env:HUOSHAN_API_KEY) { $extra['HUOSHAN_API_KEY'] = $env:HUOSHAN_API_KEY }
}
foreach ($secret in @($appPw, $rootPw, $extra['LVHENG_TOKEN_SECRET'], $extra['LVHENG_DRUID_PASSWORD'], $extra['LVHENG_LICENSE_SECRET'], $extra['HUOSHAN_API_KEY'])) {
  Add-LvRedact $secret
}

$mysqlChanged = $false
$redisChanged = $false
try {
  if ($dataExists) {
    $configuredMysql = Read-LvExistingPort (Join-Path $AppDir 'mysql\my.ini')
    $mysqlBusy = $false
    if ($mysqlExplicit -and $MysqlPort -ne $configuredMysql) { $mysqlBusy = Test-LvLocalPort $MysqlPort }
    $chosenMysql = Resolve-LvConfiguredPort -ConfiguredPort $configuredMysql -RequestedPort $MysqlPort -Explicit $mysqlExplicit -RequestedBusy $mysqlBusy -Name 'MySQL'
    $mysqlChanged = ($chosenMysql -ne $configuredMysql)
    $MysqlPort = $chosenMysql
    $configuredRedis = Read-LvExistingPort (Join-Path $AppDir 'redis\redis-service.conf')
    $redisBusy = $false
    if ($redisExplicit -and $RedisPort -ne $configuredRedis) { $redisBusy = Test-LvLocalPort $RedisPort }
    $chosenRedis = Resolve-LvConfiguredPort -ConfiguredPort $configuredRedis -RequestedPort $RedisPort -Explicit $redisExplicit -RequestedBusy $redisBusy -Name 'Redis'
    $redisChanged = ($chosenRedis -ne $configuredRedis)
    $RedisPort = $chosenRedis
  } else {
    if ($MysqlPort -le 0) { $MysqlPort = 3306 }
    $picked = Find-LvFreePort -Preferred $MysqlPort -ScanFrom 3307 -ScanTo 3399 -Explicit $mysqlExplicit
    if ($picked -ne $MysqlPort) { Say ("MySQL 端口 " + $MysqlPort + " 已被占用，改用 " + $picked) }
    $MysqlPort = $picked
    $mysqlChanged = $true
    $redisKept = Read-LvExistingPort (Join-Path $AppDir 'redis\redis-service.conf')
    if ($redisKept -gt 0 -and -not $redisExplicit) { $RedisPort = $redisKept }
    else {
      if ($RedisPort -le 0) { $RedisPort = 6379 }
      $pickedRedis = Find-LvFreePort -Preferred $RedisPort -ScanFrom 6380 -ScanTo 6479 -Explicit $redisExplicit
      if ($pickedRedis -ne $RedisPort) { Say ("Redis 端口 " + $RedisPort + " 已被占用，改用 " + $pickedRedis) }
      $RedisPort = $pickedRedis
    }
    $redisChanged = $true
  }
} catch {
  Say ('!! ' + $_.Exception.Message)
  exit 1
}

$script:BackupPaths = New-Object System.Collections.Generic.List[string]
function Add-LvBackup([string[]]$Paths) {
  foreach ($saved in @(Backup-LvConfigFiles $Paths)) {
    if ($saved) { [void]$script:BackupPaths.Add([string]$saved) }
  }
}
try {
  if (-not $dataExists) {
    Write-LvhengRuntimeConfig $AppDir $MysqlPort $RedisPort
    Say ("已写入 mysql\my.ini（端口 " + $MysqlPort + "）和 redis\redis-service.conf（端口 " + $RedisPort + "）")
  } elseif ($mysqlChanged -or $redisChanged) {
    Add-LvBackup @((Join-Path $AppDir 'mysql\my.ini'), (Join-Path $AppDir 'redis\redis-service.conf'))
    Write-LvhengRuntimeConfig $AppDir $MysqlPort $RedisPort
    Say ("已改端口并写入配置。MySQL " + $MysqlPort + "，Redis " + $RedisPort + "。失败会改回去。")
  } else {
    Say ("沿用已有端口。MySQL " + $MysqlPort + "，Redis " + $RedisPort + "。没有改 my.ini、redis 配置和密钥。")
  }
  if (-not $SkipDatabaseInit) {
    $mode = Initialize-LvhengMysqlData $AppDir $rootPw $appPw $MysqlPort
    if ($mode -eq 'created') { Say 'MySQL 空库已初始化，口令已写入数据目录（值不打印）' }
    else { Say 'MySQL 数据目录已存在，没有重新初始化' }
  }
} catch {
  if ($script:BackupPaths.Count -gt 0) {
    Restore-LvConfigFiles @($script:BackupPaths)
    Say '已把改过的配置恢复成失败前的内容。密钥文件没有保留这次的修改。'
  }
  Say ('!! ' + $_.Exception.Message)
  exit 1
}

function Invoke-LvhengSqlManifest([string]$Root, [string]$State, [int]$ListenPort, [bool]$AllowUnprovenListener) {
  $lib = Join-Path $Root 'tools\deploy\windows\lib.ps1'
  if (-not (Test-Path -LiteralPath $lib)) { throw '缺少 tools\deploy\windows\lib.ps1，无法导入 SQL' }
  $mysqld = Join-Path $Root 'mysql\bin\mysqld.exe'
  $ini = Join-Path $Root 'mysql\my.ini'
  $started = $null
  if (-not (Test-LvLocalPort $ListenPort)) {
    $started = Start-Process -FilePath $mysqld -ArgumentList @("--defaults-file=$ini") -PassThru -WindowStyle Hidden
    $up = $false
    for ($i = 0; $i -lt 60; $i++) {
      if (Test-LvLocalPort $ListenPort) { $up = $true; break }
      Start-Sleep -Seconds 1
    }
    if (-not $up) { throw "MySQL 没有在 127.0.0.1:$ListenPort 监听，SQL 没有导入" }
  } else {
    $listener = Get-LvMysqlListenerPath $ListenPort
    $ours = $listener.Known -and (Test-LvPathUnderRoot $listener.Path $Root)
    if (-not $ours -and -not ($AllowUnprovenListener -and -not $listener.Known)) {
      throw "端口 $ListenPort 上的 MySQL 不在本安装目录里。没有用本安装的口令去连接，也没有改密钥文件。"
    }
  }
  try {
    . $lib
    $script:Tool = 'finalize'
    $script:Repo = $Root
    $script:State = $State
    $script:SecretsFile = Join-Path $State 'secrets.env'
    $script:RootCnf = Join-Path $State 'mysql-root.cnf'
    $script:AppCnf = Join-Path $State 'mysql-app.cnf'
    $script:Manifest = Join-Path $Root 'tools\deploy\sql-manifest.txt'
    $script:Mysql = Join-Path $Root 'mysql\bin\mysql.exe'
    $script:MysqlPort = $ListenPort
    $ErrorActionPreference = 'Stop'
    Initialize-LvState
    $code = @(Apply-LvSql '')[-1]
    if ([string]$code -ne '0') { throw '导入 sql-manifest.txt 失败' }
    Say 'SQL 清单已导入（已记录过的文件会跳过）'
    # 阶段 1~3 的 V1__01~09 故意不写进 sql-manifest.txt：
    # lib.ps1 的 Apply-LvSql 对「已有库但没有迁移历史」会直接 baseline（只记账不执行），
    # 那会让 V1 永远不生效。这里显式跑 tools\migrate-v1.ps1（自带 checksum 账本、幂等）。
    $migrate = Join-Path $Root 'tools\migrate-v1.ps1'
    if (Test-Path -LiteralPath $migrate) {
      $logDir = Join-Path $Root 'logs'
      if (-not (Test-Path -LiteralPath $logDir)) { New-Item -ItemType Directory -Force -Path $logDir | Out-Null }
      $migOut = Join-Path $logDir 'migrate-v1.out.log'
      $migErr = Join-Path $logDir 'migrate-v1.err.log'
      $psExe = Join-Path $env:SystemRoot 'System32\WindowsPowerShell\v1.0\powershell.exe'
      $migProc = Start-Process -FilePath $psExe -ArgumentList @('-NoProfile', '-ExecutionPolicy', 'Bypass', '-File', $migrate, '-Root', $Root) -Wait -PassThru -NoNewWindow -RedirectStandardOutput $migOut -RedirectStandardError $migErr
      if ($migProc.ExitCode -ne 0) { throw "V1 迁移失败（exit $($migProc.ExitCode)），日志：$migErr" }
      Say 'V1 迁移已应用（案件主表 / 证据链 / 口径库 / 四菜单）'
    }
  } finally {
    if ($started) {
      $prevEa = $ErrorActionPreference
      $ErrorActionPreference = 'Continue'
      try {
        $admin = Join-Path $Root 'mysql\bin\mysqladmin.exe'
        $cnf = Join-Path $State 'mysql-root.cnf'
        if ((Test-Path -LiteralPath $admin) -and (Test-Path -LiteralPath $cnf)) {
          $sinkOut = Join-Path $State 'mysql-shutdown.out'
          $sinkErr = Join-Path $State 'mysql-shutdown.err'
          try {
            Start-Process -FilePath $admin -ArgumentList @("--defaults-extra-file=$cnf", '--connect-timeout=10', 'shutdown') -Wait -PassThru -WindowStyle Hidden -RedirectStandardOutput $sinkOut -RedirectStandardError $sinkErr | Out-Null
          } catch { }
          Remove-Item -LiteralPath $sinkOut, $sinkErr -Force -ErrorAction SilentlyContinue
          Start-Sleep -Seconds 2
        }
      } catch { }
      try {
        if ($started -and -not $started.HasExited) {
          Stop-Process -Id $started.Id -Force -ErrorAction SilentlyContinue
        }
      } catch { }
      $ErrorActionPreference = $prevEa
    }
  }
}

try {
  if (-not $SkipDatabaseInit) {
    $allowUnproven = $dataExists -and -not $mysqlChanged
    Invoke-LvhengSqlManifest $AppDir $StateDir $MysqlPort $allowUnproven
  }
  if (-not $haveSecrets) {
    Write-LvhengSecretFiles $StateDir $rootPw $appPw $extra $MysqlPort $RedisPort
    Say ('已生成本机密钥：' + $secretPath + ' 和 db.ini（值不打印，不要提交）')
  } elseif (-not $SkipDatabaseInit) {
    $portFiles = @(
      @{ Path = $secretPath; Key = 'LVHENG_MYSQL_PORT'; Value = $MysqlPort },
      @{ Path = $secretPath; Key = 'LVHENG_REDIS_PORT'; Value = $RedisPort },
      @{ Path = $dbPath; Key = 'mysql_port'; Value = $MysqlPort },
      @{ Path = $dbPath; Key = 'redis_port'; Value = $RedisPort }
    )
    if (Test-Path -LiteralPath $rootCnf) { $portFiles += ,@{ Path = $rootCnf; Key = 'port'; Value = $MysqlPort } }
    if (Test-Path -LiteralPath $appCnf) { $portFiles += ,@{ Path = $appCnf; Key = 'port'; Value = $MysqlPort } }
    $needWrite = $false
    foreach ($item in $portFiles) {
      $current = Read-LvMap $item.Path
      if ([string]$current[$item.Key] -ne [string]$item.Value) { $needWrite = $true }
    }
    if ($needWrite) {
      Add-LvBackup @($portFiles | ForEach-Object { $_.Path } | Select-Object -Unique)
      foreach ($item in $portFiles) { Set-LvPortLine $item.Path $item.Key ([int]$item.Value) }
      Say '端口已经写进密钥文件。这一步只在导入成功之后执行。'
    }
  }
  if (-not $SkipDatabaseInit) {
    $doneMarker = Join-Path $AppDir 'mysql\data\.lvheng-incomplete'
    if (Test-Path -LiteralPath $doneMarker) { Remove-Item -LiteralPath $doneMarker -Force }
  }
  Clear-LvConfigBackups @($script:BackupPaths)
  Say ("收尾完成。MySQL " + $MysqlPort + "，Redis " + $RedisPort + "。页面端口 8080，后端 127.0.0.1:18080。")
  exit 0
} catch {
  if ($script:BackupPaths.Count -gt 0) {
    Restore-LvConfigFiles @($script:BackupPaths)
    Say '已把改过的配置恢复成失败前的内容。密钥文件没有保留这次的修改。'
  }
  Say ('!! ' + $_.Exception.Message)
  exit 1
}
}
