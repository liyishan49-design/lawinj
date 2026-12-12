# 律衡 LawDesk · 首次初始化：执行 tools\sql\V1__01 ~ V1__09（幂等，带账本）
# 用法：
#   powershell -NoProfile -ExecutionPolicy Bypass -File D:\律衡\tools\migrate-v1.ps1 [-DryRun] [-Force] [-Root D:\律衡]
#
# 设计要点：
#   * 九个脚本全部写成「可重复执行」：information_schema 判断 + PREPARE/EXECUTE、INSERT IGNORE、
#     ON DUPLICATE KEY UPDATE。所以重复跑不会破数据，但也不该每次启动都跑一遍。
#   * 用 lv_schema_migration 记账（与 tools\deploy\windows\lib.ps1 的 Apply-LvSql 同一张表），
#     已记录的按 checksum 比对：一致就跳过，文件改过就重跑（幂等脚本，重跑安全）。
#   * 只连 lvheng 库，用 config\db.ini 里的 app 账号（lvheng 用户对 lvheng.* 有 ALL，可以 DDL）。
param(
  [switch]$DryRun,
  [switch]$Force,
  [string]$Root = ''
)

$ErrorActionPreference = 'Stop'
if (-not $Root) {
  if ($env:LVHENG_ROOT) { $Root = $env:LVHENG_ROOT } else { $Root = Split-Path -Parent $PSScriptRoot }
}
$Root = [System.IO.Path]::GetFullPath($Root)

function Write-Log([string]$m, [string]$c = 'Gray') { Write-Host $m -ForegroundColor $c }

# ---------------------------------------------------------------- 读配置
$dbIni = Join-Path $Root 'config\db.ini'
if (-not (Test-Path -LiteralPath $dbIni)) { Write-Log "[!!] 找不到 config\db.ini" 'Red'; exit 2 }
$cfg = @{}
$section = ''
foreach ($line in Get-Content -LiteralPath $dbIni -Encoding UTF8) {
  if ($line -match '^\s*\[(.+)\]\s*$') { $section = $Matches[1].ToLower(); continue }
  if ($line -match '^\s*([A-Za-z_]+)\s*=\s*(.*?)\s*$') { $cfg[$section + '.' + $Matches[1].ToLower()] = $Matches[2] }
}
$host_ = $cfg['db.host']; if (-not $host_) { $host_ = 'localhost' }
$port_ = $cfg['db.port']; if (-not $port_) { $port_ = '3306' }
$db_   = $cfg['db.database']; if (-not $db_) { $db_ = 'lvheng' }
$user_ = $cfg['db.username']; if (-not $user_) { $user_ = 'lvheng' }
$pass_ = $cfg['db.app_password']

# 密码可能只在 %ProgramData%\Lvheng\secrets.env 或 config\secrets.env / secrets.ini
if (-not $pass_) {
  $cand = @((Join-Path $env:ProgramData 'Lvheng\secrets.env'), (Join-Path $Root 'config\secrets.env'), (Join-Path $Root 'config\secrets.ini'))
  foreach ($f in $cand) {
    if (Test-Path -LiteralPath $f) {
      foreach ($line in Get-Content -LiteralPath $f -Encoding UTF8) {
        if ($line -match '^\s*(?:set\s+)?LVHENG_DB_PASSWORD\s*=\s*(.+?)\s*$') { $pass_ = $Matches[1].Trim('"'); break }
        if ($line -match '^\s*LVHENG_DB_PASSWORD\s*:\s*(.+?)\s*$') { $pass_ = $Matches[1].Trim('"'); break }
      }
    }
    if ($pass_) { break }
  }
}
if (-not $pass_) { Write-Log '[!!] 读不到数据库密码（config\db.ini 的 app_password 或 LVHENG_DB_PASSWORD）' 'Red'; exit 2 }

$mysql = Join-Path $Root 'mysql\bin\mysql.exe'
if (-not (Test-Path -LiteralPath $mysql)) { Write-Log "[!!] 找不到 mysql\bin\mysql.exe" 'Red'; exit 2 }

# ---------------------------------------------------------------- 连接参数
# 不用 --defaults-extra-file：mysql.exe 打不开含中文的路径（C:\Users\李义山\...\Temp\x.cnf 会报
# "Failed to open required defaults file"），所以走 MYSQL_PWD 环境变量传口令（仅本进程可见）。
$dsn = @("--host=$host_", "--port=$port_", "--user=$user_", '--default-character-set=utf8mb4')
$env:MYSQL_PWD = $pass_

function Invoke-Sql([string]$sql) {
  $out = & $mysql @dsn --batch --skip-column-names $db_ -e $sql 2>&1
  return @{ code = $LASTEXITCODE; out = $out }
}

function Invoke-SqlFile([string]$file) {
  $p = Start-Process -FilePath $mysql -ArgumentList (@($dsn) + @($db_)) `
    -RedirectStandardInput $file -RedirectStandardOutput ($file + '.out.log') -RedirectStandardError ($file + '.err.log') `
    -NoNewWindow -Wait -PassThru
  return $p.ExitCode
}

try {
  # ---------------------------------------------------------------- 前置检查
  $probe = Invoke-Sql 'SELECT 1'
  if ($probe.code -ne 0) {
    Write-Log ("[!!] 连不上数据库 $host_`:$port_ / $db_，先启动 MySQL（tools\start-all.ps1）") 'Red'
    Write-Log ($probe.out -join "`n") 'Red'
    exit 3
  }

  $mk = Invoke-Sql "CREATE TABLE IF NOT EXISTS lv_schema_migration (filename varchar(255) NOT NULL, checksum char(64) NOT NULL, kind varchar(16) NOT NULL, applied_at datetime NOT NULL, PRIMARY KEY (filename)) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4"
  if ($mk.code -ne 0) { Write-Log '[!!] 建 lv_schema_migration 失败' 'Red'; Write-Log ($mk.out -join "`n") 'Red'; exit 4 }

  # ---------------------------------------------------------------- 逐个执行
  $files = @(Get-ChildItem -LiteralPath (Join-Path $Root 'tools\sql') -Filter 'V1__*.sql' | Sort-Object Name)
  if ($files.Count -eq 0) { Write-Log '[!!] tools\sql 下没有 V1__*.sql' 'Red'; exit 5 }

  Write-Log ''
  Write-Log ("=== 律衡 首次初始化（$($files.Count) 个脚本，库 $db_） ===") 'Cyan'
  if ($DryRun) { Write-Log '  [DryRun] 只列出将执行的脚本，不落库' 'Yellow' }

  $ran = 0; $skipped = 0; $failed = 0
  foreach ($f in $files) {
    $rel = 'tools/sql/' + $f.Name
    $sum = (Get-FileHash -LiteralPath $f.FullName -Algorithm SHA256).Hash.ToLower()
    $q = Invoke-Sql ("SELECT CONCAT(checksum, '|', kind) FROM lv_schema_migration WHERE filename='" + $rel.Replace("'", "''") + "'")
    $existing = ''
    if ($q.code -eq 0 -and $q.out -and ($q.out -join '').Trim().Length -gt 0) { $existing = ($q.out -join '').Trim() }

    if ($existing -and -not $Force) {
      $oldSum = ($existing -split '\|')[0]
      if ($oldSum -eq $sum) {
        Write-Log ("  [--] " + $f.Name + " 已应用（checksum 一致）")
        $skipped++
        continue
      }
      Write-Log ("  [!] " + $f.Name + " 内容已变更，按幂等脚本重跑") 'Yellow'
    }

    if ($DryRun) { Write-Log ("  [->] " + $f.Name + " （将执行）") 'Yellow'; $ran++; continue }

    $t0 = Get-Date
    $code = Invoke-SqlFile $f.FullName
    $ms = [int]((Get-Date) - $t0).TotalMilliseconds
    if ($code -ne 0) {
      Write-Log ("  [!!] " + $f.Name + " 失败（exit $code），见 " + $f.FullName + ".err.log") 'Red'
      $errLog = $f.FullName + '.err.log'
      if (Test-Path -LiteralPath $errLog) { Get-Content -LiteralPath $errLog -Encoding UTF8 | Select-Object -First 15 | ForEach-Object { Write-Log ('      ' + $_) 'Red' } }
      $failed++
      continue
    }
    $up = "INSERT INTO lv_schema_migration (filename, checksum, kind, applied_at) VALUES ('" + $rel.Replace("'", "''") + "', '$sum', 'migrate', NOW()) ON DUPLICATE KEY UPDATE checksum=VALUES(checksum), applied_at=NOW()"
    $u = Invoke-Sql $up
    if ($u.code -ne 0) { Write-Log ("  [!!] " + $f.Name + " 执行成功但记账失败") 'Red'; $failed++; continue }
    Write-Log ("  [OK] " + $f.Name + "（" + $ms + " ms）") 'Green'
    $ran++
    Remove-Item -LiteralPath ($f.FullName + '.out.log') -Force -ErrorAction SilentlyContinue
  }

  Write-Log ''
  Write-Log ("  执行 $ran 个 / 跳过 $skipped 个 / 失败 $failed 个")
  if ($failed -gt 0) { Write-Log '  有脚本失败，请按上面的日志修掉后重跑（脚本是幂等的，可安全重跑）' 'Red'; exit 6 }
  Write-Log '  首次初始化完成。' 'Green'
  exit 0
} finally {
  Remove-Item Env:\MYSQL_PWD -ErrorAction SilentlyContinue
}
