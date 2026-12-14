// Configuración del módulo principal (:app) de la aplicación Android MIPPCI.
// Define SDKs, firma, secretos de Supabase y únicamente las dependencias necesarias.

plugins {
  alias(libs.plugins.android.application)
  alias(libs.plugins.kotlin.compose)
  alias(libs.plugins.google.devtools.ksp)
  alias(libs.plugins.secrets)
}

android {
  namespace = "com.mippci.transmisiones"
  compileSdk { version = release(36) { minorApiLevel = 1 } }

  defaultConfig {
    // Identificador único del paquete al instalar el APK en dispositivos Android
    applicationId = "com.mippci.transmisiones"
    minSdk = 24
    targetSdk = 36
    versionCode = 2
    versionName = "2.0"

    testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
  }

  // Configuración de firma para versiones de producción (release)
  signingConfigs {
    create("release") {
      val keystorePath = System.getenv("KEYSTORE_PATH") ?: "${rootDir}/my-upload-key.jks"
      storeFile = file(keystorePath)
      storePassword = System.getenv("STORE_PASSWORD")
      keyAlias = "upload"
      keyPassword = System.getenv("KEY_PASSWORD")
    }
  }

  buildTypes {
    release {
      isCrunchPngs = false
      isMinifyEnabled = false
      proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
      signingConfig = signingConfigs.getByName("release")
    }
    debug {
      // Compilación de depuración estándar con firma automática de Android
    }
  }

  compileOptions {
    sourceCompatibility = JavaVersion.VERSION_11
    targetCompatibility = JavaVersion.VERSION_11
  }

  buildFeatures {
    // Habilita Jetpack Compose para toda la interfaz gráfica
    compose = true
    // Habilita BuildConfig para leer SUPABASE_URL y SUPABASE_ANON_KEY desde .env
    buildConfig = true
  }
}

// Configura el plugin de secretos para cargar credenciales desde .env (con respaldo en .env.example)
secrets {
  propertiesFileName = ".env"
  defaultPropertiesFileName = ".env.example"
}

// Dependencias principales de la aplicación Android MIPPCI
dependencies {
  // BOM de Jetpack Compose para alinear versiones de interfaz
  implementation(platform(libs.androidx.compose.bom))
  implementation(libs.androidx.activity.compose)
  implementation(libs.androidx.compose.material.icons.core)
  implementation(libs.androidx.compose.material.icons.extended)
  implementation(libs.androidx.compose.material3)
  implementation(libs.androidx.compose.ui)
  implementation(libs.androidx.compose.ui.graphics)
  implementation(libs.androidx.compose.ui.tooling.preview)

  // Núcleo Android y ciclo de vida (ViewModel + StateFlow en Compose)
  implementation(libs.androidx.core.ktx)
  implementation(libs.androidx.lifecycle.runtime.compose)
  implementation(libs.androidx.lifecycle.runtime.ktx)
  implementation(libs.androidx.lifecycle.viewmodel.compose)

  // Base de datos local SQLite con Room (caché offline-first sincronizada con Supabase)
  implementation(libs.androidx.room.ktx)
  implementation(libs.androidx.room.runtime)
  "ksp"(libs.androidx.room.compiler)

  // Cliente HTTP (OkHttp) y serialización JSON (Moshi) para sincronización REST con Supabase PostgreSQL
  implementation(libs.okhttp)
  implementation(libs.moshi.kotlin)
  "ksp"(libs.moshi.kotlin.codegen)

  // Corrutinas de Kotlin para operaciones asíncronas de red y base de datos
  implementation(libs.kotlinx.coroutines.android)
  implementation(libs.kotlinx.coroutines.core)

  // Herramientas de vista previa en modo debug
  debugImplementation(libs.androidx.compose.ui.tooling)

  // Pruebas unitarias locales (JUnit + Corrutinas)
  testImplementation(libs.junit)
  testImplementation(libs.kotlinx.coroutines.test)
}
