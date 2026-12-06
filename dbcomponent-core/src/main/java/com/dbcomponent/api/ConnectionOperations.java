package com.dbcomponent.api;

import com.dbcomponent.api.exception.ConnectionException;

import java.util.List;

/**
 * Operaciones de conexión y desconexión (requisitos RF-01 y RF-02).
 *
 * <p>Cada instancia del componente gestiona como máximo <b>una</b> conexión activa.</p>
 */
public interface ConnectionOperations {

    /**
     * Devuelve los gestores de base de datos que el componente sabe manejar.
     * La lista no está fija en el código de la aplicación: depende de los adaptadores registrados.
     *
     * @return descriptores de los gestores disponibles, en orden de registro
     */
    List<DatabaseDescriptor> getSupportedDatabases();

    /**
     * Abre una conexión con la base de datos descrita por {@code config}.
     *
     * @param config parámetros de conexión; {@link ConnectionConfig#getDatabaseType()} elige el gestor
     * @throws ConnectionException si el gestor no está soportado, faltan parámetros, ya existe una
     *                             conexión activa o la base de datos rechaza la conexión
     */
    void connect(ConnectionConfig config);

    /**
     * Cierra la conexión activa y libera sus recursos. Si había una transacción abierta se revierte
     * ({@code ROLLBACK}) antes de cerrar. Si no hay conexión, no hace nada.
     *
     * @throws ConnectionException si el cierre falla (la conexión se da por cerrada igualmente)
     */
    void disconnect();

    /**
     * @return {@code true} si existe una conexión abierta
     */
    boolean isConnected();
}
