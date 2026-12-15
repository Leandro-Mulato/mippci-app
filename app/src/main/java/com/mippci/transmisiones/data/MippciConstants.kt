package com.mippci.transmisiones.data

import java.util.UUID

/**
 * Constantes institucionales, catálogos y utilidades compartidas de la aplicación MIPPCI.
 *
 * Centraliza los roles, estados de transmisión, equipos estándar y usuarios base para evitar
 * duplicar listas en múltiples pantallas y mantener consistencia entre base de datos e interfaz.
 */
object MippciConstants {

    /** Nombre de usuario de la cuenta administradora raíz del sistema. */
    const val USUARIO_ADMIN_DEFECTO = "Administrador"

    /** Marca de tiempo fija utilizada para los registros semilla (inferior a cualquier cambio real). */
    const val TIMESTAMP_SEMILLA = 1700000000000L

    /** Identificador único de la ruta principal de cobertura en la tabla rutas_cobertura. */
    const val ID_RUTA_PRINCIPAL = "ruta_principal"

    /** Separador seguro para guardar la lista de puntos de ruta como una sola cadena de texto. */
    const val SEPARADOR_RUTA = "||"

    /** Catálogo oficial de cargos / roles asignables al personal de la Dirección de Transmisiones Especiales. */
    val ROLES_INSTITUCIONALES: List<String> = listOf(
        "Técnico de Fly",
        "Asistente de Fly",
        "Operador de Audio",
        "Asistente de audio",
        "Camarógrafo",
        "Asistente de Camarógrafo",
        "Técnico de Potencia",
        "Asistente de potencia",
        "Chofer / Transporte",
        "Asistente de Logística",
        "Periodista",
        "Productor",
        "Director",
        "Coordinador",
        "Jefe de división"
    )

    /** Roles con acceso al panel de coordinación (creación de pautas, mapa, auditoría y personal). */
    val ROLES_COORDINACION: Set<String> = setOf(
        "Administrador",
        "Coordinador",
        "Jefe de división",
        "Productor"
    )

    /** Roles con permisos administrativos para crear usuarios, aprobar registros, cambiar roles y eliminar personal. */
    val ROLES_ADMINISTRADORES: Set<String> = setOf(
        "Administrador",
        "Jefe de división",
        "Coordinador"
    )

    /** Lista estándar de equipos cargados automáticamente al registrar una nueva pauta de transmisión. */
    val CHECKLIST_EQUIPOS_BASE: List<String> = listOf(
        "Antena Satelital Flyaway",
        "Amplificador Transmisor HPA",
        "Cámara de Cobertura de Prensa",
        "Trípode de Cámara",
        "Micrófonos Inalámbricos de Mano",
        "Kit de Cables Coaxiales / SDI",
        "Baterías de Respaldo Cargadas"
    )

    /** Puntos iniciales por defecto para la ruta táctica de cobertura en Caracas. */
    val PUNTOS_RUTA_INICIALES: List<String> = listOf(
        "Plaza Bolívar (Inicio)",
        "Avenida Universidad",
        "Avenida Urdaneta",
        "Miraflores (Llegada)"
    )

    /**
     * Único usuario administrador base del sistema.
     * Desde esta cuenta el administrador crea y asigna roles al resto del personal.
     */
    val USUARIOS_BASE: List<UserEntity> = listOf(
        UserEntity(
            username = USUARIO_ADMIN_DEFECTO,
            nombre = "Administrador",
            apellido = "Sistema",
            cedula = "V-00000000",
            telefono = "04120000000",
            contrasena = "mippci2026",
            rol = "Administrador",
            actualizadoEn = TIMESTAMP_SEMILLA,
            eliminado = false
        )
    )

    /** Genera un identificador único universal (UUID v4) para evitar colisiones entre dispositivos. */
    fun generarUuid(): String = UUID.randomUUID().toString()

    /**
     * Normaliza un número telefónico venezolano al formato internacional requerido por WhatsApp (58XXXXXXXXXX).
     * Ejemplo: "0412-1234567" -> "584121234567".
     */
    fun formatearNumeroWhatsApp(telefono: String): String {
        val soloDigitos = telefono.filter { it.isDigit() }
        return when {
            soloDigitos.startsWith("58") -> soloDigitos
            soloDigitos.startsWith("0") -> "58" + soloDigitos.substring(1)
            soloDigitos.length == 10 && soloDigitos.startsWith("4") -> "58$soloDigitos"
            else -> if (soloDigitos.startsWith("4")) "58$soloDigitos" else soloDigitos
        }
    }

    /** Convierte una lista de puntos de ruta en una cadena serializada para almacenarla en base de datos. */
    fun serializarPuntosRuta(puntos: List<String>): String {
        return puntos.map { it.trim() }.filter { it.isNotEmpty() }.joinToString(SEPARADOR_RUTA)
    }

    /** Reconstruye la lista de puntos de ruta desde su formato serializado. */
    fun deserializarPuntosRuta(serializado: String): List<String> {
        return serializado.split(SEPARADOR_RUTA).map { it.trim() }.filter { it.isNotEmpty() }
    }

    /**
     * Comprueba con precisión si un funcionario específico figura dentro del campo
     * `personalAsignado` de una pauta (formato: "Nombre Apellido (Rol), Otro Nombre (Rol)").
     */
    fun estaUsuarioPautado(personalAsignado: String, username: String): Boolean {
        val buscado = username.trim()
        if (buscado.isEmpty() || personalAsignado.isBlank()) return false
        return personalAsignado
            .split(",")
            .map { it.substringBefore("(").trim() }
            .any { it.equals(buscado, ignoreCase = true) }
    }
}
