$ErrorActionPreference='Stop'
$projectRoot=Split-Path -Parent $PSScriptRoot
. "$projectRoot/ops/launcher-functions.ps1"
Assert-BackendJarFree (Join-Path $projectRoot 'target/shiwu-mall-1.0.0-SNAPSHOT.jar')
Push-Location (Join-Path $projectRoot 'frontend')
try { & npm.cmd ci; if($LASTEXITCODE){throw '前端依赖安装失败'}; & npm.cmd test; if($LASTEXITCODE){throw '前端测试失败'}; & npm.cmd run build; if($LASTEXITCODE){throw '前端构建失败'} } finally {Pop-Location}
Push-Location $projectRoot
try { Build-BackendJar -Verify } finally {Pop-Location}
