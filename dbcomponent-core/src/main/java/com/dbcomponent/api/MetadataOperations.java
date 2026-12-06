package com.dbcomponent.api;

import com.dbcomponent.api.exception.MetadataException;
import com.dbcomponent.api.metadata.DatabaseInfo;
import com.dbcomponent.api.metadata.TableMetadata;

import java.util.List;

/**
 * Consulta de metadatos de la base de datos conectada (requisito RF-07).
 * Requiere una conexión activa.
 */
public interface MetadataOperations {

    /**
     * @return nombre y versión del gestor y del driver JDBC
     * @throws MetadataException si no se puede leer la información
     */
    DatabaseInfo getDatabaseInfo();

    /**
     * @return nombres de las tablas de usuario, ordenados alfabéticamente (sin tablas internas del
     *         gestor ni vistas)
     * @throws MetadataException si no se puede leer la información
     */
    List<String> listTables();

    /**
     * Describe una tabla: columnas con su tipo, clave primaria y claves foráneas.
     *
     * @param table nombre de la tabla (si no coincide exactamente, se acepta una coincidencia única
     *              sin distinguir mayúsculas/minúsculas)
     * @return descripción de la tabla
     * @throws MetadataException si la tabla no existe o no se puede leer la información
     */
    TableMetadata describeTable(String table);
}
