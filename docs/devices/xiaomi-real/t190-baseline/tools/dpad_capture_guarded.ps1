# dpad_capture_guarded.ps1 — short DPAD run that self-verifies integrity at every step.
# Guards against the concurrent operator detected on this device:
#   * app pid must be unchanged across a step (a force-stop/restart invalidates the step)
#   * APK sha256 must be unchanged for the whole run (detects a reinstall)
#   * surface must stay HOME (rail present) at every step
# Any violation marks the step INVALID and stops the run; nothing is silently accepted.
param(
    [string]$Serial = '192.168.1.2:5555',
    [string]$Base   = 'C:\Users\HFRC\Documents\Craft Anything\ott-navigator-1-6-9-4-1\app\port\docs\devices\xiaomi-real\t190-baseline',
    [string]$Keys   = 'LEFT,UP,UP,RIGHT,RIGHT,DOWN,LEFT,UP',
    [int]$Settle    = 380,
    [int[]]$InicioXY = @(180, 1009)
)

$adb  = 'C:\Android\platform-tools\adb.exe'
$pkg  = 'com.hfrc.ottnavigator.uhdextreme'
$code = @{ 'UP' = 19; 'DOWN' = 20; 'LEFT' = 21; 'RIGHT' = 22 }

$keyList = @($Keys.Split(',') | ForEach-Object { $_.Trim() } | Where-Object { $_ })
$shots = Join-Path $Base 'shots'; $dumps = Join-Path $Base 'dumps'
New-Item -ItemType Directory -Force -Path $shots, $dumps | Out-Null

function AppPid {
    $r = & $adb -s $Serial shell "pidof $pkg" 2>$null
    if ($r) { return ($r -replace '\s','') } else { return '' }
}
function ApkSha {
    $p = (& $adb -s $Serial shell "pm path $pkg" 2>$null) -replace 'package:','' -replace '\s',''
    if (-not $p) { return '' }
    return ((& $adb -s $Serial shell "sha256sum '$p'" 2>$null) -split '\s+')[0]
}
function Capture([int]$idx) {
    $n = '{0:D3}' -f $idx
    & $adb -s $Serial shell "screencap -p /sdcard/shot_$n.png; uiautomator dump /sdcard/dump_$n.xml" | Out-Null
    & $adb -s $Serial pull "/sdcard/shot_$n.png" (Join-Path $shots "shot_$n.png") | Out-Null
    & $adb -s $Serial pull "/sdcard/dump_$n.xml"  (Join-Path $dumps "dump_$n.xml")  | Out-Null
}
function Probe([int]$idx) {
    $n = '{0:D3}' -f $idx
    $p = Join-Path $dumps "dump_$n.xml"
    if (-not (Test-Path $p)) { return @(0,'MISSING',0,'','','') }
    try {
        [xml]$x = Get-Content $p -Raw
        $nodes = @($x.SelectNodes('//node'))
        $rail  = @($nodes | Where-Object { $_.'content-desc' -eq 'Inicio' -and $_.clickable -eq 'true' }).Count
        $surface = if ($rail -gt 0) { 'HOME' } else { 'OTHER' }
        $f = @($nodes | Where-Object { $_.focused -eq 'true' })
        if ($f.Count -eq 0) { return @($nodes.Count,$surface,0,'','','') }
        $d = $f[0]
        $desc = if ($d.'content-desc') { $d.'content-desc' } else { $d.text }
        return @($nodes.Count,$surface,$f.Count,$desc,$d.bounds,$d.class)
    } catch { return @(-1,'PARSE_ERROR',-1,'','','') }
}

$shaStart = ApkSha
Write-Output "APK_SHA_START=$shaStart"

& $adb -s $Serial shell "input tap $($InicioXY[0]) $($InicioXY[1])" | Out-Null
Start-Sleep -Milliseconds 1600
$pidStart = AppPid
Capture 0
$info = Probe 0
Write-Output ("000 (none) pid={0} surface={1} focus='{2}' bounds={3}" -f $pidStart,$info[1],$info[3],$info[4])
$rows = New-Object System.Collections.Generic.List[string]
$rows.Add("idx`tkey`tutc`tpid_before`tpid_after`tsurface`tfocused_count`tfocused_desc`tfocused_bounds`tstatus")
$rows.Add("0`t(none)`t$([datetime]::UtcNow.ToString('o'))`t$pidStart`t$pidStart`t$($info[1])`t$($info[2])`t$($info[3])`t$($info[4])`t$([string]::Empty)")

if ($info[1] -ne 'HOME' -or -not $pidStart) {
    Write-Output "PREAMBLE_FAILED (surface=$($info[1]) pid='$pidStart') -- no DPAD sent"
    $rows | Set-Content -Path (Join-Path $Base 'steps_guarded.tsv') -Encoding utf8
    exit 2
}

for ($i = 0; $i -lt $keyList.Count; $i++) {
    $key = $keyList[$i]; $kc = $code[$key]
    if (-not $kc) { continue }
    $pidBefore = AppPid
    & $adb -s $Serial shell "input keyevent $kc" | Out-Null
    Start-Sleep -Milliseconds $Settle
    $idx = $i + 1
    Capture $idx
    $pidAfter = AppPid
    $info = Probe $idx
    $status = 'OK'
    if ($pidBefore -ne $pidAfter) { $status = 'INVALID_PID_CHANGED' }
    elseif ($info[1] -ne 'HOME')  { $status = 'INVALID_SURFACE_LOST' }
    elseif ($info[2] -eq 0)       { $status = 'INVALID_NO_FOCUS' }
    $rows.Add("$idx`t$key`t$([datetime]::UtcNow.ToString('o'))`t$pidBefore`t$pidAfter`t$($info[1])`t$($info[2])`t$($info[3])`t$($info[4])`t$status")
    Write-Output ("{0:D3} {1,-5} pid {2}->{3} surface={4} focus='{5}' b={6} [{7}]" -f $idx,$key,$pidBefore,$pidAfter,$info[1],$info[3],$info[4],$status)
    if ($status -ne 'OK') { Write-Output "STOP at $idx : $status"; break }
}

$shaEnd = ApkSha
Write-Output "APK_SHA_END=$shaEnd  UNCHANGED=$($shaStart -eq $shaEnd)"
$rows.Add("END`t`t`t`tsha_start=$shaStart`t`t`tsha_end=$shaEnd`tsha_equal=$($shaStart -eq $shaEnd)`t")
$rows | Set-Content -Path (Join-Path $Base 'steps_guarded.tsv') -Encoding utf8
Write-Output "WROTE steps_guarded.tsv"
