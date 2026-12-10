package com.dbcomponent.api.metadata;

import java.util.List;

public record TableMetadata(String name, List<ColumnMetadata> columns, List<String> primaryKeyColumns,
                            List<ForeignKeyMetadata> foreignKeys) {

    public TableMetadata {
        columns = List.copyOf(columns);
        primaryKeyColumns = List.copyOf(primaryKeyColumns);
        foreignKeys = List.copyOf(foreignKeys);
    }

    public boolean isPrimaryKey(String column) {
        return primaryKeyColumns.stream().anyMatch(c -> c.equalsIgnoreCase(column));
    }
}
