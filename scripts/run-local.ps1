#requires -Version 7.2
param([switch]$DebugShop)
. "$PSScriptRoot/local-common.ps1"
Assert-ShopEnvironment
$info = New-ShopProcess
if ($DebugShop) {
    $info.ArgumentList.Insert(0,'-agentlib:jdwp=transport=dt_socket,server=y,suspend=y,address=127.0.0.1:5005')
}
$app = [Diagnostics.Process]::Start($info)
try {
    $app.WaitForExit()
    if ($app.ExitCode) { throw 'Shop startup or execution failed.' }
} finally {
    if (!$app.HasExited) { $app.Kill() }
    $app.Dispose()
}
