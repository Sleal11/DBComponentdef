package com.dbcomponent.api;

import com.dbcomponent.api.exception.ConnectionException;
import com.dbcomponent.api.exception.NamedQueryException;
import com.dbcomponent.api.exception.QueryExecutionException;

import java.io.InputStream;
import java.nio.file.Path;
import java.util.Set;

public interface QueryOperations {

    QueryResult executeQuery(String sql, Object... params);

    int executeUpdate(String sql, Object... params);

    QueryResult execute(String sql, Object... params);

    void loadNamedQueries(Path file);

    void loadNamedQueries(InputStream in);

    Set<String> getNamedQueryNames();

    int getNamedQueryParameterCount(String name);

    QueryResult executeNamedQuery(String name, Object... params);

    int executeNamedUpdate(String name, Object... params);

    QueryResult executeNamed(String name, Object... params);
}
