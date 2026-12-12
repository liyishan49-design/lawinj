# 律衡安装包 · 把 JDK / Python / MySQL / Redis / WinSW 下载到 staging。
# 这些大文件不进 git。校验不对就删除并停止，避免把残包编进 Setup.exe。
# 用法：powershell -NoProfile -ExecutionPolicy Bypass -File tools\installer\prepare-payload.ps1
# 固定版本与校验见 BUILD.md。重复运行会重做 staging 目录，但保留已校验的 _cache。

$ErrorActionPreference = 'Stop'

$staging = Join-Path $PSScriptRoot 'staging'
$cache = Join-Path $staging '_cache'
$work = Join-Path $staging '_work'
New-Item -ItemType Directory -Force -Path $cache | Out-Null

function Say([string]$Message) { Write-Host $Message }

function Assert-Mz([string]$Path) {
  $fs = [IO.File]::OpenRead($Path)
  try {
    $b0 = $fs.ReadByte()
    $b1 = $fs.ReadByte()
    if ($b0 -ne 0x4D -or $b1 -ne 0x5A) { throw ('不是 Windows 可执行文件：' + $Path) }
  } finally { $fs.Dispose() }
}

function Get-LvPinned([string]$Url, [string]$Dest, [string]$Sha256, [string]$Md5) {
  $sha = $Sha256.ToLower()
  $fresh = $false
  if (Test-Path -LiteralPath $Dest) {
    $got = (Get-FileHash -Algorithm SHA256 -LiteralPath $Dest).Hash.ToLower()
    if ($got -ne $sha) {
      Say ('缓存校验不对，重新下载：' + (Split-Path -Leaf $Dest))
      Remove-Item -LiteralPath $Dest -Force
    }
  }
  if (-not (Test-Path -LiteralPath $Dest)) {
    Say ('下载 ' + $Url)
    $curl = Get-Command curl.exe -ErrorAction SilentlyContinue
    if ($curl) {
      & curl.exe -fL --retry 3 --retry-delay 2 -o $Dest $Url
      if ($LASTEXITCODE -ne 0) { throw ('下载失败：' + $Url) }
    } else {
      [Net.ServicePointManager]::SecurityProtocol = [Net.SecurityProtocolType]::Tls12
      Invoke-WebRequest -Uri $Url -OutFile $Dest -UseBasicParsing
    }
    $fresh = $true
  } else {
    Say ('使用已校验缓存：' + (Split-Path -Leaf $Dest))
  }
  $got = (Get-FileHash -Algorithm SHA256 -LiteralPath $Dest).Hash.ToLower()
  if ($got -ne $sha) {
    Remove-Item -LiteralPath $Dest -Force -ErrorAction SilentlyContinue
    throw ('SHA256 不一致，已删除：' + $Dest + ' 得到 ' + $got)
  }
  if ($Md5) {
    $md = (Get-FileHash -Algorithm MD5 -LiteralPath $Dest).Hash.ToLower()
    if ($md -ne $Md5.ToLower()) {
      Remove-Item -LiteralPath $Dest -Force -ErrorAction SilentlyContinue
      throw ('与官方 MD5 清单不一致，已删除：' + $Dest + ' 得到 ' + $md)
    }
  }
  if ($fresh) { Say ('校验通过：' + (Split-Path -Leaf $Dest)) }
}

function Expand-LvZip([string]$Zip, [string]$Dest) {
  if (Test-Path -LiteralPath $Dest) { Remove-Item -LiteralPath $Dest -Recurse -Force }
  New-Item -ItemType Directory -Force -Path $Dest | Out-Null
  Expand-Archive -LiteralPath $Zip -DestinationPath $Dest -Force
  $children = @(Get-ChildItem -LiteralPath $Dest -Force)
  if ($children.Count -eq 1 -and $children[0].PSIsContainer) {
    $inner = $children[0].FullName
    Get-ChildItem -LiteralPath $inner -Force | ForEach-Object {
      Move-Item -LiteralPath $_.FullName -Destination $Dest
    }
    Remove-Item -LiteralPath $inner -Force
  }
}

function Remove-Tree([string]$Path) {
  if (Test-Path -LiteralPath $Path) { Remove-Item -LiteralPath $Path -Recurse -Force }
}

# 官方校验：
# JDK  SHA256 来自 Adoptium 的 .zip.sha256.txt
# MySQL MD5 来自 cdn.mysql.com/archives 上的 .zip.md5，SHA256 是同一份文件
# Python SHA256 与 python.org 的 SPDX（SPDXRef-PACKAGE-cpython）一致
# WinSW / Redis 的上游发布页没有单独的校验文件，下面的 SHA256 钉死的是 GitHub Release 上的那个资产
$jdkZip = Join-Path $cache 'OpenJDK17U-jdk_x64_windows_hotspot_17.0.12_7.zip'
$pyZip = Join-Path $cache 'python-3.12.7-embed-amd64.zip'
$myZip = Join-Path $cache 'mysql-8.0.40-winx64.zip'
$redisZip = Join-Path $cache 'Redis-x64-5.0.14.1.zip'
$winswExe = Join-Path $cache 'WinSW-x64.exe'

Get-LvPinned 'https://github.com/adoptium/temurin17-binaries/releases/download/jdk-17.0.12%2B7/OpenJDK17U-jdk_x64_windows_hotspot_17.0.12_7.zip' $jdkZip '052049d687ebfda6a4032d54afcd0da6549a23bc2ed04cfaa509746eeacbae71' ''
Get-LvPinned 'https://www.python.org/ftp/python/3.12.7/python-3.12.7-embed-amd64.zip' $pyZip '0d57bb6cb078b74d23dbfe91f77d6780d45bed328911609f1f7ee2ba1606bf44' ''
Get-LvPinned 'https://cdn.mysql.com/archives/mysql-8.0/mysql-8.0.40-winx64.zip' $myZip '7c3f1c09ba1b4a82df32a8d889533fceaf2692383e386a04ee708a12de66f129' 'ec860ae36108eeb265f085cbd2d8a042'
Get-LvPinned 'https://github.com/tporadowski/redis/releases/download/v5.0.14.1/Redis-x64-5.0.14.1.zip' $redisZip '018ea18a35876383cbb5f4cd0258adfc87747cf9d619bce1cf73a2e36f720ccf' ''
Get-LvPinned 'https://github.com/winsw/winsw/releases/download/v2.12.0/WinSW-x64.exe' $winswExe '05b82d46ad331cc16bdc00de5c6332c1ef818df8ceefcd49c726553209b3a0da' ''

Say '解压到 staging …'
$jdkDest = Join-Path $staging 'jdk'
$pyDest = Join-Path $staging 'runtime\python'
$myDest = Join-Path $staging 'mysql'
$redisDest = Join-Path $staging 'redis'
$dlDest = Join-Path $staging 'downloads'
Remove-Tree $work
New-Item -ItemType Directory -Force -Path $work | Out-Null

Expand-LvZip $jdkZip $jdkDest
Expand-LvZip $pyZip $pyDest
Expand-LvZip $myZip $myDest

$redisExtract = Join-Path $work 'redis'
Expand-LvZip $redisZip $redisExtract
Remove-Tree $redisDest
New-Item -ItemType Directory -Force -Path $redisDest | Out-Null
foreach ($name in @('redis-server.exe', 'redis-cli.exe', 'EventLog.dll')) {
  $src = Join-Path $redisExtract $name
  if (-not (Test-Path -LiteralPath $src)) { throw ('Redis 压缩包里没有 ' + $name) }
  Copy-Item -LiteralPath $src -Destination (Join-Path $redisDest $name) -Force
}

Remove-Tree $dlDest
New-Item -ItemType Directory -Force -Path $dlDest | Out-Null
Copy-Item -LiteralPath $winswExe -Destination (Join-Path $dlDest 'WinSW-x64.exe') -Force

foreach ($rel in @('include', 'mysql-test', 'docs')) {
  $p = Join-Path $myDest $rel
  if (Test-Path -LiteralPath $p) { Remove-Item -LiteralPath $p -Recurse -Force }
}
Get-ChildItem -LiteralPath $myDest -Recurse -File | Where-Object {
  $_.Extension -eq '.pdb' -or $_.Extension -eq '.lib' -or $_.Extension -eq '.exp' -or $_.Name -like '*-debug.dll'
} | Remove-Item -Force

$need = @(
  (Join-Path $jdkDest 'bin\java.exe'),
  (Join-Path $pyDest 'python.exe'),
  (Join-Path $pyDest 'pythonw.exe'),
  (Join-Path $myDest 'bin\mysqld.exe'),
  (Join-Path $myDest 'bin\mysql.exe'),
  (Join-Path $myDest 'bin\mysqladmin.exe'),
  (Join-Path $redisDest 'redis-server.exe'),
  (Join-Path $dlDest 'WinSW-x64.exe')
)
foreach ($p in $need) {
  if (-not (Test-Path -LiteralPath $p)) { throw ('staging 缺少 ' + $p) }
  if ($p -like '*.exe') { Assert-Mz $p }
}
$errmsg = Get-ChildItem -LiteralPath (Join-Path $myDest 'share') -Recurse -Filter 'errmsg.sys' -ErrorAction SilentlyContinue | Select-Object -First 1
if (-not $errmsg) { throw 'MySQL share 里没有 errmsg.sys，不能拿去安装' }

$banned = @('secrets.env', 'secrets.ini', 'db.ini', 'mysql-root.cnf', 'mysql-app.cnf', 'LVHENG_APP.xml')
$trees = @($jdkDest, $pyDest, $myDest, $redisDest, $dlDest)
foreach ($tree in $trees) {
  Get-ChildItem -LiteralPath $tree -Recurse -File -Force | Where-Object { $banned -contains $_.Name } | ForEach-Object {
    throw ('暂存目录里出现不能打包的文件：' + $_.FullName)
  }
}

$versions = @(
  'Temurin JDK 17.0.12+7',
  'Python 3.12.7 embeddable amd64',
  'MySQL Community Server 8.0.40 winx64',
  'Redis 5.0.14.1 for Windows (tporadowski)',
  'WinSW 2.12.0 WinSW-x64.exe'
)
[IO.File]::WriteAllLines((Join-Path $staging 'VERSIONS.txt'), $versions)
Remove-Tree $work
Say '准备完成。staging 不要提交。下一步用 ISCC 编译 tools\installer\lvheng.iss 。'
