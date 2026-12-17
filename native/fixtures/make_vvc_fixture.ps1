#Requires -Version 5.1
<#
.SYNOPSIS
    Produces the hash-pinned VVC fragmented-MP4 fixture from a JVET conformance bitstream.

.DESCRIPTION
    The project needs a short, real VVC sample in fragmented MP4 with a `vvc1` and a `vvi1`
    sample entry so that a later on-device run can prove the decode path end to end. Nothing
    on this host can *encode* VVC, so the fixture is built as:

        JVET conformance bitstream (Annex B, upstream MD5 verified)
          -> fragmented MP4 with FFmpeg's own mov muxer (vvcC writer)

    Provenance is enforced, not assumed:
      * the .zip is pinned by URL + SHA-256,
      * the extracted .bit is checked against the MD5 that ships inside the .zip
        (an upstream checksum, not one we invented) AND against a pinned SHA-256,
      * the muxer is recorded by version/build string,
      * the produced .mp4 files are verified by fixtures/verify_vvc_fixture.py, an
        independent ISO-BMFF box walker (no FFmpeg involved), and hashed into
        fixtures/FIXTURE_MANIFEST.json.

    muxing uses the host FFmpeg only as a *generator tool*; no foreign binary is shipped.

.PARAMETER Ffmpeg
    ffmpeg.exe used to mux. Default: ffmpeg on PATH.

.PARAMETER Force
    Re-download and re-mux even when the outputs already exist.

.EXAMPLE
    powershell -ExecutionPolicy Bypass -File app/port/native/fixtures/make_vvc_fixture.ps1
#>
[CmdletBinding()]
param(
    [string] $Ffmpeg,
    [switch] $Force
)

Set-StrictMode -Version 2.0
$ErrorActionPreference = 'Stop'

# --------------------------------------------------------------------------- pins
$Pin = [ordered]@{
    Name          = '8b400_A_Bytedance_2'
    Source        = 'JVET VVC conformance bitstream exchange (FDIS)'
    Url           = 'https://www.itu.int/wftp3/av-arch/jvet-site/bitstream_exchange/VVC/FDIS/8b400_A_Bytedance_2.zip'
    ZipSha256     = 'ECF113475B8281559DB461F276A8F599C053C3EE908E2DA0F468CF59FCF571B6'
    ZipBytes      = 44770
    BitName       = '8b400_A_Bytedance_2.bit'
    BitMd5        = '59574C6B710BF9FD6A4C51A2636E8EB2'    # shipped inside the .zip as .md5
    BitSha256     = '268C753C0EC123C6F11B19B5C56FDB5FC3F545CC60CCA60F6EAEB0B179C53E78'
    BitBytes      = 42256
    Content       = '8-bit 4:0:0, Main10 profile / Main tier / Level 3.1, 832x480 @ 50 fps, 49 frames'
}

$FixtureRoot = $PSScriptRoot
$BitDir = Join-Path $FixtureRoot 'bitstreams'
$OutDir = Join-Path $FixtureRoot 'fmp4'
New-Item -ItemType Directory -Force -Path $BitDir, $OutDir | Out-Null

function Get-Sha256Hex { param([string] $Path) return (Get-FileHash -LiteralPath $Path -Algorithm SHA256).Hash }
function Get-Md5Hex { param([string] $Path) return (Get-FileHash -LiteralPath $Path -Algorithm MD5).Hash }

# --------------------------------------------------------------------------- 1. bitstream
$zip = Join-Path $BitDir ($Pin.Name + '.zip')
if ($Force -and (Test-Path $zip)) { Remove-Item $zip -Force }
if (-not (Test-Path $zip)) {
    Write-Host ("[1/4] fetching {0}" -f $Pin.Url)
    & curl.exe -L --fail --silent --show-error --retry 3 --connect-timeout 30 -o $zip $Pin.Url
    if ($LASTEXITCODE -ne 0) { throw "download failed: $($Pin.Url)" }
}
else { Write-Host ("[1/4] using cached {0}" -f $zip) }

$zipSha = Get-Sha256Hex $zip
Write-Host ("      zip {0} bytes sha256 {1}" -f (Get-Item $zip).Length, $zipSha)
if ($zipSha -ne $Pin.ZipSha256) { throw "ZIP SHA-256 mismatch: expected $($Pin.ZipSha256), got $zipSha" }
if ((Get-Item $zip).Length -ne $Pin.ZipBytes) { throw "ZIP size mismatch" }
Write-Host '      zip SHA-256 OK' -ForegroundColor Green

Add-Type -AssemblyName System.IO.Compression.FileSystem
$archive = [System.IO.Compression.ZipFile]::OpenRead($zip)
try {
    foreach ($e in $archive.Entries) {
        $dst = Join-Path $BitDir $e.FullName
        if ($Force -or -not (Test-Path $dst)) { [System.IO.Compression.ZipFileExtensions]::ExtractToFile($e, $dst, $true) }
    }
}
finally { $archive.Dispose() }

$bit = Join-Path $BitDir $Pin.BitName
$bitSha = Get-Sha256Hex $bit
$bitMd5 = Get-Md5Hex $bit
Write-Host ("      bit {0} bytes, md5 {1}, sha256 {2}" -f (Get-Item $bit).Length, $bitMd5, $bitSha)
if ($bitSha -ne $Pin.BitSha256) { throw "bitstream SHA-256 mismatch: expected $($Pin.BitSha256), got $bitSha" }
if ($bitMd5 -ne $Pin.BitMd5) { throw "bitstream MD5 mismatch vs the upstream .md5 shipped in the zip: expected $($Pin.BitMd5), got $bitMd5" }
Write-Host '      bitstream MD5 matches the upstream checksum shipped in the zip' -ForegroundColor Green
Write-Host '      bitstream SHA-256 OK' -ForegroundColor Green

# --------------------------------------------------------------------------- 2. muxer
if (-not $Ffmpeg) {
    $c = Get-Command ffmpeg.exe -ErrorAction SilentlyContinue | Select-Object -First 1
    if (-not $c) { $c = Get-Command ffmpeg -ErrorAction SilentlyContinue | Select-Object -First 1 }
    if (-not $c) { throw 'ffmpeg.exe not found on PATH. Pass -Ffmpeg <path> (any build with the mov muxer and VVC support, e.g. 7.1+).' }
    $Ffmpeg = $c.Source
}
$ffVer = (& $Ffmpeg -hide_banner -version 2>&1 | Select-Object -First 1)
Write-Host ("[2/4] muxer: {0}" -f $Ffmpeg)
Write-Host ("      {0}" -f $ffVer)

# --------------------------------------------------------------------------- 3. mux
$targets = @(
    @{ Tag = 'vvc1'; File = 'vvc-8b400-vvc1.mp4'; Note = 'out-of-band parameter sets (vvcC carries the PS arrays, array_completeness=1)' },
    @{ Tag = 'vvi1'; File = 'vvc-8b400-vvi1.mp4'; Note = 'in-band parameter sets allowed (vvcC carries PTL, array_completeness=0)' }
)
foreach ($t in $targets) {
    $outPath = Join-Path $OutDir $t.File
    if ((Test-Path $outPath) -and -not $Force) { Write-Host ("[3/4] keeping existing {0}" -f $outPath); continue }
    Write-Host ("[3/4] muxing {0} ({1})" -f $t.File, $t.Tag)
    $ffArgs = @(
        '-hide_banner', '-nostdin', '-y',
        '-fflags', '+genpts', '-r', '50',
        '-i', $bit,
        '-c', 'copy',
        '-tag:v', $t.Tag,
        '-movflags', '+frag_keyframe+empty_moov+default_base_moof',
        '-f', 'mp4', $outPath
    )
    # ffmpeg writes its banner/progress to stderr; with $ErrorActionPreference='Stop' any
    # stderr line from a native tool becomes a terminating error, so drop it locally.
    $prevEap = $ErrorActionPreference
    $ErrorActionPreference = 'Continue'
    try {
        $global:LASTEXITCODE = 0
        & $Ffmpeg @ffArgs 2>&1 |
            Select-String 'Output #0|Stream #0:0|video:' | ForEach-Object { "      $($_.Line)" }
        $ffExit = $global:LASTEXITCODE
    }
    finally { $ErrorActionPreference = $prevEap }
    if ($ffExit -ne 0) { throw "ffmpeg failed for $($t.Tag) (exit $ffExit)" }
    if (-not (Test-Path $outPath)) { throw "ffmpeg produced no $outPath" }
}

# --------------------------------------------------------------------------- 4. verify + manifest
Write-Host '[4/4] verifying the fixtures with the independent box walker'
$verifier = Join-Path $FixtureRoot 'verify_vvc_fixture.py'
$py = (Get-Command python.exe -ErrorAction SilentlyContinue | Select-Object -First 1).Source
if (-not $py) { $py = (Get-Command python -ErrorAction SilentlyContinue | Select-Object -First 1).Source }
if (-not $py) { throw 'python not found; needed to run verify_vvc_fixture.py' }
& $py $verifier 2>&1 | ForEach-Object { "      $_" }
$verifyExit = $LASTEXITCODE

$manifest = [ordered]@{
    generatedAt   = (Get-Date).ToString('o')
    purpose       = 'Hash-pinned VVC fMP4 fixtures for on-device decode validation (device evidence is BLOCKED: no ADB device)'
    bitstream     = [ordered]@{
        name        = $Pin.BitName
        source      = $Pin.Source
        url         = $Pin.Url
        zipSha256   = $Pin.ZipSha256
        zipBytes    = $Pin.ZipBytes
        sha256      = $Pin.BitSha256
        md5         = $Pin.BitMd5
        md5Verified = 'matches the .md5 shipped inside the upstream zip'
        bytes       = $Pin.BitBytes
        content     = $Pin.Content
    }
    generator     = [ordered]@{
        tool      = $Ffmpeg
        version   = $ffVer
        command   = 'ffmpeg -fflags +genpts -r 50 -i <bit> -c copy -tag:v <vvc1|vvi1> -movflags +frag_keyframe+empty_moov+default_base_moof -f mp4 <out>'
        note      = 'host FFmpeg is the muxer only; no foreign library is shipped'
    }
    fixtures      = @()
    verification  = $(if ($verifyExit -eq 0) { 'verify_vvc_fixture.py PASS' } else { 'verify_vvc_fixture.py FAIL' })
}
foreach ($t in $targets) {
    $p = Join-Path $OutDir $t.File
    if (Test-Path $p) {
        $manifest.fixtures += [ordered]@{
            file    = 'fmp4/' + $t.File
            tag     = $t.Tag
            bytes   = (Get-Item $p).Length
            sha256  = (Get-Sha256Hex $p)
            sampleEntry = $t.Tag
            note    = $t.Note
        }
    }
}
$manifest | ConvertTo-Json -Depth 8 | Set-Content -LiteralPath (Join-Path $FixtureRoot 'FIXTURE_MANIFEST.json') -Encoding utf8
Write-Host ''
Write-Host '=== fixtures ==='
$manifest.fixtures | ForEach-Object { Write-Host ("  {0}  {1} bytes  {2}" -f $_.file, $_.bytes, $_.sha256) }
Write-Host ("manifest: {0}" -f (Join-Path $FixtureRoot 'FIXTURE_MANIFEST.json'))
if ($verifyExit -ne 0) { Write-Host 'FAILED: fixture verification did not pass' -ForegroundColor Red; exit 1 }
Write-Host 'OK: VVC fMP4 fixtures generated, hash-pinned and structurally verified.' -ForegroundColor Green
exit 0
