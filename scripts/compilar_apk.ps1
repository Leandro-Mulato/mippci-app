<#
.SYNOPSIS
    Automatiza pruebas unitarias, compilación del APK y verificación SHA-256 en Windows.
.DESCRIPTION
    Detecta el JDK integrado de Android Studio si JAVA_HOME no está configurado,
    verifica la existencia de .env, ejecuta testDebugUnitTest y assembleDebug,
    y copia el APK resultante a mippci-app-v2.0.apk en la raíz del repositorio.
#>

param(
    [switch]$OmitirPruebas
)

$ErrorActionPreference = "Stop"

$RaizProyecto = Split-Path -Parent $PSScriptRoot
Set-Location $RaizProyecto

# Detectar automáticamente el JDK de Android Studio si JAVA_HOME no existe
if (-not $env:JAVA_HOME -or -not (Test-Path $env:JAVA_HOME)) {
    $JbrAndroidStudio = "C:\Program Files\Android\Android Studio\jbr"
    if (Test-Path $JbrAndroidStudio) {
        $env:JAVA_HOME = $JbrAndroidStudio
        Write-Host "[INFO] Usando JDK de Android Studio: $env:JAVA_HOME" -ForegroundColor Cyan
    } else {
        Write-Warning "JAVA_HOME no está definido. Se intentará usar el comando 'java' del PATH."
    }
}

if (-not (Test-Path (Join-Path $RaizProyecto ".env"))) {
    Write-Warning "No se encontró el archivo .env. Se compilará usando valores de respaldo de .env.example."
}

if (-not $OmitirPruebas) {
    Write-Host "[1/3] Ejecutando pruebas unitarias (Kotlin + Java)..." -ForegroundColor Yellow
    & .\gradlew.bat testDebugUnitTest --no-daemon
    if ($LASTEXITCODE -ne 0) {
        throw "Fallaron las pruebas unitarias (código $LASTEXITCODE)."
    }
}

Write-Host "[2/3] Compilando APK de depuración..." -ForegroundColor Yellow
& .\gradlew.bat assembleDebug --no-daemon
if ($LASTEXITCODE -ne 0) {
    throw "Falló la compilación del APK (código $LASTEXITCODE)."
}

$ApkGenerado = Join-Path $RaizProyecto "app\build\outputs\apk\debug\app-debug.apk"
$ApkDestino = Join-Path $RaizProyecto "mippci-app-v2.0.apk"

if (-not (Test-Path $ApkGenerado)) {
    throw "No se encontró el APK generado en: $ApkGenerado"
}

Copy-Item -Path $ApkGenerado -Destination $ApkDestino -Force
$TamanoMB = [math]::Round((Get-Item $ApkDestino).Length / 1MB, 2)
$Hash = (Get-FileHash -Path $ApkDestino -Algorithm SHA256).Hash

Write-Host "[3/3] APK actualizado correctamente:" -ForegroundColor Green
Write-Host "  Archivo : $ApkDestino"
Write-Host "  Tamaño  : $TamanoMB MB"
Write-Host "  SHA-256 : $Hash"
