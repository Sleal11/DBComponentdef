package com.dbcomponent.core;

import com.dbcomponent.adapter.AdapterRegistry;
import com.dbcomponent.api.DBComponent;

import java.util.Objects;

public final class DBComponentFactory {

    private DBComponentFactory() {
    }

    public static DBComponent create() {
        return create(AdapterRegistry.withDefaults());
    }

    public static DBComponent create(AdapterRegistry registry) {
        return new DefaultDBComponent(Objects.requireNonNull(registry, "registry"));
    }
}
