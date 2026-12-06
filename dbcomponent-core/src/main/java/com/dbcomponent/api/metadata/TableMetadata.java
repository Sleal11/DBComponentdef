package com.dbcomponent.api.metadata;

import java.util.List;

/**
 * Estructura de una tabla existente en la base de datos.
 *
 * @param name              nombre de la tabla
 * @param columns           columnas en orden de definición
 * @param primaryKeyColumns columnas de la clave primaria en orden (vacía si no tiene)
 * @param foreignKeys       claves foráneas (vacía si no tiene)
 */
public record TableMetadata(String name, List<ColumnMetadata> columns, List<String> primaryKeyColumns,
                            List<ForeignKeyMetadata> foreignKeys) {

    public TableMetadata {
        columns = List.copyOf(columns);
        primaryKeyColumns = List.copyOf(primaryKeyColumns);
        foreignKeys = List.copyOf(foreignKeys);
    }

    /**
     * @param column nombre de columna
     * @return {@code true} si la columna forma parte de la clave primaria
     */
    public boolean isPrimaryKey(String column) {
        return primaryKeyColumns.stream().anyMatch(c -> c.equalsIgnoreCase(column));
    }
}
