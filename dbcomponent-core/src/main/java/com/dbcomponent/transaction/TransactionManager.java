package com.dbcomponent.transaction;

import com.dbcomponent.api.QueryOperations;
import com.dbcomponent.api.TransactionCallback;
import com.dbcomponent.api.exception.TransactionException;
import com.dbcomponent.connection.ConnectionProvider;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.Objects;

/**
 * Gestiona las transacciones sobre la conexión activa.
 *
 * <p>El estado de la transacción no se guarda en ninguna variable propia: la única fuente de verdad
 * es {@link Connection#getAutoCommit()} ({@code false} = transacción en curso). Así el estado nunca
 * puede quedar desincronizado con el de la conexión real.</p>
 *
 * <p>Tras {@code COMMIT} o {@code ROLLBACK} siempre se restaura el modo auto-commit, de modo que
 * las sentencias posteriores vuelven a confirmarse individualmente.</p>
 */
public final class TransactionManager {

    private final ConnectionProvider connectionProvider;

    /**
     * @param connectionProvider origen de la conexión activa (la misma que usa {@code QueryExecutor})
     */
    public TransactionManager(ConnectionProvider connectionProvider) {
        this.connectionProvider = Objects.requireNonNull(connectionProvider, "connectionProvider");
    }

    /**
     * Inicia una transacción desactivando el auto-commit.
     *
     * @throws TransactionException si ya hay una transacción activa
     */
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

    /**
     * Confirma la transacción. Si el {@code COMMIT} falla, revierte y restaura el auto-commit.
     *
     * @throws TransactionException si no hay transacción activa o el {@code COMMIT} falla
     */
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

    /**
     * Revierte la transacción y restaura el auto-commit.
     *
     * @throws TransactionException si no hay transacción activa o el {@code ROLLBACK} falla
     */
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

    /**
     * @return {@code true} si hay conexión y una transacción en curso
     */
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

    /**
     * Ejecuta el bloque en una transacción: {@code COMMIT} si termina bien, {@code ROLLBACK} si lanza
     * cualquier excepción (que se relanza tal cual).
     *
     * @param callback bloque de operaciones
     * @param ops      operaciones de consulta que recibe el bloque
     * @param <T>      tipo del resultado
     * @return resultado del bloque
     */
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
                e.addSuppressed(secondary);   // nunca se pierde el error original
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
