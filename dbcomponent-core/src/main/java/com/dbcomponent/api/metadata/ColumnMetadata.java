package com.dbcomponent.api.metadata;

public record ColumnMetadata(String name, String typeName, int size, boolean nullable) {
}
