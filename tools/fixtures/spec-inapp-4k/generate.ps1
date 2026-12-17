#requires -Version 7.0
<#
  SPEC-INAPP-4K deterministic fixture generator (t166).
  Local only: no UI, player, provider, VPS or network access.

  Produces:
    480p 4:3 SAR 8:9, 576p SAR 16:15, 720p SDR, 1080p SDR,
    1440p SDR, 2160p SDR, 1080i (interlaced), 720p HDR10 (PQ/BT.2020).
  Each clip is 10 s, 25 fps (except HDR/interlaced profiles as noted), MPEG-TS
  with AAC silence and a deterministic text/grid/skin-face test chart.

  Outputs MANIFEST.sha256 and manifest.json next to the media directory.
#>
[CmdletBinding()]
param(
  [string]$Ffmpeg = '',
  [string]$OutDir = (Join-Path $PSScriptRoot 'media'),
  [int]$DurationSeconds = 10
)
$ErrorActionPreference = 'Stop'
if (-not $Ffmpeg) {
  $Ffmpeg = (Get-Command ffmpeg -ErrorAction SilentlyContinue).Source
  if (-not $Ffmpeg) {
    $Ffmpeg = (Get-ChildItem 'C:\Users\HFRC\AppData\Local\Microsoft\WinGet\Packages' -Recurse -Filter ffmpeg.exe -ErrorAction SilentlyContinue | Select-Object -First 1).FullName
  }
}
if (-not $Ffmpeg -or -not (Test-Path $Ffmpeg)) { throw 'ffmpeg not found; pass -Ffmpeg <path>' }
$Ffprobe = Join-Path (Split-Path $Ffmpeg) 'ffprobe.exe'
if (-not (Test-Path $Ffprobe)) { throw "ffprobe not found next to ffmpeg: $Ffprobe" }
New-Item -ItemType Directory -Path $OutDir -Force | Out-Null
$font = 'C\:/Windows/Fonts/arial.ttf'

function ChartFilter([int]$w, [int]$h, [string]$label, [double]$sar) {
  $gridW = [int]([math]::Max(32, [math]::Round($w / 16.0)))
  $gridH = [int]([math]::Max(32, [math]::Round($h / 16.0)))
  $faceW = [int]([math]::Round($w * 0.12)); $faceH = [int]([math]::Round($h * 0.38))
  $faceX = [int]([math]::Round($w * 0.05)); $faceY = [int]([math]::Round($h * 0.20))
  $eyeW = [int]([math]::Max(8, $faceW / 5)); $eyeH = [int]([math]::Max(5, $faceH / 12))
  $eyeY = $faceY + [int]($faceH * 0.35)
  $eye1X = $faceX + [int]($faceW * 0.22); $eye2X = $faceX + [int]($faceW * 0.60)
  $mouthW = [int]($faceW * 0.45); $mouthH = [int]([math]::Max(5, $faceH * 0.06))
  $mouthX = $faceX + [int](($faceW - $mouthW) / 2); $mouthY = $faceY + [int]($faceH * 0.76)
  $ts = [int]([math]::Max(14, [math]::Round($w / 48.0)))
  $small = [int]([math]::Max(10, [math]::Round($w / 80.0)))
  $patchW = [int]([math]::Round($w * 0.10)); $patchH = [int]([math]::Round($h * 0.10))
  $px = $w - $patchW - [int]($w * 0.03)
  $py = [int]($h * 0.55)
  return @(
    "color=c=0x181818:s=${w}x${h}:r=25:d=$DurationSeconds",
    "drawgrid=w=${gridW}:h=${gridH}:t=1:c=white@0.25",
    # skin-tone face block + eyes + mouth
    "drawbox=x=${faceX}:y=${faceY}:w=${faceW}:h=${faceH}:c=0x8D5524@1:t=fill",
    "drawbox=x=${eye1X}:y=${eyeY}:w=${eyeW}:h=${eyeH}:c=black@1:t=fill",
    "drawbox=x=${eye2X}:y=${eyeY}:w=${eyeW}:h=${eyeH}:c=black@1:t=fill",
    "drawbox=x=${mouthX}:y=${mouthY}:w=${mouthW}:h=${mouthH}:c=0x4A2418@1:t=fill",
    # three skin patches (light/medium/deep) for contour/overshoot
    "drawbox=x=${px}:y=${py}:w=${patchW}:h=${patchH}:c=0xE0AC69@1:t=fill",
    "drawbox=x=${px}:y=$($py + $patchH + 8):w=${patchW}:h=${patchH}:c=0x8D5524@1:t=fill",
    "drawbox=x=${px}:y=$($py + 2 * ($patchH + 8)):w=${patchW}:h=${patchH}:c=0x4A2C2A@1:t=fill",
    # high-contrast text for ringing/overshoot
    "drawtext=fontfile='$font':text='SPEC-INAPP-4K':x=8:y=8:fontsize=${ts}:fontcolor=white:box=1:boxcolor=black@0.65",
    "drawtext=fontfile='$font':text='${label}  SAR ${sar}':x=8:y=$($ts + 14):fontsize=${small}:fontcolor=yellow:box=1:boxcolor=black@0.6",
    "drawtext=fontfile='$font':text='TEXT EDGE / GRID / SKIN':x=$([int]($w * 0.28)):y=$($h - $small - 10):fontsize=${small}:fontcolor=white:box=1:boxcolor=black@0.6",
    "setsar=${sar}"
  ) -join ','
}

function RunFfmpeg([string]$name, [string]$filter, [string[]]$codecArgs, [string]$sar) {
  $out = Join-Path $OutDir $name
  $ffArgs = @('-hide_banner','-loglevel','error','-y',
    '-f','lavfi','-i',$filter,
    '-f','lavfi','-i','anullsrc=channel_layout=stereo:sample_rate=48000',
    '-map','0:v:0','-map','1:a:0','-shortest',
    '-c:a','aac','-b:a','96k',
    '-fflags','+bitexact','-flags','+bitexact',
    '-muxpreload','0','-muxdelay','0','-f','mpegts',$out)
  $ffArgs = $ffArgs[0..($ffArgs.Count-4)] + $codecArgs + $ffArgs[($ffArgs.Count-3)..($ffArgs.Count-1)]
  & $Ffmpeg @ffArgs 2>&1 | ForEach-Object { Write-Host "  $_" }
  if ($LASTEXITCODE -ne 0) { throw "ffmpeg failed for $name (exit $LASTEXITCODE)" }
  $probe = & $Ffprobe -v error -select_streams v:0 -show_entries stream=codec_name,width,height,sample_aspect_ratio,display_aspect_ratio,field_order,r_frame_rate,avg_frame_rate,pix_fmt -show_entries format=duration,bit_rate -of json $out 2>&1 | ConvertFrom-Json
  $v = $probe.streams[0]; $fmt = $probe.format
  [pscustomobject]@{
    file = $name; duration_s = [double]$fmt.duration; bitrate_bps = [int64]$fmt.bit_rate
    codec = $v.codec_name; width = [int]$v.width; height = [int]$v.height
    sar = $v.sample_aspect_ratio; dar = $v.display_aspect_ratio; field_order = $v.field_order
    fps = $v.avg_frame_rate; pix_fmt = $v.pix_fmt; sha256 = (Get-FileHash $out -Algorithm SHA256).Hash
  }
}

$rows = @()
$common = ChartFilter 720 480 '480p4x3' 0.888889
$rows += RunFfmpeg '480p_4x3_sar8-9.ts' $common @('-c:v','libx264','-preset','veryfast','-pix_fmt','yuv420p','-crf','10','-g','25','-threads','1') '0.888889'
$common = ChartFilter 720 576 '576p' 1.066667
$rows += RunFfmpeg '576p_sar16-15.ts' $common @('-c:v','libx264','-preset','veryfast','-pix_fmt','yuv420p','-crf','10','-g','25','-threads','1') '1.066667'
$common = ChartFilter 1280 720 '720p_SDR' 1.0
$rows += RunFfmpeg '720p_sdr.ts' $common @('-c:v','libx264','-preset','veryfast','-pix_fmt','yuv420p','-crf','10','-g','25','-threads','1') '1.0'
$common = ChartFilter 1920 1080 '1080p_SDR' 1.0
$rows += RunFfmpeg '1080p_sdr.ts' $common @('-c:v','libx264','-preset','veryfast','-pix_fmt','yuv420p','-crf','10','-g','25','-threads','1') '1.0'
$common = ChartFilter 2560 1440 '1440p_SDR' 1.0
$rows += RunFfmpeg '1440p_sdr.ts' $common @('-c:v','libx264','-preset','veryfast','-pix_fmt','yuv420p','-crf','10','-g','25','-threads','1') '1.0'
$common = ChartFilter 3840 2160 '2160p_SDR' 1.0
$rows += RunFfmpeg '2160p_sdr.ts' $common @('-c:v','libx264','-preset','veryfast','-pix_fmt','yuv420p','-crf','10','-g','25','-threads','1') '1.0'
$common = ChartFilter 1920 1080 '1080i_interlaced' 1.0
$rows += RunFfmpeg '1080i_sdr.ts' $common @('-c:v','libx264','-preset','veryfast','-pix_fmt','yuv420p','-crf','10','-g','25','-threads','1','-flags','+ildct+ilme','-x264-params','tff=1') '1.0'
$common = ChartFilter 1280 720 '720p_HDR10_PQ_BT2020' 1.0
$rows += RunFfmpeg '720p_hdr10_pq_bt2020.ts' ($common + ',format=yuv420p10le') @('-c:v','libx265','-preset','veryfast','-pix_fmt','yuv420p10le','-crf','10','-x265-params','hdr-opt=1:repeat-headers=1:colorprim=bt2020:transfer=smpte2084:colormatrix=bt2020nc:master-display=G(13250,34500)B(7500,3000)R(34000,16000)WP(15635,16450)L(10000000,1):max-cll=1000,400','-color_primaries','bt2020','-color_trc','smpte2084','-colorspace','bt2020nc','-threads','1') '1.0'

$rows | Format-Table file,duration_s,bitrate_bps,codec,width,height,sar,dar,field_order,fps -AutoSize | Out-String -Width 220 | Write-Host
$manifestJson = Join-Path $OutDir 'manifest.json'
$rows | ConvertTo-Json -Depth 4 | Set-Content $manifestJson -Encoding UTF8
$shaFile = Join-Path $OutDir 'MANIFEST.sha256'
Get-ChildItem $OutDir -File -Filter *.ts | Sort-Object Name | ForEach-Object { "$((Get-FileHash $_.FullName -Algorithm SHA256).Hash.ToLower())  $($_.Name)" } | Set-Content $shaFile -Encoding ASCII
Write-Host "FIXTURES: $OutDir"
Write-Host "MANIFEST: $manifestJson"
Write-Host "SHA256  : $shaFile"

