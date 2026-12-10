package com.dbcomponent.adapter;

import com.dbcomponent.api.ConnectionConfig;
import com.dbcomponent.api.DatabaseDescriptor;

import java.util.Properties;

public class PostgreSQLAdapter extends AbstractDatabaseAdapter {

    public static final String ID = "postgresql";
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
