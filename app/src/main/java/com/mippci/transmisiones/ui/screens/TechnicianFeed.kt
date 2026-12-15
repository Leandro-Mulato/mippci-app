package com.mippci.transmisiones.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mippci.transmisiones.data.PautaEntity
import com.mippci.transmisiones.ui.components.DialogoConfigurarSupabase
import com.mippci.transmisiones.ui.components.DialogoReportarIncidencia
import com.mippci.transmisiones.ui.components.HistorialPautasView
import com.mippci.transmisiones.ui.components.IndicadorEstadoNube
import com.mippci.transmisiones.ui.theme.*
import com.mippci.transmisiones.ui.viewmodel.MippciViewModel
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Pantalla de cronograma diario para el personal técnico en campo.
 *
 * Muestra las pautas sincronizadas desde Supabase y almacenadas localmente en Room para consulta
 * incluso sin conexión. Incluye acceso directo para abrir cada ficha técnica, reportar incidencias
 * en 1 toque y consultar las incidencias registradas.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TechnicianFeed(
    viewModel: MippciViewModel,
    onLogout: () -> Unit,
    onSelectPauta: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val pautas by viewModel.pautas.collectAsState()
    val historialPautas by viewModel.historialPautas.collectAsState()
    val statusLogs by viewModel.statusLogs.collectAsState()
    val reportes by viewModel.reportesFalla.collectAsState()
    val nombreUsuario by viewModel.currentUserName.collectAsState()
    val rolUsuario by viewModel.currentUserRole.collectAsState()
    val refrescando by viewModel.isRefreshing.collectAsState()
    val estadoSync by viewModel.estadoSync.collectAsState()
    val mensajeSync by viewModel.mensajeSync.collectAsState()

    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    var pestanaActiva by remember { mutableStateOf("cronograma") } // "cronograma" o "historial"
    var mostrarDialogoNube by remember { mutableStateOf(false) }
    var mostrarDialogoIncidencia by remember { mutableStateOf(false) }
    var pautaParaIncidencia by remember { mutableStateOf<PautaEntity?>(null) }

    val coloresNav = NavigationBarItemDefaults.colors(
        selectedIconColor = Color.Black,
        selectedTextColor = MippciAmber,
        indicatorColor = MippciAmber,
        unselectedIconColor = TextMuted,
        unselectedTextColor = TextMuted
    )

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = if (pestanaActiva == "historial") "HISTORIAL DE PAUTAS" else "MI CRONOGRAMA",
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.Black,
                                letterSpacing = 1.sp
                            )
                        )
                        Text(
                            text = "$nombreUsuario ($rolUsuario)",
                            style = MaterialTheme.typography.bodySmall,
                            color = MippciAmber,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                },
                actions = {
                    IndicadorEstadoNube(
                        estado = estadoSync,
                        onClick = { mostrarDialogoNube = true }
                    )
                    IconButton(
                        onClick = { viewModel.refrescarDatos() },
                        modifier = Modifier.testTag("tech_refresh_button")
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = "Sincronizar")
                    }
                    IconButton(
                        onClick = onLogout,
                        modifier = Modifier.testTag("tech_logout_button")
                    ) {
                        Icon(Icons.Default.ExitToApp, contentDescription = "Cerrar Sesión", tint = MippciRed)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = SlateSurface,
                    titleContentColor = TextLight,
                    actionIconContentColor = TextLight
                )
            )
        },
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        bottomBar = {
            NavigationBar(containerColor = SlateSurface, tonalElevation = 8.dp) {
                NavigationBarItem(
                    selected = pestanaActiva == "cronograma",
                    onClick = { pestanaActiva = "cronograma" },
                    icon = { Icon(Icons.Default.EventNote, contentDescription = "Cronograma") },
                    label = { Text("Cronograma") },
                    colors = coloresNav
                )
                NavigationBarItem(
                    selected = pestanaActiva == "historial",
                    onClick = { pestanaActiva = "historial" },
                    icon = { Icon(Icons.Default.History, contentDescription = "Historial") },
                    label = { Text("Historial") },
                    colors = coloresNav
                )
            }
        },
        floatingActionButton = {
            // Botón flotante visible en el cronograma para reportar fallas desde campo
            if (pestanaActiva == "cronograma" && pautas.isNotEmpty()) {
                ExtendedFloatingActionButton(
                    onClick = {
                        pautaParaIncidencia = null
                        mostrarDialogoIncidencia = true
                    },
                    icon = { Icon(Icons.Default.Warning, contentDescription = null) },
                    text = { Text("REPORTAR INCIDENCIA", fontWeight = FontWeight.Bold, fontSize = 12.sp) },
                    containerColor = StatusRed,
                    contentColor = Color.White,
                    modifier = Modifier.testTag("tech_report_incident_fab")
                )
            }
        },
        containerColor = SlateBackground,
        modifier = modifier
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            if (pestanaActiva == "historial") {
                HistorialPautasView(
                    pautasHistorial = historialPautas,
                    statusLogs = statusLogs,
                    reportesFalla = reportes,
                    onAbrirPauta = onSelectPauta,
                    modifier = Modifier.padding(16.dp)
                )
            } else if (pautas.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Default.EventBusy, contentDescription = null, tint = TextMuted, modifier = Modifier.size(56.dp))
                        Text("No hay pautas registradas actualmente", color = TextMuted, style = MaterialTheme.typography.bodyMedium)
                        Text("Cuando un coordinador cree una pauta aparecerá aquí automáticamente.", color = TextMuted, style = MaterialTheme.typography.bodySmall)
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 92.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    // Banner informativo sobre respaldo offline y sincronización
                    item {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(containerColor = SlateSurface.copy(alpha = 0.7f))
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Icon(Icons.Default.OfflinePin, contentDescription = null, tint = StatusGreenLight, modifier = Modifier.size(24.dp))
                                Column {
                                    Text(
                                        text = "RESPALDO OFFLINE + SINCRONIZACIÓN ACTIVA",
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                        color = StatusGreenLight
                                    )
                                    Text(
                                        text = "Toque una pauta para ver parámetros satelitales/checklist o reporte incidencias directamente.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextMuted
                                    )
                                }
                            }
                        }
                    }

                    // Listado de pautas de transmisión con acciones directas
                    items(pautas, key = { it.id }) { pauta ->
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSelectPauta(pauta.id) }
                                .testTag("pauta_item_${pauta.id}"),
                            colors = CardDefaults.cardColors(containerColor = SlateSurface),
                            shape = RoundedCornerShape(20.dp),
                            border = BorderStroke(
                                width = 1.dp,
                                color = if (pauta.estado == "Falla") StatusRed.copy(alpha = 0.7f) else SlateSurfaceVariant
                            )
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

                                    Icon(
                                        Icons.Default.ArrowForwardIos,
                                        contentDescription = "Ver detalle",
                                        tint = TextMuted,
                                        modifier = Modifier.size(14.dp)
                                    )
                                }

                                Spacer(modifier = Modifier.height(10.dp))
                                Text(
                                    text = pauta.titulo,
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = TextLight,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )

                                Spacer(modifier = Modifier.height(10.dp))
                                HorizontalDivider(color = SlateSurfaceVariant)
                                Spacer(modifier = Modifier.height(10.dp))

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(Icons.Default.Place, contentDescription = null, tint = MippciAmber, modifier = Modifier.size(16.dp))
                                        Text(
                                            text = pauta.ubicacion,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = TextLight,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }

                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(Icons.Default.AccessTime, contentDescription = null, tint = MippciAmber, modifier = Modifier.size(16.dp))
                                        Text(
                                            text = "${pauta.fecha} • ${pauta.hora}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = TextMuted
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.height(12.dp))

                                // Botones rápidos visibles directamente en cada tarjeta
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = { onSelectPauta(pauta.id) },
                                        border = BorderStroke(1.dp, MippciLightBlue.copy(alpha = 0.6f)),
                                        shape = RoundedCornerShape(10.dp),
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                        modifier = Modifier.weight(1f).height(38.dp)
                                    ) {
                                        Text("ABRIR FICHA", color = MippciLightBlue, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                                    }

                                    Button(
                                        onClick = {
                                            pautaParaIncidencia = pauta
                                            mostrarDialogoIncidencia = true
                                        },
                                        colors = ButtonDefaults.buttonColors(containerColor = StatusRed.copy(alpha = 0.9f)),
                                        shape = RoundedCornerShape(10.dp),
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                        modifier = Modifier.weight(1.2f).height(38.dp)
                                    ) {
                                        Icon(Icons.Default.Warning, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("INCIDENCIA", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                                    }
                                }
                            }
                        }
                    }

                    // Sección de incidencias reportadas recientes para confirmar que llegaron a la nube
                    if (reportes.isNotEmpty()) {
                        item {
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "INCIDENCIAS REPORTADAS (${reportes.size})",
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 1.sp
                                ),
                                color = StatusRed
                            )
                        }

                        items(reportes.take(10), key = { it.id }) { reporte ->
                            val hora = SimpleDateFormat("dd/MM HH:mm", Locale.getDefault()).format(Date(reporte.timestamp))
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                colors = CardDefaults.cardColors(containerColor = SlateSurface),
                                border = BorderStroke(1.dp, StatusRed.copy(alpha = 0.35f)),
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = reporte.pautaTitulo,
                                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                            color = TextLight,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Text(hora, style = MaterialTheme.typography.labelSmall, color = TextMuted)
                                    }
                                    Text("⚠️ ${reporte.comentario}", style = MaterialTheme.typography.bodySmall, color = MippciAmber)
                                    Text("Reportó: ${reporte.usuario}", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                                }
                            }
                        }
                    }
                }
            }

            if (refrescando) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.35f)),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(color = MippciAmber)
                }
            }
        }
    }

    // Modal para registrar una incidencia técnica sincronizada con coordinación
    if (mostrarDialogoIncidencia) {
        DialogoReportarIncidencia(
            pautasDisponibles = pautas,
            pautaPreseleccionada = pautaParaIncidencia,
            onDismiss = { mostrarDialogoIncidencia = false },
            onEnviarIncidencia = { pautaId, comentario ->
                viewModel.reportarFalla(pautaId, comentario)
                mostrarDialogoIncidencia = false
                scope.launch {
                    snackbarHostState.showSnackbar("Incidencia reportada y sincronizada con coordinación.")
                }
            }
        )
    }

    if (mostrarDialogoNube) {
        DialogoConfigurarSupabase(
            credencialesActuales = viewModel.obtenerCredencialesSupabase(),
            mensajeDiagnostico = mensajeSync,
            onDismiss = { mostrarDialogoNube = false },
            onGuardarYProbar = { url, key, onExito, onError ->
                viewModel.probarYGuardarSupabase(url, key, onExito, onError)
            }
        )
    }
}
