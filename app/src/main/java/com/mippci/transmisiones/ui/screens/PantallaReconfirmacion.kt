package com.mippci.transmisiones.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mippci.transmisiones.data.SesionManager
import com.mippci.transmisiones.ui.theme.*
import com.mippci.transmisiones.ui.viewmodel.MippciViewModel

/**
 * Pantalla de reconfirmación de contraseña al volver a entrar en la aplicación.
 *
 * Mantiene la sesión activa (y las notificaciones de pautas funcionando en segundo plano),
 * pero exige reconfirmar la contraseña del usuario para proteger el acceso a los datos.
 * Si se acumulan 5 intentos fallidos, el [MippciViewModel] cierra automáticamente la sesión.
 */
@Composable
fun PantallaReconfirmacion(
    viewModel: MippciViewModel,
    modifier: Modifier = Modifier
) {
    val nombreUsuario by viewModel.currentUserName.collectAsState()
    val rolUsuario by viewModel.currentUserRole.collectAsState()
    val intentosFallidos by viewModel.intentosFallidosReconfirmacion.collectAsState()

    var contrasena by remember { mutableStateOf("") }
    var mostrarContrasena by remember { mutableStateOf(false) }
    var mensajeError by remember { mutableStateOf<String?>(null) }

    val intentosRestantes = (SesionManager.MAX_INTENTOS_FALLIDOS - intentosFallidos).coerceAtLeast(0)

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(SlateBackground, Color(0xFF070B14)))),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .widthIn(max = 440.dp)
                .padding(vertical = 16.dp)
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            // Franja tricolor institucional
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(3.dp))
            ) {
                Box(modifier = Modifier.weight(1f).fillMaxHeight().background(Color(0xFFFFCC00)))
                Box(modifier = Modifier.weight(1f).fillMaxHeight().background(Color(0xFF0022AA)))
                Box(modifier = Modifier.weight(1f).fillMaxHeight().background(Color(0xFFCC0000)))
            }

            // Icono de escudo / bloqueo de seguridad
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(72.dp)
                    .clip(CircleShape)
                    .background(MippciAmber.copy(alpha = 0.16f))
            ) {
                Icon(
                    imageVector = Icons.Default.Security,
                    contentDescription = "Seguridad",
                    tint = MippciAmber,
                    modifier = Modifier.size(38.dp)
                )
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "RECONFIRMACIÓN DE ACCESO",
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.Black,
                        letterSpacing = 1.sp
                    ),
                    color = TextLight
                )
                Text(
                    text = "Tu sesión sigue activa para recibir notificaciones. Confirma tu contraseña para continuar.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextMuted,
                    textAlign = TextAlign.Center
                )
            }

            // Tarjeta con identidad del usuario activo y campo de contraseña
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = SlateSurface),
                shape = RoundedCornerShape(24.dp),
                border = BorderStroke(1.dp, SlateSurfaceVariant),
                elevation = CardDefaults.cardElevation(defaultElevation = 12.dp)
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(24.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    // Identidad de la sesión bloqueada
                    Surface(
                        color = SlateSurfaceVariant.copy(alpha = 0.55f),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(Icons.Default.Person, contentDescription = null, tint = MippciAmber)
                            Column {
                                Text(
                                    text = nombreUsuario,
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = TextLight
                                )
                                Text(
                                    text = rolUsuario.orEmpty(),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MippciLightBlue
                                )
                            }
                        }
                    }

                    // Campo de contraseña
                    OutlinedTextField(
                        value = contrasena,
                        onValueChange = { contrasena = it; mensajeError = null },
                        label = { Text("Contraseña de Seguridad") },
                        leadingIcon = { Icon(Icons.Default.Lock, contentDescription = null, tint = MippciAmber) },
                        visualTransformation = if (mostrarContrasena) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = {
                            TextButton(onClick = { mostrarContrasena = !mostrarContrasena }) {
                                Text(
                                    text = if (mostrarContrasena) "OCULTAR" else "MOSTRAR",
                                    color = MippciAmber,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = MippciAmber,
                            unfocusedBorderColor = SlateSurfaceVariant,
                            focusedLabelColor = MippciAmber,
                            unfocusedLabelColor = TextMuted,
                            focusedTextColor = TextLight,
                            unfocusedTextColor = TextLight
                        ),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    // Indicador de intentos restantes cuando ya hubo al menos un error
                    if (intentosFallidos > 0) {
                        Surface(
                            color = StatusRed.copy(alpha = 0.14f),
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, StatusRed.copy(alpha = 0.5f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = mensajeError
                                    ?: "Intentos fallidos: $intentosFallidos/${SesionManager.MAX_INTENTOS_FALLIDOS}. Quedan $intentosRestantes intentos antes de cerrar la sesión.",
                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                                color = MippciRed,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    } else if (mensajeError != null) {
                        Text(
                            text = mensajeError!!,
                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                            color = MippciRed
                        )
                    }

                    // Botón principal de desbloqueo
                    Button(
                        onClick = {
                            viewModel.reconfirmarContrasena(
                                contrasenaIngresada = contrasena,
                                onDesbloqueoExitoso = {
                                    contrasena = ""
                                    mensajeError = null
                                },
                                onError = { err ->
                                    contrasena = ""
                                    mensajeError = err
                                }
                            )
                        },
                        enabled = contrasena.isNotBlank(),
                        colors = ButtonDefaults.buttonColors(containerColor = MippciAmber),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().height(50.dp)
                    ) {
                        Text("DESBLOQUEAR ACCESO", color = Color.Black, fontWeight = FontWeight.Bold)
                    }

                    HorizontalDivider(color = SlateSurfaceVariant)

                    // Opción manual por si otro funcionario desea entrar con su cuenta
                    OutlinedButton(
                        onClick = { viewModel.cerrarSesion() },
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = TextMuted),
                        modifier = Modifier.fillMaxWidth().height(44.dp)
                    ) {
                        Text("CERRAR SESIÓN / CAMBIAR CUENTA", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}
