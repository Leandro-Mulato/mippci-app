package com.mippci.transmisiones.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.mippci.transmisiones.data.EstadoSincronizacion
import com.mippci.transmisiones.data.SupabaseCredentials
import com.mippci.transmisiones.ui.theme.*

/**
 * Componentes reutilizables de interfaz relacionados con la sincronización en la nube (Supabase).
 *
 * Incluye:
 * - [IndicadorEstadoNube]: insignia compacta que muestra en tiempo real si el APK está sincronizado,
 *   en modo offline o pendiente de configurar.
 * - [DialogoConfigurarSupabase]: ventana modal para ingresar o actualizar la URL y clave pública
 *   de Supabase directamente desde el teléfono, validando la conexión en vivo.
 */

/**
 * Insignia visual compacta del estado de sincronización con Supabase.
 * Al tocarla puede abrir el diálogo de configuración o forzar una sincronización manual.
 */
@Composable
fun IndicadorEstadoNube(
    estado: EstadoSincronizacion,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val (texto, color, icono) = when (estado) {
        EstadoSincronizacion.SINCRONIZADO -> Triple("Nube OK", StatusGreenLight, Icons.Default.CloudDone)
        EstadoSincronizacion.SINCRONIZANDO -> Triple("Sync...", MippciLightBlue, Icons.Default.CloudSync)
        EstadoSincronizacion.SIN_CONEXION -> Triple("Offline", MippciAmber, Icons.Default.CloudOff)
        EstadoSincronizacion.SIN_CONFIGURAR -> Triple("Config. Nube", MippciAmber, Icons.Default.Settings)
        EstadoSincronizacion.ERROR -> Triple("Error Nube", MippciRed, Icons.Default.ErrorOutline)
    }

    Surface(
        color = color.copy(alpha = 0.16f),
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, color.copy(alpha = 0.5f)),
        modifier = modifier.clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = icono,
                contentDescription = texto,
                tint = color,
                modifier = Modifier.size(14.dp)
            )
            Text(
                text = texto,
                color = color,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontWeight = FontWeight.Bold,
                    fontSize = 10.sp
                )
            )
        }
    }
}

/**
 * Diálogo modal para conectar el APK a un proyecto Supabase PostgreSQL.
 * Permite probar las credenciales en tiempo real antes de guardarlas en el dispositivo.
 */
@Composable
fun DialogoConfigurarSupabase(
    credencialesActuales: SupabaseCredentials,
    mensajeDiagnostico: String?,
    onDismiss: () -> Unit,
    onGuardarYProbar: (
        url: String,
        anonKey: String,
        onExito: () -> Unit,
        onError: (String) -> Unit
    ) -> Unit
) {
    var url by remember {
        mutableStateOf(
            if (credencialesActuales.url.contains("TU-PROYECTO")) "" else credencialesActuales.url
        )
    }
    var anonKey by remember {
        mutableStateOf(
            if (credencialesActuales.anonKey.contains("TU_CLAVE")) "" else credencialesActuales.anonKey
        )
    }
    var probando by remember { mutableStateOf(false) }
    var mensajeError by remember { mutableStateOf(mensajeDiagnostico) }

    Dialog(onDismissRequest = { if (!probando) onDismiss() }) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = SlateSurface),
            shape = RoundedCornerShape(24.dp),
            border = BorderStroke(1.dp, MippciLightBlue.copy(alpha = 0.5f))
        ) {
            Column(
                modifier = Modifier
                    .padding(20.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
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
                        Icon(Icons.Default.Cloud, contentDescription = null, tint = MippciLightBlue)
                        Text(
                            text = "CONEXIÓN SUPABASE",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = TextLight
                        )
                    }
                    IconButton(onClick = { if (!probando) onDismiss() }) {
                        Icon(Icons.Default.Close, contentDescription = "Cerrar", tint = TextMuted)
                    }
                }

                Text(
                    text = "Ingrese la URL y la clave pública (anon key) de su proyecto Supabase para sincronizar todos los APKs instalados en tiempo real.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextMuted
                )

                OutlinedTextField(
                    value = url,
                    onValueChange = { url = it; mensajeError = null },
                    label = { Text("Project URL") },
                    placeholder = { Text("https://xxxxx.supabase.co", fontSize = 12.sp) },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = MippciLightBlue,
                        unfocusedBorderColor = SlateSurfaceVariant,
                        focusedTextColor = TextLight,
                        unfocusedTextColor = TextLight
                    ),
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = anonKey,
                    onValueChange = { anonKey = it; mensajeError = null },
                    label = { Text("Publishable / Anon Key") },
                    placeholder = { Text("sb_publishable_... o eyJhbGci...", fontSize = 12.sp) },
                    maxLines = 3,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = MippciLightBlue,
                        unfocusedBorderColor = SlateSurfaceVariant,
                        focusedTextColor = TextLight,
                        unfocusedTextColor = TextLight
                    ),
                    modifier = Modifier.fillMaxWidth()
                )

                if (!mensajeError.isNullOrBlank()) {
                    Text(
                        text = mensajeError!!,
                        style = MaterialTheme.typography.bodySmall,
                        color = MippciRed,
                        fontWeight = FontWeight.Bold
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        onClick = onDismiss,
                        enabled = !probando
                    ) {
                        Text("CANCELAR", color = TextMuted)
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = {
                            probando = true
                            mensajeError = null
                            onGuardarYProbar(
                                url,
                                anonKey,
                                {
                                    probando = false
                                    onDismiss()
                                },
                                { error ->
                                    probando = false
                                    mensajeError = error
                                }
                            )
                        },
                        enabled = !probando && url.isNotBlank() && anonKey.isNotBlank(),
                        colors = ButtonDefaults.buttonColors(containerColor = MippciLightBlue)
                    ) {
                        if (probando) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                color = Color.White,
                                strokeWidth = 2.dp
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                        }
                        Text(
                            text = if (probando) "PROBANDO..." else "CONECTAR",
                            color = Color.White,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}
