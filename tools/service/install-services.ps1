# LawinJ · 安装 Windows 服务（MySQL / Redis / 后端 / 前端）
# 必须在管理员权限下运行。双击 tools\service\安装服务-右键以管理员运行.cmd 即可。
# 安装内容：
#   LVHENG_MYSQL   MySQL 8.0     端口 3306   自动启动 + 失败重启
#   LVHENG_REDIS   Redis 5.0     端口 6379   自动启动 + 失败重启
#   LVHENG_APP     后端 jar       127.0.0.1:18080   依赖前两个
#   LVHENG_WEB     页面与 /health  端口 8080         依赖后端
# 正在运行的 LVHENG_* 不会直接拆掉：要输入确认，或带 -Force。没有在跑时仍会重装同名服务。

param(
  [switch]$SkipWeb,
  [switch]$Quiet,
  [switch]$Force
)

function Test-LvhengReinstallAllowed {
  param(
    [bool]$Force,
    [bool]$Quiet,
    [bool]$Interactive,
    [string]$Answer,
    [string[]]$Live
  )
  if (-not $Live -or @($Live).Count -eq 0) { return $true }
  if ($Force) { return $true }
  if ($Quiet -or -not $Interactive) { return $false }
  if (-not $Answer) { return $false }
  $trimmed = $Answer.Trim()
  if ($trimmed -eq '确认') { return $true }
  if ($trimmed.ToUpper() -eq 'YES') { return $true }
  return $false
}

$ErrorActionPreference = 'Stop'
. (Join-Path $PSScriptRoot 'repair-backend-bind.ps1')
if ($env:LVHENG_ROOT) { $root = $env:LVHENG_ROOT }
else { $root = Split-Path -Parent (Split-Path -Parent $PSScriptRoot) }
$svcDir  = Join-Path $root 'tools\service'
$logDir  = Join-Path $root 'logs'
$mysql   = Join-Path $root 'mysql'
$redis   = Join-Path $root 'redis'
$jdk     = Join-Path $root 'jdk'
$jar     = Join-Path $root 'ruoyi\ruoyi-admin\target\ruoyi-admin.jar'
$python  = Join-Path $root 'runtime\python\python.exe'
$winsw   = Join-Path $root 'downloads\WinSW-x64.exe'
$mysqlPort = Get-LvhengMysqlPort $root
$redisPort = Get-LvhengRedisPort $root

function Say($msg, $color = 'Gray') { Write-Host $msg -ForegroundColor $color }

# ---------- 0. 权限 ----------
$id = [Security.Principal.WindowsIdentity]::GetCurrent()
$pr = New-Object Security.Principal.WindowsPrincipal($id)
if (-not $pr.IsInRole([Security.Principal.WindowsBuiltInRole]::Administrator)) {
  Say '!! 需要管理员权限' 'Red'
  Say '   请右键 tools\service\安装服务-右键以管理员运行.cmd → 以管理员身份运行' 'Yellow'
  exit 1
}
Say ("== LawinJ 服务安装  (" + $id.Name + ")") 'Cyan'

# ---------- 1. 依赖检查 ----------
foreach ($p in @($mysql, $redis, $jdk, $winsw, $jar, $python)) {
  if (-not (Test-Path $p)) { Say ("!! 缺少：" + $p) 'Red'; exit 1 }
}
New-Item -ItemType Directory -Force -Path $logDir | Out-Null

# ---------- 2. 目录权限（服务以 SYSTEM 运行，需要读写数据/日志） ----------
foreach ($d in @((Join-Path $mysql 'data'), $logDir, (Join-Path $root 'ruoyi\ruoyi-admin'))) {
  & icacls $d /grant 'SYSTEM:(OI)(CI)F' /T /C /Q 2>$null | Out-Null
}
Say '  [OK] 目录权限已授予 SYSTEM'

# ---------- 3. 数据库口令（从状态目录或 config\db.ini 读，禁止写死） ----------
$dbIniCandidates = @()
if ($env:LVHENG_DB_INI) { $dbIniCandidates += $env:LVHENG_DB_INI }
if ($env:ProgramData) { $dbIniCandidates += (Join-Path $env:ProgramData 'Lvheng\db.ini') }
$dbIniCandidates += (Join-Path $root 'config\db.ini')
$dbIni = $null
foreach ($candidate in $dbIniCandidates) {
  if ($candidate -and (Test-Path -LiteralPath $candidate)) { $dbIni = $candidate; break }
}
if (-not $dbIni) { Write-Host "[X] 找不到 db.ini。先运行 tools\deploy\windows\deploy.ps1 -Yes，或把 config\db.ini.example 复制为 config\db.ini 再填密码" -ForegroundColor Red; exit 1 }
$rootPwd = ''; $appPwd = ''
foreach ($line in Get-Content $dbIni) {
    if ($line -match '^\s*root_password\s*=\s*(.+)\s*$') { $rootPwd = $Matches[1].Trim() }
    if ($line -match '^\s*app_password\s*=\s*(.+)\s*$')  { $appPwd  = $Matches[1].Trim() }
}
if (-not $rootPwd -or -not $appPwd) { Write-Host '[X] config\db.ini 缺少 root_password / app_password' -ForegroundColor Red; exit 1 }
$cfgIni  = Join-Path $root 'config\db.ini'
if (Test-Path $cfgIni) {
  foreach ($line in Get-Content $cfgIni -Encoding UTF8) {
    if ($line -match '^\s*root_password\s*=\s*(.+)$') { $rootPwd = $Matches[1].Trim() }
    if ($line -match '^\s*app_password\s*=\s*(.+)$')  { $appPwd  = $Matches[1].Trim() }
  }
}

# ---------- 3b. 正在运行的服务必须确认，默认不拆 ----------
$live = @()
foreach ($n in @('LVHENG_APP', 'LVHENG_WEB', 'LVHENG_MYSQL', 'LVHENG_REDIS')) {
  $s = Get-Service -Name $n -ErrorAction SilentlyContinue
  if ($s -and [string]$s.Status -ne 'Stopped') { $live += $n }
}
if ($live.Count -gt 0) {
  Say ("!! 检测到正在运行的律衡服务：" + ($live -join '、')) 'Yellow'
  Say '   继续会先停止并卸载这些服务，正在使用的律衡会中断。' 'Yellow'
  $interactive = $false
  try { $interactive = -not [Console]::IsInputRedirected } catch { $interactive = $false }
  $answer = ''
  if ($Force -and -not $Quiet) {
    Say '   已指定 -Force，继续重装。' 'Yellow'
  } elseif (-not $Force -and -not $Quiet -and $interactive) {
    Say '   确定要重装请输入 确认 后回车；直接回车则取消。也可以改用 -Force。' 'Yellow'
    $answer = Read-Host '请输入'
  }
  if (-not (Test-LvhengReinstallAllowed -Force $Force.IsPresent -Quiet $Quiet.IsPresent -Interactive $interactive -Answer $answer -Live $live)) {
    if ($Quiet -or -not $interactive) {
      Say '   当前无法交互确认，已取消。正在运行的服务没有改动。' 'Green'
      Say '   若确定要重装，请重新运行并加上 -Force。' 'Yellow'
    } else {
      Say '已取消。正在运行的服务没有改动。按 Enter 关闭。' 'Green'
      try { Read-Host | Out-Null } catch { }
    }
    exit 1
  }
}

# ---------- 4. 停掉手工启动的进程，腾出端口 ----------
function Stop-Manual([int]$port, [string]$name) {
  $conns = Get-NetTCPConnection -LocalPort $port -State Listen -ErrorAction SilentlyContinue
  if (-not $conns) { return }
  $pids = $conns | Select-Object -ExpandProperty OwningProcess -Unique
  foreach ($p in $pids) {
    try {
      $proc = Get-Process -Id $p -ErrorAction Stop
      Say ("  停止手工进程 " + $name + " (pid " + $p + " / " + $proc.ProcessName + ")")
      if ($proc.ProcessName -eq 'mysqld') {
        & (Join-Path $mysql 'bin\mysqladmin.exe') --connect-timeout=10 -uroot "-p$rootPwd" shutdown 2>$null | Out-Null
        Start-Sleep -Seconds 3
        if (Get-Process -Id $p -ErrorAction SilentlyContinue) { Stop-Process -Id $p -Force }
      } else {
        Stop-Process -Id $p -Force
      }
      Start-Sleep -Milliseconds 600
    } catch { }
  }
}
Say '== 停止手工启动的进程'
foreach ($pair in @(@($mysqlPort, 'MySQL'), @($redisPort, 'Redis'), @(18080, '后端'), @(8080, '页面'))) {
  Stop-Manual $pair[0] $pair[1]
}
Start-Sleep -Seconds 1

# ---------- 5. 卸载同名旧服务（幂等） ----------
Say '== 清理同名旧服务'
foreach ($n in @('LVHENG_APP', 'LVHENG_WEB', 'LVHENG_MYSQL', 'LVHENG_REDIS')) {
  $s = Get-Service -Name $n -ErrorAction SilentlyContinue
  if ($s) {
    Say ("  卸载 " + $n)
    if ($s.Status -ne 'Stopped') { Stop-Service -Name $n -Force -ErrorAction SilentlyContinue; Start-Sleep -Seconds 2 }
    if ($n -eq 'LVHENG_MYSQL') { & (Join-Path $mysql 'bin\mysqld.exe') --remove $n 2>$null | Out-Null }
    elseif ($n -eq 'LVHENG_REDIS') { & (Join-Path $redis 'redis-server.exe') --service-uninstall --service-name $n 2>$null | Out-Null }
    else {
      $exe = Join-Path $svcDir ($n + '.exe')
      if (Test-Path $exe) { & $exe uninstall 2>$null | Out-Null }
      & sc.exe delete $n 2>$null | Out-Null
    }
    Start-Sleep -Milliseconds 800
  }
}

# ---------- 6. MySQL 服务 ----------
Say '== 安装 LVHENG_MYSQL'
& (Join-Path $mysql 'bin\mysqld.exe') --install LVHENG_MYSQL "--defaults-file=$mysql\my.ini" 2>&1 | ForEach-Object { Say ("  " + $_) }
& sc.exe config LVHENG_MYSQL start= auto | Out-Null
& sc.exe description LVHENG_MYSQL ("LawinJ · MySQL 8.0 (" + $mysqlPort + ")") | Out-Null
& sc.exe failure LVHENG_MYSQL reset= 86400 actions= restart/5000/restart/15000/restart/60000 | Out-Null

# ---------- 7. Redis 服务 ----------
Say '== 安装 LVHENG_REDIS'
$redisConf = Join-Path $redis 'redis-service.conf'
& (Join-Path $redis 'redis-server.exe') --service-install $redisConf --service-name LVHENG_REDIS --loglevel verbose 2>&1 | ForEach-Object { Say ("  " + $_) }
& sc.exe config LVHENG_REDIS start= auto | Out-Null
& sc.exe description LVHENG_REDIS ("LawinJ · Redis (" + $redisPort + ")") | Out-Null
& sc.exe failure LVHENG_REDIS reset= 86400 actions= restart/5000/restart/15000/restart/60000 | Out-Null

# ---------- 8. 后端服务（WinSW 包装 java） ----------
Say '== 安装 LVHENG_APP'
$apiKey = [Environment]::GetEnvironmentVariable('HUOSHAN_API_KEY', 'User')
if (-not $apiKey) { $apiKey = [Environment]::GetEnvironmentVariable('HUOSHAN_API_KEY', 'Machine') }
function Import-LvSecretMap([string]$Path) {
  $map = @{}
  if (-not (Test-Path -LiteralPath $Path)) { return $map }
  foreach ($line in (Get-Content -LiteralPath $Path -Encoding UTF8)) {
    $t = $line.Trim()
    if ($t -eq '' -or $t.StartsWith('#')) { continue }
    if ($t -match '^([A-Za-z0-9_]+)\s*=\s*(.*)$') { $map[$Matches[1]] = $Matches[2].Trim().Trim('"') }
  }
  return $map
}
$secretFile = $null
foreach ($sp in @($env:LVHENG_SECRETS_FILE, $(if ($env:ProgramData) { Join-Path $env:ProgramData 'Lvheng\secrets.env' }), (Join-Path $root 'config\secrets.env'), (Join-Path $root 'config\secrets.ini'))) {
  if ($sp -and (Test-Path -LiteralPath $sp)) { $secretFile = $sp; break }
}
$sec = @{}
if ($secretFile) { $sec = Import-LvSecretMap $secretFile; Say ("  密钥文件 " + $secretFile) } else { Say '  !! 未找到 secrets.env，服务里的数据库口令会是空的' 'Yellow' }
if ($sec['HUOSHAN_API_KEY']) { $apiKey = $sec['HUOSHAN_API_KEY'] }
if ($apiKey) { Say ("  AI Key 已注入（长度 " + $apiKey.Length + "）") } else { Say '  !! 没有找到 HUOSHAN_API_KEY，AI 功能将不可用' 'Yellow' }
function Xml-Esc([string]$s) {
  if (-not $s) { return '' }
  return (($s -replace '&','&amp;') -replace '<','&lt;' -replace '>','&gt;' -replace '"','&quot;')
}
$xmlApi = Xml-Esc $apiKey
$xmlDb = Xml-Esc $(if ($sec['LVHENG_DB_PASSWORD']) { $sec['LVHENG_DB_PASSWORD'] } else { $appPwd })
$xmlToken = Xml-Esc $sec['LVHENG_TOKEN_SECRET']
$xmlDruid = Xml-Esc $sec['LVHENG_DRUID_PASSWORD']
$xmlLic = Xml-Esc $sec['LVHENG_LICENSE_SECRET']
$jdbc = Xml-Esc (Get-LvhengJdbcUrl $mysqlPort)
$upload = Join-Path $root 'upload'
New-Item -ItemType Directory -Force -Path $upload | Out-Null

Copy-Item $winsw (Join-Path $svcDir 'LVHENG_APP.exe') -Force
$appXml = @"
<service>
  <id>LVHENG_APP</id>
  <name>LawinJ · 后端服务</name>
  <description>LawinJ 后端（只听 127.0.0.1:18080）</description>
  <executable>$jdk\bin\java.exe</executable>
  <arguments>-Dfile.encoding=UTF-8 -Duser.timezone=Asia/Shanghai -jar "$jar" --server.port=18080 --server.address=127.0.0.1 --ruoyi.profile="$upload" --spring.datasource.druid.master.url="$jdbc" --spring.data.redis.host=127.0.0.1 --spring.data.redis.port=$redisPort</arguments>
  <workingdirectory>$root\ruoyi\ruoyi-admin</workingdirectory>
  <startmode>Automatic</startmode>
  <delayedAutoStart>false</delayedAutoStart>
  <depend>LVHENG_MYSQL</depend>
  <depend>LVHENG_REDIS</depend>
  <env name="HUOSHAN_API_KEY" value="$xmlApi"/>
  <env name="LVHENG_DB_PASSWORD" value="$xmlDb"/>
  <env name="LVHENG_TOKEN_SECRET" value="$xmlToken"/>
  <env name="LVHENG_DRUID_PASSWORD" value="$xmlDruid"/>
  <env name="LVHENG_LICENSE_SECRET" value="$xmlLic"/>
  <env name="LOG_PATH" value="$logDir"/>
  <env name="LANG" value="zh_CN.UTF-8"/>
  <logpath>$logDir</logpath>
  <log mode="roll-by-size">
    <sizeThreshold>10240</sizeThreshold>
    <keepFiles>8</keepFiles>
  </log>
  <onfailure action="restart" delay="10 sec"/>
  <resetfailure>1 hour</resetfailure>
  <stoptimeout>45 sec</stoptimeout>
  <killTree>true</killTree>
</service>
"@
$appXmlPath = Join-Path $svcDir 'LVHENG_APP.xml'
[IO.File]::WriteAllText($appXmlPath, $appXml, (New-Object Text.UTF8Encoding $true))
if (-not (Repair-LvhengAppXml -Path $appXmlPath)) { exit 1 }
& (Join-Path $svcDir 'LVHENG_APP.exe') install 2>&1 | ForEach-Object { Say ("  " + $_) }

# ---------- 9. 前端服务（WinSW 包装 python serve-dist） ----------
if (-not $SkipWeb) {
  Say '== 安装 LVHENG_WEB'
  Copy-Item $winsw (Join-Path $svcDir 'LVHENG_WEB.exe') -Force
  $webDist = Join-Path $root 'ruoyi-ui\dist'
  if ($env:ProgramData) {
    $stateDist = Join-Path $env:ProgramData 'Lvheng\app\dist'
    if (Test-Path -LiteralPath (Join-Path $stateDist 'index.html')) { $webDist = $stateDist }
  }
  $webXml = @"
<service>
  <id>LVHENG_WEB</id>
  <name>LawinJ · 网页服务</name>
  <description>LawinJ 页面（端口 8080，含 /health）</description>
  <executable>$python</executable>
  <arguments>"$root\tools\serve-dist.py" --port 8080 --backend http://127.0.0.1:18080</arguments>
  <workingdirectory>$root</workingdirectory>
  <env name="LVHENG_DIST" value="$webDist"/>
  <startmode>Automatic</startmode>
  <depend>LVHENG_APP</depend>
  <logpath>$logDir</logpath>
  <log mode="roll-by-size">
    <sizeThreshold>10240</sizeThreshold>
    <keepFiles>4</keepFiles>
  </log>
  <onfailure action="restart" delay="10 sec"/>
  <resetfailure>1 hour</resetfailure>
  <stoptimeout>15 sec</stoptimeout>
  <killTree>true</killTree>
</service>
"@
  [IO.File]::WriteAllText((Join-Path $svcDir 'LVHENG_WEB.xml'), $webXml, (New-Object Text.UTF8Encoding $true))
  & (Join-Path $svcDir 'LVHENG_WEB.exe') install 2>&1 | ForEach-Object { Say ("  " + $_) }
}

# ---------- 10. 启动 ----------
Say '== 启动服务'
foreach ($n in @('LVHENG_MYSQL', 'LVHENG_REDIS')) {
  try { Start-Service -Name $n -ErrorAction Stop; Say ("  [OK] " + $n) 'Green' } catch { Say ("  [!!] " + $n + " 启动失败：" + $_.Exception.Message) 'Red' }
}
for ($i = 0; $i -lt 40; $i++) { if (Get-NetTCPConnection -LocalPort $mysqlPort -State Listen -ErrorAction SilentlyContinue) { break }; Start-Sleep -Seconds 1 }
for ($i = 0; $i -lt 20; $i++) { if (Get-NetTCPConnection -LocalPort $redisPort -State Listen -ErrorAction SilentlyContinue) { break }; Start-Sleep -Seconds 1 }

try { Start-Service -Name 'LVHENG_APP' -ErrorAction Stop; Say '  [OK] LVHENG_APP' 'Green' } catch { Say ("  [!!] LVHENG_APP 启动失败：" + $_.Exception.Message) 'Red' }
$up = $false
for ($i = 0; $i -lt 120; $i++) {
  try { $r = Invoke-WebRequest -Uri 'http://127.0.0.1:18080/health' -UseBasicParsing -TimeoutSec 2; if ($r.StatusCode -eq 200) { $up = $true; break } } catch { }
  Start-Sleep -Seconds 1
}
if ($up) { Say '  [OK] 后端 127.0.0.1:18080 就绪' 'Green' } else { Say '  [!!] 后端未就绪，看 logs\LVHENG_APP.out.log' 'Red' }

if (-not $SkipWeb) {
  try { Start-Service -Name 'LVHENG_WEB' -ErrorAction Stop; Say '  [OK] LVHENG_WEB' 'Green' } catch { Say ("  [!!] LVHENG_WEB 启动失败：" + $_.Exception.Message) 'Red' }
  for ($i = 0; $i -lt 40; $i++) { if (Get-NetTCPConnection -LocalPort 8080 -State Listen -ErrorAction SilentlyContinue) { break }; Start-Sleep -Seconds 1 }
}

# ---------- 11. 结果 ----------
Say ''
Say '== 服务状态' 'Cyan'
Get-Service LVHENG_MYSQL, LVHENG_REDIS, LVHENG_APP, LVHENG_WEB -ErrorAction SilentlyContinue |
  Select-Object Name, Status, StartType | Format-Table -AutoSize | Out-String | Write-Host
Say '访问地址： http://localhost:8080    （健康检查 http://localhost:8080/health）' 'Cyan'
Say '开机自启：已设置（服务为「自动」启动）' 'Cyan'
Say '卸载服务：右键 tools\service\卸载服务-右键以管理员运行.cmd' 'Cyan'
