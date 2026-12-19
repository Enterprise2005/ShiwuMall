#requires -Version 7.0
$ErrorActionPreference='Stop'
. "$PSScriptRoot/launcher-functions.ps1"
$fixtureJar = [IO.Path]::GetTempFileName()
try {
    $held = [IO.File]::Open($fixtureJar, 'Open', 'Read', 'ReadWrite')
    $rejected = $false
    try { Assert-BackendJarFree $fixtureJar } catch { $rejected = $true } finally { $held.Dispose() }
    if (!$rejected) { throw '构建前未识别被占用的 JAR' }
    Assert-BackendJarFree $fixtureJar
} finally { Remove-Item -LiteralPath $fixtureJar }
Assert-BackendJarFree $fixtureJar
$listener=[Net.Sockets.TcpListener]::new([Net.IPAddress]::Loopback,0)
$listener.Start()
try {
    $port=$listener.LocalEndpoint.Port
    $rejected=$false
    try{Assert-PortFree $port}catch{$rejected=$true}
    if(!$rejected){throw '占用端口未被拒绝'}
} finally {$listener.Stop()}
Assert-PortFree $port
$lockPath=Join-Path ([IO.Path]::GetTempPath()) ([guid]::NewGuid().ToString()+'.lock')
$first=Open-LauncherLock $lockPath
try{
    $rejected=$false
    try{$second=Open-LauncherLock $lockPath;$second.Dispose()}catch{$rejected=$true}
    if(!$rejected){throw '重复启动未被拒绝'}
}finally{$first.Dispose();Remove-Item -LiteralPath $lockPath}
Get-ChildItem $PSScriptRoot -Filter '*.ps1' | ForEach-Object {
    $tokens=$null;$errors=$null
    [Management.Automation.Language.Parser]::ParseFile($_.FullName,[ref]$tokens,[ref]$errors)|Out-Null
    if($errors){throw ($errors.Message -join '; ')}
}
Write-Output 'PASS: occupied/free ports, launcher lock, PowerShell syntax'

# Simulate CMD -> PowerShell shim -> launcher without starting real child services.
$stamp=[datetime]'2026-01-01T00:00:00Z'
$script:fakeParents=@{}
$script:fakeParents[[int]$PID]=[pscustomobject]@{ParentProcessId=120;CreationDate=$stamp.AddSeconds(2)}
$script:fakeParents[120]=[pscustomobject]@{Name='pwsh.exe';ProcessId=120;ParentProcessId=100;CreationDate=$stamp.AddSeconds(1)}
$script:fakeParents[100]=[pscustomobject]@{Name='cmd.exe';ProcessId=100;ParentProcessId=0;CreationDate=$stamp}
function Get-CimInstance {param($ClassName,$Filter) $script:fakeParents[[int]($Filter -replace 'ProcessId=','')]}
function Get-Process {param($Id,$ErrorAction) [pscustomobject]@{Id=$Id;Handle=[intptr]1}}
try {
    if((Find-LauncherWindowProcess).Id -ne 100){throw '未识别经过PowerShell跳板的CMD窗口'}
    $script:fakeParents[120].Name='explorer.exe'
    if($null -ne (Find-LauncherWindowProcess)){throw '不应绑定非CMD的无关祖先进程'}
}finally{Remove-Item Function:Get-CimInstance,Function:Get-Process}
Write-Output 'PASS: CMD owner detected through PowerShell shim; unrelated parents ignored'

# 模拟 Maven 只生成了普通归档，发布失败必须保持上一份产物不变。
$candidate = [IO.Path]::GetTempFileName()
$destination = [IO.Path]::GetTempFileName()
try {
    [IO.File]::WriteAllText($destination, 'previous')
    $zip = [IO.Compression.ZipFile]::Open($candidate, 'Update')
    try {
        $writer = [IO.StreamWriter]::new($zip.CreateEntry('META-INF/MANIFEST.MF').Open())
        try { $writer.WriteLine('Manifest-Version: 1.0') } finally { $writer.Dispose() }
    } finally { $zip.Dispose() }
    $rejected = $false
    try { Publish-BackendJar $candidate $destination } catch { $rejected = $true }
    if (!$rejected -or [IO.File]::ReadAllText($destination) -ne 'previous') {
        throw '普通 JAR 发布保护失败'
    }
    Write-Host 'PASS: rejected plain JAR without overwriting previous build'
} finally {
    foreach ($path in $candidate,$destination) {
        if (Test-Path -LiteralPath $path) { Remove-Item -LiteralPath $path }
    }
}
