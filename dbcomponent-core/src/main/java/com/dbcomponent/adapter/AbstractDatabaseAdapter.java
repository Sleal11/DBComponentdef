package com.dbcomponent.adapter;

import com.dbcomponent.api.ConnectionConfig;
import com.dbcomponent.api.exception.ConnectionException;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.Objects;
import java.util.Properties;

public abstract class AbstractDatabaseAdapter implements DatabaseAdapter {

    @Override
    public final Connection openConnection(ConnectionConfig config) throws SQLException {
        Objects.requireNonNull(config, "config");
        validate(config);
        ensureDriverAvailable();
        String url = buildUrl(config);
        Properties properties = buildProperties(config);
        Connection connection = DriverManager.getConnection(url, properties);
        try {
            configureConnection(connection);
        } catch (SQLException | RuntimeException e) {
            try {
                connection.close();
            } catch (SQLException closeError) {
                e.addSuppressed(closeError);
            }
            throw e;
        }
        return connection;
    }

    protected abstract void validate(ConnectionConfig config);

    protected abstract String getDriverClassName();

    protected abstract String buildUrl(ConnectionConfig config);

    protected Properties buildProperties(ConnectionConfig config) {
        Properties properties = new Properties();
        if (config.getUsername() != null) {
            properties.setProperty("user", config.getUsername());
        }
        if (config.getPassword() != null) {
            properties.setProperty("password", config.getPassword());
        }
        properties.putAll(config.getProperties());
        return properties;
    }

    protected void configureConnection(Connection connection) throws SQLException {
    }

    @Override
    public String getMetadataSchema() {
        return null;
    }

    @Override
    public boolean isSystemTable(String tableName) {
        return false;
    }

    protected final void require(boolean condition, String message) {
        if (!condition) {
            throw new ConnectionException(getDescriptor().displayName() + ": " + message);
        }
    }

    protected static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    private void ensureDriverAvailable() {
        try {
            Class.forName(getDriverClassName());
        } catch (ClassNotFoundException e) {
            throw new ConnectionException("No se encontró el driver JDBC de " + getDescriptor().displayName()
                    + " (" + getDriverClassName() + "). Añada la dependencia correspondiente al classpath.", e);
        }
    }
}
