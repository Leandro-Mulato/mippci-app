package com.mippci.transmisiones.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Adaptador de corrutinas Kotlin sobre [GeocoderClient] (implementado en Java) para invocar
 * la geocodificación gratuita de OpenStreetMap Nominatim sin bloquear la interfaz Compose.
 */
object GeocoderService {

    /** Catálogo instantáneo de puntos institucionales frecuentes en Venezuela. */
    val SITIOS_FRECUENTES: List<UbicacionGeografica>
        get() = GeocoderClient.SITIOS_FRECUENTES

    /**
     * Busca coordenadas reales para un texto libre ejecutando [GeocoderClient.buscarUbicacionSincrono]
     * en el despachador de entrada/salida ([Dispatchers.IO]).
     */
    suspend fun buscarUbicacion(consulta: String): UbicacionGeografica? = withContext(Dispatchers.IO) {
        GeocoderClient.buscarUbicacionSincrono(consulta)
    }
}
