<#
.SYNOPSIS
    Load test of the Campus Hangout server on this PC (not the cloud), from a fresh Windows install to a report.
.DESCRIPTION
    Checks first, then acts, and is safe to run again. Nothing is installed system-wide and no administrator
    rights are needed: the tools and the test database live in %LOCALAPPDATA%\CampusHangout\loadtest
    (delete that folder to remove everything).
      1. Tools: JDK 21 (an installed one, else Eclipse Temurin portable), PostgreSQL 17 portable and k6,
         each checked with its SHA-256 after download.
      2. The server jar is built from this folder (server\gradlew.bat bootJar).
      3. A separate test database on 127.0.0.1:55432 and the server on 127.0.0.1:18080 with the production
         settings (prod profile, 8 database connections, student IDs approved right away). Nothing listens
         outside this PC, so Windows does not ask about the firewall.
      4. Scenarios at several sizes (k6 scripts in this folder):
           browse  N people use the main screens at the same time (1 to 2 seconds between screens)
           chat    N people in group chats of 30, everyone sends; time until a message reaches every phone
           signup  N people sign up at the same moment (the QR code on the screen)
         Mode "vm": the server and the database get 2 CPU cores, a 320 MB heap and the database limits of
         the Azure VM (Standard_B2ats_v2, infra/deploy/compose.yml). Mode "pc": no limits.
      5. Report: Documents\CampusHangout-loadtest\<time>\report.html (also report.md, results.json, console.txt
         and one k6 page per run).
.PARAMETER Mode
    vm, pc or both (default). vm runs first.
.PARAMETER Quick
    About 5 minutes per mode instead of 10: fewer sizes, 30 seconds each.
.PARAMETER BrowseUsers
    Sizes for browse, for example "10,50,100,200,300".
.PARAMETER ChatUsers
    Sizes for chat (rooms of 30), for example "30,90,150".
.PARAMETER SignupUsers
    Sizes for signup, for example "30,60".
.PARAMETER Duration
    Seconds per browse and chat run (default 45, Quick 30).
.PARAMETER Reset
    Delete the test database and its files first (the tools stay).
.PARAMETER SkipBuild
    Use the jar from the last build.
.PARAMETER KeepRunning
    Leave the test server and database running afterwards (stop them with -Stop).
.PARAMETER Stop
    Only stop a test server and database left running, then exit.
.EXAMPLE
    powershell -ExecutionPolicy Bypass -File tools\loadtest\run-loadtest.ps1
.EXAMPLE
    powershell -ExecutionPolicy Bypass -File tools\loadtest\run-loadtest.ps1 -Quick -Mode vm
#>
param(
    [ValidateSet("vm", "pc", "both")]
    [string]$Mode = "both",
    [switch]$Quick,
    [string]$BrowseUsers = "",
    [string]$ChatUsers = "",
    [string]$SignupUsers = "",
    [int]$Duration = 0,
    [switch]$Reset,
    [switch]$SkipBuild,
    [switch]$KeepRunning,
    [switch]$Stop,
    [string]$OutDir = ""
)

$ErrorActionPreference = "Stop"
. (Join-Path $PSScriptRoot "..\dev\DevTools.ps1")
Initialize-DevConsole
[Net.ServicePointManager]::SecurityProtocol = [Net.SecurityProtocolType]::Tls12

$RepoRoot = (Resolve-Path (Join-Path $PSScriptRoot "..\..")).Path
$Kit = Join-Path $env:LOCALAPPDATA "CampusHangout\loadtest"
$ToolsDir = Join-Path $Kit "tools"
$CacheDir = Join-Path $Kit "downloads"
$DbDir = Join-Path $Kit "db"
$RunDir = Join-Path $Kit "run"
$LogDir = Join-Path $Kit "logs"
$DbPort = 55432
$ServerPort = 18080
$BaseUrl = "http://127.0.0.1:$ServerPort"
$Marker = "-Dcampushangout.loadtest=true"

# Pinned tool versions. k6's SHA-256 is from its release checksums; PostgreSQL's comes from EDB's .sha256 file;
# the JDK's from the Adoptium API.
$K6Version = "2.4.0"
$K6Url = "https://github.com/grafana/k6/releases/download/v$K6Version/k6-v$K6Version-windows-amd64.zip"
$K6Sha256 = "aaa90b3afc336faf90172c7addf45c4f41305f6f188e3d564f79466e80ac68e3"
$PgZip = "postgresql-17.12-3-windows-x64-binaries.zip"
$PgUrls = @("https://get.enterprisedb.com/postgresql/$PgZip", "https://sbp.enterprisedb.com/getfile.jsp?fileid=1260782")
$PgShaUrl = "https://get.enterprisedb.com/postgresql/$PgZip.sha256"
$JdkAssetsUrl = "https://api.adoptium.net/v3/assets/latest/21/hotspot?architecture=x64&image_type=jdk&os=windows&vendor=eclipse"
$JdkFallbackUrl = "https://api.adoptium.net/v3/binary/latest/21/ga/windows/x64/jdk/hotspot/normal/eclipse"

# The Azure VM (infra/deploy/compose.yml), for the "vm" mode.
$VmJavaOptions = @("-Xmx320m", "-Xss512k", "-XX:MaxMetaspaceSize=160m", "-XX:+UseSerialGC", "-XX:+ExitOnOutOfMemoryError", "-XX:ActiveProcessorCount=2")
$VmPgOptions = "-c shared_buffers=64MB -c max_connections=30 -c work_mem=4MB"
$VmCores = 2

# ---------------------------------------------------------------- small helpers

function New-Folder([string]$Path) {
    if (-not (Test-Path -LiteralPath $Path)) { $null = New-Item -ItemType Directory -Path $Path -Force }
    return $Path
}

function Get-Sha256([string]$Path) {
    return (Get-FileHash -LiteralPath $Path -Algorithm SHA256).Hash.ToLowerInvariant()
}

function Get-RemoteFile([string[]]$Urls, [string]$Target, [string]$Sha256, [string]$Name) {
    if ((Test-Path -LiteralPath $Target) -and $Sha256 -and ((Get-Sha256 $Target) -eq $Sha256.ToLowerInvariant())) {
        Write-Ok "$Name : already downloaded"
        return
    }
    $part = "$Target.part"
    $lastError = ""
    foreach ($url in $Urls) {
        Write-Info "Downloading $Name ($url)..."
        try {
            Invoke-WebRequest -Uri $url -OutFile $part -UseBasicParsing -TimeoutSec 900
            if ($Sha256) {
                $actual = Get-Sha256 $part
                if ($actual -ne $Sha256.ToLowerInvariant()) {
                    Remove-Item -LiteralPath $part -Force
                    Stop-Dev "$Name : the download is not the expected file (SHA-256 $actual, expected $Sha256). Try again later."
                }
            }
            Move-Item -LiteralPath $part -Destination $Target -Force
            Write-Ok "$Name : $([math]::Round((Get-Item -LiteralPath $Target).Length / 1MB)) MB$(if ($Sha256) { ', SHA-256 checked' })"
            return
        } catch {
            $lastError = $_.Exception.Message
            Write-Info "  did not work: $lastError"
        }
    }
    Stop-Dev "Could not download $Name ($lastError). Check the internet connection (a school network may block it) and run this again."
}

function Expand-Zip([string]$Zip, [string]$Destination, [string[]]$Exclude) {
    New-Folder $Destination | Out-Null
    $tar = Join-Path $env:WINDIR "System32\tar.exe"
    if (Test-Path $tar) {
        $tarArgs = @("-xf", $Zip, "-C", $Destination)
        foreach ($pattern in $Exclude) { $tarArgs += @("--exclude", $pattern) }
        & $tar @tarArgs
        if ($LASTEXITCODE -eq 0) { return }
        Write-Info "tar could not unpack it; trying Expand-Archive (slower)."
    }
    Expand-Archive -LiteralPath $Zip -DestinationPath $Destination -Force
}

function Test-PortFree([int]$Port) {
    try {
        $listeners = [System.Net.NetworkInformation.IPGlobalProperties]::GetIPGlobalProperties().GetActiveTcpListeners()
        return -not ($listeners | Where-Object { $_.Port -eq $Port })
    } catch {
        return $true
    }
}

# Runs a program and returns its output as text. Programs that write to stderr (java -version, Gradle)
# must not stop this script, so errors are not fatal here; the exit code is in $LASTEXITCODE.
function Get-NativeOutput([string]$Exe, [string[]]$Arguments) {
    $previous = $ErrorActionPreference
    $ErrorActionPreference = "Continue"
    try {
        return (& $Exe @Arguments 2>&1 | ForEach-Object { "$_" } | Out-String).Trim()
    } finally {
        $ErrorActionPreference = $previous
    }
}

function Get-Number($Value) {
    if ($null -eq $Value) { return $null }
    return [double]$Value
}

function Format-Number($Value, [int]$Digits = 0) {
    if ($null -eq $Value) { return "-" }
    return ([double]$Value).ToString("N$Digits", [Globalization.CultureInfo]::InvariantCulture)
}

function Get-Levels([string]$Given, [int[]]$Full, [int[]]$Short) {
    if ($Given) {
        return @($Given -split '[,\s]+' | Where-Object { $_ } | ForEach-Object { [int]$_ } | Where-Object { $_ -gt 0 })
    }
    if ($Quick) { return $Short }
    return $Full
}

# ---------------------------------------------------------------- tools

function Initialize-Jdk {
    Write-Step "JDK 21"
    $portable = Get-ChildItem -Path (Join-Path $ToolsDir "jdk21") -Directory -ErrorAction SilentlyContinue | Select-Object -First 1
    if ($portable -and (Get-JavaMajorVersion $portable.FullName) -eq 21) {
        Write-Ok "Portable JDK: $($portable.FullName)"
        return $portable.FullName
    }
    $installed = Find-Jdk21
    if ($installed) {
        Write-Ok "Installed JDK: $installed"
        return $installed
    }
    Write-Info "No JDK 21 on this PC: getting Eclipse Temurin 21 (portable, about 200 MB, no installer)."
    New-Folder $CacheDir | Out-Null
    $url = $JdkFallbackUrl
    $sha = ""
    $name = "temurin-21-jdk.zip"
    try {
        $assets = Invoke-RestMethod -Uri $JdkAssetsUrl -UseBasicParsing -TimeoutSec 60
        $package = @($assets)[0].binary.package
        if ($package -and $package.link -and $package.checksum) {
            $url = $package.link
            $sha = $package.checksum
            $name = $package.name
        }
    } catch {
        Write-Info "The Adoptium API did not list the file ($($_.Exception.Message)); downloading without a checksum."
    }
    $zip = Join-Path $CacheDir $name
    Get-RemoteFile @($url) $zip $sha "JDK 21"
    $target = Join-Path $ToolsDir "jdk21"
    if (Test-Path $target) { Remove-Item -LiteralPath $target -Recurse -Force }
    Expand-Zip $zip $target @()
    $jdk = Get-ChildItem -Path $target -Directory | Select-Object -First 1
    if (-not $jdk -or (Get-JavaMajorVersion $jdk.FullName) -ne 21) { Stop-Dev "The JDK zip did not contain JDK 21 ($target)." }
    Write-Ok "Portable JDK: $($jdk.FullName)"
    return $jdk.FullName
}

function Test-PgRuns([string]$PgBin) {
    $previous = $ErrorActionPreference
    $ErrorActionPreference = "Continue"
    try {
        $out = & (Join-Path $PgBin "pg_ctl.exe") --version 2>&1 | Out-String
        return ($LASTEXITCODE -eq 0 -and $out -match "PostgreSQL")
    } catch {
        return $false
    } finally {
        $ErrorActionPreference = $previous
    }
}

function Initialize-Postgres {
    Write-Step "PostgreSQL 17 (portable)"
    $pgBin = Join-Path $ToolsDir "pgsql\bin"
    if (-not (Test-Path (Join-Path $pgBin "pg_ctl.exe"))) {
        New-Folder $CacheDir | Out-Null
        $zip = Join-Path $CacheDir $PgZip
        $expected = ""
        try {
            $shaText = (Invoke-WebRequest -Uri $PgShaUrl -UseBasicParsing -TimeoutSec 60).Content
            if ($shaText -is [byte[]]) { $shaText = [System.Text.Encoding]::ASCII.GetString($shaText) }
            if ($shaText -match '([0-9a-fA-F]{64})') { $expected = $Matches[1] }
        } catch {
            Write-Info "EDB's checksum file did not answer ($($_.Exception.Message))."
        }
        if (-not $expected) { Write-Info "Downloading without a checksum." }
        Get-RemoteFile $PgUrls $zip $expected "PostgreSQL $PgZip"
        Write-Info "Unpacking (pgAdmin and the manuals are left out)..."
        Expand-Zip $zip $ToolsDir @("pgsql/pgAdmin 4/*", "pgsql/doc/*", "pgsql/StackBuilder/*", "pgsql/symbols/*")
        if (-not (Test-Path (Join-Path $pgBin "pg_ctl.exe"))) { Stop-Dev "The PostgreSQL zip did not contain pgsql\bin\pg_ctl.exe." }
    }
    # The EDB binaries need the Microsoft Visual C++ runtime, which a fresh Windows may not have. Without it
    # Windows would show an error box, so look for the files before starting anything.
    $runtime = @("vcruntime140.dll", "vcruntime140_1.dll", "msvcp140.dll") | Where-Object {
        -not (Test-Path (Join-Path $env:WINDIR "System32\$_")) -and -not (Test-Path (Join-Path $pgBin $_))
    }
    if ($runtime -or -not (Test-PgRuns $pgBin)) {
        Write-Info "PostgreSQL cannot start on this PC yet: the Microsoft Visual C++ 2015-2022 runtime is missing ($($runtime -join ', '))."
        $answer = Read-Host "    Install it now from Microsoft (aka.ms/vs/17/release/vc_redist.x64.exe, asks for administrator rights)? [y/N]"
        if ($answer -notmatch '^(y|yes)$') { Stop-Dev "PostgreSQL needs the Visual C++ runtime. Install it and run this again." }
        $redist = Join-Path $CacheDir "vc_redist.x64.exe"
        Get-RemoteFile @("https://aka.ms/vs/17/release/vc_redist.x64.exe") $redist "" "Visual C++ runtime"
        $proc = Start-Process -FilePath $redist -ArgumentList "/install /quiet /norestart" -Verb RunAs -Wait -PassThru
        if ($proc.ExitCode -ne 0 -and $proc.ExitCode -ne 3010 -and $proc.ExitCode -ne 1638) {
            Stop-Dev "The Visual C++ runtime installer ended with code $($proc.ExitCode)."
        }
        if (-not (Test-PgRuns $pgBin)) { Stop-Dev "PostgreSQL still does not start. Restart Windows once and run this again." }
    }
    Write-Ok ((Get-NativeOutput (Join-Path $pgBin "pg_ctl.exe") @("--version")) + " ($pgBin)")
    return $pgBin
}

function Initialize-K6 {
    Write-Step "k6 $K6Version"
    $k6 = Join-Path $ToolsDir "k6\k6.exe"
    if (Test-Path $k6) {
        $version = Get-NativeOutput $k6 @("version")
        if ($version -match [regex]::Escape("v$K6Version")) { Write-Ok "$($version.Trim())"; return $k6 }
    }
    New-Folder $CacheDir | Out-Null
    $zip = Join-Path $CacheDir "k6-v$K6Version-windows-amd64.zip"
    Get-RemoteFile @($K6Url) $zip $K6Sha256 "k6 $K6Version"
    $unpacked = Join-Path $ToolsDir "k6-unpacked"
    if (Test-Path $unpacked) { Remove-Item -LiteralPath $unpacked -Recurse -Force }
    Expand-Zip $zip $unpacked @()
    $exe = Get-ChildItem -Path $unpacked -Filter "k6.exe" -Recurse | Select-Object -First 1
    if (-not $exe) { Stop-Dev "k6.exe was not in the zip." }
    New-Folder (Join-Path $ToolsDir "k6") | Out-Null
    Copy-Item -LiteralPath $exe.FullName -Destination $k6 -Force
    Remove-Item -LiteralPath $unpacked -Recurse -Force
    Write-Ok (Get-NativeOutput $k6 @("version"))
    return $k6
}

function Build-ServerJar([string]$JavaHome) {
    Write-Step "Server jar"
    $server = Join-Path $RepoRoot "server"
    $libs = Join-Path $server "build\libs"
    $jar = Get-ChildItem -Path $libs -Filter "*.jar" -ErrorAction SilentlyContinue |
        Where-Object { $_.Name -notmatch "-plain" } | Sort-Object LastWriteTime -Descending | Select-Object -First 1
    if ($jar) {
        $newest = Get-ChildItem -Path (Join-Path $server "src\main"), (Join-Path $server "build.gradle.kts") -Recurse -File |
            Sort-Object LastWriteTime -Descending | Select-Object -First 1
        if ($SkipBuild -or ($newest -and $newest.LastWriteTime -lt $jar.LastWriteTime)) {
            Write-Ok "Up to date: $($jar.FullName)"
            return $jar.FullName
        }
    } elseif ($SkipBuild) {
        Stop-Dev "-SkipBuild was given but there is no jar in $libs."
    }
    Write-Info "Building with Gradle (the first time it downloads Gradle and the libraries: a few minutes)..."
    $env:JAVA_HOME = $JavaHome
    Push-Location $server
    $previous = $ErrorActionPreference
    $ErrorActionPreference = "Continue"
    try {
        & .\gradlew.bat bootJar --no-daemon -q 2>&1 | ForEach-Object { "      $_" } | Out-Host
        $code = $LASTEXITCODE
    } finally {
        $ErrorActionPreference = $previous
        Pop-Location
    }
    if ($code -ne 0) { Stop-Dev "The server build failed. The lines above say why." }
    $jar = Get-ChildItem -Path $libs -Filter "*.jar" | Where-Object { $_.Name -notmatch "-plain" } |
        Sort-Object LastWriteTime -Descending | Select-Object -First 1
    if (-not $jar) { Stop-Dev "No jar in $libs after the build." }
    Write-Ok "$($jar.Name) ($([math]::Round($jar.Length / 1MB, 1)) MB)"
    return $jar.FullName
}

# ---------------------------------------------------------------- database and server

function Stop-TestServer {
    $procs = @(Get-CimInstance Win32_Process -Filter "Name='java.exe'" -ErrorAction SilentlyContinue |
        Where-Object { $_.CommandLine -and $_.CommandLine.Contains($Marker) })
    foreach ($p in $procs) {
        Write-Info "Stopping the test server (process $($p.ProcessId))"
        Stop-Process -Id $p.ProcessId -Force -ErrorAction SilentlyContinue
    }
    if ($procs.Count -gt 0) { Start-Sleep -Seconds 2 }
}

function Stop-TestDatabase([string]$PgBin) {
    if (-not (Test-Path (Join-Path $DbDir "postmaster.pid"))) { return }
    if (-not $PgBin) { $PgBin = Join-Path $ToolsDir "pgsql\bin" }
    if (-not (Test-Path (Join-Path $PgBin "pg_ctl.exe"))) { return }
    Write-Info "Stopping the test database"
    $previous = $ErrorActionPreference
    $ErrorActionPreference = "Continue"
    & (Join-Path $PgBin "pg_ctl.exe") stop -D $DbDir -m fast -w -t 60 2>&1 | Out-Null
    $ErrorActionPreference = $previous
}

function Initialize-Database([string]$PgBin) {
    Write-Step "Test database ($DbDir)"
    $pwFile = Join-Path $Kit "db-password.txt"
    if (-not (Test-Path (Join-Path $DbDir "PG_VERSION"))) {
        if (Test-Path $DbDir) { Remove-Item -LiteralPath $DbDir -Recurse -Force }
        $password = -join ((48..57) + (97..122) | Get-Random -Count 32 | ForEach-Object { [char]$_ })
        [System.IO.File]::WriteAllText($pwFile, $password)
        $previous = $ErrorActionPreference
        $ErrorActionPreference = "Continue"
        & (Join-Path $PgBin "initdb.exe") -D $DbDir -U campushangout "--pwfile=$pwFile" -A scram-sha-256 -E UTF8 --no-locale 2>&1 |
            Out-File -FilePath (Join-Path $LogDir "initdb.log") -Encoding utf8
        $code = $LASTEXITCODE
        $ErrorActionPreference = $previous
        if ($code -ne 0) { Stop-Dev "initdb failed. See $(Join-Path $LogDir 'initdb.log')." }
        Write-Ok "Created (user campushangout, random password in $pwFile)"
        $script:NewDatabase = $true
    } else {
        Write-Ok "Exists"
        $script:NewDatabase = $false
    }
    return ([System.IO.File]::ReadAllText($pwFile)).Trim()
}

function Set-OwnAffinity([long]$Mask) {
    [System.Diagnostics.Process]::GetCurrentProcess().ProcessorAffinity = [IntPtr]$Mask
}

function Start-TestDatabase([string]$PgBin, [string]$Password, [string]$Mode, [long]$ServerMask, [long]$AllMask) {
    if (-not (Test-PortFree $DbPort)) { Stop-Dev "Port $DbPort is in use by another program. Close it, or run with -Stop if an earlier test is still running." }
    $options = "-p $DbPort -c listen_addresses=127.0.0.1"
    if ($Mode -eq "vm") { $options = "$options $VmPgOptions" }
    $log = Join-Path $LogDir "postgres-$Mode.log"
    # A database killed with its window leaves postmaster.pid behind; with nothing of ours running it is stale.
    $pidFile = Join-Path $DbDir "postmaster.pid"
    $ours = @(Get-Process postgres -ErrorAction SilentlyContinue | Where-Object { $_.Path -and $_.Path.StartsWith($ToolsDir) })
    if ((Test-Path $pidFile) -and $ours.Count -eq 0) {
        Remove-Item -LiteralPath $pidFile -Force -ErrorAction SilentlyContinue
        Write-Info "Removed a stale postmaster.pid from an earlier run"
    }
    Write-Info "Starting the database (up to 90 s)..."
    # pg_ctl must not be started with its output piped or redirected: the database it leaves running inherits
    # those handles and PowerShell would wait for them forever (2026-12-09a hung here). Start-Process without
    # redirection uses ShellExecute, which passes no handles; pg_ctl gets its own hidden console.
    # Child processes take the parent's CPU cores: start pg_ctl (and so the database) on the server's cores.
    if ($Mode -eq "vm") { Set-OwnAffinity $ServerMask }
    try {
        $argLine = 'start -D "{0}" -l "{1}" -w -t 90 -o "{2}"' -f $DbDir, $log, $options
        $pgCtl = Start-Process -FilePath (Join-Path $PgBin "pg_ctl.exe") -ArgumentList $argLine -WindowStyle Hidden -PassThru
        $null = $pgCtl.Handle
    } finally {
        Set-OwnAffinity $AllMask
    }
    if (-not $pgCtl.WaitForExit(150000)) {
        try { $pgCtl.Kill() } catch { }
        Stop-Dev "pg_ctl did not finish in 150 s. See $log."
    }
    if ($pgCtl.ExitCode -ne 0 -or -not (Test-Path $pidFile)) {
        Get-Content -LiteralPath $log -Tail 20 -ErrorAction SilentlyContinue | ForEach-Object { "      $_" } | Out-Host
        Stop-Dev "The test database did not start (pg_ctl exit code $($pgCtl.ExitCode)). The lines above are the end of $log."
    }
    if ($Mode -eq "vm") {
        Get-Process postgres -ErrorAction SilentlyContinue | Where-Object { $_.Path -and $_.Path.StartsWith($ToolsDir) } |
            ForEach-Object { try { $_.ProcessorAffinity = [IntPtr]$ServerMask } catch { } }
    }
    # The server's database: checked every time, not only after initdb (a run stopped here before left none).
    $env:PGPASSWORD = $Password
    try {
        $psql = Join-Path $PgBin "psql.exe"
        $query = @("-w", "-h", "127.0.0.1", "-p", "$DbPort", "-U", "campushangout", "-d", "postgres", "-tAc", "SELECT 1 FROM pg_database WHERE datname = 'campushangout'")
        $found = Get-NativeOutput $psql $query
        if ($found -notmatch '(?m)^\s*1\s*$') {
            Write-Info "Creating the database campushangout"
            $out = Get-NativeOutput (Join-Path $PgBin "createdb.exe") @("-w", "-h", "127.0.0.1", "-p", "$DbPort", "-U", "campushangout", "campushangout")
            $found = Get-NativeOutput $psql $query
            if ($found -notmatch '(?m)^\s*1\s*$') { Stop-Dev "Could not create the database campushangout: $out $found" }
        }
    } finally {
        Remove-Item Env:PGPASSWORD -ErrorAction SilentlyContinue
    }
    $script:NewDatabase = $false
    Write-Ok "Database on 127.0.0.1:$DbPort$(if ($Mode -eq 'vm') { ' (2 cores, VM limits)' })"
}

function Get-JwtSecret {
    $file = Join-Path $Kit "jwt-secret.txt"
    if (-not (Test-Path $file)) {
        $bytes = New-Object byte[] 48
        [System.Security.Cryptography.RandomNumberGenerator]::Create().GetBytes($bytes)
        [System.IO.File]::WriteAllText($file, (($bytes | ForEach-Object { $_.ToString("x2") }) -join ""))
    }
    return ([System.IO.File]::ReadAllText($file)).Trim()
}

function Start-TestServer([string]$JavaHome, [string]$Jar, [string]$Password, [string]$Mode, [long]$ServerMask, [long]$AllMask) {
    if (-not (Test-PortFree $ServerPort)) { Stop-Dev "Port $ServerPort is in use by another program. Close it, or run with -Stop." }
    New-Folder $RunDir | Out-Null
    $javaArgs = @($Marker)
    if ($Mode -eq "vm") { $javaArgs += $VmJavaOptions }
    $javaArgs += @("-jar", "`"$Jar`"", "--server.port=$ServerPort", "--server.address=127.0.0.1")
    $settings = @{
        SPRING_PROFILES_ACTIVE = "prod"
        DB_URL = "jdbc:postgresql://127.0.0.1:$DbPort/campushangout"
        DB_USERNAME = "campushangout"
        DB_PASSWORD = $Password
        JWT_SECRET = (Get-JwtSecret)
        STUDENT_VERIFICATION_AUTO_APPROVE = "true"
        STUDENT_ID_STORAGE = (Join-Path $RunDir "uploads\student-ids")
        PROFILE_PHOTO_STORAGE = (Join-Path $RunDir "uploads\profile-photos")
        FIREBASE_CREDENTIALS = ""
        JAVA_TOOL_OPTIONS = ""
    }
    # Start-Process passes this window's environment to the server (an empty value removes the variable).
    foreach ($key in $settings.Keys) { [Environment]::SetEnvironmentVariable($key, $settings[$key], "Process") }
    if ($Mode -eq "vm") { Set-OwnAffinity $ServerMask }
    try {
        $out = Join-Path $LogDir "server-$Mode.log"
        $err = Join-Path $LogDir "server-$Mode.err.log"
        $proc = Start-Process -FilePath (Join-Path $JavaHome "bin\java.exe") -ArgumentList $javaArgs -WorkingDirectory $RunDir `
            -RedirectStandardOutput $out -RedirectStandardError $err -WindowStyle Hidden -PassThru
    } finally {
        Set-OwnAffinity $AllMask
        foreach ($key in $settings.Keys) { [Environment]::SetEnvironmentVariable($key, $null, "Process") }
    }
    if ($Mode -eq "vm") { try { $proc.ProcessorAffinity = [IntPtr]$ServerMask } catch { } }
    Write-Info "Starting the server (process $($proc.Id)); Flyway prepares the database on the first start..."
    $deadline = (Get-Date).AddMinutes(4)
    while ($true) {
        if ($proc.HasExited) {
            Get-Content -LiteralPath $out -Tail 30 -ErrorAction SilentlyContinue | Out-Host
            Stop-Dev "The server stopped while starting. The lines above (and $out) say why."
        }
        try {
            $ping = Invoke-WebRequest -Uri "$BaseUrl/api/v1/ping" -UseBasicParsing -TimeoutSec 3
            if ([int]$ping.StatusCode -eq 200) { break }
        } catch { }
        if ((Get-Date) -gt $deadline) {
            Get-Content -LiteralPath $out -Tail 30 -ErrorAction SilentlyContinue | Out-Host
            Stop-Dev "The server did not answer in 4 minutes. See $out."
        }
        Start-Sleep -Seconds 2
    }
    Write-Ok "Server on $BaseUrl$(if ($Mode -eq 'vm') { ' (2 cores, heap 320 MB, like the VM)' })"
    return $proc
}

# ---------------------------------------------------------------- measuring

function Start-Monitor([int]$JavaPid, [string]$Csv) {
    return Start-Job -ArgumentList $JavaPid, $ToolsDir, $Csv -ScriptBlock {
        param($JavaPid, $ToolsDir, $Csv)
        Set-Content -Path $Csv -Value "time,javaCpu,javaMb,pgCpu,pgMb,systemPct"
        while ($true) {
            $now = (Get-Date).ToUniversalTime().ToString("o")
            $javaCpu = 0.0; $javaMb = 0.0; $pgCpu = 0.0; $pgMb = 0.0; $sys = ""
            $java = Get-Process -Id $JavaPid -ErrorAction SilentlyContinue
            if ($java) { $javaCpu = $java.TotalProcessorTime.TotalSeconds; $javaMb = $java.WorkingSet64 / 1MB }
            foreach ($p in @(Get-Process postgres -ErrorAction SilentlyContinue)) {
                try {
                    if ($p.Path -and $p.Path.StartsWith($ToolsDir)) { $pgCpu += $p.TotalProcessorTime.TotalSeconds; $pgMb += $p.WorkingSet64 / 1MB }
                } catch { }
            }
            try { $sys = (Get-CimInstance Win32_PerfFormattedData_PerfOS_Processor -Filter "Name='_Total'").PercentProcessorTime } catch { }
            $line = "{0},{1:F3},{2:F1},{3:F3},{4:F1},{5}" -f $now, $javaCpu, $javaMb, $pgCpu, $pgMb, $sys
            Add-Content -Path $Csv -Value $line
            Start-Sleep -Seconds 2
        }
    }
}

# CPU (in cores) and memory of the server and the database between two moments.
function Get-Usage([string]$Csv, [datetime]$From, [datetime]$To) {
    $rows = @()
    try { $rows = @(Import-Csv -Path $Csv) } catch { }
    $from = $From.ToUniversalTime(); $to = $To.ToUniversalTime()
    $inside = @($rows | Where-Object { $t = [datetime]::Parse($_.time).ToUniversalTime(); $t -ge $from -and $t -le $to })
    $result = [ordered]@{ serverCoresAvg = $null; serverCoresMax = $null; javaMbMax = $null; pgCoresAvg = $null; systemPctAvg = $null; systemPctMax = $null }
    if ($inside.Count -lt 2) { return $result }
    $javaCores = @(); $pgCores = @(); $sys = @()
    for ($i = 1; $i -lt $inside.Count; $i++) {
        $a = $inside[$i - 1]; $b = $inside[$i]
        $seconds = ([datetime]::Parse($b.time) - [datetime]::Parse($a.time)).TotalSeconds
        if ($seconds -le 0) { continue }
        # 0.0, not 0: [math]::Max(0, x) would pick the integer overload and round x.
        $javaCores += [math]::Max(0.0, ([double]$b.javaCpu - [double]$a.javaCpu) / $seconds)
        $pgCores += [math]::Max(0.0, ([double]$b.pgCpu - [double]$a.pgCpu) / $seconds)
        if ($b.systemPct -ne "") { $sys += [double]$b.systemPct }
    }
    $both = @(); for ($i = 0; $i -lt $javaCores.Count; $i++) { $both += $javaCores[$i] + $pgCores[$i] }
    if ($both.Count -gt 0) {
        $result.serverCoresAvg = ($both | Measure-Object -Average).Average
        $result.serverCoresMax = ($both | Measure-Object -Maximum).Maximum
        $result.pgCoresAvg = ($pgCores | Measure-Object -Average).Average
    }
    $result.javaMbMax = ($inside | ForEach-Object { [double]$_.javaMb } | Measure-Object -Maximum).Maximum
    if ($sys.Count -gt 0) {
        $result.systemPctAvg = ($sys | Measure-Object -Average).Average
        $result.systemPctMax = ($sys | Measure-Object -Maximum).Maximum
    }
    return $result
}

function Invoke-K6([string]$K6, [string]$Script, [hashtable]$Values, [string]$Summary, [string]$Dashboard, [long]$Mask, [long]$AllMask) {
    $k6Args = @("run", "-q")
    foreach ($key in $Values.Keys) { $k6Args += @("-e", "$key=$($Values[$key])") }
    if ($Summary) { $k6Args += @("-e", "SUMMARY=$Summary") }
    $k6Args += (Join-Path $PSScriptRoot $Script)
    if ($Dashboard) {
        # The k6 page is saved as a file; while running it listens only on this PC (no firewall question).
        $env:K6_WEB_DASHBOARD = "true"; $env:K6_WEB_DASHBOARD_HOST = "127.0.0.1"
        $env:K6_WEB_DASHBOARD_OPEN = "false"; $env:K6_WEB_DASHBOARD_EXPORT = $Dashboard
    }
    $env:K6_NO_USAGE_REPORT = "true"
    if ($Mask -ne $AllMask) { Set-OwnAffinity $Mask }
    $previous = $ErrorActionPreference
    $ErrorActionPreference = "Continue"
    try {
        & $K6 @k6Args 2>&1 | ForEach-Object { "      $_" } | Out-Host
        $code = $LASTEXITCODE
    } finally {
        $ErrorActionPreference = $previous
        Set-OwnAffinity $AllMask
        foreach ($name in @("K6_WEB_DASHBOARD", "K6_WEB_DASHBOARD_HOST", "K6_WEB_DASHBOARD_OPEN", "K6_WEB_DASHBOARD_EXPORT")) {
            Remove-Item -Path "Env:$name" -ErrorAction SilentlyContinue
        }
    }
    return $code
}

function Read-K6Summary([string]$Path) {
    if (-not (Test-Path -LiteralPath $Path)) { return $null }
    return [System.IO.File]::ReadAllText($Path) | ConvertFrom-Json
}

function Get-Stat($Summary, [string]$Metric, [string]$Stat) {
    if (-not $Summary) { return $null }
    $m = $Summary.metrics.PSObject.Properties[$Metric]
    if (-not $m) { return $null }
    $v = $m.Value.values.PSObject.Properties[$Stat]
    if (-not $v) { return $null }
    return [double]$v.Value
}

function Get-RunSeconds($Summary, [int]$Fallback) {
    $ms = $null
    if ($Summary -and $Summary.state) { $ms = $Summary.state.testRunDurationMs }
    if ($ms) { return [math]::Max(1.0, [double]$ms / 1000) }
    return $Fallback
}

# ---------------------------------------------------------------- report

function Get-Verdict([string]$Scenario, $Row) {
    switch ($Scenario) {
        "browse" {
            if ($null -eq $Row.p95) { return "실패" }
            if ($Row.errorPct -ge 1) { return "오류 많음" }
            if ($Row.p95 -lt 300) { return "쾌적" }
            if ($Row.p95 -lt 1000) { return "양호" }
            return "느림"
        }
        "chat" {
            if ($null -eq $Row.deliveryP95) { return "실패" }
            if ($Row.deliveredPct -lt 99 -or $Row.postFailedPct -ge 1 -or $Row.wsFailedPct -ge 1) { return "유실/실패 있음" }
            if ($Row.deliveryP95 -lt 500) { return "쾌적" }
            if ($Row.deliveryP95 -lt 1000) { return "양호" }
            return "느림"
        }
        "signup" {
            if ($null -eq $Row.flowP95) { return "실패" }
            if ($Row.okPct -lt 99) { return "실패 있음" }
            if ($Row.flowP95 -lt 5000) { return "쾌적" }
            if ($Row.flowP95 -lt 10000) { return "양호" }
            return "느림"
        }
    }
    return "-"
}

function Test-Good([string]$Verdict) { return $Verdict -eq "쾌적" -or $Verdict -eq "양호" }

function Get-Capacity($Rows, [string]$Scenario, [string]$Mode) {
    $mine = @($Rows | Where-Object { $_.scenario -eq $Scenario -and $_.profile -eq $Mode } | Sort-Object users)
    if ($mine.Count -eq 0) { return $null }
    $best = $null
    foreach ($row in $mine) { if (Test-Good $row.verdict) { $best = $row } else { break } }
    return [pscustomobject]@{ best = $best; tested = $mine[-1].users; all = $mine }
}

function ConvertTo-Html([string]$Text) { return [System.Net.WebUtility]::HtmlEncode($Text) }

function New-Chart([string]$Title, [string]$Unit, $Rows, [string]$Scenario, [string]$Field) {
    $mine = @($Rows | Where-Object { $_.scenario -eq $Scenario -and $null -ne $_.$Field })
    if ($mine.Count -eq 0) { return "" }
    $xs = @($mine | ForEach-Object { [int]$_.users } | Sort-Object -Unique)
    $max = ($mine | ForEach-Object { [double]$_.$Field } | Measure-Object -Maximum).Maximum
    if ($max -le 0) { $max = 1 }
    $step = [math]::Pow(10, [math]::Floor([math]::Log10($max)))
    $top = [math]::Ceiling($max * 1.1 / $step) * $step
    $w = 560; $h = 300; $left = 64; $right = 20; $topPad = 44; $bottom = 46
    $plotW = $w - $left - $right; $plotH = $h - $topPad - $bottom
    function X([int]$i) { if ($xs.Count -eq 1) { return $left + $plotW / 2 } return $left + $plotW * $i / ($xs.Count - 1) }
    function Y([double]$v) { return $topPad + $plotH * (1 - $v / $top) }
    $sb = New-Object System.Text.StringBuilder
    [void]$sb.Append("<svg viewBox='0 0 $w $h' class='chart' role='img' aria-label='$(ConvertTo-Html $Title)'>")
    [void]$sb.Append("<text x='$left' y='22' class='ct'>$(ConvertTo-Html $Title)</text>")
    for ($g = 0; $g -le 4; $g++) {
        $v = $top * $g / 4; $y = [math]::Round((Y $v), 1)
        [void]$sb.Append("<line x1='$left' x2='$($w - $right)' y1='$y' y2='$y' class='grid'/>")
        [void]$sb.Append("<text x='$($left - 8)' y='$($y + 4)' class='ax' text-anchor='end'>$(Format-Number $v)</text>")
    }
    for ($i = 0; $i -lt $xs.Count; $i++) {
        [void]$sb.Append("<text x='$([math]::Round((X $i), 1))' y='$($h - $bottom + 18)' class='ax' text-anchor='middle'>$($xs[$i])</text>")
    }
    [void]$sb.Append("<text x='$($left + $plotW / 2)' y='$($h - 8)' class='ax' text-anchor='middle'>동시 사용자 (명)</text>")
    [void]$sb.Append("<text x='14' y='$($topPad + $plotH / 2)' class='ax' text-anchor='middle' transform='rotate(-90 14 $($topPad + $plotH / 2))'>$(ConvertTo-Html $Unit)</text>")
    $colors = @{ vm = "#D72638"; pc = "#2155A4" }
    $names = @{ vm = "VM 사양 (2코어)"; pc = "이 PC 전체" }
    $legendX = $left
    foreach ($mode in @("vm", "pc")) {
        $points = @($mine | Where-Object { $_.profile -eq $mode } | Sort-Object users)
        if ($points.Count -eq 0) { continue }
        $coords = @($points | ForEach-Object { "{0},{1}" -f [math]::Round((X ([array]::IndexOf($xs, [int]$_.users))), 1), [math]::Round((Y ([double]$_.$Field)), 1) })
        [void]$sb.Append("<polyline points='$($coords -join ' ')' fill='none' stroke='$($colors[$mode])' stroke-width='2.5'/>")
        foreach ($p in $points) {
            $cx = [math]::Round((X ([array]::IndexOf($xs, [int]$p.users))), 1); $cy = [math]::Round((Y ([double]$p.$Field)), 1)
            [void]$sb.Append("<circle cx='$cx' cy='$cy' r='4' fill='$($colors[$mode])'/>")
            [void]$sb.Append("<text x='$cx' y='$($cy - 9)' class='val' text-anchor='middle' fill='$($colors[$mode])'>$(Format-Number ([double]$p.$Field))</text>")
        }
        [void]$sb.Append("<rect x='$($legendX + 300)' y='12' width='12' height='12' fill='$($colors[$mode])'/><text x='$($legendX + 316)' y='22' class='ax'>$($names[$mode])</text>")
        $legendX += 110
    }
    [void]$sb.Append("</svg>")
    return $sb.ToString()
}

function Get-PcInfo {
    $info = [ordered]@{ cpu = ""; logicalCores = [Environment]::ProcessorCount; ramGb = $null; os = "" }
    try { $info.cpu = (@(Get-CimInstance Win32_Processor)[0].Name).Trim() } catch { }
    try {
        $os = Get-CimInstance Win32_OperatingSystem
        $info.ramGb = [math]::Round($os.TotalVisibleMemorySize / 1MB, 1)
        $info.os = "$($os.Caption) $($os.Version)"
    } catch { }
    return $info
}

function Write-Report([string]$Folder, $Info, $Rows) {
    $script:tableOpen = $false
    $md = New-Object System.Collections.Generic.List[string]
    $profileNames = @{ vm = "VM 사양 (서버와 DB에 2코어, 힙 320 MB, DB 연결 30개)"; pc = "이 PC 전체 (제한 없음)" }
    $md.Add("# Campus Hangout 로컬 부하 테스트 결과")
    $md.Add("")
    $md.Add("- 실행: $($Info.startedAt) ~ $($Info.finishedAt) (약 $($Info.minutes)분)")
    $md.Add("- PC: $($Info.pc.cpu), 논리 코어 $($Info.pc.logicalCores)개, RAM $($Info.pc.ramGb) GB, $($Info.pc.os)")
    $md.Add("- 서버: $($Info.commit), prod 설정 (DB 연결 풀 8개), PostgreSQL $($Info.postgres), $($Info.java), k6 $($Info.k6)")
    $md.Add("- 대상: http://127.0.0.1:$ServerPort (이 PC 안에서만, 클라우드 아님)")
    $md.Add("")
    $md.Add("## 한눈에 보기")
    foreach ($mode in $Info.profiles) {
        $md.Add("")
        $md.Add("**$($profileNames[$mode])**")
        $browse = Get-Capacity $Rows "browse" $mode
        $chat = Get-Capacity $Rows "chat" $mode
        $signup = Get-Capacity $Rows "signup" $mode
        if ($browse) {
            if ($browse.best) { $md.Add("- 화면 이동: 동시 사용자 $($browse.best.users)명까지 응답 p95 $(Format-Number $browse.best.p95) ms, 오류 $(Format-Number $browse.best.errorPct 2) % (시험한 최대 $($browse.tested)명)") }
            else { $md.Add("- 화면 이동: 가장 작은 규모부터 기준(오류 1% 미만, p95 1초 미만)을 넘지 못했어요") }
        }
        if ($chat) {
            if ($chat.best) { $md.Add("- 채팅: $($chat.best.users)명이 동시에 대화해도 메시지가 p95 $(Format-Number $chat.best.deliveryP95) ms 안에 모두에게 도착, 전달률 $(Format-Number $chat.best.deliveredPct 1) % (시험한 최대 $($chat.tested)명)") }
            else { $md.Add("- 채팅: 가장 작은 규모부터 기준(전달률 99% 이상, p95 1초 미만)을 넘지 못했어요") }
        }
        if ($signup) {
            if ($signup.best) { $md.Add("- 동시 가입 (QR): $($signup.best.users)명이 한꺼번에 가입해도 전원 성공, 95 %가 $(Format-Number ($signup.best.flowP95 / 1000) 1)초 안에 완료 (시험한 최대 $($signup.tested)명)") }
            else { $md.Add("- 동시 가입 (QR): 가장 작은 규모부터 기준(전원 성공, p95 10초 미만)을 넘지 못했어요") }
        }
    }
    $md.Add("")
    $md.Add("판정 기준: 화면 이동 p95 300 ms 미만 쾌적, 1초 미만 양호. 채팅 전달 p95 500 ms 미만 쾌적, 1초 미만 양호. 가입 전체 흐름 p95 5초 미만 쾌적, 10초 미만 양호. 오류나 유실이 1% 이상이면 해당 표시.")

    $md.Add("")
    $md.Add("## 1. 화면 이동 (browse)")
    $md.Add("사용자마다 홈, 모임 상세, 채팅 목록, 친구 추천, 내 정보를 1~2초 간격으로 계속 엽니다.")
    $md.Add("")
    $md.Add("| 설정 | 동시 사용자 | 요청/초 | 오류 | p50 (ms) | p95 (ms) | p99 (ms) | 서버+DB CPU 평균/최대 (코어) | 서버 메모리 최대 | 판정 |")
    $md.Add("|---|---:|---:|---:|---:|---:|---:|---:|---:|---|")
    foreach ($r in @($Rows | Where-Object { $_.scenario -eq "browse" })) {
        $md.Add("| $($r.profile) | $($r.users) | $(Format-Number $r.rps 1) | $(Format-Number $r.errorPct 2) % | $(Format-Number $r.p50) | $(Format-Number $r.p95) | $(Format-Number $r.p99) | $(Format-Number $r.serverCoresAvg 2) / $(Format-Number $r.serverCoresMax 2) | $(Format-Number $r.javaMbMax) MB | $($r.verdict) |")
    }
    $last = @($Rows | Where-Object { $_.scenario -eq "browse" } | Sort-Object users | Select-Object -Last 1)
    if ($last.Count -gt 0 -and $last[0].screens) {
        $md.Add("")
        $md.Add("화면별 p95 (가장 큰 규모, $($last[0].profile) $($last[0].users)명): " +
            (($last[0].screens.GetEnumerator() | ForEach-Object { "$($_.Key) $(Format-Number $_.Value) ms" }) -join ", "))
    }

    $md.Add("")
    $md.Add("## 2. 실시간 채팅 (chat)")
    $md.Add("30명씩 모임 채팅방에 들어가 WebSocket을 연 채로, 각자 5~15초마다 메시지를 보냅니다. 보낸 순간부터 방의 모든 사람(보낸 사람 포함) 화면에 도착하기까지의 시간입니다. 처음 5초는 모두 접속하는 시간이고, 전달률은 그 뒤에 보낸 메시지 기준이에요 (접속이 5초보다 늦은 사람은 그 전 메시지를 못 받아 전달률이 낮아집니다).")
    $md.Add("")
    $md.Add("| 설정 | 사용자 (방) | 접속 p95 (ms) | 보낸 메시지 | 도착한 사본 / 예상 | 전달률 | 전달 p50 (ms) | 전달 p95 (ms) | 전달 p99 (ms) | 전송 API p95 (ms) | 서버+DB CPU 평균 (코어) | 판정 |")
    $md.Add("|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---|")
    foreach ($r in @($Rows | Where-Object { $_.scenario -eq "chat" })) {
        $md.Add("| $($r.profile) | $($r.users) ($($r.rooms)) | $(Format-Number $r.wsConnectP95) | $(Format-Number $r.sent) | $(Format-Number $r.received) / $(Format-Number $r.expected) | $(Format-Number $r.deliveredPct 1) % | $(Format-Number $r.deliveryP50) | $(Format-Number $r.deliveryP95) | $(Format-Number $r.deliveryP99) | $(Format-Number $r.postP95) | $(Format-Number $r.serverCoresAvg 2) | $($r.verdict) |")
    }

    $md.Add("")
    $md.Add("## 3. 동시 가입 (signup, 발표 화면의 QR)")
    $md.Add("모두 같은 순간에 가입, 로그인, 프로필 작성, 학생증 사진 제출, 홈 열기를 합니다. 비밀번호 암호화(BCrypt) 때문에 서버에서 가장 CPU를 많이 쓰는 흐름입니다.")
    $md.Add("")
    $md.Add("| 설정 | 동시 가입 | 성공 | 전체 흐름 p50 (s) | p95 (s) | 가장 느린 사람 (s) | 가입 p95 (ms) | 로그인 p95 (ms) | 서버+DB CPU 최대 (코어) | 판정 |")
    $md.Add("|---|---:|---:|---:|---:|---:|---:|---:|---:|---|")
    foreach ($r in @($Rows | Where-Object { $_.scenario -eq "signup" })) {
        $md.Add("| $($r.profile) | $($r.users) | $(Format-Number $r.okPct 1) % | $(Format-Number ($r.flowP50 / 1000) 2) | $(Format-Number ($r.flowP95 / 1000) 2) | $(Format-Number ($r.flowMax / 1000) 2) | $(Format-Number $r.signupP95) | $(Format-Number $r.loginP95) | $(Format-Number $r.serverCoresMax 2) | $($r.verdict) |")
    }

    $md.Add("")
    $md.Add("## 읽을 때 주의")
    $md.Add("- 이 PC 안에서 잰 값이라 인터넷 왕복 시간, HTTPS(Caddy), 휴대폰 네트워크는 빠져 있어요. 실제 휴대폰에서는 보통 수십~수백 ms가 더해집니다.")
    $md.Add("- VM 사양 설정은 클라우드 VM(Standard_B2ats_v2: 2 vCPU, 1 GB)의 Java와 DB 설정을 그대로 쓰고 CPU를 2코어로 묶은 근사치예요. 이 PC의 코어가 VM보다 빠르면 결과가 조금 좋게 나오고, B 시리즈 VM은 CPU 크레딧을 다 쓰면 기본 성능으로 느려집니다.")
    $md.Add("- k6(부하를 만드는 프로그램)도 같은 PC에서 돌아요. VM 설정에서는 서버와 다른 코어를 쓰게 나눴습니다.")
    $md.Add("- 각 실행의 자세한 그래프는 k6 폴더의 HTML 파일, 원본 숫자는 raw 폴더와 results.json에 있어요.")
    $mdText = ($md -join "`r`n") + "`r`n"
    [System.IO.File]::WriteAllText((Join-Path $Folder "report.md"), $mdText, (New-Object System.Text.UTF8Encoding $true))

    # HTML: the same tables plus charts, for the slides.
    $html = New-Object System.Text.StringBuilder
    [void]$html.Append(@"
<!DOCTYPE html><html lang="ko"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width, initial-scale=1">
<title>Campus Hangout 로컬 부하 테스트</title>
<style>
body{font-family:-apple-system,"Segoe UI","Malgun Gothic","Noto Sans KR",sans-serif;margin:0;background:#F5F5F5;color:#191919;line-height:1.55}
.wrap{max-width:1100px;margin:0 auto;padding:24px}
h1{color:#01459C;margin:0 0 8px} h2{margin:32px 0 8px;color:#01459C} .meta{color:#5E5E5E;font-size:14px}
.card{background:#fff;border:1px solid #E3E6EC;border-radius:14px;padding:16px 20px;margin:12px 0}
.tw{overflow-x:auto;margin:8px 0}
table{border-collapse:collapse;width:100%;background:#fff;font-size:14px} th,td{border-bottom:1px solid #E3E6EC;padding:7px 8px;text-align:right;white-space:nowrap} th:first-child,td:first-child{text-align:left}
th{background:#EEF2F8;font-weight:700} td.v{text-align:left;font-weight:700}
.good{color:#1B7F3B} .ok{color:#2155A4} .bad{color:#D72638}
.charts{display:grid;grid-template-columns:repeat(auto-fit,minmax(480px,1fr));gap:12px}
.chart{width:100%;background:#fff;border:1px solid #E3E6EC;border-radius:14px}
.chart .ct{font-size:15px;font-weight:700;fill:#191919} .chart .ax{font-size:12px;fill:#5E5E5E} .chart .val{font-size:11px;font-weight:700}
.chart .grid{stroke:#E3E6EC;stroke-width:1}
ul{margin:6px 0} li{margin:3px 0}
</style></head><body><div class="wrap">
"@)
    $inMd = $false
    foreach ($line in $md) {
        if ($line.StartsWith("# ")) { [void]$html.Append("<h1>$(ConvertTo-Html $line.Substring(2))</h1>"); continue }
        if ($line.StartsWith("## ")) {
            if ($inMd) { [void]$html.Append("</ul>"); $inMd = $false }
            $title = $line.Substring(3)
            [void]$html.Append("<h2>$(ConvertTo-Html $title)</h2>")
            if ($title -eq "한눈에 보기") {
                [void]$html.Append("<div class='charts'>")
                [void]$html.Append((New-Chart "화면 이동 응답 시간 p95" "ms" $Rows "browse" "p95"))
                [void]$html.Append((New-Chart "처리량 (요청/초)" "요청/초" $Rows "browse" "rps"))
                [void]$html.Append((New-Chart "채팅 전달 시간 p95" "ms" $Rows "chat" "deliveryP95"))
                [void]$html.Append((New-Chart "동시 가입 완료 시간 p95" "ms" $Rows "signup" "flowP95"))
                [void]$html.Append("</div>")
            }
            continue
        }
        if ($line.StartsWith("|")) {
            if ($line -match '^\|[-:|]+\|$') { continue }
            $cells = $line.Trim('|').Split('|') | ForEach-Object { $_.Trim() }
            if (-not $script:tableOpen) {
                [void]$html.Append("<div class='tw'><table><tr>" + (($cells | ForEach-Object { "<th>$(ConvertTo-Html $_)</th>" }) -join "") + "</tr>")
                $script:tableOpen = $true
            } else {
                $row = "<tr>"
                for ($c = 0; $c -lt $cells.Count; $c++) {
                    $text = ConvertTo-Html $cells[$c]
                    if ($c -eq $cells.Count - 1) {
                        $class = if ($cells[$c] -eq "쾌적") { "good" } elseif ($cells[$c] -eq "양호") { "ok" } else { "bad" }
                        $row += "<td class='v $class'>$text</td>"
                    } else { $row += "<td>$text</td>" }
                }
                [void]$html.Append("$row</tr>")
            }
            continue
        }
        if ($script:tableOpen) { [void]$html.Append("</table></div>"); $script:tableOpen = $false }
        if ($line.StartsWith("- ")) {
            if (-not $inMd) { [void]$html.Append("<ul>"); $inMd = $true }
            [void]$html.Append("<li>$(ConvertTo-Html $line.Substring(2))</li>")
            continue
        }
        if ($inMd) { [void]$html.Append("</ul>"); $inMd = $false }
        if ($line.StartsWith("**")) { [void]$html.Append("<p><b>$(ConvertTo-Html $line.Trim('*'))</b></p>"); continue }
        if ($line) { [void]$html.Append("<p class='meta'>$(ConvertTo-Html $line)</p>") }
    }
    if ($script:tableOpen) { [void]$html.Append("</table></div>"); $script:tableOpen = $false }
    if ($inMd) { [void]$html.Append("</ul>") }
    [void]$html.Append("</div></body></html>")
    [System.IO.File]::WriteAllText((Join-Path $Folder "report.html"), $html.ToString(), (New-Object System.Text.UTF8Encoding $true))

    $json = [ordered]@{ info = $Info; results = $Rows } | ConvertTo-Json -Depth 6
    [System.IO.File]::WriteAllText((Join-Path $Folder "results.json"), $json, (New-Object System.Text.UTF8Encoding $false))
}

# ---------------------------------------------------------------- one run of each kind

function Add-Common($Row, [string]$Mode, [string]$Scenario, [int]$Users, [int]$Code, [string]$Csv, [datetime]$From, [datetime]$To, [string]$Name) {
    $usage = Get-Usage $Csv $From $To
    $Row.profile = $Mode; $Row.scenario = $Scenario; $Row.users = $Users; $Row.k6ExitCode = $Code
    $Row.thresholdsPassed = ($Code -eq 0)
    foreach ($key in $usage.Keys) { $Row[$key] = $usage[$key] }
    $Row.dashboard = "k6\$Name.html"
    $Row.summary = "raw\$Name.json"
    return $Row
}

function Invoke-Browse([string]$K6, [string]$Mode, [int]$Users, [int]$Seconds, [string]$Tokens, [string]$Out, [string]$Csv, [long]$Mask, [long]$AllMask) {
    $name = "$Mode-browse-$Users"
    Write-Info "browse: $Users people, $Seconds s"
    $from = Get-Date
    $code = Invoke-K6 $K6 "browse.js" @{ BASE_URL = $BaseUrl; VUS = $Users; DURATION = $Seconds; TOKENS = $Tokens } `
        (Join-Path $Out "raw\$name.json") (Join-Path $Out "k6\$name.html") $Mask $AllMask
    $to = Get-Date
    $s = Read-K6Summary (Join-Path $Out "raw\$name.json")
    $count = Get-Stat $s "api_requests" "count"
    $row = [ordered]@{
        requests = $count
        rps = $(if ($null -ne $count) { $count / (Get-RunSeconds $s $Seconds) } else { $null })
        errorPct = $(if ($null -ne (Get-Stat $s "api_failed" "rate")) { 100 * (Get-Stat $s "api_failed" "rate") } else { $null })
        p50 = Get-Stat $s "api_ms" "med"; p95 = Get-Stat $s "api_ms" "p(95)"; p99 = Get-Stat $s "api_ms" "p(99)"; max = Get-Stat $s "api_ms" "max"
        screens = [ordered]@{}
    }
    foreach ($screen in @("rooms", "room", "chats", "recommendations", "me")) {
        $row.screens[$screen] = Get-Stat $s "api_ms{screen:$screen}" "p(95)"
    }
    $row = Add-Common $row $Mode "browse" $Users $code $Csv $from $to $name
    $row.verdict = Get-Verdict "browse" ([pscustomobject]$row)
    return [pscustomobject]$row
}

function Invoke-Chat([string]$K6, [string]$Mode, [int]$Users, [int]$Seconds, [string]$Tokens, [string]$Out, [string]$Csv, [long]$Mask, [long]$AllMask) {
    $name = "$Mode-chat-$Users"
    $rooms = [math]::Ceiling($Users / 30)
    Write-Info "chat: $Users people in $rooms room(s), $Seconds s"
    $from = Get-Date
    $code = Invoke-K6 $K6 "chat.js" @{ BASE_URL = $BaseUrl; VUS = $Users; ROOM_SIZE = 30; DURATION = $Seconds; TOKENS = $Tokens; RUN_ID = (Get-Date -Format "yyyyMMddHHmmss") } `
        (Join-Path $Out "raw\$name.json") (Join-Path $Out "k6\$name.html") $Mask $AllMask
    $to = Get-Date
    $s = Read-K6Summary (Join-Path $Out "raw\$name.json")
    $expected = Get-Stat $s "chat_expected" "count"
    $received = Get-Stat $s "chat_received" "count"
    $row = [ordered]@{
        rooms = $rooms
        sent = Get-Stat $s "chat_sent" "count"; expected = $expected; received = $received
        deliveredPct = $(if ($expected) { 100 * [double]$received / [double]$expected } else { $null })
        deliveryP50 = Get-Stat $s "chat_delivery_ms" "med"; deliveryP95 = Get-Stat $s "chat_delivery_ms" "p(95)"
        deliveryP99 = Get-Stat $s "chat_delivery_ms" "p(99)"; deliveryMax = Get-Stat $s "chat_delivery_ms" "max"
        postP95 = Get-Stat $s "chat_post_ms" "p(95)"
        postFailedPct = $(if ($null -ne (Get-Stat $s "chat_post_failed" "rate")) { 100 * (Get-Stat $s "chat_post_failed" "rate") } else { 0 })
        wsFailedPct = $(if ($null -ne (Get-Stat $s "ws_failed" "rate")) { 100 * (Get-Stat $s "ws_failed" "rate") } else { 0 })
        wsConnectP95 = Get-Stat $s "ws_connect_ms" "p(95)"
    }
    $row = Add-Common $row $Mode "chat" $Users $code $Csv $from $to $name
    $row.verdict = Get-Verdict "chat" ([pscustomobject]$row)
    return [pscustomobject]$row
}

function Invoke-Signup([string]$K6, [string]$Mode, [int]$Users, [string]$Out, [string]$Csv, [long]$Mask, [long]$AllMask) {
    $name = "$Mode-signup-$Users"
    Write-Info "signup: $Users people at the same moment"
    $from = Get-Date
    $code = Invoke-K6 $K6 "signup.js" @{ BASE_URL = $BaseUrl; VUS = $Users; RUN_ID = "$Mode$(Get-Date -Format 'MMddHHmmss')" } `
        (Join-Path $Out "raw\$name.json") (Join-Path $Out "k6\$name.html") $Mask $AllMask
    $to = Get-Date
    $s = Read-K6Summary (Join-Path $Out "raw\$name.json")
    $row = [ordered]@{
        okPct = $(if ($null -ne (Get-Stat $s "signup_ok" "rate")) { 100 * (Get-Stat $s "signup_ok" "rate") } else { $null })
        flowP50 = Get-Stat $s "signup_flow_ms" "med"; flowP95 = Get-Stat $s "signup_flow_ms" "p(95)"; flowMax = Get-Stat $s "signup_flow_ms" "max"
        signupP95 = Get-Stat $s "signup_step_ms{step:signup}" "p(95)"; loginP95 = Get-Stat $s "signup_step_ms{step:login}" "p(95)"
        studentIdP95 = Get-Stat $s "signup_step_ms{step:student_id}" "p(95)"
    }
    $row = Add-Common $row $Mode "signup" $Users $code $Csv $from $to $name
    $row.verdict = Get-Verdict "signup" ([pscustomobject]$row)
    return [pscustomobject]$row
}

# ---------------------------------------------------------------- main

if ($Stop) {
    Write-Step "Stopping a test server and database left running"
    Stop-TestServer
    Stop-TestDatabase ""
    Write-Ok "Done"
    exit 0
}

$browseLevels = Get-Levels $BrowseUsers @(10, 50, 100, 200, 300) @(10, 50, 150)
$chatLevels = Get-Levels $ChatUsers @(30, 90, 150) @(30, 90)
$signupLevels = Get-Levels $SignupUsers @(30, 60) @(30)
if ($Duration -le 0) { $Duration = $(if ($Quick) { 30 } else { 45 }) }
$modes = $(if ($Mode -eq "both") { @("vm", "pc") } else { @($Mode) })
$usersNeeded = [math]::Max((($browseLevels + $chatLevels) | Measure-Object -Maximum).Maximum, 30)

$started = Get-Date
if (-not $OutDir) {
    $OutDir = Join-Path ([Environment]::GetFolderPath("MyDocuments")) ("CampusHangout-loadtest\" + $started.ToString("yyyyMMdd-HHmmss"))
}
New-Folder $OutDir | Out-Null
New-Folder (Join-Path $OutDir "raw") | Out-Null
New-Folder (Join-Path $OutDir "k6") | Out-Null
foreach ($dir in @($Kit, $ToolsDir, $LogDir)) { New-Folder $dir | Out-Null }
try { Start-Transcript -Path (Join-Path $OutDir "console.txt") | Out-Null } catch { }

$perMode = ($browseLevels.Count + $chatLevels.Count) * ($Duration + 12) + $signupLevels.Count * 40 + 90
Write-Step "Campus Hangout local load test"
Write-Info "Project:  $RepoRoot"
Write-Info "Modes:    $($modes -join ', ')   browse $($browseLevels -join '/')   chat $($chatLevels -join '/')   signup $($signupLevels -join '/')   $Duration s each"
Write-Info ("Time:     about {0} minutes after the setup (the first setup downloads about 500 MB)" -f [math]::Ceiling($perMode * $modes.Count / 60))
Write-Info "Report:   $OutDir"
Write-Info "Tip: keep the PC plugged in and other programs closed; they change the numbers."

$free = (Get-PSDrive -Name ($env:LOCALAPPDATA.Substring(0, 1)) -ErrorAction SilentlyContinue).Free
if ($free -and $free -lt 3GB) { Stop-Dev "Less than 3 GB free on the drive of $env:LOCALAPPDATA. Free some space and run this again." }

$cores = [Environment]::ProcessorCount
$allMask = [long]([math]::Pow(2, [math]::Min($cores, 62)) - 1)
$serverMask = [long]3
$k6Mask = $(if ($cores -ge 4) { $allMask -bxor $serverMask } else { $allMask })
if ($cores -lt 4) { Write-Info "Only $cores logical cores: k6 shares the server's cores in the vm mode, so its numbers are pessimistic." }

Stop-TestServer
Stop-TestDatabase ""
if ($Reset) {
    Write-Step "Reset"
    foreach ($dir in @($DbDir, $RunDir)) { if (Test-Path $dir) { Remove-Item -LiteralPath $dir -Recurse -Force; Write-Ok "Deleted $dir" } }
    Remove-Item -LiteralPath (Join-Path $Kit "db-password.txt") -ErrorAction SilentlyContinue
}

$javaHome = Initialize-Jdk
$pgBin = Initialize-Postgres
$k6 = Initialize-K6
$jar = Build-ServerJar $javaHome
$password = Initialize-Database $pgBin
New-Folder $RunDir | Out-Null
$tokens = Join-Path $RunDir "tokens.json"

$commit = ""
if (Get-Command git -ErrorAction SilentlyContinue) { $commit = Get-NativeOutput "git" @("-C", $RepoRoot, "log", "--oneline", "-1"); if ($LASTEXITCODE -ne 0) { $commit = "" } }
if (-not $commit) {
    $versionFile = Join-Path $RepoRoot "SOURCE_VERSION.txt"
    $commit = $(if (Test-Path $versionFile) { ([System.IO.File]::ReadAllText($versionFile)).Trim() } else { Split-Path $jar -Leaf })
}
$info = [ordered]@{
    startedAt = $started.ToString("yyyy-MM-dd HH:mm"); finishedAt = ""; minutes = 0
    pc = Get-PcInfo; commit = $commit; profiles = $modes; durationSeconds = $Duration
    java = ((Get-NativeOutput (Join-Path $javaHome "bin\java.exe") @("-version")) -split "`n")[0].Trim()
    postgres = (Get-NativeOutput (Join-Path $pgBin "postgres.exe") @("--version")) -replace '^postgres \(PostgreSQL\) ', ''
    k6 = $K6Version
}
$rows = New-Object System.Collections.Generic.List[object]

foreach ($mode in $modes) {
    Write-Step ("Mode {0}: {1}" -f $mode, $(if ($mode -eq "vm") { "server and database on 2 cores with the VM's limits" } else { "no limits" }))
    $csv = Join-Path $OutDir "raw\usage-$mode.csv"
    Start-TestDatabase $pgBin $password $mode $serverMask $allMask
    $server = $null
    $monitor = $null
    $mask = $(if ($mode -eq "vm") { $k6Mask } else { $allMask })
    try {
        $server = Start-TestServer $javaHome $jar $password $mode $serverMask $allMask
        $monitor = Start-Monitor $server.Id $csv

        Write-Step "Test accounts ($usersNeeded) and hangouts"
        $code = Invoke-K6 $k6 "seed.js" @{ BASE_URL = $BaseUrl; USERS = $usersNeeded; ROOMS = 40; TOKENS = $tokens } (Join-Path $OutDir "raw\$mode-seed.json") "" $mask $allMask
        if ($code -ne 0 -or -not (Test-Path $tokens)) { Stop-Dev "Preparing the test accounts failed (k6 exit code $code). The lines above say why." }

        Write-Step "Warm-up (15 s, not counted: the server compiles its hot code first)"
        $null = Invoke-K6 $k6 "browse.js" @{ BASE_URL = $BaseUrl; VUS = 10; DURATION = 15; TOKENS = $tokens } "" "" $mask $allMask

        Write-Step "Browse"
        foreach ($n in $browseLevels) {
            $rows.Add((Invoke-Browse $k6 $mode $n $Duration $tokens $OutDir $csv $mask $allMask)); Start-Sleep -Seconds 5
        }
        Write-Step "Chat"
        foreach ($n in $chatLevels) {
            $rows.Add((Invoke-Chat $k6 $mode $n $Duration $tokens $OutDir $csv $mask $allMask)); Start-Sleep -Seconds 5
        }
        Write-Step "Signup"
        foreach ($n in $signupLevels) {
            $rows.Add((Invoke-Signup $k6 $mode $n $OutDir $csv $mask $allMask)); Start-Sleep -Seconds 5
        }
    } finally {
        if ($monitor) { Stop-Job $monitor -ErrorAction SilentlyContinue; Remove-Job $monitor -Force -ErrorAction SilentlyContinue }
        if (-not ($KeepRunning -and $mode -eq $modes[-1])) {
            Stop-TestServer
            Stop-TestDatabase $pgBin
        }
    }
}

$finished = Get-Date
$info.finishedAt = $finished.ToString("yyyy-MM-dd HH:mm")
$info.minutes = [math]::Round(($finished - $started).TotalMinutes)
Write-Step "Report"
Write-Report $OutDir $info $rows
Write-Ok (Join-Path $OutDir "report.html")
Get-Content -LiteralPath (Join-Path $OutDir "report.md") -Encoding UTF8 | Select-Object -First 30 | ForEach-Object { Write-Host "    $_" }
if ($KeepRunning) { Write-Info "The test server is still running on $BaseUrl. Stop it with: tools\loadtest\run-loadtest.ps1 -Stop" }
try { Stop-Transcript | Out-Null } catch { }
try { Invoke-Item (Join-Path $OutDir "report.html") } catch { }
