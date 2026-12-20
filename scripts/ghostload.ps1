param(
    [Parameter(Position = 0)]
    [ValidateSet("setup", "build", "test", "dev", "run-lab", "verify", "stop", "clean")]
    [string]$Command = "setup"
)

$ErrorActionPreference = "Stop"
$RepoRoot = Split-Path -Parent $PSScriptRoot
Set-Location $RepoRoot

function Get-MavenPath {
    $globalMvn = Get-Command mvn -ErrorAction SilentlyContinue
    if ($globalMvn) { return $globalMvn.Source }
    $localMvn = Join-Path $RepoRoot ".tools\apache-maven-3.9.9\bin\mvn.cmd"
    if (Test-Path $localMvn) { return $localMvn }
    Write-Host "Bootstrapping pinned Apache Maven 3.9.9 into .tools/..." -ForegroundColor Cyan
    New-Item -ItemType Directory -Force -Path (Join-Path $RepoRoot ".tools") | Out-Null
    $zip = Join-Path $RepoRoot ".tools\apache-maven-3.9.9-bin.zip"
    Invoke-WebRequest -Uri "https://repo.maven.apache.org/maven2/org/apache/maven/apache-maven/3.9.9/apache-maven-3.9.9-bin.zip" -OutFile $zip -UseBasicParsing
    Expand-Archive -Path $zip -DestinationPath (Join-Path $RepoRoot ".tools") -Force
    Remove-Item $zip -Force
    return $localMvn
}

function Assert-Tool($name) {
    if (-not (Get-Command $name -ErrorAction SilentlyContinue)) {
        throw "Required tool '$name' was not found on PATH."
    }
}

function Test-PortInUse([int]$Port) {
    $conn = Get-NetTCPConnection -LocalPort $Port -State Listen -ErrorAction SilentlyContinue
    return ($null -ne $conn)
}

switch ($Command) {
    "setup" {
        Assert-Tool "java"
        Assert-Tool "node"
        $mvn = Get-MavenPath
        Write-Host "Java:" -NoNewline; java -version
        Write-Host "Node: $(node -v)"
        Write-Host "Maven: $mvn"
        if (Test-Path "apps\web-console\package.json") {
            Push-Location "apps\web-console"
            & npm.cmd install
            Pop-Location
        }
        Write-Host "Setup complete." -ForegroundColor Green
    }
    "build" {
        $mvn = Get-MavenPath
        & $mvn -B -DskipTests install
        if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
        Push-Location "apps\web-console"
        & npm.cmd run build
        $code = $LASTEXITCODE
        Pop-Location
        if ($code -ne 0) { exit $code }
    }
    "test" {
        $mvn = Get-MavenPath
        & $mvn -B test
        if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
        if (Get-Command python -ErrorAction SilentlyContinue) {
            python -m unittest discover -s sdk\python -p "test_*.py" -v
            if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
        }
        node --test sdk\nodejs\index.test.mjs
        if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
        $goCmd = Get-Command go -ErrorAction SilentlyContinue
        if (-not $goCmd -and (Test-Path "C:\Program Files\Go\bin\go.exe")) { $goCmd = @{ Source = "C:\Program Files\Go\bin\go.exe" } }
        if (-not $goCmd -and (Test-Path (Join-Path $RepoRoot ".tools\go\bin\go.exe"))) { $goCmd = @{ Source = (Join-Path $RepoRoot ".tools\go\bin\go.exe") } }
        if ($goCmd) {
            Push-Location "agents\go-agent"; & $goCmd.Source test -v ./...; $c1 = $LASTEXITCODE; Pop-Location
            if ($c1 -ne 0) { exit $c1 }
            Push-Location "sdk\go"; & $goCmd.Source test -v ./...; $c2 = $LASTEXITCODE; Pop-Location
            if ($c2 -ne 0) { exit $c2 }
        }
        Push-Location "apps\web-console"
        & npm.cmd run typecheck
        $code = $LASTEXITCODE
        Pop-Location
        if ($code -ne 0) { exit $code }
    }
    "dev" {
        if (Test-PortInUse 8080) { throw "Port 8080 is already in use. Stop the existing process or run '.\scripts\ghostload.ps1 stop'." }
        if (Test-PortInUse 8091) { throw "Port 8091 is already in use. Stop the existing process or run '.\scripts\ghostload.ps1 stop'." }
        $webPort = 3000
        if (Test-PortInUse 3000) {
            Write-Warning "Port 3000 is already in use by another process; starting Web Console on fallback port 3005."
            $webPort = 3005
        }
        Write-Host "Starting GHOSTLOAD Control Plane (:8080)..." -ForegroundColor Cyan
        Start-Process -FilePath "java" -ArgumentList "-jar", "services\control-plane\target\ghostload-control-plane-0.2.0.jar", "--spring.profiles.active=local", "--ghostload.cors.allowed-origins=http://localhost:$webPort,http://127.0.0.1:$webPort,http://localhost:3000" -WorkingDirectory $RepoRoot
        Write-Host "Starting Sample Instrumented Java Workload App (:8091)..." -ForegroundColor Cyan
        Start-Process -FilePath "java" -ArgumentList "-jar", "workload-lab\sample-java-app\target\ghostload-sample-java-app-0.2.0.jar" -WorkingDirectory $RepoRoot
        Write-Host "Starting Web Console (:$webPort)..." -ForegroundColor Cyan
        Start-Process -FilePath "npx.cmd" -ArgumentList "next", "start", "-p", "$webPort" -WorkingDirectory (Join-Path $RepoRoot "apps\web-console")
        Write-Host "GHOSTLOAD is starting:" -ForegroundColor Green
        Write-Host "  Control Plane API : http://localhost:8080/api/v1/docs"
        Write-Host "  Workload Lab App  : http://localhost:8091/lab/status"
        Write-Host "  Web Console UI    : http://localhost:$webPort"
    }
    "run-lab" {
        $mvn = Get-MavenPath
        & $mvn -pl workload-lab/sample-java-app spring-boot:run
    }
    "verify" {
        & $PSCommandPath test
    }
    "stop" {
        Get-CimInstance Win32_Process | Where-Object {
            $_.CommandLine -match "ghostload-control-plane" -or
            $_.CommandLine -match "ghostload-sample-java-app" -or
            $_.CommandLine -match "next start" -or
            $_.CommandLine -match "next dev"
        } | ForEach-Object {
            Stop-Process -Id $_.ProcessId -Force -ErrorAction SilentlyContinue
            Write-Host "Stopped PID $($_.ProcessId)"
        }
    }
    "clean" {
        $mvn = Get-MavenPath
        & $mvn -B clean
        Remove-Item -Recurse -Force -ErrorAction SilentlyContinue "apps\web-console\.next", ".ghostload-data"
    }
}
