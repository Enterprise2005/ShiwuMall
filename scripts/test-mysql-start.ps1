$ErrorActionPreference='Stop'
$projectRoot=Split-Path -Parent $PSScriptRoot
$qaRoot=[IO.Path]::GetFullPath((Join-Path $projectRoot '.runtime/qa'))
$fixture=Join-Path $qaRoot ('mysql-start-'+[guid]::NewGuid())
$script:fakeListener=$null
try {
 New-Item -ItemType Directory -Force -Path "$fixture/scripts","$fixture/.runtime/mysql-data/mysql" | Out-Null
 Copy-Item -LiteralPath "$PSScriptRoot/start-mysql.ps1" -Destination "$fixture/scripts/start-mysql.ps1"
 function Start-Process {
  param($FilePath,$ArgumentList,$WorkingDirectory,$WindowStyle,$RedirectStandardOutput,$RedirectStandardError,[switch]$PassThru)
  $mysqlStartCalls.Add($mysqlStartCase)
  if($mysqlStartCase -eq 'ready'){$script:fakeListener=[Net.Sockets.TcpListener]::new([Net.IPAddress]::Loopback,$testPort);$script:fakeListener.Start()}
  $process=[pscustomobject]@{HasExited=($mysqlStartCase -eq 'exited');ExitCode=7}
  $process | Add-Member -MemberType ScriptMethod -Name Dispose -Value {}
  return $process
 }
 $mysqlStartCalls=[Collections.Generic.List[string]]::new()
 foreach($mysqlStartCase in @('exited','ready')){
  $available=[Net.Sockets.TcpListener]::new([Net.IPAddress]::Loopback,0);$available.Start();$testPort=$available.LocalEndpoint.Port;$available.Stop()
  $failed=$false;$failureMessage=''
  try{& "$fixture/scripts/start-mysql.ps1" -Port $testPort | Out-Null}catch{$failed=$true;$failureMessage=$_.Exception.Message}
  if($script:fakeListener){$script:fakeListener.Stop();$script:fakeListener=$null}
  if($failed -ne ($mysqlStartCase -eq 'exited')){throw "MySQL startup incorrectly reported: $mysqlStartCase ($failureMessage)"}
 }
 $occupied=[Net.Sockets.TcpListener]::new([Net.IPAddress]::Loopback,0);$occupied.Start();$before=$mysqlStartCalls.Count
 try{
  $failed=$false
  try{& "$fixture/scripts/start-mysql.ps1" -Port $occupied.LocalEndpoint.Port | Out-Null}catch{$failed=$true}
  if(!$failed -or $mysqlStartCalls.Count -ne $before){throw 'Occupied port must fail before starting a process or opening logs'}
 }finally{$occupied.Stop()}
 Write-Output 'PASS: exited MySQL process fails startup; ready listener succeeds (no MySQL launched)'
}finally{
 if($script:fakeListener){$script:fakeListener.Stop()}
 $resolved=[IO.Path]::GetFullPath($fixture)
 if(!$resolved.StartsWith($qaRoot+[IO.Path]::DirectorySeparatorChar,[StringComparison]::OrdinalIgnoreCase)){throw 'Unsafe cleanup path'}
 if(Test-Path -LiteralPath $resolved){Remove-Item -LiteralPath $resolved -Recurse -Force}
}
