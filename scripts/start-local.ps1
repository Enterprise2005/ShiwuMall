param([switch]$TestDatabase,[switch]$Demo)
$ErrorActionPreference='Stop'
if($TestDatabase -and $Demo){throw '测试库禁止启用演示数据'}
$projectRoot=Split-Path -Parent $PSScriptRoot
$credentialsPath=Join-Path $projectRoot '.runtime/credentials.local.json'
if (!(Test-Path -LiteralPath $credentialsPath)) {throw '缺少本地数据库配置，请检查 MySQL 实例和 .runtime/credentials.local.json'}
$settings=Get-Content -LiteralPath $credentialsPath -Raw | ConvertFrom-Json
$keys=@('DB_HOST','DB_PORT','DB_NAME','DB_USER','DB_PASSWORD','SPRING_PROFILES_ACTIVE','DEMO_ADMIN_PASSWORD','AI_CONFIG_MASTER_KEY')
$before=@{}
foreach($key in $keys){$before[$key]=[Environment]::GetEnvironmentVariable($key)}
Push-Location -LiteralPath $projectRoot
try {
    $env:DB_HOST='127.0.0.1'
    $env:DB_PORT=[string]$settings.port
    $env:DB_NAME=if($TestDatabase){'shiwu_mall_test'}else{'shiwu_mall'}
    $env:DB_USER=if($TestDatabase){$settings.testUser}else{$settings.user}
    $env:DB_PASSWORD=if($TestDatabase){$settings.testPassword}else{$settings.password}
    $env:SPRING_PROFILES_ACTIVE=if($Demo){'demo'}else{$null}
    $env:DEMO_ADMIN_PASSWORD=if($Demo){$settings.demoAdminPassword}else{$null}
    $env:AI_CONFIG_MASTER_KEY=$settings.aiMasterKey
    & .\mvnw.cmd spring-boot:run
    if($LASTEXITCODE){throw '后端启动失败'}
} finally {
    Pop-Location
    foreach($key in $keys){[Environment]::SetEnvironmentVariable($key,$before[$key])}
}
