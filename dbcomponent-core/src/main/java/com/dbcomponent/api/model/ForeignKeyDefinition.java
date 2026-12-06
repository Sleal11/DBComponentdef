package com.dbcomponent.api.model;

/**
 * Clave foránea declarada en el modelo.
 *
 * @param column           columna local
 * @param referencedTable  tabla referenciada
 * @param referencedColumn columna referenciada
 */
public record ForeignKeyDefinition(String column, String referencedTable, String referencedColumn) {
}
