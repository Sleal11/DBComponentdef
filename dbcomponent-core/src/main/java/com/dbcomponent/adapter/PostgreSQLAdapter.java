package com.dbcomponent.adapter;

import com.dbcomponent.api.ConnectionConfig;
import com.dbcomponent.api.DatabaseDescriptor;

import java.util.Properties;

/**
 * Adaptador para PostgreSQL.
 *
 * <p>Particularidades que resuelve:</p>
 * <ul>
 *   <li>Requiere servidor ({@code host}), base de datos y usuario; puerto por defecto 5432.</li>
 *   <li>URL {@code jdbc:postgresql://host:puerto/base}.</li>
 *   <li>Las tablas de usuario se buscan en el esquema {@code public}.</li>
 *   <li>{@code stringtype=unspecified}: los parámetros de texto se envían sin tipo, de modo que el
 *       servidor los convierte según la columna (p. ej. {@code '2024-01-31'} a {@code DATE}). Así una
 *       aplicación genérica puede pasar valores escritos por el usuario como texto. Puede
 *       redefinirse con {@code ConnectionConfig.Builder#property}.</li>
 * </ul>
 */
public class PostgreSQLAdapter extends AbstractDatabaseAdapter {

    /** Identificador usado en {@link ConnectionConfig#getDatabaseType()}. */
    public static final String ID = "postgresql";
    /** Puerto estándar de PostgreSQL. */
    public static final int DEFAULT_PORT = 5432;

    private static final DatabaseDescriptor DESCRIPTOR =
            new DatabaseDescriptor(ID, "PostgreSQL", false, DEFAULT_PORT);

    @Override
    public DatabaseDescriptor getDescriptor() {
        return DESCRIPTOR;
    }

    @Override
    protected void validate(ConnectionConfig config) {
        require(!isBlank(config.getHost()), "debe indicar el servidor (host).");
        require(!isBlank(config.getDatabase()), "debe indicar el nombre de la base de datos.");
        require(!isBlank(config.getUsername()), "debe indicar el usuario.");
        Integer port = config.getPort();
        require(port == null || (port > 0 && port <= 65535), "el puerto debe estar entre 1 y 65535.");
    }

    @Override
    protected String getDriverClassName() {
        return "org.postgresql.Driver";
    }

    @Override
    protected String buildUrl(ConnectionConfig config) {
        int port = config.getPort() != null ? config.getPort() : DEFAULT_PORT;
        return "jdbc:postgresql://" + config.getHost().trim() + ":" + port + "/" + config.getDatabase().trim();
    }

    @Override
    protected Properties buildProperties(ConnectionConfig config) {
        Properties properties = super.buildProperties(config);
        properties.putIfAbsent("stringtype", "unspecified");
        properties.putIfAbsent("connectTimeout", "10");
        return properties;
    }

    @Override
    public String getMetadataSchema() {
        return "public";
    }
}
