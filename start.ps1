#requires -Version 7.0
param([ValidateRange(1024,65535)][int]$BackendPort=8090,[ValidateRange(1024,65535)][int]$FrontendPort=5187)
& "$PSScriptRoot/ops/start-app.ps1" -BackendPort $BackendPort -FrontendPort $FrontendPort
