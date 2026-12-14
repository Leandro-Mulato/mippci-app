package com.mippci.transmisiones.data

/**
 * Resultado calculado por el motor de fusión bidireccional para una tabla específica.
 *
 * @property paraGuardarEnLocal Registros recibidos desde Supabase que son nuevos o más recientes que los locales.
 * @property paraSubirANube Registros creados o modificados localmente que son más recientes que los de Supabase.
 */
data class PlanDeFusion<T>(
    val paraGuardarEnLocal: List<T>,
    val paraSubirANube: List<T>
) {
    /** Indica si hubo cambios nuevos descargados desde otro dispositivo. */
    val huboCambiosDesdeNube: Boolean
        get() = paraGuardarEnLocal.isNotEmpty()
}

/**
 * Motor puro de resolución de conflictos para sincronización bidireccional entre dispositivos.
 *
 * Se mantiene separado de Room y OkHttp para garantizar un comportamiento determinista y
 * permitir probar la lógica de sincronización con pruebas unitarias rápidas.
 */
object SyncMergeEngine {

    /**
     * Fusiona registros mutables (usuarios, pautas, checklist, rutas) usando estrategia
     * "Last-Write-Wins" (gana la modificación con `actualizadoEn` más reciente).
     *
     * Reglas:
     * - Si un registro solo existe en la nube -> se descarga al dispositivo local.
     * - Si un registro solo existe en local -> se sube a Supabase.
     * - Si existe en ambos -> conserva la versión con mayor marca de tiempo `actualizadoEn`.
     */
    fun <T, K> fusionarPorTimestamp(
        locales: List<T>,
        remotos: List<T>,
        obtenerClave: (T) -> K,
        obtenerTimestamp: (T) -> Long
    ): PlanDeFusion<T> {
        val mapaLocal = locales.associateBy(obtenerClave)
        val mapaRemoto = remotos.associateBy(obtenerClave)

        val paraLocal = mutableListOf<T>()
        val paraNube = mutableListOf<T>()

        // 1. Revisar registros remotos: descargar los nuevos o más recientes que el local
        for ((clave, remoto) in mapaRemoto) {
            val local = mapaLocal[clave]
            if (local == null) {
                paraLocal.add(remoto)
            } else {
                val tsRemoto = obtenerTimestamp(remoto)
                val tsLocal = obtenerTimestamp(local)
                if (tsRemoto > tsLocal || (tsRemoto == tsLocal && remoto != local)) {
                    paraLocal.add(remoto)
                }
            }
        }

        // 2. Revisar registros locales: subir los que faltan en la nube o son más recientes localmente
        for ((clave, local) in mapaLocal) {
            val remoto = mapaRemoto[clave]
            if (remoto == null || obtenerTimestamp(local) > obtenerTimestamp(remoto)) {
                paraNube.add(local)
            }
        }

        return PlanDeFusion(
            paraGuardarEnLocal = paraLocal,
            paraSubirANube = paraNube
        )
    }

    /**
     * Fusiona registros inmutables (reportes de falla y logs de auditoría) por UUID único.
     * Todo registro faltante en un extremo se copia hacia el otro sin sobrescribir historial.
     */
    fun <T, K> fusionarInmutables(
        locales: List<T>,
        remotos: List<T>,
        obtenerClave: (T) -> K
    ): PlanDeFusion<T> {
        val clavesLocales = locales.map(obtenerClave).toSet()
        val clavesRemotas = remotos.map(obtenerClave).toSet()

        val paraLocal = remotos.filter { obtenerClave(it) !in clavesLocales }
        val paraNube = locales.filter { obtenerClave(it) !in clavesRemotas }

        return PlanDeFusion(
            paraGuardarEnLocal = paraLocal,
            paraSubirANube = paraNube
        )
    }
}
