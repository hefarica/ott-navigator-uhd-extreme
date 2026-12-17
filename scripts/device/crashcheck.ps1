#Requires -Version 5.1
<#
.SYNOPSIS
  Crash/ANR gate: the crash log buffer must be empty and lastanr must not name the app.

.DESCRIPTION
  Captures, into docs/devices/<target>/crashcheck-<stamp>/:

    crash-buffer.txt   `adb shell logcat -d -b crash`
    lastanr.txt        `adb shell dumpsys activity lastanr`
    exit-info.txt      `adb shell dumpsys activity exit-info <pkg>` (best effort)
    summary.json       parsed verdict

  The crash buffer counts as empty when it has no line other than the
  `--------- beginning of crash` banner. Any other line fails the check.
  When no device is online it exits 2 and prints the raw adb error.

.EXAMPLE
  pwsh -NoProfile -File app/port/scripts/device/crashcheck.ps1 -Target xiaomi-mitv-4k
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
  [string]$EvidenceRoot = ''
)

$ErrorActionPreference = 'Stop'

try {
  . "$PSScriptRoot\common.ps1"

  Write-Output '== crashcheck =='
  Write-Output ("timestamp : {0}" -f (Get-Date).ToString('o'))
  $adbPath = Resolve-AdbPath -Adb $Adb
  $device = Resolve-TargetDevice -AdbPath $adbPath -Target $Target -Serial $Serial `
    -SkipConnect:$SkipConnect -MiTvAddress $MiTvAddress -FireTvAddress $FireTvAddress `
    -ProbeTimeoutSeconds $ProbeTimeoutSeconds
  [void](Assert-PackageInstalled -AdbPath $adbPath -Serial $device.Serial)
  Write-Output ("target    : {0} serial={1} model={2}" -f $Target, $device.Serial, $device.Model)

  $evidenceDir = New-EvidenceDir -Target $Target -Kind 'crashcheck' -EvidenceRoot $EvidenceRoot
  Write-Output ("evidence  : {0}" -f $evidenceDir)

  $crash = Invoke-AdbShell -AdbPath $adbPath -Serial $device.Serial -ShellCommand 'logcat -d -b crash' -TimeoutMs 60000
  $crashText = ($crash.Output + $crash.Error).TrimEnd()
  [void](Save-EvidenceText -Path (Join-Path $evidenceDir 'crash-buffer.txt') -Text $crashText)
  $crashLines = @($crashText -split "`r?`n" | Where-Object {
      $_.Trim() -ne '' -and $_ -notmatch '^-+ beginning of'
    })
  Show-ResultBlock -Title 'logcat -b crash -d' -Text $crashText

  $anr = Get-LastAnrDump -AdbPath $adbPath -Serial $device.Serial
  $anrText = ($anr.Raw + $anr.Error).TrimEnd()
  [void](Save-EvidenceText -Path (Join-Path $evidenceDir 'lastanr.txt') -Text $anrText)
  $anrNamesApp = [bool]($anrText -match [regex]::Escape($script:HarnessPackage))
  Show-ResultBlock -Title 'dumpsys activity lastanr' -Text $anrText

  $exitInfo = Invoke-AdbShell -AdbPath $adbPath -Serial $device.Serial -ShellCommand "dumpsys activity exit-info $($script:HarnessPackage)" -TimeoutMs 60000
  $exitText = ($exitInfo.Output + $exitInfo.Error).TrimEnd()
  [void](Save-EvidenceText -Path (Join-Path $evidenceDir 'exit-info.txt') -Text $exitText)

  $gates = New-Object System.Collections.Generic.List[string]
  if ($crash.TimedOut) { $gates.Add('logcat -b crash -d timed out') }
  if ($crashLines.Count -gt 0) { $gates.Add(("crash buffer is not empty ({0} line(s))" -f $crashLines.Count)) }
  if ($anrNamesApp) { $gates.Add('dumpsys activity lastanr names the app') }

  $verdict = 'PASS'
  if ($gates.Count -gt 0) { $verdict = 'FAIL' }
  $summary = [ordered]@{
    kind         = 'crashcheck'
    at           = (Get-Date).ToString('o')
    target       = $Target
    serial       = $device.Serial
    model        = $device.Model
    crashLines   = $crashLines.Count
    crashEmpty   = ($crashLines.Count -eq 0)
    anrNamesApp  = $anrNamesApp
    gates        = @($gates)
    verdict      = $verdict
    evidenceDir  = $evidenceDir
  }
  [void](Save-EvidenceJson -Path (Join-Path $evidenceDir 'summary.json') -Object $summary)

  Write-Output ''
  if ($gates.Count -gt 0) {
    Write-Output 'RESULT: CRASHCHECK FAIL'
    foreach ($g in $gates) { Write-Output ("  gate: " + $g) }
    exit 2
  }
  Write-Output 'RESULT: CRASHCHECK PASS  crash buffer empty, lastanr does not name the app'
  Write-Output ("evidence  : {0}" -f $evidenceDir)
  exit 0
} catch {
  Write-Output ("ERROR: " + $_.Exception.Message)
  exit 2
}
