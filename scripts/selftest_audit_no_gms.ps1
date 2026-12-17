#requires -Version 5.1
<#
.SYNOPSIS
    Self-test for audit_no_gms.ps1: proves the guard still catches real GMS usage and that the
    tree is clean once the fixture is removed.

.DESCRIPTION
    Creates two negative fixtures inside the audited tree:

      1. a temporary Kotlin file importing com.google.android.gms.common.GoogleApiAvailability,
      2. a temporary Gradle file with a fake com.google.android.gms:play-services-base coordinate,

    then runs `audit_no_gms.ps1` in a child process (source level only: -SkipGradle -SkipApk) and
    asserts it exits 1 and names both fixtures. The fixtures are removed in a finally block, then
    the audit runs again and must exit 0, report the capability-detection allowlist site and not
    mention any fixture.

    This proves the source guard is not silently broken by the allowlist: a real import or a real
    coordinate still fails, and the allowlist only excuses the one documented detection literal.

    Exit 0 = self-test passed (negative run failed as expected, clean run passed); 1 = self-test
    failed (details printed).

.EXAMPLE
    pwsh -File app\port\scripts\selftest_audit_no_gms.ps1
#>
[CmdletBinding()]
param(
    [string]$PortRoot = (Resolve-Path (Join-Path $PSScriptRoot '..')).Path
)

$ErrorActionPreference = 'Stop'
$audit = Join-Path $PSScriptRoot 'audit_no_gms.ps1'
if (-not (Test-Path -LiteralPath $audit)) {
    Write-Host "FAIL audit script not found: $audit"
    exit 1
}

$fixtures = @(
    @{
        Relative = 'app\src\main\kotlin\com\hfrc\ottnavigator\uhdextreme\__gms_audit_selftest__.kt'
        Content  = @'
package com.hfrc.ottnavigator.uhdextreme

// Negative fixture created and deleted by selftest_audit_no_gms.ps1: this import MUST fail the audit.
import com.google.android.gms.common.GoogleApiAvailability

internal val SELFTEST_GMS_CLASS: String = GoogleApiAvailability::class.java.name
'@
    },
    @{
        Relative = '__gms_audit_selftest__.gradle.kts'
        Content  = @'
// Negative fixture created and deleted by selftest_audit_no_gms.ps1: fake coordinate MUST fail the audit.
dependencies {
    implementation("com.google.android.gms:play-services-base:18.5.0")
}
'@
    }
)

$created = New-Object System.Collections.Generic.List[string]

function Remove-Fixtures {
    foreach ($relative in $created) {
        $full = Join-Path $PortRoot $relative
        if (Test-Path -LiteralPath $full) { Remove-Item -LiteralPath $full -Force }
    }
}
# Defensive cleanup of leftovers from an interrupted previous run.
foreach ($fixture in $fixtures) {
    $leftover = Join-Path $PortRoot $fixture.Relative
    if (Test-Path -LiteralPath $leftover) { Remove-Item -LiteralPath $leftover -Force }
}

$failures = New-Object System.Collections.Generic.List[string]
$negativeOutput = ''
$cleanOutput = ''

try {
    foreach ($fixture in $fixtures) {
        $full = Join-Path $PortRoot $fixture.Relative
        $directory = Split-Path -Parent $full
        if (-not (Test-Path -LiteralPath $directory)) { New-Item -ItemType Directory -Path $directory -Force | Out-Null }
        Set-Content -LiteralPath $full -Value $fixture.Content -Encoding utf8
        $created.Add($fixture.Relative)
    }
    Write-Host 'fixtures created:'
    $created | ForEach-Object { Write-Host "  $_" }

    $negativeOutput = & pwsh -NoProfile -File $audit -PortRoot $PortRoot -SkipGradle -SkipApk 2>&1 | Out-String
    $negativeExit = $LASTEXITCODE
    Write-Host ''
    Write-Host '--- negative run (with fixtures) ---'
    Write-Host $negativeOutput.TrimEnd()
    Write-Host "negative exit: $negativeExit (expected 1)"
}
finally {
    Remove-Fixtures
    $stillThere = @($created | Where-Object { Test-Path -LiteralPath (Join-Path $PortRoot $_) }).Count
    Write-Host ''
    Write-Host "fixtures removed: $($stillThere -eq 0) ($($created.Count) created, $stillThere left)"
}

$cleanOutput = & pwsh -NoProfile -File $audit -PortRoot $PortRoot -SkipGradle -SkipApk 2>&1 | Out-String
$cleanExit = $LASTEXITCODE
Write-Host ''
Write-Host '--- clean run (fixtures removed) ---'
Write-Host $cleanOutput.TrimEnd()
Write-Host "clean exit: $cleanExit (expected 0)"

# ---------------------------------------------------------------- assertions
if ($negativeExit -ne 1) { $failures.Add("negative run exit $negativeExit, expected 1") }
if ($negativeOutput -notmatch '__gms_audit_selftest__\.kt:\d+: import com\.google\.android\.gms') {
    $failures.Add('negative run did not report the Kotlin GMS import fixture')
}
if ($negativeOutput -notmatch '__gms_audit_selftest__\.gradle\.kts:\d+: implementation\("com\.google\.android\.gms') {
    $failures.Add('negative run did not report the fake Gradle GMS coordinate fixture')
}
if ($cleanExit -ne 0) { $failures.Add("clean run exit $cleanExit, expected 0") }
if ($cleanOutput -notmatch 'ALLOW app/src/main/kotlin/com/hfrc/ottnavigator/uhdextreme/probe/AndroidCapabilityProbe\.kt:\d+') {
    $failures.Add('clean run did not report the capability-detection allowlist site')
}
if ($cleanOutput -match '__gms_audit_selftest__') {
    $failures.Add('clean run still mentions a fixture (cleanup or scan inclusion is wrong)')
}
if (@($created | Where-Object { Test-Path -LiteralPath (Join-Path $PortRoot $_) }).Count -gt 0) {
    $failures.Add('a fixture file still exists after cleanup')
}

# ---------------------------------------------------------------- verdict
Write-Host ''
if ($failures.Count -eq 0) {
    Write-Host 'SELF-TEST PASS: negative fixtures fail the audit (exit 1), removal restores exit 0, allowlist reported'
    exit 0
}

Write-Host 'SELF-TEST FAIL:'
$failures | ForEach-Object { Write-Host "  - $_" }
exit 1
