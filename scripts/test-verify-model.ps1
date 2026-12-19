$ErrorActionPreference='Stop'
$modelAcceptanceScenario='valid'
function Invoke-RestMethod {
 param($Uri,$WebSession,$Method,$Headers,$ContentType,$Body)
 if($Uri.EndsWith('/admin/ai-config')){return @{code='OK';data=@{configured=$true;enabled=$true}}}
 if($Uri.EndsWith('/auth/csrf')){return @{data=@{token='test'}}}
 if($Uri.EndsWith('/admin/ai-config/test')){return @{code='OK';data=@{connected=$true}}}
 $filters=if($modelAcceptanceScenario -eq 'missing-budget'){@{budget=$null;keyword='台灯'}}else{@{budget=200;keyword='台灯'}}
 $products=if($modelAcceptanceScenario -eq 'empty'){@()}elseif($modelAcceptanceScenario -eq 'over-budget'){@(@{price=201})}else{@(@{price=100})}
 return @{code='OK';data=@{degraded=$false;filters=$filters;products=$products}}
}
foreach($case in @('valid','empty','over-budget','missing-budget')){
 $modelAcceptanceScenario=$case;$failed=$false
 try{& "$PSScriptRoot/verify-model.ps1" -AdminSession (New-Object Microsoft.PowerShell.Commands.WebRequestSession) -InvokeProvider | Out-Null}catch{$failed=$true}
 if($failed -ne ($case -ne 'valid')){throw "Model acceptance false result: $case"}
}
Write-Output 'PASS: model acceptance rejects empty, over-budget and missing-filter results'
