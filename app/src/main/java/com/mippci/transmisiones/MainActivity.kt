package com.mippci.transmisiones

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModelProvider
import com.mippci.transmisiones.data.AppDatabase
import com.mippci.transmisiones.data.MippciConstants
import com.mippci.transmisiones.data.NotificacionPautaHelper
import com.mippci.transmisiones.data.PautaBackgroundSyncService
import com.mippci.transmisiones.data.PautaRepository
import com.mippci.transmisiones.data.SesionManager
import com.mippci.transmisiones.data.SupabaseConfig
import com.mippci.transmisiones.data.SupabaseSyncService
import com.mippci.transmisiones.ui.screens.CoordinatorDashboard
import com.mippci.transmisiones.ui.screens.LoginScreen
import com.mippci.transmisiones.ui.screens.PantallaReconfirmacion
import com.mippci.transmisiones.ui.screens.TechnicianDetailScreen
import com.mippci.transmisiones.ui.screens.TechnicianFeed
import com.mippci.transmisiones.ui.theme.MippciTheme
import com.mippci.transmisiones.ui.viewmodel.MippciViewModel
import com.mippci.transmisiones.ui.viewmodel.MippciViewModelFactory

/**
 * Actividad principal y punto de entrada único de la aplicación MIPPCI.
 *
 * Se encarga de:
 * 1. Inicializar la capa de datos: base local Room, configuración de Supabase y cliente PostgREST.
 * 2. Crear el [MippciViewModel] compartido para toda la sesión.
 * 3. Controlar la navegación entre Login, Panel de Coordinación y Flujo Técnico según el rol activo.
 */
class MainActivity : ComponentActivity() {

    private var viewModelRef: MippciViewModel? = null

    /** Lanzador oficial de Android 13+ para solicitar el permiso de notificaciones del sistema. */
    private val solicitarPermisoNotificaciones = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { concedido ->
        if (concedido) {
            viewModelRef?.revisarNotificacionesPautasPendientes()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        // Ensamblaje de dependencias de la capa de datos (offline-first + Supabase + sesión persistente + notificaciones)
        val baseDeDatos = AppDatabase.obtenerBaseDeDatos(this)
        val supabaseConfig = SupabaseConfig(this)
        val syncService = SupabaseSyncService(supabaseConfig)
        val notificacionHelper = NotificacionPautaHelper(this)
        val sesionManager = SesionManager(this)
        val repository = PautaRepository(
            dao = baseDeDatos.pautaDao(),
            supabaseConfig = supabaseConfig,
            syncService = syncService
        )

        // Creación del ViewModel principal usando su Factory
        val factory = MippciViewModelFactory(
            repository = repository,
            notificacionHelper = notificacionHelper,
            sesionManager = sesionManager,
            onProgramarSyncSegundoPlano = {
                PautaBackgroundSyncService.programarSincronizacionPeriodica(applicationContext)
            },
            onCancelarSyncSegundoPlano = {
                PautaBackgroundSyncService.cancelar(applicationContext)
            }
        )
        val viewModel = ViewModelProvider(this, factory)[MippciViewModel::class.java]
        viewModelRef = viewModel

        // Solicita permiso de notificaciones en Android 13+ para avisar cuando el usuario sea pautado
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val estadoPermiso = ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
            if (estadoPermiso != PackageManager.PERMISSION_GRANTED) {
                solicitarPermisoNotificaciones.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }

        setContent {
            MippciTheme {
                val rolUsuario by viewModel.currentUserRole.collectAsState()
                val requiereReconfirmacion by viewModel.requiereReconfirmacion.collectAsState()
                val pautaSeleccionadaId by viewModel.selectedPautaId.collectAsState()

                val estadoPantalla = when {
                    rolUsuario == null -> "login"
                    requiereReconfirmacion -> "reconfirmacion"
                    rolUsuario in MippciConstants.ROLES_COORDINACION -> "coordinador"
                    else -> "tecnico"
                }

                Scaffold(modifier = Modifier.fillMaxSize()) { innerPadding ->
                    // Transición suave entre inicio de sesión, bloqueo por contraseña y pantallas operativas
                    Crossfade(
                        targetState = estadoPantalla,
                        label = "NavegacionPorRol",
                        modifier = Modifier.fillMaxSize()
                    ) { pantalla ->
                        when (pantalla) {
                            // Sin sesión activa -> Pantalla de autenticación y registro
                            "login" -> {
                                LoginScreen(
                                    viewModel = viewModel,
                                    modifier = Modifier.padding(innerPadding)
                                )
                            }
                            // Sesión activa protegida -> Reconfirmación de contraseña (máximo 5 intentos)
                            "reconfirmacion" -> {
                                PantallaReconfirmacion(
                                    viewModel = viewModel,
                                    modifier = Modifier.padding(innerPadding)
                                )
                            }
                            // Roles directivos / coordinación -> Panel completo con 5 pestañas
                            "coordinador" -> {
                                CoordinatorDashboard(
                                    viewModel = viewModel,
                                    onLogout = { viewModel.cerrarSesion() },
                                    modifier = Modifier.padding(innerPadding)
                                )
                            }
                            // Personal técnico en campo -> Cronograma asignado, historial y ficha
                            else -> {
                                if (pautaSeleccionadaId == null) {
                                    TechnicianFeed(
                                        viewModel = viewModel,
                                        onLogout = { viewModel.cerrarSesion() },
                                        onSelectPauta = { viewModel.seleccionarPauta(it) },
                                        modifier = Modifier.padding(innerPadding)
                                    )
                                } else {
                                    TechnicianDetailScreen(
                                        pautaId = pautaSeleccionadaId!!,
                                        viewModel = viewModel,
                                        onBack = { viewModel.seleccionarPauta(null) },
                                        modifier = Modifier.padding(innerPadding)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    /**
     * Al minimizar o salir de la app:
     * 1. Bloquea la pantalla para pedir reconfirmación de contraseña al volver (salvo si solo giró la pantalla).
     * 2. Programa una revisión en segundo plano para seguir recibiendo avisos de pautas nuevas.
     */
    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations) {
            viewModelRef?.bloquearPantallaSiHaySesion()
        }
        PautaBackgroundSyncService.programarRevisionRapida(applicationContext)
    }
}
