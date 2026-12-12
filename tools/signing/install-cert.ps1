<#
  把律衡内部代码签名证书装进信任存储，消除"未知发布者"提示。
  -Scope CurrentUser  : 只对当前用户生效，不需要管理员
  -Scope LocalMachine : 对本机所有用户生效，需要管理员
#>
param([ValidateSet('CurrentUser','LocalMachine')][string]$Scope = 'CurrentUser')

$ErrorActionPreference = 'Stop'
$cer = Join-Path $PSScriptRoot 'LvhengCodeSigning.cer'
if (-not (Test-Path $cer)) { throw "找不到证书文件：$cer" }

$rootStore = "Cert:\$Scope\Root"
$pubStore  = "Cert:\$Scope\TrustedPublisher"

$cert = New-Object System.Security.Cryptography.X509Certificates.X509Certificate2 $cer
Write-Host ("证书：{0}" -f $cert.Subject) -ForegroundColor Cyan

function Add-ToStore($storePath, $file) {
    $found = Get-ChildItem $storePath -ErrorAction SilentlyContinue |
             Where-Object { $_.Thumbprint -eq $cert.Thumbprint }
    if ($found) {
        Write-Host ("  已存在，跳过：{0}" -f $storePath) -ForegroundColor DarkGray
    } else {
        Import-Certificate -FilePath $file -CertStoreLocation $storePath | Out-Null
        Write-Host ("  已安装：{0}" -f $storePath) -ForegroundColor Green
    }
}

Add-ToStore $rootStore $cer
Add-ToStore $pubStore  $cer

Write-Host ''
Write-Host '完成。之后运行 律衡客户端.exe / Lvheng-Setup.exe 时，发布者应显示「律衡律师事务所」。' -ForegroundColor Green
Write-Host '若仍提示"未知发布者"，请确认文件没有被杀软隔离，并重新运行本脚本。' -ForegroundColor DarkGray
