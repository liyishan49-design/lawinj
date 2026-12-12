# 律衡 LawDesk · 一键全量构建（阶段 4）
# 用法：
#   powershell -NoProfile -ExecutionPolicy Bypass -File D:\律衡\tools\build\build_all.ps1
#   ... -SkipUi -SkipBackend -SkipSidecar -Out D:\律衡\build\out -PythonExe <系统 python>
#
# 做三件事，产物统一落到 build\out：
#   1) 前端  ruoyi-ui  → npm run build:prod → build\out\dist
#   2) 后端  ruoyi     → mvn package（临时 finalName，绝不碰生产 jar）→ build\out\ruoyi-admin.jar
#   3) 侧车  tools\sidecar → pip install --target build\out\sidecar\site
#
# 为什么后端要临时 finalName：
#   生产服务 LVHENG_APP 常驻占用 ruoyi\ruoyi-admin\target\ruoyi-admin.jar，
#   maven-jar-plugin 会就地覆盖，把正在跑的 JVM 的 jar 截断（2026-12-03 19:21 事故）。
#   这里改用 ruoyi-admin-build.jar，构建完再把 pom 还原。
param(
  [string]$Out = '',
  [switch]$SkipUi,
  [switch]$SkipBackend,
  [switch]$SkipSidecar,
  [string]$PythonExe = '',
  [string]$MavenRepo = '',
  [switch]$Quiet
)

$ErrorActionPreference = 'Stop'
$ProgressPreference = 'SilentlyContinue'

$repo = Split-Path -Parent (Split-Path -Parent $PSScriptRoot)   # tools\build -> 仓库根
if (-not $Out) { $Out = Join-Path $repo 'build\out' }
$Out = [System.IO.Path]::GetFullPath($Out)
if (-not (Test-Path -LiteralPath $Out)) { New-Item -ItemType Directory -Force -Path $Out | Out-Null }
if (-not $MavenRepo) {
  $defaultRepo = Join-Path $repo 'm2repo'
  if (Test-Path -LiteralPath $defaultRepo) { $MavenRepo = $defaultRepo } else { $MavenRepo = '' }
}
# 统一成绝对路径：相对路径会被 mvn 按 <模块目录> 解析，导致离线模式下找不到本地仓库
if ($MavenRepo -and (Test-Path -LiteralPath $MavenRepo)) {
  $MavenRepo = (Get-Item -LiteralPath $MavenRepo).FullName
}

function Say([string]$msg, [string]$color = 'Gray') { if (-not $Quiet) { Write-Host $msg -ForegroundColor $color } }
function Step([string]$msg) { Write-Host ''; Write-Host ("==> " + $msg) -ForegroundColor Cyan }
function Fail([string]$msg) { Write-Host ("[build] " + $msg) -ForegroundColor Red; exit 1 }

function Get-FreeName([string]$name) {
  if (-not (Get-Command $name -ErrorAction SilentlyContinue)) { return $null }
  return (Get-Command $name).Source
}

$started = Get-Date
$info = [ordered]@{
  builtAt   = $started.ToString('yyyy-MM-dd HH:mm:ss')
  machine   = $env:COMPUTERNAME
  repo      = $repo
  out       = $Out
  artifacts = @()
}

# ---------------------------------------------------------------- 1. 前端
if (-not $SkipUi) {
  Step '1/3 前端构建（npm run build:prod）'
  $uiDir = Join-Path $repo 'ruoyi-ui'
  if (-not (Test-Path -LiteralPath (Join-Path $uiDir 'package.json'))) { Fail "找不到 $uiDir\package.json" }
  $nodeDir = Join-Path $repo 'node18'
  $npm = Join-Path $nodeDir 'npm.cmd'
  if (-not (Test-Path -LiteralPath $npm)) { $npm = Get-FreeName 'npm.cmd' }
  if (-not $npm) { Fail '找不到 npm.cmd（仓库自带 node18 或系统 Node 均可）' }
  if (Test-Path -LiteralPath (Join-Path $nodeDir 'node.exe')) {
    $env:PATH = $nodeDir + ';' + $env:PATH
    Say ("  node: " + (Join-Path $nodeDir 'node.exe'))
  }
  if (-not (Test-Path -LiteralPath (Join-Path $uiDir 'node_modules'))) {
    Say '  node_modules 不存在，先 npm install …' 'Yellow'
    & $npm install --no-audit --no-fund --prefix $uiDir
    if ($LASTEXITCODE -ne 0) { Fail 'npm install 失败' }
  }
  Push-Location $uiDir
  try {
    $env:NODE_OPTIONS = ''
    & $npm run build:prod
    if ($LASTEXITCODE -ne 0) { Fail 'npm run build:prod 失败' }
  } finally { Pop-Location }
  $distSrc = Join-Path $uiDir 'dist'
  if (-not (Test-Path -LiteralPath (Join-Path $distSrc 'index.html'))) { Fail '前端构建后没有 dist\index.html' }
  $distDst = Join-Path $Out 'dist'
  if (Test-Path -LiteralPath $distDst) { Remove-Item -LiteralPath $distDst -Recurse -Force }
  Copy-Item -LiteralPath $distSrc -Destination $distDst -Recurse -Force
  $idxHash = (Get-FileHash -LiteralPath (Join-Path $distDst 'index.html') -Algorithm SHA256).Hash
  $info.artifacts += [ordered]@{ kind = 'ui-dist'; path = $distDst; sha256 = $idxHash }
  Say ("  dist -> " + $distDst) 'Green'
}

# ---------------------------------------------------------------- 2. 后端
if (-not $SkipBackend) {
  Step '2/3 后端打包（mvn package，临时 finalName）'
  $ruoyiDir = Join-Path $repo 'ruoyi'
  $pom = Join-Path $ruoyiDir 'pom.xml'
  $adminPom = Join-Path $ruoyiDir 'ruoyi-admin\pom.xml'
  if (-not (Test-Path -LiteralPath $adminPom)) { Fail '找不到 ruoyi\ruoyi-admin\pom.xml' }

  $jdk = Join-Path $repo 'jdk'
  if (Test-Path -LiteralPath (Join-Path $jdk 'bin\java.exe')) { $env:JAVA_HOME = $jdk }
  elseif (-not $env:JAVA_HOME) { Fail '没有 JAVA_HOME，且仓库内没有 jdk\' }
  $mvnDir = Join-Path $repo 'maven\bin'
  $mvn = Join-Path $mvnDir 'mvn.cmd'
  if (-not (Test-Path -LiteralPath $mvn)) { $mvn = Get-FreeName 'mvn.cmd' }
  if (-not $mvn) { Fail '找不到 mvn.cmd' }
  if (Test-Path -LiteralPath $mvnDir) { $env:PATH = $mvnDir + ';' + $env:PATH }

  $origText = [System.IO.File]::ReadAllText($adminPom)
  $hadBom = ($origText.Length -gt 0 -and [int][char]$origText[0] -eq 0xFEFF)
  $buildName = 'ruoyi-admin-build'
  $patched = $origText
  $finalNamePattern = '(?s)<finalName>\s*\$\{project\.artifactId\}\s*</finalName>'
  if ($patched -match $finalNamePattern) {
    $patched = [regex]::Replace($patched, $finalNamePattern, "<finalName>$buildName</finalName>", 1)
  } elseif ($patched -match '(?s)<finalName>[^<]*</finalName>') {
    $patched = [regex]::Replace($patched, '(?s)<finalName>[^<]*</finalName>', "<finalName>$buildName</finalName>", 1)
  } else {
    Fail 'ruoyi-admin\pom.xml 里没有 <finalName>，请手工确认打包方式'
  }
  try {
    [System.IO.File]::WriteAllText($adminPom, $patched, (New-Object System.Text.UTF8Encoding($hadBom)))
    Say ("  finalName -> " + $buildName + "（构建完自动还原）")
    Say ("  本地仓库 -> " + $(if ($MavenRepo) { $MavenRepo } else { '(默认)' }))
    # 注意：不要用数组 splat（& $mvn @args）——实测 PowerShell 5.1 + mvn.cmd 下会丢参数
    # （-o 或 -Dmaven.repo.local 被吞掉，表现为「离线模式找不到 spring-boot-dependencies」）。
    # 直接写字面参数最稳。
    Push-Location $ruoyiDir
    try {
      if ($MavenRepo) {
        & $mvn '-o' '-DskipTests' ('-Dmaven.repo.local=' + $MavenRepo) 'package'
      } else {
        & $mvn '-DskipTests' 'package'
      }
      if ($LASTEXITCODE -ne 0) { Fail 'mvn package 失败（日志见上）' }
    } finally { Pop-Location }
  } finally {
    [System.IO.File]::WriteAllText($adminPom, $origText, (New-Object System.Text.UTF8Encoding($hadBom)))
    Say '  pom.xml 已还原'
  }

  $jarSrc = Join-Path $ruoyiDir ('ruoyi-admin\target\' + $buildName + '.jar')
  if (-not (Test-Path -LiteralPath $jarSrc)) { Fail "打包成功但找不到 $jarSrc" }
  $jarDst = Join-Path $Out 'ruoyi-admin.jar'
  Copy-Item -LiteralPath $jarSrc -Destination $jarDst -Force
  $jarHash = (Get-FileHash -LiteralPath $jarDst -Algorithm SHA256).Hash
  $size = (Get-Item -LiteralPath $jarDst).Length
  $info.artifacts += [ordered]@{ kind = 'backend-jar'; path = $jarDst; size = $size; sha256 = $jarHash }
  Say ("  jar -> $jarDst ($([math]::Round($size/1MB,1)) MB, sha256 $($jarHash.Substring(0,12))…)") 'Green'
}

# ---------------------------------------------------------------- 3. OCR 侧车
if (-not $SkipSidecar) {
  Step '3/3 OCR 侧车依赖（RapidOCR + PyMuPDF）'
  $sidecarOut = Join-Path $Out 'sidecar'
  $siteDir = Join-Path $sidecarOut 'site'
  if (-not (Test-Path -LiteralPath $sidecarOut)) { New-Item -ItemType Directory -Force -Path $sidecarOut | Out-Null }
  Copy-Item -LiteralPath (Join-Path $repo 'tools\sidecar\ocr_server.py') -Destination (Join-Path $sidecarOut 'ocr_server.py') -Force
  Copy-Item -LiteralPath (Join-Path $repo 'tools\sidecar\export_annotated_docx.py') -Destination (Join-Path $sidecarOut 'export_annotated_docx.py') -Force
  Copy-Item -LiteralPath (Join-Path $repo 'tools\sidecar\requirements.txt') -Destination (Join-Path $sidecarOut 'requirements.txt') -Force

  $needInstall = $true
  if (Test-Path -LiteralPath (Join-Path $siteDir 'rapidocr_onnxruntime')) { $needInstall = $false }
  if (-not $needInstall) {
    Say '  site\ 已存在，跳过 pip（要强制重装加 -ReinstallSidecar）'
  }
  if ($needInstall -or $ReinstallSidecar) {
    $py = $PythonExe
    if (-not $py) {
      $candidates = @(
        (Join-Path $repo 'runtime\python\python.exe'),
        "$env:LOCALAPPDATA\Programs\Python\Python312\python.exe",
        "$env:LOCALAPPDATA\Programs\Python\Python311\python.exe"
      )
      foreach ($c in $candidates) { if ($c -and (Test-Path -LiteralPath $c)) { $py = $c; break } }
    }
    if (-not $py) { $py = Get-FreeName 'python.exe' }
    if (-not $py) { Fail '找不到可用的 python.exe（-PythonExe 指定）' }
    $hasPip = $false
    try { & $py -m pip --version 2>$null | Out-Null; if ($LASTEXITCODE -eq 0) { $hasPip = $true } } catch { }
    if (-not $hasPip) { Fail "$py 没有 pip，请用系统 Python 3.12（-PythonExe 指定）" }
    Say ("  pip install --target site（使用 " + $py + "）…")
    if (Test-Path -LiteralPath $siteDir) { Remove-Item -LiteralPath $siteDir -Recurse -Force }
    New-Item -ItemType Directory -Force -Path $siteDir | Out-Null
    & $py -m pip install --disable-pip-version-check --no-warn-script-location -q --target $siteDir -r (Join-Path $sidecarOut 'requirements.txt')
    if ($LASTEXITCODE -ne 0) { Fail 'pip install 侧车依赖失败' }
  }
  if (-not (Test-Path -LiteralPath (Join-Path $siteDir 'rapidocr_onnxruntime'))) { Fail '侧车 site 目录里没有 rapidocr_onnxruntime' }
  if (-not (Test-Path -LiteralPath (Join-Path $siteDir 'fitz'))) { Fail '侧车 site 目录里没有 PyMuPDF(fitz)' }
  $siteSize = (Get-ChildItem -LiteralPath $siteDir -Recurse -File | Measure-Object -Property Length -Sum).Sum
  $info.artifacts += [ordered]@{ kind = 'sidecar-site'; path = $siteDir; size = $siteSize }
  Say ("  sidecar -> $siteDir ($([math]::Round($siteSize/1MB,1)) MB)") 'Green'
}

# ---------------------------------------------------------------- 汇总
$info.elapsedSeconds = [int]((Get-Date) - $started).TotalSeconds
$infoText = $info | ConvertTo-Json -Depth 6
$infoPath = Join-Path $Out 'build-info.json'
[System.IO.File]::WriteAllText($infoPath, $infoText, (New-Object System.Text.UTF8Encoding($false)))

Write-Host ''
Write-Host '=== 构建完成 ===' -ForegroundColor Cyan
Write-Host ("  产物目录： " + $Out)
foreach ($a in $info.artifacts) {
  $extra = ''
  if ($a.size) { $extra = '  ' + [math]::Round($a.size/1MB,1) + ' MB' }
  Write-Host ("  - " + $a.kind + $extra + "  " + $a.path)
}
Write-Host ("  构建信息： " + $infoPath)
Write-Host ("  用时：" + $info.elapsedSeconds + " 秒")
Write-Host ''
Write-Host '下一步：编译安装包 → tools\installer\lvheng.iss（见 docs\BUILD_INSTALLER.md）' -ForegroundColor Yellow
exit 0
