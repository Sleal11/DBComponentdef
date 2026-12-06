package com.dbcomponent.api.model;

import java.util.List;
import java.util.Optional;

/**
 * Tabla declarada en el modelo.
 *
 * @param name        nombre
 * @param columns     columnas en orden de declaración
 * @param primaryKey  columnas de la clave primaria (admite clave compuesta; vacía si no se declara)
 * @param foreignKeys claves foráneas (vacía si no hay)
 */
public record TableDefinition(String name, List<ColumnDefinition> columns, List<String> primaryKey,
                              List<ForeignKeyDefinition> foreignKeys) {

    public TableDefinition {
        columns = columns == null ? List.of() : List.copyOf(columns);
        primaryKey = primaryKey == null ? List.of() : List.copyOf(primaryKey);
        foreignKeys = foreignKeys == null ? List.of() : List.copyOf(foreignKeys);
    }

    /**
     * @param columnName nombre de columna (exacto)
     * @return la columna, si existe
     */
    public Optional<ColumnDefinition> findColumn(String columnName) {
        return columns.stream().filter(c -> c.name() != null && c.name().equals(columnName)).findFirst();
    }
}
