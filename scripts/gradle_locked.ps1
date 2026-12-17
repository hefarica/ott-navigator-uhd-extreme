# Serialized Gradle entry point for the shared AgentTeams workspace.
#
# Why: several teammates build the same Gradle project at once. Gradle's file locks
# protect some outputs, but the Kotlin incremental caches under <module>/build/kotlin
# are not safe against two concurrent compilations in the same project directory
# ("Storage ... already registered", "Could not delete ... caches-jvm"). This wrapper
# takes an exclusive cross-process lock in %TEMP% before invoking the wrapper, so only
# one Gradle build runs at a time in this workspace.
#
# Usage (from the workspace root):
#   pwsh -NoProfile -File app/port/scripts/gradle_locked.ps1 -Tasks ":app:testBaseDebugUnitTest"
#   pwsh -NoProfile -File app/port/scripts/gradle_locked.ps1 -Tasks ":module:shaders:testDebugUnitTest :app:assembleBaseDebug"
#
# Exit codes: the Gradle exit code; 3 when the lock could not be acquired in time.
#
# If a build still reports a Kotlin cache error while it holds the lock, it may run
#   .\app\port\gradlew.bat -p app\port --stop
# then delete only the ignored <module>\build\kotlin directory of the affected module
# and retry. Never delete tracked sources.

[CmdletBinding()]
param(
    [Parameter(Mandatory = $true)]
    [string]$Tasks,

    [int]$TimeoutSec = 1800,

    [string]$ExtraArguments = ""
)

$ErrorActionPreference = "Stop"

$repo = Split-Path -Parent $PSScriptRoot
$gradlew = Join-Path $repo "gradlew.bat"
if (-not (Test-Path $gradlew)) {
    Write-Error "gradlew.bat not found at $gradlew"
    exit 2
}

$lockPath = Join-Path $env:TEMP "uhd_gradle_build.lock"
$lock = $null
$sw = [System.Diagnostics.Stopwatch]::StartNew()
$waitedMs = 0

while ($null -eq $lock) {
    try {
        $lock = [System.IO.File]::Open(
            $lockPath,
            [System.IO.FileMode]::OpenOrCreate,
            [System.IO.FileAccess]::ReadWrite,
            [System.IO.FileShare]::None)
    }
    catch [System.IO.IOException] {
        Start-Sleep -Milliseconds 2000
        if ($sw.Elapsed.TotalSeconds -ge $TimeoutSec) {
            Write-Error "gradle lock timeout after ${TimeoutSec}s ($lockPath). Another build is still running; retry later."
            exit 3
        }
    }
}

$waitedMs = [int]$sw.Elapsed.TotalMilliseconds
try {
    Write-Host "GRADLE-LOCK acquired after ${waitedMs}ms; tasks: $Tasks"
    $taskList = $Tasks -split '\s+' | Where-Object { $_ -ne "" }
    $gradleArgs = @("-p", $repo) + $taskList
    if ($ExtraArguments -ne "") {
        $gradleArgs += ($ExtraArguments -split '\s+' | Where-Object { $_ -ne "" })
    }
    & $gradlew @gradleArgs
    $code = $LASTEXITCODE
}
finally {
    if ($null -ne $lock) { $lock.Close() }
    Write-Host "GRADLE-LOCK released; exit=$code"
}

exit $code
