#requires -Version 5.1
<#
.SYNOPSIS
    APK size gate for the base release flavor.

.DESCRIPTION
    Builds `:app:assembleBaseRelease` (unless -SkipBuild) and then reports the size of every
    produced base-release APK. With ABI splits enabled the build emits one APK per ABI
    (arm64-v8a, armeabi-v7a, x86_64); if the current skeleton has no native libraries yet the
    build may emit a single split-less APK instead - both layouts are handled and labelled.

    The gate fails (exit 1) when any base-release APK is larger than -MaxMb (default 45 MiB,
    measured in 1 MiB = 1048576 bytes). Exit 0 means every APK is within budget.

.PARAMETER SkipBuild
    Do not run Gradle; only inspect APKs that are already on disk.

.PARAMETER MaxMb
    Size limit in MiB applied to every base-release APK (default 45).

.EXAMPLE
    pwsh -File app\port\tools\check_apk_size.ps1

.EXAMPLE
    pwsh -File app\port\tools\check_apk_size.ps1 -SkipBuild
#>
[CmdletBinding()]
param(
    [string]$PortRoot = (Resolve-Path (Join-Path $PSScriptRoot '..')).Path,
    [int]$MaxMb = 45,
    [switch]$SkipBuild
)

$ErrorActionPreference = 'Stop'
$apkRoot = Join-Path $PortRoot 'app\build\outputs\apk'
$gradlew = Join-Path $PortRoot 'gradlew.bat'

Write-Host "APK size gate - base release, limit $MaxMb MiB per ABI"
Write-Host "port root: $PortRoot"

if ($SkipBuild) {
    Write-Host 'build: SKIPPED (-SkipBuild)'
}
else {
    $buildLog = Join-Path ([System.IO.Path]::GetTempPath()) 'check_apk_size_build.log'
    & $gradlew -p $PortRoot ':app:assembleBaseRelease' '--console=plain' 2>&1 | Tee-Object -FilePath $buildLog | Out-Host
    $buildExit = $LASTEXITCODE
    Write-Host "gradle :app:assembleBaseRelease exit: $buildExit (log: $buildLog)"
    if ($buildExit -ne 0) {
        Write-Host 'FAIL build failed; no size verdict is possible'
        exit 1
    }
}

$releaseDir = Join-Path $apkRoot 'base\release'
$apks = @()
if (Test-Path -LiteralPath $releaseDir) {
    $apks = @(Get-ChildItem -LiteralPath $releaseDir -Filter '*.apk' -File | Sort-Object Name)
}
if ($apks.Count -eq 0) {
    Write-Host "FAIL no base-release APK found under $releaseDir"
    exit 1
}

$knownAbis = @('arm64-v8a', 'armeabi-v7a', 'x86_64', 'universal')
$failures = New-Object System.Collections.Generic.List[string]
Write-Host ''
Write-Host ('{0,-44} {1,-14} {2,12} {3,9} {4}' -f 'APK', 'ABI', 'bytes', 'MiB', 'verdict')

foreach ($apk in $apks) {
    $abi = 'no-abi-split'
    foreach ($candidate in $knownAbis) {
        if ($apk.Name -match ("-" + [regex]::Escape($candidate) + "-release")) {
            $abi = $candidate
            break
        }
    }
    $mib = $apk.Length / 1MB
    $within = $mib -le $MaxMb
    if (-not $within) { $failures.Add("$($apk.Name) ($abi) is $([math]::Round($mib, 2)) MiB > $MaxMb MiB") }
    $verdict = if ($within) { 'PASS' } else { 'FAIL' }
    Write-Host ('{0,-44} {1,-14} {2,12} {3,9} {4}' -f $apk.Name, $abi, $apk.Length, [math]::Round($mib, 2), $verdict)
    Write-Host ("SIZE apk={0} abi={1} bytes={2} mib={3} limit_mib={4} pass={5}" -f $apk.Name, $abi, $apk.Length, [math]::Round($mib, 2), $MaxMb, $within)
}

Write-Host ''
if ($apks.Count -eq 1 -and ($apks[0].Name -notmatch '-(arm64-v8a|armeabi-v7a|x86_64)-release')) {
    Write-Host 'NOTE the build produced a single split-less APK: the skeleton has no native libraries yet,'
    Write-Host '     so AGP has no ABI payload to split. Per-ABI APKs appear once :player:mpv / :module:vvc /'
    Write-Host '     :module:ll package .so files (see docs/BUILD.md). The gate already applies to each output.'
}

if ($failures.Count -gt 0) {
    Write-Host 'SIZE GATE FAIL:'
    $failures | ForEach-Object { Write-Host "  - $_" }
    exit 1
}

Write-Host "SIZE GATE PASS: $($apks.Count) base-release APK(s), all <= $MaxMb MiB"
exit 0
