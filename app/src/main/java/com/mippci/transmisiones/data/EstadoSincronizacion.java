package com.mippci.transmisiones.data;

/**
 * Estados posibles del motor de sincronización bidireccional mostrados en la barra
 * superior de la aplicación MIPPCI.
 */
public enum EstadoSincronizacion {
    /** Aún no se ha configurado la URL o la clave pública de Supabase. */
    SIN_CONFIGURAR,
    /** Intercambiando cambios activamente entre Room local y PostgreSQL (Supabase). */
    SINCRONIZANDO,
    /** Dispositivo conectado y actualizado con la base de datos en la nube. */
    SINCRONIZADO,
    /** Modo offline: las operaciones se guardan localmente y se subirán al volver la red. */
    SIN_CONEXION,
    /** Error de configuración, permisos RLS o respuesta inesperada del servidor. */
    ERROR
}
