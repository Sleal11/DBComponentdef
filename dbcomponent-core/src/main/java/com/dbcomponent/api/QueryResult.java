package com.dbcomponent.api;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public record QueryResult(List<String> columnNames, List<List<Object>> rows, int updateCount) {

    public QueryResult {
        columnNames = List.copyOf(columnNames);
        List<List<Object>> copy = new ArrayList<>(rows.size());
        for (List<Object> row : rows) {
            copy.add(Collections.unmodifiableList(new ArrayList<>(row)));
        }
        rows = Collections.unmodifiableList(copy);
    }

    public static QueryResult ofRows(List<String> columnNames, List<List<Object>> rows) {
        return new QueryResult(columnNames, rows, -1);
    }

    public static QueryResult ofUpdateCount(int updateCount) {
        return new QueryResult(List.of(), List.of(), Math.max(updateCount, 0));
    }

    public boolean isResultSet() {
        return updateCount < 0;
    }

    public int getRowCount() {
        return rows.size();
    }

    public int getColumnCount() {
        return columnNames.size();
    }

    public Object getValue(int row, int column) {
        return rows.get(row).get(column);
    }

    public Object getValue(int row, String columnName) {
        for (int i = 0; i < columnNames.size(); i++) {
            if (columnNames.get(i).equalsIgnoreCase(columnName)) {
                return getValue(row, i);
            }
        }
        throw new IllegalArgumentException("No existe la columna '" + columnName + "'. Columnas: " + columnNames);
    }
}
