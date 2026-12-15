package com.mippci.transmisiones.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.mippci.transmisiones.data.PautaEntity
import com.mippci.transmisiones.ui.theme.*

/**
 * Diálogo modal reutilizable para reportar incidencias técnicas o fallas desde cualquier usuario.
 *
 * Permite:
 * - Elegir la pauta afectada (o usar automáticamente la pauta desde la cual se abrió).
 * - Seleccionar una categoría rápida de incidencia (Energía, Audio, Video, Satélite, Logística).
 * - Describir el problema en detalle para guardarlo en Room y sincronizarlo de inmediato con Supabase.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DialogoReportarIncidencia(
    pautasDisponibles: List<PautaEntity>,
    pautaPreseleccionada: PautaEntity? = null,
    onDismiss: () -> Unit,
    onEnviarIncidencia: (pautaId: String, comentarioCompleto: String) -> Unit
) {
    val categorias = listOf(
        "Audio / Micrófono",
        "Cámara / Video",
        "Antena / Satélite",
        "Batería / Energía",
        "Cables / Enlace",
        "Transporte / Logística",
        "Otra falla"
    )

    var pautaSeleccionada by remember(pautaPreseleccionada, pautasDisponibles) {
        mutableStateOf(pautaPreseleccionada ?: pautasDisponibles.firstOrNull())
    }
    var menuPautaAbierto by remember { mutableStateOf(false) }
    var categoriaActiva by remember { mutableStateOf(categorias.first()) }
    var descripcion by remember { mutableStateOf("") }

    Dialog(onDismissRequest = onDismiss) {
        Card(
            modifier = Modifier.fillMaxWidth(0.96f),
            colors = CardDefaults.cardColors(containerColor = SlateSurface),
            shape = RoundedCornerShape(24.dp),
            border = BorderStroke(1.dp, StatusRed.copy(alpha = 0.6f))
        ) {
            Column(
                modifier = Modifier
                    .padding(22.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Default.Warning, contentDescription = null, tint = StatusRed)
                        Text(
                            text = "REPORTAR INCIDENCIA",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = StatusRed
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "Cerrar", tint = TextMuted)
                    }
                }

                Text(
                    text = "El reporte se sincronizará al instante con la coordinación central y cambiará el estado de la pauta a FALLA.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextMuted
                )

                // Selector de pauta si hay más de una disponible y no se fijó una sola
                if (pautaPreseleccionada == null && pautasDisponibles.isNotEmpty()) {
                    ExposedDropdownMenuBox(
                        expanded = menuPautaAbierto,
                        onExpandedChange = { menuPautaAbierto = !menuPautaAbierto },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        OutlinedTextField(
                            value = pautaSeleccionada?.titulo ?: "Seleccione una pauta",
                            onValueChange = {},
                            readOnly = true,
                            label = { Text("Pauta afectada") },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = menuPautaAbierto) },
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = StatusRed,
                                unfocusedBorderColor = SlateSurfaceVariant,
                                focusedTextColor = TextLight,
                                unfocusedTextColor = TextLight
                            ),
                            modifier = Modifier.fillMaxWidth().menuAnchor()
                        )
                        ExposedDropdownMenu(
                            expanded = menuPautaAbierto,
                            onDismissRequest = { menuPautaAbierto = false },
                            modifier = Modifier
                                .background(SlateSurface)
                                .border(1.dp, SlateSurfaceVariant, RoundedCornerShape(8.dp))
                        ) {
                            pautasDisponibles.forEach { p ->
                                DropdownMenuItem(
                                    text = { Text(p.titulo, color = TextLight) },
                                    onClick = {
                                        pautaSeleccionada = p
                                        menuPautaAbierto = false
                                    }
                                )
                            }
                        }
                    }
                } else if (pautaSeleccionada != null) {
                    Surface(
                        color = SlateSurfaceVariant.copy(alpha = 0.6f),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(10.dp)) {
                            Text("PAUTA AFECTADA", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                            Text(
                                text = pautaSeleccionada!!.titulo,
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                                color = TextLight
                            )
                        }
                    }
                }

                // Selector rápido de tipo de falla
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "TIPO DE INCIDENCIA",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = MippciAmber
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        categorias.forEach { cat ->
                            val seleccionada = categoriaActiva == cat
                            SuggestionChip(
                                onClick = { categoriaActiva = cat },
                                label = { Text(cat, fontSize = 11.sp) },
                                colors = SuggestionChipDefaults.suggestionChipColors(
                                    containerColor = if (seleccionada) StatusRed.copy(alpha = 0.25f) else SlateSurfaceVariant,
                                    labelColor = if (seleccionada) TextLight else TextMuted
                                ),
                                border = BorderStroke(1.dp, if (seleccionada) StatusRed else Color.Transparent)
                            )
                        }
                    }
                }

                // Campo de detalle de la falla o insumo faltante
                OutlinedTextField(
                    value = descripcion,
                    onValueChange = { descripcion = it },
                    label = { Text("Descripción de la incidencia") },
                    placeholder = { Text("Ej. Micrófono sin batería, cable XLR dañado, sin señal...", fontSize = 12.sp) },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = StatusRed,
                        unfocusedBorderColor = SlateSurfaceVariant,
                        focusedTextColor = TextLight,
                        unfocusedTextColor = TextLight
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(110.dp)
                        .testTag("hardware_report_comment")
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(onClick = onDismiss) {
                        Text("CANCELAR", color = TextMuted)
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = {
                            val pauta = pautaSeleccionada
                            if (pauta != null && descripcion.isNotBlank()) {
                                val textoFinal = "[$categoriaActiva] ${descripcion.trim()}"
                                onEnviarIncidencia(pauta.id, textoFinal)
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = StatusRed),
                        enabled = pautaSeleccionada != null && descripcion.isNotBlank(),
                        modifier = Modifier.testTag("confirm_failure_button")
                    ) {
                        Text("ENVIAR REPORTE", color = Color.White, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}
