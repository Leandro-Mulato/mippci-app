package com.mippci.transmisiones.data

import android.util.Log
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * Resultado tipado de cualquier petición HTTP hacia Supabase.
 * Permite distinguir claramente entre éxito, falta de internet y error de servidor/configuración.
 */
sealed class ResultadoRed<out T> {
    /** Operación completada correctamente con los datos devueltos por PostgreSQL. */
    data class Exito<T>(val datos: T) : ResultadoRed<T>()

    /** No hay conexión a internet o el servidor no respondió a tiempo. */
    data class SinConexion(val detalle: String) : ResultadoRed<Nothing>()

    /** El servidor respondió con un error HTTP (ej. 401 clave inválida, 404 tabla faltante). */
    data class ErrorServidor(val codigoHttp: Int, val detalle: String) : ResultadoRed<Nothing>()
}

/**
 * Cliente HTTP para sincronizar todas las tablas de la app MIPPCI con Supabase (PostgreSQL)
 * a través de su API oficial PostgREST (`/rest/v1/`).
 *
 * A diferencia de un archivo JSON único que sobrescribe todo, PostgREST realiza operaciones
 * atómicas por fila (`resolution=merge-duplicates`), evitando que dos teléfonos pisen el trabajo
 * del otro cuando editan pautas o checklists al mismo tiempo.
 */
class SupabaseSyncService(private val config: SupabaseConfig) {

    /** Cliente OkHttp con tiempos de espera controlados para no bloquear la interfaz en zonas de baja señal. */
    private val clienteHttp: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .build()

    /** Instancia de Moshi configurada para serializar/deserializar las entidades Kotlin en JSON snake_case. */
    private val moshi: Moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    private val tipoJson = "application/json; charset=utf-8".toMediaType()

    /**
     * Comprueba si las credenciales proporcionadas conectan correctamente con la tabla `usuarios`
     * de Supabase. Se utiliza desde la pantalla de configuración de nube para dar diagnóstico inmediato.
     */
    suspend fun probarConexion(credenciales: SupabaseCredentials): ResultadoRed<Unit> =
        withContext(Dispatchers.IO) {
            if (!credenciales.esValida) {
                return@withContext ResultadoRed.ErrorServidor(
                    codigoHttp = 400,
                    detalle = "Formato de URL o clave pública inválido."
                )
            }
            try {
                val peticion = construirPeticionBase(
                    urlCompleta = "${credenciales.urlLimpia}/rest/v1/usuarios?select=username&limit=1",
                    credenciales = credenciales
                ).get().build()

                clienteHttp.newCall(peticion).execute().use { respuesta ->
                    if (respuesta.isSuccessful) {
                        ResultadoRed.Exito(Unit)
                    } else {
                        val cuerpoError = respuesta.body?.string().orEmpty()
                        ResultadoRed.ErrorServidor(
                            codigoHttp = respuesta.code,
                            detalle = interpretarErrorHttp(respuesta.code, cuerpoError)
                        )
                    }
                }
            } catch (e: IOException) {
                ResultadoRed.SinConexion("Sin conexión a internet: ${e.localizedMessage ?: "error de red"}")
            } catch (e: Exception) {
                ResultadoRed.ErrorServidor(0, "Error inesperado: ${e.localizedMessage ?: "desconocido"}")
            }
        }

    // =========================================================================
    // OPERACIONES POR TABLA (DESCARGA Y UPSERT ATÓMICO POR FILA)
    // =========================================================================

    /** Descarga todos los usuarios registrados en Supabase (incluidos borrados lógicos). */
    suspend fun descargarUsuarios(): ResultadoRed<List<UserEntity>> =
        obtenerTabla("usuarios", UserEntity::class.java)

    /** Sube o actualiza una lista de usuarios en Supabase usando `username` como clave de conflicto. */
    suspend fun subirUsuarios(usuarios: List<UserEntity>): ResultadoRed<Unit> =
        upsertTabla("usuarios", usuarios, UserEntity::class.java, columnaConflicto = "username")

    /** Descarga todas las pautas de transmisión almacenadas en Supabase. */
    suspend fun descargarPautas(): ResultadoRed<List<PautaEntity>> =
        obtenerTabla("pautas", PautaEntity::class.java)

    /** Sube o actualiza pautas en Supabase usando `id` (UUID) como clave de conflicto. */
    suspend fun subirPautas(pautas: List<PautaEntity>): ResultadoRed<Unit> =
        upsertTabla("pautas", pautas, PautaEntity::class.java, columnaConflicto = "id")

    /** Descarga todos los ítems de checklist de equipos almacenados en Supabase. */
    suspend fun descargarChecklist(): ResultadoRed<List<ChecklistItemEntity>> =
        obtenerTabla("checklist_items", ChecklistItemEntity::class.java)

    /** Sube o actualiza ítems de checklist en Supabase. */
    suspend fun subirChecklist(items: List<ChecklistItemEntity>): ResultadoRed<Unit> =
        upsertTabla("checklist_items", items, ChecklistItemEntity::class.java, columnaConflicto = "id")

    /** Descarga todos los reportes de falla técnica almacenados en Supabase. */
    suspend fun descargarReportesFalla(): ResultadoRed<List<ReporteFallaEntity>> =
        obtenerTabla("reportes_falla", ReporteFallaEntity::class.java)

    /** Sube reportes de falla hacia Supabase sin duplicar UUIDs existentes. */
    suspend fun subirReportesFalla(reportes: List<ReporteFallaEntity>): ResultadoRed<Unit> =
        upsertTabla("reportes_falla", reportes, ReporteFallaEntity::class.java, columnaConflicto = "id")

    /** Descarga todo el historial de auditoría de cambios de estado. */
    suspend fun descargarStatusLogs(): ResultadoRed<List<StatusLogEntity>> =
        obtenerTabla("status_logs", StatusLogEntity::class.java)

    /** Sube registros de auditoría hacia Supabase sin duplicar UUIDs existentes. */
    suspend fun subirStatusLogs(logs: List<StatusLogEntity>): ResultadoRed<Unit> =
        upsertTabla("status_logs", logs, StatusLogEntity::class.java, columnaConflicto = "id")

    /** Descarga la configuración compartida de rutas de cobertura. */
    suspend fun descargarRutas(): ResultadoRed<List<RutaCoberturaEntity>> =
        obtenerTabla("rutas_cobertura", RutaCoberturaEntity::class.java)

    /** Sube o actualiza la ruta táctica compartida en Supabase. */
    suspend fun subirRutas(rutas: List<RutaCoberturaEntity>): ResultadoRed<Unit> =
        upsertTabla("rutas_cobertura", rutas, RutaCoberturaEntity::class.java, columnaConflicto = "id")

    // =========================================================================
    // MÉTODOS GENÉRICOS INTERNOS DE COMUNICACIÓN POSTGREST
    // =========================================================================

    /**
     * Ejecuta un `GET /rest/v1/<tabla>?select=*` y convierte la respuesta JSON en una lista tipada.
     */
    private suspend fun <T> obtenerTabla(
        nombreTabla: String,
        claseElemento: Class<T>
    ): ResultadoRed<List<T>> = withContext(Dispatchers.IO) {
        val credenciales = config.obtenerCredenciales()
        if (!credenciales.esValida) {
            return@withContext ResultadoRed.ErrorServidor(400, "Supabase no está configurado.")
        }

        try {
            val peticion = construirPeticionBase(
                urlCompleta = "${credenciales.urlLimpia}/rest/v1/$nombreTabla?select=*",
                credenciales = credenciales
            )
                .header("Accept", "application/json")
                .get()
                .build()

            clienteHttp.newCall(peticion).execute().use { respuesta ->
                val cuerpo = respuesta.body?.string().orEmpty()
                if (!respuesta.isSuccessful) {
                    Log.e(TAG, "Error GET $nombreTabla (${respuesta.code}): $cuerpo")
                    return@withContext ResultadoRed.ErrorServidor(
                        codigoHttp = respuesta.code,
                        detalle = interpretarErrorHttp(respuesta.code, cuerpo)
                    )
                }

                val tipoLista = Types.newParameterizedType(List::class.java, claseElemento)
                val adaptador = moshi.adapter<List<T>>(tipoLista)
                val elementos = adaptador.fromJson(cuerpo).orEmpty()
                ResultadoRed.Exito(elementos)
            }
        } catch (e: IOException) {
            Log.w(TAG, "Sin conexión al descargar $nombreTabla: ${e.message}")
            ResultadoRed.SinConexion("Sin conexión a internet")
        } catch (e: Exception) {
            Log.e(TAG, "Error al procesar datos de $nombreTabla", e)
            ResultadoRed.ErrorServidor(0, "Error procesando $nombreTabla: ${e.localizedMessage}")
        }
    }

    /**
     * Ejecuta un `POST /rest/v1/<tabla>?on_conflict=<clave>` con cabecera `Prefer: resolution=merge-duplicates`.
     * Inserta filas nuevas y actualiza las existentes de forma atómica en PostgreSQL.
     */
    private suspend fun <T> upsertTabla(
        nombreTabla: String,
        registros: List<T>,
        claseElemento: Class<T>,
        columnaConflicto: String
    ): ResultadoRed<Unit> = withContext(Dispatchers.IO) {
        if (registros.isEmpty()) return@withContext ResultadoRed.Exito(Unit)

        val credenciales = config.obtenerCredenciales()
        if (!credenciales.esValida) {
            return@withContext ResultadoRed.ErrorServidor(400, "Supabase no está configurado.")
        }

        try {
            val tipoLista = Types.newParameterizedType(List::class.java, claseElemento)
            val adaptador = moshi.adapter<List<T>>(tipoLista)
            val json = adaptador.toJson(registros)

            val peticion = construirPeticionBase(
                urlCompleta = "${credenciales.urlLimpia}/rest/v1/$nombreTabla?on_conflict=$columnaConflicto",
                credenciales = credenciales
            )
                .header("Content-Type", "application/json")
                .header("Prefer", "resolution=merge-duplicates,return=minimal")
                .post(json.toRequestBody(tipoJson))
                .build()

            clienteHttp.newCall(peticion).execute().use { respuesta ->
                if (respuesta.isSuccessful) {
                    ResultadoRed.Exito(Unit)
                } else {
                    val cuerpo = respuesta.body?.string().orEmpty()
                    Log.e(TAG, "Error UPSERT $nombreTabla (${respuesta.code}): $cuerpo")
                    ResultadoRed.ErrorServidor(
                        codigoHttp = respuesta.code,
                        detalle = interpretarErrorHttp(respuesta.code, cuerpo)
                    )
                }
            }
        } catch (e: IOException) {
            Log.w(TAG, "Sin conexión al subir $nombreTabla: ${e.message}")
            ResultadoRed.SinConexion("Sin conexión a internet")
        } catch (e: Exception) {
            Log.e(TAG, "Error inesperado al subir $nombreTabla", e)
            ResultadoRed.ErrorServidor(0, "Error subiendo $nombreTabla: ${e.localizedMessage}")
        }
    }

    /**
     * Construye el encabezado HTTP correcto tanto para las claves modernas de Supabase
     * (`sb_publishable_...`, que SOLO usan la cabecera `apikey`) como para las claves legacy
     * JWT (`eyJ...`, que aceptan `apikey` y `Authorization: Bearer`).
     */
    private fun construirPeticionBase(
        urlCompleta: String,
        credenciales: SupabaseCredentials
    ): Request.Builder {
        val clave = credenciales.anonKeyLimpia
        val builder = Request.Builder()
            .url(urlCompleta)
            .header("apikey", clave)

        // Solo agrega Authorization Bearer si la clave tiene formato JWT (3 segmentos separados por punto)
        val esJwtLegacy = !clave.startsWith("sb_") && clave.count { it == '.' } == 2
        if (esJwtLegacy) {
            builder.header("Authorization", "Bearer $clave")
        }
        return builder
    }

    /**
     * Traduce códigos de error HTTP comunes de Supabase a mensajes claros en español para el usuario.
     */
    private fun interpretarErrorHttp(codigo: Int, cuerpo: String): String {
        return when (codigo) {
            401, 403 -> "Clave API (anon key) rechazada o políticas RLS no habilitadas (HTTP $codigo)."
            404 -> "Tabla no encontrada en Supabase. Ejecute el archivo supabase/schema.sql en el SQL Editor."
            else -> "Error del servidor Supabase (HTTP $codigo): ${cuerpo.take(120)}"
        }
    }

    companion object {
        private const val TAG = "SupabaseSyncService"
    }
}
