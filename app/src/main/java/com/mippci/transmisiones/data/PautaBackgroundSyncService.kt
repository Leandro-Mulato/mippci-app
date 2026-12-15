package com.mippci.transmisiones.data

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Servicio nativo en segundo plano (`JobService` de Android) para verificar pautas nuevas en Supabase
 * incluso cuando el usuario minimizó o cerró la aplicación.
 *
 * Funcionamiento:
 * 1. Lee el usuario autenticado guardado en [SesionManager]. Si no hay sesión abierta, termina sin consumir red.
 * 2. Sincroniza la base local Room con PostgreSQL (Supabase).
 * 3. Revisa si existen pautas activas nuevas donde figure ese usuario y dispara la notificación
 *    nativa del sistema a través de [NotificacionPautaHelper].
 */
class PautaBackgroundSyncService : JobService() {

    private var scopeServicio: CoroutineScope? = null
    private var tareaActiva: Job? = null

    override fun onStartJob(params: JobParameters?): Boolean {
        val sesion = SesionManager(this).obtenerSesion()
        if (sesion == null) {
            // Sin sesión iniciada no corresponde buscar ni emitir notificaciones
            return false
        }

        val nuevoScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        scopeServicio = nuevoScope

        tareaActiva = nuevoScope.launch {
            try {
                val db = AppDatabase.obtenerBaseDeDatos(applicationContext)
                val config = SupabaseConfig(applicationContext)
                if (config.estaConfigurada()) {
                    val repo = PautaRepository(
                        dao = db.pautaDao(),
                        supabaseConfig = config,
                        syncService = SupabaseSyncService(config)
                    )
                    repo.sincronizarTodo()

                    // Verifica si el usuario aún sigue activo tras sincronizar
                    val usuarioActualizado = repo.obtenerUsuarioActivo(sesion.username)
                    if (usuarioActualizado != null && usuarioActualizado.rol != "Pendiente") {
                        val pautasActivas = repo.pautasActivas.first()
                        val helper = NotificacionPautaHelper(applicationContext)
                        for (pauta in pautasActivas) {
                            helper.notificarSiCorresponde(usuarioActualizado.username, pauta)
                        }
                    }
                }
            } catch (e: Exception) {
                Log.w(TAG, "Sincronización en segundo plano omitida: ${e.message}")
            } finally {
                jobFinished(params, false)
            }
        }
        return true
    }

    override fun onStopJob(params: JobParameters?): Boolean {
        tareaActiva?.cancel()
        scopeServicio?.cancel()
        return true
    }

    companion object {
        private const val TAG = "PautaBgSyncService"
        private const val JOB_ID_PERIODICO = 202601
        private const val JOB_ID_RAPIDO = 202602
        private const val INTERVALO_MINIMO_PERIODICO_MS = 15L * 60L * 1000L // 15 minutos (mínimo oficial Android)

        /**
         * Programa la sincronización periódica en segundo plano (cada 15 min con red disponible)
         * mientras haya una sesión iniciada en el dispositivo.
         */
        fun programarSincronizacionPeriodica(context: Context) {
            val scheduler = context.getSystemService(Context.JOB_SCHEDULER_SERVICE) as? JobScheduler ?: return
            val componente = ComponentName(context.applicationContext, PautaBackgroundSyncService::class.java)
            val jobInfo = JobInfo.Builder(JOB_ID_PERIODICO, componente)
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                .setPeriodic(INTERVALO_MINIMO_PERIODICO_MS)
                .build()
            scheduler.schedule(jobInfo)
        }

        /**
         * Programa una revisión rápida adicional ~45 segundos después de pasar la app a segundo plano
         * para entregar notificaciones pronto aunque el usuario salga de la aplicación.
         */
        fun programarRevisionRapida(context: Context) {
            if (SesionManager(context).obtenerSesion() == null) return
            val scheduler = context.getSystemService(Context.JOB_SCHEDULER_SERVICE) as? JobScheduler ?: return
            val componente = ComponentName(context.applicationContext, PautaBackgroundSyncService::class.java)
            val jobInfo = JobInfo.Builder(JOB_ID_RAPIDO, componente)
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                .setMinimumLatency(45_000L)
                .setOverrideDeadline(90_000L)
                .build()
            scheduler.schedule(jobInfo)
        }

        /** Cancela todas las tareas en segundo plano cuando el usuario cierra sesión explícitamente. */
        fun cancelar(context: Context) {
            val scheduler = context.getSystemService(Context.JOB_SCHEDULER_SERVICE) as? JobScheduler ?: return
            scheduler.cancel(JOB_ID_PERIODICO)
            scheduler.cancel(JOB_ID_RAPIDO)
        }
    }
}
