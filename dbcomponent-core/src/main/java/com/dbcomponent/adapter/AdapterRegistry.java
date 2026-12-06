package com.dbcomponent.adapter;

import com.dbcomponent.api.DatabaseDescriptor;
import com.dbcomponent.api.exception.ConnectionException;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

/**
 * Registro de los gestores disponibles: asocia el identificador de cada gestor con su adaptador.
 *
 * <p>Se usa un identificador de texto (y no un {@code enum}) precisamente para que añadir un gestor
 * no obligue a modificar el núcleo: basta con {@link #register(DatabaseAdapter)}.</p>
 *
 * <pre>{@code
 * AdapterRegistry registry = AdapterRegistry.withDefaults();
 * registry.register(new MySQLAdapter());          // gestor nuevo, sin tocar el componente
 * DBComponent db = DBComponentFactory.create(registry);
 * }</pre>
 */
public final class AdapterRegistry {

    private final Map<String, DatabaseAdapter> adapters = new LinkedHashMap<>();

    /**
     * @return registro con los gestores incluidos en el componente: PostgreSQL y SQLite
     */
    public static AdapterRegistry withDefaults() {
        AdapterRegistry registry = new AdapterRegistry();
        registry.register(new PostgreSQLAdapter());
        registry.register(new SQLiteAdapter());
        return registry;
    }

    /**
     * Registra un adaptador. Si ya había uno con el mismo identificador, lo sustituye.
     *
     * @param adapter adaptador a registrar
     */
    public synchronized void register(DatabaseAdapter adapter) {
        Objects.requireNonNull(adapter, "adapter");
        adapters.put(normalize(adapter.getDescriptor().id()), adapter);
    }

    /**
     * @param databaseType identificador del gestor (sin distinguir mayúsculas/minúsculas)
     * @return adaptador registrado
     * @throws ConnectionException si el gestor no está registrado
     */
    public synchronized DatabaseAdapter get(String databaseType) {
        DatabaseAdapter adapter = databaseType == null ? null : adapters.get(normalize(databaseType));
        if (adapter == null) {
            throw new ConnectionException("Gestor de base de datos no soportado: '" + databaseType
                    + "'. Gestores disponibles: " + adapters.keySet());
        }
        return adapter;
    }

    /**
     * @return descriptores de los gestores registrados, en orden de registro
     */
    public synchronized List<DatabaseDescriptor> getDescriptors() {
        List<DatabaseDescriptor> list = new ArrayList<>();
        adapters.values().forEach(a -> list.add(a.getDescriptor()));
        return List.copyOf(list);
    }

    private static String normalize(String id) {
        return id.trim().toLowerCase(Locale.ROOT);
    }
}
