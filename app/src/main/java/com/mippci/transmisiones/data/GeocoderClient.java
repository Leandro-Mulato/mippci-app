package com.mippci.transmisiones.data;

import android.util.Log;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.TimeUnit;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Cliente Java de geocodificación gratuita basado en OpenStreetMap Nominatim (sin clave API).
 *
 * <p>Incluye un catálogo precargado de puntos institucionales frecuentes en Venezuela para
 * respuesta instantánea sin latencia de red, y consulta la API pública de Nominatim para
 * cualquier dirección libre, ciudad o estado del territorio nacional.
 */
public final class GeocoderClient {

    private static final String TAG = "GeocoderClient";

    private static final OkHttpClient CLIENTE_HTTP = new OkHttpClient.Builder()
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(10, TimeUnit.SECONDS)
            .build();

    /** Catálogo inmutable de puntos de referencia institucionales frecuentes en Venezuela. */
    public static final List<UbicacionGeografica> SITIOS_FRECUENTES = Collections.unmodifiableList(
            Arrays.asList(
                    new UbicacionGeografica("Palacio de Miraflores", "Palacio de Miraflores, Av. Urdaneta, Caracas", 10.5078, -66.9194),
                    new UbicacionGeografica("Plaza Bolívar", "Plaza Bolívar, Casco Histórico, Caracas", 10.5061, -66.9146),
                    new UbicacionGeografica("Paseo Los Próceres", "Paseo Los Próceres, Fuerte Tiuna, Caracas", 10.4716, -66.8998),
                    new UbicacionGeografica("Plaza Venezuela", "Plaza Venezuela, El Recreo, Caracas", 10.4969, -66.8856),
                    new UbicacionGeografica("Asamblea Nacional", "Palacio Federal Legislativo, Caracas", 10.5051, -66.9154),
                    new UbicacionGeografica("VTV Canal 8", "Venezolana de Televisión, Los Ruices, Caracas", 10.4856, -66.8245),
                    new UbicacionGeografica("Sede UNETI", "UNETI, Bellas Artes, Caracas", 10.5015, -66.8992),
                    new UbicacionGeografica("Teatro Teresa Carreño", "Teatro Teresa Carreño, Los Caobos, Caracas", 10.5002, -66.8981),
                    new UbicacionGeografica("Aeropuerto de Maiquetía", "Aeropuerto Internacional Simón Bolívar, La Guaira", 10.6012, -66.9912)
            )
    );

    private GeocoderClient() {
        // Clase utilitaria estática
    }

    /**
     * Busca primero coincidencias en el catálogo local de sitios frecuentes en Venezuela.
     *
     * @param consulta Texto ingresado por el coordinador.
     * @return Coincidencia local o {@code null} si requiere búsqueda remota en Nominatim.
     */
    @Nullable
    public static UbicacionGeografica buscarEnCatalogoLocal(@NonNull String consulta) {
        String limpia = consulta.trim().toLowerCase(Locale.ROOT);
        if (limpia.isEmpty()) {
            return null;
        }
        for (UbicacionGeografica sitio : SITIOS_FRECUENTES) {
            if (limpia.contains(sitio.getNombre().toLowerCase(Locale.ROOT))) {
                return sitio;
            }
        }
        return null;
    }

    /**
     * Resuelve de forma síncrona las coordenadas reales de una dirección consultando
     * primero el catálogo local y luego el servicio gratuito de OpenStreetMap Nominatim.
     *
     * <p>Debe ejecutarse fuera del hilo principal de interfaz gráfica.
     *
     * @param consulta Dirección, lugar o referencia buscada.
     * @return {@link UbicacionGeografica} encontrada o {@code null} si no hubo resultados.
     */
    @Nullable
    public static UbicacionGeografica buscarUbicacionSincrono(@NonNull String consulta) {
        String limpia = consulta.trim();
        if (limpia.isEmpty()) {
            return null;
        }

        UbicacionGeografica local = buscarEnCatalogoLocal(limpia);
        if (local != null) {
            return local;
        }

        try {
            String consultaConPais = limpia.toLowerCase(Locale.ROOT).contains("venezuela")
                    ? limpia
                    : limpia + ", Venezuela";
            String qCodificada = URLEncoder.encode(consultaConPais, StandardCharsets.UTF_8.name());
            String url = "https://nominatim.openstreetmap.org/search?format=json&limit=1&accept-language=es&q="
                    + qCodificada;

            Request peticion = new Request.Builder()
                    .url(url)
                    // Nominatim exige un User-Agent identificativo en todas las consultas gratuitas
                    .header("User-Agent", "MippciTransmisionesApp/2.0 (Android)")
                    .header("Accept", "application/json")
                    .get()
                    .build();

            try (Response respuesta = CLIENTE_HTTP.newCall(peticion).execute()) {
                if (!respuesta.isSuccessful()) {
                    Log.w(TAG, "Nominatim devolvió HTTP " + respuesta.code());
                    return null;
                }
                ResponseBody body = respuesta.body();
                String cuerpo = body != null ? body.string() : "";
                JSONArray arreglo = new JSONArray(cuerpo);
                if (arreglo.length() == 0) {
                    return null;
                }

                JSONObject primero = arreglo.getJSONObject(0);
                double lat = Double.parseDouble(primero.getString("lat"));
                double lon = Double.parseDouble(primero.getString("lon"));
                String displayName = primero.optString("display_name", limpia);

                return new UbicacionGeografica(limpia, displayName, lat, lon);
            }
        } catch (Exception ex) {
            Log.e(TAG, "Error consultando Nominatim para '" + limpia + "'", ex);
            return null;
        }
    }
}
