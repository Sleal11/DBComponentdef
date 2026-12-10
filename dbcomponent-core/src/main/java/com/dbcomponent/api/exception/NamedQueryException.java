package com.dbcomponent.api.exception;

public class NamedQueryException extends DBComponentException {

    private static final long serialVersionUID = 1L;

    public NamedQueryException(String message) {
        super(message);
    }

    public NamedQueryException(String message, Throwable cause) {
        super(message, cause);
    }
}
