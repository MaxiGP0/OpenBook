#requires -Version 5.1
<#
.SYNOPSIS
    Ejecuta la compuerta de Fase 5 (render, input, oro y rendimiento real).

.DESCRIPTION
    Compila app + androidTest, instala en la tablet y corre las clases de la
    Fase 5. Guarda el log de instrumentación y las métricas OpenBookPerf en
    docs/measurements/raw. Con -UpdateGoldens regenera los PNG de oro.
#>
[CmdletBinding()]
param(
    [string]$Serial = '',
    [switch]$SkipBuild,
    [switch]$UpdateGoldens,
    [int]$MaxWorkers = 2
)

$ErrorActionPreference = 'Stop'
$repo = Split-Path -Parent $PSScriptRoot
$package = 'io.github.maxigp0.openbook'
$testPackage = 'io.github.maxigp0.openbook.test'
$runner = 'androidx.test.runner.AndroidJUnitRunner'
$classes = @(
    'io.github.maxigp0.openbook.render.PageCanvasRenderTest',
    'io.github.maxigp0.openbook.render.PageCanvasViewTest',
    'io.github.maxigp0.openbook.render.PageCanvasPerformanceTest',
    'io.github.maxigp0.openbook.render.GoldenDiffTest',
    'io.github.maxigp0.openbook.render.GoldenExportTest',
    'io.github.maxigp0.openbook.render.input.InputGateTest',
    'io.github.maxigp0.openbook.render.input.PalmArbiterTest'
) -join ','

function Resolve-Toolchain {
    if (-not $env:JAVA_HOME) {
        $candidate = Get-ChildItem "$env:USERPROFILE\.android-tools\jdk" -Directory -ErrorAction SilentlyContinue |
            Select-Object -First 1
        if ($candidate) { $env:JAVA_HOME = $candidate.FullName }
    }
    if (-not $env:ANDROID_HOME) {
        $localProperties = Join-Path $repo 'local.properties'
        if (Test-Path -LiteralPath $localProperties) {
            $line = Get-Content -LiteralPath $localProperties | Where-Object { $_ -match '^sdk\.dir=' } | Select-Object -First 1
            if ($line) { $env:ANDROID_HOME = ($line -replace '^sdk\.dir=', '') -replace '\\\\', '\' }
        }
        if (-not $env:ANDROID_HOME) {
            $fallback = "$env:USERPROFILE\.android-tools\sdk"
            if (Test-Path -LiteralPath $fallback) { $env:ANDROID_HOME = $fallback }
        }
    }
    if (-not $env:ANDROID_HOME) { throw 'Android SDK no encontrado.' }
    $adb = Join-Path $env:ANDROID_HOME 'platform-tools/adb.exe'
    if (-not (Test-Path -LiteralPath $adb)) { $adb = 'adb' }
    return $adb
}

function Resolve-Device([string]$requested, [string]$adb) {
    $devices = @(& $adb devices 2>&1 | Where-Object { $_ -match '^\S+\s+device$' } | ForEach-Object {
        ($_ -split '\s+')[0]
    })
    if ($requested) {
        if ($devices -notcontains $requested) { throw "Dispositivo $requested no conectado." }
        return $requested
    }
    if ($devices.Count -eq 1) { return $devices[0] }
    if ($devices.Count -eq 0) { throw 'No hay tablet conectada.' }
    throw 'Varios dispositivos; usa -Serial.'
}

function Find-Apk([string]$directory) {
    $apk = Get-ChildItem $directory -Filter *.apk | Where-Object { $_.Name -like '*universal*' } | Select-Object -First 1
    if (-not $apk) { $apk = Get-ChildItem $directory -Filter *.apk | Select-Object -First 1 }
    return $apk
}

Push-Location $repo
try {
    $adb = Resolve-Toolchain
    if (-not $SkipBuild) {
        $gradlew = Join-Path $repo 'gradlew.bat'
        & $gradlew testDebugUnitTest assembleDebug assembleDebugAndroidTest `
            "--max-workers=$MaxWorkers" --no-parallel --no-daemon --no-build-cache `
            '--priority' 'low' '-Pkotlin.compiler.execution.strategy=in-process' --console=plain
        if ($LASTEXITCODE -ne 0) { throw 'El build falló.' }
    }

    $appApk = Find-Apk (Join-Path $repo 'app/build/outputs/apk/debug')
    $testApk = Find-Apk (Join-Path $repo 'app/build/outputs/apk/androidTest/debug')
    if (-not $appApk -or -not $testApk) { throw 'No se encontraron los APKs debug/androidTest.' }

    $device = Resolve-Device $Serial $adb
    Write-Host "Instalando en $device" -ForegroundColor Cyan
    & $adb -s $device install -r $appApk.FullName | Select-Object -Last 1
    & $adb -s $device install -r $testApk.FullName | Select-Object -Last 1

    if ($UpdateGoldens) {
        Write-Host 'Regenerando goldens...' -ForegroundColor Yellow
        & $adb -s $device shell am instrument -w -r `
            -e class 'io.github.maxigp0.openbook.render.GoldenExportTest' `
            "$testPackage/$runner" | Out-Null
        $goldenDir = Join-Path $repo 'app/src/androidTest/assets/golden'
        New-Item -ItemType Directory -Force -Path $goldenDir | Out-Null
        & $adb -s $device pull "/sdcard/Android/data/$package/files/golden/." $goldenDir | Out-Null
    }

    $timestamp = Get-Date -Format 'yyyyMMdd-HHmmss'
    $rawDir = Join-Path $repo "docs/measurements/raw/$timestamp-phase5"
    New-Item -ItemType Directory -Force -Path $rawDir | Out-Null

    & $adb -s $device logcat -c
    $output = & $adb -s $device shell am instrument -w -r -e class $classes "$testPackage/$runner" 2>&1
    $text = $output -join "`n"
    $text | Set-Content -LiteralPath (Join-Path $rawDir 'instrumentation.log') -Encoding UTF8
    & $adb -s $device logcat -d -s OpenBookPerf:I | Set-Content -LiteralPath (Join-Path $rawDir 'perf.log') -Encoding UTF8

    if ($text -notmatch 'OK \(\d+ tests?\)') {
        Write-Host $text
        throw 'La compuerta de Fase 5 falló.'
    }
    $summary = [regex]::Match($text, 'OK \(\d+ tests?\)').Value
    Write-Host "Fase 5 PASS: $summary" -ForegroundColor Green
    Get-Content -LiteralPath (Join-Path $rawDir 'perf.log') -Encoding UTF8 | ForEach-Object { Write-Host $_ }
    exit 0
} finally {
    Pop-Location
}
