package com.dbcomponent.connection;

import com.dbcomponent.adapter.AdapterRegistry;
import com.dbcomponent.adapter.DatabaseAdapter;
import com.dbcomponent.api.ConnectionConfig;
import com.dbcomponent.api.exception.ConnectionException;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.Objects;

public final class ConnectionManager implements ConnectionProvider {

    private final AdapterRegistry registry;
    private Connection connection;
    private DatabaseAdapter activeAdapter;

    public ConnectionManager(AdapterRegistry registry) {
        this.registry = Objects.requireNonNull(registry, "registry");
    }

    public AdapterRegistry getRegistry() {
        return registry;
    }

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
        }
    }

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
                toClose.rollback();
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
