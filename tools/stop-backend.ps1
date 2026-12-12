$c=Get-NetTCPConnection -LocalPort 18080 -State Listen -ErrorAction SilentlyContinue|Select-Object -First 1
if($c){ Stop-Process -Id $c.OwningProcess -Force; Write-Output ("KILLED " + $c.OwningProcess) } else { Write-Output "NO_LISTENER" }
