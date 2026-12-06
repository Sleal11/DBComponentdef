package com.dbcomponent.api.exception;

import java.util.List;

/**
 * Error al cargar o validar el modelo de datos YAML. Acumula <b>todos</b> los errores encontrados
 * (no solo el primero) para que puedan mostrarse juntos.
 */
public class DataModelException extends DBComponentException {

    private static final long serialVersionUID = 1L;

    private final List<String> errors;

    /**
     * @param message resumen del problema
     * @param errors  lista detallada de errores
     */
    public DataModelException(String message, List<String> errors) {
        super(message + (errors.isEmpty() ? "" : ":\n - " + String.join("\n - ", errors)));
        this.errors = List.copyOf(errors);
    }

    public DataModelException(String message, Throwable cause) {
        super(message, cause);
        this.errors = List.of(message);
    }

    /** @return errores detallados (nunca vacía) */
    public List<String> getErrors() {
        return errors;
    }
}
