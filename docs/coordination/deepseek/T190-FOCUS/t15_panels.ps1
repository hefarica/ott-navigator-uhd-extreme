# T192 (t15) · DPAD capture + cold start measurement on a device.
#
# The runner named in the task (tools/t13_panels.ps1) does not exist in this tree; this script is the
# replacement used for the t15 evidence. It FAILS LOUDLY with the panel name and leaves panels.tsv.
#
#   pwsh -NoProfile -File docs/coordination/deepseek/T190-FOCUS/t15_panels.ps1 -Serial emulator-5554
[CmdletBinding()]
param(
    [string]$Serial = "emulator-5554",
    [string]$Apk = "app/build/outputs/apk/base/debug/app-base-x86_64-debug.apk",
    [string]$Out = "docs/coordination/deepseek/T190-FOCUS/panels.tsv"
)

$ErrorActionPreference = "Stop"
$Pkg = "com.hfrc.ottnavigator.uhdextreme"
$Activity = "$Pkg/.MainActivity"

$UP = 19; $DOWN = 20; $LEFT = 21; $CENTER = 23; $BACK = 4

function RunAdb([string[]]$Arguments) {
    $result = & adb -s $Serial @Arguments 2>&1
    return ($result | Out-String)
}

function Get-UiDump {
    RunAdb @("shell", "uiautomator", "dump", "/sdcard/t15.xml") | Out-Null
    return (RunAdb @("shell", "cat", "/sdcard/t15.xml"))
}

function Get-FocusedNodes([string]$Xml) {
    $nodes = [regex]::Matches($Xml, '<node[^>]*focused="true"[^>]*/?>')
    return @($nodes | ForEach-Object {
        $raw = $_.Value
        [pscustomobject]@{
            rid    = if ($raw -match 'resource-id="([^"]*)"') { $Matches[1] } else { "" }
            text   = if ($raw -match 'text="([^"]*)"') { $Matches[1] } else { "" }
            desc   = if ($raw -match 'content-desc="([^"]*)"') { $Matches[1] } else { "" }
            bounds = if ($raw -match 'bounds="([^"]*)"') { $Matches[1] } else { "" }
            x0     = if ($raw -match 'bounds="\[(\d+),') { [int]$Matches[1] } else { -1 }
        }
    })
}

# The rail width scales with the device (48 px at 1280, 72 px at 1920): read it from the dump.
function Get-RailRight([string]$Xml) {
    $m = [regex]::Match($Xml, 'resource-id="uhd_home_rail"[^>]*bounds="\[\d+,\d+\]\[(\d+),')
    if ($m.Success) { return [int]$m.Groups[1].Value }
    return 48
}

function Press([int]$Key, [int]$Times = 1) {
    for ($i = 0; $i -lt $Times; $i++) {
        RunAdb @("shell", "input", "keyevent", "$Key") | Out-Null
        Start-Sleep -Milliseconds 260
    }
}

function Ensure-Focused {
    $xml = Get-UiDump
    if ($xml -notmatch [regex]::Escape($Pkg)) {
        Write-Error "T15 FAIL (setup): the app is not in the foreground (dump has no $Pkg); screensaver or another app took over."
        exit 14
    }
    $f = @(Get-FocusedNodes $xml)
    if ($f.Count -lt 1) {
        Write-Error "T15 FAIL (setup): no focused node before the panel walk. Application has no focus owner."
        exit 10
    }
    return $f[0]
}

$rows = New-Object System.Collections.Generic.List[string]
$rows.Add("panel`tentry_rid`tentry_bounds`tdown1_rid`tdown1_bounds`tdown2_rid`tdown2_bounds`tup2_rid`tup2_bounds`trail_escape`tmoves_down`tmoves_total`tback_rid`tverdict")
$failures = New-Object System.Collections.Generic.List[string]

# ---------------------------------------------------------------- install and cold start
Write-Host "== install $Apk"
$installOut = RunAdb @("install", "-r", "-g", $Apk)
Write-Host $installOut
if ($installOut -notmatch "Success") {
    Write-Error "T15 FAIL: install did not succeed (signature mismatch? uninstall the previous package first)."
    exit 11
}

RunAdb @("logcat", "-c") | Out-Null
RunAdb @("shell", "am", "force-stop", $Pkg) | Out-Null
Start-Sleep -Milliseconds 400
$stopwatch = [System.Diagnostics.Stopwatch]::StartNew()
RunAdb @("shell", "am", "start", "-n", $Activity) | Out-Null
# (a) fast signal: the window takes input focus (this is what the ANR text complained about)
$windowAt = -1
while ($stopwatch.ElapsedMilliseconds -lt 3000) {
    $focusLine = (RunAdb @("shell", "dumpsys", "window")) | Select-String -Pattern "mCurrentFocus=.*$([regex]::Escape($Pkg))"
    if ($focusLine) { $windowAt = [int]$stopwatch.ElapsedMilliseconds; break }
    Start-Sleep -Milliseconds 120
}
# (b) node signal: the first UIAutomator dump that reports a focused Compose node
$dumpStart = [int]$stopwatch.ElapsedMilliseconds
$coldXml = Get-UiDump
$dumpAt = [int]$stopwatch.ElapsedMilliseconds
$coldNodes = @(Get-FocusedNodes $coldXml)
$coldRid = if ($coldNodes.Count -ge 1) { $coldNodes[0].rid } else { "" }
$coldCount = $coldNodes.Count
if ($coldCount -ge 1 -and $coldRid -ne "") {
    $focusedAt = $dumpAt
} else {
    $focusedAt = -1
}
Write-Host "COLD-START windowFocusAt=${windowAt}ms dumpStart=${dumpStart}ms dumpAt=${dumpAt}ms nodes=$coldCount"
$windowFocus = (RunAdb @("shell", "dumpsys", "window", "displays")) | Select-String -Pattern "mCurrentFocus|mFocusedApp" | Select-Object -First 2
$anr = (RunAdb @("logcat", "-d")) | Select-String -Pattern "ANR in|Application does not have a focused window|Input dispatching timed out" | Select-Object -First 3
if ($windowAt -lt 0 -or $windowAt -gt 3000) {
    $failures.Add("COLD-START: the window did not take input focus within 3 s (windowFocusAt=${windowAt}ms)")
} elseif ($coldCount -ne 1) {
    $failures.Add("COLD-START: focused_count=$coldCount after the window was focused (expected exactly 1)")
} else {
    Write-Host "COLD-START PASS: window focus at ${windowAt}ms, focused_count=1 rid=$coldRid (first dump taken at ${dumpAt}ms, dump cost $($dumpAt - $dumpStart)ms)"
}
Write-Host "COLD-START window: $windowFocus"
Write-Host "COLD-START anr-log: $anr"

# ---------------------------------------------------------------- panel walk helpers
function Test-Panel([string]$Name) {
    Start-Sleep -Milliseconds 500
    $entry = @(Get-FocusedNodes (Get-UiDump))
    if ($entry.Count -ne 1) {
        $failures.Add("$Name : entry focused_count=$($entry.Count) (expected 1)")
        $rows.Add("$Name`t?`t?`t?`t?`t?`t?`t?`t?`t?`t?`t?`tFAIL entry_count=$($entry.Count)")
        return
    }
    $e = $entry[0]
    Press $DOWN
    $d1 = @(Get-FocusedNodes (Get-UiDump))
    Press $DOWN
    $d2 = @(Get-FocusedNodes (Get-UiDump))
    Press $UP 2
    $u2 = @(Get-FocusedNodes (Get-UiDump))

    $all = @($e) + $d1 + $d2 + $u2
    $railRight = Get-RailRight (Get-UiDump)
    $railEscape = @($all | Where-Object { $_.rid -like "uhd_home_rail_slot*" }).Count -gt 0
    $outside = @($all | Where-Object { $_.x0 -ge 0 -and $_.x0 -le $railRight }).Count -gt 0
    # A move counts only when the focused bounds really changed.
    $downMoves = 0
    if ($d1.Count -ge 1 -and $d1[0].bounds -ne $e.bounds) { $downMoves++ }
    if ($d2.Count -ge 1 -and $d1.Count -ge 1 -and $d2[0].bounds -ne $d1[0].bounds) { $downMoves++ }
    $totalMoves = $downMoves
    if ($u2.Count -ge 1 -and $d2.Count -ge 1 -and $u2[0].bounds -ne $d2[0].bounds) { $totalMoves++ }
    $movedTwice = $totalMoves -ge 2
    $oneFocused = ($d1.Count -eq 1) -and ($d2.Count -eq 1) -and ($u2.Count -eq 1)
    $verdict = "PASS"
    if ($railEscape -or $outside) { $verdict = "FAIL rail_escape" }
    elseif (-not $oneFocused) { $verdict = "FAIL focused_count" }
    elseif (-not $movedTwice) { $verdict = "FAIL no_move" }
    if ($verdict -ne "PASS") { $failures.Add("$Name : $verdict") }

    $fmt = {
        param($nodes)
        if ($nodes.Count -lt 1) { return "none|none" }
        $n = $nodes[0]
        $rid = if ($n.rid -ne "") { $n.rid } else { if ($n.desc -ne "") { "desc:" + $n.desc } else { "text:" + $n.text } }
        return "$rid|$($n.bounds)"
    }
    $eS = & $fmt @($e); $d1S = & $fmt $d1; $d2S = & $fmt $d2; $u2S = & $fmt $u2
    Press $BACK
    Start-Sleep -Milliseconds 400
    $back = @(Get-FocusedNodes (Get-UiDump))
    $backRid = if ($back.Count -ge 1 -and $back[0].rid -ne "") { $back[0].rid } else { "?" }
    if ($backRid -notlike "uhd_home_rail_slot*" -and $backRid -ne "uhd_home_live") {
        $failures.Add("$Name : BACK did not restore the Home id (got $backRid)")
        $verdict = "$verdict back=$backRid"
    }
    $rows.Add("$Name`t$($eS.Split('|')[0])`t$($eS.Split('|')[1])`t$($d1S.Split('|')[0])`t$($d1S.Split('|')[1])`t$($d2S.Split('|')[0])`t$($d2S.Split('|')[1])`t$($u2S.Split('|')[0])`t$($u2S.Split('|')[1])`t$railEscape`t$downMoves`t$totalMoves`t$backRid`t$verdict")
    Write-Host "PANEL $Name -> $verdict (entry=$($eS.Split('|')[0]) d1=$($d1S.Split('|')[0]) d2=$($d2S.Split('|')[0]) moves_down=$downMoves moves_total=$totalMoves back=$backRid)"
}

# ---------------------------------------------------------------- walk from Home
# Normalize to Home first: the app restores its playback session, so a measuring run can start on
# the player overlay. BACK leaves any panel/overlay and never exits Home.
function Ensure-Home {
    for ($i = 0; $i -lt 4; $i++) {
        $xml = Get-UiDump
        if ($xml -match 'resource-id="uhd_home_rail"') { return }
        Press $BACK
        Start-Sleep -Milliseconds 300
    }
    Write-Error "T15 FAIL (setup): Home is not reachable (no uhd_home_rail in the dump)"
    exit 15
}

Ensure-Home
$start = Ensure-Focused
Write-Host "HOME entry focus: rid=$($start.rid) bounds=$($start.bounds)"

# Self-correcting anchor: whatever BACK restored, walk the rail to the wanted slot.
function GotoSlot([int]$Target) {
    $cur = Ensure-Focused
    if ($cur.rid -notlike "uhd_home_rail_slot_*") {
        Press $LEFT 1
        $cur = Ensure-Focused
    }
    if ($cur.rid -notlike "uhd_home_rail_slot_*") {
        Write-Error "T15 FAIL (setup): cannot reach the rail, focused=$($cur.rid)"
        exit 12
    }
    $current = [int]($cur.rid -replace "uhd_home_rail_slot_", "")
    if ($current -gt $Target) { Press $UP ($current - $Target) }
    elseif ($current -lt $Target) { Press $DOWN ($Target - $current) }
    $now = Ensure-Focused
    Write-Host "GOTO slot $Target -> $($now.rid) $($now.bounds)"
    if ($now.rid -ne "uhd_home_rail_slot_$Target") {
        Write-Error "T15 FAIL (setup): wanted rail slot $Target, focus is $($now.rid)"
        exit 13
    }
}

GotoSlot 6; Press $CENTER; Test-Panel "Ajustes"
GotoSlot 5; Press $CENTER; Test-Panel "Emisoras_de_radio"
GotoSlot 4; Press $CENTER; Test-Panel "Biblioteca_multimedia"
GotoSlot 1; Press $CENTER; Test-Panel "Buscar"
GotoSlot 2; Press $CENTER; Test-Panel "Emision_en_directo"
GotoSlot 3; Press $CENTER; Test-Panel "Guia_de_TV"

# ---------------------------------------------------------------- write evidence
$rows | Set-Content -Path $Out -Encoding UTF8
Write-Host "WROTE $Out"

if ($failures.Count -gt 0) {
    Write-Host ""
    Write-Host "T15 FAILURES ($($failures.Count)):"
    $failures | ForEach-Object { Write-Host "  - $_" }
    exit 1
}
Write-Host "T15 PANEL WALK: ALL PASS"
exit 0
