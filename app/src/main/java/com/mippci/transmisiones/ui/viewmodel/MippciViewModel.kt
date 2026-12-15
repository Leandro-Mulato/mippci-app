package com.mippci.transmisiones.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.mippci.transmisiones.data.*
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * ViewModel principal de la aplicación MIPPCI.
 *
 * Centraliza todo el estado observable (`StateFlow`) de las pantallas y coordina las acciones
 * de negocio (autenticación, gestión de personal, CRUD de pautas, checklist de equipos, reportes
 * de falla, rutas de cobertura y sincronización automática con Supabase PostgreSQL).
 */
@OptIn(ExperimentalCoroutinesApi::class)
class MippciViewModel(
    private val repository: PautaRepository,
    private val notificacionHelper: NotificacionPautaHelper? = null,
    private val sesionManager: SesionManager? = null,
    private val onProgramarSyncSegundoPlano: (() -> Unit)? = null,
    private val onCancelarSyncSegundoPlano: (() -> Unit)? = null
) : ViewModel() {

    // =========================================================================
    // SECCIÓN 1: FLUJOS REACTIVOS DE BASE DE DATOS (SIEMPRE SINCRONIZADOS)
    // =========================================================================

    /** Lista reactiva de pautas activas (actualizada automáticamente desde Room y Supabase). */
    val pautas: StateFlow<List<PautaEntity>> = repository.pautasActivas
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    /** Historial completo de todas las pautas registradas (activas, finalizadas y eliminadas). */
    val historialPautas: StateFlow<List<PautaEntity>> = repository.historialCompletoPautas
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    /** Lista reactiva de reportes de incidencias de hardware en campo. */
    val reportesFalla: StateFlow<List<ReporteFallaEntity>> = repository.reportesFalla
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    /** Historial cronológico de cambios de estado para auditoría (Módulo 6). */
    val statusLogs: StateFlow<List<StatusLogEntity>> = repository.statusLogs
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    /** Lista completa de funcionarios activos y solicitudes pendientes de aprobación. */
    val allUsers: StateFlow<List<UserEntity>> = repository.usuariosActivos
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    /** Puntos de la ruta táctica de cobertura sincronizados entre todos los coordinadores. */
    val routePoints: StateFlow<List<String>> = repository.rutaPrincipal
        .map { ruta ->
            if (ruta != null && ruta.puntosSerializados.isNotBlank()) {
                MippciConstants.deserializarPuntosRuta(ruta.puntosSerializados)
            } else {
                MippciConstants.PUNTOS_RUTA_INICIALES
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), MippciConstants.PUNTOS_RUTA_INICIALES)

    // =========================================================================
    // SECCIÓN 2: ESTADO DE SINCRONIZACIÓN EN LA NUBE (SUPABASE)
    // =========================================================================

    /** Estado actual de la conexión con Supabase (Sincronizado, Sin conexión, Sin configurar, etc.). */
    val estadoSync: StateFlow<EstadoSincronizacion> = repository.estadoSync

    /** Mensaje detallado de error o estado de sincronización para diagnóstico del usuario. */
    val mensajeSync: StateFlow<String?> = repository.mensajeSync

    /** Indica si una sincronización manual solicitada por el usuario está en progreso. */
    private val _isRefreshing = MutableStateFlow(false)
    val isRefreshing: StateFlow<Boolean> = _isRefreshing.asStateFlow()

    // =========================================================================
    // SECCIÓN 3: ESTADO DE SESIÓN PERSISTENTE, NAVEGACIÓN Y CONSOLA DEL BOT
    // =========================================================================

    private val sesionInicial = sesionManager?.obtenerSesion()

    /** Rol del funcionario autenticado actualmente (se restaura automáticamente si había sesión guardada). */
    private val _currentUserRole = MutableStateFlow<String?>(sesionInicial?.rol)
    val currentUserRole: StateFlow<String?> = _currentUserRole.asStateFlow()

    /** Nombre completo del funcionario autenticado actualmente (persistido hasta cerrar sesión). */
    private val _currentUserName = MutableStateFlow(sesionInicial?.username.orEmpty())
    val currentUserName: StateFlow<String> = _currentUserName.asStateFlow()

    /**
     * Indica si la interfaz está bloqueada esperando reconfirmación de contraseña.
     * Si la app arranca con una sesión previamente guardada, exige reconfirmar antes de mostrar datos.
     */
    private val _requiereReconfirmacion = MutableStateFlow(sesionInicial != null)
    val requiereReconfirmacion: StateFlow<Boolean> = _requiereReconfirmacion.asStateFlow()

    /** Número de intentos fallidos acumulados en la pantalla de reconfirmación (máximo 5). */
    private val _intentosFallidosReconfirmacion = MutableStateFlow(sesionManager?.obtenerIntentosFallidos() ?: 0)
    val intentosFallidosReconfirmacion: StateFlow<Int> = _intentosFallidosReconfirmacion.asStateFlow()

    /** Aviso informativo mostrado en el login si la sesión fue cerrada por alcanzar 5 intentos fallidos. */
    private val _avisoSeguridadLogin = MutableStateFlow<String?>(null)
    val avisoSeguridadLogin: StateFlow<String?> = _avisoSeguridadLogin.asStateFlow()

    /** UUID de la pauta abierta en detalle por un técnico de campo (`null` en el listado). */
    private val _selectedPautaId = MutableStateFlow<String?>(null)
    val selectedPautaId: StateFlow<String?> = _selectedPautaId.asStateFlow()

    /** Checklist reactivo correspondiente a la pauta seleccionada actualmente. */
    val selectedPautaChecklist: StateFlow<List<ChecklistItemEntity>> = _selectedPautaId
        .flatMapLatest { id ->
            if (id != null) repository.observarChecklistPorPauta(id) else flowOf(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    /** Registro en memoria de alertas y eventos mostrados en la pestaña Bot Master. */
    private val _botNotifications = MutableStateFlow(
        listOf(
            "🤖 Bot Master [Iniciado]: Sistema de Transmisiones Especiales MIPPCI activo.",
            "☁️ Sincronización: Motor PostgreSQL (Supabase) con respaldo local offline listo."
        )
    )
    val botNotifications: StateFlow<List<String>> = _botNotifications.asStateFlow()

    // =========================================================================
    // INICIALIZACIÓN Y CICLO AUTOMÁTICO DE SINCRONIZACIÓN
    // =========================================================================

    init {
        viewModelScope.launch {
            // 1. Asegura el usuario administrador base y la ruta inicial si es el primer arranque
            repository.asegurarDatosBase()

            // Si ya había sesión guardada en el teléfono, mantiene activo el servicio en segundo plano
            if (sesionInicial != null) {
                onProgramarSyncSegundoPlano?.invoke()
            }

            // 2. Ejecuta la primera sincronización completa al abrir la aplicación
            sincronizarConNube(silenciosa = true)

            // 3. Mantiene los APKs sincronizados automáticamente cada 4 segundos mientras la app está activa
            while (true) {
                delay(INTERVALO_SYNC_MS)
                if (repository.supabaseConfig.estaConfigurada()) {
                    sincronizarConNube(silenciosa = true)
                }
            }
        }

        // 4. Observa cambios en el usuario conectado y en las pautas activas para emitir
        //    una notificación nativa de Android en cuanto el funcionario sea pautado.
        viewModelScope.launch {
            combine(_currentUserName, repository.pautasActivas) { usuario, listaPautas ->
                usuario to listaPautas
            }.collect { (usuario, listaPautas) ->
                verificarYNotificarPautas(usuario, listaPautas)
            }
        }

        // 5. Mantiene sincronizado el rol de la sesión persistida (si el admin cambia el cargo
        //    o da de baja al usuario desde otro teléfono, el cambio se refleja automáticamente).
        viewModelScope.launch {
            repository.usuariosActivos.collect { usuarios ->
                val usuarioActual = _currentUserName.value
                if (usuarioActual.isNotBlank() && usuarios.isNotEmpty()) {
                    val registro = usuarios.find { it.username.equals(usuarioActual, ignoreCase = true) }
                    if (registro == null || registro.rol == "Pendiente") {
                        // La cuenta fue eliminada o suspendida desde otro dispositivo -> cerrar sesión
                        cerrarSesion()
                    } else if (registro.rol != _currentUserRole.value) {
                        _currentUserRole.value = registro.rol
                        sesionManager?.actualizarRol(registro.rol)
                    }
                }
            }
        }
    }

    /** Revisa nuevamente si el usuario activo tiene pautas asignadas pendientes de notificar. */
    fun revisarNotificacionesPautasPendientes() {
        verificarYNotificarPautas(_currentUserName.value, pautas.value)
    }

    /** Recorre las pautas activas y lanza notificación del sistema si el usuario actual figura en alguna nueva. */
    private fun verificarYNotificarPautas(usuario: String, listaPautas: List<PautaEntity>) {
        if (usuario.isBlank() || notificacionHelper == null) return
        for (pauta in listaPautas) {
            val notificada = notificacionHelper.notificarSiCorresponde(usuario, pauta)
            if (notificada) {
                agregarNotificacionBot("🔔 Notificación enviada a '$usuario': pautado en '${pauta.titulo}'.")
            }
        }
    }

    // =========================================================================
    // SECCIÓN 4: AUTENTICACIÓN, REGISTRO Y RECUPERACIÓN DE CONTRASEÑA
    // =========================================================================

    /**
     * Valida credenciales contra la base local tras intentar sincronizar usuarios recientes
     * desde Supabase (así un funcionario aprobado en otro teléfono puede entrar de inmediato).
     */
    fun iniciarSesion(
        nombreUsuario: String,
        contrasenaIngresada: String,
        onExito: () -> Unit,
        onError: (String) -> Unit
    ) {
        viewModelScope.launch {
            repository.sincronizarSoloUsuarios()

            val usuario = repository.obtenerUsuarioActivo(nombreUsuario.trim())
            when {
                usuario == null -> {
                    onError("El funcionario '${nombreUsuario.trim()}' no está registrado.")
                }
                usuario.contrasena != contrasenaIngresada -> {
                    onError("Contraseña incorrecta. Verifique e intente nuevamente.")
                }
                usuario.rol == "Pendiente" -> {
                    onError("Su cuenta está PENDIENTE de aprobación por el administrador (Jefe de División o Coordinador).")
                }
                else -> {
                    _currentUserRole.value = usuario.rol
                    _currentUserName.value = usuario.username
                    _requiereReconfirmacion.value = false
                    _intentosFallidosReconfirmacion.value = 0
                    _avisoSeguridadLogin.value = null
                    sesionManager?.guardarSesion(usuario.username, usuario.rol)
                    onProgramarSyncSegundoPlano?.invoke()
                    agregarNotificacionBot("🔐 Sesión Iniciada: '${usuario.username}' accedió con el rol [${usuario.rol}].")
                    sincronizarConNube(silenciosa = true)
                    onExito()
                }
            }
        }
    }

    /**
     * Registra un nuevo funcionario en estado "Pendiente" y lo sube de inmediato a Supabase
     * para que aparezca en el panel de Personal del Jefe de División o Coordinador en otro APK.
     */
    fun registrarNuevoUsuario(
        nombre: String,
        apellido: String,
        cedula: String,
        telefono: String,
        contrasena: String,
        onExito: () -> Unit,
        onError: (String) -> Unit
    ) {
        viewModelScope.launch {
            repository.sincronizarSoloUsuarios()

            val username = "${nombre.trim()} ${apellido.trim()}".trim()
            val existente = repository.obtenerUsuarioExacto(username)
            if (existente != null && !existente.eliminado) {
                onError("El funcionario '$username' ya se encuentra registrado.")
                return@launch
            }

            val nuevoUsuario = UserEntity(
                username = username,
                nombre = nombre.trim(),
                apellido = apellido.trim(),
                cedula = cedula.trim(),
                telefono = telefono.trim(),
                contrasena = contrasena,
                rol = "Pendiente",
                actualizadoEn = System.currentTimeMillis(),
                eliminado = false
            )
            repository.guardarUsuario(nuevoUsuario)
            agregarNotificacionBot("👤 Solicitud de Registro: '$username' (C.I. ${cedula.trim()}) ingresó en estado PENDIENTE.")
            onExito()
        }
    }

    /**
     * Permite a un administrador (Jefe de División o Coordinador) crear directamente un usuario
     * activo con su rol asignado, guardándolo en Room y subiéndolo de inmediato a Supabase.
     */
    fun crearUsuarioPorAdmin(
        nombre: String,
        apellido: String,
        cedula: String,
        telefono: String,
        contrasena: String,
        rol: String,
        onExito: () -> Unit,
        onError: (String) -> Unit
    ) {
        viewModelScope.launch {
            repository.sincronizarSoloUsuarios()

            val username = "${nombre.trim()} ${apellido.trim()}".trim()
            if (username.isBlank()) {
                onError("Debe ingresar nombre y apellido del funcionario.")
                return@launch
            }
            if (contrasena.length < 4) {
                onError("La contraseña inicial debe tener al menos 4 caracteres.")
                return@launch
            }

            val existente = repository.obtenerUsuarioExacto(username)
            if (existente != null && !existente.eliminado) {
                onError("Ya existe un funcionario activo con el nombre '$username'.")
                return@launch
            }

            val usuarioCreado = UserEntity(
                username = username,
                nombre = nombre.trim(),
                apellido = apellido.trim(),
                cedula = cedula.trim(),
                telefono = telefono.trim(),
                contrasena = contrasena,
                rol = rol,
                actualizadoEn = System.currentTimeMillis(),
                eliminado = false
            )
            repository.guardarUsuario(usuarioCreado)
            agregarNotificacionBot("👤 [Personal Creado]: '${_currentUserName.value}' dio de alta a '$username' con el rol [$rol].")
            onExito()
        }
    }

    /** Aprueba o actualiza el cargo/rol de un funcionario y replica el cambio a todos los APKs. */
    fun actualizarRolUsuario(username: String, nuevoRol: String) {
        viewModelScope.launch {
            val usuario = repository.obtenerUsuarioActivo(username) ?: return@launch
            repository.guardarUsuario(usuario.copy(rol = nuevoRol))
            agregarNotificacionBot("👤 [Control de Personal]: '${usuario.username}' fue actualizado al rol [$nuevoRol].")
        }
    }

    /** Elimina un funcionario mediante borrado lógico sincronizado con Supabase. */
    fun eliminarUsuario(username: String) {
        viewModelScope.launch {
            repository.eliminarUsuario(username)
            agregarNotificacionBot("🗑️ Usuario Eliminado: '$username' fue dado de baja en todos los dispositivos.")
        }
    }

    /**
     * Valida nombre y teléfono registrado y genera un código de 6 dígitos para recuperación vía WhatsApp.
     */
    fun generarCodigoRecuperacionWhatsApp(
        username: String,
        telefonoIngresado: String,
        onExito: (String) -> Unit,
        onError: (String) -> Unit
    ) {
        viewModelScope.launch {
            repository.sincronizarSoloUsuarios()
            val usuario = repository.obtenerUsuarioActivo(username.trim())
            if (usuario == null) {
                onError("El funcionario '${username.trim()}' no está registrado en el sistema.")
                return@launch
            }

            val telRegistrado = usuario.telefono.filter { it.isDigit() }
            val telIngresado = telefonoIngresado.filter { it.isDigit() }
            val coincide = telIngresado.isNotEmpty() &&
                (telRegistrado.contains(telIngresado) || telIngresado.contains(telRegistrado))

            if (!coincide) {
                onError("El teléfono ingresado no coincide con el registrado para este funcionario.")
                return@launch
            }

            val codigo = (100000..999999).random().toString()
            agregarNotificacionBot("💬 [Recuperación WhatsApp]: Código generado para '${usuario.username}'.")
            onExito(codigo)
        }
    }

    /** Cambia la contraseña de un usuario tras verificar el código y la sincroniza en Supabase. */
    fun restablecerContrasena(
        username: String,
        nuevaContrasena: String,
        onExito: () -> Unit,
        onError: (String) -> Unit
    ) {
        viewModelScope.launch {
            val usuario = repository.obtenerUsuarioActivo(username.trim())
            if (usuario == null) {
                onError("El funcionario no existe.")
                return@launch
            }
            if (nuevaContrasena.length < 4) {
                onError("La contraseña debe tener al menos 4 caracteres.")
                return@launch
            }
            repository.guardarUsuario(usuario.copy(contrasena = nuevaContrasena))
            agregarNotificacionBot("🔐 [Seguridad]: Contraseña restablecida para '${usuario.username}'.")
            onExito()
        }
    }

    /**
     * Activa la pantalla de reconfirmación de contraseña cada vez que el usuario sale de la app,
     * manteniendo la sesión y las notificaciones activas en segundo plano.
     */
    fun bloquearPantallaSiHaySesion() {
        if (_currentUserRole.value != null && _currentUserName.value.isNotBlank()) {
            _requiereReconfirmacion.value = true
        }
    }

    /**
     * Valida la contraseña para desbloquear la sesión activa sin cerrarla.
     * - Si coincide: reinicia el contador de fallos y desbloquea la app al instante.
     * - Si falla: incrementa el contador persistente; al 5.º intento fallido cierra la sesión por seguridad.
     */
    fun reconfirmarContrasena(
        contrasenaIngresada: String,
        onDesbloqueoExitoso: () -> Unit,
        onError: (String) -> Unit
    ) {
        viewModelScope.launch {
            val usuarioActual = _currentUserName.value
            if (usuarioActual.isBlank()) {
                cerrarSesion()
                return@launch
            }

            // Consulta local inmediata y, si no coincide aún, intenta traer cambios recientes de contraseña
            var usuario = repository.obtenerUsuarioActivo(usuarioActual)
            if (usuario == null || usuario.contrasena != contrasenaIngresada) {
                repository.sincronizarSoloUsuarios()
                usuario = repository.obtenerUsuarioActivo(usuarioActual)
            }

            if (usuario == null || usuario.rol == "Pendiente") {
                cerrarSesion(motivoSeguridad = "Su cuenta ya no está activa en el sistema.")
                return@launch
            }

            if (usuario.contrasena == contrasenaIngresada) {
                _intentosFallidosReconfirmacion.value = 0
                sesionManager?.guardarIntentosFallidos(0)
                _requiereReconfirmacion.value = false
                onDesbloqueoExitoso()
            } else {
                val nuevosIntentos = _intentosFallidosReconfirmacion.value + 1
                _intentosFallidosReconfirmacion.value = nuevosIntentos
                sesionManager?.guardarIntentosFallidos(nuevosIntentos)

                val restantes = SesionManager.MAX_INTENTOS_FALLIDOS - nuevosIntentos
                if (restantes <= 0) {
                    agregarNotificacionBot("🚨 [SEGURIDAD]: Sesión de '$usuarioActual' cerrada tras ${SesionManager.MAX_INTENTOS_FALLIDOS} intentos fallidos.")
                    cerrarSesion(
                        motivoSeguridad = "Sesión cerrada por seguridad tras ${SesionManager.MAX_INTENTOS_FALLIDOS} intentos fallidos de contraseña."
                    )
                } else {
                    onError("Contraseña incorrecta. Intento $nuevosIntentos de ${SesionManager.MAX_INTENTOS_FALLIDOS} (quedan $restantes).")
                }
            }
        }
    }

    /** Limpia el aviso de seguridad en la pantalla de login tras ser leído o al empezar a escribir. */
    fun limpiarAvisoSeguridadLogin() {
        _avisoSeguridadLogin.value = null
    }

    /** Cierra la sesión activa explícitamente, borra la persistencia local y detiene el servicio en segundo plano. */
    fun cerrarSesion(motivoSeguridad: String? = null) {
        val usuarioAnterior = _currentUserName.value
        _currentUserRole.value = null
        _currentUserName.value = ""
        _selectedPautaId.value = null
        _requiereReconfirmacion.value = false
        _intentosFallidosReconfirmacion.value = 0
        _avisoSeguridadLogin.value = motivoSeguridad
        sesionManager?.limpiarSesion()
        onCancelarSyncSegundoPlano?.invoke()
        if (usuarioAnterior.isNotBlank()) {
            agregarNotificacionBot("🔓 Sesión Cerrada: '$usuarioAnterior' salió del sistema.")
        }
    }

    // =========================================================================
    // SECCIÓN 5: GESTIÓN DE PAUTAS, CHECKLIST, ESTADOS Y FALLAS
    // =========================================================================

    /** Selecciona (o deselecciona con `null`) la pauta abierta por el técnico en campo. */
    fun seleccionarPauta(pautaId: String?) {
        _selectedPautaId.value = pautaId
    }

    /**
     * Crea una nueva pauta de transmisión con UUID único, su checklist de equipos inicial
     * y su registro en auditoría, sincronizando todo inmediatamente con Supabase.
     */
    fun crearPauta(
        titulo: String,
        fecha: String,
        hora: String,
        ubicacion: String,
        personal: String,
        satNombre: String,
        satFrec: String,
        satPol: String,
        equiposIniciales: List<String> = MippciConstants.CHECKLIST_EQUIPOS_BASE
    ) {
        viewModelScope.launch {
            val ahora = System.currentTimeMillis()
            val nuevaPauta = PautaEntity(
                id = MippciConstants.generarUuid(),
                titulo = titulo,
                fecha = fecha,
                hora = hora,
                ubicacion = ubicacion,
                personalAsignado = personal,
                sateliteNombre = satNombre,
                sateliteFrecuencia = satFrec,
                satelitePolarizacion = satPol,
                estado = "Programada",
                actualizadoEn = ahora,
                eliminado = false
            )

            val itemsChecklist = equiposIniciales.map { nombreEquipo ->
                ChecklistItemEntity(
                    id = MippciConstants.generarUuid(),
                    pautaId = nuevaPauta.id,
                    nombreItem = nombreEquipo,
                    estaCargado = false,
                    actualizadoEn = ahora,
                    eliminado = false
                )
            }

            val logInicial = StatusLogEntity(
                id = MippciConstants.generarUuid(),
                pautaId = nuevaPauta.id,
                pautaTitulo = titulo,
                estadoAnterior = "-",
                estadoNuevo = "Programada (Creada)",
                timestamp = ahora,
                usuario = _currentUserName.value
            )

            repository.crearPautaConChecklist(nuevaPauta, itemsChecklist, logInicial)
            agregarNotificacionBot("📋 Nueva Pauta Creada: '$titulo' asignada a '$personal'.")
        }
    }

    /** Guarda modificaciones de una pauta existente y las sube a Supabase. */
    fun actualizarPauta(pauta: PautaEntity) {
        viewModelScope.launch {
            repository.actualizarPauta(pauta)
            agregarNotificacionBot("✏️ Pauta Modificada: Se actualizaron los datos de '${pauta.titulo}'.")
        }
    }

    /** Elimina lógicamente una pauta y propaga la baja a todos los dispositivos conectados. */
    fun eliminarPauta(pauta: PautaEntity) {
        viewModelScope.launch {
            repository.eliminarPauta(pauta)
            agregarNotificacionBot("🗑️ Pauta Eliminada: Se dio de baja '${pauta.titulo}'.")
        }
    }

    /** Marca o desmarca un equipo del checklist y replica el cambio al instante en Supabase. */
    fun actualizarEstadoChecklistItem(itemId: String, estaCargado: Boolean) {
        viewModelScope.launch {
            repository.actualizarChecklistItem(itemId, estaCargado)
        }
    }

    /**
     * Cambia el estado operativo de una pauta ("En Tránsito", "Enlace Estable", "En Vivo",
     * "Cifrado (M5)"), escribe trazabilidad en auditoría y envía alerta a la consola del Bot.
     */
    fun actualizarEstadoPauta(pautaId: String, nuevoEstado: String) {
        viewModelScope.launch {
            val pauta = repository.obtenerPautaPorId(pautaId) ?: return@launch
            val ahora = System.currentTimeMillis()
            val autor = _currentUserName.value

            val log = StatusLogEntity(
                id = MippciConstants.generarUuid(),
                pautaId = pauta.id,
                pautaTitulo = pauta.titulo,
                estadoAnterior = pauta.estado,
                estadoNuevo = nuevoEstado,
                timestamp = ahora,
                usuario = autor
            )
            repository.cambiarEstadoPauta(pauta, nuevoEstado, log)

            val horaTexto = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date(ahora))
            val mensajeBot = when (nuevoEstado) {
                "En Tránsito" -> "🚚 ALERTA BOT: [En Tránsito] Cuadrilla rumbo a '${pauta.titulo}' (${pauta.ubicacion}). Reportado por $autor a las $horaTexto."
                "Enlace Estable" -> "📡 ALERTA BOT: [Enlace Estable] $autor apuntó satélite ${pauta.sateliteNombre} (${pauta.sateliteFrecuencia}) en '${pauta.titulo}'."
                "En Vivo" -> "🔴 ALERTA BOT: [SEÑAL EN VIVO] Transmitiendo en vivo desde '${pauta.titulo}' a las $horaTexto."
                "Cifrado (M5)" -> "🔒 ALERTA BOT: [MÓDULO 5] Enlace cifrado AES-256 completado por $autor a las $horaTexto."
                else -> "🤖 Bot Master: '${pauta.titulo}' cambió a [$nuevoEstado] por $autor."
            }
            agregarNotificacionBot(mensajeBot)
        }
    }

    /** Registra un reporte de falla de hardware, cambia la pauta a "Falla" y sincroniza con Supabase. */
    fun reportarFalla(pautaId: String, comentario: String) {
        viewModelScope.launch {
            val pauta = repository.obtenerPautaPorId(pautaId) ?: return@launch
            val ahora = System.currentTimeMillis()
            val autor = _currentUserName.value

            val reporte = ReporteFallaEntity(
                id = MippciConstants.generarUuid(),
                pautaId = pauta.id,
                pautaTitulo = pauta.titulo,
                comentario = comentario.trim(),
                timestamp = ahora,
                usuario = autor
            )
            val log = StatusLogEntity(
                id = MippciConstants.generarUuid(),
                pautaId = pauta.id,
                pautaTitulo = pauta.titulo,
                estadoAnterior = pauta.estado,
                estadoNuevo = "Falla Reportada",
                timestamp = ahora,
                usuario = autor
            )

            repository.registrarReporteFalla(pauta, reporte, log)
            val horaTexto = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date(ahora))
            agregarNotificacionBot("🚨 INCIDENCIA CRÍTICA: $autor reporta '${comentario.trim()}' en '${pauta.titulo}' ($horaTexto).")
        }
    }

    /** Registra en la bitácora del Bot Central un despacho real realizado por WhatsApp. */
    fun registrarConvocatoriaWhatsApp(pautaId: String, detalleEnvio: String) {
        viewModelScope.launch {
            val pauta = repository.obtenerPautaPorId(pautaId) ?: return@launch
            val horaTexto = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date())
            agregarNotificacionBot("📲 [WhatsApp $horaTexto] '${pauta.titulo}': $detalleEnvio")
        }
    }

    /** Actualiza los puntos de la ruta táctica y los sincroniza con todos los dispositivos. */
    fun actualizarPuntosRuta(puntos: List<String>) {
        viewModelScope.launch {
            repository.actualizarRutaPrincipal(puntos)
            agregarNotificacionBot("🗺️ Ruta de Cobertura actualizada y sincronizada: ${puntos.joinToString(" ➔ ")}.")
        }
    }

    // =========================================================================
    // SECCIÓN 6: SINCRONIZACIÓN MANUAL Y CONFIGURACIÓN DE SUPABASE
    // =========================================================================

    /** Devuelve las credenciales actuales de Supabase para mostrarlas en el modal de configuración. */
    fun obtenerCredencialesSupabase(): SupabaseCredentials =
        repository.supabaseConfig.obtenerCredenciales()

    /**
     * Prueba la conexión con las credenciales ingresadas por el usuario; si responde correctamente,
     * las guarda en el teléfono y ejecuta de inmediato una sincronización completa.
     */
    fun probarYGuardarSupabase(
        url: String,
        anonKey: String,
        onExito: () -> Unit,
        onError: (String) -> Unit
    ) {
        viewModelScope.launch {
            when (val resultado = repository.probarYGuardarCredenciales(url, anonKey)) {
                is ResultadoRed.Exito -> {
                    agregarNotificacionBot("☁️ Conexión con Supabase establecida correctamente. Sincronizando datos...")
                    sincronizarConNube(silenciosa = false)
                    onExito()
                }
                is ResultadoRed.SinConexion -> onError(resultado.detalle)
                is ResultadoRed.ErrorServidor -> onError(resultado.detalle)
            }
        }
    }

    /** Dispara una sincronización manual con indicador visual desde el botón de refrescar. */
    fun refrescarDatos() {
        sincronizarConNube(silenciosa = false)
    }

    /** Ejecuta un ciclo bidireccional completo entre Room y Supabase. */
    fun sincronizarConNube(silenciosa: Boolean = false) {
        viewModelScope.launch {
            if (!silenciosa) _isRefreshing.value = true
            try {
                val resumen = repository.sincronizarTodo()
                when (resumen.estado) {
                    EstadoSincronizacion.SINCRONIZADO -> {
                        if (!silenciosa) {
                            agregarNotificacionBot("🔄 Sincronización Completa: Base de datos PostgreSQL al día.")
                        } else if (resumen.huboCambiosRemotos) {
                            agregarNotificacionBot("🔄 Sincronización Automática: Se recibieron actualizaciones desde otro dispositivo.")
                        }
                    }
                    EstadoSincronizacion.SIN_CONEXION -> {
                        if (!silenciosa) {
                            agregarNotificacionBot("📡 Modo Offline: Trabajando con datos locales. Se sincronizará al volver internet.")
                        }
                    }
                    EstadoSincronizacion.ERROR -> {
                        if (!silenciosa) {
                            agregarNotificacionBot("⚠️ Error en la Nube: ${resumen.mensajeError ?: "verifique configuración de Supabase"}")
                        }
                    }
                    else -> Unit
                }
            } finally {
                if (!silenciosa) _isRefreshing.value = false
            }
        }
    }

    /** Inserta un nuevo evento al inicio del feed de la consola Bot Master (máximo 80 entradas). */
    private fun agregarNotificacionBot(mensaje: String) {
        val listaActualizada = (_botNotifications.value.toMutableList()).apply {
            add(0, mensaje)
            if (size > 80) removeAt(lastIndex)
        }
        _botNotifications.value = listaActualizada
    }

    companion object {
        /** Frecuencia de sincronización automática en segundo plano (4 segundos). */
        private const val INTERVALO_SYNC_MS = 4000L
    }
}

/**
 * Fábrica para instanciar [MippciViewModel] inyectándole sus dependencias de datos, sesión y notificaciones.
 */
class MippciViewModelFactory(
    private val repository: PautaRepository,
    private val notificacionHelper: NotificacionPautaHelper? = null,
    private val sesionManager: SesionManager? = null,
    private val onProgramarSyncSegundoPlano: (() -> Unit)? = null,
    private val onCancelarSyncSegundoPlano: (() -> Unit)? = null
) : ViewModelProvider.Factory {
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(MippciViewModel::class.java)) {
            @Suppress("UNCHECKED_CAST")
            return MippciViewModel(
                repository = repository,
                notificacionHelper = notificacionHelper,
                sesionManager = sesionManager,
                onProgramarSyncSegundoPlano = onProgramarSyncSegundoPlano,
                onCancelarSyncSegundoPlano = onCancelarSyncSegundoPlano
            ) as T
        }
        throw IllegalArgumentException("Clase ViewModel desconocida: ${modelClass.name}")
    }
}
