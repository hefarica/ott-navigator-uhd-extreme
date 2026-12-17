#Requires -Version 5.1
<#
.SYNOPSIS
  Settings integrity: snapshot app settings, force-stop, relaunch, and require an
  identical snapshot.

.DESCRIPTION
  Settings are read from the app's private storage with `run-as` (debug builds only).
  The snapshot covers the directories the app contract names for settings:

    shared_prefs/*              SharedPreferences XML files
    files/datastore/*           DataStore / Proto DataStore files
    files/test-settings.json    deterministic JSON export written by debug builds

  Each file is hashed on the device with `run-as <pkg> sha256sum` (md5sum fallback,
  host-side hash of `cat` for text files as the last resort). The check:

    1. launches the app and snapshots settings,
    2. `am force-stop <pkg>`, verifies the process is gone,
    3. relaunches, waits for the process,
    4. snapshots again and compares the file set and every hash.

  Identical = PASS. Any added/removed file or changed hash = FAIL with the diff.
  Encrypted profiles are bytes like any other: their hashes must survive the restart.
  When no device is online it exits 2 and prints the raw adb error.

.EXAMPLE
  pwsh -NoProfile -File app/port/scripts/device/settings-integrity.ps1 -Target xiaomi-mitv-4k
#>
[CmdletBinding()]
param(
  [string]$Target = 'xiaomi-mitv-4k',
  [string]$Serial = '',
  [string]$Adb = '',
  [string]$MiTvAddress = '192.168.1.2:5555',
  [string]$FireTvAddress = '',
  [switch]$SkipConnect,
  [int]$ProbeTimeoutSeconds = 20,
  [int]$RelaunchWaitSeconds = 8,
  [string]$EvidenceRoot = ''
)

$ErrorActionPreference = 'Stop'

function Get-RunAsListing {
  param([string]$AdbPath, [string]$Serial, [string]$Package, [string]$Directory)
  $run = Invoke-AdbShell -AdbPath $AdbPath -Serial $Serial -ShellCommand "run-as $Package ls $Directory" -TimeoutMs 20000
  return [pscustomobject]@{ Text = (($run.Output + $run.Error).TrimEnd()); Exit = $run.ExitCode }
}

function Get-FileHashOnDevice {
  param([string]$AdbPath, [string]$Serial, [string]$Package, [string]$DevicePath)
  foreach ($tool in 'sha256sum', 'md5sum') {
    $run = Invoke-AdbShell -AdbPath $AdbPath -Serial $Serial -ShellCommand "run-as $Package $tool $DevicePath" -TimeoutMs 20000
    $text = ($run.Output + $run.Error).Trim()
    if ($run.ExitCode -eq 0 -and $text -match '^([0-9a-fA-F]{32,64})') {
      return [pscustomobject]@{ Hash = $Matches[1].ToLowerInvariant(); Tool = $tool; Raw = $text }
    }
  }
  # Last resort for text settings files: read bytes through run-as and hash here.
  if ($DevicePath -match '\.(xml|json|preferences_pb)$') {
    $run = Invoke-AdbShell -AdbPath $AdbPath -Serial $Serial -ShellCommand "run-as $Package cat $DevicePath" -TimeoutMs 20000
    if ($run.ExitCode -eq 0) {
      $bytes = [System.Text.Encoding]::UTF8.GetBytes($run.Output)
      $sha = [System.Security.Cryptography.SHA256]::Create()
      $hash = ($sha.ComputeHash($bytes) | ForEach-Object { $_.ToString('x2') }) -join ''
      return [pscustomobject]@{ Hash = $hash; Tool = 'host-sha256-of-cat'; Raw = "(cat, $($bytes.Length) bytes)" }
    }
  }
  return [pscustomobject]@{ Hash = ''; Tool = ''; Raw = 'no hash tool produced output' }
}

function Get-SettingsSnapshot {
  param([string]$AdbPath, [string]$Serial, [string]$Package, [string]$Label)
  $paths = New-Object System.Collections.Generic.List[string]

  $shared = Get-RunAsListing -AdbPath $AdbPath -Serial $Serial -Package $Package -Directory 'shared_prefs'
  if ($shared.Exit -eq 0 -and $shared.Text -notmatch 'No such file|not debuggable|Permission denied') {
    foreach ($name in ($shared.Text -split "`r?`n")) {
      $n = $name.Trim()
      if ($n -and $n -notmatch '^total ') { $paths.Add("shared_prefs/$n") }
    }
  }

  $datastore = Get-RunAsListing -AdbPath $AdbPath -Serial $Serial -Package $Package -Directory 'files/datastore'
  if ($datastore.Exit -eq 0 -and $datastore.Text -notmatch 'No such file|Permission denied') {
    foreach ($name in ($datastore.Text -split "`r?`n")) {
      $n = $name.Trim()
      if ($n -and $n -notmatch '^total ' -and $n -notmatch '\.lock$') { $paths.Add("files/datastore/$n") }
    }
  }

  $files = Get-RunAsListing -AdbPath $AdbPath -Serial $Serial -Package $Package -Directory 'files'
  if ($files.Exit -eq 0 -and $files.Text -notmatch 'No such file|Permission denied') {
    foreach ($name in ($files.Text -split "`r?`n")) {
      $n = $name.Trim()
      if ($n -ieq 'test-settings.json') { $paths.Add("files/$n") }
    }
  }

  $entries = [ordered]@{}
  foreach ($p in ($paths | Sort-Object -Unique)) {
    $h = Get-FileHashOnDevice -AdbPath $AdbPath -Serial $Serial -Package $Package -DevicePath $p
    $entries[$p] = [ordered]@{ hash = $h.Hash; tool = $h.Tool; raw = $h.Raw }
  }
  return [pscustomobject]@{ Label = $Label; Entries = $entries; FileCount = $entries.Count; Discovery = [ordered]@{ sharedPrefs = $shared.Text; datastore = $datastore.Text; files = $files.Text } }
}

try {
  . "$PSScriptRoot\common.ps1"

  Write-Output '== settings-integrity =='
  Write-Output ("timestamp : {0}" -f (Get-Date).ToString('o'))
  $adbPath = Resolve-AdbPath -Adb $Adb
  $device = Resolve-TargetDevice -AdbPath $adbPath -Target $Target -Serial $Serial `
    -SkipConnect:$SkipConnect -MiTvAddress $MiTvAddress -FireTvAddress $FireTvAddress `
    -ProbeTimeoutSeconds $ProbeTimeoutSeconds
  [void](Assert-PackageInstalled -AdbPath $adbPath -Serial $device.Serial)
  Write-Output ("target    : {0} serial={1} model={2}" -f $Target, $device.Serial, $device.Model)

  $evidenceDir = New-EvidenceDir -Target $Target -Kind 'settings-integrity' -EvidenceRoot $EvidenceRoot
  Write-Output ("evidence  : {0}" -f $evidenceDir)

  # Make sure the app has run at least once, so its settings exist.
  $start1 = Start-AppCold -AdbPath $adbPath -Serial $device.Serial -TimeoutMs 60000
  $start1Text = ($start1.Output + $start1.Error).TrimEnd()
  if ($start1Text -notmatch 'Status:\s*ok') { throw "Initial cold start did not report 'Status: ok'.`nraw output:`n$start1Text" }
  Start-Sleep -Seconds 3

  $before = Get-SettingsSnapshot -AdbPath $adbPath -Serial $device.Serial -Package $script:HarnessPackage -Label 'before'
  [void](Save-EvidenceJson -Path (Join-Path $evidenceDir 'settings-before.json') -Object $before.Entries)
  Write-Output ("before    : {0} settings file(s)" -f $before.FileCount)

  if ($before.FileCount -eq 0) {
    throw ("No settings files found under shared_prefs/ or files/datastore/ and no files/test-settings.json.`n" +
      "The app contract keeps settings in those locations (debug build); raw run-as listings:`n" +
      ($before.Discovery | ConvertTo-Json -Depth 4))
  }

  # Force-stop and verify the process is gone.
  $stop = Invoke-AdbShell -AdbPath $adbPath -Serial $device.Serial -ShellCommand "am force-stop $($script:HarnessPackage)" -TimeoutMs 30000
  Start-Sleep -Seconds 2
  $afterStop = Test-AppProcessAlive -AdbPath $adbPath -Serial $device.Serial
  Write-Output ("force-stop: exit={0} pidof='{1}'" -f $stop.ExitCode, $afterStop.Pid)

  # Relaunch and wait for the process before snapshotting again.
  $start2 = Start-AppCold -AdbPath $adbPath -Serial $device.Serial -TimeoutMs 60000
  $start2Text = ($start2.Output + $start2.Error).TrimEnd()
  if ($start2Text -notmatch 'Status:\s*ok') { throw "Relaunch after force-stop did not report 'Status: ok'.`nraw output:`n$start2Text" }
  Start-Sleep -Seconds $RelaunchWaitSeconds

  $after = Get-SettingsSnapshot -AdbPath $adbPath -Serial $device.Serial -Package $script:HarnessPackage -Label 'after'
  [void](Save-EvidenceJson -Path (Join-Path $evidenceDir 'settings-after.json') -Object $after.Entries)
  Write-Output ("after     : {0} settings file(s)" -f $after.FileCount)

  # Compare file sets and hashes.
  $gates = New-Object System.Collections.Generic.List[string]
  $diffs = New-Object System.Collections.Generic.List[string]
  $beforeKeys = @($before.Entries.Keys)
  $afterKeys = @($after.Entries.Keys)
  foreach ($k in $beforeKeys) {
    if ($afterKeys -notcontains $k) { $diffs.Add("missing after relaunch: $k"); continue }
    $hb = $before.Entries[$k].hash
    $ha = $after.Entries[$k].hash
    if (-not $hb -or -not $ha) { $diffs.Add("no hash for ${k}: before='$hb' after='$ha'"); continue }
    if ($hb -ne $ha) { $diffs.Add("hash changed: $k ($hb -> $ha)") }
  }
  foreach ($k in $afterKeys) {
    if ($beforeKeys -notcontains $k) { $diffs.Add("new after relaunch: $k") }
  }
  if ($diffs.Count -gt 0) { $gates.Add(("settings differ after force-stop + relaunch ({0} difference(s))" -f $diffs.Count)) }
  [void](Save-EvidenceText -Path (Join-Path $evidenceDir 'diff.txt') -Text (($diffs -join [Environment]::NewLine)))

  $verdict = 'PASS'
  if ($gates.Count -gt 0) { $verdict = 'FAIL' }
  $summary = [ordered]@{
    kind            = 'settings-integrity'
    at              = (Get-Date).ToString('o')
    target          = $Target
    serial          = $device.Serial
    model           = $device.Model
    sdk             = $device.Sdk
    filesBefore     = $before.FileCount
    filesAfter      = $after.FileCount
    identical       = ($diffs.Count -eq 0)
    differences     = @($diffs)
    processGoneAfterForceStop = (-not $afterStop.Alive)
    gates           = @($gates)
    verdict         = $verdict
    evidenceDir     = $evidenceDir
  }
  [void](Save-EvidenceJson -Path (Join-Path $evidenceDir 'summary.json') -Object $summary)

  Write-Output ''
  if ($gates.Count -gt 0) {
    Write-Output 'RESULT: SETTINGS-INTEGRITY FAIL'
    foreach ($d in $diffs) { Write-Output ("  diff: " + $d) }
    exit 2
  }
  Write-Output ("RESULT: SETTINGS-INTEGRITY PASS  {0} file(s) identical across force-stop + relaunch" -f $before.FileCount)
  Write-Output ("evidence  : {0}" -f $evidenceDir)
  exit 0
} catch {
  Write-Output ("ERROR: " + $_.Exception.Message)
  exit 2
}
