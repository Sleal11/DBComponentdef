package com.dbcomponent.adapter;

import com.dbcomponent.api.ConnectionConfig;
import com.dbcomponent.api.DBComponent;
import com.dbcomponent.api.DatabaseDescriptor;
import com.dbcomponent.api.exception.ConnectionException;
import com.dbcomponent.core.DBComponentFactory;
import org.junit.jupiter.api.Test;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.List;
import java.util.Properties;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Pruebas de los adaptadores y del registro que no necesitan una base de datos real.
 */
class AdapterTest {

    @Test
    void registryContainsDefaultDatabases() {
        List<DatabaseDescriptor> descriptors = AdapterRegistry.withDefaults().getDescriptors();
        assertEquals(List.of("postgresql", "sqlite"), descriptors.stream().map(DatabaseDescriptor::id).toList());
        assertTrue(descriptors.get(1).fileBased());
        assertEquals(5432, descriptors.get(0).defaultPort());
    }

    @Test
    void registryLookupIgnoresCase() {
        AdapterRegistry registry = AdapterRegistry.withDefaults();
        assertTrue(registry.get("PostgreSQL") instanceof PostgreSQLAdapter);
        assertTrue(registry.get(" SQLITE ") instanceof SQLiteAdapter);
    }

    @Test
    void unsupportedDatabaseFails() {
        DBComponent db = DBComponentFactory.create();
        ConnectionException e = assertThrows(ConnectionException.class,
                () -> db.connect(ConnectionConfig.builder("oracle").database("x").build()));
        assertTrue(e.getMessage().contains("no soportado"));
        assertTrue(e.getMessage().contains("postgresql"), "lista los gestores disponibles");
    }

    @Test
    void postgresqlRequiresHostDatabaseAndUser() {
        DBComponent db = DBComponentFactory.create();
        ConnectionException e = assertThrows(ConnectionException.class,
                () -> db.connect(ConnectionConfig.builder("postgresql").database("x").username("u").build()));
        assertTrue(e.getMessage().contains("servidor"));
        e = assertThrows(ConnectionException.class,
                () -> db.connect(ConnectionConfig.builder("postgresql").host("h").username("u").build()));
        assertTrue(e.getMessage().contains("base de datos"));
        e = assertThrows(ConnectionException.class,
                () -> db.connect(ConnectionConfig.builder("postgresql").host("h").database("d").build()));
        assertTrue(e.getMessage().contains("usuario"));
        e = assertThrows(ConnectionException.class, () -> db.connect(
                ConnectionConfig.builder("postgresql").host("h").database("d").username("u").port(70000).build()));
        assertTrue(e.getMessage().contains("puerto"));
    }

    @Test
    void postgresqlUnreachableServerFails() {
        DBComponent db = DBComponentFactory.create();
        // Puerto 1 en localhost: nadie escucha, la conexión se rechaza inmediatamente.
        ConnectionException e = assertThrows(ConnectionException.class, () -> db.connect(
                ConnectionConfig.builder("postgresql").host("127.0.0.1").port(1)
                        .database("d").username("u").password("p").build()));
        assertTrue(e.getMessage().startsWith("No se pudo conectar a PostgreSQL"), e.getMessage());
        assertTrue(e.getCause() instanceof SQLException, "conserva la causa JDBC");
        assertFalse(db.isConnected());
    }

    @Test
    void sqliteRequiresPath() {
        DBComponent db = DBComponentFactory.create();
        ConnectionException e = assertThrows(ConnectionException.class,
                () -> db.connect(ConnectionConfig.builder("sqlite").build()));
        assertTrue(e.getMessage().contains("ruta"));
    }

    @Test
    void postgresqlBuildsUrlAndProperties() {
        PostgreSQLAdapter adapter = new PostgreSQLAdapter();
        ConnectionConfig config = ConnectionConfig.builder("postgresql").host("db.local").database("tienda")
                .username("ana").password("secreto").build();
        assertEquals("jdbc:postgresql://db.local:5432/tienda", adapter.buildUrl(config));
        Properties p = adapter.buildProperties(config);
        assertEquals("ana", p.getProperty("user"));
        assertEquals("secreto", p.getProperty("password"));
        assertEquals("unspecified", p.getProperty("stringtype"));
        assertEquals("public", adapter.getMetadataSchema());
    }

    @Test
    void sqliteBuildsUrlAndIgnoresCredentials() {
        SQLiteAdapter adapter = new SQLiteAdapter();
        ConnectionConfig config = ConnectionConfig.builder("sqlite").database("/tmp/a.db")
                .username("ignorado").password("ignorado").build();
        assertEquals("jdbc:sqlite:/tmp/a.db", adapter.buildUrl(config));
        assertNull(adapter.buildProperties(config).getProperty("user"));
        assertTrue(adapter.isSystemTable("sqlite_sequence"));
        assertFalse(adapter.isSystemTable("usuarios"));
        assertNull(adapter.getMetadataSchema());
    }

    /** Demuestra la extensibilidad: un gestor nuevo se registra sin modificar el componente. */
    @Test
    void newDatabaseCanBeRegisteredWithoutChangingCore() {
        AbstractDatabaseAdapter fake = new AbstractDatabaseAdapter() {
            @Override
            public DatabaseDescriptor getDescriptor() {
                return new DatabaseDescriptor("memoria", "SQLite en memoria (ejemplo)", true, 0);
            }

            @Override
            protected void validate(ConnectionConfig config) {
            }

            @Override
            protected String getDriverClassName() {
                return "org.sqlite.JDBC";
            }

            @Override
            protected String buildUrl(ConnectionConfig config) {
                return "jdbc:sqlite::memory:";
            }
        };
        AdapterRegistry registry = AdapterRegistry.withDefaults();
        registry.register(fake);
        assertSame(fake, registry.get("memoria"));

        try (DBComponent db = DBComponentFactory.create(registry)) {
            db.connect(ConnectionConfig.builder("memoria").build());
            assertTrue(db.isConnected());
        }
    }

    @Test
    void connectionIsClosedIfConfigurationFails() {
        Connection[] opened = new Connection[1];
        AbstractDatabaseAdapter failing = new SQLiteAdapter() {
            @Override
            protected void configureConnection(Connection connection) throws SQLException {
                opened[0] = connection;
                throw new SQLException("fallo simulado");
            }
        };
        ConnectionConfig config = ConnectionConfig.builder("sqlite").database(":memory:").build();
        assertThrows(SQLException.class, () -> failing.openConnection(config));
        assertDoesNotLeak(opened[0]);
    }

    private static void assertDoesNotLeak(Connection connection) {
        try {
            assertTrue(connection.isClosed(), "la conexión a medio configurar se cerró");
        } catch (SQLException e) {
            throw new AssertionError(e);
        }
    }
}
