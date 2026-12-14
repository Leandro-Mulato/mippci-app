package com.mippci.transmisiones.data

import android.content.Context
import com.mippci.transmisiones.BuildConfig

/**
 * Credenciales necesarias para comunicarse con la API REST de un proyecto Supabase.
 *
 * @property url URL base del proyecto (ejemplo: "https://abcdefg.supabase.co").
 * @property anonKey Clave pública "anon" generada por Supabase en Project Settings -> API.
 */
data class SupabaseCredentials(
    val url: String,
    val anonKey: String
) {
    /** URL normalizada sin barra inclinada final para construir rutas REST sin errores. */
    val urlLimpia: String
        get() = url.trim().trimEnd('/')

    /** Clave pública sin espacios accidentales al inicio o al final. */
    val anonKeyLimpia: String
        get() = anonKey.trim()

    /**
     * Verifica que las credenciales no sean vacías ni contengan los textos de ejemplo de `.env.example`.
     */
    val esValida: Boolean
        get() = urlLimpia.startsWith("https://") &&
            !urlLimpia.contains("TU-PROYECTO", ignoreCase = true) &&
            anonKeyLimpia.length >= 20 &&
            !anonKeyLimpia.contains("TU_CLAVE", ignoreCase = true)
}

/**
 * Estados posibles del motor de sincronización mostrados en la barra superior de la aplicación.
 */
enum class EstadoSincronizacion {
    /** Aún no se ha configurado la URL y clave de Supabase. */
    SIN_CONFIGURAR,
    /** Sincronización activa intercambiando cambios con PostgreSQL. */
    SINCRONIZANDO,
    /** Dispositivo conectado y al día con la nube. */
    SINCRONIZADO,
    /** Modo offline: los cambios se guardan localmente y se subirán al volver el internet. */
    SIN_CONEXION,
    /** Error de configuración o permisos (por ejemplo, clave inválida o tablas no creadas). */
    ERROR
}

/**
 * Administrador de credenciales de Supabase.
 *
 * Permite dos formas de configurar la nube:
 * 1. Al compilar el APK: colocando `SUPABASE_URL` y `SUPABASE_ANON_KEY` en el archivo `.env`.
 * 2. En tiempo de ejecución: ingresándolos desde la pantalla de configuración dentro de la app
 *    (guardados de forma persistente en SharedPreferences del dispositivo).
 */
class SupabaseConfig(context: Context) {

    private val preferencias = context.applicationContext.getSharedPreferences(
        NOMBRE_PREFS,
        Context.MODE_PRIVATE
    )

    /**
     * Obtiene las credenciales activas. Si el usuario guardó credenciales dentro de la app,
     * tienen prioridad sobre las compiladas en BuildConfig.
     */
    fun obtenerCredenciales(): SupabaseCredentials {
        val urlGuardada = preferencias.getString(CLAVE_URL, null)
        val keyGuardada = preferencias.getString(CLAVE_ANON_KEY, null)

        val urlFinal = if (!urlGuardada.isNullOrBlank()) urlGuardada else BuildConfig.SUPABASE_URL
        val keyFinal = if (!keyGuardada.isNullOrBlank()) keyGuardada else BuildConfig.SUPABASE_ANON_KEY

        return SupabaseCredentials(url = urlFinal, anonKey = keyFinal)
    }

    /**
     * Guarda nuevas credenciales de Supabase en el dispositivo para conectar múltiples APKs
     * al mismo proyecto sin necesidad de recompilar la aplicación.
     */
    fun guardarCredenciales(url: String, anonKey: String) {
        preferencias.edit()
            .putString(CLAVE_URL, url.trim().trimEnd('/'))
            .putString(CLAVE_ANON_KEY, anonKey.trim())
            .apply()
    }

    /**
     * Borra la configuración manual guardada en el dispositivo y vuelve a los valores de `.env`.
     */
    fun restablecerPredeterminadas() {
        preferencias.edit()
            .remove(CLAVE_URL)
            .remove(CLAVE_ANON_KEY)
            .apply()
    }

    /** Indica si la app cuenta con credenciales válidas listas para sincronizar. */
    fun estaConfigurada(): Boolean = obtenerCredenciales().esValida

    companion object {
        private const val NOMBRE_PREFS = "mippci_supabase_config"
        private const val CLAVE_URL = "supabase_url"
        private const val CLAVE_ANON_KEY = "supabase_anon_key"
    }
}
