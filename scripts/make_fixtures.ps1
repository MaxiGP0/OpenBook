#requires -Version 5.1
<#
.SYNOPSIS
    Genera o verifica los binarios de fixtures de OpenBook.

.DESCRIPTION
    Descarga Noto Sans Regular/Bold y su licencia OFL, genera sample.pdf,
    hostile.pdf y sample.png de forma determinista y escribe
    docs/measurements/fixtures.sha256.
#>
[CmdletBinding()]
param(
    [switch]$Force,
    [switch]$Verify
)

$ErrorActionPreference = 'Stop'
$repo = Split-Path -Parent $PSScriptRoot
$regularFontUrl = 'https://raw.githubusercontent.com/notofonts/noto-fonts/main/hinted/ttf/NotoSans/NotoSans-Regular.ttf'
$boldFontUrl = 'https://raw.githubusercontent.com/notofonts/noto-fonts/main/hinted/ttf/NotoSans/NotoSans-Bold.ttf'
$licenseUrl = 'https://raw.githubusercontent.com/notofonts/noto-fonts/main/LICENSE'

$fontDir = Join-Path $repo 'app/src/main/assets/fonts'
$licenseDir = Join-Path $repo 'app/src/main/assets/licenses'
$fixtureDir = Join-Path $repo 'app/src/androidTest/assets/fixtures'
$measureDir = Join-Path $repo 'docs/measurements'
$hashFile = Join-Path $measureDir 'fixtures.sha256'

$fixturePaths = @(
    'app/src/main/assets/fonts/NotoSans-Regular.ttf',
    'app/src/main/assets/fonts/NotoSans-Bold.ttf',
    'app/src/main/assets/licenses/OFL-NotoSans.txt',
    'app/src/androidTest/assets/fixtures/sample.pdf',
    'app/src/androidTest/assets/fixtures/hostile.pdf',
    'app/src/androidTest/assets/fixtures/sample.png'
)

function Get-RelativePath([string]$fullPath) {
    $root = (Resolve-Path -LiteralPath $repo).Path.TrimEnd('\') + '\'
    return $fullPath.Replace($root, '').Replace('\', '/')
}

function Test-FixtureHashes {
    if (-not (Test-Path -LiteralPath $hashFile)) {
        throw "No existe $hashFile. Ejecuta el script sin -Verify para generarlo."
    }
    $failures = New-Object System.Collections.Generic.List[string]
    foreach ($line in Get-Content -LiteralPath $hashFile) {
        if ($line -notmatch '^([0-9a-f]{64})\s\s(.+)$') { continue }
        $expected = $Matches[1]
        $relative = $Matches[2]
        $full = Join-Path $repo $relative
        if (-not (Test-Path -LiteralPath $full)) {
            $failures.Add("falta $relative")
            continue
        }
        $actual = (Get-FileHash -LiteralPath $full -Algorithm SHA256).Hash.ToLowerInvariant()
        if ($actual -ne $expected) {
            $failures.Add("hash distinto: $relative")
        }
    }
    if ($failures.Count -gt 0) {
        throw ("Fixtures inválidos:`n" + ($failures -join "`n"))
    }
    Write-Host "Fixtures verificados: $($fixturePaths.Count) archivos." -ForegroundColor Green
}

function Download-File([string]$url, [string]$destination) {
    $temp = "$destination.download"
    if (Test-Path -LiteralPath $temp) { Remove-Item -LiteralPath $temp -Force }
    Write-Host "Descargando $url"
    & curl.exe -fsSL $url -o $temp
    if ($LASTEXITCODE -ne 0) {
        throw "Falló la descarga de $url"
    }
    Move-Item -LiteralPath $temp -Destination $destination -Force
}

function New-PdfFile {
    param(
        [string]$Path,
        [array]$Pages
    )
    $objects = New-Object System.Collections.Generic.List[string]
    $pageCount = $Pages.Count
    $fontObject = 3 + 2 * $pageCount

    $kids = New-Object System.Collections.Generic.List[string]
    for ($i = 0; $i -lt $pageCount; $i++) {
        $kids.Add("$(3 + 2 * $i) 0 R")
    }
    $objects.Add('<< /Type /Catalog /Pages 2 0 R >>')
    $objects.Add("<< /Type /Pages /Kids [$($kids -join ' ')] /Count $pageCount >>")

    for ($i = 0; $i -lt $pageCount; $i++) {
        $pageObject = 3 + 2 * $i
        $contentObject = $pageObject + 1
        $page = $Pages[$i]
        $text = "OpenBook fixture page $($i + 1)"
        $content = "q`n" +
            "0.85 0.10 0.10 rg 60 60 200 200 re f`n" +
            "0.10 0.30 0.80 rg 300 60 200 200 re f`n" +
            "0.10 0.70 0.20 rg 60 300 200 200 re f`n" +
            "0 0 0 rg`n" +
            "BT /F1 24 Tf 72 720 Td ($text) Tj ET`n" +
            "Q"
        $contentLength = [System.Text.Encoding]::ASCII.GetByteCount($content)
        $objects.Add(
            "<< /Type /Page /Parent 2 0 R " +
            "/MediaBox [0 0 $($page.W) $($page.H)] /Rotate $($page.Rotate) " +
            "/Resources << /Font << /F1 $fontObject 0 R >> >> " +
            "/Contents $contentObject 0 R >>"
        )
        $objects.Add("<< /Length $contentLength >>`nstream`n$content`nendstream")
    }

    $objects.Add('<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica >>')

    $builder = New-Object System.Text.StringBuilder
    [void]$builder.Append("%PDF-1.7`n")
    $offsets = New-Object System.Collections.Generic.List[int]
    for ($i = 0; $i -lt $objects.Count; $i++) {
        $offsets.Add([System.Text.Encoding]::ASCII.GetByteCount($builder.ToString()))
        [void]$builder.Append("$($i + 1) 0 obj`n$($objects[$i])`nendobj`n")
    }
    $xrefOffset = [System.Text.Encoding]::ASCII.GetByteCount($builder.ToString())
    [void]$builder.Append("xref`n0 $($objects.Count + 1)`n")
    [void]$builder.Append("0000000000 65535 f `n")
    foreach ($offset in $offsets) {
        [void]$builder.Append(("{0:D10} 00000 n `n" -f $offset))
    }
    [void]$builder.Append(
        "trailer`n<< /Size $($objects.Count + 1) /Root 1 0 R >>`n" +
        "startxref`n$xrefOffset`n%%EOF`n"
    )
    [System.IO.File]::WriteAllBytes($Path, [System.Text.Encoding]::ASCII.GetBytes($builder.ToString()))
}

function New-SamplePng([string]$Path) {
    Add-Type -AssemblyName System.Drawing
    $bitmap = New-Object System.Drawing.Bitmap 800, 1280
    $graphics = [System.Drawing.Graphics]::FromImage($bitmap)
    try {
        $graphics.Clear([System.Drawing.Color]::White)
        $graphics.FillRectangle([System.Drawing.Brushes]::Red, 0, 0, 267, 1280)
        $graphics.FillRectangle([System.Drawing.Brushes]::Blue, 267, 0, 266, 1280)
        $graphics.FillRectangle([System.Drawing.Brushes]::LimeGreen, 533, 0, 267, 1280)
        $bitmap.Save($Path, [System.Drawing.Imaging.ImageFormat]::Png)
    } finally {
        $graphics.Dispose()
        $bitmap.Dispose()
    }
}

if ($Verify) {
    Test-FixtureHashes
    exit 0
}

New-Item -ItemType Directory -Force -Path $fontDir, $licenseDir, $fixtureDir, $measureDir | Out-Null

$regularFont = Join-Path $fontDir 'NotoSans-Regular.ttf'
$boldFont = Join-Path $fontDir 'NotoSans-Bold.ttf'
$licenseFile = Join-Path $licenseDir 'OFL-NotoSans.txt'
$samplePdf = Join-Path $fixtureDir 'sample.pdf'
$hostilePdf = Join-Path $fixtureDir 'hostile.pdf'
$samplePng = Join-Path $fixtureDir 'sample.png'

if ($Force -or -not (Test-Path -LiteralPath $regularFont)) {
    Download-File $regularFontUrl $regularFont
}
if ($Force -or -not (Test-Path -LiteralPath $boldFont)) {
    Download-File $boldFontUrl $boldFont
}
if ($Force -or -not (Test-Path -LiteralPath $licenseFile)) {
    Download-File $licenseUrl $licenseFile
}

if ($Force -or -not (Test-Path -LiteralPath $samplePdf)) {
    $pages = @(
        [pscustomobject]@{ W = 595; H = 842; Rotate = 0 },
        [pscustomobject]@{ W = 595; H = 842; Rotate = 90 },
        [pscustomobject]@{ W = 612; H = 792; Rotate = 0 },
        [pscustomobject]@{ W = 612; H = 792; Rotate = 180 }
    )
    New-PdfFile -Path $samplePdf -Pages $pages
    Write-Host "Generado sample.pdf"
}

if ($Force -or -not (Test-Path -LiteralPath $hostilePdf)) {
    $hostilePages = New-Object System.Collections.Generic.List[object]
    for ($i = 0; $i -lt 501; $i++) {
        $hostilePages.Add([pscustomobject]@{ W = 100000; H = 100000; Rotate = 0 })
    }
    New-PdfFile -Path $hostilePdf -Pages $hostilePages
    Write-Host "Generado hostile.pdf"
}

if ($Force -or -not (Test-Path -LiteralPath $samplePng)) {
    New-SamplePng -Path $samplePng
    Write-Host "Generado sample.png"
}

$hashLines = New-Object System.Collections.Generic.List[string]
foreach ($relative in $fixturePaths) {
    $full = Join-Path $repo $relative
    if (-not (Test-Path -LiteralPath $full)) {
        throw "Falta el fixture $relative"
    }
    $hash = (Get-FileHash -LiteralPath $full -Algorithm SHA256).Hash.ToLowerInvariant()
    $hashLines.Add("$hash  $relative")
}
Set-Content -LiteralPath $hashFile -Value $hashLines -Encoding ASCII
Write-Host "Escrito $hashFile" -ForegroundColor Green
Test-FixtureHashes
