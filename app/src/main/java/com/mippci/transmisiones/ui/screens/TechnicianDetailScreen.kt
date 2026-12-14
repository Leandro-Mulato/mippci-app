package com.mippci.transmisiones.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.mippci.transmisiones.ui.theme.*
import com.mippci.transmisiones.ui.viewmodel.MippciViewModel
import kotlinx.coroutines.delay

/**
 * Pantalla de detalle operativo de una pauta para el técnico en campo.
 *
 * Permite:
 * - Consultar ubicación, fecha/hora, cuadrilla asignada y parámetros satelitales (incluso offline).
 * - Visualizar el avance de los 5 Módulos de Seguridad y ejecutar el cifrado Módulo 5.
 * - Cambiar el estado en un toque ("En Tránsito", "Enlace Estable", "En Vivo", "Falla").
 * - Reportar fallas técnicas de hardware y marcar el checklist de equipos cargados,
 *   sincronizando cada cambio inmediatamente con Supabase.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TechnicianDetailScreen(
    pautaId: String,
    viewModel: MippciViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val pautas by viewModel.pautas.collectAsState()
    val checklistItems by viewModel.selectedPautaChecklist.collectAsState()

    // Obtiene la pauta activa a partir de su UUID
    val pauta = pautas.find { it.id == pautaId }

    // Estados locales de los modales de reporte de falla y protocolo Módulo 5
    var mostrarDialogoFalla by remember { mutableStateOf(false) }
    var cifrandoM5 by remember { mutableStateOf(false) }
    var progresoCifrado by remember { mutableStateOf(0f) }
    var textoEtapaCifrado by remember { mutableStateOf("") }

    // Secuencia guiada de activación de cifrado Módulo 5 (AES-256)
    LaunchedEffect(cifrandoM5) {
        if (cifrandoM5 && pauta != null) {
            progresoCifrado = 0.15f
            textoEtapaCifrado = "Estableciendo canal seguro..."
            delay(500)
            progresoCifrado = 0.45f
            textoEtapaCifrado = "Generando llaves simétricas AES-256..."
            delay(500)
            progresoCifrado = 0.75f
            textoEtapaCifrado = "Sincronizando modulación satelital..."
            delay(500)
            progresoCifrado = 1.0f
            textoEtapaCifrado = "¡CIFRADO MÓDULO 5 COMPLETADO! 🔒"
            delay(600)
            viewModel.actualizarEstadoPauta(pauta.id, "Cifrado (M5)")
            cifrandoM5 = false
        }
    }

    // Registra la pauta seleccionada en el ViewModel para cargar su checklist reactivo
    LaunchedEffect(pautaId) {
        viewModel.seleccionarPauta(pautaId)
    }

    if (pauta == null) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Pauta no encontrada o eliminada", color = TextLight)
                Button(onClick = onBack, colors = ButtonDefaults.buttonColors(containerColor = MippciAmber)) {
                    Text("REGRESAR", color = Color.Black, fontWeight = FontWeight.Bold)
                }
            }
        }
        return
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "Ficha de Transmisión",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("back_button")) {
                        Icon(Icons.Default.ArrowBack, contentDescription = "Regresar")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = SlateSurface,
                    titleContentColor = TextLight,
                    navigationIconContentColor = TextLight
                )
            )
        },
        containerColor = SlateBackground,
        modifier = modifier
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // =================================================================
            // TARJETA 1: ENCABEZADO Y DATOS GENERALES DE LA PAUTA
            // =================================================================
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = SlateSurface)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                color = when (pauta.estado) {
                                    "En Vivo" -> MippciRed
                                    "Enlace Estable", "Cifrado (M5)" -> StatusGreen
                                    "En Tránsito" -> MippciLightBlue
                                    "Falla" -> StatusRed
                                    else -> SlateSurfaceVariant
                                },
                                shape = RoundedCornerShape(6.dp)
                            ) {
                                Text(
                                    text = pauta.estado.uppercase(),
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = FontWeight.Black,
                                        letterSpacing = 1.sp
                                    ),
                                    color = Color.White,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }

                            Text(
                                text = "REF: #${pauta.id.take(8).uppercase()}",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextMuted
                            )
                        }

                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = pauta.titulo,
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Black),
                            color = TextLight
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        HorizontalDivider(color = SlateSurfaceVariant)
                        Spacer(modifier = Modifier.height(8.dp))

                        CampoDetalleTecnico(Icons.Default.Place, "Ubicación", pauta.ubicacion)
                        CampoDetalleTecnico(Icons.Default.CalendarToday, "Fecha / Hora", "${pauta.fecha} a las ${pauta.hora}")
                        CampoDetalleTecnico(Icons.Default.Person, "Cuadrilla Técnica", pauta.personalAsignado.ifBlank { "Por asignar" })
                    }
                }
            }

            // =================================================================
            // TARJETA 2: PROGRESO VISUAL DE LOS 5 MÓDULOS DE SEGURIDAD
            // =================================================================
            item {
                val m2Activo = checklistItems.any { it.estaCargado }
                val m3Activo = pauta.estado in listOf("En Tránsito", "Enlace Estable", "En Vivo", "Cifrado (M5)")
                val m4Activo = pauta.estado in listOf("Enlace Estable", "En Vivo", "Cifrado (M5)")
                val m5Activo = pauta.estado == "Cifrado (M5)"

                RastreadorModulosSeguridad(
                    m1 = true,
                    m2 = m2Activo,
                    m3 = m3Activo,
                    m4 = m4Activo,
                    m5 = m5Activo
                )
            }

            // =================================================================
            // TARJETA 3: CONTROL INTERACTIVO DEL MÓDULO 5 (CIFRADO AES-256)
            // =================================================================
            item {
                val estaCifrada = pauta.estado == "Cifrado (M5)"
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(
                        containerColor = if (estaCifrada) Color(0xFF0F2D1A) else SlateSurface
                    ),
                    border = BorderStroke(1.5.dp, if (estaCifrada) StatusGreen else SlateSurfaceVariant)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "MÓDULO 5: ENCRIPTACIÓN CRIPTOGRÁFICA (VENEZUELA-LINK)",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 1.sp
                            ),
                            color = if (estaCifrada) StatusGreenLight else MippciAmber
                        )
                        HorizontalDivider(color = if (estaCifrada) StatusGreen.copy(alpha = 0.3f) else SlateSurfaceVariant)

                        if (estaCifrada) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Default.VerifiedUser, contentDescription = null, tint = StatusGreenLight, modifier = Modifier.size(32.dp))
                                Column {
                                    Text("ENLACE TOTALMENTE SEGURO", style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold), color = TextLight)
                                    Text("Cifrado simétrico AES-256 activo y sincronizado con control central.", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                                }
                            }
                        } else {
                            val listoParaM5 = pauta.estado in listOf("Enlace Estable", "En Vivo")
                            Text(
                                text = if (listoParaM5) {
                                    "La antena satelital está apuntada. Presione el botón para activar el cifrado Módulo 5."
                                } else {
                                    "Complete primero el Módulo 4 (Apuntado OK o En Vivo) para habilitar el cifrado Módulo 5."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = TextMuted
                            )
                            Button(
                                onClick = { cifrandoM5 = true },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MippciAmber,
                                    disabledContainerColor = SlateSurfaceVariant
                                ),
                                enabled = listoParaM5,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("activate_m5_button")
                            ) {
                                Icon(Icons.Default.Lock, contentDescription = null, tint = if (listoParaM5) Color.Black else TextMuted)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "ACTIVAR SEGURIDAD MÓDULO 5",
                                    color = if (listoParaM5) Color.Black else TextMuted,
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold)
                                )
                            }
                        }
                    }
                }
            }

            // =================================================================
            // TARJETA 4: BOTONES DE CAMBIO RÁPIDO DE ESTADO (1-TAP)
            // =================================================================
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = SlateSurface),
                    border = BorderStroke(1.dp, SlateSurfaceVariant)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = "BOTONES DE ESTADO RÁPIDO (SINCRONIZACIÓN INMEDIATA)",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold, letterSpacing = 1.sp),
                            color = MippciLightBlue
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            BotonEstadoRapido(
                                etiqueta = "EN CAMINO",
                                icono = Icons.Default.DirectionsCar,
                                activo = pauta.estado == "En Tránsito",
                                colorActivo = MippciLightBlue,
                                onClick = { viewModel.actualizarEstadoPauta(pauta.id, "En Tránsito") },
                                modifier = Modifier.weight(1f).testTag("status_transito_button")
                            )
                            BotonEstadoRapido(
                                etiqueta = "APUNTADO OK",
                                icono = Icons.Default.SettingsInputAntenna,
                                activo = pauta.estado == "Enlace Estable",
                                colorActivo = StatusGreen,
                                onClick = { viewModel.actualizarEstadoPauta(pauta.id, "Enlace Estable") },
                                modifier = Modifier.weight(1.1f).testTag("status_enlace_button")
                            )
                            BotonEstadoRapido(
                                etiqueta = "EN VIVO",
                                icono = Icons.Default.PlayCircleFilled,
                                activo = pauta.estado == "En Vivo",
                                colorActivo = MippciRed,
                                onClick = { viewModel.actualizarEstadoPauta(pauta.id, "En Vivo") },
                                modifier = Modifier.weight(1f).testTag("status_envivo_button")
                            )
                            BotonEstadoRapido(
                                etiqueta = "FALLA",
                                icono = Icons.Default.Warning,
                                activo = pauta.estado == "Falla",
                                colorActivo = StatusRed,
                                onClick = { mostrarDialogoFalla = true },
                                modifier = Modifier.weight(0.9f).testTag("status_falla_button")
                            )
                        }
                    }
                }
            }

            // =================================================================
            // TARJETA 5: PARÁMETROS SATELITALES (DISPONIBLES SIN INTERNET)
            // =================================================================
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = SlateSurface)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "PARÁMETROS SATELITALES",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold, letterSpacing = 1.sp),
                                color = MippciLightBlue
                            )
                            Icon(Icons.Default.CloudDone, contentDescription = null, tint = StatusGreenLight, modifier = Modifier.size(16.dp))
                        }
                        HorizontalDivider(color = SlateSurfaceVariant)
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            ParametroSatelital("Satélite", pauta.sateliteNombre, Modifier.weight(1f))
                            ParametroSatelital("Frecuencia", pauta.sateliteFrecuencia, Modifier.weight(1f))
                            ParametroSatelital("Polarización", pauta.satelitePolarizacion, Modifier.weight(1f))
                        }
                    }
                }
            }

            // =================================================================
            // SECCIÓN 6: CHECKLIST DE EQUIPOS EN VEHÍCULO (SINCRONIZADO)
            // =================================================================
            item {
                Text(
                    text = "CHECKLIST DE EQUIPOS EN VEHÍCULO",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold, letterSpacing = 1.sp),
                    color = MippciLightBlue,
                    modifier = Modifier.padding(top = 8.dp)
                )
            }

            if (checklistItems.isEmpty()) {
                item {
                    Text("No hay equipos registrados para esta pauta.", color = TextMuted, style = MaterialTheme.typography.bodySmall)
                }
            } else {
                items(checklistItems, key = { it.id }) { item ->
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { viewModel.actualizarEstadoChecklistItem(item.id, !item.estaCargado) }
                            .testTag("checklist_item_${item.id}"),
                        colors = CardDefaults.cardColors(containerColor = SlateSurface)
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Checkbox(
                                checked = item.estaCargado,
                                onCheckedChange = { viewModel.actualizarEstadoChecklistItem(item.id, it) },
                                colors = CheckboxDefaults.colors(
                                    checkedColor = MippciAmber,
                                    uncheckedColor = TextMuted,
                                    checkmarkColor = Color.Black
                                )
                            )
                            Text(
                                text = item.nombreItem,
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    fontWeight = if (item.estaCargado) FontWeight.Normal else FontWeight.Medium
                                ),
                                color = if (item.estaCargado) TextMuted else TextLight,
                                modifier = Modifier.weight(1f)
                            )
                            Icon(
                                imageVector = if (item.estaCargado) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked,
                                contentDescription = if (item.estaCargado) "Cargado" else "Pendiente",
                                tint = if (item.estaCargado) StatusGreenLight else TextMuted,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
        }
    }

    // Modal para registrar incidencia técnica de hardware
    if (mostrarDialogoFalla) {
        DialogoReporteFalla(
            onDismiss = { mostrarDialogoFalla = false },
            onConfirm = { comentario ->
                viewModel.reportarFalla(pauta.id, comentario)
                mostrarDialogoFalla = false
            }
        )
    }

    // Modal de progreso mientras se ejecuta el protocolo de cifrado Módulo 5
    if (cifrandoM5) {
        Dialog(onDismissRequest = {}) {
            Card(
                colors = CardDefaults.cardColors(containerColor = SlateSurface),
                shape = RoundedCornerShape(24.dp),
                border = BorderStroke(1.5.dp, MippciAmber),
                modifier = Modifier.fillMaxWidth(0.9f)
            ) {
                Column(
                    modifier = Modifier.padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    CircularProgressIndicator(
                        progress = { progresoCifrado },
                        color = MippciAmber,
                        trackColor = SlateSurfaceVariant,
                        modifier = Modifier.size(60.dp)
                    )
                    Text(
                        text = "CIFRANDO EN CURSO (M5)",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = MippciAmber
                    )
                    Text(
                        text = textoEtapaCifrado,
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextLight,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.height(48.dp)
                    )
                    LinearProgressIndicator(
                        progress = { progresoCifrado },
                        color = MippciAmber,
                        trackColor = SlateSurfaceVariant,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(3.dp))
                    )
                }
            }
        }
    }
}

/** Botón compacto de cambio rápido de estado operativo. */
@Composable
private fun BotonEstadoRapido(
    etiqueta: String,
    icono: ImageVector,
    activo: Boolean,
    colorActivo: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Button(
        onClick = onClick,
        colors = ButtonDefaults.buttonColors(
            containerColor = if (activo) colorActivo else SlateSurfaceVariant
        ),
        shape = RoundedCornerShape(12.dp),
        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp),
        modifier = modifier.height(56.dp)
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(
                imageVector = icono,
                contentDescription = etiqueta,
                tint = if (activo) Color.White else TextMuted,
                modifier = Modifier.size(20.dp)
            )
            Text(
                text = etiqueta,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold, fontSize = 8.sp),
                color = if (activo) Color.White else TextLight
            )
        }
    }
}

/** Fila informativa con icono, etiqueta y valor para la cabecera de la pauta. */
@Composable
private fun CampoDetalleTecnico(icon: ImageVector, etiqueta: String, valor: String) {
    Row(
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.padding(vertical = 4.dp)
    ) {
        Icon(icon, contentDescription = null, tint = MippciAmber, modifier = Modifier.size(16.dp).padding(top = 2.dp))
        Column {
            Text(etiqueta, style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold), color = TextMuted)
            Text(valor, style = MaterialTheme.typography.bodyMedium, color = TextLight)
        }
    }
}

/** Columna individual para mostrar un parámetro satelital (Satélite, Frecuencia o Polarización). */
@Composable
private fun ParametroSatelital(etiqueta: String, valor: String, modifier: Modifier = Modifier) {
    Column(modifier = modifier, horizontalAlignment = Alignment.Start) {
        Text(text = etiqueta.uppercase(), style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp), color = TextMuted)
        Text(text = valor.ifBlank { "-" }, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold), color = MippciAmber)
    }
}

/** Diálogo modal para redactar y enviar un reporte de falla técnica a coordinación. */
@Composable
private fun DialogoReporteFalla(
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var comentario by remember { mutableStateOf("") }

    Dialog(onDismissRequest = onDismiss) {
        Card(
            modifier = Modifier.fillMaxWidth(0.95f),
            colors = CardDefaults.cardColors(containerColor = SlateSurface),
            shape = RoundedCornerShape(24.dp)
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Text(
                    text = "REPORTE DE INCIDENCIA TÉCNICA",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = StatusRed
                )
                Text(
                    text = "Describa la falla de equipo o insumo faltante. El reporte se sincronizará de inmediato con la coordinación central.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextMuted
                )
                OutlinedTextField(
                    value = comentario,
                    onValueChange = { comentario = it },
                    placeholder = { Text("Ej. Falta batería de cámara 2, cable coaxial dañado...", fontSize = 12.sp) },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = StatusRed,
                        unfocusedBorderColor = SlateSurfaceVariant,
                        focusedTextColor = TextLight,
                        unfocusedTextColor = TextLight
                    ),
                    modifier = Modifier.fillMaxWidth().height(100.dp).testTag("hardware_report_comment")
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onDismiss) {
                        Text("CANCELAR", color = TextMuted)
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = { if (comentario.isNotBlank()) onConfirm(comentario.trim()) },
                        colors = ButtonDefaults.buttonColors(containerColor = StatusRed),
                        enabled = comentario.isNotBlank(),
                        modifier = Modifier.testTag("confirm_failure_button")
                    ) {
                        Text("ENVIAR REPORTE", color = Color.White, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

/** Barra de progreso visual de los 5 Módulos de Seguridad de la transmisión. */
@Composable
private fun RastreadorModulosSeguridad(
    m1: Boolean,
    m2: Boolean,
    m3: Boolean,
    m4: Boolean,
    m5: Boolean
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = SlateSurface),
        border = BorderStroke(1.dp, SlateSurfaceVariant)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "PROTOCOLO DE ENLACE SEGURO (5 MÓDULOS)",
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold, letterSpacing = 1.sp),
                color = MippciLightBlue
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                PasoSeguridad("M1", "Acceso", m1)
                ConectorPaso(m2)
                PasoSeguridad("M2", "Carga", m2)
                ConectorPaso(m3)
                PasoSeguridad("M3", "Ruta", m3)
                ConectorPaso(m4)
                PasoSeguridad("M4", "Satélite", m4)
                ConectorPaso(m5)
                PasoSeguridad("M5", "Cifrado", m5, esCritico = true)
            }
        }
    }
}

/** Círculo individual de un módulo de seguridad (M1 a M5). */
@Composable
private fun PasoSeguridad(numero: String, etiqueta: String, completado: Boolean, esCritico: Boolean = false) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(34.dp)
                .clip(CircleShape)
                .background(
                    if (completado) {
                        if (esCritico) MippciAmber else StatusGreen
                    } else SlateSurfaceVariant
                )
                .border(1.5.dp, if (completado) Color.Transparent else TextMuted, CircleShape)
        ) {
            if (completado) {
                Icon(
                    imageVector = if (esCritico) Icons.Default.Lock else Icons.Default.Check,
                    contentDescription = null,
                    tint = if (esCritico) Color.Black else Color.White,
                    modifier = Modifier.size(16.dp)
                )
            } else {
                Text(numero, style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), color = TextMuted)
            }
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = etiqueta,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, fontWeight = FontWeight.Bold),
            color = if (completado) TextLight else TextMuted
        )
    }
}

/** Línea horizontal que conecta dos pasos consecutivos del rastreador de seguridad. */
@Composable
private fun RowScope.ConectorPaso(activo: Boolean) {
    Box(
        modifier = Modifier
            .weight(1f)
            .height(2.dp)
            .background(if (activo) StatusGreen else SlateSurfaceVariant)
            .padding(horizontal = 4.dp)
    )
}
