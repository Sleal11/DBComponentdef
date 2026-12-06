package com.dbcomponent.core;

import com.dbcomponent.adapter.AdapterRegistry;
import com.dbcomponent.api.DBComponent;

import java.util.Objects;

/**
 * Punto de creación del componente. La aplicación recibe un {@link DBComponent} (interfaz) y nunca
 * conoce la clase que lo implementa.
 */
public final class DBComponentFactory {

    private DBComponentFactory() {
    }

    /**
     * @return componente con los gestores incluidos (PostgreSQL y SQLite)
     */
    public static DBComponent create() {
        return create(AdapterRegistry.withDefaults());
    }

    /**
     * @param registry gestores disponibles (permite añadir gestores propios)
     * @return componente que usa esos gestores
     */
    public static DBComponent create(AdapterRegistry registry) {
        return new DefaultDBComponent(Objects.requireNonNull(registry, "registry"));
    }
}
