package com.mippci.transmisiones.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.mippci.transmisiones.data.MippciConstants
import com.mippci.transmisiones.data.PautaEntity
import com.mippci.transmisiones.data.UserEntity
import com.mippci.transmisiones.ui.theme.*
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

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
// DIÁLOGO 2: ASISTENTE DE GEORREFERENCIACIÓN PARA PAUTAS
// =============================================================================
private data class PuntoReferencia(
    val nombre: String,
    val direccion: String,
    val lat: Double,
    val lon: Double,
    val relX: Float,
    val relY: Float
)

@Composable
private fun DialogoGeorreferencia(
    ubicacionInicial: String,
    onDismiss: () -> Unit,
    onUbicacionSeleccionada: (String) -> Unit
) {
    val puntosBase = remember {
        listOf(
            PuntoReferencia("Palacio de Miraflores", "Av. Urdaneta, Caracas", 10.5103, -66.9158, 0.30f, 0.40f),
            PuntoReferencia("Plaza Bolívar", "Casco Histórico, Caracas", 10.5061, -66.9146, 0.35f, 0.50f),
            PuntoReferencia("Sede UNETI", "Bellas Artes, Caracas", 10.5015, -66.8992, 0.60f, 0.60f),
            PuntoReferencia("Panteón Nacional", "Av. Panteón, Caracas", 10.5144, -66.9126, 0.42f, 0.22f),
            PuntoReferencia("Teatro Teresa Carreño", "Los Caobos, Caracas", 10.5002, -66.8981, 0.64f, 0.64f),
            PuntoReferencia("Sede VTV", "Los Ruices, Caracas", 10.4856, -66.8245, 0.88f, 0.85f),
            PuntoReferencia("Avenida Bolívar", "Parque Central, Caracas", 10.4998, -66.9015, 0.55f, 0.66f)
        )
    }

    var puntoSeleccionado by remember {
        mutableStateOf(puntosBase.find { ubicacionInicial.contains(it.nombre, ignoreCase = true) } ?: puntosBase.first())
    }
    var posicionPin by remember { mutableStateOf(Offset(puntoSeleccionado.relX, puntoSeleccionado.relY)) }
    var filtro by remember { mutableStateOf("") }

    val puntosFiltrados = remember(filtro) {
        val coincidencias = puntosBase.filter {
            it.nombre.contains(filtro, ignoreCase = true) || it.direccion.contains(filtro, ignoreCase = true)
        }
        if (filtro.isNotBlank() && coincidencias.none { it.nombre.equals(filtro, ignoreCase = true) }) {
            val h = abs(filtro.hashCode())
            val personalizado = PuntoReferencia(
                nombre = filtro.trim(),
                direccion = "${filtro.trim()}, Venezuela",
                lat = 10.4 + (h % 100) / 1000.0,
                lon = -66.8 + (h % 100) / 1000.0,
                relX = (h % 60 + 20) / 100f,
                relY = ((h / 2) % 60 + 20) / 100f
            )
            listOf(personalizado) + coincidencias
        } else {
            coincidencias
        }
    }

    Dialog(onDismissRequest = onDismiss) {
        Card(
            modifier = Modifier.fillMaxWidth().fillMaxHeight(0.85f),
            colors = CardDefaults.cardColors(containerColor = SlateSurface),
            shape = RoundedCornerShape(24.dp),
            border = BorderStroke(1.5.dp, MippciLightBlue)
        ) {
            Column(modifier = Modifier.padding(20.dp).fillMaxSize(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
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

                OutlinedTextField(
                    value = filtro,
                    onValueChange = { filtro = it },
                    placeholder = { Text("Buscar o escribir cualquier ciudad/sitio...", fontSize = 12.sp, color = TextMuted) },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = TextMuted) },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = MippciLightBlue,
                        unfocusedBorderColor = SlateSurfaceVariant,
                        focusedTextColor = TextLight,
                        unfocusedTextColor = TextLight
                    ),
                    modifier = Modifier.fillMaxWidth()
                )

                // Esquema interactivo táctil para apuntar coordenadas de referencia
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(170.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color(0xFF0F172A))
                        .border(1.dp, SlateSurfaceVariant, RoundedCornerShape(14.dp))
                ) {
                    Canvas(
                        modifier = Modifier
                            .fillMaxSize()
                            .pointerInput(Unit) {
                                detectTapGestures { offset ->
                                    val rx = (offset.x / size.width).coerceIn(0.05f, 0.95f)
                                    val ry = (offset.y / size.height).coerceIn(0.05f, 0.95f)
                                    posicionPin = Offset(rx, ry)
                                    val cercano = puntosBase.minByOrNull { (it.relX - rx) * (it.relX - rx) + (it.relY - ry) * (it.relY - ry) }
                                    if (cercano != null) {
                                        puntoSeleccionado = cercano.copy(
                                            lat = 10.5000 + (ry - 0.5) * 0.05,
                                            lon = -66.9000 + (rx - 0.5) * 0.05,
                                            relX = rx,
                                            relY = ry
                                        )
                                    }
                                }
                            }
                    ) {
                        val w = size.width
                        val h = size.height
                        for (i in 0..8) {
                            drawLine(Color(0xFF1E293B), Offset(w * i / 8f, 0f), Offset(w * i / 8f, h), 1f)
                            drawLine(Color(0xFF1E293B), Offset(0f, h * i / 8f), Offset(w, h * i / 8f), 1f)
                        }
                        val rio = Path().apply {
                            moveTo(0f, h * 0.78f)
                            quadraticTo(w * 0.45f, h * 0.82f, w * 0.65f, h * 0.65f)
                            lineTo(w, h * 0.55f)
                        }
                        drawPath(rio, Color(0xFF1D4ED8), style = Stroke(5f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f))))
                        puntosBase.forEach { p ->
                            drawCircle(MippciAmber.copy(alpha = 0.25f), 10f, Offset(p.relX * w, p.relY * h))
                            drawCircle(MippciAmber, 4f, Offset(p.relX * w, p.relY * h))
                        }
                        drawCircle(StatusRed, 8f, Offset(posicionPin.x * w, posicionPin.y * h))
                    }

                    Card(
                        modifier = Modifier.align(Alignment.BottomEnd).padding(8.dp),
                        colors = CardDefaults.cardColors(containerColor = SlateSurface.copy(alpha = 0.85f)),
                        shape = RoundedCornerShape(6.dp)
                    ) {
                        Text(
                            text = "GPS: ${String.format(Locale.US, "%.4f", puntoSeleccionado.lat)}, ${String.format(Locale.US, "%.4f", puntoSeleccionado.lon)}",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace, fontSize = 9.sp),
                            color = MippciAmber,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                        )
                    }
                }

                LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(puntosFiltrados) { sitio ->
                        val seleccionado = puntoSeleccionado.nombre == sitio.nombre
                        Card(
                            modifier = Modifier.fillMaxWidth().clickable {
                                puntoSeleccionado = sitio
                                posicionPin = Offset(sitio.relX, sitio.relY)
                            },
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
// DIÁLOGO 4: CONVOCATORIA DE PERSONAL POR WHATSAPP Y BOT CENTRAL
// =============================================================================
@Composable
fun DialogoConvocarPersonal(
    pauta: PautaEntity,
    allUsers: List<UserEntity>,
    onDismiss: () -> Unit,
    onConvocarBot: () -> Unit
) {
    val context = LocalContext.current
    var mensajeEstado by remember { mutableStateOf("") }
    val nombres = pauta.personalAsignado.split(",").map { it.trim() }.filter { it.isNotEmpty() }

    Dialog(onDismissRequest = onDismiss) {
        Card(
            modifier = Modifier.fillMaxWidth().fillMaxHeight(0.8f),
            colors = CardDefaults.cardColors(containerColor = SlateSurface),
            shape = RoundedCornerShape(24.dp)
        ) {
            Column(modifier = Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "CONVOCATORIA MIPPCI",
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
                        color = StatusGreen,
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(StatusGreen.copy(alpha = 0.12f), RoundedCornerShape(8.dp))
                            .padding(8.dp)
                    )
                }

                if (nombres.isEmpty()) {
                    Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                        Text("Esta pauta no tiene personal asignado aún.", color = TextMuted, style = MaterialTheme.typography.bodySmall)
                    }
                } else {
                    LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(nombres) { nombreCrudo ->
                            val nombreLimpio = nombreCrudo.substringBefore("(").trim()
                            val usuario = allUsers.find { it.username.equals(nombreLimpio, ignoreCase = true) }
                            val telefono = usuario?.telefono.orEmpty()
                            val rol = usuario?.rol ?: "Técnico"

                            Card(
                                colors = CardDefaults.cardColors(containerColor = SlateSurfaceVariant),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp).fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(nombreLimpio, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold), color = TextLight)
                                        Text("Rol: $rol", style = MaterialTheme.typography.bodySmall, color = TextMuted)
                                        Text(
                                            text = if (telefono.isNotBlank()) "Telf: $telefono" else "Sin teléfono registrado",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (telefono.isNotBlank()) MippciLightBlue else StatusRed
                                        )
                                    }

                                    IconButton(
                                        onClick = {
                                            if (telefono.isBlank()) {
                                                mensajeEstado = "$nombreLimpio no tiene teléfono registrado."
                                                return@IconButton
                                            }
                                            onConvocarBot()
                                            val telFormateado = MippciConstants.formatearNumeroWhatsApp(telefono)
                                            val texto = "📢 *CONVOCATORIA MIPPCI*\n\nEstimado(a) *$nombreLimpio*, ha sido convocado(a):\n" +
                                                "🎥 *Pauta:* ${pauta.titulo}\n📅 *Fecha:* ${pauta.fecha}\n⏰ *Hora:* ${pauta.hora}\n" +
                                                "📍 *Ubicación:* ${pauta.ubicacion}\n📡 *Satélite:* ${pauta.sateliteNombre} (${pauta.sateliteFrecuencia} / ${pauta.satelitePolarizacion})"
                                            try {
                                                val intent = Intent(
                                                    Intent.ACTION_VIEW,
                                                    Uri.parse("https://api.whatsapp.com/send?phone=$telFormateado&text=${URLEncoder.encode(texto, "UTF-8")}")
                                                )
                                                context.startActivity(intent)
                                                mensajeEstado = "Convocatoria enviada a $nombreLimpio."
                                            } catch (e: Exception) {
                                                mensajeEstado = "Error al abrir WhatsApp: ${e.localizedMessage}"
                                            }
                                        },
                                        modifier = Modifier.background(Color(0xFF25D366), CircleShape).size(36.dp)
                                    ) {
                                        Icon(Icons.Default.Send, contentDescription = "Enviar WhatsApp", tint = Color.White, modifier = Modifier.size(16.dp))
                                    }
                                }
                            }
                        }
                    }
                }

                Button(
                    onClick = {
                        onConvocarBot()
                        onDismiss()
                    },
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = SlateSurfaceVariant),
                    border = BorderStroke(1.dp, MippciLightBlue)
                ) {
                    Text("DESPACHAR TODOS AL BOT CENTRAL", color = MippciLightBlue, fontWeight = FontWeight.Bold)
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
