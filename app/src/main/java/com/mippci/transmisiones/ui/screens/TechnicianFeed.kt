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
import com.mippci.transmisiones.ui.components.DialogoConfigurarSupabase
import com.mippci.transmisiones.ui.components.IndicadorEstadoNube
import com.mippci.transmisiones.ui.theme.*
import com.mippci.transmisiones.ui.viewmodel.MippciViewModel

/**
 * Pantalla de cronograma diario para el personal técnico en campo.
 *
 * Muestra las pautas sincronizadas desde Supabase y almacenadas localmente en Room para consulta
 * incluso sin conexión. Permite forzar sincronización manual y abrir el detalle de cada pauta.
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
    val nombreUsuario by viewModel.currentUserName.collectAsState()
    val rolUsuario by viewModel.currentUserRole.collectAsState()
    val refrescando by viewModel.isRefreshing.collectAsState()
    val estadoSync by viewModel.estadoSync.collectAsState()
    val mensajeSync by viewModel.mensajeSync.collectAsState()
    var mostrarDialogoNube by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = "MI CRONOGRAMA",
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
                    // Indicador de estado de la nube (tocar para configurar o revisar conexión)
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
        containerColor = SlateBackground,
        modifier = modifier
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            if (pautas.isEmpty()) {
                // Estado vacío cuando aún no se han registrado pautas en la base de datos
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
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    // Banner informativo sobre el funcionamiento offline-first + nube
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
                                        text = "Sus actualizaciones se guardan localmente y se sincronizan automáticamente con los demás dispositivos.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextMuted
                                    )
                                }
                            }
                        }
                    }

                    // Listado de pautas de transmisión disponibles
                    items(pautas, key = { it.id }) { pauta ->
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSelectPauta(pauta.id) }
                                .testTag("pauta_item_${pauta.id}"),
                            colors = CardDefaults.cardColors(containerColor = SlateSurface),
                            shape = RoundedCornerShape(20.dp),
                            border = BorderStroke(1.dp, SlateSurfaceVariant)
                        ) {
                            Column(modifier = Modifier.padding(16.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    // Etiqueta de estado operativo con color semántico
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
                            }
                        }
                    }
                }
            }

            // Capa de carga cuando el usuario solicita refrescar manualmente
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
