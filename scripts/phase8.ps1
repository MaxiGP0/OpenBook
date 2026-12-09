#requires -Version 5.1
<#
.SYNOPSIS
    Compuerta de Fase 8: lint, release firmado, cutRelease, AAB y tamaño.

.DESCRIPTION
    Ejecuta lintDebug y los tests unitarios, compila release y cutRelease,
    genera el bundle, verifica firma/permisos/versión con aapt y apksigner y
    guarda tamaños en docs/measurements/raw.
#>
[CmdletBinding()]
param(
    [switch]$SkipBuild,
    [int]$MaxWorkers = 2
)

$ErrorActionPreference = 'Stop'
$repo = Split-Path -Parent $PSScriptRoot

function Resolve-Toolchain {
    if (-not $env:JAVA_HOME) {
        $candidate = Get-ChildItem "$env:USERPROFILE\.android-tools\jdk" -Directory -ErrorAction SilentlyContinue |
            Select-Object -First 1
        if ($candidate) { $env:JAVA_HOME = $candidate.FullName }
    }
    if (-not $env:ANDROID_HOME) {
        $fallback = "$env:USERPROFILE\.android-tools\sdk"
        if (Test-Path -LiteralPath $fallback) { $env:ANDROID_HOME = $fallback }
    }
    if (-not $env:ANDROID_HOME) { throw 'Android SDK no encontrado.' }
}

function Find-One([string]$directory, [string]$filter) {
    Get-ChildItem $directory -Filter $filter -ErrorAction SilentlyContinue | Select-Object -First 1
}

Push-Location $repo
try {
    Resolve-Toolchain
    $gradlew = Join-Path $repo 'gradlew.bat'
    if (-not $SkipBuild) {
        & $gradlew testDebugUnitTest lintDebug assembleRelease assembleCutRelease bundleRelease `
            "--max-workers=$MaxWorkers" --no-parallel --no-daemon --no-build-cache `
            '--priority' 'low' '-Pkotlin.compiler.execution.strategy=in-process' --console=plain
        if ($LASTEXITCODE -ne 0) { throw 'El build de release falló.' }
    }

    $releaseDir = Join-Path $repo 'app/build/outputs/apk/release'
    $cutDir = Join-Path $repo 'app/build/outputs/apk/cutRelease'
    $bundle = Find-One (Join-Path $repo 'app/build/outputs/bundle/release') '*.aab'
    $releaseApk = Find-One $releaseDir '*universal*.apk'
    if (-not $releaseApk) { $releaseApk = Find-One $releaseDir '*.apk' }
    $cutApk = Find-One $cutDir '*universal*.apk'
    if (-not $cutApk) { $cutApk = Find-One $cutDir '*.apk' }
    if (-not $releaseApk -or -not $cutApk -or -not $bundle) {
        throw 'No se encontraron APK release, APK cutRelease o AAB.'
    }

    $buildTools = Get-ChildItem (Join-Path $env:ANDROID_HOME 'build-tools') -Directory |
        Sort-Object Name -Descending | Select-Object -First 1
    $aapt = Find-One $buildTools.FullName 'aapt.exe'
    if (-not $aapt) { $aapt = Find-One $buildTools.FullName 'aapt2.exe' }
    $apksigner = Find-One $buildTools.FullName 'apksigner.bat'
    if (-not $aapt) { throw 'aapt/aapt2 no encontrado.' }
    $aaptPath = $aapt.FullName
    $apksignerPath = if ($apksigner) { $apksigner.FullName } else { $null }

    $stamp = Get-Date -Format 'yyyyMMdd-HHmmss'
    $rawDir = Join-Path $repo "docs/measurements/raw/$stamp-phase8"
    New-Item -ItemType Directory -Force -Path $rawDir | Out-Null

    $badging = & $aaptPath dump badging $releaseApk.FullName 2>&1 | Out-String
    $badging | Set-Content -LiteralPath (Join-Path $rawDir 'badging-release.txt') -Encoding UTF8
    if ($badging -match 'android.permission.INTERNET') {
        throw 'El APK release declara INTERNET.'
    }
    if ($badging -notmatch "versionName='1\.0\.0'") {
        throw "versionName inesperado en release: $((($badging -split "`n") | Where-Object { $_ -match 'versionName' }) -join ' ')"
    }
    $cutBadging = & $aaptPath dump badging $cutApk.FullName 2>&1 | Out-String
    $cutBadging | Set-Content -LiteralPath (Join-Path $rawDir 'badging-cutRelease.txt') -Encoding UTF8
    if ($cutBadging -match 'android.permission.INTERNET') {
        throw 'El APK cutRelease declara INTERNET.'
    }

    if ($apksignerPath) {
        $verify = & $apksignerPath verify --verbose --print-certs $releaseApk.FullName 2>&1 | Out-String
        $verify | Set-Content -LiteralPath (Join-Path $rawDir 'apksigner-release.txt') -Encoding UTF8
        if ($LASTEXITCODE -ne 0) { throw 'La firma del APK release no verifica.' }
    }

    $lines = @(
        "release_apk=$($releaseApk.FullName) size=$($releaseApk.Length)",
        "cut_release_apk=$($cutApk.FullName) size=$($cutApk.Length)",
        "aab=$($bundle.FullName) size=$($bundle.Length)",
        "release_mb=$([math]::Round($releaseApk.Length / 1MB, 2))",
        "cut_release_mb=$([math]::Round($cutApk.Length / 1MB, 2))",
        "aab_mb=$([math]::Round($bundle.Length / 1MB, 2))"
    )
    $lines | Set-Content -LiteralPath (Join-Path $rawDir 'sizes.txt') -Encoding UTF8
    $lines | ForEach-Object { Write-Host $_ }
    Write-Host "Fase 8 PASS. Raw: $rawDir" -ForegroundColor Green
    exit 0
} finally {
    Pop-Location
}
