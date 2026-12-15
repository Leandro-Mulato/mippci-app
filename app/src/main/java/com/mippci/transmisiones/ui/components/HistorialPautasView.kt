package com.mippci.transmisiones.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mippci.transmisiones.data.PautaEntity
import com.mippci.transmisiones.data.ReporteFallaEntity
import com.mippci.transmisiones.data.StatusLogEntity
import com.mippci.transmisiones.ui.theme.*
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Vista compartida de Historial de Pautas disponible tanto para administradores/coordinadores
 * como para usuarios regulares (técnicos de campo).
 *
 * Funcionalidades:
 * - Buscador por título, ubicación o personal asignado.
 * - Filtros rápidos por estado (Todas, Programada, En Tránsito, Enlace Estable, En Vivo, Finalizada, Falla, Eliminadas).
 * - Tarjetas desplegables con la línea de tiempo completa de cambios de estado (`status_logs`)
 *   y las incidencias técnicas (`reportes_falla`) asociadas a cada pauta.
 */
@Composable
fun HistorialPautasView(
    pautasHistorial: List<PautaEntity>,
    statusLogs: List<StatusLogEntity>,
    reportesFalla: List<ReporteFallaEntity>,
    onAbrirPauta: ((String) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    var busqueda by remember { mutableStateOf("") }
    var filtroEstado by remember { mutableStateOf("Todas") }
    var pautaExpandidaId by remember { mutableStateOf<String?>(null) }

    val filtros = listOf(
        "Todas",
        "Programada",
        "En Tránsito",
        "Enlace Estable",
        "En Vivo",
        "Cifrado (M5)",
        "Finalizada",
        "Falla",
        "Eliminadas"
    )

    // Agrupación previa por pautaId para renderizado instantáneo sin recorridos repetidos
    val logsPorPauta = remember(statusLogs) { statusLogs.groupBy { it.pautaId } }
    val reportesPorPauta = remember(reportesFalla) { reportesFalla.groupBy { it.pautaId } }

    // Aplica filtro de texto y filtro por estado / eliminación lógica
    val pautasFiltradas = remember(pautasHistorial, busqueda, filtroEstado) {
        pautasHistorial.filter { pauta ->
            val coincideEstado = when (filtroEstado) {
                "Todas" -> true
                "Eliminadas" -> pauta.eliminado
                else -> !pauta.eliminado && pauta.estado.equals(filtroEstado, ignoreCase = true)
            }
            val q = busqueda.trim()
            val coincideTexto = q.isBlank() ||
                pauta.titulo.contains(q, ignoreCase = true) ||
                pauta.ubicacion.contains(q, ignoreCase = true) ||
                pauta.personalAsignado.contains(q, ignoreCase = true) ||
                pauta.fecha.contains(q, ignoreCase = true)
            coincideEstado && coincideTexto
        }
    }

    Column(
        modifier = modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Buscador de pautas históricas
        OutlinedTextField(
            value = busqueda,
            onValueChange = { busqueda = it },
            placeholder = { Text("Buscar por título, lugar, fecha o personal...", fontSize = 12.sp, color = TextMuted) },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = MippciLightBlue) },
            trailingIcon = {
                if (busqueda.isNotEmpty()) {
                    IconButton(onClick = { busqueda = "" }) {
                        Icon(Icons.Default.Close, contentDescription = "Limpiar", tint = TextMuted)
                    }
                }
            },
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = MippciLightBlue,
                unfocusedBorderColor = SlateSurfaceVariant,
                focusedTextColor = TextLight,
                unfocusedTextColor = TextLight
            ),
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        // Barra horizontal de filtros por estado
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            filtros.forEach { filtro ->
                val activo = filtroEstado == filtro
                SuggestionChip(
                    onClick = { filtroEstado = filtro },
                    label = { Text(filtro, fontSize = 11.sp) },
                    colors = SuggestionChipDefaults.suggestionChipColors(
                        containerColor = if (activo) MippciAmber.copy(alpha = 0.22f) else SlateSurfaceVariant,
                        labelColor = if (activo) MippciAmber else TextLight
                    ),
                    border = BorderStroke(1.dp, if (activo) MippciAmber else Color.Transparent)
                )
            }
        }

        // Contador de resultados encontrados
        Text(
            text = "REGISTRO HISTÓRICO DE PAUTAS (${pautasFiltradas.size} de ${pautasHistorial.size})",
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold, letterSpacing = 1.sp),
            color = TextMuted
        )

        if (pautasFiltradas.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Default.History, contentDescription = null, tint = TextMuted, modifier = Modifier.size(48.dp))
                    Text("No se encontraron pautas con ese filtro.", color = TextMuted, style = MaterialTheme.typography.bodyMedium)
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(pautasFiltradas, key = { it.id }) { pauta ->
                    val expandida = pautaExpandidaId == pauta.id
                    val logsPauta = logsPorPauta[pauta.id].orEmpty()
                    val fallasPauta = reportesPorPauta[pauta.id].orEmpty()
                    val etiquetaEstado = if (pauta.eliminado) "ELIMINADA" else pauta.estado.uppercase()
                    val colorEstado = when {
                        pauta.eliminado -> TextMuted
                        pauta.estado == "En Vivo" -> MippciRed
                        pauta.estado == "Enlace Estable" || pauta.estado == "Cifrado (M5)" -> StatusGreen
                        pauta.estado == "Finalizada" -> MippciLightBlue
                        pauta.estado == "En Tránsito" -> MippciAmber
                        pauta.estado == "Falla" -> StatusRed
                        else -> SlateSurfaceVariant
                    }

                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                pautaExpandidaId = if (expandida) null else pauta.id
                            },
                        colors = CardDefaults.cardColors(containerColor = SlateSurface),
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(
                            width = 1.dp,
                            color = if (expandida) MippciAmber.copy(alpha = 0.7f) else SlateSurfaceVariant
                        )
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            // Cabecera: estado + fecha/hora + indicador de despliegue
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(color = colorEstado, shape = RoundedCornerShape(6.dp)) {
                                    Text(
                                        text = etiquetaEstado,
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontWeight = FontWeight.Black,
                                            letterSpacing = 0.8.sp
                                        ),
                                        color = Color.White,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }

                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = "${pauta.fecha} • ${pauta.hora}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = TextMuted
                                    )
                                    Icon(
                                        imageVector = if (expandida) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                        contentDescription = if (expandida) "Contraer" else "Expandir",
                                        tint = MippciAmber,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }

                            // Título y resumen compacto
                            Text(
                                text = pauta.titulo,
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = if (pauta.eliminado) TextMuted else TextLight,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )

                            Text(
                                text = "📍 ${pauta.ubicacion}",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )

                            // Chips resumen de movimientos e incidencias
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "🕒 ${logsPauta.size} mov.  •  ⚠️ ${fallasPauta.size} incid.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (fallasPauta.isNotEmpty()) MippciAmber else TextMuted
                                )
                                Text(
                                    text = if (expandida) "Tocar para ocultar" else "Ver detalle",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = MippciLightBlue
                                )
                            }

                            // Contenido expandido: datos completos, línea de tiempo e incidencias
                            if (expandida) {
                                HorizontalDivider(color = SlateSurfaceVariant)

                                Text(
                                    text = "👥 Personal: ${pauta.personalAsignado.ifBlank { "Sin asignar" }}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextLight
                                )
                                Text(
                                    text = "📡 Satélite: ${pauta.sateliteNombre} (${pauta.sateliteFrecuencia} • ${pauta.satelitePolarizacion})",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MippciAmber
                                )

                                // Incidencias registradas en esta pauta
                                if (fallasPauta.isNotEmpty()) {
                                    Text(
                                        text = "INCIDENCIAS DE ESTA PAUTA (${fallasPauta.size})",
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                        color = StatusRed
                                    )
                                    fallasPauta.forEach { falla ->
                                        val fechaHora = SimpleDateFormat("dd/MM HH:mm", Locale.getDefault()).format(Date(falla.timestamp))
                                        Surface(
                                            color = StatusRed.copy(alpha = 0.12f),
                                            shape = RoundedCornerShape(8.dp),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Column(modifier = Modifier.padding(8.dp)) {
                                                Text("⚠️ ${falla.comentario}", style = MaterialTheme.typography.bodySmall, color = MippciAmber)
                                                Text("$fechaHora • ${falla.usuario}", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                                            }
                                        }
                                    }
                                }

                                // Línea de tiempo cronológica de cambios de estado
                                Text(
                                    text = "LÍNEA DE TIEMPO (${logsPauta.size})",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = StatusGreenLight
                                )
                                if (logsPauta.isEmpty()) {
                                    Text("Sin cambios de estado registrados.", style = MaterialTheme.typography.bodySmall, color = TextMuted)
                                } else {
                                    logsPauta.forEach { log ->
                                        val fechaHora = SimpleDateFormat("dd/MM HH:mm:ss", Locale.getDefault()).format(Date(log.timestamp))
                                        Surface(
                                            color = SlateSurfaceVariant.copy(alpha = 0.45f),
                                            shape = RoundedCornerShape(8.dp),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Column(modifier = Modifier.padding(8.dp)) {
                                                Text(
                                                    text = "${log.estadoAnterior} ➔ ${log.estadoNuevo}",
                                                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                                                    color = TextLight
                                                )
                                                Text("$fechaHora • ${log.usuario}", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                                            }
                                        }
                                    }
                                }

                                // Botón opcional para abrir la ficha técnica si la pauta sigue activa
                                if (!pauta.eliminado && onAbrirPauta != null) {
                                    OutlinedButton(
                                        onClick = { onAbrirPauta(pauta.id) },
                                        border = BorderStroke(1.dp, MippciLightBlue),
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier.fillMaxWidth().height(38.dp)
                                    ) {
                                        Text("ABRIR FICHA DE TRANSMISIÓN", color = MippciLightBlue, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
