package com.dbcomponent.api.model;

import java.util.List;
import java.util.Optional;

public record DataModel(String name, String version, List<TableDefinition> tables) {

    public DataModel {
        tables = tables == null ? List.of() : List.copyOf(tables);
    }

    public Optional<TableDefinition> findTable(String tableName) {
        return tables.stream().filter(t -> t.name() != null && t.name().equals(tableName)).findFirst();
    }
}
