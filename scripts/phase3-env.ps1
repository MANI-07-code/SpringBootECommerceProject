#requires -Version 7.2
# Dot-source in a dedicated Compose shell.
. "$PSScriptRoot/local-common.ps1"
$env:COMPOSE_PROJECT_NAME = 'shop-phase3'
$env:SHOP_HTTP_PORT = '18094'
$env:SHOP_TEST_PORT = '13394'
$env:SHOP_REDIS_PORT = '16394'
$env:SHOP_KAFKA_PORT = '19094'
$env:JAVA_HOME = "$HOME/.jdks/ms-17.0.18"
$directory = Join-Path $env:LOCALAPPDATA 'SpringBootECommerceProject/compose-phase3'
New-Item -ItemType Directory -Force -Path $directory | Out-Null
foreach ($keyName in 'SHOP_ROOT_PASSWORD','SHOP_TEST_PASSWORD','SHOP_RUNTIME_PASSWORD','JWT_SECRET') {
    $file = Join-Path $directory "$keyName.clixml"
    if (!(Test-Path $file)) {
        $random = if ($keyName -eq 'JWT_SECRET') {
            [Convert]::ToBase64String([Security.Cryptography.RandomNumberGenerator]::GetBytes(64))
        } else {
            [Convert]::ToHexString([Security.Cryptography.RandomNumberGenerator]::GetBytes(16)).ToLowerInvariant()
        }
        ConvertTo-SecureString $random -AsPlainText -Force | Export-Clixml -LiteralPath $file -NoClobber
        $random = $null
    }
    $encrypted = Import-Clixml -LiteralPath $file
    [Environment]::SetEnvironmentVariable($keyName,[Net.NetworkCredential]::new('',$encrypted).Password,'Process')
}
