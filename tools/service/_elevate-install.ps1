# 以管理员身份启动 install-services.ps1，并把输出写到 install.log
$log  = Join-Path $PSScriptRoot 'install.log'
$ps1  = Join-Path $PSScriptRoot 'install-services.ps1'
if (Test-Path $log) { Remove-Item $log -Force }
$inner = "& { & '$ps1' *> '$log' }"
Start-Process -FilePath 'powershell' -Verb RunAs -ArgumentList '-NoProfile','-ExecutionPolicy','Bypass','-Command',$inner
Write-Output 'elevation-requested'
