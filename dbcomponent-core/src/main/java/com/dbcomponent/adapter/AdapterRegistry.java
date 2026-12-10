package com.dbcomponent.adapter;

import com.dbcomponent.api.DatabaseDescriptor;
import com.dbcomponent.api.exception.ConnectionException;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

public final class AdapterRegistry {

    private final Map<String, DatabaseAdapter> adapters = new LinkedHashMap<>();

    public static AdapterRegistry withDefaults() {
        AdapterRegistry registry = new AdapterRegistry();
        registry.register(new PostgreSQLAdapter());
        registry.register(new SQLiteAdapter());
        return registry;
    }

    public synchronized void register(DatabaseAdapter adapter) {
        Objects.requireNonNull(adapter, "adapter");
        adapters.put(normalize(adapter.getDescriptor().id()), adapter);
    }

    public synchronized DatabaseAdapter get(String databaseType) {
        DatabaseAdapter adapter = databaseType == null ? null : adapters.get(normalize(databaseType));
        if (adapter == null) {
            throw new ConnectionException("Gestor de base de datos no soportado: '" + databaseType
                    + "'. Gestores disponibles: " + adapters.keySet());
        }
        return adapter;
    }

    public synchronized List<DatabaseDescriptor> getDescriptors() {
        List<DatabaseDescriptor> list = new ArrayList<>();
        adapters.values().forEach(a -> list.add(a.getDescriptor()));
        return List.copyOf(list);
    }

    private static String normalize(String id) {
        return id.trim().toLowerCase(Locale.ROOT);
    }
}
