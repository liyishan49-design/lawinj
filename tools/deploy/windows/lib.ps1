# Shared helpers for the Windows 律衡 deploy toolkit. PowerShell 5.1 compatible.
# Secrets stay in %ProgramData%\Lvheng and are never printed.

$ErrorActionPreference = 'Continue'
$script:Tool = 'deploy'
$script:Repo = Split-Path -Parent (Split-Path -Parent (Split-Path -Parent $PSScriptRoot))
$script:Manifest = Join-Path (Split-Path -Parent $PSScriptRoot) 'sql-manifest.txt'
$script:State = if ($env:LVHENG_STATE_DIR) { $env:LVHENG_STATE_DIR } else { Join-Path $env:ProgramData 'Lvheng' }
$script:HttpPort = if ($env:LVHENG_HTTP_PORT) { [int]$env:LVHENG_HTTP_PORT } else { 8080 }
$script:BackendPort = if ($env:LVHENG_BACKEND_PORT) { [int]$env:LVHENG_BACKEND_PORT } else { 18080 }
$script:WebPort = $script:HttpPort
$script:DbName = if ($env:LVHENG_DB_NAME) { $env:LVHENG_DB_NAME } else { 'lvheng' }
$script:DbUser = if ($env:LVHENG_DB_USER) { $env:LVHENG_DB_USER } else { 'lvheng' }
$script:HealthTimeout = if ($env:LVHENG_HEALTH_TIMEOUT) { [int]$env:LVHENG_HEALTH_TIMEOUT } else { 180 }
$script:SecretsFile = Join-Path $script:State 'secrets.env'
$script:RootCnf = Join-Path $script:State 'mysql-root.cnf'
$script:AppCnf = Join-Path $script:State 'mysql-app.cnf'
$script:Mysql = $null
$script:MysqlDump = $null
$script:SqlAppliedNew = $false

function Write-LvLog([string]$Message) {
  $text = [string]$Message
  if ($script:LvRedact) {
    foreach ($secret in @($script:LvRedact)) {
      if ($secret -and ([string]$secret).Length -ge 8) { $text = $text.Replace([string]$secret, '***') }
    }
  }
  $line = '{0} [{1}] {2}' -f (Get-Date -Format 'yyyy-MM-ddTHH:mm:ssK'), $script:Tool, $text
  # Write-Host, not Write-Output: log lines must not become part of a function's return value.
  Write-Host $line
  $dir = Join-Path $script:State 'logs'
  if (Test-Path -LiteralPath $dir) {
    Add-Content -LiteralPath (Join-Path $dir 'deploy.log') -Value $line -Encoding UTF8
  }
}

function Initialize-LvState {
  foreach ($sub in @('logs', 'run', 'backups', 'releases', 'app', 'upload', 'rollback')) {
    New-Item -ItemType Directory -Force -Path (Join-Path $script:State $sub) | Out-Null
  }
  $log = Join-Path $script:State 'logs\deploy.log'
  if (-not (Test-Path -LiteralPath $log)) { New-Item -ItemType File -Path $log | Out-Null }
}

function Exit-Lv([int]$Code, [string]$Detail) {
  $result = 'fail'
  if ($Code -eq 0) { $result = 'ok' }
  elseif ($Code -eq 21) { $result = 'warn' }
  $obj = [ordered]@{
    tool = $script:Tool
    result = $result
    ok = ($Code -eq 0)
    exit = $Code
    detail = $Detail
    http_port = $script:HttpPort
    web_port = $script:HttpPort
    backend_port = $script:BackendPort
    db_name = $script:DbName
    state_dir = $script:State
    secrets_file = $script:SecretsFile
    time = (Get-Date).ToString('yyyy-MM-ddTHH:mm:ssK')
  }
  $json = $obj | ConvertTo-Json -Compress -Depth 4
  try {
    Set-Content -LiteralPath (Join-Path $script:State 'status.json') -Value $json -Encoding UTF8
  } catch { }
  Write-Output ('LVHENG_STATUS=' + $json)
  exit $Code
}

function Assert-LvYes([bool]$Yes) {
  if ($Yes -or $env:LVHENG_YES -eq '1' -or $env:LVHENG_NONINTERACTIVE -eq '1') { return }
  $redirected = $true
  try { $redirected = [Console]::IsInputRedirected } catch { $redirected = $true }
  if (-not $redirected) {
    Write-LvLog 'ERROR refusing to change this machine without -Yes'
    Exit-Lv 1 'pass -Yes or set LVHENG_YES=1'
  }
}

function Test-LvPort([int]$Port) {
  $client = New-Object System.Net.Sockets.TcpClient
  try {
    $iar = $client.BeginConnect('127.0.0.1', $Port, $null, $null)
    $ok = $iar.AsyncWaitHandle.WaitOne(400)
    if (-not $ok) { return $false }
    $client.EndConnect($iar)
    return $true
  } catch {
    return $false
  } finally {
    $client.Close()
  }
}

function Read-LvIniPort([string]$Path, [int]$Default) {
  if (-not $Path -or -not (Test-Path -LiteralPath $Path)) { return $Default }
  $text = [Text.Encoding]::ASCII.GetString([IO.File]::ReadAllBytes($Path))
  foreach ($line in ($text -split "`n")) {
    $t = $line.Trim()
    if ($t -match '^port(?:\s*=\s*|\s+)(\d+)\s*$') { return [int]$Matches[1] }
  }
  return $Default
}

function Get-LvJavaMajor {
  $raw = & java -version 2>&1 | Out-String
  if ($raw -match 'version "(\d+)\.') { return [int]$Matches[1] }
  if ($raw -match 'version "1\.(\d+)') { return [int]$Matches[1] }
  return 0
}

function New-LvHex([int]$Bytes) {
  $buf = New-Object byte[] $Bytes
  $rng = [System.Security.Cryptography.RandomNumberGenerator]::Create()
  $rng.GetBytes($buf)
  ($buf | ForEach-Object { $_.ToString('x2') }) -join ''
}

function Read-LvKey([string]$Name) {
  if (-not (Test-Path -LiteralPath $script:SecretsFile)) { return '' }
  $value = ''
  foreach ($line in (Get-Content -LiteralPath $script:SecretsFile -Encoding UTF8)) {
    if ($line -match ('^' + [regex]::Escape($Name) + '=(.*)$')) { $value = $Matches[1] }
  }
  return $value
}

function Set-LvKey([string]$Name, [string]$Value) {
  $lines = @()
  if (Test-Path -LiteralPath $script:SecretsFile) {
    $lines = @(Get-Content -LiteralPath $script:SecretsFile -Encoding UTF8 | Where-Object { $_ -notmatch ('^' + [regex]::Escape($Name) + '=') })
  }
  $lines += ($Name + '=' + $Value)
  Set-Content -LiteralPath $script:SecretsFile -Value $lines -Encoding ASCII
  Protect-LvFile $script:SecretsFile
}

function Protect-LvFile([string]$Path) {
  try {
    icacls $Path /inheritance:r /grant:r '*S-1-5-18:(R,W)' '*S-1-5-32-544:(R,W)' | Out-Null
  } catch { }
}

function Find-LvMysql {
  $cands = @()
  if ($env:LVHENG_MYSQL) { $cands += $env:LVHENG_MYSQL }
  $cands += (Join-Path $script:Repo 'mysql\bin\mysql.exe')
  $cmd = Get-Command mysql -ErrorAction SilentlyContinue
  if ($cmd) { $cands += $cmd.Source }
  $cands += 'C:\Program Files\MySQL\MySQL Server 8.4\bin\mysql.exe'
  $cands += 'C:\Program Files\MySQL\MySQL Server 8.0\bin\mysql.exe'
  foreach ($p in $cands) {
    if ($p -and (Test-Path -LiteralPath $p)) { return $p }
  }
  return $null
}

function Ensure-LvSecrets {
  if (-not (Test-Path -LiteralPath $script:SecretsFile)) {
    Set-Content -LiteralPath $script:SecretsFile -Value '# Generated by tools/deploy. Do not commit.' -Encoding ASCII
  }
  foreach ($pair in @(@('LVHENG_DB_PASSWORD', 24), @('LVHENG_TOKEN_SECRET', 32), @('LVHENG_DRUID_PASSWORD', 24), @('LVHENG_LICENSE_SECRET', 32))) {
    $name = $pair[0]
    if (-not (Read-LvKey $name)) {
      Set-LvKey $name (New-LvHex $pair[1])
      Write-LvLog ("SECRET generated " + $name + " -> " + $script:SecretsFile)
    } else {
      Write-LvLog ("SECRET kept " + $name)
    }
  }
  if ($env:HUOSHAN_API_KEY -and -not (Read-LvKey 'HUOSHAN_API_KEY')) {
    Set-LvKey 'HUOSHAN_API_KEY' $env:HUOSHAN_API_KEY
    Write-LvLog 'SECRET kept HUOSHAN_API_KEY from the environment (value not logged)'
  }
  $app = Read-LvKey 'LVHENG_DB_PASSWORD'
  $rootPw = ''
  $mysqlPortLine = ''
  $redisPortLine = ''
  $existingIni = Join-Path $script:State 'db.ini'
  if (Test-Path -LiteralPath $existingIni) {
    foreach ($line in (Get-Content -LiteralPath $existingIni -Encoding ASCII)) {
      if ($line -match '^\s*root_password\s*=\s*(.*)$') { $rootPw = $Matches[1].Trim() }
      if ($line -match '^\s*mysql_port\s*=\s*(\d+)\s*$') { $mysqlPortLine = $Matches[1] }
      if ($line -match '^\s*redis_port\s*=\s*(\d+)\s*$') { $redisPortLine = $Matches[1] }
    }
  }
  if ($env:LVHENG_DB_ROOT_PASSWORD) { $rootPw = $env:LVHENG_DB_ROOT_PASSWORD }
  if (-not $mysqlPortLine -and $script:MysqlPort) { $mysqlPortLine = [string]$script:MysqlPort }
  if (-not $redisPortLine -and $script:RedisPort) { $redisPortLine = [string]$script:RedisPort }
  $dbIni = @(
    '# Generated by tools/deploy. Do not commit.',
    'root_auth=password',
    ('root_password=' + $rootPw),
    ('app_user=' + $script:DbUser),
    ('app_password=' + $app),
    ('db_name=' + $script:DbName)
  )
  if ($mysqlPortLine) { $dbIni += ('mysql_port=' + $mysqlPortLine) }
  if ($redisPortLine) { $dbIni += ('redis_port=' + $redisPortLine) }
  Set-Content -LiteralPath (Join-Path $script:State 'db.ini') -Value $dbIni -Encoding ASCII
  Protect-LvFile (Join-Path $script:State 'db.ini')
  $rootLines = @('[client]', 'user=root', 'protocol=tcp', 'host=127.0.0.1')
  if ($mysqlPortLine) { $rootLines += ('port=' + $mysqlPortLine) }
  if ($rootPw) { $rootLines += ('password=' + $rootPw) }
  Set-Content -LiteralPath $script:RootCnf -Value $rootLines -Encoding ASCII
  Protect-LvFile $script:RootCnf
  $appLines = @('[client]', ('user=' + $script:DbUser), ('password=' + $app), 'protocol=tcp', 'host=127.0.0.1')
  if ($mysqlPortLine) { $appLines += ('port=' + $mysqlPortLine) }
  Set-Content -LiteralPath $script:AppCnf -Value $appLines -Encoding ASCII
  Protect-LvFile $script:AppCnf
}

function Get-LvMysqlClientArgs([string[]]$ArgumentList, [switch]$SkipConnectTimeout) {
  # --defaults-extra-file, --defaults-file and --no-defaults must be the first
  # argument. Anything before them is parsed as a client variable.
  # mysqldump 8.0 has no connect-timeout; pass -SkipConnectTimeout for it.
  $defaults = New-Object System.Collections.Generic.List[string]
  $timeout = New-Object System.Collections.Generic.List[string]
  $rest = New-Object System.Collections.Generic.List[string]
  foreach ($item in @($ArgumentList)) {
    $text = [string]$item
    if ($text -like '--defaults-extra-file*' -or $text -like '--defaults-file*' -or $text -like '--no-defaults*') {
      [void]$defaults.Add($text)
    } elseif ($text -like '--connect-timeout*') {
      if (-not $SkipConnectTimeout) { [void]$timeout.Add($text) }
    } else {
      [void]$rest.Add($text)
    }
  }
  if (-not $SkipConnectTimeout -and $timeout.Count -eq 0) { [void]$timeout.Add('--connect-timeout=10') }
  return @($defaults.ToArray()) + @($timeout.ToArray()) + @($rest.ToArray())
}

function Invoke-LvMysqlRoot([string[]]$ArgumentList, [string]$InputFile) {
  $ArgumentList = @(Get-LvMysqlClientArgs $ArgumentList)
  if ($InputFile) {
    $p = Start-Process -FilePath $script:Mysql -ArgumentList $ArgumentList -RedirectStandardInput $InputFile -Wait -PassThru -NoNewWindow
    return $p.ExitCode
  }
  $prev = $ErrorActionPreference
  $ErrorActionPreference = 'Continue'
  try {
    $null = & $script:Mysql @ArgumentList 2>&1
    return $LASTEXITCODE
  } finally {
    $ErrorActionPreference = $prev
  }
}

function Invoke-LvMysqlScalar([string]$Sql) {
  $mysqlArgs = @(Get-LvMysqlClientArgs @("--defaults-extra-file=$($script:RootCnf)", '--batch', '--skip-column-names', '-e', $Sql))
  $out = & $script:Mysql @mysqlArgs 2>$null
  if ($out -is [array]) { return [string]$out[-1] }
  return [string]$out
}

function Ensure-LvDatabase {
  $pw = Read-LvKey 'LVHENG_DB_PASSWORD'
  if (-not $pw) { Write-LvLog 'ERROR LVHENG_DB_PASSWORD empty'; Exit-Lv 4 'empty db password' }
  $esc = $pw.Replace("'", "''")
  $sql = "CREATE DATABASE IF NOT EXISTS ``$($script:DbName)`` CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci; CREATE USER IF NOT EXISTS '$($script:DbUser)'@'localhost' IDENTIFIED BY '$esc'; CREATE USER IF NOT EXISTS '$($script:DbUser)'@'127.0.0.1' IDENTIFIED BY '$esc'; ALTER USER '$($script:DbUser)'@'localhost' IDENTIFIED BY '$esc'; ALTER USER '$($script:DbUser)'@'127.0.0.1' IDENTIFIED BY '$esc'; GRANT ALL PRIVILEGES ON ``$($script:DbName)``.* TO '$($script:DbUser)'@'localhost'; GRANT ALL PRIVILEGES ON ``$($script:DbName)``.* TO '$($script:DbUser)'@'127.0.0.1'; FLUSH PRIVILEGES;"
  $prevEa = $ErrorActionPreference
  $ErrorActionPreference = 'Continue'
  $mysqlArgs = @(Get-LvMysqlClientArgs @("--defaults-extra-file=$($script:RootCnf)", '--batch', '-e', $sql))
  $null = & $script:Mysql @mysqlArgs 2>&1
  $userCode = $LASTEXITCODE
  $ErrorActionPreference = $prevEa
  if ($userCode -ne 0) {
    Write-LvLog 'ERROR could not create the database user. Set LVHENG_DB_ROOT_PASSWORD to the MySQL root password and re-run.'
    Exit-Lv 4 'database user failed'
  }
  $mysqlArgs = @(Get-LvMysqlClientArgs @("--defaults-extra-file=$($script:AppCnf)", '--batch', '-e', 'SELECT 1'))
  & $script:Mysql @mysqlArgs | Out-Null
  if ($LASTEXITCODE -ne 0) {
    Write-LvLog 'ERROR app user cannot log in. Re-run deploy.ps1 -Yes after fixing root access.'
    Exit-Lv 4 'app login failed'
  }
  Write-LvLog ("CHECK ok database " + $script:DbName)
}

function Apply-LvSql([string]$ExtraSql) {
  $create = "CREATE TABLE IF NOT EXISTS lv_schema_migration (filename varchar(255) NOT NULL, checksum char(64) NOT NULL, kind varchar(16) NOT NULL, applied_at datetime NOT NULL, PRIMARY KEY (filename)) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4"
  $prevEa = $ErrorActionPreference
  $ErrorActionPreference = 'Continue'
  $mysqlArgs = @(Get-LvMysqlClientArgs @("--defaults-extra-file=$($script:RootCnf)", '--batch', $script:DbName, '-e', $create))
  $null = & $script:Mysql @mysqlArgs 2>&1
  $createCode = $LASTEXITCODE
  $ErrorActionPreference = $prevEa
  if ($createCode -ne 0) { Write-LvLog 'ERROR cannot create lv_schema_migration'; return 4 }
  $sysUser = Invoke-LvMysqlScalar "SELECT COUNT(*) FROM information_schema.tables WHERE table_schema='$($script:DbName)' AND table_name='sys_user'"
  $mig = Invoke-LvMysqlScalar "SELECT COUNT(*) FROM ``$($script:DbName)``.lv_schema_migration"
  $baseline = ($sysUser -ne '0' -and $mig -eq '0')
  if ($baseline) {
    Write-LvLog 'BASELINE existing database (sys_user present, no migration rows). Destructive files are not executed.'
  }
  $script:SqlAppliedNew = $false
  foreach ($line in (Get-Content -LiteralPath $script:Manifest -Encoding UTF8)) {
    $t = $line.Trim()
    if ($t -eq '' -or $t.StartsWith('#')) { continue }
    $idx = $t.IndexOf(' ')
    if ($idx -lt 1) { continue }
    $kind = $t.Substring(0, $idx)
    $rel = $t.Substring($idx + 1).Trim()
    $path = Join-Path $script:Repo ($rel -replace '/', '\')
    if (-not (Test-Path -LiteralPath $path)) { Write-LvLog "ERROR SQL file missing: $rel"; return 4 }
    $sum = (Get-FileHash -Algorithm SHA256 -Path $path).Hash.ToLower()
    $existing = Invoke-LvMysqlScalar "SELECT checksum FROM ``$($script:DbName)``.lv_schema_migration WHERE filename='$rel'"
    if ($existing) {
      if ($existing -ne $sum) { Write-LvLog "WARN checksum changed for $rel; not re-run" }
      else { Write-LvLog "SKIP $rel" }
      continue
    }
    $run = -not $baseline
    if ($baseline -and $kind -eq 'migrate' -and $env:LVHENG_APPLY_PENDING -eq '1') { $run = $true }
    if (-not $run) {
      $prevEa = $ErrorActionPreference
      $ErrorActionPreference = 'Continue'
      $mysqlArgs = @(Get-LvMysqlClientArgs @("--defaults-extra-file=$($script:RootCnf)", '--batch', $script:DbName, '-e', "INSERT INTO lv_schema_migration (filename, checksum, kind, applied_at) VALUES ('$rel', '$sum', '$kind', NOW())"))
      $null = & $script:Mysql @mysqlArgs 2>&1
      $ErrorActionPreference = $prevEa
      Write-LvLog "BASELINE $rel"
      continue
    }
    Write-LvLog "APPLY $rel"
    $code = Invoke-LvMysqlRoot @("--defaults-extra-file=$($script:RootCnf)", '--default-character-set=utf8mb4', '--max-allowed-packet=67108864', $script:DbName) $path
    if ($code -ne 0) { Write-LvLog "ERROR SQL failed: $rel"; return 4 }
    $prevEa = $ErrorActionPreference
    $ErrorActionPreference = 'Continue'
    $mysqlArgs = @(Get-LvMysqlClientArgs @("--defaults-extra-file=$($script:RootCnf)", '--batch', $script:DbName, '-e', "INSERT INTO lv_schema_migration (filename, checksum, kind, applied_at) VALUES ('$rel', '$sum', '$kind', NOW())"))
    $null = & $script:Mysql @mysqlArgs 2>&1
    $ErrorActionPreference = $prevEa
    $script:SqlAppliedNew = $true
  }
  if ($ExtraSql -and (Test-Path -LiteralPath $ExtraSql)) {
    $base = [IO.Path]::GetFileName($ExtraSql)
    $relx = "extra/$base"
    $sumx = (Get-FileHash -Algorithm SHA256 -Path $ExtraSql).Hash.ToLower()
    $existing = Invoke-LvMysqlScalar "SELECT checksum FROM ``$($script:DbName)``.lv_schema_migration WHERE filename='$relx'"
    if ($existing -eq $sumx) { Write-LvLog "SKIP $relx" }
    else {
      Write-LvLog "APPLY $relx"
      $code = Invoke-LvMysqlRoot @("--defaults-extra-file=$($script:RootCnf)", '--default-character-set=utf8mb4', '--max-allowed-packet=67108864', $script:DbName) $ExtraSql
      if ($code -ne 0) { return 4 }
      $prevEa = $ErrorActionPreference
      $ErrorActionPreference = 'Continue'
      $mysqlArgs = @(Get-LvMysqlClientArgs @("--defaults-extra-file=$($script:RootCnf)", '--batch', $script:DbName, '-e', "INSERT INTO lv_schema_migration (filename, checksum, kind, applied_at) VALUES ('$relx', '$sumx', 'migrate', NOW())"))
      $null = & $script:Mysql @mysqlArgs 2>&1
      $ErrorActionPreference = $prevEa
      $script:SqlAppliedNew = $true
    }
  }
  return 0
}

function Copy-LvRuntime([string]$Jar, [string]$Dist) {
  $dest = Join-Path $script:State 'app\ruoyi-admin.jar'
  Copy-Item -LiteralPath $Jar -Destination $dest -Force
  if ($Dist -and (Test-Path -LiteralPath (Join-Path $Dist 'index.html'))) {
    $out = Join-Path $script:State 'app\dist'
    if (Test-Path -LiteralPath $out) { Remove-Item -LiteralPath $out -Recurse -Force }
    Copy-Item -LiteralPath $Dist -Destination $out -Recurse -Force
  }
}

function Start-LvProcesses {
  $env:LVHENG_SECRETS_FILE = $script:SecretsFile
  $env:LVHENG_LOG_DIR = Join-Path $script:State 'logs'
  $env:LVHENG_HTTP_PORT = [string]$script:HttpPort
  $env:LVHENG_PROFILE = Join-Path $script:State 'upload'
  $env:LOG_PATH = $env:LVHENG_LOG_DIR
  $env:LVHENG_DIST = Join-Path $script:State 'app\dist'
  if (Test-Path -LiteralPath $script:SecretsFile) {
    foreach ($line in (Get-Content -LiteralPath $script:SecretsFile -Encoding UTF8)) {
      if ($line -match '^([A-Za-z0-9_]+)=(.*)$') { Set-Item -Path ("Env:" + $Matches[1]) -Value $Matches[2] }
    }
  }
  $java = $null
  $cmd = Get-Command java -ErrorAction SilentlyContinue
  if ($cmd) { $java = $cmd.Source }
  $portableJava = Join-Path $script:Repo 'jdk\bin\java.exe'
  if (Test-Path -LiteralPath $portableJava) { $java = $portableJava }
  if (-not $java) { Write-LvLog 'ERROR java not found'; return 2 }
  $jar = Join-Path $script:State 'app\ruoyi-admin.jar'
  $args = @('-Xms512m', '-Xmx1024m', '-Dfile.encoding=UTF-8', '-Duser.timezone=Asia/Shanghai', '-jar', $jar, "--server.port=$($script:BackendPort)", '--server.address=127.0.0.1', "--ruoyi.profile=$($env:LVHENG_PROFILE)", '--spring.devtools.restart.enabled=false')
  $outLog = Join-Path $script:State 'logs\backend.log'
  $errLog = Join-Path $script:State 'logs\backend.err.log'
  Start-Process -FilePath $java -ArgumentList $args -WorkingDirectory (Join-Path $script:Repo 'ruoyi\ruoyi-admin') -WindowStyle Hidden -RedirectStandardOutput $outLog -RedirectStandardError $errLog
  $ready = $false
  for ($i = 0; $i -lt $script:HealthTimeout; $i++) {
    try {
      $r = Invoke-WebRequest -Uri "http://127.0.0.1:$($script:BackendPort)/health" -UseBasicParsing -TimeoutSec 2
      if ($r.StatusCode -eq 200 -and $r.Content -match '"ok"\s*:\s*true') { $ready = $true; break }
    } catch { }
    Start-Sleep -Seconds 1
  }
  if (-not $ready) { Write-LvLog 'ERROR backend health timed out'; return 7 }
  $py = $null
  $pyc = Get-Command python -ErrorAction SilentlyContinue
  if ($pyc) { $py = $pyc.Source }
  if (-not $py) {
    $portable = Join-Path $script:Repo 'runtime\python\python.exe'
    if (Test-Path -LiteralPath $portable) { $py = $portable }
  }
  if (-not $py) { Write-LvLog 'ERROR python not found for the frontend'; return 5 }
  $out = Join-Path $script:State 'logs\web.out.log'
  $err = Join-Path $script:State 'logs\web.err.log'
  Start-Process -FilePath $py -ArgumentList @((Join-Path $script:Repo 'tools\serve-dist.py'), '--port', "$($script:HttpPort)", '--backend', "http://127.0.0.1:$($script:BackendPort)") -WindowStyle Hidden -RedirectStandardOutput $out -RedirectStandardError $err
  for ($i = 0; $i -lt 30; $i++) {
    if (Test-LvHealth) { return 0 }
    Start-Sleep -Seconds 1
  }
  Write-LvLog 'ERROR published /health did not come up'
  return 7
}

function Test-LvPasswordOk([string]$Password) {
  if ($Password.Length -lt 10) { Write-LvLog 'ERROR admin password rejected: need at least 10 characters, with a letter and a digit'; return $false }
  if ($Password -notmatch '[A-Za-z]' -or $Password -notmatch '[0-9]') { Write-LvLog 'ERROR admin password rejected: need a letter and a digit'; return $false }
  $low = $Password.ToLowerInvariant()
  $bad = @('admin123','admin1234','admin12345','password','password1','password123','changeme','changeme1','lvheng123','ruoyi123','1234567890','123456789','qwerty123','qwerty1234')
  if ($bad -contains $low -or $low.Contains('admin123')) { Write-LvLog 'ERROR admin password rejected: that value is a known default'; return $false }
  return $true
}

function Get-LvBcrypt([string]$Password) {
  $fat = Join-Path $script:State 'app\ruoyi-admin.jar'
  if (-not (Test-Path -LiteralPath $fat)) { $fat = Join-Path $script:Repo 'ruoyi\ruoyi-admin\target\ruoyi-admin.jar' }
  if (-not (Test-Path -LiteralPath $fat)) { Write-LvLog 'ERROR cannot hash the admin password: jar missing'; return $null }
  $dir = Join-Path ([IO.Path]::GetTempPath()) ('lvhash-' + [guid]::NewGuid().ToString('n'))
  New-Item -ItemType Directory -Path $dir | Out-Null
  $listed = & jar tf $fat
  $entry = $listed | Where-Object { $_ -match 'spring-security-crypto-.*\.jar$' } | Select-Object -First 1
  if (-not $entry) { Remove-Item -LiteralPath $dir -Recurse -Force; Write-LvLog 'ERROR spring-security-crypto missing from the jar'; return $null }
  $crypto = Join-Path $dir 'crypto.jar'
  Push-Location $dir
  $null = & jar xf $fat $entry 2>&1
  Pop-Location
  $extracted = Join-Path $dir ($entry -replace '/','\')
  if (Test-Path -LiteralPath $extracted) { Move-Item -LiteralPath $extracted -Destination $crypto -Force }
  $javaSrc = Join-Path $dir 'LvBcrypt.java'
  @'
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
public class LvBcrypt {
  public static void main(String[] args) throws Exception {
    byte[] buf = System.in.readAllBytes();
    int n = buf.length;
    while (n > 0 && (buf[n - 1] == 10 || buf[n - 1] == 13)) n--;
    String pw = new String(buf, 0, n, java.nio.charset.StandardCharsets.UTF_8);
    System.out.print(new BCryptPasswordEncoder().encode(pw));
  }
}
'@ | Set-Content -LiteralPath $javaSrc -Encoding ASCII
  $null = & javac -cp $crypto -d $dir $javaSrc 2>&1
  if ($LASTEXITCODE -ne 0) { Remove-Item -LiteralPath $dir -Recurse -Force -ErrorAction SilentlyContinue; Write-LvLog 'ERROR javac failed while hashing the admin password'; return $null }
  $hash = $Password | & java -cp "$dir;$crypto" LvBcrypt
  Remove-Item -LiteralPath $dir -Recurse -Force -ErrorAction SilentlyContinue
  if (-not $hash -or -not $hash.StartsWith('$2')) { Write-LvLog 'ERROR bcrypt did not return a hash'; return $null }
  return $hash
}

function Test-LvAdminStock {
  $hash = '$2a$10$7JB720yubVSZvUI0rEqK/.VqGOZTH.ulu33dHOiBE8ByOhJIrdAu2'
  $n = Invoke-LvMysqlScalar "SELECT COUNT(*) FROM ``$($script:DbName)``.sys_user WHERE user_name='admin' AND del_flag='0' AND password='$hash'"
  return ($n -eq '1')
}

function Set-LvAdminPassword([string]$Password, [bool]$Reset) {
  if (-not $script:Mysql) { $script:Mysql = Find-LvMysql }
  $stock = Test-LvAdminStock
  if (-not $stock -and -not $Reset) {
    Write-LvLog 'CHECK ok admin password already changed'
    return 0
  }
  if (-not $Password) {
    Write-LvLog 'ERROR no admin password was provided. Re-run with -AdminPassword or LVHENG_ADMIN_PASSWORD. The value is not logged.'
    return 12
  }
  if (-not (Test-LvPasswordOk $Password)) { return 12 }
  $hash = Get-LvBcrypt $Password
  if (-not $hash) { return 12 }
  $sql = "UPDATE ``$($script:DbName)``.sys_user SET password='$hash', pwd_update_date=NOW() WHERE user_name='admin' AND del_flag='0'"
  $prevEa = $ErrorActionPreference
  $ErrorActionPreference = 'Continue'
  $mysqlArgs = @(Get-LvMysqlClientArgs @("--defaults-extra-file=$($script:RootCnf)", '--batch', '-e', $sql))
  $null = & $script:Mysql @mysqlArgs 2>&1
  $updateCode = $LASTEXITCODE
  $ErrorActionPreference = $prevEa
  if ($updateCode -ne 0 -or (Test-LvAdminStock)) { Write-LvLog 'ERROR admin password is still the stock hash'; return 12 }
  Write-LvLog 'CHECK ok admin password updated (plaintext was not stored)'
  return 0
}

function Invoke-LvRollback {
  $manifestPath = Join-Path $script:State 'rollback\manifest.json'
  if (-not (Test-Path -LiteralPath $manifestPath)) { Write-LvLog 'ERROR no rollback manifest'; return 11 }
  $manifest = Get-Content -LiteralPath $manifestPath -Raw -Encoding UTF8 | ConvertFrom-Json
  if (-not $script:Mysql) { $script:Mysql = Find-LvMysql }
  if (-not $script:Mysql) { return 3 }
  Get-CimInstance Win32_Process -ErrorAction SilentlyContinue | Where-Object { $_.CommandLine -and ($_.CommandLine -like '*ruoyi-admin.jar*' -or $_.CommandLine -like '*serve-dist.py*') } | ForEach-Object { Stop-Process -Id $_.ProcessId -Force -ErrorAction SilentlyContinue }
  Start-Sleep -Seconds 2
  if (-not (Test-Path -LiteralPath $manifest.jar)) { return 11 }
  Copy-Item -LiteralPath $manifest.jar -Destination (Join-Path $script:State 'app\ruoyi-admin.jar') -Force
  if ($manifest.dist -and (Test-Path -LiteralPath $manifest.dist)) {
    $dist = Join-Path $script:State 'app\dist'
    if (Test-Path -LiteralPath $dist) { Remove-Item -LiteralPath $dist -Recurse -Force }
    Expand-Archive -LiteralPath $manifest.dist -DestinationPath (Join-Path $script:State 'app') -Force
  }
  $code = @(Invoke-LvMysqlRoot @("--defaults-extra-file=$($script:RootCnf)", '--default-character-set=utf8mb4', '--max-allowed-packet=67108864') $manifest.db_backup)[-1]
  if ([string]$code -ne '0') { return 11 }
  Ensure-LvSecrets
  $start = @(Start-LvProcesses)[-1]
  if ([string]$start -ne '0' -or -not (Test-LvHealth)) { return 11 }
  Write-LvLog 'ROLLBACK ok'
  return 0
}

function Test-LvHealth {
  try {
    $r = Invoke-WebRequest -Uri "http://127.0.0.1:$($script:HttpPort)/health" -UseBasicParsing -TimeoutSec 5
    if ($r.StatusCode -eq 200 -and $r.Content -match '"ok"\s*:\s*true' -and $r.Content -match '"db"\s*:\s*"up"' -and $r.Content -match '"redis"\s*:\s*"up"') {
      return $true
    }
  } catch { }
  return $false
}

function Backup-LvDatabase([string]$Dest) {
  if (-not $script:MysqlDump) { Write-LvLog 'ERROR mysqldump not found'; return 8 }
  Write-LvLog ("BACKUP database -> " + $Dest)
  $prevEa = $ErrorActionPreference
  $ErrorActionPreference = 'Continue'
  $dumpArgs = @(Get-LvMysqlClientArgs -SkipConnectTimeout -ArgumentList @("--defaults-extra-file=$($script:RootCnf)", '--single-transaction', '--quick', '--routines', '--events', '--no-tablespaces', '--default-character-set=utf8mb4', '--add-drop-database', '--databases', $script:DbName, "--result-file=$Dest"))
  $null = & $script:MysqlDump @dumpArgs 2>&1
  $dumpCode = $LASTEXITCODE
  $ErrorActionPreference = $prevEa
  if ($dumpCode -ne 0) { return 8 }
  if ((Get-Item -LiteralPath $Dest).Length -lt 200000) { Write-LvLog 'ERROR backup too small'; return 8 }
  Protect-LvFile $Dest
  return 0
}
