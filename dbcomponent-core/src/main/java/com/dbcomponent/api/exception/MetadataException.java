package com.dbcomponent.api.exception;

/**
 * Error al leer los metadatos de la base de datos (p. ej. tabla inexistente).
 */
public class MetadataException extends DBComponentException {

    private static final long serialVersionUID = 1L;

    public MetadataException(String message) {
        super(message);
    }

    public MetadataException(String message, Throwable cause) {
        super(message, cause);
    }
}
