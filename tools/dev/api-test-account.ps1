<#
.SYNOPSIS
    Checks the account and profile API against a running server (16 checks).
.DESCRIPTION
    Start the server first (tools\dev\server-run.ps1). Every run uses a new e-mail, so it can run repeatedly.
.EXAMPLE
    powershell -ExecutionPolicy Bypass -File tools\dev\api-test-account.ps1
#>
param(
    [string]$BaseUrl = "http://localhost:8080"
)

. "$PSScriptRoot\DevTools.ps1"
Initialize-DevConsole
Initialize-ApiClient $BaseUrl
Wait-ForServer

$p = $script:AccountPaths
$image = New-TestImage
$email = New-TestEmail
$password = "password123"
Write-Info "Test account: $email / $password"

$null = Invoke-Api -Method POST -Path $p.Signup -Body @{ email = $email; password = $password } -Expect 400 -Title "1a. Sign up without the agreements (refused)"
$null = Invoke-Api -Method POST -Path $p.Signup -Body (New-SignupBody $email $password) -Expect 201 -Title "1. Sign up"
$null = Invoke-Api -Method POST -Path $p.Signup -Body (New-SignupBody $email $password) -Expect 409 -Title "2. Sign up again with the same e-mail"
$null = Invoke-Api -Method POST -Path $p.Login -Body @{ email = $email; password = "wrong-password" } -Expect 401 -Title "3. Log in with a wrong password"

$login = Invoke-Api -Method POST -Path $p.Login -Body @{ email = $email; password = $password } -Expect 200 -Title "4. Log in"
if (-not $login -or -not $login.data.accessToken) { Stop-Dev "No access token, cannot continue." }
$token = $login.data.accessToken

$null = Invoke-Api -Method GET -Path $p.Languages -Expect 200 -Title "5. Languages"
$null = Invoke-Api -Method GET -Path $p.Interests -Expect 200 -Title "6. Interests"
$null = Invoke-Api -Method PATCH -Path $p.Profile -Token $token -Body @{ bio = "hello" } -Expect 403 -Title "7. Edit profile before approval (blocked)"
$null = Send-ApiFile -Path $p.StudentId -FilePath $image -ContentType "image/png" -Token $token -Expect 409 -Title "8. Student ID before profile (blocked)"
$null = Invoke-Api -Method POST -Path $p.Profile -Token $token -Expect 201 -Title "9. Create profile" `
    -Body @{ name = "Test User"; nationality = "KR"; major = "Software"; languageIds = @(1, 2) }
$null = Send-ApiFile -Path $p.StudentId -FilePath $image -ContentType "image/png" -Token $token -Expect 201 -Title "10. Submit student ID (auto-approved locally)"
$null = Invoke-Api -Method GET -Path $p.StudentIdStatus -Token $token -Expect 200 -Title "11. Student ID status"
$null = Send-ApiFile -Path $p.StudentId -FilePath $image -ContentType "image/png" -Token $token -Expect 409 -Title "12. Submit student ID again (blocked)"
$null = Invoke-Api -Method PATCH -Path $p.Profile -Token $token -Body @{ bio = "hello"; color = 2; interestIds = @(1, 5) } -Expect 200 -Title "13. Edit profile"
$null = Invoke-Api -Method GET -Path $p.Me -Token $token -Expect 200 -Title "14. My account"
$null = Invoke-Api -Method GET -Path $p.Me -Expect 401 -Title "15. Without a token"
$null = Invoke-Api -Method GET -Path "/api/v1/ping" -Expect 200 -Title "16. Ping without a token (public, used by health checks)"

Show-ApiSummary
