package com.dbcomponent.api.model;

public record ForeignKeyDefinition(String column, String referencedTable, String referencedColumn) {
}
