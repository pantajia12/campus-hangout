<#
.SYNOPSIS
    Lets phones on the same Wi-Fi reach the dev server (Windows Firewall rule for one TCP port).
.DESCRIPTION
    Needs administrator rights; Windows asks for them. The rule applies to Private and Domain networks only.
    If Windows treats your Wi-Fi as "Public", switch it to "Private" (Settings > Network & internet)
    or use the deployed server instead. Remove the rule again with -Remove.
.EXAMPLE
    powershell -ExecutionPolicy Bypass -File tools\dev\allow-phone-access.ps1
.EXAMPLE
    powershell -ExecutionPolicy Bypass -File tools\dev\allow-phone-access.ps1 -Remove
#>
param(
    [int]$Port = 8080,
    [switch]$Remove
)

$ruleName = "Campus Hangout dev server (TCP $Port)"
$identity = [Security.Principal.WindowsPrincipal][Security.Principal.WindowsIdentity]::GetCurrent()
$isAdmin = $identity.IsInRole([Security.Principal.WindowsBuiltInRole]::Administrator)

if (-not $isAdmin) {
    Write-Host "Asking Windows for administrator rights..."
    $elevatedArgs = @("-NoProfile", "-ExecutionPolicy", "Bypass", "-File", "`"$PSCommandPath`"", "-Port", "$Port")
    if ($Remove) { $elevatedArgs += "-Remove" }
    Start-Process -FilePath "powershell.exe" -Verb RunAs -ArgumentList $elevatedArgs -Wait
    exit
}

if ($Remove) {
    Remove-NetFirewallRule -DisplayName $ruleName -ErrorAction SilentlyContinue
    Write-Host "Removed the firewall rule '$ruleName' (if it existed)."
} elseif (Get-NetFirewallRule -DisplayName $ruleName -ErrorAction SilentlyContinue) {
    Write-Host "The firewall rule '$ruleName' already exists."
} else {
    New-NetFirewallRule -DisplayName $ruleName -Direction Inbound -Protocol TCP -LocalPort $Port -Action Allow -Profile Private, Domain | Out-Null
    Write-Host "Added the firewall rule '$ruleName' for Private and Domain networks."
    Write-Host "If your Wi-Fi is 'Public' in Windows, phones still cannot connect (switch it to 'Private')."
}
Start-Sleep -Seconds 5
