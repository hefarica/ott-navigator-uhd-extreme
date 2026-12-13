# dpad_capture.ps1 — deterministic DPAD sequence with per-move pixel+focus capture.
# Read-only with respect to the app: it navigates to Home, then only sends key events
# and reads screen/tree. Writes shot_NNN.png / dump_NNN.xml / steps.tsv.
#
# The app boots on an auto-cycling "SPEC-INAPP-4K" test surface; Home is reached from the
# "‹ Inicio" control. The preamble taps it and verifies the rail is present before step 000.
param(
    [string]$Serial = '192.168.1.2:5555',
    [string]$Base   = 'C:\Users\HFRC\Documents\Craft Anything\ott-navigator-1-6-9-4-1\app\port\docs\devices\xiaomi-real\t190-baseline',
    [string]$Keys   = 'LEFT,UP,UP,UP,UP,UP,UP,UP,DOWN,DOWN,DOWN,DOWN,DOWN,DOWN,RIGHT,RIGHT,DOWN,DOWN,LEFT,LEFT,UP,UP,RIGHT,RIGHT',
    [int]$Settle    = 400,
    [int[]]$InicioXY = @(180, 1009)
)

$adb = 'C:\Android\platform-tools\adb.exe'
$code = @{ 'UP' = 19; 'DOWN' = 20; 'LEFT' = 21; 'RIGHT' = 22 }

$keyList = @()
if ($Keys -ne '') { $keyList = $Keys.Split(',') | ForEach-Object { $_.Trim() } | Where-Object { $_ } }

$shots = Join-Path $Base 'shots'
$dumps = Join-Path $Base 'dumps'
New-Item -ItemType Directory -Force -Path $shots, $dumps | Out-Null

$tsv = Join-Path $Base 'steps.tsv'
$rows = New-Object System.Collections.Generic.List[string]
$rows.Add("idx`tkey`tkeycode`tutc`tnodes`tsurface`tfocused_count`tfocused_desc`tfocused_bounds`tfocused_class")

function Capture([int]$idx) {
    $n = '{0:D3}' -f $idx
    & $adb -s $Serial shell "screencap -p /sdcard/shot_$n.png; uiautomator dump /sdcard/dump_$n.xml" | Out-Null
    & $adb -s $Serial pull "/sdcard/shot_$n.png" (Join-Path $shots "shot_$n.png") | Out-Null
    & $adb -s $Serial pull "/sdcard/dump_$n.xml"  (Join-Path $dumps "dump_$n.xml")  | Out-Null
}

function Probe([int]$idx) {
    # returns @(nodes, surface, focusedCount, desc, bounds, class)
    $n = '{0:D3}' -f $idx
    $p = Join-Path $dumps "dump_$n.xml"
    if (-not (Test-Path $p)) { return @(0, 'MISSING', 0, '', '', '') }
    try {
        [xml]$x = Get-Content $p -Raw
        $nodes = @($x.SelectNodes('//node'))
        $hasRail = @($nodes | Where-Object { $_.'content-desc' -eq 'Inicio' -and $_.clickable -eq 'true' }).Count
        $surface = if ($hasRail -gt 0) { 'HOME' } else { 'OTHER' }
        $f = @($nodes | Where-Object { $_.focused -eq 'true' })
        if ($f.Count -eq 0) { return @($nodes.Count, $surface, 0, '', '', '') }
        $d = $f[0]
        $desc = if ($d.'content-desc') { $d.'content-desc' } else { $d.text }
        return @($nodes.Count, $surface, $f.Count, $desc, $d.bounds, $d.class)
    } catch { return @(-1, 'PARSE_ERROR', -1, '', '', '') }
}

# ---- preamble: reach Home and verify ----
& $adb -s $Serial shell "input tap $($InicioXY[0]) $($InicioXY[1])" | Out-Null
Start-Sleep -Milliseconds 1500
Capture 0
$info = Probe 0
if ($info[1] -ne 'HOME') {
    Write-Output "PREAMBLE_FAILED surface=$($info[1]) nodes=$($info[0]) -- stopping without sending DPAD"
    exit 2
}
$rows.Add("0`t(none)`t-`t$([datetime]::UtcNow.ToString('o'))`t$($info[0])`t$($info[1])`t$($info[2])`t$($info[3])`t$($info[4])`t$($info[5])")
Write-Output ("000 (none) nodes={0} surface={1} focus={2} bounds={3}" -f $info[0],$info[1],$info[3],$info[4])

for ($i = 0; $i -lt $keyList.Count; $i++) {
    $key = $keyList[$i]
    $kc = $code[$key]
    if (-not $kc) { Write-Output "SKIP unknown key $key"; continue }
    & $adb -s $Serial shell "input keyevent $kc" | Out-Null
    Start-Sleep -Milliseconds $Settle
    $idx = $i + 1
    Capture $idx
    $info = Probe $idx
    $rows.Add("$idx`t$key`t$kc`t$([datetime]::UtcNow.ToString('o'))`t$($info[0])`t$($info[1])`t$($info[2])`t$($info[3])`t$($info[4])`t$($info[5])")
    Write-Output ("{0:D3} {1,-5} nodes={2} surface={3} focus={4} bounds={5}" -f $idx,$key,$info[0],$info[1],$info[3],$info[4])
    if ($info[1] -ne 'HOME') { Write-Output "SURFACE_LOST at step $idx -- stopping"; break }
}

$rows | Set-Content -Path $tsv -Encoding utf8
Write-Output "WROTE $tsv rows=$($rows.Count)"
