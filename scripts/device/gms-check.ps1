#Requires -Version 5.1
<#
.SYNOPSIS
  Fire TV no-GMS gate plus launcher banner evidence.

.DESCRIPTION
  Run this on the Fire TV Stick 4K target. It proves, from device output only:

    1. the app cold-starts (`am start -W` -> Status: ok),
    2. no Google Play Services package is present
       (`pm list packages com.google.android.gms`, `pm path`, `dumpsys package`),
    3. the logcat slice since launch contains no GMS / GoogleApiAvailability /
       GooglePlayServices / Firebase reference (the app must not depend on GMS),
    4. a launcher screenshot is captured after HOME for banner review, and the
       APK's `android:banner` attribute is read locally with aapt2 when available.

  The banner is a visual deliverable: the screenshot is captured, and the manifest
  attribute is checked; whether the artwork looks right is a human review item.

  `-AllowGms` downgrades the GMS-presence failure to a recorded observation (for a
  generic Android target that legitimately has GMS). The Fire TV default is strict.

  The banner attribute is read from the BASE debug APK resolved for this device's
  ABI (t13 layout, via Resolve-HarnessApkPath); `-ApkPath` overrides it and
  `-SkipBannerAttrCheck` runs the on-device GMS gates only (no local APK needed).

  When no device is online it exits 2 and prints the raw adb error.

.EXAMPLE
  pwsh -NoProfile -File app/port/scripts/device/gms-check.ps1 -Target firetv-aftka
#>
[CmdletBinding()]
param(
  [string]$Target = 'firetv-aftka',
  [string]$Serial = '',
  [string]$Adb = '',
  [string]$MiTvAddress = '192.168.1.2:5555',
  [string]$FireTvAddress = '',
  [switch]$SkipConnect,
  [int]$ProbeTimeoutSeconds = 20,
  [string]$ApkPath = '',
  [string]$Aapt2 = '',
  [string]$Ffmpeg = '',
  [switch]$AllowGms,
  [switch]$SkipBannerAttrCheck,
  [string]$EvidenceRoot = ''
)

$ErrorActionPreference = 'Stop'

function Resolve-Aapt2Path {
  param([string]$Aapt2 = '')
  $candidates = New-Object System.Collections.Generic.List[string]
  if ($Aapt2) { $candidates.Add($Aapt2) }
  if ($env:AAPT2) { $candidates.Add($env:AAPT2) }
  if ($env:ANDROID_HOME) {
    foreach ($v in '36.0.0', '35.0.0', '34.0.0') { $candidates.Add((Join-Path $env:ANDROID_HOME "build-tools\$v\aapt2.exe")) }
  }
  if ($env:ANDROID_SDK_ROOT) {
    foreach ($v in '36.0.0', '35.0.0', '34.0.0') { $candidates.Add((Join-Path $env:ANDROID_SDK_ROOT "build-tools\$v\aapt2.exe")) }
  }
  foreach ($c in $candidates) {
    if ($c -and (Test-Path -LiteralPath $c -PathType Leaf)) { return (Resolve-Path -LiteralPath $c).Path }
  }
  return $null
}

try {
  . "$PSScriptRoot\common.ps1"

  Write-Output '== gms-check =='
  Write-Output ("timestamp : {0}" -f (Get-Date).ToString('o'))
  $adbPath = Resolve-AdbPath -Adb $Adb
  $ffmpegPath = $null
  try { $ffmpegPath = Resolve-FfmpegPath -Ffmpeg $Ffmpeg } catch { $ffmpegPath = $null }

  $device = Resolve-TargetDevice -AdbPath $adbPath -Target $Target -Serial $Serial `
    -SkipConnect:$SkipConnect -MiTvAddress $MiTvAddress -FireTvAddress $FireTvAddress `
    -ProbeTimeoutSeconds $ProbeTimeoutSeconds
  [void](Assert-PackageInstalled -AdbPath $adbPath -Serial $device.Serial)
  Write-Output ("target    : {0} serial={1} model={2} manufacturer={3} sdk={4}" -f $Target, $device.Serial, $device.Model, $device.Manufacturer, $device.Sdk)

  if (-not $SkipBannerAttrCheck.IsPresent) {
    if (-not $ApkPath) {
      $abiList = @(Get-DeviceAbiList -Device $device)
      try {
        $ApkPath = Resolve-HarnessApkPath -ApkPath '' -AbiList $abiList
        Write-Output ("apk       : {0}" -f $ApkPath)
      } catch {
        throw ("Cannot resolve the base debug APK for the banner-attribute check.`n" + $_.Exception.Message + "`nPass -ApkPath explicitly, or pass -SkipBannerAttrCheck to run the on-device GMS gates only.")
      }
    }
    if (-not (Test-Path -LiteralPath $ApkPath -PathType Leaf)) {
      throw "APK not found: $ApkPath (pass -ApkPath or -SkipBannerAttrCheck)."
    }
  }
  $apk = $null
  if (-not $SkipBannerAttrCheck.IsPresent) { $apk = Get-Item -LiteralPath $ApkPath }

  $evidenceDir = New-EvidenceDir -Target $Target -Kind 'gms-check' -EvidenceRoot $EvidenceRoot
  Write-Output ("evidence  : {0}" -f $evidenceDir)

  # 1. GMS package presence.
  $gmsList = Invoke-AdbShell -AdbPath $adbPath -Serial $device.Serial -ShellCommand 'pm list packages com.google.android.gms' -TimeoutMs 30000
  $gmsListText = ($gmsList.Output + $gmsList.Error).TrimEnd()
  [void](Save-EvidenceText -Path (Join-Path $evidenceDir 'pm-list-gms.txt') -Text $gmsListText)

  $gmsPath = Invoke-AdbShell -AdbPath $adbPath -Serial $device.Serial -ShellCommand 'pm path com.google.android.gms' -TimeoutMs 20000
  $gmsPathText = ($gmsPath.Output + $gmsPath.Error).TrimEnd()
  [void](Save-EvidenceText -Path (Join-Path $evidenceDir 'pm-path-gms.txt') -Text $gmsPathText)

  $gmsDump = Invoke-AdbShell -AdbPath $adbPath -Serial $device.Serial -ShellCommand 'dumpsys package com.google.android.gms' -TimeoutMs 60000
  $gmsDumpText = ($gmsDump.Output + $gmsDump.Error).TrimEnd()
  [void](Save-EvidenceText -Path (Join-Path $evidenceDir 'dumpsys-package-gms.txt') -Text $gmsDumpText)

  $gmsPresent = [bool]($gmsListText -match 'package:com\.google\.android\.gms')
  Show-ResultBlock -Title 'pm list packages com.google.android.gms' -Text $gmsListText

  # 2. Cold start and GMS-free log scan.
  $marker = 'UHDHARNESS gms-start ' + (Get-Date).ToString('HHmmss')
  [void](Invoke-AdbShell -AdbPath $adbPath -Serial $device.Serial -ShellCommand "log -t UHDHARNESS $marker" -TimeoutMs 15000)
  $start = Start-AppCold -AdbPath $adbPath -Serial $device.Serial -TimeoutMs 60000
  $startText = ($start.Output + $start.Error).TrimEnd()
  [void](Save-EvidenceText -Path (Join-Path $evidenceDir 'am-start.txt') -Text $startText)
  Show-ResultBlock -Title 'am start -W' -Text $startText
  Start-Sleep -Seconds 8

  $logRun = Invoke-AdbShell -AdbPath $adbPath -Serial $device.Serial -ShellCommand 'logcat -d -v threadtime' -TimeoutMs 60000
  $allLog = $logRun.Output
  $slice = $allLog
  $markerIndex = $allLog.IndexOf('UHDHARNESS')
  if ($markerIndex -ge 0) {
    $lineStart = $allLog.LastIndexOf("`n", $markerIndex)
    if ($lineStart -lt 0) { $lineStart = 0 }
    $slice = $allLog.Substring($lineStart)
  }
  [void](Save-EvidenceText -Path (Join-Path $evidenceDir 'logcat-slice.txt') -Text $slice)
  $gmsPattern = '(?i)(com\.google\.android\.gms|GooglePlayServices|GoogleApiAvailability|GmsClient|Firebase)'
  $gmsLogMatches = @($slice -split "`r?`n" | Where-Object { $_ -match $gmsPattern })
  [void](Save-EvidenceText -Path (Join-Path $evidenceDir 'gms-log-matches.txt') -Text ($gmsLogMatches -join [Environment]::NewLine))
  Write-Output ("gms log   : {0} matching line(s) since launch" -f $gmsLogMatches.Count)

  # 3. Launcher banner screenshot (after HOME).
  [void](Invoke-AdbShell -AdbPath $adbPath -Serial $device.Serial -ShellCommand 'input keyevent 3' -TimeoutMs 15000)
  Start-Sleep -Seconds 4
  $shotPath = Join-Path $evidenceDir 'launcher-home.png'
  $luma = $null
  try {
    [void](Get-Screenshot -AdbPath $adbPath -Serial $device.Serial -LocalPath $shotPath)
    if ($ffmpegPath) {
      $measured = Get-ScreenshotLuma -FfmpegPath $ffmpegPath -ImagePath $shotPath
      $luma = $measured.Luma
      [void](Save-EvidenceText -Path (Join-Path $evidenceDir 'launcher-home-luma.txt') -Text $measured.Raw)
    }
  } catch {
    Write-Output ("banner    : screenshot failed: {0}" -f $_.Exception.Message)
  }
  Write-Output ("banner    : {0} (luma={1})" -f $shotPath, $luma)

  # 4. Manifest banner attribute, read from the local APK when aapt2 is available.
  $bannerAttr = $null
  $aapt2Path = Resolve-Aapt2Path -Aapt2 $Aapt2
  if ($apk -and $aapt2Path) {
    $manifestDump = Invoke-ExeRun -FilePath $aapt2Path -Arguments @('dump', 'xmltree', '--file', 'AndroidManifest.xml', $apk.FullName) -TimeoutMs 60000
    $manifestText = $manifestDump.Output + $manifestDump.Error
    [void](Save-EvidenceText -Path (Join-Path $evidenceDir 'manifest-xmltree.txt') -Text $manifestText)
    $bannerMatch = [regex]::Match($manifestText, 'banner[^\r\n]*')
    if ($bannerMatch.Success) { $bannerAttr = $bannerMatch.Value.Trim() }
    Write-Output ("banner attr: {0}" -f $bannerAttr)
  } else {
    Write-Output 'banner attr: not checked (aapt2 not found or APK missing)'
  }

  # Gates.
  $gates = New-Object System.Collections.Generic.List[string]
  if ($startText -notmatch 'Status:\s*ok') { $gates.Add("app cold start did not report 'Status: ok'") }
  if ($gmsPresent -and -not $AllowGms.IsPresent) { $gates.Add('Google Play Services (com.google.android.gms) is present on a target that must not have it') }
  if ($gmsLogMatches.Count -gt 0) { $gates.Add(("app log references GMS/GooglePlayServices/Firebase ({0} line(s))" -f $gmsLogMatches.Count)) }
  if ($apk -and $aapt2Path -and -not $bannerAttr) { $gates.Add('APK manifest has no android:banner attribute') }
  if (-not (Test-Path -LiteralPath $shotPath)) { $gates.Add('launcher banner screenshot was not captured') }

  $verdict = 'PASS'
  if ($gates.Count -gt 0) { $verdict = 'FAIL' }
  $summary = [ordered]@{
    kind          = 'gms-check'
    at            = (Get-Date).ToString('o')
    target        = $Target
    serial        = $device.Serial
    model         = $device.Model
    manufacturer  = $device.Manufacturer
    sdk           = $device.Sdk
    gmsPresent    = $gmsPresent
    gmsLogMatches = $gmsLogMatches.Count
    bannerAttr    = $bannerAttr
    bannerLuma    = $luma
    bannerPng     = $shotPath
    allowGms      = $AllowGms.IsPresent
    gates         = @($gates)
    verdict       = $verdict
    evidenceDir   = $evidenceDir
  }
  [void](Save-EvidenceJson -Path (Join-Path $evidenceDir 'summary.json') -Object $summary)

  Write-Output ''
  if ($gates.Count -gt 0) {
    Write-Output 'RESULT: GMS-CHECK FAIL'
    foreach ($g in $gates) { Write-Output ("  gate: " + $g) }
    exit 2
  }
  Write-Output 'RESULT: GMS-CHECK PASS  no GMS package, no GMS log reference, banner screenshot captured'
  Write-Output ("evidence  : {0}" -f $evidenceDir)
  exit 0
} catch {
  Write-Output ("ERROR: " + $_.Exception.Message)
  exit 2
}
