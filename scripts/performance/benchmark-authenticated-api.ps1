# Run in Windows PowerShell 5.1+ against the existing hosted StockFlow API.
# Reuse the exact same script and demo account after deployment.
param(
    [ValidateRange(1,5)][int]$Trials = 3,
    [ValidateRange(1,5)][int]$DashboardRequests = 5
)
$ErrorActionPreference = 'Stop'
$base = 'https://stockflow-backend-5cke.onrender.com'
$email = 'buyer@stockflow-demo.example'
$securePassword = Read-Host "Enter the published StockFlow demo password" -AsSecureString
$credential = New-Object System.Management.Automation.PSCredential($email, $securePassword)
$results = New-Object 'System.Collections.Generic.List[object]'

function Measure-Request {
    param([string]$Name, [scriptblock]$Action)
    $sw = [Diagnostics.Stopwatch]::StartNew()
    $response = & $Action
    $sw.Stop()
    $ms = [Math]::Round($sw.Elapsed.TotalMilliseconds, 2)
    $results.Add([pscustomobject]@{Endpoint=$Name; Status=[int]$response.StatusCode; TotalMs=$ms})
    Write-Host ("{0,-20} HTTP {1} | {2} ms" -f $Name, [int]$response.StatusCode, $ms)
    return $response
}

function Get-CsrfHeader {
    param([Microsoft.PowerShell.Commands.WebRequestSession]$Session)
    $cookie = $Session.Cookies.GetCookies([uri]"$base/api/auth/login")['XSRF-TOKEN']
    if (-not $cookie -or -not $cookie.Value) { throw 'Missing CSRF cookie.' }
    return @{ 'X-XSRF-TOKEN' = [uri]::UnescapeDataString($cookie.Value) }
}

try {
    # Untimed warm-up; the previous public curl benchmark measured cold starts separately.
    Write-Host 'Warming the hosted API (excluded from the results)...'
    $warmup = Invoke-WebRequest -Uri "$base/actuator/health" -UseBasicParsing -TimeoutSec 240 -MaximumRedirection 0
    if ($warmup.StatusCode -ne 200) { throw 'Health warm-up failed.' }

    for ($i=1; $i -le $Trials; $i++) {
        Write-Host "`nTrial $i/$Trials"
        $session = New-Object Microsoft.PowerShell.Commands.WebRequestSession
        $loggedIn = $false
        $stage = 'CSRF'
        try {
            $null = Measure-Request 'CSRF' { Invoke-WebRequest -Uri "$base/api/auth/csrf" -WebSession $session -UseBasicParsing -TimeoutSec 30 -MaximumRedirection 0 }
            $headers = Get-CsrfHeader $session
            $stage = 'Login'
            $body = @{email=$email;password=$credential.GetNetworkCredential().Password} | ConvertTo-Json -Compress
            $response = Measure-Request 'Login' { Invoke-WebRequest -Uri "$base/api/auth/login" -Method Post -ContentType 'application/json' -Body $body -Headers $headers -WebSession $session -UseBasicParsing -TimeoutSec 30 -MaximumRedirection 0 }
            $loggedIn = $true
            $body = $null
            $token = ($response.Content | ConvertFrom-Json).accessToken
            if (-not $token) { throw 'Missing access token.' }
            $stage = 'Dashboard'
            for ($j=1; $j -le $DashboardRequests; $j++) {
                $null = Measure-Request 'Dashboard' { Invoke-WebRequest -Uri "$base/api/reporting/dashboard" -Headers @{Authorization="Bearer $token"} -WebSession $session -UseBasicParsing -TimeoutSec 30 -MaximumRedirection 0 }
            }
        } catch {
            # Do not print response bodies, cookies, credentials or bearer tokens.
            Write-Warning "Trial $i stopped at $stage."
            throw "Benchmark failed at $stage. Do not compare incomplete samples."
        } finally {
            if ($loggedIn) {
                try {
                    $null = Invoke-WebRequest -Uri "$base/api/auth/csrf" -WebSession $session -UseBasicParsing -TimeoutSec 30 -MaximumRedirection 0
                    $logoutHeaders = Get-CsrfHeader $session
                    $null = Invoke-WebRequest -Uri "$base/api/auth/logout" -Method Post -Headers $logoutHeaders -WebSession $session -UseBasicParsing -TimeoutSec 30 -MaximumRedirection 0
                } catch { Write-Warning 'Session logout failed; the benchmark session may remain active until expiry.' }
            }
            $body = $null
            $response = $null
            $token = $null
            $session = $null
        }
    }
    Write-Host "`nWarm authenticated API benchmark (client end-to-end)"
    $results | Group-Object Endpoint | ForEach-Object {
        $stats = $_.Group | Measure-Object -Property TotalMs -Average -Minimum -Maximum
        [pscustomobject]@{
            Endpoint=$_.Name; Requests=$_.Count
            MeanMs=[Math]::Round($stats.Average,2)
            MinMs=$stats.Minimum; MaxMs=$stats.Maximum
        }
    } | Format-Table -AutoSize
} finally {
    $credential = $null
    $securePassword.Dispose()
}
