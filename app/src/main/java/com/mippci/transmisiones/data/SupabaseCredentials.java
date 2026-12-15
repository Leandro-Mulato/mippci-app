package com.mippci.transmisiones.data;

import androidx.annotation.NonNull;
import java.util.Locale;
import java.util.Objects;

/**
 * Credenciales necesarias para comunicarse con la API REST (PostgREST) de un proyecto Supabase.
 *
 * <p>Valida y normaliza tanto la URL base como la clave pública antes de construir cabeceras HTTP.
 */
public final class SupabaseCredentials {

    private final String url;
    private final String anonKey;

    /**
     * Crea un conjunto de credenciales de Supabase.
     *
     * @param url URL base del proyecto (ej. "https://proyecto.supabase.co").
     * @param anonKey Clave pública "anon" o publishable generada por Supabase.
     */
    public SupabaseCredentials(@NonNull String url, @NonNull String anonKey) {
        this.url = url != null ? url : "";
        this.anonKey = anonKey != null ? anonKey : "";
    }

    /** Devuelve la URL original suministrada. */
    @NonNull
    public String getUrl() {
        return url;
    }

    /** Devuelve la clave pública original suministrada. */
    @NonNull
    public String getAnonKey() {
        return anonKey;
    }

    /** Devuelve la URL normalizada sin espacios ni barras finales para construir rutas REST seguras. */
    @NonNull
    public String getUrlLimpia() {
        String limpia = url.trim();
        while (limpia.endsWith("/")) {
            limpia = limpia.substring(0, limpia.length() - 1);
        }
        return limpia;
    }

    /** Devuelve la clave pública sin espacios accidentales al inicio o al final. */
    @NonNull
    public String getAnonKeyLimpia() {
        return anonKey.trim();
    }

    /**
     * Comprueba que las credenciales sean estructuralmente válidas y no correspondan a los
     * marcadores de ejemplo del archivo {@code .env.example}.
     */
    public boolean getEsValida() {
        String u = getUrlLimpia();
        String k = getAnonKeyLimpia();
        return u.startsWith("https://")
                && !u.toUpperCase(Locale.ROOT).contains("TU-PROYECTO")
                && k.length() >= 20
                && !k.toUpperCase(Locale.ROOT).contains("TU_CLAVE");
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof SupabaseCredentials)) return false;
        SupabaseCredentials that = (SupabaseCredentials) o;
        return url.equals(that.url) && anonKey.equals(that.anonKey);
    }

    @Override
    public int hashCode() {
        return Objects.hash(url, anonKey);
    }

    @NonNull
    @Override
    public String toString() {
        return "SupabaseCredentials{url='" + getUrlLimpia() + "'}";
    }
}
