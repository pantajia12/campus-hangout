<#
.SYNOPSIS
    Builds the demo APK for the cloud server and publishes it as the file of the GitHub release "demo-apk", where the
    demo page (website/, on Netlify) and its QR code send people.
.DESCRIPTION
    Checks first and is safe to run again.
      1. Builds the app with tools\dev\android-apk.ps1 -NoInstall for -BaseUrl (default: the server deployed from this
         PC, else the class demo server). Run tools\dev\android-sdk.ps1 once before on a PC without Android Studio.
      2. GitHub CLI: an installed gh, else a portable copy in %LOCALAPPDATA%\CampusHangout\tools\gh (checked against the
         checksums of its release). Signs in through the browser the first time.
      3. Asks before publishing, then creates the release "demo-apk" (a pre-release) or replaces its CampusHangout.apk.
         The release notes carry the version, size, SHA-256, server, commit and whether push notifications are in
         this build; the demo page reads them.
      4. Checks that the download link works.
    Download link: https://github.com/<repo>/releases/download/demo-apk/CampusHangout.apk
.EXAMPLE
    powershell -ExecutionPolicy Bypass -File tools\dev\demo-apk-release.ps1
.EXAMPLE
    powershell -ExecutionPolicy Bypass -File tools\dev\demo-apk-release.ps1 -SkipBuild
#>
param(
    [string]$BaseUrl = "",
    [string]$Repo = "pantajia12/campus-hangout",
    [string]$Tag = "demo-apk",
    [switch]$SkipBuild
)

. "$PSScriptRoot\DevTools.ps1"
Initialize-DevConsole
[Net.ServicePointManager]::SecurityProtocol = [Net.SecurityProtocolType]::Tls12
$root = (Resolve-Path (Join-Path $PSScriptRoot "..\..")).Path
$asset = "CampusHangout.apk"
$downloadUrl = "https://github.com/$Repo/releases/download/$Tag/$asset"
$DefaultServer = "https://campus-hangout-944f9f.koreacentral.cloudapp.azure.com/"

# Runs a program in this console and waits for that program only (not for what it leaves running, such as
# a browser). Nothing is piped, so prompts and progress bars work as in a normal window.
function Invoke-InConsole([string]$Exe, [string]$ArgLine) {
    $p = Start-Process -FilePath $Exe -ArgumentList $ArgLine -NoNewWindow -PassThru
    $null = $p.Handle
    $p.WaitForExit()
    return $p.ExitCode
}

if (-not $BaseUrl) {
    $state = Join-Path $env:LOCALAPPDATA "CampusHangout\azure.json"
    if (Test-Path $state) {
        $fqdn = ([System.IO.File]::ReadAllText($state) | ConvertFrom-Json).Fqdn
        if ($fqdn) { $BaseUrl = "https://$fqdn/" }
    }
}
if (-not $BaseUrl) { $BaseUrl = $DefaultServer }
if (-not $BaseUrl.EndsWith("/")) { $BaseUrl = "$BaseUrl/" }

# ---------------------------------------------------------------- 1. APK

$apk = Join-Path $root "android\app\build\outputs\apk\debug\app-debug.apk"
if ($SkipBuild) {
    Write-Step "APK (not rebuilt)"
    if (-not (Test-Path $apk)) { Stop-Dev "No APK at $apk. Run this once without -SkipBuild." }
} else {
    $shell = (Get-Process -Id $PID).Path
    $code = Invoke-InConsole $shell ('-NoProfile -ExecutionPolicy Bypass -File "{0}" -BaseUrl {1} -NoInstall' -f (Join-Path $PSScriptRoot "android-apk.ps1"), $BaseUrl)
    if ($code -ne 0) { Stop-Dev "The APK was not built. The lines above say why." }
}
$apkItem = Get-Item -LiteralPath $apk
$sha256 = (Get-FileHash -LiteralPath $apk -Algorithm SHA256).Hash.ToLowerInvariant()
$gradle = [System.IO.File]::ReadAllText((Join-Path $root "android\app\build.gradle.kts"))
$versionName = $(if ($gradle -match 'versionName\s*=\s*"([^"]+)"') { $Matches[1] } else { "0.0.0" })
$versionCode = $(if ($gradle -match 'versionCode\s*=\s*(\d+)') { $Matches[1] } else { "" })
$push = Test-Path (Join-Path $root "android\app\google-services.json")
$commit = ""
if (Get-Command git -ErrorAction SilentlyContinue) {
    $previous = $ErrorActionPreference; $ErrorActionPreference = "Continue"
    $commit = (& git -C $root log -1 --format="%h %s" 2>$null | Out-String).Trim()
    $ErrorActionPreference = $previous
}
Write-Ok ("{0} ({1} MB, version {2}, push notifications {3})" -f $apk, [math]::Round($apkItem.Length / 1MB, 1), $versionName, $(if ($push) { "on" } else { "off" }))

# ---------------------------------------------------------------- 2. GitHub CLI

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
# git push then uses the same sign-in (no second login for tools\..\campus-hangout-demo.ps1 -Step push).
& $gh auth setup-git --hostname github.com 2>&1 | Out-Null
Write-Ok "Signed in to GitHub"

# ---------------------------------------------------------------- 3. Release

Write-Step "GitHub release $Tag ($Repo)"
$previous = $ErrorActionPreference; $ErrorActionPreference = "Continue"
& $gh release view $Tag --repo $Repo 2>&1 | Out-Null
$exists = ($LASTEXITCODE -eq 0)
$ErrorActionPreference = $previous
$builtAt = $apkItem.LastWriteTimeUtc.ToString("yyyy-MM-dd HH:mm") + " UTC"
$title = "Campus Hangout $versionName demo APK"
$notes = @"
Debug build of the Android app for the class demo. Install it from the demo page or directly from this file.

- Version: $versionName (code $versionCode)
- Built: $builtAt
- Size: $($apkItem.Length) bytes
- SHA-256: $sha256
- Server: $BaseUrl
- Source: $commit
- Push notifications: $(if ($push) { "on" } else { "off" })

Android 8.0 or later. If an older Campus Hangout signed on another PC is installed, remove it first.
"@
Write-Info "Title:  $title"
Write-Info "File:   $asset ($([math]::Round($apkItem.Length / 1MB, 1)) MB) -> $downloadUrl"
Write-Info $(if ($exists) { "The release exists: its $asset is replaced and its notes updated." } else { "The release is created as a pre-release on the default branch." })
$answer = Read-Host "    Publish it on GitHub (public, anyone can download it)? [y/N]"
if ($answer -notmatch '^(y|yes)$') { Write-Info "Not published."; return }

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

# ---------------------------------------------------------------- 4. Check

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
