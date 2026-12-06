package com.dbcomponent.api.metadata;

/**
 * Columna de una tabla existente en la base de datos.
 *
 * @param name     nombre de la columna
 * @param typeName tipo de dato tal como lo informa el gestor (p. ej. "int4", "VARCHAR")
 * @param size     tamaño o precisión informada por el driver (0 si no aplica)
 * @param nullable {@code true} si admite {@code NULL}
 */
public record ColumnMetadata(String name, String typeName, int size, boolean nullable) {
}
