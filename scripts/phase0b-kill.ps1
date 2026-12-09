#requires -Version 5.1
<#
.SYNOPSIS
    Cierra la deuda de 0B: mata el proceso dentro de backup y restore reales.

.DESCRIPTION
    Ejecuta BackupKillHarnessTest en tres fases (BACKUP_TEMP,
    RESTORE_STAGING_VERIFIED y RESTORE_NEW_MOVED). El harness mata su propio
    proceso con Process.killProcess; el host fuerza am force-stop y luego
    BackupKillVerifierTest comprueba DB, assets y rollback.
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
$harness = 'io.github.maxigp0.openbook.data.BackupKillHarnessTest'
$verifier = 'io.github.maxigp0.openbook.data.BackupKillVerifierTest'
$scenarios = @('backup', 'restore-staging', 'restore-new')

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

    $timestamp = Get-Date -Format 'yyyyMMdd-HHmmss'
    foreach ($scenario in $scenarios) {
        Write-Host "=== ${scenario}: harness + kill ===" -ForegroundColor Yellow
        & $adb -s $device logcat -c
        $harnessOut = & $adb -s $device shell am instrument -w -r `
            -e backupKillScenario $scenario -e class $harness "$testPackage/$runner" 2>&1
        $harnessText = $harnessOut -join "`n"
        if ($harnessText -match 'OK \(1 test\)') {
            throw "El harness $scenario terminó sin matar el proceso."
        }
        & $adb -s $device shell am force-stop $package
        Start-Sleep -Seconds 1

        Write-Host "=== ${scenario}: verifier ===" -ForegroundColor Yellow
        $verifierOut = & $adb -s $device shell am instrument -w -r `
            -e backupKillScenario $scenario -e class $verifier "$testPackage/$runner" 2>&1
        $verifierText = $verifierOut -join "`n"
        if ($verifierText -notmatch 'OK \(1 test\)') {
            throw "BackupKillVerifierTest falló en $scenario."
        }

        $rawDir = Join-Path $repo "docs/measurements/raw/$timestamp-0b-kill-$scenario"
        New-Item -ItemType Directory -Force -Path $rawDir | Out-Null
        $harnessText | Set-Content -LiteralPath (Join-Path $rawDir 'harness.log') -Encoding UTF8
        $verifierText | Set-Content -LiteralPath (Join-Path $rawDir 'verifier.log') -Encoding UTF8
        Write-Host "$scenario PASS" -ForegroundColor Green
    }

    $report = Join-Path $repo 'docs/measurements/phase0b.md'
    $section = @(

        "## Run $timestamp — 0B true backup/restore kill",
        '',
        '- `BACKUP_TEMP`: PASS (sin archivo final parcial; nuevo backup OK).',
        '- `RESTORE_STAGING_VERIFIED`: PASS (rollback desde pre-restore).',
        '- `RESTORE_NEW_MOVED`: PASS (rollback tras mover DB/assets).',
        '- Verifier: DB quick_check, título y SHA-256 de assets correctos.',
        ''
    ) -join "`n"
    [System.IO.File]::AppendAllText($report, $section, (New-Object System.Text.UTF8Encoding($false)))
    Write-Host '0B true kill orchestration PASS' -ForegroundColor Green
    exit 0
} finally {
    Pop-Location
}
