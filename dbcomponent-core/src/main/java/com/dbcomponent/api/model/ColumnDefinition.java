package com.dbcomponent.api.model;

/**
 * Columna declarada en el modelo.
 *
 * @param name     nombre
 * @param type     tipo de dato declarado (texto libre, p. ej. "INTEGER", "VARCHAR")
 * @param length   longitud opcional (p. ej. 100 en VARCHAR(100)), o {@code null}
 * @param nullable {@code true} si admite {@code NULL} (por defecto en el YAML: {@code true})
 */
public record ColumnDefinition(String name, String type, Integer length, boolean nullable) {

    /** @return el tipo con su longitud, p. ej. {@code VARCHAR(100)} */
    public String fullType() {
        return length == null ? String.valueOf(type) : type + "(" + length + ")";
    }
}
