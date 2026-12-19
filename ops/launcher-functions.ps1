function Assert-BackendJarFree([string]$Path) {
    if (!(Test-Path -LiteralPath $Path)) { return }
    # Maven 可能先覆盖普通 JAR，直到 Spring Boot 重命名时才发现文件被占用。
    try {
        $handle = [IO.File]::Open($Path, 'Open', 'ReadWrite', 'None')
        $handle.Dispose()
    } catch {
        throw "后端 JAR 被占用或不可写，请先关闭正在运行的商城或检查文件权限。"
    }
}
function Assert-PortFree([int]$Port) {
    $listener = [Net.Sockets.TcpListener]::new([Net.IPAddress]::Loopback, $Port)
    try { $listener.Start() }
    catch { throw "端口 $Port 已被占用，请关闭原商城启动窗口或使用其他端口；不会自动终止占用进程。" }
    finally { $listener.Stop() }
}
function Open-LauncherLock([string]$Path) {
    try { return [IO.File]::Open($Path, 'OpenOrCreate', 'ReadWrite', 'None') }
    catch [IO.IOException] { throw '本项目启动器已在运行，请返回原启动窗口。' }
}
function Wait-ForServer($Process, [string]$Url) {
    $deadline = [DateTime]::UtcNow.AddSeconds(90)
    while ([DateTime]::UtcNow -lt $deadline) {
        if (Test-Path -LiteralPath $script:stopSignal) { throw '已收到停止请求。' }
        if ($Process -and $Process.HasExited) { throw '服务已退出，请查看.runtime/app-*.log。' }
        try {
            $response = Invoke-WebRequest $Url -TimeoutSec 2 -NoProxy -SkipHttpErrorCheck
            if ($response.StatusCode -eq 200) { return }
        } catch [System.Net.Http.HttpRequestException] { }
        catch [System.Threading.Tasks.TaskCanceledException] { }
        Start-Sleep -Milliseconds 500
    }
    throw "服务未在90秒内就绪：$Url，请查看.runtime/app-*.log。"
}

function Find-LauncherWindowProcess {
    $current=Get-CimInstance Win32_Process -Filter "ProcessId=$PID"
    # Follow PowerShell shims too; the visible CMD may not be the direct parent.
    for($depth=0;$depth -lt 16 -and $current;$depth++){
        $parent=Get-CimInstance Win32_Process -Filter ("ProcessId="+$current.ParentProcessId)
        if(!$parent -or $parent.CreationDate -gt $current.CreationDate){return $null}
        if($parent.Name -eq 'cmd.exe'){
            $window=Get-Process -Id $parent.ProcessId -ErrorAction Stop
            $null=$window.Handle
            return $window
        }
        if($parent.Name -notin @('pwsh.exe','powershell.exe')){return $null}
        $current=$parent
    }
    return $null
}

function Publish-BackendJar([string]$Candidate, [string]$Destination) {
    $archive = [IO.Compression.ZipFile]::OpenRead($Candidate)
    try {
        $reader = [IO.StreamReader]::new($archive.GetEntry('META-INF/MANIFEST.MF').Open())
        try { $manifest = $reader.ReadToEnd() } finally { $reader.Dispose() }
        if ($manifest -notmatch '(?m)^Main-Class: org\.springframework\.boot\.loader\.launch\.JarLauncher\r?$' -or
            $manifest -notmatch '(?m)^Start-Class: com\.mall\.MallApplication\r?$' -or
            !$archive.GetEntry('BOOT-INF/classes/com/mall/MallApplication.class') -or
            !$archive.GetEntry('org/springframework/boot/loader/launch/JarLauncher.class') -or
            !($archive.Entries.FullName -like 'BOOT-INF/lib/*.jar')) {
            throw '后端构建未生成可执行 Spring Boot JAR，保留原文件。'
        }
    } finally { $archive.Dispose() }
    Assert-BackendJarFree $Destination
    [IO.File]::Move($Candidate, $Destination, $true)
}

function Build-BackendJar([switch]$Verify) {
    $name = 'shiwu-mall-1.0.0-SNAPSHOT.jar'
    $destination = Join-Path $PWD "target/$name"
    Assert-BackendJarFree $destination
    $stage = "target/package-$PID"
    $goals = if ($Verify) { 'verify' } else { '-DskipTests','package' }
    & ./mvnw.cmd -B "-Dmall.build.directory=$stage" @goals
    if ($LASTEXITCODE) { throw '后端构建失败，保留原文件。' }
    Publish-BackendJar (Join-Path $PWD "$stage/$name") $destination
}
