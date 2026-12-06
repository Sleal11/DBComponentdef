package com.dbcomponent.core;

import com.dbcomponent.api.QueryOperations;
import com.dbcomponent.api.QueryResult;

import java.io.InputStream;
import java.nio.file.Path;
import java.util.Objects;
import java.util.Set;

/**
 * Envoltorio que expone únicamente {@link QueryOperations} de un componente.
 *
 * <p>Se entrega a los bloques de {@code executeInTransaction}: aunque el bloque intentara convertir
 * el objeto recibido a {@code DBComponent}, no podría, de modo que no puede desconectar ni
 * confirmar la transacción a mitad.</p>
 */
final class QueryOperationsView implements QueryOperations {

    private final QueryOperations target;

    QueryOperationsView(QueryOperations target) {
        this.target = Objects.requireNonNull(target, "target");
    }

    @Override
    public QueryResult executeQuery(String sql, Object... params) {
        return target.executeQuery(sql, params);
    }

    @Override
    public int executeUpdate(String sql, Object... params) {
        return target.executeUpdate(sql, params);
    }

    @Override
    public QueryResult execute(String sql, Object... params) {
        return target.execute(sql, params);
    }

    @Override
    public void loadNamedQueries(Path file) {
        target.loadNamedQueries(file);
    }

    @Override
    public void loadNamedQueries(InputStream in) {
        target.loadNamedQueries(in);
    }

    @Override
    public Set<String> getNamedQueryNames() {
        return target.getNamedQueryNames();
    }

    @Override
    public int getNamedQueryParameterCount(String name) {
        return target.getNamedQueryParameterCount(name);
    }

    @Override
    public QueryResult executeNamedQuery(String name, Object... params) {
        return target.executeNamedQuery(name, params);
    }

    @Override
    public int executeNamedUpdate(String name, Object... params) {
        return target.executeNamedUpdate(name, params);
    }

    @Override
    public QueryResult executeNamed(String name, Object... params) {
        return target.executeNamed(name, params);
    }
}
