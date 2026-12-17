#requires -Version 5.1
<#
.SYNOPSIS
    Verify the built :app APK against the Fire OS / Leanback shell contract and write the report.

.DESCRIPTION
    Runs, against the base-flavor debug APK (per-ABI split, selected automatically):
      1. `aapt2 dump badging`            -> package, min/target SDK, launcher + leanback entries,
                                            banner, uses-feature, permissions
      2. `aapt2 dump xmltree`            -> activity attributes (orientation, configChanges,
                                            resizeableActivity, supportsPictureInPicture),
                                            both intent filters, PlaybackService +
                                            foregroundServiceType=mediaPlayback,
                                            networkSecurityConfig
      3. banner check                     -> the PNG actually packaged in the APK is exactly
                                            320x180, non-blank and carries bright text
                                            (scripts/verify_banner.py)
      4. no-GMS audit                     -> scripts/audit_no_gms.ps1 (graph + source + dex)

    Output: app/port/docs/manifest-verify.txt (override with -OutFile).
    Exit code: 0 = every contract check passed, 1 = at least one FAIL line.

.EXAMPLE
    pwsh -File app\port\scripts\verify_manifest.ps1
#>
[CmdletBinding()]
param(
    [string]$PortRoot = (Resolve-Path (Join-Path $PSScriptRoot '..')).Path,
    [string]$Aapt2 = (Join-Path $env:ANDROID_HOME 'build-tools\36.0.0\aapt2.exe'),
    [string]$OutFile,
    [string]$Python = 'python'
)

$ErrorActionPreference = 'Stop'
if (-not $OutFile) { $OutFile = Join-Path $PortRoot 'docs\manifest-verify.txt' }

# Since the flavors landed, the debug APK is per-flavor and per-ABI
# (app/build/outputs/apk/<flavor>/debug/app-<flavor>-<abi>-debug.apk). The manifest is identical
# across the ABI splits, so the arm64-v8a base split is the primary artifact; any base debug APK
# is a valid fallback.
$apkRoot = Join-Path $PortRoot 'app\build\outputs\apk'
$apkCandidates = @(
    (Join-Path $apkRoot 'base\debug\app-base-arm64-v8a-debug.apk'),
    (Join-Path $apkRoot 'base\debug\app-base-debug.apk')
)
$apk = $apkCandidates | Where-Object { Test-Path -LiteralPath $_ } | Select-Object -First 1
if (-not $apk) {
    $apk = Get-ChildItem -Path $apkRoot -Recurse -Filter 'app-base-*-debug.apk' -File -ErrorAction SilentlyContinue |
        Sort-Object FullName | Select-Object -First 1 -ExpandProperty FullName
}
$checks = New-Object System.Collections.Generic.List[object]
$sections = New-Object System.Collections.Generic.List[string]

function Add-Check([string]$name, [bool]$passed, [string]$detail) {
    $checks.Add([pscustomobject]@{ Name = $name; Passed = $passed; Detail = $detail })
}

function Add-Section([string]$title, [string]$command, [string]$output) {
    $sections.Add("## $title")
    $sections.Add('')
    $sections.Add('```')
    $sections.Add($command)
    $sections.Add('```')
    $sections.Add('')
    $sections.Add('```')
    $sections.Add($output.TrimEnd())
    $sections.Add('```')
    $sections.Add('')
}

if (-not $apk -or -not (Test-Path -LiteralPath $apk)) {
    Write-Host "FAIL no base debug APK under $apkRoot - run :app:assembleBaseDebug first"
    exit 1
}
if (-not (Test-Path -LiteralPath $Aapt2)) {
    Write-Host "FAIL aapt2 not found at $Aapt2 - install build-tools 36.0.0 or pass -Aapt2"
    exit 1
}

$apkInfo = Get-Item -LiteralPath $apk
$apkSha = (Get-FileHash -LiteralPath $apk -Algorithm SHA256).Hash

# ------------------------------------------------------------------ aapt2 badging
$badging = & $Aapt2 dump badging $apk 2>&1 | Out-String
$badgingExit = $LASTEXITCODE
Add-Section 'aapt2 dump badging' "`$ aapt2 dump badging $apk   (exit $badgingExit)" $badging

$packageLine = ($badging -split "`r?`n" | Where-Object { $_ -match "^package:" } | Select-Object -First 1)
$packageName = if ($packageLine -match "name='([^']+)'") { $Matches[1] } else { '' }
$minSdk = if ($badging -match "minSdkVersion:'([^']+)'") { $Matches[1] } else { '' }
$targetSdk = if ($badging -match "targetSdkVersion:'([^']+)'") { $Matches[1] } else { '' }
$launchable = ($badging -split "`r?`n" | Where-Object { $_ -match "^launchable-activity:" } | Select-Object -First 1)
$leanback = ($badging -split "`r?`n" | Where-Object { $_ -match "^leanback-launchable-activity:" } | Select-Object -First 1)
$applicationLine = ($badging -split "`r?`n" | Where-Object { $_ -match "^application:" } | Select-Object -First 1)

Add-Check 'package is com.hfrc.ottnavigator.uhdextreme' ($packageName -eq 'com.hfrc.ottnavigator.uhdextreme') "package=$packageName"
Add-Check 'minSdkVersion is 21' ($minSdk -eq '21') "minSdkVersion=$minSdk"
Add-Check 'targetSdkVersion is 36' ($targetSdk -eq '36') "targetSdkVersion=$targetSdk"
Add-Check 'MAIN/LAUNCHER entry present' ($launchable -match 'MainActivity') "$($launchable -replace '  +', ' ')"
Add-Check 'MAIN/LEANBACK_LAUNCHER entry present' ($leanback -match 'MainActivity') "$($leanback -replace '  +', ' ')"
Add-Check 'leanback entry carries the banner' ($leanback -match "banner='[^']*tv_banner\.png'") ($leanback -replace '  +', ' ')
Add-Check 'application declares the banner' ($applicationLine -match "banner='[^']*tv_banner\.png'") ($applicationLine -replace '  +', ' ')
Add-Check 'uses-feature leanback not required' ($badging -match "uses-feature-not-required: name='android\.software\.leanback'") 'android.software.leanback required=false'
Add-Check 'uses-feature touchscreen not required' ($badging -match "uses-feature-not-required: name='android\.hardware\.touchscreen'") 'android.hardware.touchscreen required=false'
Add-Check 'uses-feature picture_in_picture not required' ($badging -match "uses-feature-not-required: name='android\.software\.picture_in_picture'") 'android.software.picture_in_picture required=false'
Add-Check 'window orientation is landscape' ($badging -match "uses-feature: name='android\.hardware\.screen\.landscape'") 'implied android.hardware.screen.landscape'
foreach ($permission in @('android.permission.INTERNET', 'android.permission.FOREGROUND_SERVICE',
        'android.permission.FOREGROUND_SERVICE_MEDIA_PLAYBACK', 'android.permission.POST_NOTIFICATIONS')) {
    Add-Check "uses-permission $permission" ($badging -match [regex]::Escape("uses-permission: name='$permission'")) $permission
}

# ------------------------------------------------------------------ aapt2 xmltree (filtered)
$xmltree = & $Aapt2 dump xmltree --file AndroidManifest.xml $apk 2>&1 | Out-String
$xmltreeExit = $LASTEXITCODE
$xmltreeFiltered = ($xmltree -split "`r?`n" |
    Where-Object {
        $_ -match 'networkSecurityConfig|banner\(|screenOrientation|configChanges|resizeableActivity|supportsPictureInPicture|foregroundServiceType|PlaybackService|MainActivity|android\.intent\.category\.(LAUNCHER|LEANBACK_LAUNCHER)|android\.intent\.action\.MAIN|uses-feature|uses-permission'
    } | ForEach-Object { $_.Trim() }) -join "`n"
Add-Section 'aapt2 dump xmltree (manifest facts only; full tree reproducible with the command)' "`$ aapt2 dump xmltree --file AndroidManifest.xml $apk   (exit $xmltreeExit)" $xmltreeFiltered

Add-Check 'screenOrientation=landscape (0)' ($xmltree -match 'screenOrientation\(0x0101001e\)=0(\s|$)') 'screenOrientation=0'
Add-Check 'configChanges=orientation|screenSize|keyboardHidden|uiMode (0x6a0)' ($xmltree -match 'configChanges\(0x0101001f\)=0x000006a0') 'configChanges=0x6a0'
Add-Check 'resizeableActivity=true' ($xmltree -match 'resizeableActivity\(0x010104f6\)=true') 'resizeableActivity=true'
Add-Check 'supportsPictureInPicture=true' ($xmltree -match 'supportsPictureInPicture\(0x010104f7\)=true') 'supportsPictureInPicture=true'
Add-Check 'networkSecurityConfig declared' ($xmltree -match 'networkSecurityConfig\(0x01010527\)=@') 'networkSecurityConfig=@xml/network_security_config'
Add-Check 'PlaybackService declared' ($xmltree -match 'PlaybackService') 'com.hfrc.ottnavigator.uhdextreme.PlaybackService'
Add-Check 'PlaybackService is mediaPlayback (0x2)' ($xmltree -match 'foregroundServiceType\(0x01010599\)=0x00000002') 'foregroundServiceType=mediaPlayback'
Add-Check 'two MAIN actions (launcher + leanback filters)' (([regex]::Matches($xmltree, 'Raw: "android\.intent\.action\.MAIN"')).Count -eq 2) 'MAIN x2'
Add-Check 'LAUNCHER category in its own filter' (([regex]::Matches($xmltree, 'Raw: "android\.intent\.category\.LAUNCHER"')).Count -eq 1) 'LAUNCHER'
Add-Check 'LEANBACK_LAUNCHER category in its own filter' (([regex]::Matches($xmltree, 'Raw: "android\.intent\.category\.LEANBACK_LAUNCHER"')).Count -eq 1) 'LEANBACK_LAUNCHER'

# ------------------------------------------------------------------ packaged banner
$tempDir = Join-Path ([System.IO.Path]::GetTempPath()) ("manifest-verify-" + [guid]::NewGuid().ToString('N'))
New-Item -ItemType Directory -Path $tempDir | Out-Null
$bannerPath = Join-Path $tempDir 'tv_banner.png'
try {
    Add-Type -AssemblyName System.IO.Compression.FileSystem
    $zip = [System.IO.Compression.ZipFile]::OpenRead($apk)
    try {
        $entry = $zip.Entries | Where-Object { $_.FullName -match 'res/drawable[^/]*/tv_banner\.png$' } | Select-Object -First 1
        if (-not $entry) { throw 'res/drawable-*/tv_banner.png not found in the APK' }
        [System.IO.Compression.ZipFileExtensions]::ExtractToFile($entry, $bannerPath, $true)
        $bannerEntry = $entry.FullName
    }
    finally { $zip.Dispose() }

    $bannerVerify = & $Python (Join-Path $PortRoot 'scripts\verify_banner.py') $bannerPath 2>&1 | Out-String
    $bannerExit = $LASTEXITCODE
    Add-Section "packaged banner verification ($bannerEntry)" "`$ python scripts/verify_banner.py <apk>/$bannerEntry   (exit $bannerExit)" $bannerVerify
    Add-Check 'packaged banner is exactly 320x180 and non-blank' ($bannerExit -eq 0) 'verify_banner.py PASS'
}
catch {
    Add-Check 'packaged banner is exactly 320x180 and non-blank' $false $_.Exception.Message
}
finally {
    Remove-Item -LiteralPath $tempDir -Recurse -Force -ErrorAction SilentlyContinue
}

# ------------------------------------------------------------------ no-GMS audit
$auditOutput = & (Join-Path $PSScriptRoot 'audit_no_gms.ps1') -PortRoot $PortRoot 2>&1 | Out-String
$auditExit = $LASTEXITCODE
Add-Section 'no-GMS audit (Gradle graph + source tree + APK dex)' "`$ pwsh scripts/audit_no_gms.ps1   (exit $auditExit)" $auditOutput
Add-Check 'no GMS / Play / Firebase / Cast / Billing artifact' ($auditExit -eq 0) 'audit_no_gms.ps1 PASS'

# ------------------------------------------------------------------ report
$failed = @($checks | Where-Object { -not $_.Passed })
$header = @(
    '# :app shell / manifest verification',
    '',
    "Generated: $((Get-Date).ToString('yyyy-MM-ddTHH:mm:sszzz'))",
    "Workspace: $((Resolve-Path (Join-Path $PortRoot '..\..')).Path)",
    '',
    "APK: ``$apk``",
    "APK size: $($apkInfo.Length) bytes",
    "APK sha256: $apkSha",
    '',
    'Verifier entry points:',
    '',
    "- package: ``$packageName``",
    "- activity: ``$packageName/.MainActivity`` (declared as ``$packageName.MainActivity``)",
    "- service: ``$packageName/.PlaybackService`` (foregroundServiceType=mediaPlayback)",
    '',
    '## Contract checklist',
    ''
)
$body = New-Object System.Collections.Generic.List[string]
foreach ($check in $checks) {
    $mark = if ($check.Passed) { 'PASS' } else { 'FAIL' }
    $body.Add("- [$mark] $($check.Name) - $($check.Detail)")
}
$body.Add('')
$verdict = if ($failed.Count -eq 0) {
    "VERDICT: PASS - $($checks.Count)/$($checks.Count) shell contract checks passed (build-time only; no device execution)."
} else {
    "VERDICT: FAIL - $($failed.Count) of $($checks.Count) checks failed."
}
$report = ($header + $body + @($verdict, '') + $sections) -join "`n"
Set-Content -LiteralPath $OutFile -Value $report -Encoding UTF8

Write-Host "wrote $OutFile"
Write-Host $verdict
foreach ($check in $failed) { Write-Host "FAIL $($check.Name): $($check.Detail)" }
if ($failed.Count -eq 0) { exit 0 } else { exit 1 }
