<#
.SYNOPSIS
    Builds the APK people download (a signed release build that always uses the cloud server) and publishes it
    as the file of the GitHub release "demo-apk", where the demo page (website/, on Netlify) links.
.DESCRIPTION
    Checks first and is safe to run again.
      1. The cloud server (campus.releaseApiBaseUrl in android\gradle.properties) answers, and
         android\app\google-services.json is there for push notifications (-NoPush builds without them).
      2. The release signing key: %LOCALAPPDATA%\CampusHangout\signing (a PKCS12 key and signing.properties with
         its password). Created once, after asking; never in the repository. Keep a copy: without the same key,
         a new APK cannot update the installed app (people would have to remove it first).
      3. gradlew assembleRelease, signed with that key. Release builds have no server setting, no request
         logging and are not debuggable; the script checks the signature and that the APK is not debuggable.
      4. GitHub CLI: an installed gh, else a portable copy in %LOCALAPPDATA%\CampusHangout\tools\gh (checked against
         the checksums of its release). Signs in through the browser the first time.
      5. Asks before publishing, then creates the release "demo-apk" (a pre-release) or replaces its
         CampusHangout.apk, and downloads it again to compare the SHA-256.
    Run tools\dev\android-sdk.ps1 once before on a PC without Android Studio.
    Download link: https://github.com/<repo>/releases/download/demo-apk/CampusHangout.apk
.EXAMPLE
    powershell -ExecutionPolicy Bypass -File tools\dev\demo-apk-release.ps1
#>
param(
    [string]$Repo = "pantajia12/campus-hangout",
    [string]$Tag = "demo-apk",
    [string]$SigningDir = "",
    [switch]$NoPush,
    [switch]$SkipBuild
)

. "$PSScriptRoot\DevTools.ps1"
Initialize-DevConsole
[Net.ServicePointManager]::SecurityProtocol = [Net.SecurityProtocolType]::Tls12
$root = (Resolve-Path (Join-Path $PSScriptRoot "..\..")).Path
$android = Join-Path $root "android"
$asset = "CampusHangout.apk"
$downloadUrl = "https://github.com/$Repo/releases/download/$Tag/$asset"
$appId = "com.campushangout.android"
$keyAlias = "campus-hangout"
if (-not $SigningDir) { $SigningDir = Join-Path $env:LOCALAPPDATA "CampusHangout\signing" }
$keyFile = Join-Path $SigningDir "campus-hangout-release.p12"
$signingProps = Join-Path $SigningDir "signing.properties"

# Runs a program in this console and waits for that program only (not for what it leaves running, such as
# a browser). Nothing is piped, so prompts and progress bars work as in a normal window.
function Invoke-InConsole([string]$Exe, [string]$ArgLine, [string]$WorkingDirectory = "") {
    if ($WorkingDirectory) {
        $p = Start-Process -FilePath $Exe -ArgumentList $ArgLine -NoNewWindow -PassThru -WorkingDirectory $WorkingDirectory
    } else {
        $p = Start-Process -FilePath $Exe -ArgumentList $ArgLine -NoNewWindow -PassThru
    }
    $null = $p.Handle
    $p.WaitForExit()
    return $p.ExitCode
}

# A .bat file through cmd /s /c, with the whole command in one more pair of quotes so quoted paths survive.
function Invoke-Batch([string]$Bat, [string]$ArgText, [string]$WorkingDirectory = "") {
    return (Invoke-InConsole $env:ComSpec ('/s /c ""{0}" {1}"' -f $Bat, $ArgText) $WorkingDirectory)
}

# Output of a short tool (apksigner, aapt2) as text.
function Get-ToolOutput([string]$Exe, [string]$ArgLine) {
    $out = [System.IO.Path]::GetTempFileName()
    $err = [System.IO.Path]::GetTempFileName()
    try {
        $p = Start-Process -FilePath $Exe -ArgumentList $ArgLine -NoNewWindow -PassThru -RedirectStandardOutput $out -RedirectStandardError $err
        $null = $p.Handle
        $p.WaitForExit()
        return [pscustomobject]@{ Code = $p.ExitCode; Text = ([System.IO.File]::ReadAllText($out) + [System.IO.File]::ReadAllText($err)) }
    } finally {
        Remove-Item -LiteralPath $out, $err -Force -ErrorAction SilentlyContinue
    }
}

function Read-Properties([string]$Path) {
    $map = @{}
    foreach ($line in [System.IO.File]::ReadAllLines($Path)) {
        if ($line -match '^\s*([^#=\s][^=]*?)\s*=\s*(.*)$') { $map[$Matches[1]] = $Matches[2].Trim() }
    }
    return $map
}

# ---------------------------------------------------------------- 1. Server and push file

Write-Step "Cloud server (fixed in android\gradle.properties)"
$gradleProps = Read-Properties (Join-Path $android "gradle.properties")
$server = $gradleProps["campus.releaseApiBaseUrl"]
if (-not $server) { Stop-Dev "campus.releaseApiBaseUrl is missing in android\gradle.properties." }
if (-not $server.EndsWith("/")) { $server = "$server/" }
try {
    $ping = Invoke-WebRequest -Uri ($server + "api/v1/ping") -UseBasicParsing -TimeoutSec 15
    Write-Ok "$server answers ($([int]$ping.StatusCode))"
} catch {
    Stop-Dev "$server does not answer, so the APK would not work. Start the VM (Azure portal > Virtual machines > Start) and run this again."
}

Write-Step "Push notifications (android\app\google-services.json, not committed)"
$services = Join-Path $android "app\google-services.json"
$push = $false
if (Test-Path -LiteralPath $services) {
    $packages = @()
    try { $packages = @(([System.IO.File]::ReadAllText($services) | ConvertFrom-Json).client | ForEach-Object { $_.client_info.android_client_info.package_name }) } catch { }
    if ($packages -notcontains $appId) { Stop-Dev "$services has no app $appId. Download it again from the Firebase console (Project settings > Your apps)." }
    $push = $true
    Write-Ok "On ($services)"
} elseif ($NoPush) {
    Write-Info "Off (-NoPush): the APK works without push notifications."
} else {
    Stop-Dev "No $services. Download it from the Firebase console (Project settings > Your apps > $appId), put it there and run this again, or pass -NoPush."
}

# ---------------------------------------------------------------- 2. JDK, SDK and signing key

$apk = Join-Path $android "app\build\outputs\apk\release\app-release.apk"
if (-not $SkipBuild) {
    Use-Jdk21
    Write-Step "Android SDK"
    $sdk = @($env:ANDROID_HOME, $env:ANDROID_SDK_ROOT, (Join-Path $env:LOCALAPPDATA "Android\Sdk")) |
        Where-Object { $_ -and (Test-Path (Join-Path $_ "platform-tools")) } | Select-Object -First 1
    if (-not $sdk) { Stop-Dev "Android SDK not found. Run tools\dev\android-sdk.ps1 first (no Android Studio needed)." }
    Write-Ok $sdk
    $localProps = Join-Path $android "local.properties"
    if (-not (Test-Path $localProps) -or -not (Select-String -Path $localProps -Pattern '^sdk\.dir=' -Quiet)) {
        Add-Content -Path $localProps -Value ("sdk.dir=" + ($sdk -replace '\\', '\\'))
        Write-Ok "Wrote sdk.dir to android\local.properties (not committed)"
    }

    Write-Step "Release signing key ($SigningDir)"
    if ((Test-Path -LiteralPath $keyFile) -and (Test-Path -LiteralPath $signingProps)) {
        Write-Ok "Found: $keyFile"
    } else {
        if ((Test-Path -LiteralPath $keyFile) -or (Test-Path -LiteralPath $signingProps)) {
            Stop-Dev "$SigningDir has only half of the key (the .p12 and signing.properties belong together). Restore both from your copy."
        }
        Write-Info "No release key on this PC. If you have a copy of the signing folder from another PC, put it at"
        Write-Info "$SigningDir (or pass -SigningDir) and run this again: a new key cannot update an app signed with the old one."
        $answer = Read-Host "    Create a new release key here? [y/N]"
        if ($answer -notmatch '^(y|yes)$') { Stop-Dev "No release key." }
        $keytool = Join-Path $env:JAVA_HOME "bin\keytool.exe"
        if (-not (Test-Path $keytool)) { Stop-Dev "keytool not found in $env:JAVA_HOME\bin." }
        $null = New-Item -ItemType Directory -Force -Path $SigningDir
        $bytes = New-Object byte[] 24
        [System.Security.Cryptography.RandomNumberGenerator]::Create().GetBytes($bytes)
        $password = ([Convert]::ToBase64String($bytes) -replace '[+/=]', 'x')
        # keytool reads the password from an environment variable, so it never appears on a command line.
        $env:CAMPUS_SIGNING_PASSWORD = $password
        try {
            $code = Invoke-InConsole $keytool ('-genkeypair -noprompt -keystore "{0}" -storetype PKCS12 -alias {1} -keyalg RSA -keysize 3072 -validity 10950 -dname "CN=Campus Hangout, O=Campus Hangout, L=Seoul, C=KR" -storepass:env CAMPUS_SIGNING_PASSWORD -keypass:env CAMPUS_SIGNING_PASSWORD' -f $keyFile, $keyAlias)
        } finally {
            Remove-Item Env:CAMPUS_SIGNING_PASSWORD -ErrorAction SilentlyContinue
        }
        if ($code -ne 0 -or -not (Test-Path -LiteralPath $keyFile)) { Stop-Dev "keytool could not create the key." }
        $text = "# Campus Hangout release signing key. Keep this folder private and keep a copy (never in Git).`r`nstorePassword=$password`r`nkeyAlias=$keyAlias`r`n"
        [System.IO.File]::WriteAllText($signingProps, $text, (New-Object System.Text.UTF8Encoding($false)))
        Write-Ok "Created: $keyFile"
        Write-Host ""
        Write-Host "    Keep a copy of $SigningDir (a USB stick or a private drive)." -ForegroundColor Yellow
        Write-Host "    Without it a new APK cannot update the installed app; people would have to remove it first." -ForegroundColor Yellow
    }
    $signing = Read-Properties $signingProps
    if (-not $signing["storePassword"] -or -not $signing["keyAlias"]) { Stop-Dev "$signingProps needs storePassword and keyAlias." }

    # ---------------------------------------------------------------- 3. Build

    Write-Step "Release build (the first build downloads Gradle and the libraries: several minutes)"
    if (Test-Path -LiteralPath $apk) { Remove-Item -LiteralPath $apk -Force }
    # Gradle reads ORG_GRADLE_PROJECT_<name> as the project property <name>: no password on the command line.
    $signingEnv = @{
        "ORG_GRADLE_PROJECT_campus.signing.storeFile"     = $keyFile
        "ORG_GRADLE_PROJECT_campus.signing.storePassword" = $signing["storePassword"]
        "ORG_GRADLE_PROJECT_campus.signing.keyAlias"      = $signing["keyAlias"]
        "ORG_GRADLE_PROJECT_campus.signing.keyPassword"   = $signing["storePassword"]
    }
    foreach ($name in $signingEnv.Keys) { [Environment]::SetEnvironmentVariable($name, $signingEnv[$name], "Process") }
    try {
        # Kotlin compiles inside the build: a separate Kotlin daemon would outlive it.
        $code = Invoke-Batch (Join-Path $android "gradlew.bat") "assembleRelease -Pkotlin.compiler.execution.strategy=in-process --no-daemon --console=plain" $android
    } finally {
        foreach ($name in $signingEnv.Keys) { [Environment]::SetEnvironmentVariable($name, $null, "Process") }
    }
    if ($code -ne 0) { Stop-Dev "The release build failed. The lines above say why." }
    if (-not (Test-Path -LiteralPath $apk)) { Stop-Dev "No signed APK at $apk (an unsigned build is named app-release-unsigned.apk)." }

    Write-Step "Check the APK"
    $buildTools = Get-ChildItem -Path (Join-Path $sdk "build-tools") -Directory -ErrorAction SilentlyContinue |
        Sort-Object { try { [version]$_.Name } catch { [version]"0.0" } } -Descending | Select-Object -First 1
    if (-not $buildTools) { Stop-Dev "No build-tools in $sdk (the build should have installed them)." }
    $badging = Get-ToolOutput (Join-Path $buildTools.FullName "aapt2.exe") ('dump badging "{0}"' -f $apk)
    if ($badging.Code -ne 0) { Stop-Dev "aapt2 could not read the APK: $($badging.Text)" }
    if ($badging.Text -match 'application-debuggable') { Stop-Dev "The APK is debuggable; a release build must not be." }
    Write-Ok "Not debuggable"
    $verify = Get-ToolOutput $env:ComSpec ('/s /c ""{0}" verify --print-certs "{1}""' -f (Join-Path $buildTools.FullName "apksigner.bat"), $apk)
    if ($verify.Code -ne 0) { Stop-Dev "apksigner says the signature is not valid: $($verify.Text)" }
    $certSha = $(if ($verify.Text -match 'certificate SHA-256 digest:\s*([0-9a-fA-F]+)') { $Matches[1].ToLowerInvariant() } else { "" })
    Write-Ok "Signed with the release key (certificate SHA-256 $certSha)"
} else {
    Write-Step "APK (not rebuilt)"
    if (-not (Test-Path -LiteralPath $apk)) { Stop-Dev "No APK at $apk. Run this once without -SkipBuild." }
    $certSha = ""
}

$apkItem = Get-Item -LiteralPath $apk
$sha256 = (Get-FileHash -LiteralPath $apk -Algorithm SHA256).Hash.ToLowerInvariant()
$gradle = [System.IO.File]::ReadAllText((Join-Path $android "app\build.gradle.kts"))
$versionName = $(if ($gradle -match 'versionName\s*=\s*"([^"]+)"') { $Matches[1] } else { "0.0.0" })
$versionCode = $(if ($gradle -match 'versionCode\s*=\s*(\d+)') { $Matches[1] } else { "" })
$commit = ""
if (Get-Command git -ErrorAction SilentlyContinue) {
    $previous = $ErrorActionPreference; $ErrorActionPreference = "Continue"
    $commit = (& git -C $root log -1 --format="%h %s" 2>$null | Out-String).Trim()
    $ErrorActionPreference = $previous
}
$copy = Join-Path $env:USERPROFILE "Downloads\$asset"
Copy-Item -LiteralPath $apk -Destination $copy -Force
Write-Ok ("{0} ({1} MB, version {2}, push notifications {3}); copy: {4}" -f $apk, [math]::Round($apkItem.Length / 1MB, 1), $versionName, $(if ($push) { "on" } else { "off" }), $copy)

# ---------------------------------------------------------------- 4. GitHub CLI

Write-Step "GitHub CLI"
$gh = $null
$installed = Get-Command gh -ErrorAction SilentlyContinue
if ($installed) { $gh = $installed.Source }
$portableDir = Join-Path $env:LOCALAPPDATA "CampusHangout\tools\gh"
if (-not $gh) {
    $found = Get-ChildItem -Path $portableDir -Filter "gh.exe" -Recurse -ErrorAction SilentlyContinue | Select-Object -First 1
    if ($found) { $gh = $found.FullName }
}
if (-not $gh) {
    Write-Info "No GitHub CLI on this PC: getting a portable copy (about 15 MB, no installer)."
    try {
        $release = Invoke-RestMethod -Uri "https://api.github.com/repos/cli/cli/releases/latest" -UseBasicParsing -TimeoutSec 60
    } catch {
        Stop-Dev "Could not ask GitHub for the latest GitHub CLI ($($_.Exception.Message)). Try again later."
    }
    $zipAsset = @($release.assets | Where-Object { $_.name -match '^gh_[\d.]+_windows_amd64\.zip$' })[0]
    $sumAsset = @($release.assets | Where-Object { $_.name -match '_checksums\.txt$' })[0]
    if (-not $zipAsset -or -not $sumAsset) { Stop-Dev "The GitHub CLI release $($release.tag_name) has no Windows zip or checksums." }
    $cache = Join-Path $env:LOCALAPPDATA "CampusHangout\downloads"
    $null = New-Item -ItemType Directory -Force -Path $cache
    $zip = Join-Path $cache $zipAsset.name
    Invoke-WebRequest -Uri $zipAsset.browser_download_url -OutFile $zip -UseBasicParsing -TimeoutSec 600
    $sums = (Invoke-WebRequest -Uri $sumAsset.browser_download_url -UseBasicParsing -TimeoutSec 60).Content
    if ($sums -is [byte[]]) { $sums = [System.Text.Encoding]::ASCII.GetString($sums) }
    $line = ($sums -split "`n") | Where-Object { $_ -match [regex]::Escape($zipAsset.name) } | Select-Object -First 1
    $expected = $(if ($line -match '^([0-9a-fA-F]{64})') { $Matches[1].ToUpperInvariant() } else { "" })
    $actual = (Get-FileHash -LiteralPath $zip -Algorithm SHA256).Hash
    if (-not $expected -or $actual -ne $expected) {
        Remove-Item -LiteralPath $zip -Force
        Stop-Dev "The GitHub CLI download does not match its checksum (got $actual, expected $expected)."
    }
    if (Test-Path $portableDir) { Remove-Item -LiteralPath $portableDir -Recurse -Force }
    $null = New-Item -ItemType Directory -Force -Path $portableDir
    $tar = Join-Path $env:WINDIR "System32\tar.exe"
    if (Test-Path $tar) { & $tar -xf $zip -C $portableDir } else { Expand-Archive -LiteralPath $zip -DestinationPath $portableDir -Force }
    $found = Get-ChildItem -Path $portableDir -Filter "gh.exe" -Recurse -ErrorAction SilentlyContinue | Select-Object -First 1
    if (-not $found) { Stop-Dev "gh.exe was not in $($zipAsset.name)." }
    $gh = $found.FullName
}
Write-Ok ((& $gh --version | Select-Object -First 1) + " ($gh)")

$previous = $ErrorActionPreference; $ErrorActionPreference = "Continue"
& $gh auth status --hostname github.com 2>&1 | Out-Null
$signedIn = ($LASTEXITCODE -eq 0)
$ErrorActionPreference = $previous
if (-not $signedIn) {
    Write-Info "Sign in to GitHub: gh shows a one-time code, then opens the browser (press Enter, paste the code, approve)."
    $code = Invoke-InConsole $gh "auth login --hostname github.com --git-protocol https --web"
    if ($code -ne 0) { Stop-Dev "GitHub sign-in did not finish." }
}
# git push then uses the same sign-in.
& $gh auth setup-git --hostname github.com 2>&1 | Out-Null
Write-Ok "Signed in to GitHub"

# ---------------------------------------------------------------- 5. Release

Write-Step "GitHub release $Tag ($Repo)"
$previous = $ErrorActionPreference; $ErrorActionPreference = "Continue"
& $gh release view $Tag --repo $Repo 2>&1 | Out-Null
$exists = ($LASTEXITCODE -eq 0)
$ErrorActionPreference = $previous
$builtAt = $apkItem.LastWriteTimeUtc.ToString("yyyy-MM-dd HH:mm") + " UTC"
$title = "Campus Hangout $versionName"
$notes = @"
Campus Hangout for Android, ready to use: install it and sign up. It connects to the class demo server.

- Version: $versionName (code $versionCode)
- Built: $builtAt
- Size: $($apkItem.Length) bytes
- SHA-256: $sha256
- Signing certificate SHA-256: $certSha
- Server: $server
- Source: $commit
- Push notifications: $(if ($push) { "on" } else { "off" })

Android 8.0 or later. Allow your browser to install unknown apps when Android asks. If an older Campus Hangout from another build is installed, remove it first.
"@
Write-Info "Title:  $title"
Write-Info "File:   $asset ($([math]::Round($apkItem.Length / 1MB, 1)) MB) -> $downloadUrl"
Write-Info $(if ($exists) { "The release exists: its $asset is replaced and its notes updated." } else { "The release is created as a pre-release on the default branch." })
$answer = Read-Host "    Publish it on GitHub (public, anyone can download it)? [y/N]"
if ($answer -notmatch '^(y|yes)$') { Write-Info "Not published. The APK is in $copy."; return }

$stage = Join-Path ([System.IO.Path]::GetTempPath()) ("campus-hangout-apk-" + [guid]::NewGuid().ToString("N"))
$null = New-Item -ItemType Directory -Force -Path $stage
$file = Join-Path $stage $asset
$notesFile = Join-Path $stage "notes.md"
try {
    Copy-Item -LiteralPath $apk -Destination $file
    [System.IO.File]::WriteAllText($notesFile, $notes, (New-Object System.Text.UTF8Encoding($false)))
    if ($exists) {
        $code = Invoke-InConsole $gh ('release upload {0} "{1}" --repo {2} --clobber' -f $Tag, $file, $Repo)
        if ($code -ne 0) { Stop-Dev "Uploading the APK failed. The lines above say why." }
        $code = Invoke-InConsole $gh ('release edit {0} --repo {1} --title "{2}" --notes-file "{3}"' -f $Tag, $Repo, $title, $notesFile)
        if ($code -ne 0) { Stop-Dev "Updating the release notes failed. The lines above say why." }
    } else {
        $code = Invoke-InConsole $gh ('release create {0} "{1}" --repo {2} --title "{3}" --notes-file "{4}" --prerelease' -f $Tag, $file, $Repo, $title, $notesFile)
        if ($code -ne 0) { Stop-Dev "Creating the release failed. The lines above say why." }
    }
} finally {
    Remove-Item -LiteralPath $stage -Recurse -Force -ErrorAction SilentlyContinue
}
Write-Ok "Published"

Write-Step "Download link"
# A full download, compared with the file just built (a HEAD request is not reliable on GitHub's file host).
$check = Join-Path ([System.IO.Path]::GetTempPath()) ("campus-hangout-check-" + [guid]::NewGuid().ToString("N") + ".apk")
$ok = $false
for ($i = 0; $i -lt 6 -and -not $ok; $i++) {
    try {
        Invoke-WebRequest -Uri $downloadUrl -OutFile $check -UseBasicParsing -TimeoutSec 300
        $ok = ((Get-FileHash -LiteralPath $check -Algorithm SHA256).Hash.ToLowerInvariant() -eq $sha256)
    } catch { }
    if (-not $ok) { Start-Sleep -Seconds 5 }
}
Remove-Item -LiteralPath $check -Force -ErrorAction SilentlyContinue
if (-not $ok) { Stop-Dev "$downloadUrl does not give the new file yet. Open it in a browser in a minute." }
Write-Ok "$downloadUrl (same SHA-256 as the build)"
Write-Ok "The demo page's buttons point here; the page shows the new version without a new deploy."
