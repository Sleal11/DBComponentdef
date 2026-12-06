package com.dbcomponent.api;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

/**
 * Parámetros de conexión, independientes del gestor. Inmutable; se construye con
 * {@link #builder(String)}.
 *
 * <p>Cada gestor usa solo los parámetros que necesita:</p>
 * <ul>
 *   <li><b>PostgreSQL</b>: {@code host}, {@code port} (opcional, 5432), {@code database},
 *       {@code username}, {@code password}.</li>
 *   <li><b>SQLite</b>: {@code database} = ruta del archivo (o {@code :memory:}).</li>
 * </ul>
 * <p>{@code properties} permite pasar propiedades adicionales propias del driver JDBC.</p>
 */
public final class ConnectionConfig {

    private final String databaseType;
    private final String host;
    private final Integer port;
    private final String database;
    private final String username;
    private final String password;
    private final Map<String, String> properties;

    private ConnectionConfig(Builder b) {
        this.databaseType = b.databaseType;
        this.host = b.host;
        this.port = b.port;
        this.database = b.database;
        this.username = b.username;
        this.password = b.password;
        this.properties = Collections.unmodifiableMap(new LinkedHashMap<>(b.properties));
    }

    /**
     * Crea un constructor de configuración para el gestor indicado.
     *
     * @param databaseType identificador del gestor ({@code "postgresql"}, {@code "sqlite"}, ...);
     *                     no distingue mayúsculas/minúsculas
     * @return nuevo {@link Builder}
     */
    public static Builder builder(String databaseType) {
        return new Builder(databaseType);
    }

    /** @return identificador del gestor, en minúsculas */
    public String getDatabaseType() {
        return databaseType;
    }

    /** @return servidor, o {@code null} */
    public String getHost() {
        return host;
    }

    /** @return puerto, o {@code null} para usar el del gestor */
    public Integer getPort() {
        return port;
    }

    /** @return nombre de la base de datos (o ruta del archivo en gestores basados en archivo), o {@code null} */
    public String getDatabase() {
        return database;
    }

    /** @return usuario, o {@code null} */
    public String getUsername() {
        return username;
    }

    /** @return contraseña, o {@code null} */
    public String getPassword() {
        return password;
    }

    /** @return propiedades adicionales para el driver (no modificable) */
    public Map<String, String> getProperties() {
        return properties;
    }

    /** No muestra la contraseña. */
    @Override
    public String toString() {
        return "ConnectionConfig{type=" + databaseType + ", host=" + host + ", port=" + port
                + ", database=" + database + ", username=" + username
                + ", password=" + (password == null ? "null" : "****") + "}";
    }

    /** Constructor paso a paso de {@link ConnectionConfig}. */
    public static final class Builder {
        private final String databaseType;
        private String host;
        private Integer port;
        private String database;
        private String username;
        private String password;
        private final Map<String, String> properties = new LinkedHashMap<>();

        private Builder(String databaseType) {
            Objects.requireNonNull(databaseType, "databaseType");
            this.databaseType = databaseType.trim().toLowerCase(Locale.ROOT);
        }

        public Builder host(String host) {
            this.host = host;
            return this;
        }

        public Builder port(Integer port) {
            this.port = port;
            return this;
        }

        public Builder database(String database) {
            this.database = database;
            return this;
        }

        public Builder username(String username) {
            this.username = username;
            return this;
        }

        public Builder password(String password) {
            this.password = password;
            return this;
        }

        /**
         * Añade una propiedad específica del driver JDBC.
         *
         * @param key   nombre de la propiedad
         * @param value valor
         * @return este builder
         */
        public Builder property(String key, String value) {
            properties.put(Objects.requireNonNull(key, "key"), Objects.requireNonNull(value, "value"));
            return this;
        }

        public ConnectionConfig build() {
            return new ConnectionConfig(this);
        }
    }
}
