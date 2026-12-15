package com.mippci.transmisiones.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mippci.transmisiones.data.MippciConstants
import com.mippci.transmisiones.ui.components.DialogoConfigurarSupabase
import com.mippci.transmisiones.ui.components.IndicadorEstadoNube
import com.mippci.transmisiones.ui.theme.*
import com.mippci.transmisiones.ui.viewmodel.MippciViewModel
import java.net.URLEncoder

/**
 * Pantalla de acceso institucional de la aplicación MIPPCI.
 *
 * Gestiona tres flujos principales dentro de la misma vista:
 * 1. Inicio de sesión con validación de usuario, contraseña y estado de aprobación.
 * 2. Registro de nuevo personal (queda en estado "Pendiente" hasta aprobación del administrador).
 * 3. Recuperación de contraseña mediante código de verificación enviado por WhatsApp.
 *
 * Además incluye un acceso directo para configurar o verificar la conexión con Supabase.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LoginScreen(
    viewModel: MippciViewModel,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val usuarios by viewModel.allUsers.collectAsState()
    val estadoSync by viewModel.estadoSync.collectAsState()
    val mensajeSync by viewModel.mensajeSync.collectAsState()
    val avisoSeguridad by viewModel.avisoSeguridadLogin.collectAsState()

    // Control de vistas activas dentro de la pantalla de acceso
    var modoRegistro by remember { mutableStateOf(false) }
    var modoRecuperacion by remember { mutableStateOf(false) }
    var mostrarDialogoNube by remember { mutableStateOf(false) }

    // Sincronización silenciosa al mostrar el login para descargar nuevos usuarios aprobados
    LaunchedEffect(Unit) {
        viewModel.sincronizarConNube(silenciosa = true)
    }

    // Estado del formulario de inicio de sesión
    var nombreUsuario by remember { mutableStateOf(MippciConstants.USUARIO_ADMIN_DEFECTO) }
    var contrasena by remember { mutableStateOf("") }
    var mostrarContrasena by remember { mutableStateOf(false) }
    var errorLogin by remember { mutableStateOf<String?>(null) }
    var menuUsuariosAbierto by remember { mutableStateOf(false) }

    // Estado del formulario de registro de nuevo funcionario
    var regNombre by remember { mutableStateOf("") }
    var regApellido by remember { mutableStateOf("") }
    var regCedula by remember { mutableStateOf("") }
    var regTelefono by remember { mutableStateOf("") }
    var regContrasena by remember { mutableStateOf("") }
    var errorRegistro by remember { mutableStateOf<String?>(null) }
    var mensajeExitoRegistro by remember { mutableStateOf<String?>(null) }

    // Estado del flujo de recuperación de contraseña por WhatsApp
    var recUsuario by remember { mutableStateOf("") }
    var recTelefono by remember { mutableStateOf("") }
    var recCodigoIngresado by remember { mutableStateOf("") }
    var recCodigoGenerado by remember { mutableStateOf<String?>(null) }
    var recCodigoVerificado by remember { mutableStateOf(false) }
    var recNuevaContrasena by remember { mutableStateOf("") }
    var errorRecuperacion by remember { mutableStateOf<String?>(null) }
    var exitoRecuperacion by remember { mutableStateOf<String?>(null) }

    // Lista dinámica de funcionarios aprobados obtenida desde Room/Supabase
    val personalActivo = remember(usuarios) {
        val aprobados = usuarios.filter { it.rol != "Pendiente" }.map { it.username to it.rol }
        if (aprobados.isNotEmpty()) aprobados
        else MippciConstants.USUARIOS_BASE.map { it.username to it.rol }
    }

    // Función auxiliar reutilizada para abrir WhatsApp con el código de verificación
    fun abrirWhatsAppConCodigo(usuario: String, telefono: String, codigo: String): String? {
        return try {
            val numeroFormateado = MippciConstants.formatearNumeroWhatsApp(telefono)
            val mensaje = "🔒 *Código de Seguridad MIPPCI*\nEstimado(a) $usuario, su código de recuperación es: *$codigo*"
            val mensajeCodificado = URLEncoder.encode(mensaje, "UTF-8")
            val intent = Intent(
                Intent.ACTION_VIEW,
                Uri.parse("https://api.whatsapp.com/send?phone=$numeroFormateado&text=$mensajeCodificado")
            )
            context.startActivity(intent)
            null
        } catch (e: Exception) {
            "No se pudo abrir WhatsApp automáticamente: ${e.localizedMessage}"
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(SlateBackground, Color(0xFF070B14)))),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .widthIn(max = 460.dp)
                .padding(vertical = 16.dp)
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Indicador superior de conexión a Supabase (permite configurar URL y clave en cualquier APK)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                IndicadorEstadoNube(
                    estado = estadoSync,
                    onClick = { mostrarDialogoNube = true }
                )
            }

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

            // Logotipo tipográfico MIPPCI con punto rojo sobre la última I
            LogoMippci()

            Text(
                text = "Dirección de Transmisiones Especiales\nSistema Sincronizado de Control de Pautas",
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontWeight = FontWeight.Medium,
                    lineHeight = 20.sp
                ),
                color = TextMuted,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 12.dp)
            )

            when {
                // =============================================================
                // MODO 1: FORMULARIO DE REGISTRO DE NUEVO FUNCIONARIO
                // =============================================================
                modoRegistro -> {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = SlateSurface),
                        shape = RoundedCornerShape(24.dp),
                        elevation = CardDefaults.cardElevation(defaultElevation = 12.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(24.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Text(
                                text = "REGISTRO DE NUEVO PERSONAL",
                                style = MaterialTheme.typography.labelLarge.copy(
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 1.sp
                                ),
                                color = MippciLightBlue
                            )
                            Text(
                                text = "Complete los datos oficiales. La solicitud se sincronizará de inmediato con la coordinación.",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextMuted
                            )

                            CampoTextoOscuro(
                                valor = regNombre,
                                onCambio = { regNombre = it },
                                etiqueta = "Nombre",
                                modifier = Modifier.testTag("reg_nombre_input")
                            )
                            CampoTextoOscuro(
                                valor = regApellido,
                                onCambio = { regApellido = it },
                                etiqueta = "Apellido",
                                modifier = Modifier.testTag("reg_apellido_input")
                            )
                            CampoTextoOscuro(
                                valor = regCedula,
                                onCambio = { regCedula = it },
                                etiqueta = "Cédula de Identidad (ej: V-12345678)",
                                modifier = Modifier.testTag("reg_cedula_input")
                            )
                            CampoTextoOscuro(
                                valor = regTelefono,
                                onCambio = { regTelefono = it },
                                etiqueta = "Teléfono móvil (ej: 04121234567)",
                                modifier = Modifier.testTag("reg_telefono_input")
                            )
                            OutlinedTextField(
                                value = regContrasena,
                                onValueChange = { regContrasena = it },
                                label = { Text("Contraseña de Acceso") },
                                visualTransformation = PasswordVisualTransformation(),
                                colors = coloresCampoTexto(),
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth().testTag("reg_contrasena_input")
                            )

                            // Aviso informativo sobre el flujo de aprobación por rol
                            Card(
                                colors = CardDefaults.cardColors(containerColor = SlateSurfaceVariant.copy(alpha = 0.5f)),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Default.Security, contentDescription = null, tint = MippciAmber, modifier = Modifier.size(18.dp))
                                    Text(
                                        text = "El rol operativo será asignado y aprobado por el administrador (Jefe de División o Coordinador).",
                                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                                        color = TextLight
                                    )
                                }
                            }

                            errorRegistro?.let {
                                Text(it, color = MippciRed, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold)
                            }
                            mensajeExitoRegistro?.let {
                                Text(it, color = StatusGreenLight, style = MaterialTheme.typography.bodySmall)
                            }

                            Button(
                                onClick = {
                                    if (regNombre.isBlank() || regApellido.isBlank() || regCedula.isBlank() ||
                                        regTelefono.isBlank() || regContrasena.isBlank()
                                    ) {
                                        errorRegistro = "Por favor, complete todos los campos obligatorios."
                                        return@Button
                                    }
                                    errorRegistro = null
                                    viewModel.registrarNuevoUsuario(
                                        nombre = regNombre,
                                        apellido = regApellido,
                                        cedula = regCedula,
                                        telefono = regTelefono,
                                        contrasena = regContrasena,
                                        onExito = {
                                            mensajeExitoRegistro = "Registro enviado en estado PENDIENTE de aprobación."
                                            nombreUsuario = "${regNombre.trim()} ${regApellido.trim()}"
                                            contrasena = ""
                                            errorLogin = null
                                            regNombre = ""
                                            regApellido = ""
                                            regCedula = ""
                                            regTelefono = ""
                                            regContrasena = ""
                                            modoRegistro = false
                                        },
                                        onError = { errorRegistro = it }
                                    )
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = MippciAmber),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("reg_submit_button")
                            ) {
                                Text("REGISTRAR FUNCIONARIO", color = Color.Black, fontWeight = FontWeight.Bold)
                            }

                            OutlinedButton(
                                onClick = { modoRegistro = false },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth().height(48.dp)
                            ) {
                                Text("VOLVER AL LOGIN", color = TextLight)
                            }
                        }
                    }
                }

                // =============================================================
                // MODO 2: RECUPERACIÓN DE CONTRASEÑA VÍA WHATSAPP
                // =============================================================
                modoRecuperacion -> {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = SlateSurface),
                        shape = RoundedCornerShape(24.dp),
                        elevation = CardDefaults.cardElevation(defaultElevation = 12.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(24.dp),
                            verticalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            Text(
                                text = "RECUPERACIÓN DE CREDENCIALES",
                                style = MaterialTheme.typography.labelLarge.copy(
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 1.sp
                                ),
                                color = MippciAmber
                            )

                            errorRecuperacion?.let {
                                Text(it, color = MippciRed, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold)
                            }
                            exitoRecuperacion?.let {
                                Text(it, color = MippciLightBlue, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold)
                            }

                            if (recCodigoGenerado == null) {
                                // Paso A: Solicitar nombre y teléfono registrado
                                Text(
                                    text = "Ingrese su nombre de funcionario y el número telefónico asociado para recibir un código vía WhatsApp.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextLight
                                )
                                OutlinedTextField(
                                    value = recUsuario,
                                    onValueChange = { recUsuario = it },
                                    label = { Text("Nombre del Funcionario") },
                                    leadingIcon = { Icon(Icons.Default.Person, contentDescription = null, tint = MippciAmber) },
                                    colors = coloresCampoTexto(),
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                OutlinedTextField(
                                    value = recTelefono,
                                    onValueChange = { recTelefono = it },
                                    label = { Text("Teléfono (WhatsApp)") },
                                    leadingIcon = { Icon(Icons.Default.Call, contentDescription = null, tint = MippciAmber) },
                                    placeholder = { Text("Ej: 04121111111") },
                                    colors = coloresCampoTexto(),
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Button(
                                    onClick = {
                                        errorRecuperacion = null
                                        viewModel.generarCodigoRecuperacionWhatsApp(
                                            username = recUsuario,
                                            telefonoIngresado = recTelefono,
                                            onExito = { codigo ->
                                                recCodigoGenerado = codigo
                                                exitoRecuperacion = "Código generado. Abriendo WhatsApp..."
                                                errorRecuperacion = abrirWhatsAppConCodigo(recUsuario, recTelefono, codigo)
                                            },
                                            onError = { errorRecuperacion = it }
                                        )
                                    },
                                    enabled = recUsuario.isNotBlank() && recTelefono.isNotBlank(),
                                    colors = ButtonDefaults.buttonColors(containerColor = MippciAmber),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.fillMaxWidth().height(48.dp)
                                ) {
                                    Text("ENVIAR CÓDIGO POR WHATSAPP", color = Color.Black, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                }
                            } else if (!recCodigoVerificado) {
                                // Paso B: Verificar código de 6 dígitos
                                Text(
                                    text = "Ingrese el código de 6 dígitos enviado a su WhatsApp:",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextLight
                                )
                                OutlinedTextField(
                                    value = recCodigoIngresado,
                                    onValueChange = { recCodigoIngresado = it },
                                    label = { Text("Código de Seguridad (6 dígitos)") },
                                    leadingIcon = { Icon(Icons.Default.Lock, contentDescription = null, tint = MippciAmber) },
                                    colors = coloresCampoTexto(),
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Button(
                                    onClick = {
                                        if (recCodigoIngresado.trim() == recCodigoGenerado) {
                                            recCodigoVerificado = true
                                            errorRecuperacion = null
                                            exitoRecuperacion = "Código verificado. Ingrese su nueva contraseña."
                                        } else {
                                            errorRecuperacion = "Código incorrecto. Verifique el mensaje enviado."
                                        }
                                    },
                                    enabled = recCodigoIngresado.isNotBlank(),
                                    colors = ButtonDefaults.buttonColors(containerColor = MippciAmber),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.fillMaxWidth().height(48.dp)
                                ) {
                                    Text("VERIFICAR CÓDIGO", color = Color.Black, fontWeight = FontWeight.Bold)
                                }
                                TextButton(
                                    onClick = {
                                        recCodigoGenerado?.let { codigo ->
                                            errorRecuperacion = abrirWhatsAppConCodigo(recUsuario, recTelefono, codigo)
                                        }
                                    },
                                    modifier = Modifier.align(Alignment.CenterHorizontally)
                                ) {
                                    Text("REABRIR WHATSAPP", color = MippciLightBlue, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                }
                            } else {
                                // Paso C: Definir nueva contraseña
                                var mostrarNuevaPass by remember { mutableStateOf(false) }
                                OutlinedTextField(
                                    value = recNuevaContrasena,
                                    onValueChange = { recNuevaContrasena = it },
                                    label = { Text("Nueva Contraseña") },
                                    leadingIcon = { Icon(Icons.Default.Lock, contentDescription = null, tint = MippciAmber) },
                                    visualTransformation = if (mostrarNuevaPass) VisualTransformation.None else PasswordVisualTransformation(),
                                    trailingIcon = {
                                        TextButton(onClick = { mostrarNuevaPass = !mostrarNuevaPass }) {
                                            Text(if (mostrarNuevaPass) "OCULTAR" else "MOSTRAR", color = MippciAmber, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                        }
                                    },
                                    colors = coloresCampoTexto(),
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Button(
                                    onClick = {
                                        viewModel.restablecerContrasena(
                                            username = recUsuario,
                                            nuevaContrasena = recNuevaContrasena,
                                            onExito = {
                                                modoRecuperacion = false
                                                nombreUsuario = recUsuario
                                                contrasena = ""
                                                errorLogin = null
                                            },
                                            onError = { errorRecuperacion = it }
                                        )
                                    },
                                    enabled = recNuevaContrasena.isNotBlank(),
                                    colors = ButtonDefaults.buttonColors(containerColor = MippciAmber),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.fillMaxWidth().height(48.dp)
                                ) {
                                    Text("RESTABLECER CONTRASEÑA", color = Color.Black, fontWeight = FontWeight.Bold)
                                }
                            }

                            HorizontalDivider(color = SlateSurfaceVariant)
                            OutlinedButton(
                                onClick = { modoRecuperacion = false },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth().height(48.dp)
                            ) {
                                Text("VOLVER AL LOGIN", color = TextLight, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

                // =============================================================
                // MODO 3: FORMULARIO PRINCIPAL DE INICIO DE SESIÓN
                // =============================================================
                else -> {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = SlateSurface),
                        shape = RoundedCornerShape(24.dp),
                        elevation = CardDefaults.cardElevation(defaultElevation = 12.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(24.dp),
                            verticalArrangement = Arrangement.spacedBy(18.dp)
                        ) {
                            Text(
                                text = "AUTENTICACIÓN INSTITUCIONAL",
                                style = MaterialTheme.typography.labelLarge.copy(
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 1.sp
                                ),
                                color = MippciLightBlue
                            )

                            // Selector desplegable + escritura libre del nombre del funcionario
                            ExposedDropdownMenuBox(
                                expanded = menuUsuariosAbierto,
                                onExpandedChange = { menuUsuariosAbierto = !menuUsuariosAbierto },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                OutlinedTextField(
                                    value = nombreUsuario,
                                    onValueChange = { nombreUsuario = it },
                                    label = { Text("Nombre del Funcionario") },
                                    leadingIcon = { Icon(Icons.Default.Person, contentDescription = null, tint = MippciAmber) },
                                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = menuUsuariosAbierto) },
                                    colors = coloresCampoTexto(),
                                    singleLine = true,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .menuAnchor()
                                        .testTag("username_input")
                                )

                                ExposedDropdownMenu(
                                    expanded = menuUsuariosAbierto,
                                    onDismissRequest = { menuUsuariosAbierto = false },
                                    modifier = Modifier
                                        .background(SlateSurface)
                                        .border(1.dp, SlateSurfaceVariant, RoundedCornerShape(8.dp))
                                ) {
                                    personalActivo.forEach { (nombre, rol) ->
                                        DropdownMenuItem(
                                            text = {
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.SpaceBetween
                                                ) {
                                                    Text(nombre, color = TextLight, fontWeight = FontWeight.SemiBold)
                                                    Text(rol, color = TextMuted, fontSize = 11.sp, modifier = Modifier.padding(start = 16.dp))
                                                }
                                            },
                                            onClick = {
                                                nombreUsuario = nombre
                                                menuUsuariosAbierto = false
                                                contrasena = ""
                                                errorLogin = null
                                            }
                                        )
                                    }
                                }
                            }

                            // Campo de contraseña
                            OutlinedTextField(
                                value = contrasena,
                                onValueChange = { contrasena = it },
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
                                colors = coloresCampoTexto(),
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth().testTag("password_input")
                            )

                            // Acceso a recuperación de contraseña
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End
                            ) {
                                TextButton(
                                    onClick = {
                                        recUsuario = nombreUsuario
                                        recTelefono = ""
                                        recCodigoIngresado = ""
                                        recCodigoGenerado = null
                                        recCodigoVerificado = false
                                        recNuevaContrasena = ""
                                        errorRecuperacion = null
                                        exitoRecuperacion = null
                                        modoRecuperacion = true
                                    }
                                ) {
                                    Text(
                                        text = "¿Olvidó su contraseña?",
                                        color = MippciAmber,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }

                            (errorLogin ?: avisoSeguridad)?.let {
                                Text(
                                    text = it,
                                    color = MippciRed,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.Bold
                                )
                            }

                            // Botón principal de inicio de sesión
                            Button(
                                onClick = {
                                    viewModel.iniciarSesion(
                                        nombreUsuario = nombreUsuario,
                                        contrasenaIngresada = contrasena,
                                        onExito = { errorLogin = null },
                                        onError = { errorLogin = it }
                                    )
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = MippciAmber),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(50.dp)
                                    .testTag("login_button"),
                                enabled = nombreUsuario.isNotBlank() && contrasena.isNotBlank()
                            ) {
                                Text(
                                    text = "INGRESAR AL SISTEMA",
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = Color.Black
                                )
                            }

                            HorizontalDivider(color = SlateSurfaceVariant)

                            // Botón para abrir el módulo de registro
                            OutlinedButton(
                                onClick = {
                                    errorRegistro = null
                                    mensajeExitoRegistro = null
                                    modoRegistro = true
                                },
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = MippciLightBlue),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("go_to_register_button")
                            ) {
                                Text("MÓDULO DE REGISTRO", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }
    }

    // Modal de configuración y diagnóstico de la base de datos Supabase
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

/** Logotipo tipográfico institucional MIPPCI con punto rojo sobre la última letra "I". */
@Composable
private fun LogoMippci() {
    Row(
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.padding(vertical = 4.dp)
    ) {
        Text("M", style = MaterialTheme.typography.displayMedium.copy(fontWeight = FontWeight.Bold, fontFamily = FontFamily.Serif), color = TextLight)
        Text("I", style = MaterialTheme.typography.displayMedium.copy(fontWeight = FontWeight.Bold, fontFamily = FontFamily.Serif), color = TextLight)
        Text("P", style = MaterialTheme.typography.displayMedium.copy(fontWeight = FontWeight.ExtraBold, fontFamily = FontFamily.SansSerif), color = MippciAmber)
        Text("P", style = MaterialTheme.typography.displayMedium.copy(fontWeight = FontWeight.ExtraBold, fontFamily = FontFamily.SansSerif), color = MippciLightBlue)
        Text("C", style = MaterialTheme.typography.displayMedium.copy(fontWeight = FontWeight.Bold, fontFamily = FontFamily.Serif), color = TextLight)
        Box(contentAlignment = Alignment.TopCenter, modifier = Modifier.padding(end = 4.dp)) {
            Text(
                text = "I",
                style = MaterialTheme.typography.displayMedium.copy(fontWeight = FontWeight.Bold, fontFamily = FontFamily.Serif),
                color = TextLight,
                modifier = Modifier.padding(top = 4.dp)
            )
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(MippciRed)
            )
        }
    }
}

/** Campo de texto estándar reutilizable para el formulario de registro. */
@Composable
private fun CampoTextoOscuro(
    valor: String,
    onCambio: (String) -> Unit,
    etiqueta: String,
    modifier: Modifier = Modifier
) {
    OutlinedTextField(
        value = valor,
        onValueChange = onCambio,
        label = { Text(etiqueta) },
        colors = coloresCampoTexto(),
        singleLine = true,
        modifier = modifier.fillMaxWidth()
    )
}

/** Paleta compartida de colores para todos los campos OutlinedTextField de esta pantalla. */
@Composable
private fun coloresCampoTexto() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = MippciAmber,
    unfocusedBorderColor = SlateSurfaceVariant,
    focusedLabelColor = MippciAmber,
    unfocusedLabelColor = TextMuted,
    focusedTextColor = TextLight,
    unfocusedTextColor = TextLight
)
