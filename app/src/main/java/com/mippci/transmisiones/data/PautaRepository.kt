package com.mippci.transmisiones.data

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Resumen devuelto tras ejecutar un ciclo completo de sincronización con Supabase.
 *
 * @property estado Estado final de conectividad tras el intento.
 * @property huboCambiosRemotos True si se recibieron actualizaciones nuevas de otros teléfonos.
 * @property mensajeError Detalle legible en caso de fallo de configuración o red.
 */
data class ResumenSincronizacion(
    val estado: EstadoSincronizacion,
    val huboCambiosRemotos: Boolean = false,
    val mensajeError: String? = null
)

/**
 * Repositorio central de datos (patrón Offline-First).
 *
 * Responsabilidades:
 * 1. Exponer flujos reactivos (`Flow`) desde Room para que la interfaz responda al instante.
 * 2. Persistir cada operación localmente primero y replicarla inmediatamente a Supabase.
 * 3. Ejecutar sincronizaciones bidireccionales completas respetando el orden de claves foráneas
 *    (`usuarios` -> `pautas` -> `checklist_items` -> `reportes_falla` -> `status_logs` -> `rutas_cobertura`)
 *    y protegidas mediante un `Mutex` para evitar carreras entre hilos.
 */
class PautaRepository(
    private val dao: PautaDao,
    val supabaseConfig: SupabaseConfig,
    private val syncService: SupabaseSyncService
) {

    /** Candado de exclusión mutua para evitar que dos sincronizaciones corran simultáneamente. */
    private val syncMutex = Mutex()

    /** Estado reactivo de la conexión con Supabase mostrado en la interfaz. */
    private val _estadoSync = MutableStateFlow(
        if (supabaseConfig.estaConfigurada()) EstadoSincronizacion.SINCRONIZANDO
        else EstadoSincronizacion.SIN_CONFIGURAR
    )
    val estadoSync: StateFlow<EstadoSincronizacion> = _estadoSync.asStateFlow()

    /** Último mensaje de diagnóstico de sincronización (útil si falta configurar o falla una clave). */
    private val _mensajeSync = MutableStateFlow<String?>(null)
    val mensajeSync: StateFlow<String?> = _mensajeSync.asStateFlow()

    // =========================================================================
    // FLUJOS REACTIVOS PARA LA INTERFAZ (LECTURA DIRECTA DESDE ROOM)
    // =========================================================================

    /** Lista reactiva de pautas activas (excluye eliminadas). */
    val pautasActivas: Flow<List<PautaEntity>> = dao.observarPautasActivas()

    /** Historial completo de pautas (incluye activas, finalizadas y eliminadas) para auditoría. */
    val historialCompletoPautas: Flow<List<PautaEntity>> = dao.observarHistorialCompletoPautas()

    /** Lista reactiva de reportes de falla técnica. */
    val reportesFalla: Flow<List<ReporteFallaEntity>> = dao.observarReportesFalla()

    /** Lista reactiva del historial cronológico de cambios de estado. */
    val statusLogs: Flow<List<StatusLogEntity>> = dao.observarStatusLogs()

    /** Lista reactiva de usuarios activos (excluye eliminados). */
    val usuariosActivos: Flow<List<UserEntity>> = dao.observarUsuariosActivos()

    /** Ruta táctica principal sincronizada entre todos los coordinadores. */
    val rutaPrincipal: Flow<RutaCoberturaEntity?> = dao.observarRutaPorId()

    /** Observa los ítems de checklist activos correspondientes a una pauta. */
    fun observarChecklistPorPauta(pautaId: String): Flow<List<ChecklistItemEntity>> =
        dao.observarChecklistPorPauta(pautaId)

    // =========================================================================
    // INICIALIZACIÓN LIMPIA (SOLO ADMINISTRADORES BASE Y RUTA INICIAL)
    // =========================================================================

    /**
     * Garantiza que exista el usuario administrador base y la ruta inicial en la base local
     * cuando el teléfono se abre por primera vez (incluso sin internet).
     */
    suspend fun asegurarDatosBase() {
        val usuariosExistentes = dao.obtenerTodosUsuariosParaSync()
        if (usuariosExistentes.isEmpty()) {
            dao.guardarUsuarios(MippciConstants.USUARIOS_BASE)
        }
        val rutaExistente = dao.obtenerRutaPorIdSync()
        if (rutaExistente == null) {
            dao.guardarRuta(
                RutaCoberturaEntity(
                    id = MippciConstants.ID_RUTA_PRINCIPAL,
                    puntosSerializados = MippciConstants.serializarPuntosRuta(MippciConstants.PUNTOS_RUTA_INICIALES),
                    actualizadoEn = MippciConstants.TIMESTAMP_SEMILLA
                )
            )
        }
    }

    // =========================================================================
    // OPERACIONES CRUD CON REPLICA INMEDIATA HACIA SUPABASE
    // =========================================================================

    /** Busca una pauta por UUID en la base local. */
    suspend fun obtenerPautaPorId(id: String): PautaEntity? = dao.obtenerPautaPorId(id)

    /** Busca un usuario activo por su nombre completo. */
    suspend fun obtenerUsuarioActivo(username: String): UserEntity? =
        dao.obtenerUsuarioActivoPorNombre(username)

    /** Verifica si un nombre de usuario ya existe en el sistema (aunque esté inactivo). */
    suspend fun obtenerUsuarioExacto(username: String): UserEntity? =
        dao.obtenerUsuarioPorNombreExacto(username)

    /**
     * Crea una pauta nueva junto con su checklist de equipos y registro inicial de auditoría,
     * guardando localmente primero y subiendo de inmediato a Supabase en el orden correcto de FK.
     */
    suspend fun crearPautaConChecklist(
        pauta: PautaEntity,
        checklist: List<ChecklistItemEntity>,
        logInicial: StatusLogEntity
    ) {
        dao.guardarPauta(pauta)
        dao.guardarChecklistItems(checklist)
        dao.guardarStatusLog(logInicial)

        if (supabaseConfig.estaConfigurada()) {
            // Primero subimos la pauta padre para cumplir la clave foránea en PostgreSQL
            val resPauta = syncService.subirPautas(listOf(pauta))
            if (resPauta is ResultadoRed.Exito) {
                syncService.subirChecklist(checklist)
                syncService.subirStatusLogs(listOf(logInicial))
            }
        }
    }

    /** Actualiza los datos editados de una pauta y los replica en Supabase. */
    suspend fun actualizarPauta(pauta: PautaEntity) {
        val actualizada = pauta.copy(actualizadoEn = System.currentTimeMillis())
        dao.guardarPauta(actualizada)
        if (supabaseConfig.estaConfigurada()) {
            syncService.subirPautas(listOf(actualizada))
        }
    }

    /**
     * Marca una pauta como eliminada (borrado lógico) y envía la marca a Supabase
     * para que desaparezca automáticamente en todos los demás APKs conectados.
     */
    suspend fun eliminarPauta(pauta: PautaEntity) {
        val ahora = System.currentTimeMillis()
        dao.marcarPautaEliminada(pauta.id, ahora)
        if (supabaseConfig.estaConfigurada()) {
            syncService.subirPautas(listOf(pauta.copy(eliminado = true, actualizadoEn = ahora)))
        }
    }

    /** Actualiza el estado de carga de un equipo del checklist y lo sincroniza en la nube. */
    suspend fun actualizarChecklistItem(itemId: String, estaCargado: Boolean) {
        val ahora = System.currentTimeMillis()
        dao.actualizarEstadoChecklistItem(itemId, estaCargado, ahora)
        val itemActualizado = dao.obtenerChecklistItemPorId(itemId)
        if (itemActualizado != null && supabaseConfig.estaConfigurada()) {
            syncService.subirChecklist(listOf(itemActualizado))
        }
    }

    /** Cambia el estado operativo de una pauta, registra la auditoría y sube ambos a Supabase. */
    suspend fun cambiarEstadoPauta(pauta: PautaEntity, nuevoEstado: String, log: StatusLogEntity) {
        val ahora = log.timestamp
        dao.actualizarEstadoPauta(pauta.id, nuevoEstado, ahora)
        dao.guardarStatusLog(log)
        if (supabaseConfig.estaConfigurada()) {
            val pautaActualizada = pauta.copy(estado = nuevoEstado, actualizadoEn = ahora)
            val resPauta = syncService.subirPautas(listOf(pautaActualizada))
            if (resPauta is ResultadoRed.Exito) {
                syncService.subirStatusLogs(listOf(log))
            }
        }
    }

    /** Registra un reporte de falla técnica, cambia la pauta a estado "Falla" y replica todo a la nube. */
    suspend fun registrarReporteFalla(
        pauta: PautaEntity,
        reporte: ReporteFallaEntity,
        log: StatusLogEntity
    ) {
        val ahora = reporte.timestamp
        dao.guardarReporteFalla(reporte)
        dao.actualizarEstadoPauta(pauta.id, "Falla", ahora)
        dao.guardarStatusLog(log)

        if (supabaseConfig.estaConfigurada()) {
            val pautaActualizada = pauta.copy(estado = "Falla", actualizadoEn = ahora)
            val resPauta = syncService.subirPautas(listOf(pautaActualizada))
            if (resPauta is ResultadoRed.Exito) {
                syncService.subirReportesFalla(listOf(reporte))
                syncService.subirStatusLogs(listOf(log))
            }
        }
    }

    /** Guarda un usuario nuevo o actualizado (rol, contraseña) y lo replica en Supabase. */
    suspend fun guardarUsuario(usuario: UserEntity) {
        val actualizado = usuario.copy(actualizadoEn = System.currentTimeMillis())
        dao.guardarUsuario(actualizado)
        if (supabaseConfig.estaConfigurada()) {
            syncService.subirUsuarios(listOf(actualizado))
        }
    }

    /** Marca un usuario como eliminado lógicamente para eliminarlo en todos los dispositivos. */
    suspend fun eliminarUsuario(username: String) {
        val existente = dao.obtenerUsuarioPorNombreExacto(username) ?: return
        val ahora = System.currentTimeMillis()
        dao.marcarUsuarioEliminado(existente.username, ahora)
        if (supabaseConfig.estaConfigurada()) {
            syncService.subirUsuarios(listOf(existente.copy(eliminado = true, actualizadoEn = ahora)))
        }
    }

    /** Guarda la ruta táctica de cobertura y la sincroniza para que todos los coordinadores la vean. */
    suspend fun actualizarRutaPrincipal(puntos: List<String>) {
        val ruta = RutaCoberturaEntity(
            id = MippciConstants.ID_RUTA_PRINCIPAL,
            puntosSerializados = MippciConstants.serializarPuntosRuta(puntos),
            actualizadoEn = System.currentTimeMillis()
        )
        dao.guardarRuta(ruta)
        if (supabaseConfig.estaConfigurada()) {
            syncService.subirRutas(listOf(ruta))
        }
    }

    // =========================================================================
    // CONFIGURACIÓN Y PRUEBA DE CONEXIÓN A SUPABASE
    // =========================================================================

    /** Verifica si la URL y clave ingresadas conectan correctamente con las tablas de Supabase. */
    suspend fun probarYGuardarCredenciales(url: String, anonKey: String): ResultadoRed<Unit> {
        val credenciales = SupabaseCredentials(url = url, anonKey = anonKey)
        val resultado = syncService.probarConexion(credenciales)
        if (resultado is ResultadoRed.Exito) {
            supabaseConfig.guardarCredenciales(credenciales.urlLimpia, credenciales.anonKeyLimpia)
            _estadoSync.value = EstadoSincronizacion.SINCRONIZANDO
            _mensajeSync.value = null
        }
        return resultado
    }

    // =========================================================================
    // MOTOR DE SINCRONIZACIÓN BIDIRECCIONAL COMPLETA (TODAS LAS TABLAS)
    // =========================================================================

    /**
     * Sincroniza las 6 tablas entre SQLite (Room) y PostgreSQL (Supabase) de forma segura y ordenada.
     *
     * Orden de sincronización para respetar claves foráneas:
     * 1. `usuarios`
     * 2. `pautas`
     * 3. `checklist_items` (depende de `pautas`)
     * 4. `reportes_falla` (depende de `pautas`)
     * 5. `status_logs` (depende de `pautas`)
     * 6. `rutas_cobertura`
     */
    suspend fun sincronizarTodo(): ResumenSincronizacion {
        if (!supabaseConfig.estaConfigurada()) {
            _estadoSync.value = EstadoSincronizacion.SIN_CONFIGURAR
            _mensajeSync.value = "Configure la URL y clave de Supabase para sincronizar entre dispositivos."
            return ResumenSincronizacion(
                estado = EstadoSincronizacion.SIN_CONFIGURAR,
                mensajeError = _mensajeSync.value
            )
        }

        return syncMutex.withLock {
            _estadoSync.value = EstadoSincronizacion.SINCRONIZANDO
            var huboCambiosRemotos = false

            // 1. Sincronizar Usuarios
            when (val resUsuarios = sincronizarUsuarios()) {
                is ResultadoRed.Exito -> if (resUsuarios.datos) huboCambiosRemotos = true
                is ResultadoRed.SinConexion -> return@withLock finalizarConSinConexion(resUsuarios.detalle)
                is ResultadoRed.ErrorServidor -> return@withLock finalizarConError(resUsuarios.detalle)
            }

            // 2. Sincronizar Pautas (tabla padre de checklist, reportes y logs)
            when (val resPautas = sincronizarPautas()) {
                is ResultadoRed.Exito -> if (resPautas.datos) huboCambiosRemotos = true
                is ResultadoRed.SinConexion -> return@withLock finalizarConSinConexion(resPautas.detalle)
                is ResultadoRed.ErrorServidor -> return@withLock finalizarConError(resPautas.detalle)
            }

            // 3. Sincronizar Checklist de Equipos
            when (val resChecklist = sincronizarChecklist()) {
                is ResultadoRed.Exito -> if (resChecklist.datos) huboCambiosRemotos = true
                is ResultadoRed.SinConexion -> return@withLock finalizarConSinConexion(resChecklist.detalle)
                is ResultadoRed.ErrorServidor -> return@withLock finalizarConError(resChecklist.detalle)
            }

            // 4. Sincronizar Reportes de Falla
            when (val resReportes = sincronizarReportes()) {
                is ResultadoRed.Exito -> if (resReportes.datos) huboCambiosRemotos = true
                is ResultadoRed.SinConexion -> return@withLock finalizarConSinConexion(resReportes.detalle)
                is ResultadoRed.ErrorServidor -> return@withLock finalizarConError(resReportes.detalle)
            }

            // 5. Sincronizar Logs de Auditoría
            when (val resLogs = sincronizarLogs()) {
                is ResultadoRed.Exito -> if (resLogs.datos) huboCambiosRemotos = true
                is ResultadoRed.SinConexion -> return@withLock finalizarConSinConexion(resLogs.detalle)
                is ResultadoRed.ErrorServidor -> return@withLock finalizarConError(resLogs.detalle)
            }

            // 6. Sincronizar Ruta de Cobertura
            when (val resRutas = sincronizarRutas()) {
                is ResultadoRed.Exito -> if (resRutas.datos) huboCambiosRemotos = true
                is ResultadoRed.SinConexion -> return@withLock finalizarConSinConexion(resRutas.detalle)
                is ResultadoRed.ErrorServidor -> return@withLock finalizarConError(resRutas.detalle)
            }

            _estadoSync.value = EstadoSincronizacion.SINCRONIZADO
            _mensajeSync.value = null
            ResumenSincronizacion(
                estado = EstadoSincronizacion.SINCRONIZADO,
                huboCambiosRemotos = huboCambiosRemotos
            )
        }
    }

    /** Sincroniza únicamente la tabla de usuarios (útil justo antes de validar un inicio de sesión). */
    suspend fun sincronizarSoloUsuarios(): Boolean {
        if (!supabaseConfig.estaConfigurada()) return false
        return syncMutex.withLock {
            sincronizarUsuarios() is ResultadoRed.Exito
        }
    }

    // --- Rutinas internas de fusión por tabla ---

    private suspend fun sincronizarUsuarios(): ResultadoRed<Boolean> {
        val remotos = when (val res = syncService.descargarUsuarios()) {
            is ResultadoRed.Exito -> res.datos
            is ResultadoRed.SinConexion -> return res
            is ResultadoRed.ErrorServidor -> return res
        }

        val locales = dao.obtenerTodosUsuariosParaSync()
        val plan = SyncMergeEngine.fusionarPorTimestamp(
            locales = locales,
            remotos = remotos,
            obtenerClave = { it.username },
            obtenerTimestamp = { it.actualizadoEn }
        )

        if (plan.paraGuardarEnLocal.isNotEmpty()) {
            dao.guardarUsuarios(plan.paraGuardarEnLocal)
        }
        if (plan.paraSubirANube.isNotEmpty()) {
            when (val resSubida = syncService.subirUsuarios(plan.paraSubirANube)) {
                is ResultadoRed.Exito -> Unit
                is ResultadoRed.SinConexion -> return resSubida
                is ResultadoRed.ErrorServidor -> return resSubida
            }
        }
        return ResultadoRed.Exito(plan.huboCambiosDesdeNube)
    }

    private suspend fun sincronizarPautas(): ResultadoRed<Boolean> {
        val remotos = when (val res = syncService.descargarPautas()) {
            is ResultadoRed.Exito -> res.datos
            is ResultadoRed.SinConexion -> return res
            is ResultadoRed.ErrorServidor -> return res
        }

        val locales = dao.obtenerTodasPautasParaSync()
        val plan = SyncMergeEngine.fusionarPorTimestamp(
            locales = locales,
            remotos = remotos,
            obtenerClave = { it.id },
            obtenerTimestamp = { it.actualizadoEn }
        )

        if (plan.paraGuardarEnLocal.isNotEmpty()) {
            dao.guardarPautas(plan.paraGuardarEnLocal)
        }
        if (plan.paraSubirANube.isNotEmpty()) {
            when (val resSubida = syncService.subirPautas(plan.paraSubirANube)) {
                is ResultadoRed.Exito -> Unit
                is ResultadoRed.SinConexion -> return resSubida
                is ResultadoRed.ErrorServidor -> return resSubida
            }
        }
        return ResultadoRed.Exito(plan.huboCambiosDesdeNube)
    }

    private suspend fun sincronizarChecklist(): ResultadoRed<Boolean> {
        val remotos = when (val res = syncService.descargarChecklist()) {
            is ResultadoRed.Exito -> res.datos
            is ResultadoRed.SinConexion -> return res
            is ResultadoRed.ErrorServidor -> return res
        }

        val idsPautasValidas = dao.obtenerTodasPautasParaSync().map { it.id }.toSet()
        val remotosValidos = remotos.filter { it.pautaId in idsPautasValidas }
        val locales = dao.obtenerTodosChecklistParaSync()

        val plan = SyncMergeEngine.fusionarPorTimestamp(
            locales = locales,
            remotos = remotosValidos,
            obtenerClave = { it.id },
            obtenerTimestamp = { it.actualizadoEn }
        )

        if (plan.paraGuardarEnLocal.isNotEmpty()) {
            dao.guardarChecklistItems(plan.paraGuardarEnLocal)
        }
        if (plan.paraSubirANube.isNotEmpty()) {
            when (val resSubida = syncService.subirChecklist(plan.paraSubirANube)) {
                is ResultadoRed.Exito -> Unit
                is ResultadoRed.SinConexion -> return resSubida
                is ResultadoRed.ErrorServidor -> return resSubida
            }
        }
        return ResultadoRed.Exito(plan.huboCambiosDesdeNube)
    }

    private suspend fun sincronizarReportes(): ResultadoRed<Boolean> {
        val remotos = when (val res = syncService.descargarReportesFalla()) {
            is ResultadoRed.Exito -> res.datos
            is ResultadoRed.SinConexion -> return res
            is ResultadoRed.ErrorServidor -> return res
        }

        val idsPautasValidas = dao.obtenerTodasPautasParaSync().map { it.id }.toSet()
        val remotosValidos = remotos.filter { it.pautaId in idsPautasValidas }
        val locales = dao.obtenerTodosReportesParaSync()

        val plan = SyncMergeEngine.fusionarInmutables(
            locales = locales,
            remotos = remotosValidos,
            obtenerClave = { it.id }
        )

        if (plan.paraGuardarEnLocal.isNotEmpty()) {
            dao.guardarReportesFalla(plan.paraGuardarEnLocal)
        }
        if (plan.paraSubirANube.isNotEmpty()) {
            when (val resSubida = syncService.subirReportesFalla(plan.paraSubirANube)) {
                is ResultadoRed.Exito -> Unit
                is ResultadoRed.SinConexion -> return resSubida
                is ResultadoRed.ErrorServidor -> return resSubida
            }
        }
        return ResultadoRed.Exito(plan.huboCambiosDesdeNube)
    }

    private suspend fun sincronizarLogs(): ResultadoRed<Boolean> {
        val remotos = when (val res = syncService.descargarStatusLogs()) {
            is ResultadoRed.Exito -> res.datos
            is ResultadoRed.SinConexion -> return res
            is ResultadoRed.ErrorServidor -> return res
        }

        val idsPautasValidas = dao.obtenerTodasPautasParaSync().map { it.id }.toSet()
        val remotosValidos = remotos.filter { it.pautaId in idsPautasValidas }
        val locales = dao.obtenerTodosLogsParaSync()

        val plan = SyncMergeEngine.fusionarInmutables(
            locales = locales,
            remotos = remotosValidos,
            obtenerClave = { it.id }
        )

        if (plan.paraGuardarEnLocal.isNotEmpty()) {
            dao.guardarStatusLogs(plan.paraGuardarEnLocal)
        }
        if (plan.paraSubirANube.isNotEmpty()) {
            when (val resSubida = syncService.subirStatusLogs(plan.paraSubirANube)) {
                is ResultadoRed.Exito -> Unit
                is ResultadoRed.SinConexion -> return resSubida
                is ResultadoRed.ErrorServidor -> return resSubida
            }
        }
        return ResultadoRed.Exito(plan.huboCambiosDesdeNube)
    }

    private suspend fun sincronizarRutas(): ResultadoRed<Boolean> {
        val remotos = when (val res = syncService.descargarRutas()) {
            is ResultadoRed.Exito -> res.datos
            is ResultadoRed.SinConexion -> return res
            is ResultadoRed.ErrorServidor -> return res
        }

        val local = listOfNotNull(dao.obtenerRutaPorIdSync())
        val plan = SyncMergeEngine.fusionarPorTimestamp(
            locales = local,
            remotos = remotos,
            obtenerClave = { it.id },
            obtenerTimestamp = { it.actualizadoEn }
        )

        plan.paraGuardarEnLocal.forEach { dao.guardarRuta(it) }
        if (plan.paraSubirANube.isNotEmpty()) {
            when (val resSubida = syncService.subirRutas(plan.paraSubirANube)) {
                is ResultadoRed.Exito -> Unit
                is ResultadoRed.SinConexion -> return resSubida
                is ResultadoRed.ErrorServidor -> return resSubida
            }
        }
        return ResultadoRed.Exito(plan.huboCambiosDesdeNube)
    }

    private fun finalizarConSinConexion(detalle: String): ResumenSincronizacion {
        _estadoSync.value = EstadoSincronizacion.SIN_CONEXION
        _mensajeSync.value = detalle
        return ResumenSincronizacion(EstadoSincronizacion.SIN_CONEXION, false, detalle)
    }

    private fun finalizarConError(detalle: String): ResumenSincronizacion {
        _estadoSync.value = EstadoSincronizacion.ERROR
        _mensajeSync.value = detalle
        return ResumenSincronizacion(EstadoSincronizacion.ERROR, false, detalle)
    }
}
