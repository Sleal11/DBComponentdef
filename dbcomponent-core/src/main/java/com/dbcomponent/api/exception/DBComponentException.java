package com.dbcomponent.api.exception;

public class DBComponentException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public DBComponentException(String message) {
        super(message);
    }

    public DBComponentException(String message, Throwable cause) {
        super(message, cause);
    }
}
