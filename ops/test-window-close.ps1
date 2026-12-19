#requires -Version 7.0
$ErrorActionPreference='Stop'
$projectRoot=Split-Path -Parent $PSScriptRoot
. "$PSScriptRoot/launcher-functions.ps1"
Assert-PortFree 8090
Assert-PortFree 5187
$owner=$null
try{
    $owner=Start-Process -FilePath "$env:SystemRoot/System32/cmd.exe" -ArgumentList '/d','/c','start-mall.cmd' -WorkingDirectory $projectRoot -WindowStyle Hidden -PassThru -RedirectStandardOutput "$projectRoot/.runtime/test-window.log" -RedirectStandardError "$projectRoot/.runtime/test-window-error.log"
    $deadline=[datetime]::UtcNow.AddSeconds(90)
    while($true){
        if($owner.HasExited){throw '启动窗口提前退出，请检查.runtime/test-window*.log'}
        try{if((Invoke-WebRequest 'http://127.0.0.1:5187/api/products' -TimeoutSec 2 -NoProxy).StatusCode -eq 200){break}}catch{}
        if([datetime]::UtcNow -gt $deadline){throw '商城启动超时'}
        Start-Sleep -Milliseconds 500
    }
    # Kill only the captured CMD, not its tree: the launcher must clean its own servers.
    $owner.Kill()
    $owner.WaitForExit()
    $deadline=[datetime]::UtcNow.AddSeconds(10)
    while($true){
        try{Assert-PortFree 8090;Assert-PortFree 5187;break}catch{if([datetime]::UtcNow -gt $deadline){throw};Start-Sleep -Milliseconds 250}
    }
    $lock=Open-LauncherLock "$projectRoot/.runtime/launcher.lock"
    $lock.Dispose()
    $database=[Net.Sockets.TcpClient]::new()
    try{$database.Connect('127.0.0.1',3311)}finally{$database.Dispose()}
    Write-Output 'PASS: closing CMD stops frontend/backend, releases launcher lock, retains MySQL'
}finally{
    if($owner){if(!$owner.HasExited){$owner.Kill($true)};$owner.Dispose()}
}
