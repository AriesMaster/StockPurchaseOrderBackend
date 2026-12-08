# Local JVM startup comparison. Uses isolated disposable PostgreSQL databases.
# Run from repository root with Docker Desktop running (PowerShell 5.1+).
param(
    [ValidateRange(30,1800)][int]$TimeoutSeconds = 480,
    [ValidateSet('default','c1')][string[]]$Variants = @('default','c1'),
    [switch]$SkipBuild
)
$ErrorActionPreference = 'Stop'
$tag = 'stockflow-perf:local'
$suffix = [Guid]::NewGuid().ToString('N').Substring(0,8)
$network = "stockflow-perf-$suffix"
$secretBytes = New-Object byte[] 32
$rng = [System.Security.Cryptography.RandomNumberGenerator]::Create()
try { $rng.GetBytes($secretBytes) } finally { $rng.Dispose() }
$jwtSecret = [Convert]::ToBase64String($secretBytes)
$dbPassword = [Guid]::NewGuid().ToString('N')
function Invoke-DockerChecked {
    param([string[]]$Arguments)
    & docker @Arguments
    if ($LASTEXITCODE -ne 0) { throw "Docker command failed (exit $LASTEXITCODE)." }
}
# Windows PowerShell 5.1 converts redirected native stderr into error records.
# Docker logs includes harmless JVM startup messages on stderr; preserve both streams.
function Get-ContainerLogs {
    param([string]$Container, [int]$Tail = 0)
    $ErrorActionPreference = 'Continue'
    $logArgs = @('logs')
    if ($Tail -gt 0) { $logArgs += @('--tail', [string]$Tail) }
    $logArgs += $Container
    & docker @logArgs 2>&1 | ForEach-Object { $_.ToString() }
}
function Remove-BenchmarkResources {
    param([string[]]$Arguments)
    $ErrorActionPreference = 'Continue'
    & docker @Arguments 2>&1 | Out-Null
}
function Measure-Variant {
    param([string]$Variant, [string]$JvmOptions)
    $db = "stockflow-perf-db-$suffix-$Variant"
    $app = "stockflow-perf-api-$suffix-$Variant"
    try {
        Invoke-DockerChecked -Arguments @('run','-d','--name',$db,'--network',$network,
            '-e','POSTGRES_DB=stockflow_test','-e','POSTGRES_USER=stockflow',
            '-e',"POSTGRES_PASSWORD=$dbPassword",'postgres:17-alpine') | Out-Null
        $dbReady = $false
        for ($i=0; $i -lt 60; $i++) {
            & docker exec $db pg_isready -h 127.0.0.1 -U stockflow -d stockflow_test | Out-Null
            if ($LASTEXITCODE -eq 0) { $dbReady = $true; break }
            Start-Sleep -Seconds 1
        }
        if (-not $dbReady) { throw 'Benchmark PostgreSQL did not become ready.' }
        Invoke-DockerChecked -Arguments @('exec',$db,'psql','-v','ON_ERROR_STOP=1','-U','stockflow',
            '-d','stockflow_test','-c','CREATE ROLE anon NOLOGIN; CREATE ROLE authenticated NOLOGIN;') | Out-Null
        $arguments = @('run','-d','--name',$app,'--network',$network,'--cpus','0.1','--memory','512m',
            '-p','127.0.0.1::8080','-e','SPRING_PROFILES_ACTIVE=cloud','-e','PORT=8080',
            '-e',"STOCKFLOW_DB_URL=jdbc:postgresql://${db}:5432/stockflow_test",
            '-e','STOCKFLOW_DB_USERNAME=stockflow','-e',"STOCKFLOW_DB_PASSWORD=$dbPassword",
            '-e',"STOCKFLOW_JWT_SECRET_BASE64=$jwtSecret",'-e','STOCKFLOW_DEMO_ENABLED=true')
        if ($JvmOptions) { $arguments += @('-e',"JAVA_TOOL_OPTIONS=$JvmOptions") }
        $arguments += $tag
        Write-Host "Starting $Variant (0.1 CPU / 512 MB)..."
        $timer = [Diagnostics.Stopwatch]::StartNew()
        Invoke-DockerChecked -Arguments $arguments | Out-Null
        $portMapping = Invoke-DockerChecked -Arguments @('port',$app,'8080/tcp')
        $port = ($portMapping | Select-Object -First 1) -replace '^.*:', ''
        $base = "http://127.0.0.1:$port"
        $ready = $false
        while ($timer.Elapsed.TotalSeconds -lt $TimeoutSeconds) {
            $running = & docker inspect --format '{{.State.Running}}' $app
            if ($running -ne 'true') { throw "$Variant container stopped before readiness." }
            $logs = @(Get-ContainerLogs -Container $app)
            if (($logs -join "`n") -match 'Demo account provisioning completed: outcome=success') {
                $http = & curl.exe -s -o NUL --max-time 4 -w '%{http_code}' "$base/actuator/health"
                if ($LASTEXITCODE -eq 0 -and $http -eq '200') { $ready = $true; break }
            }
            Start-Sleep -Seconds 3
        }
        if (-not $ready) {
            $timer.Stop()
            Write-Warning "$Variant did not become ready within the benchmark timeout."
            Get-ContainerLogs -Container $app -Tail 25 | Out-Host
            return [pscustomobject]@{Variant=$Variant; Status='Timed out'; ReadySeconds=$null; WarmHealthMeanMs=$null; TimeoutSeconds=$TimeoutSeconds}
        }
        $timer.Stop()
        $startup = [Math]::Round($timer.Elapsed.TotalSeconds, 3)
        Write-Host "$Variant ready in $startup seconds"
        $logs | Select-String 'Started StockPurchaseOrderBackendApplication|Demo account provisioning completed|HikariPool.*Start completed' | ForEach-Object { Write-Host $_.Line }
        $times = @()
        for ($i=0; $i -lt 10; $i++) {
            $result = & curl.exe -s -o NUL --max-time 30 -w '%{http_code} %{time_total}' "$base/actuator/health"
            if ($LASTEXITCODE -ne 0 -or $result -notmatch '^200 ([0-9.]+)$') { throw "$Variant warm health failed." }
            $times += [double]::Parse($Matches[1],[Globalization.CultureInfo]::InvariantCulture)
        }
        [pscustomobject]@{Variant=$Variant; Status='Ready'; ReadySeconds=$startup; WarmHealthMeanMs=[Math]::Round(($times | Measure-Object -Average).Average*1000,1); TimeoutSeconds=$TimeoutSeconds}
    } catch {
        Get-ContainerLogs -Container $app -Tail 40 | Out-Host
        throw
    } finally {
        Remove-BenchmarkResources -Arguments @('rm','-f','-v',$app,$db)
    }
}
try {
    if ($SkipBuild) {
        Invoke-DockerChecked -Arguments @('image','inspect','--format','{{.Id}}',$tag) | Out-Null
        Write-Host "Reusing cached image $tag. Ensure it was built from the intended commit."
    } else {
        Invoke-DockerChecked -Arguments @('build','-t',$tag,'.') | Out-Host
    }
    Invoke-DockerChecked -Arguments @('network','create',$network) | Out-Null
    $results = foreach ($variant in $Variants) {
        $jvmOptions = if ($variant -eq 'c1') { '-XX:TieredStopAtLevel=1' } else { '' }
        Measure-Variant -Variant $variant -JvmOptions $jvmOptions
    }
    $results | Format-Table -AutoSize
    Write-Host 'Comparison uses fresh local databases, not production. One trial per variant; warm health is not a throughput test.'
} finally {
    Remove-BenchmarkResources -Arguments @('network','rm',$network)
}
