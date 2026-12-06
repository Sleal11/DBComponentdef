package com.dbcomponent.connection;

import com.dbcomponent.adapter.AdapterRegistry;
import com.dbcomponent.adapter.DatabaseAdapter;
import com.dbcomponent.api.ConnectionConfig;
import com.dbcomponent.api.exception.ConnectionException;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.Objects;

/**
 * Abre, mantiene y cierra la única conexión activa del componente.
 *
 * <p>No sabe nada de PostgreSQL ni de SQLite: obtiene del {@link AdapterRegistry} el
 * {@link DatabaseAdapter} correspondiente y le delega la apertura (polimorfismo).</p>
 */
public final class ConnectionManager implements ConnectionProvider {

    private final AdapterRegistry registry;
    private Connection connection;
    private DatabaseAdapter activeAdapter;

    /**
     * @param registry gestores disponibles
     */
    public ConnectionManager(AdapterRegistry registry) {
        this.registry = Objects.requireNonNull(registry, "registry");
    }

    /**
     * @return gestores disponibles
     */
    public AdapterRegistry getRegistry() {
        return registry;
    }

    /**
     * Abre una conexión.
     *
     * @param config parámetros de conexión
     * @throws ConnectionException si ya hay una conexión, el gestor no existe, faltan parámetros o
     *                             la base de datos rechaza la conexión
     */
    public void connect(ConnectionConfig config) {
        Objects.requireNonNull(config, "config");
        synchronized (this) {
            if (isConnected()) {
                throw new ConnectionException("Ya existe una conexión activa. Desconecte antes de abrir otra.");
            }
        }
        DatabaseAdapter adapter = registry.get(config.getDatabaseType());
        Connection opened;
        try {
            // Se abre fuera del bloqueo: una conexión de red puede tardar y no debe bloquear a
            // quien solo consulta el estado (por ejemplo, una interfaz gráfica).
            opened = adapter.openConnection(config);
        } catch (SQLException e) {
            throw new ConnectionException("No se pudo conectar a " + adapter.getDescriptor().displayName()
                    + ": " + e.getMessage(), e);
        }
        synchronized (this) {
            if (isConnected()) {
                closeQuietly(opened);
                throw new ConnectionException("Ya existe una conexión activa. Desconecte antes de abrir otra.");
            }
            this.connection = opened;
            this.activeAdapter = adapter;
        }
    }

    private static void closeQuietly(Connection connection) {
        try {
            connection.close();
        } catch (SQLException ignored) {
            // La conexión sobrante se descarta igualmente.
        }
    }

    /**
     * Cierra la conexión. Si hay una transacción pendiente, primero la revierte. Es idempotente.
     *
     * @throws ConnectionException si el cierre falla (el estado queda igualmente "desconectado")
     */
    public synchronized void disconnect() {
        if (connection == null) {
            return;
        }
        Connection toClose = connection;
        connection = null;
        activeAdapter = null;
        SQLException failure = null;
        try {
            if (!toClose.isClosed() && !toClose.getAutoCommit()) {
                toClose.rollback();   // nunca se confirma trabajo de forma implícita
            }
        } catch (SQLException e) {
            failure = e;
        }
        try {
            toClose.close();
        } catch (SQLException e) {
            if (failure == null) {
                failure = e;
            } else {
                failure.addSuppressed(e);
            }
        }
        if (failure != null) {
            throw new ConnectionException("Error al cerrar la conexión: " + failure.getMessage(), failure);
        }
    }

    @Override
    public synchronized boolean isConnected() {
        try {
            return connection != null && !connection.isClosed();
        } catch (SQLException e) {
            return false;
        }
    }

    @Override
    public synchronized Connection getConnection() {
        if (!isConnected()) {
            throw new ConnectionException("No hay conexión activa. Llame a connect() primero.");
        }
        return connection;
    }

    @Override
    public synchronized DatabaseAdapter getActiveAdapter() {
        if (!isConnected()) {
            throw new ConnectionException("No hay conexión activa. Llame a connect() primero.");
        }
        return activeAdapter;
    }
}
