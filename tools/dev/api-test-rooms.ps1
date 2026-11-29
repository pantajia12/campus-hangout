<#
.SYNOPSIS
    Checks the meetup rooms API against a running server.
.DESCRIPTION
    Start the server first (tools\dev\server-run.ps1). Creates four approved test users
    (works locally because student IDs are auto-approved there), then walks through
    creating, finding, joining, approving, leaving, editing and canceling rooms.
.EXAMPLE
    powershell -ExecutionPolicy Bypass -File tools\dev\api-test-rooms.ps1
#>
param(
    [string]$BaseUrl = "http://localhost:8080"
)

. "$PSScriptRoot\DevTools.ps1"
Initialize-DevConsole
Initialize-ApiClient $BaseUrl
Wait-ForServer

# Makes titles unique per run, so the explore search finds this run's rooms.
$script:RunId = Get-Random -Minimum 10000 -Maximum 99999

function New-RoomBody {
    param(
        [string]$Title = "Korean BBQ near campus",
        [int]$CategoryId = 1,
        [int]$DaysFromNow = 2,
        [int]$MaxMembers = 6,
        [string]$Mode = "REAL_NAME",
        [string]$JoinPolicy = "OPEN",
        $HostNickname = $null
    )
    $startsAt = [DateTime]::UtcNow.AddDays($DaysFromNow).ToString("yyyy-MM-ddTHH:mm:ssZ")
    return @{
        title        = "$Title $script:RunId"
        description  = "Created by api-test-rooms.ps1"
        categoryId   = $CategoryId
        startsAt     = $startsAt
        location     = "Heukseok station exit 4"
        maxMembers   = $MaxMembers
        mode         = $Mode
        joinPolicy   = $JoinPolicy
        hostNickname = $HostNickname
    }
}

Write-Step "Creating four approved test users"
$image = New-TestImage
$alex = New-ApprovedTestUser "Alex" $image
$bora = New-ApprovedTestUser "Bora" $image
$chris = New-ApprovedTestUser "Chris" $image
$dana = New-ApprovedTestUser "Dana" $image

Write-Step "Categories and creating rooms"
$categories = Invoke-Api -Method GET -Path "/api/v1/room-categories" -Token $alex.Token -Title "1. Room categories"
Assert-ApiValue "1a. Number of categories" @($categories.data).Count 6
# Shown as is in the app: keyboard characters only (letters, digits, punctuation, Hangul syllables).
Assert-ApiValue "1b. Korean names use keyboard characters only" @($categories.data | Where-Object { $_.nameKo -match '[^\x20-\x7E\uAC00-\uD7A3]' }).Count 0

$open = Invoke-Api -Method POST -Path "/api/v1/rooms" -Token $alex.Token -Expect 201 -Title "2. Create an OPEN real-name room" -Body (New-RoomBody)
$openId = $open.data.id
Assert-ApiValue "2a. Creator is the host" $open.data.myStatus "HOST"

$null = Invoke-Api -Method POST -Path "/api/v1/rooms" -Token $alex.Token -Expect 400 -ExpectCode "ROOM_START_IN_PAST" `
    -Title "3. Room in the past is rejected" -Body (New-RoomBody -DaysFromNow -1)
$null = Invoke-Api -Method POST -Path "/api/v1/rooms" -Token $alex.Token -Expect 400 -ExpectCode "ROOM_NICKNAME_REQUIRED" `
    -Title "4. Anonymous room without host nickname is rejected" -Body (New-RoomBody -Mode "ANONYMOUS")

Write-Step "Explore and join"
$explore = Invoke-Api -Method GET -Path "/api/v1/rooms?q=$script:RunId" -Token $bora.Token -Title "5. Explore (search this run)"
Assert-ApiValue "5a. New room is listed" (@($explore.data.items | Where-Object { $_.id -eq $openId }).Count) 1
$null = Invoke-Api -Method GET -Path "/api/v1/rooms?categoryId=abc" -Token $bora.Token -Expect 400 -ExpectCode "INVALID_INPUT" -Title "6. Bad filter value"
$null = Invoke-Api -Method POST -Path "/api/v1/rooms/$openId/join" -Token $bora.Token -Expect 201 -Title "7. Join the OPEN room"
$null = Invoke-Api -Method POST -Path "/api/v1/rooms/$openId/join" -Token $bora.Token -Expect 409 -ExpectCode "ROOM_ALREADY_MEMBER" -Title "8. Join again"
$members = Invoke-Api -Method GET -Path "/api/v1/rooms/$openId/members" -Token $bora.Token -Title "9. Members"
Assert-ApiValue "9a. Two members" @($members.data).Count 2

Write-Step "Host approval"
$approval = Invoke-Api -Method POST -Path "/api/v1/rooms" -Token $alex.Token -Expect 201 -Title "10. Create an APPROVAL room" -Body (New-RoomBody -Title "Language exchange" -CategoryId 2 -JoinPolicy "APPROVAL")
$approvalId = $approval.data.id
$request = Invoke-Api -Method POST -Path "/api/v1/rooms/$approvalId/join" -Token $chris.Token -Expect 202 -Title "11. Ask to join"
$requestId = $request.data.requestId
$null = Invoke-Api -Method GET -Path "/api/v1/rooms/$approvalId/join-requests" -Token $chris.Token -Expect 403 -ExpectCode "ROOM_NOT_HOST" -Title "12. Non-host cannot see requests"
$null = Invoke-Api -Method GET -Path "/api/v1/rooms/$approvalId/join-requests" -Token $alex.Token -Title "13. Host sees requests"
$null = Invoke-Api -Method POST -Path "/api/v1/rooms/$approvalId/join-requests/$requestId/accept" -Token $alex.Token -Title "14. Host accepts"
$detail = Invoke-Api -Method GET -Path "/api/v1/rooms/$approvalId" -Token $chris.Token -Title "15. Room details after approval"
Assert-ApiValue "15a. Applicant is now a member" $detail.data.myStatus "MEMBER"

Write-Step "Anonymous room"
$anon = Invoke-Api -Method POST -Path "/api/v1/rooms" -Token $alex.Token -Expect 201 -Title "16. Create an anonymous room for 2" `
    -Body (New-RoomBody -Title "Late night talk" -CategoryId 6 -MaxMembers 2 -Mode "ANONYMOUS" -HostNickname "Kimchi Lover")
$anonId = $anon.data.id
$null = Invoke-Api -Method POST -Path "/api/v1/rooms/$anonId/join" -Token $dana.Token -Body @{ nickname = "kimchi lover" } -Expect 409 -ExpectCode "ROOM_NICKNAME_TAKEN" -Title "17. Nickname already used"
$null = Invoke-Api -Method POST -Path "/api/v1/rooms/$anonId/join" -Token $dana.Token -Body @{ nickname = "Night Owl" } -Expect 201 -Title "18. Join with a nickname"
$null = Invoke-Api -Method POST -Path "/api/v1/rooms/$anonId/join" -Token $bora.Token -Body @{ nickname = "Bora" } -Expect 409 -ExpectCode "ROOM_FULL" -Title "19. Room is full"
$anonMembers = Invoke-Api -Method GET -Path "/api/v1/rooms/$anonId/members" -Token $dana.Token -Title "20. Anonymous members"
Assert-ApiValue "20a. Host's real identity is hidden" ($null -eq @($anonMembers.data)[0].userId) $true

Write-Step "Leave, edit, cancel"
$null = Invoke-Api -Method POST -Path "/api/v1/rooms/$openId/leave" -Token $bora.Token -Title "21. Member leaves"
$null = Invoke-Api -Method POST -Path "/api/v1/rooms/$openId/leave" -Token $alex.Token -Expect 409 -ExpectCode "ROOM_HOST_CANNOT_LEAVE" -Title "22. Host cannot leave"
$null = Invoke-Api -Method PATCH -Path "/api/v1/rooms/$openId" -Token $bora.Token -Body @{ title = "Hacked" } -Expect 403 -ExpectCode "ROOM_NOT_HOST" -Title "23. Non-host cannot edit"
$edited = Invoke-Api -Method PATCH -Path "/api/v1/rooms/$openId" -Token $alex.Token -Body @{ title = "Samgyeopsal night" } -Title "24. Host edits"
Assert-ApiValue "24a. New title" $edited.data.title "Samgyeopsal night"
$null = Invoke-Api -Method DELETE -Path "/api/v1/rooms/$openId" -Token $alex.Token -Title "25. Host cancels"
$null = Invoke-Api -Method GET -Path "/api/v1/rooms/$openId" -Token $chris.Token -Expect 404 -ExpectCode "ROOM_NOT_FOUND" -Title "26. Canceled room is hidden from non-members"

Write-Step "My rooms and access"
$mine = Invoke-Api -Method GET -Path "/api/v1/me/rooms?role=HOST" -Token $alex.Token -Title "27. Rooms I host"
Assert-ApiValue "27a. Alex hosts 3 rooms" @($mine.data.items).Count 3
$null = Invoke-Api -Method GET -Path "/api/v1/rooms" -Expect 401 -Title "28. Without a token"

Show-ApiSummary
