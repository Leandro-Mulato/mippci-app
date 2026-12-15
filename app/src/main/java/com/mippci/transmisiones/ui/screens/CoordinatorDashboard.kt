package com.mippci.transmisiones.ui.screens

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.*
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mippci.transmisiones.data.GeocoderService
import com.mippci.transmisiones.data.MippciConstants
import com.mippci.transmisiones.data.PautaEntity
import com.mippci.transmisiones.data.ReporteFallaEntity
import com.mippci.transmisiones.data.StatusLogEntity
import com.mippci.transmisiones.data.UbicacionGeografica
import com.mippci.transmisiones.data.UserEntity
import com.mippci.transmisiones.ui.components.DialogoConfigurarSupabase
import com.mippci.transmisiones.ui.components.DialogoReportarIncidencia
import com.mippci.transmisiones.ui.components.HistorialPautasView
import com.mippci.transmisiones.ui.components.IndicadorEstadoNube
import com.mippci.transmisiones.ui.components.MapaInteractivoGratuito
import com.mippci.transmisiones.ui.theme.*
import com.mippci.transmisiones.ui.viewmodel.MippciViewModel
import kotlinx.coroutines.launch
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Panel principal de Coordinación (accesible para Jefe de División, Coordinador y Productor).
 *
 * Organiza la operación en 5 pestañas inferiores:
 * 1. Pautas: creación, edición, eliminación y convocatoria por WhatsApp.
 * 2. Mapa: búsqueda en Google Maps en vivo y ruta táctica sincronizada entre coordinadores.
 * 3. Historial: incidencias de hardware y auditoría cronológica de estados.
 * 4. Bot Master: consola de notificaciones y eventos del sistema.
 * 5. Personal: aprobación de registros nuevos, cambio de roles y baja de usuarios.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CoordinatorDashboard(
    viewModel: MippciViewModel,
    onLogout: () -> Unit,
    modifier: Modifier = Modifier
) {
    val pautas by viewModel.pautas.collectAsState()
    val historialPautas by viewModel.historialPautas.collectAsState()
    val reportes by viewModel.reportesFalla.collectAsState()
    val statusLogs by viewModel.statusLogs.collectAsState()
    val botLogs by viewModel.botNotifications.collectAsState()
    val routePoints by viewModel.routePoints.collectAsState()
    val nombreUsuario by viewModel.currentUserName.collectAsState()
    val rolUsuario by viewModel.currentUserRole.collectAsState()
    val allUsers by viewModel.allUsers.collectAsState()
    val estadoSync by viewModel.estadoSync.collectAsState()
    val mensajeSync by viewModel.mensajeSync.collectAsState()

    // Pestaña activa y control de diálogos modales
    var pestanaActiva by remember { mutableStateOf("pautas") }
    var mostrarCrearPauta by remember { mutableStateOf(false) }
    var mostrarCrearUsuario by remember { mutableStateOf(false) }
    var mostrarReportarIncidencia by remember { mutableStateOf(false) }
    var pautaEnEdicion by remember { mutableStateOf<PautaEntity?>(null) }
    var pautaAConvocar by remember { mutableStateOf<PautaEntity?>(null) }
    var mostrarDialogoNube by remember { mutableStateOf(false) }
    val esAdministradorActual = (rolUsuario ?: "") in MippciConstants.ROLES_ADMINISTRADORES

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
                            text = "MIPPCI TRANSMISIONES",
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.Black,
                                letterSpacing = 1.sp
                            )
                        )
                        Text(
                            text = "${rolUsuario ?: "Coordinador"}: $nombreUsuario",
                            style = MaterialTheme.typography.bodySmall,
                            color = MippciAmber,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                },
                actions = {
                    // Indicador de estado de sincronización con Supabase (tocar para configurar)
                    IndicadorEstadoNube(
                        estado = estadoSync,
                        onClick = { mostrarDialogoNube = true }
                    )
                    IconButton(
                        onClick = { viewModel.refrescarDatos() },
                        modifier = Modifier.testTag("refresh_pautas_button")
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = "Sincronizar", tint = TextLight)
                    }
                    IconButton(
                        onClick = onLogout,
                        modifier = Modifier.testTag("logout_button")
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
        bottomBar = {
            NavigationBar(containerColor = SlateSurface, tonalElevation = 8.dp) {
                NavigationBarItem(
                    selected = pestanaActiva == "pautas",
                    onClick = { pestanaActiva = "pautas" },
                    icon = { Icon(Icons.Default.List, contentDescription = "Pautas") },
                    label = { Text("Pautas") },
                    colors = coloresNav
                )
                NavigationBarItem(
                    selected = pestanaActiva == "map",
                    onClick = { pestanaActiva = "map" },
                    icon = { Icon(Icons.Default.Map, contentDescription = "Mapa") },
                    label = { Text("Mapa") },
                    colors = coloresNav
                )
                NavigationBarItem(
                    selected = pestanaActiva == "audit",
                    onClick = { pestanaActiva = "audit" },
                    icon = { Icon(Icons.Default.History, contentDescription = "Historial") },
                    label = { Text("Historial") },
                    colors = coloresNav
                )
                NavigationBarItem(
                    selected = pestanaActiva == "bot",
                    onClick = { pestanaActiva = "bot" },
                    icon = { Icon(Icons.Default.NotificationsActive, contentDescription = "Bot Master") },
                    label = { Text("Bot") },
                    colors = coloresNav
                )
                NavigationBarItem(
                    selected = pestanaActiva == "personal",
                    onClick = { pestanaActiva = "personal" },
                    icon = { Icon(Icons.Default.People, contentDescription = "Personal") },
                    label = { Text("Personal") },
                    colors = coloresNav
                )
            }
        },
        floatingActionButton = {
            if (pestanaActiva == "pautas") {
                FloatingActionButton(
                    onClick = { mostrarCrearPauta = true },
                    containerColor = MippciAmber,
                    contentColor = Color.Black,
                    modifier = Modifier.testTag("add_pauta_fab")
                ) {
                    Icon(Icons.Default.Add, contentDescription = "Nueva Pauta")
                }
            } else if (pestanaActiva == "personal" && esAdministradorActual) {
                FloatingActionButton(
                    onClick = { mostrarCrearUsuario = true },
                    containerColor = MippciAmber,
                    contentColor = Color.Black,
                    modifier = Modifier.testTag("add_user_fab")
                ) {
                    Icon(Icons.Default.PersonAdd, contentDescription = "Crear Usuario")
                }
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
            when (pestanaActiva) {
                "pautas" -> PestanaPautas(
                    pautas = pautas,
                    onEliminar = { viewModel.eliminarPauta(it) },
                    onEditar = { pautaEnEdicion = it },
                    onFinalizar = { viewModel.actualizarEstadoPauta(it.id, "Finalizada") },
                    onConvocar = { pautaAConvocar = it }
                )
                "map" -> PestanaMapa(
                    pautas = pautas,
                    routePoints = routePoints,
                    onActualizarRuta = { viewModel.actualizarPuntosRuta(it) }
                )
                "audit" -> PestanaAuditoria(
                    pautasHistorial = historialPautas,
                    reportes = reportes,
                    statusLogs = statusLogs,
                    hayPautas = pautas.isNotEmpty(),
                    onReportarIncidenciaClick = { mostrarReportarIncidencia = true }
                )
                "bot" -> PestanaBot(botLogs = botLogs)
                "personal" -> PestanaPersonal(
                    users = allUsers,
                    currentUserRole = rolUsuario.orEmpty(),
                    onCrearUsuarioClick = { mostrarCrearUsuario = true },
                    onActualizarRol = { usuario, nuevoRol -> viewModel.actualizarRolUsuario(usuario, nuevoRol) },
                    onEliminarUsuario = { usuario -> viewModel.eliminarUsuario(usuario) }
                )
            }
        }
    }

    // Diálogo unificado para CREAR una nueva pauta
    if (mostrarCrearPauta) {
        DialogoFormularioPauta(
            pautaExistente = null,
            allUsers = allUsers,
            onDismiss = { mostrarCrearPauta = false },
            onGuardar = { titulo, fecha, hora, ubicacion, personal, satNombre, satFrec, satPol ->
                viewModel.crearPauta(titulo, fecha, hora, ubicacion, personal, satNombre, satFrec, satPol)
                mostrarCrearPauta = false
            }
        )
    }

    // Diálogo unificado para EDITAR una pauta existente
    pautaEnEdicion?.let { pauta ->
        DialogoFormularioPauta(
            pautaExistente = pauta,
            allUsers = allUsers,
            onDismiss = { pautaEnEdicion = null },
            onGuardar = { titulo, fecha, hora, ubicacion, personal, satNombre, satFrec, satPol ->
                viewModel.actualizarPauta(
                    pauta.copy(
                        titulo = titulo,
                        fecha = fecha,
                        hora = hora,
                        ubicacion = ubicacion,
                        personalAsignado = personal,
                        sateliteNombre = satNombre,
                        sateliteFrecuencia = satFrec,
                        satelitePolarizacion = satPol
                    )
                )
                pautaEnEdicion = null
            }
        )
    }

    // Diálogo de convocatoria real por WhatsApp (grupal, cola uno a uno e individual)
    pautaAConvocar?.let { pauta ->
        DialogoConvocarPersonal(
            pauta = pauta,
            allUsers = allUsers,
            onDismiss = { pautaAConvocar = null },
            onRegistrarEnvio = { detalle ->
                viewModel.registrarConvocatoriaWhatsApp(pauta.id, detalle)
            }
        )
    }

    // Diálogo para que el administrador cree nuevos usuarios activos directamente
    if (mostrarCrearUsuario) {
        DialogoCrearUsuario(
            onDismiss = { mostrarCrearUsuario = false },
            onCrearUsuario = { nombre, apellido, cedula, telefono, contrasena, rol, onExito, onError ->
                viewModel.crearUsuarioPorAdmin(
                    nombre = nombre,
                    apellido = apellido,
                    cedula = cedula,
                    telefono = telefono,
                    contrasena = contrasena,
                    rol = rol,
                    onExito = {
                        onExito()
                        mostrarCrearUsuario = false
                    },
                    onError = onError
                )
            }
        )
    }

    // Diálogo para reportar una incidencia también desde el panel de coordinación
    if (mostrarReportarIncidencia) {
        DialogoReportarIncidencia(
            pautasDisponibles = pautas,
            pautaPreseleccionada = null,
            onDismiss = { mostrarReportarIncidencia = false },
            onEnviarIncidencia = { pautaId, comentario ->
                viewModel.reportarFalla(pautaId, comentario)
                mostrarReportarIncidencia = false
            }
        )
    }

    // Diálogo de configuración de conexión con Supabase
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

// =============================================================================
// PESTAÑA 1: LISTADO Y CONTROL DE PAUTAS DE TRANSMISIÓN
// =============================================================================
@Composable
private fun PestanaPautas(
    pautas: List<PautaEntity>,
    onEliminar: (PautaEntity) -> Unit,
    onEditar: (PautaEntity) -> Unit,
    onFinalizar: (PautaEntity) -> Unit,
    onConvocar: (PautaEntity) -> Unit
) {
    if (pautas.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Default.Radio, contentDescription = null, tint = TextMuted, modifier = Modifier.size(64.dp))
                Text("No hay pautas registradas.", color = TextMuted, style = MaterialTheme.typography.bodyLarge)
                Text("Presione el botón + para registrar la primera pauta.", color = TextMuted, style = MaterialTheme.typography.bodySmall)
            }
        }
        return
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text(
                text = "CONTROL DE TRANSMISIONES DE CAMPO (${pautas.size})",
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold, letterSpacing = 1.sp),
                color = MippciLightBlue,
                modifier = Modifier.padding(bottom = 4.dp)
            )
        }

        items(pautas, key = { it.id }) { pauta ->
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = SlateSurface),
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(
                    width = 1.dp,
                    color = when (pauta.estado) {
                        "En Vivo" -> MippciRed.copy(alpha = 0.8f)
                        "Enlace Estable", "Cifrado (M5)" -> StatusGreen.copy(alpha = 0.8f)
                        "En Tránsito" -> MippciLightBlue.copy(alpha = 0.8f)
                        else -> SlateSurfaceVariant
                    }
                )
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // Insignia de estado actual
                        Surface(
                            color = when (pauta.estado) {
                                "En Vivo" -> MippciRed
                                "Enlace Estable", "Cifrado (M5)" -> StatusGreen
                                "En Tránsito" -> MippciLightBlue
                                "Falla" -> StatusRed
                                else -> SlateSurfaceVariant
                            },
                            contentColor = Color.White,
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                if (pauta.estado == "En Vivo") {
                                    Box(modifier = Modifier.size(8.dp).background(Color.White, CircleShape))
                                }
                                Text(
                                    text = pauta.estado.uppercase(),
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = FontWeight.Black,
                                        letterSpacing = 1.sp
                                    )
                                )
                            }
                        }

                        // Botones de finalizar, editar y eliminar pauta
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (pauta.estado != "Finalizada") {
                                IconButton(onClick = { onFinalizar(pauta) }) {
                                    Icon(Icons.Default.TaskAlt, contentDescription = "Marcar Finalizada", tint = StatusGreenLight)
                                }
                            }
                            IconButton(
                                onClick = { onEditar(pauta) },
                                modifier = Modifier.testTag("edit_pauta_button_${pauta.id}")
                            ) {
                                Icon(Icons.Default.Edit, contentDescription = "Editar Pauta", tint = MippciAmber)
                            }
                            IconButton(onClick = { onEliminar(pauta) }) {
                                Icon(Icons.Default.Delete, contentDescription = "Eliminar Pauta", tint = TextMuted)
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = pauta.titulo,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = TextLight,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )

                    Spacer(modifier = Modifier.height(8.dp))
                    HorizontalDivider(color = SlateSurfaceVariant)
                    Spacer(modifier = Modifier.height(8.dp))

                    // Grilla de detalles operativos y satelitales
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        Column(modifier = Modifier.weight(1f)) {
                            FilaDetallePauta(Icons.Default.CalendarToday, pauta.fecha)
                            FilaDetallePauta(Icons.Default.AccessTime, pauta.hora)
                            FilaDetallePauta(Icons.Default.Place, pauta.ubicacion)
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            FilaDetallePauta(Icons.Default.Person, pauta.personalAsignado.ifBlank { "Sin asignar" }, maxLines = 2)
                            FilaDetallePauta(
                                Icons.Default.SettingsInputAntenna,
                                "${pauta.sateliteNombre} (${pauta.sateliteFrecuencia})"
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                    Button(
                        onClick = { onConvocar(pauta) },
                        colors = ButtonDefaults.buttonColors(containerColor = SlateSurfaceVariant),
                        border = BorderStroke(1.dp, MippciLightBlue.copy(alpha = 0.5f)),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(38.dp)
                            .testTag("convocar_bot_button_${pauta.id}")
                    ) {
                        Icon(Icons.Default.Send, contentDescription = null, tint = MippciLightBlue, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "CONVOCAR PERSONAL POR WHATSAPP",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = MippciLightBlue
                        )
                    }
                }
            }
        }
    }
}

/** Fila reutilizable con icono ámbar y texto para mostrar atributos de cada pauta. */
@Composable
private fun FilaDetallePauta(icon: ImageVector, texto: String, maxLines: Int = 1) {
    Row(
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.padding(vertical = 2.dp)
    ) {
        Icon(icon, contentDescription = null, tint = MippciAmber, modifier = Modifier.size(14.dp).padding(top = 2.dp))
        Text(
            text = texto,
            style = MaterialTheme.typography.bodySmall,
            color = TextLight,
            maxLines = maxLines,
            overflow = TextOverflow.Ellipsis
        )
    }
}

// =============================================================================
// PESTAÑA 2: GEORREFERENCIACIÓN GRATUITA (OPENSTREETMAP / LEAFLET) Y RUTA TÁCTICA
// =============================================================================
@Composable
private fun PestanaMapa(
    pautas: List<PautaEntity>,
    routePoints: List<String>,
    onActualizarRuta: (List<String>) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    // Ubicación inicial centrada en Palacio de Miraflores (coordenadas reales)
    var ubicacionActiva by remember { mutableStateOf(GeocoderService.SITIOS_FRECUENTES.first()) }
    var consultaBusqueda by remember { mutableStateOf(ubicacionActiva.nombre) }
    var capaMapa by remember { mutableStateOf("calles") } // "calles", "satelite", "terreno"
    var buscando by remember { mutableStateOf(false) }
    var errorBusqueda by remember { mutableStateOf<String?>(null) }
    var nuevoPuntoRuta by remember { mutableStateOf("") }

    // Ejecuta una búsqueda gratuita contra OpenStreetMap Nominatim
    fun ejecutarBusqueda(texto: String) {
        if (texto.isBlank()) return
        buscando = true
        errorBusqueda = null
        scope.launch {
            val encontrada = GeocoderService.buscarUbicacion(texto)
            buscando = false
            if (encontrada != null) {
                ubicacionActiva = encontrada
            } else {
                errorBusqueda = "No se encontró '$texto'. Intente incluir ciudad o estado."
            }
        }
    }

    // Enlaces públicos gratuitos para abrir en cualquier app de mapas o compartir por WhatsApp
    val enlaceOpenStreetMap = "https://www.openstreetmap.org/?mlat=${ubicacionActiva.lat}&mlon=${ubicacionActiva.lon}#map=16/${ubicacionActiva.lat}/${ubicacionActiva.lon}"
    val uriGeoUniversal = "geo:${ubicacionActiva.lat},${ubicacionActiva.lon}?q=${ubicacionActiva.lat},${ubicacionActiva.lon}(${URLEncoder.encode(ubicacionActiva.nombre, "UTF-8")})"

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Buscador gratuito (Nominatim) y chips de sitios frecuentes
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = SlateSurface),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "MAPA INTERACTIVO EN VIVO (OPENSTREETMAP / SATÉLITE)",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold, letterSpacing = 1.sp),
                        color = MippciLightBlue
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = consultaBusqueda,
                            onValueChange = { consultaBusqueda = it; errorBusqueda = null },
                            placeholder = { Text("Buscar ciudad, plaza o dirección...", fontSize = 12.sp, color = TextMuted) },
                            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = MippciLightBlue) },
                            trailingIcon = {
                                if (consultaBusqueda.isNotEmpty()) {
                                    IconButton(onClick = { consultaBusqueda = "" }) {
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
                            modifier = Modifier.weight(1f)
                        )
                        Button(
                            onClick = { ejecutarBusqueda(consultaBusqueda) },
                            enabled = !buscando && consultaBusqueda.isNotBlank(),
                            colors = ButtonDefaults.buttonColors(containerColor = MippciLightBlue),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.height(56.dp)
                        ) {
                            if (buscando) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), color = Color.White, strokeWidth = 2.dp)
                            } else {
                                Text("BUSCAR", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            }
                        }
                    }

                    errorBusqueda?.let {
                        Text(it, color = MippciAmber, style = MaterialTheme.typography.bodySmall)
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        GeocoderService.SITIOS_FRECUENTES.forEach { sitio ->
                            val activo = ubicacionActiva.nombre == sitio.nombre
                            SuggestionChip(
                                onClick = {
                                    consultaBusqueda = sitio.nombre
                                    ubicacionActiva = sitio
                                    errorBusqueda = null
                                },
                                label = { Text(sitio.nombre, fontSize = 11.sp) },
                                colors = SuggestionChipDefaults.suggestionChipColors(
                                    containerColor = if (activo) MippciLightBlue.copy(alpha = 0.2f) else SlateSurfaceVariant,
                                    labelColor = TextLight
                                ),
                                border = BorderStroke(1.dp, if (activo) MippciLightBlue else Color.Transparent)
                            )
                        }
                    }
                }
            }
        }

        // Accesos directos a ubicaciones de las pautas activas
        if (pautas.isNotEmpty()) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "📍 UBICACIONES DE PAUTAS ACTIVAS",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = MippciAmber
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        pautas.forEach { pauta ->
                            Card(
                                modifier = Modifier.clickable {
                                    consultaBusqueda = pauta.ubicacion
                                    ejecutarBusqueda(pauta.ubicacion)
                                },
                                colors = CardDefaults.cardColors(containerColor = SlateSurface),
                                border = BorderStroke(1.dp, SlateSurfaceVariant)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(Icons.Default.Place, contentDescription = null, tint = MippciAmber, modifier = Modifier.size(14.dp))
                                    Column {
                                        Text(pauta.titulo, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = TextLight)
                                        Text(pauta.ubicacion, style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.sp), color = TextMuted)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Mapa interactivo gratuito (Leaflet + CartoDB Voyager / Esri Satélite / OpenTopoMap)
        item {
            MapaInteractivoGratuito(
                latitud = ubicacionActiva.lat,
                longitud = ubicacionActiva.lon,
                tituloPin = ubicacionActiva.nombre,
                capaActiva = capaMapa,
                onCambiarCapa = { capaMapa = it },
                onTocarMapa = { lat, lon ->
                    ubicacionActiva = UbicacionGeografica(
                        nombre = "Punto en mapa",
                        direccion = "GPS: ${String.format(Locale.US, "%.5f", lat)}, ${String.format(Locale.US, "%.5f", lon)}",
                        lat = lat,
                        lon = lon
                    )
                },
                modifier = Modifier.fillMaxWidth().height(360.dp)
            )
        }

        // Resumen de coordenadas activas y botones para abrir en app de navegación o compartir
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = SlateSurface),
                shape = RoundedCornerShape(14.dp)
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = ubicacionActiva.nombre,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = TextLight
                    )
                    Text(
                        text = "${ubicacionActiva.direccion} • GPS: ${String.format(Locale.US, "%.5f", ubicacionActiva.lat)}, ${String.format(Locale.US, "%.5f", ubicacionActiva.lon)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextMuted,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = {
                                try {
                                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(uriGeoUniversal)))
                                } catch (e: Exception) {
                                    try {
                                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(enlaceOpenStreetMap)))
                                    } catch (_: Exception) {
                                        Toast.makeText(context, "No se encontró una app de mapas", Toast.LENGTH_SHORT).show()
                                    }
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = MippciLightBlue),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.Map, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("NAVEGAR", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }

                        Button(
                            onClick = {
                                try {
                                    val texto = "📍 *UBICACIÓN DE COBERTURA MIPPCI*\n📌 ${ubicacionActiva.nombre}\n🧭 GPS: ${ubicacionActiva.lat}, ${ubicacionActiva.lon}\n🗺️ $enlaceOpenStreetMap"
                                    val intent = Intent(Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(Intent.EXTRA_TEXT, texto)
                                    }
                                    context.startActivity(Intent.createChooser(intent, "Compartir ubicación vía..."))
                                } catch (e: Exception) {
                                    Toast.makeText(context, "Error al compartir enlace", Toast.LENGTH_SHORT).show()
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = StatusGreen),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("COMPARTIR LINK", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        // Editor de ruta táctica compartida (sincronizado mediante Supabase)
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = SlateSurface)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "RUTA PLANIFICADA DE COBERTURA (SINCRONIZADA)",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = MippciAmber
                        )
                        IconButton(
                            onClick = {
                                val rutaTexto = routePoints.joinToString(" -> ")
                                val msg = "🚩 *RUTA TÁCTICA MIPPCI*\nPuntos: $rutaTexto\n🗺️ Mapa: $enlaceOpenStreetMap"
                                val intent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_TEXT, msg)
                                }
                                context.startActivity(Intent.createChooser(intent, "Compartir Ruta..."))
                            }
                        ) {
                            Icon(Icons.Default.Share, contentDescription = "Compartir Ruta", tint = MippciAmber, modifier = Modifier.size(18.dp))
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        routePoints.forEachIndexed { indice, punto ->
                            Card(
                                colors = CardDefaults.cardColors(containerColor = SlateSurfaceVariant),
                                modifier = Modifier.clickable {
                                    consultaBusqueda = punto
                                    ejecutarBusqueda(punto)
                                }
                            ) {
                                Text(
                                    text = "${indice + 1}. $punto",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextLight,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                            if (indice < routePoints.lastIndex) {
                                Icon(Icons.Default.ArrowForward, contentDescription = null, tint = TextMuted, modifier = Modifier.size(12.dp))
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = nuevoPuntoRuta,
                            onValueChange = { nuevoPuntoRuta = it },
                            placeholder = { Text("Añadir punto de ruta...", fontSize = 12.sp) },
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = MippciAmber,
                                unfocusedBorderColor = SlateSurfaceVariant,
                                focusedTextColor = TextLight,
                                unfocusedTextColor = TextLight
                            ),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        Button(
                            onClick = {
                                if (nuevoPuntoRuta.isNotBlank()) {
                                    onActualizarRuta(routePoints + nuevoPuntoRuta.trim())
                                    nuevoPuntoRuta = ""
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = MippciAmber),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Icon(Icons.Default.Add, contentDescription = "Añadir", tint = Color.Black)
                        }
                        Button(
                            onClick = { onActualizarRuta(MippciConstants.PUNTOS_RUTA_INICIALES) },
                            colors = ButtonDefaults.buttonColors(containerColor = SlateSurfaceVariant),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text("Reset", style = MaterialTheme.typography.bodySmall, color = TextLight)
                        }
                    }
                }
            }
        }
    }
}

// =============================================================================
// PESTAÑA 3: HISTORIAL DE PAUTAS, INCIDENCIAS Y MOVIMIENTOS (AUDITORÍA)
// =============================================================================
@Composable
private fun PestanaAuditoria(
    pautasHistorial: List<PautaEntity>,
    reportes: List<ReporteFallaEntity>,
    statusLogs: List<StatusLogEntity>,
    hayPautas: Boolean,
    onReportarIncidenciaClick: () -> Unit
) {
    // Sub-vista activa dentro de Historial: "pautas", "incidencias" o "movimientos"
    var subPestana by remember { mutableStateOf("pautas") }

    Column(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "HISTORIAL Y AUDITORÍA",
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold, letterSpacing = 1.sp),
                color = MippciLightBlue
            )
            if (hayPautas) {
                Button(
                    onClick = onReportarIncidenciaClick,
                    colors = ButtonDefaults.buttonColors(containerColor = StatusRed),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                    modifier = Modifier.height(34.dp)
                ) {
                    Icon(Icons.Default.Warning, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("REPORTAR INCIDENCIA", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 10.sp)
                }
            }
        }

        // Selector limpio de 3 secciones: Historial de Pautas | Incidencias | Movimientos
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf(
                Triple("pautas", "Pautas (${pautasHistorial.size})", MippciAmber),
                Triple("incidencias", "Incidencias (${reportes.size})", StatusRed),
                Triple("movimientos", "Movimientos (${statusLogs.size})", StatusGreenLight)
            ).forEach { (clave, etiqueta, colorActivo) ->
                val activa = subPestana == clave
                Surface(
                    color = if (activa) colorActivo.copy(alpha = 0.2f) else SlateSurface,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, if (activa) colorActivo else SlateSurfaceVariant),
                    modifier = Modifier
                        .weight(1f)
                        .clickable { subPestana = clave }
                ) {
                    Box(
                        modifier = Modifier.padding(vertical = 8.dp, horizontal = 4.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = etiqueta,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.Bold,
                                fontSize = 11.sp
                            ),
                            color = if (activa) colorActivo else TextMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        when (subPestana) {
            // Sub-vista 1: Historial completo de pautas (activas, finalizadas y eliminadas)
            "pautas" -> {
                HistorialPautasView(
                    pautasHistorial = pautasHistorial,
                    statusLogs = statusLogs,
                    reportesFalla = reportes,
                    modifier = Modifier.weight(1f)
                )
            }

            // Sub-vista 2: Todas las incidencias técnicas reportadas a ancho completo
            "incidencias" -> {
                if (reportes.isEmpty()) {
                    Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                        Text("Sin incidencias registradas", color = TextMuted, style = MaterialTheme.typography.bodyMedium)
                    }
                } else {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f).fillMaxWidth()
                    ) {
                        items(reportes, key = { it.id }) { reporte ->
                            val fechaHora = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()).format(Date(reporte.timestamp))
                            Card(
                                colors = CardDefaults.cardColors(containerColor = SlateSurface),
                                border = BorderStroke(1.dp, StatusRed.copy(alpha = 0.4f)),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = reporte.pautaTitulo,
                                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                            color = TextLight,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Text(fechaHora, style = MaterialTheme.typography.labelSmall, color = TextMuted)
                                    }
                                    Text("⚠️ ${reporte.comentario}", style = MaterialTheme.typography.bodySmall, color = MippciAmber)
                                    Text("Reportó: ${reporte.usuario}", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                                }
                            }
                        }
                    }
                }
            }

            // Sub-vista 3: Trazabilidad cronológica global de cambios de estado
            else -> {
                if (statusLogs.isEmpty()) {
                    Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                        Text("Sin movimientos registrados", color = TextMuted, style = MaterialTheme.typography.bodyMedium)
                    }
                } else {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f).fillMaxWidth()
                    ) {
                        items(statusLogs, key = { it.id }) { log ->
                            val fechaHora = SimpleDateFormat("dd/MM HH:mm:ss", Locale.getDefault()).format(Date(log.timestamp))
                            Card(
                                colors = CardDefaults.cardColors(containerColor = SlateSurface),
                                border = BorderStroke(1.dp, SlateSurfaceVariant),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(
                                        text = log.pautaTitulo,
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                        color = TextLight,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text(log.estadoAnterior, color = TextMuted, style = MaterialTheme.typography.bodySmall)
                                        Icon(Icons.Default.ArrowForward, contentDescription = null, tint = TextMuted, modifier = Modifier.size(12.dp))
                                        Text(
                                            text = log.estadoNuevo,
                                            color = when (log.estadoNuevo) {
                                                "En Vivo" -> MippciRed
                                                "Enlace Estable", "Cifrado (M5)" -> StatusGreenLight
                                                "Finalizada" -> MippciLightBlue
                                                else -> MippciAmber
                                            },
                                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold)
                                        )
                                    }
                                    Text("$fechaHora • ${log.usuario}", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

// =============================================================================
// PESTAÑA 4: CONSOLA DEL BOT MASTER
// =============================================================================
@Composable
private fun PestanaBot(botLogs: List<String>) {
    Column(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Card(modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = SlateSurface)) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    text = "CONSOLA DE EVENTOS Y NOTIFICACIONES (BOT MASTER)",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold, letterSpacing = 1.sp),
                    color = MippciLightBlue
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Bitácora de sincronización, convocatorias despachadas y alertas críticas en tiempo real.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextMuted
                )
            }
        }

        Card(
            modifier = Modifier.fillMaxWidth().weight(1f),
            colors = CardDefaults.cardColors(containerColor = Color(0xFF020617)),
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, SlateSurfaceVariant)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "BOT CONSOLE FEED",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace
                        ),
                        color = StatusGreenLight
                    )
                    Box(modifier = Modifier.size(10.dp).background(StatusGreen, CircleShape))
                }
                Spacer(modifier = Modifier.height(10.dp))
                HorizontalDivider(color = SlateSurfaceVariant)
                Spacer(modifier = Modifier.height(8.dp))

                LazyColumn(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(botLogs) { log ->
                        Text(
                            text = log,
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                            color = when {
                                log.contains("🔴") -> MippciRed
                                log.contains("📡") || log.contains("☁️") -> StatusGreenLight
                                log.contains("🚨") || log.contains("⚠️") -> MippciAmber
                                else -> TextLight
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(SlateSurface.copy(alpha = 0.3f), RoundedCornerShape(8.dp))
                                .padding(8.dp)
                        )
                    }
                }
            }
        }
    }
}

// =============================================================================
// PESTAÑA 5: CONTROL Y APROBACIÓN DE PERSONAL INSTITUCIONAL
// =============================================================================
@Composable
private fun PestanaPersonal(
    users: List<UserEntity>,
    currentUserRole: String,
    onCrearUsuarioClick: () -> Unit,
    onActualizarRol: (String, String) -> Unit,
    onEliminarUsuario: (String) -> Unit
) {
    val esAdministrador = currentUserRole in MippciConstants.ROLES_ADMINISTRADORES
    val pendientes = users.filter { it.rol == "Pendiente" }
    val activos = users.filter { it.rol != "Pendiente" }

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Control de Personal",
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        color = TextLight
                    )
                    Text(
                        text = "Altas, aprobación de roles y bajas sincronizadas en Supabase.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextMuted
                    )
                }

                if (esAdministrador) {
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = onCrearUsuarioClick,
                        colors = ButtonDefaults.buttonColors(containerColor = MippciAmber),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        Icon(Icons.Default.PersonAdd, contentDescription = null, tint = Color.Black, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("CREAR", color = Color.Black, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                }
            }
        }

        if (!esAdministrador) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MippciAmber.copy(alpha = 0.15f)),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.Warning, contentDescription = null, tint = MippciAmber)
                        Text(
                            text = "Su rol actual ($currentUserRole) es de solo consulta. Solo Jefe de División o Coordinador pueden aprobar ingresos o modificar roles.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MippciAmber
                        )
                    }
                }
            }
        }

        // Sección: Solicitudes pendientes
        item {
            Text(
                text = "Solicitudes Pendientes (${pendientes.size})",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = MippciAmber
            )
        }

        if (pendientes.isEmpty()) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = SlateSurface),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Box(modifier = Modifier.padding(20.dp), contentAlignment = Alignment.Center) {
                        Text("No hay solicitudes de registro pendientes.", style = MaterialTheme.typography.bodyMedium, color = TextMuted)
                    }
                }
            }
        } else {
            items(pendientes, key = { it.username }) { usuario ->
                TarjetaUsuarioPendiente(
                    usuario = usuario,
                    esAdministrador = esAdministrador,
                    onAprobar = { rol -> onActualizarRol(usuario.username, rol) },
                    onEliminar = { onEliminarUsuario(usuario.username) }
                )
            }
        }

        // Sección: Personal activo aprobado
        item {
            Text(
                text = "Personal Activo (${activos.size})",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = MippciLightBlue
            )
        }

        items(activos, key = { it.username }) { usuario ->
            TarjetaUsuarioActivo(
                usuario = usuario,
                esAdministrador = esAdministrador,
                onActualizarRol = { rol -> onActualizarRol(usuario.username, rol) },
                onEliminar = { onEliminarUsuario(usuario.username) }
            )
        }
    }
}

/** Tarjeta para revisar y aprobar una solicitud de registro pendiente asignándole un cargo oficial. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TarjetaUsuarioPendiente(
    usuario: UserEntity,
    esAdministrador: Boolean,
    onAprobar: (String) -> Unit,
    onEliminar: () -> Unit
) {
    var rolSeleccionado by remember { mutableStateOf(MippciConstants.ROLES_INSTITUCIONALES.first()) }
    var menuAbierto by remember { mutableStateOf(false) }

    Card(
        colors = CardDefaults.cardColors(containerColor = SlateSurface),
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, MippciAmber.copy(alpha = 0.35f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(usuario.username, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = TextLight)
                    Text("Cédula: ${usuario.cedula} | Telf: ${usuario.telefono}", style = MaterialTheme.typography.bodySmall, color = TextMuted)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .background(MippciAmber.copy(alpha = 0.15f), RoundedCornerShape(8.dp))
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Text("PENDIENTE", color = MippciAmber, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold))
                    }
                    if (esAdministrador) {
                        IconButton(onClick = onEliminar, modifier = Modifier.size(32.dp)) {
                            Icon(Icons.Default.Delete, contentDescription = "Rechazar", tint = MippciRed, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }

            if (esAdministrador) {
                HorizontalDivider(color = SlateSurfaceVariant)
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    SelectorRolDesplegable(
                        rolSeleccionado = rolSeleccionado,
                        expandido = menuAbierto,
                        onCambiarExpandido = { menuAbierto = it },
                        onSeleccionarRol = { rolSeleccionado = it },
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        onClick = { onAprobar(rolSeleccionado) },
                        colors = ButtonDefaults.buttonColors(containerColor = MippciAmber),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text("APROBAR", color = Color.Black, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                }
            }
        }
    }
}

/** Tarjeta de un funcionario activo con opción de editar su rol o darlo de baja. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TarjetaUsuarioActivo(
    usuario: UserEntity,
    esAdministrador: Boolean,
    onActualizarRol: (String) -> Unit,
    onEliminar: () -> Unit
) {
    var editando by remember { mutableStateOf(false) }
    var rolSeleccionado by remember(usuario.rol) { mutableStateOf(usuario.rol) }
    var menuAbierto by remember { mutableStateOf(false) }

    Card(
        colors = CardDefaults.cardColors(containerColor = SlateSurface),
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, SlateSurfaceVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(usuario.username, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = TextLight)
                    Text("Cédula: ${usuario.cedula} | Telf: ${usuario.telefono}", style = MaterialTheme.typography.bodySmall, color = TextMuted)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .background(MippciLightBlue.copy(alpha = 0.15f), RoundedCornerShape(8.dp))
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Text(usuario.rol.uppercase(), color = MippciLightBlue, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold))
                    }
                    // Se protege la cuenta raíz "Administrador" para evitar quedarse sin acceso administrativo
                    if (esAdministrador && usuario.username != MippciConstants.USUARIO_ADMIN_DEFECTO) {
                        IconButton(onClick = onEliminar, modifier = Modifier.size(32.dp)) {
                            Icon(Icons.Default.Delete, contentDescription = "Eliminar", tint = MippciRed, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }

            if (esAdministrador && usuario.username != MippciConstants.USUARIO_ADMIN_DEFECTO) {
                if (editando) {
                    HorizontalDivider(color = SlateSurfaceVariant)
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        SelectorRolDesplegable(
                            rolSeleccionado = rolSeleccionado,
                            expandido = menuAbierto,
                            onCambiarExpandido = { menuAbierto = it },
                            onSeleccionarRol = { rolSeleccionado = it },
                            modifier = Modifier.weight(1f)
                        )
                        Button(
                            onClick = {
                                onActualizarRol(rolSeleccionado)
                                editando = false
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = MippciAmber),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text("GUARDAR", color = Color.Black, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }
                        OutlinedButton(onClick = { editando = false }, shape = RoundedCornerShape(8.dp)) {
                            Text("X", color = TextLight, fontSize = 12.sp)
                        }
                    }
                } else {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        TextButton(onClick = { editando = true }, colors = ButtonDefaults.textButtonColors(contentColor = MippciAmber)) {
                            Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(14.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Modificar Rol", fontSize = 12.sp)
                        }
                    }
                }
            }
        }
    }
}

/** Menú desplegable reutilizable que lista los cargos oficiales desde [MippciConstants.ROLES_INSTITUCIONALES]. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SelectorRolDesplegable(
    rolSeleccionado: String,
    expandido: Boolean,
    onCambiarExpandido: (Boolean) -> Unit,
    onSeleccionarRol: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    Box(modifier = modifier) {
        ExposedDropdownMenuBox(
            expanded = expandido,
            onExpandedChange = { onCambiarExpandido(!expandido) }
        ) {
            OutlinedTextField(
                value = rolSeleccionado,
                onValueChange = {},
                readOnly = true,
                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expandido) },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = MippciAmber,
                    unfocusedBorderColor = SlateSurfaceVariant,
                    focusedTextColor = TextLight,
                    unfocusedTextColor = TextLight
                ),
                modifier = Modifier.fillMaxWidth().menuAnchor(),
                textStyle = MaterialTheme.typography.bodyMedium
            )
            ExposedDropdownMenu(
                expanded = expandido,
                onDismissRequest = { onCambiarExpandido(false) },
                modifier = Modifier
                    .background(SlateSurface)
                    .border(1.dp, SlateSurfaceVariant, RoundedCornerShape(8.dp))
            ) {
                MippciConstants.ROLES_INSTITUCIONALES.forEach { rol ->
                    DropdownMenuItem(
                        text = { Text(rol, color = TextLight) },
                        onClick = {
                            onSeleccionarRol(rol)
                            onCambiarExpandido(false)
                        }
                    )
                }
            }
        }
    }
}
