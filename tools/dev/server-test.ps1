<#
.SYNOPSIS
    Runs the server tests with JDK 21 and shows the failing tests if any.
.EXAMPLE
    powershell -ExecutionPolicy Bypass -File tools\dev\server-test.ps1
.EXAMPLE
    powershell -ExecutionPolicy Bypass -File tools\dev\server-test.ps1 -Tests "*RoomApiTest*"
#>
param(
    [string]$Tests = ""
)

. "$PSScriptRoot\DevTools.ps1"
Initialize-DevConsole

$root = Get-RepoRoot
Write-ProjectInfo $root
Use-Jdk21

Write-Step "Running server tests"
Push-Location (Join-Path $root "server")
try {
    $gradleArgs = @("test")
    if ($Tests) { $gradleArgs += @("--tests", $Tests) }
    & .\gradlew.bat @gradleArgs
    if ($LASTEXITCODE -eq 0) {
        Write-Ok "All server tests passed."
        exit 0
    }

    Write-Step "Failing tests"
    $results = @(Get-ChildItem "build\test-results\test\*.xml" -ErrorAction SilentlyContinue)
    $failures = @($results | Select-String -Pattern '<failure' -Context 0, 12)
    if ($failures.Count -gt 0) {
        $failures | ForEach-Object { Write-Host ($_.ToString()) }
    } else {
        Write-Info "No failing test was recorded, so the code probably did not compile."
        Write-Info "Look above for lines starting with 'e:' (compiler errors)."
    }
    Stop-Dev "Server tests failed."
} finally {
    Pop-Location
}
