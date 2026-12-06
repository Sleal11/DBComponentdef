package com.dbcomponent.query;

import com.dbcomponent.api.QueryResult;
import com.dbcomponent.api.exception.QueryExecutionException;
import com.dbcomponent.connection.ConnectionProvider;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Objects;

/**
 * Ejecutor interno de sentencias SQL (requisito "Query (Private)").
 *
 * <p>Todas las operaciones públicas convergen en el método <b>privado</b>
 * {@link #run(String, Object[], StatementAction)}, que es el único punto del componente donde:</p>
 * <ul>
 *   <li>se crea un {@link PreparedStatement};</li>
 *   <li>se comprueba que el número de parámetros coincide con los marcadores {@code ?};</li>
 *   <li>se enlazan los parámetros con {@code setObject} (nunca se concatenan al SQL);</li>
 *   <li>se cierran los recursos con {@code try-with-resources};</li>
 *   <li>se traduce {@link SQLException} a {@link QueryExecutionException}.</li>
 * </ul>
 * <p>Ningún objeto JDBC sale de esta clase: los resultados se copian a {@link QueryResult}.</p>
 */
public final class QueryExecutor {

    private final ConnectionProvider connectionProvider;
    private final ResultSetMapper mapper = new ResultSetMapper();

    /**
     * @param connectionProvider origen de la conexión activa
     */
    public QueryExecutor(ConnectionProvider connectionProvider) {
        this.connectionProvider = Objects.requireNonNull(connectionProvider, "connectionProvider");
    }

    /**
     * @param sql    sentencia que devuelve filas
     * @param params parámetros
     * @return filas
     */
    public QueryResult executeQuery(String sql, Object... params) {
        return run(sql, params, statement -> {
            try (ResultSet resultSet = statement.executeQuery()) {
                return mapper.toQueryResult(resultSet);
            }
        });
    }

    /**
     * @param sql    sentencia de modificación o DDL
     * @param params parámetros
     * @return filas afectadas
     */
    public int executeUpdate(String sql, Object... params) {
        return run(sql, params, PreparedStatement::executeUpdate);
    }

    /**
     * @param sql    cualquier sentencia
     * @param params parámetros
     * @return filas o recuento de filas afectadas, según lo que produzca la sentencia
     */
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

    /**
     * Mecanismo privado de ejecución. Todas las consultas del componente pasan por aquí.
     */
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

    /**
     * Enlaza los parámetros en orden, comprobando antes que su número coincide con los marcadores
     * (así el comportamiento es el mismo en todos los gestores).
     */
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

    /** Acción a realizar con la sentencia ya preparada (privada: solo la usa {@code run}). */
    @FunctionalInterface
    private interface StatementAction<T> {
        T apply(PreparedStatement statement) throws SQLException;
    }
}
