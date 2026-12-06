package com.dbcomponent.api.metadata;

/**
 * Clave foránea de una tabla (una entrada por columna; las claves compuestas aparecen como varias
 * entradas con el mismo {@code name}).
 *
 * @param name             nombre de la restricción (puede ser vacío en SQLite)
 * @param column           columna local
 * @param referencedTable  tabla referenciada
 * @param referencedColumn columna referenciada
 */
public record ForeignKeyMetadata(String name, String column, String referencedTable, String referencedColumn) {
}
