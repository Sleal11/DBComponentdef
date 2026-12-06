package com.dbcomponent.api.exception;

/**
 * Error en la gestión de transacciones: iniciar una transacción ya activa, confirmar o revertir
 * sin transacción, o fallo del {@code COMMIT}/{@code ROLLBACK}.
 */
public class TransactionException extends DBComponentException {

    private static final long serialVersionUID = 1L;

    public TransactionException(String message) {
        super(message);
    }

    public TransactionException(String message, Throwable cause) {
        super(message, cause);
    }
}
