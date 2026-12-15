package com.mippci.transmisiones.data;

import androidx.annotation.NonNull;
import java.util.ArrayList;
import java.util.List;

/**
 * Utilidades operativas compartidas escritas en Java para normalización telefónica de WhatsApp,
 * serialización de rutas tácticas y verificación de asignación de funcionarios a pautas.
 *
 * <p>Al mantenerse libre de dependencias de Android UI, puede probarse directamente con JUnit
 * y reutilizarse tanto desde clases Kotlin como desde servicios nativos en Java.
 */
public final class FormateadorOperativo {

    /** Separador seguro empleado para persistir listas de puntos de ruta en una sola columna. */
    public static final String SEPARADOR_RUTA = "||";

    private FormateadorOperativo() {
        // Clase utilitaria estática
    }

    /**
     * Normaliza un número telefónico venezolano al formato internacional exigido por WhatsApp
     * ({@code 58XXXXXXXXXX}).
     *
     * <p>Ejemplos:
     * <ul>
     *   <li>{@code "0412-1234567"} -&gt; {@code "584121234567"}</li>
     *   <li>{@code "+58 414 555 6677"} -&gt; {@code "584145556677"}</li>
     *   <li>{@code "4241112233"} -&gt; {@code "584241112233"}</li>
     * </ul>
     *
     * @param telefono Número telefónico ingresado en cualquier formato.
     * @return Número normalizado únicamente con dígitos.
     */
    @NonNull
    public static String formatearNumeroWhatsApp(@NonNull String telefono) {
        StringBuilder soloDigitos = new StringBuilder();
        for (int i = 0; i < telefono.length(); i++) {
            char c = telefono.charAt(i);
            if (Character.isDigit(c)) {
                soloDigitos.append(c);
            }
        }
        String digitos = soloDigitos.toString();
        if (digitos.startsWith("58")) {
            return digitos;
        }
        if (digitos.startsWith("0") && digitos.length() > 1) {
            return "58" + digitos.substring(1);
        }
        if (digitos.startsWith("4")) {
            return "58" + digitos;
        }
        return digitos;
    }

    /**
     * Convierte una lista de puntos de ruta táctica en una cadena delimitada segura para SQLite/PostgreSQL.
     *
     * @param puntos Lista de paradas o puntos de referencia.
     * @return Cadena serializada lista para persistirse.
     */
    @NonNull
    public static String serializarPuntosRuta(@NonNull List<String> puntos) {
        StringBuilder resultado = new StringBuilder();
        for (String punto : puntos) {
            if (punto == null) continue;
            String limpio = punto.trim();
            if (limpio.isEmpty()) continue;
            if (resultado.length() > 0) {
                resultado.append(SEPARADOR_RUTA);
            }
            resultado.append(limpio);
        }
        return resultado.toString();
    }

    /**
     * Reconstruye la lista ordenada de puntos de ruta a partir de su representación serializada.
     *
     * @param serializado Cadena persistida en base de datos.
     * @return Lista limpia de puntos de ruta sin entradas vacías.
     */
    @NonNull
    public static List<String> deserializarPuntosRuta(@NonNull String serializado) {
        List<String> puntos = new ArrayList<>();
        if (serializado == null || serializado.trim().isEmpty()) {
            return puntos;
        }
        String[] partes = serializado.split("\\|\\|");
        for (String parte : partes) {
            String limpio = parte.trim();
            if (!limpio.isEmpty()) {
                puntos.add(limpio);
            }
        }
        return puntos;
    }

    /**
     * Comprueba con precisión si un funcionario específico figura dentro de la cadena
     * {@code personalAsignado} de una pauta (formato: {@code "Nombre Apellido (Rol), Otro (Rol)"}).
     *
     * @param personalAsignado Lista textual de personal convocado a la pauta.
     * @param username Nombre de usuario a verificar.
     * @return {@code true} si el funcionario está incluido en la convocatoria.
     */
    public static boolean estaUsuarioPautado(@NonNull String personalAsignado, @NonNull String username) {
        String buscado = username.trim();
        if (buscado.isEmpty() || personalAsignado.trim().isEmpty()) {
            return false;
        }
        String[] entradas = personalAsignado.split(",");
        for (String entrada : entradas) {
            int idxParentesis = entrada.indexOf('(');
            String nombreSolo = (idxParentesis >= 0 ? entrada.substring(0, idxParentesis) : entrada).trim();
            if (nombreSolo.equalsIgnoreCase(buscado)) {
                return true;
            }
        }
        return false;
    }
}
