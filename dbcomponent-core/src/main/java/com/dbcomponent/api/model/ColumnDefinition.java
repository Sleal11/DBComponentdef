package com.dbcomponent.api.model;

public record ColumnDefinition(String name, String type, Integer length, boolean nullable) {

    public String fullType() {
        return length == null ? String.valueOf(type) : type + "(" + length + ")";
    }
}
