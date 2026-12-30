#requires -Version 7.2
. "$PSScriptRoot/local-common.ps1"
Assert-ShopEnvironment
$info = New-ShopProcess
$client = [Diagnostics.ProcessStartInfo]::new("$ShopBin/mysql.exe")
$client.UseShellExecute = $false
$client.Environment['MYSQL_PWD'] = $info.Environment['DB_PASSWORD']
$client.Arguments = '--no-defaults --protocol=TCP --host=127.0.0.1 --port=3306 --ssl-mode=REQUIRED --user=ecommerce_app --database=ecommerce_learning --connect-timeout=5 --batch --skip-column-names --execute="SELECT CURRENT_USER(), DATABASE()"'
$client.RedirectStandardOutput = $true
$p = [Diagnostics.Process]::Start($client)
$result = $p.StandardOutput.ReadToEnd()
$p.WaitForExit()
if ($p.ExitCode -or $result.Trim() -notmatch '^ecommerce_app@(localhost|127\.0\.0\.1)\s+ecommerce_learning$') {
    throw 'Check the dedicated local grant, schema and stored password.'
}
'Local key and TLS database login checked. Start the application for schema validation.'
