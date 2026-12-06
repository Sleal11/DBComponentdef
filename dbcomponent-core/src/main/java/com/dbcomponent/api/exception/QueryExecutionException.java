package com.dbcomponent.api.exception;

/**
 * Error al ejecutar una sentencia SQL (sintaxis inválida, restricción violada, número de
 * parámetros incorrecto...). Conserva el SQL que falló para facilitar el diagnóstico.
 */
public class QueryExecutionException extends DBComponentException {

    private static final long serialVersionUID = 1L;

    private final String sql;

    public QueryExecutionException(String message, String sql) {
        super(message);
        this.sql = sql;
    }

    public QueryExecutionException(String message, String sql, Throwable cause) {
        super(message, cause);
        this.sql = sql;
    }

    /** @return sentencia SQL que provocó el error (puede ser {@code null}) */
    public String getSql() {
        return sql;
    }
}
