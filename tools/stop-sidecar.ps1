# 律衡 LawDesk · OCR 侧车停止（先 POST /shutdown，超时再按端口兜底）
# 用法：powershell -NoProfile -ExecutionPolicy Bypass -File D:\律衡\tools\stop-sidecar.ps1 [-Wait 15]
param([int]$Wait = 15)

$ErrorActionPreference = 'SilentlyContinue'
$root = Split-Path -Parent $PSScriptRoot
$portFile = Join-Path $root 'runtime\ocr.port'
$port = 0
if (Test-Path -LiteralPath $portFile) {
  $raw = (Get-Content -LiteralPath $portFile -Raw).Trim()
  if ($raw -match '^\d+$') { $port = [int]$raw }
}
if ($port -le 0 -and $env:LVHENG_OCR_PORT -match '^\d+$') { $port = [int]$env:LVHENG_OCR_PORT }
if ($port -le 0) { $port = 18083 }

function Get-OcrHealth([int]$p) {
  try {
    $r = Invoke-WebRequest -Uri ("http://127.0.0.1:$p/health") -UseBasicParsing -TimeoutSec 2
    if ($r.StatusCode -eq 200) { return ($r.Content | ConvertFrom-Json) }
  } catch { }
  return $null
}

$h = Get-OcrHealth $port
if (-not $h) {
  Write-Host ("  [--] OCR 侧车未运行（:$port）")
  Remove-Item -LiteralPath $portFile -Force -ErrorAction SilentlyContinue
  exit 0
}

Write-Host ("  停止 OCR 侧车（127.0.0.1:$port, pid " + $h.pid + "）…")
try {
  Invoke-WebRequest -Uri ("http://127.0.0.1:$port/shutdown") -Method Post -UseBasicParsing -TimeoutSec 3 | Out-Null
} catch { }

$stopped = $false
for ($i = 0; $i -lt $Wait; $i++) {
  Start-Sleep -Seconds 1
  if (-not (Get-OcrHealth $port)) { $stopped = $true; break }
}

if (-not $stopped) {
  $pid2 = $h.pid
  if ($pid2) {
    Write-Host "  [!] 优雅停机超时，结束进程 $pid2" -ForegroundColor Yellow
    Stop-Process -Id $pid2 -Force -ErrorAction SilentlyContinue
    Start-Sleep -Milliseconds 600
  }
}

Remove-Item -LiteralPath $portFile -Force -ErrorAction SilentlyContinue
if (Get-OcrHealth $port) { Write-Host ("  [!!] OCR 侧车仍在监听 :$port") -ForegroundColor Red; exit 1 }
Write-Host '  [OK] OCR 侧车已停止' -ForegroundColor Green
exit 0
