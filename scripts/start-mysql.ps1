param([ValidateRange(1024,65535)][int]$Port=3311,[string]$MySqlHome='C:\Program Files\MySQL\MySQL Server 8.0')
$ErrorActionPreference='Stop'
$projectRoot=Split-Path -Parent $PSScriptRoot
$dataDirectory=Join-Path $projectRoot '.runtime/mysql-data'
if(!(Test-Path (Join-Path $dataDirectory 'mysql'))) {throw '实例未初始化，请先初始化独立 MySQL 数据目录；不要对已有目录重复初始化'}
$portCheck=[Net.Sockets.TcpListener]::new([Net.IPAddress]::Loopback,$Port)
try{$portCheck.Start()}catch{throw "端口 $Port 已占用，请检查现有数据库；不会重启或终止占用进程。"}finally{$portCheck.Stop()}
$database=Start-Process -FilePath (Join-Path $MySqlHome 'bin/mysqld.exe') -ArgumentList '--no-defaults','--datadir=.','--bind-address=127.0.0.1',"--port=$Port",'--mysqlx=0','--console' -WorkingDirectory $dataDirectory -WindowStyle Hidden -PassThru -RedirectStandardOutput (Join-Path $projectRoot '.runtime/mysql.log') -RedirectStandardError (Join-Path $projectRoot '.runtime/mysql-error.log')
try {
 $deadline=[DateTime]::UtcNow.AddSeconds(30)
 while([DateTime]::UtcNow -lt $deadline){
  if($database.HasExited){throw 'MySQL启动进程已退出，请查看.runtime/mysql-error.log。'}
  $connection=[Net.Sockets.TcpClient]::new()
  try{if($connection.ConnectAsync('127.0.0.1',$Port).Wait(500)){return}}catch{}finally{$connection.Dispose()}
  Start-Sleep -Milliseconds 200
 }
 throw 'MySQL未在30秒内就绪，请查看.runtime/mysql-error.log。'
}finally{$database.Dispose()}
