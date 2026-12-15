package com.mippci.transmisiones.data;

import androidx.annotation.NonNull;
import java.util.Objects;

/**
 * Coordenada geográfica resuelta para posicionar marcadores en el mapa nativo gratuito.
 *
 * <p>Almacena tanto el nombre corto del punto de cobertura como la dirección completa devuelta
 * por OpenStreetMap Nominatim y sus coordenadas decimales WGS84.
 */
public final class UbicacionGeografica {

    private final String nombre;
    private final String direccion;
    private final double lat;
    private final double lon;

    /**
     * Construye una ubicación geográfica inmutable.
     *
     * @param nombre Etiqueta corta del lugar o búsqueda realizada.
     * @param direccion Dirección descriptiva completa.
     * @param lat Latitud en grados decimales (-90 a 90).
     * @param lon Longitud en grados decimales (-180 a 180).
     */
    public UbicacionGeografica(
            @NonNull String nombre,
            @NonNull String direccion,
            double lat,
            double lon
    ) {
        this.nombre = Objects.requireNonNull(nombre, "nombre no puede ser nulo");
        this.direccion = Objects.requireNonNull(direccion, "direccion no puede ser nula");
        this.lat = lat;
        this.lon = lon;
    }

    /** Devuelve la etiqueta corta del punto geográfico. */
    @NonNull
    public String getNombre() {
        return nombre;
    }

    /** Devuelve la dirección completa del punto geográfico. */
    @NonNull
    public String getDireccion() {
        return direccion;
    }

    /** Devuelve la latitud en grados decimales. */
    public double getLat() {
        return lat;
    }

    /** Devuelve la longitud en grados decimales. */
    public double getLon() {
        return lon;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof UbicacionGeografica)) return false;
        UbicacionGeografica that = (UbicacionGeografica) o;
        return Double.compare(that.lat, lat) == 0
                && Double.compare(that.lon, lon) == 0
                && nombre.equals(that.nombre)
                && direccion.equals(that.direccion);
    }

    @Override
    public int hashCode() {
        return Objects.hash(nombre, direccion, lat, lon);
    }

    @NonNull
    @Override
    public String toString() {
        return "UbicacionGeografica{nombre='" + nombre + "', lat=" + lat + ", lon=" + lon + '}';
    }
}
