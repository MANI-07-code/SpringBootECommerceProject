# Run from the repository root in a fresh PowerShell 7 process.
param([switch]$Practice, [string]$Bin = 'C:\Program Files\MySQL\MySQL Server 8.0\bin')
$ErrorActionPreference = 'Stop'
if ($env:SHOP_TEST_PORT -or $env:SHOP_TEST_PASSWORD -or $env:MYSQL_PWD) { throw 'Use a fresh terminal without database overrides' }
. "$PSScriptRoot/local-common.ps1"
Assert-ShopEnvironment
$server = Join-Path $Bin 'mysqld.exe'
$admin = Join-Path $Bin 'mysqladmin.exe'
$root = Join-Path ([IO.Path]::GetTempPath()) ('shop-' + [guid]::NewGuid().ToString('N'))
$data = Join-Path $root 'data'
$init = Join-Path $root 'init.sql'
$listener = [Net.Sockets.TcpListener]::new([Net.IPAddress]::Loopback,0)
$listener.Start()
$port = $listener.LocalEndpoint.Port
$listener.Stop()
$runtimePassword = [guid]::NewGuid().ToString('N')
$pwdRoot = [guid]::NewGuid().ToString('N')
$env:SHOP_TEST_PASSWORD = [guid]::NewGuid().ToString('N')
$env:SHOP_TEST_PORT = "$port"
New-Item -ItemType Directory -Path $root | Out-Null
$process = $null
try {
    & $server --no-defaults --initialize-insecure "--datadir=$data" --console
    if ($LASTEXITCODE) { throw 'MySQL initialization failed' }
    # Disposable native smoke target mirrors all versioned DDL. The test schema uses Flyway.
    $sql = (Get-ChildItem "$PSScriptRoot/../src/main/resources/db/migration/V*.sql" |
        Sort-Object { [int]($_.BaseName.Split('_')[0].Substring(1)) } |
        ForEach-Object { Get-Content -Raw -LiteralPath $_.FullName }) -join ' '
    $tables = ($sql -replace '\s+', ' ').Replace('; ', ";" + [Environment]::NewLine)
    @"
ALTER USER 'root'@'localhost' IDENTIFIED BY '$pwdRoot';
CREATE USER 'shutdown_it'@'127.0.0.1' IDENTIFIED BY '$pwdRoot';
GRANT SHUTDOWN ON *.* TO 'shutdown_it'@'127.0.0.1';
CREATE DATABASE shop_test;
CREATE USER 'shop_it'@'127.0.0.1' IDENTIFIED BY '$env:SHOP_TEST_PASSWORD';
CREATE DATABASE ecommerce_learning;
USE ecommerce_learning;
$tables
CREATE USER 'ecommerce_app'@'127.0.0.1' IDENTIFIED BY '$runtimePassword';
GRANT SELECT, INSERT, UPDATE, DELETE ON ``ecommerce\_learning``.* TO 'ecommerce_app'@'127.0.0.1';
GRANT ALL ON ``shop\_test``.* TO 'shop_it'@'127.0.0.1';
"@ | Set-Content -Encoding ascii -LiteralPath $init
    $options = @('--no-defaults', '--console', '--no-monitor', "--port=$port", '--bind-address=127.0.0.1',
        '--mysqlx=OFF', '--skip-log-bin', '--skip-name-resolve',
        ('--datadir="{0}"' -f $data), ('--init-file="{0}"' -f $init.Replace('\','/')))
    $process = Start-Process $server -ArgumentList $options -WorkingDirectory $Bin -WindowStyle Hidden -PassThru -RedirectStandardError "$root/server.err"
    for ($i=0; $i -lt 60; $i++) {
        Start-Sleep -Seconds 1
        if ($process.HasExited) {
            Write-Output "MySQL exit $($process.ExitCode)"
            throw 'Disposable MySQL exited'
        }
        try {
            $env:MYSQL_PWD = $env:SHOP_TEST_PASSWORD
            & "$Bin/mysql.exe" --no-defaults --protocol=TCP --host=127.0.0.1 "-P$port" --user=shop_it --ssl-mode=REQUIRED --database=shop_test --connect-timeout=2 --execute="SELECT 1" *> $null
            if (!$LASTEXITCODE) { break }
        } finally { Remove-Item Env:MYSQL_PWD }
    }
    if ($i -eq 60) { throw 'MySQL startup timeout' }
    Remove-Item -LiteralPath $init
    & "$PSScriptRoot/../mvnw.cmd" -B clean verify
    if ($LASTEXITCODE) { throw 'MySQL verification failed' }
    . "$PSScriptRoot/smoke-disposable.ps1"
} finally {
    if ($process -and !$process.HasExited) {
        $env:MYSQL_PWD = $pwdRoot
        & $admin --no-defaults --protocol=TCP "--host=127.0.0.1" "-P$port" -ushutdown_it shutdown
        Remove-Item Env:MYSQL_PWD
        if (!$process.WaitForExit(15000)) { $process.Kill(); $process.WaitForExit() }
    }
    Remove-Item Env:SHOP_TEST_PASSWORD,Env:SHOP_TEST_PORT
    if ((Resolve-Path -LiteralPath $root).Path -eq $root -and
        (Split-Path $root -Leaf) -match '^shop-[a-f0-9]{32}$') {
        Remove-Item -LiteralPath $root -Recurse -Force
    }
}
