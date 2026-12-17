# T16 · pixel probe of the focus fill on this build, compared with the measured window.
#
#   pwsh -NoProfile -File docs/coordination/deepseek/T190-FOCUS/t16_probe.ps1 -Serial 192.168.1.2:5555
#
# Samples the rail slot that owns the focus and the same point of an unfocused slot, then reports the
# RGB, the mean, and whether the render falls inside #11253D..#162A40 (window measured on the
# reference capture). Tolerance is declared in the output.
[CmdletBinding()]
param(
    [string]$Serial = "192.168.1.2:5555",
    [string]$Apk = "app/build/outputs/apk/base/debug/app-base-armeabi-v7a-debug.apk",
    [string]$OutDir = "docs/coordination/deepseek/T190-FOCUS"
)

$ErrorActionPreference = "Stop"
Add-Type -AssemblyName System.Drawing

function RunAdb([string[]]$Arguments) { return (& adb -s $Serial @Arguments 2>&1 | Out-String) }

# A stale /sdcard dump is a real hazard: `uiautomator dump` fails when the UI never goes idle (the
# clock recomposes every second) and the previous file is still there. Never read a file we did not
# just write: unique name, delete first, verify the command said "dumped to".
$script:dumpSeq = 0
function Get-UiDump {
    for ($attempt = 0; $attempt -lt 3; $attempt++) {
        $script:dumpSeq++
        $remote = "/sdcard/t16_$($script:dumpSeq).xml"
        RunAdb @("shell", "rm", "-f", $remote) | Out-Null
        $result = RunAdb @("shell", "uiautomator", "dump", $remote)
        if ($result -match "dumped to") {
            return (RunAdb @("shell", "cat", $remote))
        }
        Start-Sleep -Milliseconds 400
    }
    return ""
}
function Press([int]$Key, [int]$Times = 1) { for ($i = 0; $i -lt $Times; $i++) { RunAdb @("shell", "input", "keyevent", "$Key") | Out-Null; Start-Sleep -Milliseconds 250 } }

Write-Host "== install =="
$install = RunAdb @("install", "-r", "-g", $Apk)
Write-Host $install
if ($install -notmatch "Success") { Write-Error "T16 FAIL: install failed"; exit 11 }

RunAdb @("shell", "am", "force-stop", "com.hfrc.ottnavigator.uhdextreme") | Out-Null
Start-Sleep -Milliseconds 400
RunAdb @("shell", "am", "start", "-n", "com.hfrc.ottnavigator.uhdextreme/.MainActivity") | Out-Null
Start-Sleep -Seconds 4
RunAdb @("shell", "svc", "power", "stayon", "true") | Out-Null

# Normalize to OUR Home. Never press BACK here: at Home it can leave the app, and another app (the
# original) may be the previous task on this device. Re-launch instead.
$pkg = "com.hfrc.ottnavigator.uhdextreme"
$onHome = $false
for ($i = 0; $i -lt 5; $i++) {
    $xml = Get-UiDump
    if ($xml -match [regex]::Escape($pkg) -and $xml -match 'resource-id="uhd_home_rail"') { $onHome = $true; break }
    RunAdb @("shell", "am", "start", "-n", "$pkg/.MainActivity") | Out-Null
    Start-Sleep -Seconds 2
}
if (-not $onHome) { Write-Error "T16 FAIL: our Home is not in the foreground (dump has no uhd_home_rail for $pkg)"; exit 13 }
Press 21   # LEFT -> rail slot 7 (Power) holds the focus

Start-Sleep -Milliseconds 600
$dump = Get-UiDump
$focusedMatch = [regex]::Match($dump, '<node[^>]*resource-id="(uhd_home_rail_slot_\d+)"[^>]*focused="true"[^>]*/?>')
if (-not $focusedMatch.Success) { $focusedMatch = [regex]::Match($dump, '<node[^>]*focused="true"[^>]*resource-id="(uhd_home_rail_slot_\d+)"[^>]*/?>') }
if (-not $focusedMatch.Success) { Write-Error "T16 FAIL: no focused rail slot in the dump"; exit 12 }
$focusedRid = $focusedMatch.Groups[1].Value
$bounds = [regex]::Match($focusedMatch.Value, 'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"')
$x0 = [int]$bounds.Groups[1].Value; $y0 = [int]$bounds.Groups[2].Value
$x1 = [int]$bounds.Groups[3].Value
$railRight = $x1
$y1 = [int]$bounds.Groups[4].Value
$slotHeight = $y1 - $y0
# Sample BELOW the glyph and clear of the 2dp rounded corners: 88% down the slot, centre column.
$sampleX = $x0 + [int](($x1 - $x0) * 0.5)
$sampleYFocused = $y0 + [int]($slotHeight * 0.88)
$unfocusedY = $y1 + [int]($slotHeight * 0.5)

Write-Host "focused=$focusedRid bounds=$($bounds.Value) sampleX=$sampleX focusedY=$sampleYFocused unfocusedY=$unfocusedY"

$png = Join-Path $OutDir "t16-probe-focus.png"
if (Test-Path $png) { Remove-Item $png -Force }
RunAdb @("exec-out", "screencap", "-p") | Out-Null
$tmp = Join-Path $env:TEMP "t16-probe.png"
RunAdb @("exec-out", "screencap", "-p") -ErrorAction SilentlyContinue | Out-Null
& adb -s $Serial exec-out screencap -p > $tmp
Copy-Item $tmp $png -Force
$bmp = [System.Drawing.Bitmap]::FromFile((Resolve-Path $png))
function Read-Pixel([int]$x, [int]$y) {
    $c = $bmp.GetPixel($x, $y)
    return [pscustomobject]@{ r = $c.R; g = $c.G; b = $c.B; hex = ("#{0:X2}{1:X2}{2:X2}" -f $c.R, $c.G, $c.B) }
}
$focusedPixel = Read-Pixel $sampleX $sampleYFocused
$unfocusedPixel = Read-Pixel $sampleX $unfocusedY
# A second sample deep inside the slot, away from the rounded corner and the glyph.
$focusedPixel2 = Read-Pixel ($x0 + 6) $sampleYFocused
# The drawn fill can be smaller than the semantic slot, so scan the slot and report the MODAL colour
# that is not the rail background (#202020).
$samples = @{}
for ($px = $x0 + 3; $px -le $x1 - 3; $px += 3) {
    for ($py = $y0 + 3; $py -le $y1 - 3; $py += 3) {
        $c = $bmp.GetPixel($px, $py)
        $hexKey = "#{0:X2}{1:X2}{2:X2}" -f $c.R, $c.G, $c.B
        if (-not $samples.ContainsKey($hexKey)) { $samples[$hexKey] = 0 }
        $samples[$hexKey]++
    }
}
$fillColors = $samples.GetEnumerator() | Where-Object { $_.Key -ne "#202020" -and $_.Value -gt 40 } | Sort-Object -Property Value -Descending
$modalFill = if ($fillColors) { $fillColors[0].Key } else { "none" }
$modalCount = if ($fillColors) { $fillColors[0].Value } else { 0 }
if ($modalFill -ne "none") {
    $r = [Convert]::ToInt32($modalFill.Substring(1,2),16); $g = [Convert]::ToInt32($modalFill.Substring(3,2),16); $b = [Convert]::ToInt32($modalFill.Substring(5,2),16)
    $focusedPixel2 = [pscustomobject]@{ r=$r; g=$g; b=$b; hex=$modalFill }
}
$bmp.Dispose()

function In-Window($p) { return ($p.r -ge 0x11 -and $p.r -le 0x16 -and $p.g -ge 0x25 -and $p.g -le 0x2A -and $p.b -ge 0x3D -and $p.b -le 0x40) }
$inside = In-Window $focusedPixel
$inside2 = In-Window $focusedPixel2
$delta = @(
    [math]::Abs($focusedPixel.r - 0x14),
    [math]::Abs($focusedPixel.g - 0x28),
    [math]::Abs($focusedPixel.b - 0x3E)
)
$maxDelta = ($delta | Measure-Object -Maximum).Maximum

Write-Host ""
Write-Host "T16 PIXEL PROBE"
Write-Host "  focused slot ($focusedRid) pixel A at ($sampleX,$sampleYFocused) = $($focusedPixel.hex)"
Write-Host "  focused slot ($focusedRid) modal non-background colour ($modalCount samples) = $($focusedPixel2.hex)"
Write-Host "  unfocused neighbour pixel at ($sampleX,$unfocusedY)            = $($unfocusedPixel.hex)"
Write-Host "  measured window #11253D..#162A40 : pixelA in=$inside  pixelB in=$inside2"
Write-Host "  |delta| to the measured #14283E : R=$($delta[0]) G=$($delta[1]) B=$($delta[2])  max=$maxDelta  (declared tolerance: 6)"

$line = "$focusedRid`t$($focusedPixel.hex)`t$($focusedPixel2.hex)`t$($unfocusedPixel.hex)`t$inside`t$inside2`t$maxDelta"
$line | Set-Content -Path (Join-Path $OutDir "t16-probe.tsv") -Encoding UTF8
RunAdb @("shell", "svc", "power", "stayon", "false") | Out-Null

if (-not $inside -or -not $inside2) { Write-Error "T16 PROBE OUTSIDE WINDOW (max delta $maxDelta)"; exit 1 }
Write-Host "T16 PROBE: INSIDE WINDOW"
exit 0
