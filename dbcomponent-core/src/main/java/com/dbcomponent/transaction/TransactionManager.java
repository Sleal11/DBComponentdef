package com.dbcomponent.transaction;

import com.dbcomponent.api.QueryOperations;
import com.dbcomponent.api.TransactionCallback;
import com.dbcomponent.api.exception.TransactionException;
import com.dbcomponent.connection.ConnectionProvider;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.Objects;

public final class TransactionManager {

    private final ConnectionProvider connectionProvider;

    public TransactionManager(ConnectionProvider connectionProvider) {
        this.connectionProvider = Objects.requireNonNull(connectionProvider, "connectionProvider");
    }

    public void begin() {
        Connection connection = connectionProvider.getConnection();
        try {
            if (!connection.getAutoCommit()) {
                throw new TransactionException("Ya hay una transacción activa. Confirme o revierta antes de iniciar otra.");
            }
            connection.setAutoCommit(false);
        } catch (SQLException e) {
            throw new TransactionException("No se pudo iniciar la transacción: " + e.getMessage(), e);
        }
    }

    public void commit() {
        Connection connection = requireActiveTransaction("confirmar");
        try {
            connection.commit();
        } catch (SQLException e) {
            TransactionException failure = new TransactionException(
                    "Falló el COMMIT; la transacción se ha revertido: " + e.getMessage(), e);
            rollbackQuietly(connection, failure);
            throw failure;
        } finally {
            restoreAutoCommit(connection);
        }
    }

    public void rollback() {
        Connection connection = requireActiveTransaction("revertir");
        try {
            connection.rollback();
        } catch (SQLException e) {
            throw new TransactionException("Falló el ROLLBACK: " + e.getMessage(), e);
        } finally {
            restoreAutoCommit(connection);
        }
    }

    public boolean isActive() {
        if (!connectionProvider.isConnected()) {
            return false;
        }
        try {
            return !connectionProvider.getConnection().getAutoCommit();
        } catch (SQLException e) {
            throw new TransactionException("No se pudo consultar el estado de la transacción: " + e.getMessage(), e);
        }
    }

    public <T> T execute(TransactionCallback<T> callback, QueryOperations ops) {
        Objects.requireNonNull(callback, "callback");
        begin();
        T result;
        try {
            result = callback.doInTransaction(ops);
        } catch (RuntimeException | Error e) {
            try {
                Connection connection = connectionProvider.getConnection();
                rollbackQuietly(connection, e);
                restoreAutoCommit(connection);
            } catch (RuntimeException secondary) {
                e.addSuppressed(secondary);
            }
            throw e;
        }
        commit();
        return result;
    }

    private Connection requireActiveTransaction(String action) {
        if (!isActive()) {
            throw new TransactionException("No hay ninguna transacción activa que " + action + ".");
        }
        return connectionProvider.getConnection();
    }

    private static void rollbackQuietly(Connection connection, Throwable original) {
        try {
            connection.rollback();
        } catch (SQLException e) {
            original.addSuppressed(e);
        }
    }

    private static void restoreAutoCommit(Connection connection) {
        try {
            if (!connection.isClosed()) {
                connection.setAutoCommit(true);
            }
        } catch (SQLException e) {
            throw new TransactionException("No se pudo restaurar el modo auto-commit: " + e.getMessage(), e);
        }
    }
}
