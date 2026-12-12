# Stop LVHENG_APP to release ruoyi-admin.jar file lock
Stop-Service LVHENG_APP -Force -ErrorAction SilentlyContinue
Start-Sleep -Seconds 3

Write-Host "Compiling backend..."
& 'D:\律衡\tools\build-backend.cmd'

Write-Host "Compile done, restarting LVHENG_APP..."
Start-Service LVHENG_APP

$ready = $false
for ($i = 0; $i -lt 60; $i++) {
    Start-Sleep -Seconds 2
    try {
        $r = Invoke-WebRequest -Uri 'http://127.0.0.1:18080/health' -UseBasicParsing -TimeoutSec 2
        if ($r.StatusCode -eq 200) { $ready = $true; break }
    } catch {}
}
if ($ready) {
    Write-Host "DONE: backend compiled, LVHENG_APP restarted, /health OK."
} else {
    Write-Host "WARNING: LVHENG_APP started but /health not ready in 120s. Check D:\律衡\logs."
}
