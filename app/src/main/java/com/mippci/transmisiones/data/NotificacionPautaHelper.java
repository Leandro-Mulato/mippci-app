package com.mippci.transmisiones.data;

import android.Manifest;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.Build;
import androidx.annotation.NonNull;
import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;
import androidx.core.content.ContextCompat;
import com.mippci.transmisiones.MainActivity;
import com.mippci.transmisiones.R;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

/**
 * Gestor nativo de notificaciones locales de Android para alertar al funcionario cuando
 * ha sido asignado ("pautado") a una transmisión especial del MIPPCI.
 *
 * <p>Responsabilidades principales:
 * <ol>
 *   <li>Crear el canal de notificaciones de alta prioridad en Android 8.0+ (con sonido y vibración).</li>
 *   <li>Registrar en {@link SharedPreferences} cada combinación {@code usuario::pautaId} ya notificada
 *       en el dispositivo para impedir alertas duplicadas tras sincronizaciones repetidas.</li>
 *   <li>Verificar el permiso {@code POST_NOTIFICATIONS} en Android 13+ antes de emitir la alerta.</li>
 * </ol>
 */
public class NotificacionPautaHelper {

    /** Identificador oficial del canal de notificaciones para pautas asignadas. */
    public static final String CANAL_ID = "canal_pautas_asignadas";

    private static final String NOMBRE_PREFS = "mippci_notificaciones_vistas";
    private static final String CLAVE_VISTAS = "pautas_notificadas";

    private final Context appContext;
    private final SharedPreferences preferencias;

    /**
     * Inicializa el gestor y registra el canal de notificaciones si la versión de Android lo exige.
     *
     * @param context Contexto de Android.
     */
    public NotificacionPautaHelper(@NonNull Context context) {
        this.appContext = context.getApplicationContext();
        this.preferencias = appContext.getSharedPreferences(NOMBRE_PREFS, Context.MODE_PRIVATE);
        crearCanalSiEsNecesario();
    }

    /** Crea el canal de notificaciones de alta prioridad en Android 8.0 (API 26) o superior. */
    private void crearCanalSiEsNecesario() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel canal = new NotificationChannel(
                    CANAL_ID,
                    "Pautas Asignadas MIPPCI",
                    NotificationManager.IMPORTANCE_HIGH
            );
            canal.setDescription("Alertas inmediatas cuando eres convocado o pautado a una transmisión.");
            canal.enableVibration(true);

            NotificationManager manager =
                    (NotificationManager) appContext.getSystemService(Context.NOTIFICATION_SERVICE);
            if (manager != null) {
                manager.createNotificationChannel(canal);
            }
        }
    }

    /** Indica si una pauta específica ya fue notificada previamente al usuario en este dispositivo. */
    public boolean yaFueNotificada(@NonNull String username, @NonNull String pautaId) {
        String clave = construirClave(username, pautaId);
        Set<String> vistas = preferencias.getStringSet(CLAVE_VISTAS, null);
        return vistas != null && vistas.contains(clave);
    }

    /** Registra de forma persistente que la notificación para esta pauta ya fue entregada. */
    private void marcarComoNotificada(@NonNull String username, @NonNull String pautaId) {
        String clave = construirClave(username, pautaId);
        Set<String> existentes = preferencias.getStringSet(CLAVE_VISTAS, null);
        Set<String> actualizadas = existentes != null ? new HashSet<>(existentes) : new HashSet<>();
        actualizadas.add(clave);
        preferencias.edit().putStringSet(CLAVE_VISTAS, actualizadas).apply();
    }

    /**
     * Evalúa si corresponde notificar al usuario actual por una pauta asignada y, en caso
     * afirmativo, emite la notificación nativa en la barra de estado de Android.
     *
     * @param username Nombre del funcionario con sesión activa.
     * @param pauta Entidad de pauta sincronizada desde Room/Supabase.
     * @return {@code true} si se mostró una nueva notificación en esta llamada.
     */
    public boolean notificarSiCorresponde(@NonNull String username, @NonNull PautaEntity pauta) {
        if (pauta.getEliminado() || "Finalizada".equalsIgnoreCase(pauta.getEstado())) {
            return false;
        }
        if (!FormateadorOperativo.estaUsuarioPautado(pauta.getPersonalAsignado(), username)) {
            return false;
        }
        if (yaFueNotificada(username, pauta.getId())) {
            return false;
        }

        // Verificación obligatoria de permiso en tiempo de ejecución para Android 13+ (API 33+)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            int permiso = ContextCompat.checkSelfPermission(
                    appContext,
                    Manifest.permission.POST_NOTIFICATIONS
            );
            if (permiso != PackageManager.PERMISSION_GRANTED) {
                return false;
            }
        }

        Intent intentAbrir = new Intent(appContext, MainActivity.class);
        intentAbrir.setFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP);

        PendingIntent pendingIntent = PendingIntent.getActivity(
                appContext,
                pauta.getId().hashCode(),
                intentAbrir,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );

        String textoCorto = pauta.getTitulo() + " • " + pauta.getFecha() + " " + pauta.getHora();
        String textoExpandido = "Hola " + username + ", has sido pautado(a) para:\n"
                + "🎥 " + pauta.getTitulo() + "\n"
                + "📅 " + pauta.getFecha() + " a las " + pauta.getHora() + "\n"
                + "📍 " + pauta.getUbicacion() + "\n"
                + "📡 " + pauta.getSateliteNombre() + " (" + pauta.getSateliteFrecuencia() + ")";

        NotificationCompat.Builder builder = new NotificationCompat.Builder(appContext, CANAL_ID)
                .setSmallIcon(R.mipmap.ic_launcher)
                .setContentTitle("📢 Has sido pautado — MIPPCI")
                .setContentText(textoCorto)
                .setStyle(new NotificationCompat.BigTextStyle().bigText(textoExpandido))
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setDefaults(NotificationCompat.DEFAULT_ALL)
                .setAutoCancel(true)
                .setContentIntent(pendingIntent);

        try {
            NotificationManagerCompat.from(appContext).notify(pauta.getId().hashCode(), builder.build());
            marcarComoNotificada(username, pauta.getId());
            return true;
        } catch (SecurityException ex) {
            return false;
        }
    }

    @NonNull
    private String construirClave(@NonNull String username, @NonNull String pautaId) {
        return username.trim().toLowerCase(Locale.ROOT) + "::" + pautaId;
    }
}
