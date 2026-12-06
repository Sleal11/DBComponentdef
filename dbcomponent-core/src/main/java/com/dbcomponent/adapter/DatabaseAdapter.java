package com.dbcomponent.adapter;

import com.dbcomponent.api.ConnectionConfig;
import com.dbcomponent.api.DatabaseDescriptor;

import java.sql.Connection;
import java.sql.SQLException;

/**
 * Contrato que debe cumplir cada gestor de base de datos soportado.
 *
 * <p>El núcleo del componente solo conoce esta interfaz. Gracias al <b>polimorfismo</b>, el mismo
 * código ({@code ConnectionManager}, {@code MetadataReader}) funciona con PostgreSQL, SQLite o
 * cualquier gestor futuro: la llamada se resuelve en tiempo de ejecución en el adaptador concreto.</p>
 */
public interface DatabaseAdapter {

    /**
     * @return identificador, nombre y características del gestor
     */
    DatabaseDescriptor getDescriptor();

    /**
     * Abre una conexión JDBC nueva con la configuración indicada.
     *
     * @param config parámetros de conexión
     * @return conexión abierta y configurada (en modo auto-commit)
     * @throws SQLException si el gestor rechaza la conexión
     * @throws com.dbcomponent.api.exception.ConnectionException si los parámetros son inválidos o
     *         falta el driver JDBC
     */
    Connection openConnection(ConnectionConfig config) throws SQLException;

    /**
     * @return esquema en el que se buscan las tablas de usuario al leer metadatos, o {@code null}
     *         si el gestor no usa esquemas
     */
    String getMetadataSchema();

    /**
     * @param tableName nombre de una tabla devuelta por {@code DatabaseMetaData.getTables}
     * @return {@code true} si es una tabla interna del gestor que no debe mostrarse
     */
    boolean isSystemTable(String tableName);
}
