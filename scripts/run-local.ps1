#requires -Version 7.2
param([switch]$DebugShop)
. "$PSScriptRoot/local-common.ps1"
Assert-ShopEnvironment
& "$PSScriptRoot/verify-local-setup.ps1"
$info = New-ShopProcess
# Keep the Windows database separate from the Compose shop_app cache and stream.
$info.Environment['SHOP_REDIS'] = 'true'
$info.Environment['SPRING_DATA_REDIS_HOST'] = '127.0.0.1'
$info.Environment['SPRING_DATA_REDIS_PORT'] = '16394'
$info.Environment['SPRING_DATA_REDIS_DATABASE'] = '5'
$info.Environment['SHOP_KAFKA'] = 'true'
$info.Environment['SPRING_KAFKA_BOOTSTRAP_SERVERS'] = '127.0.0.1:19094'
$info.Environment['SHOP_TOPIC'] = 'shop.windows.orders.v1'
$info.Environment['SHOP_GROUP'] = 'shop-windows-v1'
$info.Environment['SHOP_WORKERS'] = 'true'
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
