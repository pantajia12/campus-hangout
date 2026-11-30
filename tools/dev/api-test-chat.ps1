<#
.SYNOPSIS
    Checks the group chat API and the WebSocket against a running server.
.DESCRIPTION
    Start the server first (tools\dev\server-run.ps1). Creates three approved test users
    (works locally because student IDs are auto-approved there), then sends messages over REST
    and checks that they arrive on the WebSocket, with unread counts, paging and read-only rooms.
.EXAMPLE
    powershell -ExecutionPolicy Bypass -File tools\dev\api-test-chat.ps1
#>
param(
    [string]$BaseUrl = "http://localhost:8080"
)

. "$PSScriptRoot\DevTools.ps1"
Initialize-DevConsole
Initialize-ApiClient $BaseUrl
Wait-ForServer

$script:RunId = Get-Random -Minimum 10000 -Maximum 99999

# ---------------------------------------------------------------- WebSocket helpers

# Connects to /ws with the token in the Authorization header, like the app. $null if refused.
# GetResult() of a Task returns a value object in PowerShell; "$null =" keeps it out of the
# function's output, so the caller gets the socket alone.
function Open-ChatSocket([string]$Token) {
    $socket = New-Object System.Net.WebSockets.ClientWebSocket
    $socket.Options.SetRequestHeader("Authorization", "Bearer $Token")
    $uri = New-Object System.Uri -ArgumentList (($script:ApiBase -replace '^http', 'ws') + "/ws")
    try {
        $null = $socket.ConnectAsync($uri, [System.Threading.CancellationToken]::None).GetAwaiter().GetResult()
        return $socket
    } catch {
        $socket.Dispose()
        return $null
    }
}

# Waits for the next event of $Type, skipping other events. $null if none arrives in time.
# A receive that times out closes the socket, so only wait for events that should come.
function Receive-SocketEvent($Socket, [string]$Type, [int]$Seconds = 5) {
    if ($null -eq $Socket) { return $null }
    $deadline = (Get-Date).AddSeconds($Seconds)
    $buffer = New-Object byte[] 65536
    while ((Get-Date) -lt $deadline) {
        $left = [int][Math]::Max(1, ($deadline - (Get-Date)).TotalMilliseconds)
        $timeout = New-Object System.Threading.CancellationTokenSource -ArgumentList $left
        $text = ""
        try {
            do {
                $segment = New-Object System.ArraySegment[byte] -ArgumentList (, $buffer)
                $result = $Socket.ReceiveAsync($segment, $timeout.Token).GetAwaiter().GetResult()
                if ($result.MessageType -eq [System.Net.WebSockets.WebSocketMessageType]::Close) {
                    Write-Host "   socket closed by the server: $($Socket.CloseStatus) $($Socket.CloseStatusDescription)"
                    return $null
                }
                $text += [System.Text.Encoding]::UTF8.GetString($buffer, 0, $result.Count)
            } while (-not $result.EndOfMessage)
        } catch {
            Write-Host "   socket: nothing within $Seconds seconds ($($_.Exception.GetBaseException().Message))"
            return $null
        }
        Write-Host "   socket: $text"
        $event = $null
        try { $event = $text | ConvertFrom-Json } catch { }
        if ($event -and $event.type -eq $Type) { return $event }
    }
    return $null
}

# Closes politely, but gives up after 3 seconds so the summary always prints.
function Close-ChatSocket($Socket) {
    if ($null -eq $Socket) { return }
    $timeout = New-Object System.Threading.CancellationTokenSource -ArgumentList 3000
    try {
        $null = $Socket.CloseAsync([System.Net.WebSockets.WebSocketCloseStatus]::NormalClosure, "done", $timeout.Token).GetAwaiter().GetResult()
    } catch { }
    $Socket.Dispose()
}

# ---------------------------------------------------------------- checks

Write-Step "Creating three approved test users"
$image = New-TestImage
$alex = New-ApprovedTestUser "Alex" $image
$bora = New-ApprovedTestUser "Bora" $image
$chris = New-ApprovedTestUser "Chris" $image

Write-Step "A room with two members"
$startsAt = [DateTime]::UtcNow.AddDays(2).ToString("yyyy-MM-ddTHH:mm:ssZ")
$room = Invoke-Api -Method POST -Path "/api/v1/rooms" -Token $alex.Token -Expect 201 -Title "1. Alex creates a room" -Body @{
    title = "Chat check $script:RunId"; description = "Created by api-test-chat.ps1"; categoryId = 1; startsAt = $startsAt
    location = "Main gate"; maxMembers = 6; mode = "REAL_NAME"; joinPolicy = "OPEN"; hostNickname = $null
}
$roomId = $room.data.id
$null = Invoke-Api -Method POST -Path "/api/v1/rooms/$roomId/join" -Token $bora.Token -Expect 201 -Title "2. Bora joins"

Write-Step "WebSocket"
$badSocket = Open-ChatSocket "not-a-token"
Assert-ApiValue "3. A bad token is refused" ($null -eq $badSocket) $true
Close-ChatSocket $badSocket
$boraSocket = Open-ChatSocket $bora.Token
Assert-ApiValue "4. Bora connects with her token" ($null -ne $boraSocket) $true

Write-Step "Sending and receiving"
$sent = Invoke-Api -Method POST -Path "/api/v1/rooms/$roomId/messages" -Token $alex.Token -Body @{ content = "  Hello Bora  " } -Expect 201 -Title "5. Alex sends a message"
Assert-ApiValue "5a. The message is trimmed" $sent.data.content "Hello Bora"
Assert-ApiValue "5b. Alex sees it as his own" $sent.data.sender.isMe $true
$pushed = Receive-SocketEvent $boraSocket "MESSAGE_CREATED"
Assert-ApiValue "6. Bora gets it on the WebSocket" $pushed.message.content "Hello Bora"
Assert-ApiValue "6a. For Bora it is not her own" $pushed.message.sender.isMe $false

$chats = Invoke-Api -Method GET -Path "/api/v1/me/chats" -Token $bora.Token -Title "7. Bora's chat list"
$row = @($chats.data | Where-Object { $_.roomId -eq $roomId })[0]
Assert-ApiValue "7a. One unread message (her own 'joined' line does not count)" $row.unreadCount 1
Assert-ApiValue "7b. Last message" $row.lastMessage.content "Hello Bora"

$history = Invoke-Api -Method GET -Path "/api/v1/rooms/$roomId/messages" -Token $bora.Token -Title "8. Bora opens the chat"
Assert-ApiValue "8a. Newest first" @($history.data.items)[0].content "Hello Bora"
Assert-ApiValue "8b. Then the joined line" @($history.data.items)[1].systemEvent "MEMBER_JOINED"
$chats = Invoke-Api -Method GET -Path "/api/v1/me/chats" -Token $bora.Token -Title "9. Chat list after opening"
Assert-ApiValue "9a. Nothing unread" (@($chats.data | Where-Object { $_.roomId -eq $roomId })[0]).unreadCount 0

$mine = Invoke-Api -Method POST -Path "/api/v1/rooms/$roomId/messages" -Token $bora.Token -Body @{ content = "Hi Alex" } -Expect 201 -Title "10. Bora replies"
$echo = Receive-SocketEvent $boraSocket "MESSAGE_CREATED"
Assert-ApiValue "10a. Her other devices get it marked as hers" $echo.message.sender.isMe $true
$null = Invoke-Api -Method POST -Path "/api/v1/rooms/$roomId/read" -Token $alex.Token -Body @{ lastReadMessageId = $mine.data.id } -Title "11. Alex marks it read"

Write-Step "Paging and rules"
foreach ($n in 1..3) {
    $null = Invoke-Api -Method POST -Path "/api/v1/rooms/$roomId/messages" -Token $alex.Token -Body @{ content = "Plan $n" } -Expect 201 -Title "12.$n Alex sends Plan $n"
    $null = Receive-SocketEvent $boraSocket "MESSAGE_CREATED"
}
$page = Invoke-Api -Method GET -Path "/api/v1/rooms/$roomId/messages?size=2" -Token $alex.Token -Title "13. First page of 2"
Assert-ApiValue "13a. More pages" $page.data.hasNext $true
$oldest = @($page.data.items)[1].id
$older = Invoke-Api -Method GET -Path "/api/v1/rooms/$roomId/messages?size=2&before=$oldest" -Token $alex.Token -Title "14. Older page"
Assert-ApiValue "14a. Continues with Plan 1" @($older.data.items)[0].content "Plan 1"
$null = Invoke-Api -Method POST -Path "/api/v1/rooms/$roomId/messages" -Token $chris.Token -Body @{ content = "Let me in" } -Expect 403 -ExpectCode "ROOM_NOT_MEMBER" -Title "15. Non-members cannot send"
$null = Invoke-Api -Method GET -Path "/api/v1/rooms/$roomId/messages" -Token $chris.Token -Expect 403 -ExpectCode "ROOM_NOT_MEMBER" -Title "16. Non-members cannot read"
$null = Invoke-Api -Method POST -Path "/api/v1/rooms/$roomId/messages" -Token $alex.Token -Body @{ content = "   " } -Expect 400 -ExpectCode "INVALID_INPUT" -Title "17. Blank message"

Write-Step "Canceled room"
$null = Invoke-Api -Method DELETE -Path "/api/v1/rooms/$roomId" -Token $alex.Token -Title "18. Alex cancels the hangout"
$update = Receive-SocketEvent $boraSocket "ROOM_UPDATED"
Assert-ApiValue "18a. Bora is told to refresh the room" $update.roomId $roomId
$null = Invoke-Api -Method POST -Path "/api/v1/rooms/$roomId/messages" -Token $bora.Token -Body @{ content = "Still on?" } -Expect 409 -ExpectCode "CHAT_ROOM_READ_ONLY" -Title "19. Canceled chats are read-only"
$last = Invoke-Api -Method GET -Path "/api/v1/rooms/$roomId/messages?size=1" -Token $bora.Token -Title "20. History still readable"
Assert-ApiValue "20a. Ends with the cancel line" @($last.data.items)[0].systemEvent "ROOM_CANCELED"

Close-ChatSocket $boraSocket
Show-ApiSummary
