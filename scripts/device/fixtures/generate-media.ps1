#Requires -Version 5.1
<#
.SYNOPSIS
  Generate the LAN fixture media used by the device harness.

.DESCRIPTION
  Creates, in -OutDir (default: scripts/device/fixtures/media):

    base.ts         12 s H.264/AAC MPEG-TS (testsrc2 + 440 Hz sine), GOP-aligned
    seg000.ts ...   HLS segments (~2 s each) copied from base.ts
    index.m3u8      the segment listing (used only to learn real durations)
    meta.json       duration/segment metadata read by server.py

  Inputs are synthetic test patterns, not content. ffmpeg is resolved with
  -Ffmpeg, $env:FFMPEG, PATH, then the WinGet package folder.

.EXAMPLE
  pwsh -NoProfile -File app/port/scripts/device/fixtures/generate-media.ps1
.EXAMPLE
  pwsh -NoProfile -File app/port/scripts/device/fixtures/generate-media.ps1 -OutDir D:\uhd-fixtures -Force
#>
[CmdletBinding()]
param(
  [string]$Ffmpeg = '',
  [string]$OutDir = '',
  [int]$Duration = 60,
  [int]$Width = 1280,
  [int]$Height = 720,
  [int]$Fps = 30,
  [int]$SegmentSeconds = 2,
  [switch]$Force
)

$ErrorActionPreference = 'Stop'

try {
  . "$PSScriptRoot\..\common.ps1"

  $ffmpegPath = Resolve-FfmpegPath -Ffmpeg $Ffmpeg
  if (-not $OutDir) { $OutDir = Join-Path $PSScriptRoot 'media' }
  if (-not [System.IO.Path]::IsPathRooted($OutDir)) { $OutDir = Join-Path (Get-Location).Path $OutDir }
  if (-not (Test-Path -LiteralPath $OutDir)) { [void](New-Item -ItemType Directory -Path $OutDir -Force) }

  Write-Output '== fixtures: generate-media =='
  Write-Output ("ffmpeg    : {0}" -f $ffmpegPath)
  Write-Output ("outDir    : {0}" -f $OutDir)

  $baseTs = Join-Path $OutDir 'base.ts'
  $indexM3u8 = Join-Path $OutDir 'index.m3u8'
  $metaPath = Join-Path $OutDir 'meta.json'
  $needGenerate = $Force.IsPresent -or -not (Test-Path -LiteralPath $baseTs) -or -not (Test-Path -LiteralPath $indexM3u8)

  if ($needGenerate) {
    $gop = [Math]::Max(1, $Fps * $SegmentSeconds)
    $args1 = @(
      '-hide_banner', '-y', '-nostats',
      '-f', 'lavfi', '-i', "testsrc2=size=${Width}x${Height}:rate=$Fps",
      '-f', 'lavfi', '-i', 'sine=frequency=440:sample_rate=48000',
      '-t', [string]$Duration,
      '-c:v', 'libx264', '-preset', 'veryfast', '-profile:v', 'main', '-pix_fmt', 'yuv420p',
      '-g', [string]$gop, '-keyint_min', [string]$gop, '-sc_threshold', '0',
      '-b:v', '2000k', '-maxrate', '2500k', '-bufsize', '4000k',
      '-c:a', 'aac', '-b:a', '96k', '-ac', '2',
      '-f', 'mpegts', $baseTs
    )
    Write-Output '-- encode base.ts --'
    $run1 = Invoke-ExeRun -FilePath $ffmpegPath -Arguments $args1 -TimeoutMs 300000
    if ($run1.ExitCode -ne 0 -or -not (Test-Path -LiteralPath $baseTs)) {
      throw ("ffmpeg failed to build base.ts (exit=$($run1.ExitCode)).`ncommand:`n$($run1.Command)`nraw stderr:`n$($run1.Error)")
    }

    $segPattern = Join-Path $OutDir 'seg%03d.ts'
    $args2 = @(
      '-hide_banner', '-y', '-nostats',
      '-i', $baseTs,
      '-c', 'copy',
      '-f', 'hls', '-hls_time', [string]$SegmentSeconds,
      '-hls_list_size', '0', '-hls_playlist_type', 'event',
      '-hls_segment_filename', $segPattern,
      $indexM3u8
    )
    Write-Output '-- split HLS segments --'
    $run2 = Invoke-ExeRun -FilePath $ffmpegPath -Arguments $args2 -TimeoutMs 300000
    if ($run2.ExitCode -ne 0 -or -not (Test-Path -LiteralPath $indexM3u8)) {
      throw ("ffmpeg failed to build HLS segments (exit=$($run2.ExitCode)).`ncommand:`n$($run2.Command)`nraw stderr:`n$($run2.Error)")
    }
  } else {
    Write-Output 'media already present (use -Force to regenerate)'
  }

  # Metadata used by server.py: real duration + segment list.
  $segments = @(Get-ChildItem -LiteralPath $OutDir -Filter 'seg*.ts' | Sort-Object Name | Where-Object { $_.Length -gt 0 })
  if ($segments.Count -eq 0) { throw "No seg*.ts produced in $OutDir" }
  $baseItem = Get-Item -LiteralPath $baseTs
  $remainder = $baseItem.Length % 188
  if ($remainder -ne 0) { throw "base.ts is not TS-packet aligned: $($baseItem.Length) bytes, remainder $remainder" }

  $targetDuration = $SegmentSeconds
  $durations = @()
  foreach ($line in (Get-Content -LiteralPath $indexM3u8)) {
    $m = [regex]::Match($line, '#EXTINF:([0-9.]+)')
    if ($m.Success) { $durations += [double]$m.Groups[1].Value }
  }
  if ($durations.Count -gt 0) {
    $max = ($durations | Measure-Object -Maximum).Maximum
    $targetDuration = [int][Math]::Ceiling($max)
  }

  $meta = [ordered]@{
    generatedAt     = (Get-Date).ToString('o')
    durationSeconds = $Duration
    segmentSeconds  = $SegmentSeconds
    targetDuration  = $targetDuration
    width           = $Width
    height          = $Height
    fps             = $Fps
    baseTs          = $baseTs
    baseBytes       = $baseItem.Length
    segments        = @($segments | ForEach-Object { $_.Name })
    segmentDurations = @($durations)
    ffmpeg          = $ffmpegPath
  }
  [void](Save-EvidenceJson -Path $metaPath -Object $meta)

  Write-Output ("base.ts   : {0} MB, packet-aligned ({1} bytes)" -f [math]::Round($baseItem.Length / 1MB, 2), $baseItem.Length)
  Write-Output ("segments  : {0} file(s), targetDuration={1}s" -f $segments.Count, $targetDuration)
  foreach ($s in $segments) { Write-Output ("  {0}  {1:n0} bytes" -f $s.Name, $s.Length) }
  Write-Output ("meta      : {0}" -f $metaPath)
  Write-Output 'RESULT: FIXTURE MEDIA OK'
  exit 0
} catch {
  Write-Output ("ERROR: " + $_.Exception.Message)
  exit 2
}

