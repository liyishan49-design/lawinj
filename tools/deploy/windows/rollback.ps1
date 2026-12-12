# Restore the jar, dist, and database snapshot from the last upgrade.ps1.
param(
  [switch]$Yes,
  [string]$StateDir = ''
)
$script:Tool = 'rollback'
. "$PSScriptRoot\lib.ps1"
if ($StateDir) { $script:State = $StateDir; $script:SecretsFile = Join-Path $script:State 'secrets.env'; $script:RootCnf = Join-Path $script:State 'mysql-root.cnf'; $script:AppCnf = Join-Path $script:State 'mysql-app.cnf' }
Assert-LvYes $Yes.IsPresent
Initialize-LvState
$script:Mysql = Find-LvMysql
$code = @(Invoke-LvRollback)[-1]
if ([string]$code -eq '0') { Exit-Lv 0 'rolled back' }
Exit-Lv $code 'rollback failed'
