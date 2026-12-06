package com.dbcomponent.api;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Resultado de ejecutar una sentencia. Es una copia inmutable en memoria: no mantiene abierto
 * ningún recurso de la base de datos.
 *
 * <p>Puede representar dos cosas:</p>
 * <ul>
 *   <li>Un conjunto de filas ({@link #isResultSet()} = {@code true}): {@code columnNames} y
 *       {@code rows} tienen datos y {@code updateCount} vale {@code -1}.</li>
 *   <li>Un recuento de filas afectadas ({@link #isResultSet()} = {@code false}): {@code columnNames}
 *       y {@code rows} están vacíos.</li>
 * </ul>
 * Un valor SQL {@code NULL} se representa como {@code null} dentro de la fila.
 *
 * @param columnNames nombres (etiquetas) de las columnas
 * @param rows        filas; cada fila tiene un valor por columna
 * @param updateCount filas afectadas, o {@code -1} si el resultado son filas
 */
public record QueryResult(List<String> columnNames, List<List<Object>> rows, int updateCount) {

    public QueryResult {
        columnNames = List.copyOf(columnNames);
        List<List<Object>> copy = new ArrayList<>(rows.size());
        for (List<Object> row : rows) {
            // new ArrayList admite valores null (List.copyOf no)
            copy.add(Collections.unmodifiableList(new ArrayList<>(row)));
        }
        rows = Collections.unmodifiableList(copy);
    }

    /**
     * @param columnNames nombres de las columnas
     * @param rows        filas
     * @return resultado de tipo "filas"
     */
    public static QueryResult ofRows(List<String> columnNames, List<List<Object>> rows) {
        return new QueryResult(columnNames, rows, -1);
    }

    /**
     * @param updateCount filas afectadas
     * @return resultado de tipo "recuento"
     */
    public static QueryResult ofUpdateCount(int updateCount) {
        return new QueryResult(List.of(), List.of(), Math.max(updateCount, 0));
    }

    /** @return {@code true} si el resultado contiene filas */
    public boolean isResultSet() {
        return updateCount < 0;
    }

    /** @return número de filas */
    public int getRowCount() {
        return rows.size();
    }

    /** @return número de columnas */
    public int getColumnCount() {
        return columnNames.size();
    }

    /**
     * @param row    índice de fila (desde 0)
     * @param column índice de columna (desde 0)
     * @return valor de la celda (puede ser {@code null})
     */
    public Object getValue(int row, int column) {
        return rows.get(row).get(column);
    }

    /**
     * @param row        índice de fila (desde 0)
     * @param columnName nombre de la columna (sin distinguir mayúsculas/minúsculas)
     * @return valor de la celda (puede ser {@code null})
     * @throws IllegalArgumentException si no existe la columna
     */
    public Object getValue(int row, String columnName) {
        for (int i = 0; i < columnNames.size(); i++) {
            if (columnNames.get(i).equalsIgnoreCase(columnName)) {
                return getValue(row, i);
            }
        }
        throw new IllegalArgumentException("No existe la columna '" + columnName + "'. Columnas: " + columnNames);
    }
}
