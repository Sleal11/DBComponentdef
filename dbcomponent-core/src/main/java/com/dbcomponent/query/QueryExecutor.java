package com.dbcomponent.query;

import com.dbcomponent.api.QueryResult;
import com.dbcomponent.api.exception.QueryExecutionException;
import com.dbcomponent.connection.ConnectionProvider;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Objects;

public final class QueryExecutor {

    private final ConnectionProvider connectionProvider;
    private final ResultSetMapper mapper = new ResultSetMapper();

    public QueryExecutor(ConnectionProvider connectionProvider) {
        this.connectionProvider = Objects.requireNonNull(connectionProvider, "connectionProvider");
    }

    public QueryResult executeQuery(String sql, Object... params) {
        return run(sql, params, statement -> {
            try (ResultSet resultSet = statement.executeQuery()) {
                return mapper.toQueryResult(resultSet);
            }
        });
    }

    public int executeUpdate(String sql, Object... params) {
        return run(sql, params, PreparedStatement::executeUpdate);
    }

    public QueryResult execute(String sql, Object... params) {
        return run(sql, params, statement -> {
            if (statement.execute()) {
                try (ResultSet resultSet = statement.getResultSet()) {
                    return mapper.toQueryResult(resultSet);
                }
            }
            return QueryResult.ofUpdateCount(statement.getUpdateCount());
        });
    }

    private <T> T run(String sql, Object[] params, StatementAction<T> action) {
        if (sql == null || sql.isBlank()) {
            throw new QueryExecutionException("La sentencia SQL está vacía.", sql);
        }
        Object[] values = params == null ? new Object[0] : params;
        Connection connection = connectionProvider.getConnection();
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            bindParameters(statement, values, sql);
            return action.apply(statement);
        } catch (SQLException e) {
            throw new QueryExecutionException("Error al ejecutar la sentencia: " + e.getMessage(), sql, e);
        }
    }

    private static void bindParameters(PreparedStatement statement, Object[] params, String sql)
            throws SQLException {
        int expected = statement.getParameterMetaData().getParameterCount();
        if (expected != params.length) {
            throw new QueryExecutionException("La sentencia espera " + expected + " parámetro(s) pero se recibieron "
                    + params.length + ".", sql);
        }
        for (int i = 0; i < params.length; i++) {
            statement.setObject(i + 1, params[i]);
        }
    }

    @FunctionalInterface
    private interface StatementAction<T> {
        T apply(PreparedStatement statement) throws SQLException;
    }
}
