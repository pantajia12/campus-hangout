<#
.SYNOPSIS
    Puts the Campus Hangout server on an Azure VM (Azure for Students) and checks it over HTTPS.
.DESCRIPTION
    Checks first, then acts, and is safe to run again: an existing VM is reused and the secrets on the VM are kept.
      1. Tools on this PC: Azure CLI (installed with winget if missing), OpenSSH client, JDK 21, an SSH key.
      2. Azure: sign-in (browser), subscription, resource group, one Ubuntu 24.04 VM (B1s) with a DNS name,
         ports 22, 80 and 443. Regions are tried in order until the subscription allows one.
      3. Build the server jar on this PC (the 1 GB VM never runs Gradle).
      4. Upload to /opt/campus-hangout and run infra/deploy/deploy.sh: PostgreSQL, the server, Caddy (HTTPS).
      5. Check https://<name>/api/v1/ping from this PC.
    What was created is saved in %LOCALAPPDATA%\CampusHangout\azure.json for the other actions.
.PARAMETER Action
    deploy (default), status, logs, ssh, stop (deallocate, no compute charges), start, make-admin, remove.
.PARAMETER AutoApprove
    true (default): student IDs are approved right away, good for a demo. false: an admin reviews them.
.EXAMPLE
    powershell -ExecutionPolicy Bypass -File tools\deploy\azure-deploy.ps1
.EXAMPLE
    powershell -ExecutionPolicy Bypass -File tools\deploy\azure-deploy.ps1 -Action status
#>
param(
    [ValidateSet("deploy", "status", "logs", "ssh", "stop", "start", "make-admin", "remove")]
    [string]$Action = "deploy",
    [string]$Location = "koreacentral",
    [ValidateSet("true", "false")]
    [string]$AutoApprove = "true",
    [string]$AdminEmail = "",
    [switch]$SkipBuild
)

$ErrorActionPreference = "Stop"
[Net.ServicePointManager]::SecurityProtocol = [Net.SecurityProtocolType]::Tls12
. (Join-Path $PSScriptRoot "..\dev\DevTools.ps1")
Initialize-DevConsole

$ResourceGroup = "campus-hangout-rg"
$VmName = "campus-hangout-vm"
$VmSize = "Standard_B1s"
$VmUser = "campus"
$Image = "Canonical:ubuntu-24_04-lts:server:latest"
$RemoteDir = "/opt/campus-hangout"
$StateDir = Join-Path $env:LOCALAPPDATA "CampusHangout"
$StateFile = Join-Path $StateDir "azure.json"
$KnownHosts = Join-Path $StateDir "known_hosts"
$KeyPath = Join-Path $env:USERPROFILE ".ssh\campus-hangout-azure"
$RepoRoot = (Resolve-Path (Join-Path $PSScriptRoot "..\..")).Path
# Tried in this order after -Location. Student subscriptions allow only some regions.
$FallbackLocations = @("koreacentral", "japaneast", "eastasia", "southeastasia", "eastus", "westus2", "northeurope")

# ---------------------------------------------------------------- helpers

function Save-State($State) {
    if (-not (Test-Path $StateDir)) { $null = New-Item -ItemType Directory -Path $StateDir -Force }
    [System.IO.File]::WriteAllText($StateFile, ($State | ConvertTo-Json), (New-Object System.Text.UTF8Encoding $false))
}

function Read-State {
    if (-not (Test-Path $StateFile)) { return $null }
    try { return [System.IO.File]::ReadAllText($StateFile) | ConvertFrom-Json } catch { return $null }
}

function Find-Az {
    $cmd = Get-Command az -ErrorAction SilentlyContinue
    if ($cmd) { return $cmd.Source }
    foreach ($dir in @("$env:ProgramFiles\Microsoft SDKs\Azure\CLI2\wbin", "${env:ProgramFiles(x86)}\Microsoft SDKs\Azure\CLI2\wbin")) {
        $path = Join-Path $dir "az.cmd"
        if (Test-Path $path) {
            $env:Path = "$dir;$env:Path"
            return $path
        }
    }
    return $null
}

# Runs az and returns @{ Ok; Out; Err }. Errors are text here, so a failure never stops the script by itself.
function Invoke-Az([string[]]$Arguments) {
    $previous = $ErrorActionPreference
    $ErrorActionPreference = "Continue"
    try {
        $lines = & $script:Az @Arguments 2>&1
        $code = $LASTEXITCODE
    } finally {
        $ErrorActionPreference = $previous
    }
    $out = @($lines | Where-Object { $_ -isnot [System.Management.Automation.ErrorRecord] } | ForEach-Object { "$_" }) -join "`n"
    $err = @($lines | Where-Object { $_ -is [System.Management.Automation.ErrorRecord] } | ForEach-Object { "$_" }) -join "`n"
    return [pscustomobject]@{ Ok = ($code -eq 0); Out = $out; Err = $err }
}

function Invoke-AzJson([string[]]$Arguments) {
    $result = Invoke-Az ($Arguments + @("-o", "json"))
    if (-not $result.Ok) { return $null }
    if (-not $result.Out.Trim()) { return $null }
    return $result.Out | ConvertFrom-Json
}

function Get-SshArgs([string]$HostName) {
    return @("-i", $KeyPath, "-o", "StrictHostKeyChecking=accept-new", "-o", "UserKnownHostsFile=$KnownHosts",
        "-o", "ConnectTimeout=15", "-o", "BatchMode=yes", "-o", "ServerAliveInterval=30", "$VmUser@$HostName")
}

# Runs a command on the VM; output goes to this window. Returns the exit code.
function Invoke-Remote([string]$HostName, [string]$Command) {
    $previous = $ErrorActionPreference
    $ErrorActionPreference = "Continue"
    try {
        & ssh @(Get-SshArgs $HostName) $Command | Out-Host
        return $LASTEXITCODE
    } finally {
        $ErrorActionPreference = $previous
    }
}

function Test-Https([string]$Url) {
    try {
        $response = Invoke-WebRequest -Uri $Url -UseBasicParsing -TimeoutSec 15
        return [int]$response.StatusCode -eq 200
    } catch {
        return $false
    }
}

function Confirm-Choice([string]$Question) {
    $answer = Read-Host "    $Question [y/N]"
    return $answer -match '^(y|yes)$'
}

function Require-State {
    $state = Read-State
    if (-not $state -or -not $state.Fqdn) { Stop-Dev "No deployment found on this PC yet. Run this script without -Action first." }
    return $state
}

# ---------------------------------------------------------------- tools

function Initialize-Tools {
    Write-Step "Tools on this PC"
    $script:Az = Find-Az
    if (-not $script:Az) {
        Write-Info "Azure CLI is not installed. Installing it with winget (a Microsoft package, about 70 MB)..."
        if (-not (Get-Command winget -ErrorAction SilentlyContinue)) { Stop-Dev "winget is missing. Install 'App Installer' from the Microsoft Store, then run this again." }
        & winget install --id Microsoft.AzureCLI --exact --silent --accept-package-agreements --accept-source-agreements | Out-Host
        $script:Az = Find-Az
        if (-not $script:Az) { Stop-Dev "Azure CLI was installed but not found. Open a new PowerShell window and run this again." }
    }
    Write-Ok "Azure CLI: $script:Az"

    foreach ($tool in @("ssh", "scp", "ssh-keygen")) {
        if (-not (Get-Command $tool -ErrorAction SilentlyContinue)) {
            Stop-Dev ("The OpenSSH client ($tool) is missing. In PowerShell as administrator run: " +
                "Add-WindowsCapability -Online -Name OpenSSH.Client~~~~0.0.1.0   then run this again.")
        }
    }
    Write-Ok "OpenSSH client: found"

    if (-not (Test-Path $KeyPath)) {
        $sshDir = Split-Path $KeyPath -Parent
        if (-not (Test-Path $sshDir)) { $null = New-Item -ItemType Directory -Path $sshDir -Force }
        # The argument string goes to ssh-keygen as is, so -N "" really means an empty passphrase.
        Start-Process -FilePath "ssh-keygen" -ArgumentList "-t rsa -b 4096 -f `"$KeyPath`" -N `"`" -C campus-hangout-azure" -NoNewWindow -Wait
        if (-not (Test-Path "$KeyPath.pub")) { Stop-Dev "Could not create the SSH key $KeyPath." }
        Write-Ok "New SSH key for the VM: $KeyPath"
    } else {
        Write-Ok "SSH key: $KeyPath"
    }
    if (-not (Test-Path $StateDir)) { $null = New-Item -ItemType Directory -Path $StateDir -Force }
}

function Initialize-Azure {
    Write-Step "Azure sign-in and subscription"
    # Newer Azure CLI versions ask "Select a subscription" after signing in and wait for Enter.
    # This script picks the subscription itself, so turn that question off (a local CLI setting).
    $null = Invoke-Az @("config", "set", "core.login_experience_v2=off", "--only-show-errors")
    $account = Invoke-AzJson @("account", "show")
    if (-not $account) {
        Write-Info "A Microsoft sign-in window or browser tab opens. Sign in with the account that has Azure for Students."
        Write-Info "If nothing shows up, look for it on the taskbar (it can open behind this window)."
        # Not captured: the CLI's own messages (the sign-in address) stay visible in this window.
        & $script:Az login --only-show-errors -o none | Out-Host
        if ($LASTEXITCODE -ne 0) {
            Write-Info "Browser sign-in did not work. Sign in with a code instead: open the address below and type the code."
            & $script:Az login --use-device-code --only-show-errors -o none | Out-Host
        }
        $account = Invoke-AzJson @("account", "show")
        if (-not $account) { Stop-Dev "Azure sign-in did not finish. Run this again and complete the sign-in in the browser." }
        Write-Ok "Signed in as $($account.user.name)"
    } else {
        Write-Ok "Already signed in as $($account.user.name)"
    }
    $subs = @(@(Invoke-AzJson @("account", "list")) | Where-Object { $_ -and $_.state -eq "Enabled" })
    if ($subs.Count -eq 0) {
        Stop-Dev ("This Azure account has no active subscription. Activate Azure for Students at " +
            "https://azure.microsoft.com/free/students (school e-mail, no card), then run this again.")
    }
    $chosen = @($subs | Where-Object { $_.name -match "Student" })[0]
    if (-not $chosen) { $chosen = @($subs | Where-Object { $_.isDefault })[0] }
    if (-not $chosen) { $chosen = $subs[0] }
    $null = Invoke-Az @("account", "set", "--subscription", $chosen.id)
    Write-Ok "Subscription: $($chosen.name)"

    foreach ($ns in @("Microsoft.Compute", "Microsoft.Network")) {
        $state = (Invoke-Az @("provider", "show", "-n", $ns, "--query", "registrationState", "-o", "tsv")).Out.Trim()
        if ($state -ne "Registered") {
            Write-Info "Registering $ns for this subscription (first time only, 1 to 5 minutes)..."
            $null = Invoke-Az @("provider", "register", "--namespace", $ns, "--wait")
        }
    }
    return $chosen
}

# ---------------------------------------------------------------- VM

function Get-VmFqdn {
    $vm = Invoke-AzJson @("vm", "show", "-d", "-g", $ResourceGroup, "-n", $VmName)
    if (-not $vm) { return $null }
    return [pscustomobject]@{ Fqdn = "$($vm.fqdns)".Split(",")[0].Trim(); Location = $vm.location; PowerState = $vm.powerState }
}

function New-Vm($Subscription) {
    $sha = [System.Security.Cryptography.SHA256]::Create()
    $hash = ($sha.ComputeHash([System.Text.Encoding]::UTF8.GetBytes($Subscription.id)) | ForEach-Object { $_.ToString("x2") }) -join ""
    $label = "campus-hangout-" + $hash.Substring(0, 6)
    $cloudInit = Join-Path $RepoRoot "infra\deploy\cloud-init.yaml"
    $locations = @(@($Location) + $FallbackLocations | Select-Object -Unique)

    foreach ($loc in $locations) {
        Write-Step "Creating the VM in $loc ($VmSize, Ubuntu 24.04). This takes 2 to 5 minutes."
        $group = Invoke-AzJson @("group", "show", "-n", $ResourceGroup)
        if (-not $group) {
            $created = Invoke-Az @("group", "create", "-n", $ResourceGroup, "-l", $loc, "-o", "none")
            if (-not $created.Ok) { Write-Info $created.Err; continue }
        }
        $result = Invoke-Az @(
            "vm", "create", "-g", $ResourceGroup, "-n", $VmName, "-l", $loc,
            "--image", $Image, "--size", $VmSize,
            "--admin-username", $VmUser, "--authentication-type", "ssh", "--ssh-key-values", "$KeyPath.pub",
            "--public-ip-sku", "Standard", "--public-ip-address-dns-name", $label,
            "--custom-data", $cloudInit,
            "--os-disk-size-gb", "64", "--storage-sku", "Premium_LRS",
            "--nsg-rule", "SSH", "-o", "none"
        )
        if ($result.Ok) {
            Write-Ok "VM created in $loc"
            if (Test-Path $KnownHosts) { Remove-Item -LiteralPath $KnownHosts -Force }
            return $loc
        }
        Write-Info "Not possible in $loc :"
        Write-Info (($result.Err -split "`n" | Where-Object { $_ -match "ERROR|Code|Message|policy|Sku|quota" } | Select-Object -First 4) -join " ")
        # Leftovers of a failed attempt (public IP, NIC) would block the next region; clear them but keep the group.
        foreach ($type in @("Microsoft.Network/networkInterfaces", "Microsoft.Network/publicIPAddresses", "Microsoft.Network/networkSecurityGroups", "Microsoft.Network/virtualNetworks")) {
            $ids = (Invoke-Az @("resource", "list", "-g", $ResourceGroup, "--resource-type", $type, "--query", "[].id", "-o", "tsv")).Out -split "`n" | Where-Object { $_.Trim() }
            foreach ($id in $ids) { $null = Invoke-Az @("resource", "delete", "--ids", $id.Trim()) }
        }
    }
    Stop-Dev ("No region accepted the VM. Send this window to the team. You can also try a region with " +
        "-Location (for example -Location westeurope).")
}

function Initialize-Vm($Subscription) {
    Write-Step "VM"
    $vm = Get-VmFqdn
    if ($vm) {
        Write-Ok "Reusing $VmName in $($vm.Location) ($($vm.PowerState))"
        if ($vm.PowerState -notmatch "running") {
            Write-Info "Starting the VM..."
            $null = Invoke-Az @("vm", "start", "-g", $ResourceGroup, "-n", $VmName)
            $vm = Get-VmFqdn
        }
    } else {
        $null = New-Vm $Subscription
        $vm = Get-VmFqdn
    }
    if (-not $vm.Fqdn) { Stop-Dev "The VM has no DNS name. Send this window to the team." }

    Write-Step "Ports 80 and 443 (HTTPS) on the VM"
    $null = Invoke-Az @("vm", "open-port", "-g", $ResourceGroup, "-n", $VmName, "--port", "80,443", "--priority", "900", "-o", "none")
    Write-Ok "Open"

    Save-State ([pscustomobject]@{
        SubscriptionId = $Subscription.id; ResourceGroup = $ResourceGroup; VmName = $VmName
        Location = $vm.Location; Fqdn = $vm.Fqdn; KeyPath = $KeyPath; User = $VmUser
    })

    Write-Step "Waiting for the first boot to finish (Docker, swap)"
    Write-Info "A new VM installs Docker on its first boot: this takes 3 to 8 minutes; later runs are instant."
    $started = Get-Date
    $deadline = $started.AddMinutes(12)
    while ($true) {
        $code = Invoke-Remote $vm.Fqdn "cloud-init status --wait > /dev/null; docker compose version"
        if ($code -eq 0) { break }
        if ((Get-Date) -gt $deadline) { Stop-Dev "The VM did not become ready in 12 minutes. Run this script again; it continues where it stopped." }
        Write-Info ("Not ready yet ({0} min so far), trying again in 15 seconds..." -f [int]((Get-Date) - $started).TotalMinutes)
        Start-Sleep -Seconds 15
    }
    Write-Ok "VM ready: $($vm.Fqdn)"
    return $vm.Fqdn
}

# ---------------------------------------------------------------- build and upload

function Build-Jar {
    Write-Step "Building the server jar on this PC"
    Use-Jdk21
    $server = Join-Path $RepoRoot "server"
    Push-Location $server
    try {
        & .\gradlew.bat bootJar --no-daemon -q | Out-Host
        if ($LASTEXITCODE -ne 0) { Stop-Dev "The server build failed. Run tools\dev\server-test.ps1 to see why." }
    } finally {
        Pop-Location
    }
    $jar = Get-ChildItem (Join-Path $server "build\libs") -Filter "*.jar" | Where-Object { $_.Name -notmatch "-plain" } |
        Sort-Object LastWriteTime -Descending | Select-Object -First 1
    if (-not $jar) { Stop-Dev "No jar found in server\build\libs." }
    Write-Ok "$($jar.Name) ($([math]::Round($jar.Length / 1MB, 1)) MB)"
    return $jar.FullName
}

function Send-Release([string]$Fqdn, [string]$Jar) {
    Write-Step "Uploading to $RemoteDir on the VM"
    $stage = Join-Path ([System.IO.Path]::GetTempPath()) "campus-hangout-deploy"
    if (Test-Path $stage) { Remove-Item -LiteralPath $stage -Recurse -Force }
    $null = New-Item -ItemType Directory -Path $stage
    # Text files go to Linux with LF line ends, whatever this PC's Git settings are.
    foreach ($name in @("compose.yml", "Caddyfile", "Dockerfile", "deploy.sh")) {
        $text = [System.IO.File]::ReadAllText((Join-Path $RepoRoot "infra\deploy\$name")) -replace "`r`n", "`n"
        [System.IO.File]::WriteAllText((Join-Path $stage $name), $text, (New-Object System.Text.UTF8Encoding $false))
    }
    Copy-Item -LiteralPath $Jar -Destination (Join-Path $stage "app.jar")
    $files = @(Get-ChildItem $stage | ForEach-Object { $_.FullName })
    $sshArgs = Get-SshArgs $Fqdn
    $target = $sshArgs[-1] + ":$RemoteDir/"
    $options = $sshArgs[0..($sshArgs.Count - 2)]
    $previous = $ErrorActionPreference
    $ErrorActionPreference = "Continue"
    try {
        & scp @options @files $target | Out-Host
        $code = $LASTEXITCODE
    } finally {
        $ErrorActionPreference = $previous
    }
    if ($code -ne 0) { Stop-Dev "Upload failed (scp exit code $code)." }
    Write-Ok "Uploaded $($files.Count) files"
}

function Start-Release([string]$Fqdn) {
    Write-Step "Starting PostgreSQL, the server and Caddy on the VM (the first start downloads images, 2 to 4 minutes)"
    $code = Invoke-Remote $Fqdn "bash $RemoteDir/deploy.sh $Fqdn $AutoApprove"
    if ($code -ne 0) { Stop-Dev "The server did not start on the VM. The log lines above say why; send this window to the team." }

    Write-Step "Checking https://$Fqdn from this PC (the first HTTPS certificate can take a minute)"
    $url = "https://$Fqdn/api/v1/ping"
    $deadline = (Get-Date).AddMinutes(4)
    while (-not (Test-Https $url)) {
        if ((Get-Date) -gt $deadline) { Stop-Dev "HTTPS did not answer in 4 minutes. Run '-Action logs' and send the output to the team." }
        Start-Sleep -Seconds 10
    }
    Write-Ok "$url answers"
}

# ---------------------------------------------------------------- actions

function Show-Summary([string]$Fqdn) {
    Write-Host ""
    Write-Host "==================== Deployed ====================" -ForegroundColor Green
    Write-Host "  Server:    https://$Fqdn/"
    Write-Host "  Health:    https://$Fqdn/api/v1/ping"
    Write-Host "  Student IDs approved right away: $AutoApprove"
    Write-Host ""
    Write-Host "  Next:"
    Write-Host "    Demo data:   powershell -ExecutionPolicy Bypass -File tools\dev\demo-data.ps1 -BaseUrl https://$Fqdn"
    Write-Host "    App (APK):   powershell -ExecutionPolicy Bypass -File tools\dev\android-apk.ps1 -BaseUrl https://$Fqdn/"
    Write-Host "    Status:      powershell -ExecutionPolicy Bypass -File tools\deploy\azure-deploy.ps1 -Action status"
    Write-Host "    Save credit: powershell -ExecutionPolicy Bypass -File tools\deploy\azure-deploy.ps1 -Action stop"
}

switch ($Action) {
    "deploy" {
        Initialize-Tools
        $subscription = Initialize-Azure
        $fqdn = Initialize-Vm $subscription
        if ($SkipBuild) {
            $jar = Get-ChildItem (Join-Path $RepoRoot "server\build\libs") -Filter "*.jar" -ErrorAction SilentlyContinue |
                Where-Object { $_.Name -notmatch "-plain" } | Sort-Object LastWriteTime -Descending | Select-Object -First 1
            if (-not $jar) { Stop-Dev "-SkipBuild was given but there is no jar in server\build\libs." }
            $jar = $jar.FullName
        } else {
            $jar = Build-Jar
        }
        Send-Release $fqdn $jar
        Start-Release $fqdn
        Show-Summary $fqdn
    }
    "status" {
        $state = Require-State
        Initialize-Tools
        $vm = Get-VmFqdn
        Write-Info "VM: $VmName in $($state.Location), $(if ($vm) { $vm.PowerState } else { 'not found' })"
        Write-Info "URL: https://$($state.Fqdn)/"
        Write-Info ("Health: " + $(if (Test-Https "https://$($state.Fqdn)/api/v1/ping") { "OK" } else { "no answer" }))
    }
    "logs" {
        $state = Require-State
        Initialize-Tools
        $null = Invoke-Remote $state.Fqdn "cd $RemoteDir && sudo docker compose ps && sudo docker compose logs --tail 120 server caddy"
    }
    "ssh" {
        $state = Require-State
        Initialize-Tools
        # Interactive: no BatchMode, so a terminal session opens. Type exit to come back.
        & ssh -i $KeyPath -o StrictHostKeyChecking=accept-new -o "UserKnownHostsFile=$KnownHosts" "$VmUser@$($state.Fqdn)"
    }
    "stop" {
        $state = Require-State
        Initialize-Tools
        Write-Info "Deallocating the VM: no compute charges while stopped; the data stays. Start it again with -Action start."
        $null = Invoke-Az @("vm", "deallocate", "-g", $ResourceGroup, "-n", $VmName)
        Write-Ok "Stopped"
    }
    "start" {
        $state = Require-State
        Initialize-Tools
        $null = Invoke-Az @("vm", "start", "-g", $ResourceGroup, "-n", $VmName)
        $deadline = (Get-Date).AddMinutes(5)
        while (-not (Test-Https "https://$($state.Fqdn)/api/v1/ping")) {
            if ((Get-Date) -gt $deadline) { Stop-Dev "Started, but HTTPS does not answer yet. Try '-Action status' in a minute." }
            Start-Sleep -Seconds 10
        }
        Write-Ok "Running: https://$($state.Fqdn)/"
    }
    "make-admin" {
        $state = Require-State
        if (-not $AdminEmail) { Stop-Dev "Give the account: -AdminEmail someone@cau.ac.kr" }
        if ($AdminEmail -notmatch '^[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+$') { Stop-Dev "That does not look like an e-mail address." }
        Initialize-Tools
        $sql = "UPDATE users SET role = 'ADMIN' WHERE email = '$AdminEmail';"
        $code = Invoke-Remote $state.Fqdn "cd $RemoteDir && sudo docker compose exec -T db psql -U campushangout -d campushangout -c `"$sql`""
        if ($code -ne 0) { Stop-Dev "Could not change the role. The admin feature (users.role) must be merged and deployed first." }
        Write-Ok "$AdminEmail is an admin now (UPDATE 1 above means it worked; UPDATE 0 means no such account)."
    }
    "remove" {
        $state = Require-State
        Initialize-Tools
        Write-Host "    This deletes the VM, its disk with all data (accounts, chats) and the public address." -ForegroundColor Yellow
        Write-Host "    It cannot be undone." -ForegroundColor Yellow
        if (-not (Confirm-Choice "Delete the resource group $ResourceGroup?")) { Write-Info "Nothing deleted."; return }
        $null = Invoke-Az @("group", "delete", "-n", $ResourceGroup, "--yes")
        Remove-Item -LiteralPath $StateFile -Force -ErrorAction SilentlyContinue
        Write-Ok "Deleted"
    }
}
