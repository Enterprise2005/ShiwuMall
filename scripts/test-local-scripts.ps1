$ErrorActionPreference='Stop'
$projectRoot=Split-Path -Parent $PSScriptRoot
$qaRoot=[IO.Path]::GetFullPath((Join-Path $projectRoot '.runtime/qa'))
$fixture=[IO.Path]::GetFullPath((Join-Path $qaRoot ('local-scripts-'+[guid]::NewGuid())))
if(!$fixture.StartsWith($qaRoot+[IO.Path]::DirectorySeparatorChar,[StringComparison]::OrdinalIgnoreCase)){throw 'Unsafe fixture path'}
$keys=@('PATH','DB_HOST','DB_PORT','DB_NAME','DB_USER','DB_PASSWORD','MYSQL_TEST_ENABLED','SPRING_PROFILES_ACTIVE','DEMO_ADMIN_PASSWORD','AI_CONFIG_MASTER_KEY','QA_CAPTURE','QA_EXIT')
$before=@{};foreach($key in $keys){$before[$key]=[Environment]::GetEnvironmentVariable($key)}
$originalLocation=Get-Location
function Assert($condition,$message){if(!$condition){throw $message}}
try {
 New-Item -ItemType Directory -Force -Path "$fixture/scripts","$fixture/.runtime","$fixture/frontend","$fixture/bin" | Out-Null
 foreach($name in @('start-local.ps1','test-mysql.ps1','start-frontend.ps1')){Copy-Item -LiteralPath (Join-Path $PSScriptRoot $name) -Destination "$fixture/scripts/$name"}
 @{port=3311;user='app';password='dummy-app';testUser='test';testPassword='dummy-test';demoAdminPassword='dummy-demo';aiMasterKey='dummy-key'} | ConvertTo-Json | Set-Content "$fixture/.runtime/credentials.local.json"
 @'
@echo off
powershell.exe -NoProfile -ExecutionPolicy Bypass -File "%~dp0capture.ps1"
exit /b %QA_EXIT%
'@ | Set-Content "$fixture/mvnw.cmd"
 Copy-Item "$fixture/mvnw.cmd" "$fixture/bin/npm.cmd"
 @'
@{database=$env:DB_NAME;profile=$env:SPRING_PROFILES_ACTIVE;test=$env:MYSQL_TEST_ENABLED;cwd=(Get-Location).Path} | ConvertTo-Json | Set-Content -LiteralPath $env:QA_CAPTURE
'@ | Set-Content "$fixture/capture.ps1"
 Copy-Item "$fixture/capture.ps1" "$fixture/bin/capture.ps1"
 $env:PATH="$fixture/bin;"+$env:PATH
 $env:QA_CAPTURE="$fixture/capture.json"
 foreach($key in $keys | Where-Object {$_ -notin @('PATH','QA_CAPTURE','QA_EXIT')}){[Environment]::SetEnvironmentVariable($key,'prior-value')}
 foreach($exitCode in @('0','7')){
  $env:QA_EXIT=$exitCode
  foreach($name in @('start-local','test-mysql','start-frontend')){
   $failed=$false
   try {if($name -eq 'start-local'){& "$fixture/scripts/$name.ps1" -TestDatabase}else{& "$fixture/scripts/$name.ps1"}}catch{$failed=$true}
   Assert ($failed -eq ($exitCode -ne '0')) "$name failure propagation"
   Assert ((Get-Location).Path -eq $originalLocation.Path) "$name location restoration"
   foreach($key in $keys | Where-Object {$_ -notin @('PATH','QA_CAPTURE','QA_EXIT')}){Assert ([Environment]::GetEnvironmentVariable($key) -eq 'prior-value') "$name environment restoration: $key"}
   $captured=Get-Content -LiteralPath $env:QA_CAPTURE -Raw | ConvertFrom-Json
   if($name -ne 'start-frontend'){
    Assert ($captured.database -eq 'shiwu_mall_test') "$name test database selection"
    Assert (!$captured.profile) "$name inherited demo profile"
   }
   if($name -eq 'test-mysql'){Assert ($captured.test -eq 'true') 'MySQL test marker'}
  }
 }
 $env:QA_EXIT='0'
 & "$fixture/scripts/start-local.ps1" -Demo
 $captured=Get-Content -LiteralPath $env:QA_CAPTURE -Raw | ConvertFrom-Json
 Assert ($captured.profile -eq 'demo') 'Explicit demo profile'
 Assert ($env:SPRING_PROFILES_ACTIVE -eq 'prior-value') 'Demo profile restoration'
 Write-Host 'Local script fixtures passed; no services started.'
} finally {
 Set-Location -LiteralPath $originalLocation.Path
 foreach($key in $keys){[Environment]::SetEnvironmentVariable($key,$before[$key])}
 $resolved=[IO.Path]::GetFullPath($fixture)
 if(!$resolved.StartsWith($qaRoot+[IO.Path]::DirectorySeparatorChar,[StringComparison]::OrdinalIgnoreCase)){throw 'Unsafe cleanup path'}
 if(Test-Path -LiteralPath $resolved){Remove-Item -LiteralPath $resolved -Recurse -Force}
}
