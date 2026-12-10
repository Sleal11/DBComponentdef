package com.dbcomponent.api.exception;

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

    public String getSql() {
        return sql;
    }
}
