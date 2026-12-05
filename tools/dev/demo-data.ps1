<#
.SYNOPSIS
    Fills a server with demo data: six students, four upcoming hangouts, chats, friends and Knocks.
.DESCRIPTION
    For the class demo on the cloud server (or a local one). Safe to run again: existing demo accounts
    are reused, and hangouts are only created when the host has no upcoming one with the same title.
    Student IDs must be approved right away on that server (deploy with -AutoApprove true, the default).
    All demo accounts use the password printed at the end. The list is also saved to
    %LOCALAPPDATA%\CampusHangout\demo-accounts.txt.
.EXAMPLE
    powershell -ExecutionPolicy Bypass -File tools\dev\demo-data.ps1 -BaseUrl https://campus-hangout-abc123.koreacentral.cloudapp.azure.com
#>
param(
    [string]$BaseUrl = "http://localhost:8080",
    [string]$Password = "Campus2026!"
)

. "$PSScriptRoot\DevTools.ps1"
Initialize-DevConsole
[Net.ServicePointManager]::SecurityProtocol = [Net.SecurityProtocolType]::Tls12
Initialize-ApiClient $BaseUrl
Wait-ForServer 120

$paths = $script:AccountPaths
$image = New-TestImage

Write-Step "Profile options on this server"
$languages = @{}
foreach ($l in @((Invoke-Api -Method GET -Path $paths.Languages -Title "Languages").data)) { $languages[$l.name] = [long]$l.id }
$interests = @{}
foreach ($i in @((Invoke-Api -Method GET -Path $paths.Interests -Title "Interests").data)) { $interests[$i.name] = [long]$i.id }

function Get-Ids($Table, [string[]]$Names) {
    return @($Names | Where-Object { $Table.ContainsKey($_) } | ForEach-Object { $Table[$_] })
}

# Signs up (or logs in again), creates the profile and gets the student ID approved.
function Initialize-DemoUser($Spec) {
    $signup = Invoke-Api -Method POST -Path $paths.Signup -Body @{ email = $Spec.Email; password = $Password } -Expect 201 -Title "Sign up $($Spec.Name)"
    $login = Invoke-Api -Method POST -Path $paths.Login -Body @{ email = $Spec.Email; password = $Password } -Expect 200 -Title "Log in $($Spec.Name)"
    if (-not $login -or -not $login.data.accessToken) {
        Stop-Dev "Could not log in $($Spec.Email). If this account was made earlier with another password, run with -Password."
    }
    $token = $login.data.accessToken
    $me = Invoke-Api -Method GET -Path $paths.Me -Token $token -Title "Who is $($Spec.Name)"
    if (-not $me.data.profile) {
        $null = Invoke-Api -Method POST -Path $paths.Profile -Token $token -Expect 201 -Title "Profile of $($Spec.Name)" -Body @{
            name = $Spec.Name; nationality = $Spec.Country; major = $Spec.Major; languageIds = (Get-Ids $languages $Spec.Languages)
        }
    }
    # The server answers NOT_SUBMITTED, PENDING, APPROVED or REJECTED, and takes one submission per account.
    $status = Invoke-Api -Method GET -Path $paths.StudentIdStatus -Token $token -Title "Student ID of $($Spec.Name)"
    if ($status -and $status.data -and $status.data.status -eq "NOT_SUBMITTED") {
        $null = Send-ApiFile -Path $paths.StudentId -FilePath $image -ContentType "image/png" -Token $token -Expect 201 -Title "Submit student ID of $($Spec.Name)"
        $status = Invoke-Api -Method GET -Path $paths.StudentIdStatus -Token $token -Title "Student ID of $($Spec.Name) after submitting"
    }
    $current = if ($status -and $status.data) { "" + $status.data.status } else { "unknown (no answer)" }
    if ($current -ne "APPROVED") {
        if ($current -eq "PENDING") {
            Stop-Dev "The student ID of $($Spec.Name) waits for an admin. This server does not approve right away: deploy with -AutoApprove true, or approve it as an admin, then run this again."
        }
        Stop-Dev "The student ID of $($Spec.Name) is $current. Send this window to the team."
    }
    $null = Invoke-Api -Method PATCH -Path $paths.Profile -Token $token -Title "Bio and interests of $($Spec.Name)" -Body @{
        bio = $Spec.Bio; color = $Spec.Color; interestIds = (Get-Ids $interests $Spec.Interests)
    }
    return [pscustomobject]@{ Name = $Spec.Name; Email = $Spec.Email; Token = $token; UserId = [long]$me.data.userId; Use = $Spec.Use }
}

$specs = @(
    @{ Name = "Minji Kim"; Email = "demo.minji@cau.ac.kr"; Country = "KR"; Major = "Software"; Color = 1
       Languages = @("Korean", "English"); Interests = @("Coffee", "Hiking", "Photography", "Languages")
       Bio = "CAU software student. I love weekend hikes and finding new cafes."; Use = "phone" },
    @{ Name = "Hakon Berg"; Email = "demo.hakon@cau.ac.kr"; Country = "NO"; Major = "Design"; Color = 3
       Languages = @("English"); Interests = @("Hiking", "Photography", "Coffee", "Movies")
       Bio = "Exchange student from Norway. Looking for hiking buddies in Seoul."; Use = "emulator" },
    @{ Name = "Sofia Rossi"; Email = "demo.sofia@cau.ac.kr"; Country = "IT"; Major = "Business"; Color = 2
       Languages = @("English", "Korean"); Interests = @("Cooking", "Food tours", "Languages")
       Bio = "Ciao! I want to practice Korean and share Italian recipes."; Use = "" },
    @{ Name = "Yuki Tanaka"; Email = "demo.yuki@cau.ac.kr"; Country = "JP"; Major = "Film"; Color = 4
       Languages = @("Japanese", "Korean", "English"); Interests = @("Movies", "Music", "Gaming")
       Bio = "Film major. Always up for a movie night."; Use = "" },
    @{ Name = "Daniel Lee"; Email = "demo.daniel@cau.ac.kr"; Country = "US"; Major = "Computer Science"; Color = 1
       Languages = @("English"); Interests = @("Coding", "Study groups", "Running")
       Bio = "Running at Hangang every morning. Happy to study together."; Use = "" },
    @{ Name = "Wei Chen"; Email = "demo.wei@cau.ac.kr"; Country = "CN"; Major = "Economics"; Color = 3
       Languages = @("Mandarin", "English", "Korean"); Interests = @("Study groups", "Exams", "Coffee")
       Bio = "Preparing for finals. Coffee and study sessions welcome."; Use = "" }
)

Write-Step "Demo students"
$users = @{}
foreach ($spec in $specs) {
    $user = Initialize-DemoUser $spec
    $users[$spec.Email] = $user
}
$minji = $users["demo.minji@cau.ac.kr"]; $hakon = $users["demo.hakon@cau.ac.kr"]; $sofia = $users["demo.sofia@cau.ac.kr"]
$yuki = $users["demo.yuki@cau.ac.kr"]; $daniel = $users["demo.daniel@cau.ac.kr"]; $wei = $users["demo.wei@cau.ac.kr"]

Write-Step "Hangouts"
$categories = @{}
foreach ($c in @((Invoke-Api -Method GET -Path "/api/v1/room-categories" -Token $minji.Token -Title "Categories").data)) { $categories[$c.code] = [long]$c.id }

# Meetups start at a fixed Korea time, a few days from now (stored in UTC).
function Get-StartsAt([int]$Days, [int]$KstHour) {
    $kstToday = [DateTime]::UtcNow.AddHours(9).Date
    return $kstToday.AddDays($Days).AddHours($KstHour - 9).ToString("yyyy-MM-ddTHH:mm:ssZ")
}

function Initialize-Room($Owner, [string]$Title, [string]$Category, [int]$Days, [int]$Hour, [string]$Place, [int]$Max, [string]$Mode, [string]$Policy, [string]$Nickname, [string]$Description) {
    $mine = Invoke-Api -Method GET -Path "/api/v1/me/rooms?role=HOST&size=50" -Token $Owner.Token -Title "Rooms of $($Owner.Name)"
    $existing = @($mine.data.items | Where-Object { $_.title -eq $Title -and $_.status -ne "CANCELED" -and $_.status -ne "ENDED" })[0]
    if ($existing) { return [long]$existing.id }
    $room = Invoke-Api -Method POST -Path "/api/v1/rooms" -Token $Owner.Token -Expect 201 -Title "Create '$Title'" -Body @{
        title = $Title; description = $Description; categoryId = $categories[$Category]; startsAt = (Get-StartsAt $Days $Hour)
        location = $Place; maxMembers = $Max; mode = $Mode; joinPolicy = $Policy; hostNickname = $(if ($Nickname) { $Nickname } else { $null })
    }
    return [long]$room.data.id
}

function Join-Room($User, [long]$RoomId, [string]$Nickname) {
    $body = if ($Nickname) { @{ nickname = $Nickname } } else { $null }
    # 201 joined, 202 asked the host, 409 already a member: all fine for demo data.
    $null = Invoke-Api -Method POST -Path "/api/v1/rooms/$RoomId/join" -Token $User.Token -Body $body -Expect 201 -Title "$($User.Name) joins $RoomId"
}

function Send-Chat($User, [long]$RoomId, [string]$Text) {
    $null = Invoke-Api -Method POST -Path "/api/v1/rooms/$RoomId/messages" -Token $User.Token -Expect 201 -Title "$($User.Name): $Text" -Body @{ content = $Text }
}

$bbq = Initialize-Room $minji "Korean BBQ near Heukseok" "FOOD_CAFE" 2 19 "Heukseok station exit 4" 6 "REAL_NAME" "OPEN" "" `
    "Samgyeopsal dinner for anyone new to Korean BBQ. I will order for the table!"
$exchange = Initialize-Room $sofia "Korean and English language exchange" "STUDY_LANGUAGE" 3 16 "CAU library cafe" 6 "REAL_NAME" "APPROVAL" "" `
    "30 minutes in Korean, 30 minutes in English. All levels welcome."
$walk = Initialize-Room $daniel "Hangang night walk" "SPORTS_OUTDOOR" 4 20 "Dongjak station exit 2" 8 "ANONYMOUS" "OPEN" "Night Runner" `
    "Easy walk along the river. Anonymous room: join with a nickname."
$study = Initialize-Room $wei "Finals study group" "STUDY_LANGUAGE" 1 14 "Central library 3F" 5 "REAL_NAME" "OPEN" "" `
    "Quiet study with a coffee break every hour."

$fresh = $false
$history = Invoke-Api -Method GET -Path "/api/v1/rooms/$bbq/messages?size=5" -Token $minji.Token -Title "Chat of the BBQ hangout"
if (@($history.data.items | Where-Object { $_.type -eq "TEXT" }).Count -eq 0) { $fresh = $true }

if ($fresh) {
    Join-Room $sofia $bbq ""; Join-Room $yuki $bbq ""; Join-Room $daniel $bbq ""
    Send-Chat $minji $bbq "Welcome everyone! The restaurant is 2 minutes from exit 4."
    Send-Chat $sofia $bbq "Can't wait. Is it okay if I have never tried samgyeopsal?"
    Send-Chat $minji $bbq "Of course! I will show you how to wrap it in lettuce."
    Send-Chat $yuki $bbq "I will be there at 7. See you!"

    Join-Room $wei $walk "River Fox"; Join-Room $yuki $walk "Moon Walker"
    Send-Chat $daniel $walk "Meet at exit 2. Bring a light jacket, it gets windy."

    Join-Room $minji $study ""; Join-Room $daniel $study ""
    Send-Chat $wei $study "I booked a table by the window."

    # The host approves this one in the demo.
    $null = Invoke-Api -Method POST -Path "/api/v1/rooms/$exchange/join" -Token $yuki.Token -Expect 202 -Title "Yuki asks to join the exchange"
}

Write-Step "Friends and Knocks"
function Send-Knock($From, $To, [string]$Text) {
    # 201 sent; 409 means they are already friends or a Knock is waiting: fine for demo data.
    return Invoke-Api -Method POST -Path "/api/v1/knocks" -Token $From.Token -Expect 201 -Title "Knock $($From.Name) -> $($To.Name)" -Body @{ toUserId = $To.UserId; message = $Text }
}
$friends = @((Invoke-Api -Method GET -Path "/api/v1/friends" -Token $sofia.Token -Title "Friends of Sofia").data | ForEach-Object { $_.user.userId })
if ($friends -notcontains $yuki.UserId) {
    $knock = Send-Knock $sofia $yuki "Hi Yuki! Want to swap Korean study tips?"
    if ($knock -and $knock.data.id) {
        $accepted = Invoke-Api -Method POST -Path "/api/v1/knocks/$($knock.data.id)/accept" -Token $yuki.Token -Title "Yuki accepts"
        if ($accepted -and $accepted.data.roomId) { Send-Chat $yuki ([long]$accepted.data.roomId) "Sure! Lunch at the student cafeteria tomorrow?" }
    }
}
# Waiting Knocks to accept live in the demo (on the phone as Minji, and on the emulator as Hakon).
$null = Send-Knock $hakon $minji "Hi Minji! I saw you like hiking too. Gwanaksan this Saturday?"
$null = Send-Knock $daniel $hakon "Hey Hakon, want to join my morning runs at Hangang?"

$lines = @("Campus Hangout demo accounts ($BaseUrl)", "Password for all: $Password", "")
foreach ($spec in $specs) {
    $note = if ($spec.Use) { "  <- log in on the $($spec.Use)" } else { "" }
    $lines += ("{0,-12} {1}{2}" -f $spec.Name, $spec.Email, $note)
}
$stateDir = Join-Path $env:LOCALAPPDATA "CampusHangout"
if (-not (Test-Path $stateDir)) { $null = New-Item -ItemType Directory -Path $stateDir -Force }
[System.IO.File]::WriteAllLines((Join-Path $stateDir "demo-accounts.txt"), $lines, (New-Object System.Text.UTF8Encoding $false))

Write-Host ""
Write-Host "==================== Demo data ready ====================" -ForegroundColor Green
$lines | ForEach-Object { Write-Host "  $_" }
Write-Host ""
Write-Host "  Saved to $(Join-Path $stateDir 'demo-accounts.txt')"
Write-Host "  Signup, duplicate or 'already' answers above (409) are expected when this runs a second time."
