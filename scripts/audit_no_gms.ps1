#requires -Version 5.1
<#
.SYNOPSIS
    No-GMS audit for the Android port: dependencies, built APK dex files, and source references.

.DESCRIPTION
    LAW: the GMS prohibition is about ARTIFACTS and DEPENDENCIES (com.google.android.gms,
    play-services, Google Play Core, Firebase, Cast, Billing), not about the app's own
    capability-detection string. The app MUST be able to ask PackageManager whether GMS is
    installed, because that is how the Fire TV quirk's confirmation `gms_available=false` is
    produced (AndroidCapabilityProbe.detectGms -> GMS_PACKAGE). A blanket source-text ban would
    make that confirmation impossible and would be gamed by obfuscation anyway.

    Audit levels, in order of authority:

      1. Gradle dependency graph  (AUTHORITATIVE)
         `gradlew :app:dependencies` for baseDebugRuntimeClasspath and fullDebugRuntimeClasspath.
         Any GMS/Play/Firebase/Cast/Billing coordinate fails. The allowlist does NOT apply here.

      2. Built APK classes*.dex   (AUTHORITATIVE)
         Every debug APK of both flavors, every classes*.dex scanned for the same package
         strings. Any hit fails. The allowlist does NOT apply here.

      3. Source tree              (BEST-EFFORT GUARD)
         Kotlin/Java/XML/Gradle/properties files, comment lines skipped. This level fails on
         imports, class references, dependencies or manifest components that name a forbidden
         family, EXCEPT for the exact capability-detection sites listed in $detectionAllowlist
         below. An allowlisted line is reported as "detection allowlist" with file:line; it is
         never silent, and an allowlist entry is scoped to one file + one exact line pattern.

    Detection allowlist (the only permitted place where a forbidden literal may appear):

      - app/src/main/kotlin/com/hfrc/ottnavigator/uhdextreme/probe/AndroidCapabilityProbe.kt
        line: const val GMS_PACKAGE: String = "com.google.android.gms"
        reason: the PackageManager presence probe behind the Fire TV quirk confirmation.

    Anything else is a finding: a second literal in the same file, an import, a Gradle
    coordinate, a manifest <meta-data>/<service> entry, or a class reference outside that line.

    Self-test: `pwsh -File app\port\scripts\selftest_audit_no_gms.ps1` creates a temporary
    Kotlin file with `import com.google.android.gms.common.GoogleApiAvailability` plus a fake
    Gradle coordinate, proves this script exits 1, removes them and proves it exits 0 again.

    Exit code 0 = clean on every level that was checked; 1 = at least one real hit (printed).

.EXAMPLE
    pwsh -File app\port\scripts\audit_no_gms.ps1

.EXAMPLE
    pwsh -File app\port\scripts\audit_no_gms.ps1 -SkipGradle -SkipApk   # source level only

.EXAMPLE
    pwsh -File app\port\scripts\selftest_audit_no_gms.ps1               # negative + positive proof
#>
[CmdletBinding()]
param(
    [string]$PortRoot = (Resolve-Path (Join-Path $PSScriptRoot '..')).Path,
    [switch]$SkipGradle,
    [switch]$SkipApk
)

$ErrorActionPreference = 'Stop'

# Forbidden families. Family names cover coordinates (dependency graph), package paths (dex) and
# source references (package literals + the GMS/Play class names an import or a call would use).
$pattern = 'com\.google\.android\.gms|com\.google\.android\.play|com\.google\.firebase|com\.google\.android\.cast|com\.android\.billingclient|play-services|GoogleApiAvailability|GoogleApiClient|GoogleSignInClient|FirebaseAnalytics|FirebaseMessaging|FirebaseApp|BillingClient'
$dexProbes = @('com/google/android/gms', 'com/google/android/play', 'com/google/firebase', 'com/google/android/cast', 'com/android/billingclient', 'play-services')

# Exact capability-detection sites. Scoped to one relative path + one anchored line pattern, so a
# second literal elsewhere (even in the same file) is still a finding. Updating the probe requires
# updating this entry in the same change: that is intentional, the allowlist must stay visible.
$detectionAllowlist = @(
    @{
        RelativePath = 'app/src/main/kotlin/com/hfrc/ottnavigator/uhdextreme/probe/AndroidCapabilityProbe.kt'
        LinePattern  = '^\s*const val GMS_PACKAGE: String = "com\.google\.android\.gms"\s*$'
        Reason       = 'PackageManager presence probe (GMS_PACKAGE -> getPackageInfo) that confirms the Fire TV quirk gms_available=false'
    }
)

$findings = New-Object System.Collections.Generic.List[string]
# Flavor variants: base is the compliance build, full adds the optional engines. Both are audited.
$configurations = @('baseDebugRuntimeClasspath', 'fullDebugRuntimeClasspath')
$apkRoot = Join-Path $PortRoot 'app\build\outputs\apk'

function Invoke-SourceScan {
    param([string]$Root)

    $sourceExtensions = @('.kt', '.java', '.kts', '.gradle', '.xml', '.properties', '.toml', '.pro')
    $files = New-Object System.Collections.Generic.List[System.IO.FileInfo]
    Get-ChildItem -Path (Join-Path $Root 'app\src') -Recurse -File -ErrorAction SilentlyContinue |
        Where-Object { $sourceExtensions -contains $_.Extension } |
        ForEach-Object { $files.Add($_) }
    # Every build script in every module plus the root build files: a GMS dependency would be added
    # there, so they are part of the source audit even though they are not under app/src.
    Get-ChildItem -Path $Root -Recurse -File -ErrorAction SilentlyContinue |
        Where-Object {
            $sourceExtensions -contains $_.Extension -and
            $_.FullName -notmatch '\\(build|\.gradle|\.tools|\.git|docs|scripts)\\'
        } |
        ForEach-Object { $files.Add($_) }
    $files = @($files | Sort-Object FullName -Unique)

    $result = [pscustomobject]@{
        Scanned     = $files.Count
        Findings    = (New-Object System.Collections.Generic.List[string])
        Allowlisted = (New-Object System.Collections.Generic.List[object])
    }

    foreach ($file in $files) {
        $relative = ($file.FullName.Substring($Root.Length).TrimStart('\')) -replace '\\', '/'
        $lineNumber = 0
        foreach ($line in Get-Content -LiteralPath $file.FullName) {
            $lineNumber++
            $trimmed = $line.Trim()
            # Comment lines are documentation, not usage: a comment naming the forbidden families is
            # exactly how this project records the law, so they are skipped.
            if ($trimmed.StartsWith('//') -or $trimmed.StartsWith('*') -or $trimmed.StartsWith('/*') -or
                $trimmed.StartsWith('<!--') -or $trimmed.StartsWith('#')) {
                continue
            }
            if ($line -notmatch $pattern) { continue }

            $allowed = $null
            foreach ($entry in $detectionAllowlist) {
                if ($relative -eq $entry.RelativePath -and $line -match $entry.LinePattern) {
                    $allowed = $entry
                    break
                }
            }
            if ($allowed) {
                $result.Allowlisted.Add([pscustomobject]@{
                        File   = $relative
                        Line   = $lineNumber
                        Text   = $trimmed
                        Reason = $allowed.Reason
                    })
            }
            else {
                $result.Findings.Add("${relative}:${lineNumber}: $trimmed")
            }
        }
    }
    return $result
}

Write-Host "no-GMS audit of the Android port (port root: $PortRoot)"
Write-Host 'rule: GMS/Play/Firebase/Cast/Billing ARTIFACTS are banned; one capability-detection literal is allowed'
Write-Host "forbidden pattern: $pattern"
Write-Host "detection allowlist entries: $($detectionAllowlist.Count)"

# ---------------------------------------------------------------- 1. Gradle graph (authoritative)
Write-Host ''
Write-Host "== 1. Gradle dependency graph (AUTHORITATIVE) ($($configurations -join ', ')) =="
if ($SkipGradle) {
    Write-Host 'SKIPPED (-SkipGradle)'
}
else {
    foreach ($configuration in $configurations) {
        $gradleOutput = & (Join-Path $PortRoot 'gradlew.bat') -p $PortRoot ':app:dependencies' '--configuration' $configuration '--console=plain' 2>&1 | Out-String
        $gradleExit = $LASTEXITCODE
        Write-Host "$configuration gradle exit: $gradleExit"
        if ($gradleExit -ne 0) {
            $findings.Add("gradle :app:dependencies ($configuration) exited $gradleExit")
        }
        $graphHits = @($gradleOutput -split "`r?`n" | Where-Object { $_ -match $pattern })
        if ($graphHits.Count -eq 0) {
            Write-Host "PASS no GMS-family coordinate in $configuration (allowlist does not apply)"
        }
        else {
            Write-Host "FAIL $($graphHits.Count) GMS-family line(s) in $configuration`:"
            $graphHits | ForEach-Object { Write-Host "  $_" }
            $findings.Add("$($graphHits.Count) GMS-family coordinate line(s) in $configuration")
        }
    }
}

# ---------------------------------------------------------------- 2. Source tree
Write-Host ''
Write-Host '== 2. Source tree (best-effort guard; imports/manifest/deps still fail) =='
$source = Invoke-SourceScan -Root $PortRoot
Write-Host "files scanned: $($source.Scanned)"
if ($source.Allowlisted.Count -eq 0) {
    Write-Host 'detection allowlist: 0 sites matched (expected 1 - if the probe moved, update the allowlist and this audit together)'
}
else {
    Write-Host "detection allowlist: $($source.Allowlisted.Count) site(s)"
    foreach ($entry in $source.Allowlisted) {
        Write-Host "  ALLOW $($entry.File):$($entry.Line)  [$($entry.Text)]  ($($entry.Reason))"
    }
}
if ($source.Findings.Count -eq 0) {
    Write-Host "PASS no forbidden GMS-family reference outside the detection allowlist in $($source.Scanned) source file(s)"
}
else {
    Write-Host "FAIL $($source.Findings.Count) source hit(s) outside the detection allowlist:"
    $source.Findings | ForEach-Object { Write-Host "  $_" }
    $findings.Add("$($source.Findings.Count) GMS-family source reference(s) outside the detection allowlist")
}

# ---------------------------------------------------------------- 3. Built APKs (authoritative)
Write-Host ''
Write-Host '== 3. Built APKs (AUTHORITATIVE; debug variants, one APK per flavor) =='
if ($SkipApk) {
    Write-Host 'SKIPPED (-SkipApk)'
}
else {
    $debugApks = @(
        Get-ChildItem -Path $apkRoot -Recurse -Filter '*.apk' -File -ErrorAction SilentlyContinue |
            Where-Object { $_.FullName -match '\\debug\\' -and $_.Name -match '^app-(base|full)-.*debug\.apk$' } |
            Sort-Object FullName
    )
    # ABI splits of the same flavor carry identical dex files; scanning one split per flavor keeps the
    # audit honest without reading the same ~11 MB dex set nine times.
    $scanTargets = New-Object System.Collections.Generic.List[System.IO.FileInfo]
    $seenFlavors = @{}
    foreach ($apk in $debugApks) {
        $flavor = if ($apk.FullName -match '\\base\\') { 'base' } else { 'full' }
        if (-not $seenFlavors.ContainsKey($flavor)) {
            $seenFlavors[$flavor] = $true
            $scanTargets.Add($apk)
        }
    }
    if ($scanTargets.Count -eq 0) {
        Write-Host "SKIPPED no debug APK under $apkRoot (run :app:assembleBaseDebug :app:assembleFullDebug first)"
    }
    else {
        Write-Host "debug APKs found: $($debugApks.Count); scanning $($scanTargets.Count) (one per flavor; ABI splits share dex)"
        Add-Type -AssemblyName System.IO.Compression.FileSystem
        foreach ($apk in $scanTargets) {
            $apkHits = New-Object System.Collections.Generic.List[string]
            $zip = [System.IO.Compression.ZipFile]::OpenRead($apk.FullName)
            try {
                $dexEntries = @($zip.Entries | Where-Object { $_.FullName -match '^classes[0-9]*\.dex$' })
                foreach ($entry in $dexEntries) {
                    $stream = $entry.Open()
                    try {
                        $memory = New-Object System.IO.MemoryStream
                        $stream.CopyTo($memory)
                        $text = [System.Text.Encoding]::ASCII.GetString($memory.ToArray())
                    }
                    finally {
                        $stream.Dispose()
                    }
                    foreach ($probe in $dexProbes) {
                        $count = ([regex]::Matches($text, [regex]::Escape($probe))).Count
                        if ($count -gt 0) {
                            $apkHits.Add("$($entry.FullName): '$probe' x$count")
                        }
                    }
                }
            }
            finally {
                $zip.Dispose()
            }
            if ($apkHits.Count -eq 0) {
                Write-Host "PASS $($apk.Name): no GMS-family package string in $($dexEntries.Count) dex entry(ies) (allowlist does not apply)"
            }
            else {
                Write-Host "FAIL $($apk.Name): $($apkHits.Count) dex hit(s):"
                $apkHits | ForEach-Object { Write-Host "  $_" }
                $findings.Add("$($apkHits.Count) GMS-family string(s) in $($apk.Name)")
            }
        }
    }
}

# ---------------------------------------------------------------- verdict
Write-Host ''
if ($findings.Count -eq 0) {
    Write-Host "AUDIT PASS: no GMS / Google Play / Firebase / Cast / Billing artifact anywhere checked; $($source.Allowlisted.Count) allowlisted detection site(s)"
    exit 0
}

Write-Host 'AUDIT FAIL:'
$findings | ForEach-Object { Write-Host "  - $_" }
exit 1
