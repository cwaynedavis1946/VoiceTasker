# restart_server.ps1, version 1.12. Part of Voice Tasker.
#
# Stops any running copy of voicetasker_server.py, starts it again, and waits until it answers.
# Use it after replacing voicetasker_server.py, so an old copy cannot keep answering.
#
# It uses the scheduled task that starts voicetasker_server.py, whatever the task is called. Without a task it
# starts the server directly.
#
# Run it from this folder:  powershell -ExecutionPolicy Bypass -File .\restart_server.ps1

Write-Host "restart_server, version 1.12"
$here = Split-Path -Parent $MyInvocation.MyCommand.Path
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

Stop-Server

$tasks = @(Find-VoiceTasks)
if ($tasks.Count -gt 1) {
    Write-Host "Note: $($tasks.Count) scheduled tasks start voicetasker_server.py: $(($tasks | ForEach-Object { $_.TaskName }) -join ', ')"
    Write-Host "Keep one and disable the others in Task Scheduler."
}
if ($tasks.Count -eq 0 -and @(Find-VoiceTasks "plex_voice.py").Count -gt 0) {
    Write-Host "The scheduled task still starts the old server, plex_voice.py. Run install_server.ps1 in this folder"
    Write-Host "to change over to the new one."
}
$started = $false
$task = $tasks | Where-Object { $_.State -ne "Disabled" } | Select-Object -First 1
if ($task) {
    try {
        $task | Start-ScheduledTask -ErrorAction Stop
        Write-Host "Started the scheduled task '$($task.TaskName)'."
        $started = $true
    } catch {
        Write-Host "Could not start the scheduled task '$($task.TaskName)': $($_.Exception.Message)"
    }
}
if (-not $started) {
    Write-Host "Starting the server directly. It will not start by itself after a restart of the PC;"
    Write-Host "run install_server.ps1 to set that up."
    Start-Process -FilePath "py" -ArgumentList "voicetasker_server.py" -WorkingDirectory $here -WindowStyle Hidden
}
Wait-Server
