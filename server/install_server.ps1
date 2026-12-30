# install_server.ps1, version 1.12. Part of Voice Tasker.
#
# Sets up Voice Tasker Server on this PC:
#   1. checks that Python is installed and installs the two libraries it needs
#   2. saves your settings (Plex token, voice key, listening address) as Windows environment variables
#   3. creates a scheduled task, "Voice Tasker Server", that starts the server when you log on, and starts it now
#   4. adds a Windows Firewall rule, "Voice Tasker Server", that lets your Tailscale devices (and no others) reach it
#   5. if version 1.10 or earlier (plex_voice.py) is set up, changes over from it: copies aliases.json, takes over
#      when its task starts, and removes its task and firewall rule. It leaves the old folder alone.
# Windows asks for permission once, for steps 3 to 5.
#
# Run it from this folder:  powershell -ExecutionPolicy Bypass -File .\install_server.ps1
# It changes nothing else. Run it again any time to change a setting.

param([switch]$AdminPart, [string]$ForUser, [string]$Python, [int]$FirewallPort)   # used only when it asks Windows for permission

$here = Split-Path -Parent $MyInvocation.MyCommand.Path
$taskName = "Voice Tasker Server"
$oldName = "Plex Voice"          # the firewall rule before version 1.11

# When there is a task from before version 1.11, the new one starts at the same moments ($old).
function Register-VoiceTask($user, $program, $old) {
    $action    = New-ScheduledTaskAction -Execute $program -Argument "voicetasker_server.py" -WorkingDirectory $here
    $trigger   = @(New-ScheduledTaskTrigger -AtLogOn -User $user)
    $principal = New-ScheduledTaskPrincipal -UserId $user -LogonType Interactive -RunLevel Limited
    $settings  = New-ScheduledTaskSettingsSet -RestartCount 5 -RestartInterval (New-TimeSpan -Minutes 1) `
                 -ExecutionTimeLimit ([TimeSpan]::Zero) -StartWhenAvailable `
                 -AllowStartIfOnBatteries -DontStopIfGoingOnBatteries
    $about     = "Starts Voice Tasker Server"
    if ($old) {
        # With the same account and triggers. This fails when the old task has a Windows password saved with it.
        try {
            Register-ScheduledTask -TaskName $taskName -Action $action -Trigger $old.Triggers -Principal $old.Principal `
                -Settings $settings -Description $about -Force -ErrorAction Stop | Out-Null
            return
        } catch { $trigger = @($old.Triggers) + $trigger }     # so: the same triggers, and also at log-on
    }
    Register-ScheduledTask -TaskName $taskName -Action $action -Trigger $trigger -Principal $principal `
        -Settings $settings -Description $about -Force -ErrorAction Stop | Out-Null
}

function Test-Firewall { [bool](Get-NetFirewallRule -DisplayName $taskName -ErrorAction SilentlyContinue) }

if (-not $AdminPart) { Write-Host "install_server, version 1.12" }
$savedPort = [Environment]::GetEnvironmentVariable("PORT", "User")
$port = if ($savedPort) { [int]$savedPort } elseif ($env:PORT) { [int]$env:PORT } else { 5055 }
$logFile = Join-Path $here "voicetasker_server.log"

# ---- shared by install_server.ps1 and restart_server.ps1 ----

# Scheduled tasks that start the server, whatever they are called. Before version 1.11 its file was plex_voice.py.
function Find-VoiceTasks($file = "voicetasker_server.py") {
    @(Get-ScheduledTask -ErrorAction SilentlyContinue | Where-Object {
        $found = $false
        foreach ($a in $_.Actions) {
            if ("$($a.Execute) $($a.Arguments)" -like "*$file*") { $found = $true }
        }
        $found
    })
}

# The process answering on the server's port, if any. Task Manager shows it only as "Python".
function Get-Listener {
    Get-NetTCPConnection -LocalPort $port -State Listen -ErrorAction SilentlyContinue |
        Select-Object -ExpandProperty OwningProcess -Unique
}

# Stops every running copy. Looks at the port as well as the command line, because Windows hides the
# command line of a program that was started with administrator rights.
function Stop-Server {
    foreach ($t in @(Find-VoiceTasks) + @(Find-VoiceTasks "plex_voice.py")) {
        if ($t.State -eq "Running") { $t | Stop-ScheduledTask -ErrorAction SilentlyContinue }
    }
    Start-Sleep -Seconds 1
    $ids = @(Get-CimInstance Win32_Process |
        Where-Object { $_.Name -like "py*" -and ($_.CommandLine -like "*voicetasker_server.py*" -or $_.CommandLine -like "*plex_voice.py*") } |
        ForEach-Object { $_.ProcessId })
    $ids += @(Get-Listener)
    foreach ($id in ($ids | Where-Object { $_ } | Select-Object -Unique)) {
        $p = Get-Process -Id $id -ErrorAction SilentlyContinue
        if (-not $p) { continue }
        if ($p.ProcessName -notlike "py*") {
            Write-Host "Port $port is being used by another program: $($p.ProcessName) (process $id)."
            Write-Host "Close it, or set PORT to another number, then run this again."
            exit 1
        }
        try {
            Stop-Process -Id $id -Force -ErrorAction Stop
            Write-Host "Stopped the running server (process $id)."
        } catch {
            Write-Host "Could not stop process ${id}: $($_.Exception.Message)"
            Write-Host "Open PowerShell with 'Run as administrator' and run this again."
            exit 1
        }
    }
    Start-Sleep -Seconds 2
}

# Waits until the server answers. It reads your whole music library first, which can take a minute.
function Wait-Server {
    Write-Host "Waiting for the server. It reads your music library first, so this can take a minute" -NoNewline
    for ($i = 0; $i -lt 60; $i++) {
        $id = Get-Listener | Select-Object -First 1
        if ($id) {
            Write-Host ""
            Write-Host "The server is RUNNING (process $id, port $port). Task Manager lists it as Python."
            $line = Get-Content $logFile -ErrorAction SilentlyContinue | Select-String " listening on " | Select-Object -Last 1
            if ($line) { Write-Host "Log: $line" } else { Write-Host "To see its version, look in $logFile" }
            return
        }
        Write-Host "." -NoNewline
        Start-Sleep -Seconds 2
    }
    Write-Host ""
    Write-Host "The server is NOT answering after two minutes. The last lines of the log:"
    Get-Content $logFile -Tail 5 -ErrorAction SilentlyContinue | ForEach-Object { Write-Host "  $_" }
    Write-Host "To see the error itself, run:  py voicetasker_server.py"
    exit 1
}

# ---- end of the shared part ----

# The part that needs permission. The script starts itself again with -AdminPart to do only this.
if ($AdminPart) {
    try {
        $oldTasks = @(Find-VoiceTasks "plex_voice.py")
        if ($Python) {
            $old = $oldTasks | Where-Object { $_.State -ne "Disabled" } | Select-Object -First 1
            Register-VoiceTask $ForUser $Python $old
        }
        # Only now that the new task is there (an error above skips this), so there is always one that works.
        foreach ($t in $oldTasks) { $t | Unregister-ScheduledTask -Confirm:$false -ErrorAction Stop }
        if (-not (Test-Firewall)) {
            New-NetFirewallRule -DisplayName $taskName -Direction Inbound -Protocol TCP -LocalPort $FirewallPort `
                -RemoteAddress 100.64.0.0/10 -Action Allow -ErrorAction Stop | Out-Null
        }
        Get-NetFirewallRule -DisplayName $oldName -ErrorAction SilentlyContinue | Remove-NetFirewallRule
        exit 0
    } catch { Write-Host $_.Exception.Message; Read-Host "Press Enter to close"; exit 1 }
}

function Ask($question, $current, $hide = $false) {
    if ($current) {
        $shown = if ($hide) { "already set" } else { $current }
        $answer = Read-Host "$question [press Enter for: $shown]"
    } else {
        $answer = Read-Host $question
    }
    if ([string]::IsNullOrWhiteSpace($answer)) { return $current }
    return $answer.Trim()
}

Write-Host ""
Write-Host "Voice Tasker Server setup"
Write-Host "-------------------------"

# 1. Python and libraries
if (-not (Get-Command py -ErrorAction SilentlyContinue)) {
    Write-Host "Python (the 'py' launcher) was not found."
    Write-Host "Install Python 3 from https://www.python.org/downloads/ and run this again."
    exit 1
}
Write-Host "Installing the libraries..."
& py -m pip install -r (Join-Path $here "requirements.txt")
if ($LASTEXITCODE -ne 0) {
    Write-Host "Installing the libraries failed. Read the messages above."
    exit 1
}

# 2. Settings
Write-Host ""
Write-Host "Your Plex token is a password for your Plex account. See docs/INSTALL.md for how to find it."
Write-Host "What you type here is visible on screen."
$token = Ask "Plex token" ([Environment]::GetEnvironmentVariable("PLEX_TOKEN", "User")) $true
if (-not $token) { Write-Host "A Plex token is required."; exit 1 }

$key = [Environment]::GetEnvironmentVariable("VOICE_KEY", "User")
$ranBefore = [bool]$key
if ($ranBefore) {
    $key = Ask "Voice key" $key $true
} else {
    $key = (& py -c "import secrets; print(secrets.token_urlsafe(24))").Trim()
    $typed = Read-Host "Voice key, the password the phone will send [press Enter and I will make one up]"
    if (-not [string]::IsNullOrWhiteSpace($typed)) { $key = $typed.Trim() }
}

$tailscale = $null
$ts = Get-Command tailscale -ErrorAction SilentlyContinue | Select-Object -First 1 -ExpandProperty Source
if (-not $ts -and (Test-Path "C:\Program Files\Tailscale\tailscale.exe")) { $ts = "C:\Program Files\Tailscale\tailscale.exe" }
if ($ts) { $tailscale = & $ts ip -4 | Select-Object -First 1 }
$bind = [Environment]::GetEnvironmentVariable("BIND_ADDRESS", "User")
if (-not $bind) { $bind = if ($ranBefore -or -not $tailscale) { "all" } else { $tailscale } }
if ($bind -eq "0.0.0.0") { $bind = "all" }
Write-Host ""
Write-Host "Who may connect to the server?"
if ($tailscale) { Write-Host "  $tailscale  = only your Tailscale devices (safer; this is the PC's Tailscale address)" }
else { Write-Host "  (Tailscale was not found or is not running. Start it and run this again for the safer choice.)" }
Write-Host "  all  = any device on this PC's networks that knows the voice key"
$bind = Ask "Type one of these" $bind

$musicDefault = [Environment]::GetEnvironmentVariable("PLEX_MUSIC", "User")
# An address here is an answer to the question above, typed one question too late.
$address = '^[\d. ]+$|\.ts\.net$'
if (-not $musicDefault -or $musicDefault -match $address) { $musicDefault = "Music" }
Write-Host ""
Write-Host "What is your music library called in Plex? It is the name in the list on the left in Plex, usually Music."
$music = Ask "Library name" $musicDefault
while ($music -match $address -or $music -eq "all") {
    Write-Host "That looks like an answer to the question before. Type the name of the library, not an address."
    $music = Ask "Library name" $musicDefault
}

[Environment]::SetEnvironmentVariable("PLEX_TOKEN", $token, "User")
[Environment]::SetEnvironmentVariable("VOICE_KEY", $key, "User")
[Environment]::SetEnvironmentVariable("BIND_ADDRESS", $(if ($bind -eq "all") { $null } else { $bind }), "User")
if ($music) { [Environment]::SetEnvironmentVariable("PLEX_MUSIC", $music, "User") }
Write-Host "Settings saved."

# 3. Scheduled task. If one already starts voicetasker_server.py, keep it: two would start two servers.
$oldTasks = @(Find-VoiceTasks "plex_voice.py")
$oldFolder = $oldTasks | ForEach-Object { $_.Actions } | ForEach-Object { "$($_.WorkingDirectory)".Trim('"') } |
    Where-Object { $_ } | Select-Object -First 1
if ($oldTasks.Count -gt 0) {
    Write-Host ""
    Write-Host "Found the earlier server, plex_voice.py. Changing over from it."
}
Stop-Server
if (-not $oldFolder -and (Test-Path "C:\PlexVoice")) { $oldFolder = "C:\PlexVoice" }
if ($oldFolder -and $oldFolder.TrimEnd("\") -ne $here) {
    $oldAliases = Join-Path $oldFolder "aliases.json"
    if ((Test-Path $oldAliases) -and -not (Test-Path (Join-Path $here "aliases.json"))) {
        Copy-Item $oldAliases $here
        Write-Host "Copied your aliases.json from $oldFolder."
    }
} else { $oldFolder = $null }
$python = (& py -c "import sys; print(sys.executable)").Trim()
$pythonw = $python -replace "python\.exe$", "pythonw.exe"
if (-not (Test-Path $pythonw)) { $pythonw = $python }

$existing = @(Find-VoiceTasks)
$taskProblem = $false
if ($existing.Count -gt 0) {
    $names = ($existing | ForEach-Object { "'$($_.TaskName)'" }) -join ", "
    Write-Host "Already set up to start automatically by the scheduled task $names. Keeping it."
    foreach ($t in $existing) {
        $where = ($t.Actions | ForEach-Object { "$($_.Arguments) $($_.WorkingDirectory)" }) -join " "
        if ($where -notlike "*$here*") {
            Write-Host "WARNING: '$($t.TaskName)' does not seem to use this folder ($here). It says: $where"
            Write-Host "If that is an old copy, delete the task in Task Scheduler and run this again."
        }
    }
    if ($existing.Count -gt 1) { Write-Host "Keep only one of these; disable the others in Task Scheduler." }
}

$needTask = $existing.Count -eq 0
if ($needTask -or $oldTasks.Count -gt 0 -or -not (Test-Firewall)) {
    Write-Host ""
    Write-Host "Windows will now ask for permission, once, so the server can start at log-on and your"
    Write-Host "Tailscale devices can get through Windows Firewall. Choose Yes."
    $admin = "-NoProfile -ExecutionPolicy Bypass -File `"$($MyInvocation.MyCommand.Path)`" -AdminPart -FirewallPort $port"
    if ($needTask) { $admin += " -ForUser `"$env:USERDOMAIN\$env:USERNAME`" -Python `"$pythonw`"" }
    try { Start-Process powershell -Verb RunAs -Wait -ErrorAction Stop -ArgumentList $admin }
    catch { Write-Host "Permission was not given." }
    if ($needTask) {
        if (@(Find-VoiceTasks).Count -gt 0) {
            $starts = if ($oldTasks.Count -gt 0) { "starts when the old one did" } else { "starts at log-on" }
            Write-Host "Created the scheduled task '$taskName' ($starts)."
        } else {
            $taskProblem = $true
            Write-Host "Could NOT create the scheduled task."
        }
    }
    if ($oldTasks.Count -gt 0) {
        if (@(Find-VoiceTasks "plex_voice.py").Count -eq 0) { Write-Host "Removed the old scheduled task." }
        else { Write-Host "The old scheduled task is still there. Delete it in Task Scheduler: $(($oldTasks | ForEach-Object { $_.TaskName }) -join ', ')" }
    }
    if (Test-Firewall) { Write-Host "Windows Firewall lets your Tailscale devices in." }
    else { Write-Host "Could NOT add the firewall rule. If the phone cannot connect, see docs/TROUBLESHOOTING.md, 'Windows Firewall'." }
}

# Start it now, through the task when there is one, so it runs exactly as it will after a log-on.
$started = $false
$task = Find-VoiceTasks | Where-Object { $_.State -ne "Disabled" } | Select-Object -First 1
if ($task) {
    try { $task | Start-ScheduledTask -ErrorAction Stop; $started = $true }
    catch { Write-Host "Could not start the task: $($_.Exception.Message)" }
}
if (-not $started) { Start-Process -FilePath $pythonw -ArgumentList "voicetasker_server.py" -WorkingDirectory $here }
Wait-Server
if ($taskProblem) {
    Write-Host ""
    Write-Host "The server runs now, but will not start by itself at log-on. Run this again to retry,"
    Write-Host "or create the task by hand (docs/SERVER.md, 'Start automatically')."
}

$address = if ($tailscale) { $tailscale } elseif ($bind -ne "all") { $bind } else { "100.x.y.z (run: tailscale ip -4)" }
Write-Host ""
Write-Host "WRITE THESE DOWN. They go into the Voice Tasker settings on the phone:"
Write-Host "  Your PC's Tailscale address:   $address"
Write-Host "  Voice key:                     $key"
Write-Host "The voice key is a password: do not post this window anywhere."
Write-Host ""
Write-Host "To test, with Tailscale connected on the phone, open this in the phone's browser:"
Write-Host "  http://$(if ($tailscale) { $tailscale } else { 'YOUR-TAILSCALE-ADDRESS' }):${port}/said"
Write-Host "'The voice key is wrong' is the RIGHT answer there: it means the phone reached the server."
if ($oldFolder -and (Test-Path $oldFolder)) {
    Write-Host ""
    Write-Host "The old folder, $oldFolder, is not used any more. Delete it when the new server has worked for a while."
}
