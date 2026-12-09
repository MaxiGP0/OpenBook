#requires -Version 5.1
<#
.SYNOPSIS
    Ejecuta la compuerta de Fase 6 (UI, wiring y regresión instrumentada).

.DESCRIPTION
    Compila app + androidTest, instala en la tablet y corre toda la suite
    instrumentada regular (persistencia, PDF, backup, render/input, wiring de
    UI y arranque). Guarda el log en docs/measurements/raw.
#>
[CmdletBinding()]
param(
    [string]$Serial = '',
    [switch]$SkipBuild,
    [int]$MaxWorkers = 2
)

$ErrorActionPreference = 'Stop'
$repo = Split-Path -Parent $PSScriptRoot
$package = 'io.github.maxigp0.openbook'
$testPackage = 'io.github.maxigp0.openbook.test'
$runner = 'androidx.test.runner.AndroidJUnitRunner'
$classes = @(
    'io.github.maxigp0.openbook.data.DatabaseTest',
    'io.github.maxigp0.openbook.pdf.PdfRenderTest',
    'io.github.maxigp0.openbook.data.BackupRestoreTest',
    'io.github.maxigp0.openbook.data.CrashRecoveryTest',
    'io.github.maxigp0.openbook.render.PageCanvasRenderTest',
    'io.github.maxigp0.openbook.render.PageCanvasViewTest',
    'io.github.maxigp0.openbook.render.PageCanvasPerformanceTest',
    'io.github.maxigp0.openbook.render.GoldenDiffTest',
    'io.github.maxigp0.openbook.render.GoldenExportTest',
    'io.github.maxigp0.openbook.render.input.InputGateTest',
    'io.github.maxigp0.openbook.render.input.PalmArbiterTest',
    'io.github.maxigp0.openbook.ui.WiringTest',
    'io.github.maxigp0.openbook.ui.AppStartupTest'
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

    $timestamp = Get-Date -Format 'yyyyMMdd-HHmmss'
    $rawDir = Join-Path $repo "docs/measurements/raw/$timestamp-phase6"
    New-Item -ItemType Directory -Force -Path $rawDir | Out-Null

    & $adb -s $device logcat -c
    $output = & $adb -s $device shell am instrument -w -r -e class $classes "$testPackage/$runner" 2>&1
    $text = $output -join "`n"
    $text | Set-Content -LiteralPath (Join-Path $rawDir 'instrumentation.log') -Encoding UTF8

    if ($text -notmatch 'OK \(\d+ tests?\)') {
        Write-Host $text
        throw 'La compuerta de Fase 6 falló.'
    }
    $summary = [regex]::Match($text, 'OK \(\d+ tests?\)').Value
    Write-Host "Fase 6 PASS: $summary" -ForegroundColor Green

    try {
        $oldErrorAction = $ErrorActionPreference
        $ErrorActionPreference = 'SilentlyContinue'
        & $adb -s $device shell am force-stop $package 2>&1 | Out-Null
        & $adb -s $device shell am start -n "$package/.MainActivity" 2>&1 | Out-Null
        Start-Sleep -Seconds 4
        & $adb -s $device shell screencap -p /sdcard/openbook-phase6.png 2>&1 | Out-Null
        & $adb -s $device pull /sdcard/openbook-phase6.png (Join-Path $rawDir 'startup.png') 2>&1 | Out-Null
        & $adb -s $device shell rm /sdcard/openbook-phase6.png 2>&1 | Out-Null
        $ErrorActionPreference = $oldErrorAction
        Write-Host "Captura: $(Join-Path $rawDir 'startup.png')" -ForegroundColor Cyan
    } catch {
        $ErrorActionPreference = 'Stop'
        Write-Host "Captura no disponible: $($_.Exception.Message)" -ForegroundColor Yellow
    }
    exit 0
} finally {
    Pop-Location
}
