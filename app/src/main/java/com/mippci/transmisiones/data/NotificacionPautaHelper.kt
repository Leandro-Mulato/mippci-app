package com.mippci.transmisiones.data

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.mippci.transmisiones.MainActivity
import com.mippci.transmisiones.R

/**
 * Gestor de notificaciones locales nativas de Android para avisar a un funcionario cuando
 * ha sido asignado ("pautado") a una transmisión especial.
 *
 * Responsabilidades:
 * 1. Crear el canal de notificaciones de alta prioridad en Android 8+ (con sonido y vibración).
 * 2. Registrar en SharedPreferences qué combinaciones `(usuario, pautaId)` ya fueron notificadas
 *    en este dispositivo para evitar alertas duplicadas tras reinicios o resincronizaciones.
 * 3. Emitir la notificación del sistema verificando previamente el permiso `POST_NOTIFICATIONS`.
 */
class NotificacionPautaHelper(private val context: Context) {

    private val appContext = context.applicationContext
    private val preferencias = appContext.getSharedPreferences(NOMBRE_PREFS, Context.MODE_PRIVATE)

    init {
        crearCanalSiEsNecesario()
    }

    /** Crea el canal de notificaciones de Android 8.0+ (Oreo en adelante). */
    private fun crearCanalSiEsNecesario() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val canal = NotificationChannel(
                CANAL_ID,
                "Pautas Asignadas MIPPCI",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Alertas inmediatas cuando eres convocado o pautado a una transmisión."
                enableVibration(true)
            }
            val manager = appContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            manager.createNotificationChannel(canal)
        }
    }

    /** Indica si esta pauta ya fue notificada anteriormente para el usuario indicado en este teléfono. */
    fun yaFueNotificada(username: String, pautaId: String): Boolean {
        val clave = construirClave(username, pautaId)
        val vistas = preferencias.getStringSet(CLAVE_VISTAS, emptySet()).orEmpty()
        return clave in vistas
    }

    /** Guarda la marca persistente de que el usuario ya recibió la notificación de esta pauta. */
    private fun marcarComoNotificada(username: String, pautaId: String) {
        val clave = construirClave(username, pautaId)
        val actual = preferencias.getStringSet(CLAVE_VISTAS, emptySet()).orEmpty().toMutableSet()
        actual.add(clave)
        preferencias.edit().putStringSet(CLAVE_VISTAS, actual).apply()
    }

    /**
     * Evalúa si corresponde notificar al usuario actual por una pauta asignada y, de ser así,
     * dispara la notificación del sistema Android.
     *
     * @return `true` si se emitió una nueva notificación en este momento.
     */
    fun notificarSiCorresponde(username: String, pauta: PautaEntity): Boolean {
        if (pauta.eliminado || pauta.estado.equals("Finalizada", ignoreCase = true)) return false
        if (!MippciConstants.estaUsuarioPautado(pauta.personalAsignado, username)) return false
        if (yaFueNotificada(username, pauta.id)) return false

        // Verificación obligatoria de permiso en tiempo de ejecución para Android 13+ (API 33+)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val permiso = ContextCompat.checkSelfPermission(appContext, Manifest.permission.POST_NOTIFICATIONS)
            if (permiso != PackageManager.PERMISSION_GRANTED) {
                return false
            }
        }

        // Intent que abre la aplicación al tocar la notificación en la barra superior
        val intentAbrir = Intent(appContext, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            appContext,
            pauta.id.hashCode(),
            intentAbrir,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val textoCorto = "${pauta.titulo} • ${pauta.fecha} ${pauta.hora}"
        val textoExpandido = buildString {
            append("Hola $username, has sido pautado(a) para:\n")
            append("🎥 ${pauta.titulo}\n")
            append("📅 ${pauta.fecha} a las ${pauta.hora}\n")
            append("📍 ${pauta.ubicacion}\n")
            append("📡 ${pauta.sateliteNombre} (${pauta.sateliteFrecuencia})")
        }

        val notificacion = NotificationCompat.Builder(appContext, CANAL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("📢 Has sido pautado — MIPPCI")
            .setContentText(textoCorto)
            .setStyle(NotificationCompat.BigTextStyle().bigText(textoExpandido))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setDefaults(NotificationCompat.DEFAULT_ALL)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        return try {
            NotificationManagerCompat.from(appContext).notify(pauta.id.hashCode(), notificacion)
            marcarComoNotificada(username, pauta.id)
            true
        } catch (_: SecurityException) {
            false
        }
    }

    private fun construirClave(username: String, pautaId: String): String =
        "${username.trim().lowercase()}::$pautaId"

    companion object {
        const val CANAL_ID = "canal_pautas_asignadas"
        private const val NOMBRE_PREFS = "mippci_notificaciones_vistas"
        private const val CLAVE_VISTAS = "pautas_notificadas"
    }
}
