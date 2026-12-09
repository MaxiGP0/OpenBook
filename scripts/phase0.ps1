#requires -Version 5.1
<#
.SYNOPSIS
    Compila, instala y ejecuta el harness de la Fase 0A de OpenBook.

.DESCRIPTION
    Resuelve JDK 17, Android SDK y Gradle wrapper; compila assembleDebug;
    instala el APK; lanza SpikeActivity con el escenario pedido; recolecta
    dumpsys meminfo, dumpsys gfxinfo y logcat; escribe los resultados en
    docs/measurements/phase0.md y falla si un umbral medido no se cumple.
#>
[CmdletBinding()]
param(
    [ValidateSet('autowrite', 'scroll', 'stress', 'highlighter', 'rebuild', 'input', 'manual')]
    [string]$Task = 'autowrite',
    [int]$DurationSeconds = 60,
    [int]$Layers = 5,
    [double]$Zoom = 0,
    [int]$RenderScale = 100,
    [string]$Serial = '',
    [switch]$SkipBuild,
    [switch]$SkipInstall,
    [switch]$BuildOnly,
    [switch]$EnforceAll
)

$ErrorActionPreference = 'Stop'
$repo = Split-Path -Parent $PSScriptRoot
$package = 'io.github.maxigp0.openbook'
$activity = "$package/.spike.SpikeActivity"

function Resolve-Toolchain {
    if (-not $env:JAVA_HOME) {
        $candidate = Get-ChildItem "$env:USERPROFILE\.android-tools\jdk" -Directory -ErrorAction SilentlyContinue |
            Select-Object -First 1
        if ($candidate) {
            $env:JAVA_HOME = $candidate.FullName
        } elseif (Test-Path 'C:\Program Files\Android\Android Studio\jbr') {
            $env:JAVA_HOME = 'C:\Program Files\Android\Android Studio\jbr'
        } else {
            throw 'No se encontró JDK 17. Instala Temurin 17 o define JAVA_HOME.'
        }
    }

    if (-not $env:ANDROID_HOME) {
        $localProperties = Join-Path $repo 'local.properties'
        if (Test-Path -LiteralPath $localProperties) {
            $line = Get-Content -LiteralPath $localProperties | Where-Object { $_ -match '^sdk\.dir=' } | Select-Object -First 1
            if ($line) {
                $env:ANDROID_HOME = ($line -replace '^sdk\.dir=', '') -replace '\\\\', '\'
            }
        }
        if (-not $env:ANDROID_HOME) {
            $fallback = "$env:USERPROFILE\.android-tools\sdk"
            if (Test-Path -LiteralPath $fallback) { $env:ANDROID_HOME = $fallback }
        }
    }

    if (-not $env:ANDROID_HOME -or -not (Test-Path -LiteralPath $env:ANDROID_HOME)) {
        throw 'No se encontró el Android SDK. Define ANDROID_HOME o crea local.properties.'
    }

    $adb = Join-Path $env:ANDROID_HOME 'platform-tools/adb.exe'
    if (-not (Test-Path -LiteralPath $adb)) { $adb = 'adb' }

    $aapt = Join-Path $env:ANDROID_HOME 'build-tools/35.0.0/aapt.exe'
    if (-not (Test-Path -LiteralPath $aapt)) {
        $aapt = Get-ChildItem (Join-Path $env:ANDROID_HOME 'build-tools') -Directory -ErrorAction SilentlyContinue |
            Sort-Object Name -Descending | ForEach-Object { Join-Path $_.FullName 'aapt.exe' } |
            Where-Object { Test-Path -LiteralPath $_ } | Select-Object -First 1
    }

    return [pscustomobject]@{ Adb = $adb; Aapt = $aapt }
}

function Resolve-Apk {
    $debugDir = Join-Path $repo 'app/build/outputs/apk/debug'
    if (-not (Test-Path -LiteralPath $debugDir)) {
        throw "No existe $debugDir. Ejecuta el build primero."
    }
    $candidates = Get-ChildItem -LiteralPath $debugDir -Filter '*.apk' -ErrorAction SilentlyContinue
    $preferred = $candidates | Where-Object { $_.Name -like '*universal*' } | Select-Object -First 1
    if (-not $preferred) { $preferred = $candidates | Where-Object { $_.Name -like '*arm64*' } | Select-Object -First 1 }
    if (-not $preferred) { $preferred = $candidates | Select-Object -First 1 }
    if (-not $preferred) { throw 'No se encontró ningún APK debug.' }
    return $preferred
}

function Resolve-Device([string]$requested, [string]$adb) {
    $devices = @(& $adb devices 2>&1 | Where-Object { $_ -match '^\S+\s+device$' } | ForEach-Object {
        ($_ -split '\s+')[0]
    })
    if ($requested) {
        if ($devices -notcontains $requested) {
            throw "El dispositivo $requested no está conectado o no está autorizado."
        }
        return $requested
    }
    if ($devices.Count -eq 1) { return $devices[0] }
    if ($devices.Count -eq 0) {
        throw 'No hay tablet conectada. Activa Depuración USB, autoriza el equipo y vuelve a intentar.'
    }
    throw "Hay varios dispositivos ($($devices -join ', ')). Usa -Serial."
}

function Parse-MetricValue([hashtable]$values, [string]$key) {
    if ($values.ContainsKey($key)) {
        $text = $values[$key]
        if ($text -match '^-?\d+(\.\d+)?$') { return [double]$text }
    }
    return $null
}

function Get-GfxPercentile([string]$text, [string]$label) {
    $match = [regex]::Match($text, "$label\s+(\d+(?:\.\d+)?)ms")
    if ($match.Success) { return [double]$match.Groups[1].Value }
    return $null
}

function Format-Value([object]$value, [string]$suffix = '') {
    if ($null -eq $value) { return 'n/d' }
    if ($value -is [double]) { return ('{0:0.0}{1}' -f $value, $suffix) }
    return "$value$suffix"
}

$toolchain = Resolve-Toolchain
$adb = $toolchain.Adb
$aapt = $toolchain.Aapt
$gradlew = Join-Path $repo 'gradlew.bat'

Push-Location $repo
try {
    if (-not $SkipBuild) {
        Write-Host '=== assembleDebug ===' -ForegroundColor Cyan
        & $gradlew assembleDebug --console=plain
        if ($LASTEXITCODE -ne 0) { throw 'assembleDebug falló.' }
    }

    $apk = Resolve-Apk
    Write-Host "APK: $($apk.FullName)"

    if ($aapt) {
        $permissions = (& $aapt dump permissions $apk.FullName 2>&1) -join "`n"
        $hasInternet = $permissions -match 'android\.permission\.INTERNET'
        Write-Host "Permisos del APK:`n$permissions"
        if ($hasInternet) { throw 'El APK declara android.permission.INTERNET.' }
    } else {
        Write-Warning 'No se encontró aapt; no se pudo verificar el manifiesto.'
        $hasInternet = $false
    }

    if ($BuildOnly) {
        Write-Host 'Build y verificación de permisos completados (-BuildOnly).' -ForegroundColor Green
        exit 0
    }

    $device = Resolve-Device $Serial $adb
    Write-Host "Dispositivo: $device" -ForegroundColor Cyan

    if (-not $SkipInstall) {
        Write-Host '=== instalando APK ===' -ForegroundColor Cyan
        & $adb -s $device install -r $apk.FullName
        if ($LASTEXITCODE -ne 0) { throw 'La instalación falló.' }
    }

    & $adb -s $device shell am force-stop $package | Out-Null
    & $adb -s $device logcat -c | Out-Null
    & $adb -s $device shell dumpsys gfxinfo $package reset | Out-Null

    $amArguments = @('-s', $device, 'shell', 'am', 'start', '-W', '-n', $activity)
    switch ($Task) {
        'autowrite' {
            $amArguments += @('--ez', 'autowrite', 'true', '--ei', 'autowrite_seconds', "$DurationSeconds")
        }
        'scroll' { $amArguments += @('--ez', 'autoscroll', 'true') }
        'stress' { $amArguments += @('--ez', 'stress', 'true') }
        'highlighter' { $amArguments += @('--ez', 'highlighter', 'true') }
        'rebuild' { $amArguments += @('--ez', 'rebuild', 'true') }
        'input' { $amArguments += @('--ez', 'inputlog', 'true') }
        'manual' { }
    }
    if ($Layers -ne 5) {
        $amArguments += @('--ei', 'layers', "$Layers")
    }
    if ($Zoom -gt 0) {
        $amArguments += @('--ef', 'zoom', "$Zoom")
    }
    if ($RenderScale -ne 100) {
        $amArguments += @('--ei', 'renderscale', "$RenderScale")
    }

    Write-Host '=== lanzando SpikeActivity ===' -ForegroundColor Cyan
    $launch = & $adb @amArguments 2>&1
    $launch | ForEach-Object { Write-Host $_ }

    switch ($Task) {
        'autowrite' {
            Write-Host "Escribiendo $DurationSeconds s; esperando $($DurationSeconds + 4) s..." -ForegroundColor Yellow
            Start-Sleep -Seconds ($DurationSeconds + 4)
        }
        'scroll' {
            Write-Host 'Scroll automático 20 s; esperando 24 s...' -ForegroundColor Yellow
            Start-Sleep -Seconds 24
        }
        'stress' {
            Write-Host 'Test de presupuesto de 92 MB; esperando 7 s...' -ForegroundColor Yellow
            Start-Sleep -Seconds 7
        }
        'highlighter' {
            Write-Host 'Test de highlighter multiply; esperando 7 s...' -ForegroundColor Yellow
            Start-Sleep -Seconds 7
        }
        'rebuild' {
            Write-Host 'Test de reconstrucción de capas; esperando 7 s...' -ForegroundColor Yellow
            Start-Sleep -Seconds 7
        }
        default {
            Write-Host ''
            Write-Host 'Protocolo manual:' -ForegroundColor Yellow
            Write-Host '- 300 intentos por condición: punta, dedo, palma, borde de palma y ambas manos; con y sin protector.'
            Write-Host '- Escribe 60 s continuos, hace scroll y añade una página.'
            Write-Host '- Deja el filtro de palma en ON y el log de input en ON.'
            Read-Host 'Pulsa Enter cuando termines' | Out-Null
        }
    }

    $timestamp = Get-Date -Format 'yyyyMMdd-HHmmss'
    $rawDir = Join-Path $repo "docs/measurements/raw/$timestamp-$Task-L$Layers"
    if ($Zoom -gt 0) { $rawDir = "$rawDir-Z$Zoom" }
    if ($RenderScale -ne 100) { $rawDir = "$rawDir-R$RenderScale" }
    New-Item -ItemType Directory -Force -Path $rawDir | Out-Null
    $rawRelative = $rawDir.Replace($repo.TrimEnd('\') + '\', '').Replace('\', '/')

    Write-Host '=== recolectando ===' -ForegroundColor Cyan
    $meminfo = (& $adb -s $device shell dumpsys meminfo $package 2>&1) -join "`n"
    $gfxinfo = (& $adb -s $device shell dumpsys gfxinfo $package 2>&1) -join "`n"
    $metricsLog = (& $adb -s $device logcat -d -v time -s OpenBookSpikeMetrics:I 2>&1) -join "`n"
    $inputLog = (& $adb -s $device logcat -d -v time -s OpenBookSpikeInput:I 2>&1) -join "`n"
    $model = ((& $adb -s $device shell getprop ro.product.model) -join ' ').Trim()
    $androidVersion = ((& $adb -s $device shell getprop ro.build.version.release) -join ' ').Trim()
    $sdkVersion = ((& $adb -s $device shell getprop ro.build.version.sdk) -join ' ').Trim()
    $display = ((& $adb -s $device shell wm size) -join ' ').Trim()

    Set-Content -LiteralPath (Join-Path $rawDir 'meminfo.txt') -Value $meminfo -Encoding UTF8
    Set-Content -LiteralPath (Join-Path $rawDir 'gfxinfo.txt') -Value $gfxinfo -Encoding UTF8
    Set-Content -LiteralPath (Join-Path $rawDir 'metrics.log') -Value $metricsLog -Encoding UTF8
    Set-Content -LiteralPath (Join-Path $rawDir 'input.log') -Value $inputLog -Encoding UTF8
    Set-Content -LiteralPath (Join-Path $rawDir 'launch.txt') -Value $launch -Encoding UTF8

    $inputRows = foreach ($line in ($inputLog -split "`n")) {
        $match = [regex]::Match($line, '(INPUT(?:_HEADER)?,.*)$')
        if ($match.Success) { $match.Groups[1].Value }
    }
    if ($inputRows) {
        $csv = foreach ($row in $inputRows) {
            ($row -replace '^INPUT_HEADER,', '') -replace '^INPUT,', ''
        }
        Set-Content -LiteralPath (Join-Path $rawDir 'input.csv') -Value $csv -Encoding UTF8
    }

    $metricsText = ''
    $metricMatches = [regex]::Matches($metricsLog, 'METRICS (.*)')
    if ($metricMatches.Count -gt 0) {
        $metricsText = $metricMatches[$metricMatches.Count - 1].Groups[1].Value
    }
    $metricValues = @{}
    foreach ($token in ($metricsText -split '\s+')) {
        if ($token -match '^([A-Za-z0-9_]+)=(.*)$') {
            $metricValues[$Matches[1]] = $Matches[2]
        }
    }

    $pssKb = Parse-MetricValue $metricValues 'pssKb'
    if ($null -eq $pssKb) {
        $pssMatch = [regex]::Match($meminfo, '(?m)^\s*TOTAL\s+(\d+)')
        if ($pssMatch.Success) { $pssKb = [double]$pssMatch.Groups[1].Value }
    }
    $pssMb = if ($null -ne $pssKb) { $pssKb / 1024 } else { $null }
    $contentPeakMb = Parse-MetricValue $metricValues 'contentPeakMb'
    $transientPeakMb = Parse-MetricValue $metricValues 'transientPeakMb'
    $drawP95 = Parse-MetricValue $metricValues 'drawP95'
    $commitP95 = Parse-MetricValue $metricValues 'commitP95'
    $firstInkP95 = Parse-MetricValue $metricValues 'firstInkP95'
    $rebuildP95 = Parse-MetricValue $metricValues 'rebuildP95'
    $coldStartMs = Parse-MetricValue $metricValues 'coldStartMs'
    $stressOk = $metricValues['stressOk']

    $gfxP50 = Get-GfxPercentile $gfxinfo '50th percentile:'
    $gfxP90 = Get-GfxPercentile $gfxinfo '90th percentile:'
    $gfxP95 = Get-GfxPercentile $gfxinfo '95th percentile:'
    $gfxP99 = Get-GfxPercentile $gfxinfo '99th percentile:'
    $jankyMatch = [regex]::Match($gfxinfo, 'Janky frames:\s*(\d+)\s*\(([\d.]+)%\)')
    $jankyText = if ($jankyMatch.Success) { "$($jankyMatch.Groups[1].Value) ($($jankyMatch.Groups[2].Value)%)" } else { 'n/d' }

    $checks = New-Object System.Collections.Generic.List[object]
    function Add-Check([string]$name, [string]$value, $ok) {
        $checks.Add([pscustomobject]@{ Name = $name; Value = $value; Pass = $ok })
    }

    Add-Check 'Sin INTERNET' $(if ($hasInternet) { 'INTERNET presente' } else { 'ausente' }) (-not $hasInternet)
    if ($null -ne $contentPeakMb) {
        Add-Check 'Content peak <= 72 MB' (Format-Value $contentPeakMb ' MB') ($contentPeakMb -le 72.1)
    }
    if ($null -ne $transientPeakMb) {
        Add-Check 'Transient peak <= 20 MB' (Format-Value $transientPeakMb ' MB') ($transientPeakMb -le 20.1)
    }
    if ($null -ne $coldStartMs -and $coldStartMs -gt 0) {
        Add-Check 'Cold start <= 1000 ms' (Format-Value $coldStartMs ' ms') ($coldStartMs -le 1000)
    }
    $frameRelevant = $Task -eq 'autowrite' -or $Task -eq 'scroll'
    $drawRelevant = $frameRelevant
    $commitRelevant = $Task -eq 'autowrite'
    $firstInkRelevant = $Task -eq 'autowrite'
    $rebuildRelevant = $Task -eq 'autowrite' -or $Task -eq 'scroll' -or $Task -eq 'rebuild'

    if ($frameRelevant -and $null -ne $gfxP95) {
        Add-Check 'Frame p95 <= 16.6 ms' (Format-Value $gfxP95 ' ms') ($gfxP95 -le 16.6)
    }
    if ($drawRelevant -and $null -ne $drawP95) {
        Add-Check 'onDraw p95 <= 8 ms' (Format-Value $drawP95 ' ms') ($drawP95 -le 8.0)
    }
    if ($commitRelevant -and $null -ne $commitP95) {
        Add-Check 'Commit p95 <= 50 ms' (Format-Value $commitP95 ' ms') ($commitP95 -le 50.0)
    }
    if ($firstInkRelevant -and $null -ne $firstInkP95) {
        Add-Check 'First ink p95 <= 16.6 ms' (Format-Value $firstInkP95 ' ms') ($firstInkP95 -le 16.6)
    }
    if ($rebuildRelevant -and $null -ne $rebuildP95) {
        Add-Check 'Rebuild p95 <= 16.6 ms' (Format-Value $rebuildP95 ' ms') ($rebuildP95 -le 16.6)
    }
    if ($stressOk) {
        if ($stressOk -eq 'true' -or $stressOk -eq 'false') {
            Add-Check 'Stress 92 MB' $stressOk ($stressOk -eq 'true')
        }
    }
    if ($EnforceAll) {
        foreach ($required in @('contentPeakMb', 'transientPeakMb', 'drawP95', 'commitP95', 'firstInkP95')) {
            if (-not $metricValues.ContainsKey($required)) {
                Add-Check "Métrica requerida $required" 'ausente' $false
            }
        }
    }

    $reportPath = Join-Path $repo 'docs/measurements/phase0.md'
    if (-not (Test-Path -LiteralPath $reportPath)) {
        Set-Content -LiteralPath $reportPath -Value "# Fase 0A — Mediciones`n" -Encoding UTF8
    }
    $checkRows = foreach ($check in $checks) {
        $result = if ($check.Pass -eq $true) { 'PASS' } elseif ($check.Pass -eq $false) { 'FAIL' } else { 'N/D' }
        "| $($check.Name) | $($check.Value) | $result |"
    }
    $reportLines = @(
        '',
        "## Run $timestamp — $Task",
        '',
        "- Dispositivo: $model (Android $androidVersion, SDK $sdkVersion)",
        "- Pantalla: $display",
        "- Capas: $Layers",
        "- Zoom: $(if ($Zoom -gt 0) { $Zoom } else { 'auto' })",
        "- Escala de render: $RenderScale %",
        "- APK: $($apk.Name)",
        "- Lanzamiento: ``am start -W -n $activity``",
        "- PSS: $(Format-Value $pssMb ' MB')",
        "- gfxinfo: janky $jankyText; p50 $(Format-Value $gfxP50 ' ms'); p90 $(Format-Value $gfxP90 ' ms'); p95 $(Format-Value $gfxP95 ' ms'); p99 $(Format-Value $gfxP99 ' ms')",
        "- Metrics: $metricsText",
        "- Raw: $rawRelative",
        '',
        '| Check | Valor | Resultado |',
        '| --- | --- | --- |'
    )
    $section = ($reportLines -join "`n") + "`n" + ($checkRows -join "`n") + "`n"
    Add-Content -LiteralPath $reportPath -Value $section -Encoding UTF8

    Write-Host ''
    Write-Host '=== resumen ===' -ForegroundColor Cyan
    $checks | Format-Table -AutoSize | Out-String | Write-Host
    Write-Host "Reporte: $reportPath"
    Write-Host "Artefactos: $rawDir"

    $failed = @($checks | Where-Object { $_.Pass -eq $false })
    if ($failed.Count -gt 0) {
        Write-Host "Umbrales incumplidos: $($failed.Count)" -ForegroundColor Red
        exit 1
    }
    Write-Host 'Todos los umbrales medidos se cumplen.' -ForegroundColor Green
    exit 0
} finally {
    Pop-Location
}
