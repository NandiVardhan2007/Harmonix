Add-Type -AssemblyName System.Drawing
$master = Join-Path $PSScriptRoot '../native/resources/icon.png'
$source = [Drawing.Bitmap]::new($master)
$bmp = [Drawing.Bitmap]::new($source, 512, 512)
$source.Dispose()
$bmp.Save((Join-Path $PSScriptRoot 'icon.png'), [Drawing.Imaging.ImageFormat]::Png)

# Also generate a 256x256 icon
$bmp256 = New-Object System.Drawing.Bitmap $bmp, (New-Object System.Drawing.Size 256, 256)
$bmp256.Save((Join-Path $PSScriptRoot 'icon-256.png'), [System.Drawing.Imaging.ImageFormat]::Png)

# Convert to multi-res ICO
# An ICO header: 0, 0, 1 (type icon), count
$ms = New-Object System.IO.MemoryStream
$bw = New-Object System.IO.BinaryWriter $ms

$sizes = @(16, 24, 32, 48, 64, 128, 256)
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

[System.IO.File]::WriteAllBytes((Join-Path $PSScriptRoot 'icon.ico'), $ms.ToArray())
$bw.Close()
$ms.Dispose()

$bmp.Dispose()
$bmp256.Dispose()
Write-Output "Successfully generated icon.png, icon-256.png, and icon.ico"
