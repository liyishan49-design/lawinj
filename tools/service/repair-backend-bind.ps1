# 启动前校正后端监听：页面占 8080，后端必须是 127.0.0.1:18080。
# 旧的服务 XML 或环境变量若仍写 8080 / 非回环地址，这里改掉并写明改了什么。
# 改不了就中英文报错并返回 $false。点源本文件，不要直接当安装脚本跑。

function Repair-LvhengListen {
  param([string]$Port, [string]$Bind)
  $notes = @()
  if (-not $Port -or $Port -eq '8080') {
    if ($Port -eq '8080') { $notes += 'port 8080 -> 18080（8080 留给页面 / 8080 is the page）' }
    $Port = '18080'
  }
  if (-not $Bind -or ($Bind -ne '127.0.0.1' -and $Bind -ne 'localhost')) {
    $was = if ($Bind) { $Bind } else { '(empty)' }
    $notes += "bind $was -> 127.0.0.1"
    $Bind = '127.0.0.1'
  }
  if ($Bind -eq 'localhost') { $Bind = '127.0.0.1' }
  return @{ Port = $Port; Bind = $Bind; Notes = $notes }
}

function Repair-LvhengAppXml {
  param([string]$Path)
  if (-not (Test-Path -LiteralPath $Path)) { return $true }
  $text = [IO.File]::ReadAllText($Path)
  $orig = $text
  $notes = @()
  if ($text -match '--server\.port=8080') {
    $text = $text -replace '--server\.port=8080', '--server.port=18080'
    $notes += 'XML --server.port=8080 -> 18080'
  }
  if ($text -notmatch '--server\.port=\d+') {
    Write-Host "错误：后端服务配置 $Path 没有 --server.port，无法启动。" -ForegroundColor Red
    Write-Host "ERROR: backend service file $Path has no --server.port, refusing to start." -ForegroundColor Red
    return $false
  }
  if ($text -notmatch '--server\.address=127\.0\.0\.1') {
    if ($text -match '--server\.address=\S+') {
      $text = $text -replace '--server\.address=\S+', '--server.address=127.0.0.1'
      $notes += 'XML --server.address -> 127.0.0.1'
    } else {
      $text = $text -replace '(--server\.port=\d+)', '$1 --server.address=127.0.0.1'
      $notes += 'XML added --server.address=127.0.0.1'
    }
  }
  if ($text -match '--server\.port=8080' -or $text -notmatch '--server\.address=127\.0\.0\.1') {
    Write-Host "错误：无法把 $Path 改成 127.0.0.1:18080，已拒绝启动。" -ForegroundColor Red
    Write-Host "ERROR: could not rewrite $Path to 127.0.0.1:18080. Refusing to start." -ForegroundColor Red
    return $false
  }
  if ($text -ne $orig) {
    [IO.File]::WriteAllText($Path, $text)
    Write-Host ("已修正后端配置 / corrected backend config: " + $Path)
    foreach ($n in $notes) { Write-Host ("  " + $n) }
  }
  return $true
}

function Get-LvhengFilePort([string]$Path, [int]$Default) {
  if (-not (Test-Path -LiteralPath $Path)) { return $Default }
  $bytes = [IO.File]::ReadAllBytes($Path)
  $text = [Text.Encoding]::ASCII.GetString($bytes)
  foreach ($line in ($text -split "`n")) {
    $t = $line.Trim()
    if ($t -match '^port(?:\s*=\s*|\s+)(\d+)\s*$') { return [int]$Matches[1] }
  }
  return $Default
}

function Get-LvhengMysqlPort([string]$Root) {
  $port = Get-LvhengFilePort (Join-Path $Root 'mysql\my.ini') 0
  if ($port -gt 0) { return $port }
  return 3306
}

function Get-LvhengRedisPort([string]$Root) {
  $port = Get-LvhengFilePort (Join-Path $Root 'redis\redis-service.conf') 0
  if ($port -gt 0) { return $port }
  return 6379
}

function Get-LvhengJdbcUrl([int]$Port) {
  return "jdbc:mysql://127.0.0.1:$Port/lvheng?useUnicode=true&characterEncoding=utf8&zeroDateTimeBehavior=convertToNull&useSSL=false&serverTimezone=Asia/Shanghai&allowPublicKeyRetrieval=true"
}
