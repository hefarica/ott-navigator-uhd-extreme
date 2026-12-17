# T27 · per-group pixel probe of the focus fill on this build.
#
#   pwsh -NoProfile -File docs/coordination/deepseek/T190-FOCUS/t27_probe.ps1 -Serial 192.168.1.2:5555
#
# Focuses a PRIMARY tile, samples its fill, then moves DOWN to a SECONDARY tile and samples again.
# The opaque fill must render the same colour on both (window #11253D..#162A40, tolerance <=3/channel).
[CmdletBinding()]
param(
    [string]$Serial = "192.168.1.2:5555",
    [string]$Apk = "app/build/outputs/apk/base/debug/app-base-armeabi-v7a-debug.apk",
    [string]$OutDir = "docs/coordination/deepseek/T190-FOCUS"
)

$ErrorActionPreference = "Stop"
Add-Type -AssemblyName System.Drawing
$Pkg = "com.hfrc.ottnavigator.uhdextreme"

function RunAdb([string[]]$Arguments) { return (& adb -s $Serial @Arguments 2>&1 | Out-String) }
$script:dumpSeq = 0
function Get-UiDump {
    for ($attempt = 0; $attempt -lt 3; $attempt++) {
        $script:dumpSeq++
        $remote = "/sdcard/t27_$($script:dumpSeq).xml"
        RunAdb @("shell", "rm", "-f", $remote) | Out-Null
        $result = RunAdb @("shell", "uiautomator", "dump", $remote)
        if ($result -match "dumped to") { return (RunAdb @("shell", "cat", $remote)) }
        Start-Sleep -Milliseconds 300
    }
    return ""
}
function Press([int]$Key, [int]$Times = 1) { for ($i = 0; $i -lt $Times; $i++) { RunAdb @("shell", "input", "keyevent", "$Key") | Out-Null; Start-Sleep -Milliseconds 300 } }

function Get-FocusedBounds([string]$xml) {
    $m = [regex]::Match($xml, '<node[^>]*focused="true"[^>]*/?>')
    if (-not $m.Success) { return $null }
    $node = $m.Value
    $rid = if ($node -match 'resource-id="([^"]*)"') { $Matches[1] } else { "" }
    $b = [regex]::Match($node, 'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"')
    if (-not $b.Success) { return $null }
    return [pscustomobject]@{
        rid = $rid
        x0 = [int]$b.Groups[1].Value; y0 = [int]$b.Groups[2].Value
        x1 = [int]$b.Groups[3].Value; y1 = [int]$b.Groups[4].Value
    }
}

function Get-ModalFill([string]$png, $box) {
    $bmp = [System.Drawing.Bitmap]::FromFile((Resolve-Path $png))
    $samples = @{}
    for ($x = $box.x0 + 4; $x -le $box.x1 - 4; $x += 3) {
        for ($y = $box.y0 + 4; $y -le $box.y1 - 4; $y += 3) {
            $c = $bmp.GetPixel($x, $y)
            $h = "#{0:X2}{1:X2}{2:X2}" -f $c.R, $c.G, $c.B
            if (-not $samples.ContainsKey($h)) { $samples[$h] = 0 }
            $samples[$h]++
        }
    }
    $bmp.Dispose()
    $top = $samples.GetEnumerator() | Sort-Object -Property Value -Descending | Select-Object -First 1
    return $top
}

Write-Host "== install =="
$install = RunAdb @("install", "-r", "-g", $Apk)
if ($install -notmatch "Success") { Write-Error "T27 FAIL: install failed: $install"; exit 11 }
RunAdb @("shell", "am", "force-stop", $Pkg) | Out-Null
Start-Sleep -Milliseconds 400
RunAdb @("shell", "am", "start", "-n", "$Pkg/.MainActivity") | Out-Null
Start-Sleep -Seconds 4
RunAdb @("shell", "svc", "power", "stayon", "true") | Out-Null

$ready = $false
for ($i = 0; $i -lt 5; $i++) {
    $xml = Get-UiDump
    if ($xml -match [regex]::Escape($Pkg) -and $xml -match 'resource-id="uhd_home_rail"') { $ready = $true; break }
    RunAdb @("shell", "am", "start", "-n", "$Pkg/.MainActivity") | Out-Null
    Start-Sleep -Seconds 2
}
if (-not $ready) { Write-Error "T27 FAIL: our Home is not in the foreground (stale dump or another app)"; exit 13 }

$rows = @()
$rows += "group`trid`tbounds`tmodal`tcount`tin_window"
$verdicts = @()

function Probe-Group([string]$label) {
    Start-Sleep -Milliseconds 500
    $xml = Get-UiDump
    $box = Get-FocusedBounds $xml
    if ($null -eq $box) { Write-Error "T27 FAIL: no focused node for $label"; exit 14 }
    $png = Join-Path $OutDir "t27-probe-$label.png"
    if (Test-Path $png) { Remove-Item $png -Force }
    $tmp = Join-Path $env:TEMP "t27-$label.png"
    RunAdb @("exec-out", "screencap", "-p") | Out-Null
    & adb -s $Serial exec-out screencap -p > $tmp
    Copy-Item $tmp $png -Force
    $modal = Get-ModalFill $png $box
    $hex = $modal.Key
    $r = [Convert]::ToInt32($hex.Substring(1, 2), 16); $g = [Convert]::ToInt32($hex.Substring(3, 2), 16); $b = [Convert]::ToInt32($hex.Substring(5, 2), 16)
    $inWindow = ($r -ge 0x11 -and $r -le 0x16 -and $g -ge 0x25 -and $g -le 0x2A -and $b -ge 0x3D -and $b -le 0x40)
    $delta = [math]::Abs($r - 0x14) + [math]::Abs($g - 0x28) + [math]::Abs($b - 0x3E)
    Write-Host "  $label -> rid=$($box.rid) bounds=[$($box.x0),$($box.y0)][$($box.x1),$($box.y1)] modal=$hex samples=$($modal.Value) inWindow=$inWindow deltaSum=$delta"
    $script:rows += "$label`t$($box.rid)`t[$($box.x0),$($box.y0)][$($box.x1),$($box.y1)]`t$hex`t$($modal.Value)`t$inWindow"
    if (-not $inWindow) { Write-Error "T27 FAIL: $label renders $hex, outside #11253D..#162A40"; exit 15 }
    return $hex
}

$primary = Probe-Group "primary"
Press 20   # DOWN -> secondary row
$secondary = Probe-Group "secondary"

$script:rows | Set-Content -Path (Join-Path $OutDir "t27-probe.tsv") -Encoding UTF8
RunAdb @("shell", "svc", "power", "stayon", "false") | Out-Null

if ($primary -ne $secondary) {
    Write-Error "T27 FAIL: fill is not uniform (primary=$primary secondary=$secondary)"
    exit 16
}
Write-Host "T27 PROBE: UNIFORM $primary on primary and secondary tiles"
exit 0
