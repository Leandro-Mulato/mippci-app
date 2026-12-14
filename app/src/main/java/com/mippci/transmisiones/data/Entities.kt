package com.mippci.transmisiones.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass

/**
 * Definición de todas las entidades (tablas) de la base de datos local Room (SQLite)
 * y su correspondencia exacta en JSON (snake_case) con las tablas PostgreSQL en Supabase.
 *
 * Decisiones de diseño clave:
 * 1. Se usan claves primarias UUID (String) en lugar de enteros autoincrementables para que dos o más
 *    dispositivos puedan crear registros sin internet y sincronizarlos sin colisiones de ID.
 * 2. Se mantienen claves foráneas con ON DELETE CASCADE e índices para garantizar integridad relacional.
 * 3. Se incluyen campos `actualizadoEn` y `eliminado` (borrado lógico) para resolver conflictos
 *    por última modificación ("Last-Write-Wins") y propagar eliminaciones entre todos los APKs.
 */

/**
 * Entidad que representa a un funcionario registrado en la plataforma MIPPCI.
 * Tabla local y remota: `usuarios`.
 */
@JsonClass(generateAdapter = true)
@Entity(
    tableName = "usuarios",
    indices = [Index(value = ["rol"]), Index(value = ["actualizado_en"])]
)
data class UserEntity(
    /** Nombre completo único del funcionario usado para iniciar sesión (ej. "Alvaro Perez"). */
    @PrimaryKey
    @ColumnInfo(name = "username")
    @Json(name = "username")
    val username: String,

    /** Primer nombre del funcionario. */
    @ColumnInfo(name = "nombre")
    @Json(name = "nombre")
    val nombre: String,

    /** Apellido del funcionario. */
    @ColumnInfo(name = "apellido")
    @Json(name = "apellido")
    val apellido: String,

    /** Documento de identidad (ej. "V-12345678"). */
    @ColumnInfo(name = "cedula")
    @Json(name = "cedula")
    val cedula: String,

    /** Número de teléfono móvil usado para convocatorias y recuperación por WhatsApp. */
    @ColumnInfo(name = "telefono")
    @Json(name = "telefono")
    val telefono: String,

    /** Contraseña de acceso al sistema. */
    @ColumnInfo(name = "contrasena")
    @Json(name = "contrasena")
    val contrasena: String,

    /** Rol operativo asignado ("Pendiente" hasta ser aprobado por un administrador). */
    @ColumnInfo(name = "rol")
    @Json(name = "rol")
    val rol: String,

    /** Marca de tiempo (milisegundos Unix) de la última modificación para sincronización. */
    @ColumnInfo(name = "actualizado_en")
    @Json(name = "actualizado_en")
    val actualizadoEn: Long = System.currentTimeMillis(),

    /** Bandera de borrado lógico: true oculta el registro y propaga la eliminación a otros APKs. */
    @ColumnInfo(name = "eliminado")
    @Json(name = "eliminado")
    val eliminado: Boolean = false
)

/**
 * Entidad que representa una pauta / orden de transmisión especial en campo.
 * Tabla local y remota: `pautas`.
 */
@JsonClass(generateAdapter = true)
@Entity(
    tableName = "pautas",
    indices = [Index(value = ["actualizado_en"]), Index(value = ["estado"])]
)
data class PautaEntity(
    /** Identificador UUID único global de la pauta. */
    @PrimaryKey
    @ColumnInfo(name = "id")
    @Json(name = "id")
    val id: String = MippciConstants.generarUuid(),

    /** Título descriptivo del evento o transmisión. */
    @ColumnInfo(name = "titulo")
    @Json(name = "titulo")
    val titulo: String,

    /** Fecha programada de cobertura (formato AAAA-MM-DD). */
    @ColumnInfo(name = "fecha")
    @Json(name = "fecha")
    val fecha: String,

    /** Hora programada de cobertura (formato HH:MM). */
    @ColumnInfo(name = "hora")
    @Json(name = "hora")
    val hora: String,

    /** Dirección o georreferencia del lugar de cobertura. */
    @ColumnInfo(name = "ubicacion")
    @Json(name = "ubicacion")
    val ubicacion: String,

    /** Lista de personal técnico asignado separada por comas. */
    @ColumnInfo(name = "personal_asignado")
    @Json(name = "personal_asignado")
    val personalAsignado: String,

    /** Nombre del satélite configurado para el enlace. */
    @ColumnInfo(name = "satelite_nombre")
    @Json(name = "satelite_nombre")
    val sateliteNombre: String,

    /** Frecuencia de transmisión satelital (ej. "3840 MHz"). */
    @ColumnInfo(name = "satelite_frecuencia")
    @Json(name = "satelite_frecuencia")
    val sateliteFrecuencia: String,

    /** Polarización de la antena (ej. "Horizontal (H)" o "Vertical (V)"). */
    @ColumnInfo(name = "satelite_polarizacion")
    @Json(name = "satelite_polarizacion")
    val satelitePolarizacion: String,

    /** Estado operativo actual ("Programada", "En Tránsito", "Enlace Estable", "En Vivo", "Falla", "Cifrado (M5)"). */
    @ColumnInfo(name = "estado")
    @Json(name = "estado")
    val estado: String,

    /** Marca de tiempo (milisegundos Unix) de la última modificación para sincronización. */
    @ColumnInfo(name = "actualizado_en")
    @Json(name = "actualizado_en")
    val actualizadoEn: Long = System.currentTimeMillis(),

    /** Bandera de borrado lógico para sincronizar eliminaciones entre dispositivos. */
    @ColumnInfo(name = "eliminado")
    @Json(name = "eliminado")
    val eliminado: Boolean = false
)

/**
 * Entidad que representa un ítem del checklist de carga de equipos asociado a una pauta.
 * Tabla local y remota: `checklist_items`.
 */
@JsonClass(generateAdapter = true)
@Entity(
    tableName = "checklist_items",
    foreignKeys = [
        ForeignKey(
            entity = PautaEntity::class,
            parentColumns = ["id"],
            childColumns = ["pauta_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["pauta_id"])]
)
data class ChecklistItemEntity(
    /** Identificador UUID único global del ítem de equipo. */
    @PrimaryKey
    @ColumnInfo(name = "id")
    @Json(name = "id")
    val id: String = MippciConstants.generarUuid(),

    /** Clave foránea que vincula este equipo con su pauta correspondiente. */
    @ColumnInfo(name = "pauta_id")
    @Json(name = "pauta_id")
    val pautaId: String,

    /** Nombre descriptivo del equipo técnico a verificar. */
    @ColumnInfo(name = "nombre_item")
    @Json(name = "nombre_item")
    val nombreItem: String,

    /** Indica si el equipo ya fue cargado y verificado en la unidad móvil. */
    @ColumnInfo(name = "esta_cargado")
    @Json(name = "esta_cargado")
    val estaCargado: Boolean,

    /** Marca de tiempo (milisegundos Unix) de la última verificación para sincronización. */
    @ColumnInfo(name = "actualizado_en")
    @Json(name = "actualizado_en")
    val actualizadoEn: Long = System.currentTimeMillis(),

    /** Bandera de borrado lógico. */
    @ColumnInfo(name = "eliminado")
    @Json(name = "eliminado")
    val eliminado: Boolean = false
)

/**
 * Entidad que almacena un reporte de incidencia o falla de hardware enviado desde campo.
 * Tabla local y remota: `reportes_falla`.
 */
@JsonClass(generateAdapter = true)
@Entity(
    tableName = "reportes_falla",
    foreignKeys = [
        ForeignKey(
            entity = PautaEntity::class,
            parentColumns = ["id"],
            childColumns = ["pauta_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["pauta_id"]), Index(value = ["timestamp"])]
)
data class ReporteFallaEntity(
    /** Identificador UUID único global del reporte de falla. */
    @PrimaryKey
    @ColumnInfo(name = "id")
    @Json(name = "id")
    val id: String = MippciConstants.generarUuid(),

    /** Identificador de la pauta donde ocurrió la incidencia. */
    @ColumnInfo(name = "pauta_id")
    @Json(name = "pauta_id")
    val pautaId: String,

    /** Título de la pauta al momento del reporte (para consulta rápida en auditoría). */
    @ColumnInfo(name = "pauta_titulo")
    @Json(name = "pauta_titulo")
    val pautaTitulo: String,

    /** Descripción detallada de la falla o insumo faltante. */
    @ColumnInfo(name = "comentario")
    @Json(name = "comentario")
    val comentario: String,

    /** Momento exacto (milisegundos Unix) en que se registró la falla. */
    @ColumnInfo(name = "timestamp")
    @Json(name = "timestamp")
    val timestamp: Long,

    /** Nombre del funcionario que reportó la incidencia. */
    @ColumnInfo(name = "usuario")
    @Json(name = "usuario")
    val usuario: String
)

/**
 * Entidad de auditoría que guarda cada cambio de estado de una pauta con fecha, hora y autor.
 * Tabla local y remota: `status_logs`.
 */
@JsonClass(generateAdapter = true)
@Entity(
    tableName = "status_logs",
    foreignKeys = [
        ForeignKey(
            entity = PautaEntity::class,
            parentColumns = ["id"],
            childColumns = ["pauta_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["pauta_id"]), Index(value = ["timestamp"])]
)
data class StatusLogEntity(
    /** Identificador UUID único global del registro de auditoría. */
    @PrimaryKey
    @ColumnInfo(name = "id")
    @Json(name = "id")
    val id: String = MippciConstants.generarUuid(),

    /** Identificador de la pauta cuyo estado cambió. */
    @ColumnInfo(name = "pauta_id")
    @Json(name = "pauta_id")
    val pautaId: String,

    /** Título de la pauta al momento del cambio. */
    @ColumnInfo(name = "pauta_titulo")
    @Json(name = "pauta_titulo")
    val pautaTitulo: String,

    /** Estado que tenía la pauta antes de la actualización. */
    @ColumnInfo(name = "estado_anterior")
    @Json(name = "estado_anterior")
    val estadoAnterior: String,

    /** Nuevo estado aplicado a la pauta. */
    @ColumnInfo(name = "estado_nuevo")
    @Json(name = "estado_nuevo")
    val estadoNuevo: String,

    /** Momento exacto (milisegundos Unix) del cambio de estado. */
    @ColumnInfo(name = "timestamp")
    @Json(name = "timestamp")
    val timestamp: Long,

    /** Nombre del funcionario que ejecutó la actualización. */
    @ColumnInfo(name = "usuario")
    @Json(name = "usuario")
    val usuario: String
)

/**
 * Entidad que guarda la ruta táctica de cobertura sincronizada entre coordinadores.
 * Tabla local y remota: `rutas_cobertura`.
 */
@JsonClass(generateAdapter = true)
@Entity(tableName = "rutas_cobertura")
data class RutaCoberturaEntity(
    /** Identificador único de la ruta (por defecto "ruta_principal"). */
    @PrimaryKey
    @ColumnInfo(name = "id")
    @Json(name = "id")
    val id: String = MippciConstants.ID_RUTA_PRINCIPAL,

    /** Lista de puntos de control separados por "||". */
    @ColumnInfo(name = "puntos_serializados")
    @Json(name = "puntos_serializados")
    val puntosSerializados: String,

    /** Marca de tiempo (milisegundos Unix) de la última actualización de la ruta. */
    @ColumnInfo(name = "actualizado_en")
    @Json(name = "actualizado_en")
    val actualizadoEn: Long = System.currentTimeMillis()
)
