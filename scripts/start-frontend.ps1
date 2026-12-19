$ErrorActionPreference='Stop'
Push-Location -LiteralPath (Join-Path (Split-Path -Parent $PSScriptRoot) 'frontend')
try {
    & npm.cmd run dev -- --port 5187 --strictPort
    if($LASTEXITCODE){throw '前端启动失败'}
} finally {Pop-Location}
