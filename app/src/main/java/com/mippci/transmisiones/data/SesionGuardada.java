package com.mippci.transmisiones.data;

import androidx.annotation.NonNull;
import java.util.Objects;

/**
 * Modelo inmutable que representa los datos de la sesión activa almacenados de forma
 * persistente en el dispositivo Android.
 *
 * <p>Se mantiene en Java para interoperar directamente con {@link SesionManager},
 * el servicio en segundo plano y los ViewModels de Jetpack Compose.
 */
public final class SesionGuardada {

    private final String username;
    private final String rol;

    /**
     * Construye una sesión guardada válida.
     *
     * @param username Nombre de usuario autenticado (ej. "Administrador" o "Leandro Mulato").
     * @param rol Rol operativo asignado al funcionario.
     */
    public SesionGuardada(@NonNull String username, @NonNull String rol) {
        this.username = Objects.requireNonNull(username, "username no puede ser nulo");
        this.rol = Objects.requireNonNull(rol, "rol no puede ser nulo");
    }

    /** Devuelve el nombre de usuario autenticado. */
    @NonNull
    public String getUsername() {
        return username;
    }

    /** Devuelve el rol operativo asignado al usuario. */
    @NonNull
    public String getRol() {
        return rol;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof SesionGuardada)) return false;
        SesionGuardada that = (SesionGuardada) o;
        return username.equals(that.username) && rol.equals(that.rol);
    }

    @Override
    public int hashCode() {
        return Objects.hash(username, rol);
    }

    @NonNull
    @Override
    public String toString() {
        return "SesionGuardada{username='" + username + "', rol='" + rol + "'}";
    }
}
