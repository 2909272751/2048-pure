# Generates the launcher icons for the mini game collection:
# four coloured tiles on the warm board background.
$ErrorActionPreference = 'Stop'
Add-Type -AssemblyName System.Drawing

$root = Split-Path -Parent $PSScriptRoot
$res = Join-Path $root 'res'
$colors = @('#F2B179', '#C0503F', '#6FA86F', '#5B8DB8')

function New-RoundedPath([float]$x, [float]$y, [float]$w, [float]$h, [float]$r) {
    $path = New-Object System.Drawing.Drawing2D.GraphicsPath
    $d = [Math]::Min($r * 2, [Math]::Min($w, $h))
    $path.AddArc($x, $y, $d, $d, 180, 90)
    $path.AddArc($x + $w - $d, $y, $d, $d, 270, 90)
    $path.AddArc($x + $w - $d, $y + $h - $d, $d, $d, 0, 90)
    $path.AddArc($x, $y + $h - $d, $d, $d, 90, 90)
    $path.CloseFigure()
    return $path
}

function New-Brush([string]$hex) {
    return New-Object System.Drawing.SolidBrush([System.Drawing.ColorTranslator]::FromHtml($hex))
}

function Draw-Icon([string]$file, [int]$size, [bool]$round, [bool]$foreground) {
    $bmp = New-Object System.Drawing.Bitmap($size, $size, [System.Drawing.Imaging.PixelFormat]::Format32bppArgb)
    $g = [System.Drawing.Graphics]::FromImage($bmp)
    $g.SmoothingMode = [System.Drawing.Drawing2D.SmoothingMode]::AntiAlias
    $g.InterpolationMode = [System.Drawing.Drawing2D.InterpolationMode]::HighQualityBicubic
    $g.PixelOffsetMode = [System.Drawing.Drawing2D.PixelOffsetMode]::HighQuality
    $g.Clear([System.Drawing.Color]::Transparent)

    if (-not $foreground) {
        $bg = New-Brush '#BBADA0'
        if ($round) {
            $g.FillEllipse($bg, 0, 0, $size - 1, $size - 1)
        } else {
            $path = New-RoundedPath 0 0 $size $size ($size * 0.235)
            $g.FillPath($bg, $path)
            $path.Dispose()
        }
        $bg.Dispose()
    }

    # Four tiles in a 2x2 mosaic.
    $tile = [int]($size * 0.30)
    $gap = [int]($size * 0.075)
    $total = $tile * 2 + $gap
    $start = [int](($size - $total) / 2)
    $xPos = @($start, $start + $tile + $gap, $start, $start + $tile + $gap)
    $yPos = @($start, $start, $start + $tile + $gap, $start + $tile + $gap)
    for ($i = 0; $i -lt 4; $i++) {
        $brush = New-Brush $colors[$i]
        $path = New-RoundedPath $xPos[$i] $yPos[$i] $tile $tile ($tile * 0.22)
        $g.FillPath($brush, $path)
        $path.Dispose()
        $brush.Dispose()
    }

    $bmp.Save($file, [System.Drawing.Imaging.ImageFormat]::Png)
    $g.Dispose()
    $bmp.Dispose()
}

$legacy = @(
    @('mipmap-mdpi', 48),
    @('mipmap-hdpi', 72),
    @('mipmap-xhdpi', 96),
    @('mipmap-xxhdpi', 144),
    @('mipmap-xxxhdpi', 192)
)

foreach ($entry in $legacy) {
    $dir = Join-Path $res $entry[0]
    New-Item -ItemType Directory -Force -Path $dir | Out-Null
    $px = [int]$entry[1]
    Draw-Icon (Join-Path $dir 'ic_launcher.png') $px $false $false
    Draw-Icon (Join-Path $dir 'ic_launcher_round.png') $px $true $false
    Draw-Icon (Join-Path $dir 'ic_launcher_foreground.png') ($px * 2 + 12) $false $true
    Write-Host ("icon {0} {1}px" -f $entry[0], $px)
}

Write-Host 'icons done'

