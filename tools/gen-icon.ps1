# Generates the launcher icons (legacy bitmaps + adaptive foreground) with GDI+.
# Design: warm "board" tile with a golden 2048 block, matching the in-game palette.
$ErrorActionPreference = 'Stop'
Add-Type -AssemblyName System.Drawing

$root = Split-Path -Parent $PSScriptRoot
$res = Join-Path $root 'res'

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
    $g.TextRenderingHint = [System.Drawing.Text.TextRenderingHint]::AntiAliasGridFit
    $g.Clear([System.Drawing.Color]::Transparent)

    # Board coloured backdrop (skipped for adaptive foreground layers).
    if (-not $foreground) {
        $bg = New-Brush '#BBADA0'
        if ($round) {
            $g.FillEllipse($bg, 0, 0, $size - 1, $size - 1)
        } else {
            $path = New-RoundedPath 0 0 $size $size ($size * 0.225)
            $g.FillPath($bg, $path)
            $path.Dispose()
        }
        $bg.Dispose()
    }

    # Golden tile.
    $inset = if ($foreground) { $size * 0.165 } else { $size * 0.185 }
    $tileSize = $size - 2 * $inset
    $tilePath = New-RoundedPath $inset $inset $tileSize $tileSize ($size * 0.115)
    $tileBrush = New-Brush '#EDC22E'
    $g.FillPath($tileBrush, $tilePath)
    $tileBrush.Dispose()

    # "2048" label, shrunk until it fits.
    $text = '2048'
    $fontSize = $tileSize * 0.36
    $font = $null
    $textSize = New-Object System.Drawing.SizeF(0, 0)
    do {
        if ($font -ne $null) { $font.Dispose() }
        $font = New-Object System.Drawing.Font('Segoe UI', [float]$fontSize,
            [System.Drawing.FontStyle]::Bold, [System.Drawing.GraphicsUnit]::Pixel)
        $textSize = $g.MeasureString($text, $font)
        $fontSize -= [Math]::Max(1, $size * 0.004)
    } while ($textSize.Width -gt $tileSize * 0.80 -and $fontSize -gt $size * 0.08)

    $format = New-Object System.Drawing.StringFormat
    $format.Alignment = [System.Drawing.StringAlignment]::Center
    $format.LineAlignment = [System.Drawing.StringAlignment]::Center
    $rect = New-Object System.Drawing.RectangleF($inset, $inset, $tileSize, $tileSize)
    $ink = New-Brush '#FBF6EC'
    $g.DrawString($text, $font, $ink, $rect, $format)

    $bmp.Save($file, [System.Drawing.Imaging.ImageFormat]::Png)

    $ink.Dispose()
    $format.Dispose()
    $font.Dispose()
    $tilePath.Dispose()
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
