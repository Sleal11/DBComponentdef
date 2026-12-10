package com.dbcomponent.api;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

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

    public static Builder builder(String databaseType) {
        return new Builder(databaseType);
    }

    public String getDatabaseType() {
        return databaseType;
    }

    public String getHost() {
        return host;
    }

    public Integer getPort() {
        return port;
    }

    public String getDatabase() {
        return database;
    }

    public String getUsername() {
        return username;
    }

    public String getPassword() {
        return password;
    }

    public Map<String, String> getProperties() {
        return properties;
    }

    @Override
    public String toString() {
        return "ConnectionConfig{type=" + databaseType + ", host=" + host + ", port=" + port
                + ", database=" + database + ", username=" + username
                + ", password=" + (password == null ? "null" : "****") + "}";
    }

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

        public Builder property(String key, String value) {
            properties.put(Objects.requireNonNull(key, "key"), Objects.requireNonNull(value, "value"));
            return this;
        }

        public ConnectionConfig build() {
            return new ConnectionConfig(this);
        }
    }
}
