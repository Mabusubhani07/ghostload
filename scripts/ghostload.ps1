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
        & $mvn -B -DskipTests package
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
        Push-Location "apps\web-console"
        & npm.cmd run typecheck
        $code = $LASTEXITCODE
        Pop-Location
        if ($code -ne 0) { exit $code }
    }
    "dev" {
        $mvn = Get-MavenPath
        Write-Host "Starting GHOSTLOAD Control Plane (:8080)..." -ForegroundColor Cyan
        Start-Process -FilePath "java" -ArgumentList "-jar", "services\control-plane\target\ghostload-control-plane-0.2.0.jar", "--spring.profiles.active=local" -WorkingDirectory $RepoRoot
        Write-Host "Starting Sample Instrumented Java Workload App (:8091)..." -ForegroundColor Cyan
        Start-Process -FilePath "java" -ArgumentList "-jar", "workload-lab\sample-java-app\target\ghostload-sample-java-app-0.2.0.jar" -WorkingDirectory $RepoRoot
        Write-Host "Starting Web Console (:3000)..." -ForegroundColor Cyan
        Start-Process -FilePath "npm.cmd" -ArgumentList "run", "dev" -WorkingDirectory (Join-Path $RepoRoot "apps\web-console")
        Write-Host "Services started. Control Plane: http://localhost:8080 | Lab: http://localhost:8091 | Console: http://localhost:3000" -ForegroundColor Green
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
            $_.CommandLine -match "web-console"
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
