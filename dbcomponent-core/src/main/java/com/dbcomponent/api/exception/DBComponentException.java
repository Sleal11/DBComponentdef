package com.dbcomponent.api.exception;

/**
 * Excepción base de todos los errores del componente.
 *
 * <p>Es no comprobada ({@link RuntimeException}) para no obligar a la aplicación a depender de
 * {@code java.sql.SQLException} y para poder usarse dentro de lambdas. Cuando el error proviene de
 * JDBC, la {@code SQLException} original se conserva como causa ({@link #getCause()}).</p>
 *
 * <p>Una aplicación puede capturar una subclase concreta o, de forma polimórfica, esta clase para
 * tratar cualquier error del componente.</p>
 */
public class DBComponentException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public DBComponentException(String message) {
        super(message);
    }

    public DBComponentException(String message, Throwable cause) {
        super(message, cause);
    }
}
