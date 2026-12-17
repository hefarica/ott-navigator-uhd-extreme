#requires -Version 7.0
<#
.SYNOPSIS
  Measure the G2 cold-start gate on the real Xiaomi target and write the evidence file.

.DESCRIPTION
  Installs the base armeabi-v7a debug APK, runs N cold starts (force-stop + am start -W),
  parses TotalTime, records UHDSTARTUP phase lines + crash buffer + lastanr + a screenshot,
  and prints PASS/FAIL against the G2-fix gate:
      median TotalTime < 2500 ms AND maximum TotalTime <= 3000 ms.

  Exit codes: 0 = gate PASS, 1 = gate FAIL, 2 = device/APK unavailable (INDETERMINATE).

  No credentials are used. The exact device identity is checked before measuring.
#>
param(
    [string]$Serial = '192.168.1.2:5555',
    [string]$Package = 'com.hfrc.ottnavigator.uhdextreme',
    [string]$Activity = 'com.hfrc.ottnavigator.uhdextreme/.MainActivity',
    [string]$Apk = 'app/port/app/build/outputs/apk/base/debug/app-base-armeabi-v7a-debug.apk',
    [int]$Runs = 5,
    [int]$BetweenSeconds = 2,
    [string]$EvidenceDir = 'app/port/docs/devices/xiaomi-real',
    [string]$EvidencePrefix = 'g2fix-coldstart'
)

$ErrorActionPreference = 'Stop'

function Invoke-Adb {
    param([Parameter(ValueFromRemainingArguments = $true)][string[]]$Arguments)
    $output = & adb -s $Serial @Arguments 2>&1 | Out-String
    return [pscustomobject]@{ ExitCode = $LASTEXITCODE; Output = $output.Trim() }
}

if (-not (Test-Path -LiteralPath $Apk)) {
    Write-Error "APK not found: $Apk (build :app:assembleBaseDebug first)"
    exit 2
}

Write-Host "Connecting to $Serial ..."
& adb connect $Serial | Out-Host
Start-Sleep -Seconds 1
$devices = (& adb devices -l | Out-String)
if ($devices -notmatch [regex]::Escape($Serial) + '\s+device') {
    Write-Host $devices
    Write-Error "Device $Serial is not online. Wake the TV and enable ADB debugging, then rerun. Cold start = INDETERMINATE."
    exit 2
}

Write-Host "Installing $Apk ..."
$install = & adb -s $Serial install -r -g $Apk 2>&1 | Out-String
Write-Host $install.Trim()
if ($LASTEXITCODE -ne 0 -or $install -notmatch 'Success') {
    Write-Error "adb install failed; cold start = INDETERMINATE"
    exit 2
}

$stamp = Get-Date -Format 'yyyyMMddTHHmmss'
if (-not (Test-Path -LiteralPath $EvidenceDir)) {
    New-Item -ItemType Directory -Path $EvidenceDir -Force | Out-Null
}
$evidencePath = Join-Path $EvidenceDir ("$EvidencePrefix-$stamp.txt")
$lines = [System.Collections.Generic.List[string]]::new()
$lines.Add("G2-fix cold-start measurement on $Serial at $(Get-Date -Format 'o')")
$lines.Add("package=$Package activity=$Activity apk=$Apk")
$lines.Add("method: am force-stop, ${BetweenSeconds}s, am start -W; $Runs runs")
$lines.Add('')

$samples = [System.Collections.Generic.List[int]]::new()
for ($i = 1; $i -le $Runs; $i++) {
    & adb -s $Serial shell am force-stop $Package | Out-Null
    Start-Sleep -Seconds $BetweenSeconds
    $started = & adb -s $Serial shell am start -W -n $Activity 2>&1 | Out-String
    $lines.Add("--- cold_start_$i ---")
    $lines.Add($started.Trim())
    $lines.Add('')
    $match = [regex]::Match($started, 'TotalTime:\s*(\d+)')
    if ($match.Success) {
        $ms = [int]$match.Groups[1].Value
        $samples.Add($ms)
        Write-Host ("cold_start_{0}: {1} ms" -f $i, $ms)
    } else {
        Write-Host ("cold_start_{0}: TotalTime not parsed" -f $i)
    }
    Start-Sleep -Seconds $BetweenSeconds
}

$crash = & adb -s $Serial logcat -b crash -d 2>&1 | Out-String
$lastanr = & adb -s $Serial shell dumpsys activity lastanr 2>&1 | Out-String
$trace = & adb -s $Serial logcat -d -s UHDSTARTUP 2>&1 | Out-String
$lines.Add('--- crash buffer ---'); $lines.Add($crash.Trim()); $lines.Add('')
$lines.Add('--- lastanr ---'); $lines.Add($lastanr.Trim()); $lines.Add('')
$lines.Add('--- UHDSTARTUP phases ---'); $lines.Add($trace.Trim()); $lines.Add('')

$pngPath = Join-Path $EvidenceDir ("$EvidencePrefix-$stamp.png")
& adb -s $Serial exec-out screencap -p > $pngPath
$lines.Add("--- screenshot ---"); $lines.Add($pngPath); $lines.Add('')

if ($samples.Count -eq 0) {
    $lines.Add('VERDICT: INDETERMINATE (no TotalTime parsed)')
    Set-Content -LiteralPath $evidencePath -Value $lines
    Write-Error "No TotalTime parsed; evidence written to $evidencePath"
    exit 2
}

$sorted = $samples | Sort-Object
$median = $sorted[[int][math]::Floor($sorted.Count / 2)]
$maximum = ($sorted | Measure-Object -Maximum).Maximum
$under = @($samples | Where-Object { $_ -lt 2500 }).Count
$gatePass = ($median -lt 2500) -and ($maximum -le 3000)

$summary = [ordered]@{
    timestamp = $stamp
    serial = $Serial
    samples_ms = $samples
    median_ms = $median
    max_ms = $maximum
    under_2500_ms = $under
    runs = $samples.Count
    crash_buffer_empty = [string]::IsNullOrWhiteSpace($crash)
    evidence = $evidencePath
    verdict = if ($gatePass) { 'PASS' } else { 'FAIL' }
}
$lines.Add('--- summary ---')
$lines.Add(($summary | ConvertTo-Json -Compress))
$lines.Add(('VERDICT: ' + $summary.verdict + ' (median=' + $median + ' ms, max=' + $maximum + ' ms, under2500=' + $under + '/' + $samples.Count + ')'))
Set-Content -LiteralPath $evidencePath -Value $lines

Write-Host ''
Write-Host ('samples: ' + ($samples -join ', ') + ' ms')
Write-Host ('median: ' + $median + ' ms; max: ' + $maximum + ' ms; under 2500: ' + $under + '/' + $samples.Count)
Write-Host ('verdict: ' + $summary.verdict)
Write-Host ('evidence: ' + $evidencePath)
if (-not $summary.crash_buffer_empty) {
    Write-Host 'WARNING: crash buffer is not empty'
}
if ($gatePass) { exit 0 } else { exit 1 }
