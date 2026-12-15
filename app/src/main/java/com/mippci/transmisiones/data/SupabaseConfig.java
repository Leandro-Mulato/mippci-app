package com.mippci.transmisiones.data;

import android.content.Context;
import android.content.SharedPreferences;
import androidx.annotation.NonNull;
import com.mippci.transmisiones.BuildConfig;

/**
 * Administrador de credenciales de Supabase en el dispositivo.
 *
 * <p>Admite dos vías complementarias de configuración:
 * <ol>
 *   <li>En compilación: cargando {@code SUPABASE_URL} y {@code SUPABASE_ANON_KEY} desde {@code .env}.</li>
 *   <li>En tiempo de ejecución: sobrescribiéndolas desde el diálogo de configuración en la app
 *       y almacenándolas en {@link SharedPreferences} para sincronizar múltiples dispositivos sin recompilar.</li>
 * </ol>
 */
public class SupabaseConfig {

    private static final String NOMBRE_PREFS = "mippci_supabase_config";
    private static final String CLAVE_URL = "supabase_url";
    private static final String CLAVE_ANON_KEY = "supabase_anon_key";

    private final SharedPreferences preferencias;

    /**
     * Inicializa el administrador usando el contexto de aplicación.
     *
     * @param context Contexto de Android.
     */
    public SupabaseConfig(@NonNull Context context) {
        this.preferencias = context.getApplicationContext().getSharedPreferences(
                NOMBRE_PREFS,
                Context.MODE_PRIVATE
        );
    }

    /**
     * Obtiene las credenciales activas dando prioridad a las guardadas manualmente en el dispositivo
     * y usando como respaldo las compiladas en {@link BuildConfig}.
     */
    @NonNull
    public SupabaseCredentials obtenerCredenciales() {
        String urlGuardada = preferencias.getString(CLAVE_URL, null);
        String keyGuardada = preferencias.getString(CLAVE_ANON_KEY, null);

        String urlFinal = (urlGuardada != null && !urlGuardada.trim().isEmpty())
                ? urlGuardada
                : BuildConfig.SUPABASE_URL;
        String keyFinal = (keyGuardada != null && !keyGuardada.trim().isEmpty())
                ? keyGuardada
                : BuildConfig.SUPABASE_ANON_KEY;

        return new SupabaseCredentials(urlFinal, keyFinal);
    }

    /**
     * Guarda nuevas credenciales de Supabase en el dispositivo para conectar múltiples APKs
     * al mismo proyecto PostgreSQL sin recompilar.
     */
    public void guardarCredenciales(@NonNull String url, @NonNull String anonKey) {
        SupabaseCredentials limpias = new SupabaseCredentials(url, anonKey);
        preferencias.edit()
                .putString(CLAVE_URL, limpias.getUrlLimpia())
                .putString(CLAVE_ANON_KEY, limpias.getAnonKeyLimpia())
                .apply();
    }

    /** Borra la configuración manual del dispositivo y vuelve a los valores compilados en {@code .env}. */
    public void restablecerPredeterminadas() {
        preferencias.edit()
                .remove(CLAVE_URL)
                .remove(CLAVE_ANON_KEY)
                .apply();
    }

    /** Indica si la aplicación cuenta con credenciales válidas listas para sincronizar. */
    public boolean estaConfigurada() {
        return obtenerCredenciales().getEsValida();
    }
}
