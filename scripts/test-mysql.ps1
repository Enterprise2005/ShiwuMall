$ErrorActionPreference='Stop'
$projectRoot=Split-Path -Parent $PSScriptRoot
$settings=Get-Content (Join-Path $projectRoot '.runtime/credentials.local.json') -Raw | ConvertFrom-Json
$keys=@('DB_HOST','DB_PORT','DB_NAME','DB_USER','DB_PASSWORD','MYSQL_TEST_ENABLED','SPRING_PROFILES_ACTIVE')
$before=@{}
foreach($key in $keys){$before[$key]=[Environment]::GetEnvironmentVariable($key)}
Push-Location -LiteralPath $projectRoot
try {
    $env:DB_HOST='127.0.0.1';$env:DB_PORT=[string]$settings.port;$env:DB_NAME='shiwu_mall_test';$env:DB_USER=$settings.testUser;$env:DB_PASSWORD=$settings.testPassword;$env:MYSQL_TEST_ENABLED='true'
    Remove-Item Env:SPRING_PROFILES_ACTIVE -ErrorAction SilentlyContinue
    & .\mvnw.cmd test '-DforkCount=0'
    if($LASTEXITCODE){throw '真实MySQL测试失败'}
} finally {
    Pop-Location
    foreach($key in $keys){[Environment]::SetEnvironmentVariable($key,$before[$key])}
}
