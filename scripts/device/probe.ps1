#Requires -Version 5.1
<#
.SYNOPSIS
  Cold-start the app and capture the device-side facts the compatibility matrix needs.

.DESCRIPTION
  Captured with real adb output only, into docs/devices/<target>/probe-<stamp>/:

    am-start.txt             `adb shell am start -W -n <pkg>/.MainActivity` (after force-stop)
    getprop.txt              full `adb shell getprop`
    getprop-filtered.txt     host-side filter for model/manufacturer (the findstr equivalent)
    getprop-keys.txt         the keys this harness relies on, name = value (or <absent>)
    media.codec.txt          `adb shell dumpsys media.codec`
    media.audio_flinger.txt  `adb shell dumpsys media.audio_flinger`
    meminfo.txt              `adb shell dumpsys meminfo <pkg>`
    thermalservice.txt       `adb shell dumpsys thermalservice`
    lastanr.txt              `adb shell dumpsys activity lastanr`
    summary.json             parsed identity, start timings, sizes

  No value is invented: a key the device does not expose is written as <absent>.

.EXAMPLE
  pwsh -NoProfile -File app/port/scripts/device/probe.ps1 -Target xiaomi-mitv-4k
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
  [int]$DumpsysTimeoutSeconds = 60,
  [string]$EvidenceRoot = ''
)

$ErrorActionPreference = 'Stop'

$Keys = @(
  'ro.product.model',
  'ro.product.manufacturer',
  'ro.product.brand',
  'ro.product.device',
  'ro.build.version.name',
  'ro.build.version.release',
  'ro.build.version.sdk',
  'ro.build.version.codename',
  'ro.build.fingerprint',
  'ro.product.cpu.abi',
  'ro.product.cpu.abilist',
  'ro.board.platform',
  'ro.hardware',
  'ro.build.characteristics'
)

try {
  . "$PSScriptRoot\common.ps1"

  Write-Output '== probe =='
  Write-Output ("timestamp : {0}" -f (Get-Date).ToString('o'))
  $adbPath = Resolve-AdbPath -Adb $Adb
  $device = Resolve-TargetDevice -AdbPath $adbPath -Target $Target -Serial $Serial `
    -SkipConnect:$SkipConnect -MiTvAddress $MiTvAddress -FireTvAddress $FireTvAddress `
    -ProbeTimeoutSeconds $ProbeTimeoutSeconds
  Write-Output ("target    : {0} serial={1} model={2} sdk={3}" -f $Target, $device.Serial, $device.Model, $device.Sdk)

  [void](Assert-PackageInstalled -AdbPath $adbPath -Serial $device.Serial)

  $evidenceDir = New-EvidenceDir -Target $Target -Kind 'probe' -EvidenceRoot $EvidenceRoot
  Write-Output ("evidence  : {0}" -f $evidenceDir)

  # 1. Cold start (force-stop then am start -W).
  $start = Start-AppCold -AdbPath $adbPath -Serial $device.Serial -TimeoutMs 60000
  $startText = ($start.Output + $start.Error).TrimEnd()
  [void](Save-EvidenceText -Path (Join-Path $evidenceDir 'am-start.txt') -Text $startText)
  Show-ResultBlock -Title 'am start -W' -Text $startText

  $startOk = ($startText -match 'Status:\s*ok')
  $totalTimeMs = $null
  $m = [regex]::Match($startText, 'TotalTime:\s*(\d+)')
  if ($m.Success) { $totalTimeMs = [int]$m.Groups[1].Value }
  $waitTimeMs = $null
  $m = [regex]::Match($startText, 'WaitTime:\s*(\d+)')
  if ($m.Success) { $waitTimeMs = [int]$m.Groups[1].Value }

  # Give the first frame a moment, then capture device facts.
  Start-Sleep -Milliseconds 1500

  # 2. getprop, full and filtered.
  $props = Get-DevicePropsAll -AdbPath $adbPath -Serial $device.Serial
  [void](Save-EvidenceText -Path (Join-Path $evidenceDir 'getprop.txt') -Text $props.Raw)
  $filtered = @($props.Raw -split "`r?`n" | Where-Object { $_ -match '(?i)model|manufacturer' })
  [void](Save-EvidenceText -Path (Join-Path $evidenceDir 'getprop-filtered.txt') -Text ($filtered -join [Environment]::NewLine))
  Show-ResultBlock -Title 'getprop | findstr model manufacturer' -Text ($filtered -join [Environment]::NewLine)

  $keyLines = New-Object System.Collections.Generic.List[string]
  $keyValues = @{}
  foreach ($key in $Keys) {
    $value = Get-PropValue $props.Props $key
    if ($value) { $keyValues[$key] = $value; $keyLines.Add("$key = $value") }
    else { $keyLines.Add("$key = <absent>") }
  }
  [void](Save-EvidenceText -Path (Join-Path $evidenceDir 'getprop-keys.txt') -Text ($keyLines -join [Environment]::NewLine))

  # 3. dumpsys captures.
  $dumpsysMs = [Math]::Max(5000, $DumpsysTimeoutSeconds * 1000)
  $dumpsysTargets = [ordered]@{
    'media.codec.txt'         = 'dumpsys media.codec'
    'media.audio_flinger.txt' = 'dumpsys media.audio_flinger'
    'meminfo.txt'             = "dumpsys meminfo $($script:HarnessPackage)"
    'thermalservice.txt'      = 'dumpsys thermalservice'
    'lastanr.txt'             = 'dumpsys activity lastanr'
  }
  $captures = [ordered]@{}
  foreach ($file in $dumpsysTargets.Keys) {
    $command = $dumpsysTargets[$file]
    $run = Invoke-AdbShell -AdbPath $adbPath -Serial $device.Serial -ShellCommand $command -TimeoutMs $dumpsysMs
    $text = ($run.Output + $run.Error).TrimEnd()
    [void](Save-EvidenceText -Path (Join-Path $evidenceDir $file) -Text $text)
    $captures[$file] = [ordered]@{ command = ("adb shell " + $command); exit = $run.ExitCode; timedOut = $run.TimedOut; chars = $text.Length }
    Write-Output ("  {0,-26} {1,8} chars  exit={2} timedOut={3}" -f $file, $text.Length, $run.ExitCode, $run.TimedOut)
  }

  # 4. Memory totals from the meminfo capture (parsed from the real text above).
  $meminfoText = Get-Content -LiteralPath (Join-Path $evidenceDir 'meminfo.txt') -Raw
  $pssKb = $null
  $rssKb = $null
  foreach ($line in ($meminfoText -split "`r?`n")) {
    if ($line -match 'TOTAL PSS:\s+(\d+)') { $pssKb = [int]$Matches[1] }
    if ($line -match 'TOTAL RSS:\s+(\d+)') { $rssKb = [int]$Matches[1] }
  }
  $thermalStatus = ''
  foreach ($line in ((Get-Content -LiteralPath (Join-Path $evidenceDir 'thermalservice.txt') -Raw) -split "`r?`n")) {
    if ($line -match 'Thermal Status:\s*(\S+)') { $thermalStatus = $Matches[1]; break }
    if ($line -match 'Current thermal status:\s*(\S+)') { $thermalStatus = $Matches[1]; break }
  }

  $summary = [ordered]@{
    kind          = 'probe'
    at            = (Get-Date).ToString('o')
    target        = $Target
    serial        = $device.Serial
    model         = $device.Model
    manufacturer  = $device.Manufacturer
    sdk           = $device.Sdk
    coldStartOk   = $startOk
    totalTimeMs   = $totalTimeMs
    waitTimeMs    = $waitTimeMs
    props         = $keyValues
    pssKb         = $pssKb
    rssKb         = $rssKb
    thermalStatus = $thermalStatus
    captures      = $captures
    evidenceDir   = $evidenceDir
    ok            = $startOk
  }
  [void](Save-EvidenceJson -Path (Join-Path $evidenceDir 'summary.json') -Object $summary)

  if (-not $startOk) {
    throw "Cold start did not report 'Status: ok'.`nraw am start output:`n$startText"
  }

  Write-Output ("RESULT: PROBE OK  model={0} sdk={1} start={2} ms" -f $device.Model, $device.Sdk, $totalTimeMs)
  Write-Output ("evidence  : {0}" -f $evidenceDir)
  exit 0
} catch {
  Write-Output ("ERROR: " + $_.Exception.Message)
  exit 2
}
