#Requires -Version 5.1
<#
.SYNOPSIS
  Soak test: play the LAN fixture(s) for N minutes, sample the device every interval,
  and fail on process death, ANR, memory ceiling or missing app stats.

.DESCRIPTION
  One CSV row per interval with values read from the device:

    timestamp, elapsed_s, phase, pss_kb, pss_mb, rss_kb, rss_mb,
    dropped_frames, thermal_status_app, thermal_status_dumpsys, buffer_ms,
    player_state, stats_seen, process_alive

  The loopback logcat file is also saved, plus a summary.json with the gates.

  Playback is driven through the app's debug test hook (contract in scripts/device/README.md):
  MainActivity accepts the String extras `uhdextreme.test.url` and `uhdextreme.test.channel`.
  If both -TsUrl and -HlsUrl are given the run plays TS for the first half and HLS for the
  second half (the "channel TS then M3U8" order); give one URL to soak it for the full time.

  Failures (exit 2, with the reason printed):
    - the app process disappears between two samples,
    - `dumpsys activity lastanr` names the package at the end,
    - PSS > -MaxPssMb when explicit, otherwise PSS > the device-derived memory budget
      min(dalvik.vm.heapgrowthlimit, /proc/meminfo MemAvailable); there is no 350 MB fallback,
    - the app never emits a `UHDSTATS {json}` line (the stats hook is part of the contract),
    - a gated adb command times out.

  When no device is online it exits 2 and prints the raw adb error. It never writes a
  sampling row from invented data: a missing value is an empty CSV cell.

.EXAMPLE
  # 120 minutes of LAN TS
  pwsh -NoProfile -File app/port/scripts/device/soak.ps1 -Target xiaomi-mitv-4k `
    -Minutes 120 -Interval 60 -TsUrl http://192.168.1.3:18080/live.ts

.EXAMPLE
  # 120 minutes of live HLS
  pwsh -NoProfile -File app/port/scripts/device/soak.ps1 -Target xiaomi-mitv-4k `
    -Minutes 120 -Interval 60 -HlsUrl http://192.168.1.3:18080/live.m3u8

.EXAMPLE
  # smoke run (2 minutes) for harness commissioning
  pwsh -NoProfile -File app/port/scripts/device/soak.ps1 -Minutes 2 -Interval 30 `
    -TsUrl http://192.168.1.3:18080/live.ts -HlsUrl http://192.168.1.3:18080/live.m3u8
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
  [double]$Minutes = 120,
  [int]$Interval = 60,
  [string]$TsUrl = '',
  [string]$HlsUrl = '',
  [string]$Channel = 'test-1',
  [int]$MaxPssMb = 0,
  [int]$MaxMissedStats = 5,
  [string]$EvidenceRoot = ''
)

$ErrorActionPreference = 'Stop'

function ConvertTo-CsvLine {
  param([string[]]$Values)
  $cells = foreach ($v in $Values) {
    $t = [string]$v
    $t = $t -replace '"', '""'
    '"' + $t + '"'
  }
  return ($cells -join ',')
}

try {
  . "$PSScriptRoot\common.ps1"
  . "$PSScriptRoot\memory-budget.ps1"

  Write-Output '== soak =='
  Write-Output ("timestamp : {0}" -f (Get-Date).ToString('o'))

  if (-not $TsUrl -and -not $HlsUrl) { throw 'Nothing to play: pass -TsUrl and/or -HlsUrl (see README for the fixture URLs).' }
  if ($Minutes -lt 0.05) { throw "-Minutes must be >= 0.05 (got $Minutes)." }
  if ($Interval -lt 1) { throw "-Interval must be >= 1 second (got $Interval)." }
  if ($MaxPssMb -lt 0) { throw "-MaxPssMb must be >= 0 (0 = derive from device; got $MaxPssMb)." }

  $adbPath = Resolve-AdbPath -Adb $Adb
  $device = Resolve-TargetDevice -AdbPath $adbPath -Target $Target -Serial $Serial `
    -SkipConnect:$SkipConnect -MiTvAddress $MiTvAddress -FireTvAddress $FireTvAddress `
    -ProbeTimeoutSeconds $ProbeTimeoutSeconds
  [void](Assert-PackageInstalled -AdbPath $adbPath -Serial $device.Serial)
  Write-Output ("target    : {0} serial={1} model={2} sdk={3}" -f $Target, $device.Serial, $device.Model, $device.Sdk)

  $budgetFacts = $null
  $budget = $null
  if ($MaxPssMb -gt 0) {
    $effectiveMaxPssMb = $MaxPssMb
    $budgetSource = 'explicit -MaxPssMb'
  } else {
    $budgetFacts = Get-DeviceMemoryFacts -AdbPath $adbPath -DeviceSerial $device.Serial
    $budget = Get-MemoryBudget $budgetFacts
    if ($null -eq $budget.BudgetMb) {
      throw "no device memory budget: $($budget.Source)"
    }
    $effectiveMaxPssMb = [int]$budget.BudgetMb
    $budgetSource = [string]$budget.Source
  }
  Write-Output ("memory    : budget={0} MB source={1}" -f $effectiveMaxPssMb, $budgetSource)
  if ($budgetFacts) {
    Write-Output ("            heapGrowth={0}MB heapSize={1}MB total={2}MB available={3}MB lmk={4}" -f `
        $budgetFacts.HeapGrowthLimitMb, $budgetFacts.HeapSizeMb, $budgetFacts.TotalMb, $budgetFacts.AvailableMb, $budgetFacts.LmkMinfree)
  }

  $deviceDate = Invoke-AdbShell -AdbPath $adbPath -Serial $device.Serial -ShellCommand 'date' -TimeoutMs 15000
  Write-Output ("device time: {0}" -f ($deviceDate.Output.Trim()))

  $evidenceDir = New-EvidenceDir -Target $Target -Kind 'soak' -EvidenceRoot $EvidenceRoot
  $stamp = (Get-Date).ToString('yyyyMMddTHHmmss')
  $csvPath = Join-Path $evidenceDir "soak-$stamp.csv"
  $logcatPath = Join-Path $evidenceDir "soak-$stamp.logcat.txt"
  Write-Output ("evidence  : {0}" -f $evidenceDir)

  # Build the phase plan.
  $phases = @()
  if ($TsUrl -and $HlsUrl) {
    $half = [Math]::Max(0.05, $Minutes / 2.0)
    $phases += [pscustomobject]@{ Name = 'ts'; Url = $TsUrl; Minutes = $half }
    $phases += [pscustomobject]@{ Name = 'hls'; Url = $HlsUrl; Minutes = $half }
  } elseif ($TsUrl) {
    $phases += [pscustomobject]@{ Name = 'ts'; Url = $TsUrl; Minutes = $Minutes }
  } else {
    $phases += [pscustomobject]@{ Name = 'hls'; Url = $HlsUrl; Minutes = $Minutes }
  }

  # Full logcat capture for the whole run.
  $logcatOut = $logcatPath
  $logcatProc = Start-Process -FilePath $adbPath -ArgumentList @('-s', $device.Serial, 'logcat', '-v', 'threadtime') `
    -NoNewWindow -PassThru -RedirectStandardOutput $logcatOut
  Write-Output ("logcat    : pid {0} -> {1}" -f $logcatProc.Id, $logcatPath)

  $rows = New-Object System.Collections.Generic.List[string]
  $gates = New-Object System.Collections.Generic.List[string]
  $statsSeen = 0
  $missedStatsRun = 0
  $maxPss = 0.0
  $maxRss = 0.0
  $minPss = [double]::MaxValue
  $phasesRun = New-Object System.Collections.Generic.List[object]
  $soakStart = Get-Date
  $aborted = $false

  try {
    foreach ($phase in $phases) {
      $phaseStart = Get-Date
      $phaseEnd = $phaseStart.AddMinutes($phase.Minutes)
      Write-Output ''
      Write-Output ("-- phase {0}: {1} for {2} min --" -f $phase.Name, $phase.Url, [math]::Round($phase.Minutes, 2))

      $start = Start-AppCold -AdbPath $adbPath -Serial $device.Serial -TimeoutMs 60000 `
        -ExtraKeys @($script:HarnessTestUrlExtra, $script:HarnessTestChannelsExtra) `
        -ExtraValues @($phase.Url, $Channel)
      $startText = ($start.Output + $start.Error).TrimEnd()
      [void](Save-EvidenceText -Path (Join-Path $evidenceDir ("am-start-$($phase.Name).txt")) -Text $startText)
      Show-ResultBlock -Title ("am start -W ({0})" -f $phase.Name) -Text $startText
      if ($startText -notmatch 'Status:\s*ok') {
        $gates.Add("phase $($phase.Name): cold start did not report Status: ok")
        $aborted = $true
        break
      }
      $phasesRun.Add([ordered]@{ name = $phase.Name; url = $phase.Url; plannedMinutes = $phase.Minutes; startedAt = $phaseStart.ToString('o') })

      while ((Get-Date) -lt $phaseEnd -and -not $aborted) {
        Start-Sleep -Seconds $Interval
        $now = Get-Date
        $elapsed = [math]::Round(($now - $soakStart).TotalSeconds, 1)

        $mem = Get-MeminfoTotals -AdbPath $adbPath -Serial $device.Serial -Package $script:HarnessPackage
        if ($mem.TimedOut) { $gates.Add('dumpsys meminfo timed out'); $aborted = $true; break }
        $alive = Test-AppProcessAlive -AdbPath $adbPath -Serial $device.Serial

        $statsLine = Get-LastStatsLine -AdbPath $adbPath -Serial $device.Serial
        $statsSeenThisRow = [bool]($statsLine.Json -ne $null)
        if ($statsSeenThisRow) { $statsSeen++; $missedStatsRun = 0 } else { $missedStatsRun++ }

        $thermal = Get-ThermalSample -AdbPath $adbPath -Serial $device.Serial

        $dropped = ''
        $thermalApp = ''
        $bufferMs = ''
        $playerState = ''
        if ($statsLine.Json) {
          if ($statsLine.Json.PSObject.Properties.Name -contains 'droppedFrames') { $dropped = [string]$statsLine.Json.droppedFrames }
          if ($statsLine.Json.PSObject.Properties.Name -contains 'thermalStatus') { $thermalApp = [string]$statsLine.Json.thermalStatus }
          if ($statsLine.Json.PSObject.Properties.Name -contains 'bufferMs') { $bufferMs = [string]$statsLine.Json.bufferMs }
          if ($statsLine.Json.PSObject.Properties.Name -contains 'playerState') { $playerState = [string]$statsLine.Json.playerState }
        }

        $pssKb = ''
        $pssMb = ''
        $rssKb = ''
        $rssMb = ''
        $inv = [System.Globalization.CultureInfo]::InvariantCulture
        if ($mem.PssKb -ne $null) {
          $pssKb = [string]$mem.PssKb
          $pssMb = $mem.PssMb.ToString('F1', $inv)
          if ($mem.PssMb -gt $maxPss) { $maxPss = $mem.PssMb }
          if ($mem.PssMb -lt $minPss) { $minPss = $mem.PssMb }
        }
        if ($mem.RssKb -ne $null) {
          $rssKb = [string]$mem.RssKb
          $rssMb = $mem.RssMb.ToString('F1', $inv)
          if ($mem.RssMb -gt $maxRss) { $maxRss = $mem.RssMb }
        }

        $values = @(
          $now.ToString('o'), [string]$elapsed, $phase.Name, $pssKb, $pssMb, $rssKb, $rssMb,
          $dropped, $thermalApp, $thermal.Status, $bufferMs, $playerState,
          [string]$statsSeenThisRow, [string]$alive.Alive
        )
        $rows.Add((ConvertTo-CsvLine -Values $values))
        Write-Output ("  t+{0,6}s {1,-4} pss={2,7} MB rss={3,7} MB dropped={4,-6} thermal={5,-12} buffer={6,-6} state={7,-10} alive={8} stats={9}" -f `
            $elapsed, $phase.Name, $pssMb, $rssMb, $dropped, $thermal.Status, $bufferMs, $playerState, $alive.Alive, $statsSeenThisRow)

        if (-not $alive.Alive) {
          $gates.Add("process $($script:HarnessPackage) disappeared at t+${elapsed}s (pidof empty; raw: $($alive.Pid))")
          $aborted = $true
          break
        }
        if ($mem.PssMb -ne $null -and $mem.PssMb -gt $effectiveMaxPssMb) {
          $gates.Add("PSS $pssMb MB > $effectiveMaxPssMb MB ($budgetSource) at t+${elapsed}s")
          $aborted = $true
          break
        }
        if ($missedStatsRun -ge $MaxMissedStats) {
          $gates.Add("no UHDSTATS line for $missedStatsRun consecutive samples (contract: app logs 'UHDSTATS {json}')")
          $aborted = $true
          break
        }
      }
      if ($aborted) { break }
    }
  } finally {
    # Stop the stream first (the file is held open), then append the ring-buffer dump.
    try {
      if ($logcatProc -and -not $logcatProc.HasExited) { $logcatProc.Kill() }
    } catch { }
    try { [void]$logcatProc.WaitForExit(10000) } catch { }
    try {
      $tail = Invoke-AdbRun -AdbPath $adbPath -AdbArgs @('-s', $device.Serial, 'logcat', '-d', '-v', 'threadtime') -TimeoutMs 60000
      if ($tail.Output) { Add-Content -LiteralPath $logcatOut -Value $tail.Output -Encoding UTF8 }
    } catch { }
  }

  # End-of-run device checks.
  $anr = Get-LastAnrDump -AdbPath $adbPath -Serial $device.Serial
  [void](Save-EvidenceText -Path (Join-Path $evidenceDir 'lastanr.txt') -Text ($anr.Raw + $anr.Error))
  $anrNamesApp = $false
  if ($anr.Raw -match [regex]::Escape($script:HarnessPackage)) { $anrNamesApp = $true; $gates.Add('dumpsys activity lastanr names the app') }

  $thermalEnd = Get-ThermalSample -AdbPath $adbPath -Serial $device.Serial
  [void](Save-EvidenceText -Path (Join-Path $evidenceDir 'thermalservice-end.txt') -Text ($thermalEnd.Raw + $thermalEnd.Error))

  $aliveEnd = Test-AppProcessAlive -AdbPath $adbPath -Serial $device.Serial
  if (-not $aliveEnd.Alive) { $gates.Add('app process is not alive at the end of the soak') }
  if ($statsSeen -eq 0) { $gates.Add("app never emitted a '$($script:HarnessStatsTag)' line; cannot verify playback stats") }

  [void](Save-EvidenceText -Path $csvPath -Text (ConvertTo-CsvLine -Values @(
        'timestamp', 'elapsed_s', 'phase', 'pss_kb', 'pss_mb', 'rss_kb', 'rss_mb',
        'dropped_frames', 'thermal_status_app', 'thermal_status_dumpsys', 'buffer_ms',
        'player_state', 'stats_seen', 'process_alive'
      ) + [Environment]::NewLine + ($rows -join [Environment]::NewLine)))

  $verdict = 'PASS'
  if ($gates.Count -gt 0) { $verdict = 'FAIL' }
  $minPssMb = $null
  if ($minPss -ne [double]::MaxValue) { $minPssMb = [math]::Round($minPss, 1) }
  $summary = [ordered]@{
    kind             = 'soak'
    at               = (Get-Date).ToString('o')
    target           = $Target
    serial           = $device.Serial
    model            = $device.Model
    sdk              = $device.Sdk
    minutesRequested = $Minutes
    intervalSeconds  = $Interval
    phases           = $phasesRun.ToArray()
    samples          = $rows.Count
    statsSeen        = $statsSeen
    maxPssMb         = [math]::Round($maxPss, 1)
    minPssMb         = $minPssMb
    maxRssMb         = [math]::Round($maxRss, 1)
    maxPssLimitMb    = $effectiveMaxPssMb
    memoryBudgetMb   = $effectiveMaxPssMb
    memoryBudgetSource = $budgetSource
    memoryHeapGrowthLimitMb = if ($budgetFacts) { $budgetFacts.HeapGrowthLimitMb } else { $null }
    memoryHeapSizeMb = if ($budgetFacts) { $budgetFacts.HeapSizeMb } else { $null }
    memoryTotalMb    = if ($budgetFacts) { $budgetFacts.TotalMb } else { $null }
    memoryAvailableMb = if ($budgetFacts) { $budgetFacts.AvailableMb } else { $null }
    lmkMinfree       = if ($budgetFacts) { $budgetFacts.LmkMinfree } else { $null }
    anrNamesApp      = $anrNamesApp
    processAliveEnd  = $aliveEnd.Alive
    gates            = @($gates)
    verdict          = $verdict
    csv              = $csvPath
    logcat           = $logcatPath
    evidenceDir      = $evidenceDir
  }
  [void](Save-EvidenceJson -Path (Join-Path $evidenceDir 'summary.json') -Object $summary)

  Write-Output ''
  if ($gates.Count -gt 0) {
    Write-Output 'RESULT: SOAK FAIL'
    foreach ($g in $gates) { Write-Output ("  gate: " + $g) }
    Write-Output ("csv       : {0}" -f $csvPath)
    Write-Output ("logcat    : {0}" -f $logcatPath)
    exit 2
  }
  Write-Output ("RESULT: SOAK PASS  samples={0} maxPSS={1} MB (budget {2} MB, {3}) statsSeen={4}" -f $rows.Count, $maxPss, $effectiveMaxPssMb, $budgetSource, $statsSeen)
  Write-Output ("csv       : {0}" -f $csvPath)
  Write-Output ("logcat    : {0}" -f $logcatPath)
  exit 0
} catch {
  Write-Output ("ERROR: " + $_.Exception.Message)
  exit 2
}



