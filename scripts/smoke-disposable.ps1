# Dot-source only from test-mysql.ps1 after a clean build.
if (!$process -or $process.HasExited -or !$runtimePassword -or $port -eq 3306) {
    throw 'Start with test-mysql.ps1.'
}
$ShopHome = $root
foreach ($name in 'database','signing') {
    $value = if ($name -eq 'database') { $runtimePassword } else {
        [Convert]::ToBase64String([Security.Cryptography.RandomNumberGenerator]::GetBytes(64))
    }
    ConvertTo-SecureString $value -AsPlainText -Force | Export-Clixml -LiteralPath "$root/$name.clixml" -NoClobber
}
& {
    $mode = 'runtime'
    $info = New-ShopProcess -Port $port
    $info.Environment.Remove('SHOP_TEST_PORT') | Out-Null
    $info.Environment.Remove('SHOP_TEST_PASSWORD') | Out-Null
    $info.Environment['SERVER_PORT'] = '0'
    $info.RedirectStandardOutput = $true
    $info.RedirectStandardError = $true
    $app = [Diagnostics.Process]::Start($info)
    try {
        $stderr = $app.StandardError.ReadToEndAsync()
        $http = 0
        $ready = $false
        $until = [DateTime]::UtcNow.AddSeconds(100)
        while (!$app.HasExited -and [DateTime]::UtcNow -lt $until) {
            $line = $app.StandardOutput.ReadLineAsync()
            if (!$line.Wait(30000) -or $null -eq $line.Result) { break }
            if ($line.Result -match '(?:Caused by: |^)([a-zA-Z.]+Exception)') { Write-Output "Boot error type $($Matches[1])" }
            if ($line.Result -match '(Access denied|Unknown database|Missing database setting|Connection refused|Invalid JWT configuration|Unable to determine Dialect|No suitable driver|Communications link failure|Tomcat started|APPLICATION FAILED TO START|Started ECommerceApplication)') { Write-Output "Boot marker $($Matches[1])" }
            if ($line.Result -match 'Tomcat started on port[: ]+([0-9]+)') { $http = $Matches[1] }
            if ($line.Result -match 'Started ECommerceApplication') { $ready = $true; break }
        }
        if ($app.HasExited -and !$ready) {
            "Boot exit $($app.ExitCode)"
            if ($stderr.Result -match '([a-zA-Z.]+Exception|Unable to access jarfile|Unrecognized option)') { "Boot error type $($Matches[1])" }
        }
        $stdout = $app.StandardOutput.ReadToEndAsync()
        if (!$ready -or !$http) { throw "Packaged startup failed during $mode" }
        $url = "http://127.0.0.1:$http"
        for ($attempt = 0; $attempt -lt 30; $attempt++) {
            if ($app.HasExited) { throw 'Application stopped before readiness' }
            $health = Invoke-RestMethod "$url/actuator/health" -NoProxy -TimeoutSec 5 -SkipHttpErrorCheck
            if ($health.status -eq 'UP') { break }
            Start-Sleep -Milliseconds 500
        }
        if ($health.status -ne 'UP') { throw 'Health check failed' }
        if ($ready) {
            $response = Invoke-WebRequest "$url/api/orders" -NoProxy -SkipHttpErrorCheck
            if ($response.StatusCode -ne 401) { throw 'Expected anonymous denial' }
            $csrf = Invoke-RestMethod "$url/api/auth/csrf" -NoProxy -SessionVariable browser
            $headers = @{ $csrf.header = $csrf.token }
            $payload = @{ username='learner'; email='learner@example.org'; password=[guid]::NewGuid().ToString('N') }
            foreach ($action in 'signup','signin') {
                $body = $payload | ConvertTo-Json -Compress
                $response = Invoke-WebRequest "$url/api/auth/$action" -Method Post -NoProxy -WebSession $browser -Headers $headers -ContentType application/json -Body $body -SkipHttpErrorCheck
                if ($response.StatusCode -ne 200) { throw "HTTP $action failed" }
                $payload.Remove('email')
            }
            if ((Invoke-RestMethod "$url/api/auth/username" -NoProxy -WebSession $browser) -ne 'learner') { throw 'Cookie authentication failed' }
            'Anonymous denial, CSRF, signup, signin and cookie authentication passed.'
            if ($Practice) {
                "Practice at $url with temporary data. Press Enter when finished."
                Read-Host | Out-Null
            }
        }
        "Packaged $mode health UP"
    } finally {
        if (!$app.HasExited) { $app.Kill(); $app.WaitForExit() }
        $app.Dispose()
    }
}
