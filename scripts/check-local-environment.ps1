#requires -Version 7.2
. "$PSScriptRoot/local-common.ps1"
git --version
Get-Service -Name 'MySQL*' | Select-Object Name,Status | Format-Table
if (Test-Path "$ShopBin/mysql.exe") { & "$ShopBin/mysql.exe" --version }
foreach ($file in 'database','signing') { "$file file present: $(Test-Path "$ShopHome/$file.clixml")" }
Assert-ShopEnvironment
& "$env:JAVA_HOME/bin/java.exe" -version
& "$ShopRoot/mvnw.cmd" -v
if ($LASTEXITCODE) { throw 'Check JDK and Maven wrapper.' }
