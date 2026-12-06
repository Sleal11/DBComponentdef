package com.dbcomponent.api.metadata;

/**
 * Información general del gestor conectado, obtenida de {@code DatabaseMetaData}.
 *
 * @param productName    nombre del gestor (p. ej. "PostgreSQL", "SQLite")
 * @param productVersion versión del gestor
 * @param driverName     nombre del driver JDBC
 * @param driverVersion  versión del driver JDBC
 */
public record DatabaseInfo(String productName, String productVersion, String driverName, String driverVersion) {
}
