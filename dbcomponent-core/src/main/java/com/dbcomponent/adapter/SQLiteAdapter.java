package com.dbcomponent.adapter;

import com.dbcomponent.api.ConnectionConfig;
import com.dbcomponent.api.DatabaseDescriptor;

import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Locale;
import java.util.Properties;

/**
 * Adaptador para SQLite.
 *
 * <p>Particularidades que resuelve:</p>
 * <ul>
 *   <li>La base de datos es un archivo local: solo se necesita su ruta en
 *       {@link ConnectionConfig#getDatabase()} (o {@code :memory:}). Si el archivo no existe, SQLite
 *       lo crea; la carpeta, en cambio, debe existir.</li>
 *   <li>No hay usuario ni contraseña: se ignoran.</li>
 *   <li>Las claves foráneas vienen <b>desactivadas</b> por defecto en SQLite; se activan en cada
 *       conexión con {@code PRAGMA foreign_keys = ON} para que se comporte como PostgreSQL.</li>
 *   <li>No hay esquemas, y las tablas internas empiezan por {@code sqlite_}.</li>
 * </ul>
 */
public class SQLiteAdapter extends AbstractDatabaseAdapter {

    /** Identificador usado en {@link ConnectionConfig#getDatabaseType()}. */
    public static final String ID = "sqlite";

    private static final String MEMORY = ":memory:";
    private static final DatabaseDescriptor DESCRIPTOR = new DatabaseDescriptor(ID, "SQLite", true, 0);

    @Override
    public DatabaseDescriptor getDescriptor() {
        return DESCRIPTOR;
    }

    @Override
    protected void validate(ConnectionConfig config) {
        String database = config.getDatabase();
        require(!isBlank(database), "debe indicar la ruta del archivo de base de datos.");
        if (MEMORY.equals(database.trim())) {
            return;
        }
        Path file;
        try {
            file = Path.of(database.trim()).toAbsolutePath();
        } catch (InvalidPathException e) {
            throw new com.dbcomponent.api.exception.ConnectionException(
                    "SQLite: la ruta '" + database + "' no es válida.", e);
        }
        require(!Files.isDirectory(file), "la ruta '" + file + "' es una carpeta, no un archivo.");
        Path folder = file.getParent();
        require(folder != null && Files.isDirectory(folder), "la carpeta '" + folder + "' no existe.");
    }

    @Override
    protected String getDriverClassName() {
        return "org.sqlite.JDBC";
    }

    @Override
    protected String buildUrl(ConnectionConfig config) {
        return "jdbc:sqlite:" + config.getDatabase().trim();
    }

    /** SQLite no usa usuario ni contraseña: solo se pasan las propiedades adicionales. */
    @Override
    protected Properties buildProperties(ConnectionConfig config) {
        Properties properties = new Properties();
        properties.putAll(config.getProperties());
        return properties;
    }

    @Override
    protected void configureConnection(Connection connection) throws SQLException {
        try (Statement statement = connection.createStatement()) {
            statement.execute("PRAGMA foreign_keys = ON");
        }
    }

    @Override
    public boolean isSystemTable(String tableName) {
        return tableName != null && tableName.toLowerCase(Locale.ROOT).startsWith("sqlite_");
    }
}
