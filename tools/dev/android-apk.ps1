<#
.SYNOPSIS
    Builds the app for a given server (the cloud demo) and installs it on connected phones and emulators.
.DESCRIPTION
    Checks first: JDK 21, the Android SDK, the server answering. Then builds a debug APK with -BaseUrl as the
    app's server, copies it to your Downloads folder (CampusHangout-demo.apk, to share with other demo phones)
    and installs it on every device adb sees. The app is installed fresh, so it starts with the new server
    and no old login.
    Without -BaseUrl the address from tools\deploy\azure-deploy.ps1 (saved on this PC) is used.
.EXAMPLE
    powershell -ExecutionPolicy Bypass -File tools\dev\android-apk.ps1
.EXAMPLE
    powershell -ExecutionPolicy Bypass -File tools\dev\android-apk.ps1 -BaseUrl https://campus-hangout-abc123.koreacentral.cloudapp.azure.com/
#>
param(
    [string]$BaseUrl = "",
    [switch]$NoInstall
)

. "$PSScriptRoot\DevTools.ps1"
Initialize-DevConsole
[Net.ServicePointManager]::SecurityProtocol = [Net.SecurityProtocolType]::Tls12
$repo = (Resolve-Path (Join-Path $PSScriptRoot "..\..")).Path
$android = Join-Path $repo "android"
$appId = "com.campushangout.android"

Write-Step "Server for this build"
if (-not $BaseUrl) {
    $state = Join-Path $env:LOCALAPPDATA "CampusHangout\azure.json"
    if (Test-Path $state) {
        $fqdn = ([System.IO.File]::ReadAllText($state) | ConvertFrom-Json).Fqdn
        if ($fqdn) { $BaseUrl = "https://$fqdn/" }
    }
}
if (-not $BaseUrl) { Stop-Dev "Give the server: -BaseUrl https://your-server/ (or deploy first with tools\deploy\azure-deploy.ps1)." }
if (-not $BaseUrl.EndsWith("/")) { $BaseUrl = "$BaseUrl/" }
if ($BaseUrl -notmatch '^https?://[^/\s]+/$') { Stop-Dev "-BaseUrl must look like https://host/ (got $BaseUrl)." }
try {
    $ping = Invoke-WebRequest -Uri ($BaseUrl + "api/v1/ping") -UseBasicParsing -TimeoutSec 15
    Write-Ok "$BaseUrl answers ($([int]$ping.StatusCode))"
} catch {
    Stop-Dev "$BaseUrl does not answer. Is the server running? (tools\deploy\azure-deploy.ps1 -Action status)"
}

Use-Jdk21

Write-Step "Android SDK"
$sdk = @($env:ANDROID_HOME, $env:ANDROID_SDK_ROOT, (Join-Path $env:LOCALAPPDATA "Android\Sdk")) |
    Where-Object { $_ -and (Test-Path (Join-Path $_ "platform-tools")) } | Select-Object -First 1
if (-not $sdk) { Stop-Dev "Android SDK not found. Run tools\dev\android-sdk.ps1 (no Android Studio needed) or open Android Studio once." }
Write-Ok $sdk
$localProps = Join-Path $android "local.properties"
if (-not (Test-Path $localProps) -or -not (Select-String -Path $localProps -Pattern '^sdk\.dir=' -Quiet)) {
    Add-Content -Path $localProps -Value ("sdk.dir=" + ($sdk -replace '\\', '\\'))
    Write-Ok "Wrote sdk.dir to android\local.properties (not committed)"
}

Write-Step "Building the app for $BaseUrl"
Push-Location $android
try {
    Write-Info "The first build downloads Gradle and the libraries (several minutes); the task lines show progress."
    # Kotlin compiles inside the build: a separate Kotlin daemon would outlive the build, keep this window's output
    # pipe open and make the script wait after BUILD SUCCESSFUL.
    & .\gradlew.bat assembleDebug "-Pcampus.apiBaseUrl=$BaseUrl" "-Pkotlin.compiler.execution.strategy=in-process" --no-daemon --console=plain | Out-Host
    if ($LASTEXITCODE -ne 0) { Stop-Dev "The app build failed. The lines above say why." }
} finally {
    Pop-Location
}
$apk = Join-Path $android "app\build\outputs\apk\debug\app-debug.apk"
if (-not (Test-Path $apk)) { Stop-Dev "The APK was not found at $apk." }
$downloads = Join-Path $env:USERPROFILE "Downloads"
if (-not (Test-Path $downloads)) { $downloads = [Environment]::GetFolderPath("Desktop") }
$copy = Join-Path $downloads "CampusHangout-demo.apk"
Copy-Item -LiteralPath $apk -Destination $copy -Force
Write-Ok "APK: $copy (send this file to other demo phones)"

if ($NoInstall) { return }

Write-Step "Installing on connected devices"
$adb = Join-Path $sdk "platform-tools\adb.exe"
$listed = @(& $adb devices | Select-Object -Skip 1 | Where-Object { $_ -match '\t' })
$devices = @($listed | Where-Object { $_ -match '\tdevice$' } | ForEach-Object { ($_ -split "`t")[0] })
foreach ($line in @($listed | Where-Object { $_ -match '\tunauthorized$' })) {
    Write-Info ("{0}: the phone has not allowed this PC yet. Unlock it and tap 'Allow' on 'Allow USB debugging?'," -f ($line -split "`t")[0])
    Write-Info "  (no prompt: unplug and plug the cable again, or Developer options > Revoke USB debugging authorizations), then run this again."
}
if ($devices.Count -eq 0) {
    Write-Info "No phone or emulator is connected. Start an emulator in Android Studio, or connect a phone with USB debugging on,"
    Write-Info "then run this again (or install $copy on the phone yourself)."
    return
}
foreach ($device in $devices) {
    Write-Info "${device}: removing the old app (its local login and server choice), then installing"
    $null = & $adb -s $device uninstall $appId 2>$null
    & $adb -s $device install $apk | Out-Host
    if ($LASTEXITCODE -ne 0) { Write-Host "    Install failed on $device." -ForegroundColor Red; continue }
    $null = & $adb -s $device shell am start -n "$appId/.MainActivity"
    Write-Ok "Installed and started on $device"
}
Write-Host ""
Write-Host "  The app talks to $BaseUrl. Phones only need internet (mobile data or any Wi-Fi), not this PC."
