# 律衡 LawDesk · 打包（生成可分发的完整运行包）
# 用法：powershell -NoProfile -ExecutionPolicy Bypass -File D:\律衡\tools\package.ps1 [-Out "D:\律衡包\律衡-ruoyi.zip"]
# 包含：mysql（含 data）、redis、jdk、runtime、ruoyi（含 target jar）、ruoyi-ui\dist、tools、docs、启动/停止脚本
# 排除：构建期依赖（m2repo、node_modules、downloads）、.git、日志、前端源码（已构建进 dist）
param([string]$Out = 'D:\律衡包\律衡-法务工作台-ruoyi.zip')
$ErrorActionPreference = 'Stop'
Add-Type -AssemblyName System.IO.Compression.FileSystem
Add-Type -AssemblyName System.IO.Compression

$root = 'D:\律衡'
$excludeDirs = @('m2repo', 'downloads', 'backup', '_buildtemp', 'client',
                  'npm-cache', 'autoloop', '_chromeprofile2', '_chromeprofile',
                  '交付包', '.shots', '.acl-recovery', '_wtest', '_test', '.pytest_cache')
$excludeSub  = @('node_modules', '.git', 'target\classes', 'target\generated-sources')
$excludeFileExt = @('.log')
$excludeFileNames = @('nohup.out', '.DS_Store', 'LVHENG_APP.xml', 'LVHENG_WEB.xml', 'LvhengCodeSigning.pfx',
                       'db.ini', 'secrets.ini', 'mysql-credentials.md')
# 真实 service xml 含明文密钥，交付包只带 .example 占位版
# 说明：autoloop 是夜间自动化代理（含 hub.db、config.json 里的 owner 密钥），绝不可进交付包
#      mysql\data 目前仍随包带走（含现有业务数据），对外交付前需另行处理
# 交付前必须剔除的敏感/临时产物（明文数据库凭据、日常记录、截图、销售物料）
$excludeRel = @('docs\mysql-credentials.md', 'docs\mysql-credentials.txt')
$excludeRelDir = @('tools\installer\staging', 'tools\installer\output', 'docs\daily', 'docs\shots', 'docs\sales', 'docs\_preview', 'tools\__pycache__', '收件箱', '.acl-recovery', 'tmp')

$outDir = Split-Path $Out -Parent
if (-not (Test-Path $outDir)) { New-Item -ItemType Directory -Path $outDir -Force | Out-Null }
if (Test-Path $Out) { Remove-Item $Out -Force }

Write-Host "收集文件 …"
$files = New-Object System.Collections.Generic.List[string]
Get-ChildItem -Path $root -Recurse -File -ErrorAction SilentlyContinue | ForEach-Object {
  $rel = $_.FullName.Substring($root.Length).TrimStart('\')
  $top = ($rel -split '\\')[0]
  if ($excludeDirs -contains $top) { return }
  foreach ($s in $excludeSub) { if ($rel -like "*\$s\*" -or $rel -like "$s\*") { return } }
  if ($excludeFileExt -contains $_.Extension) { return }
  if ($excludeFileNames -contains $_.Name) { return }
  foreach ($r in $excludeRel) { if ($rel -eq $r) { return } }
  foreach ($d in $excludeRelDir) { if ($rel -like "$d\*" -or $rel -eq $d) { return } }
  # 临时脚本（tools\_xxx.py / _xxx.ps1）不进交付包
  if ($rel -like 'tools\_*') { return }
  # 前端源码不进包（dist 已含构建产物），但保留 lvheng 引擎脚本的来源说明
  if ($rel -like 'ruoyi-ui\src\*' -or $rel -like 'ruoyi-ui\public\*' -or $rel -like 'ruoyi-ui\node_modules\*') { return }
  $files.Add($_.FullName) | Out-Null
}
# 客户端：client\dist 整体并入 客户端/（解压后仍由 安装客户端.cmd 复制到 D:\LawDeskClient 英文路径）
$extraEntries = New-Object System.Collections.Generic.List[object]
$clientDist = Join-Path $root 'client\dist'
if (Test-Path $clientDist) {
  Get-ChildItem -Path $clientDist -Recurse -File -ErrorAction SilentlyContinue | ForEach-Object {
    $relc = $_.FullName.Substring($clientDist.Length).TrimStart('\').Replace('\', '/')
    $extraEntries.Add([pscustomobject]@{ Path = $_.FullName; Entry = '律衡-法务工作台/客户端/' + $relc }) | Out-Null
  }
  Write-Host ("客户端条目：{0} 个" -f $extraEntries.Count)
} else {
  Write-Host "未找到 client\dist，交付包将不含桌面客户端" -ForegroundColor Yellow
}

$total = ($files | ForEach-Object { (Get-Item $_).Length } | Measure-Object -Sum).Sum
$total += ($extraEntries | ForEach-Object { (Get-Item $_.Path).Length } | Measure-Object -Sum).Sum
Write-Host ("共 {0} 个文件，{1:N0} MB，开始压缩到 {2}" -f $files.Count, ($total / 1MB), $Out)

$zip = [System.IO.Compression.ZipFile]::Open($Out, [System.IO.Compression.ZipArchiveMode]::Create)
try {
  $i = 0
  foreach ($f in $files) {
    $rel = $f.Substring($root.Length).TrimStart('\').Replace('\', '/')
    $entry = $zip.CreateEntry('律衡-法务工作台/' + $rel, [System.IO.Compression.CompressionLevel]::Optimal)
    $es = $entry.Open()
    # 用共享读打开：MySQL/Redis 正在使用的数据文件默认是排他写，OpenRead 会抛 IOException
    $fs = New-Object System.IO.FileStream($f, [System.IO.FileMode]::Open, [System.IO.FileAccess]::Read, [System.IO.FileShare]::ReadWrite)
    try { $fs.CopyTo($es) } finally { $fs.Dispose(); $es.Dispose() }
    $i++
    if ($i % 500 -eq 0) { Write-Host ("  已写入 {0}/{1}" -f $i, $files.Count) }
  }
  foreach ($e in $extraEntries) {
    $entry = $zip.CreateEntry($e.Entry, [System.IO.Compression.CompressionLevel]::Optimal)
    $es = $entry.Open()
    $fs = New-Object System.IO.FileStream($e.Path, [System.IO.FileMode]::Open, [System.IO.FileAccess]::Read, [System.IO.FileShare]::ReadWrite)
    try { $fs.CopyTo($es) } finally { $fs.Dispose(); $es.Dispose() }
  }
  if ($extraEntries.Count -gt 0) { Write-Host ("  已写入客户端 {0} 个文件" -f $extraEntries.Count) }
} finally {
  $zip.Dispose()
}
$size = (Get-Item $Out).Length
Write-Host ("完成：{0}（{1:N0} MB）。解压后双击「启动律衡.cmd」即可运行。" -f $Out, ($size / 1MB)) -ForegroundColor Green
