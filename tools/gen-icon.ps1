# Launcher icon for the mini game collection:
# dark squircle, four vivid rounded tiles with a soft gradient and shadow,
# plus a white play triangle in one tile.
$ErrorActionPreference = 'Stop'
Add-Type -AssemblyName System.Drawing

$root = Split-Path -Parent $PSScriptRoot
$res = Join-Path $root 'res'
$master = 1024

$tileColors = @('#FF7A59', '#FFC15E', '#6FD3A6', '#5AA9F5')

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

function Adjust-Color([System.Drawing.Color]$color, [int]$delta) {
    $r = [Math]::Max(0, [Math]::Min(255, $color.R + $delta))
    $g = [Math]::Max(0, [Math]::Min(255, $color.G + $delta))
    $b = [Math]::Max(0, [Math]::Min(255, $color.B + $delta))
    return [System.Drawing.Color]::FromArgb(255, $r, $g, $b)
}

function Draw-Collection([System.Drawing.Graphics]$g, [int]$size, [bool]$withBackground, [bool]$round) {
    $g.SmoothingMode = [System.Drawing.Drawing2D.SmoothingMode]::AntiAlias
    $g.InterpolationMode = [System.Drawing.Drawing2D.InterpolationMode]::HighQualityBicubic
    $g.PixelOffsetMode = [System.Drawing.Drawing2D.PixelOffsetMode]::HighQuality
    $g.Clear([System.Drawing.Color]::Transparent)

    if ($withBackground) {
        $top = [System.Drawing.ColorTranslator]::FromHtml('#3B3430')
        $bottom = [System.Drawing.ColorTranslator]::FromHtml('#211E1B')
        $rect = New-Object System.Drawing.Rectangle(0, 0, $size, $size)
        $brush = New-Object System.Drawing.Drawing2D.LinearGradientBrush($rect, $top, $bottom, 90)
        if ($round) {
            $g.FillEllipse($brush, 0, 0, $size - 1, $size - 1)
        } else {
            $path = New-RoundedPath 0 0 $size $size ($size * 0.235)
            $g.FillPath($brush, $path)
            $path.Dispose()
        }
        $brush.Dispose()
    }

    # Tile mosaic geometry.
    $total = [int]($size * 0.62)
    $gap = [int]($total * 0.075)
    $tile = [int](($total - $gap) / 2)
    $start = [int](($size - $total) / 2)
    $radius = [int]($tile * 0.24)
    $step = $tile + $gap
    $xPos = @($start, ($start + $step), $start, ($start + $step))
    $yPos = @($start, $start, ($start + $step), ($start + $step))

    $shadowBrush = New-Object System.Drawing.SolidBrush([System.Drawing.Color]::FromArgb(70, 0, 0, 0))
    for ($i = 0; $i -lt 4; $i++) {
        $shadowPath = New-RoundedPath ($xPos[$i] + $size * 0.006) ($yPos[$i] + $size * 0.012) $tile $tile $radius
        $g.FillPath($shadowBrush, $shadowPath)
        $shadowPath.Dispose()
    }
    $shadowBrush.Dispose()

    for ($i = 0; $i -lt 4; $i++) {
        $base = [System.Drawing.ColorTranslator]::FromHtml($tileColors[$i])
        $light = Adjust-Color $base 26
        $rect = New-Object System.Drawing.Rectangle($xPos[$i], $yPos[$i], $tile, $tile)
        $brush = New-Object System.Drawing.Drawing2D.LinearGradientBrush($rect, $light, $base, 90)
        $path = New-RoundedPath $xPos[$i] $yPos[$i] $tile $tile $radius
        $g.FillPath($brush, $path)
        $path.Dispose()
        $brush.Dispose()
    }

    # White play triangle inside the top-right tile.
    $cx = $xPos[1] + $tile / 2.0
    $cy = $yPos[1] + $tile / 2.0
    $tri = New-Object System.Drawing.Drawing2D.GraphicsPath
    $half = $tile * 0.24
    $tri.AddPolygon(@(
        (New-Object System.Drawing.PointF(($cx - $half * 0.85), ($cy - $half))),
        (New-Object System.Drawing.PointF(($cx - $half * 0.85), ($cy + $half))),
        (New-Object System.Drawing.PointF(($cx + $half * 1.05), $cy))
    ))
    $white = New-Object System.Drawing.SolidBrush([System.Drawing.Color]::FromArgb(245, 255, 255, 255))
    $g.FillPath($white, $tri)
    $white.Dispose()
    $tri.Dispose()
}

function Render-Master([bool]$withBackground, [bool]$round) {
    $bmp = New-Object System.Drawing.Bitmap($master, $master, [System.Drawing.Imaging.PixelFormat]::Format32bppArgb)
    $g = [System.Drawing.Graphics]::FromImage($bmp)
    Draw-Collection $g $master $withBackground $round
    $g.Dispose()
    return $bmp
}

function Save-Scaled([System.Drawing.Bitmap]$source, [string]$file, [int]$size) {
    $bmp = New-Object System.Drawing.Bitmap($size, $size, [System.Drawing.Imaging.PixelFormat]::Format32bppArgb)
    $g = [System.Drawing.Graphics]::FromImage($bmp)
    $g.SmoothingMode = [System.Drawing.Drawing2D.SmoothingMode]::AntiAlias
    $g.InterpolationMode = [System.Drawing.Drawing2D.InterpolationMode]::HighQualityBicubic
    $g.PixelOffsetMode = [System.Drawing.Drawing2D.PixelOffsetMode]::HighQuality
    $g.DrawImage($source, 0, 0, $size, $size)
    $g.Dispose()
    $bmp.Save($file, [System.Drawing.Imaging.ImageFormat]::Png)
    $bmp.Dispose()
}

$square = Render-Master $true $false
$circle = Render-Master $true $true
$foreground = Render-Master $false $false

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
    Save-Scaled $square (Join-Path $dir 'ic_launcher.png') $px
    Save-Scaled $circle (Join-Path $dir 'ic_launcher_round.png') $px
    $fgSizes = @{ 'mipmap-mdpi' = 108; 'mipmap-hdpi' = 162; 'mipmap-xhdpi' = 216; 'mipmap-xxhdpi' = 324; 'mipmap-xxxhdpi' = 432 }
    Save-Scaled $foreground (Join-Path $dir 'ic_launcher_foreground.png') $fgSizes[$entry[0]]
    Write-Host ("icon {0} {1}px" -f $entry[0], $px)
}

# Preview files for quick visual review.
$preview = Join-Path $root 'out'
New-Item -ItemType Directory -Force -Path $preview | Out-Null
Save-Scaled $square (Join-Path $preview 'icon-preview-192.png') 192
Save-Scaled $square (Join-Path $preview 'icon-preview-512.png') 512
Save-Scaled $foreground (Join-Path $preview 'icon-foreground-432.png') 432
Save-Scaled $square (Join-Path $preview 'icon-preview-48.png') 48

$square.Dispose()
$circle.Dispose()
$foreground.Dispose()
Write-Host 'icons done'


