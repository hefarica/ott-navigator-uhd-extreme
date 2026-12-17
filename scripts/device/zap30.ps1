#Requires -Version 5.1
<#
.SYNOPSIS
  30 fast channel or quality switches through adb keyevents, with screenshot evidence.

.DESCRIPTION
  The :app debug build must expose a deterministic test list (contract in
  scripts/device/README.md):

    - extra `uhdextreme.test.channels` = `fixture-30` seeds the 30-channel test list,
    - KEYCODE_CHANNEL_UP / KEYCODE_CHANNEL_DOWN zap through it,
    - KEYCODE_PROG_BLUE cycles the fixed quality presets,
    - the app logs `UHDSTATS {json}` (also used by soak.ps1).

  What this script does:
    1. cold-starts the app with the test list,
    2. screenshots before and after, and measures average luma with ffmpeg
       (signalstats YAVG, 0..255); below -MinLuma is treated as a black screen,
    3. sends -Switches keyevents (default 30, 300 ms apart),
    4. slices logcat from a marker written with `adb shell log` and fails if it
       contains a session-eviction / playback-error pattern,
    5. saves both PNGs, the keyevent log and the logcat slice.

  When no device is online it exits 2 and prints the raw adb error.

.EXAMPLE
  pwsh -NoProfile -File app/port/scripts/device/zap30.ps1 -Target xiaomi-mitv-4k
.EXAMPLE
  pwsh -NoProfile -File app/port/scripts/device/zap30.ps1 -Target firetv-aftka -Mode quality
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
  [ValidateSet('channels', 'quality')][string]$Mode = 'channels',
  [ValidateSet('channelup', 'direct')][string]$KeyMap = 'channelup',
  [int]$Switches = 30,
  [int]$IntervalMs = 300,
  [double]$MinLuma = 8.0,
  [string]$Ffmpeg = '',
  [string]$EvidenceRoot = ''
)

$ErrorActionPreference = 'Stop'

# Key codes (android.view.KeyEvent). Numbers are used because `input keyevent <n>`
# works on every API level the app supports.
$KeyChannelUp = 166
$KeyChannelDown = 167
$KeyProgBlue = 186
$KeyProgRed = 183
$KeyDpadCenter = 23
$DigitBase = 7   # KEYCODE_0 = 7 ... KEYCODE_9 = 16

function Send-Key {
  param([string]$AdbPath, [string]$Serial, [int]$Code)
  $run = Invoke-AdbShell -AdbPath $AdbPath -Serial $Serial -ShellCommand "input keyevent $Code" -TimeoutMs 15000
  if ($run.TimedOut -or $run.ExitCode -ne 0) {
    throw "adb input keyevent $Code failed.`nraw stderr:`n$($run.Error)"
  }
}

function Send-DirectChannel {
  param([string]$AdbPath, [string]$Serial, [int]$ChannelNumber)
  $digits = [string]$ChannelNumber
  foreach ($ch in $digits.ToCharArray()) {
    $d = [int][string]$ch
    Send-Key -AdbPath $AdbPath -Serial $Serial -Code ($DigitBase + $d)
    Start-Sleep -Milliseconds 60
  }
  Send-Key -AdbPath $AdbPath -Serial $Serial -Code $KeyDpadCenter
  Start-Sleep -Milliseconds 120
}

try {
  . "$PSScriptRoot\common.ps1"

  Write-Output '== zap30 =='
  Write-Output ("timestamp : {0}" -f (Get-Date).ToString('o'))
  if ($Switches -lt 1) { throw "-Switches must be >= 1 (got $Switches)." }

  $adbPath = Resolve-AdbPath -Adb $Adb
  $ffmpegPath = Resolve-FfmpegPath -Ffmpeg $Ffmpeg
  $device = Resolve-TargetDevice -AdbPath $adbPath -Target $Target -Serial $Serial `
    -SkipConnect:$SkipConnect -MiTvAddress $MiTvAddress -FireTvAddress $FireTvAddress `
    -ProbeTimeoutSeconds $ProbeTimeoutSeconds
  [void](Assert-PackageInstalled -AdbPath $adbPath -Serial $device.Serial)
  Write-Output ("target    : {0} serial={1} model={2} sdk={3}" -f $Target, $device.Serial, $device.Model, $device.Sdk)
  Write-Output ("ffmpeg    : {0}" -f $ffmpegPath)

  $evidenceDir = New-EvidenceDir -Target $Target -Kind 'zap30' -EvidenceRoot $EvidenceRoot
  Write-Output ("evidence  : {0}" -f $evidenceDir)

  # Marker in logcat so the slice below contains only this test.
  $marker = 'UHDHARNESS zap-start ' + (Get-Date).ToString('HHmmss')
  [void](Invoke-AdbShell -AdbPath $adbPath -Serial $device.Serial -ShellCommand "log -t UHDHARNESS $marker" -TimeoutMs 15000)

  # Cold start with the deterministic test list.
  $start = Start-AppCold -AdbPath $adbPath -Serial $device.Serial -TimeoutMs 60000 `
    -ExtraKeys @($script:HarnessTestChannelsExtra) -ExtraValues @('fixture-30')
  $startText = ($start.Output + $start.Error).TrimEnd()
  [void](Save-EvidenceText -Path (Join-Path $evidenceDir 'am-start.txt') -Text $startText)
  Show-ResultBlock -Title 'am start -W (fixture-30)' -Text $startText
  if ($startText -notmatch 'Status:\s*ok') { throw "Cold start did not report 'Status: ok'.`nraw output:`n$startText" }

  Start-Sleep -Seconds 4

  # Before screenshot + luma.
  $beforePath = Join-Path $evidenceDir 'before.png'
  [void](Get-Screenshot -AdbPath $adbPath -Serial $device.Serial -LocalPath $beforePath)
  $beforeLuma = Get-ScreenshotLuma -FfmpegPath $ffmpegPath -ImagePath $beforePath
  [void](Save-EvidenceText -Path (Join-Path $evidenceDir 'before-luma.txt') -Text $beforeLuma.Raw)
  Write-Output ("before    : luma={0} (threshold {1}) -> {2}" -f $beforeLuma.Luma, $MinLuma, $beforePath)

  # Keyevents.
  $keyLog = New-Object System.Collections.Generic.List[string]
  $keyLog.Add("mode=$Mode keymap=$KeyMap switches=$Switches intervalMs=$IntervalMs")
  for ($i = 1; $i -le $Switches; $i++) {
    if ($Mode -eq 'quality') {
      Send-Key -AdbPath $adbPath -Serial $device.Serial -Code $KeyProgBlue
      $keyLog.Add(("switch {0,2}: keyevent {1} (KEYCODE_PROG_BLUE, quality cycle)" -f $i, $KeyProgBlue))
    } elseif ($KeyMap -eq 'direct') {
      Send-DirectChannel -AdbPath $adbPath -Serial $device.Serial -ChannelNumber $i
      $keyLog.Add(("switch {0,2}: digits '{1}' + keyevent {2} (KEYCODE_DPAD_CENTER)" -f $i, $i, $KeyDpadCenter))
    } else {
      Send-Key -AdbPath $adbPath -Serial $device.Serial -Code $KeyChannelUp
      $keyLog.Add(("switch {0,2}: keyevent {1} (KEYCODE_CHANNEL_UP)" -f $i, $KeyChannelUp))
    }
    Start-Sleep -Milliseconds $IntervalMs
  }
  [void](Save-EvidenceText -Path (Join-Path $evidenceDir 'keyevents.txt') -Text ($keyLog -join [Environment]::NewLine))
  Write-Output ("keys      : {0} switches sent ({1})" -f $Switches, $Mode)

  Start-Sleep -Seconds 2

  # After screenshot + luma.
  $afterPath = Join-Path $evidenceDir 'after.png'
  [void](Get-Screenshot -AdbPath $adbPath -Serial $device.Serial -LocalPath $afterPath)
  $afterLuma = Get-ScreenshotLuma -FfmpegPath $ffmpegPath -ImagePath $afterPath
  [void](Save-EvidenceText -Path (Join-Path $evidenceDir 'after-luma.txt') -Text $afterLuma.Raw)
  Write-Output ("after     : luma={0} (threshold {1}) -> {2}" -f $afterLuma.Luma, $MinLuma, $afterPath)

  # Logcat slice since the marker.
  $logRun = Invoke-AdbShell -AdbPath $adbPath -Serial $device.Serial -ShellCommand 'logcat -d -v threadtime' -TimeoutMs 60000
  $allLog = $logRun.Output
  $slice = ''
  $markerIndex = $allLog.IndexOf('UHDHARNESS')
  if ($markerIndex -ge 0) {
    $lineStart = $allLog.LastIndexOf("`n", $markerIndex)
    if ($lineStart -lt 0) { $lineStart = 0 }
    $slice = $allLog.Substring($lineStart)
  } else {
    $slice = $allLog
  }
  [void](Save-EvidenceText -Path (Join-Path $evidenceDir 'logcat-slice.txt') -Text $slice)

  # Forbidden pattern: session eviction / playback error. The app contract is that a
  # normal zap never logs these; the harness does not decide what "evicted" means
  # beyond the words in the pattern.
  $forbidden = '(?i)(session[^\r\n]{0,24}evict|evicted|PlaybackException|ERROR_CODE_)'
  $violations = @($slice -split "`r?`n" | Where-Object { $_ -match $forbidden })
  [void](Save-EvidenceText -Path (Join-Path $evidenceDir 'forbidden-matches.txt') -Text ($violations -join [Environment]::NewLine))

  $alive = Test-AppProcessAlive -AdbPath $adbPath -Serial $device.Serial
  $gates = New-Object System.Collections.Generic.List[string]
  if ($beforeLuma.Luma -eq $null) { $gates.Add('could not measure before luma (ffmpeg returned no YAVG)') }
  else { if ($beforeLuma.Luma -lt $MinLuma) { $gates.Add(("before screenshot is black: YAVG {0} < {1}" -f $beforeLuma.Luma, $MinLuma)) } }
  if ($afterLuma.Luma -eq $null) { $gates.Add('could not measure after luma (ffmpeg returned no YAVG)') }
  else { if ($afterLuma.Luma -lt $MinLuma) { $gates.Add(("after screenshot is black: YAVG {0} < {1}" -f $afterLuma.Luma, $MinLuma)) } }
  if ($violations.Count -gt 0) { $gates.Add(("logcat slice contains {0} forbidden session/error line(s)" -f $violations.Count)) }
  if (-not $alive.Alive) { $gates.Add('app process is not alive after the zap sequence') }

  $verdict = 'PASS'
  if ($gates.Count -gt 0) { $verdict = 'FAIL' }
  $summary = [ordered]@{
    kind            = 'zap30'
    at              = (Get-Date).ToString('o')
    target          = $Target
    serial          = $device.Serial
    model           = $device.Model
    sdk             = $device.Sdk
    mode            = $Mode
    keyMap          = $KeyMap
    switches        = $Switches
    intervalMs      = $IntervalMs
    beforeLuma      = $beforeLuma.Luma
    afterLuma       = $afterLuma.Luma
    minLuma         = $MinLuma
    forbiddenCount  = $violations.Count
    processAlive    = $alive.Alive
    beforePng       = $beforePath
    afterPng        = $afterPath
    logcatSlice     = (Join-Path $evidenceDir 'logcat-slice.txt')
    gates           = @($gates)
    verdict         = $verdict
    evidenceDir     = $evidenceDir
  }
  [void](Save-EvidenceJson -Path (Join-Path $evidenceDir 'summary.json') -Object $summary)

  Write-Output ''
  if ($gates.Count -gt 0) {
    Write-Output 'RESULT: ZAP30 FAIL'
    foreach ($g in $gates) { Write-Output ("  gate: " + $g) }
    exit 2
  }
  Write-Output ("RESULT: ZAP30 PASS  {0} switches, luma {1} -> {2}" -f $Switches, $beforeLuma.Luma, $afterLuma.Luma)
  Write-Output ("evidence  : {0}" -f $evidenceDir)
  exit 0
} catch {
  Write-Output ("ERROR: " + $_.Exception.Message)
  exit 2
}
