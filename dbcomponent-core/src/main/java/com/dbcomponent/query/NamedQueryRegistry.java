package com.dbcomponent.query;

import com.dbcomponent.api.exception.NamedQueryException;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

public final class NamedQueryRegistry {

    private final Map<String, String> queries = new LinkedHashMap<>();
    private boolean loaded;

    public synchronized void replaceAll(Map<String, String> newQueries) {
        Objects.requireNonNull(newQueries, "newQueries");
        queries.clear();
        queries.putAll(newQueries);
        loaded = true;
    }

    public synchronized String getSql(String name) {
        if (!loaded) {
            throw new NamedQueryException("No se ha cargado ningún archivo de consultas nombradas.");
        }
        String sql = name == null ? null : queries.get(name.trim());
        if (sql == null) {
            throw new NamedQueryException("No existe la consulta nombrada '" + name + "'. Disponibles: " + queries.keySet());
        }
        return sql;
    }

    public int getParameterCount(String name) {
        return PlaceholderCounter.count(getSql(name));
    }

    public synchronized Set<String> getNames() {
        return Collections.unmodifiableSet(new LinkedHashSet<>(queries.keySet()));
    }

    public synchronized boolean contains(String name) {
        return name != null && queries.containsKey(name.trim());
    }
}
