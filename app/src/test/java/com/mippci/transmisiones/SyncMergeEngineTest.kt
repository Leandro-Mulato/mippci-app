package com.mippci.transmisiones

import com.mippci.transmisiones.data.*
import org.junit.Assert.*
import org.junit.Test

/**
 * Pruebas unitarias locales para el motor de sincronización y utilidades de MIPPCI.
 * Verifican que dos dispositivos puedan fusionar cambios, borrados lógicos e historiales sin conflictos.
 */
class SyncMergeEngineTest {

    @Test
    fun fusionarPorTimestamp_priorizaModificacionMasRecienteYPropagaBorrados() {
        val local = listOf(
            PautaEntity(
                id = "pauta-1",
                titulo = "Versión vieja local",
                fecha = "2026-07-20",
                hora = "09:00",
                ubicacion = "Miraflores",
                personalAsignado = "Nelson",
                sateliteNombre = "Venesat-1",
                sateliteFrecuencia = "3840 MHz",
                satelitePolarizacion = "H",
                estado = "Programada",
                actualizadoEn = 1000L,
                eliminado = false
            ),
            PautaEntity(
                id = "pauta-2",
                titulo = "Creada offline en teléfono A",
                fecha = "2026-07-21",
                hora = "11:00",
                ubicacion = "Plaza Bolívar",
                personalAsignado = "Maite",
                sateliteNombre = "Venesat-1",
                sateliteFrecuencia = "3920 MHz",
                satelitePolarizacion = "V",
                estado = "En Tránsito",
                actualizadoEn = 3000L,
                eliminado = false
            )
        )

        val remoto = listOf(
            PautaEntity(
                id = "pauta-1",
                titulo = "Eliminada desde teléfono B",
                fecha = "2026-07-20",
                hora = "09:00",
                ubicacion = "Miraflores",
                personalAsignado = "Nelson",
                sateliteNombre = "Venesat-1",
                sateliteFrecuencia = "3840 MHz",
                satelitePolarizacion = "H",
                estado = "Programada",
                actualizadoEn = 2500L,
                eliminado = true
            ),
            PautaEntity(
                id = "pauta-3",
                titulo = "Creada en teléfono B",
                fecha = "2026-07-22",
                hora = "15:00",
                ubicacion = "VTV",
                personalAsignado = "Wilman",
                sateliteNombre = "Intelsat 34",
                sateliteFrecuencia = "11650 MHz",
                satelitePolarizacion = "V",
                estado = "En Vivo",
                actualizadoEn = 4000L,
                eliminado = false
            )
        )

        val plan = SyncMergeEngine.fusionarPorTimestamp(
            locales = local,
            remotos = remoto,
            obtenerClave = { it.id },
            obtenerTimestamp = { it.actualizadoEn }
        )

        // Debe descargar pauta-1 (borrado más reciente) y pauta-3 (nueva desde teléfono B)
        assertEquals(setOf("pauta-1", "pauta-3"), plan.paraGuardarEnLocal.map { it.id }.toSet())
        assertTrue(plan.paraGuardarEnLocal.first { it.id == "pauta-1" }.eliminado)

        // Debe subir únicamente pauta-2 (creada offline en teléfono A)
        assertEquals(listOf("pauta-2"), plan.paraSubirANube.map { it.id })
    }

    @Test
    fun fusionarInmutables_noDuplicaRegistrosDeAuditoria() {
        val logCompartido = StatusLogEntity(
            id = "log-1",
            pautaId = "pauta-1",
            pautaTitulo = "Pauta",
            estadoAnterior = "Programada",
            estadoNuevo = "En Vivo",
            timestamp = 1000L,
            usuario = "Nelson"
        )
        val logSoloLocal = logCompartido.copy(id = "log-2")
        val logSoloRemoto = logCompartido.copy(id = "log-3")

        val plan = SyncMergeEngine.fusionarInmutables(
            locales = listOf(logCompartido, logSoloLocal),
            remotos = listOf(logCompartido, logSoloRemoto),
            obtenerClave = { it.id }
        )

        assertEquals(listOf("log-3"), plan.paraGuardarEnLocal.map { it.id })
        assertEquals(listOf("log-2"), plan.paraSubirANube.map { it.id })
    }

    @Test
    fun formatearNumeroWhatsApp_normalizaTelefonosVenezolanos() {
        assertEquals("584121234567", MippciConstants.formatearNumeroWhatsApp("0412-1234567"))
        assertEquals("584149998877", MippciConstants.formatearNumeroWhatsApp("+58 414 999 88 77"))
        assertEquals("584241112233", MippciConstants.formatearNumeroWhatsApp("4241112233"))
    }

    @Test
    fun serializacionDeRuta_conservaTodosLosPuntos() {
        val puntos = listOf("Plaza Bolívar", "Av. Urdaneta", "Miraflores")
        val texto = MippciConstants.serializarPuntosRuta(puntos)
        assertEquals(puntos, MippciConstants.deserializarPuntosRuta(texto))
    }

    @Test
    fun credencialesSupabase_rechazaPlaceholdersYValidaFormatoReal() {
        val placeholder = SupabaseCredentials(
            url = "https://TU-PROYECTO.supabase.co",
            anonKey = "TU_CLAVE_ANON_PUBLICA_DE_SUPABASE"
        )
        val valida = SupabaseCredentials(
            url = "https://miproyecto123.supabase.co/",
            anonKey = "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.clavevalida12345"
        )
        assertFalse(placeholder.esValida)
        assertTrue(valida.esValida)
        assertEquals("https://miproyecto123.supabase.co", valida.urlLimpia)
    }

    @Test
    fun estaUsuarioPautado_detectaCoincidenciaExactaConRolSinFalsosPositivos() {
        val personal = "Leandro Mulato (Asistente de audio), Nelson Vite (Coordinador)"
        assertTrue(MippciConstants.estaUsuarioPautado(personal, "Leandro Mulato"))
        assertTrue(MippciConstants.estaUsuarioPautado(personal, "nelson vite"))
        assertFalse(MippciConstants.estaUsuarioPautado(personal, "Leandro"))
        assertFalse(MippciConstants.estaUsuarioPautado(personal, "Alvaro Perez"))
    }
}
