#requires -Version 7.0
param(
    [ValidateRange(1024,65535)][int]$BackendPort=8090,
    [ValidateRange(1024,65535)][int]$FrontendPort=5187,
    [ValidatePattern("^[a-fA-F0-9]{64}$")][string]$VerifiedJarSha256
)
$ErrorActionPreference='Stop'
$projectRoot=Split-Path -Parent $PSScriptRoot
$runtimeDirectory=Join-Path $projectRoot '.runtime'
$script:stopSignal=Join-Path $runtimeDirectory 'stop-app.signal'
$children=@()
$launcherLock=$null
$launcherWindowProcess=$null
$environmentBefore=[Environment]::GetEnvironmentVariables()
. "$PSScriptRoot/launcher-functions.ps1"
$launcherWindowProcess=Find-LauncherWindowProcess
try {
    if($BackendPort -eq $FrontendPort){throw '前后端必须使用不同端口。'}
    New-Item -ItemType Directory -Force -Path $runtimeDirectory | Out-Null
    $launcherLock=Open-LauncherLock (Join-Path $runtimeDirectory 'launcher.lock')
    Assert-PortFree $BackendPort
    Assert-PortFree $FrontendPort
    $credentialsPath=Join-Path $runtimeDirectory 'credentials.local.json'
    if(!(Test-Path -LiteralPath $credentialsPath)){throw '缺少独立数据库配置，请检查 MySQL 实例和 .runtime/credentials.local.json。'}
    $settings=Get-Content -LiteralPath $credentialsPath -Raw | ConvertFrom-Json
    if(!$settings.port -or !$settings.user -or !$settings.password){throw '本地数据库配置不完整，请检查.runtime/credentials.local.json。'}
    $java=if($env:JAVA_HOME -and (Test-Path (Join-Path $env:JAVA_HOME 'bin/java.exe'))){Join-Path $env:JAVA_HOME 'bin/java.exe'}else{(Get-Command java.exe -ErrorAction Stop).Source}
    $node=(Get-Command node.exe -ErrorAction Stop).Source
    $npm=(Get-Command npm.cmd -ErrorAction Stop).Source
    $nodeMajor=[int]((& $node --version).TrimStart('v').Split('.')[0])
    if($nodeMajor -lt 22 -or $nodeMajor -ge 25){throw '需要Node.js22至24。'}
    $connection=[Net.Sockets.TcpClient]::new()
    try {
        if(!$connection.ConnectAsync('127.0.0.1',[int]$settings.port).Wait(2000)){throw '数据库连接超时'}
    } catch {
        Write-Host '正在启动本项目独立MySQL…'
        & "$projectRoot/scripts/start-mysql.ps1" -Port $settings.port
        $mysqlDeadline=[DateTime]::UtcNow.AddSeconds(30)
        while($true){
            $probe=[Net.Sockets.TcpClient]::new()
            try {$probe.Connect('127.0.0.1',[int]$settings.port);break}
            catch {if([DateTime]::UtcNow -gt $mysqlDeadline){throw 'MySQL未就绪，请检查.runtime/mysql-error.log。'};Start-Sleep -Milliseconds 500}
            finally {$probe.Dispose()}
        }
    } finally {$connection.Dispose()}
    # MySQL starts before the job so stopping the app leaves the database available.
    . "$PSScriptRoot/launcher-job.ps1"
    Remove-Item -LiteralPath $script:stopSignal -ErrorAction SilentlyContinue
    $env:DB_HOST='127.0.0.1'
    $env:DB_PORT=[string]$settings.port
    $env:DB_NAME='shiwu_mall'
    $env:DB_USER=$settings.user
    $env:DB_PASSWORD=$settings.password
    $env:AI_CONFIG_MASTER_KEY=$settings.aiMasterKey
    $env:DEMO_ADMIN_PASSWORD=$settings.demoAdminPassword
    $env:SPRING_PROFILES_ACTIVE='demo'
    $env:SERVER_PORT=[string]$BackendPort
    $env:SERVER_ADDRESS='127.0.0.1'
    $env:MALL_BACKEND_URL="http://127.0.0.1:$BackendPort"
    Push-Location $projectRoot
    try {
        if(!(Test-Path 'frontend/node_modules/vite/bin/vite.js')){
            & $npm --prefix frontend ci
            if($LASTEXITCODE){throw '前端依赖安装失败。'}
        }
        Assert-BackendJarFree (Join-Path $projectRoot 'target/shiwu-mall-1.0.0-SNAPSHOT.jar')
        Write-Host '正在构建后端…'
        if ($PSBoundParameters.ContainsKey('VerifiedJarSha256')) {
            $jar = Join-Path $projectRoot 'target/shiwu-mall-1.0.0-SNAPSHOT.jar'
            if ((Get-FileHash -LiteralPath $jar -Algorithm SHA256).Hash -ne $VerifiedJarSha256) {
                throw '默认 JAR 与指定的验证版本不一致，已取消启动。'
            }
        } else {
            Build-BackendJar
        }
    } finally {Pop-Location}
    Assert-PortFree $BackendPort
    Assert-PortFree $FrontendPort
    $backend=Start-Process -FilePath $java -ArgumentList '-jar','target/shiwu-mall-1.0.0-SNAPSHOT.jar' -WorkingDirectory $projectRoot -WindowStyle Hidden -PassThru -RedirectStandardOutput (Join-Path $runtimeDirectory 'app-backend.log') -RedirectStandardError (Join-Path $runtimeDirectory 'app-backend-error.log')
    $children+=$backend
    Wait-ForServer $backend "http://127.0.0.1:$BackendPort/actuator/health"
    $frontend=Start-Process -FilePath $node -ArgumentList 'node_modules/vite/bin/vite.js','--host','127.0.0.1','--port',"$FrontendPort",'--strictPort' -WorkingDirectory (Join-Path $projectRoot 'frontend') -WindowStyle Hidden -PassThru -RedirectStandardOutput (Join-Path $runtimeDirectory 'app-frontend.log') -RedirectStandardError (Join-Path $runtimeDirectory 'app-frontend-error.log')
    $children+=$frontend
    Wait-ForServer $frontend "http://127.0.0.1:$FrontendPort"
    Wait-ForServer $frontend "http://127.0.0.1:$FrontendPort/api/products"
    Write-Host "商城：http://127.0.0.1:$FrontendPort" -ForegroundColor Green
    Write-Host "后端：http://127.0.0.1:$BackendPort"
    Write-Host '请保留本窗口。按Ctrl+C、关闭窗口或双击stop-mall.cmd停止商城；MySQL和数据保留。'
    while(!(Test-Path -LiteralPath $script:stopSignal)){
        foreach($child in $children){if($child.HasExited){throw '服务意外退出，请查看.runtime/app-*.log。'}}
        Start-Sleep -Milliseconds 500
    }
} finally {
    foreach($child in $children){try{if(!$child.HasExited){$child.Kill($true);$child.WaitForExit()}}catch{Write-Warning "未能停止本启动器的子进程，请检查.runtime/app-*.log。"}finally{$child.Dispose()}}
    if($launcherLock){$launcherLock.Dispose()}
    foreach($key in @('DB_HOST','DB_PORT','DB_NAME','DB_USER','DB_PASSWORD','AI_CONFIG_MASTER_KEY','DEMO_ADMIN_PASSWORD','SPRING_PROFILES_ACTIVE','SERVER_PORT','SERVER_ADDRESS','MALL_BACKEND_URL')){
        if($environmentBefore.Contains($key)){[Environment]::SetEnvironmentVariable($key,$environmentBefore[$key])}
        else{[Environment]::SetEnvironmentVariable($key,$null)}
    }
}
