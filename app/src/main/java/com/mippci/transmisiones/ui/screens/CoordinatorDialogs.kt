package com.mippci.transmisiones.ui.screens

import android.content.Intent
import android.net.Uri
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.mippci.transmisiones.data.GeocoderService
import com.mippci.transmisiones.data.MippciConstants
import com.mippci.transmisiones.data.PautaEntity
import com.mippci.transmisiones.data.UbicacionGeografica
import com.mippci.transmisiones.data.UserEntity
import com.mippci.transmisiones.ui.components.MapaInteractivoGratuito
import com.mippci.transmisiones.ui.theme.*
import kotlinx.coroutines.launch
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Diálogos modales utilizados desde el Panel de Coordinación.
 *
 * Se separan en un archivo dedicado para mantener el código modular y evitar duplicación:
 * - [DialogoFormularioPauta]: un solo formulario reutilizable tanto para crear como para editar pautas.
 * - [DialogoGeorreferencia]: asistente de ubicación con puntos de Caracas y búsqueda personalizada.
 * - [DialogoSelectorPersonal]: selector múltiple conectado estrictamente al personal real registrado.
 * - [DialogoConvocarPersonal]: envío de convocatoria por WhatsApp real y registro en el Bot Central.
 */

// =============================================================================
// DIÁLOGO 1: FORMULARIO UNIFICADO PARA CREAR O EDITAR UNA PAUTA
// =============================================================================
@Composable
fun DialogoFormularioPauta(
    pautaExistente: PautaEntity?,
    allUsers: List<UserEntity>,
    onDismiss: () -> Unit,
    onGuardar: (
        titulo: String,
        fecha: String,
        hora: String,
        ubicacion: String,
        personal: String,
        satNombre: String,
        satFrecuencia: String,
        satPolarizacion: String
    ) -> Unit
) {
    val esEdicion = pautaExistente != null
    val fechaActual = remember { SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date()) }

    var titulo by remember { mutableStateOf(pautaExistente?.titulo ?: "") }
    var ubicacion by remember { mutableStateOf(pautaExistente?.ubicacion ?: "") }
    var personal by remember { mutableStateOf(pautaExistente?.personalAsignado ?: "") }
    var satNombre by remember { mutableStateOf(pautaExistente?.sateliteNombre ?: "Venesat-1") }
    var satFrec by remember { mutableStateOf(pautaExistente?.sateliteFrecuencia ?: "3840 MHz") }
    var satPol by remember { mutableStateOf(pautaExistente?.satelitePolarizacion ?: "Horizontal (H)") }
    var fecha by remember { mutableStateOf(pautaExistente?.fecha ?: fechaActual) }
    var hora by remember { mutableStateOf(pautaExistente?.hora ?: "10:00") }

    var mostrarMapa by remember { mutableStateOf(false) }
    var mostrarPersonal by remember { mutableStateOf(false) }

    val coloresCampo = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = MippciAmber,
        unfocusedBorderColor = SlateSurfaceVariant,
        focusedTextColor = TextLight,
        unfocusedTextColor = TextLight
    )

    Dialog(onDismissRequest = onDismiss) {
        Card(
            modifier = Modifier.fillMaxWidth().fillMaxHeight(0.9f),
            colors = CardDefaults.cardColors(containerColor = SlateSurface),
            shape = RoundedCornerShape(24.dp)
        ) {
            Column(
                modifier = Modifier.padding(24.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text(
                    text = if (esEdicion) "MODIFICAR PAUTA DE TRANSMISIÓN" else "REGISTRAR NUEVA PAUTA",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = MippciAmber
                )

                OutlinedTextField(
                    value = titulo,
                    onValueChange = { titulo = it },
                    label = { Text("Título del Evento") },
                    colors = coloresCampo,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("dialog_title_input")
                )

                // Campo de ubicación con botón para abrir el asistente georreferenciado
                OutlinedTextField(
                    value = ubicacion,
                    onValueChange = { ubicacion = it },
                    label = { Text("Ubicación / Georreferencia") },
                    trailingIcon = {
                        IconButton(onClick = { mostrarMapa = true }, modifier = Modifier.testTag("trigger_maps_button")) {
                            Icon(Icons.Default.Map, contentDescription = "Georreferenciar", tint = MippciAmber)
                        }
                    },
                    placeholder = { Text("Escriba o toque el mapa...", fontSize = 11.sp, color = TextMuted) },
                    colors = coloresCampo,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("dialog_location_input")
                )

                // Campo de cuadrilla con botón para elegir personal real de la base de datos
                OutlinedTextField(
                    value = personal,
                    onValueChange = { personal = it },
                    label = { Text("Personal Técnico Asignado") },
                    trailingIcon = {
                        IconButton(onClick = { mostrarPersonal = true }, modifier = Modifier.testTag("trigger_staff_button")) {
                            Icon(Icons.Default.People, contentDescription = "Seleccionar personal", tint = MippciAmber)
                        }
                    },
                    placeholder = { Text("Toque el icono para seleccionar personal...", fontSize = 11.sp, color = TextMuted) },
                    colors = coloresCampo,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("dialog_personal_input")
                )

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = fecha,
                        onValueChange = { fecha = it },
                        label = { Text("Fecha (AAAA-MM-DD)") },
                        colors = coloresCampo,
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = hora,
                        onValueChange = { hora = it },
                        label = { Text("Hora (HH:MM)") },
                        colors = coloresCampo,
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }

                Text(
                    text = "PARÁMETROS SATELITALES",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = MippciLightBlue
                )

                OutlinedTextField(
                    value = satNombre,
                    onValueChange = { satNombre = it },
                    label = { Text("Nombre del Satélite") },
                    colors = coloresCampo,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = satFrec,
                        onValueChange = { satFrec = it },
                        label = { Text("Frecuencia") },
                        colors = coloresCampo,
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = satPol,
                        onValueChange = { satPol = it },
                        label = { Text("Polarización") },
                        colors = coloresCampo,
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }

                Spacer(modifier = Modifier.height(6.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onDismiss) {
                        Text("CANCELAR", color = TextMuted)
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = {
                            if (titulo.isNotBlank() && ubicacion.isNotBlank()) {
                                onGuardar(
                                    titulo.trim(),
                                    fecha.trim(),
                                    hora.trim(),
                                    ubicacion.trim(),
                                    personal.trim(),
                                    satNombre.trim(),
                                    satFrec.trim(),
                                    satPol.trim()
                                )
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = MippciAmber),
                        enabled = titulo.isNotBlank() && ubicacion.isNotBlank()
                    ) {
                        Text(
                            text = if (esEdicion) "GUARDAR CAMBIOS" else "REGISTRAR",
                            color = Color.Black,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }

    if (mostrarMapa) {
        DialogoGeorreferencia(
            ubicacionInicial = ubicacion,
            onDismiss = { mostrarMapa = false },
            onUbicacionSeleccionada = { direccion ->
                ubicacion = direccion
                mostrarMapa = false
            }
        )
    }

    if (mostrarPersonal) {
        DialogoSelectorPersonal(
            seleccionActual = personal,
            allUsers = allUsers,
            onDismiss = { mostrarPersonal = false },
            onConfirmarPersonal = { seleccionados ->
                personal = seleccionados
                mostrarPersonal = false
            }
        )
    }
}

// =============================================================================
// DIÁLOGO 2: ASISTENTE DE GEORREFERENCIACIÓN CON MAPA GRATUITO REAL (LEAFLET)
// =============================================================================
@Composable
private fun DialogoGeorreferencia(
    ubicacionInicial: String,
    onDismiss: () -> Unit,
    onUbicacionSeleccionada: (String) -> Unit
) {
    val scope = rememberCoroutineScope()
    val puntosBase = GeocoderService.SITIOS_FRECUENTES

    var puntoSeleccionado by remember {
        mutableStateOf(
            puntosBase.find { ubicacionInicial.contains(it.nombre, ignoreCase = true) } ?: puntosBase.first()
        )
    }
    var filtro by remember { mutableStateOf("") }
    var capaMapa by remember { mutableStateOf("calles") }
    var buscando by remember { mutableStateOf(false) }

    val puntosFiltrados = remember(filtro) {
        puntosBase.filter {
            it.nombre.contains(filtro, ignoreCase = true) || it.direccion.contains(filtro, ignoreCase = true)
        }
    }

    Dialog(onDismissRequest = onDismiss) {
        Card(
            modifier = Modifier.fillMaxWidth().fillMaxHeight(0.88f),
            colors = CardDefaults.cardColors(containerColor = SlateSurface),
            shape = RoundedCornerShape(24.dp),
            border = BorderStroke(1.5.dp, MippciLightBlue)
        ) {
            Column(modifier = Modifier.padding(20.dp).fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Default.Map, contentDescription = null, tint = MippciLightBlue)
                        Text("SELECCIONAR UBICACIÓN", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Black), color = TextLight)
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "Cerrar", tint = TextMuted)
                    }
                }

                // Buscador conectado a Nominatim (OpenStreetMap gratuito)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = filtro,
                        onValueChange = { filtro = it },
                        placeholder = { Text("Buscar ciudad o dirección...", fontSize = 12.sp, color = TextMuted) },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = TextMuted) },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = MippciLightBlue,
                            unfocusedBorderColor = SlateSurfaceVariant,
                            focusedTextColor = TextLight,
                            unfocusedTextColor = TextLight
                        ),
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        onClick = {
                            if (filtro.isNotBlank()) {
                                buscando = true
                                scope.launch {
                                    val encontrada = GeocoderService.buscarUbicacion(filtro)
                                    buscando = false
                                    if (encontrada != null) {
                                        puntoSeleccionado = encontrada
                                    }
                                }
                            }
                        },
                        enabled = !buscando && filtro.isNotBlank(),
                        colors = ButtonDefaults.buttonColors(containerColor = MippciLightBlue),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.height(52.dp)
                    ) {
                        if (buscando) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), color = Color.White, strokeWidth = 2.dp)
                        } else {
                            Text("IR", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }
                    }
                }

                // Mapa interactivo real donde el coordinador puede hacer zoom o tocar cualquier punto
                MapaInteractivoGratuito(
                    latitud = puntoSeleccionado.lat,
                    longitud = puntoSeleccionado.lon,
                    tituloPin = puntoSeleccionado.nombre,
                    capaActiva = capaMapa,
                    onCambiarCapa = { capaMapa = it },
                    onTocarMapa = { lat, lon ->
                        puntoSeleccionado = UbicacionGeografica(
                            nombre = filtro.ifBlank { "Punto seleccionado" },
                            direccion = "GPS: ${String.format(Locale.US, "%.5f", lat)}, ${String.format(Locale.US, "%.5f", lon)}",
                            lat = lat,
                            lon = lon
                        )
                    },
                    modifier = Modifier.fillMaxWidth().height(210.dp)
                )

                LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(puntosFiltrados) { sitio ->
                        val seleccionado = puntoSeleccionado.nombre == sitio.nombre
                        Card(
                            modifier = Modifier.fillMaxWidth().clickable { puntoSeleccionado = sitio },
                            colors = CardDefaults.cardColors(containerColor = if (seleccionado) SlateSurfaceVariant else SlateSurface),
                            border = BorderStroke(1.dp, if (seleccionado) MippciLightBlue else Color.Transparent)
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = if (seleccionado) Icons.Default.LocationOn else Icons.Default.Place,
                                    contentDescription = null,
                                    tint = if (seleccionado) StatusRed else MippciAmber,
                                    modifier = Modifier.size(20.dp)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(sitio.nombre, style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold), color = TextLight)
                                    Text(sitio.direccion, style = MaterialTheme.typography.labelSmall, color = TextMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = onDismiss, modifier = Modifier.weight(1f)) {
                        Text("CANCELAR", color = TextLight)
                    }
                    Button(
                        onClick = {
                            val salida = "${puntoSeleccionado.nombre} - ${puntoSeleccionado.direccion}"
                            onUbicacionSeleccionada(salida)
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = MippciLightBlue),
                        modifier = Modifier.weight(1.4f).testTag("confirm_map_selection")
                    ) {
                        Icon(Icons.Default.Check, contentDescription = null, tint = Color.White)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("USAR UBICACIÓN", color = Color.White, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

// =============================================================================
// DIÁLOGO 3: SELECTOR DE CUADRILLA (CONECTADO AL PERSONAL REAL SINCRONIZADO)
// =============================================================================
@Composable
private fun DialogoSelectorPersonal(
    seleccionActual: String,
    allUsers: List<UserEntity>,
    onDismiss: () -> Unit,
    onConfirmarPersonal: (String) -> Unit
) {
    // Usa exclusivamente funcionarios reales aprobados en la base de datos (sin listas falsas)
    val personalDisponible = remember(allUsers) {
        allUsers
            .filter { it.rol != "Pendiente" }
            .map { "${it.username} (${it.rol})" }
            .sorted()
    }

    val seleccionados = remember(seleccionActual, personalDisponible) {
        mutableStateListOf<String>().apply {
            personalDisponible.forEach { trabajador ->
                val nombreLimpio = trabajador.substringBefore(" (").trim()
                if (seleccionActual.contains(trabajador) || seleccionActual.contains(nombreLimpio)) {
                    add(trabajador)
                }
            }
        }
    }

    var filtro by remember { mutableStateOf("") }
    val filtrados = personalDisponible.filter { it.contains(filtro, ignoreCase = true) }

    Dialog(onDismissRequest = onDismiss) {
        Card(
            modifier = Modifier.fillMaxWidth().fillMaxHeight(0.85f),
            colors = CardDefaults.cardColors(containerColor = SlateSurface),
            shape = RoundedCornerShape(24.dp),
            border = BorderStroke(1.5.dp, MippciAmber)
        ) {
            Column(modifier = Modifier.padding(20.dp).fillMaxSize(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Default.People, contentDescription = null, tint = MippciAmber)
                        Column {
                            Text("PERSONAL REGISTRADO", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Black), color = TextLight)
                            Text("Seleccione los integrantes de la cuadrilla", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                        }
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "Cerrar", tint = TextMuted)
                    }
                }

                OutlinedTextField(
                    value = filtro,
                    onValueChange = { filtro = it },
                    placeholder = { Text("Filtrar por nombre o rol...", fontSize = 12.sp, color = TextMuted) },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = TextMuted) },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = MippciAmber,
                        unfocusedBorderColor = SlateSurfaceVariant,
                        focusedTextColor = TextLight,
                        unfocusedTextColor = TextLight
                    ),
                    modifier = Modifier.fillMaxWidth()
                )

                LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(filtrados) { trabajador ->
                        val marcado = trabajador in seleccionados
                        Card(
                            modifier = Modifier.fillMaxWidth().clickable {
                                if (marcado) seleccionados.remove(trabajador) else seleccionados.add(trabajador)
                            },
                            colors = CardDefaults.cardColors(
                                containerColor = if (marcado) SlateSurfaceVariant else SlateSurface.copy(alpha = 0.5f)
                            ),
                            border = BorderStroke(1.dp, if (marcado) MippciAmber else SlateSurfaceVariant)
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Checkbox(
                                    checked = marcado,
                                    onCheckedChange = { checked ->
                                        if (checked) {
                                            if (trabajador !in seleccionados) seleccionados.add(trabajador)
                                        } else {
                                            seleccionados.remove(trabajador)
                                        }
                                    },
                                    colors = CheckboxDefaults.colors(
                                        checkedColor = MippciAmber,
                                        uncheckedColor = TextMuted,
                                        checkmarkColor = Color.Black
                                    )
                                )
                                Text(
                                    text = trabajador,
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        fontWeight = if (marcado) FontWeight.Bold else FontWeight.Normal
                                    ),
                                    color = if (marcado) TextLight else TextMuted,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = onDismiss, modifier = Modifier.weight(1f)) {
                        Text("CANCELAR", color = TextLight)
                    }
                    Button(
                        onClick = { onConfirmarPersonal(seleccionados.joinToString(", ")) },
                        colors = ButtonDefaults.buttonColors(containerColor = MippciAmber),
                        modifier = Modifier.weight(1.5f).testTag("confirm_staff_selection")
                    ) {
                        Icon(Icons.Default.Check, contentDescription = null, tint = Color.Black)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("ASIGNAR (${seleccionados.size})", color = Color.Black, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

// =============================================================================
// DIÁLOGO 4: CONVOCATORIA REAL POR WHATSAPP (GRUPAL, COLA GUIADA E INDIVIDUAL)
// =============================================================================
private data class ConvocadoInfo(
    val nombre: String,
    val rol: String,
    val telefono: String
)

/**
 * Modal para despachar convocatorias reales por WhatsApp a todos los asignados a una pauta.
 *
 * Ofrece tres modos reales de envío:
 * 1. Envío a todos (Grupo / selección múltiple en WhatsApp con 1 botón).
 * 2. Cola guiada uno por uno (abre el chat directo de cada convocado y marca cuáles ya se enviaron).
 * 3. Envío individual tocando el botón verde de WhatsApp en cada tarjeta.
 */
@Composable
fun DialogoConvocarPersonal(
    pauta: PautaEntity,
    allUsers: List<UserEntity>,
    onDismiss: () -> Unit,
    onRegistrarEnvio: (String) -> Unit
) {
    val context = LocalContext.current
    var mensajeEstado by remember { mutableStateOf("") }
    // Lleva el registro en pantalla de qué convocados ya recibieron su WhatsApp en esta sesión
    val enviados = remember { mutableStateListOf<String>() }

    // Construye la lista estructurada de convocados cruzando sus nombres con la base de usuarios
    val convocados = remember(pauta.personalAsignado, allUsers) {
        pauta.personalAsignado
            .split(",")
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .map { nombreCrudo ->
                val nombreLimpio = nombreCrudo.substringBefore("(").trim()
                val usuario = allUsers.find { it.username.equals(nombreLimpio, ignoreCase = true) }
                ConvocadoInfo(
                    nombre = nombreLimpio,
                    rol = usuario?.rol ?: nombreCrudo.substringAfter("(", "").substringBefore(")").ifBlank { "Técnico" },
                    telefono = usuario?.telefono.orEmpty()
                )
            }
    }

    val conTelefono = convocados.filter { it.telefono.isNotBlank() }
    val pendientesConTelefono = conTelefono.filter { it.nombre !in enviados }

    /** Genera el mensaje oficial personalizado para un funcionario específico. */
    fun construirMensajeIndividual(persona: ConvocadoInfo): String {
        return "📢 *CONVOCATORIA OFICIAL MIPPCI*\n\n" +
            "Estimado(a) *${persona.nombre}* (${persona.rol}), ha sido convocado(a) a la siguiente cobertura:\n\n" +
            "🎥 *Pauta:* ${pauta.titulo}\n" +
            "📅 *Fecha:* ${pauta.fecha}\n" +
            "⏰ *Hora:* ${pauta.hora}\n" +
            "📍 *Ubicación:* ${pauta.ubicacion}\n" +
            "📡 *Satélite:* ${pauta.sateliteNombre} (${pauta.sateliteFrecuencia} / ${pauta.satelitePolarizacion})\n\n" +
            "Por favor confirme recepción y disponibilidad."
    }

    /** Genera el mensaje consolidado con la lista completa de convocados para enviar a un grupo o varios chats. */
    fun construirMensajeTodos(): String {
        val listaPersonal = convocados.joinToString("\n") { c ->
            val tel = if (c.telefono.isNotBlank()) " (${c.telefono})" else ""
            "• ${c.nombre} — ${c.rol}$tel"
        }
        return "📢 *CONVOCATORIA GENERAL DE TRANSMISIÓN MIPPCI*\n\n" +
            "🎥 *Pauta:* ${pauta.titulo}\n" +
            "📅 *Fecha:* ${pauta.fecha}\n" +
            "⏰ *Hora:* ${pauta.hora}\n" +
            "📍 *Ubicación:* ${pauta.ubicacion}\n" +
            "📡 *Satélite:* ${pauta.sateliteNombre} (${pauta.sateliteFrecuencia} / ${pauta.satelitePolarizacion})\n\n" +
            "👥 *Personal Convocado:*\n$listaPersonal\n\n" +
            "Por favor confirmar recepción y salida a sitio."
    }

    /** Abre el chat directo de WhatsApp de un funcionario específico y lo marca como enviado. */
    fun enviarWhatsAppIndividual(persona: ConvocadoInfo) {
        if (persona.telefono.isBlank()) {
            mensajeEstado = "${persona.nombre} no tiene número telefónico registrado."
            return
        }
        val telFormateado = MippciConstants.formatearNumeroWhatsApp(persona.telefono)
        val textoCodificado = URLEncoder.encode(construirMensajeIndividual(persona), "UTF-8")
        val uriWhatsApp = Uri.parse("https://api.whatsapp.com/send?phone=$telFormateado&text=$textoCodificado")
        try {
            val intent = Intent(Intent.ACTION_VIEW, uriWhatsApp)
            context.startActivity(intent)
            if (persona.nombre !in enviados) enviados.add(persona.nombre)
            onRegistrarEnvio("WhatsApp directo abierto para ${persona.nombre} (${persona.telefono}).")
            mensajeEstado = "Chat de WhatsApp abierto para ${persona.nombre} (${enviados.size}/${conTelefono.size})."
        } catch (e: Exception) {
            mensajeEstado = "No se pudo abrir WhatsApp: ${e.localizedMessage}"
        }
    }

    /**
     * Abre WhatsApp directamente con el mensaje completo para enviarlo en un toque al grupo
     * de transmisiones o seleccionar múltiples convocados a la vez.
     */
    fun enviarWhatsAppATodos() {
        val mensajeGrupal = construirMensajeTodos()
        val pm = context.packageManager
        val paqueteWhatsApp = listOf("com.whatsapp", "com.whatsapp.w4b").firstOrNull { pkg ->
            try {
                pm.getPackageInfo(pkg, 0)
                true
            } catch (_: Exception) {
                false
            }
        }

        try {
            if (paqueteWhatsApp != null) {
                // Abre directamente la pantalla de selección múltiple / grupos dentro de WhatsApp
                val intentWa = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    setPackage(paqueteWhatsApp)
                    putExtra(Intent.EXTRA_TEXT, mensajeGrupal)
                }
                context.startActivity(intentWa)
            } else {
                // Respaldo si WhatsApp no está instalado (ej. emulador): abre WhatsApp Web o selector compartir
                val intentCompartir = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_TEXT, mensajeGrupal)
                }
                context.startActivity(Intent.createChooser(intentCompartir, "Enviar convocatoria a todos vía WhatsApp..."))
            }
            convocados.forEach { if (it.nombre !in enviados) enviados.add(it.nombre) }
            onRegistrarEnvio("Convocatoria masiva enviada por WhatsApp para ${convocados.size} funcionario(s).")
            mensajeEstado = "WhatsApp abierto para enviar a todos los convocados."
        } catch (e: Exception) {
            mensajeEstado = "Error al abrir WhatsApp: ${e.localizedMessage}"
        }
    }

    Dialog(onDismissRequest = onDismiss) {
        Card(
            modifier = Modifier.fillMaxWidth().fillMaxHeight(0.86f),
            colors = CardDefaults.cardColors(containerColor = SlateSurface),
            shape = RoundedCornerShape(24.dp)
        ) {
            Column(modifier = Modifier.padding(22.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "CONVOCATORIA WHATSAPP",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = MippciAmber
                    )
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "Cerrar", tint = TextMuted)
                    }
                }

                Text(
                    text = "Pauta: ${pauta.titulo}",
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = TextLight
                )
                HorizontalDivider(color = SlateSurfaceVariant)

                if (mensajeEstado.isNotBlank()) {
                    Text(
                        text = mensajeEstado,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = StatusGreenLight,
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(StatusGreen.copy(alpha = 0.14f), RoundedCornerShape(8.dp))
                            .padding(8.dp)
                    )
                }

                if (convocados.isEmpty()) {
                    Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                        Text("Esta pauta no tiene personal asignado aún.", color = TextMuted, style = MaterialTheme.typography.bodySmall)
                    }
                } else {
                    LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(convocados) { persona ->
                            val yaEnviado = persona.nombre in enviados
                            Card(
                                colors = CardDefaults.cardColors(
                                    containerColor = if (yaEnviado) StatusGreen.copy(alpha = 0.14f) else SlateSurfaceVariant
                                ),
                                border = if (yaEnviado) BorderStroke(1.dp, StatusGreen.copy(alpha = 0.6f)) else null,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp).fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            Text(persona.nombre, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold), color = TextLight)
                                            if (yaEnviado) {
                                                Text("✓ ENVIADO", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold, fontSize = 9.sp), color = StatusGreenLight)
                                            }
                                        }
                                        Text("Rol: ${persona.rol}", style = MaterialTheme.typography.bodySmall, color = TextMuted)
                                        Text(
                                            text = if (persona.telefono.isNotBlank()) "Telf: ${persona.telefono}" else "Sin teléfono registrado",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (persona.telefono.isNotBlank()) MippciLightBlue else StatusRed
                                        )
                                    }

                                    IconButton(
                                        onClick = { enviarWhatsAppIndividual(persona) },
                                        modifier = Modifier
                                            .background(if (yaEnviado) StatusGreen else Color(0xFF25D366), CircleShape)
                                            .size(36.dp)
                                    ) {
                                        Icon(
                                            imageVector = if (yaEnviado) Icons.Default.Check else Icons.Default.Send,
                                            contentDescription = "Enviar WhatsApp",
                                            tint = Color.White,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // BOTÓN PRINCIPAL: Envía por WhatsApp a todos (grupo o selección múltiple en 1 toque)
                    Button(
                        onClick = { enviarWhatsAppATodos() },
                        modifier = Modifier.fillMaxWidth().height(46.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF25D366)),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Default.Send, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "ENVIAR WHATSAPP A TODOS (${convocados.size})",
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp
                        )
                    }

                    // BOTÓN SECUNDARIO: Cola guiada chat por chat (útil si no están en un grupo común)
                    if (conTelefono.isNotEmpty()) {
                        val siguiente = pendientesConTelefono.firstOrNull()
                        OutlinedButton(
                            onClick = {
                                if (siguiente != null) {
                                    enviarWhatsAppIndividual(siguiente)
                                } else {
                                    // Reinicia la cola si ya se enviaron todos y el usuario quiere reenviar
                                    enviados.clear()
                                    conTelefono.firstOrNull()?.let { enviarWhatsAppIndividual(it) }
                                }
                            },
                            modifier = Modifier.fillMaxWidth().height(42.dp),
                            border = BorderStroke(1.dp, MippciAmber),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text(
                                text = if (siguiente != null) {
                                    "CHAT DIRECTO SIGUIENTE: ${siguiente.nombre} (${enviados.size}/${conTelefono.size})"
                                } else {
                                    "✓ TODOS ENVIADOS (${conTelefono.size}/${conTelefono.size}) — REENVIAR"
                                },
                                color = MippciAmber,
                                fontWeight = FontWeight.Bold,
                                fontSize = 11.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

// =============================================================================
// DIÁLOGO 5: CREACIÓN DIRECTA DE USUARIOS POR EL ADMINISTRADOR
// =============================================================================
/**
 * Formulario modal para que el administrador dé de alta nuevos funcionarios ya activos
 * con su rol asignado y sincronización inmediata hacia Supabase.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DialogoCrearUsuario(
    onDismiss: () -> Unit,
    onCrearUsuario: (
        nombre: String,
        apellido: String,
        cedula: String,
        telefono: String,
        contrasena: String,
        rol: String,
        onExito: () -> Unit,
        onError: (String) -> Unit
    ) -> Unit
) {
    var nombre by remember { mutableStateOf("") }
    var apellido by remember { mutableStateOf("") }
    var cedula by remember { mutableStateOf("") }
    var telefono by remember { mutableStateOf("") }
    var contrasena by remember { mutableStateOf("") }
    var rolSeleccionado by remember { mutableStateOf(MippciConstants.ROLES_INSTITUCIONALES.first()) }
    var menuRolAbierto by remember { mutableStateOf(false) }
    var mensajeError by remember { mutableStateOf<String?>(null) }

    val coloresCampo = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = MippciAmber,
        unfocusedBorderColor = SlateSurfaceVariant,
        focusedTextColor = TextLight,
        unfocusedTextColor = TextLight
    )

    Dialog(onDismissRequest = onDismiss) {
        Card(
            modifier = Modifier.fillMaxWidth().fillMaxHeight(0.88f),
            colors = CardDefaults.cardColors(containerColor = SlateSurface),
            shape = RoundedCornerShape(24.dp),
            border = BorderStroke(1.dp, MippciAmber.copy(alpha = 0.5f))
        ) {
            Column(
                modifier = Modifier.padding(24.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "CREAR NUEVO USUARIO",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = MippciAmber
                    )
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "Cerrar", tint = TextMuted)
                    }
                }

                Text(
                    text = "El funcionario quedará activo de inmediato en todos los dispositivos conectados.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextMuted
                )

                OutlinedTextField(
                    value = nombre,
                    onValueChange = { nombre = it; mensajeError = null },
                    label = { Text("Nombre") },
                    colors = coloresCampo,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = apellido,
                    onValueChange = { apellido = it; mensajeError = null },
                    label = { Text("Apellido") },
                    colors = coloresCampo,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = cedula,
                    onValueChange = { cedula = it; mensajeError = null },
                    label = { Text("Cédula (ej: V-12345678)") },
                    colors = coloresCampo,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = telefono,
                    onValueChange = { telefono = it; mensajeError = null },
                    label = { Text("Teléfono (ej: 04121234567)") },
                    colors = coloresCampo,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = contrasena,
                    onValueChange = { contrasena = it; mensajeError = null },
                    label = { Text("Contraseña inicial") },
                    colors = coloresCampo,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                // Selector desplegable del cargo / rol oficial
                ExposedDropdownMenuBox(
                    expanded = menuRolAbierto,
                    onExpandedChange = { menuRolAbierto = !menuRolAbierto },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    OutlinedTextField(
                        value = rolSeleccionado,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Rol / Cargo") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = menuRolAbierto) },
                        colors = coloresCampo,
                        modifier = Modifier.fillMaxWidth().menuAnchor()
                    )
                    ExposedDropdownMenu(
                        expanded = menuRolAbierto,
                        onDismissRequest = { menuRolAbierto = false },
                        modifier = Modifier
                            .background(SlateSurface)
                            .border(1.dp, SlateSurfaceVariant, RoundedCornerShape(8.dp))
                    ) {
                        MippciConstants.ROLES_INSTITUCIONALES.forEach { rol ->
                            DropdownMenuItem(
                                text = { Text(rol, color = TextLight) },
                                onClick = {
                                    rolSeleccionado = rol
                                    menuRolAbierto = false
                                }
                            )
                        }
                    }
                }

                mensajeError?.let {
                    Text(it, color = MippciRed, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold)
                }

                Spacer(modifier = Modifier.height(4.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onDismiss) {
                        Text("CANCELAR", color = TextMuted)
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = {
                            if (nombre.isBlank() || apellido.isBlank() || cedula.isBlank() ||
                                telefono.isBlank() || contrasena.isBlank()
                            ) {
                                mensajeError = "Complete todos los campos obligatorios."
                                return@Button
                            }
                            onCrearUsuario(
                                nombre,
                                apellido,
                                cedula,
                                telefono,
                                contrasena,
                                rolSeleccionado,
                                {},
                                { err -> mensajeError = err }
                            )
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = MippciAmber)
                    ) {
                        Text("CREAR USUARIO", color = Color.Black, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}
