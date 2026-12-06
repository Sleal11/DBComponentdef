package com.dbcomponent.adapter;

import com.dbcomponent.api.ConnectionConfig;
import com.dbcomponent.api.exception.ConnectionException;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.Objects;
import java.util.Properties;

/**
 * Comportamiento común a todos los adaptadores (<b>herencia</b> + patrón <i>Template Method</i>).
 *
 * <p>{@link #openConnection(ConnectionConfig)} es {@code final}: define un algoritmo fijo cuyos
 * pasos variables implementan o redefinen las subclases.</p>
 * <ol>
 *   <li>{@link #validate(ConnectionConfig)} — abstracto: comprobar parámetros obligatorios.</li>
 *   <li>{@link #getDriverClassName()} — abstracto: comprobar que el driver JDBC está disponible.</li>
 *   <li>{@link #buildUrl(ConnectionConfig)} — abstracto: construir la URL JDBC.</li>
 *   <li>{@link #buildProperties(ConnectionConfig)} — gancho: usuario, contraseña y propiedades extra.</li>
 *   <li>{@code DriverManager.getConnection(url, properties)} — común.</li>
 *   <li>{@link #configureConnection(Connection)} — gancho: ajustes tras conectar.</li>
 * </ol>
 */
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
            // No dejar una conexión abierta a medio configurar.
            try {
                connection.close();
            } catch (SQLException closeError) {
                e.addSuppressed(closeError);
            }
            throw e;
        }
        return connection;
    }

    /**
     * Comprueba que la configuración tiene los parámetros que este gestor necesita.
     *
     * @param config configuración a validar
     * @throws ConnectionException con un mensaje claro si falta o sobra algo
     */
    protected abstract void validate(ConnectionConfig config);

    /**
     * @return nombre de la clase del driver JDBC (solo se usa para comprobar que está en el classpath)
     */
    protected abstract String getDriverClassName();

    /**
     * @param config configuración ya validada
     * @return URL JDBC
     */
    protected abstract String buildUrl(ConnectionConfig config);

    /**
     * Propiedades que se pasan al driver. Por defecto: {@code user}, {@code password} y las
     * propiedades adicionales de la configuración.
     *
     * @param config configuración ya validada
     * @return propiedades de conexión
     */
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

    /**
     * Gancho para ajustar la conexión recién abierta. Por defecto no hace nada.
     *
     * @param connection conexión abierta
     * @throws SQLException si el ajuste falla
     */
    protected void configureConnection(Connection connection) throws SQLException {
        // Sin ajustes por defecto.
    }

    /** Por defecto el gestor no usa esquemas. */
    @Override
    public String getMetadataSchema() {
        return null;
    }

    /** Por defecto ninguna tabla se considera interna. */
    @Override
    public boolean isSystemTable(String tableName) {
        return false;
    }

    /**
     * Utilidad para las subclases: lanza {@link ConnectionException} si la condición no se cumple.
     *
     * @param condition condición que debe cumplirse
     * @param message   mensaje del error
     */
    protected final void require(boolean condition, String message) {
        if (!condition) {
            throw new ConnectionException(getDescriptor().displayName() + ": " + message);
        }
    }

    /**
     * @param value texto a comprobar
     * @return {@code true} si es {@code null} o solo contiene espacios
     */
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
