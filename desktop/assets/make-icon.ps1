Add-Type -AssemblyName System.Drawing
$size = 512
$scale = $size / 100.0
$bmp = New-Object System.Drawing.Bitmap $size, $size
$g = [System.Drawing.Graphics]::FromImage($bmp)
$g.SmoothingMode = [System.Drawing.Drawing2D.SmoothingMode]::AntiAlias
$g.InterpolationMode = [System.Drawing.Drawing2D.InterpolationMode]::HighQualityBicubic
$g.PixelOffsetMode = [System.Drawing.Drawing2D.PixelOffsetMode]::HighQuality

# Background rounded rect
$path = New-Object System.Drawing.Drawing2D.GraphicsPath
$r = 22.0 * $scale
$d = $r * 2.0
$path.AddArc(0.0, 0.0, [float]$d, [float]$d, 180.0, 90.0)
$path.AddArc([float]($size - $d), 0.0, [float]$d, [float]$d, 270.0, 90.0)
$path.AddArc([float]($size - $d), [float]($size - $d), [float]$d, [float]$d, 0.0, 90.0)
$path.AddArc(0.0, [float]($size - $d), [float]$d, [float]$d, 90.0, 90.0)
$path.CloseFigure()
$blackBrush = New-Object System.Drawing.SolidBrush([System.Drawing.Color]::Black)
$g.FillPath($blackBrush, $path)

function DrawBar($gfx, $x, $y, $w, $h, $rx, $brush) {
    $p = New-Object System.Drawing.Drawing2D.GraphicsPath
    $diam = [float]($rx * 2.0)
    $p.AddArc([float]$x, [float]$y, $diam, $diam, 180.0, 90.0)
    $p.AddArc([float]($x + $w - $diam), [float]$y, $diam, $diam, 270.0, 90.0)
    $p.AddArc([float]($x + $w - $diam), [float]($y + $h - $diam), $diam, $diam, 0.0, 90.0)
    $p.AddArc([float]$x, [float]($y + $h - $diam), $diam, $diam, 90.0, 90.0)
    $p.CloseFigure()
    $gfx.FillPath($brush, $p)
}

$whiteBrush = New-Object System.Drawing.SolidBrush([System.Drawing.Color]::White)
DrawBar $g (20.0 * $scale) (23.0 * $scale) (14.0 * $scale) (54.0 * $scale) (7.0 * $scale) $whiteBrush
DrawBar $g (66.0 * $scale) (23.0 * $scale) (14.0 * $scale) (54.0 * $scale) (7.0 * $scale) $whiteBrush

# Red triangle: M40 37 L40 63 L60 50 Z
$triPath = New-Object System.Drawing.Drawing2D.GraphicsPath
$pt1 = New-Object System.Drawing.PointF ([float](40.0 * $scale)), ([float](37.0 * $scale))
$pt2 = New-Object System.Drawing.PointF ([float](40.0 * $scale)), ([float](63.0 * $scale))
$pt3 = New-Object System.Drawing.PointF ([float](60.0 * $scale)), ([float](50.0 * $scale))
$triPath.AddPolygon([System.Drawing.PointF[]]@($pt1, $pt2, $pt3))

$red = [System.Drawing.Color]::FromArgb(255, 255, 45, 45)
$redBrush = New-Object System.Drawing.SolidBrush($red)
$redPen = New-Object System.Drawing.Pen($red, [float](4.0 * $scale))
$redPen.LineJoin = [System.Drawing.Drawing2D.LineJoin]::Round
$g.FillPath($redBrush, $triPath)
$g.DrawPath($redPen, $triPath)

$outPng = "d:\Coding\Harmonix\desktop\assets\icon.png"
$bmp.Save($outPng, [System.Drawing.Imaging.ImageFormat]::Png)

# Also generate a 256x256 icon
$bmp256 = New-Object System.Drawing.Bitmap $bmp, (New-Object System.Drawing.Size 256, 256)
$bmp256.Save("d:\Coding\Harmonix\desktop\assets\icon-256.png", [System.Drawing.Imaging.ImageFormat]::Png)

# Convert to multi-res ICO
# An ICO header: 0, 0, 1 (type icon), count
$ms = New-Object System.IO.MemoryStream
$bw = New-Object System.IO.BinaryWriter $ms

$sizes = @(16, 32, 48, 64, 128, 256)
$pngBytesList = @()

foreach ($s in $sizes) {
    $resized = New-Object System.Drawing.Bitmap $bmp, (New-Object System.Drawing.Size $s, $s)
    $tempMs = New-Object System.IO.MemoryStream
    $resized.Save($tempMs, [System.Drawing.Imaging.ImageFormat]::Png)
    $pngBytesList += ,$tempMs.ToArray()
    $resized.Dispose()
    $tempMs.Dispose()
}

$bw.Write([uint16]0) # Reserved
$bw.Write([uint16]1) # Icon type
$bw.Write([uint16]$sizes.Length) # Image count

$offset = 6 + (16 * $sizes.Length)
for ($i = 0; $i -lt $sizes.Length; $i++) {
    $s = $sizes[$i]
    $data = $pngBytesList[$i]
    $dimByte = if ($s -ge 256) { [byte]0 } else { [byte]$s }
    $bw.Write($dimByte) # Width (0 means 256)
    $bw.Write($dimByte) # Height
    $bw.Write([byte]0) # Color palette count
    $bw.Write([byte]0) # Reserved
    $bw.Write([uint16]1) # Color planes
    $bw.Write([uint16]32) # Bits per pixel
    $bw.Write([uint32]$data.Length) # Size of image data
    $bw.Write([uint32]$offset) # Offset
    $offset += $data.Length
}

foreach ($data in $pngBytesList) {
    $bw.Write($data)
}

[System.IO.File]::WriteAllBytes("d:\Coding\Harmonix\desktop\assets\icon.ico", $ms.ToArray())
$bw.Close()
$ms.Dispose()

$g.Dispose()
$bmp.Dispose()
$bmp256.Dispose()
Write-Output "Successfully generated icon.png, icon-256.png, and icon.ico"
