package com.dbcomponent.query;

import com.dbcomponent.api.exception.NamedQueryException;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Almacena las consultas nombradas cargadas y las recupera por su identificador.
 * No sabe de qué formato provienen ni cómo se ejecutan.
 */
public final class NamedQueryRegistry {

    private final Map<String, String> queries = new LinkedHashMap<>();
    private boolean loaded;

    /**
     * Sustituye todas las consultas por las indicadas.
     *
     * @param newQueries consultas por nombre
     */
    public synchronized void replaceAll(Map<String, String> newQueries) {
        Objects.requireNonNull(newQueries, "newQueries");
        queries.clear();
        queries.putAll(newQueries);
        loaded = true;
    }

    /**
     * @param name nombre de la consulta
     * @return su SQL
     * @throws NamedQueryException si no hay consultas cargadas o no existe ese nombre
     */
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

    /**
     * @param name nombre de la consulta
     * @return número de marcadores {@code ?}
     */
    public int getParameterCount(String name) {
        return PlaceholderCounter.count(getSql(name));
    }

    /**
     * @return nombres en orden de carga
     */
    public synchronized Set<String> getNames() {
        return Collections.unmodifiableSet(new LinkedHashSet<>(queries.keySet()));
    }

    /**
     * @param name nombre
     * @return {@code true} si existe
     */
    public synchronized boolean contains(String name) {
        return name != null && queries.containsKey(name.trim());
    }
}
