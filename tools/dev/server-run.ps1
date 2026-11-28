<#
.SYNOPSIS
    Runs the API server on this PC for local testing.
.DESCRIPTION
    Finds JDK 21, starts Docker Desktop if needed, starts PostgreSQL/Redis (infra/docker-compose.yml),
    prints the addresses for the emulator and for phones, then runs the server. Stop it with Ctrl+C.
.EXAMPLE
    powershell -ExecutionPolicy Bypass -File tools\dev\server-run.ps1
#>
param(
    [int]$Port = 8080
)

. "$PSScriptRoot\DevTools.ps1"
Initialize-DevConsole

$root = Get-RepoRoot
Write-ProjectInfo $root
Use-Jdk21
Start-DockerIfNeeded
$dbPort = Start-LocalDatabase $root

if ($dbPort -ne 5432) {
    $env:DB_URL = "jdbc:postgresql://localhost:$dbPort/campushangout"
}
if (-not $env:JWT_SECRET) {
    # Local development only. The deployed server gets its own secret.
    $env:JWT_SECRET = "local-only-dev-secret-please-change-0000"
}

Write-Step "Addresses for the app"
Write-Info "This PC:             http://localhost:$Port"
Write-Info "Android emulator:    http://10.0.2.2:$Port"
foreach ($ip in Get-LanAddresses) {
    Write-Info "Phone on same Wi-Fi: http://${ip}:$Port"
}
Write-Info "Phones also need the firewall rule once: tools\dev\allow-phone-access.ps1"

Write-Step "Starting the server (wait for 'Started CampusHangoutServerApplicationKt'; stop with Ctrl+C)"
Push-Location (Join-Path $root "server")
try {
    & .\gradlew.bat bootRun "--args=--server.port=$Port"
} finally {
    Pop-Location
}
