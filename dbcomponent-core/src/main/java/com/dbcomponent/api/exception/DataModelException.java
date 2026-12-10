package com.dbcomponent.api.exception;

import java.util.List;

public class DataModelException extends DBComponentException {

    private static final long serialVersionUID = 1L;

    private final List<String> errors;

    public DataModelException(String message, List<String> errors) {
        super(message + (errors.isEmpty() ? "" : ":\n - " + String.join("\n - ", errors)));
        this.errors = List.copyOf(errors);
    }

    public DataModelException(String message, Throwable cause) {
        super(message, cause);
        this.errors = List.of(message);
    }

    public List<String> getErrors() {
        return errors;
    }
}
