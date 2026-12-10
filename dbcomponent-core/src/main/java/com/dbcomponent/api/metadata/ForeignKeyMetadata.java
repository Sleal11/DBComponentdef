package com.dbcomponent.api.metadata;

public record ForeignKeyMetadata(String name, String column, String referencedTable, String referencedColumn) {
}
