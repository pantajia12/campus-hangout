<#
.SYNOPSIS
    Installs what an Android build needs, without Android Studio and without administrator rights: JDK 21 and the
    Android SDK. Then tools\dev\android-apk.ps1 can build the app.
.DESCRIPTION
    Checks first and is safe to run again.
      1. JDK 21: an installed one (the places tools\dev\DevTools.ps1 searches), else Eclipse Temurin 21 as a zip in
         %LOCALAPPDATA%\CampusHangout\jdk21, checked with the SHA-256 from the Adoptium API.
      2. Android SDK in ANDROID_HOME, or %LOCALAPPDATA%\Android\Sdk (where Android Studio puts it, so both can share it):
         Google's command-line tools, then platform-tools and the platform that android\app\build.gradle.kts compiles
         against. The build tools are added by the Android Gradle plugin on the first build.
    The Android SDK licenses must be accepted once. The script asks first; -ReviewLicenses shows each license and lets
    you answer them one by one instead.
.EXAMPLE
    powershell -ExecutionPolicy Bypass -File tools\dev\android-sdk.ps1
#>
param(
    [switch]$ReviewLicenses
)

. "$PSScriptRoot\DevTools.ps1"
Initialize-DevConsole
[Net.ServicePointManager]::SecurityProtocol = [Net.SecurityProtocolType]::Tls12
$repo = (Resolve-Path (Join-Path $PSScriptRoot "..\..")).Path
$cache = Join-Path $env:LOCALAPPDATA "CampusHangout\downloads"
$JdkAssetsUrl = "https://api.adoptium.net/v3/assets/latest/21/hotspot?architecture=x64&image_type=jdk&os=windows&vendor=eclipse"
# Google publishes this file under a fixed "latest" name, without a checksum on the download page.
$ToolsUrl = "https://dl.google.com/android/repository/commandlinetools-win_latest.zip"

# Runs sdkmanager.bat in this console (prompts and progress bars work) and waits for it. cmd /s /c with the whole
# command in one more pair of quotes keeps quoted paths and arguments intact, also with spaces in the user name.
function Invoke-SdkManager([string]$Bat, [string]$ArgText, [string]$InputFile = "") {
    $argLine = '/s /c ""{0}" {1}"' -f $Bat, $ArgText
    if ($InputFile) {
        $p = Start-Process -FilePath $env:ComSpec -ArgumentList $argLine -NoNewWindow -PassThru -RedirectStandardInput $InputFile
    } else {
        $p = Start-Process -FilePath $env:ComSpec -ArgumentList $argLine -NoNewWindow -PassThru
    }
    $null = $p.Handle
    $p.WaitForExit()
    return $p.ExitCode
}

function Save-Download([string]$Url, [string]$Target, [string]$Sha256, [string]$Name) {
    if ((Test-Path -LiteralPath $Target) -and $Sha256 -and
        ((Get-FileHash -LiteralPath $Target -Algorithm SHA256).Hash -eq $Sha256.ToUpperInvariant())) {
        Write-Ok "$Name : already downloaded"
        return
    }
    $null = New-Item -ItemType Directory -Force -Path (Split-Path $Target -Parent)
    $part = "$Target.part"
    Write-Info "Downloading $Name ($Url)..."
    try {
        Invoke-WebRequest -Uri $Url -OutFile $part -UseBasicParsing -TimeoutSec 900
    } catch {
        Stop-Dev "Could not download $Name ($($_.Exception.Message)). Check the internet connection (a school network may block it) and run this again."
    }
    if ($Sha256) {
        $actual = (Get-FileHash -LiteralPath $part -Algorithm SHA256).Hash
        if ($actual -ne $Sha256.ToUpperInvariant()) {
            Remove-Item -LiteralPath $part -Force
            Stop-Dev "$Name : the download is not the expected file (SHA-256 $actual, expected $Sha256). Try again later."
        }
    }
    Move-Item -LiteralPath $part -Destination $Target -Force
    Write-Ok "$Name : $([math]::Round((Get-Item -LiteralPath $Target).Length / 1MB)) MB"
}

function Expand-ZipTo([string]$Zip, [string]$Destination) {
    $null = New-Item -ItemType Directory -Force -Path $Destination
    $tar = Join-Path $env:WINDIR "System32\tar.exe"
    if (Test-Path $tar) {
        & $tar -xf $Zip -C $Destination
        if ($LASTEXITCODE -eq 0) { return }
        Write-Info "tar could not unpack it; trying Expand-Archive (slower)."
    }
    Expand-Archive -LiteralPath $Zip -DestinationPath $Destination -Force
}

# ---------------------------------------------------------------- JDK 21

Write-Step "JDK 21"
$jdk = Find-Jdk21
if ($jdk) {
    Write-Ok $jdk
} else {
    Write-Info "No JDK 21 on this PC: getting Eclipse Temurin 21 (portable zip, about 200 MB, no installer)."
    $assets = $null
    try { $assets = Invoke-RestMethod -Uri $JdkAssetsUrl -UseBasicParsing -TimeoutSec 60 } catch { }
    $package = @($assets)[0].binary.package
    if (-not $package -or -not $package.link -or -not $package.checksum) {
        Stop-Dev "The Adoptium API did not list the JDK download. Try again later, or install 'Eclipse Temurin 21 (LTS)' from https://adoptium.net."
    }
    $zip = Join-Path $cache $package.name
    Save-Download $package.link $zip $package.checksum "JDK 21"
    $target = Join-Path $env:LOCALAPPDATA "CampusHangout\jdk21"
    if (Test-Path $target) { Remove-Item -LiteralPath $target -Recurse -Force }
    Expand-ZipTo $zip $target
    $jdk = Find-Jdk21
    if (-not $jdk) { Stop-Dev "The JDK zip did not contain JDK 21 ($target)." }
    Write-Ok $jdk
}
$env:JAVA_HOME = $jdk
$env:Path = "$jdk\bin;$env:Path"

# ---------------------------------------------------------------- Android SDK

Write-Step "Android SDK"
$gradleFile = Join-Path $repo "android\app\build.gradle.kts"
$match = Select-String -Path $gradleFile -Pattern 'compileSdk\s*=\s*(\d+)' | Select-Object -First 1
if (-not $match) { Stop-Dev "Could not read compileSdk from $gradleFile." }
$compileSdk = $match.Matches[0].Groups[1].Value
$sdk = @($env:ANDROID_HOME, $env:ANDROID_SDK_ROOT) | Where-Object { $_ -and (Test-Path $_) } | Select-Object -First 1
if (-not $sdk) { $sdk = Join-Path $env:LOCALAPPDATA "Android\Sdk" }
$platformJar = Join-Path $sdk "platforms\android-$compileSdk\android.jar"
$adb = Join-Path $sdk "platform-tools\adb.exe"
$licenseFile = Join-Path $sdk "licenses\android-sdk-license"
Write-Info "SDK folder: $sdk (platform android-$compileSdk, from android\app\build.gradle.kts)"
if ((Test-Path $platformJar) -and (Test-Path $adb) -and (Test-Path $licenseFile)) {
    Write-Ok "Already has platform-tools, android-$compileSdk and the accepted licenses"
    Write-Ok "Next: powershell -ExecutionPolicy Bypass -File tools\dev\android-apk.ps1 -BaseUrl https://<server>/ -NoInstall"
    return
}

$sdkmanager = Get-ChildItem -Path (Join-Path $sdk "cmdline-tools") -Filter "sdkmanager.bat" -Recurse -ErrorAction SilentlyContinue |
    Sort-Object { $_.FullName -notmatch '\\latest\\' } | Select-Object -First 1
if ($sdkmanager) {
    $sdkmanager = $sdkmanager.FullName
    Write-Ok "Command-line tools: $sdkmanager"
} else {
    $zip = Join-Path $cache "commandlinetools-win_latest.zip"
    if (Test-Path -LiteralPath $zip) { Remove-Item -LiteralPath $zip -Force }
    Save-Download $ToolsUrl $zip "" "Android command-line tools"
    $unpack = Join-Path $cache "cmdline-tools-unpack"
    if (Test-Path $unpack) { Remove-Item -LiteralPath $unpack -Recurse -Force }
    Expand-ZipTo $zip $unpack
    $inner = Join-Path $unpack "cmdline-tools"
    if (-not (Test-Path (Join-Path $inner "bin\sdkmanager.bat"))) { Stop-Dev "The download did not contain cmdline-tools\bin\sdkmanager.bat." }
    # sdkmanager expects to live in <sdk>\cmdline-tools\latest
    $latest = Join-Path $sdk "cmdline-tools\latest"
    $null = New-Item -ItemType Directory -Force -Path (Split-Path $latest -Parent)
    if (Test-Path $latest) { Remove-Item -LiteralPath $latest -Recurse -Force }
    Move-Item -LiteralPath $inner -Destination $latest
    Remove-Item -LiteralPath $unpack -Recurse -Force -ErrorAction SilentlyContinue
    $sdkmanager = Join-Path $latest "bin\sdkmanager.bat"
    Write-Ok "Command-line tools: $sdkmanager"
}

if (-not (Test-Path $licenseFile)) {
    Write-Step "Android SDK licenses"
    if ($ReviewLicenses) {
        $null = Invoke-SdkManager $sdkmanager ('"--sdk_root={0}" --licenses' -f $sdk)
    } else {
        Write-Info "Building Android apps needs Google's Android SDK licenses: https://developer.android.com/studio/terms"
        Write-Info "(-ReviewLicenses shows each one and asks one by one instead.)"
        $answer = Read-Host "    Accept the Android SDK licenses? [y/N]"
        if ($answer -notmatch '^(y|yes)$') { Stop-Dev "The Android SDK cannot be used without its licenses." }
        # sdkmanager reads the answers from a file of "y" lines; the license texts scroll past in this window.
        $yesFile = Join-Path ([System.IO.Path]::GetTempPath()) ("campus-hangout-yes-" + [guid]::NewGuid().ToString("N") + ".txt")
        [System.IO.File]::WriteAllText($yesFile, ((1..40 | ForEach-Object { "y" }) -join "`r`n") + "`r`n")
        try {
            $null = Invoke-SdkManager $sdkmanager ('"--sdk_root={0}" --licenses' -f $sdk) $yesFile
        } finally {
            Remove-Item -LiteralPath $yesFile -Force -ErrorAction SilentlyContinue
        }
    }
    if (-not (Test-Path $licenseFile)) { Stop-Dev "The licenses were not accepted ($licenseFile is missing)." }
    Write-Ok "Accepted"
}

Write-Step "Android SDK packages (a few hundred MB the first time)"
$code = Invoke-SdkManager $sdkmanager ('"--sdk_root={0}" "platform-tools" "platforms;android-{1}"' -f $sdk, $compileSdk)
if ($code -ne 0) { Stop-Dev "sdkmanager could not install the packages. The lines above say why." }
if (-not (Test-Path $platformJar) -or -not (Test-Path $adb)) { Stop-Dev "platform-tools or android-$compileSdk is still missing in $sdk." }
Write-Ok "platform-tools and android-$compileSdk in $sdk"
Write-Ok "Next: powershell -ExecutionPolicy Bypass -File tools\dev\android-apk.ps1 -BaseUrl https://<server>/ -NoInstall"
