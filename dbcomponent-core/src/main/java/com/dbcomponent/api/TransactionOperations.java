package com.dbcomponent.api;

import com.dbcomponent.api.exception.TransactionException;

/**
 * Gestión de transacciones (requisito RF-05).
 *
 * <p>Ofrece dos estilos sobre la misma conexión:</p>
 * <ol>
 *   <li><b>Explícito:</b> {@link #beginTransaction()}, operaciones, y luego {@link #commit()} o
 *       {@link #rollback()}.</li>
 *   <li><b>Con callback:</b> {@link #executeInTransaction(TransactionCallback)} confirma si el bloque
 *       termina bien y revierte automáticamente si lanza cualquier excepción.</li>
 * </ol>
 *
 * <p>Fuera de una transacción cada sentencia se confirma automáticamente (modo auto-commit).</p>
 */
public interface TransactionOperations {

    /**
     * Inicia una transacción: las sentencias siguientes no se confirman hasta {@link #commit()}.
     *
     * @throws TransactionException si ya hay una transacción activa
     * @throws com.dbcomponent.api.exception.ConnectionException si no hay conexión
     */
    void beginTransaction();

    /**
     * Confirma ({@code COMMIT}) la transacción activa. Si la confirmación falla, la transacción se
     * revierte y se lanza la excepción.
     *
     * @throws TransactionException si no hay transacción activa o la confirmación falla
     */
    void commit();

    /**
     * Revierte ({@code ROLLBACK}) la transacción activa.
     *
     * @throws TransactionException si no hay transacción activa o la reversión falla
     */
    void rollback();

    /**
     * @return {@code true} si hay una conexión con una transacción iniciada y sin terminar
     */
    boolean isTransactionActive();

    /**
     * Ejecuta un bloque de operaciones como una única transacción.
     *
     * <pre>{@code
     * db.executeInTransaction(ops -> {
     *     ops.executeUpdate("INSERT INTO usuarios VALUES (?, ?)", 1, "Ana");
     *     ops.executeUpdate("INSERT INTO pedidos VALUES (?, ?)", 10, 1);
     *     return null;
     * });
     * }</pre>
     *
     * @param callback bloque a ejecutar; recibe solo operaciones de consulta
     * @param <T>      tipo del valor devuelto por el bloque
     * @return el valor devuelto por el bloque, tras el {@code COMMIT}
     * @throws TransactionException si ya hay una transacción activa o el {@code COMMIT} falla
     * @throws RuntimeException     cualquier excepción lanzada por el bloque se relanza tras el
     *                              {@code ROLLBACK}
     */
    <T> T executeInTransaction(TransactionCallback<T> callback);
}
