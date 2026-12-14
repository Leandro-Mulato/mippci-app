// Archivo de configuración Gradle a nivel de proyecto (raíz).
// Declara los plugins disponibles para los módulos sin aplicarlos globalmente.
plugins {
  // Plugin oficial de Android para compilar aplicaciones APK
  alias(libs.plugins.android.application) apply false
  // Plugin del compilador de Jetpack Compose para Kotlin 2.x
  alias(libs.plugins.kotlin.compose) apply false
  // KSP (Kotlin Symbol Processing) para generar código de Room y Moshi en tiempo de compilación
  alias(libs.plugins.google.devtools.ksp) apply false
  // Plugin de secretos para inyectar variables de .env en BuildConfig (URL y clave de Supabase)
  alias(libs.plugins.secrets) apply false
}
