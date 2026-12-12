# 律衡客户端 安装脚本
# 作用：把本文件夹里的客户端复制到 D:\LawDeskClient（纯英文路径，WebView2 要求），
#       创建桌面快捷方式，然后启动一次。
# 用法：双击同目录的「安装客户端.cmd」（会请求一次管理员以外的普通权限即可）。

$ErrorActionPreference = 'Stop'
chcp 65001 > $null

$src    = Split-Path -Parent $MyInvocation.MyCommand.Path
$target = 'D:\LawDeskClient'
$exe    = '律衡客户端.exe'

$need = @($exe, 'Microsoft.Web.WebView2.Core.dll', 'Microsoft.Web.WebView2.WinForms.dll', 'WebView2Loader.dll', 'offline.html')
foreach ($f in $need) {
    if (-not (Test-Path (Join-Path $src $f))) {
        Write-Host "安装包不完整：缺少 $f" -ForegroundColor Red
        Write-Host "请确认整个压缩包已完整解压后再运行本脚本。" -ForegroundColor Red
        exit 1
    }
}

Write-Host '=== 律衡客户端 安装 ===' -ForegroundColor Cyan
Write-Host "来源：$src"
Write-Host "安装到：$target"
Write-Host ''

# 1) 关闭已运行的客户端
Get-Process -Name '律衡客户端' -ErrorAction SilentlyContinue | ForEach-Object {
    Write-Host "关闭正在运行的客户端（pid $($_.Id)）..."
    Stop-Process -Id $_.Id -Force -ErrorAction SilentlyContinue
}
Start-Sleep -Milliseconds 800

# 2) 复制文件
if (-not (Test-Path $target)) { New-Item -ItemType Directory -Path $target -Force | Out-Null }
foreach ($f in $need) {
    Copy-Item (Join-Path $src $f) (Join-Path $target $f) -Force
    Write-Host "  已复制 $f"
}
if (-not (Test-Path (Join-Path $target 'assets'))) { New-Item -ItemType Directory -Path (Join-Path $target 'assets') -Force | Out-Null }
if (Test-Path (Join-Path $src 'assets\app.ico')) {
    Copy-Item (Join-Path $src 'assets\app.ico') (Join-Path $target 'assets\app.ico') -Force
    Write-Host '  已复制 assets\app.ico'
}

# 3) 桌面快捷方式
$desktop = [Environment]::GetFolderPath('Desktop')
$lnk = Join-Path $desktop '律衡客户端.lnk'
$shell = New-Object -ComObject WScript.Shell
$sc = $shell.CreateShortcut($lnk)
$sc.TargetPath = Join-Path $target $exe
$sc.WorkingDirectory = $target
$sc.IconLocation = (Join-Path $target $exe) + ',0'
$sc.Description = '律衡 · 合同与法务工作台 客户端'
$sc.WindowStyle = 1
$sc.Save()
Write-Host "  已创建桌面快捷方式：$lnk"

# 4) 打印说明
Write-Host ''
Write-Host '=== 安装完成 ===' -ForegroundColor Green
Write-Host "安装目录：$target"
Write-Host '注意：这个目录不要改名、不要挪到含中文的路径里（WebView2 内核的限制）。'
Write-Host '服务器地址默认 http://localhost:8080，要连所里服务器请改：'
Write-Host '  %APPDATA%\LawDesk\client.ini  里的 serverUrl'
Write-Host ''

if ($env:LV_INSTALL_NO_LAUNCH -eq '1') {
    Write-Host '（测试模式：跳过启动）'
    $ans = 'n'
} else {
    $ans = Read-Host '现在启动客户端吗？(Y/n)'
}
if ($ans -eq '' -or $ans -match '^[Yy]') {
    Start-Process -FilePath (Join-Path $target $exe) -WorkingDirectory $target
    Write-Host '已启动。首次打开如果显示离线页，请确认服务器（LVHENG_APP / LVHENG_WEB 服务）已启动。'
}
