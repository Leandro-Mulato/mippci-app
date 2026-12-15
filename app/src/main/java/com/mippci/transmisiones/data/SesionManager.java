package com.mippci.transmisiones.data;

import android.content.Context;
import android.content.SharedPreferences;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

/**
 * Administrador de persistencia de sesión en {@link SharedPreferences}.
 *
 * <p>Responsabilidades:
 * <ul>
 *   <li>Mantener abierta la sesión del usuario entre cambios de app o reinicios del equipo
 *       para que el servicio en segundo plano pueda emitir notificaciones de pautas asignadas.</li>
 *   <li>Persistir el contador de intentos fallidos de reconfirmación de contraseña para aplicar
 *       el cierre automático de seguridad al alcanzar {@link #MAX_INTENTOS_FALLIDOS}.</li>
 * </ul>
 */
public class SesionManager {

    private static final String NOMBRE_PREFS = "mippci_sesion_activa";
    private static final String CLAVE_USERNAME = "usuario_activo";
    private static final String CLAVE_ROL = "rol_activo";
    private static final String CLAVE_INTENTOS_FALLIDOS = "intentos_fallidos_reconfirmacion";

    /** Máximo de intentos fallidos permitidos antes de cerrar la sesión automáticamente. */
    public static final int MAX_INTENTOS_FALLIDOS = 5;

    private final SharedPreferences preferencias;

    /**
     * Inicializa el gestor usando el contexto de aplicación para evitar fugas de memoria.
     *
     * @param context Contexto de Android.
     */
    public SesionManager(@NonNull Context context) {
        this.preferencias = context.getApplicationContext().getSharedPreferences(
                NOMBRE_PREFS,
                Context.MODE_PRIVATE
        );
    }

    /** Guarda el usuario y rol autenticados y reinicia el contador de intentos fallidos. */
    public void guardarSesion(@NonNull String username, @NonNull String rol) {
        preferencias.edit()
                .putString(CLAVE_USERNAME, username.trim())
                .putString(CLAVE_ROL, rol.trim())
                .putInt(CLAVE_INTENTOS_FALLIDOS, 0)
                .apply();
    }

    /** Devuelve la sesión activa almacenada o {@code null} si no hay sesión iniciada. */
    @Nullable
    public SesionGuardada obtenerSesion() {
        String username = preferencias.getString(CLAVE_USERNAME, null);
        String rol = preferencias.getString(CLAVE_ROL, null);
        if (username == null || username.trim().isEmpty() || rol == null || rol.trim().isEmpty()) {
            return null;
        }
        return new SesionGuardada(username, rol);
    }

    /** Actualiza únicamente el rol guardado cuando un administrador modifica el cargo del usuario. */
    public void actualizarRol(@NonNull String nuevoRol) {
        String username = preferencias.getString(CLAVE_USERNAME, null);
        if (username != null && !username.trim().isEmpty()) {
            preferencias.edit().putString(CLAVE_ROL, nuevoRol.trim()).apply();
        }
    }

    /** Obtiene cuántos intentos fallidos consecutivos de reconfirmación registra la sesión actual. */
    public int obtenerIntentosFallidos() {
        return preferencias.getInt(CLAVE_INTENTOS_FALLIDOS, 0);
    }

    /** Persiste el conteo de intentos fallidos para que no se reinicie al cerrar y reabrir la app. */
    public void guardarIntentosFallidos(int intentos) {
        int seguro = Math.max(0, intentos);
        preferencias.edit().putInt(CLAVE_INTENTOS_FALLIDOS, seguro).apply();
    }

    /** Elimina completamente la sesión guardada y el contador de intentos al cerrar sesión. */
    public void limpiarSesion() {
        preferencias.edit()
                .remove(CLAVE_USERNAME)
                .remove(CLAVE_ROL)
                .remove(CLAVE_INTENTOS_FALLIDOS)
                .apply();
    }
}
