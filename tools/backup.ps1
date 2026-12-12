# 律衡 每日备份脚本（LVHENG_MYSQL 服务 + 配置目录）
# 备份 lvheng 库（mysqldump 单事务）+ config 目录，保留最近 30 份，日志落 D:\律衡\logs\backup.log
$ErrorActionPreference = 'Continue'
$ROOT = Split-Path -Parent $PSScriptRoot
$BAK = Join-Path $ROOT 'backup'
$CONFIG = Join-Path $ROOT 'config'
$LOGS = Join-Path $ROOT 'logs'
$MYSQLDUMP = Join-Path $ROOT 'mysql\bin\mysqldump.exe'
$STAMP = Get-Date -Format 'yyyyMMdd-HHmmss'
New-Item -ItemType Directory -Force -Path $BAK, $LOGS | Out-Null

$rootPwd = ''  # 由下方 config\db.ini 读取，禁止写死
$ini = Join-Path $CONFIG 'db.ini'
if (Test-Path $ini) {
    foreach ($line in Get-Content $ini) {
        if ($line -match '^\s*root_password\s*=\s*(.+)\s*$') { $rootPwd = $Matches[1].Trim(); break }
    }
}

function Log($msg) {
    $line = "[{0}] {1}" -f (Get-Date -Format 'yyyy-MM-dd HH:mm:ss'), $msg
    Add-Content -Path (Join-Path $LOGS 'backup.log') -Value $line -Encoding utf8
    Write-Host $line
}

# 1) 数据库备份（单事务 + 无 --databases，避免恢复时写回主库）
$sql = Join-Path $BAK ("lvheng-{0}.sql" -f $STAMP)
try {
    & $MYSQLDUMP -uroot ("-p" + $rootPwd) --single-transaction --quick --routines --events --no-tablespaces lvheng 2>$null | Out-File -FilePath $sql -Encoding utf8
    if ((Test-Path $sql) -and ((Get-Item $sql).Length -gt 100000)) {
        Log ("DB 备份成功: " + (Split-Path $sql -Leaf) + " (" + [math]::Round((Get-Item $sql).Length / 1MB, 1) + " MB)")
    } else {
        Log "DB 备份失败：文件过小或未生成"
    }
} catch {
    Log ("DB 备份异常: " + $_.Exception.Message)
}

# 2) 配置目录备份
$cfgZip = Join-Path $BAK ("config-{0}.zip" -f $STAMP)
try {
    Compress-Archive -Path (Join-Path $CONFIG '*') -DestinationPath $cfgZip -Force
    Log ("配置备份成功: " + (Split-Path $cfgZip -Leaf))
} catch {
    Log ("配置备份异常: " + $_.Exception.Message)
}

# 3) 保留最近 30 份（按修改时间，删最老的）
$all = Get-ChildItem -Path $BAK -Filter 'lvheng-*.sql' | Sort-Object LastWriteTime -Descending
if ($all.Count -gt 30) {
    $all[30..($all.Count - 1)] | ForEach-Object { Remove-Item $_.FullName -Force; Log ("清理旧备份: " + $_.Name) }
}
$allCfg = Get-ChildItem -Path $BAK -Filter 'config-*.zip' | Sort-Object LastWriteTime -Descending
if ($allCfg.Count -gt 30) {
    $allCfg[30..($allCfg.Count - 1)] | ForEach-Object { Remove-Item $_.FullName -Force }
}

Log "备份完成"
