# start_at_boot.ps1, version 1.12. Part of Voice Tasker.
#
# Makes the server start when the PC starts, before anyone signs in. (install_server.ps1 makes it start when you sign in.)
# Run install_server.ps1 first. Windows needs your password for this; it goes to Windows only, and is not shown or kept here.
#
#   powershell -ExecutionPolicy Bypass -File .\start_at_boot.ps1

param([string]$ForUser = "")

$taskName = "Voice Tasker Server"

$me = [Security.Principal.WindowsPrincipal][Security.Principal.WindowsIdentity]::GetCurrent()
if (-not $me.IsInRole([Security.Principal.WindowsBuiltInRole]::Administrator)) {
    Write-Host "Windows will ask for permission, and then a new window opens."
    Start-Process powershell -Verb RunAs -ArgumentList "-NoProfile -ExecutionPolicy Bypass -File `"$PSCommandPath`" -ForUser `"$(whoami)`""
    exit
}
if (-not $ForUser) { $ForUser = whoami }

$old = Get-ScheduledTask -TaskName $taskName -ErrorAction SilentlyContinue
if (-not $old) {
    Write-Host "There is no scheduled task '$taskName' yet. Run install_server.ps1 first."
    Read-Host "Press Enter to close"
    exit 1
}

Write-Host ""
Write-Host "Type the Windows password for $ForUser, not the PIN. With a Microsoft account, use that account's password."
$typed = Read-Host "Password" -AsSecureString
$password = (New-Object System.Management.Automation.PSCredential("x", $typed)).GetNetworkCredential().Password

try {
    if (-not $password) { throw "No password was typed." }
    # -Force replaces the task in one step. If Windows refuses the password, the old task stays as it was.
    Register-ScheduledTask -TaskName $taskName -Action $old.Actions -Trigger (New-ScheduledTaskTrigger -AtStartup) `
        -Settings $old.Settings -Description "Starts Voice Tasker Server" -User $ForUser -Password $password `
        -RunLevel Limited -Force -ErrorAction Stop | Out-Null
    $type = "$((Get-ScheduledTask -TaskName $taskName).Principal.LogonType)"
    if ($type -eq "Password") { Write-Host "Done. The server now starts with the PC, before anyone signs in. Restart the PC to try it." }
    else { Write-Host "The task was replaced, but Windows reports '$type' instead of 'Password'. It may still need you to sign in." }
} catch {
    Write-Host "It did not work, and the task is as it was before: $($_.Exception.Message)"
}
$password = $null
Read-Host "Press Enter to close"
