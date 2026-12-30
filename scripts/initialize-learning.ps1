#requires -Version 7.2
# Historical V1 utility. Never initialize Phase 3 using the old schema by accident.
param([switch]$LegacyPhaseOneOnly)
if (!$LegacyPhaseOneOnly) { throw 'Phase 1 only. See DATABASE_MIGRATION_GUIDE.md.' }
. "$PSScriptRoot/local-common.ps1"
Assert-ShopEnvironment
$databaseFile = Join-Path $ShopHome 'database.clixml'
if (Test-Path $databaseFile) { throw 'A saved database credential exists. Use verify-local-setup.ps1.' }
if (!(Test-Path "$ShopHome/signing.clixml")) { throw 'Run setup-local-security.ps1 first.' }
$schema = (Get-Content "$PSScriptRoot/phase1-schema.sql" -Raw).Replace("`r",'')
$hash = [Convert]::ToHexString([Security.Cryptography.SHA256]::HashData([Text.Encoding]::UTF8.GetBytes($schema)))
if ($hash -ne 'A05950BCFD3FAD487E722EA162479ED0D841F356D194997A0604BD68F0C2EB05') {
    throw 'Unexpected schema file. Review the SQL before continuing.'
}
function Invoke-ShopAdmin([string]$Sql) {
    $info = [Diagnostics.ProcessStartInfo]::new("$ShopBin/mysql.exe")
    $info.UseShellExecute = $false
    $info.Arguments = '--no-defaults --protocol=TCP --host=127.0.0.1 --port=3306 --user=root --ssl-mode=REQUIRED --batch --skip-column-names --connect-timeout=5'
    $info.Environment['MYSQL_PWD'] = [Net.NetworkCredential]::new('', $adminPassword).Password
    $info.RedirectStandardInput = $true
    $info.RedirectStandardOutput = $true
    $info.RedirectStandardError = $true
    $client = [Diagnostics.Process]::Start($info)
    try {
        $errors = $client.StandardError.ReadToEndAsync()
        $result = $client.StandardOutput.ReadToEndAsync()
        $client.StandardInput.WriteLine($Sql)
        $client.StandardInput.Close()
        $client.WaitForExit()
        if ($client.ExitCode) {
            $code = if ($errors.Result -match 'ERROR (\d+)') { $Matches[1] } else { 'client error' }
            throw "MySQL $code during $step. Inspect partial state before any retry."
        }
        return $result.Result.Trim()
    } finally { $client.Dispose() }
}
'SpringBootECommerceProject | only new ecommerce_learning and ecommerce_app on 127.0.0.1:3306'
$adminPassword = Read-Host 'Local MySQL root password (hidden, used only for this setup)' -AsSecureString
if (!$adminPassword.Length) { throw 'Cancelled' }
try {
    $step = 'read-only preflight'
    $state = Invoke-ShopAdmin @'
SELECT CONCAT_WS(',', @@port, @@partial_revokes,
 (SELECT COUNT(*) FROM information_schema.schemata WHERE schema_name='ecommerce_learning'),
 (SELECT COUNT(*) FROM mysql.user WHERE User='ecommerce_app'),
 (SELECT COUNT(*) FROM mysql.db WHERE User='ecommerce_app'));
'@
    if ($state -ne '3306,0,0,0,0') { throw 'Unexpected server settings or existing account/schema. No changes made.' }
    $step = 'new schema creation'
    Invoke-ShopAdmin ("CREATE DATABASE ecommerce_learning; USE ecommerce_learning; " + $schema) | Out-Null
    $step = 'new user creation'
    $password = [Convert]::ToBase64String([Security.Cryptography.RandomNumberGenerator]::GetBytes(36)) + 'aA1!'
    ConvertTo-SecureString $password -AsPlainText -Force | Export-Clixml -LiteralPath $databaseFile -NoClobber
    Invoke-ShopAdmin "CREATE USER 'ecommerce_app'@'127.0.0.1' IDENTIFIED BY '$password' REQUIRE SSL;" | Out-Null
    $step = 'schema-scoped permissions'
    Invoke-ShopAdmin 'GRANT SELECT, INSERT, UPDATE, DELETE ON `ecommerce\_learning`.* TO ''ecommerce_app''@''127.0.0.1'';' | Out-Null
    'Created schema and account. The dedicated password is encrypted for this Windows user.'
} finally {
    $adminPassword.Dispose()
    $password = $null
}
'V1 only. Do not run Phase 3 before an approved migration.'
