#requires -Version 7.2
$ErrorActionPreference = 'Stop'
if (!$IsWindows) { throw 'Use PowerShell 7 on Windows for DPAPI.' }
$ShopHome = Join-Path $env:LOCALAPPDATA 'SpringBootECommerceProject\phase1'
$ShopBin = 'C:\Program Files\MySQL\MySQL Server 8.0\bin'
$ShopRoot = Split-Path $PSScriptRoot
function Assert-ShopEnvironment {
    if ((Get-Location).Path -ne $ShopRoot) { throw 'Run in the repository root.' }
    if ((Get-ChildItem Env:).Name -match '^(SPRING_|RAZORPAY_|BREVO_|SHOP_|DB_|JWT_|COOKIE_SECURE|DDL_MODE|MYSQL_PWD|JDK_JAVA_OPTIONS|_JAVA_OPTIONS|JAVA_TOOL_OPTIONS|MAVEN_OPTS|SERVER_|LOGGING_)') {
        throw 'Use a fresh process without Spring, provider, JVM or database overrides.'
    }
    if (Test-Path "$HOME/.jdks/ms-17.0.18/bin/java.exe") { $env:JAVA_HOME = "$HOME/.jdks/ms-17.0.18" }
    if (!(Test-Path "$env:JAVA_HOME/bin/java.exe")) { throw 'Select JDK 17 with JAVA_HOME.' }
}
function Read-ShopSecret([string]$Name) {
    $file = Join-Path $ShopHome "$Name.clixml"
    if (!(Test-Path $file)) { throw "Missing $Name. Run setup-local-security.ps1." }
    $secret = Import-Clixml -LiteralPath $file
    if ($secret -isnot [securestring] -or !$secret.Length) { throw "Invalid $Name" }
    return [Net.NetworkCredential]::new('', $secret).Password
}
function New-ShopProcess([int]$Port = 3306) {
    $jar = "$ShopRoot/target/phase3/ECommerce-0.0.1-SNAPSHOT.jar"
    if (!(Test-Path $jar)) { throw 'Build with the wrapper first.' }
    $info = [Diagnostics.ProcessStartInfo]::new("$env:JAVA_HOME/bin/java.exe")
    $info.UseShellExecute = $false
    $info.WorkingDirectory = $ShopRoot
    $info.ArgumentList.Add('-jar')
    $info.ArgumentList.Add('target/phase3/ECommerce-0.0.1-SNAPSHOT.jar')
    $info.ArgumentList.Add('--spring.config.location=classpath:/application.properties')
    $info.Environment['DB_URL'] = "jdbc:mysql://127.0.0.1:$Port/ecommerce_learning?sslMode=REQUIRED"
    $info.Environment['DB_USER'] = 'ecommerce_app'
    $info.Environment['DB_PASSWORD'] = Read-ShopSecret database
    $info.Environment['JWT_SECRET'] = Read-ShopSecret signing
    try { $size = [Convert]::FromBase64String($info.Environment['JWT_SECRET']).Length }
    catch { throw 'Invalid signing key encoding' }
    if ($size -ne 64) { throw 'Expected the generated 64-byte key.' }
    $info.Environment['SHOP_MIGRATE'] = 'false'
    $info.Environment['SHOP_MAIL'] = 'false'
    $info.Environment['SERVER_PORT'] = '18095'
    $info.Environment['COOKIE_SECURE'] = 'false'
    $info.Environment['SERVER_ADDRESS'] = '127.0.0.1'
    return $info
}
