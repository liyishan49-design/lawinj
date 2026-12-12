# One-step 律衡 LawDesk install for Windows.
#   powershell -NoProfile -ExecutionPolicy Bypass -File tools\deploy\windows\deploy.ps1 -Yes
# Exit codes match tools/deploy/deploy.sh. See docs/AI-DEPLOY.md.
param(
  [switch]$Yes,
  [switch]$Restart,
  [switch]$Build,
  [switch]$SkipBuild,
  [switch]$SkipFrontend,
  [switch]$ApplyPending,
  [switch]$Service,
  [switch]$ResetAdminPassword,
  [string]$AdminPassword = '',
  [int]$HttpPort = 0,
  [int]$WebPort = 0,
  [string]$StateDir = ''
)
$script:Tool = 'deploy'
. "$PSScriptRoot\lib.ps1"
if ($StateDir) { $script:State = $StateDir; $script:SecretsFile = Join-Path $script:State 'secrets.env'; $script:RootCnf = Join-Path $script:State 'mysql-root.cnf'; $script:AppCnf = Join-Path $script:State 'mysql-app.cnf' }
if ($HttpPort) { $script:HttpPort = $HttpPort }
if ($WebPort) { $script:WebPort = $WebPort }
if ($ApplyPending) { $env:LVHENG_APPLY_PENDING = '1' }
Assert-LvYes $Yes.IsPresent
Initialize-LvState

$bundledJava = Join-Path $script:Repo 'jdk\bin\java.exe'
if (-not (Get-Command java -ErrorAction SilentlyContinue) -and (Test-Path -LiteralPath $bundledJava)) {
  $env:PATH = (Split-Path -Parent $bundledJava) + ';' + $env:PATH
  Write-LvLog 'CHECK using portable jdk\bin\java.exe'
}
$major = 0
if (Get-Command java -ErrorAction SilentlyContinue) { $major = Get-LvJavaMajor }
if ($major -lt 17) {
  Write-LvLog "ERROR Java $major is missing or older than 17"
  Exit-Lv 2 'install Temurin or Oracle JDK 17+'
}
Write-LvLog "CHECK ok java $major"
try {
  $os = Get-CimInstance Win32_OperatingSystem
  $mem = [int]($os.TotalVisibleMemorySize / 1024)
  if ($mem -lt 1024) { Write-LvLog "ERROR only ${mem}MB RAM"; Exit-Lv 2 'need at least 2GB RAM' }
  if ($mem -lt 2048) { Write-LvLog "WARN memory ${mem}MB" } else { Write-LvLog "CHECK ok memory ${mem}MB" }
} catch { Write-LvLog 'WARN could not read memory' }

$script:MysqlPort = Read-LvIniPort (Join-Path $script:Repo 'mysql\my.ini') 3306
$script:RedisPort = Read-LvIniPort (Join-Path $script:Repo 'redis\redis-service.conf') 6379
$script:Mysql = Find-LvMysql
if (-not $script:Mysql) {
  Write-LvLog 'ERROR mysql client not found'
  Write-LvLog 'FIX install MySQL 8 and put mysql.exe on PATH, or use the portable mysql\ folder from the 律衡 package, then re-run this script.'
  Exit-Lv 3 'mysql client missing'
}
$script:MysqlDump = Join-Path (Split-Path -Parent $script:Mysql) 'mysqldump.exe'
if (-not (Test-LvPort $script:MysqlPort)) {
  $mysqld = Join-Path $script:Repo 'mysql\bin\mysqld.exe'
  $ini = Join-Path $script:Repo 'mysql\my.ini'
  if ((Test-Path -LiteralPath $mysqld) -and (Test-Path -LiteralPath $ini)) {
    Write-LvLog ("START portable MySQL port " + $script:MysqlPort)
    Start-Process -FilePath $mysqld -ArgumentList "--defaults-file=$ini" -WindowStyle Hidden
    $up = $false
    for ($i = 0; $i -lt 40; $i++) { if (Test-LvPort $script:MysqlPort) { $up = $true; break }; Start-Sleep -Seconds 1 }
    if (-not $up) { Write-LvLog ("ERROR portable MySQL did not listen on " + $script:MysqlPort); Exit-Lv 3 'mysql did not start' }
  } else {
    Write-LvLog ("ERROR nothing is listening on " + $script:MysqlPort + " and no portable mysqld.exe was found")
    Write-LvLog 'FIX start the MySQL service (services.msc) or install the portable package, then re-run.'
    Exit-Lv 3 'mysql not listening'
  }
} else { Write-LvLog ("CHECK ok mysql port " + $script:MysqlPort) }

if (-not (Test-LvPort $script:RedisPort)) {
  $redis = Join-Path $script:Repo 'redis\redis-server.exe'
  if (Test-Path -LiteralPath $redis) {
    Write-LvLog ("START portable Redis port " + $script:RedisPort)
    Start-Process -FilePath $redis -ArgumentList @('--port', [string]$script:RedisPort, '--bind', '127.0.0.1') -WindowStyle Hidden
    $up = $false
    for ($i = 0; $i -lt 20; $i++) { if (Test-LvPort $script:RedisPort) { $up = $true; break }; Start-Sleep -Seconds 1 }
    if (-not $up) { Exit-Lv 3 'redis did not start' }
  } else {
    Write-LvLog ("ERROR nothing is listening on " + $script:RedisPort)
    Write-LvLog 'FIX install Redis and start it on 127.0.0.1, or use the portable redis\ folder, then re-run.'
    Exit-Lv 3 'redis not listening'
  }
} else { Write-LvLog ("CHECK ok redis port " + $script:RedisPort) }

Ensure-LvSecrets
Ensure-LvDatabase
$code = @(Apply-LvSql '')[-1]
if ([string]$code -ne '0') { Exit-Lv 4 'database migration failed' }
if (-not $AdminPassword -and $env:LVHENG_ADMIN_PASSWORD) { $AdminPassword = $env:LVHENG_ADMIN_PASSWORD }
$pwCode = @(Set-LvAdminPassword $AdminPassword $ResetAdminPassword.IsPresent)[-1]
Remove-Variable AdminPassword -ErrorAction SilentlyContinue
$env:LVHENG_ADMIN_PASSWORD = $null
if ([string]$pwCode -ne '0') { Exit-Lv 12 'admin password was not changed' }

$jar = Join-Path $script:Repo 'ruoyi\ruoyi-admin\target\ruoyi-admin.jar'
$needBuild = $Build.IsPresent -or (-not (Test-Path -LiteralPath $jar))
if ($SkipBuild) { $needBuild = $false }
if ($needBuild) {
  if (-not (Get-Command mvn -ErrorAction SilentlyContinue)) {
    Write-LvLog 'ERROR Maven is missing and ruoyi-admin.jar is not built'
    Exit-Lv 5 'install Maven or pass -SkipBuild with a prebuilt jar'
  }
  Write-LvLog 'BUILD backend'
  Push-Location (Join-Path $script:Repo 'ruoyi')
  & mvn -DskipTests package
  $mvnCode = $LASTEXITCODE
  Pop-Location
  if ($mvnCode -ne 0) { Exit-Lv 5 'mvn package failed' }
}
if (-not (Test-Path -LiteralPath $jar)) { Exit-Lv 5 'jar missing' }
$dist = Join-Path $script:Repo 'ruoyi-ui\dist'
if (-not $SkipFrontend -and -not (Test-Path -LiteralPath (Join-Path $dist 'index.html'))) {
  if (-not (Get-Command npm -ErrorAction SilentlyContinue)) { Exit-Lv 5 'npm missing and dist not built' }
  Write-LvLog 'BUILD frontend'
  Push-Location (Join-Path $script:Repo 'ruoyi-ui')
  $env:NODE_OPTIONS = '--openssl-legacy-provider'
  if (-not (Test-Path -LiteralPath 'node_modules')) { & npm install --no-audit --no-fund }
  & npm run build:prod
  $npmCode = $LASTEXITCODE
  Pop-Location
  if ($npmCode -ne 0) { Exit-Lv 5 'frontend build failed' }
}
Copy-LvRuntime $jar $(if ($SkipFrontend) { '' } else { $dist })

$winsw = Join-Path $script:Repo 'downloads\WinSW-x64.exe'
$portable = (Test-Path -LiteralPath (Join-Path $script:Repo 'mysql\bin\mysqld.exe')) -and (Test-Path -LiteralPath (Join-Path $script:Repo 'jdk\bin\java.exe'))
if ($Service -and $portable -and (Test-Path -LiteralPath $winsw)) {
  Write-LvLog 'INSTALL Windows services via tools\service\install-services.ps1'
  $env:LVHENG_ROOT = $script:Repo
  & (Join-Path $script:Repo 'tools\service\install-services.ps1') -Force
} else {
  if ($Service) { Write-LvLog 'WARN -Service ignored: need the portable jdk/mysql tree and downloads\WinSW-x64.exe. Starting processes instead.' }
  if ((Test-LvHealth) -and -not $Restart -and -not $script:SqlAppliedNew) {
    Write-LvLog 'DEPLOY already healthy; leaving processes running'
  } else {
    $startCode = @(Start-LvProcesses)[-1]
    if ([string]$startCode -ne '0') { Exit-Lv 6 'backend process failed' }
  }
}
if (-not (Test-LvHealth)) {
  Write-LvLog 'ERROR /health failed'
  Write-LvLog ("FIX read " + (Join-Path $script:State 'logs\backend.err.log') + " then re-run doctor.ps1")
  Exit-Lv 7 'health failed'
}
try {
  $web = Invoke-WebRequest -Uri "http://127.0.0.1:$($script:HttpPort)/" -UseBasicParsing -TimeoutSec 5
  if ($web.StatusCode -ne 200 -or $web.Content -notmatch 'id=("app"|app[> ])') { Exit-Lv 7 'UI is not on the published port' }
} catch { Exit-Lv 7 'UI is not on the published port' }
if (Test-LvAdminStock) { Exit-Lv 12 'refusing success: admin password is still the stock password' }
Write-LvLog "DEPLOY ok url=http://127.0.0.1:$($script:HttpPort)/ health=http://127.0.0.1:$($script:HttpPort)/health"
Write-LvLog 'ASK human: a license file if they have one, an optional hostname, and HUOSHAN_API_KEY if they want contract AI.'
Exit-Lv 0 'deployed'
