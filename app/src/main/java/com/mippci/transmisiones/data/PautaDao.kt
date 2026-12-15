package com.mippci.transmisiones.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

/**
 * Objeto de Acceso a Datos (DAO) de Room para todas las tablas locales de la aplicación.
 *
 * Separa claramente:
 * - Consultas reactivas (`Flow`) para la interfaz: filtran `eliminado = 0` para ocultar elementos borrados.
 * - Consultas síncronas (`suspend`) para el motor de sincronización: incluyen registros borrados
 *   lógicamente (tombstones) para propagar eliminaciones hacia Supabase y otros dispositivos.
 */
@Dao
interface PautaDao {

    // =========================================================================
    // SECCIÓN 1: PAUTAS DE TRANSMISIÓN
    // =========================================================================

    /** Observa en tiempo real todas las pautas activas ordenadas por la más reciente. */
    @Query("SELECT * FROM pautas WHERE eliminado = 0 ORDER BY actualizado_en DESC")
    fun observarPautasActivas(): Flow<List<PautaEntity>>

    /** Observa el historial completo de pautas (activas, finalizadas y eliminadas) para consulta histórica. */
    @Query("SELECT * FROM pautas ORDER BY actualizado_en DESC")
    fun observarHistorialCompletoPautas(): Flow<List<PautaEntity>>

    /** Obtiene todas las pautas (incluidas las marcadas como eliminadas) para sincronizar con la nube. */
    @Query("SELECT * FROM pautas")
    suspend fun obtenerTodasPautasParaSync(): List<PautaEntity>

    /** Busca una pauta específica por su UUID (sin importar si está eliminada). */
    @Query("SELECT * FROM pautas WHERE id = :id LIMIT 1")
    suspend fun obtenerPautaPorId(id: String): PautaEntity?

    /** Inserta o reemplaza una pauta en la base de datos local. */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun guardarPauta(pauta: PautaEntity)

    /** Inserta o reemplaza un lote de pautas recibidas desde Supabase. */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun guardarPautas(pautas: List<PautaEntity>)

    /** Actualiza el estado operativo de una pauta y su marca de tiempo de modificación. */
    @Query("UPDATE pautas SET estado = :nuevoEstado, actualizado_en = :timestamp WHERE id = :id")
    suspend fun actualizarEstadoPauta(id: String, nuevoEstado: String, timestamp: Long)

    /** Marca una pauta como eliminada (borrado lógico) para propagar la eliminación a otros APKs. */
    @Query("UPDATE pautas SET eliminado = 1, actualizado_en = :timestamp WHERE id = :id")
    suspend fun marcarPautaEliminada(id: String, timestamp: Long)

    // =========================================================================
    // SECCIÓN 2: CHECKLIST DE EQUIPOS POR PAUTA
    // =========================================================================

    /** Observa en tiempo real los equipos activos asignados a una pauta específica. */
    @Query("SELECT * FROM checklist_items WHERE pauta_id = :pautaId AND eliminado = 0 ORDER BY nombre_item ASC")
    fun observarChecklistPorPauta(pautaId: String): Flow<List<ChecklistItemEntity>>

    /** Obtiene todos los ítems de checklist locales para la sincronización bidireccional. */
    @Query("SELECT * FROM checklist_items")
    suspend fun obtenerTodosChecklistParaSync(): List<ChecklistItemEntity>

    /** Busca un ítem individual de checklist por su UUID. */
    @Query("SELECT * FROM checklist_items WHERE id = :id LIMIT 1")
    suspend fun obtenerChecklistItemPorId(id: String): ChecklistItemEntity?

    /** Inserta o reemplaza varios ítems de checklist a la vez. */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun guardarChecklistItems(items: List<ChecklistItemEntity>)

    /** Actualiza si un equipo ya fue cargado en el vehículo y registra la hora del cambio. */
    @Query("UPDATE checklist_items SET esta_cargado = :estaCargado, actualizado_en = :timestamp WHERE id = :id")
    suspend fun actualizarEstadoChecklistItem(id: String, estaCargado: Boolean, timestamp: Long)

    // =========================================================================
    // SECCIÓN 3: REPORTES DE FALLA TÉCNICA
    // =========================================================================

    /** Observa en tiempo real todos los reportes de falla ordenados del más reciente al más antiguo. */
    @Query("SELECT * FROM reportes_falla ORDER BY timestamp DESC")
    fun observarReportesFalla(): Flow<List<ReporteFallaEntity>>

    /** Obtiene la lista completa de reportes de falla para sincronización. */
    @Query("SELECT * FROM reportes_falla")
    suspend fun obtenerTodosReportesParaSync(): List<ReporteFallaEntity>

    /** Inserta o actualiza un reporte de falla individual. */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun guardarReporteFalla(reporte: ReporteFallaEntity)

    /** Inserta o actualiza múltiples reportes de falla recibidos de la nube. */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun guardarReportesFalla(reportes: List<ReporteFallaEntity>)

    // =========================================================================
    // SECCIÓN 4: AUDITORÍA / HISTORIAL DE ESTADOS
    // =========================================================================

    /** Observa en tiempo real la trazabilidad de cambios de estado. */
    @Query("SELECT * FROM status_logs ORDER BY timestamp DESC")
    fun observarStatusLogs(): Flow<List<StatusLogEntity>>

    /** Obtiene todos los logs de auditoría locales para sincronización. */
    @Query("SELECT * FROM status_logs")
    suspend fun obtenerTodosLogsParaSync(): List<StatusLogEntity>

    /** Guarda un nuevo registro de auditoría de estado. */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun guardarStatusLog(log: StatusLogEntity)

    /** Guarda un lote de registros de auditoría sincronizados desde Supabase. */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun guardarStatusLogs(logs: List<StatusLogEntity>)

    // =========================================================================
    // SECCIÓN 5: USUARIOS / PERSONAL INSTITUCIONAL
    // =========================================================================

    /** Observa en tiempo real todos los funcionarios activos (no eliminados). */
    @Query("SELECT * FROM usuarios WHERE eliminado = 0 ORDER BY username ASC")
    fun observarUsuariosActivos(): Flow<List<UserEntity>>

    /** Obtiene todos los usuarios (incluyendo borrados lógicos) para sincronizar con Supabase. */
    @Query("SELECT * FROM usuarios")
    suspend fun obtenerTodosUsuariosParaSync(): List<UserEntity>

    /** Busca un usuario activo por su nombre de usuario exacto (sin distinguir mayúsculas/minúsculas). */
    @Query("SELECT * FROM usuarios WHERE LOWER(username) = LOWER(:username) AND eliminado = 0 LIMIT 1")
    suspend fun obtenerUsuarioActivoPorNombre(username: String): UserEntity?

    /** Busca un usuario por nombre exacto incluyendo eliminados (útil para validar registros/sync). */
    @Query("SELECT * FROM usuarios WHERE LOWER(username) = LOWER(:username) LIMIT 1")
    suspend fun obtenerUsuarioPorNombreExacto(username: String): UserEntity?

    /** Inserta o reemplaza un usuario en la base local. */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun guardarUsuario(usuario: UserEntity)

    /** Inserta o reemplaza una lista de usuarios sincronizados desde la nube. */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun guardarUsuarios(usuarios: List<UserEntity>)

    /** Marca un usuario como eliminado lógicamente para que desaparezca en todos los dispositivos. */
    @Query("UPDATE usuarios SET eliminado = 1, actualizado_en = :timestamp WHERE username = :username")
    suspend fun marcarUsuarioEliminado(username: String, timestamp: Long)

    // =========================================================================
    // SECCIÓN 6: RUTA DE COBERTURA COMPARTIDA
    // =========================================================================

    /** Observa en tiempo real la ruta táctica principal de cobertura. */
    @Query("SELECT * FROM rutas_cobertura WHERE id = :id LIMIT 1")
    fun observarRutaPorId(id: String = MippciConstants.ID_RUTA_PRINCIPAL): Flow<RutaCoberturaEntity?>

    /** Obtiene la ruta principal de forma síncrona para la sincronización con la nube. */
    @Query("SELECT * FROM rutas_cobertura WHERE id = :id LIMIT 1")
    suspend fun obtenerRutaPorIdSync(id: String = MippciConstants.ID_RUTA_PRINCIPAL): RutaCoberturaEntity?

    /** Guarda o reemplaza una ruta de cobertura en la base de datos local. */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun guardarRuta(ruta: RutaCoberturaEntity)
}
