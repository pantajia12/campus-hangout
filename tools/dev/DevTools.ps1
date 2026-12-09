# Shared helpers for the scripts in tools/dev. Each script loads it with:
#     . "$PSScriptRoot\DevTools.ps1"
# Works on any Windows PC: the project folder, JDK and Docker are found automatically.

# Account API paths in one place (they move to /api/v1 soon; then only this block changes).
$script:AccountPaths = @{
    Signup          = "/api/v1/auth/signup"
    Login           = "/api/v1/auth/login"
    Me              = "/api/v1/users/me"
    Profile         = "/api/v1/users/me/profile"
    Languages       = "/api/v1/languages"
    Interests       = "/api/v1/interests"
    StudentId       = "/api/v1/student-verifications"
    StudentIdStatus = "/api/v1/student-verifications/me"
}

# Sign-up body: the server requires the terms, privacy and age (14 or older) agreements.
function New-SignupBody([string]$Email, [string]$Password) {
    return @{ email = $Email; password = $Password; termsAgreed = $true; privacyAgreed = $true; ageConfirmed = $true }
}

# A tiny valid PNG used as a test "student ID" (no image library needed).
$script:TestPngBase64 = "iVBORw0KGgoAAAANSUhEUgAAADAAAAAeCAIAAADlxgqWAAAAMklEQVR42u3OMQ0AAAgDsPlXgwh0oAUTHBxNKqCpnlciJCQkJCQkJCQkJCQkJCQkdGkBIKUOBPcwkrQAAAAASUVORK5CYII="

# ---------------------------------------------------------------- console output

function Initialize-DevConsole {
    try { [Console]::OutputEncoding = [System.Text.Encoding]::UTF8 } catch { }
    # Progress bars of some cmdlets overwrite the top of the console; hide them.
    $global:ProgressPreference = "SilentlyContinue"
}

function Write-Step([string]$Text) {
    Write-Host ""
    Write-Host "==> $Text" -ForegroundColor Cyan
}

function Write-Ok([string]$Text) { Write-Host "    $Text" -ForegroundColor Green }

function Write-Info([string]$Text) { Write-Host "    $Text" }

function Stop-Dev([string]$Text) {
    Write-Host ""
    Write-Host "FAILED: $Text" -ForegroundColor Red
    Write-Host "Copy everything in this window and send it to the team." -ForegroundColor Red
    exit 1
}

# ---------------------------------------------------------------- project, JDK, Docker

function Get-RepoRoot {
    $root = (Resolve-Path (Join-Path $PSScriptRoot "..\..")).Path
    if (-not (Test-Path (Join-Path $root "server\gradlew.bat"))) {
        Stop-Dev "Could not find the project next to this script (looked in $root)."
    }
    return $root
}

function Write-ProjectInfo([string]$RepoRoot) {
    Write-Step "Project"
    Write-Info "Folder: $RepoRoot"
    $branch = git -C $RepoRoot rev-parse --abbrev-ref HEAD 2>$null
    $commit = git -C $RepoRoot log --oneline -1 2>$null
    Write-Info "Branch: $branch"
    Write-Info "Commit: $commit"
}

function Get-JavaMajorVersion([string]$JavaHome) {
    if (-not $JavaHome) { return $null }
    $java = Join-Path $JavaHome "bin\java.exe"
    if (-not (Test-Path $java)) { return $null }

    $release = Join-Path $JavaHome "release"
    if (Test-Path $release) {
        $match = Select-String -Path $release -Pattern '^JAVA_VERSION="([^"]+)"' | Select-Object -First 1
        if ($match) {
            $first = ($match.Matches[0].Groups[1].Value -split '[._+-]')[0]
            $major = 0
            if ([int]::TryParse($first, [ref]$major)) { return $major }
        }
    }
    $output = (& $java -version 2>&1 | Out-String)
    if ($output -match 'version "(\d+)') { return [int]$Matches[1] }
    return $null
}

function Find-Jdk21 {
    $candidates = New-Object System.Collections.Generic.List[string]
    foreach ($explicit in @($env:CAMPUS_JAVA_HOME, $env:JAVA_HOME)) {
        if ($explicit) { $candidates.Add($explicit.TrimEnd('\')) }
    }

    $vendorFolders = @(
        "$env:ProgramFiles\Eclipse Adoptium",
        "$env:ProgramFiles\Java",
        "$env:ProgramFiles\Microsoft",
        "$env:ProgramFiles\Zulu",
        "$env:ProgramFiles\Amazon Corretto",
        "$env:ProgramFiles\BellSoft",
        "$env:ProgramFiles\OpenJDK",
        "$env:ProgramFiles\Semeru",
        "$env:LOCALAPPDATA\Programs\Eclipse Adoptium",
        "$env:USERPROFILE\.jdks",
        # Portable JDKs from tools\dev\android-sdk.ps1 and tools\loadtest\run-loadtest.ps1 (no installer)
        "$env:LOCALAPPDATA\CampusHangout\jdk21",
        "$env:LOCALAPPDATA\CampusHangout\loadtest\tools\jdk21"
    )
    foreach ($folder in $vendorFolders) {
        if (Test-Path $folder) {
            Get-ChildItem -Path $folder -Directory -ErrorAction SilentlyContinue |
                Sort-Object Name -Descending |
                ForEach-Object { $candidates.Add($_.FullName) }
        }
    }

    # Android Studio ships its own JDK ("jbr"); recent versions are JDK 21.
    $candidates.Add("$env:ProgramFiles\Android\Android Studio\jbr")
    $candidates.Add("$env:LOCALAPPDATA\Programs\Android Studio\jbr")

    $onPath = Get-Command java.exe -ErrorAction SilentlyContinue
    if ($onPath) { $candidates.Add((Split-Path (Split-Path $onPath.Source -Parent) -Parent)) }

    foreach ($candidate in $candidates) {
        if ((Get-JavaMajorVersion $candidate) -eq 21) { return $candidate }
    }
    return $null
}

function Use-Jdk21 {
    Write-Step "JDK 21"
    $jdk = Find-Jdk21
    if (-not $jdk) {
        Stop-Dev ("JDK 21 was not found. Install 'Eclipse Temurin 21 (LTS)' from https://adoptium.net and run this script again. " +
            "If JDK 21 is installed in an unusual folder, set the environment variable CAMPUS_JAVA_HOME to that folder.")
    }
    $env:JAVA_HOME = $jdk
    $env:Path = "$jdk\bin;$env:Path"
    Write-Ok "Using $jdk"
}

function Start-DockerIfNeeded {
    Write-Step "Docker"
    if (-not (Get-Command docker -ErrorAction SilentlyContinue)) {
        Stop-Dev "Docker is not installed. Install Docker Desktop: https://www.docker.com/products/docker-desktop"
    }
    docker info *> $null
    if ($LASTEXITCODE -eq 0) { Write-Ok "Docker is running"; return }

    $desktop = @(
        "$env:ProgramFiles\Docker\Docker\Docker Desktop.exe",
        "$env:LOCALAPPDATA\Docker\Docker Desktop.exe",
        "$env:LOCALAPPDATA\Programs\Docker\Docker\Docker Desktop.exe"
    ) | Where-Object { Test-Path $_ } | Select-Object -First 1
    if (-not $desktop) {
        Stop-Dev "Docker Desktop is not running. Start it from the Start menu, wait for 'Engine running', then run this script again."
    }

    Write-Info "Starting Docker Desktop (up to 3 minutes)..."
    Start-Process -FilePath $desktop
    for ($i = 0; $i -lt 90; $i++) {
        Start-Sleep -Seconds 2
        docker info *> $null
        if ($LASTEXITCODE -eq 0) { Write-Ok "Docker is running"; return }
    }
    Stop-Dev "Docker Desktop did not become ready within 3 minutes. Check its window for messages (WSL update, terms)."
}

# Starts PostgreSQL and Redis from infra/docker-compose.yml and returns the PostgreSQL port.
function Start-LocalDatabase([string]$RepoRoot) {
    Write-Step "Database (PostgreSQL, Redis)"
    Push-Location (Join-Path $RepoRoot "infra")
    try {
        if (-not (Test-Path ".env")) {
            Copy-Item ".env.example" ".env"
            Write-Info "Created infra\.env from .env.example"
        }
        docker compose up -d --wait | Out-Host
        if ($LASTEXITCODE -ne 0) {
            docker compose ps | Out-Host
            docker compose logs --tail 40 postgres | Out-Host
            Stop-Dev "The database containers did not start."
        }

        $port = 5432
        $line = Select-String -Path ".env" -Pattern '^\s*POSTGRES_PORT\s*=\s*(\d+)' | Select-Object -First 1
        if ($line) { $port = [int]$line.Matches[0].Groups[1].Value }

        $open = Test-NetConnection -ComputerName 127.0.0.1 -Port $port -InformationLevel Quiet -WarningAction SilentlyContinue
        if (-not $open) { Stop-Dev "The database container runs, but port $port does not answer." }
        Write-Ok "PostgreSQL is ready on port $port"
        return $port
    } finally {
        Pop-Location
    }
}

function Get-LanAddresses {
    try {
        return @(Get-NetIPAddress -AddressFamily IPv4 -ErrorAction Stop |
            Where-Object {
                $_.IPAddress -notmatch '^(127\.|169\.254\.)' -and
                $_.InterfaceAlias -notmatch 'vEthernet|WSL|Docker|VirtualBox|VMware|Loopback' -and
                $_.AddressState -eq 'Preferred'
            } |
            Select-Object -ExpandProperty IPAddress)
    } catch {
        return @()
    }
}

# ---------------------------------------------------------------- HTTP test helpers

function Initialize-ApiClient([string]$BaseUrl) {
    Add-Type -AssemblyName System.Net.Http
    $script:ApiBase = $BaseUrl.TrimEnd('/')
    $script:ApiClient = New-Object System.Net.Http.HttpClient
    $script:ApiClient.Timeout = [TimeSpan]::FromSeconds(15)
    $script:ApiResults = New-Object System.Collections.Generic.List[object]
}

# Any HTTP answer (even 401) means the server is up.
function Wait-ForServer([int]$Seconds = 180) {
    Write-Step "Waiting for the server at $script:ApiBase (up to $Seconds seconds)"
    $deadline = (Get-Date).AddSeconds($Seconds)
    while ((Get-Date) -lt $deadline) {
        try {
            $null = $script:ApiClient.GetAsync("$script:ApiBase/api/v1/ping").GetAwaiter().GetResult()
            Write-Ok "Server is up"
            return
        } catch {
            Start-Sleep -Seconds 2
        }
    }
    Stop-Dev "The server did not answer within $Seconds seconds. Is tools\dev\server-run.ps1 running without errors?"
}

function Add-ApiResult([string]$Title, [string]$Expected, [string]$Actual) {
    $ok = $Expected -eq $Actual
    $script:ApiResults.Add([pscustomobject]@{ Step = $Title; Expected = $Expected; Actual = $Actual; Result = $(if ($ok) { "OK" } else { "FAIL" }) })
    return $ok
}

function Send-ApiRequest([System.Net.Http.HttpRequestMessage]$Request, [int]$Expect, [string]$ExpectCode, [string]$Title) {
    Write-Host ""
    $expected = if ($ExpectCode) { "$Expect $ExpectCode" } else { "$Expect" }
    Write-Host "== $Title (expect $expected)" -ForegroundColor Cyan
    try {
        $response = $script:ApiClient.SendAsync($Request).GetAwaiter().GetResult()
    } catch {
        Write-Host "No answer from the server." -ForegroundColor Red
        $null = Add-ApiResult $Title $expected "no answer"
        return $null
    }
    $status = [int]$response.StatusCode
    $text = [System.Text.Encoding]::UTF8.GetString($response.Content.ReadAsByteArrayAsync().GetAwaiter().GetResult())
    $json = $null
    if ($text) { try { $json = $text | ConvertFrom-Json } catch { } }

    $actual = "$status"
    if ($ExpectCode) {
        $code = if ($json -and $json.error) { $json.error.code } else { "" }
        $actual = "$status $code"
    }
    $ok = Add-ApiResult $Title $expected $actual
    Write-Host "HTTP $actual" -ForegroundColor $(if ($ok) { "Green" } else { "Red" })
    if ($text) { Write-Host $text }
    return $json
}

function Invoke-Api {
    param(
        [string]$Method,
        [string]$Path,
        $Body = $null,
        [string]$Token = $null,
        [int]$Expect = 200,
        [string]$ExpectCode = $null,
        [string]$Title
    )
    $request = New-Object System.Net.Http.HttpRequestMessage -ArgumentList (New-Object System.Net.Http.HttpMethod -ArgumentList $Method), ($script:ApiBase + $Path)
    if ($Token) {
        $request.Headers.Authorization = New-Object System.Net.Http.Headers.AuthenticationHeaderValue -ArgumentList "Bearer", $Token
    }
    if ($null -ne $Body) {
        $json = if ($Body -is [string]) { $Body } else { $Body | ConvertTo-Json -Depth 6 -Compress }
        $request.Content = New-Object System.Net.Http.StringContent -ArgumentList $json, ([System.Text.Encoding]::UTF8), "application/json"
    }
    return Send-ApiRequest $request $Expect $ExpectCode $Title
}

function Send-ApiFile {
    param([string]$Path, [string]$FilePath, [string]$ContentType, [string]$Token, [int]$Expect = 201, [string]$ExpectCode = $null, [string]$Title)
    $request = New-Object System.Net.Http.HttpRequestMessage -ArgumentList ([System.Net.Http.HttpMethod]::Post), ($script:ApiBase + $Path)
    if ($Token) {
        $request.Headers.Authorization = New-Object System.Net.Http.Headers.AuthenticationHeaderValue -ArgumentList "Bearer", $Token
    }
    $form = New-Object System.Net.Http.MultipartFormDataContent
    $bytes = [System.IO.File]::ReadAllBytes($FilePath)
    $part = New-Object System.Net.Http.ByteArrayContent -ArgumentList (, $bytes)
    $part.Headers.ContentType = [System.Net.Http.Headers.MediaTypeHeaderValue]::Parse($ContentType)
    $form.Add($part, "file", [System.IO.Path]::GetFileName($FilePath))
    $request.Content = $form
    return Send-ApiRequest $request $Expect $ExpectCode $Title
}

# Records a check on a value from a response (e.g. myStatus == MEMBER).
function Assert-ApiValue([string]$Title, $Actual, $Expected) {
    $ok = Add-ApiResult $Title "$Expected" "$Actual"
    Write-Host ""
    Write-Host "== $Title : $Actual" -ForegroundColor $(if ($ok) { "Green" } else { "Red" })
}

function New-TestImage {
    $path = Join-Path ([System.IO.Path]::GetTempPath()) "campus-hangout-test-id.png"
    [System.IO.File]::WriteAllBytes($path, [Convert]::FromBase64String($script:TestPngBase64))
    return $path
}

function New-TestEmail {
    return "test-" + [guid]::NewGuid().ToString("N").Substring(0, 12) + "@cau.ac.kr"
}

# Signs up, logs in, creates a profile and submits a student ID.
# Locally the student ID is approved automatically (student-verification.auto-approve=true).
function New-ApprovedTestUser([string]$Name, [string]$ImagePath) {
    $email = New-TestEmail
    $password = "password123"
    $paths = $script:AccountPaths
    $null = Invoke-Api -Method POST -Path $paths.Signup -Body (New-SignupBody $email $password) -Expect 201 -Title "Setup: sign up $Name"
    $login = Invoke-Api -Method POST -Path $paths.Login -Body @{ email = $email; password = $password } -Expect 200 -Title "Setup: log in $Name"
    if (-not $login -or -not $login.data.accessToken) { Stop-Dev "Could not log in the test user $Name." }
    $token = $login.data.accessToken
    $null = Invoke-Api -Method POST -Path $paths.Profile -Token $token -Expect 201 -Title "Setup: profile of $Name" `
        -Body @{ name = $Name; nationality = "KR"; major = "Software"; languageIds = @(1, 2) }
    $null = Send-ApiFile -Path $paths.StudentId -FilePath $ImagePath -ContentType "image/png" -Token $token -Expect 201 -Title "Setup: student ID of $Name"
    $me = Invoke-Api -Method GET -Path $paths.Me -Token $token -Expect 200 -Title "Setup: who is $Name"
    return [pscustomobject]@{ Name = $Name; Email = $email; Token = $token; UserId = $me.data.userId }
}

# ---------------------------------------------------------------- WebSocket helpers (api-test-chat, api-test-knocks)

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

function Show-ApiSummary {
    Write-Host ""
    Write-Host "==================== Summary ====================" -ForegroundColor Cyan
    $script:ApiResults | Format-Table -AutoSize | Out-String -Width 220 | Write-Host
    $failed = @($script:ApiResults | Where-Object { $_.Result -eq "FAIL" }).Count
    if ($failed -eq 0) {
        Write-Host "All $($script:ApiResults.Count) checks passed." -ForegroundColor Green
        exit 0
    }
    Write-Host "$failed check(s) failed. Copy everything in this window and send it to the team." -ForegroundColor Red
    exit 1
}
