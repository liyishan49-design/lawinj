# Publish the staged production build to ruoyi-ui\dist.
# Run by double-clicking publish-ui-dist.cmd as the signed-in user; no admin needed.
# Safe order: copy assets first, verify every asset referenced by the new index.html,
# then replace index.html last. Old chunk files stay behind (harmless), nothing is deleted.
$ErrorActionPreference = 'Stop'
$root = Split-Path $PSScriptRoot -Parent
$src = Join-Path $root '_buildtemp\dist-real'
$dst = Join-Path $root 'ruoyi-ui\dist'

if (-not (Test-Path (Join-Path $src 'index.html'))) { throw "Missing staged build: $src" }
if (-not (Test-Path (Join-Path $dst 'index.html'))) { throw "Missing live dist: $dst" }

$stamp = Get-Date -Format 'yyyyMMdd-HHmmss'
$backup = Join-Path $root ("backup\dist-index-" + $stamp)
New-Item -ItemType Directory -Force $backup | Out-Null
Copy-Item (Join-Path $dst 'index.html') (Join-Path $backup 'index.html') -Force
Write-Host ("Old index.html backed up to: " + $backup)

$srcHtml = Get-Content (Join-Path $src 'index.html') -Raw
$refs = [regex]::Matches($srcHtml, 'static/(?:js|css)/[^"''\s>]+')

# 1) Copy everything except the entry html, so a failure cannot leave the site half-switched.
$log = Join-Path $root '_buildtemp\publish-ui-robocopy.log'
robocopy $src $dst /E /R:1 /W:1 /XF index.html index.html.gz /NFL /NDL /NP /LOG:$log
$code = $LASTEXITCODE
if ($code -ge 8) { throw ("robocopy failed with exit " + $code + "; see " + $log) }
Write-Host ("assets copied (robocopy exit " + $code + ")")

# 2) Verify every asset the new page references is present before switching the entry.
$missing = @()
foreach ($m in $refs) {
  $rel = $m.Value -replace '/', '\'
  if (-not (Test-Path (Join-Path $dst $rel))) { $missing += $m.Value }
}
if ($missing.Count -gt 0) {
  Write-Host "ABORTED: old index.html kept; missing assets:"
  $missing | ForEach-Object { Write-Host ("  " + $_) }
  Read-Host "Press Enter to close"
  exit 2
}
Write-Host ("referenced assets present: " + $refs.Count + "/" + $refs.Count)

# 3) Switch the entry file last.
Copy-Item (Join-Path $src 'index.html') (Join-Path $dst 'index.html') -Force
if (Test-Path (Join-Path $src 'index.html.gz')) {
  Copy-Item (Join-Path $src 'index.html.gz') (Join-Path $dst 'index.html.gz') -Force
}
Remove-Item (Join-Path $dst '_probe.txt'), (Join-Path $dst '_perm_probe.txt') -Force -ErrorAction SilentlyContinue

$newHash = (Get-FileHash (Join-Path $src 'index.html') -Algorithm SHA256).Hash
$liveHash = (Get-FileHash (Join-Path $dst 'index.html') -Algorithm SHA256).Hash

Write-Host ""
Write-Host ("index.html updated : " + ($newHash -eq $liveHash))
Write-Host ("dist file count    : " + (Get-ChildItem $dst -Recurse -File).Count)
Write-Host ""
Write-Host "Done. Open http://127.0.0.1:8081/ and press Ctrl+F5."
Read-Host "Press Enter to close"
