package com.mippci.transmisiones.data

import android.content.Context

/**
 * Datos de la sesión activa almacenados de forma persistente en el dispositivo.
 *
 * @property username Nombre de usuario autenticado (ej. "Leandro Mulato" o "Administrador").
 * @property rol Rol operativo asignado al usuario.
 */
data class SesionGuardada(
    val username: String,
    val rol: String
)

/**
 * Administrador de persistencia de sesión en `SharedPreferences`.
 *
 * Evita que el usuario pierda su sesión al minimizar, cambiar de app o cerrar la aplicación,
 * permitiendo además que las notificaciones en segundo plano sepan exactamente qué funcionario
 * tiene la cuenta abierta en este teléfono.
 */
class SesionManager(context: Context) {

    private val preferencias = context.applicationContext.getSharedPreferences(
        NOMBRE_PREFS,
        Context.MODE_PRIVATE
    )

    /** Guarda el usuario y rol autenticados para mantener la sesión abierta entre reinicios. */
    fun guardarSesion(username: String, rol: String) {
        preferencias.edit()
            .putString(CLAVE_USERNAME, username.trim())
            .putString(CLAVE_ROL, rol.trim())
            .putInt(CLAVE_INTENTOS_FALLIDOS, 0)
            .apply()
    }

    /** Devuelve la sesión activa guardada o `null` si el usuario cerró sesión o nunca inició. */
    fun obtenerSesion(): SesionGuardada? {
        val username = preferencias.getString(CLAVE_USERNAME, null)
        val rol = preferencias.getString(CLAVE_ROL, null)
        if (username.isNullOrBlank() || rol.isNullOrBlank()) return null
        return SesionGuardada(username = username, rol = rol)
    }

    /** Actualiza únicamente el rol guardado cuando un administrador cambia el cargo del usuario. */
    fun actualizarRol(nuevoRol: String) {
        if (!preferencias.getString(CLAVE_USERNAME, null).isNullOrBlank()) {
            preferencias.edit().putString(CLAVE_ROL, nuevoRol.trim()).apply()
        }
    }

    /** Obtiene cuántos intentos fallidos consecutivos de reconfirmación lleva la sesión actual. */
    fun obtenerIntentosFallidos(): Int = preferencias.getInt(CLAVE_INTENTOS_FALLIDOS, 0)

    /** Persiste el conteo de intentos fallidos para evitar que se reinicie cerrando la app. */
    fun guardarIntentosFallidos(intentos: Int) {
        preferencias.edit().putInt(CLAVE_INTENTOS_FALLIDOS, intentos.coerceAtLeast(0)).apply()
    }

    /** Elimina por completo la sesión guardada y el contador de intentos al cerrar sesión. */
    fun limpiarSesion() {
        preferencias.edit()
            .remove(CLAVE_USERNAME)
            .remove(CLAVE_ROL)
            .remove(CLAVE_INTENTOS_FALLIDOS)
            .apply()
    }

    companion object {
        private const val NOMBRE_PREFS = "mippci_sesion_activa"
        private const val CLAVE_USERNAME = "usuario_activo"
        private const val CLAVE_ROL = "rol_activo"
        private const val CLAVE_INTENTOS_FALLIDOS = "intentos_fallidos_reconfirmacion"
        const val MAX_INTENTOS_FALLIDOS = 5
    }
}
