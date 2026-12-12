# 律衡 LawDesk · OCR 侧车启动（RapidOCR + PyMuPDF，默认 127.0.0.1:18083）
# 用法：
#   powershell -NoProfile -ExecutionPolicy Bypass -File D:\律衡\tools\start-sidecar.ps1
#   ... -Port 18083 -Wait 60 -NoWarmup
#
# 侧车是无窗口进程：pythonw.exe 跑 tools\sidecar\ocr_server.py，日志落 logs\ocr.*.log，
# 端口写 runtime\ocr.port（stop 与后端都按它对齐）。依赖装在 tools\sidecar\site（PYTHONPATH 注入），
# 因为随包的嵌入式 Python 没有 pip，也不该往它的 Lib\site-packages 里塞东西。
param(
  [int]$Port = 0,
  [int]$Wait = 60,
  [switch]$NoWarmup,
  [switch]$Force
)

$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $PSScriptRoot

function Get-OcrPortDefault {
  $ini = Join-Path $root 'config\db.ini'
  if (Test-Path -LiteralPath $ini) {
    foreach ($line in Get-Content -LiteralPath $ini -Encoding UTF8) {
      if ($line -match '^\s*ocr_port\s*=\s*(\d+)') { return [int]$Matches[1] }
    }
  }
  if ($env:LVHENG_OCR_PORT -and $env:LVHENG_OCR_PORT -match '^\d+$') { return [int]$env:LVHENG_OCR_PORT }
  return 18083
}

function Test-Port([int]$port) {
  $c = Get-NetTCPConnection -LocalPort $port -State Listen -ErrorAction SilentlyContinue
  return [bool]$c
}

function Get-OcrHealth([int]$port) {
  try {
    $r = Invoke-WebRequest -Uri ("http://127.0.0.1:$port/health") -UseBasicParsing -TimeoutSec 3
    if ($r.StatusCode -eq 200) { return ($r.Content | ConvertFrom-Json) }
  } catch { }
  return $null
}

if ($Port -le 0) { $Port = Get-OcrPortDefault }

# 已有实例：健康检查通过就直接复用
$health = Get-OcrHealth $Port
if ($health -and -not $Force) {
  Write-Host ("  [OK] OCR 侧车已在运行（127.0.0.1:$Port, pid " + $health.pid + "）") -ForegroundColor Green
  New-Item -ItemType Directory -Force -Path (Join-Path $root 'runtime') | Out-Null
  Set-Content -LiteralPath (Join-Path $root 'runtime\ocr.port') -Value $Port -Encoding ASCII
  exit 0
}

# 端口被别的进程占着（不是侧车）→ 往后找可用端口，避免顶掉用户的东西
if (Test-Port $Port) {
  $found = 0
  for ($p = $Port + 1; $p -le $Port + 20; $p++) {
    if (-not (Test-Port $p)) { $found = $p; break }
  }
  if ($found -eq 0) { Write-Host ("[!!] $Port 起的 20 个端口都被占用，无法启动 OCR 侧车") -ForegroundColor Red; exit 3 }
  Write-Host ("  [!] 端口 $Port 已被其它程序占用，改用 $found") -ForegroundColor Yellow
  $Port = $found
}

$pyDir = Join-Path $root 'runtime\python'
$py = Join-Path $pyDir 'pythonw.exe'
if (-not (Test-Path -LiteralPath $py)) { $py = Join-Path $pyDir 'python.exe' }
if (-not (Test-Path -LiteralPath $py)) { Write-Host "[!!] 找不到 runtime\python\python.exe" -ForegroundColor Red; exit 2 }

$server = Join-Path $root 'tools\sidecar\ocr_server.py'
if (-not (Test-Path -LiteralPath $server)) { Write-Host "[!!] 找不到 tools\sidecar\ocr_server.py" -ForegroundColor Red; exit 2 }

$siteCandidates = @(
  (Join-Path $root 'tools\sidecar\site'),
  (Join-Path $root 'build\out\sidecar\site')
)
$site = $null
foreach ($c in $siteCandidates) { if (Test-Path -LiteralPath (Join-Path $c 'rapidocr_onnxruntime')) { $site = $c; break } }
if (-not $site) {
  Write-Host '[!!] 找不到侧车依赖（tools\sidecar\site 或 build\out\sidecar\site），先跑 tools\build\build_all.ps1' -ForegroundColor Red
  exit 2
}

New-Item -ItemType Directory -Force -Path (Join-Path $root 'logs') | Out-Null
New-Item -ItemType Directory -Force -Path (Join-Path $root 'runtime') | Out-Null
New-Item -ItemType Directory -Force -Path (Join-Path $root 'data\ocr') | Out-Null

$argList = @($server, '--port', "$Port", '--host', '127.0.0.1', '--data-dir', (Join-Path $root 'data\ocr'))
if ($NoWarmup) { $argList += '--warmup' }   # ocr_server 里 --warmup 表示启动即加载模型；不想预热就不传

# 启动方式：Start-Process + 显式重定向 stdout/stderr。
# pythonw 没有控制台，不重定向的话 http.server 的 log_message 会因 sys.stdout 为 None 抛错；
# 也不要让子进程继承调用方的输出管道，否则嵌套调用（脚本调脚本）会一直等不返回。
$oldPath = $env:PYTHONPATH
$oldSite = $env:LVHENG_OCR_SITE
$env:PYTHONPATH = $site
$env:LVHENG_OCR_SITE = $site
try {
  Write-Host ("  启动 OCR 侧车（127.0.0.1:$Port）…")
  $proc = Start-Process -FilePath $py -ArgumentList $argList -WorkingDirectory $root -WindowStyle Hidden `
    -RedirectStandardOutput (Join-Path $root 'logs\ocr.out.log') `
    -RedirectStandardError (Join-Path $root 'logs\ocr.err.log') -PassThru
} finally {
  $env:PYTHONPATH = $oldPath
  $env:LVHENG_OCR_SITE = $oldSite
}

$ok = $false
for ($i = 0; $i -lt $Wait; $i++) {
  Start-Sleep -Seconds 1
  $h = Get-OcrHealth $Port
  if ($h) { $ok = $true; break }
  if ($proc -and $proc.HasExited) { break }
}
if (-not $ok) {
  Write-Host ("  [!!] OCR 侧车 $Wait 秒内没就绪，看 logs\ocr.err.log") -ForegroundColor Yellow
  if ($proc -and $proc.HasExited) { exit 4 } else { exit 0 }
}

Set-Content -LiteralPath (Join-Path $root 'runtime\ocr.port') -Value $Port -Encoding ASCII
$h = Get-OcrHealth $Port
$marks = @()
if ($h.ocr) { $marks += 'rapidocr' }
if ($h.pymupdf) { $marks += 'pymupdf' }
Write-Host ("  [OK] OCR 侧车已就绪（127.0.0.1:$Port, pid " + $h.pid + ", " + ($marks -join '+') + "）") -ForegroundColor Green
exit 0
