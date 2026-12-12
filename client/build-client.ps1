$ErrorActionPreference = 'Stop'
chcp 65001 > $null

# 律衡客户端编译脚本（C# + WebView2，无需安装 VS/Windows SDK）
# 产物：D:\律衡\client\运行\律衡客户端.exe  → 再复制到 D:\LawDeskClient\
# 注意：安装目录必须是纯英文路径（WebView2 限制），exe 文件名可以含中文。

$root   = Split-Path -Parent $MyInvocation.MyCommand.Path
$runDir = Join-Path $root '运行'
$target = 'D:\LawDeskClient'
$csc    = Join-Path $env:WINDIR 'Microsoft.NET\Framework64\v4.0.30319\csc.exe'

if (-not (Test-Path $csc)) { throw "找不到 csc.exe：$csc" }
if (-not (Test-Path (Join-Path $runDir 'Microsoft.Web.WebView2.Core.dll'))) {
    throw "缺少 WebView2 SDK DLL：$runDir\Microsoft.Web.WebView2.Core.dll"
}
if (-not (Test-Path $runDir)) { New-Item -ItemType Directory -Path $runDir | Out-Null }

Write-Host '[1/3] 编译 Client.cs ...' -ForegroundColor Cyan

$coreDll = Join-Path $runDir 'Microsoft.Web.WebView2.Core.dll'
$wfDll   = Join-Path $runDir 'Microsoft.Web.WebView2.WinForms.dll'
$exeOut  = Join-Path $runDir '律衡客户端.exe'
$ico     = Join-Path $root  'assets\app.ico'
$src     = Join-Path $root  'Client.cs'
$cer     = Join-Path $root  'LvhengCodeSigning.cer'
if (-not (Test-Path $cer)) { throw "缺少签名证书：$cer" }

$cscArgs = @(
    '/nologo',
    '/target:winexe',
    '/platform:x64',
    "/win32icon:$ico",
    "/out:$exeOut",
    "/r:$coreDll",
    "/r:$wfDll",
    '/r:System.Windows.Forms.dll',
    '/r:System.Drawing.dll',
    '/r:System.Core.dll',
    "/resource:$cer,LvhengCodeSigning.cer",
    $src
)

& $csc $cscArgs
if ($LASTEXITCODE -ne 0) { throw "编译失败，退出码 $LASTEXITCODE" }

# 编译后自动签名（证书需已导入 CurrentUser\Root，见 tools\signing\安装证书-当前用户.cmd）
try {
    $sg = Get-ChildItem Cert:\CurrentUser\My -CodeSigningCert |
          Where-Object { $_.Thumbprint -eq '9A76C47A88897784E94286798D53430C88EA96AC' } |
          Select-Object -First 1
    if ($sg) {
        $r = Set-AuthenticodeSignature -FilePath $exeOut -Certificate $sg -HashAlgorithm SHA256
        Write-Host ("[2/3] 已签名：{0}" -f $r.Status) -ForegroundColor Green
    } else {
        Write-Host '[2/3] 跳过签名：本机未找到代码签名证书' -ForegroundColor Yellow
    }
} catch {
    Write-Host ("[2/3] 签名失败（不影响运行）：{0}" -f $_.Exception.Message) -ForegroundColor Yellow
}

Write-Host '[2/3] 准备运行目录 ...' -ForegroundColor Cyan
foreach ($f in @('Microsoft.Web.WebView2.Core.dll','Microsoft.Web.WebView2.WinForms.dll','WebView2Loader.dll','offline.html')) {
    $s = Join-Path $root $f
    if (Test-Path $s) { Copy-Item $s (Join-Path $runDir $f) -Force }
}
if (-not (Test-Path (Join-Path $runDir 'assets'))) { New-Item -ItemType Directory -Path (Join-Path $runDir 'assets') | Out-Null }
Copy-Item $ico (Join-Path $runDir 'assets\app.ico') -Force

Write-Host "[3/3] 部署到 $target ..." -ForegroundColor Cyan
if (-not (Test-Path $target)) { New-Item -ItemType Directory -Path $target | Out-Null }
Get-Process -Name '律衡客户端' -ErrorAction SilentlyContinue | Stop-Process -Force
Start-Sleep -Milliseconds 800
foreach ($f in @('律衡客户端.exe','Microsoft.Web.WebView2.Core.dll','Microsoft.Web.WebView2.WinForms.dll','WebView2Loader.dll','offline.html')) {
    $s = Join-Path $runDir $f
    if (-not (Test-Path $s)) { $s = Join-Path $root $f }
    if (Test-Path $s) { Copy-Item $s (Join-Path $target $f) -Force }
}
if (-not (Test-Path (Join-Path $target 'assets'))) { New-Item -ItemType Directory -Path (Join-Path $target 'assets') | Out-Null }
Copy-Item $ico (Join-Path $target 'assets\app.ico') -Force

Write-Host ''
Write-Host '完成。' -ForegroundColor Green
Write-Host "  运行目录：$runDir"
Write-Host "  安装目录：$target （必须是纯英文路径）"
Write-Host "  桌面快捷方式指向：$target\律衡客户端.exe"
