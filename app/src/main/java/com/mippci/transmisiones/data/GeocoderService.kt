package com.mippci.transmisiones.data

import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

/**
 * Coordenada geográfica resuelta para mostrar un punto exacto en el mapa gratuito.
 *
 * @property nombre Etiqueta corta del sitio o consulta buscada.
 * @property direccion Dirección completa devuelta por OpenStreetMap Nominatim.
 * @property lat Latitud en grados decimales.
 * @property lon Longitud en grados decimales.
 */
data class UbicacionGeografica(
    val nombre: String,
    val direccion: String,
    val lat: Double,
    val lon: Double
)

/**
 * Servicio gratuito de geocodificación basado en OpenStreetMap Nominatim (sin clave API ni costo).
 *
 * Incluye un catálogo instantáneo de ubicaciones frecuentes en Venezuela para respuesta inmediata
 * y consulta la API pública de Nominatim para cualquier otra dirección, ciudad o estado.
 */
object GeocoderService {

    private const val TAG = "GeocoderService"

    private val clienteHttp: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .build()

    /** Puntos de referencia rápidos pre-cargados con sus coordenadas exactas en Venezuela. */
    val SITIOS_FRECUENTES: List<UbicacionGeografica> = listOf(
        UbicacionGeografica("Palacio de Miraflores", "Palacio de Miraflores, Av. Urdaneta, Caracas", 10.5078, -66.9194),
        UbicacionGeografica("Plaza Bolívar", "Plaza Bolívar, Casco Histórico, Caracas", 10.5061, -66.9146),
        UbicacionGeografica("Paseo Los Próceres", "Paseo Los Próceres, Fuerte Tiuna, Caracas", 10.4716, -66.8998),
        UbicacionGeografica("Plaza Venezuela", "Plaza Venezuela, El Recreo, Caracas", 10.4969, -66.8856),
        UbicacionGeografica("Asamblea Nacional", "Palacio Federal Legislativo, Caracas", 10.5051, -66.9154),
        UbicacionGeografica("VTV Canal 8", "Venezolana de Televisión, Los Ruices, Caracas", 10.4856, -66.8245),
        UbicacionGeografica("Sede UNETI", "UNETI, Bellas Artes, Caracas", 10.5015, -66.8992),
        UbicacionGeografica("Teatro Teresa Carreño", "Teatro Teresa Carreño, Los Caobos, Caracas", 10.5002, -66.8981),
        UbicacionGeografica("Aeropuerto de Maiquetía", "Aeropuerto Internacional Simón Bolívar, La Guaira", 10.6012, -66.9912)
    )

    /**
     * Busca coordenadas reales para un texto libre.
     * 1. Primero verifica si coincide con alguno de los sitios frecuentes (respuesta instantánea).
     * 2. Si no coincide, consulta la API gratuita de OpenStreetMap Nominatim priorizando Venezuela.
     */
    suspend fun buscarUbicacion(consulta: String): UbicacionGeografica? = withContext(Dispatchers.IO) {
        val limpia = consulta.trim()
        if (limpia.isBlank()) return@withContext null

        // Coincidencia inmediata en catálogo local para evitar latencia innecesaria
        SITIOS_FRECUENTES.firstOrNull { sitio ->
            limpia.contains(sitio.nombre, ignoreCase = true)
        }?.let { return@withContext it }

        try {
            val consultaConPais = if (limpia.contains("venezuela", ignoreCase = true)) limpia else "$limpia, Venezuela"
            val qCodificada = URLEncoder.encode(consultaConPais, "UTF-8")
            val url = "https://nominatim.openstreetmap.org/search?format=json&limit=1&accept-language=es&q=$qCodificada"

            val peticion = Request.Builder()
                .url(url)
                // Nominatim exige un User-Agent identificativo en todas las consultas gratuitas
                .header("User-Agent", "MippciTransmisionesApp/2.0 (Android)")
                .header("Accept", "application/json")
                .get()
                .build()

            clienteHttp.newCall(peticion).execute().use { respuesta ->
                if (!respuesta.isSuccessful) {
                    Log.w(TAG, "Nominatim devolvió HTTP ${respuesta.code}")
                    return@withContext null
                }
                val cuerpo = respuesta.body?.string().orEmpty()
                val arreglo = JSONArray(cuerpo)
                if (arreglo.length() == 0) return@withContext null

                val primerResultado = arreglo.getJSONObject(0)
                val lat = primerResultado.getString("lat").toDouble()
                val lon = primerResultado.getString("lon").toDouble()
                val displayName = primerResultado.optString("display_name", limpia)

                UbicacionGeografica(
                    nombre = limpia,
                    direccion = displayName,
                    lat = lat,
                    lon = lon
                )
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error consultando Nominatim para '$limpia'", e)
            null
        }
    }
}
