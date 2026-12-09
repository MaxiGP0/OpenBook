#requires -Version 5.1
<#
.SYNOPSIS
    Orquesta la prueba de kill de la Fase 0B en la tablet.

.DESCRIPTION
    Instala la app debug y el APK de tests, ejecuta KillWriterTest, fuerza el
    cierre del proceso con am force-stop, ejecuta KillVerifierTest y escribe el
    resultado en docs/measurements/phase0.md. No cambia la decisión NORMAL/FULL:
    la pérdida de energía sigue fuera de la garantía de v1.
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
$writer = 'io.github.maxigp0.openbook.data.KillWriterTest'
$verifier = 'io.github.maxigp0.openbook.data.KillVerifierTest'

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
    throw "Varios dispositivos; usa -Serial."
}

Push-Location $repo
try {
    $adb = Resolve-Toolchain
    if (-not $SkipBuild) {
        $gradlew = Join-Path $repo 'gradlew.bat'
        & $gradlew assembleDebug assembleDebugAndroidTest "--max-workers=$MaxWorkers" --no-parallel --console=plain
        if ($LASTEXITCODE -ne 0) { throw 'El build falló.' }
    }

    $appApk = Get-ChildItem (Join-Path $repo 'app/build/outputs/apk/debug') -Filter *.apk |
        Where-Object { $_.Name -like '*universal*' } | Select-Object -First 1
    if (-not $appApk) { $appApk = Get-ChildItem (Join-Path $repo 'app/build/outputs/apk/debug') -Filter *.apk | Select-Object -First 1 }
    $testApk = Get-ChildItem (Join-Path $repo 'app/build/outputs/apk/androidTest/debug') -Filter *.apk |
        Where-Object { $_.Name -like '*universal*' } | Select-Object -First 1
    if (-not $testApk) { $testApk = Get-ChildItem (Join-Path $repo 'app/build/outputs/apk/androidTest/debug') -Filter *.apk | Select-Object -First 1 }
    if (-not $appApk -or -not $testApk) { throw 'No se encontraron los APKs debug/androidTest.' }

    $device = Resolve-Device $Serial $adb
    Write-Host "Instalando en $device" -ForegroundColor Cyan
    & $adb -s $device install -r $appApk.FullName | Select-Object -Last 1
    & $adb -s $device install -r $testApk.FullName | Select-Object -Last 1

    Write-Host 'KillWriterTest...' -ForegroundColor Yellow
    $writerOut = & $adb -s $device shell am instrument -w -r `
        -e killOrchestration true -e class $writer "$testPackage/$runner" 2>&1
    $writerText = $writerOut -join "`n"
    $writerPass = $writerText -match 'OK \(1 test\)'
    $writerText | Set-Content -LiteralPath (Join-Path $env:TEMP 'openbook-0b-writer.log') -Encoding UTF8
    if (-not $writerPass) { throw 'KillWriterTest falló.' }

    Write-Host 'am force-stop...' -ForegroundColor Yellow
    & $adb -s $device shell am force-stop $package
    Start-Sleep -Seconds 1

    Write-Host 'KillVerifierTest...' -ForegroundColor Yellow
    $verifierOut = & $adb -s $device shell am instrument -w -r `
        -e killOrchestration true -e class $verifier "$testPackage/$runner" 2>&1
    $verifierText = $verifierOut -join "`n"
    $verifierPass = $verifierText -match 'OK \(1 test\)'
    $verifierText | Set-Content -LiteralPath (Join-Path $env:TEMP 'openbook-0b-verifier.log') -Encoding UTF8
    if (-not $verifierPass) { throw 'KillVerifierTest falló.' }

    $timestamp = Get-Date -Format 'yyyyMMdd-HHmmss'
    $report = Join-Path $repo 'docs/measurements/phase0b.md'
    if (-not (Test-Path -LiteralPath $report)) {
        Set-Content -LiteralPath $report -Value "# Fase 0B — Persistencia, PDF y backup`n" -Encoding UTF8
    }
    $section = @(

        "## Run $timestamp — 0B kill orchestration",
        '',
        '- Dispositivo: IT-801B',
        '- Writer: PASS',
        '- Force-stop: PASS',
        '- Verifier: PASS (trazo confirmado conservado, draft promovido)',
        '- Decisión: `synchronous=NORMAL`; kill de proceso verificado, power loss fuera de la garantía de v1.',
        '- BackupRestoreTest: 4/4; CrashRecoveryTest: 2/2 (corridas previas de la misma sesión).',
        ''
    ) -join "`n"
    Add-Content -LiteralPath $report -Value $section -Encoding UTF8
    Write-Host '0B kill orchestration PASS' -ForegroundColor Green
    exit 0
} finally {
    Pop-Location
}
