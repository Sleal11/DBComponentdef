package com.dbcomponent.api.model;

import java.util.List;
import java.util.Optional;

/**
 * Modelo de datos completo, tal como se declaró en {@code Model.yml}.
 *
 * @param name    nombre del modelo
 * @param version versión del modelo (opcional, puede ser {@code null})
 * @param tables  tablas en orden de declaración
 */
public record DataModel(String name, String version, List<TableDefinition> tables) {

    public DataModel {
        tables = tables == null ? List.of() : List.copyOf(tables);
    }

    /**
     * @param tableName nombre de tabla (exacto)
     * @return la tabla, si existe
     */
    public Optional<TableDefinition> findTable(String tableName) {
        return tables.stream().filter(t -> t.name() != null && t.name().equals(tableName)).findFirst();
    }
}
