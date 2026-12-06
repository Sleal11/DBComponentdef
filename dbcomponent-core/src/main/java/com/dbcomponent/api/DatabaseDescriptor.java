package com.dbcomponent.api;

import java.util.Objects;

/**
 * Descripción de un gestor soportado por el componente. Permite que una aplicación construya su
 * formulario de conexión sin conocer de antemano qué gestores existen.
 *
 * @param id          identificador usado en {@link ConnectionConfig#getDatabaseType()} (p. ej. {@code "sqlite"})
 * @param displayName nombre legible (p. ej. {@code "SQLite"})
 * @param fileBased   {@code true} si la base de datos es un archivo local (sin servidor, sin usuario)
 * @param defaultPort puerto por defecto del servidor, o {@code 0} si no aplica
 */
public record DatabaseDescriptor(String id, String displayName, boolean fileBased, int defaultPort) {

    public DatabaseDescriptor {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(displayName, "displayName");
    }

    @Override
    public String toString() {
        return displayName;
    }
}
