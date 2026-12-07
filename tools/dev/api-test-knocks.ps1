<#
.SYNOPSIS
    Checks knocks, friends and the 1:1 chat against a running server.
.DESCRIPTION
    Start the server first (tools\dev\server-run.ps1). Creates three approved test users
    (works locally because student IDs are auto-approved there), then sends, declines, cancels
    and accepts knocks, checks the KNOCK_* events on the WebSocket, the friends list and the 1:1 chat.
.EXAMPLE
    powershell -ExecutionPolicy Bypass -File tools\dev\api-test-knocks.ps1
#>
param(
    [string]$BaseUrl = "http://localhost:8080"
)

. "$PSScriptRoot\DevTools.ps1"
Initialize-DevConsole
Initialize-ApiClient $BaseUrl
Wait-ForServer

Write-Step "Creating three approved test users"
$image = New-TestImage
$alex = New-ApprovedTestUser "Alex" $image
$bora = New-ApprovedTestUser "Bora" $image
$chris = New-ApprovedTestUser "Chris" $image
$boraSocket = Open-ChatSocket $bora.Token
$alexSocket = Open-ChatSocket $alex.Token
Assert-ApiValue "1. Alex and Bora connect to the WebSocket" (($null -ne $boraSocket) -and ($null -ne $alexSocket)) $true

Write-Step "Sending a knock"
$knock = Invoke-Api -Method POST -Path "/api/v1/knocks" -Token $alex.Token -Expect 201 -Title "2. Alex knocks on Bora" -Body @{
    toUserId = $bora.UserId; message = "  Hi Bora! Coffee after class?  "
}
Assert-ApiValue "2a. The message is trimmed" $knock.data.message "Hi Bora! Coffee after class?"
Assert-ApiValue "2b. Real names on both sides" "$($knock.data.from.displayName) -> $($knock.data.to.displayName)" "Alex -> Bora"
$received = Receive-SocketEvent $boraSocket "KNOCK_RECEIVED"
Assert-ApiValue "3. Bora gets KNOCK_RECEIVED on the WebSocket" $received.knockId $knock.data.id
$inbox = Invoke-Api -Method GET -Path "/api/v1/knocks?box=received" -Token $bora.Token -Title "4. Bora's received knocks"
Assert-ApiValue "4a. Alex's knock is there" @($inbox.data)[0].from.displayName "Alex"
$sent = Invoke-Api -Method GET -Path "/api/v1/knocks?box=sent" -Token $alex.Token -Title "5. Alex's sent knocks"
Assert-ApiValue "5a. One waiting" @($sent.data).Count 1

Write-Step "Rules"
$null = Invoke-Api -Method POST -Path "/api/v1/knocks" -Token $alex.Token -Body @{ toUserId = $alex.UserId; message = "Me?" } -Expect 400 -ExpectCode "KNOCK_SELF" -Title "6. No knocking on yourself"
$null = Invoke-Api -Method POST -Path "/api/v1/knocks" -Token $alex.Token -Body @{ toUserId = 999999999; message = "Hello?" } -Expect 404 -ExpectCode "KNOCK_TARGET_NOT_FOUND" -Title "7. Unknown person"
$null = Invoke-Api -Method POST -Path "/api/v1/knocks" -Token $alex.Token -Body @{ toUserId = $chris.UserId; message = "   " } -Expect 400 -ExpectCode "INVALID_INPUT" -Title "8. Blank message"
$null = Invoke-Api -Method POST -Path "/api/v1/knocks" -Token $bora.Token -Body @{ toUserId = $alex.UserId; message = "Hi back" } -Expect 409 -ExpectCode "KNOCK_ALREADY_PENDING" -Title "9. One waiting knock per pair, either direction"
$null = Invoke-Api -Method POST -Path "/api/v1/knocks/$($knock.data.id)/accept" -Token $alex.Token -Expect 403 -ExpectCode "KNOCK_NOT_RECEIVER" -Title "10. The sender cannot accept"
$null = Invoke-Api -Method DELETE -Path "/api/v1/knocks/$($knock.data.id)" -Token $bora.Token -Expect 403 -ExpectCode "KNOCK_NOT_SENDER" -Title "11. The receiver cannot cancel"

Write-Step "Decline and cancel"
$toChris = Invoke-Api -Method POST -Path "/api/v1/knocks" -Token $alex.Token -Expect 201 -Title "12. Alex knocks on Chris" -Body @{ toUserId = $chris.UserId; message = "Study together?" }
$null = Invoke-Api -Method POST -Path "/api/v1/knocks/$($toChris.data.id)/decline" -Token $chris.Token -Title "13. Chris declines"
$null = Invoke-Api -Method POST -Path "/api/v1/knocks/$($toChris.data.id)/accept" -Token $chris.Token -Expect 404 -ExpectCode "KNOCK_NOT_FOUND" -Title "14. An answered knock is gone"
$again = Invoke-Api -Method POST -Path "/api/v1/knocks" -Token $alex.Token -Expect 201 -Title "15. After a decline Alex can knock again" -Body @{ toUserId = $chris.UserId; message = "Maybe next week?" }
$null = Invoke-Api -Method DELETE -Path "/api/v1/knocks/$($again.data.id)" -Token $alex.Token -Title "16. Alex takes it back"
$chrisInbox = Invoke-Api -Method GET -Path "/api/v1/knocks" -Token $chris.Token -Title "17. Chris's received knocks"
Assert-ApiValue "17a. Nothing waiting" @($chrisInbox.data).Count 0

Write-Step "Accept: friends and a 1:1 chat"
$accepted = Invoke-Api -Method POST -Path "/api/v1/knocks/$($knock.data.id)/accept" -Token $bora.Token -Title "18. Bora accepts"
$roomId = $accepted.data.roomId
Assert-ApiValue "18a. A 1:1 chat was opened" ($roomId -gt 0) $true
$acceptedEvent = Receive-SocketEvent $alexSocket "KNOCK_ACCEPTED"
Assert-ApiValue "19. Alex gets KNOCK_ACCEPTED with the chat" $acceptedEvent.roomId $roomId
$friends = Invoke-Api -Method GET -Path "/api/v1/friends" -Token $alex.Token -Title "20. Alex's friends"
Assert-ApiValue "20a. Bora, with the same chat" "$(@($friends.data)[0].user.displayName) $(@($friends.data)[0].roomId)" "Bora $roomId"
$null = Invoke-Api -Method POST -Path "/api/v1/knocks" -Token $bora.Token -Body @{ toUserId = $alex.UserId; message = "Hi again" } -Expect 409 -ExpectCode "KNOCK_ALREADY_FRIENDS" -Title "21. Friends do not knock again"
$history = Invoke-Api -Method GET -Path "/api/v1/rooms/$roomId/messages" -Token $bora.Token -Title "22. Bora opens the 1:1 chat"
Assert-ApiValue "22a. It starts with the knock message from Alex" "$(@($history.data.items)[0].sender.displayName): $(@($history.data.items)[0].content)" "Alex: Hi Bora! Coffee after class?"
$null = Invoke-Api -Method POST -Path "/api/v1/rooms/$roomId/messages" -Token $bora.Token -Body @{ content = "Sure, see you at 3" } -Expect 201 -Title "23. Bora replies"
$pushed = Receive-SocketEvent $alexSocket "MESSAGE_CREATED"
Assert-ApiValue "23a. Alex gets it on the WebSocket" $pushed.message.content "Sure, see you at 3"
$chats = Invoke-Api -Method GET -Path "/api/v1/me/chats" -Token $alex.Token -Title "24. Alex's chat list"
$row = @($chats.data | Where-Object { $_.roomId -eq $roomId })[0]
Assert-ApiValue "24a. A DIRECT chat named after Bora" "$($row.type) $($row.title)" "DIRECT Bora"
Assert-ApiValue "24b. One unread message" $row.unreadCount 1
$null = Invoke-Api -Method GET -Path "/api/v1/rooms/$roomId/messages" -Token $chris.Token -Expect 403 -ExpectCode "ROOM_NOT_MEMBER" -Title "25. Others cannot read the 1:1 chat"
$null = Invoke-Api -Method GET -Path "/api/v1/rooms/$roomId" -Token $alex.Token -Expect 404 -ExpectCode "ROOM_NOT_FOUND" -Title "26. A 1:1 chat is not a meetup room"

Write-Step "Recommendations"
$forAlex = Invoke-Api -Method GET -Path "/api/v1/friends/recommendations?size=50" -Token $alex.Token -Title "27. Alex's recommendations"
$alexIds = @($forAlex.data | ForEach-Object { $_.user.userId })
Assert-ApiValue "27a. Chris is recommended" ($alexIds -contains $chris.UserId) $true
Assert-ApiValue "27b. Bora (already a friend) is not" ($alexIds -contains $bora.UserId) $false
Assert-ApiValue "27c. Every item has a score from 0 to 1" (@($forAlex.data | Where-Object { $_.score -lt 0 -or $_.score -gt 1 }).Count) 0

Write-Step "Reports"
$firstMessage = @($history.data.items)[0].id
$null = Invoke-Api -Method POST -Path "/api/v1/reports" -Token $bora.Token -Expect 201 -Title "28. Bora reports a message in the 1:1 chat" -Body @{
    targetType = "MESSAGE"; targetId = $firstMessage; reason = "SPAM"; detail = "api-test-knocks"
}
$null = Invoke-Api -Method POST -Path "/api/v1/reports" -Token $bora.Token -Expect 409 -ExpectCode "REPORT_DUPLICATE" -Title "29. Only once per target" -Body @{
    targetType = "MESSAGE"; targetId = $firstMessage; reason = "SPAM"
}
$null = Invoke-Api -Method POST -Path "/api/v1/reports" -Token $chris.Token -Expect 404 -ExpectCode "REPORT_TARGET_NOT_FOUND" -Title "30. Outsiders cannot report a message they cannot see" -Body @{
    targetType = "MESSAGE"; targetId = $firstMessage; reason = "SPAM"
}
$null = Invoke-Api -Method POST -Path "/api/v1/reports" -Token $alex.Token -Expect 400 -ExpectCode "REPORT_SELF" -Title "31. Nobody reports themselves" -Body @{
    targetType = "USER"; targetId = $alex.UserId; reason = "OTHER"
}

Close-ChatSocket $boraSocket
Close-ChatSocket $alexSocket
Show-ApiSummary
