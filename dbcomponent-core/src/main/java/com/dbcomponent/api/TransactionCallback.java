package com.dbcomponent.api;

/**
 * Bloque de operaciones que se ejecuta dentro de una transacción
 * (ver {@link TransactionOperations#executeInTransaction(TransactionCallback)}).
 *
 * <p>Recibe solo {@link QueryOperations}: dentro del bloque se puede consultar y modificar datos,
 * pero no conectar, desconectar ni confirmar la transacción manualmente.</p>
 *
 * @param <T> tipo del resultado del bloque (use {@code Void} y devuelva {@code null} si no hay)
 */
@FunctionalInterface
public interface TransactionCallback<T> {

    /**
     * @param ops operaciones de consulta ligadas a la transacción en curso
     * @return resultado del bloque
     */
    T doInTransaction(QueryOperations ops);
}
