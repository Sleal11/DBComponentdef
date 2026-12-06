package com.dbcomponent.query;

import com.dbcomponent.api.QueryResult;

import java.sql.Array;
import java.sql.Blob;
import java.sql.Clob;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.sql.SQLXML;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Copia un {@link ResultSet} a un {@link QueryResult} en memoria, para poder cerrar el
 * {@code ResultSet} inmediatamente.
 *
 * <p>Los valores se convierten a tipos estándar de Java. Los tipos propios de un driver (por
 * ejemplo {@code PGobject} de PostgreSQL para JSON o intervalos) se convierten a texto, para que
 * ninguna clase de un driver concreto llegue a la aplicación.</p>
 */
final class ResultSetMapper {

    QueryResult toQueryResult(ResultSet resultSet) throws SQLException {
        ResultSetMetaData metaData = resultSet.getMetaData();
        int columnCount = metaData.getColumnCount();
        List<String> columns = new ArrayList<>(columnCount);
        for (int i = 1; i <= columnCount; i++) {
            columns.add(metaData.getColumnLabel(i));
        }
        List<List<Object>> rows = new ArrayList<>();
        while (resultSet.next()) {
            List<Object> row = new ArrayList<>(columnCount);
            for (int i = 1; i <= columnCount; i++) {
                row.add(toPlainValue(resultSet.getObject(i)));
            }
            rows.add(row);
        }
        return QueryResult.ofRows(columns, rows);
    }

    private static Object toPlainValue(Object value) throws SQLException {
        if (value == null) {
            return null;
        }
        if (value instanceof Array array) {
            Object content = array.getArray();
            return content instanceof Object[] objects ? List.copyOf(Arrays.asList(objects)) : String.valueOf(content);
        }
        if (value instanceof Clob clob) {
            return clob.getSubString(1, (int) clob.length());
        }
        if (value instanceof Blob blob) {
            return blob.getBytes(1, (int) blob.length());
        }
        if (value instanceof SQLXML xml) {
            return xml.getString();
        }
        if (value instanceof byte[]) {
            return value;
        }
        String className = value.getClass().getName();
        if (className.startsWith("java.")) {
            return value;   // String, Integer, Long, BigDecimal, Boolean, java.sql.Date, ...
        }
        return value.toString();  // tipo propio del driver
    }
}
