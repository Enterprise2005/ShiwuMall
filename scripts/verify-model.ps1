param(
 [string]$BaseUrl='http://127.0.0.1:8090',
 [Microsoft.PowerShell.Commands.WebRequestSession]$AdminSession,
 [System.Management.Automation.PSCredential]$Credential,
 [switch]$InvokeProvider
)
$ErrorActionPreference='Stop'
$BaseUrl=$BaseUrl.TrimEnd('/')
# Credentials are entered locally and are never logged or read from disk.
if(-not $AdminSession){
 if(-not $Credential){$Credential=Get-Credential -Message 'Enter the mall administrator account locally'}
 if(-not $Credential){throw 'Administrator credentials are required'}
 $AdminSession=New-Object Microsoft.PowerShell.Commands.WebRequestSession
 $loginCsrf=Invoke-RestMethod -Uri "$BaseUrl/api/auth/csrf" -WebSession $AdminSession
 $loginHeaders=@{'X-CSRF-Token'=$loginCsrf.data.token}
 $loginBody=@{username=$Credential.UserName;password=$Credential.GetNetworkCredential().Password}|ConvertTo-Json -Compress
 try{
  $login=Invoke-RestMethod -Uri "$BaseUrl/api/auth/login" -Method Post -WebSession $AdminSession -Headers $loginHeaders -ContentType 'application/json; charset=utf-8' -Body ([Text.Encoding]::UTF8.GetBytes($loginBody))
  if($login.code -ne 'OK' -or $login.data.role -ne 'ADMIN'){throw 'An active administrator account is required'}
 }finally{$loginBody=$null}
}
$config=Invoke-RestMethod -Uri "$BaseUrl/api/admin/ai-config" -WebSession $AdminSession
if($config.code -ne 'OK'){throw 'Cannot read saved model configuration'}
if(-not $config.data.configured){throw 'No model key configured; real provider acceptance has not run'}
if(-not $InvokeProvider){Write-Output 'Model key configured. Add -InvokeProvider to run real connection and recommendation acceptance.';return}
if(-not $config.data.enabled){throw 'Saved model is disabled; enable it before real recommendation acceptance'}
$csrf=Invoke-RestMethod -Uri "$BaseUrl/api/auth/csrf" -WebSession $AdminSession
$headers=@{'X-CSRF-Token'=$csrf.data.token}
$connection=Invoke-RestMethod -Uri "$BaseUrl/api/admin/ai-config/test" -Method Post -WebSession $AdminSession -Headers $headers -ContentType 'application/json' -Body '{}'
if($connection.code -ne 'OK' -or -not $connection.data.connected){throw 'Real provider connection failed'}
$body=@{message='推荐200元以内的台灯';budget=$null;keyword=$null;categoryId=$null}|ConvertTo-Json -Compress
$result=Invoke-RestMethod -Uri "$BaseUrl/api/chat" -Method Post -WebSession $AdminSession -Headers $headers -ContentType 'application/json; charset=utf-8' -Body ([Text.Encoding]::UTF8.GetBytes($body))
if($result.code -ne 'OK' -or $result.data.degraded){throw 'Recommendation used local fallback; real model acceptance failed'}
if($null -eq $result.data.products -or @($result.data.products).Count -eq 0){throw 'No matching products; seed an available lamp before recommendation acceptance'}
if($null -eq $result.data.filters.budget -or [decimal]$result.data.filters.budget -ne 200 -or $result.data.filters.keyword -ne '台灯'){throw 'Requested budget or lamp filter was not applied'}
foreach($product in $result.data.products){if([decimal]$product.price -gt 200){throw 'Recommendation exceeded requested budget'}}
Write-Output ('Real provider connection and structured recommendation passed; product count: '+@($result.data.products).Count)
Write-Output 'This check saved one conversation turn. Timeout and failure fallback are covered by local regression tests, not injected into the live provider.'
