#!/usr/bin/env bash
# =============================================================================
# Script de compilación y verificación del APK MIPPCI v2.0 (Linux / macOS / CI)
# =============================================================================
# Ejecuta pruebas unitarias (Kotlin + Java), compila assembleDebug, actualiza
# mippci-app-v2.0.apk en la raíz y muestra el tamaño y hash SHA-256 del paquete.
# =============================================================================

set -euo pipefail

RAIZ_PROYECTO="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$RAIZ_PROYECTO"

OMITIR_PRUEBAS="${1:-}"

if [[ ! -f ".env" ]]; then
    echo "[AVISO] No se encontró .env; Gradle usará los valores por defecto de .env.example."
fi

if [[ "$OMITIR_PRUEBAS" != "--sin-pruebas" ]]; then
    echo "[1/3] Ejecutando pruebas unitarias (Kotlin + Java)..."
    ./gradlew testDebugUnitTest --no-daemon
fi

echo "[2/3] Compilando APK de depuración..."
./gradlew assembleDebug --no-daemon

APK_GENERADO="app/build/outputs/apk/debug/app-debug.apk"
APK_DESTINO="mippci-app-v2.0.apk"

if [[ ! -f "$APK_GENERADO" ]]; then
    echo "[ERROR] No se encontró el APK en $APK_GENERADO" >&2
    exit 1
fi

cp -f "$APK_GENERADO" "$APK_DESTINO"

TAMANO="$(du -h "$APK_DESTINO" | awk '{print $1}')"
if command -v sha256sum >/dev/null 2>&1; then
    HASH="$(sha256sum "$APK_DESTINO" | awk '{print $1}')"
elif command -v shasum >/dev/null 2>&1; then
    HASH="$(shasum -a 256 "$APK_DESTINO" | awk '{print $1}')"
else
    HASH="No disponible"
fi

echo "[3/3] APK actualizado correctamente:"
echo "  Archivo : $APK_DESTINO"
echo "  Tamaño  : $TAMANO"
echo "  SHA-256 : $HASH"
