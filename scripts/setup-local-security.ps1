#requires -Version 7.2
param([switch]$StoreDatabasePassword)
. "$PSScriptRoot/local-common.ps1"
New-Item -Type Directory -Path $ShopHome -Force | Out-Null
$path = Join-Path $ShopHome 'signing.clixml'
if (!(Test-Path $path)) {
    $bytes = [Security.Cryptography.RandomNumberGenerator]::GetBytes(64)
    try {
        $secret = ConvertTo-SecureString ([Convert]::ToBase64String($bytes)) -AsPlainText -Force
        $secret | Export-Clixml -LiteralPath $path -NoClobber
    } finally { [Array]::Clear($bytes); $secret = $null }
    'New local JWT key protected with Windows DPAPI.'
} else { 'Kept existing signing file.' }
$path = Join-Path $ShopHome 'database.clixml'
if ($StoreDatabasePassword -and !(Test-Path $path)) {
    $password = Read-Host 'Existing ecommerce_app password (never root)' -AsSecureString
    if (!$password.Length) { throw 'Empty password' }
    $password | Export-Clixml -LiteralPath $path -NoClobber
    'Stored the dedicated account password with DPAPI.'
}
