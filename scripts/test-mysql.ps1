# Run from the repository root in a fresh PowerShell process.
param([string]$Bin = 'C:\Program Files\MySQL\MySQL Server 8.0\bin')
$ErrorActionPreference = 'Stop'
$server = Join-Path $Bin 'mysqld.exe'
$admin = Join-Path $Bin 'mysqladmin.exe'
$root = Join-Path ([IO.Path]::GetTempPath()) ('shop-' + [guid]::NewGuid().ToString('N'))
$data = Join-Path $root 'data'
$init = Join-Path $root 'init.sql'
$listener = [Net.Sockets.TcpListener]::new([Net.IPAddress]::Loopback,0)
$listener.Start()
$port = $listener.LocalEndpoint.Port
$listener.Stop()
$pwdRoot = [guid]::NewGuid().ToString('N')
$env:SHOP_TEST_PASSWORD = [guid]::NewGuid().ToString('N')
$env:SHOP_TEST_PORT = "$port"
New-Item -ItemType Directory -Path $root | Out-Null
$process = $null
try {
    & $server --no-defaults --initialize-insecure "--datadir=$data" --console
    if ($LASTEXITCODE) { throw 'MySQL initialization failed' }
    @"
ALTER USER 'root'@'localhost' IDENTIFIED BY '$pwdRoot';
CREATE USER 'shutdown_it'@'127.0.0.1' IDENTIFIED BY '$pwdRoot';
GRANT SHUTDOWN ON *.* TO 'shutdown_it'@'127.0.0.1';
CREATE DATABASE shop_test;
CREATE USER 'shop_it'@'127.0.0.1' IDENTIFIED BY '$env:SHOP_TEST_PASSWORD';
GRANT ALL ON shop_test.* TO 'shop_it'@'127.0.0.1';
"@ | Set-Content -Encoding ascii -LiteralPath $init
    $options = @('--no-defaults', '--console', '--no-monitor', "--port=$port", '--bind-address=127.0.0.1',
        '--mysqlx=OFF', '--skip-log-bin', '--skip-name-resolve',
        ('--datadir="{0}"' -f $data), ('--init-file="{0}"' -f $init.Replace('\','/')))
    $process = Start-Process $server -ArgumentList $options -WorkingDirectory $Bin -WindowStyle Hidden -PassThru -RedirectStandardError "$root/server.err"
    for ($i=0; $i -lt 60; $i++) {
        Start-Sleep -Seconds 1
        if ($process.HasExited) {
            Write-Output "MySQL exit $($process.ExitCode)"
            Get-Content "$root/server.err" |
                ForEach-Object { Write-Output ('MySQL: ' + ($_ -replace '[a-f0-9]{32}', '[redacted]' -replace '(?i)identified by.*','[redacted]')) }
            throw 'Disposable MySQL exited'
        }
        $client = [Net.Sockets.TcpClient]::new()
        try { $client.Connect('127.0.0.1',$port); break }
        catch [Net.Sockets.SocketException] { continue }
        finally { $client.Dispose() }
    }
    if ($i -eq 60) { throw 'MySQL startup timeout' }
    Remove-Item -LiteralPath $init
    mvn -B clean verify
    if ($LASTEXITCODE) { throw 'MySQL verification failed' }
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
