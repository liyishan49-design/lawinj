# 律衡 恢复脚本（恢复指定备份到 lvheng 库）
# 用法：右键管理员运行，或 powershell -File restore.ps1 -File "D:\律衡\backup\lvheng-20261120-020000.sql"
param([string]$File)
$ErrorActionPreference = 'Stop'
$ROOT = Split-Path -Parent $PSScriptRoot
$MYSQL = Join-Path $ROOT 'mysql\bin\mysql.exe'

$rootPwd = ''  # 由下方 config\db.ini 读取，禁止写死
$ini = Join-Path $ROOT 'config\db.ini'
if (Test-Path $ini) {
    foreach ($line in Get-Content $ini) {
        if ($line -match '^\s*root_password\s*=\s*(.+)\s*$') { $rootPwd = $Matches[1].Trim(); break }
    }
}

if (-not $File) {
    $BAK = Join-Path $ROOT 'backup'
    $list = Get-ChildItem -Path $BAK -Filter 'lvheng-*.sql' | Sort-Object LastWriteTime -Descending | Select-Object -First 10
    Write-Host "可用的备份（最近 10 份）："
    $list | ForEach-Object { Write-Host ("  " + $_.Name + "  (" + [math]::Round($_.Length / 1MB, 1) + " MB, " + $_.LastWriteTime.ToString('yyyy-MM-dd HH:mm') + ")") }
    Write-Host "用法：restore.ps1 -File ""<完整路径>"""
    exit 1
}

if (-not (Test-Path $File)) { Write-Host "备份文件不存在: $File"; exit 1 }

Write-Host "即将把 $File 恢复到 lvheng 库（会覆盖现有数据）。确认继续？(输入 YES)"
$ok = Read-Host
if ($ok -ne 'YES') { Write-Host "已取消"; exit 0 }

Get-Content $File -Encoding utf8 | & $MYSQL --connect-timeout=10 -uroot ("-p" + $rootPwd) lvheng 2>&1
Write-Host "恢复完成，退出码 $LASTEXITCODE"
